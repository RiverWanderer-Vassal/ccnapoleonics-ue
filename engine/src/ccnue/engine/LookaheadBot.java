// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccnue.engine.Types.*;
import ccue.engine.Side;
import java.util.*;
import java.util.concurrent.*;

/**
 * The AI opponent, second level: a look-ahead player. At each of its own Command card, order, move and combat
 * decisions it lists a few candidate actions, plays each of them out on private copies of the game to the end of its
 * turn (the rest of the turn, and both sides' reactions, played by {@link HeuristicBot}), with dice and draws sampled
 * afresh each time, and takes the candidate whose positions score best on average. Every other decision (reactions,
 * retreats, Tactician windows, Short Supply...) is the heuristic bot's.
 *
 * <p>It sees only what its seat may see. Before every simulation the copy's hidden cards (the other side's Command
 * and Tactician hands, both decks, the cards on the Square Tracks) are dealt again from the cards it cannot see
 * ({@link GameCopy#redeal}), and the copy rolls its own dice from the bot's random stream: the real game's seeds and
 * deck order are never read. Given the same Random, {@link #choose} gives the same answer, so games replay.
 *
 * <p>Settings (system properties, for tuning and for the pace of a live opponent): {@code ai.la.samples} rollouts
 * per candidate (4), {@code ai.la.resample} further batches of that many for the {@code ai.la.final} (2) best (2),
 * {@code ai.la.cands} units offered at an order decision (4), {@code ai.la.diverse} 0 to offer only the heuristic's
 * favourite hexes at a move decision (1: also the best hex to strike from and the nearest to the enemy or an
 * objective), {@code ai.la.reply} 1 to play the opponent's reply turn too before scoring (0; no better, twice as
 * slow), {@code ai.la.threads} rollout threads (1), {@code ai.la.budget} rollouts per decision shared out by successive
 * halving (0: off, the fixed sampling above), {@code ai.la.model} a fitted position score (a {@code ccue.ai.Fit} model
 * file over {@link EvalFeatures}; unset: the hand-tuned score), and the weights of the position score ({@code ai.la.banner} and
 * the rest below). The search itself (rollouts, common seeds, threads, refused answers) is core's
 * {@code ccue.ai.Lookahead} (cc-ue-core v0.3.0); this class supplies CCN's candidates, sample and position score.
 */
public final class LookaheadBot {
  static double w(String k, double d) { String v = System.getProperty("ai.la." + k); return v == null ? d : Double.parseDouble(v); }
  static final int SAMPLES = (int) w("samples", 4), RESAMPLE = (int) w("resample", 2), FINAL = (int) w("final", 2), CANDS = (int) w("cands", 4), REPLY = (int) w("reply", 0), DIVERSE = (int) w("diverse", 1), THREADS = (int) w("threads", 1), BUDGET = (int) w("budget", 0), MAX_STEPS = 400;
  // the position score, in blocks: a banner, a block, a unit near its end, what the enemy could hit next turn (and what
  // we could), cards in hand
  static final double W_BANNER = w("banner", 4.0), W_CLOSE = w("close", 1.5), W_BLOCK = w("block", 1.0), W_FRAGILE = w("fragile", 0.8),
    W_THREAT = w("threat", 0.5), W_CHANCE = w("chance", 0.3), W_HAND = w("hand", 0.3), W_LEADER = w("leader", 0.4),
    W_REACH = w("reach", 0.35), W_DIST = w("dist", 0.05), W_OBJ = w("obj", 0.5), W_SUPPORT = w("support", 0.1), W_COVER = w("cover", 0.15);

  private final HeuristicBot fallback = new HeuristicBot(), generator = new HeuristicBot();
  private final ccue.ai.Lookahead<Game, Action> search;
  /** A fitted position score ({@link EvalFeatures} weighed by {@code ccue.ai.Fit}), or null for the hand-tuned one. */
  private final ccue.ai.Fit.Model model;
  /**
   * The caution dial: the weight of danger to its own units and of chances on the enemy's ({@code ai.la.threat} 0.5 and
   * {@code ai.la.chance} 0.3 by default). Per bot, so two settings can meet in one match ({@link #withCaution}).
   */
  private double wThreat = W_THREAT, wChance = W_CHANCE;
  public LookaheadBot withCaution(double threat, double chance) { wThreat = threat; wChance = chance; return this; }
  /**
   * Built on the improved Standard (bot thread, 14 Nov 2026): candidate moves, the fallback and every rollout use
   * {@link HeuristicBot#standard()} instead of the plain first level. Off until measured against the current Stronger.
   */
  private boolean onStandard;
  /*
   * Two score terms from the loss autopsy (bot thread, 14 Nov 2026), off until measured against the current Stronger:
   *  scoreAhead - danger also from enemy infantry that can move and then fire, and cavalry within its charge
   *               (HeuristicBot.threatAhead): the loser's blocks went mostly to units standing in that reach;
   *  scoreFlags - a unit in enemy reach that can ignore no flag (HeuristicBot.flagsIgnored) risks a retreat and a
   *               breakthrough; an unsupported battery most (two cards to bring it back).
   */
  public boolean scoreAhead = false, scoreFlags = false;
  /**
   * The last banner (Mark's Rolica playtest, 15 Nov 2026, cc-ue-issues #14: at 4-4 a one-block battery was moved into the
   * enemy guns' range and lost the game): when one more banner ends the game, the danger of losing a unit is weighed as
   * the game, not as one banner; the same for the enemy's units when this side needs one more. Off: over 115 paired games
   * it scored -0.05 (standard error 0.05) against the bot without it.
   */
  public boolean lastBanner = false;
  /** Front units move first (cc-ue-issues #16); off for tests. */
  public boolean frontFirst = true;
  /** Orders to spare are used, lone Leaders included (cc-ue-issues #19); off for tests. */
  public boolean fullOrders = true;
  /** An objective held by a unit likely lost there counts as at risk with it (cc-ue-issues #21); off for tests. */
  public boolean objectiveRisk = true;
  /** From the review games (18 Nov 2026): no Rally with nothing to rally; no end of combat with a free ranged shot left. Off for tests. */
  public boolean cardSense = true, freeFire = true;
  /**
   * From Mark's Wertingen game (23 Nov 2026), off until measured: no melee out of square or Battalion Mass with one die at a
   * unit it cannot finish; infantry takes ground only to better ground (HeuristicBot.wertingen, in the rollouts too); a Leader
   * with a unit in danger is a banner at risk with it (Baillet joined a battery next to the French cavalry and fell); and
   * when the enemy is one or two banners short of the game, the chance that it takes them next turn from the units we leave
   * in its reach weighs as the game (4-3 up, a 2-block Cuirassiers and a 1-block battery were left forward and lost).
   */
  public boolean wertingen = false;
  /**
   * Corrections to the position score's weights, one per {@link EvalFeatures} term, then the Leader-at-risk and match-point
   * terms (null: none). For tuning the score by play (bot thread, 26 Nov 2026): fitting it to who won predicted well but
   * played worse twice (docs/ai-tactics.md), so the weights are moved by paired games instead.
   */
  public double[] evalDelta;
  /**
   * The corrections found by the first tuning run (27 Nov 2026: 120 rounds of 64 games, averaged over the last 40), in
   * {@link EvalFeatures} order then leader risk and match risk. Stronger plays with them.
   */
  static final double[] TUNED_DELTA = { -0.2691, 0.1332, 0.8796, 0.3820, 0.4058, 0.0689, 0.0313, 0.1271, -0.0874, -0.0330,
    0.7863, 0.1394, 0.1080, 0.8719, 0.1988 };
  static final EvalFeatures EVAL_FEATURES = new EvalFeatures();
  /** Tuning by play (SPSA): corrections to the hand weights, term by term (the last two: leader and match risk). */
  static double deltaTerms(Game g, Side me, double[] d) {
    double v = 0; double[] f = EVAL_FEATURES.of(g, me); for (int i = 0; i < f.length && i < d.length; i++) v += d[i] * f[i];
    if (d.length > f.length) v -= d[f.length] * leaderRisk(g, me) / Math.max(1e-9, W_LRISK);
    if (d.length > f.length + 1) v -= d[f.length + 1] * matchRisk(g, me) / Math.max(1e-9, W_MATCH);
    return v;
  }
  boolean bannerRisk;
  /** HeuristicBot.bannerRisk in every heuristic this bot uses: the Epic/Grand Battle player, the fallback, the generator and the rollouts. */
  public LookaheadBot withBannerRisk() { bannerRisk = true; wide.bannerRisk = fallback.bannerRisk = generator.bannerRisk = true; return this; }
  boolean cardKeep;
  /** HeuristicBot.cardKeep in the heuristics, and in the position score: the section cards left in hand by what they order. */
  public LookaheadBot withCardKeep() { cardKeep = true; wide.cardKeep = fallback.cardKeep = generator.cardKeep = true; return this; }
  boolean spareReal;
  /** HeuristicBot.spareReal and realReach in every heuristic this bot uses (MD15 against Mark, 3 Dec 2026). */
  boolean realReach;
  public LookaheadBot withRealReach() { realReach = true; wide.realReach = fallback.realReach = generator.realReach = true; return this; }
  public LookaheadBot withSpareReal() { spareReal = true; wide.spareReal = fallback.spareReal = generator.spareReal = true; return this; }
  /** Mark's artillery rule (HeuristicBot.artyGate) in the candidates and every heuristic this bot uses. */
  public LookaheadBot withArtyGate(boolean on) { artyGate = on; wide.artyGate = fallback.artyGate = generator.artyGate = on; return this; }
  public LookaheadBot withWertingen() { wertingen = true; fallback.wertingen = true; generator.wertingen = true; return this; }
  static final double W_LRISK = w("lrisk", 1.0), W_MATCH = w("match", 100.0);
  /** The bot of 15 Nov 2026, before the playtest fixes (tests). */
  public LookaheadBot noRetireOnDice() { fallback.retireOnDice = false; generator.retireOnDice = false; return this; }
  public LookaheadBot before1116() { lastBanner = false; frontFirst = false; fullOrders = false; objectiveRisk = false; cardSense = false; freeFire = false; fallback.reactions = false; generator.reactions = false; return this; }
  static final double W_AHEAD_S = w("aheadS", 0.6), W_FLAGS = w("flags", 0.35);
  public LookaheadBot onStandard() { onStandard = true; standardise(fallback); standardise(generator); return this; }
  static void standardise(HeuristicBot b) { HeuristicBot s = HeuristicBot.standard(); b.threatMap = s.threatMap; b.withdraw = s.withdraw; b.artyRule = s.artyRule; b.cavRank = s.cavRank; b.waves = s.waves; b.squareCalc = s.squareCalc; b.pace = s.pace; }
  /** All-seeing (development only): rollouts see the other side's hands; see {@link GameCopy#shuffleDecks}. */
  private boolean allSeeing;
  /** A battle plan for this bot's side (bot thread, 15 Nov 2026; {@link BattlePlan}); null: none. */
  BattlePlan plan;
  public LookaheadBot withPlan(BattlePlan p) { plan = p; return this; }
  /** Follow the battle plan shipped for the scenario and side, where there is one (the Stronger level: Roliça from 15 Nov 2026). */
  public boolean scenarioPlans;
  /** The Stronger level as the module plays it: the three-times search, with the scenario's battle plan where one ships. */
  public static LookaheadBot stronger() { LookaheadBot b = deeper(3); b.scenarioPlans = true; b.withWertingen(); b.evalDelta = TUNED_DELTA.clone(); b.wideStandard = true;
    b.withRealReach().withSpareReal();   // 3 Dec 2026 (MD15 against Mark): cards judged with the moves units could make; no order for a unit that can neither move nor battle. 96 paired games against the Stronger of 0.1.318 52.1%
    b.cardKeep = b.fallback.cardKeep = b.generator.cardKeep = true;   // 2 Dec 2026: two-player search only; 396 paired games against the previous Stronger 53.3% (49 scenarios won from both sides, 36 lost)
    return b; }
  /**
   * Epic, Grand Battle and games of 3 or more players are never searched ({@link #searchable}), so every decision there
   * went to the plain first-level {@code fallback}, weaker than Standard (bot thread, 1 Dec 2026: Epic Friedland against
   * Mark, every choice matched the plain level). With wideStandard those games are played by Standard (with the
   * Wertingen changes when they are on): 880 paired games on every 2-player Epic scenario, 516-364, 58.6% against the
   * plain fallback. Two-player standard games are unchanged.
   */
  boolean wideStandard;
  private final HeuristicBot wide = HeuristicBot.standard();
  private boolean usedWide;
  static boolean neverSearched(Game g) { return g.players() != 2 || Epic.on(g) || g.board.isGrand(); }
  /** The all-seeing development bot (Mark, 12 Nov 2026): for measuring what hidden cards cost; never offered to players. */
  public static LookaheadBot allSeeing(int budget, ccue.ai.Fit.Model model) { LookaheadBot b = new LookaheadBot(budget, model); b.allSeeing = true; return b; }
  /** Full sight (development only, Mark 15 Nov 2026): rollouts see the other side's hand and the deck in its real order; only the dice are unknown. Never offered to players. */
  private boolean fullSight;
  /** The all-seeing bot at a search depth: {@code full} also knows the deck's order. Development only, never offered to players. */
  public static LookaheadBot allSeeing(int factor, boolean full) { LookaheadBot b = new LookaheadBot(BUDGET, defaultModel(), factor); b.allSeeing = true; b.fullSight = full; return b; }
  public LookaheadBot() { this(BUDGET, defaultModel()); }
  public LookaheadBot(int budget) { this(budget, null); }
  /**
   * With a rollout budget per decision shared out by successive halving (cc-ue-core v0.6.6; 0 is the fixed sampling of
   * before) and a fitted position score (null: the hand-tuned score below).
   */
  public LookaheadBot(int budget, ccue.ai.Fit.Model model) { this(budget, model, 1); }
  /**
   * A deeper search (bot thread, 14 Nov 2026): {@code factor} times the rollouts per candidate. The Stronger level plays
   * deeper(3) (15 Nov 2026): 0.657 over 67 games against the single search, 95% lower bound 0.542, no stalls.
   */
  public static LookaheadBot deeper(int factor) { return new LookaheadBot(BUDGET, defaultModel(), factor); }
  LookaheadBot(int budget, ccue.ai.Fit.Model model, int factor) {
    this.model = model;
    ccue.ai.Lookahead.Settings set = new ccue.ai.Lookahead.Settings();
    set.samples = SAMPLES * factor; set.resample = RESAMPLE * factor; set.fin = FINAL; set.reply = REPLY; set.threads = THREADS; set.maxSteps = MAX_STEPS; set.budget = budget;
    search = new ccue.ai.Lookahead<>(new Adapter(), wrap(fallback), set);
  }
  public long searched, rollouts, rolloutSteps, abandoned, nanos;
  public String reason() { return usedWide ? wide.reason() : search.reason(); }
  public Action choose(Game g, Random r) {
    usedWide = wideStandard && neverSearched(g);
    if (usedWide) { wide.wertingen = wertingen; return wide.choose(g, r); }
    try { return search.choose(g, r); }
    finally { searched = search.searched; rollouts = search.rollouts; rolloutSteps = search.rolloutSteps; abandoned = search.abandoned; nanos = search.nanos; }
  }
  static ccue.ai.Bot<Game, Action> wrap(HeuristicBot b) { return new ccue.ai.Bot<Game, Action>() { public Action choose(Game g, Random r) { return b.choose(g, r); } public String reason() { return b.reason(); } }; }

  /** CCN as core's {@code ccue.ai.Search} (and so {@code Rules}): for core's Match and Fit harnesses. */
  public ccue.ai.Search<Game, Action> adapter() { return new Adapter(); }
  final class Adapter implements ccue.ai.Search<Game, Action> {
    public Side toAct(Game g) { Decision d = g.decision(); return g.phase() == Game.Phase.OVER || d == null ? null : d.side; }
    public boolean over(Game g) { return g.phase() == Game.Phase.OVER; }
    public Side winner(Game g) { return g.winner(); }
    public int turn(Game g) { return g.turn(); }
    public int historySize(Game g) { return g.historySize(); }
    public String decisionKey(Game g) { return String.valueOf(g.decision()); }
    public String decisionKind(Game g) { Decision d = g.decision(); return d == null ? "" : d.kind + (d.msg == null ? "" : " " + d.msg.key); }
    public void apply(Game g, Action a) { g.apply(a); }
    public Action random(Game g, Random r) { return RandomPlayer.choose(g, r); }
    public boolean searchable(Game g) { return LookaheadBot.searchable(g, g.decision()); }
    public List<ccue.ai.Candidate<Action>> candidates(Game g) {
      List<ccue.ai.Candidate<Action>> l = new ArrayList<>();
      for (Cand c : LookaheadBot.this.candidates(g, g.decision())) l.add(new ccue.ai.Candidate<>(c.action, c.why, c.prior));
      return l;
    }
    public Game sample(Game g, Side me, Random r) { Game c = GameCopy.copy(g, r); if (allSeeing) { if (!fullSight) GameCopy.shuffleDecks(c, r); } else GameCopy.redeal(c, me, r); return c; }
    public Action fresh(Action a) { return a.fresh(); }
    public ccue.ai.Bot<Game, Action> rolloutPolicy(Side s) { HeuristicBot b = onStandard ? HeuristicBot.standard() : new HeuristicBot(); b.wertingen = wertingen; b.bannerRisk = bannerRisk; b.cardKeep = cardKeep; b.spareReal = spareReal; b.realReach = realReach; return wrap(b); }
    public double eval(Game g, Side me) {
      double v = model == null ? LookaheadBot.eval(g, me, wThreat, wChance, scoreAhead, scoreFlags, lastBanner, objectiveRisk) : fitted(g, me, model);
      if (wertingen && model == null && g.phase() != Game.Phase.OVER) v -= (wThreat / W_THREAT) * (leaderRisk(g, me) + matchRisk(g, me));
      if (evalDelta != null && g.phase() != Game.Phase.OVER) v += deltaTerms(g, me, evalDelta);   // tuning by play (SPSA)
      if (cardKeep && g.phase() != Game.Phase.OVER) for (Card k : g.hands.get(me)) v += HeuristicBot.W_KEEP * HeuristicBot.keepValue(k);
      BattlePlan bp = plan != null ? plan : scenarioPlans ? BattlePlan.forScenario(g.scenario.code, me) : null;
      return bp == null || g.phase() == Game.Phase.OVER ? v : v + bp.score(g, me);
    }
    public void prepareThreads(Game g) { warm(g); }
  }

  /** A lone Leader with no unit in reach: the reachable hex nearest his own units, if nearer than where he stands (null otherwise). */
  static Hex towardFriends(Game g, Piece p, Side s) {
    Hex best = null; int bd = distFriend(g, p.hex, s, p);
    for (Hex h : g.reachable(p).keySet()) { if (g.unitAt(h) != null) continue; int dd = distFriend(g, h, s, p); if (dd < bd) { bd = dd; best = h; } }
    return best;
  }
  static int distFriend(Game g, Hex h, Side s, Piece self) { int b = 99; for (Piece q : g.own(s)) if (q != self && !q.isLeader() && q.hex != null && !q.gone) b = Math.min(b, Board.distance(h, q.hex)); return b; }
  static boolean searchable(Game g, Decision d) {
    if (d == null || !GameCopy.copyable(g)) return false;
    if (g.players() != 2 || Epic.on(g) || g.board.isGrand()) return false;
    switch (d.kind) {
      case PLAY_CARD: return d.cards.size() > 1;
      case ORDER: return !g.takeCommandLeaderPending();
      case MOVE: case COMBAT: return true;
      default: return false;
    }
  }
  static final class Cand {
    final Action action; final String why; double score, prior;
    Cand(Action a, String why, double prior) { action = a; this.why = why; this.prior = prior; }
  }
  static void warm(Game g) {
    for (int r = -3; r <= g.board.rows + 3; r++) for (int c = -3; c <= g.board.cols + 3; c++) Board.hex(c, r);
  }

  // ================================================================ candidates

  List<Cand> candidates(Game g, Decision d) {
    List<Cand> l = new ArrayList<>();
    Side s = d.side;
    switch (d.kind) {
      case PLAY_CARD: {
        Set<Card> seen = EnumSet.noneOf(Card.class);
        // Rally with no block to bring back is a pass (review games, 18 Nov 2026: played with Cavalry Charge, La Grande
        // Manoeuvre and Bayonet Charge in hand and nothing under strength); kept only when it is all there is
        boolean hurt = false; for (Piece p : g.own(s)) if (!p.isLeader() && !p.gone && p.hex != null && p.type != null && p.blocks < p.full()) hurt = true;
        for (Card c : d.cards) if (seen.add(c) && !(cardSense && c == Card.RALLY && !hurt)) l.add(new Cand(new Action(Action.Type.PLAY_CARD, c.name()), "plays " + c.title, generator.cardScore(g, s, c)));
        if (l.isEmpty()) for (Card c : d.cards) { l.add(new Cand(new Action(Action.Type.PLAY_CARD, c.name()), "plays " + c.title, 0)); break; }
        break;
      }
      case ORDER: {
        List<Cand> units = new ArrayList<>();
        for (int id : d.pieces) {
          Piece p = g.piece(id);
          if (p.ordered) continue;
          if (p.isLeader()) {   // a lone Leader (no unit of his own) is ordered when orders are to spare, to rejoin a unit
            // (Mark's Rolica playtest, 16 Nov 2026, cc-ue-issues #19: La Grande Manoeuvre left the French Leader alone in the open)
            Piece u = g.unitAt(p.hex);
            // only when he is away from his units (Czarnowo playtest, 17 Nov 2026, cc-ue-issues #24: Pahlen
            // ordered and left where he was)
            // (his reach is not known until he is ordered): not when he already stands beside his units
            boolean join = fullOrders && (u == null || u.side != s) && distFriend(g, p.hex, s, p) >= 2 && distFriend(g, p.hex, s, p) < 99;
            if (join) units.add(new Cand(new Action(Action.Type.ORDER, String.valueOf(id)), "orders " + p.name + " to rejoin a unit", 0.3));
            continue;
          }
          double v = generator.unitPotential(g, p);
          // spareReal: nothing it would do with the order (MD15, 3 Dec 2026); with hunt, a unit out of contact is still offered
          // (Ismcts at Bussaco, 10 Dec 2026: one banner short, it sat 100 turns with its units out of reach never ordered)
          if (spareReal && !generator.worthSpare(g, p) && !(hunt && HeuristicBot.distEnemy(g, p.hex, s) > 2)) continue;
          Action a = p.inSquare() && !g.adjacentEnemyCavalry(p.hex, s) ? new Action(Action.Type.ORDER, String.valueOf(id), "unsquare") : new Action(Action.Type.ORDER, String.valueOf(id));
          units.add(new Cand(a, "orders " + p.label() + " at " + p.hex, v));
        }
        units.sort((x, y) -> Double.compare(y.prior, x.prior));
        for (int i = 0; i < Math.min(CANDS, units.size()); i++) l.add(units.get(i));
        // "orders done" with nothing ordered only when no unit is worth ordering (Mark, 0.1.75: the look-ahead passed on
        // Attack Center with a free artillery shot, its rollouts scoring the quiet turn a fraction higher)
        boolean any = false; for (int id : d.pieces) { Piece p = g.piece(id); if (p.ordered && !p.isLeader()) any = true; }
        // orders to spare are free (an ordered unit may still stand): while the card allows more and an unordered unit (not
        // in square) or a lone Leader is left, the search orders it rather than stop (cc-ue-issues #19: La Grande Manoeuvre
        // ordered one unit of five)
        boolean spare = false;
        // a unit with nothing to gain (no shot, nowhere better: the heuristic's potential nil) is not ordered just to stand
        // (cc-ue-issues #24: the Russian Light Infantry on the hill ordered and left there)
        if (fullOrders && d.max > 0) for (Cand c : units) { Piece p = g.piece(c.action.intArg(0)); if (p.isLeader() || (!p.inSquare() && c.prior > 0 && (!spareReal || generator.worthSpare(g, p)))) spare = true; }
        if (!spare && (any || units.isEmpty() || units.get(0).prior < HeuristicBot.W_MIN_ORDER)) l.add(new Cand(new Action(Action.Type.ORDERS_DONE), "orders done", 0));
        break;
      }
      case MOVE: {
        List<Cand> moves = new ArrayList<>();
        // front units first (Mark's Rolica playtest, 16 Nov 2026, cc-ue-issues #16: Wellesley's line sidestepped along the
        // stream while the units ahead of it were still to move, then they moved forward and left room it could have used):
        // a unit with an ordered, unmoved friend next to it and nearer the enemy waits until that friend has moved
        Set<Integer> waits = new HashSet<>();
        if (frontFirst) for (int id : d.pieces) {
          Piece p = g.piece(id); if (p.isLeader() || p.moved > 0 || p.moveDone || p.hex == null) continue;
          int dp = HeuristicBot.distEnemy(g, p.hex, s);
          for (int jd : d.pieces) { Piece q = g.piece(jd); if (q == p || q.isLeader() || q.moved > 0 || q.moveDone || q.hex == null) continue;
            if (Board.distance(p.hex, q.hex) == 1 && HeuristicBot.distEnemy(g, q.hex, s) < dp) { waits.add(id); break; } }
        }
        for (int id : d.pieces) {
          Piece p = g.piece(id);
          if (p.moved > 0 || p.moveDone || waits.contains(id)) continue;
          if (p.isLeader()) {   // a lone Leader joins a unit nearer the fight (the heuristic's rule)
            Piece cur = g.unitAt(p.hex); if (cur != null && cur.side == s && HeuristicBot.distEnemy(g, p.hex, s) <= 3) continue;
            Hex best = null; int bv = 99;
            for (Hex h : g.reachable(p).keySet()) { Piece u = g.unitAt(h); if (u == null || u.side != s || g.leaderAt(h) != null) continue; int v = HeuristicBot.distEnemy(g, h, s); if (v < bv) { bv = v; best = h; } }
            if (best != null && !best.equals(p.hex)) moves.add(new Cand(new Action(Action.Type.MOVE, String.valueOf(id), best.toString()), p.name + " joins the unit at " + best, 0.5));
            else if (best == null && (cur == null || cur.side != s)) {   // none in reach: a lone Leader makes for his own lines
              Hex to = towardFriends(g, p, s); if (to != null) moves.add(new Cand(new Action(Action.Type.MOVE, String.valueOf(id), to.toString()), p.name + " makes for his own units", 0.4));
            }
            continue;
          }
          // a few destinations of different kinds for each unit: the heuristic's favourites, the best places to
          // strike from, the nearest to the enemy or an objective; the search decides between them
          double here = generator.hexValue(g, p, p.hex);
          List<Cand> safe = new ArrayList<>(), strike = new ArrayList<>(), forward = new ArrayList<>();
          for (Map.Entry<Hex, Integer> re : g.reachable(p).entrySet()) {
            Hex h = re.getKey();
            if (h.equals(p.hex)) continue;
            String why = "moves " + p.label() + " to " + h;
            safe.add(new Cand(new Action(Action.Type.MOVE, String.valueOf(id), h.toString()), why, (generator.realMoves ? generator.hexValue(g, p, h, re.getValue()) : generator.hexValue(g, p, h)) - here));
            double shot = HeuristicBot.bestShot(g, p, h);
            if (shot > 0) strike.add(new Cand(new Action(Action.Type.MOVE, String.valueOf(id), h.toString()), why, shot + 0.01 * HeuristicBot.terrainCover(g, h)));
            int dObj = HeuristicBot.distObjective(g, s, h);
            forward.add(new Cand(new Action(Action.Type.MOVE, String.valueOf(id), h.toString()), why, -(dObj > 0 ? Math.min(dObj, HeuristicBot.distEnemy(g, h, s)) : HeuristicBot.distEnemy(g, h, s)) + 0.1 * HeuristicBot.terrainCover(g, h)));
          }
          Set<String> seen = new HashSet<>();
          if (exitAim) {   // scenario aims (bot thread, 10 Dec 2026: no level knew of exit banners, P401 a fighting retreat for exits): leaving
            // the battlefield where the scenario pays banners for it, or the hex nearest such a baseline
            Hex off = null, near = null; int best = exitRows(g, p, p.hex);
            for (Hex h : g.reachable(p).keySet()) { if (!g.board.onBoard(h)) { off = h; break; } int dx = exitRows(g, p, h); if (dx < best) { best = dx; near = h; } }
            if (off != null) { moves.add(new Cand(new Action(Action.Type.MOVE, String.valueOf(id), off.toString()), "exits " + p.label() + " for banners", 1)); seen.add(off.toString()); }
            else if (near != null && best <= 4) { moves.add(new Cand(new Action(Action.Type.MOVE, String.valueOf(id), near.toString()), "moves " + p.label() + " toward the exit", 0.5)); seen.add(near.toString()); }
          }
          for (List<Cand> src : Arrays.asList(safe, strike, forward)) {
            src.sort((x, y) -> Double.compare(y.prior, x.prior));
            if (DIVERSE == 0 && src != safe) break;
            int keep = DIVERSE == 0 ? src.size() : src == safe ? 2 : 1;
            for (Cand c : src) { if (keep == 0) break; if (seen.add(c.action.arg(1))) { moves.add(c); keep--; } }
          }
        }
        if (DIVERSE == 0) { moves.sort((x, y) -> Double.compare(y.prior, x.prior)); while (moves.size() > CANDS) moves.remove(moves.size() - 1); }
        l.addAll(moves);
        l.add(new Cand(new Action(Action.Type.MOVES_DONE), "moves done", 0));
        break;
      }
      case COMBAT: {
        for (int id : d.pieces) {
          Piece p = g.piece(id);
          for (Hex h : Combat.targets(g, p)) {
            Piece t = g.unitAt(h); String what = p.label() + " battles " + (t == null ? h.toString() : t.label() + " at " + h);
            // never a battle that rolls no dice (Eylau playtest, 11 Nov 2026: a square attacked cavalry uphill with 0 dice);
            // a square's 0 dice may still be worth a battle with artillery joining it (Combined Arms)
            if (wertingen && HeuristicBot.squareMelee(g, p, h)) continue;
            if (artyJudge ? !artyCharge(g, p, h, d.pieces) : artyGate && !HeuristicBot.artyAttackOk(g, p, h, d.pieces)) continue;   // Mark's artillery rule (HeuristicBot.artyGate, ArtyAssault)
            if (HeuristicBot.dice(g, p, p.hex, h, Board.distance(p.hex, h) == 1) > 0) l.add(new Cand(new Action(Action.Type.ATTACK, String.valueOf(id), h.toString()), what, 0));
            List<Integer> cac = Combat.combinedArmsCandidates(g, p, h);   // artillery joining the melee (Combined Arms)
            if (!cac.isEmpty() && Combat.meleeDiceWith(g, p, h, cac) > 0) { List<String> args = new ArrayList<>(Arrays.asList(String.valueOf(id), h.toString())); for (int a : cac) args.add(String.valueOf(a)); l.add(new Cand(new Action(Action.Type.ATTACK, args.toArray(new String[0])), what + " with Combined Arms", 0)); }
          }
        }
        // a ranged shot costs nothing (no battle back): never finish the combat with one still to take (review games,
        // 18 Nov 2026: 44 free shots declined in 43 games, 8 of them at a unit on its last block)
        boolean freeShot = false;
        if (freeFire) for (Cand c : l) if (c.action.type == Action.Type.ATTACK && c.action.args.size() == 2) { Piece p = g.piece(c.action.intArg(0)); if (Board.distance(p.hex, Board.parse(c.action.arg(1))) > 1) freeShot = true; }
        if (!freeShot) l.add(new Cand(new Action(Action.Type.COMBAT_DONE), "combat done", 0));
        break;
      }
      default:
    }
    return l;
  }

  /** Mark's artillery rule on the combat candidates ({@link HeuristicBot#artyGate}). */
  public boolean artyGate;
  /** The whole assault on a battery judged before a close combat against it ({@link ArtyAssault}; in place of the plain rule). */
  public boolean artyJudge;
  static boolean artyCharge(Game g, Piece p, Hex h, List<Integer> ready) {
    Piece t = g.unitAt(h);
    if (t == null || t.arm() != Types.Arm.ARTILLERY || p.hex == null || Board.distance(p.hex, h) != 1) return true;
    return ArtyAssault.judge(g, p, h, ready).charge();
  }
  /** Exit moves among the move candidates ({@link Ismcts}; off in Stronger until measured). */
  public boolean exitAim;
  /** Units out of contact stay among the order candidates even when the heuristic would not move them ({@link Ismcts}). */
  public boolean hunt;
  /** Rows from a hex to the nearest baseline this unit may leave by for banners (99: none). Plain baseline exits only. */
  static int exitRows(Game g, Piece p, Hex h) {
    int best = 99;
    for (Scenario.Exit e : g.scenario.exits) {
      if (e.side != p.side || e.edge || e.group() || (e.arm != null && p.arm() != e.arm)) continue;
      if (e.reduced && p.blocks >= p.full()) continue;
      if (e.flank != null && !g.board.flanks(h, p.side).contains(e.flank)) continue;
      int row = (p.side == Side.TOP) != e.enemy ? 1 : g.board.rows;
      best = Math.min(best, Math.abs(h.r - row));
    }
    return best;
  }

  // ================================================================ the position score

  static final EvalFeatures FEATURES = new EvalFeatures();
  /** The fitted score: the chance of winning, in percent (a finished game: 100, 0, or 50 with no winner). */
  static double fitted(Game c, Side me, ccue.ai.Fit.Model m) {
    if (c.phase() == Game.Phase.OVER) return c.winner() == me ? 100 : c.winner() == null ? 50 : 0;
    double[] f = FEATURES.of(c, me); double t = m.b;
    for (int j = 0; j < m.w.length; j++) {   // the model's terms by name; "fixed <scenario> <side>" is that battle's own centre
      String n = m.names.get(j); int i = EvalFeatures.NAMES.indexOf(n);
      if (i >= 0) t += m.w[j] * f[i]; else if (n.equals("fixed " + c.scenario.code + " " + me)) t += m.w[j];
    }
    return 100 / (1 + Math.exp(-t));
  }
  /** The model named by {@code ai.la.model} (a file), if any. */
  static ccue.ai.Fit.Model defaultModel() {
    String f = System.getProperty("ai.la.model"); if (f == null || f.isEmpty()) return null;
    try { return ccue.ai.Fit.Model.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(f)), java.nio.charset.StandardCharsets.UTF_8)); }
    catch (java.io.IOException e) { throw new IllegalStateException("ai.la.model: " + e); }
  }

  /** Expected melee hits enemy units that are not yet in contact could put on a unit by moving up and attacking. */
  static double reach(Game c, Piece p) {
    double t = 0;
    for (Piece e : HeuristicBot.enemies(c, p.side)) {
      if (e.type == null) continue;
      int dist = Board.distance(e.hex, p.hex);
      if (dist <= 1 || dist > e.type.moveBattle + 1) continue;
      if (e.arm() == Arm.ARTILLERY) continue;
      if (dist <= HeuristicBot.range(e)) continue;   // already counted as fire
      t += Math.max(1, HeuristicBot.dice(c, e, e.hex, p.hex, true)) * HeuristicBot.hitP(e, p, true) * 0.6;
    }
    return t;
  }
  /** Moved fire from enemy infantry that can step into range next turn (not counted by threat() or reach()), top three. */
  static double aheadFire(Game c, Piece p) {
    List<Double> l = new ArrayList<>();
    for (Piece e : HeuristicBot.enemies(c, p.side)) {
      if (e.type == null || e.arm() != Arm.INFANTRY || e.inSquare()) continue;
      int dist = Board.distance(e.hex, p.hex), r = HeuristicBot.range(e);
      if (dist <= r || dist > e.type.moveBattle + r) continue;
      l.add(Math.max(1, (e.blocks + 1) / 2 - HeuristicBot.terrainCover(c, p.hex) / 2) * HeuristicBot.hitP(e, p, false) * 0.4);
    }
    l.sort(Collections.reverseOrder()); double t = 0; for (int i = 0; i < Math.min(3, l.size()); i++) t += l.get(i); return t;
  }
  /** The chance an enemy turn eliminates this unit, from the danger it stands in (threat and reach, as the position score counts them). */
  static double killChance(Game c, Piece p) {
    double t = HeuristicBot.threat(c, p, p.hex) + W_REACH * reach(c, p);
    return Math.min(0.9, 0.7 * t / Math.max(1, p.blocks));
  }
  /** Our Leaders with units in danger: each a banner at the unit's chance of elimination (half: a Leader may still escape). */
  static double leaderRisk(Game c, Side me) {
    double r = 0;
    for (Piece l : c.own(me)) { if (!l.isLeader() || l.gone || l.hex == null) continue; Piece u = c.unitAt(l.hex); if (u == null || u.side != me || u.isLeader()) continue; r += W_LRISK * W_BANNER * killChance(c, u); }
    return r;
  }
  /** One or two banners from defeat: the chance the enemy's next turn takes them from our units in its reach, at the game's worth. */
  static double matchRisk(Game c, Side me) {
    int k = Math.max(1, c.bannersNeeded()) - c.banners(me.other()); if (k > 2 || k < 1) return 0;
    double p0 = 1, p1 = 0, p2 = 0;   // chance of 0, 1, 2+ units eliminated (one per unit, independent)
    for (Piece u : c.own(me)) {
      if (u.gone || u.hex == null || u.isLeader()) continue;
      double q = killChance(c, u); if (q <= 0) continue;
      p2 = p2 + p1 * q; p1 = p1 * (1 - q) + p0 * q; p0 = p0 * (1 - q);
    }
    return W_MATCH * (k == 1 ? 1 - p0 : p2);
  }
  /** Chance a unit with this many blocks becomes a banner before long. */
  static double fragile(int blocks) { return blocks <= 1 ? 1.0 : blocks == 2 ? 0.4 : blocks == 3 ? 0.12 : 0; }

  /** The position from one side's view, in blocks: banners, blocks, fragile units, what each side could hit next, cards. */
  static double handWorth(Game c, Side s) {
    double t = 0;
    for (Card k : c.hands.get(s)) {
      switch (k) {
        case FIRE_AND_HOLD: case BAYONET_CHARGE: case CAVALRY_CHARGE: case ELAN: case COUNTER_ATTACK: t += 2.0; break;
        case BOMBARD: case FIRST_STRIKE: case RALLY: case GIVE_THEM_COLD_STEEL: case LA_GRANDE_MANOEUVRE: case LEADERSHIP: case FORCE_MARCH: t += 1.5; break;
        default: t += 1.0;
      }
    }
    return t;
  }
  static double eval(Game c, Side me) { return eval(c, me, W_THREAT, W_CHANCE); }
  /** The score with this bot's own weights for danger to its units and chances on the enemy's (the caution dial). */
  static double eval(Game c, Side me, double wThreat, double wChance) { return eval(c, me, wThreat, wChance, false, false); }
  static double eval(Game c, Side me, double wThreat, double wChance, boolean ahead, boolean flags) { return eval(c, me, wThreat, wChance, ahead, flags, false, true); }
  static final double W_LAST = w("last", 20.0);
  static double eval(Game c, Side me, double wThreat, double wChance, boolean ahead, boolean flags, boolean last, boolean objRisk) {
    if (c.phase() == Game.Phase.OVER) return c.winner() == me ? 1000 : c.winner() == null ? 0 : -1000;
    Side o = me.other();
    int need = Math.max(1, c.bannersNeeded()), mb = c.banners(me), ob = c.banners(o);
    double v = W_BANNER * (mb - ob) + W_CLOSE * ((double) mb * mb - (double) ob * ob) / need;
    for (Piece p : c.pieces) {
      if (p.gone || p.hex == null) continue;
      double sign = p.side == me ? 1 : -1;
      if (p.isLeader()) { Piece u = c.unitAt(p.hex); if (u != null && u.side == p.side) v += sign * W_LEADER; continue; }
      v += sign * (W_BLOCK * p.blocks - W_FRAGILE * fragile(p.blocks));
      double t = HeuristicBot.threat(c, p, p.hex) + W_REACH * reach(c, p);
      if (ahead) t += W_AHEAD_S * aheadFire(c, p);
      if (flags && t > 0.3 && HeuristicBot.flagsIgnored(c, p) == 0)
        v -= sign * (p.side == me ? wThreat : wChance) / W_THREAT * W_FLAGS * (p.arm() == Arm.ARTILLERY ? 1.0 : p.arm() == Arm.INFANTRY ? 0.5 : 0.3) * Math.min(1, t / 2);
      if (t > 0) {
        double hits = Math.min(t, p.blocks);
        double banner = t >= p.blocks - 0.5 ? 0.5 : t >= p.blocks - 1 ? 0.2 : 0;
        v -= sign * (p.side == me ? wThreat : wChance) * (hits + W_BANNER * banner);
        // its loss would end the game: the chance of losing it (about the expected hits against its blocks) at the game's worth
        // a unit that takes or holds an objective hex and is likely lost there gives the objective back with it (Mark's
        // Czarnowo playtest, 17 Nov 2026, cc-ue-issues #21: a 1-block Light Infantry retook a field works hex next to the
        // French line, was eliminated for a banner and the French banner came back): the objective's banner at that risk
        if (objRisk && HeuristicBot.onObjective(c, p)) v -= sign * (p.side == me ? wThreat : wChance) / W_THREAT * W_BANNER * Math.min(1, t / p.blocks);
        if (last && (p.side == me ? ob : mb) >= need - 1) v -= sign * (p.side == me ? wThreat : wChance) / W_THREAT * W_LAST * Math.min(1, t / p.blocks);
      }
      v -= sign * W_DIST * Math.min(8, HeuristicBot.distEnemy(c, p.hex, p.side));
      v += sign * W_SUPPORT * Math.min(2, HeuristicBot.support(c, p.side, p.hex, p));
      if (HeuristicBot.distEnemy(c, p.hex, p.side) <= 3) v += sign * W_COVER * HeuristicBot.terrainCover(c, p.hex);   // holding good ground near the enemy (Game 004: the French left their ridge)
    }
    for (Side s : Side.values()) {   // objective hexes scored at the start of the side's turn: held now, or approached
      List<Hex> obj = c.scenario.turnStartObjectives.get(s); if (obj == null) continue;
      double sign = s == me ? 1 : -1;
      for (Hex h : obj) {
        Piece u = c.unitAt(h);
        if (u != null && u.side == s) { if (c.objectiveHolder(h) != s) v += sign * W_BANNER * 0.6; continue; }
        int d = 99; for (Piece p : c.own(s)) if (!p.isLeader() && p.hex != null) d = Math.min(d, Board.distance(p.hex, h));
        if (d <= 3) v += sign * W_OBJ * (4 - d) / 4.0;
      }
    }
    // the hand by what its cards are worth, not only how many (Rolica playtest, 12 Nov 2026: Fire and Hold and Bayonet
    // Charge thrown away when a section card would have done as much)
    v += W_HAND * (handWorth(c, me) - c.command(o));
    return v;
  }
}

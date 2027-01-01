// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccnue.engine.Types.*;
import ccue.engine.Side;
import ccue.engine.Msg;
import java.util.*;

/**
 * The AI opponent, first level (cc-ue-core docs/ai-opponent.md: the CCN pilot). A heuristic player: it answers every
 * decision kind the engine asks, judging cards, orders, moves and battles by the expected hits the engine's own dice
 * give (Combat.diceVs and the hitting faces), threats to its units, objectives and support. No look-ahead yet.
 *
 * <p>It sees only what its seat may see: its own hand (the decision's cards and options), the battlefield, banners and
 * discards. It never reads the other side's hand. Anything it has no rule for is answered by a random legal choice from
 * its own random stream, and an action the engine refuses is retried that way, so it can never stall a game.
 *
 * <p>{@link #reason()} gives a short English explanation of the last choice (for the log, once the UI shows it).
 * Game-neutral seam (to become core's {@code ccue.ai.Bot}): {@code choose(game, random)} and {@code reason()}.
 */
public final class HeuristicBot {
  /**
   * Weigh the cards the other side could hold (Mark, 12 Nov 2026: perfect awareness of our own cards and of the cards the
   * other player could hold); off only to measure the change against the bot without it.
   */
  public boolean countCards = true;
  /** Judge a move at its real length (whether the unit may still battle, at moved dice). Off until a test says it helps (13 Nov 2026: UNCLEAR alone and in combination). */
  public boolean realMoves = false;
  /** Value the staging band 3-4 hexes from the enemy (Dom Rougier's "Why Attack?"); with realMoves only. Off until a test says it helps. */
  public boolean staging = false;
  /** The musket gate (enter range 2 only with two cards for that section); off: it played worse (46%, 13 Nov 2026). */
  public boolean musketGate = false;
  /*
   * Four ideas from the loss autopsy (bot thread, 13 Nov 2026), switchable so they can be judged in combination (Mark: "each
   * idea individually may fail, but in combination you may find success"):
   *  threatMap  - a hex is judged by what the enemy can bring to it next turn: infantry that moves and fires, cavalry within
   *               its charge, artillery in range (the autopsy: the loser's blocks went to units standing in that reach);
   *  withdraw   - weak units (1 block, or 2 of 4+) in that reach weigh the danger double and are worth ordering to get out;
   *  artyRule   - artillery battles by effect (Mark: counter-battery fire pays with many dice, not 1-2 dice at a supported
   *               battery of 2+ blocks), and a retreat counts: above all an unsupported foot battery's (two cards to return);
   *  cavRank    - cavalry battles ranked with Mark's mitigations: unsupported cavalry and artillery first, infantry when
   *               another unit can exploit the square, a second attack on one target as a plan, an existing square left to
   *               infantry and artillery (Yuki: disrupt first, destroy second).
   * Off by default until a combined test says which to keep.
   */
  public boolean threatMap = false, withdraw = false, artyRule = false, cavRank = false;
  /**
   * Mark's artillery rule (24 Dec 2026, after Marc's Alentejo game, light cavalry charging guns "do or die"): close combat
   * against an artillery unit only when the battery may ignore no flag ({@link #artyFlags}: Mark, 25 Dec 2026, "support
   * should be number of flags that may be ignored"), or when two or more full-strength attacks on it are ready this turn. BernaBot switches it on ({@link Ismcts#artyGate}): paired, rule on v off,
   * 203-209 of 412 games (level), charges at supported guns 14 v 162; Alentejo 23-17 of 40.
   */
  public boolean artyGate = false;
  /** Flags the unit u may ignore against an attack from {@code from}: {@link #flagsIgnored} (type, terrain, scenario hexes,
   *  its Leader, two or more next to it) plus scenario specials (Guard artillery, Highlanders against cavalry) and Field
   *  Works facing the attack (not against cavalry), as Combat's RetreatProc.maxIgnore counts them. */
  static int artyFlags(Game g, Piece u, Hex from) {
    if (u.type == null || u.hex == null) return 0;
    if (u.type.is(Types.Trait.GARRISON) && g.option(Game.GAR_FLAGS)) return 0;
    int m = flagsIgnored(g, u) + SpecialRules.extraIgnore(g, u, from);
    Piece a = from == null ? null : g.unitAt(from);
    if (from != null && (a == null || a.arm() != Arm.CAVALRY) && !g.scenario.fieldWorksNoFlag && Combat.fwFront(g, u.hex, from)) m++;
    return m;
  }
  /** Whether Mark's artillery rule allows p's close combat against the unit at h ({@code ready}: the units that may still battle). */
  static boolean artyAttackOk(Game g, Piece p, Hex h, List<Integer> ready) {
    Piece t = g.unitAt(h);
    if (t == null || t.arm() != Arm.ARTILLERY || p.hex == null || Board.distance(p.hex, h) != 1) return true;
    if (artyFlags(g, t, p.hex) == 0) return true;
    int full = 0;
    for (int id : ready) { Piece o = g.piece(id); if (o.gone || o.battled || o.hex == null || o.type == null || o.blocks < o.full()) continue;
      if (Combat.targets(g, o).contains(h) && ++full >= 2) return true; }
    return false;
  }
  /*
   * Three more (bot thread, 13 Nov 2026):
   *  waves      - attack waves (BGG, Angelus Seniores and Dom Rougier): step into musket range with two or more cards in
   *               hand for that section, hold back with fewer; with none left, units in range value getting out;
   *  squareCalc - square by the expected loss either way (Mark: the rules press against squaring in a forest or similar,
   *               or when supported; Cossacks ignore the forest penalty), from the engine's own dice;
   *  pace       - after turns with no block lost on either side, caution eases and closing in counts more (the cautious
   *               mixes stalled in 8% of games).
   */
  public boolean waves = false, squareCalc = false, pace = false;
  /**
   * Reactions from Mark's Rolica playtest of 15 Nov 2026 (cc-ue-issues #14), on unless a test turns them off:
   * cavalry attacked by infantry Retires and Reforms when the dice outnumber its blocks, and never spends Leader Orders a
   * Fall Back where Retire and Reform does the same for free; a unit down to its last block takes a free retreat rather
   * than ignore the flag, unless cover or an objective is worth the risk.
   */
  public boolean reactions = true, retireOnDice = true;
  /** Pace when needed (Fable review, 14 Nov 2026): as pace, but only for a side level or behind on banners, after 8 quiet turns. */
  public boolean paceNeed = false;
  /**
   * Each unit picks its target as the players do (L): a conditional logit fitted to 547 attacks with a choice of target in
   * 131 C&C.net tournament games (v4/v5 logs, 14 Nov 2026; HumanAgreement --opts, tools/ai/fit_targets.py). Held out by
   * game it named the player's target 73% of the time, the first level's own score 63%. Which unit battles, and whether at
   * all, is still the first level's battleScore.
   */
  public boolean humanTarget = false;
  /**
   * From Mark's Wertingen game (23 Nov 2026), off until measured: a unit in square or Battalion Mass does not melee a unit it
   * cannot finish with its one die (a free battle back), and infantry takes ground only to a hex better than the one it holds
   * (after a Retire and Reform it stepped forward into the cavalry's reach).
   */
  public boolean wertingen = false;
  /**
   * bannerRisk (bot thread, 2 Dec 2026; Epic Friedland against Mark, 1 Dec 2026, [t4.4.295]): a melee weighs the chance
   * of losing the attacking unit, and with it a Victory Banner, to the target's battle back, a square's fire first, or a
   * flag it can neither ignore nor retreat from. The battle back alone was 0.3 x its expected hits, so a 1-block Heavy
   * Cavalry with no room behind it charged infantry that could square, and the square's first die gave the banner.
   */
  public boolean bannerRisk = false;
  /**
   * cardKeep (bot thread, 2 Dec 2026; Roliça B001 against Mark, 1 Dec 2026, [t9.1.169]-[t11.1.190]: with nothing worth doing
   * the bot played Assault Left Flank, then Assault Right Flank, holding Probe and Scout Right Flank, 15 of 40 orders
   * unused; Mark: "constant dead orders and passivity is killing Bernabot"): a section card is worth more kept the more
   * units it orders, so a turn with little to do spends the smallest card.
   */
  public boolean cardKeep = false;
  static final double W_KEEP = w("keep", 1.0);
  /** What keeping a section card is worth against an average one (3 orders): 0.2 a unit ordered more or less; other cards 0. */
  static double keepValue(Card c) {
    if (!c.section) return 0;
    int n = 0; for (Board.Flank f : Board.Flank.values()) { int o = c.orders(f); n += o < 0 ? 6 : o; }
    return 0.2 * (Math.min(6, n) - 3);
  }
  /**
   * spareReal (MD15 against Mark, 2-3 Dec 2026; 47b83f, turn 41: Fire and Hold ordered Line Infantry at two places with
   * nothing in range): a unit is ordered only when the order could make it do something, a battle from where it stands or a move. A stricter
   * rule (only units the move step would move) cut the search's good orders too: 64 paired games 37.5%, and passive
   * stalls in B007. With realReach on the cards: 96 paired games 52.1% against the Stronger of 0.1.318, and units
   * ordered by Fire and Hold that then did nothing fell from 440 to 105.
   */
  public boolean spareReal = false;
  /**
   * realReach (bot thread, 3 Dec 2026, from the MD15 games against Mark): where a unit not yet ordered could move.
   * Game.reachable is empty for a unit with no order, so until now a card's worth and the order priors (unitPotential's "after" and
   * "approach", chargeValue) counted only the battles units had from where they stood: a flank where the enemy was two
   * hexes off scored nothing, its card was kept, and units were ordered for a shot they already had. With realReach the
   * unit's move under the card in play (its plain move while the card is chosen) is counted as if ordered.
   */
  public boolean realReach = false;
  private static final ThreadLocal<boolean[]> JUDGING_CARDS = ThreadLocal.withInitial(() -> new boolean[1]);   // realReach applies to the card's worth only: the order priors with it played worse (64 paired games 39%)
  Map<Hex, Integer> reach(Game g, Piece p) { return !realReach || !JUDGING_CARDS.get()[0] ? g.reachable(p) : asOrdered(g, p); }
  /** Where p could move under the card in play if it were ordered (Game.reachable is empty for a unit with no order). */
  static Map<Hex, Integer> asOrdered(Game g, Piece p) {
    if (p.ordered || p.isLeader()) return g.reachable(p);
    if (p.gone || p.hex == null || p.moveDone || p.stopped || (p.inSquare() && !SpecialRules.squareMoves(g, p))) return new LinkedHashMap<>();
    return g.reachableFrom(p, p.hex, g.moveAllowance(p), g.riderOf(p));
  }
  /** spareReal: whether an order could make this unit do anything at all: a battle from where it stands, or a hex to move to. */
  boolean worthSpare(Game g, Piece p) {
    if (p.hex == null || p.isLeader()) return false;
    if (shotFrom(g, p, p.hex) > 0 || p.inSquare()) return true;   // a square may be ordered out of square
    try { for (Hex h : asOrdered(g, p).keySet()) if (!h.equals(p.hex)) return true; } catch (RuntimeException e) { return true; }
    return false;
  }
  static final double W_BANNER_RISK = w("bannerRisk", 2.0);
  /** A melee from square or Battalion Mass at a unit of more than one block: one die, and the full battle back. */
  static boolean squareMelee(Game g, Piece p, Hex h) {
    if (!p.inSquare() || Board.distance(p.hex, h) != 1) return false;
    Piece t = g.unitAt(h); return t != null && t.side != p.side && !t.isLeader() && t.blocks > 1;
  }
  /** Infantry that could form square (or Battalion Mass) against a charge: not in a town, church or marsh, with cards to spare. */
  static boolean maySquare(Game g, Piece t) {
    if (t.arm() != Arm.INFANTRY || t.inSquare() || SpecialRules.sr(t, "nosquare")) return t.inSquare();
    Board.Terrain tr = g.board.terrain(t.hex); if (tr == Board.Terrain.TOWN || tr == Board.Terrain.CHURCH || tr == Board.Terrain.MARSH) return false;
    return g.hands.get(t.side).size() > 2 || NationalRules.battalionMass(g, t);
  }
  /** A hex's worth to infantry or artillery standing in it after a battle: its best shot, less the danger now and next turn, plus cover. */
  static double holdValue(Game g, Piece p, Hex h) { return bestShot(g, p, h) - 0.5 * threat(g, p, h) - 0.5 * threatAhead(g, p, h) + 0.3 * terrainCover(g, h); }
  static final double[] HT_W = { 1.230, -0.847, -0.244, -1.079, 1.897, -0.308, 0.295, 0.0, 0.215, -1.764 };

  /** The players' utility of p battling the unit at h (expHits, artillery, cavalry, blocks, kill chance, support, flags ignored, melee, battle-back dice, distance). */
  static double humanUtility(Game g, Piece p, Hex h) {
    Piece t = g.unitAt(h); if (t == null) return -99;
    boolean melee = Board.distance(p.hex, h) == 1; int dc = Combat.diceVs(g, p, p.hex, h, melee, true);
    double hp = hitP(p, t, melee), kill = 0;
    for (int j = t.blocks; j <= dc; j++) kill += binom(dc, j) * Math.pow(hp, j) * Math.pow(1 - hp, dc - j);
    int back = melee ? Combat.diceVs(g, t, h, p.hex, true, true) : 0;
    double[] x = { dc * hp, t.arm() == Arm.ARTILLERY ? 1 : 0, t.arm() == Arm.CAVALRY ? 1 : 0, t.blocks, kill,
        support(g, t.side, h, t), flagsIgnored(g, t), melee ? 1 : 0, back, Board.distance(p.hex, h) };
    double u = 0; for (int i = 0; i < x.length; i++) u += HT_W[i] * x[i];
    return u;
  }
  /** Quiet own turns that count for pace: 0 when no pace applies (pace from 3, paceNeed from 8 and only when not ahead). */
  int paceIdle(Game g, Side s) {
    if (pace) return idle(g);
    if (paceNeed) { int i = idle(g); return i >= 8 && g.banners(s) <= g.banners(s.other()) ? i - 5 : 0; }   // shifted so the same easing starts at 3
    return 0;
  }
  private int idleAt = -1, idleVal = 0;
  /**
   * Own turns since a block was last lost on either side, read from the game's log (so a reloaded or replayed game gives
   * the same answer; Fable review, 13 Nov 2026), and 0 before the first loss: pace never hurries the opening approach.
   */
  int idle(Game g) {
    List<ccue.engine.Msg> log = g.logMsgs(); if (log.size() == idleAt) return idleVal;
    int turns = 0; boolean contact = false;
    for (int i = log.size() - 1; i >= 0; i--) { String k = log.get(i).key; if (k.equals("log.turn")) turns++; else if (k.equals("log.loses") || k.equals("log.losesLeft")) { contact = true; break; } }
    idleAt = log.size(); idleVal = contact ? turns / 2 : 0; return idleVal;
  }
  static final double W_WAVE = w("wave", 0.3), W_IDLE = w("idle", 0.2);

  /**
   * The Standard computer opponent (bot thread): the first level with threat map, withdraw, artillery by effect, cavalry
   * ranking, squares by expected loss and pace when needed (docs/ai-tactics.md). 13 Nov 2026: seven ideas, 0.559 against
   * the plain first level over 1,500 games; 14 Nov 2026: waves and the old pace replaced by pace when needed, 0.529 against
   * that Standard over 1,500 games on fresh seeds (95% 0.504-0.555), no stalls. The plain constructor keeps the previous play: the look-ahead's
   * generator, fallback and rollouts use it until the Stronger level is measured with these ideas.
   */
  public static HeuristicBot standard() {
    HeuristicBot b = new HeuristicBot();
    b.threatMap = b.withdraw = b.artyRule = b.cavRank = true;
    b.squareCalc = b.paceNeed = true;   // 14 Nov 2026: squares and pace when needed, without waves or the old pace (0.529 against the previous Standard over 1,500 games, no stalls)
    b.bannerRisk = true;   // 2 Dec 2026: stops the Friedland last-block charge; level in strength (1,980 paired games 49.1%, Epic 880 games 49.4%)
    return b;
  }
  static final double W_AHEAD = w("ahead", 0.5), W_WITHDRAW = w("withdraw", 1.0), W_RETREAT = w("retreatVal", 0.6), W_CAV = w("cav", 0.4);
  /** Cards in hand that could order units in the section(s) of a hex: section cards naming one, and any Tactic card. */
  static int sectionCards(Game g, Side s, Hex h) {
    EnumSet<Board.Flank> fl = g.board.flanks(h, s); int n = 0;
    for (Card c : g.hands.get(s)) {
      if (!c.section) { if (c != Card.FIRST_STRIKE && c != Card.RALLY && c != Card.SHORT_SUPPLY) n++; continue; }   // Tactic cards that order units (Fable review)
      for (Board.Flank f : fl) if (c.orders(f) != 0) { n++; break; }
    }
    return n;
  }

  /**
   * The chance the other side holds at least one copy of {@code c}, from public counting only: the copies in the game
   * less those we can see (our hand, the discards, our own Square Track), drawn into a hand of the other side's size
   * from the cards we cannot see. The real hand is never read; swapping hidden cards cannot change it (NoPeekTest).
   */
  static double holds(Game g, Side me, Card c) {
    Side o = me.other();
    int hand = g.hands.get(o).size(); if (hand == 0) return 0;
    int total = 0, seen = 0, unseen = g.deck.size() + hand;
    for (Card k : g.deck) if (k == c) total++;
    for (Card k : g.hands.get(o)) if (k == c) total++;
    for (Card k : g.hands.get(me)) if (k == c) { total++; seen++; }
    for (Card k : g.discard) if (k == c) { total++; seen++; }
    for (Side sd : Side.values()) for (Card k : g.squareTrack.get(sd)) if (k != null) { if (sd == o) unseen++; if (k == c) { total++; if (sd == me) seen++; } }
    int k = total - seen; if (k <= 0) return 0; if (k >= unseen) return 1;
    double none = 1;   // hypergeometric: no copy among the hand's cards
    for (int i = 0; i < hand; i++) none *= (double) (unseen - k - i) / (unseen - i);
    return 1 - Math.max(0, none);
  }
  private String reason = "";

  // weights, adjustable for tuning with -Dai.<name>=<value> (BotMatch --vs v1 measures a change); defaults as merged
  static double w(String k, double d) { String v = System.getProperty("ai." + k); return v == null ? d : Double.parseDouble(v); }
  static final double W_DANGER = w("danger", 1.0), W_CLOSER = w("closer", 0.05), W_MIN_ORDER = w("minOrder", 0.15),
    W_MOVE_GAIN = w("moveGain", 0.2), W_AFTER = w("after", 0.7), W_COVER = w("cover", 0.25), W_SUPPORT = w("support", 0.15),
    W_NEXT = w("next", 0.4), W_STAGE = w("stage", 0.35), W_GATE = w("gate", 0.6);   // a shot set up for next turn, against one this turn
  /** Turn planner stances (bot thread, 10 Dec 2026, from CCA's Varrobot planner, PR #439): per-bot multipliers on the
   *  danger, closing-in and support weights, the worth a battle needs, and focus (a battle's worth when friends still to
   *  battle may finish the target). The defaults are the plain bot's, unchanged. */
  double kDanger = 1, kCloser = 1, kSupport = 1, minAttack = 0, focus = 0;
  /** Number of stances {@link TurnPlanner} weighs for each card. */
  static final int STANCES = 3;
  /** Standard in one of the turn's stances: 0 as it is, 1 assault (close in, gang up, accept risk), 2 advance together. */
  static HeuristicBot stance(int i) {
    HeuristicBot b = standard();
    if (i == 1) { b.kDanger = 0.4; b.kCloser = 4; b.minAttack = -0.5; b.focus = 0.6; }
    if (i == 2) { b.kDanger = 0.5; b.kCloser = 5; b.kSupport = 2; }
    return b;
  }
  private String last; private int lastHist = -1, fails;
  private final Set<Integer> moveTried = new HashSet<>(); private int moveTurn = -1;

  /** A move it proposed was not made (SeatBots: another commander moved first): it may propose that unit again. */
  void forget(int id) { moveTried.remove(id); }
  /** The last choice explained (English), or "" when it was a fallback. */
  public String reason() { return reason; }
  void setReason(String r) { reason = r == null ? "" : r; }
  /** Two-player Community Grand Battles: the two cards of a turn judged together ({@link GbPlan}); off only to measure it. */
  private boolean plan = true;
  /** The bot without the Grand Battle turn plan (the yardstick for GbPlan: GbBotTest). */
  HeuristicBot noPlan() { plan = false; return this; }

  /** The action for the decision in hand (the side to act is the decision's side). */
  public Action choose(Game g, Random r) {
    Decision d = g.decision(); int h = g.encodedHistory().size(); String key = String.valueOf(d);
    // asked the same again with nothing applied: the engine refused the last answer, so answer at random from here
    if (key.equals(last) && h == lastHist) { if (++fails > 1) { reason = ""; return RandomPlayer.choose(g, r); } } else fails = 0;
    last = key; lastHist = h; reason = "";
    try { Action a = pick(g, d, r); if (a != null) return a; } catch (RuntimeException e) { /* fall back */ }
    reason = ""; return RandomPlayer.choose(g, r);
  }

  // ================================================================ evaluation helpers

  static final double[] FACE_P = { 2 / 6.0, 1 / 6.0, 1 / 6.0 };   // infantry, cavalry, artillery faces on a die
  /** Chance one die hits a unit of this arm (sabres in melee when the attacker's type allows). */
  static double hitP(Piece attacker, Piece target, boolean melee) {
    double p = target.arm() == Arm.INFANTRY ? FACE_P[0] : target.arm() == Arm.CAVALRY ? FACE_P[1] : FACE_P[2];
    if (melee && attacker.type != null && attacker.type.sabreHits()) p += 1 / 6.0;
    return p;
  }
  static int dice(Game g, Piece a, Hex from, Hex to, boolean melee) {
    try { return Combat.diceVs(g, a, from, to, melee, true); } catch (RuntimeException e) { return 0; }
  }
  /** Expected hits of the best battle this unit could make from a hex (0 when none). */
  static double bestShot(Game g, Piece p, Hex from) {
    double best = 0;
    for (Piece t : enemies(g, p.side)) {
      int dist = Board.distance(from, t.hex);
      if (dist == 0) continue;
      boolean melee = dist == 1;
      if (!melee && (p.type == null || dist > range(p))) continue;
      double e = dice(g, p, from, t.hex, melee) * hitP(p, t, melee);
      best = Math.max(best, value(t, e));
    }
    return best;
  }
  /** Ranged reach of a unit (artillery 5, infantry 2, cavalry none); the engine checks the real rule at battle time. */
  static int range(Piece p) { if (p.type != null && p.type.range > 0) return p.type.range; return p.arm() == Arm.ARTILLERY ? 5 : p.arm() == Arm.INFANTRY ? 2 : 0; }
  /** A battle's worth: expected hits, with a bonus when they could take the target's last blocks (a banner). */
  static double value(Piece target, double expected) {
    if (expected <= 0) return 0;   // no dice, no chance of a hit (Eylau playtest, 11 Nov 2026: a 1-block target made a 0-dice battle look worth 0.5)
    double v = expected;
    if (expected >= target.blocks - 0.5) v += 1.5;
    if (target.blocks == 1) v += 0.5;
    return v;
  }
  static List<Piece> enemies(Game g, Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : g.own(s.other())) if (!p.isLeader()) l.add(p); return l; }
  static int distEnemy(Game g, Hex h, Side s) { int b = 99; for (Piece e : enemies(g, s)) b = Math.min(b, Board.distance(h, e.hex)); return b; }
  /** Expected hits the enemy could put on a unit standing on this hex next turn (adjacent melee and fire in range). */
  static double threat(Game g, Piece p, Hex at) {
    double t = 0;
    for (Piece e : enemies(g, p.side)) {
      int dist = Board.distance(at, e.hex);
      if (dist == 1) t += Math.max(1, dice(g, e, e.hex, at, true)) * hitP(e, p, true) * 0.6;
      else if (dist <= range(e) && dist > 1) t += Math.max(1, dice(g, e, e.hex, at, false)) * hitP(e, p, false) * 0.4;   // its real dice (terrain, range)
    }
    return t;
  }
  /**
   * What the enemy could bring to a hex next turn beyond what already reaches it (threatMap): infantry that moves and then
   * fires (moved fire, about half its blocks in dice), cavalry within its charge (its blocks, in melee), each discounted for
   * the chance it is ordered.
   */
  static double threatAhead(Game g, Piece p, Hex at) {
    List<Double> c = new ArrayList<>();
    for (Piece e : enemies(g, p.side)) {
      if (e.type == null || e.hex == null || e.inSquare()) continue;
      int dist = Board.distance(at, e.hex);
      if (dist <= 1 || (dist <= range(e) && e.arm() != Arm.CAVALRY)) continue;   // already in threat()
      if (e.arm() == Arm.INFANTRY && dist <= e.type.moveBattle + Math.max(1, range(e))) c.add(Math.max(1, (e.blocks + 1) / 2 - terrainCover(g, at) / 2) * hitP(e, p, false) * 0.4);
      else if (e.arm() == Arm.CAVALRY && dist <= e.type.moveBattle + 1) c.add(Math.max(1, e.blocks - terrainCover(g, at) / 2) * hitP(e, p, true) * 0.6);
    }
    c.sort(Collections.reverseOrder()); double t = 0; for (int i = 0; i < Math.min(3, c.size()); i++) t += c.get(i);   // a turn's orders: the top three
    return W_AHEAD * t;
  }
  static boolean weak(Piece p) { return p.type != null && (p.blocks <= 1 || (p.blocks <= 2 && p.full() >= 4)); }
  /** Friendly units next to a hex (support: two or more let a unit ignore a flag). */
  static int support(Game g, Side s, Hex h, Piece self) {
    int n = 0; for (Hex x : g.board.neighbours(h)) { Piece u = g.unitAt(x); if (u != null && u.side == s && u != self) n++; } return n;
  }
  /** Distance to the nearest objective hex the side scores (0 if none in the scenario). */
  static int distObjective(Game g, Side s, Hex h) {
    List<Hex> l = g.scenario.turnStartObjectives.get(s); if (l == null || l.isEmpty()) return 0;
    int b = 99; for (Hex o : l) b = Math.min(b, Board.distance(h, o)); return b;
  }
  static boolean onObjective(Game g, Piece u) {
    for (List<Hex> l : g.scenario.turnStartObjectives.values()) if (l != null && l.contains(u.hex)) return true;
    return false;
  }
  static int terrainCover(Game g, Hex h) {
    switch (g.board.terrain(h)) { case FOREST: case TOWN: case CHURCH: return 2; case HILL: return 1; default: return 0; }
  }

  // ================================================================ decisions

  Action pick(Game g, Decision d, Random r) {
    Side s = d.side;
    if (plan) { Action a = GbPlan.pick(this, g, d); if (a != null) return a; }   // a two-player Community Grand Battle: the turn's two cards together
    switch (d.kind) {
      case PLAY_CARD: { Card c = cardKeep ? playCard(g, s, d.cards) : bestCard(g, s, d.cards); reason = "plays " + c.title + " (" + String.format(Locale.ROOT, "%.1f", cardScore(g, s, c)) + " expected hits from the units it can order)"; return new Action(Action.Type.PLAY_CARD, c.name()); }
      case CHOOSE_CARD: {
        if (d.cards.isEmpty() && d.canDecline) { reason = "has no card to play"; return new Action(Action.Type.DECLINE); }
        if (d.msg != null && "prompt.gbCorpsDiscard".equals(d.msg.key)) {   // a Corps Commander discarding down (Q41): his weakest card
          Card w = null; double wv = Double.MAX_VALUE; for (Card c : d.cards) { double v = cardScore(g, s, c); if (v < wv) { wv = v; w = c; } }
          reason = "discards " + w.title; return new Action(Action.Type.CHOOSE_CARD, w.name());
        }
        Card c = bestCard(g, s, d.cards); reason = "keeps " + c.title; return new Action(Action.Type.CHOOSE_CARD, c.name()); }
      case ORDER_SECTION: {
        String b = null; double bv = -1;
        for (String o : d.options) { double v = sectionValue(g, s, Board.Flank.valueOf(o), 4); if (v > bv) { bv = v; b = o; } }
        reason = "orders the " + b.toLowerCase(Locale.ROOT) + " section"; return new Action(Action.Type.ORDER_SECTION, b);
      }
      case ORDER: return order(g, d);
      case MOVE: return move(g, d);
      case COMBAT: return combat(g, d);
      case BATTLE_BACK: {
        for (String o : d.options) if (o.startsWith("BB:TAC:BATTLE_BACK_BONUS")) { reason = "battles back with Battle Back Bonus"; return new Action(Action.Type.RESPOND, o); }
        if (g.option(Game.BB_ASK) && d.options.contains("BB:NO") && !d.pieces.isEmpty() && !d.hexes.isEmpty()) {
          // core "Battle back or decline": a weakened attacker that the battle back is unlikely to eliminate, but could flag away,
          // is kept in reach of the units around it (declining leaves it standing next to them for the next turn)
          Piece du = g.piece(d.pieces.get(0)), a = g.unitAt(d.hexes.get(0));
          if (du != null && a != null && a.side != du.side && !a.isLeader()) {
            int n = Combat.dice(g, du, du.hex, a.hex, true, false, null);
            int around = 0; for (Hex x : g.board.neighbours(a.hex)) { Piece u = g.unitAt(x); if (u != null && u.side == du.side && u != du && !u.isLeader()) around++; }
            if (a.blocks <= 2 && around >= 1 && n * hitP(du, a, true) < 0.5 * a.blocks) { reason = "declines to battle back, keeping the weakened attacker in reach"; return new Action(Action.Type.RESPOND, "BB:NO"); }
          }
        }
        reason = "battles back"; return new Action(Action.Type.RESPOND, d.options.contains("BB:YES") ? "BB:YES" : d.options.get(0));
      }
      case LEADER_CHECK: reason = "checks for leader casualties"; return new Action(Action.Type.RESPOND, "LEADER_CHECK");
      case IGNORE_FLAGS: return ignore(g, d);
      case RETREAT: case LEADER_RETREAT: return retreat(g, d);
      case ADVANCE: {
        if (d.hexes.isEmpty()) return new Action(Action.Type.DECLINE);
        Piece p = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
        Hex b = null; double bv = -99;
        boolean cmp = wertingen && p != null && p.arm() != Arm.CAVALRY;
        for (Hex h : d.hexes) { double v = p == null ? 0 : cmp ? holdValue(g, p, h) : bestShot(g, p, h) - 0.5 * threat(g, p, h); if (v > bv) { bv = v; b = h; } }
        if (cmp && d.canDecline && bv < holdValue(g, p, p.hex) + 0.1) { reason = "holds its ground (no better ground ahead)"; return new Action(Action.Type.DECLINE); }
        if (p != null && p.arm() != Arm.CAVALRY && bv < 0.3 && d.canDecline) { reason = "holds its ground"; return new Action(Action.Type.DECLINE); }
        reason = "takes ground"; return new Action(Action.Type.ADVANCE, b.toString());
      }
      case BONUS_ATTACK: {
        Piece p = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
        Hex b = null; double bv = -1;
        for (Hex h : d.hexes) { Piece t = g.unitAt(h); if (t == null || p == null || dice(g, p, p.hex, h, true) <= 0) continue; double v = value(t, dice(g, p, p.hex, h, true) * hitP(p, t, true)); if (v > bv) { bv = v; b = h; } }   // never a 0-dice battle
        if (wertingen && p != null && p.arm() == Arm.CAVALRY) {   // infantry that can form square takes the charge on one die, and battles first (Wertingen, 13.4.410)
          b = null; bv = 0.15;
          for (Hex h : d.hexes) { Piece t = g.unitAt(h); if (t == null || t.isLeader()) continue; int dc = dice(g, p, p.hex, h, true); if (dc <= 0) continue;
            boolean sq = maySquare(g, t); if (sq) dc = 1;
            double v = value(t, dc * hitP(p, t, true)) - (sq ? 0.5 * hitP(t, p, true) : 0); if (v > bv) { bv = v; b = h; } }
          if (b == null) { reason = "no bonus attack worth the risk"; return new Action(Action.Type.DECLINE); }
        }
        if (b == null) { reason = "no bonus attack"; return new Action(Action.Type.DECLINE); }
        reason = "bonus attack on the weakest target"; return new Action(Action.Type.BONUS_ATTACK, b.toString());
      }
      case SELECT_PIECE:
        if (d.msg != null && d.msg.key.equals("prompt.shortSupply")) return shortSupplyPick(g, d);
        if (d.msg != null && d.msg.key.equals("prompt.mergeUnit") && !d.pieces.isEmpty()) {   // PF02: the unit farthest from the enemy joins
          int b = d.pieces.get(0); for (int id : d.pieces) if (!g.adjacentToEnemyUnit(g.piece(id).hex, d.side)) { b = id; break; }
          reason = "joins " + g.piece(b).label() + " to its neighbour"; return new Action(Action.Type.SELECT_PIECE, String.valueOf(b));
        }
        return selectPiece(g, d);
      case SELECT_HEX:
        if (d.msg != null && (d.msg.key.equals("prompt.shortSupplyHex") || d.msg.key.equals("prompt.tacHex.SHORT_SUPPLY"))) return shortSupplyPlace(g, d);
        if (d.msg != null && d.msg.key.equals("prompt.tacHex.RESERVES") && !d.pieces.isEmpty() && !d.hexes.isEmpty()) {
          Piece p = g.piece(d.pieces.get(0)); Hex b = null; double bv = -99;
          for (Hex h : d.hexes) { double v = hexValue(g, p, h); if (v > bv) { bv = v; b = h; } }
          reason = "brings " + p.label() + " forward to " + b; return new Action(Action.Type.SELECT_HEX, b.toString());
        }
        if (d.msg != null && !d.hexes.isEmpty() && (d.msg.key.equals("prompt.entryHex") || d.msg.key.equals("prompt.arrivalLeader") || d.msg.key.equals("prompt.arrivalUnit"))) return placeHex(g, d);
        if (d.msg != null && d.msg.key.equals("prompt.motherRussia.SABRE") && !d.hexes.isEmpty()) {   // field works where they save most: the unit under most threat, guns and objectives first
          Hex b = null; double bv = -99;
          for (Hex h : d.hexes) {
            Piece u = g.unitAt(h); if (u == null) continue;
            double v = threat(g, u, h) * (u.arm() == Arm.ARTILLERY ? 1.3 : 1.0) + (onObjective(g, u) ? 0.5 : 0) + (distEnemy(g, h, s) <= 2 ? 0.2 : 0) + 0.05 * u.blocks;
            if (v > bv) { bv = v; b = h; }
          }
          if (b == null) b = d.hexes.get(0);
          reason = "Mother Russia: field works at " + b; return new Action(Action.Type.SELECT_HEX, b.toString());
        }
        if (d.msg != null && d.msg.key.equals("prompt.motherRussia.CAVALRY") && !d.hexes.isEmpty()) {   // a Cossack: near the enemy, not in reach of it, supported
          Hex b = null; double bv = -99;
          for (Hex h : d.hexes) { double v = -Math.abs(distEnemy(g, h, s) - 3) + 0.3 * support(g, s, h, null) + 0.2 * terrainCover(g, h); if (v > bv) { bv = v; b = h; } }
          reason = "places the Cossacks at " + b + ", near the enemy but out of its reach"; return new Action(Action.Type.SELECT_HEX, b.toString());
        }
        if (d.msg != null && (d.msg.key.equals("prompt.fmDeploy") || d.msg.key.equals("prompt.fmCounter")) && !d.hexes.isEmpty()) return flankDeploy(g, d);
        return null;
      case RESPOND: return respond(g, d, r);
      default: return null;   // SELECT_HEX, ASSIGN and the rest: a random legal choice
    }
  }


  // ---------------------------------------------------------------- GX02 Waterloo: the Prussian Flank March (Mark, 6 Nov 2026: the scenario's own rules)
  /** The piece a Flank March deployment prompt is about (its Msg argument). */
  static Piece msgPiece(Game g, Decision d) {
    if (d.msg != null) for (Object a : d.msg.args) if (a instanceof Msg.P) return g.piece(((Msg.P) a).id);
    return null;
  }
  /**
   * Free deployments when the march arrives. Prussian units (placed on the Flank March hexes; they count as moved and may
   * battle, not move): the hex with the best battle from it, less the danger, with support and the objectives near
   * (Plancenoit, Frischermont). The French counter-deployment (two Line units and a Leader on the Plancenoit buildings
   * or next to them): the buildings first, which deny the Prussians up to four banners, then the best hex. Leaders:
   * onto the friendly unit with the best battle, or the most useful hex.
   */
  Action flankDeploy(Game g, Decision d) {
    Piece p = msgPiece(g, d); Side s = d.side; boolean counter = d.msg.key.equals("prompt.fmCounter");
    Hex b = null; double bv = -1e9;
    for (Hex h : d.hexes) {
      double v;
      if (p == null) v = 0;
      else if (p.isLeader()) { Piece u = g.unitAt(h); v = u != null && u.side == s ? 1 + bestShot(g, u, h) + (u.blocks < u.type.blocks ? 0 : 0.2) : -distEnemy(g, h, s) * 0.05; }
      else v = hexValue(g, p, h) + (counter && g.scenario.counterHexes.contains(h) ? 3 : 0);
      if (v > bv) { bv = v; b = h; }
    }
    String who = p == null ? "a unit" : p.label();
    reason = counter ? (g.scenario.counterHexes.contains(b) ? "holds Plancenoit with " + who + " at " + b : "places " + who + " by Plancenoit at " + b)
        : (p != null && p.isLeader() ? "deploys " + who + " with the unit at " + b : String.format(Locale.ROOT, "deploys %s at %s (%.1f)", who, b, bv));
    return new Action(Action.Type.SELECT_HEX, b.toString());
  }
  /** A Prussian square's own die: melee when it pays, stay in square (ordered) with enemy cavalry next to it, otherwise leave square so the die goes back to the order roll. */
  Action flankSquare(Game g, Decision d) {
    List<String> o = d.options; Piece p = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
    double shot = p == null ? 0 : bestShot(g, p, p.hex);
    if (o.contains("FM_SQ_MELEE") && shot >= 0.5) { reason = "the square melees"; return new Action(Action.Type.RESPOND, "FM_SQ_MELEE"); }
    if (o.contains("FM_SQ_LEAVE") && p != null && !cavalryNear(g, p, 3)) { reason = "leaves square: no enemy cavalry near"; return new Action(Action.Type.RESPOND, "FM_SQ_LEAVE"); }
    if (o.contains("FM_SQ_ORDER") && shot > 0) { reason = "orders the square to battle"; return new Action(Action.Type.RESPOND, "FM_SQ_ORDER"); }
    reason = "the square holds"; return new Action(Action.Type.RESPOND, o.contains("FM_SQ_SKIP") ? "FM_SQ_SKIP" : o.get(0));
  }
  static boolean cavalryNear(Game g, Piece p, int within) {
    for (Piece e : enemies(g, p.side)) if (e.arm() == Arm.CAVALRY && e.hex != null && Board.distance(e.hex, p.hex) <= within) return true;
    return false;
  }

  // ---------------------------------------------------------------- cards

  /** Expected-hit value of the units a section card could order there (the best `orders` of them). */
  double sectionValue(Game g, Side s, Board.Flank f, int n) {
    List<Double> v = new ArrayList<>();
    for (Piece p : g.own(s)) {
      if (p.isLeader() || !g.board.flanks(p.hex, s).contains(f)) continue;
      v.add(unitPotential(g, p));
    }
    v.sort(Collections.reverseOrder());
    double t = 0; for (int i = 0; i < Math.min(n, v.size()); i++) t += v.get(i);
    return t;
  }
  /**
   * Whether the unit could still battle after moving {@code len} hexes to {@code h}: the engine's own rule
   * (Game.battleAllowedAfterMove, with this turn's card and Leader) and its terrain stop (Game.recheckBattle: woods for
   * all but Light Infantry, a town or church without Loop-Hole Buildings).
   */
  static boolean canBattleAfter(Game g, Piece p, Hex h, int len) {
    if (p.type == null || len <= 0) return true;
    Board.Terrain t = g.board.terrain(h);
    if ((t == Board.Terrain.FOREST && !p.type.is(Types.Trait.LIGHT_INF)) || ((t == Board.Terrain.TOWN || t == Board.Terrain.CHURCH) && !p.loopHoles())) return false;
    Piece l = g.leaderAt(p.hex); boolean led = l != null && l.side == p.side;
    int was = p.moved; p.moved = len;
    try { return g.battleAllowedAfterMove(p, led); } catch (RuntimeException e) { return true; } finally { p.moved = was; }
  }
  /** What ordering this unit would likely achieve: its best battle now, or one after a move, or getting out of danger. */
  double unitPotential(Game g, Piece p) {
    double now = shotFrom(g, p, p.hex);
    double after = 0, approach = 0; boolean gb = plan && GbPlan.on(g); int dNow = gb ? distEnemy(g, p.hex, p.side) : 0;
    // realMoves (13 Nov 2026): a unit is worth ordering for what the move step would actually do with it, judged the same
    // way (half of all ordered infantry did nothing when the two steps judged differently)
    double here = realMoves ? hexValue(g, p, p.hex) : 0;
    try {
      for (Map.Entry<Hex, Integer> e : reach(g, p).entrySet()) {
        Hex h = e.getKey();
        if (!realMoves) after = Math.max(after, bestShot(g, p, h) * W_AFTER);
        else if (!h.equals(p.hex)) after = Math.max(after, hexValue(g, p, h, e.getValue()) - here);   // the move step's own gain
        if (gb) approach = Math.max(approach, GbPlan.W_APPROACH * (Math.max(0, dNow - GbPlan.FAR) - Math.max(0, distEnemy(g, h, p.side) - GbPlan.FAR)));
      }
    } catch (RuntimeException e) { /* none */ }
    if ((pace || paceNeed) && !realMoves && !weak(p) && paceIdle(g, p.side) >= 3) {   // a stalled battle: units worth ordering to close in
      int d0 = distEnemy(g, p.hex, p.side);
      try { for (Hex h : reach(g, p).keySet()) approach = Math.max(approach, W_CLOSER * Math.min(6, paceIdle(g, p.side) - 2) * Math.max(0, d0 - Math.max(2, distEnemy(g, h, p.side)))); } catch (RuntimeException e) { /* none */ }
    }
    double escape = p.blocks < p.type.blocks && threat(g, p, p.hex) >= p.blocks - 0.5 ? 0.6 : 0;
    if (withdraw && weak(p)) { double th = threat(g, p, p.hex) + (threatMap ? threatAhead(g, p, p.hex) : 0); if (th >= 0.3) escape = Math.max(escape, 0.6 + W_WITHDRAW * Math.min(1.5, th)); }
    double objective = distObjective(g, p.side, p.hex) > 0 && distObjective(g, p.side, p.hex) <= 2 ? 0.4 : 0;
    if (realMoves && after <= W_MOVE_GAIN) after = 0;   // the move step would not move it
    return Math.max(Math.max(now, after), approach) + escape + objective;
  }
  double cardScore(Game g, Side s, Card c) {
    boolean[] j = JUDGING_CARDS.get(); boolean was = j[0]; j[0] = true;
    try { return cardScore0(g, s, c); } finally { j[0] = was; }
  }
  private double cardScore0(Game g, Side s, Card c) {
    if (c.section) {
      double v = 0;
      for (Board.Flank f : Board.Flank.values()) { int o = c.orders(f); if (o == 0) continue; v += sectionValue(g, s, f, o < 0 ? 6 : o); }
      if (c.isScout() && g.scenario.scoutBanner.contains(s)) v += 2.0;
      if (c.isScout()) v += 0.3;
      return v;
    }
    if (c.isTakeCommand()) {
      double best = 0;
      for (Piece l : g.own(s)) if (l.isLeader() && (c.takeCommandFlank() == null || g.board.flanks(l.hex, s).contains(c.takeCommandFlank()))) {
        double v = 0; Piece u = g.unitAt(l.hex); if (u != null && u.side == s) v += unitPotential(g, u);
        for (Hex n : g.board.neighbours(l.hex)) { Piece x = g.unitAt(n); if (x != null && x.side == s) v += 0.6 * unitPotential(g, x); }
        best = Math.max(best, v);
      }
      return best;
    }
    switch (c) {
      case CAVALRY_CHARGE: return armValue(g, s, Arm.CAVALRY, 4) * 1.4;
      // the cards with a condition on the units are valued by what the units can do under it, not by what they could do
      // on any card (Rolica playtest, 12 Nov 2026: Fire and Hold played with nothing in range, Bayonet Charge with no
      // unit able to reach a melee: "no player ever plays like the bot did")
      case BAYONET_CHARGE: return chargeValue(g, s, Arm.INFANTRY, 4) * 1.2;
      case FIRE_AND_HOLD: { List<Double> v = new ArrayList<>(); for (Piece p : g.own(s)) if (p.arm() == Arm.INFANTRY || p.arm() == Arm.ARTILLERY) { double b = bestShot(g, p, p.hex); if (b > 0) v.add(b * 1.25); }
        v.sort(Collections.reverseOrder()); double t = 0; for (int i = 0; i < Math.min(4, v.size()); i++) t += v.get(i); return t; }
      case BOMBARD: return armValue(g, s, Arm.ARTILLERY, 4) * 1.1;
      case GIVE_THEM_COLD_STEEL: { double v = 0; for (Piece p : g.own(s)) if (!p.isLeader() && distEnemy(g, p.hex, s) == 1) v += bestShot(g, p, p.hex) + 0.3; return v; }
      case LEADERSHIP: case LA_GRANDE_MANOEUVRE: return sectionValue(g, s, Board.Flank.CENTER, 3) + 1.0;
      case FORCE_MARCH: return 1.5;
      case ELAN: return 2.5;
      case COUNTER_ATTACK: return 2.0;
      case RALLY: { double dmg = 0; for (Piece p : g.own(s)) if (!p.isLeader() && p.blocks < p.type.blocks) dmg += Math.min(2, p.type.blocks - p.blocks) * 0.7; return 0.5 + Math.min(4, dmg); }
      case SHORT_SUPPLY: return shortSupplyBest(g, s, null) == null ? 0 : shortSupplyValue(g, s, shortSupplyBest(g, s, null));
      case FIRST_STRIKE: return 0.2;   // kept for the defence
      default: return 1.0;
    }
  }
  /** The best melee each unit of an arm could fight this turn (from where it stands or a hex it can reach), top n summed. */
  double chargeValue(Game g, Side s, Arm a, int n) {
    List<Double> v = new ArrayList<>();
    for (Piece p : g.own(s)) {
      if (p.arm() != a || p.hex == null) continue;
      double best = meleeShot(g, p, p.hex);
      try { for (Hex h : reach(g, p).keySet()) best = Math.max(best, meleeShot(g, p, h)); } catch (RuntimeException e) { /* none */ }
      if (best > 0) v.add(best);
    }
    v.sort(Collections.reverseOrder()); double t = 0; for (int i = 0; i < Math.min(n, v.size()); i++) t += v.get(i); return t;
  }
  static double meleeShot(Game g, Piece p, Hex from) {
    double best = 0;
    for (Piece t : enemies(g, p.side)) if (Board.distance(from, t.hex) == 1) best = Math.max(best, value(t, dice(g, p, from, t.hex, true) * hitP(p, t, true)));
    return best;
  }
  double armValue(Game g, Side s, Arm a, int n) {
    List<Double> v = new ArrayList<>(); for (Piece p : g.own(s)) if (p.arm() == a) v.add(unitPotential(g, p));
    v.sort(Collections.reverseOrder()); double t = 0; for (int i = 0; i < Math.min(n, v.size()); i++) t += v.get(i); return t;
  }
  /** cardKeep's play: the best card less what it is worth kept (a tie with nothing to do goes to the smallest card). */
  Card playCard(Game g, Side s, List<Card> cs) { Card b = null; double bv = Double.NEGATIVE_INFINITY; for (Card c : cs) { double v = cardScore(g, s, c) - W_KEEP * 0.5 * keepValue(c); if (v > bv) { bv = v; b = c; } } return b; }
  Card bestCard(Game g, Side s, List<Card> cs) { Card b = null; double bv = -1; for (Card c : cs) { double v = cardScore(g, s, c); if (v > bv) { bv = v; b = c; } } return b; }

  // ---------------------------------------------------------------- orders, moves, battles

  Action order(Game g, Decision d) {
    Side s = d.side;
    // Leader Bonus Orders is played while ordering in games with LBO_ORDERING (it is no longer in the window before the
    // orders): as there, on a unit worth the extra order
    for (String x : g.tacDuringMove(s)) {
      String[] f = Tactics.seatOf(x)[0].split(":");
      if (f.length < 3 || !f[1].equals("LEADER_BONUS_ORDERS")) continue;
      Piece u = g.piece(Integer.parseInt(f[2]));
      if (u != null && u.hex != null && !u.isLeader() && unitPotential(g, u) >= 0.8) { reason = "Leader Bonus Orders for " + u.label(); return new Action(Action.Type.RESPOND, x); }
    }
    List<Piece> cand = new ArrayList<>(); for (int id : d.pieces) { Piece p = g.piece(id); if (!p.ordered) cand.add(p); }
    if (cand.isEmpty() || d.max == 0) { reason = "orders done"; return new Action(Action.Type.ORDERS_DONE); }
    if (g.takeCommandLeaderPending()) {   // Take Command: the Leader with the most around him
      Piece b = null; double bv = -1;
      for (Piece p : cand) if (p.isLeader()) { double v = 0; Piece u = g.unitAt(p.hex); if (u != null && u.side == s) v += unitPotential(g, u); for (Hex n : g.board.neighbours(p.hex)) { Piece x = g.unitAt(n); if (x != null && x.side == s) v += unitPotential(g, x); } if (v > bv) { bv = v; b = p; } }
      if (b == null) b = cand.get(0);
      reason = "takes command with " + b.name; return new Action(Action.Type.ORDER, String.valueOf(b.id));
    }
    Piece b = null; double bv = W_MIN_ORDER;
    for (Piece p : cand) { if (p.isLeader() || (spareReal && !worthSpare(g, p))) continue; double v = unitPotential(g, p); if (v > bv) { bv = v; b = p; } }
    if (b == null && reactions) {   // orders to spare are free (cc-ue-issues #19): a lone Leader rejoins a unit, any other unit may yet move
      for (Piece p : cand) if (p.isLeader()) { Piece u = g.unitAt(p.hex); if (u != null && u.side == s) continue;
        int df = LookaheadBot.distFriend(g, p.hex, s, p); if (df >= 2 && df < 99) { reason = "orders " + p.name + " to rejoin his units"; return new Action(Action.Type.ORDER, String.valueOf(p.id)); } }
      // a unit only when it has something to gain (cc-ue-issues #24: units ordered just to stand)
      for (Piece p : cand) if (!p.isLeader() && !p.inSquare() && unitPotential(g, p) > 0 && (!spareReal || worthSpare(g, p))) { reason = "orders " + p.label() + " (orders to spare)"; return new Action(Action.Type.ORDER, String.valueOf(p.id)); }
    }
    if (b == null) { reason = "no unit worth ordering"; return new Action(Action.Type.ORDERS_DONE); }
    reason = "orders " + b.label() + String.format(Locale.ROOT, " (%.1f expected)", bv);
    if (b.inSquare() && !g.adjacentEnemyCavalry(b.hex, s)) return new Action(Action.Type.ORDER, String.valueOf(b.id), "unsquare");
    return new Action(Action.Type.ORDER, String.valueOf(b.id));
  }

  /** A hex's worth to a unit standing there: its best battle, less the danger, plus cover, support and objectives. */
  double hexValue(Game g, Piece p, Hex h) { return hexValue(g, p, h, h.equals(p.hex) ? 0 : 1); }
  /**
   * The same, for a hex {@code len} hexes away along the unit's path (Game.reachable's value): a unit that may not battle
   * after moving that far (Light Infantry 2 hexes, Line Infantry 2, Foot Artillery any; woods or a town where it stops)
   * counts no shot there (bot thread, 13 Nov 2026: ordered Light Infantry moved and fired in 2% of turns; the bot judged
   * every move as 1 hex, so it walked units 2 hexes "to fire" and then could not).
   */
  double hexValue(Game g, Piece p, Hex h, int len) {
    // a unit judged at a new hex has moved there: moved fire is halved and artillery that moves cannot fire (Mark's
    // Game 004: Light Infantry left a 5-dice hill for 3 dice in the open; the Foot Artillery stepped off its ridge)
    int was = p.moved; if (!h.equals(p.hex) && p.moved == 0) p.moved = realMoves ? Math.max(1, len) : 1;
    double shot; try { shot = h.equals(p.hex) || !realMoves || canBattleAfter(g, p, h, len) ? shotFrom(g, p, h) : -1; } finally { p.moved = was; }
    // no battle after this move: what the hex sets up instead, a standing shot next turn, discounted (the enemy moves
    // first); before 13 Nov 2026 the bot wrongly counted this turn's shot, which was its only reason to advance
    if (shot < 0) { int w2 = p.moved; p.moved = 0; try { shot = W_NEXT * shotFrom(g, p, h); } finally { p.moved = w2; } }
    // staging (Mark, 13 Nov 2026, "Why Attack?": mass 3-4 hexes from the enemy, out of musket range, close enough to strike
    // together with a momentum card): infantry and cavalry value that band; from further back, a pull towards it
    if (staging && p.arm() != Arm.ARTILLERY && !h.equals(p.hex)) {
      int de = distEnemy(g, h, p.side), dn = distEnemy(g, p.hex, p.side);
      double band = de == 3 || de == 4 ? W_STAGE : de >= 5 ? -0.08 * Math.min(6, de - 4) : 0;
      double now = dn == 3 || dn == 4 ? W_STAGE : dn >= 5 ? -0.08 * Math.min(6, dn - 4) : 0;
      shot += band - now;
      // the musket gate ("Why Attack?": do not enter Musket range without at least two cards that can order units in that
      // section; stopping under musket fire is costly): a penalty, not a ban, so a strike this turn can still outweigh it
      if (musketGate && de <= 2 && dn >= 3 && sectionCards(g, p.side, h) < 2) shot -= W_GATE;
    }
    if (waves && p.arm() != Arm.ARTILLERY && !h.equals(p.hex)) {
      int de = distEnemy(g, h, p.side), dn = distEnemy(g, p.hex, p.side), cards = sectionCards(g, p.side, h);
      if (de <= 2 && dn >= 3) shot += cards >= 2 ? W_WAVE : cards == 1 ? -0.5 * W_WAVE : -1.3 * W_WAVE;   // launch a wave only with the cards to carry it
      if (dn <= 2 && de >= 3 && sectionCards(g, p.side, p.hex) == 0 && p.arm() == Arm.INFANTRY && terrainCover(g, p.hex) == 0 && !onObjective(g, p))
        shot += W_WAVE * (p.blocks < p.full() ? 1.5 : 0.7);   // the wave is spent: out of range (infantry in the open, not on an objective)
    }
    double th = threat(g, p, h) + (threatMap ? threatAhead(g, p, h) : 0);
    double danger = kDanger * W_DANGER * th * (p.blocks <= 2 ? 1.2 : 0.7) * (withdraw && weak(p) ? 1 + W_WITHDRAW : 1);
    int idle = paceIdle(g, p.side);
    if (idle >= 3 && !weak(p)) danger *= Math.max(0.4, 1 - W_IDLE * (idle - 2));   // weak units still get out (withdraw)
    double cover = W_COVER * terrainCover(g, h) + kSupport * W_SUPPORT * Math.min(2, support(g, p.side, h, p));
    int dObj = distObjective(g, p.side, h); double obj = dObj == 0 ? 0 : Math.max(0, 0.6 - 0.15 * dObj);
    double closer = -kCloser * W_CLOSER * distEnemy(g, h, p.side) * (idle >= 3 && !weak(p) ? 1 + Math.min(6, idle - 2) : 1);
    if (plan && GbPlan.on(g)) closer -= GbPlan.W_APPROACH * Math.max(0, distEnemy(g, h, p.side) - GbPlan.FAR);   // a Grand Battle's wide board: close the distance
    if (p.arm() == Arm.ARTILLERY && distEnemy(g, h, p.side) == 1) danger += 1.0;
    return shot - danger + cover + obj + closer;
  }

  Action move(Game g, Decision d) {
    if (moveTurn != g.turn()) { moveTried.clear(); moveTurn = g.turn(); }
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      if (moveTried.contains(id) || p.moved > 0 || p.moveDone || p.isLeader()) continue;
      moveTried.add(id);
      double here = hexValue(g, p, p.hex); Hex best = null; double bv = here + W_MOVE_GAIN;
      Map<Hex, Integer> reach = g.reachable(p);
      for (Map.Entry<Hex, Integer> e : reach.entrySet()) { Hex h = e.getKey(); if (h.equals(p.hex)) continue; double v = realMoves ? hexValue(g, p, h, e.getValue()) : hexValue(g, p, h); if (v > bv) { bv = v; best = h; } }
      if (best != null) { reason = "moves " + p.label() + " to " + best + String.format(Locale.ROOT, " (%.1f there against %.1f)", bv, here); return new Action(Action.Type.MOVE, String.valueOf(id), best.toString()); }
    }
    for (int id : d.pieces) {   // Leaders: join the most useful friendly unit within reach that has none
      Piece l = g.piece(id);
      if (!l.isLeader() || moveTried.contains(id) || l.moved > 0 || l.moveDone) continue;
      moveTried.add(id);
      Piece cur = g.unitAt(l.hex);
      if (cur != null && cur.side == l.side && cur.blocks <= 2 && distEnemy(g, l.hex, l.side) <= 1) {   // a weak unit in contact: to a sounder one (Game 004: Delaborde rode a 2-block unit for three turns)
        Hex safe = null; int sb = cur.blocks;
        for (Hex h : g.reachable(l).keySet()) { Piece u = g.unitAt(h); if (u == null || u.side != l.side || g.leaderAt(h) != null || h.equals(l.hex)) continue; if (u.blocks > sb) { sb = u.blocks; safe = h; } }
        if (safe != null) { reason = l.name + " leaves a weak unit for a sounder one"; return new Action(Action.Type.MOVE, String.valueOf(id), safe.toString()); }
        continue;
      }
      if (cur != null && cur.side == l.side && distEnemy(g, l.hex, l.side) <= 3) continue;
      Hex best = null; int bv = 99;
      for (Hex h : g.reachable(l).keySet()) { Piece u = g.unitAt(h); if (u == null || u.side != l.side || g.leaderAt(h) != null) continue; int v = distEnemy(g, h, l.side); if (v < bv) { bv = v; best = h; } }
      if (best != null && !best.equals(l.hex)) { reason = l.name + " joins a unit nearer the fight"; return new Action(Action.Type.MOVE, String.valueOf(id), best.toString()); }
    }
    reason = "moves done"; return new Action(Action.Type.MOVES_DONE);
  }

  /** A battle's worth to the first level: expected hits and the banner bonus, less the battle back and a First Strike, with the switched-on terms; NaN when it would roll no dice. */
  public double battleScore(Game g, Piece p, Hex h, List<Integer> mine) {
    Piece t = g.unitAt(h); boolean melee = Board.distance(p.hex, h) == 1;
    if (dice(g, p, p.hex, h, melee) <= 0) return Double.NaN;   // never a battle that rolls no dice (Eylau playtest, 11 Nov 2026: a square attacked uphill)
    if (wertingen && squareMelee(g, p, h)) return Double.NaN;
    if (artyGate && !artyAttackOk(g, p, h, mine)) return Double.NaN;
    double e = t == null ? 0.3 : dice(g, p, p.hex, h, melee) * hitP(p, t, melee);
    double v = t == null ? 0.3 : value(t, e);
    if (melee && t != null) v -= 0.3 * dice(g, t, h, p.hex, true) * hitP(t, p, true);   // its battle back
    // First Strike: the target battles first, at the chance the other side holds one (counted from what we have seen)
    if (melee && t != null && countCards) v -= 0.7 * holds(g, p.side, Card.FIRST_STRIKE) * dice(g, t, h, p.hex, true) * hitP(t, p, true);
    if (bannerRisk && melee && t != null && !t.isLeader() && p.type != null) v -= W_BANNER_RISK * loseChance(g, p, t, h);
    if (t != null) v += adjust(g, p, p.hex, t, h, melee, mine);
    if (focus > 0 && t != null && !t.isLeader() && t.type != null) v += focus * focusGain(g, p, t, h, mine);
    return v;
  }
  /** Ganging up: how much likelier the target falls this turn when our other ordered units still to battle add their
   *  dice, in banners (a wounded target counts a little too). */
  double focusGain(Game g, Piece p, Piece t, Hex h, List<Integer> mine) {
    boolean melee = Board.distance(p.hex, h) == 1;
    int n = dice(g, p, p.hex, h, melee); double ph = hitP(p, t, melee), extra = 0;
    for (int id : mine) { Piece o = g.piece(id); if (o == p || o.battled || o.hex == null || o.type == null) continue;
      int dd = Board.distance(o.hex, h); if (dd >= 1 && dd <= range(o)) extra += Math.max(0, dice(g, o, o.hex, h, dd == 1)); }
    double gain = 0;
    if (extra > 0) gain += 2.5 * (atLeast(n + (int) Math.round(extra), ph, t.blocks) - atLeast(n, ph, t.blocks));
    if (t.blocks < t.full()) gain += 0.3 * (t.full() - t.blocks);
    return gain;
  }
  static double atLeast(int n, double p, int k) { double v = 0; for (int i = k; i <= n; i++) v += binom(n, i) * Math.pow(p, i) * Math.pow(1 - p, n - i); return v; }

  Action combat(Game g, Decision d) {
    Piece bp = null; Hex bh = null; double bv = minAttack;
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      if (humanTarget) {   // this unit's target as the players would pick it; its worth still judged by battleScore
        Hex th = null; double tu = Double.NEGATIVE_INFINITY;
        for (Hex h : Combat.targets(g, p)) {
          if (Double.isNaN(battleScore(g, p, h, d.pieces))) continue;
          double u = humanUtility(g, p, h); if (u > tu) { tu = u; th = h; }
        }
        if (th == null) continue;
        double v = battleScore(g, p, th, d.pieces);
        if (v > bv) { bv = v; bp = p; bh = th; }
        continue;
      }
      for (Hex h : Combat.targets(g, p)) {
        double v = battleScore(g, p, h, d.pieces); if (Double.isNaN(v)) continue;
        if (v > bv) { bv = v; bp = p; bh = h; }
      }
    }
    if (bp == null) { reason = "combat done"; return new Action(Action.Type.COMBAT_DONE); }
    reason = bp.label() + " battles " + bh + String.format(Locale.ROOT, " (%.1f)", bv);
    return new Action(Action.Type.ATTACK, String.valueOf(bp.id), bh.toString());
  }

  /** The artyRule and cavRank terms for a battle of p against t (0 when both are off). */
  double adjust(Game g, Piece p, Hex from, Piece t, Hex h, boolean melee, List<Integer> mine) {
    double v = 0; int dc = dice(g, p, from, h, melee); int sup = support(g, t.side, h, t);
    boolean holdsFlags = flagsIgnored(g, t) > 0;
    if (artyRule && p.arm() == Arm.ARTILLERY) {
      if (t.arm() == Arm.ARTILLERY && dc <= 2 && t.blocks > 1 && sup >= 2) v -= 0.7 * dc * hitP(p, t, melee);   // cheap counter-battery: little left of it
      if (!holdsFlags) {
        double flag = 1 - Math.pow(5 / 6.0, dc);
        v += W_RETREAT * flag * (t.arm() == Arm.ARTILLERY ? 1.0 : t.arm() == Arm.CAVALRY ? 0.3 : 0.4);
      }
    }
    if (cavRank && p.arm() == Arm.CAVALRY && melee) {
      int others = 0;   // our other ordered units that can still battle this target this turn (a double attack)
      for (int id : mine) { Piece o = g.piece(id); if (o == p || o.battled || o.hex == null || o.type == null) continue; int dd = Board.distance(o.hex, h); if (dd == 1 || (dd <= range(o) && o.arm() != Arm.CAVALRY)) others++; }
      if (t.arm() == Arm.ARTILLERY || t.arm() == Arm.CAVALRY) v += sup >= 2 ? (t.arm() == Arm.ARTILLERY ? -W_CAV : 0) : W_CAV;
      else if (t.inSquare()) v -= others > 0 ? W_CAV : 0.5 * W_CAV;   // leave the square to infantry and artillery
      else {
        int follow = 0;   // our infantry and artillery that could exploit a square (now or next turn)
        for (Piece o : g.own(p.side)) if (o != p && o.type != null && o.arm() != Arm.CAVALRY && o.hex != null && Board.distance(o.hex, h) <= Math.max(2, range(o))) follow++;
        v += follow > 0 ? 0.15 * Math.min(3, follow) : -W_CAV;
      }
      if (others > 0) v += 0.25 * Math.min(2, others);
    }
    return v;
  }

  /** A cavalry unit's best charge from a hex, ranked as cavRank ranks it (for the move step). */
  double cavShot(Game g, Piece p, Hex from) {
    double best = 0;
    for (Piece t : enemies(g, p.side)) {
      if (Board.distance(from, t.hex) != 1) continue; int dc = dice(g, p, from, t.hex, true); if (dc <= 0) continue;
      best = Math.max(best, value(t, dc * hitP(p, t, true)) + adjust(g, p, from, t, t.hex, true, Collections.emptyList()));
    }
    return best;
  }
  double shotFrom(Game g, Piece p, Hex from) { return cavRank && p.arm() == Arm.CAVALRY ? cavShot(g, p, from) : bestShot(g, p, from); }

  /**
   * squareCalc: {expected loss staying in line, expected loss and cost in square} for an infantry unit charged by cavalry
   * rolling cavDice (the engine's dice: terrain, the Cossacks' forest, cards). In line: half the dice hit (two infantry
   * faces and the sabre), and a flag it cannot ignore (support, a Leader, its type) retreats it and gives the cavalry a
   * breakthrough and bonus combat, unless the cavalry would end in a forest or a building. In square: the square fires
   * first (a flag bounces the cavalry, 1 in 6), then at most one die hits on four faces; the cost is a random card (more
   * with a small hand), the unit pinned, and enemy artillery in reach for a combined-arms attack.
   */
  /** Flags a unit may ignore, as Combat.maxIgnore counts them (type, terrain, scenario hexes, its Leader, support including a lone Leader); without field works and the rarer specials. */
  static int flagsIgnored(Game g, Piece u) {
    if (u.type == null || u.hex == null) return 0;
    if (u.type.is(Types.Trait.GARRISON) && g.option(Game.GAR_FLAGS)) return 0;   // GAR_FLAGS: a Garrison ignores no flag
    int m = u.type.mayIgnore + (u.ignore1 ? 1 : 0);
    Board.Terrain t = g.board.terrain(u.hex);
    if (t == Board.Terrain.CHURCH || g.board.tile(u.hex) == Board.Terrain.WALLED_GARDEN) m++;
    if (g.board.tile(u.hex) == Board.Terrain.CASTLE) m++;
    if (g.scenario.ignoreFlagBoth.contains(u.hex) || g.scenario.ignoreFlagHexes.get(u.hex) == u.side) m++;
    Piece l = g.leaderAt(u.hex); if (l != null && l.side == u.side && SpecialRules.commands(g, l, u)) m++;
    if (!u.inSquare()) {
      int sup = 0;
      for (Hex n : g.board.neighbours(u.hex)) { Piece su = g.unitAt(n), sl = g.leaderAt(n); if ((su != null && su.side == u.side) || (su == null && sl != null && sl.side == u.side)) sup++; }
      if (sup >= 2) m++;
    }
    return m;
  }
  static double[] squareSums(Game g, Piece du, Piece cav, int cavDice) {
    int ignore = flagsIgnored(g, du);
    double pFlag = 0; for (int k = ignore + 1; k <= cavDice; k++) pFlag += binom(cavDice, k) * Math.pow(1 / 6.0, k) * Math.pow(5 / 6.0, cavDice - k);
    Board.Terrain t = g.board.terrain(du.hex);
    boolean bonus = t != Board.Terrain.FOREST && t != Board.Terrain.TOWN && t != Board.Terrain.CHURCH;
    double hits = Math.min(du.blocks, cavDice * 0.5);
    double line = hits + pFlag * (bonus ? 0.4 + Math.min(du.blocks - hits, cavDice * 0.5) * 0.7 : 0.4);
    if (cavDice * 0.5 + pFlag >= du.blocks - 0.3) line += 1.0;   // likely eliminated: a banner
    // battling back: in line the survivors' full dice (no battle back after a retreat), in square one die, first
    if (cav != null && cav.hex != null) {
      double left = Math.max(0, du.blocks - hits);
      int bb = dice(g, du, du.hex, cav.hex, true); double back = Math.min(bb, left) * hitP(du, cav, true) * (1 - pFlag);
      line -= 0.6 * back;
    }
    int sq = cavDice > 0 ? 1 : 0;
    // in square: flags against it are hits, but it may still ignore the flags it may (not for support; Combat 811-815)
    int sqIgnore = Math.max(0, ignore - (support(g, du.side, du.hex, du) >= 2 ? 1 : 0));
    double perDie = sqIgnore > 0 ? 3 / 6.0 : 4 / 6.0;
    double square = (5 / 6.0) * sq * perDie;
    if (cav != null) square -= 0.6 * (1 / 6.0 + 1 / 6.0) * 1;   // the square's own die first: a cavalry or sabre hit
    int hand = g.hand(du.side).size(); square += hand <= 3 ? 0.9 : hand == 4 ? 0.6 : 0.45;
    square += 0.2;   // pinned until the cavalry goes
    for (Piece e : enemies(g, du.side)) if (e.arm() == Arm.ARTILLERY && e.hex != null && Board.distance(e.hex, du.hex) <= range(e) && Board.distance(e.hex, du.hex) >= 2) { square += 0.35; break; }
    return new double[] { line, square };
  }
  /** The chance the attacker loses its last block in this melee: a square's first die (cavalry on infantry that may
   *  square), then the battle back if the target survives; each die costs a block on a hit, or on a flag the attacker
   *  may not ignore when it has no room to retreat. */
  static double loseChance(Game g, Piece p, Piece t, Hex h) {
    double flagLoss = 0;
    if (flagsIgnored(g, p) == 0) {
      int[] cost = new int[1];
      try { new Combat.RetreatProc(p.id, 1, false, false, t.side, false).bestRoutes(g, p, Combat.retreatHexes(p, 1), cost); } catch (RuntimeException e) { cost[0] = 0; }
      if (cost[0] > 0 && cost[0] != Integer.MAX_VALUE) flagLoss = 1 / 6.0;
    }
    double q = Math.min(1, hitP(t, p, true) + flagLoss);
    boolean square = p.arm() == Arm.CAVALRY && maySquare(g, t);
    double first = square ? q : 0;                         // the square's die (one), before our dice
    double survive = 1 - first;                            // our unit still standing for the melee (1-block view)
    if (p.blocks > 1) { first = 0; survive = 1; }          // one die cannot take two blocks
    int ad = dice(g, p, p.hex, h, true); double ph = hitP(p, t, true), kill = 0;
    for (int k = t.blocks; k <= ad; k++) kill += binom(ad, k) * Math.pow(ph, k) * Math.pow(1 - ph, ad - k);
    if (square) kill = 0;                                  // a square is not destroyed in one charge as a rule; it battles back
    int bd = square ? 0 : dice(g, t, h, p.hex, true);
    double lose = 0; for (int k = p.blocks; k <= bd; k++) lose += binom(bd, k) * Math.pow(q, k) * Math.pow(1 - q, bd - k);
    return first + survive * (1 - kill) * lose;
  }
  static double binom(int n, int k) { double r = 1; for (int i = 1; i <= k; i++) r = r * (n - k + i) / i; return r; }

  Action ignore(Game g, Decision d) {
    boolean card = d.options.contains("HOLD_THE_LINE_LEADER"); String coup = null;
    for (String o : d.options) if (o.startsWith("HOLD_THE_LINE_COUP")) coup = o;
    int normal = d.max; for (String o : d.options) if (o.startsWith("NORMAL:")) normal = Integer.parseInt(o.substring(7));
    Piece u = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
    // IW_SQUARE (cc-ue-issues #35): a square may spend Iron Will counters, one per flag beyond those it ignores for free,
    // and each flag not ignored is a block lost. A block in square is worth more than a counter, so it spends what saves
    // blocks. Where Hold the Line Leader would do as well it plays the card instead (below): Tactician cards come round
    // again, Iron Will counters do not (Mark: "if spent then Iron Will will be saved", 19 Nov 2026).
    int iw = 0; for (String o : d.options) if (o.startsWith("IW:")) iw = Integer.parseInt(o.substring(3));
    boolean square = d.options.contains("SQUARE");
    int sqSpend = square ? Math.max(0, Math.min(iw, d.max - normal)) : 0;
    // hold only where retreating costs: no free retreat, cover or an objective given up (Game 004: Foot Artillery in the
    // open held with a free retreat, and was destroyed)
    boolean worth = u != null && (d.hexes.isEmpty() || terrainCover(g, u.hex) > 0 || onObjective(g, u));
    if ((card || coup != null) && u != null && u.blocks >= 2 && worth) {
      reason = "holds the line";
      // the card by name ("HTL"): in new games a bare d.max that Iron Will covers is taken as spending the counters (0.1.192)
      return coup != null ? new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "COUP") : new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "HTL");
    }
    if (reactions && !card && coup == null && u != null && u.blocks <= 1 && !d.hexes.isEmpty() && !worth && !d.options.contains("SQUARE")) {
      reason = "falls back to save its last block"; return new Action(Action.Type.IGNORE_FLAGS, "0");
    }
    if (sqSpend > 0) { reason = "spends Iron Will in square (" + sqSpend + ")"; return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(normal + sqSpend)); }
    reason = "ignores the flags it may";
    return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(card || coup != null || square ? normal : d.max));
  }

  Action retreat(Game g, Decision d) {
    Piece p = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
    String b = null; double bv = -99;
    for (Hex h : d.hexes) {
      double v = distEnemy(g, h, d.side) + 0.5 * support(g, d.side, h, p) + 0.3 * terrainCover(g, h);
      if (d.kind == Decision.Kind.LEADER_RETREAT) { Piece u = g.unitAt(h); if (u != null && u.side == d.side) v += 3; }
      if (v > bv) { bv = v; b = h.toString(); }
    }
    if (b == null && !d.options.isEmpty()) b = d.options.get(0);
    if (b == null) return null;
    reason = "retreats toward safety and support";
    return new Action(d.kind == Decision.Kind.RETREAT ? Action.Type.RETREAT : Action.Type.LEADER_RETREAT, b);
  }

  Action selectPiece(Game g, Decision d) {
    if (d.pieces.isEmpty()) return new Action(Action.Type.DECLINE);
    if ((d.prompt != null && d.prompt.contains("relocate")) || (d.msg != null && d.msg.key.equals("prompt.redeploy"))) { reason = "keeps the set-up"; return new Action(Action.Type.DECLINE); }
    Piece b = null; double bv = -99;
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      double v = p.side != d.side ? (p.isLeader() ? 0 : 5 - p.blocks) : (p.isLeader() ? 0 : unitPotential(g, p) + (p.blocks < p.type.blocks ? 1 : 0));
      if (v > bv) { bv = v; b = p; }
    }
    reason = "chooses " + b.label();
    return new Action(Action.Type.SELECT_PIECE, String.valueOf(b.id));
  }

  // ---------------------------------------------------------------- Short Supply (Mark, 5 Nov 2026)
  // Played when the opponent has a threatening unit near you: often on a slow unit (artillery is often a good choice), or
  // in a section where the opponent has poor choices for placing it (the Spanish right flank at Espinosa). Or to rescue
  // your own depleted unit that is of no use and risks becoming a banner. Placing your own unit sent back: where it can
  // still strike or get back into the action, boundary hexes for flexibility (more cards can order it), the same section
  // as units it can use a Tactic card with (artillery with artillery for Bombard); a rescued unit goes somewhere safe,
  // behind blocking terrain or its own lines, perhaps giving support, out of immediate enemy reach.

  private String ssWhy = "";

  /** Expected hits this enemy unit could put on our units from where it stands. */
  static double menace(Game g, Piece e) {
    double best = 0;
    for (Piece u : g.own(e.side.other())) {
      if (u.isLeader() || u.hex == null) continue;
      int dist = Board.distance(e.hex, u.hex); if (dist == 0) continue;
      boolean melee = dist <= Math.max(1, e.type.moveBattle + 1) && e.arm() == Arm.CAVALRY || dist == 1;
      if (!melee && dist > range(e)) continue;
      double x = (melee ? Math.max(1, dice(g, e, e.hex, u.hex, dist == 1)) : dice(g, e, e.hex, u.hex, false)) * hitP(e, u, melee);
      if (x >= u.blocks - 0.5) x += 1.0;   // could take a banner
      best = Math.max(best, x);
    }
    return best;
  }
  /** How slowly a unit gets back into the fight (artillery slowest, cavalry quickest). */
  static double slowness(Piece p) { return p.arm() == Arm.ARTILLERY ? 1.0 : p.arm() == Arm.INFANTRY ? 0.6 : 0.25; }

  /** The worth of a baseline hex to the unit's owner, placing it there: back in the action, or safe when rescued. */
  double placeValue(Game g, Piece p, Hex h, boolean rescue) {
    Side s = p.side;
    double safety = Math.min(6, distEnemy(g, h, s)) * 0.3 - threatFrom(g, p, h) + 0.3 * terrainCover(g, h);
    if (rescue) return safety * 2 + 0.3 * Math.min(2, support(g, s, h, p));
    double v = 0;
    if (g.board.flanks(h, s).size() > 1) v += 0.8;   // boundary hex: more cards can order it
    else if (sectionEdge(g, h, s)) v += 0.4;          // one step from another section
    int dE = distEnemy(g, h, s), reach = Math.max(1, p.type.move) + Math.max(1, range(p));
    v += Math.max(0, 1.2 - 0.15 * Math.max(0, dE - reach));   // can strike or get back into the action soon
    EnumSet<Board.Flank> fl = g.board.flanks(h, s); int same = 0;
    for (Piece u : g.own(s)) if (u != p && !u.isLeader() && u.hex != null && u.arm() == p.arm() && !Collections.disjoint(g.board.flanks(u.hex, s), fl)) same++;
    v += 0.25 * Math.min(3, same);   // can share a Tactic card (Bombard, Cavalry Charge, Bayonet Charge)
    v += 0.15 * Math.min(2, support(g, s, h, p));
    return v + 0.3 * safety;
  }
  /** A hex next to a hex of another section (one move from being ordered by the neighbouring section's cards). */
  static boolean sectionEdge(Game g, Hex h, Side s) {
    EnumSet<Board.Flank> f = g.board.flanks(h, s);
    for (Hex n : g.board.neighbours(h)) if (!f.containsAll(g.board.flanks(n, s))) return true;
    return false;
  }
  /** Threat on a hex for a unit, counting line of sight for ranged fire (blocking terrain protects). */
  static double threatFrom(Game g, Piece p, Hex at) {
    double t = 0;
    for (Piece e : enemies(g, p.side)) {
      int dist = Board.distance(at, e.hex);
      if (dist == 1) t += Math.max(1, dice(g, e, e.hex, at, true)) * hitP(e, p, true) * 0.6;
      else if (dist > 1 && dist <= range(e)) { boolean see; try { see = Combat.los(g, e.hex, at, false); } catch (RuntimeException x) { see = true; } if (see) t += 2 * hitP(e, p, false) * 0.4; }
      else if (e.arm() == Arm.CAVALRY && dist <= e.type.move + 1) t += 0.3;
    }
    return t;
  }
  /** Is this own unit worth rescuing: depleted, little use where it is, and at risk of becoming a banner? */
  boolean rescueCase(Game g, Piece p) {
    return p.blocks == 1 && threatFrom(g, p, p.hex) >= 0.4 && bestShot(g, p, p.hex) < 0.6;
  }
  /** The value of sending this unit back, for the side playing Short Supply. */
  double shortSupplyValue(Game g, Side s, Piece p) {
    if (p.side == s) { ssWhy = "rescues a depleted unit before it becomes a banner"; return rescueCase(g, p) ? 1.2 + threatFrom(g, p, p.hex) : 0; }
    double m = menace(g, p);
    List<Hex> hs = Orders.shortSupplyHexes(g, p);
    double theirBest = -9; for (Hex h : hs) theirBest = Math.max(theirBest, placeValue(g, p, h, false));
    int back = 99; for (Hex h : hs) back = Math.min(back, distEnemy(g, h, p.side));
    double away = Math.max(0, Math.min(6, back) - distEnemy(g, p.hex, p.side));   // hexes it must come back
    double v = m * 1.2 + slowness(p) * away * 0.35 - 0.4 * Math.max(0, theirBest);
    if (p.arm() == Arm.ARTILLERY) v += 0.4;
    ssWhy = String.format(Locale.ROOT, "a threat (%.1f expected hits)%s%s", m, p.arm() == Arm.ARTILLERY ? ", slow artillery" : "", theirBest < 1.0 ? ", poor places to put it" : "");
    return v;
  }
  /** The best unit to send back among those allowed (all legal on the field when ids is null). */
  Piece shortSupplyBest(Game g, Side s, List<Integer> ids) {
    Piece b = null; double bv = 0.0001; String why = "";
    List<Piece> cand = new ArrayList<>();
    if (ids != null) for (int id : ids) cand.add(g.piece(id));
    else for (Piece p : g.pieces) if (g.onField(p) && !p.isLeader() && !Game.isGarrison(p) && !p.inSquare() && !g.shortSupplyBarred(s, p) && !Orders.shortSupplyHexes(g, p).isEmpty()) cand.add(p);
    for (Piece p : cand) { double v = shortSupplyValue(g, s, p); if (v > bv) { bv = v; b = p; why = ssWhy; } }
    ssWhy = why; return b;
  }
  Action shortSupplyPick(Game g, Decision d) {
    Piece b = shortSupplyBest(g, d.side, d.pieces);
    if (b == null) b = g.piece(d.pieces.get(0));
    reason = "Short Supply on " + b.label() + ": " + ssWhy;
    return new Action(Action.Type.SELECT_PIECE, String.valueOf(b.id));
  }
  Action shortSupplyPlace(Game g, Decision d) {
    Piece p = !d.pieces.isEmpty() ? g.piece(d.pieces.get(0)) : g.shortSupplyPiece != null ? g.piece(g.shortSupplyPiece) : null;
    if (d.hexes.isEmpty()) return null;
    if (p == null) { Hex b = null; int bv = -1; for (Hex h : d.hexes) { int v = distEnemy(g, h, d.side); if (v > bv) { bv = v; b = h; } } reason = "places it away from the enemy at " + b; return new Action(Action.Type.SELECT_HEX, b.toString()); }
    boolean rescue = rescueCase(g, p) || p.blocks == 1;
    Hex b = null; double bv = -99;
    for (Hex h : d.hexes) { double v = placeValue(g, p, h, rescue); if (v > bv) { bv = v; b = h; } }
    reason = (rescue ? "puts " + p.label() + " somewhere safe at " : "puts " + p.label() + " back where it can rejoin the fight at ") + b
      + (rescue ? "" : g.board.flanks(b, p.side).size() > 1 ? " (a boundary hex)" : sectionEdge(g, b, p.side) ? " (by the section line)" : "");
    return new Action(Action.Type.SELECT_HEX, b.toString());
  }

  /** The least useful Tactician card to pay with (the tucked card first; order from QuatreBrasPolicy, the CCN thread). */
  static String cheapest(List<String> pays) {
    if (pays.contains("PAY:TUCKED")) return "PAY:TUCKED";
    String[] order = { "LEADER_BONUS_ORDERS", "SHORT_SUPPLY", "LOOP_HOLE_BUILDINGS", "SAPPERS", "ARTILLERY_REPOSITION", "CALL_FORWARD_RESERVES",
      "LEADER_UNIT_REFORM", "SUPERB_INFANTRY_TRAINING", "INFANTRY_RANGED_LEADER", "INFANTRY_FORWARD_LEADER", "CAVALRY_FORWARD", "BATTLEFIELD_SMOKE" };
    for (String o : order) if (pays.contains("PAY:" + o)) return "PAY:" + o;
    for (String o : pays) if (o.startsWith("PAY:")) return o;
    return pays.get(0);
  }

  // ---------------------------------------------------------------- responses (reactions, Tactician windows, Inspired Tacticians)

  /** The scenario and Epic special prompts: reinforcements, flanking, gunboats, No Quarter, Scout options, Guerrilla counters. */
  Action scenarioRespond(Game g, Decision d) {
    List<String> o = d.options; Side s = d.side; String k = d.msg == null ? "" : d.msg.key;
    if (k.equals("prompt.entry")) {   // reinforcements: all of them on, the strongest first
      String b = null; int bv = -1;
      for (String x : o) if (x.startsWith("ENTER:")) { Piece p = g.piece(Integer.parseInt(x.substring(6))); int v = p.isLeader() ? 0 : p.blocks + (p.arm() == Arm.ARTILLERY ? 1 : 0); if (v > bv) { bv = v; b = x; } }
      if (b != null) { reason = "brings reinforcements on"; return new Action(Action.Type.RESPOND, b); }
      if (o.contains("ENTRY_DONE")) { reason = "reinforcements in"; return new Action(Action.Type.RESPOND, "ENTRY_DONE"); }
    }
    if (o.contains("MERGE_YES")) {   // PF02 Unit Consolidation: join a weakened unit that is out of the enemy's reach into its neighbour
      boolean any = false; for (int id : d.pieces) if (!g.adjacentToEnemyUnit(g.piece(id).hex, s)) any = true;
      reason = any ? "joins two weakened units" : "keeps its units apart"; return new Action(Action.Type.RESPOND, any ? "MERGE_YES" : "MERGE_NO");
    }
    if (o.contains("FLANK_ROLL")) { reason = "rolls for the flanking manoeuvre"; return new Action(Action.Type.RESPOND, "FLANK_ROLL"); }
    if (k.equals("prompt.gunboatCount")) { String b = null; int bn = 0; for (String x : o) if (x.startsWith("GB:")) { int n = Integer.parseInt(x.substring(3)); if (n > bn) { bn = n; b = x; } } if (b != null) { reason = "every gunboat fires"; return new Action(Action.Type.RESPOND, b); } }
    if (o.contains("NO_QUARTER")) {   // an Iron Will counter for a block: when it takes the last block (a banner), or with counters to spare
      Piece u = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
      boolean yes = u != null && (u.blocks <= 1 || g.ironWill(s) >= 2);
      reason = yes ? "No Quarter" : "keeps the Iron Will counter"; return new Action(Action.Type.RESPOND, yes ? "NO_QUARTER" : "NO_QUARTER_NO");
    }
    if (o.contains("BARRICADE")) { reason = "removes the barricade for a Permanent Victory Banner"; return new Action(Action.Type.RESPOND, "BARRICADE"); }
    if (o.contains("SCOUT_SECTION_BANNER")) { reason = "takes the Victory Banner for the Scout card"; return new Action(Action.Type.RESPOND, "SCOUT_SECTION_BANNER"); }
    if (o.contains("SUPPLY_YES")) {
      Piece t = shortSupplyBest(g, s, null); boolean yes = t != null && shortSupplyValue(g, s, t) >= 1.0;
      reason = yes ? "Short Supply first" : "draws both cards"; return new Action(Action.Type.RESPOND, yes ? "SUPPLY_YES" : "SUPPLY_NO");
    }
    if (k.equals("prompt.extra.MR")) {   // a Mother Russia die to the commander with most Russian units short of blocks
      String b = null; int bv = -1;
      for (String x : o) {
        if (!x.startsWith("SEAT:")) continue; NationalRules.MotherRussiaProc m = new NationalRules.MotherRussiaProc(s, new ArrayList<>(), x.substring(5));
        int n = 0; for (Piece p : g.pieces) if (!p.gone && p.side == s && !p.isLeader() && p.nation == Nation.RUSSIAN && p.hex != null && m.mine(g, p.hex)) n += 1 + 2 * (p.full() - p.blocks);
        if (n > bv) { bv = n; b = x; }
      }
      if (b != null) { reason = "gives a Mother Russia die"; return new Action(Action.Type.RESPOND, b); }
    }
    if (k.equals("prompt.extra.GS")) {   // a Guerrilla counter where the enemy has most units
      String b = null; int bv = -1;
      for (String x : o) {
        if (!x.startsWith("SEC:")) continue; Board.Flank f; try { f = Board.Flank.valueOf(x.substring(4)); } catch (RuntimeException e) { continue; }
        int n = 0; for (Piece e : enemies(g, s)) if (e.hex != null && g.board.flanks(e.hex, s).contains(f)) n++;
        if (n > bv) { bv = n; b = x; }
      }
      if (b != null) { reason = "places a Guerrilla counter"; return new Action(Action.Type.RESPOND, b); }
    }
    return null;
  }

  /** Where a reinforcement or an arriving unit or Leader is set up (scenario prompts; bot thread, 14 Nov 2026). */
  Action placeHex(Game g, Decision d) {
    String k = d.msg.key; Side s = d.side; Hex b = null; double bv = -1e9;
    for (Hex h : d.hexes) {
      double v;
      if (k.equals("prompt.entryHex") && !d.pieces.isEmpty()) { Piece p = g.piece(d.pieces.get(0)); v = p.isLeader() ? -distEnemy(g, h, s) * 0.05 : hexValue(g, p, h); }
      else if (k.equals("prompt.arrivalLeader")) { Piece u = g.unitAt(h); v = u != null && u.side == s ? 1 + u.blocks : -0.1 * support(g, s, h, null); }
      else v = 0.3 * support(g, s, h, null) + 0.25 * terrainCover(g, h) - (distEnemy(g, h, s) <= 2 ? 0.5 : 0) - 0.02 * distEnemy(g, h, s);
      if (v > bv) { bv = v; b = h; }
    }
    reason = "sets up at " + b; return new Action(Action.Type.SELECT_HEX, b.toString());
  }

  Action respond(Game g, Decision d, Random r) {
    List<String> o = d.options; Side s = d.side;
    if (o.size() == 1 && (o.get(0).equals("FM_ROLL") || o.get(0).equals("FM_ORDERS"))) {   // GX02: the march roll, the Prussian order roll
      reason = o.get(0).equals("FM_ROLL") ? "rolls for the Prussian Flank March" : "rolls the Prussian order dice"; return new Action(Action.Type.RESPOND, o.get(0));
    }
    // Confirmed rolls (CCN thread, 17 Nov 2026; docs/confirmed-rolls.md): the computer goes on at once
    if (o.size() == 1 && (o.get(0).equals("READY") || o.get(0).equals("SEEN"))) { reason = o.get(0).equals("READY") ? "is ready to roll" : "has seen the change"; return new Action(Action.Type.RESPOND, o.get(0)); }
    if (o.contains("HTL_WAIT")) {   // Hold the Line Leader before the Leader check: play it now when it can (the Leader is certainly there)
      for (String x : o) if (!x.equals("HTL_WAIT")) { reason = "holds the line before the Leader check"; return new Action(Action.Type.RESPOND, x); }
      reason = "waits for the Leader check"; return new Action(Action.Type.RESPOND, "HTL_WAIT");
    }
    if (o.size() == 1 && o.get(0).equals("END_TURN")) { reason = "ends its turn"; return new Action(Action.Type.RESPOND, "END_TURN"); }   // END_CONFIRM / HOLD_END
    if (o.size() == 1 && o.get(0).equals("REINF_ROLL")) { reason = "makes the reinforcement roll"; return new Action(Action.Type.RESPOND, "REINF_ROLL"); }   // M509 Lindenau
    if (o.size() == 1 && o.get(0).equals("TIMELINE_ROLL")) { reason = "rolls for the reinforcement timeline"; return new Action(Action.Type.RESPOND, "TIMELINE_ROLL"); }   // GG02, MD15
    if (o.contains("FM_SQ_SKIP")) return flankSquare(g, d);
    // scenario and Epic prompts the bot used to leave to chance (bot thread, 14 Nov 2026: all-scenario sweep)
    { Action a = scenarioRespond(g, d); if (a != null) return a; }
    if (o.contains("UNPAID")) {   // Inspired Tacticians: pay with the least useful card when holding two or more
      List<String> pays = new ArrayList<>(); for (String x : o) if (x.startsWith("PAY:")) pays.add(x);
      boolean pay = pays.contains("PAY:TUCKED") || g.tacticianHand(s).size() >= 2;
      reason = pay ? "pays for the Inspired Action" : "draws a Tactician card instead";
      return new Action(Action.Type.RESPOND, pay && !pays.isEmpty() ? cheapest(pays) : "UNPAID");
    }
    if (!o.isEmpty() && o.get(0).startsWith("PAY:")) { String c = cheapest(o); reason = "pays with " + c.substring(4).toLowerCase(Locale.ROOT).replace('_', ' '); return new Action(Action.Type.RESPOND, c); }
    if (o.contains("LUCKY")) { reason = "Lucky Generals"; return new Action(Action.Type.RESPOND, "LUCKY"); }
    if (o.contains("VIVE")) {   // The Grumblers: the card is played once; worth it when it rallies two units or more
      boolean play = d.pieces.size() >= 2;
      reason = play ? "Vive l'Empereur!: " + d.pieces.size() + " units rally" : "keeps Vive l'Empereur! for a better moment";
      return new Action(Action.Type.RESPOND, play ? "VIVE" : "VIVE_NO");
    }
    for (String x : o) if (x.startsWith("RECOVER:")) { reason = "recovers a Leader of Honor"; return new Action(Action.Type.RESPOND, x); }
    if (o.contains("GUERRILLA") && o.contains("DRAW")) { reason = "takes a Guerrilla"; return new Action(Action.Type.RESPOND, "GUERRILLA"); }
    if (o.size() == 1 && o.get(0).equals("GUERRILLA_ROLL")) { reason = "rolls against the Guerrilla Action"; return new Action(Action.Type.RESPOND, "GUERRILLA_ROLL"); }
    if (o.contains("GUERRILLA") && o.contains("PASS") && g.played != null) {
      // Guerrilla Action (Mark, 9 Nov 2026): counters are rare, so the question is when. Spend one to break French tempo
      // at a moment the Spanish side can exploit at once: its units already close to vulnerable enemy (artillery or a
      // strong unit next to a weak or unsupported one, as after La Grande Manoeuvre), or weak units in danger that the
      // denied turn lets escape. Keep it otherwise, unless holding two or the card is a big one and something is at stake.
      int exploit = 0, danger = 0;
      for (Piece u : g.pieces()) {
        if (u.gone || u.hex == null || u.isLeader() || u.side != s) continue;
        boolean near = false;
        for (Piece e : g.pieces()) {
          if (e.gone || e.hex == null || e.isLeader() || e.side == s) continue;
          int dist = Board.distance(u.hex, e.hex);
          int reach = u.arm() == Arm.ARTILLERY ? 3 : u.arm() == Arm.INFANTRY ? 2 : 1;
          if (dist <= reach) {
            exploit += e.blocks <= 2 ? 2 : 1;
            if (u.arm() == Arm.ARTILLERY && dist == 1) exploit += 2;   // guns adjacent to the enemy: the classic set-up
          }
          if (dist == 1) near = true;
        }
        if (near && u.blocks <= 2) danger++;
      }
      Card c = g.played; int most = 0; for (Board.Flank f : Board.Flank.values()) most = Math.max(most, c.orders(f));
      boolean big = !c.section || most >= 3; int held = g.guerrilla(s);
      boolean spend = exploit >= 6 || (exploit >= 4 && big) || (danger >= 2 && big) || (held >= 2 && (exploit >= 3 || danger >= 1));
      if (spend) { reason = "plays a Guerrilla counter to break the French tempo (" + c.title + ") and strike or slip away next turn"; return new Action(Action.Type.RESPOND, "GUERRILLA"); }
      reason = "keeps its Guerrilla counter for a moment it can exploit"; return new Action(Action.Type.RESPOND, "PASS");
    }
    if (d.msg != null && "prompt.motherRussiaNext".equals(d.msg.key)) {   // the dice in order: the fixed results first, the flag (a free choice) last
      for (String x : new String[] { "MRD_INFANTRY", "MRD_ARTILLERY", "MRD_CAVALRY", "MRD_SABRE", "MRD_FLAG" }) if (o.contains(x)) { reason = "Mother Russia: the " + x.substring(4).toLowerCase(Locale.ROOT) + " die next"; return new Action(Action.Type.RESPOND, x); }
    }
    if (d.msg != null && "prompt.motherRussiaFlag".equals(d.msg.key)) {   // a Mother Russia flag: a block for the line first, then the guns
      for (String x : new String[] { "MR_INFANTRY", "MR_ARTILLERY", "MR_LIGHT", "MR_CAVALRY", "MR_SABRE" }) if (o.contains(x)) { reason = "Mother Russia: " + x.substring(3).toLowerCase(Locale.ROOT); return new Action(Action.Type.RESPOND, x); }
    }
    // time pressure (scenario rule): a Permanent Victory Banner instead of the Scout card's second draw; never the winning banner, and worth far more than a card
    if (o.contains("SCOUT_BANNER")) { reason = "takes the Permanent Victory Banner"; return new Action(Action.Type.RESPOND, "SCOUT_BANNER"); }
    if (o.contains("GARRISON")) { reason = "leaves a Garrison in the building"; return new Action(Action.Type.RESPOND, "GARRISON"); }
    if (d.msg != null && d.msg.key.equals("prompt.capableTactician")) {   // Recover a Leader of Honor first, else the most useful card
      String b = null; for (String x : o) if (x.startsWith("RECOVER:")) b = x;
      if (b == null) for (String x : o) if (x.startsWith("TAKE:") && (b == null || !x.contains("SHORT_SUPPLY"))) b = x;
      if (b != null) { reason = "Capable Tactician: " + b.toLowerCase(Locale.ROOT).replace('_', ' '); return new Action(Action.Type.RESPOND, b); }
    }
    // the defender's reactions to a melee
    if (o.contains("NONE") && d.pieces.size() == 1) {
      Piece du = g.piece(d.pieces.get(0));
      if (o.contains("SQUARE")) {   // tournament players square a weak unit nearly always, a strong one about half the time
        int cavDice = 0; for (Hex n : g.board.neighbours(du.hex)) { Piece c = g.unitAt(n); if (c != null && c.side != du.side && c.arm() == Arm.CAVALRY) cavDice = Math.max(cavDice, dice(g, c, n, du.hex, true)); }
        if (squareCalc) {
          Piece cav = null; int cd = cavDice;   // the attacker and its dice, from the prompt (prompt.respondAttack: side, defender, attacker, dice)
          if (d.msg != null && d.msg.args.length >= 4) { if (d.msg.args[2] instanceof Msg.P) cav = g.piece(((Msg.P) d.msg.args[2]).id); if (d.msg.args[3] instanceof Integer) cd = (Integer) d.msg.args[3]; }
          double[] w = squareSums(g, du, cav, cd);
          if (w[0] > w[1]) { reason = String.format(Locale.ROOT, "forms square (%.1f expected loss in line against %.1f in square)", w[0], w[1]); return new Action(Action.Type.RESPOND, "SQUARE"); }
          reason = String.format(Locale.ROOT, "stays in line (%.1f expected loss against %.1f in square)", w[0], w[1]);
        } else
        if (du.blocks <= 2 || cavDice >= 4) { reason = du.blocks <= 2 ? "forms square to save a weak unit" : "forms square against heavy cavalry"; return new Action(Action.Type.RESPOND, "SQUARE"); }
      }
      if (o.contains("RETIRE") && du.blocks <= 2) { reason = "retires and reforms"; return new Action(Action.Type.RESPOND, "RETIRE"); }
      if (reactions && o.contains("RETIRE") && !onObjective(g, du)) {   // 4 dice at a 3-block cavalry: the infantry hits only on cavalry symbols
        int dice = d.msg != null && d.msg.args.length >= 4 && d.msg.args[3] instanceof Integer ? (Integer) d.msg.args[3] : 0;
        if ((retireOnDice && dice > du.blocks) || o.contains("TAC:LEADER_ORDERS_FALL_BACK")) { reason = "retires and reforms (keeps the card)"; return new Action(Action.Type.RESPOND, "RETIRE"); }
      }
      if (o.contains("FIRST_STRIKE")) { reason = "plays First Strike"; return new Action(Action.Type.RESPOND, "FIRST_STRIKE"); }
      for (String x : o) if (x.startsWith("TAC:") || x.startsWith("LOH:")) {
        // Hasty Square only squares the unit: not when squaring was just judged not worth it (overnight review, 1 Jan 2027:
        // an Austrian Line Infantry unit, whose square is a free Battalion Mass, stayed in line and then took Hasty Square)
        if (x.startsWith("TAC:HASTY_SQUARE") && o.contains("SQUARE")) continue;
        // Leader Orders a Fall Back gives up the hex and the battle back for fewer hits: only for a unit that would likely
        // not survive standing (Rolica playtest, 16 Nov 2026, cc-ue-issues #16: a 4-block line in a forest fell back)
        if (reactions && x.startsWith("TAC:LEADER_ORDERS_FALL_BACK")) {
          int dice = d.msg != null && d.msg.args.length >= 4 && d.msg.args[3] instanceof Integer ? (Integer) d.msg.args[3] : 0;
          if (du.blocks > 2 && dice * 0.5 < du.blocks) continue;
        }
        reason = "reacts with " + x.split(":")[1].toLowerCase(Locale.ROOT).replace('_', ' '); return new Action(Action.Type.RESPOND, x);
      }
      reason = "no reaction"; return new Action(Action.Type.RESPOND, "NONE");
    }
    if (o.contains("PASS")) {   // a Tactician window on its own turn
      for (String x : o) if (x.startsWith("LOH:COUP:") || x.startsWith("LOH:SIG:")) {
        String[] f = x.split(":"); Piece u = g.piece(Integer.parseInt(f[4]));
        if (u != null && u.hex != null && distEnemy(g, u.hex, u.side) <= 2) { reason = "Leader of Honor: " + f[3].toLowerCase(Locale.ROOT).replace('_', ' '); return new Action(Action.Type.RESPOND, x); }
      }
      for (String x : o) {
        if (!x.startsWith("TAC:")) continue;
        String[] f = x.split(":"); Tactician t; try { t = Tactician.valueOf(f[1]); } catch (Exception e) { continue; }
        if (t == Tactician.SHORT_SUPPLY) continue;   // judged below, on the best unit to send
        if (t == Tactician.LEADER_BONUS_ORDERS) {   // the tournament players' most played Tactician card: an extra order for a unit worth it
          Piece u = g.piece(Integer.parseInt(f[2].split("@")[0]));
          if (u != null && u.hex != null && !u.isLeader() && unitPotential(g, u) >= 0.8) { reason = "Leader Bonus Orders for " + u.label(); return new Action(Action.Type.RESPOND, x); }
          continue;
        }
        if (t == Tactician.CALL_FORWARD_RESERVES) { reason = "calls forward reserves"; return new Action(Action.Type.RESPOND, x); }
        if (t == Tactician.ARTILLERY_REPOSITION && f.length > 2) {   // its extra move only when the battery has somewhere better to be
          // (Rolica playtest, 12 Nov 2026: played on a battery that then neither moved nor fired)
          Piece u = g.piece(Integer.parseInt(f[2].split("@")[0]));
          if (u == null || u.hex == null || bestShot(g, u, u.hex) > 0 || threat(g, u, u.hex) < 1.0) continue;
        }
        if (f.length > 2) { Piece u = g.piece(Integer.parseInt(f[2].split("@")[0])); if (u == null || u.hex == null || distEnemy(g, u.hex, u.side) > 2) continue;
          // Loop-Hole Buildings only on a unit that has moved onto a building, the battle it allows (Rolica playtest, 16 Nov
          // 2026, cc-ue-issues #16: played before moving on a unit in square in the open, which never moved)
          // Light Infantry Skirmish only for a unit that cannot already fire from where it stands (cc-ue-issues #18: played
          // on a unit that then fired from its own hex)
          if (reactions && t == Tactician.LIGHT_INFANTRY_SKIRMISH && bestShot(g, u, u.hex) > 0) continue;
          if (reactions && t == Tactician.LOOP_HOLE_BUILDINGS && !(u.moved > 0 && Tactics.building(g.board.terrain(u.hex)))) continue;
        }
        reason = "plays " + t.title; return new Action(Action.Type.RESPOND, x);
      }
      List<Integer> ss = new ArrayList<>();
      for (String x : o) if (x.startsWith("TAC:SHORT_SUPPLY:")) ss.add(Integer.parseInt(x.split(":")[2].split("@")[0]));
      if (!ss.isEmpty()) {
        Piece b = shortSupplyBest(g, s, ss);
        if (b != null && shortSupplyValue(g, s, b) >= 1.6) { reason = "plays Short Supply on " + b.label() + ": " + ssWhy; return new Action(Action.Type.RESPOND, "TAC:SHORT_SUPPLY:" + b.id); }
      }
      reason = "keeps its Tactician cards"; return new Action(Action.Type.RESPOND, "PASS");
    }
    return null;
  }
}

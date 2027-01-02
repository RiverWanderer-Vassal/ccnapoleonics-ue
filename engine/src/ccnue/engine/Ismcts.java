// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;
import java.util.concurrent.*;

/**
 * Bernabot's tree search (bot thread, 10 Dec 2026), a development level built on the Stronger level ({@link LookaheadBot#stronger()}):
 * Information-Set Monte Carlo Tree Search (single observer, open loop). Not offered to players yet; never in Guest or Public.
 *
 * <p>Each iteration deals the cards this side cannot see afresh ({@link GameCopy#redeal}: the other side's hands, the decks,
 * the other side's Square Track) on a private copy, so the search never reads what its seat may not see. It then walks a
 * tree of its own decisions from the one in hand to the end of its turn: Command card, orders, moves and combats (the
 * candidates are Stronger's, {@link LookaheadBot#candidates}, plus exit moves and units out of contact). Dice are chance:
 * the copy rolls its own, and since the tree is keyed by the choices made and not by the positions reached, each choice's
 * value averages the dice met below it (open loop). Everything else in an iteration (reactions, retreats, and the rest of
 * the turn once the iteration has added its one new node) is played by Standard. The position at the horizon is scored
 * with Stronger's score plus exits and closing with the enemy (and, optionally, learned corrections), squashed to (0, 1).
 * Choices are made by UCB over how often each was available (ISMCTS); a choice's value mixes its mean with its best
 * follow-up's, so busy cards and orders are not undervalued; the answer is the best-valued choice at the root.
 *
 * <p>Measured 10-11 Dec 2026 (MctsMatch, paired against Stronger): searching through the enemy's reply (horizon 2) and
 * minimising over its card was passive (43% of 45, many stalled games), as the other thread's worst-reply card search was
 * (41.7%); its own turn with plain mean values 48% of 49 (240 iterations) and 59% of 33 with 9 stalled (600); with the mixed
 * values, closing with the enemy and exits, 56.6% of 234 (124-93-17), 0.75-0.95 s a choice. With the learned corrections
 * ({@link LearnedScore}, fitted to who won) it lost 5-15 to itself without them, so they stay off.
 *
 * <p>The budget is a number of iterations, not a time, so the same Random gives the same answer and games replay.
 * Decisions outside the searched kinds, and Epic, Grand Battle and 3+ player games, are Stronger's own.
 *
 * <p>Settings (system properties, for tests): {@code ai.mc.iters} (600, about 0.75 s a choice on one core), {@code ai.mc.horizon}
 * active-side changes before scoring (1: the end of its turn), {@code ai.mc.c} exploration (0.1), {@code ai.mc.scale}
 * blocks per unit of the squashed score (6), {@code ai.mc.opp} tree over the enemy's card when the horizon reaches it (0),
 * {@code ai.mc.next} tree over our next card (1), {@code ai.mc.kinds} the decisions searched (PLAY_CARD,ORDER,MOVE,COMBAT),
 * {@code ai.mc.max}, {@code ai.mc.mix}, {@code ai.mc.exit}, {@code ai.mc.hunt}, {@code ai.mc.learned} (below),
 * {@code ai.mc.trees} (1; root-parallel trees, the same answer on any number of threads), {@code ai.mc.threads} (1: threads to run them).
 */
public final class Ismcts implements ccue.ai.Bot<Game, Action> {
  static String sp(String k, String d) { return System.getProperty("ai.mc." + k, d); }
  public int iters = Integer.parseInt(sp("iters", "600")), horizon = Integer.parseInt(sp("horizon", "1")), threads = Integer.parseInt(sp("threads", "1")), trees = Integer.parseInt(sp("trees", "1"));
  public double cx = Double.parseDouble(sp("c", "0.1")), scale = Double.parseDouble(sp("scale", "6"));
  public boolean oppTree = !"0".equals(sp("opp", "0")), nextTree = !"0".equals(sp("next", "1"));
  public final EnumSet<Decision.Kind> kinds = EnumSet.noneOf(Decision.Kind.class);
  { for (String k : sp("kinds", "PLAY_CARD,ORDER,MOVE,COMBAT").split(",")) if (!k.isEmpty()) kinds.add(Decision.Kind.valueOf(k.trim())); }
  /** A learned position score in place of Stronger's (null: Stronger's own), on the same block scale. */
  public java.util.function.ToDoubleBiFunction<Game, Side> score;
  /** Corrections learned from self-play ({@link LearnedScore}; {@code ai.mc.learned} a model file), added to the score; null: none. */
  public LearnedScore.Model learned = loadLearned();
  static LearnedScore.Model loadLearned() {
    String f = System.getProperty("ai.mc.learned"); if (f == null || f.isEmpty()) return null;
    try { return LearnedScore.Model.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(f)), java.nio.charset.StandardCharsets.UTF_8)); }
    catch (java.io.IOException e) { throw new IllegalStateException("ai.mc.learned: " + e); }
  }

  /** Scenario aims: exit moves among the candidates and units near a paying baseline in the score ({@code ai.mc.exit}, blocks for a unit on it: 2; 0 off). */
  public double exitWeight = Double.parseDouble(sp("exit", "2"));
  /** Mark's artillery rule ({@code ai.mc.artillery}: 2, the default, judges the whole assault; 1 the plain rule alone; 0 off; {@link HeuristicBot#artyGate}): in the candidates, in this side's play-outs and in Stronger's fallback. */
  public boolean artyGate = !"0".equals(sp("artillery", "2"));
  /** {@code ai.mc.artillery=2} (default; blunder-fix bar, 26 Dec 2026: charges at supported guns down two thirds, 1,040-1,025 over 2,068 paired games v off): the whole assault on a battery judged ({@link ArtyAssault}) in the tree's choices; the play-outs keep the plain rule. */
  public boolean artyJudge = "2".equals(sp("artillery", "2"));
  private final LookaheadBot base = aimed(LookaheadBot.stronger());
  /** Mark's artillery rule on or off for this bot (its trees' Strongers too). */
  public Ismcts withArtyGate(boolean on) { artyGate = on; base.withArtyGate(on); for (LookaheadBot h : helpers) h.withArtyGate(on); return this; }
  /** The whole assault on a battery judged (with the plain rule in the play-outs). */
  public Ismcts withArtyJudge(boolean on) { artyJudge = on; if (on) withArtyGate(true); base.artyJudge = on; for (LookaheadBot h : helpers) h.artyJudge = on; return this; }
  /** Closing with the enemy ({@code ai.mc.hunt}, blocks per hex beyond 2 between each unit and the nearest enemy, up to 6; 0 off). */
  public double huntWeight = Double.parseDouble(sp("hunt", "0.2191"));
  /**
   * The search's own tuning by play (SPSA on the tree search, iterations 1-125, 14-15 Dec 2026; {@code ai.mc.tuned}, on): corrections on top of
   * Stronger's {@link LookaheadBot#TUNED_DELTA} in the tree's score only, with closing weight 0.2191 (was 0.15). With the turn style,
   * 232-218 of 450 paired games (51.6%) against the search without both, a little busier (attacks 1.06 v 1.01, orders 1.77 v 1.67 a side-turn).
   */
  static final double[] MC_DELTA = { 0.9388, 0.2079, 0.0766, 0.3708, 0.1886, -0.0561, -0.0891, -0.0505, -0.0160, -0.0212,
    -0.7284, -0.0293, 0.1749, -0.3826, -0.0514 };
  public boolean tuned = !"0".equals(sp("tuned", "1"));
  private LookaheadBot aimed(LookaheadBot b) { b.exitAim = exitWeight > 0; b.hunt = huntWeight > 0; b.withArtyGate(artyGate); b.artyJudge = artyJudge; return b; }
  /**
   * Whole-turn style ({@code ai.mc.stance}, 0 off; Mark, 15 Dec 2026, "plan whole turns"): the first level of every search
   * chooses how the rest of this side's turn is played in the iterations, one of Standard's {@link HeuristicBot#stance stances}
   * (steady, assault, advance together), so a choice is judged in a turn where the other units carry on in that style rather
   * than one unit at a time. The answer is the best choice under the best-valued style. Paired against the search without it
   * (MctsMatch -Dmatch.vs=mc, 300 iterations, 3 seed blocks): 290-260-28 of 578, 52.6%; orders 1.75 v 1.64 a turn. On by
   * default (Mark, 16 Dec 2026: ship small gains that do no harm, and stack them).
   */
  public boolean stances = !"0".equals(sp("stance", "1"));
  private final List<LookaheadBot> helpers = new ArrayList<>();
  private String reason = "", last; private int lastHist = -1;
  public long searched, iterations, abandoned, nanos;
  public final long[] styleCount = new long[3];
  public String reason() { return reason; }

  static final class Edge { final Action a; final String why; final double prior; int n, avail; double w; Node next; Edge(Action a, String why, double prior) { this.a = a; this.why = why; this.prior = prior; } }
  static final class Node { final Map<String, Edge> edges = new LinkedHashMap<>(); boolean mine = true; }

  public Action choose(Game g, Random r) {
    Decision d = g.decision();
    String key = String.valueOf(d); int h = g.historySize();
    boolean again = key.equals(last) && h == lastHist; last = key; lastHist = h;
    if (again || d == null || !kinds.contains(d.kind) || !searchable(g, d)) { Action a = base.choose(g, r); reason = base.reason(); return a; }
    long t0 = System.nanoTime(), seed = r.nextLong();
    try {
      List<LookaheadBot.Cand> root = base.candidates(g, d);
      if (root.isEmpty()) { Action a = base.choose(g, r); reason = base.reason(); return a; }
      if (root.size() == 1) { reason = root.get(0).why; return root.get(0).action; }
      searched++;
      Side me = d.side; double v0 = value(base, g, me);
      Node tree;
      int n = Epic.on(g) ? epicIters : iters;
      v0 += swamp(g, me, v0, seed, n);
      if (trees <= 1) { tree = new Node(); for (int i = 0; i < n; i++) iterate(base, tree, g, me, v0, seed + 7919L * i); }
      else tree = parallel(g, me, v0, seed, n);
      Edge style = null;
      if (stances) { for (Edge e : tree.edges.values()) if (e.n >= MIN_N && (style == null || q(e, true) > q(style, true))) style = e;
        if (style == null || style.next == null) { Action a = base.choose(g, r); reason = base.reason(); return a; }
        styleCount[Arrays.asList(STYLE).indexOf(style.why)]++; tree = style.next; }
      { boolean hi = true, lo = true; int k = 0; for (Edge e : tree.edges.values()) if (e.n >= MIN_N) { k++; double q = q(e, true); hi &= q > 0.95; lo &= q < 0.05; }
        if (k >= 2) { int w = swampAt > 0 ? 1 : 0; synchronized (SAT) { SAT[w][0]++; if (hi || lo) SAT[w][1]++; } } }   // DIAG issue 230
      Edge best = null;
      if (maxBackup) { int most = 0; for (Edge e : tree.edges.values()) most = Math.max(most, e.n);
        for (Edge e : tree.edges.values()) if (e.n >= Math.max(MIN_N, most / 4) && (best == null || q(e, true) > q(best, true))) best = e; }
      else for (Edge e : tree.edges.values()) if (best == null || e.n > best.n || (e.n == best.n && e.w / Math.max(1, e.n) > best.w / Math.max(1, best.n))) best = e;
      if (best == null) { Action a = base.choose(g, r); reason = base.reason(); return a; }
      reason = best.why + (style != null ? " (" + style.why + ")" : "") + String.format(Locale.ROOT, " [tree search: %d of %d visits, outlook %.0f%%]", best.n, n, 100 * best.w / Math.max(1, best.n));
      return best.a.fresh();
    } catch (RuntimeException e) {
      Action a = base.choose(g, r); reason = base.reason(); return a;
    } finally { nanos += System.nanoTime() - t0; }
  }

  /**
   * Root-parallel: {@code trees} trees, each with its own share of the iterations (by iteration number, so the answer does not
   * depend on how many threads run them) and its own Stronger for candidates; run on up to {@code threads} threads. A root
   * choice's value is its trees' values weighed by their visits, so the mixed values survive the merge.
   */
  private Node parallel(Game g, Side me, double v0, long seed, int iters) {
    while (helpers.size() < trees) helpers.add(aimed(LookaheadBot.stronger()));
    List<java.util.concurrent.Callable<Node>> jobs = new ArrayList<>();
    for (int t = 0; t < trees; t++) { final int tt = t; final LookaheadBot lb = helpers.get(t);
      jobs.add(() -> { Node n = new Node(); for (int i = tt; i < iters; i += trees) iterate(lb, n, g, me, v0, seed + 7919L * i); return n; }); }
    List<Node> done = new ArrayList<>();
    try {
      if (threads <= 1) for (java.util.concurrent.Callable<Node> j : jobs) done.add(j.call());
      else for (Future<Node> f : pool(Math.min(threads, trees)).invokeAll(jobs)) done.add(f.get());
    } catch (Exception e) { throw new RuntimeException(e); }
    return merge(done, stances);
  }
  private Node merge(List<Node> done, boolean deeper) {
    Node sum = new Node();
    Map<String, List<Node>> below = new HashMap<>();
    for (Node n : done)
      for (Map.Entry<String, Edge> e : n.edges.entrySet()) { Edge x = e.getValue(); Edge s = sum.edges.computeIfAbsent(e.getKey(), k -> new Edge(x.a, x.why, x.prior)); s.n += x.n; s.w += q(x, true) * x.n; s.avail += x.avail;
        if (deeper && x.next != null) below.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(x.next); }
    if (deeper) for (Map.Entry<String, List<Node>> b : below.entrySet()) sum.edges.get(b.getKey()).next = merge(b.getValue(), false);
    return sum;
  }

  /**
   * A choice's value: with {@code ai.mc.max} (1), its mean mixed with the value of the best follow-up choice found below it
   * when that has been tried often enough ({@code MIN_N}). A plain mean lets the many exploratory follow-ups of a busy
   * card or order drag it below a quiet one (passivity: the tree ordered fewer units than Stronger).
   */
  public boolean maxBackup = !"0".equals(sp("max", "1"));
  static final int MIN_N = 4;
  static final String[] STYLE = { "the turn played steadily", "the turn played as an assault", "the turn played as an advance together" };
  double q(Edge e, boolean ours) {
    double m = e.w / Math.max(1, e.n);
    if (!maxBackup || e.next == null || e.next.edges.isEmpty()) return m;
    double best = Double.NaN; boolean mineBelow = e.next.mine;
    for (Edge c : e.next.edges.values()) if (c.n >= MIN_N) { double v = q(c, mineBelow); if (Double.isNaN(best) || (mineBelow ? v > best : v < best)) best = v; }
    return Double.isNaN(best) ? m : (1 - MIX) * m + MIX * best;
  }
  /** The share of the best follow-up in a choice's value ({@code ai.mc.mix}, 0.5): the mean alone is too shy of busy choices, the best alone too fond of them (noise). */
  static final double MIX = Double.parseDouble(sp("mix", "0.5"));

  /** The position, squashed to (0, 1) around the root's score. */
  private double value(LookaheadBot lb, Game c, Side me) {
    if (c.phase() == Game.Phase.OVER) return c.winner() == me ? 1000 : c.winner() == null ? 0 : -1000;
    double v = score != null ? score.applyAsDouble(c, me) : lb.adapter().eval(c, me) + (tuned ? LookaheadBot.deltaTerms(c, me, MC_DELTA) : 0);
    if (learned != null) v += learned.correction(c, me);
    if (huntWeight > 0) for (Piece p : c.own(me)) if (!p.isLeader() && !p.gone && p.hex != null) v -= huntWeight * Math.min(6, Math.max(0, HeuristicBot.distEnemy(c, p.hex, me) - 2));
    if (exitWeight > 0 && !c.scenario.exits.isEmpty()) v += exitWeight * (LearnedScore.exitNear(c, me) - LearnedScore.exitNear(c, me.other()));
    return v;
  }

  /** One iteration: a fresh deal, down the tree, one new node, Standard to the horizon, the score back up the path. */
  private void iterate(LookaheadBot lb, Node root, Game g, Side me, double v0, long seed) {
    Random rr = new Random(seed);
    Game c = GameCopy.copy(g, rr); GameCopy.redeal(c, me, rr);
    HeuristicBot[] pol = new HeuristicBot[2];
    for (Side s : Side.values()) { HeuristicBot b = HeuristicBot.standard(); b.wertingen = s == me; b.artyGate = s == me && artyGate; b.cardKeep = b.spareReal = b.realReach = true; pol[s.ordinal()] = b; }
    List<Edge> path = new ArrayList<>(); List<Boolean> mine = new ArrayList<>();
    Node node = root; boolean inTree = true;
    if (stances) {   // the turn's style: a bandit over the stances at the top of the tree
      Edge pick = null; double bv = -1e18;
      for (int i = 0; i < HeuristicBot.STANCES; i++) { final int ii = i; root.edges.computeIfAbsent("stance" + i, k -> new Edge(null, STYLE[ii], 0)); }
      for (Edge e : root.edges.values()) { double u = e.n == 0 ? 1e9 - e.why.length() : q(e, true) + cx * Math.sqrt(Math.log(Math.max(1, e.avail)) / e.n); if (u > bv) { bv = u; pick = e; } }
      for (Edge e : root.edges.values()) e.avail++;
      HeuristicBot b = HeuristicBot.stance(Arrays.asList(STYLE).indexOf(pick.why)); b.wertingen = true; b.artyGate = artyGate; b.cardKeep = b.spareReal = b.realReach = true; pol[me.ordinal()] = b;
      path.add(pick); mine.add(true); if (pick.next == null) pick.next = new Node(); node = pick.next;
    } Side act = c.active(); int changes = 0, steps = 0, fails = 0;
    synchronized (this) { iterations++; }
    while (c.phase() != Game.Phase.OVER && steps++ < 1500) {
      Decision d = c.decision(); if (d == null) break;
      if (c.active() != act) { act = c.active(); if (++changes >= horizon) break; }
      Action a = null;
      if (inTree && node != null && treeDecision(c, d, me, changes)) {
        List<Edge> av = available(lb, node, c, d, me);
        if (!av.isEmpty()) {
          boolean ours = d.side == me; Edge pick = null;
          for (Edge e : av) if (e.n == 0 && (pick == null || e.prior > pick.prior)) pick = e;
          if (pick != null) inTree = false;   // expansion: the one new node of this iteration
          else {
            double bv = -1e18;
            for (Edge e : av) { double q = q(e, ours); if (!ours) q = 1 - q; double u = q + cx * Math.sqrt(Math.log(Math.max(1, e.avail)) / e.n); if (u > bv) { bv = u; pick = e; } }
          }
          for (Edge e : av) e.avail++;
          node.mine = ours;
          path.add(pick); mine.add(ours);
          if (inTree) { if (pick.next == null) pick.next = new Node(); node = pick.next; }
          a = pick.a.fresh();
        }
      }
      if (a == null) a = fails > 0 ? RandomPlayer.choose(c, rr) : pol[d.side.ordinal()].choose(c, rr);
      try { c.apply(a); fails = 0; }
      catch (RuntimeException e) {
        if (!path.isEmpty() && path.get(path.size() - 1).a != null && path.get(path.size() - 1).a.core().equals(a.core())) { synchronized (this) { abandoned++; } return; }   // a tree choice refused: no score for this iteration
        if (++fails > 30) break;
      }
    }
    double v = value(lb, c, me), q = 1 / (1 + Math.exp(-(v - v0) / scale));
    for (Edge e : path) { e.n++; e.w += q; }
    if (gains != null) { gains[0] += v - v0; gains[1]++; }
  }
  public static final long[][] SAT = new long[2][2]; public static final long[] SWAMPED = new long[2];   // DIAG issue 230
  private double seedMean; private double[] gains;   // the warm-up's running total of v - v0 (null outside a warm-up)

  /**
   * A gain every line shares (issue 230, Marengo GG07 French turn 4: the four reinforcements that arrive at the end of the
   * turn put 24 blocks, four times the scale, on every play-out, so every choice scored 98% and moving no unit won as often
   * as any move): a short warm-up of {@code ai.mc.warm} iterations (32) on a tree thrown away measures the mean gain, and
   * when it is more than {@code ai.mc.swamp} scales (3, 18 blocks) the score is centred on it instead. Below that nothing changes: a smaller shared gain is mostly the mover's own attacks, which every line gets because the score is read at the end of its turn.
   */
  public int warm = Integer.parseInt(sp("warm", "32"));
  public double swampAt = Double.parseDouble(sp("swamp", "3"));
  private double swamp(Game g, Side me, double v0, long seed, int n) {
    int w = Math.min(warm, n / 8); if (w <= 0 || swampAt <= 0) return 0;
    gains = new double[2]; Node scratch = new Node();
    try { for (int i = 0; i < w; i++) iterate(base, scratch, g, me, v0, ~seed + 104729L * i); }
    finally { double[] t = gains; gains = null; if (t[1] > 0) seedMean = t[0] / t[1]; else seedMean = 0; }
    double mean = seedMean;
    boolean on = Math.abs(mean) > swampAt * scale;
    if (Boolean.getBoolean("ai.mc.swamplog")) { Decision dd = g.decision(); System.out.printf(java.util.Locale.ROOT, "SWAMP %s %s kind %s gain %.1f v0 %.1f turn %d banners %d-%d%n", g.scenario.code, on ? "ON" : "off", dd == null ? "-" : dd.kind, mean, v0, g.turn(), g.banners(me), g.banners(me.other())); }
    synchronized (SAT) { SWAMPED[0]++; if (on) SWAMPED[1]++; }   // DIAG
    return on ? mean : 0;
  }

  /**
   * Two-player Epic games are searched too ({@code ai.mc.epic}, 1; Mark, 11 Dec 2026: "search in epic too?"), with the same
   * candidates; Stronger never searched them. Grand Battles and games of 3 or more players are still Standard's.
   */
  public boolean epic = !"0".equals(sp("epic", "1"));
  /** Iterations for an Epic choice ({@code ai.mc.epicIters}, 300): the boards and turns are bigger (600 took 1-6.5 s a choice on one core). */
  public int epicIters = Integer.parseInt(sp("epicIters", "300"));
  /** Two-player Grand Battles searched too ({@code ai.mc.grand}, on; Emil's Waterloo GB report, 18 Dec 2026: banner hexes left undefended; search on won 18 of 20 paired GB games). */
  public boolean grand = !"0".equals(sp("grand", "1"));
  boolean searchable(Game g, Decision d) {
    if (!epic || !Epic.on(g)) return LookaheadBot.searchable(g, d);
    if (d == null || !GameCopy.copyable(g) || g.players() != 2 || (g.board.isGrand() && !grand)) return false;
    switch (d.kind) {
      case PLAY_CARD: return d.cards.size() > 1;
      case ORDER: return !g.takeCommandLeaderPending();
      case MOVE: case COMBAT: return true;
      default: return false;
    }
  }

  /** The decisions in the tree: ours this turn (the searched kinds), the enemy's Command card in its reply, our own next card. */
  private boolean treeDecision(Game c, Decision d, Side me, int changes) {
    if (!searchable(c, d)) return false;
    if (d.side == me) return changes == 0 ? kinds.contains(d.kind) : nextTree && d.kind == Decision.Kind.PLAY_CARD;
    return oppTree && d.kind == Decision.Kind.PLAY_CARD;
  }

  /** This deal's choices at a tree node, each matched to its edge (created on first sight). */
  private List<Edge> available(LookaheadBot lb, Node node, Game c, Decision d, Side me) {
    List<Edge> out = new ArrayList<>();
    if (d.side == me) {
      for (LookaheadBot.Cand k : lb.candidates(c, d)) out.add(node.edges.computeIfAbsent(k.action.core(), x -> new Edge(k.action, k.why, k.prior)));
    } else {   // the enemy's card: every distinct card in the hand this deal gave it
      for (Card k : new LinkedHashSet<>(d.cards)) { Action a = new Action(Action.Type.PLAY_CARD, k.name()); out.add(node.edges.computeIfAbsent(a.core(), x -> new Edge(a, "enemy plays " + k.title, 0))); }
    }
    return out;
  }

  private static final Map<Integer, ExecutorService> POOLS = new HashMap<>();
  static synchronized ExecutorService pool(int n) {
    return POOLS.computeIfAbsent(n, k -> Executors.newFixedThreadPool(k, rr -> { Thread t = new Thread(rr, "ismcts"); t.setDaemon(true); return t; }));
  }
}

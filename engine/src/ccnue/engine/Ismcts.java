package ccnue.engine;

import ccue.engine.Side;
import java.util.*;
import java.util.concurrent.*;

/**
 * Bernabot's tree search (bot thread, 10 Dec 2026), a development level built on the Stronger level ({@link LookaheadBot#stronger()}):
 * Information-Set Monte Carlo Tree Search (single observer, open loop).
 *
 * <p>Each iteration deals the cards this side cannot see afresh ({@link GameCopy#redeal}: the other side's hands, the decks,
 * the other side's Square Track) on a private copy, so the search never reads what its seat may not see. It then walks a
 * tree of decisions from the one in hand: its own Command card, order, move and combat choices this turn (the candidates are
 * Stronger's, {@link LookaheadBot#candidates}), the other side's Command card in its reply, and its own card next turn.
 * Dice are chance: the copy rolls its own, and since the tree is keyed by the choices made and not by the positions reached,
 * each choice's value is the average over the dice met below it (open loop). Every other decision in an iteration (reactions,
 * retreats, the enemy's orders and moves, and everything once the iteration has added its one new node) is played by
 * Standard. At the horizon (by default the end of the enemy's reply) the position is scored with Stronger's position score,
 * squashed to a win chance. Choices are made by UCB over how often each was available (ISMCTS), the enemy's to minimise our
 * score; the answer is the most-visited choice at the root.
 *
 * <p>The budget is a number of iterations, not a time, so the same Random gives the same answer and games replay.
 * Decisions outside the searched kinds, and Epic, Grand Battle and 3+ player games, are Stronger's own.
 *
 * <p>Settings (system properties, for tests): {@code ai.mc.iters} (240), {@code ai.mc.horizon} active-side changes before
 * scoring (2: through the enemy's reply), {@code ai.mc.c} exploration (0.7), {@code ai.mc.scale} blocks per unit of the
 * squashed score (6), {@code ai.mc.opp} tree over the enemy's card (1), {@code ai.mc.next} tree over our next card (1),
 * {@code ai.mc.kinds} the decisions searched (PLAY_CARD,ORDER,MOVE,COMBAT), {@code ai.mc.threads} (1; root-parallel
 * trees, for live play).
 */
public final class Ismcts implements ccue.ai.Bot<Game, Action> {
  static String sp(String k, String d) { return System.getProperty("ai.mc." + k, d); }
  public int iters = Integer.parseInt(sp("iters", "240")), horizon = Integer.parseInt(sp("horizon", "2")), threads = Integer.parseInt(sp("threads", "1"));
  public double cx = Double.parseDouble(sp("c", "0.7")), scale = Double.parseDouble(sp("scale", "6"));
  public boolean oppTree = !"0".equals(sp("opp", "1")), nextTree = !"0".equals(sp("next", "1"));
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
  private final LookaheadBot base = aimed(LookaheadBot.stronger());
  private LookaheadBot aimed(LookaheadBot b) { b.exitAim = exitWeight > 0; return b; }
  private final List<LookaheadBot> helpers = new ArrayList<>();
  private String reason = "", last; private int lastHist = -1;
  public long searched, iterations, abandoned, nanos;
  public String reason() { return reason; }

  static final class Edge { final Action a; final String why; final double prior; int n, avail; double w; Node next; Edge(Action a, String why, double prior) { this.a = a; this.why = why; this.prior = prior; } }
  static final class Node { final Map<String, Edge> edges = new LinkedHashMap<>(); }

  public Action choose(Game g, Random r) {
    Decision d = g.decision();
    String key = String.valueOf(d); int h = g.historySize();
    boolean again = key.equals(last) && h == lastHist; last = key; lastHist = h;
    if (again || d == null || !kinds.contains(d.kind) || !LookaheadBot.searchable(g, d)) { Action a = base.choose(g, r); reason = base.reason(); return a; }
    long t0 = System.nanoTime(), seed = r.nextLong();
    try {
      List<LookaheadBot.Cand> root = base.candidates(g, d);
      if (root.isEmpty()) { Action a = base.choose(g, r); reason = base.reason(); return a; }
      if (root.size() == 1) { reason = root.get(0).why; return root.get(0).action; }
      searched++;
      Side me = d.side; double v0 = value(base, g, me);
      Node tree;
      if (threads <= 1) { tree = new Node(); for (int i = 0; i < iters; i++) iterate(base, tree, g, me, v0, seed + 7919L * i); }
      else tree = parallel(g, me, v0, seed);
      Edge best = null;
      for (Edge e : tree.edges.values()) if (best == null || e.n > best.n || (e.n == best.n && e.w / Math.max(1, e.n) > best.w / Math.max(1, best.n))) best = e;
      if (best == null) { Action a = base.choose(g, r); reason = base.reason(); return a; }
      reason = best.why + String.format(Locale.ROOT, " [tree search: %d of %d visits, win chance %.0f%%]", best.n, iters, 100 * best.w / Math.max(1, best.n));
      return best.a.fresh();
    } catch (RuntimeException e) {
      Action a = base.choose(g, r); reason = base.reason(); return a;
    } finally { nanos += System.nanoTime() - t0; }
  }

  /** Root-parallel: one tree per thread, each with its own share of the iterations and its own Stronger for candidates; root counts summed. */
  private Node parallel(Game g, Side me, double v0, long seed) {
    while (helpers.size() < threads) helpers.add(aimed(LookaheadBot.stronger()));
    List<Future<Node>> fs = new ArrayList<>();
    for (int t = 0; t < threads; t++) { final int tt = t; final LookaheadBot lb = helpers.get(t);
      fs.add(pool(threads).submit(() -> { Node n = new Node(); for (int i = tt; i < iters; i += threads) iterate(lb, n, g, me, v0, seed + 7919L * i); return n; })); }
    Node sum = new Node();
    for (Future<Node> f : fs) {
      Node n; try { n = f.get(); } catch (Exception e) { throw new RuntimeException(e); }
      for (Map.Entry<String, Edge> e : n.edges.entrySet()) { Edge s = sum.edges.computeIfAbsent(e.getKey(), k -> new Edge(e.getValue().a, e.getValue().why, e.getValue().prior)); s.n += e.getValue().n; s.w += e.getValue().w; s.avail += e.getValue().avail; }
    }
    return sum;
  }

  /** The position, squashed to (0, 1) around the root's score. */
  private double value(LookaheadBot lb, Game c, Side me) {
    if (c.phase() == Game.Phase.OVER) return c.winner() == me ? 1000 : c.winner() == null ? 0 : -1000;
    double v = score != null ? score.applyAsDouble(c, me) : lb.adapter().eval(c, me);
    if (learned != null) v += learned.correction(c, me);
    if (exitWeight > 0 && !c.scenario.exits.isEmpty()) v += exitWeight * (LearnedScore.exitNear(c, me) - LearnedScore.exitNear(c, me.other()));
    return v;
  }

  /** One iteration: a fresh deal, down the tree, one new node, Standard to the horizon, the score back up the path. */
  private void iterate(LookaheadBot lb, Node root, Game g, Side me, double v0, long seed) {
    Random rr = new Random(seed);
    Game c = GameCopy.copy(g, rr); GameCopy.redeal(c, me, rr);
    HeuristicBot[] pol = new HeuristicBot[2];
    for (Side s : Side.values()) { HeuristicBot b = HeuristicBot.standard(); b.wertingen = s == me; b.cardKeep = b.spareReal = b.realReach = true; pol[s.ordinal()] = b; }
    List<Edge> path = new ArrayList<>(); List<Boolean> mine = new ArrayList<>();
    Node node = root; boolean inTree = true; Side act = c.active(); int changes = 0, steps = 0, fails = 0;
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
            for (Edge e : av) { double q = e.w / e.n; if (!ours) q = 1 - q; double u = q + cx * Math.sqrt(Math.log(Math.max(1, e.avail)) / e.n); if (u > bv) { bv = u; pick = e; } }
          }
          for (Edge e : av) e.avail++;
          path.add(pick); mine.add(ours);
          if (inTree) { if (pick.next == null) pick.next = new Node(); node = pick.next; }
          a = pick.a.fresh();
        }
      }
      if (a == null) a = fails > 0 ? RandomPlayer.choose(c, rr) : pol[d.side.ordinal()].choose(c, rr);
      try { c.apply(a); fails = 0; }
      catch (RuntimeException e) {
        if (!path.isEmpty() && path.get(path.size() - 1).a.core().equals(a.core())) { synchronized (this) { abandoned++; } return; }   // a tree choice refused: no score for this iteration
        if (++fails > 30) break;
      }
    }
    double v = value(lb, c, me), q = 1 / (1 + Math.exp(-(v - v0) / scale));
    for (Edge e : path) { e.n++; e.w += q; }
  }

  /** The decisions in the tree: ours this turn (the searched kinds), the enemy's Command card in its reply, our own next card. */
  private boolean treeDecision(Game c, Decision d, Side me, int changes) {
    if (!LookaheadBot.searchable(c, d)) return false;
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

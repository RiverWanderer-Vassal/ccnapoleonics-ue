// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;
import java.util.concurrent.*;

/**
 * Bernabot's turn planner (bot thread, 10 Dec 2026; from CCA's Varrobot planner, 0.1.302): the Command card to play,
 * and the style of the turn, are chosen by playing the turn out. For each card in hand and each of the
 * {@link HeuristicBot#stance stances} (as Standard, assault, advance together), it plays the game on private copies
 * ({@link GameCopy}, the other hand and the decks dealt again from the cards it has not seen) for three turns: its own
 * turn with that card in that stance, the enemy's reply and its own next turn, several times with different dice; it
 * scores where each ends (banners and blocks) and plays the card and stance with the best average. The rest of the
 * turn is Standard's in the stance chosen. It leaves Standard's own card only for one that plays out at least half a
 * banner better (noise goes to Standard). Two-player games that are neither Epic nor a Grand Battle; elsewhere Standard.
 * Settings (system properties, for tests): {@code ai.plan.samples} (6), {@code ai.plan.plies} (3),
 * {@code ai.plan.threads} (cores - 1, at most 4), {@code ai.plan.margin} (2 blocks), {@code ai.plan.off}.
 * Paired games against HeuristicBot.standard() (every 2-player built-in scenario, each side): 509-289-2 of 800, 63.7%;
 * against the Stronger level (LookaheadBot.stronger()) 27.5% of 400 (the Stronger level beats Standard 85%).
 */
public final class TurnPlanner implements ccue.ai.Bot<Game, Action> {
  static int prop(String k, int d) { String v = System.getProperty("ai.plan." + k); return v == null ? d : Integer.parseInt(v); }
  static final int SAMPLES = prop("samples", 6), PLIES = prop("plies", 3),
    THREADS = prop("threads", Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 1)));
  static final boolean OFF = Boolean.getBoolean("ai.plan.off");
  static final double E_BANNER = 4.0;
  /** How much better (in blocks; 2 = half a banner) the best card must play out than Standard's own card to be played instead; ties and
   *  noise go to Standard's card (AI case rolica-12nov-1: Fire and Hold with no unit able to fire, by a fraction of a block). */
  static final double MARGIN = Double.parseDouble(System.getProperty("ai.plan.margin", "2.0"));
  private static final String[] NAMES = { "steady", "assault", "advance together" };

  private final HeuristicBot[] bots = new HeuristicBot[HeuristicBot.STANCES];
  { for (int i = 0; i < bots.length; i++) bots[i] = HeuristicBot.stance(i); }
  private int stance;
  private String reason = "";
  public long searched, rollouts, nanos;
  public int[] stanceCount = new int[HeuristicBot.STANCES];
  public String reason() { return reason; }

  public Action choose(Game g, Random r) {
    Decision d = g.decision();
    if (!OFF && d != null && d.kind == Decision.Kind.PLAY_CARD && g.players() == 2 && !Epic.on(g) && !g.board.isGrand() && GameCopy.copyable(g)) {
      stance = 0;
      List<Card> cs = new ArrayList<>(new LinkedHashSet<>(d.cards));
      if (!cs.isEmpty()) try { Action a = search(g, d.side, cs, r); if (a != null) return a; } catch (RuntimeException e) { /* Standard below */ }
    }
    HeuristicBot b = bots[stance];
    Action a = b.choose(g, r); reason = b.reason(); return a;
  }

  Action search(Game g, Side me, List<Card> cards, Random r) {
    long t0 = System.nanoTime();
    int ns = HeuristicBot.STANCES, n = cards.size() * ns;
    long base = r.nextLong();
    Game[][] copies = new Game[n][SAMPLES];
    for (int k = 0; k < SAMPLES; k++) for (int i = 0; i < n; i++) {
      Game c = GameCopy.copy(g, new Random(base + 7919L * k));
      GameCopy.redeal(c, me, new Random(base * 31 + k));
      copies[i][k] = c;
    }
    double[][] v = new double[n][SAMPLES];
    if (THREADS > 1) {
      List<Future<?>> fs = new ArrayList<>();
      for (int i = 0; i < n; i++) for (int k = 0; k < SAMPLES; k++) { final int ii = i, kk = k;
        fs.add(pool().submit(() -> { v[ii][kk] = rollout(copies[ii][kk], me, cards.get(ii / ns), ii % ns, new Random(base + 13L * kk)); })); }
      for (Future<?> f : fs) try { f.get(); } catch (Exception e) { throw new RuntimeException(e); }
    } else for (int i = 0; i < n; i++) for (int k = 0; k < SAMPLES; k++) v[i][k] = rollout(copies[i][k], me, cards.get(i / ns), i % ns, new Random(base + 13L * k));
    int best = -1; double bv = -1e18;
    for (int i = 0; i < n; i++) { double t = 0; int m = 0; for (double x : v[i]) if (!Double.isNaN(x)) { t += x; m++; } if (m > 0 && t / m > bv) { bv = t / m; best = i; } }
    searched++; rollouts += (long) n * SAMPLES; nanos += System.nanoTime() - t0;
    if (best < 0) return null;
    // Standard's own card, in its best stance, unless the best card plays out clearly better
    Action sa = HeuristicBot.standard().choose(g, new Random(base));
    int sc = sa == null || sa.type != Action.Type.PLAY_CARD ? -1 : cards.indexOf(Card.valueOf(sa.arg(0)));
    if (sc >= 0) {
      int sb = -1; double sv = -1e18;
      for (int i = sc * ns; i < sc * ns + ns; i++) { double t = 0; int m = 0; for (double x : v[i]) if (!Double.isNaN(x)) { t += x; m++; } if (m > 0 && t / m > sv) { sv = t / m; sb = i; } }
      if (sb >= 0 && bv - sv < MARGIN) { best = sb; bv = sv; }
    }
    Card card = cards.get(best / ns); stance = best % ns; stanceCount[stance]++;
    reason = String.format(Locale.ROOT, "plays %s for a turn of %s: it played each card out for this turn, the reply and the next (look-ahead %.1f)", card.title, NAMES[stance], bv);
    return new Action(Action.Type.PLAY_CARD, card.name());
  }

  static double rollout(Game c, Side me, Card card, int st, Random r) {
    try { c.apply(new Action(Action.Type.PLAY_CARD, card.name())); } catch (RuntimeException e) { return Double.NaN; }
    HeuristicBot mine = HeuristicBot.stance(st), opp = HeuristicBot.standard();
    Side act = me; int changes = 0, steps = 0, fails = 0;
    while (c.phase() != Game.Phase.OVER && steps++ < 1500) {
      Decision d = c.decision(); if (d == null) break;
      if (c.active() != act) { act = c.active(); if (++changes >= PLIES) break; }
      Action a = fails > 0 ? RandomPlayer.choose(c, r) : (d.side == me ? mine : opp).choose(c, r);
      try { c.apply(a); fails = 0; } catch (RuntimeException e) { if (++fails > 30) break; }
    }
    return eval(c, me);
  }

  static double eval(Game g, Side me) {
    if (g.phase() == Game.Phase.OVER) return g.winner() == me ? 1000 : g.winner() == null ? 0 : -1000;
    double v = E_BANNER * (g.banners(me) - g.banners(me.other()));
    for (Piece p : g.own(me)) if (!p.isLeader()) v += p.blocks;
    for (Piece p : g.own(me.other())) if (!p.isLeader()) v -= p.blocks;
    return v;
  }

  private static ExecutorService POOL;
  static synchronized ExecutorService pool() {
    if (POOL == null) POOL = Executors.newFixedThreadPool(THREADS, rr -> { Thread t = new Thread(rr, "turn-planner"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });
    return POOL;
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * Paired games for the tree search (bot thread, 10 Dec 2026): {@link Ismcts} against the Stronger level (or, with
 * {@code -Dmatch.vs=mc}, against the same search without its learned score)
 * ({@link LookaheadBot#stronger()}) on every built-in two-player standard scenario, the same seed played from each side.
 * Prints each game, the running score, the time per searched choice and how busy each side was (orders, attacks per turn:
 * passivity).
 * {@code java -cp <classes> ccnue.engine.MctsMatch <games per scenario and side> <threads> <seed base> [scenario regex]}
 * with the search's settings as {@code -Dai.mc.*} properties.
 */
public final class MctsMatch {
  public static void main(String[] a) throws Exception {
    int n = Integer.parseInt(a[0]), threads = Integer.parseInt(a[1]); long base = Long.parseLong(a[2]);
    String only = a.length > 3 ? a[3] : null;
    List<Object[]> jobs = new ArrayList<>();
    for (String text : Scenario.builtIn()) {
      Scenario sc0 = Scenario.parse(text);
      boolean ep = Boolean.getBoolean("match.epic");   // -Dmatch.epic=true: the two-player Epic scenarios instead
      if (ep ? !sc0.code.startsWith("EPIC") : (sc0.code.startsWith("EPIC") || sc0.code.startsWith("GB") || (!Boolean.getBoolean("match.gg") && (sc0.code.startsWith("GG") || sc0.code.startsWith("GX"))))) continue;
      if (only != null && !sc0.code.matches(only)) continue;
      for (int i = 0; i < n; i++) { long seed = 7000L * (i + 1 + base) + sc0.code.hashCode(); for (Side s : Side.values()) jobs.add(new Object[] { text, s, seed }); }
    }
    Collections.shuffle(jobs, new Random(42 + base));
    // -Dmatch.skip=<log>: games already played in an earlier run of the same seeds (a run cut short) are left out
    String skip = System.getProperty("match.skip");
    if (skip != null) { Set<String> done = new HashSet<>();
      for (String line : java.nio.file.Files.readAllLines(java.nio.file.Paths.get(skip))) { String[] w = line.split(" "); if (w.length > 3 && w[0].matches("\\d+")) done.add(w[1] + " " + w[2]); }
      jobs.removeIf(j -> done.contains(Scenario.parse((String) j[0]).code + " " + j[1])); System.out.println("skipping " + done.size() + " games already played"); }
    AtomicInteger games = new AtomicInteger(), wins = new AtomicInteger(), losses = new AtomicInteger(), other = new AtomicInteger();
    long[] st = new long[10]; double[] time = new double[2];
    ExecutorService ex = Executors.newFixedThreadPool(threads); long t0 = System.currentTimeMillis();
    for (Object[] j : jobs) ex.submit(() -> {
      String text = (String) j[0]; Side me = (Side) j[1]; long seed = (Long) j[2];
      try {
        boolean ep = Boolean.getBoolean("match.epic");
        Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(new LinkedHashSet<>(ep ? Arrays.asList("PLAYERS:2") : Collections.<String>emptyList()));
        if (Epic.on(g) != ep || g.players() != 2 || g.board.isGrand()) return;
        Ismcts mc = new Ismcts(); LookaheadBot ls = LookaheadBot.stronger();
        mc.trees = Integer.getInteger("match.trees", 1);   // -Dmatch.trees=N: N root-parallel trees
        Ismcts om = null; if ("mc".equals(System.getProperty("match.vs"))) { om = new Ismcts(); om.learned = null; om.stances = false; }   // the same search without the learned score
        if ("noswamp".equals(System.getProperty("match.vs"))) { om = new Ismcts(); om.swampAt = 0; }   // -Dmatch.vs=noswamp: the same search without the swamp check (issue 230)
        if (Integer.getInteger("match.vstrees") != null) { om = new Ismcts(); om.trees = Integer.getInteger("match.vstrees"); }   // -Dmatch.vstrees=M: against M trees
        if (Boolean.getBoolean("match.pertree")) {   // -Dmatch.pertree=true: iterations per tree as BernaBot has them (AiRecord), not shared
          mc.iters = AiRecord.ITERS_PER_TREE * mc.trees; mc.epicIters = AiRecord.EPIC_ITERS_PER_TREE * mc.trees;
          if (om != null) { om.iters = AiRecord.ITERS_PER_TREE * om.trees; om.epicIters = AiRecord.EPIC_ITERS_PER_TREE * om.trees; } }
        Random rb = new Random(seed * 7919 + 13), ro = new Random(seed * 104729 + 3);
        int steps = 0, rej = 0; long[] cnt = new long[6];   // me: orders, attacks, attacks on damaged units; then the other side
        while (g.phase() != Game.Phase.OVER && steps < 60000 && g.turn() < (ep ? 400 : 150)) {
          Decision d = g.decision(); boolean mine = d.side == me;
          Action act = mine ? mc.choose(g, rb) : om != null ? om.choose(g, ro) : ls.choose(g, ro);
          int off = mine ? 0 : 3;
          if (act.type == Action.Type.ORDER) cnt[off]++;
          if (act.type == Action.Type.ATTACK) { cnt[off + 1]++; try { Piece t = g.unitAt(Board.parse(act.args.get(1))); if (t != null && t.type != null && t.blocks < t.full()) cnt[off + 2]++; } catch (Exception e) { } }
          try { g.apply(act); steps++; rej = 0; } catch (RuntimeException e) { if (++rej > 20) break; }
        }
        int turns = Math.max(1, g.turn());
        int k = games.incrementAndGet(); String r;
        if (g.phase() != Game.Phase.OVER || g.winner() == null) { other.incrementAndGet(); r = "none"; } else if (g.winner() == me) { wins.incrementAndGet(); r = "win"; } else { losses.incrementAndGet(); r = "loss"; }
        synchronized (st) { for (int i = 0; i < 6; i++) st[i] += cnt[i]; st[6] += turns; if (mc.stances) for (int i = 0; i < 3; i++) st[7 + i] += mc.styleCount[i]; time[0] += mc.nanos / 1e9; time[1] += mc.searched; }
        double sc = (wins.get() + 0.5 * other.get()) / k, se = Math.sqrt(sc * (1 - sc) / k);
        System.out.printf(Locale.ROOT, "SAT with %d/%d without %d/%d; recentred %d of %d searches%n", Ismcts.SAT[1][1], Ismcts.SAT[1][0], Ismcts.SAT[0][1], Ismcts.SAT[0][0], Ismcts.SWAMPED[1], Ismcts.SWAMPED[0]);   // DIAG
        System.out.printf(Locale.ROOT, "%d %s %s %s %d-%d | %d-%d-%d score %.1f%% ±%.1f (%.0f min) | %.2f s/choice (%.0f iters, %d abandoned) | per turn: mc ord %.2f att %.2f dmg %.2f ; stronger ord %.2f att %.2f dmg %.2f%n",
          k, Scenario.parse(text).code, me, r, g.banners(me), g.banners(me.other()), wins.get(), losses.get(), other.get(), 100 * sc, 196 * se, (System.currentTimeMillis() - t0) / 60000.0,
          time[0] / Math.max(1, time[1]), (double) mc.iterations / Math.max(1, mc.searched), mc.abandoned,
          2.0 * st[0] / st[6], 2.0 * st[1] / st[6], 2.0 * st[2] / st[6], 2.0 * st[3] / st[6], 2.0 * st[4] / st[6], 2.0 * st[5] / st[6]);
        if (mc.stances && k % 10 == 0) System.out.println("styles chosen " + st[7] + " " + st[8] + " " + st[9]);
      } catch (Throwable e) { System.out.println("ERR " + e); e.printStackTrace(System.out); }
    });
    ex.shutdown(); ex.awaitTermination(30, TimeUnit.DAYS);
    System.out.println("DONE");
  }
}

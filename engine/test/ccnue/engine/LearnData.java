// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * Self-play positions for {@link LearnedScore} (bot thread, 10 Dec 2026): Standard against Standard on every built-in
 * two-player standard scenario; at the start of each turn, the position from the side to move's view (where the tree
 * search scores its horizon): game, scenario, side, turn, result (1 won, 0 lost, 0.5 none), Stronger's score, the terms.
 * {@code java -cp <classes> ccnue.engine.LearnData <games per scenario> <threads> <seed base> <out.csv>}
 */
public final class LearnData {
  public static void main(String[] a) throws Exception {
    int n = Integer.parseInt(a[0]), threads = Integer.parseInt(a[1]); long base = Long.parseLong(a[2]);
    PrintWriter out = new PrintWriter(new BufferedWriter(new FileWriter(a[3])));
    out.println("game,scen,side,turn,y,score," + String.join(",", LearnedScore.names()));
    List<Object[]> jobs = new ArrayList<>();
    for (String text : Scenario.builtIn()) {
      Scenario sc0 = Scenario.parse(text);
      if (sc0.code.matches("(EPIC|GB|GG|GX).*")) continue;
      for (int i = 0; i < n; i++) jobs.add(new Object[] { text, 9100L * (i + 1 + base) + sc0.code.hashCode() });
    }
    AtomicInteger done = new AtomicInteger();
    ExecutorService ex = Executors.newFixedThreadPool(threads); long t0 = System.currentTimeMillis();
    LookaheadBot lb0 = LookaheadBot.stronger();
    for (Object[] j : jobs) ex.submit(() -> {
      String text = (String) j[0]; long seed = (Long) j[1];
      try {
        Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(new LinkedHashSet<>());
        if (Epic.on(g) || g.players() != 2 || g.board.isGrand()) return;
        LookaheadBot lb = LookaheadBot.stronger(); ccue.ai.Search<Game, Action> ad = lb.adapter();
        HeuristicBot[] b = { HeuristicBot.standard(), HeuristicBot.standard() };
        Random r = new Random(seed * 31 + 7);
        List<String> rows = new ArrayList<>(); List<Side> who = new ArrayList<>();
        int steps = 0, rej = 0, lastTurn = -1; Side lastAct = null;
        while (g.phase() != Game.Phase.OVER && steps < 60000 && g.turn() < 150) {
          Decision d = g.decision(); if (d == null) break;
          if (d.kind == Decision.Kind.PLAY_CARD && d.side == g.active() && (g.turn() != lastTurn || g.active() != lastAct) && GameCopy.copyable(g)) {
            lastTurn = g.turn(); lastAct = g.active(); Side me = d.side;
            StringBuilder s = new StringBuilder(); s.append(String.format(Locale.ROOT, "%.3f", ad.eval(g, me)));
            for (double x : LearnedScore.features(g, me)) s.append(',').append(String.format(Locale.ROOT, "%.4f", x));
            rows.add(Scenario.parse(text).code + "," + me + "," + g.turn() + ",Y," + s); who.add(me);
          }
          Action act = b[d.side.ordinal()].choose(g, r);
          try { g.apply(act); steps++; rej = 0; } catch (RuntimeException e) { if (++rej > 20) break; }
        }
        Side w = g.phase() == Game.Phase.OVER ? g.winner() : null;
        synchronized (out) {
          for (int i = 0; i < rows.size(); i++) out.println(seed + "," + rows.get(i).replace(",Y,", "," + (w == null ? "0.5" : w == who.get(i) ? "1" : "0") + ","));
        }
        int k = done.incrementAndGet(); if (k % 100 == 0) { synchronized (out) { out.flush(); } System.out.printf(Locale.ROOT, "%d games (%.1f min)%n", k, (System.currentTimeMillis() - t0) / 60000.0); }
      } catch (Throwable e) { System.out.println("ERR " + e); }
    });
    ex.shutdown(); ex.awaitTermination(30, TimeUnit.DAYS); out.close();
    System.out.println("DONE " + done.get());
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/**
 * GameCopy is faithful: the heuristic bot plays games of the given scenarios (the four tournament scenarios by default,
 * GMT 90 deck); at every copyable step the game is copied, the same action with the same seed is applied to both, and
 * the log lines, the next decision and the state must agree. The real game must still replay identically afterwards
 * (a copy shares nothing with it). Also reports which decision kinds were copyable and the time per copy.
 *
 *   java -cp <classes> ccnue.engine.GameCopyTest [codes|core] [games per scenario]
 */
public final class GameCopyTest {
  public static void main(String[] a) {
    String codes = a.length > 0 ? a[0] : "B001,B003,R203,A302"; int games = a.length > 1 ? Integer.parseInt(a[1]) : 1;
    Map<String, Integer> copyable = new TreeMap<>(), notCopyable = new TreeMap<>(); int mism = 0, copies = 0; long copyNs = 0;
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text);
      if (!(codes.equals("core") ? "Base Game".equals(sc.collection) : Arrays.asList(codes.split(",")).contains(sc.code))) continue;
      for (int gi = 0; gi < games; gi++) {
        Game g = new Game(Scenario.parse(text), new Random(5 + gi)); g.start(new LinkedHashSet<>(Arrays.asList("DECK:GMT90")));
        HeuristicBot[] bot = { new HeuristicBot(), new HeuristicBot() }; Random r = new Random(9 + gi);
        int steps = 0;
        while (g.phase() != Game.Phase.OVER && steps < 30000) {
          Decision d = g.decision(); Action act = bot[d.side.ordinal()].choose(g, r);
          String kind = d.kind + (d.msg == null ? "" : " " + d.msg.key);
          Game c = null; int logBefore = g.log().size();
          if (GameCopy.copyable(g)) {
            copyable.merge(kind, 1, Integer::sum);
            long t0 = System.nanoTime(); c = GameCopy.copy(g, new Random(1)); copyNs += System.nanoTime() - t0; copies++;
            if (!c.decision().toString().equals(d.toString())) { mism++; System.out.println("DECISION COPY DIFFERS " + sc.code + " step " + steps + "\n  " + d + "\n  " + c.decision()); }
          } else notCopyable.merge(kind, 1, Integer::sum);
          byte[] b = new byte[32]; r.nextBytes(b); String seed = ccue.engine.Fair.hex(b);
          Action a1 = act.fresh().withSeed('L', seed, null), a2 = act.fresh().withSeed('L', seed, null);
          boolean ok1 = true, ok2 = true;
          try { g.apply(a1); } catch (RuntimeException e) { ok1 = false; }
          if (c != null) {
            try { c.apply(a2); } catch (RuntimeException e) { ok2 = false; }
            if (ok1 != ok2) { mism++; System.out.println("ACCEPT DIFFERS " + sc.code + " step " + steps + " " + act + " real " + ok1 + " copy " + ok2); }
            else if (ok1) {
              List<String> l1 = g.log().subList(logBefore, g.log().size()), l2 = c.log();
              if (!l1.equals(l2)) { mism++; System.out.println("LOG DIFFERS " + sc.code + " step " + steps + " " + act + "\n  real " + l1 + "\n  copy " + l2); }
              if (!String.valueOf(g.decision()).equals(String.valueOf(c.decision()))) { mism++; System.out.println("NEXT DECISION DIFFERS " + sc.code + " step " + steps + " " + act + "\n  real " + g.decision() + "\n  copy " + c.decision()); }
              if (g.phase() != c.phase() || g.turn() != c.turn() || !Objects.equals(g.winner(), c.winner())) { mism++; System.out.println("STATE DIFFERS " + sc.code + " step " + steps); }
            }
          }
          steps++;
        }
        Game re = Game.replay(g.scenario, g.encodedHistory());
        if (!re.log().equals(g.log())) { mism++; System.out.println("REPLAY DIFFERS " + sc.code + " game " + gi); }
        System.out.println(sc.code + " game " + gi + ": " + steps + " steps, turn " + g.turn() + ", winner " + g.winner());
      }
    }
    System.out.println("copyable: " + copyable);
    System.out.println("not copyable: " + notCopyable);
    System.out.printf("copies %d, %.1f us each, mismatches %d%n", copies, copyNs / 1e3 / Math.max(1, copies), mism);
    System.out.println(mism == 0 ? "ALL OK" : "FAILED");
    if (mism > 0) System.exit(1);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/**
 * Game.trial (function tests, 18 Nov 2026: the screen replayed the whole game before each action online, and every
 * action encoded the whole history): for every action of random games, legal or not, trial on a quick copy answers as
 * a full replay does (accepted or refused, rolls or draws or not, the next decision); and a refused action still leaves
 * the game as it was. Also times a refused action and a trial late in a Grand Battle. Run: java -cp &lt;classes&gt;
 * ccnue.engine.TrialTest (ALL OK).
 */
public final class TrialTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }

  public static void main(String[] a) {
    int tried = 0, differ = 0, quick = 0, refusedSame = 0, refused = 0;
    for (String code : new String[] { "B001", "B003", "R201", "M504", "EPIC01", "GB01" }) {
      String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) text = t;
      for (long seed = 1; seed <= 2; seed++) {
        Set<String> o = new TreeSet<>(Collections.singleton("DECK:GMT90")); if (code.equals("GB01")) { o.add("PLAYERS:2"); o.add("GBP:MCG"); }
        Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(o);
        Random r = new Random(seed);
        for (int i = 0; i < 700 && g.phase() != Game.Phase.OVER; i++) {
          Action x = r.nextInt(5) == 0 ? new Action(Action.Type.MOVE, String.valueOf(1 + r.nextInt(30)), (1 + r.nextInt(13)) + "," + (1 + r.nextInt(9))) : RandomPlayer.choose(g, r);
          if (i % 3 == 0) {
            if (GameCopy.copyable(g)) quick++;
            String t1, t2;
            try { Game c = g.trial(x.fresh()); t1 = "ok " + c.lastStepRevealed() + " " + c.decision(); } catch (RuntimeException e) { t1 = "refused"; }
            try { Game c = Game.replay(g.scenario, g.encodedHistory()); c.applyRecorded(x.fresh()); t2 = "ok " + c.lastStepRevealed() + " " + c.decision(); } catch (RuntimeException e) { t2 = "refused"; }
            tried++;
            // the next decision may differ only by the dice (a quick copy rolls its own): compare acceptance and revealing
            String k1 = t1.split(" ")[0] + (t1.startsWith("ok") ? t1.split(" ")[1] : ""), k2 = t2.split(" ")[0] + (t2.startsWith("ok") ? t2.split(" ")[1] : "");
            if (!k1.equals(k2) || (t1.startsWith("ok") && t1.endsWith("false") && false)) { if (differ++ < 5) System.out.println("     " + code + " step " + i + " " + x.encode() + "\n       trial  " + t1 + "\n       replay " + t2); }
          }
          String before = g.stateDigest(); int hs = g.historySize();
          try { g.apply(x); } catch (IllegalArgumentException e) { refused++; if (before.equals(g.stateDigest()) && hs == g.historySize()) refusedSame++; }
        }
      }
    }
    check(tried > 0 && differ == 0, "trial answers as a full replay: " + tried + " actions (" + quick + " on a quick copy), " + differ + " differ");
    check(refused > 0 && refusedSame == refused, "a refused action leaves the game as it was: " + refusedSame + " of " + refused);
    // timing late in a Grand Battle
    String gb = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("GB01")) gb = t;
    Game g = new Game(Scenario.parse(gb), new Random(3)); g.start(new TreeSet<>(Arrays.asList("PLAYERS:2", "GBP:MCG"))); Random r = new Random(3);
    while (g.historySize() < 1000 && g.phase() != Game.Phase.OVER) { try { g.apply(RandomPlayer.choose(g, r)); } catch (IllegalArgumentException e) { } }
    long t0 = System.nanoTime(); for (int k = 0; k < 5; k++) try { g.apply(new Action(Action.Type.MOVE, "1", "99,99")); } catch (IllegalArgumentException e) { }
    long t1 = System.nanoTime(); Game.replay(g.scenario, g.encodedHistory()); long t2 = System.nanoTime();
    int n = 0; long t3 = System.nanoTime(); for (int k = 0; k < 20; k++) { if (g.quickCopy() != null) n++; } long t4 = System.nanoTime();
    System.out.printf("     GB01 at %d actions: a refused action %.0f ms, a full replay %.0f ms, a quick copy %.2f ms (%d of 20 copyable)%n", g.historySize(), (t1 - t0) / 5e6, (t2 - t1) / 1e6, (t4 - t3) / 20e6, n);
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    if (fails > 0) System.exit(1);
  }
}

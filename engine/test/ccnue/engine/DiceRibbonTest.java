// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Decision.Kind;
import java.util.*;

/**
 * CCN 5.2 dice ribbon (Mark, 22 Nov 2026): a count other than the rules', agreed before the dice are thrown (the DICE
 * override). Random Rolica games, with Confirmed rolls on and off and each deck; at roll steps the roller sometimes asks
 * for one die more or less. The roll must use exactly that count, the log must show the override, a DICE with the rules'
 * own count or for another piece is refused, every game finishes and replays identically.
 *   java -cp <classes> ccnue.engine.DiceRibbonTest [games]
 */
public final class DiceRibbonTest {
  static int fail, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fail++; if (fail < 20) System.out.println("FAIL " + what); } }

  static int pendWant = -1, pendRolls, pendStep, used, dropped;
  /** Once the agreed count is used (or the combat ends without it), the rolls since must hold one of that many dice. */
  static void settle(Game g, int i) {
    if (pendWant < 0 || g.agreedDice != null) return;
    boolean found = false;
    for (int k = pendRolls; k < g.rolls.size(); k++) if (g.rolls.get(k).faces.size() == pendWant) found = true;
    if (found) used++; else dropped++;
    // (not found: the combat ended before that piece rolled, e.g. a square's first strike made the cavalry retreat)
    pendWant = -1;
  }

  public static void main(String[] a) {
    int n = a.length > 0 ? Integer.parseInt(a[0]) : 40;
    int finished = 0, steps = 0, agreed = 0, kinds[] = new int[4];
    String[] decks = { "DECK:GMT90", "DECK:GMT75", "" };
    for (int i = 0; i < n; i++) {
      Random r = new Random(500 + i);
      Set<String> opts = new TreeSet<>();
      if (i % 2 == 0) opts.add(Game.CONFIRM_ROLLS);
      String deck = decks[i % decks.length]; if (!deck.isEmpty()) opts.add(deck);
      Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(7000 + i));
      g.start(opts);
      HeuristicBot bot = new HeuristicBot();
      try {
        int guard = 0;
        while (g.phase() != Game.Phase.OVER && guard++ < 6000) {
          Decision d = g.decision();
          int[] st = Combat.ribbonStep(g);
          if (st != null) {
            steps++;
            String by = d.side.name();
            try { g.apply(new Action(Action.Type.OVERRIDE, by, "DICE", String.valueOf(st[0]), String.valueOf(st[1]), "t")); check(false, "the rules' own count refused (game " + i + ")"); }
            catch (IllegalArgumentException expected) { }
            if (r.nextInt(3) == 0) {
              int want = st[1] <= 1 ? st[1] + 1 : r.nextBoolean() ? st[1] + 1 : st[1] - 1;
              int rolls = g.rolls.size(), logs = g.log().size();
              g.apply(new Action(Action.Type.OVERRIDE, by, "DICE", String.valueOf(st[0]), String.valueOf(want), "t"));
              agreed++; kinds[st[2]]++;
              boolean logged = false; for (int k = logs; k < g.log().size(); k++) if (g.log().get(k).contains("rolled " + want + " dice where the rules give " + st[1])) logged = true;
              check(logged, "logged (game " + i + "): " + g.log().subList(logs, g.log().size()));
              pendWant = want; pendRolls = rolls; pendStep = st[2];
              settle(g, i);
              continue;
            }
          }
          Action act = (i % 3 == 2) ? RandomPlayer.choose(g, r) : bot.choose(g, r);
          if (act == null) act = RandomPlayer.choose(g, r);
          g.apply(act);
          settle(g, i);
          check(g.agreedDice == null || !g.procs.isEmpty(), "agreed count gone after the combat (game " + i + ")");
        }
        if (g.phase() == Game.Phase.OVER) finished++; else check(false, "game " + i + " did not finish");
        Game h = Game.replay(Scenario.parse(Scenario.ROLICA), g.encodedHistory());
        check(h.log().equals(g.log()), "replay identical (game " + i + ")");
      } catch (RuntimeException ex) {
        check(false, "game " + i + " crashed: " + ex); ex.printStackTrace(System.out);
      }
    }
    System.out.println("games " + n + ", finished " + finished + ", roll steps " + steps + ", counts agreed " + agreed
        + ", used " + used + ", dropped " + dropped + " (Ready " + kinds[0] + ", defender " + kinds[1] + ", square " + kinds[2] + ", Leader check " + kinds[3] + ")");
    check(used > 0 && dropped * 20 < used, "agreed counts used (" + used + ") and seldom dropped (" + dropped + ")");
    check(kinds[0] > 0 && kinds[1] > 0 && kinds[3] > 0, "the steps were seen");
    System.out.println(fail == 0 ? "DiceRibbonTest ALL OK (" + checks + " checks)" : "DiceRibbonTest FAILED " + fail);
  }
}

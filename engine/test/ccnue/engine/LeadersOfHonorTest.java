// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/**
 * Leaders of Honor (Mark, 1 Dec 2026, Lemming100 MD15 [t11.4.436]: "The official rule is simply give +1 hex for Take
 * Command cards"): every Leader a scenario's special rules name as a Leader of Honor has its honor line (SCEN_1201), and
 * a Take Command card issued to him orders 4 hexes, not 3 (Orders.tcLimit, TC_1110). A game begun before SCEN_1201 keeps
 * the honor lines it had.
 * Run: java -cp &lt;classes&gt; ccnue.engine.LeadersOfHonorTest (ALL OK).
 */
public final class LeadersOfHonorTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static String text(String code) { for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) return t; throw new IllegalArgumentException(code); }
  static Game game(String code, boolean now) {
    Game g = new Game(Scenario.parse(text(code)), new Random(1));
    Action st = Game.startAction(new TreeSet<>()); if (!now) st.args.remove(Game.SCEN_1201);
    g.apply(st); return g;
  }
  static Piece leader(Game g, String name) { for (Piece p : g.pieces) if (p.isLeader() && name.equals(p.name)) return p; return null; }

  public static void main(String[] a) {
    String[][] added = { { "MD07", "Wittgenstein" }, { "MD07", "Saint-Cyr" }, { "MD16", "Wrede" }, { "MD16", "Macdonald" }, { "MD19", "Nansouty" },
                         { "MD21", "Thielmann" }, { "MD22", "Schwarzenberg" }, { "MM16", "Gudin" } };
    for (boolean now : new boolean[] { true, false }) {
      String w = now ? " (new game)" : " (game begun before SCEN_1201)";
      for (String[] x : added) {
        Game g = game(x[0], now); Piece l = leader(g, x[1]);
        check(l != null && g.leaderOfHonor(l) == now, x[0] + " " + x[1] + " is a Leader of Honor: " + now + w);
        if (l != null) { g.tcLeader = l.id; check(Orders.tcLimit(g) == (now ? 4 : 3), x[0] + " Take Command to " + x[1] + " orders " + (now ? 4 : 3) + " hexes" + w); }
      }
      Game g = game("MD15", now);
      for (String n : new String[] { "Picton", "Ney", "Blücher" }) { Piece l = leader(g, n); if (l != null) check(g.leaderOfHonor(l), "MD15 " + n + " is a Leader of Honor" + w); }
      Piece hill = leader(g, "Hill"); g.tcLeader = hill.id;
      check(!g.leaderOfHonor(hill) && Orders.tcLimit(g) == 3, "MD15 Hill is not: Take Command orders 3 hexes" + w);
    }
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    if (fails > 0) System.exit(1);
  }
}

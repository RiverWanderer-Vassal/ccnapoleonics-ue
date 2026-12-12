// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * The Epic and Grand Battle set-ups checked hex by hex against GMT's scans (23 Nov 2026, docs/scenario-source-audit.md,
 * "Second pass"): the corrections are on the scenarios' since/until SCEN_1123C lines. New games have them; a game begun
 * without SCEN_1123C keeps the set-up it had.
 * Run: java -cp &lt;classes&gt; ccnue.engine.ScenarioSource1123CTest (ALL OK).
 */
public final class ScenarioSource1123CTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static String text(String code) { for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) return t; throw new IllegalArgumentException(code); }
  static Game game(String code, boolean now) {
    Game g = new Game(Scenario.parse(text(code)), new Random(1));
    Action st = Game.startAction(new TreeSet<>()); if (!now) st.args.remove(Game.SCEN_1123C);
    g.apply(st); return g;
  }
  static String type(Game g, String hex) { Piece u = g.unitAt(Board.parse(hex)); return u == null ? "-" : u.type.code; }
  static boolean leader(Game g, String name, String hex) { for (Piece p : g.pieces) if (p.isLeader() && name.equals(p.name)) return p.hex != null && p.hex.equals(Board.parse(hex)); return false; }

  public static void main(String[] a) {
    for (boolean now : new boolean[] { true, false }) {
      String w = now ? " (new game)" : " (game begun before SCEN_1123C)";
      check(type(game("EPIC03", now), "5,8").equals(now ? "LT" : "LN"), "EPIC03 5,8 French Light Infantry" + w);
      check(type(game("EPIC14", now), "19,11").equals(now ? "GHA" : "GFA"), "EPIC14 19,11 Guard Horse Artillery" + w);
      check(type(game("EPIC16", now), "3,8").equals(now ? "HC" : "LC"), "EPIC16 3,8 French Heavy Cavalry" + w);
      Game g = game("EPIC19", now);
      check(g.unitAt(Board.parse("16,1")).nation == (now ? Types.Nation.PORTUGUESE : Types.Nation.SPANISH), "EPIC19 16,1 Portuguese Foot Artillery" + w);
      check(g.board.hasFieldWorks(Board.parse("11,6")) == now, "EPIC19 Field Works at 11,6" + w);
      check(leader(game("EPIC20", now), now ? "Jürgass" : "Jügass", "12,1"), "EPIC20 Jürgass" + w);
      check(leader(game("EPIC22", now), now ? "Hobe" : "Prussian Leader", "3,3"), "EPIC22 Hobe at 3,3" + w);
      check(type(game("GB04", now), "13,1").equals(now ? "LT" : "LN"), "GB04 13,1 British Light Infantry" + w);
      g = game("GB08", now);
      check(leader(g, now ? "Lagrange" : "Legrange", "5,9") && leader(g, now ? "Olsufiev" : "Olsuvier", "24,3"), "GB08 Lagrange and Olsufiev" + w);
    }
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    if (fails > 0) System.exit(1);
  }
}

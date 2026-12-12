// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccue.engine.Side;
import java.util.*;

/**
 * The scenario source audit of 23 Nov 2026 (docs/scenario-source-audit.md): corrections from GMT's books, the Epic and
 * Grand Battle scans and the commandsandcolors.net battle notes, on the scenarios' since/until SCEN_1123 lines. New games
 * have them; a game begun without SCEN_1123 keeps the set-up and rules it had.
 * Run: java -cp &lt;classes&gt; ccnue.engine.ScenarioSource1123Test (ALL OK).
 */
public final class ScenarioSource1123Test {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static String text(String code) { for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) return t; throw new IllegalArgumentException(code); }
  static Game game(String code, boolean now) {
    Game g = new Game(Scenario.parse(text(code)), new Random(1));
    Action st = Game.startAction(new TreeSet<>()); if (!now) st.args.remove(Game.SCEN_1123);
    g.apply(st); return g;
  }
  static Piece unit(Game g, String hex) { return g.unitAt(Board.parse(hex)); }
  static Piece leader(Game g, String name) { for (Piece p : g.pieces) if (p.isLeader() && name.equals(p.name)) return p; return null; }
  static String type(Game g, String hex) { Piece u = unit(g, hex); return u == null ? "-" : u.type.code; }

  public static void main(String[] a) {
    for (boolean now : new boolean[] { true, false }) {
      String w = now ? " (new game)" : " (game begun before SCEN_1123)";
      Game g = game("M518", now);
      check(unit(g, "8,6").retreat2 == now, "M518 Hanover Line Infantry retreats 2 a flag" + w);
      check((unit(g, "9,6").blocks == 4) == now, "M518 Hanover Light Infantry has 4 blocks" + w);
      boolean obj = false; for (Scenario.Objective o : g.scenario.objectives) if (o.kind.equals("fewerfull")) obj = true;
      check(obj == now, "M518 baseline banner objective" + w);
      check((game("P408", now).scenario.firstRoll != null) == now, "P408 moves first by a dice roll" + w);
      g = game("R205", now);
      check(type(g, "12,8").equals(now ? "LN" : "LT"), "R205 12,8 is " + (now ? "Line" : "Light") + " Infantry" + w);
      check((leader(g, "Lasalle") != null) == now, "R205 Lasalle at 3,9" + w);
      check((leader(game("R204", now), "Osten-Sacken") == null) == now, "R204 no Osten-Sacken" + w);
      check(type(game("R214", now), "9,6").equals(now ? "LN" : "LT"), "R214 9,6" + w);
      check(type(game("S104", now), "5,8").equals(now ? "FA" : "HA"), "S104 5,8" + w);
      check(type(game("EPIC02", now), "19,2").equals(now ? "LN" : "-"), "EPIC02 British Line Infantry at 19,2" + w);
      check(type(game("LC02", now), "8,2").equals(now ? "RB" : "-"), "LC02 Rocket Battery at 8,2" + w);
      check(game("BH05", now).scenario.first == (now ? Side.BOTTOM : Side.TOP), "BH05 the French move first" + w);
      check(game("WO01", now).scenario.first == (now ? Side.BOTTOM : Side.TOP), "WO01 the French move first" + w);
      check(game("BH08", now).scenario.banners == (now ? 5 : 6), "BH08 5 banners" + w);
      g = game("GG03", now); boolean all = true; int n = 0;
      for (Piece p : g.pieces) if (!p.isLeader() && p.nation == Types.Nation.PORTUGUESE && p.type.code.equals("LN")) { n++; all &= p.retreat2 == now; }
      check(n > 0 && all, "GG03 brown Line Infantry retreat 2 a flag" + w);
      g = game("E606", now);
      Piece f = null; for (Piece p : g.pieces) if (!p.isLeader() && p.side == Side.TOP && p.hex != null) { f = p; break; }
      Hex near = Board.parse(f.hex.c + "," + (g.board.rows - 1));
      check(SpecialRules.retreatSide(g, f, near) == (now ? Side.BOTTOM : Side.TOP), "E606 French retreat toward the nearer baseline" + w);
      check(SpecialRules.retreatSide(g, f, Board.parse(f.hex.c + ",2")) == Side.TOP, "E606 French near their own baseline retreat to it" + w);
    }
    // M518: the French banner while fewer than 3 full-strength Allied units are on the British baseline
    Game g = game("M518", true);
    Scenario.Objective ob = null; for (Scenario.Objective o : g.scenario.objectives) if (o.kind.equals("fewerfull")) ob = o;
    int full = 0; for (Hex h : ob.hexes) { Piece u = g.unitAt(h); if (u != null && u.side == Side.TOP && u.blocks >= u.maxBlocks()) full++; }
    check(g.objectiveValue(ob, Side.BOTTOM, null) == (full < 3 ? 1 : 0), "M518 at the start: " + full + " full-strength units on the baseline");
    for (Hex h : ob.hexes) { Piece u = g.unitAt(h); if (u != null && u.side == Side.TOP) u.blocks = u.maxBlocks(); }
    int on = 0; for (Hex h : ob.hexes) if (g.unitAt(h) != null && g.unitAt(h).side == Side.TOP) on++;
    check(on < 3 || g.objectiveValue(ob, Side.BOTTOM, null) == 0, "M518 no banner with 3 full-strength units there");
    int cut = 0; for (Hex h : ob.hexes) { Piece u = g.unitAt(h); if (u != null && u.side == Side.TOP && cut < on - 2) { u.blocks--; cut++; } }
    check(g.objectiveValue(ob, Side.BOTTOM, null) == 1, "M518 a banner when only 2 full-strength units are there");
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    if (fails > 0) System.exit(1);
  }
}

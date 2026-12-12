// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/** Field Works in a Town (Austrian Expansion pp. 7–8): through a field works hexside the town's own reduction applies (FW_TERRAIN, new games). */
public class FwTerrainTest {
  public static void main(String[] a) {
    int fails = 0;
    Scenario s = null; for (String t : Scenario.builtIn()) { Scenario x = Scenario.parse(t); if (x.code.equals("JH01")) s = x; }
    Game g = new Game(s, new Random(1)); g.start(Collections.emptySet());
    Board.Hex town = Board.parse("2,6"), from = Board.step(town, "E");
    Piece inf = null; for (Piece p : g.pieces) if (!p.isLeader() && p.side == Side.BOTTOM && p.arm() == Types.Arm.INFANTRY) { inf = p; break; }
    boolean fw = g.board.fieldWorksBetween(town, from);
    int with = Combat.terrainReduction(g, inf, from, town, true);
    g.options.remove(Combat.FW_TERRAIN);
    int without = Combat.terrainReduction(g, inf, from, town, true);
    if (!fw) { fails++; System.out.println("FAIL JH01 2,6 has field works facing east"); }
    if (with != 2) { fails++; System.out.println("FAIL infantry melee into a fortified town through the works: town's -2, got " + with); }
    if (without != 1) { fails++; System.out.println("FAIL old games keep the field works' -1, got " + without); }
    System.out.println(fails == 0 ? "FwTerrainTest ALL OK" : "FwTerrainTest FAILURES: " + fails);
    if (fails > 0) System.exit(1);
  }
}

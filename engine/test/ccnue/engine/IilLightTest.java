// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Terrain;
import ccnue.engine.Types.Trait;

/**
 * IIL_LIGHT (Mark, 1 Dec 2026): Inspired Infantry Leader is held back only where taking ground ends the unit's battle,
 * the move rule: Light Infantry may move into a forest and battle, so it keeps the card there; no Infantry battles after
 * entering a town or a church. Run: java -cp &lt;classes&gt; ccnue.engine.IilLightTest (ALL OK).
 */
public final class IilLightTest {
  public static void main(String[] a) {
    Piece li = null, line = null;
    for (String t : Scenario.builtIn()) {
      Game g = new Game(Scenario.parse(t)); g.start(new java.util.HashSet<>());
      for (Piece p : g.pieces()) {
        if (p.isLeader() || p.arm() != Types.Arm.INFANTRY) continue;
        if (p.type.is(Trait.LIGHT_INF)) { if (li == null) li = p; } else if (line == null) line = p;
      }
      if (li != null && line != null) break;
    }
    int fails = 0;
    if (li == null || line == null) { System.out.println("FAIL no Light and Line Infantry found"); System.exit(1); }
    Object[][] cases = { {li, Terrain.FOREST, false}, {li, Terrain.TOWN, true}, {li, Terrain.CHURCH, true}, {li, Terrain.HILL, false},
                         {line, Terrain.FOREST, true}, {line, Terrain.TOWN, true}, {line, Terrain.CHURCH, true}, {line, Terrain.CLEAR, false} };
    for (Object[] c : cases) {
      boolean got = Game.entryStopsBattle((Piece) c[0], (Terrain) c[1]);
      String what = ((Piece) c[0]).type + " into " + c[1] + " stops battle: " + got;
      if (got != (Boolean) c[2]) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what);
    }
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }
}

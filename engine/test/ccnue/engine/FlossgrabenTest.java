// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/** BH14 Lützen: the Flossgraben banners (Russians while no French unit is on their side; French with 2 or more there). */
public class FlossgrabenTest {
  public static void main(String[] a) {
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("BH14")) text = t;
    int bad = 0, russianLost = 0, frenchHeld = 0;
    for (long seed = 1; seed <= 40; seed++) {
      Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(new HashSet<>());
      if (seed == 1 && g.banners(Side.TOP) != 2) { bad++; System.out.println("Russians start with " + g.banners(Side.TOP) + " banners, not 2"); }
      Set<Board.Hex> side = new HashSet<>(g.scenario.objectives.get(1).hexes);
      Random r = new Random(seed); boolean lost = false, held = false;
      for (int i = 0; i < 6000 && g.phase() != Game.Phase.OVER; i++) {
        RandomPlayer.step(g, r);
        Map<String, Integer> h = g.heldView();
        int french = 0; for (Piece p : g.pieces) if (!p.isLeader() && !p.gone && p.side == Side.BOTTOM && p.hex != null && side.contains(p.hex)) french++;
        if (!h.containsKey("1:TOP")) lost = true;
        if (h.containsKey("2:BOTTOM")) held = true;
      }
      if (lost) russianLost++; if (held) frenchHeld++;
      Game copy = Game.replay(g.scenario, g.encodedHistory());
      if (!copy.log().equals(g.log())) { bad++; System.out.println("replay differs, seed " + seed); }
    }
    System.out.println("BH14: Russian Flossgraben banner lost in " + russianLost + ", French banner held in " + frenchHeld + " of 40, problems " + bad);
    if (bad > 0 || russianLost == 0 || frenchHeld == 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

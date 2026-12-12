// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccnue.engine.Board.Hex;
import java.util.*;
/** FW_FRONT: the area in front of Field Works, as the 2026 Terrain chart's Field Works Facing diagrams (Mark, 18 Nov 2026).
 *  Run: java -cp <classes> ccnue.engine.FwFrontTest (ALL OK). */
public final class FwFrontTest {
  static int checks, fails;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static Game game(String fw) {
    String sc = "name: F\nboard: 13 9\nside: TOP French FRENCH cards=5\nside: BOTTOM British BRITISH cards=5 first\nbanners: 9\nfieldworks: 7,5 " + fw + "\n";
    Game g = new Game(Scenario.parse(sc), new Random(1)); g.start(new TreeSet<>()); return g;
  }
  static void front(Game g, String hex, boolean want, String what) { check(Combat.fwFront(g, Board.parse("7,5"), Board.parse(hex)) == want, what + " " + hex + " should be " + (want ? "in front" : "behind")); }
  public static void main(String[] a) {
    Game g = game("W SW");   // 2-sided: NW and SE neighbours behind, W and SW in front, straight down (7,7) in front
    check(g.option(Game.FW_FRONT), "new games have FW_FRONT");
    front(g, "6,4", false, "2-sided NW"); front(g, "7,6", false, "2-sided SE"); front(g, "6,5", true, "2-sided W"); front(g, "6,6", true, "2-sided SW");
    front(g, "7,7", true, "2-sided straight down"); front(g, "5,4", true, "2-sided W of NW"); front(g, "8,5", false, "2-sided E");
    g = game("W NW NE");     // 3-sided: E and SW neighbours behind, the whole row above in front
    front(g, "8,5", false, "3-sided E"); front(g, "6,6", false, "3-sided SW"); front(g, "6,5", true, "3-sided W");
    front(g, "12,4", true, "3-sided row above, far right"); front(g, "9,4", true, "3-sided row above, right");
    g = game("NE E SE SW");  // 4-sided: W and NW neighbours behind, straight up in front
    front(g, "6,5", false, "4-sided W"); front(g, "6,4", false, "4-sided NW"); front(g, "7,3", true, "4-sided straight up");
    front(g, "6,3", false, "4-sided up the NW line"); front(g, "5,6", true, "4-sided W of SW"); front(g, "7,4", true, "4-sided NE");
    g = game("W SW"); g.options.remove(Game.FW_FRONT);   // older games: the old test
    check(Combat.fwFront(g, Board.parse("7,5"), Board.parse("6,5")), "older games: W in front");
    System.out.println(checks + " checks, " + fails + " failed");
    System.out.println(fails == 0 ? "FwFrontTest ALL OK" : "FwFrontTest FAILED");
    if (fails > 0) System.exit(1);
  }
}

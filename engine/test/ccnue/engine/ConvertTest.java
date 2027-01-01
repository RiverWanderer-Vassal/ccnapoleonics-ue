// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/** A converted position (Overrides CONVERT, as tools/legacy/v4_to_ue.py writes it): pieces, banners, hands, rack, discards
 *  and the turn are set; the decks are what is left; the game goes on and replays identically. */
public class ConvertTest {
  public static void main(String[] a) {
    int bad = 0;
    Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals("EPIC15")) sc = s; }
    Game g = new Game(sc, new Random(3)); g.start(new TreeSet<>(Arrays.asList("DECK:GMT90", "GRAND_BATTERY", "GARRISON")));
    Piece u = null, v = null; for (Piece p : g.pieces) if (!p.isLeader() && p.side == Side.BOTTOM) { if (u == null) u = p; else if (v == null) v = p; }
    String payload = "U" + u.id + "=10,6,2;G" + v.id + ";B=TOP:1,BOTTOM:3;HBOTTOM=BOMBARD,ATTACK_CENTER;HTOP=SCOUT_LEFT;TBOTTOM=HASTY_SQUARE;TTOP=;R=PROBE_CENTER,ATTACK_RIGHT;D=FORCE_MARCH;E=CAVALRY_LEADER;A=BOTTOM,11";
    g.apply(new Action(Action.Type.OVERRIDE, "BOTTOM", "CONVERT", "test", payload, "test"));
    if (!Board.parse("10,6").equals(u.hex) || u.blocks != 2) { bad++; System.out.println("FAIL: unit placed"); }
    if (!v.gone) { bad++; System.out.println("FAIL: unit gone"); }
    if (g.banners(Side.TOP) != 1 || g.banners(Side.BOTTOM) != 3) { bad++; System.out.println("FAIL: banners"); }
    if (g.hand(Side.BOTTOM).size() != 2 || g.hand(Side.TOP).size() != 1 || g.rack.size() != 2) { bad++; System.out.println("FAIL: hands and rack"); }
    if (g.deckSize() != 90 - 2 - 1 - 2 - 1) { bad++; System.out.println("FAIL: deck " + g.deckSize()); }
    if (!"6".equals(g.turnLabel()) || g.active() != Side.BOTTOM || g.decision().kind != Decision.Kind.PLAY_CARD) { bad++; System.out.println("FAIL: turn " + g.turnLabel() + " " + g.decision()); }
    Random r = new Random(5);
    for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
    if (!Game.replay(sc, g.encodedHistory()).log().equals(g.log())) { bad++; System.out.println("FAIL: replay differs"); }
    System.out.println("Converted position: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

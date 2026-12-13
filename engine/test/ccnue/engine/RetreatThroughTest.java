// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;
import ccnue.engine.Board.*;

/**
 * A unit retreating through an objective hex does not occupy it (Combat.RETREAT_THROUGH; Mark, 12 Dec 2026, Elchingen v
 * Bernabot, game 932ad0: an Austrian Line unit retreated from 9,5 to 9,3 by way of the town at 8,4, and the French
 * "no Austrian unit in a town" banner, gained at the French turn start, was taken away though no Austrian unit stood in
 * the town). A retreat that ends in the objective hex still takes it, and games begun before the option replay as they were.
 * Made-up board (no scenario's text): two town hexes held clear by the bottom side, a top unit two hexes from safety.
 * Run: java -cp <classes> ccnue.engine.RetreatThroughTest (ALL OK).
 */
public final class RetreatThroughTest {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }

  static final Hex START = Board.parse("9,5"), END = Board.parse("9,3");

  /** The scenario: towns at the hexes between START and END, but one; that one holds a top unit, so the way is through a town. */
  static String scenario(Hex town, Hex blocked) {
    return "code: TEST01\ncollection: Test\nofficial: no\nname: Retreat through a town\ndate: 12 December 2026\nboard: 13 9\n"
        + "side: TOP Austrian AUSTRIAN cards=4 commander=A\n"
        + "side: BOTTOM French FRENCH cards=5 first commander=B\n"
        + "banners: 7\n"
        + "objective: BOTTOM temporary clear " + town + " 8,8\n"
        + "terrain: TOWN " + town + " 8,8\n"
        + "unit: TOP AUSTRIAN LN " + START + "\n"
        + "unit: TOP AUSTRIAN LN " + blocked + "\n"
        + "unit: TOP AUSTRIAN LN 2,2\n"
        + "unit: BOTTOM FRENCH LN 9,7\n"
        + "unit: BOTTOM FRENCH LN 3,8\n";
  }

  public static void main(String[] a) {
    // the hexes next to both START and END: one is the town passed, the other blocked by a friendly unit
    Board b = new Game(Scenario.parse(scenario(Board.parse("8,8"), Board.parse("1,1"))), new Random(1)).board;
    List<Hex> mid = new ArrayList<>(); for (Hex n : b.neighbours(START)) if (b.neighbours(END).contains(n)) mid.add(n);
    check(mid.size() == 2, "two hexes between " + START + " and " + END + ": " + mid);
    Hex town = mid.get(0), blocked = mid.get(1);
    String text = scenario(town, blocked);

    // new games: through the town and on, the banner is kept
    Game g = run(text, true, Arrays.asList(town, END));
    check(g.piece(unit(g)).hex.equals(END), "the unit ended at " + END);
    check(g.banners(Side.BOTTOM) == 1 && g.objHeld.containsKey("0:BOTTOM"), "retreat through the town: the bottom side keeps its banner (" + g.objHeld + ")");

    // a retreat that ends in the town still takes the banner away
    g = run(text, true, Arrays.asList(town));
    check(g.banners(Side.BOTTOM) == 0 && !g.objHeld.containsKey("0:BOTTOM"), "retreat ending in the town: the banner is lost (" + g.objHeld + ")");

    // games begun before the option: as before (the banner went as the unit passed)
    g = run(text, false, Arrays.asList(town, END));
    check(g.banners(Side.BOTTOM) == 0, "old game, retreat through the town: replays as it was (banner lost)");

    System.out.println(fails == 0 ? "RetreatThroughTest ALL OK" : "RetreatThroughTest FAILURES: " + fails);
    if (fails > 0) System.exit(1);
  }

  static int unit(Game g) { return moved; }
  static int moved = -1;

  /** The bottom side holds the clear objective; the top unit at START retreats along the route. */
  static Game run(String text, boolean newGame, List<Hex> route) {
    Game g = new Game(Scenario.parse(text), new Random(3));
    g.start();
    if (!newGame) g.options.remove(Combat.RETREAT_THROUGH);
    g.objHeld.clear(); g.objHeld.put("0:BOTTOM", 1);
    Piece u = g.unitAt(START); moved = u.id;
    Combat.RetreatProc r = new Combat.RetreatProc(u.id, 2, false, true, Side.BOTTOM, false);
    r.from = Board.parse("9,6"); r.stage = 1; r.left = route.size();
    r.follow(g, u, route);
    return g;
  }
}

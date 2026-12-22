// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.nio.file.*;
import java.util.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;

/**
 * #157 (Marc, Roliça, game #9f8031 [t9.1.156]): French Assault Right Flank with 4 cards and exactly 4 units on the right,
 * one of them in square with its Leader. SQ_AUTO: the four are ordered for the player and play goes on to movement; when
 * a spare order (a fifth card) would let the square's Leader detach (no enemy cavalry next to it), the orders stay open, pre-ordered. Games without
 * SQ_AUTO replay as they were (the player ordered the four by hand). order-cases/rolica-157.txt is the game's first 157
 * actions, up to the card play.
 */
public class SquareAutoOrderTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static final List<Integer> RIGHT = Arrays.asList(18, 19, 21, 23);   // Foot Artillery (centre/right line), Light Infantry, Line Infantry in square, Light Cavalry
  static final int SQUARE = 21, SQUARE_LEADER = 28;

  static Game upTo(List<String> acts, int n, boolean sqAuto, boolean spareCard) { return upTo(acts, n, sqAuto, spareCard, false); }
  static Game upTo(List<String> acts, int n, boolean sqAuto, boolean spareCard, boolean noCavalry) {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(0));
    for (int i = 0; i < n; i++) {
      String e = acts.get(i);
      if (i == n - 1 && sqAuto) g.applyRecorded(Action.decode("SETTING|ALL|UPGRADE|" + Game.SQ_AUTO));   // the game takes SQ_AUTO from this turn
      if (i == n - 1 && spareCard) g.hands.get(g.active).add(Card.SCOUT_CENTER);   // a fifth card in hand: 5 orders
      if (i == n - 1 && noCavalry) {   // the enemy cavalry next to the square taken off, so its Leader may detach
        Piece sq = g.piece(SQUARE);
        for (Piece q : g.pieces) if (!q.gone && q.hex != null && q.side != sq.side && q.arm() == Arm.CAVALRY && Board.distance(q.hex, sq.hex) == 1) q.gone = true;
      }
      g.applyRecorded(Action.decode(e));
    }
    return g;
  }
  static boolean ordered(Game g, List<Integer> ids) { for (int id : ids) if (!g.piece(id).ordered) return false; return true; }

  public static void main(String[] a) throws Exception {
    List<String> acts = Files.readAllLines(Paths.get(a.length > 0 ? a[0] : "engine/test/ccnue/engine/order-cases/rolica-157.txt"));
    check(acts.size() == 157 && acts.get(156).equals("PLAY_CARD|ASSAULT_RIGHT"), "the game up to the Assault Right Flank play");

    // as played (0.1.488, no SQ_AUTO): the player picks
    Game old = upTo(acts, 157, false, false);
    check(old.piece(SQUARE).inSquare(), "the Line Infantry on the right is in square");
    check(old.command == 4, "Assault with 4 cards: 4 orders, got " + old.command);
    check(old.decision().kind == Kind.ORDER && new HashSet<>(old.decision().pieces).equals(new HashSet<>(RIGHT)), "old games: the four offered to pick: " + old.decision().pieces);
    check(!ordered(old, Collections.singletonList(19)), "old games: nothing ordered for the player");
    for (int id : RIGHT) old.applyRecorded(Action.decode("ORDER|" + id));
    old.applyRecorded(Action.decode("ORDERS_DONE"));
    check(old.decision().kind != Kind.ORDER, "old games: the recorded orders still replay");

    // SQ_AUTO: ordered for the player, straight on to movement
    Game g = upTo(acts, 157, true, false);
    check(g.option(Game.SQ_AUTO), "SQ_AUTO on");
    check(ordered(g, RIGHT), "SQ_AUTO: all four ordered, the square too");
    check(!g.piece(SQUARE_LEADER).ordered, "the square's Leader goes with his unit, not ordered on his own");
    check(g.decision().kind != Kind.ORDER, "SQ_AUTO: no order choice left, got " + g.decision().kind);

    // SQ_AUTO with a spare order but enemy cavalry next to the square (as in Marc's game): its Leader may not detach, so on to movement
    Game s = upTo(acts, 157, true, true);
    check(s.command == 5, "five cards: 5 orders, got " + s.command);
    check(s.adjacentEnemyCavalry(s.piece(SQUARE).hex, s.piece(SQUARE).side), "enemy cavalry next to the square");
    check(ordered(s, RIGHT) && s.decision().kind != Kind.ORDER, "spare order, Leader held by the cavalry: ordered, on to movement, got " + s.decision().kind);

    // SQ_AUTO with a spare order and no enemy cavalry next to the square: its Leader could detach, so the orders stay open
    Game d = upTo(acts, 157, true, true, true);
    check(!d.adjacentEnemyCavalry(d.piece(SQUARE).hex, d.piece(SQUARE).side), "no enemy cavalry next to the square");
    check(ordered(d, RIGHT), "spare order: the four pre-ordered");
    check(d.decision().kind == Kind.ORDER, "spare order: the orders stay open for the player, got " + d.decision().kind);
    check(d.decision().pieces.contains(SQUARE_LEADER), "spare order: the square's Leader may be ordered to detach: " + d.decision().pieces);

    // a new game has SQ_AUTO
    check(EngineTest.startWithout(Scenario.parse(Scenario.ROLICA), 7, Collections.emptySet()).option(Game.SQ_AUTO), "new games take SQ_AUTO");
    System.out.println(checks + " checks, " + fails + " failures");
    System.out.println(fails == 0 ? "ALL OK" : "FAILED");
    if (fails > 0) System.exit(1);
  }
}

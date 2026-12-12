// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/** Leaving square in the movement phase (Mark, 15 Nov 2026): MOVE|id|unsquare, then the unit moves; refused next to enemy
 *  cavalry.  java -cp "/tmp/et:$V/*:out" ccnue.engine.SquareMoveCheck */
public final class SquareMoveCheck {
  public static void main(String[] a) {
    Game g = EngineTest.gmt(1, "DECK:GMT90");
    EngineTest.playCard(g, Card.PROBE_LEFT);
    while (g.decision().kind == Decision.Kind.RESPOND) EngineTest.pass(g);
    Piece u = null; for (int id : g.decision().pieces) if (!g.piece(id).isLeader() && g.leaderAt(g.piece(id).hex) == null) { u = g.piece(id); break; }
    Card c = g.hands.get(u.side).remove(0); g.squareTrack.get(u.side)[0] = c; u.squareSlot = 1;   // in square, its card on the track
    int hand = g.hands.get(u.side).size();
    g.apply(new Action(Action.Type.ORDER, String.valueOf(u.id)));
    System.out.println("ordered in square: " + u.ordered + ", still in square " + u.inSquare());
    g.apply(new Action(Action.Type.ORDERS_DONE));
    while (g.decision().kind == Decision.Kind.RESPOND) EngineTest.pass(g);
    System.out.println("move phase: " + g.decision().kind + ", may leave " + g.mayLeaveSquare(u) + ", offered to move " + g.decision().pieces.contains(u.id));
    g.apply(new Action(Action.Type.MOVE, String.valueOf(u.id), "unsquare"));
    System.out.println("after leaving: in square " + u.inSquare() + ", card back in hand " + (g.hands.get(u.side).size() == hand + 1) + ", may move " + g.decision().pieces.contains(u.id) + ", reachable " + g.reachable(u).size());
    System.out.println("encoded: " + g.encodedHistory().get(g.encodedHistory().size() - 1));
  }
}

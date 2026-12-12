// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;

/** #165: the order count against the Command card. A Leader Bonus Order on a unit with its Leader is not two of the card's
 *  orders: Bayonet Charge still reads "n ordered, 4 - n more allowed", and the bonus shows apart as one. */
public class OrderCountTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) {
    // the window before the orders: games begun before LBO_ORDERING (0.1.159; AnswersTest C1 has the new way)
    Game g = EngineTest.startWithout(Scenario.parse(Scenario.ROLICA), 7, Collections.singleton("DECK:GMT90"), Game.LBO_ORDERING);
    EngineTest.tacHand(g, g.active(), Tactician.LEADER_BONUS_ORDERS);
    EngineTest.playCard(g, Card.BAYONET_CHARGE);
    check(g.decision().kind == Kind.RESPOND, "Leader Bonus Orders offered before ordering");
    Piece wu = g.unitAt(Board.parse("6,1")), wl = g.leaderAt(Board.parse("6,1"));
    check(wu != null && wl != null && wl.side == wu.side, "Wellesley with his unit at 6,1");
    g.apply(new Action(Action.Type.RESPOND, "TAC:LEADER_BONUS_ORDERS:" + wu.id));
    EngineTest.pass(g);
    check(wu.ordered && wu.extraOrder && wl.ordered && wl.extraOrder, "the unit and its Leader ordered besides the card");
    check(g.decision().kind == Kind.ORDER, "then the Command card's orders");
    check(g.cardOrders() == 0, "no card orders yet: " + g.cardOrders());
    check(g.extraOrders() == 1, "one order besides the card (the Leader goes with his unit): " + g.extraOrders());
    check(g.decision().max == 4, "Bayonet Charge: 4 more allowed, got " + g.decision().max);
    int n = 0;
    for (int id : new ArrayList<>(g.decision().pieces)) {
      Piece p = g.piece(id);
      if (n == 3 || p.ordered || p.isLeader() || p.arm() != Arm.INFANTRY) continue;
      g.apply(new Action(Action.Type.ORDER, String.valueOf(id))); n++;
    }
    check(n == 3, "three infantry units ordered by the card");
    check(g.cardOrders() == 3, "3 card orders, got " + g.cardOrders());
    check(g.decision().max == 1, "1 more allowed, got " + g.decision().max);
    check(g.extraOrders() == 1, "still one besides the card: " + g.extraOrders());
    check(g.cardOrders() + g.decision().max == 4, "ordered + allowed = the card's 4");

    // a Leader ordered on his own by Leader Bonus Orders counts as one order besides the card
    Game h = EngineTest.gmt(7, "DECK:GMT90");
    EngineTest.tacHand(h, h.active(), Tactician.LEADER_BONUS_ORDERS);
    EngineTest.playCard(h, Card.BAYONET_CHARGE);
    Piece hl = h.leaderAt(Board.parse("6,1"));
    h.apply(new Action(Action.Type.RESPOND, "TAC:LEADER_BONUS_ORDERS:" + hl.id));
    EngineTest.pass(h);
    check(hl.ordered && !h.unitAt(Board.parse("6,1")).ordered, "the Leader alone ordered");
    check(h.extraOrders() == 1 && h.cardOrders() == 0, "the Leader alone: 1 besides the card, 0 card orders");
    System.out.println(fails == 0 ? "OrderCountTest ALL OK (" + checks + " checks)" : "OrderCountTest FAILURES: " + fails);
    if (fails > 0) System.exit(1);
  }
}

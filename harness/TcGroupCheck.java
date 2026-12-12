// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/** Take Command (Mark, 15 Nov 2026): the group ordered with the Leader when there is no choice (Game.takeCommandGroup),
 *  and an order taken back going to the Leader (TC_1115). Every Leader of the side to play in Rolica, GMT deck.
 *    java -cp "build/mod:/tmp/et:$V/*" ccnue.engine.TcGroupCheck */
public final class TcGroupCheck {
  public static void main(String[] a) {
    int autos = 0, switched = 0, problems = 0;
    for (long seed = 1; seed <= 2; seed++) {
      Game probe = EngineTest.gmt(seed, "DECK:GMT90");
      for (Piece ld : new ArrayList<>(probe.own(probe.active()))) {
        if (!ld.isLeader()) continue;
        Game g = EngineTest.gmt(seed, "DECK:GMT90");
        EngineTest.playCard(g, Card.TAKE_COMMAND_ANY);
        while (g.decision().kind == Decision.Kind.RESPOND) EngineTest.pass(g);
        if (g.decision().kind != Decision.Kind.ORDER || !g.decision().pieces.contains(ld.id)) continue;
        Piece l = g.piece(ld.id);
        g.apply(new Action(Action.Type.ORDER, String.valueOf(l.id)));
        while (g.decision().kind == Decision.Kind.RESPOND) EngineTest.pass(g);
        List<Integer> grp = g.takeCommandGroup();
        List<Integer> cands = new ArrayList<>(); for (int id : g.decision().pieces) if (!g.piece(id).ordered && !g.piece(id).isLeader()) cands.add(id);
        System.out.println(l.name + " at " + l.hex + ": chain candidates " + cands.size() + ", orders left " + g.decision().max + ", group " + grp.size());
        if (grp.isEmpty()) continue;
        autos++;
        for (int id : grp) g.apply(new Action(Action.Type.ORDER, String.valueOf(id)));
        boolean allIn = true; for (int id : grp) allIn &= g.piece(id).ordered;
        if (!allIn) { problems++; System.out.println("  PROBLEM: not all ordered"); }
        Piece u = g.unitAt(l.hex);
        if (u != null && u.side == l.side && u.viaLeadership) {
          Piece out = g.piece(grp.get(grp.size() - 1));
          g.apply(new Action(Action.Type.UNORDER, String.valueOf(out.id)));
          System.out.println("  took back " + out.hex + ": Leader to detach " + l.detachOrdered + ", his unit ordered " + u.ordered + " (own order " + !u.viaLeadership + "), orders left " + g.decision().max);
          if (l.detachOrdered && u.ordered && !u.viaLeadership && g.decision().max == 0) switched++; else problems++;
          g.apply(new Action(Action.Type.ORDERS_DONE));
          while (g.decision() != null && g.decision().kind == Decision.Kind.RESPOND) EngineTest.pass(g);
          System.out.println("  moving: Leader may go alone " + g.leaderMovesAlone(l) + ", his unit to move " + g.decision().pieces.contains(u.id));
        }
      }
    }
    System.out.println("CHECK groups ordered " + autos + ", orders switched to the Leader " + switched + ", problems " + problems);
  }
}

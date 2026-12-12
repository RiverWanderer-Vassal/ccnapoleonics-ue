// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.lang.reflect.Method;
import java.util.*;

/** Mark, 15 Nov 2026: a Leader or unit ordered by Leader Bonus Orders showed the grey "done" outline. Its state as drawn
 *  (BoardCanvas.pieceState), through the orders and the move.  java -cp "build/mod:/tmp/et:$V/*:out" ccnue.engine.LboStateCheck */
public final class LboStateCheck {
  public static void main(String[] a) throws Exception {
    Method ps = Class.forName("ccnue.ui.BoardCanvas").getDeclaredMethod("pieceState", Game.class, Piece.class, Set.class); ps.setAccessible(true);
    for (boolean onLeader : new boolean[] { false, true }) {
      Game g = EngineTest.gmtOld(7, "DECK:GMT90"); EngineTest.tacHand(g, g.active(), Tactician.LEADER_BONUS_ORDERS);
      EngineTest.playCard(g, Card.PROBE_LEFT);
      Piece wu = g.unitAt(Board.parse("6,1")), wl = g.leaderAt(Board.parse("6,1"));
      String opt = "TAC:LEADER_BONUS_ORDERS:" + (onLeader ? wl.id : wu.id);
      if (!g.decision().options.contains(opt)) { System.out.println((onLeader ? "leader" : "unit") + ": not offered " + g.decision().options); continue; }
      g.apply(new Action(Action.Type.RESPOND, opt));
      EngineTest.pass(g);
      System.out.println("LBO on the " + (onLeader ? "leader" : "unit") + ", ordering: unit " + ps.invoke(null, g, wu, null) + ", leader " + ps.invoke(null, g, wl, null) + " (unit ordered " + wu.ordered + ", leader ordered " + wl.ordered + ")");
      g.apply(new Action(Action.Type.ORDERS_DONE));
      while (g.decision() != null && g.decision().kind == Decision.Kind.RESPOND) EngineTest.pass(g);
      System.out.println("   moving: unit " + ps.invoke(null, g, wu, null) + ", leader " + ps.invoke(null, g, wl, null) + " (" + g.decision().kind + ")");
    }
  }
}

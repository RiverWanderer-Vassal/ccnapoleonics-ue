// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/** Take Command (Mark, 15 Nov 2026): one unit ordered, then its Leader clicked: the command goes on from that Leader with
 *  the unit in it, and the rest of his group is ordered when there is no choice.  java -cp "/tmp/et:$V/*:out" ccnue.engine.TcFromUnitCheck */
public final class TcFromUnitCheck {
  public static void main(String[] a) {
    int ok = 0, bad = 0;
    for (String hexL : new String[] { "6,1", "1,2", "11,2" }) for (boolean own : new boolean[] { false, true }) {
      Game g = EngineTest.gmt(1, "DECK:GMT90");
      EngineTest.playCard(g, Card.TAKE_COMMAND_ANY);
      while (g.decision().kind == Decision.Kind.RESPOND) EngineTest.pass(g);
      Piece l = g.leaderAt(Board.parse(hexL)); if (l == null) continue;
      Piece u = null;
      if (own) u = g.unitAt(l.hex);
      else for (Piece x : g.pieces()) if (!x.isLeader() && !x.gone && x.hex != null && x.side == l.side && Board.distance(x.hex, l.hex) == 1) { u = x; break; }
      if (u == null) continue;
      g.apply(new Action(Action.Type.ORDER, String.valueOf(u.id)));
      boolean offered = g.decision().pieces.contains(l.id);
      if (!offered) { System.out.println(l.name + " (" + (own ? "his own unit" : "unit next to him") + " ordered first): Leader not offered"); bad++; continue; }
      g.apply(new Action(Action.Type.ORDER, String.valueOf(l.id)));
      while (g.decision().kind == Decision.Kind.RESPOND) EngineTest.pass(g);
      List<Integer> grp = g.takeCommandGroup();
      for (int id : grp) g.apply(new Action(Action.Type.ORDER, String.valueOf(id)));
      List<String> ord = new ArrayList<>(); for (Piece x : g.pieces()) if (x.ordered && x.side == l.side && !x.isLeader()) ord.add(x.hex.toString() + (x.viaLeadership ? "(with him)" : ""));
      boolean good = u.ordered && l.ordered && g.tcLeader != null && g.tcLeader == l.id;
      System.out.println(l.name + " (" + (own ? "his own unit" : "unit " + u.hex) + " ordered first): command from him " + good + ", group added " + grp.size() + ", ordered " + ord + ", orders left " + g.decision().max);
      if (good) ok++; else bad++;
    }
    System.out.println("CHECK took over " + ok + ", problems " + bad);
  }
}

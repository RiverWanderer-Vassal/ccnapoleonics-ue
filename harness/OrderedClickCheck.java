// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import java.awt.event.MouseEvent;
import java.util.*;
import javax.swing.*;
import ccnue.engine.Action;

/**
 * A click on an ordered unit while orders are left (Mark, 2 Jan 2027, all games; core OrderedClick v0.250.0; Ancients'
 * Akragas game bf98a6 took the order back silently): it ends the ordering and picks the unit up, the order kept; Back gives
 * the orders back; a double-click's second click does nothing more; the right-click order take-back still works.
 * Games played at random to an ordering with orders left, in several scenarios.
 *   java -Djava.awt.headless=true -cp "build/mod:out:$V/*" ccnue.ui.OrderedClickCheck   (prints ALL OK)
 */
public final class OrderedClickCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static MouseEvent click(JComponent on, int count, long when) { return new MouseEvent(on, MouseEvent.MOUSE_CLICKED, when, 0, 10, 10, count, false); }

  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(checks + " checks, " + fails + " failed");
    System.out.println(fails == 0 ? "ALL OK" : "FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }

  /** A game at an ordering with two or more orders allowed, one unit ordered that could move, more still orderable. */
  static Game find(Scenario sc, long seed) {
    Game g = new Game(sc, new Random(seed)); g.start(); Random r = new Random(seed);
    for (int i = 0; i < 400 && g.phase() != Game.Phase.OVER; i++) {
      Decision d = g.decision();
      if (d != null && d.kind == Kind.ORDER && d.max >= 2 && g.cardOrders() == 0) {
        for (int id : d.pieces) {
          Piece p = g.piece(id); if (p.isLeader()) continue;
          Game t = g.quickCopy();
          try { t.apply(new Action(Action.Type.ORDER, String.valueOf(id))); } catch (RuntimeException ex) { continue; }
          boolean more = false; Decision td = t.decision();
          if (td == null || td.kind != Kind.ORDER) continue;
          for (int q : td.pieces) if (!t.piece(q).ordered && !t.piece(q).isLeader()) more = true;
          if (!more) continue;
          Game t2 = t.quickCopy(); t2.apply(new Action(Action.Type.ORDERS_DONE));
          if (t2.decision() == null || t2.decision().kind != Kind.MOVE || !t2.decision().pieces.contains(id) || t2.lastStepRevealed()) continue;
          g.apply(new Action(Action.Type.ORDER, String.valueOf(id)));
          return g;
        }
      }
      try { RandomPlayer.step(g, r); } catch (RuntimeException ex) { return null; }
    }
    return null;
  }

  static void run() throws Exception {
    int games = 0;
    for (String code : new String[] { "B001", "B002", "B003", "B005", "B008" }) for (long seed = 1; seed <= 4 && games < 8; seed++) {
      Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) sc = Scenario.parse(t);
      if (sc == null) continue;
      Game g = find(sc, seed); if (g == null) continue;
      games++;
      Piece u = null; for (Piece p : g.pieces()) if (p.ordered && !p.isLeader() && p.side == g.decision().side) u = p;
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
      s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh();
      BoardCanvas b = s.panel.board;
      String tag = code + "/" + seed + " " + u.type.code + ": ";
      int before = s.game().historySize();
      b.click(u.hex, click(b, 1, 1000));
      Game ng = s.game(); Decision nd = ng.decision();
      check(ng.piece(u.id).ordered, tag + "keeps its order (no take-back from a click)");
      check(nd != null && nd.kind == Kind.MOVE, tag + "ordering ended: the movement phase (" + (nd == null ? null : nd.kind) + ")");
      check(b.selected != null && b.selected == u.id, tag + "the unit is picked up to move");
      check(ng.historySize() == before + 1 && ng.encodedHistory().get(before).startsWith("ORDERS_DONE"), tag + "one action sent: Done ordering");
      // a double-click's second click: nothing more (movement not ended)
      b.click(u.hex, click(b, 2, 1200));
      check(s.game().decision() != null && s.game().decision().kind == Kind.MOVE && s.game().historySize() == before + 1, tag + "a double-click's second click does nothing more");
      // Back gives the orders back
      s.requestUndo();
      Game bg = s.game(); Decision bd = bg.decision();
      check(bd != null && bd.kind == Kind.ORDER && bg.piece(u.id).ordered && bg.historySize() == before, tag + "Back: ordering again, the unit still ordered, orders left");
      // the right-click menu offers "Take back this order", and it works
      List<Piece> tb = b.orderTakeBacks(bg, bg.piece(u.id).hex);
      check(tb.size() == 1 && tb.get(0).id == u.id, tag + "the right-click menu offers Take back this order");
      b.act(new Action(Action.Type.UNORDER, String.valueOf(u.id)));
      check(!s.game().piece(u.id).ordered && s.game().decision().kind == Kind.ORDER, tag + "taken back from the menu: ordering goes on");
    }
    check(games >= 4, "games reached an ordering with orders left (" + games + ")");
  }
}

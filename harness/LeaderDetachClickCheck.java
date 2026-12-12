// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import java.awt.event.MouseEvent;
import java.lang.reflect.Method;
import java.util.*;
import javax.swing.*;

/** A Leader ordered to detach, moved (tentatively), then a click on another ordered unit, his old unit at his starting hex
 *  included: that unit is picked and the Leader's move made (Mark, 5 Dec 2026, Halle 1741a5 [t7.3.252]: "Next click picks
 *  the unit").  java -Djava.awt.headless=true -cp "build/mod:out:$V/*" ccnue.ui.LeaderDetachClickCheck */
public final class LeaderDetachClickCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  public static void main(String[] a) throws Exception {
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    Class<?> et = Class.forName("ccnue.engine.EngineTest");
    Method gmt = et.getDeclaredMethod("gmt", long.class, String.class); gmt.setAccessible(true);
    Method play = et.getDeclaredMethod("playCard", Game.class, Card.class); play.setAccessible(true);
    Game g = (Game) gmt.invoke(null, 1L, "DECK:GMT90"); play.invoke(null, g, Card.TAKE_COMMAND_ANY);
    Piece w = g.leaderAt(Board.parse("6,1"));
    java.lang.reflect.Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1];
    SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); try { java.lang.reflect.Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(s, p[0]); } catch (Exception e) { } });
    SwingUtilities.invokeAndWait(() -> { s.act(new Action(Action.Type.ORDER, String.valueOf(w.id))); p[0].refresh(); });
    Thread.sleep(500); SwingUtilities.invokeAndWait(() -> p[0].refresh()); Thread.sleep(300);
    Board.Hex start = w.hex; Piece home = g.unitAt(start);
    for (Piece x : g.pieces()) if (!home.ordered && x.ordered && !x.isLeader() && x != home && x.side == w.side) {
      final Piece off = x; SwingUtilities.invokeAndWait(() -> { s.act(new Action(Action.Type.UNORDER, String.valueOf(off.id))); s.act(new Action(Action.Type.ORDER, String.valueOf(home.id))); });
    }
    check(home.ordered && w.ordered, "fixture: " + w.name + " and his unit both ordered");
    SwingUtilities.invokeAndWait(() -> { s.act(new Action(Action.Type.ORDERS_DONE)); p[0].refresh(); });
    Decision d = g.decision();
    check(d != null && d.kind == Decision.Kind.MOVE && d.pieces.contains(w.id) && d.pieces.contains(home.id),
        "fixture: movement, " + w.name + " and his unit at " + start + " both to move (" + (d == null ? null : d.kind) + ")");
    g.piece(home.id).viaLeadership = false;   // ordered in its own right (as with a section card), not only while he stays
    BoardCanvas b = p[0].board;
    Board.Hex to = null; for (Board.Hex h : g.reachable(w).keySet()) if (!h.equals(start) && g.unitAt(h) == null && g.leaderAt(h) == null) { to = h; break; }
    check(to != null, "fixture: an empty hex " + w.name + " can reach (" + to + ")");
    MouseEvent click = new MouseEvent(b, MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false);
    final Board.Hex dest = to;
    SwingUtilities.invokeAndWait(() -> { b.selected = w.id; b.click(dest, click); });
    check(dest.equals(b.pendingHex) && Integer.valueOf(w.id).equals(b.pendingId), "the Leader moved (tentative) to " + dest);
    SwingUtilities.invokeAndWait(() -> b.click(start, click));
    check(Integer.valueOf(home.id).equals(b.selected), "a click on his old unit at his starting hex picks that unit (selected " + b.selected + ", unit " + home.id + ")");
    check(dest.equals(w.hex) && w.moved > 0, "  and the Leader's move is made, not taken back (" + w.name + " at " + w.hex + ")");
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
}


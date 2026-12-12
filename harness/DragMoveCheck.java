// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import java.awt.Point;
import java.awt.event.*;
import java.util.*;

/** CCN 5.2's v4 mode (Mark, 20 Nov 2026): with "Drag and drop pieces" on, an ordered unit dragged to a hex it may reach
 *  is moved there (as the two clicks would), and one dropped where the rules do not allow stays put; with the option off,
 *  a drag moves nothing. Core Game openings, the first card that orders a unit that can move.
 *    xvfb-run -a java -cp "build/mod:$V/*:out" ccnue.ui.DragMoveCheck */
public final class DragMoveCheck {
  public static void main(String[] a) throws Exception {
    java.lang.reflect.Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    int checked = 0, fails = 0;
    for (String text : Scenario.builtIn()) {
      if (checked >= 12) break;
      Game g0; try { g0 = new Game(Scenario.parse(text), new Random(3)); g0.start(Collections.emptySet()); } catch (RuntimeException e) { continue; }
      Decision d0 = g0.decision(); if (d0 == null || d0.kind != Kind.PLAY_CARD) continue;
      for (Card cd : new ArrayList<>(d0.cards)) {
        Game g = Game.replay(g0.scenario, g0.encodedHistory(), new Random(3));
        try { g.apply(new Action(Action.Type.PLAY_CARD, cd.name())); } catch (RuntimeException e) { continue; }
        Decision d = g.decision(); if (d == null || d.kind != Kind.ORDER) continue;
        Piece u = null;
        for (int id : d.pieces) { Piece x = g.piece(id); if (!x.isLeader() && g.leaderAt(x.hex) == null) { u = x; break; } }
        if (u == null) continue;
        try { g.apply(new Action(Action.Type.ORDER, String.valueOf(u.id))); if (g.decision().kind == Kind.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE)); } catch (RuntimeException e) { continue; }
        d = g.decision(); if (d == null || d.kind != Kind.MOVE || !d.pieces.contains(u.id)) continue;
        Map<Board.Hex, ?> reach = g.reachable(u);
        Board.Hex to = null, bad = null;
        for (Board.Hex h : reach.keySet()) if (!h.equals(u.hex) && g.unitAt(h) == null) { to = h; break; }
        for (Board.Hex h : g.board.allHexes()) if (!reach.containsKey(h) && g.unitAt(h) == null && g.leaderAt(h) == null && Board.distance(h, u.hex) == 4) { bad = h; break; }
        if (to == null || bad == null) continue;
        java.lang.reflect.Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
        Standalone s = k.newInstance(g); GamePanel p = new GamePanel(s);
        java.lang.reflect.Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(s, p);
        BoardCanvas bc = p.board(); bc.setSize(1100, 760); bc.layoutView();
        // off: a drag does nothing to the unit
        ViewOptions.setQuiet(ViewOptions.Opt.DRAG_MOVE, false);
        drag(bc, u.hex, to);
        boolean offOk = bc.pendingHex == null && g.piece(u.id).hex.equals(u.hex);
        // on: dropped where the rules forbid, it stays
        ViewOptions.setQuiet(ViewOptions.Opt.DRAG_MOVE, true);
        bc.selected = null; bc.pendingHex = null; bc.pendingId = null;
        drag(bc, u.hex, bad);
        boolean badOk = bc.pendingHex == null && g.piece(u.id).hex.equals(u.hex);
        // on: dropped on a hex it may reach, it goes there (tentatively, as a click does, or at once)
        drag(bc, u.hex, to);
        Board.Hex now = bc.pendingHex != null && Integer.valueOf(u.id).equals(bc.pendingId) ? bc.pendingHex : g.piece(u.id).hex;
        boolean goOk = to.equals(now);
        boolean ok = offOk && badOk && goOk; if (!ok) fails++; checked++;
        System.out.println((ok ? "ok   " : "FAIL ") + g.scenario.code + " " + cd.name() + ": " + I18n.piece(g, u) + " " + u.hex + " -> " + to + " (off " + offOk + ", forbidden " + bad + " " + badOk + ", allowed " + goOk + ")");
        break;
      }
    }
    System.out.println("CHECK drag and drop within the rules: " + checked + " scenarios, " + fails + " failed");
    System.exit(0);
  }
  static Point screen(BoardCanvas b, Board.Hex h) { java.awt.geom.Point2D p = b.centre(h); return new Point((int) (b.ox + p.getX() * b.scale), (int) (b.oy + p.getY() * b.scale)); }
  static void drag(BoardCanvas b, Board.Hex from, Board.Hex to) {
    Point p = screen(b, from), q = screen(b, to);
    long t = System.currentTimeMillis();
    b.dispatchEvent(new MouseEvent(b, MouseEvent.MOUSE_PRESSED, t, InputEvent.BUTTON1_DOWN_MASK, p.x, p.y, 1, false, MouseEvent.BUTTON1));
    b.dispatchEvent(new MouseEvent(b, MouseEvent.MOUSE_DRAGGED, t + 20, InputEvent.BUTTON1_DOWN_MASK, (p.x + q.x) / 2, (p.y + q.y) / 2, 0, false, MouseEvent.NOBUTTON));
    b.dispatchEvent(new MouseEvent(b, MouseEvent.MOUSE_DRAGGED, t + 40, InputEvent.BUTTON1_DOWN_MASK, q.x, q.y, 0, false, MouseEvent.NOBUTTON));
    b.dispatchEvent(new MouseEvent(b, MouseEvent.MOUSE_RELEASED, t + 60, 0, q.x, q.y, 1, false, MouseEvent.BUTTON1));
  }
}

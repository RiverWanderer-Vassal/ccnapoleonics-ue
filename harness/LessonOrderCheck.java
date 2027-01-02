// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.lessons.Lesson;
import java.util.*;
import javax.swing.*;
import ccnue.engine.Action;

/**
 * "Cards and orders" (module-05; Mark, 19 Dec 2026: the script read as free-form but the step took one action only),
 * played on screen with clicks: any lit unit is ordered, the right-click menu takes the order back, an order is moved onto
 * another unit and taken back with Undo, and the click-through ends the ordering.
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*:out" ccnue.ui.LessonOrderCheck
 */
public final class LessonOrderCheck {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static LessonWindow w;
  static void ui(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); Thread.sleep(700); SwingUtilities.invokeAndWait(() -> { }); }
  static void click(int hx, int hy) throws Exception {
    Thread.sleep(BoardCanvas.DOUBLE_CLICK_MS + 200);   // never the second click of a double-click
    ui(() -> {
      BoardCanvas b = w.panel.board; java.awt.geom.Point2D c = b.centre(Board.hex(hx, hy));
      int x = (int) (c.getX() * b.scale + b.ox), y = (int) (c.getY() * b.scale + b.oy); long t = System.currentTimeMillis();
      for (java.awt.event.MouseListener ml : b.getMouseListeners()) ml.mousePressed(new java.awt.event.MouseEvent(b, java.awt.event.MouseEvent.MOUSE_PRESSED, t, java.awt.event.InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, java.awt.event.MouseEvent.BUTTON1));
      for (java.awt.event.MouseListener ml : b.getMouseListeners()) ml.mouseReleased(new java.awt.event.MouseEvent(b, java.awt.event.MouseEvent.MOUSE_RELEASED, t + 20, 0, x, y, 1, false, java.awt.event.MouseEvent.BUTTON1));
    });
  }
  static Board.Hex at(String start) { return w.lg.startPiece(start).hex; }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Lesson l = null; for (Lesson x : LessonGame.library()) if (x.id.equals("module-05")) l = x;
    final Lesson lesson = l;
    SwingUtilities.invokeAndWait(() -> { w = new LessonWindow(null, lesson, null); w.win.setSize(1440, 875); w.win.setVisible(true); });
    Thread.sleep(1500);
    LessonGame lg = w.lg;
    // "Make yourself at home" (Mark, 22 Dec 2026): the lesson now opens with five steps on the map buttons, section lines,
    // hover, the card column and Feedback before the card is played; walk them (the map step waits for the fit button)
    ui(() -> { lg.signal("map.fit"); w.refresh(); });
    for (int i = 0; i < 10 && lg.canNext() && lg.current() != null && (lg.current().todo.isEmpty() || !lg.current().waits.isEmpty()); i++)
      ui(() -> { lg.next(); w.refresh(); });
    ui(() -> w.act(new ccnue.engine.Action(ccnue.engine.Action.Type.PLAY_CARD, "ATTACK_CENTER")));
    check(lg.canNext(), "step 1: Attack Center played");
    ui(() -> { lg.next(); w.refresh(); });
    click(8, 8);
    check(lg.holds("orders 1") && lg.canNext(), "step 2: a click orders any lit unit (the Light Infantry, not in the old script)");
    ui(() -> { lg.next(); w.refresh(); });
    ui(() -> { java.util.List<Piece> tb = w.panel.board.orderTakeBacks(lg.game, Board.hex(8, 8)); if (!tb.isEmpty()) w.panel.board.act(new Action(Action.Type.UNORDER, String.valueOf(tb.get(0).id))); });
    check(!lg.holds("orders 1") && lg.canNext(), "step 3: right-click Take back this order takes the order back (Mark, 2 Jan 2027: a plain click picks it up)");
    ui(() -> { lg.next(); w.refresh(); });
    click(5, 8); click(8, 8); click(7, 9);
    check(lg.holds("orders 3") && lg.canNext() && lg.game.decision().kind == Decision.Kind.ORDER, "step 4: any 3 units ordered");
    ui(() -> { lg.next(); w.refresh(); });
    click(9, 8); click(7, 9);
    check(lg.holds("orders 3") && lg.startPiece("@9,8").ordered && !lg.startPiece("@7,9").ordered && lg.canNext() && lg.game.decision().kind == Decision.Kind.ORDER, "step 5: a unit without an order, then an ordered one: the order moves");
    ui(() -> w.panel.undoPressed()); ui(() -> w.panel.undoPressed());
    check(!lg.startPiece("@9,8").ordered && lg.startPiece("@7,9").ordered && lg.holds("orders 3") && !lg.canUndo(), "step 5: the Undo arrow, twice, puts the order back, and goes no further than this step");
    System.out.println("     orders now: " + ordered(lg));
    ui(() -> { if (!lg.canNext()) System.out.println("     (not done after undo)"); });
    while (!lg.holds("orders 3")) { boolean any = false; for (String u : new String[] { "@5,8", "@8,8", "@7,9", "@9,8", "@6,8" }) if (!lg.startPiece(u).ordered && !lg.holds("orders 3")) { String[] xy = u.substring(1).split(","); click(Integer.parseInt(xy[0]), Integer.parseInt(xy[1])); any = true; } if (!any) break; }
    ui(() -> { lg.next(); w.refresh(); });
    for (String u : new String[] { "@5,8", "@8,8", "@7,9", "@9,8" }) if (lg.startPiece(u).ordered) { String[] xy = u.substring(1).split(","); click(Integer.parseInt(xy[0]), Integer.parseInt(xy[1])); break; }
    check(lg.game.decision().kind == Decision.Kind.MOVE && lg.canNext(), "step 6: a click on an ordered unit ends the ordering (click-through)");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }
  static String ordered(LessonGame lg) { StringBuilder b = new StringBuilder(); for (Piece p : lg.game.pieces()) if (p.ordered) b.append(p.hex).append(' '); return b.toString(); }
  static List<java.awt.Component> all(java.awt.Container c) { List<java.awt.Component> l = new ArrayList<>(); for (java.awt.Component x : c.getComponents()) { l.add(x); if (x instanceof java.awt.Container) l.addAll(all((java.awt.Container) x)); } return l; }
}

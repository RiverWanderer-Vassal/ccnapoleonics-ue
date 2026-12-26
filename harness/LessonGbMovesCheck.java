// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.lessons.Lesson;
import javax.swing.*;
import ccnue.engine.Action;

/**
 * vassal-module-issues #199 (0.1.519, Marc, "The Commander in Chief"): three Probes, two units ordered in each section,
 * then units moved one after another by clicks on the battlefield, without and with Next (-Dgb.next=true). Each move
 * must stay; before PR 257 the first jumped back as the next unit was picked up.
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*:out" ccnue.ui.LessonGbMovesCheck
 */
public final class LessonGbMovesCheck {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static LessonWindow w;
  static void ui(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); Thread.sleep(500); SwingUtilities.invokeAndWait(() -> { }); }
  static void click(Board.Hex h) throws Exception {
    Thread.sleep(BoardCanvas.DOUBLE_CLICK_MS + 200);
    ui(() -> {
      BoardCanvas b = w.panel.board; java.awt.geom.Point2D c = b.centre(h);
      int x = (int) (c.getX() * b.scale + b.ox), y = (int) (c.getY() * b.scale + b.oy); long t = System.currentTimeMillis();
      for (java.awt.event.MouseListener ml : b.getMouseListeners()) ml.mousePressed(new java.awt.event.MouseEvent(b, java.awt.event.MouseEvent.MOUSE_PRESSED, t, java.awt.event.InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, java.awt.event.MouseEvent.BUTTON1));
      for (java.awt.event.MouseListener ml : b.getMouseListeners()) ml.mouseReleased(new java.awt.event.MouseEvent(b, java.awt.event.MouseEvent.MOUSE_RELEASED, t + 20, 0, x, y, 1, false, java.awt.event.MouseEvent.BUTTON1));
    });
  }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    boolean pressNext = Boolean.getBoolean("gb.next");
    Lesson l = null; for (Lesson x : LessonGame.library()) if (x.id.equals("gb-01")) l = x;
    final Lesson lesson = l;
    SwingUtilities.invokeAndWait(() -> { w = new LessonWindow(null, lesson, null); w.win.setSize(1440, 875); w.win.setVisible(true); });
    Thread.sleep(1500);
    LessonGame lg = w.lg;
    // steps 1-5 as written, then the orders: two units in each section, Done ordering after each card
    ui(() -> {
      while (lg.step < 5) {
        if (lg.canNext()) { lg.next(); continue; }
        Lesson.Line ln = lg.current().lines.get(lg.line); Action pick = null;
        for (Action c : lg.candidates()) { for (String p : ln.alternatives) if (Lesson.matches(c.core(), lg.resolve(p))) { pick = c; break; } if (pick != null) break; }
        w.act(pick);
      }
      for (int k = 0; k < 3; k++) {
        int n = 0;
        for (Action c : lg.candidates()) if (c.type == Action.Type.ORDER && n < 2) { w.act(c); n++; }
        for (Action c : lg.candidates()) if (c.type == Action.Type.ORDERS_DONE) { w.act(c); break; }
      }
      if (pressNext && lg.canNext()) lg.next();
      w.refresh();
    });
    check(lg.game.decision().kind == Decision.Kind.MOVE, "orders given, movement asked (step " + (lg.step + 1) + ", tentative " + w.tentativeMoves() + ")");
    java.util.List<Integer> ids = new java.util.ArrayList<>(lg.game.decision().pieces);
    java.util.Map<Integer, Board.Hex> to = new java.util.LinkedHashMap<>();
    for (int id : ids) {
      Action mv = null; for (Action c : lg.candidates()) if (c.type == Action.Type.MOVE && c.core().startsWith("MOVE|" + id + "|")) { mv = c; break; }
      if (mv == null) continue;
      Board.Hex from = lg.game.piece(id).hex, dest = Board.hex(Integer.parseInt(mv.core().split("\\|")[2].split(",")[0]), Integer.parseInt(mv.core().split("\\|")[2].split(",")[1]));
      click(from); click(dest); to.put(id, dest);
    }
    ui(() -> w.panel.finishKey());
    for (java.util.Map.Entry<Integer, Board.Hex> e : to.entrySet()) check(e.getValue().equals(lg.game.piece(e.getKey()).hex), "unit " + e.getKey() + " stays where it was moved (" + lg.game.piece(e.getKey()).hex + ", wanted " + e.getValue() + ")");
    check(lg.step == 6 && lg.canNext(), "step 7 done (step " + (lg.step + 1) + ", next " + lg.canNext() + ")");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    Runtime.getRuntime().halt(0);
  }
}

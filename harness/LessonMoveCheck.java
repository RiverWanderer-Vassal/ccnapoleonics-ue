// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.lessons.Lesson;
import java.util.*;
import javax.swing.*;

/**
 * "Moving your units" (module-05b; Mark, 19 Dec 2026: "focus on getting the user up to speed on the movement
 * controls"), played on screen with clicks: a move stays picked up and can be changed, the next unit's pick-up makes
 * it, Back and the Undo arrow take back one action, Finish movement is refused until all three have moved, and the
 * Try it yourself keeps its count of tries when a move is taken back.
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*:out" ccnue.ui.LessonMoveCheck
 */
public final class LessonMoveCheck {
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
    Lesson l = null; for (Lesson x : LessonGame.library()) if (x.id.equals("module-05b")) l = x;
    final Lesson lesson = l;
    SwingUtilities.invokeAndWait(() -> { w = new LessonWindow(null, lesson, null); w.win.setSize(1440, 875); w.win.setVisible(true); });
    Thread.sleep(1500);
    LessonGame lg = w.lg; BoardCanvas b = w.panel.board;
    ui(() -> { lg.next(); w.refresh(); });                                   // step 2: pick up, place
    check(w.tentativeMoves(), "a practice step moves as a game does (tentative)");
    click(5, 8); click(5, 7);
    check(b.hasTentative() && at("@5,8").equals(Board.hex(5, 8)), "the unit is shown on its new hex, its move not yet made");
    check(lg.canNext(), "step 2 done by placing the unit");
    ui(() -> { lg.next(); w.refresh(); });                                   // step 3: change the move
    check(b.hasTentative(), "the unit is still picked up in the next step");
    click(6, 7);
    check(b.hasTentative() && Board.hex(6, 7).equals(b.pendingHex) && lg.canNext(), "step 3 done by clicking another lit hex");
    ui(() -> { lg.next(); w.refresh(); });                                   // step 4: the next unit makes the move
    click(9, 8);
    check(at("@5,8").equals(Board.hex(6, 7)), "picking up the cavalry makes the infantry's move");
    click(9, 7);
    check(b.hasTentative() && lg.canNext(), "step 4 done with the cavalry placed");
    ui(() -> { lg.next(); w.refresh(); });                                   // step 5: Back
    ui(() -> { for (java.awt.Component c : all(w.panel)) if (c instanceof JButton && I18n.t("ui.panel.backPhase").equals(((JButton) c).getText()) && c.isShowing()) { ((JButton) c).doClick(); return; } System.out.println("FAIL no Back button showing"); fails++; });
    check(!b.hasTentative() && at("@9,8").equals(Board.hex(9, 8)) && lg.canNext(), "Back takes back the cavalry's waiting move, and only that");
    check(at("@5,8").equals(Board.hex(6, 7)), "the infantry's move stays");
    ui(() -> { lg.next(); w.refresh(); });                                   // step 6: all three, then Finish movement
    check(Integer.valueOf(lg.startPiece("@9,8").id).equals(b.selected), "after Back the cavalry is still picked up");
    click(9, 7); click(6, 8); click(7, 7);
    check(at("@9,8").equals(Board.hex(9, 7)), "the cavalry's move is made by picking up the next unit");
    ui(() -> w.panel.undoPressed());
    check(!b.hasTentative() && at("@6,8").equals(Board.hex(6, 8)) && at("@9,8").equals(Board.hex(9, 7)), "the Undo arrow drops the waiting move first");
    ui(() -> w.panel.undoPressed());
    check(at("@9,8").equals(Board.hex(9, 8)) && at("@5,8").equals(Board.hex(6, 7)), "then one move made in this step, never the step before's");
    ui(() -> w.panel.undoPressed());
    check(at("@5,8").equals(Board.hex(6, 7)) && !lg.canUndo(), "nothing more to take back in this step");
    ui(() -> w.act(new ccnue.engine.Action(ccnue.engine.Action.Type.MOVES_DONE)));
    check(lg.game.decision().kind == Decision.Kind.MOVE && !lg.canNext(), "Finish movement is refused until all three have moved");
    ui(() -> { b.selected = null; });
    click(9, 8); click(10, 7); click(6, 8); click(7, 7);
    ui(() -> w.panel.finishKey());                                           // the Finish movement button
    check(lg.canNext() && !at("@6,8").equals(Board.hex(6, 8)), "Finish movement makes the last move and finishes movement: step 6 done");
    ui(() -> { lg.next(); w.refresh(); });                                   // the try
    check(lg.inTry() && lg.trying && lg.tries == 1 && w.tentativeMoves(), "the try begins");
    click(5, 8); click(5, 7); click(9, 8); click(9, 7); click(6, 8);
    ui(() -> w.panel.undoPressed());
    System.out.println("     try: tries " + lg.tries + " trying " + lg.trying + " cav " + at("@9,8") + " ln " + at("@5,8") + " pending " + b.pendingHex + " canUndo " + lg.canUndo());
    check(lg.tries == 1 && lg.trying && at("@9,8").equals(Board.hex(9, 8)), "a move taken back in the try: the same try, no star lost");
    ui(() -> { b.selected = null; });
    click(9, 8); click(10, 8); click(6, 8); click(7, 7);
    ui(() -> w.panel.finishKey());
    check(w.outcome == 1, "the try is met by moving all three and finishing");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }
  static List<java.awt.Component> all(java.awt.Container c) { List<java.awt.Component> l = new ArrayList<>(); for (java.awt.Component x : c.getComponents()) { l.add(x); if (x instanceof java.awt.Container) l.addAll(all((java.awt.Container) x)); } return l; }
}

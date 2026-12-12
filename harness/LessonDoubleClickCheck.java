// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.lessons.Lesson;
import ccnue.engine.Action;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Point2D;
import javax.swing.*;

/**
 * Lesson 3, step 7 (Mark, 20 Nov 2026: "press done or double click on an ordered piece"): a double-click on an ordered
 * unit must end the orders, as Done ordering does, with no refusal on the way.
 * Also the Movement lesson (base-04 4 7,9 MOVE): Finish movement or a double-click on the unit making the first combat.
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*:out" ccnue.ui.LessonDoubleClickCheck
 */
public final class LessonDoubleClickCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Lesson l = null; for (Lesson x : LessonGame.library()) if (x.id.equals(a.length > 0 ? a[0] : "base-03")) l = x;
    final Lesson lesson = l; final LessonWindow[] w = new LessonWindow[1];
    SwingUtilities.invokeAndWait(() -> { w[0] = new LessonWindow(null, lesson, null); w[0].win.setSize(1440, 875); w[0].win.setVisible(true); });
    Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> {
      LessonWindow lw = w[0];
      int upto = a.length > 1 ? Integer.parseInt(a[1]) : 6;
      for (int si = 0; si < upto; si++) {
        int guard = 0;
        while (!lw.lg.canNext() && guard++ < 50) {
          Lesson.Line ln = lw.lg.current().lines.get(lw.lg.line); Action pick = null;
          for (Action c : lw.lg.candidates()) { for (String p : ln.alternatives) if (Lesson.matches(c.core(), lw.lg.resolve(p))) pick = c; if (pick != null) break; }
          lw.act(pick);
        }
        lw.lg.next(); lw.refresh();
      }
    });
    Thread.sleep(800);
    final String[] flash = new String[1];
    SwingUtilities.invokeAndWait(() -> {
      GamePanel p = w[0].panel; BoardCanvas b = p.board;
      System.out.println("step text: " + LessonWindow.plain(w[0].lg.current().say) + " | decision " + w[0].lg.game.decision().kind);
      Point2D c = b.centre(a.length > 2 ? Board.parse(a[2]) : Board.hex(9, 8));
      int x = (int) (c.getX() * b.scale + b.ox), y = (int) (c.getY() * b.scale + b.oy);
      long t = System.currentTimeMillis();
      for (int n = 1; n <= 2; n++) {
        for (MouseListener ml : b.getMouseListeners()) ml.mousePressed(new MouseEvent(b, MouseEvent.MOUSE_PRESSED, t + n * 80, InputEvent.BUTTON1_DOWN_MASK, x, y, n, false, MouseEvent.BUTTON1));
        for (MouseListener ml : b.getMouseListeners()) ml.mouseReleased(new MouseEvent(b, MouseEvent.MOUSE_RELEASED, t + n * 80 + 20, 0, x, y, n, false, MouseEvent.BUTTON1));
        System.out.println("after click " + n + ": " + w[0].lg.game.decision().kind + ", flash " + p.flashText);
      }
    });
    Thread.sleep(800);
    SwingUtilities.invokeAndWait(() -> System.out.println("CHECK double-click ends the phase: " + (w[0].lg.game.decision().kind != (a.length > 3 ? Decision.Kind.valueOf(a[3]) : Decision.Kind.ORDER)) + " (now " + w[0].lg.game.decision().kind + ", step done " + w[0].lg.canNext() + ")"));
    Runtime.getRuntime().halt(0);
  }
}

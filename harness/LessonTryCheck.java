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
 * Lesson 5's try (Mark, 20 Nov 2026: "After 3 or 4 tries i could not get the combat to work again"): the try begun again
 * several times, each time the two infantry units fire by clicks on the battlefield, as a player does.
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*:out" ccnue.ui.LessonTryCheck
 */
public final class LessonTryCheck {
  static LessonWindow w;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Lesson l = null; for (Lesson x : LessonGame.library()) if (x.id.equals(a.length > 0 ? a[0] : "base-05")) l = x;
    final Lesson lesson = l;
    SwingUtilities.invokeAndWait(() -> { w = new LessonWindow(null, lesson, null); w.win.setSize(1440, 875); w.win.setVisible(true); });
    Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> {
      int guard0 = 0;
      while (!w.lg.inTry() && guard0++ < 40) {
        int guard = 0;
        while (!w.lg.canNext() && guard++ < 50) {
          Lesson.Line ln = w.lg.current().lines.get(w.lg.line); Action pick = null;
          for (Action c : w.lg.candidates()) { for (String p : ln.alternatives) if (Lesson.matches(c.core(), w.lg.resolve(p))) pick = c; if (pick != null) break; }
          w.act(pick);
        }
        w.next.doClick();
      }
      System.out.println("in try " + w.lg.inTry() + " trying " + w.lg.trying);
    });
    Thread.sleep(500);
    int fails = 0;
    for (int attempt = 1; attempt <= 8; attempt++) {
      final int at = attempt;
      SwingUtilities.invokeAndWait(() -> { if (at > 1) w.tryAgain.doClick(); });
      Thread.sleep(300);
      for (String[] shot : new String[][] { { "5,7", "6,5" }, { "7,7", "6,5" }, { "7,9", "6,5" } }) {
        final String[] s = shot;
        SwingUtilities.invokeAndWait(() -> { click(Board.parse(s[0])); });
        Thread.sleep(250);
        SwingUtilities.invokeAndWait(() -> { click(Board.parse(s[1])); });
        Thread.sleep(500);
        SwingUtilities.invokeAndWait(() -> { Game g = w.lg.game; Piece t = g.unitAt(Board.parse("6,5")); System.out.println("   shot " + s[0] + ": history " + g.historySize() + ", decision " + (g.decision() == null ? null : g.decision().kind + " " + g.decision().side) + ", target at 6,5 " + (t != null) + ", outcome " + w.outcome + ", flash " + w.panel.flashText); });
      }
      final int[] ok = new int[1];
      SwingUtilities.invokeAndWait(() -> {
        Game g = w.lg.game; int rolls = 0;
        for (String h : g.encodedHistory()) if (h.startsWith("ATTACK")) rolls++;
        System.out.println("attempt " + at + ": attacks in history " + rolls + ", decision " + (g.decision() == null ? null : g.decision().kind) + ", outcome " + w.outcome + ", trying " + w.lg.trying + ", flash " + w.panel.flashText);
        ok[0] = rolls;
      });
      if (ok[0] < 1) fails++;
    }
    System.out.println("CHECK every attempt fired: " + (fails == 0) + " (" + fails + " without a shot)");
    Runtime.getRuntime().halt(0);
  }
  static void click(Board.Hex h) {
    BoardCanvas b = w.panel.board; Point2D c = b.centre(h);
    int x = (int) (c.getX() * b.scale + b.ox), y = (int) (c.getY() * b.scale + b.oy);
    long t = System.currentTimeMillis();
    for (MouseListener ml : b.getMouseListeners()) ml.mousePressed(new MouseEvent(b, MouseEvent.MOUSE_PRESSED, t, InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1));
    for (MouseListener ml : b.getMouseListeners()) ml.mouseReleased(new MouseEvent(b, MouseEvent.MOUSE_RELEASED, t + 20, 0, x, y, 1, false, MouseEvent.BUTTON1));
  }
}

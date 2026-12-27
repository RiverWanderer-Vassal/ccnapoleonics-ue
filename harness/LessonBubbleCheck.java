// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.LessonGame;
import ccnue.lessons.Lesson;
import java.awt.*;
import javax.swing.*;

/**
 * vassal-module-issues #199 (0.1.519, Marc): the battlefield's speech-bubble button in a lesson opens the lesson's
 * Feedback… (it ran the module's game comment, which a lesson has not, and nothing happened).
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Dccnue.art=art -cp "build/mod:$V/*:out" ccnue.ui.LessonBubbleCheck
 */
public final class LessonBubbleCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Lesson l = null; for (Lesson x : LessonGame.library()) if (x.id.equals("gb-01")) l = x;
    final Lesson lesson = l; LessonWindow[] w = new LessonWindow[1];
    SwingUtilities.invokeAndWait(() -> { w[0] = new LessonWindow(null, lesson, null); w[0].win.setSize(1440, 875); w[0].show(); });
    Thread.sleep(2000);
    boolean[] shown = new boolean[1]; boolean[] clicked = new boolean[1];
    SwingUtilities.invokeAndWait(() -> {
      w[0].feedback.addActionListener(e -> clicked[0] = true);
      BoardCanvas b = w[0].panel.board();
      shown[0] = b.commentButton();
      Rectangle r = b.zoomButton(BoardCanvas.COMMENT_BUTTON);
      b.zoomClick(new Point(r.x + r.width / 2, r.y + r.height / 2));
    });
    Thread.sleep(1500);
    for (Window x : Window.getWindows()) if (x instanceof Dialog && x.isVisible()) { System.out.println("dialog open: " + ((Dialog) x).getTitle()); x.dispose(); }
    System.out.println("CHECK bubble shown in the lesson " + shown[0] + ", pressed Feedback " + clicked[0]);
    System.out.println(shown[0] && clicked[0] ? "ALL OK" : "FAILED");
    Runtime.getRuntime().halt(0);
  }
}

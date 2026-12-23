// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.LessonGame;
import ccnue.lessons.Lesson;
import java.awt.event.WindowEvent;
import javax.swing.SwingUtilities;

/**
 * A lesson closed by its window's own close button ends as its Close button does: the window is disposed, so the
 * lesson list comes back (it was only hidden). A battlefield lesson and a coach-only one.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d <out> harness/LessonCloseCheck.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:<out>:$V/*" ccnue.ui.LessonCloseCheck
 */
public final class LessonCloseCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    int fails = 0;
    for (String id : new String[] { "module-06", "alpha-00" }) {
      Lesson l = null; for (Lesson x : LessonGame.library()) if (x.id.equals(id)) l = x;
      final Lesson lesson = l; final LessonWindow[] w = new LessonWindow[1]; final boolean[] closed = { false };
      SwingUtilities.invokeAndWait(() -> {
        w[0] = new LessonWindow(null, lesson, null);
        w[0].win.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(WindowEvent e) { closed[0] = true; } });
        w[0].show();
      });
      SwingUtilities.invokeAndWait(() -> w[0].win.dispatchEvent(new WindowEvent(w[0].win, WindowEvent.WINDOW_CLOSING)));
      SwingUtilities.invokeAndWait(() -> { });
      boolean ok = closed[0] && !w[0].win.isDisplayable();
      if (!ok) fails++;
      System.out.println((ok ? "ok   " : "FAIL ") + id + ": the title bar's close ends the lesson (closed " + closed[0] + ", displayable " + w[0].win.isDisplayable() + ")");
    }
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}

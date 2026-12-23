// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.lessons.Lesson;
import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

/**
 * Ctrl/Cmd+J in a lesson window presses its Feedback… (Allan, tester, 22 Dec 2026: it did nothing until he clicked the
 * main window; the lesson board's GamePanel took the key for the game comment). A board lesson (module-05) and a module
 * lesson (module-02), with the module's game comment set as in Vassal.
 *   xvfb-run -a java -cp "build/mod:$V/*:out" ccnue.ui.LessonFeedbackKeyCheck
 */
public final class LessonFeedbackKeyCheck {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static int pressed, commented;
  static AbstractButton find(Container c, String label) {
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton && label.equals(((AbstractButton) x).getText())) return (AbstractButton) x;
      if (x instanceof Container) { AbstractButton b = find((Container) x, label); if (b != null) return b; }
    }
    return null;
  }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    GamePanel.comment = () -> commented++;   // as the module sets it: the comment on its own game's last action
    for (String id : new String[] { "module-05", "module-02" }) {
      Lesson l = null; for (Lesson x : ccnue.engine.LessonGame.library()) if (x.id.equals(id)) l = x;
      final Lesson lesson = l; final LessonWindow[] w = new LessonWindow[1];
      SwingUtilities.invokeAndWait(() -> { w[0] = new LessonWindow(null, lesson, null); w[0].win.setSize(1440, 875); w[0].win.setVisible(true); w[0].win.toFront(); w[0].win.requestFocus(); });
      Thread.sleep(1500);
      pressed = 0; commented = 0;
      SwingUtilities.invokeAndWait(() -> {
        AbstractButton fb = find(((RootPaneContainer) w[0].win).getContentPane(), ccue.vassal.Feedback.button(ccue.vassal.Feedback.TUTORIAL, () -> "").getText());
        for (ActionListener x : fb.getActionListeners()) fb.removeActionListener(x);
        fb.addActionListener(e -> pressed++);
      });
      Component f = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
      Component target = f != null && SwingUtilities.getWindowAncestor(f) == w[0].win ? f : ((RootPaneContainer) w[0].win).getRootPane();
      check(w[0].win.isFocused(), id + ": the lesson window has the focus");
      int mask = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
      Toolkit.getDefaultToolkit().getSystemEventQueue().postEvent(new KeyEvent(target, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), mask, KeyEvent.VK_J, 'j'));   // through the key dispatchers, as a real press
      SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(300); SwingUtilities.invokeAndWait(() -> { });
      check(pressed == 1 && commented == 0, id + ": Ctrl/Cmd+J presses the lesson's Feedback… (pressed " + pressed + ", game comment " + commented + ")");
      SwingUtilities.invokeAndWait(() -> w[0].win.dispose());
    }
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.lessons.Lesson;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Translated lessons fit the lesson window as the English do (0.1.494; Mark, 22 Dec 2026: lessons in the player's
 * language): the Christmas Eve lessons in all 11 languages at 1440x875, each step's text (say with its todo, and with its
 * done) set at the window's text width; a step that needs scrolling in a language but not in English is a FAIL.
 *   xvfb-run -a java -cp "build/mod:<out>:$V/*" ccnue.ui.LessonFitCheck
 */
public final class LessonFitCheck {
  static int h(String body, int w) {
    JEditorPane p = new JEditorPane("text/html", ""); p.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    p.setText("<html><body style='font-family:sans-serif;font-size:13px'>" + body + "</body></html>");
    p.setSize(w, Short.MAX_VALUE); return p.getPreferredSize().height;
  }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    String[] ids = { "alpha-00", "module-02", "module-05", "module-05b", "module-06", "module-10" };
    int[] fails = { 0 };
    SwingUtilities.invokeAndWait(() -> {
      // the text's room in the real window
      Lesson l0 = null; for (Lesson x : LessonGame.library()) if (x.id.equals("module-05")) l0 = x;
      LessonWindow w = new LessonWindow(null, l0, null); w.win.setSize(1440, 875); w.win.setVisible(true); w.win.validate();
      Container vp = w.text.getParent(); int tw = vp.getWidth(), th = vp.getHeight();
      w.win.dispose();
      System.out.println("text room " + tw + "x" + th);
      Map<String, Integer> enH = new HashMap<>();
      for (String lang : new String[] { "en", "da", "de", "es", "fr", "it", "ja", "ko", "nl", "pl", "zh" }) {
        I18n.setLanguage(lang); int worst = 0, over = 0, steps = 0;
        for (Lesson l : LessonGame.library()) {
          if (!Arrays.asList(ids).contains(l.id)) continue;
          for (int i = 0; i < l.steps.size(); i++) {
            Lesson.Step st = l.steps.get(i); steps++;
            int hh = Math.max(h(st.say + "<p><b>" + st.todo + "</b></p>", tw), h(st.say + "<p><b>" + st.done + "</b></p>", tw));
            String k = l.id + "#" + i;
            if (lang.equals("en")) enH.put(k, hh);
            int en = enH.getOrDefault(k, 0);
            worst = Math.max(worst, hh);
            if (hh > th && en <= th) { over++; fails[0]++; System.out.println("FAIL " + lang + " " + k + ": " + hh + " px (English " + en + ") in " + th); }
          }
        }
        System.out.println(lang + ": " + steps + " steps, tallest " + worst + " px of " + th + (over == 0 ? "" : ", " + over + " need scrolling"));
      }
    });
    System.out.println(fails[0] == 0 ? "ALL OK" : fails[0] + " FAILED");
    System.exit(fails[0] == 0 ? 0 : 1);
  }
}

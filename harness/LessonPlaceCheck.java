// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.ui.Coach;

import ccnue.engine.LessonGame;
import ccnue.lessons.Lesson;
import java.awt.*;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * The tutorial's windows open at a size that fits (issue 165; Mark, 23 Dec 2026), on a real screen (xvfb):
 * a battlefield lesson takes the screen's room; the coach on its own is a column tall enough for every step of its lesson
 * in each of the 11 languages, within the screen; neither changes size from step to step; a size the player leaves is
 * kept for the next lesson of its kind, and never bigger than the screen.
 *   xvfb-run -a -s "-screen 0 1920x1080x24" java -Dccnue.art=art -cp "build/mod:<out>:$V/*" ccnue.ui.LessonPlaceCheck [shots dir]
 * Run it at 1920x1080 and again at 1366x768.
 */
public final class LessonPlaceCheck {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) fails++; if (!ok || what.startsWith("+")) System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static Lesson lesson(String id) { for (Lesson x : LessonGame.library()) if (x.id.equals(id)) return x; return null; }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    java.util.prefs.Preferences.userRoot().node(LessonWindow.NODE).clear();
    Rectangle scr = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
    System.out.println("screen " + scr.width + "x" + scr.height);
    String[] coach = { "alpha-00", "module-02", "module-10", "squares-01", "var-lw", "var-suv", "scen-01", "faces-02" };
    String[] langs = { "en", "da", "de", "es", "fr", "it", "ja", "ko", "nl", "pl", "zh" };
    SwingUtilities.invokeAndWait(() -> {
      try {
        // a battlefield lesson: the screen's room, and a shot
        LessonWindow b = new LessonWindow(null, lesson("army-03"), null); b.show(); b.win.validate();
        check(b.win.getBounds().equals(scr), "+army-03 opens at the screen's room: " + b.win.getBounds());
        check(b.win instanceof Frame, "+a battlefield lesson is a window with Maximise (a Frame)");
        // the coach grows with a big window (Mark, 23 Dec 2026: "As long as the window estate is utilised")
        float z = LessonWindow.zoomFor(scr.width, scr.height);
        check(Math.abs(b.zoom - z) < 0.03f && b.coach.getWidth() >= Math.round(340 * z) - 4 && b.text.getFont().getSize() == Math.round(14 * z),
          "+the coach grows with the window: zoom " + b.zoom + ", column " + b.coach.getWidth() + " px, text " + b.text.getFont().getSize() + " pt");
        if (a.length > 0) shot(a[0] + "/after-army-03-" + scr.width + ".png");
        b.win.dispose();
        // the coach alone: every step's text fits without scrolling, the window the same size at every step
        int worst = 0;
        for (String lang : langs) {
          I18n.setLanguage(lang);
          for (String id : coach) {
            Lesson l = lesson(id); if (l == null) { check(false, id + " missing"); continue; }
            LessonWindow w = new LessonWindow(null, l, null); w.show(); w.win.validate();
            Rectangle at = w.win.getBounds();
            check(w.win instanceof Dialog, lang + " " + id + ": the coach stays a dialog (no Maximise)");
            check(scr.contains(at), lang + " " + id + " within the screen: " + at);
            if (lang.equals("en") && id.equals("alpha-00") && a.length > 0) shot(a[0] + "/after-alpha-00-" + scr.width + ".png");
            for (int i = 0; i < l.steps.size(); i++) {
              Container vp = w.text.getParent();
              Lesson.Step st = w.lg.lesson.steps.get(i);
              for (String extra : new String[] { st.todo, st.done }) {
                JEditorPane p = new JEditorPane("text/html", ""); p.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE); p.setFont(w.text.getFont());
                p.setText("<html><body style='font-family:sans-serif;font-size:13px'>" + st.say + "<p><b>" + extra + "</b></p></body></html>"); p.setSize(vp.getWidth(), Short.MAX_VALUE);
                int need = p.getPreferredSize().height; worst = Math.max(worst, need - vp.getHeight());
                check(need <= vp.getHeight() || at.height >= scr.height, lang + " " + id + " step " + (i + 1) + " fits: " + need + " px in " + vp.getHeight());
              }
              w.lg.next(); w.refresh(); w.win.validate();
              check(w.win.getSize().equals(at.getSize()), lang + " " + id + " step " + (i + 2) + " keeps the window's size");   // it may step aside from a light (Coach.stepAside), never change size
            }
            w.win.dispose();
          }
        }
        I18n.setLanguage("en");
        check(true, "+coach lessons checked in " + langs.length + " languages (most spare room short: " + worst + " px)");
      } catch (Exception ex) { ex.printStackTrace(); fails++; }
    });
    // kept: a coach left wider and moved comes back so; a battlefield lesson left smaller comes back so (each window closed
    // in its own event, so its windowClosed runs before the next opens, as in play)
    Rectangle left = new Rectangle(scr.x + 100, scr.y + 50, 520, Math.min(700, scr.height - 60));
    Rectangle small = new Rectangle(scr.x + 40, scr.y + 30, Math.min(1200, scr.width - 80), Math.min(760, scr.height - 60));
    LessonWindow[] k = new LessonWindow[1];
    SwingUtilities.invokeAndWait(() -> { k[0] = new LessonWindow(null, lesson("var-suv"), null); k[0].show(); });
    Thread.sleep(300); SwingUtilities.invokeAndWait(() -> k[0].win.setBounds(left));   // the player drags it, after the window is up
    Thread.sleep(300);
    SwingUtilities.invokeAndWait(() -> k[0].win.dispose());
    SwingUtilities.invokeAndWait(() -> {
      LessonWindow c2 = new LessonWindow(null, lesson("var-lw"), null); c2.show(); k[0] = c2;
      check(c2.win.getX() == left.x && c2.win.getWidth() == left.width && c2.win.getHeight() >= Math.min(left.height, scr.height) && scr.contains(c2.win.getBounds()), "+the coach comes back where and as wide as it was left: " + c2.win.getBounds());
    });
    SwingUtilities.invokeAndWait(() -> k[0].win.dispose());
    SwingUtilities.invokeAndWait(() -> { k[0] = new LessonWindow(null, lesson("army-03"), null); k[0].show(); });
    Thread.sleep(300); SwingUtilities.invokeAndWait(() -> k[0].win.setBounds(small));   // the player drags it, after the window is up
    Thread.sleep(300);
    SwingUtilities.invokeAndWait(() -> k[0].win.dispose());
    SwingUtilities.invokeAndWait(() -> {
      LessonWindow d2 = new LessonWindow(null, lesson("module-06"), null); d2.show(); k[0] = d2;
      check(d2.win.getBounds().equals(small), "+a battlefield lesson comes back as it was left: " + d2.win.getBounds());
    });
    SwingUtilities.invokeAndWait(() -> k[0].win.dispose());
    // left maximised: kept so, with the size it comes back to
    SwingUtilities.invokeAndWait(() -> { k[0] = new LessonWindow(null, lesson("army-03"), null); k[0].show(); });
    Thread.sleep(300); SwingUtilities.invokeAndWait(() -> k[0].win.setBounds(small)); Thread.sleep(300);
    SwingUtilities.invokeAndWait(() -> { ((Frame) k[0].win).setExtendedState(Frame.MAXIMIZED_BOTH); });
    Thread.sleep(500);
    boolean maxed = ((Frame) k[0].win).getExtendedState() == Frame.MAXIMIZED_BOTH;
    SwingUtilities.invokeAndWait(() -> k[0].win.dispose());
    String v = java.util.prefs.Preferences.userRoot().node(LessonWindow.NODE).get("board", "");
    if (maxed) check(v.startsWith("max,") && v.endsWith(small.x + "," + small.y + "," + small.width + "," + small.height), "+left maximised, kept so with its normal size: " + v);
    else System.out.println("note: no window manager here can maximise; kept " + v);
    SwingUtilities.invokeAndWait(() -> {
      try {
      } catch (Exception ex) { ex.printStackTrace(); fails++; }
    });
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
  static void shot(String f) throws Exception {
    Rectangle s = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration().getBounds();
    for (Window w : Window.getWindows()) if (w.isShowing()) { w.validate(); }
    // paint the windows onto the screen picture in their places (no window manager under xvfb, so Robot may catch them half drawn)
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(s.width, s.height, java.awt.image.BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); g.setColor(new Color(0x3a4a5a)); g.fillRect(0, 0, s.width, s.height);
    for (Window w : Window.getWindows()) if (w.isShowing()) { Graphics2D h = (Graphics2D) g.create(w.getX(), w.getY(), w.getWidth(), w.getHeight()); ((RootPaneContainer) w).getRootPane().printAll(h); h.dispose(); }
    g.dispose(); ImageIO.write(im, "png", new File(f)); System.out.println(f);
  }
}

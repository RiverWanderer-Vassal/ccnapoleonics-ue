// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.ui.Coach;

import ccnue.engine.*;
import ccnue.lessons.Lesson;
import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * The module tutorial's coach checked on a real screen (xvfb), with real mouse clicks (java.awt.Robot): the anchors a
 * step points at are found and lit, and what the player does in the module comes back as the signal the step waits for.
 * Pictures of the screen at 1440 × 875 go to the output folder.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/CoachShot.java
 *   xvfb-run -a -s "-screen 0 1440x875x24" java -Dccnue.art=art -cp "build/mod:$V/*" ccue.ui.CoachShot <outdir>
 * Prints ok/FAIL lines and ALL OK.
 */
public final class CoachShot {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static Robot robot;
  static String out;

  public static void main(String[] a) throws Exception {
    out = a.length > 0 ? a[0] : "build/coach"; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    java.util.prefs.Preferences.userRoot().node(LessonWindow.NODE).clear();   // the coach where it opens of itself, not where another check left it
    robot = new Robot(); robot.setAutoDelay(40);
    Map<String, Lesson> by = new HashMap<>(); for (Lesson l : LessonGame.library()) by.put(l.id, l);

    // 1. the Start Screen's buttons, as the module shows them (a stand-in frame with the same words), and the module course
    JFrame front = new JFrame("Start Screen (stand-in)");
    SwingUtilities.invokeAndWait(() -> {
      JPanel p = new JPanel(new GridLayout(0, 1, 8, 8)); p.setBorder(BorderFactory.createEmptyBorder(40, 200, 40, 200)); p.setBackground(new Color(0x1d2a44));
      for (String k : new String[] { "ui.intro.newGame", "ui.intro.join", "ui.intro.open", "start.report", "ui.intro.learn", "setup.aboutButton", "start.about" }) p.add(new ccue.ui.ReadableButton(I18n.t(k)));
      front.setContentPane(p); front.setBounds(0, 0, 1080, 875); front.setVisible(true);
    });
    LessonWindow[] w = new LessonWindow[1];
    SwingUtilities.invokeAndWait(() -> { w[0] = new LessonWindow(front, by.get("module-01"), null); w[0].show(); });
    settle();
    check(w[0].panel == null, "module-01: no battlefield of its own (the coach stands beside the module)");
    Rectangle cw = w[0].win.getBounds();
    check(cw.x + cw.width > 1300 && cw.width <= 360, "module-01: the coach stands at the screen's right edge (" + cw + ")");
    next(w[0]); settle();
    Rectangle[] lit = Coach.litNow();
    check(lit.length == 1, "module-01 step 2: Browse scenarios found and lit");
    snap("module-01_step2.png");
    // the try: click About... on the stand-in Start Screen
    for (int i = 0; i < 6; i++) { next(w[0]); settle(); }
    check(w[0].lg.inTry(), "module-01: the try is reached");
    click(find(front, I18n.t("start.about"))); settle();
    check(w[0].outcome == 1, "module-01: clicking About… meets the try's goal");
    snap("module-01_try_done.png");
    SwingUtilities.invokeAndWait(() -> w[0].win.dispose()); settle();
    check(Coach.litNow().length == 0 || !Coach.glowShowing(), "module-01: the light goes out when the coach closes");

    // 2. a lesson with its own battlefield: the map buttons and the toolbar, by real clicks
    SwingUtilities.invokeAndWait(() -> { front.setVisible(false); w[0] = new LessonWindow(null, by.get("module-04"), null); w[0].win.setBounds(0, 0, 1440, 875); w[0].show(); });
    settle();
    next(w[0]); settle();   // step 2: the hand, hover
    snap("module-04_step2.png");
    Point onUnit = unitOnScreen(w[0], "5,8");
    robot.mouseMove(onUnit.x, onUnit.y); Thread.sleep(1500); settle();
    check(w[0].lg.stepDone, "module-04 step 2: hovering over a unit is seen");
    next(w[0]); settle();   // step 3: zoom in
    lit = Coach.litNow();
    check(lit.length == 1 && lit[0].width == 30, "module-04 step 3: the zoom-in map button found and lit");
    snap("module-04_step3.png");
    if (lit.length == 1) click(new Point(lit[0].x + 15, lit[0].y + 15)); settle();
    check(w[0].lg.stepDone, "module-04 step 3: clicking + is seen");
    next(w[0]); settle();   // step 4: whole battlefield
    lit = Coach.litNow(); if (lit.length == 1) click(new Point(lit[0].x + 15, lit[0].y + 15)); settle();
    check(w[0].lg.stepDone, "module-04 step 4: the whole battlefield button is seen");
    next(w[0]); settle();   // step 5: line of sight
    lit = Coach.litNow(); if (lit.length == 1) click(new Point(lit[0].x + 15, lit[0].y + 15)); settle();
    check(w[0].lg.stepDone, "module-04 step 5: the line of sight eye is seen");
    if (lit.length == 1) click(new Point(lit[0].x + 15, lit[0].y + 15)); settle();   // put it away
    next(w[0]); settle();   // step 6: Display...
    lit = Coach.litNow();
    check(lit.length == 1, "module-04 step 6: Display… found and lit");
    snap("module-04_step6.png");
    if (lit.length == 1) click(new Point(lit[0].x + lit[0].width / 2, lit[0].y + lit[0].height / 2)); settle();
    check(w[0].lg.stepDone, "module-04 step 6: opening Display… is seen");
    snap("module-04_step6_done.png");
    robot.keyPress(java.awt.event.KeyEvent.VK_ESCAPE); robot.keyRelease(java.awt.event.KeyEvent.VK_ESCAPE); settle();
    next(w[0]); settle();   // step 7: More...
    lit = Coach.litNow(); if (lit.length == 1) click(new Point(lit[0].x + lit[0].width / 2, lit[0].y + lit[0].height / 2)); settle();
    check(w[0].lg.stepDone, "module-04 step 7: opening More… is seen");
    robot.keyPress(java.awt.event.KeyEvent.VK_ESCAPE); robot.keyRelease(java.awt.event.KeyEvent.VK_ESCAPE); settle();
    next(w[0]); settle();   // step 8: undo, redo, rules off
    check(Coach.litNow().length >= 2, "module-04 step 8: the Undo and Redo arrows and Turn rules off found (" + Coach.litNow().length + ")");
    snap("module-04_step8.png");
    SwingUtilities.invokeAndWait(() -> w[0].win.dispose());

    // 3. an exercise: its hints and score
    SwingUtilities.invokeAndWait(() -> { w[0] = new LessonWindow(null, by.get("practice-01"), null); w[0].win.setBounds(0, 0, 1440, 875); w[0].show(); });
    settle();
    check(w[0].lg.inTry() && w[0].hintBtn.isVisible(), "practice-01: straight to the exercise, with a hint to ask for");
    SwingUtilities.invokeAndWait(() -> w[0].hintBtn.doClick()); settle();
    snap("practice-01_hint.png");
    SwingUtilities.invokeAndWait(() -> {
      for (String s : new String[] { "PLAY_CARD|ATTACK_CENTER", "ORDER|@5,8", "ORDER|@6,8", "ORDER|@9,8" }) w[0].act(ccnue.engine.Action.decode(w[0].lg.resolve(s)));
    });
    settle();
    check(w[0].outcome == 1 && w[0].score().contains("★★☆"), "practice-01: met with 1 hint: two stars (" + w[0].score() + ")");
    snap("practice-01_done.png");
    SwingUtilities.invokeAndWait(() -> w[0].win.dispose());

    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }

  static void settle() throws Exception { robot.waitForIdle(); Thread.sleep(250); SwingUtilities.invokeAndWait(() -> { }); robot.waitForIdle(); }
  static void next(LessonWindow w) throws Exception { SwingUtilities.invokeAndWait(() -> { if (w.next.isVisible() && !ccue.ui.FrontDoor.suppressed(w.next)) w.next.doClick(); }); }
  static void click(Point p) throws Exception {
    robot.mouseMove(p.x, p.y); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
  }
  static Point find(Container c, String text) {
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton && text.equals(((AbstractButton) x).getText())) { Point p = x.getLocationOnScreen(); return new Point(p.x + x.getWidth() / 2, p.y + x.getHeight() / 2); }
      if (x instanceof Container) { Point p = find((Container) x, text); if (p != null) return p; }
    }
    if (c instanceof JFrame) return find(((JFrame) c).getContentPane(), text);
    return null;
  }
  static Point unitOnScreen(LessonWindow w, String hex) throws Exception {
    Point[] r = new Point[1];
    SwingUtilities.invokeAndWait(() -> {
      BoardCanvas b = w.panel.board; java.awt.geom.Point2D c0 = b.centre(ccnue.engine.Board.parse(hex)), c = b.toScreen(c0.getX(), c0.getY());
      Point p = b.getLocationOnScreen(); r[0] = new Point(p.x + (int) c.getX(), p.y + (int) c.getY());
    });
    return r[0];
  }
  static void snap(String name) throws Exception {
    BufferedImage img = robot.createScreenCapture(new Rectangle(0, 0, 1440, 875));
    ImageIO.write(img, "png", new File(out, name));
  }
}

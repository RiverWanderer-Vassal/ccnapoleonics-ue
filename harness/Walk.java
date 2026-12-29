// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccue.ui.Coach;

import VASSAL.build.GameModule;
import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * A walk through the module as a player does it, in real Vassal with real mouse clicks (java.awt.Robot), driven one
 * command at a time from a file (release check, 13 Dec 2026: Mark's "make sure it flows smoothly" for Start here).
 * Each line appended to <dir>/cmd is run once, in order; what it saw goes to <dir>/walk.log, pictures to <dir>/*.png.
 *   shot NAME            the whole screen
 *   windows              every showing window: title, bounds, focus, and its buttons
 *   click TEXT           a real click on the showing button (or label, checkbox, list cell) whose words start with TEXT,
 *                        in the front-most window that has one (TEXT may be "Title>words" to name the window)
 *   key NAME             a key press (ENTER, ESCAPE, F1...)
 *   wait MS
 *   call METHOD          a no-argument method of the module component (showFirstBattle, showFront...)
 *   quit
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.vassal.Walk <vmod> <dir>
 */
public final class Walk {
  static PrintStream log; static Robot robot; static String dir;
  public static void main(String[] a) throws Exception {
    String vmod = a[0]; dir = a[1]; new File(dir).mkdirs();
    log = new PrintStream(new FileOutputStream(dir + "/walk.log", true), true, "UTF-8");
    Thread.setDefaultUncaughtExceptionHandler((t, e) -> { log.println("UNCAUGHT " + e); e.printStackTrace(log); });
    robot = new Robot(); robot.setAutoDelay(30);
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 180000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    log.println("READY");
    Path cmd = Paths.get(dir, "cmd"); if (!Files.exists(cmd)) Files.createFile(cmd);
    int done = 0;
    while (true) {
      List<String> lines = Files.readAllLines(cmd, java.nio.charset.StandardCharsets.UTF_8);
      for (; done < lines.size(); done++) {
        String l = lines.get(done).trim(); if (l.isEmpty()) continue;
        log.println("> " + l);
        try { run(l); } catch (Throwable e) { log.println("  ERROR " + e); e.printStackTrace(log); }
        log.println("  .");
      }
      Thread.sleep(250);
    }
  }
  static void run(String l) throws Exception {
    String op = l.split(" ", 2)[0], arg = l.contains(" ") ? l.substring(l.indexOf(' ') + 1) : "";
    switch (op) {
      case "shot": { Thread.sleep(300); Rectangle s = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize()); javax.imageio.ImageIO.write(robot.createScreenCapture(s), "png", new File(dir, arg + ".png")); break; }
      case "windows": SwingUtilities.invokeAndWait(Walk::windows); break;
      case "click": click(arg); break;
      case "key": { int k = KeyEvent.class.getField("VK_" + arg).getInt(null); robot.keyPress(k); robot.keyRelease(k); break; }
      case "wait": Thread.sleep(Long.parseLong(arg)); break;
      case "call": { CCNUEModule m = CCNUEModule.getInstance(); java.lang.reflect.Method me = CCNUEModule.class.getDeclaredMethod(arg); me.setAccessible(true); SwingUtilities.invokeAndWait(() -> { try { me.invoke(m); } catch (Exception e) { log.println("  call failed " + e.getCause()); } }); break; }
      case "center": SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof Dialog && String.valueOf(((Dialog) w).getTitle()).startsWith(arg)) { w.setLocationRelativeTo(w.getOwner()); w.setLocation(w.getX() + 1, w.getY()); } }); Thread.sleep(500); break;
      case "clickat": { String[] xy = arg.split(" "); robot.mouseMove(Integer.parseInt(xy[0]), Integer.parseInt(xy[1])); Thread.sleep(150); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK); Thread.sleep(700); break; }
      case "type": for (char ch : arg.toCharArray()) { int k = KeyEvent.getExtendedKeyCodeForChar(ch); boolean up = Character.isUpperCase(ch); if (up) robot.keyPress(KeyEvent.VK_SHIFT); robot.keyPress(k); robot.keyRelease(k); if (up) robot.keyRelease(KeyEvent.VK_SHIFT); } break;
      case "audit": audit(arg); break;
      case "quit": Runtime.getRuntime().halt(0);
      default: log.println("  unknown");
    }
  }
  /** Every step of the lessons whose id starts with the prefix: each anchor it points at, waits for or aims at in its
   *  try, found on the screen or not (a step that points at nothing a player can find leaves a first timer stuck). */
  static void audit(String prefix) throws Exception {
    CCNUEModule m = CCNUEModule.getInstance();
    java.lang.reflect.Method tut = CCNUEModule.class.getDeclaredMethod("showTutorial"); tut.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { tut.invoke(m); } catch (Exception e) { log.println("  " + e); } });
    Thread.sleep(800);
    SwingUtilities.invokeAndWait(() -> { Window w = ccue.ui.OneWindow.get("ccn.lessons"); if (w != null) w.dispose(); });
    java.util.function.UnaryOperator<String> words = k -> ccnue.ui.I18n.t(k);
    int missing = 0;
    for (ccnue.lessons.Lesson l : ccnue.engine.LessonGame.library()) {
      if (!l.id.startsWith(prefix)) continue;
      final ccnue.ui.LessonWindow[] w = { null };
      SwingUtilities.invokeAndWait(() -> { w[0] = new ccnue.ui.LessonWindow(GameModule.getGameModule().getPlayerWindow(), l, null); w[0].show(); });
      java.lang.reflect.Method refresh = ccnue.ui.LessonWindow.class.getDeclaredMethod("refresh"); refresh.setAccessible(true);
      for (int i = 0; i <= l.steps.size(); i++) {
        Thread.sleep(2200);
        final int fi = i; final List<String> report = new ArrayList<>();
        SwingUtilities.invokeAndWait(() -> {
          List<String> specs = new ArrayList<>();
          String point = fi < l.steps.size() ? l.steps.get(fi).point : l.tryIt == null ? "" : l.tryIt.point;
          for (String x : point.trim().split("\\s+")) if (!x.isEmpty()) specs.add("point " + x);
          if (fi < l.steps.size()) for (List<String> alts : l.steps.get(fi).waits) for (String a : alts) if (a.startsWith("click:")) specs.add("wait " + a.substring(6));
          if (fi == l.steps.size() && l.tryIt != null) for (String t : l.tryIt.goal.split("\\s+")) if (t.startsWith("click:")) specs.add("goal " + t.substring(6));
          for (String sp : specs) {
            String a = sp.substring(sp.indexOf(' ') + 1);
            Rectangle r = ccue.ui.Coach.locate(a, words);
            report.add((r == null ? "MISSING " : "ok ") + sp + (a.startsWith("key:") ? " (\"" + words.apply(a.substring(4)) + "\")" : ""));
          }
        });
        for (String x : report) { log.println("  " + l.id + " step " + (i + 1) + (i == l.steps.size() ? " (try)" : "") + ": " + x); if (x.startsWith("MISSING")) missing++; }
        if (i < l.steps.size()) SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Field f = ccnue.ui.LessonWindow.class.getDeclaredField("lg"); f.setAccessible(true); ((ccnue.engine.LessonGame) f.get(w[0])).next(); refresh.invoke(w[0]); } catch (Exception e) { log.println("  " + e); } });
      }
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Field f = ccnue.ui.LessonWindow.class.getDeclaredField("win"); f.setAccessible(true); ((Window) f.get(w[0])).dispose(); } catch (Exception e) { log.println("  " + e); } });
      Thread.sleep(800);
    }
    log.println("  AUDIT missing " + missing);
  }
  static void windows() {
    Window focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
    for (Window w : Window.getWindows()) {
      if (!w.isShowing()) continue;
      String t = w instanceof Dialog ? ((Dialog) w).getTitle() : w instanceof Frame ? ((Frame) w).getTitle() : w.getClass().getSimpleName();
      log.println("  WINDOW \"" + t + "\" " + w.getBounds() + (w == focus ? " ACTIVE" : "") + (w.isAlwaysOnTop() ? " ON-TOP" : ""));
      List<String> bs = new ArrayList<>(); buttons(w, bs);
      if (!bs.isEmpty()) log.println("    " + String.join(" | ", bs));
    }
  }
  static void buttons(Container c, List<String> out) {
    for (Component k : c.getComponents()) {
      if (!k.isShowing()) continue;
      if (k instanceof AbstractButton) { String s = words((AbstractButton) k); if (!s.isEmpty()) out.add((k.isEnabled() ? "" : "(off)") + s); }
      if (k instanceof Container) buttons((Container) k, out);
    }
  }
  static String words(AbstractButton b) { String t = b.getText() == null ? "" : b.getText().replaceAll("<[^>]+>", " ").replace("&nbsp;", " ").replaceAll("\\s+", " ").trim(); return t.isEmpty() && b.getToolTipText() != null ? "[" + b.getToolTipText().replaceAll("<[^>]+>", " ").trim() + "]" : t; }
  static void click(String spec) throws Exception {
    String win = null, text = spec; if (spec.contains(">")) { win = spec.substring(0, spec.indexOf('>')); text = spec.substring(spec.indexOf('>') + 1); }
    final String fw = win, ft = text.toLowerCase(Locale.ROOT); final Point[] at = { null }; final String[] where = { null };
    SwingUtilities.invokeAndWait(() -> {
      Window focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
      List<Window> ws = new ArrayList<>(Arrays.asList(Window.getWindows())); Collections.reverse(ws);
      if (focus != null) { ws.remove(focus); ws.add(0, focus); }
      for (Window w : ws) {
        if (!w.isShowing()) continue;
        String t = w instanceof Dialog ? ((Dialog) w).getTitle() : w instanceof Frame ? ((Frame) w).getTitle() : "";
        if (fw != null && (t == null || !t.startsWith(fw))) continue;
        Component c = find(w, ft, true); if (c == null) c = find(w, ft, false);
        if (c != null) { Point p = c.getLocationOnScreen(); at[0] = new Point(p.x + Math.min(c.getWidth() / 2, 60), p.y + c.getHeight() / 2); where[0] = t; return; }
      }
    });
    if (at[0] == null) { log.println("  NOT FOUND " + spec); return; }
    log.println("  clicking in \"" + where[0] + "\" at " + at[0]);
    robot.mouseMove(at[0].x, at[0].y); Thread.sleep(150);
    robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
    Thread.sleep(700);
  }
  static Component find(Container c, String ft, boolean buttons) {
    for (Component k : c.getComponents()) {
      if (!k.isShowing()) continue;
      String t = k instanceof AbstractButton ? words((AbstractButton) k) : !buttons && k instanceof JLabel ? String.valueOf(((JLabel) k).getText()).replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim() : null;
      if (t != null && t.toLowerCase(Locale.ROOT).startsWith(ft) && k.isEnabled()) return k;
      if (k instanceof Container) { Component f = find((Container) k, ft, buttons); if (f != null) return f; }
    }
    return null;
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import VASSAL.build.GameModule;
import ccnue.engine.LessonGame;
import ccnue.lessons.Lesson;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Hover boxes in real Vassal (vassal-module-issues #179, #193; Grant, 25 Dec 2026: blank in battles, fine in the lessons):
 * loads the module in Vassal, starts Roliça, moves the real mouse over a unit and a hand card, and prints for each box how
 * Swing made it (light-, medium- or heavyweight popup), the chain of containers it sits in and how much of it is white.
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.ui.VassalHoverCheck <vmod>
 */
public final class VassalHoverCheck {
  public static void main(String[] a) throws Exception {
    try { run(a); } catch (Throwable t) { t.printStackTrace(System.out); }
    System.out.println("VASSALHOVER DONE"); Thread.sleep(300); Runtime.getRuntime().halt(0);
  }
  static void run(String[] a) throws Exception {
    ccnue.vassal.OnlineCheck.log = System.out; ccnue.vassal.OnlineCheck.who = "host"; ccnue.vassal.OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule(); JFrame main = (JFrame) gm.getPlayerWindow();
    Rectangle scr = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
    SwingUtilities.invokeAndWait(() -> main.setBounds(scr));
    Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible()) x.dispose(); });
    ccnue.vassal.CCNUEModule m = ccnue.vassal.CCNUEModule.getInstance();
    java.lang.reflect.Method ss = ccnue.vassal.CCNUEModule.class.getDeclaredMethod("showStart"); ss.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { ss.invoke(m); } catch (Exception e) { e.printStackTrace(System.out); } }); Thread.sleep(2500);
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method s = ccnue.vassal.CCNUEModule.class.getDeclaredMethod("startNew", String.class); s.setAccessible(true);
      java.lang.reflect.Method sm = ccnue.vassal.CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
      for (Object k : ((Map<?, ?>) sm.invoke(null)).keySet()) if (String.valueOf(k).startsWith("Rol")) { key = String.valueOf(k); System.out.println("scenario " + key); if (key.contains("French First")) break; }
      s.invoke(m, key); java.lang.reflect.Method cs = ccnue.vassal.CCNUEModule.class.getDeclaredMethod("claimSide", String.class); cs.setAccessible(true); cs.invoke(m, "French"); } catch (Throwable e) { e.printStackTrace(System.out); } });
    Thread.sleep(3000);
    java.lang.reflect.Field pf = ccnue.vassal.CCNUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    GamePanel p = (GamePanel) pf.get(m);
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Field ts = GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true); ts.setInt(p, -1); } catch (Exception e) { } m.startGame(); p.refresh(); });
    Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible()) x.dispose(); });
    System.out.println("windows: " + describeWindows());
    System.out.println("heavyweight parts in the main window: " + heavy(main));
    System.out.println("board showing " + p.board().isShowing() + ", panel showing " + p.isShowing() + ", board parent chain " + chain(p.board()));
    back(p);
    shot(main, "/tmp/vh_battle.png");
    report("battle", p);
    sweep(p, "battle");
    Lesson l = null; for (Lesson x : LessonGame.library()) if (x.id.equals(System.getProperty("hw.lesson", "base-05"))) l = x;
    final Lesson lesson = l; LessonWindow[] lw = new LessonWindow[1];
    SwingUtilities.invokeAndWait(() -> { lw[0] = new LessonWindow(main, lesson, null); lw[0].win.setBounds(scr); lw[0].show(); });
    Thread.sleep(3000);
    System.out.println("lesson window " + lw[0].win.getClass().getName() + " " + lw[0].win.getBounds() + ", heavyweight parts: " + heavy(lw[0].win));
    reportPanel("lesson", lw[0].panel);
  }
  /** The pointer swept fast over the battlefield, as a player crossing it: boxes that come and go before the screen draws
   *  them show as "closed before their first paint" in the report line, and none stays unpainted. */
  static void sweep(GamePanel p, String where) throws Exception {
    back(p); Robot r = new Robot(); BoardCanvas bc = p.board(); Point o = bc.getLocationOnScreen(); int w = bc.getWidth(), h = bc.getHeight();
    for (int pass = 0; pass < 3; pass++) for (int i = 0; i <= 80; i++) { r.mouseMove(o.x + w * i / 80, o.y + h * (1 + pass) / 4); Thread.sleep(pass == 0 ? 8 : pass == 1 ? 40 : 120); }
    Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> System.out.println(where + " sweep: " + Magnifier.debugLine().replace('\n', ' ')));
  }
  static void back(GamePanel p) throws Exception {
    for (int i = 0; i < 3 && !p.board().isShowing(); i++) {
      SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w instanceof RootPaneContainer && w.isShowing()) for (Component k : all(((RootPaneContainer) w).getRootPane())) if (k instanceof AbstractButton && k.isShowing() && String.valueOf(((AbstractButton) k).getText()).startsWith("Back to the game")) { System.out.println("pressing Back to the game"); ((AbstractButton) k).doClick(); return; } });
      Thread.sleep(2500);
    }
  }
  static void report(String where, GamePanel p) throws Exception {
    Thread.sleep(4000); back(p); reportPanel(where, p);
  }
  static void reportPanel(String where, GamePanel p) throws Exception {
    Robot r = new Robot();
    BoardCanvas bc = p.board();
    ccnue.engine.Game g = p.c.game();
    ccnue.engine.Piece unit = null; for (ccnue.engine.Piece x : g.pieces()) if (x.hex != null && !x.gone && !x.isLeader()) { unit = x; break; }
    if (unit != null) { final ccnue.engine.Piece u = unit; Point[] at = new Point[1];
      SwingUtilities.invokeAndWait(() -> { BoardCanvas bc2 = p.board(); System.out.println("board now " + (bc2 == bc) + " showing " + bc2.isShowing() + chain(bc2) + "; windows " + describeWindows()); java.awt.geom.Point2D c = bc.centre(u.hex); Point bp = bc2.getLocationOnScreen(); at[0] = new Point((int) (bp.x + bc.ox + c.getX() * bc.scale), (int) (bp.y + bc.oy + c.getY() * bc.scale)); });
      hover(r, at[0], where + " unit"); }
    back(p);
    Component hand = null; for (Component k : all(p)) if (k.getClass().getName().endsWith("HandBar") && k.isShowing()) hand = k;
    if (hand != null) { Point hp = hand.getLocationOnScreen(); hover(r, new Point(hp.x + 50, hp.y + hand.getHeight() / 2), where + " card"); }
    else System.out.println(where + " card: no hand shown");
  }
  static final Rectangle[] box = new Rectangle[1];
  static void hover(Robot r, Point at, String name) throws Exception {
    box[0] = null;
    SwingUtilities.invokeAndWait(Magnifier::hide);
    r.mouseMove(at.x - 40, at.y - 40); Thread.sleep(400); r.mouseMove(at.x, at.y); Thread.sleep(300); r.mouseMove(at.x + 2, at.y + 1); Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> {
      try {
        java.lang.reflect.Field fc = Magnifier.class.getDeclaredField("shownContent"); fc.setAccessible(true);
        java.lang.reflect.Field fp = Magnifier.class.getDeclaredField("popup"); fp.setAccessible(true);
        JComponent c = (JComponent) fc.get(null); Object pop = fp.get(null);
        if (c == null) { System.out.println(name + ": NO BOX"); return; }
        StringBuilder chain = new StringBuilder();
        for (Component k = c.getParent(); k != null; k = k.getParent()) { chain.append(" < ").append(k.getClass().getName().replace("javax.swing.", "").replace("java.awt.", "awt.")); if (k instanceof Window) break; }
        Rectangle b = new Rectangle(c.getLocationOnScreen(), c.getSize());
        System.out.println(name + ": popup " + (pop == null ? "?" : pop.getClass().getName()) + ", " + b.width + "x" + b.height + " at " + b.x + "," + b.y + "; in" + chain);
        box[0] = b;
      } catch (Exception e) { e.printStackTrace(System.out); }
    });
    if (box[0] != null) {
      Thread.sleep(500);
      java.awt.image.BufferedImage im = r.createScreenCapture(box[0]); int white = 0, n = im.getWidth() * im.getHeight();
      for (int yy = 0; yy < im.getHeight(); yy++) for (int xx = 0; xx < im.getWidth(); xx++) { int c = im.getRGB(xx, yy); if (((c >> 16) & 255) >= 250 && ((c >> 8) & 255) >= 250 && (c & 255) >= 250) white++; }
      int pc = 100 * white / Math.max(1, n);
      System.out.println(name + ": " + pc + "% white on screen -> " + (pc > 90 ? "WHITE" : "DRAWN"));
      javax.imageio.ImageIO.write(im, "png", new java.io.File(System.getProperty("hw.out", "/tmp") + "/" + name.replace(' ', '_') + ".png"));
    }
  }
  static String chain(Component c) { StringBuilder s = new StringBuilder(); for (Component k = c.getParent(); k != null; k = k.getParent()) s.append(" < ").append(k.getClass().getSimpleName()).append(k.isVisible() ? "" : "(hidden)"); return s.toString(); }
  static void shot(Window w, String f) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w.getWidth(), w.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB); w.paint(im.getGraphics()); javax.imageio.ImageIO.write(im, "png", new java.io.File(f)); } catch (Exception e) { e.printStackTrace(System.out); } });
  }
  static String describeWindows() { StringBuilder s = new StringBuilder(); for (Window w : Window.getWindows()) if (w.isVisible()) s.append(w.getClass().getSimpleName()).append(' ').append(w.getBounds()).append("; "); return s.toString(); }
  static String heavy(Container c) { List<String> l = new ArrayList<>(); for (Component k : all(c)) if (!k.isLightweight() && k.isVisible()) l.add(k.getClass().getName() + " " + k.getBounds()); return l.isEmpty() ? "none" : String.join(", ", l); }
  static List<Component> all(Container c) { List<Component> l = new ArrayList<>(); for (Component k : c.getComponents()) { l.add(k); if (k instanceof Container) l.addAll(all((Container) k)); } return l; }
}

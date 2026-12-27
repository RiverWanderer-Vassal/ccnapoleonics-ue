// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * The real game screen's hover boxes on a real screen (vassal-module-issues #179, #193: "Just big white boxes", Windows 11,
 * Vassal 3.8.4's Java 27). Opens Roliça in the game panel, moves the real mouse over a unit, an empty hex and the first card
 * in hand, captures each box and says how much of it is plain white. Run against a built module's classes and art (the
 * .vmod on the class path, its art/ extracted): .github/workflows/hover-windows.yml.
 * <pre>java -Dccnue.art=art -cp module.vmod:VASSAL/lib/* ccnue.ui.RealHoverCheck out-folder label</pre>
 * -Dhw.laf=system uses the system look (Windows' own, as Vassal does there).
 */
public final class RealHoverCheck {
  public static void main(String[] a) throws Exception {
    File out = new File(a.length > 0 ? a[0] : "hover-out"); out.mkdirs();
    String label = a.length > 1 ? a[1] : "real";
    if ("system".equals(System.getProperty("hw.laf"))) UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
    System.out.println(label + ": Java " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + "), "
        + System.getProperty("os.name") + ", look " + UIManager.getLookAndFeel().getName() + ", d3d=" + System.getProperty("sun.java2d.d3d", "-") + ", uiScale=" + System.getProperty("sun.java2d.uiScale", "-")
        + ", pipeline " + GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration().getClass().getSimpleName());
    Thread.setDefaultUncaughtExceptionHandler((t, e) -> { System.out.println("UNCAUGHT " + e); e.printStackTrace(System.out); });
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Game g = new Game(Scenario.parse(Scenario.ROLICA)); g.start();
    Standalone s = new Standalone(g);
    JFrame[] f = new JFrame[1];
    Rectangle scr = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
    SwingUtilities.invokeAndWait(() -> {
      f[0] = new JFrame("Roliça"); s.panel = new GamePanel(s); f[0].add(s.panel); s.panel.refresh();
      f[0].setBounds(scr); f[0].setVisible(true);
    });
    Thread.sleep(4000);
    Robot r = new Robot();
    BoardCanvas bc = find(f[0], BoardCanvas.class);
    int bad = 0, seen = 0;
    Piece unit = null; for (Piece p : g.pieces()) if (p.hex != null && p.type != null) { unit = p; break; }
    Board.Hex empty = null;
    outer: for (int c = 2; c < 20; c++) for (int rr = 2; rr < 8; rr++) { Board.Hex h = Board.hex(c, rr); if (h == null) continue; boolean taken = false; for (Piece p : g.pieces()) if (h.equals(p.hex)) taken = true; if (!taken) { empty = h; break outer; } }
    Object[][] spots = { {"unit", unit == null ? null : unit.hex}, {"terrain", empty} };
    for (Object[] sp : spots) {
      if (sp[1] == null) { System.out.println(label + " " + sp[0] + ": no hex found"); continue; }
      Point at = onScreen(bc, (Board.Hex) sp[1]);
      seen++; if (!hover(r, at, out, label, (String) sp[0])) bad++;
    }
    Component hand = null; for (Component k : all(f[0])) if (k.getClass().getName().endsWith("HandBar") && k.isShowing()) hand = k;
    if (hand != null) { Point hp = hand.getLocationOnScreen(); seen++; if (!hover(r, new Point(hp.x + 50, hp.y + hand.getHeight() / 2), out, label, "card")) bad++; }
    else System.out.println(label + " card: no hand shown");
    BufferedImage all = toRgb(r.createScreenCapture(scr)); ImageIO.write(all, "png", new File(out, label + "-screen.png"));
    SwingUtilities.invokeAndWait(() -> System.out.println(label + " " + Magnifier.debugLine().replace('\n', ' ')));
    System.out.println(label + ": " + seen + " hovers, " + (bad == 0 ? "ALL DRAWN" : bad + " WHITE OR MISSING"));
    System.exit(0);
  }
  static Point onScreen(BoardCanvas bc, Board.Hex h) throws Exception {
    Point[] p = new Point[1];
    SwingUtilities.invokeAndWait(() -> {
      java.awt.geom.Point2D c = bc.centre(h);
      Point bp = bc.getLocationOnScreen();
      p[0] = new Point((int) (bp.x + bc.ox + c.getX() * bc.scale), (int) (bp.y + bc.oy + c.getY() * bc.scale));
    });
    return p[0];
  }
  /** Moves the mouse there, waits for the box and measures it; false when it is white or never came. */
  static boolean hover(Robot r, Point at, File out, String label, String name) throws Exception {
    SwingUtilities.invokeAndWait(Magnifier::hide);
    r.mouseMove(at.x - 40, at.y - 40); Thread.sleep(400);
    r.mouseMove(at.x, at.y); Thread.sleep(300); r.mouseMove(at.x + 2, at.y + 1); Thread.sleep(1500);
    Rectangle[] box = new Rectangle[1]; String[] kind = new String[1];
    SwingUtilities.invokeAndWait(() -> {
      try {
        java.lang.reflect.Field fc = Magnifier.class.getDeclaredField("shownContent"); fc.setAccessible(true);
        JComponent c = (JComponent) fc.get(null);
        if (c == null || !c.isShowing()) return;
        box[0] = new Rectangle(c.getLocationOnScreen(), c.getSize());
        Window w = SwingUtilities.getWindowAncestor(c);
        kind[0] = w instanceof JFrame ? "in the window" : "own window " + (w == null ? "?" : w.getClass().getSimpleName());
        java.lang.reflect.Field fp = Magnifier.class.getDeclaredField("popup"); fp.setAccessible(true); Object pop = fp.get(null);
        kind[0] += ", " + (pop == null ? "no popup" : pop.getClass().getName().replace("javax.swing.PopupFactory$", "").replace("ccnue.ui.Magnifier$", ""));
      } catch (Exception e) { throw new RuntimeException(e); }
    });
    if (box[0] == null) { System.out.println(label + " " + name + ": NO BOX at " + at.x + "," + at.y); return false; }
    BufferedImage shot = toRgb(r.createScreenCapture(box[0]));
    ImageIO.write(shot, "png", new File(out, label + "-" + name + ".png"));
    int white = 0, n = 0;
    for (int y = 4; y < shot.getHeight() - 4; y++) for (int x = 4; x < shot.getWidth() - 4; x++) {
      int c = shot.getRGB(x, y); n++;
      if (((c >> 16) & 255) >= 250 && ((c >> 8) & 255) >= 250 && (c & 255) >= 250) white++;
    }
    int pct = n == 0 ? 0 : white * 100 / n;
    System.out.println(label + " " + name + ": " + (pct >= 80 ? "WHITE" : "drawn") + " (" + pct + "% white, " + box[0].width + "x" + box[0].height + ", " + kind[0] + ")");
    return pct < 80;
  }
  static java.util.List<Component> all(Container c) { java.util.List<Component> l = new java.util.ArrayList<>(); for (Component k : c.getComponents()) { l.add(k); if (k instanceof Container) l.addAll(all((Container) k)); } return l; }
  static <T> T find(Container c, Class<T> t) { for (Component k : all(c)) if (t.isInstance(k)) return t.cast(k); return null; }
  static BufferedImage toRgb(BufferedImage s) { BufferedImage o = new BufferedImage(s.getWidth(), s.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g = o.createGraphics(); g.drawImage(s, 0, 0, null); g.dispose(); return o; }
}

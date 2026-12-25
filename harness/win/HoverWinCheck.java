// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * Hover boxes on a real screen (vassal-module-issues #179, #193: "Just big white boxes" on Windows 11, Vassal 3.8.4, Java
 * 27). Shows each kind of hover box, in the window and past its edge (Swing then gives it its own window), captures the
 * screen and says how much of the box is plain white. Run by .github/workflows/hover-windows.yml on GitHub's Windows
 * machines with each Java; prints one line per box and writes the pictures to the folder given.
 * <pre>java -cp build/mod:VASSAL/lib/* ccnue.ui.HoverWinCheck out-folder label</pre>
 */
public final class HoverWinCheck {
  public static void main(String[] a) throws Exception {
    File out = new File(a.length > 0 ? a[0] : "hover-out"); out.mkdirs();
    String label = a.length > 1 ? a[1] : "run";
    System.out.println(label + ": Java " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + "), "
        + System.getProperty("os.name") + ", d3d=" + System.getProperty("sun.java2d.d3d", "-") + ", uiScale=" + System.getProperty("sun.java2d.uiScale", "-")
        + ", pipeline " + GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration().getClass().getSimpleName());
    Thread.setDefaultUncaughtExceptionHandler((t, e) -> { System.out.println("UNCAUGHT " + e); e.printStackTrace(System.out); });
    JFrame[] f = new JFrame[1];
    SwingUtilities.invokeAndWait(() -> {
      f[0] = new JFrame("hover check"); f[0].setBounds(0, 0, 700, 650);
      JPanel p = new JPanel(); p.setBackground(new Color(0x40, 0x60, 0x40)); f[0].setContentPane(p); f[0].setVisible(true);
    });
    // a small window of its own (a detached hand, a dialog): a hover box bigger than it gets a window of its own
    JDialog[] small = new JDialog[1];
    SwingUtilities.invokeAndWait(() -> {
      small[0] = new JDialog(f[0], "small", false); small[0].setBounds(720, 40, 220, 160);
      JPanel p = new JPanel(); p.setBackground(new Color(0x60, 0x40, 0x40)); small[0].setContentPane(p); small[0].setVisible(true);
    });
    Thread.sleep(1500);
    BufferedImage art = new BufferedImage(750, 1050, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = art.createGraphics();
    g.setPaint(new GradientPaint(0, 0, new Color(0x20, 0x30, 0x80), 750, 1050, new Color(0x80, 0x20, 0x20))); g.fillRect(0, 0, 750, 1050);
    g.setColor(Color.YELLOW); g.setFont(new Font(Font.SERIF, Font.BOLD, 90)); g.drawString("CARD", 200, 500); g.dispose();
    String html = "<html><body style='width:280px'><b>Line Infantry</b><br>Moves 1 hex, or 1 and battles.<br>Battles 4 dice at range 1.</body></html>";
    Object[][] kinds = {
      {"card", (java.util.function.Supplier<JComponent>) () -> Magnifier.card(art, 220)},
      {"card-plain", (java.util.function.Supplier<JComponent>) () -> Magnifier.frame(new JLabel(new ImageIcon(art.getScaledInstance(220, 308, Image.SCALE_SMOOTH))))},
      {"card-buffered", (java.util.function.Supplier<JComponent>) () -> Magnifier.frame(new JLabel(new ImageIcon(drawn(art, 220, 308))))},
      {"text", (java.util.function.Supplier<JComponent>) () -> Magnifier.piece(null, null, html)},
      {"label", (java.util.function.Supplier<JComponent>) () -> Magnifier.frame(new JLabel("Just text in a hover box"))},
    };
    int bad = 0;
    for (Object[] k : kinds) {
      for (String where : new String[] {"inside", "own-window"}) {
        @SuppressWarnings("unchecked") java.util.function.Supplier<JComponent> mk = (java.util.function.Supplier<JComponent>) k[1];
        boolean in = where.equals("inside");
        Point at = in ? new Point(60, 80) : new Point(740, 60);
        String name = k[0] + "-" + where;
        SwingUtilities.invokeAndWait(() -> Magnifier.show(in ? f[0].getContentPane() : small[0].getContentPane(), name, mk.get(), at));
        Thread.sleep(1200);
        Rectangle[] r = new Rectangle[1]; String[] kind = new String[1];
        SwingUtilities.invokeAndWait(() -> {
          try {
            java.lang.reflect.Field fc = Magnifier.class.getDeclaredField("shownContent"); fc.setAccessible(true);
            JComponent c = (JComponent) fc.get(null);
            r[0] = new Rectangle(c.getLocationOnScreen(), c.getSize());
            Window w = SwingUtilities.getWindowAncestor(c);
            kind[0] = w == f[0] ? "in the window" : "own window " + (w == null ? "?" : w.getClass().getSimpleName());
          } catch (Exception e) { throw new RuntimeException(e); }
        });
        Robot rb = new Robot();
        BufferedImage shot = toRgb(rb.createScreenCapture(r[0]));
        ImageIO.write(shot, "png", new File(out, label + "-" + name + ".png"));
        int white = 0, n = 0;
        // the box inside its 3 px border
        for (int y = 4; y < shot.getHeight() - 4; y++) for (int x = 4; x < shot.getWidth() - 4; x++) {
          int c = shot.getRGB(x, y); n++;
          if (((c >> 16) & 255) >= 250 && ((c >> 8) & 255) >= 250 && (c & 255) >= 250) white++;
        }
        int pct = n == 0 ? 0 : white * 100 / n;
        boolean blank = pct >= 80;
        if (blank) bad++;
        System.out.println(label + " " + name + ": " + (blank ? "WHITE" : "drawn") + " (" + pct + "% white, " + r[0].width + "x" + r[0].height + ", " + kind[0] + ")");
        SwingUtilities.invokeAndWait(Magnifier::hide);
        Thread.sleep(300);
      }
    }
    SwingUtilities.invokeAndWait(() -> System.out.println(label + " " + Magnifier.debugLine().replace('\n', ' ')));
    System.out.println(label + ": " + (bad == 0 ? "ALL DRAWN" : bad + " WHITE"));
    System.exit(0);
  }
  static BufferedImage drawn(BufferedImage s, int w, int h) {
    BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = o.createGraphics(); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.drawImage(s, 0, 0, w, h, null); g.dispose(); return o;
  }
  static BufferedImage toRgb(BufferedImage s) {
    BufferedImage o = new BufferedImage(s.getWidth(), s.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = o.createGraphics(); g.drawImage(s, 0, 0, null); g.dispose(); return o;
  }
}

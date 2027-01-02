// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** Rendered check of the hand strip in every layout (core HandStrip; Mark, 1 Jan 2027): every card and the detach button
 *  on the strip, at several window sizes. Pictures to the folder given (optional).
 *  xvfb-run java -cp "build/mod:$V/*:out" ccnue.ui.HandStripCheck [outDir] */
public final class HandStripCheck {
  static int fails, checks;
  static void check(String what, boolean ok) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : null; if (out != null) new File(out).mkdirs();
    SwingUtilities.invokeAndWait(() -> Standalone.setArt(System.getProperty("ccnue.art", "art")));
    java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").clear();
    java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").putBoolean("hand.detached", false); java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").putBoolean("hand.outDefault", true);   // the docked layouts (the window is the default since core v0.248.0)
    List<String> h = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/MD15-Paul-26113001.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) h.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MD15")) sc = Scenario.parse(t);
    Game g = Game.replay(sc, h.subList(0, 6));
    Standalone[] s = { null }; JFrame[] f = { null };
    SwingUtilities.invokeAndWait(() -> { s[0] = new Standalone(g); s[0].panel = new GamePanel(s[0]); s[0].panel.tourStep = -1; s[0].panel.tourShown = true;
      f[0] = new JFrame(); f[0].setContentPane(s[0].panel); f[0].setBounds(0, 0, 1440, 875); f[0].setVisible(true); s[0].panel.refresh(); });
    GamePanel p = s[0].panel;
    for (Dimension size : new Dimension[] { new Dimension(1440, 875), new Dimension(1024, 700), new Dimension(2560, 1400) })
      for (String layout : new String[] { "BAND", "ROWS", "COLUMN" }) {
        SwingUtilities.invokeAndWait(() -> { f[0].setSize(size); ViewOptions.setHandLayout(layout); p.refresh(); p.placeHands(); p.revalidate(); });
        Thread.sleep(500);
        SwingUtilities.invokeAndWait(() -> {
          BufferedImage im = new BufferedImage(p.getWidth(), p.getHeight(), BufferedImage.TYPE_INT_RGB);
          Graphics2D gr = im.createGraphics(); p.paintAll(gr); gr.dispose();
          String tag = layout + "-" + size.width + "x" + size.height;
          if (out != null) try { javax.imageio.ImageIO.write(im, "png", new File(out, tag + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
          for (GamePanel.HandBar b : new GamePanel.HandBar[] { p.hand, p.bandHand, p.rowTop, p.rowBottom }) {
            if (!b.isShowing() || b.strip == null) continue;
            check(tag + " role " + b.role + ": " + b.strip.problems(), b.strip.problems().isEmpty());
            if (b.detachRect != null) check(tag + " role " + b.role + " button on the strip", new Rectangle(0, 0, b.getWidth(), b.getHeight()).contains(b.detachRect));
            for (Rectangle r : b.rects) check(tag + " role " + b.role + " card drawn off the strip " + r, r.x >= 0 && r.getMaxX() <= b.getWidth() + 8 && r.y >= 0 && r.getMaxY() <= b.getHeight());
          }
          if ("BAND".equals(layout)) check(tag + " the band's hand has its button", p.bandHand.detachRect != null);
          if ("COLUMN".equals(layout)) check(tag + " the column's button", p.hand.detachRect != null && new Rectangle(0, 0, p.hand.getWidth(), p.hand.getHeight()).contains(p.hand.detachRect));
        });
      }
    SwingUtilities.invokeAndWait(() -> { f[0].setSize(1440, 875); ViewOptions.setHandLayout("BAND"); p.handWin.open(); });
    Thread.sleep(1200);
    SwingUtilities.invokeAndWait(() -> {
      GamePanel.HandBar b = p.handWin.bar;
      check("window: " + (b == null ? "no bar" : b.strip == null ? "no strip" : b.strip.problems()), b != null && b.strip != null && b.strip.problems().isEmpty());
      if (out != null && b != null) try { BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D gr = im.createGraphics(); b.paintAll(gr); gr.dispose(); javax.imageio.ImageIO.write(im, "png", new File(out, "WINDOW.png")); } catch (Exception e) { throw new RuntimeException(e); }
      p.handWin.close();
    });
    System.out.println(checks + " checks");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}

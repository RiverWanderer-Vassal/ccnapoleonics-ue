// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import javax.swing.*;

/** The exit hexes marked on the battlefield (P406 Halle, Mark, 3 Dec 2026: all four, not one end of the run), from each
 *  side's seat, with the hover card's exit line printed.
 *  bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/ExitHexShot.java
 *  xvfb-run -a java -cp "build/mod:$V/*" ccnue.ui.ExitHexShot <out> [P406 ...] */
public final class ExitHexShot {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    List<String> codes = a.length > 1 ? Arrays.asList(a).subList(1, a.length) : Arrays.asList("P406");
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, false);
    for (String code : codes) {
      String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) text = t;
      Game g = new Game(Scenario.parse(text), new Random(1)); g.start(Collections.emptySet());
      Map<Board.Hex, ccue.engine.Side> ex = BoardCanvas.exitHexes(g);
      System.out.println(code + " exit hexes: " + ex);
      for (Board.Hex h : ex.keySet()) { String card = MiniAid.terrain(g, h); int i = card.indexOf("Exit:"); System.out.println("  hover: " + (i < 0 ? "MISSING" : card.substring(i, Math.min(card.length(), i + 120)).replaceAll("<[^>]*>", ""))); break; }
      Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
      for (boolean flip : new boolean[] { false, true }) {
        Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1];
        SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); s.panel = p[0]; JFrame f = new JFrame(); f.add(p[0]); f.setSize(1440, 875); f.setVisible(true); p[0].refresh(); });
        Thread.sleep(1200);
        BoardCanvas b = p[0].board;
        SwingUtilities.invokeAndWait(() -> { b.flipped = flip; b.repaint(); });
        Thread.sleep(400);
        BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(() -> { java.awt.Graphics2D g2 = im.createGraphics(); b.paint(g2); });
        javax.imageio.ImageIO.write(im, "png", new File(out + "/" + code + (flip ? "-flipped" : "") + ".png"));
      }
    }
    System.exit(0);
  }
}

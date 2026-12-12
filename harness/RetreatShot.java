// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/** A picture of a flags question's lit end hexes (point-and-click retreats).
 *  xvfb-run java -cp "build/mod:$V/*" ccnue.ui.RetreatShot <fixture> <code> <step> <hover hex c,r> <out.png> */
public final class RetreatShot {
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> Standalone.setArt(System.getProperty("ccnue.art", "art")));
    List<String> h = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/" + a[0] + ".hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) h.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(a[1])) sc = Scenario.parse(t);
    Game x = Game.replay(sc, h.subList(0, Integer.parseInt(a[2])));
    SectionOnCardCheck.Panelled[] p = { null };
    SwingUtilities.invokeAndWait(() -> p[0] = new SectionOnCardCheck.Panelled(x));
    Map<Hex, Object[]> m = RetreatClickCheck.ends(p[0]);
    System.out.println("ends " + m.keySet());
    SwingUtilities.invokeAndWait(() -> {
      try {
        BoardCanvas b = p[0].s.panel.board; b.hover = Board.parse(a[3]);
        p[0].s.panel.refresh(); PromptShot.lay(p[0].s.panel);
        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(p[0].s.panel.getWidth() * 2, p[0].s.panel.getHeight() * 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = im.createGraphics(); g.scale(2, 2); p[0].s.panel.printAll(g); g.dispose();
        javax.imageio.ImageIO.write(im, "png", new java.io.File(a[4]));
      } catch (Exception e) { e.printStackTrace(); }
    });
    System.exit(0);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.swing.*;

/**
 * No empty band under the scenario browser's buttons (Mark, 23 Dec 2026: "why all the unused space at the bottom of the
 * centre part??"; again 30 Dec 2026 on Ancients, now core BrowserColumn). The buttons under the map wrap onto as many rows as their width needs, but the browser asked for that
 * height before it gave them their new width, so a window that opened narrow and then grew kept the narrow rows' height
 * as empty space, taken from the battle's details above. This opens the browser narrow, grows it to the laptop, desktop
 * and back, and fails when the buttons' strip is taller than its rows at its width; it saves a picture of each size.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/BrowserGapCheck.java
 *   xvfb-run -a -s "-screen 0 2000x1300x24" java -cp "/tmp/h:build/mod:$V/*" ccnue.ui.BrowserGapCheck <outdir> art B001
 */
public final class BrowserGapCheck {
  static ScenarioBrowser b; static JFrame f; static int bad;
  public static void main(String[] a) throws Exception {
    { java.lang.reflect.Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, a[1]); }
    String out = a[0]; new File(out).mkdirs();
    SwingUtilities.invokeAndWait(() -> {
      b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "shot", (x, y) -> {});
      f = new JFrame("main"); f.setContentPane(b); f.setBounds(0, 0, 1000, 875); f.setVisible(true);
      Scenario s = null; for (Scenario x : b.all) if (a[2].equals(x.code)) s = x; b.select(s);
    });
    Thread.sleep(1500);
    int[][] sizes = { { 1283, 760 }, { 1000, 875 }, { 1440, 875 }, { 1920, 1200 }, { 1100, 1000 }, { 1440, 875 } };
    for (int[] sz : sizes) {
      SwingUtilities.invokeAndWait(() -> { f.setSize(sz[0], sz[1]); f.validate(); });
      Thread.sleep(1200);
      SwingUtilities.invokeAndWait(() -> {
        int need = ccue.ui.BrowserColumn.wrapHeight(b.ob, b.ob.getWidth()), have = b.ob.getHeight();
        for (Component k : b.ob.getParent().getComponents()) if (k != b.ob && k.isVisible() && k.getY() == b.ob.getY()) need = Math.max(need, k.getPreferredSize().height);   // the page buttons beside them
        int spare = have - need;
        System.out.println("CHECK " + sz[0] + "x" + sz[1] + ": button strip " + have + " px, its rows need " + need + " px, details " + b.details.getParent().getHeight() + " px" + (spare > 2 ? "  FAIL" : "  OK"));
        if (spare > 2) bad++;
        BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = im.createGraphics(); b.paint(g); g.dispose();
        try { javax.imageio.ImageIO.write(im, "png", new File(out, "browser-" + sz[0] + "x" + sz[1] + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
      });
    }
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }
}

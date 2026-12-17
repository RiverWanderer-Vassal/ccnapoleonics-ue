// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * The line of sight is drawn uppermost (core standard "The line of sight on top", Mark, 17 Dec 2026: "LoS label and
 * indication line / arrows should always be uppermost"). For each scenario, a thread is drawn along the row of the
 * player's own units nearest the player, from one unit to another three or more hexes along, so the line, its end
 * marks and its label pass over standing blocks; saves &lt;out&gt;/los_&lt;code&gt;_{flat,tilt}.png and checks that the
 * line's colour is seen on every hex in between that holds a unit (tilted, the blocks used to hide it).
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/LosOnTopShot.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.LosOnTopShot out B001 B002
 */
public final class LosOnTopShot {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    int w = 1440, h = 875, fails = 0;
    for (int i = 1; i < a.length; i++) {
      Game g = new Game(Scenario.parse(texts.get(a[i])), new Random(3)); g.start();
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
      GamePanel p = s.panel; p.refresh(); p.setSize(w, h); Standalone.layout(p);
      BoardCanvas b = p.board;
      // the row with the most units, the lowest such row (nearest the player), from its first unit to the furthest along
      Map<Integer, java.util.List<Hex>> rows = new TreeMap<>();
      for (Hex hx : g.board.allHexes()) if (g.unitAt(hx) != null) rows.computeIfAbsent(hx.r, k -> new ArrayList<>()).add(hx);
      java.util.List<Hex> best = null;
      for (java.util.List<Hex> r : rows.values()) if (best == null || r.size() >= best.size()) best = r;
      Collections.sort(best);
      Hex from = best.get(0), to = best.get(best.size() - 1);
      for (Hex hx : best) if (Board.distance(from, hx) >= 3) { to = hx; break; }
      for (String mode : new String[] { "flat", "tilt" }) {
        ViewOptions.setQuiet(ViewOptions.Opt.TILT, mode.equals("tilt"));
        b.userZoom = mode.equals("tilt") ? 2.0 : 1.6; b.panX = b.panY = 0; b.layoutView();
        java.awt.geom.Point2D c = b.toScreen((b.centre(from).getX() + b.centre(to).getX()) / 2, b.centre(from).getY());
        b.panX += b.getWidth() / 2.0 - c.getX(); b.panY += b.getHeight() / 2.0 - c.getY(); b.layoutView();
        b.los = new LosThread<>(from); b.los.to = to;
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = im.createGraphics(); p.printAll(gr); gr.dispose();
        for (int k = 0; k < 50 && mode.equals("tilt"); k++) { Thread.sleep(20); javax.swing.SwingUtilities.invokeAndWait(() -> { }); }
        gr = im.createGraphics(); p.printAll(gr); gr.dispose();
        ImageIO.write(im, "png", new File(out, "los_" + a[i] + "_" + mode + ".png"));
        // the battlefield alone, to check the line on each unit's hex between the ends
        BufferedImage bi = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D bg = bi.createGraphics(); b.paintComponent(bg); bg.dispose();
        int seen = 0, tried = 0;
        for (Hex hx : best) {
          if (hx.equals(from) || hx.equals(to) || hx.c < Math.min(from.c, to.c) || hx.c > Math.max(from.c, to.c)) continue;
          tried++;
          java.awt.geom.Point2D cc = b.centre(hx), sp = b.toScreen(cc.getX(), cc.getY());
          boolean ok = false;
          for (int dy = -6; dy <= 6 && !ok; dy++) for (int dx = -6; dx <= 6 && !ok; dx++) {
            int x = (int) Math.round(sp.getX()) + dx, y = (int) Math.round(sp.getY()) + dy;
            if (x < 0 || y < 0 || x >= bi.getWidth() || y >= bi.getHeight()) continue;
            Color px = new Color(bi.getRGB(x, y));
            if (near(px, LosThread.CLEAR) || near(px, LosThread.BLOCKED)) ok = true;
          }
          if (ok) seen++;
        }
        boolean pass = seen == tried;
        if (!pass) fails++;
        System.out.printf("%s %-5s %s -> %s: line seen on %d of %d units' hexes between %s%n", a[i], mode, from, to, seen, tried, pass ? "OK" : "FAIL");
      }
    }
    System.out.println(fails == 0 ? "ALL OK" : "FAILURES " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }
  static boolean near(Color a, Color b) { return Math.abs(a.getRed() - b.getRed()) + Math.abs(a.getGreen() - b.getGreen()) + Math.abs(a.getBlue() - b.getBlue()) < 30; }
}

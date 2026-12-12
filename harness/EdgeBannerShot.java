// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import javax.swing.*;

/** The Victory Banners along the board's edges, beside the blocks on the battlefield.
 *  xvfb-run -a java -cp "build/mod:/tmp/et:$V/*:out" ccnue.ui.EdgeBannerShot <out> */
public final class EdgeBannerShot {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, false); ViewOptions.setQuiet(ViewOptions.Opt.LABELS, false);
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B001")) text = t;
    Game g = null;
    for (int seed = 1; seed < 80; seed++) {
      Game t = new Game(Scenario.parse(text), new Random(seed)); t.start(Collections.emptySet());
      HeuristicBot bot = new HeuristicBot(); Random r = new Random(seed);
      for (int i = 0; i < 6000 && t.phase() != Game.Phase.OVER; i++) {
        if (t.bannerTrack(ccue.engine.Side.TOP).stream().anyMatch(m -> "LDR".equals(m.unit)) || t.bannerTrack(ccue.engine.Side.BOTTOM).stream().anyMatch(m -> "LDR".equals(m.unit))) break;
        try { t.apply(bot.choose(t, r)); } catch (RuntimeException e) { RandomPlayer.step(t, r); }
      }
      if (t.phase() != Game.Phase.OVER) { g = t; System.out.println("seed " + seed); break; }
    }
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1];
    SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); s.panel = p[0]; JFrame f = new JFrame(); f.add(p[0]); f.setSize(1440, 875); f.setVisible(true); p[0].refresh(); });
    Thread.sleep(1500);
    JComponent b = p[0].board();
    BufferedImage im = new BufferedImage(b.getWidth() * 2, b.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> { java.awt.Graphics2D g2 = im.createGraphics(); g2.scale(2, 2); b.paint(g2); });
    javax.imageio.ImageIO.write(im, "png", new File(out + "/edge.png"));
    System.out.println("LDR " + g.bannerTrack(ccue.engine.Side.TOP).stream().anyMatch(m -> "LDR".equals(m.unit)) + "/" + g.bannerTrack(ccue.engine.Side.BOTTOM).stream().anyMatch(m -> "LDR".equals(m.unit)) + " banners " + g.bannerTrack(ccue.engine.Side.TOP).size() + "/" + g.bannerTrack(ccue.engine.Side.BOTTOM).size());
    System.exit(0);
  }
}

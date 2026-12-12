// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import javax.swing.*;

/** Battle close-up (Mark, 15 Nov 2026): blocks display with the close-up on; an attack zooms in, draws figures with the
 *  fire animated, then the view goes back.  xvfb-run -a java -cp "build/mod:/tmp/et:$V/*:out" ccnue.ui.CloseUpCheck <out> */
public final class CloseUpCheck {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, false); ViewOptions.setQuiet(ViewOptions.Opt.LABELS, false);
    if (System.getProperty("cufigures") != null) ViewOptions.setQuiet(ViewOptions.Opt.CLOSEUP_FIGURES, !"0".equals(System.getProperty("cufigures")));   // -Dcufigures=0: the close-up keeps the blocks
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, true);
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MB02")) text = t;
    Game g = new Game(Scenario.parse(text), new Random(4)); g.start(Collections.emptySet());
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(4);
    // up to the next attack: a combat decision with a target offered
    for (int i = 0; i < 3000 && !(g.decision() != null && g.decision().kind == Decision.Kind.COMBAT && g.rolls.size() > 2); i++) { try { g.apply(bot.choose(g, r)); } catch (RuntimeException e) { RandomPlayer.step(g, r); } }
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1]; JFrame[] f = new JFrame[1];
    SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); s.panel = p[0]; f[0] = new JFrame(); f[0].add(p[0]); f[0].setSize(1440, 875); f[0].setVisible(true); p[0].refresh(); });
    Thread.sleep(1500); shot(p[0].board(), out + "/0_before.png");
    BoardCanvas b = p[0].board(); double z0 = b.userZoom;
    int rolls = g.rolls.size();
    for (int i = 0; i < 20 && g.rolls.size() == rolls; i++) { ccnue.engine.Action x = bot.choose(g, r); SwingUtilities.invokeAndWait(() -> { s.act(x); p[0].refresh(); }); }
    System.out.println("CHECK attack: " + g.rolls.get(g.rolls.size() - 1).title.key);
    Thread.sleep(500); System.out.println("CHECK zooming in: phase " + b.cuPhase() + ", figures " + b.figures());
    Thread.sleep(250); shot(b, out + "/1_fire.png"); System.out.println("CHECK in: zoom " + String.format("%.2f", b.userZoom) + " (was " + z0 + "), phase " + b.cuPhase());
    Thread.sleep(1200); shot(b, out + "/2_hits.png");
    long t0 = System.currentTimeMillis(); while (b.cuPhase() != 0 && System.currentTimeMillis() - t0 < 15000) Thread.sleep(100);
    Thread.sleep(300); shot(b, out + "/3_after.png");
    System.out.println("CHECK back: phase " + b.cuPhase() + ", zoom " + b.userZoom + ", figures " + b.figures() + " after " + (System.currentTimeMillis() - t0) + " ms");
    System.exit(0);
  }
  static void shot(JComponent c, String f) throws Exception {
    BufferedImage im = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> c.paint(im.getGraphics()));
    javax.imageio.ImageIO.write(im, "png", new File(f));
  }
}

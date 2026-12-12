// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import javax.swing.*;

/** Undo and Redo: the pair drawn, and their hovers.  xvfb-run -a java -cp "build/mod:/tmp/et:$V/*:out" ccnue.ui.UndoButtonsShot <out> */
public final class UndoButtonsShot {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MB02")) text = t;
    Game g = new Game(Scenario.parse(text), new Random(4)); g.start(Collections.emptySet());
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(4);
    for (int i = 0; i < 6; i++) g.apply(bot.choose(g, r));
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1];
    SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); s.panel = p[0]; JFrame f = new JFrame(); f.add(p[0]); f.setSize(1440, 875); f.setVisible(true); p[0].refresh(); });
    Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> p[0].refresh());
    JComponent box = (JComponent) p[0].undo.getParent().getParent();
    BufferedImage im = new BufferedImage(box.getWidth() * 2, box.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> { java.awt.Graphics2D g2 = im.createGraphics(); g2.scale(2, 2); box.paint(g2); });
    javax.imageio.ImageIO.write(im, "png", new File(out + "/buttons.png"));
    System.out.println("UNDO size " + p[0].undo.getSize() + " REDO size " + p[0].redo.getSize());
    System.out.println("UNDO tip " + p[0].undo.getToolTipText());
    System.out.println("REDO tip " + p[0].redo.getToolTipText());
    System.exit(0);
  }
}

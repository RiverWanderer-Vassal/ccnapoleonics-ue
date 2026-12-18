// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/** Every terrain's hover card (one hex each, across the built-in scenarios), drawn to PNGs with their sizes (Mark, 14 Nov
 *  2026: "wrap text more efficiently"). Run from the repo root (art/):  java -cp "build/mod:$V/*:out" ccnue.ui.TerrainCardShots <out> */
public final class TerrainCardShots {
  public static void main(String[] a) throws Exception {
    java.lang.reflect.Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    new File(a[0]).mkdirs();
    Map<String, int[]> sizes = new TreeMap<>();
    for (String text : Scenario.builtIn()) {
      Game g; try { g = new Game(Scenario.parse(text), new Random(1)); } catch (RuntimeException x) { continue; }
      java.lang.reflect.Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
      Standalone s = k.newInstance(g); GamePanel p = new GamePanel(s);
      java.lang.reflect.Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(s, p);
      BoardCanvas bc = p.board();
      for (Board.Hex h : g.board.allHexes()) {
        boolean fw = g.board.hasFieldWorks(h), occupied = g.unitAt(h) != null || g.leaderAt(h) != null;
        if (occupied && !fw) continue;
        // Field Works hexes too, with a unit on them or not (Mark, 18 Dec 2026: the card showed no Field Works tile)
        String t = String.valueOf(g.board.terrain(h)) + (fw ? "_FW" + (occupied ? "_unit" : "") : "");
        if (sizes.containsKey(t) || t.equals("CLEAR")) continue;
        JComponent c = bc.hoverCard(h, false); if (c == null) continue;
        Dimension d = c.getPreferredSize(); c.setSize(d); lay(c);
        BufferedImage im = new BufferedImage(d.width, d.height, BufferedImage.TYPE_INT_RGB); Graphics2D gr = im.createGraphics(); c.printAll(gr); gr.dispose();
        ImageIO.write(im, "png", new File(a[0], t + ".png"));
        sizes.put(t, new int[] { d.width, d.height });
      }
    }
    for (Map.Entry<String, int[]> x : sizes.entrySet()) System.out.println(x.getKey() + " " + x.getValue()[0] + "x" + x.getValue()[1]);
    System.exit(0);
  }
  static void lay(Container c) { c.doLayout(); for (Component k : c.getComponents()) if (k instanceof Container) lay((Container) k); }
}

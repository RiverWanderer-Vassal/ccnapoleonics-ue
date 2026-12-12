// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/** Bailén's Swiss (Mark, 15 Nov 2026): the Spanish Swiss on brown Portuguese blocks with a Portuguese leader, the French
 *  Swiss on British ones. Hover cards of both and the battlefield, to PNGs.  java -cp "build/mod:$V/*:out" ccnue.ui.SwissShots <out> */
public final class SwissShots {
  public static void main(String[] a) throws Exception {
    java.lang.reflect.Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    new File(a[0]).mkdirs();
    Game g = new Game(Scenario.parse(new String(Files.readAllBytes(Paths.get("engine/src/ccnue/scenarios/S101.txt")), "UTF-8")), new Random(1));
    java.lang.reflect.Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel p = new GamePanel(s);
    java.lang.reflect.Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(s, p);
    for (String hx : new String[] { "4,3", "3,3", "5,7", "3,7" }) {
      JComponent c = p.board().hoverCard(Board.parse(hx), false);
      Dimension d = c.getPreferredSize(); c.setSize(d); lay(c);
      BufferedImage im = new BufferedImage(d.width, d.height, BufferedImage.TYPE_INT_RGB); Graphics2D gr = im.createGraphics(); c.printAll(gr); gr.dispose();
      ImageIO.write(im, "png", new File(a[0], "card_" + hx.replace(',', '_') + ".png"));
      Piece u = g.unitAt(Board.parse(hx)), l = g.leaderAt(Board.parse(hx));
      System.out.println(hx + ": " + (u == null ? null : u.nation + " " + u.type.code + " drawn as " + BoardCanvas.blockNation(u) + " (" + BoardCanvas.artName(u) + ")") + (l == null ? "" : ", leader " + l.nation));
    }
    java.lang.reflect.Method snap = Standalone.class.getDeclaredMethod("snap", Standalone.class, String.class); snap.setAccessible(true);
    snap.invoke(null, s, a[0] + "/board.png");
    System.exit(0);
  }
  static void lay(Container c) { c.doLayout(); for (Component k : c.getComponents()) if (k instanceof Container) lay((Container) k); }
}

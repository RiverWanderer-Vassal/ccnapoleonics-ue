// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccnue.engine.*;
import ccnue.ui.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;
public class AidShot {
  public static void main(String[] a) throws Exception {
    java.lang.reflect.Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(1)); g.start(Collections.singleton("GRAND_BATTERY"));
    java.lang.reflect.Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g);
    GamePanel p = new GamePanel(s);
    java.lang.reflect.Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(s, p);
    java.lang.reflect.Field ts = GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true);
    p.refresh(); ts.setInt(p, -1);
    java.lang.reflect.Field af = BoardCanvas.class.getDeclaredField("aids"); af.setAccessible(true);
    @SuppressWarnings("unchecked") Set<Integer> aids = (Set<Integer>) af.get(p.board());
    aids.add(g.unitAt(Board.parse("5,2")).id); aids.add(g.unitAt(Board.parse("7,6")).id);
    java.lang.reflect.Method snap = Standalone.class.getDeclaredMethod("snap", Standalone.class, String.class); snap.setAccessible(true);
    snap.invoke(null, s, "shots/aids.png");
    ScenarioBrowser b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "6.0.0a10", (x, y) -> {});
    b.setSize(960, 640); lay(b);
    BufferedImage im = new BufferedImage(960, 640, BufferedImage.TYPE_INT_RGB); Graphics2D gr = im.createGraphics(); b.printAll(gr); gr.dispose();
    ImageIO.write(im, "png", new File("shots/browser.png"));
    System.exit(0);
  }
  static void lay(Container c) { c.doLayout(); for (Component k : c.getComponents()) if (k instanceof Container) lay((Container) k); }
}

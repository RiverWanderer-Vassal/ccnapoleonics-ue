// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccnue.engine.*;
import ccnue.ui.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.*;

public class HoverShot {
  public static void main(String[] a) throws Exception {
    Standalone.main(new String[0]);
    Thread.sleep(3000);
    Robot r = new Robot();
    Frame f = null; for (Frame fr : Frame.getFrames()) if (fr.isVisible()) f = fr;
    Point o = f.getLocationOnScreen();
    // find the board canvas and hover Wellesley's hex (6,1)
    BoardCanvas bc = find(f, BoardCanvas.class);
    Point bp = bc.getLocationOnScreen();
    java.lang.reflect.Method cm = BoardCanvas.class.getDeclaredMethod("centre", Board.Hex.class); cm.setAccessible(true);
    java.awt.geom.Point2D c = (java.awt.geom.Point2D) cm.invoke(bc, Board.hex(6, 1));
    double sc = (double) get(bc, "scale"), ox = (double) get(bc, "ox"), oy = (double) get(bc, "oy");
    r.mouseMove((int) (bp.x + ox + c.getX() * sc), (int) (bp.y + oy + c.getY() * sc)); Thread.sleep(300);
    r.mouseMove((int) (bp.x + ox + c.getX() * sc) + 3, (int) (bp.y + oy + c.getY() * sc) + 2); Thread.sleep(1200);
    shot(r, "shots/hover_unit.png");
    // hover the first card in hand
    Component hand = null; for (Component k : all(f)) if (k.getClass().getName().endsWith("HandBar")) hand = k;
    Point hp = hand.getLocationOnScreen();
    r.mouseMove(hp.x + 50, hp.y + 80); Thread.sleep(300); r.mouseMove(hp.x + 52, hp.y + 82); Thread.sleep(900);
    shot(r, "shots/hover_card.png");
    System.exit(0);
  }
  static Object get(Object o, String n) throws Exception { java.lang.reflect.Field fl = o.getClass().getDeclaredField(n); fl.setAccessible(true); return fl.get(o); }
  static java.util.List<Component> all(Container c) { java.util.List<Component> l = new java.util.ArrayList<>(); for (Component k : c.getComponents()) { l.add(k); if (k instanceof Container) l.addAll(all((Container) k)); } return l; }
  static <T> T find(Container c, Class<T> t) { for (Component k : all(c)) if (t.isInstance(k)) return t.cast(k); return null; }
  static void shot(Robot r, String f) throws Exception { BufferedImage im = r.createScreenCapture(new Rectangle(0, 0, 1600, 1000)); ImageIO.write(im, "png", new File(f)); }
}

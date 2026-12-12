// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccnue.engine.*;
import ccnue.ui.*;
import java.util.Random;
public class TourShot {
  public static void main(String[] a) throws Exception {
    java.lang.reflect.Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(1)); g.start();
    java.lang.reflect.Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g);
    GamePanel p = new GamePanel(s);
    java.lang.reflect.Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(s, p);
    java.lang.reflect.Method snap = Standalone.class.getDeclaredMethod("snap", Standalone.class, String.class); snap.setAccessible(true);
    p.refresh();
    java.lang.reflect.Field ts = GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true);
    for (int i : new int[] {0, 3, 4}) { ts.setInt(p, i); p.refresh(); snap.invoke(null, s, "shots/tour" + (i + 1) + ".png"); }
  }
}

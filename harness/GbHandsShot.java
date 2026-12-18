// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.ui.*;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
/**
 * Grand Battle hands on the side bars and the Classic Vassal column (Mark, 18 Dec 2026: "In Grand Battle, the tactician
 * card count is amalgamated and there no indication at all of the Command size for the Corps Commanders"): a GB01 game
 * with eight players played at random into its third turn, then the panel in the UE look and the Classic Vassal look at
 * 1440x875, and each commander's counts printed. Run after tools/dev_build.sh, from the repo root with art/ in place:
 *   javac -cp "build/mod:$V/*" -d /tmp/gs harness/GbHandsShot.java
 *   xvfb-run -a java -cp "/tmp/gs:build/mod:$V/*" GbHandsShot shots [seed]
 */
public class GbHandsShot {
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : "shots"; new File(out).mkdirs();
    long seed = a.length > 1 ? Long.parseLong(a[1]) : 1;
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("GB01")) text = t;
    Game g = new Game(Scenario.parse(text), new Random(seed));
    g.start(new HashSet<>(Arrays.asList("DECK:GMT90", "PLAYERS:8")));
    Random r = new Random(seed);
    for (int i = 0; i < 4000 && g.turnNumber() < 3 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
    for (Side s : Side.values()) {
      StringBuilder b = new StringBuilder(s + ": CIC cmd " + g.hand(s).size());
      for (String x : g.corpsSeats()) b.append("  ").append(x).append(" cmd ").append(g.corpsHandShown(s, x)).append(" tac ").append(g.tacticianHand(s, x).size());
      b.append("  (side tac total ").append(g.tacticianHand(s).size()).append(")");
      System.out.println(b);
    }
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Method snap = Standalone.class.getDeclaredMethod("snap", Standalone.class, String.class); snap.setAccessible(true);
    System.setProperty("ccnue.w", "1440"); System.setProperty("ccnue.h", "875");
    for (boolean classic : new boolean[] { false, true }) {
      GamePanel.classicLook = classic;
      Standalone s = k.newInstance(g); GamePanel p = new GamePanel(s);
      Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(s, p);
      Field ts = GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true); ts.setInt(p, -1);
      p.refresh();
      snap.invoke(null, s, out + "/gb_" + (classic ? "classic" : "ue") + ".png");
    }
    System.exit(0);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.geom.Point2D;
import java.lang.reflect.*;
import java.util.*;
import javax.swing.*;

/** Battle close-up and a retreat (Mark, 20 Nov 2026: "if a unit retreats... zoom back to the player's previous zoom and
 *  follow the retreating unit"): the player zoomed in, attacks are played until one makes a unit move out of the close-up;
 *  the view must go back to the player's zoom and keep the moving unit in sight.
 *  xvfb-run -a java -cp "build/mod:$V/*:out" ccnue.ui.RetreatCloseUpCheck */
public final class RetreatCloseUpCheck {
  public static void main(String[] a) throws Exception {
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, false); ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, true);
    ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, true); ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, true); ViewOptions.setQuiet(ViewOptions.Opt.WHEEL_ZOOM, true);
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MB02")) text = t;
    Game g = new Game(Scenario.parse(text), new Random(4)); g.start(Collections.emptySet());
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(4);
    for (int i = 0; i < 3000 && !(g.decision() != null && g.decision().kind == Decision.Kind.COMBAT && g.rolls.size() > 2); i++) { try { g.apply(bot.choose(g, r)); } catch (RuntimeException e) { RandomPlayer.step(g, r); } }
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1];
    SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); s.panel = p[0]; JFrame f = new JFrame(); f.add(p[0]); f.setSize(1440, 875); f.setVisible(true); p[0].refresh(); });
    Thread.sleep(1200);
    BoardCanvas b = p[0].board();
    int seen = 0, ok = 0, bad = 0;
    for (int step = 0; step < 400 && seen < 8 && g.phase() != Game.Phase.OVER; step++) {
      if (b.cuPhase() == 0) SwingUtilities.invokeAndWait(() -> { b.userZoom = 1.8; b.panX = 40; b.panY = -30; b.layoutView(); });
      double[] mine = { 1.8 };
      ccnue.engine.Action x; try { x = bot.choose(g, r); } catch (RuntimeException e) { continue; }
      final ccnue.engine.Action fx = x; SwingUtilities.invokeAndWait(() -> { try { s.act(fx); } catch (RuntimeException e) { } p[0].refresh(); });
      Thread.sleep(80);
      if (b.followId == null) { long t0 = System.currentTimeMillis(); while (b.busy() && System.currentTimeMillis() - t0 < 8000) Thread.sleep(50); continue; }
      seen++; int id = b.followId; boolean inSight = true; double maxOff = 0;
      long t0 = System.currentTimeMillis();
      while ((b.moveTimer.isRunning() || b.cuPhase() != 0) && System.currentTimeMillis() - t0 < 10000) {
        Point2D at = b.movingAt(id);
        if (at != null && b.cuPhase() == 0) { double x0 = b.ox + at.getX() * b.scale, y0 = b.oy + at.getY() * b.scale;
          if (x0 < 0 || y0 < 0 || x0 > b.getWidth() || y0 > b.getHeight()) { inSight = false; maxOff = Math.max(maxOff, Math.max(-Math.min(x0, y0), Math.max(x0 - b.getWidth(), y0 - b.getHeight()))); } }
        Thread.sleep(20);
      }
      boolean zoomBack = Math.abs(b.userZoom - mine[0]) < 0.01;
      System.out.println("CHECK move of " + id + " out of a close-up: zoom back " + zoomBack + " (" + String.format("%.2f", b.userZoom) + "), in sight " + inSight + (inSight ? "" : " (off by " + (int) maxOff + " px)") + ", " + (System.currentTimeMillis() - t0) + " ms");
      if (zoomBack && inSight) ok++; else bad++;
      long t1 = System.currentTimeMillis(); while (b.busy() && System.currentTimeMillis() - t1 < 8000) Thread.sleep(50);
    }
    System.out.println("RESULT moves out of a close-up: " + seen + ", ok " + ok + ", failures " + bad);
    System.exit(0);
  }
}

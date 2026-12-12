// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * The tilted battlefield (TiltView), pictures and timings. For each scenario spec (CODE, or CODE:mid for a game played at
 * random to its first battle after step 30 with seed -Dseed; CODE:lcc to its first Leader casualty check), saves &lt;out&gt;/tilt_&lt;spec&gt;_{flat,tilt,tiltzoom}.png
 * (also tiltlow and tilthigh: the camera at 28 and 70 degrees, as Alt + wheel sets it; their "first" frame is the quick
 * low-resolution picture made at once after the angle changes) and prints the battlefield's paint time per frame, flat and tilted, once the pictures are made (the frames an
 * animation draws), and the first tilted frame (the board warped on the event thread, once per game).
 * Under xvfb (the GamePanel needs a display):
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/TiltShot.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.TiltShot out B002 B002:mid
 */
public final class TiltShot {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) { String v = System.getProperty("ccnue." + o.name()); if (v != null) ViewOptions.setQuiet(o, Boolean.parseBoolean(v)); }
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    int w = Integer.getInteger("ccnue.w", 1440), h = Integer.getInteger("ccnue.h", 875);
    for (int i = 1; i < a.length; i++) {
      String[] f = a[i].split(":");
      Game g = new Game(Scenario.parse(texts.get(f[0])), new Random(Integer.getInteger("seed", 3))); g.start();
      if (f.length > 1 && (f[1].equals("mid") || f[1].equals("lcc") || f[1].matches("\\d+"))) {   // lcc: to the first Leader casualty check; a number: to the first battle after that step
        Random r = new Random(97); boolean lcc = f[1].equals("lcc"); int from = f[1].matches("\\d+") ? Integer.parseInt(f[1]) : 30;
        for (int step = 0; step < 20000 && g.phase() != Game.Phase.OVER; step++) {
          Decision d = g.decision(); if (d == null) break;
          if (lcc ? d.kind == Decision.Kind.LEADER_CHECK : step >= from && d.kind == Decision.Kind.COMBAT && g.battleInProgress() == null) break;
          RandomPlayer.step(g, r);
        }
      }
      String tag = a[i].replace(':', '_');
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
      GamePanel p = s.panel; p.refresh(); p.board.cwClosedAt = g.rolls.size();
      p.setSize(w, h); Standalone.layout(p);
      BoardCanvas b = p.board;
      for (String mode : new String[] { "flat", "tilt", "tiltzoom", "tiltlow", "tilthigh" }) {
        ViewOptions.setQuiet(ViewOptions.Opt.TILT, !mode.equals("flat"));
        b.tilt.setElevation(mode.equals("tiltlow") ? 28 : mode.equals("tilthigh") ? 70 : ccue.ui.TiltView.ELEVATION);   // Alt + wheel's range
        b.userZoom = 1; b.panX = b.panY = 0; b.layoutView();
        if (mode.equals("tiltzoom")) {   // zoomed 2.2 times on the board's centre, nearer the player
          b.userZoom = 2.2; b.layoutView();
          Point2D c = b.toScreen(b.boardW() / 2, b.boardH() * 0.62);
          b.panX += b.getWidth() / 2.0 - c.getX(); b.panY += b.getHeight() / 2.0 - c.getY(); b.layoutView();
        }
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        long t0 = System.nanoTime();
        Graphics2D gr = im.createGraphics(); p.printAll(gr); gr.dispose();
        long first = System.nanoTime() - t0;
        // let a better warp land (it is made on the workers and handed to the event thread), then draw again
        for (int k = 0; k < 50 && mode.startsWith("tilt"); k++) { Thread.sleep(20); javax.swing.SwingUtilities.invokeAndWait(() -> { }); }
        gr = im.createGraphics(); p.printAll(gr); gr.dispose();
        ImageIO.write(im, "png", new File(out, "tilt_" + tag + "_" + mode + ".png"));
        // the frames an animation draws: the battlefield alone, many times
        BufferedImage fb = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
        int n = 60; long best = Long.MAX_VALUE, sum = 0;
        for (int k = 0; k < n + 10; k++) {
          Graphics2D bg = fb.createGraphics(); long s0 = System.nanoTime(); b.paintComponent(bg); long dt = System.nanoTime() - s0; bg.dispose();
          if (k >= 10) { sum += dt; best = Math.min(best, dt); }
        }
        // clicks: every hex's centre, and a block's face (a little above the centre) on every hex with a piece, finds its hex
        int bad = 0, tried = 0;
        for (Hex hx : g.board.allHexes()) {
          Point2D c = b.centre(hx); boolean piece = g.unitAt(hx) != null || g.leaderAt(hx) != null;
          double up = piece ? BoardCanvas.R * 0.35 * b.scaleAt(c) : 0;
          Point2D sp = b.toScreen(c.getX(), c.getY());
          if (sp.getX() < 0 || sp.getY() < 0 || sp.getX() >= b.getWidth() || sp.getY() >= b.getHeight()) continue;
          tried++;
          Hex got = b.hexAt(new Point((int) Math.round(sp.getX()), (int) Math.round(sp.getY() - up)));
          if (!hx.equals(got)) { bad++; if (bad <= 5) System.out.println("  click on " + hx + (piece ? " (piece)" : "") + " found " + got); }
        }
        System.out.printf("%s %-8s clicks %d of %d right%n", tag, mode, tried - bad, tried);
        // the Leader check die (Austerlitz playtest, 26 Nov 2026, [t2.5.71]): clicks over the whole die find its hex
        Decision dl = g.decision();
        if (dl != null && dl.kind == Decision.Kind.LEADER_CHECK) {
          int dieBad = 0, dieTried = 0, oldBad = 0;
          for (Hex hx : dl.hexes) {
            Point2D c = b.centre(hx), at = new Point2D.Double(c.getX() + BoardCanvas.R * 0.62, c.getY() - BoardCanvas.R * 0.58);
            for (double fx = -0.8; fx <= 0.81; fx += 0.4) for (double fy = -0.8; fy <= 0.81; fy += 0.4) {
              Point2D q = new Point2D.Double(at.getX() + fx * 42 * 0.5, at.getY() + fy * 42 * 0.5), sp;
              if (b.tilting()) { Point2D t = b.tilt.upright(c).transform(q, null); sp = new Point2D.Double(b.ox + b.scale * t.getX(), b.oy + b.scale * t.getY()); }
              else sp = b.toScreen(q.getX(), q.getY());
              Point pt = new Point((int) Math.round(sp.getX()), (int) Math.round(sp.getY()));
              dieTried++;
              if (!hx.equals(b.clickHex(pt))) dieBad++;
              if (!hx.equals(b.hexAt(pt))) oldBad++;
            }
          }
          System.out.printf("%s %-8s Leader check die clicks %d of %d right (by the hex under them alone: %d)%n", tag, mode, dieTried - dieBad, dieTried, dieTried - oldBad);
        }
        System.out.printf("%s %-8s first %.1f ms, per frame mean %.1f ms best %.1f ms (board %dx%d) warps %d flats %d%n", tag, mode,
            first / 1e6, sum / 1e6 / n, best / 1e6, b.getWidth(), b.getHeight(), b.tilt.warps(), b.tilt.flats());
      }
    }
    System.exit(0);
  }
}

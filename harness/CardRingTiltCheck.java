// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.*;

/**
 * A Tactician card played on a unit, on the tilted battlefield: the gold outline round the unit's hex lies on the board,
 * along the hex's own edges, as it does flat (#226, Mark's Marengo game, 2 Jan 2027: it stood upright and did not fit).
 *   xvfb-run -a java -cp "build/mod:$V/*:out" ccnue.ui.CardRingTiltCheck [picture.png]
 */
public final class CardRingTiltCheck {
  static int fails;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B002")) text = t;
    for (boolean tilted : new boolean[] { false, true }) {
      ViewOptions.setQuiet(ViewOptions.Opt.TILT, tilted);
      Game g = new Game(Scenario.parse(text), new Random(1)); g.start();
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.refresh(); s.panel.setSize(1440, 875); Standalone.layout(s.panel);
      BoardCanvas b = s.panel.board;
      Piece u = null; for (Piece p : g.pieces()) if (!p.gone && !p.isLeader() && p.hex != null && p.hex.r >= 3 && p.hex.r <= 7 && p.hex.c >= 3 && p.hex.c <= 9) { u = p; break; }
      CardPlays.Play k = new CardPlays.Play(new BufferedImage(62, 87, BufferedImage.TYPE_INT_RGB), u.side, false, null, Tactician.values()[0]);
      BufferedImage before = shot(b);
      k.pieceId = u.id; k.shrink = true; k.ack = true; k.t0 = ccue.ui.CardLanding.now() - ccue.ui.CardLanding.FLY_MS - 50; b.plays.plays.add(k);
      BufferedImage after = shot(b);
      if (a.length > 0 && tilted) javax.imageio.ImageIO.write(after, "png", new java.io.File(a[0]));
      // along the six sides of the outline, where it belongs on the screen: how much of it changed
      Point2D c = b.centre(u.hex); double rr = BoardCanvas.R * 0.92; int on = 0, all = 0;
      for (int i = 0; i < 6; i++) for (int t = 0; t < 40; t++) {
        double a0 = Math.PI / 6 + i * Math.PI / 3, a1 = a0 + Math.PI / 3, f = t / 40.0;
        Point2D q = b.toScreen(c.getX() + rr * (Math.cos(a0) * (1 - f) + Math.cos(a1) * f), c.getY() + rr * (Math.sin(a0) * (1 - f) + Math.sin(a1) * f));
        int x = (int) Math.round(q.getX()), y = (int) Math.round(q.getY()); if (x < 1 || y < 1 || x >= after.getWidth() - 1 || y >= after.getHeight() - 1) continue;
        all++; if (after.getRGB(x, y) != before.getRGB(x, y)) on++;
      }
      // the line is dashed (10 on, 8 off, round ends): most of it, not all
      check(all > 200 && on > all * 0.6, (tilted ? "tilted" : "flat") + ": the outline follows the hex: " + on + " of " + all + " points");
    }
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
  }
  static BufferedImage shot(BoardCanvas b) {
    BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics(); b.paint(g); g.dispose(); return im;
  }
}

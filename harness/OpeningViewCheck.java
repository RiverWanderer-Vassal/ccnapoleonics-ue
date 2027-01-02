// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;

/**
 * What a battle opens with (Mark, 2 Jan 2027): the tilted board's nearest row fills the window's width (#224), on standard,
 * Epic and Grand Battle boards; and before the start the side bars count the opening hands and counters (#223).
 * Pictures into a folder given as the first argument.
 *   xvfb-run -a java -cp "build/mod:$V/*:out" ccnue.ui.OpeningViewCheck [folder]
 */
public final class OpeningViewCheck {
  static int fails;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; }
  static String text(String code) { for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) return t; throw new IllegalStateException("no scenario " + code); }
  static String words(List<GamePanel.Count> l) { StringBuilder b = new StringBuilder(); for (GamePanel.Count k : l) b.append(k.kind).append(k.seat == null ? "" : "/" + k.seat).append(' ').append(k.n).append("; "); return b.toString(); }
  public static void main(String[] a) { try { run(a); } catch (Throwable t) { t.printStackTrace(); System.out.println("FAILED"); System.exit(1); } }
  static void run(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    for (String[] sc : new String[][] { { "GG07", "DECK:GMT90" }, { "EPIC02", "DECK:GMT90" }, { "GB04", "DECK:GMT90" }, { "B002", "DECK:GMT75" } }) {
      Game g = new Game(Scenario.parse(text(sc[0])), new Random(3)); g.preview(Collections.singleton(sc[1]));
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); GamePanel p = s.panel; BoardCanvas b = p.board; p.tourStep = -1; p.refresh();
      for (int[] wh : new int[][] { { 1440, 875 }, { 1900, 700 }, { 900, 900 } }) for (boolean edge : new boolean[] { false, true }) {
        ViewOptions.setQuiet(ViewOptions.Opt.TILT, true); ViewOptions.setQuiet(ViewOptions.Opt.EDGE_BANNERS, edge);
        b.fitView(); p.setSize(wh[0], wh[1]); Standalone.layout(p); b.layoutView();
        String what = sc[0] + " " + wh[0] + "x" + wh[1] + (edge ? ", banners at the edges" : "");
        double x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9, half = BoardCanvas.R * Math.sqrt(3) / 2;
        for (Hex h : g.board.allHexes()) { Point2D c = b.centre(h), l = b.toScreen(c.getX() - half, c.getY()), r = b.toScreen(c.getX() + half, c.getY());
          x0 = Math.min(x0, l.getX()); x1 = Math.max(x1, r.getX()); y0 = Math.min(y0, b.toScreen(c.getX(), c.getY() - BoardCanvas.R * 1.5).getY()); }
        y1 = b.toScreen(b.boardW() / 2, b.boardH()).getY();
        int w = b.getWidth(), h = b.getHeight();
        System.out.printf(Locale.ROOT, "%s: board area %dx%d, zoom %.3f, hexes %.1f to %.1f, %.1f to %.1f%n", what, w, h, b.userZoom, x0, x1, y0, y1);
        check(x0 > -1.5 && x1 < w + 1.5 && (b.userZoom == 1 || y0 > -1.5 && y1 < h + 1.5), what + ": every hex, the far row's pieces and the near name in the window");
        check(b.userZoom == 1 || Math.abs(x1 - x0 - w) < 3 || Math.abs(y1 - y0 - h) < 3, what + ": the width or the height is filled");
        if (a.length > 0 && wh[0] != 900) shot(p, wh, new File(a[0], sc[0] + "-" + wh[0] + (edge ? "-edge" : "") + ".png"));
      }
      ViewOptions.setQuiet(ViewOptions.Opt.EDGE_BANNERS, false);
      // the player's own view stays, the fit button brings the opening view back, and zooming out shows the whole board
      p.setSize(1440, 875); Standalone.layout(p); b.fitView(); b.layoutView(); double z = b.userZoom, px = b.panX, py = b.panY;
      check(z > 1.02, sc[0] + ": it opens closer than the whole board");
      b.zoomStep(0); check(b.userZoom > z * 1.2 && !b.openView, sc[0] + ": zoomed in"); double in = b.userZoom; b.layoutView(); check(b.userZoom == in, sc[0] + ": the player's view stays");
      b.zoomStep(2); check(Math.abs(b.userZoom - z) < 1e-9 && Math.abs(b.panX - px) < 0.01 && Math.abs(b.panY - py) < 0.01 && b.openView, sc[0] + ": the fit button gives the opening view");
      b.zoomStep(1); b.zoomStep(1); b.layoutView(); check(b.userZoom == 1, sc[0] + ": zoomed out to the whole board");
      b.fitView(); b.layoutView(); b.panX += 30; b.layoutView(); check(Math.abs(b.panX - px - 30) < 0.01, sc[0] + ": a drag stays");
      b.fitView(); ViewOptions.setQuiet(ViewOptions.Opt.TILT, false); b.layoutView(); check(b.userZoom == 1 && b.panX == 0, sc[0] + ": the flat board is fitted whole");
      // a film keeps the whole board, as its own frame expects
      ViewOptions.setQuiet(ViewOptions.Opt.TILT, true); b.layoutView(); b.film = true; b.layoutView(); check(b.userZoom == 1 && b.panX == 0 && b.panY == 0, sc[0] + ": a film is unchanged"); b.film = false; b.layoutView();

      // the opening counts: before the start as just after it, with nothing of the game's own touched
      Map<ccue.engine.Side, String> before = new EnumMap<>(ccue.engine.Side.class);
      for (ccue.engine.Side sd : ccue.engine.Side.values()) before.put(sd, words(GamePanel.counts(p.opening(g), sd)));
      check(g.historySize() == 0 && g.hand(ccue.engine.Side.TOP).isEmpty() && p.opening(g) == p.opening(g), sc[0] + ": the game is still undealt, and the copy is made once");
      g.start(new TreeSet<>(g.options())); check(p.opening(g) == g, sc[0] + ": once started, the game's own");
      for (ccue.engine.Side sd : ccue.engine.Side.values()) { String now = words(GamePanel.counts(g, sd)); check(now.equals(before.get(sd)) && !now.startsWith("CMD 0"), sc[0] + " " + sd + ": before the start " + before.get(sd) + " started " + now); }
      if (sc[0].equals("GG07")) check((before.get(ccue.engine.Side.TOP) + before.get(ccue.engine.Side.BOTTOM)).contains("BM "), "GG07: the Austrian Battalion Mass counters show before the start");
    }
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
  }
  static void shot(GamePanel p, int[] wh, File f) throws Exception {
    BufferedImage im = new BufferedImage(wh[0], wh[1], BufferedImage.TYPE_INT_RGB); Graphics2D gr = im.createGraphics(); p.printAll(gr);
    for (int i = 0; i < 30; i++) { Thread.sleep(20); javax.swing.SwingUtilities.invokeAndWait(() -> { }); }
    p.printAll(gr); gr.dispose(); javax.imageio.ImageIO.write(im, "png", f);
  }
}

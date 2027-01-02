// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.swing.SwingUtilities;

/**
 * A press means what is drawn there, on every board (core PressCheck v0.252.0; Mark, 2 Jan 2027, tilted-board review:
 * "a pervasive issue with associated mappings not aligning to the geometry of the tilted board"). For each view (Blocks,
 * One block, Labels, Figures), flat and tilted at 28, 45 and 70 degrees, on a standard, an Epic and a Grand Battle board:
 * what each hex's pieces cover is found by painting again without them, every pixel is pressed through hexAt, and at most
 * 1% may go to another hex, on pieces and on open ground.
 *   xvfb-run -a java -cp "build/mod:out:$V/*" ccnue.ui.PressMapCheck [picture folder]   (prints ALL OK)
 */
public final class PressMapCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; }
  static BufferedImage paint(BoardCanvas b) {
    BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); try { b.paintComponent(g); } finally { g.dispose(); } return im;
  }

  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : null; if (out != null) new File(out).mkdirs();
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(out); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " views)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static void run(String out) throws Exception {
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    String[] boards = System.getProperty("boards", "B002,EPIC01,GB07").split(",");
    String[] views = System.getProperty("views", "BLOCKS,ONE_ICONS,LABELS,FIGURES").split(",");
    int[] tilts = Arrays.stream(System.getProperty("tilts", "0,28,45,70").split(",")).mapToInt(Integer::parseInt).toArray();
    ViewOptions.fiveChoices = true;
    for (String code : boards) {
      if (!texts.containsKey(code)) { check(false, code + ": scenario found"); continue; }
      Game g = new Game(Scenario.parse(texts.get(code)), new Random(3)); g.start();
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
      s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh();
      BoardCanvas b = s.panel.board;
      for (String v : views) for (int el : tilts) {
        if (el > 0 && "LABELS".equals(v)) continue;   // Labels never tilt (Mark, 1 Jan 2027 12:06)
        ViewOptions.setPieces(v); ViewOptions.setQuiet(ViewOptions.Opt.TILT, el > 0);
        if (el > 0) b.tilt.setElevation(el);
        b.userZoom = 1; b.panX = b.panY = 0; b.layoutView(); s.panel.refresh();
        if (el > 0 && !b.tilting()) continue;   // a view that does not tilt
        Map<Hex, List<Piece>> at = new HashMap<>();
        for (Piece q : g.pieces()) if (!q.gone && q.hex != null) at.computeIfAbsent(q.hex, k -> new ArrayList<>()).add(q);
        List<Hex> occ = new ArrayList<>(at.keySet()); occ.sort(Comparator.comparingDouble(h -> -b.centre(h).getY()));
        ccue.ui.PressCheck.Result r = ccue.ui.PressCheck.measure(new ccue.ui.PressCheck.Board<Hex>() {
          public BufferedImage paint() { return PressMapCheck.paint(b); }
          public List<Hex> occupied() { return occ; }
          public void hide(Hex h, boolean hidden) { for (Piece q : at.get(h)) q.hex = hidden ? null : h; }
          public Hex ground(int x, int y) { return b.groundHex(x + 0.5, y + 0.5); }
          public Hex press(int x, int y) { return b.hexAt(new Point(x, y)); }
        });
        paint(b);   // the hits of the whole board again
        String tag = code + " " + v + " " + (el == 0 ? "flat" : "tilted " + el);
        if (out != null && !r.ok()) javax.imageio.ImageIO.write(ccue.ui.PressCheck.picture(paint(b), r), "png", new File(out, "press_" + tag.replace(' ', '_') + ".png"));
        check(r.ok(), tag + ": " + r);
      }
    }
  }
}

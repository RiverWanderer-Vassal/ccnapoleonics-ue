// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import javax.swing.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Pictures of the scenario chooser's setup sheet (Mark, 10 Nov 2026): each spec CODE[:width[:flip]] saves
 * &lt;outdir&gt;/sheet_CODE.png; a spec chooser:CODE[:painted] saves the whole chooser with that scenario picked, at the
 * benchmark size (-Dccnue.w, -Dccnue.h; 1440 x 875), showing the setup sheet (or the painted battlefield).
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/SheetShot.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.SheetShot <outdir> EPIC01 GB01:2600 B001 chooser:EPIC01
 */
public final class SheetShot {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    for (int i = 1; i < a.length; i++) {
      String[] f = a[i].split(":");
      // chooser:CODE[:vassal|gmt|pieces|default[:terrain][:hover=c,r][:tour=n]] (default: the view the chooser opens on)
      if (f[0].equals("chooser")) {
        int view = 0; boolean terrain = false; String hover = null; int tour = -1; String tag = "";
        for (int k = 2; k < f.length; k++) {
          if (f[k].equals("gmt")) view = 1; else if (f[k].equals("default")) view = -1; else if (f[k].equals("pieces")) view = 2; else if (f[k].equals("terrain")) terrain = true;
          else if (f[k].startsWith("hover=")) { hover = f[k].substring(6); tag += "_hover"; } else if (f[k].startsWith("tour=")) { tour = Integer.parseInt(f[k].substring(5)); tag += "_tour" + tour; } else if (f[k].startsWith("mode=")) { tourMode = Integer.parseInt(f[k].substring(5)); tag += "_mode" + tourMode; }
        }
        chooser(out, texts, f[1], view, terrain, hover, tour, tag); continue;
      }
      String text = texts.get(f[0]); if (text == null) { System.out.println("no scenario " + f[0]); continue; }
      int w = f.length > 1 ? Integer.parseInt(f[1]) : 2400; boolean flip = f.length > 2 && f[2].equals("flip");
      Game g = new Game(Scenario.parse(text));
      String file = new File(out, "sheet_" + f[0] + (flip ? "_flip" : "") + ".png").getPath();
      ImageIO.write(SetupSheet.render(g, w, flip), "png", new File(file));
      // beside it, the hexes' extent in its pixels (left top right bottom), for lining it up with a scan of the sheet
      BoardCanvas bc = SetupSheet.probe(g, w, flip);
      double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9, hw = BoardCanvas.SQ3 / 2 * BoardCanvas.R;
      for (Board.Hex h : g.board.allHexes()) { java.awt.geom.Point2D c = bc.centre(h); x0 = Math.min(x0, c.getX() - hw); x1 = Math.max(x1, c.getX() + hw); y0 = Math.min(y0, c.getY() - BoardCanvas.R); y1 = Math.max(y1, c.getY() + BoardCanvas.R); }
      java.nio.file.Files.write(new File(file.replace(".png", ".txt")).toPath(), String.format(Locale.ROOT, "%.2f %.2f %.2f %.2f%n", x0 * bc.scale + bc.ox, y0 * bc.scale + bc.oy, x1 * bc.scale + bc.ox, y1 * bc.scale + bc.oy).getBytes());
      System.out.println(file);
    }
    System.exit(0);
  }
  /** The chooser with a scenario picked: view 0 VASSAL, 1 GMT, 2 Game pieces; terrain only; hover: a hex to point at
   *  (its hover card and lit objective); tour: a special-rules tour step to show. */
  /** The tour a "tour=n" step is from ("mode=n": Tour.NORMAL 0, TUTORIAL 1, UNITS 2, TERRAIN 3, OBJECTIVES 4, LEADERS 5). */
  static int tourMode = Tour.NORMAL;
  static void chooser(String out, Map<String, String> texts, String code, int view, boolean terrainOnly, String hover, int tour, String tag) throws Exception {
    ScenarioBrowser.view = view; ScenarioBrowser.terrainOnly = terrainOnly;
    ScenarioBrowser.swapView = Boolean.getBoolean("ccnue.swap");   // -Dccnue.swap=true: the other side's view
    ScenarioBrowser b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "shot", (x, y) -> {});
    int bw = Integer.getInteger("ccnue.w", 1440), bh = Integer.getInteger("ccnue.h", 875);
    b.setSize(bw, bh); lay(b); b.select(Scenario.parse(texts.get(code))); lay(b);
    SwingUtilities.invokeAndWait(() -> { });
    if (tour >= 0) { b.tourMode = tourMode; b.tour(tour); lay(b); }
    Point mouse = null;
    if (hover != null) {   // point at a hex: its card and, for an objective, its group lit
      ScenarioBrowser.FitImage p = b.preview;
      Board.Hex h = Board.parse(hover); java.awt.geom.Point2D c = p.probe.centre(h);
      double px = c.getX() * p.probe.scale + p.probe.ox, py = c.getY() * p.probe.scale + p.probe.oy;
      double s = p.scale(); int w = (int) (p.im.getWidth() * s), hh = (int) (p.im.getHeight() * s);
      int x0 = (int) Math.round(p.viewW() / 2.0 - p.cx * w), y0 = (int) Math.round(p.getHeight() / 2.0 - p.cy * hh);
      mouse = new Point((int) (x0 + px * s), (int) (y0 + py * s));
      p.lastMouse = mouse; p.probeAt(mouse); p.hoverTimer.stop();
    }
    BufferedImage im = new BufferedImage(bw, bh, BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics(); b.printAll(gr);
    if (mouse != null) {   // the pointer, and the hover card as it would pop up beside it
      Point at = SwingUtilities.convertPoint(b.preview, mouse, b);
      JComponent card = b.preview.probe.hoverCard(b.preview.hoverHex, b.preview.hoverObj);
      if (card != null) { Dimension d = card.getPreferredSize(); card.setSize(d); lay(card); Graphics2D cg = (Graphics2D) gr.create(); cg.translate(Math.min(at.x + 22, bw - d.width - 4), Math.min(at.y + 22, bh - d.height - 4)); card.printAll(cg); cg.dispose(); }
      gr.setColor(Color.BLACK); int[] xs = { at.x, at.x, at.x + 5, at.x + 8, at.x + 10, at.x + 7, at.x + 12 }, ys = { at.y, at.y + 16, at.y + 12, at.y + 19, at.y + 18, at.y + 11, at.y + 11 };
      gr.setColor(Color.WHITE); gr.fillPolygon(xs, ys, xs.length); gr.setColor(Color.BLACK); gr.drawPolygon(xs, ys, xs.length);
    }
    gr.dispose();
    String file = new File(out, "chooser_" + code + "_" + (view < 0 ? "default" : new String[] { "vassal", "gmt", "pieces" }[view]) + (terrainOnly ? "_terrain" : "") + tag + ".png").getPath();
    ImageIO.write(im, "png", new File(file));
    System.out.println(file);
  }
  static void lay(Container c) { c.doLayout(); for (Component k : c.getComponents()) if (k instanceof Container) lay((Container) k); }
}

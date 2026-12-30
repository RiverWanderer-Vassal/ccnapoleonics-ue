// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import ccnue.engine.Types.*;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * The unit blocks on the painted board (Mark, 11 Nov 2026: blocks true to the rule book). Each spec saves
 * &lt;outdir&gt;/blocks_&lt;spec&gt;.png at the benchmark size (-Dccnue.w, -Dccnue.h; 1440 x 875):
 *   CODE            the scenario at the start
 *   CODE:mid        a random game (seed -Dseed, default 3) at the first Combat decision from step 30 on with an infantry unit
 *                   of 4 blocks, cavalry, artillery and a Leader attached to a unit on the board; also blocks_CODE_mid.txt
 *                   with the hexes of those units
 *   CODE:mid:zoom=Z the same, zoomed Z times on the 4-block infantry unit (for before / after pictures); :focus=C.R
 *                   zooms on hex C,R instead
 *   CODE:measure    the start, one infantry, cavalry and artillery unit and one Leader each cut to a single block, alone on
 *                   a plain hex, zoomed 4 times on it: blocks_CODE_measure_&lt;arm&gt;.png and .txt (hex centre on the
 *                   picture, the board's scale, the hex's width across the flats in picture px, the block's art file)
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/BlockShot.java
 *   java -Djava.awt.headless=true -Dccnue.w=1440 -Dccnue.h=875 -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.BlockShot out B001 B001:mid EPIC01 GB01
 */
public final class BlockShot {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) { String v = System.getProperty("ccnue." + o.name()); if (v != null) ViewOptions.setQuiet(o, Boolean.parseBoolean(v)); }   // e.g. -Dccnue.LEADER_NAMES=false
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    for (int i = 1; i < a.length; i++) {
      String[] f = a[i].split(":");
      String text = texts.get(f[0]); if (text == null) { System.out.println("no scenario " + f[0]); continue; }
      double zoom = 1; for (String x : f) if (x.startsWith("zoom=")) zoom = Double.parseDouble(x.substring(5));
      String tag = a[i].replace(':', '_').replace("=", "");
      if (f.length > 1 && f[1].equals("measure")) { measure(out, text, f[0]); continue; }
      boolean mid = f.length > 1 && f[1].equals("mid");
      int seed = Integer.getInteger("seed", 3);
      Game g = new Game(Scenario.parse(text), new Random(seed)); String opts = System.getProperty("opts", ""); if (opts.isEmpty()) g.start(); else g.start(new HashSet<>(Arrays.asList(opts.split(","))));   // -Dopts=IT6 (Inspired Tacticians: Leaders of Honor shown)
      Hex focus = null;
      if (mid) {
        Random r = new Random(seed * 31L);
        for (int step = 0; step < 4000 && g.phase() != Game.Phase.OVER; step++) {
          Decision d = g.decision();
          if (step >= Integer.getInteger("midFrom", 30) && goneUnits(g) >= Integer.getInteger("midBanners", 0) && d != null && d.kind == Decision.Kind.COMBAT && g.battleInProgress() == null) {
            Piece inf4 = null, cav = null, art = null, ldr = null;
            for (Piece p : g.pieces()) {
              if (p.gone || p.hex == null) continue;
              if (p.isLeader()) { if (g.unitAt(p.hex) != null) ldr = p; continue; }
              if (p.arm() == Arm.INFANTRY && p.blocks == 4 && (inf4 == null || g.leaderAt(p.hex) != null)) inf4 = p;
              if (p.arm() == Arm.CAVALRY) cav = p;
              if (p.arm() == Arm.ARTILLERY) art = p;
            }
            if (inf4 != null && cav != null && art != null && ldr != null) {
              focus = inf4.hex;
              String info = "step " + step + " seed " + seed + "\ninf4 " + inf4.type.code + " " + inf4.hex + (g.leaderAt(inf4.hex) != null ? " with Leader" : "")
                  + "\ncav " + cav.type.code + " " + cav.hex + " blocks " + cav.blocks + "\nart " + art.type.code + " " + art.hex + " blocks " + art.blocks + "\nleader attached at " + ldr.hex + "\n";
              Files.write(new File(out, "blocks_" + f[0] + "_mid.txt").toPath(), info.getBytes());
              System.out.print(info);
              break;
            }
          }
          RandomPlayer.step(g, r);
        }
      }
      for (String x : f) if (x.startsWith("focus=")) for (Hex hx : g.board.allHexes()) if (hx.toString().equals(x.substring(6).replace('.', ','))) focus = hx;
      snap(g, new File(out, "blocks_" + tag + ".png").getPath(), zoom, focus);
    }
    System.exit(0);
  }

  static int goneUnits(Game g) { int n = 0; for (Piece p : g.pieces()) if (p.gone && !p.isLeader()) n++; return n; }
  static Standalone view(Game g) {
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
    s.panel.refresh(); s.panel.board.cwClosedAt = g.rolls.size();
    return s;
  }

  /** Renders the panel; zoomed on a hex when zoom > 1. Returns the board's top-left corner in the picture. */
  static Point snap(Game g, String file, double zoom, Hex focus) throws Exception {
    Standalone s = view(g);
    GamePanel p = s.panel; p.refresh();
    int w = Integer.getInteger("ccnue.w", 1440), h = Integer.getInteger("ccnue.h", 875);
    p.setSize(w, h); Standalone.layout(p);
    BoardCanvas b = p.board;
    if (zoom > 1 && focus != null) {
      b.userZoom = zoom; b.panX = b.panY = 0; b.layoutView();
      Point2D c = b.centre(focus);
      b.panX += b.getWidth() / 2.0 - (b.ox + c.getX() * b.scale); b.panY += b.getHeight() / 2.0 - (b.oy + c.getY() * b.scale);
      b.layoutView();
    }
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics(); p.printAll(gr); gr.dispose();
    ImageIO.write(im, "png", new File(file));
    Point at = javax.swing.SwingUtilities.convertPoint(b, 0, 0, p);
    if (zoom > 1 && focus != null) b.layoutView();
    return at;
  }

  /** One block of each arm alone, zoomed, with the numbers needed to measure it on the picture. */
  static void measure(String out, String text, String code) throws Exception {
    for (Arm arm : new Arm[] { Arm.INFANTRY, Arm.CAVALRY, Arm.ARTILLERY, Arm.LEADER }) {
      Game g = new Game(Scenario.parse(text), new Random(1)); g.start();
      Piece pick = null;
      for (Piece p : g.pieces()) {
        if (p.gone || p.hex == null || p.arm() != arm) continue;
        boolean alone = p.isLeader() ? g.unitAt(p.hex) == null : g.leaderAt(p.hex) == null;
        if (!alone) continue;
        if (g.board.terrain(p.hex) != null && !g.board.terrain(p.hex).toString().equals("CLEAR")) continue;
        pick = p; break;
      }
      if (pick == null) { System.out.println("no lone " + arm + " in " + code); continue; }
      if (!pick.isLeader()) pick.blocks = 1;
      // the neighbours cleared, so nothing else stands on the measured block's edges
      for (Piece p : g.pieces()) if (p != pick && p.hex != null && Board.distance(p.hex, pick.hex) <= 1) p.gone = true;
      String file = new File(out, "blocks_" + code + "_measure_" + arm.name().toLowerCase() + ".png").getPath();
      Standalone s = view(g);
      GamePanel gp = s.panel; gp.refresh();
      int w = Integer.getInteger("ccnue.w", 1440), h = Integer.getInteger("ccnue.h", 875);
      gp.setSize(w, h); Standalone.layout(gp);
      BoardCanvas b = gp.board; b.userZoom = 4; b.panX = b.panY = 0; b.layoutView();
      Point2D c = b.centre(pick.hex);
      b.panX += b.getWidth() / 2.0 - (b.ox + c.getX() * b.scale); b.panY += b.getHeight() / 2.0 - (b.oy + c.getY() * b.scale);
      b.layoutView();
      BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
      Graphics2D gr = im.createGraphics(); gp.printAll(gr); gr.dispose();
      ImageIO.write(im, "png", new File(file));
      b.layoutView();
      Point at = javax.swing.SwingUtilities.convertPoint(b, 0, 0, gp);
      double cx = at.x + b.ox + c.getX() * b.scale, cy = at.y + b.oy + c.getY() * b.scale;
      String art = pick.isLeader() ? "mini_" + BoardCanvas.prefix(pick.nation) + "_LDR.png" : "mini_" + BoardCanvas.artName(pick) + ".png";
      String info = String.format(Locale.ROOT, "hex %s\ncentre %.2f %.2f\nscale %.5f\nflats %.3f\nunitsPerMm %.5f\nart %s\narm %s\n",
          pick.hex, cx, cy, b.scale, BoardCanvas.SQ3 * BoardCanvas.R * b.scale, BoardCanvas.UNITS_PER_MM, art, arm);
      Files.write(new File(file.replace(".png", ".txt")).toPath(), info.getBytes());
      System.out.print(file + "\n" + info);
    }
  }
}

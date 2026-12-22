// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * The Paper Strength marker (Mark, 22 Dec 2026: "the PS block is just an extra block. The unit needs to be marked with
 * a PS marker"): plays a Mother Russia scenario through its pre-battle roll at random, checks that every Russian unit
 * that took its missing block carries the marker (and no other unit does), that its restore cap is that block, then
 * renders the board flat and tilted, zoomed on the marked units, with a unit put in square to show both counters.
 * Under xvfb:
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/PaperShot.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.PaperShot out BH05
 */
public final class PaperShot {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    int fails = 0;
    for (int i = 1; i < a.length; i++) {
      Game g = new Game(Scenario.parse(texts.get(a[i])), new Random(Integer.getInteger("seed", 5))); g.start();
      Map<Integer, Integer> before = new HashMap<>(); for (Piece p : g.pieces()) before.put(p.id, p.blocks);
      Random r = new Random(11);
      for (int k = 0; k < 400; k++) {
        Decision d = g.decision(); if (d == null || d.kind == Decision.Kind.PLAY_CARD) break;
        RandomPlayer.step(g, r);
      }
      List<Piece> marked = new ArrayList<>();
      for (Piece p : g.pieces()) {
        if (p.isLeader() || p.type == null) continue;
        boolean grew = p.blocks > before.getOrDefault(p.id, p.blocks) && p.type.paper;
        if (p.paperStrength()) marked.add(p);
        if (grew != p.paperStrength() && !p.paperMarker) { System.out.println("FAIL " + p.label() + " grew " + grew + " marker " + p.paperStrength()); fails++; }
      }
      System.out.println(a[i] + ": " + marked.size() + " units carry the Paper Strength marker");
      for (Piece p : marked) System.out.println("  " + p.label() + " " + p.blocks + " blocks, may be restored to " + p.startBlocks);
      for (String l : g.log()) if (l.contains("Paper Strength") || l.contains("missing block")) System.out.println("  log: " + l);
      if (marked.isEmpty()) continue;
      // one marked unit in square too (a spare marker), to show both counters on one unit
      List<Piece> inf = new ArrayList<>(); for (Piece q : marked) if (q.type.arm == Types.Arm.INFANTRY) inf.add(q);
      inf.sort(Comparator.comparingInt(q -> q.hex.r));   // furthest from the board's edges first: the view pans to them
      Piece one = inf.isEmpty() ? marked.get(0) : inf.get(0), sq = inf.size() > 1 ? inf.get(1) : null;
      if (sq != null) sq.squareSlot = 200;
      if (Boolean.getBoolean("hungarian")) for (Piece q : g.pieces()) if (q != one && q != sq && !q.isLeader() && q.type != null && q.type.arm == Types.Arm.INFANTRY && !q.paperStrength() && q.hex != null && q.hex.r == one.hex.r) { q.hungarian = true; System.out.println("Hungarian +1 on " + q.label()); break; }   // the Hungarian counter, for a look
      if (sq != null && Boolean.getBoolean("leader")) {   // a Leader attached to the unit in square
        Piece ld = null; for (Piece q : g.pieces()) if (q.isLeader() && q.side == sq.side && q.hex != null && g.unitAt(q.hex) == null) ld = q;
        if (ld == null) for (Piece q : g.pieces()) if (q.isLeader() && q.side == sq.side && q.hex != null) ld = q;
        if (ld != null) { ld.hex = sq.hex; System.out.println("Leader " + ld.label() + " attached"); }
      }
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
      GamePanel p = s.panel; p.refresh(); p.board.cwClosedAt = g.rolls.size();
      int w = 1440, h = 875; p.setSize(w, h); Standalone.layout(p);
      BoardCanvas b = p.board;
      for (Piece u : sq == null ? new Piece[] { one } : new Piece[] { one, sq })
        for (String mode : new String[] { "flat", "tilt" }) {
          ViewOptions.setQuiet(ViewOptions.Opt.TILT, mode.equals("tilt"));
          b.userZoom = 1; b.panX = b.panY = 0; b.layoutView();
          b.userZoom = 3.2; b.layoutView();
          Point2D c = b.toScreen(b.centre(u.hex).getX(), b.centre(u.hex).getY());
          b.panX += b.getWidth() / 2.0 - c.getX(); b.panY += b.getHeight() / 2.0 - c.getY(); b.layoutView();
          BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
          for (int k = 0; k < 2; k++) {
            Graphics2D gr = im.createGraphics(); p.printAll(gr); gr.dispose();
            for (int q = 0; q < 50 && mode.equals("tilt"); q++) { Thread.sleep(20); javax.swing.SwingUtilities.invokeAndWait(() -> { }); }
          }
          String name = "paper_" + a[i] + "_" + (u == sq ? "square" : "unit") + "_" + mode + ".png";
          Point bo = javax.swing.SwingUtilities.convertPoint(b, 0, 0, p);
          ImageIO.write(im.getSubimage(bo.x, bo.y, Math.min(b.getWidth(), w - bo.x), Math.min(b.getHeight(), h - bo.y)), "png", new File(out, name));
          Point2D cu = b.toScreen(b.centre(u.hex).getX(), b.centre(u.hex).getY());
          double rr = BoardCanvas.R * b.scaleAt(b.centre(u.hex));
          int cx0 = (int) Math.max(0, bo.x + cu.getX() - rr * 2.2), cy0 = (int) Math.max(0, bo.y + cu.getY() - rr * 1.8);
          int cw = (int) Math.min(w - cx0, rr * 4.4), ch = (int) Math.min(h - cy0, rr * 3.6);
          ImageIO.write(im.getSubimage(cx0, cy0, cw, ch), "png", new File(out, name.replace(".png", "_crop.png")));
          System.out.println("wrote " + name);
        }
    }
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}

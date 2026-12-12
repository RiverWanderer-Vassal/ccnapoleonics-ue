// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Types.Nation;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * Renders for the block colours and the Conscript counter's second presentation (Mark, 11 Nov 2026).
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/ColourConscriptShot.java
 *   java -Djava.awt.headless=true -Dccnue.w=1440 -Dccnue.h=875 -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.ColourConscriptShot conscript <outdir> EPIC11 R219
 *     each scenario: the board at 1440 x 875 (_board), a zoomed crop of a Conscript unit (_crop), the board with the
 *     hover card on a Conscript unit (_hover, and _hovermin with the minimal hover) and its crop (_hovercrop), and the
 *     unit's pinned player aid (_aid, _aidcrop).
 *   ... ccnue.ui.ColourConscriptShot frpr <out.png> <scenario>: a zoomed crop of the closest French and Prussian units.
 */
public final class ColourConscriptShot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    if (a[0].equals("frpr")) { frpr(a[1], a[2]); System.exit(0); }
    if (a[0].equals("aid")) { new File(a[1]).mkdirs(); aidLayouts(a[1], a.length > 2 ? a[2] : "EPIC11"); System.exit(0); }
    String out = a[1]; new File(out).mkdirs();
    for (int i = 2; i < a.length; i++) conscript(out, a[i]);
    System.exit(0);
  }

  static Game game(String code) {
    for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) { Game g = new Game(Scenario.parse(t), new Random(1)); g.start(); return g; }
    throw new IllegalArgumentException(code);
  }
  static BufferedImage snap(Standalone s) {
    GamePanel p = s.panel; p.refresh();
    int w = Integer.getInteger("ccnue.w", 1440), h = Integer.getInteger("ccnue.h", 875);
    p.setSize(w, h); Standalone.layout(p);
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); p.printAll(g); g.dispose();
    return im;
  }
  static Point screen(Standalone s, Board.Hex h) {
    BoardCanvas bc = s.panel.board;
    Point2D c = bc.centre(h);
    Point p = new Point((int) (c.getX() * bc.scale + bc.ox), (int) (c.getY() * bc.scale + bc.oy));
    return SwingUtilities.convertPoint(bc, p, s.panel);
  }
  static BufferedImage crop(BufferedImage im, int cx, int cy, int w, int h, int zoom) {
    int x0 = Math.max(0, Math.min(im.getWidth() - w, cx - w / 2)), y0 = Math.max(0, Math.min(im.getHeight() - h, cy - h / 2));
    BufferedImage c = im.getSubimage(x0, y0, Math.min(w, im.getWidth()), Math.min(h, im.getHeight()));
    BufferedImage z = new BufferedImage(c.getWidth() * zoom, c.getHeight() * zoom, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = z.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
    g.drawImage(c, 0, 0, z.getWidth(), z.getHeight(), null); g.dispose();
    return z;
  }
  /** The board alone drawn W x H (a closer zoom than the benchmark window), cropped round a hex. */
  static BufferedImage zoomed(Standalone s, Board.Hex h, int W, int H) {
    BoardCanvas bc = s.panel.board;
    Dimension keep = bc.getSize();
    bc.setSize(W, H);
    BufferedImage big = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = big.createGraphics(); bc.printAll(gr); gr.dispose();
    Point2D c = bc.centre(h); double px = c.getX() * bc.scale + bc.ox, py = c.getY() * bc.scale + bc.oy, r = BoardCanvas.R * bc.scale;
    int x0 = (int) Math.max(0, px - r * 2.2), y0 = (int) Math.max(0, py - r * 1.6), w = (int) Math.min(W - x0, r * 4.4), hh = (int) Math.min(H - y0, r * 3.2);
    BufferedImage o = big.getSubimage(x0, y0, w, hh);
    bc.setSize(keep);
    return o;
  }
  static void paintOver(BufferedImage im, JComponent c, int x, int y) {
    Dimension d = c.getPreferredSize(); c.setSize(d); Standalone.layout(c);
    x = Math.max(4, Math.min(x, im.getWidth() - d.width - 4)); y = Math.max(4, Math.min(y, im.getHeight() - d.height - 4));
    Graphics2D g = im.createGraphics(); g.translate(x, y); c.printAll(g); g.dispose();
  }

  static void conscript(String out, String code) throws Exception {
    Game g = game(code);
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
    BoardCanvas bc = s.panel.board;
    ImageIO.write(snap(s), "png", new File(out, "conscript_v2_" + code + "_board.png"));
    Piece u = null;
    for (Piece p : g.pieces()) if (u == null && p.hex != null && !p.isLeader() && BoardCanvas.conscriptShown(g, p)) u = p;
    for (Piece p : g.pieces()) if (u == null && p.hex != null && !p.isLeader() && p.conscript) u = p;
    if (u == null) { System.out.println(code + ": no Conscript unit"); return; }
    System.out.println(code + ": Conscript unit at " + g.board.coord(u.hex) + ", counter shown " + BoardCanvas.conscriptShown(g, u)
        + ", hover name: " + BoardCanvas.summaryName(g, u));
    BufferedImage board = snap(s);
    Point sp = screen(s, u.hex);
    int zr = (int) Math.round(BoardCanvas.R * bc.scale);
    ImageIO.write(crop(board, sp.x, sp.y, zr * 5, zr * 4, 3), "png", new File(out, "conscript_v2_" + code + "_crop.png"));
    ImageIO.write(zoomed(s, u.hex, 4400, 2900), "png", new File(out, "conscript_v2_" + code + "_zoom.png"));
    // the hover card, as showHover builds it
    BufferedImage ui = Art.get("label_" + BoardCanvas.artName(u) + ".png");
    Piece l = g.leaderAt(u.hex);
    BufferedImage li = l == null ? null : Art.get("label_" + BoardCanvas.prefix(l.nation) + "_LDR.png");
    JComponent card = Magnifier.piece(ui, li, bc.hoverHtml(u.hex, ui == null), u, bc.hoverTile(u.hex), bc.hoverPlace(u.hex));
    BufferedImage hov = snap(s);
    paintOver(hov, card, sp.x + 22, sp.y + 22);
    ImageIO.write(hov, "png", new File(out, "conscript_v2_" + code + "_hover.png"));
    Dimension cd = card.getPreferredSize();
    int hx = Math.max(4, Math.min(sp.x + 22, hov.getWidth() - cd.width - 4)), hy = Math.max(4, Math.min(sp.y + 22, hov.getHeight() - cd.height - 4));
    ImageIO.write(crop(hov, hx + cd.width / 2 - 20, hy + cd.height / 2 - 20, cd.width + 80, cd.height + 80, 2), "png", new File(out, "conscript_v2_" + code + "_hovercrop.png"));
    // the minimal hover: name and blocks
    JLabel lab = new JLabel("<html><b>" + BoardCanvas.summaryName(g, u) + "</b> &nbsp;" + I18n.t("ui.board.hover.minBlocks", u.blocks) + "</html>");
    lab.setOpaque(true); lab.setBackground(new Color(0xf6f0dc));
    lab.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(bc.sideColor(u.side), 2), BorderFactory.createEmptyBorder(3, 6, 3, 6)));
    BufferedImage min = snap(s);
    paintOver(min, lab, sp.x + 18, sp.y + 18);
    ImageIO.write(crop(min, sp.x + 80, sp.y + 20, 420, 200, 2), "png", new File(out, "conscript_v2_" + code + "_hovermin.png"));
    // the pinned player aid (a click on the strength badge)
    bc.aids.add(u.id);
    BufferedImage aid = snap(s);
    ImageIO.write(aid, "png", new File(out, "conscript_v2_" + code + "_aid.png"));
    Rectangle2D r = bc.aidRects.get(u.id);
    if (r != null) {
      Point a0 = SwingUtilities.convertPoint(bc, new Point((int) r.getX(), (int) r.getY()), s.panel);
      ImageIO.write(crop(aid, a0.x + (int) r.getWidth() / 2, a0.y + (int) r.getHeight() / 2, (int) r.getWidth() + 40, (int) r.getHeight() + 40, 2), "png", new File(out, "conscript_v2_" + code + "_aidcrop.png"));
    }
    bc.aids.clear();
  }

  /**
   * The hover card and the pinned player aid for every layout (Mark, 11 Nov 2026: "don't forget other variations will
   * include a leader &/or terrain"): a Conscript unit and an ordinary unit of the same type, each alone and with an attached
   * Leader, on clear ground and on a town or hill: aid_layout_{hover|pinned}_{conscript|line}_{clear|terrain}_{alone|leader}.png.
   *   ... ccnue.ui.ColourConscriptShot aid <outdir> [EPIC11]
   */
  static void aidLayouts(String out, String code) throws Exception {
    Game g = game(code);
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
    BoardCanvas bc = s.panel.board;
    Piece cu = null, nu = null, ld = null;
    for (Piece p : g.pieces()) if (cu == null && p.hex != null && !p.isLeader() && BoardCanvas.conscriptShown(g, p)) cu = p;
    if (cu == null) throw new IllegalStateException("no shown Conscript in " + code);
    for (Piece p : g.pieces()) if (nu == null && p.hex != null && !p.isLeader() && p.side == cu.side && p.nation == cu.nation && p.type.code.equals(cu.type.code) && !p.conscriptCounter()) nu = p;
    for (Piece p : g.pieces()) if (ld == null && p.hex != null && p.isLeader() && p.nation == cu.nation) ld = p;
    Board.Hex clear = null, terr = null;
    for (Board.Hex h : g.board.allHexes()) {
      if (g.occupied(h)) continue;
      Board.Terrain t = g.board.tile(h);
      if (clear == null && t == Board.Terrain.CLEAR && bc.hoverTile(h) == null) clear = h;
      if (terr == null && (t == Board.Terrain.TOWN || t == Board.Terrain.HILL)) terr = h;
    }
    System.out.println("Conscript " + cu.type.code + " at " + g.board.coord(cu.hex) + ", ordinary " + nu.type.code + " at " + g.board.coord(nu.hex)
        + ", Leader " + ld.name + "; clear " + g.board.coord(clear) + ", terrain " + g.board.coord(terr) + " (" + g.board.tile(terr) + ")");
    Map<Piece, Board.Hex> home = new HashMap<>(); for (Piece p : new Piece[] { cu, nu, ld }) home.put(p, p.hex);
    for (Piece u : new Piece[] { cu, nu })
      for (Board.Hex at : new Board.Hex[] { clear, terr })
        for (boolean withL : new boolean[] { false, true }) {
          for (Map.Entry<Piece, Board.Hex> e : home.entrySet()) e.getKey().hex = e.getValue();
          u.hex = at; if (withL) ld.hex = at; else if (ld.hex != null && ld.hex.equals(at)) ld.hex = home.get(ld);
          String name = (u == cu ? "conscript" : "line") + "_" + (at == clear ? "clear" : "terrain") + "_" + (withL ? "leader" : "alone");
          // the hover card, as showHover builds it, on the card's own backdrop
          BufferedImage ui = Art.get("label_" + BoardCanvas.artName(u) + ".png");
          Piece l = g.leaderAt(at);
          BufferedImage li = l == null ? null : Art.get("label_" + BoardCanvas.prefix(l.nation) + "_LDR.png");
          JComponent card = Magnifier.piece(ui, li, bc.hoverHtml(at, ui == null), u, bc.hoverTile(at), bc.hoverPlace(at));
          Dimension d = card.getPreferredSize();
          BufferedImage im = new BufferedImage(d.width + 40, d.height + 40, BufferedImage.TYPE_INT_RGB);
          Graphics2D gr = im.createGraphics(); gr.setColor(new Color(0x6f8f3a)); gr.fillRect(0, 0, im.getWidth(), im.getHeight()); gr.dispose();
          paintOver(im, card, 20, 20);
          ImageIO.write(im, "png", new File(out, "aid_layout_hover_" + name + ".png"));
          // the pinned player aid
          bc.aids.clear(); bc.aidOff.clear(); bc.aids.add(u.id);
          BufferedImage all = snap(s);
          Rectangle2D r = bc.aidRects.get(u.id);
          if (r != null) {
            Point a0 = SwingUtilities.convertPoint(bc, new Point((int) r.getX(), (int) r.getY()), s.panel);
            ImageIO.write(crop(all, a0.x + (int) r.getWidth() / 2, a0.y + (int) r.getHeight() / 2, (int) r.getWidth() + 40, (int) r.getHeight() + 40, 1), "png", new File(out, "aid_layout_pinned_" + name + ".png"));
          }
          bc.aids.clear();
          System.out.println(name + ": hover card " + d.width + " x " + d.height + (r == null ? "" : ", pinned aid " + (int) r.getWidth() + " x " + (int) r.getHeight()));
        }
  }

  /** The closest French and Prussian units of a scenario, zoomed. */
  static void frpr(String file, String code) throws Exception {
    Game g = game(code);
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
    Piece fr = null, pr = null; int best = 99;
    for (Piece a : g.pieces()) for (Piece b : g.pieces()) {
      if (a.isLeader() || b.isLeader() || a.hex == null || b.hex == null || a.nation != Nation.FRENCH || b.nation != Nation.PRUSSIAN) continue;
      if (a.type.arm != Types.Arm.INFANTRY || b.type.arm != Types.Arm.INFANTRY) continue;
      int d = Board.distance(a.hex, b.hex); if (d < best) { best = d; fr = a; pr = b; }
    }
    if (fr == null) throw new IllegalStateException("no French and Prussian infantry in " + code);
    // render big, so the crop is at a good zoom
    GamePanel p = s.panel; p.refresh();
    int W = 1440, H = 875; p.setSize(W, H); Standalone.layout(p);
    BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics(); p.printAll(gr); gr.dispose();
    Point a = screen(s, fr.hex), b = screen(s, pr.hex);
    int zr = (int) Math.round(BoardCanvas.R * s.panel.board.scale);
    int w = Math.abs(a.x - b.x) + zr * 3, h = Math.abs(a.y - b.y) + zr * 3;
    ImageIO.write(crop(im, (a.x + b.x) / 2, (a.y + b.y) / 2, w, h, 3), "png", new File(file));
    System.out.println(code + ": French " + fr.type.code + " at " + g.board.coord(fr.hex) + ", Prussian " + pr.type.code + " at " + g.board.coord(pr.hex) + ", distance " + best
        + "; an infantry block's art px drawn " + String.format("%.4f", BoardCanvas.blockScale(fr, Art.get("mini_fre_LN.png")) * s.panel.board.scale) + " screen px");
  }
}

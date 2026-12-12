// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.ui.BoardCanvas.UnitState;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import javax.swing.*;

/**
 * The Highlighting Key, a Player Aids tab (Help › Highlighting Key until 0.1.288; Board colours until 0.1.189) (Mark, 11 Nov 2026): what each hex outline on the battlefield means, each state drawn as the board
 * draws it (BoardCanvas.paintState) on open ground and on the terrain tiles, in the order of priority (one state per hex,
 * the first that applies).
 */
public final class BoardColours {
  private BoardColours() {}
  /** The rows: each state, with the Grand Battery (drawn as a group of two hexes) after the Combined Arms partner. */
  static final String[] ROWS = { "ATTACKING", "TARGET", "PARTNER", "BATTERY", "MOVED", "ORDERED", "DONE" };
  /** The tiles shown under each state (null: open ground). */
  static final String[] TILES = { null, "tile_Forest.png", "tile_Hill.png", "tile_Town.png", "tile_River.png", "tile_SandQuarry.png" };
  static final Color GRASS = new Color(163, 190, 96);
  static final double K = 0.48;   // the sample hexes' scale (board R 75)
  static final int CELL_W = (int) Math.round(BoardCanvas.R * Math.sqrt(3) * K) + 6, CELL_H = (int) Math.round(BoardCanvas.R * 2 * K) + 6;
  static final int LABEL_W = 330, PAD = 12;

  static String label(String row) { return I18n.t("ui.colours." + row); }

  /** The chart as a picture. */
  public static BufferedImage chart() {
    int w = PAD * 2 + LABEL_W + CELL_W * (TILES.length + 1), h = PAD * 2 + CELL_H * ROWS.length;
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(new Color(0xf6f0dc)); g.fillRect(0, 0, w, h);
    g.setFont(new Font("SansSerif", Font.PLAIN, 13));
    for (int r = 0; r < ROWS.length; r++) {
      int y = PAD + r * CELL_H;
      g.setColor(new Color(0x2a1d0a));
      drawWrapped(g, label(ROWS[r]), PAD, y, LABEL_W - 10, CELL_H);
      boolean battery = ROWS[r].equals("BATTERY");
      for (int c = 0; c < TILES.length; c++) {
        if (battery && c > 0) break;   // the battery: one group of two hexes over the first cells
        double cx = PAD + LABEL_W + c * CELL_W + CELL_W / 2.0, cy = y + CELL_H / 2.0;
        AffineTransform at = g.getTransform();
        g.translate(cx, cy); g.scale(K, K);
        if (battery) {
          double dx = BoardCanvas.R * Math.sqrt(3);
          Point2D[] ps = { new Point2D.Double(0, 0), new Point2D.Double(dx, 0), new Point2D.Double(dx * 2, 0) };
          Area u = new Area();
          for (Point2D p : ps) { tile(g, p, null); u.add(new Area(hex(p, BoardCanvas.R + 1))); }
          for (Point2D p : ps) { g.setColor(new Color(60, 70, 30, 90)); g.setStroke(new BasicStroke(1.2f)); g.draw(hex(p, BoardCanvas.R)); }
          Area inner = new Area(u); inner.subtract(new Area(new BasicStroke(6f).createStrokedShape(u)));
          BoardCanvas.paintState(g, inner, UnitState.ATTACKING, false, false);
        } else {
          Point2D p = new Point2D.Double(0, 0);
          tile(g, p, TILES[c]);
          BoardCanvas.paintState(g, hex(p, BoardCanvas.R - 2), UnitState.valueOf(ROWS[r]), false, false);
        }
        g.setTransform(at);
      }
    }
    g.dispose();
    return im;
  }
  static void tile(Graphics2D g, Point2D p, String name) {
    Shape hp = hex(p, BoardCanvas.R);
    g.setColor(GRASS); g.fill(hp);
    BufferedImage t = name == null ? null : Art.get(name);
    if (t != null) {
      double w = BoardCanvas.R * Math.sqrt(3), h = BoardCanvas.R * 2;
      Shape old = g.getClip(); g.clip(hp);
      g.drawImage(t, (int) Math.round(p.getX() - w / 2), (int) Math.round(p.getY() - h / 2), (int) Math.round(w), (int) Math.round(h), null);
      g.setClip(old);
    }
  }
  static Path2D hex(Point2D p, double rr) {
    Path2D path = new Path2D.Double();
    for (int i = 0; i < 6; i++) {
      double a = Math.toRadians(60 * i - 30);
      double x = p.getX() + rr * Math.cos(a), y = p.getY() + rr * Math.sin(a);
      if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
    }
    path.closePath();
    return path;
  }
  static void drawWrapped(Graphics2D g, String s, int x, int y, int w, int h) {
    FontMetrics fm = g.getFontMetrics();
    java.util.List<String> lines = new java.util.ArrayList<>(); StringBuilder cur = new StringBuilder();
    for (String word : s.split(" ")) {
      String t = cur.length() == 0 ? word : cur + " " + word;
      if (fm.stringWidth(t) > w && cur.length() > 0) { lines.add(cur.toString()); cur = new StringBuilder(word); } else cur = new StringBuilder(t);
    }
    if (cur.length() > 0) lines.add(cur.toString());
    int lh = fm.getHeight(), y0 = y + (h - lh * lines.size()) / 2 + fm.getAscent();
    for (int i = 0; i < lines.size(); i++) g.drawString(lines.get(i), x, y0 + i * lh);
  }

  /** The key as a Player Aids tab (Mark, 1 Dec 2026: "the highlighting key can go on the player aid"): what the outlines
   *  mean, then the chart. */
  public static JComponent pane() {
    JPanel p = new JPanel(new BorderLayout(0, 8)); p.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
    BufferedImage im = chart();
    JLabel intro = new JLabel("<html><body style='width:" + (int) (im.getWidth() * 0.72) + "px'>" + I18n.t("ui.colours.intro") + "</body></html>");   // wrapped to the chart's width (CSS px are larger than the screen's)
    p.add(intro, BorderLayout.NORTH);
    JPanel chart = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); chart.add(new JLabel(new ImageIcon(im)));
    p.add(chart, BorderLayout.CENTER);
    JPanel top = new JPanel(new BorderLayout()); top.add(p, BorderLayout.NORTH);
    JScrollPane sp = new JScrollPane(top); sp.getVerticalScrollBar().setUnitIncrement(20); sp.setBorder(null);
    return sp;
  }
}

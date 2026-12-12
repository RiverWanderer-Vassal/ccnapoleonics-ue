// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;

/**
 * An objective's icon in the side bars (from the replay videos' victory banner widgets, Mark, 5 Nov 2026): the
 * objective hex's terrain on a hex in the side's colour while it scores (grey when not), a dashed gold ring (3 dashes a
 * side), an hourglass badge for a temporary banner, and a white tag with the hexes that can score ("ALL n" when the
 * whole group is one banner, "WIN" for a sudden-death objective).
 */
final class ObjIcon {
  private ObjIcon() {}
  static final Color RING = new Color(220, 185, 80);

  /** The counts' light army tint (the videos' design sheet: #FF9696 for a red army, #96BEFF for a blue one). */
  static Color tint(Color c) {
    if (c.getRed() > c.getBlue() + 40) return new Color(0xff9696);
    if (c.getBlue() > c.getRed() + 40) return new Color(0x96beff);
    return new Color((c.getRed() + 2 * 255) / 3, (c.getGreen() + 2 * 220) / 3, (c.getBlue() + 2 * 255) / 3);
  }
  static final Color GREY_RING = new Color(170, 170, 170);

  static Path2D hex(double cx, double cy, double r) {
    Path2D p = new Path2D.Double();
    for (int i = 0; i < 6; i++) { double a = Math.toRadians(60 * i - 90); double x = cx + r * Math.cos(a), y = cy + r * Math.sin(a); if (i == 0) p.moveTo(x, y); else p.lineTo(x, y); }
    p.closePath(); return p;
  }

  static void paint(Graphics2D g0, int x, int y, int size, BufferedImage tile, Color back, boolean temporary, String tag, float alpha) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    if (alpha < 1f) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
    double cx = x + size / 2.0, cy = y + size / 2.0, r = size / 2.0;
    g.setColor(back); g.fill(hex(cx, cy, r));
    if (tile != null) {
      double ir = r * 0.64; Path2D in = hex(cx, cy, ir);
      Graphics2D t = (Graphics2D) g.create(); t.clip(in);
      int tw = (int) Math.round(Math.sqrt(3) * ir), th = (int) Math.round(2 * ir);
      t.drawImage(tile, (int) Math.round(cx - tw / 2.0), (int) Math.round(cy - th / 2.0), tw, th, null);
      t.dispose();
    }
    float side = (float) r, dash = side / 5f;   // 3 dashes a side
    g.setColor(back.getRed() == back.getGreen() && back.getGreen() == back.getBlue() ? GREY_RING : RING);   // not scoring: the ring greys with the hex
    g.setStroke(new BasicStroke(Math.max(1.5f, size * 0.06f), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[] { dash, dash }, dash / 2));
    g.draw(hex(cx, cy, r * 0.94));
    if (temporary) {   // the hourglass badge, bottom right
      int b = Math.max(9, size * 2 / 5); int bx = x + size - b + 2, by = y + size - b + 2;
      g.setColor(new Color(0x2a1d0a)); g.fillOval(bx, by, b, b);
      g.setColor(RING); g.setStroke(new BasicStroke(1f)); g.drawOval(bx, by, b, b);
      Path2D hg = new Path2D.Double(); double m = b * 0.28;
      hg.moveTo(bx + m, by + m); hg.lineTo(bx + b - m, by + m); hg.lineTo(bx + m, by + b - m); hg.lineTo(bx + b - m, by + b - m); hg.closePath();
      g.setColor(new Color(0xf3ecd6)); g.fill(hg);
    }
    if (tag != null) {   // the white tag, top right
      Font f = new Font("SansSerif", Font.BOLD, Math.max(8, size / 3));
      g.setFont(f); FontMetrics fm = g.getFontMetrics();
      int tw = fm.stringWidth(tag) + 5, th = fm.getAscent() + 1, tx = x + size - tw + 3, ty = y - 2;
      boolean gold = tag.startsWith("ALL") || tag.equals("WIN");
      g.setColor(gold ? new Color(0xf0c03a) : Color.WHITE); g.fillRoundRect(tx, ty, tw, th, 5, 5);
      g.setColor(new Color(0x101216)); g.drawString(tag, tx + 3, ty + fm.getAscent() - 1);
    }
    g.dispose();
  }
}

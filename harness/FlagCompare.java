// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * The ignore-flag icons beside the Army Reference Card's own (Mark, 11 Nov 2026): for 1 and 2 flags, the card's icon,
 * the icon before 11 Nov and the one now, at the mini aid's shown size and at 4x. The card's icons are crops of the
 * 300 dpi card (GMT art: kept out of the repo), passed in.
 *   javac -cp "build/mod:$V/*" -d /tmp/fc harness/FlagCompare.java
 *   java -Djava.awt.headless=true -cp "/tmp/fc:build/mod:$V/*" ccnue.ui.FlagCompare <one flag crop> <two flags crop> <out.png>
 */
public final class FlagCompare {
  public static void main(String[] a) throws Exception {
    BufferedImage arc1 = ImageIO.read(new File(a[0])), arc2 = ImageIO.read(new File(a[1]));
    int h = AidIcons.FLAGS_H;
    BufferedImage[][] rows = {
      { shown(arc1, h), shown(old(1), h), shown(neu(1), h) },
      { shown(arc2, h), shown(old(2), h), shown(neu(2), h) } };
    String[] heads = { "Army Reference Card", "before (11 Nov)", "now" };
    int cellW = 0; for (BufferedImage[] r : rows) for (BufferedImage im : r) cellW = Math.max(cellW, im.getWidth());
    int z = 4, col = cellW * z + 40, labelW = 70, small = cellW + 40, top = 34, rowH = h * z + 50;
    int W = labelW + 3 * small + 30 + 3 * col, H = top + 2 * rowH + 10;
    BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = out.createGraphics(); g.setColor(Color.WHITE); g.fillRect(0, 0, W, H);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(Color.DARK_GRAY); g.setFont(new Font("SansSerif", Font.BOLD, 13));
    g.drawString("shown size (" + h + " px high)", labelW, 18);
    int zx = labelW + 3 * small + 30;
    for (int i = 0; i < 3; i++) g.drawString(heads[i] + ", 4x", zx + i * col, 18);
    for (int r = 0; r < 2; r++) {
      int y = top + r * rowH;
      g.setColor(Color.DARK_GRAY); g.drawString(r == 0 ? "1 Flag" : "2 Flags", 8, y + h * z / 2);
      // at the shown size: the card's, before, now in a strip as in a mini aid cell
      g.setFont(new Font("SansSerif", Font.PLAIN, 11));
      for (int i = 0; i < 3; i++) { int sx = labelW + i * small, sy = y + h * z / 2 - h; g.drawImage(rows[r][i], sx, sy, null); g.setColor(Color.GRAY); g.drawString(i == 0 ? "card" : i == 1 ? "before" : "now", sx, sy + h + 14); }
      g.setFont(new Font("SansSerif", Font.BOLD, 13));
      for (int i = 0; i < 3; i++) {
        BufferedImage im = rows[r][i];
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(im, zx + i * col, y, im.getWidth() * z, im.getHeight() * z, null);
        g.setColor(new Color(220, 220, 220)); g.drawRect(zx + i * col - 1, y - 1, im.getWidth() * z + 1, im.getHeight() * z + 1);
      }
    }
    g.dispose();
    ImageIO.write(out, "png", new File(a[2]));
    // and large, from the vector itself (no pixels): the shape at 8x the shown size
    BufferedImage big = new BufferedImage((int) AidIcons.flagsWidth(1, h * 8) + (int) AidIcons.flagsWidth(2, h * 8) + 60, h * 8 + 20, BufferedImage.TYPE_INT_RGB);
    Graphics2D bg = big.createGraphics(); bg.setColor(Color.WHITE); bg.fillRect(0, 0, big.getWidth(), big.getHeight());
    AidIcons.paintFlags(bg, 1, 10, 10, h * 8, 1); AidIcons.paintFlags(bg, 2, 40 + AidIcons.flagsWidth(1, h * 8), 10, h * 8, 1); bg.dispose();
    ImageIO.write(big, "png", new File(a[2].replace(".png", "_vector.png")));
  }
  /** As the mini aid shows it: drawn at twice the size, shown at half (Swing's HTML image view). */
  static BufferedImage shown(BufferedImage im2x, int h) {
    int w = (int) Math.round(im2x.getWidth() * (double) h / im2x.getHeight());
    BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = o.createGraphics(); g.setColor(Color.WHITE); g.fillRect(0, 0, w, h);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.drawImage(im2x, 0, 0, w, h, null); g.dispose();
    return o;
  }
  static BufferedImage neu(int n) {
    int hh = AidIcons.FLAGS_H * 2, w = (int) Math.ceil(AidIcons.flagsWidth(n, hh));
    BufferedImage im = new BufferedImage(w, hh, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = im.createGraphics(); AidIcons.paintFlags(g, n, 0, 0, hh, 0.5); g.dispose();
    return im;
  }
  /** The icon before 11 Nov 2026 (AidIcons.flags as it was): a flag in a 28 x 28 box, one per flag, 34 px apart at 2x. */
  static BufferedImage old(int k) {
    int one = 52, step = 34, w = one + (k - 1) * step;
    BufferedImage im = new BufferedImage(w, 48, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    BufferedImage big = new BufferedImage(one, 48, BufferedImage.TYPE_INT_ARGB);
    Graphics2D bg = big.createGraphics(); bg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    bg.scale(one / 28.0, 48 / 28.0);
    bg.setColor(new Color(0x30, 0x30, 0x30)); bg.setStroke(new BasicStroke(2f)); bg.draw(new Line2D.Double(7, 4, 9, 26));
    Path2D cloth = new Path2D.Double(); cloth.moveTo(8, 5); cloth.curveTo(14, 3, 19, 8, 25, 6); cloth.lineTo(25, 17); cloth.curveTo(19, 19, 14, 14, 9, 17); cloth.closePath();
    bg.fill(cloth);
    bg.setColor(new Color(0xd0, 0x20, 0x20)); bg.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    bg.draw(new Line2D.Double(3, 3, 26, 25)); bg.draw(new Line2D.Double(26, 3, 3, 25)); bg.dispose();
    for (int i = k - 1; i >= 0; i--) g.drawImage(big, i * step, 0, null);
    g.dispose();
    return im;
  }
}

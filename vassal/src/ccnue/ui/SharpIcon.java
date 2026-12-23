// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.ImageIcon;

/**
 * A picture shown smaller than its art that stays sharp on a scaled (HiDPI) screen (Mark, 23 Dec 2026, after Allan's
 * blurry Ney card: "Anything else blurry on scaled screens??"). A plain {@code new ImageIcon(im.getScaledInstance(w, h))}
 * is scaled down to w x h first, then the screen scales that small copy up again (125%, 150%, 200%): soft. This icon is
 * the same w x h on the page and draws exactly as before at 100%; on a scaled screen it draws a copy made once from the
 * full art at the screen's own pixel size (never larger than the art), so it costs no more to paint than the plain icon.
 * Core candidate (cc-ue-core docs/seeding.md, "Sharp icons on scaled screens"): no game types here.
 */
public final class SharpIcon extends ImageIcon {
  private final BufferedImage full;
  private final int w, h;
  /** The copy at the screen's size, and the screen scale it was made for. */
  private BufferedImage dev; private double devScale;

  private SharpIcon(BufferedImage full, Image small, int w, int h) { super(small); this.full = full; this.w = w; this.h = h; }

  /** The art at w x h (smoothly scaled, as before), sharp on a scaled screen; null for no art. */
  public static ImageIcon of(BufferedImage im, int w, int h) {
    if (im == null) return null;
    w = Math.max(1, w); h = Math.max(1, h);
    return new SharpIcon(im, im.getScaledInstance(w, h, Image.SCALE_SMOOTH), w, h);
  }
  /** The same with the 100% copy already made (small is im at w x h). */
  static ImageIcon of(BufferedImage im, BufferedImage small) {
    if (im == null || small == null) return small == null ? null : new ImageIcon(small);
    return new SharpIcon(im, small, small.getWidth(), small.getHeight());
  }
  /** The art at h pixels high, its width in proportion. */
  public static ImageIcon high(BufferedImage im, int h) { return im == null ? null : of(im, Math.max(1, im.getWidth() * h / Math.max(1, im.getHeight())), h); }

  @Override public int getIconWidth() { return w; }
  @Override public int getIconHeight() { return h; }

  @Override public synchronized void paintIcon(Component c, Graphics g, int x, int y) {
    double s = g instanceof Graphics2D ? ((Graphics2D) g).getTransform().getScaleX() : 1;
    if (s <= 1.05 || full.getWidth() <= w * 1.05) { super.paintIcon(c, g, x, y); return; }
    if (dev == null || devScale != s) {
      int dw = (int) Math.round(w * s), dh = (int) Math.round(h * s);
      dev = dw >= full.getWidth() || dh >= full.getHeight() ? full : Magnifier.scaledNow(full, dw, dh);
      devScale = s;
    }
    Graphics2D g2 = (Graphics2D) g.create();
    try {
      g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g2.drawImage(dev, x, y, w, h, null);
    } finally { g2.dispose(); }
  }
}

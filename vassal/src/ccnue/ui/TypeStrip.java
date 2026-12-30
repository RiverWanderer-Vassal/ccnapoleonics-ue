// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.image.BufferedImage;

/**
 * The unit-type strip at the foot of a unit's sticker (the coloured band naming the type: LINE, HEAVY, HORSE ...), its
 * name centred in it across and down, by one rule for every type and nation (Mark, 30 Dec 2026, on the proof sheet:
 * "the CCN unit name "HEAVY" is not centre within the label coloured band and is different between french and british
 * (should be standard)"). The stickers come from GMT's 2026 Army Reference Cards, where the name sits a pixel or two
 * off in places and differently from sheet to sheet; the band is found from its colour, the name is the ink in it, and
 * the name is put back in the middle of the band. Applied once, as the art loads (Art.get), so every view, hover and
 * sheet shows the same sticker.
 */
final class TypeStrip {
  private TypeStrip() {}
  static String why = "";   // the last centre()'s outcome, for the harness

  static boolean applies(String name) { return (name.startsWith("label_") || name.startsWith("mini_")) && !name.contains("_LDR") && name.endsWith(".png"); }

  static double share(BufferedImage im, int y, int x0, int x1, int c) {
    int n = 0; for (int x = x0; x <= x1; x++) if (dist(im.getRGB(x, y), c) < 40) n++; return n / (double) (x1 - x0 + 1);
  }
  static int colInk(BufferedImage im, int x, int y0, int y1, int base) {
    int n = 0; for (int y = y0; y <= y1; y++) if (dist(im.getRGB(x, y), base) >= 120) n++; return n;
  }
  static int inkIn(BufferedImage im, int y, int x0, int x1, int base) {
    int n = 0; for (int x = x0; x <= x1; x++) if (dist(im.getRGB(x, y), base) >= 120) n++; return n;
  }
  static int dist(int a, int b) {
    return Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)) + Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)) + Math.abs((a & 255) - (b & 255));
  }

  /** The sticker (or block picture) with its type name centred in the strip; the picture as it was when no clear strip
   *  or name is found. The strip is the run of one colour above the foot at a quarter and at three quarters across
   *  (on a block picture, inside its border), as wide as that colour goes along its middle row. */
  static BufferedImage centre(BufferedImage src) {
    if (src == null) return null;
    int w = src.getWidth(), h = src.getHeight();
    if (w < 20 || h < 20) return src;
    int[] run = null;
    double[][] cols = { { 0.05, 0.95 }, { 0.12, 0.88 }, { 0.22, 0.70 }, { 0.07, 0.80 }, { 0.09, 0.76 } };   // clear of a long name, or of a block's border
    for (double[] c : cols) {
      int xa = (int) (w * c[0]), xb = (int) (w * c[1]);
      for (int foot = h - 1; foot > h * 0.7 && run == null; foot--) {   // up past any border or block edge under the strip
        int t = foot, base = src.getRGB(xa, foot - 1);
        if (dist(src.getRGB(xa, foot), base) >= 40) continue;
        while (t > 0 && dist(src.getRGB(xa, t - 1), base) < 40) t--;
        int len = foot - t + 1;
        if (len < h * 0.08 || len > h * 0.30) continue;
        if (dist(src.getRGB(xb, foot), base) >= 40 || dist(src.getRGB(xb, (t + foot) / 2), base) >= 40) continue;
        int tb = foot;
        while (tb > 0 && dist(src.getRGB(xb, tb - 1), base) < 40) tb--;
        if (Math.abs(tb - t) > 1) continue;
        // its top: the last row up that is mostly the strip's colour (a name never covers four fifths of it; the picture
        // above, even where it reaches down into the strip, is mostly its own ground); its first row often blends
        int bc = src.getRGB(xa, (Math.max(t, tb) + foot) / 2), top = foot;
        while (top > 0 && share(src, top - 1, xa, xb, bc) >= 0.2) top--;
        if (dist(src.getRGB(xa, top), bc) >= 25) top++;
        if (foot - top + 1 < h * 0.08 || foot - top + 1 > h * 0.30) continue;
        run = new int[] { top, foot, bc, xa, xb };
      }
      if (run != null) break;
    }
    if (run == null) { why = "no strip"; return src; }
    int top = run[0], bottom = run[1], base = run[2], band = bottom - top + 1;
    int left = run[3], right = run[4], row = top + 1;   // the band's ends along its top row
    while (left > 0 && dist(src.getRGB(left - 1, row), base) < 40) left--;
    while (right < w - 1 && dist(src.getRGB(right + 1, row), base) < 40) right++;
    if (right - left < w * 0.5) { why = "narrow"; return src; }
    // the name: the rows of ink round the strip's middle, up to an empty row either way (the picture above may reach
    // down into the strip's first rows: that is left where it is)
    int[] ink = new int[h], ia = new int[h], ib = new int[h];
    for (int y = top; y <= bottom; y++) {
      ia[y] = w; ib[y] = -1;
      for (int x = left; x <= right; x++) if (dist(src.getRGB(x, y), base) >= 120) { ink[y]++; ia[y] = Math.min(ia[y], x); ib[y] = Math.max(ib[y], x); }
    }
    int mid = (top + bottom) / 2;
    if (ink[mid] < 2) { why = "no name"; return src; }
    int x0 = w, x1 = -1;   // across: from the name's middle rows, which the picture above never reaches
    for (int y = Math.max(top, mid - 1); y <= Math.min(bottom, mid + 1); y++) if (ink[y] > 0) { x0 = Math.min(x0, ia[y]); x1 = Math.max(x1, ib[y]); }
    if (x1 - x0 < 4) { why = "no name"; return src; }
    int y0 = mid, y1 = mid;   // down: the rows with ink under the name, up to an empty one either way
    while (y0 > top && inkIn(src, y0 - 1, x0, x1, base) >= 2) y0--;
    while (y1 < bottom && inkIn(src, y1 + 1, x0, x1, base) >= 2) y1++;
    // the picture above reaches down to the name (no clear row between them inside the strip): left as it is
    if (y0 <= top || inkIn(src, y0 - 1, x0, x1, base) > 0) { why = "touching above " + (y0 - top) + "/" + band; return src; }
    if (y1 >= bottom) { why = "touching below " + (y0 - top) + "/" + band; return src; }
    // out to the ends of its letters (a T's bar reaches past the middle rows' ink), then its soft edge
    while (x0 > left && colInk(src, x0 - 1, y0, y1, base) > 0) x0--;
    while (x1 < right && colInk(src, x1 + 1, y0, y1, base) > 0) x1++;
    x0 = Math.max(left, x0 - 1); x1 = Math.min(right, x1 + 1); y0--; y1++;
    int tw = x1 - x0 + 1, th = y1 - y0 + 1;
    double ex = left + (right - left + 1 - tw) / 2.0, ey = top + (band - th) / 2.0;   // where it belongs; half a pixel off is centred
    int nx = Math.abs(ex - x0) <= 0.5 ? x0 : (int) Math.round(ex), ny = Math.abs(ey - y0) <= 0.5 ? y0 : (int) Math.round(ey);
    if (nx == x0 && ny == y0) { why = "centred"; return src; }
    why = "moved " + (nx - x0) + "," + (ny - y0);
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) out.setRGB(x, y, src.getRGB(x, y));
    for (int y = y0; y <= y1; y++) { int c = src.getRGB(left, y) | 0xFF000000; for (int x = Math.max(left, x0 - 2); x <= Math.min(right, x1 + 2); x++) out.setRGB(x, y, c); }   // the name's old place (and its faintest edge), each row its own shade
    for (int y = 0; y < th; y++) for (int x = 0; x < tw; x++) {
      int ty = ny + y, tx = nx + x;
      if (tx >= left && tx <= right && ty >= top && ty <= bottom) out.setRGB(tx, ty, src.getRGB(x0 + x, y0 + y));
    }
    return out;
  }
}

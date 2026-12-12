// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * The Army Reference Card iconography for the mini aids, drawn at popup size: the battle die (dice modifiers, shown in
 * an orange cell with "+1 die" / "−1 die") and the crossed-out flag (flags the unit may ignore). Swing HTML needs an
 * image URL, so each icon is written once to a temporary file.
 */
final class AidIcons {
  private AidIcons() {}
  private static String die, bigDie, flag;
  static final String MOD_BG = "#f8c896";   // the cards' orange modifier cell

  /** {@code <img>} of the battle die. */
  static synchronized String die() { if (die == null) die = img("die", drawDie(), "bottom"); return die; }   // on the text's baseline: centred on the small "+1" (Mark, 4 Nov 2026)
  /** {@code <img>} of the battle die a size up, for the modifier under a dice number (Mark, 11 Nov 2026, layout D). */
  static synchronized String bigDie() {
    if (bigDie == null) {
      BufferedImage im = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB); Graphics2D g = im.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); paintBattleDie(g, 20, 20, 40); g.dispose();
      bigDie = img("bigdie", im, "middle");
    }
    return bigDie;
  }
  /** A modifier under a dice number: the larger die and "+1" / "−1", optionally "vs Inf"; empty for 0. */
  static String bigMod(int n, String suffix) {
    if (n == 0) return "";
    return "<font size=4 color='" + (n < 0 ? "#b01818" : "#1a5a1a") + "'>" + bigDie() + "<b><i>" + (n > 0 ? "+" + n : "−" + (-n)) + "</i></b>"
        + (suffix == null ? "" : "</font><font size=3 color='" + (n < 0 ? "#b01818" : "#1a5a1a") + "'> " + suffix) + "</font>";
  }
  /** {@code <img>} of the crossed-out flag. */
  static synchronized String flag() { if (flag == null) flag = img("flag", drawFlag()); return flag; }

  private static final java.util.Map<Integer, String> FLAGS = new java.util.HashMap<>();
  /** The shown height of the flags icon in the mini aids (px); drawn at twice that for crisp edges. */
  static final int FLAGS_H = 24;
  /**
   * The flags a unit may ignore, as the 2026 Army Reference Cards show them (Mark, 11 Nov 2026): one flag crossed out
   * for "1 Flag", two overlapping flags under one cross for "2 Flags" ({@link #paintFlags}).
   */
  static synchronized String flags(int n) {
    return FLAGS.computeIfAbsent(n, k -> {
      int h = FLAGS_H * 2, w = (int) Math.ceil(flagsWidth(k, h));
      BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = im.createGraphics();
      paintFlags(g, k, 0, 0, h, FLAGS_H / (double) h);
      g.dispose();
      return img("flags" + k, im);
    });
  }
  /** A modifier as on the cards: die icon and "+1" / "−1", optionally "if moved"; empty for 0. */
  static String mod(int n, String suffix) {
    if (n == 0) return "";
    return "<font color='" + (n < 0 ? "#b01818" : "#1a5a1a") + "'>" + die() + "<b><i>" + (n > 0 ? "+" + n : "−" + (-n)) + "</i></b>"
        + (suffix == null ? "" : " " + suffix) + "</font>";   // "vs Inf" the size of the "+1" (Mark, 4 Nov 2026)
  }

  private static final java.util.Map<String, String> COUNTERS = new java.util.HashMap<>();
  /** A counter's picture for a hover (Mark, 19 Nov 2026: the side-bar icons "need to support mouseover"): the art as it
   *  is, shown at most px across. */
  static synchronized String counter(String name, BufferedImage im, int px) {
    if (im == null || im.getWidth() <= 1) return "";
    return COUNTERS.computeIfAbsent(name + px, k -> {
      try {
        File f = File.createTempFile("ccnue_" + name, ".png"); f.deleteOnExit();
        double sc = Math.min(1.0, px / (double) Math.max(im.getWidth(), im.getHeight()));
        int w = (int) Math.round(im.getWidth() * sc), h = (int) Math.round(im.getHeight() * sc);
        BufferedImage out = im;
        if (sc < 1) {   // scaled here, area-averaged (the tooltip's own scaling is nearest-neighbour)
          out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
          java.awt.Graphics2D g2 = out.createGraphics(); g2.drawImage(im.getScaledInstance(w, h, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null); g2.dispose();
        }
        ImageIO.write(out, "png", f);
        return "<img src='" + f.toURI() + "' width=" + w + " height=" + h + ">";
      } catch (Exception e) { return ""; }
    });
  }
  private static String img(String name, BufferedImage im) { return img(name, im, "middle"); }
  private static String img(String name, BufferedImage im, String align) {
    try {
      File f = File.createTempFile("ccnue_" + name, ".png"); f.deleteOnExit();
      ImageIO.write(im, "png", f);
      return "<img src='" + f.toURI() + "' width=" + im.getWidth() / 2 + " height=" + im.getHeight() / 2 + " align=" + align + ">";
    } catch (Exception e) { return ""; }
  }

  // drawn at twice the shown size, for crisp edges
  private static BufferedImage drawDie() {
    BufferedImage im = new BufferedImage(28, 28, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    paintBattleDie(g, 14, 14, 28);
    g.dispose();
    return im;
  }
  /** The Army Reference Card's battle die (dark top with crossed sabres, blue and yellow sides), centred on cx, cy, size px. */
  static void paintBattleDie(Graphics2D g, double cx0, double cy0, double size) {
    double k = size / 28.0, cx = cx0, top = cy0 - 14 * k + 2 * k, w = 11 * k, h = 6.5 * k, side = 13 * k;
    Path2D topF = new Path2D.Double(); topF.moveTo(cx, top); topF.lineTo(cx + w, top + h); topF.lineTo(cx, top + 2 * h); topF.lineTo(cx - w, top + h); topF.closePath();
    Path2D left = new Path2D.Double(); left.moveTo(cx - w, top + h); left.lineTo(cx, top + 2 * h); left.lineTo(cx, top + 2 * h + side); left.lineTo(cx - w, top + h + side); left.closePath();
    Path2D right = new Path2D.Double(); right.moveTo(cx + w, top + h); right.lineTo(cx, top + 2 * h); right.lineTo(cx, top + 2 * h + side); right.lineTo(cx + w, top + h + side); right.closePath();
    g.setColor(new Color(0x22, 0x22, 0x22)); g.fill(topF);
    g.setColor(new Color(0x3f, 0xa9, 0xe0)); g.fill(left);
    g.setColor(new Color(0xf2, 0xd2, 0x1b)); g.fill(right);
    g.setColor(Color.WHITE); g.setStroke(new BasicStroke((float) (1.4 * k)));   // crossed sabres on the top face
    g.draw(new Line2D.Double(cx - 5 * k, top + h - 2 * k, cx + 5 * k, top + h + 2 * k)); g.draw(new Line2D.Double(cx + 5 * k, top + h - 2 * k, cx - 5 * k, top + h + 2 * k));
    g.setColor(new Color(0x22, 0x22, 0x22)); g.setStroke(new BasicStroke((float) (1.8 * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(topF); g.draw(left); g.draw(right);
  }
  private static BufferedImage drawFlag() {
    BufferedImage im = new BufferedImage(28, 28, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = im.createGraphics();
    paintFlags(g, 1, (28 - flagsWidth(1, 28)) / 2, 0, 28, 1);
    g.dispose();
    return im;
  }

  // ---------------------------------------------------------------- the crossed-out flag of the Army Reference Cards
  /*
   * Traced from the 2026 Army Reference Cards at 300 dpi (Mark, 11 Nov 2026: "the banner part of the flag seems less
   * square and the flags not angled forward so much"): the coordinates below are the cards' own pixels. The staff leans
   * forward (0.26 across for each 1 down) with a spear head and two cords hanging behind it; the banner is near square
   * (about 56 wide, 50 high), its fly edge leaning further. "1 Flag" has the single flag with its fly drooping; "2 Flags"
   * two flags with a flat-topped banner, the second 50 px to the right and over the first (a white edge where its staff
   * and cords cross the first banner), under one red cross (#ED1C24, round ends) centred on the pair.
   */
  static final Color FLAG_INK = new Color(0x23, 0x1f, 0x20), CROSS_RED = new Color(0xed, 0x1c, 0x24);
  /** The single flag's box, staff, banner, cords and cross. */
  private static final double[] ONE_BOX = { 35, 20, 123, 107 };
  private static final double ONE_TIP_Y = 21, ONE_STAFF_X = 45, ONE_FOOT_Y = 105, ONE_LEAN = 0.27;
  private static final double[] ONE_CLOTH = { 49, 37, 75, 37, 82, 42, 90, 47, 99, 50, 103, 60, 110, 72, 116, 80, 121, 89, 114, 87.5, 108, 86, 93, 84, 78, 84, 73, 85, 69, 87, 62.6, 87 };
  private static final double[][] ONE_CORDS = { { 47, 38, 44, 40, 41, 44, 40, 48, 38.5, 52, 37.5, 57, 37, 63, 37.5, 69, 38.5, 72, 40, 76, 41, 80 },
      { 47.5, 39, 46, 42, 45, 45, 44, 50, 43.5, 56, 43, 62, 43.5, 67, 44.5, 72, 46, 76, 48, 80, 49, 83, 50, 86 } };
  private static final double[] ONE_CROSS = { 41.5, 27.5, 116.5, 102 };
  /** The pair's first flag (the second is the same, PAIR_STEP to the right), box and cross. */
  private static final double[] PAIR_BOX = { 10, 29, 148, 118 };
  private static final double PAIR_TIP_Y = 31, PAIR_STAFF_X = 21.5, PAIR_FOOT_Y = 115, PAIR_LEAN = 0.26, PAIR_STEP = 50;
  private static final double[] PAIR_CLOTH = { 24.5, 47.5, 50, 48, 55, 50, 58, 53, 64, 56, 72, 58, 75, 61, 78, 68, 85, 80, 91, 90, 96, 99, 92, 98, 86, 96, 60, 95, 47, 97, 43, 98, 38.9, 98 };
  private static final double[][] PAIR_CORDS = { { 22, 49, 19, 51, 17, 54, 15, 59, 14, 63, 13, 68, 12.5, 73, 13, 77, 14, 81, 15, 84, 16.5, 87, 17, 89 },
      { 23, 50, 21.5, 54, 20, 59, 19.5, 64, 19, 70, 19.5, 76, 20.5, 80, 21.5, 84, 22.5, 87, 24, 90, 26, 95 } };
  private static final double[] PAIR_CROSS = { 44, 37.5, 119, 112 };
  private static final double CROSS_W = 5.8, STAFF_W = 3, CORD_W = 1.1, KNOB_R = 1.5;

  /** The width of the icon for n flags drawn h px high. */
  static double flagsWidth(int n, double h) {
    double[] b = n <= 1 ? ONE_BOX : PAIR_BOX;
    double w = b[2] - b[0] + (n <= 1 ? 0 : (n - 2) * PAIR_STEP);
    return w * h / (b[3] - b[1]);
  }
  /**
   * The crossed-out flags for n flags, as on the Army Reference Cards, h px high with its top left at x, y. {@code shown}
   * is the size it is finally seen at relative to h (0.5 for an image drawn at twice its shown size): the thin cords and
   * the staff are kept at least a readable width there.
   */
  static void paintFlags(Graphics2D g0, int n, double x, double y, double h, double shown) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    boolean one = n <= 1;
    double[] box = one ? ONE_BOX : PAIR_BOX;
    double k = h / (box[3] - box[1]), px = 1 / (k * Math.max(0.05, shown));   // one shown pixel, in card pixels
    g.translate(x, y); g.scale(k, k); g.translate(-box[0], -box[1]);
    float staffW = (float) Math.max(STAFF_W, 0.95 * px), cordW = (float) Math.max(CORD_W, 0.6 * px), halo = (float) Math.max(2.2, 0.9 * px);
    int count = one ? 1 : Math.max(2, n);
    for (int i = 0; i < count; i++) {
      double dx = one ? 0 : i * PAIR_STEP;
      Graphics2D f = (Graphics2D) g.create(); f.translate(dx, 0);
      Shape cloth = poly(one ? ONE_CLOTH : PAIR_CLOTH);
      double tipY = one ? ONE_TIP_Y : PAIR_TIP_Y, sx = one ? ONE_STAFF_X : PAIR_STAFF_X, foot = one ? ONE_FOOT_Y : PAIR_FOOT_Y, lean = one ? ONE_LEAN : PAIR_LEAN;
      Shape staff = new Line2D.Double(sx, tipY + 6, sx + lean * (foot - tipY), foot);
      Shape head = spearHead(sx, tipY, lean, one ? 1.1 : 1);
      List<Shape> cords = new ArrayList<>(); List<Shape> knobs = new ArrayList<>();
      for (double[] c : one ? ONE_CORDS : PAIR_CORDS) {
        cords.add(curve(c)); double ex = c[c.length - 2], ey = c[c.length - 1], r = Math.max(KNOB_R, 0.7 * px);
        knobs.add(new Ellipse2D.Double(ex - r, ey - r * 0.6, 2 * r, 2 * r));
      }
      if (i > 0) {   // over the flag before it: a white edge where its staff and cords cross that banner
        f.setColor(Color.WHITE);
        f.setStroke(new BasicStroke(staffW + 2 * halo, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND)); f.draw(staff);
        f.setStroke(new BasicStroke(cordW + 2 * halo, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); for (Shape c : cords) f.draw(c);
        f.setStroke(new BasicStroke(2 * halo, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); f.draw(head); for (Shape kb : knobs) f.draw(kb);
        f.fill(head); for (Shape kb : knobs) f.fill(kb);
        f.setStroke(new BasicStroke(halo, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); f.draw(cloth);
      }
      f.setColor(FLAG_INK);
      f.fill(cloth);
      f.setStroke(new BasicStroke(0.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); f.draw(cloth);   // closes antialiasing seams along the staff
      f.setStroke(new BasicStroke(staffW, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND)); f.draw(staff);
      f.fill(head);
      f.setStroke(new BasicStroke(cordW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); for (Shape c : cords) f.draw(c);
      for (Shape kb : knobs) f.fill(kb);
      f.dispose();
    }
    double[] c = one ? ONE_CROSS : PAIR_CROSS;
    double shift = one ? 0 : (count - 2) * PAIR_STEP / 2.0;   // centred on all the flags
    g.setColor(CROSS_RED); g.setStroke(new BasicStroke((float) Math.max(CROSS_W, 1.3 * px), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(new Line2D.Double(c[0] + shift, c[1], c[2] + shift, c[3])); g.draw(new Line2D.Double(c[2] + shift, c[1], c[0] + shift, c[3]));
    g.dispose();
  }
  /** The staff's spear head: a narrow leaf from the tip along the staff (lean across per 1 down). */
  private static Shape spearHead(double x, double tipY, double lean, double s) {
    double len = 15 * s, wide = 2.6 * s, ux = lean / Math.hypot(lean, 1), uy = 1 / Math.hypot(lean, 1), nx = uy, ny = -ux;
    Path2D p = new Path2D.Double();
    p.moveTo(x, tipY);
    p.quadTo(x + ux * len * 0.45 - nx * wide * 1.2, tipY + uy * len * 0.45 - ny * wide * 1.2, x + ux * len - nx * 1.5, tipY + uy * len - ny * 1.5);
    p.lineTo(x + ux * len + nx * 1.5, tipY + uy * len + ny * 1.5);
    p.quadTo(x + ux * len * 0.45 + nx * wide * 1.2, tipY + uy * len * 0.45 + ny * wide * 1.2, x, tipY);
    p.closePath();
    return p;
  }
  private static Shape poly(double[] pts) {
    Path2D p = new Path2D.Double(); p.moveTo(pts[0], pts[1]);
    for (int i = 2; i < pts.length; i += 2) p.lineTo(pts[i], pts[i + 1]);
    p.closePath(); return p;
  }
  /** A smooth line through the points (Catmull-Rom as cubic segments). */
  private static Shape curve(double[] q) {
    int n = q.length / 2; Path2D p = new Path2D.Double(); p.moveTo(q[0], q[1]);
    for (int i = 0; i < n - 1; i++) {
      int a = Math.max(0, i - 1), b = i, c = i + 1, d = Math.min(n - 1, i + 2);
      double c1x = q[2 * b] + (q[2 * c] - q[2 * a]) / 6, c1y = q[2 * b + 1] + (q[2 * c + 1] - q[2 * a + 1]) / 6;
      double c2x = q[2 * c] - (q[2 * d] - q[2 * b]) / 6, c2y = q[2 * c + 1] - (q[2 * d + 1] - q[2 * b + 1]) / 6;
      p.curveTo(c1x, c1y, c2x, c2y, q[2 * c], q[2 * c + 1]);
    }
    return p;
  }
}

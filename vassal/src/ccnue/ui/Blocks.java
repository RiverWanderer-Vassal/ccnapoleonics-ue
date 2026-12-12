// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.Types.Nation;
import java.awt.*;
import javax.swing.*;

/**
 * A unit's blocks as the printed Army Reference Cards draw them (2026 GMT aids, Mark, 4 Nov 2026): flat squares in the
 * army's block colour with a thin dark edge, in a column beside the unit label, at the cards' proportions against the
 * army's line infantry label; five blocks put two side by side on top and six go in three pairs, as the cards do.
 * Blocks lost are drawn as empty outlines.
 */
public final class Blocks extends JComponent {
  /** The block colour on each army's card (sampled from the cards). */
  public static Color fill(Nation n) {
    if (n == null) return new Color(0x909090);
    switch (n) {
      case FRENCH: return new Color(0, 143, 213); case BRITISH: return new Color(208, 36, 40); case PORTUGUESE: return new Color(151, 114, 70);
      case SPANISH: return new Color(255, 200, 10); case RUSSIAN: return new Color(108, 157, 48); case AUSTRIAN: return Color.WHITE;
      case PRUSSIAN: return new Color(149, 150, 153); default: return new Color(0x909090);
    }
  }
  static Color edge(Nation n) { Color f = fill(n); return n == Nation.AUSTRIAN || n == Nation.PRUSSIAN ? new Color(33, 33, 35) : new Color(f.getRed() / 4 + 15, f.getGreen() / 4 + 15, f.getBlue() / 4 + 15); }
  /** As text for an HTML aid: one square per block in the army's colour (lost blocks hollow and grey). */
  public static String html(Nation n, int now, int max) {
    Color f = fill(n); boolean light = n == Nation.AUSTRIAN;
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < max; i++)
      sb.append(i < now ? (light ? "<font color='#222222'>&#x25A1;</font>" : String.format("<font color='#%06x'>&#x25A0;</font>", f.getRGB() & 0xffffff)) : "<font color='#bbbbbb'>&#x25A1;</font>");
    return sb.toString();
  }

  final Nation nation; final int now, max; final int size, pitch;
  /** On the 2026 Army Reference Cards a block (with its edge) is 0.20 of the label's height and a block with its gap
   *  0.26, so four blocks span the label exactly (measured on the British card at 300 dpi: label 189 px, block 38, pitch 49). */
  static final double SIZE = 0.20, PITCH = 0.26;
  /** Rows of blocks as the cards lay them out: up to 4 in a column; 5 as a T, two side by side on top and three centred
   *  below; 6 in three pairs. */
  static int rows(int max) { return max == 6 ? 3 : max == 5 ? 4 : max; }
  static int cols(int max) { return max >= 5 ? 2 : 1; }
  /** The height of a column of this many rows against a reference label height. */
  static double columnHeight(int rows, int refLabelHeight) { return rows * Math.max(SIZE * refLabelHeight + 2, PITCH * refLabelHeight); }
  /** refLabelHeight: the army's line infantry label height as shown (the cards draw every block against it). */
  public Blocks(Nation nation, int now, int max, int refLabelHeight) {
    this.nation = nation; this.now = now; this.max = max;
    size = Math.max(5, (int) Math.round(refLabelHeight * SIZE)); pitch = Math.max(size + 2, (int) Math.round(refLabelHeight * PITCH));
    setOpaque(false);
    setPreferredSize(new Dimension(size + (cols(max) - 1) * pitch + 2, rows(max) * pitch));
  }
  /** Where block b sits: (column in half-pitch steps, row). */
  static int[] cell(int max, int b) {
    if (max == 6) return new int[] { (b % 2) * 2, b / 2 };
    if (max == 5) return b < 2 ? new int[] { b * 2, 0 } : new int[] { 1, b - 1 };   // a T: two on top, three centred below (British Light Infantry card)
    return new int[] { 0, b };
  }
  @Override protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    for (int b = 0; b < max; b++) {
      int[] c = cell(max, b);
      int x = c[0] * pitch / 2, y = c[1] * pitch + (pitch - size) / 2;   // columns in half-pitch steps, so the T's stem sits centred
      if (b < now) { g.setColor(fill(nation)); g.fillRect(x + 1, y, size, size); g.setColor(edge(nation)); }
      else g.setColor(new Color(0xbbbbbb));
      g.setStroke(new BasicStroke(Math.max(1f, size / 18f))); g.drawRect(x + 1, y, size, size);
    }
    g.dispose();
  }
}

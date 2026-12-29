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
  // core ccue.ui.ObjectiveIcons (v0.139.0) holds the drawing, from this class
  static final Color RING = ccue.ui.ObjectiveIcons.RING, GREY_RING = new Color(170, 170, 170);
  /** The counts' light army tint (the videos' design sheet: #FF9696 for a red army, #96BEFF for a blue one). */
  static Color tint(Color c) { return ccue.ui.ObjectiveIcons.tint(c); }
  static Path2D hex(double cx, double cy, double r) { return ccue.ui.ObjectiveIcons.hex(cx, cy, r); }
  static void paint(Graphics2D g0, int x, int y, int size, BufferedImage tile, Color back, boolean temporary, String tag, float alpha) {
    ccue.ui.ObjectiveIcons.paint(g0, x, y, size, tile, back, temporary, tag, alpha);
  }
}

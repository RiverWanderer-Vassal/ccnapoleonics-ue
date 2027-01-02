// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Types.Arm;
import java.awt.image.BufferedImage;
import java.util.*;

/**
 * Tilted Blocks view: a unit with no Leader and its counters (square, Battalion Mass, Paper Strength, Iconic +1) stand
 * centred in the hex together (#227, Mark, 2 Jan 2027), as far as they can without more of them over its edge.
 *   xvfb-run -a java -cp "build/mod:$V/*:out" ccnue.ui.CentredPairCheck
 */
public final class CentredPairCheck {
  static int fails;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.TILT, true);
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B002")) text = t;
    Game g = new Game(Scenario.parse(text), new Random(1)); g.start();
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.refresh(); s.panel.setSize(1440, 875); Standalone.layout(s.panel);
    BoardCanvas b = s.panel.board; double mm = BoardCanvas.UNITS_PER_MM;
    Piece inf = null, art = null;
    for (Piece p : g.pieces()) if (!p.gone && !p.isLeader()) { if (p.arm() == Arm.INFANTRY && inf == null) inf = p; if (p.arm() == Arm.ARTILLERY && art == null) art = p; }
    Object[][] cases = { { inf, 1, 101, false }, { inf, 1, 1, false }, { inf, 1, 0, true }, { inf, 2, 101, false }, { inf, 3, 101, false }, { inf, 4, 101, false }, { inf, 4, 1, false }, { inf, 4, 1, true }, { art, 1, 0, true }, { art, 3, 0, true } };
    for (Object[] c : cases) {
      Piece u = (Piece) c[0]; int n = (Integer) c[1]; u.blocks = n; u.squareSlot = (Integer) c[2]; u.paperMarker = (Boolean) c[3];
      double face = u.arm() == Arm.INFANTRY ? 18 : 28;
      BufferedImage im = new BufferedImage((int) Math.round(face * BoardCanvas.ART_PX_PER_MM) + BoardCanvas.ART_PAD_W, 200, BufferedImage.TYPE_INT_ARGB);
      double w = BoardCanvas.faceWidth(im) / BoardCanvas.ART_PX_PER_MM, side = BoardCanvas.ART_DEPTH_X / BoardCanvas.ART_PX_PER_MM;
      double[][] alone = BoardCanvas.groundForm(n, BoardCanvas.groundTwoUp(u, n), w, false, b.fileMore(u), b.fileSpread(u));
      if (u.inSquare()) alone = BoardCanvas.backForSquare(alone, w, n);
      double[][] at = b.centredPair(u, n, alone, im), sp = b.pairSpots;
      String what = u.type.code + ", " + n + " block(s)" + (u.squareSlot == 0 ? "" : u.squareSlot > 100 ? " + Battalion Mass" : " + square") + (u.paperMarker ? " + Paper Strength" : "");
      if (at == null || sp == null) { check(false, what + ": placed with its counters"); continue; }
      double x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9; List<double[]> foot = new ArrayList<>();
      for (double[] o : at) { x0 = Math.min(x0, (o[0] - w / 2) * mm); x1 = Math.max(x1, (o[0] + w / 2 + side) * mm); y0 = Math.min(y0, (o[1] - BoardCanvas.BLOCK_DEPTH_MM - w) * mm); y1 = Math.max(y1, o[1] * mm);
        foot.add(new double[] { (o[0] - w / 2) * mm, (o[1] - BoardCanvas.BLOCK_DEPTH_MM) * mm, (o[0] + w / 2) * mm, o[1] * mm }); }
      for (int k = 0; k < 2; k++) if (sp[k] != null) { double h = (k == 0 ? b.squareSize(u) : b.counterMm(u) * mm) / 2; foot.add(new double[] { sp[k][0] - h, sp[k][1] - h, sp[k][0] + h, sp[k][1] + h });
        x0 = Math.min(x0, sp[k][0] - h); x1 = Math.max(x1, sp[k][0] + h); y0 = Math.min(y0, sp[k][1] - h); y1 = Math.max(y1, sp[k][1] + h); }
      double off = Math.hypot(x0 + x1, y0 + y1) / 2 / mm, over = BoardCanvas.overEdge(foot, 0, 0) / mm;
      double dx = (at[0][0] - alone[0][0]) * mm, dy = (at[0][1] - alone[0][1]) * mm, before = Math.hypot(x0 + x1 - 2 * dx, y0 + y1 - 2 * dy) / 2 / mm;
      check(u == inf && n <= 2 ? off < 0.5 : off <= before + 1e-6, String.format(Locale.ROOT, "%s: its middle %.1f mm from the hex's (%.1f before)", what, off, before));
      check(over <= 3.2, String.format(Locale.ROOT, "%s: %.1f mm over the hex's edge at most", what, over));
      boolean moved = true; for (int i = 1; i < at.length; i++) moved &= Math.abs(at[i][0] - at[0][0] - alone[i][0] + alone[0][0]) < 1e-6 && Math.abs(at[i][1] - at[0][1] - alone[i][1] + alone[0][1]) < 1e-6;
      check(moved, what + ": the blocks keep their places to one another");
    }
    b.pairSpots = null; inf.squareSlot = 0; inf.paperMarker = false;
    check(b.centredPair(inf, 1, new double[][] { { 0, 0 } }, new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB)) == null && b.pairSpots == null, "no counter: the blocks stay where they stand alone");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
  }
}

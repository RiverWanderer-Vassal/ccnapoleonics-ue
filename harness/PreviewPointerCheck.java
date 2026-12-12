// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.Point;
import java.awt.geom.Point2D;
import javax.swing.*;

/** The pointer over the scenario chooser's battlefield (before a game starts) lands on the same hex for a player whose
 *  preview is turned round (Mark, 5 Dec 2026, Halle).  java -Djava.awt.headless=true -cp "build/mod:out:$V/*" ccnue.ui.PreviewPointerCheck */
public final class PreviewPointerCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static ScenarioBrowser.FitImage fit(Game g, boolean flip, boolean sheet, int w, int h, double zoom, double cx, double cy) {
    ScenarioBrowser.FitImage f = new ScenarioBrowser.FitImage();
    f.im = sheet ? SetupSheet.render(g, ScenarioBrowser.SHEET_W, flip) : BoardCanvas.preview(g, 1800, flip);
    f.probe = sheet ? SetupSheet.probe(g, ScenarioBrowser.SHEET_W, flip) : BoardCanvas.probe(g, 1800, flip);
    f.sheet = sheet; f.setSize(w, h); f.zoom = zoom; f.cx = cx; f.cy = cy;
    return f;
  }
  public static void main(String[] a) throws Exception {
    java.lang.reflect.Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    SwingUtilities.invokeAndWait(() -> {
      for (String code : new String[] { "P406", "MD15" }) {
        Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) sc = Scenario.parse(t);
        Game g = new Game(sc);
        for (boolean sheet : new boolean[] { false, true }) {
          ScenarioBrowser.FitImage a1 = fit(g, false, sheet, 1100, 700, 1, 0.5, 0.5), b1 = fit(g, true, sheet, 900, 640, 2, 0.4, 0.55);
          BoardCanvas game = BoardCanvas.probe(g, 1500, true);   // the other player already on the turned battlefield
          int ok = 0, bad = 0, okG = 0, badG = 0;
          for (Board.Hex h : g.board.allHexes()) {
            Point2D c = a1.probe.centre(h);
            // the picture point of the hex on a1, then on screen
            double s = a1.scale(), mx, my;
            Point2D pc = a1.probe.toScreen(c.getX(), c.getY()); mx = pc.getX() / a1.im.getWidth(); my = pc.getY() / a1.im.getHeight();
            Point sp = new Point((int) Math.round(a1.viewW() / 2.0 + (mx - a1.cx) * s * a1.im.getWidth()), (int) Math.round(a1.getHeight() / 2.0 + (my - a1.cy) * s * a1.im.getHeight()));
            double[] f = a1.toBoardFraction(sp); if (f == null) continue;
            Point bp = b1.fromBoardFraction(f[0], f[1]);
            double[] q = b1.toPicture(bp.x, bp.y);
            if (h.equals(b1.probe.hexAtPicture(q[0], q[1]))) ok++; else bad++;
            if (h.equals(game.hexAt(game.fromBoardFraction(f[0], f[1])))) okG++; else badG++;
          }
          check(ok > 50 && bad == 0, code + (sheet ? " setup sheet" : " battlefield") + " preview: pointer on the turned (and zoomed) preview on the same hex (" + ok + " ok, " + bad + " wrong)");
          check(okG > 50 && badG == 0, code + (sheet ? " setup sheet" : " battlefield") + " preview: and on the other player's turned battlefield (" + okG + " ok, " + badG + " wrong)");
        }
      }
    });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
}

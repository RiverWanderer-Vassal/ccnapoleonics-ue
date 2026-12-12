// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;

/**
 * The scenario browser's map preview answers the mouse: wheel zoom, drag to pan, the + / − / fit buttons, double-click
 * for blocks / figures, and a hover probe. From 0.1.193 (PR #504) to 0.1.236 all of it did nothing, because FitImage's
 * constructor (which adds the listeners) had been dropped; found by the CCA browser thread, 23 Nov 2026.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/ScenarioPreviewMouseCheck.java
 *   java -cp "build/mod:$V/*" ccnue.ui.ScenarioPreviewMouseCheck   (with a display, e.g. xvfb-run)
 */
public final class ScenarioPreviewMouseCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static MouseEvent ev(ScenarioBrowser.FitImage f, int id, int x, int y, int clicks) {
    return new MouseEvent(f, id, System.currentTimeMillis(), id == MouseEvent.MOUSE_DRAGGED ? MouseEvent.BUTTON1_DOWN_MASK : 0, x, y, clicks, false, MouseEvent.BUTTON1);
  }
  public static void main(String[] a) throws Exception {
    javax.swing.SwingUtilities.invokeAndWait(() -> {
      ScenarioBrowser.FitImage f = new ScenarioBrowser.FitImage();
      f.setSize(800, 500); f.setImage(new BufferedImage(1000, 700, BufferedImage.TYPE_INT_RGB));
      check(f.getMouseWheelListeners().length > 0 && f.getMouseListeners().length > 0 && f.getMouseMotionListeners().length > 0, "the preview has its mouse listeners");
      f.dispatchEvent(new MouseWheelEvent(f, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, 300, 200, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, -3));
      check(f.zoom > 1, "the wheel zooms in (zoom " + f.zoom + ")");
      double cx = f.cx, cy = f.cy;
      f.dispatchEvent(ev(f, MouseEvent.MOUSE_PRESSED, 300, 200, 1));
      f.dispatchEvent(ev(f, MouseEvent.MOUSE_DRAGGED, 360, 240, 0));
      check(f.cx != cx || f.cy != cy, "a drag pans the map (" + cx + "," + cy + " -> " + f.cx + "," + f.cy + ")");
      java.awt.Rectangle fit = f.fitButton();
      f.dispatchEvent(ev(f, MouseEvent.MOUSE_CLICKED, fit.x + 5, fit.y + 5, 1));
      check(f.zoom == 1 && f.cx == 0.5 && f.cy == 0.5, "the fit button fits the map");
      java.awt.Rectangle in = f.zoomButton(true), out = f.zoomButton(false);
      f.dispatchEvent(ev(f, MouseEvent.MOUSE_CLICKED, in.x + 5, in.y + 5, 1));
      check(Math.abs(f.zoom - 1.4) < 1e-9, "+ zooms in (" + f.zoom + ")");
      f.dispatchEvent(ev(f, MouseEvent.MOUSE_CLICKED, out.x + 5, out.y + 5, 1));
      check(Math.abs(f.zoom - 1) < 1e-9, "− zooms out (" + f.zoom + ")");
      boolean[] toggled = { false }; f.onToggle = () -> toggled[0] = true;
      f.dispatchEvent(ev(f, MouseEvent.MOUSE_CLICKED, 300, 200, 2));
      check(toggled[0], "a double-click switches blocks / figures");
      f.dispatchEvent(ev(f, MouseEvent.MOUSE_MOVED, 310, 210, 0));
      check(f.lastMouse != null && f.lastMouse.x == 310, "the pointer is followed for the hover cards");
    });
    System.out.println(fails == 0 ? "ALL OK (" + checks + ")" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
}

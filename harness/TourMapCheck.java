// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * The scenario browser's tours keep the battlefield still (Mark, 20 Nov 2026: "when paging through units etc - the map
 * jerks around ... keep the map in a fixed location within the window") and centre each card in the gap beside it.
 * For each scenario code given, every step of the Units, Leaders and Terrain tours: the battlefield's place and size must
 * not change, and the card must sit centred between the battlefield and the zoom buttons. Pictures of two steps go to
 * &lt;outdir&gt;. With -Dtilt=true the same on the tilted map.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/tm harness/TourMapCheck.java
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -cp "build/mod:/tmp/tm:$V/*" ccnue.ui.TourMapCheck <outdir> B001 P401
 */
public final class TourMapCheck {
  static int checks, fails;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) throws Exception {
    // on the event thread: the shown window paints while the browser is laid out, and Swing's text views are not thread-safe
    SwingUtilities.invokeAndWait(() -> { try { run(a); } catch (Exception e) { throw new RuntimeException(e); } });
    System.out.println("tour map checks " + checks + ", failures " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }
  static void run(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    for (int i = 1; i < a.length; i++) {
      String code = a[i];
      ScenarioBrowser.view = 0;
      ScenarioBrowser b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "check", (x, y) -> {});
      JFrame fr = new JFrame(); fr.setUndecorated(true); fr.setContentPane(b); fr.setSize(Integer.getInteger("ccnue.w", 1440), Integer.getInteger("ccnue.h", 875)); fr.setVisible(true);   // shown, so the tour card layer paints
      b.setSize(Integer.getInteger("ccnue.w", 1440), Integer.getInteger("ccnue.h", 875)); lay(b); b.select(Scenario.parse(texts.get(code))); lay(b);
      if (Boolean.getBoolean("tilt")) { b.setView(0); if (!b.previewTilt) b.toggleTilt(); lay(b); }   // -Dtilt=true: the tilted map (outlines stand round the pieces)
      for (int mode : new int[] { Tour.UNITS, Tour.LEADERS, Tour.TERRAIN }) {
        b.tourMode = mode; b.reserveFor = null;
        int n = b.tourSteps().size(); if (n == 0) continue;
        String first = null; int cards = 0;
        for (int s = 0; s < n; s++) {
          b.tour(s); lay(b);
          ScenarioBrowser.FitImage p = b.preview;
          if (p.im == null) continue;
          double sc = p.scale(); int vw = p.viewW();
          int w = (int) (p.im.getWidth() * sc), x = (int) Math.round(vw / 2.0 - p.cx * w);
          String place = x + "," + w + "," + vw + " h" + p.getHeight();
          if (first == null) first = place; else check(first.equals(place), code + " mode " + mode + " step " + s + ": battlefield moved " + first + " -> " + place);
          Rectangle cb = p.cardBounds();
          if (cb != null) {
            cards++;
            int left = x + w + ScenarioBrowser.FitImage.CARD_GAP / 2, right = p.getWidth() - ScenarioBrowser.FitImage.BUTTONS;
            if (vw < p.getWidth()) {
              check(cb.x >= left - 1 && cb.x + cb.width <= right + 1, code + " mode " + mode + " step " + s + ": card " + cb + " outside the gap " + left + ".." + right);
              check(Math.abs((cb.x - left) - (right - cb.x - cb.width)) <= 2, code + " mode " + mode + " step " + s + ": card not centred in the gap (" + (cb.x - left) + " | " + (right - cb.x - cb.width) + ")");
            }
            if (cards <= 3) ImageIO.write(p.card, "png", new File(out, "card_" + code + "_" + mode + "_" + s + ".png"));
            if (cards <= 2) shot(b, new File(out, "tour_" + code + "_" + mode + "_" + s + ".png"));
            double k = cb.width / (p.card.getWidth() / (double) ScenarioBrowser.FitImage.CARD_RES);
            System.out.println(code + " mode " + mode + " step " + s + ": card " + cb.width + "x" + cb.height + " at scale " + String.format("%.2f", k) + ", battlefield " + w + " of " + p.getWidth());
          }
        }
        System.out.println(code + " tour " + mode + ": " + n + " steps, " + cards + " with a card, battlefield at " + first);
        b.tour(-1);
      }
      fr.dispose();
    }
  }
  static void lay(Container c) { c.doLayout(); for (Component k : c.getComponents()) if (k instanceof Container) lay((Container) k); }
  static void shot(JComponent c, File f) throws Exception {
    BufferedImage im = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); c.printAll(g); g.dispose();
    ImageIO.write(im, "png", f);
  }
}

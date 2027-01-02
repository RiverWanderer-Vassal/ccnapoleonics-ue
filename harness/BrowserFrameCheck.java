// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * The scenario browser on core's frame (BrowserFrame, v0.256.0; registers browserFrame.check and recent.check): at both
 * core BrowserFrame.CHECK_SIZES (1440 x 875, and a small Mac window of 1280 x 700), then again with the Mac's larger fonts
 * (BrowserFrame.macFonts), core's own walk of the play choices (BrowserFrame.walkModes) finds nothing cut off and
 * BrowserFrame.faults finds nothing wrong with the frame. Then Recently played (core RecentlyPlayed, v0.262.0): greyed with
 * nothing played; with four battles played, exactly RecentlyPlayed.shown, newest first, also with an Epic-only filter set.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/BrowserFrameCheck.java
 *   xvfb-run -a -s "-screen 0 1600x1000x24" java -cp "build/mod:$V/*" ccnue.ui.BrowserFrameCheck [picture-prefix]
 */
public final class BrowserFrameCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    List<String> bad = new ArrayList<>();
    boolean mac = false;
    for (int pass = 0; pass < 2; pass++) for (int[] size : ccue.ui.BrowserFrame.CHECK_SIZES) {
      if (pass == 1 && !mac) { mac = true; SwingUtilities.invokeAndWait(ccue.ui.BrowserFrame::macFonts); }   // the Mac's larger fonts (core v0.258.0)
      String at = size[0] + "x" + size[1] + (pass == 1 ? " Mac fonts" : "") + ": ";
      Object[] made = new Object[2];
      SwingUtilities.invokeAndWait(() -> {
        ScenarioBrowser b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "check", (x, y) -> { });
        JFrame f = new JFrame(); f.setUndecorated(true); f.setContentPane(b); f.setSize(size[0], size[1]); f.setVisible(true); f.validate();
        Scenario s = null; for (Scenario x : b.all) if ("B003".equals(x.code)) s = x; if (s != null) b.select(s);
        made[0] = b; made[1] = f;
      });
      ScenarioBrowser b = (ScenarioBrowser) made[0]; JFrame f = (JFrame) made[1];
      Thread.sleep(800);
      SwingUtilities.invokeAndWait(() -> {
        f.validate();
        for (String x : ccue.ui.BrowserFrame.faults(b, b.start)) bad.add(at + x);
        for (String x : ccue.ui.BrowserFrame.walkModes(b, b.start)) bad.add(at + "walkModes: " + x);   // core's own walk of the play choices
      });
      if (a.length > 0) {
        BufferedImage[] shot = new BufferedImage[1];
        SwingUtilities.invokeAndWait(() -> { shot[0] = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g = shot[0].createGraphics(); b.paint(g); g.dispose(); });
        ImageIO.write(shot[0], "png", new File(a[0] + "-" + size[0] + (pass == 1 ? "mac" : "") + ".png"));
      }
      System.out.println("checked " + at.substring(0, at.length() - 2));
      SwingUtilities.invokeAndWait(f::dispose);
    }
    // Recently played: greyed with nothing played; with four battles played, exactly RecentlyPlayed.shown under the other
    // filters, newest first
    {
      ScenarioBrowser.recent = new ccue.ui.RecentlyPlayed(null);
      Object[] made = new Object[2];
      SwingUtilities.invokeAndWait(() -> {
        ScenarioBrowser b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "check", (x, y) -> { });
        JFrame f = new JFrame(); f.setUndecorated(true); f.setContentPane(b); f.setSize(1440, 875); f.setVisible(true); f.validate(); made[0] = b; made[1] = f;
      });
      ScenarioBrowser b = (ScenarioBrowser) made[0]; JFrame f = (JFrame) made[1];
      Thread.sleep(500);
      SwingUtilities.invokeAndWait(() -> {
        int was = b.groupBy.getSelectedIndex();
        b.groupBy.setSelectedIndex(b.byRecent());
        if (b.groupBy.getSelectedIndex() != was) bad.add("Recently played: chosen with nothing played (it should stay greyed)");
        long now = System.currentTimeMillis();
        List<String> codes = new ArrayList<>();
        for (String c : new String[] { "B001", "B003", "EPIC01", "A301", "GB01" }) if (b.byCode(c) != null) codes.add(c);
        for (int i = 0; i < codes.size(); i++) ScenarioBrowser.recent.played(codes.get(i), now - (codes.size() - i) * 86_400_000L);
        b.groupBy.setSelectedIndex(b.byRecent());
        if (b.groupBy.getSelectedIndex() != b.byRecent()) bad.add("Recently played: not chosen after battles were played");
        List<String> all = b.shownCodes(), want = new ArrayList<>(codes); Collections.reverse(want);
        want.removeIf(c -> !b.passesCode(c));
        if (!all.equals(want)) bad.add("Recently played: shows " + all + ", want " + want);
        for (String x : ccue.ui.RecentlyPlayed.check(all, ScenarioBrowser.recent, b::passesCode)) bad.add("Recently played: " + x);
        int epic = -1; for (int i = 0; i < b.formatFilter.getItemCount(); i++) if (String.valueOf(b.formatFilter.getItemAt(i)).toLowerCase(Locale.ROOT).contains("epic")) epic = i;
        if (epic < 0) bad.add("no Epic format filter"); else b.formatFilter.setSelectedIndex(epic);   // with another filter set
        List<String> narrowed = b.shownCodes();
        if (narrowed.size() >= all.size() && all.size() > 1) bad.add("Recently played with Epic only: nothing left out " + narrowed);
        for (String x : ccue.ui.RecentlyPlayed.check(narrowed, ScenarioBrowser.recent, b::passesCode)) bad.add("Recently played with Epic only: " + x);
        System.out.println("Recently played: " + all + "; Epic only " + narrowed);
        b.formatFilter.setSelectedIndex(0); b.groupBy.setSelectedIndex(0);
      });
      if (a.length > 0) {
        SwingUtilities.invokeAndWait(() -> b.groupBy.setSelectedIndex(b.byRecent()));
        Thread.sleep(300);
        BufferedImage[] shot = new BufferedImage[1];
        SwingUtilities.invokeAndWait(() -> { shot[0] = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g = shot[0].createGraphics(); b.paint(g); g.dispose(); });
        ImageIO.write(shot[0], "png", new File(a[0] + "-recent.png"));
      }
      SwingUtilities.invokeAndWait(f::dispose);
    }
    for (String s : new LinkedHashSet<>(bad)) System.out.println("FAIL " + s);
    System.out.println(bad.isEmpty() ? "ALL OK" : new LinkedHashSet<>(bad).size() + " FAILED");
    System.exit(bad.isEmpty() ? 0 : 1);
  }
}

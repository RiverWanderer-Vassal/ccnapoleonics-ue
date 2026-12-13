// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;

/**
 * The scenario browser's Balance filter (Mark, 13 Dec 2026; ccnue.engine.Balance): each band shows exactly the scenarios
 * Balance puts in it, the bands together show the whole list, Any shows them all again, and the filter is kept for the
 * session like the others. Optionally a picture of the browser at the 13" benchmark with the High band chosen.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/BalanceFilterCheck.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.BalanceFilterCheck [shot.png]
 */
public final class BalanceFilterCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static int leaves(JTree t) {
    int n = 0; DefaultMutableTreeNode r = (DefaultMutableTreeNode) t.getModel().getRoot();
    for (Enumeration<?> e = r.depthFirstEnumeration(); e.hasMoreElements();) { DefaultMutableTreeNode d = (DefaultMutableTreeNode) e.nextElement(); if (d.isLeaf() && d != r && d.getUserObject() instanceof ScenarioBrowser.Item) n++; }
    return n;
  }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    String[] shot = { a.length > 0 ? a[0] : null };
    SwingUtilities.invokeAndWait(() -> {
      ScenarioBrowser b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "balance", (x, y) -> {});
      b.setSize(1440, 875); SheetShot.lay(b);
      if (!b.fanToo.isSelected()) b.fanToo.doClick();
      int whole = leaves(b.tree);
      Map<Balance.Band, Integer> want = new EnumMap<>(Balance.Band.class);
      for (Scenario s : b.all) if (s.official || b.fanToo.isSelected()) want.merge(Balance.of(s), 1, Integer::sum);
      check(b.balanceFilter.getItemCount() == Balance.Band.values().length + 1, "Any and one entry per band");
      int sum = 0;
      for (Balance.Band band : Balance.Band.values()) {
        b.balanceFilter.setSelectedIndex(band.ordinal() + 1);
        int n = leaves(b.tree); sum += n;
        check(n == want.getOrDefault(band, 0), band + ": list " + n + ", Balance " + want.getOrDefault(band, 0));
      }
      check(sum == whole, "the bands together show the whole list (" + sum + " of " + whole + ")");
      b.balanceFilter.setSelectedIndex(0); check(leaves(b.tree) == whole, "Any shows them all again (" + whole + ")");
      check(Arrays.asList(ScenarioBrowser.FILTERS).contains("balanceFilter"), "kept for the session with the other filters");
      b.balanceFilter.setSelectedIndex(1); SheetShot.lay(b);
      if (shot[0] != null) try {
        BufferedImage im = new BufferedImage(1440, 875, BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics(); b.paint(g); g.dispose();
        javax.imageio.ImageIO.write(im, "png", new File(shot[0]));
      } catch (Exception ex) { throw new RuntimeException(ex); }
    });
    System.out.println(fails == 0 ? "ALL OK (" + checks + ")" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
}

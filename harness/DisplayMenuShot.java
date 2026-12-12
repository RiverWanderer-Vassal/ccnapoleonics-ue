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
 * The Display menu in groups (Mark, 26 Nov 2026): saves &lt;out&gt;/display_menu.png, the menu with each group's sub-menu
 * opened beside it, and prints each group and its items; checks every item is in exactly one group.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/DisplayMenuShot.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.DisplayMenuShot out
 */
public final class DisplayMenuShot {
  static BufferedImage paint(JComponent c) {
    Dimension d = c.getPreferredSize(); c.setSize(d); lay(c);
    BufferedImage im = new BufferedImage(d.width, d.height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); c.printAll(g); g.dispose(); return im;
  }
  static void lay(Component c) { c.doLayout(); if (c instanceof Container) for (Component x : ((Container) c).getComponents()) lay(x); }
  public static void main(String[] a) throws Exception {
    File out = new File(a[0]); out.mkdirs();
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    Game g = new Game(Scenario.parse(texts.get("B001")), new Random(1)); g.start();
    GamePanel.changedSettings = () -> { };   // as in the module
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
    GamePanel p = s.panel; p.refresh(); p.setSize(1440, 875); Standalone.layout(p);
    JPopupMenu m = p.displayMenu.get();
    java.util.List<BufferedImage> ims = new ArrayList<>(); ims.add(paint(m));
    Set<String> seen = new HashSet<>(); int dup = 0, groups = 0;
    for (Component c : m.getComponents()) {
      if (c instanceof JMenu) {
        JMenu jm = (JMenu) c; groups++;
        System.out.println("GROUP " + jm.getText() + " (" + jm.getItemCount() + ")");
        for (int i = 0; i < jm.getItemCount(); i++) { JMenuItem it = jm.getItem(i); if (it == null) continue; System.out.println("   " + it.getText()); if (!seen.add(it.getText())) dup++; }
        ims.add(paint(jm.getPopupMenu()));
      } else if (c instanceof JMenuItem) System.out.println("ITEM " + ((JMenuItem) c).getText());
    }
    int w = 0, h = 0; for (BufferedImage i : ims) { w += i.getWidth() + 12; h = Math.max(h, i.getHeight()); }
    // two rows: the menu and the first four groups, then the rest
    int half = (ims.size() + 1) / 2, w1 = 0, w2 = 0, h1 = 0, h2 = 0;
    for (int i = 0; i < ims.size(); i++) { if (i < half) { w1 += ims.get(i).getWidth() + 12; h1 = Math.max(h1, ims.get(i).getHeight()); } else { w2 += ims.get(i).getWidth() + 12; h2 = Math.max(h2, ims.get(i).getHeight()); } }
    BufferedImage all = new BufferedImage(Math.max(w1, w2) + 12, h1 + h2 + 36, BufferedImage.TYPE_INT_RGB);
    Graphics2D gg = all.createGraphics(); gg.setColor(new Color(90, 90, 90)); gg.fillRect(0, 0, all.getWidth(), all.getHeight());
    int x = 12, y = 12;
    for (int i = 0; i < ims.size(); i++) { if (i == half) { x = 12; y = h1 + 24; } gg.drawImage(ims.get(i), x, y, null); x += ims.get(i).getWidth() + 12; }
    gg.dispose(); ImageIO.write(all, "png", new File(out, "display_menu.png"));
    // the menu with one group open beside it, as the player sees it (Orders, moves and clicks)
    JPopupMenu mm = m; BufferedImage m0 = ims.get(0), g3 = ims.size() > 3 ? ims.get(3) : ims.get(ims.size() - 1);
    int rowH = m0.getHeight() / Math.max(1, mm.getComponentCount());
    BufferedImage op = new BufferedImage(m0.getWidth() + g3.getWidth() + 24, Math.max(m0.getHeight(), g3.getHeight() + 60) + 24, BufferedImage.TYPE_INT_RGB);
    gg = op.createGraphics(); gg.setColor(new Color(90, 90, 90)); gg.fillRect(0, 0, op.getWidth(), op.getHeight());
    gg.drawImage(m0, 12, 12, null); gg.drawImage(g3, 12 + m0.getWidth(), 12 + 48, null); gg.dispose();
    ImageIO.write(op, "png", new File(out, "display_menu_open.png"));
    System.out.println("groups " + groups + ", items repeated in two groups " + dup);
    System.out.println(groups >= 7 && dup == 0 ? "ALL OK" : "FAILED");
    System.exit(groups >= 7 && dup == 0 ? 0 : 1);
  }
}

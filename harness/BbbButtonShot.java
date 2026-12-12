// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.*;
import java.awt.image.BufferedImage;
import javax.swing.*;

/** The Battle Back Bonus button with its +1 die (Mark, 15 Nov 2026).  java -cp build/mod ccnue.ui.BbbButtonShot <png> */
public final class BbbButtonShot {
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try {
      JPanel p = new JPanel(new FlowLayout()); p.setBackground(new Color(0xf6f0dc));
      p.add(new ccue.ui.ReadableButton("Battle back"));
      JButton b = new ccue.ui.ReadableButton("Battle back with Battle Back Bonus"); b.setIcon(GamePanel.labelDieIcon(22, "+1")); b.setIconTextGap(6); p.add(b);
      p.add(new ccue.ui.ReadableButton("Don't battle back"));
      p.setSize(p.getPreferredSize()); p.doLayout(); for (Component c : p.getComponents()) c.doLayout();
      BufferedImage im = new BufferedImage(p.getWidth(), p.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics(); p.printAll(g); g.dispose();
      javax.imageio.ImageIO.write(im, "png", new java.io.File(a[0]));
    } catch (Exception e) { e.printStackTrace(); } });
    System.exit(0);
  }
}

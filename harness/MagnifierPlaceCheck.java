// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.*;
import javax.swing.*;

/** The hover card never opens under the pointer (Mark, 14 Nov 2026: flicker near the board's foot and side): pointer at
 *  several spots near the screen's edges, a 500×300 card asked for at the pointer + 22; prints where it went.
 *    xvfb-run -a -s "-screen 0 1440x900x24" java -cp "build/mod" ccnue.ui.MagnifierPlaceCheck */
public final class MagnifierPlaceCheck {
  public static void main(String[] a) throws Exception {
    JFrame f = new JFrame(); f.setBounds(0, 0, 1440, 900); f.setVisible(true); Thread.sleep(800);
    Robot r = new Robot(); int under = 0, n = 0;
    int[][] spots = { { 1300, 880 }, { 700, 870 }, { 100, 860 }, { 1420, 400 }, { 1420, 20 }, { 700, 450 }, { 20, 20 } };
    for (int[] sp : spots) {
      r.mouseMove(sp[0], sp[1]); Thread.sleep(200);
      JPanel card = new JPanel(); card.setPreferredSize(new Dimension(500, 300)); card.setBackground(Color.ORANGE);
      SwingUtilities.invokeAndWait(() -> Magnifier.show(f.getContentPane(), "k" + sp[0] + sp[1], card, new Point(sp[0] + 22, sp[1] + 22), 1400));
      Thread.sleep(300);
      Point ptr = MouseInfo.getPointerInfo().getLocation();
      Rectangle[] q = { null }; SwingUtilities.invokeAndWait(() -> q[0] = new Rectangle(card.getLocationOnScreen(), card.getSize()));
      boolean u = q[0].contains(ptr); n++; if (u) under++;
      System.out.println("pointer " + ptr.x + "," + ptr.y + " card " + q[0].x + "," + q[0].y + " " + q[0].width + "x" + q[0].height + (u ? "  UNDER THE POINTER" : ""));
      SwingUtilities.invokeAndWait(Magnifier::hide);
    }
    System.out.println("CHECK " + n + " spots: card under the pointer " + under);
    // the system put the card under the pointer: dodge() moves it off, once
    r.mouseMove(300, 300); Thread.sleep(200);
    JPanel card = new JPanel(); card.setPreferredSize(new Dimension(400, 200));
    SwingUtilities.invokeAndWait(() -> Magnifier.show(f.getContentPane(), "d", card, new Point(322, 322), 1400));
    Thread.sleep(300); r.mouseMove(400, 400); Thread.sleep(200);
    boolean[] res = new boolean[2]; Rectangle[] q = { null };
    SwingUtilities.invokeAndWait(() -> { res[0] = Magnifier.dodge(); q[0] = new Rectangle(card.getLocationOnScreen(), card.getSize()); });
    Thread.sleep(200);
    System.out.println("CHECK dodge: kept shown " + res[0] + ", now at " + q[0].x + "," + q[0].y + ", under the pointer " + q[0].contains(MouseInfo.getPointerInfo().getLocation()) + ", key " + Magnifier.key());
    System.exit(0);
  }
}

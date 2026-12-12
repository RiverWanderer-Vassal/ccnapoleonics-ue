// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.lessons.Lesson;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Point2D;
import javax.swing.*;

/**
 * Lesson 2, step 4 ("click the card in your hand, or drag it onto the battlefield"; Mark, 20 Nov 2026): Probe Center
 * pressed in the hand and released over a Centre hex must play it.
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*:out" ccnue.ui.LessonDragCheck
 */
public final class LessonDragCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Lesson l = null; for (Lesson x : LessonGame.library()) if (x.id.equals("base-02")) l = x;
    final Lesson lesson = l; final LessonWindow[] w = new LessonWindow[1];
    SwingUtilities.invokeAndWait(() -> { w[0] = new LessonWindow(null, lesson, null); w[0].win.setSize(1440, 875); w[0].win.setVisible(true); });
    Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> { for (int i = 0; i < 3; i++) { w[0].lg.next(); w[0].refresh(); } });
    Thread.sleep(800);
    SwingUtilities.invokeAndWait(() -> {
      GamePanel p = w[0].panel;
      for (GamePanel.HandBar hb : new GamePanel.HandBar[] { p.hand, p.rowTop, p.rowBottom, p.bandHand })
        System.out.println("bar role " + hb.role + " showing " + hb.isShowing() + " cards " + hb.cards);
      GamePanel.HandBar hb = null;
      for (GamePanel.HandBar x : new GamePanel.HandBar[] { p.hand, p.rowTop, p.rowBottom, p.bandHand }) if (x.cards.contains(Card.PROBE_CENTER)) hb = x;
      if (hb == null) { System.out.println("CHECK no hand bar shows Probe Center"); return; }
      int i = hb.cards.indexOf(Card.PROBE_CENTER); Rectangle r = hb.rects.get(i);
      Point2D c = p.board.centre(Board.hex(6, 6));
      Point bp = new Point((int) (c.getX() * p.board.scale + p.board.ox), (int) (c.getY() * p.board.scale + p.board.oy));
      Point hp = SwingUtilities.convertPoint(p.board, bp, hb);
      System.out.println("win showing " + w[0].win.isShowing() + " board showing " + p.board.isShowing() + " hand parent " + hb.getParent());
      System.out.println("decision " + w[0].lg.game.decision().kind + " hex at drop " + p.board.hexAt(bp));
      long t = System.currentTimeMillis();
      for (MouseListener ml : hb.getMouseListeners()) ml.mousePressed(new MouseEvent(hb, MouseEvent.MOUSE_PRESSED, t, InputEvent.BUTTON1_DOWN_MASK, r.x + r.width / 2, r.y + r.height / 2, 1, false, MouseEvent.BUTTON1));
      for (MouseMotionListener ml : hb.getMouseMotionListeners()) ml.mouseDragged(new MouseEvent(hb, MouseEvent.MOUSE_DRAGGED, t + 50, InputEvent.BUTTON1_DOWN_MASK, hp.x, hp.y, 0, false, MouseEvent.BUTTON1));
      for (MouseListener ml : hb.getMouseListeners()) ml.mouseReleased(new MouseEvent(hb, MouseEvent.MOUSE_RELEASED, t + 100, 0, hp.x, hp.y, 1, false, MouseEvent.BUTTON1));
    });
    Thread.sleep(800);
    SwingUtilities.invokeAndWait(() -> System.out.println("CHECK dragged Probe Center played: " + (w[0].lg.game.played() == Card.PROBE_CENTER) + " (now " + w[0].lg.game.decision().kind + ")"));
    Runtime.getRuntime().halt(0);
  }
}

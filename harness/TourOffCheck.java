// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;
import ccnue.engine.Action;

/** Tours on for everyone, off in one click (core v0.44.2, 0.1.247): every tour card has "Don't show these in future
 *  games"; ticking it tells the controller. A controller that cannot turn tours off (null) shows no tick.
 *    xvfb-run -a java -cp "build/mod:$V/*:out" ccnue.ui.TourOffCheck <out.png> */
public final class TourOffCheck {
  static Boolean off = false; static int calls;
  public static void main(String[] a) throws Exception {
    java.lang.reflect.Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(1)); g.preview(Collections.emptySet());
    Controller c = new Controller() {
      public Game game() { return g; } public boolean canAct(Side s) { return true; } public Side viewSide() { return g.active(); }
      public void act(Action x) { g.apply(x); } public void requestUndo() { } public void requestOverride(Action x) { }
      public Boolean toursOff() { return off; } public void setToursOff(boolean o) { off = o; calls++; }
    };
    final GamePanel[] p = new GamePanel[1]; final Component[] tick = new Component[1]; int steps[] = new int[1], shown[] = new int[1];
    SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(c); JFrame f = new JFrame(); f.add(p[0]); f.setSize(1440, 875); f.setVisible(true); p[0].tourStep = 0; p[0].refresh(); p[0].doLayout();
      steps[0] = p[0].tourSteps(g).size();
      for (int i = 0; i < steps[0]; i++) { p[0].tourStep = i; p[0].refresh(); if (find(p[0], "ui.tour.offFuture") != null) shown[0]++; }
      p[0].tourStep = 0; p[0].refresh(); tick[0] = find(p[0], "ui.tour.offFuture"); });
    System.out.println("CHECK tick on " + shown[0] + " of " + steps[0] + " tour cards: " + (tick[0] == null ? null : ((JCheckBox) tick[0]).getText() + " / " + ((JCheckBox) tick[0]).getToolTipText()));
    SwingUtilities.invokeAndWait(() -> ((JCheckBox) tick[0]).doClick());
    System.out.println("CHECK ticked: tours off " + off + " (" + calls + " call)");
    SwingUtilities.invokeAndWait(() -> { p[0].refresh(); Component t = find(p[0], "ui.tour.offFuture"); System.out.println("CHECK shown ticked on the next card: " + (t != null && ((JCheckBox) t).isSelected()));
      ((JCheckBox) t).doClick(); });
    System.out.println("CHECK unticked: tours off " + off);
    SwingUtilities.invokeAndWait(() -> ((JCheckBox) find(p[0], "ui.tour.offFuture")).doClick()); Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> { p[0].validate(); BufferedImage im = new BufferedImage(1440, 875, BufferedImage.TYPE_INT_RGB); Graphics2D gr = im.createGraphics(); p[0].paint(gr); gr.dispose();
      try { javax.imageio.ImageIO.write(im, "png", new java.io.File(a[0])); } catch (Exception e) { e.printStackTrace(); } });
    off = false;
    off = null;
    SwingUtilities.invokeAndWait(() -> { p[0].refresh(); System.out.println("CHECK no tick where tours cannot be turned off: " + (find(p[0], "ui.tour.offFuture") == null)); });
    System.exit(0);
  }
  static Component find(Container c, String name) { for (Component k : c.getComponents()) { if (name.equals(k.getName())) return k; if (k instanceof Container) { Component f = find((Container) k, name); if (f != null) return f; } } return null; }
}

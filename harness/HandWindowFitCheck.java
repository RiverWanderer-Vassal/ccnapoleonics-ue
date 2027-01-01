// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/** The hand window fits its cards as it pops up (Mark, 1 Dec 2026: "why all the waster space when the default hand window
 *  pops up ?"). xvfb-run java -cp "build/mod:$V/*" ccnue.ui.HandWindowFitCheck [out.png] */
public final class HandWindowFitCheck {
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> Standalone.setArt(System.getProperty("ccnue.art", "art")));
    java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").clear();
    List<String> h = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/MD15-Paul-26113001.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) h.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MD15")) sc = Scenario.parse(t);
    Game g = Game.replay(sc, h.subList(0, Integer.parseInt(System.getProperty("step", "6"))));
    Standalone[] s = { null }; JFrame[] f = { null };
    SwingUtilities.invokeAndWait(() -> { s[0] = new Standalone(g); s[0].panel = new GamePanel(s[0]); s[0].panel.tourStep = -1; s[0].panel.tourShown = true;
      f[0] = new JFrame(); f[0].setContentPane(s[0].panel); f[0].setSize(1440, 875); f[0].setVisible(true); s[0].panel.refresh(); s[0].panel.handWin.open(); });
    int[] before = new int[2];
    Thread.sleep(60); SwingUtilities.invokeAndWait(() -> { before[0] = s[0].panel.handWin.win.getWidth(); before[1] = s[0].panel.handWin.win.getHeight(); });
    Thread.sleep(1200);
    int[] fails = { 0 };
    SwingUtilities.invokeAndWait(() -> {
      java.awt.Window w = s[0].panel.handWin.win; GamePanel.HandBar b = s[0].panel.handWin.bar;
      System.out.println("window " + before[0] + "x" + before[1] + " -> " + w.getWidth() + "x" + w.getHeight() + ", cards need " + b.winNeed + ", bar " + b.getWidth() + "x" + b.getHeight());
      int spareW = b.getWidth() - b.winNeed.width;
      if (spareW > 40 && w.getWidth() > 330) { fails[0]++; System.out.println("FAIL spare width " + spareW); }
      // every card still whole inside the window
      for (java.awt.Rectangle r : b.rects) if (r.x < 0 || r.getMaxX() > b.getWidth() || r.y < 0 || r.getMaxY() > b.getHeight()) { fails[0]++; System.out.println("FAIL card outside " + r); }
      System.out.println("cards " + b.rects.size());
      if (a.length > 0) try { java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(((RootPaneContainer) w).getContentPane().getWidth(), ((RootPaneContainer) w).getContentPane().getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D gr = im.createGraphics(); ((RootPaneContainer) w).getContentPane().printAll(gr); gr.dispose(); javax.imageio.ImageIO.write(im, "png", new java.io.File(a[0])); } catch (Exception e) { e.printStackTrace(); }
    });
    // the size the player chose stays: closed and opened again, the window keeps it (#ccnue, Marc, 28 Dec 2026: his
    // detached hand window came back at its smallest size, as the fit had shrunk it and saved that over his own)
    int[] chosen = { 1000, 400 };
    SwingUtilities.invokeAndWait(() -> s[0].panel.handWin.win.setSize(chosen[0], chosen[1]));
    Thread.sleep(400);
    SwingUtilities.invokeAndWait(() -> s[0].panel.handWin.close());
    Thread.sleep(300);
    for (int round = 1; round <= 2; round++) {
      SwingUtilities.invokeAndWait(() -> s[0].panel.handWin.open());
      Thread.sleep(1200);
      int rd = round;
      SwingUtilities.invokeAndWait(() -> {
        java.awt.Window w = s[0].panel.handWin.win;
        System.out.println("reopened (" + rd + "): " + w.getWidth() + "x" + w.getHeight() + ", chosen " + chosen[0] + "x" + chosen[1]);
        if (w.getWidth() != chosen[0] || w.getHeight() != chosen[1]) { fails[0]++; System.out.println("FAIL the player's size was not kept"); }
        s[0].panel.handWin.close();
      });
      Thread.sleep(300);
    }
    System.out.println(fails[0] == 0 ? "ALL OK" : fails[0] + " FAILED");
    System.exit(fails[0] == 0 ? 0 : 1);
  }
}

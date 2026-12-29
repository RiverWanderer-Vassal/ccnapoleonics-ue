// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;

/** The dice tray window (PR 275, issue 93): the battlefield's dice button opens it, it draws the last roll, follows the
 *  next roll, and the button shuts it again. Saves a picture of it (argument 1, optional).
 *  xvfb-run -a java -Dccnue.art=art -cp "build/mod:<out>:$V/*" ccnue.ui.DiceTrayWindowCheck [png] */
public final class DiceTrayWindowCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static int ink(Component c) {
    BufferedImage im = new BufferedImage(Math.max(1, c.getWidth()), Math.max(1, c.getHeight()), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); c.paint(g); g.dispose();
    Set<Integer> cols = new HashSet<>(); for (int y = 0; y < im.getHeight(); y += 2) for (int x = 0; x < im.getWidth(); x += 2) cols.add(im.getRGB(x, y));
    return cols.size();
  }

  public static void main(String[] a) throws Exception {
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B001")) sc = Scenario.parse(t);
    Game g = new Game(sc, new Random(7)); g.start(Collections.emptySet()); Random rnd = new Random(7);
    for (int i = 0; i < 4000 && g.rolls.isEmpty() && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, rnd);
    check(!g.rolls.isEmpty(), "a game with a roll");
    final Game fg = g;
    SwingUtilities.invokeAndWait(() -> {
      try {
        Standalone.setArt(System.getProperty("ccnue.art", "art"));
        Standalone s = new Standalone(fg); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
        JFrame f = new JFrame("check"); f.setContentPane(s.panel); f.setSize(1440, 875); f.setVisible(true);
        Standalone.layout(s.panel); s.panel.refresh();
        BoardCanvas b = s.panel.board();
        check(b.diceTrayButton(), "the battlefield shows the dice button");
        Rectangle r = b.zoomButton(b.diceButton());
        check(b.zoomClick(new Point((int) r.getCenterX(), (int) r.getCenterY())), "a click on the dice button is taken");
        check(s.panel.diceTray.isOpen(), "the dice tray window opens");
        java.util.List<Combat.Roll> shown = s.panel.diceTray.shown();
        check(!shown.isEmpty() && shown.get(shown.size() - 1) == fg.rolls.get(fg.rolls.size() - 1), "it shows the last roll");
        Window w = null; for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible()) w = x;
        check(w != null && w.getWidth() > 200 && w.getHeight() > 60, "its window has a size: " + (w == null ? "none" : w.getWidth() + "x" + w.getHeight()));
        Component tray = ((JDialog) w).getContentPane();
        check(ink(tray) > 20, "it draws the dice");
        if (a.length > 0) {
          BufferedImage im = new BufferedImage(tray.getWidth() * 2, tray.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
          Graphics2D g2 = im.createGraphics(); g2.scale(2, 2); tray.paint(g2); g2.dispose();
          javax.imageio.ImageIO.write(im, "png", new java.io.File(a[0]));
        }
        int n = fg.rolls.size();
        for (int i = 0; i < 4000 && fg.rolls.size() == n && fg.phase() != Game.Phase.OVER; i++) RandomPlayer.step(fg, rnd);
        s.panel.refresh();
        shown = s.panel.diceTray.shown();
        check(fg.rolls.size() > n && !shown.isEmpty() && shown.get(shown.size() - 1) == fg.rolls.get(fg.rolls.size() - 1), "it follows the next roll");
        check(fg.rolls.size() > n && w.isFocusableWindow() == false, "it never takes the keys from the game");
        b.zoomClick(new Point((int) r.getCenterX(), (int) r.getCenterY()));
        check(!s.panel.diceTray.isOpen(), "a second click shuts it");
        f.dispose();
      } catch (Exception e) { e.printStackTrace(); fails++; }
    });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks); System.exit(fails == 0 ? 0 : 1);
  }
}

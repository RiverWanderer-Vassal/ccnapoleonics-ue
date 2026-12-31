// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.Point;
import java.awt.geom.Rectangle2D;
import java.util.*;
import javax.swing.*;

/** Dice on the battlefield take a press only on a roll's dice or its caption: a unit between two rolls keeps its own press
 *  (core DiceLanding.pressed; Neptune found the one box round every roll, 31 Dec 2026).
 *  xvfb-run java -cp "build/mod:<out>:$V/*" ccnue.ui.DicePressCheck */
public final class DicePressCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static void run() throws Exception {
    int found = 0, unitsBetween = 0, gapPoints = 0, games = 0;
    for (String t : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(t); if (!sc.code.matches("B00[1-9]")) continue;
      for (int seed = 1; seed <= 6 && unitsBetween < 3; seed++) {
        Game g = new Game(sc, new Random(seed)); g.start(Collections.emptySet()); Random rnd = new Random(seed); games++;
        Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
        s.panel.setSize(1440, 875); Standalone.layout(s.panel);
        BoardCanvas b = s.panel.board;
        for (int i = 0; i < 1500 && g.phase() != Game.Phase.OVER && g.decision() != null; i++) {
          RandomPlayer.step(g, rnd);
          if (g.rolls.isEmpty()) continue;
          s.panel.refresh(); SectionOnCardCheck.flush(); b.trayStart = 1;
          b.paint(new java.awt.image.BufferedImage(b.getWidth(), b.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB).createGraphics());
          if (b.cwRect == null || b.cwParts == null || b.cwParts.size() < 2) continue;
          found++;
          for (int x = 0; x < b.getWidth(); x += 6) for (int y = 0; y < b.getHeight(); y += 6) {
            Point p = new Point(x, y);
            if (!b.hitsUpright(b.cwRect, x, y)) continue;
            boolean onPart = false; for (Rectangle2D r : b.cwParts) if (b.hitsUpright(r, x, y)) onPart = true;
            int k = b.overlayAt(p);
            if (onPart) { if (k != -1 && b.aidRects.isEmpty()) { check(false, sc.code + " a die or caption takes the press at " + p); return; } continue; }
            gapPoints++;
            if (k == -1) { check(false, sc.code + " the board between rolls took the dice's press at " + p); return; }
            Board.Hex h = b.hexAt(p);
            if (h != null && g.unitAt(h) != null) unitsBetween++;
          }
          break;
        }
      }
    }
    check(found > 0, "dice and a caption on the battlefield (" + found + " times, " + games + " games)");
    check(gapPoints > 0, "presses between dice and captions go to the board (" + gapPoints + " points)");
    check(unitsBetween > 0, "a unit inside the dice's outer box but off the dice keeps its press (" + unitsBetween + " points on units)");
  }
}

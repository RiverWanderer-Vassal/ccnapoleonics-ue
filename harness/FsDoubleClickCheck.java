// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Decision.Kind;
import ccue.engine.Side;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.util.*;
import javax.swing.*;

/** First Strike: while its button shows, one click on the First Strike card in the hand plays it (Mark, 28 Dec 2026:
 *  "perhaps FS should be a single click"; a double click from PR 281 before). A double click's second click does nothing more.
 *  xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.FsDoubleClickCheck */
public final class FsDoubleClickCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  public static void main(String[] a) throws Exception {
    java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").putBoolean("hand.detached", false); java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").putBoolean("hand.outDefault", true);   // the docked hand (the window is the default since core v0.248.0)
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B001")) sc = Scenario.parse(t);
    Game found = null;
    for (int seed = 1; seed < 400 && found == null; seed++) {
      Game x = new Game(sc, new Random(seed)); x.start(Collections.emptySet()); Random rnd = new Random(seed);
      for (int i = 0; i < 4000 && x.phase() != Game.Phase.OVER && x.decision() != null; i++) {
        Decision d = x.decision();
        if (d.kind == Kind.RESPOND && d.options.contains("FIRST_STRIKE") && x.hand(d.side).contains(Card.FIRST_STRIKE)) { found = x; break; }
        RandomPlayer.step(x, rnd);
      }
    }
    check(found != null, "a game offering First Strike");
    if (found == null) { finish(); return; }
    final Game fg = found; final Side fs = found.decision().side; final int before = found.encodedHistory().size();
    SwingUtilities.invokeAndWait(() -> {
      try {
        Standalone.setArt(System.getProperty("ccnue.art", "art"));
        Standalone s = new Standalone(fg); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
        s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh();
        check(s.panel.firstStrikeButtonShows(fg, fg.decision(), fs), "the First Strike button shows");
        GamePanel.HandBar bar = null; int idx = -1;
        for (GamePanel.HandBar b : new GamePanel.HandBar[] { s.panel.hand, s.panel.rowTop, s.panel.rowBottom, s.panel.bandHand }) {
          if (!b.isShowing() && b.getWidth() == 0) continue;
          java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(Math.max(1, b.getWidth()), Math.max(1, b.getHeight()), java.awt.image.BufferedImage.TYPE_INT_RGB);
          Graphics2D g2 = im.createGraphics(); b.paint(g2); g2.dispose();
          for (int i = 0; i < b.cards.size(); i++) if (b.cards.get(i) == Card.FIRST_STRIKE && !b.onRack.get(i)) { bar = b; idx = i; }
          if (bar != null) break;
        }
        check(bar != null, "the First Strike card is drawn in a hand");
        if (bar == null) return;
        Rectangle r = bar.rects.get(idx); Point p = new Point((int) r.getCenterX(), (int) r.getCenterY());
        s.panel.slotGuardUntil = 0;
        for (java.awt.event.MouseListener ml : bar.getMouseListeners()) ml.mousePressed(new MouseEvent(bar, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), MouseEvent.BUTTON1_DOWN_MASK, p.x, p.y, 1, false, MouseEvent.BUTTON1));
        int after = fg.encodedHistory().size();
        check(after > before && !fg.hand(fs).contains(Card.FIRST_STRIKE), "a single click plays First Strike");
        for (java.awt.event.MouseListener ml : bar.getMouseListeners()) ml.mousePressed(new MouseEvent(bar, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), MouseEvent.BUTTON1_DOWN_MASK, p.x, p.y, 2, false, MouseEvent.BUTTON1));
        check(fg.encodedHistory().size() == after, "the second click of a double click does nothing more");
      } catch (Exception e) { e.printStackTrace(); fails++; }
    });
    finish();
  }
  static void finish() { System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks); System.exit(fails == 0 ? 0 : 1); }
}

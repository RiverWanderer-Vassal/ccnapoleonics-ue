// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccue.engine.Side;
import java.util.*;
import javax.swing.*;

/** A Victory Banner won by a roll is placed on the board's edge and the Banner track only once that roll's dice have
 *  settled and its hits fallen (Mark, MD15 v BernaBot, 3 Dec 2026: "victory banners (as unit blocks) appear before the
 *  dice result is settled on the board").
 *  xvfb-run java -cp "build/mod:$V/*" ccnue.ui.BannerHoldCheck */
public final class BannerHoldCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static Game g; static Standalone s; static Side won; static int before, after;
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); setup(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    if (g != null) {
      SwingUtilities.invokeAndWait(() -> {
        BoardCanvas b = s.panel.board;
        b.trayStart = Clock.now();   // the roll just thrown
        s.panel.refresh();
        int shown = b.shownTrack(g, won).size();
        check(shown == before, "while the dice settle the track shows " + shown + " of " + after + " (was " + before + ")");
        check(Clock.now() < b.resultsAt(), "results not yet shown");
      });
      Thread.sleep(200);
      SwingUtilities.invokeAndWait(() -> check(s.panel.board.shownTrack(g, won).size() == before, "still held 0.2 s later"));
      long t0 = System.currentTimeMillis(); final int[] n = new int[1];
      while (System.currentTimeMillis() - t0 < 10000) { SwingUtilities.invokeAndWait(() -> n[0] = s.panel.board.shownTrack(g, won).size()); if (n[0] == after) break; Thread.sleep(50); }
      long ms = System.currentTimeMillis() - t0;
      check(n[0] == after, "placed once the dice have settled and the hits fallen (" + (ms + 200) + " ms after the roll)");
    }
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static void setup() throws Exception {
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B001")) sc = Scenario.parse(t);
    List<String> hist = null; Side w = null; int b0 = 0, b1 = 0;
    for (int seed = 1; seed < 200 && hist == null; seed++) {
      Game x = new Game(sc, new Random(seed)); x.start(Collections.emptySet()); Random rnd = new Random(seed);
      for (int i = 0; i < 3000 && x.phase() != Game.Phase.OVER && x.decision() != null; i++) {
        int r = x.rolls.size(); int[] bb = { x.bannerTrack(Side.TOP).size(), x.bannerTrack(Side.BOTTOM).size() };
        RandomPlayer.step(x, rnd);
        for (Side sd : Side.values()) if (x.bannerTrack(sd).size() > bb[sd.ordinal()] && x.rolls.size() > r && x.phase() != Game.Phase.OVER) {
          hist = x.encodedHistory(); w = sd; b0 = bb[sd.ordinal()]; b1 = x.bannerTrack(sd).size(); break; }
        if (hist != null) break;
      }
    }
    check(hist != null, "a roll that wins a banner");
    if (hist == null) return;
    g = Game.replay(sc, hist.subList(0, hist.size() - 1));
    s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel);
    s.panel.refresh();
    g.apply(Action.decode(hist.get(hist.size() - 1)));
    won = w; before = b0; after = b1;
  }
}

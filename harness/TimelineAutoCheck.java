// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import java.util.*;
import javax.swing.*;

/** MD15: the Prussian timeline roll is made by itself; its dice stay through the card played and the orders, and go when
 *  the units move (Mark, 1 Dec 2026; MD15 vs Richard [t1.1.18], [t2.1.38]: the card played had cleared them unseen).
 *  xvfb-run java -cp "build/mod:$V/*" ccnue.ui.TimelineAutoCheck */
public final class TimelineAutoCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static void run() throws Exception {
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MD15")) text = t;
    Game g = new Game(Scenario.parse(text), new Random(3)); g.start(Collections.emptySet());
    Random rnd = new Random(3);
    for (int i = 0; i < 4000; i++) {
      Decision d = g.decision();
      if (d != null && d.msg != null && d.msg.key.equals("prompt.timelineRoll")) break;
      RandomPlayer.step(g, rnd);
    }
    Decision d = g.decision();
    check(d != null && d.msg.key.equals("prompt.timelineRoll"), "the Prussian timeline roll is asked");
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel);
    int h0 = g.historySize(), r0 = g.rolls.size();
    s.panel.refresh(); SectionOnCardCheck.flush(); s.panel.refresh(); SectionOnCardCheck.flush();
    check(g.historySize() == h0 + 1 && g.rolls.size() > r0, "rolled by itself (" + (g.historySize() - h0) + " step, " + (g.rolls.size() - r0) + " roll)");
    s.panel.refresh(); SectionOnCardCheck.flush();
    check(g.historySize() == h0 + 1, "once only");
    BoardCanvas b = s.panel.board;
    b.paint(new java.awt.image.BufferedImage(1200, 800, java.awt.image.BufferedImage.TYPE_INT_ARGB).createGraphics());
    check(b.diceTimeline && b.diceAlpha(g) == 1f, "its dice are shown");
    Thread.sleep(3500);
    check(b.diceAlpha(g) == 1f, "and still shown after 3.5 s");
    // arrivals placed, then the card
    for (int i = 0; i < 30; i++) {
      Decision n = g.decision();
      if (n == null || n.kind == Decision.Kind.PLAY_CARD) break;
      RandomPlayer.step(g, rnd);
      check(b.diceAlpha(g) == 1f || n.kind == Decision.Kind.PLAY_CARD, "still shown while " + n.kind);
    }
    Decision pc = g.decision();
    check(pc != null && pc.kind == Decision.Kind.PLAY_CARD, "then the card is asked");
    g.apply(new Action(Action.Type.PLAY_CARD, pc.cards.get(0).name()));
    check(b.diceAlpha(g) == 1f, "the card played does not clear them");
    for (int i = 0; i < 40 && BoardCanvas.ordering(g); i++) RandomPlayer.step(g, rnd);
    b.trayStart = 1;   // long landed
    check(!BoardCanvas.ordering(g) && b.diceAlpha(g) == 0f, "gone once the orders are given and the units move (" + g.phase() + ")");
  }
}

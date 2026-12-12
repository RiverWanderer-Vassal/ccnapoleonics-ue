// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.engine.Action;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Pass and play (core HandOver, v0.84.0; Mark, 6 Dec 2026): two people, both sides, one screen. A real GamePanel in a
 * window, both sides held here (as Standalone), the option on: the screen is covered at the start and whenever the
 * decision passes to the other side; under the cover no hand is drawn; after the press only that side's cards, its whole
 * hand face up; the other side's hand never drawn (no backs); the option off is solo as before.
 * Run after tools/dev_build.sh, from the repo root:
 *   javac -cp "build/mod:$V/*" -d /tmp/ppc harness/PassPlayCheck.java
 *   xvfb-run -a java [-Dshots=dir] -cp "/tmp/ppc:build/mod:$V/*" ccnue.ui.PassPlayCheck      (expect ALL OK)
 */
public final class PassPlayCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  static Standalone s; static JFrame f;

  public static void main(String[] a) throws Exception {
    String art = System.getProperty("ccnue.art"); if (art != null) Standalone.setArt(art);
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false);
    ViewOptions.setQuiet(ViewOptions.Opt.PASS_AND_PLAY, true);
    on(() -> {
      Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(7)); g.start();
      s = new Standalone(g);
      f = new JFrame("pass and play"); s.panel = new GamePanel(s); f.add(s.panel); f.setSize(1440, 875); f.setVisible(true);
      s.panel.refresh();
    });
    settle();
    Side first = s.game.decision().side;
    on(() -> {
      check(s.panel.handOver().active(), "on: both sides here, option ticked");
      check(s.panel.handOver().covered(), "the start: covered for the side to play first");
      check(covers() >= 1, "the cover is in the window");
      for (Side sd : Side.values()) {
        check(s.panel.handShown(s.game, sd).isEmpty(), "under the cover: no " + sd + " hand drawn");
        check(!s.panel.faceUp(sd, s.game.hand(sd).get(0)), "under the cover: no " + sd + " card face up");
        check(!s.panel.mayShowHand(sd), "under the cover: " + sd + " hand window shows nothing");
      }
    });
    shot("ccn-pass-start.png");
    on(PassPlayCheck::press);
    settle();
    on(() -> {
      check(!s.panel.handOver().covered(), "pressed: uncovered");
      check(!s.panel.handShown(s.game, first).isEmpty(), "pressed: " + first + "'s hand drawn");
      boolean all = true; for (Card cd : s.game.hand(first)) all &= s.panel.faceUp(first, cd);
      check(all, "pressed: " + first + "'s whole hand face up");
      check(s.panel.handShown(s.game, first.other()).isEmpty(), "the waiting side's hand is not drawn at all (no backs)");
      check(s.panel.myTacticians(s.game, first.other()).isEmpty(), "the waiting side's Tactician cards are not drawn");
    });
    shot("ccn-pass-shown.png");

    // play on until the decision passes to the other side
    int steps = 0; boolean passed = false;
    while (steps++ < 400 && !passed) {
      on(() -> {
        Decision d = s.game.decision(); if (d == null || s.game.phase() == Game.Phase.OVER) return;
        Action x = null;
        for (int i = 0; i < 20 && x == null; i++) { Action y = RandomPlayer.choose(s.game, new Random(100 + i)); if (y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
        s.game.apply(x); s.panel.refresh();
      });
      settle();
      Decision d = s.game.decision();
      passed = d != null && d.side != null && d.side != first;
    }
    check(passed, "the decision passed to the other side (" + steps + " steps)");
    on(() -> {
      Side now = s.game.decision().side;
      check(s.panel.handOver().covered(), "passed: covered for " + now);
      check(s.panel.handShown(s.game, now).isEmpty() && s.panel.handShown(s.game, first).isEmpty(), "passed: neither hand drawn under the cover");
    });
    shot("ccn-pass-passed.png");
    on(PassPlayCheck::press); settle();
    on(() -> {
      Side now = s.game.decision().side;
      check(!s.panel.handShown(s.game, now).isEmpty() || s.game.hand(now).isEmpty(), "the other player pressed: " + now + "'s hand drawn");
      check(s.panel.handShown(s.game, first).isEmpty(), "and " + first + "'s not at all");
    });

    // the option off: solo as before
    on(() -> { ViewOptions.setQuiet(ViewOptions.Opt.PASS_AND_PLAY, false); s.panel.refresh(); });
    settle();
    on(() -> {
      check(!s.panel.handOver().active() && !s.panel.handOver().covered(), "off: no cover");
      check(!s.panel.handShown(s.game, first).isEmpty() && !s.panel.handShown(s.game, first.other()).isEmpty(), "off: both hands drawn as before (solo)");
    });
    on(() -> f.dispose());
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static int covers() { int n = 0; for (Component c : f.getLayeredPane().getComponents()) if (c.getClass().getName().startsWith("ccue.ui.HandOver")) n++; return n; }
  static void press() {
    for (Component c : f.getLayeredPane().getComponents())
      if (c.getClass().getName().startsWith("ccue.ui.HandOver")) { JButton b = find((Container) c); if (b != null) { b.doClick(); return; } }
    check(false, "no cover button to press");
  }
  static JButton find(Container c) { for (Component k : c.getComponents()) { if (k instanceof JButton) return (JButton) k; if (k instanceof Container) { JButton b = find((Container) k); if (b != null) return b; } } return null; }
  static void on(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }
  static void settle() throws Exception { for (int i = 0; i < 40; i++) { Thread.sleep(100); boolean[] busy = { false }; on(() -> busy[0] = s.panel.board.busy()); if (!busy[0]) break; } Thread.sleep(400); }
  static void shot(String name) throws Exception {
    String dir = System.getProperty("shots"); if (dir == null) return;
    on(() -> {
      JRootPane rp = f.getRootPane(); BufferedImage im = new BufferedImage(rp.getWidth(), rp.getHeight(), BufferedImage.TYPE_INT_RGB);
      Graphics2D g = im.createGraphics(); rp.paint(g); g.dispose();
      try { javax.imageio.ImageIO.write(im, "png", new File(dir, name)); } catch (Exception e) { check(false, "shot " + e); }
    });
  }
}

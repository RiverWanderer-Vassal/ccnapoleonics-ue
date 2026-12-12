// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import java.util.*;
import javax.swing.*;

/** MD15: a turn that ends with its last attack leaves its dice on the battlefield, in full, until they are read: the next
 *  turn's automatic Prussian timeline roll waits for a press ("Roll for the timeline") instead of replacing them (Mark, MD15
 *  v BernaBot, 3 Dec 2026: "the module is still clearing the dice at end of turn before I can read them ... perhaps we
 *  have to have a button to roll those dice").
 *  xvfb-run java -cp "build/mod:$V/*" ccnue.ui.LastTurnDiceCheck */
public final class LastTurnDiceCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static JButton find(java.awt.Container c, String text) {
    for (java.awt.Component x : c.getComponents()) {
      if (x instanceof JButton && text.equals(((JButton) x).getText())) return (JButton) x;
      if (x instanceof java.awt.Container) { JButton b = find((java.awt.Container) x, text); if (b != null) return b; }
    }
    return null;
  }
  static void run() throws Exception {
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MD15")) text = t;
    Scenario sc = Scenario.parse(text);
    // a game whose turn ends with an attack, just before the next turn's timeline roll
    List<String> hist = null;
    for (int seed = 1; seed < 400 && hist == null; seed++) {
      Game g = new Game(sc, new Random(seed)); g.start(Collections.emptySet()); Random rnd = new Random(seed);
      for (int i = 0; i < 3000; i++) {
        Decision d = g.decision(); if (d == null || g.phase() == Game.Phase.OVER) break;
        int r = g.rolls.size(); RandomPlayer.step(g, rnd);
        Decision n = g.decision();
        if (n != null && n.msg != null && n.msg.key.equals("prompt.timelineRoll") && g.rolls.size() > r) { hist = g.encodedHistory(); break; }
        if (n != null && n.msg != null && n.msg.key.equals("prompt.timelineRoll")) RandomPlayer.step(g, rnd);   // no dice before it: roll on
      }
    }
    check(hist != null, "a turn ending with its attack, before the timeline roll");
    if (hist == null) return;
    Game g = Game.replay(sc, hist.subList(0, hist.size() - 1));
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel);
    s.panel.refresh(); SectionOnCardCheck.flush();
    g.apply(Action.decode(hist.get(hist.size() - 1)));   // the turn's last attack
    int h0 = g.historySize();
    for (int i = 0; i < 3; i++) { s.panel.refresh(); SectionOnCardCheck.flush(); }
    BoardCanvas b = s.panel.board;
    b.trayStart = 1;   // long landed
    for (int i = 0; i < 3; i++) { s.panel.refresh(); SectionOnCardCheck.flush(); }
    b.paint(new java.awt.image.BufferedImage(1200, 800, java.awt.image.BufferedImage.TYPE_INT_ARGB).createGraphics());
    check(g.decision().msg.key.equals("prompt.timelineRoll"), "the timeline roll is asked");
    check(g.historySize() == h0, "not rolled by itself while the last dice are shown");
    check(b.lastTurnDiceShowing() && b.diceAlpha(g) == 1f, "the last turn's dice shown in full");
    check(b.cwRect != null, "and drawn on the battlefield (until 0.1.304 the tray began at the new turn: never drawn)");
    Thread.sleep(2500);
    check(b.diceAlpha(g) == 1f, "and still in full 2.5 s later (no fade)");
    JButton roll = find(s.panel, I18n.t("ui.panel.respond.TIMELINE_ROLL"));
    check(roll != null, "a Roll for the timeline button");
    if (roll == null) return;
    roll.doClick(); SectionOnCardCheck.flush(); s.panel.refresh(); SectionOnCardCheck.flush();
    check(g.historySize() == h0 + 1 && BoardCanvas.timelineRoll(g) || g.historySize() > h0, "the press rolls for the timeline");
    check(b.diceTimeline, "the timeline's dice now shown");
    base();
  }
  /** A Base Game scenario: the last attack's dice stay until the other side's Command card, then fade. */
  static void base() throws Exception {
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B001")) sc = Scenario.parse(t);
    List<String> hist = null;
    for (int seed = 1; seed < 400 && hist == null; seed++) {
      Game g = new Game(sc, new Random(seed)); g.start(Collections.emptySet()); Random rnd = new Random(seed);
      for (int i = 0; i < 3000; i++) {
        Decision d = g.decision(); if (d == null || g.phase() == Game.Phase.OVER) break;
        int r = g.rolls.size(), t = g.turn(); RandomPlayer.step(g, rnd);
        Decision n = g.decision();
        if (g.turn() != t && n != null && n.kind == Decision.Kind.PLAY_CARD && g.rolls.size() > r && g.rolls.size() <= g.turnRollStart) { hist = g.encodedHistory(); break; }
      }
    }
    check(hist != null, "Rolica: a turn ending with its attack");
    if (hist == null) return;
    Game g = Game.replay(sc, hist.subList(0, hist.size() - 1));
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel);
    s.panel.refresh(); SectionOnCardCheck.flush();
    g.apply(Action.decode(hist.get(hist.size() - 1)));
    s.panel.refresh(); SectionOnCardCheck.flush();
    BoardCanvas b = s.panel.board; b.trayStart = 1;
    b.paint(new java.awt.image.BufferedImage(1200, 800, java.awt.image.BufferedImage.TYPE_INT_ARGB).createGraphics());
    check(b.lastTurnDiceShowing() && b.cwRect != null, "Rolica: the last attack's dice drawn at the turn's end");
    Thread.sleep(2500);
    check(b.diceAlpha(g) == 1f, "Rolica: still in full 2.5 s later");
    Decision pc = g.decision();
    g.apply(new Action(Action.Type.PLAY_CARD, pc.cards.get(0).name())); s.panel.refresh(); SectionOnCardCheck.flush();
    Thread.sleep(2200);
    check(b.diceAlpha(g) == 0f, "Rolica: gone once the other side's card is played");
  }
}

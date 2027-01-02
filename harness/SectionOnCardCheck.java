// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Action;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * Epic: a card's section chosen on the card as it is played (Mark, 30 Nov 2026, Friedland [t12.2.383]: "allow that to be
 * selected as the card is played - e.g. the method used for CCA Epic (This should be a CORE STANDARD!!!!)"). In Mark and
 * Lars's Friedland (harness/fixtures/EPIC15-Friedland-26113001.hist), at each turn's first card: a Tactic card clicked in
 * the hand is lifted with a button for each section; a button plays it, and when its section is asked it is answered with
 * the one chosen; the card clicked again goes back.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/SectionOnCardCheck.java
 *   xvfb-run java -cp "build/mod:$V/*" ccnue.ui.SectionOnCardCheck
 */
public final class SectionOnCardCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  public static void main(String[] a) throws Exception {
    java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").putBoolean("hand.detached", false); java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").putBoolean("hand.outDefault", true);   // the docked hand (the window is the default since core v0.248.0)
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static void run() throws Exception {
    List<String> hist = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/EPIC15-Friedland-26113001.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("EPIC15")) sc = Scenario.parse(t);
    // the steps where a side is to play its first card holding a Tactic card that names no section
    Game walk = Game.replay(sc, Collections.<String>emptyList());
    List<Integer> at = new ArrayList<>();
    for (int i = 0; i < hist.size() && at.size() < 4; i++) {
      Decision d = walk.decision();
      if (d != null && d.kind == Kind.PLAY_CARD && (walk.epicCards() == null || walk.epicCards().length == 0 || walk.epicCards()[0] == null))
        for (Card cd : d.cards) if (!cd.section && !cd.isTakeCommand() && cd != Card.COUNTER_ATTACK) { at.add(i); break; }
      walk.applyRecorded(Action.decode(hist.get(i)));
    }
    check(!at.isEmpty(), "turns found where a Tactic card may be played first: " + at);
    int tried = 0;
    for (int step : at) {
      for (Board.Flank want : new Board.Flank[] { Board.Flank.RIGHT, Board.Flank.LEFT }) {
        Game x = Game.replay(sc, hist.subList(0, step)); Panelled p = new Panelled(x);
        Decision d = x.decision();
        Card tac = null; for (Card cd : d.cards) if (!cd.section && !cd.isTakeCommand() && cd != Card.COUNTER_ATTACK) { tac = cd; break; }
        GamePanel.HandBar hb = bar(p, tac);
        if (hb == null) { check(false, "step " + step + ": the hand shows " + tac); continue; }
        int i = hb.cards.indexOf(tac); Rectangle r = hb.rects.get(i);
        press(hb, r.x + r.width / 2, r.y + 12);
        paint(hb);
        if (hb.secButtons.isEmpty()) { Decision td = null; try { td = x.tryOn(Collections.singletonList(new Action(Action.Type.PLAY_CARD, tac.name()))).decision(); } catch (RuntimeException ex) { System.out.println("  trial: " + ex); }
          System.out.println("  selected " + p.s.panel.selectedCard + ", choices " + hb.sectionChoices(x, tac) + ", trial " + (td == null ? null : td.kind + " " + td.options + " " + (td.msg == null ? "" : Arrays.toString(td.msg.args))) + ", epic " + x.board.isEpic() + ", canAct " + p.s.canAct(d.side)); }
        if (System.getProperty("shot") != null && step == 65 && want == Board.Flank.RIGHT) {
          java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(hb.getWidth() * 2, hb.getHeight() * 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
          java.awt.Graphics2D gr = im.createGraphics(); gr.scale(2, 2); hb.paint(gr); gr.dispose();
          javax.imageio.ImageIO.write(im, "png", new java.io.File(System.getProperty("shot")));
        }
        check(hb.secButtons.size() >= 2, "step " + step + ": " + tac + " lifted with " + hb.secButtons.size() + " section buttons");
        if (want == Board.Flank.RIGHT) {   // the card again: back in the hand, nothing sent
          int h0 = x.historySize();
          press(hb, r.x + r.width / 2, r.y + 12); paint(hb);
          check(x.historySize() == h0 && p.s.panel.selectedCard == null && hb.secButtons.isEmpty(), "step " + step + ": clicked again, it goes back and nothing is sent");
          press(hb, r.x + r.width / 2, r.y + 12); paint(hb);
        }
        Rectangle b = null; for (Object[] o : hb.secButtons) if (o[1] == want) b = (Rectangle) o[0];
        if (b == null) { check(false, "step " + step + ": a button for " + want); continue; }
        int h0 = x.historySize();
        press(hb, b.x + b.width / 2, b.y + b.height / 2); flush();
        check(x.historySize() > h0 && Action.decode(x.encodedHistory().get(h0)).type == Action.Type.PLAY_CARD, "step " + step + ": the " + want + " button plays " + tac);
        // the second card, from the Courier Rack: a Tactic card there gets its own section buttons; else a card is taken
        Decision n = x.decision();
        Board.Flank want2 = null;
        if (n != null && n.kind == Kind.CHOOSE_CARD) {
          Card two = null; for (Card cd : n.cards) if (!cd.section && !cd.isTakeCommand() && cd != Card.COUNTER_ATTACK) { two = cd; break; }
          GamePanel.HandBar rb = two == null ? null : rackBar(p, two);
          if (two != null && rb != null) {
            int j = -1; for (int k = 0; k < rb.cards.size(); k++) if (rb.cards.get(k) == two && rb.onRack.get(k)) j = k;
            Rectangle rr = rb.rects.get(j); press(rb, rr.x + rr.width / 2, rr.y + 12); paint(rb);
            check(rb.secButtons.size() >= 2, "step " + step + ": the rack's " + two + " lifted with " + rb.secButtons.size() + " section buttons");
            for (Object[] o : rb.secButtons) if (o[1] != want) { want2 = (Board.Flank) o[1]; Rectangle bb = (Rectangle) o[0]; press(rb, bb.x + bb.width / 2, bb.y + bb.height / 2); flush(); break; }
          } else {
            Card any = null; for (Card cd : n.cards) if (!cd.section || cd.orders(want) == 0) { any = cd; break; }
            if (any != null) { x.apply(new Action(Action.Type.CHOOSE_CARD, any.name())); }
          }
        }
        for (int k = 0; k < 4; k++) { p.s.panel.refresh(); flush(); }
        List<Board.Flank> got = new ArrayList<>();
        for (int k = h0; k < x.historySize(); k++) { Action ac = Action.decode(x.encodedHistory().get(k)); if (ac.type == Action.Type.ORDER_SECTION) got.add(Board.Flank.valueOf(ac.arg(0))); }
        Decision after = x.decision();
        check(got.contains(want), "step " + step + ": the hand card's section answered " + want + " (sections sent " + got + ", now " + (after == null ? "-" : after.kind) + ")");
        if (want2 != null) check(got.contains(want2), "step " + step + ": the rack card's section answered " + want2);
        check(after == null || after.kind != Kind.ORDER_SECTION, "step " + step + ": no section asked again");
        tried++;
      }
    }
    check(tried > 0, "section buttons tried " + tried + " times");
  }
  static GamePanel.HandBar bar(Panelled p, Card cd) {
    for (GamePanel.HandBar b : new GamePanel.HandBar[] { p.s.panel.hand, p.s.panel.rowTop, p.s.panel.rowBottom, p.s.panel.bandHand }) {
      if (b == null || b.getWidth() <= 0 || b.getHeight() <= 0) continue;
      paint(b);
      if (b.cards.contains(cd)) return b;
    }
    return null;
  }
  static GamePanel.HandBar rackBar(Panelled p, Card cd) {
    for (GamePanel.HandBar b : new GamePanel.HandBar[] { p.s.panel.hand, p.s.panel.rowTop, p.s.panel.rowBottom, p.s.panel.bandHand, p.s.panel.bandRack }) {
      if (b == null || b.getWidth() <= 0 || b.getHeight() <= 0) continue;
      paint(b);
      for (int k = 0; k < b.cards.size(); k++) if (b.cards.get(k) == cd && b.onRack.get(k)) return b;
    }
    return null;
  }
  /** Runs what was queued on the event thread (the section answered by invokeLater), from the event thread itself. */
  static void flush() throws Exception {
    java.awt.EventQueue q = java.awt.Toolkit.getDefaultToolkit().getSystemEventQueue();
    for (int n = 0; n < 200 && q.peekEvent() != null; n++) {
      java.awt.AWTEvent e = q.getNextEvent();
      if (e instanceof java.awt.ActiveEvent) ((java.awt.ActiveEvent) e).dispatch();
    }
  }
  static void paint(JComponent b) {
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(b.getWidth(), b.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
    java.awt.Graphics2D gr = im.createGraphics(); b.paint(gr); gr.dispose();
  }
  static void press(JComponent on, int x, int y) {
    MouseEvent e = new MouseEvent(on, MouseEvent.MOUSE_PRESSED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1);
    for (java.awt.event.MouseListener ml : on.getMouseListeners()) ml.mousePressed(e);
  }
  static final class Panelled {
    final Standalone s;
    Panelled(Game g) {
      s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
      s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh();
    }
  }
}

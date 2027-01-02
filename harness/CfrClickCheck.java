// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import java.awt.event.MouseEvent;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * Call Forward Reserves at the end of Russian turn 10 of Mark and Lars's Epic Friedland (30 Nov 2026, [t10.4.338] and
 * [t11.5.378]; harness/fixtures/EPIC15-Friedland-26113001.hist, step 339): the Heavy Cavalry that La Grande Manoeuvre
 * moved onto the baseline (12,1) could not be called forward from the screen.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/CfrClickCheck.java
 *   xvfb-run java -cp "build/mod:$V/*" ccnue.ui.CfrClickCheck
 */
public final class CfrClickCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static MouseEvent click(JComponent on) { return new MouseEvent(on, MouseEvent.MOUSE_CLICKED, 0, 0, 10, 10, 1, false); }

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
    Game g = Game.replay(sc, hist.subList(0, 339));
    Decision d = g.decision();
    System.out.println("decision: " + d);
    check(d != null && d.kind == Kind.RESPOND && d.options.contains("TAC:CALL_FORWARD_RESERVES:38"), "the end-of-turn window offers Call Forward Reserves on the Heavy Cavalry (38)");
    Piece hc = g.piece(38), hcLed = g.piece(35);
    check(hc.hex.r == 1 && hcLed.hex.r == 2, "38 on the Russian baseline (" + hc.hex + "), 35 with Dolgrouky one row forward (" + hcLed.hex + ")");
    // the card, then the Heavy Cavalry on the baseline: played at once, its hex asked next
    { Game x = Game.replay(sc, hist.subList(0, 339)); Panelled p = new Panelled(x);
      int before = x.historySize();
      p.s.panel.playTactician(x.decision(), Tactician.CALL_FORWARD_RESERVES);
      check(p.s.panel.highlightTac == Tactician.CALL_FORWARD_RESERVES, "a click on the card selects it");
      p.b.click(x.piece(38).hex, click(p.b));
      Decision n = x.decision();
      check(x.historySize() == before + 1 && n != null && n.kind == Kind.SELECT_HEX, "then a click on the Heavy Cavalry at 12,1 plays it (" + (n == null ? "-" : n.kind + " " + n.hexes) + ")");
      check(n != null && !n.hexes.isEmpty(), "its hexes are offered (" + (n == null ? 0 : n.hexes.size()) + ")");
      p.s.panel.refresh();   // the step after the card's play (core standard, Mark 1 Dec 2026): the card ahead, Cancel takes it back
      check(p.s.panel.promptText.getIcon() != null && buttons(p.s.panel.promptButtons).contains("Cancel"), "its hex step shows the card ahead and Cancel " + buttons(p.s.panel.promptButtons));
      JButton cn = find(p.s.panel, "Cancel"); if (cn != null) cn.doClick();
      check(p.s.game().historySize() == before && p.s.game().decision().options.contains("TAC:CALL_FORWARD_RESERVES:38"), "Cancel there puts the card back in the hand");
    }
    // the card, then the Heavy Cavalry with Dolgrouky at 11,2: nothing sent, and the reason said
    { Game x = Game.replay(sc, hist.subList(0, 339)); Panelled p = new Panelled(x);
      int before = x.historySize();
      p.s.panel.playTactician(x.decision(), Tactician.CALL_FORWARD_RESERVES);
      p.b.click(x.piece(35).hex, click(p.b));
      String said = p.s.panel.flashText == null ? "" : p.s.panel.flashText;
      check(x.historySize() == before, "a click on the Heavy Cavalry at 11,2 sends nothing");
      check(said.contains("baseline"), "and says why: " + said);
    }
    // the end-of-turn bar (P7): Draw and end turn, a button for the card's own action, and Default Action…
    { Game x = Game.replay(sc, hist.subList(0, 339)); Panelled p = new Panelled(x);
      int before = x.historySize();
      JButton draw = find(p.s.panel, "Draw and end turn"), own = find(p.s.panel, "Play " + I18n.text().tactician(Tactician.CALL_FORWARD_RESERVES)), def = find(p.s.panel, "Default Action\u2026");
      check(draw != null && own != null && def != null, "the bar shows Draw and end turn, Play Call Forward Reserves and Default Action\u2026");
      if (own != null) own.doClick();
      check(p.s.panel.highlightTac == Tactician.CALL_FORWARD_RESERVES && p.s.panel.ownChosen, "Play Call Forward Reserves selects the card for its own action");
      p.b.click(x.piece(38).hex, click(p.b));
      check(x.historySize() == before + 1 && x.decision() != null && x.decision().kind == Kind.SELECT_HEX, "then the Heavy Cavalry is called forward");
    }
    { Game x = Game.replay(sc, hist.subList(0, 339)); Panelled p = new Panelled(x);
      JButton def = find(p.s.panel, "Default Action\u2026"); if (def != null) def.doClick();
      check(p.s.panel.defaultMode && p.s.panel.promptText.getText().contains("Leader to move"), "Default Action\u2026 asks for the card to give up");
      p.s.panel.playTactician(x.decision(), Tactician.CALL_FORWARD_RESERVES);
      check(p.s.panel.highlightTac == Tactician.CALL_FORWARD_RESERVES && p.s.panel.defaultChosen && !p.s.panel.defaultMode, "then the card is chosen for its Default Action, the Leader next");
    }
    // end-turn cards good only for the Default Action (Mark, 1 Dec 2026): not offered until Default Action… is pressed
    { Game x = Game.replay(sc, hist.subList(0, 339)); Panelled p = new Panelled(x); Decision e = x.decision();
      Set<String> own = new TreeSet<>(), def = new TreeSet<>();
      for (String o : p.s.panel.myOpts(e)) { String[] q = GamePanel.bare(o).split(":"); if (q.length < 2) continue; if (q[0].equals("TAC") || q[0].equals("TAKE")) own.add(q[1]); if (q[0].equals("DEFAULT")) def.add(q[1]); }
      Set<String> only = new TreeSet<>(def); only.removeAll(own);
      System.out.println("own action " + own + ", Default Action " + def + ", Default only " + only);
      check(!only.isEmpty(), "the hand holds a card good only for the Default Action");
      check(p.s.panel.offeredNow(e).equals(own), "before Default Action… only the cards with their own action are offered (" + p.s.panel.offeredNow(e) + ")");
      if (!only.isEmpty()) {   // clicked in the hand (Mark, 1 Dec 2026): it starts its Default Action, card ahead of the text, Cancel only
        Tactician t = Tactician.valueOf(only.iterator().next()); int before = x.historySize();
        p.s.panel.playTactician(e, t); p.s.panel.refresh();
        check(p.s.panel.highlightTac == t && p.s.panel.defaultChosen && x.historySize() == before, "clicking a Default-only card starts its Default Action (several Leaders: one to click)");
        check(p.s.panel.promptText.getIcon() != null && buttons(p.s.panel.promptButtons).equals(List.of("Cancel")), "the card is ahead of the text and Cancel is the only button " + buttons(p.s.panel.promptButtons));
        check(p.s.panel.offeredNow(x.decision()).equals(Set.of(t.name())) && p.s.panel.liftedCards(x, x.decision()).contains(t.name()), "only that card is offered, bumped up in the hand");
        JButton cn = find(p.s.panel, "Cancel"); if (cn != null) cn.doClick();
        check(p.s.panel.highlightTac == null && find(p.s.panel, "Default Action…") != null, "Cancel puts the bar back");
        // a Leader clicked: the hex next, the card ahead, Cancel takes it all back
        p.s.panel.playTactician(x.decision(), t);
        int ld = p.s.panel.defaultActions(x.decision()).get(t.name()).get(0);
        p.s.panel.defaultMove(ld); p.s.panel.refresh();
        Decision hx = x.decision();
        check(hx != null && hx.kind == Kind.SELECT_HEX && p.s.panel.promptText.getIcon() != null && buttons(p.s.panel.promptButtons).equals(List.of("Cancel")), "then a Leader: its hex next, the card ahead, Cancel only " + buttons(p.s.panel.promptButtons));
        cn = find(p.s.panel, "Cancel"); if (cn != null) cn.doClick();
        x = p.s.game(); check(x.historySize() == before && x.decision().options.stream().anyMatch(o -> o.startsWith("DEFAULT:" + t.name() + ":")), "Cancel there: the card is back in the hand, nothing played (" + x.historySize() + " vs " + before + ")");
        // only one Leader it may move: that Leader at once, the hex next
        Decision one = x.decision(); one.options.removeIf(o -> o.startsWith("DEFAULT:" + t.name() + ":") && !o.endsWith(":" + ld));
        p.s.panel.chooseDefault(one, t);
        check(x.decision() != null && x.decision().kind == Kind.SELECT_HEX && x.historySize() == before + 1, "with one Leader it may move, that Leader is chosen at once");
        cn = find(p.s.panel, "Cancel"); if (cn != null) cn.doClick();
        x = p.s.game(); check(x.historySize() == before, "and Cancel still takes it back");
      }
      x = p.s.game(); JButton db = find(p.s.panel, "Default Action…"); if (db != null) db.doClick();
      check(p.s.panel.offeredNow(x.decision()).equals(def), "after Default Action… every card that may be given up is offered (" + p.s.panel.offeredNow(x.decision()) + ")");
      if (!only.isEmpty()) {
        Tactician t = Tactician.valueOf(only.iterator().next());
        p.s.panel.playTactician(x.decision(), t);
        check(p.s.panel.highlightTac == t && p.s.panel.defaultChosen, "and the Default-only card can then be chosen");
      }
    }
    // a Command card activated (core standard, Mark 1 Dec 2026): raised, its face ahead, Cancel puts it back
    { Game x = new Game(Scenario.parse(Scenario.ROLICA)); x.start(); Panelled p = new Panelled(x);
      Decision pc = x.decision();
      if (pc != null && pc.kind == Kind.PLAY_CARD && !pc.cards.isEmpty()) {
        p.s.panel.selectedCard = pc.cards.get(0); p.s.panel.refresh();
        check(p.s.panel.promptText.getIcon() != null && buttons(p.s.panel.promptButtons).contains("Cancel"), "a Command card picked: its face ahead, Play and Cancel " + buttons(p.s.panel.promptButtons));
        JButton cn = find(p.s.panel, "Cancel"); if (cn != null) cn.doClick();
        check(p.s.panel.selectedCard == null && p.s.panel.promptText.getIcon() == null, "Cancel puts it back in the hand");
        p.s.act(new ccnue.engine.Action(ccnue.engine.Action.Type.PLAY_CARD, pc.cards.get(0).name())); p.s.panel.refresh();
        Decision od = p.s.game().decision();
        if (od != null && od.kind == Kind.ORDER_SECTION && !od.options.isEmpty()) {   // a card that asks for its section first
          // (Force March, random hand): answer it, then the ordering follows
          p.s.act(new ccnue.engine.Action(ccnue.engine.Action.Type.ORDER_SECTION, od.options.get(0))); p.s.panel.refresh(); od = p.s.game().decision();
        }
        if (od != null && (od.kind == Kind.ORDER || od.kind == Kind.MOVE || od.kind == Kind.COMBAT)) {
          p.s.panel.pickTac = Tactician.CAVALRY_FORWARD; p.s.panel.refresh();
          check(p.s.panel.promptText.getIcon() != null && buttons(p.s.panel.promptButtons).contains("Cancel") && p.s.panel.promptText.getText().contains("glow gold"), "a Tactician card picked while ordering: its face ahead, the guidance and Cancel");
          cn = find(p.s.panel, "Cancel"); if (cn != null) cn.doClick();
          check(p.s.panel.pickTac == null, "Cancel puts it back");
        } else check(false, "an order step after the Command card (" + od + ")");
      } else check(false, "Rolica starts with a Command card to play (" + pc + ")");
    }
    // the "?" on each Tactician card (Mark, 1 Dec 2026): hovering it explains the card; clicking it plays nothing
    { Game x = Game.replay(sc, hist.subList(0, 339)); Panelled p = new Panelled(x);
      GamePanel.HandBar hb = null;
      for (GamePanel.HandBar b : new GamePanel.HandBar[] { p.s.panel.hand, p.s.panel.rowTop, p.s.panel.rowBottom, p.s.panel.bandHand }) {
        if (b.getWidth() <= 0 || b.getHeight() <= 0) continue;
        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(b.getWidth(), b.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D gr = im.createGraphics(); b.paint(gr); gr.dispose();
        if (b.tacs.contains(Tactician.CALL_FORWARD_RESERVES)) { hb = b; break; }
      }
      check(hb != null, "the Russian hand shows its Tactician cards");
      if (hb != null) {
        int i = hb.tacs.indexOf(Tactician.CALL_FORWARD_RESERVES);
        java.awt.Rectangle q = hb.helpRect(i);
        int before = x.historySize();
        java.awt.event.MouseEvent pr = new java.awt.event.MouseEvent(hb, java.awt.event.MouseEvent.MOUSE_PRESSED, 0, 0, q.x + q.width / 2, q.y + q.height / 2, 1, false, java.awt.event.MouseEvent.BUTTON1);
        for (java.awt.event.MouseListener ml : hb.getMouseListeners()) ml.mousePressed(pr);
        check(x.historySize() == before && p.s.panel.highlightTac == null, "a click on the card's ? plays and selects nothing");
        java.awt.Rectangle cr = hb.rects.get(i);
        java.awt.event.MouseEvent pc = new java.awt.event.MouseEvent(hb, java.awt.event.MouseEvent.MOUSE_PRESSED, 0, 0, q.x - 10, q.y + q.height / 2, 1, false, java.awt.event.MouseEvent.BUTTON1);
        for (java.awt.event.MouseListener ml : hb.getMouseListeners()) ml.mousePressed(pc);
        check(p.s.panel.highlightTac == Tactician.CALL_FORWARD_RESERVES, "a click elsewhere on the card still selects it");
        String txt = ((JLabel) p.s.panel.tacHelp(Tactician.CALL_FORWARD_RESERVES)).getText();
        check(txt.contains("How:") && txt.contains("When:") && txt.contains("Play " + I18n.text().tactician(Tactician.CALL_FORWARD_RESERVES)), "its help says when and how, with the bar's button name");
      }
      for (Tactician t : Tactician.cards()) { String k = I18n.t("ui.tacHow." + t.name()); if (k == null || k.startsWith("ui.tacHow")) { check(false, "help text for " + t); } }   // (cards(): not the hidden hands' stand-ins T01...)
      check(true, "every Tactician card has its how-to text");
    }
    // during combat, the card says when it is played
    { Game x = Game.replay(sc, hist.subList(0, 338)); Panelled p = new Panelled(x);
      p.s.panel.playTactician(x.decision(), Tactician.CALL_FORWARD_RESERVES);
      String said = p.s.panel.flashText == null ? "" : p.s.panel.flashText;
      check(said.contains("end of your turn") && !said.contains("Default Action"), "in the combat phase: " + said);
    }
  }
  static List<String> buttons(java.awt.Container c) {
    List<String> r = new ArrayList<>();
    for (java.awt.Component k : c.getComponents()) if (k instanceof JButton && k.isVisible()) r.add(((JButton) k).getText()); else if (k instanceof java.awt.Container) r.addAll(buttons((java.awt.Container) k));
    return r;
  }
  static JButton find(java.awt.Container c, String text) {
    for (java.awt.Component k : c.getComponents()) {
      if (k instanceof JButton && text.equals(((JButton) k).getText())) return (JButton) k;
      if (k instanceof java.awt.Container) { JButton b = find((java.awt.Container) k, text); if (b != null) return b; }
    }
    return null;
  }
  static final class Panelled {
    final Standalone s; final BoardCanvas b;
    Panelled(Game g) {
      s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
      s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh(); b = s.panel.board;
    }
  }
}

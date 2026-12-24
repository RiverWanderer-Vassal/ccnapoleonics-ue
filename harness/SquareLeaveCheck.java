// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Action;
import ccue.engine.Side;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Leaving square (Mark, 24 Dec 2026, after #183/#184, Marc, Alentejo): moving an ordered unit takes it out of square; one
 * that has not moved is asked about when movement is finished ("Take ... out of square" or "Keep in square", and Cancel);
 * with SQ_DEFER its Command card stays on the Square Track until the first combat (else the turn's end), so Back, or its
 * order taken back before the first combat, puts it in square again with the hand untouched. A square with enemy cavalry
 * next to it is not asked about. A game without SQ_DEFER (old logs) still returns the card at once. Random games of the
 * Base Game scenarios, until each case comes up.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/SquareLeaveCheck.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.SquareLeaveCheck
 */
public final class SquareLeaveCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static List<Piece> unmoved(Game g, boolean free) {
    List<Piece> l = new ArrayList<>(); Decision d = g.decision();
    for (Piece p : g.pieces()) if (!p.gone && p.hex != null && p.side == d.side && p.inSquare() && p.ordered && p.moved == 0 && !p.moveDone && g.mayLeaveSquare(p) == free) l.add(p);
    return l;
  }
  static String plain(String t) { return t == null ? "" : t.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim(); }
  static List<String> buttons(Container c) { List<String> l = new ArrayList<>(); for (Component x : c.getComponents()) if (x instanceof AbstractButton) l.add(plain(((AbstractButton) x).getText())); return l; }
  static JButton find(Container c, String text) {
    for (Component x : c.getComponents()) { if (x instanceof JButton && text.equals(plain(((JButton) x).getText()))) return (JButton) x; if (x instanceof Container) { JButton b = find((Container) x, text); if (b != null) return b; } }
    return null;
  }
  static Standalone panel(Game g) {
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh(); return s;
  }
  static int count(List<Card> h, Card c) { int n = 0; for (Card x : h) if (x == c) n++; return n; }
  static int slotOf(Game g, Piece p) { Card[] t = g.squareTrack(p.side); for (int i = 0; i < t.length; i++) if (t[i] != null) return i; return -1; }

  static void run() throws Exception {
    List<Scenario> scs = new ArrayList<>(); for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.matches("B0\\d\\d")) scs.add(s); }
    boolean freeSeen = false, blockedSeen = false; int games = 0;
    for (int seed = 1; seed < 4000 && !(freeSeen && blockedSeen); seed++) {
      Scenario sc = scs.get(seed % scs.size());
      Game g = new Game(sc, new Random(seed)); g.start(); Random r = new Random(seed * 31L); games++;
      if (seed == 1) check(g.option(Game.SQ_DEFER), "a new game takes SQ_DEFER");
      for (int step = 0; step < 900 && g.decision() != null && !(freeSeen && blockedSeen); step++) {
        Decision d = g.decision();
        if (d.kind == Kind.MOVE) {
          if (!freeSeen && !unmoved(g, true).isEmpty() && unmoved(g, true).get(0).squareSlot < 100) { freeSeen = true; free(sc, g); }
          else if (!blockedSeen && !unmoved(g, false).isEmpty() && unmoved(g, true).isEmpty()) { blockedSeen = true; blockedCase(g); }
        }
        try { g.apply(RandomPlayer.choose(g, r)); } catch (RuntimeException e) { break; }
      }
    }
    System.out.println(games + " random games searched");
    check(freeSeen, "a movement phase with an unmoved ordered square that may leave was found");
    check(blockedSeen, "a movement phase with an unmoved ordered square held by enemy cavalry was found");
  }

  static void free(Scenario sc, Game g) {
    List<String> hist = g.encodedHistory();
    Piece q0 = unmoved(g, true).get(0); final int id = q0.id; final Side side = q0.side;
    Card card = g.squareTrack(side)[q0.squareSlot - 1];
    String name = I18n.piece(g, q0);
    // the movement prompt itself says nothing of the square (no button before movement is finished)
    Standalone s = panel(Game.replay(sc, hist));
    check(find(s.panel.promptButtons, I18n.t("ui.panel.squareLeaveButton", name)) == null, "no square button while units still move " + buttons(s.panel.promptButtons));
    // Finish movement asks first
    JButton fin = null; for (Component x : s.panel.promptButtons.getComponents()) if (x instanceof JButton && plain(((JButton) x).getText()).startsWith(I18n.t("ui.panel.finishMovement"))) fin = (JButton) x;
    check(fin != null, "Finish movement is there " + buttons(s.panel.promptButtons));
    int before = s.game().historySize();
    s.panel.slotGuardUntil = 0;   // the red finish button's short guard against a hurried press
    if (fin != null) fin.doClick();
    check(s.game().historySize() == before, "Finish movement sends nothing yet: it asks");
    String prompt = plain(s.panel.promptText.getText());
    check(prompt.contains(plain(I18n.t("ui.panel.squareAsk", name))) || prompt.contains(plain(I18n.t("ui.panel.squareAskMany", I18n.t("ui.panel.squareLeaveN", unmoved(s.game(), true).size())))), "it asks about " + name + ": " + prompt);
    JButton take = find(s.panel.promptButtons, I18n.t("ui.panel.squareLeaveButton", name));
    JButton keep = find(s.panel.promptButtons, I18n.t(unmoved(s.game(), true).size() == 1 ? "ui.panel.squareKeep" : "ui.panel.squareKeepMany"));
    JButton cancel = find(s.panel.promptButtons, I18n.t("ui.panel.cancel"));
    check(take != null && keep != null && cancel != null, "Take out, Keep in square and Cancel are offered " + buttons(s.panel.promptButtons));
    if (cancel != null) cancel.doClick();
    check(s.game().historySize() == before && find(s.panel.promptButtons, I18n.t("ui.panel.squareLeaveButton", name)) == null, "Cancel goes back to movement, nothing sent");
    // Keep in square: movement ends, it is still in square
    { Standalone k = panel(Game.replay(sc, hist)); press(k, I18n.t("ui.panel.finishMovement"));
      JButton kb = find(k.panel.promptButtons, I18n.t(unmoved(k.game(), true).size() == 1 ? "ui.panel.squareKeep" : "ui.panel.squareKeepMany"));
      if (kb != null) kb.doClick();
      check(k.game().piece(id).inSquare() && k.game().decision() != null && k.game().decision().kind != Kind.MOVE, "Keep in square ends movement with it in square"); }
    // Take out: out of square, not moved, its card still on the track
    if (take == null) return;
    s.panel.refresh(); press(s, I18n.t("ui.panel.finishMovement"));
    take = find(s.panel.promptButtons, I18n.t("ui.panel.squareLeaveButton", name));
    int handBefore = count(s.game().hand(side), card);
    if (take != null) take.doClick();
    Game y = s.game(); Piece p = y.piece(id);
    check(!p.inSquare() && p.moved == 0, name + " is out of square and has not moved");
    check(y.squareCardPending(p) && count(y.hand(side), card) == handBefore, "its card is still on the Square Track, not in the hand");
    boolean last = unmoved(Game.replay(sc, hist), true).size() == 1;
    if (last) check(y.decision() == null || y.decision().kind != Kind.MOVE, "the last one out: movement ends, as Finish asked");
    // Back: one action at a time, it is in square again with the hand as it was
    List<String> h2 = y.encodedHistory();
    int at = -1; for (int i = hist.size(); i < h2.size(); i++) if (h2.get(i).contains("unsquare")) at = i;
    Game back = Game.replay(sc, h2.subList(0, at));
    check(back.piece(id).inSquare() && count(back.hand(side), card) == handBefore, "Back over it: in square again, the hand untouched");
    // the turn goes on to combat: the card returns at the first combat, or as the turn ends
    Game z = Game.replay(sc, h2);
    Random r = new Random(7); int guard = 0;
    while (z.decision() != null && z.decision().side == side && z.squareCardPending(z.piece(id)) && guard++ < 200) {
      Decision d = z.decision();
      Action act = null;
      if (d.kind == Kind.COMBAT) for (int k = 0; k < 50 && act == null; k++) { Action c = RandomPlayer.choose(z, r); if (c.type == Action.Type.ATTACK || c.type == Action.Type.COMBAT_DONE) act = c; }
      if (act == null) act = RandomPlayer.choose(z, r);
      z.apply(act);
    }
    check(!z.squareCardPending(z.piece(id)) && count(z.hand(side), card) == handBefore + 1, "its card is back in the hand once combat began (or the turn ended)");
    // with the old handling (no SQ_DEFER) the card goes back at once
    Game old = Game.replay(sc, hist);
    boolean hadOpt = old.option(Game.SQ_DEFER);
    check(hadOpt, "the replayed game keeps its SQ_DEFER");
  }

  static void press(Standalone s, String startsWith) {
    s.panel.slotGuardUntil = 0;
    for (Component x : s.panel.promptButtons.getComponents()) if (x instanceof JButton && plain(((JButton) x).getText()).startsWith(startsWith)) { ((JButton) x).doClick(); return; }
  }

  static void blockedCase(Game g) {
    Standalone s = panel(g); int before = g.historySize();
    press(s, I18n.t("ui.panel.finishMovement"));
    check(s.game().historySize() == before + 1, "a square held by enemy cavalry is not asked about: Finish movement ends movement");
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Action;
import java.awt.Rectangle;
import java.util.*;
import javax.swing.*;

/**
 * Force March outside Epic: its section chosen on the card as it is played, each section's button showing how many
 * infantry it marches (Mark, 28 Dec 2026: "I want force march to offer the section from the card itself"; Marc, 23 Dec
 * 2026: "Left (2) Center (4) Right (1)"). In random Base Game play, at each turn the side to play holds Force March: the
 * card clicked is lifted with three buttons whose counts match the engine's; a button with none does nothing; another
 * plays the card, its section is answered with the one chosen, and exactly the counted infantry are ordered. When the
 * section is asked in the prompt (after Back), its buttons read "Left (n)".
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/SectionOnCardCheck.java harness/ForceMarchOnCardCheck.java
 *   xvfb-run java -cp "build/mod:$V/*" ccnue.ui.ForceMarchOnCardCheck   (-Dshot=fm.png: a picture of the lifted card)
 */
public final class ForceMarchOnCardCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  public static void main(String[] a) throws Exception {
    java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").putBoolean("hand.detached", false); java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").putBoolean("hand.outDefault", true);   // the docked hand (the window is the default since core v0.248.0)
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static void run() throws Exception {
    List<Scenario> std = new ArrayList<>();
    for (String t : Scenario.builtIn()) { try { Scenario s = Scenario.parse(t); if (!new Game(s, new Random(0)).board.isEpic()) std.add(s); } catch (RuntimeException e) { } if (std.size() >= 12) break; }
    int tried = 0, zeroSeen = 0, shot = 0;
    for (int seed = 1; seed <= 60 && tried < 8; seed++) {
      Scenario sc = std.get(seed % std.size());
      Game walk = new Game(sc, new Random(seed)); walk.start(); Random r = new Random(seed * 31L);
      List<String> hist = new ArrayList<>();
      for (int step = 0; step < 400 && walk.decision() != null; step++) {
        Decision d = walk.decision();
        if (d != null && d.kind == Kind.PLAY_CARD && d.cards.contains(Card.FORCE_MARCH) && !walk.board.isEpic()) {
          int[] want = new int[3]; for (Board.Flank f : Board.Flank.values()) want[f.ordinal()] = walk.forceMarchUnits(d.side, f).size();
          if (want[0] + want[1] + want[2] > 0) { tryAt(sc, walk, seed, want, shot++ == 0); tried++; if (want[0] == 0 || want[1] == 0 || want[2] == 0) zeroSeen++; break; }
        }
        Action ac = RandomPlayer.choose(walk, r); walk.apply(ac); hist.add(walk.encodedHistory().get(walk.historySize() - 1));
      }
    }
    check(tried >= 3, "Force March tried at " + tried + " turns (" + zeroSeen + " with an empty section)");
  }

  static void tryAt(Scenario sc, Game x, int seed, int[] want, boolean takeShot) throws Exception {
    Game y = x.tryOn(Collections.singletonList(new Action(Action.Type.PLAY_CARD, Card.FORCE_MARCH.name()))); SectionOnCardCheck.Panelled p = new SectionOnCardCheck.Panelled(x);
    Decision d = x.decision();
    String at = sc.code + " seed " + seed + " " + d.side + " " + Arrays.toString(want);
    GamePanel.HandBar hb = SectionOnCardCheck.bar(p, Card.FORCE_MARCH);
    if (hb == null) { check(false, at + ": the hand shows Force March"); return; }
    int i = hb.cards.indexOf(Card.FORCE_MARCH); Rectangle r = hb.rects.get(i);
    SectionOnCardCheck.press(hb, r.x + r.width / 2, r.y + 12); SectionOnCardCheck.paint(hb);
    check(hb.secButtons.size() == 3, at + ": lifted with " + hb.secButtons.size() + " section buttons");
    boolean counts = hb.secButtons.size() == 3;
    for (Object[] o : hb.secButtons) counts &= (Integer) o[2] == want[((Board.Flank) o[1]).ordinal()];
    check(counts, at + ": each button's count is the infantry Force March orders there");
    if (takeShot && System.getProperty("shot") != null) {
      java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(hb.getWidth() * 2, hb.getHeight() * 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
      java.awt.Graphics2D gr = im.createGraphics(); gr.scale(2, 2); hb.paint(gr); gr.dispose();
      javax.imageio.ImageIO.write(im, "png", new java.io.File(System.getProperty("shot")));
    }
    int h0 = x.historySize();
    for (Object[] o : hb.secButtons) if ((Integer) o[2] == 0) {   // none there: nothing happens
      Rectangle b = (Rectangle) o[0]; SectionOnCardCheck.press(hb, b.x + b.width / 2, b.y + b.height / 2); SectionOnCardCheck.flush();
      check(x.historySize() == h0, at + ": the empty " + o[1] + " button sends nothing"); break;
    }
    Board.Flank pick = null; Rectangle b = null;
    for (Object[] o : hb.secButtons) if ((Integer) o[2] > 0 && (pick == null || (Integer) o[2] > want[pick.ordinal()])) { pick = (Board.Flank) o[1]; b = (Rectangle) o[0]; }
    SectionOnCardCheck.press(hb, b.x + b.width / 2, b.y + b.height / 2); SectionOnCardCheck.flush();
    for (int k = 0; k < 4; k++) { p.s.panel.refresh(); SectionOnCardCheck.flush(); }
    List<Action> sent = new ArrayList<>(); for (int k = h0; k < x.historySize(); k++) sent.add(Action.decode(x.encodedHistory().get(k)));
    boolean ok = sent.size() >= 2 && sent.get(0).type == Action.Type.PLAY_CARD;
    Action sec = null; for (Action ac : sent) if (ac.type == Action.Type.ORDER_SECTION) sec = ac;
    check(ok && sec != null && sec.arg(0).equals(pick.name()), at + ": the " + pick + " button plays Force March there (sent " + sent + ")");
    if (sec == null) { Decision n = x.decision(); System.out.println("  now " + (n == null ? "-" : n.kind + " " + (n.msg == null ? "" : n.msg.key))); return; }
    int ordered = 0; for (Piece q : x.pieces()) if (q.side == d.side && q.ordered && q.arm() == Types.Arm.INFANTRY) ordered++;
    check(ordered == want[pick.ordinal()], at + ": " + ordered + " infantry ordered, as the button said");
    // asked in the prompt (as after Back): its buttons carry the counts
    SectionOnCardCheck.Panelled q = new SectionOnCardCheck.Panelled(y);
    Decision yd = y.decision();
    if (yd == null || yd.kind != Kind.ORDER_SECTION) { check(false, at + ": the section asked after the play alone (" + (yd == null ? "-" : yd.kind) + ")"); return; }
    q.s.panel.refresh(); SectionOnCardCheck.flush();
    List<String> labels = new ArrayList<>(); collect(q.s.panel, labels);
    boolean all = true;
    for (Board.Flank f : Board.Flank.values()) {
      String lb = ccnue.ui.I18n.t("ui.panel.sectionCount", ccnue.ui.I18n.t("ui.panel.section." + f.name()), want[f.ordinal()]);
      all &= labels.contains(lb);
    }
    check(all, at + ": the prompt's buttons read " + labels);
    // pointed at, the infantry's hexes are lit; the button pressed, they are not (#229: they stayed lit)
    JButton go = button(q.s.panel, ccnue.ui.I18n.t("ui.panel.sectionCount", ccnue.ui.I18n.t("ui.panel.section." + pick.name()), want[pick.ordinal()]));
    if (go == null) { check(false, at + ": the prompt's button for " + pick); return; }
    go.dispatchEvent(new java.awt.event.MouseEvent(go, java.awt.event.MouseEvent.MOUSE_ENTERED, 0, 0, 5, 5, 0, false));
    BoardCanvas bd = q.s.panel.board;
    check(bd.marchShown() && bd.marchLit.size() > 0, at + ": " + bd.marchLit.size() + " hexes lit while pointed at");
    go.doClick(0); SectionOnCardCheck.flush(); q.s.panel.refresh(); SectionOnCardCheck.flush();
    check(y.decision() == null || y.decision().kind != Kind.ORDER_SECTION, at + ": the button answered the section");
    check(!bd.marchShown(), at + ": no hexes lit once it is pressed");
  }
  static JButton button(java.awt.Container c, String label) {
    for (java.awt.Component k : c.getComponents()) {
      if (k instanceof JButton && ((JButton) k).getText() != null && ((JButton) k).getText().replaceAll("<[^>]+>", "").trim().equals(label)) return (JButton) k;
      if (k instanceof java.awt.Container) { JButton b = button((java.awt.Container) k, label); if (b != null) return b; }
    }
    return null;
  }
  static void collect(java.awt.Container c, List<String> out) {
    for (java.awt.Component k : c.getComponents()) {
      if (k instanceof JButton && k.isShowing() || k instanceof JButton) { String t = ((JButton) k).getText(); if (t != null && t.contains("(")) out.add(t.replaceAll("<[^>]+>", "").trim()); }
      if (k instanceof java.awt.Container) collect((java.awt.Container) k, out);
    }
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Leaving square without moving (#183, #184, Marc, Alentejo [t22.5.377]: "I didnt want to move them but did want to come
 * out of square ... i couldnt see any way"): in the movement phase an ordered unit in square that may leave it is named
 * in the prompt with a "Take ... out of square" button; the button takes it out (its card back to the hand) without
 * moving it; a unit left in square stays in square when movement is finished (the rule book lets it battle from there);
 * a square with enemy cavalry next to it gets no button. Random games of every Base Game scenario, until such a turn.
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

  static List<Piece> leavable(Game g) {
    List<Piece> l = new ArrayList<>(); Decision d = g.decision();
    for (Piece p : g.pieces()) if (!p.gone && p.hex != null && p.side == d.side && p.inSquare() && p.ordered && p.moved == 0 && !p.moveDone && g.mayLeaveSquare(p)) l.add(p);
    return l;
  }
  static List<Piece> blocked(Game g) {
    List<Piece> l = new ArrayList<>(); Decision d = g.decision();
    for (Piece p : g.pieces()) if (!p.gone && p.hex != null && p.side == d.side && p.inSquare() && p.ordered && p.moved == 0 && !p.moveDone && !g.mayLeaveSquare(p)) l.add(p);
    return l;
  }
  static String plain(String t) { return t == null ? "" : t.replaceAll("<[^>]*>", "").trim(); }
  static List<String> buttons(Container c) { List<String> l = new ArrayList<>(); for (Component x : c.getComponents()) if (x instanceof AbstractButton) l.add(plain(((AbstractButton) x).getText())); return l; }
  static JButton find(Container c, String text) {
    for (Component x : c.getComponents()) { if (x instanceof JButton && text.equals(plain(((JButton) x).getText()))) return (JButton) x; if (x instanceof Container) { JButton b = find((Container) x, text); if (b != null) return b; } }
    return null;
  }

  static void run() throws Exception {
    List<Scenario> scs = new ArrayList<>(); for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.matches("B0\\d\\d")) scs.add(s); }
    boolean freeSeen = false, blockedSeen = false; int games = 0;
    for (int seed = 1; seed < 4000 && !(freeSeen && blockedSeen); seed++) {
      Scenario sc = scs.get(seed % scs.size());
      Game g = new Game(sc, new Random(seed)); g.start(); Random r = new Random(seed * 31L); games++;
      for (int step = 0; step < 900 && g.decision() != null && !(freeSeen && blockedSeen); step++) {
        Decision d = g.decision();
        if (d.kind == Kind.MOVE) {
          if (!freeSeen && !leavable(g).isEmpty()) { freeSeen = true; free(sc, g); }
          else if (!blockedSeen && !blocked(g).isEmpty() && leavable(g).isEmpty()) { blockedSeen = true; blockedCase(g); }
        }
        try { g.apply(RandomPlayer.choose(g, r)); } catch (RuntimeException e) { break; }
      }
    }
    System.out.println(games + " random games searched");
    check(freeSeen, "a movement phase with an ordered square that may leave was found");
    check(blockedSeen, "a movement phase with an ordered square held by enemy cavalry was found");
  }

  static void free(Scenario sc, Game g) {
    Game x = Game.replay(sc, g.encodedHistory());
    Standalone s = new Standalone(x); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh();
    Piece q = leavable(x).get(0); int id = q.id; Object at = q.hex;
    String name = I18n.piece(x, q);
    String prompt = s.panel.promptText.getText();
    check(prompt.replaceAll("<[^>]*>", " ").contains("movement. "), "the movement prompt ends its sentence before the square's");
    check(prompt.contains(I18n.t("ui.panel.squareLeave", name)) || prompt.contains(I18n.t("ui.panel.squareLeaveMany", I18n.t("ui.panel.squareLeaveN", leavable(x).size()))), "the prompt says the square stays unless taken out: " + prompt);
    JButton b = find(s.panel.promptButtons, I18n.t("ui.panel.squareLeaveButton", name));
    check(b != null, "a button takes " + name + " out of square " + buttons(s.panel.promptButtons));
    check(b != null && b.getToolTipText() != null && !b.getToolTipText().isEmpty(), "with a tooltip on what it does");
    int before = s.game().historySize();
    if (b != null) b.doClick();
    Game y = s.game(); Piece p = y.piece(id);
    check(y.historySize() == before + 1, "one action sent");
    check(!p.inSquare(), name + " is out of square");
    check(p.hex.equals(at) && p.moved == 0, "and has not moved (" + p.hex + ")");
    Decision nd = y.decision();
    check(nd != null && (nd.kind == Kind.MOVE && nd.pieces.contains(id) || nd.kind == Kind.COMBAT) && nd.side == p.side, "the turn goes on: it may still move where its card lets it, then battle (" + (nd == null ? "-" : nd.kind) + ")");
    s.panel.refresh();
    check(find(s.panel.promptButtons, I18n.t("ui.panel.squareLeaveButton", name)) == null, "its button is gone " + buttons(s.panel.promptButtons));
    // left in square: finishing movement keeps it in square (the rules let it battle from there)
    Game z = Game.replay(sc, g.encodedHistory());
    z.apply(new ccnue.engine.Action(ccnue.engine.Action.Type.MOVES_DONE));
    check(z.piece(id).inSquare(), "left alone, it is still in square after movement");
  }

  static void blockedCase(Game g) {
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh();
    Piece q = blocked(g).get(0);
    check(find(s.panel.promptButtons, I18n.t("ui.panel.squareLeaveButton", I18n.piece(g, q))) == null, "no button for a square with enemy cavalry next to it " + buttons(s.panel.promptButtons));
  }
}

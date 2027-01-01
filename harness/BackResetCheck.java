// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import java.util.*;
import javax.swing.JButton;
import javax.swing.SwingUtilities;

/**
 * Back and Reset (Mark, 1 Dec 2026: "need a back up button to re-enter previous phase (if allowed) or reset (restore to
 * max extent allowed)" - "(both)" - "the ability to modify an order or a move should still be possible when you have
 * just entered the next phase (ie Order to Movement and back, and Movement to Combat an back)"). Rolica, played at
 * random by the engine's RandomPlayer to each phase; the buttons pressed as a player would.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/BackResetCheck.java
 *   xvfb-run java -cp "build/mod:$V/*" ccnue.ui.BackResetCheck
 */
public final class BackResetCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static JButton find(java.awt.Container c, String text) {
    for (java.awt.Component k : c.getComponents()) {
      if (k instanceof JButton && text.equals(((JButton) k).getText())) return (JButton) k;
      if (k instanceof java.awt.Container) { JButton b = find((java.awt.Container) k, text); if (b != null) return b; }
    }
    return null;
  }
  static boolean on(JButton b) { return b != null && !ccue.ui.FrontDoor.suppressed(b); }
  static String tip(JButton b) { return b == null ? "-" : String.valueOf(b.getToolTipText()).replaceAll("<[^>]*>", ""); }

  static void run() throws Exception {
    Random r = new Random(7);
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(7)); g.start();   // (seeded: the same game every run)
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh();
    String BACK = I18n.t("ui.panel.backPhase"), RESET = I18n.t("ui.panel.resetPhase");
    // to the first movement phase, with orders given
    for (int i = 0; i < 400 && !(s.game().phase() == Game.Phase.MOVE && s.game().decision() != null && s.game().decision().kind == Kind.MOVE); i++) RandomPlayer.step(s.game(), r);
    s.panel.refresh();
    Game x = s.game(); int n = x.historySize();
    check(x.phase() == Game.Phase.MOVE, "a movement phase reached (" + x.phase() + ", step " + n + ")");
    JButton back = find(s.panel, BACK), reset = find(s.panel, RESET);
    check(back != null && reset != null, "Back and Reset are on the bar");
    // Mark, 3 Dec 2026 (MD15 d9c25e [t19.1.471]): "Back should go back one action. Reset goes back to the last checkpoint
    // or start of current / previous (if just transitioned) phase"
    check(on(reset) && tip(reset).contains("previous"), "Reset, with nothing done yet in this phase, offers the previous phase: " + tip(reset));
    check(on(back) && tip(back).contains("last step"), "Back takes back the last step: " + tip(back));
    // Back: into the ordering phase as it was left
    back.doClick(); x = s.game();
    check(x.phase() == Game.Phase.ORDER && x.historySize() == n - 1, "Back: the ordering phase again, its orders kept (" + x.phase() + ", step " + x.historySize() + " of " + n + ")");
    // forward again, move one unit, then Reset
    // (a movement phase with at least three units to move: moving the last unit ends the phase by itself, so two moves in
    // a phase of two units left nothing to take back in movement; overnight review, 1 Jan 2027)
    for (int i = 0; i < 3000 && !(x.phase() == Game.Phase.MOVE && x.decision() != null && x.decision().kind == Kind.MOVE && x.decision().pieces.size() >= 3); i++) { RandomPlayer.step(x, r); x = s.game(); }
    int start = x.historySize();
    for (int i = 0; i < 50 && x.historySize() < start + 2 && x.phase() == Game.Phase.MOVE; i++) {
      Decision d = x.decision(); if (d == null || d.kind != Kind.MOVE) break;
      Action mv = null; for (int t = 0; t < 30; t++) { Action c = RandomPlayer.choose(x, r); if (c.type == Action.Type.MOVE) { mv = c; break; } }
      if (mv == null) break; x.apply(mv);
    }
    s.panel.refresh();
    check(x.phase() == Game.Phase.MOVE && x.historySize() > start, "units moved (" + (x.historySize() - start) + " steps)");
    int moved = x.historySize();
    back = find(s.panel, BACK); back.doClick(); x = s.game();
    check(x.phase() == Game.Phase.MOVE && x.historySize() == moved - 1, "Back: one move taken back (" + x.historySize() + " of " + moved + ")");
    s.panel.refresh();
    reset = find(s.panel, RESET);
    check(on(reset), "Reset offered: " + tip(reset));
    reset.doClick(); x = s.game();
    check(x.phase() == Game.Phase.MOVE && x.historySize() == start, "Reset: the movement phase from its start (" + x.historySize() + " vs " + start + ")");
    s.panel.refresh(); reset = find(s.panel, RESET); int ms = x.historySize();
    reset.doClick(); x = s.game();
    check(x.phase() == Game.Phase.ORDER && x.historySize() < ms && x.historySize() == GamePanel.phaseStart(x), "Reset again, just after entering movement: the ordering phase from its start (" + x.phase() + ", step " + x.historySize() + ")");
    for (int i = 0; i < 200 && x.phase() != Game.Phase.MOVE; i++) { RandomPlayer.step(x, r); x = s.game(); }
    // into combat, then Back to movement before any roll
    for (int i = 0; i < 300 && x.phase() != Game.Phase.COMBAT; i++) { Decision d = x.decision(); if (d != null && d.kind == Kind.MOVE) { x.apply(new Action(Action.Type.MOVES_DONE)); } else RandomPlayer.step(x, r); x = s.game(); }
    s.panel.refresh();
    if (x.phase() == Game.Phase.COMBAT && x.decision() != null && x.decision().kind == Kind.COMBAT) {
      int m = x.historySize();
      back = find(s.panel, BACK);
      check(on(back), "in combat before a roll: Back to movement offered");
      back.doClick(); x = s.game();
      check(x.phase() == Game.Phase.MOVE && x.historySize() == m - 1, "Back: movement again (" + x.phase() + ")");
      x.apply(new Action(Action.Type.MOVES_DONE)); x = s.game();
      // after a roll: no going back past it (played on until a combat step follows a roll in its phase)
      boolean seen = false;
      for (int i = 0; i < 3000 && !seen; i++) {
        Decision d = x.decision(); if (d == null || x.phase() == Game.Phase.OVER) break;
        if (x.phase() == Game.Phase.COMBAT && d.kind == Kind.COMBAT && x.historySize() > 0 && x.stepRevealed(x.historySize() - 1) && x.stepPhase(x.historySize() - 1) == Game.Phase.COMBAT) {
          s.panel.refresh(); back = find(s.panel, BACK); reset = find(s.panel, RESET);
          check(back != null && !on(back) && !tip(back).isEmpty(), "after a roll, Back greyed with a reason: " + tip(back));
          check(reset != null && !on(reset), "and Reset too: " + tip(reset));
          seen = true;
        } else { RandomPlayer.step(x, r); x = s.game(); }
      }
      check(seen, "a combat step right after a roll was reached");
    } else check(false, "a combat phase reached (" + x.phase() + ")");
  }
}

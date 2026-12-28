// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Decision.Kind;
import java.util.*;
import javax.swing.*;

/**
 * While the player's last step is still being answered elsewhere (Controller.stepWaiting; Mark, 28 Dec 2026: End turn could
 * be pressed twice), at every decision of a recorded game: no button is left, the prompt says what is waited for, no click
 * or key makes a step, and the buttons are back when the wait is over.
 *   java -Djava.awt.headless=true -Dccnue.art=<art> -cp "build/mod:$V/*" ccnue.ui.StepWaitingCheck
 */
public final class StepWaitingCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static String wait; static int acts;
  static int buttons(GamePanel p) { int n = 0; for (java.awt.Component c : p.promptButtons.getComponents()) if (c instanceof JButton) n++; for (java.awt.Component c : p.bubble.getComponents()) if (c instanceof JButton) n++; return n; }

  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks); System.exit(fails == 0 ? 0 : 1);
  }
  static void run() throws Exception {
    List<String> hist = new ArrayList<>();
    for (String l : java.nio.file.Files.readAllLines(java.nio.file.Paths.get("harness/fixtures/B002-Rolica2-26111201.hist"))) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B002")) sc = Scenario.parse(t);
    Map<Kind, Integer> seen = new TreeMap<>(); int had = 0;
    for (boolean classic : new boolean[] { false, true }) {
      GamePanel.classicLook = classic; Game g = Game.replay(sc, hist.subList(0, 1));
      Standalone s = new Standalone(g);
      Controller c = (Controller) java.lang.reflect.Proxy.newProxyInstance(Controller.class.getClassLoader(), new Class<?>[] { Controller.class }, (p, m, x) -> {
        if (m.getName().equals("stepWaiting")) return wait; if (m.getName().equals("act")) { acts++; return null; }
        m.setAccessible(true); try { return m.invoke(s, x); } catch (java.lang.reflect.InvocationTargetException e) { throw e.getCause(); } });
      s.panel = new GamePanel(c); s.panel.tourStep = -1; s.panel.tourShown = true; s.panel.setSize(1440, 875); Standalone.layout(s.panel);
      for (int i = 1; i < hist.size(); i++) {
        Decision d = g.decision(); if (d == null || d.kind == Kind.GAME_OVER) break;
        String at = (classic ? "classic " : "") + "step " + i + " " + d.kind; wait = null; s.panel.refresh(); int before = buttons(s.panel); if (before > 0) had++;
        wait = "Waiting for the server…"; s.panel.refresh();
        check(buttons(s.panel) == 0, at + ": " + buttons(s.panel) + " buttons left"); check(String.valueOf(s.panel.promptText.getText()).contains("Waiting for the server"), at + ": prompt " + s.panel.promptText.getText());
        s.panel.flashText = "x"; s.panel.refreshPrompt(); check(buttons(s.panel) == 0, at + ": buttons with a message"); s.panel.flashText = null;
        acts = 0; s.panel.act(new Action(Action.Type.RESPOND, "END_TURN")); s.panel.board.act(new Action(Action.Type.MOVES_DONE)); s.panel.finishKey(); s.panel.drawEndTurn = g.turn(); s.panel.endChain = true; s.panel.passEndWindow(); check(acts == 0, at + ": " + acts + " steps made"); s.panel.drawEndTurn = -1; s.panel.endChain = false;
        s.panel.act(new Action(Action.Type.SETTING, "TOP", "FS_ASK")); check(acts == 1, at + ": a standing choice still goes");
        wait = null; s.panel.waitTick(); check(buttons(s.panel) == before, at + ": buttons back " + buttons(s.panel) + " of " + before);
        seen.merge(d.kind, 1, Integer::sum); g.applyRecorded(Action.decode(hist.get(i)));
      }
    }
    System.out.println("decisions " + seen + ", with buttons " + had); check(had > 50, "too few decisions with buttons");
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccue.engine.Side;
import ccnue.engine.Action;
import VASSAL.build.GameModule;
import java.awt.Window;
import java.io.*;
import java.util.*;
import javax.swing.*;

/**
 * 5.2 hand window, Draw &amp; End Turn (Mark, 20 Nov 2026): the turn ends and the cards are drawn, the end-of-turn
 * Tactician card window passed. Rolica, GMT 75 deck, both sides here: the bot plays until that window is offered, one
 * undo goes back to Finish combat, and the button's action must end the turn with no window left.
 *   xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.ui.DrawEndCheck <vmod> <out>
 */
public final class DrawEndCheck {
  static int ribbonTries, ribbonOk;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1];
    new File(out).mkdirs(); PrintStream log = new PrintStream(new FileOutputStream(out + "/drawend.log"), true, "UTF-8");
    ccnue.vassal.OnlineCheckBridge.dialogs(log);
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule();
    Thread.sleep(2000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && !((JDialog) x).isModal()) x.dispose(); });
    Object m = ccnue.vassal.OnlineCheckBridge.setOutSolo(gm);
    GamePanel panel = (GamePanel) ManualStage2Check.get(m, "panel");
    @SuppressWarnings("unchecked") Set<String> po = (Set<String>) ManualStage2Check.get(m, "pendingOptions");
    po.add("DECK:GMT75"); po.add("CONFIRM_ROLLS");
    SwingUtilities.invokeAndWait(() -> { try { m.getClass().getMethod("startGame").invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
    for (int i = 0; i < 40 && ManualStage2Check.game(m).historySize() == 0; i++) Thread.sleep(500);
    Thread.sleep(1000);
    log.println("tourStep at start " + panel.tourStep + " mode " + panel.tourMode + " shown " + panel.tourShown);
    log.println("CHECK GMT deck: " + ManualStage2Check.game(m).gmtDeck());
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(a.length > 2 ? Long.parseLong(a[2]) : 7);
    int found = 0, ok = 0; ribbonTries = 0; ribbonOk = 0;
    for (int step = 0; step < 4000 && found < 8; step++) {
      Game g = ManualStage2Check.game(m);
      if (g.winner() != null) break;
      boolean[] win = new boolean[1]; SwingUtilities.invokeAndWait(() -> win[0] = panel.endWindow(g));
      if (win[0]) {
        found++; log.println("  tourStep " + panel.tourStep + " mode " + panel.tourMode);
        SwingUtilities.invokeAndWait(() -> { try { m.getClass().getMethod("requestUndo").invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
        Thread.sleep(800);
        Game g2 = ManualStage2Check.game(m); Decision d2 = g2.decision();
        int turn = g2.turn(); Side act = g2.active();
        log.println("window " + found + ": after undo " + (d2 == null ? null : d2.kind) + ", turn " + turn + " " + act);
        if (d2 == null || d2.kind != Decision.Kind.COMBAT) { found--; log.println("  (the undo did not go back to Finish combat: skipped)"); SwingUtilities.invokeAndWait(() -> { try { m.getClass().getMethod("requestRedo").invoke(m); } catch (Exception e) { e.printStackTrace(log); } }); Thread.sleep(800); Game gr = ManualStage2Check.game(m); if (gr.decision() != null && gr.decision().options.contains("PASS")) SwingUtilities.invokeAndWait(() -> panel.act(new Action(Action.Type.RESPOND, "PASS"))); Thread.sleep(300); continue; }
        boolean[] done = new boolean[1]; SwingUtilities.invokeAndWait(() -> done[0] = panel.drawAndEndTurn());
        Thread.sleep(1200);
        if (!done[0]) SwingUtilities.invokeAndWait(() -> { for (java.awt.Component x : panel.promptButtons.getComponents()) if (x instanceof JButton) log.println("  button " + ((JButton) x).getText() + " enabled " + x.isEnabled() + " showing " + x.isShowing()); log.println("  panel showing " + panel.isShowing()); });
        Game g3 = ManualStage2Check.game(m); boolean[] still = new boolean[1]; SwingUtilities.invokeAndWait(() -> still[0] = panel.endWindow(g3));
        boolean pass = done[0] && !still[0] && (g3.turn() != turn || g3.active() != act);
        if (pass) ok++;
        log.println("CHECK Draw & End Turn ends the turn, window passed: " + pass + " (pressed " + done[0] + ", window left " + still[0] + ", turn " + g3.turn() + " " + g3.active() + ", now " + (g3.decision() == null ? null : g3.decision().kind + " " + g3.decision().side + " " + (g3.decision().msg == null ? "" : g3.decision().msg.key) + " " + g3.decision().options) + ")");
        continue;
      }
      int[] lit = new int[1]; SwingUtilities.invokeAndWait(() -> lit[0] = panel.ribbonLit());
      if (lit[0] > 0 && ribbonTries < 40) {   // the step-by-step roll: the ribbon's lit count does the step
        int h = g.historySize(); ribbonTries++;
        SwingUtilities.invokeAndWait(() -> panel.ribbonPress(lit[0], false)); Thread.sleep(150);
        if (ManualStage2Check.game(m).historySize() > h) ribbonOk++; else log.println("  ribbon " + lit[0] + " did nothing at " + g.decision().msg.key);
        continue;
      }
      Action x = bot.choose(g, r);
      if (x == null) { Thread.sleep(200); continue; }
      SwingUtilities.invokeAndWait(() -> panel.act(x));
      Thread.sleep(30);
    }
    log.println("CHECK windows found " + found + ", passed " + ok);
    log.println("CHECK ribbon lit count did the step: " + ribbonOk + " of " + ribbonTries);
    Runtime.getRuntime().halt(0);
  }
}

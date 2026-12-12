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
 * 5.2 hand window End Turn buttons with nothing pending (Mark, 20 Nov 2026): in movement or combat, when no ordered unit
 * could battle and none that cannot has a move left unmade, Draw &amp; End Turn ends the whole turn within the rules; with
 * something pending it does not end the turn. Rolica, GMT 75 deck, both sides here, played by the bot.
 *   xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.ui.EndTurnCheck <vmod> <out> [seed]
 */
public final class EndTurnCheck {
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1];
    new File(out).mkdirs(); PrintStream log = new PrintStream(new FileOutputStream(out + "/endturn.log"), true, "UTF-8");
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
    int free = 0, freeOk = 0, busy = 0, busyOk = 0;
    for (int step = 0; step < 6000 && free < 12; step++) {
      Game g = ManualStage2Check.game(m);
      if (g.winner() != null) break;
      Decision d = g.decision();
      if (d != null && (d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT)) {
        boolean[] np = new boolean[1]; SwingUtilities.invokeAndWait(() -> np[0] = panel.nothingPending(g));
        int turn = g.turn(); Side act = g.active(); long h = g.historySize();
        if (np[0]) {
          free++;
          boolean[] done = new boolean[1]; SwingUtilities.invokeAndWait(() -> done[0] = panel.drawAndEndTurn());
          for (int i = 0; i < 30; i++) { Thread.sleep(200); Game gx = ManualStage2Check.game(m); if (gx.turn() != turn || gx.active() != act) break; }
          Game g3 = ManualStage2Check.game(m);
          boolean pass = done[0] && (g3.turn() != turn || g3.active() != act);
          if (pass) freeOk++;
          log.println("CHECK nothing pending at " + d.kind + ": turn ended " + pass + " (now " + (g3.decision() == null ? null : g3.decision().kind + " " + g3.decision().side) + ")");
          continue;
        } else if (busy < 12 && r.nextInt(4) == 0) {
          busy++;
          boolean[] done = new boolean[1]; SwingUtilities.invokeAndWait(() -> done[0] = panel.endTurnNow());
          Thread.sleep(300);
          Game g3 = ManualStage2Check.game(m);
          boolean pass = !done[0] && g3.turn() == turn && g3.active() == act && g3.historySize() == h;
          if (pass) busyOk++;
          log.println("CHECK pending at " + d.kind + ": End Turn refused " + pass);
        }
      }
      Action x = bot.choose(g, r);
      if (x == null) { Thread.sleep(200); continue; }
      SwingUtilities.invokeAndWait(() -> panel.act(x));
      Thread.sleep(30);
    }
    log.println("CHECK nothing pending: turn ended " + freeOk + " of " + free + "; pending: refused " + busyOk + " of " + busy);
    Runtime.getRuntime().halt(0);
  }
}

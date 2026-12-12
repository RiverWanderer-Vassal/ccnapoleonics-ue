// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import ccnue.engine.*;
import ccnue.engine.Action;
import java.io.*;
import java.util.*;
import javax.swing.*;

/**
 * Retreats with only one way go by themselves (Mark, 16 Nov 2026), in the real VASSAL Player: Rolica set out with this
 * player as the French, played by the bot through the module (both sides). Whenever the decision is a retreat (a unit's
 * or a Leader's) with one hex and nothing else to choose, the bot stops: for the French (played here) it must be
 * answered by itself within a few seconds, to that hex; for the British (not played here) it must wait. Several games,
 * until enough of each are seen.
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -Dccnue.testReports=off -cp "build/mod:$V/*:out" ccnue.vassal.AutoRetreatCheck <vmod> <out>
 */
public final class AutoRetreatCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String out = a[1]; new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/autoretreat.log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = "host"; TestReportCheck.log = log; TestReportCheck.closer();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule();
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, "Mark"); gm.getPlayerWindow().setBounds(0, 0, 1440, 875); });
    Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { for (java.awt.Window x : java.awt.Window.getWindows()) if (x instanceof JDialog && x.isVisible()) x.dispose(); });
    CCNUEModule m = CCNUEModule.getInstance();
    int autoOk = 0, autoBad = 0, waited = 0, waitedBad = 0, games = 0;
    HeuristicBot bot = new HeuristicBot();
    for (int game = 0; game < 6 && (autoOk < 3 || waited < 2); game++) {
      OnlineCheck.setOut(gm, m); Thread.sleep(1500);
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Field ts = ccnue.ui.GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true); ts.setInt(m.panel, -1); } catch (Exception e) { } m.startGame(); });
      Thread.sleep(2000); games++;
      Random r = new Random(11 + game);
      for (int i = 0; i < 4000 && m.game.phase() != Game.Phase.OVER; i++) {
        Game g = m.game; Decision d = g.decision();
        boolean only = d != null && (d.kind == Decision.Kind.RETREAT || d.kind == Decision.Kind.LEADER_RETREAT) && d.hexes.size() == 1 && d.options.isEmpty();
        if (only) {
          int h = g.historySize(); String hex = d.hexes.get(0).toString(); ccue.engine.Side side = d.side; Decision.Kind kind = d.kind;
          long t0 = System.currentTimeMillis();
          while (m.game.historySize() == h && System.currentTimeMillis() - t0 < 8000) Thread.sleep(100);
          boolean moved = m.game.historySize() > h;
          if (side == ccue.engine.Side.BOTTOM) {   // the French, played here
            String last = moved ? m.game.encodedHistory().get(h) : "-";
            boolean ok = moved && last.contains(hex) && last.startsWith(kind == Decision.Kind.LEADER_RETREAT ? "LEADER_RETREAT" : "RETREAT");
            log.println("CHECK French " + kind + " to " + hex + ": answered by itself " + moved + " after " + (System.currentTimeMillis() - t0) + " ms, " + last + (ok ? "" : "  <-- WRONG"));
            if (ok) autoOk++; else autoBad++;
          } else {
            log.println("CHECK British " + kind + " to " + hex + " (not played here): waited " + !moved + (moved ? "  <-- WRONG" : ""));
            if (moved) waitedBad++; else waited++;
          }
          if (m.game.historySize() > h) continue;
        }
        Game g2 = m.game;
        SwingUtilities.invokeAndWait(() -> { try { m.actLocal(bot.choose(g2, r)); } catch (RuntimeException e) { try { m.actLocal(RandomPlayer.choose(g2, r)); } catch (RuntimeException e2) { } } });
      }
      log.println("GAME " + games + " over " + (m.game.phase() == Game.Phase.OVER) + " after " + m.game.historySize() + " actions");
    }
    log.println("RESULT games " + games + ", French answered by itself " + autoOk + " (wrong " + autoBad + "), British waited " + waited + " (wrong " + waitedBad + ")");
    log.println(autoBad == 0 && waitedBad == 0 && autoOk > 0 ? "ALL OK" : "FAILED");
    Runtime.getRuntime().halt(0);
  }
}

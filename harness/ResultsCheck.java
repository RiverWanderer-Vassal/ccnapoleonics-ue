// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import ccnue.engine.*;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Game results (Mark, 15 Nov 2026) against a local results service (results-service's wrangler dev, ADMIN_TOKEN admin-token):
 * a player key and a commandsandcolors.net link (confirmed as a moderator would), a game played to its end by the bot
 * through the module, its result and log recorded, and the scenario statistics.
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -Dccue.resultsService=http://127.0.0.1:8797 -Dccnue.testReports=off \
 *     -cp "build/mod:$V/*:out" ccnue.vassal.ResultsCheck <vmod> <out>
 */
public final class ResultsCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String out = a[1]; new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/results.log"), true, "UTF-8");
    GameResults.prefs().clear(); GameResults.prefs().put("agreed", "yes"); GameResults.prefs().put("ccnet", "Mark B");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule();
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, "Mark"); gm.getPlayerWindow().setBounds(0, 0, 1440, 875); });
    Thread.sleep(3000);
    // the link, as the dialog makes it, and a moderator's confirmation
    GameResults.ensurePlayer();
    String r = GameResults.call("POST", GameResults.base() + "/links/code", "{\"site\":\"ccnet\",\"username\":\"Mark B\"}".getBytes("UTF-8"), "application/json");
    log.println("CHECK link: " + r);
    String id = GameResults.str(r.replaceAll("\"linkId\":(\\d+)", "\"linkId\":\"$1\""), "linkId");
    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(GameResults.base() + "/admin/links/" + id + "/confirm").openConnection();
    c.setRequestMethod("POST"); c.setDoOutput(true); c.setRequestProperty("authorization", "Bearer admin-token"); c.setRequestProperty("content-type", "application/json");
    try (OutputStream o = c.getOutputStream()) { o.write("{\"by\":\"test\"}".getBytes("UTF-8")); }
    log.println("CHECK confirmed: " + c.getResponseCode() + " me " + GameResults.call("GET", GameResults.base() + "/me", null, null));
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible()) x.dispose(); });
    CCNUEModule m = CCNUEModule.getInstance();
    OnlineCheck.setOut(gm, m); Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Field ts = ccnue.ui.GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true); ts.setInt(m.panel, -1); } catch (Exception e) { } m.startGame(); });
    Thread.sleep(2500);
    HeuristicBot bot = new HeuristicBot(); Random rnd = new Random(5);
    for (int i = 0; i < 6000 && m.game.phase() != Game.Phase.OVER; i++) {
      Game g = m.game;
      SwingUtilities.invokeAndWait(() -> { try { m.actLocal(bot.choose(g, rnd)); } catch (RuntimeException e) { try { m.actLocal(RandomPlayer.choose(g, rnd)); } catch (RuntimeException e2) { } } });
    }
    log.println("CHECK over: " + (m.game.phase() == Game.Phase.OVER) + " after " + m.game.historySize() + " actions, winner " + m.game.winner());
    Thread.sleep(8000);
    log.println("CHECK queue left: " + Arrays.toString(GameResults.queueDir().list()));
    log.println("CHECK games: " + GameResults.call("GET", GameResults.base() + "/games?module=CCNue", null, null));
    String gid = GameResults.gameId(m.game);
    String sum = GameResults.call("GET", GameResults.base() + "/games/" + gid + "/summary", null, null);
    log.println("CHECK summary: " + sum.length() + " chars, format " + GameResults.str(sum, "format") + ", time " + sum.replaceAll("(?s).*(\"time\":\\{[^}]*\\}).*", "$1"));
    log.println("CHECK stats: " + GameResults.call("GET", GameResults.base() + "/stats/scenarios?module=CCNue&ai=1", null, null));
    Runtime.getRuntime().halt(0);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.awt.*;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The 12 days of Christmas alpha in real Vassal (Mark, 19 Dec 2026), against the service's dev server with the real
 * calendar (build/alpha-days: ALPHA-days.json, its files uploaded by upload.sh) and ALPHA_NOW 26 Dec:
 *   1. a fresh player, not signed in: nothing in the library, the 12 days window opens;
 *   2. signed in (the stand-in Discord): Christmas Eve opens, Roliça only;
 *   3. the 11 tutorial lessons reported: Day 1 opens, Bussaco downloads and shows, grouped under its day;
 *   4. a finished secured Day 1 game reported: Day 2 opens (Corunna, Salamanca); Day 3 waits for its date;
 *   5. a game against Bernabot started: it rolls on the service, labelled "[code] name";
 *   6. the scenario builder is off. Every open scenario sets out.
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -Dccue.diceUrl=http://127.0.0.1:8787 -cp "<classes without scenarios>:$V/*:out" ccnue.vassal.AlphaDaysCheck <vmod> <out>
 */
public final class AlphaDaysCheck {
  static PrintStream log; static int bad;
  static void check(boolean ok, String what) { log.println((ok ? "ok   " : "FAIL ") + what); if (!ok) bad++; }
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1], url = ccue.vassal.DiceService.url;
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/days.log", true), true, "UTF-8");
    log.println("== AlphaDaysCheck (service " + url + ")");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 180000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { JFrame w = gm.getPlayerWindow(); w.setExtendedState(Frame.NORMAL); w.setSize(1440, 875); });
    Thread.sleep(12000);
    ccue.vassal.AlphaDays d = CCNUEModule.alphaDays();
    check(CCNUEModule.alpha() && d != null, "the days alpha: calendar read from the module");
    check(ccnue.ui.ScenarioBrowser.DAYS.size() == 79 && ccnue.ui.ScenarioBrowser.DAYS.get("B007") == 1 && ccnue.ui.ScenarioBrowser.DAYS.get("MM14") == 12, "79 scenarios on their days (Roliça on Christmas Eve)");
    CCNUEModule.reloadScenarios();
    check(codes().isEmpty(), "not signed in: nothing in the library " + codes());
    check(!CCNUEModule.canMakeScenarios(), "the scenario builder is off");

    String secret = ccue.vassal.AccountIdentity.serviceSecret(ccue.vassal.AccountIdentity.get().current());
    String link = post(url + "/players/link", "{\"secret\":\"" + secret + "\"}");
    String state = link.replaceAll("(?s).*state=([0-9a-f]+).*", "$1");
    HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(url + "/discord/callback?code=e&state=" + state)).build(), HttpResponse.BodyHandlers.ofString());
    ccue.vassal.AlphaDays.Status st = d.sync(url, secret);
    CCNUEModule.reloadScenarios();
    check(st.steps.get(0).open && !st.steps.get(1).open && codes().equals(List.of("B001")), "signed in: Christmas Eve opens, Roliça only " + codes());
    for (String l : CCNUEModule.ALPHA_LESSONS) st = d.lessonDone(url, secret, l);
    CCNUEModule.reloadScenarios();
    check(st.steps.get(1).open && codes().equals(List.of("B001", "B007")), "the 11 lessons done: Day 1 opens, Bussaco shows " + codes());
    check(new File(ccue.vassal.AlphaDays.cacheDir("CCNue"), "B007.txt.enc").isFile(), "Bussaco downloaded, kept encrypted");

    // a finished secured Day 1 game (made on the service directly: 12 rolls, labelled as the module labels it)
    String g = post(url + "/games", "{\"module\":\"CCNue\",\"label\":\"[B007] Bussaco\",\"secret\":\"" + secret + "\"}").replaceAll("(?s).*\"gameId\":\"([0-9a-f]+)\".*", "$1");
    for (int n = 1; n <= 12; n++) post(url + "/games/" + g + "/rolls", "{\"n\":" + n + ",\"actionHash\":\"ab" + n + "\"}");
    st = d.gameDone(url, secret, "B007", g, "TOP");
    CCNUEModule.reloadScenarios();
    check(st.steps.get(2).open && codes().containsAll(List.of("B004", "B010")) && codes().size() == 4, "a finished Day 1 game: Day 2 opens " + codes());
    check(!st.steps.get(3).open && "2026-12-27".equals(st.steps.get(3).opens), "Day 3 waits for 27 Dec");

    // the browser, grouped by day
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method b = CCNUEModule.class.getDeclaredMethod("showStart"); b.setAccessible(true); b.invoke(m); } catch (Exception e) { log.println("browser: " + e); } });
    Thread.sleep(3000); shot(out + "/browser.png");

    // a game against Bernabot rolls on the service, labelled with its code
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); Thread.sleep(1500);
    java.lang.reflect.Method start = CCNUEModule.class.getDeclaredMethod("startNew", String.class); start.setAccessible(true);
    for (String sk : new ArrayList<>(CCNUEModule.scenarios().keySet())) {
      final String[] fail = { null };
      SwingUtilities.invokeAndWait(() -> { try { start.invoke(m, sk); } catch (Throwable e) { fail[0] = String.valueOf(e.getCause() != null ? e.getCause() : e); } });
      Thread.sleep(600);
      check(fail[0] == null && m.game != null && m.panel != null, "sets out: " + sk + (fail[0] == null ? "" : " " + fail[0]));
    }
    shot(out + "/game.png");
    log.println("label as sent: " + CCNUEModule.serviceLabel(m.game, m.scenarioName));
    check(CCNUEModule.serviceLabel(m.game, m.scenarioName).startsWith("[" + m.game.scenario.code + "] "), "alpha games are labelled [code] name for the service");
    log.println("CHECK: " + (bad == 0 ? "ALL OK" : bad + " problem(s)"));
    Thread.sleep(500); Runtime.getRuntime().halt(bad == 0 ? 0 : 1);
  }
  static List<String> codes() {
    List<String> c = new ArrayList<>(); for (String t : CCNUEModule.scenarios().values()) c.add(ccnue.engine.Scenario.parse(t).code); Collections.sort(c); return c;
  }
  static void shot(String f) throws Exception {
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(1440, 900, java.awt.image.BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> { Graphics2D g = im.createGraphics(); for (Window w : Window.getWindows()) if (w.isShowing()) { Point p = w.getLocationOnScreen(); g.translate(p.x, p.y); w.paint(g); g.translate(-p.x, -p.y); } g.dispose(); });
    javax.imageio.ImageIO.write(im, "png", new File(f));
  }
  static String post(String u, String body) throws Exception {
    return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(u)).header("content-type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString()).body();
  }
}

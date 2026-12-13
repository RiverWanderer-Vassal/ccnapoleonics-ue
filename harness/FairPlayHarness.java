// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import VASSAL.build.GameModule;
import VASSAL.build.module.PlayerRoster;
import ccnue.vassal.CCNUEModule;
import ccue.vassal.AccountIdentity;
import ccue.vassal.DiceService;
import java.io.*;
import java.lang.reflect.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.*;
import javax.swing.*;
import javax.swing.text.JTextComponent;

/**
 * Fair Play sign-in and bans (core v0.94.0; fairplay-service 0.6.15+, Mark 13 Dec 2026) in the real VASSAL Player,
 * against the service's local dev server with CCNue in REQUIRE_SIGNIN and the stand-in Discord:
 *   node scripts/discord-smoke.mjs --stand-in
 *   npx wrangler dev --var DISCORD_API:http://127.0.0.1:8799 --var DISCORD_BOT_TOKEN:test --var DISCORD_CLIENT_SECRET:test \
 *     --var REQUIRE_SIGNIN:CCNue,CCAue,CCMue,CCSBue --var BAN_SYNC_MINUTES:0
 *   java -Dccue.diceUrl=http://127.0.0.1:8787 -Dccue.diceKey=<dev PUBLIC_KEY> -Duser.home=<fresh home> \
 *     -cp "<Vassal jars>/*:<vmod>:<out>" FairPlayHarness <vmod> <out>
 * Four cases, each a new two-player game: not signed in, the game starts without the service and Sign in with Discord
 * is offered (once); signed in, it starts with Fair Play dice; banned on the Discord server, it starts without them and
 * the chat says so plainly; unbanned, Fair Play dice again. Prints ALL OK in <out>/fairplay.log.
 */
public class FairPlayHarness {
  static PrintStream log; static int fails;
  static void check(boolean ok, String what) { log.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }

  public static void main(String[] a) throws Exception {
    try { run(a); } catch (Throwable t) { if (log != null) { t.printStackTrace(log); log.println("FAILURES (exception)"); } else t.printStackTrace(); Runtime.getRuntime().halt(3); }
  }

  static void run(String[] a) throws Exception {
    String vmod = a[0], out = a[1];
    new File(out).mkdirs();
    outDir = out + "/fairplay.log"; log = new PrintStream(new FileOutputStream(outDir), true, "UTF-8");
    V6Harness.log = log; V6Harness.killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    log.println("MODULE LOADED " + gm.getGameVersion());
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, "fp"); gm.getPrefs().setValue(GameModule.SECRET_NAME, "fp-pw"); GameModule.setUserId("fp-pw"); });
    CCNUEModule m = CCNUEModule.getInstance();
    String url = DiceService.url;
    log.println("SERVICE " + url);
    AccountIdentity ai = AccountIdentity.get();
    check(!ai.signedIn(), "not signed in at first");

    // 1. not signed in: the game starts without the service; Sign in with Discord is offered, once
    String g1 = start(gm, m, "1");
    check(m.game() != null && g1 == null, "not signed in: the game starts, without Fair Play dice");
    String c1 = chat(gm);
    check(c1.contains("sign in with Discord"), "the chat says why: sign in with Discord");
    check(dialogs().contains("Sign in with Discord"), "Sign in with Discord… is offered");
    int offers = count(dialogs(), "Not now (roll here");
    String g1b = start(gm, m, "1b");
    check(g1b == null && count(dialogs(), "Not now (roll here") == offers, "a second game: not offered again this session");

    // 2. signed in (stand-in Discord user 222): the game starts with Fair Play dice
    String link = ccue.vassal.RoomLink.Notes.linkUrl(url, AccountIdentity.serviceSecret(ai.local())), state = link.replaceAll(".*[?&]state=([0-9a-f]+).*", "$1");
    H.send(HttpRequest.newBuilder(URI.create(url + "/discord/callback?code=b&state=" + state)).build(), HttpResponse.BodyHandlers.ofString());
    ai.refresh(url);
    check(ai.signedIn(), "signed in with Discord");
    String g2 = start(gm, m, "2");
    check(g2 != null, "signed in: the game starts with Fair Play dice (" + g2 + ")");

    // 3. banned on the Discord server: no Fair Play dice, said plainly
    standIn("{\"perm\":true}"); standIn("{\"id\":\"222\",\"on\":true}"); sync(url);
    String g3 = start(gm, m, "3");
    check(m.game() != null && g3 == null, "banned: the game starts, without Fair Play dice");
    check(chat(gm).contains("is banned from the Vassal Integration Services server"), "the chat says plainly the account is banned");
    try { DiceService.roll(g2, 1, "ab".repeat(32)); check(false, "a game the banned player started rolls no more"); }
    catch (DiceService.Refused e) { check(e.banned(), "a game the banned player started rolls no more"); }

    // 4. unbanned: Fair Play dice again
    standIn("{\"id\":\"222\",\"on\":false}"); sync(url);
    String g4 = start(gm, m, "4");
    check(g4 != null, "unbanned: the game starts with Fair Play dice again (" + g4 + ")");

    log.println(fails == 0 ? "ALL OK" : "FAILURES " + fails); log.flush(); Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }

  /** A new two-player Rolica game, this screen French (a seat: the service is tried). Its Fair Play game id, or null. */
  static String start(GameModule gm, CCNUEModule m, String tag) throws Exception {
    log.println("-- game " + tag);
    SwingUtilities.invokeAndWait(() -> { gm.getGameState().setModified(false); gm.getGameState().setup(false); });
    V6Harness.idle();
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
    V6Harness.idle();
    SwingUtilities.invokeAndWait(() -> { try {
      PlayerRoster r = gm.getComponentsOf(PlayerRoster.class).get(0);
      r.add(GameModule.getUserId(), "fp", "French");
      Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
      for (Object k : ((Map<?, ?>) sm.invoke(null)).keySet()) if (String.valueOf(k).startsWith("Rolica (French First")) key = String.valueOf(k);
      Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
      s.invoke(m, key, new TreeSet<String>());
    } catch (Exception e) { e.printStackTrace(log); } });
    V6Harness.idle();
    SwingUtilities.invokeLater(() -> m.startGame()); V6Harness.idle();
    for (int w = 0; w < 60 && (m.game() == null || m.game().historySize() == 0); w++) Thread.sleep(250);
    Thread.sleep(2500); V6Harness.idle();
    String id = m.game() == null ? null : m.game().diceGame();
    log.println("GAME " + tag + " started=" + (m.game() != null) + " dice=" + id);
    return id;
  }

  static final HttpClient H = HttpClient.newHttpClient();
  static void standIn(String body) throws Exception {
    H.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:8799/_ban")).POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
  }
  static void sync(String url) throws Exception {
    H.send(HttpRequest.newBuilder(URI.create(url + "/games")).header("content-type", "application/json")
      .POST(HttpRequest.BodyPublishers.ofString("{\"module\":\"WeimarXE\"}")).build(), HttpResponse.BodyHandlers.ofString());
    Thread.sleep(1500);
  }
  static String chat(GameModule gm) throws Exception {
    StringBuilder b = new StringBuilder();
    SwingUtilities.invokeAndWait(() -> collect(gm.getChatter(), b));
    // the chat's words, without its HTML (tags, entities, line breaks)
    return b.toString().replaceAll("<[^>]+>", " ").replace("&amp;", "&").replace("&#8250;", "›").replace("&nbsp;", " ").replaceAll("\\s+", " ");
  }
  static void collect(java.awt.Component c, StringBuilder b) {
    if (c instanceof JTextComponent) b.append(((JTextComponent) c).getText()).append('\n');
    if (c instanceof java.awt.Container) for (java.awt.Component k : ((java.awt.Container) c).getComponents()) collect(k, b);
  }
  static String dialogs() { log.flush(); try { return new String(java.nio.file.Files.readAllBytes(new File(out()).toPath()), "UTF-8"); } catch (IOException e) { return ""; } }
  static String outDir; static String out() { return outDir; }
  static int count(String s, String what) { int n = 0, i = 0; while ((i = s.indexOf(what, i)) >= 0) { n++; i += what.length(); } return n; }
}

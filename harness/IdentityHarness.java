// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccue.vassal.ServerPlay;
import VASSAL.build.GameModule;
import VASSAL.build.module.PlayerRoster;
import ccnue.vassal.CCNUEModule;
import ccue.vassal.AccountIdentity;
import ccue.vassal.DiceService;
import ccue.vassal.RoomLink;
import java.io.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * The Discord sign-in as the player's identity (0.1.354; Mark, 8 Dec 2026), in the real VASSAL Player against the fair
 * play service's local dev server and its stand-in Discord (fairplay-service: scripts/discord-smoke.mjs --stand-in, then
 * wrangler dev as there; migrations applied). Two runs, two VASSAL homes, one Discord account (stand-in code "a"):
 *   java -Dccue.diceUrl=http://127.0.0.1:8787 -Duser.home=<home 1> -cp "<Vassal jars>/*:<vmod>" IdentityHarness first <vmod> <out>
 *   java ... -Duser.home=<home 2> ... IdentityHarness second <vmod> <out>
 * first: a turn-based seat taken before signing in (this computer's own identity); signing in takes the account
 *   identity and moves that seat onto it; Vassal's password is untouched; a real-time seat is taken by the account's
 *   roster id, a seat held under the password stays on it, and a password copying another account's roster id gets
 *   no seat. second: the other computer signed in as the same player has the same identity and holds the seat with no
 *   move; Unlink there signs the first computer's identity out too.
 */
public class IdentityHarness {
  static PrintStream log; static int fails;
  static void check(boolean ok, String what) { log.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }

  public static void main(String[] a) throws Exception {
    try { run(a); } catch (Throwable t) { if (log != null) { t.printStackTrace(log); log.println("FAILURES (exception)"); } else t.printStackTrace(); Runtime.getRuntime().halt(3); }
  }
  static void run(String[] a) throws Exception {
    String mode = a[0], vmod = a[1], out = a[2];
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/identity_" + mode + ".log"), true, "UTF-8");
    V6Harness.log = log; V6Harness.killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    log.println("MODULE LOADED " + gm.getGameVersion());
    final String pw = mode + "-pw";
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, mode); gm.getPrefs().setValue(GameModule.SECRET_NAME, pw); GameModule.setUserId(pw); });
    CCNUEModule m = CCNUEModule.getInstance();
    Class<?> sp = Class.forName("ccnue.vassal.ServerPlay");
    String url = DiceService.url;
    ccue.engine.Fair.SERVICE_MODULE = "CCNue";   // as ccnue.engine.Game sets it once a game is made
    AccountIdentity ai = AccountIdentity.get();
    check(!ai.signedIn(), "not signed in at first: this computer's own identity");

    if (mode.equals("first")) {
      // a turn-based game seated before signing in, with this computer's own identity
      String id = DiceService.newGame("identity harness");
      RoomLink l = new RoomLink(id);
      Map<String, String> seats = new LinkedHashMap<>(); seats.put("TOP", "FRENCH"); seats.put("BOTTOM", "ALLIES");
      l.open("ccn-" + CCNUEModule.VERSION, "Rolica", seats, "TOP");
      RoomLink.SeatToken local = (RoomLink.SeatToken) call(sp, null, "tokenFor", id);
      l.claim("TOP", local, "first", RoomLink.Notes.hash((String) call(sp, null, "playerSecret")));
      call(sp, null, "remember", id, "Rolica", "TOP", "French");
      Files.write(Paths.get(out, "game.txt"), id.getBytes("UTF-8"));
      check((Boolean) call(sp, null, "holds", id, "TOP"), "the seat is held with this computer's own identity");

      // Preferences before signing in (0.1.356): own name editable; no Discord name, no Discord status choice
      SwingUtilities.invokeAndWait(() -> gm.getPrefs().getOption("ccnue.NAME_IN_GAMES").setValue("Own name"));
      java.awt.Component nameCtl = gm.getPrefs().getOption("ccnue.NAME_IN_GAMES").getControls();
      check(locked(nameCtl) == null, "not signed in: Name to show in games is the player's own field");
      check(gm.getPrefs().getOption("ccnue.ID_DISCORD") == null && gm.getPrefs().getOption("DiscordStatus") == null, "no Discord name field and no Discord status choice in Preferences");
      check(gm.getPrefs().getOption("ccnue.ID_BGG") != null, "the community names stay");

      signIn(url, AccountIdentity.serviceSecret(ai.local()), System.getProperty("discordCode", "a"));
      call(sp, null, "identityCheck", (Object) null);
      check(ai.signedIn() && ai.account() != null && ai.name() != null, "signed in: the account identity is taken (" + ai.name() + ")");
      Files.write(Paths.get(out, "tag.txt"), (ai.account().tag() + "\n" + ai.rosterId()).getBytes("UTF-8"));
      check(((Set<?>) call(sp, null, "accountGames")).contains(id), "the game from before is moved onto the account identity");
      RoomLink.SeatToken acc = RoomLink.token(ai.account().secret(RoomLink.PURPOSE), id);
      check(canRead(l, "TOP", acc) && !canRead(l, "TOP", local), "the room takes the account identity's token for the seat, no longer this computer's own");
      check(((RoomLink.SeatToken) call(sp, null, "tokenFor", id)).hash.equals(acc.hash), "the module now opens it with the account identity");
      check(RoomLink.Notes.me(url, (String) call(sp, null, "playerSecret")).linked, "notes and names go by the account identity, signed in");
      check(ai.name().equals(call(CCNUEModule.class, null, "localName")), "the name shown in games is the account's (" + ai.name() + ")");
      V6Harness.idle();
      JTextField lk = locked(nameCtl);
      check(lk != null && ai.name().equals(lk.getText()) && !lk.isEditable(), "Preferences: Name to show in games shows the Discord name, locked (" + (lk == null ? null : lk.getText()) + ")");
      check("Own name".equals(gm.getPrefs().getValue("ccnue.NAME_IN_GAMES")), "the player's own name is kept underneath");

      // real-time seats: the account's roster id, never the password (not in the Guest, which sets up no game)
      if (Boolean.getBoolean("guest")) { log.println(fails == 0 ? "ALL OK" : "FAILURES " + fails); log.flush(); Runtime.getRuntime().halt(fails == 0 ? 0 : 1); }
      SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); V6Harness.idle();
      SwingUtilities.invokeAndWait(() -> { try {
        Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
        for (Object k : ((Map<?, ?>) sm.invoke(null)).keySet()) if (String.valueOf(k).startsWith("Rolica (French First")) key = String.valueOf(k);
        Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true); s.invoke(m, key, new TreeSet<String>());
      } catch (Exception e) { e.printStackTrace(log); } });
      V6Harness.idle();
      SwingUtilities.invokeAndWait(() -> call(CCNUEModule.class, m, "claimSide", "French", false)); V6Harness.idle();
      PlayerRoster r = gm.getComponentsOf(PlayerRoster.class).get(0);
      String mine = null; boolean pwSeen = false;
      for (PlayerRoster.PlayerInfo pi : r.getPlayers()) { log.println("ROSTER " + pi.playerId.substring(0, Math.min(8, pi.playerId.length())) + "… " + pi.playerName + " " + pi.getSide()); if ("French".equals(pi.getSide())) mine = pi.playerId; if (pw.equals(pi.playerId)) pwSeen = true; }
      check(ai.rosterId().equals(mine) && !pwSeen, "a real-time seat is taken by the account's roster id; the Vassal password is not in the roster");
      check("French".equals(PlayerRoster.getMySide()), "Vassal gives this screen the French seat");
      check(pw.equals(GameModule.getUserId()) && pw.equals(gm.getPrefs().getValue(GameModule.SECRET_NAME)), "Vassal's password (Preferences › Personal) is unchanged");
      // an older game: this player's seat held under the Vassal password stays on it
      SwingUtilities.invokeAndWait(() -> { r.remove(ai.rosterId()); r.add(pw, "first", "Allies"); GameModule.clearTempUserId(); });
      SwingUtilities.invokeAndWait(() -> check("Allies".equals(call(CCNUEModule.class, null, "mySideNow")), "a seat held under the Vassal password (an older game) is still this player's"));
      // a password that copies an account's roster id takes no seat
      SwingUtilities.invokeAndWait(() -> { r.remove(pw); r.add("ue1:00112233445566778899aabbccddeeff", "someone", "Allies"); GameModule.setUserId("ue1:00112233445566778899aabbccddeeff"); GameModule.clearTempUserId(); });
      SwingUtilities.invokeAndWait(() -> check(!"Allies".equals(call(CCNUEModule.class, null, "mySideNow")), "a Vassal password copying another player's roster id gets no seat"));
      SwingUtilities.invokeAndWait(() -> { GameModule.setUserId(pw); GameModule.clearTempUserId(); });
    } else {
      String id = new String(Files.readAllBytes(Paths.get(out, "game.txt")), "UTF-8").trim();
      String[] first = new String(Files.readAllBytes(Paths.get(out, "tag.txt")), "UTF-8").trim().split("\n");
      check(!((Map<?, ?>) call(sp, null, "games")).containsKey(id), "this computer has never had the game");
      signIn(url, AccountIdentity.serviceSecret(ai.local()), System.getProperty("discordCode", "a"));
      call(sp, null, "identityCheck", (Object) null);
      check(ai.signedIn() && first[0].equals(ai.account().tag()) && first[1].equals(ai.rosterId()), "signed in as the same player: the same identity and roster id as the first computer");
      check((Boolean) call(sp, null, "holds", id, "TOP"), "the seat is held here too, with nothing moved");
      RoomLink.Players.Games g = RoomLink.Players.games(url, (String) call(sp, null, "playerSecret"));
      boolean here = false; for (RoomLink.Players.Game x : g.games) if (x.game.equals(id)) here = x.here;
      check(here, "the game list shows the game as playable here");
      RoomLink.Notes.unlink(url, (String) call(sp, null, "playerSecret"));
      call(sp, null, "identityCheck", (Object) null);
      check(!ai.signedIn() && ai.account() != null, "Unlink signs out; the account identity stays for its seats");
      check((Boolean) call(sp, null, "holds", id, "TOP"), "signed out, this computer still holds the seat it took signed in");
      check(!RoomLink.Notes.me(url, AccountIdentity.serviceSecret(ai.account())).linked, "the account identity (on every computer) is signed out");
    }
    log.println(fails == 0 ? "ALL OK" : "FAILURES " + fails); log.flush(); Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }

  /** The locked (Discord) name field inside the Name to show in games control, when it is the one showing. */
  static JTextField locked(java.awt.Component c) {
    if (c instanceof JTextField && "setup.field.displayName.locked".equals(c.getName()) && c.getParent() != null) return (JTextField) c;
    if (c instanceof java.awt.Container) for (java.awt.Component x : ((java.awt.Container) c).getComponents()) { JTextField t = locked(x); if (t != null) return t; }
    return null;
  }
  static boolean canRead(RoomLink l, String seat, RoomLink.SeatToken t) { try { l.actions(0, seat, t); return true; } catch (Exception e) { return false; } }
  static void signIn(String url, String secret, String code) throws Exception {
    String link = RoomLink.Notes.linkUrl(url, secret), state = link.replaceAll(".*[?&]state=([0-9a-f]+).*", "$1");
    java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(url + "/discord/callback?code=" + code + "&state=" + state)).build(),
      java.net.http.HttpResponse.BodyHandlers.ofString());
    check(RoomLink.Notes.me(url, secret).linked, "signed in with Discord (stand-in code " + code + ")");
  }
  static Object call(Class<?> c, Object o, String name, Object... args) {
    for (Method mm : c.getDeclaredMethods()) if (mm.getName().equals(name) && mm.getParameterCount() == args.length) {
      try { mm.setAccessible(true); return mm.invoke(o, args); } catch (Exception e) { e.printStackTrace(log); return null; }
    }
    throw new RuntimeException("no method " + name);
  }
}

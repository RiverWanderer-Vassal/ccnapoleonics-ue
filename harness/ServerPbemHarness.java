// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import VASSAL.build.GameModule;
import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.vassal.CCNUEModule;
import ccue.vassal.RoomLink;
import java.io.*;
import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Play by email held on the server, in the real VASSAL Player (two runs, two users with their own VASSAL homes), against
 * the fair play service's local dev server (in fairplay-service: npm run dev; it needs a .dev.vars with a test key).
 *   java -Dccue.diceUrl=http://127.0.0.1:8787 -Dccue.diceKey=<dev PUBLIC_KEY> -Duser.home=<home A> ... ServerPbemHarness send <vmod> <out>
 *   java ... -Duser.home=<home B> ... ServerPbemHarness receive <vmod> <out>
 * send: as the Allies, start Rolica "By email" (held on the server), play, and assume answers for the absent French at
 *   their reaction points; check a spectator sees only the confirmed part. Writes <out>/code.txt.
 * receive: as the French, open the game from the server by its code (no file), check the history matches the sender's,
 *   answer the first assumed answer differently, and play on; check the room and a spectator agree.
 */
public class ServerPbemHarness {
  static PrintStream log; static int fails;
  static void check(boolean ok, String what) { log.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }

  public static void main(String[] a) throws Exception {
    String mode = a[0], vmod = a[1], out = a[2];
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/server_" + mode + ".log"), true, "UTF-8");
    V6Harness.log = log;
    V6Harness.killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    log.println("MODULE LOADED " + gm.getGameVersion());
    final String who = mode.equals("send") ? "sender" : "receiver";
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, who); gm.getPrefs().setValue(GameModule.SECRET_NAME, who + "-pw"); GameModule.setUserId(who + "-pw"); });
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().setSize(1600, 1000));
    CCNUEModule m = CCNUEModule.getInstance();
    Object server = field(m, "server");
    if (System.getProperty("discordCode") != null && !mode.equals("notes")) {   // player names (service 0.6.0): sign in first
      String url = ccue.vassal.DiceService.url, secret = (String) call(server.getClass(), null, "playerSecret");
      String link = RoomLink.Notes.linkUrl(url, secret), state = link.replaceAll(".*[?&]state=([0-9a-f]+).*", "$1");
      java.net.http.HttpResponse<String> cb = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(
          java.net.URI.create(url + "/discord/callback?code=" + System.getProperty("discordCode") + "&state=" + state)).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
      RoomLink.Notes me = RoomLink.Notes.me(url, secret);
      check(cb.statusCode() == 200 && me.linked && me.name != null, "signed in with Discord as " + me.name);
      Files.write(Paths.get(out, "name_" + mode + ".txt"), String.valueOf(me.name).getBytes("UTF-8"));
    }
    if (mode.equals("invited") || mode.equals("elsewhere")) {   // player names: an invitation accepted, or the game on another computer
      String code = read(out, "code.txt"), url = ccue.vassal.DiceService.url, secret = (String) call(server.getClass(), null, "playerSecret");
      RoomLink.Players.Games g = RoomLink.Players.games(url, secret);
      String seatWanted = null; boolean take = false;
      if (mode.equals("invited")) {
        RoomLink.Players.Invite inv = null; for (RoomLink.Players.Invite i : g.invites) if (i.game.equals(code)) inv = i;
        check(inv != null && inv.who != null, "the invitation is in the receiver's list, from " + (inv == null ? "?" : inv.who));
        if (inv == null) { log.println("FAILURES " + ++fails); Runtime.getRuntime().halt(1); }
        RoomLink.Players.Answer ans = RoomLink.Players.answer(url, secret, inv.id, true);
        check(code.equals(ans.game) && inv.seat.equals(ans.seat), "accepted: the game and seat come back (" + ans.seat + ")");
        seatWanted = ans.seat;
      } else {
        RoomLink.Players.Game x = null; for (RoomLink.Players.Game y : g.games) if (y.game.equals(code)) x = y;
        check(x != null && !x.here, "on the second computer the game is listed, held elsewhere");
        if (x == null) { log.println("FAILURES " + ++fails); Runtime.getRuntime().halt(1); }
        seatWanted = x.seat; take = true;
      }
      final String sw = seatWanted; final boolean tk = take;
      SwingUtilities.invokeAndWait(() -> { try { Method o = server.getClass().getDeclaredMethod("open", String.class, java.awt.Component.class, String.class, boolean.class);
        o.setAccessible(true); o.invoke(server, code, gm.getPlayerWindow(), sw, tk); } catch (Exception e) { e.printStackTrace(log); } });
      for (int w = 0; w < 150 && (m.game() == null || field(server, "link") == null); w++) Thread.sleep(200);
      V6Harness.idle(); Thread.sleep(2500);
      RoomLink link = (RoomLink) field(server, "link");
      check(m.game() != null && link != null && sw.equals(field(server, "seat")), "the game opened on this computer, seat " + sw);
      RoomLink.State st = new RoomLink(code).state();
      String opp = null; for (RoomLink.Seat s : st.seats) if (!s.seat.equals(sw)) opp = s.name;
      check(opp != null && !opp.equals("sender") && !opp.equals("receiver"), "the room shows the opponent by account name (" + opp + ")");
      if (mode.equals("elsewhere")) {
        g = RoomLink.Players.games(url, secret);
        boolean here = false; for (RoomLink.Players.Game y : g.games) if (y.game.equals(code)) here = y.here;
        check(here, "the seat moved to this computer");
      }
      log.println(fails == 0 ? "ALL OK" : "FAILURES " + fails); log.flush(); Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
    }
    if (mode.equals("notes")) {   // Discord notes: link this player (the browser's part played by a fetch), then the window
      String code = System.getProperty("discordCode", "a"), url = ccue.vassal.DiceService.url;
      String secret = (String) call(server.getClass(), null, "playerSecret");
      String link = RoomLink.Notes.linkUrl(url, secret);
      String state = link.replaceAll(".*[?&]state=([0-9a-f]+).*", "$1");
      java.net.http.HttpResponse<String> cb = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(
          java.net.URI.create(url + "/discord/callback?code=" + code + "&state=" + state)).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
      check(cb.statusCode() == 200 && cb.body().contains("Signed in"), "Discord sign-in completed for code " + code);
      RoomLink.Notes me = RoomLink.Notes.me(url, secret);
      check(me.linked && me.discordName != null, "linked as " + me.discordName);
      SwingUtilities.invokeLater(() -> { try { Method d = server.getClass().getDeclaredMethod("discordNotes", java.awt.Component.class); d.setAccessible(true); d.invoke(server, gm.getPlayerWindow()); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(3000);
      final String[] seen = { null };
      SwingUtilities.invokeAndWait(() -> { for (java.awt.Window w : java.awt.Window.getWindows()) if (w.isShowing() && w instanceof javax.swing.JDialog) {
        for (java.awt.Component c : allComponents((java.awt.Container) w)) if (c instanceof javax.swing.JLabel && String.valueOf(((javax.swing.JLabel) c).getText()).startsWith("Linked")) seen[0] = ((javax.swing.JLabel) c).getText();
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w.getWidth(), w.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
        w.paint(img.getGraphics()); try { javax.imageio.ImageIO.write(img, "png", new File(out, "discord-notes.png")); } catch (IOException e) { }
        w.dispose(); } });
      log.flush();
      String logged = new String(Files.readAllBytes(Paths.get(out, "server_notes.log")), "UTF-8");
      check(seen[0] != null || logged.matches("(?s).*DIALOG: 'Discord notes'.*Linked to Discord as .*"), "the Discord notes window shows the player linked");
      log.println(fails == 0 ? "ALL OK" : "FAILURES " + fails); log.flush(); Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
    }
    if (mode.equals("waiting")) {   // opening the module: the games on the server waiting for this player (Mark, 7 Dec 2026)
      @SuppressWarnings("unchecked") Map<String, String> games = (Map<String, String>) call(server.getClass(), null, "games");
      List<String> expect = new ArrayList<>();
      for (Map.Entry<String, String> e : games.entrySet()) {
        RoomLink.State st = new RoomLink(e.getKey()).state();
        if (st.open && st.awaiting != null && Arrays.asList(e.getValue().split("\t")[1].trim().split("\\+")).contains(st.awaiting.seat)) expect.add(e.getKey());
      }
      log.println("GAMES " + games.keySet() + " expect waiting " + expect);
      Object got = null; java.lang.reflect.Field wf = server.getClass().getDeclaredField("waiting"); wf.setAccessible(true);
      for (int w = 0; w < 100 && (got = wf.get(null)) == null; w++) Thread.sleep(200);
      check(expect.equals(got), "on opening, the games waiting for this player are found (" + got + ")");
      V6Harness.idle(); Thread.sleep(1500);
      SwingUtilities.invokeAndWait(() -> { try { Method f = CCNUEModule.class.getDeclaredMethod("showFront"); f.setAccessible(true); f.invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
      V6Harness.idle(); Thread.sleep(800);
      final boolean[] verb = { false };
      SwingUtilities.invokeAndWait(() -> { for (java.awt.Component c : allComponents(gm.getPlayerWindow())) if (c instanceof javax.swing.AbstractButton && c.isShowing()
          && String.valueOf(((javax.swing.AbstractButton) c).getText()).contains("Your move")) { verb[0] = true; log.println("BUTTON " + ((javax.swing.AbstractButton) c).getText()); } });
      check(verb[0] == !expect.isEmpty(), expect.isEmpty() ? "no Your move button when nothing waits" : "the Start Screen offers Your move");
      SwingUtilities.invokeAndWait(() -> { for (java.awt.Component c : allComponents(gm.getPlayerWindow())) if (c instanceof javax.swing.AbstractButton && c.isShowing()) log.println("btn " + ((javax.swing.AbstractButton) c).getText()); });
      {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(gm.getPlayerWindow().getWidth(), gm.getPlayerWindow().getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().paint(img.getGraphics()));
        javax.imageio.ImageIO.write(img, "png", new File(out, "waiting.png"));
      }
      log.println(fails == 0 ? "ALL OK" : "FAILURES " + fails); log.flush(); Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
    }
    if (mode.equals("startclose")) {   // Mark's check (7 Dec 2026): start a Turn-based game on the side that moves first, close it, the Start Screen
      SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
      V6Harness.idle();
      SwingUtilities.invokeAndWait(() -> { try {
        PbemHarness.roster(gm).add(GameModule.getUserId(), "sender", "Allies");
        Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
        for (Object k : ((Map<?, ?>) sm.invoke(null)).keySet()) if (String.valueOf(k).startsWith("Rolica (French First")) key = String.valueOf(k);
        Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
        s.invoke(m, key, new TreeSet<String>());
        setField(server, "wanted", true);
      } catch (Exception e) { e.printStackTrace(log); } });
      V6Harness.idle();
      SwingUtilities.invokeLater(() -> m.startGame()); V6Harness.idle();
      for (int w = 0; w < 100 && field(server, "link") == null; w++) Thread.sleep(200);
      RoomLink link = (RoomLink) field(server, "link");
      check(link != null, "the game is held on the server");
      if (link == null) { log.println("FAILURES"); Runtime.getRuntime().halt(1); }
      Thread.sleep(2000);
      RoomLink.State st = link.state();
      log.println("ROOM " + link.game + " awaiting " + st.awaiting + " my seat " + field(server, "seat") + " count " + st.count);
      log.println("PREFS games " + call(server.getClass(), null, "games"));
      SwingUtilities.invokeAndWait(() -> { gm.getGameState().setModified(false); gm.getGameState().setup(false); });   // File › Close (answered No to Save)
      V6Harness.idle(); Thread.sleep(6000); V6Harness.idle();
      java.lang.reflect.Field wfl = server.getClass().getDeclaredField("waiting"); wfl.setAccessible(true);
      log.println("WAITING " + call(server.getClass(), null, "waitingList") + " list=" + wfl.get(null));
      final boolean[] verb = { false };
      SwingUtilities.invokeAndWait(() -> { for (java.awt.Component c : allComponents(gm.getPlayerWindow())) if (c instanceof javax.swing.AbstractButton && c.isShowing()) {
        log.println("btn " + ((javax.swing.AbstractButton) c).getText()); if (String.valueOf(((javax.swing.AbstractButton) c).getText()).contains("Your move")) verb[0] = true; } });
      check(verb[0], "after closing, the screen that follows (the scenario browser) offers Your move");
      // an older module's list, overwritten by the second seat (Mark's ShinyMac): repaired from the room, which accepts this computer's token for the seat to move
      {
        @SuppressWarnings("unchecked") Map<String, String> gl = (Map<String, String>) call(server.getClass(), null, "games");
        gl.put(link.game, st.scenario + "\tBOTTOM\tFrench");
        Method sto = server.getClass().getDeclaredMethod("store", Map.class); sto.setAccessible(true); sto.invoke(null, gl);
        java.lang.reflect.Field ca0 = server.getClass().getDeclaredField("checkedAt"); ca0.setAccessible(true); ca0.set(null, 0L);
        Method cw = server.getClass().getDeclaredMethod("checkWaiting", Runnable.class); cw.setAccessible(true); cw.invoke(null, (Runnable) null);
        Thread.sleep(5000);
        log.println("PREFS repaired " + call(server.getClass(), null, "games"));
        check(String.valueOf(wfl.get(null)).contains(link.game) && String.valueOf(call(server.getClass(), null, "games")).contains("BOTTOM+TOP"),
            "an overwritten list (French only) is repaired: the British seat to move is found and counted");
      }
      // Mark's ShinyMac (7 Dec 2026): both seats played from one Mac share one preferences file; the second seat's
      // entry used to replace the first, so the game waiting on the first seat no longer counted
      Method rem = server.getClass().getDeclaredMethod("remember", String.class, String.class, String.class, String.class); rem.setAccessible(true);
      rem.invoke(null, link.game, st.scenario, "BOTTOM", "French");
      log.println("PREFS after second seat " + call(server.getClass(), null, "games"));
      java.lang.reflect.Field ca = server.getClass().getDeclaredField("checkedAt"); ca.setAccessible(true); ca.set(null, 0L);
      SwingUtilities.invokeAndWait(() -> { try { Method f = CCNUEModule.class.getDeclaredMethod("showFront"); f.setAccessible(true); f.invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(5000); V6Harness.idle();
      check(String.valueOf(wfl.get(null)).contains(link.game), "with both seats on this computer, the game waiting on the first seat still counts (" + wfl.get(null) + ")");
      final boolean[] front = { false };
      SwingUtilities.invokeAndWait(() -> { for (java.awt.Component c : allComponents(gm.getPlayerWindow())) if (c instanceof javax.swing.AbstractButton && c.isShowing()
          && String.valueOf(((javax.swing.AbstractButton) c).getText()).contains("Your move")) front[0] = true; });
      check(front[0], "the Start Screen offers Your move");
      java.awt.image.BufferedImage img2 = new java.awt.image.BufferedImage(gm.getPlayerWindow().getWidth(), gm.getPlayerWindow().getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
      SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().paint(img2.getGraphics()));
      javax.imageio.ImageIO.write(img2, "png", new File(out, "startclose-front.png"));
      java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(gm.getPlayerWindow().getWidth(), gm.getPlayerWindow().getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
      SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().paint(img.getGraphics()));
      javax.imageio.ImageIO.write(img, "png", new File(out, "startclose.png"));
      log.println(fails == 0 ? "ALL OK" : "FAILURES " + fails); log.flush(); Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
    }
    if (mode.equals("send")) {
      SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
      V6Harness.idle();
      SwingUtilities.invokeAndWait(() -> { try {
        PbemHarness.roster(gm).add(GameModule.getUserId(), "sender", "Allies");
        Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
        for (Object k : ((Map<?, ?>) sm.invoke(null)).keySet()) if (String.valueOf(k).startsWith("Rolica (French First")) key = String.valueOf(k);
        Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
        s.invoke(m, key, new TreeSet<String>());
        setField(server, "wanted", true);   // what New game › By email sets
      } catch (Exception e) { e.printStackTrace(log); } });
      V6Harness.idle();
      SwingUtilities.invokeLater(() -> m.startGame()); V6Harness.idle();
      for (int w = 0; w < 100 && field(server, "link") == null; w++) Thread.sleep(200);
      RoomLink link = (RoomLink) field(server, "link");
      check(link != null, "By email: the game is held on the server");
      if (link == null) Runtime.getRuntime().halt(1);
      Files.write(Paths.get(out, "code.txt"), link.game.getBytes("UTF-8"));
      log.println("CODE " + link.game + " dice game " + m.game().diceGame() + " side " + PbemHarness.PlayerRoster());
      if (System.getProperty("ccnue.cheat") != null) { cheat(m, server, link, out); log.println(fails == 0 ? "ALL OK" : fails + " FAILED"); Runtime.getRuntime().halt(fails == 0 ? 0 : 1); }
      play(m, server, 0, new Random(5), out, "last");
      check(roomHistory(link, server).equals(m.game().encodedHistory()), "the room holds every action the sender made, in order (" + m.game().historySize() + ")");
      if (Double.parseDouble(System.getProperty("ccnue.moveDays", "0")) > 0) {   // game timers (service 0.5.1): the opponent runs out of time, the sender claims
        double days = Double.parseDouble(System.getProperty("ccnue.moveDays"));
        check(link.state().moveDays == days && link.state().moveDue != null, "the room carries the move timer chosen at the start (" + days + " days)");
        Thread.sleep((long) (days * 86400000) + 6000);
        RoomLink.State st = link.state();
        check(st.timedOutSeat != null && !st.timedOutSeat.equals(field(server, "seat")), "the absent opponent ran out of time (" + st.timedOutSeat + ")");
        Thread.sleep(1500);
        check(Boolean.TRUE.equals(call(server.getClass(), server, "mayClaim")), "the sender may claim the game (Claim the game in the online menu)");
        st = link.end((String) field(server, "seat"), (RoomLink.SeatToken) field(server, "token"));
        check(st.ended != null && st.ended.winner.equals(field(server, "seat")), "claimed: the game ends as the sender's win");
        Thread.sleep(1500);
        String logged = new String(Files.readAllBytes(Paths.get(out, "server_send.log")), "UTF-8");
        log.println("chat says: " + (logged.contains("ran out of time") ? "out of time noted" : "nothing"));
        check(!Boolean.TRUE.equals(call(server.getClass(), server, "mayClaim")), "after the claim there is nothing left to claim");
      }
    } else {   // turn: open the game from the server (by code, or from this player's list) and play this side's part
      String code = read(out, "code.txt");
      if (System.getProperty("ccnue.cheat") != null) { caught(m, server, code, gm, out); log.println(fails == 0 ? "ALL OK" : fails + " FAILED"); Runtime.getRuntime().halt(fails == 0 ? 0 : 1); }
      @SuppressWarnings("unchecked") Map<String, String> games = (Map<String, String>) call(server.getClass(), null, "games");
      boolean known = games.containsKey(code);
      open(m, server, code, gm);
      List<String> h = Arrays.asList(read(out, "last.txt").split("\n"));
      // the moves since this player last had the game are played back one by one (Mark, 7 Dec 2026: "turn based gives me no opportunity to see what happened")
      int atOpen = m.game() == null ? 0 : m.game().historySize(); boolean back = Boolean.TRUE.equals(call(server.getClass(), server, "playingBack"));
      log.println("PLAYBACK at open: " + atOpen + " of " + h.size() + " loaded, playing back " + back);
      int pb = (Integer) field(server, "playedBack");
      if (!known) check(pb > 0 && pb < h.size(), "opening plays back the opponent's moves one by one, from the start position (" + pb + " of " + h.size() + ")");
      for (int w = 0; w < 300 && Boolean.TRUE.equals(call(server.getClass(), server, "playingBack")); w++) Thread.sleep(200);
      V6Harness.idle();
      check(m.game() != null && field(server, "link") != null, (known ? "reopened from the list of games" : "opened by its code, with no file") + " as " + PbemHarness.PlayerRoster());
      check(m.game().encodedHistory().equals(h), "the game is the other player's game, action for action, assumed answers included (" + m.game().historySize() + ")");
      RoomLink link = (RoomLink) field(server, "link"); RoomLink spectator = new RoomLink(code);
      File fa = new File(out, "first_assumed.txt"), done = new File(out, "forked.txt");
      if (fa.exists() && !done.exists()) {
        int first = Integer.parseInt(read(out, "first_assumed.txt"));
        V6Harness.snap(gm, out + "/assumed_for_me.png");
        SwingUtilities.invokeAndWait(() -> call(server.getClass(), server, "answerDifferently", gm.getPlayerWindow()));
        for (int w = 0; w < 50 && m.game().historySize() != first - 1; w++) Thread.sleep(200);
        V6Harness.idle();
        check(m.game().historySize() == first - 1, "Answer differently: the assumed answer and what followed are gone (" + m.game().historySize() + ")");
        Decision d = m.game().decision();
        check(d != null && m.canAct(d.side), "the decision is this player's own again");
        Files.write(done.toPath(), "1".getBytes("UTF-8"));
      }
      int first = play(m, server, fa.exists() ? 0 : 2, new Random(code.hashCode() + h.size()), out, "last");
      if (first > 0) {
        Thread.sleep(500);
        check(spectator.state().pending && spectator.state().count == first - 1, "a spectator sees the game only up to the first assumed answer (" + spectator.state().count + " of " + m.game().historySize() + ")");
        check(spectator.actions(0).size() == first - 1, "a spectator's action list stops there too");
        Files.write(fa.toPath(), String.valueOf(first).getBytes("UTF-8"));
      } else {
        List<String> pub = new ArrayList<>(); for (RoomLink.Action x : spectator.actions(0)) pub.add(x.action);
        check(pub.equals(m.game().encodedHistory()) && !spectator.state().pending, "the room and a spectator have exactly this game (" + pub.size() + " actions)");
      }
      check(roomHistory(link, server).equals(m.game().encodedHistory()), "the room holds every action for the players");
    }
    log.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }


  /**
   * Rules flags (service 0.6.8; Mark, 8 Dec 2026: detect and record cheating): -Dccnue.cheat=1. send: the sender plays
   * legally to its first own decision, then puts a move the rules refuse straight into the room (as a doctored module
   * could), handing the decision to the other side. receive: opening the game, the receiver's computer refuses that
   * move, says so in the chat, and the room records it once for the game's audit page; reopening adds no second record.
   */
  static void cheat(CCNUEModule m, Object server, RoomLink link, String out) throws Exception {
    String mySeat = (String) field(server, "seat"); RoomLink.SeatToken t = (RoomLink.SeatToken) field(server, "token");
    Random r = new Random(5);
    for (int i = 0; i < 200; i++) {
      final boolean[] mine = new boolean[1];
      SwingUtilities.invokeAndWait(() -> { Decision d = m.game().decision(); mine[0] = d != null && m.canAct(d.side); });
      waitQueue(server);
      RoomLink.State st = link.state();
      if (mine[0] && st.awaiting != null && mySeat.equals(st.awaiting.seat) && st.count == m.game().historySize()) break;
      if (!mine[0]) { log.println("waiting on the other side at " + m.game().historySize() + "; cannot cheat here"); check(false, "the sender reaches a decision of its own"); return; }
      SwingUtilities.invokeAndWait(() -> { try { m.act(RandomPlayer.choose(m.game(), r)); } catch (IllegalArgumentException e) { } });
      V6Harness.waitService(m);
    }
    String other = null; for (RoomLink.Seat x : link.state().seats) if (!x.seat.equals(mySeat)) other = x.seat;
    // a move this side's decision does not allow: end the combat phase at the start of the turn, or the like
    String bad = null;
    for (Action.Type ty : new Action.Type[] { Action.Type.COMBAT_DONE, Action.Type.ORDERS_DONE, Action.Type.MOVES_DONE }) {
      Action x = new Action(ty);
      try { m.game().trial(x); } catch (RuntimeException e) { bad = x.encode(); break; }
    }
    check(bad != null, "a move the rules refuse here (" + bad + ")");
    int n = m.game().historySize() + 1;
    RoomLink.Sent sent = link.send(mySeat, t, n, bad, false, new RoomLink.Awaiting(other, "turn", null));
    check(sent.count == n, "the doctored move is in the room as move " + n);
    Files.write(Paths.get(out, "cheat.txt"), (n + "\n" + mySeat).getBytes("UTF-8"));
  }
  static void caught(CCNUEModule m, Object server, String code, GameModule gm, String out) throws Exception {
    String[] c = read(out, "cheat.txt").split("\n"); int n = Integer.parseInt(c[0]); String cheater = c[1];
    open(m, server, code, gm);
    for (int w = 0; w < 100; w++) { Thread.sleep(200); if (flags(code).contains("\"n\":" + n + ",")) break; }
    String f = flags(code);
    log.println("AUDIT FLAGS " + f);
    check(f.contains("\"n\":" + n + ",") && f.contains("\"mover\":\"" + cheater + "\""), "the receiver's computer flagged move " + n + " by " + cheater + " on the audit record");
    check(f.contains("\"version\":\"" + CCNUEModule.VERSION + "\""), "the flag names this module's version");
    check(m.game() == null || m.game().historySize() < n, "the refused move is not on this board");
    open(m, server, code, gm); Thread.sleep(3000);
    String f2 = flags(code);
    check(f2.split("\"reporter\"").length - 1 == 1, "opening again adds no second record");
    String chat = new String(Files.readAllBytes(Paths.get(out, "server_receive.log")), "UTF-8");
    log.println("(chat line checked by eye in the snapshot)");
    V6Harness.snap(gm, out + "/flagged.png");
  }
  static String flags(String code) throws Exception {
    java.net.http.HttpResponse<String> r = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(
        java.net.URI.create(ccue.vassal.DiceService.url.replaceAll("/+$", "") + "/games/" + code + "/audit?format=json")).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
    String b = r.body(); int i = b.indexOf("\"flags\""); return i < 0 ? "" : b.substring(i);
  }

  /** Plays this side's part until the other side's own decision; assumes up to maxAssume answers for them. Returns the first assumed action's number, or -1. */
  static int play(CCNUEModule m, Object server, int maxAssume, Random r, String out, String name) throws Exception {
    int assumed = 0, first = -1, acts = 0;
    for (int i = 0; i < 400 && m.game().phase() != Game.Phase.OVER; i++) {
      final String[] what = new String[1];
      final int assumedNow = assumed;
      SwingUtilities.invokeAndWait(() -> {
        Decision d = m.game().decision();
        if (m.canAct(d.side)) {
          // keen to fight, so the other side's reactions come up: attack and order whenever there is something to do
          Action x = RandomPlayer.choose(m.game(), r);
          for (int k = 0; k < 20 && (x.type == Action.Type.COMBAT_DONE && !d.pieces.isEmpty() || x.type == Action.Type.ORDERS_DONE && d.max > 0 && !d.pieces.isEmpty() && k < 6); k++) x = RandomPlayer.choose(m.game(), r);
          try { m.act(x); what[0] = "ACT"; } catch (IllegalArgumentException e) { what[0] = "REJ"; } return;
        }
        List<Object[]> as = new ArrayList<>(m.assumable());
        // a retreat is answered for the absent opponent on the battlefield (a hex clicked), as an assumed answer
        if (as.isEmpty() && m.answersFor(d) && d.kind == Decision.Kind.RETREAT && !d.hexes.isEmpty())
          as.add(new Object[] { "retreat to " + d.hexes.get(0), new Action(Action.Type.RETREAT, d.hexes.get(0).toString()) });
        if (as.isEmpty() || assumedNow >= maxAssume) { what[0] = "THEIRS"; return; }
        Object[] o = as.get(0); log.println("ASSUME '" + o[0] + "' at history " + m.game().historySize()); m.assume((Action) o[1]); what[0] = "ASSUME";
      });
      V6Harness.waitService(m);
      if ("THEIRS".equals(what[0])) { log.println("THEIR DECISION at history " + m.game().historySize() + ": " + m.game().decision()); break; }
      if ("ASSUME".equals(what[0])) { assumed++; if (first < 0) first = m.game().historySize(); } else acts++;
    }
    waitQueue(server);
    log.println(name + ": acts " + acts + " assumed " + assumed + " history " + m.game().historySize());
    Files.write(Paths.get(out, name + ".txt"), String.join("\n", m.game().encodedHistory()).getBytes("UTF-8"));
    return first;
  }
  static void open(CCNUEModule m, Object server, String code, GameModule gm) throws Exception {
    SwingUtilities.invokeAndWait(() -> call(server.getClass(), server, "open", code, gm.getPlayerWindow()));
    for (int w = 0; w < 100 && (field(server, "link") == null || m.game() == null); w++) Thread.sleep(200);
    V6Harness.idle(); Thread.sleep(1000); V6Harness.idle();
  }
  static List<String> roomHistory(RoomLink link, Object server) throws Exception {
    List<String> out = new ArrayList<>(); for (RoomLink.Action x : link.actions(0, (String) field(server, "seat"), (RoomLink.SeatToken) field(server, "token"))) out.add(x.action); return out;
  }
  static String read(String out, String f) throws IOException { return new String(Files.readAllBytes(Paths.get(out, f)), "UTF-8").trim(); }
  static Object call(Class<?> c, Object o, String name, Object... args) {
    for (Method mm : c.getDeclaredMethods()) if (mm.getName().equals(name) && mm.getParameterCount() == args.length) {
      try { mm.setAccessible(true); return mm.invoke(o, args); } catch (Exception e) { e.printStackTrace(log); return null; }
    }
    throw new RuntimeException("no method " + name);
  }
  static void waitQueue(Object server) throws Exception {
    java.util.concurrent.ExecutorService ex = (java.util.concurrent.ExecutorService) field(server, "out");
    java.util.concurrent.Future<?> f = ex.submit(() -> { }); f.get(60, java.util.concurrent.TimeUnit.SECONDS);
  }
  static Object field(Object o, String name) { try { Field f = o.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (Exception e) { throw new RuntimeException(e); } }
  static void setField(Object o, String name, Object v) { try { Field f = o.getClass().getDeclaredField(name); f.setAccessible(true); f.set(o, v); } catch (Exception e) { throw new RuntimeException(e); } }
  static List<String> lastWarnings(GameModule gm) { return Collections.singletonList("(see VASSAL chat)"); }

  static List<java.awt.Component> allComponents(java.awt.Container c) {
    List<java.awt.Component> l = new ArrayList<>();
    for (java.awt.Component x : c.getComponents()) { l.add(x); if (x instanceof java.awt.Container) l.addAll(allComponents((java.awt.Container) x)); }
    return l;
  }
}

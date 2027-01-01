// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccue.vassal.ServerPlay;
import VASSAL.build.GameModule;
import VASSAL.chat.Room;
import ccnue.engine.*;
import ccnue.engine.Action;
import ccue.engine.Hands;
import ccue.engine.Side;
import ccue.vassal.HandService;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Hidden hands between two real copies of the module (Mark, 31 Dec 2026: "can we use the bot to test it ?"): two Vassal
 * players, each with its own home (so its own identity and hand keys), in one game room on a local Vassal server, the
 * cards dealt by the fair play service's local dev server. Bernabotte plays each side on its own computer through the
 * module's own act(), from that computer's copy of the game only.
 *   java -cp "$V/*" VASSAL.chat.node.Server -port 5070 -URL null
 *   xvfb-run -a java -Duser.home=H1 -Dccue.diceUrl=.. -Dccue.diceKey=.. -cp "out:build/mod:$V/*" ccnue.vassal.HiddenOnlineCheck host <vmod> <out> 5070 <code> <options,-> <stop>
 *   xvfb-run -a java -Duser.home=H2 ... join <vmod> <out> 5070 <code> <options,-> <stop>
 * stop > 0: after so many actions each writes what its whole memory holds (a heap dump), saves the game and quits. Run
 * again with stop 0 and -Dresume=true: the host opens its save in the room, the other joins, and they play to the end,
 * where both must show every card. Then every card a player could not see at the stop is looked for, by its salt (16
 * random bytes known only with the card), in that player's memory and save of that moment: none may be there, while the
 * player's own cards must be (so the search is known to work).
 * Sign-in: the dev server wants a signed-in player, so pass -Ddiscord=<code> against its stand-in Discord
 * (fairplay-service scripts/discord-smoke.mjs --stand-in, wrangler dev with DISCORD_API pointing at it); give each copy
 * its own code. By email: -Dmail=true, one run per visit, host then join; -Dconcede=true concedes at that side's turn.
 * A build from main says VERSION 0.1.523, older than the start options a new game records (0.1.542 and later), so the
 * joining copy refuses the game: put classes with a stamped VERSION first on the class path. The service limits reads
 * per address: run one game at a time, or the finished game's cards can be refused ("429") and not shown.
 */
public final class HiddenOnlineCheck {
  static PrintStream log; static String out, role; static int fails;
  static void check(boolean ok, String what) { log.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  static boolean on(String f) { return new File(out, f).exists(); }
  static void mark(String f) throws IOException { new File(out, f).createNewFile(); }
  static void both(String f, int secs) throws Exception { mark(f + "-" + role); for (int i = 0; i < secs * 4 && !(on(f + "-host") && on(f + "-join")); i++) Thread.sleep(250); }

  public static void main(String[] a) throws Exception {
    role = a[0]; String vmod = a[1]; out = a[2]; int port = Integer.parseInt(a[3]); String code = a[4]; int stop = Integer.parseInt(a[6]);
    Set<String> opts = new TreeSet<>(Arrays.asList(a[5].split(","))); opts.remove("-"); boolean resume = Boolean.getBoolean("resume"), host = role.equals("host");
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/" + role + (resume ? "-2" : "-1") + ".log"), true, "UTF-8"); HiddenPlay.WATCH_MS = 3000;
    try { run(vmod, port, code, opts, stop, resume, host); } catch (Throwable t) { t.printStackTrace(log); fails++; }
    log.println(fails == 0 ? "ALL OK" : "FAILURES " + fails); Thread.sleep(500); Runtime.getRuntime().halt(fails == 0 ? 0 : 1);
  }
  /** Signed in with Discord, the service's stand-in for it (-Ddiscord=its code), as if in the browser. */
  static void signIn() throws Exception {
    String url = ccue.vassal.DiceService.url, state = ccue.vassal.RoomLink.Notes.linkUrl(url, ServerPlay.playerSecret()).replaceAll(".*[?&]state=([0-9a-f]+).*", "$1");
    int sc = java.net.http.HttpClient.newHttpClient().send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(url + "/discord/callback?code=" + System.getProperty("discord") + "&state=" + state)).build(), java.net.http.HttpResponse.BodyHandlers.ofString()).statusCode();
    ccue.vassal.AccountIdentity.get().refresh(url);
    check(sc == 200 && ccue.vassal.RoomLink.Notes.me(url, ServerPlay.playerSecret()).linked && ccue.vassal.AccountIdentity.get().signedIn(), "signed in with Discord");
  }
  static void run(String vmod, int port, String code, Set<String> opts, int stop, boolean resume, boolean host) throws Exception {
    OnlineCheck.log = log; OnlineCheck.who = role; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) throw new IllegalStateException("the module did not open"); }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, host ? "Mark" : "Nick"); gm.getPlayerWindow().setSize(1440, 875);
      Properties p = new Properties(); p.setProperty("type", "private"); p.setProperty("nodeHost", "localhost"); p.setProperty("nodePort", String.valueOf(port));
      VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p); });
    File save = new File(out, role + ".vsav");
    boolean late = Boolean.getBoolean("late"); if (System.getProperty("discord") != null && !late && !Boolean.getBoolean("mail")) signIn();   // -Dlate=true: only once refused
    if (Boolean.getBoolean("mail")) { mail(gm, m, code, opts, host); return; }
    if (host) {
      if (resume) { SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGameInBackground(save)); for (int i = 0; i < 240 && (m.game == null || m.game.historySize() == 0); i++) Thread.sleep(250); }
      else {
        SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); OnlineCheck.idle();
        SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
          for (Map.Entry<?, ?> e : ((Map<?, ?>) sm.invoke(null)).entrySet()) if (Scenario.parse(String.valueOf(e.getValue())).code.equals(code)) key = String.valueOf(e.getKey());
          m.startNew(key, opts); m.claimSide(m.rosterName(Side.BOTTOM)); } catch (Exception e) { e.printStackTrace(log); } });
        OnlineCheck.idle();
      }
      SwingUtilities.invokeAndWait(() -> OnlineTable.host(m.holder, m.game.scenario.name, () -> { }));
      for (int i = 0; i < 360 && !on((resume ? "again-" : "") + "seated"); i++) { Thread.sleep(500); if (i % 20 == 19) log.println("waiting: connected " + OnlineTable.server().isConnected() + ", room " + OnlineTable.hostedRoom()); }
      Thread.sleep(2500);
      if (!resume) SwingUtilities.invokeLater(() -> { if (m.canStartGame()) m.startGame(); });
      if (!resume && late) {   // not signed in: the game does not start (the harness closes the offer), then it does
        Thread.sleep(6000); check(m.game.historySize() == 0 && !ccue.vassal.AccountIdentity.get().signedIn(), "nothing starts before this player signs in"); signIn();
        SwingUtilities.invokeLater(() -> { if (m.canStartGame()) m.startGame(); });
      }
    } else {
      Room[] found = new Room[1];
      for (int i = 0; i < 90 && found[0] == null; i++) {
        SwingUtilities.invokeAndWait(() -> { if (!OnlineTable.server().isConnected()) OnlineTable.server().setConnected(true); }); Thread.sleep(1000);
        SwingUtilities.invokeAndWait(() -> { for (Room r : OnlineTable.server().getAvailableRooms()) if (r.getName() != null && !OnlineTable.lobby(r)) found[0] = r; });
        if (i % 10 == 9) log.println("looking: connected " + OnlineTable.server().isConnected() + ", rooms " + Arrays.toString(OnlineTable.server().getAvailableRooms()));
      }
      for (int t = 0; t < 4 && m.game == null; t++) {   // the list may still be filling when its button is pressed: again, as a player would
        SwingUtilities.invokeLater(m::joinOnline);
        for (int i = 0; i < 30 && m.game == null; i++) Thread.sleep(500);
        log.println("joining, try " + (t + 1) + ": room " + OnlineTable.server().getRoom() + ", game " + (m.game != null));
      }
      Thread.sleep(4000); SwingUtilities.invokeAndWait(() -> { if (m.mySide() == null) m.claimSide(m.rosterName(Side.TOP)); });
      mark((resume ? "again-" : "") + "seated");
    }
    for (int i = 0; i < 240 && (m.game == null || m.game.historySize() == 0); i++) Thread.sleep(250);
    if (!host && !resume && late && m.game != null) {   // the joiner's hand stays shut until this player signs in too
      for (int i = 0; i < 240 && m.game.historySize() == 0; i++) Thread.sleep(250); Thread.sleep(6000); Side w = m.mySide(); check(w != null && m.game.historySize() > 0 && m.game.hand(w).stream().allMatch(Card::isHidden), "no card is dealt to a player not signed in"); signIn(); SwingUtilities.invokeAndWait(() -> m.panel.refresh());
    }
    check(m.game != null && m.game.hiddenHands(), "the game uses hidden hands (" + (m.game == null ? null : m.game.historySize() + " actions, my side " + m.mySide()) + ")");
    if (m.game == null || !m.game.hiddenHands()) return;
    // the bot plays this side on this computer
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(host ? 1 : 2); int[] n = new int[4]; long quiet = System.currentTimeMillis(); int seen = -1; Side me = m.mySide(); boolean swap = Boolean.getBoolean("swap") && stop > 0 && !resume;
    long end = System.currentTimeMillis() + Integer.getInteger("secs", 500) * 1000L;
    if (swap) { swapped(m, bot, r, stop, host); return; }
    while (System.currentTimeMillis() < end) {
      int[] st = { 0 };
      SwingUtilities.invokeAndWait(() -> {
        Game g = m.game; if (g.phase() == Game.Phase.OVER || stop > 0 && g.historySize() >= stop) { st[0] = 9; return; }
        for (Card c : g.hand(me.other())) if (!c.isHidden() && g.hiddenShown().values().stream().noneMatch(x -> x[0].equals(c.name()))) { n[2]++; }
        n[3]++;
        Decision d = g.decision(); if (d == null || !m.canAct(d.side) || m.serviceBusy || !m.rollPending.isEmpty() || !m.awaitingCommit.isEmpty() || g.hiddenOnlyChoice() != null) return;
        for (Card c : g.hand(me)) if (c.isHidden()) return;   // still being opened
        Action x = null; for (int i = 0; i < 20 && x == null; i++) { Action y = i < 3 ? SeatBots.withSeat(d, bot.choose(g, r)) : RandomPlayer.choose(g, r); if (y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
        if (x == null) return;
        try { m.act(x); n[0]++; st[0] = 1; } catch (IllegalArgumentException e) { n[1]++; log.println("REFUSED " + x.core() + " at " + d + ": " + e.getMessage()); }
      });
      if (st[0] == 9) break;
      int h = m.game.historySize(); if (h != seen) { if (h / 50 != seen / 50) log.println("at " + h + " actions, " + m.game.phase() + " " + new java.util.Date()); seen = h; quiet = System.currentTimeMillis(); }
      if (System.currentTimeMillis() - quiet > 60000) { check(false, "stuck at " + h + " actions: " + m.game.decision() + ", busy " + m.serviceBusy + ", claim " + m.hidden.claimRefused); break; }
      Thread.sleep(st[0] == 1 ? 25 : 60);
    }
    Thread.sleep(3000);
    log.println("PLAYED " + n[0] + " actions here, " + n[1] + " refused, " + m.game.historySize() + " in the game, " + m.game.phase());
    check(n[1] == 0, "no step refused"); check(n[2] == 0, "the other side's hand never seen here (" + n[3] + " looks)");
    String gid = m.game.hiddenGame(), tid = m.game.hiddenGame('T');
    if (stop > 0) {   // quit part-way: what this computer holds now
      StringBuilder un = new StringBuilder(), own = new StringBuilder();
      SwingUtilities.invokeAndWait(() -> { for (char p : new char[] { 'H', 'T' }) for (Side s : Side.values()) for (Hands.Slot x : m.game.hiddenHeld(p, s)) (s == me ? own : un).append(p).append(x.k).append('\n'); });
      write("unseen-" + role, un); write("own-" + role, own); write("game-" + role, new StringBuilder(m.game.stateDigest() + "\n" + String.join("\n", m.game.encodedHistory())));
      File hp = new File(out, role + ".hprof"); hp.delete();
      java.lang.management.ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class).dumpHeap(hp.getPath(), false);
      SwingUtilities.invokeAndWait(() -> { try { gm.getGameState().saveGame(save); } catch (Exception e) { e.printStackTrace(log); } }); Thread.sleep(3000);
      check(save.length() > 1000, "saved (" + save.length() + " bytes)"); both("stopped", 60); String o = read("game-" + (host ? "join" : "host"));
      check(o.equals(read("game-" + role)), "both computers hold the same game"); return;
    }
    check(m.game.phase() == Game.Phase.OVER, "the game was played to its end");
    for (int i = 0; i < 160 && !m.game.hiddenPublished(); i++) { SwingUtilities.invokeAndWait(() -> m.panel.refresh()); Thread.sleep(250); }
    check(m.game.hiddenPublished(), "at the end every card is shown"); both("over", 90); Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> { try { write("end-" + role, new StringBuilder(m.game.stateDigest())); } catch (IOException e) { } }); both("ended", 60);
    check(read("end-host").equals(read("end-join")), "both computers end with the same game");
    if (!on(role + ".hprof")) return;
    Map<String, String> salt = new HashMap<>(); for (char p : new char[] { 'H', 'T' }) { String g = p == 'H' ? gid : tid; if (g != null) for (Hands.Card c : HandService.published(g)) salt.put(p + "" + c.k, c.salt); }
    Set<String> unseen = new TreeSet<>(Arrays.asList(read("unseen-" + role).trim().split("\n"))), mine = new TreeSet<>(Arrays.asList(read("own-" + role).trim().split("\n")));
    Map<String, String> want = new HashMap<>(); for (String k : unseen) want.put(salt.get(k), k); for (String k : mine) want.put(salt.get(k), k);
    Set<String> held = scan(new File(out, role + ".hprof"), want.keySet()); int leaks = 0, own = 0;
    for (String k : unseen) if (held.contains(salt.get(k))) { leaks++; log.println("LEAK " + k); } for (String k : mine) if (held.contains(salt.get(k))) own++;
    check(leaks == 0, "none of the " + unseen.size() + " cards unseen at the stop was in this computer's memory"); check(own == mine.size(), "its own " + own + " of " + mine.size() + " were (the search works)");
    String saved = read("game-" + role); int inSave = 0; for (String k : unseen) if (saved.contains(salt.get(k))) inSave++; for (String k : mine) if (saved.contains(salt.get(k))) inSave++;
    check(inSave == 0, "no card still in a hand was in the saved game");
  }
  /** -Dswap=true: the players play to stop, change seats with Choose side (each seat is left, then taken by the other), and
   *  play as many actions again: each opens the hand of the seat taken, and is told the other has held it before. */
  static void swapped(CCNUEModule m, HeuristicBot bot, Random r, int stop, boolean host) throws Exception {
    int[] n = new int[2]; Side was = m.mySide();
    playTo(m, bot, r, stop, n); both("swap", 60); Thread.sleep(3000);
    String to = m.rosterName(was.other());
    if (!host) { SwingUtilities.invokeAndWait(() -> { Runnable left = m.hidden.leaving(); m.claimSide("Observer"); left.run(); }); Thread.sleep(3000); mark("left"); }
    for (int i = 0; i < 120 && !on(host ? "left" : "moved"); i++) Thread.sleep(500);
    SwingUtilities.invokeAndWait(() -> { Runnable left = m.hidden.leaving(); m.claimSide(to); left.run(); }); Thread.sleep(3000); if (host) mark("moved");
    Side me = m.mySide(); check(me == was.other(), "changed seat to " + me);
    for (int i = 0; i < 80 && m.game.hand(me).stream().anyMatch(Card::isHidden); i++) { Thread.sleep(250); SwingUtilities.invokeAndWait(() -> m.panel.refresh()); }
    check(!m.game.hand(me).isEmpty() && m.game.hand(me).stream().noneMatch(Card::isHidden), "the hand of the seat taken opens here (" + m.game.hand(me).size() + " cards, refused: " + m.hidden.claimRefused + ")");
    both("swapped", 60); playTo(m, bot, r, stop * 2, n); Thread.sleep(3000);
    check(n[1] == 0 && (m.game.historySize() >= stop * 2 || m.game.phase() == Game.Phase.OVER), "played on after the change: " + n[0] + " actions here, " + n[1] + " refused, " + m.game.historySize() + " in the game");
    boolean[] told = { false };   // the warning's window is modeless; its button closes it
    SwingUtilities.invokeAndWait(() -> { for (java.awt.Window w : java.awt.Window.getWindows()) if (w instanceof javax.swing.JDialog && w.isVisible() && !((javax.swing.JDialog) w).isModal() && says(w, ccnue.ui.I18n.t("ui.hidden.seen"))) told[0] = true; });
    check(told[0], "the player is told the other side held this seat before");
    write("swap-" + (host ? "host" : "join"), new StringBuilder(m.game.stateDigest())); both("swapend", 60);
    check(read("swap-host").equals(read("swap-join")), "both computers hold the same game");
  }
  static boolean says(java.awt.Container c, String t) {
    for (java.awt.Component x : c.getComponents()) { if (x instanceof javax.swing.JLabel && String.valueOf(((javax.swing.JLabel) x).getText()).contains(t) || x instanceof javax.swing.JOptionPane && String.valueOf(((javax.swing.JOptionPane) x).getMessage()).contains(t)) return true; if (x instanceof java.awt.Container && says((java.awt.Container) x, t)) return true; }
    return false;
  }
  static void playTo(CCNUEModule m, HeuristicBot bot, Random r, int stop, int[] n) throws Exception {
    Side me = m.mySide(); int seen = -1; long quiet = System.currentTimeMillis();
    while (true) {
      boolean[] st = { false };
      SwingUtilities.invokeAndWait(() -> {
        Game g = m.game; if (g.phase() == Game.Phase.OVER || g.historySize() >= stop) { st[0] = true; return; }
        Decision d = g.decision(); if (d == null || !m.canAct(d.side) || m.serviceBusy || !m.rollPending.isEmpty() || !m.awaitingCommit.isEmpty() || g.hiddenOnlyChoice() != null) return;
        for (Card c : g.hand(me)) if (c.isHidden()) return;
        Action x = null; for (int i = 0; i < 20 && x == null; i++) { Action y = i < 3 ? SeatBots.withSeat(d, bot.choose(g, r)) : RandomPlayer.choose(g, r); if (y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
        if (x == null) return;
        try { m.act(x); n[0]++; } catch (IllegalArgumentException e) { n[1]++; log.println("REFUSED " + x.core() + " at " + d + ": " + e.getMessage()); }
      });
      if (st[0]) return;
      int h = m.game.historySize(); if (h != seen) { seen = h; quiet = System.currentTimeMillis(); }
      if (System.currentTimeMillis() - quiet > 60000) { check(false, "stuck at " + h + " actions: " + m.game.decision() + ", busy " + m.serviceBusy + ", claim " + m.hidden.claimRefused); return; }
      Thread.sleep(50);
    }
  }
  /**
   * By email (-Dmail=true): one visit of one player, on their own, the other's copy shut. The host's first visit sets the
   * game out; each visit opens it, plays while it is this side's move, and quits. Run host and join in turn (a shell loop,
   * same <out>); "over" is written once a visit finds the game over.
   */
  static void mail(GameModule gm, CCNUEModule m, String code, Set<String> opts, boolean host) throws Exception {
    boolean first = !on("room"), take = Boolean.getBoolean("take");
    if (System.getProperty("discord") != null) signIn();   // with -Dtake=true, the same player on another computer
    if (first) {
      SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); OnlineCheck.idle();
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
        for (Map.Entry<?, ?> e : ((Map<?, ?>) sm.invoke(null)).entrySet()) if (Scenario.parse(String.valueOf(e.getValue())).code.equals(code)) key = String.valueOf(e.getKey());
        m.startNew(key, opts); m.claimSide(m.rosterName(Side.BOTTOM)); m.server.wanted = true; } catch (Exception e) { e.printStackTrace(log); } });
      OnlineCheck.idle(); SwingUtilities.invokeLater(() -> m.startGame());
    } else { String id = read("room"); SwingUtilities.invokeLater(() -> m.server.open(id, gm.getPlayerWindow(), host ? "BOTTOM" : "TOP", take)); }
    for (int i = 0; i < 200 && (m.game == null || m.game.historySize() == 0 || link(m) == null); i++) Thread.sleep(200);
    check(m.game != null && link(m) != null && m.game.hiddenHands(), "the by-email game is open, with hidden hands"); if (m.game == null || link(m) == null) return;
    if (first) write("room", new StringBuilder(link(m).game)); Thread.sleep(2500);
    Side me = m.mySide();
    if (take || Boolean.getBoolean("look")) { for (int i = 0; i < 40 && m.game.hand(me).stream().anyMatch(Card::isHidden); i++) Thread.sleep(250);
      log.println("HAND " + m.game.hand(me) + ", refused " + m.hidden.claimRefused + ""); }
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(m.game.historySize()); int[] n = new int[3]; int from = m.game.historySize(); long quiet = System.currentTimeMillis();
    while ((System.currentTimeMillis() - quiet < 6000 || m.server.playingBack()) && m.game.phase() != Game.Phase.OVER) {   // never leave while the other's moves are still being played back
      boolean[] did = { false };
      SwingUtilities.invokeAndWait(() -> {
        Game g = m.game; for (Card c : g.hand(me.other())) if (!c.isHidden() && g.hiddenShown().values().stream().noneMatch(x -> x[0].equals(c.name()))) n[2]++;
        Decision d = g.decision(); if (d == null || !m.canAct(d.side) || m.serviceBusy || g.hiddenOnlyChoice() != null) return;
        for (Card c : g.hand(me)) if (c.isHidden()) return;
        if (Boolean.getBoolean("concede") && d.side == me) { m.act(new Action(Action.Type.CONCEDE, me.name())); did[0] = true; return; }   // to see the end by email: once it is this side's turn
        Action x = null; for (int i = 0; i < 20 && x == null; i++) { Action y = i < 3 ? SeatBots.withSeat(d, bot.choose(g, r)) : RandomPlayer.choose(g, r); if (y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) x = y; }
        if (x != null) try { m.act(x); n[0]++; did[0] = true; } catch (IllegalArgumentException e) { n[1]++; log.println("REFUSED " + x.core() + " at " + d + ": " + e.getMessage()); }
      });
      if (did[0]) quiet = System.currentTimeMillis(); Thread.sleep(60);
    }
    Thread.sleep(2000); String mine = m.game.stateDigest(); int size = m.game.historySize();
    { java.util.List<String> eh = m.game.encodedHistory(); for (int i = Math.max(0, eh.size() - 4); i < eh.size(); i++) log.println("STEP " + (i + 1) + " " + eh.get(i).replaceAll("(.{160}).*", "$1…")); }
    log.println("VISIT me " + me + ", from " + from + " to " + size + ", " + n[0] + " played here, now " + m.game.decision() + " published " + m.game.hiddenPublished());
    check(n[1] == 0 && n[2] == 0, "nothing refused, the other hand never seen");
    boolean stuck = m.game.decision() != null && m.game.decision().side == me && m.game.phase() != Game.Phase.OVER; check(!stuck, "waiting for the other player, not stuck");
    if (m.game.phase() == Game.Phase.OVER) { for (int i = 0; i < 80 && !m.game.hiddenPublished(); i++) { SwingUtilities.invokeAndWait(() -> m.panel.refresh()); Thread.sleep(250); } if (on("over")) check(m.game.hiddenPublished(), "both have seen the end: every card is shown"); mark("over"); }
    else write("at-" + size, new StringBuilder(mine));
    if (!first && on("at-" + from)) log.println("(opened where the other left it)");
  }
  /** The game's room on the server (core's ServerPlay keeps it to itself). */
  static ccue.vassal.RoomLink link(CCNUEModule m) { try { java.lang.reflect.Field f = ccue.vassal.ServerPlay.class.getDeclaredField("link"); f.setAccessible(true); return (ccue.vassal.RoomLink) f.get(m.server); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); } }
  static void write(String f, StringBuilder s) throws IOException { Files.write(Paths.get(out, f), s.toString().getBytes(StandardCharsets.UTF_8)); }
  static String read(String f) throws IOException { return new String(Files.readAllBytes(Paths.get(out, f)), StandardCharsets.UTF_8); }
  /** Which of the words (all of one length, plain ASCII) the file holds, as one-byte or two-byte text. */
  static Set<String> scan(File f, Set<String> words) throws IOException {
    Set<String> got = new HashSet<>(); int len = words.iterator().next().length(); Map<Integer, List<String>> first = new HashMap<>();
    for (String w : words) first.computeIfAbsent(w.charAt(0) << 16 | w.charAt(1) << 8 | w.charAt(2), k -> new ArrayList<>()).add(w);
    byte[] b = new byte[1 << 24]; int keep = 0, r; int over = len * 2;
    try (InputStream in = new FileInputStream(f)) {
      while ((r = in.read(b, keep, b.length - keep)) > 0) {
        int n = keep + r;
        for (int i = 0; i + over <= n; i++) for (int step = 1; step <= 2; step++) {
          List<String> l = first.get((b[i] & 255) << 16 | (b[i + step] & 255) << 8 | (b[i + 2 * step] & 255)); if (l == null) continue;
          for (String w : l) { boolean ok = true; for (int j = 3; j < len && ok; j++) ok = b[i + j * step] == w.charAt(j); if (ok) got.add(w); }
        }
        keep = Math.min(over, n); System.arraycopy(b, n - keep, b, 0, keep);
      }
    }
    return got;
  }
}

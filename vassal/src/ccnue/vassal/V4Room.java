// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Room;
import ccue.engine.Side;

/**
 * The hidden v4 player in a v4 room (live UE to v4 bridge, phase 2 room spike). Run in its own Java by V4Launch: opens
 * the certified v4 module out of sight, connects to the Vassal server under the v4 module's own name, joins the named
 * room, takes the game the room sends, and keeps everything the room forwards in v4's own log (V4Live). Whenever the game
 * moves on it writes the log so far, for UE's turn reader. It stops when the stop file appears or UE goes away.
 *
 * The side it takes in the room's game is -Dv4room.side (v4's own name: "French" or "Allies").
 *
 * Lines it prints for UE: "V4ROOM connected", "V4ROOM rooms <names>", "V4ROOM joined <room>", "V4ROOM synched",
 * "V4ROOM log <steps>", "V4ROOM FAILED <why>".
 */
public final class V4Room {
  public static void main(String[] a) throws Exception {
    if (a.length < 5) { System.out.println("usage: V4Room <v4 .vmod> <player name> <room> <out .vlog> <stop file>"); System.exit(64); }
    int code = 0;
    try { new V4Room().run(Paths.get(a[0]), a[1], a[2], Paths.get(a[3]), Paths.get(a[4])); }
    catch (Throwable t) { System.out.println("V4ROOM FAILED " + t); t.printStackTrace(System.out); code = 1; }
    System.out.flush();
    Runtime.getRuntime().halt(code);
  }

  void run(Path v4mod, String name, String roomName, Path out, Path stop) throws Exception {
    V4Play p = V4Play.forModule(null, v4mod, out, System.out);   // (Epic v4's own player for an Epic v4 module)
    p.playerName.put(Side.BOTTOM, name); p.playerName.put(Side.TOP, name);
    // the player's own Vassal password (Mark, 8 Dec 2026: the legacy settings), so v4 knows them as the side they hold;
    // handed over in a private file that is read once and deleted, never on the command line or in any output
    String sf = System.getProperty("v4room.secretFile");
    if (sf != null) {
      Path f = Paths.get(sf);
      try { String pw = new String(Files.readAllBytes(f), StandardCharsets.UTF_8).trim(); if (!pw.isEmpty()) p.secret = pw; }
      finally { Files.deleteIfExists(f); }
    }
    p.wizardSide = System.getProperty("v4room.side", "Allies");   // the v4 side UE's player takes when the room's game arrives
    // rejoining a v4 game UE was playing (Mark, 21 Dec 2026: "A resync is what is needed"): the room's game as the other
    // player's Vassal sends it, set against the UE player's game (a state file: the scenario and the history)
    String rejoin = System.getProperty("v4room.rejoin");
    if (rejoin != null) { p.hostScenario(System.getProperty("v4room.code"), p.wizardSide, name); p.wizardFallback = null; }
    p.wizardFallback = "<observer>";
    p.startVassal();
    GameModule gm = p.gm;
    p.onEdt(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, name); gm.getPrefs().setValue(GameModule.SECRET_NAME, p.secret); return null; });   // the name the room shows
    ChatServerConnection server = (ChatServerConnection) gm.getServer();
    String alt = System.getProperty("v4room.server");   // a private server ("host:port"; tests use a local one)
    if (alt != null && server instanceof VASSAL.chat.HybridClient) {
      Properties sp = new Properties(); sp.setProperty("type", "private");
      sp.setProperty("nodeHost", alt.substring(0, alt.lastIndexOf(':'))); sp.setProperty("nodePort", alt.substring(alt.lastIndexOf(':') + 1));
      p.onEdt(() -> { ((VASSAL.chat.HybridClient) server).setDelegate(VASSAL.chat.ChatServerFactory.build(sp)); return null; });
    }
    // (Vassal's own client rebuilds its server from the address book when connecting: a private one is connected direct)
    p.onEdt(() -> { if (alt != null && server instanceof VASSAL.chat.HybridClient) ((VASSAL.chat.HybridClient) server).getDelegate().setConnected(true); else server.setConnected(true); return null; });
    for (int i = 0; i < 150 && !server.isConnected(); i++) Thread.sleep(200);
    if (!server.isConnected()) throw new IOException("could not connect to the Vassal server");
    say("connected");
    String host = System.getProperty("v4room.host");   // a scenario's code: this player opens the room and sets the game up
    if (host != null) host(p, server, roomName, host); else join(p, server, roomName);
    say("synched");
    V4Live live = new V4Live(gm, out);
    live.begin();
    // playing in a room a v4 player opened (Mark, 21 Dec 2026): this player's seat is the side asked for, and the battle
    // and deck are the room's own, read from its game
    boolean play = Boolean.getBoolean("v4room.play");
    if (play) {
      Object mine = p.onEdt(() -> VASSAL.build.module.PlayerRoster.getMySide());
      if (mine == null || !p.wizardSide.equals(String.valueOf(mine))) throw new IOException("SEAT_TAKEN " + p.wizardSide + " (" + mine + ")");
      live.snapshot();
      Path first = out.resolveSibling("first.vlog"); Files.copy(out, first, StandardCopyOption.REPLACE_EXISTING);
      ccnue.legacy.V4Replay.Result r0 = Files.isRegularFile(first) ? ccnue.legacy.V4Replay.run(first.toFile(), true) : null;
      if (r0 == null || r0.game == null || r0.game.scenario == null || r0.game.scenario.code == null) throw new IOException("NOT_A_BATTLE");
      p.deckWanted = r0.game.deckName();
      p.hostScenario(r0.game.scenario.code, p.wizardSide, name);
      ownCommands(gm, live);
      if (!p.handHeld(p.hostSide)) p.hostSeat();
      // (a game under way, this side's hand already drawn: it goes on from where it stands, no Draw: Mark's test, 21 Dec 2026)
      say("seated " + p.wizardSide + " " + r0.game.scenario.code + (p.handHeld(p.hostSide) ? " dealt" : ""));
    }
    if (host != null) {
      ownCommands(gm, live);   // from here on, what this player does goes into the room's log too
      // the UE player's hand is drawn when they press Draw, with the v4 player in the room (Mark, 21 Dec 2026: "the v4
      // player is used to being present when the draw is made"); without the bridge (a watched room) at once, as before
      if (!Boolean.getBoolean("v4room.bridge")) p.hostOpeningHand();
      lock(p, server, false);   // ready: the v4 player may come in
    }
    if (rejoin != null) ownCommands(gm, live);
    if (!Boolean.getBoolean("v4room.noRestore")) new V4Restore(gm, live).begin();   // an undone card draw or dice roll is put back
    live.snapshot(); say("log 0");
    // the live bridge (hosting): UE's own steps come in on the input, the v4 player's go out to UE (V4Bridge)
    V4Bridge bridge = (host != null || rejoin != null || play) && Boolean.getBoolean("v4room.bridge") ? new V4Bridge(p, live, out, p.hostSide) : null;
    if (bridge != null) p.bridgeSide = p.hostSide;
    if (bridge != null && rejoin != null) bridge.rejoin(Paths.get(rejoin));
    java.util.concurrent.BlockingQueue<String> input = new java.util.concurrent.LinkedBlockingQueue<>();
    if (bridge != null) {
      Thread t = new Thread(() -> {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) { for (String l; (l = r.readLine()) != null; ) input.add(l); }
        catch (IOException ignored) { }
      }, "v4bridge-input");
      t.setDaemon(true); t.start();
    }
    int seen = 0, kept = live.kept.size(); String others = ""; boolean drawn = false;
    while (!Files.exists(stop)) {
      String line = input.poll(1, java.util.concurrent.TimeUnit.SECONDS);
      if (line != null && bridge != null && line.startsWith("PRE ") && !bridge.started && p instanceof EpicPlay) {
        // the UE player's pre-battle steps (Mother Russia), made before the deal in their own game: made in v4 too
        List<String> h = new ArrayList<>();
        for (String x : Files.readAllLines(Paths.get(line.substring(4).trim()), StandardCharsets.UTF_8)) if (x.startsWith("H ")) h.add(x.substring(2));
        try { p.g = ccnue.engine.Game.replay(p.sc, h); ((EpicPlay) p).preBattle(p.hostSide); say("pre done"); }
        catch (Exception e) { say("pre refused " + e); }
        continue;
      }
      if (line != null && bridge != null && line.equals("DRAW")) {   // the UE player's Draw: their opening hand, drawn in v4
        if (!drawn && !bridge.started) { drawn = true; p.hostOpeningHand(); }   // (a hand already drawn in the room's game: none again)
        say("drawn"); continue;
      }
      if (line != null && bridge != null) { bridge.input(line); continue; }   // the UE player's steps first, one after another
      int k = (Integer) p.onEdt(() -> live.kept.size());
      if (live.incoming != seen || k != kept) {
        seen = live.incoming; kept = k;
        if (bridge != null) bridge.tick(); else live.snapshot();
        say("log " + seen);
      } else if (bridge != null && !bridge.started) bridge.tick();
      else if (bridge != null) bridge.idle();
      String now = others(server);
      if (!now.equals(others)) { others = now; say("players " + now); }   // who else is in the room (the v4 player arriving)
      if (!server.isConnected()) { say("disconnected"); break; }
    }
    live.end();
    p.onEdt(() -> { server.setConnected(false); return null; });   // leaves the room cleanly: never two of one player
  }

  /** Joins a room another player opened, and takes the game its owner sends. */
  static void join(V4Play p, ChatServerConnection server, String roomName) throws Exception {
    GameModule gm = p.gm;
    Room room = null;
    for (int i = 0; i < 300 && room == null; i++) {   // up to a minute for the room list (and for the room to be opened)
      Thread.sleep(200);
      Room[] rs = server.getAvailableRooms();
      if (rs != null) for (Room r : rs) if (r.getName().trim().equalsIgnoreCase(roomName.trim())) room = r;
      if (i % 25 == 0 && rs != null) { StringBuilder b = new StringBuilder(); for (Room r : rs) b.append(r.getName()).append(" | "); say("rooms " + b); }
    }
    if (room == null) throw new IOException("no room named \"" + roomName + "\" in " + gm.getGameName());
    final Room join = room;
    p.onEdt(() -> { server.setRoom(join); return null; });
    say("joined " + join.getName());
    final int[] heard = { 0 }; final long[] arriving = { 0 };
    java.beans.PropertyChangeListener hear = e -> {
      heard[0]++;
      String m = String.valueOf(e.getNewValue());
      if (m.startsWith("begin_save")) { arriving[0] = System.currentTimeMillis(); say("loading"); }   // the owner's game, on its way in
      if (Boolean.getBoolean("v4room.trace")) say("heard " + m.length() + " " + m.replace('\n', ' ').replace('\t', ' ').substring(0, Math.min(90, m.length())));
    };
    server.addPropertyChangeListener(ChatServerConnection.INCOMING_MSG, hear);
    // The room's owner sends the game (Vassal asks on joining); it has arrived once the game is started and the board has
    // been still a while. A big game takes minutes to set up on an older Mac: while one is arriving it is never asked for
    // again (each answer starts the set-up over). Up to 10 minutes in all.
    long t0 = System.currentTimeMillis(), lastAsk = t0;
    for (int quiet = 0, last = -1; quiet < 15 && System.currentTimeMillis() - t0 < 600_000; ) {
      Thread.sleep(200);
      boolean started = (Boolean) p.onEdt(() -> gm.getGameState().isGameStarted());
      long now = System.currentTimeMillis();
      if (!started && arriving[0] == 0 && now - lastAsk > 20_000 && join instanceof VASSAL.chat.node.NodeRoom) {
        lastAsk = now;
        VASSAL.chat.Player owner = ((VASSAL.chat.node.NodeRoom) join).getOwningPlayer();
        Room cur = server.getRoom();
        if (cur instanceof VASSAL.chat.node.NodeRoom && ((VASSAL.chat.node.NodeRoom) cur).getOwningPlayer() != null) owner = ((VASSAL.chat.node.NodeRoom) cur).getOwningPlayer();
        say("asking " + owner + " for the game");
        if (owner != null) { final VASSAL.chat.Player o = owner; p.onEdt(() -> { new VASSAL.chat.ui.SynchAction(o, server).actionPerformed(null); return null; }); }
      }
      if (!started && arriving[0] != 0 && now - arriving[0] > 240_000) arriving[0] = 0;   // nothing came of it after 4 minutes: ask again
      int n = started ? (Integer) p.onEdt(() -> V4Play.pieces(V4Play.map(V4Play.MAIN)).size()) : -1;
      quiet = started && n > 0 && n == last ? quiet + 1 : 0; last = n;
    }
    if (!(Boolean) p.onEdt(() -> gm.getGameState().isGameStarted()))
      throw new IOException(arriving[0] != 0 ? "the room's game did not finish loading in 10 minutes" : "the room's owner sent no game (heard " + heard[0] + " messages)");
  }

  /**
   * Opens the room and sets the game up in it, as a v4 player hosting a game does (Mark's plan, 9 Dec 2026: UE hosts and
   * starts the v4 game): the room first (connecting puts a client in the Main Room, which closes its game), then the
   * scenario from v4's own New Game menu, this player's seat through v4's side wizard, the deck on v4's set-up screen.
   * The v4 player who joins is sent the game by Vassal, takes the other side and draws their own hand.
   */
  static void host(V4Play p, ChatServerConnection server, String roomName, String code) throws Exception {
    String deck = System.getProperty("v4room.deck");
    if (deck != null && !deck.isEmpty()) p.deckWanted = deck;
    p.hostScenario(code, p.wizardSide, p.playerName.get(Side.BOTTOM));
    p.wizardFallback = null;
    p.onEdt(() -> { server.setRoom(new VASSAL.chat.SimpleRoom(roomName)); return null; });
    for (int i = 0; i < 100; i++) { Thread.sleep(200); Room r = server.getRoom(); if (r != null && r.getName().trim().equalsIgnoreCase(roomName.trim())) break; }
    Room r = server.getRoom();
    if (r == null || !r.getName().trim().equalsIgnoreCase(roomName.trim())) throw new IOException("could not open the room \"" + roomName + "\"");
    if (r.getPlayerList().size() > 1) throw new IOException("a room named \"" + roomName + "\" is already open");
    say("opened " + r.getName());
    // locked while the game is set up: a player who came in now would be sent a game not yet there (a local test:
    // the deck choice missing, so v4 refused their opening draw with "Deck not set up.")
    lock(p, server, true);
    // the server makes this player the room's owner a moment later (and again once the lock is through); until then Vassal refuses a new game in it ("New Game
    // Not Allowed": seen in local tests on a busy machine)
    ChatServerConnection direct = server instanceof VASSAL.chat.HybridClient ? ((VASSAL.chat.HybridClient) server).getDelegate() : server;
    boolean owner = !(direct instanceof VASSAL.chat.node.NodeClient);
    for (int i = 0; i < 150 && !owner; i++) { Thread.sleep(200); owner = (Boolean) p.onEdt(() -> ((VASSAL.chat.node.NodeClient) direct).isOwner()); }
    if (!owner) throw new IOException("the server did not make this player the owner of the room \"" + roomName + "\"");
    Thread.sleep(1000);
    try { p.loadSetup(); }
    catch (IOException e) {   // refused once all the same (the owner known a moment late): once more
      say("set-up refused, trying again: " + e.getMessage());
      Thread.sleep(3000);
      p.loadSetup();
    }
    p.chooseDeck();
    p.hostSeat();
    say("hosting " + code);
  }

  /** Locks or unlocks this player's own room (Vassal's room lock: nobody else can come in while it is locked). */
  static void lock(V4Play p, ChatServerConnection server, boolean on) throws Exception {
    p.onEdt(() -> {
      ChatServerConnection c = server instanceof VASSAL.chat.HybridClient ? ((VASSAL.chat.HybridClient) server).getDelegate() : server;
      Room r = server.getRoom();
      if (c instanceof VASSAL.chat.LockableChatServerConnection && r instanceof VASSAL.chat.node.NodeRoom && ((VASSAL.chat.node.NodeRoom) r).isLocked() != on)
        ((VASSAL.chat.LockableChatServerConnection) c).lockRoom((VASSAL.chat.node.NodeRoom) r);
      return null;
    });
    say(on ? "locked" : "unlocked");
  }

  /** What the hidden player itself does (its cards, chat lines) is kept in the room's log too, beside what the room
   *  forwards: Vassal's logger is given a stand-in that notes each of its own commands first. A command the room forwarded
   *  is logged by Vassal's own decoder as well, so those are left to V4Live's listener. */
  static void ownCommands(GameModule gm, V4Live live) throws Exception {
    java.lang.reflect.Field f = GameModule.class.getDeclaredField("logger"); f.setAccessible(true);
    VASSAL.command.Logger was = (VASSAL.command.Logger) f.get(gm);
    f.set(gm, (VASSAL.command.Logger) c -> {
      boolean forwarded = false;
      for (StackTraceElement e : new Throwable().getStackTrace()) if (e.getClassName().startsWith("VASSAL.chat.CommandDecoder")) { forwarded = true; break; }
      if (!forwarded) { live.own(c); if (!undoing && c != null && !c.isNull()) synchronized (mine) { mine.add(c); } }
      if (was != null) was.log(c);
    });
  }
  /** This player's own commands, in order: a step of the UE player's is taken back by undoing its own (the Back button;
   *  as CCA 0.1.315's OwnLogger, a core candidate). */
  static final List<VASSAL.command.Command> mine = new ArrayList<>();
  static volatile boolean undoing;
  static int mark() { synchronized (mine) { return mine.size(); } }
  /** Takes back this player's own commands from mark on, last first, as Vassal's Undo does (on the EDT): each undo is
   *  done here, sent to the room and kept in the room's log. Never the other player's: Vassal's own Undo takes back the
   *  last command logged, which may be theirs. Returns how many were taken back. */
  static int undoTo(int mark) {
    List<VASSAL.command.Command> back;
    synchronized (mine) { int from = Math.min(mark, mine.size()); back = new ArrayList<>(mine.subList(from, mine.size())); mine.subList(from, mine.size()).clear(); }
    GameModule gm = GameModule.getGameModule(); int n = 0;
    undoing = true;
    try {
      for (int i = back.size() - 1; i >= 0; i--) {
        VASSAL.command.Command u = back.get(i).getUndoCommand();
        if (u == null || u.isNull()) continue;
        // (done here without Vassal's undo markers: this player's logger is the stand-in above, so Vassal has no BasicLogger
        // for them to flag; the room gets them, as from any player's Undo)
        u.execute();
        VASSAL.command.Command c = new VASSAL.build.module.BasicLogger.UndoCommand(true).append(u).append(new VASSAL.build.module.BasicLogger.UndoCommand(false));
        gm.getServer().sendToOthers(c);
        gm.getLogger().log(c);
        n++;
      }
    } finally { undoing = false; }
    return n;
  }

  /** The other players in this player's room, by name. */
  static String others(ChatServerConnection server) {
    Room r = server.getRoom(); if (r == null) return "";
    VASSAL.chat.Player me = server.getUserInfo();
    java.util.List<String> l = new java.util.ArrayList<>();
    for (VASSAL.chat.Player x : r.getPlayerList()) if (x != null && (me == null || !x.equals(me))) l.add(x.getName());
    java.util.Collections.sort(l);
    return String.join(", ", l);
  }
  static void say(String s) { System.out.println("V4ROOM " + s); System.out.flush(); }
}

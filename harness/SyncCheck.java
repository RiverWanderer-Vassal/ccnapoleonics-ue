// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import VASSAL.chat.Room;
import ccnue.engine.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;
import ccnue.engine.Action;

/**
 * #362: game fingerprints and recovery, on a local server (run it first). Roles: host (French, the room's owner),
 * guest (Allies), and watch (observers, any number: the 4-client run is host, guest and two watchers).
 *   xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.vassal.SyncCheck <role> <vmod> <out> 5060 [name]
 * Steps (coordinated through files in out): the host starts Rolica; (1) a dropped move: the guest makes a move whose
 * message never reaches the table (only its fingerprints do): the others catch up; (2) crossed moves: host and guest each
 * make a different move at once: the host's order wins and the guest's move is offered back; (3) a forced difference: the
 * guest's copy is changed by hand, then the host moves: the same moves, different games: the guest rebuilds on the
 * table's moves and both are told. After each step every client writes its history; they must all be equal.
 */
public final class SyncCheck {
  static PrintStream log; static String out, role;
  public static void main(String[] a) throws Exception {
    role = a[0]; String vmod = a[1]; out = a[2]; int port = Integer.parseInt(a[3]); String name = a.length > 4 ? a[4] : role;
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/sync-" + name + ".log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = name; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, name); gm.getPlayerWindow().setSize(1440, 875);
      Properties p = new Properties(); p.setProperty("type", "private"); p.setProperty("nodeHost", "localhost"); p.setProperty("nodePort", String.valueOf(port));
      VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p); });
    if (role.equals("host")) {
      OnlineCheck.setOut(gm, m);
      SwingUtilities.invokeAndWait(() -> OnlineTable.host(m.holder, m.game.scenario.name, () -> { }));
      waitFile("ready-guest", 120);
      SwingUtilities.invokeAndWait(() -> m.actLocal(Game.startAction(new TreeSet<>())));   // the opening deal (a test: unsecured)
      Thread.sleep(3000);
      // forward a few moves so there is a game
      for (int i = 0; i < 4; i++) { step(m, 100 + i); Thread.sleep(800); }
      put("h0", m); touch("go1");
    } else {
      Thread.sleep(role.equals("guest") ? 8000 : 16000);
      final Room[] found = new Room[1];
      for (int i = 0; i < 60 && found[0] == null; i++) {
        SwingUtilities.invokeAndWait(() -> { if (!OnlineTable.server().isConnected()) OnlineTable.server().setConnected(true); });
        Thread.sleep(1000);
        SwingUtilities.invokeAndWait(() -> { for (Room r : OnlineTable.server().getAvailableRooms()) if (!OnlineTable.lobby(r)) found[0] = r; });
      }
      SwingUtilities.invokeLater(m::joinOnline);
      waitFor(() -> m.game != null, 60); Thread.sleep(5000);
      if (role.equals("guest")) touch("ready-guest");
      waitFile("go1", 120); Thread.sleep(2000);
    }
    log.println("CHECK start: equal " + equalTo(m, "h0")); chat("start");
    // (1) a dropped move: the guest's move reaches no one; its fingerprints do
    if (role.equals("guest")) {
      SwingUtilities.invokeAndWait(() -> { Action x = ccnue.engine.RandomPlayer.choose(m.game, new Random(11)); m.game.apply(x); m.sync.sent(); });
      log.println("CHECK (1) the guest moved without sending: history " + m.game.historySize());
      touch("dropped");
    } else waitFile("dropped", 60);
    Thread.sleep(9000);   // the others wait a moment, ask, and catch up
    chat("s1"); put("s1-" + nameOf(), m); touch("s1done-" + nameOf());
    // (2) crossed moves: host and guest each move at once
    if (role.equals("host") || role.equals("guest")) {
      waitAll("s1done-", 50);
      long at = (System.currentTimeMillis() / 1000 + 3) * 1000;   // the same moment on both
      if (role.equals("host")) Files.write(Paths.get(out, "crossAt"), String.valueOf(at).getBytes());
      else { waitFile("crossAt", 30); at = Long.parseLong(new String(Files.readAllBytes(Paths.get(out, "crossAt"))).trim()); }
      while (System.currentTimeMillis() < at) Thread.sleep(5);
      SwingUtilities.invokeAndWait(() -> { try {
        Action hostMove = pick(m.game, 21), mv = hostMove;
        if (role.equals("guest")) for (int sd = 22; sd < 400 && mv.encode().equals(hostMove.encode()); sd += 7) mv = pick(m.game, sd);   // a different move
        log.println("(2) " + role + " moves " + mv.encode());
        m.actLocal(mv);
      } catch (RuntimeException e) { log.println("move refused: " + e); } });
    }
    Thread.sleep(10000);
    chat("s2"); put("s2-" + nameOf(), m); touch("s2done-" + nameOf());
    // (3) a forced difference on the guest's copy, then the host moves
    waitAll("s2done-", 50);
    if (role.equals("guest")) { SwingUtilities.invokeAndWait(() -> { for (Piece p : m.game.pieces()) if (p.hex != null && p.blocks > 1) { p.blocks--; break; } }); touch("tampered"); }
    if (role.equals("host")) { waitFile("tampered", 30); Thread.sleep(1000); SwingUtilities.invokeAndWait(() -> step(m, 31)); }
    Thread.sleep(10000);
    chat("s3"); put("s3-" + nameOf(), m); touch("s3done-" + nameOf());
    waitAll("s3done-", 50);
    for (String st : new String[] { "s1", "s2", "s3" }) log.println("CHECK " + st + ": every copy equal " + allEqual(st) + "; this copy's digest " + (m.game == null ? null : m.game.stateDigest()));
    log.println("DONE"); Thread.sleep(1000); Runtime.getRuntime().halt(0);
  }
  static String nameOf() { return OnlineCheck.who; }
  static int chatSeen;
  /** The chat's CCNue lines since the last look (the notes the recovery gives). */
  static void chat(String tag) {
    try { SwingUtilities.invokeAndWait(() -> {
      java.util.List<java.awt.Component> all = new ArrayList<>(); OnlineCheck.walk(GameModule.getGameModule().getChatter(), all);
      for (java.awt.Component c : all) if (c instanceof javax.swing.text.JTextComponent) {
        String t; try { javax.swing.text.Document d = ((javax.swing.text.JTextComponent) c).getDocument(); t = d.getText(0, d.getLength()); } catch (Exception e) { continue; }
        String[] lines = t.split("\n");
        for (int i = chatSeen; i < lines.length; i++) if (lines[i].contains("CCNue")) log.println("CHAT " + tag + ": " + lines[i].trim());
        chatSeen = lines.length; return;
      }
    }); } catch (Exception e) { }
  }
  /** A legal move for whoever decides now, sent as a move of this client. */
  static void step(CCNUEModule m, int seed) { try { m.actLocal(pick(m.game, seed)); } catch (RuntimeException e) { log.println("step refused: " + e); } }
  static Action pick(Game g, int seed) { for (int i = 0; i < 20; i++) { Action x = RandomPlayer.choose(g, new Random(seed + i * 101)); if (x.type != Action.Type.CONCEDE && x.type != Action.Type.OVERRIDE) return x; } return RandomPlayer.choose(g, new Random(seed)); }
  static void put(String n, CCNUEModule m) throws IOException { Files.write(Paths.get(out, n), String.join("\n", m.game.encodedHistory()).getBytes("UTF-8")); }
  static boolean equalTo(CCNUEModule m, String n) { try { return String.join("\n", m.game.encodedHistory()).equals(new String(Files.readAllBytes(Paths.get(out, n)), "UTF-8")); } catch (IOException e) { return false; } }
  static boolean allEqual(String st) throws IOException {
    Set<String> v = new HashSet<>(); File[] fs = new File(out).listFiles((d, n) -> n.startsWith(st + "-")); if (fs == null) return false;
    for (File f : fs) v.add(new String(Files.readAllBytes(f.toPath()), "UTF-8"));
    log.println("  " + st + ": " + fs.length + " copies, " + v.size() + " different");
    return v.size() == 1;
  }
  static void touch(String n) throws IOException { new File(out, n).createNewFile(); }
  static void waitFile(String n, int s) throws InterruptedException { for (int i = 0; i < s * 2 && !new File(out, n).exists(); i++) Thread.sleep(500); }
  static void waitAll(String prefix, int s) throws InterruptedException {
    int want = Integer.getInteger("clients", 2);
    for (int i = 0; i < s * 2; i++) { File[] f = new File(out).listFiles((d, n) -> n.startsWith(prefix)); if (f != null && f.length >= want) return; Thread.sleep(500); }
  }
  static void waitFor(java.util.function.BooleanSupplier c, int s) throws InterruptedException { for (int i = 0; i < s * 2 && !c.getAsBoolean(); i++) Thread.sleep(500); }
}

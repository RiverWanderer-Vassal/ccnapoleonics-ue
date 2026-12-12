// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import VASSAL.chat.Room;
import ccnue.engine.*;
import ccnue.engine.Action;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * #485: an online game played through the module's own act() on two clients, so every action takes the real path: the
 * legality and dice checks on a quick copy (Game.trial), the dice agreed between the clients (requestRoll), and the
 * table's copies kept equal. Local server first (java -cp "$V/*" VASSAL.chat.node.Server -port 5070 -URL null), then:
 *   xvfb-run -a java -Duser.home=H1 -cp "build/mod:$V/*:out" ccnue.vassal.OnlinePlayCheck host <vmod> <out> 5070 [seconds]
 *   xvfb-run -a java -Duser.home=H2 -cp "build/mod:$V/*:out" ccnue.vassal.OnlinePlayCheck join <vmod> <out> 5070 [seconds]
 * Each client plays random legal actions for its own side whenever it may act; at the end both write their histories,
 * which must be equal. Prints CHECK lines: actions, rolls agreed, refusals, the slowest act() and the copies equal.
 */
public final class OnlinePlayCheck {
  static PrintStream log; static String out;
  public static void main(String[] a) throws Exception {
    String role = a[0], vmod = a[1]; out = a[2]; int port = Integer.parseInt(a[3]); int secs = a.length > 4 ? Integer.parseInt(a[4]) : 150;
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/play-" + role + ".log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = role; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, role.equals("host") ? "Mark" : "Nick"); gm.getPlayerWindow().setSize(1440, 875);
      Properties p = new Properties(); p.setProperty("type", "private"); p.setProperty("nodeHost", "localhost"); p.setProperty("nodePort", String.valueOf(port));
      VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p); });
    if (role.equals("host")) {
      OnlineCheck.setOut(gm, m);
      SwingUtilities.invokeAndWait(() -> OnlineTable.host(m.holder, m.game.scenario.name, () -> { }));
      for (int i = 0; i < 240 && !new File(out, "seated").exists(); i++) Thread.sleep(500);
      Thread.sleep(3000);
      SwingUtilities.invokeAndWait(() -> { if (m.canStartGame()) m.startGame(); });
      for (int i = 0; i < 60 && (m.game == null || m.game.historySize() == 0); i++) Thread.sleep(500);
    } else {
      Thread.sleep(8000);
      final Room[] found = new Room[1];
      for (int i = 0; i < 60 && found[0] == null; i++) {
        SwingUtilities.invokeAndWait(() -> { if (!OnlineTable.server().isConnected()) OnlineTable.server().setConnected(true); });
        Thread.sleep(1000);
        SwingUtilities.invokeAndWait(() -> { for (Room r : OnlineTable.server().getAvailableRooms()) if (r.getName() != null && !OnlineTable.lobby(r)) found[0] = r; });
      }
      SwingUtilities.invokeLater(m::joinOnline);
      for (int i = 0; i < 60 && m.game == null; i++) Thread.sleep(500);
      Thread.sleep(5000);
      new File(out, "seated").createNewFile();
      for (int i = 0; i < 120 && (m.game == null || m.game.historySize() == 0); i++) Thread.sleep(500);
    }
    log.println("CHECK started: history " + (m.game == null ? null : m.game.historySize()) + ", my side " + m.mySide() + ", secure " + m.securePlay());
    Random r = new Random(role.equals("host") ? 1 : 2);
    int acts = 0, refused = 0, rolls = 0; long worst = 0; long end = System.currentTimeMillis() + secs * 1000L;
    int[] state = new int[3]; long[] took = new long[1];
    while (System.currentTimeMillis() < end) {
      SwingUtilities.invokeAndWait(() -> {
        state[0] = 0; took[0] = 0;
        Game g = m.game; if (g == null || g.phase() == Game.Phase.OVER) { state[0] = 3; return; }
        Decision d = g.decision(); if (d == null || !m.canAct(d.side) || !m.rollPending.isEmpty() || !m.awaitingCommit.isEmpty()) return;
        Action x = null;
        for (int i = 0; i < 20; i++) { Action y = RandomPlayer.choose(g, r); if (y.type != Action.Type.CONCEDE && y.type != Action.Type.OVERRIDE) { x = y; break; } }
        if (x == null) return;
        boolean rnd = m.needsRandom(x);
        long s = System.nanoTime();
        try { m.act(x); state[0] = rnd ? 2 : 1; } catch (IllegalArgumentException e) { state[0] = 4; log.println("REFUSED " + x.encode() + ": " + e.getMessage()); }
        took[0] = (System.nanoTime() - s) / 1000000;
      });
      if (state[0] == 3) break;
      if (state[0] == 1 || state[0] == 2) { acts++; if (state[0] == 2) rolls++; worst = Math.max(worst, took[0]); }
      if (state[0] == 4) refused++;
      Thread.sleep(state[0] == 0 ? 300 : 120);
    }
    log.println("CHECK played: acts " + acts + ", of them rolls agreed with the other client " + rolls + ", refused " + refused + ", slowest act() " + worst + " ms, checked on a worker " + m.workerChecks);
    Files.write(Paths.get(out, "done-" + role), new byte[0]);
    for (int i = 0; i < 120 && !(new File(out, "done-host").exists() && new File(out, "done-join").exists()); i++) Thread.sleep(500);
    Thread.sleep(8000);   // the last moves and rolls settle
    SwingUtilities.invokeAndWait(() -> { try { Files.write(Paths.get(out, "hist-" + role), String.join("\n", m.game.encodedHistory()).getBytes("UTF-8")); } catch (IOException e) { e.printStackTrace(log); } });
    Files.write(Paths.get(out, "histdone-" + role), new byte[0]);
    for (int i = 0; i < 60 && !(new File(out, "histdone-host").exists() && new File(out, "histdone-join").exists()); i++) Thread.sleep(500);
    String h = new String(Files.readAllBytes(Paths.get(out, "hist-host")), "UTF-8"), j = new String(Files.readAllBytes(Paths.get(out, "hist-join")), "UTF-8");
    log.println("CHECK copies equal: " + h.equals(j) + " (host " + h.split("\n").length + " actions, join " + j.split("\n").length + "), digest " + m.game.stateDigest());
    log.println("DONE"); Thread.sleep(1000); Runtime.getRuntime().halt(0);
  }
}

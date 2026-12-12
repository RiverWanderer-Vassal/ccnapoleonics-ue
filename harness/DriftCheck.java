// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import VASSAL.chat.Room;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * #361: Get the game from… mends a copy that has drifted, as a pull. Two clients on a local server (run it first):
 *   xvfb-run -a java -Duser.home=H1 -cp "build/mod:$V/*:out" ccnue.vassal.DriftCheck host <vmod> <out> 5060
 *   xvfb-run -a java -Duser.home=H2 -cp "build/mod:$V/*:out" ccnue.vassal.DriftCheck join <vmod> <out> 5060
 * The host opens Rolica online, the guest joins; the guest's copy is made to drift (an action applied here only) and
 * gets the game from the host; then the host's copy drifts and gets the game from the guest. Each compares its history
 * with the other's (exchanged through files in <out>) and checks the history did not grow (nothing logged as an action).
 */
public final class DriftCheck {
  static PrintStream log; static String out;
  public static void main(String[] a) throws Exception {
    String role = a[0], vmod = a[1]; out = a[2]; int port = Integer.parseInt(a[3]);
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/drift-" + role + ".log"), true, "UTF-8");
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
      waitFor(() -> OnlineTable.others().size() > 0, 120);
      log.println("CHECK the guest is at the table: " + !OnlineTable.others().isEmpty());
      Thread.sleep(6000); put("host0", m);
      waitFile("guestPulled", 120);
      Thread.sleep(2000);
      log.println("CHECK the host's copy untouched by the guest's pull: " + same(m, "host0"));
      // the host drifts, and gets the game from the guest
      drift(m); log.println("CHECK the host drifted: " + !same(m, "host0"));
      SwingUtilities.invokeAndWait(m::getGame);
      waitFor(() -> m.game != null && same(m, "host0"), 40);
      Thread.sleep(3000);
      log.println("CHECK the host got the game from the guest: equal to the table's " + same(m, "host0") + " (history " + m.game.historySize() + "), seat " + m.currentChoice());
      OnlineCheck.shot(out + "/drift_host.png");
      touch("hostPulled");
    } else {
      Thread.sleep(8000);
      final Room[] found = new Room[1];
      for (int i = 0; i < 60 && found[0] == null; i++) {
        SwingUtilities.invokeAndWait(() -> { if (!OnlineTable.server().isConnected()) OnlineTable.server().setConnected(true); });
        Thread.sleep(1000);
        SwingUtilities.invokeAndWait(() -> { for (Room r : OnlineTable.server().getAvailableRooms()) if (!OnlineTable.lobby(r)) found[0] = r; });
      }
      SwingUtilities.invokeLater(m::joinOnline);
      waitFor(() -> m.game != null, 60); Thread.sleep(6000);
      waitFile("host0", 60);
      log.println("CHECK the guest has the table's game: " + same(m, "host0"));
      drift(m); log.println("CHECK the guest drifted: " + !same(m, "host0"));
      // the out-of-step notice, with its Get the game button (closed here by the harness)
      SwingUtilities.invokeAndWait(() -> m.outOfStep("test"));
      Thread.sleep(2000);
      SwingUtilities.invokeAndWait(m::getGame);   // one other player: the host's copy, with no question
      waitFor(() -> m.game != null && same(m, "host0"), 40);
      Thread.sleep(3000);
      log.println("CHECK the guest got the game from the host: equal to the table's " + same(m, "host0") + " (history " + m.game.historySize() + "), seat " + m.currentChoice());
      OnlineCheck.shot(out + "/drift_guest.png");
      touch("guestPulled");
      waitFile("hostPulled", 120);
      Thread.sleep(2000);
      log.println("CHECK after the host's pull the guest's copy is still the table's: " + same(m, "host0"));
    }
    log.println("DONE"); Thread.sleep(1000); Runtime.getRuntime().halt(0);
  }
  /** This copy changed here only (not sent): before the first move the game is its scenario, so another battle is set
   *  out in its place (a copy at a later move would differ in its history; the comparison takes both). */
  static void drift(CCNUEModule m) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      if (m.game.decision() != null && m.game.historySize() > 0) {
        List<String> h = new ArrayList<>(m.game.encodedHistory()); h.add(ccnue.engine.RandomPlayer.choose(m.game, new Random(7)).encode()); m.loadState(m.scenarioName, h);
      } else {
        String other = null; for (String k : CCNUEModule.scenarios().keySet()) if (k.startsWith("Talavera")) { other = k; break; }
        m.loadState(other, new ArrayList<>());
      }
    });
    Thread.sleep(1000);
  }
  static String state(CCNUEModule m) { return m.scenarioName + "\n" + String.join("\n", m.game.encodedHistory()); }
  static void put(String name, CCNUEModule m) throws IOException { Files.write(Paths.get(out, name), state(m).getBytes("UTF-8")); }
  static boolean same(CCNUEModule m, String name) {
    try { return m.game != null && state(m).equals(new String(Files.readAllBytes(Paths.get(out, name)), "UTF-8")); } catch (IOException e) { return false; }
  }
  static void touch(String n) throws IOException { new File(out, n).createNewFile(); }
  static void waitFile(String n, int s) throws InterruptedException { for (int i = 0; i < s * 2 && !new File(out, n).exists(); i++) Thread.sleep(500); }
  static void waitFor(java.util.function.BooleanSupplier c, int s) throws InterruptedException { for (int i = 0; i < s * 2 && !c.getAsBoolean(); i++) Thread.sleep(500); }
}

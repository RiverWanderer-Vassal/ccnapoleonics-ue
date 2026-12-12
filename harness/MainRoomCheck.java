// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.SimpleRoom;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * #355: Start Game greyed while connected and in the server's Main Room, for every kind of game, and enabled again on
 * creating a room, on Where: Online (which makes the room itself) and on disconnecting. Run a local VASSAL server, then
 *   xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.vassal.MainRoomCheck <vmod> <out> 5060
 */
public final class MainRoomCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1]; int port = Integer.parseInt(a[2]);
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/mainroom.log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { gm.getPlayerWindow().setSize(1440, 875);
      Properties p = new Properties(); p.setProperty("type", "private"); p.setProperty("nodeHost", "localhost"); p.setProperty("nodePort", String.valueOf(port));
      VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p); });
    Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && !((JDialog) x).isModal()) x.dispose(); });
    SwingUtilities.invokeAndWait(m::showStart); Thread.sleep(2000);
    ccnue.ui.ScenarioBrowser b = browser(m); JButton start = (JButton) field(b, "start");
    log.println("CHECK not connected: Start " + start.isEnabled());
    SwingUtilities.invokeAndWait(() -> OnlineTable.server().setConnected(true));
    for (int i = 0; i < 40 && !OnlineTable.inMainRoom(); i++) Thread.sleep(500);
    for (String side : new String[] { "French", "Both sides (hot-seat)", "Allies" }) {
      SwingUtilities.invokeAndWait(() -> pickSide(b, side)); Thread.sleep(1200);
      log.println("CHECK in the Main Room, " + side + ": Start " + start.isEnabled() + ", hover " + (start.getToolTipText() != null));
    }
    OnlineCheck.shot(out + "/mainroom_greyed.png");
    SwingUtilities.invokeAndWait(() -> ((AbstractButton) field(b, "whereOnline")).doClick()); Thread.sleep(1200);
    log.println("CHECK in the Main Room, Where: Online: Start " + start.isEnabled());
    SwingUtilities.invokeAndWait(() -> ((AbstractButton) field(b, "whereHere")).doClick()); Thread.sleep(1200);
    SwingUtilities.invokeAndWait(() -> OnlineTable.server().setRoom(new SimpleRoom("Mark's Game - Test"))); Thread.sleep(2500);
    log.println("CHECK in a game room: Start " + startNow(m).isEnabled() + " (room " + OnlineTable.server().getRoom().getName() + ")");
    SwingUtilities.invokeAndWait(() -> { ChatServerConnection s = OnlineTable.server(); for (VASSAL.chat.Room r : s.getAvailableRooms()) if (OnlineTable.lobby(r)) s.setRoom(r); }); Thread.sleep(2500);
    log.println("CHECK back in the Main Room: Start " + startNow(m).isEnabled() + ", hover " + (startNow(m).getToolTipText() != null) + " (room " + OnlineTable.server().getRoom().getName() + ", inMainRoom " + OnlineTable.inMainRoom() + ", rooms " + java.util.Arrays.toString(OnlineTable.server().getAvailableRooms()) + ")");
    SwingUtilities.invokeAndWait(() -> OnlineTable.server().setConnected(false)); Thread.sleep(2000);
    log.println("CHECK disconnected: Start " + startNow(m).isEnabled());
    log.println("DONE"); Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
  static ccnue.ui.ScenarioBrowser browser(CCNUEModule m) {
    List<Component> all = new ArrayList<>(); OnlineCheck.walk(m.holder, all);
    for (Component c : all) if (c instanceof ccnue.ui.ScenarioBrowser) return (ccnue.ui.ScenarioBrowser) c;
    throw new IllegalStateException("no browser");
  }
  /** The browser may be made afresh on a room change (VASSAL closes the game on entering a room): its button now. */
  static JButton startNow(CCNUEModule m) { return (JButton) field(browser(m), "start"); }
  static Object field(Object o, String n) { try { java.lang.reflect.Field f = ccnue.ui.ScenarioBrowser.class.getDeclaredField(n); f.setAccessible(true); return f.get(o); } catch (Exception e) { throw new RuntimeException(e); } }
  @SuppressWarnings("unchecked")
  static void pickSide(ccnue.ui.ScenarioBrowser b, String side) { ((Map<String, JRadioButton>) field(b, "sideButtons")).get(side).doClick(); }
}

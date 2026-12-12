// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.io.*;
import javax.swing.*;

/**
 * The seat record offline (Mark, 14 Nov 2026): a save opened by a player whose password matches a seat's holder but whose
 * name does not is asked "Are you …?". Yes: the seat is recorded under this name; No (-Danswer=no): watching.
 *   xvfb-run -a java -Dpw=same -Duser.home=H -cp "build/mod:$V/*:out" ccnue.vassal.OfflineSeatCheck <vmod> <out> <save.vsav>
 */
public final class OfflineSeatCheck {
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1]; File save = new File(a[2]);
    new File(out).mkdirs(); PrintStream log = new PrintStream(new FileOutputStream(out + "/offline-" + System.getProperty("answer", "yes") + ".log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = System.getProperty("who", "join"); OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    Thread.sleep(3000);
    CCNUEModule m = CCNUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> GameModule.getGameModule().getGameState().loadGameInForeground(save));
    Thread.sleep(8000);
    log.println("CHECK opened: game " + (m.game != null) + ", name " + CCNUEModule.localName() + ", roster side " + VASSAL.build.module.PlayerRoster.getMySide() + ", mine " + m.currentChoice() + ", clash " + m.seatClash + ", seats recorded " + m.seatNames);
    log.println("DONE"); Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import VASSAL.command.Command;
import java.awt.*;
import java.io.*;
import java.util.*;
import javax.swing.*;

/**
 * #360: a game records its versions and carries its scenario text; a game needing a newer module is refused plainly.
 *   xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.vassal.VersionsCheck <vmod> <out>
 */
public final class VersionsCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1];
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/versions.log"), true, "UTF-8");
    // the compare and the needs, without VASSAL
    log.println("CHECK compare: " + (Versions.compare("0.1.146", "0.1.99") > 0) + " " + (Versions.compare("0.1.146", "0.1.146") == 0) + " " + (Versions.compare("0.1.9", "0.2") < 0));
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    Thread.sleep(2000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && !((JDialog) x).isModal()) x.dispose(); });
    OnlineCheck.setOut(gm, m);
    // (1) the state as saved: versions first, then the state; the scenario text carried
    String saved = gm.encode(m.getRestoreCommand());
    log.println("CHECK the save carries the versions: " + saved.contains(CCNUEModule.P_VERSION) + "; made with " + m.madeWith + ", needs " + Versions.needs(m.game.options(), m.game.encodedHistory()));
    final String scen = m.scenarioName;
    // (2) the same save with a changed scenario text: the game is played on the carried text, not the library's
    String lib = CCNUEModule.scenarios().get(scen);
    String changed = lib.replaceFirst("(?m)^name:.*$", "name: Rolica (carried copy)");
    String enc = gm.encode(new CCNUEModule.VersionCmd("0.1.140", "0.1.0", scen, changed).append(new CCNUEModule.StateCmd(scen, new ArrayList<>())));
    SwingUtilities.invokeAndWait(() -> gm.decode(enc).execute()); Thread.sleep(1500);
    log.println("CHECK the carried scenario text is used: " + (m.game != null ? m.game.scenario.name : null));
    // (3) a game needing a newer module: refused plainly, the game here left as it was
    final Object before = m.game;
    String newer = gm.encode(new CCNUEModule.VersionCmd("9.9.9", "9.9.9", scen, lib).append(new CCNUEModule.StateCmd(scen, new ArrayList<>())));
    SwingUtilities.invokeAndWait(() -> gm.decode(newer).execute()); Thread.sleep(2500);
    log.println("CHECK a newer game is refused: game unchanged " + (m.game == before));
    // (4) an old save (no versions): opened as before
    String old = gm.encode(new CCNUEModule.StateCmd(scen, new ArrayList<>()));
    SwingUtilities.invokeAndWait(() -> gm.decode(old).execute()); Thread.sleep(1500);
    log.println("CHECK an old save opens: " + (m.game != null && m.game != before) + ", made with " + m.madeWith);
    log.println("DONE"); Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
}

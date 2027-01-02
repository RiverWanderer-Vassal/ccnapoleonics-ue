// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.io.PrintStream;
import java.util.Map;
import javax.swing.SwingUtilities;

/** For harnesses in other packages: OnlineCheck's dialog answerer, and a Rolica game set out hot-seat. */
public final class OnlineCheckBridge {
  public static void shot(String f) throws Exception { OnlineCheck.shot(f); }
  public static void dialogs(PrintStream log) { OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs(); }
  public static Object setOutSolo(GameModule gm) throws Exception {
    CCNUEModule m = CCNUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); Thread.sleep(1200);
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class); s.setAccessible(true);
      String key = null; for (Object k : CCNUEModule.scenarios().keySet()) if ((String.valueOf(k).startsWith("Rolica (French First") || String.valueOf(k).startsWith("Roli\u00e7a (French First"))) key = String.valueOf(k);
      s.invoke(m, key); m.claimSide("Both sides (hot-seat)"); } catch (Exception e) { throw new RuntimeException(e); } });
    Thread.sleep(1200);
    return m;
  }
}

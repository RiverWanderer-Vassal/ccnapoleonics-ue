// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import ccnue.engine.*;
import ccnue.engine.Action;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * The live bridge from the UE player's side, in a real UE window (BridgeDrive with -Dbridge.ue=&lt;UE .vmod&gt;): Vassal
 * loads the UE module, which hosts the v4 game as Join › Legacy (v4) › Host a v4 game… does (V4Watch.Run.host, its
 * hidden v4 player a child Vassal). Every line the hidden player writes is echoed (so the driver reads the bridge as it
 * does with V4Room alone). Commands on stdin:
 *   ACT &lt;enc&gt;    the step done through the module as the player's click would (CCNUEModule.act); "UESIDE did &lt;step as
 *                 the module recorded it&gt;" or "UESIDE refused &lt;why&gt;"
 *   CHECK &lt;f&gt;    the module's game against the driver's ("H " lines): "UESIDE same" or "UESIDE differs …"
 *   java -Dccnue.v4room.server=localhost:P -cp "&lt;out&gt;:build/mod:$V/*" ccnue.vassal.UeSide &lt;UE .vmod&gt; &lt;v4 .vmod&gt; &lt;room&gt; &lt;code&gt; &lt;side&gt; &lt;log&gt;
 */
public final class UeSide {
  static void say(String s) { synchronized (System.out) { System.out.println(s); System.out.flush(); } }

  public static void main(String[] a) throws Exception {
    String ue = a[0], v4 = a[1], room = a[2], code = a[3], side = a[4];
    PrintStream log = new PrintStream(new FileOutputStream(a[5]), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", ue }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 180000) { say("UESIDE FAILED module never opened"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { for (java.awt.Window x : java.awt.Window.getWindows()) if (x instanceof JDialog && x.isVisible() && !((JDialog) x).isModal()) x.dispose(); });
    CCNUEModule m = CCNUEModule.getInstance();
    if (m == null) { say("UESIDE FAILED no UE module"); Runtime.getRuntime().halt(2); }
    V4Watch.Run.tap = UeSide::say;
    V4Watch.Run[] run = new V4Watch.Run[1];
    SwingUtilities.invokeAndWait(() -> { run[0] = V4Watch.Run.host(gm.getPlayerWindow(), new File(v4), room, side, code, null); run[0].start(); });
    say("UESIDE hosting");
    BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
    for (String l; (l = in.readLine()) != null; ) {
      try {
        if (l.equals("DRAW")) {   // the room window's Draw your cards
          for (int t = 0; t < 100 && !(run[0].draw.isEnabled()); t++) Thread.sleep(200);
          SwingUtilities.invokeAndWait(() -> run[0].draw.doClick());
        } else if (l.startsWith("ACT ")) {
          Action x = Action.decode(l.substring(4));
          for (int t = 0; t < 900 && CCNUEModule.bridgeHits; t++) Thread.sleep(200);   // the v4 player takes their hits first
          String[] r = new String[1];
          SwingUtilities.invokeAndWait(() -> {
            int h = m.game.historySize();
            try { m.act(x); } catch (RuntimeException e) { r[0] = "UESIDE refused " + e.getMessage(); return; }
            r[0] = m.game.historySize() > h ? "UESIDE did " + m.game.encodedHistory().get(m.game.historySize() - 1) : "UESIDE held";
          });
          say(r[0]);
        } else if (l.startsWith("CHECK ")) {
          Game u = V4Opp.load(Paths.get(l.substring(6).trim()));
          String[] r = new String[1];
          for (int t = 0; t < 40 && (r[0] == null || !r[0].startsWith("UESIDE same")); t++) {   // (the bridge's last steps may still be on their way in)
          if (t > 0) Thread.sleep(250);
          SwingUtilities.invokeAndWait(() -> {
            List<String> mine = m.game == null ? Collections.emptyList() : m.game.encodedHistory(), theirs = u.encodedHistory();
            int i = 0; while (i < mine.size() && i < theirs.size() && mine.get(i).equals(theirs.get(i))) i++;
            r[0] = i == mine.size() && i == theirs.size() ? "UESIDE same " + i
              : "UESIDE differs at " + i + " (module " + mine.size() + ", driver " + theirs.size() + "): " + (i < mine.size() ? mine.get(i) : "-") + " / " + (i < theirs.size() ? theirs.get(i) : "-");
          });
          }
          say(r[0]);
        }
      } catch (Exception e) { say("UESIDE error " + e); e.printStackTrace(log); }
    }
  }
}

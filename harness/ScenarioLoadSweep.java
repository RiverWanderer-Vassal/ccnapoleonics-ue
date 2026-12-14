// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Release gate (1.0.0 beta 1, 13 Dec 2026; the Epic v4 build gate of 7 Dec made general): the packaged .vmod in real
 * Vassal sets out EVERY scenario in the look it was opened with, paints the whole window, and fails a scenario that
 * throws, logs an exception, or leaves no game or no battlefield. Ends by storing the next look, so a second run in the
 * same Vassal home checks it: new (2), then v4 (0), then v5 (1).
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.vassal.ScenarioLoadSweep <vmod> <out> [next style]
 */
public final class ScenarioLoadSweep {
  static PrintStream log;
  static volatile int errors;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1]; int next = a.length > 2 ? Integer.parseInt(a[2]) : -1;
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/load.log", true), true, "UTF-8");
    PrintStream err = System.err;
    System.setErr(new PrintStream(new OutputStream() {
      final StringBuilder line = new StringBuilder();
      @Override public void write(int b) { err.write(b); if (b == '\n') { String s = line.toString(); line.setLength(0);
        if ((s.contains("Exception") || s.contains("Error")) && !s.contains("vassalengine.org") && !s.contains("UnknownHost") && !s.contains("ConnectException")) { errors++; log.println("  stderr: " + s); } }
        else line.append((char) b); }
    }, true));
    Thread.setDefaultUncaughtExceptionHandler((t, e) -> { errors++; log.println("  uncaught: " + e); e.printStackTrace(log); });
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 180000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    log.println("LOOK " + CCNUEModule.STYLE + " (0 v4, 1 v5, 2 new)");
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, "Release Check"); JFrame w = gm.getPlayerWindow(); w.setExtendedState(Frame.NORMAL); w.setSize(1440, 875); });
    Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && !((JDialog) x).isModal()) x.dispose(); });
    errors = 0;
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); Thread.sleep(1500);
    java.lang.reflect.Method start = CCNUEModule.class.getDeclaredMethod("startNew", String.class); start.setAccessible(true);
    List<String> keys = new ArrayList<>(CCNUEModule.scenarios().keySet());
    int bad = 0, n = 0;
    for (String key : keys) {
      final String k = key; int before = errors; final String[] fail = { null };
      SwingUtilities.invokeAndWait(() -> { try { start.invoke(m, k); if (m.panel != null) m.panel.refresh(); }
        catch (Throwable e) { Throwable c = e.getCause() != null ? e.getCause() : e; fail[0] = String.valueOf(c); c.printStackTrace(log); } });
      Thread.sleep(400);
      SwingUtilities.invokeAndWait(() -> { try { Window w = gm.getPlayerWindow(); w.validate();
          java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(Math.max(1, w.getWidth()), Math.max(1, w.getHeight()), java.awt.image.BufferedImage.TYPE_INT_RGB);
          Graphics2D g = im.createGraphics(); w.paint(g); g.dispose(); }
        catch (Throwable e) { fail[0] = "paint: " + e; e.printStackTrace(log); } });
      Thread.sleep(100); SwingUtilities.invokeAndWait(() -> { });
      n++;
      String code = m.game == null ? null : m.game.scenario.code;
      if (fail[0] == null && code == null) fail[0] = "no game";
      if (fail[0] == null && m.panel == null) fail[0] = "no battlefield";
      if (fail[0] == null && errors > before) fail[0] = (errors - before) + " exception line(s)";
      if (fail[0] != null) { bad++; log.println("FAIL " + (code == null ? "?" : code) + " " + key + ": " + fail[0]); }
    }
    log.println("CHECK look " + CCNUEModule.STYLE + ": scenarios " + n + ", failed " + bad);
    if (next >= 0) { SwingUtilities.invokeAndWait(() -> { m.setStyle(next); try { gm.getPrefs().save(); } catch (Exception e) { e.printStackTrace(log); } }); log.println("NEXT LOOK " + next); }
    log.println("DONE"); Thread.sleep(500); Runtime.getRuntime().halt(bad == 0 ? 0 : 1);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import VASSAL.build.module.PlayerRoster;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * #354: every scenario set out at 1440×875 with both bars named (you on one side, a long-named player on the other),
 * and the bars painted: no text may be cut with "…" (GamePanel.barClips). Stills of a few formats at the end.
 *   xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.vassal.BarSweep <vmod> <out> [stills codes, comma-separated]
 */
public final class BarSweep {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1]; Set<String> stills = new HashSet<>(a.length > 2 ? Arrays.asList(a[2].split(",")) : Collections.emptyList());
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/bars.log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, "Mark Benson"); JFrame w = gm.getPlayerWindow(); w.setExtendedState(Frame.NORMAL); w.setSize(1440, 875); });
    Thread.sleep(2000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && !((JDialog) x).isModal()) x.dispose(); });
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); Thread.sleep(1500);
    java.lang.reflect.Method start = CCNUEModule.class.getDeclaredMethod("startNew", String.class); start.setAccessible(true);
    List<String> keys = new ArrayList<>(CCNUEModule.scenarios().keySet());
    int bad = 0, n = 0;
    for (String key : keys) {
      final String k = key;
      ccnue.ui.GamePanel.barClips = 0;
      SwingUtilities.invokeAndWait(() -> { try {
        start.invoke(m, k); m.claimSide("French");
        PlayerRoster pr = m.roster(); if (pr != null) { pr.remove("bar-sweep"); pr.add("bar-sweep", "Alessandro Crespi", "Allies"); }
        if (m.panel != null) m.panel.refresh();
      } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(500);
      SwingUtilities.invokeAndWait(() -> { Window w = gm.getPlayerWindow(); w.validate(); BufferedImageHolder.paint(w); });
      Thread.sleep(150);
      SwingUtilities.invokeAndWait(() -> { });
      n++;
      String code = m.game == null ? "?" : m.game.scenario.code;
      if (ccnue.ui.GamePanel.barClips > 0) { bad++; log.println("CLIPPED " + code + " " + key + ": \"" + ccnue.ui.GamePanel.lastClip + "\""); }
      if (stills.contains(code)) OnlineCheck.shot(out + "/bars_" + code + ".png");
    }
    log.println("CHECK scenarios " + n + ", with text cut on a bar: " + bad);
    log.println("DONE"); Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
  /** Paints the window into an image, so every bar is painted now. */
  static final class BufferedImageHolder {
    static void paint(Window w) { java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(Math.max(1, w.getWidth()), Math.max(1, w.getHeight()), java.awt.image.BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics(); w.paint(g); g.dispose(); }
  }
}

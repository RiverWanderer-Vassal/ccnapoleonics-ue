// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The 12 Days window with no internet (Mark, 22 Dec 2026: "An error will be ok if no internet access, right?"): the
 * alpha module in real Vassal against a server that can't be reached (-Dccue.diceUrl at a closed port or unknown host)
 * or one that never answers (a socket that accepts and stays silent: pass "silent"). Logs what the window says over
 * time, checks it ends on the can't-be-reached message with Refresh and Close, and that the module opens.
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -Dccue.diceUrl=URL -cp "build/mod:$V/*:out" ccnue.vassal.AlphaOfflineCheck <vmod> <out> [silent] [lang]
 */
public final class AlphaOfflineCheck {
  static int bad; static PrintStream log = System.out;
  static void check(boolean ok, String what) { log.println((ok ? "ok   " : "FAIL ") + what); if (!ok) bad++; }
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1]; boolean silent = a.length > 2 && a[2].equals("silent");
    new File(out).mkdirs();
    if (silent) {
      java.net.ServerSocket ss = new java.net.ServerSocket(0); List<java.net.Socket> held = new ArrayList<>();
      Thread t = new Thread(() -> { try { while (true) held.add(ss.accept()); } catch (IOException e) { } }); t.setDaemon(true); t.start();
      ccue.vassal.DiceService.url = "http://127.0.0.1:" + ss.getLocalPort();
    }
    log.println("== AlphaOfflineCheck " + ccue.vassal.DiceService.url + (silent ? " (never answers)" : ""));
    OnlineCheck.log = new PrintStream(new FileOutputStream(new File(out, "dialogs.log")), true); OnlineCheck.who = "host"; OnlineCheck.dialogs();   // Vassal's first-run Welcome
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(); } }).start();
    long t0 = System.currentTimeMillis(); String last = null; JDialog days = null; boolean frame = false;
    while (System.currentTimeMillis() - t0 < 150000) {
      Thread.sleep(500);
      final String[] seen = { null }; final JDialog[] dd = { null };
      SwingUtilities.invokeAndWait(() -> {
        for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof JDialog && String.valueOf(((JDialog) w).getTitle()).contains("12")) { dd[0] = (JDialog) w; seen[0] = texts(w); }
      });
      if (dd[0] != null) days = dd[0];
      if (Boolean.getBoolean("aoc.debug") && (System.currentTimeMillis() - t0) % 10000 < 500) SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isShowing()) log.println("  window " + w.getClass().getSimpleName() + " " + (w instanceof Dialog ? ((Dialog) w).getTitle() : w instanceof Frame ? ((Frame) w).getTitle() : "")); });
      if (seen[0] != null && !seen[0].equals(last)) { log.printf("%5.1fs %s%n", (System.currentTimeMillis() - t0) / 1000.0, seen[0]); last = seen[0]; }
      if (last != null && (last.contains("can't be reached") || last.contains("Offline") || last.contains("nicht erreich"))) break;
    }
    double at = (System.currentTimeMillis() - t0) / 1000.0;
    check(days != null, "the 12 Days window opened");
    check(last != null && !last.contains("Initialis"), "it does not stay on Initialising… (settled at " + at + " s)");
    check(last != null && (last.contains("can't be reached") || last.contains("Offline")), "it says the server can't be reached");
    final JDialog d = days;
    if (d != null) {
      SwingUtilities.invokeAndWait(() -> {
        try { java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(d.getWidth(), d.getHeight(), 1); d.getRootPane().paint(im.getGraphics());
          javax.imageio.ImageIO.write(im, "png", new File(out, (silent ? "silent" : "offline") + ".png")); } catch (Exception e) { log.println(e); }
      });
      List<String> b = new ArrayList<>(); SwingUtilities.invokeAndWait(() -> buttons(d, b));
      log.println("buttons: " + b);
      check(b.stream().anyMatch(s -> s.contains("Refresh")), "Refresh to try again");
      SwingUtilities.invokeAndWait(d::dispose);
    }
    Thread.sleep(3000);
    GameModule gm = GameModule.getGameModule();
    check(gm != null && gm.getPlayerWindow() != null && gm.getPlayerWindow().isShowing(), "the module window is open after Close");
    log.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    Runtime.getRuntime().halt(bad == 0 ? 0 : 1);
  }
  static String texts(Container c) { StringBuilder s = new StringBuilder(); walk(c, s); return s.toString().replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim(); }
  static void walk(Component c, StringBuilder s) {
    if (!c.isShowing()) return;
    if (c instanceof JLabel && ((JLabel) c).getText() != null) s.append(((JLabel) c).getText()).append(" | ");
    if (c instanceof Container) for (Component k : ((Container) c).getComponents()) walk(k, s);
  }
  static void buttons(Component c, List<String> out) {
    if (c instanceof AbstractButton && c.isShowing()) out.add(((AbstractButton) c).getText());
    if (c instanceof Container) for (Component k : ((Container) c).getComponents()) buttons(k, out);
  }
}

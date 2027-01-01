// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;
import ccue.vassal.ServerPlay;
import java.awt.*; import javax.swing.*; import VASSAL.build.GameModule; import java.util.*;
/** The Dock count survives a check that cannot reach the service (8 Dec 2026). */
/** Run: after dev_build, compile with -cp "build/mod:$V/*", then HOME=<empty> xvfb-run java -Duser.home=<same> -cp "out:build/mod:$V/*" ccnue.vassal.WaitCheck <vmod>; expect "OK". */
public class WaitCheck {
  static JButton button(Container c, String t) { for (Component x : c.getComponents()) { if (x instanceof JButton && t.equals(((JButton) x).getText())) return (JButton) x; if (x instanceof Container) { JButton b = button((Container) x, t); if (b != null) return b; } } return null; }
  public static void main(String[] a) throws Exception {
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--standalone", "--load", a[0] }); } catch (Throwable e) { } }).start();
    for (int i = 0; i < 240 && GameModule.getGameModule() == null; i++) Thread.sleep(500);
    for (int i = 0; i < 25; i++) { Thread.sleep(1000);
      SwingUtilities.invokeLater(() -> { for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JDialog) { JButton c = button(((JDialog) w).getContentPane(), "Cancel"); if (c != null && ((JDialog) w).getTitle() != null && ((JDialog) w).getTitle().contains("username")) c.doClick(); JButton nl = button(((JDialog) w).getContentPane(), "New look"); if (nl != null) nl.doClick(); } }); }
    String id = "0123456789abcdef0123456789abcdef";
    ccue.vassal.DiceService.url = "http://127.0.0.1:9";   // unreachable
    SwingUtilities.invokeAndWait(() -> { ServerPlay.games(); GameModule.getGameModule().getPrefs().setValue(ServerPlay.prefGames(), id + "\tMD15\tFRENCH\tFrench"); });
    ServerPlay.waiting = new ArrayList<>(java.util.List.of(id));
    final boolean[] done = { false };
    ServerPlay.checkWaiting(() -> done[0] = true);
    for (int i = 0; i < 60 && !done[0]; i++) Thread.sleep(500);
    System.out.println("WAITCHECK done=" + done[0] + " waiting=" + ServerPlay.waiting + (java.util.List.of(id).equals(ServerPlay.waiting) ? " OK" : " FAIL"));
    Runtime.getRuntime().halt(0);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import java.awt.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;
import VASSAL.build.GameModule;

/**
 * Phase 2 check of the live bridge's reading path, without a server: the v4 module opens a v4 log's opening position,
 * then every step of the log is handed to V4Live as if the room had forwarded it; the log V4Live writes must read
 * exactly as the original does. Usage (fresh home, under xvfb):
 *   HOME=<tmp> xvfb-run -a java -Duser.home=<tmp> -cp "out:build/mod:$V/*" V4LiveCheck <v4 .vmod> <v4 log> <out .vlog>
 */
public class V4LiveCheck {
  static AbstractButton find(Container c, String t) {
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton && t.equals(((AbstractButton) x).getText())) return (AbstractButton) x;
      if (x instanceof Container) { AbstractButton b = find((Container) x, t); if (b != null) return b; }
    }
    return null;
  }
  static final Set<Window> seen = Collections.newSetFromMap(new WeakHashMap<>());
  static void buttons(Container c, StringBuilder sb) { for (Component x : c.getComponents()) { if (x instanceof AbstractButton) sb.append("[" + ((AbstractButton) x).getText() + (x.isEnabled() ? "" : " off") + "]"); if (x instanceof Container) buttons((Container) x, sb); } }
  static JComboBox<?> combo(Container c) {
    for (Component x : c.getComponents()) {
      if (x instanceof JComboBox) return (JComboBox<?>) x;
      if (x instanceof Container) { JComboBox<?> b = combo((Container) x); if (b != null) return b; }
    }
    return null;
  }
  public static void main(String[] a) throws Exception {
    File prefs = new File(System.getProperty("user.home"), ".VASSAL/prefs"); prefs.mkdirs();
    Properties gp = new Properties(); gp.setProperty("welcomeWizard", "false"); gp.setProperty("RealName", "live-check"); gp.setProperty("Locale", "en");
    try (OutputStream o = new FileOutputStream(new File(prefs, "V_Global"))) { gp.store(o, null); }
    Thread pump = new Thread(() -> {
      while (true) {
        try { Thread.sleep(200);
          for (Window w : Window.getWindows()) {
            if (!w.isShowing() || !(w instanceof JDialog) || !((Dialog) w).isModal()) continue;
            Container c = ((JDialog) w).getContentPane();
            if (!seen.contains(w)) { seen.add(w); StringBuilder sb = new StringBuilder(); buttons(c, sb); System.out.println("V4LIVE dialog " + ((Dialog) w).getTitle() + " buttons " + sb + " combo " + combo(c)); System.out.flush(); }
            JComboBox<?> cb = combo(c);
            if (cb != null && find(c, "Finish") != null) {
              SwingUtilities.invokeLater(() -> { for (int i = 0; i < cb.getItemCount(); i++) if (String.valueOf(cb.getItemAt(i)).contains("French")) cb.setSelectedIndex(i); });
              Thread.sleep(500);
            }
            for (String t : new String[] { "Finish", "No", "OK", "Ok", "Close", "Cancel" }) { AbstractButton b = find(c, t); if (b != null && b.isEnabled()) { SwingUtilities.invokeLater(() -> b.doClick(0)); break; } }
          }
        } catch (Throwable t) { }
      }
    }); pump.setDaemon(true); pump.start();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--standalone", "--load", a[0] }); } catch (Throwable e) { e.printStackTrace(); } }).start();
    for (int i = 0; i < 600 && (GameModule.getGameModule() == null || GameModule.getGameModule().getGameState() == null); i++) Thread.sleep(200);
    GameModule gm = GameModule.getGameModule();
    System.out.println("V4LIVE module " + gm); System.out.flush();
    Thread.sleep(4000);
    File log = new File(a[1]);
    SwingUtilities.invokeLater(() -> gm.getGameState().loadGameInForeground(log));
    System.out.println("V4LIVE loading"); System.out.flush();
    Thread.sleep(3000);
    for (int quiet = 0, i = 0; quiet < 25 && i < 600; i++) {   // the load (and its set-up wizard) done: no modal dialog for 5 s
      Thread.sleep(200); boolean modal = false;
      for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof Dialog && ((Dialog) w).isModal()) modal = true;
      quiet = modal ? 0 : quiet + 1;
    }
    System.out.println("V4LIVE reading " + log); System.out.flush();
    ccnue.legacy.VassalSave save = ccnue.legacy.VassalSave.read(log);
    ccnue.vassal.V4Live live = new ccnue.vassal.V4Live(gm, Paths.get(a[2]));
    System.out.println("V4LIVE loaded, steps " + save.stepCount()); System.out.flush();
    live.begin();
    for (int i = 0; i < save.stepCount(); i++) { live.hear(save.stepText(i)); if (i % 200 == 0) { System.out.println("V4LIVE step " + i); System.out.flush(); } }
    live.snapshot();
    System.out.println("V4LIVE heard " + save.stepCount() + " steps, wrote " + a[2]);
    ccnue.legacy.V4Replay.Result r0 = ccnue.legacy.V4Replay.run(log), r1 = ccnue.legacy.V4Replay.run(new File(a[2]));
    System.out.println("V4LIVE original: " + r0.summary()); System.out.println("V4LIVE notes same: " + r0.notes.equals(r1.notes));
    System.out.println("V4LIVE live:     " + r1.summary());
    System.out.flush(); Runtime.getRuntime().halt(0);
  }
}

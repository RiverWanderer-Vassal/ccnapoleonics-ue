// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.io.*;
import javax.swing.*;

/** Every menu label in the module's window is a translated string, not a key (Mark, 14 Nov 2026: "ui.rules.menu").
 *    xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.vassal.MenuLabelsCheck <vmod> <out> */
public final class MenuLabelsCheck {
  public static void main(String[] a) throws Exception {
    new File(a[1]).mkdirs(); PrintStream log = new PrintStream(new FileOutputStream(a[1] + "/menus.log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    Thread.sleep(3000);
    int[] keys = { 0, 0 };
    SwingUtilities.invokeAndWait(() -> { JMenuBar mb = ((JFrame) GameModule.getGameModule().getPlayerWindow()).getJMenuBar();
      for (int i = 0; i < mb.getMenuCount(); i++) walk(mb.getMenu(i), "", log, keys); });
    log.println("CHECK menu labels: " + keys[0] + ", keys shown untranslated: " + keys[1]);
    Runtime.getRuntime().halt(0);
  }
  static void walk(JMenuItem m, String path, PrintStream log, int[] keys) {
    String t = m.getText(); keys[0]++;
    if (t != null && t.matches("(ui|err|log|ov|dsp|roll)\\.[A-Za-z0-9_.]+")) { keys[1]++; log.println("KEY " + path + t); }
    if (m instanceof JMenu) for (int i = 0; i < ((JMenu) m).getItemCount(); i++) { JMenuItem c = ((JMenu) m).getItem(i); if (c != null) walk(c, path + t + " › ", log, keys); }
  }
}

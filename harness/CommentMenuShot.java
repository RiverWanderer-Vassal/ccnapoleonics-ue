// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Pictures of 0.1.433's changes in the real module (Mark, 19 Dec 2026): More… › Game options › Match tie-breaks, and the
 * comment window (F8) with its "Report it now" box, ticked when the report service answers and greyed when it doesn't.
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H [-Dccue.reportRelay=…] -cp "build/mod:$V/*:out" ccnue.vassal.CommentMenuShot <vmod> <out> <name>
 */
public final class CommentMenuShot {
  public static void main(String[] a) throws Exception {
    String out = a[1]; new File(out).mkdirs(); TestReportCheck.log = new PrintStream(new FileOutputStream(out + "/shot.log"), true, "UTF-8");
    OnlineCheck.log = TestReportCheck.log; OnlineCheck.who = "host"; TestReportCheck.closer();
    TestReports.prefs().put("notice", TestReports.NOTICE);
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(TestReportCheck.log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule(); JFrame main = (JFrame) gm.getPlayerWindow();
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, "Mark"); main.setBounds(0, 0, 1440, 875); });
    Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible()) x.dispose(); });
    CCNUEModule m = CCNUEModule.getInstance();
    OnlineCheck.setOut(gm, m); Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Field ts = ccnue.ui.GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true); ts.setInt(m.panel, -1); } catch (Exception e) { } m.startGame(); });
    Thread.sleep(3000);
    // the tie-breaks sub-menu, on its own frame
    JFrame mf = new JFrame("Match tie-breaks"); JMenuBar bar = new JMenuBar(); JMenu go = new JMenu("Game options"); JMenu tb = ccnue.ui.GamePanel.tieBreakMenu(); go.add(tb); bar.add(go);
    SwingUtilities.invokeAndWait(() -> { mf.setJMenuBar(bar); mf.setBounds(0, 0, 900, 260); mf.setVisible(true); });
    Thread.sleep(500);
    SwingUtilities.invokeAndWait(() -> { JPopupMenu p = tb.getPopupMenu(); p.show(mf.getContentPane(), 0, 0); });
    Thread.sleep(700);
    SwingUtilities.invokeAndWait(() -> { });
    TestReportCheck.shot(tb.getPopupMenu(), out + "/tie-breaks.png");
    SwingUtilities.invokeAndWait(() -> { tb.getPopupMenu().setVisible(false); mf.dispose(); });
    // the comment window
    SwingUtilities.invokeLater(() -> ActionComments.show(m));
    JDialog d = null;
    for (int i = 0; i < 40 && d == null; i++) { Thread.sleep(250); for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && ccnue.ui.I18n.t("ui.comment.title").equals(((JDialog) x).getTitle())) d = (JDialog) x; }
    Thread.sleep(5000);
    if (d != null) {
      JCheckBox box = TestReportCheck.find(d.getContentPane(), JCheckBox.class);
      TestReportCheck.log.println("BOX " + (box == null ? "none" : "selected " + box.isSelected() + ", enabled " + box.isEnabled() + ", " + box.getText()));
      TestReportCheck.shot(d, out + "/" + a[2] + ".png");
      JDialog q = d; SwingUtilities.invokeAndWait(q::dispose);
    } else TestReportCheck.log.println("NO COMMENT WINDOW");
    Runtime.getRuntime().halt(0);
  }
}

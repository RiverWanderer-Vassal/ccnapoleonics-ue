// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Where follows the players (Mark, 14 Nov 2026) and the Join / Main Room way out: solo and computer games are Here
 * only; a person opens on the Players preference (Online); Here is then Pass and play. In the Main Room the browser
 * says why Start is greyed and offers Disconnect; Join's Cancel disconnects when Join connected. Run a local server, then
 *   xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.vassal.WhereCheck <vmod> <out> 5060
 */
public final class WhereCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1]; int port = Integer.parseInt(a[2]);
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/where.log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> { gm.getPlayerWindow().setSize(1440, 875);
      Properties p = new Properties(); p.setProperty("type", "private"); p.setProperty("nodeHost", "localhost"); p.setProperty("nodePort", String.valueOf(port));
      VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p); });
    Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && !((JDialog) x).isModal()) x.dispose(); });
    SwingUtilities.invokeAndWait(m::showStart); Thread.sleep(2000);
    ccnue.ui.ScenarioBrowser b = MainRoomCheck.browser(m);
    JComboBox<?> opp = (JComboBox<?>) MainRoomCheck.field(b, "opponent");
    for (String side : new String[] { ccnue.ui.ScenarioBrowser.SOLO, ccnue.ui.ScenarioBrowser.FRENCH }) {
      SwingUtilities.invokeAndWait(() -> MainRoomCheck.pickSide(b, side)); Thread.sleep(600);
      for (int o = 0; o < 3; o++) { final int oo = o;
        if (opp.isEnabled()) { SwingUtilities.invokeAndWait(() -> opp.setSelectedIndex(oo)); Thread.sleep(400); } else if (o > 0) continue;
        log.println("CHECK " + side + ", opponent " + opp.getSelectedIndex() + " (enabled " + opp.isEnabled() + "): " + where(b));
      }
    }
    SwingUtilities.invokeAndWait(() -> opp.setSelectedIndex(0)); Thread.sleep(400);
    OnlineCheck.shot(out + "/where_person.png");
    // Join connects for its list; Cancel leaves as before
    log.println("CHECK before Join: connected " + OnlineTable.server().isConnected());
    SwingUtilities.invokeLater(m::joinGame);
    JDialog jd = null; for (int i = 0; i < 40 && jd == null; i++) { Thread.sleep(500); for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && ((JDialog) x).getTitle().equals(ccnue.ui.I18n.t("ui.join.title"))) jd = (JDialog) x; }
    log.println("CHECK Join list open: " + (jd != null) + ", connected " + OnlineTable.server().isConnected() + ", inMainRoom " + OnlineTable.inMainRoom());
    OnlineCheck.shot(out + "/where_join.png");
    final JDialog jd0 = jd; if (jd0 != null) SwingUtilities.invokeAndWait(jd0::dispose); Thread.sleep(2500);
    log.println("CHECK Join cancelled: connected " + OnlineTable.server().isConnected());
    // connected some other way, in the Main Room: the note and Disconnect
    SwingUtilities.invokeAndWait(() -> OnlineTable.server().setConnected(true));
    for (int i = 0; i < 40 && !OnlineTable.inMainRoom(); i++) Thread.sleep(500);
    ccnue.ui.ScenarioBrowser b2 = MainRoomCheck.browser(m);
    SwingUtilities.invokeAndWait(() -> ((AbstractButton) MainRoomCheck.field(b2, "whereHere")).doClick()); Thread.sleep(1500);
    JPanel note = (JPanel) MainRoomCheck.field(b2, "lobbyNote");
    log.println("CHECK Main Room, pass and play: Start " + MainRoomCheck.startNow(m).isEnabled() + ", note shown " + note.isShowing());
    OnlineCheck.shot(out + "/where_lobby.png");
    SwingUtilities.invokeAndWait(() -> ((AbstractButton) MainRoomCheck.field(b2, "whereOnline")).doClick()); Thread.sleep(1500);
    log.println("CHECK Main Room, Online: Start " + MainRoomCheck.startNow(m).isEnabled() + ", note shown " + note.isShowing());
    SwingUtilities.invokeAndWait(() -> ((AbstractButton) MainRoomCheck.field(b2, "whereHere")).doClick()); Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> { List<Component> all = new ArrayList<>(); OnlineCheck.walk(note, all);
      for (Component c : all) if (c instanceof JButton) ((JButton) c).doClick(); });
    Thread.sleep(2500);
    log.println("CHECK Disconnect pressed: connected " + OnlineTable.server().isConnected() + ", Start " + MainRoomCheck.startNow(m).isEnabled() + ", note shown " + note.isShowing());
    log.println("DONE"); Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
  static String where(ccnue.ui.ScenarioBrowser b) {
    StringBuilder sb = new StringBuilder();
    for (String n : new String[] { "whereHere", "whereOnline", "whereEmail" }) { AbstractButton w = (AbstractButton) MainRoomCheck.field(b, n);
      sb.append(w.getText()).append(w.isSelected() ? "*" : "").append(w.isEnabled() ? "" : "(greyed)").append("  "); }
    return sb.toString().trim();
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Core v0.40.0's Quick setup in CCN (0.1.228): on a new install it opens before the About page; Next all the way
 * through changes no preference; Apply then opens the About page, whose first button runs it again; an answer changed
 * there reaches the preferences (Clean board: hover cards None).
 *   xvfb-run -a java -Duser.home=<new empty folder> [-Dccnue.lang=de] -cp "build/mod:$V/*:out" ccnue.vassal.QuickSetupCheck <vmod> <out>
 */
public final class QuickSetupCheck {
  static PrintStream log; static boolean tableClicked;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1];
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/quicksetup.log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().setSize(1440, 875));
    JDialog qs = null;
    for (int i = 0; i < 40 && qs == null; i++) { Thread.sleep(500); qs = setup(); }
    log.println("CHECK the Quick setup opened first: " + (qs != null) + ", About page open " + (m.frontCard != null && m.frontCard.isShowing()));
    if (qs == null) { Runtime.getRuntime().halt(1); }
    log.println("CHECK its size " + qs.getWidth() + "x" + qs.getHeight() + " inside 1440x875: " + (qs.getWidth() <= 1440 && qs.getHeight() <= 875));
    String before = prefs(gm);
    log.println("CHECK experience shown first: " + ccue.setup.Profile.class.getName() + " " + new QuickSetupCcn(m).current().get("experience") + "/" + new QuickSetupCcn(m).current().get("earlier") + ", pieces " + gm.getPrefs().getValue("ccnue.PIECES"));
    final JDialog d = qs; int n = 0;
    OnlineCheck.shot(out + "/qs_00.png");
    while (n < 20) {
      JButton next = (JButton) ccue.ui.QuickSetup.named(d.getContentPane(), "setup.next");
      String text = next.getText();
      log.println("PAGE " + n + ": " + labels(d));
      if (!d.isVisible()) break;
      SwingUtilities.invokeAndWait(next::doClick); Thread.sleep(400); n++;
      if (!d.isVisible()) { log.println("CHECK closed with " + text); break; }
      OnlineCheck.shot(out + String.format("/qs_%02d.png", n));
    }
    Thread.sleep(2500);
    String after = prefs(gm);
    log.println("CHECK Next all the way changes nothing: " + before.equals(after) + (before.equals(after) ? "" : "\n  before " + before + "\n  after  " + after));
    log.println("CHECK the About page opened after: " + (m.frontCard != null && m.frontCard.isShowing()));
    log.println("CHECK About buttons: " + FrontDoorCheck.buttons(m.frontCard));
    OnlineCheck.shot(out + "/qs_about.png");
    // run it again from the About page and pick Clean board
    final JPanel about = m.frontCard;
    List<Component> all = new ArrayList<>(); OnlineCheck.walk(about, all);
    String again = ccue.setup.SetupStrings.t((k, x) -> ccnue.ui.I18n.t(k, x), "setup.aboutButton");
    for (Component c : all) if (c instanceof JButton && again.equals(((JButton) c).getText())) { JButton b = (JButton) c; SwingUtilities.invokeAndWait(b::doClick); }
    JDialog q2 = null; for (int i = 0; i < 20 && q2 == null; i++) { Thread.sleep(300); q2 = setup(); }
    log.println("CHECK Quick setup… opens it again: " + (q2 != null));
    final JDialog d2 = q2;
    boolean customClicked = false;
    for (int i = 0; i < 20; i++) {
      Component custom = ccue.ui.QuickSetup.named(d2.getContentPane(), "setup.look.CUSTOM");
      if (custom != null && custom.isShowing() && !customClicked) {   // the look page (core v0.101.0): Customise opens the five pages
        customClicked = true;
        log.println("CHECK look page: " + labels(d2));
        OnlineCheck.shot(out + "/qs_look.png");
        SwingUtilities.invokeAndWait(((AbstractButton) custom)::doClick); Thread.sleep(300);
      }
      Component clean = ccue.ui.QuickSetup.named(d2.getContentPane(), "setup.help.CLEAN");
      if (clean != null && clean.isShowing()) { SwingUtilities.invokeAndWait(((AbstractButton) clean)::doClick); Thread.sleep(300); OnlineCheck.shot(out + "/qs_clean.png"); }
      Component table = ccue.ui.QuickSetup.named(d2.getContentPane(), "setup.style.TABLE");
      if (table != null && table.isShowing() && !tableClicked) {   // At the board game's pace (core v0.45.0)
        tableClicked = true;
        Component admin = ccue.ui.QuickSetup.named(d2.getContentPane(), "setup.style.ADMIN");
        log.println("CHECK play styles: " + (admin == null ? null : ((AbstractButton) admin).getText().replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim()) + " / " + ((AbstractButton) table).getText().replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim());
        SwingUtilities.invokeAndWait(((AbstractButton) table)::doClick); Thread.sleep(300); OnlineCheck.shot(out + "/qs_table.png");
      }
      Component auto = ccue.ui.QuickSetup.named(d2.getContentPane(), "setup.automation.HANDS_ON");
      if (auto != null && auto.isShowing()) log.println("CHECK the levels page is shown (it should be skipped at the board game's pace)");
      Component solo = ccue.ui.QuickSetup.named(d2.getContentPane(), "setup.opponent.SOLO");
      if (solo != null && solo.isShowing()) {   // Myself, both sides, then Power of Three (core v0.42.0)
        SwingUtilities.invokeAndWait(((AbstractButton) solo)::doClick); Thread.sleep(300);
        Component po3 = ccue.ui.QuickSetup.named(d2.getContentPane(), "setup.solo.POWER_OF_THREE");
        Component cdg = ccue.ui.QuickSetup.named(d2.getContentPane(), "setup.solo.CDG");
        log.println("CHECK solo play offered: Power of Three " + (po3 != null && po3.isShowing()) + ", CDG " + (cdg != null && cdg.isShowing()));
        if (po3 != null) SwingUtilities.invokeAndWait(((AbstractButton) po3)::doClick);
        Thread.sleep(300); OnlineCheck.shot(out + "/qs_solo.png");
      }
      JButton next = (JButton) ccue.ui.QuickSetup.named(d2.getContentPane(), "setup.next");
      if (!d2.isVisible()) break;
      if (ccue.ui.QuickSetup.named(d2.getContentPane(), "setup.summary.help") != null && ccue.ui.QuickSetup.named(d2.getContentPane(), "setup.summary.help").isShowing()) OnlineCheck.shot(out + "/qs_summary_clean.png");
      SwingUtilities.invokeAndWait(next::doClick); Thread.sleep(400);
    }
    Thread.sleep(2500);
    log.println("CHECK Clean board applied: hover " + gm.getPrefs().getValue("ccnue.HOVER_PIECES") + ", order hints " + gm.getPrefs().getValue("ccnue.ORDER_HINTS") + ", stored " + gm.getPrefs().getValue("ccnue.QUICK_SETUP"));
    log.println("CHECK board game's pace applied: TABLE_PACE " + gm.getPrefs().getValue("ccnue.TABLE_PACE") + ", drag " + gm.getPrefs().getValue("ccnue.DRAG_MOVE") + ", dice preview " + gm.getPrefs().getValue("ccnue.DICE_PREVIEW") + ", dice " + gm.getPrefs().getValue("ccnue.DICE_MODE_52") + ", double-click " + gm.getPrefs().getValue("ccnue.DOUBLE_CLICK") + ", auto discard " + gm.getPrefs().getValue("ccnue.SOLO_AUTO_DISCARD") + ", noCounts " + ccnue.ui.GamePanel.noCounts() + ", read back " + new QuickSetupCcn(m).current().get("style") + "/" + new QuickSetupCcn(m).current().get("automation"));
    log.println("CHECK v4 style: " + gm.getPrefs().getValue("ccnue.STYLE_CODE"));
    log.println("CHECK v4 applied: pieces " + gm.getPrefs().getValue("ccnue.PIECES") + ", double-click " + gm.getPrefs().getValue("ccnue.DOUBLE_CLICK") + ", tour " + gm.getPrefs().getValue("ccnue.TOUR_MODE"));
    log.println("CHECK solo play applied: " + gm.getPrefs().getValue("ccnue.DEFAULT_SOLO_MODE") + ", side " + gm.getPrefs().getValue("ccnue.DEFAULT_SIDE"));
    log.println("CHECK name in games: " + CCNUEModule.localName());
    // Like the v4 module (core v0.101.0; Mark, 19 Dec 2026): one answer gives the v4 style and its settings
    gm.getPrefs().setValue("ccnue.STYLE_CODE", "NEW");
    List<Component> all3 = new ArrayList<>(); OnlineCheck.walk(m.frontCard, all3);
    for (Component c : all3) if (c instanceof JButton && again.equals(((JButton) c).getText())) { JButton b = (JButton) c; SwingUtilities.invokeAndWait(b::doClick); }
    JDialog q3 = null; for (int i = 0; i < 20 && q3 == null; i++) { Thread.sleep(300); q3 = setup(); }
    final JDialog d3 = q3; boolean v4Clicked = false;
    for (int i = 0; d3 != null && i < 20 && d3.isVisible(); i++) {
      Component v4 = ccue.ui.QuickSetup.named(d3.getContentPane(), "setup.look.V4");
      if (v4 != null && v4.isShowing() && !v4Clicked) { v4Clicked = true; SwingUtilities.invokeAndWait(((AbstractButton) v4)::doClick); Thread.sleep(300); OnlineCheck.shot(out + "/qs_look_v4.png"); log.println("CHECK v4 look page: " + labels(d3)); }
      if (ccue.ui.QuickSetup.named(d3.getContentPane(), "setup.summary.look") != null) OnlineCheck.shot(out + "/qs_summary_v4.png");
      JButton next = (JButton) ccue.ui.QuickSetup.named(d3.getContentPane(), "setup.next");
      SwingUtilities.invokeAndWait(next::doClick); Thread.sleep(400);
    }
    Thread.sleep(2500);
    log.println("CHECK Like the v4 module applied: clicked " + v4Clicked + ", style " + gm.getPrefs().getValue("ccnue.STYLE_CODE") + ", pieces " + gm.getPrefs().getValue("ccnue.PIECES") + ", TABLE_PACE " + gm.getPrefs().getValue("ccnue.TABLE_PACE") + ", dice " + gm.getPrefs().getValue("ccnue.DICE_ANIMATION_2") + ", read back " + new QuickSetupCcn(m).current().get("style") + "/" + new QuickSetupCcn(m).current().get("automation") + "/" + new QuickSetupCcn(m).current().get("help") + "/" + new QuickSetupCcn(m).current().get("show"));
    log.println("DONE"); Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
  static JDialog setup() {
    for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible() && ((JDialog) w).getContentPane() instanceof ccue.ui.QuickSetup) return (JDialog) w;
    return null;
  }
  static String labels(JDialog d) {
    List<Component> all = new ArrayList<>(); OnlineCheck.walk(d.getContentPane(), all); StringBuilder b = new StringBuilder();
    for (Component c : all) if (c.isShowing()) { if (c instanceof JLabel && ((JLabel) c).getText() != null && !((JLabel) c).getText().isEmpty()) b.append(((JLabel) c).getText().replaceAll("<[^>]+>", "")).append(" | "); else if (c instanceof AbstractButton) b.append('[').append(((AbstractButton) c).getText()).append("] "); }
    return b.toString();
  }
  /** Every ccnue preference but the Quick setup's own record. */
  static String prefs(GameModule gm) {
    TreeMap<String, String> v = new TreeMap<>();
    List<String> keys = new ArrayList<>(Arrays.asList("ccnue.TOUR_MODE", "ccnue.SHOW_INTRO", "ccnue.DOUBLE_CLICK", "ccnue.HOVER_PIECES", "ccnue.DICE_ANIMATION_2", "ccnue.PIECES", "ccnue.DEFAULT_SIDE", "ccnue.DEFAULT_OPPONENT", "ccnue.DEFAULT_WHERE", "ccnue.DICE_MODE_52"));
    for (ccnue.ui.ViewOptions.Opt o : ccnue.ui.ViewOptions.Opt.values()) keys.add(QuickSetupCcn.key(o));
    for (String k : keys) v.put(k, String.valueOf(gm.getPrefs().getValue(k)));
    return v.toString();
  }
}

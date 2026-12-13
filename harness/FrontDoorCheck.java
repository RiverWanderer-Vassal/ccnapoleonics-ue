// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The Start Screen and About (cc-ue-core standards, "The Start Screen and About"; Mark, 26 Nov 2026). At start-up the
 * Start Screen is a page in the module's window (no dialog); its verbs are Browse scenarios (the default), Join a game,
 * Open a file, Report a game and Learn, with Quick setup…, About… and Quit; Browse scenarios shows the browser, whose
 * ‹ Start Screen goes back; the toolbar's Start Screen shows it in a game with Back to the game and the start verbs
 * greyed; About is a small dialog with Credits, Find a copy, Licence, Privacy and Close; Report a game opens its dialog.
 *   xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.vassal.FrontDoorCheck <vmod> <out>
 */
public final class FrontDoorCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1];
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/frontdoor.log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().setSize(1440, 875));
    // a new install starts with the Quick setup (in the window): Skip setup goes on to the Start Screen
    for (int i = 0; i < 60; i++) { JButton[] sk = new JButton[1]; SwingUtilities.invokeAndWait(() -> { for (java.awt.Window w : java.awt.Window.getWindows()) if (w.isShowing() && sk[0] == null) sk[0] = find(w, ccnue.ui.I18n.t("setup.skip")); });
      if (sk[0] != null && sk[0].isShowing()) { OnlineCheck.shot(out + "/quick_setup.png"); SwingUtilities.invokeAndWait(sk[0]::doClick); log.println("CHECK Quick setup first, skipped"); break; } Thread.sleep(500); }
    for (int i = 0; i < 40 && !(m.frontCard != null && m.frontCard.isShowing()); i++) Thread.sleep(500);
    log.println("CHECK the Start Screen is showing in the module's window: " + (m.frontCard != null && m.frontCard.isShowing()));
    log.println("CHECK no dialog for it: " + dialogs());
    log.println("CHECK its buttons: " + buttons(m.frontCard) + "; default " + def(gm));
    OnlineCheck.shot(out + "/start_screen.png");
    // a new player (new look, no battle against Bernabot finished): Start here first, and the default (FirstBattle)
    JButton here = find(m.frontCard, ccnue.ui.I18n.t("ui.first.button"));
    if (here != null) {
      log.println("CHECK Start here is the default: " + (gm.getPlayerWindow().getRootPane().getDefaultButton() == here));
      SwingUtilities.invokeAndWait(here::doClick); Thread.sleep(1500);
      javax.swing.JDialog fb = null;
      for (java.awt.Window w : java.awt.Window.getWindows()) if (w instanceof javax.swing.JDialog && w.isShowing() && ccnue.ui.I18n.t("ui.first.title").equals(((javax.swing.JDialog) w).getTitle())) fb = (javax.swing.JDialog) w;
      log.println("CHECK Start here opens its window: " + (fb != null));
      OnlineCheck.shot(out + "/start_here.png");
      JButton cor = null;
      if (fb != null) for (java.awt.Component c : all(fb.getContentPane())) if (c instanceof JButton && "first.play.B004".equals(c.getName())) cor = (JButton) c;
      if (cor != null) { JButton cb = cor; SwingUtilities.invokeAndWait(cb::doClick); Thread.sleep(2500); }
      log.println("CHECK a starter opens the browser: " + browserShowing(m));
      OnlineCheck.shot(out + "/start_here_browser.png");
      JButton bk = find(m.holder, ccue.ui.StartStrings.t((k, x) -> ccnue.ui.I18n.t(k, x), "start.back"));
      if (bk != null) { SwingUtilities.invokeAndWait(bk::doClick); Thread.sleep(1500); }
    }
    SwingUtilities.invokeAndWait(() -> find(m.frontCard, ccnue.ui.I18n.t("ui.intro.newGame")).doClick()); Thread.sleep(2500);
    log.println("CHECK Browse scenarios: browser showing " + browserShowing(m) + ", Start Screen showing " + m.frontCard.isShowing() + ", default now " + def(gm));
    JButton back = find(m.holder, ccue.ui.StartStrings.t((k, x) -> ccnue.ui.I18n.t(k, x), "start.back"));
    log.println("CHECK the browser's ‹ Start Screen: " + (back != null && back.isShowing()));
    OnlineCheck.shot(out + "/start_browser.png");
    SwingUtilities.invokeAndWait(back::doClick); Thread.sleep(1500);
    log.println("CHECK ‹ Start Screen goes back: " + m.frontCard.isShowing());
    SwingUtilities.invokeAndWait(() -> find(m.frontCard, ccnue.ui.I18n.t("ui.intro.newGame")).doClick()); Thread.sleep(1500);
    log.println("CHECK and Browse again: " + browserShowing(m));
    // a game in progress, then the toolbar's Start Screen: Back to the game first, the start verbs greyed
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class); s.setAccessible(true);
      java.lang.reflect.Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
      for (Object k : ((Map<?, ?>) sm.invoke(null)).keySet()) if (String.valueOf(k).startsWith("Rolica (French First")) key = String.valueOf(k);
      s.invoke(m, key); m.claimSide("Both sides (hot-seat)"); } catch (Exception e) { e.printStackTrace(log); } });
    Thread.sleep(2000);
    JButton tb = find(gm.getToolBar(), ccue.ui.StartStrings.t((k, x) -> ccnue.ui.I18n.t(k, x), "start.toolbar"));
    log.println("CHECK the toolbar's Start Screen button: " + (tb != null) + (tb == null ? "" : ", first: " + (gm.getToolBar().getComponentIndex(tb) == 0)));
    SwingUtilities.invokeAndWait(tb::doClick); Thread.sleep(1500);
    log.println("CHECK in a game: " + buttons(m.frontCard) + "; default " + def(gm));
    OnlineCheck.shot(out + "/start_ingame.png");
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().getRootPane().getDefaultButton().doClick()); Thread.sleep(1000);
    log.println("CHECK Back to the game: game showing " + (m.panel != null && m.panel.isShowing()) + ", Enter's default cleared " + (gm.getPlayerWindow().getRootPane().getDefaultButton() == null));
    // About
    SwingUtilities.invokeAndWait(m::showAbout); Thread.sleep(1500);
    JDialog about = lastDialog();
    log.println("CHECK About: " + buttons(about));
    OnlineCheck.shot(out + "/about.png");
    if (about != null) SwingUtilities.invokeAndWait(about::dispose);
    // Report a game
    SwingUtilities.invokeAndWait(() -> m.showReportDialog(null)); Thread.sleep(1500);
    JDialog rep = lastDialog();
    log.println("CHECK Report a game: " + buttons(rep));
    OnlineCheck.shot(out + "/report.png");
    if (rep != null) SwingUtilities.invokeAndWait(rep::dispose);
    // Help › Update this module… (offline here: says so)
    SwingUtilities.invokeAndWait(m::showUpdate); Thread.sleep(4000);
    JDialog up = lastDialog();
    log.println("CHECK Update this module: " + (up == null ? "none" : up.getTitle()) + " " + buttons(up));
    OnlineCheck.shot(out + "/update.png");
    log.println("DONE"); Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
  static String def(GameModule gm) { JButton d = gm.getPlayerWindow().getRootPane().getDefaultButton(); return d == null ? "none" : d.getText(); }
  static String dialogs() { StringBuilder b = new StringBuilder(); for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible()) b.append('[').append(((JDialog) w).getTitle()).append(']'); return b.length() == 0 ? "none" : b.toString(); }
  static JDialog lastDialog() { JDialog d = null; for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible()) d = (JDialog) w; return d; }
  static java.util.List<java.awt.Component> all(Container c) {
    java.util.List<java.awt.Component> l = new java.util.ArrayList<>();
    for (java.awt.Component k : c.getComponents()) { l.add(k); if (k instanceof Container) l.addAll(all((Container) k)); }
    return l;
  }
  static JButton find(Container c, String text) {
    List<Component> all = new ArrayList<>(); OnlineCheck.walk(c, all);
    for (Component x : all) if (x instanceof JButton && text.equals(((JButton) x).getText())) return (JButton) x;
    return null;
  }
  static boolean browserShowing(CCNUEModule m) {
    List<Component> all = new ArrayList<>(); OnlineCheck.walk(m.holder, all);
    for (Component c : all) if (c instanceof ccnue.ui.ScenarioBrowser && c.isShowing()) return true;
    return false;
  }
  static String buttons(Container d) {
    if (d == null) return "none";
    if (d instanceof JDialog) d = ((JDialog) d).getContentPane();
    List<Component> all = new ArrayList<>(); OnlineCheck.walk(d, all); StringBuilder b = new StringBuilder();
    for (Component c : all) if (c instanceof JButton && c.isVisible() && !((JButton) c).getText().isEmpty())
      b.append('[').append(((JButton) c).getText().replaceAll("<[^>]+>", "")).append(ccue.ui.FrontDoor.suppressed((JButton) c) ? " (greyed)" : "").append(']');
    return b.toString();
  }
}

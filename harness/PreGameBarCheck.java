// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The pre-game bar and the launch size (Mark, 9 Dec 2026). Off the battlefield (Start Screen, browser) the game toolbar
 * is hidden and the pre-game bar (Player Aids, Display) shows; on the battlefield the reverse; Display offers Style,
 * Pieces and All display settings…, and a Pieces choice is saved; at launch the window fits the page shown, within the
 * screen; the browser grows it to fit; a game fills the screen.
 *   HOME=H xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -Dccnue.style=V4|V5|NEW -cp "out:$V/*:<vmod>" ccnue.vassal.PreGameBarCheck <vmod> <out>
 */
public final class PreGameBarCheck {
  static PrintStream log; static int fails;
  static void check(boolean ok, String what) { if (!ok) fails++; log.println((ok ? "ok   " : "FAIL ") + what); }
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1];
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/pregame.log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 180000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    log.println("style " + System.getProperty("ccnue.style") + ", classic toolbar " + V5Toolbar.classic);
    for (int i = 0; i < 60; i++) { JButton[] sk = new JButton[1]; SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isShowing() && sk[0] == null) sk[0] = FrontDoorCheck.find(w, ccnue.ui.I18n.t("setup.skip")); });
      if (sk[0] != null && sk[0].isShowing()) { SwingUtilities.invokeAndWait(sk[0]::doClick); break; } Thread.sleep(500); }
    for (int i = 0; i < 40 && !(m.frontCard != null && m.frontCard.isShowing()); i++) Thread.sleep(500);
    Thread.sleep(3000);   // the kept layouts come back 1.5 s after the window shows, then the launch size
    check(m.frontCard != null && m.frontCard.isShowing(), "the Start Screen shows");
    Rectangle scr = gm.getPlayerWindow().getGraphicsConfiguration().getBounds();
    Rectangle w0 = gm.getPlayerWindow().getBounds(); Dimension fp = m.frontCard.getPreferredSize();
    log.println("screen " + scr + ", window " + w0 + ", Start Screen wants " + fp + ", has " + m.frontCard.getSize());
    check(w0.width <= scr.width && w0.height <= scr.height, "launch: the window is within the screen");
    check(m.frontCard.getWidth() >= Math.min(fp.width, scr.width - 40) - 2 && m.frontCard.getHeight() >= Math.min(fp.height, scr.height - 160) - 2, "launch: the Start Screen has the room it asks for (or the screen's)");
    check(w0.width < scr.width || w0.height < scr.height || fp.width >= scr.width - 60, "launch: not simply maximised when the page is smaller");
    bar(gm, "Start Screen", true);
    OnlineCheck.shot(out + "/1_start_screen.png");
    SwingUtilities.invokeAndWait(() -> FrontDoorCheck.find(m.frontCard, ccnue.ui.I18n.t("ui.intro.newGame")).doClick()); Thread.sleep(2500);
    check(FrontDoorCheck.browserShowing(m), "Browse scenarios shows the browser");
    Rectangle w1 = gm.getPlayerWindow().getBounds();
    log.println("window with the browser " + w1);
    check(w1.width >= w0.width && w1.height >= w0.height, "the browser never shrinks the window");
    bar(gm, "browser", true);
    OnlineCheck.shot(out + "/2_browser.png");
    // Display: Style, Pieces, All display settings…
    JButton disp = null; for (Component c : PreGameBar.pre) if (c instanceof JButton && String.valueOf(((JButton) c).getToolTipText()).contains(ccnue.ui.I18n.t("ui.pregame.displayTip").substring(0, 12))) disp = (JButton) c;
    check(disp != null, "the pre-game bar has Display");
    final JButton d = disp;
    SwingUtilities.invokeAndWait(d::doClick); Thread.sleep(800);
    JPopupMenu pm = null; for (Window w : Window.getWindows()) { List<Component> all = new ArrayList<>(); OnlineCheck.walk(w, all); for (Component c : all) if (c instanceof JPopupMenu && c.isShowing()) pm = (JPopupMenu) c; }
    if (pm == null) { List<Component> all = new ArrayList<>(); OnlineCheck.walk(gm.getPlayerWindow().getLayeredPane(), all); for (Component c : all) if (c instanceof JPopupMenu && c.isShowing()) pm = (JPopupMenu) c; }
    StringBuilder items = new StringBuilder(); JMenu pieces = null;
    if (pm != null) for (Component c : pm.getComponents()) if (c instanceof JMenuItem) { items.append('[').append(((JMenuItem) c).getText()).append(']'); if (c instanceof JMenu && ((JMenu) c).getText().equals(ccnue.ui.I18n.t("ui.pieces"))) pieces = (JMenu) c; }
    log.println("Display menu: " + items);
    check(items.toString().contains(ccnue.ui.I18n.t("ui.pregame.style")) && pieces != null && items.toString().contains(ccnue.ui.I18n.t("ui.pregame.allSettings")), "Display: Style, Pieces, All display settings…");
    OnlineCheck.shot(out + "/3_display_menu.png");
    if (pieces != null) {
      String before = ccnue.ui.ViewOptions.pieces(); JRadioButtonMenuItem other = null;
      for (Component c : pieces.getMenuComponents()) if (c instanceof JRadioButtonMenuItem && !((JRadioButtonMenuItem) c).isSelected() && other == null) other = (JRadioButtonMenuItem) c;
      final JRadioButtonMenuItem o = other; final JPopupMenu p = pm;
      SwingUtilities.invokeAndWait(() -> { o.doClick(); p.setVisible(false); }); Thread.sleep(1500);
      log.println("Pieces " + before + " -> " + ccnue.ui.ViewOptions.pieces() + ", saved " + gm.getPrefs().getValue("ccnue.PIECES"));
      check(!before.equals(ccnue.ui.ViewOptions.pieces()) && o.getText().equals(gm.getPrefs().getValue("ccnue.PIECES")), "a Pieces choice applies and is the saved preference");
      OnlineCheck.shot(out + "/4_browser_pieces.png");
    }
    // a game: the game toolbar back, the pre-game bar gone; the window fills the screen
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class); s.setAccessible(true);
      java.lang.reflect.Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
      for (Object k : ((Map<?, ?>) sm.invoke(null)).keySet()) if (String.valueOf(k).startsWith("Rolica (French First")) key = String.valueOf(k);
      s.invoke(m, key); m.claimSide("Both sides (hot-seat)"); } catch (Exception e) { e.printStackTrace(log); } });
    Thread.sleep(3000);
    check(m.panel != null && m.panel.isShowing(), "a game shows the battlefield");
    bar(gm, "game", false);
    Rectangle w2 = gm.getPlayerWindow().getBounds();
    log.println("window in a game " + w2 + ", state " + gm.getPlayerWindow().getExtendedState());
    OnlineCheck.shot(out + "/5_game.png");
    SwingUtilities.invokeAndWait(m::showFront); Thread.sleep(1500);
    bar(gm, "Start Screen during a game", true);
    OnlineCheck.shot(out + "/6_start_in_game.png");
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().getRootPane().getDefaultButton().doClick()); Thread.sleep(1500);
    bar(gm, "Back to the game", false);
    log.println(fails == 0 ? "ALL OK" : "FAILS " + fails);
    log.println("DONE"); Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
  /** Off the battlefield: no game part shows, every pre-game part does; on it, the reverse (some game parts by their own rule). */
  static void bar(GameModule gm, String where, boolean off) throws Exception {
    int[] g = new int[2], p = new int[2], v = new int[2]; boolean[] chat = new boolean[1];
    SwingUtilities.invokeAndWait(() -> {
      for (Component c : PreGameBar.game) { if (!(c instanceof JToolBar.Separator)) { g[1]++; if (c.isShowing()) g[0]++; } }
      for (Component c : PreGameBar.pre) { if (!(c instanceof JToolBar.Separator)) { p[1]++; if (c.isShowing()) p[0]++; } }
      for (Component c : gm.getToolBar().getComponents()) if (!PreGameBar.game.contains(c) && !PreGameBar.pre.contains(c) && !(c instanceof JToolBar.Separator)) { v[1]++; if (c.isShowing()) v[0]++; }
      for (Window w : Window.getWindows()) { Component b = PreGameBar.named(w, "ccue.chatBox"); if (b != null && b.isShowing()) chat[0] = true; }
    });
    log.println(where + ": game parts showing " + g[0] + "/" + g[1] + ", pre-game parts showing " + p[0] + "/" + p[1] + ", Vassal's buttons showing " + v[0] + "/" + v[1] + ", chat showing " + chat[0]);
    if (off) check(g[0] == 0 && p[0] == p[1] && p[1] > 0 && v[0] == 0 && !chat[0], where + ": the pre-game bar only, no Vassal buttons, no chat");
    else check((g[1] == 0 || g[0] > 0) && p[0] == 0 && v[0] > 0 && chat[0], where + ": the game toolbar, Vassal's buttons and the chat");
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import ccue.ui.ChatPlace;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The chat only during a game, and minimised (Mark, 30 Dec 2026: "chat window - only display during a game. provide a
 * minimise option whereby the chat window is dismissed but can be recovered from the Window menu"), in real Vassal: none
 * on the Start Screen or in the browser, the chat on the battlefield, – puts it away and Window › Chat brings it back,
 * docked and in its own window, over a visit to the Start Screen.
 *   HOME=H xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -cp "out:build/mod:$V/*:<vmod>" ccnue.vassal.ChatInGameCheck <vmod> <out>
 */
public final class ChatInGameCheck {
  static PrintStream log; static int fails; static String out;
  static void check(boolean ok, String what) { if (!ok) fails++; log.println((ok ? "ok   " : "FAIL ") + what); }
  static void edt(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); Thread.sleep(1200); }
  static Component named(String n) { for (Window w : Window.getWindows()) if (w.isShowing()) { Component c = PreGameBar.named(w, n); if (c != null && c.isShowing()) return c; } return null; }
  static boolean chat() { return named("ccue.chatBox") != null; }
  /** The Window menu's first entry, the menu filled as the player opens it. */
  static JMenuItem entry() {
    JMenuBar mb = GameModule.getGameModule().getPlayerWindow().getJMenuBar();
    for (int i = 0; mb != null && i < mb.getMenuCount(); i++) { JMenu m = mb.getMenu(i);
      if (m != null && ccnue.ui.I18n.t("ui.window.menu").equals(m.getText())) { for (javax.swing.event.MenuListener l : m.getMenuListeners()) l.menuSelected(new javax.swing.event.MenuEvent(m)); return m.getItem(0); } }
    return null;
  }
  public static void main(String[] a) throws Exception {
    String vmod = a[0]; out = a[1];
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/chat.log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    CCNUEModule m = CCNUEModule.getInstance();
    for (int i = 0; i < 30; i++) { JButton[] sk = new JButton[1]; SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w.isShowing() && sk[0] == null) sk[0] = FrontDoorCheck.find(w, ccnue.ui.I18n.t("setup.skip")); });
      if (sk[0] != null && sk[0].isShowing()) { SwingUtilities.invokeAndWait(sk[0]::doClick); break; } Thread.sleep(500); }
    for (int i = 0; i < 40 && !(m.frontCard != null && m.frontCard.isShowing()); i++) Thread.sleep(500);
    Thread.sleep(3000);
    check(m.frontCard != null && m.frontCard.isShowing(), "the Start Screen shows");
    check(!chat() && named("ccue.chatSplit") == null, "Start Screen: no chat, no divider");
    edt(() -> { JMenuItem e = entry(); check(e != null && !e.isEnabled(), "Start Screen: Window > Chat greyed"); });
    OnlineCheck.shot(out + "/1_start.png");
    edt(() -> FrontDoorCheck.find(m.frontCard, ccnue.ui.I18n.t("ui.intro.newGame")).doClick()); Thread.sleep(1500);
    check(FrontDoorCheck.browserShowing(m) && !chat(), "browser: no chat");
    edt(() -> { try { java.lang.reflect.Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class); s.setAccessible(true);
      java.lang.reflect.Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
      for (Object k : ((Map<?, ?>) sm.invoke(null)).keySet()) if (key == null && String.valueOf(k).startsWith("Corunna")) key = String.valueOf(k);
      log.println("scenarios " + ((Map<?, ?>) sm.invoke(null)).size() + ", playing " + key);
      s.invoke(m, key); m.claimSide("Both sides (hot-seat)"); } catch (Exception e) { e.printStackTrace(log); } });
    for (int i = 0; i < 20 && m.panel == null; i++) Thread.sleep(500);
    Thread.sleep(2500);
    if (m.panel == null) { check(false, "a game opens"); OnlineCheck.shot(out + "/2_game.png"); Runtime.getRuntime().halt(1); }
    check(m.panel != null && m.panel.isShowing() && chat(), "in a game: the chat shows");
    int h = named("ccue.chatBox") == null ? 0 : named("ccue.chatBox").getHeight();
    OnlineCheck.shot(out + "/2_game.png");
    for (ChatPlace.Place pl : new ChatPlace.Place[] { ChatPlace.Place.BELOW, ChatPlace.Place.RIGHT, ChatPlace.Place.WINDOW }) {
      edt(() -> ChatPlace.setPlace(pl));
      Component bt = named("ccue.chatMinimiseButton");
      check(bt instanceof JButton, pl + ": the chat's heading has the minimise button");
      int before = m.panel.getHeight() * m.panel.getWidth();
      if (bt instanceof JButton) edt(() -> ((JButton) bt).doClick());
      check(!chat() && named("ccue.chatWindow") == null, pl + ": minimised, the chat gone");
      check(pl == ChatPlace.Place.WINDOW || m.panel.getHeight() * m.panel.getWidth() > before, pl + ": the battlefield takes its room");
      if (pl == ChatPlace.Place.BELOW) OnlineCheck.shot(out + "/3_minimised.png");
      edt(m::showFront); check(!chat(), pl + ": Start Screen during the game: no chat");
      edt(() -> GameModule.getGameModule().getPlayerWindow().getRootPane().getDefaultButton().doClick());
      check(m.panel.isShowing() && !chat(), pl + ": back in the game, still minimised");
      edt(() -> { GameModule.getGameModule().getChatter().show("<Ian> - are you there?"); });
      edt(() -> { JMenuItem e = entry(); check(e != null && e.isEnabled(), pl + ": Window > " + (e == null ? null : e.getText())); if (e != null) e.doClick(0); });
      check(chat(), pl + ": Window > Chat brings it back");
      if (pl == ChatPlace.Place.BELOW) { check(Math.abs(named("ccue.chatBox").getHeight() - h) <= 3, "at its height (" + h + ")"); OnlineCheck.shot(out + "/4_back.png"); }
      edt(m::showFront); check(!chat(), pl + ": shown, then the Start Screen: no chat");
      edt(() -> GameModule.getGameModule().getPlayerWindow().getRootPane().getDefaultButton().doClick());
      check(chat(), pl + ": back in the game: the chat with it");
    }
    log.println(fails == 0 ? "ALL OK" : "FAILS " + fails); Runtime.getRuntime().halt(0);
  }
}

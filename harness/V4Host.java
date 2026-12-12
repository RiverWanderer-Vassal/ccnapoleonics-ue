// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import java.awt.*;
import java.io.*;
import java.util.*;
import javax.swing.*;
import VASSAL.build.GameModule;
import VASSAL.chat.*;
import VASSAL.command.Command;

/**
 * Phase 2 room test, the v4 player's side: a plain v4 client on a private (local) server opens a room, loads a v4 log's
 * opening position, waits for UE's hidden v4 player (V4Room) to join and take the game, then plays every step of the
 * log to the room as a v4 player would. Usage (fresh home, under xvfb):
 *   java -Duser.home=<tmp> -cp "out:build/mod:$V/*" V4Host <v4 .vmod> <v4 log> <room> <host:port>
 */
public class V4Host {
  static AbstractButton find(Container c, String t) {
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton && t.equals(((AbstractButton) x).getText())) return (AbstractButton) x;
      if (x instanceof Container) { AbstractButton b = find((Container) x, t); if (b != null) return b; }
    }
    return null;
  }
  static JComboBox<?> combo(Container c) {
    for (Component x : c.getComponents()) { if (x instanceof JComboBox) return (JComboBox<?>) x; if (x instanceof Container) { JComboBox<?> b = combo((Container) x); if (b != null) return b; } }
    return null;
  }
  static void say(String s) { System.out.println("V4HOST " + s); System.out.flush(); }
  interface Job { Object run() throws Exception; }
  static Object edt(Job j) throws Exception {
    final Object[] r = { null }; final Exception[] e = { null };
    SwingUtilities.invokeAndWait(() -> { try { r[0] = j.run(); } catch (Exception x) { e[0] = x; } });
    if (e[0] != null) throw e[0]; return r[0];
  }
  static void fill(Container c, String pw) { for (Component x : c.getComponents()) { if (x instanceof JPasswordField && ((JPasswordField) x).getPassword().length == 0) SwingUtilities.invokeLater(() -> ((JPasswordField) x).setText(pw)); else if (x instanceof Container) fill((Container) x, pw); } }
  public static void main(String[] a) throws Exception {
    File prefs = new File(System.getProperty("user.home"), ".VASSAL/prefs"); prefs.mkdirs();
    Properties gp = new Properties(); gp.setProperty("welcomeWizard", "false"); gp.setProperty("RealName", "v4 tester"); gp.setProperty("Locale", "en");
    try (OutputStream o = new FileOutputStream(new File(prefs, "V_Global"))) { gp.store(o, null); }
    Thread pump = new Thread(() -> {
      while (true) {
        try { Thread.sleep(200);
          for (Window w : Window.getWindows()) {
            if (!w.isShowing() || !(w instanceof JDialog) || !((Dialog) w).isModal()) continue;
            Container c = ((JDialog) w).getContentPane(); System.out.println("dialog: " + ((JDialog) w).getTitle());
            JComboBox<?> cb = combo(c); fill(c, "v4host"); Thread.sleep(300);
            if (cb != null && find(c, "Finish") != null) { SwingUtilities.invokeLater(() -> { for (int i = 0; i < cb.getItemCount(); i++) if (String.valueOf(cb.getItemAt(i)).contains("French")) cb.setSelectedIndex(i); }); Thread.sleep(500); }
            for (String t : new String[] { "Finish", "No", "OK", "Ok", "Close", "Cancel" }) { AbstractButton b = find(c, t); if (b != null && b.isEnabled()) { SwingUtilities.invokeLater(() -> b.doClick(0)); break; } }
          }
        } catch (Throwable t) { }
      }
    }); pump.setDaemon(true); pump.start();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--standalone", "--load", a[0] }); } catch (Throwable e) { e.printStackTrace(); } }).start();
    for (int i = 0; i < 600 && (GameModule.getGameModule() == null || GameModule.getGameModule().getGameState() == null); i++) Thread.sleep(200);
    GameModule gm = GameModule.getGameModule(); Thread.sleep(4000);
    ChatServerConnection server = (ChatServerConnection) gm.getServer();
    Properties sp = new Properties(); sp.setProperty("type", "private"); sp.setProperty("nodeHost", a[3].split(":")[0]); sp.setProperty("nodePort", a[3].split(":")[1]);
    edt(() -> { ((HybridClient) server).setDelegate(ChatServerFactory.build(sp)); ((HybridClient) server).getDelegate().setConnected(true); return null; });
    for (int i = 0; i < 100 && !server.isConnected(); i++) Thread.sleep(200);
    say("connected " + server.isConnected());
    server.addPropertyChangeListener(ChatServerConnection.INCOMING_MSG, e -> { String m = String.valueOf(e.getNewValue()); say("heard " + m.substring(0, Math.min(90, m.length())).replace('\n', ' ').replace('\t', ' ')); });
    edt(() -> { server.setRoom(new SimpleRoom(a[2])); return null; });
    Thread.sleep(3000);
    say("room " + (server.getRoom() == null ? null : server.getRoom().getName()));
    File log = new File(a[1]);
    SwingUtilities.invokeLater(() -> gm.getGameState().loadGameInForeground(log));
    Thread.sleep(3000);
    for (int quiet = 0, i = 0; quiet < 25 && i < 900; i++) { Thread.sleep(200); boolean modal = false; for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof Dialog && ((Dialog) w).isModal()) modal = true; quiet = modal ? 0 : quiet + 1; }
    for (int i = 0; i < 600 && !gm.getGameState().isGameStarted(); i++) Thread.sleep(200);
    say("game started " + gm.getGameState().isGameStarted());
    say("game loaded; waiting for UE to join");
    for (int i = 0; i < 1500; i++) { Thread.sleep(200); Room r = server.getRoom(); if (r != null && r.getPlayerList().size() >= 2) break; }
    say("players " + server.getRoom().getPlayerList());
    for (int i = 0; i < 30; i++) { Thread.sleep(1000); final int k = i; edt(() -> { if (k % 5 == 0) { Command r = gm.getGameState().getRestoreCommand(); say("restore " + (r == null ? "null" : r.getClass().getSimpleName()) + " started " + gm.getGameState().isGameStarted() + " owner " + ((VASSAL.chat.node.NodeRoom) server.getRoom()).getOwningPlayer() + " me " + server.getUserInfo()); } return null; }); }
    File ready = new File(a[4]);   // UE's hidden player's own output: wait until it has the game
    for (int i = 0; i < 900; i++) { Thread.sleep(200); if (ready.exists() && new String(java.nio.file.Files.readAllBytes(ready.toPath())).contains("V4ROOM synched")) break; }
    say("UE has the game");
    Thread.sleep(2000);
    ccnue.legacy.VassalSave save = ccnue.legacy.VassalSave.read(log);
    String ua = System.getProperty("v4host.undoAt");   // a step to take back (regex on its text), the n-th such step, how many Undos
    java.util.regex.Pattern undoAt = ua == null ? null : java.util.regex.Pattern.compile(ua);
    int undoWhich = Integer.getInteger("v4host.undoWhich", 1), undoTimes = Integer.getInteger("v4host.undoTimes", 1), matched = 0;
    for (int i = 0; i < save.stepCount(); i++) {
      final String t = save.stepText(i);
      edt(() -> { Command c = ccnue.vassal.V4Live.unlog(gm.decode(t)); if (c != null && !c.isNull()) { c.execute(); gm.sendAndLog(c); } return null; });
      if (undoAt != null && undoAt.matcher(t).find() && ++matched == undoWhich) {   // the v4 player takes it back with Vassal's own Undo
        Thread.sleep(1500);
        for (int k = 0; k < undoTimes; k++) { edt(() -> { java.lang.reflect.Method u = VASSAL.build.module.BasicLogger.class.getDeclaredMethod("undo"); u.setAccessible(true); u.invoke(gm.getBasicLogger()); return null; }); say("undo " + (k + 1) + " after step " + i); Thread.sleep(2500); }
      }
      if (i % 100 == 0) { say("step " + i); Thread.sleep(300); }
    }
    say("done " + save.stepCount());
    Thread.sleep(15000);
    System.out.flush(); Runtime.getRuntime().halt(0);
  }
}

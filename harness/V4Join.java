// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import java.awt.*;
import java.io.*;
import java.util.*;
import javax.swing.*;
import VASSAL.build.GameModule;
import VASSAL.chat.*;
import VASSAL.counters.GamePiece;

/**
 * Live bridge test, the v4 player joining a room that UE's hidden player hosts (V4Room -Dv4room.host=<code>): a plain v4
 * client on a private (local) server waits for the room, joins it, takes the given side in v4's side wizard once the
 * game arrives, draws its opening hand with its hand window's own button and reports what both hands hold. Usage
 * (fresh home, under xvfb):
 *   java -Duser.home=<tmp> -cp "build/mod:$V/*" V4Join <v4 .vmod> <room> <host:port> <side> <cards>
 */
public class V4Join {
  static AbstractButton find(Container c, String t) {
    for (Component x : c.getComponents()) {
      if (x instanceof AbstractButton && t.equals(((AbstractButton) x).getText())) return (AbstractButton) x;
      if (x instanceof Container) { AbstractButton b = find((Container) x, t); if (b != null) return b; }
    }
    return null;
  }
  static java.util.List<Component> all(Container c) { java.util.List<Component> l = new ArrayList<>(); for (Component x : c.getComponents()) { l.add(x); if (x instanceof Container) l.addAll(all((Container) x)); } return l; }
  static JComboBox<?> combo(Container c) {
    for (Component x : c.getComponents()) { if (x instanceof JComboBox) return (JComboBox<?>) x; if (x instanceof Container) { JComboBox<?> b = combo((Container) x); if (b != null) return b; } }
    return null;
  }
  static void say(String s) { System.out.println("V4JOIN " + s); System.out.flush(); }
  interface Job { Object run() throws Exception; }
  static Object edt(Job j) throws Exception {
    final Object[] r = { null }; final Exception[] e = { null };
    SwingUtilities.invokeAndWait(() -> { try { r[0] = j.run(); } catch (Exception x) { e[0] = x; } });
    if (e[0] != null) throw e[0]; return r[0];
  }
  static void fill(Container c, String pw) { for (Component x : c.getComponents()) { if (x instanceof JPasswordField && ((JPasswordField) x).getPassword().length == 0) SwingUtilities.invokeLater(() -> ((JPasswordField) x).setText(pw)); else if (x instanceof Container) fill((Container) x, pw); } }
  static volatile boolean seated;
  static String text(Container c) { StringBuilder b = new StringBuilder(); for (Component x : c.getComponents()) { if (x instanceof JLabel) b.append(((JLabel) x).getText()).append(' '); else if (x instanceof javax.swing.text.JTextComponent && !(x instanceof JPasswordField)) b.append(((javax.swing.text.JTextComponent) x).getText()).append(' '); else if (x instanceof JOptionPane) b.append(((JOptionPane) x).getMessage()).append(' '); if (x instanceof Container) b.append(text((Container) x)); } return b.toString(); }
  public static void main(String[] a) throws Exception {
    String side = a[3]; int cards = Integer.parseInt(a[4]);
    File prefs = new File(System.getProperty("user.home"), ".VASSAL/prefs"); prefs.mkdirs();
    Properties gp = new Properties(); gp.setProperty("welcomeWizard", "false"); gp.setProperty("RealName", "v4 joiner"); gp.setProperty("SecretName", "v4joiner"); gp.setProperty("Locale", "en");
    try (OutputStream o = new FileOutputStream(new File(prefs, "V_Global"))) { gp.store(o, null); }
    Thread pump = new Thread(() -> {
      while (true) {
        try { Thread.sleep(200);
          for (Window w : Window.getWindows()) {
            if (!w.isShowing() || !(w instanceof JDialog) || !((Dialog) w).isModal()) continue;
            Container c = ((JDialog) w).getContentPane();
            JComboBox<?> cb = combo(c); fill(c, "v4joiner"); Thread.sleep(300);
            if (String.valueOf(((JDialog) w).getTitle()).contains("username")) { AbstractButton ok = find(c, "OK"); if (ok == null) ok = find(c, "Next >"); say("name dialog: " + text(c).replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim()); for (Component x : all(c)) if (x instanceof JTextField && !(x instanceof JPasswordField) && ((JTextField) x).getText().isEmpty()) SwingUtilities.invokeLater(() -> ((JTextField) x).setText("v4 joiner")); }
            if (cb != null && find(c, "Finish") != null) {
              StringBuilder items = new StringBuilder(); for (int i = 0; i < cb.getItemCount(); i++) items.append(cb.getItemAt(i)).append(" | ");
              say("wizard offers " + items);
              SwingUtilities.invokeLater(() -> { for (int i = 0; i < cb.getItemCount(); i++) if (String.valueOf(cb.getItemAt(i)).equals(side)) cb.setSelectedIndex(i); });
              Thread.sleep(500); seated = true;
            }
            for (String t : new String[] { "Finish", "No", "OK", "Ok", "Close", "Cancel" }) { AbstractButton b = find(c, t); if (b != null && b.isEnabled()) { say("dialog " + ((JDialog) w).getTitle() + ": " + t + " " + text(c).replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim()); SwingUtilities.invokeLater(() -> b.doClick(0)); break; } }
          }
        } catch (Throwable t) { }
      }
    }); pump.setDaemon(true); pump.start();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--standalone", "--load", a[0] }); } catch (Throwable e) { e.printStackTrace(); } }).start();
    for (int i = 0; i < 600 && (GameModule.getGameModule() == null || GameModule.getGameModule().getGameState() == null); i++) Thread.sleep(200);
    GameModule gm = GameModule.getGameModule(); Thread.sleep(4000);
    ChatServerConnection server = (ChatServerConnection) gm.getServer();
    Properties sp = new Properties(); sp.setProperty("type", "private"); sp.setProperty("nodeHost", a[2].split(":")[0]); sp.setProperty("nodePort", a[2].split(":")[1]);
    edt(() -> { ((HybridClient) server).setDelegate(ChatServerFactory.build(sp)); ((HybridClient) server).getDelegate().setConnected(true); return null; });
    for (int i = 0; i < 100 && !server.isConnected(); i++) Thread.sleep(200);
    say("connected " + server.isConnected());
    Room room = null;
    for (int i = 0; i < 1500 && room == null; i++) { Thread.sleep(200); Room[] rs = server.getAvailableRooms(); if (rs != null) for (Room r : rs) if (r.getName().equals(a[1]) && !(r instanceof VASSAL.chat.node.NodeRoom && ((VASSAL.chat.node.NodeRoom) r).isLocked())) room = r; if (i % 50 == 0 && rs != null) for (Room r : rs) if (r.getName().equals(a[1])) say("room seen, locked " + ((VASSAL.chat.node.NodeRoom) r).isLocked()); }
    if (room == null) { say("FAILED no room " + a[1]); Runtime.getRuntime().halt(1); }
    say("room owner " + (room instanceof VASSAL.chat.node.NodeRoom ? ((VASSAL.chat.node.NodeRoom) room).getOwner() : "?"));
    final Room join = room;
    edt(() -> { server.setRoom(join); return null; });
    for (int i = 0; i < 900 && !(gm.getGameState().isGameStarted() && seated); i++) Thread.sleep(200);
    say("game started " + gm.getGameState().isGameStarted() + " seated " + seated);
    Thread.sleep(5000);
    VASSAL.build.module.Map hand = null;
    for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) if ((side + " Hand").equals(m.getMapName())) hand = m;
    final VASSAL.build.module.Map h = hand;
    // the hand window's own button, as the v4 player presses it
    AbstractButton draw = h == null ? null : find(h.getToolBar(), "Draw Command Card x" + cards);
    say("roster " + java.util.Arrays.asList(gm.getComponentsOf(VASSAL.build.module.PlayerRoster.class).get(0).getPlayers()).stream().map(x -> x.playerName + "=" + x.getSide()).collect(java.util.stream.Collectors.toList()) + " my side " + VASSAL.build.module.PlayerRoster.getMySide());
    say("draw button " + (draw != null));
    if (draw != null) { final AbstractButton d = draw; edt(() -> { d.doClick(0); return null; }); }
    Thread.sleep(4000);
    for (String s : new String[] { "French", "Allies" }) {
      java.util.List<String> names = new ArrayList<>();
      for (VASSAL.build.module.Map m : VASSAL.build.module.Map.getMapList()) if ((s + " Hand").equals(m.getMapName())) for (GamePiece p : m.getAllPieces()) names.add(p.getName());
      say(s + " hand: " + names);
    }
    say("players " + server.getRoom().getPlayerList());
    Thread.sleep(Integer.getInteger("v4join.stay", 15) * 1000L);
    say("done");
    System.out.flush(); Runtime.getRuntime().halt(0);
  }
}

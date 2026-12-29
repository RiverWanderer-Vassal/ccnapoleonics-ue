// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Room;
import VASSAL.chat.SimpleRoom;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * #352: New game › Online and Join on a local VASSAL server, two clients (two JVMs). Run a server
 * (java -cp "$V/*" VASSAL.chat.node.Server -port 5050 -URL null), then the host and the joiner, each with its own
 * empty HOME (their own VASSAL settings; the player's own are never touched):
 *   xvfb-run -a java -Duser.home=H1 -cp "build/mod:$V/*:out" ccnue.vassal.OnlineCheck host <vmod> <out> 5050
 *   xvfb-run -a java -Duser.home=H2 -cp "build/mod:$V/*:out" ccnue.vassal.OnlineCheck join <vmod> <out> 5050
 * The host sets out Rolica and opens it online (OnlineTable.host); the joiner lists the rooms, finds the host's (named as
 * "Mark's Game - Roliça (French First Position)"), enters it, receives the game, and takes the free side. Each prints CHECK lines and its own screenshots.
 * Direct Connection (peer to peer, no server): roles dhost and djoin, <port> the host's listening port (the joiner
 * listens on port+1 and enters 127.0.0.1:<port> when asked for the host's address).
 */
public final class OnlineCheck {
  public static PrintStream log; public static String who = "x";
  /** Find an opponent (Mark, 28 Dec 2026): the battle offered to UE players beside a stand-in place that never fills;
   *  the joiner's arrival must withdraw the stand-in and leave the host in its room. */
  static OfferWindow offerShown;
  static void offer(CCNUEModule m) throws Exception {
    OfferWindow.extra.clear();
    OfferWindow.extra.add(() -> new OfferChannel() {
      public String id() { return "stub"; } public String name() { return "Stand-in"; }
      public boolean canPlay(ccnue.engine.Scenario s, int sd) { return true; }
      public void offer(ccnue.engine.Scenario s, int sd, Listener l) { log.println("OFFER stand-in offered"); l.opened(new Invitation(this, "stub")); }
      public void join(Invitation i, int sd, Listener l) { }
      public void withdraw() { log.println("CHECK OFFER stand-in withdrawn"); }
    });
    int seat = m.mySide() == ccue.engine.Side.TOP ? 1 : 0;
    SwingUtilities.invokeAndWait(() -> offerShown = OfferWindow.open(m.holder, m.game.scenario, seat));
    log.println("CHECK OFFER places: " + (offerShown == null ? null : offerShown.ticks.keySet().stream().map(ccue.vassal.OfferChannel::id).collect(java.util.stream.Collectors.toList())));
    new Thread(() -> {
      String last = null;
      for (int t = 0; t < 1500; t++) {
        try { Thread.sleep(200); } catch (InterruptedException e) { return; }
        OfferWindow o = offerShown; if (o == null) return;
        String now = "taken=" + (o.taken == null ? null : o.taken.id()) + " live=" + o.live.size() + " shown=" + o.win.isDisplayable() + " status=" + o.status.getText();
        if (!now.equals(last)) { log.println("OFFER " + now); last = now; }
        if (!o.win.isDisplayable()) return;
      }
    }).start();
  }
  public static void main(String[] a) throws Exception {
    String role = a[0], vmod = a[1], out = a[2]; int port = Integer.parseInt(a[3]);
    boolean direct = role.startsWith("d"); hostPort = port;
    who = role; new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/" + role + ".log"), true, "UTF-8");
    dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule();
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, role.endsWith("host") ? "Mark" : "Nick"); gm.getPlayerWindow().setSize(1440, 875); });
    // this client's own server: the local one (a test client's own setting, in its own HOME)
    SwingUtilities.invokeAndWait(() -> {
      Properties p = new Properties();
      if (direct) { p.setProperty("type", "peer2peer"); p.setProperty("listenPort", String.valueOf(role.equals("dhost") ? port : port + 1)); }
      else { p.setProperty("type", "private"); p.setProperty("nodeHost", "localhost"); p.setProperty("nodePort", String.valueOf(port)); }
      VASSAL.chat.ServerAddressBook.getInstance().setCurrentServer(p);
    });
    CCNUEModule m = CCNUEModule.getInstance();
    if (role.equals("dhost")) {
      setOut(gm, m);
      SwingUtilities.invokeAndWait(() -> OnlineTable.host(m.holder, m.game.scenario.name, () -> log.println("DIRECT runnable (unexpected)")));
      for (int i = 0; i < 40 && !OnlineTable.server().isConnected(); i++) Thread.sleep(500);
      Thread.sleep(3000);
      log.println("CHECK direct host listening: " + OnlineTable.server().isConnected() + " on port " + OnlineTable.myPort());
      shot(out + "/dhost_waiting.png");
      boolean seen = false;
      for (int i = 0; i < 120 && !seen; i++) { Thread.sleep(500); Room q = OnlineTable.server().getRoom(); if (q != null && q.getPlayerList().size() > 1) seen = true; }
      log.println("CHECK the joiner connected: " + seen);
      Thread.sleep(8000);
      log.println("CHECK seats: host " + m.currentChoice() + ", others " + m.takenChoices());
      shot(out + "/dhost_after.png");
    } else if (role.equals("djoin")) {
      Thread.sleep(10000);   // the host listening first
      SwingUtilities.invokeLater(m::joinOnline);
      for (int i = 0; i < 80 && m.game == null; i++) Thread.sleep(500);
      Thread.sleep(6000);
      log.println("CHECK the game came over the Direct Connection: " + (m.game != null) + (m.game == null ? "" : " (" + m.game.scenario.code + ", history " + m.game.historySize() + ")"));
      log.println("CHECK seats seen by the joiner: mine " + m.currentChoice() + " (roster side " + VASSAL.build.module.PlayerRoster.getMySide() + "), others " + m.takenChoices() + ", recorded " + m.seatNames);
      shot(out + "/djoin_after.png");
    } else if (role.equals("host")) {
      if (Boolean.getBoolean("stills")) stills(m, out);
      String openFile = System.getProperty("openFile");   // Open a file › Online: the room first, then the save opened in it
      String battle;
      if (openFile != null) {
        battle = System.getProperty("battle", "Friedland");
        SwingUtilities.invokeAndWait(() -> OnlineTable.host(m.holder, battle, () -> log.println("DIRECT (unexpected)"), () -> gm.getGameState().loadGameInBackground(new File(openFile))));
        for (int i = 0; i < 60 && (m.game == null || m.game.historySize() == 0); i++) Thread.sleep(500);
        log.println("CHECK the save opened in the room: " + (m.game != null) + (m.game == null ? "" : " (" + m.game.scenario.code + ", history " + m.game.historySize() + ")"));
      } else {
        setOut(gm, m); battle = m.game.scenario.name;
        if (Boolean.getBoolean("offer")) offer(m);   // Find an opponent: UE players and a stand-in place, through the screen
        else
        SwingUtilities.invokeAndWait(() -> OnlineTable.host(m.holder, m.game.scenario.name, () -> log.println("DIRECT (unexpected)")));
      }
      String want = OnlineTable.roomName(battle, OnlineTable.me(), java.util.Collections.emptySet());
      for (int i = 0; i < 60; i++) { Thread.sleep(500); Room r = OnlineTable.server().getRoom(); if (r != null && want.equals(r.getName())) break; }
      Room r = OnlineTable.server().getRoom();
      log.println("CHECK host in its room: " + (r != null && want.equals(r.getName())) + " (" + (r == null ? null : r.getName()) + ")");
      shot(out + "/host_waiting.png");
      boolean seen = false;
      for (int i = 0; i < 120 && !seen; i++) { Thread.sleep(500); Room q = OnlineTable.server().getRoom(); if (q != null) for (VASSAL.chat.Player p : q.getPlayerList()) if (!OnlineTable.me().equals(p.getName()) || q.getPlayerList().size() > 1) seen = true; }
      log.println("CHECK the joiner arrived in the room: " + seen);
      Thread.sleep(6000);
      log.println("CHECK seats: host " + m.currentChoice() + ", others " + m.takenChoices());
      if (Boolean.getBoolean("startAfter")) {   // the Guest at the table (0.1.224): the full module's host starts the game
        log.println("CHECK host (full module) can start: " + m.canStartGame() + ", guest " + CCNUEModule.guest());
        SwingUtilities.invokeAndWait(m::startGame);
        for (int i = 0; i < 60 && m.game.historySize() == 0; i++) Thread.sleep(500);
        log.println("CHECK host started the game: history " + m.game.historySize());
      }
      if (System.getProperty("saveTo") != null) { SwingUtilities.invokeAndWait(() -> { try { gm.getGameState().saveGame(new File(System.getProperty("saveTo"))); } catch (Exception e) { e.printStackTrace(log); } }); log.println("CHECK saved, seats recorded " + m.seatNames); }
      shot(out + "/host_after.png");
      if (Boolean.getBoolean("hostRejoin")) {   // the host's connection drops; Join again: back in its seat, no clash note
        for (int i = 0; i < 200 && !new File(out, "joined").exists(); i++) Thread.sleep(500);   // after the joiner's own rejoin
        SwingUtilities.invokeAndWait(() -> OnlineTable.server().setConnected(false)); Thread.sleep(4000);
        final Object before = m.game;
        SwingUtilities.invokeLater(m::joinOnline);
        for (int i = 0; i < 60 && m.game == before; i++) Thread.sleep(500);
        Thread.sleep(6000);
        log.println("CHECK host can start after rejoining: " + m.canStartGame() + " (game " + (m.game == null ? null : m.game.historySize()) + ")");
        log.println("CHECK host rejoined: room " + (OnlineTable.server().getRoom() == null ? null : OnlineTable.server().getRoom().getName()) + ", mine " + m.currentChoice() + " (roster side " + VASSAL.build.module.PlayerRoster.getMySide() + "), clash " + m.seatClash);
        shot(out + "/host_rejoined.png");
        new File(out, "stop").createNewFile();
      }
      // stay at the table while the joiner drops and rejoins and a watcher comes (until the joiner says stop)
      for (int i = 0; i < 400 && !new File(out, "stop").exists(); i++) Thread.sleep(500);
      Room q = OnlineTable.server().getRoom();
      log.println("CHECK at the end the room holds " + (q == null ? null : OnlineTable.names(q)) + "; host " + m.currentChoice() + ", others " + m.takenChoices());
    } else {
      Thread.sleep(8000);   // the host's room first
      if (role.equals("watch")) for (int i = 0; i < 300 && !new File(out, "joined").exists(); i++) Thread.sleep(500);   // after the rejoin
      final Room[] found = new Room[1];
      for (int i = 0; i < 60 && found[0] == null; i++) {
        SwingUtilities.invokeAndWait(() -> { ChatServerConnection s = OnlineTable.server(); if (!s.isConnected()) s.setConnected(true); });
        Thread.sleep(1000);
        SwingUtilities.invokeAndWait(() -> { for (Room r : OnlineTable.server().getAvailableRooms()) if (r.getName() != null && !OnlineTable.lobby(r)) found[0] = r; });
      }
      log.println("CHECK the host's room is listed: " + (found[0] != null) + " (" + (found[0] == null ? null : found[0].getName() + " " + OnlineTable.names(found[0])) + ")");
      if (found[0] == null) { Runtime.getRuntime().halt(1); }
      SwingUtilities.invokeLater(m::joinOnline);   // the module's own Join: its list, then the seat question
      for (int i = 0; i < 60 && m.game == null; i++) Thread.sleep(500);
      Thread.sleep(6000);
      log.println("CHECK the game came on joining: " + (m.game != null) + (m.game == null ? "" : " (" + m.game.scenario.code + ", history " + m.game.historySize() + ")"));
      log.println("CHECK seats seen by the joiner: mine " + m.currentChoice() + " (roster side " + VASSAL.build.module.PlayerRoster.getMySide() + "), others " + m.takenChoices() + ", recorded " + m.seatNames);
      log.println("CHECK the joiner can start the set-out game: " + m.canStartGame() + " (Guest Module " + CCNUEModule.guest() + ", set-up code " + (m.setup != null) + ")");
      if (Boolean.getBoolean("startAfter")) {   // the host starts it: the Guest receives the started game and its side
        for (int i = 0; i < 60 && (m.game == null || m.game.historySize() == 0); i++) Thread.sleep(500);
        log.println("CHECK the started game reached the joiner: history " + (m.game == null ? null : m.game.historySize()) + ", mine " + m.currentChoice() + ", my turn " + (m.game != null && m.game.decision() != null && m.game.decision().side == m.mySide()));
      }
      shot(out + "/" + role + "_after.png");
      if (role.equals("join")) {
        // Rejoin: the connection dropped, then Join again (own room first): the seat comes back with no question
        SwingUtilities.invokeAndWait(() -> OnlineTable.server().setConnected(false)); Thread.sleep(4000);
        log.println("CHECK disconnected: " + !OnlineTable.server().isConnected());
        final Object before = m.game;
        SwingUtilities.invokeLater(m::joinOnline);
        for (int i = 0; i < 60 && m.game == before; i++) Thread.sleep(500);
        Thread.sleep(6000);
        Room q = OnlineTable.server().getRoom();
        log.println("CHECK rejoined: in " + (q == null ? null : q.getName()) + ", game resynchronised " + (m.game != before) + ", mine " + m.currentChoice() + " (roster side " + VASSAL.build.module.PlayerRoster.getMySide() + ")");
        shot(out + "/rejoin_after.png");
        new File(out, "joined").createNewFile();
        if (Boolean.getBoolean("stay")) for (int i = 0; i < 200 && !new File(out, "stop").exists(); i++) Thread.sleep(500);   // at the table while the host rejoins
      } else {
        log.println("CHECK a third player at a full table watches: " + (ccnue.ui.ScenarioBrowser.OBSERVER.equals(m.currentChoice()) + " (" + m.currentChoice() + ")"));
        new File(out, "stop").createNewFile();
      }
    }
    log.println("DONE"); Thread.sleep(1500); Runtime.getRuntime().halt(0);
  }
  static int hostPort;
  /** #352's stills at 1440x875: the front page, then the chooser with Where set to Online. */
  static void stills(CCNUEModule m, String out) throws Exception {
    SwingUtilities.invokeAndWait(() -> m.showAbout(true)); Thread.sleep(2500);
    shot(out + "/still_1_front_page.png");
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && !((JDialog) x).isModal()) x.dispose(); });
    SwingUtilities.invokeAndWait(m::showStart); Thread.sleep(2500);
    SwingUtilities.invokeAndWait(() -> { List<Component> all = new ArrayList<>(); walk(m.holder, all);
      for (Component c : all) if (c instanceof ccnue.ui.ScenarioBrowser) try { java.lang.reflect.Field f = ccnue.ui.ScenarioBrowser.class.getDeclaredField("whereOnline"); f.setAccessible(true); ((AbstractButton) f.get(c)).doClick(); } catch (Exception e) { e.printStackTrace(log); } });
    Thread.sleep(1500);
    shot(out + "/still_2_where_online.png");
    if (Boolean.getBoolean("offer")) {   // Find an opponent chosen: the pill on its own line, the note under it, the button's words
      SwingUtilities.invokeAndWait(() -> { List<Component> all = new ArrayList<>(); walk(m.holder, all);
        for (Component c : all) if (c instanceof ccnue.ui.ScenarioBrowser) try { java.lang.reflect.Field f = ccnue.ui.ScenarioBrowser.class.getDeclaredField("whereOffer"); f.setAccessible(true);
          AbstractButton b = (AbstractButton) f.get(c); log.println("STILL offer pill visible " + b.isShowing() + " enabled " + b.isEnabled() + " width " + b.getWidth() + "/" + b.getPreferredSize().width); b.doClick(); } catch (Exception e) { e.printStackTrace(log); } });
      Thread.sleep(1500);
      shot(out + "/still_3_where_offer.png");
    }
  }
  /** Rolica set out here, the host on the French side. */
  public static void setOut(GameModule gm, CCNUEModule m) throws Exception {
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true)); idle();
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class); s.setAccessible(true);
      java.lang.reflect.Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
      for (Object k : ((Map<?, ?>) sm.invoke(null)).keySet()) { String n = java.text.Normalizer.normalize(String.valueOf(k), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", ""); if (n.startsWith("Rolica (French First")) key = String.valueOf(k); }
      if (key == null) log.println("SETUP no Rolica among " + ((Map<?, ?>) sm.invoke(null)).keySet());
      s.invoke(m, key); m.claimSide("French"); } catch (Exception e) { e.printStackTrace(log); } });
    idle();
  }
  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(200); } }
  static void shot(String f) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { JFrame w = GameModule.getGameModule().getPlayerWindow();
      BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics(); w.getRootPane().paint(g);
      for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible()) { Point p = x.getLocation(); Point q = w.getLocation(); Graphics2D g2 = (Graphics2D) g.create(); g2.translate(p.x - q.x, p.y - q.y); ((JDialog) x).getRootPane().paint(g2); g2.dispose(); }
      g.dispose(); ImageIO.write(im, "png", new File(f)); } catch (Exception e) { e.printStackTrace(log); } });
  }
  /** The welcome and side questions: names filled, the free side taken (French for the host, Allies for the joiner). */
  public static void dialogs() {
    Thread t = new Thread(() -> { while (true) { try { Thread.sleep(400);
      for (Window w : Window.getWindows()) if (w instanceof JDialog && w.isVisible() && ((JDialog) w).isModal()) { JDialog d = (JDialog) w;
        List<Component> all = new ArrayList<>(); walk(d.getContentPane(), all);
        StringBuilder sb = new StringBuilder(); for (Component c : all) { if (c instanceof JButton) sb.append('[').append(((JButton) c).getText()).append(']'); if (c instanceof JLabel) sb.append(((JLabel) c).getText()).append('|'); }
        log.println("DIALOG " + d.getTitle() + " " + sb);
        SwingUtilities.invokeLater(() -> {
          boolean addr = sb.toString().toLowerCase().contains("address") || sb.toString().contains("ui.direct.ask");
          for (Component c : all) { if (addr && c instanceof JTextField) ((JTextField) c).setText("127.0.0.1:" + hostPort); else if (c instanceof JPasswordField) ((JPasswordField) c).setText(System.getProperty("pw", who)); else if (c instanceof JTextField && ((JTextField) c).getText().isEmpty()) ((JTextField) c).setText(who.endsWith("host") ? "Mark" : "Nick"); }
          for (Component c : all) if (c instanceof JComboBox) { JComboBox<?> cb = (JComboBox<?>) c; for (int i = 0; i < cb.getItemCount(); i++) if (String.valueOf(cb.getItemAt(i)).matches("(?i).*allie.*")) cb.setSelectedIndex(i); }
          if ("no".equals(System.getProperty("answer")) && String.valueOf(d.getTitle()).matches("(?i)same password")) { for (Component c : all) if (c instanceof JButton && String.valueOf(((JButton) c).getText()).matches("(?i)no")) { ((JButton) c).doClick(); return; } }
          if (String.valueOf(d.getTitle()).matches("(?i)copies differ|ui.sync.reportTitle")) { for (Component c : all) if (c instanceof JButton && String.valueOf(((JButton) c).getText()).matches("(?i)no")) { ((JButton) c).doClick(); return; } }
          for (Component c : all) if (c instanceof JButton && String.valueOf(((JButton) c).getText()).matches("(?i)finish|ok|yes|no|accept|join|take a seat|ui.join.join")) { ((JButton) c).doClick(); return; }
          d.dispose();
        });
        Thread.sleep(700);
      } } catch (Throwable e) { } } });
    t.setDaemon(true); t.start();
  }
  public static void walk(Container c, List<Component> out) { for (Component k : c.getComponents()) { out.add(k); if (k instanceof Container) walk((Container) k, out); } }
}

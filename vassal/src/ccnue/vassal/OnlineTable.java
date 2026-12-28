// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import VASSAL.chat.ChatServerConnection;
import VASSAL.chat.Player;
import VASSAL.chat.Room;
import VASSAL.chat.SimpleRoom;
import VASSAL.build.module.ServerConnection;
import ccnue.ui.I18n;
import ccnue.ui.Tip;
import java.awt.*;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;

/**
 * Starting up online in one step (#352, Mark 14 Nov 2026: "starting up should take as few steps as joining"). New game ›
 * Where: Online connects to the server if need be, makes a room named for the game ({@link #roomName}) and puts the host
 * in it, then shows who is there. Join lists this module's rooms (the player's own first, for rejoining) and enters one:
 * VASSAL synchronises the game from the players already there, and the seat question follows (or Watch: an observer).
 * VASSAL's own settings are never changed: the connection is the one the player chose in VASSAL. On a Direct Connection
 * (peer to peer) there are no rooms: VASSAL's own server panel is shown instead, with a note.
 * Possibly core: no CCN types. Rooms are named "&lt;host&gt;'s Game - &lt;battle&gt;"; the server keeps each module's rooms
 * apart, so every room listed but VASSAL's lobby is a game of this module.
 */
final class OnlineTable {
  private OnlineTable() {}

  /** "&lt;host&gt;'s Game - &lt;battle&gt;" (Mark, 14 Nov 2026), with " (n)" after "Game", from 1, only when that name is
   *  already open on the server. The battle is the scenario's name without a date ("(Day 1)" and the like stay). */
  static String roomName(String battle, String host, java.util.Collection<String> taken) {
    String who = host.replace('/', ' ').trim(), what = battleName(battle);
    String name = who + "'s Game - " + what;
    for (int n = 1; taken.contains(name); n++) name = who + "'s Game (" + n + ") - " + what;
    return name;
  }
  static final String MONTHS = "January|February|March|April|May|June|July|August|September|October|November|December";
  /** The scenario's name without a date: "Sahagun - 21st December 1808" is "Sahagun"; a stray " - 26" goes too. */
  static String battleName(String scenario) {
    String b = scenario == null ? "" : scenario;
    b = b.replaceAll("\\s*[-\u2013,]?\\s*\\d{1,2}(st|nd|rd|th)?\\s+(" + MONTHS + ")\\s+\\d{4}", "");
    b = b.replaceAll("\\s*[-\u2013,]?\\s*(" + MONTHS + ")\\s+\\d{4}", "");
    b = b.replaceAll("\\s*[-\u2013,]?\\s*\\b1[78]\\d\\d\\b", "");
    b = b.replaceAll("\\s+[-\u2013]\\s+\\d{1,2}$", "");
    return b.replace('/', ' ').replaceAll("\\s+", " ").trim();
  }
  /** The names of the rooms open on the server now. */
  static java.util.Set<String> openRooms() {
    java.util.Set<String> t = new java.util.HashSet<>(); ChatServerConnection s = server();
    if (s != null) for (Room r : s.getAvailableRooms()) if (r != null && r.getName() != null) t.add(r.getName());
    return t;
  }
  /** VASSAL's own lobby (the main room), which is never a game. */
  static boolean lobby(Room r) {
    ChatServerConnection c = inner();
    if (c instanceof VASSAL.chat.node.NodeClient) return ((VASSAL.chat.node.NodeClient) c).isDefaultRoom(r);
    return ChatServerConnection.DEFAULT_ROOM_NAME.equals(r.getName());
  }
  /** A player's module version, from the status VASSAL sends with each player (#360), or null. */
  static String versionOf(Player p) {
    try { VASSAL.chat.PlayerStatus st = p.getStatus(); if (st instanceof VASSAL.chat.SimpleStatus) { String v = ((VASSAL.chat.SimpleStatus) st).getModuleVersion(); return v == null || v.isEmpty() ? null : v; } } catch (RuntimeException e) { }
    return null;
  }
  /** The version of the module the room's host (its owner, else its first player) is using. */
  static String hostVersion(Room r) {
    String owner = r instanceof VASSAL.chat.node.NodeRoom ? ((VASSAL.chat.node.NodeRoom) r).getOwner() : null;
    Player h = null; for (Player p : r.getPlayerList()) { if (h == null) h = p; if (p.getId().equals(owner)) h = p; }
    return h == null ? null : versionOf(h);
  }
  /** Leave the server (the browser's Disconnect, in the Main Room). */
  static void disconnect() { ChatServerConnection s = server(); if (s != null && s.isConnected()) s.setConnected(false); }
  /** Connected to a server and in its Main Room (#355). */
  static boolean inMainRoom() {
    ChatServerConnection s = server(); if (s == null || !s.isConnected() || direct()) return false;
    Room r = s.getRoom(); return r != null && lobby(r);
  }
  /** One of this player's rooms (listed first, to rejoin). */
  static boolean mine(Room r) {
    if (r.getName().startsWith(me() + "'s Game")) return true;
    for (Player p : r.getPlayerList()) if (me().equals(p.getName())) return true;
    return false;
  }
  static ChatServerConnection server() {
    ServerConnection s = GameModule.getGameModule().getServer();
    return s instanceof ChatServerConnection ? (ChatServerConnection) s : null;
  }
  /** Peer to peer (VASSAL's Direct Connection): no rooms to list or make. */
  static boolean direct() {
    ChatServerConnection s = server();
    if (s instanceof VASSAL.chat.HybridClient) s = ((VASSAL.chat.HybridClient) s).getDelegate();
    return s != null && s.getClass().getName().contains("peer2peer");
  }
  static String me() { return CCNUEModule.localName(); }   // the name to show in games (Quick setup)

  /** Connect if need be, then run next on the display thread (or report why not). */
  static void connected(Component owner, Runnable next) {
    ChatServerConnection s = server();
    if (s == null) { JOptionPane.showMessageDialog(owner, I18n.t("ui.online.noServer"), I18n.t("ui.online.title"), JOptionPane.WARNING_MESSAGE); return; }
    if (s.isConnected()) { next.run(); return; }
    if (ccue.ui.OneWindow.front("ccn.online.connect")) return;   // already connecting
    JDialog wait = new JDialog(SwingUtilities.getWindowAncestor(owner), I18n.t("ui.online.title"), Dialog.ModalityType.MODELESS);
    JLabel l = new JLabel(I18n.t("ui.online.connecting")); l.setBorder(BorderFactory.createEmptyBorder(16, 22, 16, 22));
    wait.setContentPane(l); wait.pack(); wait.setLocationRelativeTo(owner); ccue.ui.OneWindow.track("ccn.online.connect", wait); wait.setVisible(true);
    final PropertyChangeListener[] pl = new PropertyChangeListener[1];
    final Timer[] give = new Timer[1];
    pl[0] = e -> SwingUtilities.invokeLater(() -> {
      if (!Boolean.TRUE.equals(e.getNewValue()) || give[0] == null || !give[0].isRunning()) return;
      give[0].stop(); wait.dispose(); next.run();
    });
    s.addPropertyChangeListener(ServerConnection.CONNECTED, pl[0]);
    give[0] = new Timer(20000, e -> { wait.dispose(); JOptionPane.showMessageDialog(owner, I18n.t("ui.online.notConnected"), I18n.t("ui.online.title"), JOptionPane.WARNING_MESSAGE); });
    give[0].setRepeats(false); give[0].start();
    try { s.setConnected(true); } catch (RuntimeException ex) { give[0].stop(); wait.dispose(); JOptionPane.showMessageDialog(owner, I18n.t("ui.online.notConnected"), I18n.t("ui.online.title"), JOptionPane.WARNING_MESSAGE); }
  }

  /** New game › Online: the game, set out here, opened on the server in a room of its own; who is there is shown. */
  static void host(Component owner, String battle, Runnable direct) { host(owner, battle, direct, null); }
  /** As above; then (a saved game to open in the room: Open a file › Online) once the room is this player's. */
  static void host(Component owner, String battle, Runnable direct, Runnable then) { host(owner, battle, direct, then, true); }
  /** As above; without the room's waiting window when shown is false (Find an opponent shows who came in its own). */
  static void host(Component owner, String battle, Runnable direct, Runnable then, boolean shown) {
    if (direct()) { directHost(owner); if (then != null) connected(owner, then); return; }
    connected(owner, () -> {
      ChatServerConnection s = server(); if (s == null) return;
      Room here = s.getRoom();
      String mineNow = here == null ? null : here.getName();
      java.util.Set<String> taken = openRooms(); if (mineNow != null) taken.remove(mineNow);   // already in its room: keep it
      String name = roomName(battle, me(), taken);
      if (!name.equals(mineNow)) s.setRoom(new SimpleRoom(name));
      if (shown) waiting(owner, name);
      if (then != null) SwingUtilities.invokeLater(then);
    });
  }
  /** Called once when a second player comes into the host's room (the 12 Days alpha takes down its Discord ask). */
  static volatile Runnable someoneJoined;
  /** The room this player hosts now, or null. */
  static String hostedRoom() {
    try { ChatServerConnection s = server(); Room r = s == null || !s.isConnected() ? null : s.getRoom();
      return r == null || r.getName() == null || lobby(r) || !mine(r) ? null : r.getName(); } catch (RuntimeException e) { return null; }
  }
  /** A line wrapped to the Join window's width (wrap, never cut off: the tabbed window is the narrower room). */
  static String wrapped(String t) {
    return "<html><div style='width:420px'>" + t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</div></html>";
  }
  /** Closes the host's waiting window, if it is open (Find an opponent: another place won). */
  static void closeWaiting() {
    for (java.awt.Window w : java.awt.Window.getWindows()) if (w instanceof JDialog && w.isDisplayable() && I18n.t("ui.online.waitingTitle").equals(((JDialog) w).getTitle())) w.dispose();
  }
  /** The host's room, with the players in it as they come; closing it leaves the room open. */
  static void waiting(Component owner, String name) {
    if (ccue.ui.OneWindow.front("ccn.online.waiting")) return;   // one window of each kind (core standards)
    JDialog d = new JDialog(SwingUtilities.getWindowAncestor(owner), I18n.t("ui.online.waitingTitle"), Dialog.ModalityType.MODELESS);
    JPanel p = new JPanel(new BorderLayout(8, 8)); p.setBorder(BorderFactory.createEmptyBorder(14, 18, 12, 18));
    p.add(new JLabel(I18n.t("ui.online.waitingBody", name)), BorderLayout.NORTH);
    DefaultListModel<String> who = new DefaultListModel<>(); JList<String> list = new JList<>(who); list.setVisibleRowCount(5);
    p.add(new JScrollPane(list), BorderLayout.CENTER);
    JButton close = new ccue.ui.ReadableButton(I18n.t("ui.about.close")); close.addActionListener(e -> d.dispose());
    JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT)); south.add(close); p.add(south, BorderLayout.SOUTH);
    Runnable fill = () -> {
      ChatServerConnection s = server(); who.clear();
      Room r = s == null ? null : s.getRoom();
      if (r != null) for (Player pl : r.getPlayerList()) who.addElement(pl.getName());
      Runnable sj = someoneJoined; if (who.size() > 1 && sj != null) sj.run();   // runs once: it clears its own ask
    };
    fill.run();
    Timer t = new Timer(1500, e -> fill.run()); t.start();
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { t.stop(); } });
    d.setContentPane(p); d.setSize(460, 300); d.setLocationRelativeTo(owner); ccue.ui.OneWindow.track("ccn.online.waiting", d); d.setVisible(true);
  }

  /** More tabs for Join an open game, by title: each made with the window's close (the dev copy's Yuki site). */
  static final java.util.Map<String, java.util.function.Function<Runnable, JComponent>> joinTabs = new java.util.LinkedHashMap<>();
  /** Join: this module's open games on the server, the player's own first; Join enters one (a seat follows), Watch
   *  enters it as an observer. */
  static void join(Component owner, Consumer<Boolean> joined, Runnable direct) {
    if (direct()) { directJoin(owner, joined); return; }
    ChatServerConnection s0 = server();
    final boolean wasConnected = s0 != null && s0.isConnected();   // Join connected for the list: Cancel disconnects again (Mark, 14 Nov 2026)
    connected(owner, () -> {
      JDialog d = new JDialog(SwingUtilities.getWindowAncestor(owner), I18n.t("ui.join.title"), Dialog.ModalityType.APPLICATION_MODAL);
      DefaultListModel<Room> rooms = new DefaultListModel<>();
      JList<Room> list = new JList<>(rooms); list.setVisibleRowCount(8);
      list.setCellRenderer((l, r, i, sel, foc) -> {
        String v = hostVersion(r);
        JLabel c = new JLabel(v == null ? I18n.t("ui.join.row", r.getName(), names(r), r.getPlayerList().size()) : I18n.t("ui.join.rowVersion", r.getName(), names(r), r.getPlayerList().size(), v));
        c.setOpaque(true); c.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        c.setBackground(sel ? l.getSelectionBackground() : l.getBackground()); c.setForeground(sel ? l.getSelectionForeground() : l.getForeground());
        return c;
      });
      JLabel none = new JLabel(wrapped(I18n.t("ui.join.none")));
      Runnable fill = () -> {
        rooms.clear(); ChatServerConnection s = server(); if (s == null) return;
        List<Room> mine = new ArrayList<>(), others = new ArrayList<>();
        for (Room r : s.getAvailableRooms()) {
          if (r == null || r.getName() == null || lobby(r)) continue;   // the server lists this module's rooms only
          (mine(r) ? mine : others).add(r);
        }
        for (Room r : mine) rooms.addElement(r); for (Room r : others) rooms.addElement(r);
        none.setVisible(rooms.isEmpty());
        if (!rooms.isEmpty() && list.getSelectedIndex() < 0) list.setSelectedIndex(0);
      };
      JButton join = new ccue.ui.ReadableButton(I18n.t("ui.join.join")), watch = new ccue.ui.ReadableButton(I18n.t("ui.join.watch")), refresh = new ccue.ui.ReadableButton(I18n.t("ui.join.refresh")), cancel = new ccue.ui.ReadableButton(I18n.t("ui.panel.cancel"));
      join.setToolTipText(Tip.wrap(I18n.t("ui.join.joinTip"))); watch.setToolTipText(Tip.wrap(I18n.t("ui.join.watchTip")));
      final boolean[] entered = { false };
      java.util.function.Consumer<Boolean> go = obs -> {
        Room r = list.getSelectedValue(); if (r == null) return;
        ChatServerConnection s = server(); if (s == null) return;
        entered[0] = true; d.dispose(); joined.accept(obs);
        if (CCNUEModule.getInstance() != null && CCNUEModule.getInstance().game != null) GameModule.getGameModule().getGameState().setModified(false);   // a rejoin: the table's copy replaces this one (this one is in the log), so no "Save game?"
        s.setRoom(r);   // the server's own room object: VASSAL then synchronises the game from the players in it
        if (CCNUEModule.getInstance() != null && CCNUEModule.getInstance().game != null) resyncFrom(s, r.getName());   // a rejoin: VASSAL does not, so ask
      };
      d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);   // the window's own close is a Cancel too
      d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) {
        // nothing joined: back as before Join (not left in the server's Main Room, where no game can start)
        ChatServerConnection sc = server(); if (!entered[0] && !wasConnected && sc != null && sc.isConnected()) sc.setConnected(false); } });
      join.addActionListener(e -> go.accept(false)); watch.addActionListener(e -> go.accept(true));
      refresh.addActionListener(e -> fill.run()); cancel.addActionListener(e -> d.dispose());
      list.addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2) go.accept(false); } });
      JPanel p = new JPanel(new BorderLayout(8, 8)); p.setBorder(BorderFactory.createEmptyBorder(14, 18, 12, 18));
      JPanel top = new JPanel(new BorderLayout()); top.add(new JLabel(wrapped(I18n.t("ui.join.intro"))), BorderLayout.NORTH); top.add(none, BorderLayout.SOUTH);
      p.add(top, BorderLayout.NORTH); p.add(new JScrollPane(list), BorderLayout.CENTER);
      JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT)); south.add(refresh); south.add(watch); south.add(join); south.add(cancel);
      // turn-based games have their own window (a code from the opponent): reached from here too (Mark, 28 Dec 2026)
      JButton turns = new ccue.ui.ReadableButton(I18n.t("ui.server.menu")); turns.setToolTipText(Tip.wrap(I18n.t("ui.server.menuTip")));
      turns.addActionListener(e -> { CCNUEModule m = CCNUEModule.getInstance(); if (m == null || m.server == null) return; entered[0] = true; d.dispose(); m.server.choose(owner); });
      JPanel southRow = new JPanel(new BorderLayout()); JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT)); left.add(turns);
      southRow.add(left, BorderLayout.WEST); southRow.add(south, BorderLayout.EAST);
      p.add(southRow, BorderLayout.SOUTH);
      fill.run();
      Timer t = new Timer(3000, e -> { Room keep = list.getSelectedValue(); fill.run(); if (keep != null) for (int i = 0; i < rooms.size(); i++) if (rooms.get(i).getName().equals(keep.getName())) list.setSelectedIndex(i); });
      t.start();
      d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { t.stop(); } });
      d.getRootPane().setDefaultButton(join);
      // the classic modules' rooms, a tab per set after this module's own (Mark, 8 Dec 2026; not in a Guest)
      java.util.List<LegacyRooms.Set> sets = CCNUEModule.guest() ? java.util.Collections.emptyList() : LegacyRooms.offered();
      boolean more = !sets.isEmpty() || !joinTabs.isEmpty();
      if (!more) d.setContentPane(p);
      else {
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab(I18n.t("ui.join.tabUE"), p);
        for (LegacyRooms.Set st : sets) tabs.addTab(I18n.t(st.tabKey), LegacyRooms.tab(owner, st, d::dispose));
        for (java.util.Map.Entry<String, java.util.function.Function<Runnable, JComponent>> x : joinTabs.entrySet()) tabs.addTab(x.getKey(), x.getValue().apply(d::dispose));
        tabs.setSelectedIndex(0);
        tabs.addChangeListener(e -> d.getRootPane().setDefaultButton(tabs.getSelectedIndex() == 0 ? join : null));
        d.setContentPane(tabs);
      }
      d.setSize(more ? 680 : 600, more ? 440 : 380); d.setLocationRelativeTo(owner); d.setVisible(true);
    });
  }
  /** Rejoining with the game still open (a dropped connection): VASSAL only synchronises a newcomer with no game, so the
   *  game as it now stands is asked for from a player already in the room (the owner first). */
  static void resyncFrom(ChatServerConnection s, String room) {
    final long t0 = System.currentTimeMillis();
    Timer t = new Timer(500, null);
    t.addActionListener(e -> {
      Room here = s.getRoom(); Player me = s.getUserInfo();
      if (here == null || !room.equals(here.getName()) || here.getPlayerList().size() < 2) { if (System.currentTimeMillis() - t0 > 15000) t.stop(); return; }
      t.stop();
      Player from = null;
      String owner = here instanceof VASSAL.chat.node.NodeRoom ? ((VASSAL.chat.node.NodeRoom) here).getOwner() : null;
      for (Player p : here.getPlayerList()) if (me == null || !p.getId().equals(me.getId())) { if (from == null || p.getId().equals(owner)) from = p; }
      pullFrom(from);
    });
    t.start();
  }
  /** The other players at this table (my room, the lobby aside), and who hosts it: the room's owner. */
  static List<Player> others() {
    List<Player> l = new ArrayList<>(); ChatServerConnection s = server(); if (s == null || !s.isConnected()) return l;
    Room here = s.getRoom(); if (here == null || lobby(here)) return l;
    Player me = s.getUserInfo();
    for (Player p : here.getPlayerList()) if (me == null || !p.getId().equals(me.getId())) l.add(p);
    return l;
  }
  /** The table's host (#362: its order is the table's): the room's owner; on a Direct Connection, with no owner, the
   *  same player for everyone (the lowest id at the table). */
  static String hostId() {
    String o = owner(); if (o != null && !o.isEmpty()) return o;
    ChatServerConnection s = server(); if (s == null || !s.isConnected()) return null;
    Room here = s.getRoom(); if (here == null) return null;
    String best = null; for (Player p : here.getPlayerList()) if (best == null || p.getId().compareTo(best) < 0) best = p.getId();
    return best;
  }
  static String owner() { ChatServerConnection s = server(); Room here = s == null ? null : s.getRoom(); return here instanceof VASSAL.chat.node.NodeRoom ? ((VASSAL.chat.node.NodeRoom) here).getOwner() : null; }
  /** Get the game from… (#361): this player's copy replaced by another player's, through VASSAL's synchronise. Only this
   *  copy changes; nothing is sent to the table as a game action or logged as one. */
  static void pullFrom(Player from) {
    ChatServerConnection s = server(); if (s == null || from == null) return;
    VASSAL.chat.ui.SynchAction.clearSynchRoom();   // (VASSAL holds back a second synchronisation with the same room within 15 s)
    GameModule.getGameModule().getGameState().setModified(false);   // replaced by the table's copy: no "Save game?"
    new VASSAL.chat.ui.SynchAction(from, s).actionPerformed(null);
  }
  // ---------------------------------------------------------------- Direct Connection (peer to peer): no rooms
  static ChatServerConnection inner() { ChatServerConnection s = server(); return s instanceof VASSAL.chat.HybridClient ? ((VASSAL.chat.HybridClient) s).getDelegate() : s; }
  /** This computer's listening port on a Direct Connection, or -1. */
  static int myPort() {
    try { Player me = inner().getUserInfo(); if (me instanceof VASSAL.chat.peer2peer.P2PPlayer) return ((VASSAL.chat.peer2peer.P2PPlayer) me).getInfo().getPort(); } catch (RuntimeException e) { }
    return -1;
  }
  /** New game › Online on a Direct Connection: the host is shown his address to pass on (the address on the internet,
   *  looked up, and the one on his own network), and who has connected. */
  static void directHost(Component owner) {
    if (ccue.ui.OneWindow.front("ccn.online.direct")) return;   // one window of each kind (core standards)
    connected(owner, () -> {
      int port = myPort(); String local = VASSAL.chat.ServerAddressBook.getLocalAddress();
      JDialog d = new JDialog(SwingUtilities.getWindowAncestor(owner), I18n.t("ui.direct.hostTitle"), Dialog.ModalityType.MODELESS);
      JLabel body = new JLabel(I18n.t("ui.direct.hostBody", "…", local + ":" + port));
      new Thread(() -> { String ext; try { ext = VASSAL.chat.ServerAddressBook.getExternalAddress(); } catch (RuntimeException e) { ext = null; }
        final String shown = (ext == null || ext.isEmpty() || ext.startsWith("?") ? I18n.t("ui.direct.noExternal") : ext + ":" + port);
        SwingUtilities.invokeLater(() -> body.setText(I18n.t("ui.direct.hostBody", shown, local + ":" + port))); }, "ccnue-external-address").start();
      JPanel p = new JPanel(new BorderLayout(8, 8)); p.setBorder(BorderFactory.createEmptyBorder(14, 18, 12, 18));
      p.add(body, BorderLayout.NORTH);
      DefaultListModel<String> who = new DefaultListModel<>(); p.add(new JScrollPane(new JList<>(who)), BorderLayout.CENTER);
      JButton close = new ccue.ui.ReadableButton(I18n.t("ui.about.close")); close.addActionListener(e -> d.dispose());
      JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT)); south.add(close); p.add(south, BorderLayout.SOUTH);
      Timer t = new Timer(1500, e -> { who.clear(); ChatServerConnection s = server(); Room r = s == null ? null : s.getRoom(); if (r != null) for (Player pl : r.getPlayerList()) who.addElement(pl.getName()); });
      t.start(); d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { t.stop(); } });
      d.setContentPane(p); d.setSize(500, 320); d.setLocationRelativeTo(owner); ccue.ui.OneWindow.track("ccn.online.direct", d); d.setVisible(true);
    });
  }
  /** Join on a Direct Connection: the host's address asked for, connected to, then the game asked for from him
   *  (VASSAL's own Synchronize), and a seat as on the server. */
  static void directJoin(Component owner, Consumer<Boolean> joined) {
    String addr = (String) JOptionPane.showInputDialog(owner, I18n.t("ui.direct.ask"), I18n.t("ui.join.title"), JOptionPane.QUESTION_MESSAGE, null, null, "");
    if (addr == null || addr.trim().isEmpty()) return;
    String a = addr.trim(); if (a.indexOf(':') < 0) a = a + ":5050";
    directConnect(owner, a, joined);
  }
  static void directConnect(Component owner, String target, Consumer<Boolean> joined) {
    connected(owner, () -> {
      ChatServerConnection c = inner();
      try {
        java.lang.reflect.Field f = VASSAL.chat.peer2peer.P2PClient.class.getDeclaredField("ppm"); f.setAccessible(true);
        org.litesoft.p2pchat.PendingPeerManager ppm = (org.litesoft.p2pchat.PendingPeerManager) f.get(c);
        org.litesoft.p2pchat.PeerInfo pi = org.litesoft.p2pchat.PeerInfo.deFormat(target + " " + I18n.t("ui.direct.host"));
        if (ppm == null || pi == null) throw new IllegalStateException();
        ppm.addNewPeer(pi);
      } catch (Exception ex) { JOptionPane.showMessageDialog(owner, I18n.t("ui.direct.notReached", target), I18n.t("ui.join.title"), JOptionPane.WARNING_MESSAGE); return; }
      final long t0 = System.currentTimeMillis();
      Timer t = new Timer(500, null);
      t.addActionListener(e -> {
        Player host = null; ChatServerConnection s = server(); Room r = s == null ? null : s.getRoom();
        Player me = s == null ? null : s.getUserInfo();
        if (r != null) for (Player p : r.getPlayerList()) if (me == null || !p.getId().equals(me.getId())) host = p;
        if (host == null && System.currentTimeMillis() - t0 < 20000) return;
        t.stop();
        if (host == null) { JOptionPane.showMessageDialog(owner, I18n.t("ui.direct.notReached", target), I18n.t("ui.join.title"), JOptionPane.WARNING_MESSAGE); return; }
        joined.accept(false);
        GameModule.getGameModule().getGameState().setModified(false);   // replaced by the host's game (any open one is in the log)
        new VASSAL.chat.ui.SynchAction(host, s).actionPerformed(null);   // the game from the host
      });
      t.start();
    });
  }
  static String names(Room r) { List<String> n = new ArrayList<>(); for (Player p : r.getPlayerList()) n.add(p.getName()); return n.isEmpty() ? "—" : String.join(", ", n); }
}

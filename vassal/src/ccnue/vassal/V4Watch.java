// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import javax.swing.*;

import VASSAL.build.GameModule;
import ccnue.legacy.V4Replay;
import ccnue.ui.I18n;

/**
 * Tools › "Watch a v4 room (test)…" (live UE to v4 bridge, phase 2, first test): UE's hidden v4 player (V4Room, its own
 * Java, out of sight like V4Play) joins a room of the certified v4 module on the Vassal server and keeps what the room
 * plays in v4's own log; each time the game moves on, the turn reader (V4Replay, the same reader as for finished logs)
 * reads it, and this window shows the turns read and their Rules notes. Stop (or closing the window) takes the hidden
 * player out of the room and saves the room's game as a v4 log in the module's log folder.
 */
final class V4Watch {
  private V4Watch() { }

  static void choose(CCNUEModule m, Component owner) {
    File v4 = AutoLog.legacyModule(AutoLog.v4Chosen, ccnue.legacy.V5Export.Target.V4);
    if (v4 == null) { V4Launch.message(owner, I18n.t("ui.v4log.noModule"), true); return; }
    JTextField room = new JTextField(24);
    JComboBox<String> side = new JComboBox<>(new String[] { "Allies", "French" });
    JPanel p = new JPanel(new GridLayout(0, 1, 0, 4));
    p.add(new JLabel(I18n.t("ui.v4room.ask"))); p.add(room); p.add(new JLabel(I18n.t("ui.v4room.side"))); p.add(side);
    if (JOptionPane.showConfirmDialog(owner, p, I18n.t("ui.v4room.title"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
    String name = room.getText().trim();
    if (name.isEmpty()) return;
    new V4Watch.Run(owner, v4, name, String.valueOf(side.getSelectedItem())).start();
  }

  /** One watch: the hidden player's process, its window, and the reader. */
  static final class Run {
    final Component owner; final File v4; final String room, side;
    final JDialog win; final JTextArea status = area(2), notes = area(14);
    Path home, out, stop; Process proc; volatile boolean done;
    volatile int seenLog = -1;
    /** Hosting: the room is open to v4 players; a v4 player is in it (until the first turn is read, the status says so). */
    volatile boolean open, arrived;
    final ccue.ui.ReadableButton halt;
    /** Hosting with the bridge: the UE player draws their opening hand in v4 once the v4 player is in the room (Mark,
     *  21 Dec 2026: v4 players are used to being present when the draw is made). */
    final ccue.ui.ReadableButton draw = new ccue.ui.ReadableButton(I18n.t("ui.v4host.draw"));
    volatile java.util.function.Consumer<String> toChild; volatile boolean drew;

    /** Hosting: the game is played on UE's own board against the v4 player (the live bridge); off with
     *  -Dccnue.v4bridge=false (then UE only watches the room it hosts). */
    final boolean bridging = !"false".equals(System.getProperty("ccnue.v4bridge"));
    /** For tests (harness/UeSide): every line the hidden v4 player writes. */
    static volatile java.util.function.Consumer<String> tap;
    /** The Offer screen's ear on this run (OfferChannel; V4Channel sets it), else null. */
    volatile OfferChannel.Listener offer;
    /** Find an opponent with other places: the room's battle is kept off this board until this place is chosen. */
    volatile boolean holdPreview; volatile Path heldPreview;
    void release() {
      holdPreview = false;
      Path p = heldPreview; heldPreview = null;
      if (p != null) { CCNUEModule.bridgeWaiting = true; bridgeState(p, true); }
    }
    /** The live bridge: the game read from the v4 room, onto UE's board. */
    /** The game shown (preview: the battle set out, the v4 player not in or not drawn yet; else the game under way, the
     *  room window then out of sight: Mark, 21 Dec 2026, "show the game immediately … once v4 joins, remove that little window"). */
    void bridgeState(Path f, boolean preview) {
      try {
        String code = null, text = null; List<String> h = new ArrayList<>();
        for (String x : Files.readAllLines(f, StandardCharsets.UTF_8)) {
          if (x.startsWith("SCENARIO ")) code = x.substring(9).trim();
          else if (x.startsWith("TEXT ")) text = new String(Base64.getDecoder().decode(x.substring(5)), StandardCharsets.UTF_8);
          else if (x.startsWith("H ")) h.add(x.substring(2));
        }
        final String c = code, t = text;
        SwingUtilities.invokeLater(() -> {
          boolean first = !shown; shown = true;
          CCNUEModule.bridgeState(c, t, h, side, preview);
          if (preview) { GameModule.getGameModule().warn(I18n.t("ui.v4host.waitingDraw", room)); win.setVisible(true); win.toFront(); }   // the room window keeps its Draw button until the battle begins
          else { show(I18n.t("ui.v4host.playing", room)); win.setVisible(false); if (!begun) { begun = true; GameModule.getGameModule().warn(I18n.t("ui.v4host.playing", room)); OfferChannel.Listener ol = offer; if (ol != null) ol.begun(); } }
        });
      } catch (IOException e) { show(I18n.t("ui.v4host.failed", String.valueOf(e.getMessage()))); }
    }
    /** Hosting: the battle's scenario code and the deck ("BASE", "GMT75", "GMT90"); null when watching a room. */
    String hostCode, hostDeck;
    /** The live bridge: the battle shown on UE's board yet; the game begun (both hands drawn). */
    boolean shown, begun;

    /** Hosts a v4 game: opens the room, sets the battle up in v4 and takes the player's side, then watches as below. */
    /** Rejoining: the UE player's game, a state file for the hidden v4 player; the battle's code. */
    Path rejoinFile; String rejoinCode;
    /** Rejoins the room of a v4 game played on UE's board (Mark, 21 Dec 2026: "A resync is what is needed"): the room's game
     *  comes in from the v4 player's Vassal, is set against this player's game, and play goes on through the bridge. */
    static Run rejoin(Component owner, File v4, String room, String side, String code, Path state) {
      Run r = new Run(owner, v4, room, side); r.rejoinFile = state; r.rejoinCode = code;
      r.status.setText(I18n.t("ui.v4host.rejoining", room)); r.halt.setText(I18n.t("ui.v4host.stop"));
      return r;
    }
    /** Playing in a room a v4 player opened, at the side chosen (its game set up by them). */
    boolean play;
    static Run play(Component owner, File v4, String room, String side) {
      Run r = new Run(owner, v4, room, side); r.play = true;
      r.status.setText(I18n.t("ui.v4host.joining", room)); r.halt.setText(I18n.t("ui.v4host.stop"));
      return r;
    }
    boolean bridged() { return (hostCode != null || rejoinFile != null || play) && bridging; }

    static Run host(Component owner, File v4, String room, String side, String code, String deck) {
      Run r = new Run(owner, v4, room, side); r.hostCode = code; r.hostDeck = deck;
      r.status.setText(I18n.t("ui.v4host.opening", room)); r.halt.setText(I18n.t("ui.v4host.stop"));
      return r;
    }

    Run(Component owner, File v4, String room, String side) {
      this.owner = owner; this.v4 = v4; this.room = room; this.side = side;
      Window w = owner instanceof Window ? (Window) owner : owner == null ? null : SwingUtilities.getWindowAncestor(owner);
      win = new JDialog(w, I18n.t("ui.v4room.title") + " — " + room, Dialog.ModalityType.MODELESS);
      halt = new ccue.ui.ReadableButton(I18n.t("ui.v4room.stop"));
      halt.addActionListener(e -> stop());
      JPanel c = new JPanel(new BorderLayout(0, 8)); c.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
      c.add(status, BorderLayout.NORTH);
      JScrollPane sp = new JScrollPane(notes); sp.setPreferredSize(new Dimension(560, 300)); c.add(sp, BorderLayout.CENTER);
      ccue.ui.ReadableButton logs = new ccue.ui.ReadableButton(I18n.t("ui.v4room.showlog"));
      logs.addActionListener(e -> {   // the folder the watched games are saved in (Mark, 9 Dec 2026: "a long and obscure path")
        File dir = new File(AutoLog.defaultBase(), "v4 rooms"); dir.mkdirs();
        try { java.awt.Desktop.getDesktop().open(dir); } catch (Exception x) { show(dir.toString()); }
      });
      JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); south.add(logs); south.add(draw); south.add(halt); c.add(south, BorderLayout.SOUTH);
      draw.setVisible(false); draw.setEnabled(false); draw.setToolTipText(I18n.t("ui.v4host.drawTip"));
      draw.addActionListener(e -> {
        java.util.function.Consumer<String> o = toChild; if (o == null) return;
        if (!CCNUEModule.preDone()) { show(I18n.t("ui.v4host.preFirst")); GameModule.getGameModule().warn(I18n.t("ui.v4host.preFirst")); return; }
        if (CCNUEModule.bridgePre) {   // this player's Mother Russia, made on the board: into v4 before the deal
          try { Path pf = Files.createTempFile("ccnue-pre", ".txt"); CCNUEModule.writeState(pf); o.accept("PRE " + pf); }
          catch (IOException x) { show(I18n.t("ui.v4host.failed", String.valueOf(x.getMessage()))); return; }
          CCNUEModule.bridgePre = false;
        }
        draw.setEnabled(false); drew = true; o.accept("DRAW");
      });
      win.setContentPane(c); win.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
      win.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosing(java.awt.event.WindowEvent e) { stop(); } });
      win.pack(); win.setLocationRelativeTo(w);
      if (w != null && w.isShowing()) {   // in the window's top right corner, off the middle of the battlefield (Mark's test, 21 Dec 2026)
        java.awt.Rectangle r = w.getBounds();
        win.setLocation(Math.max(r.x, r.x + r.width - win.getWidth() - 24), r.y + 64);
      }
      status.setText(I18n.t("ui.v4room.connecting"));
    }

    static JTextArea area(int rows) {
      JTextArea a = new JTextArea(rows, 50); a.setLineWrap(true); a.setWrapStyleWord(true); a.setEditable(false);
      return a;
    }

    void start() {
      win.setVisible(true);
      Thread t = new Thread(this::run, "ccnue-v4-room"); t.setDaemon(true); t.start();
    }

    void run() {
      String fail = null;
      try {
        home = Files.createTempDirectory("ccnue-v4room-");
        out = home.resolve("room.vlog"); stop = home.resolve("stop");
        String ue = GameModule.getGameModule().getDataArchive().getName();
        Object me = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME);
        // the player's own name and password from UE's Personal preferences (Vassal's), as v4 knows them (Mark, 8 Dec 2026)
        String player = me == null || String.valueOf(me).trim().isEmpty() ? "UE player" : String.valueOf(me).trim();
        List<String> props = new ArrayList<>(Collections.singletonList("-Dv4room.side=" + side));
        Object pw = GameModule.getGameModule().getPrefs().getValue(GameModule.SECRET_NAME);
        if (pw != null && !String.valueOf(pw).isEmpty()) {
          Path sf = home.resolve("secret");
          Files.write(sf, String.valueOf(pw).getBytes(StandardCharsets.UTF_8));
          try { Files.setPosixFilePermissions(sf, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------")); } catch (UnsupportedOperationException | IOException ignored) { }
          props.add("-Dv4room.secretFile=" + sf);
        }
        if (hostCode != null) { props.add("-Dv4room.host=" + hostCode); if (hostDeck != null) props.add("-Dv4room.deck=" + hostDeck); }
        if (bridged()) props.add("-Dv4room.bridge=true");
        if (rejoinFile != null) { props.add("-Dv4room.rejoin=" + rejoinFile); props.add("-Dv4room.code=" + rejoinCode); }
        if (play) props.add("-Dv4room.play=true");
        String alt = System.getProperty("ccnue.v4room.server");   // a private server ("host:port"), for tests
        if (alt != null) props.add("-Dv4room.server=" + alt);
        List<String> cmd = V4Launch.child(home, ue, "ccnue.vassal.V4Room", props, v4.toString(), player, room, out.toString(), stop.toString());
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
        pb.environment().put("APPDATA", home.resolve("AppData").toString());
        proc = pb.start();
        if (bridged()) {   // this player's steps go to the hidden v4 player, who does them in v4
          PrintWriter toChild = new PrintWriter(new OutputStreamWriter(proc.getOutputStream(), StandardCharsets.UTF_8), true);
          CCNUEModule.bridgeOut = enc -> { synchronized (toChild) { toChild.println("ACT " + enc); } };
          this.toChild = l -> { synchronized (toChild) { toChild.println(l); } };
          if (rejoinFile == null) SwingUtilities.invokeLater(() -> { draw.setVisible(true); win.pack(); });
        }
        Runtime.getRuntime().addShutdownHook(new Thread(() -> { if (proc.isAlive()) proc.destroy(); }));
        try (BufferedReader in = new BufferedReader(new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
          for (String l; (l = in.readLine()) != null; ) {
            java.util.function.Consumer<String> tp = tap; if (tp != null) tp.accept(l);
            OfferChannel.Listener ol = offer;
            if (ol != null) {   // (Offer screen: up once the room is open, seated once the v4 player is in it)
              if (l.startsWith("V4ROOM unlocked")) ol.opened(new OfferChannel.Invitation(null, room));
              else if (l.startsWith("V4ROOM players ") && hostCode != null && !l.substring(15).trim().isEmpty()) ol.seated(l.substring(15).trim());
              else if (l.startsWith("V4ROOM seated ") && play) ol.seated("");
            }
            if (l.startsWith("V4ROOM joined ")) show(I18n.t("ui.v4room.joined", room));
            else if (l.startsWith("V4ROOM FAILED ")) { fail = l.substring(14); if (fail.contains("SEAT_TAKEN")) fail = I18n.t("ui.v4host.seatTaken", side); else if (fail.contains("NOT_A_BATTLE")) fail = I18n.t("ui.v4host.notBattle"); }
            else if (l.startsWith("V4ROOM loading")) show(I18n.t("ui.v4room.loading", room));
            else if (l.startsWith("V4ROOM synched") && hostCode == null && rejoinFile == null && !play) show(I18n.t("ui.v4room.waiting", room));
            else if (l.startsWith("V4ROOM seated ") && play && l.trim().endsWith(" dealt")) { drew = true; show(I18n.t("ui.v4host.inRoomDealt", room, side)); SwingUtilities.invokeLater(() -> { draw.setVisible(false); win.pack(); }); }   // a game under way: it goes on from where it stands, no Draw (Mark's test, 21 Dec 2026)
            else if (l.startsWith("V4ROOM seated ") && play) { show(I18n.t("ui.v4host.inRoom", room, side)); SwingUtilities.invokeLater(() -> draw.setEnabled(!drew)); }   // the v4 player is there: they opened the room
            else if (l.startsWith("V4ROOM unlocked")) { open = true; show(I18n.t("ui.v4host.open", room)); }
            else if (l.startsWith("V4ROOM players ") && hostCode != null) { String who = l.substring(15).trim(); arrived = !who.isEmpty(); show(who.isEmpty() ? I18n.t("ui.v4host.open", room) : I18n.t("ui.v4host.arrived", room, who) + (bridging && !drew ? " " + I18n.t("ui.v4host.drawNow") : ""));
              boolean on = arrived && !drew; SwingUtilities.invokeLater(() -> draw.setEnabled(on)); }
            else if (l.startsWith("V4ROOM preview ") && bridged() && holdPreview) heldPreview = Paths.get(l.substring(15).trim());   // (Find an opponent: the board stays as it is until this place is chosen)
            else if (l.startsWith("V4ROOM preview ") && bridged()) { CCNUEModule.bridgeWaiting = true; bridgeState(Paths.get(l.substring(15).trim()), true); }
            else if (l.startsWith("V4ROOM state ") && bridged()) { CCNUEModule.bridgeWaiting = false; bridgeState(Paths.get(l.substring(13).trim()), false); }
            else if (l.startsWith("V4ROOM hits ") && bridged()) CCNUEModule.bridgeHits = !l.substring(12).trim().equals("0");
            else if (l.startsWith("V4ROOM backLate") && bridged()) SwingUtilities.invokeLater(() -> GameModule.getGameModule().warn(I18n.t("ui.v4host.backLate")));
            else if (l.startsWith("V4ROOM act ") && bridged()) { String x = l.substring(11).trim(); SwingUtilities.invokeLater(() -> CCNUEModule.bridgeAct(x, null)); }
            else if (l.startsWith("V4ROOM note ") && bridged()) { String n = note(null, l.substring(12).trim()); if (n != null) SwingUtilities.invokeLater(() -> { notes.append(n + "\n"); GameModule.getGameModule().warn(n); }); }   // (the room window is out of sight while playing: the game's chat has it)
            else if (l.startsWith("V4ROOM log ") && !bridged()) read();
          }
        }
        proc.waitFor();
      } catch (Exception e) { fail = String.valueOf(e.getMessage()); }
      finish(fail);
    }

    /** The log so far, read by the turn reader; the turns and their Rules notes shown. */
    void read() {
      try {
        if (!Files.isRegularFile(out)) return;   // nothing played since joining: Vassal writes no log until the first move
        Path copy = home.resolve("read.vlog");
        Files.copy(out, copy, StandardCopyOption.REPLACE_EXISTING);
        V4Replay.Result r = V4Replay.run(copy.toFile(), true);   // live: the turn being played is read only as far as it has gone
        StringBuilder b = new StringBuilder();
        for (String n : r.notes) { String s = note(r, n); if (s != null) b.append(s).append('\n'); }
        if (hostCode != null && r.turns == 0) return;   // hosting, nothing played yet: the status says who is in the room
        String head = I18n.t("ui.v4room.watching", room, r.turns, r.clean);
        String body = b.length() == 0 ? I18n.t("ui.v4room.none") : b.toString();
        SwingUtilities.invokeLater(() -> { status.setText(head); notes.setText(body); notes.setCaretPosition(0); });
      } catch (Exception | LinkageError e) { show(I18n.t("ui.v4room.failed", String.valueOf(e.getMessage()))); }
    }

    /** "T3 TOP: Rules note: … (#2 unit @12,6 …)" as the player reads it: turn, side's name, the rule; the reader's bracketed detail (units, hexes, hands) left out. */
    static String note(V4Replay.Result r, String n) {
      java.util.regex.Matcher m = java.util.regex.Pattern.compile("^T(\\d+) (TOP|BOTTOM): (Rules note: .*)$").matcher(n);
      if (!m.matches()) return null;
      String text = m.group(3), detail = "";
      java.util.regex.Matcher dm = java.util.regex.Pattern.compile("\\s*\\(([^()]*)\\)\\s*$").matcher(text);
      if (dm.find()) { detail = units(dm.group(1)); text = text.substring(0, dm.start()).trim(); }
      if (!detail.isEmpty()) text = text + " (" + detail + ")";
      String sideName = m.group(2);
      try { if (r.game != null && r.game.scenario != null) sideName = r.game.scenario.sideName.get(ccue.engine.Side.valueOf(m.group(2))); }
      catch (RuntimeException ignored) { }
      return I18n.t("ui.v4room.turn", m.group(1), sideName, text);
    }

    /** The units a reader's detail names ("#12 French Heavy Cavalry unit @7,4 at 8,3"), without numbers or hexes
     *  (Mark, 9 Dec 2026: a note must say which unit); a card a hand took or lost, by name. */
    static String units(String d) {
      java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
      java.util.regex.Matcher u = java.util.regex.Pattern.compile("#\\d+ ([A-Za-zÀ-ÿ'\\- ]+?)(?: unit)?\\s*@").matcher(d);
      while (u.find()) out.add(u.group(1).trim());
      java.util.regex.Matcher c = java.util.regex.Pattern.compile("hand (?:TOP|BOTTOM): (took|discarded) ([^,;]+)").matcher(d);
      while (c.find()) out.add(c.group(2).trim());
      return String.join(", ", out);
    }

    void show(String s) { SwingUtilities.invokeLater(() -> status.setText(s)); }

    /** Leave the room pressed: one press is enough (Mark's test report, 21 Dec 2026: "I should not have to press the Leave
     *  Room button twice"); the window goes at once, the leaving and the saved log are said in the chat. */
    boolean leaving;
    void stop() {
      if (done) { win.dispose(); return; }
      try { if (stop != null) Files.write(stop, new byte[0]); } catch (IOException ignored) { }
      if (proc == null) { done = true; win.dispose(); return; }
      if (!leaving && (bridged() || shown)) {
        leaving = true; halt.setEnabled(false); win.setVisible(false);
        GameModule.getGameModule().warn(I18n.t("ui.v4host.left", room));
      }
    }

    void finish(String fail) {
      done = true;
      OfferChannel.Listener ol = offer; if (ol != null) ol.failed(fail);
      if (bridged()) { CCNUEModule.bridgeOut = null; CCNUEModule.bridgeHits = false; }
      String saved = null;
      try {
        if (out != null && Files.isRegularFile(out)) {
          File dir = new File(AutoLog.defaultBase(), "v4 rooms"); dir.mkdirs();
          String stamp = new SimpleDateFormat("yyyy-MM-dd HH-mm").format(new Date());
          File f = new File(dir, room.replaceAll("[\\\\/:*?\"<>|]", "_") + " " + stamp + ".vlog");
          Files.copy(out, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
          saved = f.toString();
        }
      } catch (IOException e) { if (fail == null) fail = String.valueOf(e.getMessage()); }
      if (home != null) V4Launch.deleteTree(home.toFile());
      final String why = fail, where = saved;
      SwingUtilities.invokeLater(() -> {
        if (why != null) status.setText(I18n.t(play ? "ui.v4host.joinFailed" : hostCode != null || rejoinFile != null ? "ui.v4host.failed" : "ui.v4room.failed", why));
        else if (where != null) status.setText(I18n.t("ui.v4room.saved", where));
        if (leaving && why == null) { if (where != null) GameModule.getGameModule().warn(I18n.t("ui.v4room.saved", where)); win.dispose(); return; }
        if (why != null && !win.isVisible()) win.setVisible(true);   // hidden while playing: back with what went wrong
        if (!win.isVisible()) return;
        win.toFront();
      });
    }
  }
}

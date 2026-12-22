// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

import VASSAL.chat.Player;
import VASSAL.chat.Room;
import VASSAL.chat.ServerStatus;

import ccnue.ui.I18n;
import ccnue.ui.Tip;

/**
 * Join's tabs for the classic modules' rooms (Mark, 8 Dec 2026: "a tab per room set … the idea being that v5 rooms MIGHT
 * also be added", the "Ultimate Edition" tab first and chosen). Each set is one classic module, by the name the Vassal
 * server files its rooms under; a room picked is watched by UE's hidden player of that module (V4Watch). Only v4 is
 * offered now; v5 is one more entry here once UE has a hidden v5 player.
 */
final class LegacyRooms {
  private LegacyRooms() { }

  /** A set of classic rooms: its tab's text key, the module name the server lists its rooms under. */
  enum Set {
    V4("ui.join.tabV4", "Commands & Colors: Napoleonics", ccnue.legacy.V5Export.Target.V4),
    /** Epic v4 (Mark, 22 Dec 2026: "i will need an epicv4 interface"): two-player Epic battles; Grand Battles later. */
    EPIC("ui.join.tabEpic", "Commands & Colors: Napoleonics Epic & Grand Battles", ccnue.legacy.V5Export.Target.EPIC_V4);
    final String tabKey, moduleName; final ccnue.legacy.V5Export.Target target;
    Set(String tabKey, String moduleName, ccnue.legacy.V5Export.Target target) { this.tabKey = tabKey; this.moduleName = moduleName; this.target = target; }
    /** The set's classic module: the one chosen in Settings, else the newest in Vassal's module library; null without one. */
    File module() { return this == EPIC ? AutoLog.legacyModule(AutoLog.epic4Chosen, target) : v4Module(); }
    boolean epic() { return this == EPIC; }
  }

  /** The sets offered: v4 when a v4 module is chosen in Preferences or in Vassal's module library. */
  static List<Set> offered() {
    List<Set> l = new ArrayList<>();
    // the 12 days alpha: only for a developer, known by the code they entered (Mark, 21 Dec 2026)
    if (CCNUEModule.alpha() && !CCNUEModule.alphaDeveloper()) return l;
    for (Set st : Set.values()) if (st.module() != null) l.add(st);
    return l;
  }
  static File v4Module() { return AutoLog.legacyModule(AutoLog.v4Chosen, ccnue.legacy.V5Export.Target.V4); }

  /** A room as the server lists it: its name and who is in it. */
  static final class Row {
    final String name, players;
    Row(String name, String players) { this.name = name; this.players = players; }
    @Override public String toString() { return players.isEmpty() ? name : I18n.t("ui.joinLegacy.row", name, players); }
  }

  /** The tab: the set's open rooms (the server's public room list, read every 15 seconds off the event thread), a room
   *  name typed in for one the list does not show (a private server), the side the player holds there, and Watch. */
  static JComponent tab(Component owner, Set set, Runnable close) {
    DefaultListModel<Row> rows = new DefaultListModel<>();
    JList<Row> list = new JList<>(rows); list.setVisibleRowCount(7);
    JLabel state = new JLabel(I18n.t("ui.joinLegacy.loading"));
    JTextField typed = new JTextField(20);
    JComboBox<String> side = new JComboBox<>(new String[] { "Allies", "French" });
    JButton watch = new ccue.ui.ReadableButton(I18n.t("ui.join.watch")), shut = new ccue.ui.ReadableButton(I18n.t("ui.panel.cancel"));
    watch.setToolTipText(Tip.wrap(I18n.t("ui.v4room.tip")));
    Runnable go = () -> {
      String room = typed.getText().trim();
      if (room.isEmpty() && list.getSelectedValue() != null) room = list.getSelectedValue().name;
      if (room.isEmpty()) return;
      File v4 = set.module();
      if (v4 == null) { V4Launch.message(owner, I18n.t("ui.v4log.noModule"), true); return; }
      close.run();
      new V4Watch.Run(owner, v4, room, String.valueOf(side.getSelectedItem())).start();
    };
    JButton host = new ccue.ui.ReadableButton(I18n.t("ui.v4host.button"));
    host.setToolTipText(Tip.wrap(I18n.t("ui.v4host.tip")));
    host.addActionListener(e -> {
      File v4 = set.module();
      if (v4 == null) { V4Launch.message(owner, I18n.t("ui.v4log.noModule"), true); return; }
      Hosting h = askHost(owner, v4, set);
      if (h == null) return;
      close.run();
      V4Watch.Run.host(owner, v4, h.room, h.side, h.code, h.deck).start();
    });
    // rejoining the room of the v4 game on the board (Mark, 21 Dec 2026: "A resync is what is needed")
    JButton rejoin = new ccue.ui.ReadableButton(I18n.t("ui.v4host.rejoin"));
    rejoin.setToolTipText(Tip.wrap(I18n.t("ui.v4host.rejoinTip")));
    rejoin.setVisible(CCNUEModule.rejoinable() != null);
    rejoin.addActionListener(e -> {
      String room = typed.getText().trim();
      if (room.isEmpty() && list.getSelectedValue() != null) room = list.getSelectedValue().name;
      if (room.isEmpty()) return;
      String[] r = CCNUEModule.rejoinable(); if (r == null) return;
      File v4 = set.module();
      if (v4 == null) { V4Launch.message(owner, I18n.t("ui.v4log.noModule"), true); return; }
      java.nio.file.Path game;
      try { game = java.nio.file.Files.createTempDirectory("ccnue-rejoin").resolve("game.txt"); CCNUEModule.writeState(game); }
      catch (java.io.IOException ex) { V4Launch.message(owner, I18n.t("ui.v4host.failed", String.valueOf(ex.getMessage())), true); return; }
      close.run();
      V4Watch.Run.rejoin(owner, v4, room, r[1], r[0], game).start();
    });
    // playing in a room a v4 player opened (Mark, 21 Dec 2026, his live test: the v4 player hosted, and UE could only
    // watch): the hidden v4 player takes the side chosen, the room's game comes to the board
    JButton play = new ccue.ui.ReadableButton(I18n.t("ui.v4host.play"));
    play.setToolTipText(Tip.wrap(I18n.t("ui.v4host.playTip")));
    play.addActionListener(e -> {
      String room = typed.getText().trim();
      if (room.isEmpty() && list.getSelectedValue() != null) room = list.getSelectedValue().name;
      if (room.isEmpty()) return;
      File v4 = set.module();
      if (v4 == null) { V4Launch.message(owner, I18n.t("ui.v4log.noModule"), true); return; }
      close.run();
      V4Watch.Run.play(owner, v4, room, String.valueOf(side.getSelectedItem())).start();
    });
    watch.addActionListener(e -> go.run()); shut.addActionListener(e -> close.run());
    list.addListSelectionListener(e -> { if (!e.getValueIsAdjusting() && list.getSelectedValue() != null) typed.setText(""); });
    list.addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2) play.doClick(); } });   // (a double-click plays: Mark twice landed in Watch, 21 Dec 2026)

    Runnable fill = () -> new Thread(() -> {
      List<Row> got = null;
      try { got = rooms(set.moduleName); } catch (RuntimeException | LinkageError e) { got = null; }
      final List<Row> r = got;
      SwingUtilities.invokeLater(() -> {
        Row keep = list.getSelectedValue();
        rows.clear();
        if (r == null) { state.setText(I18n.t("ui.joinLegacy.unreachable")); return; }
        for (Row x : r) rows.addElement(x);
        state.setText(r.isEmpty() ? I18n.t("ui.joinLegacy.none") : " ");
        if (keep != null) for (int i = 0; i < rows.size(); i++) if (rows.get(i).name.equals(keep.name)) list.setSelectedIndex(i);
      });
    }, "ccnue-legacy-rooms").start();
    fill.run();
    Timer t = new Timer(15000, e -> fill.run()); t.start();

    JPanel p = new JPanel(new BorderLayout(8, 8)); p.setBorder(BorderFactory.createEmptyBorder(10, 4, 4, 4));
    JPanel top = new JPanel(new BorderLayout(0, 4));
    JLabel intro = new JLabel("<html><body style='width:480px'>" + I18n.t(set.epic() ? "ui.joinLegacy.introEpic" : "ui.joinLegacy.intro") + "</body></html>");
    top.add(intro, BorderLayout.NORTH); top.add(state, BorderLayout.SOUTH);
    p.add(top, BorderLayout.NORTH); p.add(new JScrollPane(list), BorderLayout.CENTER);
    JPanel south = new JPanel(new BorderLayout(0, 6));
    JPanel ask = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    ask.add(new JLabel(I18n.t("ui.joinLegacy.other"))); ask.add(typed); ask.add(new JLabel(I18n.t("ui.v4room.side"))); ask.add(side);
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT)); buttons.add(rejoin); buttons.add(play); buttons.add(host); buttons.add(watch); buttons.add(shut);
    south.add(ask, BorderLayout.NORTH); south.add(buttons, BorderLayout.SOUTH);
    p.add(south, BorderLayout.SOUTH);
    p.addHierarchyListener(e -> { if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.DISPLAYABILITY_CHANGED) != 0 && !p.isDisplayable()) t.stop(); });
    return p;
  }

  /** A v4 game to host: the battle, the player's v4 side ("French" or "Allies"), the deck and the room's name. */
  static final class Hosting {
    final String code, side, deck, room;
    Hosting(String code, String side, String deck, String room) { this.code = code; this.side = side; this.deck = deck; this.room = room; }
  }

  /** A battle this module and the v4 module both have, as the choice lists it. */
  static final class Battle {
    final ccnue.engine.Scenario sc; final String[] sides = new String[2], v4 = new String[2];
    Battle(ccnue.engine.Scenario sc) {
      this.sc = sc;
      ccnue.engine.Game g = new ccnue.engine.Game(sc, new java.util.Random(0));
      ccue.engine.Side[] order = { ccue.engine.Side.BOTTOM, ccue.engine.Side.TOP };
      for (int i = 0; i < 2; i++) {
        boolean french = false;
        for (ccnue.engine.Piece p : g.pieces()) if (p.side == order[i] && p.nation == ccnue.engine.Types.Nation.FRENCH) french = true;
        sides[i] = g.sideName(order[i]); v4[i] = french ? "French" : "Allies";
      }
      if (v4[0].equals(v4[1])) v4[1] = "French".equals(v4[0]) ? "Allies" : "French";   // as the hidden v4 player seats them (V4Play.v4sides)
    }
    @Override public String toString() { return sc.code + "  " + sc.name; }
  }

  /** The battles that have a set-up in this v4 module (its New Game menu), in this module's order. */
  static List<Battle> battles(File v4) { return battles(v4, Set.V4); }
  /** The battles of a set: v4's standard battles, or Epic v4's two-player Epic battles (Grand Battles to come). */
  static List<Battle> battles(File v4, Set set) {
    List<Battle> out = new ArrayList<>();
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(v4)) {
      for (String text : ccnue.engine.Scenario.builtIn()) {
        try {
          ccnue.engine.Scenario sc = ccnue.engine.Scenario.parse(text);
          if (sc.code.isEmpty() || ccnue.legacy.V5Export.setupName(z, sc.code) == null) continue;
          boolean epic = sc.code.startsWith("EPIC"), gb = sc.code.startsWith("GB");
          if (gb || epic != set.epic()) continue;   // (Epic v4 is its own module; Grand Battles, multiplayer, later)
          out.add(new Battle(sc));
        } catch (RuntimeException ignored) { /* a battle UE cannot set up here is left out */ }
      }
    } catch (java.io.IOException e) { return out; }
    return out;
  }

  /** Asks which battle to host, the player's side, the deck and the room's name; null if cancelled. */
  static Hosting askHost(Component owner, File v4) { return askHost(owner, v4, Set.V4); }
  static Hosting askHost(Component owner, File v4, Set set) {
    List<Battle> bs = battles(v4, set);
    if (bs.isEmpty()) { V4Launch.message(owner, I18n.t("ui.v4host.none"), true); return null; }
    JComboBox<Battle> battle = new JComboBox<>(bs.toArray(new Battle[0]));
    battle.setMaximumRowCount(20);
    JComboBox<String> side = new JComboBox<>();
    String[] deckCodes = { "BASE", "GMT75", "GMT90" };
    JComboBox<String> deck = new JComboBox<>(new String[] { I18n.t("ui.v4host.deckBase"), I18n.t("ui.v4host.deck75"), I18n.t("ui.v4host.deck90") });
    JTextField room = new JTextField(24);
    Runnable fill = () -> {
      Battle b = (Battle) battle.getSelectedItem(); if (b == null) return;
      int keep = Math.max(0, side.getSelectedIndex());
      side.removeAllItems(); side.addItem(b.sides[0]); side.addItem(b.sides[1]); side.setSelectedIndex(keep);
      room.setText(b.sc.name);
      String d = "BASE";
      try { ccnue.engine.Game g = new ccnue.engine.Game(b.sc, new java.util.Random(0)); d = g.deckName(); } catch (RuntimeException ignored) { }
      deck.setSelectedIndex(java.util.Arrays.asList(deckCodes).indexOf(d));
    };
    battle.addActionListener(e -> fill.run()); fill.run();
    deck.setEnabled(!set.epic());   // (Epic v4 plays GMT's 2026 deck: no choice)
    JPanel p = new JPanel(new java.awt.GridBagLayout());
    java.awt.GridBagConstraints c = new java.awt.GridBagConstraints();
    c.insets = new java.awt.Insets(4, 4, 4, 4); c.anchor = java.awt.GridBagConstraints.WEST; c.fill = java.awt.GridBagConstraints.HORIZONTAL;
    String[] labels = { "ui.v4host.battle", "ui.v4host.side", "ui.v4host.deck", "ui.v4host.room" };
    JComponent[] fields = { battle, side, deck, room };
    for (int i = 0; i < labels.length; i++) {
      c.gridy = i; c.gridx = 0; c.weightx = 0; p.add(new JLabel(I18n.t(labels[i])), c);
      c.gridx = 1; c.weightx = 1; p.add(fields[i], c);
    }
    c.gridy = labels.length; c.gridx = 0; c.gridwidth = 2;
    p.add(new JLabel("<html><body style='width:420px'>" + I18n.t("ui.v4host.intro") + "</body></html>"), c);
    if (JOptionPane.showConfirmDialog(owner, p, I18n.t("ui.v4host.title"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return null;
    Battle b = (Battle) battle.getSelectedItem();
    String name = room.getText().trim();
    if (b == null || name.isEmpty()) return null;
    return new Hosting(b.sc.code, b.v4[Math.max(0, side.getSelectedIndex())], deckCodes[Math.max(0, deck.getSelectedIndex())], name);
  }

  /** The open rooms of a module on the Vassal server (its public status list; the lobby left out), busiest first. */
  static List<Row> rooms(String moduleName) {
    ServerStatus st = new VASSAL.chat.CgiServerStatus();
    ServerStatus.ModuleSummary[] all = st.getStatus();
    if (all == null) return null;
    List<Row> out = new ArrayList<>();
    for (ServerStatus.ModuleSummary m : all) {
      if (m == null || !moduleName.equals(m.getModuleName())) continue;
      for (Room r : m.getRooms()) {
        if (r == null || r.getName() == null || "Main Room".equals(r.getName())) continue;
        List<String> who = new ArrayList<>();
        for (Player pl : r.getPlayerList()) if (pl != null && pl.getName() != null) who.add(pl.getName());
        out.add(new Row(r.getName(), String.join(", ", who)));
      }
    }
    out.sort((a, b) -> b.players.length() - a.players.length());
    return out;
  }
}

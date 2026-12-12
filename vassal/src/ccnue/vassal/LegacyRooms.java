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
    V4("ui.join.tabV4", "Commands & Colors: Napoleonics");
    final String tabKey, moduleName;
    Set(String tabKey, String moduleName) { this.tabKey = tabKey; this.moduleName = moduleName; }
  }

  /** The sets offered: v4 when a v4 module is chosen in Preferences or in Vassal's module library. */
  static List<Set> offered() {
    List<Set> l = new ArrayList<>();
    if (v4Module() != null) l.add(Set.V4);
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
      File v4 = v4Module();
      if (v4 == null) { V4Launch.message(owner, I18n.t("ui.v4log.noModule"), true); return; }
      close.run();
      new V4Watch.Run(owner, v4, room, String.valueOf(side.getSelectedItem())).start();
    };
    watch.addActionListener(e -> go.run()); shut.addActionListener(e -> close.run());
    list.addListSelectionListener(e -> { if (!e.getValueIsAdjusting() && list.getSelectedValue() != null) typed.setText(""); });
    list.addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2) go.run(); } });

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
    JLabel intro = new JLabel("<html><body style='width:480px'>" + I18n.t("ui.joinLegacy.intro") + "</body></html>");
    top.add(intro, BorderLayout.NORTH); top.add(state, BorderLayout.SOUTH);
    p.add(top, BorderLayout.NORTH); p.add(new JScrollPane(list), BorderLayout.CENTER);
    JPanel south = new JPanel(new BorderLayout(0, 6));
    JPanel ask = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    ask.add(new JLabel(I18n.t("ui.joinLegacy.other"))); ask.add(typed); ask.add(new JLabel(I18n.t("ui.v4room.side"))); ask.add(side);
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT)); buttons.add(watch); buttons.add(shut);
    south.add(ask, BorderLayout.NORTH); south.add(buttons, BorderLayout.SOUTH);
    p.add(south, BorderLayout.SOUTH);
    p.addHierarchyListener(e -> { if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.DISPLAYABILITY_CHANGED) != 0 && !p.isDisplayable()) t.stop(); });
    return p;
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

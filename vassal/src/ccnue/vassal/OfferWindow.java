package ccnue.vassal;

import ccnue.engine.Scenario;
import ccnue.ui.I18n;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** The Offer screen (Mark, 28 Dec 2026: "Build Offer and Join … for v4 generally"; "how to deselect offering?"): the
 *  battle on the board goes up on every ticked channel that can play it; the first opponent to arrive takes it and the
 *  others are withdrawn. Each channel has a tick box, remembered between sessions; unticking one withdraws just that
 *  channel, Withdraw offer withdraws them all. */
final class OfferWindow {
  /** The channels a build adds besides v4 rooms (the dev copy's Yuki site): each is asked whether it can play. */
  static final List<java.util.function.Supplier<OfferChannel>> extra = new ArrayList<>();

  /** Every channel this player has. */
  static List<OfferChannel> channels() {
    List<OfferChannel> l = new ArrayList<>();
    if (CCNUEModule.alpha() && !CCNUEModule.alphaDeveloper()) return l;   // (the 12 days alpha: a developer's only, as the v4 rooms)
    if (VASSAL.build.GameModule.getGameModule() != null && OnlineTable.server() != null && !OnlineTable.direct()) l.add(new UeChannel());
    l.addAll(V4Channel.available());
    for (java.util.function.Supplier<OfferChannel> s : extra) { OfferChannel c = s.get(); if (c != null) l.add(c); }
    return l;
  }
  /** Can any channel play this battle at this side (the browser's Where › Offer)? */
  static boolean any(Scenario sc, int side) {
    for (OfferChannel c : channels()) if (c.canPlay(sc, side)) return true;
    return false;
  }

  // the unticked channels, by id, in the module's own settings (hidden: no row in the Settings window)
  static VASSAL.configure.StringConfigurer offPref() {
    VASSAL.build.GameModule gm = VASSAL.build.GameModule.getGameModule();
    if (gm == null) return null;
    VASSAL.configure.Configurer c = gm.getPrefs().getOption("ccnue.OFFER_OFF");
    if (c instanceof VASSAL.configure.StringConfigurer) return (VASSAL.configure.StringConfigurer) c;
    VASSAL.configure.StringConfigurer s = new VASSAL.configure.StringConfigurer("ccnue.OFFER_OFF", null, "");
    gm.getPrefs().addOption(null, s);
    return s;
  }
  static Set<String> off() {
    VASSAL.configure.StringConfigurer s = offPref();
    Set<String> o = new HashSet<>();
    if (s != null && s.getValueString() != null) for (String x : s.getValueString().split(",")) if (!x.trim().isEmpty()) o.add(x.trim());
    return o;
  }
  static void setOff(Set<String> o) {
    VASSAL.configure.StringConfigurer s = offPref(); if (s == null) return;
    s.setValue(String.join(",", new TreeSet<>(o))); CCNUEModule.savePrefs();
  }

  final Scenario sc; final int side;
  final JDialog win;
  final JLabel status = new JLabel(" ");
  final Map<OfferChannel, JCheckBox> ticks = new LinkedHashMap<>();
  final Map<OfferChannel, JLabel> states = new LinkedHashMap<>();
  final Set<OfferChannel> live = new HashSet<>();
  OfferChannel taken;
  final JButton withdraw = new ccue.ui.ReadableButton(I18n.t("ui.offer.withdraw"));

  OfferWindow(Component owner, Scenario sc, int side) {
    this.sc = sc; this.side = side;
    Window w = owner instanceof Window ? (Window) owner : owner == null ? null : SwingUtilities.getWindowAncestor(owner);
    win = new JDialog(w, I18n.t("ui.offer.title"), Dialog.ModalityType.MODELESS);
    JPanel c = new JPanel(new BorderLayout(0, 10)); c.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
    c.add(new JLabel("<html><body style='width:420px'>" + I18n.t("ui.offer.intro", sc.name) + "</body></html>"), BorderLayout.NORTH);
    JPanel rows = new JPanel(new GridBagLayout());
    GridBagConstraints g = new GridBagConstraints(); g.insets = new Insets(3, 2, 3, 8); g.anchor = GridBagConstraints.WEST;
    Set<String> off = off(); int y = 0;
    for (OfferChannel ch : channels()) {
      if (!ch.canPlay(sc, side)) continue;
      JCheckBox t = new JCheckBox(ch.name(), !off.contains(ch.id())); t.setOpaque(false);
      JLabel st = new JLabel(" ");
      t.addActionListener(e -> {
        Set<String> o = off(); if (t.isSelected()) o.remove(ch.id()); else o.add(ch.id()); setOff(o);
        if (taken != null) return;
        if (t.isSelected()) put(ch); else pull(ch);
      });
      ticks.put(ch, t); states.put(ch, st);
      g.gridy = y++; g.gridx = 0; rows.add(t, g); g.gridx = 1; g.weightx = 1; rows.add(st, g); g.weightx = 0;
    }
    c.add(rows, BorderLayout.CENTER);
    JPanel south = new JPanel(new BorderLayout(0, 6));
    south.add(status, BorderLayout.NORTH);
    JPanel b = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); b.add(withdraw); south.add(b, BorderLayout.SOUTH);
    c.add(south, BorderLayout.SOUTH);
    withdraw.addActionListener(e -> withdrawAll());
    win.setContentPane(c); win.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    win.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosing(java.awt.event.WindowEvent e) { if (taken == null) withdrawAll(); else win.dispose(); } });
    win.pack(); win.setLocationRelativeTo(w);
  }

  /** Opens the screen and puts the offer up on every ticked channel. */
  static OfferWindow open(Component owner, Scenario sc, int side) {
    OfferWindow o = new OfferWindow(owner, sc, side);
    if (o.ticks.isEmpty()) { V4Launch.message(owner, I18n.t("ui.offer.none"), true); return null; }
    o.win.setVisible(true);
    for (Map.Entry<OfferChannel, JCheckBox> e : o.ticks.entrySet()) if (e.getValue().isSelected()) o.put(e.getKey());
    o.sum();
    return o;
  }

  void put(OfferChannel ch) {
    if (live.contains(ch)) return;
    live.add(ch); states.get(ch).setText(I18n.t("ui.offer.opening"));
    ch.offer(sc, side, new OfferChannel.Listener() {
      @Override public void opened(OfferChannel.Invitation inv) { later(() -> { if (live.contains(ch)) states.get(ch).setText(I18n.t("ui.offer.open", inv.text)); }); }
      @Override public void seated(String who) { later(() -> arrived(ch, who)); }
      @Override public void begun() { later(() -> { if (ch == taken) win.dispose(); }); }
      @Override public void failed(String why) { later(() -> { live.remove(ch); if (ch == taken) { taken = null; status.setText(why == null ? " " : why); }
        states.get(ch).setText(why == null ? I18n.t("ui.offer.withdrawn") : I18n.t("ui.offer.failed", why)); sum(); }); }
    });
    sum();
  }
  void pull(OfferChannel ch) {
    if (!live.remove(ch)) return;
    ch.withdraw(); states.get(ch).setText(I18n.t("ui.offer.withdrawn")); sum();
  }
  /** The first opponent to arrive takes the battle: every other channel is withdrawn. */
  void arrived(OfferChannel ch, String who) {
    if (taken != null || !live.contains(ch)) return;
    taken = ch;
    for (OfferChannel o : new ArrayList<>(live)) if (o != ch && live.remove(o)) { o.lost(); states.get(o).setText(I18n.t("ui.offer.withdrawn")); }
    ch.chosen();
    for (JCheckBox t : ticks.values()) t.setEnabled(false);
    states.get(ch).setText(who == null || who.isEmpty() ? I18n.t("ui.offer.taken") : I18n.t("ui.offer.takenBy", who));
    status.setText(I18n.t("ui.offer.takenNote", ch.name()));
    withdraw.setText(I18n.t("ui.offer.close"));
  }
  void withdrawAll() {
    if (taken != null) { win.dispose(); return; }
    for (OfferChannel o : new ArrayList<>(live)) pull(o);
    win.dispose();
  }
  void sum() { if (taken == null) status.setText(live.isEmpty() ? I18n.t("ui.offer.nothing") : I18n.t("ui.offer.waiting")); }
  static void later(Runnable r) { SwingUtilities.invokeLater(r); }
}

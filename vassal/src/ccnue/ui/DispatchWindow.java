// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.ui.Tip;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Board.Flank;
import ccue.engine.Side;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.*;

/**
 * Dispatches (Community option, Mark Benson's pilot expansion): the window a player opens from More… or that opens
 * by itself when a Dispatch reaches his seat.
 * <ul>
 * <li>The Commander in Chief: where his marker is (chosen before the first Command card, eight players), and for each
 *     Corps Commander the Dispatch prepared, on its way or received; during the opposing side's turn he prepares one for
 *     each, from the Dispatches still in the deck, with a note (1-3 locations and the units to prioritise) or, for Special
 *     Orders, a written order of up to 15 words.</li>
 * <li>A Corps Commander: the Dispatch he holds (the card's text and the note), or none.</li>
 * <li>Everyone: how many Dispatches are on their way, and where (the cards lie face down on the table).</li>
 * </ul>
 */
final class DispatchWindow {
  private DispatchWindow() {}
  private static JDialog open;
  /** Closes the window, if open (a game closed: GameWindows). */
  static void close() { if (open != null) { open.dispose(); open = null; } }
  /** The Dispatches already announced to this player (each opens the window once). */
  static final Set<String> announced = new HashSet<>();

  static void show(GamePanel panel) {
    if (open != null) open.dispose();
    Window owner = SwingUtilities.getWindowAncestor(panel);
    JDialog d = new JDialog(owner instanceof Frame ? (Frame) owner : null, I18n.t("ui.dsp.title"), false);
    open = d;
    JPanel body = new JPanel(); body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS)); body.setBorder(new EmptyBorder(8, 10, 8, 10));
    body.setBackground(new Color(0xf6eedb));
    Game g = panel.c.game();
    if (g != null) for (Side s : Side.values()) if (panel.c.canAct(s)) {
      if (panel.c.holdsSeat(s, "CIC")) body.add(cicPart(panel, g, s, d));
      for (String seat : Dispatches.recipients(g)) if (!"CIC".equals(seat) && panel.c.holdsSeat(s, seat) && !panel.c.holdsSeat(s, "CIC")) body.add(seatPart(g, s, seat));
    }
    if (g != null) body.add(publicPart(g));
    JScrollPane sp = new JScrollPane(body); sp.setBorder(null);
    d.setContentPane(sp); d.pack();
    d.setSize(Math.min(900, d.getWidth() + 24), Math.min(720, d.getHeight() + 8));
    d.setLocationRelativeTo(panel); d.setVisible(true);
  }
  /** After every change: a Dispatch that has just reached a seat this player holds opens the window, once. */
  static void announce(GamePanel panel) {
    Game g = panel.c.game(); if (g == null || !Dispatches.on(g)) return;
    for (Side s : Side.values()) {
      if (!panel.c.canAct(s) || panel.c.holdsSeat(s, "CIC")) continue;
      for (String seat : Dispatches.recipients(g)) {
        if (!panel.c.holdsSeat(s, seat)) continue;
        Dispatches.D r = Dispatches.received(g, s, seat);
        if (r != null && announced.add(s + ":" + r.id)) { panel.flash(I18n.t("ui.dsp.arrived")); SwingUtilities.invokeLater(() -> show(panel)); return; }
      }
    }
  }

  static String cardName(Dispatches.Card c) { return I18n.t("dsp.card." + c.name()); }
  static String cardText(Dispatches.Card c) { return I18n.t("dsp.text." + c.name()); }
  static JLabel head(String t) { JLabel l = new JLabel(t); l.setFont(new Font("Serif", Font.BOLD, 15)); l.setForeground(new Color(0x6b2f1e)); l.setAlignmentX(0f); l.setBorder(new EmptyBorder(6, 0, 4, 0)); return l; }
  static JLabel text(String t) { JLabel l = new JLabel("<html><div style='width:520px'>" + t + "</div></html>"); l.setAlignmentX(0f); return l; }

  static String where(Game g, Dispatches.D d) {
    if (d.prepared()) return I18n.t("ui.dsp.prepared");
    if (d.received()) return I18n.t("ui.dsp.received");
    return I18n.t(d.hops == 1 ? "ui.dsp.upright" : "ui.dsp.sideways");
  }
  static String noteHtml(Dispatches.D d) { return d.note.isEmpty() ? "" : "<br><i>" + esc(d.note) + "</i>"; }
  static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

  static JComponent cicPart(GamePanel panel, Game g, Side s, JDialog dlg) {
    JPanel p = new JPanel(); p.setOpaque(false); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS)); p.setAlignmentX(0f);
    p.add(head(I18n.t("ui.dsp.cicHead", I18n.side(g, s))));
    Flank at = Dispatches.cicAt(g, s);
    JPanel mk = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0)); mk.setOpaque(false); mk.setAlignmentX(0f);
    mk.add(new JLabel(I18n.t("ui.dsp.marker")));
    if (!g.battleBegunPublic() && g.players() != 6) {
      JComboBox<String> f = new JComboBox<>(new String[] { I18n.t("flank.LEFT"), I18n.t("flank.CENTER"), I18n.t("flank.RIGHT") });
      Flank[] fl = { Flank.LEFT, Flank.CENTER, Flank.RIGHT };
      f.setSelectedIndex(Arrays.asList(fl).indexOf(at));
      f.addActionListener(e -> { panel.act(new Action(Action.Type.SETTING, s.name(), "DSP_CIC", fl[f.getSelectedIndex()].name())); show(panel); });
      mk.add(f);
    } else mk.add(new JLabel("<html><b>" + I18n.t("flank." + at) + "</b></html>"));
    p.add(mk);
    if (Dispatches.councilInPlay(g, s)) p.add(text(I18n.t("ui.dsp.councilBlocks")));
    boolean may = Dispatches.mayPrepare(g, s);
    if (!may && !Dispatches.councilInPlay(g, s)) p.add(text(I18n.t("ui.dsp.notNow")));
    for (String seat : Dispatches.recipients(g)) {
      JPanel row = new JPanel(); row.setLayout(new BoxLayout(row, BoxLayout.Y_AXIS)); row.setOpaque(false); row.setAlignmentX(0f);
      row.setBorder(new CompoundBorder(new MatteBorder(1, 0, 0, 0, new Color(0xb89a68)), new EmptyBorder(4, 0, 4, 0)));
      int dist = Dispatches.distance(g, s, seat);
      row.add(text("<b>" + I18n.t("seat." + seat) + "</b> — " + I18n.t("ui.dsp.dist" + Math.min(2, dist))));
      Dispatches.D prep = null;
      for (Dispatches.D d : Dispatches.live(g, s)) if (d.to.equals(seat)) {
        row.add(text("• " + cardName(d.card) + ": " + where(g, d) + noteHtml(d)));
        if (d.prepared()) prep = d;
      }
      if (may) {
        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2)); form.setOpaque(false); form.setAlignmentX(0f);
        JComboBox<String> card = new JComboBox<>(); List<Dispatches.Card> cards = new ArrayList<>();
        for (Dispatches.Card c : Dispatches.Card.values()) {
          int n = Dispatches.available(g, s, c) + (prep != null && prep.card == c ? 1 : 0);
          if (n > 0) { cards.add(c); card.addItem(cardName(c) + " (" + n + ")"); }
        }
        JTextField where = new JTextField(16); where.setToolTipText(Tip.wrap(I18n.t("ui.dsp.whereTip")));
        JComboBox<String> units = new JComboBox<>(new String[] { I18n.t("ui.dsp.unitsAny"), I18n.t("ui.dsp.unitsInf"), I18n.t("ui.dsp.unitsCav"), I18n.t("ui.dsp.unitsArt") });
        JTextField orders = new JTextField(24); orders.setToolTipText(Tip.wrap(I18n.t("ui.dsp.ordersTip")));
        Runnable sync = () -> { int i = card.getSelectedIndex(); boolean so = i >= 0 && cards.get(i) == Dispatches.Card.SPECIAL_ORDERS; orders.setVisible(so); form.revalidate(); };
        if (prep != null && cards.contains(prep.card)) card.setSelectedIndex(cards.indexOf(prep.card));   // the one prepared, to change or keep
        card.addActionListener(e -> sync.run());
        card.setToolTipText(Tip.wrap(I18n.t("ui.dsp.cardTip")));
        JButton send = new ccue.ui.ReadableButton(I18n.t(prep == null ? "ui.dsp.prepare" : "ui.dsp.replace"));
        send.addActionListener(e -> {
          int i = card.getSelectedIndex(); if (i < 0) return;
          Dispatches.Card c = cards.get(i);
          String note;
          if (c == Dispatches.Card.SPECIAL_ORDERS) {
            note = orders.getText().trim();
            if (note.split("\\s+").length > 15) { JOptionPane.showMessageDialog(dlg, I18n.t("ui.dsp.tooLong")); return; }
          } else {
            String w = where.getText().trim(); String u = units.getSelectedIndex() == 0 ? "" : units.getSelectedItem().toString();
            note = w.isEmpty() ? u : u.isEmpty() ? w : w + " — " + u;
          }
          panel.act(new Action(Action.Type.SETTING, s.name(), "DSP_PREP", seat, c.name(), Dispatches.clean(note)));
          show(panel);
        });
        form.add(card); form.add(new JLabel(I18n.t("ui.dsp.where"))); form.add(where); form.add(units); form.add(orders); form.add(send);
        if (prep != null) {
          JButton w = new ccue.ui.ReadableButton(I18n.t("ui.dsp.withdraw"));
          w.addActionListener(e -> { panel.act(new Action(Action.Type.SETTING, s.name(), "DSP_CANCEL", seat)); show(panel); });
          form.add(w);
        }
        sync.run();
        row.add(form);
      }
      p.add(row);
    }
    return p;
  }

  static JComponent seatPart(Game g, Side s, String seat) {
    JPanel p = new JPanel(); p.setOpaque(false); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS)); p.setAlignmentX(0f);
    p.add(head(I18n.t("ui.dsp.seatHead", I18n.t("seat." + seat))));
    Dispatches.D r = Dispatches.received(g, s, seat);
    if (r == null) p.add(text(I18n.t("ui.dsp.none")));
    else {
      JLabel card = text("<div style='border:2px solid #5a3a1e; background:#f3e7c9; padding:8px'><b style='font-size:13pt'>" + cardName(r.card)
          + "</b><br>" + cardText(r.card) + (r.note.isEmpty() ? "" : "<br><br><b>" + I18n.t("ui.dsp.note") + "</b> " + esc(r.note)) + "</div>");
      p.add(card);
    }
    int coming = 0; for (Dispatches.D d : Dispatches.live(g, s)) if (d.to.equals(seat) && !d.prepared() && !d.received()) coming++;
    if (coming > 0) p.add(text(I18n.t("ui.dsp.coming", coming)));
    String cw = Dispatches.councilWith(g, s);
    if (seat.equals(cw)) p.add(text("<b>" + I18n.t("ui.dsp.inCouncil") + "</b>"));
    return p;
  }

  static JComponent publicPart(Game g) {
    JPanel p = new JPanel(); p.setOpaque(false); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS)); p.setAlignmentX(0f);
    p.add(head(I18n.t("ui.dsp.tableHead")));
    for (Side s : Side.values()) {
      int up = 0, side = 0;
      for (Dispatches.D d : Dispatches.live(g, s)) { if (d.hops == 1) up++; if (d.hops == 2) side++; }
      String cw = Dispatches.councilWith(g, s);
      p.add(text(I18n.t("ui.dsp.tableLine", I18n.side(g, s), I18n.t("flank." + Dispatches.cicAt(g, s)), up, side)
          + (cw != null ? " " + I18n.t("ui.dsp.councilWith", I18n.t("seat." + cw)) : "")));
    }
    p.add(text("<i>" + I18n.t("ui.dsp.rulesNote") + "</i>"));
    return p;
  }
}

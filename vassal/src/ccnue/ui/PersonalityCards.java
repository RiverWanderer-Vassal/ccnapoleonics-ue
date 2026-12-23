// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccue.engine.Side;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.*;

/**
 * Leaders of Honor (Inspired Tacticians, a Community option): a Leader of Honor's Personality card in a small window of
 * its own over the battlefield (Mark, 6 Nov 2026). Opened from the leader's block (right-click: "Personality card") or
 * from his row on the Leaders of Honor panel.
 * <ul>
 * <li>The card as printed (tools/make_loh_cards.py: pc_&lt;Name&gt;_F.png and _B.png), the side in play: Front or
 *     Fatigued; its state (Coup de Main used, a tucked card, out of play) on a strip below it.</li>
 * <li>A tab in the corner shows the other side, small, while the pointer rests on it.</li>
 * <li>The actions the card offers now (Signature Action, Coup de Main, Leader Bonus Orders, Reposition, Death or Glory,
 *     Recover, Lucky Generals, the reactions) are buttons on the card: the same choices as the prompt's.</li>
 * <li>Drag it anywhere by the card; × closes it. Each card reopens where it was left.</li>
 * </ul>
 */
final class PersonalityCards {
  static final int W = 480, H = 320;
  private final GamePanel panel;
  private final Map<Integer, Window> open = new LinkedHashMap<>();
  /** Where each leader's card was last left, on screen. */
  private static final Map<String, Point> placed = new HashMap<>();

  PersonalityCards(GamePanel panel) { this.panel = panel; }

  /** The card at W x H, drawn from its full picture on a scaled (HiDPI) screen, so it stays sharp there (#ccnue, Allan,
   *  23 Dec 2026: "the Ney card looks a bit blurry"; it was scaled down to W x H first, then the screen scaled it up). */
  static Icon sharp(BufferedImage im) {
    Image small = im.getScaledInstance(W, H, Image.SCALE_SMOOTH);
    new ImageIcon(small);   // loaded now, not at the first paint
    return new Icon() {
      @Override public int getIconWidth() { return W; }
      @Override public int getIconHeight() { return H; }
      @Override public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = (Graphics2D) g.create();
        double s = g2.getTransform().getScaleX();
        if (s > 1.05) { g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY); g2.drawImage(im, x, y, W, H, null); }
        else g2.drawImage(small, x, y, c);
        g2.dispose();
      }
    };
  }
  static BufferedImage image(String name, boolean back) { return Art.get("pc_" + HonorPanel.key(name) + (back ? "_B" : "_F") + ".png"); }

  /** The card's row in the game's list (side, name, leader, fatigued, coupUsed, out, ...), or null. */
  Object[] row(int leader) {
    Game g = panel.c.game(); if (g == null) return null;
    for (Object[] r : g.honorCards()) { Piece l = (Piece) r[2]; if (l != null && l.id == leader) return r; }
    return null;
  }
  boolean has(int leader) { return row(leader) != null; }

  void open(int leader) {
    Window w = open.get(leader);
    if (w != null) { w.toFront(); return; }
    Object[] r = row(leader); if (r == null) return;
    Window owner = SwingUtilities.getWindowAncestor(panel);
    JDialog d = new JDialog(owner instanceof Frame ? (Frame) owner : null, false);
    d.setUndecorated(true); d.setFocusableWindowState(false);
    CardView v = new CardView(leader, (String) r[1], d);
    d.setContentPane(v); d.pack();
    Point p = placed.get((String) r[1]);
    if (p == null) {   // first time: over the battlefield's upper left, cascading
      Point o = panel.getLocationOnScreen(); p = new Point(o.x + 40 + 24 * open.size(), o.y + 60 + 24 * open.size());
    }
    d.setLocation(p); d.setVisible(true);
    open.put(leader, d);
    d.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { open.remove(leader); } });
  }
  void closeAll() { for (Window w : new ArrayList<>(open.values())) w.dispose(); open.clear(); }
  /** After every change in the game: each open card shows its state and the actions it offers now. */
  void refresh() {
    for (Map.Entry<Integer, Window> e : new ArrayList<>(open.entrySet())) {
      if (row(e.getKey()) == null) { e.getValue().dispose(); continue; }
      Container cp = ((JDialog) e.getValue()).getContentPane();
      if (cp instanceof CardView) ((CardView) cp).update();
    }
  }

  /** The prompt's options that belong to this leader's card. */
  List<String> actions(int leader) {
    List<String> l = new ArrayList<>();
    Game g = panel.c.game(); if (g == null) return l;
    Decision d = g.decision();
    if (d == null || d.kind != Decision.Kind.RESPOND || d.side == null || !panel.c.canAct(d.side)) return l;
    String id = String.valueOf(leader);
    for (String o : d.options) {
      String[] f = GamePanel.bare(o).split(":");
      if (f[0].equals("LOH") && f.length >= 3 && f[2].equals(id)) l.add(o);
      else if ((f[0].equals("RECOVER") || f[0].equals("PAY")) && f.length >= 2 && f[1].equals(id)) l.add(o);
      else if (f[0].equals("BB") && f.length >= 4 && f[1].equals("LOH") && f[3].equals(id)) l.add(o);
      else if (o.equals("LUCKY") && d.pieces.contains(leader)) l.add(o);
    }
    return l;
  }

  final class CardView extends JPanel {
    final int leader; final String name; final JDialog dlg;
    final JLabel face = new JLabel(), state = new JLabel(), tab = new JLabel();
    final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
    Point grab;
    CardView(int leader, String name, JDialog dlg) {
      super(new BorderLayout());
      this.leader = leader; this.name = name; this.dlg = dlg;
      setBackground(new Color(0xf3ecd8));
      setBorder(new CompoundBorder(new LineBorder(new Color(0x5a4a2a), 2), new EmptyBorder(4, 4, 4, 4)));
      JLayeredPane lp = new JLayeredPane(); lp.setPreferredSize(new Dimension(W, H));
      face.setBounds(0, 0, W, H); lp.add(face, JLayeredPane.DEFAULT_LAYER);
      JButton close = new ccue.ui.ReadableButton("×"); close.setMargin(new Insets(0, 6, 0, 6)); close.setFocusable(false);
      close.setToolTipText(I18n.t("ui.pc.close")); close.setBounds(W - 30, 4, 26, 22);
      close.addActionListener(e -> dlg.dispose());
      lp.add(close, JLayeredPane.PALETTE_LAYER);
      tab.setOpaque(true); tab.setBackground(new Color(0x5a4a2a)); tab.setForeground(new Color(0xf3ecd8));
      tab.setFont(new Font("SansSerif", Font.BOLD, 10)); tab.setHorizontalAlignment(SwingConstants.CENTER);
      tab.setBounds(4, H - 22, 92, 18); lp.add(tab, JLayeredPane.PALETTE_LAYER);
      tab.addMouseListener(new MouseAdapter() {   // the other side, small, while the pointer rests on the tab
        @Override public void mouseEntered(MouseEvent e) {
          BufferedImage other = image(name, !fatigued()); if (other == null) return;
          Point p = new Point(0, 0); SwingUtilities.convertPointToScreen(p, tab);
          Magnifier.show(tab, "pcflip" + leader + fatigued(), Magnifier.card(other, W / 2), new Point(p.x, p.y - H / 2 - 20));
        }
        @Override public void mouseExited(MouseEvent e) { Magnifier.hide(); }
      });
      MouseAdapter drag = new MouseAdapter() {   // drag the card by its face
        @Override public void mousePressed(MouseEvent e) { grab = e.getPoint(); }
        @Override public void mouseDragged(MouseEvent e) {
          if (grab == null) return;
          Point s = e.getLocationOnScreen(); Point to = new Point(s.x - grab.x - 6, s.y - grab.y - 6);
          dlg.setLocation(to); placed.put(name, to);
        }
        @Override public void mouseReleased(MouseEvent e) { grab = null; }
      };
      face.addMouseListener(drag); face.addMouseMotionListener(drag);
      add(lp, BorderLayout.CENTER);
      JPanel south = new JPanel(new BorderLayout()); south.setOpaque(false);
      state.setFont(new Font("SansSerif", Font.PLAIN, 11)); state.setBorder(new EmptyBorder(2, 4, 0, 4));
      buttons.setOpaque(false);
      south.add(state, BorderLayout.NORTH); south.add(buttons, BorderLayout.CENTER);
      add(south, BorderLayout.SOUTH);
      update();
    }
    boolean fatigued() { Object[] r = row(leader); return r != null && (Boolean) r[3]; }
    void update() {
      Object[] r = row(leader); if (r == null) return;
      boolean fat = (Boolean) r[3], coup = (Boolean) r[4], out = (Boolean) r[5], tucked = (Boolean) r[10];
      BufferedImage im = image(name, fat);
      if (im != null) face.setIcon(sharp(im));
      else { face.setIcon(null); face.setText("<html><div style='padding:12px'><b>" + name + "</b><br>" + I18n.t("ui.pc.noArt") + "</div></html>"); face.setVerticalAlignment(SwingConstants.TOP); }
      tab.setText(I18n.t(fat ? "ui.pc.showFront" : "ui.pc.showFatigued"));
      tab.setBounds(4, H - 22, tab.getPreferredSize().width + 16, 18);
      Piece ld = (Piece) r[2];
      String s = (ld != null && ld.name != null ? ld.name : name) + " — " + (out ? I18n.t("ui.loh.out") : fat ? I18n.t("ui.loh.fatigued") : I18n.t("ui.loh.front"));
      if (!out && coup) s += " · " + I18n.t("ui.loh.coupUsed");
      if (!out && tucked) s += " · " + I18n.t("ui.loh.tucked");
      state.setText(s);
      buttons.removeAll();
      Game g = panel.c.game(); Decision d = g == null ? null : g.decision();
      for (String o : actions(leader)) {
        JButton b = new ccue.ui.ReadableButton(GamePanel.respondLabel(g, d, o)); b.setFocusable(false);
        b.setFont(b.getFont().deriveFont(11f));
        b.addActionListener(e -> panel.act(new Action(Action.Type.RESPOND, o)));
        buttons.add(b);
      }
      buttons.setVisible(buttons.getComponentCount() > 0);
      revalidate(); repaint(); dlg.pack();
    }
  }
}

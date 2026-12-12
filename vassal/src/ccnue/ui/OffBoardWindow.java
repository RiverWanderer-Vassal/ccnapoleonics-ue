// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Rules OFF (Mark, 17 Nov 2026): the units and Leaders off the battlefield, as a palette: each is dragged onto a hex to
 * bring it back (BoardCanvas.recall: one taken from the Victory Banner track gives its banner back). Only pieces that have
 * left the battlefield are offered: building a scenario, with any piece of any army, is a later phase.
 */
final class OffBoardWindow {
  static final String FLAVOR = "ccnue-recall:";
  private static JDialog win;
  private static JPanel body;
  private static GamePanel panel;

  static boolean isOpen() { return win != null && win.isShowing(); }
  static void toggle(GamePanel p) {
    if (isOpen()) { win.dispose(); win = null; return; }
    panel = p;
    win = new JDialog(SwingUtilities.getWindowAncestor(p), I18n.t("ui.rulesOff.offBoard"), Dialog.ModalityType.MODELESS);
    win.setFocusableWindowState(false);
    body = new JPanel(); body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS)); body.setBorder(new EmptyBorder(8, 10, 10, 10));
    body.setBackground(new Color(0x2b, 0x30, 0x2a));
    JScrollPane sp = new JScrollPane(body, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER); sp.setBorder(null); sp.getVerticalScrollBar().setUnitIncrement(16);
    win.setContentPane(sp);
    fill();
    win.setSize(380, 460);
    Window w = SwingUtilities.getWindowAncestor(p);
    if (w != null) win.setLocation(w.getX() + 60, w.getY() + 120);
    win.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { win = null; } });
    win.setVisible(true);
  }
  /** Brought up to date (each refresh of the panel); closed when the rules are back on. */
  static void refresh(GamePanel p) {
    if (!isOpen()) return;
    Game g = p.c.game();
    if (g == null || !p.board.rulesOffTools()) { win.dispose(); win = null; return; }
    fill();
  }
  private static void fill() {
    Game g = panel.c.game(); if (g == null) return;
    body.removeAll();
    JLabel how = new JLabel("<html><body style='width:290px'>" + I18n.t("ui.rulesOff.offBoardHow") + "</body></html>");
    how.setForeground(new Color(230, 225, 205)); how.setAlignmentX(0f); body.add(how); body.add(Box.createVerticalStrut(8));
    Set<Integer> onTrack = new HashSet<>();
    for (Side s : Side.values()) for (Game.BannerMark m : g.bannerTrack(s)) if (m.pieceId > 0) onTrack.add(m.pieceId);
    boolean any = false;
    for (Side s : Side.values()) {
      List<Piece> gone = new ArrayList<>();
      for (Piece p : g.pieces()) if (p.gone && p.side == s && (panel.c.canAct(s) || panel.board.manualAll(g))) gone.add(p);
      if (gone.isEmpty()) continue;
      any = true;
      JLabel head = new JLabel(I18n.side(g, s)); head.setFont(head.getFont().deriveFont(Font.BOLD, 13f));
      head.setForeground(BoardCanvas.forText(panel.board.sideColor(s)).brighter()); head.setAlignmentX(0f);
      body.add(head);
      JPanel grid = new JPanel(new GridLayout(0, 5, 6, 6)); grid.setOpaque(false);
      for (Piece p : gone) grid.add(tile(g, p, onTrack.contains(p.id)));
      JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 4)); row.setOpaque(false); row.setAlignmentX(0f); row.add(grid);
      row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
      body.add(row); body.add(Box.createVerticalStrut(6));
    }
    if (!any) { JLabel none = new JLabel(I18n.t("ui.rulesOff.offBoardNone")); none.setForeground(new Color(200, 200, 190)); none.setAlignmentX(0f); body.add(none); }
    body.revalidate(); body.repaint();
  }
  private static JComponent tile(Game g, Piece p, boolean track) {
    String code = p.isLeader() ? "LDR" : p.type.code;
    BufferedImage im = Art.get("mini_" + BoardCanvas.prefix(p.nation) + "_" + BannerTrack.art(code, p.nation) + ".png");
    JLabel l = new JLabel(im == null ? null : new ImageIcon(im.getScaledInstance(-1, 52, Image.SCALE_SMOOTH)));
    if (im == null) l.setText(code);
    l.setPreferredSize(new Dimension(58, 60)); l.setHorizontalAlignment(SwingConstants.CENTER);
    l.setOpaque(true); l.setBackground(track ? new Color(0x5a, 0x4a, 0x20) : new Color(0x3a, 0x40, 0x38));
    l.setBorder(BorderFactory.createLineBorder(track ? new Color(0xe0, 0xc0, 0x60) : new Color(0x60, 0x66, 0x5c)));
    l.setToolTipText(Tip.wrap(I18n.piece(g, p) + (track ? " — " + I18n.t("ui.rulesOff.onTrack") : "") + "<br>" + I18n.t("ui.rulesOff.dragOn")));
    l.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    l.setTransferHandler(new TransferHandler() {
      @Override public int getSourceActions(JComponent c) { return COPY; }
      @Override protected java.awt.datatransfer.Transferable createTransferable(JComponent c) { return new java.awt.datatransfer.StringSelection(FLAVOR + p.id); }
    });
    l.addMouseMotionListener(new MouseMotionAdapter() {
      @Override public void mouseDragged(MouseEvent e) { l.getTransferHandler().exportAsDrag(l, e, TransferHandler.COPY); }
    });
    return l;
  }
}

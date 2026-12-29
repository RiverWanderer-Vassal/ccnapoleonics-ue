// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.ui.Tip;

import ccue.engine.Side;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import ccnue.engine.Types.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * A side's Victory Banner track (Mark, 9 Nov 2026), opened by clicking the banner count on its bar: in the order they
 * were won, a single block for each enemy unit eliminated (its strength when it was eliminated) or leader lost, the
 * objective tile for each permanent objective banner, then, past a faint line, the temporary banners it holds now.
 * The turn each was won shows under it. A floating, resizeable window; the blocks scale with it.
 */
final class BannerTrack extends JComponent {
  private static final Map<Side, Window> open = new EnumMap<>(Side.class);
  private static final Map<Side, BannerTrack> tracks = new EnumMap<>(Side.class);

  /**
   * Opens the track window for side s, or with a second click on the banner count closes it (Mark, 9 Nov 2026, #114:
   * "keep on screen until closed or VB is clicked again"). It is a modeless window owned by the game's window, so it
   * stays in front of the game while play goes on (a click on the battlefield no longer sends it behind), and only its
   * close box or the banner count closes it.
   */
  static void toggle(Component near, GamePanel panel, Side s) {
    Window f = open.get(s);
    if (f != null && f.isDisplayable()) { f.dispose(); open.remove(s); tracks.remove(s); return; }
    Game g = panel.c.game(); if (g == null) return;
    BannerTrack t = new BannerTrack(panel, s);
    Window owner = SwingUtilities.getWindowAncestor(panel);
    JDialog d = new JDialog(owner, I18n.t("ui.track.title", I18n.side(g, s)), Dialog.ModalityType.MODELESS);
    // never always on top (core standards, "Module windows stay with the module"; Mark, 21 Nov 2026)
    d.setAutoRequestFocus(false); f = d;
    d.add(t); d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    f.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { open.remove(s); tracks.remove(s); } });
    f.setSize(t.preferredWidth(g), 168);
    if (near != null && near.isShowing()) {   // under the bar, kept on the screen
      Point p = near.getLocationOnScreen();
      Rectangle sb = near.getGraphicsConfiguration() != null ? near.getGraphicsConfiguration().getBounds() : new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
      int x = Math.max(sb.x, Math.min(p.x + 40, sb.x + sb.width - f.getWidth())), y = p.y + near.getHeight() + 6;
      if (y + f.getHeight() > sb.y + sb.height) y = Math.max(sb.y, p.y - f.getHeight() - 6);
      f.setLocation(x, y);
    }
    f.setVisible(true);
    open.put(s, f); tracks.put(s, t);
  }
  /** Repaints any open tracks (after each step of play). */
  static void refreshAll() { for (BannerTrack t : tracks.values()) t.repaint(); }
  /** Closes them all (a game closed: GameWindows). */
  static void closeAll() { for (Window f : new ArrayList<>(open.values())) f.dispose(); open.clear(); tracks.clear(); }

  final GamePanel panel; final Side s;
  /** What each slot shows, for the hover text, filled as it paints. */
  final List<Rectangle> at = new ArrayList<>(); final List<String> tips = new ArrayList<>();

  BannerTrack(GamePanel panel, Side s) {
    this.panel = panel; this.s = s;
    setToolTipText("");
    setOpaque(true);
  }
  int preferredWidth(Game g) { int n = Math.max(g.bannersNeeded(s), g.banners(s)) + 1; return Math.min(1400, Math.max(420, 24 + n * 62)); }

  @Override public String getToolTipText(MouseEvent e) {
    for (int i = 0; i < at.size(); i++) if (at.get(i).contains(e.getPoint())) return tips.get(i);
    return null;
  }

  @Override protected void paintComponent(Graphics g0) {
    Game g = panel.c.game();
    Graphics2D gr = (Graphics2D) g0.create();
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    int W = getWidth(), H = getHeight();
    Color sc = panel.board.sideColor(s);
    gr.setPaint(new GradientPaint(0, 0, sc.darker().darker(), 0, H, sc.darker()));
    gr.fillRect(0, 0, W, H);
    at.clear(); tips.clear();
    if (g == null) { gr.dispose(); return; }
    List<Game.BannerMark> track = panel.board.shownTrack(g, s);   // a banner won is placed once its dice and hits are seen
    List<Object[]> temp = g.temporaryBanners(s);
    int tempN = 0; for (Object[] t : temp) tempN += (Integer) t[2];
    int need = g.bannersNeeded(s), slots = Math.max(need, track.size() + tempN);   // TC01: the sides' numbers differ (SCEN_1118)
    // the slots in rows that fill the window: as large as fits, one row if it can
    int pad = 12, gapLine = tempN > 0 ? 14 : 0;
    int best = 24, cols = slots, rows = 1;
    for (int r = 1; r <= slots; r++) {
      int c = (slots + r - 1) / r;
      int sw = (W - 2 * pad - gapLine - (c - 1) * 6) / Math.max(1, c), sh = (H - 2 * pad - (r - 1) * 8) / r;
      int size = Math.min(sw, (int) (sh / 1.32));
      if (size > best) { best = size; cols = c; rows = r; }
    }
    int sz = Math.max(20, best), cellH = (int) (sz * 1.32), step = sz + 6;
    BufferedImage vb = BoardCanvas.vbImage(g, s);
    Font num = new Font("SansSerif", Font.BOLD, Math.max(10, sz / 4)), small = new Font("SansSerif", Font.PLAIN, Math.max(9, sz / 6));
    int k = 0;
    for (int i = 0; i < slots; i++) {
      int row = i / cols, col = i % cols;
      boolean isTemp = i >= track.size() && i < track.size() + tempN;
      int x = pad + col * step + (isTemp ? gapLine : 0), y = pad + row * (cellH + 8);
      Rectangle cell = new Rectangle(x, y, sz, sz);
      if (i == track.size() && tempN > 0) {   // the faint line before the temporary banners
        gr.setColor(new Color(255, 255, 255, 70)); gr.setStroke(new BasicStroke(1f));
        int lx = x - gapLine / 2 - 3; gr.drawLine(lx, y + 2, lx, y + cellH - 2);
      }
      if (i < track.size()) {
        Game.BannerMark m = track.get(i);
        String tip;
        if (m.unit != null) {
          BufferedImage im = Art.get("mini_" + BoardCanvas.prefix(m.nation) + "_" + art(m.unit, m.nation) + ".png");
          drawFit(gr, im, cell);
          if (!"LDR".equals(m.unit)) badge(gr, String.valueOf(m.strength), cell, num);
          String named = "LDR".equals(m.unit) ? leaderName(g, m) : null;
          tip = named != null ? I18n.t("ui.track.leaderNamed", named) : I18n.t(m.unit.equals("LDR") ? "ui.track.leader" : "ui.track.unit", unitName(m), m.strength);
        } else if (m.hex != null) {
          slotBack(gr, cell);
          drawFit(gr, panel.board.objectiveTile(m.hex), shrink(cell, 0.86));
          drawFit(gr, vb, new Rectangle(cell.x + cell.width / 2, cell.y + cell.height / 2, cell.width / 2, cell.height / 2));
          String place = panel.board.hoverPlace(m.hex);
          tip = I18n.t("ui.track.objective", place != null ? place : m.hex.toString());
        } else {
          slotBack(gr, cell); drawFit(gr, vb, shrink(cell, 0.8));
          tip = m.why != null ? I18n.r(g, m.why) : I18n.t("ui.track.banner");
        }
        if (m.turn > 0) { gr.setFont(small); gr.setColor(new Color(255, 255, 255, 200)); centre(gr, I18n.t("ui.track.turn", (m.turn + 1) / 2), x + sz / 2, y + sz + gr.getFontMetrics().getAscent() + 2); }
        at.add(cell); tips.add(Tip.wrap(tip));
      } else if (isTemp) {
        Object[] t = tempAt(temp, i - track.size());
        Hex h = (Hex) t[1];
        slotBack(gr, cell);
        drawFit(gr, panel.board.objectiveTile(h), shrink(cell, 0.86));
        drawFit(gr, vb, new Rectangle(cell.x + cell.width / 2, cell.y + cell.height / 2, cell.width / 2, cell.height / 2));
        hourglass(gr, cell);
        // the objective's own name under it, fitted to the slot (Mark, 17 Nov 2026, Czarnowo: "enough to distinguish the
        // objective but keep to the available space"; "held now" is self-evident on the track)
        String name = panel.board.objectiveName(h);
        gr.setColor(new Color(255, 255, 255, 200)); fitCentre(gr, small, name, x + sz / 2, y + sz, sz + 4);
        at.add(cell); tips.add(Tip.wrap(I18n.t("ui.track.held", name)));
      } else {   // a banner still to win
        gr.setColor(new Color(0, 0, 0, 60)); gr.fillRoundRect(cell.x, cell.y, sz, sz, 8, 8);
        gr.setColor(new Color(255, 255, 255, 50));
        gr.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 4f, 4f }, 0f));
        gr.drawRoundRect(cell.x + 1, cell.y + 1, sz - 3, sz - 3, 8, 8);
        gr.setFont(small); gr.setColor(new Color(255, 255, 255, 70)); centre(gr, String.valueOf(i + 1), x + sz / 2, y + sz / 2 + 4);
      }
      k++;
    }
    gr.dispose();
  }
  static Object[] tempAt(List<Object[]> temp, int n) {
    for (Object[] t : temp) { n -= (Integer) t[2]; if (n < 0) return t; }
    return temp.get(temp.size() - 1);
  }
  /** The block art's name for a unit code (as the battlefield draws it). */
  static String art(String code, Nation n) {
    if (code.equals("GAR")) return "LN";
    if (code.equals("RB")) return "RA";
    return code;
  }
  /** The Leader's own name when the scenario names him (Mark, Epic Medellín [t9.5.529]: "if mouseover says Leader - it
   *  should name the leader if they are named in the scenario"), else null. */
  static String leaderName(Game g, Game.BannerMark m) {
    if (g == null || m.pieceId <= 0) return null;
    try {
      ccnue.engine.Piece p = g.piece(m.pieceId);
      return BoardCanvas.genericLeader(p) ? null : I18n.piece(g, p);
    } catch (IllegalArgumentException e) { return null; }
  }
  static String unitName(Game.BannerMark m) {
    if ("LDR".equals(m.unit)) return I18n.text().nation(m.nation);
    try { return I18n.text().unitType(Types.type(m.nation, m.unit)); } catch (RuntimeException e) { return I18n.text().nation(m.nation) + " " + m.unit; }
  }
  static Rectangle shrink(Rectangle r, double f) { int w = (int) (r.width * f), h = (int) (r.height * f); return new Rectangle(r.x + (r.width - w) / 2, r.y + (r.height - h) / 2, w, h); }
  static void drawFit(Graphics2D gr, BufferedImage im, Rectangle r) {
    if (im == null) return;
    double sc = Math.min(r.width / (double) im.getWidth(), r.height / (double) im.getHeight());
    int w = (int) (im.getWidth() * sc), h = (int) (im.getHeight() * sc);
    gr.drawImage(im, r.x + (r.width - w) / 2, r.y + (r.height - h) / 2, w, h, null);
  }
  static void slotBack(Graphics2D gr, Rectangle r) { gr.setColor(new Color(0, 0, 0, 45)); gr.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8); }
  static void badge(Graphics2D gr, String t, Rectangle r, Font f) {
    gr.setFont(f); FontMetrics fm = gr.getFontMetrics();
    int d = Math.max(fm.getHeight(), fm.stringWidth(t) + 8), x = r.x + r.width - d + 2, y = r.y + r.height - d + 2;
    gr.setColor(new Color(0, 0, 0, 120)); gr.fillOval(x + 1, y + 2, d, d);
    gr.setColor(new Color(250, 246, 232)); gr.fillOval(x, y, d, d);
    gr.setColor(new Color(40, 34, 28)); gr.setStroke(new BasicStroke(1.2f)); gr.drawOval(x, y, d, d);
    gr.drawString(t, x + (d - fm.stringWidth(t)) / 2, y + (d + fm.getAscent() - fm.getDescent()) / 2);
  }
  static void hourglass(Graphics2D gr, Rectangle r) {
    int s = Math.max(8, r.width / 5), x = r.x + 3, y = r.y + 3;
    gr.setColor(new Color(240, 200, 90));
    Polygon p = new Polygon(new int[] { x, x + s, x, x + s }, new int[] { y, y, y + s, y + s }, 4);
    gr.fillPolygon(p);
  }
  /** Centred under the slot at the largest size down to 8 pt that fits the width, then on more lines (never cut: core
   *  "Wrap, never truncate"). */
  static void fitCentre(Graphics2D gr, Font f, String t, int cx, int top, int w) {
    Font use = f;
    for (float pt = f.getSize2D(); pt >= 8f && gr.getFontMetrics(use).stringWidth(t) > w; pt -= 0.5f) use = f.deriveFont(pt);
    gr.setFont(use);
    FontMetrics fm = gr.getFontMetrics();
    TextFit.draw(gr, t, cx - w / 2.0, top + fm.getAscent() + 2, w, 0);
  }
  static void centre(Graphics2D gr, String t, int cx, int y) { gr.drawString(t, cx - gr.getFontMetrics().stringWidth(t) / 2, y); }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.ui.Tip;

import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.engine.Types.Nation;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * v4.2.11's Special Window (F2; Mark, 23 Nov 2026: "support the UI/UX for hand windows and the special window"). In v4 it
 * held what a scenario's special rules keep off the battlefield, typically reinforcements set out ready to come on. Here
 * the rules bring them on, so the window shows what waits and when it comes (Game.waiting): reinforcements that enter
 * when ordered, a forced march's troops, groups that arrive on a turn, at a step of the reinforcement track or when a
 * trigger is met, a reinforcement roll's possible units, and Leaders of Honor in reserve; then each side's counters
 * (Iron Will, Guerrilla, Battalion Mass). Shown over v4's painting (Eylau, the cemetery attack), with v4's zoom and
 * camera. Read only: nothing in it can be moved.
 */
final class SpecialWindow extends JComponent implements Scrollable {
  static final Color V4_GREY = new Color(204, 204, 204), INK = new Color(0x2b2418);
  private static JDialog win;
  private static SpecialWindow pane;
  private static java.util.prefs.Preferences prefs() { return java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows"); }

  final GamePanel gp;
  double zoom = prefs().getDouble("special.zoom", 1.0);
  /** Each picture's box and its hover text, from the last layout. */
  final List<Object[]> spots = new ArrayList<>();
  SpecialWindow(GamePanel gp) { this.gp = gp; setOpaque(true); ToolTipManager.sharedInstance().registerComponent(this); }

  static boolean isOpen() { return win != null && win.isDisplayable(); }
  /** F2 (and the toolbar's Special button): open it, or close it when it is open. */
  static void toggle(GamePanel gp) {
    if (isOpen()) { close(); return; }
    Window owner = SwingUtilities.getWindowAncestor(gp);
    win = new JDialog(owner, I18n.t("ui.special.title")); win.setModalityType(Dialog.ModalityType.MODELESS);
    pane = new SpecialWindow(gp);
    JScrollPane sp = new JScrollPane(pane); sp.setBorder(null); sp.getViewport().setBackground(V4_GREY);
    JPanel content = new JPanel(new BorderLayout()); content.add(pane.toolBar(), BorderLayout.NORTH); content.add(sp, BorderLayout.CENTER);
    win.setContentPane(content);
    java.util.prefs.Preferences p = prefs();
    win.setBounds(p.getInt("special.x", 140), p.getInt("special.y", 160), p.getInt("special.w", 760), p.getInt("special.h", 380));
    win.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    win.addComponentListener(new java.awt.event.ComponentAdapter() {
      void save() { if (win == null) return; Rectangle b = win.getBounds(); java.util.prefs.Preferences q = prefs(); q.putInt("special.x", b.x); q.putInt("special.y", b.y); q.putInt("special.w", b.width); q.putInt("special.h", b.height); }
      @Override public void componentMoved(java.awt.event.ComponentEvent e) { save(); }
      @Override public void componentResized(java.awt.event.ComponentEvent e) { save(); }
    });
    javax.swing.Timer t = new javax.swing.Timer(1000, e -> { if (pane != null) { pane.revalidate(); pane.repaint(); } });   // follows the game
    win.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { t.stop(); win = null; pane = null; } });
    t.start();
    win.setVisible(true);
  }
  static void close() { if (win != null) { JDialog w = win; win = null; pane = null; w.dispose(); } }

  JToolBar toolBar() {
    JToolBar tb = new JToolBar(); tb.setFloatable(false); tb.setRollover(true);
    String[][] z = { { "zoomIn.png", "ui.v4hand.zoomIn", "1.2" }, { "zoom.png", "ui.v4hand.zoomReset", "0" }, { "zoomOut.png", "ui.v4hand.zoomOut", "0.8333" } };
    for (String[] zz : z) {
      JButton b = new ccue.ui.ReadableButton(); java.net.URL u = SpecialWindow.class.getResource("/images/" + zz[0]); if (u != null) b.setIcon(new ImageIcon(u)); else b.setText(zz[2].equals("0") ? "1:1" : zz[2].equals("1.2") ? "+" : "−");
      b.setToolTipText(I18n.t(zz[1])); b.setFocusable(false);
      b.addActionListener(e -> { double f = Double.parseDouble(zz[2]); zoom = f == 0 ? 1.0 : Math.max(0.5, Math.min(2.5, zoom * f)); prefs().putDouble("special.zoom", zoom); revalidate(); repaint(); });
      tb.add(b);
    }
    JButton cam = new ccue.ui.ReadableButton(); BufferedImage ci = Art.get("v4h_camera.png"); if (ci != null) cam.setIcon(new ImageIcon(ci)); else cam.setText("PNG");
    cam.setToolTipText(I18n.t("ui.v4hand.camera")); cam.setFocusable(false);
    cam.addActionListener(e -> {
      if (getWidth() <= 0) return;
      BufferedImage im = new BufferedImage(getWidth(), getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); paint(g2); g2.dispose();
      java.io.File to = ccue.ui.FilePicker.save(win, I18n.t("ui.v4hand.camera"), null, I18n.t("ui.special.title").replaceAll("[^\\p{L}\\p{N} _-]", "") + ".png");
      if (to == null) return;
      try { javax.imageio.ImageIO.write(im, "png", to); } catch (java.io.IOException ex) { JOptionPane.showMessageDialog(win, ex.getMessage()); }
    });
    tb.add(cam);
    return tb;
  }

  // ---------------------------------------------------------------- what it shows
  /** A row: its words, then its pictures (each {image or null, count, hover text, label when no image}). */
  static final class Row {
    final String words; final boolean head; final Color colour; final List<Object[]> pics = new ArrayList<>();
    Row(String words, boolean head, Color colour) { this.words = words; this.head = head; this.colour = colour; }
  }
  static String unitName(Nation n, String code) { return I18n.text().rawOr("unitname." + n.name() + "." + code, code); }
  static BufferedImage block(Nation n, String code) {
    String c = code.equals("GAR") || code.equals("SW") ? "LN" : code.equals("RB") ? "RA" : code;
    return Art.get("mini_" + BoardCanvas.prefix(n) + "_" + c + ".png");
  }
  static String words(Game g, Game.Waiting w) {
    switch (w.kind) {
      case "reserve":
        if (w.detail.startsWith("entry:")) return I18n.t("ui.special.entry", w.detail.substring(6));
        if (w.detail.equals("flank") || w.detail.equals("marker")) return I18n.t("ui.special.march");
        if (w.detail.equals("counter")) return I18n.t("ui.special.counter");
        if (w.detail.equals("honor")) return I18n.t("ui.special.honor");
        return I18n.t("ui.special.reserve");
      case "timeline": return I18n.t("ui.special.timeline", w.detail, g.timeline());
      case "turn": return I18n.t("ui.special.turn", w.detail);
      case "endturn": return I18n.t("ui.special.endTurn", w.detail);
      case "trigger": return I18n.t("ui.special.trigger");
      case "cards": { String[] c = w.detail.split("\\|"); return I18n.t("ui.special.cards", c[0], c.length > 1 ? c[1] : "0"); }
      case "roll": return I18n.t("ui.special.roll", w.detail);
      default: return w.kind;
    }
  }
  List<Row> rows(Game g) {
    List<Row> l = new ArrayList<>();
    if (g == null) return l;
    List<Game.Waiting> all = g.waiting();
    for (Side sd : new Side[] { Side.TOP, Side.BOTTOM }) {
      Object[] rb = SetupSheet.ribbon(g, sd); Color c = (Color) rb[1]; if (c.equals(Color.WHITE)) c = INK;
      List<Row> mine = new ArrayList<>();
      for (Game.Waiting w : all) {
        if (w.side != sd) continue;
        Row r = new Row(words(g, w), false, c);
        // pieces: by army and type, with their count; Leaders by name
        Map<String, Integer> n = new LinkedHashMap<>(); Map<String, Nation> nat = new HashMap<>(); List<Piece> leaders = new ArrayList<>();
        for (Piece p : w.pieces) { if (p.isLeader()) { leaders.add(p); continue; } String k = p.nation.name() + "." + p.type.code; n.merge(k, 1, Integer::sum); nat.put(k, p.nation); }
        for (String code : w.codes) { String k = w.nation.name() + "." + code; n.merge(k, 1, Integer::sum); nat.put(k, w.nation); }
        for (Map.Entry<String, Integer> e : n.entrySet()) {
          Nation na = nat.get(e.getKey()); String code = e.getKey().substring(e.getKey().indexOf('.') + 1);
          String name = unitName(na, code) + " (" + code + ")";
          r.pics.add(new Object[] { block(na, code), "roll".equals(w.kind) ? 0 : e.getValue(), "roll".equals(w.kind) ? name : I18n.t("ui.pieces.count", e.getValue(), name), name });
        }
        for (Piece p : leaders) r.pics.add(new Object[] { Art.get("mini_" + BoardCanvas.prefix(p.nation) + "_LDR.png"), 1, I18n.piece(g, p), I18n.piece(g, p) });
        if (w.leader != null && w.nation != null) r.pics.add(new Object[] { Art.get("mini_" + BoardCanvas.prefix(w.nation) + "_LDR.png"), 1, w.leader, w.leader });
        mine.add(r);
      }
      // the side's counters (the side bar's own, less its hands)
      Row cr = new Row(I18n.t("ui.pieces.markers"), false, c);
      for (GamePanel.Count k : GamePanel.counts(g, sd)) {
        if (k.kind.equals("CMD") || k.kind.equals("TAC") || k.n <= 0) continue;
        cr.pics.add(new Object[] { Art.get("counter_" + k.kind + ".png"), k.n, k.words, k.words });
      }
      if (!cr.pics.isEmpty()) mine.add(cr);
      if (mine.isEmpty()) continue;
      l.add(new Row((String) rb[0], true, c)); l.addAll(mine);
    }
    return l;
  }

  // ---------------------------------------------------------------- layout and painting
  static final int PAD = 12, HEAD = 26, ROW = 52, GAP = 12, TEXT = 230;
  static final double BLOCK = 34 / 122.0;
  static int picW(BufferedImage im) { return im == null ? 0 : (int) Math.round(Math.min(im.getWidth() * BLOCK, 60)); }
  static int picH(BufferedImage im) { return im == null ? 0 : (int) Math.round(im.getHeight() * picW(im) / (double) im.getWidth()); }
  /** Lays the rows out for a width (each row's and picture's box) and gives the height used. */
  int layout(Graphics2D g, int w, List<Row> rows, List<Object[]> out) {
    Font base = getFont() != null ? getFont() : new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    FontMetrics fm = g.getFontMetrics(base.deriveFont(Font.BOLD));
    int y = PAD;
    if (rows.isEmpty()) return y + HEAD + PAD;
    for (Row r : rows) {
      if (r.head) { out.add(new Object[] { r, new Rectangle(PAD, y, w - 2 * PAD, HEAD) }); y += HEAD + 4; continue; }
      int tw = Math.min(TEXT, Math.max(120, w / 3));
      out.add(new Object[] { r, new Rectangle(PAD, y, tw - 8, ROW) });
      int x0 = PAD + tw, x = x0;
      for (Object[] p : r.pics) {
        BufferedImage im = (BufferedImage) p[0]; int cnt = (Integer) p[1];
        int pw = im != null ? picW(im) : fm.stringWidth((String) p[3]) + 6;
        int ew = pw + (cnt > 0 ? 4 + fm.stringWidth("×" + cnt) : 0);
        if (x > x0 && x + ew > w - PAD) { x = x0; y += ROW; }
        out.add(new Object[] { p, new Rectangle(x, y, ew, ROW) });
        x += ew + GAP;
      }
      y += ROW + 4;
    }
    return y + PAD;
  }
  int logicalW() { return (int) Math.max(360, getWidth() / zoom); }
  @Override public Dimension getPreferredSize() {
    int w = getParent() instanceof JViewport ? getParent().getWidth() : Math.max(getWidth(), 600);
    Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
    try { return new Dimension(w, (int) Math.ceil(layout(g, (int) Math.max(360, w / zoom), rows(gp.c.game()), new ArrayList<>()) * zoom)); } finally { g.dispose(); }
  }
  @Override public String getToolTipText(java.awt.event.MouseEvent ev) {
    Point p = new Point((int) (ev.getX() / zoom), (int) (ev.getY() / zoom));
    for (Object[] o : spots) if (o[0] instanceof Object[] && ((Rectangle) o[1]).contains(p)) return Tip.wrap((String) ((Object[]) o[0])[2]);
    return null;
  }
  @Override protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setColor(V4_GREY); g.fillRect(0, 0, getWidth(), getHeight());
    BufferedImage bg = Art.get("v4h_bg_special.jpg"); if (bg != null) g.drawImage(bg, 0, 0, null);   // v4's painting, at its own size
    g.scale(zoom, zoom);
    Game game = gp.c.game();
    List<Row> rows = rows(game);
    spots.clear(); layout(g, logicalW(), rows, spots);
    Font base = getFont() != null ? getFont() : new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    if (rows.isEmpty()) {
      g.setFont(base.deriveFont(Font.BOLD, base.getSize2D() + 1)); g.setColor(INK);
      plate(g, PAD, PAD, g.getFontMetrics().stringWidth(I18n.t(game == null ? "ui.special.noGame" : "ui.special.none")) + 16, HEAD);
      g.setColor(INK); g.drawString(I18n.t(game == null ? "ui.special.noGame" : "ui.special.none"), PAD + 8, PAD + 18);
      g.dispose(); return;
    }
    for (Object[] o : spots) {
      Rectangle r = (Rectangle) o[1];
      if (o[0] instanceof Row) {
        Row row = (Row) o[0];
        g.setFont(base.deriveFont(Font.BOLD, row.head ? base.getSize2D() + 3 : base.getSize2D()));
        FontMetrics fm = g.getFontMetrics();
        if (row.head) { plate(g, r.x, r.y, Math.min(r.width, fm.stringWidth(row.words) + 16), r.height); g.setColor(row.colour); g.drawString(row.words, r.x + 8, r.y + fm.getAscent() + 3); continue; }
        // the words, wrapped to two lines at most, on a light plate so they read over the painting
        List<String> lines = wrap(row.words, fm, r.width - 12);
        int lh = fm.getHeight(), th = lines.size() * lh + 6, ty = r.y + (r.height - th) / 2;
        int lw = 0; for (String s : lines) lw = Math.max(lw, fm.stringWidth(s));
        plate(g, r.x, ty, lw + 12, th);
        g.setColor(INK); for (int i = 0; i < lines.size(); i++) g.drawString(lines.get(i), r.x + 6, ty + 3 + fm.getAscent() + i * lh);
        continue;
      }
      Object[] p = (Object[]) o[0]; BufferedImage im = (BufferedImage) p[0]; int cnt = (Integer) p[1];
      g.setFont(base.deriveFont(Font.BOLD)); FontMetrics fm = g.getFontMetrics();
      int pw;
      if (im != null) { pw = picW(im); int h = picH(im); g.drawImage(im, r.x, r.y + (r.height - h) / 2, pw, h, null); }
      else { pw = fm.stringWidth((String) p[3]) + 6; plate(g, r.x, r.y + r.height / 2 - fm.getAscent(), pw, fm.getHeight() + 2); g.setColor(INK); g.drawString((String) p[3], r.x + 3, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2); }
      if (cnt > 0) { String t = "×" + cnt; int tx = r.x + pw + 4, ty = r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2;
        plate(g, tx - 2, ty - fm.getAscent(), fm.stringWidth(t) + 4, fm.getHeight()); g.setColor(INK); g.drawString(t, tx, ty); }
    }
    g.dispose();
  }
  static void plate(Graphics2D g, int x, int y, int w, int h) { g.setColor(new Color(255, 253, 246, 215)); g.fillRoundRect(x, y, w, h, 8, 8); }
  static List<String> wrap(String s, FontMetrics fm, int w) {
    List<String> l = new ArrayList<>(); StringBuilder line = new StringBuilder();
    for (String word : s.split(" ")) {
      String t = line.length() == 0 ? word : line + " " + word;
      if (fm.stringWidth(t) > w && line.length() > 0) { l.add(line.toString()); line = new StringBuilder(word); } else { line = new StringBuilder(t); }
    }
    if (line.length() > 0) l.add(line.toString());
    return l;
  }
  @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
  @Override public int getScrollableUnitIncrement(Rectangle v, int o, int d) { return 20; }
  @Override public int getScrollableBlockIncrement(Rectangle v, int o, int d) { return Math.max(20, v.height - 40); }
  @Override public boolean getScrollableTracksViewportWidth() { return true; }
  @Override public boolean getScrollableTracksViewportHeight() { return false; }
}

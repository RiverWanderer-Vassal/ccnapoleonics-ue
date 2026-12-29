// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.ui.Coach;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import javax.swing.*;

/**
 * The 2026 base-game player aids (French and British/Portuguese bifolds, 4 pages each), as delivered to GMT
 * for the reprint. One window, a tab per page, fit-to-width with zoom.
 */
public final class PlayerAids {
  private PlayerAids() {}
  private static JFrame frame;
  /** Closes the window, if open (a game closed: GameWindows). */
  static void close() { if (frame != null) { frame.dispose(); frame = null; } }

  static void add(JTabbedPane t, String title, Component c) { if (c != null) t.addTab(title, c); }
  /** One printed page, fit to width, zoomable. */
  static Component page(String img) {
    String name = file(img); java.awt.Dimension d = name == null ? null : Art.size(name); if (d == null) return null;
    Page pg = new Page(name, d); JScrollPane sp = new JScrollPane(pg);
    sp.getVerticalScrollBar().setUnitIncrement(24); sp.getHorizontalScrollBar().setUnitIncrement(24);
    sp.getViewport().addComponentListener(new ComponentAdapter() { @Override public void componentResized(ComponentEvent e) { pg.revalidate(); pg.repaint(); } });
    return sp;
  }
  /** A page's file: the exact 300 dpi PNG when the module has it, else the older JPEG (Mark, 4 Nov 2026: 300 dpi, exact). */
  static String file(String jpg) {
    String png = jpg.replaceFirst("\\.jpg$", ".png");
    if (Art.size(png) != null) return png;
    return Art.size(jpg) != null ? jpg : null;
  }
  /** Two printed pages as sub-tabs. */
  /** Pages as sub-tabs: title, picture, title, picture... (a missing picture is left out; one page is shown alone). */
  static Component pages(String... tp) {
    java.util.List<String> t = new java.util.ArrayList<>(); java.util.List<Component> c = new java.util.ArrayList<>();
    for (int i = 0; i + 1 < tp.length; i += 2) { Component k = page(tp[i + 1]); if (k != null) { t.add(tp[i]); c.add(k); } }
    if (c.size() <= 1) return c.isEmpty() ? null : c.get(0);
    JTabbedPane p = new JTabbedPane(); for (int i = 0; i < c.size(); i++) add(p, t.get(i), c.get(i)); return p;
  }
  /** An Army Reference Card: Infantry & Artillery / Cavalry. */
  static Component army(String n) {
    return pages(I18n.t("ui.aids.infArt"), "aid_" + n + "-1.jpg", I18n.t("ui.aids.cavalry"), "aid_" + n + "-2.jpg");
  }

  static JScrollPane html(String h) {
    JEditorPane ep = new JEditorPane("text/html", h); ep.setEditable(false); ep.setCaretPosition(0);
    JScrollPane sp = new JScrollPane(ep); sp.getVerticalScrollBar().setUnitIncrement(24); return sp;
  }

  /** The game whose Battle Notes head the aids (set by the host). */
  public static java.util.function.Supplier<ccnue.engine.Game> game = () -> null;
  private static Object shownFor;
  /** The Player Aids buttons: open the window, or close it when it is already open for this game (Mark, 5 Nov 2026). */
  public static void toggle(Component near) {
    Coach.signal("aids.open");   // the module tutorial
    ccnue.engine.Game cur = game.get(); Object key = cur == null ? "" : cur.scenario;
    if (frame != null && frame.isDisplayable() && frame.isVisible() && shownFor == key && frame.getState() != java.awt.Frame.ICONIFIED) { frame.dispose(); frame = null; return; }
    show(near);
  }
  /** The Coming from v4 tab, opened at once (a v4 player's first game, fix 7). */
  public static void showV4(Component near) {
    if (frame != null) { frame.dispose(); frame = null; }
    openV4 = true; show(near);
  }
  private static boolean openV4;
  /** The Coming from v4 page: the key table (as this player's profile has them), then where each v4 feature went. */
  static String v4Page() {
    String k = GamePanel.overrideKeyName();
    StringBuilder b = new StringBuilder("<html><body style='font-family:sans-serif;margin:12px'>");
    b.append("<h2>").append(I18n.t("ui.v4aid.title")).append("</h2><p>").append(I18n.t("ui.v4aid.intro", k)).append("</p>");
    b.append("<p><i>").append(I18n.t(GamePanel.v4Keys() ? "ui.v4aid.profileOn" : "ui.v4aid.profileOff")).append("</i></p>");
    b.append("<h3>").append(I18n.t("ui.v4aid.keysHead")).append("</h3><table border='1' cellspacing='0' cellpadding='4'>");
    b.append("<tr><th>").append(I18n.t("ui.v4aid.colKey")).append("</th><th>").append(I18n.t("ui.v4aid.colV4")).append("</th><th>").append(I18n.t("ui.v4aid.col52")).append("</th></tr>");
    for (String row : I18n.t("ui.v4aid.keys", k).split("\\n")) {
      String[] c = row.split("\\|", -1); if (c.length < 3) continue;
      b.append("<tr><td><b>").append(c[0]).append("</b></td><td>").append(c[1]).append("</td><td>").append(c[2]).append("</td></tr>");
    }
    b.append("</table><h3>").append(I18n.t("ui.v4aid.whereHead")).append("</h3><ul>");
    for (String row : I18n.t("ui.v4aid.where", k).split("\\n")) b.append("<li>").append(row).append("</li>");
    b.append("</ul><h3>").append(I18n.t("ui.v4aid.overrideHead")).append("</h3><p>").append(I18n.t("ui.v4aid.override", k)).append("</p>");
    b.append("<h3>").append(I18n.t("ui.v4aid.emailHead")).append("</h3><p>").append(I18n.t("ui.v4aid.email")).append("</p>");
    return b.append("</body></html>").toString();
  }
  public static void show(Component near) {
    Coach.signal("aids.open");   // the module tutorial
    ccnue.engine.Game cur = game.get(); Object key = cur == null ? "" : cur.scenario;
    if (frame != null && frame.isDisplayable() && shownFor == key) { frame.setState(java.awt.Frame.NORMAL); frame.setVisible(true); frame.toFront(); return; }   // already open: bring it forward
    shownFor = key;
    if (frame != null) frame.dispose();
    frame = new JFrame(I18n.t("ui.aids.title"));
    JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP, JTabbedPane.SCROLL_TAB_LAYOUT);
    // the 2026 revision aids (English): Tables, Terrain, French, British, Portuguese, Spanish, Russia,
    // Austria, Prussia, Special rules — two-page cards as sub-tabs
    ccnue.engine.Game g = game.get();
    if (g != null) { JScrollPane sp = new JScrollPane(BattleNotes.pane(g)); sp.getVerticalScrollBar().setUnitIncrement(20); tabs.addTab(I18n.t("ui.panel.battleNotes"), sp); }
    // (no rules pages: GMT's rule books are linked from Help › Rules and More…, GMT's Fan Creation Policy, 12 Dec 2026)
    // the game's statistics, live (Mark, 11 Nov 2026: "the full page of improved stats (based on CCN v5) as a player aid tab")
    if (g != null) tabs.addTab(I18n.t("ui.aids.tabStats"), new GameStats(game));
    if (g != null) add(tabs, I18n.t("ui.crules.title"), CommunityRules.aidsTab(g));   // the Community rules in play (Mark, 22 Dec 2026)
    tabs.addTab(I18n.t("ui.colours.title"), BoardColours.pane());   // what the hex outlines mean (Help › Highlighting Key until 0.1.288; Mark, 1 Dec 2026)
    // CCN 5.2, "Coming from v4" (audit fix 7, Mark 23 Nov 2026): v4's keys, where each v4 feature went, how to override
    if (!GamePanel.extras) { tabs.addTab(I18n.t("ui.v4aid.tab"), html(v4Page())); if (openV4) tabs.setSelectedIndex(tabs.getTabCount() - 1); }
    openV4 = false;
    if (!I18n.language().equals("en")) {   // the same content drawn from the module's data, in the player's language
      JTabbedPane own = new JTabbedPane();
      own.addTab(I18n.t("ui.aids.tabCombat"), html(ReferencePages.combatTables()));
      own.addTab(I18n.t("ui.aids.tabTerrain"), html(ReferencePages.terrainChart()));
      for (ccnue.engine.Types.Nation n : ccnue.engine.Types.Nation.values()) own.addTab(I18n.text().nation(n), html(ReferencePages.unitCard(n)));
      tabs.addTab(I18n.t("ui.aids.inYourLanguage"), own);
    }
    add(tabs, I18n.t("ui.aids.tabTables"), page("aid_TABLES-1.jpg"));
    // the terrain chart's two pages, then the Hill Line of Sight and Field Works Facing diagrams (Mark, 5 Nov 2026)
    add(tabs, I18n.t("ui.aids.tabTerrain"), pages(I18n.t("ui.aids.page", 1), "aid_TERRAIN-1.jpg", I18n.t("ui.aids.page", 2), "aid_TERRAIN-2.jpg",
        I18n.t("ui.aids.hillLos"), "aid_TERRAIN-3.jpg", I18n.t("ui.aids.fieldWorks"), "aid_TERRAIN-4.jpg"));
    add(tabs, I18n.text().nation(ccnue.engine.Types.Nation.FRENCH), army("FRENCH"));
    // British, Portuguese and Spanish: each its own tab, like the other armies (Mark, 3 Nov 2026)
    add(tabs, I18n.text().nation(ccnue.engine.Types.Nation.BRITISH), army("BRITISH"));
    add(tabs, I18n.text().nation(ccnue.engine.Types.Nation.PORTUGUESE), page("aid_PORTUGUESE-1.jpg"));
    boolean lw = g != null && g.option("LATE_WAR"), sv = g != null && g.option("SUVOROV");
    add(tabs, I18n.t("ui.aids.spanish"), page(lw ? "aid_SPANISH_LW-1.jpg" : "aid_SPANISH-1.jpg"));
    add(tabs, I18n.t("ui.aids.russia"), army(sv ? "RUSSIAN_SV" : "RUSSIAN"));
    add(tabs, I18n.t("ui.aids.austria"), army("AUSTRIAN"));
    add(tabs, I18n.t("ui.aids.prussia"), army("PRUSSIAN"));
    add(tabs, I18n.t("ui.aids.special"), pages(I18n.t("ui.aids.special1"), "aid_SPECIAL-1.jpg", I18n.t("ui.aids.special2"), "aid_SPECIAL-2.jpg"));
    if (tabs.getTabCount() == 0) tabs.addTab(I18n.t("ui.aids.tab"), new JLabel(I18n.t("ui.aids.missing"), SwingConstants.CENTER));
    frame.add(tabs);
    JLabel hint = new JLabel("  " + I18n.t("ui.aids.hint"));
    hint.setFont(hint.getFont().deriveFont(11f));
    frame.add(hint, BorderLayout.SOUTH);
    Dimension sc = Toolkit.getDefaultToolkit().getScreenSize();
    frame.setSize(Math.min(1000, sc.width - 80), Math.min(1250, sc.height - 80));
    frame.setLocationRelativeTo(near);
    frame.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
    frame.setVisible(true);
  }

  /**
   * One page. At 300 dpi a page is about 25 MB once decoded, so it is read only when first shown, and both the page and
   * its picture at the current zoom are held softly: Java frees them under memory pressure and they are read again.
   */
  static final class Page extends JComponent {
    final String name; final int w, h; double zoom = 0; // 0 = fit width
    private java.lang.ref.SoftReference<BufferedImage> full = new java.lang.ref.SoftReference<>(null), scaled = new java.lang.ref.SoftReference<>(null);
    Page(String name, java.awt.Dimension d) {
      this.name = name; this.w = d.width; this.h = d.height;
      addMouseWheelListener(e -> {
        if (!(e.isControlDown() || e.isMetaDown())) { Container sp = SwingUtilities.getAncestorOfClass(JScrollPane.class, this); if (sp != null) sp.dispatchEvent(SwingUtilities.convertMouseEvent(this, e, sp)); return; }
        setZoom(cur() * Math.pow(1.12, -e.getPreciseWheelRotation()));
      });
      addMouseListener(new MouseAdapter() { @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) setZoom(0); } });
      setFocusable(true);
      addKeyListener(new KeyAdapter() {
        @Override public void keyTyped(KeyEvent e) {
          if (e.getKeyChar() == '+' || e.getKeyChar() == '=') setZoom(cur() * 1.2);
          if (e.getKeyChar() == '-') setZoom(cur() / 1.2);
        }
      });
    }
    double fit() { Container v = getParent(); int vw = v == null ? 900 : v.getWidth(); return Math.max(0.1, (vw - 4) / (double) w); }
    double cur() { return zoom > 0 ? zoom : fit(); }
    void setZoom(double z) { zoom = z <= 0 ? 0 : Math.max(0.2, Math.min(3, z)); revalidate(); repaint(); }
    @Override public Dimension getPreferredSize() { double z = cur(); return new Dimension((int) (w * z), (int) (h * z)); }
    /** The page at this size, drawn once from the full page with high-quality scaling and kept while there is memory. */
    BufferedImage at(int sw, int sh) {
      BufferedImage s = scaled.get();
      if (s != null && s.getWidth() == sw && s.getHeight() == sh) return s;
      BufferedImage im = full.get();
      if (im == null) { im = Art.load(name); if (im == null) return null; full = new java.lang.ref.SoftReference<>(im); }
      if (sw == im.getWidth() && sh == im.getHeight()) return im;
      s = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_RGB);
      Graphics2D g = s.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.drawImage(im.getScaledInstance(sw, sh, Image.SCALE_SMOOTH), 0, 0, null);   // area-averaged: small print stays sharp when reduced
      g.dispose();
      scaled = new java.lang.ref.SoftReference<>(s);
      return s;
    }
    @Override protected void paintComponent(Graphics g0) {
      double z = cur();
      int sw = Math.max(1, (int) (w * z)), sh = Math.max(1, (int) (h * z));
      // on a scaled (HiDPI) screen the page is made at the screen's own pixel size (never larger than the page itself),
      // so its small print is as sharp as at 100% (Mark, 23 Dec 2026: "Anything else blurry on scaled screens??")
      double ds = g0 instanceof Graphics2D ? ((Graphics2D) g0).getTransform().getScaleX() : 1;
      if (ds > 1.05 && sw < w) {
        int dw = Math.min(w, (int) Math.round(sw * ds)), dh = Math.min(h, (int) Math.round(sh * ds));
        BufferedImage s = at(dw, dh);
        if (s != null) {
          Graphics2D g2 = (Graphics2D) g0.create();
          g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
          g2.drawImage(s, 0, 0, sw, sh, null); g2.dispose();
        }
        return;
      }
      BufferedImage s = at(sw, sh);
      if (s != null) g0.drawImage(s, 0, 0, null);
    }
  }
}

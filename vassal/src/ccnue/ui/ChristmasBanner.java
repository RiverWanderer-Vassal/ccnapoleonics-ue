// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * The 12 Days of Christmas banner at the top of the days alpha's window (Mark, 20 Dec 2026): Lefèvre's 1809 Napoleon in a
 * Santa hat and beard, "12 Days of Christmas" with GMT's script "Napoleonics", a red sack of the game's boxes with
 * Vassal's logo, the designer and publisher credited, and links to GMT's base game page, the module's Vassal library
 * page, Vassal's home page and GMT's home page. Below it, "Play in your language": each language, clicked, says in that
 * language how to switch Vassal to it (the module follows Vassal's own language; it never changes Vassal's settings).
 *
 * <p>Laid out on a 1200 x 340 design and scaled to the window. The pictures and fonts come from art/ (alpha builds only,
 * tools/make_alpha12_art.py); without them the window keeps core's drawn banner.
 */
public final class ChristmasBanner extends JComponent {
  static final int DW = 1200, DH = 340;
  /** Not a web address: the Find a copy window. */
  static final String FIND = "find:";
  static final String GMT_BASE = "https://www.gmtgames.com/p-1251-commands-colors-napoleonics.aspx",
      GMT_HOME = "https://www.gmtgames.com/", VASSAL_HOME = "https://vassalengine.org/",
      MODULE_PAGE = "https://vassalengine.org/library/projects/Commands__Colors_Napoleonics";
  static final String[][] LANGS = {{"en", "English"}, {"da", "Dansk"}, {"de", "Deutsch"}, {"es", "Español"}, {"fr", "Français"},
      {"it", "Italiano"}, {"ja", "日本語"}, {"ko", "한국어"}, {"nl", "Nederlands"}, {"pl", "Polski"}, {"zh", "中文"}};
  private static final Color GOLD = new Color(216, 178, 90), GOLD_TEXT = new Color(243, 215, 122), CREAM = new Color(243, 236, 214),
      SOFT = new Color(210, 200, 170), CREDIT = new Color(190, 182, 150);

  private final BufferedImage bust, sack, script, logo;
  private final Font bold, regular, italic;
  private final String dates;
  /** Module trial: the link the games server names (its "trial"), else the 12 Days Discord channel (Mark, 24 Dec 2026:
   *  "maybe discord channel would be better ... 12 days channel ?"; after its invite ends, the server); looked up at
   *  the click, so a link the server changes later is followed (Mark, 24 Dec 2026: "should also back link to bgg"). */
  static final String TRIAL = "alpha-link:trial";
  /** The links as drawn, in design units. */
  private final List<Object[]> links = new ArrayList<>();
  private Rectangle2D bustBox = new Rectangle2D.Double(10, 10, 320, 320);

  private ChristmasBanner(BufferedImage bust, BufferedImage sack, BufferedImage script, Font bold, Font regular, Font italic, LocalDate start) {
    this.bust = bust; this.sack = sack; this.script = script; this.bold = bold; this.regular = regular; this.italic = italic;
    this.logo = vassalLogo();
    // the dates in the player's language (24 déc. 2026, 2026/12/24 ...)
    DateTimeFormatter f = DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(I18n.language() == null || "en".equals(I18n.language()) ? Locale.UK : Locale.forLanguageTag(I18n.language()));
    LocalDate s = start == null ? LocalDate.of(2026, 12, 24) : start;
    dates = s.format(f) + " – " + s.plusDays(12).format(f);
    setPreferredSize(new Dimension(900, 255));
    setToolTipText("");
    MouseAdapter m = new MouseAdapter() {
      @Override public void mouseMoved(MouseEvent e) { setCursor(Cursor.getPredefinedCursor(link(e.getPoint()) != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR)); }
      @Override public void mouseClicked(MouseEvent e) { String u = link(e.getPoint()); if (FIND.equals(u)) GmtBoxes.show(ChristmasBanner.this); else if (TRIAL.equals(u)) open(ccnue.vassal.CCNUEModule.alphaLink("trial", ccnue.vassal.CCNUEModule.alphaDiscord())); else if (u != null) open(u); }
    };
    addMouseListener(m); addMouseMotionListener(m);
  }

  /** The banner with its language row, or null when this build has no banner art. start: the alpha's first day. */
  public static JComponent create(LocalDate start) { return create(start, null, null); }
  /** As above, with "Find an opponent" at the right of the language row while {@code askOn} says so (the service's
   *  off switch; Mark, 22 Dec 2026: "we can always disable it if there are problems"). */
  public static JComponent create(LocalDate start, java.util.function.Consumer<Component> ask, java.util.function.BooleanSupplier askOn) { return create(start, ask, askOn, null); }
  /** As above, with a Lessons button that opens the lessons in the days' order (Mark, 22 Dec 2026: "I do not see lessons
   *  available in the 12 days panel beyond christmas eve"). */
  public static JComponent create(LocalDate start, java.util.function.Consumer<Component> ask, java.util.function.BooleanSupplier askOn, Runnable lessons) {
    BufferedImage bust = Art.get("alpha12_bust.jpg"), sack = Art.get("alpha12_sack.png"), script = Art.get("alpha12_napoleonics.png");
    if (bust == null || sack == null || script == null) return null;
    Font b = font("alpha12_caladea_bold.ttf", Font.SERIF, Font.BOLD), r = font("alpha12_caladea.ttf", Font.SERIF, Font.PLAIN),
        i = font("alpha12_caladea_italic.ttf", Font.SERIF, Font.ITALIC);
    JPanel p = new JPanel(new BorderLayout()); p.setBackground(new Color(0x163d2a));
    p.add(new ChristmasBanner(bust, sack, script, b, r, i, start), BorderLayout.CENTER);
    if (ask == null) { p.add(languages(), BorderLayout.SOUTH); return p; }
    JPanel bar = new JPanel(new BorderLayout()); bar.setBackground(new Color(0x245c3e));
    bar.add(languages(), BorderLayout.CENTER);
    JButton askB = new ccue.ui.ReadableButton(I18n.t("ui.lfg.button")); askB.setToolTipText(ccnue.ui.Tip.wrap(I18n.t("ui.lfg.tip")));
    askB.addActionListener(e -> ask.accept(askB));
    JPanel east = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 3)); east.setOpaque(false); east.add(askB);
    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0)); right.setOpaque(false);
    if (lessons != null) {
      JButton lb = new ccue.ui.ReadableButton(I18n.t("ui.alpha.lessons")); lb.setToolTipText(ccnue.ui.Tip.wrap(I18n.t("ui.alpha.lessonsTip")));
      // the 12 Days window closes first, as Join does, so the lessons are not under it
      lb.addActionListener(e -> { Window w = SwingUtilities.getWindowAncestor(lb); if (w != null) w.dispose(); SwingUtilities.invokeLater(lessons); });
      JPanel lp = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 3)); lp.setOpaque(false); lp.add(lb); right.add(lp);
    }
    right.add(east);
    bar.add(right, BorderLayout.EAST);
    Runnable show = () -> { boolean v = askOn == null || askOn.getAsBoolean(); if (east.isVisible() != v) { east.setVisible(v); bar.revalidate(); } };
    show.run();
    Timer t = new Timer(2000, e -> show.run()); t.start();   // follows the service's answer as the window refreshes
    p.addHierarchyListener(e -> { if (!p.isDisplayable()) t.stop(); });
    p.add(bar, BorderLayout.SOUTH);
    return p;
  }

  private static Font font(String art, String fallback, int style) {
    try (InputStream in = Art.stream(art)) { if (in != null) return Font.createFont(Font.TRUETYPE_FONT, in); } catch (Exception e) { }
    return new Font(fallback, style, 12);
  }
  private static BufferedImage vassalLogo() {
    try (InputStream in = ChristmasBanner.class.getResourceAsStream("/images/VASSAL-256x256.png")) { return in == null ? null : javax.imageio.ImageIO.read(in); }
    catch (Exception e) { return null; }
  }

  /** The design's scale and offset in this component. */
  private double scale() { return Math.min(getWidth() / (double) DW, getHeight() / (double) DH); }
  private double ox() { return (getWidth() - DW * scale()) / 2; }

  private String link(Point p) {
    double s = scale(), x = (p.x - ox()) / s, y = p.y / s;
    for (Object[] l : links) if (((Rectangle2D) l[0]).contains(x, y)) return (String) l[1];
    return null;
  }
  @Override public String getToolTipText(MouseEvent e) {
    String u = link(e.getPoint()); if (FIND.equals(u)) return I18n.t("ui.box.find"); if (u != null) return u;
    double s = scale(), x = (e.getX() - ox()) / s, y = e.getY() / s;
    return bustBox.contains(x, y) ? "<html>" + esc(I18n.t("ui.alpha.banner.portrait")) + "<br>" + esc(I18n.t("ui.alpha.banner.hat")) + "</html>" : null;
  }
  private static void open(String u) {
    new Thread(() -> { try { Desktop.getDesktop().browse(new URI(u)); } catch (Exception e) { } }, "ccnue-banner-link").start();
  }

  @Override protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create(); int w = getWidth(), h = getHeight();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    g.setPaint(new GradientPaint(0, 0, new Color(16, 52, 30), 0, h, new Color(16, 58, 30))); g.fillRect(0, 0, w, h);
    double s = scale(); g.translate(ox(), 0); g.scale(s, s);
    paintDesign(g);
    g.dispose();
  }

  /** Draws the 1200 x 340 design. */
  void paintDesign(Graphics2D g) {
    links.clear();
    Random r = new Random(9);   // the same snow every time, kept off the lettering
    g.setColor(new Color(235, 240, 245));
    for (int i = 0; i < 70; i++) {
      int x = 345 + r.nextInt(DW - 355), y = 8 + r.nextInt(DH - 16), d = new int[]{1, 1, 2, 2, 3}[r.nextInt(5)];
      if (x > 355 && x < 935 && y > 50 && y < 325) continue;
      g.fillOval(x - d, y - d, 2 * d, 2 * d);
    }
    g.setColor(GOLD); g.setStroke(new BasicStroke(3f)); g.drawRect(5, 5, DW - 11, DH - 11);
    g.drawImage(bust, 10, 10, 320, 320, null);
    g.setStroke(new BasicStroke(4f)); g.drawRect(12, 12, 316, 316);

    int x0 = 370;
    g.setFont(bold.deriveFont(30f)); g.setColor(CREAM);
    String t1 = "12 Days of Christmas"; g.drawString(t1, x0, 108);
    double w1 = g.getFontMetrics().getStringBounds(t1, g).getWidth();
    double sh = 70, sw = script.getWidth() * sh / script.getHeight(), sx = x0 + w1 + 10, sy = 108 - sh * 0.64;
    g.drawImage(script, (int) sx, (int) sy, (int) sw, (int) sh, null);
    // the module's Find a copy, with GMT's and the other sellers' links (Mark, 21 Dec 2026: "the page with the buy links
    // from 3rd party sites as well. I mean that one")
    links.add(new Object[]{new Rectangle2D.Double(sx, sy, sw, sh), FIND});

    g.setFont(bold.deriveFont(26f)); g.setColor(CREAM); g.drawString("Ultimate Edition for Vassal", x0, 152);

    fit(g, regular, 23f, I18n.t("ui.alpha.banner.trial") + "  ·  " + dates, 640);
    double x = linked(g, I18n.t("ui.alpha.banner.trial"), x0, 212, TRIAL);
    g.setColor(SOFT); g.drawString("  ·  " + dates, (float) x, 212);

    // the credits in the player's language; "GMT Games" stays a link inside its sentence
    String pub = I18n.t("ui.alpha.banner.published", "\u0001"); int at = pub.indexOf('\u0001');
    String p1 = at < 0 ? pub : pub.substring(0, at), p2 = at < 0 ? "" : pub.substring(at + 1);
    fit(g, italic, 17f, p1 + "GMT Games" + p2, 560);
    g.setColor(CREDIT); g.drawString(p1, x0, 269);
    x = at < 0 ? x0 + g.getFontMetrics().getStringBounds(p1, g).getWidth() : linked(g, "GMT Games", x0 + g.getFontMetrics().getStringBounds(p1, g).getWidth(), 269, GMT_HOME);
    g.setColor(CREDIT); g.drawString(p2, (float) x, 269);
    String gd = I18n.t("ui.alpha.banner.design"); fit(g, italic, 17f, gd, 560); g.drawString(gd, x0, 291);
    String mc = I18n.t("ui.alpha.banner.module"); fit(g, italic, 17f, mc, 560);
    g.drawString(mc, x0, 314);

    double hh = DH - 24, ww = sack.getWidth() * hh / sack.getHeight();
    g.drawImage(sack, (int) (DW - ww - 8), 12, (int) ww, (int) hh, null);
    // the game boxes at the top of the sack open Find a copy (Mark, 21 Dec 2026: "I was expecting a link to the "find a
    // copy" panel here (on the boxes)")
    links.add(new Object[]{new Rectangle2D.Double(DW - ww - 8 + ww * 0.22, 12 + hh * 0.05, ww * 0.57, hh * 0.28), FIND});
    if (logo != null) {
      Composite c = g.getComposite(); g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.92f));
      g.drawImage(logo, 1063, 243, 58, 58, null); g.setComposite(c);
      links.add(new Object[]{new Rectangle2D.Double(1063, 243, 58, 58), VASSAL_HOME});
    }
  }

  private static String esc(String t) { return t.replace("&", "&amp;").replace("<", "&lt;"); }

  /** Sets the font at {@code size}, smaller (to 10) until {@code text} fits {@code room} design units. */
  private static void fit(Graphics2D g, Font f, float size, String text, double room) {
    if (f.canDisplayUpTo(text) != -1) f = new Font(Font.SERIF, f.getStyle(), f.getSize());   // Japanese, Korean, Chinese: the banner's fonts have no such letters
    float sz = size; g.setFont(f.deriveFont(sz));
    while (g.getFontMetrics().getStringBounds(text, g).getWidth() > room && sz > 10) g.setFont(f.deriveFont(sz -= 0.5f));
  }

  /** Draws a gold, underlined link at x (baseline y) and returns the x after it. */
  private double linked(Graphics2D g, String text, double x, float y, String url) {
    FontMetrics fm = g.getFontMetrics(); Rectangle2D b = fm.getStringBounds(text, g);
    g.setColor(GOLD_TEXT); g.drawString(text, (float) x, y);
    g.setStroke(new BasicStroke(1f)); g.draw(new java.awt.geom.Line2D.Double(x, y + 3, x + b.getWidth(), y + 3));
    links.add(new Object[]{new Rectangle2D.Double(x, y - fm.getAscent(), b.getWidth(), fm.getAscent() + fm.getDescent()), url});
    return x + b.getWidth();
  }

  /** "Play in your language:" and each language, which says how to switch Vassal to it, in that language. */
  static JComponent languages() {
    // wraps to a second line in a narrow window, never cut off (Mark, 20 Dec 2026: "always wrap text or extend the window")
    JPanel row = new JPanel(new ccue.ui.BrowserLook.WrapLayout(FlowLayout.CENTER, 9, 4)); row.setBackground(new Color(0x245c3e));
    row.setBorder(new EmptyBorder(1, 8, 2, 8));
    JLabel head = new JLabel(I18n.t("ui.alpha.langs")); head.setForeground(new Color(0xf6efdc)); row.add(head);
    for (String[] l : LANGS) {
      JLabel a = new JLabel(l[1]); a.setForeground(new Color(0xf3d77a));
      a.setFont(a.getFont().deriveFont(java.util.Map.of(java.awt.font.TextAttribute.UNDERLINE, java.awt.font.TextAttribute.UNDERLINE_ON)));
      a.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      a.addMouseListener(new MouseAdapter() { @Override public void mouseClicked(MouseEvent e) { howTo(row, l[0], l[1]); } });
      row.add(a);
    }
    return row;
  }
  static void howTo(Component near, String lang, String name) {
    String how = ccnue.engine.Text.of(lang).t("ui.alpha.langHow", ccue.setup.Settings.where());   // Settings (Cmd+,) on newer Macs
    JTextArea ta = new JTextArea(how, 0, 34); ta.setLineWrap(true); ta.setWrapStyleWord(true); ta.setEditable(false); ta.setOpaque(false);
    ta.setFont(UIManager.getFont("Label.font")); ta.setBorder(null); ta.setSize(380, 10);
    JOptionPane.showMessageDialog(near, ta, name, JOptionPane.INFORMATION_MESSAGE);
  }
}

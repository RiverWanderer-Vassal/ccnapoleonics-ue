// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.ui.Coach;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Objects;
import javax.swing.*;
import javax.swing.border.*;

/** Floating enlargement of a card or piece, shown on hover. */
public final class Magnifier {
  private static Popup popup;
  private static Object key;
  private Magnifier() {}

  public static void show(Component owner, Object k, JComponent content, Point screen) { show(owner, k, content, screen, Integer.MAX_VALUE); }
  /** As show, with the card kept left of a screen x (the map's buttons, which must stay clear: Mark, 14 Nov 2026); a card
   *  that would reach past it goes to the pointer's left instead. */
  public static void show(Component owner, Object k, JComponent content, Point screen, int maxRight) {
    if (popup != null && Objects.equals(k, key)) return;
    hide();
    key = k;
    Coach.signal("hover");   // the module tutorial: a hover card was shown
    Dimension d = content.getPreferredSize();
    Rectangle sb = inWindow(owner, d);
    if (screen.x + d.width > maxRight) screen = new Point(Math.min(maxRight, screen.x - 44) - d.width, screen.y);
    int x = Math.max(sb.x + 4, Math.min(screen.x, sb.x + sb.width - d.width - 4));
    int y = Math.max(sb.y + 4, Math.min(screen.y, sb.y + sb.height - d.height - 4));
    // never under the pointer (Mark, 14 Nov 2026: near the screen's foot or side the card, pushed back on screen, came up
    // under the pointer; the board then lost the pointer, closed the card, found the pointer again and reopened it, fast)
    Point at = clear(sb, Math.min(maxRight, sb.x + sb.width - 4), d, pointer(), x, y); x = at.x; y = at.y;
    JComponent guarded = new Guarded(content);
    shownOwner = owner; shownContent = guarded; shownRight = maxRight; dodged = false;
    popup = popupAt(owner, guarded, x, y);
    popup.show();
    shown++;
    Window ow = owner == null ? null : SwingUtilities.getWindowAncestor(owner), pw = SwingUtilities.getWindowAncestor(guarded);
    lastKind = pw == null ? "none" : pw == ow ? "in the window" : "own window";
  }
  // ---- what the hover cards did this session, for the debug details of a report (vassal-module-issues #193, 0.1.516:
  // "the popups for hovering over a card were blank as well as the full unit info ... Just big white boxes", Windows 11,
  // Java 27; not seen on any other computer, and nothing in that report said why)
  static int shown, painted, boxesPainted, closedUnpainted; static String lastKind = "", lastScale = "";
  static final java.util.List<String> paintErrors = new java.util.ArrayList<>();
  /** One line on the hover cards: how many were shown and painted, at what screen scale, and any error painting one. */
  public static String debugLine() {
    int open = shownContent instanceof Guarded && !((Guarded) shownContent).done ? 1 : 0;
    return "Hover cards: " + shown + " shown, " + boxesPainted + " of them painted, " + closedUnpainted + " closed before their first paint"
        + (open > 0 ? ", 1 open and not painted yet" : "") + " (" + painted + " paints)" + (lastKind.isEmpty() ? "" : ", last " + lastKind)
        + (lastScale.isEmpty() ? "" : ", screen scale " + lastScale) + ", Java2D " + System.getProperty("sun.java2d.d3d", "-") + "/" + System.getProperty("sun.java2d.opengl", "-") + " " + ccue.ui.GraphicsCards.pipeline()
        + (paintErrors.isEmpty() ? "" : "\n  errors painting them: " + String.join("\n  ", paintErrors));
  }
  /** The hover card as shown: paints it, noting that it was painted and any error (the first few, each once). */
  static final class Guarded extends JPanel {
    boolean done;   // painted at least once
    Guarded(JComponent c) { super(new BorderLayout()); setOpaque(false); add(c); }
    @Override public void paint(Graphics g) {
      painted++; if (!done) { done = true; boxesPainted++; }
      if (g instanceof Graphics2D) { java.awt.geom.AffineTransform t = ((Graphics2D) g).getTransform(); lastScale = String.format(java.util.Locale.ROOT, "%.2f", t.getScaleX()); }
      try { super.paint(g); }
      catch (RuntimeException | Error e) {
        StackTraceElement[] st = e.getStackTrace(); StringBuilder b = new StringBuilder(e.toString());
        for (int i = 0; i < Math.min(4, st.length); i++) b.append(" at ").append(st[i]);
        String line = b.toString();
        if (paintErrors.size() < 5 && !paintErrors.contains(line)) { paintErrors.add(line); e.printStackTrace(); }
      }
    }
  }
  /**
   * The card at screen (x, y): a card inside its window is drawn in the window's own popup layer, painted with the rest of
   * the window; only a card too big for its window gets a window of its own. Swing's popups put a card that fits into an
   * AWT panel of its own inside the window (a "medium-weight" popup: a native child window with its own drawing surface),
   * and some Windows players saw those as blank white boxes in battles (vassal-module-issues #179, #193; Grant, GeForce
   * 3070, 25 Dec 2026: "they worked fine in the tutorials"), while everything drawn in the window itself showed.
   */
  static Popup popupAt(Component owner, JComponent c, int x, int y) {
    Window w = owner == null ? null : (owner instanceof Window ? (Window) owner : SwingUtilities.getWindowAncestor(owner));
    if (w instanceof RootPaneContainer && w.isShowing()) {
      JLayeredPane lp = ((RootPaneContainer) w).getLayeredPane();
      if (lp != null && lp.isShowing()) {
        Dimension d = c.getPreferredSize(); Point o = lp.getLocationOnScreen();
        Rectangle r = new Rectangle(x - o.x, y - o.y, d.width, d.height);
        if (new Rectangle(lp.getSize()).contains(r)) return new InLayer(lp, c, r);
      }
    }
    return PopupFactory.getSharedInstance().getPopup(owner, c, x, y);
  }
  /** A card in its window's popup layer: an ordinary Swing component, drawn by the window like everything else in it. */
  static final class InLayer extends Popup {
    final JLayeredPane lp; final JComponent c; final Rectangle r;
    InLayer(JLayeredPane lp, JComponent c, Rectangle r) { this.lp = lp; this.c = c; this.r = r; }
    @Override public void show() { c.setBounds(r); lp.add(c, JLayeredPane.POPUP_LAYER, 0); c.validate(); lp.repaint(r); }
    @Override public void hide() { if (c.getParent() == lp) { lp.remove(c); lp.repaint(r); } }
  }
  /** A place for a card of size d at (x, y), moved off the pointer if it would lie under it: above, left, right or below. */
  static Point clear(Rectangle sb, int right, Dimension d, Point ptr, int x, int y) {
    if (ptr == null || !new Rectangle(x - 6, y - 6, d.width + 12, d.height + 12).contains(ptr)) return new Point(x, y);
    int[][] tries = {
      { x, ptr.y - 18 - d.height },          // above the pointer
      { ptr.x - 18 - d.width, y },           // to its left
      { ptr.x + 18, y },                     // to its right
      { x, ptr.y + 18 },                     // below it
      { ptr.x - 18 - d.width, ptr.y - 18 - d.height }, { ptr.x + 18, ptr.y - 18 - d.height } };
    for (int[] t : tries) {
      int tx = Math.max(sb.x + 4, Math.min(t[0], right - d.width)), ty = Math.max(sb.y + 4, Math.min(t[1], sb.y + sb.height - d.height - 4));
      if (!new Rectangle(tx - 6, ty - 6, d.width + 12, d.height + 12).contains(ptr)) return new Point(tx, ty);
    }
    return new Point(x, y);
  }
  private static Component shownOwner; private static JComponent shownContent; private static int shownRight; private static boolean dodged;
  /** The board lost the pointer because the card came up under it (the system can move a card that would reach the Dock
   *  or the menu bar): the card is put elsewhere, once, and stays; true when so. Then the board keeps its hover rather
   *  than closing the card and opening it again and again (the flicker Mark saw, 14 Nov 2026). */
  public static boolean dodge() {
    if (popup == null || shownContent == null || !shownContent.isShowing()) return false;
    Point ptr = pointer(); if (ptr == null) return false;
    Rectangle r = new Rectangle(shownContent.getLocationOnScreen(), shownContent.getSize());
    if (!r.contains(ptr)) return false;
    if (dodged) return true;
    dodged = true;
    Rectangle sb = inWindow(shownOwner, r.getSize());
    Point at = clear(sb, Math.min(shownRight, sb.x + sb.width - 4), r.getSize(), ptr, r.x, r.y);
    popup.hide(); popup = popupAt(shownOwner, shownContent, at.x, at.y); popup.show();
    return true;
  }
  /** The screen the owner is on, less the menu bar and the Dock or task bar: macOS moves a window that would reach under
   *  them, which put the card back under the pointer (the flicker Mark saw near the board's foot, 14 Nov 2026). */
  static Rectangle usable(Component owner) {
    GraphicsConfiguration gc = owner.getGraphicsConfiguration();
    if (gc == null) return new Rectangle(0, 0, 4000, 3000);
    Rectangle b = gc.getBounds();
    try { Insets i = Toolkit.getDefaultToolkit().getScreenInsets(gc); b = new Rectangle(b.x + i.left, b.y + i.top, b.width - i.left - i.right, b.height - i.top - i.bottom); } catch (RuntimeException e) { }
    return b;
  }
  /**
   * Where a card of size d may go: inside the owner's window (Mark, Issus Epic, 21 Nov 2026: "make sure the popup stays in
   * this window"), on its screen; the whole usable screen only when the window is too small to hold the card. A card
   * inside its window is drawn in that window, so it never stands over another window or program.
   */
  static Rectangle inWindow(Component owner, Dimension d) {
    Rectangle sb = usable(owner);
    Window w = owner == null ? null : (owner instanceof Window ? (Window) owner : SwingUtilities.getWindowAncestor(owner));
    if (w == null || !w.isShowing()) return sb;
    Component base = w instanceof RootPaneContainer ? ((RootPaneContainer) w).getContentPane() : w;
    if (!base.isShowing()) return sb;
    Rectangle wb = new Rectangle(base.getLocationOnScreen(), base.getSize()).intersection(sb);
    return wb.width >= d.width + 8 && wb.height >= d.height + 8 ? wb : sb;
  }
  static Point pointer() { try { PointerInfo pi = MouseInfo.getPointerInfo(); return pi == null ? null : pi.getLocation(); } catch (RuntimeException e) { return null; } }
  /** What is shown (null: nothing). */
  public static Object key() { return key; }
  public static void hide() {
    if (shownContent instanceof Guarded && !((Guarded) shownContent).done) closedUnpainted++;   // gone before the screen drew it: not a blank
    if (popup != null) popup.hide(); popup = null; key = null; shownContent = null; }

  static JComponent frame(JComponent inner) {
    JPanel p = new JPanel(new BorderLayout());
    p.setBackground(new Color(0xf6f0dc));
    p.setBorder(new CompoundBorder(new LineBorder(new Color(0x8c7a52), 3), new EmptyBorder(6, 6, 6, 6)));
    p.add(inner);
    return p;
  }
  public static JComponent card(BufferedImage im, int w) {
    int h = im.getHeight() * w / im.getWidth();
    return frame(new JLabel(ccue.ui.SharpIcon.of(im, w, h)));
  }
  static final int WRAP_PX = 300;
  /** The narrowest a card with terrain notes is drawn, so its notes have room beside the terrain table. */
  static final int CARD_W = 640;
  /** The tallest the label-and-blocks column may be: the height of the shortest unit description (light cavalry). */
  static final int COLUMN_H = 118;
  /** The army's line infantry label height (px, unscaled): the blocks are drawn against it, as the cards draw them. */
  /** The fixed block size (as a reference label height): the British labels' at their hover-card scale. */
  /** The unit's full strength for the blocks drawn beside its label: its starting blocks (a Russian unit without a
   *  paper-strength block shows 3 solid blocks and no fourth; Mark, Czarnowo, 18 Nov 2026), never fewer than it has. */
  static int fullBlocks(ccnue.engine.Piece u) { return Math.max(u.blocks, u.startBlocks > 0 ? u.startBlocks : u.type.deployBlocks()); }
  static int blockRef() {
    ccnue.engine.Types.Nation b = ccnue.engine.Types.Nation.BRITISH;
    return (int) Math.round(refLabelHeight(b) * unitScale(b, null));
  }
  static int refLabelHeight(ccnue.engine.Types.Nation n) {
    BufferedImage r = Art.get("label_" + BoardCanvas.prefix(n) + "_LN.png");
    return r != null ? r.getHeight() : 96;
  }
  /** One scale for every label of an army, so their sizes stay in proportion: the tallest of its labels (the Leader's) and
   *  the tallest block column (four rows) both fit in {@link #COLUMN_H}. */
  static double unitScale(ccnue.engine.Types.Nation n, BufferedImage leader) {
    BufferedImage l = leader != null ? leader : Art.get("label_" + BoardCanvas.prefix(n) + "_LDR.png");
    int tallest = Math.max(l != null ? l.getHeight() : refLabelHeight(n), refLabelHeight(n));
    double blocks = Blocks.columnHeight(4, refLabelHeight(n));
    return Math.min(2.0, COLUMN_H / Math.max(tallest, blocks));
  }
  /** Large sticker(s) beside an HTML description. */
  /**
   * A place's name under its terrain tile, lettered as on the map (serif bold italic, dark brown on a light halo) at twice
   * the size of the plain label it replaced (Mark, 4 Nov 2026); a long name breaks onto more lines at the spaces.
   */
  static JComponent placeName(String name, int maxW) {
    Font f = new Font("Serif", Font.BOLD | Font.ITALIC, 24);
    FontMetrics fm = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics().getFontMetrics(f);
    java.util.List<String> lines = new java.util.ArrayList<>(); String cur = "";
    for (String w : name.trim().split("\\s+")) {
      String t = cur.isEmpty() ? w : cur + " " + w;
      if (!cur.isEmpty() && fm.stringWidth(t) > maxW) { lines.add(cur); cur = w; } else cur = t;
    }
    if (!cur.isEmpty()) lines.add(cur);
    int w = 0; for (String l : lines) w = Math.max(w, fm.stringWidth(l));
    int lh = fm.getAscent() + fm.getDescent() - 2, height = lh * lines.size() + 6;
    JComponent c = new JComponent() {
      @Override protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(f); g.setColor(new Color(0x2a1d0a));
        for (int i = 0; i < lines.size(); i++) BoardCanvas.drawCentred(g, lines.get(i), getWidth() / 2.0, 3 + fm.getAscent() + i * lh, 3);
        g.dispose();
      }
    };
    Dimension d = new Dimension(w + 8, height); c.setPreferredSize(d); c.setMaximumSize(d); c.setMinimumSize(d);
    return c;
  }

  private static void layoutAll(Container c) { c.doLayout(); for (Component k : c.getComponents()) if (k instanceof Container) layoutAll((Container) k); }
  /** The card's text; long lines wrap at WRAP_PX (Mark, 4 Nov 2026: two lines rather than one long one), or at width if given. */
  static JLabel textLabel(String html, Integer width) {
    JLabel t = new JLabel(html); t.setFont(new Font("SansSerif", Font.PLAIN, 13)); t.setVerticalAlignment(SwingConstants.TOP);
    boolean wrap = width != null || (html != null && html.regionMatches(true, 0, "<html>", 0, 6) && t.getPreferredSize().width > WRAP_PX + 40);
    if (wrap && html != null && html.regionMatches(true, 0, "<html>", 0, 6)) {
      t = new JLabel("<html><body style='width:" + (width != null ? width : WRAP_PX) + "px'>" + html.substring(6)); t.setFont(new Font("SansSerif", Font.PLAIN, 13)); t.setVerticalAlignment(SwingConstants.TOP);
    }
    return t;
  }
  /** Notes ("a<br>b") split into what fits in a column w wide and h high, and the rest; open b/i tags carried over. */
  static String[] fill(String notes, int w, int h) {
    java.util.List<String> tok = new java.util.ArrayList<>();   // words (spaces kept) and line breaks, tags kept whole
    StringBuilder cur = new StringBuilder(); boolean inTag = false;
    for (int i = 0; i < notes.length(); i++) {
      char ch = notes.charAt(i);
      if (!inTag && notes.startsWith("<br>", i)) { if (cur.length() > 0) tok.add(cur.toString()); tok.add("<br>"); cur.setLength(0); i += 3; continue; }
      cur.append(ch);
      if (ch == '<') inTag = true; else if (ch == '>') inTag = false;
      else if (ch == ' ' && !inTag) { tok.add(cur.toString()); cur.setLength(0); }
    }
    if (cur.length() > 0) tok.add(cur.toString());
    int lo = 0, hi = tok.size();
    while (lo < hi) {   // the most tokens whose column fits
      int mid = (lo + hi + 1) / 2;
      if (columnHeight(close(String.join("", tok.subList(0, mid))), w) <= h) lo = mid; else hi = mid - 1;
    }
    String side = String.join("", tok.subList(0, lo)), rest = String.join("", tok.subList(lo, tok.size()));
    while (side.endsWith("<br>")) side = side.substring(0, side.length() - 4);
    while (rest.startsWith("<br>")) rest = rest.substring(4);
    return new String[] { close(side), reopen(side) + rest };
  }
  private static int open(String s, String tag) { return Math.max(0, count(s, "<" + tag + ">") - count(s, "</" + tag + ">")); }
  private static int count(String s, String x) { int n = 0; for (int i = s.indexOf(x); i >= 0; i = s.indexOf(x, i + 1)) n++; return n; }
  private static String close(String s) { return s + (open(s, "i") > 0 ? "</i>" : "") + (open(s, "b") > 0 ? "</b>" : ""); }
  private static String reopen(String s) { return (open(s, "b") > 0 ? "<b>" : "") + (open(s, "i") > 0 ? "<i>" : ""); }
  private static int columnHeight(String html, int w) {
    if (html.isEmpty()) return 0;
    JLabel l = new JLabel("<html><table cellspacing=0 cellpadding=0 border=0><tr><td width=" + w + ">" + html + "</td></tr></table></html>");
    l.setFont(new Font("SansSerif", Font.PLAIN, 13));
    return l.getPreferredSize().height;
  }

  /**
   * A Conscript unit's round counter, under its label (Mark, 11 Nov 2026: "the larger mini player aid should show the
   * marker too"; "better the counter is below the block label ... centre the two in the available space"), in every scenario, at its size against the label: 16 mm across, the label's sticker 2 mm
   * narrower than the block (16 mm infantry, 20 mm cavalry, 26 mm artillery). Null for other units or with no art.
   */
  static JComponent conscriptCounter(ccnue.engine.Piece u, double labelW) {
    if (u == null || u.type == null || !BoardCanvas.hasMarker(u)) return null;
    BufferedImage im = BoardCanvas.markerArt(u); if (im == null) return null;
    double sticker = u.type.arm == ccnue.engine.Types.Arm.INFANTRY ? 16 : u.type.arm == ccnue.engine.Types.Arm.CAVALRY ? 20 : 26;
    int d = Math.max(16, (int) Math.round(labelW * BoardCanvas.counterMm(u) / sticker));
    return new JLabel(ccue.ui.SharpIcon.of(im, d, d));
  }
  /** The counters under a unit's label on the hover card: its square (or Battalion Mass) counter (Mark, EPIC15 Friedland,
   *  30 Nov 2026 [t7.1.125]: "Square - show below unit label in a mouseover"; 1 Dec 2026: "the square icon ... below the Inf
   *  picture"), and a Conscript's counter; side by side when both. Null when neither. */
  static JComponent underLabel(ccnue.engine.Piece u, double labelW) {
    JComponent cc = conscriptCounter(u, labelW);
    BufferedImage sq = BoardCanvas.squareCounter(PlayerAids.game.get(), u);
    if (sq == null) return cc;
    int d = Math.max(36, (int) Math.round(labelW * 0.55));   // about the size of the GMT counter against the label
    JLabel sl = new JLabel(ccue.ui.SharpIcon.of(sq, d, d));
    sl.setToolTipText(null);
    if (cc == null) return sl;
    JPanel both = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0)); both.setOpaque(false); both.add(sl); both.add(cc);
    return both;
  }
  /** The gap between a unit's label and its Conscript counter (px). */
  static final int COUNTER_GAP = 8;
  static JLabel scaled(BufferedImage im, double s) {
    return new JLabel(ccue.ui.SharpIcon.of(im, (int) Math.round(im.getWidth() * s), (int) Math.round(im.getHeight() * s)));
  }
  public static JComponent piece(BufferedImage unit, BufferedImage leader, String html) { return piece(unit, leader, html, null); }
  /** u: the unit, whose blocks are drawn beside its label as on the Army Reference Cards. */
  public static JComponent piece(BufferedImage unit, BufferedImage leader, String html, ccnue.engine.Piece u) { return piece(unit, leader, html, u, null, null); }
  /** tile: the hex's terrain tile, shown at the bottom of the left column beside the terrain table (Mark, 4 Nov 2026). */
  public static JComponent piece(BufferedImage unit, BufferedImage leader, String html, ccnue.engine.Piece u, BufferedImage tile, String place) {
    JPanel p = new JPanel(new BorderLayout(10, 0)); p.setOpaque(false);
    JPanel imgs = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); imgs.setOpaque(false);
    JComponent cc = null;   // the counters under the unit's label: its square, a Conscript's counter
    if (u != null && u.type != null) {
      // Mark, 4 Nov 2026: labels at their real-life proportions to one another (one scale for the army's labels), the
      // blocks sized against the army's line-infantry label as on the Army Reference Cards, and the whole column no
      // taller than the shortest unit description (a light cavalry unit's)
      double s = unitScale(BoardCanvas.blockNation(u), leader);
      int ref = blockRef();   // one block size for every army: the British Light Infantry's (Mark, 4 Nov 2026)
      JLabel ul = unit == null ? null : new JLabel(ccue.ui.SharpIcon.of(unit, (int) Math.round(unit.getWidth() * s), (int) Math.round(unit.getHeight() * s)));
      cc = unit == null ? null : underLabel(u, unit.getWidth() * s);
      if (cc != null) {
        // a Conscript: the counter under the label, centred on it (Mark, 11 Nov 2026: "better the counter is below the
        // block label"); the blocks beside the label, as on the Army Reference Cards
        JPanel g = new JPanel(new GridBagLayout()); g.setOpaque(false);
        GridBagConstraints k = new GridBagConstraints();
        k.gridx = 0; k.gridy = 0; k.anchor = GridBagConstraints.CENTER; g.add(ul, k);
        k.gridx = 1; k.anchor = GridBagConstraints.CENTER; k.insets = new Insets(0, 6, 0, 0); g.add(new Blocks(BoardCanvas.blockNation(u), u.blocks, fullBlocks(u), ref), k);
        // an attached Leader beside them, level with the label as without the counter
        if (leader != null) { k.gridx = 2; k.anchor = GridBagConstraints.CENTER; g.add(scaled(leader, s), k); }
        k.gridx = 0; k.gridy = 1; k.anchor = GridBagConstraints.CENTER; k.insets = new Insets(COUNTER_GAP, 0, 0, 0); g.add(cc, k);
        imgs.add(g);
      } else if (ul != null) {
        imgs.add(ul);
        imgs.add(new Blocks(BoardCanvas.blockNation(u), u.blocks, fullBlocks(u), ref));
      }
      if (leader != null && cc == null) imgs.add(new JLabel(ccue.ui.SharpIcon.of(leader, (int) Math.round(leader.getWidth() * s), (int) Math.round(leader.getHeight() * s))));
    } else {
      if (unit != null) imgs.add(new JLabel(new ImageIcon(unit.getScaledInstance(unit.getWidth() * 2, unit.getHeight() * 2, Image.SCALE_SMOOTH))));
      if (leader != null) {
        double s = leader.getHeight() > 0 ? Math.min(1.5, (double) COLUMN_H / leader.getHeight()) : 1.5;   // a lone Leader: the same height limit
        imgs.add(new JLabel(ccue.ui.SharpIcon.of(leader, (int) Math.round(leader.getWidth() * s), (int) Math.round(leader.getHeight() * s))));
      }
    }
    JComponent nameComp = null; JPanel westPanel = null;
    if (tile != null) {   // the terrain tile, centred in the space beside the terrain section, the place's name under it
      int th = 140, tw = (int) Math.round(tile.getWidth() * th / (double) tile.getHeight());
      JPanel west = new JPanel(new BorderLayout(0, 6)); west.setOpaque(false);
      if (cc != null) ((FlowLayout) imgs.getLayout()).setAlignment(FlowLayout.CENTER);   // a Conscript's group centred over the tile
      if (unit != null || leader != null) west.add(imgs, BorderLayout.NORTH);
      JPanel tp = new JPanel(new GridBagLayout()); tp.setOpaque(false);
      JPanel stack = new JPanel(); stack.setOpaque(false); stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
      // drawn here, whole, at once (Mark, 18 Dec 2026: the Hill + Field Works tile came up cut off at the bottom; a
      // getScaledInstance picture is made in the background and can be shown before it is finished)
      JLabel tl = new JLabel(ccue.ui.SharpIcon.of(tile, scaledNow(tile, tw, th))); tl.setAlignmentX(0.5f); stack.add(tl);
      if (place != null) {
        JComponent nl = placeName(place, Math.max(tw, 170)); nl.setAlignmentX(0.5f); stack.add(Box.createVerticalStrut(2)); stack.add(nl); nameComp = nl;
      }
      tp.add(stack);
      west.add(tp, BorderLayout.CENTER);
      p.add(west, BorderLayout.WEST); westPanel = west;
    } else if (cc != null) {   // a Conscript: the label and counter centred in the column beside the text, up and down
      JPanel c = new JPanel(new GridBagLayout()); c.setOpaque(false);
      c.add(imgs);
      p.add(c, BorderLayout.WEST);
    } else if (unit != null || leader != null) p.add(imgs, BorderLayout.WEST);
    // a terrain's notes wrap round the terrain table (Mark, 4 Nov 2026): first in the space to its right, then, once below
    // the table and the tile with its name, across the full width from the left
    String notes = null;
    if (html != null && html.contains(MiniAid.NOTES)) {
      int k = html.indexOf(MiniAid.NOTES);
      if (tile != null) { notes = html.substring(k + MiniAid.NOTES.length()).replace("</html>", "").replaceAll("</?div[^>]*>", ""); html = html.substring(0, k) + "</html>"; }
      else html = html.replace(MiniAid.NOTES, "");
    }
    // the objective lines: beside the place's name when there is room there, else last, across the card (Mark, 4 Nov 2026)
    StringBuilder obj = new StringBuilder();
    if (notes != null) {
      int a;
      while ((a = notes.indexOf(MiniAid.OBJ)) >= 0) {
        int e = notes.indexOf(MiniAid.OBJ_END, a); if (e < 0) break;
        if (obj.length() > 0) obj.append("<br>");
        obj.append(notes, a + MiniAid.OBJ.length(), e);
        notes = notes.substring(0, a) + notes.substring(e + MiniAid.OBJ_END.length());
      }
      notes = notes.replaceAll("(<br>){2,}", "<br>").replaceAll("^(<br>)+|(<br>)+$", "");
    }
    if (html != null) html = html.replace(MiniAid.OBJ, "").replace(MiniAid.OBJ_END, "");
    JLabel t = textLabel(html, null);
    p.add(t, BorderLayout.CENTER);
    String below = notes; int cardW = 0, bw = 0, westW = 0, colX = 0;
    if (notes != null && html.contains(MiniAid.SLOT) && html.contains(MiniAid.DICE)) {
      String dice = html.substring(html.indexOf(MiniAid.DICE) + MiniAid.DICE.length(), html.indexOf(MiniAid.DICE_END));
      Dimension dd = textLabel("<html>" + dice + "</html>", null).getPreferredSize();
      // the card keeps one width (at least CARD_W); the column beside the table runs to its right edge (Mark: use the space)
      Component west = ((BorderLayout) p.getLayout()).getLayoutComponent(BorderLayout.WEST);
      westW = west != null ? west.getPreferredSize().width + 10 : 0;
      // the narrowest card whose notes all fit in the column beside the table (Mark, 14 Nov 2026: "wrap text more
      // efficiently": a wide card left the column half empty); if none does, the widest (at least CARD_W), the rest below
      int widest = Math.max(p.getPreferredSize().width, CARD_W);
      int bare = westW + textLabel(html.replace(MiniAid.SLOT, ""), null).getPreferredSize().width;
      String[] split = null; int sideW = 0;
      for (int cw = Math.min(widest, Math.max(bare, westW + dd.width + 16 + 170)); ; cw = Math.min(widest, cw + 16)) {
        cardW = cw; sideW = Math.max(cardW - westW - dd.width - 16, 170);
        // one text width for the card: the widest body width that, with the side column in place, stays within it
        String cell = "<table cellspacing=0 cellpadding=0 border=0><tr><td width=" + sideW + ">%s</td></tr></table>";
        int want = cardW - westW; bw = (int) (want / 1.3);
        while (textLabel(html.replace(MiniAid.SLOT, String.format(cell, "")), bw).getPreferredSize().width > want && bw > 150) bw -= 6;
        // the slot's top: the text down to the end of the dice table, less the table
        String pre = html.substring(0, html.indexOf(MiniAid.DICE_END)) + "</td></tr></table></html>";
        int preH = textLabel(pre, bw).getPreferredSize().height;
        int top = preH - dd.height, westH = west != null ? west.getPreferredSize().height : 0;
        int room = Math.max(preH, westH) - top;
        split = fill(notes, sideW, room);
        if (cw >= widest || split[1].replaceAll("<[^>]*>", "").trim().isEmpty()) break;
      }
      // what does not fit beside the table runs on in the same column, straight under it (Mark, 18 Dec 2026: the Hill +
      // Field Works card's notes broke off mid-sentence and went on below the tile, a ragged column)
      split = new String[] { notes, "" };
      p.remove(t);
      String cell = "<table cellspacing=0 cellpadding=0 border=0><tr><td width=" + sideW + ">%s</td></tr></table>";
      t = textLabel(html.replace(MiniAid.SLOT, String.format(cell, split[0])), bw);
      p.add(t, BorderLayout.CENTER);
      below = split[1];
      colX = westW + dd.width + 10;   // where the column beside the table starts
    }
    boolean rest = below != null && !below.replaceAll("<[^>]*>", "").trim().isEmpty();
    if (obj.length() > 0 && !rest && nameComp != null && westPanel != null && bw > 0) {
      // beside the name, below the terrain text, centred on the name, if that keeps the card's height
      p.doLayout(); westPanel.setSize(westPanel.getPreferredSize()); layoutAll(westPanel);
      Point np = SwingUtilities.convertPoint(nameComp.getParent(), nameComp.getLocation(), westPanel);
      int nameMid = np.y + nameComp.getHeight() / 2, tH = t.getPreferredSize().height, westH = westPanel.getPreferredSize().height;
      JLabel ol = textLabel("<html>" + obj + "</html>", bw); ol.setVerticalAlignment(SwingConstants.TOP);
      int oH = ol.getPreferredSize().height, gap = Math.max(4, nameMid - oH / 2 - tH);
      if (tH + gap + oH <= westH) {
        p.remove(t);
        JPanel c = new JPanel(new BorderLayout()); c.setOpaque(false);
        ol.setBorder(BorderFactory.createEmptyBorder(gap, 0, 0, 0));
        c.add(t, BorderLayout.NORTH); c.add(ol, BorderLayout.CENTER);
        p.add(c, BorderLayout.CENTER);
        obj.setLength(0);
      }
    }
    // the notes run on from the column beside the table (Mark): under that column, left-aligned as it is (Mark, 11 Nov
    // 2026: a sentence's last words had been pushed to the card's right edge)
    // Mark, 18 Dec 2026 (the Hill + Field Works card): the run-on notes start exactly under that column, set by a border
    // in screen pixels (an HTML margin is scaled with the font and pushed them far to the right, a ragged column)
    JPanel south = new JPanel(); south.setOpaque(false); south.setLayout(new BoxLayout(south, BoxLayout.Y_AXIS));
    int target = Math.max(p.getPreferredSize().width, cardW);
    if (rest) { JLabel n = fitted("<div>" + below + "</div>", target - colX); n.setBorder(BorderFactory.createEmptyBorder(0, colX, 0, 0)); n.setAlignmentX(0f); south.add(n); }
    if (obj.length() > 0) { JLabel n = fitted("<div>" + obj + "</div>", target); n.setAlignmentX(0f); south.add(n); }
    if (south.getComponentCount() > 0) {
      JPanel all = new JPanel(new BorderLayout(0, 4)); all.setOpaque(false);
      all.add(p, BorderLayout.CENTER); all.add(south, BorderLayout.SOUTH);
      return frame(all);
    }
    return frame(p);
  }
  /** A picture scaled to w x h now, on this thread (halving first, then bilinear), complete when it returns. */
  static BufferedImage scaledNow(BufferedImage src, int w, int h) {
    BufferedImage cur = src;
    while (cur.getWidth() / 2 >= w && cur.getHeight() / 2 >= h) cur = drawn(cur, cur.getWidth() / 2, cur.getHeight() / 2);
    return drawn(cur, w, h);
  }
  private static BufferedImage drawn(BufferedImage src, int w, int h) {
    BufferedImage o = new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = o.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.drawImage(src, 0, 0, o.getWidth(), o.getHeight(), null); g.dispose();
    return o;
  }
  /** A label of HTML no wider than target pixels (Swing's CSS width is not the label's width: narrowed until it fits). */
  static JLabel fitted(String html, int target) {
    int w = target; JLabel n;
    do { n = new JLabel("<html><body style='width:" + w + "px'>" + html + "</body></html>"); n.setFont(new Font("SansSerif", Font.PLAIN, 13)); w -= 8; }
    while (n.getPreferredSize().width > target && w > 120);
    return n;
  }
}

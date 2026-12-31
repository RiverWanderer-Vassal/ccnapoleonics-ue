// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.ui.Tip;

import ccue.engine.Side;
import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The Classic Vassal toolbar's card windows (Mark, 28 Nov 2026: v4 players, "Classic Vassal", get the Epic v4 toolbar
 * "with the same underlying features"): v4's Card Manifest (the cards of the current game and where they are), Card
 * Piles & Square Boards (the decks, the discard piles and each side's Square Track) and, in EPIC games, the Courier Rack
 * over v4's own picture. Read only: the rules move the cards. Each follows the game while it is open and keeps its place.
 */
public final class CardWindows extends JComponent {
  public enum Kind { MANIFEST, PILES, COURIER }
  static final Color V4_GREY = new Color(204, 204, 204), INK = new Color(0x2b2418);
  private static final EnumMap<Kind, JDialog> open = new EnumMap<>(Kind.class);
  private static java.util.prefs.Preferences prefs() { return java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows"); }

  final GamePanel gp; final Kind kind;
  final List<Object[]> spots = new ArrayList<>();   // {Rectangle, hover text}
  CardWindows(GamePanel gp, Kind kind) { this.gp = gp; this.kind = kind; setOpaque(true); ToolTipManager.sharedInstance().registerComponent(this); }

  public static boolean isOpen(Kind k) { if (k == Kind.MANIFEST && !Game.alphaRules) return ccue.ui.CardManifest.isOpen("ccnue/cardManifest"); JDialog d = open.get(k); return d != null && d.isDisplayable(); }
  /** The toolbar's button: open the window, or close it when it is open. */
  public static void toggle(GamePanel gp, Kind k) {
    // the full build's manifest: core's window, which minimises like the chat and keeps its place; the Classic toolbar's
    // button and the card table's button open the same one (Mark, 31 Dec 2026)
    if (k == Kind.MANIFEST && !Game.alphaRules) { ccue.ui.CardManifest.toggle(gp, I18n.t("ui.v4tb.manifestTitle"), manifestHost(gp), "ccnue/cardManifest"); return; }
    if (isOpen(k)) { open.remove(k).dispose(); return; }
    String key = k.name().toLowerCase(Locale.ROOT);
    JDialog win = new JDialog(SwingUtilities.getWindowAncestor(gp), I18n.t(k == Kind.MANIFEST ? "ui.v4tb.manifestTitle" : k == Kind.PILES ? "ui.v4tb.cardPilesTitle" : "ui.v4tb.courierTitle"));
    win.setModalityType(Dialog.ModalityType.MODELESS);
    Component body;
    javax.swing.Timer t;
    if (k == Kind.MANIFEST) {
      if (Game.alphaRules) {   // the 12 Days build keeps its manifest as it shipped
        Manifest mf = new Manifest(gp);
        body = new JScrollPane(mf.tree);
        t = new javax.swing.Timer(1000, e -> mf.refresh());
      } else {
        ccue.ui.CardManifest.View mf = new ccue.ui.CardManifest.View(manifestHost(gp));
        body = new JScrollPane(mf.tree);
        t = new javax.swing.Timer(1000, e -> mf.refresh());
      }
    } else {
      CardWindows pane = new CardWindows(gp, k);
      JScrollPane sp = new JScrollPane(pane); sp.setBorder(null); sp.getViewport().setBackground(V4_GREY);
      body = sp;
      t = new javax.swing.Timer(1000, e -> { pane.revalidate(); pane.repaint(); });
    }
    win.setContentPane(new JPanel(new BorderLayout()));
    win.getContentPane().add(body, BorderLayout.CENTER);
    java.util.prefs.Preferences p = prefs();
    int[] def = k == Kind.COURIER ? new int[] { 160, 140, 830, 330 } : k == Kind.PILES ? new int[] { 140, 120, 720, 520 } : new int[] { 180, 120, 460, 560 };
    win.setBounds(p.getInt(key + ".x", def[0]), p.getInt(key + ".y", def[1]), p.getInt(key + ".w", def[2]), p.getInt(key + ".h", def[3]));
    win.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    win.addComponentListener(new java.awt.event.ComponentAdapter() {
      void save() { Rectangle b = win.getBounds(); java.util.prefs.Preferences q = prefs(); q.putInt(key + ".x", b.x); q.putInt(key + ".y", b.y); q.putInt(key + ".w", b.width); q.putInt(key + ".h", b.height); }
      @Override public void componentMoved(java.awt.event.ComponentEvent e) { save(); }
      @Override public void componentResized(java.awt.event.ComponentEvent e) { save(); }
    });
    win.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { t.stop(); open.remove(k, win); } });
    t.start();
    open.put(k, win);
    win.setVisible(true);
  }

  // ---------------------------------------------------------------- the Card Manifest
  /** v4's Card Manifest (Mark, 28 Nov 2026) on core CardManifest (v0.209.0; Mark, 31 Dec 2026: "a twisty list in the
   *  hierachy; Deck type (number of cards); card name (number of) - the individual status"): every card of the game by
   *  deck and by name, and where its copies are as this player sees them, each place in its colour: in a hand he may see,
   *  played, on a Square Track he may see, on the Courier Rack, discarded; core counts the rest as Hidden (the deck, the
   *  opponent's hand or Square Track). */
  /* Tested by harness/ManifestPrivacyCheck on core ccue.ui.ManifestPrivacy for every viewer (standard manifest.private). */
  static ccue.ui.CardManifest.Host manifestHost(GamePanel gp) {
    return new ccue.ui.CardManifest.Host() {
      @Override public List<ccue.ui.CardManifest.Deck> decks() { return manifest(gp); }
      @Override public String text(String key, Object... args) { return I18n.t(key, args); }
      /** Who is looking: the game, the seat, the sides this screen holds and which hands it shows face up now (pass and
       *  play's hand-over, a solo change of side, Choose side, another game all change it; core rebuilds the list then). */
      @Override public String viewer() {
        Game g = gp.c.game(); if (g == null) return "";
        StringBuilder b = new StringBuilder().append(System.identityHashCode(g)).append('|').append(gp.c.playerSide()).append('|').append(gp.c.mySeatName());
        for (Side s : Side.values()) b.append('|').append(s).append(gp.c.canAct(s)).append(gp.passPlayShows(s)).append(gp.faceUp(s, null)).append(gp.tacFaceUp(s));
        return b.toString();
      }
    };
  }
  static void add(Map<String, Map<String, Object[]>> places, String card, ccue.ui.CardManifest.Role role, String label, int n) {
    Map<String, Object[]> m = places.computeIfAbsent(card, x -> new LinkedHashMap<>());
    Object[] o = m.computeIfAbsent(role.name() + "|" + label, x -> new Object[] { role, label, 0 });
    o[2] = (Integer) o[2] + n;
  }
  static List<ccue.ui.CardManifest.Row> rows(Map<String, Integer> totals, Map<String, Map<String, Object[]>> places) {
    List<ccue.ui.CardManifest.Row> out = new ArrayList<>();
    Set<String> names = new LinkedHashSet<>(totals.keySet()); names.addAll(places.keySet());
    for (String n : names) {
      List<ccue.ui.CardManifest.Place> pl = new ArrayList<>();
      for (Object[] o : places.getOrDefault(n, Collections.emptyMap()).values()) pl.add(new ccue.ui.CardManifest.Place((ccue.ui.CardManifest.Role) o[0], (String) o[1], (Integer) o[2]));
      out.add(new ccue.ui.CardManifest.Row(n, totals.getOrDefault(n, 0), pl));
    }
    return out;
  }
  /** The manifest as core's decks: only what this player may see is reported; core works out Hidden. */
  static List<ccue.ui.CardManifest.Deck> manifest(GamePanel gp) {
    List<ccue.ui.CardManifest.Deck> out = new ArrayList<>();
    Game g = gp.c.game();
    if (g == null) return out;
    Side[] sides = { Side.TOP, Side.BOTTOM };
    ccue.ui.CardManifest.Role HAND = ccue.ui.CardManifest.Role.IN_HAND, PLAY = ccue.ui.CardManifest.Role.IN_PLAY,
        ASIDE = ccue.ui.CardManifest.Role.SET_ASIDE, DISC = ccue.ui.CardManifest.Role.DISCARDED;
    // Command cards
    Map<String, Integer> tot = new LinkedHashMap<>(); Map<String, Map<String, Object[]>> pl = new LinkedHashMap<>();
    for (Card c : Card.values()) { int n = c.countIn(g.deckName()); if (n > 0) tot.merge(I18n.card(c), n, Integer::sum); }
    // only what this viewer sees face up on the screen (Mark, 31 Dec 2026: "it is absolutely essential that manifest
    // feature does not reveal any information to a player or observer that is not known to them"): the hand window's and
    // square track's own rules (handShown, faceUp, po3Known, maySeeSquareCard, tacFaceUp, myTacticians), so team play,
    // Grand Battle corps, the CDG and Power of Three solo systems, hidden hands in solo and pass and play list here exactly
    // the faces the screen shows, and an observer sees no hand at all
    for (Side s : sides) if (gp.mayShowHand(s)) {
      String hand = I18n.t("ui.v4tb.mfPlaceHand", I18n.side(g, s)), sq = I18n.t("ui.v4tb.mfPlaceSquare", I18n.side(g, s));
      List<Card> h = gp.handShown(g, s);
      for (int k = 0; k < h.size(); k++) { Card c = h.get(k); if (c != null && (gp.faceUp(s, c) || gp.po3Known(s, k))) add(pl, I18n.card(c), HAND, hand, 1); }
      Card[] tr = g.squareTrack(s);
      boolean oneScreenBoth = gp.c.canAct(Side.TOP) && gp.c.canAct(Side.BOTTOM);   // solo: a hidden hand's Square Track is hidden too
      for (int i = 0; i < tr.length; i++) if (tr[i] != null && gp.maySeeSquareCard(g, s, i) && (!oneScreenBoth || gp.faceUp(s, null))) add(pl, I18n.card(tr[i]), ASIDE, sq, 1);
    }
    for (Card c : g.inPlay()) add(pl, I18n.card(c), PLAY, null, 1);
    for (Card c : g.rack()) add(pl, I18n.card(c), ASIDE, I18n.t("ui.v4tb.mfPlaceRack"), 1);
    for (Card c : g.discardPile()) add(pl, I18n.card(c), DISC, null, 1);
    out.add(new ccue.ui.CardManifest.Deck(I18n.t("ui.v4tb.mfDeckCommand"), rows(tot, pl)));
    // Tactician cards (GMT decks)
    if (g.gmtDeck()) {
      Map<String, Integer> tt = new LinkedHashMap<>(); Map<String, Map<String, Object[]>> tp = new LinkedHashMap<>();
      for (Tactician t : Tactician.values()) if (t.count > 0) tt.merge(I18n.t("tac." + t.name()), t.count, Integer::sum);
      for (Side s : sides) if (gp.mayShowHand(s) && gp.tacFaceUp(s)) { String hand = I18n.t("ui.v4tb.mfPlaceHand", I18n.side(g, s)); for (Tactician t : gp.myTacticians(g, s)) if (t != null) add(tp, I18n.t("tac." + t.name()), HAND, hand, 1); }
      for (Tactician t : g.tacticianDiscard()) add(tp, I18n.t("tac." + t.name()), DISC, null, 1);
      out.add(new ccue.ui.CardManifest.Deck(I18n.t("ui.v4tb.mfDeckTactician"), rows(tt, tp)));
    }
    return out;
  }

  // ---------------------------------------------------------------- the 12 Days build's Card Manifest (unchanged)
  /** v4's Card Manifest (Mark, 28 Nov 2026): every card of the game by deck and by name, with how many copies; a card's
   *  twisty opens where its copies are as this player sees them: in a hand he may see, played, on a Square Track he may
   *  see, on the Courier Rack, discarded, or hidden (the deck, the opponent's hand or Square Track). */
  static final class Manifest {
    final GamePanel gp; final javax.swing.tree.DefaultMutableTreeNode root = new javax.swing.tree.DefaultMutableTreeNode();
    final javax.swing.tree.DefaultTreeModel model = new javax.swing.tree.DefaultTreeModel(root);
    final JTree tree = new JTree(model); String shown = "";
    Manifest(GamePanel gp) {
      this.gp = gp; tree.setRootVisible(false); tree.setShowsRootHandles(true);
      javax.swing.tree.DefaultTreeCellRenderer r = new javax.swing.tree.DefaultTreeCellRenderer();
      r.setLeafIcon(null); r.setOpenIcon(null); r.setClosedIcon(null); tree.setCellRenderer(r);
      tree.setFont(tree.getFont().deriveFont(13f)); tree.setRowHeight(0);
      refresh();
    }
    /** Each deck: {title, [card name, total, [status lines]]…}; rebuilt only when something changed, open twisties kept. */
    void refresh() {
      List<Object[]> decks = build(gp);
      String sig = Arrays.deepToString(decks.toArray());
      if (sig.equals(shown)) return;
      Set<String> openRows = new HashSet<>();
      for (int i = 0; i < tree.getRowCount(); i++) if (tree.isExpanded(i)) openRows.add(key(tree.getPathForRow(i)));
      boolean first = shown.isEmpty(); shown = sig;
      root.removeAllChildren();
      for (Object[] d : decks) {
        javax.swing.tree.DefaultMutableTreeNode dn = new javax.swing.tree.DefaultMutableTreeNode(d[0]);
        @SuppressWarnings("unchecked") List<Object[]> cs = (List<Object[]>) d[1];
        for (Object[] c : cs) {
          javax.swing.tree.DefaultMutableTreeNode cn = new javax.swing.tree.DefaultMutableTreeNode(c[0] + " ×" + c[1]);
          @SuppressWarnings("unchecked") List<String> st = (List<String>) c[2];
          for (String line : st) cn.add(new javax.swing.tree.DefaultMutableTreeNode(line));
          dn.add(cn);
        }
        root.add(dn);
      }
      model.reload();
      for (int i = 0; i < tree.getRowCount(); i++) {
        javax.swing.tree.TreePath tp = tree.getPathForRow(i);
        if ((first && tp.getPathCount() == 2) || openRows.contains(key(tp))) tree.expandRow(i);
      }
    }
    static String key(javax.swing.tree.TreePath tp) {
      StringBuilder b = new StringBuilder();
      for (Object o : tp.getPath()) { String t = String.valueOf(o); int x = t.lastIndexOf(" ×"); b.append('/').append(x > 0 ? t.substring(0, x) : t.replaceAll(" \\(\\d+\\)$", "")); }
      return b.toString();
    }
  }
  static void count(Map<String, int[]> m, String name, int slot, int n) { m.computeIfAbsent(name, x -> new int[7])[slot] += n; }
  /** The manifest as data. Slots: 0 hand, 1 played, 2 square, 3 rack, 4 discarded, 5 visible total, 6 total. */
  static List<Object[]> build(GamePanel gp) {
    List<Object[]> out = new ArrayList<>();
    Game g = gp.c.game();
    if (g == null) return out;
    Side[] sides = { Side.TOP, Side.BOTTOM };
    // Command cards
    Map<String, int[]> m = new LinkedHashMap<>(); Map<String, Map<Side, Integer>> inHand = new HashMap<>(), onSquare = new HashMap<>();
    int total = 0;
    for (Card c : Card.values()) { int n = c.countIn(g.deckName()); if (n > 0) { count(m, I18n.card(c), 6, n); total += n; } }
    for (Side s : sides) if (gp.mayShowHand(s)) {
      for (Card c : g.hand(s)) { count(m, I18n.card(c), 0, 1); inHand.computeIfAbsent(I18n.card(c), x -> new EnumMap<>(Side.class)).merge(s, 1, Integer::sum); }
      for (Card c : g.squareTrack(s)) if (c != null) { count(m, I18n.card(c), 2, 1); onSquare.computeIfAbsent(I18n.card(c), x -> new EnumMap<>(Side.class)).merge(s, 1, Integer::sum); }
    }
    for (Card c : g.inPlay()) count(m, I18n.card(c), 1, 1);
    for (Card c : g.rack()) count(m, I18n.card(c), 3, 1);
    for (Card c : g.discardPile()) count(m, I18n.card(c), 4, 1);
    out.add(new Object[] { I18n.t("ui.v4tb.mfCommand", total), lines(g, m, inHand, onSquare) });
    // Tactician cards (GMT decks)
    if (g.gmtDeck()) {
      Map<String, int[]> tm = new LinkedHashMap<>(); Map<String, Map<Side, Integer>> tHand = new HashMap<>();
      int tt = 0;
      for (Tactician t : Tactician.values()) if (t.count > 0) { count(tm, I18n.t("tac." + t.name()), 6, t.count); tt += t.count; }
      for (Side s : sides) if (gp.mayShowHand(s)) for (Tactician t : g.tacticianHand(s)) { String n = I18n.t("tac." + t.name()); count(tm, n, 0, 1); tHand.computeIfAbsent(n, x -> new EnumMap<>(Side.class)).merge(s, 1, Integer::sum); }
      for (Tactician t : g.tacticianDiscard()) count(tm, I18n.t("tac." + t.name()), 4, 1);
      out.add(new Object[] { I18n.t("ui.v4tb.mfTactician", tt), lines(g, tm, tHand, new HashMap<>()) });
    }
    return out;
  }
  static List<Object[]> lines(Game g, Map<String, int[]> m, Map<String, Map<Side, Integer>> inHand, Map<String, Map<Side, Integer>> onSquare) {
    List<Object[]> l = new ArrayList<>();
    List<String> names = new ArrayList<>(m.keySet()); Collections.sort(names, java.text.Collator.getInstance());
    for (String n : names) {
      int[] v = m.get(n); List<String> st = new ArrayList<>();
      for (Map.Entry<Side, Integer> e : inHand.getOrDefault(n, Collections.emptyMap()).entrySet()) st.add(I18n.t("ui.v4tb.mfHand", I18n.side(g, e.getKey()), e.getValue()));
      if (v[1] > 0) st.add(I18n.t("ui.v4tb.mfPlayed", v[1]));
      for (Map.Entry<Side, Integer> e : onSquare.getOrDefault(n, Collections.emptyMap()).entrySet()) st.add(I18n.t("ui.v4tb.mfSquare", I18n.side(g, e.getKey()), e.getValue()));
      if (v[3] > 0) st.add(I18n.t("ui.v4tb.mfRack", v[3]));
      if (v[4] > 0) st.add(I18n.t("ui.v4tb.mfDiscard", v[4]));
      int seen = v[0] + v[1] + v[2] + v[3] + v[4], hidden = Math.max(0, v[6] - seen);
      if (hidden > 0) st.add(I18n.t("ui.v4tb.mfHidden", hidden));
      l.add(new Object[] { n, Math.max(v[6], seen), st });
    }
    return l;
  }

  // ---------------------------------------------------------------- Card Piles & Square Boards, Courier Rack
  BufferedImage faded;   // the Card Piles painting at this width, its top faded out
  static final int CW = 110, CH = 160, PAD = 14, GAP = 12, HEAD = 24, MK = 40;
  /** The Courier Rack picture's five card slots (v4's courier rack.jpg, 812×291). */
  static Rectangle rackSlot(int i) { return new Rectangle(10 + 160 * i, 12, 152, 222); }

  @Override public Dimension getPreferredSize() {
    if (kind == Kind.COURIER) return new Dimension(812, 291);
    int w = getParent() instanceof JViewport ? getParent().getWidth() : 700;
    return new Dimension(Math.max(w, 2 * PAD + 4 * (CW + GAP)), layoutPiles(new ArrayList<>(), Math.max(w, 2 * PAD + 4 * (CW + GAP))));
  }
  @Override public String getToolTipText(java.awt.event.MouseEvent e) {
    for (Object[] o : spots) if (((Rectangle) o[0]).contains(e.getPoint())) return Tip.wrap((String) o[1]);
    return null;
  }
  /** {image, Rectangle, hover, label or null} for each card place, rows headed by their words; gives the height. */
  int layoutPiles(List<Object[]> out, int w) {
    Game g = gp.c.game();
    int y = PAD;
    if (g == null) return y + HEAD + PAD;
    List<Object[]> row = new ArrayList<>();
    BufferedImage back = CardFaces.back();
    row.add(new Object[] { g.deckSize() > 0 ? back : null, I18n.t("ui.v4tb.deck", g.deckSize()) });
    List<Card> d = g.discardPile();
    row.add(new Object[] { d.isEmpty() ? null : CardFaces.image(d.get(d.size() - 1)), I18n.t("ui.v4tb.discard", d.size()) + (d.isEmpty() ? "" : ": " + I18n.card(d.get(d.size() - 1))) });
    if (g.gmtDeck()) {
      row.add(new Object[] { g.tacticianDeckSize() > 0 ? CardFaces.tacticianBack() : null, I18n.t("ui.v4tb.tacDeck", g.tacticianDeckSize()) });
      List<Tactician> td = g.tacticianDiscard();
      row.add(new Object[] { td.isEmpty() ? null : CardFaces.tactician(td.get(td.size() - 1)), I18n.t("ui.v4tb.tacDiscard", td.size()) + (td.isEmpty() ? "" : ": " + I18n.t("tac." + td.get(td.size() - 1).name())) });
    }
    y = cardRow(out, null, row, y, w);
    // each side's Square Track as the board game's: its slots under the army's SQUARE 1… markers, up to 6 (Mark, 29 Nov
    // 2026: "just show the standard CCN square track and the number markers for that track, extended up to max slot 6")
    for (Side s : new Side[] { Side.TOP, Side.BOTTOM }) {
      Card[] sq = g.squareTrack(s); List<Object[]> r = new ArrayList<>();
      int n = Math.min(6, sq.length); for (int i = 6; i < sq.length; i++) if (sq[i] != null) n = i + 1;
      for (int i = 0; i < n; i++) { Card c = sq[i];
        r.add(new Object[] { c == null ? null : CardFaces.image(c), c == null ? I18n.t("ui.v4tb.squareEmpty") : I18n.card(c), ccnue.ui.BoardCanvas.squareMarker(g.scenario.sideNation.get(s), i + 1) }); }
      if (!r.isEmpty()) y = cardRow(out, I18n.t("ui.v4tb.square", I18n.side(g, s)), r, y, w);
    }
    return y + PAD;
  }
  int cardRow(List<Object[]> out, String head, List<Object[]> cards, int y, int w) {
    if (head != null) { out.add(new Object[] { null, new Rectangle(PAD, y, w - 2 * PAD, HEAD), head, head }); y += HEAD + 4; }
    int x = PAD, top = 0;
    for (Object[] c : cards) if (c.length > 2 && c[2] != null) top = MK + 4;   // a row of square slots: the markers above
    y += top;
    for (Object[] c : cards) {
      if (x > PAD && x + CW > w - PAD) { x = PAD; y += CH + GAP + 44 + top; }
      out.add(new Object[] { c[0], new Rectangle(x, y, CW, CH), c[1], null, c.length > 2 ? c[2] : null });
      x += CW + GAP;
    }
    return y + CH + GAP + 44;
  }
  @Override protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setColor(V4_GREY); g.fillRect(0, 0, getWidth(), getHeight());
    spots.clear();
    Game game = gp.c.game();
    Font base = getFont() != null ? getFont() : new Font(Font.SANS_SERIF, Font.PLAIN, 12);
    if (kind == Kind.COURIER) {
      BufferedImage bg = Art.get("v4tb_bg_courier.jpg"); if (bg != null) g.drawImage(bg, 0, 0, null);
      List<Card> rack = game == null ? Collections.<Card>emptyList() : game.rack();
      for (int i = 0; i < Math.min(5, rack.size()); i++) {
        Rectangle r = rackSlot(i); BufferedImage im = CardFaces.image(rack.get(i));
        if (im != null) { double s = Math.min(r.width / (double) im.getWidth(), r.height / (double) im.getHeight()); int w = (int) (im.getWidth() * s), h = (int) (im.getHeight() * s);
          g.drawImage(im, r.x + (r.width - w) / 2, r.y + (r.height - h) / 2, w, h, null); }
        spots.add(new Object[] { r, I18n.card(rack.get(i)) });
      }
      if (game == null || rack.isEmpty()) {
        String t = I18n.t(game == null ? "ui.v4tb.noGame" : game.rackSlots() == 0 ? "ui.v4tb.rackNone" : "ui.v4tb.rackEmpty");
        g.setFont(base.deriveFont(Font.BOLD, base.getSize2D() + 2)); FontMetrics fm = g.getFontMetrics();
        int tw = fm.stringWidth(t) + 20; SpecialWindow.plate(g, (812 - tw) / 2, 110, tw, 30); g.setColor(INK); g.drawString(t, (812 - tw) / 2 + 10, 110 + 20);
      }
      g.dispose(); return;
    }
    // the Epic Sideboard's painting behind the piles, as Epic v4's Command Cards window (Mark, 29 Nov 2026), cover-fitted
    BufferedImage bg = Art.get("v4tb_bg_sideboard.jpg");
    // the painting at the window's width, repeated down the piles, each copy fading in over the foot of the one above
    // (the Sideboard's painting is a wide band: one copy filling the window blew it up past reading)
    if (bg != null) { int w = getWidth(), h = (int) Math.ceil(bg.getHeight() * w / (double) bg.getWidth()), ov = h / 3;
      if (faded == null || faded.getWidth() != w) {
        faded = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); Graphics2D f = faded.createGraphics();
        f.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); f.drawImage(bg, 0, 0, w, h, null);
        f.setComposite(AlphaComposite.DstIn); f.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 0), 0, ov, Color.BLACK)); f.fillRect(0, 0, w, h); f.dispose();
      }
      g.drawImage(bg, 0, 0, w, h, null);
      for (int y = h - ov; y < getHeight(); y += h - ov) g.drawImage(faded, 0, y, null);
      g.setColor(new Color(0, 0, 0, 60)); g.fillRect(0, 0, getWidth(), getHeight()); }
    List<Object[]> items = new ArrayList<>(); layoutPiles(items, getWidth());
    if (game == null) { g.setFont(base.deriveFont(Font.BOLD)); FontMetrics fm = g.getFontMetrics(); String t = I18n.t("ui.v4tb.noGame");
      SpecialWindow.plate(g, PAD, PAD, fm.stringWidth(t) + 16, 24); g.setColor(INK); g.drawString(t, PAD + 8, PAD + 17); g.dispose(); return; }
    for (Object[] o : items) {
      Rectangle r = (Rectangle) o[1];
      if (o[3] != null) { g.setFont(base.deriveFont(Font.BOLD, base.getSize2D() + 1)); FontMetrics fm = g.getFontMetrics();
        SpecialWindow.plate(g, r.x - 4, r.y, fm.stringWidth((String) o[3]) + 16, HEAD); g.setColor(INK); g.drawString((String) o[3], r.x + 4, r.y + 17); continue; }
      BufferedImage mk = o.length > 4 ? (BufferedImage) o[4] : null;
      if (mk != null) { int mx = r.x + (r.width - MK) / 2, my = r.y - MK - 4;
        g.setColor(new Color(0, 0, 0, 110)); g.fillRoundRect(mx + 2, my + 2, MK, MK, 5, 5); g.drawImage(mk, mx, my, MK, MK, null); }
      BufferedImage im = (BufferedImage) o[0];
      if (im != null) ccue.ui.CardLanding.drawCard(BoardCanvas.anchored(g, r.getCenterX(), r.getCenterY()), im, new java.awt.geom.Rectangle2D.Double(r.x, r.y, r.width, r.height), new Color(0x555555), 1f, 1f, true);
      else { g.setColor(new Color(0xe6e3da)); g.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10); g.setColor(new Color(0x8a8578)); g.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10); }
      // the place's words under it on a plate, wrapped (never cut)
      g.setFont(base.deriveFont(base.getSize2D() - 1)); FontMetrics fm = g.getFontMetrics();
      List<String> lines = SpecialWindow.wrap((String) o[2], fm, r.width + 8);
      int lw = 0; for (String l : lines) lw = Math.max(lw, fm.stringWidth(l));
      SpecialWindow.plate(g, r.x - 3, r.y + r.height + 2, lw + 8, lines.size() * fm.getHeight() + 5);
      for (int i = 0; i < lines.size(); i++) { g.setColor(INK); g.drawString(lines.get(i), r.x + 1, r.y + r.height + 4 + fm.getAscent() + i * fm.getHeight()); }
      spots.add(new Object[] { r, o[2] });
    }
    g.dispose();
  }
}

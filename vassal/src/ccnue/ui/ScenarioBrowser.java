// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.ui.Coach;
import ccue.ui.TourPhases;
import ccue.ui.Tip;

import ccue.engine.Side;
import ccue.tournament.Schedule;

import ccnue.engine.*;
import ccnue.engine.Types.Nation;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.tree.*;

/**
 * Scenario browser: collections as a tree (like the CCN module's nested setup menus), a search box,
 * and a preview with the opening position, commanders, cards, banners and special rules.
 * Bottom row: which side to play, and Start.
 */
public final class ScenarioBrowser extends JPanel {
  /** Side choices. The values are protocol strings (compared and saved by the host): display them with {@link #sideText}. */
  public static final String FRENCH = "French", ALLIES = "Allies", SOLO = "Both sides (hot-seat)", OBSERVER = "Observer";
  /** A side drawn at random when the game starts (Mark, 12 Nov 2026: "taking a random side should be an option"). */
  public static final String RANDOM = "Random side";
  /** The Players the chooser opens with (Preferences › Game Setup, Mark, 12 Nov 2026): the side, and the opponent
   *  (0 a person, 1 Computer (Standard), 2 Computer (Stronger)) when a side is taken. */
  public static String defaultSide = SOLO; public static int defaultOpponent = 0;
  /** Where a game against a person opens (Mark, 14 Nov 2026: "by default, online"): ONLINE, HERE or EMAIL. */
  public static String defaultWhere = "ONLINE";
  /** The solo play the chooser opens with (Preferences › Game Setup › Solo play): 0 Standard, 1 Power of Three. */
  public static int defaultSoloMode = 0;
  /** EPIC with 4 players: each side's sub-commander (the Commander in Chief takes the French / Allies seat). */
  public static final String FRENCH_SUB = "French Corps Commander", ALLIES_SUB = "Allies Corps Commander";
  /** EPIC with 6 and 8 players: the section commanders' seats. */
  public static final String FRENCH_L = "French Left Corps Commander", FRENCH_C = "French Centre Corps Commander", FRENCH_R = "French Right Corps Commander", ALLIES_L = "Allies Left Corps Commander", ALLIES_C = "Allies Centre Corps Commander", ALLIES_R = "Allies Right Corps Commander";
  /** GX02 Waterloo with the option: a fifth Allied player commands the Prussian Flank March. */
  public static final String ALLIES_PRU = "Allies Prussian Commander";
  public static final String[] SEAT_CHOICES = { FRENCH_SUB, ALLIES_SUB, FRENCH_L, FRENCH_C, FRENCH_R, ALLIES_L, ALLIES_C, ALLIES_R, ALLIES_PRU };
  /** A side choice in the UI language (other values are returned unchanged). */
  public static String sideText(String sd) {
    if (FRENCH.equals(sd)) return I18n.t("ui.browser.side.french");
    if (ALLIES.equals(sd)) return I18n.t("ui.browser.side.allies");
    if (SOLO.equals(sd)) return I18n.t("ui.browser.side.solo");
    if (OBSERVER.equals(sd)) return I18n.t("ui.browser.side.observer");
    if (RANDOM.equals(sd)) return I18n.t("ui.browser.side.random");
    if (FRENCH_SUB.equals(sd)) return I18n.t("ui.browser.side.frenchSub");
    if (ALLIES_SUB.equals(sd)) return I18n.t("ui.browser.side.alliesSub");
    for (String[] x : new String[][] { { FRENCH_L, "frenchL" }, { FRENCH_C, "frenchC" }, { FRENCH_R, "frenchR" }, { ALLIES_L, "alliesL" }, { ALLIES_C, "alliesC" }, { ALLIES_R, "alliesR" } })
      if (x[0].equals(sd)) return I18n.t("ui.browser.side." + x[1]);
    return sd;
  }
  static String army(Scenario s, Side sd) { String raw = s.sideName.get(sd); return raw == null ? "" : I18n.text().rawOr("army." + raw, raw); }
  static String name(Scenario s) { return I18n.text().scenarioPart(s, "name"); }
  static String date(Scenario s) { return I18n.text().scenarioPart(s, "date"); }
  final List<Scenario> all = new ArrayList<>();
  /** The list's drill-down arrows (Mark, 11 Nov 2026): a plain triangle, right when a group is shut and down when it is
   *  open, in this list only. The look and feel's own handles (Metal's small "key") read badly here. */
  final JTree tree = new JTree() {
    @Override public void updateUI() {
      super.updateUI();
      if (getUI() instanceof javax.swing.plaf.basic.BasicTreeUI) {
        javax.swing.plaf.basic.BasicTreeUI ui = (javax.swing.plaf.basic.BasicTreeUI) getUI();
        ui.setCollapsedIcon(new Twisty(false)); ui.setExpandedIcon(new Twisty(true));
      }
    }
  };
  /** A drill-down triangle for the list's groups. */
  static final class Twisty implements Icon {
    final boolean open; Twisty(boolean open) { this.open = open; }
    public int getIconWidth() { return 14; } public int getIconHeight() { return 14; }
    public void paintIcon(Component c, Graphics g0, int x, int y) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setColor(new Color(0x6b5a37)); g.translate(x, y);
      java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
      if (open) { p.moveTo(2, 4); p.lineTo(12, 4); p.lineTo(7, 10.5); } else { p.moveTo(4, 2); p.lineTo(10.5, 7); p.lineTo(4, 12); }
      p.closePath(); g.fill(p); g.dispose();
    }
  }
  final JTextField search = new JTextField();
  /**
   * Group the list by game box / designer (official scenarios under their GMT box, everyone else's under the designer),
   * campaign, year or armies.
   */
  final JComboBox<String> groupBy = new JComboBox<>(DAYS.isEmpty() ? new String[] { I18n.t("ui.browser.by.boxDesigner"), I18n.t("ui.browser.by.campaign"), I18n.t("ui.browser.by.year"),
      I18n.t("ui.browser.by.army") } : new String[] { I18n.t("ui.browser.by.boxDesigner"), I18n.t("ui.browser.by.campaign"), I18n.t("ui.browser.by.year"),
      I18n.t("ui.browser.by.army"), I18n.t("ui.browser.by.day") });
  /** The alpha's 12 days of Christmas (Mark, 19 Dec 2026: "Categorise catalogue by day of christmas"): scenario code to its
   *  day (0 Christmas Eve, 1 to 12), set by the module from its ccnue/alpha-days.txt; empty in every other build. */
  public static final Map<String, Integer> DAYS = new LinkedHashMap<>();
  // ---------------------------------------------------------------- tournaments (core ccue.tournament; Mark, 30 Dec 2026:
  // "you can add tournies into CCN there are two in progress. Keep them out of the alpha")
  /** Group by › 🏆 Tournament: the 5th choice, offered only in a full build with a schedule (never in the alpha). */
  static final int BY_TOURN = 4;
  /** The last scenarios started on this computer (core RecentlyPlayed; the module sets the stored one as it opens). */
  public static volatile ccue.ui.RecentlyPlayed recent = new ccue.ui.RecentlyPlayed(null);
  /** Where Recently played sits in Group by: always the last choice (core v0.262.0), after the day or tournament choice. */
  int byRecent() { String w = I18n.t("ui.recent.group"); for (int i = groupBy.getItemCount() - 1; i >= 0; i--) if (w.equals(groupBy.getItemAt(i))) return i; return -1; }
  int lastBy;
  static boolean tournOn() { return DAYS.isEmpty() && !Tournaments.schedules().isEmpty(); }
  /** Who this player is in the selected tournament, the step they need, which of a match's games (core TournamentBar). */
  final ccue.ui.TournamentBar tournBar = new ccue.ui.TournamentBar(Tournaments.P, new ccue.ui.TournamentBar.Host() {
    public void changed() { tournamentsChanged(); }
    public String text(String key, Object... args) { return I18n.has(key) ? I18n.t(key, args) : null; }
  });
  /** The tournament round selected in the list, or null. */
  Item tournItem;
  /** Shows the tournament part again (after a sign-in, a name entered, a check done, another game picked). */
  /** The round on show was picked by the list itself (no current round known yet), not by the player: once the
   *  background check finds their games, the list moves to their current round. */
  boolean tournAuto;
  public void tournamentsChanged() {
    if (tournAuto && groupBy.getSelectedIndex() == BY_TOURN) { tournItem = null; rebuild(); return; }
    if (tournItem != null) selectItem(tournItem);
  }
  void selectItem(Item it) { tournAuto = false; tournItem = it.t == null ? null : it; select(it.s); }
  /** A 12 Days battle played only against Bernabotte, which takes this side (Mark, 24 Dec 2026, of The Lost Battle on Day
   *  1: "Fixed with bern[a]botte on the favoured side"): days.txt "GG00:bot=BOTTOM". The player takes the other side, here. */
  public static final Map<String, Side> FIXED_BOT = new HashMap<>();
  /** The side Bernabotte is fixed to in the chosen battle, or null. */
  Side fixedBot;
  void fixedBotView(Scenario s) {
    Side bot = FIXED_BOT.get(s.code);
    if (bot == null || !opponentAllowed() || s.frenchSide() == null) {
      if (fixedBot != null) { fixedBot = null; for (String sd : new String[] { FRENCH, ALLIES, RANDOM, SOLO, OBSERVER }) { JRadioButton b = sideButtons.get(sd); if (b != null) b.setEnabled(!taken.contains(sd) && (!RANDOM.equals(sd) || !taken.contains(FRENCH) || !taken.contains(ALLIES))); } opponent.setToolTipText(Tip.wrap(I18n.t("ui.browser.opponentTip"))); opponentView(); }
      return;
    }
    fixedBot = bot;
    String player = bot == s.frenchSide() ? ALLIES : FRENCH;
    for (Map.Entry<String, JRadioButton> e : sideButtons.entrySet()) e.getValue().setEnabled(e.getKey().equals(player));
    JRadioButton b = sideButtons.get(player); if (b != null) b.setSelected(true);
    if (opponent.getItemCount() > 1) opponent.setSelectedIndex(1);
    whereHere.setSelected(true);
    opponentView(); confirmRollsDefault();
    opponent.setToolTipText(Tip.wrap(I18n.t("ui.browser.fixedBot")));
  }
  /** Whether a day of the 12 days is open to this player (Mark, 20 Dec 2026: "Can't we just have the start (and any other
   *  game opening options) disabled for scenarios that are locked?"): a battle of a day not open yet is listed and shown
   *  in full, filters and all, but cannot be started. Set by the module from the service's calendar. */
  public static java.util.function.IntPredicate dayOpen = d -> true;
  /** A 12 days battle whose day has not opened for this player: shown, not started. */
  /** Accents dropped for the search (Rolica finds Roliça, Lutzen finds Lützen). */
  static String fold(String s) { return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", ""); }
  public static boolean notYet(String code) { Integer d = code == null ? null : DAYS.get(code); return d != null && !dayOpen.test(d); }
  /** "Day 3 (27 Dec)" for a battle of the 12 days. */
  static String dayText(int d) { return I18n.t("ui.browser.dayN", d, DAY_DATES.getOrDefault(d, "")); }
  /** Why a 12 days battle is not open yet: Day 1 waits for the Christmas Eve lessons, every later day for a finished
   *  game of the day before (Allan, tester, 22 Dec 2026: Roliça "not open yet" while he was still on the lessons). */
  public static String lockedText(Integer d) {
    return I18n.t(d != null && d == 1 ? "ui.browser.lockedDetailEve" : "ui.browser.lockedDetail", d == null ? "" : dayText(d));
  }
  /** The date each day opens (day 0 = 24 Dec), for its heading. */
  public static final Map<Integer, String> DAY_DATES = new HashMap<>();
  /** The scenario's page on commandsandcolors.net: a small button with the site's logo (Mark, 11 Nov 2026), named on hover. */
  final JButton online = new LogoButton();
  /** Filters: battlefield format (Standard, EPIC, Grand Battles) and game length by banners (Mark, 4 Nov 2026). */
  final JComboBox<String> formatFilter = new JComboBox<>(new String[] { I18n.t("ui.browser.fmt.all"), I18n.t("ui.browser.fmt.standard"), I18n.t("ui.browser.fmt.epic"), I18n.t("ui.browser.fmt.grand") });
  final JComboBox<String> lengthFilter = new JComboBox<>(new String[] { I18n.t("ui.browser.len.all"), I18n.t("ui.browser.len.45"), I18n.t("ui.browser.len.90"), I18n.t("ui.browser.len.120"), I18n.t("ui.browser.len.180"), I18n.t("ui.browser.len.longer") });
  /** 1 Standard, 2 EPIC, 3 Grand Battles (by battlefield width). */
  static int format(Scenario s) { return s.cols >= 26 ? 3 : s.cols >= 20 ? 2 : 1; }
  /** Length band: 1 under 6 banners (about 45 min), 2 six to eight (90), 3 nine to twelve (120), 4 thirteen or more (180),
   *  5 longer (Grand Battles). */
  static int length(Scenario s) { return format(s) == 3 ? 5 : s.banners < 6 ? 1 : s.banners <= 8 ? 2 : s.banners <= 12 ? 3 : 4; }
  final JCheckBox fanToo = new JCheckBox(I18n.t("ui.browser.fanToo"), true);
  /** Filter: how even the scenario plays by commandsandcolors.net's results (Mark, 13 Dec 2026; ccnue.engine.Balance):
   *  Any, then the bands in Balance.Band's order (High, Medium, Low, Indeterminate). */
  final JComboBox<String> balanceFilter = new JComboBox<>(new String[] { I18n.t("ui.browser.bal.all"), I18n.t("ui.browser.bal.high"), I18n.t("ui.browser.bal.medium"), I18n.t("ui.browser.bal.low"), I18n.t("ui.browser.bal.unknown", ccnue.engine.Balance.MIN_GAMES) });
  static String balanceName(ccnue.engine.Balance.Band b) {
    switch (b) { case HIGH: return I18n.t("ui.browser.bal.high"); case MEDIUM: return I18n.t("ui.browser.bal.medium"); case LOW: return I18n.t("ui.browser.bal.low"); default: return I18n.t("ui.browser.bal.unknown", ccnue.engine.Balance.MIN_GAMES); }
  }
  /** The special rule type filter (Mark, 23 Nov 2026; core standard "The scenario browser"): "" any, "cat:..." any of a
   *  category, else a rule type ({@link RuleTypes}); chosen from a nested menu under the button. */
  String ruleFilter = "";
  final JButton ruleButton = new ccue.ui.ReadableButton();
  static String SESSION_RULE = "";
  /** The opening position, scaled to fit its pane whatever the window size (never a cropped strip). */
  final FitImage preview = new FitImage();
  /** The battle's details: HTML that wraps to its pane's width. */
  final JEditorPane details = new JEditorPane("text/html", "");
  /** The battlefield preview: the whole map fitted to the pane; the mouse wheel zooms (about the pointer), dragging
   *  pans, double-click (or ⤢) fits it again. A new scenario always opens fitted. */
  static final class FitImage extends JComponent {
    BufferedImage im; double zoom = 1, cx = 0.5, cy = 0.5;
    Runnable onToggle;   // zoom 1 = whole map; (cx, cy) = map point at the centre
    /** The picture is the GMT setup sheet (Scenario view, Mark, 10 Nov 2026), not the painted battlefield. */
    boolean sheet;
    Point drag;
    /** The battlefield as drawn in the picture (for what lies under the pointer), and the hexes a tour step lights up. */
    BoardCanvas probe; boolean probeFigures; List<Board.Hex> lit = Collections.emptyList(); String litSpec; TourPhases phases;
    /** What the step is about (Tour.pieceStep; the Leaders tour 2), and the timer that flashes a lone one. */
    int litKind; final javax.swing.Timer litFlash = new javax.swing.Timer(80, e -> repaint());
    /** The section of the seat being chosen (6 and 8 players), shaded on the battlefield. */
    List<Board.Hex> section = Collections.emptyList();
    Board.Hex hoverHex; boolean hoverObj; Point lastMouse;
    /** A unit or terrain tour step: its hover card, drawn beside the battlefield (Mark, 5 Nov 2026), and the room kept for it. */
    BufferedImage card;
    static final int CARD_GAP = 12, BUTTONS = 40;
    /** The card's picture is drawn at this many pixels per point, so it stays sharp on a Retina screen when enlarged. */
    static final int CARD_RES = 3;
    /** The card's size as drawn (Mark, 18 Dec 2026: "the terrain tour displays unreadable player aids", Grand Battles):
     *  never smaller than CARD_MIN of its own size, where its text is still read easily (the map gives up the room, or the
     *  card lies over the map's edge, where it can be dragged aside), and enlarged up to CARD_MAX where the gap beside the
     *  battlefield allows it. */
    static final double CARD_MIN = 1.0, CARD_MAX = 1.6;
    /** The room kept beside the battlefield for the whole of a tour that shows cards (the widest card's width as drawn),
     *  so the battlefield stays where it is from step to step (Mark, 20 Nov 2026: "the map jerks around ... keep the map
     *  in a fixed location within the window"); 0 when none. */
    int reserveW;
    /** The tour's card is drawn by the layer over the battlefield and its buttons ({@link TourCardLayer}), not here. */
    boolean cardOnTop;
    /** Where the player dragged the tour's card, from its own place; kept for the rest of the tour (Mark, 22 Nov 2026). */
    Point cardMove;
    /** The card's place as shown: its own place moved as the player dragged it, kept inside the pane. */
    Rectangle cardAt() {
      Rectangle r = cardBounds(); if (r == null || cardMove == null) return r;
      r = new Rectangle(r); r.translate(cardMove.x, cardMove.y);
      r.x = Math.max(0, Math.min(r.x, getWidth() - r.width)); r.y = Math.max(0, Math.min(r.y, getHeight() - r.height));
      return r;
    }
    /** The width the battlefield is fitted to: the pane less the cards' room, when the map can still be read beside it. */
    int viewW() {
      int cw = reserveW > 0 ? reserveW : card == null ? 0 : card.getWidth() / CARD_RES;
      if (cw == 0 || im == null) return getWidth();
      // the map keeps at least 70% of the width it would have alone; a card wider than the room left lies over its edge
      int natural = (int) Math.min(getWidth(), (getHeight() - 2.0) * im.getWidth() / im.getHeight()) + 2;
      int v = Math.max((int) (natural * 0.70), getWidth() - (int) Math.ceil(cw * CARD_MIN + CARD_GAP + BUTTONS));
      return getWidth() - v >= 160 + CARD_GAP + BUTTONS ? v : getWidth();
    }
    /** Where the card is drawn: centred in the gap between the battlefield (as fitted) and the pane's edge (Mark, 20 Nov
     *  2026: "centre the mini player aid in the gap between the map and the window edge"), scaled down only to fit. */
    Rectangle cardBounds() {
      if (card == null) return null;
      boolean beside = viewW() < getWidth();
      int left = 6, right = getWidth() - 6;
      if (beside) {
        double fs = im == null ? 1 : Math.min((viewW() - 2.0) / im.getWidth(), (getHeight() - 2.0) / im.getHeight());   // the battlefield fitted (zoom 1)
        int mapRight = im == null ? viewW() : (int) Math.round(viewW() / 2.0 + im.getWidth() * fs / 2.0);
        left = mapRight + CARD_GAP / 2; right = getWidth() - BUTTONS;
      }
      int room = Math.max(40, right - left);
      double cw = card.getWidth() / (double) CARD_RES, ch = card.getHeight() / (double) CARD_RES;
      double k = Math.max(CARD_MIN, Math.min(CARD_MAX, room / cw));    // as large as the gap allows
      k = Math.min(k, (getHeight() - 8.0) / ch);                           // but the card always fits the pane's height
      k = Math.min(k, (getWidth() - 12.0) / cw);                           // and its width
      int w = (int) Math.round(cw * k), h = (int) Math.round(ch * k);
      int x = left + (room - w) / 2;
      if (w > room) x = Math.max(6, right - w);   // wider than the gap: over the battlefield's edge, flush with the gap's right
      return new Rectangle(x, Math.max(4, (getHeight() - h) / 2), w, h);
    }
    final javax.swing.Timer hoverTimer = new javax.swing.Timer(450, e -> showCard());
    /** Picture pixel under a point of this component. */
    double[] toPicture(int x, int y) { double[] m = toMap(x, y); return new double[] { m[0] * im.getWidth(), m[1] * im.getHeight() }; }
    /** The previews on screen, for the pointer (Mark, 5 Dec 2026, Halle v toganalper: "reciprocal miscalculation on where
     *  the pointer is for players whose board is inverted ... noticed before we started a game"). Over a preview the
     *  pointer went by the window, so a preview turned for one player showed it at the mirrored place for the other. */
    static final Set<FitImage> ALL = Collections.newSetFromMap(new WeakHashMap<>());
    { ALL.add(this); }
    /** A preview showing a battlefield now, or null. */
    static FitImage showing() { for (FitImage f : new ArrayList<>(ALL)) if (f.isShowing() && f.im != null && f.probe != null && f.probe.g() != null) return f; return null; }
    /** The point of the battlefield under a point of this preview, as a fraction of the battlefield seen from the bottom
     *  player's side (as BoardCanvas.toBoardFraction: the same on every screen, whichever way it is turned), or null. */
    double[] toBoardFraction(Point p) {
      if (im == null || probe == null || onButtons(p)) return null;
      double[] q = toPicture(p.x, p.y);
      return probe.toBoardFraction(new Point((int) Math.round(q[0]), (int) Math.round(q[1])));
    }
    /** The point of this preview for a fraction of the battlefield (another player's pointer), or null. */
    Point fromBoardFraction(double fx, double fy) {
      if (im == null || probe == null) return null;
      Point q = probe.fromBoardFraction(fx, fy); if (q == null) return null;
      double s = scale(), mx = q.x / (double) im.getWidth(), my = q.y / (double) im.getHeight();
      return new Point((int) Math.round(viewW() / 2.0 + (mx - cx) * s * im.getWidth()), (int) Math.round(getHeight() / 2.0 + (my - cy) * s * im.getHeight()));
    }
    boolean onButtons(Point p) { Rectangle cb = cardOnTop ? cardAt() : cardBounds(); if (cb != null && (cb.contains(p) || p.x >= viewW())) return true; return zoomButton(true).contains(p) || zoomButton(false).contains(p) || fitButton().contains(p); }
    /** The hex (and whether its objective marker) under the pointer, as on the battlefield. */
    void probeAt(Point p) {
      Board.Hex h = null; boolean obj = false;
      if (im != null && probe != null && !onButtons(p)) {
        double[] q = toPicture(p.x, p.y);
        boolean was = ViewOptions.on(ViewOptions.Opt.FIGURES); ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, probeFigures);
        try { h = probe.hexAtPicture(q[0], q[1]); obj = h != null && (sheet ? SetupSheet.objective(probe.g(), h) && probe.g().unitAt(h) == null && probe.g().leaderAt(h) == null : probe.objectiveAtPicture(h, q[0], q[1])); }   // the sheet has no markers: an empty objective hex is the objective's
        finally { ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, was); }
      }
      if (!Objects.equals(h, hoverHex) || obj != hoverObj) { hoverHex = h; hoverObj = obj; Magnifier.hide(); hoverTimer.setInitialDelay(ViewOptions.hoverDelay()); hoverTimer.restart(); repaint(); }
    }
    /** The hover card for the hex under the pointer, as on the battlefield (unit, Leader, terrain, objective). */
    void showCard() {
      // the chooser always shows the full details (Mark, 4 Nov 2026), whichever hover setting is chosen for the battlefield
      if (hoverHex == null || probe == null || lastMouse == null || !isShowing() || !(ViewOptions.on(ViewOptions.Opt.TOOLTIPS) || ViewOptions.on(ViewOptions.Opt.HOVER_MINIMAL))) return;
      JComponent card;
      boolean was = ViewOptions.on(ViewOptions.Opt.FIGURES); ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, probeFigures);
      try { card = probe.hoverCard(hoverHex, hoverObj); } finally { ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, was); }
      if (card == null) return;
      Point sp = new Point(lastMouse); SwingUtilities.convertPointToScreen(sp, this);
      Point bp = new Point(zoomButton(true).x - 6, 0); SwingUtilities.convertPointToScreen(bp, this);   // clear of the map's buttons
      Magnifier.show(this, "preview" + hoverHex + hoverObj, card, new Point(sp.x + 22, sp.y + 22), bp.x);
    }
    @Override public String getToolTipText(java.awt.event.MouseEvent e) {
      return hoverHex == null ? I18n.t("ui.browser.previewTip") : null;
    }
    /** The mouse handling (wheel zoom, drag to pan, the +/−/fit buttons, hover and click cards, double-click blocks/figures):
     *  lost from 0.1.193 to 0.1.236 when this constructor was dropped; ScenarioPreviewMouseCheck guards it. */
    FitImage() {
      setToolTipText(Tip.wrap(I18n.t("ui.browser.previewTip")));
      hoverTimer.setRepeats(false);
      addMouseWheelListener(e -> {
        if (im == null) return;
        double[] m = toMap(e.getX(), e.getY());
        double nz = Math.max(1, Math.min(6, zoom * Math.pow(1.15, -e.getPreciseWheelRotation())));
        // keep the map point under the pointer where it is
        double s1 = scale() * nz / zoom;
        cx = m[0] - (e.getX() - viewW() / 2.0) / (s1 * im.getWidth());
        cy = m[1] - (e.getY() - getHeight() / 2.0) / (s1 * im.getHeight());
        zoom = nz; clamp(); repaint();
      });
      java.awt.event.MouseAdapter ma = new java.awt.event.MouseAdapter() {
        @Override public void mousePressed(java.awt.event.MouseEvent e) { drag = e.getPoint(); hoverTimer.stop(); Magnifier.hide(); }
        @Override public void mouseMoved(java.awt.event.MouseEvent e) { lastMouse = e.getPoint(); probeAt(e.getPoint()); }
        @Override public void mouseExited(java.awt.event.MouseEvent e) { if (Magnifier.dodge()) return; hoverHex = null; hoverTimer.stop(); Magnifier.hide(); }
        @Override public void mouseDragged(java.awt.event.MouseEvent e) {
          if (im == null || drag == null) return;
          double s = scale();
          cx -= (e.getX() - drag.x) / (s * im.getWidth()); cy -= (e.getY() - drag.y) / (s * im.getHeight());
          drag = e.getPoint(); clamp(); repaint();
        }
        @Override public void mouseClicked(java.awt.event.MouseEvent e) {
          if (fitButton().contains(e.getPoint())) { fit(); return; }
          if (e.getClickCount() == 2 && onToggle != null && !sheet && !zoomButton(true).contains(e.getPoint()) && !zoomButton(false).contains(e.getPoint())) { onToggle.run(); return; }   // blocks <-> figures
          if (zoomButton(true).contains(e.getPoint())) step(1.4);
          else if (zoomButton(false).contains(e.getPoint())) step(1 / 1.4);
          else if (e.getClickCount() == 1) { lastMouse = e.getPoint(); hoverHex = null; probeAt(e.getPoint()); hoverTimer.stop(); showCard(); }   // a click shows it at once
        }
      };
      addMouseListener(ma); addMouseMotionListener(ma);
    }
    void setImage(BufferedImage i) { im = i; Magnifier.hide(); hoverHex = null; fit(); if (mirror != null) mirror.follow(this, true); }
    void replaceImage(BufferedImage i) { im = i; repaint(); if (mirror != null) mirror.follow(this, false); }
    /** The same map in the battlefield's own window (Mark, 6 Dec 2026: "When a map is detached still allow all the
     *  relevant buttons"): every change of view, side, pieces or tilt made here or there is shown in both. */
    FitImage mirror;
    /** Told when this preview follows another (the detached window's buttons repaint). */
    Runnable onFollow;
    /** This preview shows what p shows: its picture, its hover cards' battlefield and its kind; fitted for a new scenario,
     *  else kept at the zoom and place the player left it. */
    void follow(FitImage p, boolean fresh) {
      boolean size = im == null || p.im == null || im.getWidth() != p.im.getWidth() || im.getHeight() != p.im.getHeight();
      im = p.im; probe = p.probe; probeFigures = p.probeFigures; sheet = p.sheet;
      if (fresh || size) { Magnifier.hide(); hoverHex = null; fit(); } else repaint();
      if (onFollow != null) onFollow.run();
    }
    void fit() { zoom = 1; cx = 0.5; cy = 0.5; repaint(); }
    void step(double f) { zoom = Math.max(1, Math.min(6, zoom * f)); clamp(); repaint(); }
    /** Pixels per image pixel at the current zoom. */
    double scale() { return Math.min((viewW() - 2.0) / im.getWidth(), (getHeight() - 2.0) / im.getHeight()) * zoom; }
    double[] toMap(int x, int y) { double s = scale(); return new double[] { cx + (x - viewW() / 2.0) / (s * im.getWidth()), cy + (y - getHeight() / 2.0) / (s * im.getHeight()) }; }
    /** Keep the map on screen: centred while it fits, never scrolled past its edges once larger than the pane. */
    void clamp() {
      if (im == null) return;
      double s = scale(), hw = viewW() / 2.0 / (s * im.getWidth()), hh = getHeight() / 2.0 / (s * im.getHeight());
      cx = hw >= 0.5 ? 0.5 : Math.max(hw, Math.min(1 - hw, cx));
      cy = hh >= 0.5 ? 0.5 : Math.max(hh, Math.min(1 - hh, cy));
    }
    Rectangle zoomButton(boolean in) { return new Rectangle(getWidth() - 34, in ? 6 : 36, 28, 26); }
    Rectangle fitButton() { return new Rectangle(getWidth() - 34, 66, 28, 26); }
    @Override public Dimension getMinimumSize() { return new Dimension(200, 120); }
    @Override public Dimension getPreferredSize() { return new Dimension(640, 440); }
    @Override protected void paintComponent(Graphics g0) {
      if (im == null) return;
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      clamp();
      double s = scale();
      int w = (int) (im.getWidth() * s), h = (int) (im.getHeight() * s);
      int x = (int) Math.round(viewW() / 2.0 - cx * w), y = (int) Math.round(getHeight() / 2.0 - cy * h);
      g.setClip(0, 0, viewW() < getWidth() ? viewW() : getWidth(), getHeight());
      g.drawImage(im, x, y, w, h, null);
      if (probe != null && hoverHex != null && probe.g() != null && (hoverObj || sheet && SetupSheet.objective(probe.g(), hoverHex))) {   // the sheet: any of its hexes   // an objective marker pointed at: its whole group lit
        java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform(); t.translate(x, y); t.scale(s, s);
        g.setStroke(new BasicStroke(3f));
        for (Board.Hex hx : probe.objectiveGroup(probe.g(), hoverHex)) {
          Shape o = t.createTransformedShape(probe.hexOutline(hx));
          g.setColor(new Color(255, 215, 60, 95)); g.fill(o); g.setColor(new Color(255, 200, 30)); g.draw(o);
        }
      }
      if (probe != null && !section.isEmpty()) {   // the chosen seat's section
        java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform(); t.translate(x, y); t.scale(s, s);
        g.setColor(new Color(40, 110, 220, 95));
        for (Board.Hex hx : section) g.fill(t.createTransformedShape(probe.hexOutline(hx)));
      }
      boolean flash = false;
      if (probe != null && probe.g() != null && !lit.isEmpty() && Tour.twoPhase(litSpec) && phases != null) {   // a two-phase step: as in the game
        int ph = phases.phase();
        Graphics2D g1 = (Graphics2D) g.create(); g1.translate(x, y); g1.scale(s, s); Graphics2D g2 = probe.boardGraphics(g1); g1.dispose();   // on the board's plane, tilted or not
        probe.paintTourWater(g2, Tour.hexes(probe.g(), litSpec, ph), litSpec, ph, phases.pulse()); g2.dispose();
      } else if (probe != null && probe.g() != null && !lit.isEmpty() && BoardCanvas.outlinedStep(litSpec)) {   // units, Leaders or terrain: outlined, as on the battlefield
        int kind = sheet ? 0 : litKind;   // the setup sheet has its own counters: their hexes
        if (kind != 0) probe.layoutPieces(probeFigures);
        Graphics2D g1 = (Graphics2D) g.create(); g1.translate(x, y); g1.scale(s, s);
        boolean alone = probe.outlineTourOn(g1, lit, litSpec, kind, BoardCanvas.tourPulse(null)); g1.dispose();   // a piece's outline stands round it when tilted
        flash = alone && ViewOptions.on(ViewOptions.Opt.ANIMATION) && isShowing();
      } else if (probe != null && !lit.isEmpty()) {   // objectives: their hexes lit in medium blue, as on the battlefield
        java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform(); t.translate(x, y); t.scale(s, s);
        g.setStroke(new BasicStroke(3f));
        for (Board.Hex hx : lit) {
          Shape o = t.createTransformedShape(probe.hexOutline(hx));
          Color k = probe.g() == null ? null : GamePanel.tourColor(probe.g(), litSpec, hx);   // watercourses by kind; the rest medium blue (core TourHighlight)
          g.setColor(k == null ? ccue.ui.TourHighlight.fill(80) : new Color(k.getRed(), k.getGreen(), k.getBlue(), 110)); g.fill(o);
          g.setColor(k == null ? ccue.ui.TourHighlight.BLUE : k); g.draw(o);
        }
      }
      if (flash) litFlash.start(); else litFlash.stop();
      g.setColor(new Color(0x8c7a52)); g.drawRect(x, y, w - 1, h - 1);
      g.setClip(0, 0, getWidth(), getHeight());
      Rectangle cb = cardOnTop ? null : cardBounds();
      if (cb != null) { g.drawImage(card, cb.x, cb.y, cb.width, cb.height, null); g.setColor(new Color(0x8c7a52)); g.drawRect(cb.x - 1, cb.y - 1, cb.width + 1, cb.height + 1); }
      String[] t = { "+", "\u2212", "\u2922" }; Rectangle[] r = { zoomButton(true), zoomButton(false), fitButton() };
      g.setFont(new Font("SansSerif", Font.BOLD, 15));
      for (int k = 0; k < 3; k++) {
        g.setColor(new Color(255, 255, 255, 215)); g.fillRoundRect(r[k].x, r[k].y, r[k].width, r[k].height, 7, 7);
        g.setColor(new Color(0x8c7a52)); g.drawRoundRect(r[k].x, r[k].y, r[k].width, r[k].height, 7, 7);
        g.setColor(new Color(0x2b2b2b)); FontMetrics fm = g.getFontMetrics();
        g.drawString(t[k], r[k].x + (r[k].width - fm.stringWidth(t[k])) / 2, r[k].y + 19);
      }
      g.dispose();
    }
  }

  final ButtonGroup sideGroup = new ButtonGroup();
  final Map<String, JRadioButton> sideButtons = new LinkedHashMap<>();
  final JButton start = new Flat(I18n.t(startKey()), INK, CREAM);
  /** Connected and in the server's Main Room (#355, Mark 14 Nov 2026): a game started there is sent to no one, so Start
   *  Game is greyed for every kind of game until a room is created or joined, or the server left. Set by the module. */
  public static java.util.function.BooleanSupplier inMainRoom = () -> false;
  /** The footer's Join a game… and Open a file… (#352 revised: nothing is lost with the start-up page off). */
  public static Runnable onJoin, onOpen, onDisconnect;
  /**
   * Turn-based games waiting for this player (Mark, 7 Dec 2026: closing a game comes back here, not to the Start
   * Screen, so the browser shows "Your move" too): the button's words and tip, or null to hide it; what it does.
   */
  private static volatile String waitingLabel, waitingTip; private static volatile Runnable onWaiting;
  private static java.lang.ref.WeakReference<JButton> waitingButton = new java.lang.ref.WeakReference<>(null);
  public static void setWaiting(String label, String tip, Runnable action) {
    waitingLabel = label; waitingTip = tip; onWaiting = action;
    JButton b = waitingButton.get(); if (b != null) showWaiting(b);
  }
  private static void showWaiting(JButton b) {
    String l = waitingLabel; b.setText(l == null ? "" : l); b.setToolTipText(waitingTip); b.setVisible(l != null);
    if (b.getParent() != null) { b.getParent().revalidate(); b.getParent().repaint(); }
  }
  /** New scenario (Mark, 20 Nov 2026; Full module only, else null): opens the editor on a scenario's text (null: blank). */
  public static java.util.function.Consumer<String> onNewScenario;
  /** In the server's Main Room with Where not Online: said where it can be seen, with the way out (Mark, 14 Nov 2026:
   *  "unable to do anything"), not only in Start Game's hover. */
  final JPanel lobbyNote = new JPanel(new BorderLayout(6, 0));
  /** Above Start, for a 12 days battle before its day: when it opens. */
  final JLabel dayNote = new JLabel();
  /** The Fair Play note under Start Game (privacy notice, cc-ue-core docs/privacy.md, #488): shown for a game against a
   *  person until one Fair Play game has been started on this computer. Set by the module. */
  public static java.util.function.BooleanSupplier fairPlayNote = () -> false;
  final JPanel fairNote = new JPanel(new BorderLayout());
  void fairNoteView() {
    boolean on = fairPlayNote.getAsBoolean() && sideChosen() && !(opponentAllowed() && opponent.getSelectedIndex() > 0);
    if (fairNote.isVisible() != on) { fairNote.setVisible(on); revalidate(); repaint(); }
  }
  /** Start Game: a scenario picked, and not in the Main Room (greyed with the reason). */
  void updateStart() {
    startLabel();
    boolean lobby = inMainRoom.getAsBoolean() && !whereOnline.isSelected();   // Where: Online makes the game's room itself
    boolean early = selected != null && notYet(selected.code);   // a 12 days battle before its day: look, don't start
    start.setEnabled(selected != null && !lobby && !early);
    String earlyText = early ? lockedText(DAYS.get(selected.code)) : null;
    start.setToolTipText(early ? Tip.wrap(earlyText) : lobby ? Tip.wrap(I18n.t("ui.browser.mainRoom")) : null);
    dayNote.setText(early ? "<html>\uD83D\uDD12 " + esc(earlyText) + "</html>" : "");
    if (lobbyNote.isVisible() != lobby || dayNote.isVisible() != early) { lobbyNote.setVisible(lobby); dayNote.setVisible(early); revalidate(); repaint(); }
    fairNoteView();
  }
  /** Mark, 4 Nov 2026: one tick for the Generals, Marshals & Tacticians rules, with Grand Battery and Garrison under it
   *  (ticked to begin with; greyed out while it is off). With the GMT deck all three are on and fixed. */
  final JCheckBox gmtRules = new JCheckBox(I18n.t("ui.browser.gmtRules"), false);
  final JCheckBox grandBattery = new JCheckBox(I18n.t("ui.browser.gbShort"), true);
  final JCheckBox garrison = new JCheckBox(I18n.t("ui.browser.garrisonShort"), true);
  /** The original Garrison rule (Mark, 23 Nov 2026): a Garrison blocks friendly retreats too; off by default. */
  final JCheckBox garOriginal = new JCheckBox(I18n.t("ui.browser.garOriginal"), false);
  /** Competitive game (Mark, 4 Nov 2026): locked settings, secure dice only, catch-up only by agreement; Touch move under it. */
  final JCheckBox competitive = new JCheckBox(I18n.t("ui.browser.competitive"), false);
  /** Secure dice from the UE dice service (email and offline play; needs internet). */
  /** Touch move (Mark, 3 Nov 2026): no undo at all, Command card play included. */
  final JCheckBox touchMove = new JCheckBox(I18n.t("ui.browser.touchMove"), false);
  /** Confirmed rolls (docs/confirmed-rolls.md): on by default for a game online against a person, until the player sets it. */
  final JCheckBox confirmRolls = new JCheckBox(I18n.t("ui.browser.confirmRolls"), false);
  /** Hidden hands (Mark, 22 Nov 2026; cc-ue-core docs/fair-play.md rule 13): the Fair Play service deals the Command cards,
   *  so neither computer holds the other's hand. On by default; untick for a casual game. Never against the computer. */
  /** Hidden hands offered for new games (Mark, 31 Dec 2026: "implement it please"): not in the 12 Days build, which is on
   *  hold with the rules it shipped with. A game begun with them plays them everywhere. */
  public static boolean hiddenHandsOffered() { return !Game.alphaRules; }
  /** The main button's words: "Start the battle", as in the other UE games (overnight review, 1 Jan 2027); the 12 Days
   *  build keeps "Start Game". */
  static String startKey() { return Game.alphaRules ? "ui.browser.start" : "ui.browser.startBattle"; }
  final JCheckBox hiddenHands = new JCheckBox(I18n.t("ui.browser.hiddenHands"), hiddenHandsOffered());
  boolean confirmRollsSet;
  /** Start the game in Manual (#282 stage 3): the engine still sets up the scenario; this player's sides then play in
   *  Manual. Not with a competitive game (a tournament never has Manual as a base setting). */
  final JCheckBox manualStart = new JCheckBox(I18n.t("ui.browser.manualStart"), false);
  public boolean manualStart() { return manualStart.isSelected() && manualStart.isEnabled(); }
  /** EPIC optional rule: a March Move may order a unit out of square (off by default). */
  final JCheckBox marchSquare = new JCheckBox(I18n.t("ui.browser.marchSquare"), false);
  /** The selected scenario's own optional rules (scenoption:), one tick box each. */
  final List<JCheckBox> scenBoxes = new ArrayList<>();
  JPanel scenRow, scenSubs;
  /** Team games: the optional historical command (Commander's Guide; the C&C: Ancients rule, Mark 4 Nov 2026). */
  final JCheckBox historical = new JCheckBox(I18n.t("ui.browser.historical"), false);
  /** EPIC and Grand Battles: the edition (Mark, 4 Nov 2026): 2nd (the 2025 rule book) or 1st (EPIC Napoleonics / La
   *  Grande Battles), with the 1st edition's set-up options under it. */
  final JComboBox<String> edition = new JComboBox<>(new String[] { I18n.t("ui.browser.ed2"), I18n.t("ui.browser.ed1") });
  final JLabel editionLabel = new JLabel(I18n.t("ui.browser.edition"));
  final JCheckBox ed1Dice = new JCheckBox(I18n.t("ui.browser.ed1Dice"), false), ed1Tactic = new JCheckBox(I18n.t("ui.browser.ed1Tactic"), true);
  boolean ed1() { return edition.getSelectedIndex() == 1; }
  JPanel gbRow, gbSubs;
  boolean grandSelected;
  /** Grand Battles with 2 or 4 players: McGilchrist's two boards of three sections, or GG's three wide sections. */
  final JComboBox<String> gbFormat = new JComboBox<>(new String[] { I18n.t("ui.browser.gbFmtMcg"), I18n.t("ui.browser.gbFmtGg") });
  final JLabel gbFormatLabel = new JLabel(I18n.t("ui.browser.gbFmt"));
  final JCheckBox lateWar = new JCheckBox(I18n.t("ui.browser.lateWar")), suvorov = new JCheckBox(I18n.t("ui.browser.suvorov"));
  /** Community options any scenario may use where they apply (The Grumblers: French Old Guard). */
  final List<JCheckBox> communityBoxes = new ArrayList<>();
  /** The Community rules, behind one button (so the Rules box keeps its width on a 13" screen): the generic options that
   *  apply and the scenario's own Community options, each ticked in the list it opens. */
  final JButton communityButton = new Flat("");
  final JPopupMenu communityPopup = new JPopupMenu();
  final JPanel communityList = new JPanel();
  void communityLabel() {
    int on = 0, n = communityBoxes.size(); for (JCheckBox b : communityBoxes) if (b.isSelected()) on++;
    for (JCheckBox v : new JCheckBox[] { lateWar, suvorov }) if (v.getParent() == communityList && v.isVisible()) { n++; if (v.isSelected()) on++; }
    communityButton.setText(I18n.t("ui.browser.communityRules", on, n));
  }
  /** The Command deck: base (blue), or the Generals, Marshals & Tacticians green deck (90 or 75) with the Tactician deck. */
  /** The deck and card faces the chooser starts with (Preferences › Game Defaults): indexes into the two lists. */
  public static int defaultDeck, defaultFaces = 1;   // Classic (Mark, 21 Dec 2026)
  /** Whether the player may use the GMT (green) Command deck: false once they have said they don't own Expansion #5
   *  (GMT asks that a player owns the boxes a game uses; Mark, 24 Dec 2026), and then the deck starts as the base deck.
   *  Set by the module from the boxes answer. */
  public static java.util.function.BooleanSupplier gmtDeckOwned = () -> true;
  static int startDeck() { return gmtDeckOwned.getAsBoolean() ? Math.max(0, Math.min(2, defaultDeck)) : 0; }
  /** What a new game starts with (Preferences › Game set-up, Mark 5 Nov 2026); the chooser may change any of it for
   *  that game, and nothing chosen here goes back to the preferences. */
  public static boolean defaultGmtRules, defaultCompetitive, defaultTouchMove, defaultHistorical, defaultCommunity = true;
  /** The edition each format starts with (Mark, 5 Nov 2026: EPIC and Grand Battles apart, both 2nd by default), and
   *  whether a 2nd-edition game starts with the 1st edition's squares (a March Move may order a unit out of square). */
  public static int defaultEditionEpic, defaultEditionGrand;
  public static boolean defaultSquaresEpic, defaultSquaresGrand;
  /** The format whose edition defaults the chooser last applied (0 none, 1 EPIC, 2 Grand Battles). */
  int editionFor;
  final JComboBox<String> deckChoice = new JComboBox<>(new String[] { I18n.t("ui.browser.deck.base"), I18n.t("ui.browser.deck.gmt90"), I18n.t("ui.browser.deck.gmt75") });
  /** Card faces of the redrawn alternative cards: Updated Design (default) or Classic, and a per-card swap. */
  final JComboBox<String> faceChoice = new JComboBox<>(new String[] { I18n.t("ui.browser.faces.updated"), I18n.t("ui.browser.faces.classic"), I18n.t("ui.browser.faces.custom") });
  /** The face choice before the last change: Custom starts from it (Mark, 10 Nov 2026). */
  int lastFace = -1;
  /** Beside the faces choice: what the chosen face means (Classic: as published, wording clarified; Updated Design:
   *  the meaning the designer suggests). */
  final JLabel faceInfo = TextFit.wrapLabel("");   // wraps to its place (core "Wrap, never truncate")
  static final String[] SWAPPABLE = { "SHORT_SUPPLY", "TACTICIAN_SHORT_SUPPLY", "CALL_FORWARD_RESERVES" };
  final JCheckBox[] swaps = { new JCheckBox(I18n.t("ui.browser.swap.SHORT_SUPPLY")), new JCheckBox(I18n.t("ui.browser.swap.TACTICIAN_SHORT_SUPPLY")), new JCheckBox(I18n.t("ui.browser.swap.CALL_FORWARD_RESERVES")) };
  boolean gmtChosen() { return deckChoice.getSelectedIndex() > 0; }
  /** The GMT deck chosen (the training path: its lessons first). */
  public boolean gmtDeckChosen() { return gmtChosen(); }
  /** Whether any card shows the designer's updated face in the game set up (Updated Design, or Custom with a card ticked). */
  public boolean updatedFacesChosen() {
    if (shownSwaps().isEmpty()) return false;   // no changed card in this deck (the base deck's Short Supply is withdrawn)
    int f = faceChoice.getSelectedIndex(); if (f == 0) return true; if (f != 2) return false;
    for (int i = 0; i < swaps.length; i++) if (swapTiles[i] != null && swapTiles[i].isVisible() && swaps[i].isSelected()) return true;
    return false;
  }
  final JLabel[] swapThumbs = new JLabel[3], swapNames = new JLabel[3]; final JPanel[] swapTiles = new JPanel[3];
  /** The Updated cards heading row, and the line below it that takes the cards when there are two or more. */
  JPanel swapRow, swapLine; JLabel swapHead;
  /** The Card faces list's row and the line explaining it: hidden when the deck has no changed card. */
  JPanel facesRow, facesInfoRow;
  /** The face card i will have in play: updated when ticked (in Updated Design), classic otherwise. */
  BufferedImage swapFace(int i, boolean updated) {
    switch (SWAPPABLE[i]) {
      case "SHORT_SUPPLY": return updated ? Art.get("card_SHORT_SUPPLY_updated.jpg") : CardFaces.scan("card_SHORT_SUPPLY");
      case "TACTICIAN_SHORT_SUPPLY": return CardFaces.tactician("SHORT_SUPPLY", !updated);
      default: return CardFaces.tactician("CALL_FORWARD_RESERVES", !updated);
    }
  }
  boolean swapUpdated(int i) { int f = faceChoice.getSelectedIndex(); return f == 0 || f == 2 && swaps[i].isSelected(); }
  /** Hovering a card shows the modified card, its changes marked as with a highlighter (Mark, 3 Nov 2026). */
  void zoomCard(JComponent at, int i) {
    BufferedImage im = marked(i); if (im == null) return;
    Point p = at.getLocationOnScreen();
    // beside the card, to its left (the Cards box is on the right of the screen), and never under the pointer: a zoom
    // that covered the thumbnail closed and reopened without end (Mark, 8 Nov 2026: it flickered and could not be read)
    JComponent z = Magnifier.card(im, 300); Dimension d = z.getPreferredSize();
    Magnifier.show(at, "face" + i, z, new Point(Math.max(4, p.x - d.width - 16), p.y + at.getHeight() / 2 - d.height / 2));
  }
  /**
   * The words whose meaning the designer changed, on the modified card's English scan (375 x 525): {x0, y0, x1, y1} in
   * pixels, one box per line of a phrase (Mark, 4 Nov 2026: mark the change of meaning, not every reworded line, so it
   * stands out). Other languages mark the phrase cardmark.<card> on the face drawn in that language
   * (CardFaces.markedTactician). The two Short Supply rows are withdrawn with their faces (Game.WITHDRAWN_FACES); the
   * Command card's boxes fit its older 375 x 525 face, not the 2026 print face (750 x 1050) that replaced it on 18 Dec
   * 2026, so they must be measured again on that face if it comes back.
   */
  static final int[][][] CHANGED = {
    // Short Supply (Command), withdrawn
    { {217, 203, 276, 222}, {43, 319, 113, 333}, {31, 387, 341, 406}, {49, 410, 157, 428} },
    // Short Supply (Tactician), withdrawn
    { {197, 218, 258, 236}, {58, 242, 134, 256}, {141, 314, 218, 328}, {131, 338, 320, 356}, {39, 360, 298, 382} },
    // Call Forward Reserves: "a hex adjacent to a friendly Leader", with no terrain condition
    { {244, 257, 289, 273}, {98, 282, 278, 302}, {48, 306, 110, 324} } };
  BufferedImage marked(int i) {
    // the face chosen: Classic shows the published card, unmarked, so switching the list compares the two (issue #153,
    // 22 Dec 2026: "Both Short Supply card faces look identical to me when I hover over them": it was always the updated one)
    if (!swapUpdated(i)) return swapFace(i, false);
    // another language: the face is drawn with the language's wording, so the marks are found on its own words (Mark,
    // 23 Dec 2026: "the differences highlighting doesn't fully align to the actual new words"); English: the scan's boxes
    if (i > 0 && !I18n.language().equals("en")) {
      BufferedImage m = CardFaces.markedTactician(SWAPPABLE[i].replace("TACTICIAN_", ""));
      if (m != null) return m;
    }
    BufferedImage src = swapFace(i, true); if (src == null) return null;
    if (!I18n.language().equals("en")) return src;   // no boxes for a drawn face: unmarked rather than marked in the wrong place
    BufferedImage im = new BufferedImage(375, 525, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.drawImage(src, 0, 0, 375, 525, null);
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f)); g.setColor(new Color(255, 215, 0));
    for (int[] r : CHANGED[i]) g.fillRoundRect(r[0] - 3, r[1] - 2, r[2] - r[0] + 6, r[3] - r[1] + 4, 8, 8);
    g.dispose();
    return im;
  }
  /** Miniatures: full colour for the updated card, grey for the classic one. */
  void refreshThumbs() {
    for (int i = 0; i < swaps.length; i++) {
      if (swapThumbs[i] == null) continue;
      BufferedImage im = swapFace(i, true); if (im == null) { swapThumbs[i].setIcon(null); continue; }
      int h = 30, w = Math.max(1, im.getWidth() * h / im.getHeight());
      BufferedImage t = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = t.createGraphics(); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.drawImage(im, 0, 0, w, h, null); g.dispose();
      if (!swapUpdated(i)) {   // grey and faded
        BufferedImage gr = new java.awt.image.ColorConvertOp(java.awt.color.ColorSpace.getInstance(java.awt.color.ColorSpace.CS_GRAY), null).filter(t, null);
        BufferedImage f = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB); Graphics2D g2 = f.createGraphics();
        g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.55f)); g2.drawImage(gr, 0, 0, null); g2.dispose(); t = f;
      }
      swapThumbs[i].setIcon(new ImageIcon(t));
      if (swapNames[i] != null) swapNames[i].setForeground(swapUpdated(i) ? new Color(0x2a1d0a) : new Color(0x9a9080));
    }
  }
  /** The confirmation for a battle started with Community rules: 0 start with them, 1 start without any, -1 Cancel. The
   *  rules are named, each with its rule on hover; Start is the default button, Escape cancels. */
  int confirmVariants(String battle, List<String> vs) {
    if (GraphicsEnvironment.isHeadless()) return 0;
    // each rule named, with what it does under it (its hover text), so the player sees what they are starting with
    StringBuilder h = new StringBuilder("<html><div style='width:460px'>").append(BattleNotes.esc(I18n.t("ui.crules.confirmText", battle))).append("<ul style='margin-left:16px'>");
    for (String k : vs) {
      String r = CommunityRules.rule(k);
      h.append("<li style='margin-top:4px'><b>").append(BattleNotes.esc(CommunityRules.name(k))).append("</b>");
      if (!r.isEmpty()) h.append("<br><span style='color:#5a4a2a'>").append(BattleNotes.esc(r)).append("</span>");
      h.append("</li>");
    }
    h.append("</ul></div></html>");
    JLabel text = new JLabel(h.toString());
    JCheckBox none = new JCheckBox(I18n.t("ui.crules.confirmNone"), false); none.setOpaque(false); none.setName("ui.crules.confirmNone");
    Window owner = SwingUtilities.getWindowAncestor(this);
    JDialog d = new JDialog(owner, I18n.t("ui.crules.confirmTitle"), Dialog.ModalityType.APPLICATION_MODAL);
    int[] r = { -1 };
    JButton go = new Flat(I18n.t(startKey()), INK, CREAM), cancel = new Flat(I18n.t("ui.browser.tours.cancel"));
    go.setName("ui.crules.confirmStart"); cancel.setName("ui.crules.confirmCancel");
    go.addActionListener(e -> { r[0] = none.isSelected() ? 1 : 0; d.dispose(); });
    cancel.addActionListener(e -> d.dispose());
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); buttons.setOpaque(false); buttons.add(cancel); buttons.add(go);
    JPanel body = new JPanel(new BorderLayout(0, 10)); body.setBackground(CREAM); body.setBorder(new EmptyBorder(14, 16, 12, 16));
    // many rules (Borodino's notes): the list scrolls, so the buttons stay on a 13" screen
    JScrollPane sp = new JScrollPane(text, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    sp.setBorder(null); sp.setOpaque(false); sp.getViewport().setOpaque(false); sp.getVerticalScrollBar().setUnitIncrement(16);
    Dimension tp = text.getPreferredSize(); if (tp.height > 480) sp.setPreferredSize(new Dimension(tp.width + 18, 480));
    body.add(sp, BorderLayout.NORTH); body.add(none, BorderLayout.CENTER); body.add(buttons, BorderLayout.SOUTH);
    d.setContentPane(body);
    d.getRootPane().setDefaultButton(go);
    d.getRootPane().registerKeyboardAction(e -> d.dispose(), KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
    d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    d.pack(); d.setResizable(false); d.setLocationRelativeTo(owner != null ? owner : this);
    confirmDialog = d;
    d.setVisible(true);
    confirmDialog = null;
    return r[0];
  }
  /** The confirmation on show (for the harness), or null. */
  JDialog confirmDialog;
  /** Every Community rule unticked (the start's "without any Community rules"). */
  void clearVariants() {
    for (JCheckBox b : communityBoxes) b.setSelected(false);
    lateWar.setSelected(false); suvorov.setSelected(false);
    for (JCheckBox b : scenBoxes) if (CommunityRules.isVariant(b.getActionCommand()) && b.isSelected()) b.doClick();   // a sub-option follows its parent
    for (JCheckBox b : scenBoxes) if (CommunityRules.isVariant(b.getActionCommand())) b.setSelected(false);
    variantsChanged(); communityLabel();
  }
  /** Optional rules ticked when Start was pressed. */
  public Set<String> chosenOptions() {
    Set<String> o = new TreeSet<>();
    if (gmtRules.isSelected() && grandBattery.isSelected()) o.add("GRAND_BATTERY");
    if (gmtRules.isSelected() && garrison.isSelected()) o.add("GARRISON");
    if (gmtRules.isSelected() && garrison.isSelected() && garOriginal.isSelected()) o.add(Game.GAR_ORIGINAL);
    if (competitive.isSelected()) o.add("COMPETITIVE");
    if (grandSelected && playersChoice.getSelectedIndex() >= 2) {   // Grand Battles: the three Corps Commander seats; with six players the CIC also plays one of them
      o.add("PLAYERS:8");
      if (playersChoice.getSelectedIndex() == 2) o.add("GBCIC:" + new String[] { "L", "C", "R" }[cicSection.getSelectedIndex()]);
    } else if (grandSelected) {   // 2 or 4 players: McGilchrist's two boards, or GG's three wide sections (EPIC rules)
      if (playersChoice.getSelectedIndex() == 1) o.add("PLAYERS:4");
      o.add("GBP:" + (gbFormat.getSelectedIndex() == 1 ? "GG" : "MCG"));
    } else {
      if (epicSelected && playersChoice.getSelectedIndex() > 0) o.add("PLAYERS:" + (2 + 2 * playersChoice.getSelectedIndex()));
      if (epicSelected && playersChoice.getSelectedIndex() == 2) o.add("CICSEC:" + new String[] { "LEFT", "CENTER", "RIGHT" }[cicSection.getSelectedIndex()]);
    }
    if (competitive.isSelected() && touchMove.isSelected()) o.add("TOUCH_MOVE");
    if (confirmRolls.isSelected()) o.add("CONFIRM_ROLLS");
    if (!hiddenHands.isSelected()) o.add("NO_HIDDEN_HANDS");
    if (confirmRolls.isSelected() && defaultConfirmLight && GamePanel.v4Keys()) o.add("CONFIRM_LIGHT");   // the v4 profile: the defender asked only with a choice (audit fix 5)
    if (soloAllowed() && soloMode.getSelectedIndex() == 1 && po3Allowed()) o.add("SOLO:PO3");   // Power of Three
    if (soloAllowed() && soloMode.getSelectedIndex() == 2) o.add("SOLO:CDG");   // GMT's CDG Solo System
    if (opponentAllowed() && sideChosen() && opponent.getSelectedIndex() > 0) o.add("AI:BERNABOT");   // one computer opponent, Bernabot (Mark, 11 Dec 2026)
    if (epicSelected && marchSquare.isSelected()) o.add("MARCH_SQUARE");
    if (historical.isVisible() && historical.isSelected()) o.add("HISTORICAL_COMMAND");
    if (gbRow != null && gbRow.isVisible() && ed1()) { o.add("GB1"); if (ed1Dice.isSelected()) o.add("ED1_DICE"); }
    if (lateWar.isSelected() && lateWar.isEnabled()) o.add("LATE_WAR");
    if (suvorov.isSelected() && suvorov.isEnabled()) o.add("SUVOROV");
    for (JCheckBox b : communityBoxes) if (b.isSelected() && b.isEnabled()) o.add(b.getActionCommand());
    for (JCheckBox b : scenBoxes) if (b.isSelected()) o.add(b.getActionCommand());   // the scenario's own optional rules
    if (deckChoice.getSelectedIndex() == 1) o.add("DECK:GMT90");
    if (deckChoice.getSelectedIndex() == 2) o.add("DECK:GMT75");
    if (faceChoice.getSelectedIndex() == 1) o.add("CLASSIC_CARDS");
    // Updated Design: a card left unticked keeps its classic face (Classic: every card classic, nothing to swap)
    if (faceChoice.getSelectedIndex() == 2) for (int i = 0; i < swaps.length; i++) if (swapTiles[i] != null && swapTiles[i].isVisible() && !swaps[i].isSelected()) o.add("SWAP_FACE:" + SWAPPABLE[i]);
    Schedule.Slot sl = tournItem == null ? null : tournBar.slot();
    if (sl != null) o.add(tournItem.t.gameOption(sl, chosenScheduleSide(selected)));   // a tournament game: which tournament, round, game and players
    return o;
  }
  Scenario selected;
  /** Rendered previews, the last few kept (they are large, for zooming). */
  final Map<String, BufferedImage> previews = new LinkedHashMap<String, BufferedImage>(8, 0.75f, true) {
    @Override protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> e) { return size() > 4; }
  };
  /** The opening position on show (for the tour, the hover cards and the battle notes) and its layout. */
  Game previewGame;
  /** The battlefield tour in the chooser: the step on show, or -1. */
  int tourStep = -1;
  /** The tour's text; a two-phase step follows the game's script ({@link TourPhases}, Mark, 10 Nov 2026). */
  final TourPhases.RevealLabel tourText = new TourPhases.RevealLabel();
  final TourPhases tourPhases = new TourPhases(() -> { tourText.repaint(); if (ScenarioBrowser.this.preview != null) ScenarioBrowser.this.preview.repaint(); }, () -> ViewOptions.on(ViewOptions.Opt.ANIMATION), Clock::now);
  { tourText.phases = tourPhases; }
  String tourP2div = "";
  final JButton tourBack = new Flat(I18n.t("ui.panel.tourBack")), tourNext = new Flat(I18n.t("ui.panel.tourNext")), tourClose = new Flat(I18n.t("ui.browser.tours.cancel"));
  final JPanel tourBar = new JPanel(new BorderLayout(8, 0)), tourButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
  // the tours, each on its own button with no "Tour" in its name (Mark, 12 Nov 2026): the Tutorial, Objectives, Units,
  // Leaders and Terrain
  final JButton tourButton = new Flat(I18n.t("ui.browser.tours.objectives")), tutorialButton = new Flat(I18n.t("ui.tour.modeTutorial")), unitsTour = new Flat(I18n.t("ui.browser.tours.units")),
    leadersTour = new Flat(I18n.t("ui.browser.tours.leaders")), terrainTour = new Flat(I18n.t("ui.browser.tours.terrain")), notesButton = new Flat(I18n.t("ui.browser.notes"));

  /** onStart receives the chosen scenario text and side choice. */
  public ScenarioBrowser(List<String> scenarioTexts, String currentSide, Set<String> takenSides, String version, BiConsumer<String, String> onStart) {
    super(new BorderLayout(10, 10));
    latest = new java.lang.ref.WeakReference<>(this);
    for (String t : scenarioTexts) all.add(Scenario.parse(t));
    if (!DAYS.isEmpty()) {
      Set<String> have = new HashSet<>(); for (Scenario x : all) have.add(x.code);
      Map<String, String[]> cat = Scenario.catalogueAll();
      Map<String, AlphaDigest.Entry> dig = digests();
      for (Map.Entry<String, Integer> e : DAYS.entrySet()) {
        if (have.contains(e.getKey())) continue;
        String code = e.getKey(); String[] row = cat.get(code.matches("[A-Z]\\d{3}") ? code.substring(1) : code);
        String full = row == null || row.length < 2 ? code : row[1];
        String nm = full.replaceFirst("^\\S+\\s+", "").replaceFirst("\\s*\\([^()]*\\d{4}\\)\\s*$", "").trim();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\(([^()]*(\\d{4}))\\)\\s*$").matcher(full);
        String date = m.find() ? m.group(1) : ""; int year = date.isEmpty() ? 0 : Integer.parseInt(date.substring(date.length() - 4));
        boolean official = row != null && row.length > 9 && row[9].contains("GMT");
        if (code.startsWith("EPIC") && !nm.toLowerCase(Locale.ROOT).startsWith("epic")) nm = "Epic " + nm;
        AlphaDigest.Entry de = dig.get(code);
        if (de != null) { ARMIES.put(de.s, de.armies); RuleTypes.CACHE.put(de.s, Collections.unmodifiableSet(de.types)); }
        // the battle's own heading first (Mark, 20 Dec 2026: "even official scenarios should have battle names etc"): the
        // module's name and date (translated as for an open battle), its box; the catalogue only without a digest
        if (de != null) {
          official = de.s.official;
          String dn = name(de.s); if (dn != null && !dn.trim().isEmpty()) nm = dn.trim();
          if (code.startsWith("EPIC") && !nm.toLowerCase(Locale.ROOT).startsWith("epic")) nm = "Epic " + nm;
          String dd = date(de.s); if (dd != null && !dd.trim().isEmpty()) { date = dd.trim(); year = de.s.year() > 0 ? de.s.year() : year; }
        }
        locked.add(new Locked(code, nm.isEmpty() ? code : nm, date, year, e.getValue(), official, de == null ? null : de.s));
      }
    }
    setBackground(new Color(0xf3ecd6));
    setBorder(new CompoundBorder(new LineBorder(new Color(0x8c7a52), 3), new EmptyBorder(12, 14, 12, 14)));

    // the layout (Mark, 8 Nov 2026, from the mockup): a header with the search; the scenario list down the left, full
    // height; the battlefield, its details and tours in the middle; "your game" (players, cards, rules) down the right
    // with Start the battle at its foot
    JLabel title = new JLabel("<html><span style='font-size:18pt'><b>Commands &amp; Colors: Napoleonics</b></span> &nbsp; " + I18n.t("ui.browser.version", version) + "</html>");
    JPanel header = new Rounded(new BorderLayout(10, 0), INK, null, 10); header.setBorder(new EmptyBorder(8, 14, 8, 10));
    title.setForeground(CREAM);
    header.add(title, BorderLayout.CENTER);

    JPanel left = new JPanel(new BorderLayout(4, 4)); left.setOpaque(false);
    search.setToolTipText(Tip.wrap(I18n.t("ui.browser.searchTip")));
    search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
      public void insertUpdate(javax.swing.event.DocumentEvent e) { rebuild(); Coach.signal("browser.search"); }
      public void removeUpdate(javax.swing.event.DocumentEvent e) { rebuild(); if (search.getText().isEmpty()) Coach.signal("browser.searchClear"); clearSignal(); }
      public void changedUpdate(javax.swing.event.DocumentEvent e) { rebuild(); }
    });
    // the boxes line up: each label is as wide as the widest, measured whenever laid out, so a font or display scaling
    // that changes later never cuts one (Allan, tester, 22 Dec 2026, a 3811 px Windows screen: "Group by:" cut to "Group ...")
    java.util.List<JLabel> lineUp = new java.util.ArrayList<>();
    java.util.function.Function<String, JLabel> lined = t -> {
      JLabel l = new JLabel(t) {
        @Override public Dimension getPreferredSize() {
          Dimension d = super.getPreferredSize(); int w = d.width;
          for (JLabel o : lineUp) if (o != this && o.getUI() != null) w = Math.max(w, o.getUI().getPreferredSize(o).width);
          return new Dimension(w + 2, d.height);
        }
        @Override public Dimension getMinimumSize() { return getPreferredSize(); }
      };
      lineUp.add(l); return l;
    };
    JLabel[] lbl = { lined.apply(I18n.t("ui.browser.search")), lined.apply(I18n.t("ui.browser.groupBy")), lined.apply(I18n.t("ui.browser.fmt")), lined.apply(I18n.t("ui.browser.len")), lined.apply(I18n.t("ui.browser.bal")) };
    // the search heads the scenario list (Mark, 8 Nov 2026: restored where it was looked for)
    JPanel sp = new JPanel(new BorderLayout(6, 0)); sp.setOpaque(false); sp.add(lbl[0], BorderLayout.WEST); sp.add(search);
    search.setBackground(FIELD); search.setBorder(new CompoundBorder(new LineBorder(new Color(0xb9a77c), 1, true), new EmptyBorder(3, 8, 3, 8)));
    add(header, BorderLayout.NORTH);
    JPanel gp = new JPanel(new BorderLayout(4, 0)); gp.setOpaque(false); gp.add(lbl[1], BorderLayout.WEST); gp.add(groupBy);
    fanToo.setOpaque(false); fanToo.setToolTipText(Tip.wrap(I18n.t("ui.browser.fanTooTip")));
    if (tournOn()) groupBy.addItem(ccue.ui.TournamentBar.groupChoice(I18n.t("ui.browser.by.tournament")));   // 🏆 Tournament: only with a schedule, never in the alpha
    groupBy.addItem(I18n.t("ui.recent.group"));   // Recently played, the last choice (core RecentlyPlayed, v0.262.0; Mark, 2 Jan 2027)
    groupBy.setRenderer(new DefaultListCellRenderer() {   // Recently played greyed until a scenario has been played
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean sel, boolean f) {
        Component c = super.getListCellRendererComponent(l, v, i, sel, f);
        boolean none = i >= 0 && i == byRecent() && !recent.any(); c.setEnabled(!none); if (c instanceof JComponent) ((JComponent) c).setToolTipText(none ? I18n.t("ui.recent.none") : null);
        return c;
      }
    });
    lastBy = groupBy.getSelectedIndex();
    groupBy.addActionListener(e -> {
      if (groupBy.getSelectedIndex() == byRecent() && !recent.any()) { groupBy.setSelectedIndex(lastBy); return; }
      lastBy = groupBy.getSelectedIndex(); rebuild(); });
    fanToo.addActionListener(e -> rebuild());
    JPanel fp = new JPanel(new BorderLayout(4, 0)); fp.setOpaque(false); fp.add(lbl[2], BorderLayout.WEST); fp.add(formatFilter);
    JPanel lp = new JPanel(new BorderLayout(4, 0)); lp.setOpaque(false); lp.add(lbl[3], BorderLayout.WEST); lp.add(lengthFilter);
    JPanel bp = new JPanel(new BorderLayout(4, 0)); bp.setOpaque(false); bp.add(lbl[4], BorderLayout.WEST); bp.add(balanceFilter);
    balanceFilter.setToolTipText(Tip.wrap(I18n.t("ui.browser.balTip", ccnue.engine.Balance.MIN_GAMES)));
    balanceFilter.addActionListener(e -> { rebuild(); Coach.signal("browser.filter"); clearSignal(); });
    balanceFilter.setName("coach.browser.balance");
    formatFilter.setToolTipText(Tip.wrap(I18n.t("ui.browser.fmtTip"))); lengthFilter.setToolTipText(Tip.wrap(I18n.t("ui.browser.lenTip")));
    formatFilter.addActionListener(e -> { rebuild(); Coach.signal("browser.filter"); clearSignal(); }); lengthFilter.addActionListener(e -> { rebuild(); if (lengthFilter.getSelectedIndex() == 0) Coach.signal("browser.lengthAny"); else { Coach.signal("browser.filter"); Coach.signal("browser.length"); } clearSignal(); });
    search.setName("coach.browser.search"); tree.setName("coach.browser.list"); lengthFilter.setName("coach.browser.length");   // the module tutorial's anchors
    // the format as four segments (All / Standard / Epic / Grand), kept in step with the list's filter
    JPanel fseg = new JPanel(new GridLayout(1, 0, 0, 0)); fseg.setOpaque(false); ButtonGroup fg = new ButtonGroup();
    fseg.setName("coach.browser.format");   // the module tutorial's anchor (the bar a player sees, not the hidden list)
    for (int i = 0; i < formatFilter.getItemCount(); i++) {
      final int k = i; Segment b = new Segment(String.valueOf(formatFilter.getItemAt(i)), i == 0, i == formatFilter.getItemCount() - 1, INK);
      b.setToolTipText(formatFilter.getToolTipText()); fg.add(b); fseg.add(b); if (i == 0) b.setSelected(true);
      b.addActionListener(e -> formatFilter.setSelectedIndex(k));
    }
    // Scenario view (Mark, 10 Nov 2026): the painted battlefield (VASSAL) or GMT's printed setup sheet (GMT), Terrain only,
    // and the Game pieces list. Mark, 11 Nov 2026: they open on the player's default (Preferences, GMT unless changed) and
    // are switched by buttons on the map under its zoom buttons (MapButtons), for this VASSAL session only
    if (view < 0 || view > 2) view = defaultView;
    if (view == 2) { view = 1; listOn = true; }   // the Game pieces default: the list on, over the GMT view
    JLabel rl = lined.apply(I18n.t("ui.browser.rules"));
    JPanel rp = new JPanel(new BorderLayout(4, 0)); rp.setOpaque(false); rp.add(rl, BorderLayout.WEST); rp.add(ruleButton);
    ruleButton.setHorizontalAlignment(SwingConstants.LEFT); ruleButton.setFocusable(false); ruleButton.setToolTipText(Tip.wrap(I18n.t("ui.browser.rulesTip")));
    ruleButton.addActionListener(e -> {
      JPopupMenu m = NestedFilterMenu.build(RuleTypes.index(all), RuleTypes::categoryLabel, RuleTypes::label, I18n.t("ui.browser.rules.any"), c -> I18n.t("ui.browser.rules.anyOf", c), ruleFilter, this::setRuleFilter);
      m.show(ruleButton, 0, ruleButton.getHeight());
    });
    setRuleFilter(SESSION.isEmpty() ? "" : SESSION_RULE, false);
    JPanel tops = new JPanel(new GridLayout(7, 1, 0, 6)); tops.setOpaque(false); tops.add(sp); tops.add(fseg); tops.add(gp); tops.add(lp); tops.add(bp); tops.add(rp); tops.add(fanToo);
    left.add(tops, BorderLayout.NORTH);
    tree.setRootVisible(false); tree.setShowsRootHandles(true); tree.putClientProperty("JTree.lineStyle", "None");   // no guide lines beside the triangles
    tree.setRowHeight(26); tree.setBackground(PAPER); tree.setCellRenderer(new RowRenderer(tree));
    left.setBorder(new EmptyBorder(0, 0, 0, 0));
    tree.addTreeSelectionListener(e -> {
      // the path now chosen (getPath() may be the one just removed: a new list clears the old choice first)
      TreePath np = e.getNewLeadSelectionPath();
      if (np == null) return;
      Object o = np.getLastPathComponent();
      Object u = o instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) o).getUserObject() : null;
      // the tutorial hears of the player's own choice only, not of the list choosing a battle itself (a lesson's reset)
      java.awt.AWTEvent ev0 = java.awt.EventQueue.getCurrentEvent();
      boolean own = ev0 instanceof java.awt.event.MouseEvent || ev0 instanceof java.awt.event.KeyEvent;
      if (u instanceof Item && ((Item) u).l != null) { tournItem = null; selectLocked(((Item) u).l); if (own) Coach.signal("browser.select"); }
      else if (u instanceof Item) { selectItem((Item) u); if (own) Coach.signal("browser.select"); }   // the module tutorial
    });
    // a group opened is enough for the tutorial's first step (Mark, 20 Dec 2026: "too pedantic. I opened, I am good to go")
    tree.addTreeExpansionListener(new javax.swing.event.TreeExpansionListener() {
      @Override public void treeExpanded(javax.swing.event.TreeExpansionEvent e) {   // the player's own click or key, not the list opening a group itself
        java.awt.AWTEvent ev = java.awt.EventQueue.getCurrentEvent();
        if (tree.isShowing() && (ev instanceof java.awt.event.MouseEvent || ev instanceof java.awt.event.KeyEvent)) Coach.signal("browser.open"); }
      @Override public void treeCollapsed(javax.swing.event.TreeExpansionEvent e) { }
    });
    tree.addMouseListener(new java.awt.event.MouseAdapter() {
      @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2 && selected != null) start.doClick(); }
    });
    JScrollPane ts = new JScrollPane(tree); ts.setPreferredSize(new Dimension(330, 420));
    // the rows run to the list's edge: their sizes are worked out again when it changes width
    ts.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() { @Override public void componentResized(java.awt.event.ComponentEvent e) { javax.swing.tree.TreeCellRenderer cr = tree.getCellRenderer(); tree.setCellRenderer(null); tree.setCellRenderer(cr); } });
    ts.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_ALWAYS);   // the list always shows it scrolls
    left.add(ts);
    add(left, BorderLayout.WEST);

    JPanel right = new JPanel(new ccue.ui.BrowserColumn()); right.setOpaque(false);   // core since v0.186.0 (Mark, 30 Dec 2026: "CCN does this, can't you make that core and use the same ?")
    // the battle's details and its map share the space on a divider the player can drag
    // the battlefield, or (Game pieces) the list of what to set out, in the same place
    // the list keeps clear of the map's buttons, which stay where they are on its right
    JScrollPane piecesScroll = new JScrollPane(pieces);
    pieces.onChange = listZoom::repaint; piecesScroll.getViewport().addChangeListener(ev -> listZoom.repaint());   // the zoom buttons follow the list piecesScroll.setBorder(new CompoundBorder(new EmptyBorder(0, 0, 0, ccue.ui.MapButtons.W + 10), new LineBorder(new Color(0x8c7a52), 1))); piecesScroll.getVerticalScrollBar().setUnitIncrement(20);
    piecesScroll.setOpaque(false); piecesScroll.getViewport().setOpaque(true); piecesScroll.getViewport().setBackground(ScenarioPieces.PAPER);
    previewCards.setOpaque(false); previewCards.add(preview, "map"); previewCards.add(piecesScroll, "pieces");
    JPanel ps = new JPanel(null) {   // the map (or the list) with its buttons over it at the right, under the zoom buttons
      @Override public void doLayout() { cardLayer.setBounds(0, 0, getWidth(), getHeight()); previewCards.setBounds(0, 0, getWidth(), getHeight()); mapButtons.setBounds(getWidth() - ccue.ui.MapButtons.W - 6, ccue.ui.MapButtons.TOP, ccue.ui.MapButtons.W, mapButtons.height()); listZoom.setBounds(getWidth() - 34, 6, 29, 87); }
      @Override public boolean isOptimizedDrawingEnabled() { return false; }
      @Override public Dimension getPreferredSize() { return previewCards.getPreferredSize(); }
      @Override public Dimension getMinimumSize() { return previewCards.getMinimumSize(); }
    };
    preview.cardOnTop = true;
    ps.setOpaque(false); ps.add(cardLayer); ps.add(mapButtons); ps.add(listZoom); ps.add(previewCards); listZoom.setVisible(listOn);
    preview.onToggle = this::toggleFigures;
    preview.sheet = view == 1;
    ((CardLayout) previewCards.getLayout()).show(previewCards, listOn ? "pieces" : "map");
    details.setEditable(false); details.setOpaque(false); details.setBorder(null); details.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    details.setFont(new JLabel().getFont()); details.setForeground(INK);
    RuleTags.hover(details, () -> selected);   // the special-rule tags at the end of the rules: their rule on hover
    // the Community rules this battle can add: their rules from the link beside each (CommunityRules; Mark, 22 Dec 2026)
    details.addHyperlinkListener(e -> { if (e.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED) CommunityRules.link(this, e.getDescription(), selected); });
    JScrollPane ds = new JScrollPane(details); ds.setBorder(null); ds.getViewport().setOpaque(false); ds.setOpaque(false);
    ds.getVerticalScrollBar().setUnitIncrement(16); ds.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    ds.getViewport().addComponentListener(new java.awt.event.ComponentAdapter() { @Override public void componentResized(java.awt.event.ComponentEvent e) { showDetails(); } });
    JPanel lower = new JPanel(new BorderLayout(0, 8)); lower.setOpaque(false);
    lower.add(sideCards, BorderLayout.NORTH); lower.add(ds, BorderLayout.CENTER);
    boxPanel.setOpaque(false); lower.add(boxPanel, BorderLayout.EAST);   // the GMT box an official battle comes from (as Ancients; Mark, 30 Dec 2026)
    JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, ps, lower);
    // the battle map first (Mark, 12 Dec 2026: "The battle map is the priority, for space, leaving enough for the army
    // set up and buttons"): the divider gives the map the height its width can use, the armies and details the rest
    mapSplit = split; mapArea = ps; mapLower = lower;
    ccue.ui.BrowserMapFit.install(split, ps, () -> preview.im, () -> sideCards.getPreferredSize().height,
        () -> details.getFontMetrics(details.getFont()).getHeight(), () -> factLines);   // core since v0.178.0 (Mark, 30 Dec 2026: "Make CCN's approach core")
    right.add(split, ccue.ui.BrowserColumn.SPLIT);
    heading.setVerticalAlignment(SwingConstants.TOP);
    JPanel headRow = new JPanel(new BorderLayout(0, 4)); headRow.setOpaque(false);
    headRow.add(heading, BorderLayout.CENTER); headRow.add(tournBar, BorderLayout.SOUTH);   // a tournament round: who plays, which game
    right.add(headRow, ccue.ui.BrowserColumn.HEAD);
    // the page of the battle on show, a 12 Days battle not open yet too (Mark, 24 Dec 2026: "clicking on ccn .net does
    // nothing": the button stayed lit on a locked battle, with nothing to open); opened off the Swing thread
    online.addActionListener(e -> { String u = onlineUrl; if (u != null) openPage(u); });
    // under the battlefield: its tour, the battle notes (with the history) and the scenario's page online
    tourButton.addActionListener(e -> startTour(Tour.OBJECTIVES, e)); tutorialButton.addActionListener(e -> startTour(Tour.TUTORIAL, e));
    unitsTour.addActionListener(e -> startTour(Tour.UNITS, e)); leadersTour.addActionListener(e -> startTour(Tour.LEADERS, e)); terrainTour.addActionListener(e -> startTour(Tour.TERRAIN, e));
    tourButton.setToolTipText(Tip.wrap(I18n.t("ui.browser.tours.objectivesTip"))); tutorialButton.setToolTipText(Tip.wrap(I18n.t("ui.tour.modeTutorialTip")));
    unitsTour.setToolTipText(Tip.wrap(I18n.t("ui.browser.tours.unitsTip"))); leadersTour.setToolTipText(Tip.wrap(I18n.t("ui.browser.tours.leadersTip"))); terrainTour.setToolTipText(Tip.wrap(I18n.t("ui.browser.tours.terrainTip")));
    notesButton.addActionListener(e -> { if (previewGame != null) BattleNotes.toggle(this, previewGame); });
    // the tour's Back / Next / End take the place of the buttons that started it (Mark, 5 Nov 2026: the controls appeared
    // at the other side of the screen), and the keys step it too
    ob = new JPanel(new WrapLayout(FlowLayout.LEFT, 4, 4)); ob.setOpaque(false);
    // a little narrower than other buttons, so the Tutorial, the four tours and the battle notes fit one row at 1440 wide
    for (JButton x : new JButton[] { tutorialButton, tourButton, unitsTour, leadersTour, terrainTour, notesButton, tourBack, tourNext, tourClose }) x.setBorder(new EmptyBorder(6, 9, 6, 9));
    ob.add(tutorialButton); ob.add(tourButton); ob.add(unitsTour); ob.add(leadersTour); ob.add(terrainTour); ob.add(tourBack); ob.add(tourNext); ob.add(tourClose); ob.add(notesButton);
    tourBack.addActionListener(e -> tour(tourStep - 1)); tourNext.addActionListener(e -> tourNextStep()); tourClose.addActionListener(e -> tour(-1));
    String keys = I18n.t("ui.tour.keysTip");
    tourBack.setToolTipText(Tip.wrap(keys)); tourNext.setToolTipText(Tip.wrap(keys)); tourClose.setToolTipText(Tip.wrap(keys));
    tourBack.setVisible(false); tourNext.setVisible(false); tourClose.setVisible(false);
    tourText.setVerticalAlignment(SwingConstants.TOP);
    tourBar.setBackground(new Color(0xfff4c8)); tourBar.setBorder(new CompoundBorder(new LineBorder(new Color(0xc9a640), 2), new EmptyBorder(6, 8, 6, 8)));
    tourBar.add(tourText); tourBar.setVisible(false);
    tourBar.addComponentListener(new java.awt.event.ComponentAdapter() { @Override public void componentResized(java.awt.event.ComponentEvent e) { if (tourStep >= 0) { wrapTour(); tourBar.revalidate(); } } });
    // the scenario's page online at the right edge of the column (Mark, 11 Nov 2026: "right justified in the central column")
    // the tour buttons and, at the row's right end, Feedback and the scenario's page: core BrowserColumn lays them out at the column's width
    JPanel onlineAt = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 4)); onlineAt.setOpaque(false); onlineAt.setBorder(new EmptyBorder(0, 0, 0, 19));
    // Feedback… on the scenario, its map or the browser (cc-ue-core Feedback; Mark, 23 Nov 2026: "also on the maps catalogue")
    JButton feedback = new Flat(ccue.vassal.Feedback.t("ui.feedback.button")); feedback.setBorder(new EmptyBorder(6, 9, 6, 9));
    feedback.setToolTipText(Tip.wrap(ccue.vassal.Feedback.t("ui.feedback.buttonTip")));
    feedback.addActionListener(e -> ccue.vassal.Feedback.open(SwingUtilities.getWindowAncestor(feedback), ccue.vassal.Feedback.CATALOGUE, feedbackWhere()));
    LessonWindow.feedbackKey(feedback);
    onlineAt.add(feedback); onlineAt.add(Box.createHorizontalStrut(10)); onlineAt.add(online);   // brought in about 30% of its width from the edge (Mark, 11 Nov 2026)
    right.add(tourBar, ccue.ui.BrowserColumn.BAR); right.add(ob, ccue.ui.BrowserColumn.TOURS); right.add(onlineAt, ccue.ui.BrowserColumn.ENDS);
    add(right, BorderLayout.CENTER);

    JPanel bottom = new JPanel(new BorderLayout(0, 8)); bottom.setOpaque(false);
    // the game options in three groups (Mark, 3 Nov 2026): who plays, the cards, the rules
    // your army on one row; Solo and Observer are tiles of "How do you want to play?" now (Mark, 30 Dec 2026: "Tiles plus
    // box picture", core PlayModes): their buttons stay, out of sight, and the tiles press them
    JPanel armies = new JPanel(new GridLayout(1, 0, 6, 0)); armies.setOpaque(false);
    JPanel sides = new JPanel(new BorderLayout(8, 0)); sides.setOpaque(false);
    JLabel armyLabel = new JLabel(I18n.t("ui.browser.yourArmy")); sides.add(armyLabel, BorderLayout.WEST); sides.add(armies, BorderLayout.CENTER);
    sides.setBorder(new EmptyBorder(2, 6, 2, 6)); sidesRow = sides;
    taken = takenSides;
    for (String sd : new String[] { FRENCH, ALLIES, RANDOM, SOLO, OBSERVER }) {
      JRadioButton rb = new Segment(sideText(sd), true, true, INK);
      if (takenSides.contains(sd)) { rb.setEnabled(false); rb.setToolTipText(Tip.wrap(I18n.t("ui.browser.taken"))); }
      if (RANDOM.equals(sd)) { boolean free = !takenSides.contains(FRENCH) || !takenSides.contains(ALLIES); rb.setEnabled(free); rb.setToolTipText(Tip.wrap(I18n.t(free ? (Game.alphaRules ? "ui.browser.side.randomTip" : "ui.browser.side.randomTipBattle") : "ui.browser.taken"))); }
      sideGroup.add(rb); sideButtons.put(sd, rb); if (!SOLO.equals(sd) && !OBSERVER.equals(sd)) armies.add(rb);
      rb.addActionListener(e -> { opponentView(); confirmRollsDefault(); if (selected != null && selected.scenOptions.contains("FM_PRUSSIAN_PLAYER")) playersChanged(); else seatView(); modeSync(); });
    }
    JRadioButton cur = sideButtons.get(currentSide == null ? defaultSide : currentSide);   // a new player: the Players preference
    JRadioButton pick = cur != null && cur.isEnabled() ? cur : null;
    for (String sd : new String[] { SOLO, FRENCH, ALLIES, OBSERVER }) if (pick == null && sideButtons.get(sd).isEnabled()) pick = sideButtons.get(sd);
    pick.setSelected(true);
    gmtRules.setOpaque(false); gmtRules.setToolTipText(Tip.wrap(I18n.t("ui.browser.gmtRulesTip")));
    grandBattery.setOpaque(false); grandBattery.setToolTipText(Tip.wrap(I18n.t("ui.browser.grandBatteryTip")));
    garrison.setOpaque(false); garrison.setToolTipText(Tip.wrap(I18n.t("ui.browser.garrisonTip")));
    garOriginal.setOpaque(false); garOriginal.setToolTipText(Tip.wrap(I18n.t("ui.browser.garOriginalTip")));
    garrison.addActionListener(e -> garOriginal.setEnabled(garrison.isEnabled() && garrison.isSelected()));
    competitive.setOpaque(false); competitive.setToolTipText(Tip.wrap(I18n.t("ui.browser.competitiveTip")));
    touchMove.setOpaque(false); touchMove.setToolTipText(Tip.wrap(I18n.t("ui.browser.touchMoveTip")));
    marchSquare.setOpaque(false); marchSquare.setToolTipText(Tip.wrap(I18n.t("ui.browser.marchSquareTip")));
    edition.setToolTipText(Tip.wrap(I18n.t("ui.browser.editionTip"))); editionLabel.setToolTipText(edition.getToolTipText());
    ed1Dice.setOpaque(false); ed1Dice.setToolTipText(Tip.wrap(I18n.t("ui.browser.ed1DiceTip")));
    ed1Tactic.setOpaque(false); ed1Tactic.setToolTipText(Tip.wrap(I18n.t("ui.browser.ed1TacticTip")));
    // the 1st edition's options show under it; "March from square" follows the edition (on for the 1st, whose March
    // Move rules do not forbid it; off for the 2nd), and may still be changed
    edition.addActionListener(e -> { marchSquare.setSelected(ed1()); playersChanged(); });
    // sub-options hang under their parent: indented, with a branch mark, and greyed out while the parent is off
    JPanel comp = new JPanel(); comp.setOpaque(false); comp.setLayout(new BoxLayout(comp, BoxLayout.Y_AXIS));
    manualStart.setOpaque(false); manualStart.setToolTipText(Tip.wrap(I18n.t("ui.browser.manualStartTip")));
    confirmRolls.setOpaque(false); confirmRolls.setToolTipText(Tip.wrap(I18n.t("ui.browser.confirmRollsTip")));
    confirmRolls.addActionListener(e -> confirmRollsSet = true);
    hiddenHands.setOpaque(false); hiddenHands.setToolTipText(Tip.wrap(I18n.t("ui.browser.hiddenHandsTip")));
    compRow = row(competitive); touchRow = row(new JLabel("  "), sub(), touchMove); confirmRow = row(confirmRolls); hiddenRow = row(hiddenHands); manualRow = row(manualStart);
    for (JPanel r0 : new JPanel[] { compRow, touchRow, confirmRow, hiddenRow, manualRow }) {
      if (!hiddenHandsOffered() && r0.isAncestorOf(hiddenHands)) continue;   // hidden hands not offered (the 12 Days build)
      r0.setAlignmentX(0f); comp.add(r0); }
    playersChoice.setToolTipText(Tip.wrap(I18n.t("ui.browser.playersTip")));
    playersChoice.addActionListener(e -> { playersChanged(); Coach.signal("browser.players"); });
    playersChoice.setName("coach.browser.playerCount"); cicSection.setName("coach.browser.cicSection"); seatChoice.setName("coach.browser.seat");   // the team play course's anchors
    // Grand Battles: the 2- and 4-player formats are Community variants; say so in the list (Mark, 9 Nov 2026)
    { javax.swing.ListCellRenderer<? super String> base = playersChoice.getRenderer();
      playersChoice.setRenderer((list, value, index, sel, focus) -> {
        int i = index >= 0 ? index : playersChoice.getSelectedIndex();
        String v = grandSelected && i == 0 ? I18n.t("ui.browser.players2gb") : grandSelected && i == 1 ? I18n.t("ui.browser.players4gb") : value;
        return base.getListCellRendererComponent(list, v, index, sel, focus);
      });
      String wide = I18n.t("ui.browser.players4gb"); if (I18n.t("ui.browser.players2gb").length() > wide.length()) wide = I18n.t("ui.browser.players2gb");
      playersChoice.setPrototypeDisplayValue(wide); }
    cicSection.setSelectedIndex(1); cicSection.addActionListener(e -> playersChanged());
    gbFormat.setToolTipText(Tip.wrap(I18n.t("ui.browser.gbFmtTip")));
    playersRow = row(new JLabel(I18n.t("ui.browser.players")), playersChoice, cicSectionLabel, cicSection, gbFormatLabel, gbFormat);
    seatRow = row(seatLabel, seatChoice, historical);
    historical.setOpaque(false); historical.setToolTipText(Tip.wrap(I18n.t("ui.browser.historicalTip")));
    seatChoice.addActionListener(e -> { seatView(); Coach.signal("browser.seat"); });
    opponent.setToolTipText(Tip.wrap(I18n.t("ui.browser.opponentTip"))); opponentLabel.setToolTipText(opponent.getToolTipText());
    opponentRow = row(opponentLabel, opponent);
    { ButtonGroup wg = new ButtonGroup(); JPanel seg = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); seg.setOpaque(false);
      for (Segment w : new Segment[] { whereHere, whereOnline, whereEmail }) { wg.add(w); seg.add(w); w.addActionListener(e -> { updateStart(); confirmRollsDefault(); }); }
      // Offer (Mark, 28 Dec 2026): a pill of its own, shown when this player has any place to offer a battle (v4 rooms)
      // (on a line of its own under the other three: beside them it was cut off on a 13" screen once a side was chosen)
      JPanel offerSeg = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0)); offerSeg.setOpaque(false);
      wg.add(whereOffer); offerSeg.add(whereOffer); whereOffer.addActionListener(e -> { updateStart(); confirmRollsDefault(); });
      whereOffer.setVisible(offerable != null);
      whereHere.setSelected(true);
      opponent.addActionListener(e -> { whereView(); updateStart(); confirmRollsDefault(); modeSync(); });
      whereHere.setToolTipText(Tip.wrap(I18n.t("ui.where.HERETip"))); whereOnline.setToolTipText(Tip.wrap(I18n.t("ui.where.ONLINETip"))); whereEmail.setToolTipText(Tip.wrap(I18n.t("ui.where.EMAILTip")));
      JLabel wl = new JLabel(I18n.t("ui.where")); wl.setToolTipText(Tip.wrap(I18n.t("ui.where.tip")));
      JPanel segCol = new JPanel(new BorderLayout(0, 3)); segCol.setOpaque(false); segCol.add(seg, BorderLayout.NORTH);
      offerNote.setFont(offerNote.getFont().deriveFont(Font.PLAIN, Math.max(11f, offerNote.getFont().getSize2D() - 1f))); offerNote.setVisible(false);
      JPanel under = new JPanel(new BorderLayout(0, 3)); under.setOpaque(false); under.add(offerSeg, BorderLayout.NORTH); under.add(offerNote, BorderLayout.SOUTH);
      segCol.add(under, BorderLayout.SOUTH);
      whereRow = row(wl, segCol); }
    opponent.setSelectedIndex(Math.max(0, Math.min(opponent.getItemCount() - 1, defaultOpponent)));   // the Players preference
    soloMode.setToolTipText(Tip.wrap(I18n.t("ui.browser.soloTip"))); soloModeLabel.setToolTipText(soloMode.getToolTipText());
    soloMode.setSelectedIndex(Math.max(0, Math.min(soloMode.getItemCount() - 1, defaultSoloMode)));   // the Players preference
    soloRow = row(soloModeLabel, soloMode);
    JPanel players = group(I18n.t("ui.browser.grp.players"), playersRow, sides, soloRow, opponentRow, whereRow, seatRow, comp);
    playersGroup = players;
    players.setName("coach.browser.players");   // the module tutorial's anchor
    JPanel opts = row(new JLabel(I18n.t("ui.browser.optionalRules"))), optBoxes = row(new JLabel("  "), gmtRules, marchSquare), optSubs = row(new JLabel("  "), sub(), grandBattery, sub(), garrison, sub(), garOriginal);
    gmtRules.addActionListener(e -> deckChanged()); competitive.addActionListener(e -> deckChanged());
    JPanel vars = row(new JLabel(I18n.t("ui.browser.variants"))), varBoxes = row(new JLabel("  "));
    // the army variants are Community rules too: they sit in the same list (Mark, 8 Nov 2026), shown where the army is in the battle
    for (JCheckBox v : new JCheckBox[] { lateWar, suvorov }) { v.setOpaque(false); v.setToolTipText(Tip.wrap(I18n.t("ui.browser.variantTip"))); v.addActionListener(e -> { variantsChanged(); communityLabel(); if (v.isSelected()) Coach.signal("browser.variant"); }); }
    communityList.setLayout(new BoxLayout(communityList, BoxLayout.Y_AXIS)); communityList.setBorder(new EmptyBorder(4, 6, 4, 6));
    communityPopup.add(communityList);
    communityButton.setToolTipText(Tip.wrap(I18n.t("ui.browser.communityRulesTip")));
    communityButton.addActionListener(e -> { communityPopup.show(communityButton, 0, communityButton.getHeight()); Coach.signal("browser.community"); });
    communityButton.setName("coach.browser.community");   // the variant lessons' anchor
    vars.add(communityButton);   // beside the row's label, where there is room
    gbRow = row(new JLabel("  "), editionLabel, edition); gbSubs = row(new JLabel("  "), sub(), ed1Dice);   // EPIC and Grand Battles: the edition and its options
    gbRow.setVisible(false); gbSubs.setVisible(false);
    scenRow = row(new JLabel("  ")); scenRow.setVisible(false); scenRow.setName("coach.browser.scenOptions");   // the scenario options lesson's anchor
    scenSubs = row(new JLabel("  ")); scenSubs.setVisible(false);
    varBoxes.setVisible(false);
    JPanel rules = group(I18n.t("ui.browser.grp.rules"), opts, optBoxes, optSubs, scenRow, scenSubs, gbRow, gbSubs, vars);
    // the deck and the card faces: the GMT deck brings the Tactician cards, Grand Battery and Garrison
    deckChoice.setToolTipText(Tip.wrap(I18n.t("ui.browser.deckTip"))); faceChoice.setToolTipText(Tip.wrap(I18n.t("ui.browser.facesTip")));
    // the deck list fills the width it has (its long names are cut short when the window is narrow; the full name is on hover)
    JPanel decks = new JPanel(new BorderLayout(6, 0)); decks.setOpaque(false); decks.setBorder(new EmptyBorder(0, 6, 0, 6));
    decks.add(new JLabel(I18n.t("ui.browser.deck")), BorderLayout.WEST); decks.add(deckChoice);
    deckChoice.setPrototypeDisplayValue("Generals, Marshals & Tacticians");
    deckChoice.addActionListener(e -> deckChoice.setToolTipText(Tip.wrap(String.valueOf(deckChoice.getSelectedItem()))));
    faceInfo.setFont(faceInfo.getFont().deriveFont(Font.ITALIC, faceInfo.getFont().getSize2D() - 1)); faceInfo.setForeground(new Color(0x5a4a2a));
    faceInfo.setToolTipText(Tip.wrap(I18n.t("ui.browser.facesTip")));
    JPanel faces = row(new JLabel(I18n.t("ui.browser.faces")), faceChoice); facesRow = faces;
    faceChoice.setRenderer(new DefaultListCellRenderer() {   // each choice explained on hover in the list
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean sel, boolean foc) {
        JLabel c = (JLabel) super.getListCellRendererComponent(l, v, i, sel, foc);
        int k = i >= 0 ? i : faceChoice.getSelectedIndex();
        // Custom only means something with two or more changed cards in the deck (Mark, 11 Nov 2026: "grey out custom")
        if (i == 2 && shownSwaps().size() < 2) { c.setEnabled(false); if (sel) { c.setBackground(l.getBackground()); c.setForeground(UIManager.getColor("Label.disabledForeground")); } }
        c.setToolTipText(Tip.wrap(I18n.t(k == 1 ? "ui.browser.faces.classicInfo" : k == 2 ? "ui.browser.faces.customInfo" : "ui.browser.faces.updatedInfo")));
        return c;
      }
    });
    // the cards the designer changed (Mark, 3 Nov 2026): a tick box, then the card in miniature with its name, in full
    // colour when ticked (the updated card) and grey when not (the classic card); hovering shows the card large
    swapHead = new JLabel(I18n.t("ui.browser.updatedCards")); swapRow = row(swapHead); swapLine = row(); swapLine.setBorder(new EmptyBorder(0, 14, 0, 0));
    for (int i = 0; i < swaps.length; i++) {
      JCheckBox c = swaps[i]; final int k = i;
      c.setOpaque(false); c.setSelected(true);
      // the card's full name, Command or Tactician (Mark, 8 Nov 2026: the Tactician Short Supply read as the Command card);
      // not optional: the face choice (Updated Design or Classic) decides every changed card, so there is no tick box
      JLabel name = new JLabel(c.getText());
      c.setText(""); c.setVisible(false); swapNames[i] = name;   // a tick box in Custom only (Mark, 10 Nov 2026)
      JLabel thumb = new JLabel(); swapThumbs[i] = thumb;
      thumb.addMouseListener(new java.awt.event.MouseAdapter() {
        @Override public void mouseEntered(java.awt.event.MouseEvent e) { zoomCard(thumb, k); }
        @Override public void mouseExited(java.awt.event.MouseEvent e) { Magnifier.hide(); }
      });
      c.addMouseListener(new java.awt.event.MouseAdapter() {
        @Override public void mouseEntered(java.awt.event.MouseEvent e) { zoomCard(c, k); }
        @Override public void mouseExited(java.awt.event.MouseEvent e) { Magnifier.hide(); }
      });
      c.addActionListener(e -> { if (customEmpty()) faceChoice.setSelectedIndex(1); else refreshThumbs(); Coach.signal("browser.faces.swap"); });   // a card ticked in Custom (faces-02 try, #154)
      JPanel tile = new JPanel(new FlowLayout(FlowLayout.LEFT, 2, 0)) { @Override public void setVisible(boolean v) { super.setVisible(v); } };
      name.addMouseListener(thumb.getMouseListeners()[0]);
      tile.setOpaque(false); tile.add(c); tile.add(thumb); tile.add(name); swapTiles[i] = tile;
    }
    deckChoice.setSelectedIndex(startDeck()); faceChoice.setSelectedIndex(Math.max(0, Math.min(1, defaultFaces)));
    deckChoice.addActionListener(e -> { deckChanged(); Coach.signal("browser.deck"); }); deckChoice.setName("coach.browser.deck");   // the GM&T course's anchor
    // the lessons: a face chosen (Updated Design, Custom), or Classic chosen again (#154, 0.1.488: Finish stayed grey when
    // the try's "set it back to Classic" was done, as Classic sent no signal)
    faceChoice.addActionListener(e -> { deckChanged(); Coach.signal(faceChoice.getSelectedIndex() != 1 ? "browser.faces" : "browser.faces.classic"); });
    faceChoice.setName("coach.browser.faces");   // the card faces lesson's anchor
    // the face's meaning, wrapped to the box (Mark, 11 Nov 2026: "'As published' truncates"), then the changed cards on
    // the line under it: the meaning says what they are, so they have no heading of their own ("Updated cards (redundant?)")
    JPanel infoRow = new JPanel(new BorderLayout()); facesInfoRow = infoRow; infoRow.setOpaque(false); infoRow.setBorder(new EmptyBorder(0, 14, 0, 6)); infoRow.add(faceInfo);
    JPanel cards = group(I18n.t("ui.browser.grp.cards"), decks, faces, infoRow, swapRow, swapLine);
    layoutSwaps();
    // stacked down the right, each group full width; the column scrolls if a scenario's options outgrow it
    JPanel mid = new ScrollableColumn(); mid.setOpaque(false); mid.setLayout(new BoxLayout(mid, BoxLayout.Y_AXIS));
    { java.util.Set<ccue.ui.PlayModes.Mode> shown = EnumSet.allOf(ccue.ui.PlayModes.Mode.class);
      if (!opponentAllowed()) shown.remove(ccue.ui.PlayModes.Mode.COMPUTER);   // CCN 5.2: no computer player
      modes = new ccue.ui.PlayModes(k -> I18n.t("ui." + k), shown, this::setMode); modes.chosenColour(INK); }
    JPanel modeGroup = group(I18n.t("ui.browser.mode"), modes);
    for (JPanel gp0 : new JPanel[] { modeGroup, players, cards, rules }) { gp0.setAlignmentX(0f); mid.add(gp0); mid.add(Box.createVerticalStrut(8)); }
    mid.add(Box.createVerticalGlue());
    JScrollPane ms = new JScrollPane(mid, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    ms.setBorder(null); ms.setOpaque(false); ms.getViewport().setOpaque(false); ms.getVerticalScrollBar().setUnitIncrement(16);
    bottom.add(ms, BorderLayout.CENTER);
    bottom.setPreferredSize(new Dimension(EAST_W, 400));
    start.setFont(start.getFont().deriveFont(Font.BOLD, 16f));
    start.setPreferredSize(new Dimension(EAST_W, 48));
    start.addActionListener(e -> {
      if (selected == null) return;
      String side = SOLO;
      for (Map.Entry<String, JRadioButton> en : sideButtons.entrySet()) if (en.getValue().isSelected()) side = en.getKey();
      if (RANDOM.equals(side)) {   // drawn now, from the sides still free
        List<String> free = new ArrayList<>(); for (String sd : new String[] { FRENCH, ALLIES }) if (!taken.contains(sd)) free.add(sd);
        side = ccue.engine.PlayFlow.randomSide(free, OBSERVER, new java.security.SecureRandom());   // core PlayFlow
      }
      String seat = seatCodes.get(Math.max(0, seatChoice.getSelectedIndex()));   // multiplayer: the seat on that side
      if ((FRENCH.equals(side) || ALLIES.equals(side)) && seatChoice.isVisible() && !"CIC".equals(seat)) side = side + seatSuffix(seat);
      // Community rules ticked: asked first, with a tick to start without any of them, or Cancel (Mark, 23 Dec 2026: "when
      // a variant is selected, the opening of the battle should ask for confirmation, with the checkbox option to start
      // without any variants or cancel")
      List<String> vs = CommunityRules.variants(chosenOptions());
      if (!vs.isEmpty()) {
        int k = confirmVariants(name(selected), vs);
        if (k < 0) return;
        if (k == 1) clearVariants();
      }
      saveSession();
      onStart.accept(selected.source, side);
    });
    // beside Start Game, stacked, so the options above keep their room
    JPanel foot = new JPanel(new BorderLayout(8, 0)); foot.setOpaque(false);
    if (onJoin != null || onOpen != null) {
      JPanel alt = new JPanel(new GridLayout(2, 1, 0, 4)); alt.setOpaque(false);
      JButton jg = new Flat(I18n.t("ui.browser.joinGame")), of = new Flat(I18n.t("ui.browser.openFile"));
      for (JButton x : new JButton[] { jg, of }) x.setFont(x.getFont().deriveFont(12f));
      jg.setToolTipText(Tip.wrap(I18n.t("ui.intro.joinTip"))); of.setToolTipText(Tip.wrap(I18n.t("ui.intro.openTip")));
      jg.addActionListener(e -> { if (onJoin != null) onJoin.run(); }); of.addActionListener(e -> { if (onOpen != null) onOpen.run(); });
      jg.setEnabled(onJoin != null); of.setEnabled(onOpen != null);
      alt.add(jg); alt.add(of);
      if (onNewScenario != null) {   // New scenario… (Full module only): an empty battlefield or a copy of the one chosen
        ((GridLayout) alt.getLayout()).setRows(3);
        JButton ns = new Flat(I18n.t("ui.browser.newScenario")); ns.setFont(ns.getFont().deriveFont(12f)); ns.setToolTipText(Tip.wrap(I18n.t("ui.browser.newScenarioTip")));
        ns.addActionListener(e -> newScenario()); alt.add(ns);
      }
      foot.add(alt, BorderLayout.WEST);
      start.setPreferredSize(new Dimension(160, 48));   // Start Game takes the rest of the column's width
    }
    foot.add(start, BorderLayout.CENTER);
    { // the Main Room line: what to do, and Disconnect
      JLabel why = new JLabel("<html>" + I18n.t("ui.browser.mainRoomShort") + "</html>"); why.setForeground(INK); why.setFont(why.getFont().deriveFont(12f));
      JButton off = new Flat(I18n.t("ui.browser.disconnect")); off.setFont(off.getFont().deriveFont(12f));
      off.addActionListener(e -> { if (onDisconnect != null) onDisconnect.run(); updateStart(); });
      off.setVisible(onDisconnect != null);
      lobbyNote.setOpaque(false); lobbyNote.setBorder(new EmptyBorder(0, 2, 6, 2));
      lobbyNote.add(why, BorderLayout.CENTER); lobbyNote.add(off, BorderLayout.EAST); lobbyNote.setVisible(false);
      JButton wb = new Flat("", new Color(0x2e7d32), Color.WHITE); wb.setFont(wb.getFont().deriveFont(Font.BOLD, 14f));
      wb.addActionListener(e -> { Runnable r = onWaiting; if (r != null) r.run(); });
      waitingButton = new java.lang.ref.WeakReference<>(wb); showWaiting(wb);
      JPanel north = new JPanel(new BorderLayout(0, 6)); north.setOpaque(false);
      north.add(lobbyNote, BorderLayout.CENTER); north.add(wb, BorderLayout.SOUTH);
      dayNote.setForeground(new Color(0x8a2a1a)); dayNote.setFont(dayNote.getFont().deriveFont(Font.BOLD, 12f)); dayNote.setVisible(false);
      north.add(dayNote, BorderLayout.NORTH);
      foot.add(north, BorderLayout.NORTH);
    }
    { // the Fair Play note, with its Privacy link (#488; core's PrivacyNotice.note)
      JComponent fn = ccue.ui.PrivacyNotice.note(I18n::t, "ui.privacy.fairNote", INK);
      fairNote.setOpaque(false); fairNote.setBorder(new EmptyBorder(4, 2, 0, 2));
      fairNote.add(fn, BorderLayout.CENTER); fairNote.setVisible(false);
      foot.add(fairNote, BorderLayout.SOUTH);
    }
    bottom.add(foot, BorderLayout.SOUTH);
    add(bottom, BorderLayout.EAST);
    // the game set-up preferences, as starting values for this game
    gmtRules.setSelected(defaultGmtRules); competitive.setSelected(defaultCompetitive); touchMove.setSelected(defaultTouchMove);
    historical.setSelected(defaultHistorical); fanToo.setSelected(defaultCommunity);
    if (!DAYS.isEmpty() && SESSION_TREE == null) { groupBy.setSelectedIndex(4); fanToo.setSelected(true); }   // the alpha opens on its days
    deckChanged();
    restoring = SESSION_TREE != null;
    rebuild();
    restoreSession();
    applyFirstBattle();
    modeSync();
    // kept for the rest of this VASSAL session (Mark, 10 Nov 2026): whatever was opened or changed here comes back
    addHierarchyListener(e -> { if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) saveSession(); });
    // the room re-checked while shown: creating or joining a room, or disconnecting, enables Start Game at once
    javax.swing.Timer roomWatch = new javax.swing.Timer(700, e -> { if (isShowing()) { boolean was = start.getToolTipText() != null; if (was != (inMainRoom.getAsBoolean() && !whereOnline.isSelected())) updateStart(); } });
    addHierarchyListener(e -> { if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0) { if (isShowing()) { updateStart(); roomWatch.start(); SwingUtilities.invokeLater(this::battleWindow); } else roomWatch.stop(); } });
  }

  /** Where the player is, for feedback: the scenario chosen (and the tour step, if one is running). */
  String feedbackWhere() {
    if (selected == null) return null;
    return selected.name + (selected.code.isEmpty() ? "" : " (" + selected.code + ")") + (tourStep >= 0 ? ", tour step " + (tourStep + 1) : "");
  }

  // ---- the set-up page kept for the VASSAL session (Mark, 10 Nov 2026): the search and filters, the groups opened, the
  // scenario chosen and each choice made on the page. The players' sides are not kept (they depend on who is seated).
  static final Map<String, Object> SESSION = new HashMap<>();
  /** The groups open in the scenario list (by label), or null before the first visit: then all start closed. */
  static Set<String> SESSION_TREE;
  static String SESSION_SCENARIO;
  boolean restoring;
  /** The controls kept, by field name: the filters first (they rebuild the list), then the scenario's own choices. */
  static final String[] FILTERS = { "search", "groupBy", "formatFilter", "lengthFilter", "balanceFilter", "fanToo" };
  static final Set<String> NOT_KEPT = new HashSet<>(Arrays.asList("seatChoice", "tree"));
  List<java.lang.reflect.Field> keptFields() {
    List<java.lang.reflect.Field> l = new ArrayList<>();
    for (java.lang.reflect.Field f : ScenarioBrowser.class.getDeclaredFields()) {
      if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || NOT_KEPT.contains(f.getName())) continue;
      Class<?> t = f.getType();
      if (JTextField.class.isAssignableFrom(t) || JComboBox.class.isAssignableFrom(t) || JCheckBox.class.isAssignableFrom(t) || t == JCheckBox[].class) l.add(f);
    }
    return l;
  }
  static Object stateOf(Object c) {
    if (c instanceof JTextField) return ((JTextField) c).getText();
    if (c instanceof JComboBox) return ((JComboBox<?>) c).getSelectedIndex();
    if (c instanceof JCheckBox) return ((JCheckBox) c).isSelected();
    if (c instanceof JCheckBox[]) { JCheckBox[] a = (JCheckBox[]) c; boolean[] b = new boolean[a.length]; for (int i = 0; i < a.length; i++) b[i] = a[i].isSelected(); return b; }
    return null;
  }
  static void setState(Object c, Object v) {
    if (v == null) return;
    if (c instanceof JTextField && v instanceof String) { if (!v.equals(((JTextField) c).getText())) ((JTextField) c).setText((String) v); }
    else if (c instanceof JComboBox && v instanceof Integer) { JComboBox<?> b = (JComboBox<?>) c; int i = (Integer) v; if (i >= 0 && i < b.getItemCount() && b.getSelectedIndex() != i && b.isEnabled()) b.setSelectedIndex(i); }
    else if (c instanceof JCheckBox && v instanceof Boolean) { JCheckBox b = (JCheckBox) c; if (b.isSelected() != (Boolean) v && b.isEnabled()) b.doClick(); }
    else if (c instanceof JCheckBox[] && v instanceof boolean[]) { JCheckBox[] a = (JCheckBox[]) c; boolean[] b = (boolean[]) v; for (int i = 0; i < Math.min(a.length, b.length); i++) setState(a[i], b[i]); }
  }
  void saveSession() {
    try {
      for (java.lang.reflect.Field f : keptFields()) { f.setAccessible(true); SESSION.put(f.getName(), stateOf(f.get(this))); }
      SESSION_TREE = openGroups(); if (selected != null) SESSION_SCENARIO = selected.code; SESSION_RULE = ruleFilter;
    } catch (Exception e) { /* nothing kept */ }
  }
  void setRuleFilter(String f) { setRuleFilter(f, true); }
  void setRuleFilter(String f, boolean rebuild) {
    ruleFilter = f == null ? "" : f;
    String t = RuleTypes.filterText(ruleFilter);
    ruleButton.setText((t.length() > 34 ? t.substring(0, 33) + "\u2026" : t) + "  \u25be"); ruleButton.setToolTipText(Tip.wrap(t + " \u2014 " + I18n.t("ui.browser.rulesTip")));
    ruleButton.setFont(ruleButton.getFont().deriveFont(ruleFilter.isEmpty() ? Font.PLAIN : Font.BOLD));
    if (rebuild) rebuild();
  }
  /** The First battle path (FirstBattle; Mark, 13 Dec 2026): the next browser opens on this starter scenario with no
   *  filter, a side at random and Bernabot as the opponent, here; the player presses Start Game. Taken once. */
  static String firstBattle;
  public static void presetFirstBattle(String code) { firstBattle = code; firstBattleChooseOnly = false; }
  /** The 12 Days window's Play button (alpha): the next browser opens on this scenario, the rest as the player left it. */
  public static void presetScenario(String code) { firstBattle = code; firstBattleChooseOnly = true; }
  static boolean firstBattleChooseOnly;
  /** Takes a preset scenario now (presetScenario/presetFirstBattle), when one waits: also for a browser built before it
   *  was set, which the module shows again as it is (#ccnue, Marc, 24 Dec 2026: "Play Alcañiz" opened the browser still
   *  on The Lost Battle). Nothing changes when none waits. */
  public void applyFirstBattle() {
    String code = firstBattle; firstBattle = null;
    if (code == null) return;
    boolean only = firstBattleChooseOnly; firstBattleChooseOnly = false;
    search.setText(""); formatFilter.setSelectedIndex(0); lengthFilter.setSelectedIndex(0); balanceFilter.setSelectedIndex(0); setRuleFilter("", false);
    selected = null; SESSION_SCENARIO = code; restoring = true; rebuild(); restoring = false;
    if ((selected == null || !code.equals(selected.code)) && !fanToo.isSelected()) {   // a Community battle, hidden while unticked
      fanToo.setSelected(true); selected = null; SESSION_SCENARIO = code; restoring = true; rebuild(); restoring = false;
    }
    TreePath p = tree.getSelectionPath();
    if (p != null) { tree.expandPath(p.getParentPath()); tree.scrollPathToVisible(p); }
    if (only) { updateStart(); return; }
    JRadioButton r = sideButtons.get(RANDOM);
    if (r != null && r.isEnabled() && !r.isSelected()) r.doClick();
    if (opponentAllowed() && opponent.getItemCount() > 1) opponent.setSelectedIndex(1);
    whereHere.setSelected(true);
    updateStart();
  }
  void restoreSession() {
    if (SESSION.isEmpty()) { restoring = false; return; }
    try {
      List<String> filters = Arrays.asList(FILTERS);
      for (String n : FILTERS) { java.lang.reflect.Field f = ScenarioBrowser.class.getDeclaredField(n); f.setAccessible(true); setState(f.get(this), SESSION.get(n)); }
      restoring = true; rebuild();   // the list as it was: its groups open, its scenario chosen
      for (java.lang.reflect.Field f : keptFields()) if (!filters.contains(f.getName())) { f.setAccessible(true); setState(f.get(this), SESSION.get(f.getName())); }
    } catch (Exception e) { /* as the preferences set it */ }
    restoring = false;
  }
  /** The labels of the groups open in the list now. */
  Set<String> openGroups() {
    Set<String> open = new HashSet<>();
    Object r = tree.getModel().getRoot();
    if (r instanceof DefaultMutableTreeNode) for (int i = 0; i < ((DefaultMutableTreeNode) r).getChildCount(); i++) {
      DefaultMutableTreeNode n = (DefaultMutableTreeNode) ((DefaultMutableTreeNode) r).getChildAt(i);
      if (tree.isExpanded(new TreePath(n.getPath()))) open.add(String.valueOf(n.getUserObject()));
    }
    return open;
  }

  /** A row of controls, left to right. */
  /** The changed cards in the chosen deck, alphabetically (by their names in the language in use). */
  List<Integer> shownSwaps() {
    List<Integer> l = new ArrayList<>(); for (int i = 0; i < swapTiles.length; i++) if (swapTiles[i] != null && swapTiles[i].isVisible()) l.add(i);
    java.text.Collator col = java.text.Collator.getInstance(Locale.forLanguageTag(I18n.text().lang));
    l.sort((x, y) -> col.compare(swapNames[x].getText(), swapNames[y].getText())); return l;
  }
  /** Custom with no changed card ticked: that is Classic. */
  boolean customEmpty() {
    if (faceChoice.getSelectedIndex() != 2) return false;
    for (int i : shownSwaps()) if (swaps[i].isSelected()) return false;
    return true;
  }
  /** The changed cards in alphabetical order: one card beside the heading, two or more on their own line below it
   *  (Mark, 10 Nov 2026). */
  void layoutSwaps() {
    if (swapRow == null) return;
    List<JPanel> shown = new ArrayList<>(); List<String> names = new ArrayList<>();
    for (int i = 0; i < swapTiles.length; i++) if (swapTiles[i] != null && swapTiles[i].isVisible()) { shown.add(swapTiles[i]); names.add(swapNames[i].getText()); }
    Integer[] order = new Integer[shown.size()]; for (int i = 0; i < order.length; i++) order[i] = i;
    java.text.Collator col = java.text.Collator.getInstance(Locale.forLanguageTag(I18n.text().lang));
    Arrays.sort(order, (x, y) -> col.compare(names.get(x), names.get(y)));
    swapRow.removeAll(); swapLine.removeAll();
    JPanel to = swapLine;
    for (Integer k : order) to.add(shown.get(k));
    for (JPanel t : swapTiles) if (t != null && !t.isVisible()) swapRow.add(t);   // kept in the tree, hidden
    swapLine.setVisible(!shown.isEmpty()); swapRow.setVisible(false); swapRow.revalidate(); swapLine.revalidate(); swapRow.repaint(); swapLine.repaint();
  }
  static JPanel row(JComponent... cs) { JPanel p = new Tight(new WrapLayout(FlowLayout.LEFT, 6, 0)); p.setOpaque(false); for (JComponent c : cs) p.add(c); return p; }
  // the screen's palette (Mark, 8 Nov 2026, from the mockup)
  static final Color INK = new Color(0x2b2418), CREAM = new Color(0xf6f0dc), PAPER = new Color(0xf8f3e4), LINE = new Color(0xc9b88f),
      BROWN = new Color(0x6b5a37), FIELD = new Color(0xfffdf6), PICK = new Color(0x2c4a8a);
  /** A flat, rounded button in the screen's colours (the same on every platform's look). */
  static class Flat extends JButton {
    final Color bg, fg;
    Flat(String t) { this(t, FIELD, INK); }
    Flat(String t, Color bg, Color fg) {
      super(t); this.bg = bg; this.fg = fg;
      setContentAreaFilled(false); setFocusPainted(false); setBorderPainted(false); setOpaque(false); setForeground(fg);
      setBorder(new EmptyBorder(6, 12, 6, 12)); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      Color b = !isEnabled() ? new Color(0xe6dcc4) : getModel().isPressed() ? bg.darker() : getModel().isRollover() ? blend(bg, INK, 0.08) : bg;
      g.setColor(b); g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
      if (bg == FIELD) { g.setColor(new Color(0xb9a77c)); g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10); }
      g.dispose();
      setForeground(isEnabled() ? fg : new Color(0x6b6048));   // greyed but readable (core "Unavailable buttons readable"; Mark, 1 Dec 2026)
      super.paintComponent(g0);
      if (!isEnabled() || ccue.ui.FrontDoor.suppressed(this)) ccue.ui.ReadableButton.mask(this, g0, 10);   // the greyed mask (core v0.210.0)
    }
  }
  static Color blend(Color a, Color b, double k) { return new Color((int) (a.getRed() * (1 - k) + b.getRed() * k), (int) (a.getGreen() * (1 - k) + b.getGreen() * k), (int) (a.getBlue() * (1 - k) + b.getBlue() * k)); }
  /** One segment of a choice (a radio button drawn as a pill or part of a bar): filled when chosen. */
  static class Segment extends JRadioButton {
    final boolean leftEnd, rightEnd; Color on;
    Segment(String t, boolean leftEnd, boolean rightEnd, Color on) {
      super(t); this.leftEnd = leftEnd; this.rightEnd = rightEnd; this.on = on;
      setOpaque(false); setFocusPainted(false); setHorizontalAlignment(SwingConstants.CENTER); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      putClientProperty(TextFit.PAINTS_OWN, true);   // its text is painted below, wrapped
    }
    @Override public Dimension getPreferredSize() { FontMetrics m = getFontMetrics(getFont().deriveFont(Font.BOLD)); return new Dimension(m.stringWidth(getText()) + 22, 30); }   // room for the bold of the chosen one
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      int w = getWidth(), h = getHeight(), r = 10;
      java.awt.geom.Area a = new java.awt.geom.Area(new java.awt.geom.RoundRectangle2D.Double(0, 0, w - 1, h - 1, r, r));
      if (!leftEnd) a.add(new java.awt.geom.Area(new Rectangle(0, 0, r, h - 1)));
      if (!rightEnd) a.add(new java.awt.geom.Area(new Rectangle(w - 1 - r, 0, r, h - 1)));
      boolean sel = isSelected();
      g.setColor(!isEnabled() ? new Color(0xebe3cd) : sel ? on : getModel().isRollover() ? blend(FIELD, INK, 0.06) : FIELD); g.fill(a);
      g.setColor(new Color(0xb9a77c)); g.draw(a);
      g.setFont(getFont().deriveFont(sel ? Font.BOLD : Font.PLAIN));
      String t = getText();   // squeezed: smaller type, then two lines; never cut (core "Wrap, never truncate")
      g.setFont(TextFit.shrink(g, g.getFont(), t, w - 8, 9));
      FontMetrics m = g.getFontMetrics(); int n = TextFit.count(m, t, w - 8);
      if (n > 1) { g.setFont(TextFit.fitLines(g, g.getFont(), t, w - 8, Math.max(1, (h - 2) / m.getHeight()), 7)); m = g.getFontMetrics(); n = TextFit.count(m, t, w - 8); }
      if (n * m.getHeight() > h) TextFit.cut("browser segment", t);
      g.setColor(!isEnabled() ? new Color(0x9a8c6c) : sel ? Color.WHITE : INK);
      TextFit.draw(g, t, 4, (h - n * m.getHeight()) / 2.0 + m.getAscent(), w - 8, 0);
      g.dispose();
    }
  }
  /** A panel painted as a rounded block of colour, with an optional outline. */
  static class Rounded extends JPanel {
    final Color fill, edge; final int r;
    Rounded(LayoutManager l, Color fill, Color edge, int r) { super(l); this.fill = fill; this.edge = edge; this.r = r; setOpaque(false); }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setColor(fill); g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, r, r);
      if (edge != null) { g.setColor(edge); g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, r, r); }
      g.dispose();
    }
  }
  /** The scenario list's rows: the code small, the name, the year at the right; group headings in small capitals. */
  static final class RowRenderer implements javax.swing.tree.TreeCellRenderer {
    final JTree tree; final JPanel row = new JPanel(new BorderLayout(8, 0)); final JLabel code = new JLabel(), name = new JLabel(), year = new JLabel(), group = new JLabel();
    RowRenderer(JTree tree) {
      this.tree = tree; row.setBorder(new EmptyBorder(0, 6, 0, 8));
      code.setPreferredSize(new Dimension(44, 18)); row.add(code, BorderLayout.WEST); row.add(name); row.add(year, BorderLayout.EAST);
      group.setBorder(new EmptyBorder(8, 2, 2, 0));
    }
    public Component getTreeCellRendererComponent(JTree t, Object value, boolean sel, boolean exp, boolean leaf, int rowIx, boolean focus) {
      Object u = value instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) value).getUserObject() : value;
      if (!(u instanceof Item)) {
        int n = value instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) value).getChildCount() : 0;
        group.setText(String.valueOf(u).toUpperCase(Locale.ROOT) + (n > 0 ? " · " + n : ""));
        group.setFont(t.getFont().deriveFont(Font.BOLD, 11f)); group.setForeground(BROWN);
        return group;
      }
      Scenario s = ((Item) u).s; Locked lk = ((Item) u).l;
      if (lk != null) {
        code.setText(lk.code); name.setText("\uD83D\uDD12 " + lk.name + (lk.official ? "" : " \u270e")); year.setText(lk.year > 0 ? String.valueOf(lk.year) : "");
        code.setFont(t.getFont().deriveFont(11f)); year.setFont(code.getFont()); name.setFont(t.getFont().deriveFont(sel ? Font.BOLD : Font.ITALIC));
        row.setOpaque(sel); row.setBackground(PICK);
        Color fg = sel ? Color.WHITE : new Color(0x8a8070); name.setForeground(fg); code.setForeground(fg); year.setForeground(fg);
        int w = t.getParent() instanceof JViewport ? t.getParent().getWidth() : t.getWidth(); if (w < 100) w = 314;
        int x0 = (value instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) value).getLevel() : 2) * 20;
        row.setPreferredSize(new Dimension(Math.max(160, w - x0 - 2), 26));
        return row;
      }
      boolean early = notYet(s.code);   // a 12 days battle before its day: listed with a lock, greyed
      code.setText(s.code); name.setText((early ? "\uD83D\uDD12 " : "") + name(s) + (s.official ? "" : " ✎")); year.setText(s.year() > 0 ? String.valueOf(s.year()) : "");
      long when = ((Item) u).when;   // Recently played: today, yesterday, 3 days ago, or the date, at the row's right end
      if (when > 0) year.setText(ccue.ui.RecentlyPlayed.when(when, System.currentTimeMillis(), Locale.getDefault(), java.time.ZoneId.systemDefault(), I18n::t));
      code.setFont(t.getFont().deriveFont(11f)); year.setFont(code.getFont());
      name.setFont(t.getFont().deriveFont(sel ? Font.BOLD : early ? Font.ITALIC : Font.PLAIN));
      row.setOpaque(sel); row.setBackground(PICK);
      Color fg = sel ? Color.WHITE : early ? new Color(0x8a8070) : INK, small = sel ? new Color(0xdfe6f5) : BROWN;
      name.setForeground(fg); code.setForeground(small); year.setForeground(small);
      // the row runs to the list's right edge, so the years line up
      int w = t.getParent() instanceof JViewport ? t.getParent().getWidth() : t.getWidth(); if (w < 100) w = 314;
      int ind = 20; if (t.getUI() instanceof javax.swing.plaf.basic.BasicTreeUI) { javax.swing.plaf.basic.BasicTreeUI ui = (javax.swing.plaf.basic.BasicTreeUI) t.getUI(); ind = ui.getLeftChildIndent() + ui.getRightChildIndent(); }
      int x0 = (value instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) value).getLevel() : 2) * ind;   // no path bounds here: they ask this renderer again
      row.setPreferredSize(new Dimension(Math.max(160, w - x0 - 2), 26));
      return row;
    }
  }
  /** The two armies' Battle Notes as on the scenario pages of commandsandcolors.net (Mark, 8 Nov 2026): commander,
   *  Command cards, Tactician cards with the GMT deck (not with the base deck), who moves first, and the scenario's own
   *  army notes (Iron Will, Guerrilla Action, Mother Russia, Battalion Mass). */
  void showSides(Scenario s) {
    sideCards.removeAll(); sideCards.setOpaque(false);
    for (Side sd : new Side[] { Side.TOP, Side.BOTTOM }) {
      Color c0 = s.sideNation.get(sd) == null ? BROWN : BoardCanvas.nationColor(s.sideNation.get(sd));
      JPanel card = new Rounded(new BorderLayout(), PAPER, LINE, 10);
      card.setBorder(new CompoundBorder(new MatteBorder(4, 0, 0, 0, c0), new EmptyBorder(6, 10, 7, 10)));
      StringBuilder b = new StringBuilder("<html><b>").append(I18n.t("ui.notes.army", army(s, sd))).append("</b><span style='color:#3a3124'>");
      String cmd = s.commanders(sd); if (cmd != null) b.append("<br>• ").append(I18n.t("ui.notes.commander", cmd.replace('_', ' ')));
      b.append("<br>• ").append(I18n.t("ui.notes.cards", s.cards.getOrDefault(sd, 0)));
      int tc = s.tactician.getOrDefault(sd, 0); if (tc > 0 && gmtChosen()) b.append("<br>• ").append(I18n.t("ui.notes.tactician", tc));
      if (s.first == sd) b.append("<br>• <b>").append(I18n.t("ui.notes.moveFirst")).append("</b>");
      if (s.ironWill.containsKey(sd)) b.append("<br>• ").append(I18n.t(s.armies(sd).size() > 1 ? "ui.notes.ironWillPrussian" : "ui.notes.ironWill", s.ironWill.get(sd)));
      if (s.guerrilla.containsKey(sd)) b.append("<br>• ").append(I18n.t("ui.notes.guerrilla", s.guerrilla.get(sd)[0]));
      if (s.motherRussia.containsKey(sd)) b.append("<br>• ").append(I18n.t("ui.notes.motherRussia"));
      if (s.battalionMassNew(sd)) b.append("<br>• ").append(I18n.t("ui.notes.battalionMass"));   // new games (FIX_1111)
      b.append(BattleNotes.corpsHtml(s, sd, army(s, sd), gmtChosen()));   // a Grand Battle's Corps Commanders, as GMT's notes print them
      card.add(TextFit.wrapLabel(b.append("</span></html>").toString())); sideCards.add(card);   // every line shown, the card as tall as it needs (core "Wrap, never truncate")
    }
    sideCards.revalidate(); sideCards.repaint();
  }
  /** The battle's details, wrapped to the width of their pane (no sideways scrolling). */
  String detailsBody = "";
  void showDetails() {
    details.setText("<html><body>" + detailsBody + "</body></html>"); details.setCaretPosition(0);
  }
  /** The battle's heading above the battlefield, and its two sides as cards under it. */
  final JLabel heading = TextFit.wrapLabel("");   // a long name or collection wraps (core "Wrap, never truncate")
  final JPanel sideCards = new JPanel(new GridLayout(1, 2, 10, 0));
  JSplitPane mapSplit; JComponent mapArea, mapLower;
  /** The lines of the facts under the armies for the selected battle (Victory, winner, figures): fitMapSplit keeps them in sight. */
  int factLines = 3;
  /** The map's share of the middle column: as tall as the picture at the column's width needs, but never so tall that
   *  the two army cards and three lines of the battle's details lose their room (Mark, 12 Dec 2026). */
  void fitMapSplit() { if (mapSplit != null) ccue.ui.BrowserMapFit.fit(mapSplit); }

  /** A panel that takes any width but only the height it needs (in a vertical box). */
  static class Tight extends JPanel { Tight(LayoutManager l) { super(l); } @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); } }
  /** The width of the "your game" column on the right. */
  static final int EAST_W = 390;
  /** The right column's content: as wide as its scroll pane (so rows wrap), as tall as it needs. */
  static final class ScrollableColumn extends JPanel implements Scrollable {
    public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 16; }
    public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return r.height - 16; }
    public boolean getScrollableTracksViewportWidth() { return true; }
    public boolean getScrollableTracksViewportHeight() { return getParent() instanceof JViewport && getParent().getHeight() > getPreferredSize().height; }
  }
  /** A FlowLayout whose preferred height counts the lines it wraps onto (FlowLayout's own assumes one line). */
  static final class WrapLayout extends FlowLayout {
    WrapLayout(int align, int h, int v) { super(align, h, v); }
    @Override public Dimension preferredLayoutSize(Container t) { Dimension d = size(t, true); asked.put(t, d); return d; }
    /** The height each container was last given, worked out at the width it had then. */
    private final java.util.Map<Container, Dimension> asked = new java.util.WeakHashMap<>();
    /** The parent asks for the height before it sets the new width, so a row laid out narrow kept its narrow height
     *  (Mark, 23 Dec 2026: empty space under the browser's buttons after the window grew). Once laid out at its own
     *  width, ask again if the rows came out differently; settles at once, as the second answer is the same. */
    @Override public void layoutContainer(Container t) {
      super.layoutContainer(t);
      Dimension was = asked.get(t);
      if (was != null && !size(t, true).equals(was)) { asked.remove(t); SwingUtilities.invokeLater(() -> { t.invalidate(); if (t instanceof JComponent) ((JComponent) t).revalidate(); else t.validate(); }); }
    }
    @Override public Dimension minimumLayoutSize(Container t) { Dimension d = size(t, false); d.width -= getHgap() + 1; return d; }
    Dimension size(Container t, boolean pref) {
      synchronized (t.getTreeLock()) {
        int tw = t.getSize().width; Container c = t;
        while (tw == 0 && c.getParent() != null) { c = c.getParent(); tw = c.getSize().width; }
        if (tw == 0) tw = Integer.MAX_VALUE;
        Insets in = t.getInsets(); int max = tw - (in.left + in.right + getHgap() * 2);
        Dimension d = new Dimension(0, 0); int rw = 0, rh = 0;
        for (Component m : t.getComponents()) {
          if (!m.isVisible()) continue;
          Dimension md = pref ? m.getPreferredSize() : m.getMinimumSize();
          if (rw + md.width > max && rw > 0) { d.width = Math.max(d.width, rw); d.height += rh + getVgap(); rw = 0; rh = 0; }
          if (rw != 0) rw += getHgap();
          rw += md.width; rh = Math.max(rh, md.height);
        }
        d.width = Math.max(d.width, rw); d.height += rh;
        d.width += in.left + in.right + getHgap() * 2; d.height += in.top + in.bottom + getVgap() * 2;
        return d;
      }
    }
  }
  /** A titled group of rows. */
  static JPanel group(String title, JComponent... rows) {
    JPanel p = new Tight(null); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS)); p.setOpaque(true); p.setBackground(PAPER);
    p.setBorder(new CompoundBorder(new LineBorder(LINE, 1, true), new EmptyBorder(8, 8, 8, 8)));
    JLabel h = new JLabel(title.toUpperCase(Locale.ROOT)); h.setFont(h.getFont().deriveFont(Font.BOLD, 11f)); h.setForeground(BROWN); h.setBorder(new EmptyBorder(0, 6, 6, 0));
    h.setAlignmentX(0f); p.add(h);
    for (JComponent r : rows) { r.setAlignmentX(0f); p.add(r); p.add(Box.createVerticalStrut(2)); }
    return p;
  }

  boolean epicSelected;
  /** The scenario on show is fixed to the base deck (its choices are locked until another is chosen). */
  boolean fixedBase;
  /** Keep the dependent options in step: EPIC has no base deck; the GMT deck always plays Grand Battery; the per-card
   *  swaps show the face the card will take; the Tactician Short Supply only with the GMT deck. */
  boolean wasClassic, wasGmt;
  /** EPIC: 2 or 4 players (6 and 8, and Grand Battles, to come). */
  final JComboBox<String> playersChoice = new JComboBox<>(new String[] { I18n.t("ui.browser.players2"), I18n.t("ui.browser.players4"), I18n.t("ui.browser.players6"), I18n.t("ui.browser.players8") });
  /** EPIC 6 players: the section the Commander in Chief commands himself (Mark, 4 Nov 2026: chosen, Centre by default). */
  final JComboBox<String> cicSection = new JComboBox<>(new String[] { I18n.t("ui.panel.section.LEFT"), I18n.t("ui.panel.section.CENTER"), I18n.t("ui.panel.section.RIGHT") });
  final JLabel cicSectionLabel = new JLabel(I18n.t("ui.browser.cicSection"));
  JPanel playersRow;
  /** Multiplayer: the seat taken on the chosen side (Commander in Chief, sub-commander, or a section's commander). */
  final JComboBox<String> seatChoice = new JComboBox<>();
  final JLabel seatLabel = new JLabel(I18n.t("ui.browser.seat"));
  final List<String> seatCodes = new ArrayList<>(Collections.singletonList("CIC"));
  static String seatSuffix(String seat) { return "PRU".equals(seat) ? " Prussian Commander" : "SUB".equals(seat) ? " Corps Commander" : "L".equals(seat) ? " Left Corps Commander" : "C".equals(seat) ? " Centre Corps Commander" : " Right Corps Commander"; }
  boolean shownFlipped;
  /** The side chosen to play (French or Allies) in scenario s, or null (both sides, observer). */
  Side viewSide(Scenario s) {
    if (s == null) return null;
    boolean fr = sideButtons.containsKey(FRENCH) && sideButtons.get(FRENCH).isSelected(), al = sideButtons.containsKey(ALLIES) && sideButtons.get(ALLIES).isSelected();
    if (!fr && !al) return null;
    for (Side sd : Side.values()) if (s.sideNation.get(sd) == Nation.FRENCH) return fr ? sd : sd.other();
    return null;
  }
  /** The side at the bottom of the preview: the side chosen to play, else the French (Mark, 11 Nov 2026: the French view at
   *  the start of each session), else the scenario's bottom side; the other one when the view is swapped. */
  Side bottomSide(Scenario s) {
    Side b = viewSide(s);
    if (b == null) { Side fr = s.frenchSide(); b = fr != null ? fr : Side.BOTTOM; }
    return swapView ? b.other() : b;
  }
  /** The preview turned round: the side at the bottom is TOP. GMT's setup sheet always stays as printed (Mark, 12 Nov
   *  2026, Q131), whatever the side chosen or the swap. */
  boolean flipFor(Scenario s) { return view != 1 && bottomSide(s) == Side.TOP; }
  /** Mark, 4 Nov 2026: the chosen side's army at the bottom of the preview, and the section of the seat being chosen
   *  (6 and 8 players; the CIC's own at 6) shaded. */
  void seatView() {
    if (selected == null) return;
    if (flipFor(selected) != shownFlipped) preview.replaceImage(previewImage(selected));
    List<Board.Hex> sec = Collections.emptyList();
    Side vs = viewSide(selected);
    if (vs != null && seatChoice.isVisible() && previewGame != null) {
      String seat = seatCodes.get(Math.max(0, seatChoice.getSelectedIndex()));
      if ("CIC".equals(seat) && cicSection.isVisible()) seat = new String[] { "L", "C", "R" }[Math.max(0, cicSection.getSelectedIndex())];
      Board.Flank f = "L".equals(seat) ? Board.Flank.LEFT : "C".equals(seat) ? Board.Flank.CENTER : "R".equals(seat) ? Board.Flank.RIGHT : null;
      if (f != null) { sec = new ArrayList<>(); for (Board.Hex h : previewGame.board.allHexes()) if (previewGame.board.flanks(h, vs).contains(f)) sec.add(h); }
    }
    preview.section = sec; preview.repaint();
  }
  /** Against the computer (6 Nov 2026): Human player, Computer (Standard) or Computer (Stronger). Two-player games (Grand
   *  Battles too, from 11 Nov 2026), with French or Allies chosen for yourself. */
  final JComboBox<String> opponent = new JComboBox<>(new String[] { I18n.t("ui.browser.opponent.HUMAN"), I18n.t("ui.browser.opponent.BERNABOT") });   // one Bernabot (Mark, 11 Dec 2026)
  final JLabel opponentLabel = new JLabel(I18n.t("ui.browser.opponent"));
  JPanel opponentRow;
  /** Where (#352, Mark 14 Nov 2026): Here (solo, hot-seat or against the computer), Online (the game opened on the server
   *  in a room of its own) or By email. A choice of three, not an offline tickbox. */
  public static final String HERE = "HERE", ONLINE = "ONLINE", EMAIL = "EMAIL", OFFER = "OFFER";
  final Segment whereHere = new Segment(I18n.t("ui.where.HERE"), true, false, BROWN), whereOnline = new Segment(I18n.t("ui.where.ONLINE"), false, false, BROWN), whereEmail = new Segment(I18n.t("ui.where.EMAIL"), false, true, BROWN);
  JPanel whereRow;
  /** The Where chosen: HERE, ONLINE or EMAIL. */
  /** Confirmed rolls follow Where and the opponent until the player ticks or unticks them: on online against a person. */
  /** The confirmed-rolls defaults: online against a person (on), and solo (off); CCN 5.2 sets them from v5.1's Game
   *  Options, "Prompt to confirm my attack setups in online games" and "Prompt to confirm Solitaire attack setups". */
  public static boolean defaultConfirmOnline = true, defaultConfirmSolo = false;
  /** Light confirmations (the v4 profile, audit fix 5): with Confirmed rolls, the defender is asked only when he has a choice. */
  public static boolean defaultConfirmLight;
  /** CCN 5.2: set by the module. */
  public static boolean fiveTwo;
  void confirmRollsDefault() {
    if (confirmRollsSet) return;
    boolean computer = opponentAllowed() && sideChosen() && opponent.getSelectedIndex() > 0;
    JRadioButton solo = sideButtons.get(SOLO);
    // CCN 5.2 (Mark, 20 Nov 2026: "We need step-by-step - the players need to 'roll' the dice"): every game on this computer
    // against a person, solo or hot-seat, by the Solitaire preference (on by default)
    boolean here = !whereOnline.isSelected() && !whereEmail.isSelected() && !whereOffer.isSelected();
    boolean away = whereOnline.isSelected() || whereOffer.isSelected();   // (an offer is played real-time too)
    // the board game's pace (Quick setup play style, core v0.45.0): every roll is the player's to make, so Confirmed rolls
    // in every game, against the computer too (it confirms at once)
    if (GamePanel.extras ? GamePanel.tablePace() : !GamePanel.moderated) {   // the v4 ribbon (with or without its dice hints) or the board game's pace
    confirmRolls.setSelected(true); return; }
    if (fiveTwo) { confirmRolls.setSelected(!computer && (here ? defaultConfirmSolo : away && defaultConfirmOnline)); return; }
    confirmRolls.setSelected(!computer && (solo != null && solo.isSelected() ? defaultConfirmSolo : away && defaultConfirmOnline));
  }
  public String where() { return whereOnline.isSelected() ? ONLINE : whereEmail.isSelected() ? EMAIL : whereOffer.isSelected() && whereOffer.isEnabled() ? OFFER : HERE; }
  /** Where › Offer (Mark, 28 Dec 2026, "Build Offer and Join … for v4 generally"): can any place this player has (v4
   *  rooms, set by the module) take this battle? Null: no such place at all, the choice is not shown. */
  public static volatile java.util.function.Predicate<Scenario> offerable;
  final Segment whereOffer = new Segment(I18n.t("ui.where.OFFER"), true, true, BROWN);
  /** Under the Where row while Find an opponent is chosen: what it does (Mark, 28 Dec 2026). */
  final JLabel offerNote = new JLabel("<html><body style='width:300px'>" + I18n.t("ui.where.OFFERNote") + "</body></html>");
  /** The main button says what it does: Find an opponent… while that is chosen, else Start Game. */
  void startLabel() {
    boolean o = whereOffer.isSelected() && whereOffer.isEnabled() && whereOffer.isVisible();
    String want = I18n.t(o ? "ui.browser.startOffer" : startKey());
    if (!want.equals(start.getText())) start.setText(want);
    if (offerNote.isVisible() != o) { offerNote.setVisible(o); revalidate(); }
  }
  void offerView() {
    java.util.function.Predicate<Scenario> o = offerable;
    whereOffer.setVisible(o != null);
    if (o == null) return;
    boolean on = selected != null && !playsSolo() && o.test(selected);
    whereOffer.setEnabled(on);
    whereOffer.setToolTipText(Tip.wrap(I18n.t(on ? "ui.where.OFFERTip" : playsSolo() ? "ui.where.soloTip" : "ui.where.offerNoneTip")));
    if (!on && whereOffer.isSelected()) { whereOnline.setSelected(true); updateStart(); }
  }
  /** Every format: standard, EPIC and Grand Battles with 2 players (McGilchrist's two boards or GG's three sections; Mark,
   *  11 Nov 2026: GbPlan), and with 4, 6 or 8 the solo role (Mark, 18 Dec 2026): the player takes the seat chosen beside
   *  Players and the computer plays every other seat, a bot for each of his fellow commanders. */
  boolean opponentAllowed() { return computerOpponent; }
  /** Whether the computer opponent is offered (CCN 5.2: not, Mark 20 Nov 2026 "Bot will not be included but may be used
   *  for testing": -Dccnue.bots=true). Set by the module. */
  public static boolean computerOpponent = true;
  Set<String> taken = Collections.emptySet();
  boolean sideChosen() { for (String sd : new String[] { FRENCH, ALLIES, RANDOM }) { JRadioButton b = sideButtons.get(sd); if (b != null && b.isSelected()) return true; } return false; }
  /** Solo play (Mark, 12 Nov 2026): Standard, or Richard Borg's Power of Three (both sides played here; the standard
   *  battlefield and the base game's Command deck), or GMT's CDG Solo System (Mark, 29 Nov 2026: standard and EPIC
   *  battles for two, any deck; not yet Grand Battles). */
  final JComboBox<String> soloMode = new JComboBox<>(new String[] { I18n.t("ui.prefs.soloMode.STANDARD"), I18n.t("ui.prefs.soloMode.PO3"), I18n.t("ui.prefs.soloMode.CDG") });
  final JLabel soloModeLabel = new JLabel(I18n.t("ui.browser.solo"));
  JPanel soloRow;
  /** The solo card systems: the standard battlefield, EPIC with two players, and Grand Battles with eight seats (the CDG
   *  Solo System's La Grande Battles; Power of Three is for the standard battlefield only). */
  boolean soloAllowed() { JRadioButton b = sideButtons.get(SOLO); return b != null && b.isSelected() && (grandSelected ? playersChoice.getSelectedIndex() == 3 : !epicSelected || playersChoice.getSelectedIndex() == 0); }
  boolean po3Allowed() { return !epicSelected && deckChoice.getSelectedIndex() == 0; }
  void opponentView() {
    if (soloRow != null) { soloRow.setVisible(mode() == ccue.ui.PlayModes.Mode.SOLO); boolean on = soloAllowed(); soloMode.setEnabled(on); soloModeLabel.setEnabled(on); }
    if (opponentRow == null) return;
    opponentRow.setVisible(false);   // the tiles say who plays the other side (core PlayModes)
    boolean on = sideChosen() && fixedBot == null; opponent.setEnabled(on); opponentLabel.setEnabled(on);
    whereView();
    fairNoteView();
  }
  /** Where follows the players (Mark, 14 Nov 2026): solo or against the computer is played here, never online or by
   *  email; against a person it opens on the Players preference (Online unless changed), and Here is pass and play. */
  Boolean whereSolo;
  /** Start Game pressed again (a lock lifted after the player said which boxes they own). */
  public void pressStart() { if (start.isEnabled()) start.doClick(); }
  public boolean playsSolo() {
    JRadioButton s = sideButtons.get(SOLO);
    return (s != null && s.isSelected()) || (sideChosen() && opponentAllowed() && opponent.getSelectedIndex() != 0);
  }
  void whereView() {
    if (whereRow == null) return;
    boolean solo = playsSolo();
    whereOnline.setEnabled(!solo); whereEmail.setEnabled(!solo);
    whereHere.setText(I18n.t(solo ? "ui.where.HERE" : "ui.where.PASS"));
    whereHere.setToolTipText(Tip.wrap(I18n.t(solo ? "ui.where.HERETip" : "ui.where.PASSTip")));
    String off = solo ? Tip.wrap(I18n.t("ui.where.soloTip")) : null;
    whereOnline.setToolTipText(off != null ? off : Tip.wrap(I18n.t("ui.where.ONLINETip")));
    whereEmail.setToolTipText(off != null ? off : Tip.wrap(I18n.t("ui.where.EMAILTip")));
    offerView();
    if (whereSolo == null || whereSolo != solo) {   // a change between solo and a person: the default for it
      (solo || HERE.equals(defaultWhere) ? whereHere : EMAIL.equals(defaultWhere) ? whereEmail : whereOnline).setSelected(true);
      whereSolo = solo; updateStart();
    }
  }
  void playersChanged() {
    opponentView();
    int n = epicSelected ? 2 + 2 * playersChoice.getSelectedIndex() : 2;
    if (playersRow != null) playersRow.setVisible(epicSelected && mode() != ccue.ui.PlayModes.Mode.WATCH);
    marchSquare.setVisible(epicSelected);
    boolean eds = epicSelected && !(grandSelected && n <= 4);   // EPIC, and Grand Battles with Corps Commanders (not the 2/4-player variants)
    if (gbRow != null) { gbRow.setVisible(eds); gbSubs.setVisible(eds && ed1()); }
    cicSection.setVisible(n == 6); cicSectionLabel.setVisible(n == 6);
    historical.setVisible(n > 2);
    gbFormat.setVisible(grandSelected && n <= 4); gbFormatLabel.setVisible(grandSelected && n <= 4);
    String cicSec = new String[] { "L", "C", "R" }[Math.max(0, cicSection.getSelectedIndex())];
    seatCodes.clear(); seatCodes.add("CIC");
    if (n == 4) seatCodes.add("SUB");
    if (n >= 6) for (String x : new String[] { "L", "C", "R" }) if (n == 8 || !x.equals(cicSec)) seatCodes.add(x);
    if (n == 8 && prussianPlayer()) seatCodes.add("PRU");   // GX02: the fifth Allied player
    seatChoice.removeAllItems();
    for (String x : seatCodes) seatChoice.addItem(I18n.t("seat." + x));
    seatChoice.setVisible(n > 2); seatLabel.setVisible(n > 2);
    seatView();
    corpsHandBox();
    revalidate(); repaint();
  }
  /** The Community Corps Commander hand limit takes effect in 1st-edition Grand Battles with Corps Commanders (8 players). */
  void corpsHandBox() {
    int n = epicSelected ? 2 + 2 * playersChoice.getSelectedIndex() : 2;
    for (JCheckBox b : communityBoxes) if (Community.CORPS_HAND.equals(b.getActionCommand())) b.setEnabled(grandSelected && n == 8 && ed1());
  }
  /** GX02's option for a fifth Allied player is ticked, and the Allies (the march's side) are the side chosen or none is. */
  boolean prussianPlayer() {
    boolean on = false; for (JCheckBox b : scenBoxes) if ("FM_PRUSSIAN_PLAYER".equals(b.getActionCommand()) && b.isSelected()) on = true;
    if (!on || selected == null) return false;
    Side vs = viewSide(selected); return vs == null || vs == selected.flankSide;
  }
  /** The branch mark before a sub-option. */
  static JLabel sub() { JLabel l = new JLabel("\u2514"); l.setForeground(new Color(0x8c7a52)); l.setFont(l.getFont().deriveFont(Font.BOLD, 15f)); return l; }
  void deckChanged() {
    opponentView();   // Power of Three: the base deck only
    if (epicSelected && deckChoice.getSelectedIndex() == 0) deckChoice.setSelectedIndex(1);
    boolean gmt = gmtChosen();
    // the GMT deck: its rules, Grand Battery and Garrison all on and fixed; the base deck: the rules off to begin with,
    // Grand Battery and Garrison ticked under them, greyed out until the rules are ticked
    if (gmt) { gmtRules.setSelected(true); grandBattery.setSelected(true); garrison.setSelected(true); }
    else if (wasGmt) { gmtRules.setSelected(defaultGmtRules); grandBattery.setSelected(true); garrison.setSelected(true); }
    wasGmt = gmt;
    gmtRules.setEnabled(!gmt && !fixedBase); if (fixedBase) gmtRules.setSelected(false);
    grandBattery.setEnabled(!gmt && gmtRules.isSelected()); garrison.setEnabled(!gmt && gmtRules.isSelected());
    garOriginal.setEnabled(gmtRules.isSelected() && garrison.isSelected());
    touchMove.setEnabled(competitive.isSelected());
    manualStart.setEnabled(!competitive.isSelected());
    // only the cards in the chosen deck: the base deck's Short Supply Command card; the GMT deck's Tactician Short Supply
    // and Call Forward Reserves (Mark, 8 Nov 2026: shown with the green deck, not with the blue)
    // and only the faces that may be chosen: the designer's Short Supply faces are withdrawn for now (Mark, 23 Dec 2026;
    // Game.WITHDRAWN_FACES), so the base deck has no changed card and the Card faces list is not shown with it
    boolean[] inDeck = { !gmt, gmt, gmt };
    for (int i = 0; i < swaps.length; i++) if (swapTiles[i] != null) swapTiles[i].setVisible(inDeck[i] && Game.faceOffered(SWAPPABLE[i]));
    layoutSwaps();
    boolean anyFace = !shownSwaps().isEmpty();
    if (facesRow != null) { facesRow.setVisible(anyFace); facesInfoRow.setVisible(anyFace); }
    // Updated Design and Classic decide every changed card; Custom (Mark, 10 Nov 2026: a deck with two or more changed
    // cards) gives each a tick box, starting from the choice before it: all ticked after Updated Design, the first
    // (alphabetically) after Classic. Unticking the last one is Classic.
    int face = faceChoice.getSelectedIndex(); List<Integer> shown = shownSwaps();
    if (face == 2 && shown.size() < 2) { lastFace = 2; faceChoice.setSelectedIndex(0); return; }
    if (face != 2) for (JCheckBox c : swaps) c.setSelected(face == 0);
    else if (lastFace != 2) for (int i = 0; i < swaps.length; i++) swaps[i].setSelected(lastFace != 1 || !shown.isEmpty() && i == shown.get(0));
    lastFace = face;
    boolean classic = face == 1; wasClassic = classic;
    for (JCheckBox c : swaps) { c.setVisible(face == 2); c.setEnabled(face == 2); c.setToolTipText(Tip.wrap(I18n.t("ui.browser.swapTip"))); }
    faceInfo.setText("<html><div>" + I18n.t(classic ? "ui.browser.faces.classicInfo" : face == 2 ? "ui.browser.faces.customInfo" : "ui.browser.faces.updatedInfo") + "</div></html>");
    if (selected != null) showSides(selected);   // Tactician cards with the GMT deck only
    refreshThumbs();
  }

  /** Scenario view: 0 the painted battlefield (VASSAL), 1 GMT's setup sheet (Mark, 10 Nov 2026: the printed sheets'
   *  style, for the catalogue only), 2 the game pieces to set out. The view chosen in this VASSAL session (-1: none yet,
   *  the chooser opens on the default). */
  public static int view = -1;
  /** The view the chooser opens on: the player's preference, GMT unless changed (Mark, 11 Nov 2026). Like the Community
   *  tick, the chooser's switch changes the view for this session and leaves the default alone. */
  public static int defaultView = 1;
  /** A (new) default from the preferences: the next chooser opens on it. */
  public static void setDefaultView(int v) { if (v != defaultView) { defaultView = v; view = -1; listOn = false; } }
  /** Terrain only: the preview without its units and Leaders (either map view). A display preference too. */
  public static boolean terrainOnly;
  public static java.util.function.Consumer<Boolean> onTerrainOnly;
  /** The Game pieces list instead of the map (a button on the map, Mark, 11 Nov 2026), for this VASSAL session. */
  public static boolean listOn;
  /** The other side's view (Mark, 11 Nov 2026: "swap view (French/Other) - session start default always French view"):
   *  false shows the French army at the bottom (or the side chosen to play), true the other; for this VASSAL session. */
  public static boolean swapView;
  final JPanel previewCards = new JPanel(new CardLayout());
  final ScenarioPieces pieces = new ScenarioPieces();
  /** The list's zoom in, zoom out and fit, where the map's own are (Mark, 11 Nov 2026), shown with the list. */
  final JComponent listZoom = new JComponent() {
    { setOpaque(false); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mousePressed(java.awt.event.MouseEvent e) {   // on the press, as the map buttons
        if (!SwingUtilities.isLeftMouseButton(e)) return; ToolTipManager.sharedInstance().mouseExited(e);
        int i = e.getY() / 30; if (i == 0 && pieces.canZoomIn()) pieces.zoomBy(1.2); else if (i == 1 && pieces.canZoomOut()) pieces.zoomBy(1 / 1.2); else if (i == 2 && pieces.canFit()) pieces.fitZoom(); } }); }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      String[] t = { "+", "\u2212", "\u2922" }; g.setFont(new Font("SansSerif", Font.BOLD, 15));
      // a button that would do nothing is greyed (Mark, 12 Nov 2026): + at the largest zoom, − at the smallest, re-centre
      // when the list already fits the pane and is in view
      boolean[] on = { pieces.canZoomIn(), pieces.canZoomOut(), pieces.canFit() };
      for (int k = 0; k < 3; k++) {
        int y = k * 30; g.setColor(new Color(0xfbf8f0)); g.fillRoundRect(0, y, 28, 26, 7, 7);
        g.setColor(new Color(0x8c7a52)); g.drawRoundRect(0, y, 28, 26, 7, 7);
        g.setColor(on[k] ? new Color(0x2b2b2b) : new Color(0xbdb39c)); FontMetrics fm = g.getFontMetrics(); g.drawString(t[k], (28 - fm.stringWidth(t[k])) / 2, y + 19);
      }
      g.dispose();
    }
  };
  final ccue.ui.MapButtons mapButtons = mapButtons(false);
  final TourCardLayer cardLayer = new TourCardLayer();
  /**
   * A tour's card over everything in the pane, the map's buttons included (Mark, 22 Nov 2026: "this type of popup window
   * should be above all module windows/ pieces/buttons"); the player can drag it aside, and the next card of the tour
   * comes up where they left it. Only the card itself takes the mouse: the rest goes to the map below.
   */
  final class TourCardLayer extends JComponent {
    Point grab, from;
    TourCardLayer() {
      setOpaque(false);
      java.awt.event.MouseAdapter m = new java.awt.event.MouseAdapter() {
        @Override public void mousePressed(java.awt.event.MouseEvent e) { grab = e.getPoint(); from = preview.cardMove == null ? new Point() : new Point(preview.cardMove); }
        @Override public void mouseDragged(java.awt.event.MouseEvent e) {
          if (grab == null) return;
          preview.cardMove = new Point(from.x + e.getX() - grab.x, from.y + e.getY() - grab.y); repaint();
        }
        @Override public void mouseReleased(java.awt.event.MouseEvent e) {
          grab = null; Rectangle a = preview.cardAt(), b = preview.cardBounds();   // kept as shown: inside the pane
          if (a != null && b != null) preview.cardMove = new Point(a.x - b.x, a.y - b.y);
        }
      };
      addMouseListener(m); addMouseMotionListener(m);
      setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
    }
    Rectangle shown() {
      if (preview.card == null || !preview.isShowing() || listOn) return null;
      Rectangle r = preview.cardAt(); return r == null ? null : SwingUtilities.convertRectangle(preview, r, this);
    }
    @Override public boolean contains(int x, int y) { Rectangle r = shown(); return r != null && r.contains(x, y); }
    @Override protected void paintComponent(Graphics g0) {
      Rectangle cb = shown(); if (cb == null) return;
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.setColor(new Color(0, 0, 0, 60)); g.fillRect(cb.x + 3, cb.y + 3, cb.width, cb.height);   // a shadow: it lies over the map
      g.drawImage(scaled(preview.card, cb, g), cb.x, cb.y, cb.width, cb.height, null); g.setColor(new Color(0x8c7a52)); g.drawRect(cb.x - 1, cb.y - 1, cb.width + 1, cb.height + 1);
      g.dispose();
    }
  }
  /** The card at the screen's own pixel size, made smooth by halving steps (one bilinear step from a picture several times
   *  the size skips pixels and the small text breaks up); kept while the card and its size stay the same. */
  private BufferedImage scaledSrc, scaledIm;
  BufferedImage scaled(BufferedImage src, Rectangle cb, Graphics2D g) {
    double ds = Math.max(1, g.getTransform().getScaleX());
    int tw = Math.max(1, (int) Math.round(cb.width * ds)), th = Math.max(1, (int) Math.round(cb.height * ds));
    if (scaledSrc == src && scaledIm != null && scaledIm.getWidth() == tw && scaledIm.getHeight() == th) return scaledIm;
    BufferedImage cur = src;
    while (cur.getWidth() / 2 >= tw && cur.getHeight() / 2 >= th) cur = resize(cur, cur.getWidth() / 2, cur.getHeight() / 2);
    if (cur.getWidth() != tw || cur.getHeight() != th) cur = resize(cur, tw, th);
    scaledSrc = src; scaledIm = cur;
    return cur;
  }
  static BufferedImage resize(BufferedImage src, int w, int h) {
    BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    g.drawImage(src, 0, 0, w, h, null); g.dispose();
    return out;
  }
  /** The battle being chosen, in the battlefield's own window (#385, set-up): shown there while the chooser stays here. */
  FitImage bigPreview;
  /** The detached map's own buttons (the map's, less the Game pieces list and saving it) and the pane holding both. */
  ccue.ui.MapButtons winButtons;
  JPanel bigPane;
  void battleWindow() {
    if (!BattlefieldWindow.wanted() || !isShowing()) return;
    if (bigPreview == null) {
      bigPreview = new FitImage(); bigPreview.onToggle = this::toggleFigures;
      winButtons = mapButtons(true); bigPreview.onFollow = winButtons::repaint;
      bigPane = new JPanel(null) {   // as the chooser's map: the buttons over it at the right, under the zoom buttons
        @Override public void doLayout() { bigPreview.setBounds(0, 0, getWidth(), getHeight()); winButtons.setBounds(getWidth() - ccue.ui.MapButtons.W - 6, ccue.ui.MapButtons.TOP, ccue.ui.MapButtons.W, winButtons.height()); }
        @Override public boolean isOptimizedDrawingEnabled() { return false; }
      };
      bigPane.add(winButtons); bigPane.add(bigPreview);
      preview.mirror = bigPreview;
    }
    bigPreview.follow(preview, true);
    String n = selected == null ? "" : I18n.t("ui.battleWin.title", I18n.text().scenarioPart(selected, "name"));
    BattlefieldWindow.show(SwingUtilities.getWindowAncestor(this), bigPane, n, this::buttonsRepaint);
    BattlefieldWindow.swapKey(getRootPane(), SwingUtilities.getWindowAncestor(this));
    mapButtons.repaint();
  }
  void toggleBattlefield() {
    if (!BattlefieldWindow.allowed()) return;
    if (BattlefieldWindow.isOpen()) BattlefieldWindow.close(true);
    else { BattlefieldWindow.setWanted(true); battleWindow(); }
    buttonsRepaint();
  }
  /** Both sets of map buttons: the chooser's and the detached window's. */
  void buttonsRepaint() { mapButtons.repaint(); if (winButtons != null) winButtons.repaint(); }
  void setView(int v) {
    if (v == 2) { setList(true); return; }
    if (v == view && preview.sheet == (v == 1) && !listOn) return;
    view = v; preview.sheet = v == 1; listOn = false; Magnifier.hide();
    showPreview();
  }
  /** The view switched from the detached window: the chooser keeps its Game pieces list if it shows it. */
  void setViewDetached(int v) {
    if (v == view && preview.sheet == (v == 1)) return;
    view = v; preview.sheet = v == 1; Magnifier.hide();
    showPreview();
  }
  void setList(boolean on) { listOn = on; Magnifier.hide(); showPreview(); }
  void swap() { swapView = !swapView; Magnifier.hide(); if (selected != null) { preview.replaceImage(previewImage(selected)); seatView(); } buttonsRepaint(); }
  void setTerrainOnly(boolean t) {
    terrainOnly = t; Magnifier.hide();
    if (onTerrainOnly != null) onTerrainOnly.accept(t);
    showPreview();
  }
  /** The chosen view of the chosen scenario: its map (zoom and position kept) or its pieces. */
  void showPreview() {
    ((CardLayout) previewCards.getLayout()).show(previewCards, listOn ? "pieces" : "map");
    listZoom.setVisible(listOn);
    buttonsRepaint();
    if (selected == null) { preview.repaint(); return; }
    BufferedImage im = previewImage(selected);
    if (listOn) pieces.show(previewGame);
    if (!listOn || bigPreview != null && BattlefieldWindow.holds(bigPane)) preview.replaceImage(im);   // the detached map follows the switches made there under the list
  }
  /**
   * The map's switches (Mark, 11 Nov 2026: "the options above the scenario list that relate to the map would be better as
   * buttons below the existing map zoom/recentre buttons"): core MapButtons (from this class, core v0.157.0). The side
   * swap first, right under the zoom buttons, then the view, tilted or flat (not where the tilted battlefield is locked
   * off), Terrain only, the Game pieces list and saving it, and the battlefield in its own window (#385). The detached
   * window's set (Mark, 6 Dec 2026: "When a map is detached still allow all the relevant buttons ... inventory stuff
   * excluded") has no list and no saving, and acts on the map whatever the chooser shows.
   */
  ccue.ui.MapButtons mapButtons(boolean detached) {
    ccue.ui.MapButtons.Kind[] all = detached
        ? new ccue.ui.MapButtons.Kind[] { MB.SWAP, MB.VIEW, MB.TILT, MB.TERRAIN_ONLY, MB.WINDOW }
        : new ccue.ui.MapButtons.Kind[] { MB.SWAP, MB.VIEW, MB.TILT, MB.TERRAIN_ONLY, MB.LIST, MB.SAVE_LIST, MB.WINDOW };
    ccue.ui.MapButtons.Kind[] shown = java.util.Arrays.stream(all).filter(k -> k != MB.TILT || !ViewOptions.locked(ViewOptions.Opt.TILT))
        .filter(k -> k != MB.WINDOW || BattlefieldWindow.allowed()).toArray(ccue.ui.MapButtons.Kind[]::new);   // no battlefield window in v4's look
    return new ccue.ui.MapButtons(new ccue.ui.MapButtons.Host() {
      /** The Game pieces list as these buttons see it: never in the detached window, which always shows the map. */
      boolean listShown() { return listOn && !detached; }
      @Override public void press(ccue.ui.MapButtons.Kind k) {
        switch (k) {
          case VIEW: if (detached) setViewDetached(view == 1 ? 0 : 1); else setView(view == 1 ? 0 : 1); break;
          case TERRAIN_ONLY: if (!listShown()) setTerrainOnly(!terrainOnly); break;
          case LIST: setList(!listOn); break;
          case SWAP: if (!listShown() && view != 1) swap(); break;   // (the GMT sheet stays as printed, Q131)
          case SAVE_LIST: if (listOn && selected != null) ScenarioPieces.save(ScenarioBrowser.this, previewGame); break;
          case WINDOW: toggleBattlefield(); break;
          case TILT: if (!listShown() && view != 1) toggleTilt(); break;
          default:
        }
      }
      @Override public boolean enabled(ccue.ui.MapButtons.Kind k) {   // greyed where a press would do nothing (Mark, 12 Nov 2026)
        boolean l = listShown();
        if (l) return k != MB.TERRAIN_ONLY && k != MB.SWAP && k != MB.TILT;
        return k != MB.SAVE_LIST && !((k == MB.SWAP || k == MB.TILT) && view == 1) && !(k == MB.TILT && ViewOptions.heavyOff(ViewOptions.Opt.TILT)) && !(k == MB.TILT && !ViewOptions.tiltView());   // light graphics: no 3D view
      }
      @Override public boolean on(ccue.ui.MapButtons.Kind k) {
        boolean l = listShown();
        return k == MB.LIST && l || k == MB.TILT && previewTilt && !ViewOptions.heavyOff(ViewOptions.Opt.TILT) && view != 1 && !l;
      }
      @Override public String tip(ccue.ui.MapButtons.Kind k) {
        switch (k) {
          case VIEW: return I18n.t(view == 1 ? "ui.browser.btn.toVassal" : "ui.browser.btn.toGmt");
          case TERRAIN_ONLY: return I18n.t(terrainOnly ? "ui.browser.btn.showPieces" : "ui.browser.btn.terrainOnly");
          case LIST: return I18n.t(listOn ? "ui.browser.btn.listOff" : "ui.browser.btn.listOn");
          case SWAP: return I18n.t(view == 1 && !listShown() ? "ui.browser.btn.swapGmt" : "ui.browser.btn.swap");
          case SAVE_LIST: return I18n.t(listOn ? "ui.browser.btn.savePieces" : "ui.browser.btn.savePiecesOff");
          case WINDOW: return I18n.t(BattlefieldWindow.isOpen() ? "ui.battleWin.backTip" : "ui.battleWin.openTip");
          case TILT: if (ViewOptions.heavyOff(ViewOptions.Opt.TILT)) return ViewOptions.lightTip();
                     return I18n.t(view == 1 || listShown() ? "ui.browser.btn.tiltOff" : previewTilt ? "ui.browser.btn.flat" : "ui.browser.btn.tilt");
          default: return null;
        }
      }
      @Override public boolean sheetShown() { return view == 1; }
      @Override public boolean terrainOnly() { return terrainOnly; }
      @Override public boolean tilted() { return previewTilt; }
      @Override public boolean windowOpen() { return BattlefieldWindow.isOpen(); }
      @Override public BufferedImage vassalLogo() { return ScenarioBrowser.vassalLogo(); }
    }, shown);
  }
  /** (short for the map buttons' kinds) */
  interface MB { ccue.ui.MapButtons.Kind SWAP = ccue.ui.MapButtons.Kind.SWAP, VIEW = ccue.ui.MapButtons.Kind.VIEW, TILT = ccue.ui.MapButtons.Kind.TILT,
    TERRAIN_ONLY = ccue.ui.MapButtons.Kind.TERRAIN_ONLY, LIST = ccue.ui.MapButtons.Kind.LIST, SAVE_LIST = ccue.ui.MapButtons.Kind.SAVE_LIST, WINDOW = ccue.ui.MapButtons.Kind.WINDOW; }
  static BufferedImage vassalLogo;
  static boolean vassalLogoTried;
  /** VASSAL's own logo, from its engine (null in a build without it). */
  static BufferedImage vassalLogo() {
    if (!vassalLogoTried) { vassalLogoTried = true; try { java.net.URL u = ScenarioBrowser.class.getClassLoader().getResource("images/VASSAL-256x256.png"); if (u != null) vassalLogo = javax.imageio.ImageIO.read(u); } catch (Exception e) { vassalLogo = null; } }
    return vassalLogo;
  }
  /** The commandsandcolors.net page the logo button opens, or null (the button greyed). */
  String onlineUrl;
  /** The logo button for the scenario {@code code}: its page in the catalogue, else greyed. */
  void setOnline(String code) {
    String[] c = ccnue.engine.Scenario.catalogue(code);
    onlineUrl = c != null && c.length > 2 && !c[2].isEmpty() ? c[2] : null;
    online.setEnabled(onlineUrl != null);
  }
  /** Opens a web page in the player's browser, off the Swing thread; a failure shows the address to copy, never silent. */
  void openPage(String u) {
    new Thread(() -> {
      try { java.awt.Desktop.getDesktop().browse(new java.net.URI(u)); }
      catch (Exception ex) { SwingUtilities.invokeLater(() -> { JTextField f = new JTextField(u, 40); f.setEditable(false); JOptionPane.showMessageDialog(this, f, I18n.t("ui.notes.online"), JOptionPane.INFORMATION_MESSAGE); }); }
    }, "ccnue-scenario-page").start();
  }
  /** A small button with commandsandcolors.net's own logo (white on the screen's ink), not GMT's art. */
  static final class LogoButton extends JButton {
    LogoButton() {
      setContentAreaFilled(false); setFocusPainted(false); setBorderPainted(false); setOpaque(false);
      setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); setToolTipText(Tip.wrap(I18n.t("ui.notes.online")));
      getAccessibleContext().setAccessibleName(I18n.t("ui.notes.online"));
    }
    @Override public Dimension getPreferredSize() { return new Dimension(64, 34); }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      Color b = !isEnabled() ? new Color(0xb8ad94) : getModel().isPressed() ? INK.brighter() : getModel().isRollover() ? blend(INK, Color.WHITE, 0.12) : INK;
      g.setColor(b); g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
      BufferedImage im = Art.get("ccnnet_logo.png");
      if (im != null) {
        double k = Math.min((getWidth() - 12.0) / im.getWidth(), (getHeight() - 6.0) / im.getHeight());
        int w = (int) Math.round(im.getWidth() * k), h = (int) Math.round(im.getHeight() * k);
        g.drawImage(im, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
      } else { g.setColor(CREAM); g.setFont(getFont().deriveFont(Font.BOLD)); FontMetrics fm = g.getFontMetrics(); g.drawString("C&C.net", (getWidth() - fm.stringWidth("C&C.net")) / 2f, (getHeight() + fm.getAscent() - fm.getDescent()) / 2f); }
      g.dispose();
      if (!isEnabled()) ccue.ui.ReadableButton.mask(this, g0, 10);   // the greyed mask (core v0.210.0)
    }
  }
  /** Blocks or figures in the preview: the player's display setting to begin with; double-click the map to switch. */
  boolean previewFigures = ViewOptions.on(ViewOptions.Opt.FIGURES);
  /** The browser on screen now, if any (for the pre-game bar's Display, Mark 9 Dec 2026). */
  static java.lang.ref.WeakReference<ScenarioBrowser> latest = new java.lang.ref.WeakReference<>(null);
  /** The module tutorial (issue #136): the filters back to All and a battle chosen, so the tours under the preview work. */
  /** "browser.clear" for the lessons: the search box empty and every filter back on All. */
  void clearSignal() {
    if (search.getText().isEmpty() && formatFilter.getSelectedIndex() == 0 && lengthFilter.getSelectedIndex() == 0 && balanceFilter.getSelectedIndex() == 0 && ruleFilter.isEmpty()) Coach.signal("browser.clear");
  }
  public static void tutorialReset() {
    ScenarioBrowser b = latest.get(); if (b == null) return;
    if (b.tourStep >= 0) b.tour(-1);   // a tour still running ends (its buttons come back)
    if (!b.search.getText().isEmpty()) b.search.setText("");   // no search left over either
    boolean f = b.formatFilter.getSelectedIndex() != 0 || b.lengthFilter.getSelectedIndex() != 0 || b.balanceFilter.getSelectedIndex() != 0 || !b.ruleFilter.isEmpty();
    if (f) { b.formatFilter.setSelectedIndex(0); b.lengthFilter.setSelectedIndex(0); b.balanceFilter.setSelectedIndex(0); b.setRuleFilter("", false); b.rebuild(); }
    if (b.selected == null) {
      javax.swing.tree.TreeModel m = b.tree.getModel(); Object root = m.getRoot();
      for (int i = 0; i < m.getChildCount(root); i++) { Object g = m.getChild(root, i);
        for (int k = 0; k < m.getChildCount(g); k++) { Object leaf = m.getChild(g, k);
          Object u = leaf instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode) leaf).getUserObject() : null;
          if (u instanceof Item && ((Item) u).s != null) { TreePath p = new TreePath(((DefaultMutableTreeNode) leaf).getPath()); b.tree.expandPath(p.getParentPath()); b.tree.setSelectionPath(p); b.tree.scrollPathToVisible(p); return; } } }
    }
  }
  /** The look was changed off the battlefield (pieces, style): the browser's map is drawn again as now chosen. */
  public static void lookChanged() {
    ScenarioBrowser b = latest.get();
    if (b == null || !b.isShowing()) return;
    b.previewFigures = ViewOptions.on(ViewOptions.Opt.FIGURES);
    if (b.selected != null) b.preview.replaceImage(b.previewImage(b.selected));
    b.repaint();
  }
  void toggleFigures() { previewFigures = !previewFigures; if (selected != null) preview.replaceImage(previewImage(selected)); }
  /** The preview tilted, as from the player's chair with the blocks standing up (Mark, 25 Nov 2026: "Can this be a board
   *  view option for the scenario viewer as well"): the battlefield's own setting to begin with; the map's tilt button
   *  switches it. Not on GMT's setup sheet, which stays as printed. */
  boolean previewTilt = ViewOptions.on(ViewOptions.Opt.TILT) && !ViewOptions.locked(ViewOptions.Opt.TILT);
  void toggleTilt() { if (ViewOptions.heavyOff(ViewOptions.Opt.TILT)) { previewTilt = false; return; } previewTilt = !previewTilt; Magnifier.hide(); if (selected != null) preview.replaceImage(previewImage(selected)); buttonsRepaint(); }
  /** The opening position, with the army variants ticked (they change units on the map, e.g. Russian Suvorov). */
  /** A scenario's battlefield with none of its pieces (Terrain only); the full game if it cannot be set out bare. */
  static Game bare(Scenario sc, Set<String> variants, Game full) {
    try { sc.units.clear(); sc.leaders.clear(); sc.honors.clear(); Game g = new Game(sc); g.applyVariants(variants); return g; }
    catch (RuntimeException e) { return full; }
  }
  /** The options a game begun now would have, with the boxes as they stand: every rules stamp of a new game and the
   *  options ticked. The browser shows the battle read with these (Scenario.copyFor), so an option's own rule, objective
   *  or terrain is shown only while its box is ticked (Mark, 29 Dec 2026, after Crossing the Douro: the formal Victory
   *  Banner option's rule stood in the special rules and the tour with the box unticked). */
  Set<String> inPlayOptions() { return new TreeSet<>(Game.startAction(chosenOptions()).args); }
  Scenario inPlay(Scenario s) { return s.condOptions.isEmpty() ? s : s.copyFor(inPlayOptions()); }
  /** A box that changes what the battle reads was ticked or unticked: the map, the tours and the rules follow it. */
  void optionChanged() {
    if (selected == null) return;
    if (tourStep >= 0) tour(-1);
    preview.replaceImage(previewImage(selected)); pieces.show(previewGame); describe(selected);
  }
  /** The setup sheet's width in pixels: its codes and names stay sharp when zoomed in. */
  static final int SHEET_W = 2400;
  BufferedImage previewImage(Scenario s) {
    Set<String> v = new TreeSet<>(); for (String o : chosenOptions()) if (Types.ARMY_VARIANTS.contains(o)) v.add(o);
    Set<String> inPlay = inPlayOptions();   // the battle as the boxes ticked would play it, not with every option's lines
    Game full = new Game(s.copyFor(inPlay)); full.applyVariants(v);
    previewGame = full;
    boolean flip = flipFor(s); shownFlipped = flip;
    // Terrain only: the same battlefield with no units or Leaders on it (the tours and battle notes keep the full game)
    Game g = terrainOnly ? bare(s.copyFor(inPlay), v, full) : full;
    Set<String> has = new TreeSet<>(s.condOptions); has.retainAll(inPlay);
    String key = s.source + "|" + v + "|" + terrainOnly + "|" + has;
    if (view == 1) {   // GMT's setup sheet, the way the sheet is printed (its own frame round the same hexes: the hover cards and tours find them on it)
      preview.probe = SetupSheet.probe(g, SHEET_W, flip); preview.probeFigures = previewFigures;
      return previews.computeIfAbsent(key + "|sheet|" + flip, k -> SetupSheet.render(g, SHEET_W, flip));
    }
    boolean tilt = previewTilt && !ViewOptions.heavyOff(ViewOptions.Opt.TILT);   // light graphics: flat
    preview.probe = BoardCanvas.probe(g, 1800, flip, tilt); preview.probeFigures = previewFigures;
    return previews.computeIfAbsent(key + "|" + previewFigures + "|" + flip + "|" + tilt + "|" + ViewOptions.pieces() + ViewOptions.v5Number() + ViewOptions.v5Code(), k -> {
      boolean was = ViewOptions.on(ViewOptions.Opt.FIGURES);
      ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, previewFigures);   // drawn as chosen here; the player's own setting is left as it was
      try { return BoardCanvas.preview(g, 1800, flip, tilt); } finally { ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, was); }
    });
  }
  String tourHtml = "";
  /** Wrap the tour text to the room left of its buttons (CSS widths and font metrics differ by platform: measure and shrink). */
  void wrapTour() {
    int avail = (tourBar.getWidth() > 0 ? tourBar.getWidth() : Math.max(600, preview.getWidth())) - 64, w = Math.max(220, avail);   // the bar has the full width (its buttons are below)
    tourText.setPreferredSize(null);
    for (int i = 0; i < 4; i++) {
      tourText.setText("<html><div style='width:" + w + "px'>" + tourHtml + "</div></html>");
      int over = tourText.getPreferredSize().width - Math.max(220, avail);
      if (over <= 0 || w <= 220) break;
      w = Math.max(220, w - over - 4);
    }
    if (tourStep >= 0 && tourTextH > 0) { Dimension d = tourText.getPreferredSize(); if (d.height < tourTextH) tourText.setPreferredSize(new Dimension(d.width, tourTextH)); }   // the tour's tallest step
    tourText.split(tourP2div);   // a two-phase step: where its second part begins
  }
  /** The tour text's height for the whole tour (its tallest step), so the battlefield keeps its size (Mark, 20 Nov 2026). */
  int tourTextH;
  /** Next: from a two-phase step's first phase to its second, else the next step. */
  /** Next: the second part of a two-phase step, else the next step; after the last step it ends the tour (Mark, 12 Nov
   *  2026: "Next should close off the tour once it's done the last type"). */
  void tourNextStep() { if (tourPhases.phase() < 2) tourPhases.toPhase2(); else tour(tourStep + 1); }
  /** A tour started from its button: Next takes the keyboard focus and, when the tour was started with the mouse, the
   *  pointer moves onto it (Mark, 12 Nov 2026: "make sure the cursor is presented on next"). */
  void startTour(int mode, java.awt.event.ActionEvent e) {
    tourMode = mode; tour(0);
    boolean mouse = e != null && (e.getModifiers() & java.awt.event.ActionEvent.MOUSE_EVENT_MASK) != 0 || (e != null && java.awt.MouseInfo.getPointerInfo() != null && e.getSource() instanceof Component && isUnderPointer((Component) e.getSource()));
    SwingUtilities.invokeLater(() -> SwingUtilities.invokeLater(() -> {
      if (!tourNext.isShowing()) return;
      tourNext.requestFocusInWindow();
      if (!mouse || GraphicsEnvironment.isHeadless()) return;
      try { Point p = tourNext.getLocationOnScreen(); new Robot().mouseMove(p.x + tourNext.getWidth() / 2, p.y + tourNext.getHeight() / 2); } catch (Exception ex) { /* no pointer control here: the focus is enough */ }
    }));
  }
  static boolean isUnderPointer(Component c) {
    try { Point m = java.awt.MouseInfo.getPointerInfo().getLocation(); Point o = c.getLocationOnScreen(); return new Rectangle(o.x, o.y, c.getWidth(), c.getHeight()).contains(m); } catch (Exception ex) { return false; }
  }
  boolean hasLeaders() { if (previewGame == null) return true; for (ccnue.engine.Piece p : previewGame.pieces()) if (p.isLeader() && !p.gone) return true; return false; }
  /** The tour's name in its bar ("Units 2/7:"). */
  String tourName() {
    switch (tourMode) {
      case Tour.TUTORIAL: return I18n.t("ui.tour.modeTutorial");
      case Tour.UNITS: return I18n.t("ui.browser.tours.units");
      case Tour.LEADERS: return I18n.t("ui.browser.tours.leaders");
      case Tour.TERRAIN: return I18n.t("ui.browser.tours.terrain");
      default: return I18n.t("ui.browser.tours.objectives");
    }
  }
  /** The steps of the tour on show: in the chooser the Tutorial ends with the battle itself; the unit, Leader and terrain
   *  tours have their own buttons (Mark, 12 Nov 2026: tutorial decoupled from the tours). */
  List<String[]> tourSteps() {
    if (previewGame == null) return Collections.emptyList();
    List<String[]> l = new ArrayList<>(Tour.steps(previewGame, tourMode));
    l.removeIf(st -> "OFFER".equals(st[0]));
    return l;
  }
  /** Show tour step i (or end the tour with -1): its text under the battlefield, its hexes lit on it. */
  int tourMode = Tour.NORMAL;
  void tour(int i) {
    List<String[]> steps = tourSteps();
    tourStep = i < 0 || i >= steps.size() ? -1 : i;
    tourBar.setVisible(tourStep >= 0);
    boolean on = tourStep >= 0;
    tourButton.setVisible(!on); tutorialButton.setVisible(!on); unitsTour.setVisible(!on); terrainTour.setVisible(!on); leadersTour.setVisible(!on && hasLeaders());
    tourBack.setVisible(on); tourNext.setVisible(on); tourClose.setVisible(on);
    if (on && (tourBack.isFocusOwner() || tourButton.isFocusOwner() || tutorialButton.isFocusOwner() || !tourNext.isEnabled())) SwingUtilities.invokeLater(() -> (tourNext.isEnabled() ? tourNext : tourClose).requestFocusInWindow());
    if (tourStep < 0) { tourPhases.stop(); tourP2div = ""; tourText.splitY = -1; preview.lit = Collections.emptyList(); preview.litSpec = null; preview.card = null; preview.cardMove = null; preview.reserveW = 0; reserveFor = null; tourTextH = 0; tourText.setPreferredSize(null); preview.repaint(); revalidate(); return; }
    String[] st = steps.get(tourStep);
    { String key = tourMode + ":" + System.identityHashCode(previewGame) + ":" + steps.size();   // the cards' room, once a tour
      if (!key.equals(reserveFor)) {
        reserveFor = key; int r = 0; for (String[] x : steps) if (x.length > 3 && !x[2].isEmpty()) r = Math.max(r, cardWidth(Board.parse(x[2]), Tour.card(x))); preview.reserveW = r;
        // and the tour text's height: the tallest step's, so the battlefield above it does not change size either
        tourTextH = 0; int th = 0; String keepP2 = tourP2div;
        for (int k = 0; k < steps.size(); k++) {
          String[] x = steps.get(k); String q2 = Tour.phase2(x); boolean cardStep = x.length > 3 && !x[2].isEmpty();
          tourHtml = I18n.t("ui.browser.tours.step", tourName(), k + 1, steps.size(), cardStep ? x[3] : x[1] + (q2 == null ? "" : "<div>" + q2 + "</div>"));
          tourP2div = ""; wrapTour(); th = Math.max(th, tourText.getPreferredSize().height);
        }
        tourP2div = keepP2; tourTextH = th;
      } }
    String p2 = Tour.phase2(st);   // a two-phase step (never one with a card)
    tourPhases.show(tourMode + ":" + tourStep + ":" + st[0] + ":" + System.identityHashCode(previewGame), p2 != null);
    preview.card = st.length > 3 && !st[2].isEmpty() ? cardImage(Board.parse(st[2]), Tour.card(st)) : null;
    cardLayer.repaint();
    // a unit or terrain step: the details are on the card beside the battlefield, the bar keeps the short text (Mark, 5 Nov 2026)
    tourHtml = I18n.t("ui.browser.tours.step", tourName(), tourStep + 1, steps.size(), preview.card != null ? st[3] : st[1] + (tourP2div = p2 == null ? "" : "<div>" + p2 + "</div>")); wrapTour();
    tourBack.setEnabled(tourStep > 0); tourNext.setEnabled(true);   // on the last step, Next ends the tour
    preview.lit = Tour.hexes(previewGame, steps.get(tourStep)[0]); preview.litSpec = steps.get(tourStep)[0]; preview.phases = tourPhases;
    { int k = Tour.pieceStep(preview.litSpec); preview.litKind = k == 0 && tourMode == Tour.LEADERS ? 2 : k; }
    preview.repaint(); tourBar.revalidate(); revalidate();
  }
  /** The tour's keys while it shows (it runs before any game, so they clash with nothing): Right / Page Down next,
   *  Left / Page Up back, Escape ends it. Not while typing in the search box. */
  private final KeyEventDispatcher tourKeys = e -> {
    if (tourStep < 0 || e.getID() != java.awt.event.KeyEvent.KEY_PRESSED || !isShowing()) return false;
    Window w = SwingUtilities.getWindowAncestor(this);
    if (w == null || !w.isFocused()) return false;
    Component f = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
    if (f instanceof javax.swing.text.JTextComponent) return false;
    switch (e.getKeyCode()) {
      case java.awt.event.KeyEvent.VK_RIGHT: case java.awt.event.KeyEvent.VK_PAGE_DOWN: tourNextStep(); return true;
      case java.awt.event.KeyEvent.VK_LEFT: case java.awt.event.KeyEvent.VK_PAGE_UP: if (tourBack.isEnabled()) tour(tourStep - 1); return true;
      case java.awt.event.KeyEvent.VK_ESCAPE: tour(-1); return true;
      default: return false;
    }
  };
  @Override public void addNotify() { super.addNotify(); KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(tourKeys); }
  @Override public void removeNotify() { KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(tourKeys); super.removeNotify(); }
  /** A hex's hover card (as on the battlefield) drawn to a picture, for the tour; null if there is nothing to show. */
  BufferedImage cardImage(Board.Hex h) { return cardImage(h, ""); }
  /** The tour whose cards' room is kept (see FitImage.reserveW). */
  String reserveFor;
  /** A card's width as drawn beside the battlefield, without drawing it (0: no card). */
  int cardWidth(Board.Hex h, String kind) {
    if (preview.probe == null || h == null) return 0;
    JComponent c;
    boolean was = ViewOptions.on(ViewOptions.Opt.FIGURES); ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, previewFigures);
    try { c = preview.probe.typeCard(h, kind); } finally { ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, was); }
    return c == null ? 0 : Math.max(0, c.getPreferredSize().width);
  }
  /** As above, the card of one kind of piece only ("U", "L", "T": Tour.card). */
  BufferedImage cardImage(Board.Hex h, String kind) {
    if (preview.probe == null || h == null) return null;
    JComponent c;
    boolean was = ViewOptions.on(ViewOptions.Opt.FIGURES); ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, previewFigures);
    try { c = preview.probe.typeCard(h, kind); } finally { ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, was); }
    if (c == null) return null;
    Dimension d = c.getPreferredSize(); if (d.width <= 0 || d.height <= 0) return null;
    c.setSize(d); Standalone.layout(c);
    // drawn at CARD_RES times the size, so it stays sharp on a Retina screen and when enlarged to fill the gap
    int res = FitImage.CARD_RES;
    BufferedImage im = new BufferedImage(d.width * res, d.height * res, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = im.createGraphics(); g.scale(res, res);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    c.printAll(g); g.dispose();
    return im;
  }
  /** A variant ticked or cleared: the same battlefield, redrawn (zoom and position kept). */
  void variantsChanged() { if (selected != null) showPreview(); }

  /** A 12 days scenario that has not opened for this player (Mark, 20 Dec 2026, issue #137: "all should be viewable
   *  in the browser"): its catalogue name and date, its day; it can be looked at, not started. */
  static final class Locked {
    final String code, name, date; final int year, day; final boolean official;
    /** Its heading, armies and rule types from ccnue/alpha-digest.txt ({@link AlphaDigest}), so the filters and every
     *  grouping find it as they find an open battle; null in a module without the digest. */
    final Scenario meta;
    Locked(String code, String name, String date, int year, int day, boolean official, Scenario meta) { this.code = code; this.name = name; this.date = date; this.year = year; this.day = day; this.official = official; this.meta = meta; }
  }
  /** The armies of a locked battle's heading-only scenario (it has no units to count). */
  static final Map<Scenario, EnumMap<Side, List<Types.Nation>>> ARMIES = Collections.synchronizedMap(new WeakHashMap<>());
  static List<Types.Nation> armies(Scenario s, Side sd) { EnumMap<Side, List<Types.Nation>> a = ARMIES.get(s); return a != null && a.containsKey(sd) ? a.get(sd) : s.armies(sd); }
  static Side frenchSide(Scenario s) { for (Side sd : Side.values()) if (armies(s, sd).contains(Types.Nation.FRENCH)) return sd; return null; }
  static Map<String, AlphaDigest.Entry> digests() {
    try (java.io.InputStream in = Scenario.loader.apply("ccnue/alpha-digest.txt")) {
      return AlphaDigest.read(in == null ? null : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
    } catch (Exception e) { return new HashMap<>(); }
  }
  final List<Locked> locked = new ArrayList<>();
  /** The tour buttons' row (hidden while a locked battle is shown). */
  JPanel ob;
  /** A 12 days battle not open yet: its name, date and the day it opens on the preview; nothing to start or tour. */
  void selectLocked(Locked lk) {
    selected = null; if (tourStep >= 0) tour(-1); ob.setVisible(false); setOnline(lk.code);
    // nothing on the card answers the pointer (Mark, 20 Dec 2026: "let's also not have mouseover working through the
    // green screen"): no hover cards of the battle shown before, no map buttons
    preview.probe = null; preview.hoverHex = null; previewGame = null; Magnifier.hide(); mapButtons.setVisible(false);
    if (listOn) { listOn = false; listZoom.setVisible(false); }
    int w = Math.max(640, preview.getWidth()), h = Math.max(400, preview.getHeight());
    // drawn at twice the size (the preview fits it to the pane), so its lettering stays sharp on a scaled screen
    BufferedImage im = new BufferedImage(w * 2, h * 2, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); g.scale(2, 2);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setPaint(new GradientPaint(0, 0, new Color(0x1f5130), 0, h, new Color(0x0f2d1a))); g.fillRect(0, 0, w, h);
    g.setColor(new Color(0xd8b25a)); g.setStroke(new BasicStroke(3f)); g.drawRect(12, 12, w - 24, h - 24);
    String day = DAY_DATES.containsKey(lk.day) ? I18n.t("ui.browser.dayN", lk.day, DAY_DATES.get(lk.day)) : I18n.t("ui.browser.dayN", lk.day, "");
    // the basic card (Mark, 20 Dec 2026: "search will work and basic display, for the full range, use the active
    // scenarios"): with its heading from the digest, the armies, the format and banners, and the box
    Scenario m = lk.meta; String armies = "", kind = "", box = "";
    if (m != null) {
      Side fr = frenchSide(m);
      armies = fr != null ? armyList(armies(m, fr.other())) + I18n.t("ui.browser.versus") + armyList(armies(m, fr)) : armyList(armies(m, Side.TOP)) + I18n.t("ui.browser.versus") + armyList(armies(m, Side.BOTTOM));
      String[] fk = { "", "ui.browser.fmt.standard", "ui.browser.fmt.epic", "ui.browser.fmt.grand" };
      kind = I18n.t(fk[format(m)]) + (m.banners > 0 ? "  ·  " + I18n.t("ui.browser.victory", m.banners).replaceAll("<[^>]+>", "").replaceFirst("^[^:：]*[:：]\\s*", "") : "");
      box = m.collection;
    }
    String[] lines = { "\uD83D\uDD12", lk.name, lk.date, armies, kind, box, I18n.t("ui.browser.lockedOpens", day) };
    float[] size = { 48f, 30f, 18f, 19f, 17f, 16f, 20f }; Color cream = new Color(0xf3ecd6);
    Color[] col = { cream, new Color(0xf3d77a), cream, cream, cream, new Color(0xd8c89c), new Color(0xf3d77a) };
    int y = h / 2 - (m != null ? 150 : 90);
    for (int i = 0; i < lines.length; i++) {
      if (lines[i] == null || lines[i].isEmpty()) continue;
      g.setFont(new Font(Font.SERIF, i == 1 ? Font.BOLD : i == 5 ? Font.ITALIC : Font.PLAIN, (int) size[i])); g.setColor(col[i]);
      FontMetrics fm = g.getFontMetrics(); int tw = fm.stringWidth(lines[i]); y += fm.getHeight() + (i == 6 ? 14 : 0);
      g.drawString(lines[i], (w - tw) / 2, y);
    }
    g.dispose();
    preview.setImage(im);
    heading.setText("<html><span style='font-size:17pt'><b>\uD83D\uDD12 " + esc(lk.name) + "</b></span>" + (lk.date.isEmpty() ? "" : " &nbsp;" + esc(lk.date))
        + "<br><span style='color:#5a4c33'>" + esc(day) + " · " + I18n.t(lk.official ? "ui.browser.official" : "ui.browser.fanMade") + "</span></html>");
    heading.setToolTipText(lk.name);
    StringBuilder rules = new StringBuilder();
    if (m != null) for (String k : RuleTypes.of(m)) rules.append(rules.length() == 0 ? "" : ", ").append(esc(RuleTypes.label(k)));
    detailsBody = esc(lockedText(lk.day)) + (rules.length() == 0 ? "" : "<br><br>" + rules);
    showDetails();
    ((CardLayout) previewCards.getLayout()).show(previewCards, "map");
    sideCards.removeAll(); sideCards.revalidate(); sideCards.repaint();
    updateStart();
  }
  static String esc(String x) { return x == null ? "" : x.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
  static final class Item {
    final Scenario s; final Locked l; Item(Scenario s) { this(s, null, null, null); } Item(Locked l) { this.s = null; this.l = l; this.round = null; this.t = null; this.r = null; }
    /** A battle listed under a tournament, with its round ("Round 5"). */
    final String round; final Schedule t; final Schedule.Round r;
    /** Under Recently played: when it was last started (ms), shown at the row's right end; else 0. */
    long when;
    Item(Scenario s, String round, Schedule t, Schedule.Round r) { this.s = s; this.l = null; this.round = round; this.t = t; this.r = r; }
    String code() { return s != null ? s.code : l.code; }
    /** The scenario its filters and grouping read: the battle, or a locked one's heading. */
    Scenario scen() { return s != null ? s : l.meta; }
    @Override public String toString() { if (l != null) return l.code + " – " + l.name + (l.year > 0 ? " (" + l.year + ")" : ""); return (s.code.isEmpty() ? "" : s.code + " – ") + (round == null ? "" : round + " · ") + name(s) + (s.year() > 0 ? " (" + s.year() + ")" : "") + (s.official ? "" : " ✎"); }
  }

  void rebuild() {
    String q = fold(search.getText().trim().toLowerCase(Locale.ROOT));
    // the groups to open: those open now, or those of the last visit this session; at the first visit, none
    // (Mark, 10 Nov 2026: the list starts with its groups closed); while searching, all, so the matches show
    Set<String> keepOpen = tree.getModel() != null && tree.getModel().getRoot() instanceof DefaultMutableTreeNode && !restoring ? openGroups() : SESSION_TREE != null ? SESSION_TREE : Collections.<String>emptySet();
    String keepCode = selected != null && !restoring ? selected.code : SESSION_SCENARIO;
    DefaultMutableTreeNode root = new DefaultMutableTreeNode(I18n.t("ui.browser.scenarios"));
    Map<String, DefaultMutableTreeNode> groups = new LinkedHashMap<>();
    DefaultMutableTreeNode first = null, firstAny = null;
    int by = groupBy.getSelectedIndex();
    if (by == byRecent()) { rebuildRecent(q, keepCode); return; }
    if (by == BY_TOURN && tournOn()) { rebuildTournaments(q); return; }
    // the 12 days battles not yet open to this player go through the same search, filters and grouping, by their
    // heading from ccnue/alpha-digest.txt (Mark, 20 Dec 2026: "other scenarios are not listing in filters eg.. Epic")
    List<Item> items = new ArrayList<>();
    for (Scenario s : all) items.add(new Item(s));
    for (Locked lk : locked) if (lk.meta != null) items.add(new Item(lk));
    List<String> order = new ArrayList<>(DAYS.keySet());
    items.sort(Comparator.comparing((Item i) -> groupKey(i.scen(), by)).thenComparing(i -> by == 2 ? i.scen().date : by == 4 ? String.format("%03d", order.indexOf(i.code())) : i.code()));
    for (Item it : items) {
      Scenario s = it.scen();
      String hay = hay(s) + (it.l == null ? "" : (" " + it.l.name + " " + it.l.date).toLowerCase(Locale.ROOT));
      if (!q.isEmpty() && !fold(hay).contains(q)) continue;
      if (!passesFilters(s)) continue;
      DefaultMutableTreeNode g = groups.computeIfAbsent(groupKey(s, by), k -> { DefaultMutableTreeNode n = new DefaultMutableTreeNode(groupLabel(k, by)); root.add(n); return n; });
      DefaultMutableTreeNode leaf = new DefaultMutableTreeNode(it);
      g.add(leaf);
      if (first == null && it.s != null) first = leaf;
      if (firstAny == null) firstAny = leaf;
    }
    if (first == null) first = firstAny;   // only locked battles match: the first of them is shown
    // a module without the digest: the 12 days not yet open listed in their days (only with the day grouping and no
    // other filter)
    if (by == 4 && formatFilter.getSelectedIndex() == 0 && lengthFilter.getSelectedIndex() == 0 && balanceFilter.getSelectedIndex() == 0 && ruleFilter.isEmpty()) {
      for (Locked lk : locked) {
        if (lk.meta != null) continue;
        if (!q.isEmpty() && !(lk.code + " " + lk.name + " " + lk.date).toLowerCase(Locale.ROOT).contains(q)) continue;
        String k = String.format("%02d", lk.day);
        DefaultMutableTreeNode g = groups.computeIfAbsent(k, x -> new DefaultMutableTreeNode(groupLabel(x, by)));
        int at = g.getChildCount();
        for (int i = 0; i < g.getChildCount(); i++) { Object u = ((DefaultMutableTreeNode) g.getChildAt(i)).getUserObject();
          if (u instanceof Item && order.indexOf(((Item) u).code()) > order.indexOf(lk.code)) { at = i; break; } }
        g.insert(new DefaultMutableTreeNode(new Item(lk)), at);
      }
      root.removeAllChildren();   // the days in their order (a day with only locked battles was added last)
      List<String> keys = new ArrayList<>(groups.keySet()); Collections.sort(keys);
      for (String k : keys) root.add(groups.get(k));
    }
    tree.setModel(new DefaultTreeModel(root));
    DefaultMutableTreeNode pick = first;
    for (int i = 0; i < root.getChildCount(); i++) {
      DefaultMutableTreeNode g = (DefaultMutableTreeNode) root.getChildAt(i);
      if (!q.isEmpty() || !ruleFilter.isEmpty() || keepOpen.contains(String.valueOf(g.getUserObject()))) tree.expandPath(new TreePath(g.getPath()));
      for (int k = 0; k < g.getChildCount(); k++) { Object u = ((DefaultMutableTreeNode) g.getChildAt(k)).getUserObject(); if (keepCode != null && u instanceof Item && keepCode.equals(((Item) u).code())) pick = (DefaultMutableTreeNode) g.getChildAt(k); }
    }
    if (pick != null) { tree.setExpandsSelectedPaths(false); tree.setSelectionPath(new TreePath(pick.getPath())); tree.setExpandsSelectedPaths(true); }
    else { selected = null; preview.setImage(null); details.setText("<html>" + I18n.t("ui.browser.noMatch") + "</html>"); updateStart(); }
  }

  /** The browser's filters other than the grouping and the search: community, format, length, balance, rules. */
  boolean passesFilters(Scenario s) {
    if (!s.official && !fanToo.isSelected()) return false;
    if (formatFilter.getSelectedIndex() > 0 && format(s) != formatFilter.getSelectedIndex()) return false;
    if (lengthFilter.getSelectedIndex() > 0 && length(s) != lengthFilter.getSelectedIndex()) return false;
    if (balanceFilter.getSelectedIndex() > 0 && ccnue.engine.Balance.of(s).ordinal() + 1 != balanceFilter.getSelectedIndex()) return false;
    return RuleTypes.matches(s, ruleFilter);
  }
  /** The words a search looks in. */
  String hay(Scenario s) {
    String[] c = s.catalogue();   // commandsandcolors.net: author, box, category, armies, special-rule tags, title
    return (s.code + " " + s.name + " " + name(s) + " " + s.date + " " + date(s) + " " + s.commander.values() + " " + (s.relieved.isEmpty() ? "" : s.commanders(Side.TOP) + " " + s.commanders(Side.BOTTOM) + " ") + s.collection + " " + s.campaign + " " + s.designer + " " + s.sideName.values()
        + (c == null ? "" : " " + c[1] + " " + c[8] + " " + c[9] + " " + c[10] + " " + c[11] + " " + c[12] + " " + c[14] + " " + c[16]) + " " + String.join(" ", s.specialRules)).toLowerCase(Locale.ROOT);
  }
  /** Every filter but the grouping, by scenario code, with the search box as it is (Recently played; core RecentlyPlayed.check). */
  public boolean passesCode(String code) {
    Scenario s = byCode(code); if (s == null || notYet(code)) return false;
    String q = fold(search.getText().trim().toLowerCase(Locale.ROOT));
    return passesFilters(s) && (q.isEmpty() || fold(hay(s)).contains(q));
  }
  Scenario byCode(String code) { for (Scenario x : all) if (x.code.equals(code)) return x; return null; }
  /** The scenario codes the list shows now, top to bottom (browser checks). */
  public List<String> shownCodes() {
    List<String> out = new ArrayList<>(); DefaultMutableTreeNode root = (DefaultMutableTreeNode) tree.getModel().getRoot();
    for (Enumeration<?> e = root.preorderEnumeration(); e.hasMoreElements(); ) { Object u = ((DefaultMutableTreeNode) e.nextElement()).getUserObject(); if (u instanceof Item) out.add(((Item) u).code()); }
    return out;
  }
  /** Recently played (core RecentlyPlayed, v0.262.0; Mark, 2 Jan 2027): the last 20 different scenarios started, newest
   *  first, under one heading, the other filters narrowing them; each row ends with when it was last started. */
  void rebuildRecent(String q, String keepCode) {
    DefaultMutableTreeNode root = new DefaultMutableTreeNode(I18n.t("ui.browser.scenarios")), rn = null, first = null, pick = null;
    for (String code : recent.shown(this::passesCode)) {
      Scenario s = byCode(code); if (s == null) continue;
      if (rn == null) { rn = new DefaultMutableTreeNode(I18n.t("ui.recent.group")); root.add(rn); }
      Item it = new Item(s); it.when = recent.lastPlayed(code);
      DefaultMutableTreeNode leaf = new DefaultMutableTreeNode(it); rn.add(leaf);
      if (first == null) first = leaf;
      if (code.equals(keepCode)) pick = leaf;
    }
    tree.setModel(new DefaultTreeModel(root));
    if (rn != null) tree.expandPath(new TreePath(rn.getPath()));
    if (pick == null) pick = first;
    if (pick != null) { tree.setExpandsSelectedPaths(false); tree.setSelectionPath(new TreePath(pick.getPath())); tree.setExpandsSelectedPaths(true); }
    else { selected = null; preview.setImage(null); details.setText("<html>" + I18n.t("ui.browser.noMatch") + "</html>"); updateStart(); }
  }

  /**
   * By tournament (core standard, Mark 30 Dec 2026): each tournament a heading with a twisty, its rounds' battles in
   * round order; a battle may come up in several tournaments and rounds, and keeps its own place under the other
   * groupings. Opens at the player's current round when nothing is chosen.
   */
  void rebuildTournaments(String q) {
    DefaultMutableTreeNode root = new DefaultMutableTreeNode(I18n.t("ui.browser.scenarios"));
    DefaultMutableTreeNode first = null, keep = null, opening = null;
    for (Schedule t : Tournaments.schedules()) {
      DefaultMutableTreeNode tn = null;
      Schedule.Round cr = tournBar.currentRound(t); String cur = cr == null ? null : cr.id;
      for (Schedule.Round r : t.rounds) {
        Scenario s = null; for (Scenario x : all) if (x.code.equals(r.scenario)) s = x;
        if (s == null) continue;
        String round = tournBar.roundLabel(r.id);
        String hay = (round + " " + s.code + " " + s.name + " " + name(s) + " " + t.name + " " + t.id).toLowerCase(Locale.ROOT);
        if (!q.isEmpty() && !fold(hay).contains(q)) continue;
        if (tn == null) { tn = new DefaultMutableTreeNode(tournBar.heading(t)); root.add(tn); }
        DefaultMutableTreeNode leaf = new DefaultMutableTreeNode(new Item(s, round, t, r));
        tn.add(leaf);
        if (first == null) first = leaf;
        if (tournItem != null && keep == null && tournItem.t.id.equals(t.id) && tournItem.r.id.equals(r.id)) keep = leaf;
        if (opening == null && r.id.equals(cur)) opening = leaf;
      }
    }
    tree.setModel(new DefaultTreeModel(root));
    for (int i = 0; i < root.getChildCount(); i++) tree.expandPath(new TreePath(((DefaultMutableTreeNode) root.getChildAt(i)).getPath()));
    DefaultMutableTreeNode pick = keep != null ? keep : opening != null ? opening : first;
    if (pick != null) { tree.setSelectionPath(new TreePath(pick.getPath())); tree.scrollPathToVisible(new TreePath(pick.getPath())); tournAuto = keep == null && opening == null; }
    else { selected = null; tournItem = null; tournBar.show(null, null, null, null); preview.setImage(null); details.setText("<html>" + I18n.t("ui.browser.noMatch") + "</html>"); updateStart(); }
  }

  /** New scenario…: from an empty battlefield, or a copy of the scenario chosen in the list. */
  void newScenario() {
    if (onNewScenario == null) return;
    if (selected == null) { onNewScenario.accept(null); return; }
    Object[] opts = { I18n.t("ui.browser.newBlank"), I18n.t("ui.browser.newCopy", name(selected)) };
    int k = JOptionPane.showOptionDialog(this, I18n.t("ui.browser.newFrom"), I18n.t("ui.browser.newScenario"), JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[1]);
    if (k < 0) return;
    onNewScenario.accept(k == 0 ? null : selected.source);
  }
  /** Sort/group key for a scenario under the chosen grouping. */
  static String groupKey(Scenario s, int by) {
    switch (by) {
      case 1: return s.campaign.isEmpty() ? "~" : s.campaign;
      case 2: return s.year() == 0 ? "~" : String.valueOf(s.year());
      case 4: { Integer d = DAYS.get(s.code); return d == null ? "~" : String.format("%02d", d); }
      case 3: {   // French v the Allies' armies (main army first); with no French, the two sides alphabetically
        Side fr = frenchSide(s);
        if (fr != null) return "0|" + armyList(armies(s, fr)) + I18n.t("ui.browser.versus") + armyList(armies(s, fr.other()));
        List<String> a = new ArrayList<>(); for (Side sd : Side.values()) a.add(armyList(armies(s, sd))); Collections.sort(a);
        return "1|" + String.join(I18n.t("ui.browser.versus"), a);
      }
      default:
        if (!s.official && ccnue.engine.ScenarioWriter.COLLECTION.equals(s.collection)) return "2" + I18n.t("ui.browser.myScenarios");   // the player's own (Save scenario), last
        return s.official ? "0" + s.collection : "1" + (s.designer.isEmpty() ? I18n.t("ui.browser.other") : s.designer);   // GMT boxes first, then designers
    }
  }
  static String armyList(List<Types.Nation> l) {
    List<String> n = new ArrayList<>(); for (Types.Nation x : l) n.add(I18n.text().rawOr("nation." + x.name(), x.name()));
    return String.join(" & ", n);
  }
  static String groupLabel(String k, int by) {
    if (by == 0) return k.startsWith("0") ? k.substring(1) : k.startsWith("2") ? "★ " + k.substring(1) : "✎ " + k.substring(1);
    if (by == 3 && k.length() > 2 && k.charAt(1) == '|') return k.substring(2);
    if (by == 4 && !k.equals("~")) { int d = parse(k); String date = DAY_DATES.getOrDefault(d, "");
      return d == 0 ? I18n.t("ui.browser.day0", date) : d == 12 ? I18n.t("ui.browser.day12", date) : I18n.t("ui.browser.dayN", d, date); }
    return k.equals("~") ? I18n.t("ui.browser.other") : k;
  }

  static int parse(String x) { try { return Integer.parseInt(x.trim()); } catch (Exception e) { return 0; } }
  // ---------------------------------------------------------------- How do you want to play? (core PlayModes)
  /** The set-up column asks one question first and shows only what its answer needs (Mark, 30 Dec 2026, from Ancients:
   *  "I do prefer Ancients approach to selecting player and scenario configuration", then "Tiles plus box picture"). The
   *  controls under it are the ones Napoleonics always had: a tile sets them (side, opponent) and shows its rows, and the
   *  tile shown is always read back from them, so the Players preference, a 12 Days battle fixed against Bernabotte, a
   *  tournament's side and a seat taken at the table all show as the right tile. */
  ccue.ui.PlayModes modes;
  private JPanel playersGroup;
  JPanel sidesRow, seatRow, compRow, touchRow, confirmRow, hiddenRow, manualRow;
  final JPanel boxPanel = new JPanel(new BorderLayout(0, 4));
  boolean modeBusy;
  ccue.ui.PlayModes.Mode mode() { return modes == null || modes.mode() == null ? readMode() : modes.mode(); }
  /** The mode the controls say: Observer = Watch, both sides = Solo, a side against Bernabotte = Against the computer. */
  ccue.ui.PlayModes.Mode readMode() {
    JRadioButton s = sideButtons.get(SOLO), o = sideButtons.get(OBSERVER);
    if (o != null && o.isSelected()) return ccue.ui.PlayModes.Mode.WATCH;
    if (s != null && s.isSelected()) return ccue.ui.PlayModes.Mode.SOLO;
    if (opponentAllowed() && opponent.getSelectedIndex() > 0) return ccue.ui.PlayModes.Mode.COMPUTER;
    return ccue.ui.PlayModes.Mode.TWO;
  }
  /** A tile pressed: set the controls it stands for, then show its rows. */
  void setMode(ccue.ui.PlayModes.Mode m) {
    modeBusy = true;
    try {
      switch (m) {
        case COMPUTER: case TWO: {
          if (!sideChosen()) for (String sd : new String[] { FRENCH, ALLIES, RANDOM }) { JRadioButton b = sideButtons.get(sd); if (b != null && b.isEnabled()) { b.doClick(); break; } }
          int want = m == ccue.ui.PlayModes.Mode.COMPUTER ? 1 : 0;
          if (opponent.getItemCount() > want && opponent.getSelectedIndex() != want) opponent.setSelectedIndex(want);
          break;
        }
        case SOLO: { JRadioButton b = sideButtons.get(SOLO); if (b != null && b.isEnabled() && !b.isSelected()) b.doClick(); break; }
        case WATCH: { JRadioButton b = sideButtons.get(OBSERVER); if (b != null && b.isEnabled() && !b.isSelected()) b.doClick(); break; }
      }
    } finally { modeBusy = false; }
    modeSync(); opponentView();
    Coach.signal("browser.mode");
  }
  /** The tile read back from the controls, each tile offered or greyed with its reason, and only that tile's rows shown. */
  void modeSync() {
    if (modes == null || modeBusy) return;
    ccue.ui.PlayModes.Mode m = readMode();
    modes.select(m);
    JRadioButton fr = sideButtons.get(FRENCH), al = sideButtons.get(ALLIES), rnd = sideButtons.get(RANDOM), so = sideButtons.get(SOLO), ob = sideButtons.get(OBSERVER);
    boolean anySide = fr != null && fr.isEnabled() || al != null && al.isEnabled() || rnd != null && rnd.isEnabled();
    String locked = fixedBot != null ? I18n.t("ui.browser.fixedBot") : null;
    modes.offer(ccue.ui.PlayModes.Mode.COMPUTER, anySide, I18n.t("ui.browser.taken"));
    modes.offer(ccue.ui.PlayModes.Mode.TWO, anySide && fixedBot == null, locked != null ? locked : I18n.t("ui.browser.taken"));
    modes.offer(ccue.ui.PlayModes.Mode.SOLO, so != null && so.isEnabled(), locked != null ? locked : tipText(so));
    modes.offer(ccue.ui.PlayModes.Mode.WATCH, ob != null && ob.isEnabled(), locked != null ? locked : tipText(ob));
    boolean two = m == ccue.ui.PlayModes.Mode.TWO, watch = m == ccue.ui.PlayModes.Mode.WATCH;
    if (sidesRow != null) sidesRow.setVisible(m == ccue.ui.PlayModes.Mode.COMPUTER || two);
    if (soloRow != null) soloRow.setVisible(m == ccue.ui.PlayModes.Mode.SOLO);
    if (whereRow != null) whereRow.setVisible(two);
    if (compRow != null) { compRow.setVisible(two); touchRow.setVisible(two); hiddenRow.setVisible(two); confirmRow.setVisible(two || m == ccue.ui.PlayModes.Mode.SOLO); manualRow.setVisible(!watch); }
    if (playersRow != null) playersRow.setVisible(epicSelected && !watch);
    if (seatRow != null) seatRow.setVisible(!watch);
    if (playersGroup != null) playersGroup.setVisible(!watch);   // an observer has nothing to set here
    revalidate(); repaint();
  }
  static String tipText(JComponent c) { String t = c == null ? null : c.getToolTipText(); return t == null ? null : t.replaceAll("<[^>]*>", " ").trim(); }
  /** The GMT box an official battle comes from, opening its page at GMT (as Ancients; Mark, 30 Dec 2026: "I also like
   *  CCA's putting the box in place where the scenario comes from (for official ones)"); nothing for a Community battle
   *  or in a build without the covers (the Guest). */
  void showBox(Scenario s) {
    boxPanel.removeAll();
    int i = s == null || !s.official ? -1 : s.box();
    java.util.List<ccue.ui.Boxes.Box> all = i < 0 ? null : GmtBoxes.all();
    if (all != null && i < all.size() && all.get(i).cover != null) {
      ccue.ui.Boxes.Box b = all.get(i);
      // the cover alone: the line above the map already names the box (its hover says what a click opens)
      boxPanel.add(ccue.ui.Boxes.coverLabel(b, 110, I18n.t("ui.box.open", GmtBoxes.title(i))), BorderLayout.NORTH);
    }
    boxPanel.revalidate(); boxPanel.repaint();
  }

  void select(Scenario s) {
    selected = s; offerView(); updateStart(); if (ob != null && !ob.isVisible()) ob.setVisible(true);
    if (tourStep >= 0) tour(-1);
    // Mark, 12 Nov 2026: "when opening a scenario in the browser, always reset the view to GMT, blocks showing": each
    // scenario opens on GMT's setup sheet with its pieces on it, drawn as blocks, whatever the last one was left on
    view = 1; preview.sheet = true; listOn = false; terrainOnly = false; previewFigures = false; Magnifier.hide();
    listZoom.setVisible(false); mapButtons.setVisible(true); mapButtons.repaint();
    setOnline(s.code);
    // a scenario fixed to the base (blue) deck (Mark, 8 Nov 2026: GG00 The Lost Battle): that deck, no GMT expansion rules,
    // no Community options; any other scenario brings the defaults back
    if (s.baseDeckOnly) {
      deckChoice.setSelectedIndex(0); deckChoice.setEnabled(false);
      gmtRules.setSelected(false); fixedBase = true;
    } else if (fixedBase) {
      fixedBase = false; deckChoice.setEnabled(true);
      deckChoice.setSelectedIndex(startDeck()); gmtRules.setSelected(defaultGmtRules);
      grandBattery.setSelected(true); garrison.setSelected(true); faceChoice.setSelectedIndex(Math.max(0, Math.min(1, defaultFaces)));
    }
    fixedBotView(s);
    boolean epic = s.cols >= 20;   // EPIC / Grand Battles: the GMT deck (and so Grand Battery) is always in play
    if (epic && deckChoice.getSelectedIndex() == 0) deckChoice.setSelectedIndex(1);
    grandSelected = s.cols >= 26;   // Grand Battles: eight players (one may hot-seat several)
    if (grandSelected && !epicSelected) playersChoice.setSelectedIndex(3);   // Grand Battles: 8 players unless chosen otherwise
    epicSelected = epic;
    int kind = !epic ? 0 : grandSelected ? 2 : 1;
    if (kind != 0 && kind != editionFor) {   // moving to EPIC or to Grand Battles: that format's edition and squares to begin with
      editionFor = kind;
      int ed = Math.max(0, Math.min(1, kind == 2 ? defaultEditionGrand : defaultEditionEpic));
      if (edition.getSelectedIndex() != ed) edition.setSelectedIndex(ed);
      marchSquare.setSelected(ed1() || (kind == 2 ? defaultSquaresGrand : defaultSquaresEpic));
    }
    deckChanged(); playersChanged();
    if (scenRow != null) {   // the scenario's own optional rules
      scenRow.removeAll(); scenRow.add(new JLabel("  ")); scenSubs.removeAll(); scenSubs.add(new JLabel("  ")); scenBoxes.clear();
      // an option named after another (IT6_TUCK after IT6) is its sub-option: on the row below, under a branch mark, without
      // the parent's name, and greyed out while the parent is off, so the Rules box fits a 13" screen (Mark's benchmark)
      Map<String, JCheckBox> byKey = new HashMap<>();
      for (String k : s.scenOptions) {
        if (Community.SCENARIO_OPTIONS.contains(k)) continue;   // with the Community rules (below)
        String parent = null; for (String q : s.scenOptions) if (!q.equals(k) && k.startsWith(q + "_")) parent = q;
        String label = I18n.t(Overrides.optKey(k));
        if (parent != null) { String t = label.replaceFirst("^[^:\uFF1A]*[:\uFF1A]\\s*", ""); if (!t.isEmpty() && !t.equals(label)) label = Character.toUpperCase(t.charAt(0)) + t.substring(1); }
        JCheckBox b = new JCheckBox(label, false); b.setActionCommand(k); b.setOpaque(false);
        String tip = Overrides.optKey(k) + ".tip"; if (I18n.has(tip)) b.setToolTipText(Tip.wrap(I18n.t(tip)));
        scenBoxes.add(b); byKey.put(k, b);
        if ("FM_PRUSSIAN_PLAYER".equals(k)) b.addActionListener(e -> playersChanged());   // the Prussian seat comes and goes
        b.addActionListener(e -> { if (b.isSelected()) Coach.signal("browser.opt." + k); });   // the lessons (e.g. browser.opt.IT6)
        if (s.condOptions.contains(k)) b.addActionListener(e -> optionChanged());   // its own lines come and go
        if (parent == null) scenRow.add(b);
        else {
          JCheckBox pb = byKey.get(parent); scenSubs.add(sub()); scenSubs.add(b);
          if (pb != null) { b.setEnabled(false); pb.addActionListener(e -> { b.setEnabled(pb.isSelected()); if (!pb.isSelected()) b.setSelected(false); }); }
        }
      }
      scenRow.setVisible(!scenBoxes.isEmpty()); scenSubs.setVisible(scenSubs.getComponentCount() > 1); scenRow.revalidate(); scenSubs.revalidate();
    }
    // offered when the battle has units the variant changes, on either side and as possible reinforcements too, not only
    // when it is a side's own army (Mark, 22 Nov 2026: E603's Allies are Austrian but half their units are Russian, and
    // Suvorov was not offered; Suvorov changes Russian Line, Light and Militia Infantry, and otherwise does nothing)
    // each battle starts with the variants off (Mark, 21 Dec 2026: the variants "should be off by default")
    lateWar.setSelected(false); suvorov.setSelected(false);
    lateWar.setEnabled(s.fields(Types.Nation.SPANISH, LATE_WAR_TYPES));
    suvorov.setEnabled(s.fields(Types.Nation.RUSSIAN, SUVOROV_TYPES));
    communityBoxes.clear(); communityList.removeAll();
    List<String> comm = new ArrayList<>();
    if (!s.baseDeckOnly) for (String k : Community.OPTIONS) if (Community.applies(s, k)) comm.add(k);
    if (!s.baseDeckOnly) for (String k : s.scenOptions) if (Community.SCENARIO_OPTIONS.contains(k)) comm.add(k);
    for (String k : comm) {
      JCheckBox b = new JCheckBox(I18n.t(Overrides.optKey(k))); b.setActionCommand(k); b.setOpaque(false);
      String tip = Overrides.optKey(k) + ".tip"; if (I18n.has(tip)) b.setToolTipText(Tip.wrap(I18n.t(tip)));
      b.addActionListener(e -> { communityLabel(); if (b.isSelected()) Coach.signal("browser.opt." + k); });
      if (s.condOptions.contains(k)) b.addActionListener(e -> optionChanged());
      communityBoxes.add(b); communityList.add(b);
    }
    // the army variants that apply to this battle, at the foot of the list
    if (s.baseDeckOnly) { lateWar.setEnabled(false); suvorov.setEnabled(false); }
    for (JCheckBox v : new JCheckBox[] { lateWar, suvorov }) { if (!v.isEnabled()) v.setSelected(false); if (v.isEnabled()) communityList.add(v); }
    if (communityList.getComponentCount() > 0) {   // the rules themselves, not only each box's hover (Mark, 22 Dec 2026)
      JButton read = new Flat(I18n.t("ui.crules.readAll")); read.setToolTipText(Tip.wrap(I18n.t("ui.crules.readAllTip")));
      read.setName("ui.crules.readAll");
      read.addActionListener(e -> { communityPopup.setVisible(false); List<CommunityRules.RuleSet> l = CommunityRules.listed(s); CommunityRules.show(this, l, CommunityRules.options(s), l.isEmpty() ? null : l.get(0).id, s); });
      communityList.add(Box.createVerticalStrut(4)); communityList.add(read);
    }
    corpsHandBox();
    communityButton.setVisible(communityList.getComponentCount() > 0); communityLabel();
    preview.setImage(previewImage(s)); SwingUtilities.invokeLater(this::fitMapSplit); battleWindow(); pieces.show(previewGame); ((CardLayout) previewCards.getLayout()).show(previewCards, listOn ? "pieces" : "map"); seatView();
    leadersTour.setVisible(tourStep < 0 && hasLeaders());   // a battlefield with no Leaders has no Leaders tour
    heading.setText("<html><span style='font-size:17pt'><b>" + name(s) + "</b></span>" + (s.date.isEmpty() ? "" : " &nbsp;" + date(s))
        + "<br><span style='color:#5a4c33'>" + s.collection + (s.campaign.isEmpty() ? "" : " · " + s.campaign) + (s.designer.isEmpty() ? "" : " · " + s.designer)
        + " · " + I18n.t(s.official ? "ui.browser.official" : "ui.browser.fanMade") + "</span></html>");
    heading.setToolTipText(name(s) + " · " + s.collection);
    heading.setBorder(new EmptyBorder(0, 2, 6, 0));
    describe(s);
  }
  /** The selected battle's details: its sides, its special rules as the boxes ticked play them, its history. */
  void describe(Scenario full) {
    Scenario s = inPlay(full);
    showSides(s);
    StringBuilder sb = new StringBuilder();
    sb.append(I18n.t("ui.browser.victory", s.banners)).append("<br>");
    String[] c = s.catalogue();
    factLines = 1 + (c == null ? 0 : (c[16].isEmpty() ? 0 : 1) + (parse(c[3]) > 0 ? (c[6].isEmpty() ? 2 : 3) : 0));
    if (c != null) {
      if (!c[16].isEmpty()) sb.append("Drawn".equals(c[16]) ? I18n.t("ui.browser.historicalDrawn") : I18n.t("ui.browser.historicalWinner", c[16])).append("<br>");
      int games = parse(c[3]);
      if (games > 0) sb.append("<font color='#5a4a2a'>").append(I18n.t("ui.browser.ccnStats", games, army(s, Side.TOP), c[4], army(s, Side.BOTTOM), c[5]))
          .append(c[6].isEmpty() ? "" : "<br>" + I18n.t("ui.browser.avgVp", army(s, Side.TOP), c[6], army(s, Side.BOTTOM), c[7]))
          .append("<br>").append(I18n.t("ui.browser.balLine", balanceName(ccnue.engine.Balance.of(s)))).append("</font><br>");
    }
    // commandsandcolors.net's special-rule tags: each at the end of the rule it covers, the rest in the lead-in (RuleTags)
    List<List<String>> tags = RuleTags.place(s);
    if (!s.specialRules.isEmpty() || !tags.get(0).isEmpty()) {
      sb.append(I18n.t("ui.browser.specialRules")).append(RuleTags.html(tags.get(0), 0));
      if (s.specialRules.isEmpty()) sb.append("<br>");
      else {
        sb.append("<ul style='margin-left:14px'>");
        for (int i = 0; i < s.specialRules.size(); i++) sb.append("<li>").append(I18n.text().scenarioPart(s, "rule." + (i + 1))).append(RuleTags.html(tags.get(i + 1), i + 1)).append("</li>");
        sb.append("</ul>");
      }
    }
    Set<String> types = RuleTypes.of(s);   // the scenario's special rule types, as in the filter
    // the Community rules this battle can add, named here and readable from the link (not in a lesson, which picks its own)
    if (Coach.coachWindow == null || !Coach.coachWindow.isShowing()) sb.append(CommunityRules.browserHtml(s));
    if (!types.isEmpty()) { List<String> names = new ArrayList<>(); for (String k : types) names.add(BattleNotes.esc(RuleTypes.label(k))); sb.append("<font color='#5a4a2a'>").append(I18n.t("ui.browser.rules.types", String.join(", ", names))).append("</font><br>"); }
    String hist = I18n.text().scenarioText(s, "history", s.history());   // Historical Background, as on the scenario page
    if (!hist.isEmpty()) { sb.append("<b>").append(I18n.t("ui.notes.history")).append("</b>"); for (String para : hist.split("\n\n")) sb.append("<p style='margin-top:4px'>").append(BattleNotes.esc(para)).append("</p>"); }
    if (tournItem != null && !tournItem.s.code.equals(s.code)) tournItem = null;
    tournBar.show(tournItem == null ? null : tournItem.t, tournItem == null ? null : tournItem.r, s.code, tournItem == null ? null : tournItem.round);
    applyTournLock(s);
    modeSync(); showBox(s);
    if (tournItem != null && tournItem.r.page != null) onlineUrl = tournItem.r.page;   // the round's own page (core Round.page)
    detailsBody = (tournItem != null ? tournBar.panelHtml() : "") + sb; showDetails();
  }
  /** The settings each schedule key presets (core Schedule.Locks): tick boxes; the deck is the deck choice. */
  Map<String, JCheckBox> presettable() {
    Map<String, JCheckBox> m = new LinkedHashMap<>();
    m.put("COMPETITIVE", competitive); m.put("TOUCH_MOVE", touchMove); m.put(Game.CONFIRM_ROLLS, confirmRolls); m.put("HIDDEN_HANDS", hiddenHands);
    m.put("GRAND_BATTERY", grandBattery); m.put("GARRISON", garrison);
    return m;
  }
  static final String[] DECK_KEYS = { "DECK:BASE", "DECK:GMT90", "DECK:GMT75" };   // in the deck choice's order
  final Set<JComponent> tournLocked = new HashSet<>();
  /** The side the player's chosen side button stands for (TOP or BOTTOM of the scenario), or null. */
  String chosenScheduleSide(Scenario s) {
    Side fr = s == null ? null : frenchSide(s);
    JRadioButton f = sideButtons.get(FRENCH), a = sideButtons.get(ALLIES);
    Side me = f != null && f.isSelected() ? (fr == null ? Side.TOP : fr) : a != null && a.isSelected() ? (fr == null ? Side.BOTTOM : fr.other()) : null;
    return me == null ? null : me.name();
  }
  /** A tournament round: exactly what it presets for this player's game is locked (side, tick boxes, deck); the rest stays theirs. */
  void applyTournLock(Scenario s) {
    for (JComponent c : tournLocked) { c.setEnabled(true); c.setToolTipText(null); }
    tournLocked.clear();
    Schedule.Slot sl = tournItem == null ? null : tournBar.slot();
    if (sl == null) return;
    Schedule.Locks lk = tournBar.locks();
    if (sl.side != null) {
      Side fr = frenchSide(s), want = Side.valueOf(sl.side);
      String key = fr == null ? (want == Side.TOP ? FRENCH : ALLIES) : want == fr ? FRENCH : ALLIES;
      JRadioButton w = sideButtons.get(key);
      if (w != null && w.isEnabled()) {
        w.setSelected(true);
        for (Map.Entry<String, JRadioButton> e : sideButtons.entrySet()) if (!e.getKey().equals(key) && e.getValue().isEnabled()) {
          e.getValue().setEnabled(false); e.getValue().setToolTipText(I18n.t("ui.tourn.lockedSide")); tournLocked.add(e.getValue()); }
      }
    }
    if (lk == null) return;
    for (Map.Entry<String, JCheckBox> e : presettable().entrySet()) {
      Boolean v = lk.value(e.getKey()); if (v == null) continue;
      JCheckBox b = e.getValue(); b.setSelected(v); b.setEnabled(false); b.setToolTipText(I18n.t("ui.tourn.lockedSetting")); tournLocked.add(b);
    }
    for (int i = 0; i < DECK_KEYS.length; i++) if (Boolean.TRUE.equals(lk.value(DECK_KEYS[i])) && deckChoice.isEnabled()) {
      deckChoice.setSelectedIndex(i); deckChoice.setEnabled(false); deckChoice.setToolTipText(I18n.t("ui.tourn.lockedSetting")); tournLocked.add(deckChoice);
    }
  }
  /** The unit types each army variant changes (Types: the Late War units; Suvorov per Mark, 22 Nov 2026). */
  static final List<String> LATE_WAR_TYPES = Arrays.asList("LN", "LT", "GR", "MI", "LC", "CU", "HC"), SUVOROV_TYPES = Arrays.asList("LN", "LT", "GLT", "GG", "MI");   // every type the variant changes (Types.VARIANTS): Austerlitz, Russian Guardsmen has only Guard infantry
}

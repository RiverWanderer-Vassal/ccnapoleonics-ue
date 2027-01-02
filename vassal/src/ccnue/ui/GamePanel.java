// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.ui.Coach;
import ccue.ui.TourPhases;
import ccue.ui.Tip;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Board.Hex;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.text.*;

/**
 * Whole-screen layout, after the Dresden replay video and BGA's Memoir '44:
 * status bars for each side (commander, Victory Banners, Command, square track), a prompt bar with the
 * current choice and its buttons, the battlefield, the player's hand, and a side column with the
 * card table (deck, discards, card in play) and the battle log.
 */
public final class GamePanel extends JPanel {
  final Controller c;
  final BoardCanvas board;
  final StatusBar topBar = new StatusBar(), bottomBar = new StatusBar();
  /** Classic Vassal (v4 style, new features not opted in; set by the module before the game panel is shown): no army bars,
   *  the commanders on the left of the battlefield instead (Mark, 29 Nov 2026). */
  public static boolean classicLook;
  final LeaderColumn leaders = new LeaderColumn();
  { bottomBar.mirror = true; }   // the right-hand bar mirrors the left: commander at the outer edge, markers towards the middle
  /** The prompt bar keeps room for two lines, so a longer or shorter prompt doesn't move or rescale the battlefield
   *  (Mark, 3 Nov 2026: stepping through a log, the screen jerked about). Longer texts (the tour) may still grow it.
   *  In a game against the computer it keeps the step bar's room too, shown or not, and a card's face ahead of the
   *  sentence is fitted to the two lines (Mark, 11 Dec 2026: "when a card is selected the screen shrinks and then
   *  enlarges again when it is played ... very distracting", "even worse when I mouse over the new auto etc buttons"). */
  final JPanel prompt = new JPanel(new BorderLayout(8, 0)) {
    @Override public Dimension getPreferredSize() {
      Dimension d = super.getPreferredSize();
      int h = Math.max(d.height, promptTwoLines() + (botBar != null ? botBar.getPreferredSize().height : 0));
      // never shorter again in this game (Mark, 11 Dec 2026, Rolica test report: "auto-sizing of screen is causing it to
      // pop in and out constantly. Not playable"): an attack's sentence ran to three lines and the step bar's turn had
      // two, so the battlefield moved 5 px at every attack and every answer. The bar keeps the tallest height it has
      // needed, for this game at this width; the tour's own texts don't count
      Game g = c == null ? null : c.game(); String key = (g == null || g.scenario == null ? "" : g.scenario.code) + "@" + getWidth() + "x" + GamePanel.this.getHeight();   // the reserved room follows the window's height too
      if (tourStep >= 0 || g == null) return new Dimension(d.width, h);
      if (!key.equals(promptKeptFor)) { promptKeptFor = key; promptKept = 0; }
      promptKept = Math.max(promptKept, h);
      return new Dimension(d.width, promptKept);
    }
    // the gold edge while the game waits for this screen's answer (core PromptAttention; Mark, 22 Dec 2026)
    @Override public void paint(Graphics g) { super.paint(g); if (attention != null) attention.paint(g); }
  };
  /** The prompt strip's gold edge while the game waits for this screen's answer (core standard "The game's question is hard
   *  to miss"; Mark, 22 Dec 2026, from Marc's first full game, vassal-module-issues #158: "quite fluid once you get used to
   *  checking the top bar for boxes its waiting on a response too"). Painted only: the strip never changes size. */
  final ccue.ui.PromptAttention attention = new ccue.ui.PromptAttention(prompt, "CCN");
  /** The questions the gold edge is for: the game stops for an answer the player was not already on with (an attack on his
   *  unit, battle back, a Leader check, flags and retreats, take ground, a bonus attack, a card to choose, the end of a turn). */
  static final java.util.EnumSet<Kind> ASK_KINDS = java.util.EnumSet.of(Kind.RESPOND, Kind.BATTLE_BACK, Kind.IGNORE_FLAGS, Kind.BONUS_ATTACK,
      Kind.ADVANCE, Kind.LEADER_CHECK, Kind.RETREAT, Kind.LEADER_RETREAT, Kind.CHOOSE_CARD);
  /** The prompt bar's tallest height so far, and the game and width it was for. */
  int promptKept; String promptKeptFor;
  /** The prompt bar's least height: two lines of the prompt, with its edges, or 6% of the game window's height where that
   *  is more (up to 90), so on a large screen a card's face ahead of the sentence is a good size (Mark, 11 Dec 2026: "Not
   *  sure that this is the best way for larger screens though"). Set by the window's size only: never changes in play. */
  int promptTwoLines() {
    int two = prompt.getFontMetrics(PROMPT_FONT).getHeight() * 2 + 14;
    if (fixedSpot) {   // two lines as the question is really set (HTML lines are taller than the font's own), or a two-line button
      if (twoLinesH == 0) {   // two lines in the question's own size, or (a rare long one) three short lines at 12 pt
        JLabel m = new JLabel("<html>\u00c4g<br>\u00c4g</html>"); m.setFont(PROMPT_FONT);
        JLabel m3 = new JLabel("<html>\u00c4g<br>\u00c4g<br>\u00c4g</html>"); m3.setFont(PROMPT_FONT.deriveFont((float) PROMPT_MIN_PT));
        twoLinesH = Math.max(m.getPreferredSize().height, m3.getPreferredSize().height);
      }
      Insets in = prompt.getInsets();
      two = Math.max(twoLinesH + 1, 44) + in.top + in.bottom;
    }
    return Math.max(two, Math.min(90, getHeight() * 6 / 100));
  }
  /** The height of a card's face ahead of the prompt's sentence: the two lines' room inside the bar's edges, so a card
   *  raised never makes the bar taller (it moved the battlefield; Mark, 11 Dec 2026). */
  int aheadH() { Insets in = prompt.getInsets(); return Math.max(24, promptTwoLines() - in.top - in.bottom); }
  /** The prompt's own size; a long question may be set a little smaller, down to {@link #PROMPT_MIN_PT}, so it stays in two lines. */
  static final Font PROMPT_FONT = new Font("SansSerif", Font.BOLD, 15);
  /** The smallest size a question is set in to keep it to two lines (12 pt bold: still read at a glance on a laptop). */
  static final int PROMPT_MIN_PT = 12;
  /** The answers in one fixed spot (Mark, 22 Dec 2026: "yes buttons should be in fixed locations"; test build): the strip
   *  runs the full width of the window, the answers sit together at its right end with the way on (Go, or a red Costly
   *  button) always last, in a slot of its own width, and the strip's height never changes in a game. The Classic Vassal
   *  look keeps the buttons after the sentence. */
  final boolean fixedSpot = !classicLook;
  /** The way on's slot: the last button is at least this wide, so its middle stays put from step to step. */
  static final int SLOT_W = 200;
  /** A tour's Back, Next and Start game / End tour in fixed places (core FixedButtons). */
  final ccue.ui.FixedButtons tourFixed = new ccue.ui.FixedButtons();
  /** A red (Costly) button that has just come into the slot ignores presses this long, so a double click on the step before
   *  can't give something up by accident; a green one may still be pressed at once. */
  static final int COSTLY_GUARD_MS = 500;
  String slotKey; long slotGuardUntil; int twoLinesH;
  /** The answers' box at the strip's right end (or left end), centred in its height. */
  final JPanel answerBox = new JPanel(new GridBagLayout());
  /** The step's tag's box: before the question. */
  final JPanel tagBox = new JPanel(new GridBagLayout());
  /** Left-handed (Mark, 22 Dec 2026: "How about a left hand mode that reverses the order to put the buttons from the
   *  left?"): the answers at the strip's left end, the way on first, then the other answers, then the tag and question.
   *  A module setting (Settings, "Answer buttons in the question strip"); right by default. */
  static volatile boolean answersLeft;
  static final java.util.Set<GamePanel> LIVE = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
  public static void setAnswersLeft(boolean left) {
    if (answersLeft == left) return;
    answersLeft = left;
    SwingUtilities.invokeLater(() -> { for (GamePanel p : new ArrayList<>(LIVE)) { p.placeAnswers(); p.slotKey = null; if (p.c.game() != null) p.refresh(); } });
  }
  /** The answers, tag and question in the strip's order for the side chosen. */
  void placeAnswers() {
    if (!fixedSpot) return;
    for (Component x : new Component[] { answerBox, tagBox, promptText }) { Container par = x.getParent(); if (par != null) par.remove(x); }
    ((FlowLayout) promptButtons.getLayout()).setAlignment(answersLeft ? FlowLayout.LEFT : FlowLayout.RIGHT);
    if (answersLeft) { prompt.add(answerBox, BorderLayout.WEST); promptRow.add(tagBox, BorderLayout.WEST); promptRow.add(promptText, BorderLayout.CENTER); }
    else { prompt.add(tagBox, BorderLayout.WEST); promptRow.add(promptText, BorderLayout.CENTER); promptRow.add(answerBox, BorderLayout.EAST); }
    prompt.revalidate(); prompt.repaint();
  }
  /** The prompt; a two-phase tour step's second part slides in ({@link TourPhases}). */
  final TourPhases.RevealLabel promptText = new TourPhases.RevealLabel();
  final JPanel promptButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, ccue.ui.PromptKit.GAP, 2));
  /** The step's tag before the sentence (core standard "Prompt buttons", Mark 1 Dec 2026): YOUR MOVE, YOUR CHOICE, WAITING,
   *  or with both sides held here the scenario's side name in its army's colour ("SPANISH CHOICE"). */
  final ccue.ui.PromptKit.Tag promptTag = new ccue.ui.PromptKit.Tag();
  /** The sentence and its buttons, the buttons right after the sentence (not at the far edge). */
  final JPanel promptRow = new JPanel(new BorderLayout(ccue.ui.PromptKit.GAP + 4, 0));
  /** One hand at a time, down the left: the side deciding now (or the commander clicked); EPIC adds the Courier Rack. */
  final HandBar hand = new HandBar(0), rowTop = new HandBar(2), rowBottom = new HandBar(1);
  /** The card band under the side bars (Mark, 9 Nov 2026, the Auto hand layout): the hand at its side's end, the
   *  Courier Rack in the middle; each can be detached into a floating window of its own and put back by closing it. */
  final HandBar bandHand = new HandBar(3), bandRack = new HandBar(4);
  final JPanel band = new JPanel(null) {
    @Override public Dimension getPreferredSize() { return new Dimension(800, BAND_H + (rackInBand() ? RACK_BASE : 0)); }
    @Override public void doLayout() { layoutBand(); }
  };
  static final int BAND_H = 104;
  /** The Courier Rack's base strip under its cards: with the rack in the band, the band is that much taller, so the rack's
   *  cards are the hand's size (Mark, 9 Nov 2026, option 2). */
  static final int RACK_BASE = 20;
  boolean rackInBand() { Game g = c.game(); return g != null && g.rackSlots() > 0 && !rackWin.isOpen(); }
  /** The side away from the hand: its name and status in full in the band's free space (Mark, 9 Nov 2026: the off-turn
   *  side's status was cut short on its bar). */
  final JComponent offInfo = new JComponent() {
    @Override protected void paintComponent(Graphics g0) {
      Game g = c.game(); StatusBar b = bottomBar; if (g == null || b.s == null) return;
      Graphics2D gr = (Graphics2D) g0.create();
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      int W = getWidth(), y = 6;   // the name stays on the bar; its status here, under it
      Font sf = new Font("SansSerif", Font.PLAIN, 13);
      gr.setFont(sf); gr.setColor(new Color(255, 255, 255, 215)); FontMetrics fm = gr.getFontMetrics();
      // the status, wrapped where it would not fit; then the hands and counters as icons (#354), on a line of their own
      String[] tok = b.subOf(g).split(" \u00b7 ");
      StringBuilder line = new StringBuilder();
      for (String w : tok) {
        String t = line.length() == 0 ? w : line + " \u00b7 " + w;
        if (line.length() > 0 && fm.stringWidth(t) > W - 20) { y += 16; gr.drawString(line.toString(), W - 10 - fm.stringWidth(line.toString()), y); line = new StringBuilder(w); }
        else line = new StringBuilder(t);
      }
      if (line.length() > 0) { y += 16; gr.drawString(line.toString(), W - 10 - fm.stringWidth(line.toString()), y); }
      offTipAt.clear(); offTipText.clear();   // (the hands and counters are on the side's bar itself: they stay there when the band is needed)
      gr.dispose();
    }
    final List<Rectangle> offTipAt = new ArrayList<>(); final List<String> offTipText = new ArrayList<>();
    { setToolTipText(""); }
    @Override public String getToolTipText(MouseEvent e) {
      for (int i = 0; i < offTipAt.size(); i++) if (offTipAt.get(i).contains(e.getPoint())) return Tip.wrap("<html>" + offTipText.get(i) + "</html>");
      return null;
    }
  };
  final CardWindow handWin = new CardWindow(5, "hand"), rackWin = new CardWindow(6, "rack");
  /** v4's hand windows (Mark, 23 Nov 2026: "support the UI/UX for hand windows and the special window" of v4.2.11): one
   *  window to each side, opened by its own button, the Command cards along the top and the Tactician cards below, over
   *  v4's painting, with v4's hand toolbar. The default in the Came from v4 style, a choice in Came from v5 (in v5.1's
   *  look only). The first side's window is {@link #handWin} (its hand fixed to that side), the second's this one. */
  final CardWindow handWin2 = new CardWindow(5, "hand2");
  /** The hand's detach button (two windows, on the hand's heading or band): not with v4's hand windows or in Classic
   *  Vassal's v4 look (Mark, 11 Dec 2026, Rolica test report: "in v4 mode, the double-window widget button causes a
   *  transient (too quick to read) window to appear and disappear. This button - and indeed the entire alternative hand
   *  window feature should not be active in v4 mode"). There it opened the first side's v4 hand window, which shut at
   *  the next refresh when that hand was not the player's. v4's own hand windows open from the commanders' buttons. */
  static boolean handDetach() { return !v4HandsOn() && BattlefieldWindow.allowed(); }
  /** v4's hand windows chosen (the module sets it from the player's preference). */
  public static boolean v4Hands;
  static boolean v4HandsOn() { return v4Hands && !extras; }
  /** The hand window that holds this side's hand, in v4's hand windows. */
  CardWindow handWinFor(Side s) { return s == Side.TOP ? handWin : handWin2; }
  /** Whether the side's army is the French (v4 and v5 tell the two hands apart by Napoleon and Wellington). */
  /** A square track slot with no card and its marker not on a unit (a Hasty Square takes a marker without a card). */
  static boolean freeSquareSlot(Game g, Side s, int i) {
    Card[] tr = g.squareTrack(s); if (i >= tr.length || tr[i] != null) return false;
    for (Piece p : g.pieces()) if (p.side == s && !p.gone && p.squareSlot == i + 1) return false;
    return true;
  }
  /** The slot the side's next square takes (the engine's: the first free one), or -1. */
  static int nextSquareSlot(Game g, Side s) { return g.nextSquarePlace(s); }
  /** The hand window's Square Action icon: the side's own square marker, its lead army's colours, numbered for the
   *  square it would form next (Mark, 6 Dec 2026: "use side's main nation's square marker in the Square Action button
   *  (hand window)"); null without a game, so the caller keeps its generic icon. */
  static ImageIcon squareButtonIcon(Game g, Side s, int size) {
    if (g == null || s == null || g.scenario == null) return null;
    int next = nextSquareSlot(g, s);
    BufferedImage m = BoardCanvas.squareMarker(g.scenario.sideNation.get(s), next < 0 ? Math.max(1, g.squareTrack(s).length) : next + 1);
    if (m == null) return null;
    BufferedImage o = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
    Graphics2D gr = o.createGraphics();
    gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    gr.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    gr.drawImage(m, 0, 0, size, size, null); gr.dispose();
    return new ImageIcon(o);
  }
  static boolean frenchSide(Game g, Side s) { for (Piece p : g.pieces()) if (p.side == s && !p.isLeader()) return p.nation == Nation.FRENCH; return false; }
  /** A hand is in a window of its own. */
  /** The hand's window is wanted: a game on and this player's hand dealt (Mark, 2 Jan 2027: "the hand window should only be
   *  activated and appear once the game starts and cards are dealt, or when some special rule requires it"). Closed through
   *  the browser, set-up and choosing sides. */
  boolean handDealt(Game g) {
    if (g == null) return false;
    for (Side s : Side.values()) if (c.canAct(s) && (!g.hand(s).isEmpty() || (g.gmtDeck() && !g.tacticianHand(s).isEmpty()))) return true;
    return false;
  }
  /** The Command hand size the hand window is sized for: the cards in hand plus one played this turn (Game.handShown). */
  static int winHandSize(Game g, Side s) { return g == null || s == null ? 0 : g.handShown(s); }
  /** The player's own pieces on the screen (their hexes), for where the hand window first opens (core HandWin.bestPlace),
   *  with the board turned the way it is shown for that side (their own edge at the bottom). */
  java.util.List<Rectangle> ownPieceRects(Game g, Side s) {
    java.util.List<Rectangle> out = new ArrayList<>();
    Point o = board.getLocationOnScreen();
    for (Piece p : g.pieces()) {
      if (p.gone || p.hex == null || p.side != s) continue;
      java.awt.geom.Point2D b = board.centre(p.hex);
      if (board.flipped != (s == Side.TOP)) b = board.mirror(b);   // where it will be once the board turns for that side (hot seat turns it just after the deal; Medieval, 2 Jan 2027)
      java.awt.geom.Point2D sc = board.toScreen(b.getX(), b.getY());
      double r = BoardCanvas.R * board.scaleAt(b);
      out.add(new Rectangle((int) (o.x + sc.getX() - r), (int) (o.y + sc.getY() - r), (int) (2 * r), (int) (2 * r)));
    }
    return out;
  }
  boolean handAway() { return (handWin.coreWin() ? handWin.core().out(ccue.ui.HandWin.DEFAULT_OUT) : handWin.isOpen()) || (v4HandsOn() && handWin2.isOpen()); }   // core: also while the player has closed it (Mark, 1 Jan 2027, 11:12: "do not re-dock the hand when closing it")
  /** Where a dragged hand window would dock (GamePanel coordinates) and the layout it would take, or null. */
  Rectangle dockHint; String dockMode;
  @Override protected void paintChildren(Graphics g0) {
    super.paintChildren(g0);
    if (leaders.dragAt != null) { Graphics2D g2 = (Graphics2D) g0.create(); g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); leaders.paintDrag(g2); g2.dispose(); }
    if (handWin.core != null) handWin.core.paintHint(g0);   // the core window's lit zone
    if (dockHint == null || dockMode == null) return;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setColor(new Color(90, 150, 230, 70)); g.fillRoundRect(dockHint.x + 3, dockHint.y + 3, dockHint.width - 6, dockHint.height - 6, 14, 14);
    g.setColor(new Color(90, 150, 230, 220)); g.setStroke(new BasicStroke(3f)); g.drawRoundRect(dockHint.x + 3, dockHint.y + 3, dockHint.width - 6, dockHint.height - 6, 14, 14);
    String t = I18n.t("ui.band.dockHere", I18n.t("ui.handLayout." + dockMode));   // 12 Days and the classic looks (hold to dock)
    g.setFont(getFont().deriveFont(Font.BOLD, 14f)); FontMetrics fm = g.getFontMetrics();
    int tw = fm.stringWidth(t), tx = Math.max(dockHint.x + 8, dockHint.x + (dockHint.width - tw) / 2), ty = "COLUMN".equals(dockMode) ? dockHint.y + 60 : dockHint.y + dockHint.height / 2;   // the column: near the top, clear of the window
    g.setColor(new Color(20, 30, 60, 200)); g.fillRoundRect(tx - 10, ty - fm.getAscent(), tw + 20, fm.getHeight() + 6, 10, 10);
    g.setColor(Color.WHITE); g.drawString(t, tx, ty + 2);
    g.dispose();
  }
  JSplitPane leftSplit; int leftDivider = HandBar.W;
  /** The hand column's width being set by the module, not dragged by the player (so it is not remembered). */
  boolean placingHand;
  /** Where the hand column's dragged width is kept: this computer only, as the hand's window (#155). */
  public static final String HAND_NODE = "ccnue/handColumn";
  static java.util.prefs.Preferences handPrefs() { return java.util.prefs.Preferences.userRoot().node(HAND_NODE); }
  /** The hand column at the width kept for these screens (ScreenLayoutsCcn), else its start for the window's height. */
  public void applyHandWidth() {
    if (leftSplit == null) return;
    int saved = handPrefs().getInt("w", 0);
    int w = saved > 0 ? saved : leftSplit.getHeight() >= 300 ? startHandWidth(leftSplit.getHeight()) : HandBar.W;
    leftDivider = w;
    if (hand.isVisible()) { placingHand = true; leftSplit.setDividerLocation(w); placingHand = false; }
  }
  /** The hand column's starting width for a window this tall: 9% of it (about 190 px on a 4K screen), at least one
   *  sideways card (84 px on a laptop), at most the largest card width plus its margins (#155). */
  static int startHandWidth(int windowH) { return ccue.ui.CardSizes.startHandWidth(windowH); }   // core CardSizes (v0.179.0), the same numbers
  /** The battlefield with the text that frames it (side bars, prompt, hand rows), and the split it sits in beside the
   *  cards and log: the part the battlefield window takes (#385). */
  JPanel centre, north, sidesRow; JSplitPane right;
  final BattleWindow battleWin = new BattleWindow();
  /** The dice tray in its own window (issue 93), from the battlefield's dice button. */
  final DiceTrayWindow diceTray = new DiceTrayWindow(this);
  public void toggleDiceTray() { diceTray.toggle(); board.repaint(); }
  /** The hands in rows along the battlefield (the Hand layout option ROWS). */
  boolean handRows() { return "ROWS".equals(ViewOptions.handLayout()); }
  /** The card band: chosen, or Auto on maps 20 hexes wide or more (on the standard map the column beside it leaves the
   *  battlefield larger). */
  boolean handBand() { String m = ViewOptions.handLayout(); Game g = c.game(); return "BAND".equals(m) || ("AUTO".equals(m) && g != null && g.scenario.cols >= 20); }
  void repaintHands() { hand.repaint(); rowTop.repaint(); rowBottom.repaint(); bandHand.repaint(); bandRack.repaint(); handWin.repaint(); handWin2.repaint(); rackWin.repaint(); }
  /** The band: the rack (five slots wide) centred, the hand at the end of its side's bar; hidden parts give their room. */
  void layoutBand() {
    int w = band.getWidth(), h = band.getHeight();
    Game g = c.game();
    boolean rack = rackInBand(), hnd = !handAway();
    int rw = 0;
    if (rack) { int rh = h - 14 - RACK_BASE, cw = rh * HandBar.CW0 / HandBar.CH0; rw = 8 + 16 + 5 * cw + 4 * 6 + 3 + 8 + 18; }
    int rx = (w - rw) / 2;
    bandRack.setVisible(rack); bandRack.setBounds(rx, 0, rw, h);
    boolean left = bandHand.handSide() == topBar.s;
    int hw = rack ? rx - 6 : (int) (w * 0.62), hh = Math.min(h, BAND_H);   // the hand's cards the rack's size
    bandHand.setVisible(hnd); bandHand.setBounds(left ? 0 : w - hw, (h - hh) / 2, hw, hh);
    // the right-hand side's name and status in the free space under its bar (the hand is at its own side's end)
    boolean info = left && g != null;
    int ix = rack ? rx + rw + 8 : hw + 8;
    offInfo.setVisible(info && w - ix > 120); if (info) offInfo.setBounds(ix, 0, w - ix, h);
    bottomBar.subBelow = offInfo.isVisible(); bottomBar.repaint(); offInfo.repaint();
  }
  /** The hand windows' style was changed in Preferences (v4's or v5's): the open windows are made afresh in the new one. */
  /** The Special Window (v4's F2): open it, or close it. */
  public void toggleSpecialWindow() { SpecialWindow.toggle(this); }
  public void handStyleChanged() {
    boolean was = handWin.isOpen() || handWin2.isOpen();
    handWin.close(); handWin2.close(); refresh();
    if (was && c.game() != null) { if (!v4HandsOn() || mayShowHand(Side.TOP)) handWin.open(); if (v4HandsOn() && mayShowHand(Side.BOTTOM)) handWin2.open(); }
  }
  /** Show the column, the rows or the band, as the Hand layout says. */
  void placeHands() {
    boolean rows = handRows() || handBand();
    boolean bandOn = handBand() && c.game() != null && (!handAway() || (c.game().rackSlots() > 0 && !rackWin.isOpen()));
    if (band.isVisible() != bandOn) { band.setVisible(bandOn); revalidate(); }
    if (bandOn) band.doLayout();
    if (v4HandsOn()) { handWin.sync(c.game() != null && mayShowHand(Side.TOP)); handWin2.sync(c.game() != null && mayShowHand(Side.BOTTOM)); }   // v4: each side's own window, for a hand this player holds
    else { handWin.sync(handDealt(c.game())); handWin2.close(); }   // the window only once the cards are dealt (Mark, 2 Jan 2027)
    rackWin.sync(handBand() && c.game() != null && c.game().rackSlots() > 0);   // the hand's window in every layout (Mark, 10 Nov 2026)
    // the column stays for the Courier Rack when the hand is in its window
    // v4's hand windows: the hand never in the column, as in v4 (Mark, Vimeiro c5d88b [t5.5.124]: "v4 mode uses the
    // conventional vassal toolbar button. Maybe it should not use the side panel at all?"); the commanders' buttons open
    // the hands. The column stays only for an Epic Courier Rack where Classic Vassal's Courier Rack button is not there.
    boolean colAway = rows || (handAway() && (c.game() == null || c.game().rackSlots() == 0))
        || (v4HandsOn() && (c.game() == null || c.game().rackSlots() == 0 || classicLook));
    if (leftSplit != null && hand.isVisible() == colAway) {
      if (colAway) { leftDivider = Math.max(HandBar.W, leftSplit.getDividerLocation()); hand.setVisible(false); leftSplit.setDividerSize(0); }
      else { hand.setVisible(true); leftSplit.setDividerSize(9); placingHand = true; leftSplit.setDividerLocation(leftDivider); placingHand = false; }
    }
    boolean top = handRows() && rowTop.hasContent() && !(handAway() && rowTop.rowShowsHand()), bottom = handRows() && rowBottom.hasContent() && !(handAway() && rowBottom.rowShowsHand());
    if (rowTop.isVisible() != top || rowBottom.isVisible() != bottom) { rowTop.setVisible(top); rowBottom.setVisible(bottom); revalidate(); }
  }
  /** A side whose hand was asked for by clicking its commander (until the turn changes), or null. */
  Side pinnedHand; int pinnedTurn;
  /** The Display menu's choices, built afresh each time (the Display button; in CCN 5.2, Game Options › Display). */
  java.util.function.Supplier<JPopupMenu> displayMenu;
  final CardTable table = new CardTable();
  final HonorPanel honors;
  /** Leaders of Honor: the Personality cards opened over the battlefield. */
  final PersonalityCards cards = new PersonalityCards(this);
  final JTextPane log = new JTextPane();
  int logShown = 0;
  boolean showRoll = true;
  int rollsAtTurnStart, turnSeen = -1;
  Card selectedCard;
  /** Which copy of the selected card in the hand (two Bayonet Charges: only the one clicked is lifted; Mark, 5 Nov 2026). */
  int selectedPos = -1;
  boolean isSelected(Card cd, int k) { return cd == selectedCard && (selectedPos < 0 || selectedPos == k); }
  int tourStep = -1; boolean tourShown;
  final JButton sideButton = new ccue.ui.ReadableButton(I18n.t("ui.panel.changeSide"));
  /** Undo and Redo (#332): a pair of the same size, each a drawn arrow (Mark, 15 Nov 2026: "not symmetrical ... show good
   *  recognisable icons - let tooltips explain what is possible and what's going on"); the hover says what each would do now. */
  final JButton undo = new ccue.ui.ReadableButton(new TurnArrow(false));
  /** The full build's commands panel: Reset (core BackReset) and Battle notes (ViewOptions.panelResetNotes; not in 12 Days). */
  final JButton panelReset = new ccue.ui.ReadableButton(I18n.t("ui.panel.resetPhase")), panelNotes = new ccue.ui.ReadableButton(I18n.t("ui.panel.battleNotes"));
  final JButton redo = new ccue.ui.ReadableButton(new TurnArrow(true));
  /** Turn the battlefield by hand: observers only; players always see their own side at the bottom (solo: the side to play). */
  final JButton flip = new ccue.ui.ReadableButton(I18n.t("ui.panel.flip"));
  /** The replay view has been set for the log being stepped through. */
  boolean replayView;
  String flashText; long flashUntil;
  /** What a click on the note does while it shows (the pointer's note: bring its window forward), or null. */
  Runnable flashAction;
  /** The flash is a refusal or warning (⚠), not a confirmation ({@link #note}). */
  boolean flashWarn = true;
  int fsRolledAt = -1; boolean fsPlay; int heldAskedAt = -1;
  /** The last click on the hand played First Strike: its double click's second click does nothing. */
  boolean fsClicked;

  static final Color PARCH = new Color(0xf3ecd6), DARK = new Color(0x2f3b2a), GOLD = new Color(0xd9a520);
  /** The Courier Rack's colours: the dark C&C Napoleonics blue and the gold-yellow of its script. */
  static final Color RACK_BLUE = new Color(0x1c2f66), RACK_GOLD = new Color(0xf0c03a);
  private static Font rackFont;
  /** A script face for the Courier Rack's name where the system has one (macOS: Apple Chancery), else serif bold italic. */
  static Font rackFont() {
    if (rackFont != null) return rackFont;
    Set<String> have = new HashSet<>(Arrays.asList(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
    for (String n : new String[] { "Apple Chancery", "Snell Roundhand", "Monotype Corsiva", "Lucida Calligraphy", "URW Chancery L", "Z003" })
      if (have.contains(n)) return rackFont = new Font(n, n.equals("Snell Roundhand") ? Font.BOLD : Font.PLAIN, 12);
    return rackFont = new Font("Serif", Font.BOLD | Font.ITALIC, 12);
  }
  /** Width of the card table and log column: sized for a 13-inch laptop (about 1440 × 900). */
  static final int EAST_W = 232;

  /** The side bars, and the band's status of the side away from the hand (the clocks tick there). */
  void repaintBars() { topBar.repaint(); bottomBar.repaint(); offInfo.repaint(); }
  /** Each second while a game shows clocks (standards "Player clocks"): hold them while the battlefield is busy, and redraw. */
  final javax.swing.Timer clockTimer = new javax.swing.Timer(1000, e -> {
    Controller k = GamePanel.this.c; Game g = k == null ? null : k.game();
    if (g != null && k.clockText(Side.TOP) != null) { k.afterClockTick(); repaintBars(); }
  });
  public GamePanel(Controller c) {
    super(new BorderLayout());
    this.c = c; honors = new HonorPanel(c, cards::open);
    ccue.ui.PromptKit.setIgnoreFlagArt(Art.get("ui_ignore_flag.png"));   // the official "May Ignore" mark (core v0.68.0; Mark, 1 Dec 2026)
    clockTimer.setCoalesce(true); clockTimer.start();
    board = new BoardCanvas(this, c);
    // the pointer (core ccue.ui.Pointer, v0.31.0): it goes by the battlefield, the same hex whatever the view side
    // ... and over the scenario chooser's battlefield when the game's is not showing (before a game starts; Mark, 5 Dec
    // 2026: "reciprocal miscalculation ... noticed before we started a game": that preview went by the window's place)
    ccue.ui.Pointer.board = new ccue.ui.Pointer.Board() {
      ScenarioBrowser.FitImage preview() { return board.isShowing() ? null : ScenarioBrowser.FitImage.showing(); }
      public JComponent component() { ScenarioBrowser.FitImage f = preview(); return f != null ? f : board; }
      public double[] toFraction(Point p) { ScenarioBrowser.FitImage f = preview(); return f != null ? f.toBoardFraction(p) : board.toBoardFraction(p); }
      public Point fromFraction(double fx, double fy) { ScenarioBrowser.FitImage f = preview(); return f != null ? f.fromBoardFraction(fx, fy) : board.fromBoardFraction(fx, fy); }
    };
    ccue.ui.Pointer.mainPanel = GamePanel.class;
    ccue.ui.Pointer.ownPackages = new String[] { "ccnue.ui.", "ccue.ui." };
    ccue.ui.Pointer.onToggle = on -> note(I18n.t(on ? "ui.pointer.on" : "ui.pointer.off"));
    // the hand (core v0.64.0, Mark 30 Nov 2026): outlined in the player's side colour, darker for the Commander in Chief,
    // and reaching in from that side's own edge of this screen's view
    ccue.ui.Pointer.colourOf = who -> {
      Object[] s = pointerSeat(who); if (s == null) return null;
      Color sc = board.sideColor((Side) s[0]);
      return (Boolean) s[1] ? new Color(sc.getRed() * 7 / 10, sc.getGreen() * 7 / 10, sc.getBlue() * 7 / 10) : sc;
    };
    ccue.ui.Pointer.fromTop = who -> { Object[] s = pointerSeat(who); return s != null && (s[0] == Side.TOP) != board.flipped; };
    // another player pointing: said on the strip; a click on it brings that window to the front (Mark, 21 Nov 2026)
    ccue.ui.Pointer.onPointing = (who, kind) -> SwingUtilities.invokeLater(() -> {
      if (kind == null) return;
      note(I18n.t("ui.pointer.pointing", who, I18n.t("GamePanel".equals(kind) ? "ui.pointer.inMap" : "ui.pointer.inWindow")));
      flashAction = () -> ccue.ui.Pointer.bringForward(who);
    });
    board.afterPaint = this::positionBubble;
    setBackground(DARK);

    promptText.setFont(PROMPT_FONT); promptText.setForeground(new Color(0x2a1d0a));
    prompt.setBackground(PARCH); promptButtons.setOpaque(false);
    prompt.setBorder(new CompoundBorder(new MatteBorder(0, 0, 2, 0, new Color(0x8c7a52)), new EmptyBorder(5, 12, 5, 8)));
    promptRow.setOpaque(false);
    tagBox.setOpaque(false); tagBox.add(promptTag);
    if (fixedSpot) {   // the sentence takes the room beside the answers; the answers keep their end of the strip
      ((FlowLayout) promptButtons.getLayout()).setVgap(0);
      answerBox.setOpaque(false); answerBox.add(promptButtons);
      placeAnswers(); LIVE.add(this);
    } else {
      promptRow.add(promptText, BorderLayout.WEST); promptRow.add(promptButtons, BorderLayout.CENTER);
      if (!classicLook) prompt.add(tagBox, BorderLayout.WEST);
    }
    prompt.add(promptRow, BorderLayout.CENTER);
    if (c.botSteps() != null) { botBar = new ccue.ui.BotStepBar(ccue.seat.BotSteps.SHARED, c.botSteps()); prompt.add(botBar, BorderLayout.SOUTH); }   // Pause, Next move, Auto (core v0.82.0)
    prompt.addComponentListener(new java.awt.event.ComponentAdapter() {   // re-wrap when the window width changes
      int w = -1;
      @Override public void componentResized(java.awt.event.ComponentEvent e) { if (prompt.getWidth() != w) { w = prompt.getWidth(); if (c.game() != null) SwingUtilities.invokeLater(() -> refreshPrompt()); } }
    });

    // Both sides share one strip above the battlefield, half each whoever is to play (Mark, 22 Nov 2026: "even out your
    // use of the Army banners across the width of the screen area"; core standards), the side not deciding shown compact.
    // The strip's height and split never change, so nothing moves or rescales between turns.
    JPanel sides = new JPanel(null) {
      @Override public void doLayout() {
        int w = getWidth(), h = getHeight();
        int a = (int) Math.round(w * 0.5);
        topBar.setBounds(0, 0, a, h); bottomBar.setBounds(a, 0, w - a, h);
      }
      @Override public Dimension getPreferredSize() { return new Dimension(800, StatusBar.H); }
    };
    sides.add(topBar); sides.add(bottomBar); sidesRow = sides;
    north = new JPanel(new BorderLayout()); north.add(sides, BorderLayout.NORTH); north.add(band, BorderLayout.CENTER); north.add(prompt, BorderLayout.SOUTH);
    band.setBackground(new Color(0x24301f)); band.add(bandHand); band.add(bandRack); band.add(offInfo); band.setVisible(false);
    JPanel boardBox = new JPanel(new BorderLayout()); boardBox.setBackground(DARK);
    boardBox.add(rowTop, BorderLayout.NORTH); boardBox.add(board, BorderLayout.CENTER); boardBox.add(rowBottom, BorderLayout.SOUTH);
    boardBox.add(leaders, BorderLayout.WEST); leaders.setVisible(false);
    rowTop.setVisible(false); rowBottom.setVisible(false);
    centre = new JPanel(new BorderLayout()); centre.add(north, BorderLayout.NORTH); centre.add(boardBox, BorderLayout.CENTER);

    log.setEditable(false); log.setBackground(PARCH); log.setFont(new Font("Serif", Font.PLAIN, 13));
    { java.awt.event.MouseAdapter lh = new java.awt.event.MouseAdapter() {   // hover a log line: its hexes on the battlefield
        @Override public void mouseMoved(java.awt.event.MouseEvent e) { hoverLog(e.getPoint()); }
        @Override public void mouseExited(java.awt.event.MouseEvent e) { hoverLog(null); }
      };
      log.addMouseMotionListener(lh); log.addMouseListener(lh); }
    JScrollPane ls = new JScrollPane(log); ls.setName("ccn.battleLog");
    ls.setPreferredSize(new Dimension(EAST_W - 10, 160));
    // the battle log in a window of its own (core LogWindow, v0.225.0, as the other games: ⧉ on its heading); 12 Days keeps
    // its titled frame (Mark, 31 Dec 2026: leave 12 Days alone)
    JComponent logPlace = ls;
    if (ViewOptions.logWindow) {
      ls.setBorder(new LineBorder(new Color(0x8c7a52)));
      JPanel logBox = new JPanel(new BorderLayout()); logBox.setBackground(DARK);
      JPanel logDock = new JPanel(new BorderLayout()); logDock.setBackground(DARK);
      logWindow = new ccue.ui.LogWindow(new ccue.ui.LogWindow.Host() {
        public String t(String key, Object... args) { return I18n.t(key, args); }
        public Component owner() { return GamePanel.this; }
        public void moved() { revalidate(); repaint(); }
      }, logBox, logDock, BorderLayout.CENTER, "ccnue/logWindow");
      logBox.add(logWindow.header(PARCH, new Color(0x5a4a2a)), BorderLayout.NORTH); logBox.add(ls, BorderLayout.CENTER);
      logDock.add(logBox, BorderLayout.CENTER);
      logPlace = logDock;
      if (logWindow.wasOut()) SwingUtilities.invokeLater(() -> { if (isShowing()) logWindow.detach(); });
    } else ls.setBorder(new TitledBorder(new LineBorder(new Color(0x8c7a52)), I18n.t("ui.panel.battleLog")));
    JPanel eastTop = new JPanel(new BorderLayout()); eastTop.setBackground(DARK); eastTop.add(table, BorderLayout.NORTH);
    eastTop.add(honors, BorderLayout.SOUTH); honors.setVisible(false);   // Leaders of Honor (Inspired Tacticians), when in play
    JPanel east = new JPanel(new BorderLayout()); east.setBackground(DARK); east.add(eastTop, BorderLayout.NORTH); east.add(logPlace, BorderLayout.CENTER);
    east.add(toolStrip(), BorderLayout.SOUTH);
    east.setPreferredSize(new Dimension(EAST_W, 600));

    // The hand column and the card table / log are on draggable dividers with collapse arrows, so the battlefield can
    // take as much of the window as the player wants (all of it, with both panels collapsed).
    hand.setMinimumSize(new Dimension(0, 0)); east.setMinimumSize(new Dimension(0, 0)); centre.setMinimumSize(new Dimension(200, 200));
    right = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, centre, east);
    right.setResizeWeight(1.0); right.setOneTouchExpandable(true); right.setContinuousLayout(true); right.setBorder(null); right.setDividerSize(9);
    JSplitPane left = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, hand, right); leftSplit = left;
    left.setResizeWeight(0.0); left.setOneTouchExpandable(true); left.setContinuousLayout(true); left.setBorder(null); left.setDividerSize(9);
    // the hand column's width (#155, Marc on a 27" 4K screen: "way too narrow for the cards to be legible"; Mark: the cards
    // grow in height too): the width the player last dragged it to on this computer, else a share of the window's height,
    // never under one sideways card; the cards keep their shape (HandBar.cw)
    int savedW = handPrefs().getInt("w", 0);   // kept for this set of screens (ScreenLayoutsCcn)
    leftDivider = savedW > 0 ? savedW : HandBar.W;
    placingHand = true; left.setDividerLocation(leftDivider); placingHand = false;
    left.addComponentListener(new java.awt.event.ComponentAdapter() {   // first layout: the starting width from the window's height
      boolean placed;
      @Override public void componentResized(java.awt.event.ComponentEvent e) {
        if (placed || left.getHeight() < 300) return; placed = true;
        applyHandWidth();
      }
    });
    left.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, e -> {   // a drag: remembered on this computer
      if (placingHand || !hand.isVisible()) return;
      int w = left.getDividerLocation();
      if (w >= 40) { leftDivider = Math.max(HandBar.W, w); handPrefs().putInt("w", w); }
    });
    right.addComponentListener(new java.awt.event.ComponentAdapter() {   // first layout: the side panel at its natural width
      boolean placed;
      @Override public void componentResized(java.awt.event.ComponentEvent e) { if (!placed && right.getWidth() > 400) { placed = true; right.setDividerLocation(right.getWidth() - right.getDividerSize() - EAST_W); } }
    });
    add(left, BorderLayout.CENTER);
    if (fixedSpot) promptToTop(true);
    ViewOptions.addListener(() -> SwingUtilities.invokeLater(this::refresh));
    new javax.swing.Timer(200, e -> waitTick()).start();
    new javax.swing.Timer(400, e -> { if (flashText != null && Clock.now() > flashUntil) { flashText = null; flashAction = null; refreshPrompt(); } }).start();
    ccue.ui.Clicks.on(promptText, () -> { Runnable r = flashAction; if (flashText != null && r != null) r.run(); });
  }

  /** Rules OFF / Rules ON (Mark, 17 Nov 2026): in place of Player Aids at the top of the tools. Rules OFF (a normal
   *  button) asks for Manual; greyed while the other player is asked; then red, "Rules ON", which brings the rules back. */
  /** The button is core's RulesOffButton (v0.225.0, from this panel; Mark, 17 Nov 2026): its states, pulse and fitting. */
  final ccue.ui.RulesOffButton rulesOff = new ccue.ui.RulesOffButton(new ccue.ui.RulesOffButton.Host() {
    public String t(String key, Object... args) { return I18n.t(key, args); }
    public ccue.ui.RulesOffButton.State state() {
      Game gm = c == null ? null : c.game();
      List<Side> mine = gm == null ? Collections.<Side>emptyList() : mySides(gm);
      if (!mine.isEmpty() && gm.manual(mine.get(0))) return ccue.ui.RulesOffButton.State.OFF;
      return c != null && c.manualRequested() ? ccue.ui.RulesOffButton.State.ASKED : ccue.ui.RulesOffButton.State.ON;
    }
    public boolean usable() { Game gm = c == null ? null : c.game(); return gm != null && gm.historySize() > 0 && !mySides(gm).isEmpty() && gm.phase() != Game.Phase.OVER; }
    public String other() {
      Game gm = c.game(); List<Side> mine = gm == null ? Collections.<Side>emptyList() : mySides(gm); if (mine.isEmpty()) return "";
      Side o = mine.get(0).other(); String n = c.playerName(o); return n == null || n.isEmpty() ? I18n.side(gm, o) : n;
    }
    public void press(ccue.ui.RulesOffButton.State from) {
      Game gm = c.game(); if (gm == null) return; List<Side> mine = mySides(gm); if (mine.isEmpty()) return;
      if (from == ccue.ui.RulesOffButton.State.ASKED) { c.cancelManualRequest(); return; }
      setManual(mine, from == ccue.ui.RulesOffButton.State.ON);
    }
  });
  final JButton rulesBtn = rulesOff.button;
  JMenu lastManMenu; JMenuItem lastManPlay;
  /** The battle log's window (full build; null in 12 Days). */
  public ccue.ui.LogWindow logWindow;
  List<Side> mySides(Game gm) { List<Side> mine = new ArrayList<>(); for (Side sd : Side.values()) if (c.canAct(sd) && (c.playerSide() == null || c.playerSide() == sd)) mine.add(sd); return mine; }
  void refreshRulesButton() { rulesOff.refresh(); }
  JPanel toolStrip() {
    refreshRulesButton();
    JPanel p = new JPanel(new GridLayout(2, 2, 4, 4)); p.setBackground(DARK); p.setBorder(new EmptyBorder(6, 6, 6, 6));
    JButton tour = new ccue.ui.ReadableButton(I18n.t("ui.panel.tour")); tour.addActionListener(e -> tourMenu(tour));
    // no Battle notes button: Player Aids opens on the Battle notes tab (Mark, 5 Nov 2026); a second press closes it
    JButton aids = new ccue.ui.ReadableButton(I18n.t("ui.module.playerAids")); aids.addActionListener(e -> PlayerAids.toggle(this));
    sideButton.addActionListener(e -> { c.changeSide(); refresh(); });
    undo.addActionListener(e -> undoPressed());
    redo.addActionListener(e -> c.requestRedo());
    for (JButton b : new JButton[] { undo, redo }) { b.setMargin(new Insets(2, 4, 2, 4)); b.setFocusable(false); }
    undo.getAccessibleContext().setAccessibleName(I18n.t("ui.undo.name")); redo.getAccessibleContext().setAccessibleName(I18n.t("ui.redo.name"));
    redo.setEnabled(false);
    undo.setName("coach.undo"); redo.setName("coach.redo"); rulesBtn.setName("coach.rulesOff"); hand.setName("coach.hand"); bandHand.setName("coach.hand"); rowBottom.setName("coach.hand"); bandRack.setName("coach.rack");   // the module tutorial's anchors (Coach; the Courier Rack for the EPIC course)
    flip.addActionListener(e -> { if (c.isObserver() || (c.replayingLog() && c.playerSide() == null)) { board.setFlipped(!board.flipped); refresh(); } });
    // Display (Mark, 5 Nov 2026): its own button, apart from More...; every choice is for this game only
    JButton roll = new ccue.ui.ReadableButton(I18n.t("ui.panel.display"));
    roll.setToolTipText(Tip.wrap(I18n.t("ui.panel.optsSession")));   // on hover, not a menu line (Mark, 6 Nov 2026)
    displayMenu = () -> {
      JPopupMenu top = new JPopupMenu();
      // in groups, a sub-menu each (Mark, 26 Nov 2026: "an awful lot of display options. I need some way to wrangle them")
      EnumMap<ViewOptions.Group, JMenu> groups = new EnumMap<>(ViewOptions.Group.class);
      java.util.function.Function<ViewOptions.Group, JMenu> in = gr -> groups.computeIfAbsent(gr, k -> new JMenu(k.text()));
      if (changedSettings != null) {   // What I've changed: the settings away from their defaults, each with Reset
        JMenuItem ch = new JMenuItem(I18n.t("ui.changed.menu")); ch.setToolTipText(Tip.wrap(I18n.t("ui.changed.menuTip")));
        ch.addActionListener(ev -> changedSettings.run()); top.add(ch); top.addSeparator();
      }
      if (ccue.ui.GraphicsPower.light()) {   // light graphics: one line at the top says so, and where to change it
        JMenuItem lt = new JMenuItem(I18n.t("ui.light.menu")); lt.setEnabled(false); lt.setToolTipText(Tip.wrap(ViewOptions.lightTip()));
        top.add(lt); top.addSeparator();
      }
      for (ViewOptions.Opt o : ViewOptions.Opt.values()) {
        JMenu m = in.apply(ViewOptions.group(o));
        if (o == ViewOptions.Opt.CARD_ZOOM) {   // Enlarge cards on hover: Automatic, Always, Never (core CardZoom; Mark, 31 Dec 2026)
          JMenu z = new JMenu(I18n.t("ui.cardZoom.label")); z.setToolTipText(Tip.wrap(I18n.t("ui.cardZoom.tip"))); ButtonGroup zg = new ButtonGroup();
          for (ccue.ui.CardZoom.Mode mode : ccue.ui.CardZoom.Mode.values()) {
            JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.cardZoom." + mode.name()), mode == ccue.ui.CardZoom.mode());
            it.addActionListener(ev -> { ccue.ui.CardZoom.set(mode); if (cardZoomSaver != null) cardZoomSaver.accept(mode); }); zg.add(it); z.add(it);
          }
          m.add(z);
          continue;
        }
        if (o == ViewOptions.Opt.CARD_HINTS) {   // Played card: how to put it away: On hover, Always, Off (core CardLanding.Hint; Mark, 31 Dec 2026)
          JMenu z = new JMenu(I18n.t("ui.cardHint.label")); z.setToolTipText(Tip.wrap(I18n.t("ui.cardHint.tip"))); ButtonGroup zg = new ButtonGroup();
          for (ccue.ui.CardLanding.Hint mode : ccue.ui.CardLanding.Hint.values()) {
            JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.cardHint." + mode.name()), mode == ccue.ui.CardLanding.hint);
            it.addActionListener(ev -> { ccue.ui.CardLanding.hint = mode; if (cardHintSaver != null) cardHintSaver.accept(mode); board.repaint(); }); zg.add(it); z.add(it);
          }
          m.add(z);
          continue;
        }
        if (ViewOptions.GAME.contains(o) || o == ViewOptions.Opt.AUTO_LOG || ViewOptions.MANUAL.contains(o)) continue;   // game options are under More...; every game is logged; Manual's under More… › Manual
        if (ViewOptions.locked(o) && o != ViewOptions.Opt.FIGURES) continue;   // not in this build (CCN 5.2)
        if (o == ViewOptions.Opt.TABLE_PACE && !extras) {   // the v4 and v5 styles: their Dice preference is the board game's pace,
          // so this tick did nothing there; in its place the setting that does show the count with the v4 ribbon (Mark,
          // 6 Dec 2026: "Dice counts on combat targets" ticked and the pace unticked, yet the target's die read "?")
          if (!moderated) {
            JCheckBoxMenuItem ad = new JCheckBoxMenuItem(I18n.t("ui.v5prefs.activeDice"), activeDice);
            ad.addActionListener(ev -> { if (activeDiceSaver != null) activeDiceSaver.accept(ad.isSelected()); else activeDice = ad.isSelected(); board.repaint(); });
            m.add(ad);
          }
          continue;
        }
        if (o == ViewOptions.Opt.DICE_ON_BOARD) {   // a choice of two (Mark, 10 Nov 2026): "Dice animation: to table / to dice tray";
          // under Show the dice, indented, greyed while the dice are not shown (Mark, 14 Dec 2026: sub-options clearly marked)
          ButtonGroup bg = new ButtonGroup(); boolean shown = ViewOptions.on(ViewOptions.Opt.COMBAT_WINDOW);
          for (boolean table : new boolean[] { true, false }) {
            JRadioButtonMenuItem it = new JRadioButtonMenuItem(SUB + I18n.t(table ? "ui.diceWhere.TABLE" : "ui.diceWhere.TRAY"), ViewOptions.on(o) == table);
            it.setEnabled(shown && !(table && ViewOptions.heavyOff(o)));   // light graphics: the dice go to the tray (Mark, 17 Dec 2026)
            if (table && ViewOptions.heavyOff(o)) it.setToolTipText(Tip.wrap(ViewOptions.lightTip()));
            it.addActionListener(ev -> ViewOptions.setQuiet(o, table)); bg.add(it); m.add(it);
          }
          continue;
        }
        if (o == ViewOptions.Opt.DICE_PREVIEW && extras) {   // Dice counts: one choice of three (Mark, 14 Dec 2026), so the
          // board game's pace can no longer be ticked against "Dice counts on combat targets"
          if (m.getItemCount() > 0) m.addSeparator();
          JMenuItem head = new JMenuItem(I18n.t("ui.diceCounts")); head.setEnabled(false); m.add(head);
          boolean pace = ViewOptions.on(ViewOptions.Opt.TABLE_PACE), shown = !pace && ViewOptions.on(o);
          ButtonGroup bg = new ButtonGroup();
          String[] keys = { "ui.diceCounts.SHOWN", "ui.diceCounts.HIDDEN", "ui.diceCounts.PACE" };
          for (int k = 0; k < 3; k++) {
            final int kk = k;
            JRadioButtonMenuItem it = new JRadioButtonMenuItem(SUB + I18n.t(keys[k]), k == 0 ? shown : k == 1 ? !pace && !shown : pace);
            if (k == 2) it.setToolTipText(Tip.wrap(I18n.t("ui.diceCounts.PACE.tip")));
            it.addActionListener(ev -> { ViewOptions.setQuiet(ViewOptions.Opt.TABLE_PACE, kk == 2); ViewOptions.setQuiet(o, kk == 0); board.repaint(); });
            bg.add(it); m.add(it);
          }
          m.addSeparator();
          continue;
        }
        if (o == ViewOptions.Opt.TABLE_PACE) continue;   // (in Dice counts above)
        if (o == ViewOptions.Opt.TOOLTIPS && ViewOptions.unitSummary) {   // core v0.224.0: Unit summary on hover, on/off
          JCheckBoxMenuItem it = new JCheckBoxMenuItem(I18n.t("ui.unitDetails.summary"), ccue.ui.UnitDetails.summary());
          it.setToolTipText(Tip.wrap(I18n.t("ui.unitDetails.summaryTip")));
          it.addActionListener(ev -> { ViewOptions.setUnitSummary(it.isSelected()); repaint(); });
          m.add(it); m.addSeparator();
          continue;
        }
        if (o == ViewOptions.Opt.SOUND || o == ViewOptions.Opt.TOOLTIPS) {   // one choice of three each, in place of two ticks
          // that could contradict each other (Mark, 14 Dec 2026), as in Preferences
          boolean snd = o == ViewOptions.Opt.SOUND;
          ViewOptions.Opt second = snd ? ViewOptions.Opt.SOUND_KEY_ONLY : ViewOptions.Opt.HOVER_MINIMAL;
          int now = !ViewOptions.on(o) && !(!snd && ViewOptions.on(second)) ? 2 : ViewOptions.on(second) ? 1 : 0;
          // Unit details (core UnitDetails): With Shift key (Summary + Shift), On hover (Full), Off; k 1 is "second" on
          String[] keys = snd ? new String[] { "ui.sound.ON", "ui.sound.KEY", "ui.sound.OFF" } : new String[] { "ui.unitDetails.HOVER", "ui.unitDetails.SHIFT", "ui.unitDetails.OFF" };
          JMenuItem head = new JMenuItem(I18n.t(snd ? "ui.sound.head" : "ui.unitDetails.label")); head.setEnabled(false); m.add(head);
          if (!snd) head.setToolTipText(Tip.wrap(I18n.t("ui.unitDetails.tip")));
          ButtonGroup bg = new ButtonGroup();
          for (int k = 0; k < 3; k++) {
            final int kk = k;
            JRadioButtonMenuItem it = new JRadioButtonMenuItem(SUB + I18n.t(keys[k]), k == now);
            it.addActionListener(ev -> { ViewOptions.setQuiet(o, kk != 2); ViewOptions.setQuiet(second, kk == 1);
              if (!snd) ccue.ui.UnitDetails.set(kk == 1 ? ccue.ui.UnitDetails.Mode.SHIFT : kk == 0 ? ccue.ui.UnitDetails.Mode.HOVER : ccue.ui.UnitDetails.Mode.OFF);
              repaint(); });
            if (!snd && k == 0) { bg.add(it); continue; }   // On hover goes after With Shift key
            bg.add(it); m.add(it);
            if (!snd && k == 1) m.add(bg.getElements().nextElement());
          }
          m.addSeparator();
          continue;
        }
        if (o == ViewOptions.Opt.SOUND_KEY_ONLY || o == ViewOptions.Opt.HOVER_MINIMAL) continue;   // (in the choices above)
        if (o == ViewOptions.Opt.LABELS || o == ViewOptions.Opt.V5) continue;   // in the Pieces sub-menu
        if (o == ViewOptions.Opt.FIGURES) {   // Pieces: Blocks, Figures or Labels (#323): the one in use ticked, as the other
          // one-of-several choices here (Mark, 13 Nov 2026: "Maybe a tick by the selected one would be better?"; greyed means unavailable)
          JMenu pm = new JMenu(I18n.t("ui.pieces")); ButtonGroup pg = new ButtonGroup();
          for (String mode : ViewOptions.pieceModes()) {
            JRadioButtonMenuItem pi = new JRadioButtonMenuItem(ViewOptions.pieceName(mode), mode.equals(ViewOptions.pieces()));
            if (ViewOptions.pieceTip(mode) != null) pi.setToolTipText(Tip.wrap(ViewOptions.pieceTip(mode)));   // the choice's detail (core "Pieces choices")
            if ("FIGURES".equals(mode) && ViewOptions.heavyOff(ViewOptions.Opt.FIGURES)) { pi.setEnabled(false); pi.setToolTipText(Tip.wrap(ViewOptions.lightTip())); }   // light graphics
            pi.addActionListener(ev -> { ViewOptions.setPieces(mode); board.repaint(); });
            pg.add(pi); pm.add(pi);
          }
          m.add(pm); continue;
        }
        ViewOptions.Opt parent = ViewOptions.PARENT.get(o);
        JCheckBoxMenuItem it = new JCheckBoxMenuItem((parent != null || o == ViewOptions.Opt.FIGURE_BASES ? SUB : "") + o.text(), o == ViewOptions.Opt.LOG_POINTERS && !ViewOptions.chosen(o) ? !c.otherPlayerConnected() : ViewOptions.on(o)); /* log pointers until chosen: on for a game by email (Mark, 22 Nov 2026) */
        if (parent != null) it.setEnabled(ViewOptions.on(parent));   // a sub-option: only with its parent on (Mark, 14 Dec 2026)
        if (o == ViewOptions.Opt.FIGURE_BASES) it.setEnabled(ViewOptions.on(ViewOptions.Opt.FIGURES));   // figures only: greyed otherwise
        if ((o == ViewOptions.Opt.TILT || parent == ViewOptions.Opt.TILT) && !ViewOptions.tiltView()) { it.setEnabled(false); it.setToolTipText(Tip.wrap(I18n.t("ui.tilt.notThisView"))); }   // Blocks and Figures only (core v0.232.0)
        if (ViewOptions.heavyOff(o) || parent != null && ViewOptions.heavyOff(parent)) {   // light graphics (Mark, 17 Dec 2026: "turn off and
          // grey out the option to switch it on"): off, greyed, the hover says why
          it.setEnabled(false); it.setToolTipText(Tip.wrap(ViewOptions.lightTip()));
        }
        it.addActionListener(ev -> ViewOptions.setQuiet(o, it.isSelected()));
        m.add(it);
        if (o == ViewOptions.Opt.PLACE_LABELS) {   // Place names during the game: Show / Hide (Mark, 10 Nov 2026, Q28)
          JMenu pn = new JMenu(I18n.t("ui.placeNames")); pn.setToolTipText(Tip.wrap(I18n.t("ui.placeNamesTip"))); ButtonGroup pg = new ButtonGroup();
          for (String mode : ViewOptions.PLACE_NAMES) {
            JRadioButtonMenuItem pi = new JRadioButtonMenuItem(I18n.t("ui.placeNames." + mode), mode.equals(ViewOptions.placeNames()));
            pi.addActionListener(ev -> { ViewOptions.setPlaceNames(mode); repaint(); }); pg.add(pi); pn.add(pi);
          }
          m.add(pn);
        }
      }
      JMenu m = in.apply(ViewOptions.Group.MOVE);
      JMenu dbl = new JMenu(I18n.t("ui.dblclick")); dbl.setToolTipText(Tip.wrap(I18n.t("ui.dblclickTip")));
      ButtonGroup dg = new ButtonGroup();
      for (String mode : ViewOptions.DOUBLE_CLICK_MODES) {
        JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.dblclick." + mode), mode.equals(ViewOptions.doubleClick()));
        it.addActionListener(ev -> ViewOptions.setDoubleClick(mode, false)); dg.add(it); dbl.add(it);
      }
      m.add(dbl);
      m = in.apply(ViewOptions.Group.CARDS);
      // Counter-Attack first in Cards and hands, and named for what it does (Mark, 3 Dec 2026: "counter attack option not
      // showing/accessible in the menu"; it was last, as "Counter-Attack overprint")
      JMenu co = new JMenu(I18n.t("ui.caOver")); co.setToolTipText(Tip.wrap(I18n.t("ui.caOverTip"))); ButtonGroup cg = new ButtonGroup();
      for (String mode : ViewOptions.CA_OVERPRINTS) {
        JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.caOver." + mode), mode.equals(ViewOptions.caOverprint()));
        it.addActionListener(ev -> { ViewOptions.setCaOverprint(mode); repaint(); }); cg.add(it); co.add(it);
      }
      m.insert(co, 0);
      JMenu hl = new JMenu(I18n.t("ui.handLayout")); hl.setToolTipText(Tip.wrap(I18n.t("ui.handLayoutTip")));
      ButtonGroup hg = new ButtonGroup();
      boolean coreHand = handWin.coreWin();   // In its own window first, ticked while the hand is out (core v0.261.2; Mark, 2 Jan 2027: "can't find hand window as a card option")
      for (String mode : coreHand ? ccue.ui.HandWin.choices(ViewOptions.HAND_LAYOUTS) : ViewOptions.HAND_LAYOUTS) {
        JRadioButtonMenuItem it = new JRadioButtonMenuItem(I18n.t("ui.handLayout." + mode), coreHand ? handWin.core().ticked(mode, ViewOptions.handLayout(), ccue.ui.HandWin.DEFAULT_OUT) : mode.equals(ViewOptions.handLayout()));
        it.addActionListener(ev -> chooseHandLayout(mode)); hg.add(it); hl.add(it);
      }
      m.add(hl);
      for (JMenu gm : groups.values()) {   // (no divider left at a menu's end)
        while (gm.getMenuComponentCount() > 0 && gm.getMenuComponent(gm.getMenuComponentCount() - 1) instanceof JSeparator) gm.remove(gm.getMenuComponentCount() - 1);
        if (gm.getItemCount() > 0) top.add(gm);
      }
      return top;
    };
    roll.addActionListener(e -> popAbove(displayMenu.get(), roll));
    JButton banner = new ccue.ui.ReadableButton(I18n.t("ui.panel.overrideBanners")); banner.addActionListener(e -> bannerOverride());
    for (JButton b : new JButton[] { flip, roll, banner, tour, sideButton, aids }) {   // long translations: smaller type, full text on hover
      b.setMargin(new Insets(2, 3, 2, 3));
      if (b.getFontMetrics(b.getFont()).stringWidth(b.getText()) > 100) b.setFont(b.getFont().deriveFont(10.5f));
      if (b.getToolTipText() == null) b.setToolTipText(Tip.wrap(b.getText()));
    }
    // the four used most stay as buttons; the rest are under "More"
    JButton more = new ccue.ui.ReadableButton(I18n.t("ui.panel.more"));
    more.setMargin(new Insets(2, 3, 2, 3));
    more.addActionListener(e -> {
      JPopupMenu m = new JPopupMenu(); lastManMenu = null; lastManPlay = null;
      { JMenuItem pa = new JMenuItem(aids.getText()); pa.addActionListener(ev -> aids.doClick()); m.add(pa); }   // (its button gave way to Rules OFF)
      // CCN 5.2: Display is a submenu of Game Options (Rolica playtest, 22 Nov 2026, [t3.5.153]: "Display - a sub of Game Options")
      if (!extras) { JMenu dm = new JMenu(I18n.t("ui.panel.display")); dm.setToolTipText(Tip.wrap(I18n.t("ui.panel.optsSession"))); for (Component x : displayMenu.get().getComponents()) dm.add(x); m.add(dm); m.addSeparator(); }
      if (extras) { JMenuItem rv = new JMenuItem(I18n.t("ui.review.open")); rv.setToolTipText(Tip.wrap(I18n.t("ui.review.openTip"))); rv.addActionListener(ev -> c.openReview()); m.add(rv); }   // #464
      // (Victory Banners by hand: More… › Manual, #282)
      for (JButton b : extras ? new JButton[] { flip, tour, sideButton } : new JButton[] { flip, sideButton }) { JMenuItem it = new JMenuItem(b.getText()); it.setEnabled(b.isEnabled()); it.setToolTipText(b.getToolTipText()); it.addActionListener(ev -> b.doClick()); m.add(it); }
      if (BattlefieldWindow.allowed()) { JCheckBoxMenuItem bw = new JCheckBoxMenuItem(I18n.t("ui.battleWin.menu"), battleWin.isOpen());   // #385 (not in v4's look)
        bw.setAccelerator(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_F6, v4Keys() ? InputEvent.SHIFT_DOWN_MASK : 0)); bw.setToolTipText(Tip.wrap(I18n.t("ui.battleWin.menuTip")));
        bw.addActionListener(ev -> battleWin.toggle()); m.add(bw); }
      if (ccue.ui.ChatPlace.installed()) m.add(ccue.ui.ChatPlace.submenu());   // where the chat sits (core v0.46.0; was Chat in its own window, Corunna, 16 Nov 2026, Nick)
      // (no Ask an AI… here: Mark, 19 Dec 2026, "remove ask an AI from this menu"; Help › Ask AI stays)
      JMenu opts = new JMenu(I18n.t("ui.panel.gameOptions"));   // the game's own options (solo hands, logging), for this game
      opts.setToolTipText(Tip.wrap(I18n.t("ui.panel.optsSession")));
      for (ViewOptions.Opt o : ViewOptions.GAME) { if (o == ViewOptions.Opt.QUICK_START || ViewOptions.locked(o) || ViewOptions.MATCH_TIES.contains(o)) continue; JCheckBoxMenuItem it = new JCheckBoxMenuItem(o.text(), o == ViewOptions.Opt.LOG_POINTERS && !ViewOptions.chosen(o) ? !c.otherPlayerConnected() : ViewOptions.on(o)); /* log pointers until chosen: on for a game by email (Mark, 22 Nov 2026) */ it.addActionListener(ev -> ViewOptions.setQuiet(o, it.isSelected())); opts.add(it); }
      opts.add(tieBreakMenu());
      m.add(opts);
      // GMT's rule book for this game's format (EPIC, Grand Battles), on GMT's website (Fan Creation Policy, 12 Dec 2026)
      if (c.game() != null && RuleBook.urls(c.game()) != null) { JMenuItem rb = new JMenuItem(I18n.t("ui.rules.title")); rb.setToolTipText(Tip.wrap(I18n.t("ui.rules.tip"))); rb.addActionListener(ev -> RuleBook.show(this, c.game())); m.add(rb); }
      if (c.game() != null && RuleBook.urls(c.game().soloRulesKey()) != null) { JMenuItem rb = new JMenuItem(RuleBook.title(c.game().soloRulesKey())); rb.addActionListener(ev -> RuleBook.show(this, c.game().soloRulesKey())); m.add(rb); }   // Power of Three
      // multiplayer: swap seats (a special: set your hand aside and play an empty seat on your side, then go back)
      Game gm = c.game();
      // the Community rules in play, in full (Mark, 22 Dec 2026: "not just in the rules engine and a tooltip")
      if (gm != null && CommunityRules.anyInPlay(gm)) { JMenuItem cr = new JMenuItem(I18n.t("ui.crules.menu")); cr.setToolTipText(Tip.wrap(I18n.t("ui.crules.menuTip"))); cr.addActionListener(ev -> CommunityRules.show(this, gm)); m.add(cr); }
      if (gm != null && Dispatches.on(gm)) { JMenuItem di = new JMenuItem(I18n.t("ui.dsp.menu")); di.setToolTipText(Tip.wrap(I18n.t("ui.dsp.menuTip"))); di.addActionListener(ev -> DispatchWindow.show(this)); m.add(di); }
      // no Restart here: starting again is offered only on the game-over window (Play again, Swap sides; core
      // standards, "Game over and what next"; Mark, 20 Nov 2026)
      // online (#361): Join a game… (rejoining: your own room first) and Get the game from… (a pull, greyed off the table)
      if (c.canJoinGame()) {
        JMenuItem jg = new JMenuItem(I18n.t("ui.browser.joinGame")); jg.setToolTipText(Tip.wrap(I18n.t("ui.intro.joinTip"))); jg.addActionListener(ev -> c.joinGame()); m.add(jg);
        JMenuItem gg = new JMenuItem(I18n.t("ui.module.getGame")); gg.setToolTipText(Tip.wrap(I18n.t("ui.module.getGameTip"))); gg.setEnabled(c.online()); gg.addActionListener(ev -> c.getGame()); m.add(gg);
      }
      if (CommandersGuide.applies(gm)) { JMenuItem gi = new JMenuItem(I18n.t("ui.panel.commandersGuide")); gi.setToolTipText(Tip.wrap(I18n.t("ui.panel.commandersGuideTip"))); gi.addActionListener(ev -> CommandersGuide.show(this, c)); m.add(gi); }
      if (gm != null && gm.players() >= 4) { JMenu seats = new JMenu(I18n.t("ui.module.hotSeat")); seats.setToolTipText(Tip.wrap(I18n.t("ui.module.hotSeatTip"))); c.seatsMenu(seats); m.add(seats); }
      // Manual (#282): play without the rules checking each move; its options in the same sub-menu, greyed while it is off
      if (gm != null && gm.historySize() > 0) {
        List<Side> mine = new ArrayList<>(); for (Side sd : Side.values()) if (c.canAct(sd) && (c.playerSide() == null || c.playerSide() == sd)) mine.add(sd);
        boolean on = !mine.isEmpty() && gm.manual(mine.get(0));
        // Back to the rules, one click (core docs/standards.md, Mark, 16 Nov 2026, from CCA 0.1.56): while Manual is on it
        // stands on its own at the top of More…, and the sub-menu holds only Manual's tools
        JMenu man = new JMenu(I18n.t(on ? "ui.manual.tools" : "ui.manual.menu"));
        JMenuItem play = new JMenuItem(I18n.t(on ? "ui.manual.end" : "ui.manual.play"));
        lastManMenu = on ? man : null; lastManPlay = on ? play : null;
        play.setToolTipText(Tip.wrap(I18n.t(on ? "ui.manual.endTip" : "ui.manual.playTip")));
        play.setEnabled(!mine.isEmpty() && gm.phase() != Game.Phase.OVER);
        play.addActionListener(ev -> setManual(mine, !on));
        if (on) { m.insert(play, 0); m.insert(new JPopupMenu.Separator(), 1); }
        else { man.add(play); man.addSeparator(); }
        // Save scenario (Mark, 20 Nov 2026: "adjacent to manual before a game starts, saves without players"; Full module
        // only): the battle as it stands, with any changes made in Manual, as a scenario of the player's own
        if (c.canSaveScenario()) {
          JMenuItem ss = new JMenuItem(I18n.t("ui.scenario.save")); ss.setToolTipText(Tip.wrap(I18n.t(gm.beforeFirstCard() ? "ui.scenario.saveTip" : "ui.scenario.saveLate")));
          ss.setEnabled(gm.beforeFirstCard()); ss.addActionListener(ev -> c.saveScenario());
          if (on) m.insert(ss, 1); else { man.add(ss); man.addSeparator(); }
        }
        // stage 2 (#282): dice, cards and banners by hand, greyed while Manual is not in use
        Side ms = mine.isEmpty() ? null : mine.get(0);
        JMenuItem rollDice = new JMenuItem(I18n.t("ui.manual.rollDice")); rollDice.setToolTipText(Tip.wrap(I18n.t("ui.manual.rollDiceTip")));
        rollDice.addActionListener(ev -> { Integer n = askDice(1); if (n != null) overrideWithReason("ROLL", String.valueOf(n), "0", "0"); });
        JMenuItem draw = new JMenuItem(I18n.t("ui.manual.draw")); draw.addActionListener(ev -> overrideWithReason("DRAW", ms.name()));
        JMenuItem fromDiscard = new JMenuItem(I18n.t("ui.manual.fromDiscards"));
        fromDiscard.setEnabled(on && !gm.discardPile().isEmpty());
        fromDiscard.addActionListener(ev -> {
          List<Card> pile = new ArrayList<>(new LinkedHashSet<>(gm.discardPile())); List<String> names = new ArrayList<>(); for (Card cd : pile) names.add(I18n.text().card(cd));
          Object pick = JOptionPane.showInputDialog(this, I18n.t("ui.manual.fromDiscardsAsk"), I18n.t("ui.manual.fromDiscards"), JOptionPane.QUESTION_MESSAGE, null, names.toArray(), names.isEmpty() ? null : names.get(names.size() - 1));
          if (pick != null) overrideWithReason("CARD", ms.name(), pile.get(names.indexOf(pick.toString())).name());
        });
        JMenuItem discard = new JMenuItem(I18n.t("ui.manual.discardRandom")); discard.addActionListener(ev -> overrideWithReason("DISCARD", ms.name()));
        man.add(rollDice); man.add(draw); man.add(fromDiscard); man.add(discard);
        man.addSeparator();
        List<JMenuItem> tools = new ArrayList<>(Arrays.asList(rollDice, draw, discard));
        for (Side bs : Side.values()) for (int dlt : new int[] { 1, -1 }) {
          JMenuItem bi = new JMenuItem(I18n.t(dlt > 0 ? "ui.manual.bannerAdd" : "ui.manual.bannerRemove", I18n.side(gm, bs)));
          bi.addActionListener(ev -> overrideWithReason("BANNER", bs.name(), String.valueOf(dlt)));
          if (dlt < 0) bi.setEnabled(on && gm.banners(bs) > 0); else tools.add(bi);
          man.add(bi);
        }
        for (JMenuItem t : tools) t.setEnabled(on);
        // hand corrections (#167, Mark, 10 Nov 2026): draw a card, or discard one at random, when a hand is short or long by
        // mistake; logged as overrides, for test and unlocked games (not in a competitive game)
        // (ANSWERS_1110, Mark, 10 Nov 2026: every player's hand, and in a competitive game by agreement: the opponent
        // approves each correction first, as a catch-up)
        boolean every = gm.option("ANSWERS_1110");   // (Corps Commanders' and Tactician hands: More… › Manual)
        if ((every || !gm.option("COMPETITIVE")) && (c.canAct(Side.TOP) || c.canAct(Side.BOTTOM))) {
          JMenu fix = new JMenu(I18n.t("ui.panel.handFix")); fix.setToolTipText(Tip.wrap(I18n.t(every ? "ui.panel.handFixTipAll" : "ui.panel.handFixTip")));
          for (Side s : Side.values()) {
            String sn = s.name(), name = I18n.side(gm, s);
            JMenuItem dr = new JMenuItem(I18n.t("ui.panel.fixDraw", name)); dr.addActionListener(ev -> overrideWithReason("DRAW", sn)); fix.add(dr);
            JMenuItem di = new JMenuItem(I18n.t("ui.panel.fixDiscard", name)); di.addActionListener(ev -> overrideWithReason("DISCARD", sn)); fix.add(di);
            for (String seat : Overrides.handFixSeats(gm)) {   // the Corps Commanders' hands, the sub-commander's
              String who = name + " \u2013 " + I18n.t("seat." + seat), at = "@" + seat;
              JMenuItem sd = new JMenuItem(I18n.t("ui.panel.fixDraw", who)); sd.addActionListener(ev -> overrideWithReason("DRAW", sn, at)); fix.add(sd);
              JMenuItem sx = new JMenuItem(I18n.t("ui.panel.fixDiscard", who)); sx.addActionListener(ev -> overrideWithReason("DISCARD", sn, at)); fix.add(sx);
            }
            if (gm.gmtDeck()) {
              java.util.List<String> ts = every ? Overrides.tacFixSeats(gm, s) : java.util.Collections.singletonList("CIC");
              for (String seat : ts) {   // each seat's Tactician cards (never a Grand Battle CIC's: he draws none)
                boolean own = every && (ts.size() > 1 || !"CIC".equals(seat));
                String who = own ? name + " \u2013 " + I18n.t("seat." + seat) : name;
                String[] dArgs = own ? new String[] { sn, "TAC", "@" + seat } : new String[] { sn, "TAC" };
                JMenuItem dt = new JMenuItem(I18n.t("ui.panel.fixDrawTac", who)); dt.addActionListener(ev -> overrideWithReason("DRAW", dArgs)); fix.add(dt);
                JMenuItem xt = new JMenuItem(I18n.t("ui.panel.fixDiscardTac", who)); xt.addActionListener(ev -> overrideWithReason("DISCARD", dArgs)); fix.add(xt);
              }
            }
            if (s == Side.TOP) fix.addSeparator();
          }
          fix.setEnabled(on); man.add(fix);   // in Manual (#282 stage 3): greyed while Manual is off
        }
        // Manual's own options (local, this player's), greyed while Manual is off
        man.addSeparator();
        for (ViewOptions.Opt o : new ViewOptions.Opt[] { ViewOptions.Opt.MANUAL_CORRECTION, ViewOptions.Opt.CLICK_O_MATIC, ViewOptions.Opt.MANUAL_HINTS, ViewOptions.Opt.MANUAL_HOVER }) {
          JCheckBoxMenuItem it = new JCheckBoxMenuItem(o.text(), o == ViewOptions.Opt.LOG_POINTERS && !ViewOptions.chosen(o) ? !c.otherPlayerConnected() : ViewOptions.on(o)); /* log pointers until chosen: on for a game by email (Mark, 22 Nov 2026) */
          it.setEnabled(on && (o == ViewOptions.Opt.MANUAL_CORRECTION || !ViewOptions.on(ViewOptions.Opt.MANUAL_CORRECTION)));
          it.addActionListener(ev -> { ViewOptions.setQuiet(o, it.isSelected()); board.repaint(); refresh(); });
          man.add(it);
        }
        m.add(man);
      }
      // optional rules, changed during the game as a logged override (scenario and deck stay as chosen), and catch-up: the
      // side whose turn has just ended completes it, until the other side plays its Command card (core InGameRules, v0.225.0)
      if (gm != null) {
        // 12 Days showed the submenu even with nothing in it: kept so (Mark, 31 Dec 2026: leave 12 Days alone)
        if (!ViewOptions.logWindow && Overrides.changeableOptions(gm).isEmpty()) { JMenu none = new JMenu(I18n.t("ui.panel.optionalRules")); none.setToolTipText(Tip.wrap(I18n.t("ui.panel.optionalRulesTip"))); m.add(none); }
        ccue.ui.InGameRules.addTo(m, new ccue.ui.InGameRules.Host() {
          public String t(String key, Object... args) { return I18n.t(key, args); }
          public List<String> changeable() { return new ArrayList<>(Overrides.changeableOptions(gm)); }
          public String label(String o) { return I18n.t(Overrides.optKey(o)); }
          public boolean on(String o) { return gm.option(o); }
          public void change(String o, boolean to) { overrideWithReason("OPTION", o, to ? "1" : "0"); }
          public String catchUpSide() { Side cu = gm.catchUpSide(); return I18n.side(gm, cu != null ? cu : gm.active().other()); }
          public boolean catchUpPossible() {   // greyed out when there is nothing left to complete (Rolica playtest)
            Side cu = gm.catchUpSide(); if (cu == null || !c.canAct(cu)) return false;
            // a quick copy, not a replay of the game each time the menu opens
            return gm.tryOn(java.util.Collections.singletonList(new Action(Action.Type.OVERRIDE, cu.name(), "CATCHUP", "?"))).catchingUp();
          }
          public void catchUp() { overrideWithReason("CATCHUP"); }
        });
        // a game with secure dice: the dice service's record of it (every roll and draw, re-rolls highlighted)
        // a standing "skip First Strike" choice of a side this player plays: take it back
        for (Side s : Side.values()) if (c.canAct(s) && gm.firstStrikeSkipMode(s) > 0) {
          JMenuItem fs = new JMenuItem(I18n.t("ui.panel.fsAskAgain", I18n.side(gm, s)));
          fs.addActionListener(ev -> act(new Action(Action.Type.SETTING, s.name(), "FS_ASK")));
          m.add(fs);
        }
        // every roll and draw of the game, each with its battle log line (Mark, 20 Nov 2026)
        if (gm.secureGame() || gm.diceGame() != null) { JMenuItem au = new JMenuItem(I18n.t("ui.dice.menu")); au.addActionListener(ev -> DiceRecord.open(this)); m.add(au); }
      }
      if (gm != null && !extras && gm.phase() != Game.Phase.OVER && (c.canAct(Side.TOP) || c.canAct(Side.BOTTOM))) {   // standing instructions (audit fix 6)
        JMenuItem si = new JMenuItem(I18n.t("ui.standing.menu")); si.setToolTipText(Tip.wrap(I18n.t("ui.standing.menuTip")));
        si.addActionListener(ev -> standingDialog()); m.add(si);
      }
      if (gm != null) {   // for bug reports (Mark, 5 Nov 2026): the last actions, the decision in hand and the whole record, to paste
        JMenuItem dbg = new JMenuItem(I18n.t("ui.panel.copyDebug")); dbg.setToolTipText(Tip.wrap(I18n.t("ui.panel.copyDebugTip")));
        dbg.addActionListener(ev -> {
          Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(debugText(gm)), null);
          flash(I18n.t("ui.panel.copiedDebug"));
        });
        m.add(dbg);
        if (comment != null && gm.historySize() > 0) {   // a comment on the action just made (Mark, 15 Nov 2026)
          JMenuItem cm = new JMenuItem(I18n.t("ui.comment.menu")); cm.setToolTipText(Tip.wrap(I18n.t("ui.comment.menuTip")));
          cm.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_J, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()));
          cm.addActionListener(ev -> comment.run());
          m.add(cm);
        }
        if (reportIssue != null) {
          JMenuItem rep = new JMenuItem(I18n.t("ui.panel.reportIssue")); rep.setToolTipText(Tip.wrap(I18n.t("ui.panel.reportIssueTip")));
          rep.addActionListener(ev -> reportIssue.accept(debugText(gm)));
          m.add(rep);
        }
      }
      JPopupMenu show = m;
      // Rules OFF (Mark, 17 Nov 2026): More becomes the Manual More: the correction tools at the top level, the game's
      // own menu one level down
      if (lastManMenu != null && gm != null && board.myManual()) {
        JPopupMenu mm = new JPopupMenu();
        if (board.rulesOffTools()) {
          JCheckBoxMenuItem ob = new JCheckBoxMenuItem(I18n.t("ui.rulesOff.offBoard"), OffBoardWindow.isOpen());
          ob.setToolTipText(Tip.wrap(I18n.t("ui.rulesOff.offBoardTip"))); ob.addActionListener(ev -> OffBoardWindow.toggle(this)); mm.add(ob);
          JMenu counters = new JMenu(I18n.t("ui.rulesOff.counters"));
          for (Side cs : Side.values()) for (String k : new String[] { "IRONWILL", "GUERRILLA" }) {
            int now = "IRONWILL".equals(k) ? gm.ironWill(cs) : gm.guerrilla(cs);
            JMenu sub = new JMenu(I18n.t("ui.rulesOff.counter." + k, I18n.side(gm, cs), now));
            JMenuItem plus = new JMenuItem("+1"); plus.addActionListener(ev -> overrideWithReason("MARKER", k, cs.name(), "1")); sub.add(plus);
            JMenuItem minus = new JMenuItem("\u22121"); minus.setEnabled(now > 0); minus.addActionListener(ev -> overrideWithReason("MARKER", k, cs.name(), "-1")); sub.add(minus);
            counters.add(sub);
          }
          mm.add(counters);
          mm.addSeparator();
        }
        for (Component comp : lastManMenu.getMenuComponents()) mm.add(comp);
        m.remove(lastManMenu); if (lastManPlay != null) { int i = m.getComponentIndex(lastManPlay); m.remove(lastManPlay); if (i >= 0 && i < m.getComponentCount() && m.getComponent(i) instanceof JPopupMenu.Separator) m.remove(i); }
        JMenu rest = new JMenu(I18n.t("ui.rulesOff.gameMenu"));
        for (Component comp : m.getComponents()) rest.add(comp);
        mm.addSeparator(); mm.add(rest);
        show = mm;
      }
      popAbove(show, more);
    });
    displayBtn = roll; moreBtn = more;
    JPanel undoRedo = new JPanel(new GridLayout(1, 2, 3, 0)); undoRedo.setOpaque(false);   // the same size side by side
    undoRedo.add(undo); undoRedo.add(redo);
    if (ViewOptions.panelResetNotes) {   // the full build: Reset and Battle notes as well, as in Ancients (all five games
      // match; coordinator, 1 Jan 2027). Reset is the prompt's own (core BackReset), greyed with the same reasons.
      p.setLayout(new GridLayout(3, 2, 4, 4));
      panelReset.addActionListener(e -> { if (c.game() == null || c.replayingLog() || tourStep >= 0) return; clearChoices(); ccue.ui.BackReset.reset(backResetHost); refresh(); board.repaint(); });
      panelNotes.addActionListener(e -> { if (c.game() != null) BattleNotes.toggle(this, c.game()); });
      panelNotes.setToolTipText(Tip.wrap(I18n.t("ui.module.menuBattleNotes")));
      for (JButton b : new JButton[] { panelReset, panelNotes }) { b.setMargin(new Insets(2, 4, 2, 4)); b.setFocusable(false); }
      panelReset.setName("coach.reset"); panelNotes.setName("coach.battleNotes");
      fitLabel(panelReset, I18n.t("ui.panel.resetPhase")); fitLabel(panelNotes, I18n.t("ui.panel.battleNotes"));
      p.add(undoRedo); p.add(panelReset); p.add(roll); p.add(more); p.add(rulesBtn); p.add(panelNotes);
    } else {
      p.setLayout(new GridLayout(2, 2, 4, 4));   // Undo and Player Aids; Display and More...
      p.add(undoRedo); p.add(rulesBtn); p.add(roll); p.add(more);
    }
    return p;
  }

  /** A panel button's words kept whole at any width (as core RulesOffButton): smaller type down to 9 pt, then two lines
   *  ("Note sulla battaglia" is wider than a cell at 1440 x 875). */
  static void fitLabel(JButton b, String words) {
    Runnable fit = () -> {
      Font base = UIManager.getFont("Button.font"); if (base == null) base = b.getFont();
      Insets bi = b.getInsets(); int room = b.getWidth() - bi.left - bi.right - 6;
      Font f = base; b.setText(words);
      if (room > 20) while (f.getSize2D() > 9f && b.getFontMetrics(f).stringWidth(words) > room) f = f.deriveFont(f.getSize2D() - 0.5f);
      b.setFont(f);
      if (room > 20 && b.getFontMetrics(f).stringWidth(words) > room) {
        StringBuilder t = new StringBuilder("<html><center>"); boolean first = true;
        for (String l : ccue.ui.TextFit.lines(b.getFontMetrics(f), words, room)) { t.append(first ? "" : "<br>").append(l.replace("&", "&amp;").replace("<", "&lt;")); first = false; }
        b.setText(t.append("</center></html>").toString());
      }
    };
    b.addComponentListener(new java.awt.event.ComponentAdapter() { @Override public void componentResized(java.awt.event.ComponentEvent e) { fit.run(); } });
    if (b.getToolTipText() == null) b.setToolTipText(Tip.wrap(words));
  }
  /** The menu shortcut key (Cmd on the Mac, else Ctrl); Ctrl where there is no screen (a film made headless). */
  static int menuMask() { try { return Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx(); } catch (HeadlessException e) { return InputEvent.CTRL_DOWN_MASK; } }
  /** The hover on Undo and Redo: what each would do now, or why it can't (Mark, 15 Nov 2026). */
  /** The named commander's Leader portrait (art ldr_NAT_Name.png) where the scenario gives no portrait (Mark's MD15
   *  game, 30 Nov 2026: "supposed to be Napoleon vs Wellington. Why generic leader icons then?"): his name without
   *  accents or spaces, his own army's art first, then any army's (Blücher is ldr_PRU_Blucher), with the few names
   *  the art spells otherwise. Null when there is none. */
  /** The side's commander in chief as the side bar shows him: the scenario's portrait (the historical one with that
   *  option), else his Leader picture by name; null when there is neither (Classic Vassal's hand buttons then keep v4's
   *  own; Mark, Vimeiro c5d88b [t5.5.124]: "the hand window buttons could now use the CiC portraits"). */
  public static BufferedImage commanderPortrait(Game g, Side s) {
    if (g == null || g.scenario == null || s == null) return null;
    String pn = ViewOptions.on(ViewOptions.Opt.HISTORICAL_PORTRAITS) && g.scenario.historical.containsKey(s) ? g.scenario.historical.get(s) : g.scenario.portrait.get(s);
    BufferedImage por = pn != null ? Art.get(pn) : null;
    return por != null ? por : commanderPortrait(g.commander(s), g.scenario.sideNation.get(s));
  }
  static BufferedImage commanderPortrait(String name, Nation n) {
    if (name == null || name.trim().isEmpty()) return null;
    String k = java.text.Normalizer.normalize(name.trim(), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace(' ', '_');
    String file = PORTRAIT_ALIAS.getOrDefault(k, k.replace("_", ""));
    List<String> nats = new ArrayList<>(Arrays.asList("FRA", "ENG", "PRU", "AUS", "RUS", "SPA", "POL", "BAV", "DBL"));
    String own = n == null ? null : n == Nation.FRENCH ? "FRA" : n == Nation.BRITISH ? "ENG" : n == Nation.PRUSSIAN ? "PRU" : n == Nation.AUSTRIAN ? "AUS" : n == Nation.RUSSIAN ? "RUS" : n == Nation.SPANISH ? "SPA" : null;
    String twin = namesake(name, n);
    if (twin != null) return Art.get("ldr_" + own + "_" + twin + ".png");   // his own picture, never his namesake's in another army
    if (own != null) { nats.remove(own); nats.add(0, own); }
    for (String c : nats) { BufferedImage im = Art.get("ldr_" + c + "_" + file + ".png"); if (im != null) return im; }
    return null;
  }
  /**
   * Commanders who share a name with a general of another army (Mark, 4 Dec 2026, P406 Halle: "seems likes you've picked
   * the wrong Eugene portraits - a french one rather than a prussian"): "NAT:Name" (the name as the scenario writes it,
   * accents dropped, spaces as _) to his own picture (ldr_NAT_File.png). Such a commander never borrows another army's
   * picture or the namesake's Leaders of Honor portrait: Duke Eugen of Württemberg (1758-1822), the Prussian reserve's
   * commander at Halle in 1806, is not Eugène de Beauharnais, nor his nephew Eugen (1788-1857) of the Russian army.
   */
  static final Map<String, String> NAMESAKE = new HashMap<>();
  static { NAMESAKE.put("PRU:Eugene", "EugenWurttemberg"); NAMESAKE.put("PRU:Eugen", "EugenWurttemberg"); NAMESAKE.put("PRU:Eugene_of_Wurttemberg", "EugenWurttemberg");
    NAMESAKE.put("RUS:Eugene_of_Wurttemberg", "Wurttemberg"); NAMESAKE.put("RUS:Eugen", "Wurttemberg"); NAMESAKE.put("RUS:Eugene", "Wurttemberg"); }
  /** His own picture's file name part when he has a namesake in another army ({@link #NAMESAKE}), else null. */
  static String namesake(String name, Nation n) {
    if (name == null || n == null || n == Nation.FRENCH) return null;
    String k = java.text.Normalizer.normalize(name.trim(), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace(' ', '_');
    return NAMESAKE.get(GameFilm.nat(n) + ":" + k);
  }
  static final Map<String, String> PORTRAIT_ALIAS = new HashMap<>();
  static { PORTRAIT_ALIAS.put("Wellesley", "Wellington"); PORTRAIT_ALIAS.put("Victor", "VictorPerrin"); PORTRAIT_ALIAS.put("Joseph_I", "JosephBonaparte"); PORTRAIT_ALIAS.put("Prince_of_Orange", "PrinceOfOrange"); PORTRAIT_ALIAS.put("Gouvion_Saint-Cyr", "GouvionSaint-Cyr"); PORTRAIT_ALIAS.put("Saint-Cyr", "GouvionSaint-Cyr"); PORTRAIT_ALIAS.put("Raevski", "Raevsky"); PORTRAIT_ALIAS.put("Sacken", "Osten-Sacken"); PORTRAIT_ALIAS.put("de_Tolly", "Barclay"); PORTRAIT_ALIAS.put("Barclay_de_Tolly", "Barclay"); PORTRAIT_ALIAS.put("La_Romana", "Romana");
    PORTRAIT_ALIAS.put("Dokhturov", "Doctorov"); PORTRAIT_ALIAS.put("Archduke_Charles", "Charles"); PORTRAIT_ALIAS.put("Andre_Massena", "Massena"); PORTRAIT_ALIAS.put("Gregorio_de_la_Cuesta", "Cuesta"); }
  void undoRedoTips(Game g, boolean canUndo) {
    String keys = I18n.t("ui.undo.keys", GamePanel.menuMask() == InputEvent.META_DOWN_MASK ? "Cmd" : "Ctrl");
    String last = lastStepText(g);
    String u;
    if (board.hasTentative()) u = tip(I18n.t("ui.undo.name") + "  (" + keys + ")", I18n.t("ui.undo.tentative", I18n.piece(g, g.piece(board.pendingId))), I18n.t("ui.undo.rule"));
    else if (canUndo) u = tip(I18n.t("ui.undo.name") + "  (" + keys + ")", I18n.t("ui.undo.takesBack", last), I18n.t("ui.undo.rule"));
    else {
      String why = c.undoWhyNot();
      if (why == null || why.isEmpty()) why = I18n.t(g.historySize() <= 1 ? "ui.undo.nothing" : "ui.panel.noUndo");
      u = tip(I18n.t("ui.undo.name") + "  (" + keys + ")", why, I18n.t("ui.undo.rule"));
    }
    undo.setToolTipText(u);
    int n = c.redoSteps();
    boolean mac = GamePanel.menuMask() == InputEvent.META_DOWN_MASK;
    String rk = "  (" + I18n.t(mac ? "ui.redo.keysMac" : "ui.redo.keys") + ")";
    redo.setToolTipText(n > 0 ? tip(I18n.t("ui.redo.name") + rk, I18n.t(n == 1 ? "ui.redo.one" : "ui.redo.many", n), I18n.t("ui.redo.rule"))
                              : tip(I18n.t("ui.redo.name") + rk, I18n.t("ui.redo.none"), I18n.t("ui.redo.rule")));
  }
  static String tip(String head, String line, String note) {
    return "<html><div style='width:300px'><b>" + esc(head) + "</b><br>" + esc(line) + "<br><span style='color:#666'>" + esc(note) + "</span></div></html>";
  }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
  /** The last step's first log line, in the player's language ("–" before the first). */
  static String lastStepText(Game g) {
    int step = g.historySize() - 1; List<Msg> ms = g.logMsgs();
    for (int i = 0; i < ms.size(); i++) if (g.logStep(i) == step) { try { return I18n.r(g, ms.get(i)).replaceAll("<[^>]+>", "").trim(); } catch (RuntimeException e) { break; } }
    return "–";
  }
  /** Undo's and Redo's icon: a turning arrow, drawn so the two are mirror images (no font has both the same). */
  static final class TurnArrow implements Icon {
    final boolean redo;
    TurnArrow(boolean redo) { this.redo = redo; }
    @Override public int getIconWidth() { return 20; }
    @Override public int getIconHeight() { return 16; }
    @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.translate(x, y);
      if (redo) { g.translate(20, 0); g.scale(-1, 1); }   // Redo: Undo's mirror image
      g.setColor(c.isEnabled() ? c.getForeground() : UIManager.getColor("Button.disabledText") != null ? UIManager.getColor("Button.disabledText") : Color.GRAY);
      g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      // a back-turning arrow: from the right, over the top, down to the left, the head pointing left
      Path2D p = new Path2D.Double();
      p.moveTo(16, 13); p.curveTo(17.5, 7, 13, 3.5, 9, 3.5); p.lineTo(5, 3.5);
      g.draw(p);
      Path2D h = new Path2D.Double(); h.moveTo(8, 0.5); h.lineTo(4, 3.5); h.lineTo(8, 6.5);
      g.draw(h);
      g.dispose();
    }
  }

  public BoardCanvas board() { return board; }

  /** Rebuild everything from the engine state. */
  /** The game's step when a hand card's enlargement was last checked. */
  private int zoomStep = -1;
  /** Stepping through the computer's turn (core BotStepBar), or null. */
  ccue.ui.BotStepBar botBar;
  public void refresh() {
    c.beforeRefresh();
    BannerTrack.refreshAll();
    if (botBar != null) botBar.refresh();
    refreshRulesButton(); OffBoardWindow.refresh(this);
    {   // a step taken: a hand card's enlargement goes, as the card may have left the hand under a pointer that has not
        // moved (Rolica playtest, Mark, 13 Nov 2026, [t16.4.392]: a Tactician card double-clicked "played the card but
        // left a copy (image) on the rack"), or a prompt's card button gone; moving the pointer brings it back
      Game zg = c.game(); int st = zg == null ? -1 : zg.historySize();
      if (st != zoomStep) { zoomStep = st; Object k = Magnifier.key(); if (k instanceof String && java.util.regex.Pattern.matches("(tac|hand|prompttac|choose).*", (String) k)) Magnifier.hide(); }
    }
    if (drawEndTurn >= 0) SwingUtilities.invokeLater(this::passEndWindow);
    if (c.stepWaiting() == null) { autoAnswerInPlace(); autoRetreat(); autoEndOrders(); }
    // a card set on a unit and never played goes back to the hand at the turn's end (Mark, 15 Nov 2026: one stayed on its
    // unit across the turn's end until an undo: the turn was only checked when a card was set)
    if (c.game() != null) { armedTurnCheck(c.game()); armedUndoCheck(c.game()); resetArmedOnCombatChange(c.game()); syncArmedCards(c.game()); }
    autoUpgrade();
    if (honors != null) honors.update();
    cards.refresh();
    DispatchWindow.announce(this);
    // the dice taken in first, so the sounds follow the board's own times (review of 14 Dec 2026, finding 10)
    if (c.game() != null) { boolean jump = board.jumpNow(); board.animateNewRolls(); Sounds.update(c.game(), board.firstHitsAt(), jump); noteLogHold(c.game()); board.animateMoves(); watchBanners(c.game()); }
    Game g = c.game();
    battleWin.sync(g != null);
    diceTray.update();
    if (g == null) return;
    battleWin.follow(g);
    autoTakeCommand(g);
    CardFaces.use(g);
    if (!tourShown && g.historySize() == 0 && extras && c.tourWanted()) { tourShown = true; tourStep = 0; }
    guideOnce(g);   // a game set out for its tour, not yet started
    if (g.turn() != turnSeen) { turnSeen = g.turn(); rollsAtTurnStart = g.rolls.size(); board.trackTurn(); }
    // replaying a log (Mark, 3 Nov 2026): a player sees it from their own side, never turned automatically; anyone else
    // starts with the French at the top and may turn it by hand
    boolean replay = c.replayingLog();
    if (replay && !replayView) {
      replayView = true;
      Side mine = c.playerSide();
      Side french = null; for (Side sd : Side.values()) if (g.scenario.sideNation.get(sd) == Types.Nation.FRENCH) french = sd;
      board.setFlipped(mine != null ? mine == Side.TOP : french == Side.BOTTOM);
    }
    if (!replay) replayView = false;
    // solo and hot-seat: the side to play always has its baseline at the bottom (Mark, 3 Nov 2026)
    // ... once the step that ended the turn has been shown, its dice landed and their hits fallen (review of 14 Dec 2026,
    // finding 9: the board turned round and the side bars switched while the turn's last dice were still tumbling)
    if (!replay && c.isHotSeat() && g.active() != null && board.flipped != (g.active() == Side.TOP)) {
      if (board.busy() && !flipForce) waitForShown();
      else board.setFlipped(g.active() == Side.TOP);
    }
    if (g.historySize() < passPlaySeen) handOver().reset();   // a new game, or one loaded: covered again for the side to decide
    passPlaySeen = g.historySize();
    handOver().refresh();
    boolean canFlip = c.isObserver() || (replay && c.playerSide() == null);
    flip.setEnabled(canFlip);
    flip.setToolTipText(Tip.wrap(I18n.t(canFlip ? "ui.panel.flipTip" : "ui.panel.flipPlayers")));
    // the left-hand bar is the side whose baseline is at the bottom of the screen; the other side's bar is on the right
    Side top = board.flipped ? Side.TOP : Side.BOTTOM;
    topBar.set(g, top); bottomBar.set(g, top.other());
    if (sidesRow.isVisible() == classicLook) { sidesRow.setVisible(!classicLook); leaders.setVisible(classicLook); sidesRow.getParent().revalidate(); }
    if (classicLook) leaders.repaint();
    Decision dd = g.decision();
    Side deciding = g.phase() == Game.Phase.OVER ? null : dd != null && dd.side != null ? dd.side : g.active();
    boolean tc = deciding != null && deciding != top, bc = deciding != null && deciding == top;
    // the bar of the side to decide opens once the step that handed it over has been shown (finding 9: the side bars
    // switched while the last dice still tumbled); a step undone or a game loaded switches at once
    boolean barsChange = tc != topBar.compact || bc != bottomBar.compact;
    if (barsChange && board.busy() && !flipForce && g.historySize() > barsSeen) waitForShown();
    else if (barsChange) { topBar.compact = tc; bottomBar.compact = bc; topBar.getParent().revalidate(); topBar.getParent().doLayout(); }
    if (!barsChange || !flipPending) barsSeen = g.historySize();
    sideButton.setToolTipText(Tip.wrap(I18n.t("ui.panel.youArePlaying", ScenarioBrowser.sideText(c.sideLabel()))));
    boolean canUndo = c.canUndo();
    undo.setEnabled(canUndo || board.hasTentative());
    redo.setEnabled(c.canRedo());
    undoRedoTips(g, canUndo);
    if (ViewOptions.panelResetNotes) {   // the panel's Reset: as the prompt's, greyed with the reason when it can do nothing
      boolean on = !c.replayingLog() && tourStep < 0 && ccue.ui.BackReset.canReset(backResetHost);
      String why = c.undoWhyNot();
      panelReset.setEnabled(on);
      panelReset.setToolTipText(Tip.wrap(on ? I18n.t("ui.panel.resetPhaseTip") : backResetHost.nothingYet() ? I18n.t("ui.panel.resetPhaseNone") : why != null && !why.isEmpty() ? why : I18n.t("ui.panel.backLimit")));
    }
    afterRefresh.run();
    refreshPrompt();
    placeHands(); repaintHands(); table.repaint(); board.repaint(); board.updateTip();
    appendLog(g);
  }

  /** The host's header for the debug details (VASSAL: module, VASSAL, Java and OS versions, scenario). */
  /** The host's issue report (VASSAL: the shared UE issue tracker's CCN UE form), given the debug details; null stand-alone. */
  public static java.util.function.Consumer<String> reportIssue;
  /** Comment on the last action (Ctrl/Cmd+J, the battlefield's comment button, More…): set by the module. */
  public static Runnable comment;
  public static java.util.function.Supplier<String> debugHeader = () -> "CCN UE (stand-alone)";
  /** Run after each refresh (the module keeps VASSAL's own Undo button in step with this one). */
  public static Runnable afterRefresh = () -> { };
  /** The steps undone this session, for the bug report (set by the module). */
  public static java.util.function.Supplier<String> undoneText = () -> "";
  /** The computer opponent's reasons for its actions among the last 25 (#449), set by the module. */
  public static java.util.function.Function<Game, List<String>> botWhyText = g -> Collections.emptyList();
  static final int DEBUG_LINES = 25;
  /** Copy debug details: what the module and the game are, the decision in hand, the last log lines and every action. */
  public static String debugText(Game g) {
    StringBuilder sb = new StringBuilder(debugHeader.get()).append("\n\n");
    sb.append("Scenario: ").append(g.scenario.code).append(" ").append(g.scenario.name).append("\n");
    sb.append("Options: ").append(new TreeSet<>(g.options())).append("\n");
    sb.append("Turn ").append(g.turn()).append(", ").append(g.active()).append(", phase ").append(g.phase()).append("\n");
    Decision d = g.decision();
    if (d != null) sb.append("Decision: ").append(d.kind).append(" for ").append(d.side).append(d.msg != null ? " (" + d.msg.key + ")" : "").append("\n  options: ").append(d.options).append("\n");
    List<Msg> lm = g.logMsgs();
    sb.append("\nLast ").append(Math.min(DEBUG_LINES, lm.size())).append(" log lines:\n");
    for (Msg x : lm.subList(Math.max(0, lm.size() - DEBUG_LINES), lm.size())) {
      String t; try { t = I18n.r(g, x); } catch (RuntimeException e) { t = x.key; }
      sb.append("  ").append(t.replaceAll("<[^>]+>", "")).append("\n");
    }
    List<String> why = botWhyText.apply(g);
    if (!why.isEmpty()) { sb.append("\nComputer opponent's reasons (last 25 actions):\n"); for (String x : why) sb.append(x).append("\n"); }
    List<String> h = g.encodedHistory();
    sb.append("\nActions (").append(h.size()).append(", for replay):\n");
    for (String e : h) sb.append(e).append("\n");
    String u = undoneText.get();
    if (u != null && !u.isEmpty()) sb.append("\nActions undone:\n").append(u);
    sb.append("\n").append(Magnifier.debugLine()).append("\n");
    return sb.toString();
  }
  /** The history size at which "Done ordering" was clicked with orders to spare: the bar asks to confirm (-1: not asked). */
  int confirmShortAt = -1;
  /** Orders to spare: the card allows more, and an eligible unit is not ordered. */
  static boolean more2(Game g) {
    Decision d = g.decision(); if (d == null || d.kind != Kind.ORDER || d.max <= 0) return false;
    for (int id : d.pieces) { Piece x = g.piece(id); if (!x.ordered && !x.isLeader()) return true; }
    return false;
  }
  void flash(String s) { flashAction = null; flashWarn = true; flashText = s; flashUntil = Clock.now() + 4000; refreshPrompt(); Toolkit.getDefaultToolkit().beep(); }
  /** A line in the prompt for a moment, without the beep (a confirmation, not a refusal). */
  public void note(String s) { flashAction = null; flashWarn = false; flashText = s; flashUntil = Clock.now() + 4000; refreshPrompt(); }
  /** A Tactician card set on a unit, or taken back from it, said in the prompt (Rolica playtest, Mark, 13 Nov 2026,
   *  [t7.4.139]: "SIT highlighted but would not play"; the gold card alone did not show it was set for the attack). */
  void armNote(Game g, Tactician t, int unit, boolean on) {
    try { note(I18n.t(on ? "ui.panel.tacArmed" : "ui.panel.tacDisarmed", I18n.text().tactician(t), I18n.piece(g, g.piece(unit)))); } catch (RuntimeException ignored) { }
  }

  static boolean hasDice(Object o) {
    if (o instanceof Msg.Dice) return !((Msg.Dice) o).faces.isEmpty();
    if (o instanceof Msg) { for (Object x : ((Msg) o).args) if (hasDice(x)) return true; }
    if (o instanceof Msg.Join) { for (Object x : ((Msg.Join) o).parts) if (hasDice(x)) return true; }
    return false;
  }
  /** The message with each set of dice as \u0001FACE,FACE\u0001 (plain strings render as they are). */
  static Object withDiceMarks(Object o) {
    if (o instanceof Msg.Dice) { StringBuilder b = new StringBuilder("\u0001"); for (Types.Face f : ((Msg.Dice) o).as(Types.Face.class)) b.append(f.name()).append(','); return b.append('\u0001').toString(); }
    if (o instanceof Msg) { Msg m = (Msg) o; Object[] a = new Object[m.args.length]; for (int i = 0; i < a.length; i++) a[i] = withDiceMarks(m.args[i]); return new Msg(m.key, a); }
    if (o instanceof Msg.Join) { List<Object> l = new ArrayList<>(); for (Object x : ((Msg.Join) o).parts) l.add(withDiceMarks(x)); return Msg.join(l); }
    return o;
  }
  static Msg withDiceMarks(Msg m) { return (Msg) withDiceMarks((Object) m); }
  /** A die face in the log, from the dice art. */
  static final class DieIcon implements Icon {
    static final Map<String, DieIcon> ALL = new HashMap<>();
    static DieIcon of(String f) { return ALL.computeIfAbsent(f, DieIcon::new); }
    final java.awt.image.BufferedImage im;
    DieIcon(String f) { im = Art.get("die_" + f + ".png"); }
    @Override public int getIconWidth() { return 17; }
    @Override public int getIconHeight() { return 15; }
    @Override public void paintIcon(Component c, Graphics g0, int x, int y) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      if (im != null) g.drawImage(im, x + 1, y + 1, 14, 14, null); else { g.setColor(Color.GRAY); g.fillRect(x + 1, y + 1, 14, 14); }
      g.dispose();
    }
  }
  /** The log shows which rolls and draws were secured once the game has any (online play against a connected opponent). */
  boolean logSecure, logCoords;
  /** Where each log line starts in the log pane: {offset, message index}, in order. */
  final List<int[]> logSpans = new ArrayList<>();
  /** The lines since this player's last action on a band; the significant ones bold (#183). */
  final LogBands logBands = new LogBands(log);
  /** The hexes a log line names: each piece where it stood (as logged) and each hex, in order, without repeats. */
  static List<Board.Hex> hexesOf(Object o, List<Board.Hex> out) {
    if (o instanceof ccnue.engine.At) { Board.Hex h = ((ccnue.engine.At) o).hex; if (h != null && !out.contains(h)) out.add(h); }
    else if (o instanceof Board.Hex) { if (!out.contains(o)) out.add((Board.Hex) o); }
    else if (o instanceof Msg) for (Object x : ((Msg) o).args) hexesOf(x, out);
    else if (o instanceof Msg.Join) for (Object x : ((Msg.Join) o).parts) hexesOf(x, out);
    return out;
  }
  /** The log line under the pointer: its hexes highlighted on the battlefield. */
  void hoverLog(java.awt.Point pt) {
    Game g = c.game(); List<Board.Hex> hs = new ArrayList<>();
    if (g != null && pt != null) {
      int off = log.viewToModel2D(pt), idx = -1;
      for (int[] sp : logSpans) { if (sp[0] <= off) idx = sp[1]; else break; }   // -1: an undone (struck) line
      List<Msg> lm = g.logMsgs();
      if (idx >= 0 && idx < lm.size()) hexesOf(lm.get(idx), hs);
      // the short lines: the full line (dice counts and their reasons, terrain, sections) as the tooltip
      String tip = ccnue.engine.Text.shortLog && idx >= 0 && idx < lm.size() ? I18n.r(g, lm.get(idx)) : null;
      int sn = idx >= 0 && g.secureGame() ? g.serviceNAt(g.logStep(idx)) : 0;
      if (sn > 0) tip = I18n.t("ui.dice.lineTip", sn) + (tip == null ? "" : " \u2014 " + tip);
      if (!java.util.Objects.equals(tip, log.getToolTipText())) log.setToolTipText(tip);
    }
    if (!hs.equals(board.logHexes)) { board.logHexes = hs; board.repaint(); }
  }
  /** The battle log waits for the dice too (core standard "The board never runs ahead of the game"; Mark, 25 Nov 2026,
   *  "why wait?"): the lines of a step that rolled, and of the steps after it, appear once the battlefield has shown that
   *  step's dice and hits (at most HOLD_MAX_MS later). */
  int logHoldFrom = -1, logRollsSeen = -1; long logHoldSince; Game logHoldGame;
  final javax.swing.Timer logHoldTimer = new javax.swing.Timer(120, e -> logHoldTick());
  void logHoldTick() {
    Game g = c.game();
    if (g == null || logHeldTo(g) < 0) { logHoldTimer.stop(); if (g != null) appendLog(g); }
  }
  /** The first log line still held back, or -1 when nothing is. */
  int logHeldTo(Game g) {
    if (logHoldFrom < 0 || g != logHoldGame) return -1;
    if (g.historySize() <= logHoldFrom || !board.busy() || Clock.now() - logHoldSince > BoardCanvas.HOLD_MAX_MS) { logHoldFrom = -1; return -1; }
    List<Msg> l = g.logMsgs();
    for (int i = 0; i < l.size(); i++) if (g.logStep(i) >= logHoldFrom) return i;
    return -1;
  }
  void noteLogHold(Game g) {
    int n = g.rolls.size();
    boolean fresh = g == logHoldGame && logRollsSeen >= 0 && n > logRollsSeen;
    if (g != logHoldGame) logHoldFrom = -1;
    logHoldGame = g; logRollsSeen = n;
    if (fresh && board.trayStart > 0 && board.busy()) {
      if (logHoldFrom >= 0 && Clock.now() - logHoldSince > BoardCanvas.HOLD_MAX_MS) logHoldFrom = -1;   // an old hold, its timer not yet run
      if (logHoldFrom < 0) { logHoldFrom = g.historySize() - 1; logHoldSince = Clock.now(); }
      logHoldTimer.start();
    }
  }
  void appendLog(Game g) {
    List<Msg> l = g.logMsgs();
    boolean sec = g.secureGame();
    boolean co = ccnue.engine.Text.showCoords, sh = ccnue.engine.Text.shortLog, ix = ViewOptions.on(ViewOptions.Opt.LOG_INDEX);   // coordinates, short lines or the index switched: the whole log again
    StyledDocument doc = log.getStyledDocument();
    // the same game when one history begins the other (an undo rebuilds the game from its shorter history); a new game or
    // another save starts the pane afresh
    List<String> hist = g.encodedHistory();
    boolean otherGame = logHist == null || logGame == null || logGame.scenario != g.scenario && !logGame.scenario.code.equals(g.scenario.code)
        || !(startsWith(hist, logHist) || startsWith(logHist, hist));
    logHist = hist;
    if (otherGame || sec != logSecure || co != logCoords || sh != logShort || ix != logIndex) { log.setText(""); logShown = 0; logSecure = sec; logCoords = co; logShort = sh; logIndex = ix; logGame = g; }
    else if (l.size() < logShown && c.replayingLog()) { log.setText(""); logShown = 0; logSpans.clear(); }   // stepping through a log: no struck lines (Mark, 7 Nov 2026)
    else if (l.size() < logShown) {
      // steps undone (BGA's "restart turn", Mark 7 Nov 2026): their lines stay, struck through and greyed, and the game
      // goes on below them; they no longer answer the pointer
      SimpleAttributeSet st = new SimpleAttributeSet(); StyleConstants.setStrikeThrough(st, true); StyleConstants.setForeground(st, new Color(0x9a8f7a));
      for (int j = 0; j < logSpans.size(); j++) {
        int[] sp = logSpans.get(j);
        if (sp[1] < l.size()) continue;
        int end = j + 1 < logSpans.size() ? logSpans.get(j + 1)[0] : doc.getLength();
        if (end > sp[0]) doc.setCharacterAttributes(sp[0], end - sp[0], st, false);
        sp[1] = -1;
      }
      logShown = l.size();
    }
    else if (l.size() > logShown && hasStruck()) { log.setText(""); logShown = 0; logSpans.clear(); }   // the replacement step taken: the struck lines go (Mark, 7 Nov 2026)
    logGame = g;
    if (logShown == 0 && doc.getLength() == 0) logSpans.clear();
    int held = logHeldTo(g); if (held >= 0 && held < logShown) held = -1;
    final int upTo = held >= 0 ? held : l.size();
    for (int i = logShown; i < upTo; i++) {
      Msg m = l.get(i);
      logSpans.add(new int[] { doc.getLength(), i });
      String k = m.key;
      char mark = sec && !k.equals("log.turn") ? g.logMark(i) : ' ';
      // a Fair Play roll's number on its action's first line (Mark, 20 Nov 2026: "how does that map (easily and visibly)
      // to the game / battle log?"), with the padlock even where the roll came after the line (a card drawn at the end)
      int sn = sec && !k.equals("log.turn") && firstOfStep(g, i) ? g.serviceNAt(g.logStep(i)) : 0;
      if (sn > 0 && mark == ' ') mark = 'S';
      if (mark != ' ') {   // secured (padlock) or not (warning) roll or draw
        SimpleAttributeSet ic = new SimpleAttributeSet(); StyleConstants.setIcon(ic, mark == 'S' ? SecureIcon.LOCK : SecureIcon.WARN);
        try { doc.insertString(doc.getLength(), " ", ic); doc.insertString(doc.getLength(), " ", new SimpleAttributeSet()); } catch (BadLocationException ignored) { }
        if (sn > 0) try { doc.insertString(doc.getLength(), sn + " ", ROLL_STYLE); } catch (BadLocationException ignored) { }
      }
      SimpleAttributeSet a = new SimpleAttributeSet();
      if (k.equals("log.turn")) {
        StyleConstants.setBold(a, true); StyleConstants.setForeground(a, new Color(0x5a3e10));
        if (sh && m.args.length > 0 && m.args[0] instanceof Side) { Color c0 = sideColor(g, (Side) m.args[0]); StyleConstants.setForeground(a, Color.WHITE); StyleConstants.setBackground(a, c0.darker()); }
        try { doc.insertString(doc.getLength(), "\n", new SimpleAttributeSet()); } catch (BadLocationException ignored) { }
      }
      else if (k.equals("log.override")) { StyleConstants.setBold(a, true); StyleConstants.setForeground(a, new Color(0xb01010)); }
      else if (k.equals("log.gainsBanner") || k.equals("log.holdsObjective") || k.equals("log.losesObjective") || k.equals("log.winsWith")) { StyleConstants.setBold(a, true); StyleConstants.setForeground(a, new Color(0x1a5a1a)); }
      if (LogBands.significant(k)) StyleConstants.setBold(a, true);   // cards played, retreats that cost blocks, Leader casualties... for good (#183)
      // dice show as die faces (playtest 3 Nov 2026), the face names kept for screen readers and copying; the short lines
      // (Memoir '44 style, Mark 7 Nov 2026) colour each side's name
      String t;
      ccnue.engine.Text.LOG.set(Boolean.TRUE);
      try { t = I18n.r(g, hasDice(m) ? withDiceMarks(m) : m); } finally { ccnue.engine.Text.LOG.set(Boolean.FALSE); }
      if (k.equals("log.turn") && sh) t = " " + t.replace("\u0002", "").replaceAll("[A-Z]+[\u0003\u0004]", "") + " ";
      insertLogText(g, doc, t, a);
      // the action's index at the end of its first line ([t3.2.57], small and grey: Mark, 11 Nov 2026, "best as suffix"),
      // as the chat and the saved logs carry it, so a chat note can be matched to the action
      int st = g.logStep(i);
      if (ix && st >= 0 && (i == 0 || g.logStep(i - 1) != st)) {
        String sx = g.stepIndex(st);
        if (sx != null) try { doc.insertString(doc.getLength(), "  [" + sx + "]", INDEX_STYLE); } catch (BadLocationException ignored) { }
      }
      try { doc.insertString(doc.getLength(), "\n", new SimpleAttributeSet()); } catch (BadLocationException ignored) { }
    }
    logShown = upTo;
    log.setCaretPosition(doc.getLength());
    logBands.apply(g, LogBands.viewer(c, g), logSpans);    DiceRecord.refresh(this);
  }
  boolean logShort, logIndex;
  /** A Fair Play roll's number in the battle log, after its padlock: small, bold, the padlock's green. */
  static final SimpleAttributeSet ROLL_STYLE = new SimpleAttributeSet();
  static { StyleConstants.setForeground(ROLL_STYLE, new Color(0x2e6b2e)); StyleConstants.setFontSize(ROLL_STYLE, 10); StyleConstants.setBold(ROLL_STYLE, true); }
  /** The action's first battle log line (turn headings aside): its roll number goes there. */
  static boolean firstOfStep(Game g, int i) {
    int st = g.logStep(i); if (st < 0) return false;
    for (int j = i - 1; j >= 0 && g.logStep(j) == st; j--) if (!g.logMsgs().get(j).key.equals("log.turn")) return false;
    return true;
  }
  /** Show a battle log line (from the Dice record): scrolled into view and selected for a moment. */
  void showLogLine(int idx) {
    StyledDocument doc = log.getStyledDocument();
    for (int j = 0; j < logSpans.size(); j++) {
      int[] sp = logSpans.get(j);
      if (sp[1] != idx) continue;
      int end = j + 1 < logSpans.size() ? logSpans.get(j + 1)[0] : doc.getLength();
      try {
        java.awt.geom.Rectangle2D r = log.modelToView2D(sp[0]), r2 = log.modelToView2D(Math.max(sp[0], end - 1));
        if (r != null && r2 != null) log.scrollRectToVisible(new Rectangle((int) r.getX(), (int) r.getY() - 40, 10, (int) (r2.getMaxY() - r.getY()) + 80));
      } catch (BadLocationException ignored) { }
      log.requestFocusInWindow(); log.select(sp[0], Math.max(sp[0], end - 1)); log.getCaret().setSelectionVisible(true);
      return;
    }
  }
  /** The action index in the battle log: small and grey. */
  static final SimpleAttributeSet INDEX_STYLE = new SimpleAttributeSet();
  static { StyleConstants.setForeground(INDEX_STYLE, new Color(0x8c8577)); StyleConstants.setFontSize(INDEX_STYLE, 10); }
  /** The game the log pane shows: another game (a new one, a save loaded) starts the pane afresh. */
  Game logGame;
  List<String> logHist;
  boolean hasStruck() { for (int[] sp : logSpans) if (sp[1] < 0) return true; return false; }
  static boolean startsWith(List<String> a, List<String> b) { if (b.size() > a.size()) return false; for (int i = 0; i < b.size(); i++) if (!a.get(i).equals(b.get(i))) return false; return true; }
  /** A side's colour in the log: its army's colour on the board. */
  static Color sideColor(Game g, Side s) { return BoardCanvas.forText(BoardCanvas.nationColor(g.scenario.sideNation.get(s))); }   // the log: under or as text
  /** Log text into the pane: \u0001FACES\u0001 as die faces, \u0002SIDE\u0003name\u0002 as the side's name in bold in its colour. */
  static int dieSeq;
  void insertLogText(Game g, StyledDocument doc, String t, AttributeSet a) {
    try {
      int i = 0;
      while (i < t.length()) {
        int d = t.indexOf('\u0001', i), sd = t.indexOf('\u0002', i);
        int next = d < 0 ? sd : sd < 0 ? d : Math.min(d, sd);
        if (next < 0) { doc.insertString(doc.getLength(), t.substring(i), a); break; }
        doc.insertString(doc.getLength(), t.substring(i, next), a);
        char c = t.charAt(next); int close = t.indexOf(c, next + 1);
        if (close < 0) { doc.insertString(doc.getLength(), t.substring(next + 1), a); break; }
        String inner = t.substring(next + 1, close);
        if (c == '\u0001') {
          for (String f : inner.split(",")) {
            if (f.isEmpty()) continue;
            SimpleAttributeSet ic = new SimpleAttributeSet(); StyleConstants.setIcon(ic, DieIcon.of(f));
            ic.addAttribute("ccnue.die", ++dieSeq);   // each die its own run: two equal faces side by side were merged and drawn once (Czarnowo, 17 Nov 2026: Élan's 6 dice showed 4)
            doc.insertString(doc.getLength(), " ", ic);
          }
        } else {
          int sep = inner.indexOf('\u0003'); boolean bold = sep >= 0; if (!bold) sep = inner.indexOf('\u0004');   // \u0003: a side, bold; \u0004: a piece
          String sideName = sep < 0 ? "" : inner.substring(0, sep), name = sep < 0 ? inner : inner.substring(sep + 1);
          SimpleAttributeSet sa = new SimpleAttributeSet(a); if (bold) StyleConstants.setBold(sa, true);
          try { StyleConstants.setForeground(sa, sideColor(g, Side.valueOf(sideName)).darker()); } catch (RuntimeException ignored) { }
          doc.insertString(doc.getLength(), name, sa);
        }
        i = close + 1;
      }
    } catch (BadLocationException ignored) { }
  }

  // ------------------------------------------------------------------ prompt bar

  void startTour(int mode) { Game g = c.game(); if (g != null) { tourMode = mode; tourStep = 0; refresh(); } }

  /** The set-out prompt's line naming the Community rules in play ("" without), so they show before the battle starts
   *  and the Special rules tour covers them (Mark, 23 Dec 2026). */
  static String readyVariants(Game g) {
    List<String> n = new ArrayList<>(); for (String k : CommunityRules.variants(g.options())) n.add(BattleNotes.esc(CommunityRules.name(k)));
    return n.isEmpty() ? "" : " " + I18n.t("ui.crules.ready", String.join(", ", n));
  }
  /** The tour mode on show (Tour.NORMAL special rules, TUTORIAL, UNITS, TERRAIN). */
  int tourMode = Tour.NORMAL;
  List<String[]> tourSteps(Game g) { return Tour.steps(g, tourMode); }
  /** Hexes highlighted by the current tour step. */
  /** A lesson step's highlight (the tutorial, Mark, 12 Nov 2026): a tour spec lit while no tour is showing. */
  public String lessonSpec;
  /** A lesson step is lighting hexes (not a tour). */
  boolean inLesson() { return tourStep < 0 && lessonSpec != null && !lessonSpec.isEmpty(); }
  public List<Board.Hex> tourHexes() {
    Game g = c.game();
    if (g != null && tourStep < 0 && lessonSpec != null && !lessonSpec.isEmpty()) return Tour.hexes(g, lessonSpec, 2);
    if (g == null || tourStep < 0) return new ArrayList<>();
    List<String[]> steps = tourSteps(g); if (tourStep >= steps.size()) return new ArrayList<>();
    return Tour.hexes(g, steps.get(tourStep)[0], tourPhases.phase());
  }
  // ---------------------------------------------------------------- two-phase tour steps (Mark, 10 Nov 2026)
  /** A rule about a watercourse and its exceptions is one step of two phases (the same script as the scenario
   *  chooser's preview: {@link TourPhases}). */
  final TourPhases tourPhases = new TourPhases(() -> { promptText.repaint(); if (GamePanel.this.board != null) GamePanel.this.board.repaint(); }, () -> ViewOptions.on(ViewOptions.Opt.ANIMATION), Clock::now);
  { promptText.phases = tourPhases; }
  void tourPhase2() { tourPhases.toPhase2(); }
  void tourStopPhases() { tourPhases.stop(); promptText.splitY = -1; }
  /** Next: from a step's first phase to its second, else to the next step. */
  void tourNext() { if (tourPhases.phase() < 2) tourPhase2(); else { tourStep++; refresh(); } }
  public int tourPhase() { return tourPhases.phase(); }
  static Color tourColor(Game g, String spec, Board.Hex h) { return Tour.colour(g, spec, h, 2); }
  /** The current tour step's highlight spec, or null. */
  public String tourSpec() {
    Game g = c.game(); if (g != null && tourStep < 0 && lessonSpec != null && !lessonSpec.isEmpty()) return lessonSpec;
    if (g == null || tourStep < 0) return null;
    List<String[]> steps = tourSteps(g); return tourStep < steps.size() ? steps.get(tourStep)[0] : null;
  }
  /** Team play: the Commander in Chief logs his one visit this turn (not under historical command). */
  void visitButton(Game g, Decision d) {
    if (!CommandersGuide.applies(g) || CommandersGuide.historical(g) || g.phase() == Game.Phase.OVER || c.replayingLog()) return;
    Side s = g.active();
    if (d.side != s || !c.holdsSeat(s, "CIC") || g.visitedThisTurn(s) || g.visitSeats().isEmpty()) return;
    if (d.kind != Kind.PLAY_CARD && d.kind != Kind.CHOOSE_CARD && d.kind != Kind.ASSIGN) return;
    JButton b = button(I18n.t("ui.panel.visit"), () -> {
      java.util.List<String> seats = g.visitSeats(), labels = new ArrayList<>();
      for (String x : seats) labels.add(I18n.t("seat." + x));
      Object pick = JOptionPane.showInputDialog(this, I18n.t("ui.panel.visitAsk"), I18n.t("ui.panel.visit"), JOptionPane.QUESTION_MESSAGE, null, labels.toArray(), labels.get(0));
      if (pick == null) return;
      act(new Action(Action.Type.SETTING, s.name(), "VISIT", seats.get(labels.indexOf(pick.toString()))));
    }, false);
    b.setToolTipText(Tip.wrap(I18n.t("ui.panel.visitTip")));
  }
  /** Team play, once a game: the Commander's Guide opens by itself when the game starts. */
  String guideShownFor;
  void guideOnce(Game g) {
    if (!CommandersGuide.applies(g) || g.historySize() == 0 || c.replayingLog() || c instanceof LessonWindow) return;   // a lesson opens it when its step says so
    String key = g.scenario.code + "|" + g.encodedHistory().get(0);
    if (key.equals(guideShownFor) || java.awt.GraphicsEnvironment.isHeadless()) return;
    guideShownFor = key;
    SwingUtilities.invokeLater(() -> CommandersGuide.show(this, c));
  }
  /** The two tours offered (Mark, 4 Nov 2026): the special rules, or the tutorial. */
  void tourMenu(java.awt.Component near) {
    JPopupMenu m = new JPopupMenu();
    JMenuItem a = new JMenuItem(I18n.t("ui.tour.modeNormal")); a.setToolTipText(Tip.wrap(I18n.t("ui.tour.modeNormalTip"))); a.addActionListener(e -> startTour(Tour.NORMAL)); m.add(a);
    JMenuItem b = new JMenuItem(I18n.t("ui.tour.modeTutorial")); b.setToolTipText(Tip.wrap(I18n.t("ui.tour.modeTutorialTip"))); b.addActionListener(e -> startTour(Tour.TUTORIAL)); m.add(b);
    m.show(near, 0, near.getHeight());
  }
  /** The strip across the whole window's top (true), or in the battlefield's own frame (false: it goes with the battlefield
   *  into a window of its own). */
  void promptToTop(boolean top) {
    Container p = prompt.getParent();
    if (top && p == this || !top && p == north) return;
    if (p != null) p.remove(prompt);
    if (top) add(prompt, BorderLayout.NORTH); else north.add(prompt, BorderLayout.SOUTH);
  }
  /** Wrap the prompt text to the space left of the buttons, so long text (tour, rules) never runs off the bar. */
  void wrapPrompt() {
    String t = promptText.getText(); if (t == null) return;
    String inner = t.startsWith("<html>") ? t.replaceFirst("^<html>(<div[^>]*>)?", "").replaceFirst("(</div>)?</html>$", "") : t;
    int iw = promptText.getIcon() == null ? 0 : promptText.getIcon().getIconWidth() + promptText.getIconTextGap();   // a card ahead of the text
    if (fixedSpot) { fitPrompt(inner, iw); return; }
    int strip = (prompt.getWidth() > 0 ? prompt.getWidth() : Math.max(600, getWidth() - 360)) - 40 - (promptTag.isVisible() ? promptTag.getPreferredSize().width + 8 : 0) - iw;
    // the question wrapped to the room beside the answers; when it would take more than two lines there, or the answers
    // leave it less than 220 px, the answers go on a row of their own under it and it takes the whole width (core
    // PromptWrap.fit, v0.259.0, from this method; core standard: buttons move to a second row, nothing shrinks)
    // (the Classic Vassal look and the tour keep their answers beside the question: it wraps to the room they leave)
    boolean answers = promptButtons.getComponentCount() > 0, canStack = !classicLook && tourStep < 0;
    int beside = strip - promptButtons.getPreferredSize().width;
    ccue.ui.PromptWrap.Fit f = answers && !canStack ? ccue.ui.PromptWrap.fit(promptText, inner, beside, beside, false, 2) : ccue.ui.PromptWrap.fit(promptText, inner, beside, strip, answers, 2);
    stackPrompt(f.stack);
  }

  /** The question in two lines left of the answers: in its own size if it fits, else a point smaller at a time down to
   *  12 pt; never cut short (a question that still doesn't fit takes a third line, and the strip keeps that height for the
   *  game). Mark, 22 Dec 2026: "did you consider small text to accomodate within 2 lines?" */
  void fitPrompt(String inner, int iw) {
    stackAnswers(false);
    if (fitPrompt(inner, iw, false)) return;
    // still too long: answers with long words wrap them onto two lines inside the button (the strip has room for that),
    // giving the question the width
    boolean narrowed = false;
    for (Component x : promptButtons.getComponents()) {
      if (!(x instanceof JButton)) continue;
      JButton b = (JButton) x; String l = label(b);
      if (l == null || l.startsWith("<html>") || b.getFontMetrics(b.getFont()).stringWidth(l) <= NARROW_W + 10) continue;
      String esc = l.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
      int target = Math.max(NARROW_W, b.getFontMetrics(b.getFont()).stringWidth(l) / 2 + 24), w = target; b.setPreferredSize(null);   // two lines, never three
      for (int i = 0; i < 4; i++) {   // CSS px and font metrics differ between platforms: measure and shrink until it fits
        b.setText("<html><div style='width:" + w + "px;text-align:center'>" + esc + "</div></html>");
        int over = b.getPreferredSize().width - 2 * ccue.ui.PromptKit.PAD - target;
        if (over <= 0 || w <= 60) break;
        w = Math.max(60, w - over - 2);
      }
      for (int i = 0; i < 6 && b.getPreferredSize().height > 44; i++) { w += 12; b.setText("<html><div style='width:" + w + "px;text-align:center'>" + esc + "</div></html>"); }
      narrowed = true;
    }
    if (narrowed) { fixSlotWidth(); promptButtons.revalidate(); }
    // the answers still leave the question less than 220 px, or too little for two lines at 12 pt (German and French Iron
    // Will answers at 1280): they go on a row of their own under it and it takes the whole width; the strip keeps that height this game (core PromptWrap,
    // v0.259.0: the question never lies under its answers)
    if (fitPrompt(inner, iw, false)) return;
    if (promptButtons.getComponentCount() > 0) stackAnswers(true);   // nor in two lines at 12 pt beside them
    fitPrompt(inner, iw, true);
  }
  /** The answers on a row of their own under the question (true), or at their end of the strip. */
  boolean answersBelow;
  void stackAnswers(boolean below) {
    if (!fixedSpot || answersBelow == below) return;
    answersBelow = below;
    Container par = answerBox.getParent(); if (par != null) par.remove(answerBox);
    if (below) promptRow.add(answerBox, BorderLayout.SOUTH);
    else if (answersLeft) prompt.add(answerBox, BorderLayout.WEST); else promptRow.add(answerBox, BorderLayout.EAST);
    prompt.revalidate(); prompt.repaint();
  }
  /** The question's room beside the answers, in pixels, with no floor. */
  int roomBeside(int iw) {
    Insets in = prompt.getInsets();
    int width = prompt.getWidth() > 0 ? prompt.getWidth() : Math.max(800, getWidth());
    int bw = promptButtons.getComponentCount() > 0 && !answersBelow ? promptButtons.getPreferredSize().width + ccue.ui.PromptKit.GAP + 4 : 0;
    return width - in.left - in.right - (promptTag.isVisible() ? promptTag.getPreferredSize().width + 8 : 0) - bw - iw - 6;
  }
  /** A long answer's words wrap at this width when the question needs the room. */
  static final int NARROW_W = 150;
  boolean fitPrompt(String inner, int iw, boolean last) {
    int room = roomBeside(iw);
    if (!last && room < ccue.ui.PromptWrap.MIN_TEXT && promptButtons.getComponentCount() > 0 && !answersBelow) return false;   // no room beside the answers
    int avail = Math.max(40, room);
    // its own lines first; if they can't keep to two even at 12 pt, the same words run on (a line break becomes a space)
    String flowed = inner.replaceAll("<br\\s*/?>", " ");
    String lastHtml = null; Font lastF = null;
    for (String text : flowed.equals(inner) ? new String[] { inner } : new String[] { inner, flowed })
      for (int pt = PROMPT_FONT.getSize(); pt >= PROMPT_MIN_PT; pt--) {
        Font f = PROMPT_FONT.deriveFont((float) pt);
        JLabel m = new JLabel("<html>" + text + "</html>"); m.setFont(f);   // a fresh label: an HTML view measures at its last size
        if (m.getPreferredSize().width <= avail) { promptText.setFont(f); promptText.setText("<html>" + text + "</html>"); return true; }   // one line
        int w = avail; String html = null;
        for (int i = 0; i < 6; i++) {   // CSS px and font metrics differ between platforms: measure and shrink until it fits
          html = "<html><div style='width:" + w + "px'>" + text + "</div></html>";
          m = new JLabel(html); m.setFont(f);
          int over = m.getPreferredSize().width - avail;
          if (over <= 0 || w <= 40) break;
          w = Math.max(40, w - over - 4);
        }
        if (m.getPreferredSize().height <= twoLines(f) + 2 && m.getPreferredSize().width <= avail) { promptText.setFont(f); promptText.setText(html); return true; }
        lastHtml = html; lastF = f;
      }
    if (last) { promptText.setFont(lastF); promptText.setText(lastHtml); }   // never cut short: a third line, and the strip keeps that height this game
    return false;
  }
  /** The height of two lines of a question set in this font. */
  static int twoLines(Font f) { JLabel m = new JLabel("<html>Ag<br>Ag</html>"); m.setFont(f); return m.getPreferredSize().height; }
  /** The answers right to left from the slot: the way on (Go, else Costly) at the right end, the other answers before it,
   *  the ones that spend a card or counter (Optional) furthest from it. */
  static List<JButton> slotOrdered(List<JButton> bs) {
    List<JButton> out = new ArrayList<>();
    for (ccue.ui.PromptKit.Role r : new ccue.ui.PromptKit.Role[] { ccue.ui.PromptKit.Role.OPTIONAL, null, ccue.ui.PromptKit.Role.DECLINE, ccue.ui.PromptKit.Role.COSTLY, ccue.ui.PromptKit.Role.GO })
      for (JButton b : bs) if (ccue.ui.PromptKit.role(b) == r) out.add(b);
    return out;
  }
  /** Confirmed rolls, under the attack in full: only what to do ("Play any cards on the attack, then Ready…"), not the attack
   *  again (it is the line above), so the question keeps to two lines. The words are the game's own, after its "X attacks Y:". */
  static String confirmHint(Game g, Decision d) {
    String s = I18n.t("prompt.confirmAttack.n", "\u0001", "\u0002");
    int at = Math.max(s.lastIndexOf('\u0001'), s.lastIndexOf('\u0002'));
    String rest = at < 0 ? null : s.substring(at + 1);
    int colon = rest == null ? -1 : Math.max(rest.indexOf(':'), rest.indexOf('\uff1a'));
    if (colon < 0) return I18n.r(g, d.msg);
    rest = rest.substring(colon + 1).trim();
    return rest.isEmpty() ? I18n.r(g, d.msg) : rest.substring(0, 1).toUpperCase(java.util.Locale.forLanguageTag(I18n.language())) + rest.substring(1);
  }
  /** The button in the slot's place: last (answers on the right) or first (on the left); null if none. */
  Component slotComponent() {
    Component[] cs = promptButtons.getComponents();
    return cs.length == 0 ? null : answersLeft ? cs[0] : cs[cs.length - 1];
  }
  /** The way on's button at least the slot's width. */
  void fixSlotWidth() {
    Component sc = slotComponent();
    if (!(sc instanceof JButton)) return;
    JButton b = (JButton) sc; ccue.ui.PromptKit.Role r = roleOf(b);
    if (r != ccue.ui.PromptKit.Role.GO && r != ccue.ui.PromptKit.Role.COSTLY) return;
    b.setPreferredSize(null);
    Dimension d = b.getPreferredSize();
    if (d.width < SLOT_W) b.setPreferredSize(new Dimension(SLOT_W, d.height));
  }
  /** The way on last, in its slot; a red one that has just come into it waits a moment before it takes a press. */
  void fixSlot() {
    if (!fixedSpot) return;
    Component sc = slotComponent();
    if (!(sc instanceof JButton)) { slotKey = null; return; }
    JButton b = (JButton) sc;
    ccue.ui.PromptKit.Role r = roleOf(b);
    if (r != ccue.ui.PromptKit.Role.GO && r != ccue.ui.PromptKit.Role.COSTLY) { slotKey = null; return; }
    fixSlotWidth();
    String key = r + ":" + label(b);
    if (!key.equals(slotKey)) { slotKey = key; slotGuardUntil = r == ccue.ui.PromptKit.Role.COSTLY ? System.currentTimeMillis() + COSTLY_GUARD_MS : 0; }
    if (r == ccue.ui.PromptKit.Role.COSTLY && b.getClientProperty("ccn.guarded") == null) {
      b.putClientProperty("ccn.guarded", Boolean.TRUE);
      for (java.awt.event.ActionListener al : b.getActionListeners()) {
        b.removeActionListener(al);
        b.addActionListener(e -> { if (System.currentTimeMillis() >= slotGuardUntil) al.actionPerformed(e); });
      }
    }
  }
  /** The buttons after the sentence (false) or on a row of their own under it (true). */
  void stackPrompt(boolean under) {
    BorderLayout l = (BorderLayout) promptRow.getLayout();
    boolean now = l.getLayoutComponent(BorderLayout.SOUTH) == promptButtons;
    if (now == under) return;
    promptRow.remove(promptButtons); promptRow.add(promptButtons, under ? BorderLayout.SOUTH : BorderLayout.CENTER);
    ((FlowLayout) promptButtons.getLayout()).setVgap(under ? 4 : 2);
  }
  /** The tour's keys while it shows (Mark, 5 Nov 2026): Right / Page Down next, Left / Page Up back, Escape ends it.
   *  Page Up / Down only before the game starts (afterwards they may step a log); never while typing (chat, search). */
  private final KeyEventDispatcher tourKeys = this::tourKey;
  private boolean tourKey(KeyEvent e) {
    if (handOver != null && handOver.covered()) return false;   // pass and play: nothing under the cover
    if (tourStep < 0 || e.getID() != KeyEvent.KEY_PRESSED || !isShowing() || c.game() == null) return false;
    Window w = SwingUtilities.getWindowAncestor(this);
    if (w == null || !w.isFocused()) return false;
    if (KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() instanceof javax.swing.text.JTextComponent) return false;
    int n = tourSteps(c.game()).size(); boolean pre = c.game().historySize() == 0;
    int k = e.getKeyCode();
    if (k == KeyEvent.VK_RIGHT || (pre && k == KeyEvent.VK_PAGE_DOWN)) { if (tourPhases.phase() < 2) tourPhase2(); else if (tourStep < n - 1) { tourStep++; refresh(); } return true; }
    if (k == KeyEvent.VK_LEFT || (pre && k == KeyEvent.VK_PAGE_UP)) { if (tourStep > 0) { tourStep--; refresh(); } return true; }
    if (k == KeyEvent.VK_ESCAPE) { tourStep = -1; refresh(); return true; }
    return false;
 }
  /** Undo keys (docs/standards.md, Keyboard: Mark, 13 Nov 2026): Ctrl+Z (Cmd+Z on a Mac) and Page Up, as the Undo
   *  button. Page Down is VASSAL's (its step forward through a log). Not while the tour shows (it uses Page Up) or while
   *  typing (chat, search). */
  private final KeyEventDispatcher undoKeys = this::undoKey;
  /**
   * The function keys (Mark, 16 Nov 2026, Rolica and Corunna playtests; 20 Nov: "F12 ... still not working"): F1 player
   * aids, F3 the windows back to the main one and again as they were, F6 the battlefield in its own window (open: the other
   * window to the front), F7 the terrain
   * alone, F12 the phase's finish button, Esc the hand's own window. From any of the game's windows (the main one, the
   * battlefield's, the hand's, the Courier Rack's, and for the F keys the aids and other module windows), whether or not anything has been played yet, and also while the chat
   * line has the focus: a function key types nothing (Esc only when the line is empty). Not over a modal dialog.
   */
  final ccue.ui.KeyRouter fnKeys = fnRouter();
  /** The function keys through core's KeyRouter (v0.30.0): each one registered once. */
  private ccue.ui.KeyRouter fnRouter() {
    ccue.ui.KeyRouter.Scope mod = ccue.ui.KeyRouter.Scope.MODULE;
    ccue.ui.KeyRouter r = new ccue.ui.KeyRouter(this, () -> c.game() != null, GamePanel::gameWindow);
    r.bind(KeyEvent.VK_F1, mod, () -> PlayerAids.toggle(this));
    r.bind(KeyEvent.VK_F7, mod, () -> { board.terrainOnly = !board.terrainOnly; board.repaint(); note(I18n.t(board.terrainOnly ? "ui.keys.terrainOnly" : "ui.keys.piecesBack")); });
    r.bind(KeyEvent.VK_F4, mod, ccue.ui.ChatPlace::focus);   // to the chat's typing line (core v0.46.0)
    r.bind(KeyEvent.VK_F12, mod, () -> { if (extras) finishKey(); else drawAndEndTurn(); });   // 5.2: Draw & End Turn
    r.bind(KeyEvent.VK_F5, mod, () -> true, () -> { if (v4Keys()) note(I18n.t("ui.v4keys.f5")); else stepKey(); });   // 5.2: the next step (Mark, 20 Nov 2026); the v4 profile: Shift+F5
    // the v4 profile (audit fix 3): F3, F6, F9 and F10 keep their v4 jobs, 5.2's own on Shift (handled with the other keys)
    r.bind(KeyEvent.VK_F3, mod, () -> { if (v4Keys()) DiceRecord.open(this); else resetWindowsKey(); });
    r.bind(KeyEvent.VK_F6, mod, () -> { if (v4Keys()) v4Key(KeyEvent.VK_V, true, false, false); else battlefieldKey(); });   // the battlefield in its own window, or the other window to the front
    r.bind(KeyEvent.VK_F2, mod, () -> !extras, () -> SpecialWindow.toggle(this));   // v4.2.11's Special Window (Mark, 23 Nov 2026)
    r.bind(KeyEvent.VK_F9, mod, GamePanel::v4Keys, this::hoverAidKey);
    r.bind(KeyEvent.VK_F10, mod, GamePanel::v4Keys, this::lostBlocksKey);
    r.bind(KeyEvent.VK_ESCAPE, ccue.ui.KeyRouter.Scope.GAME, () -> tourStep < 0, () -> { if (board.losMode) board.setLosMode(false); else handWindowKey(); });   // the tour's own Escape while it shows; the line of sight tool first
    return r;
  }
  /** As a key press would be handled (harness). */
  boolean fnKey(KeyEvent e) { return fnKeys.dispatchKeyEvent(e); }
  /** The game's own windows: the main one, the battlefield's, and any window it owns that is not a modal dialog (the hand's,
   *  the Courier Rack's). */
  static boolean gameWindow(Window active, Window main) {
    if (active == main || BattlefieldWindow.isActive()) return true;
    if (active instanceof Dialog && ((Dialog) active).isModal()) return false;
    for (Window o = ccue.ui.OwnWindow.ownerOf(active); o != null; o = ccue.ui.OwnWindow.ownerOf(o)) if (o == main) return true;   // a frame of its own too (the hand window elsewhere than the Mac)
    return false;
  }
  private boolean undoKey(KeyEvent e) {
    if (handOver != null && handOver.covered()) return false;   // pass and play: nothing under the cover
    if (tourStep >= 0 || e.getID() != KeyEvent.KEY_PRESSED || !isShowing() || c.game() == null || c.game().historySize() == 0) return false;
    Window w = SwingUtilities.getWindowAncestor(this);
    // F8 holds the clocks in every look, as v4 and v5 did; the next step starts them again against the side the game
    // waits on (PlayerClocks). A comment on the last action is Ctrl/Cmd+J, the speech bubble or More… (Mark, 22 Dec 2026:
    // "F8 for hold the clock, like in v4 / v5"; F8 needs Fn on many keyboards). Shift+F8 still comments, as it did in the v4 look.
    // not in a lesson's board: there Ctrl/Cmd+J is the lesson window's Feedback… (Allan, tester, 22 Dec 2026: Ctrl+J did
    // nothing in the lesson window; this panel took the key for the module's game comment, which a lesson has not)
    if (comment != null && !(c instanceof LessonWindow) && (w != null && w.isFocused() || BattlefieldWindow.isActive())) {
      int mods = e.getModifiersEx() & (InputEvent.CTRL_DOWN_MASK | InputEvent.META_DOWN_MASK | InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);
      if (e.getKeyCode() == KeyEvent.VK_F8 && mods == 0) {   // a game without clocks says so
        Side any = c.game().active() == null ? Side.BOTTOM : c.game().active();
        if (c.clockText(any) != null) { c.toggleClocks(); repaintBars(); } else note(I18n.t("ui.v4keys.f8"));
        return true;
      }
      if (e.getKeyCode() == KeyEvent.VK_F8 && mods == InputEvent.SHIFT_DOWN_MASK
          || e.getKeyCode() == KeyEvent.VK_J && mods == Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()) { SwingUtilities.invokeLater(comment); return true; }
    }
    // Undo and Redo keys from any of the module's windows (the battlefield's, the hand's, VASSAL's own with its chat:
    // cc-ue-issues #18, #19), not from a modal dialog, and not while typing (an empty chat line passes Ctrl/Cmd+Z and
    // its Redo); the answer keys from this window or the battlefield's
    KeyboardFocusManager kfm = KeyboardFocusManager.getCurrentKeyboardFocusManager();
    Window active = kfm.getActiveWindow();
    if (w == null || active == null || active != w && active instanceof Dialog && ((Dialog) active).isModal()) return false;
    boolean own = w.isFocused() || BattlefieldWindow.isActive();
    Component fo = kfm.getFocusOwner();
    boolean typing = fo instanceof javax.swing.text.JTextComponent && ((javax.swing.text.JTextComponent) fo).isEditable();
    if (typing && !((javax.swing.text.JTextComponent) fo).getText().isEmpty()) return false;
    int menu = GamePanel.menuMask(), mods = e.getModifiersEx() & (InputEvent.CTRL_DOWN_MASK | InputEvent.META_DOWN_MASK | InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);
    int k = e.getKeyCode();
    boolean z = k == KeyEvent.VK_Z && mods == menu, pgUp = k == KeyEvent.VK_PAGE_UP && mods == 0 && !typing;
    // Redo: Cmd+Shift+Z (Mac), Ctrl+Y or Ctrl+Shift+Z (Windows, Linux), and Page Down when there is something to redo
    // (otherwise Page Down stays VASSAL's: the next step through a log)
    boolean y = (k == KeyEvent.VK_Z && mods == (menu | InputEvent.SHIFT_DOWN_MASK)) || (k == KeyEvent.VK_Y && mods == menu && menu != InputEvent.META_DOWN_MASK);
    boolean pgDn = k == KeyEvent.VK_PAGE_DOWN && mods == 0 && !typing && c.canRedo();
    if (own && !typing && mods == menu && (k == KeyEvent.VK_S || k == KeyEvent.VK_E || k == KeyEvent.VK_N)) return answerKey(k);
    if (own && !typing && !extras) {   // CCN 5.2, v5's keys: Shift+F1 Scenario Notes, Alt (Option) + 1…8 the dice ribbon
      if (k == KeyEvent.VK_F1 && mods == InputEvent.SHIFT_DOWN_MASK) { toggleNotes(); return true; }
      if ((mods & ~menu) == InputEvent.ALT_DOWN_MASK && k >= KeyEvent.VK_1 && k <= KeyEvent.VK_9) { ribbonPress(k - KeyEvent.VK_0, (mods & menu) != 0); return true; }
      // v4's Alt+9 and Alt+Shift+0 to 6: 9 to 16 dice (audit fix 3)
      if ((mods & ~menu) == (InputEvent.ALT_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK) && k >= KeyEvent.VK_0 && k <= KeyEvent.VK_6) { ribbonPress(10 + k - KeyEvent.VK_0, (mods & menu) != 0); return true; }
      if (v4Keys() && mods == InputEvent.SHIFT_DOWN_MASK) {   // 5.2's own function-key jobs, moved to Shift in the v4 profile
        if (k == KeyEvent.VK_F3) { resetWindowsKey(); return true; }
        if (k == KeyEvent.VK_F5) { stepKey(); return true; }
        if (k == KeyEvent.VK_F6) { if (BattlefieldWindow.allowed()) battlefieldKey(); return true; }
      }
      if (v4Keys() && v4Key(k, (mods & menu) != 0 && (mods & ~menu & ~InputEvent.ALT_DOWN_MASK) == 0, (mods & InputEvent.ALT_DOWN_MASK) != 0, (mods & InputEvent.SHIFT_DOWN_MASK) != 0)) return true;
    }
    if (y || pgDn) { if (c.canRedo()) c.requestRedo(); return true; }
    if (!z && !pgUp) return false;
    undoPressed();
    return true;
  }
  /** The player's Undo (button, keys, VASSAL's toolbar button): a tentative move on the board is taken back first. */
  public void undoPressed() {
    if (board.undoTentative()) return;
    c.requestUndo();
  }
  /**
   * Draw &amp; End Turn (5.2 hand window, and F12 there): the phase's finish button, and the end-of-turn Tactician card
   * window then passed, so the turn ends and the cards are drawn at once (Mark, 20 Nov 2026). drawEndTurn holds the
   * turn it was pressed in (-1: none), so a pass is made only in that turn.
   */
  int drawEndTurn = -1;
  boolean drawAndEndTurn() {
    Game g = c.game(); if (g == null) return false;
    if (endWindow(g)) { drawEndTurn = g.turn(); passEndWindow(); return true; }
    if (endTurnNow()) return true;
    if (!finishKey()) return false;
    drawEndTurn = g.turn(); passEndWindow(); return true;
  }
  boolean endWindow(Game g) {
    Decision d = g.decision();
    return d != null && d.kind == Kind.RESPOND && d.msg != null && "prompt.tactician.END_TURN".equals(d.msg.key) && d.options.contains("PASS") && c.canAct(d.side);
  }
  void passEndWindow() {
    Game g = c.game();
    if (g == null || drawEndTurn < 0 || c.stepWaiting() != null) return;   // (looked at again when the step is answered)
    if (g.turn() != drawEndTurn) { drawEndTurn = -1; endChain = false; return; }
    if (endWindow(g)) { drawEndTurn = -1; endChain = false; act(new Action(Action.Type.RESPOND, "PASS")); return; }
    if (!endChain) return;
    // ending the turn: each step with nothing left to do is finished in turn, up to the turn's end; anything else that
    // comes up (a choice, a card) stops it there
    Decision d = g.decision();
    if (d == null || !c.canAct(d.side) || !nothingPending(g)) { drawEndTurn = -1; endChain = false; return; }
    if (d.kind == Kind.MOVE) act(new Action(Action.Type.MOVES_DONE));
    else if (d.kind == Kind.COMBAT) act(new Action(Action.Type.COMBAT_DONE));
    else { drawEndTurn = -1; endChain = false; }
  }
  /** Ending the whole turn from the hand window (passEndWindow carries it through the steps). */
  boolean endChain;
  /**
   * CCN 5.2 (Mark, 20 Nov 2026: "whenever there is no further action pending - ie no possible combat pending or - if a
   * combat is not possible - no order that has not resulted in a move by the piece that could not combat - 5.2's hand
   * window End turn buttons should work, and override the other controls"): true when this player's turn has nothing
   * left that matters: in movement, no ordered unit that could battle and none that cannot battle yet has a move it has
   * not made; in combat, no unit with a target; or the turn's end window. Ordering, and any step inside a combat, is pending.
   */
  boolean nothingPending(Game g) {
    Decision d = g == null ? null : g.decision();
    if (d == null || !c.canAct(d.side)) return false;
    if (endWindow(g)) return true;
    if (d.kind == Kind.COMBAT) { for (int id : d.pieces) if (!ccnue.engine.Combat.targets(g, g.piece(id)).isEmpty()) return false; return true; }
    if (d.kind != Kind.MOVE) return false;
    for (int id : d.pieces) {
      Piece p = g.piece(id); if (p == null || p.gone || p.isLeader()) continue;
      if (!ccnue.engine.Combat.targets(g, p).isEmpty()) return false;   // a combat is possible
      if (p.moved == 0 && !p.moveDone) for (Hex h : g.reachable(p).keySet()) if (!h.equals(p.hex)) return false;   // a move not made
    }
    return true;
  }
  /** The hand window's End Turn buttons with nothing pending: the turn ends within the rules, its cards drawn. */
  boolean endTurnNow() {
    Game g = c.game();
    if (g != null && g.decision() != null && g.decision().kind == Kind.MOVE && c.canAct(g.decision().side)) { board.commitPending(); board.selected = null; g = c.game(); }   // a move shown, not yet sent
    if (g == null || !nothingPending(g)) return false;
    drawEndTurn = g.turn(); endChain = true; passEndWindow(); return true;
  }
  /** F12: the phase's finish button (Done ordering, Finish movement, Finish combat), when it is offered. */
  boolean finishKey() {
    String[] starts = { I18n.t("ui.panel.finishMovement"), I18n.t("ui.panel.finishCombat"), I18n.t("ui.panel.doneOrdering", "").replaceAll("\\s*\\(.*$", ""), I18n.t("ui.panel.done") };
    for (Component x : promptButtons.getComponents()) if (x instanceof JButton && x.isEnabled() && x.isShowing())
      for (String st : starts) if (!st.isEmpty() && label((JButton) x) != null && label((JButton) x).startsWith(st)) { ((JButton) x).doClick(); return true; }
    return false;
  }
  /** Esc: the hand in its own window, where it was last; again, back in the game's window. */
  void handWindowKey() {
    if (v4HandsOn()) {   // v4: the windows of the hands this player holds, all shut or all open
      boolean any = handWin.isOpen() || handWin2.isOpen();
      for (Side s : Side.values()) { CardWindow w = handWinFor(s);
        if (any) { if (w.isOpen()) { w.prefs().putBoolean(w.key + ".detached", false); w.close(); } }
        else if (mayShowHand(s)) w.open(); }
      placeHands(); band.revalidate(); band.repaint(); return;
    }
    if (handWin.coreWin()) {   // core's Escape (Mark, 1 Jan 2027, 11:17): the active hand's window opens or closes, never docked
      pinnedHand = null;   // (the one window shows the hand of the side to act)
      if (handWin.bar == null) handWin.bar = new HandBar(5);
      ccue.ui.HandWin.escape(handWin.core());
      if (handWin.core.isOpen()) handWin.win = handWin.core.window(); else handWin.bar = null;
      placeHands(); band.revalidate(); band.repaint(); return;
    }
    if (handWin.isOpen()) { handWin.prefs().putBoolean(handWin.key + ".detached", false); handWin.close(); }
    else if (handDetach()) handWin.open();   // (not in v4's look: Rolica test report, 11 Dec 2026)
    placeHands(); band.revalidate(); band.repaint();
  }
  /**
   * A set of screens' kept layout is back (core ScreenLayouts; Mark, 26 Nov 2026: laptop and desktop set up by themselves):
   * the hand, second hand and rack windows and the battlefield's window as their kept places now say: closed where they
   * were docked, moved where they were open, and opened by the next refresh where they were detached.
   */
  /**
   * A hand layout chosen, in the Cards menu or the settings: In its own window puts the hand out (its window opens now in
   * a game); a docked layout docks it there, or only sets the layout when it is docked already (core v0.261.2).
   */
  public void chooseHandLayout(String mode) {
    boolean window = ccue.ui.HandWin.WINDOW.equals(mode);
    if (handWin.coreWin()) {
      if (window) { handWin.core().choose(mode, false); if (c.game() != null && isShowing()) handWin.open(); else { placeHands(); revalidate(); repaint(); } return; }
      if (handWin.core().out(ccue.ui.HandWin.DEFAULT_OUT)) { handWin.dock(mode); return; }
    }
    if (!window) ViewOptions.setHandLayout(mode);
  }
  public void windowLayoutRestored() {
    for (CardWindow w : new CardWindow[] { handWin, handWin2, rackWin }) {
      java.util.prefs.Preferences p = w.prefs();
      if (w.coreWin()) ccue.ui.HandWin.adoptDefault(p, w.key);   // an old "docked" from before the window default set aside once
      boolean d = p.getBoolean(w.key + ".detached", w.role == 5 && (!extras || w.coreWin()));
      if (w.isOpen() && !d) w.close();
      else if (w.isOpen()) {
        boolean v4 = w.bar != null && w.bar.fixed != null;
        Rectangle r = new Rectangle(p.getInt(w.key + ".x", w.win.getX()), p.getInt(w.key + ".y", w.win.getY()), p.getInt(w.key + (v4 ? ".v4w" : ".w"), w.win.getWidth()), p.getInt(w.key + (v4 ? ".v4h" : ".h"), w.win.getHeight()));
        if (onAScreen(r)) w.win.setBounds(r);
      }
    }
    if (!BattlefieldWindow.wanted() && battleWin.isOpen()) battleWin.close(true);
    else if (BattlefieldWindow.isOpen()) {
      java.util.prefs.Preferences p = BattlefieldWindow.prefs(); JFrame f = BattlefieldWindow.frame();
      Rectangle r = new Rectangle(p.getInt("x", f.getX()), p.getInt("y", f.getY()), p.getInt("w", f.getWidth()), p.getInt("h", f.getHeight()));
      if (onAScreen(r)) { f.setExtendedState(Frame.NORMAL); f.setBounds(r); if (p.getBoolean("full", true)) f.setExtendedState(Frame.MAXIMIZED_BOTH); }
    }
    placeHands(); band.revalidate(); band.repaint();
    refresh();   // opens what is to be detached (the card windows' and the battlefield's sync)
  }
  /** Mostly on a screen there now (a window kept for screens since unplugged is left where it is). */
  static boolean onAScreen(Rectangle r) {
    try {
      for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
        Rectangle i = d.getDefaultConfiguration().getBounds().intersection(r);
        if (!i.isEmpty() && i.width * (long) i.height * 2 >= r.width * (long) r.height) return true;
      }
    } catch (RuntimeException | Error e) { }
    return false;
  }
  /** F3: every window of the game back into the main one; F3 again, as they were. */
  boolean[] windowsBefore;
  void resetWindowsKey() {
    Window main = SwingUtilities.getWindowAncestor(this);
    if (windowsBefore == null) {
      windowsBefore = new boolean[] { handWin.isOpen(), rackWin.isOpen(), BattlefieldWindow.isOpen(), handWin2.isOpen() };
      if (handWin.isOpen()) { handWin.prefs().putBoolean(handWin.key + ".detached", false); handWin.close(); }
      if (handWin2.isOpen()) { handWin2.prefs().putBoolean(handWin2.key + ".detached", false); handWin2.close(); }
      if (rackWin.isOpen()) { rackWin.prefs().putBoolean(rackWin.key + ".detached", false); rackWin.close(); }
      if (battleWin.isOpen()) battleWin.toggle();   // the battlefield back in the main window (swap only brought a window forward)
      note(I18n.t("ui.keys.windowsReset"));
    } else {
      boolean[] b = windowsBefore; windowsBefore = null;
      if (b[0] && !handWin.isOpen()) handWin.open();
      if (b[3] && !handWin2.isOpen()) handWin2.open();
      if (b[1] && !rackWin.isOpen()) rackWin.open();
      if (b[2] && !battleWin.isOpen()) battleWin.toggle();
      note(I18n.t("ui.keys.windowsBack"));
    }
    placeHands(); band.revalidate(); band.repaint();
  }
  /**
   * The keyboard's three answers (Mark, 13 Nov 2026; the keyboard standard): Ctrl/Cmd+S Stand (and fight: no square, no
   * Retire and Reform), Ctrl/Cmd+E Retire and Reform, Ctrl/Cmd+N No Battle (a combat marked and not rolled is
   * cancelled; a Bonus Attack declined). Each does what its button does, and only when that button is offered.
   */
  boolean answerKey(int key) {
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (key == KeyEvent.VK_N && manualCombat != null && !manualRolled) { JDialog mc = manualCombat; manualCombat = null; mc.dispose(); flash(I18n.t("ui.manual.noBattleDone")); return true; }
    if (d == null || !c.canAct(d.side)) return false;
    List<String> o = d.options;
    if (key == KeyEvent.VK_S) {
      if (d.kind == Kind.RESPOND && o.contains("STAND")) { act(new Action(Action.Type.RESPOND, "STAND")); return true; }
      if (d.kind == Kind.RESPOND && o.contains("NONE") && (o.contains("SQUARE") || o.contains("RETIRE"))) { act(new Action(Action.Type.RESPOND, "NONE")); return true; }
      return false;
    }
    if (key == KeyEvent.VK_E) {
      if (d.kind == Kind.RESPOND && o.contains("RETIRE")) { act(new Action(Action.Type.RESPOND, "RETIRE")); return true; }
      return false;
    }
    // No Battle
    if (d.kind == Kind.COMBAT && board.pendingTarget != null) { board.pendingTarget = null; board.cacChosen.clear(); refresh(); board.repaint(); return true; }
    if (d.kind == Kind.BONUS_ATTACK && d.canDecline) { act(new Action(Action.Type.DECLINE)); return true; }
    return false;
  }

  // ---------------------------------------------------------------- Manual combat (#282 stage 2)
  JDialog manualCombat; boolean manualRolled;
  /** How many dice (1 to 16), starting at n; null if cancelled. */
  Integer askDice(int n) {
    JSpinner sp = new JSpinner(new SpinnerNumberModel(Math.max(1, Math.min(16, n)), 1, 16, 1));
    int ok = JOptionPane.showConfirmDialog(this, new Object[] { I18n.t("ui.manual.howMany"), sp }, I18n.t("ui.manual.rollDice"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
    return ok == JOptionPane.OK_OPTION ? (Integer) sp.getValue() : null;
  }
  /**
   * Attacker and target marked (Mark, 13 Nov 2026, "Combat in Manual, agreed"): the engine's dice count with its reasons;
   * Roll N dice (another number may be chosen) through the module's dice, secured online; No Battle (also Ctrl/Cmd+N)
   * cancels while nothing is rolled. Then the hits and flags counted, Apply hits takes the blocks off, and a Leader with
   * the target can be checked. Retreats are dragged.
   */
  void manualAttack(Piece a, Piece t) {
    Game g = c.game(); if (g == null) return;
    if (manualCombat != null) manualCombat.dispose();
    List<Object> why = new ArrayList<>(); int n;
    try { n = Combat.previewDice(g, a, t.hex, why); } catch (RuntimeException ex) { n = 0; why.clear(); }
    String reasons = why.isEmpty() ? "" : " (" + I18n.r(g, Msg.of("list", Msg.join(why))) + ")";
    JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this), I18n.t("ui.manual.combatTitle"), Dialog.ModalityType.MODELESS);
    manualCombat = dlg; manualRolled = false;
    JPanel p = new JPanel(new BorderLayout(8, 8)); p.setBorder(BorderFactory.createEmptyBorder(12, 16, 10, 16));
    JLabel head = new JLabel("<html><b>" + I18n.piece(g, a) + " → " + I18n.piece(g, t) + "</b><br>" + I18n.t("ui.manual.engineDice", n) + reasons + "</html>");
    p.add(head, BorderLayout.NORTH);
    JSpinner count = new JSpinner(new SpinnerNumberModel(Math.max(1, Math.min(16, n)), 1, 16, 1));
    JPanel mid = new JPanel(new FlowLayout(FlowLayout.LEFT)); mid.add(new JLabel(I18n.t("ui.manual.howMany"))); mid.add(count);
    JLabel result = new JLabel(" "); JPanel centre = new JPanel(new BorderLayout()); centre.add(mid, BorderLayout.NORTH); centre.add(result, BorderLayout.CENTER);
    p.add(centre, BorderLayout.CENTER);
    JPanel south = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    JButton roll = new ccue.ui.ReadableButton(I18n.t("ui.manual.roll", count.getValue())), noBattle = new ccue.ui.ReadableButton(I18n.t("ui.manual.noBattle"));
    JButton apply = new ccue.ui.ReadableButton(I18n.t("ui.manual.applyHits")), leader = new ccue.ui.ReadableButton(I18n.t("ui.manual.leaderCheck")), close = new ccue.ui.ReadableButton(I18n.t("ui.about.close"));
    count.addChangeListener(ev -> roll.setText(I18n.t("ui.manual.roll", count.getValue())));
    apply.setVisible(false); leader.setVisible(false); close.setVisible(false);
    south.add(noBattle); south.add(roll); south.add(apply); south.add(leader); south.add(close);
    p.add(south, BorderLayout.SOUTH);
    final int before = g.historySize();
    final int[] hits = { 0 };
    javax.swing.Timer watch = new javax.swing.Timer(250, null);
    watch.addActionListener(ev -> {
      Game cg = c.game(); if (cg == null) { watch.stop(); return; }
      if (cg.historySize() <= before || cg.rolls.isEmpty()) return;
      Combat.Roll r = cg.rolls.get(cg.rolls.size() - 1); if (r.targetId != t.id || r.result == null) return;
      watch.stop();
      hits[0] = 0; int flags = 0;
      for (Face f : r.faces) { if (r.hitFaces != null && r.hitFaces.contains(f)) hits[0]++; if (f == Face.FLAG) flags++; }
      Piece tt = cg.piece(t.id);
      String fl = flags > 0 ? "<br>" + I18n.t("ui.manual.flagsDrag", flags) : "";
      result.setText("<html><b>" + I18n.r(cg, r.result) + "</b>" + fl + "</html>");
      // the dice as thrown, the hitting ones ringed, in place of the count: nothing left to choose (Mark, 14 Nov 2026)
      mid.removeAll();
      for (Face f : r.faces) {
        BufferedImage im = Art.get("die_" + f.name() + ".png");
        JLabel die = im != null ? new JLabel(ccue.ui.SharpIcon.of(im, 34, 34)) : new JLabel(f.sym());
        boolean hit = r.hitFaces != null && r.hitFaces.contains(f);
        die.setBorder(hit ? BorderFactory.createLineBorder(new Color(0xc0392b), 3) : BorderFactory.createEmptyBorder(3, 3, 3, 3));
        mid.add(die);
      }
      mid.revalidate();
      roll.setVisible(false); noBattle.setVisible(false);
      apply.setVisible(hits[0] > 0 && tt != null && !tt.gone); close.setVisible(true);
      leader.setVisible(tt != null && tt.hex != null && cg.leaderAt(tt.hex) != null);
      dlg.pack();
    });
    roll.addActionListener(ev -> { manualRolled = true; overrideWithReason("ROLL", String.valueOf(count.getValue()), String.valueOf(a.id), String.valueOf(t.id)); watch.start(); });
    noBattle.addActionListener(ev -> { dlg.dispose(); flash(I18n.t("ui.manual.noBattleDone")); });
    apply.addActionListener(ev -> {
      Game cg = c.game(); Piece tt = cg == null ? null : cg.piece(t.id); if (tt == null || tt.gone) { apply.setVisible(false); return; }
      if (hits[0] >= tt.blocks) overrideWithReason("REMOVE", String.valueOf(tt.id)); else overrideWithReason("BLOCKS", String.valueOf(tt.id), String.valueOf(tt.blocks - hits[0]));
      apply.setVisible(false); dlg.pack();
    });
    leader.addActionListener(ev -> {
      Game cg = c.game(); Piece tt = cg == null ? null : cg.piece(t.id); Board.Hex at = tt == null ? null : tt.hex;
      Piece l = at == null || cg == null ? null : cg.leaderAt(at); if (l == null) return;
      overrideWithReason("ROLL", "2", String.valueOf(a.id), String.valueOf(l.id)); leader.setVisible(false); dlg.pack();
    });
    close.addActionListener(ev -> dlg.dispose());
    dlg.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent ev) { watch.stop(); if (manualCombat == dlg) manualCombat = null; } });
    dlg.setContentPane(p); dlg.pack(); dlg.setMinimumSize(new Dimension(420, dlg.getHeight())); dlg.setLocationRelativeTo(this); dlg.setVisible(true);
  }
  @Override public void addNotify() { super.addNotify(); KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(tourKeys); KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(undoKeys); fnKeys.start(); }
  @Override public void removeNotify() { KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(tourKeys); KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(undoKeys); fnKeys.stop(); cards.closeAll(); if (handOver != null) handOver.dispose(); super.removeNotify(); }
  /** The side whose unit is attacked in the battle in progress, or null. */
  Side defenderSide(Game g) {
    Object[] bp = g.battleInProgress(); if (bp == null) return null;
    Board.Hex t = (Board.Hex) bp[1]; Piece du = g.unitAt(t); if (du == null) du = g.leaderAt(t);
    return du == null ? null : du.side;
  }
  /**
   * For a player whose unit is attacked while the battle goes on without asking him (#161, #163, Mark, 10 Nov 2026): the
   * attack and the dice coming, and why he is not asked (no reaction is possible, or his standing choice not to be asked).
   * Null when this player is not the defender of a battle in progress, or is the one deciding.
   */
  /**
   * A side this player plays that holds First Strike but, this turn, was not asked about it because the player chose not to
   * be (Marc, #188: the attack rolls at once, so nothing else says so). Only this player's own hand is looked at. Null if none.
   */
  Side fsNotOffered(Game g) {
    if (g == null || c.replayingLog()) return null;
    for (Side s : Side.values()) if (c.canAct(s) && s != g.active() && g.reactionSkippedThisTurn(s) && g.hand(s).contains(Card.FIRST_STRIKE)) return s;
    return null;
  }
  String attackComing(Game g, Decision d) {
    Object[] bp = g.battleInProgress(); if (bp == null) return null;
    Side ds = defenderSide(g); if (ds == null || !c.canAct(ds) || (d != null && d.side == ds)) return null;
    Piece a = g.piece((Integer) bp[0]); Board.Hex t = (Board.Hex) bp[1];
    Piece du = g.unitAt(t); if (du == null) du = g.leaderAt(t);
    if (a == null || du == null || a.side == ds) return null;
    int n; try { n = ccnue.engine.Combat.previewDice(g, a, t, new ArrayList<>()); } catch (RuntimeException e) { n = 0; }
    String why = I18n.t(g.firstStrikeSkipMode(ds) > 0 ? "ui.panel.attackSkipped" : "ui.panel.attackNoReaction");
    return I18n.t("ui.panel.attackComing", I18n.piece(g, a), I18n.piece(g, du), n, why);
  }
  /** Whether the prompt was last built while a step was on its way: however the wait ended (answered, refused, given up), the
   *  buttons come back. */
  private boolean waitShown;
  void waitTick() { if (c.game() != null && (c.stepWaiting() != null) != waitShown) refresh(); }
  void refreshPrompt() { waitShown = c.stepWaiting() != null; refreshPrompt0(); promptRoles(); bubbleUpdate(); }
  /**
   * After the prompt is built (core standard "Prompt buttons", Mark 1 Dec 2026): the step's tag, no side name before the
   * player's own prompt once the tag says the step is his, the phase's finish button red with the cue while units can still
   * act (core EndTurnCue) and green with a tick when none can, and the buttons in their roles' order (Go first, Optional last).
   */
  void promptRoles() {
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (classicLook || g == null) { promptTag.set(null, null, null); attention.waiting(null); return; }
    ccue.ui.PromptKit.Step step = null; String words = null; Color tint = null;
    if (d != null && d.side != null && d.kind != Kind.GAME_OVER && tourStep < 0 && g.historySize() > 0 && !c.replayingLog()) {
      boolean mine = c.canAct(d.side) && c.stepWaiting() == null;
      if (!mine) { step = ccue.ui.PromptKit.Step.WAITING; words = I18n.t("ui.tag.waiting"); }
      else {
        step = d.canDecline || (BUBBLE_KINDS.contains(d.kind) && d.kind != Kind.LEADER_CHECK) || d.kind == Kind.RETREAT || d.kind == Kind.LEADER_RETREAT ? ccue.ui.PromptKit.Step.CHOICE : ccue.ui.PromptKit.Step.MOVE;
        boolean both = c.canAct(Side.TOP) && c.canAct(Side.BOTTOM);
        if (both) { String sn = I18n.side(g, d.side); words = I18n.t(step == ccue.ui.PromptKit.Step.MOVE ? "ui.tag.sideMove" : "ui.tag.sideChoice", sn); tint = BoardCanvas.nationColor(g.scenario.sideNation.get(d.side)); }
        else words = I18n.t(step == ccue.ui.PromptKit.Step.MOVE ? "ui.tag.yourMove" : "ui.tag.yourChoice");
        // the tag says whose step it is: the sentence doesn't start with the side's name
        String t = promptText.getText(), sn = I18n.side(g, d.side);
        if (t != null && sn != null && !sn.isEmpty()) {
          // "French: move …" → "Move …"; "French (Attack Center): order …" → "Attack Center: order …"
          java.util.regex.Matcher m = java.util.regex.Pattern.compile("^((?:<[^>]+>)*)" + java.util.regex.Pattern.quote(sn) + "(?: \\(([^()]*)\\))?[ \u00a0\u202f]?: (.)", java.util.regex.Pattern.DOTALL).matcher(t);
          if (m.find()) promptText.setText(m.group(1) + (m.group(2) != null ? m.group(2) + ": " + m.group(3) : m.group(3).toUpperCase(getLocale())) + t.substring(m.end()));
        }
      }
    }
    if (d != null && (d.kind == Kind.IGNORE_FLAGS || d.kind == Kind.RETREAT) && c.canAct(d.side) && c.stepWaiting() == null) {   // who brought the flags
      String t = promptText.getText(), by = BoardCanvas.flagsBy(g, d);
      if (t != null && by != null && !t.contains(by)) promptText.setText(t.startsWith("<html>") ? t.replaceFirst("(</div>)?</html>$", " " + by + "$1</html>") : t + " " + by);
      board.flashAttacker(g, d);
    }
    if (d != null && d.kind == Kind.IGNORE_FLAGS && c.canAct(d.side) && c.stepWaiting() == null && !classicLook && !board.flagEnds().isEmpty()) {   // point-and-click retreats
      String t = promptText.getText(), add = I18n.t("ui.retreat.clickHex");
      if (t != null && !t.contains(add)) promptText.setText(t.startsWith("<html>") ? t.replaceFirst("(</div>)?</html>$", " " + add + "$1</html>") : t + " " + add);
    }
    String forced = board.forcedNoticeText();
    if (forced != null) {   // a forced retreat being announced: both players read it, nothing to press meanwhile
      step = ccue.ui.PromptKit.Step.NO_CHOICE; words = I18n.t("ui.tag.noChoice"); tint = null;
      promptText.setText(forced); promptButtons.removeAll();
    }
    promptTag.set(step, words, tint);
    // the gold edge: a question for this screen, once the dice and moves before it have been shown (the prompt is held till
    // then: promptHold); a new turn passed over from the other player counts too, but not one's own next step
    Object ask = null;
    if (d != null && forced == null && (step == ccue.ui.PromptKit.Step.MOVE || step == ccue.ui.PromptKit.Step.CHOICE) && !board.holdPrompt(d)) {
      boolean both = c.canAct(Side.TOP) && c.canAct(Side.BOTTOM);
      if (ASK_KINDS.contains(d.kind) || (d.kind == Kind.PLAY_CARD && !both)) ask = g.historySize() + ":" + d.kind + ":" + d.side;
    }
    if (g.historySize() > 0) ccue.ui.PromptAttention.gameStarted("CCN", Integer.toHexString(g.firstAction().hashCode()));
    attention.waiting(ask);
    // the finish button: what is given up while units can still act
    if (d != null && (d.kind == Kind.MOVE || d.kind == Kind.COMBAT) && c.canAct(d.side)) {
      int left = 0;
      for (Integer id : d.pieces) { Piece p = g.piece(id); if (p != null && !p.gone && !p.isLeader() && (d.kind == Kind.MOVE ? p.moved == 0 && !(board.hasTentative() && id.equals(board.pendingId)) : !p.battled)) left++; }   // a unit shown at its tentative new hex has moved (Richard, MD15, 1 Dec 2026)
      String fin = I18n.t(d.kind == Kind.MOVE ? "ui.panel.finishMovement" : "ui.panel.finishCombat");
      for (Component x : promptButtons.getComponents()) if (x instanceof JButton && fin.equals(label((JButton) x))) {
        JButton b = (JButton) x;
        if (left > 0) {
          ccue.ui.PromptKit.setRole(b, ccue.ui.PromptKit.Role.COSTLY, false);
          ccue.ui.PromptKit.setText(b, I18n.t(d.kind == Kind.MOVE ? "ui.panel.finishLeftMove" : "ui.panel.finishLeftCombat", fin, left));
        } else ccue.ui.PromptKit.setRole(b, ccue.ui.PromptKit.Role.GO, true);
      }
    }
    Component[] cs = promptButtons.getComponents();
    boolean allButtons = cs.length > 1; for (Component x : cs) if (!(x instanceof JButton) || ccue.ui.PromptKit.role((JButton) x) == null) allButtons = false;
    if (allButtons) {
      List<JButton> bs = new ArrayList<>(); for (Component x : cs) bs.add((JButton) x);
      List<JButton> o = fixedSpot ? slotOrdered(bs) : ccue.ui.PromptKit.ordered(bs);
      if (fixedSpot) o = ccue.ui.ChoiceBubble.answerOrder(o, answersLeft);   // left-handed: the way on first (core)
      if (!o.equals(bs)) { promptButtons.removeAll(); for (JButton b : o) promptButtons.add(b); }
    }
    fixSlot();
    wrapPrompt(); prompt.revalidate(); prompt.repaint();
  }
  /** Looks again while a choice waits for the dice (see BoardCanvas.holdPrompt). */
  final javax.swing.Timer promptHold = new javax.swing.Timer(150, e -> promptHoldTick());
  private void promptHoldTick() {
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (d != null && board.holdPrompt(d)) return;
    promptHold.stop(); refreshPrompt(); board.repaint();
  }
  // ------------------------------------------------------------------ choices beside the unit (#130)
  /** Decisions about one unit whose buttons go beside it on the battlefield (Mark, 9 Nov 2026: "the button & reaction
   *  card prompts are disjointed from the main action"); the bar keeps the line of text. */
  static final java.util.EnumSet<Kind> BUBBLE_KINDS = java.util.EnumSet.of(Kind.RESPOND, Kind.BATTLE_BACK, Kind.IGNORE_FLAGS, Kind.BONUS_ATTACK, Kind.ADVANCE, Kind.LEADER_CHECK);
  final JPanel bubble = ccue.ui.ChoiceBubble.panel();   // core ChoiceBubble (v0.140.0), from here
  Board.Hex bubbleHex;
  /** Moves this decision's buttons from the bar into the bubble beside its unit, or puts the bubble away. */
  void bubbleUpdate() {
    ccue.ui.ChoiceBubble.hide(bubble); bubbleHex = null;
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (!ViewOptions.on(ViewOptions.Opt.CHOICE_BUBBLE) || d == null || d.side == null || !c.canAct(d.side) || !BUBBLE_KINDS.contains(d.kind) || tourStep >= 0 || c.canAnswerDifferently() || flashText != null) return;
    Board.Hex h = null;
    for (Integer id : d.pieces) { Piece p = g.piece(id); if (p != null && !p.gone && p.hex != null) { h = p.hex; break; } }
    if (h == null) { Object[] bp = g.battleInProgress(); if (bp != null) h = (Board.Hex) bp[1]; }
    if (h == null || !ccue.ui.ChoiceBubble.show(promptButtons, bubble, board)) return;
    bubbleHex = h;
    positionBubble();
  }
  /** Beside the unit, clear of it (to its right, or its left near the edge), inside the battlefield's window; after each
   *  paint, so it follows a zoom or a pan. */
  void positionBubble() {
    if (bubbleHex == null || bubble.getParent() != board) return;
    Dimension ps = bubble.getPreferredSize();
    java.awt.geom.Point2D cc = board.centre(bubbleHex);
    java.awt.geom.Point2D sc0 = board.toScreen(cc.getX(), cc.getY()); double sx = sc0.getX(), sy = sc0.getY(), rr = BoardCanvas.R * board.scaleAt(cc);
    // the units in the battle (and this one): the bubble keeps clear of them
    List<java.awt.geom.Point2D> keep = new ArrayList<>(); keep.add(new java.awt.geom.Point2D.Double(sx, sy));
    Object[] bp = c.game() == null ? null : c.game().battleInProgress();
    if (bp != null) { Piece at = c.game().piece((Integer) bp[0]); for (Board.Hex hx : new Board.Hex[] { at == null ? null : at.hex, (Board.Hex) bp[1] }) if (hx != null) {
      java.awt.geom.Point2D q = board.centre(hx); keep.add(board.toScreen(q.getX(), q.getY())); } }
    Rectangle r = ccue.ui.ChoiceBubble.place(ps, sx, sy, rr, keep, board.getWidth(), board.getHeight());
    if (!r.equals(bubble.getBounds())) { bubble.setBounds(r); bubble.validate(); }
  }
  void refreshPrompt0() {
    Game g = c.game(); if (g == null) return;   // a refresh queued as the game closed (a resynchronisation on joining)
    Decision d = g.decision();
    promptButtons.removeAll();
    promptText.splitY = -1; promptText.setIcon(null);
    List<String[]> steps = tourSteps(g);
    if (tourStep >= 0 && tourStep < steps.size()) {
      int n = steps.size();
      String[] st = steps.get(tourStep); String p2 = Tour.phase2(st);
      tourPhases.show(tourMode + ":" + tourStep + ":" + st[0], p2 != null);
      String p2div = p2 == null ? "" : "<div>" + p2 + "</div>";
      promptText.setText(I18n.t("ui.panel.tourStep", tourStep + 1, n, st[1] + p2div));
      // Back, Next and the way out in fixed places (core FixedButtons, as the other UE games; Mark, 31 Dec 2026: "fix ccn
      // buttons to (core) standard now used by the rest"): Back greyed on the first page, Next greyed on the last, never
      // a neighbour sliding into its place; the Classic look too
      // (the Classic look greys its own Vassal-style button in the place, so the greyed one looks like the live one)
      JButton back = tourStep > 0 || !fixedSpot ? button(I18n.t("ui.panel.tourBack"), () -> { if (tourStep > 0) { tourStep--; refresh(); } }, false) : null;
      JButton next = tourStep < n - 1 || !fixedSpot ? button(I18n.t("ui.panel.tourNext"), () -> { if (tourStep < n - 1) tourNext(); }, true) : null;
      if (back != null && tourStep == 0) back.setEnabled(false);
      if (next != null && tourStep == n - 1) next.setEnabled(false);
      // before the game: "Start game" on every page (nothing is dealt or set up until then); during a game: back to it
      boolean notStarted = g.historySize() == 0;
      boolean startHere = notStarted && c.canStartGame();   // a copy from the host: the host starts it
      JButton end = button(I18n.t(startHere ? "ui.panel.startGame" : "ui.panel.tourEnd"), () -> { tourStep = -1; if (startHere) c.startGame(); refresh(); }, tourStep == n - 1);
      promptButtons.removeAll();
      boolean leftEnd = fixedSpot && answersLeft;
      if (!fixedSpot) ((FlowLayout) promptButtons.getLayout()).setAlignment(FlowLayout.RIGHT);   // Classic: the places at the strip's end, not after the sentence
      tourFixed.begin("tour", leftEnd).place("back", I18n.t("ui.panel.tourBack")).place("next", I18n.t("ui.panel.tourNext"))
          .place("end", I18n.t("ui.panel.startGame"), I18n.t("ui.panel.tourEnd"));
      if (back != null) tourFixed.put("back", back);
      if (next != null) tourFixed.put("next", next);
      tourFixed.put("end", end);
      tourFixed.done();
      List<java.awt.Component> extra = new ArrayList<>();   // beside the places, on the side away from the strip's end
      if ("OFFER".equals(steps.get(tourStep)[0])) {   // the tutorial's end: the unit types and the terrain, each a tour of its own
        extra.add(button(I18n.t("ui.tour.unitsBtn"), () -> { tourMode = Tour.UNITS; tourStep = 0; refresh(); }, false));
        extra.add(button(I18n.t("ui.tour.terrainBtn"), () -> { tourMode = Tour.TERRAIN; tourStep = 0; refresh(); }, false));
      }
      Boolean off = c.toursOff();
      if (off != null) {   // every tour card (Mark, 24 Nov 2026: "leave them on for all with an easy way to turn them off for future games")
        JCheckBox no = new JCheckBox(I18n.t("ui.tour.offFuture"), off); no.setName("ui.tour.offFuture"); no.setOpaque(false);
        no.setToolTipText(Tip.wrap(I18n.t("ui.tour.offFutureTip"))); no.addActionListener(e -> c.setToursOff(no.isSelected()));
        extra.add(no);
      }
      promptButtons.removeAll();
      if (leftEnd) promptButtons.add(tourFixed);
      for (java.awt.Component x : extra) promptButtons.add(x);
      if (!leftEnd) promptButtons.add(tourFixed);
      wrapPrompt();
      promptText.split(p2div);   // where the second phase's text begins
      prompt.revalidate(); prompt.repaint();
      return;
    }
    tourStopPhases();
    if (!fixedSpot) ((FlowLayout) promptButtons.getLayout()).setAlignment(FlowLayout.LEFT);   // Classic: answers follow the sentence again
    if (g.historySize() == 0 && tourStep < 0) {   // set out, not started: every scenario waits for "Start game"
      int nr = g.scenario.specialRules.size();
      // a copy that came from the host (Mark, 14 Nov 2026: "Start" did nothing there): the host starts the battle
      boolean startHere = c.canStartGame();
      promptText.setText(I18n.t("ui.panel.ready", I18n.text().scenarioPart(g.scenario, "name"), nr > 0 ? I18n.t("ui.panel.readyRules", nr) : I18n.t("ui.panel.readyNoRules"))
        + readyVariants(g) + (startHere ? "" : " " + I18n.t("ui.panel.readyHost")));
      if (nr > 0) button(I18n.t("ui.module.playerAids"), () -> PlayerAids.toggle(this), false);   // the Battle notes are its first tab
      if (extras) {   // the tours: a UE extra (CCN 5.2 has v5's Scenario Notes instead)
        button(I18n.t("ui.tour.modeNormal"), () -> startTour(Tour.NORMAL), false);
        button(I18n.t("ui.tour.modeTutorial"), () -> startTour(Tour.TUTORIAL), false);
      }
      if (startHere) button(I18n.t("ui.panel.startGame"), () -> { c.startGame(); refresh(); }, true);
      wrapPrompt(); prompt.revalidate(); prompt.repaint();
      return;
    }
    if (d == null) { promptText.setText(" "); wrapPrompt(); prompt.revalidate(); prompt.repaint(); return; }
    boolean mine = d.side != null && c.canAct(d.side);
    String wait = mine && !c.replayingLog() ? c.stepWaiting() : null;
    if (wait != null) { promptText.setText(wait); wrapPrompt(); prompt.revalidate(); prompt.repaint(); return; }   // the step made: its buttons go at once
    Msg pm = d.msg;
    // cavalry that must follow up (impetuous): the prompt's "or Stay" left out (Rolica playtest, Mark, 13 Nov 2026: the
    // follow-up's clicks were unclear)
    if (pm != null && d.kind == Kind.ADVANCE && !d.canDecline && java.util.Set.of("prompt.breakthrough", "prompt.takeGround", "prompt.extraHex").contains(pm.key)) pm = new Msg(pm.key + "Must", pm.args);
    // an arrival (MD15's Prussians): the prompt names the unit or Leader picked to set up next (board.arrivalKind)
    if (pm != null && d.kind == Kind.SELECT_HEX && ("prompt.arrivalUnit".equals(pm.key) || "prompt.arrivalLeader".equals(pm.key))) {
      Object[] ch = board.arrivalPicked(g);
      if (ch != null) {
        String lb = (String) ch[2]; int leftAll = 0; for (Object[] x : g.arrivalChoices()) leftAll += (Integer) x[1];
        pm = lb.startsWith("unit.") ? new Msg("prompt.arrivalUnit", d.side, Msg.k(lb), leftAll) : new Msg("prompt.arrivalLeader", d.side, lb);
      }
    }
    // the end-turn press names ◀ Back only when Back can take a step back now: not after dice, a draw or a reveal with
    // nothing to decide (Mark, 26 Dec 2026: "Don't say it unless an actual undo is possible!")
    if (pm != null && "prompt.endTurnConfirm".equals(pm.key) && !c.canUndo()) pm = new Msg("prompt.endTurnConfirmNoBack", pm.args);
    String dp = pm != null ? I18n.r(g, pm) : d.prompt;
    String text = dp;
    if (flashText != null) text = (flashWarn ? "⚠ " : "") + flashText;
    else if (!mine && d.kind != Kind.GAME_OVER) {
      // drop the leading "Side:" / "Side (card):" of the prompt (also " :" and full-width colons)
      text = "<html>" + I18n.t("ui.panel.waitingFor", I18n.side(g, d.side), dp.replaceFirst("^[^:\uFF1A]*[:\uFF1A]\\s*", ""));
      if (d.side != g.active()) text += "<br>" + I18n.t("ui.panel.theirChoice");
      String note = c.opponentNote(); if (note != null) text += "<br><i>" + note + "</i>";
      String coming = attackComing(g, d); if (coming != null) text += "<br><b>" + coming + "</b>";
      text += "</html>";
    }
    if (mine && flashText == null && d.kind == Kind.RESPOND && d.msg != null && d.msg.key.equals("prompt.respondAttack")) {   // the attack, in full (Mark, 11 Nov 2026)
      Msg sum = ccnue.engine.Combat.attackSummary(g);
      // the summary says it all: the short headline ("attacks … with 4 dice — respond") is not repeated above it (Mark,
      // 14 Nov 2026: "duplicate text ??"); the side to answer leads it
      // "reaction possible or not" (Mark, 17 Nov 2026, Czarnowo [t4.4.105]): the player's own prompt says when his cards allow none
      boolean any = false; for (String o : myOpts(d)) if (!o.equals("NONE") && !o.startsWith("NONE:")) any = true;
      if (sum != null) text = "<html><b>" + I18n.side(g, d.side) + ": " + I18n.r(g, sum) + "</b><br>" + I18n.t(any ? "ui.panel.clickUnitToRoll" : "ui.panel.noReaction") + "</html>";
    }
    if (flashText == null && d.kind == Kind.RESPOND && d.msg != null && d.msg.key.equals("prompt.confirmAttack")) {   // Confirmed rolls: the attack and its dice, on both boards
      Msg sum = ccnue.engine.Combat.attackSummary(g);
      if (sum != null) text = "<html><b>" + I18n.side(g, d.side) + ": " + I18n.r(g, sum) + "</b><br>" + (mine ? (fixedSpot ? confirmHint(g, d) : I18n.r(g, d.msg)) : I18n.t("ui.panel.theirChoice")) + "</html>";
    }
    if (g.catchingUp() && flashText == null) text = text.startsWith("<html>") ? "<html>" + I18n.t("ui.panel.catchUpPrompt", text.substring(6)) : I18n.t("ui.panel.catchUpPrompt", text);
    if (d.side != null && g.manual(d.side) && flashText == null) {   // Manual (#282): said on every prompt of a side playing in it
      String badge = I18n.t("ui.manual.badge", I18n.side(g, d.side)) + " ";
      text = text.startsWith("<html>") ? "<html><b>" + badge + "</b>" + text.substring(6) : badge + text;
    }
    Side unasked = flashText == null ? fsNotOffered(g) : null;
    if (unasked != null) {   // First Strike held but not offered, by the player's own "don't ask" choice (Marc, #188)
      String note = "<i>" + I18n.t("ui.panel.fsNotOffered", I18n.side(g, unasked)) + "</i>";
      text = text.startsWith("<html>") ? text.replaceFirst("(?i)</html>\\s*$", "") + "<br>" + note + "</html>" : "<html>" + text + "<br>" + note + "</html>";
    }
    promptText.setText(text);
    // play by email (Mark, 3 Nov 2026): the sender may assume the opponent's reaction and play on; the receiver, stepping
    // through the log, may answer differently instead
    if (c.canAnswerDifferently()) {   // the step just shown was assumed for this player: step on, or answer it here
      promptText.setText("<html>" + I18n.t("ui.panel.assumedForYou", c.assumedText()) + "</html>");
      button(I18n.t("ui.panel.answerDifferently"), c::answerDifferently, true).setToolTipText(Tip.wrap(I18n.t("ui.panel.answerDifferentlyTip")));
      wrapPrompt(); prompt.revalidate(); prompt.repaint();
      return;
    }
    Side askBack = null;
    if (!mine && attackComing(g, d) != null) {   // not asked because of a standing choice: the button asks again from the next combat
      Side ds = defenderSide(g);
      if (ds != null && g.firstStrikeSkipMode(ds) > 0 && !c.replayingLog()) askBack = ds;
    }
    if (askBack == null) askBack = fsNotOffered(g);   // or First Strike held but not offered this turn (Marc, #188)
    if (askBack != null) {
      Side ab = askBack;
      button(I18n.t("ui.panel.blockBtn"), () -> act(new Action(Action.Type.SETTING, ab.name(), "FS_ASK")), false).setToolTipText(Tip.wrap(I18n.t("ui.panel.blockTip")));
    }
    // a choice that follows the dice waits for them and their hits to be shown (Eylau playtest, 11 Nov 2026): the text now,
    // the buttons when the board has finished
    // and the text says only what is being fought meanwhile, never the result before the dice show it (core standard "The
    // board never runs ahead of the game", Mark 25 Nov 2026)
    if (board.holdPrompt(d)) {
      Combat.Roll last = g.rolls.isEmpty() ? null : g.rolls.get(g.rolls.size() - 1);
      String fought; try { fought = last != null && last.title != null ? I18n.r(g, last.title) : "…"; } catch (RuntimeException e) { fought = "…"; }
      promptText.setText(fought + "…");
      if (!promptHold.isRunning()) promptHold.start(); wrapPrompt(); prompt.revalidate(); prompt.repaint(); return;
    }
    if (mine) visitButton(g, d);
    if (d.kind == Kind.GAME_OVER && !c.replayingLog()) {   // the score and what next (Mark, 11 Nov 2026)
      button(I18n.t("ui.flow.btn.score"), c::gameOverDialog, true);
      if (c.matchOver()) button(I18n.t("ui.flow.btn.matchResult"), c::matchDialog, false);
      String post = Tournaments.forumPost(g);   // a tournament game: its result as the tournament's forum asks for it
      if (post != null) {
        JButton[] cp = new JButton[1];
        cp[0] = button(I18n.t("ui.tourn.copyPost"), () -> {
          java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.StringSelection(post), null);
          cp[0].setText(I18n.t("ui.tourn.copiedShort")); cp[0].setToolTipText(Tip.wrap(I18n.t("ui.tourn.copied")));
        }, ccue.ui.PromptKit.Role.OPTIONAL);
        cp[0].setToolTipText(Tip.wrap(I18n.t("ui.tourn.copyPostTip")));
      }
    }
    if (!mine && d.kind != Kind.GAME_OVER && !c.replayingLog())
      for (Object[] as : c.assumable()) button((String) as[0], () -> c.assume((Action) as[1]), false).setToolTipText(Tip.wrap(I18n.t("ui.panel.assumeTip")));
    // the computer's timeline roll waits, as the player's does, while the last turn's dice are read: the player says when
    // (Mark, MD15 v BernaBot, 3 Dec 2026)
    if (!mine && d.kind == Kind.RESPOND && d.options.size() == 1 && "TIMELINE_ROLL".equals(d.options.get(0)) && !c.replayingLog()
        && BoardCanvas.computerSide(g, d.side) && c.canAct(d.side.other()) && board.lastTurnDiceShowing() && !c.computerRollReleased()) {
      promptText.setText(I18n.t("ui.panel.timelineAfterDice"));
      button(I18n.t("ui.panel.respond.TIMELINE_ROLL"), () -> { c.releaseComputerRoll(); refresh(); }, true);
    }
    if (mine) switch (d.kind) {
      case PLAY_CARD:
        if (selectedCard != null && d.cards.contains(selectedCard) && !hand.sectionChoices(g, selectedCard).isEmpty())   // Epic: its section on the card itself
          promptText.setText(I18n.t("ui.panel.sectionOnCard", I18n.card(selectedCard)));
        else if (selectedCard != null && d.cards.contains(selectedCard)) button(I18n.t("ui.panel.playCard", I18n.card(selectedCard)), () -> { Card cd = selectedCard; selectedCard = null; act(new Action(Action.Type.PLAY_CARD, cd.name())); }, true);
        if (selectedCard != null && d.cards.contains(selectedCard)) {   // a card activated (core standard, Mark 1 Dec 2026): raised, its face ahead, Cancel puts it back
          cardAhead(selectedCard);
          button(I18n.t("ui.panel.cancel"), () -> { selectedCard = null; selectedPos = -1; refresh(); }, false);
        }
        else promptText.setText(flashText != null ? text : I18n.t("ui.panel.clickCard", dp));
        break;
      case ORDER: {
        // the card's own orders, as counted against its limit; pieces ordered besides it shown apart (#165: a Leader Bonus
        // Order on a unit with its Leader read as two more against Bayonet Charge's four)
        int n = g.cardOrders(), extra = g.extraOrders();
        // fewer ordered than the card allows, with units still eligible (Mark, 0.1.75): ask before ending the orders
        boolean more = false; if (d.max > 0) for (int id : d.pieces) { Piece x = g.piece(id); if (!x.ordered && !x.isLeader()) more = true; }
        if (more && confirmShortAt == g.historySize()) {
          promptText.setText(I18n.t("ui.panel.ordersShort", n, d.max));
          button(I18n.t("ui.panel.ordersShortYes", n), () -> { confirmShortAt = -1; act(new Action(Action.Type.ORDERS_DONE)); }, true);
          button(I18n.t("ui.panel.ordersShortBack"), () -> { confirmShortAt = -1; refresh(); }, false);
          break;
        }
        String done = extra > 0 ? (d.max > 0 ? I18n.t("ui.panel.doneOrderingMaxExtra", n, d.max, extra) : I18n.t("ui.panel.doneOrderingExtra", n, extra))
            : d.max > 0 ? I18n.t("ui.panel.doneOrderingMax", n, d.max) : I18n.t("ui.panel.doneOrdering", n);
        button(done, () -> {
          if (more2(c.game())) { confirmShortAt = c.game().historySize(); refresh(); return; }
          act(new Action(Action.Type.ORDERS_DONE));
        }, true).setToolTipText(Tip.wrap(I18n.t("ui.panel.doneOrderingTip") + (extra > 0 && g.option(Game.FIX_1111C) ? " " + I18n.t("ui.panel.lboTip") : "")));
        break;
      }
      case ASSIGN:   // EPIC with 4 players: the CIC keeps one card and gives the other to his sub-commander
        if (d.msg != null && d.msg.key.startsWith("prompt.mcgBoard")) {   // McGilchrist's two boards: which card on which board
          for (String o : d.options) {
            int b = Integer.parseInt(o); StringBuilder lb = new StringBuilder();
            for (int i = 0; i < d.cards.size(); i++) { if (lb.length() > 0) lb.append("; "); lb.append(I18n.t("ui.panel.mcgOn", I18n.card(d.cards.get(i)), I18n.t("mcg.board." + (i == 0 ? b : 1 - b)))); }
            button(lb.toString(), () -> act(new Action(Action.Type.ASSIGN, o)), false);
          }
          break;
        }
        if (c.game().players() >= 6) {   // 6 and 8 players: which commander gets each card
          for (String o : d.options) {
            String[] st = o.split(","); StringBuilder lb = new StringBuilder();
            for (int i = 0; i < st.length && i < d.cards.size(); i++) { if (lb.length() > 0) lb.append("; "); lb.append(I18n.t("ui.panel.assignTo", I18n.card(d.cards.get(i)), I18n.t("seat." + st[i]))); }
            button(lb.toString(), () -> act(new Action(Action.Type.ASSIGN, o)), false);
          }
          break;
        }
        for (String o : d.options) {
          int keep = Integer.parseInt(o);
          // short enough for both buttons to sit after the sentence in a narrow window (the tutorial's, beside its coach);
          // the sentence and the tooltip say who gets the other card
          button(I18n.t("ui.panel.assignPlay", I18n.card(d.cards.get(keep)), I18n.card(d.cards.get(1 - keep))), () -> act(new Action(Action.Type.ASSIGN, o)), false)
            .setToolTipText(Tip.wrap(I18n.t("ui.panel.assignKeep", I18n.card(d.cards.get(keep)), I18n.card(d.cards.get(1 - keep)))));
        }
        break;
      case ORDER_SECTION:
        if (mine && d.msg != null && d.msg.args.length > 1 && d.msg.args[1] instanceof Card) {   // the section a card was dropped on (drag and drop)
          Board.Flank f = dropSection.remove((Card) d.msg.args[1]);
          if (f != null && d.options.contains(f.name())) { SwingUtilities.invokeLater(() -> { Decision n = c.game().decision(); if (n == d) act(new Action(Action.Type.ORDER_SECTION, f.name())); }); }
        }
        boolean fmAsk = d.msg != null && "prompt.forceMarch".equals(d.msg.key);
        if (mine && fmAsk && marchPick != null) {   // the section chosen on the card as it was played (outside Epic)
          Board.Flank f = (Board.Flank) marchPick[0]; boolean now = marchPick[1].equals(g.turnNumber()); marchPick = null;
          if (now && d.options.contains(f.name())) { SwingUtilities.invokeLater(() -> { Decision n = c.game().decision(); if (n == d) act(new Action(Action.Type.ORDER_SECTION, f.name())); }); }
        }
        List<String> secs = new ArrayList<>(d.options);
        if (fmAsk) { secs.clear(); for (Board.Flank f : Board.Flank.values()) secs.add(f.name()); }   // a section without infantry is not offered (TYPE_SECTIONS): shown greyed with its 0
        for (String o : secs) {
          String lb = o.startsWith("HALF:") ? capital(I18n.t("gb.half." + o.substring(5))) : I18n.t("ui.panel.section." + o);
          List<Piece> fm = null;
          if (fmAsk && d.side != null) try { fm = g.forceMarchUnits(d.side, Board.Flank.valueOf(o)); } catch (IllegalArgumentException ex) { fm = null; }
          if (fm != null) lb = I18n.t("ui.panel.sectionCount", lb, fm.size());   // Marc, 23 Dec 2026: "Left (2) Center (4) Right (1)"
          JButton b = button(lb, () -> act(new Action(Action.Type.ORDER_SECTION, o)), false);
          if (fm != null) {
            if (fm.isEmpty() && mine || !d.options.contains(o)) b.setEnabled(false);
            List<Hex> hx = new ArrayList<>(); for (Piece p : fm) hx.add(p.hex);
            b.addMouseListener(new MouseAdapter() {
              @Override public void mouseEntered(MouseEvent e) { board.lightMarch(hx); }
              @Override public void mouseExited(MouseEvent e) { board.lightMarch(null); }
            });
          }
        }
        break;
      case MOVE: {
        if (board.selected != null) promptText.setText(I18n.t("ui.panel.moveHint", text, I18n.piece(g, g.piece(board.selected))));
        // Leadership: a Leader may leave his unit, which then has no order (Mark, 16 Nov 2026, Corunna [t5.1.171]: only
        // Leader Bonus Orders, or in EPIC and Grand Battles another card, can order it then); said while nothing has moved
        else if (mine && g.effectiveCard() == Card.LEADERSHIP) {
          boolean moved = false, alone = false;
          for (int id : d.pieces) { Piece q = g.piece(id); if (q.moved > 0 || q.moveDone) moved = true; if (g.leaderMovesAlone(q)) alone = true; }
          if (alone && !moved) { String base = promptText.getText(); if (base.startsWith("<html>")) base = base.substring(6).replace("</html>", ""); promptText.setText("<html>" + base + "<br>" + I18n.t("ui.panel.leadershipDetach") + "</html>"); }
        }
        Piece jm = mine && d.side != null ? g.iflJustMoved(d.side) : null;
        justMovedId = jm == null ? -1 : jm.id;
        if (jm != null) {   // IFL can still be played on the unit that has just moved (Mark, 11 Nov 2026)
          String base = promptText.getText(); if (base.startsWith("<html>")) base = base.substring(6).replace("</html>", "");
          promptText.setText("<html>" + base + "<br><b>" + I18n.t("ui.panel.iflStill", I18n.text().tactician(Tactician.INFANTRY_FORWARD_LEADER), I18n.piece(g, jm)) + "</b></html>");
        }
      }
        if (!c.isCic()) {   // a sub-commander reports that he has finished; his Commander in Chief ends the phase
          button(I18n.t("ui.panel.seatReady"), () -> { board.commitPending(); board.selected = null; act(new Action(Action.Type.SETTING, d.side.name(), "READY", c.mySeatName())); }, true);
          break;
        }
        button(I18n.t("ui.panel.finishMovement"), () -> {
          // a lesson that is not ready to end movement says what it wants, and the move picked up stays undecided (the
          // Christmas Eve review, 20 Dec 2026: committing it first left the step with nothing to take back)
          if (!c.accepts(new Action(Action.Type.MOVES_DONE))) { act(new Action(Action.Type.MOVES_DONE)); return; }
          board.commitPending(); board.selected = null; if (c.game().decision() != null && c.game().decision().kind == Kind.MOVE) act(new Action(Action.Type.MOVES_DONE)); }, true).setToolTipText(Tip.wrap(I18n.t("ui.panel.finishMovementTip")));
        break;
      case COMBAT:
        if (board.pendingTarget != null && board.selected != null) {
          Piece a = g.piece(board.selected);
          boolean gb = Board.distance(a.hex, board.pendingTarget) > 1;
          if (gb) {
            // Grand Battery: the batteries ringed in gold fire together; the buttons say how many dice each choice rolls
            Hex t = board.pendingTarget; List<Integer> chosen = new ArrayList<>(board.cacChosen);
            boolean ok = chosen.isEmpty() || Combat.isGrandBattery(g, a, t, chosen);
            promptText.setText(I18n.t("ui.panel.grandBatteryHint", I18n.piece(g, a)));
            if (!chosen.isEmpty()) {
              JButton b = button(I18n.t("ui.panel.grandBatteryFire", chosen.size() + 1, Combat.rangedDice(g, a, t, chosen)), () -> board.attack(board.selected, board.pendingTarget), true);
              b.setEnabled(ok);
            }
            button(I18n.t("ui.panel.fireAlone", Combat.rangedDice(g, a, t, Collections.emptyList())), () -> { board.cacChosen.clear(); board.attack(board.selected, board.pendingTarget); }, chosen.isEmpty());
          } else {
            promptText.setText(I18n.t("ui.panel.caTarget", I18n.piece(g, a)));
            for (Integer id : BoardCanvas.supportCandidates(g, a, board.pendingTarget)) {
              JCheckBox cb = new JCheckBox(I18n.piece(g, g.piece(id)), board.cacChosen.contains(id)); cb.setOpaque(false);
              cb.addActionListener(e -> { if (cb.isSelected()) board.cacChosen.add(id); else board.cacChosen.remove(id); });
              promptButtons.add(cb);
            }
            button(I18n.t("ui.panel.battle"), () -> board.attack(board.selected, board.pendingTarget), true);
          }
          button(I18n.t("ui.panel.cancel"), () -> { board.pendingTarget = null; board.cacChosen.clear(); refresh(); }, false);
        } else {
          if (board.selected != null) promptText.setText(I18n.t("ui.panel.combatHint", text, I18n.piece(g, g.piece(board.selected))));
          if (board.selected != null && !BoardCanvas.gbPartners(g, g.piece(board.selected)).isEmpty()) {   // Grand Battery: pick the batteries first
            int n = board.cacChosen.size();
            promptText.setText(n == 0 ? I18n.t("ui.panel.gbPick", I18n.piece(g, g.piece(board.selected))) : I18n.t("ui.panel.gbChosen", I18n.piece(g, g.piece(board.selected)), n));
            if (n > 0) button(I18n.t("ui.panel.gbClear"), () -> { board.cacChosen.clear(); refresh(); board.repaint(); }, false);
          }
          else if (board.selected != null && !BoardCanvas.prePartners(g, g.piece(board.selected), board.cacChosen).isEmpty()) {   // Combined Arms: the artillery before or after the target
            int n = board.cacChosen.size();
            promptText.setText(n == 0 ? I18n.t("ui.panel.caPick", I18n.piece(g, g.piece(board.selected))) : I18n.t("ui.panel.caChosen", I18n.piece(g, g.piece(board.selected)), n));
            if (n > 0) button(I18n.t("ui.panel.cancel"), () -> { board.cacChosen.clear(); refresh(); board.repaint(); }, false);
          }
          if (!c.isCic()) button(I18n.t("ui.panel.seatReady"), () -> { board.selected = null; act(new Action(Action.Type.SETTING, d.side.name(), "READY", c.mySeatName())); }, true);
          else button(I18n.t("ui.panel.finishCombat"), () -> { board.selected = null; act(new Action(Action.Type.COMBAT_DONE)); }, true);
        }
        break;
      case RESPOND: {
        // a reinforcement timeline's roll (MD15's Prussians, GG02) is made by itself at the start of the turn (Mark, 1 Dec
        // 2026: "MD15 - roll the Prussian reinforcement dice automatically. keep the dice displayed - clear them if still
        // there when the British player plays their card"): the dice stay on the battlefield until the card is played
        if (d.options.size() == 1 && d.options.get(0).equals("TIMELINE_ROLL") && !c.replayingLog()) {
          int key = g.historySize();
          // ... but never over the last turn's dice: they stay until the player presses (Mark, MD15 v BernaBot, 3 Dec 2026:
          // "the module is still clearing the dice at end of turn before I can read them ... perhaps we have to have a
          // button to roll those dice")
          if (timelineRolledAt != key && board.lastTurnDiceShowing()) {
            promptText.setText(I18n.t("ui.panel.timelineAfterDice"));
            button(I18n.t("ui.panel.respond.TIMELINE_ROLL"), () -> { timelineRolledAt = key; Decision n = c.game().decision(); if (n == d) act(new Action(Action.Type.RESPOND, "TIMELINE_ROLL")); }, true);
            break;
          }
          // ... once the dice already on the board (the other side's last roll) have landed and been seen ([t1.1.18], [t2.1.38])
          if (timelineRolledAt != key && !board.diceSeen()) { if (!timelineWait.isRunning()) timelineWait.start(); }
          else if (timelineRolledAt != key) { timelineRolledAt = key; SwingUtilities.invokeLater(() -> { Decision n = c.game().decision(); if (n == d) act(new Action(Action.Type.RESPOND, "TIMELINE_ROLL")); }); }
          promptText.setText(I18n.t("ui.panel.respond.TIMELINE_ROLL") + "\u2026");
          break;
        }
        // card-driven solo: the side not on turn plays a First Strike it holds by chance (one roll per decision)
        boolean solo = c.canAct(Side.TOP) && c.canAct(Side.BOTTOM);
        boolean hideFs = false;
        if (solo && !Solo.cdg(g) && d.options.contains("FIRST_STRIKE") && d.side != g.active() && ViewOptions.on(ViewOptions.Opt.SOLO_RANDOM_FIRST_STRIKE)) {
          int key = g.historySize();
          if (fsRolledAt != key) { fsRolledAt = key; fsPlay = new java.util.Random().nextInt(2) == 0; }
          if (fsPlay) { flash(I18n.t("ui.panel.soloFirstStrike")); SwingUtilities.invokeLater(() -> act(new Action(Action.Type.RESPOND, "FIRST_STRIKE"))); return; }
          hideFs = true;
        }
        // the Tactician default action (Mark, 3 Nov 2026): no buttons. Click the card, then an eligible Leader: the card is
        // discarded and the Leader moves up to 3 hexes
        Map<String, List<Integer>> defaults = defaultActions(d);
        List<String> opts = myOpts(d);
        boolean privateWin = false; for (String o : d.options) if (o.contains("@")) privateWin = true;
        int tacOpts = 0; for (String o : opts) if (o.startsWith("TAC:") || o.startsWith("TAKE:")) tacOpts++;
        boolean viaCards = tacOpts > 0;   // Tactician choices: pick the card first (its face below, or in the hand), then its target
        if (highlightTac != null && !playableNow(d).contains(highlightTac.name())) highlightTac = null;
        List<String> skips = new ArrayList<>();
        // Reactions asked only when there is a real choice (core v0.202.2, Memoir '44's pattern): no skip menu; with
        // "Only ask when I hold a reaction card" on, a pause this player holds nothing for is answered at once
        boolean memoir = !ViewOptions.locked(ViewOptions.Opt.REACT_ONLY_HELD);
        boolean nothingHeld = plainPause(d) && opts.contains("NONE") && opts.stream().allMatch(x -> x.equals("NONE") || x.startsWith("NONE:"));
        // against the bot or in solo, a player holding nothing that can answer is never asked, whatever the setting says:
        // there is nobody to hide a held card from (core standards row "Reactions", point 4, v0.260.0)
        boolean noHumanOpponent = c.soloScreen() || BoardCanvas.computerSide(g, d.side.other());
        if (memoir && nothingHeld && (noHumanOpponent || ViewOptions.on(ViewOptions.Opt.REACT_ONLY_HELD)) && c.canAct(d.side) && !c.replayingLog()) {
          int key = g.historySize();
          if (heldAskedAt != key) { heldAskedAt = key; SwingUtilities.invokeLater(() -> { Decision n = c.game().decision(); if (n == d) act(new Action(Action.Type.RESPOND, "NONE")); }); }
          promptText.setText(I18n.t("ui.panel.respond.NONE") + "\u2026");
          break;
        }
        for (String o : opts) if (!(hideFs && o.equals("FIRST_STRIKE"))) {
          if (o.startsWith("DEFAULT:")) continue;   // shown as one button per card, below
          if (privateWin && o.equals("PASS") && !c.isCic()) continue;   // the Commander in Chief closes the window
          if (o.equals("PASS") && highlightTac != null) continue;   // a card chosen: Cancel is the way back (Mark, 5 Nov 2026)
          if (defaultInUse(d) != null && o.contains(":")) continue;   // a card in use for its Default Action: Cancel is the only button
          boolean skipChoice = o.startsWith("NONE:");   // "no", and skip these pauses: next combat too / this turn / until asked again
          boolean honor = o.startsWith("LOH:") || o.startsWith("RECOVER:");   // Inspired Tacticians: Leaders of Honor's actions are buttons of their own
          if (honor && highlightTac != null) continue;
          if (viaCards && highlightTac == null && o.contains(":") && !skipChoice && !honor) continue;
          if (highlightTac != null && o.contains(":") && !skipChoice && !honor && !bare(o).split(":")[1].equals(highlightTac.name())) continue;   // a card clicked: its targets only
          if (skipChoice) { if (!memoir) skips.add(o); continue; }   // the "skip pauses" choices: one small menu after the others
          if (tablePace() && rollAnswer(o)) { countButtons(); continue; }   // the board game's pace: the roll is its count
          // Continue is the step's way on (Go, green) when nothing else can be chosen (Mark, 22 Dec 2026: the eye needs
          // somewhere to land; it was a hollow Decline button, so a defender's pause had no green button at all)
          boolean onlyWay = o.equals("NONE") && plainPause(d) && opts.stream().allMatch(x -> x.equals("NONE") || x.startsWith("NONE:"));
          JButton rb = button(respondLabel(g, d, o), () -> { highlightTac = null; act(new Action(Action.Type.RESPOND, o)); }, onlyWay || !o.equals("NONE") && !o.equals("PASS") && !(o.equals("SEEN") && !"prompt.squareFirst".equals(d.msg == null ? null : d.msg.key)) && !o.equals("HTL_WAIT"));
          spend(rb, tacOf(o));
        }
        // Confirmed rolls: change of mind before Ready: the attack taken back (Undo to before it, its cards back in the hand)
        if (d.msg != null && "prompt.confirmAttack".equals(d.msg.key) && c.canUndo()) {
          JButton cb = button(I18n.t("ui.panel.cancelAttack"), this::cancelAttack, false);
          cb.setToolTipText(Tip.wrap(I18n.t("ui.panel.cancelAttackTip")));
        }
        if (memoir && plainPause(d) && c.canAct(d.side) && !noHumanOpponent) {   // the setting, where it is needed (core: "a tick on the reaction prompt"; human opponents only)
          JCheckBox oh = new JCheckBox(ViewOptions.Opt.REACT_ONLY_HELD.text(), ViewOptions.on(ViewOptions.Opt.REACT_ONLY_HELD)); oh.setName("ui.opt.REACT_ONLY_HELD"); oh.setOpaque(false);
          oh.setToolTipText(Tip.wrap(I18n.t("ui.panel.respond.onlyHeldTip"))); oh.addActionListener(e -> ViewOptions.set(ViewOptions.Opt.REACT_ONLY_HELD, oh.isSelected()));
          promptButtons.add(oh);
        }
        // Stand and fight with a skip (Mark, 0.1.75: Retire and Reform was pushed off the bar by three long buttons): a menu
        if (!skips.isEmpty()) {
          JButton sb = button(I18n.t("ui.panel.respond.skipMenu"), null, false);
          JPopupMenu sm = new JPopupMenu();
          for (String o : skips) { JMenuItem mi = new JMenuItem(respondLabel(g, d, o)); mi.addActionListener(e -> { highlightTac = null; act(new Action(Action.Type.RESPOND, o)); }); sm.add(mi); }
          sb.addActionListener(e -> sm.show(sb, 0, sb.getHeight()));
          sb.setToolTipText(Tip.wrap(I18n.t("ui.panel.respond.skipMenuTip")));
        }
        // the end-of-turn bar (Mark, EPIC15 Friedland, 30 Nov 2026 [t10.4.338]: "End of turn have buttons for simply 'Draw &
        // End Turn'; Individual Tac Card that play at end turn for their own action eg Capable Tactician, CFR etc. Then have
        // one button for 'Default Action' (tooltip, describe the action.) - when pressed, card options change to allow card to
        // be selected (for default action). then you click on the unit to be order or leader ... and the help text directs
        // you to do that"): one button per card playable now for its own action, one Default Action… button
        boolean endWin = d.msg != null && "prompt.tactician.END_TURN".equals(d.msg.key) && c.canAct(d.side);
        if (!endWin) defaultMode = false;
        if (highlightTac == null) ownChosen = false;
        if (endWin && highlightTac == null) {
          if (defaultMode) promptText.setText(I18n.t("ui.panel.defaultPickCard"));
          else {
            Set<Tactician> own = new LinkedHashSet<>();
            for (String o : opts) { String[] q = bare(o).split(":"); if (q.length >= 2 && (q[0].equals("TAC") || q[0].equals("TAKE"))) try { own.add(Tactician.valueOf(q[1])); } catch (IllegalArgumentException ignored) { } }
            for (Tactician t : own) {
              JButton pb = spend(button(I18n.t("ui.panel.endTurnPlay", I18n.text().tactician(t)), () -> { ownChosen = true; playTactician(d, t); }, false), t);
              pb.setToolTipText(Tip.wrap(I18n.t("ui.panel.endTurnPlayTip", I18n.text().tactician(t))));
            }
            if (!defaults.isEmpty()) {
              JButton db = button(I18n.t("ui.panel.defaultActionBtn"), () -> { defaultMode = true; refresh(); board.repaint(); }, false);
              db.setToolTipText(Tip.wrap(I18n.t("ui.panel.defaultActionTip")));
            }
          }
        }
        if (endWin && defaultMode) button(I18n.t("ui.panel.cancel"), () -> { defaultMode = false; refresh(); board.repaint(); }, false);
        // a card chosen that has a Default Action (Mark, 5 Nov 2026): play it for its own action or for the Default Action,
        // then do it; the game's own words, both choices side by side in the prompt
        if (highlightTac != null && ownChosen && !defaultChosen) promptText.setText(I18n.t("ui.panel.tacPickUnit", I18n.text().tactician(highlightTac)));
        else if (highlightTac != null && defaults.containsKey(highlightTac.name())) {
          String name = I18n.text().tactician(highlightTac);
          if (defaultChosen || !ownPlay(d, highlightTac)) { promptText.setText(I18n.t("ui.panel.tacDefaultLeader", name)); cardAhead(highlightTac); }
          else {
            promptText.setText(I18n.t("ui.panel.tacChoose", name));
            { Tactician ht = highlightTac; button(I18n.t("ui.panel.tacDefaultBtn"), () -> chooseDefault(d, ht), false); }
          }
        }
        if (highlightTac != null) {   // a card activated (Mark, 1 Dec 2026, core standard): raised, its face ahead of the guidance, Cancel
          if (promptText.getIcon() == null) cardAhead(highlightTac);
          if (!defaultChosen && !ownChosen && !defaults.containsKey(highlightTac.name()) && tacOnPieces(d, highlightTac)) promptText.setText(I18n.t("ui.panel.tacPickUnit", I18n.text().tactician(highlightTac)));
          button(I18n.t("ui.panel.cancel"), () -> { highlightTac = null; defaultChosen = false; ownChosen = false; refresh(); board.repaint(); }, false);
        }
        if (privateWin && !c.isCic() && d.options.contains("PASS")) button(I18n.t("ui.panel.seatReady"), () -> { highlightTac = null; act(new Action(Action.Type.SETTING, d.side.name(), "READY", c.mySeatName())); }, false);
        // a Garrison waiting (Mark, 11 Nov 2026): finishing movement is "no Garrison", and movement ends
        if (d.msg != null && "prompt.garrison".equals(d.msg.key) && d.options.contains("NONE"))
          button(I18n.t("ui.panel.finishMovement"), () -> { act(new Action(Action.Type.RESPOND, "NONE")); Decision n = c.game().decision(); board.selected = null; if (n != null && n.kind == Kind.MOVE) act(new Action(Action.Type.MOVES_DONE)); }, false);
        showTacticianCards(g, d);
        break;
      }
      case IGNORE_FLAGS:
        if (d.options.contains("SQUARE")) {   // a square: no retreat; ignore what it may and lose a block a flag, or Hold the Line Leader
          int free = 0; for (String o : d.options) if (o.startsWith("NORMAL:")) free = Integer.parseInt(o.substring(7));
          final int fr = free;
          button(I18n.t("ui.panel.squareTakeLoss", fr, d.max - fr), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(fr))), false);
          for (int k = 1; k <= squareIronWill(d); k++) { final int n = fr + k; spendIW(button(squareIronWillLabel(d, fr, k), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n))), false)); }   // IW_SQUARE
          if (d.options.contains("HOLD_THE_LINE_LEADER")) spend(button(I18n.t("ui.panel.tacHoldTheLine", I18n.text().tactician(Tactician.HOLD_THE_LINE_LEADER)), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "HTL")), true), Tactician.HOLD_THE_LINE_LEADER);
          for (String o : d.options) if (o.startsWith("HOLD_THE_LINE_COUP:"))
            { JButton cb2 = button(I18n.t("ui.panel.it.htlCoup", I18n.piece(g, g.piece(Integer.parseInt(o.substring(19))))), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "COUP")), true); if (!classicLook) ccue.ui.PromptKit.setRole(cb2, ccue.ui.PromptKit.Role.OPTIONAL, false); }
          break;
        }
        if (d.options.stream().anyMatch(o -> o.startsWith("NORMAL:"))) {   // the usual choices, and the Tactician card (or a Leader of Honor's Coup de Main) to ignore every flag
          int normal = 0; for (String o : d.options) if (o.startsWith("NORMAL:")) normal = Integer.parseInt(o.substring(7));
          // nothing to choose (no flag it may ignore, no room to retreat, no card): the game still stops here, as it does
          // whenever Hold the Line Leader could be played, so the pause tells the other side nothing; said plainly
          // (Corunna, Mark, 16 Nov 2026 [t10.4.341]: "ignore up to zero")
          if (normal == 0 && d.options.size() == 1 && d.hexes.isEmpty() && g.option("RETREAT_ROUTES") && !d.pieces.isEmpty()) {
            promptText.setText(I18n.t("ui.panel.noRoomNoIgnore", I18n.piece(g, g.piece(d.pieces.get(0)))));
            button(I18n.t("ui.panel.continue"), () -> act(new Action(Action.Type.IGNORE_FLAGS, "0")), true);
            break;
          }
          int lo = 0; for (String o : d.options) if (o.startsWith("MIN:")) lo = Integer.parseInt(o.substring(4));   // SHORT_IGNORE: not fewer
          for (int i = lo; i <= normal; i++) { final int n = i; JButton ib = button(ignoreLabel(d, i), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n))), false); if (ironWillAt(d, n)) spendIW(ib); }
          if (d.options.contains("HOLD_THE_LINE_LEADER")) spend(button(I18n.t("ui.panel.tacHoldTheLine", I18n.text().tactician(Tactician.HOLD_THE_LINE_LEADER)), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "HTL")), true), Tactician.HOLD_THE_LINE_LEADER);
          for (String o : d.options) if (o.startsWith("HOLD_THE_LINE_COUP:"))
            { JButton cb2 = button(I18n.t("ui.panel.it.htlCoup", I18n.piece(g, g.piece(Integer.parseInt(o.substring(19))))), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "COUP")), true); if (!classicLook) ccue.ui.PromptKit.setRole(cb2, ccue.ui.PromptKit.Role.OPTIONAL, false); }
          break;
        }
        { int lo = 0; for (String o : d.options) if (o.startsWith("MIN:")) lo = Integer.parseInt(o.substring(4));
          for (int i = lo; i <= d.max; i++) { final int n = i; JButton ib = button(ignoreLabel(d, i), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n))), i == d.max); if (ironWillAt(d, n)) spendIW(ib); } }
        break;
      case BATTLE_BACK: {   // the defender's choice (Mark, 3 Nov 2026)
        // Battle Back Bonus is played as any combat card (Mark, 15 Nov 2026: "just offer BBB as you would offer any other
        // combat card, so it does add to the dice when played and before the die roll itself"): a click plays it on this
        // battle back (again: takes it back), its die is added to the count, then Battle back rolls
        String armedBb = bbChoice(g);
        button(I18n.t("ui.panel.respond.BB_YES"), this::battleBack, true);
        for (String o : myOpts(d)) if (o.startsWith("BB:TAC:") || o.startsWith("BB:LOH:")) {
          String name = o.startsWith("BB:TAC:") ? I18n.text().tactician(Tactician.valueOf(bare(o).substring(7).split(":")[0])) : respondLabel(g, d, o.substring(3));
          boolean on = o.equals(armedBb);
          Runnable arm = () -> { bbArmed = on ? null : o; bbArmedAt = c.game().historySize(); refresh(); board.repaint(); };
          JButton bb = g.option(Game.BB_ASK) ? button((on ? "\u2713 " : "") + name, arm, ccue.ui.PromptKit.Role.OPTIONAL) : button((on ? "\u2713 " : "") + name, arm, false);
          bb.setIcon(labelDieIcon(22, "+1")); bb.setIconTextGap(6); bb.setToolTipText(Tip.wrap(I18n.t(on ? "ui.panel.respond.BB_cardOnTip" : "ui.panel.respond.BB_cardTip")));
        }
        if (d.options.contains("BB:TURN")) button(I18n.t("ui.panel.respond.BB_TURN"), () -> act(new Action(Action.Type.RESPOND, "BB:TURN")), false);
        if (g.option(Game.BB_ASK)) button(I18n.t("ui.panel.respond.BB_DECLINE"), () -> act(new Action(Action.Type.RESPOND, "BB:NO")), ccue.ui.PromptKit.Role.COSTLY);   // core "Battle back or decline": red Decline
        else button(I18n.t("ui.panel.respond.BB_NO"), () -> act(new Action(Action.Type.RESPOND, "BB:NO")), false);
        break;
      }
      case LEADER_CHECK:   // a pause so both players see it: the rolling side clicks the Leader or this button
        if (tablePace() && rollAnswer("LEADER_CHECK")) { countButtons(); break; }   // the board game's pace: 1 or 2 dice, by its count
        { JButton lc = button(I18n.t("ui.panel.rollLeaderCheck"), () -> act(new Action(Action.Type.RESPOND, "LEADER_CHECK")), true); lc.setIcon(dieIcon(22)); lc.setIconTextGap(8); }
        break;
      case LEADER_RETREAT:
        if (d.options.contains("OFF")) button(I18n.t("ui.panel.retreatOff"), () -> act(new Action(Action.Type.LEADER_RETREAT, "OFF")), false);
        break;
      case BONUS_ATTACK:
        if (board.pendingTarget != null) {
          Piece a = g.piece(d.pieces.get(0));
          promptText.setText(I18n.t("ui.panel.bonusCombinedArms"));
          for (Integer id : Combat.combinedArmsCandidates(g, a, board.pendingTarget)) {
            JCheckBox cb = new JCheckBox(I18n.piece(g, g.piece(id)), board.cacChosen.contains(id)); cb.setOpaque(false);
            cb.addActionListener(e -> { if (cb.isSelected()) board.cacChosen.add(id); else board.cacChosen.remove(id); });
            promptButtons.add(cb);
          }
          button(I18n.t("ui.panel.bonusAttack"), () -> board.bonusAttack(board.pendingTarget), true);
          button(I18n.t("ui.panel.cancel"), () -> { board.pendingTarget = null; board.cacChosen.clear(); refresh(); }, false);
        } else button(I18n.t("ui.panel.noBonusAttack"), () -> act(new Action(Action.Type.DECLINE)), false);
        break;
      case ADVANCE:
        if (d.canDecline) button(I18n.t("ui.panel.stay"), () -> act(new Action(Action.Type.DECLINE)), false);   // (impetuous cavalry must go)
        break;
      case SELECT_HEX: {   // the Default Action's Leader, waiting for its hex: the card ahead, Cancel takes it back (Mark, 1 Dec 2026)
        // an arrival (MD15's Prussians): a button for each kind of unit (and the Leader) still to set up; the one picked is
        // set up on the next marked hex clicked (Mark, MD15 vs Richard, 1 Dec 2026, [t10.1.283]: "so that player can choose
        // which units go where")
        List<Object[]> arrive = c.canAct(d.side) ? g.arrivalChoices() : java.util.Collections.emptyList();
        if (arrive.size() > 1) {
          Object[] cur = board.arrivalPicked(g);
          for (Object[] ch : arrive) {
            int n = (Integer) ch[1]; String lb = (String) ch[2];
            String name = lb.startsWith("unit.") ? I18n.t(lb) : lb;
            JButton b = button(n > 1 ? I18n.t("ui.arrival.pickMany", name, n) : name, () -> { board.arrivalKind = lb; refresh(); board.repaint(); }, cur != null && cur[2].equals(lb));
            b.setToolTipText(Tip.wrap(I18n.t("ui.arrival.pickTip", name)));
          }
        }
        Tactician mv = defaultMoving(g, d);
        if (mv != null) { cardAhead(mv); if (c.canUndo()) { JButton cb = button(I18n.t("ui.panel.cancel"), this::cancelDefault, false); cb.setToolTipText(Tip.wrap(I18n.t(g.encodedHistory().get(g.historySize() - 1).startsWith("RESPOND|DEFAULT:") ? "ui.panel.defaultCancelTip" : "ui.panel.cardCancelTip", I18n.text().tactician(mv)))); } }
        break;
      }
      case SELECT_PIECE: {   // the step right after a card's play: the card ahead, Cancel takes it back (core standard, Mark 1 Dec 2026)
        Tactician mv = defaultMoving(g, d);
        if (mv != null) { cardAhead(mv); if (c.canUndo()) { JButton cb = button(I18n.t("ui.panel.cancel"), this::cancelDefault, false); cb.setToolTipText(Tip.wrap(I18n.t("ui.panel.cardCancelTip", I18n.text().tactician(mv)))); } }
      }
        if (d.canDecline) button(I18n.t("ui.panel.done"), () -> act(new Action(Action.Type.DECLINE)), false);
        break;
      case CHOOSE_CARD:
        // Scout and the like: just the cards, as large as the frame and caption used to allow, with the zoom on hover
        for (Card cd : d.cards) {
          BufferedImage im = CardFaces.image(cd);
          JButton b;
          if (fixedSpot) b = ccue.ui.PromptKit.button(I18n.card(cd), ccue.ui.PromptKit.Role.GO, im != null ? icon(im, 26) : null, null);   // the strip keeps its height: the card's name with a small face, the whole card on hover
          else {
            b = im != null ? new ccue.ui.ReadableButton(icon(im, 96)) : new ccue.ui.ReadableButton(I18n.card(cd));
            b.setBorderPainted(false); b.setContentAreaFilled(false); b.setFocusPainted(false); b.setMargin(new Insets(0, 2, 0, 2));
          }
          b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
          b.getAccessibleContext().setAccessibleName(I18n.card(cd));
          b.addActionListener(e -> { Magnifier.hide(); act(new Action(Action.Type.CHOOSE_CARD, cd.name())); });
          if (im != null) b.addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent e) {
              if (!ccue.ui.CardZoom.enlarge(b.getIcon() != null ? b.getIcon().getIconWidth() : 0)) return;   // Enlarge cards on hover: the face as drawn here
              Point p = new Point(0, b.getHeight() + 4); SwingUtilities.convertPointToScreen(p, b);
              Magnifier.show(b, "choose" + cd, Magnifier.card(im, 300), p);
            }
            @Override public void mouseExited(MouseEvent e) { Magnifier.hide(); }
          });
          promptButtons.add(b);
        }
        if (d.canDecline) button(I18n.t(d.msg != null && "prompt.slowStart".equals(d.msg.key) ? "ui.panel.done" : d.msg != null && "prompt.firstCardRedraw".equals(d.msg.key) ? "ui.panel.firstRedraw" : "ui.panel.gbNoOwn"), () -> act(new Action(Action.Type.DECLINE)), false);   // Grand Battles: no card of his own; BH04 slow start: Done
        break;
      default:
    }
    // a Tactician card picked in the hand while ordering, moving or in combat (core standard, Mark 1 Dec 2026): raised, its
    // face ahead of the guidance (its units glow gold), Cancel puts it back
    if (mine && pickTac != null && (d.kind == Kind.ORDER || d.kind == Kind.MOVE || d.kind == Kind.COMBAT)) {
      promptText.setText(I18n.t("ui.panel.tacPickUnit", I18n.text().tactician(pickTac))); cardAhead(pickTac);
      button(I18n.t("ui.panel.cancel"), () -> { pickTac = null; refresh(); board.repaint(); }, false);
    }
    if (mine) backAndReset(g, d);
    // catch-up: Resume ends it at any time (the start-of-turn banners are checked again)
    if (g.catchingUp() && mine && (d.kind == Kind.ORDER || d.kind == Kind.MOVE || d.kind == Kind.COMBAT)) {
      button(I18n.t("ui.panel.resume"), () -> act(new Action(Action.Type.OVERRIDE, d.side.name(), "RESUME", "resume")), false).setToolTipText(Tip.wrap(I18n.t("ui.panel.resumeTip")));
    }
    wrapPrompt(); prompt.revalidate(); prompt.repaint();
  }
  static String capital(String t) { return t.isEmpty() ? t : t.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + t.substring(1); }
  static String respondLabel(String o) {
    String k = "ui.panel.respond." + o.replace(':', '_');
    return I18n.text().has(k) ? I18n.t(k) : o;
  }
  /** A RESPOND option as a button: Tactician plays name the card and its unit or Leader; the Tactician window's pass and
   *  the Garrison choice have labels of their own. */
  public static String respondLabel(Game g, Decision d, String o) {
    String[] p = bare(o).split(":");
    if ("SEEN".equals(o) && d != null && d.msg != null && "prompt.squareFirst".equals(d.msg.key)) return I18n.t("ui.panel.continue");   // a square's first strike: confirmed as any roll (Rolica, 22 Nov 2026)
    try {
      if (p[0].equals("TAC") && p.length == 2) return I18n.t("ui.panel.tacPlay", I18n.text().tactician(Tactician.valueOf(p[1])));
      if (p[0].equals("TAC") && p.length == 3 && p[1].equals("LEADER_UNIT_REFORM") && g.option(Game.LATE_ORDERS)) {   // the Leader who passes the card's test (Mark, 18 Nov 2026)
        Piece u = g.piece(Integer.parseInt(p[2])), ldr = g.reformLeaderFor(u);
        String base = I18n.t("ui.panel.tacPlayOn", I18n.text().tactician(Tactician.LEADER_UNIT_REFORM), I18n.piece(g, u));
        if (ldr != null) return base + " — " + I18n.t(g.startHex(ldr).equals(u.hex) ? "ui.panel.lurWith" : "ui.panel.lurNext", I18n.piece(g, ldr));
        return base;
      }
      if (p[0].equals("TAC") && p.length == 3) return I18n.t("ui.panel.tacPlayOn", I18n.text().tactician(Tactician.valueOf(p[1])), I18n.piece(g, g.piece(Integer.parseInt(p[2]))));
      if (p[0].equals("DEFAULT") && p.length == 3) return I18n.t("ui.panel.tacDefaultSelected", I18n.text().tactician(Tactician.valueOf(p[1]))) + " — " + I18n.t("ui.panel.tacDefaultFor", I18n.piece(g, g.piece(Integer.parseInt(p[2]))));
      if (p[0].equals("ENTER") && p.length == 2) return I18n.t("ui.panel.entryPiece", I18n.piece(g, g.piece(Integer.parseInt(p[1]))));   // TC01, MB04: a reinforcement to bring on (SCEN_1118)
      if (p[0].equals("LCA") && p.length == 2) return I18n.t("ui.panel.lineCounterWith", I18n.piece(g, g.piece(Integer.parseInt(p[1]))));   // PF08 Line Counterattack (SCEN_1123B)
      if (p[0].equals("SEC") && p.length == 2) return I18n.t("ui.panel.guSection", I18n.t("flank." + p[1]));
      if (p[0].equals("SEAT") && p.length == 2) return I18n.t("ui.panel.tacExtraTo", I18n.t("seat." + p[1]));
      if (p[0].equals("TAKE") && p.length == 2) return I18n.t("ui.panel.tacTake", I18n.text().tactician(Tactician.valueOf(p[1])));
      // Confirmed rolls: Hold the Line Leader before the Leader check (docs/confirmed-rolls.md)
      if (p[0].equals("HOLD_THE_LINE_LEADER") && p.length == 1) return I18n.t("ui.panel.tacHoldTheLine", I18n.text().tactician(Tactician.HOLD_THE_LINE_LEADER));
      if (p[0].equals("HOLD_THE_LINE_COUP") && p.length == 2) return I18n.t("ui.panel.it.htlCoup", I18n.piece(g, g.piece(Integer.parseInt(p[1]))));
      // Inspired Tacticians: paying, Recover, and the Leaders of Honor's actions
      if (p[0].equals("PAY") && p.length == 2) return p[1].equals("TUCKED") ? I18n.t("ui.panel.it.payTucked") : I18n.t("ui.panel.it.pay", I18n.text().tactician(Tactician.valueOf(p[1])));
      if (p[0].equals("RECOVER") && p.length == 2) return I18n.t("ui.panel.it.recover", I18n.piece(g, g.piece(Integer.parseInt(p[1]))));
      if (p[0].equals("LOH") && p.length == 3) return I18n.t("ui.panel.it.dog", I18n.piece(g, g.piece(Integer.parseInt(p[2]))));
      if (p[0].equals("LOH") && p.length == 5) {
        String what = I18n.t("ui.panel.it.kind." + p[1]) + (p[3].equals("-") ? "" : " — " + I18n.text().tactician(Tactician.valueOf(p[3])));
        return I18n.t("ui.panel.it.action", I18n.piece(g, g.piece(Integer.parseInt(p[2]))), what, I18n.piece(g, g.piece(Integer.parseInt(p[4]))));
      }
    } catch (RuntimeException ex) { return o; }
    boolean tacWindow = false; for (String x : d.options) if (x.startsWith("TAC:") || x.startsWith("DEFAULT:") || x.startsWith("TAKE:") || x.startsWith("LOH:")) tacWindow = true;
    if (o.equals("PASS") && tacWindow) return I18n.t(d.msg != null && d.msg.key.equals("prompt.tactician.END_TURN") ? "ui.panel.respond.TAC_END_TURN" : "ui.panel.respond.TAC_PASS");
    if (o.equals("NONE") && d.options.contains("GARRISON")) return I18n.t("ui.panel.respond.NO_GARRISON");
    // "Stand and fight" only where there is something else to do: Retire and Reform or a square (Mark, 11 Nov 2026:
    // "S&F prompt is not appropriate for Ranged ... use Continue when there's no TC, no Square")
    if ((o.equals("NONE") || o.startsWith("NONE:")) && plainPause(d)) return respondLabel(o.replace("NONE", "CONTINUE"));
    return respondLabel(o);
  }
  /** A defender's pause with no choice but to let the attack go on (no Retire and Reform, no square). */
  static boolean plainPause(Decision d) {
    return d != null && d.kind == Kind.RESPOND && d.msg != null && (d.msg.key.equals("prompt.respondAttack") || d.msg.key.equals("prompt.smokeBattleBack") || d.msg.key.equals("prompt.smokeFirstStrike"))
        && !d.options.contains("RETIRE") && !d.options.contains("SQUARE");
  }
  /** The Tactician cards a window offers, as small faces beside the prompt (click one: its targets only). */
  void showTacticianCards(Game g, Decision d) {
    if (highlightTac != null && live(d, highlightTac)) return;   // the card in use is shown ahead of the text instead
    Set<String> live = offeredNow(d);
    for (String name : live) {
      Tactician t; try { t = Tactician.valueOf(name); } catch (IllegalArgumentException ex) { continue; }
      BufferedImage im = CardFaces.tactician(t); if (im == null) continue;
      JButton b = new ccue.ui.ReadableButton(icon(im, 54));
      int over = b.getPreferredSize().height + 4 - aheadH();   // fitted to the bar's two lines with the row's gaps: the battlefield never moves for it (Mark, 11 Dec 2026)
      if (over > 0) b.setIcon(icon(im, Math.max(20, 54 - over)));
      // hover: the card itself, zoomed to a readable size (not a long tooltip line)
      b.getAccessibleContext().setAccessibleName(I18n.text().tactician(t));
      b.addMouseListener(new MouseAdapter() {
        @Override public void mouseEntered(MouseEvent e) {
          Point p = new Point(0, b.getHeight()); SwingUtilities.convertPointToScreen(p, b);
          Magnifier.show(b, "prompttac" + t, Magnifier.card(im, 300), new Point(Math.max(0, p.x - 120), p.y + 4));
        }
        @Override public void mouseExited(MouseEvent e) { Magnifier.hide(); }
        @Override public void mousePressed(MouseEvent e) { Magnifier.hide(); }
      });
      b.setMargin(new Insets(0, 0, 0, 0)); b.setBorderPainted(highlightTac == t); b.setContentAreaFilled(false);
      b.setToolTipText(I18n.t("ui.panel.tacCardTip"));
      b.addActionListener(e -> playTactician(d, t));
      promptButtons.add(b);
    }
  }
  static Set<String> takeable(Decision d) { Set<String> r = new LinkedHashSet<>(); for (String o : d.options) if (o.startsWith("TAKE:")) r.add(o.substring(5)); return r; }
  /** GMT's die, for buttons that roll (Leader casualty check). */
  static Icon dieIcon(int size) {
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(size + 4, size + 4, java.awt.image.BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = im.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    AidIcons.paintBattleDie(g, size / 2.0 + 2, size / 2.0 + 2, size); g.dispose();
    return new ImageIcon(im);
  }
  /** A Battle Back Bonus played on this battle back, not yet rolled (the option to send), and when (the history size). */
  String bbArmed; int bbArmedAt = -1;
  String bbChoice(Game g) { return g != null && bbArmedAt == g.historySize() && bbArmed != null && g.decision() != null && g.decision().options.contains(bbArmed) ? bbArmed : null; }
  /** Battle back, with the Battle Back Bonus if it was played (the strip's button, or a click on the die). */
  void battleBack() { Game g = c.game(); String o = bbChoice(g); bbArmed = null; act(new Action(Action.Type.RESPOND, o != null ? o : "BB:YES")); }
  /** The target's die with a label (as on the battlefield: BoardCanvas.paintDie), for a button: "+1" on Battle Back Bonus
   *  (Mark, 15 Nov 2026: "include the die +1 icon in the BBB button"). */
  static Icon labelDieIcon(int size, String label) {
    Graphics2D m = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB).createGraphics();
    m.setFont(new Font("SansSerif", Font.BOLD, (int) Math.round(size * 0.62))); int tw = m.getFontMetrics().stringWidth(label); m.dispose();
    int w = (int) Math.ceil(size * 0.95 + tw + 10) + 4, h = size + 4;
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = im.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    BoardCanvas.paintDie(g, w / 2.0, h / 2.0, size, label); g.dispose();
    return new ImageIcon(im);
  }
  JButton button(String s, Runnable r, boolean primary) { return button(s, r, primary ? ccue.ui.PromptKit.Role.GO : ccue.ui.PromptKit.Role.DECLINE); }
  /**
   * A prompt button in its role (core standard "Prompt buttons", Mark 1 Dec 2026: "Bigger buttons in the prompt area and
   * colour coding"): Go green, Optional blue (spends a card or counter), Decline hollow, Costly red (gives something up).
   * The Classic look keeps Vassal's own buttons, the Go one in bold.
   */
  JButton button(String s, Runnable r, ccue.ui.PromptKit.Role role) {
    JButton b;
    if (classicLook) { b = new ccue.ui.ReadableButton(s); if (role == ccue.ui.PromptKit.Role.GO) b.setFont(b.getFont().deriveFont(Font.BOLD)); b.putClientProperty("ccue.prompt.role", role); if (r != null) b.addActionListener(e -> r.run()); }
    else b = ccue.ui.PromptKit.button(s, role, null, r);
    promptButtons.add(b);
    return b;
  }
  static ccue.ui.PromptKit.Role roleOf(JButton b) {
    ccue.ui.PromptKit.Role r = ccue.ui.PromptKit.role(b);
    if (r == null && b.getClientProperty("ccue.prompt.role") instanceof ccue.ui.PromptKit.Role) r = (ccue.ui.PromptKit.Role) b.getClientProperty("ccue.prompt.role");
    return r;
  }
  /** A button's words (a long label wraps inside its button). */
  static String label(JButton b) { return ccue.ui.PromptKit.text(b); }
  void act(Action a) {
    if (a.type != Action.Type.SETTING && c.stepWaiting() != null) return;   // the last step is still being answered
    try { c.act(a); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
    refresh();
  }
  static ImageIcon icon(String name, int h) {
    return icon(Art.get(name), h);
  }
  static ImageIcon icon(BufferedImage im, int h) {
    if (im == null) return null;
    int w = im.getWidth() * h / im.getHeight();
    return ccue.ui.SharpIcon.of(im, w, h);   // sharp on a scaled screen (Mark, 23 Dec 2026)
  }
  /**
   * An icon of h pixels that stays sharp on a scaled screen (Allan, 22 Dec 2026: the card ahead of the prompt looked
   * pixelated at 200%): the same size on the page, with copies at 1.5, 2 and 3 times for Java to draw from on such screens.
   */
  static ImageIcon sharpIcon(BufferedImage im, int h) {
    if (im == null) return null;
    int w = im.getWidth() * h / im.getHeight();
    List<Image> v = new ArrayList<>();
    for (double f : new double[] { 1, 1.5, 2, 3 }) {
      int vw = (int) Math.round(w * f), vh = (int) Math.round(h * f);
      if (f > 1 && vh > im.getHeight()) break;   // never larger than the art itself
      BufferedImage b = new BufferedImage(vw, vh, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = b.createGraphics(); g.drawImage(im.getScaledInstance(vw, vh, Image.SCALE_SMOOTH), 0, 0, null); g.dispose();
      v.add(b);
    }
    return new ImageIcon(new java.awt.image.BaseMultiResolutionImage(v.toArray(new Image[0])));
  }

  // ------------------------------------------------------------------ overrides

  // ------------------------------------------------------------------ CCN 5.2's v5 toolbar (ccnue.vassal.V5Toolbar)
  JButton displayBtn, moreBtn;
  /** Where the Display and More menus open when asked for from elsewhere (the v5 toolbar): under this component. */
  static Component menuAnchor;
  void popAbove(JPopupMenu m, Component own) {
    if (menuAnchor != null && menuAnchor.isShowing()) m.show(menuAnchor, 0, menuAnchor.getHeight()); else m.show(own, 0, -m.getPreferredSize().height);
  }
  /** The Display menu (this game's display choices), opened under at. */
  public void openDisplayMenu(Component at) { if (displayBtn == null) return; menuAnchor = at; try { displayBtn.doClick(); } finally { menuAnchor = null; } }
  /** The More menu (game options, optional rules, Manual, reporting), opened under at. */
  public void openMoreMenu(Component at) { if (moreBtn == null) return; menuAnchor = at; try { moreBtn.doClick(); } finally { menuAnchor = null; } }
  /** v5's Scenario Notes window (⇧F1): this battle's notes, on their own; again, closed. */
  static JFrame notesWin; static Object notesFor;
  public void toggleNotes() {
    Game g = c.game();
    if (notesWin != null && notesWin.isVisible() && notesFor == (g == null ? null : g.scenario)) { notesWin.dispose(); notesWin = null; return; }
    if (notesWin != null) notesWin.dispose();
    if (g == null) return;
    notesFor = g.scenario;
    notesWin = new JFrame(I18n.t("ui.v5tb.notes"));
    JScrollPane sp = new JScrollPane(BattleNotes.pane(g)); sp.getVerticalScrollBar().setUnitIncrement(20);
    notesWin.add(sp); notesWin.setSize(560, 640); notesWin.setLocationRelativeTo(this);
    notesWin.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE); notesWin.setVisible(true);
  }
  /** The hand in its own window, or back (v5's hand buttons and Esc). */
  public void toggleHandWindow() { handWindowKey(); }
  /** The French or the Allied hand button (CCN 5.2, Rolica playtest, 22 Nov 2026, [t4.1.154]: "The french leader button
   *  is behaving differently from the allies leader button"): each opens its own side's hand, wherever the hand window is;
   *  pressed again for the hand already shown, the window closes. Before, both buttons toggled the one window, which shows
   *  the hand of whoever is to act, so the two buttons did different things depending on whose step it was. */
  public void toggleHandWindow(Side s) {
    Game g = c.game(); if (g == null) return;
    if (v4HandsOn()) {   // v4: each side's button opens and shuts its own window
      CardWindow w = handWinFor(s);
      if (w.isOpen()) { w.prefs().putBoolean(w.key + ".detached", false); w.close(); } else w.open();
      placeHands(); band.revalidate(); band.repaint(); return;
    }
    Side shown = handWin.bar != null ? handWin.bar.handSide() : null;
    if (handWin.isOpen() && shown == s) { pinnedHand = null; handWindowKey(); return; }
    pinnedHand = s; pinnedTurn = g.turnNumber();
    if (!handWin.isOpen()) handWindowKey(); else { handWin.front(); handWin.repaint(); }
    band.repaint(); repaint();
  }
  /** Whether this player may see that side's hand (v5: "When access is disallowed the button will not do anything"). */
  public boolean mayShowHand(Side s) { Game g = c.game(); return g != null && mySides(g).contains(s) && passPlayShows(s); }
  /**
   * The Classic Vassal commander column's clicks (Mark, 6 Dec 2026: "click on leader's tac cards icon shows just those cards
   * in hand, click on command show those, or leader, show all"): the side's hand window showing only its Command cards
   * ("CMD"), only its Tactician cards ("TAC") or all of it (null); the same click again shuts it.
   */
  void showHandOnly(Side s, String only) {
    Game g = c.game(); if (g == null || !mayShowHand(s)) return;
    CardWindow w = v4HandsOn() ? handWinFor(s) : handWin;
    boolean shown = w.isOpen() && w.bar != null && (v4HandsOn() || w.bar.handSide() == s);
    if (shown && Objects.equals(w.bar.only, only)) { w.prefs().putBoolean(w.key + ".detached", false); w.close(); if (!v4HandsOn()) pinnedHand = null; }
    else {
      if (!v4HandsOn()) { pinnedHand = s; pinnedTurn = g.turnNumber(); }
      if (!w.isOpen()) w.open(); else w.front();
      if (w.bar != null) { w.bar.only = only; w.repaint(); }
    }
    placeHands(); band.revalidate(); band.repaint(); repaint();
  }
  /** Whether this player may look at the Command card under square slot i: only whoever's hand it came from (Mark, 6 Dec
   *  2026: "Mouseover will show a player their own card ... From their hand. In gb 1st ed that could be up to 2 players due
   *  to border slots": the engine records which seat gave it); with one hand to a side, its holder (in team play the
   *  Commander in Chief). */
  boolean maySeeSquareCard(Game g, Side s, int i) {
    if (!c.canAct(s)) return false;
    String from = g.squareOwner(s, i);
    if (from != null) return c.holdsSeat(s, from);
    if (g.players() >= 4 && !g.grandBattle() && !g.twoBoardsFour()) return c.holdsSeat(s, "CIC");
    return true;
  }
  /** The side's hand is on screen: its window open, or the hand in the game's window (not the v4 hand windows). */
  boolean handInView(Side s) {
    if (v4HandsOn()) { CardWindow w = handWinFor(s); return w.isOpen() && w.bar != null && w.bar.only == null; }
    if (handWin.isOpen()) return handWin.bar != null && handWin.bar.handSide() == s && handWin.bar.only == null;
    return !classicLook;
  }
  /** The choices the prompt offers now (its buttons, wherever they are shown): v5's Combat menu. */
  public List<JButton> promptChoices() {
    List<JButton> out = new ArrayList<>();
    for (Container box : new Container[] { promptButtons, bubble }) for (Component x : box.getComponents()) if (x instanceof JButton && x.isEnabled()) out.add((JButton) x);
    return out;
  }
  /** v5's dice ribbon: n dice rolled through the module's dice (secured online), shown in the dice tray and logged, as a
   *  roll outside the rules (no reason asked: the ribbon is for special rules and corrections, as in v5). */
  /**
   * CCN 5.2, the dice ribbon in play (Mark, 20 Nov 2026: "only the valid dice is lit up unless the override modifier key
   * is pressed (Cmd on Mac, otherwise Ctrl)"): the count of the roll the player is to make now (the attacker's Ready, the
   * defender's confirmation that rolls), or 0 when there is none.
   */
  public int ribbonLit() { int[] st = ribbonStep(); return st == null ? 0 : st[1]; }
  /** The roll the player at this computer is to make now: {piece that rolls, the rules' dice, answer}, or null. */
  public int[] ribbonStep() {
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (d == null || !c.canAct(d.side)) return null;
    return ccnue.engine.Combat.ribbonStep(g);
  }
  /** Is the roll due a Leader casualty check (the ribbon offers 1 and 2 only)? */
  public boolean ribbonLeaderCheck() { int[] st = ribbonStep(); return st != null && st[2] == 3; }
  /** CCN 5.2 dice, this player's choice (Mark, 22 Nov 2026): the Legacy ribbon (false) or the Moderated Roll button. */
  public static volatile boolean moderated;
  /** v4 dice (Mark, 22 Nov 2026): the ribbon chosen in 5.2, so no dice count is shown before the dice are thrown. */
  /** The v4 dice ribbon with the attack's dice shown as a hint (Game Options, "Active dice hints"; off by default). */
  public static volatile boolean activeDice;
  /** Saves Active dice hints as the player's preference (set by the module; its listener sets {@link #activeDice}). */
  public static java.util.function.Consumer<Boolean> activeDiceSaver;
  /** Saves the Enlarge cards on hover choice made in the Display menu (the module's preference). */
  public static java.util.function.Consumer<ccue.ui.CardZoom.Mode> cardZoomSaver;
  public static java.util.function.Consumer<ccue.ui.CardLanding.Hint> cardHintSaver;
  public static boolean noCounts() { return extras ? tablePace() : !moderated && !activeDice; }
  /** The new look at the board game's pace (Quick setup play style, core v0.45.0): the ribbon's rules in the prompt. */
  /** A sub-option's indent in the Display menu (Mark, 14 Dec 2026: "sub options aren't clearly marked as such"): the
   *  branch mark Preferences uses, set in by an em space. */
  static final String SUB = "\u2003\u2514 ";
  /** More… › Game options › Match tie-breaks (Mark, 19 Dec 2026: "consolidate the tie breaks features"): the tie-breaks of
   *  a Match level on banners, in the order they are tried, the Guard's choice under the Leaders' (greyed while it is off). */
  public static JMenu tieBreakMenu() {
    JMenu tb = new JMenu(I18n.t("ui.match.tieMenu")); tb.setToolTipText(Tip.wrap(I18n.t("ui.match.tieMenuTip")));
    java.util.Map<ViewOptions.Opt, JCheckBoxMenuItem> items = new java.util.EnumMap<>(ViewOptions.Opt.class);
    for (ViewOptions.Opt o : ViewOptions.MATCH_TIES) {
      if (ViewOptions.locked(o)) continue;
      ViewOptions.Opt parent = ViewOptions.PARENT.get(o);
      JCheckBoxMenuItem it = new JCheckBoxMenuItem((parent != null ? SUB : "") + o.text(), ViewOptions.on(o));
      if (parent != null) it.setEnabled(ViewOptions.on(parent));
      it.addActionListener(ev -> {
        ViewOptions.setQuiet(o, it.isSelected());   // for this session, as the other game options here
        for (java.util.Map.Entry<ViewOptions.Opt, JCheckBoxMenuItem> e : items.entrySet()) { ViewOptions.Opt pa = ViewOptions.PARENT.get(e.getKey()); if (pa == o) e.getValue().setEnabled(it.isSelected()); }
      });
      items.put(o, it); tb.add(it);
    }
    return tb;
  }
  public static boolean tablePace() { return extras && ViewOptions.on(ViewOptions.Opt.TABLE_PACE); }
  static { I18n.noCounts = GamePanel::noCounts; I18n.tablePace = GamePanel::tablePace; }
  /** The override key (Ctrl, Cmd on a Mac) held now: the ribbon's other counts lit, as rolls outside the rules. */
  public static volatile boolean overrideHeld;
  static {
    try {
      Toolkit.getDefaultToolkit().addAWTEventListener(ev -> {
        if (!(ev instanceof KeyEvent)) return;
        KeyEvent k = (KeyEvent) ev;
        int mask = GamePanel.menuMask();
        overrideHeld = (k.getModifiersEx() & mask) != 0;
      }, AWTEvent.KEY_EVENT_MASK);
    } catch (RuntimeException | Error headless) { }
  }
  /**
   * A ribbon count pressed (or Alt+n). CCN 5.2 (Mark, 22 Nov 2026): the ribbon gives no hint of the right count. The
   * rules' count makes the roll the step waits on; another count is asked of the opponent before any die is thrown (the
   * DICE override; turned down, the roller is told the rules' count), or, with no opponent connected (solo, by email),
   * confirmed here and made at once, logged as an override. With the override key held, any count is a roll outside the
   * rules, as before.
   */
  public void ribbonPress(int n, boolean override) {
    if ((extras && !tablePace()) || override) { rollRibbon(n); return; }
    String key = I18n.t(GamePanel.menuMask() == InputEvent.META_DOWN_MASK ? "ui.v5tb.keyCmd" : "ui.v5tb.keyCtrl");
    int[] st = ribbonStep();
    if (st == null) { flash(I18n.t("ui.v5tb.ribbonNotYours", 0, key)); return; }
    if (n == st[1]) { act(new Action(Action.Type.RESPOND, ccnue.engine.Combat.RIBBON_ANSWERS[st[2]])); return; }
    Game g = c.game(); Side by = g.decision().side;
    if (!c.otherPlayerConnected()) {
      int ok = JOptionPane.showConfirmDialog(this, I18n.t("ui.v5tb.wrongCount", n), I18n.t("ui.v5tb.wrongCountTitle"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
      if (ok != JOptionPane.OK_OPTION) return;
    }
    try { c.requestOverride(new Action(Action.Type.OVERRIDE, by.name(), "DICE", String.valueOf(st[0]), String.valueOf(n), I18n.t("ui.v5tb.ribbonReason"))); } catch (IllegalArgumentException ex) { flash(I18n.err(g, ex)); }
    refresh();
  }
  // ---------------------------------------------------------------- the v4 profile (CCN 5.2 audit, Stage 1, Mark 23 Nov 2026)
  /**
   * CCN 5.2, "coming from v4" (audit fix 1): the player's profile, chosen at the first game and in Preferences. In the v4
   * profile v4's keys act within the rules (fix 2) and the function keys keep their v4 jobs, 5.2's own moved to Shift
   * (fix 3). Set by the module. Game-only for now; the profile idea itself is a core candidate (docs/seeding.md).
   */
  public static volatile boolean v4Profile;
  /** v4's keys are live: the v4 profile in a 5.2 build. */
  public static boolean v4Keys() { return v4Profile && !extras; }
  /** Refusals left that carry the override hint on the prompt strip (fix 7: the first three times); the module keeps the count. */
  public static int v4HintsLeft = 3;
  public static java.util.function.IntConsumer v4HintsSaver;
  /** A move the rules refused: said on the prompt strip, with the override hint the first three times in the v4 profile. */
  public void refused(String msg) {
    if (v4Keys() && v4HintsLeft > 0) {
      v4HintsLeft--; if (v4HintsSaver != null) try { v4HintsSaver.accept(v4HintsLeft); } catch (RuntimeException ignored) { }
      msg = msg + "  " + I18n.t("ui.v4keys.refusedHint", overrideKeyName());
    }
    flash(msg);
  }
  static String overrideKeyName() { return I18n.t(GamePanel.menuMask() == InputEvent.META_DOWN_MASK ? "ui.v5tb.keyCmd" : "ui.v5tb.keyCtrl"); }
  /** F6 (Shift+F6 in the v4 profile): the battlefield in its own window, or the other window to the front. */
  void battlefieldKey() { if (!BattlefieldWindow.allowed()) return; Window w = SwingUtilities.getWindowAncestor(this); if (BattlefieldWindow.isOpen()) BattlefieldWindow.swap(w); else battleWin.toggle(); }
  /** F9 in the v4 profile (v4's in-game player aid scope): the hover aid full, then name and strength only, then off. */
  void hoverAidKey() {
    if (ViewOptions.unitSummary) {   // core v0.224.0: the summary on or off (Shift always gives the full details)
      boolean on = !ccue.ui.UnitDetails.summary(); ViewOptions.setUnitSummary(on);
      note(I18n.t(on ? "ui.v4keys.hoverMin" : "ui.v4keys.hoverOff")); board.repaint(); return;
    }
    ccue.ui.HoverLevel h = ccue.ui.HoverLevel.of(ViewOptions.on(ViewOptions.Opt.TOOLTIPS), ViewOptions.on(ViewOptions.Opt.HOVER_MINIMAL)).next();   // core HoverLevel: Full, Summary, None
    ViewOptions.setQuiet(ViewOptions.Opt.HOVER_MINIMAL, h.summary()); ViewOptions.setQuiet(ViewOptions.Opt.TOOLTIPS, h.full());
    note(I18n.t(h == ccue.ui.HoverLevel.SUMMARY ? "ui.v4keys.hoverMin" : h == ccue.ui.HoverLevel.NONE ? "ui.v4keys.hoverOff" : "ui.v4keys.hoverFull"));
    board.repaint();
  }
  /** F10 in the v4 profile (v4's lost blocks): the blocks and Leaders each side has lost so far, on the prompt strip. */
  void lostBlocksKey() {
    Game g = c.game(); if (g == null) return;
    StringBuilder b = new StringBuilder();
    for (Side s : Side.values()) {
      int blocks = 0, leaders = 0;
      for (Piece p : g.pieces()) {
        if (p.side != s) continue;
        if (p.isLeader()) { if (p.gone && !p.exited) leaders++; continue; }
        if (p.type == null) continue;
        if (p.gone && !p.exited) blocks += p.type.blocks; else if (p.hex != null) blocks += Math.max(0, p.type.blocks - p.blocks);
      }
      if (b.length() > 0) b.append("; ");
      b.append(I18n.t(leaders > 0 ? "ui.v4keys.lostSideL" : "ui.v4keys.lostSide", I18n.side(g, s), blocks, leaders));
    }
    note(I18n.t("ui.v4keys.lost", b.toString()));
  }
  /**
   * v4's keys (audit fix 2), in the v4 profile: each does what the matching click or button does, on the unit under the
   * pointer, and only when the rules allow it; otherwise a one-line note says why (keys with no meaning under the rules,
   * such as hits and rally, say that the module does it). menu: Ctrl (Cmd on a Mac) held alone or with Alt. True when the
   * key was one of v4's (used, or answered with a note).
   */
  boolean v4Key(int k, boolean menu, boolean alt, boolean shift) {
    if (shift) return false;
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    if (menu && !alt) {
      switch (k) {
        case KeyEvent.VK_1: case KeyEvent.VK_2: case KeyEvent.VK_3: case KeyEvent.VK_4: case KeyEvent.VK_5: case KeyEvent.VK_6: case KeyEvent.VK_H:
          note(I18n.t("ui.v4keys.hits")); return true;
        case KeyEvent.VK_R: note(I18n.t("ui.v4keys.rally")); return true;
        case KeyEvent.VK_D: note(I18n.t("ui.v4keys.discard")); return true;
        case KeyEvent.VK_P: {   // play the card selected in the hand
          if (d != null && d.kind == Kind.PLAY_CARD && c.canAct(d.side) && selectedCard != null && d.cards.contains(selectedCard)) { Card cd = selectedCard; selectedCard = null; act(new Action(Action.Type.PLAY_CARD, cd.name())); return true; }
          note(I18n.t(d != null && d.kind == Kind.PLAY_CARD && c.canAct(d.side) ? "ui.v4keys.pickCard" : "ui.v4keys.noCardNow")); return true;
        }
        case KeyEvent.VK_G: {   // garrison
          if (d != null && d.kind == Kind.RESPOND && d.options.contains("GARRISON") && c.canAct(d.side)) { act(new Action(Action.Type.RESPOND, "GARRISON")); return true; }
          note(I18n.t("ui.v4keys.garrison")); return true;
        }
        case KeyEvent.VK_O: case KeyEvent.VK_A: case KeyEvent.VK_T: case KeyEvent.VK_U: case KeyEvent.VK_V: {
          String why = board.v4Key(k, false); if (why != null) note(why); return true;
        }
        default: return false;
      }
    }
    if (alt && !menu) {
      switch (k) {
        case KeyEvent.VK_A: { String why = board.v4Key(k, true); if (why != null) note(why); return true; }   // add artillery to the attack
        case KeyEvent.VK_H:   // form square
          if (d != null && d.kind == Kind.RESPOND && d.options.contains("SQUARE") && c.canAct(d.side)) { act(new Action(Action.Type.RESPOND, "SQUARE")); return true; }
          note(I18n.t("ui.v4keys.square")); return true;
        case KeyEvent.VK_C: {   // v4's Courier Rack (Epic v4: Alt+C), in EPIC games
          Game cg = c.game(); if (cg != null && cg.rackSlots() > 0) { CardWindows.toggle(this, CardWindows.Kind.COURIER); return true; }
          return false;
        }
        case KeyEvent.VK_L: {   // the Leader casualty check
          if (d != null && d.kind == Kind.LEADER_CHECK && d.options.contains("LEADER_CHECK") && c.canAct(d.side)) { act(new Action(Action.Type.RESPOND, "LEADER_CHECK")); return true; }
          note(I18n.t("ui.v4keys.leaderCheck")); return true;
        }
        default: return false;
      }
    }
    if (alt && menu && k == KeyEvent.VK_P) {   // Alt+Ctrl+P: the Tactician card's Default Action (the hand's button)
      if (defaultActButton != null) defaultActButton.doClick(); else note(I18n.t("ui.v5hand.defaultWhen"));
      return true;
    }
    return false;
  }
  /** The hand window's Default Action button (Alt+Ctrl+P in the v4 profile). */
  JButton defaultActButton;
  /**
   * Standing instructions (audit fix 6, Mark 23 Nov 2026): for each side this player plays, what the engine answers for it
   * when it is attacked and not here to answer (email games especially). Each change is an action, so it is in the log and
   * both players see it.
   */
  void standingDialog() {
    Game g = c.game(); if (g == null) return;
    List<Side> mine = new ArrayList<>(); for (Side s : Side.values()) if (c.canAct(s)) mine.add(s);
    if (mine.isEmpty()) return;
    JPanel p = new JPanel(new GridBagLayout());
    GridBagConstraints gc = new GridBagConstraints(); gc.anchor = GridBagConstraints.WEST; gc.insets = new Insets(3, 4, 3, 4);
    JLabel intro = new JLabel("<html><body style='width:380px'>" + I18n.t("ui.standing.intro") + "</body></html>");
    gc.gridx = 0; gc.gridy = 0; gc.gridwidth = 3; p.add(intro, gc); gc.gridwidth = 1;
    String[] vals3 = { "ASK", "ALWAYS", "NEVER" }, vals2 = { "ASK", "NEVER" };
    Map<String, JComboBox<String>> boxes = new LinkedHashMap<>();
    int row = 1;
    for (Side s : mine) {
      if (mine.size() > 1) { gc.gridx = 0; gc.gridy = row++; gc.gridwidth = 3; JLabel sl = new JLabel(I18n.side(g, s)); sl.setFont(sl.getFont().deriveFont(Font.BOLD)); p.add(sl, gc); gc.gridwidth = 1; }
      for (String key : Game.STANDING_KEYS) {
        String[] vs = key.equals("CARDS") ? vals2 : vals3;
        String[] labels = new String[vs.length]; for (int i = 0; i < vs.length; i++) labels[i] = I18n.t("ui.standing." + key + "." + vs[i]);
        JComboBox<String> cb = new JComboBox<>(labels);
        cb.setSelectedIndex(Math.max(0, Arrays.asList(vs).indexOf(g.standing(s, key))));
        gc.gridx = 0; gc.gridy = row; p.add(new JLabel(I18n.t("ui.standing." + key)), gc);
        gc.gridx = 1; p.add(cb, gc); row++;
        boxes.put(s.name() + ":" + key, cb);
      }
    }
    int ok = JOptionPane.showConfirmDialog(this, p, I18n.t("ui.standing.title"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
    if (ok != JOptionPane.OK_OPTION) return;
    for (Map.Entry<String, JComboBox<String>> e : boxes.entrySet()) {
      String[] sk = e.getKey().split(":"); String[] vs = sk[1].equals("CARDS") ? vals2 : vals3;
      String v = vs[Math.max(0, e.getValue().getSelectedIndex())];
      Game now = c.game(); if (now == null) return;
      if (!v.equals(now.standing(Side.valueOf(sk[0]), sk[1]))) act(new Action(Action.Type.SETTING, sk[0], "STANDING", sk[1], v));
    }
  }
  /**
   * The quick override (audit fix 4): four one-click reasons (a scenario special rule, a correction, agreed between us,
   * other), typing optional. No question when one player has both sides here (solo, hot seat): logged as such. Null when
   * cancelled. Every override is still logged, with its reason.
   */
  String quickReason(String title) {
    if (c.canAct(Side.TOP) && c.canAct(Side.BOTTOM)) return I18n.t("ui.override.reasonOwn");
    JTextField more = new JTextField(26);
    String[] keys = { "ui.override.reasonSpecial", "ui.override.reasonCorrection", "ui.override.reasonAgreed", "ui.override.reasonOther" };
    Object[] opts = new Object[keys.length + 1];
    for (int i = 0; i < keys.length; i++) opts[i] = I18n.t(keys[i]);
    opts[keys.length] = I18n.t("ui.override.cancel");
    int i = JOptionPane.showOptionDialog(this, new Object[] { I18n.t("ui.override.quickAsk"), more, I18n.t("ui.override.quickMore") }, title,
        JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
    if (i < 0 || i >= keys.length) return null;
    String t = more.getText() == null ? "" : more.getText().trim();
    return t.isEmpty() ? (String) opts[i] : opts[i] + ": " + t;
  }
  /** Opens "What I've changed" (the host's settings away from their defaults); null where there are no saved settings. */
  public static Runnable changedSettings;
  /**
   * F5 in CCN 5.2 (Mark, 20 Nov 2026: "F5 progresses next step - so confirms a combat, up to and include roll dice"): the
   * step's main button (Battle, Ready, the defender's confirmation, Seen, and so on), never a phase's finish button (F12).
   */
  boolean stepKey() {
    if (!extras && noCounts() && ribbonStep() != null) return false;   // the Legacy ribbon: F5 would give the count away (Mark, 22 Nov 2026)
    String[] finish = { I18n.t("ui.panel.finishMovement"), I18n.t("ui.panel.finishCombat"), I18n.t("ui.panel.doneOrdering", "").replaceAll("\\s*\\(.*$", "") };
    for (Component x : promptButtons.getComponents()) {
      if (!(x instanceof JButton) || !x.isEnabled() || !x.isShowing() || roleOf((JButton) x) != ccue.ui.PromptKit.Role.GO) continue;
      String t = label((JButton) x); boolean fin = false;
      for (String f : finish) if (!f.isEmpty() && t != null && t.startsWith(f)) fin = true;
      if (fin) continue;
      ((JButton) x).doClick(); return true;
    }
    return false;
  }
  /** Is this answer the one that throws the dice the step waits on (the ribbon's step)? */
  boolean rollAnswer(String o) { int[] st = ribbonStep(); return st != null && o.equals(ccnue.engine.Combat.RIBBON_ANSWERS[st[2]]); }
  /**
   * The board game's pace in the new look (Quick setup play style, core v0.45.0; Mark, 24 Nov 2026): the roll's button is a
   * row of counts, as v4's ribbon. The player works the dice out and presses the count; the rules' count rolls, another is
   * put to the opponent first (ribbonPress). Ctrl (Cmd on a Mac) held: any count, outside the rules.
   */
  void countButtons() {
    int[] st = ribbonStep(); if (st == null) return;
    String key = I18n.t(GamePanel.menuMask() == InputEvent.META_DOWN_MASK ? "ui.v5tb.keyCmd" : "ui.v5tb.keyCtrl");
    JLabel l = new JLabel(I18n.t("ui.panel.rollCount")); l.setIcon(dieIcon(22)); l.setIconTextGap(6); l.setToolTipText(Tip.wrap(I18n.t("ui.panel.rollCountTip", key)));
    promptButtons.add(l);
    int top = st[2] == 3 ? 2 : 8;   // a Leader check: 1 or 2
    for (int n = 1; n <= top; n++) {
      final int k = n;
      JButton b = button(String.valueOf(n), null, false);
      b.setToolTipText(Tip.wrap(I18n.t("ui.panel.rollCountTip", key)));
      b.setMargin(new Insets(2, 6, 2, 6));
      b.addActionListener(e -> ribbonPress(k, (e.getModifiers() & Toolkit.getDefaultToolkit().getMenuShortcutKeyMask()) != 0 || overrideHeld));
    }
    if (top == 8) {
      JButton more = button(I18n.t("ui.panel.rollCountMore"), null, false);
      JPopupMenu pm = new JPopupMenu();
      for (int n = 9; n <= 16; n++) { final int k = n; JMenuItem it = new JMenuItem(String.valueOf(n)); it.addActionListener(ev -> ribbonPress(k, overrideHeld)); pm.add(it); }
      more.addActionListener(e -> pm.show(more, 0, more.getHeight()));
    }
  }
  public void rollRibbon(int n) {
    Game g = c.game(); if (g == null || n < 1 || n > 16) return;
    Side by = c.viewSide(); if (by == null) by = g.decision() != null ? g.decision().side : Side.BOTTOM;
    try { c.requestOverride(new Action(Action.Type.OVERRIDE, by.name(), "ROLL", String.valueOf(n), I18n.t("ui.v5tb.ribbonReason"))); } catch (IllegalArgumentException ex) { flash(I18n.err(g, ex)); }
    refresh();
  }
  /** UE's extras beyond v5 (CCN 5.2: off, Mark 20 Nov 2026: "Leave out all other extraneous features not found in v5").
   *  Set by the module. */
  public static boolean extras = true;
  /** @return false when the player cancelled (nothing was asked for) */
  boolean overrideWithReason(String op, String... args) {
    Game mg = c.game();
    if (mg != null && !"MANUAL".equals(op) && mg.manual(c.viewSide())) {   // Manual (#282): the move is the player's own, logged, no reason asked
      List<String> a = new ArrayList<>(); a.add(c.viewSide().name()); a.add(op); a.addAll(Arrays.asList(args)); a.add(I18n.t("ui.manual.reason"));
      try { c.requestOverride(new Action(Action.Type.OVERRIDE, a.toArray(new String[0]))); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
      refresh(); return true;
    }
    // 5.2: the quick override, four one-click reasons (audit fix 4); UE: the typed reason
    String reason = !extras ? quickReason(I18n.t("MANUAL".equals(op) ? "ui.manual.menu" : "ui.panel.overrideTitle"))
        : JOptionPane.showInputDialog(this, I18n.t("MANUAL".equals(op) ? "ui.manual.why" : "ui.panel.overrideReason"), I18n.t("MANUAL".equals(op) ? "ui.manual.menu" : "ui.panel.overrideTitle"), JOptionPane.QUESTION_MESSAGE);
    // Cancel cancels, and says so; OK with no reason goes ahead with a default one (#168, Mark, 10 Nov 2026)
    if (reason == null) { flash(I18n.t("ui.panel.overrideCancelled")); return false; }
    if (reason.trim().isEmpty()) reason = I18n.t("ui.panel.overrideNoReason");
    List<String> a = new ArrayList<>(); a.add(c.viewSide().name()); a.add(op); a.addAll(Arrays.asList(args)); a.add(reason.trim());
    try { c.requestOverride(new Action(Action.Type.OVERRIDE, a.toArray(new String[0]))); } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
    refresh(); return true;
  }
  /** Manual on or off for these sides (#282): on is asked for with a reason (the opponent agrees online; solo it is
   *  granted at once); off is at once. */
  /** The Rules OFF strip clicked (Mark, 20 Nov 2026): as the Turn rules on… button, its prompt first. */
  void offerRulesBack() {
    Game gm = c.game(); if (gm == null || gm.phase() == Game.Phase.OVER) return;
    List<Side> mine = mySides(gm); if (mine.isEmpty() || !gm.manual(mine.get(0))) return;
    setManual(mine, false); refreshRulesButton();
  }
  void setManual(List<Side> sides, boolean on) {
    Game g = c.game(); if (g == null) return;
    if (on) {
      // why, and whether the rules monitor reports each move (Supervised Manual, #282 stage 3)
      JTextField whyField = new JTextField(28);
      JCheckBox sup = new JCheckBox(I18n.t("ui.manual.supervised")); sup.setToolTipText(Tip.wrap(I18n.t("ui.manual.supervisedTip")));
      int ok = JOptionPane.showConfirmDialog(this, new Object[] { I18n.t("ui.manual.why"), whyField, sup }, I18n.t("ui.manual.menu"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
      if (ok != JOptionPane.OK_OPTION) { flash(I18n.t("ui.panel.overrideCancelled")); return; }
      String why = whyField.getText() == null || whyField.getText().trim().isEmpty() ? I18n.t("ui.panel.overrideNoReason") : whyField.getText().trim();
      String mode = sup.isSelected() ? "2" : "1";
      for (Side sd : sides) if (!g.manual(sd)) try { c.requestOverride(new Action(Action.Type.OVERRIDE, sd.name(), "MANUAL", sd.name(), mode, why)); } catch (IllegalArgumentException ex) { flash(I18n.err(g, ex)); }
    } else endManual(sides);
    refresh();
  }
  /**
   * Back to the rules (#282 stage 3): the return-to-rules check first (one unit and one Leader a hex, blocks within
   * strength, every Command card accounted for); then one OK or Cancel, and play resumes as it stands (from the start of
   * the active side's turn when a battle is half-fought, which can't be resumed). Rules settings return to what each player had.
   */
  void endManual(List<Side> sides) {
    Game g = c.game(); if (g == null) return;
    List<Side> leaving = new ArrayList<>(); for (Side sd : sides) if (g.manual(sd)) leaving.add(sd);
    if (leaving.isEmpty()) return;
    boolean last = true; for (Side sd : Side.values()) if (g.manual(sd) && !leaving.contains(sd)) last = false;
    if (last) {
      List<Msg> problems = g.returnCheck();
      if (!problems.isEmpty()) {
        StringBuilder b = new StringBuilder("<html>" + I18n.t("ui.manual.checkFailed") + "<ul>");
        for (Msg p : problems) b.append("<li>").append(I18n.r(g, p)).append("</li>");
        JOptionPane.showMessageDialog(this, b.append("</ul></html>").toString(), I18n.t("ui.manual.checkTitle"), JOptionPane.WARNING_MESSAGE);
        return;
      }
    }
    // at once, after one OK or Cancel (Mark, 20 Nov 2026: "turn rules on is an immediate action. A popup is ok - with
    // Cancel or OK the only options"; core standards, as CCN 5.2): play goes on as it stands; a battle left half-fought
    // can't be, so then from the start of the side's turn whose turn it is
    Side act = g.active();
    String code = !last || g.battleInProgress() == null ? "" : "TURN:" + act.name();
    String ask = code.isEmpty() ? I18n.t("ui.manual.onConfirm") : I18n.t("ui.manual.onConfirmTurn", I18n.side(g, act));
    if (JOptionPane.showConfirmDialog(this, ask, I18n.t("ui.manual.end"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) != JOptionPane.OK_OPTION) return;
    // where play resumes, set while still in Manual (a move of its own, no one asked), then Manual ends
    if (!code.isEmpty()) {
      Side by = leaving.get(0);
      String[] a = code.startsWith("TURN:") ? new String[] { by.name(), "PHASE", "TURN", code.substring(5), I18n.t("ui.manual.endReason") } : new String[] { by.name(), "PHASE", code, I18n.t("ui.manual.endReason") };
      try { c.requestOverride(new Action(Action.Type.OVERRIDE, a)); } catch (IllegalArgumentException ex) { flash(I18n.err(g, ex)); return; }
    }
    for (Side sd : leaving) try { c.requestOverride(new Action(Action.Type.OVERRIDE, sd.name(), "MANUAL", sd.name(), "0", I18n.t("ui.manual.endReason"))); } catch (IllegalArgumentException ex) { flash(I18n.err(g, ex)); return; }
  }
  void bannerOverride() {
    Game g = c.game();
    Object[] opts = { I18n.t("ui.panel.bannerPlus", I18n.side(g, Side.TOP)), I18n.t("ui.panel.bannerMinus", I18n.side(g, Side.TOP)), I18n.t("ui.panel.bannerPlus", I18n.side(g, Side.BOTTOM)), I18n.t("ui.panel.bannerMinus", I18n.side(g, Side.BOTTOM)) };
    Object o = JOptionPane.showInputDialog(this, I18n.t("ui.panel.adjustBanners"), I18n.t("ui.panel.overrideTitle"), JOptionPane.QUESTION_MESSAGE, null, opts, opts[0]);
    if (o == null) return;
    int i = Arrays.asList(opts).indexOf(o);
    overrideWithReason("BANNER", (i < 2 ? Side.TOP : Side.BOTTOM).name(), i % 2 == 0 ? "1" : "-1");
  }

  // ------------------------------------------------------------------ status bar

  /**
   * One side's bar: commander, player, phase, square track and Victory Banners. Shown in full for the side deciding and
   * compact for the other (smaller portrait, name and markers), both in the strip above the battlefield.
   */
  // ---- banners won or lost (Mark, 5 Nov 2026): once what caused it has been shown in full, the side's banner count
  // flashes with a short call: a bugle flourish for a gain, a muted brass "wah-wah" for a loss
  private final EnumMap<Side, Integer> bannersSeen = new EnumMap<>(Side.class);
  /** Solo and hot-seat: the board turns for the side to play once the step before has been shown. */
  private boolean flipForce, flipPending; private int barsSeen = -1;
  /** The board turns and the deciding bar opens once the board has shown what it holds (BoardCanvas.shown, with its own
   *  9 s safety net, after which they switch anyway). */
  private void waitForShown() {
    if (flipPending) return;
    flipPending = true;
    board.shown.whenIdle(() -> { flipPending = false; flipForce = board.busy(); refresh(); flipForce = false; });
  }
  private int bannersHist = -1;
  private final EnumMap<Side, Integer> bannerChange = new EnumMap<>(Side.class);
  private final javax.swing.Timer bannerWait = new javax.swing.Timer(80, e -> fireBannerFlash());
  void watchBanners(Game g) {
    int hs = g.historySize();
    // a step of play, not an undo, a load or a jump (the board's rule); a log replayed step by step too, so its banners
    // wait for their dice as in play (review of 14 Dec 2026, finding 5)
    boolean step = BoardCanvas.stepOfPlay(bannersHist, hs);
    // a refresh with no new step (the same history: a prompt, a hover, the player's own panel updating) changes nothing
    // and keeps the change still waiting for its flash and call. It used to clear it, so a player's own banner, refreshed
    // locally while its dice settled, was never heard; the opponent's, arriving alone, was (Mark, 3 Dec 2026, MD15 v
    // Riclev d9c25e [t4.4.97]: "Why only my opponent getting a bugle for banner gains?")
    boolean same = bannersHist >= 0 && hs == bannersHist;
    for (Side s : Side.values()) {
      int now = g.banners(s), was = bannersSeen.getOrDefault(s, now);
      if ((step || same) && now != was) bannerChange.merge(s, now - was, Integer::sum);
      bannersSeen.put(s, now);
    }
    if (!step && !same) bannerChange.clear();
    bannersHist = hs;
    bannerChange.values().removeIf(v -> v == 0);
    if (!bannerChange.isEmpty() && !bannerWait.isRunning()) bannerWait.start();
  }
  /** A side's banners won (or lost) in steps the board is still showing: the bar counts them with the flash, once their
   *  cause has been shown (core standard "The board never runs ahead of the game", Mark 25 Nov 2026). */
  int heldBanners(Side s) { return bannerWait.isRunning() ? bannerChange.getOrDefault(s, 0) : 0; }
  private void fireBannerFlash() {
    if (board.busy() || Clock.now() < board.resultsAt()) return;   // the cause is still being shown: its dice settling, its hits falling
    bannerWait.stop();
    if (bannerChange.isEmpty()) return;
    // the flash for everyone; the call only for the side affected (Mark, 5 Nov 2026): each player hears his own side's
    // gains and losses, solo and hot-seat hear both sides, observers none
    Side mine = c.playerSide();
    boolean both = mine == null && c.isHotSeat(), gain = false, loss = false;
    for (Map.Entry<Side, Integer> e : bannerChange.entrySet()) {
      for (StatusBar b : new StatusBar[] { topBar, bottomBar }) if (b.s == e.getKey()) b.flash(e.getValue() > 0);
      if (both || e.getKey() == mine) { if (e.getValue() > 0) gain = true; else loss = true; }
    }
    bannerChange.clear();
    board.repaint(); BannerTrack.refreshAll();   // the banners held back now placed on the board's edge and the Banner track
    if (ViewOptions.on(ViewOptions.Opt.SOUND)) {
      if (gain) Sounds.play("banner_gain", 0);
      if (loss) Sounds.play("banner_loss", gain ? 1050 : 0);   // solo, one side up and the other down: the bugle, then the wah
    }
  }

  /**
   * A part of the card band in a floating window of its own (Mark, 9 Nov 2026): moved and sized as the player likes,
   * the cards scaling with it; closing it puts the part back in the band. Whether it is detached, and where, is kept
   * on this computer only (a module preference, not a VASSAL setting).
   */
  /** The Courier Rack window's banner: blue, its name in gold script; drag it to move the window, × closes it (the rack
   *  goes back to the band), and the grip at the right end resizes it. */
  /** The Courier Rack window's frame: the width of the edge that resizes it. */
  static final int RACK_EDGE = 5;
  final class RackBanner extends JComponent {
    static final int BH = 26;
    Point press; Rectangle startBounds; boolean resizing;
    RackBanner() {
      setPreferredSize(new Dimension(200, BH));
      MouseAdapter m = new MouseAdapter() {
        @Override public void mousePressed(MouseEvent e) { Window w = SwingUtilities.getWindowAncestor(RackBanner.this); if (w == null) return; press = e.getLocationOnScreen(); startBounds = w.getBounds(); resizing = e.getX() > getWidth() - 46 && e.getX() <= getWidth() - 26; }
        @Override public void mouseDragged(MouseEvent e) {
          Window w = SwingUtilities.getWindowAncestor(RackBanner.this); if (w == null || press == null) return;
          int dx = e.getXOnScreen() - press.x, dy = e.getYOnScreen() - press.y;
          if (resizing) w.setSize(Math.max(220, startBounds.width + dx), Math.max(90, startBounds.height + dy)); else w.setLocation(startBounds.x + dx, startBounds.y + dy);
        }
        @Override public void mouseReleased(MouseEvent e) { press = null; }
        @Override public void mouseClicked(MouseEvent e) {
          if (e.getX() > getWidth() - 24) { Window w = SwingUtilities.getWindowAncestor(RackBanner.this); if (w != null) w.dispatchEvent(new WindowEvent(w, WindowEvent.WINDOW_CLOSING)); }
        }
        @Override public void mouseMoved(MouseEvent e) { setCursor(Cursor.getPredefinedCursor(e.getX() > getWidth() - 24 ? Cursor.HAND_CURSOR : e.getX() > getWidth() - 46 ? Cursor.SE_RESIZE_CURSOR : Cursor.MOVE_CURSOR)); }
      };
      addMouseListener(m); addMouseMotionListener(m);
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D t = (Graphics2D) g0.create();
      t.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); t.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      int W = getWidth(), H = getHeight();
      t.setPaint(new GradientPaint(0, 0, RACK_BLUE.brighter(), 0, H, RACK_BLUE.darker())); t.fillRect(0, 0, W, H);
      t.setColor(new Color(255, 255, 255, 50)); t.drawLine(0, H - 1, W, H - 1);
      String name = I18n.t("ui.panel.rack"); t.setFont(rackFont().deriveFont(18f)); FontMetrics fm = t.getFontMetrics();
      int tx = (W - fm.stringWidth(name)) / 2, ty = (H + fm.getAscent() - fm.getDescent()) / 2;
      t.setColor(new Color(0, 0, 0, 140)); t.drawString(name, tx + 1, ty + 1); t.setColor(RACK_GOLD); t.drawString(name, tx, ty);
      t.setColor(new Color(255, 255, 255, 200)); t.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      int cx = W - 13, cy = H / 2; t.drawLine(cx - 5, cy - 5, cx + 5, cy + 5); t.drawLine(cx - 5, cy + 5, cx + 5, cy - 5);   // close
      t.setColor(new Color(255, 255, 255, 120)); for (int k = 0; k < 3; k++) t.drawLine(W - 34 + k * 4, H - 6, W - 28, H - 12 + k * 4);   // resize grip
      t.dispose();
    }
  }
  /**
   * The battlefield in a window of its own (#385, Mark, 14 Nov 2026; core standards "The battlefield in a window of its
   * own"): the battlefield with its side bars, prompt and hand rows, filling the screen it is on, so battlefield steps
   * are made there while the main window keeps the hands, cards, log and tools. F6 (or the board's ⧉ button, or More…)
   * brings the other window to the front; with "follow the step" on, the window the next step needs comes forward by
   * itself. Closing it puts the battlefield back. Detached or not, and where, are kept on this computer only (as the
   * hand's window), never in VASSAL's settings.
   */
  final class BattleWindow {
    JPanel placeholder, mainTop; Container boardBoxRef; String lastKind; Window mainWin;
    Window main() { Window w = SwingUtilities.getWindowAncestor(GamePanel.this); if (w != null) mainWin = w; return mainWin; }
    boolean isOpen() { return BattlefieldWindow.holds(centre); }
    String title() { Game g = c.game(); String n = g == null ? "" : I18n.text().scenarioPart(g.scenario, "name"); return I18n.t("ui.battleWin.title", n); }
    void toggle() { if (isOpen()) close(true); else if (BattlefieldWindow.allowed()) { BattlefieldWindow.setWanted(true); open(); } }
    void open() {
      if (isOpen()) { BattlefieldWindow.toFront(); return; }
      Window m = main();
      right.setLeftComponent(placeholder());
      right.setResizeWeight(0.0); right.setDividerLocation(260);   // the cards and log take the room the battlefield left
      // the side bars (commanders, hands, banners) and the hand band stay in the main window, across its top (Mark, 15 Nov
      // 2026: "I didn't intend for the command line to detach (commander and hand info section - top row)")
      north.remove(sidesRow); north.remove(band);
      if (fixedSpot) promptToTop(false);   // the question goes with the battlefield
      // the hand rows too (Mark: "hand windows would stay there too"): under the band, the top side's then the bottom's
      Container bb = rowTop.getParent(); if (bb != null) { bb.remove(rowTop); bb.remove(rowBottom); boardBoxRef = bb; }
      JPanel rows = new JPanel(); rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS)); rows.setOpaque(false); rows.add(rowTop); rows.add(rowBottom);
      JPanel top = new JPanel(new BorderLayout()); top.add(sidesRow, BorderLayout.NORTH); top.add(band, BorderLayout.CENTER); top.add(rows, BorderLayout.SOUTH); mainTop = top;
      GamePanel.this.add(top, BorderLayout.NORTH);
      BattlefieldWindow.show(m, centre, title(), this::dock);
      GamePanel.this.revalidate(); GamePanel.this.repaint();
      SwingUtilities.invokeLater(() -> { board.layoutView(); board.repaint(); refreshPrompt(); });
    }
    /** The battlefield back in the main window. byHand: the player chose it (remembered); else the game closed. */
    void close(boolean byHand) { if (byHand) BattlefieldWindow.close(true); else { BattlefieldWindow.release(centre); dock(); } }
    void dock() {
      if (right.getLeftComponent() == centre) return;
      BattlefieldWindow.release(centre);
      if (mainTop != null) { GamePanel.this.remove(mainTop); mainTop = null; }
      north.add(sidesRow, BorderLayout.NORTH); north.add(band, BorderLayout.CENTER);
      if (fixedSpot) promptToTop(true);
      if (boardBoxRef != null) { boardBoxRef.add(rowTop, BorderLayout.NORTH); boardBoxRef.add(rowBottom, BorderLayout.SOUTH); }
      Magnifier.hide();
      int loc = right.getWidth() - right.getDividerSize() - EAST_W;
      right.setLeftComponent(centre); right.setResizeWeight(1.0);
      if (loc > 200) right.setDividerLocation(loc);
      GamePanel.this.revalidate(); GamePanel.this.repaint();
      SwingUtilities.invokeLater(() -> { board.layoutView(); board.repaint(); refreshPrompt(); });
    }
    /** In the main window while the battlefield is away: where it is, with the two ways back. */
    JPanel placeholder() {
      if (placeholder != null) return placeholder;
      placeholder = new JPanel(new GridBagLayout()); placeholder.setBackground(DARK);
      JPanel box = new JPanel(); box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS)); box.setOpaque(false);
      JLabel t = new JLabel("<html><div style='width:180px;text-align:center'>" + I18n.t("ui.battleWin.away") + "</div></html>"); t.setForeground(PARCH); t.setAlignmentX(0.5f);
      JButton show = new ccue.ui.ReadableButton(I18n.t("ui.battleWin.show")); show.setAlignmentX(0.5f); show.addActionListener(e -> BattlefieldWindow.toFront());
      JButton back = new ccue.ui.ReadableButton(I18n.t("ui.battleWin.back")); back.setAlignmentX(0.5f); back.addActionListener(e -> close(true));
      box.add(t); box.add(Box.createVerticalStrut(10)); box.add(show); box.add(Box.createVerticalStrut(6)); box.add(back);
      placeholder.add(box);
      return placeholder;
    }
    /** Each refresh: wanted in its own window, it opens (or takes over the set-up window) with the game; no game, back. */
    void sync(boolean game) {
      BattlefieldWindow.swapKey(GamePanel.this.getRootPane(), main());
      if (!isOpen() && right.getLeftComponent() != centre) dock();   // the window was closed, or taken by the chooser's preview
      if (!game || !BattlefieldWindow.allowed()) { if (isOpen()) close(false); return; }
      if (!isOpen() && GamePanel.this.isShowing() && BattlefieldWindow.wanted()) SwingUtilities.invokeLater(() -> { if (!isOpen() && GamePanel.this.isShowing() && c.game() != null) open(); });
      if (isOpen()) BattlefieldWindow.show(main(), centre, title(), this::dock);
    }
    /** "Follow the step" (a display option, off by default): the window the next step needs comes to the front, once per
     *  change of what is asked: the cards' window to choose or play a card, the battlefield for the rest. */
    void follow(Game g) {
      if (!isOpen() || !ViewOptions.on(ViewOptions.Opt.BATTLE_FOLLOW)) return;
      Decision d = g.decision(); if (d == null || d.side == null || !c.canAct(d.side)) { lastKind = null; return; }
      String kind = d.kind.name() + ":" + g.historySize();
      if (kind.equals(lastKind)) return;
      lastKind = kind;
      boolean cards = d.kind == Kind.PLAY_CARD || d.kind == Kind.CHOOSE_CARD;
      if (cards) { Window m = main(); if (m != null && !m.isActive()) m.toFront(); }
      else if (!BattlefieldWindow.isActive()) BattlefieldWindow.toFront();
    }
  }

  final class CardWindow {
    final int role; final String key; Window win; HandBar bar;
    CardWindow(int role, String key) { this.role = role; this.key = key; }
    /**
     * The hand's own window is core's (ccue.ui.HandWin; Mark, 1 Jan 2027: "do make the hand window / panel handling
     * absolutely core for CCUE"): place and size kept as before (same keys), fitted as it opens, docked with Shift,
     * minimisable, brought back by the button. Not in 12 Days (its own, unchanged), v4's per-side windows or the Courier Rack.
     */
    boolean coreWin() { return role == 5 && !Game.alphaRules && !v4HandsOn(); }
    ccue.ui.HandWin core;
    ccue.ui.HandWin core() {
      if (core == null) core = new ccue.ui.HandWin(prefs(), key, new ccue.ui.HandWin.Host() {
        @Override public Window owner() { return SwingUtilities.getWindowAncestor(GamePanel.this); }
        @Override public JComponent game() { return GamePanel.this; }
        @Override public JComponent content() {
          if (bar == null) bar = new HandBar(role);   // core opens the window itself when a prompt needs a card (HandWin.cardNeeded): closing it dropped the bar (#225)
          JPanel content = new JPanel(new BorderLayout());
          if (!extras) content.add(v5HandBar(), BorderLayout.NORTH);   // CCN 5.2: v5.1's hand toolbar
          content.add(bar, BorderLayout.CENTER);
          return content;
        }
        @Override public ccue.ui.Strings words() { return I18n::t; }
        @Override public String army() { Game g = c.game(); return g == null || bar == null ? null : I18n.side(g, bar.handSide()); }
        @Override public Color colour() { return bar == null ? null : BoardCanvas.forText(board.sideColor(bar.handSide())); }
        @Override public String title() { return CardWindow.this.title(); }
        @Override public boolean band() { Game g = c.game(); return extras && g != null && bar != null && bar.fixed == null; }
        @Override public String rowName() { return "ROWS"; }
        @Override public void docked(String layout) { ViewOptions.setHandLayout(layout); }
        @Override public void placed() {
          if (core == null || !core.isOpen()) { win = null; bar = null; Magnifier.hide(); } else win = core.window();
          placeHands(); band.revalidate(); band.repaint(); GamePanel.this.revalidate(); GamePanel.this.repaint();
        }
        @Override public Object[] need() {
          if (bar == null) return null;
          bar.paintImmediately(0, 0, bar.getWidth(), bar.getHeight());
          return bar.winNeed == null ? null : new Object[] { bar, bar.winNeed };
        }
        @Override public int minWidth() {
          int minW = 320; if (win == null || bar == null) return minW;
          int dw = win.getWidth() - bar.getWidth();
          for (Component k : ((RootPaneContainer) win).getContentPane().getComponents()) if (k != bar && k instanceof JToolBar) minW = Math.max(minW, k.getPreferredSize().width + dw);
          return minW;
        }
        @Override public Point firstPlace() { Point at = band.isShowing() ? band.getLocationOnScreen() : new Point(80, 80); return new Point(at.x + 20, at.y + BAND_H + 40); }
        @Override public Dimension firstSize() { return new Dimension(720, 170); }
        // sized just right for the hand (core v0.248.0; Mark, 2 Jan 2027): the Command size, not the count of the moment
        @Override public int handSize() { Game g = c.game(); return g == null || bar == null || !extras ? 0 : Math.max(1, winHandSize(g, bar.handSide())); }
        @Override public int otherRows() { Game g = c.game(); return g == null || bar == null || !extras ? 0 : bar.winOtherRows; }
        @Override public JComponent board() { return board; }
        @Override public Dimension cardShape() { return new Dimension(HandBar.CW0, HandBar.CH0); }
        @Override public java.util.List<Rectangle> ownPieces() { Game g = c.game(); return g == null || bar == null || !board.isShowing() ? java.util.Collections.<Rectangle>emptyList() : ownPieceRects(g, bar.handSide()); }
      });
      return core;
    }
    java.util.prefs.Preferences prefs() { return java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows"); }
    boolean isOpen() { return coreWin() && core != null ? core.isOpen() : win != null && win.isDisplayable(); }
    void repaint() { if (bar != null) { bar.repaint(); if (win != null) { if (coreWin() && core != null) core.refresh(); else { ((Dialog) win).setTitle(title()); band(); } } } }
    /** The hand's window: a band of the shown army's colour inside its edge (core HandWindow; Mark, 30 Dec 2026, "on
     *  hands, a border inside the window to show the main side colour ?"); not in the v4 and 5.2 looks' own windows. */
    void band() {
      Game g = c.game();
      if (role != 5 || g == null || !(win instanceof JDialog) || bar == null || bar.fixed != null || !extras || !(((JDialog) win).getContentPane() instanceof JComponent)) return;
      ccue.ui.HandWindow.show((JDialog) win, (JComponent) ((JDialog) win).getContentPane(), I18n::t, I18n.side(g, bar.handSide()), BoardCanvas.forText(board.sideColor(bar.handSide())));
    }
    String title() {
      Game g = c.game();
      if (role == 6 || g == null) return I18n.t("ui.panel.rack");
      // "French hand" (core HandWindow; Mark, 30 Dec 2026: "French hand (not French: cards). ok.")
      String t = ccue.ui.HandWindow.title(I18n::t, I18n.side(g, bar != null ? bar.handSide() : g.active()));
      return bar != null && bar.only != null ? t + " — " + I18n.t("TAC".equals(bar.only) ? "ui.v4col.onlyTac" : "ui.v4col.onlyCmd") : t;
    }
    void open() {
      if (isOpen()) { front(); return; }
      if (coreWin()) { bar = new HandBar(role); core().open(); win = core.window(); return; }
      Window owner = SwingUtilities.getWindowAncestor(GamePanel.this);
      JDialog win = new JDialog(owner); this.win = win; win.setModalityType(Dialog.ModalityType.MODELESS);
      bar = new HandBar(role);
      if (role == 5 && v4HandsOn()) { bar.fixed = this == handWin2 ? Side.BOTTOM : Side.TOP; bar.v4Zoom = prefs().getDouble(key + ".v4zoom", 1.0); }   // v4: this window's side, always
      win.setTitle(title());
      if (role == 6) {   // the Courier Rack: a blue banner with its name in gold, in place of the system title bar (Mark, 9 Nov 2026)
        win.setUndecorated(true);
        JPanel content = new JPanel(new BorderLayout()); content.setBackground(RACK_BLUE.darker());
        // a frame of its own that resizes it from its sides and bottom corners, as the hand's window resizes (#172, Marc)
        content.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0x0a1430), 1), BorderFactory.createMatteBorder(0, RACK_EDGE, RACK_EDGE, RACK_EDGE, RACK_BLUE.darker())));
        content.add(new RackBanner(), BorderLayout.NORTH); content.add(bar, BorderLayout.CENTER);
        EdgeResize.install(content, RACK_EDGE + 1, 220, 90);
        win.setContentPane(content);
      } else if (role == 5 && bar.fixed != null) {   // v4's hand window: its toolbar over the hand, the hand scrolled over its painting
        JPanel content = new JPanel(new BorderLayout());
        content.add(v4HandBar(), BorderLayout.NORTH); content.add(bar, BorderLayout.CENTER); win.setContentPane(content);
      } else if (!extras && role == 5) {   // CCN 5.2: v5.1's hand toolbar (its French and Allies Hand windows)
        JPanel content = new JPanel(new BorderLayout());
        content.add(v5HandBar(), BorderLayout.NORTH); content.add(bar, BorderLayout.CENTER); win.setContentPane(content);
      } else win.add(bar);
      java.util.prefs.Preferences p = prefs();
      boolean v4 = bar.fixed != null;
      int w = p.getInt(key + (v4 ? ".v4w" : ".w"), v4 ? 900 : role == 5 ? 720 : 560), h = p.getInt(key + (v4 ? ".v4h" : ".h"), v4 ? 420 : 170);
      Point at = band.isShowing() ? band.getLocationOnScreen() : new Point(80, 80);
      win.setBounds(p.getInt(key + ".x", at.x + (role == 5 ? 20 : 420) + (this == handWin2 ? 60 : 0)), p.getInt(key + ".y", at.y + BAND_H + 40 + (this == handWin2 ? 60 : 0)), w, h);
      setSize = new Dimension(w, h);
      win.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
      win.addComponentListener(new java.awt.event.ComponentAdapter() {
        void save() { if (win == null) return; Rectangle b = win.getBounds(); java.util.prefs.Preferences q = prefs(); q.putInt(key + ".x", b.x); q.putInt(key + ".y", b.y);
          // the size only when the player set it, never the one the fit chose (#ccnue, Marc, 28 Dec 2026: his detached
          // hand window came back at its smallest, as the fit's size had been saved over his own)
          if (b.getSize().equals(setSize)) return;
          boolean v4 = bar != null && bar.fixed != null; q.putInt(key + (v4 ? ".v4w" : ".w"), b.width); q.putInt(key + (v4 ? ".v4h" : ".h"), b.height);
          if (!v4) q.putBoolean(key + ".sized", true); }
        // a move the player made (Corunna, 16 Nov 2026: Nick's detached hand docked itself when the opponent moved; the
        // window reports "moved" when its title or contents change, at the same place, and it sat near the band's edge)
        Point last;
        @Override public void componentMoved(java.awt.event.ComponentEvent e) { save(); Point now = win == null ? null : win.getLocation(); if (role == 5 && (bar == null || bar.fixed == null) && now != null && last != null && !now.equals(last) && !shiftDock()) dragDock(); last = now; }
        @Override public void componentResized(java.awt.event.ComponentEvent e) { save(); }
      });
      win.addWindowListener(new java.awt.event.WindowAdapter() {
        @Override public void windowClosing(java.awt.event.WindowEvent e) { prefs().putBoolean(key + ".detached", false); }
        @Override public void windowClosed(java.awt.event.WindowEvent e) { CardWindow.this.win = null; bar = null; dockTimer.stop(); dockHint = null; dockMode = null; Magnifier.hide(); placeHands(); band.revalidate(); band.repaint(); }
      });
      prefs().putBoolean(key + ".detached", true);
      openedAt = Clock.now();
      band();
      win.setVisible(true);
      if (role == 5 && !v4 && !p.getBoolean(key + ".sized", false)) fitSoon();   // a size the player chose stays as he left it
      placeHands(); band.revalidate(); band.repaint();
    }
    long openedAt;
    /** The size this module last gave the window (opening, fitting): not saved as the player's. */
    Dimension setSize;
    /**
     * The hand window as it pops up fits its cards (Mark, 1 Dec 2026: "why all the waster space when the default hand
     * window pops up ?"): the cards are drawn at their size, and the window then shrinks to them and their margins, never
     * narrower than its toolbar; twice, as fewer rows may suit the new shape. A window the player resizes stays as he left it.
     */
    void fitSoon() {
      javax.swing.Timer t = new javax.swing.Timer(120, null);
      int[] n = { 0 };
      t.addActionListener(e -> {
        if (win == null || bar == null || !win.isShowing() || ++n[0] > 2) { t.stop(); return; }
        bar.paintImmediately(0, 0, bar.getWidth(), bar.getHeight());
        Dimension need = bar.winNeed; if (need == null) return;
        int dw = win.getWidth() - bar.getWidth(), dh = win.getHeight() - bar.getHeight();
        int minW = 320; Container cp = ((RootPaneContainer) win).getContentPane();
        for (Component k : cp.getComponents()) if (k != bar && k instanceof JToolBar) minW = Math.max(minW, k.getPreferredSize().width + dw);
        int w = Math.max(minW, Math.min(win.getWidth(), need.width + dw)), h = Math.max(140, Math.min(win.getHeight(), need.height + dh));
        if (w != win.getWidth() || h != win.getHeight()) { setSize = new Dimension(w, h); win.setSize(w, h); } else t.stop();
      });
      t.start();
    }
    /**
     * v5.1's hand toolbar (CCN 5.2, Mark, 20 Nov 2026: "replicate the hand window buttons"), in its order, with its icons and
     * two-line labels: Square Action, Default Action, Draw &amp; End Turn (F12), Special Actions (draw or discard a Command or
     * Tactician card), End Turn Only, Flip Cards. Each does what this module does for it: the rules' choice where the
     * rules offer one, otherwise a logged override with a reason (as v5's own corrections are logged in its chat).
     */
    JToolBar v5HandBar() {
      JToolBar tb = new JToolBar(); tb.setFloatable(false); tb.setRollover(true);
      java.util.List<Runnable> upd = new ArrayList<>();
      java.util.function.Supplier<Side> hs = () -> bar != null ? bar.handSide() : c.viewSide() != null ? c.viewSide() : Side.BOTTOM;
      java.util.function.Supplier<Boolean> french = () -> { Game g = c.game(); if (g == null) return false; Side s = hs.get(); for (Piece p : g.pieces()) if (p.side == s && !p.isLeader()) return p.nation == Nation.FRENCH; return false; };
      java.util.function.BiFunction<String, String, JButton> mk = (img, label) -> {
        JButton b = new ccue.ui.ReadableButton("<html><p style='text-align:center;color:#777777'><b>" + label.replace("&", "&amp;").replace("|", "<br>") + "</b></p></html>") {
          // as wide as its icon and words: a toolbar stretched the buttons across a wide window (Mark, Vimeiro c5d88b
          // [t5.5.124] "square action button is still too large", 28 Dec 2026: "It's the width of the button")
          @Override public Dimension getMaximumSize() { return getPreferredSize(); } };
        BufferedImage im = Art.get(img); if (im != null) b.setIcon(new ImageIcon(im));
        b.setFocusable(false); b.setMargin(new Insets(1, 3, 1, 3)); b.setFont(b.getFont().deriveFont(10.5f));
        tb.add(b); return b;
      };
      // Square Action: the square the rules offer this side now (a reaction to a melee)
      JButton sq = mk.apply("v5_hand_square_fr.png", I18n.t("ui.v5hand.square"));
      sq.setToolTipText(Tip.wrap(I18n.t("ui.v5hand.squareTip")));
      sq.addActionListener(e -> { Game g = c.game(); Decision d = g == null ? null : g.decision();
        if (d != null && d.kind == Kind.RESPOND && d.options.contains("SQUARE") && c.canAct(d.side)) act(new Action(Action.Type.RESPOND, "SQUARE")); else flash(I18n.t("ui.v5hand.squareNone")); });
      // Default Action (v5: a Tactician card selected, then this button): the card's Default Action, re-position a Leader,
      // which the rules allow only at the end of the turn (Tactics: the END_TURN window, after Finish combat). The card
      // selected in the hand is used; with none, a menu of the cards that may be used so now (Mark, 20 Nov 2026: "doesn't
      // seem to work at first and then it does": it worked only in that window, and said nothing before it)
      JButton da = mk.apply("v5_hand_default_fr.png", I18n.t("ui.v5hand.default")); defaultActButton = da;
      da.setToolTipText(Tip.wrap(I18n.t("ui.v5hand.defaultActTip")));
      da.addActionListener(e -> { Game g = c.game(); Decision d = g == null ? null : g.decision();
        Map<String, List<Integer>> live = d == null || !c.canAct(d.side) ? Collections.emptyMap() : defaultActions(d);
        if (live.isEmpty()) { flash(I18n.t("ui.v5hand.defaultWhen")); return; }
        if (highlightTac != null && live.containsKey(highlightTac.name())) { chooseDefault(d, highlightTac); return; }
        JPopupMenu m = new JPopupMenu();
        for (String n : live.keySet()) { Tactician t; try { t = Tactician.valueOf(n); } catch (IllegalArgumentException ex) { continue; }
          JMenuItem it = new JMenuItem(I18n.text().tactician(t)); it.addActionListener(ev -> chooseDefault(d, t)); m.add(it); }
        m.show(da, 0, da.getHeight()); });
      // Draw & End Turn (F12): finishes what is on now, the turn's end and its card draws included
      JButton end = mk.apply("v5_hand_drawend.png", I18n.t("ui.v5hand.drawEnd"));
      end.setToolTipText(Tip.wrap(I18n.t("ui.v5tb.drawEndTip")));
      end.addActionListener(e -> { if (!drawAndEndTurn()) flash(I18n.t("ui.v5tb.drawEndNone")); });
      // Special Actions: a card drawn or discarded at random outside the rules (scenario special rules, corrections)
      JButton sp = mk.apply("v5_hand_special.png", I18n.t("ui.v5hand.special"));
      sp.setToolTipText(Tip.wrap(I18n.t("ui.v5hand.specialTip")));
      sp.addActionListener(e -> {
        String sn = hs.get().name(); Game g = c.game(); boolean tac = g != null && g.gmtDeck();
        JPopupMenu m = new JPopupMenu();
        String[][] items = { { "v5_hand_drawcmd.png", "ui.v5hand.drawCmd", "DRAW", "" }, { "v5_hand_drawtac.png", "ui.v5hand.drawTac", "DRAW", "TAC" },
            { "v5_hand_discardcmd.png", "ui.v5hand.discardCmd", "DISCARD", "" }, { "v5_hand_discardtac.png", "ui.v5hand.discardTac", "DISCARD", "TAC" } };
        for (String[] it : items) {
          if (!it[3].isEmpty() && !tac) continue;
          JMenuItem mi = new JMenuItem(I18n.t(it[1])); BufferedImage im = Art.get(it[0]); if (im != null) mi.setIcon(new ImageIcon(im));
          mi.addActionListener(ev -> { if (it[3].isEmpty()) overrideWithReason(it[2], sn); else overrideWithReason(it[2], sn, it[3]); });
          m.add(mi);
          if (it == items[1]) m.addSeparator();
        }
        m.show(sp, 0, sp.getHeight()); });
      // End Turn Only: the turn ended outside the rules (logged, with a reason)
      JButton eo = mk.apply("v5_hand_endonly.png", I18n.t("ui.v5hand.endOnly"));
      eo.setToolTipText(Tip.wrap(I18n.t("ui.v5hand.endOnlyTip")));
      eo.addActionListener(e -> {
        if (endTurnNow()) return;   // nothing pending: the turn simply ends, within the rules (Mark, 20 Nov 2026)
        JPopupMenu m = new JPopupMenu(); JMenuItem mi = new JMenuItem(I18n.t("ui.v5hand.endOnlyItem"));
        BufferedImage im = Art.get("v5_hand_endonly.png"); if (im != null) mi.setIcon(new ImageIcon(im));
        mi.addActionListener(ev -> overrideWithReason("PHASE", "ENDTURN")); m.add(mi); m.show(eo, 0, eo.getHeight()); });
      upd.add(() -> {
        boolean fr = french.get(); Game g = c.game(); Decision d = g == null ? null : g.decision();
        ImageIcon si = squareButtonIcon(g, hs.get(), 32);
        BufferedImage a = Art.get(fr ? "v5_hand_square_fr.png" : "v5_hand_square_al.png"); if (si != null) sq.setIcon(si); else if (a != null) sq.setIcon(new ImageIcon(a));
        BufferedImage b = Art.get(fr ? "v5_hand_default_fr.png" : "v5_hand_default_al.png"); if (b != null) da.setIcon(new ImageIcon(b));
        sq.setEnabled(d != null && d.kind == Kind.RESPOND && d.options.contains("SQUARE") && c.canAct(d.side));
        da.setEnabled(mineNow(g, d));
        boolean mine = g != null && c.canAct(hs.get());
        sp.setEnabled(mine); eo.setEnabled(mine && g.active() == hs.get());
      });
      Runnable all = () -> { for (Runnable r : upd) r.run(); };
      all.run();
      javax.swing.Timer t = new javax.swing.Timer(600, e -> { if (!tb.isShowing()) return; all.run(); }); t.start();
      tb.addHierarchyListener(e -> { if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.DISPLAYABILITY_CHANGED) != 0 && !tb.isDisplayable()) t.stop(); });
      return tb;
    }
    /**
     * The Classic Vassal hand toolbar, as Epic v4's (Mark, 29 Nov 2026: "epicv4 implements the hand/card management in v5
     * - so, single button end turn"), in its order and with its icons: Square Action; the End Turn reminder (Pensive
     * Napoleon: block End Turn until released); Draw & End Turn (one button: the turn ends with the draws the rules give,
     * Élan, Scout and First Strike included); Special Actions (draw a Command or Tactician card, discard one at random:
     * outside the rules, logged with a reason); zoom in, fit and out; save the hand as a picture; Flip Cards. Before it was
     * v4.2.11's (Mark, 23 Nov 2026), with End Turn Élan, Scout and Standard.
     */
    JToolBar v4HandBar() {
      JToolBar tb = new JToolBar(); tb.setFloatable(false); tb.setRollover(true);
      java.util.function.Supplier<Side> hs = () -> bar != null ? bar.handSide() : Side.BOTTOM;
      java.util.function.BiFunction<String, String, JButton> mk = (img, label) -> {
        JButton b = new ccue.ui.ReadableButton(label == null ? null : "<html><p style='text-align:center'>" + label.replace("&", "&amp;").replace("|", "<br>") + "</p></html>") {
          @Override public Dimension getMaximumSize() { return getPreferredSize(); } };   // never stretched (Mark, 28 Dec 2026: "the width of the button")
        BufferedImage im = Art.get(img); if (im != null) b.setIcon(new ImageIcon(im));
        else { java.net.URL u = GamePanel.class.getResource("/images/" + img); if (u != null) b.setIcon(new ImageIcon(u)); }   // VASSAL's own (v4's zoom buttons)
        b.setFocusable(false); b.setMargin(new Insets(1, 3, 1, 3)); b.setFont(b.getFont().deriveFont(Font.BOLD, 10.5f)); b.setForeground(new Color(0x77, 0x77, 0x77));
        tb.add(b); return b;
      };
      Runnable endDraw = () -> { if (!drawAndEndTurn()) flash(I18n.t("ui.v5tb.drawEndNone")); };
      // Square Action: the square the rules offer this side now (v4's red label)
      JButton sq = mk.apply("v4tb_h_square_al.png", I18n.t("ui.v4hand.square"));
      sq.setForeground(new Color(0xd2, 0x00, 0x01));
      sq.setToolTipText(Tip.wrap(I18n.t("ui.v5hand.squareTip")));
      sq.addActionListener(e -> { Game g = c.game(); Decision d = g == null ? null : g.decision();
        if (d != null && d.kind == Kind.RESPOND && d.options.contains("SQUARE") && c.canAct(d.side)) act(new Action(Action.Type.RESPOND, "SQUARE")); else flash(I18n.t("ui.v5hand.squareNone")); });
      tb.addSeparator();
      // the End Turn reminder: Pensive Napoleon blocks Draw & End Turn until clicked again
      final boolean[] held = { false };
      JButton remind = mk.apply("v4tb_h_remind.png", null);
      remind.setForeground(new Color(0xd2, 0x00, 0x01));
      remind.setToolTipText(Tip.wrap(I18n.t("ui.v4hand.remindTip")));
      JButton end = mk.apply("v4tb_h_endturn.png", I18n.t("ui.v4hand.drawEndTurn"));
      end.setToolTipText(Tip.wrap(I18n.t("ui.v4hand.drawEndTurnTip")));
      end.addActionListener(e -> endDraw.run());
      tb.addSeparator();
      // Special Actions: draws and random discards outside the rules (scenario special rules, corrections), logged with a reason
      JButton sp = mk.apply("v4tb_h_special.png", I18n.t("ui.v4hand.special"));
      sp.setToolTipText(Tip.wrap(I18n.t("ui.v4hand.specialTip")));
      sp.addActionListener(e -> { Game g = c.game(); boolean tac = g != null && g.gmtDeck(); String sn = hs.get().name();
        JPopupMenu m = new JPopupMenu();
        java.util.function.BiConsumer<String, Object[]> item = (k, x) -> { JMenuItem mi = new JMenuItem(I18n.t(k)); BufferedImage im = Art.get((String) x[0]); if (im != null) mi.setIcon(new ImageIcon(im));
          mi.addActionListener(ev -> ((Runnable) x[1]).run()); m.add(mi); };
        JMenuItem h1 = new JMenuItem(I18n.t("ui.v4hand.selectDraw")); h1.setEnabled(false); m.add(h1);
        item.accept("ui.v5hand.drawCmd", new Object[] { "v4tb_h_drawcmd.png", (Runnable) () -> overrideWithReason("DRAW", sn) });
        if (tac) item.accept("ui.v5hand.drawTac", new Object[] { "v4tb_h_drawtac.png", (Runnable) () -> overrideWithReason("DRAW", sn, "TAC") });
        m.addSeparator();
        JMenuItem h2 = new JMenuItem(I18n.t("ui.v4hand.selectDiscard")); h2.setEnabled(false); m.add(h2);
        item.accept("ui.v5hand.discardCmd", new Object[] { "v4tb_h_discmd.png", (Runnable) () -> overrideWithReason("DISCARD", sn) });
        if (tac) item.accept("ui.v5hand.discardTac", new Object[] { "v4tb_h_distac.png", (Runnable) () -> overrideWithReason("DISCARD", sn, "TAC") });
        m.show(sp, 0, sp.getHeight()); });
      tb.addSeparator();
      // zoom: the cards' size in this window
      String[][] z = { { "zoomIn.png", "ui.v4hand.zoomIn", "1.2" }, { "zoom.png", "ui.v4hand.zoomReset", "0" }, { "zoomOut.png", "ui.v4hand.zoomOut", "0.8333" } };
      for (String[] zz : z) { JButton b = mk.apply(zz[0], null); b.setToolTipText(I18n.t(zz[1]));
        b.addActionListener(e -> { if (bar == null) return; double f = Double.parseDouble(zz[2]);
          bar.v4Zoom = f == 0 ? 1.0 : Math.max(0.5, Math.min(2.0, bar.v4Zoom * f)); prefs().putDouble(key + ".v4zoom", bar.v4Zoom); bar.repaint(); }); }
      tb.addSeparator();
      // save the hand as a picture (v4's camera)
      JButton cam = mk.apply("v4h_camera.png", null); cam.setToolTipText(I18n.t("ui.v4hand.camera"));
      cam.addActionListener(e -> { if (bar == null || bar.getWidth() <= 0) return;
        BufferedImage im = new BufferedImage(bar.getWidth(), bar.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); bar.paint(g2); g2.dispose();
        java.io.File to = ccue.ui.FilePicker.save(win, I18n.t("ui.v4hand.camera"), null, title().replaceAll("[^\\p{L}\\p{N} _-]", "") + ".png");
        if (to == null) return;
        try { javax.imageio.ImageIO.write(im, "png", to); } catch (java.io.IOException ex) { flash(ex.getMessage()); } });
      tb.addSeparator();
      // Flip Cards: this hand face down here, for a shared screen or a stream, and face up again (the opponent never sees it)
      JButton flip = mk.apply("v4h_flip.png", I18n.t("ui.v4hand.flip"));
      flip.setToolTipText(Tip.wrap(I18n.t("ui.v4hand.flipTip")));
      flip.addActionListener(e -> { if (bar != null) { bar.v4Masked = !bar.v4Masked; Magnifier.hide(); bar.repaint(); } });
      Runnable upd = () -> {
        Game g = c.game(); Decision d = g == null ? null : g.decision(); Side s = hs.get();
        boolean mine = g != null && c.canAct(s), turn = mine && g.active() == s;
        sq.setEnabled(d != null && d.kind == Kind.RESPOND && d.options.contains("SQUARE") && c.canAct(d.side));
        ImageIcon sm = squareButtonIcon(g, s, 32);   // 32 px is right (Mark, 28 Dec 2026)
        BufferedImage si = Art.get(g != null && frenchSide(g, s) ? "v4tb_h_square_fr.png" : "v4tb_h_square_al.png"); if (sm != null) sq.setIcon(sm); else if (si != null) sq.setIcon(new ImageIcon(si));
        remind.setText(held[0] ? "<html><p style='text-align:center'>" + I18n.t("ui.v4hand.release").replace("|", "<br>") + "</p></html>" : null);
        end.setEnabled(turn && !held[0]); sp.setEnabled(mine);
      };
      remind.addActionListener(e -> { held[0] = !held[0]; upd.run(); });
      upd.run();
      javax.swing.Timer t = new javax.swing.Timer(600, e -> { if (!tb.isShowing()) return; upd.run(); }); t.start();
      tb.addHierarchyListener(e -> { if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.DISPLAYABILITY_CHANGED) != 0 && !tb.isDisplayable()) t.stop(); });
      // v4's Attacker and Target counters (Mark, 27 Nov 2026: "I'd even let them have mobile attack / target counters"):
      // dragged onto a unit, each is v4's Ctrl+A or Ctrl+T there (the click the rules allow); the board shows them on the
      // attack being set up, for both players
      tb.addSeparator();
      for (boolean att : new boolean[] { true, false }) tb.add(v4Counter(att));
      return tb;
    }
    /** One of v4's combat counters, to drag onto the battlefield. */
    JLabel v4Counter(boolean attacker) {
      BufferedImage im = Art.get(attacker ? "v4_attacker.png" : "v4_target.png");
      JLabel l = new JLabel(im == null ? I18n.t(attacker ? "ui.v4counter.attacker" : "ui.v4counter.target") : null, im == null ? null : ccue.ui.SharpIcon.of(im, 28, 28), SwingConstants.CENTER);
      l.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
      l.setToolTipText(Tip.wrap(I18n.t(attacker ? "ui.v4counter.attackerTip" : "ui.v4counter.targetTip")));
      MouseAdapter m = new MouseAdapter() {
        Cursor before;
        @Override public void mousePressed(MouseEvent e) {
          before = l.getCursor();
          if (im != null) try { l.setCursor(Toolkit.getDefaultToolkit().createCustomCursor(im, new Point(im.getWidth() / 2, im.getHeight() / 2), attacker ? "attacker" : "target")); } catch (RuntimeException ex) { }
        }
        @Override public void mouseReleased(MouseEvent e) {
          l.setCursor(before);
          Point sp = e.getLocationOnScreen();
          if (new Rectangle(l.getLocationOnScreen(), l.getSize()).contains(sp)) return;   // let go where it was picked up
          String why = board.dropV4Counter(attacker, sp);
          if (why != null) note(why);
        }
      };
      l.addMouseListener(m);
      return l;
    }
    /** Brings the open window to the front, also when minimised (core). */
    void front() {
      if (coreWin() && core != null) { core.front(); win = core.window(); return; }
      if (win != null) win.toFront();
    }
    /** The hand window docks with Shift (core HandWin); 12 Days and the classic looks keep hold-to-dock. */
    boolean shiftDock() { return coreWin(); }
    /** Docks the hand where asked: closes the window and sets the hand layout. */
    void dock(String mode) {
      dockTimer.stop(); dockHint = null; dockMode = null;
      if (coreWin() && core != null) { core.dock(mode); return; }
      prefs().putBoolean(key + ".detached", false);
      close(); ViewOptions.setHandLayout(mode);
      placeHands(); revalidate(); GamePanel.this.repaint();
    }
    /** Dragging the window to the top, left or bottom edge of the game shows where it would dock; held there, it docks. */
    final javax.swing.Timer dockTimer = new javax.swing.Timer(1300, e -> { if (dockMode != null && isOpen()) dock(dockMode); });   // held there a moment (Mark, 16 Nov 2026: "less promiscuous")
    { dockTimer.setRepeats(false); }
    void dragDock() {
      if (win == null || !GamePanel.this.isShowing() || Clock.now() - openedAt < 800) return;
      Rectangle gp = new Rectangle(GamePanel.this.getLocationOnScreen(), GamePanel.this.getSize()), wb = win.getBounds();
      int near = 14; String mode = null; Rectangle zone = null;   // was 28: too easy to dock by accident (Mark, 16 Nov 2026)
      if (Math.abs(wb.y - gp.y) < near) { mode = "BAND"; zone = new Rectangle(0, 0, gp.width, 130); }
      else if (Math.abs(wb.x - gp.x) < near) { mode = "COLUMN"; zone = new Rectangle(0, 0, 110, gp.height); }
      else if (Math.abs(wb.y + wb.height - (gp.y + gp.height)) < near) { mode = "ROWS"; zone = new Rectangle(0, gp.height - 140, gp.width, 140); }
      if (!Objects.equals(mode, dockMode)) { dockMode = mode; dockHint = zone; GamePanel.this.repaint(); }
      if (mode != null) dockTimer.restart(); else dockTimer.stop();
    }
    /** Closes it without changing the preference (the game closed, or the layout no longer uses the band). */
    void close() {
      if (coreWin() && core != null) { if (core.isOpen()) { core.close(); win = null; bar = null; } return; }
      if (win != null) { Window w = win; win = null; bar = null; w.dispose(); }
    }
    /** On each refresh: open it if it was left detached, close it if this game or layout has no use for it. */
    void sync(boolean wanted) {
      if (!wanted) { if (coreWin() && core != null) { core.sync(false, false); win = null; bar = null; return; } close(); return; }
      // CCN 5.2: the hand in its own window to begin with, as v5's hands (Mark, 20 Nov 2026)
      if (coreWin()) {
        if (core != null) { Game g = c.game(); core.cardNeeded(g != null && g.phase() == Game.Phase.CARD && c.canAct(g.active()) && !c.replayingLog()); if (core.isOpen() && win == null) win = core.window(); if (core.closedByPlayer()) return; }   // closed by the player: stays closed (the hand icon, Escape or a card to play bring it)
        ccue.ui.HandWin.adoptDefault(prefs(), key);   // an old "docked" from before the window default set aside once (core v0.261.2)
        if (!isOpen() && GamePanel.this.isShowing() && prefs().getBoolean(key + ".detached", ccue.ui.HandWin.DEFAULT_OUT)) SwingUtilities.invokeLater(() -> { if (!isOpen() && GamePanel.this.isShowing() && (core == null || !core.closedByPlayer())) open(); }); return; }
      if (!isOpen() && GamePanel.this.isShowing() && prefs().getBoolean(key + ".detached", !extras && role == 5)) SwingUtilities.invokeLater(() -> { if (!isOpen() && GamePanel.this.isShowing()) open(); });
    }
  }
  /** A hand or a counter on a side bar (#354, Mark 14 Nov 2026): shown as an icon with its count, said in words on
   *  hover. kind: CMD and TAC are hands (their deck's back), IW, GU and BM counters. */
  static final class Count {
    final String kind, words; final int n;
    /** The seat whose hand it is ("CIC", "L", "C", "R"...), or null: the side's one hand. */
    final String seat;
    Count(String kind, int n, String words) { this(kind, n, words, null); }
    Count(String kind, int n, String words, String seat) { this.kind = kind; this.n = n; this.words = words; this.seat = seat; }
  }
  /** The seats whose hands are shown one by one: Grand Battles (each Corps Commander's Command hand and Tactician cards)
   *  and EPIC with private Tactician hands (Mark, 18 Dec 2026: "In Grand Battle, the tactician card count is amalgamated
   *  and there no indication at all of the Command size for the Corps Commanders"). Empty: the side's hands as one. */
  static List<String> handSeats(Game g) {
    List<String> corps = g.corpsSeats(); boolean tac = g.gmtDeck() && g.privateTac();
    if (corps.isEmpty() && !tac) return Collections.emptyList();
    List<String> l = new ArrayList<>(); l.add("CIC");
    for (String x : corps) if (!l.contains(x)) l.add(x);
    if (tac) for (String x : g.tacPlaySeats()) if (!l.contains(x)) l.add(x);
    return l;
  }
  /** The short tag before a seat's counts on a side bar ("CiC", "L", "C", "R"). */
  static String seatTag(String seat) { return I18n.t("ui.panel.seatCnt.tag." + seat); }
  /**
   * Before the start: the same battle with its opening deal made on a copy, so the side bars show each side's Command
   * cards, Tactician cards and counters as it will begin (#223, Mark, 2 Jan 2027: "show the counts by card icons for the
   * initial draws before a game starts. Also, show Battalion Mass icon for the Austrian side"). The numbers only; the
   * copy's cards are its own and never the game's. A game under way: itself.
   */
  Game opening(Game g) {
    if (g.historySize() > 0 || Game.alphaRules) return g;
    Set<String> o = new TreeSet<>(c.setOutOptions() != null ? c.setOutOptions() : g.options());
    o.removeIf(x -> x.startsWith("AI:") || x.startsWith("DICE:") || x.equals("SECURE_DICE") || x.equals(HiddenHands.OPTION));
    return openingCounts.of(g, false, o, () -> {
      try { Game t = new Game(g.scenario, new Random()); t.start(o); return t; }
      catch (RuntimeException e) { org.slf4j.LoggerFactory.getLogger(GamePanel.class).warn("CCNue: no opening counts for " + g.scenario.code, e); return null; }
    });
  }
  private final ccue.ui.OpeningCounts<Game> openingCounts = new ccue.ui.OpeningCounts<>();   // core v0.254.0
  static List<Count> counts(Game g, Side s) {
    List<Count> l = new ArrayList<>();
    // the hover says what the number is (Rolica playtest, 22 Nov 2026, [t4.1.154]: "convey clearly that the number is the
    // Command size for that side (state side) ... Similar for the Tactician card number, except that is always the number
    // of cards in hand")
    List<String> seats = handSeats(g);
    if (seats.isEmpty()) {
      l.add(new Count("CMD", g.handShown(s), I18n.t("ui.panel.cnt.cmdSize", I18n.side(g, s), g.handShown(s))));   // with the card played this turn (Game.handShown)
      if (g.gmtDeck()) l.add(new Count("TAC", g.tacticianHand(s).size(), I18n.t("ui.panel.cnt.tacHand", I18n.side(g, s), g.tacticianHand(s).size())));
    } else {   // each commander's own hands, tagged with his seat (Grand Battles, EPIC with private Tactician hands)
      List<String> corps = g.corpsSeats(), tacs = g.gmtDeck() && g.privateTac() ? g.tacPlaySeats() : Collections.<String>emptyList();
      for (String x : seats) {
        String who = I18n.t("seat." + x);
        int cmd = "CIC".equals(x) ? g.handShown(s) : corps.contains(x) ? g.corpsHandShown(s, x) : -1;
        if (cmd >= 0) l.add(new Count("CMD", cmd, I18n.t("ui.panel.seatCnt.cmd", I18n.side(g, s), who, cmd), x));
        if (tacs.contains(x)) { int t = g.tacticianHand(s, x).size(); l.add(new Count("TAC", t, I18n.t("ui.panel.seatCnt.tac", I18n.side(g, s), who, t), x)); }
        else if (g.gmtDeck() && !g.privateTac() && "CIC".equals(x)) l.add(new Count("TAC", g.tacticianHand(s).size(), I18n.t("ui.panel.cnt.tacHand", I18n.side(g, s), g.tacticianHand(s).size()), x));
      }
    }
    // a side that starts with none but gains them (MD15: the Prussians bring 1 on arrival; Mark's game, 30 Nov 2026:
    // "Iron Will not displayed")
    if (g.scenario.ironWill.containsKey(s) || g.scenario.ironWillPrussian.contains(s) || g.ironWill(s) > 0) l.add(new Count("IW", g.ironWill(s), I18n.t("ui.panel.cnt.iw", g.ironWill(s))));
    if (g.scenario.guerrilla.containsKey(s)) l.add(new Count("GU", g.guerrilla(s), I18n.t("ui.panel.cnt.gu", g.guerrilla(s))));
    if (g.battalionMassFree(s) >= 0) l.add(new Count("BM", g.battalionMassFree(s), I18n.t("ui.panel.cnt.bm", g.battalionMassFree(s))));
    return l;
  }
  static Font countFont(boolean compact) { return ccue.ui.CountIcons.countFont(compact); }
  static int iconW(Count k, boolean compact) { return ccue.ui.CountIcons.iconW(core(k), compact); }
  /** The game's own counter (Mark, 19 Nov 2026: "use the games counter image for an icon"), from tools/make_counter_icons.py;
   *  null when the art is missing (the drawn shield, dagger and blocks then). */
  static BufferedImage counterArt(Count k) {
    switch (k.kind) { case "IW": case "GU": case "BM": return Art.get("counter_" + k.kind + ".png"); default: return null; }
  }
  /** The counter at twice the icon's size, area-averaged once (core CountIcons). */
  static BufferedImage counterIcon(Count k, int size) { return ccue.ui.CountIcons.icon(k.kind, counterArt(k), size); }
  /** The seat tag's type (the counts' type, lighter and smaller). */
  static Font tagFont(boolean compact) { return ccue.ui.CountIcons.tagFont(compact); }
  /** A count as core draws it (core CountIcons, standard "Side bar counts as icons"): card backs for the hands, the
   *  counters' own art, else the drawn shield, dagger and blocks. */
  static ccue.ui.CountIcons.Count core(Count k) {
    boolean card = k.kind.equals("CMD") || k.kind.equals("TAC");
    BufferedImage art = card ? (k.kind.equals("CMD") ? CardFaces.back() : CardFaces.tacticianBack()) : counterArt(k);
    ccue.ui.CountIcons.Drawn drawn = k.kind.equals("IW") ? GamePanel::paintShield : (q, x, top, iw, ih, compact) -> paintCountShape(q, k.kind, x, top, iw, ih, compact);
    return new ccue.ui.CountIcons.Count(k.kind, k.n, k.words, card, art, drawn, k.seat, k.seat == null ? null : seatTag(k.seat));
  }
  static List<ccue.ui.CountIcons.Count> core(List<Count> l) { List<ccue.ui.CountIcons.Count> out = new ArrayList<>(); for (Count k : l) out.add(core(k)); return out; }
  /** Iron Will without its art: a shield. */
  static void paintShield(Graphics2D q, int x, int top, int iw, int ih, boolean compact) {
    java.awt.geom.Path2D p = new java.awt.geom.Path2D.Float(); p.moveTo(x, top + 1); p.lineTo(x + iw, top + 1); p.lineTo(x + iw, top + ih * 0.45); p.quadTo(x + iw, top + ih * 0.85, x + iw / 2.0, top + ih); p.quadTo(x, top + ih * 0.85, x, top + ih * 0.45); p.closePath();
    q.setColor(new Color(150, 160, 175)); q.fill(p); q.setColor(new Color(240, 240, 245)); q.draw(p);
  }
  static int countsWidth(Graphics2D gr, List<Count> l, boolean compact) { return ccue.ui.CountIcons.width(gr, core(l), compact); }
  /** The icons from x along the text's baseline; each one's hover in words through tip. Returns the width used. */
  static int paintCounts(Graphics2D gr, List<Count> l, int x, int baseY, boolean compact, java.util.function.BiConsumer<Rectangle, String> tip) {
    return ccue.ui.CountIcons.paint(gr, core(l), x, baseY, compact, tip == null ? null : (r, k) -> {
      if (k.kind == null) { tip.accept(r, "<b>" + esc(I18n.t("seat." + k.seat)) + "</b>"); return; }   // a seat's tag
      // the item alone (Mark, 19 Nov 2026): its picture, large (the counter, or the card's back), and its count
      BufferedImage art = k.art;
      if (k.card) {   // a small card back (the deck in play: the GMT back in a GMT-deck game), the words to its right
        String pic = art == null ? "" : AidIcons.counter("count_" + k.kind + (k.kind.equals("CMD") && CardFaces.gmtBack() ? "_gmt" : ""), art, 42);
        tip.accept(r, "<table cellpadding=0 cellspacing=0><tr><td valign=middle>" + pic + "</td><td valign=middle>&nbsp;&nbsp;<b>" + esc(k.words) + "</b></td></tr></table>");
      } else {
        String pic = art == null ? "" : AidIcons.counter("count_" + k.kind, art, 160) + "<br>";
        tip.accept(r, pic + "<b>" + esc(k.words) + "</b>");
      }
    });
  }
  /** The drawn icons, where the counter art is missing: Guerrilla a dagger, Battalion Mass three blocks in a column. */
  static void paintCountShape(Graphics2D q, String kind, int x, int top, int iw, int ih, boolean compact) {
    if (kind.equals("GU")) {
      q.setColor(new Color(225, 225, 230)); q.setStroke(new BasicStroke(compact ? 1.6f : 2f));
      q.drawLine(x + iw / 2, top, x + iw / 2, top + ih - 4); q.drawLine(x + 2, top + ih - 5, x + iw - 2, top + ih - 5);
      q.setColor(new Color(150, 110, 60)); q.drawLine(x + iw / 2, top + ih - 4, x + iw / 2, top + ih);
      return;
    }
    int bh = Math.max(3, (ih - 2) / 3);
    for (int i = 0; i < 3; i++) { q.setColor(new Color(230, 220, 190)); q.fillRect(x + 1, top + i * (bh + 1), iw - 2, bh); q.setColor(new Color(60, 50, 30)); q.drawRect(x + 1, top + i * (bh + 1), iw - 3, bh - 1); }
  }
  /** An ignore-flags choice: retreat in full, or ignore n flags, saying how many Iron Will counters it spends (Mark,
   *  19 Nov 2026: "show if it's spending iron will that allows that"). */
  /** IW_SQUARE: how many Iron Will counters a square may spend on its flags (0 when none). */
  static int squareIronWill(Decision d) {
    for (String o : d.options) if (o.startsWith("IW:")) return Integer.parseInt(o.substring(3));
    return 0;
  }
  /** A square ignoring its own {@code free} flags and {@code k} more with Iron Will counters. */
  static String squareIronWillLabel(Decision d, int free, int k) {
    int lose = d.max - free - k;
    return lose > 0 ? I18n.t("ui.panel.squareTakeLossIW", free + k, k, lose) : I18n.t("ui.panel.ignoreFlagsIW", free + k, k);
  }
  /** Does ignoring {@code n} flags spend Iron Will counters? */
  static boolean ironWillAt(Decision d, int n) {
    int free = -1; for (String o : d.options) if (o.startsWith("FREE:")) free = Integer.parseInt(o.substring(5));
    return free >= 0 && n > free;
  }
  /** The Tactician card a RESPOND option plays, if any. */
  static Tactician tacOf(String o) {
    String[] p = bare(o).split(":");
    if ((p[0].equals("TAC") || p[0].equals("DEFAULT")) && p.length >= 2) try { return Tactician.valueOf(p[1]); } catch (IllegalArgumentException e) { return null; }
    return null;
  }
  /** A button that spends a Tactician card: the Optional role, the card's picture at the button's scale (Mark, 1 Dec 2026:
   *  "Icons, Tactician card icons included, stay in scale with the buttons"). */
  JButton spend(JButton b, Tactician t) {
    if (t == null || classicLook || ccue.ui.PromptKit.role(b) == null) return b;
    BufferedImage im = CardFaces.tactician(t);   // the face in play
    b.setIcon(im == null ? null : ccue.ui.PromptKit.picture(im));
    ccue.ui.PromptKit.setRole(b, ccue.ui.PromptKit.Role.OPTIONAL, false);
    return b;
  }
  /** A button that spends Iron Will counters: Optional, with the counter. */
  JButton spendIW(JButton b) {
    if (classicLook || ccue.ui.PromptKit.role(b) == null) return b;
    BufferedImage im = Art.get("counter_IW.png");
    b.setIcon(im == null ? null : ccue.ui.PromptKit.picture(im));
    ccue.ui.PromptKit.setRole(b, ccue.ui.PromptKit.Role.OPTIONAL, false);
    return b;
  }
  public static String ignoreLabel(Decision d, int n) {
    if (n == 0) return I18n.t("ui.panel.retreatInFull");
    int free = -1; for (String o : d.options) if (o.startsWith("FREE:")) free = Integer.parseInt(o.substring(5));
    return free >= 0 && n > free ? I18n.t("ui.panel.ignoreFlagsIW", n, n - free) : I18n.t("ui.panel.ignoreFlags", n);
  }
  /** Side-bar text cut short with "…" (harness/BarSweep, #354), and the last text cut. */
  public static volatile int barClips; public static volatile String lastClip;
  /**
   * Classic Vassal's commanders, as Epic v4's side panel (Mark, 29 Nov 2026: "Show the leaders on the left of the board with
   * card counters. do not show the HUD"): for each side, the scenario's commander (his portrait, the variable commanders
   * included) at its own end of the battlefield, with the Command cards held (green) and the Tactician cards held (red,
   * GMT decks); the side to play is framed in gold; the game clock under it when clocks are on.
   * <p>
   * The square track lives here too (Mark, 6 Dec 2026: "the square tracks can go in this space (side on maybe, and trimmed
   * to size, so for standard game max 2 x 4 slots, for epic/gb 2 x 6.) The idea is to get rid of the 'Card piles'
   * button"): each side's track turned to run down the column from its commander towards the middle, two slots a row
   * (at most four rows, six in Epic and Grand Battles), only the slots the track has. A free slot holds its numbered
   * square marker; a slot in use holds the Command card under the square (face up to its owner on hover). When the rules
   * offer a square, the next free marker is ringed in gold: a click on it forms the square, or it may be dragged onto the
   * infantry under attack; with the hand window shut, the hand is shown first and the square asked to be confirmed.
   * <p>
   * Clicks (Mark, 6 Dec 2026): the commander shows the whole hand, the green counter only the Command cards, the red one
   * only the Tactician cards (again: the window shuts). Hovers: the commander gives his name from the scenario notes; a
   * counter shows those cards when this player may see them face up, and nothing otherwise (hidden hands stay hidden).
   */
  final class LeaderColumn extends JComponent {
    static final int W = 84, PW = 60, PH = 72, CNT_W = 26, CNT_H = 22;   // one sideways card's length and a small margin
    /** A Corps Commander's row of counters (Grand Battles): smaller counters. */
    static final int ROW_W = 21, ROW_H = 17;
    /** The seat rows' places and their words, for the hover. */
    final List<Object[]> seatTips = new ArrayList<>();
    final Map<Side, Rectangle> spots = new EnumMap<>(Side.class), cmdSpots = new EnumMap<>(Side.class), tacSpots = new EnumMap<>(Side.class);
    /** Each side's square slots as drawn, by slot index. */
    final Map<Side, List<Rectangle>> slotSpots = new EnumMap<>(Side.class);
    /** The square marker being dragged towards the battlefield: its side, slot and where it is (GamePanel coordinates). */
    Side dragSide; int dragSlot = -1; Point pressAt, dragAt;
    LeaderColumn() {
      setOpaque(true); setToolTipText("");
      MouseAdapter m = new MouseAdapter() {
        @Override public void mousePressed(MouseEvent e) {
          Game g = c.game(); if (g == null) return;
          pressAt = null; dragSide = null; dragSlot = -1; dragAt = null;
          for (Side s : Side.values()) {
            int nf = squareOffered(g, s) ? nextFreeSlot(g, s) : -1;
            List<Rectangle> sl = slotSpots.get(s);
            if (sl != null) for (int i = 0; i < sl.size(); i++) if (sl.get(i).contains(e.getPoint())) {
              if (i == nf) { dragSide = s; dragSlot = i; pressAt = e.getPoint(); }
              else if (c.canAct(s) && freeSlot(g, s, i)) flash(I18n.t(squareOffered(g, s) ? "ui.v4col.squareNext" : "ui.v5hand.squareNone", nf + 1));
              return;
            }
            if (!c.canAct(s)) continue;
            if (contains(cmdSpots, s, e.getPoint())) { showHandOnly(s, "CMD"); return; }
            if (contains(tacSpots, s, e.getPoint())) { showHandOnly(s, "TAC"); return; }
            if (contains(spots, s, e.getPoint())) { showHandOnly(s, null); return; }
          }
        }
        @Override public void mouseDragged(MouseEvent e) {
          if (dragSide == null || pressAt == null) return;
          if (dragAt == null && e.getPoint().distance(pressAt) < 5) return;
          Magnifier.hide();
          dragAt = SwingUtilities.convertPoint(LeaderColumn.this, e.getPoint(), GamePanel.this);
          GamePanel.this.repaint();
        }
        @Override public void mouseReleased(MouseEvent e) {
          Side s = dragSide; int slot = dragSlot; boolean dragged = dragAt != null;
          dragSide = null; dragSlot = -1; dragAt = null; pressAt = null; GamePanel.this.repaint();
          Game g = c.game(); if (s == null || g == null || !squareOffered(g, s)) return;
          if (!dragged) { if (slotSpots.get(s) != null && slot < slotSpots.get(s).size() && slotSpots.get(s).get(slot).contains(e.getPoint())) askSquare(g, s); return; }
          // dropped: on the infantry under attack, the square; anywhere else on the battlefield, a word where to drop it
          Point bp = e.getLocationOnScreen(); if (!board.isShowing()) return;   // the battlefield may be in a window of its own (#385)
          SwingUtilities.convertPointFromScreen(bp, board);
          if (!board.contains(bp)) return;
          Piece du = squareUnit(g); Hex h = board.hexAt(bp);
          if (du != null && h != null && h.equals(du.hex)) askSquare(g, s);
          else if (du != null) flash(I18n.t("ui.v4col.dropWrong", I18n.piece(g, du)));
        }
        @Override public void mouseMoved(MouseEvent e) { hover(e.getPoint()); }
        @Override public void mouseExited(MouseEvent e) { Magnifier.hide(); }
      };
      addMouseListener(m); addMouseMotionListener(m);
    }
    boolean contains(Map<Side, Rectangle> m, Side s, Point p) { Rectangle r = m.get(s); return r != null && r.contains(p); }
    @Override public Dimension getPreferredSize() { return new Dimension(W, 200); }
    /** The rules offer this side a square now, and this player answers for it. */
    boolean squareOffered(Game g, Side s) {
      Decision d = g.decision();
      return d != null && d.kind == Kind.RESPOND && d.side == s && d.options.contains("SQUARE") && c.canAct(s);
    }
    /** The infantry unit that would form square (the unit attacked), or null. */
    Piece squareUnit(Game g) {
      Decision d = g.decision();
      return d == null || d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
    }
    /** A slot with no card and its marker not on a unit (a Hasty Square takes a marker without a card). */
    boolean freeSlot(Game g, Side s, int i) { return freeSquareSlot(g, s, i); }
    /** The slot the next square takes (the engine's: the first free one), or -1. */
    int nextFreeSlot(Game g, Side s) { return nextSquareSlot(g, s); }
    /** Form square: at once with the hand in view, else the hand first and a confirmation (Mark, 6 Dec 2026: "if hand
     *  window not showing, put it up and ask for confirmation"). */
    void askSquare(Game g, Side s) {
      if (!handInView(s)) {
        showHandOnly(s, null);
        Piece du = squareUnit(g);
        int ok = JOptionPane.showConfirmDialog(GamePanel.this, I18n.t("ui.v4col.confirm", nextFreeSlot(g, s) + 1, du == null ? "" : I18n.piece(g, du)),
            I18n.t("ui.v4col.confirmTitle"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
        Game now = c.game(); if (ok != JOptionPane.OK_OPTION || now == null || !squareOffered(now, s)) return;
      }
      act(new Action(Action.Type.RESPOND, "SQUARE"));
    }
    /** What is under the pointer: the commander's name, the cards a counter stands for (when they may be seen), a
     *  square card to its owner. */
    void hover(Point p) {
      Game g = c.game(); if (g == null) { Magnifier.hide(); return; }
      for (Side s : Side.values()) {
        boolean cmd = contains(cmdSpots, s, p), tac = contains(tacSpots, s, p);
        if (cmd || tac) {
          List<BufferedImage> ims = new ArrayList<>();
          if (cmd) { if (mayShowHand(s)) for (Card cd : handShown(g, s)) if (faceUp(s, cd)) { BufferedImage im = CardFaces.image(cd); if (im != null) ims.add(im); } }
          else if (mayShowHand(s) && tacFaceUp(s)) for (Tactician t : myTacticians(g, s)) { BufferedImage im = CardFaces.tactician(t); if (im != null) ims.add(im); }
          if (ims.isEmpty()) { Magnifier.hide(); return; }   // hidden: nothing shown
          Rectangle r = (cmd ? cmdSpots : tacSpots).get(s);
          Point at = new Point(r.x + r.width + 8, r.y); SwingUtilities.convertPointToScreen(at, this);
          Magnifier.show(this, "lc" + s + cmd + ims.size() + ims.hashCode(), cardsRow(ims), at);
          return;
        }
        List<Rectangle> sl = slotSpots.get(s);
        if (sl != null && c.canAct(s)) { Card[] tr = g.squareTrack(s);
          for (int i = 0; i < sl.size() && i < tr.length; i++) if (tr[i] != null && sl.get(i).contains(p) && maySeeSquareCard(g, s, i)) {
            BufferedImage im = CardFaces.image(tr[i]); if (im == null) break;
            Point at = new Point(sl.get(i).x + sl.get(i).width + 8, sl.get(i).y); SwingUtilities.convertPointToScreen(at, this);
            Magnifier.show(this, "lsq" + s + i + tr[i], Magnifier.card(im, 220), at);
            return;
          } }
      }
      Magnifier.hide();
    }
    /** Cards side by side, as one picture in the hover frame. */
    JComponent cardsRow(List<BufferedImage> ims) {
      int cw = ims.size() <= 4 ? 150 : ims.size() <= 7 ? 120 : 96, gap = 6, ch = 0;
      for (BufferedImage im : ims) ch = Math.max(ch, im.getHeight() * cw / im.getWidth());
      int perRow = Math.min(ims.size(), 8), rows = (ims.size() + perRow - 1) / perRow;
      BufferedImage out = new BufferedImage(perRow * (cw + gap) - gap, rows * (ch + gap) - gap, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g2 = out.createGraphics(); g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      for (int i = 0; i < ims.size(); i++) { BufferedImage im = ims.get(i); int h = im.getHeight() * cw / im.getWidth();
        g2.drawImage(im, (i % perRow) * (cw + gap), (i / perRow) * (ch + gap), cw, h, null); }
      g2.dispose();
      return Magnifier.card(out, out.getWidth());
    }
    @Override public String getToolTipText(MouseEvent e) {
      Game g = c.game(); if (g == null) return null;
      for (Object[] t : seatTips) if (((Rectangle) t[0]).contains(e.getPoint())) return Tip.wrap((String) t[1]);   // a commander's row
      java.util.function.Function<String, String> esc = x -> x.replace("&", "&amp;").replace("<", "&lt;");
      for (Side s : Side.values()) {
        if (contains(cmdSpots, s, e.getPoint()) || contains(tacSpots, s, e.getPoint())) return null;   // the cards themselves, or nothing
        List<Rectangle> sl = slotSpots.get(s);
        if (sl != null) { Card[] tr = g.squareTrack(s);
          for (int i = 0; i < sl.size() && i < tr.length; i++) if (sl.get(i).contains(e.getPoint())) {
            if (tr[i] != null) return maySeeSquareCard(g, s, i) ? null : Tip.wrap(I18n.t("ui.v4col.squareCard", i + 1));
            if (!freeSlot(g, s, i)) return Tip.wrap(I18n.t("ui.v4col.squareHasty", i + 1));
            Piece du = squareUnit(g);
            if (squareOffered(g, s) && i == nextFreeSlot(g, s) && du != null) return Tip.wrap(I18n.t("ui.v4col.squareForm", i + 1, I18n.piece(g, du)));
            return Tip.wrap(I18n.t("ui.v4col.squareFree", i + 1));
          } }
        if (contains(spots, s, e.getPoint())) {   // the commander's name, from the scenario notes
          String cmd = g.commander(s);
          return "<html><b>" + esc.apply(cmd != null && !cmd.trim().isEmpty() ? cmd.trim() : I18n.side(g, s)) + "</b></html>";
        }
      }
      return null;
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D gr = (Graphics2D) g0.create(); gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      gr.setColor(DARK); gr.fillRect(0, 0, getWidth(), getHeight());
      Game g = c.game(); spots.clear(); cmdSpots.clear(); tacSpots.clear(); slotSpots.clear(); seatTips.clear(); if (g == null) { gr.dispose(); return; }
      Side top = board.flipped ? Side.BOTTOM : Side.TOP;   // the side whose baseline is at the top of the screen
      int half = getHeight() / 2;
      for (Side s : new Side[] { top, top.other() }) {
        boolean up = s == top;
        Color sc = board.sideColor(s);
        int y0 = up ? 0 : half, y1 = up ? half : getHeight();
        gr.setColor(sc.darker()); gr.fillRect(0, y0, 6, y1 - y0);   // the side's colour along the edge, as Epic's red and blue
        String pn = ViewOptions.on(ViewOptions.Opt.HISTORICAL_PORTRAITS) && g.scenario.historical.containsKey(s) ? g.scenario.historical.get(s) : g.scenario.portrait.get(s);
        BufferedImage por = pn != null ? Art.get(pn) : null;
        if (por == null) por = topBar.leaderPortrait(g.scenario.sideNation.get(s));
        if (por == null) por = topBar.sideFlags(g, s);
        int clockH = c.clockText(s) != null ? 18 : 0;
        // Grand Battles / EPIC with private Tactician hands: a row for each other commander under the CIC's counters
        List<Count> seatRows = new ArrayList<>(); for (Count k : counts(opening(g), s)) if (k.seat != null && !"CIC".equals(k.seat)) seatRows.add(k);
        List<String> rowSeats = new ArrayList<>(); for (Count k : seatRows) if (!rowSeats.contains(k.seat)) rowSeats.add(k.seat);
        int rowsH = rowSeats.size() * (ROW_H + 2);
        int x = 6 + (W - 6 - PW) / 2, y = up ? 14 : getHeight() - 14 - PH - 26 - clockH - rowsH;
        Rectangle r = new Rectangle(x, y, PW, PH); spots.put(s, r);
        gr.setColor(Color.BLACK); gr.fillRect(r.x - 1, r.y - 1, r.width + 2, r.height + 2);
        if (por != null) {   // the portrait filling its frame, cut to fit (top kept: the face)
          double k = Math.max((double) PW / por.getWidth(), (double) PH / por.getHeight()); int w = (int) Math.round(por.getWidth() * k), h = (int) Math.round(por.getHeight() * k);
          Shape clip = gr.getClip(); gr.clip(r); gr.drawImage(por, x + (PW - w) / 2, y, w, h, null); gr.setClip(clip);
        }
        boolean active = g.active() == s && g.phase() != Game.Phase.OVER;
        gr.setStroke(new BasicStroke(active ? 3f : 1f)); gr.setColor(active ? GOLD : new Color(0xcccccc)); gr.drawRect(r.x - 1, r.y - 1, r.width + 1, r.height + 1);
        // the card counters: Command (green) and Tactician (red), as Epic's
        int cy = y + PH + 4; Font f = new Font("Dialog", Font.BOLD, 16); gr.setFont(f);
        counter(gr, x, cy, new Color(33, 73, 6), String.valueOf(g.hand(s).size())); cmdSpots.put(s, new Rectangle(x, cy, CNT_W, CNT_H));
        int cicTac = !g.gmtDeck() ? -1 : rowSeats.isEmpty() ? g.tacticianHand(s).size() : g.tacPlaySeats().contains("CIC") ? g.tacticianHand(s, "CIC").size() : -1;
        if (cicTac >= 0) { counter(gr, x + PW - CNT_W, cy, new Color(153, 0, 51), String.valueOf(cicTac)); tacSpots.put(s, new Rectangle(x + PW - CNT_W, cy, CNT_W, CNT_H)); }
        // the other commanders' rows: his seat, his Command hand (green) and Tactician cards (red), small
        int ry = cy + CNT_H + 3;
        for (String seat : rowSeats) {
          gr.setFont(new Font("Dialog", Font.BOLD, 11)); gr.setColor(new Color(255, 230, 160));
          String tag = seatTag(seat); gr.drawString(tag, x, ry + ROW_H - 5);
          seatTips.add(new Object[] { new Rectangle(x, ry, PW - 2 * (ROW_W + 2), ROW_H), I18n.t("seat." + seat) });
          for (Count k : seatRows) if (seat.equals(k.seat)) {
            int cx = k.kind.equals("TAC") ? x + PW - ROW_W : x + PW - 2 * ROW_W - 3;
            smallCounter(gr, cx, ry, k.kind.equals("TAC") ? new Color(153, 0, 51) : new Color(33, 73, 6), String.valueOf(k.n));
            seatTips.add(new Object[] { new Rectangle(cx, ry, ROW_W, ROW_H), k.words });
          }
          ry += ROW_H + 2;
        }
        String clock = c.clockText(s);
        if (clock != null) { gr.setFont(new Font("Dialog", Font.PLAIN, 11)); gr.setColor(new Color(0xe8e0c8)); gr.drawString(clock, x, cy + 22 + rowsH + 14); }
        // the square track, from the commander towards the middle
        int room = up ? half - (cy + CNT_H + rowsH + clockH + 12) - 6 : (y - 12) - (half + 6);
        paintSquares(gr, g, s, up, up ? cy + CNT_H + rowsH + clockH + 12 : y - 12, room);
      }
      gr.dispose();
    }
    /** One side's square track: the board game's Infantry in Square Track (the rule book's art, tools/make_square_track.py)
     *  turned on its side, one slot a row in a single column centred in the column, each slot one card's length wide with a
     *  small margin (Mark, 6 Dec 2026: "one column centre and reduce to fit one card length with a very small margin and
     *  please use the games square track art ... colour adjusted for lead army on each side"); square 1 next to the
     *  commander, at most four rows (six in Epic and Grand Battles), fitted to {@code room}. A free slot holds its numbered
     *  marker on the slot's marker place; a slot in use holds the Command card lying face down on it, the slot's number
     *  left showing. The slot's rectangle is its click and hover place. */
    void paintSquares(Graphics2D gr, Game g, Side s, boolean down, int edge, int room) {
      Card[] tr = g.squareTrack(s); if (tr.length == 0 || room < 20) return;
      int rows = Math.min(tr.length, g.scenario.cols >= 20 ? 6 : 4);
      Nation nat = g.scenario.sideNation.get(s);
      int gap = 3, len = W - 6 - 8, ht = (int) Math.round(len * SLOT_SHORT / SLOT_LONG);   // a slot on its side
      if (rows * (ht + gap) + gap > room) { ht = Math.max(16, (room - gap) / rows - gap); len = (int) Math.round(ht * SLOT_LONG / SLOT_SHORT); }
      int x0 = 6 + (W - 6 - len) / 2;
      int top = down ? edge : edge - rows * (ht + gap) - gap;
      // the track's board behind the slots, in the army's colour
      gr.setColor(trackBlue(nat)); gr.fillRoundRect(x0 - 3, top, len + 6, rows * (ht + gap) + gap, 6, 6);
      int next = squareOffered(g, s) ? nextFreeSlot(g, s) : -1;
      BufferedImage cb = CardFaces.back();
      List<Rectangle> rs = new ArrayList<>();
      for (int i = 0; i < rows; i++) {
        int yy = down ? top + gap + i * (ht + gap) : top + gap + (rows - 1 - i) * (ht + gap);
        Rectangle r = new Rectangle(x0, yy, len, ht); rs.add(r);
        BufferedImage slot = trackSlot(nat, i + 1);
        if (slot != null) gr.drawImage(slot, r.x, r.y, r.width, r.height, null);
        else { gr.setColor(new Color(0xdfe3ef)); gr.fillRoundRect(r.x, r.y, r.width, r.height, 5, 5); }
        if (tr[i] != null && cb != null) {   // the Command card under the square, face down: a card covers its whole slot (the
          // track's slots are the cards' size, 377 x 528 against 62 x 87), so it fills it, lying along the track; in Grand
          // Battles a Commander in Chief's card lies across it, upright within the slot (Mark, 6 Dec 2026: "for grand battles,
          // a cic card is placed 90 degrees to the track but within its slot"; "the card fills the top band of the slot too")
          Graphics2D gc = (Graphics2D) gr.create(); gc.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
          if ("CIC".equals(g.squareOwner(s, i)) && (g.grandBattle() || g.twoBoardsFour())) {
            int ch = ht - 2, cw2 = ch * HandBar.CW0 / HandBar.CH0;
            gc.drawImage(cb, r.x + (len - cw2) / 2, r.y + 1, cw2, ch, null);
          } else { gc.translate(r.x, r.y + ht); gc.rotate(-Math.PI / 2); gc.drawImage(cb, 0, 0, ht, len, null); }
          gc.dispose();
        }
        if (freeSlot(g, s, i) && !(dragSide == s && dragSlot == i && dragAt != null)) {
          // the marker on the slot's dashed marker place, turned a quarter anticlockwise with the track and scaled to that
          // outline (Mark, 6 Dec 2026: "Square counters orientate anticlockwise 1 turn. And scale to the outline square")
          BufferedImage sq = BoardCanvas.squareMarker(nat, i + 1);
          if (sq != null) {
            double mx = r.x + len * 0.500, my = r.y + ht * 0.652, mw = len * 0.186, mh = ht * 0.263, z = Math.min(mw, mh);
            Graphics2D gm = (Graphics2D) gr.create(); gm.translate(mx + (mw - z) / 2, my + (mh + z) / 2); gm.rotate(-Math.PI / 2);
            gm.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            gm.drawImage(sq, 0, 0, (int) Math.round(z), (int) Math.round(z), null); gm.dispose();
          }
        }
        if (i == next) {   // the marker the next square takes, offered now: the slot ringed in gold
          gr.setColor(GOLD); gr.setStroke(new BasicStroke(2.5f)); gr.drawRoundRect(r.x - 2, r.y - 2, r.width + 3, r.height + 3, 7, 7);
        }
      }
      slotSpots.put(s, rs);
    }
    /** The rule book slot's long and short sides (377 × 528 px as cut). */
    static final double SLOT_LONG = 528, SLOT_SHORT = 377;
    final Map<String, BufferedImage> slots = new HashMap<>();
    /** The track's blue (the rule book's French track), or the army's colour for the others. */
    Color trackBlue(Nation n) { return n == Nation.FRENCH || n == null ? new Color(1, 76, 143) : BoardCanvas.nationColor(n); }
    /** Slot n of the track, on its side (its header to the left), its blue in the army's colour; null without the art. */
    BufferedImage trackSlot(Nation n, int k) {
      return slots.computeIfAbsent((n == null ? "-" : n.name()) + k, key -> {
        BufferedImage src = Art.get("sqtrack_slot_" + Math.max(1, Math.min(6, k)) + ".png"); if (src == null) return null;
        int w = src.getWidth(), h = src.getHeight();
        BufferedImage o = new BufferedImage(h, w, BufferedImage.TYPE_INT_ARGB);
        Color to = trackBlue(n); boolean tint = n != Nation.FRENCH && n != null;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
          int argb = src.getRGB(x, y), r = (argb >> 16) & 255, gg = (argb >> 8) & 255, b = argb & 255;
          if (tint && b > r + 60 && b > gg + 30) {   // the board's blue (and the marker place's): the army's colour, same shade
            double f = Math.min(1.6, (r + gg + b) / (1.0 + 76 + 143 + 1));
            argb = 0xff000000 | (Math.min(255, (int) (to.getRed() * f)) << 16) | (Math.min(255, (int) (to.getGreen() * f)) << 8) | Math.min(255, (int) (to.getBlue() * f));
          }
          o.setRGB(y, w - 1 - x, argb);   // turned a quarter left: the header runs up the left side
        }
        return o;
      });
    }
    /** The marker being dragged, drawn over the battlefield (GamePanel.paintChildren). */
    void paintDrag(Graphics2D g2) {
      Game g = c.game(); if (g == null || dragSide == null || dragAt == null) return;
      BufferedImage sq = BoardCanvas.squareMarker(g.scenario.sideNation.get(dragSide), dragSlot + 1); if (sq == null) return;
      int z = (int) Math.round(Math.max(28, board.R * 0.9));
      g2.setColor(new Color(0, 0, 0, 90)); g2.fillRoundRect(dragAt.x - z / 2 + 3, dragAt.y - z / 2 + 3, z, z, 6, 6);
      g2.drawImage(sq, dragAt.x - z / 2, dragAt.y - z / 2, z, z, null);
    }
    void smallCounter(Graphics2D gr, int x, int y, Color bg, String n) {
      gr.setColor(bg); gr.fillRoundRect(x, y, ROW_W, ROW_H, 5, 5); gr.setColor(new Color(255, 204, 51)); gr.drawRoundRect(x, y, ROW_W, ROW_H, 5, 5);
      gr.setFont(new Font("Dialog", Font.BOLD, 12)); FontMetrics fm = gr.getFontMetrics(); gr.drawString(n, x + (ROW_W - fm.stringWidth(n)) / 2, y + ROW_H - 4);
    }
    void counter(Graphics2D gr, int x, int y, Color bg, String n) {
      gr.setColor(bg); gr.fillRoundRect(x, y, CNT_W, CNT_H, 6, 6); gr.setColor(new Color(255, 204, 51)); gr.drawRoundRect(x, y, CNT_W, CNT_H, 6, 6);
      FontMetrics fm = gr.getFontMetrics(); gr.drawString(n, x + (CNT_W - fm.stringWidth(n)) / 2, y + 17);
    }
  }
  final class StatusBar extends JComponent {
    static final int H = 50;
    Game g; Side s; boolean compact;
    /** The banner count flashing (gold for a gain, red for a loss) since this time; 0 when not. */
    long flashStart; boolean flashGain;
    static final int FLASH_MS = 1300;
    /** The banner count's gold (the videos' design sheet, #FFE18C). */
    final Color BANNER_GOLD = new Color(0xffe18c);
    final javax.swing.Timer flashTimer = new javax.swing.Timer(40, e -> { if (Clock.now() - flashStart > FLASH_MS) { flashStart = 0; ((javax.swing.Timer) e.getSource()).stop(); } repaint(); });
    void flash(boolean gain) { flashGain = gain; flashStart = Clock.now(); flashTimer.start(); repaint(); }
    /** The game-end "+n" (banners gained at the start of the turn that ended the game, Mark, 19 Nov 2026): white on red,
     *  flashing when it first shows. */
    long endFlashStart; boolean endFlashSeen;
    static final int END_FLASH_MS = 2400;
    final javax.swing.Timer endFlashTimer = new javax.swing.Timer(40, e -> { if (Clock.now() - endFlashStart > END_FLASH_MS) { endFlashStart = 0; ((javax.swing.Timer) e.getSource()).stop(); } repaint(); });
    /** Laid out right to left (portrait at the right edge); the square track and banners still read Sq1, Sq2 … left to right. */
    boolean mirror; int commanderX;
    /** Hover text by region (Mark, 9 Nov 2026: say just what is under the mouse, briefly), filled as the bar paints. */
    final List<Rectangle> tipAt = new ArrayList<>(); final List<String> tipText = new ArrayList<>();
    Rectangle vbArea = new Rectangle();
    void tip(Rectangle r, String t) { tipAt.add(r); tipText.add(t); }
    /** The objective icons on the bar and their hexes, lit on the battlefield while pointed at. */
    final List<Rectangle> objAt = new ArrayList<>(); final List<List<Hex>> objHexes = new ArrayList<>();
    void lightObjective(Point p) {
      List<Hex> hx = null;
      if (p != null) for (int i = objAt.size() - 1; i >= 0; i--) if (objAt.get(i).contains(p)) { hx = objHexes.get(i); break; }
      board.lightObjective(hx, s);
    }
    @Override public String getToolTipText(MouseEvent e) {   // the smallest area under the pointer: an item's own hover wins over the bar's
      int best = -1; long area = Long.MAX_VALUE;
      for (int i = tipAt.size() - 1; i >= 0; i--) { Rectangle r = tipAt.get(i); if (r.contains(e.getPoint()) && (long) r.width * r.height < area) { best = i; area = (long) r.width * r.height; } }
      return best < 0 ? null : Tip.wrap("<html>" + tipText.get(best) + "</html>");
    }
    StatusBar() {
      setPreferredSize(new Dimension(400, H));
      MouseAdapter m = new MouseAdapter() {
        @Override public void mouseMoved(MouseEvent e) {
          lightObjective(e.getPoint());
          // only the owner may look at square cards, and always may, whatever "Hover: enlarged cards" says (Mark, P406
          // Halle, 4 Dec 2026: "Always show own squared cards for mouseover, regardless of zoom setting")
          if (g == null || !c.canAct(s)) { Magnifier.hide(); return; }
          Card[] tr = g.squareTrack(s);
          for (int i = 0; i < tr.length; i++) if (tr[i] != null && squareSlotRect(i).contains(e.getPoint()) && maySeeSquareCard(g, s, i)) {
            BufferedImage im = CardFaces.image(tr[i]); if (im == null) return;
            Point p = new Point(squareSlotRect(i).x, 0); SwingUtilities.convertPointToScreen(p, StatusBar.this);
            Magnifier.show(StatusBar.this, "sq" + s + i + tr[i], Magnifier.card(im, 300), new Point(p.x - 120, p.y + getHeight()));
            return;
          }
          Magnifier.hide();
        }
        int dismiss = -1;   // hover text stays while the mouse is on the bar, long enough to read (restored on leaving)
        @Override public void mouseEntered(MouseEvent e) { ToolTipManager tm = ToolTipManager.sharedInstance(); if (dismiss < 0) dismiss = tm.getDismissDelay(); tm.setDismissDelay(Math.max(dismiss, 20000)); }
        @Override public void mouseExited(MouseEvent e) { lightObjective(null); Magnifier.hide(); if (dismiss >= 0) { ToolTipManager.sharedInstance().setDismissDelay(dismiss); dismiss = -1; } }
        @Override public void mousePressed(MouseEvent e) {
          if (g != null && vbArea.contains(e.getPoint())) { BannerTrack.toggle(StatusBar.this, GamePanel.this, s); return; }   // the banner track (Mark, 9 Nov 2026)
          if (g != null && clockArea != null && clockArea.contains(e.getPoint()) && c.clockText(s) != null) { c.toggleClocks(); repaintBars(); return; }   // Pause / Resume (standards "Player clocks")
          if (g == null || (mirror ? e.getX() < commanderX : e.getX() >= squareX - 12)) return;   // the commander: show (or stop showing) this side's hand
          if (!c.canAct(s)) return;   // another player's hand is not shown (Mark, 9 Nov 2026): only its count, on the bar
          if (handWin.coreWin() && handWin.core != null && handWin.core.away()) {   // the hand's window closed or minimised: the icon brings it back (Mark, 1 Jan 2027, 11:12)
            pinnedHand = s; pinnedTurn = g.turnNumber(); handWin.open(); repaintHands(); placeHands(); return;
          }
          if (pinnedHand == s) pinnedHand = null; else { pinnedHand = s; pinnedTurn = g.turnNumber(); }
          repaintHands(); placeHands();
        }
      };
      addMouseMotionListener(m); addMouseListener(m);
      setToolTipText("");
    }
    int squareX = 380;
    /** Its status line is shown under the bar, in the band (offInfo): the bar shows the name only. */
    boolean subBelow;
    /** The bar's name, longest first: "Side — Commander", the commander, the first of several commanders, the side. */
    List<String> shortNames(Game g) {
      List<String> l = new ArrayList<>(); l.add(nameOf(g));
      String cmd = g.commander(s);
      if (cmd != null && !cmd.trim().isEmpty()) {
        cmd = cmd.trim(); l.add(cmd);
        String first = cmd.split("\\s+and\\s+|\\s*,\\s*|\\s*/\\s*|\\s+\\(")[0].trim();
        if (!first.isEmpty() && !first.equals(cmd)) l.add(first);
        String[] w = first.split("\\s+"); if (w.length > 1) l.add(w[w.length - 1]);
      }
      l.add(I18n.side(g, s));
      return l;
    }
    String nameOf(Game g) { String cmd = g.commander(s); return I18n.side(g, s) + (cmd != null && !cmd.trim().isEmpty() ? " — " + cmd : ""); }
    /** The one short status: "to play — Command card" or "waiting" (#354: the counts are icons beside it). */
    String statusOf(Game g) {
      boolean active = g.active() == s && g.phase() != Game.Phase.OVER;
      return active ? I18n.t("ui.panel.toPlay", phaseText(g)) : g.sideName(s) == null ? "" : I18n.t("ui.panel.waiting");
    }
    /** The player's name, then the status; the name goes first when there is no room (#354). */
    String subOf(Game g) { String pl = c.playerName(s), st = clocked(statusOf(g)); return pl != null && !pl.isEmpty() ? (st.isEmpty() ? pl : pl + " · " + st) : st; }
    /** The side's thinking time first (online games: standards "Player clocks"), then the status. */
    String clocked(String st) {
      String k = c.clockText(s); if (k == null) return st;
      String kt = c.clocksPaused() ? I18n.t("ui.clock.paused", k) : k;
      return st.isEmpty() ? kt : kt + " · " + st;
    }
    /** The clock's hover: what it is, and how to pause it (or who paused it). */
    String clockTip() {
      String k = c.clockText(s); if (k == null) return null;
      return c.clocksPaused() ? I18n.t("ui.clock.tipPaused", k, c.clocksPausedBy() == null ? "" : c.clocksPausedBy()) : I18n.t("ui.clock.tip", k);
    }
    /** Where the bar's status line is drawn (a click there pauses or starts the clocks), or null. */
    Rectangle clockArea;
    /** Everything in words, for the bar's hover. */
    String wordsOf(Game g) {
      StringBuilder b = new StringBuilder(esc(subOf(g)));
      for (Count k : counts(opening(g), s)) b.append("<br>").append(esc(k.words));
      String ct = clockTip(); if (ct != null) b.append("<br>").append(esc(ct));
      return b.toString();
    }
    /** CCN 5.2 (Rolica playtest, 22 Nov 2026, [t4.1.154]): no "Victory Banners" or "Squares" headings; the track and the
     *  banner count take the bar's full height, wider in proportion, the card slots a card's shape. */
    boolean tall() { return !extras; }
    int sqStep() { return tall() ? 33 : compact ? 19 : 26; }
    Rectangle squareSlotRect(int i) { return tall() ? new Rectangle(squareX + i * sqStep(), 3, 30, H - 6) : compact ? new Rectangle(squareX + i * 19, 19, 16, 24) : new Rectangle(squareX + i * 26, 16, 22, 30); }
    void set(Game g, Side s) { this.g = g; this.s = s; repaint(); }
    @Override protected void paintComponent(Graphics g0) {
      if (g == null || c.game() == null) return;   // the game has been closed: nothing to show
      Graphics2D gr = (Graphics2D) g0.create();
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      tipAt.clear(); tipText.clear(); objAt.clear(); objHexes.clear();
      Color sc = BoardCanvas.forText(board.sideColor(s));   // white text on it
      boolean active = g.active() == s && g.phase() != Game.Phase.OVER;
      gr.setPaint(new GradientPaint(0, 0, compact ? sc.darker().darker() : sc.darker(), 0, getHeight(), compact ? sc.darker() : sc));
      gr.fillRect(0, 0, getWidth(), getHeight());
      if (!compact && active) { gr.setColor(GOLD); gr.setStroke(new BasicStroke(3f)); gr.drawRect(1, 1, getWidth() - 3, getHeight() - 3); }
      gr.setColor(new Color(0, 0, 0, 90)); gr.drawLine(getWidth() - 1, 0, getWidth() - 1, getHeight());
      boolean french = g.scenario.sideNation.get(s) == Nation.FRENCH;
      String pn = ViewOptions.on(ViewOptions.Opt.HISTORICAL_PORTRAITS) && g.scenario.historical.containsKey(s) ? g.scenario.historical.get(s) : g.scenario.portrait.get(s);
      BufferedImage por = pn != null ? Art.get(pn) : null;
      // no portrait of this commander: the side's Leader block picture, close on the officer's upper body (Mark, 11 Nov
      // 2026); a side of several armies shows the army of its commander in chief (the scenario's lead nation); the side's
      // flag(s) only if there is no Leader picture
      if (por == null) por = commanderPortrait(g.commander(s), g.scenario.sideNation.get(s));
      if (por == null) por = leaderPortrait(g.scenario.sideNation.get(s));
      if (por == null) por = sideFlags(g, s);
      int pw = compact ? 28 : 34, ph = compact ? 36 : 43;
      // the computer opponent's avatar (Mark, 17 Nov 2026), beside the portrait at the bar's edge, never over it (Mark, 19 Nov
      // 2026: "Bernabot's icon is overlaying the historical commander icon ... perhaps just the name if the 'player' icon
      // won't fit"): on a narrow bar it is left out (the player's name is on the bar and in its hover)
      BufferedImage av = c.avatar(s);
      int avD = compact ? 24 : 30, avW = av != null && getWidth() >= (compact ? 320 : 380) ? avD + 6 : 0;
      int x = mirror ? getWidth() - 8 - avW - pw : 8 + avW;
      if (avW > 0) { int ax = mirror ? getWidth() - 8 - avD : 8; gr.drawImage(av, ax, (H - avD) / 2, avD, avD, null); }
      if (por != null) { int py = (H - ph) / 2; gr.drawImage(por, x, py, pw, ph, null); gr.setColor(new Color(255, 230, 160)); gr.drawRect(x, py, pw, ph); }
      int textEdge = por == null ? (mirror ? getWidth() - 8 : 8) : mirror ? x - 9 : x + pw + 9;   // where the name starts (or, mirrored, ends)
      Font nameF = new Font("Serif", Font.BOLD, compact ? 14 : 18), subF = new Font("SansSerif", Font.PLAIN, compact ? 10 : 12);
      String name = nameOf(g), sub = subOf(g);
      List<Count> counts = counts(opening(g), s);
      // the markers need their room; the name gives way (shrinks, then is cut with "…", full text on hover)
      Card[] tr = g.squareTrack(s);
      int sqStep = sqStep(), need = g.bannersNeeded(s), have = Math.max(0, g.banners(s) - heldBanners(s));   // TC01: per side (SCEN_1118); a change counts once its cause has been shown
      int markers = tr.length * sqStep + 16 + (tall() ? 110 : compact ? 70 : 96) + 12;   // the squares, then the banner count
      int nameMax = Math.max(60, (mirror ? textEdge : getWidth() - textEdge) - markers);
      if (subBelow) { int cwb = countsWidth(gr, counts, compact); if (cwb > 0) nameMax = Math.max(60, nameMax - cwb - 10); }   // the counts beside the name
      gr.setColor(Color.WHITE);
      // the name shrinks; if it still does not fit, it gives way without a "…" (#354): the commander alone, then the
      // first of several commanders, then the side; the whole name is in the hover
      float minName = compact ? 11 : 13;
      String fitted = name;
      for (String cand : shortNames(g)) { fitted = cand; if (gr.getFontMetrics(nameF.deriveFont(minName)).stringWidth(cand) <= nameMax) break; }
      Font nf = fit(gr, nameF, fitted, nameMax, minName);
      gr.setFont(nf); String shown = clip(gr, fitted, nameMax);
      // the sub line (#354): the status, then the hands and counters as icons with their counts; never cut with "…":
      // the player's name gives way first, then the type shrinks
      int iconsW = countsWidth(gr, counts, compact);
      int subRoom = Math.max(30, nameMax - (iconsW > 0 ? iconsW + 8 : 0));
      gr.setFont(subF);
      if (gr.getFontMetrics().stringWidth(sub) > subRoom) sub = clocked(statusOf(g));
      // every commander's hands (Grand Battles) leave no room beside them: the hands keep the line, the status is in the
      // bar's hover (and the gold edge says whose turn it is)
      if (iconsW > 0 && subRoom < 90 && counts.stream().anyMatch(k -> k.seat != null)) sub = "";
      subF = fit(gr, subF, sub, subRoom, compact ? 8 : 9);
      // still too wide at the smallest type: onto two lines under a smaller name, never cut (core "Wrap, never truncate")
      List<String> subLines = TextFit.lines(gr.getFontMetrics(subF), sub, subRoom);
      if (subLines.size() > 1 && !subBelow) { nf = nf.deriveFont(Math.min(nf.getSize2D(), compact ? 11f : 13f)); gr.setFont(nf); shown = clip(gr, fitted, nameMax); }
      String subShown = sub;
      int nw = gr.getFontMetrics(nf).stringWidth(shown), sw = TextFit.widest(gr.getFontMetrics(subF), sub, subRoom);
      if (subBelow) { subShown = ""; sw = 0; }
      // the hands and counters stay on the bar when its status goes below it (Mark, 16 Nov 2026, Corunna [t5.4.175]: the
      // opponent's card counts were in the band, under the bar, and went when the band was needed for buttons): beside the name
      int subW = subBelow ? 0 : sw + (iconsW > 0 ? (sw > 0 ? 8 : 0) + iconsW : 0), textW = Math.max(nw, subW) + (subBelow && iconsW > 0 ? 10 + iconsW : 0);
      int subLh = gr.getFontMetrics(subF).getHeight(), extra = subBelow ? 0 : (subLines.size() - 1) * subLh;
      gr.setFont(nf); gr.setColor(Color.WHITE); int nameY = subBelow ? (getHeight() + gr.getFontMetrics().getAscent()) / 2 - 3 : Math.max(gr.getFontMetrics().getAscent() + 1, (compact ? 22 : 24) - extra);
      gr.drawString(shown, mirror ? textEdge - nw : textEdge, nameY);
      if (subBelow && iconsW > 0) paintCounts(gr, counts, mirror ? textEdge - nw - 10 - iconsW : textEdge + nw + 10, nameY, compact, this::tip);
      commanderX = mirror ? textEdge - textW - 6 : textEdge + textW;
      tip(mirror ? new Rectangle(commanderX, 0, getWidth() - commanderX, getHeight()) : new Rectangle(0, 0, commanderX + 6, getHeight()),
          "<b>" + esc(name) + "</b><br>" + wordsOf(g) + "<br><i>" + I18n.t("ui.panel.clickCommander") + "</i>");
      if (!subBelow) {
        int baseY = Math.min(compact ? 38 : 42, nameY + gr.getFontMetrics(nf).getDescent() + gr.getFontMetrics(subF).getAscent() + 1), left = mirror ? textEdge - subW : textEdge;
        gr.setFont(subF); gr.setColor(new Color(255, 255, 255, 210)); if (mirror) TextFit.draw(gr, subShown, left + sw - subRoom, baseY, subRoom, 1); else TextFit.draw(gr, subShown, left, baseY, subRoom, -1);
        { FontMetrics sfm = gr.getFontMetrics(subF); clockArea = c.clockText(s) == null ? null : new Rectangle(left - 2, baseY - sfm.getAscent() - 2, sw + 4, subLines.size() * subLh + 4); }
        if (subLines.size() * subLh + baseY - gr.getFontMetrics(subF).getAscent() > getHeight() + 1) TextFit.cut("status bar", sub);
        if (iconsW > 0) paintCounts(gr, counts, left + sw + (sw > 0 ? 8 : 0), baseY + extra, compact, this::tip);
      }
      int gap = compact ? 14 : 20, trackW = tr.length == 0 ? 0 : (tr.length - 1) * sqStep + squareSlotRect(0).width;
      squareX = mirror ? textEdge - textW - gap - trackW : textEdge + textW + gap;
      // square track: like the physical track, a free slot holds its numbered square marker; when a unit forms square the
      // marker goes to the unit and that slot holds the face-down Command card, so marker n always matches card slot n
      Font lab = new Font("SansSerif", Font.BOLD, compact ? 9 : 10);
      gr.setFont(lab); gr.setColor(Color.WHITE);
      if (!tall()) gr.drawString(I18n.t("ui.panel.squares"), squareX, compact ? 15 : 12);
      BufferedImage cb = CardFaces.back();
      boolean own = c.canAct(s);   // 5.2: the player's own square cards face up to him (the other side's stay face down)
      for (int i = 0; i < tr.length; i++) {
        Rectangle r = squareSlotRect(i);
        gr.setColor(new Color(255, 255, 255, 60)); gr.setStroke(new BasicStroke(1f)); gr.drawRect(r.x, r.y, r.width, r.height);
        if (tr[i] != null) { BufferedImage face = tall() && own ? CardFaces.image(tr[i]) : null; if (face == null) face = cb; if (face != null) gr.drawImage(face, r.x + 1, r.y + 1, r.width - 2, r.height - 2, null); }
        else { BufferedImage sq = BoardCanvas.squareMarker(g.scenario.sideNation.get(s), i + 1); int z = r.width - 3; if (sq != null) gr.drawImage(sq, r.x + 2, r.y + (r.height - z) / 2, z, z, null); }
      }
      // Victory Banners as a count (Mark, 5 Nov 2026: room for the rest of the bar): one banner, the banners won large,
      // "of N" beside it
      int bgap = compact ? 10 : 16;
      BufferedImage vb = BoardCanvas.vbImage(g, s);
      int iw = tall() ? 38 : compact ? 17 : 24, ih = tall() ? 36 : compact ? 16 : 22, by = tall() ? (H - 36) / 2 : compact ? 21 : 19;
      Font bigF = new Font("SansSerif", Font.BOLD, tall() ? 30 : compact ? 16 : 21), ofF = new Font("SansSerif", Font.PLAIN, tall() ? 15 : compact ? 10 : 12);
      String num = String.valueOf(have), of = I18n.t("ui.panel.vbOf", need);
      int numW = gr.getFontMetrics(bigF).stringWidth(num), ofW = gr.getFontMetrics(ofF).stringWidth(of);
      int countW = iw + 5 + numW + 4 + ofW;
      String title = I18n.t("ui.panel.vbTitle");
      // on a narrow bar the heading fits the room left before the bar's edge: smaller type, then left out (#ccnue, Allan,
      // 23 Dec 2026: "VICTORY BANN" was cut at the edge on a Windows laptop, and the count's panel ran into the other side's bar)
      int edgeRoom = mirror ? squareX - bgap - 4 : getWidth() - 4 - (squareX + tr.length * sqStep + bgap);
      Font titleF = lab;
      while (gr.getFontMetrics(titleF).stringWidth(title) > Math.max(countW, edgeRoom) && titleF.getSize2D() > 7.5f) titleF = titleF.deriveFont(titleF.getSize2D() - 0.5f);
      boolean showTitle = !compact && !tall() && gr.getFontMetrics(titleF).stringWidth(title) <= Math.max(countW, edgeRoom);
      int titleW = gr.getFontMetrics(titleF).stringWidth(title), blockW = Math.max(countW, showTitle ? titleW : 0);
      int bx = mirror ? squareX - bgap - blockW : squareX + tr.length * sqStep + bgap;
      if (showTitle) { gr.setFont(titleF); gr.setColor(Color.WHITE); gr.drawString(title, mirror ? bx + blockW - titleW : bx, 12); }
      int cx = mirror ? bx + blockW - countW : bx, base = by + ih - 3;
      if (tr.length > 0) tip(new Rectangle(squareX - 2, 0, trackW + 4, getHeight()), I18n.t("ui.panel.squaresTip"));
      vbArea = new Rectangle(bx - 4, 0, blockW + 8, getHeight());
      tip(vbArea, I18n.t("ui.panel.victoryBanners", have, need) + " — " + I18n.t("ui.track.click"));
      // the objectives (the replay videos' victory block, Mark, 5 Nov 2026): an icon per objective the side can score
      // (its terrain on a hex in the side's colour while it scores, grey when not; a dashed gold ring; an hourglass for a
      // temporary banner; the hexes that can score), the banners it gives now beside it, then "+N" for banners due at the
      // start of the side's turn; when they don't all fit, the scoring ones; every objective on hover
      StringBuilder objTip = new StringBuilder();
      {
        Map<List<Hex>, List<Scenario.Objective>> groups = new LinkedHashMap<>();
        for (Scenario.Objective o : g.scenario.objectives) if (o.forSide(s)) groups.computeIfAbsent(o.hexes, k -> new ArrayList<>()).add(o);
        int isz = compact ? 20 : 27, oy = compact ? 18 : 16;
        Font cntF = new Font("SansSerif", Font.BOLD, compact ? 13 : 17);
        List<Object[]> items = new ArrayList<>();   // {hexes, objectives, count, scoring, live, win}
        for (Map.Entry<List<Hex>, List<Scenario.Objective>> e : groups.entrySet()) {
          int n = 0; boolean live = true, win = false, scoring = false;
          for (Scenario.Objective o : e.getValue()) { live &= g.objectiveLive(o); if (o.win) win = true; int v = g.objectiveNow(o, s); if (v > 0) scoring = true; if (!o.win) n += v; }
          if (win && n == 0) n = g.unitsOn(s, e.getKey());
          items.add(new Object[] { e.getKey(), e.getValue(), n, scoring, live, win });
          String place = board.hoverPlace(e.getKey().get(0));
          Scenario.Objective o0 = e.getValue().get(0);
          objTip.append("<br>").append(place != null ? "<b>" + place + "</b>: " : "")
            .append(I18n.t("ui.aid.objective." + o0.kind, o0.side == null ? I18n.t("ui.aid.eitherSide") : I18n.side(g, o0.side), I18n.worth(g, o0), o0.need, o0.hexes.size()))
            .append(win ? "" : " — " + I18n.t("ui.panel.objNow", n));
        }
        int due = g.bannersDue(s), atEnd = g.bannersAtEnd(s);
        if (atEnd > 0 && !endFlashSeen) { endFlashSeen = true; endFlashStart = Clock.now(); endFlashTimer.start(); }
        if (atEnd == 0) endFlashSeen = false;
        // banners won at the start of the turn that ended the game are in the count already: no "+N" beside it (Mark, Rolica v
        // Bernabot, 1 Dec 2026 [t23.1.340]: "The +1 icon in the British HUD should have consolidated into the actual objective
        // banner count"); the count flashes as for any banner gained
        String chip = atEnd == 0 && due > 0 ? "+" + due : null;
        Font chipF = new Font("SansSerif", Font.BOLD, compact ? 12 : 15);
        int chipW = chip == null ? 0 : gr.getFontMetrics(chipF).stringWidth(chip) + 12;
        int ox0 = mirror ? cx - 14 : cx + countW + 14, room = mirror ? ox0 - 8 : getWidth() - 8 - ox0;
        room -= chipW + (chip == null ? 0 : 8);
        java.util.function.ToIntFunction<Object[]> w = it -> isz + 3 + gr.getFontMetrics(cntF).stringWidth(String.valueOf(it[2])) + 7;
        int total = 0; for (Object[] it : items) total += w.applyAsInt(it);
        if (total > room) {   // not all fit: the scoring ones first, then the others while there is room, in scenario order (core ObjectiveIcons.fit)
          items = ccue.ui.ObjectiveIcons.fit(items, w, it -> (Boolean) it[3], room);
          total = 0; for (Object[] it : items) total += w.applyAsInt(it);
        }
        int ox = mirror ? ox0 - total - (chip == null ? 0 : chipW + 8) : ox0;
        // the victory block on a dark panel, as in the videos (#101216 at 88%), so the side-coloured hexes stand out
        int px0 = mirror ? (total == 0 && chip == null ? cx - 15 : ox - 7) : cx - 7, px1 = mirror ? cx + countW + 7 : ox0 + total + (chip == null ? 0 : chipW + 8) + 1;
        px0 = Math.max(px0, 2); px1 = Math.min(px1, getWidth() - 3);   // the panel stays inside this side's bar
        int py0 = compact ? 15 : 14, py1 = getHeight() - (compact ? 3 : 6);
        Graphics2D pg = (Graphics2D) gr.create(); pg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        pg.setColor(new Color(16, 18, 22, 225)); pg.fillRoundRect(px0, py0, px1 - px0, py1 - py0, 12, 12);
        pg.setColor(new Color(220, 185, 80, 120)); pg.setStroke(new BasicStroke(1.2f)); pg.drawRoundRect(px0, py0, px1 - px0, py1 - py0, 12, 12);
        pg.dispose();
        float fl = 0f;   // the flash: three pulses of a glow behind the banner and its number
        if (flashStart > 0) { double t = (Clock.now() - flashStart) / (double) FLASH_MS; if (t < 1) fl = (float) (0.5 * (1 - Math.cos(2 * Math.PI * 3 * t)) * (1 - 0.35 * t)); }
        if (fl > 0) {
          Color fc = flashGain ? new Color(255, 214, 80) : new Color(230, 70, 60);
          Graphics2D fg = (Graphics2D) gr.create(); fg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
          for (int k = 3; k >= 1; k--) { fg.setColor(new Color(fc.getRed(), fc.getGreen(), fc.getBlue(), (int) (fl * 70 / k))); fg.fillRoundRect(cx - 3 - 2 * k, by - 3 - 2 * k, iw + 5 + numW + 6 + 4 * k, ih + 6 + 4 * k, 10, 10); }
          fg.dispose();
        }
        if (vb != null) gr.drawImage(vb, cx, by, iw, ih, null);
        gr.setFont(bigF); gr.setColor(fl > 0 ? blend(BANNER_GOLD, flashGain ? new Color(255, 214, 80) : new Color(255, 120, 110), fl) : BANNER_GOLD); gr.drawString(num, cx + iw + 5, base + (compact ? 1 : 2));
        gr.setFont(ofF); gr.setColor(new Color(255, 255, 255, 215)); gr.drawString(of, cx + iw + 5 + numW + 4, base);
        for (Object[] it : items) {
          @SuppressWarnings("unchecked") List<Hex> hx = (List<Hex>) it[0]; @SuppressWarnings("unchecked") List<Scenario.Objective> os = (List<Scenario.Objective>) it[1];
          boolean scoring = (Boolean) it[3], live = (Boolean) it[4], win = (Boolean) it[5]; int n = (Integer) it[2];
          boolean temp = false; for (Scenario.Objective o : os) if (!o.permanent) temp = true;
          Scenario.Objective o0 = os.get(0);
          boolean onlyWin = true; for (Scenario.Objective o : os) if (!o.win) { onlyWin = false; o0 = o; }
          String tag = ccue.ui.ObjectiveIcons.tag(onlyWin, Game.perHexObjective(o0), o0.kind.equals("group") && o0.need == hx.size(), hx.size());
          ObjIcon.paint(gr, ox, oy, isz, board.objectiveTile(hx.get(0)), scoring ? board.sideColor(s) : new Color(120, 120, 120), temp, tag, live ? 1f : 0.45f);
          objAt.add(new Rectangle(ox - 2, 0, w.applyAsInt(it), getHeight())); objHexes.add(hx);
          { String place = board.hoverPlace(hx.get(0));   // one short line: where it is and what it gives now
            tip(new Rectangle(ox - 2, 0, w.applyAsInt(it), getHeight()), ccue.ui.ObjectiveIcons.tip(place != null ? esc(place) : null, win, temp, n, k -> I18n.t(k), k -> I18n.t("ui.panel.objNow", k))); }
          gr.setFont(cntF);
          gr.setColor(scoring ? ObjIcon.tint(board.sideColor(s)) : new Color(0xc8c8c8));
          gr.drawString(String.valueOf(n), ox + isz + 3, oy + isz / 2 + gr.getFontMetrics().getAscent() / 2 - 2);
          ox += w.applyAsInt(it);
        }
        if (chip != null) {
          int ch = compact ? 18 : 24, cy = oy + (isz - ch) / 2;
          float ef = 0f;   // the game-end chip's flash: four pulses of a red glow
          if (atEnd > 0 && endFlashStart > 0) { double t = (Clock.now() - endFlashStart) / (double) END_FLASH_MS; if (t < 1) ef = (float) (0.5 * (1 - Math.cos(2 * Math.PI * 4 * t))); }
          if (ef > 0) {
            Graphics2D fg = (Graphics2D) gr.create(); fg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            for (int k = 3; k >= 1; k--) { fg.setColor(new Color(255, 60, 50, (int) (ef * 90 / k))); fg.fillRoundRect(ox - 2 * k, cy - 2 * k, chipW + 4 * k, ch + 4 * k, 10, 10); }
            fg.dispose();
          }
          gr.setColor(atEnd > 0 ? blend(new Color(0xc8201c), new Color(0xff4a3a), ef) : new Color(0xf0aa28)); gr.fillRoundRect(ox, cy, chipW, ch, 7, 7);
          gr.setFont(chipF); gr.setColor(atEnd > 0 ? Color.WHITE : new Color(0x2a1d0a));
          gr.drawString(chip, ox + 6, cy + (ch + gr.getFontMetrics().getAscent() - gr.getFontMetrics().getDescent()) / 2);
          String chipTip = atEnd > 0 ? I18n.t("ui.panel.objAtEnd", atEnd) : I18n.t("ui.panel.objDue", due);
          objTip.append("<br>").append(chipTip);
          tip(new Rectangle(ox - 2, 0, chipW + 4, getHeight()), chipTip);
        }
      }
      setToolTipText("");   // keeps the tooltip registered; the text comes from getToolTipText(MouseEvent)
      gr.dispose();
    }
    /**
     * A nation's Leader block picture (its sticker, the mounted officer) framed on the officer's head and upper body,
     * at the portrait's shape (34 x 43) and without stretching: from just above his hat, half the figure's height down,
     * centred on his head. Null without the picture.
     */
    BufferedImage leaderPortrait(Nation n) {
      if (n == null) return null;
      return LEADER_PORTRAITS.computeIfAbsent(n, k -> {
        BufferedImage im = Art.get("label_" + BoardCanvas.prefix(k) + "_LDR.png");
        if (im == null) return null;
        int w = im.getWidth(), h = im.getHeight(), y0 = -1;
        for (int y = 0; y < h && y0 < 0; y++) for (int x = 0; x < w; x++) if (dark(im.getRGB(x, y))) { y0 = y; break; }
        if (y0 < 0) return null;
        long sx = 0; int nx = 0;
        for (int y = y0; y < Math.min(h, y0 + 20); y++) for (int x = 0; x < w; x++) if (dark(im.getRGB(x, y))) { sx += x; nx++; }
        double cx = nx == 0 ? w / 2.0 : sx / (double) nx;
        int ch = (int) ((h - y0) * 0.5), cw = (int) Math.round(ch * 34 / 43.0);
        int x0 = (int) Math.max(0, Math.min(w - cw, cx - cw / 2.0)), top = Math.max(0, y0 - 3);
        ch = Math.min(ch, h - top); cw = Math.min(cw, w - x0);
        return im.getSubimage(x0, top, cw, ch);
      });
    }
    /** Darker than the sky and ground of a Leader sticker (the officer and his horse). */
    boolean dark(int rgb) { return ((rgb >>> 24) & 0xff) > 128 && ((rgb >> 16) & 0xff) + ((rgb >> 8) & 0xff) + (rgb & 0xff) < 240; }
    final Map<Nation, BufferedImage> LEADER_PORTRAITS = new EnumMap<>(Nation.class);
    /** The side's flags: its lead nation's, beside the second army's when it has one (Ordal Cross: British and Spanish). */
    BufferedImage sideFlags(Game g, Side s) {
      Map<Nation, Integer> n = new LinkedHashMap<>();
      Nation lead = g.scenario.sideNation.get(s); if (lead != null) n.put(lead, 1000);
      for (Piece p : g.pieces()) if (p.side == s && !p.isLeader() && p.nation != null) n.merge(p.nation, 1, Integer::sum);
      List<Nation> l = new ArrayList<>(n.keySet()); l.sort((a, b) -> n.get(b) - n.get(a));
      if (l.isEmpty()) return Art.get(g.scenario.sideNation.get(s) == Nation.FRENCH ? "portrait_FRENCH.png" : "portrait_ALLIES.png");
      int w = 84, h = 106; BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      Graphics2D t = im.createGraphics(); t.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      t.setColor(new Color(0x2a2a2a)); t.fillRect(0, 0, w, h);
      int k = Math.min(2, l.size());
      for (int i = 0; i < k; i++) {
        BufferedImage f = Art.get("vb_" + l.get(i).name() + ".png"); if (f == null) continue;
        int y0 = i * h / k, hh = h / k;   // one above the other, each filling its share
        double sc = Math.max(w / (double) f.getWidth(), hh / (double) f.getHeight());
        int fw = (int) (f.getWidth() * sc), fh = (int) (f.getHeight() * sc);
        t.setClip(0, y0, w, hh); t.drawImage(f, (w - fw) / 2, y0 + (hh - fh) / 2, fw, fh, null);
      }
      t.dispose(); return im;
    }
    /** Public counts in view (Mark, 9 Nov 2026): Tactician cards, Iron Will, Guerrilla Action and Battalion Mass counters. */
    String esc(String t) { return t == null ? "" : t.replace("&", "&amp;").replace("<", "&lt;"); }
    Color blend(Color a, Color b, float t) { return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t), (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t), (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t)); }
    Font fit(Graphics2D gr, Font f, String t, int w, float min) {
      while (gr.getFontMetrics(f).stringWidth(t) > w && f.getSize2D() > min) f = f.deriveFont(f.getSize2D() - 0.5f);
      return f;
    }
    String clip(Graphics2D gr, String t, int w) {
      FontMetrics fm = gr.getFontMetrics();
      if (fm.stringWidth(t) <= w) return t;
      barClips++; lastClip = t; TextFit.cut("status bar name", t);   // (#354: counted for the bar sweep; at 1440×875 none should be needed)
      while (t.length() > 1 && fm.stringWidth(t + "…") > w) t = t.substring(0, t.length() - 1);
      return t.trim() + "…";
    }
  }
  static String phaseText(Game g) {
    switch (g.phase()) { case CARD: case ORDER: case MOVE: case COMBAT: case END: return I18n.t("ui.panel.phase." + g.phase().name()); default: return ""; }
  }

  // ------------------------------------------------------------------ hand

  final class HandBar extends JComponent {
    /** 0: the column down the left; 1: the row under the battlefield; 2: the row above it; 3, 4: the band's hand and
     *  Courier Rack; 5, 6: the hand and the rack in windows of their own. */
    final int role;
    /** In a hand window: only the Command cards ("CMD"), only the Tactician cards ("TAC"), or all (null). */
    String only;
    static final int ROW_H = 112;
    /** The band's detach button (roles 3 and 4), or null. */
    Rectangle detachRect;
    /** The last strip's places (core HandStrip): for the rendered check and clicks. */
    ccue.ui.HandStrip.Layout strip;
    /** Each Tactician card's "?" as drawn (by the card's index in rects). */
    final Map<Integer, Rectangle> helps = new HashMap<>();
    final List<Rectangle> rects = new ArrayList<>(); final List<Card> cards = new ArrayList<>(); final List<Boolean> onRack = new ArrayList<>();
    /** The Tactician cards shown (null where the entry is a Command card), parallel to {@link #rects}. */
    final List<Tactician> tacs = new ArrayList<>();
    /** The hand position of each Command card shown (-1 for Tactician and Courier Rack cards), parallel to {@link #rects}. */
    final List<Integer> handPos = new ArrayList<>();
    static final int CW0 = 62, CH0 = 87, W = 84;
    /** Card size (Mark/Nick, 3 Nov 2026): the cards grow as the column is widened by its divider, up to the zoomed size
     *  (then hovering no longer zooms them). To revisit for large hands (Command + Tactician) and wider maps. */
    static final int ZOOM_W = 300;
    // the column (role 0): the card fills its width, keeping its shape (Mark: "increased width means height too"), up to
    // the zoom's size, and no taller than lets a full hand (seven cards, each title showing over the one below) and the
    // Tactician strip fit the column's height (#155)
    int cw() { return role >= 5 ? winCW : role != 0 ? Math.max(CW0, (getHeight() - 14) * CW0 / CH0) : columnCW(); }
    /** The column's card width: core CardSizes.columnCardW (v0.179.0, the same numbers as columnMaxCH). */
    int columnCW() { Game g = c.game(); boolean tac = g != null && g.gmtDeck(); return ccue.ui.CardSizes.columnCardW(getWidth(), getHeight(), CW0, CH0, tac ? 3.4 : 2.3, tac ? 110 : 60); }
    /** The tallest card the column takes for its height (#155): seven Command cards overlapped to their titles (a fifth
     *  of a card each), and with the GMT deck the Tactician strip under them. */
    int columnMaxCH() {
      if (getHeight() <= 0) return ZOOM_W * CH0 / CW0;
      Game g = c.game(); boolean tac = g != null && g.gmtDeck();
      return (int) ((getHeight() - (tac ? 110 : 60)) / (tac ? 3.4 : 2.3));
    }
    int ch() { return cw() * CH0 / CW0; }
    /** The card width last laid out in a window (roles 5, 6), which fits its cards to both its width and height. */
    int winCW = CW0;
    /** In the hand's own window: the room its cards take (with the margins), as last drawn; the window fits itself to it
     *  when it pops up. */
    Dimension winNeed;
    /** In a window: the cards as large as the window lets them be, up to the card art's own size (560 high: never blown up
     *  past it), and, before they overlap, no smaller than WIN_MIN_CH (Mark, 10 Nov 2026). Until 0.1.295 they stopped at
     *  twice the band's height (180) however large the window was made (Richard, MD15, 1 Dec 2026, [t0.1.0]: "Cards seem to
     *  have a limit to how big they show, regardless of how big I make the black box"). */
    static final int WIN_MAX_CH = 560, WIN_MIN_CH = 60;
    // ---- a card first offered flashes (Mark, 10 Nov 2026): the cards offered at the last paint, and when each began to flash
    Set<String> offerSeen;
    final Map<String, Long> flashAt = new HashMap<>();
    static final int FLASH_MS = 900, PULSE_MS = 300;
    final javax.swing.Timer flashTimer = new javax.swing.Timer(40, e -> { flashAt.values().removeIf(t -> Clock.now() - t >= FLASH_MS); if (flashAt.isEmpty()) ((javax.swing.Timer) e.getSource()).stop(); repaint(); });
    HandBar(int role) {
      this.role = role;
      // the pointer never shows over a hand (Mark, 22 Nov 2026; core v0.35.0 Pointer.OFF); the Courier Rack is public
      if (role != 4 && role != 6) putClientProperty(ccue.ui.Pointer.OFF, Boolean.TRUE);
      setPreferredSize(role == 0 ? new Dimension(W, 600) : new Dimension(600, ROW_H));
      // shown again (a layout or window change): what is offered then is not new, so it does not flash
      addHierarchyListener(e -> { if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) { offerSeen = null; flashAt.clear(); flashTimer.stop(); } });
      if (role == 3 || role == 4) setToolTipText("");
      MouseAdapter zoom = new MouseAdapter() {
        @Override public void mouseMoved(MouseEvent e) {
          int sb = secAt(e.getPoint());
          if (sb != secHover) { secHover = sb; repaint(); lightMarch(sb); }
          if (sb >= 0) {   // a section button: its section's name, no zoom over it
            Magnifier.hide();
            Card sc = selectedCard; Board.Flank sf = (Board.Flank) secButtons.get(sb)[1]; int cnt = (Integer) secButtons.get(sb)[2];
            String sec = I18n.t("ui.panel.section." + sf.name());
            setToolTipText(sc == null ? null : cnt < 0 ? I18n.t("ui.hand.playIn", I18n.text().card(sc), sec)
              : cnt == 0 ? I18n.t("ui.hand.marchNone", I18n.text().card(sc), sec) : I18n.t("ui.hand.marchIn", I18n.text().card(sc), sec, cnt));
            return;
          } else if (role != 3 && role != 4) setToolTipText(null);
          int hi = hit(e.getPoint());   // a Tactician card's "?": how to play it in the module, whatever the zoom setting
          if (hi >= 0 && !v4Masked && tacs.get(hi) != null && tacFaceUp(handSide()) && helpRect(hi).contains(e.getPoint())) {
            Rectangle r = rects.get(hi); Point p = new Point(r.x, r.y); SwingUtilities.convertPointToScreen(p, HandBar.this);
            Magnifier.show(HandBar.this, "help" + hi + tacs.get(hi), tacHelp(tacs.get(hi)), zoomAt(p, r));
            return;
          }
          if (!ccue.ui.CardZoom.enlarge(cw())) { Magnifier.hide(); return; }   // Enlarge cards on hover (core CardZoom): Automatic only when too small to read; never once as large as the zoom
          int i = hit(e.getPoint());
          if (i < 0 || v4Masked) { Magnifier.hide(); return; }   // v4's Flip Cards: face down, not shown on hover either
          if (tacs.get(i) != null) {
            if (!tacFaceUp(handSide())) { Magnifier.hide(); return; }
            BufferedImage im = CardFaces.tactician(tacs.get(i)); if (im == null) return;
            Rectangle r = rects.get(i); Point p = new Point(r.x, r.y); SwingUtilities.convertPointToScreen(p, HandBar.this);
            Magnifier.show(HandBar.this, "tac" + i + tacs.get(i), Magnifier.card(im, ZOOM_W), zoomAt(p, r));
            return;
          }
          Card cd = cards.get(i);
          if (!onRack.get(i) && !faceUp(handSide(), cd)) { Magnifier.hide(); return; }
          BufferedImage im = CardFaces.image(cd); if (im == null) return;
          int zw = ZOOM_W; Object key = "hand" + i + cd;
          if (cd == Card.COUNTER_ATTACK && !onRack.get(i)) {   // what it would play now, beside it (#158; only public facts)
            BufferedImage ca = CardFaces.counterHover(c.game(), handSide());
            if (ca != null) { zw = ZOOM_W * ca.getWidth() / im.getWidth(); im = ca; key = key + ":" + c.game().historySize(); }
          }
          Rectangle r = rects.get(i); Point p = new Point(r.x, r.y); SwingUtilities.convertPointToScreen(p, HandBar.this);
          Magnifier.show(HandBar.this, key, Magnifier.card(im, zw), zoomAt(p, r));
        }
        @Override public void mouseExited(MouseEvent e) { Magnifier.hide(); if (secHover >= 0) { secHover = -1; repaint(); } lightMarch(-1); }
      };
      addMouseMotionListener(zoom); addMouseListener(zoom);
      // a card dragged out of the hand follows the pointer (Mark, 20 Nov 2026, Lesson 2: "doesn't allow card to be dragged
      // to board": the drop played it, but nothing moved, so it looked as if dragging was not allowed)
      addMouseMotionListener(new MouseMotionAdapter() {
        @Override public void mouseDragged(MouseEvent e) {
          if (dragCard == null && dragTac == null) return;
          if (contains(e.getPoint())) { DragGhost.hide(); return; }
          BufferedImage im = dragTac != null ? (tacFaceUp(handSide()) ? CardFaces.tactician(dragTac) : null) : CardFaces.image(dragCard);
          if (im == null) return;
          Point sp = new Point(e.getPoint()); SwingUtilities.convertPointToScreen(sp, HandBar.this);
          DragGhost.show(HandBar.this, im, Math.max(60, cw()), sp);
        }
      });
      addMouseListener(new MouseAdapter() {
        @Override public void mousePressed(MouseEvent e) {
          Magnifier.hide();
          if (detachRect != null && detachRect.contains(e.getPoint()) && (role == 4 || handDetach())) { (role == 4 ? rackWin : handWin).open(); placeHands(); return; }
          Game g = c.game(); if (g == null) return; Decision d = g.decision();
          if (e.getClickCount() == 1) fsClicked = false;
          else if (fsClicked) return;   // the second click of a double click that played First Strike: nothing more
          int sb = secAt(e.getPoint());
          if (sb >= 0 && selectedCard != null && d != null && (d.kind == Kind.PLAY_CARD || d.kind == Kind.CHOOSE_CARD) && c.canAct(d.side)) {   // a section button: played there
            Card cd = selectedCard; Board.Flank f = (Board.Flank) secButtons.get(sb)[1];
            if ((Integer) secButtons.get(sb)[2] == 0) { Toolkit.getDefaultToolkit().beep(); return; }   // Force March: no infantry there (as v5)
            boolean fromRack = selectedPos < 0;
            selectedCard = null; selectedPos = -1; secHover = -1; secButtons.clear(); lightMarch(-1);
            if (g.epicOnePass()) {   // EPIC_ONEPASS (Mark, Epic Medellín, 17 Dec 2026): the section goes with the card, one step
              if (d.kind == Kind.PLAY_CARD) act(fromRack ? new Action(Action.Type.PLAY_CARD, cd.name(), "RACK", "SEC:" + f.name()) : new Action(Action.Type.PLAY_CARD, cd.name(), "SEC:" + f.name()));
              else act(new Action(Action.Type.CHOOSE_CARD, cd.name(), "SEC:" + f.name()));
              return;
            }
            if (!g.board.isEpic()) marchPick = new Object[] { f, g.turnNumber() };   // Force March: answered when its section is asked
            else dropSection.put(cd, f);   // answered when the section is asked (at once for a single card, after the second card otherwise)
            act(new Action(d.kind == Kind.PLAY_CARD ? Action.Type.PLAY_CARD : Action.Type.CHOOSE_CARD, cd.name()));
            return;
          }
          int i = hit(e.getPoint());
          if (i < 0) { if (selectedCard != null && !sectionChoices(g, selectedCard).isEmpty()) { selectedCard = null; selectedPos = -1; refresh(); } return; }   // off the cards: the lifted card goes back
          // Manual (#282 stage 2): a Command card's own menu: Play it (when it may be played now) or Discard it
          if ((SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) && cards.get(i) != null && !onRack.get(i) && handSide() != null && g.manual(handSide()) && c.canAct(handSide())) {
            Card cd = cards.get(i); Side hs = handSide();
            JPopupMenu pm = new JPopupMenu();
            JMenuItem pl = new JMenuItem(I18n.t("ui.manual.playCard", I18n.text().card(cd)));
            pl.setEnabled(d != null && d.kind == Kind.PLAY_CARD && d.side == hs && d.cards.contains(cd));
            pl.addActionListener(ev -> act(new Action(Action.Type.PLAY_CARD, cd.name())));
            JMenuItem di = new JMenuItem(I18n.t("ui.manual.discardCard", I18n.text().card(cd)));
            di.addActionListener(ev -> overrideWithReason("DISCARDC", hs.name(), cd.name()));
            pm.add(pl); pm.add(di); pm.show(HandBar.this, e.getX(), e.getY());
            return;
          }
          // Rules OFF and Manual: a Tactician card's own menu too, Discard it (Mark, P406 Halle, 4 Dec 2026 [t3.5.111]: "In
          // rules off mode, need an option to discard any card from hand - right click option on cards")
          if ((SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) && tacs.get(i) != null && handSide() != null && g.manual(handSide()) && c.canAct(handSide()) && g.tacticianHand(handSide()).contains(tacs.get(i))) {
            Tactician tc = tacs.get(i); Side hs = handSide();
            JPopupMenu pm = new JPopupMenu();
            JMenuItem di = new JMenuItem(I18n.t("ui.manual.discardCard", I18n.text().tactician(tc)));
            di.addActionListener(ev -> overrideWithReason("DISCARDT", hs.name(), tc.name()));
            pm.add(di); pm.show(HandBar.this, e.getX(), e.getY());
            return;
          }
          if (tacs.get(i) != null && helpRect(i).contains(e.getPoint())) return;   // the "?" only explains the card
          if (d == null || !c.canAct(d.side)) return;
          if (tacs.get(i) != null) {
            Rectangle tr = rects.get(i); Point sp = new Point((int) tr.getCenterX(), (int) tr.getCenterY()); SwingUtilities.convertPointToScreen(sp, HandBar.this);
            tacFromScreen = sp; tacFromAt = Clock.now();   // a card set on a unit flies from here
            dragTac = tacs.get(i); if (inPlaceClick(g, d, tacs.get(i))) return; playTactician(d, tacs.get(i)); return;
          }
          Card cd = cards.get(i);
          // First Strike: while its button shows, one click on the card in the hand plays it, as the button does, like a
          // Tactician card (Mark, 28 Dec 2026: "perhaps FS should be a single click"; before, a double click, PR 281)
          if (cd == Card.FIRST_STRIKE && !onRack.get(i) && e.getClickCount() == 1 && SwingUtilities.isLeftMouseButton(e) && firstStrikeButtonShows(g, d, handSide())) {
            fsClicked = true; act(new Action(Action.Type.RESPOND, "FIRST_STRIKE")); return;
          }
          if (!onRack.get(i) && d.kind == Kind.PLAY_CARD && d.side == handSide()) {
            int k = handPos.get(i);
            if (isSelected(cd, k) && !sectionChoices(g, cd).isEmpty()) { selectedCard = null; selectedPos = -1; refresh(); return; }   // the card again, not a section: back in the hand
            if (e.getClickCount() >= 2 || isSelected(cd, k)) { selectedCard = null; selectedPos = -1; act(new Action(Action.Type.PLAY_CARD, cd.name())); }
            else { selectedCard = cd; selectedPos = k; refresh(); }
          } else if (onRack.get(i) && d.kind == Kind.PLAY_CARD && g.rackFirstChoices().contains(cd)) {   // EPIC_ONEPASS: the Courier Rack card first
            if (!sectionChoices(g, cd).isEmpty()) {
              if (selectedCard == cd && selectedPos < 0) { selectedCard = null; selectedPos = -1; } else { selectedCard = cd; selectedPos = -1; }
              refresh(); return;
            }
            act(new Action(Action.Type.PLAY_CARD, cd.name(), "RACK"));
          } else if (onRack.get(i) && d.kind == Kind.CHOOSE_CARD && d.cards.contains(cd)) {
            if (!sectionChoices(g, cd).isEmpty()) {   // Epic: a Tactic card from the rack is lifted with its section buttons; again: back
              if (selectedCard == cd) { selectedCard = null; selectedPos = -1; } else { selectedCard = cd; selectedPos = -1; }
              refresh(); return;
            }
            act(new Action(Action.Type.CHOOSE_CARD, cd.name()));
          }
          else if (!onRack.get(i) && g.epicOnePass() && d.kind == Kind.CHOOSE_CARD && d.msg != null && d.msg.key.startsWith("prompt.gbOwn") && d.cards.contains(cd)) {   // EPIC_ONEPASS_ALL: a Corps Commander's own card, its half on the card
            if (!sectionChoices(g, cd).isEmpty()) { if (selectedCard == cd) { selectedCard = null; selectedPos = -1; } else { selectedCard = cd; selectedPos = handPos.get(i); } refresh(); return; }
            act(new Action(Action.Type.CHOOSE_CARD, cd.name()));
          }
          else if (!onRack.get(i) && handChoice(g, d, handSide()) && d.cards.contains(cd)) act(new Action(Action.Type.CHOOSE_CARD, cd.name()));   // a discard from the hand (Napoleon, Iconic; Scout keep; GX01 deal)
          else if (g.needsItsType(cd) && (onRack.get(i) || g.board.isEpic()) && (d.kind == Kind.PLAY_CARD
              || d.kind == Kind.CHOOSE_CARD && d.msg != null && java.util.Set.of("prompt.rackCard", "prompt.gbOwn", "prompt.gbOwnMay", "prompt.gbOwnInstead", "prompt.mcgSubCard").contains(d.msg.key)))
            flash(I18n.t("err.typeSection", I18n.text().card(cd)));   // no section with the pieces it names open to it: said, not silent
          dragCard = cd; dragFromRack = onRack.get(i);
        }
        /** A Command card dragged onto the battlefield (Mark, 11 Nov 2026: "play command cards direct to section;
         *  multisection cards to the line between the sections"): played (or taken from the Courier Rack), and in an
         *  EPIC battle the section it was dropped on is the one asked for it next. */
        @Override public void mouseReleased(MouseEvent e) {
          DragGhost.hide();
          Tactician dt = dragTac; dragTac = null;
          if (dt != null && !contains(e.getPoint())) {
            Point bp = SwingUtilities.convertPoint(HandBar.this, e.getPoint(), board);
            if (board.contains(bp)) { Point sp = new Point(e.getPoint()); SwingUtilities.convertPointToScreen(sp, HandBar.this); tacFromScreen = sp; tacFromAt = Clock.now(); dropTactician(dt, bp); }   // dropped: it lands from there
            return;
          }
          Card cd = dragCard; boolean rack = dragFromRack; dragCard = null;
          if (cd == null || contains(e.getPoint())) return;
          Game g = c.game(); if (g == null) return; Decision d = g.decision();
          if (d == null || !c.canAct(d.side)) return;
          Point bp = SwingUtilities.convertPoint(HandBar.this, e.getPoint(), board);
          if (!board.contains(bp)) return;
          Board.Hex h = board.hexAt(bp); if (h == null) return;
          java.util.EnumSet<Board.Flank> fl = g.board.flanks(h, d.side);
          if (fl.isEmpty()) return;
          if (cd.section) {   // a Section card: dropped on (one of) its own sections
            boolean fits = false; for (Board.Flank f : fl) if (cd.orders(f) != 0) fits = true;
            if (!fits) { flash(I18n.t("ui.panel.dropWrongSection", I18n.text().card(cd))); return; }
          } else if (fl.size() == 1 && !g.board.isEpic()) {   // Force March dropped on a section: marches there (none there: refused)
            Board.Flank f = fl.iterator().next();
            if (marches(g, cd)) {
              if (g.forceMarchUnits(d.side, f).isEmpty()) { flash(I18n.t("ui.hand.marchNone", I18n.text().card(cd), I18n.t("ui.panel.section." + f.name()))); return; }
              marchPick = new Object[] { f, g.turnNumber() };
            }
          } else if (fl.size() == 1) dropSection.put(cd, fl.iterator().next());   // a Tactic card: its section (EPIC)
          selectedCard = null; selectedPos = -1;
          if (!rack && d.kind == Kind.PLAY_CARD && d.side == handSide() && d.cards.contains(cd)) act(new Action(Action.Type.PLAY_CARD, cd.name()));
          else if (rack && d.kind == Kind.CHOOSE_CARD && d.cards.contains(cd)) act(new Action(Action.Type.CHOOSE_CARD, cd.name()));
          else if (g.epicCards() != null && Arrays.asList(g.epicCards()).contains(cd)) refresh();   // already chosen by the press: its section is answered when asked
          else dropSection.remove(cd);
        }
      });
    }
    Card dragCard; boolean dragFromRack; Tactician dragTac;
    /** Where a card's zoom goes: right of the column; above the lower row, below the upper one. */
    Point zoomAt(Point p, Rectangle r) {
      int zh = ZOOM_W * CH0 / CW0;
      return role == 0 ? new Point(p.x + getWidth(), Math.max(0, p.y - 120)) : role == 1 ? new Point(p.x, Math.max(0, p.y - zh - 8)) : new Point(p.x, p.y + r.height + 8);   // the band and the windows: below
    }
    /** For a row: does it show the hand (true) or the Courier Rack (false)? The hand goes along its side's edge. */
    boolean rowShowsHand() {
      if (role == 3 || role == 5) return true;
      if (role == 4 || role == 6) return false;
      boolean fromBottom = handSide() == (board.flipped ? Side.TOP : Side.BOTTOM);
      return (role == 1) == fromBottom;
    }
    boolean hasContent() { Game g = c.game(); if (g == null) return false; return role == 0 || rowShowsHand() || g.rackSlots() > 0 || !g.rack().isEmpty(); }
    @Override public String getToolTipText(MouseEvent e) { return detachRect != null && detachRect.contains(e.getPoint()) ? (Game.alphaRules ? I18n.t("ui.band.detach") : ccue.ui.HandDock.tip(I18n::t)) : null; }
    int hit(Point pt) { for (int i = rects.size() - 1; i >= 0; i--) if (rects.get(i).contains(pt)) return i; return -1; }
    /** The "?" on a Tactician card (Mark, 1 Dec 2026: "A tooltip that helps the player understand how to use each
     *  tactician card in the module ... a help symbol '?'"): at the bottom right of the part of the card that shows (Mark,
     *  1 Dec 2026: at the top left it covered the title's first letters; "bottom right would be better - just covers a
     *  graphic there, generally"), so it stays in sight in the column (cards stacked down) and in the rows (cards
     *  overlapping across). Hovering it explains the card; clicking it does nothing. */
    Rectangle helpRect(int i) { Rectangle q = helps.get(i); return q != null ? q : new Rectangle(); }
    /** Draws the "?" of the card about to be added at rects' end; visW x visH: the part of the card not under the next. */
    void drawHelp(Graphics2D gr, Rectangle card, int visW, int visH) { helps.put(rects.size(), ccue.ui.CardHelp.paint(gr, card, visW, visH)); }
    /** The hand shown: a commander clicked this turn, else the side deciding now (if it plays here), else the player's own side, else the side to play. */
    /** v4's hand window: the side whose hand it always holds (null elsewhere), its card size and Flip Cards. */
    Side fixed; double v4Zoom = 1.0; boolean v4Masked;
    /** The window: rows of Tactician cards under the Command cards at the last paint (core HandWin.Host.otherRows). */
    int winOtherRows;
    /** v4's card height at 100% (its hand window's cards). */
    static final int V4_CH = 150;
    Side handSide() {
      if (fixed != null) return fixed;
      Game g = c.game(); if (g == null) return Side.BOTTOM;
      if (pinnedHand != null && pinnedTurn == g.turnNumber()) return pinnedHand;
      pinnedHand = null;
      Decision d = g.decision();
      if (d != null && d.side != null && c.canAct(d.side)) return d.side;
      if (c.canAct(Side.TOP) != c.canAct(Side.BOTTOM)) return c.canAct(Side.TOP) ? Side.TOP : Side.BOTTOM;
      return g.active();
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D gr = (Graphics2D) g0.create();
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      gr.setColor(new Color(0x24301f)); gr.fillRect(0, 0, getWidth(), getHeight());
      if (fixed != null) paintV4Ground(gr);
      rects.clear(); cards.clear(); onRack.clear(); tacs.clear(); handPos.clear(); offerNow.clear(); helps.clear();
      Game g = c.game(); if (g == null) return;
      try { paintBar(gr, g); } finally { noteOffers(); }
      Graphics2D gs = (Graphics2D) g0.create(); gs.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      try { paintSectionButtons(gs, g); } finally { gs.dispose(); }   // on a fresh graphics: over every card, whatever the bar left set
    }
    // ---- Epic: the section chosen on the card as it is played (core standard "Playing a card from the hand"; Mark, 30 Nov
    // 2026, Friedland [t12.2.383]: "we need to see that cards played in the section where they are going and allow that to
    // be selected as the card is played - e.g. the method used for CCA Epic (This should be a CORE STANDARD!!!!)")
    /** The section buttons on the lifted card: {Rectangle, Flank}; and the one pointed at (-1: none). */
    final List<Object[]> secButtons = new ArrayList<>(); int secHover = -1;
    /** The lifted card's sections (two or more), else empty: an Epic Tactic card that names no section of its own. */
    List<Board.Flank> sectionChoices(Game g, Card cd) {
      Decision d = g.decision();
      if (g.epicOnePass()) {   // EPIC_ONEPASS: the engine says where the card may go, Take Command any section too
        if (cd == null || d == null || !c.canAct(d.side)) return Collections.emptyList();
        boolean ok = d.kind == Kind.PLAY_CARD ? (d.cards.contains(cd) || g.rackFirstChoices().contains(cd)) : d.kind == Kind.CHOOSE_CARD && d.msg != null && ("prompt.rackCard".equals(d.msg.key) || d.msg.key.startsWith("prompt.gbOwn")) && d.cards.contains(cd);   // (a Corps Commander's own card: its half, as Left / Right)
        if (!ok) return Collections.emptyList();
        List<Board.Flank> l = g.epicSectionChoices(cd);
        return l.size() >= 2 ? l : Collections.<Board.Flank>emptyList();
      }
      if (cd != null && d != null && c.canAct(d.side) && d.kind == Kind.PLAY_CARD && d.cards.contains(cd) && !g.board.isEpic())   // Force March: its section on the card too
        return marches(g, cd) ? Arrays.asList(Board.Flank.values()) : Collections.<Board.Flank>emptyList();
      if (cd == null || d == null || !c.canAct(d.side) || !d.cards.contains(cd) || !g.board.isEpic() || cd.section || cd.isTakeCommand()) return Collections.emptyList();
      boolean first = d.kind == Kind.PLAY_CARD, second = d.kind == Kind.CHOOSE_CARD && d.msg != null && "prompt.rackCard".equals(d.msg.key);
      if (!first && !second) return Collections.emptyList();
      List<String> key = Arrays.asList(String.valueOf(g.historySize()), cd.name());
      if (key.equals(secKey)) return secCache;
      List<Board.Flank> l = new ArrayList<>();
      try {
        Game t = g.tryOn(Collections.singletonList(new Action(first ? Action.Type.PLAY_CARD : Action.Type.CHOOSE_CARD, cd.name())));
        Decision nd = t.decision();
        if (nd != null && nd.kind == Kind.ORDER_SECTION && nd.msg != null && nd.msg.args.length > 1 && nd.msg.args[1] == cd) {
          for (String o : nd.options) try { l.add(Board.Flank.valueOf(o)); } catch (IllegalArgumentException ex) { /* a half (Grand Battles): not a section */ }
        } else if (first && nd != null && nd.kind == Kind.CHOOSE_CARD && nd.msg != null && "prompt.rackCard".equals(nd.msg.key)) {
          l.addAll(Arrays.asList(Board.Flank.values()));   // the hand card: its section is asked once the rack card is chosen too
        } else if (second && nd != null && nd.kind == Kind.ORDER_SECTION) {   // the first card's section is asked first: every section but the one it takes
          Card[] ep = g.epicCards(); Card one = ep == null || ep.length == 0 ? null : ep[0];
          Board.Flank taken = one == null ? null : one.isTakeCommand() ? one.takeCommandFlank() : dropSection.get(one);
          if (one != null && one.section) { taken = null; int k = 0; for (Board.Flank f : Board.Flank.values()) if (one.orders(f) != 0) { taken = f; k++; } if (k != 1) taken = null; }
          for (Board.Flank f : Board.Flank.values()) if (f != taken) l.add(f);
        }
      } catch (RuntimeException ex) { l.clear(); }
      secKey = key; secCache = l.size() >= 2 ? l : Collections.<Board.Flank>emptyList();
      return secCache;
    }
    List<String> secKey; List<Board.Flank> secCache = Collections.emptyList();
    /** Outside Epic: does playing this card ask for a Force March section (Force March itself, a Counter-Attack that copies
     *  it)? Its section is then chosen on the card as it is played, as in Epic (core standard "Playing a card from the
     *  hand"; Mark, 28 Dec 2026: "I want force march to offer the section from the card itself"). Force March itself
     *  always is, when the side has infantry, so no answer the opponent might give first (a Guerrilla roll) shows. */
    boolean marches(Game g, Card cd) {
      Decision d = g.decision(); if (d == null) return false;
      if (cd == Card.FORCE_MARCH) { for (Board.Flank f : Board.Flank.values()) if (!g.forceMarchUnits(d.side, f).isEmpty()) return true; return false; }
      if (cd != Card.COUNTER_ATTACK) return false;
      List<String> key = Arrays.asList(String.valueOf(g.historySize()), cd.name());
      if (key.equals(marchKey)) return marchCache;
      boolean m = false;
      try {
        Decision nd = g.tryOn(Collections.singletonList(new Action(Action.Type.PLAY_CARD, cd.name()))).decision();
        m = nd != null && nd.kind == Kind.ORDER_SECTION && nd.side == d.side && nd.msg != null && "prompt.forceMarch".equals(nd.msg.key);
      } catch (RuntimeException ex) { m = false; }
      marchKey = key; marchCache = m;
      return m;
    }
    List<String> marchKey; boolean marchCache;
    /** The infantry the lifted card would march in each section (Left, Center, Right), or null when its buttons carry no
     *  count: a card that is not Force March, or an Epic battle on a Grand Battle board (its Corps halves and two boards
     *  decide later). Marc, 23 Dec 2026: "Left (2) Center (4) Right (1)". */
    int[] marchCounts(Game g, Card cd) {
      Decision d = g.decision(); if (cd == null || d == null || d.side == null) return null;
      boolean fm = g.board.isEpic() ? cd == Card.FORCE_MARCH && !g.board.isGrand() : marches(g, cd);
      if (!fm) return null;
      int[] n = new int[3]; for (Board.Flank f : Board.Flank.values()) n[f.ordinal()] = g.forceMarchUnits(d.side, f).size();
      return n;
    }
    /** The buttons straddle the lifted card's foot, half on it and half below, one for each section, drawn as the Epic
     *  cards' section icon (core SectionIcon); the hover gives the section's name. */
    void paintSectionButtons(Graphics2D gr, Game g) {
      secButtons.clear();
      if (selectedCard == null) { secHover = -1; return; }
      List<Board.Flank> ch = sectionChoices(g, selectedCard); if (ch.isEmpty()) { secHover = -1; return; }
      Rectangle r = null;
      for (int i = 0; i < rects.size(); i++) if (cards.get(i) == selectedCard && (onRack.get(i) ? selectedPos < 0 : selectedPos < 0 || handPos.get(i) == selectedPos)) r = rects.get(i);
      if (r == null) return;
      int[] counts = marchCounts(g, selectedCard);
      int n = ch.size(), gap = counts == null ? 3 : 6, bh = Math.max(22, Math.min(30, r.width / 3)), bw = Math.max(20, Math.min(44, (getWidth() - 8 - gap * (n - 1)) / n));
      int nh = counts == null ? 0 : Math.max(13, bh * 3 / 5);   // a count: a line under the icon, in the button
      int rowW = n * bw + gap * (n - 1), x = Math.max(4, Math.min(r.x + (r.width - rowW) / 2, getWidth() - rowW - 4));
      int y = Math.min(r.y + r.height - bh / 2, getHeight() - bh - nh - 2);
      for (int k = 0; k < n; k++) {
        Rectangle b = new Rectangle(x + k * (bw + gap), y, bw, bh + nh);
        Board.Flank f = ch.get(k);
        int cnt = counts == null ? -1 : counts[f.ordinal()];
        String lit = f == Board.Flank.LEFT ? "L" : f == Board.Flank.CENTER ? "C" : "R";
        if (cnt < 0) ccue.ui.SectionIcon.button(gr, b, lit, false, false, k == secHover);
        else countButton(gr, b, bh, lit, cnt, k == secHover && cnt != 0);
        secButtons.add(new Object[] { b, f, cnt });
      }
    }
    /** A section button with a count under its icon (Force March: the infantry it marches there; Marc, 23 Dec 2026:
     *  "Left (2) Center (4) Right (1)"): core SectionIcon's face and icon in the top {@code ih}, the figure under it; a
     *  section with none is greyed and pale. Core candidate: SectionIcon.button with a count (docs/seeding.md). */
    void countButton(Graphics2D g0, Rectangle b, int ih, String lit, int n, boolean hover) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      boolean none = n == 0;
      java.awt.geom.RoundRectangle2D rr = new java.awt.geom.RoundRectangle2D.Double(b.x, b.y, b.width, b.height, 8, 8);
      g.setColor(new Color(0, 0, 0, 110)); g.fill(new java.awt.geom.RoundRectangle2D.Double(b.x + 1, b.y + 2, b.width, b.height, 8, 8));
      g.setColor(hover ? new Color(0xfff6dc) : none ? new Color(0xe4d9bd) : ccue.ui.SectionIcon.FACE); g.fill(rr);
      g.setColor(hover ? new Color(0xd4af37) : ccue.ui.SectionIcon.EDGE); g.setStroke(new BasicStroke(hover ? 2.2f : 1.4f)); g.draw(rr);
      ccue.ui.SectionIcon.paint(g, new Rectangle(b.x + 2, b.y + 2, b.width - 4, ih - 4), lit, false, none ? new Color(0x9a8a6a) : ccue.ui.SectionIcon.ON, ccue.ui.SectionIcon.PALE);
      String t = Integer.toString(n);
      int fh = b.height - ih;
      g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(11, Math.round(fh * 0.95f))));
      FontMetrics fm = g.getFontMetrics();
      g.setColor(none ? new Color(0x9a8a6a) : ccue.ui.SectionIcon.ON);
      g.drawString(t, b.x + (b.width - fm.stringWidth(t)) / 2f, b.y + ih - 2 + (fh + fm.getAscent() - fm.getDescent()) / 2f);
      g.dispose();
    }
    /** The battlefield lights the infantry the section button k would march (none: -1, or a button without a count). */
    void lightMarch(int k) {
      Game g = c.game(); Decision d = g == null ? null : g.decision();
      List<Hex> hx = new ArrayList<>();
      if (k >= 0 && k < secButtons.size() && (Integer) secButtons.get(k)[2] > 0 && d != null && d.side != null)
        for (Piece p : g.forceMarchUnits(d.side, (Board.Flank) secButtons.get(k)[1])) hx.add(p.hex);
      board.lightMarch(hx);
    }
    /** The section button at a point (its index), or -1. */
    int secAt(Point p) { for (int k = 0; k < secButtons.size(); k++) if (((Rectangle) secButtons.get(k)[0]).contains(p)) return k; return -1; }
    /** v4's hand window ground: its painting from the top left (the Allied hand's Talavera, the French hand's Marengo), the
     *  rest in v4's colour for that window. */
    void paintV4Ground(Graphics2D gr) {
      Game g = c.game(); boolean fr = g != null && frenchSide(g, fixed);
      gr.setColor(fr ? new Color(204, 255, 255) : new Color(204, 204, 204)); gr.fillRect(0, 0, getWidth(), getHeight());
      BufferedImage im = Art.get(fr ? "v4h_bg_french.jpg" : "v4h_bg_allies.jpg");
      if (im != null) gr.drawImage(im, 0, 0, null);
    }
    /** The keys of the cards offered in this paint ("T:name", "C:pos:name"). */
    final Set<String> offerNow = new HashSet<>();
    /** After a paint: the cards offered now that were not at the last paint begin to flash (with the Animation option). */
    void noteOffers() {
      Set<String> now = new HashSet<>(offerNow);
      flashAt.keySet().retainAll(now);
      if (offerSeen != null && ViewOptions.on(ViewOptions.Opt.ANIMATION) && !c.replayingLog()) {
        long t = Clock.now();
        for (String k : now) if (!offerSeen.contains(k)) flashAt.put(k, t);
      }
      offerSeen = now;
      if (flashAt.isEmpty()) flashTimer.stop(); else if (!flashTimer.isRunning()) flashTimer.start();
    }
    /** A card offered: noted (for the flash) and, while it flashes, pulsed with a gold glow: three pulses under a second. */
    void offer(Graphics2D gr, String key, Rectangle r) {
      key += "@" + (board.selected == null ? "-" : board.selected);   // offered for the unit selected: each unit selected flashes it again
      offerNow.add(key);
      Long t0 = flashAt.get(key); if (t0 == null) return;
      long t = Clock.now() - t0; if (t >= FLASH_MS || t < 0) return;
      float a = (float) Math.abs(Math.sin(Math.PI * t / PULSE_MS));
      Graphics2D t2 = (Graphics2D) gr.create();
      t2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      for (int k = 3; k >= 1; k--) {   // a soft glow: wide and faint outside, narrow and bright at the edge
        t2.setColor(new Color(255, 214, 90, Math.round(a * (k == 1 ? 235 : k == 2 ? 120 : 60))));
        t2.setStroke(new BasicStroke(k * 3f)); t2.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      }
      t2.setColor(new Color(255, 240, 190, Math.round(a * 60))); t2.fillRoundRect(r.x, r.y, r.width, r.height, 7, 7);
      t2.dispose();
    }
    /** The mark under (a row) or beside (the column) a card offered, in the room its offset leaves: a short gold bar. */
    void offerMark(Graphics2D gr, Rectangle r, boolean column, int visible) {
      gr.setColor(GOLD);   // along the part of the card not covered by the next one (its top in the column, its left in a row)
      int len = Math.max(8, Math.min((column ? r.height : r.width) * 3 / 5, visible - 8));
      if (column) gr.fillRoundRect(r.x - 6, r.y + 4, 3, len, 3, 3);
      else gr.fillRoundRect(r.x + 4, r.y + r.height + 2, len, 3, 3, 3);
    }
    /** The Command cards offered: those the decision lets this side play or choose now, when that is not every card shown. */
    Set<Card> cmdOffered(Decision d, Side s, List<Card> h) {
      // First Strike, a reaction to the attack (Mark, 10 Nov 2026): offered and flashed in the defender's own hand
      if (cueSide(d, s) && d.kind == Kind.RESPOND && d.options.contains("FIRST_STRIKE") && h.contains(Card.FIRST_STRIKE) && faceUp(s, Card.FIRST_STRIKE)) return Collections.singleton(Card.FIRST_STRIKE);
      if (!cueSide(d, s) || (d.kind != Kind.PLAY_CARD && d.kind != Kind.CHOOSE_CARD) || d.cards.isEmpty() || d.cards.containsAll(h)) return Collections.emptySet();
      Set<Card> r = new HashSet<>(d.cards); r.retainAll(h); r.removeIf(cd -> !faceUp(s, cd)); return r;   // never a card this viewer sees face down
    }
    /** Whether hand s may show the offer cues (offset, gold bar, gold edge, dimming, flash): only the viewer's own hand,
     *  face up, on the decision that is his (Mark, 10 Nov 2026: the cues are the holder's alone; on any other hand they
     *  would tell which card it is, or that it is playable). */
    boolean cueSide(Decision d, Side s) {
      return d != null && d.side == s && c.canAct(s) && tacFaceUp(s);
    }
    void paintBar(Graphics2D gr, Game g) {
      if (role != 0) {
        strip = null;
        paintRow(gr, g);
        if (role == 4) { int bs = 22; detachRect = new Rectangle(getWidth() - bs - 4, 7, bs, bs); paintDetach(gr); }   // the Courier Rack's, at the band's outer corner
        else if ((role == 1 || role == 2 || role == 3) && rowShowsHand() && strip != null && strip.button != null) { detachRect = strip.button; paintDetach(gr); }   // core HandStrip's place
        else detachRect = null;
        gr.dispose(); return;
      }
      final int W = getWidth(), CW = cw(), CH = ch(); final double k1 = CW / (double) CW0;   // the column's width sets the card size
      Side s = handSide();
      List<Card> h = handShown(g, s); List<Card> rack = g.rack();   // Grand Battles: a Corps Commander sees his own cards
      boolean away = handAway();   // the hand is in its own window: the column keeps the heading and the Courier Rack
      int count = h.size();
      if (away) h = Collections.<Card>emptyList();
      Decision d = g.decision();
      boolean playable = d != null && (d.kind == Kind.PLAY_CARD || handChoice(g, d, s)) && d.side == s && c.canAct(s);
      // The hand sits at the end of the column on that side's edge of the battlefield (its band and baseline): the
      // side at the top of the screen from the top down, the side at the bottom from the bottom up, nearest card first.
      // The EPIC Courier Rack takes the other end.
      boolean fromBottom = s == (board.flipped ? Side.TOP : Side.BOTTOM);
      int H = getHeight(), x = (W - CW) / 2, y = 6;
      int headY = fromBottom ? H - 6 - 34 : y;
      gr.setColor(BoardCanvas.forText(board.sideColor(s))); gr.fillRoundRect(4, headY, W - 8, 34, 8, 8);
      if (Solo.cdg(g)) { gr.setColor(matColour(g, s, shownSolo(g, s).isCorps)); gr.fillRoundRect(4, headY, 7, 34, 6, 6); }   // the mat's band (CDG)
      gr.setColor(Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 11));
      drawFit(gr, I18n.side(g, s), headY + 15);
      gr.setFont(new Font("SansSerif", Font.PLAIN, 10));
      drawFit(gr, cdgHeading(g, s, count), headY + 29);
      y += 42;
      int rackStep = (int) (34 * k1);
      int slots = Math.max(g.rackSlots(), rack.size());
      int rackH = slots == 0 ? 0 : 22 + CH + (slots - 1) * rackStep + 8;
      // the Tactician hand (GMT deck) shares the column: a strip of overlapped cards beyond the Command cards
      List<Tactician> th = sortedTacs(g.gmtDeck() && !away ? withoutArmed(g, s, myTacticians(g, s), null) : Collections.<Tactician>emptyList(), s);
      int tacStep = th.size() <= 1 ? 0 : Math.max(14, Math.min((int) (30 * k1), (H / 3 - CH) / (th.size() - 1)));
      int tacH = th.isEmpty() ? 0 : 20 + CH + (th.size() - 1) * tacStep + 6;
      int avail = H - y - rackH - tacH - 6;
      int n = h.size();
      boolean anyUp = false; for (Card cd : h) if (faceUp(s, cd)) anyUp = true;
      // places from core HandStrip (Mark, 1 Jan 2027: the hand panel all core): heading, button, each card (k = 0 nearest
      // the heading), drawn so each card's title stays visible when they overlap: downwards in hand order; upwards from
      // the far end back, so a nearer card covers only the bottom of the next
      ccue.ui.HandStrip.Spec sp = new ccue.ui.HandStrip.Spec(ccue.ui.HandStrip.Kind.COLUMN, W, H).groups(n);
      sp.cw0 = CW; sp.ch0 = CH; sp.colCW = CW; sp.reserved = rackH + tacH; sp.fromBottom = fromBottom; sp.faceUp = anyUp; sp.colStep = (int) (30 * k1);
      sp.button = !away && c.canAct(s) && handDetach();
      strip = ccue.ui.HandStrip.layout(sp);
      if (strip.button != null) { detachRect = strip.button; paintDetach(gr); } else detachRect = null;   // the heading's corner
      int step = strip.step;
      List<Rectangle> pos = new ArrayList<>();
      Set<Card> cmdOff = cmdOffered(d, s, h);   // offered: to the right (Mark, 10 Nov 2026)
      int[] ord = handOrder(h, s);   // shown in this order; k below stays the card's place in the hand
      for (int q = 0; q < n; q++) {
        int k = ord[q]; Card cd = h.get(k);
        Rectangle at = strip.cards.get(fromBottom ? n - 1 - q : q);
        pos.add(new Rectangle(at.x + (cmdOff.contains(cd) ? 8 : isSelected(cd, k) ? 6 : 0), at.y, CW, CH));
      }
      for (int j = 0; j < n; j++) {
        int q = fromBottom ? n - 1 - j : j, k = ord[q];
        Card cd = h.get(k); Rectangle r = pos.get(q);
        drawCard(gr, r, faceUp(s, cd) || po3Known(s, k) ? CardFaces.image(cd) : CardFaces.back(), playable, isSelected(cd, k));
        if (cd == Card.COUNTER_ATTACK && faceUp(s, cd)) counterTag(gr, r, CW, (fromBottom ? q == 0 : q == n - 1) ? CH : Math.min(CH, step), g, s);   // what it would copy now
        cdgSlot(gr, r, g, s, k);
        if (cmdOff.contains(cd)) { offerMark(gr, r, true, n <= 1 ? CH : step); offer(gr, "C:" + k + ":" + cd.name(), r); }
        rects.add(r); cards.add(cd); onRack.add(false); tacs.add(null); handPos.add(k);
      }
      if (!th.isEmpty()) {
        int last = n == 0 ? (fromBottom ? H - 42 : y) : (fromBottom ? pos.get(n - 1).y : pos.get(n - 1).y + CH);
        int ty = fromBottom ? last - 8 - tacH : last + 8;
        gr.setColor(new Color(255, 255, 255, 90)); gr.drawLine(6, ty, W - 6, ty);
        gr.setColor(new Color(0xd9, 0x6a, 0x5a)); gr.setFont(new Font("SansSerif", Font.BOLD, 10));
        drawFit(gr, I18n.t("ui.panel.tacticianHand", th.size()), ty + 13);
        ty += 18;
        boolean up = tacFaceUp(s);
        Set<String> live = d == null ? Collections.<String>emptySet() : offeredNow(d);
        Set<String> lifted = liftedCards(g, d), armedNames = armedNames();
        for (int k = 0; k < th.size(); k++) {
          Tactician t = th.get(k);
          boolean cue = up && cueSide(d, s);   // the viewer's own face-up hand on his own decision only
          boolean lift = cue && lifted.contains(t.name()), gold = cue && (pickTac == t || armedNames.contains(t.name()));
          boolean hot = cue && (live.contains(t.name()) || lift);   // offered: playable on the selected unit, or now
          Rectangle r = new Rectangle(x + (hot || gold ? 8 : 0), ty + k * tacStep, CW, CH);
          drawCard(gr, r, up ? CardFaces.tactician(t) : CardFaces.tacticianBack(), hot || gold, gold);
          if (up) drawHelp(gr, r, CW, k == th.size() - 1 ? CH : tacStep);
          if (hot) { offerMark(gr, r, true, k == th.size() - 1 ? CH : tacStep); offer(gr, "T:" + t.name(), r); }
          rects.add(r); cards.add(null); onRack.add(false); tacs.add(t); handPos.add(-1);
        }
      }
      if (slots > 0) {
        int ry = fromBottom ? 6 : H - rackH;
        // the Courier Rack (Mark, 5 Nov 2026): dark C&C Napoleonics blue, its name in gold script on the base
        paintRackTray(gr, new Rectangle(4, ry, W - 8, rackH - 4), 20, I18n.t("ui.panel.rack"));
        ry += 6;
        boolean choosing = d != null && d.kind == Kind.CHOOSE_CARD && c.canAct(d.side) && !d.cards.isEmpty() && rack.containsAll(d.cards);
        for (Card cd : rack) {
          Rectangle r = new Rectangle(x, ry, CW, CH);
          boolean can = choosing && d.cards.contains(cd);
          drawCard(gr, r, CardFaces.image(cd), can, false);
          if (choosing && !can) { gr.setColor(new Color(0, 0, 0, 120)); gr.fillRoundRect(r.x, r.y, CW, CH, 7, 7); }
          rects.add(r); cards.add(cd); onRack.add(true); tacs.add(null); handPos.add(-1);
          ry += rackStep;
        }
        for (int k = rack.size(); k < slots; k++) { paintEmptySlot(gr, new Rectangle(x, ry, CW, CH)); ry += rackStep; }
      }
      gr.dispose();
    }
    /**
     * A row along the battlefield (Mark, 5 Nov 2026: the hands were cramped in the column): the side's heading, its
     * Command cards and then its Tactician cards, left to right, or the Courier Rack. Cards sit side by side while there
     * is room, and overlap (each title still showing) when there is not.
     */
    void paintDetach(Graphics2D gr) { ccue.ui.HandDock.paintButton(gr, detachRect); }   // core's, Napoleonics' drawing since 16 Nov 2026
    /**
     * A window's cards (Mark, 10 Nov 2026: in a hand window the cards were sized by its height only, and grew too big and
     * overlapped): the size that fits all n in the w x h room, side by side in as many rows as suit the window's shape,
     * no larger than twice the band's. Below a readable size they keep it and overlap along each row (the hover zoom shows
     * a card whole). extraW: what a row needs besides its cards; rowExtra: what each row needs besides its cards' height.
     * Returns {card height, rows, cards per row, step from one card to the next along a row}.
     */
    /** The cards fitted to the hand's own window both ways (core CardSizes.winFit, from here; Mark, 31 Dec 2026). */
    int[] winFit(int n, int w, int h, int extraW, int rowExtra, int gapX, int gapY) {
      return ccue.ui.CardSizes.winFit(n, w, h, extraW, rowExtra, gapX, gapY, CW0, CH0, WIN_MAX_CH, WIN_MIN_CH);
    }
    void paintRow(Graphics2D gr, Game g) {
      final int W = getWidth(), y0 = 7;
      int CH = getHeight() - 14, CW = CH * CW0 / CH0;
      Side s = handSide(); Decision d = g.decision();
      int x = 8;
      if (rowShowsHand() && (role == 3 || role == 5) && !c.canAct(handSide())) return;   // not this player's hand: nothing shown
      if (rowShowsHand()) {
        List<Card> h = handShown(g, s);
        List<Tactician> th = sortedTacs(g.gmtDeck() ? withoutArmed(g, s, myTacticians(g, s), null) : Collections.<Tactician>emptyList(), s);
        if (role == 5 && "TAC".equals(only)) h = Collections.emptyList();   // the commander column's filter (showHandOnly)
        if (role == 5 && "CMD".equals(only)) th = Collections.emptyList();
        boolean playable = d != null && (d.kind == Kind.PLAY_CARD || handChoice(g, d, s)) && d.side == s && c.canAct(s);
        // the Tactician cards by the commander who holds them (Mark, 9 Nov 2026: in the 6- and 8-player formats they are
        // the Corps Commanders', not the CIC's): each seat's cards together, its name on a tab under the first
        Map<String, List<Tactician>> groups = new LinkedHashMap<>();
        if (!th.isEmpty()) for (Map.Entry<String, List<Tactician>> ge : tacGroups(g, s).entrySet()) { List<Tactician> l = withoutArmed(g, s, ge.getValue(), ge.getKey()); if (!l.isEmpty()) groups.put(ge.getKey(), l); }
        boolean label = groups.size() > 1 || (g.privateTac() && !groups.containsKey("CIC"));
        int n = h.size(), nt = th.size(), gap = nt > 0 && n > 0 ? 18 : 0, all = n + nt;
        List<Point> at = new ArrayList<>(); List<Boolean> groupStart = new ArrayList<>(); List<String> seatOf = new ArrayList<>();
        for (int k = 0; k < n; k++) { groupStart.add(false); seatOf.add(null); }
        for (Map.Entry<String, List<Tactician>> e : groups.entrySet()) for (int i = 0; i < e.getValue().size(); i++) { groupStart.add(i == 0); seatOf.add(e.getKey()); }
        int step, lift; List<Point> sepAt = new ArrayList<>();
        // where each card goes and the detach button: core HandStrip (Mark, 1 Jan 2027: "do make the hand window / panel
        // handling absolutely core"), Napoleonics' own numbers; v4's hand window keeps its own rows
        strip = null;
        if (!(role == 5 && fixed != null)) {
          ccue.ui.HandStrip.Spec sp = new ccue.ui.HandStrip.Spec(role == 5 ? ccue.ui.HandStrip.Kind.WINDOW : role == 3 ? ccue.ui.HandStrip.Kind.BAND : ccue.ui.HandStrip.Kind.ROW, W, getHeight());
          sp.cw0 = CW0; sp.ch0 = CH0;
          List<Integer> gs = new ArrayList<>(); gs.add(n); for (List<Tactician> l : groups.values()) gs.add(l.size()); sp.groups = gs;
          sp.button = role == 3 ? handDetach() : (role == 1 || role == 2) && c.canAct(handSide()) && handDetach();
          if (role == 5 && extras) { sp.handSize = Math.max(1, Math.max(n, winHandSize(g, s))); winOtherRows = ccue.ui.HandStrip.otherRows(gs, sp.handSize); }   // Command cards across the window's full width (core v0.248.0)
          strip = ccue.ui.HandStrip.layout(sp);
        }
        // heading: the side and its counts; not in the band under the side bars or its window (Mark, 9 Nov 2026: whose
        // hand it is and its counts are on the side bar already), where the cards start after the detach button
        if (role == 3 || role == 5 || (strip != null && strip.heading == null)) { if (Solo.cdg(g)) { gr.setColor(matColour(g, s, shownSolo(g, s).isCorps)); gr.fillRect(0, y0, 4, CH); } }   // the CDG mat's band
        else {
          int hw = 74;
          gr.setColor(BoardCanvas.forText(board.sideColor(s))); gr.fillRoundRect(x, y0, hw, CH, 8, 8);
          if (Solo.cdg(g)) { gr.setColor(matColour(g, s, shownSolo(g, s).isCorps)); gr.fillRoundRect(x, y0, 7, CH, 6, 6); }   // the CDG mat's band
          gr.setColor(Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 12));
          drawIn(gr, I18n.side(g, s), x, hw, y0 + CH / 2 - 8);
          gr.setFont(new Font("SansSerif", Font.PLAIN, 10));
          drawIn(gr, cdgHeading(g, s, h.size()), x, hw, y0 + CH / 2 + 8);
          if (!th.isEmpty()) drawIn(gr, I18n.t("ui.panel.tacticianHand", th.size()), x, hw, y0 + CH / 2 + 22);
        }
        if (role == 5 && fixed != null) {
          // v4's hand window: the Command cards along the top row, the Tactician cards in the rows under them, at the
          // window's zoom (its toolbar), from the top left; a row wraps where the window ends
          CH = (int) Math.round(V4_CH * v4Zoom); CW = CH * CW0 / CH0; step = CW + 4; lift = 8;
          int gx = 6, cy = 12, cx = gx;
          for (int i = 0; i < n; i++) { if (cx + CW > W - 4 && cx > gx) { cx = gx; cy += CH + 12; } at.add(new Point(cx, cy)); cx += step; }
          int ty = n > 0 ? cy + CH + 14 : cy; cx = gx;
          for (int i = n; i < all; i++) { if (cx + CW > W - 4 && cx > gx) { cx = gx; ty += CH + 12; } at.add(new Point(cx, ty)); cx += step; }
          winCW = CW;
        } else {
          CH = strip.ch; CW = strip.cw; step = strip.step; lift = strip.lift;
          for (Rectangle r : strip.cards) at.add(r.getLocation());
          sepAt.addAll(strip.separators);
          if (role == 5) { winNeed = strip.need; winCW = CW; }
        }
        for (Point sp : sepAt) { gr.setColor(new Color(255, 255, 255, 90)); gr.drawLine(sp.x, sp.y + 4, sp.x, sp.y + CH - 4); }
        // offered (Mark, 10 Nov 2026): a card playable on the selected unit, or now, is lifted with a gold bar under it; in
        // the window it is edged in gold instead of the bar, and the cards not offered are dimmed a little
        Set<Card> cmdOff = cmdOffered(d, s, h);
        int[] ord = handOrder(h, s);
        boolean up = tacFaceUp(s);
        Set<String> live = d == null ? Collections.<String>emptySet() : offeredNow(d);
        Set<String> lifted = liftedCards(g, d), armedNames = armedNames();
        boolean anyOffer = !cmdOff.isEmpty();
        final boolean cue = up && cueSide(d, s);   // the viewer's own face-up hand on his own decision only
        for (Tactician t : th) if (cue && (live.contains(t.name()) || lifted.contains(t.name()))) anyOffer = true;
        final boolean win = role == 5;
        for (int i = 0; i < all; i++) {
          Point p = at.get(i);
          int vis = i == all - 1 || at.get(i + 1).y != p.y ? CW : at.get(i + 1).x - p.x;   // the part not under the next card
          if (i < n) {
            int k = ord[i]; Card cd = h.get(k); boolean off = cmdOff.contains(cd);
            Rectangle r = new Rectangle(p.x, p.y - (off ? lift : isSelected(cd, k) ? 5 : 0), CW, CH);
            drawCard(gr, r, !v4Masked && (faceUp(s, cd) || po3Known(s, k)) ? CardFaces.image(cd) : CardFaces.back(), playable, isSelected(cd, k));
            if (!v4Masked && cd == Card.COUNTER_ATTACK && faceUp(s, cd)) counterTag(gr, r, vis, CH, g, s);   // what it would copy now
            if (!v4Masked) cdgSlot(gr, r, g, s, k);
            if (win) offerEdge(gr, r, off, anyOffer);
            // the gold bar under an offered card only in the side bar: in the window the gold edge shows it (Mark, 20 Nov
            // 2026: "the tacked on bit of yellow highlight isn't very pretty")
            if (off) { if (!win) offerMark(gr, r, false, vis); offer(gr, "C:" + k + ":" + cd.name(), r); }
            rects.add(r); cards.add(cd); onRack.add(false); tacs.add(null); handPos.add(k);
          } else {
            Tactician t = th.get(i - n);
            boolean lift1 = cue && lifted.contains(t.name()), gold = cue && (pickTac == t || armedNames.contains(t.name()));
            boolean hot = cue && (live.contains(t.name()) || lift1);   // offered: playable on the selected unit, or now (Mark, 9 and 10 Nov 2026)
            Rectangle r = new Rectangle(p.x, p.y - (hot || gold ? lift : 0), CW, CH);
            drawCard(gr, r, up && !v4Masked ? CardFaces.tactician(t) : CardFaces.tacticianBack(), hot || gold, gold);
            if (up && !v4Masked) drawHelp(gr, r, vis, CH);
            if (win) offerEdge(gr, r, hot && !gold, anyOffer && !gold);
            if (hot) { if (!win) offerMark(gr, r, false, vis); offer(gr, "T:" + t.name(), r); }
            rects.add(r); cards.add(null); onRack.add(false); tacs.add(t); handPos.add(-1);
          }
        }
        if (label) for (int i = n; i < all; i++) if (groupStart.get(i)) {   // each seat's name on a tab, over its group's cards
          String sl = I18n.t("ui.seatShort." + seatOf.get(i)); Rectangle r = rects.get(i);
          gr.setFont(new Font("SansSerif", Font.BOLD, 10)); FontMetrics fm = gr.getFontMetrics();
          int lw = fm.stringWidth(sl) + 10, ly = r.y + CH - 16;
          gr.setColor(new Color(20, 24, 18, 215)); gr.fillRoundRect(r.x + 2, ly, lw, 14, 6, 6);
          gr.setColor(new Color(240, 220, 160)); gr.drawString(sl, r.x + 7, ly + 11);
        }
      } else {
        List<Card> rack = g.rack(); int slots = Math.max(g.rackSlots(), rack.size()); if (slots == 0) return;
        // the Courier Rack as the game's own (Mark, 5 Nov 2026): a dark C&C Napoleonics blue rack, its name in gold
        // script on the base; the cards stand in it, a little shorter so the base shows
        boolean choosing = d != null && d.kind == Kind.CHOOSE_CARD && c.canAct(d.side) && !d.cards.isEmpty() && rack.containsAll(d.cards);
        // in its own window the name is on the window's blue banner, not on a base under the cards (Mark, 9 Nov 2026: room)
        final boolean inWin = role == 6;
        final int base = inWin ? 6 : 20, pad = 8, n = rack.size();
        // five slots, empty ones shown, so the rack reads as the physical one (Mark, 9 Nov 2026)
        List<Rectangle> at = new ArrayList<>();
        if (inWin) {   // its own window: the slots fitted to the window both ways, a tray to each row (Mark, 10 Nov 2026)
          final int gapY = 8, rowExtra = 8 + base;
          int[] f = winFit(slots, W - 16, getHeight() - 8, 2 * pad + 3, rowExtra, 6, gapY);
          int RH = f[0], RW = RH * CW0 / CH0, step = f[3], rows = f[1], cols = f[2];
          int blockW = (Math.min(cols, slots) - 1) * step + RW + 2 * pad + 3, blockH = rows * (RH + rowExtra) + (rows - 1) * gapY;
          int bx = 8 + Math.max(0, (W - 16 - blockW) / 2), by = 4 + Math.max(0, (getHeight() - 8 - blockH) / 2);
          for (int rw = 0; rw < rows; rw++) {
            int inRow = Math.min(cols, slots - rw * cols); if (inRow <= 0) break;
            int ty = by + rw * (RH + rowExtra + gapY);
            paintRackTray(gr, new Rectangle(bx, ty, 2 * pad + (inRow - 1) * step + RW + 3, RH + rowExtra), base + 3, null);
            for (int k = 0; k < inRow; k++) at.add(new Rectangle(bx + pad + k * step, ty + 4, RW, RH));
          }
          winCW = RW;
        } else {
          final int RH = CH - base, RW = RH * CW0 / CH0;
          int avail = W - x - 8 - 2 * pad;
          int step = slots <= 1 ? RW + 6 : Math.max(16, Math.min(RW + 6, (avail - RW) / (slots - 1)));
          int trayW = Math.max(150, 2 * pad + (slots - 1) * step + RW + 3);
          paintRackTray(gr, new Rectangle(x, y0 - 4, trayW, CH + 8), base + 3, I18n.t("ui.panel.rack"));
          for (int k = 0; k < slots; k++) at.add(new Rectangle(x + pad + k * step, y0, RW, RH));
        }
        for (int k = 0; k < n; k++) {
          Card cd = rack.get(k); Rectangle r = at.get(k);
          boolean can = choosing && d.cards.contains(cd);
          drawCard(gr, r, CardFaces.image(cd), can, false);
          if (choosing && !can) { gr.setColor(new Color(0, 0, 0, 120)); gr.fillRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
          rects.add(r); cards.add(cd); onRack.add(true); tacs.add(null); handPos.add(-1);
        }
        for (int k = n; k < slots; k++) paintEmptySlot(gr, at.get(k));
      }
    }
    /** In the hand's window, while cards are offered: the offered ones edged in gold, the others dimmed a little. */
    void offerEdge(Graphics2D gr, Rectangle r, boolean offered, boolean dimOthers) {
      if (offered) { gr.setColor(GOLD); gr.setStroke(new BasicStroke(3f)); gr.drawRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
      else if (dimOthers) { gr.setColor(new Color(0, 0, 0, 85)); gr.fillRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
    }
    /** An empty Courier Rack slot: a recessed card-shaped well. */
    void paintEmptySlot(Graphics2D gr, Rectangle r) {
      Graphics2D t = (Graphics2D) gr.create();
      t.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      t.setColor(new Color(0, 0, 0, 70)); t.fillRoundRect(r.x, r.y, r.width, r.height, 7, 7);
      t.setColor(new Color(255, 255, 255, 45)); t.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 4f, 4f }, 0f));
      t.drawRoundRect(r.x + 1, r.y + 1, r.width - 3, r.height - 3, 7, 7);
      t.dispose();
    }
    /** The Courier Rack: a dark blue rack (the C&C Napoleonics box blue) with a base strip, its name in gold script. */
    void paintRackTray(Graphics2D gr, Rectangle r, int baseH, String name) {
      Graphics2D t = (Graphics2D) gr.create();
      t.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      t.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      t.setColor(new Color(0, 0, 0, 80)); t.fillRoundRect(r.x + 2, r.y + 3, r.width, r.height, 10, 10);
      t.setPaint(new GradientPaint(0, r.y, RACK_BLUE.brighter(), 0, r.y + r.height, RACK_BLUE.darker()));
      t.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
      int by = r.y + r.height - baseH;   // the base, a shade darker with a lit lip
      t.setPaint(new GradientPaint(0, by, RACK_BLUE, 0, by + baseH, RACK_BLUE.darker().darker()));
      t.fillRoundRect(r.x, by, r.width, baseH, 10, 10);
      t.setColor(new Color(255, 255, 255, 60)); t.drawLine(r.x + 4, by, r.x + r.width - 5, by);
      t.setColor(new Color(0x0a1430)); t.drawRoundRect(r.x, r.y, r.width - 1, r.height - 1, 10, 10);
      if (name == null) { t.dispose(); return; }
      Font f = rackFont().deriveFont((float) Math.max(9, baseH - 7));
      t.setFont(f);
      while (t.getFontMetrics().stringWidth(name) > r.width - 12 && t.getFont().getSize2D() > 8) t.setFont(t.getFont().deriveFont(t.getFont().getSize2D() - 0.5f));
      FontMetrics fm = t.getFontMetrics();
      int tx = r.x + (r.width - fm.stringWidth(name)) / 2, ty = r.y + r.height - fm.getDescent() - 3;   // on the bottom edge, clear of the cards (Mark, 9 Nov 2026)
      t.setColor(new Color(0, 0, 0, 140)); t.drawString(name, tx + 1, ty + 1);
      t.setColor(RACK_GOLD); t.drawString(name, tx, ty);
      t.dispose();
    }
    /** Text centred in a box of width w at x, shrunk to fit. */
    void drawIn(Graphics2D gr, String t, int x, int w, int y) {
      Font f = gr.getFont();
      while (gr.getFontMetrics().stringWidth(t) > w - 8 && gr.getFont().getSize2D() > 7) gr.setFont(gr.getFont().deriveFont(gr.getFont().getSize2D() - 0.5f));
      gr.drawString(t, x + (w - gr.getFontMetrics().stringWidth(t)) / 2, y);
      gr.setFont(f);
    }
    void drawCard(Graphics2D gr, Rectangle r, BufferedImage im, boolean hot, boolean sel) {
      gr.setColor(new Color(0, 0, 0, 90)); gr.fillRoundRect(r.x + 3, r.y + 3, r.width, r.height, 7, 7);
      if (im != null) gr.drawImage(im, r.x, r.y, r.width, r.height, null);
      if (hot) { gr.setColor(sel ? GOLD : new Color(255, 255, 255, 140)); gr.setStroke(new BasicStroke(sel ? 4f : 1.5f)); gr.drawRoundRect(r.x, r.y, r.width, r.height, 7, 7); }
    }
    /**
     * A Counter-Attack in the hand tagged with the card it would copy now (Mark, 3 Dec 2026: "not easy to see what card is
     * available for counter attack"), in the overprint's light blue, inside the part of the card left in sight by the cards
     * over it (visW x visH from its top left): on its picture when most of the card shows, else at the foot of what shows.
     * The name wraps to a second line rather than being cut. Nothing when the Counter-Attack overprint is Off.
     */
    void counterTag(Graphics2D g0, Rectangle r, int visW, int visH, ccnue.engine.Game g, Side s) {
      String name = CardFaces.counterTag(g, s); if (name == null) return;
      visW = Math.max(20, Math.min(visW, r.width)); visH = Math.max(14, Math.min(visH, r.height));
      Graphics2D gr = (Graphics2D) g0.create();
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      float avail = visW - 8;
      Font f = new Font("Serif", Font.BOLD | Font.ITALIC, Math.max(11, r.height / 9));
      FontMetrics fm = gr.getFontMetrics(f);
      while (fm.stringWidth(name) > avail && f.getSize2D() > 10) { f = f.deriveFont(f.getSize2D() - 0.5f); fm = gr.getFontMetrics(f); }
      List<String> lines = new ArrayList<>(); lines.add(name);
      if (fm.stringWidth(name) > avail) {   // wrap, never truncate: words to as many lines as they need
        lines.clear(); StringBuilder ln = new StringBuilder();
        for (String w : name.split(" ")) {
          if (ln.length() > 0 && fm.stringWidth(ln + " " + w) > avail) { lines.add(ln.toString()); ln.setLength(0); }
          if (ln.length() > 0) ln.append(' '); ln.append(w);
        }
        if (ln.length() > 0) lines.add(ln.toString());
        while (lines.size() * fm.getHeight() + 4 > visH && f.getSize2D() > 7) { f = f.deriveFont(f.getSize2D() - 0.5f); fm = gr.getFontMetrics(f); }
      }
      int lh = fm.getHeight(), bh = lh * lines.size() + 4, bw = 0;
      for (String l : lines) bw = Math.max(bw, fm.stringWidth(l));
      bw += 10;
      int top = visH >= r.height / 2 ? r.y + (int) (visH * 0.62) - bh / 2 : r.y + visH - bh - 1;
      top = Math.max(r.y + 1, Math.min(top, r.y + visH - bh - 1));
      int left = r.x + Math.max(1, (visW - bw) / 2);
      gr.setColor(new Color(255, 255, 255, 175)); gr.fillRoundRect(left, top, bw, bh, 8, 8);
      gr.setColor(CardFaces.OVER_EDGE); gr.setStroke(new BasicStroke(1f)); gr.drawRoundRect(left, top, bw, bh, 8, 8);
      float stroke = Math.max(1.6f, f.getSize2D() / 8f);
      int y = top + 2 + fm.getAscent();
      for (String l : lines) { CardFaces.outline(gr, l, f, left + (bw - fm.stringWidth(l)) / 2f, y, stroke); y += lh; }
      gr.dispose();
    }
    void drawFit(Graphics2D gr, String t, int y) {
      Font f = gr.getFont();
      int W = getWidth();
      while (gr.getFontMetrics().stringWidth(t) > W - 12 && gr.getFont().getSize2D() > 7) gr.setFont(gr.getFont().deriveFont(gr.getFont().getSize2D() - 0.5f));
      gr.drawString(t, (W - gr.getFontMetrics().stringWidth(t)) / 2, y);
      gr.setFont(f);
    }
  }

  /** Tactician hands are hidden from the opponent; in solo the side's own cards show while it decides, or always with
   *  the "show both hands" option. */
  /** The side's Tactician cards shown here: with private hands, those of the seats this player plays. */
  /** A choice of a card from side s's own hand (a discard: Napoleon, Iconic; a Scout keep; GX01's deal), not from the rack. */
  static boolean handChoice(Game g, Decision d, Side s) {
    if (d == null || d.kind != Kind.CHOOSE_CARD || d.side != s || d.cards.isEmpty()) return false;
    List<Card> a = new ArrayList<>(d.cards), b = new ArrayList<>(g.hand(s)); Collections.sort(a); Collections.sort(b);
    return a.equals(b);
  }
  /** The local player's Tactician cards, by the seat holding them (seat order); one "CIC" group when they are not split. */
  Map<String, List<Tactician>> tacGroups(Game g, Side s) {
    Map<String, List<Tactician>> m = new LinkedHashMap<>();
    if (!g.privateTac()) { m.put("CIC", g.tacticianHand(s)); return m; }
    for (String seat : g.tacPlaySeats()) if (c.holdsSeat(s, seat)) { List<Tactician> l = g.tacticianHand(s, seat); if (!l.isEmpty()) m.put(seat, l); }
    return m;
  }
  /** The order a hand is shown in (SORT_HAND): section cards by section, left to right, then by the units they order;
   *  then the others by name. Only a hand all face up to its viewer: otherwise as held. */
  int[] handOrder(List<Card> h, Side s) {
    Integer[] o = new Integer[h.size()]; for (int i = 0; i < o.length; i++) o[i] = i;
    boolean up = ViewOptions.on(ViewOptions.Opt.SORT_HAND) && !h.isEmpty();
    for (Card cd : h) if (!faceUp(s, cd)) up = false;
    // core HandOrder, as every UE game (Mark, 31 Dec 2026: cards for more than one section "By name", no longer by strength)
    if (up) {
      List<Integer> l = ccue.engine.HandOrder.sort(Arrays.asList(o), i -> handCard(h.get(i)));
      for (int i = 0; i < o.length; i++) o[i] = l.get(i);
    }
    int[] r = new int[o.length]; for (int i = 0; i < o.length; i++) r[i] = o[i]; return r;
  }
  /** A Command card as core HandOrder sees it: one section (left, centre, right) with its orders, more than one section,
   *  or a card for no one section. */
  static ccue.engine.HandOrder.Card handCard(Card c) {
    int rank = sectionRank(c); String n = I18n.card(c);
    if (rank < 3) return ccue.engine.HandOrder.Card.section(ccue.engine.HandOrder.Section.values()[rank], strength(c), n);
    return rank == 3 ? ccue.engine.HandOrder.Card.multi(n) : ccue.engine.HandOrder.Card.tactic(n);
  }
  static int sectionRank(Card c) {
    if (!c.section) return 9;
    int best = -1, rank = 9, k = 0;
    for (Board.Flank f : new Board.Flank[] { Board.Flank.LEFT, Board.Flank.CENTER, Board.Flank.RIGHT }) { if (c.orders(f) > best) { best = c.orders(f); rank = k; } k++; }
    int on = 0; for (Board.Flank f : Board.Flank.values()) if (c.orders(f) > 0) on++;
    return on > 1 ? 3 : rank;   // a card for more than one section after the single sections
  }
  static int strength(Card c) { int n = 0; for (Board.Flank f : Board.Flank.values()) n += c.orders(f); return n; }
  List<Tactician> sortedTacs(List<Tactician> th, Side s) {
    if (!ViewOptions.on(ViewOptions.Opt.SORT_HAND) || th.size() < 2 || !tacFaceUp(s)) return th;
    List<Tactician> l = new ArrayList<>(th); l.sort(Comparator.comparing(t -> I18n.text().tactician(t))); return l;
  }
  List<Tactician> myTacticians(Game g, Side s) {
    if (!passPlayShows(s)) return Collections.emptyList();   // pass and play: the other side's cards are not drawn at all
    if (!g.privateTac()) return g.tacticianHand(s);
    List<Tactician> l = new ArrayList<>();
    for (String seat : g.tacPlaySeats()) if (c.holdsSeat(s, seat)) l.addAll(g.tacticianHand(s, seat));
    return l;
  }
  boolean tacFaceUp(Side s) {
    Game g = c.game(); if (g == null || !c.canAct(s)) return false;
    if (passPlay()) return handOver().mayShow(s.name());
    if (!(c.canAct(Side.TOP) && c.canAct(Side.BOTTOM))) return true;
    if (ViewOptions.on(ViewOptions.Opt.SOLO_SHOW_HANDS)) return true;
    Decision d = g.decision();
    return d != null && (d.side == s || (d.side == null && g.active() == s));
  }
  /** How to play Tactician card t in the module (the "?" on the card): when, then what to click, in what order. */
  JComponent tacHelp(Tactician t) {
    Game g = c.game();
    Text x = I18n.text();
    Object[] a = { x.card(Card.ELAN), x.card(Card.RALLY), x.card(Card.BOMBARD), x.card(Card.FIRE_AND_HOLD), x.card(Card.LA_GRANDE_MANOEUVRE),
      I18n.t("ui.panel.endTurnPlay", x.tactician(t)), I18n.t("ui.panel.finishCombat") };
    String when = g == null ? "" : I18n.t("ui.tacWhen." + g.tacPhase(t)) + "<br><br>";
    JLabel l = new JLabel("<html><div style='width:300px'><b>" + esc(x.tactician(t)) + "</b><br><br>" + when + I18n.t("ui.tacHow." + t.name(), a)
        + "<br><br><i>" + I18n.t("ui.tacWhen.default") + "</i></div></html>");
    l.setOpaque(true); l.setBackground(new Color(0x2a1d0a)); l.setForeground(new Color(250, 230, 170));
    l.setFont(new Font("SansSerif", Font.PLAIN, 12)); l.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(240, 200, 60)), BorderFactory.createEmptyBorder(8, 10, 9, 10)));
    return l;
  }
  /** The Tactician cards the current decision lets its side play now (from its "TAC:CARD[:piece]" options). */
  Set<String> playableNow(Decision d) {
    Set<String> r = new HashSet<>();
    for (String o : myOpts(d)) if (o.startsWith("TAC:") || o.startsWith("DEFAULT:") || o.startsWith("TAKE:")) r.add(bare(o).split(":")[1]);
    return r;
  }
  /**
   * The Tactician cards shown as offered now (the prompt's card faces, the gold edge in the hand). At the end of the turn
   * (Mark, 1 Dec 2026: "hide end turn Tactician cards that are only usable for Default Action - it is the Default Action
   * button that should present the possible cards. Normal end turn Tactician cards are presented for their normal action
   * alongside the Default action button and convert to Default action alongside the other cards IF default action is
   * pressed"): before Default Action… only the cards with an action of their own; after it, every card that may be
   * given up for the Default Action. Elsewhere, every card playable now.
   */
  Set<String> offeredNow(Decision d) {
    if (highlightTac != null && live(d, highlightTac)) return new HashSet<>(Collections.singleton(highlightTac.name()));   // activated: only it
    if (!endTurnWindow(d)) return playableNow(d);
    Tactician du = defaultInUse(d); if (du != null) return new HashSet<>(Collections.singleton(du.name()));
    Set<String> r = new HashSet<>();
    for (String o : myOpts(d)) { String[] p = bare(o).split(":"); if (p.length < 2) continue;
      if (defaultMode ? p[0].equals("DEFAULT") : (p[0].equals("TAC") || p[0].equals("TAKE"))) r.add(p[1]); }
    if (!defaultMode && highlightTac != null && defaultChosen) r.add(highlightTac.name());   // the card picked for its Default Action stays lit
    return r;
  }
  /** The end-of-turn Tactician window, on this player's own decision. */
  boolean endTurnWindow(Decision d) { return d != null && d.msg != null && "prompt.tactician.END_TURN".equals(d.msg.key) && d.side != null && c.canAct(d.side); }
  /** An option without the seat it belongs to ("TAC:CARD:12@L" -> "TAC:CARD:12"). */
  public static String bare(String o) { int i = o.indexOf('@'); return i < 0 ? o : o.substring(0, i); }
  /** The decision's options this player may take: with private Tactician hands, only his own seats' cards. */
  /** Is the First Strike button in the prompt now, for hand s (its holder, face up)? Not while a solo game's random
   *  First Strike has chosen not to play it (the button is hidden then). */
  boolean firstStrikeButtonShows(Game g, Decision d, Side s) {
    if (g == null || d == null || s == null || d.side != s || !c.canAct(s) || replayView) return false;
    if (!myOpts(d).contains("FIRST_STRIKE") || !g.hand(s).contains(Card.FIRST_STRIKE) || !faceUp(s, Card.FIRST_STRIKE)) return false;
    boolean solo = c.canAct(Side.TOP) && c.canAct(Side.BOTTOM);
    boolean soloRandom = solo && !Solo.cdg(g) && d.side != g.active() && ViewOptions.on(ViewOptions.Opt.SOLO_RANDOM_FIRST_STRIKE);
    return !soloRandom;   // the random roll plays it or hides the button: no button to stand for
  }
  public List<String> myOpts(Decision d) {
    List<String> l = new ArrayList<>();
    for (String o : d.options) { int i = o.indexOf('@'); if (i < 0 || d.side == null || c.holdsSeat(d.side, o.substring(i + 1))) l.add(o); }
    return l;
  }
  /** Clicking a Tactician card: play it if the decision offers it (one target: at once; several: the prompt's buttons). */
  /** A game in progress takes the newer rule handling at the start of the next turn of the player who opens it (logged). */
  int upgradeAsked = -1;
  void autoUpgrade() {
    Game g = c.game(); if (g == null || replayView) return;
    Decision d = g.decision();
    if (d == null || d.kind != Kind.PLAY_CARD || d.side == null || !c.canAct(d.side) || g.historySize() == upgradeAsked) return;
    List<String> miss = g.missingUpgrades(); if (miss.isEmpty()) return;
    upgradeAsked = g.historySize();
    List<String> args = new ArrayList<>(); args.add("ALL"); args.add("UPGRADE"); args.addAll(miss);
    SwingUtilities.invokeLater(() -> { Game g2 = c.game(); if (g2 != null && g2.historySize() == upgradeAsked && !g2.missingUpgrades().isEmpty()) act(new Action(Action.Type.SETTING, args.toArray(new String[0]))); });
  }
  // ---------------------------------------------------------------- Tactician cards played in place (#128, #129)
  /** Cards armed on units (piece id -> the option to play when its window comes), for this turn; and the card picked
   *  first, whose eligible units are highlighted on the battlefield. Local to this player's screen until played. */
  /** Command cards dropped on a section of the battlefield, until their section is asked (EPIC). */
  final Map<Card, Board.Flank> dropSection = new HashMap<>();
  /** Force March outside Epic: the section chosen on the card as it was played, and the turn, until its section is asked. */
  Object[] marchPick;
  /** The history size at which the timeline roll was sent by itself (once per decision). */
  int timelineRolledAt = -1;
  /** Looks again, a moment later, whether the dice on the board have been seen and the timeline roll may be made. */
  final javax.swing.Timer timelineWait = new javax.swing.Timer(300, e -> { ((javax.swing.Timer) e.getSource()).stop(); refresh(); });
  final Map<Integer, String> armed = new LinkedHashMap<>(); int armedTurn = -1; Tactician pickTac;
  boolean inPlaceOn() { return ViewOptions.on(ViewOptions.Opt.TAC_IN_PLACE); }
  /** An undo takes back the steps a card waiting on its unit was set for (Mark, 17 Nov 2026, Czarnowo [t3.3.62]: Superb
   *  Infantry Training's marker stayed on the unit after its move was undone, though the card could no longer be played
   *  there): the cards waiting on units go back to the hand, to be set again. */
  int armedHist = -1;
  void armedUndoCheck(Game g) {
    int h = g.historySize();
    // the window's step reached again after an undo is answered again (Mark, 1 Dec 2026: a fire undone and declared again
    // with Superb Infantry Training set on it stopped at the window instead of playing the card)
    if (armedHist >= 0 && h < armedHist) autoAnswered = -1;
    if (armedHist >= 0 && h < armedHist && !armed.isEmpty()) {
      for (String o : armed.values()) { try { note(I18n.t("ui.panel.tacUndo", I18n.text().tactician(Tactician.valueOf(bare(o).split(":")[1])))); } catch (RuntimeException ignored) { } }
      armed.clear(); justPlayed.clear(); pickTac = null;
    }
    armedHist = h;
  }
  void armedTurnCheck(Game g) { if (g.turnNumber() != armedTurn) { armed.clear(); justPlayed.clear(); pickTac = null; armedTurn = g.turnNumber(); } }
  /** The units this card could be played on now (for the card-first pick), as piece id -> option. */
  Map<Integer, String> inPlaceUnits(Game g, Decision d, Tactician t) {
    Map<Integer, String> m = new LinkedHashMap<>();
    if (d == null || d.side == null || !c.canAct(d.side) || (d.kind != Kind.ORDER && d.kind != Kind.COMBAT && d.kind != Kind.MOVE)) return m;
    for (Piece p : g.pieces()) {
      if (p.side != d.side || p.gone || p.hex == null) continue;
      for (String o : g.tacInPlace(d.side, p)) if (bare(o).split(":")[1].equals(t.name()) && c.holdsSeat(d.side, o.indexOf('@') < 0 ? "CIC" : o.substring(o.indexOf('@') + 1))) { m.put(p.id, o); break; }
    }
    return m;
  }
  /** The cards lifted in the hand now: for the selected unit in combat, else any card with a unit to go on. */
  Set<String> liftedCards(Game g, Decision d) {
    Set<String> r = new HashSet<>();
    if (highlightTac != null && live(d, highlightTac)) { r.add(highlightTac.name()); return r; }   // activated: raised in the hand (core standard, Mark 1 Dec 2026)
    if (pickTac != null) { r.add(pickTac.name()); return r; }
    if (!inPlaceOn() || d == null || d.side == null || !c.canAct(d.side) || (d.kind != Kind.ORDER && d.kind != Kind.COMBAT && d.kind != Kind.MOVE)) return r;
    armedTurnCheck(g);
    // only this player's own seats' cards (EPIC 6 and 8 players, private hands): a seat-mate's card is not his to see
    if ((d.kind == Kind.COMBAT || d.kind == Kind.MOVE) && board.selected != null) { for (String o : g.tacInPlace(d.side, g.piece(board.selected))) if (mySeatOpt(d.side, o)) r.add(bare(o).split(":")[1]); return r; }
    if (d.kind == Kind.MOVE) { Piece jm = g.iflJustMoved(d.side); justMovedId = jm == null ? -1 : jm.id; }
    for (Piece p : g.pieces()) if (p.side == d.side && !p.gone && p.hex != null) for (String o : g.tacInPlace(d.side, p)) if (mySeatOpt(d.side, o) && !selectedOnly(d, o)) r.add(bare(o).split(":")[1]);
    return r;
  }
  /** Infantry Forward Leader while moving: only on the unit picked up to move (Mark, 11 Nov 2026), so not lifted or
   *  played from the hand without a unit selected. */
  static boolean selectedOnly(Decision d, String o) { return d.kind == Kind.MOVE && bare(o).split(":")[1].equals(Tactician.INFANTRY_FORWARD_LEADER.name()) && !o.endsWith(":" + justMovedId); }
  /** The unit that has just moved and may still have IFL played on it (IFL_ENGINE), or -1: refreshed with the panel. */
  static int justMovedId = -1;
  /** IFL on the unit that has just moved (Mark: "even if it has started moving"): played, and the unit picked up again so
   *  its onward hexes show. Returns whether it was. */
  boolean iflOnJustMoved(Game g, Decision d, Tactician t) {
    if (d == null || d.kind != Kind.MOVE || t != Tactician.INFANTRY_FORWARD_LEADER || d.side == null) return false;
    Piece p = g.iflJustMoved(d.side); if (p == null) return false;
    if (board.selected != null && board.selected != p.id && board.pendingHex != null) return false;   // another unit picked up and moving
    for (String o : g.tacDuringMove(d.side)) if (bare(o).equals("TAC:INFANTRY_FORWARD_LEADER:" + p.id) && mySeatOpt(d.side, o)) {
      board.commitPending(); pickTac = null;
      act(new Action(Action.Type.RESPOND, o));
      Decision n = c.game().decision();
      if (n != null && n.kind == Kind.MOVE && n.pieces.contains(p.id)) board.selected = p.id;
      refresh(); board.repaint(); return true;
    }
    return false;
  }
  /** An option ("TAC:CARD:12@L") of one of this player's own seats. */
  boolean mySeatOpt(Side s, String o) { int i = o.indexOf('@'); return i < 0 || c.holdsSeat(s, o.substring(i + 1)); }
  /** A Tactician card dragged from the hand onto the battlefield: played on the unit there when it may go on it now
   *  (IFL on the unit that has just moved, Mark 11 Nov 2026; any card playable on that unit at once). */
  public boolean dropTactician(Tactician t, Point boardPoint) {
    Game g = c.game(); if (g == null) return false; Decision d = g.decision();
    if (d == null || d.side == null || !c.canAct(d.side)) return false;
    Board.Hex h = board.hexAt(boardPoint); if (h == null) return false;
    Piece u = g.unitAt(h); if (u == null || u.side != d.side) return false;
    if (t == Tactician.INFANTRY_FORWARD_LEADER && d.kind == Kind.MOVE) {
      Piece jm = g.iflJustMoved(d.side);
      if (jm != null && jm.id == u.id) return iflOnJustMoved(g, d, t);
      if (u.moved == 0) { board.selected = u.id; }   // the unit dropped on is the one picked up to move
    }
    for (String o : g.tacInPlace(d.side, u)) if (bare(o).split(":")[1].equals(t.name()) && mySeatOpt(d.side, o)) {
      if (playNow(g, d, o)) { if (t == Tactician.INFANTRY_FORWARD_LEADER) { board.selected = u.id; board.repaint(); } return true; }
      armed.put(u.id, o); armNote(g, t, u.id, true); refresh(); board.repaint(); return true;
    }
    return false;
  }
  /** A Tactician card clicked in the hand while ordering or in combat: arm it on the selected unit, or pick it so its units light up. */
  boolean inPlaceClick(Game g, Decision d, Tactician t) {
    if (!inPlaceOn() || d == null || (d.kind != Kind.ORDER && d.kind != Kind.COMBAT && d.kind != Kind.MOVE)) return false;
    armedTurnCheck(g);
    if (!liftedCards(g, d).contains(t.name())) { boolean wasArmed = armed.values().removeIf(o -> bare(o).split(":")[1].equals(t.name())); if (wasArmed) { refresh(); return true; } return false; }
    if ((d.kind == Kind.COMBAT || d.kind == Kind.MOVE) && board.selected != null) {
      for (String o : g.tacInPlace(d.side, g.piece(board.selected))) if (bare(o).split(":")[1].equals(t.name())) {
        if (playNow(g, d, o)) return true;   // Light Infantry Skirmish on the unit picked up to move (#164)
        if (o.equals(armed.get(board.selected))) { armed.remove(board.selected); armNote(g, t, board.selected, false); } else { armed.values().removeIf(x -> bare(x).split(":")[1].equals(t.name()) && countHeld(g, d.side, t) <= 1); armed.put(board.selected, o); armNote(g, t, board.selected, true); }
        pickTac = null; refresh(); board.repaint(); return true;
      }
    }
    if (d.kind == Kind.MOVE && t == Tactician.INFANTRY_FORWARD_LEADER) { if (iflOnJustMoved(g, d, t)) return true; flash(I18n.t("ui.panel.iflPickUnit")); return true; }   // on the unit picked up, or the one that has just moved
    if (d.kind != Kind.COMBAT && pickTac != t) {   // while ordering or moving, a card with only one unit to go on is armed on it (or played) at once (#164)
      Map<Integer, String> units = inPlaceUnits(g, d, t);
      if (units.size() == 1) {
        Map.Entry<Integer, String> e = units.entrySet().iterator().next();
        if (playNow(g, d, e.getValue())) return true;
        if (e.getValue().equals(armed.get(e.getKey()))) { armed.remove(e.getKey()); armNote(g, t, e.getKey(), false); }   // clicked again: taken back
        else { armed.values().removeIf(x -> bare(x).split(":")[1].equals(t.name()) && countHeld(g, d.side, t) <= 1); armed.put(e.getKey(), e.getValue()); armNote(g, t, e.getKey(), true); }
        pickTac = null; refresh(); board.repaint(); return true;
      }
    }
    pickTac = pickTac == t ? null : t; refresh(); board.repaint(); return true;
  }
  /** A card played at once rather than armed for a window (Light Infantry Skirmish while moving or before the first
   *  combat, #164): played now; returns whether it was. */
  boolean playNow(Game g, Decision d, String o) {
    if (d == null || d.side == null || !g.tacDuringMove(d.side).contains(o)) return false;
    pickTac = null; act(new Action(Action.Type.RESPOND, o)); board.repaint(); return true;
  }
  /**
   * The hand as shown: a card set on a unit is on the battlefield, not in the hand (Mark, 14 Nov 2026: "a played
   * tactician card (marking a unit) should not also appear in the hand"). One copy for each card set on a unit of side s
   * (of that seat, when seat is given).
   */
  List<Tactician> withoutArmed(Game g, Side s, List<Tactician> hand, String seat) {
    if (armed.isEmpty()) return hand;
    List<Tactician> r = new ArrayList<>(hand);
    for (Map.Entry<Integer, String> e : armed.entrySet()) {
      Piece p = g.piece(e.getKey()); if (p == null || p.side != s) continue;
      String o = e.getValue(); String st = o.indexOf('@') < 0 ? "CIC" : o.substring(o.indexOf('@') + 1);
      if (seat != null && !seat.equals(st)) continue;
      try { r.remove(Tactician.valueOf(bare(o).split(":")[1])); } catch (RuntimeException ignored) { }
    }
    return r;
  }
  /** Options the window has just played from the armed cards (their cards stay on the units for the roll). */
  final Set<String> justPlayed = new HashSet<>();
  /** Where the card last pressed in the hand was (screen coordinates), and when: a card set on a unit flies from there. */
  Point tacFromScreen; long tacFromAt;
  /** The board point (unscaled) a card set now flies from: the hand card just pressed, else its player's edge (null). */
  java.awt.geom.Point2D tacFrom() {
    if (tacFromScreen == null || Clock.now() - tacFromAt > 3000 || !board.isShowing()) return null;
    Point q = new Point(tacFromScreen); SwingUtilities.convertPointFromScreen(q, board);
    return board.toBoard(q.x, q.y);
  }
  /** The cards on units, kept by the battlefield's card plays. */
  void syncArmedCards(Game g) {
    board.plays.syncLocal(g, armed, justPlayed, tacFrom());
    tacFromScreen = null;
  }
  /** A card waiting on its unit, clicked there: back to the hand. */
  boolean takeBack(int unit) {
    Game g = c.game(); String o = armed.get(unit); if (g == null || o == null) return false;
    armed.remove(unit);
    try { armNote(g, Tactician.valueOf(bare(o).split(":")[1]), unit, false); } catch (RuntimeException ignored) { }
    refresh(); board.repaint(); return true;
  }
  /** Changing the combat (another unit picked to battle) sends the cards waiting on other units back to the hand (Mark,
   *  14 Nov 2026). Deselecting does not: the attack itself deselects the unit before its window comes. */
  Integer combatSel;
  void resetArmedOnCombatChange(Game g) {
    Decision d = g.decision(); Integer sel = board.selected;
    if (d == null || d.kind != Kind.COMBAT || d.side == null || !c.canAct(d.side)) { combatSel = null; return; }
    if (sel == null || sel.equals(combatSel)) return;
    combatSel = sel;
    Iterator<Map.Entry<Integer, String>> it = armed.entrySet().iterator();
    while (it.hasNext()) {
      Map.Entry<Integer, String> e = it.next();
      if (e.getKey().equals(sel)) continue;
      it.remove();
      try { note(I18n.t("ui.panel.tacReset", I18n.text().tactician(Tactician.valueOf(bare(e.getValue()).split(":")[1])))); } catch (RuntimeException ignored) { }
    }
  }
  /** Take Command (Mark, 15 Nov 2026): once the Leader is ordered, the units of his command are ordered with him when
   *  there is no choice (all that could join fit). Once per group: taking one back is not undone by this. */
  int tcChecked = -1; String tcAutoKey;
  void autoTakeCommand(Game g) {
    Decision d = g.decision();
    if (d == null || d.kind != Kind.ORDER || !c.canAct(d.side) || c.replayingLog() || g.historySize() == tcChecked) return;
    tcChecked = g.historySize();
    List<Integer> grp = g.takeCommandGroup(); if (grp.isEmpty()) return;
    String key = g.turn() + ":" + grp; if (key.equals(tcAutoKey)) return; tcAutoKey = key;
    SwingUtilities.invokeLater(() -> { for (int id : grp) { Decision now = c.game().decision(); if (now == null || now.kind != Kind.ORDER || !now.pieces.contains(id)) break; act(new Action(Action.Type.ORDER, String.valueOf(id))); } });
  }
  /** The card armed on this unit (played with its attack), if any. */
  Tactician armedFor(int unitId) {
    String o = armed.get(unitId); if (o == null) return null;
    for (String part : bare(o).split(":")) try { return Tactician.valueOf(part); } catch (RuntimeException e) { /* TAC:CARD:id, or LOH:KIND:leader:CARD:id */ }
    return null;
  }
  Set<String> armedNames() { Set<String> r = new HashSet<>(); for (String o : armed.values()) r.add(bare(o).split(":")[1]); return r; }
  int countHeld(Game g, Side s, Tactician t) { int n = 0; for (Tactician x : myTacticians(g, s)) if (x == t) n++; return n; }
  /** A battlefield click while a card is picked: arm it on that unit (true), or drop the pick (false: the click goes on). */
  public boolean inPlaceBoardClick(Game g, Piece u) {
    if (pickTac == null) return false;
    Decision d = g.decision(); Tactician t = pickTac; pickTac = null;
    String o = u == null ? null : inPlaceUnits(g, d, t).get(u.id);
    if (o == null) { if (u != null && u.side == d.side) flashWhyNot(t, u); refresh(); return false; }   // and why (the click goes on as usual)
    if (playNow(g, d, o)) return true;
    armed.values().removeIf(x -> bare(x).split(":")[1].equals(t.name()) && countHeld(g, d.side, t) <= 1); armed.put(u.id, o); armNote(g, t, u.id, true);
    // in combat the unit the card went on is the one to battle: it is picked as the attacker, so the next click is its
    // target (Mark, 1 Dec 2026, Friedland v BernaBot: "SIT seems hard to get right"; the card, then the unit, then the
    // target did nothing, and clicking the unit again could land on the small card and take it back)
    if (d.kind == Kind.COMBAT && d.pieces.contains(u.id)) { board.selected = u.id; board.pendingTarget = null; board.cacChosen.clear(); board.pickedInCombat = u.id; board.pickedTurn = g.turn(); }
    refresh(); board.repaint(); return true;
  }
  /** The units lit for the picked card, and the armed ones (painted by the battlefield). */
  public Set<Integer> pickUnits() {
    Game g = c.game();
    if (g != null && pickTac != null) return inPlaceUnits(g, g.decision(), pickTac).keySet();
    // a Tactician window with a card chosen (Mark and Lars, EPIC15 Friedland, 30 Nov 2026): the pieces it can go on glow
    // too, as in place, so the player sees where it goes before clicking (Call Forward Reserves at the turn's end)
    Decision d = g == null ? null : g.decision();
    if (highlightTac == null || defaultChosen || d == null || d.kind != Kind.RESPOND || !c.canAct(d.side)) return Collections.emptySet();
    Set<Integer> s = new LinkedHashSet<>();
    for (String o : myOpts(d)) { String[] q = bare(o).split(":"); if (q.length == 3 && (q[0].equals("TAC") || q[0].equals("TAKE")) && q[1].equals(highlightTac.name())) try { s.add(Integer.parseInt(q[2])); } catch (NumberFormatException ignored) { } }
    return s;
  }
  public Map<Integer, String> armedCards() { return armed; }
  /** The window after the orders and the attacker's window at the declaration answer themselves: the armed card if it
   *  fits, else no card (the cards were offered in the hand all along). */
  int autoAnswered = -1;
  /** The turn on which this player last had the orders in hand (the ordered-unit cards lifted there), and the unit an
   *  ordered-unit click picked up as it ended the orders (#164): the window after the orders is not passed for them. */
  int orderSeenTurn = -1; int focusUnit = -1;
  void autoAnswerInPlace() {
    Game g = c.game(); if (g == null) return;
    Decision d = g.decision();
    if (d != null && d.kind == Kind.ORDER && d.side != null && c.canAct(d.side)) orderSeenTurn = g.turnNumber();
    if (d != null && d.kind == Kind.MOVE && focusUnit >= 0) {   // the window is over: the unit clicked is picked up to move
      if (d.side != null && c.canAct(d.side) && d.pieces.contains(focusUnit)) { board.selected = focusUnit; board.repaint(); }
      focusUnit = -1;
    }
    if (d != null && d.kind == Kind.PLAY_CARD) focusUnit = -1;   // not carried into another turn
    if (!inPlaceOn()) return;
    if (!Game.tacInPlaceWindow(d) || d.side == null || !c.canAct(d.side) || g.historySize() == autoAnswered) return;
    armedTurnCheck(g);
    String pick = null;
    for (String o : myOpts(d)) if (armed.containsValue(o)) { pick = o; break; }
    if (pick == null) for (String o : myOpts(d)) { String b = bare(o); for (String a : armed.values()) if (bare(a).equals(b)) pick = o; }
    // Light Infantry Skirmish was never offered (#164, Friedland, 9 Nov 2026): the window after the orders stays open,
    // its cards offered, when the orders were given for the player (the cards never lifted in the hand while ordering),
    // or when the unit he clicked to end the orders and move has a card to play
    if (pick == null && d.msg.key.equals("prompt.tactician.AFTER_ORDERS")) {
      if (orderSeenTurn != g.turnNumber()) return;
      if (focusUnit >= 0) for (String o : myOpts(d)) if (bare(o).startsWith("TAC:") && bare(o).endsWith(":" + focusUnit)) return;
    }
    final String choice = pick != null ? pick : "PASS";
    if (pick != null) { armed.values().remove(pick); justPlayed.add(pick); }
    autoAnswered = g.historySize();
    SwingUtilities.invokeLater(() -> { Game g2 = c.game(); if (g2 != null && g2.historySize() == autoAnswered && Game.tacInPlaceWindow(g2.decision())) act(new Action(Action.Type.RESPOND, choice)); });
  }
  /** The step a retreat with only one way was last answered for. */
  int autoRetreated = -1;
  /**
   * A retreat with no other way goes by itself (Mark, 16 Nov 2026: "make retreats (animated) automatically for those
   * steps where there is no other option"): a unit's or a Leader's retreat with one hex to go to and nothing else to
   * choose (no Leader leaving by the baseline) is answered for its player, here only, once the dice and hits have been
   * shown; the piece then slides there as any move does (Combat animation). A step like any other: logged, replayed
   * and undone as before. Not while a log is stepped through, nor for a side or unit not played here.
   */
  void autoRetreat() {
    Game g = c.game(); if (g == null || c.replayingLog()) return;
    Decision d = g.decision();
    if (!onlyRetreat(g, d) || g.historySize() == autoRetreated) return;
    autoRetreated = g.historySize();
    final int step = g.historySize();
    final long since = Clock.now();
    javax.swing.Timer t = new javax.swing.Timer(150, null);
    t.addActionListener(e -> {
      Game g2 = c.game();
      if (g2 == null || g2.historySize() != step || !onlyRetreat(g2, g2.decision())) { t.stop(); return; }   // answered, undone or changed meanwhile
      if (board.busy() || Clock.now() - since < 500) return;   // the hits seen first, and a moment for the eye
      t.stop();
      Decision d2 = g2.decision();
      act(new Action(d2.kind == Kind.LEADER_RETREAT ? Action.Type.LEADER_RETREAT : Action.Type.RETREAT, d2.hexes.get(0).toString()));
    });
    t.start();
  }
  /**
   * Full auto (Quick setup; Mark, 22 Nov 2026: "a phase ends by itself when nothing is left to do"): with every order of
   * the card given, the ordering ends by itself a moment after the last order, as Done ordering would. Not after an Undo
   * back to the same step (the player came back to change an order), nor where another player shares the orders.
   */
  int autoEndedOrders = -1;
  void autoEndOrders() {
    Game g = c.game(); if (g == null || c.replayingLog() || !ViewOptions.on(ViewOptions.Opt.AUTO_END_ORDERS) || c instanceof LessonWindow) return;   // a lesson ends the ordering when its step says
    if (!ordersAllGiven(g, g.decision()) || g.historySize() <= autoEndedOrders) { if (g.historySize() < autoEndedOrders) autoEndedOrders = g.historySize(); return; }
    autoEndedOrders = g.historySize();
    final int step = g.historySize(); final long since = Clock.now();
    javax.swing.Timer t = new javax.swing.Timer(150, null);
    t.addActionListener(e -> {
      Game g2 = c.game();
      if (g2 == null || g2.historySize() != step || !ordersAllGiven(g2, g2.decision())) { t.stop(); return; }
      if (board.busy() || Clock.now() - since < 900) return;   // the last order seen first
      t.stop(); act(new Action(Action.Type.ORDERS_DONE));
    });
    t.start();
  }
  /** An ORDER decision played here with no order left to give (the card's limit reached), its last step an order. */
  boolean ordersAllGiven(Game g, Decision d) {
    if (d == null || d.kind != Kind.ORDER || d.side == null || !c.canAct(d.side) || d.max > 0) return false;
    List<String> h = g.encodedHistory(); if (h.isEmpty() || !h.get(h.size() - 1).startsWith("ORDER|")) return false;
    for (int id : d.pieces) { ccnue.engine.Piece p = g.piece(id); if (p != null && !c.canActPiece(p)) return false; }
    return true;
  }
  /** A retreat decision with one hex and no other choice, for a side (and unit) played here. */
  boolean onlyRetreat(Game g, Decision d) {
    if (d == null || (d.kind != Kind.RETREAT && d.kind != Kind.LEADER_RETREAT) || d.side == null || !c.canAct(d.side)) return false;
    if (d.hexes.size() != 1 || !d.options.isEmpty()) return false;
    for (int id : d.pieces) { ccnue.engine.Piece p = g.piece(id); if (p != null && !c.canActPiece(p)) return false; }
    return true;
  }
  /** A flare on the board (Alt / Option + click, here or from another player). */
  public void flareAt(ccnue.engine.Board.Hex h, String who) { board.flareAt(h, who); }
  /** The last ATTACK or BONUS_ATTACK in the history, or -1. */
  static int lastAttackStep(List<String> h) { for (int i = h.size() - 1; i >= 0; i--) if (h.get(i).startsWith("ATTACK|") || h.get(i).startsWith("BONUS_ATTACK|")) return i; return -1; }
  /** The attack waiting for its attacker's Ready (Confirmed rolls) that may still be changed: [attacker, target, its
   *  partners, ranged?, the ATTACK step], or null. The attacker's side is choosing and no die has rolled since it was
   *  declared. */
  Object[] changeableAttack(Decision d) {
    Game g = c.game(); if (g == null || d == null || d.kind != Kind.RESPOND || !c.canAct(d.side)) return null;
    Object[] b = g.battleInProgress(); if (b == null) return null;
    Piece a = g.piece((Integer) b[0]); if (a == null || a.side != d.side || a.hex == null) return null;
    int at = lastAttackStep(g.encodedHistory());
    if (at < 0 || g.revealedSince(at) || !c.canUndo()) return null;
    return new Object[] { a, b[1], b[2], b[3], at };
  }
  /** Artillery that may still come out of the attack being set up: Combined Arms in a melee (Mark, 19 Nov 2026), the
   *  Grand Battery's other batteries in a fire (1 Dec 2026). */
  List<Integer> droppablePartners(Decision d) {
    Object[] k = changeableAttack(d); if (k == null) return Collections.emptyList();
    @SuppressWarnings("unchecked") List<Integer> in = (List<Integer>) k[2];
    return in;
  }
  /** Artillery that may still go into the attack once its target is chosen (Mark, 1 Dec 2026): Combined Arms for a
   *  melee, a battery linked to the Grand Battery for a fire. */
  List<Integer> addablePartners(Decision d) {
    Object[] k = changeableAttack(d); if (k == null) return Collections.emptyList();
    Game g = c.game(); Piece a = (Piece) k[0]; ccnue.engine.Board.Hex t = (ccnue.engine.Board.Hex) k[1];
    @SuppressWarnings("unchecked") List<Integer> in = (List<Integer>) k[2];
    boolean ranged = Boolean.TRUE.equals(k[3]);
    List<Integer> cand = ranged ? (in.isEmpty() ? Combat.grandBatteryDefault(g, a, t) : Combat.grandBatteryLinkable(g, a, t, in)) : Combat.combinedArmsCandidates(g, a, t);
    List<Integer> l = new ArrayList<>();
    for (Integer id : cand) { Piece p = g.piece(id); if (!in.contains(id) && p != null && c.canActPiece(p)) l.add(id); }
    return l;
  }
  /** An artillery unit taken out of a declared attack before its dice: the attack is taken back (cards played on it
   *  included) and declared again without that unit, and the cards played on the others are played again; a card played
   *  on the unit taken out goes back to the hand. */
  void dropPartner(int id) { redeclare(id, false); }
  /** An artillery unit put into a declared attack before its dice (Mark, 1 Dec 2026): the attack is taken back and
   *  declared again with it, and the cards played since are played again. */
  void addPartner(int id) { redeclare(id, true); }
  void redeclare(int id, boolean add) {
    Game g = c.game(); if (g == null) return;
    List<String> h = g.encodedHistory();
    int at = lastAttackStep(h); if (at < 0) return;
    Action atk = Action.decode(h.get(at));
    int first = atk.type == Action.Type.ATTACK ? 2 : 1;
    List<String> args = new ArrayList<>(atk.args.subList(0, first));
    boolean found = false;
    for (String x : atk.args.subList(first, atk.args.size())) { if (x.equals(String.valueOf(id))) found = true; else args.add(x); }
    if (found == add) return;
    if (add) args.add(String.valueOf(id));
    List<Action> later = new ArrayList<>(); for (String x : h.subList(at + 1, h.size())) later.add(Action.decode(x));
    for (int guard = 0; guard < 50 && c.game().historySize() > at && c.canUndo(); guard++) {
      int before = c.game().historySize(); c.requestUndo();
      if (c.game().historySize() >= before) break;   // refused or waiting
    }
    if (c.game().historySize() != at) { flash(I18n.t(add ? "ui.board.caAddLater" : "ui.board.caDropLater")); refresh(); return; }
    try {
      c.act(new Action(atk.type, args.toArray(new String[0])));
    } catch (IllegalArgumentException ex) {   // not allowed after all: the attack as it was, with its cards
      flash(I18n.err(c.game(), ex));
      try { c.act(atk.fresh()); for (Action x : later) if (!(x.type == Action.Type.RESPOND && "READY".equals(x.arg(0)))) c.act(x.fresh()); } catch (IllegalArgumentException ex2) { /* the attack is back to its choice */ }
      refresh(); return;
    }
    try {
      for (Action x : later) {   // the cards played since, except those on the unit taken out
        boolean onIt = false; for (String y : x.args) if (y.endsWith(":" + id)) onIt = true;
        if ((onIt && !add) || (x.type == Action.Type.RESPOND && "READY".equals(x.arg(0)))) continue;
        c.act(x.fresh());
      }
    } catch (IllegalArgumentException ex) { flash(I18n.err(c.game(), ex)); }
    flash(I18n.t(add ? "ui.board.caAdded" : "ui.board.caDropped", I18n.piece(c.game(), c.game().piece(id))));
    refresh();
  }
  /** The answer to that question, for the click checks (harness/CombinedArmsClicks); null asks the player. */
  java.util.function.BooleanSupplier cancelAsk;
  /** Ask before a click on the attacking unit cancels the whole attack (Mark, 1 Dec 2026). */
  boolean confirmCancelAttack() {
    if (cancelAsk != null) return cancelAsk.getAsBoolean();
    return JOptionPane.showConfirmDialog(this, I18n.t("ui.panel.cancelAttackAsk"), I18n.t("ui.panel.cancelAttack"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION;
  }
  /** Confirmed rolls: take the attack back, to the combat choice before it (each step undone in turn, as Undo does). */
  void cancelAttack() {
    Game g = c.game(); if (g == null) return;
    List<String> h = g.encodedHistory();
    int at = -1; for (int i = h.size() - 1; i >= 0; i--) if (h.get(i).startsWith("ATTACK|") || h.get(i).startsWith("BONUS_ATTACK|")) { at = i; break; }
    if (at < 0) return;
    for (int guard = 0; guard < 50 && c.game().historySize() > at && c.canUndo(); guard++) {
      int before = c.game().historySize(); c.requestUndo();
      if (c.game().historySize() >= before) break;   // refused or waiting (secure dice): stop here
    }
    refresh();
  }
  boolean mineNow(Game g, Decision d) { return g != null && d != null && c.canAct(d.side) && g.gmtDeck(); }
  void playTactician(Decision d, Tactician t) {
    List<String> opts = new ArrayList<>();
    for (String o : myOpts(d)) { String[] p = bare(o).split(":"); if (p.length > 1 && p[1].equals(t.name()) && !p[0].equals("NORMAL")) opts.add(o); }
    if (opts.isEmpty() && (d.kind == Kind.MOVE || d.kind == Kind.COMBAT || d.kind == Kind.ORDER)) {   // the movement cards while moving (IFL, FIX_1111), Leader Bonus Orders while ordering (LBO_ORDERING), with in-place play off
      Game g = c.game();
      for (String o : g.tacDuringMove(d.side)) { String[] p = bare(o).split(":"); if (p[1].equals(t.name()) && mySeatOpt(d.side, o)) opts.add(o); }
      if (d.kind == Kind.MOVE && t == Tactician.INFANTRY_FORWARD_LEADER) {   // on the unit picked up to move, or the one that has just moved
        for (String o : opts) if (board.selected != null && bare(o).endsWith(":" + board.selected)) { act(new Action(Action.Type.RESPOND, o)); return; }
        if (iflOnJustMoved(g, d, t)) return;
        flash(I18n.t("ui.panel.iflPickUnit")); return;
      }
      if (opts.size() > 1 && board.selected != null) for (String o : opts) if (bare(o).endsWith(":" + board.selected)) { act(new Action(Action.Type.RESPOND, o)); return; }
      if (opts.size() == 1) { act(new Action(Action.Type.RESPOND, opts.get(0))); return; }
      if (!opts.isEmpty()) { pickTac = t; refresh(); board.repaint(); return; }
    }
    if (defaultMode) {   // the end-of-turn bar's Default Action…: this card, for its Default Action; the Leader next
      defaultMode = false; ownChosen = false;
      if (opts.stream().anyMatch(o -> o.startsWith("DEFAULT:"))) { chooseDefault(d, t); return; } else flash(I18n.t("ui.panel.noDefaultNow", I18n.text().tactician(t)));
      refresh(); board.repaint(); return;
    }
    if (opts.isEmpty()) {   // nothing to play it on now: say so, rather than seeming to offer it (Czarnowo, 17 Nov 2026 [t7.3.182])
      Game tg = c.game();   // its Default Action is played at the turn's end only: say so (Mark, 20 Nov 2026; as CCN 5.2, 346dc3e)
      flash(t == Tactician.LEADER_BONUS_ORDERS && (d.kind == Kind.MOVE || d.kind == Kind.COMBAT) ? I18n.t("ui.panel.lboTooLate")
          : I18n.t("ui.panel.tacNotNow", I18n.text().tactician(t)) + (tg != null && d.side == tg.active() ? " " + I18n.t(endTurnCard(t) ? "ui.panel.tacEndTurnWhen" : "ui.panel.tacDefaultWhen") : ""));
      return;
    }
    boolean hasDefault = false; for (String o : opts) if (o.startsWith("DEFAULT:")) hasDefault = true;
    // a card good only for the Default Action, clicked at the end of the turn before Default Action…: point to the button
    // the hand (Mark, 1 Dec 2026: "pressing the card presents the default action - ie click on a leader to move, or presents
    // a choice if the card also has an end turn action of its own"): a card good only for the Default Action starts it
    if (hasDefault && !ownChosen && !opts.stream().anyMatch(o -> !o.startsWith("DEFAULT:")) && endTurnWindow(d)) { if (highlightTac == t) { highlightTac = null; defaultChosen = false; refresh(); board.repaint(); } else chooseDefault(d, t); return; }
    if (ownChosen) {   // its own action chosen on the bar: straight to its targets (one target: played at once)
      List<String> own = new ArrayList<>(); for (String o : opts) if (!o.startsWith("DEFAULT:")) own.add(o);
      if (own.size() == 1) { ownChosen = false; highlightTac = null; act(new Action(Action.Type.RESPOND, own.get(0))); return; }
      if (!own.isEmpty()) { highlightTac = t; defaultChosen = false; refresh(); board.repaint(); return; }
      ownChosen = false;
    }
    if (hasDefault) { highlightTac = highlightTac == t ? null : t; defaultChosen = false; ownChosen = false; refresh(); board.repaint(); return; }   // selected: its targets, and the Leaders it could move
    if (opts.size() == 1) act(new Action(Action.Type.RESPOND, opts.get(0)));
    else if (!opts.isEmpty()) { highlightTac = t; refresh(); }
  }
  Tactician highlightTac;
  /** The end-of-turn bar: a card's own-action button pressed (its targets next), or Default Action… pressed (a card next). */
  boolean ownChosen, defaultMode;
  /** A card played for its own action at the end of the turn (Call Forward Reserves, Capable Tactician). */
  static boolean endTurnCard(Tactician t) { return t == Tactician.CALL_FORWARD_RESERVES || t == Tactician.CAPABLE_TACTICIAN; }
  /** Says why card t cannot go on piece p (Tactics.whyNot), or plainly that it cannot. */
  void flashWhyNot(Tactician t, Piece p) {
    Game g = c.game(); String[] w = g.tacWhyNot(t, p);
    flash(I18n.t(w == null ? "ui.tacWhy.notOn" : w[0], I18n.text().tactician(t), I18n.piece(g, p)));
  }
  /** The chosen card is to be used for its Default Action (a Leader is clicked next). */
  boolean defaultChosen;
  /** May the card be played now for its own action (not only its Default Action)? */
  boolean ownPlay(Decision d, Tactician t) { for (String o : myOpts(d)) { String[] p = bare(o).split(":"); if (p.length > 1 && p[1].equals(t.name()) && (p[0].equals("TAC") || p[0].equals("TAKE"))) return true; } return false; }
  /** The default actions offered now: card -> the Leaders it could move ("DEFAULT:CARD:leaderId" options). */
  Map<String, List<Integer>> defaultActions(Decision d) {
    Map<String, List<Integer>> m = new LinkedHashMap<>();
    if (d == null) return m;
    for (String o : myOpts(d)) { String[] p = bare(o).split(":"); if (p.length == 3 && p[0].equals("DEFAULT")) m.computeIfAbsent(p[1], k -> new ArrayList<>()).add(Integer.parseInt(p[2])); }
    return m;
  }
  /**
   * The card in use for its Default Action at the end of the turn, or null (Mark, 1 Dec 2026: "bump up the card in the
   * hand. show only that card's icon in the action bar and show it alongside (ahead of) the action instructions, with
   * cancel being the only button").
   */
  Tactician defaultInUse(Decision d) {
    if (highlightTac == null || !endTurnWindow(d) || !defaultActions(d).containsKey(highlightTac.name())) return null;
    return defaultChosen || !ownPlay(d, highlightTac) ? highlightTac : null;
  }
  /**
   * Back and Reset (Mark, 1 Dec 2026, as changed 3 Dec 2026, MD15 v Riclev d9c25e [t19.1.471]: "Back should go back one
   * action. Reset goes back to the last checkpoint or start of current / previous (if just transitioned) phase"): Back
   * takes back the last step; Reset takes back this phase's steps, or, when nothing has been done in this phase yet,
   * the previous phase's, so that phase starts again. Never past a checkpoint: a roll, a card drawn, or (online and
   * against the computer) the other side's decision, the host's undo limit. A button that can do nothing stays, greyed,
   * and its hover says why.
   */
  void backAndReset(Game g, Decision d) {
    if (c.replayingLog() || tourStep >= 0) return;
    if (d.kind != Kind.PLAY_CARD && d.kind != Kind.ORDER && d.kind != Kind.ORDER_SECTION && d.kind != Kind.MOVE && d.kind != Kind.COMBAT) return;
    if (highlightTac != null || pickTac != null || (selectedCard != null && d.cards.contains(selectedCard))) return;   // a card activated: its Cancel
    // core BackReset (v0.180.0, Napoleonics' own buttons and rules moved to core): Reset then Back, greyed with the reason
    ccue.ui.BackReset.add(backResetHost, I18n::t, (label, run) -> button(label, run, false), () -> { refresh(); board.repaint(); });
  }
  /** The game as core BackReset needs it: each step's turn and phase; set-up steps (no turn) are never taken back. */
  final ccue.ui.BackReset.Host backResetHost = new ccue.ui.BackReset.Host() {
    public int size() { Game g = c.game(); return g == null ? 0 : g.historySize(); }
    public Object stepKey(int i) { Game g = c.game(); return g.stepTurn(i) + ":" + g.stepPhase(i); }
    public Object nowKey() { Game g = c.game(); return g.turn() + ":" + g.phase(); }
    public boolean revealed(int i) { return c.game().stepRevealed(i); }
    public boolean fixed(int i) { return c.game().stepTurn(i) < 0; }
    public int undoFloor() { return c.undoFloor(); }
    public boolean canUndo() { return c.canUndo(); }
    public void undo() { clearChoices(); c.requestUndo(); }
    public String undoWhyNot() { return c.undoWhyNot(); }
    public String tentative() { return board.hasTentative() ? I18n.t("ui.undo.tentative", I18n.piece(c.game(), c.game().piece(board.pendingId))) : null; }
    public void undoTentative() { board.undoTentative(); }
    public boolean nothingYet() { Game g = c.game(); int n = g.historySize(); return n <= 1 || g.stepTurn(n - 1) < 0; }
  };
  /** Where Reset goes (core BackReset): this phase's start, or the previous phase's when nothing has been done in this
   *  one yet; never below the floor (the last checkpoint). */
  static int resetTarget(Game g, int floor) {
    return ccue.ui.BackReset.target(g.historySize(), i -> g.stepTurn(i) + ":" + g.stepPhase(i), g.turn() + ":" + g.phase(), floor);
  }
  /** Where the current phase began: the first step taken in it, this turn (the history's size when none). */
  static int phaseStart(Game g) { return ccue.ui.BackReset.phaseStart(g.historySize(), i -> g.stepTurn(i) + ":" + g.stepPhase(i), g.turn() + ":" + g.phase()); }
  /** The shortest history Back and Reset may go to: the host's undo limit, and never past a roll or a draw. */
  int backFloor(Game g) { return ccue.ui.BackReset.floor(g.historySize(), g::stepRevealed, i -> g.stepTurn(i) < 0, c.undoFloor()); }
  void clearChoices() { highlightTac = null; pickTac = null; selectedCard = null; selectedPos = -1; defaultMode = false; defaultChosen = false; ownChosen = false; }

  /** Is card t playable in decision d (this player's options)? */
  boolean live(Decision d, Tactician t) { return d != null && d.side != null && c.canAct(d.side) && playableNow(d).contains(t.name()); }
  /** Does card t go on a unit or Leader in d (its options name one)? */
  boolean tacOnPieces(Decision d, Tactician t) { for (String o : myOpts(d)) { String[] p = bare(o).split(":"); if (p.length > 2 && p[1].equals(t.name()) && (p[0].equals("TAC") || p[0].equals("TAKE"))) return true; } return false; }
  /** A Command card's face, small, ahead of the prompt's text. */
  void cardAhead(Card cd) {
    BufferedImage im = cd == null ? null : CardFaces.image(cd);
    if (im != null) { promptText.setIcon(sharpIcon(im, aheadH())); promptText.setIconTextGap(8); }
  }
  /** The card's face, small, ahead of the prompt's text. */
  void cardAhead(Tactician t) {
    BufferedImage im = t == null ? null : CardFaces.tactician(t);
    if (im != null) { promptText.setIcon(sharpIcon(im, aheadH())); promptText.setIconTextGap(8); }
  }
  /**
   * A card chosen for its Default Action: its Leader next, or with only one Leader it may move, that Leader at once (Mark,
   * 1 Dec 2026: "even with just one leader though the action can be auto assigned to the leader that is eligible to take
   * it until that leader is repositioned, cancel remains a possibility, and the card returns to hand in that case").
   */
  void chooseDefault(Decision d, Tactician t) {
    highlightTac = t; defaultChosen = true; ownChosen = false; defaultMode = false;
    List<Integer> l = defaultActions(d).get(t.name());
    if (l != null && l.size() == 1) { defaultMove(l.get(0)); return; }
    refresh(); board.repaint();
  }
  /** The Default Action's Leader move waiting for its hex, sent by this player: the card it gives up, or null. */
  Tactician defaultMoving(Game g, Decision d) {
    if (g == null || d == null || (d.kind != Kind.SELECT_HEX && d.kind != Kind.SELECT_PIECE) || d.side == null || !c.canAct(d.side)) return null;
    List<String> h = g.encodedHistory(); if (h.isEmpty()) return null;
    String last = h.get(h.size() - 1); if (!last.startsWith("RESPOND|DEFAULT:") && !last.startsWith("RESPOND|TAC:") && !last.startsWith("RESPOND|TAKE:")) return null;   // the step right after a card's play
    try { return Tactician.valueOf(bare(last.substring(8).split("\\|")[0]).split(":")[1]); } catch (RuntimeException e) { return null; }
  }
  /** Cancel before the Leader is re-positioned: the Default Action taken back, its card back in the hand. */
  void cancelDefault() {
    Game g = c.game(); if (g == null) return;
    List<String> h = g.encodedHistory();
    int at = -1; for (int i = h.size() - 1; i >= 0; i--) if (h.get(i).startsWith("RESPOND|DEFAULT:") || h.get(i).startsWith("RESPOND|TAC:") || h.get(i).startsWith("RESPOND|TAKE:")) { at = i; break; }
    highlightTac = null; defaultChosen = false; ownChosen = false; defaultMode = false;
    if (at < 0) { refresh(); return; }
    for (int guard = 0; guard < 5 && c.game().historySize() > at && c.canUndo(); guard++) {
      int before = c.game().historySize(); c.requestUndo();
      if (c.game().historySize() >= before) break;
    }
    refresh(); board.repaint();
  }
  /** Leaders that may be picked for a default action now (highlighted on the battlefield). */
  public Set<Integer> defaultLeaderCandidates() {
    Game g = c.game(); Decision d = g == null ? null : g.decision();
    Set<Integer> s = new LinkedHashSet<>();
    if (d == null || d.kind != Kind.RESPOND || d.side == null || !c.canAct(d.side) || highlightTac == null) return s;   // only once a card is selected
    if (!defaultChosen && ownPlay(d, highlightTac)) return s;   // ... and its Default Action chosen
    List<Integer> l = defaultActions(d).get(highlightTac.name());
    if (l != null) s.addAll(l);
    return s;
  }
  /** A Leader clicked for the selected card's default action: the card is discarded and the Leader moves up to 3 hexes. */
  public void defaultMove(int leaderId) {
    Tactician t = highlightTac; if (t == null) return;
    highlightTac = null; defaultChosen = false;
    String want = "DEFAULT:" + t.name() + ":" + leaderId, o = want;
    Decision d = c.game().decision(); if (d != null) for (String x : myOpts(d)) if (bare(x).equals(want)) { o = x; break; }
    act(new Action(Action.Type.RESPOND, o));
  }

  /**
   * Whether a card in a side's hand is shown face up here. A player sees only his own cards. In solo (both sides
   * played here) the side not on turn keeps its hand face down, except a card it could play right now (First Strike),
   * unless the "show both hands" option is on.
   */
  /** The hand heading's second line: the card count, or with the CDG Solo System the side's Max Hand Size (the Fate Die's
   *  result is in the prompt, and its slots' letters are gold). */
  String cdgHeading(Game g, Side s, int count) {
    if (!Solo.cdg(g)) return I18n.t("ui.panel.handCount", count);
    Solo so = shownSolo(g, s);
    return I18n.t(so.isCorps ? "ui.panel.cdgCorps" : "ui.panel.cdgCommand", so.level(g, s));
  }
  /** The cards a hand shows: the side's (the CIC's); a Corps Commander's own in Grand Battles; with the CDG Solo System in
   *  Grand Battles, the Corps Commanders' display while one of them plays from it. */
  List<Card> handShown(Game g, Side s) {
    if (!passPlayShows(s)) return Collections.emptyList();   // pass and play: no backs, no hand, until its player presses
    if (corpsShown(g, s)) return g.corpsHand(s, "C");
    return (g.grandBattle() || g.twoBoardsFour()) && c.canAct(s) && !"CIC".equals(c.mySeatName()) ? g.corpsHand(s, c.mySeatName()) : g.hand(s);
  }
  /** Grand Battles with the CDG Solo System: the hand shows the Corps Commanders' display (one of them is playing from it,
   *  or the viewer sits in a Corps Commander's seat). */
  boolean corpsShown(Game g, Side s) {
    if (g == null || !Solo.cdg(g) || g.solo.corps == null) return false;
    return (g.cdgCorpsNow() && s == g.active()) || (g.grandBattle() && c.canAct(s) && !"CIC".equals(c.mySeatName()));
  }
  /** The CDG display the hand shows. */
  Solo shownSolo(Game g, Side s) { return corpsShown(g, s) ? g.solo.corps : g.solo; }
  /** The CDG Solo System's mats (GMT's Print 'n Play kits; Mark, 29 Nov 2026: "Blue / Green on one side and Red / Orange on
   *  the other"): the French side's Commander in Chief blue and Corps Commanders green (Pack 1), the other side's red and
   *  orange (Pack 2); the side with no French, as the top side's opponent. */
  static Color matColour(Game g, Side s, boolean corps) {
    Side fr = g.scenario.frenchSide(); boolean blue = fr != null ? s == fr : s == Side.TOP;
    return blue ? (corps ? new Color(65, 108, 54) : new Color(0, 113, 187)) : (corps ? new Color(253, 184, 63) : new Color(190, 29, 45));
  }
  /** The CDG Solo System: the card's slot letter (A to E) in its top corner; gold for the slots the Fate Die allows. */
  void cdgSlot(Graphics2D gr, Rectangle r, Game g, Side s, int k) {
    if (!Solo.cdg(g)) return;
    Solo so = shownSolo(g, s);
    int slot = so.slotOf(s, k); if (slot < 0) return;
    boolean hot = so.fateSide == s && so.allowed.contains(slot) && so.fate >= 0;
    int d = 15, x = r.x + r.width - d - 3, y = r.y + 3;
    Object aa = gr.getRenderingHint(RenderingHints.KEY_ANTIALIASING); gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setColor(hot ? new Color(0xe8, 0xc0, 0x4a) : new Color(30, 30, 30, 200)); gr.fillOval(x, y, d, d);
    gr.setColor(hot ? Color.BLACK : Color.WHITE); gr.setFont(new Font("SansSerif", Font.BOLD, 10));
    String l = String.valueOf("ABCDE".charAt(slot)); FontMetrics fm = gr.getFontMetrics();
    gr.drawString(l, x + (d - fm.stringWidth(l)) / 2, y + (d + fm.getAscent() - fm.getDescent()) / 2);
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
  }
  /** Power of Three, solo: the card a side kept at the end of its turn (first in its hand) is known to the player. */
  boolean po3Known(Side s, int index) {
    Game g = c.game();
    return g != null && g.solo != null && c.canAct(Side.TOP) && c.canAct(Side.BOTTOM) && shownSolo(g, s).known(s, index);
  }
  // ------------------------------------------------------------------ pass and play (core HandOver, v0.84.0)

  /** Pass and play (Mark, 6 Dec 2026: "is pass and play supported - ie without accidentally revealing the other player's
   *  hand?" ... "best have that then"): two people, both sides, this one screen. When the decision passes to the other
   *  side every window is covered until that side's player presses; no hand is drawn but the side's whose player pressed,
   *  not even face down. Off by default (one person playing both sides solo sees no change). */
  ccue.ui.HandOver handOver;
  private int passPlaySeen = Integer.MAX_VALUE;
  ccue.ui.HandOver handOver() {
    if (handOver == null) handOver = new ccue.ui.HandOver(new ccue.ui.HandOver.Host() {
      public boolean on() {
        Game g = c.game();
        return g != null && ViewOptions.on(ViewOptions.Opt.PASS_AND_PLAY) && c.isHotSeat() && !c.isObserver() && !c.replayingLog()
            && c.canAct(Side.TOP) && c.canAct(Side.BOTTOM) && g.solo == null && isShowing();   // never the card-driven solo systems
      }
      public String deciding() {
        Game g = c.game(); if (g == null) return null;
        Decision d = g.decision();
        if (d != null && d.side != null) return d.side.name();
        return d == null && g.active() != null && g.historySize() == 0 ? g.active().name() : null;
      }
      public String sideName(String side) { Game g = c.game(); return g == null ? side : I18n.side(g, Side.valueOf(side)); }
      public Color sideColour(String side) { return board.sideColor(Side.valueOf(side)); }
      public boolean busy() { return board.shown.busy().getAsBoolean(); }
      public void revealed(String side) { GamePanel.this.refresh(); repaintAll(); }
      public String text(String key, Object... args) { return I18n.t(key, args); }
    });
    ViewOptions.addListener(() -> SwingUtilities.invokeLater(() -> { if (handOver != null) { handOver.refresh(); repaintAll(); } }));   // ticked or unticked mid-game
    return handOver;
  }
  /** Is pass and play on now? */
  boolean passPlay() { return handOver().active(); }
  /** Pass and play: may this side's cards be drawn at all now? (Always, when it is off.) */
  boolean passPlayShows(Side s) { return s == null || !passPlay() || handOver().mayShow(s.name()); }
  private void repaintAll() { repaint(); for (Window w : Window.getWindows()) if (w.isShowing()) w.repaint(); }

  boolean faceUp(Side s, Card cd) {
    Game g = c.game(); if (g == null || !c.canAct(s)) return false;
    // team play: the Commander in Chief's hand is his alone (Commander's Guide); his commanders see the backs
    if (g.players() >= 4 && !g.grandBattle() && !g.twoBoardsFour() && !c.holdsSeat(s, "CIC")) return false;
    if (passPlay()) return handOver().mayShow(s.name());   // pass and play: the side whose player pressed sees its whole hand
    if (!(c.canAct(Side.TOP) && c.canAct(Side.BOTTOM))) return true;   // not solo: your own hand
    if (Solo.cdg(g)) return false;   // the CDG Solo System: only the cards turned up on the display (po3Known), for both sides
    if (ViewOptions.on(ViewOptions.Opt.SOLO_SHOW_HANDS)) return true;
    if (g.solo != null && s != g.active()) return false;   // Power of Three: unseen until the side's turn (but the card it kept: po3Known)
    Decision d = g.decision();
    if (d != null && d.side == s && d.kind != Kind.RESPOND) return true;        // the side deciding sees its hand
    if (d != null && d.side == s && s == g.active()) return true;                // its own turn's choices (e.g. a Tactician window)
    if (g.active() == s && d != null && d.side == null) return true;
    if (cd == Card.FIRST_STRIKE && d != null && d.side == s && d.options.contains("FIRST_STRIKE")) return true;   // playable now
    return false;
  }

  // ------------------------------------------------------------------ card table

  /**
   * The card table: the card(s) in play, large, and beside them each deck and its discard pile as small cards with a
   * count. Rows: Command cards, then Tactician cards (when the game uses the Tactician deck).
   */
  final class CardTable extends JComponent {
    static final int H = 206;
    final Rectangle play = new Rectangle(12, 24, ccue.ui.CardSizes.IN_PLAY_W, ccue.ui.CardSizes.inPlayH(HandBar.CW0, HandBar.CH0)), play2 = new Rectangle(66, 98, 62, 87);
    /** EPIC: the turn's two cards side by side (hand card, then Courier Rack card), not one over the other. */
    final Rectangle epicA = new Rectangle(8, 34, 62, 87), epicB = new Rectangle(74, 34, 62, 87);
    boolean twoCards(Game g) { Card[] ep = g.epicCards(); return ep != null && ep.length > 1 && ep[1] != null; }
    /** The turn's two cards (EPIC) in the order they stood across the battlefield, left to right (Mark, 17 Dec 2026: "maintain
     *  screen order of the two cards in the corner (left - multi - center - multi - right)"). */
    Card[] corner(Game g) {
      Card[] ep = g.epicCards(); Card a = ep[0] != null ? ep[0] : g.played(), b = ep[1];
      return board.plays.cornerX(g, b) < board.plays.cornerX(g, a) ? new Card[] { b, a } : new Card[] { a, b };
    }
    /** Where card c goes in the In Play corner (null: it has no place there now). */
    Rectangle slotOf(Game g, Card c) {
      if (g == null || c == null || g.played() == null) return null;
      if (!twoCards(g)) return play;
      Card[] two = corner(g);
      return two[0] == c ? epicA : two[1] == c ? epicB : null;
    }
    final int px = 140, mw = 34, mh = 48;
    Rectangle deckR(int row) { return new Rectangle(px, 26 + row * 90, mw, mh); }
    Rectangle discR(int row) { return new Rectangle(px + mw + 8, 26 + row * 90, mw, mh); }
    /** The Card manifest's small button, in the corner below the piles (Mark, 31 Dec 2026: "a small button within the played
     *  cards/decks area"; core CardManifest.button): placed by hand over the table, so nothing moves or resizes. Not in
     *  the 12 Days build. */
    final JButton manifestBtn;
    static final int MF_BTN = 24;
    CardTable() {
      setPreferredSize(new Dimension(EAST_W, H));
      setLayout(null);
      manifestBtn = ccue.ui.CardManifest.button(CardWindows.manifestHost(GamePanel.this), MF_BTN, () -> CardWindows.toggle(GamePanel.this, CardWindows.Kind.MANIFEST));
      manifestBtn.setVisible(!Game.alphaRules);
      add(manifestBtn);
      setToolTipText("");
      MouseAdapter zoom = new MouseAdapter() {
        @Override public void mouseMoved(MouseEvent e) {
          Game g = c.game(); if (g == null || !ccue.ui.CardZoom.enlarge(ccue.ui.CardSizes.IN_PLAY_W)) return;   // the card table's cards are In Play size or smaller
          Card cd = null;
          Card[] two = twoCards(g) ? corner(g) : null;
          if (two != null && epicB.contains(e.getPoint())) cd = two[1];
          else if (two != null && epicA.contains(e.getPoint())) cd = two[0];
          else if (!twoCards(g) && play.contains(e.getPoint())) cd = g.played();
          else if (discR(0).contains(e.getPoint()) && !g.discardPile().isEmpty()) cd = g.discardPile().get(g.discardPile().size() - 1);
          else if (g.gmtDeck() && discR(1).contains(e.getPoint()) && !g.tacticianDiscard().isEmpty()) {
            Tactician t = g.tacticianDiscard().get(g.tacticianDiscard().size() - 1);
            BufferedImage im = CardFaces.tactician(t); if (im == null) return;
            Point p = new Point(0, 0); SwingUtilities.convertPointToScreen(p, CardTable.this);
            Magnifier.show(CardTable.this, "tabletac" + t, Magnifier.card(im, 300), new Point(p.x - 330, p.y));
            return;
          }
          if (cd == null) { Magnifier.hide(); return; }
          // a Counter-Attack in play: the card it copied, on its own and as large as any hovered card, in colour (Marc,
          // #187: laid over the Counter-Attack it was too small to read; Mark 24 Dec 2026 "yes")
          Card copied = cd == Card.COUNTER_ATTACK && cd == g.played() && !twoCards(g) ? g.effectiveCard() : null;
          if (copied == Card.COUNTER_ATTACK) copied = null;
          BufferedImage im = CardFaces.image(copied != null ? copied : cd); if (im == null) return;
          Point p = new Point(0, 0); SwingUtilities.convertPointToScreen(p, CardTable.this);
          Magnifier.show(CardTable.this, "table" + cd + (copied != null ? ":" + copied : ""), Magnifier.card(im, 300), new Point(p.x - 330, p.y));
        }
        @Override public void mouseExited(MouseEvent e) { Magnifier.hide(); }
      };
      addMouseMotionListener(zoom); addMouseListener(zoom);
    }
    @Override public String getToolTipText(MouseEvent e) {
      Game g = c.game(); if (g == null) return null;
      if (deckR(0).contains(e.getPoint())) return I18n.t("ui.panel.deck", g.deckSize());
      if (discR(0).contains(e.getPoint())) return I18n.t("ui.panel.discards", g.discardSize());
      if (g.gmtDeck() && deckR(1).contains(e.getPoint())) return I18n.t("ui.panel.tacDeck", g.tacticianDeckSize());
      if (g.gmtDeck() && discR(1).contains(e.getPoint())) {
        StringBuilder sb = new StringBuilder("<html>" + I18n.t("ui.panel.tacDiscards", g.tacticianDiscard().size()));
        for (Tactician t : g.tacticianDiscard()) sb.append("<br>• ").append(I18n.text().tactician(t));
        return sb.append("</html>").toString();
      }
      return null;
    }
    @Override public void doLayout() { manifestBtn.setBounds(getWidth() - 12 - MF_BTN, getHeight() - 12 - MF_BTN, MF_BTN, MF_BTN); }
    @Override protected void paintComponent(Graphics g0) {
      boolean mfOn = !Game.alphaRules && c.game() != null;
      if (manifestBtn.isVisible() != mfOn) manifestBtn.setVisible(mfOn);
      Graphics2D gr = (Graphics2D) g0.create();
      gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gr.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      gr.setColor(new Color(0x1f4a2e)); gr.fillRoundRect(4, 4, getWidth() - 8, getHeight() - 8, 14, 14);
      gr.setColor(new Color(0x8c7a52)); gr.setStroke(new BasicStroke(2f)); gr.drawRoundRect(4, 4, getWidth() - 8, getHeight() - 8, 14, 14);
      if (board.plays.overTable) board.plays.paintDropHint(gr, this, play);   // a landed card dragged here: dropped, it goes onto the played pile (#157)
      Game g = c.game(); if (g == null) return;
      Font lab = new Font("SansSerif", Font.BOLD, 10);
      gr.setFont(lab); gr.setColor(Color.WHITE);
      label(gr, I18n.t("ui.panel.inPlay"), play.x, 18, play.width);
      // the card(s) in play, with the playing side's colour beside them
      Card p = g.played();
      if (p != null) {
        Card[] ep = g.epicCards();
        if (twoCards(g)) {   // EPIC: both of the turn's cards, side by side (hover either to read it)
          Card[] two = corner(g);
          for (Object[] o : new Object[][] { { two[0], epicA }, { two[1], epicB } }) {
            Rectangle r = (Rectangle) o[1]; BufferedImage im = CardFaces.image((Card) o[0]);
            if (board.plays.onBoard((Card) o[0])) { gr.setColor(new Color(255, 255, 255, 60)); gr.drawRoundRect(r.x, r.y, r.width, r.height, 6, 6); continue; }   // still on the battlefield: its place waits for it
            gr.setColor(new Color(0, 0, 0, 90)); gr.fillRoundRect(r.x + 3, r.y + 3, r.width, r.height, 6, 6);
            if (im != null) gr.drawImage(im, r.x, r.y, r.width, r.height, null);
          }
          gr.setColor(board.sideColor(g.active())); gr.fillRect(epicA.x, epicA.y + epicA.height + 4, epicB.x + epicB.width - epicA.x, 4);
        } else {
          // Counter-Attack: the card it copied laid over it, in greyscale, as CCA (Mark, 3 Dec 2026: "Still not putting
          // setting selection onto played cards - LIKE IT DOES IN CCA !!!!!!!"; core "Last turn's cards and Counter-Attack")
          BufferedImage im = p == Card.COUNTER_ATTACK ? CardFaces.counterPlayedZoom(g) : CardFaces.image(p);
          if (board.plays.onBoard(p)) { im = null; gr.setColor(new Color(255, 255, 255, 60)); gr.drawRoundRect(play.x, play.y, play.width, play.height, 10, 10); }   // still on the battlefield: its place waits for it
          if (im != null && (p != Card.COUNTER_ATTACK || im == CardFaces.image(p))) gr.drawImage(im, play.x, play.y, play.width, play.height, null);
          else if (im != null) {   // fitted to the In Play area: two cards laid one over the other are wider and taller than one
            double f = Math.min(play.width / (double) im.getWidth(), play.height / (double) im.getHeight());
            gr.drawImage(im, play.x, play.y, (int) Math.round(im.getWidth() * f), (int) Math.round(im.getHeight() * f), null);
          }
          gr.setColor(board.sideColor(g.active())); gr.fillRect(play.x + play.width + 2, play.y, 5, play.height);
        }
        Card eff = g.effectiveCard();
        if (eff != null && eff != p && (p != Card.COUNTER_ATTACK || twoCards(g))) { gr.setColor(GOLD); label(gr, "= " + I18n.card(eff), play.x, play.y + play.height + 14, play.width + 8); }
      } else { gr.setColor(new Color(255, 255, 255, 60)); gr.drawRoundRect(play.x, play.y, play.width, play.height, 10, 10); }
      // the piles: Command cards; Tactician cards below them once the game uses that deck
      gr.setColor(Color.WHITE);
      label(gr, I18n.t("ui.panel.commandCards"), px, 18, getWidth() - px - 8);
      List<Card> disc = g.discardPile();
      pile(gr, deckR(0), CardFaces.back(), g.deckSize(), true);
      pile(gr, discR(0), disc.isEmpty() ? null : CardFaces.image(disc.get(disc.size() - 1)), g.discardSize(), false);
      if (g.gmtDeck()) {
        gr.setColor(Color.WHITE);
        label(gr, I18n.t("ui.panel.tacticianCards"), px, deckR(1).y - 8, getWidth() - px - 8);
        List<Tactician> td = g.tacticianDiscard();
        pile(gr, deckR(1), CardFaces.tacticianBack(), g.tacticianDeckSize(), true);
        pile(gr, discR(1), td.isEmpty() ? null : CardFaces.tactician(td.get(td.size() - 1)), td.size(), false);
      }
      gr.dispose();
    }
    /** A small card (or an empty outline) with its count in a badge. */
    void pile(Graphics2D gr, Rectangle r, BufferedImage im, int n, boolean stack) {
      if (im != null) {
        if (stack) for (int i = Math.min(3, n / 15); i > 0; i--) gr.drawImage(im, r.x + i * 2, r.y - i * 2, r.width, r.height, null);
        gr.drawImage(im, r.x, r.y, r.width, r.height, null);
      } else { gr.setColor(new Color(255, 255, 255, 60)); gr.setStroke(new BasicStroke(1f)); gr.drawRoundRect(r.x, r.y, r.width, r.height, 6, 6); }
      String t = String.valueOf(n);
      gr.setFont(new Font("SansSerif", Font.BOLD, 11));
      int tw = gr.getFontMetrics().stringWidth(t) + 8;
      int bx = r.x + (r.width - tw) / 2, by = r.y + r.height - 6;
      gr.setColor(new Color(0, 0, 0, 200)); gr.fillRoundRect(bx, by, tw, 16, 8, 8);
      gr.setColor(Color.WHITE); gr.drawString(t, bx + 4, by + 12);
    }
    /** Text that fits its width: smaller type, then onto more lines (never cut: core "Wrap, never truncate"). */
    void label(Graphics2D gr, String t, int x, int y, int w) {
      Font f = new Font("SansSerif", Font.BOLD, 10); gr.setFont(f);
      gr.setFont(TextFit.shrink(gr, f, t, w, 8));
      TextFit.draw(gr, t, x, y, w, -1);
    }
  }
  /** The card under the pointer while it is dragged from the hand to the battlefield. */
  static final class DragGhost {
    static JWindow win; static BufferedImage shown; static int shownW;
    static void show(Component owner, BufferedImage im, int w, Point screen) {
      int h = im.getHeight() * w / im.getWidth();
      if (win == null || shown != im || shownW != w) {
        hide();
        Window ow = SwingUtilities.getWindowAncestor(owner);
        win = new JWindow(ow); win.setFocusableWindowState(false);
        JLabel l = new JLabel(ccue.ui.SharpIcon.of(im, w, h)); l.setBorder(BorderFactory.createLineBorder(new Color(0xc9a640), 2));
        win.setContentPane(l); win.pack();
        try { win.setOpacity(0.85f); } catch (RuntimeException | Error ignored) { }   // where translucency is supported
        shown = im; shownW = w;
      }
      win.setLocation(screen.x - win.getWidth() / 2, screen.y + 12);   // just below the pointer, so the drop hex stays visible
      if (!win.isVisible()) win.setVisible(true);
    }
    static void hide() { if (win != null) { win.dispose(); win = null; shown = null; } }
  }

  /**
   * The seat of the player whose pointer is shown (side, Commander in Chief). When the table's record does not name him
   * (Mark, P406 Halle v toganalper, 4 Dec 2026: "Pointer is STILL in the wrong orientation between players with opposing
   * views of the board"; the name a pointer carries is the player's own name to show in games, which the roster need not
   * hold), another player's pointer in a two-sided game is the opponent's: the side across the table from this seat.
   */
  Object[] pointerSeat(String who) {
    Object[] s = c.seatOf(who);
    if (s != null || who == null) return s;
    Side mine = c.playerSide();
    if (mine == null || who.isEmpty() || who.equals(c.myName())) return null;
    return new Object[] { mine.other(), Boolean.TRUE };
  }
}

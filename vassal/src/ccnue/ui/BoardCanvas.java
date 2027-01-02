// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.ui.Coach;
import ccue.ui.TourPhases;
import ccue.ui.ProjectingGraphics;
import ccue.ui.TiltView;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;
import ccnue.ui.ViewOptions.Opt;

/** The battlefield: terrain, minis, highlights, arrows and the combat window. */
public final class BoardCanvas extends JComponent {
  /** Outline of a unit ordered to March Move (EPIC Corps Command Stars). */
  static final Color MARCH = new Color(120, 200, 255);
  /** An ordered unit's hex border: a mid-blue, as the Finder's selection (Mark, 10 Nov 2026). */
  static final Color ORDER_BLUE = ccue.ui.UnitStates.ORDER_BLUE;
  static final double R = 75, SQ3 = Math.sqrt(3);
  static final int MARGIN = 26, BANNER = 34;
  static final Color FIELD = new Color(0xd5dcae), FIELD_LINE = new Color(255, 255, 240, 150), FRAME = new Color(0x2f3b2a);
  static final Color[] SIDE = { new Color(0xb3202a), new Color(0x1f3a8a) };
  /** Army colours (bands, unit rings): the block colours (nationColor). */
  private static final Map<String, BufferedImage> SQUARES = new HashMap<>();
  /**
   * A square marker in the army's colour: the French their blue set; the British and Spanish the red and yellow set; the
   * other armies the same marker with its red recoloured to the army's colour (Russian green, Austrian grey, Prussian
   * black). The Portuguese use the British markers (Mark, 9 Nov 2026: the published game has no brown ones).
   */
  public static BufferedImage squareMarker(Nation n, int number) {
    int k = Math.max(0, Math.min(6, number));
    if (n == Nation.FRENCH) return relabelled("square_BOTTOM_", k);
    // the Spanish Expansion's own yellow counters (Mark, 17 Dec 2026: "the Spanish square markers are not RED ... Use the
    // square marker of the lead Army - yellow for spanish"; tools/make_spanish_squares.py)
    if (n == Nation.SPANISH && Art.get("square_SPA_1.png") != null) return relabelled("square_SPA_", k);
    BufferedImage base = relabelled("square_TOP_", k);
    if (base == null || n == null || n == Nation.BRITISH || n == Nation.SPANISH || n == Nation.PORTUGUESE) return base;
    return SQUARES.computeIfAbsent(n.name() + k, key -> {
      Color to = nationColor(n);
      BufferedImage o = new BufferedImage(base.getWidth(), base.getHeight(), BufferedImage.TYPE_INT_ARGB);
      for (int y = 0; y < base.getHeight(); y++) for (int x = 0; x < base.getWidth(); x++) {
        int argb = base.getRGB(x, y), a = argb >>> 24, r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        if (r > 120 && g < 110 && b < 110) {   // the red: same shade, the army's colour
          double f = r / 217.0;
          argb = (a << 24) | (Math.min(255, (int) (to.getRed() * f)) << 16) | (Math.min(255, (int) (to.getGreen() * f)) << 8) | Math.min(255, (int) (to.getBlue() * f));
        }
        o.setRGB(x, y, argb);
      }
      return o;
    });
  }
  /**
   * The printed markers are SQUARE 1 to 4. A track of 5 or 6 slots (Epic; Mark, 29 Nov 2026: "the number markers for that
   * track, extended up to max slot 6") gets 5 and 6 drawn on the 4; 0 is the generic marker, SQUARE with no number (a
   * spare marker such as Inspired Tacticians' Hasty Square, which holds no slot of the track).
   */
  static BufferedImage relabelled(String set, int k) {
    if (k >= 1 && k <= 4) return Art.get(set + k + ".png");
    return SQUARES.computeIfAbsent(set + "#" + k, key -> {
      BufferedImage b = Art.get(set + (k == 0 ? 1 : 4) + ".png");
      if (b == null) return null;
      int w = b.getWidth(); double f = w / 60.0;
      BufferedImage o = new BufferedImage(w, b.getHeight(), BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = o.createGraphics(); g.drawImage(b, 0, 0, null);
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setColor(new Color(b.getRGB((int) (45 * f), (int) (5 * f)), true));   // the label band's yellow, beside the number
      g.fillRect((int) (46 * f), (int) (6 * f), (int) Math.ceil(9 * f), (int) Math.ceil(11 * f));
      if (k > 0) {
        g.setColor(new Color(0x1a1a1a)); g.setFont(new Font(Font.SERIF, Font.BOLD, (int) Math.round(12 * f)));
        FontMetrics fm = g.getFontMetrics(); String t = Integer.toString(k);
        g.drawString(t, (int) (50.5 * f - fm.stringWidth(t) / 2.0), (int) (16 * f));
      }
      g.dispose(); return o;
    });
  }
  /** The army's block colour (Mark, 11 Nov 2026: the blocks' Pantone Uncoated base, the front face in tools/blocks.py
   *  BASE): French 288 U navy, British 199 U warm red, Spanish 109 U golden yellow, Russian 347 U green, Prussian 411 U
   *  warm brownish grey (it must read apart from the French navy). The Portuguese brown and the Austrian grey are as
   *  before (the Austrian blocks are near white, which would vanish as a ring or band). Under white text use
   *  {@link #forText}. */
  public static Color nationColor(Nation n) {
    if (n == null) return new Color(0xdc4359);
    switch (n) {
      case FRENCH: return new Color(0x364f81); case PORTUGUESE: return new Color(0x7a4a24); case SPANISH: return new Color(0xf8cf46);
      case RUSSIAN: return new Color(0x3f9a5d); case AUSTRIAN: return new Color(0x7c8288); case PRUSSIAN: return new Color(0x6e605b);
      default: return new Color(0xdc4359);
    }
  }
  /** An army colour as a background for white text: darkened, same hue, until white on it has a contrast of at least 3:1
   *  (the Spanish gold; the other armies' colours already have it). */
  public static Color forText(Color c) {
    double r = c.getRed(), g = c.getGreen(), b = c.getBlue();
    for (int i = 0; i < 40 && 1.05 / (luminance(r, g, b) + 0.05) < 3.0; i++) { r *= 0.96; g *= 0.96; b *= 0.96; }
    return new Color((int) Math.round(r), (int) Math.round(g), (int) Math.round(b), c.getAlpha());
  }
  static double luminance(double r, double g, double b) { return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b); }
  private static double lin(double v) { v /= 255; return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4); }

  final GamePanel panel;
  final Controller c;
  boolean flipped;
  public void setFlipped(boolean f) {
    if (f != flipped) {   // effects and marches under way turn with the board (Mark, 3 Nov 2026: they stayed on the other side)
      for (CombatAnim a : anims) { a.from = mirror(a.from); a.to = mirror(a.to); }
      for (CombatAnim.Cloud cl : clouds) { Point2D q = mirror(new Point2D.Double(cl.x, cl.y)); cl.x = q.getX(); cl.y = q.getY(); cl.vx = -cl.vx; cl.vy = -cl.vy; }
      for (Object[] m : moving.values()) { @SuppressWarnings("unchecked") List<Point2D> pts = (List<Point2D>) m[0]; List<Point2D> n = new ArrayList<>(); for (Point2D q : pts) n.add(mirror(q)); m[0] = n; }
    }
    flipped = f; repaint();
  }
  /** A board point seen from the other end (the board turned half round). */
  Point2D mirror(Point2D p) { return new Point2D.Double(boardW() - p.getX(), boardH() - p.getY()); }
  Integer selected;            // piece selected for move/combat
  /** The selected unit was picked by the player in this combat phase (a click on it), not left selected from the move
   *  phase (cc-ue-issues #18 [t6.4.137]: "I'm sure I clicked on the Light", and the Line, the last unit moved, attacked). */
  Integer pickedInCombat;
  /** The turn in which {@link #pickedInCombat} was clicked (a pick from an earlier turn does not count). */
  int pickedTurn = -1;
  /** The selected unit was clicked as the attacker in this combat phase, not left selected from the move phase. */
  boolean pickedNow(Game gm) { return selected != null && selected.equals(pickedInCombat) && gm != null && pickedTurn == gm.turn(); }
  /** Units of the decision that could battle h now. */
  static List<Integer> attackersOf(Game gm, Decision d, Hex h) {
    List<Integer> l = new ArrayList<>();
    for (int id : d.pieces) { Piece a = gm.piece(id); if (a != null && !a.isLeader() && Combat.targets(gm, a).contains(h)) l.add(id); }
    return l;
  }
  Hex pendingTarget;           // combat target awaiting Combined Arms choice
  int firstClickStep = -1;     // the game's step and choice when the first click of a double-click came (see click)
  Kind firstClickKind;
  final Set<Integer> cacChosen = new LinkedHashSet<>();
  Hex hover;
  double scale = 1, ox, oy;
  final Map<Integer, Hex> turnStart = new HashMap<>();
  int turnSeen = -1;
  String overrideMovePiece;    // piece id awaiting an override destination click
  /** Manual (#282 stage 2): the piece being dragged, where it is now (screen), and the attacker awaiting its target. */
  Integer manualDrag; Point manualDragAt; Integer manualAttacker, clickAttacker;
  /** Rules OFF (Mark, 17 Nov 2026): the piece in hand is off the battlefield (taken off the Banner track or from the
   *  Off the battlefield window); the unit was taken with its Leader while both are ordered (which was meant is asked). */
  boolean manualRecall, manualAsk;
  /** The piece in hand is a drag within the rules (CCN 5.2's v4 mode), not a Manual move. */
  boolean ruleDrag;
  /** The mode shown, apart from the button that changes it (Mark, 17 Nov 2026: the usual practice for a mode): while the
   *  rules are off, a red edge round the battlefield and a strip at its top, in words as well as colour, with the reason
   *  given when they were turned off. */
  /** The Rules OFF strip as last drawn (screen); a click on it offers the rules back (Mark, 20 Nov 2026: "clicking on the
   *  padlock should pull up the rules on prompt"; core standards, "Rules OFF"). */
  Rectangle rulesStrip;
  /** A roll's title as a film shows it: dice rolled by hand at a unit (a correction, rules off) as the attack they stand
   *  for, without "(Manual)" (Mark, 2 Dec 2026). */
  Msg filmTitle(Msg t) { return film && t != null && "roll.manualAttack".equals(t.key) ? Msg.of("roll.attacks", t.args) : t; }
  void paintRulesOff(Graphics2D sg) { rulesStrip = ccue.ui.RulesOff.paint(sg, getWidth(), getHeight(), I18n.t("ui.rulesOff.strip"), rulesOffReason()); }   // core RulesOff
  /** The reason given when the rules were last turned off (the MANUAL override's last argument), or null. */
  String rulesOffReason() {
    Game gm = g(); if (gm == null) return null;
    List<String> hist = gm.encodedHistory();
    for (int i = hist.size() - 1; i >= 0; i--) {
      try {
        Action a = Action.decode(hist.get(i));
        if (a.type == Action.Type.OVERRIDE && a.args.size() > 4 && "MANUAL".equals(a.arg(1))) return "0".equals(a.arg(3)) ? null : a.arg(a.args.size() - 1);
      } catch (RuntimeException e) { }
    }
    return null;
  }
  /** Rules OFF tools in this game (MANUAL_TOOLS). */
  boolean rulesOffTools() { Game gm = g(); return gm != null && gm.option(Game.MANUAL_TOOLS) && myManual(); }
  /** Rules OFF: a piece off the battlefield brought back onto this hex (from the track, its banner taken back). */
  void recall(Piece p, Hex to) {
    if (p == null || to == null || !p.gone) return;
    panel.overrideWithReason(rulesOffTools() ? "RECALL" : "RESTORE", String.valueOf(p.id), to.toString(), String.valueOf(p.isLeader() ? 1 : p.type.blocks));
  }
  /** This player plays a side in Manual (#282). */
  boolean myManual() { Game gm = g(); if (gm == null || c == null) return false; for (Side s : Side.values()) if (gm.manual(s) && c.canAct(s)) return true; return false; }
  boolean correction() { return myManual() && ViewOptions.on(Opt.MANUAL_CORRECTION); }
  /** In Manual: no hints in correction mode, else as Manual's own option (stage 3). */
  boolean hintsOff() { return myManual() && (correction() || !ViewOptions.on(Opt.MANUAL_HINTS)); }
  /** In Manual: no hover card in correction mode, else as Manual's own option (Mark, 13 Nov 2026: more time is spent over units). */
  boolean hoverOff() { return myManual() && (correction() || !ViewOptions.on(Opt.MANUAL_HOVER)); }
  /** A piece of a side in Manual that this player may move by hand, at this hex (the unit, or with Shift its Leader). */
  /** Manual for the whole table (MANUAL_ALL): a player in Manual may change any piece, the other side's too (Mark, 17 Nov
   *  2026, Czarnowo [t4.3.110]: "When manual mode is on ALL players should be able to make ANY change"). */
  boolean manualAll(Game gm) { return gm.option("MANUAL_ALL") && myManual(); }
  Piece manualPieceAt(Hex h, boolean leader) {
    Game gm = g(); if (gm == null || h == null) return null;
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    Piece p = leader && l != null ? l : u != null ? u : l;
    // in correction mode the other side's pieces too (Mark, 16 Nov 2026, Corunna [t4.5.143]: "Manual should allow free
    // intervention - including opponent pieces"); online each such move is proposed to the other player as any override
    return p != null && manualMay(gm, p.side) ? p : null;
  }
  /** Rules OFF: this player may move or change a piece of this side. Their own, in correction mode any; and with
   *  MANUAL_ALL any piece at all, the opponent's (or the computer's) too (Mark, 19 Nov 2026, Schleiz [t7.1.260]: "Rules off
   *  mode must allow any player to move / change ANY piece"). */
  boolean manualMay(Game gm, Side s) { return gm.manual(s) && (c.canAct(s) || ((correction() || manualAll(gm)) && myManual())); }
  final Set<Integer> aids = new LinkedHashSet<>(); // units with a pinned player aid (as v4/v5's unit-strip click)
  Point lastMouse = new Point();
  /** Cards played, on the battlefield (#157, #177). */
  final CardPlays plays = new CardPlays(this);
  /** A Command card of this side still landed on this battlefield (core v0.204.0 CardLanding.showing): the computer waits for it before it ends its turn. */
  public boolean cardShown(Side s) { return plays.showing(x -> x == s); }
  /** Running combat animations and the frame timer that drives them. */
  final List<CombatAnim> anims = new ArrayList<>();
  /** Smoke and dust left on the field (CombatAnim.Cloud); figures view. Not part of "busy": nothing waits for them. */
  final List<CombatAnim.Cloud> clouds = new ArrayList<>();
  final javax.swing.Timer cloudTimer = new javax.swing.Timer(50, e -> { long now = Clock.now(); clouds.removeIf(c -> c.gone(now)); if (clouds.isEmpty()) ((javax.swing.Timer) e.getSource()).stop(); repaint(); });
  private final Map<Integer, Long> trailAt = new HashMap<>();
  void addClouds(CombatAnim a) {
    if (!figures() || !ViewOptions.on(Opt.ANIMATION)) return;
    clouds.addAll(a.clouds(R, a.start));
    if (clouds.size() > 400) clouds.subList(0, clouds.size() - 400).clear();
    cloudTimer.start();
  }
  final javax.swing.Timer animTimer = new javax.swing.Timer(33, e -> { anims.removeIf(CombatAnim::done); if (anims.isEmpty()) ((javax.swing.Timer) e.getSource()).stop(); repaint(); });
  private int rollsSeen = -1; private Game rollsGame;
  /** Starts animations for dice rolled since the last refresh (silent on loading or a large jump). */
  // ---------------------------------------------------------------- move animation (hex by hex, as in the video)

  final Map<Integer, Hex> lastPos = new HashMap<>();
  int lastPosHistory = -1;
  /** A point on this canvas as a fraction of the battlefield, the same for every player whatever his zoom, pan or view
   *  side (the pointer, Pointer.java); null when no game is shown. */
  double[] toBoardFraction(Point c) {
    if (g() == null || scale <= 0) return null;
    Point2D bp = toBoard(c.x, c.y); double bx = bp.getX(), by = bp.getY(), w = boardW(), h = boardH();
    if (flipped) { bx = w - bx; by = h - by; }
    return new double[] { bx / w, by / h };
  }
  /** The point on this canvas for a fraction of the battlefield (the other players' pointers). */
  Point fromBoardFraction(double fx, double fy) {
    if (g() == null || scale <= 0) return null;
    double w = boardW(), h = boardH(), bx = fx * w, by = fy * h;
    if (flipped) { bx = w - bx; by = h - by; }
    Point2D sp = toScreen(bx, by);
    return new Point((int) Math.round(sp.getX()), (int) Math.round(sp.getY()));
  }
  /** Flares (Alt / Option + click): hex, who, when shown. */
  final ccue.ui.Flares<Hex> flares = new ccue.ui.Flares<>();   // core Flares (v0.147.0)
  static final int FLARE_MS = ccue.ui.Flares.MS;
  final javax.swing.Timer flareTimer = new javax.swing.Timer(30, e -> {
    if (!flares.prune(Clock.now())) ((javax.swing.Timer) e.getSource()).stop();
    repaint();
  });
  /** Show a flare on a hex: rings pulse out from it for a few seconds, with the name of the player who sent it. */
  // ---------------------------------------------------------------- the line of sight thread (LosThread)

  /** The tool is on (the button at the top right, or the v4/v5 toolbar's); Esc or the button again turns it off. */
  public boolean losMode;
  /** This player's thread, and while it is being drawn. */
  LosThread<Hex> los; boolean losDragging;
  /** Other players' shared threads, by who drew them; each fades after LosThread.SHOWN_MS. */
  final Map<String, LosThread<Hex>> losShared = new LinkedHashMap<>();
  final javax.swing.Timer losTimer = new javax.swing.Timer(250, e -> {
    long now = Clock.now(); losShared.values().removeIf(t -> now - t.at > LosThread.SHOWN_MS);
    if (losShared.isEmpty()) ((javax.swing.Timer) e.getSource()).stop();
    repaint();
  });
  public void setLosMode(boolean on) {
    losMode = on; losDragging = false; if (!on) los = null;
    setCursor(on ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : Cursor.getDefaultCursor());
    if (panel != null) panel.note(I18n.t(on ? "ui.los.on" : "ui.los.off", LosThread.shareKeyName()));
    if (losModeListener != null) losModeListener.accept(on);
    repaint();
  }
  /** Told when the line of sight tool is turned on or off, however (CCN 5.2's toolbar keeps its button's icon in step). */
  public static java.util.function.Consumer<Boolean> losModeListener;
  void losModifiers(MouseEvent e) { if (los != null) los.shared = LosThread.shareDown(e); }
  /** The drag ends: a thread from hex to hex stays shown (and goes to the other players when shared); a click clears it. */
  void losReleased(MouseEvent e) {
    if (los == null) { repaint(); return; }
    Hex h = hexAt(e.getPoint()); if (h != null) los.to = h.equals(los.from) ? null : h;
    losModifiers(e);
    if (los.to == null) los = null;
    else if (los.shared) c.shareLos(los.from, los.to);
    repaint();
  }
  /** Another player's shared thread (or a clear, to == null). */
  public void losFrom(String who, Hex from, Hex to) {
    String k = who == null ? "" : who;
    if (from == null || to == null) losShared.remove(k);
    else { losShared.remove(k); losShared.put(k, new LosThread<>(from, to, true, k)); losTimer.start(); }
    repaint();
  }
  void paintLosThreads(Graphics2D g) {
    long now = Clock.now();
    for (LosThread<Hex> t : losShared.values()) {
      float left = (LosThread.SHOWN_MS - (now - t.at)) / 1500f;
      paintLosThread(g, t, Math.min(1f, left));
    }
    if (los != null) paintLosThread(g, los, 1f);
  }
  void paintLosThread(Graphics2D g, LosThread<Hex> t, float alpha) {
    Game gm = g(); if (gm == null || t.from == null) return;
    Point2D a = centre(t.from), b = t.to == null ? null : centre(t.to);
    Set<Hex> bl = t.to == null ? null : ccnue.engine.Combat.losBlockers(gm, t.from, t.to, false);
    List<Shape> shapes = new ArrayList<>(); List<Point2D> crosses = new ArrayList<>();
    if (bl != null) for (Hex h : bl) {
      Point2D c0 = centre(h); shapes.add(hexPath(c0, R - 3));
      double dx = b.getX() - a.getX(), dy = b.getY() - a.getY(), u = ((c0.getX() - a.getX()) * dx + (c0.getY() - a.getY()) * dy) / (dx * dx + dy * dy);
      crosses.add(new Point2D.Double(a.getX() + u * dx, a.getY() + u * dy));   // where the line crosses that hex, nearest its centre
    }
    // Field Works on the first hex that face the far one (Mark, 20 Nov 2026): the line dashed red, no key needed
    Boolean protect = t.to == null ? null : ccnue.engine.Combat.fieldWorksProtect(gm, t.from, t.to);
    String label = null;
    if (t.to != null) {
      label = I18n.t(bl == null ? "ui.los.clear" : "ui.los.blocked", ccnue.engine.Board.distance(t.from, t.to));
      if (protect != null) label += "\n" + I18n.t(protect ? "ui.los.worksProtect" : "ui.los.worksNot");
      if (t.who != null) label = I18n.t("ui.los.from", t.who) + "\n" + label;
      else if (t.shared) label += "\n" + I18n.t("ui.los.shared");
    }
    LosThread.paint(g, a, b, bl != null, shapes, crosses, hexPath(a, R - 4), b == null ? null : hexPath(b, R - 4), Boolean.TRUE.equals(protect), label, R, alpha);
  }
  public void flareAt(Hex h, String who) { if (h == null) return; flares.add(h, who, Clock.now()); flareTimer.start(); repaint(); }
  void paintFlares(Graphics2D g) { flares.paint(g, this::centre, R, Clock.now()); }
  /** pieceId -> path of hex centres and its start time */
  final Map<Integer, Object[]> moving = new HashMap<>();
  /**
   * Call Forward Reserves is a placement, not a move (Mark, 17 Nov 2026): the hex it leaves flashes blue and the hex it is
   * placed on red, while the piece (and a Leader with it) fades out where it was and fades in where it is placed.
   * pieceId -> { from hex, to hex, start time }.
   */
  final Map<Integer, Object[]> placing = new HashMap<>();
  static final int PLACE_MS = 1600;
  /** The decision being answered before the last refresh (to know a step was Call Forward Reserves' placement). */
  String lastDecKey;
  final javax.swing.Timer placeTimer = new javax.swing.Timer(30, e -> {
    long now = Clock.now();
    placing.values().removeIf(m -> now - (Long) m[2] > PLACE_MS + 500);
    if (placing.isEmpty()) ((javax.swing.Timer) e.getSource()).stop();
    repaint();
  });
  /** A placed piece's fade: 0..1 progress of the placement, or -1 when it is not being placed. */
  /** The roll whose flags the unit of a flags or retreat decision is answering (the last of this turn's few rolls at it
   *  with a flag), or null. */
  static Combat.Roll flagsRoll(Game gm, Decision dn) {
    if (gm == null || dn == null || (dn.kind != Kind.IGNORE_FLAGS && dn.kind != Kind.RETREAT) || dn.pieces.isEmpty()) return null;
    int n = gm.rolls.size();
    for (int j = n - 1; j >= Math.max(0, Math.max(gm.turnRollStart, n - 3)); j--) {
      Combat.Roll r = gm.rolls.get(j);
      if (r.targetId == dn.pieces.get(0) && CombatAnim.attackRoll(r))
        return r.faces != null && r.faces.contains(Face.FLAG) && !(r.title != null && "roll.attacksRetire".equals(r.title.key)) ? r : null;
    }
    return null;
  }
  /** The unit that threw a roll, or null. */
  static Piece rollAttacker(Game gm, Combat.Roll r) {
    if (r == null || r.title == null || r.title.args.length == 0 || !(r.title.args[0] instanceof Msg.P)) return null;
    try { return gm.piece(((Msg.P) r.title.args[0]).id); } catch (RuntimeException e) { return null; }
  }
  /** "(ranged attack by British Line Infantry unit)": what brought the flags, for the flags prompt (Mark, MD15 v Bernabot,
   *  1 Dec 2026 [t10.4.292]: "what happened to the GHC battleback against the P-LN ??" - the fire came from two hexes
   *  away while another unit stood beside his; "make sure that the attacker is clearer ... summarise the battle e.g from
   *  ranged attack by British Line Infantry"; no hex references, they are meaningless to players). */
  static String flagsBy(Game gm, Decision dn) {
    Combat.Roll r = flagsRoll(gm, dn); Piece a = rollAttacker(gm, r);
    if (a == null) return null;
    String k = r.title.key;
    return I18n.t("roll.firesAt".equals(k) ? "ui.flags.byFire" : "roll.battlesBack".equals(k) ? "ui.flags.byBattleBack" : "ui.flags.byMelee", I18n.piece(gm, a));
  }
  /** The attacker's hex flashing while the flags are answered: its step, hex and start (Mark, 1 Dec 2026: "perhaps flash
   *  the attacker hex 2 or 3 times as the retreat options are displayed"). */
  int attackerFlashStep = -1; Hex attackerFlashHex; long attackerFlashStart;
  static final int ATTACKER_FLASH_MS = 1800, ATTACKER_FLASHES = 3;
  final javax.swing.Timer attackerFlashTimer = new javax.swing.Timer(30, e -> {
    if (Clock.now() - attackerFlashStart > ATTACKER_FLASH_MS) ((javax.swing.Timer) e.getSource()).stop();
    repaint();
  });
  /** Starts the attacker's flash once for each flags or retreat decision of this screen's player. */
  void flashAttacker(Game gm, Decision dn) {
    if (gm == null || dn == null || gm.historySize() == attackerFlashStep) return;
    Piece a = rollAttacker(gm, flagsRoll(gm, dn));
    if (a == null || a.gone || a.hex == null) return;
    attackerFlashStep = gm.historySize(); attackerFlashHex = a.hex; attackerFlashStart = Clock.now();
    attackerFlashTimer.start(); repaint();
  }
  /** The flash: a gold ring and wash on the attacker's hex, three pulses. */
  void paintAttackerFlash(Graphics2D g) {
    Game gm = g();
    if (attackerFlashHex == null || gm == null || gm.historySize() != attackerFlashStep) return;
    double t = (Clock.now() - attackerFlashStart) / (double) ATTACKER_FLASH_MS; if (t < 0 || t > 1) return;
    double s = Math.sin(t * Math.PI * ATTACKER_FLASHES); int a = (int) (230 * s * s);
    Stroke was = g.getStroke(); g.setStroke(new BasicStroke(5f));
    Shape hx = hexPath(centre(attackerFlashHex), R - 3);
    g.setColor(new Color(255, 200, 40, a / 3)); g.fill(hx); g.setColor(new Color(255, 200, 40, a)); g.draw(hx);
    g.setStroke(was);
  }
  /** Units placed by Short Supply, marked for a while (supplyGone): id to {the turn it was placed in, 1 for the Tactician
   *  card, 1 while it was placed in the steps the board showed last}. */
  final Map<Integer, int[]> supplyMark = new HashMap<>();
  /** How long a Short Supply mark stays (Mark, 21 Dec 2026): the Command card's (base game) until the turn it was played
   *  in is over; the Tactician card's (played before ordering) until ordering starts, i.e. once a step after its own has
   *  come with the order, move or fight stage on. The Tactician card bars no unit from battling, so nothing is left to
   *  show; the Command card's own unit may not battle that turn (Combat: Piece.shortSupplied), shown on its hover card. */
  static boolean supplyGone(Game gm, int[] v) {
    if (gm.phase() == Game.Phase.OVER) return false;
    // the Command card: its unit is placed by the step that ends the turn it was played in, so "until that turn is over"
    // had it gone before anyone saw it; it stays through the turn that follows, the other side's (GameCommentsCheck,
    // overnight review 1 Jan 2027; Mark, 21 Dec 2026: "should disappear once the turn finishes (base game)")
    if (v[1] == 0) return gm.turnNumber() > v[0] + 1;
    if (gm.turnNumber() > v[0]) return true;
    if (v[2] != 0) return false;
    Decision d = gm.decision();
    return gm.phase() == Game.Phase.MOVE || gm.phase() == Game.Phase.COMBAT || gm.phase() == Game.Phase.END || (d != null && d.kind == Kind.ORDER);
  }
  /** The amber ring and "Short Supply" tag over each unit Short Supply placed (see animateMoves). */
  void paintSupplyMarks(Graphics2D g) {
    Game gm = g(); if (gm == null || supplyMark.isEmpty()) return;
    Stroke was = g.getStroke();
    for (Map.Entry<Integer, int[]> me : supplyMark.entrySet()) {
      Piece p = gm.piece(me.getKey()); if (p == null || p.gone || p.hex == null) continue;
      if (supplyGone(gm, me.getValue())) continue;   // gone with its turn (or ordering), before the next refresh clears it
      Point2D c = centre(p.hex);
      g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10f, new float[] { 10f, 7f }, 0f));
      g.setColor(new Color(240, 160, 20, 230)); g.draw(hexPath(c, R - 4));
      String t = I18n.t("ui.board.shortSupplied");
      g.setFont(new Font("SansSerif", Font.BOLD, (int) Math.max(10, Math.round(R * 0.22)))); FontMetrics fm = g.getFontMetrics();
      double tw = fm.stringWidth(t) + 10, th = fm.getAscent() + 4, tx = c.getX() - tw / 2, ty = c.getY() - R * 0.98;
      g.setColor(new Color(240, 160, 20, 235)); g.fill(new java.awt.geom.RoundRectangle2D.Double(tx, ty, tw, th, 8, 8));
      g.setColor(new Color(40, 25, 0)); g.drawString(t, (float) (tx + 5), (float) (ty + fm.getAscent() + 1));
    }
    g.setStroke(was);
  }
  double placeAt(int id) { Object[] m = placing.get(id); return m == null ? -1 : Math.min(1, (Clock.now() - (Long) m[2]) / (double) PLACE_MS); }
  /** The placed piece's opacity: fading out (first part), unseen a moment, fading in (last part). */
  static AlphaComposite placeAlpha(double pf) {
    float a = pf < 0.42 ? (float) (1 - pf / 0.42) : pf < 0.58 ? 0f : (float) ((pf - 0.58) / 0.42);
    return AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, a)));
  }
  /** The placement's flashes: the hex left in blue, the hex taken in red, pulsing, fading at the end. */
  void paintPlacements(Graphics2D g) {
    long now = Clock.now();
    for (Object[] m : placing.values()) {
      double t = (now - (Long) m[2]) / (double) PLACE_MS; if (t < 0) continue;
      double pulse = 0.55 + 0.45 * Math.sin(t * Math.PI * 4), fade = t > 1 ? Math.max(0, 1 - (t - 1) / (500.0 / PLACE_MS)) : 1;
      int a = (int) (200 * pulse * fade);
      Stroke was = g.getStroke(); g.setStroke(new BasicStroke(5f));
      g.setColor(new Color(60, 120, 255, a / 2)); g.fill(hexPath(centre((Hex) m[0]), R - 3)); g.setColor(new Color(60, 120, 255, a)); g.draw(hexPath(centre((Hex) m[0]), R - 3));
      g.setColor(new Color(230, 40, 40, a / 2)); g.fill(hexPath(centre((Hex) m[1]), R - 3)); g.setColor(new Color(230, 40, 40, a)); g.draw(hexPath(centre((Hex) m[1]), R - 3));
      g.setStroke(was);
    }
  }
  static final int HEX_MS = 230;
  /** A film in figures walks its moves (Mark, 3 Dec 2026: figures' legs move as they move): each hex takes this long, so
   *  a stride is seen; at the table and in blocks, HEX_MS. */
  static final int FILM_WALK_MS = 420;
  int hexMs() { return film && figures() ? FILM_WALK_MS : brisk ? HEX_MS / 2 : HEX_MS; }
  /** Several steps wait their turn (CCNUEModule.SHOW_BRISK): moves go at twice the pace so the board catches up while
   *  every cause is still seen before its effect; dice keep their throw (their hits are timed from it). Never in films. */
  public static volatile boolean brisk;
  final javax.swing.Timer moveTimer = new javax.swing.Timer(30, e -> {
    long now = Clock.now();
    moving.values().removeIf(m -> now - (Long) m[1] > (long) hexMs() * (((List<?>) m[0]).size() - 1));
    follow();
    if (moving.isEmpty()) { ((javax.swing.Timer) e.getSource()).stop(); followId = null; }
    repaint();
  });
  // ---------------------------------------------------------------- lost blocks: the figure falls and fades (blocks go toward the winner's banner line)

  final Map<Integer, Integer> lastBlocks = new HashMap<>();
  /** {image, x, y, start ms, scale, figure?} */
  final List<Object[]> losses = new ArrayList<>();
  static final int LOSS_MS = 1100;
  final javax.swing.Timer lossTimer = new javax.swing.Timer(30, e -> {
    long now = Clock.now();
    losses.removeIf(o -> now - (Long) o[3] > LOSS_MS + 400);
    if (losses.isEmpty()) ((javax.swing.Timer) e.getSource()).stop();
    repaint();
  });
  void noteLosses(Game gm, boolean animate) {
    // the step's dice still to be shown: what they cause waits for them (review of 14 Dec 2026, findings 4, 7, 8)
    boolean diced = animate && trayStart > 0 && (ViewOptions.on(Opt.ANIMATION) || closeUp());
    long diceLanded = diced ? resultsAt() - 450 : 0;
    for (Piece p : gm.pieces()) {
      if (p.isLeader()) {   // a Leader lost stays on the board until the dice that took him have landed (finding 4)
        int now = p.gone ? 0 : 1; Integer was = lastBlocks.get(p.id); Hex at = lastPos.get(p.id);
        if (diced && was != null && was == 1 && now == 0 && at != null && !p.exited && diceLanded > Clock.now())
          ghosts.put(p.id, new Object[] { at, diceLanded + LOSS_MS / 2 });
        lastBlocks.put(p.id, now);
        continue;
      }
      int now = p.gone ? 0 : p.blocks; Integer was = lastBlocks.get(p.id);
      // blocks won back by a roll (Rally) come once its dice have landed (finding 8)
      if (diced && was != null && !p.gone && now > was && diceLanded > Clock.now()) gains.put(p.id, new long[] { was, diceLanded });
      Hex at = p.hex != null ? p.hex : lastPos.get(p.id);
      // a Garrison relieved by the unit that moves in simply goes (Mark, P406 Halle, 4 Dec 2026: "the garrison should just
      // disappear - no need to have the old block rise up"); only one lost in battle falls
      boolean relieved = p.gone && p.type != null && p.type.is(Trait.GARRISON) && at != null && gm.unitAt(at) != null && gm.unitAt(at).side == p.side;
      if (animate && was != null && now < was && at != null && !p.exited && !relieved && (ViewOptions.on(Opt.ANIMATION) || closeUp())) {
        boolean figures = figures();
        BufferedImage im = Art.get((figures ? "fig_" : "mini_") + artName(p) + ".png");
        if (im != null) {
          double sc = figures ? figureScale(p, im) : blockScale(p, im);
          Point2D c = centre(at);
          long[] when = lossTimes(gm, p.id, was - now);
          // each block leaves the unit at the moment its falling copy starts, so the block standing and the block going are
          // never both seen (Mark, Roliça 227d83, 15 Dec 2026: "two blocks show when only 1 remains")
          for (int k = 0; k < when.length; k++) when[k] += k * 180L;
          for (int k = 0; k < was - now; k++) {
            double ox = (k - (was - now - 1) / 2.0) * R * 0.35;
            // a block goes toward the banner line of the side that wins it (Mark, Roliça 227d83, 15 Dec 2026: "the final
            // block ... should move towards the opposing banner line and fade"): down the screen when that side's track
            // is at the bottom (as paintEdgeBanners places it), else up
            double toward = (p.side.other() == Side.BOTTOM) != flipped ? 1 : -1;
            losses.add(new Object[] { im, c.getX() + ox, c.getY() + R * 0.1, when[k], sc, figures, false, toward });
          }
          held.put(p.id, when);   // the blocks stay until their dice have landed
          // a unit eliminated stands as itself, label, strength and formation, until its dice have landed and its
          // blocks fall one by one (finding 7: it was swapped at once for a row of loose blocks)
          if (p.gone) { long last = 0; for (long x : when) last = Math.max(last, x); ghosts.put(p.id, new Object[] { at, last }); }
          lossTimer.start();
        }
      }
      lastBlocks.put(p.id, now);
    }
  }
  /** Blocks still standing on the board until the dice that took them have landed: unit id -> when each falls. */
  final Map<Integer, long[]> held = new HashMap<>();
  /** Units and Leaders gone in the step, still drawn where they stood until the dice that took them have landed:
   *  id -> {hex, until (Clock ms)}. */
  final Map<Integer, Object[]> ghosts = new HashMap<>();
  /** Blocks won back in the step, shown once its dice have landed: id -> {blocks before, when}. */
  final Map<Integer, long[]> gains = new HashMap<>();
  /** Until when a piece gone or blocks gained are still held for their dice. */
  long goneUntil() {
    long now = Clock.now(), u = 0;
    for (Object[] o : ghosts.values()) u = Math.max(u, (Long) o[1]);
    for (long[] x : gains.values()) u = Math.max(u, x[1]);
    if (u <= now) { ghosts.clear(); gains.clear(); }
    return u;
  }
  /** The unit (or Leader) gone in this step and still shown on hex h, as it stood, or null. */
  Piece ghostAt(Game gm, Hex h, boolean leader) {
    if (ghosts.isEmpty() || h == null) return null;
    long now = Clock.now();
    for (Map.Entry<Integer, Object[]> e : ghosts.entrySet()) {
      if (!h.equals(e.getValue()[0]) || (Long) e.getValue()[1] <= now) continue;
      Piece p = gm.piece(e.getKey()); if (p == null || p.isLeader() != leader) continue;
      int b = leader ? p.blocks : shownBlocks(p); if (!leader && b <= 0) continue;
      Piece q = p.shownAs(b); q.hex = h; q.gone = false;
      return q;
    }
    return null;
  }
  /** The blocks drawn for a unit: its blocks, and any whose dice are still being shown. */
  int shownBlocks(Piece u) {
    long[] gn = gains.get(u.id);
    if (gn != null) { if (gn[1] > Clock.now()) return (int) gn[0]; gains.remove(u.id); }
    long[] t = held.get(u.id); if (t == null) return u.blocks;
    long now = Clock.now(); int k = 0; for (long x : t) if (x > now) k++;
    if (k == 0) { held.remove(u.id); return u.blocks; }
    // eliminated: the blocks still to fall. Also for the copy ghostAt draws in its place (not gone, its blocks already
    // those still to fall): adding them again showed two blocks for the last one (Mark, Roliça 227d83, 15 Dec 2026)
    if (u.gone || ghosts.containsKey(u.id)) return k;
    return Math.min(Math.max(u.blocks, u.type.blocks), u.blocks + k);
  }
  /** The unit as the board shows it (hover cards follow the board, not the game; core standard "The board never runs
   *  ahead of the game", Mark 25 Nov 2026). */
  Piece shown(Piece u) { if (u == null || u.isLeader()) return u; int s = shownBlocks(u); return s == u.blocks ? u : u.shownAs(s); }
  /** What the open hover card shows; a card open while the blocks come off is redrawn in place (Mark, 25 Nov 2026: "So
   *  the card will update in place, once the dice roll? great!"). */
  String hoverShown;
  String hoverSig(Game gm, Hex h) {
    if (gm == null || h == null) return "";
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    return (u == null ? "-" : u.id + ":" + shownBlocks(u)) + "/" + (l == null ? "-" : String.valueOf(l.id));
  }
  void refreshHoverCard() {
    if (hover == null || hoverShown == null) return;
    Object k = Magnifier.key(); if (!(hover.equals(k) || ("min" + hover).equals(k))) return;
    if (!hoverSig(g(), hover).equals(hoverShown)) { hoverShown = null; SwingUtilities.invokeLater(this::showHover); }
  }
  /** The time the dice on the board take to land and settle (ms), before their hits are shown. */
  static long settleMs() { return ViewOptions.on(Opt.DICE_ON_BOARD) ? 1900 : 1100; }
  /**
   * The time this roll's own dice take to settle on the board, with a moment to read them (Rolica playtest, 12 Nov 2026:
   * "hits still come off too early. Wait til the roll settles on the board"): each die is thrown up to 0.15 s late and
   * a further 0.06 s after the one before, and tumbles for up to 1.6 s (Dice3D.Throw); flags thrown again by lancers
   * start 1 s later. A fixed 1.9 s was too short for five dice or more, and for lancers.
   */
  static long settleMs(Combat.Roll r) { return settleMs(r, -1); }
  /**
   * The same, from the dice themselves (cause before effect, Mark 14 Dec 2026: "a viewer always sees a cause before its
   * effect"): roll {@code ri}'s dice are thrown with fixed seeds (paintBoardDice), so the time the last of them settles is
   * known exactly, as CCA's rollShownAt; then the moment the board takes to show them settled (rings, result) and a
   * moment to read them. An unknown roll (ri &lt; 0) is estimated as before.
   */
  static long settleMs(Combat.Roll r, int ri) {
    if (!ViewOptions.on(Opt.DICE_ON_BOARD) || r == null) return settleMs();
    double end = ri >= 0 ? throwEnd(r, ri, 0) : -1;
    if (end < 0) {
      int n = (r.faces == null ? 0 : r.faces.size()) + (r.reroll == null ? 0 : r.reroll.size());
      end = 0.15 + 0.06 * Math.max(0, n - 1) + 1.6;
      if (r.reroll != null && !r.reroll.isEmpty()) end = Math.max(end, 1.0 + 0.15 + 1.6);
    } else end += 0.15;   // paintBoardDice draws them settled (rings, result) 0.15 s after the last lands
    return Math.max(settleMs(), Math.round((end + 0.35) * 1000));
  }
  /** When the last die of roll {@code from + b} settles (seconds after the throw), with the seeds paintBoardDice throws
   *  them with (seeded by the roll's own index, so a roll shown again with the next, or alone, throws the same: review of
   *  14 Dec 2026); -1 when it has no dice. */
  static double throwEnd(Combat.Roll r, int from, int b) {
    List<Face> dice = new ArrayList<>(); List<Boolean> again = new ArrayList<>();
    boolean lancers = r.reroll != null && r.kept != null && !r.reroll.isEmpty();
    if (lancers) { for (Face f : r.kept) { dice.add(f); again.add(false); } for (Face f : r.reroll) { dice.add(f); again.add(true); } }
    else if (r.faces != null) for (Face f : r.faces) { dice.add(f); again.add(false); }
    if (dice.isEmpty()) return -1;
    double end = 0;
    for (int i = 0; i < dice.size(); i++)
      end = Math.max(end, new Dice3D.Throw(dice.get(i), 0, 0, 0, 0, (from + b) * 104729L + i, again.get(i) ? 1.0 : i * 0.06).end());
    return end;
  }
  /**
   * When each of a unit's lost blocks falls (Eylau playtest, 11 Nov 2026, [t3.4.80]: "attacker dice came up too quickly
   * after FS dice were resolved"): a block lost to a roll of the step falls once that roll's dice, shown in turn, have
   * settled (First Strike's hit before the attacker's dice appear); a block lost otherwise after the step's last roll.
   * Without the dice being shown (no animation, a load), at once.
   */
  long[] lossTimes(Game gm, int id, int lost) {
    long now = Clock.now(); long[] t = new long[Math.max(0, lost)]; Arrays.fill(t, now);
    int n = gm.rolls.size();
    if (trayStart <= 0 || trayFrom < 0 || trayFrom >= n || n - trayFrom > TRAY_CHAIN || lost <= 0) return t;
    int k = 0; long last = trayStart + (long) (n - 1 - trayFrom) * rollStepMs() + settleMs(gm.rolls.get(n - 1), n - 1);
    for (int i = trayFrom; i < n && k < lost; i++) {
      Combat.Roll r = gm.rolls.get(i);
      if (r.targetId != id) continue;
      int hits = DiceEffect.of(gm, i)[0];
      for (int j = 0; j < hits && k < lost; j++) t[k++] = trayStart + (long) (i - trayFrom) * rollStepMs() + settleMs(r, i);
    }
    while (k < lost) t[k++] = last;
    return t;
  }
  /** When the step's dice have all settled and their hits fallen (as lossTimes' last), plus a beat to see the block go:
   *  a banner won by them is placed no sooner (Mark, MD15 v BernaBot, 3 Dec 2026: "victory banners (as unit blocks) appear
   *  before the dice result is settled on the board"; busy() counted a fixed 2.2 s, shorter than thrown dice take). */
  public long resultsAt() {
    Game gm = g(); if (gm == null) return 0;
    int n = gm.rolls.size();
    if (trayStart <= 0 || trayFrom < 0 || trayFrom >= n) return 0;
    return trayStart + (long) Math.min(TRAY_CHAIN - 1, n - 1 - trayFrom) * rollStepMs() + settleMs(gm.rolls.get(n - 1), n - 1) + 450;
  }
  void paintLosses(Graphics2D g0) {
    long now = Clock.now();
    for (Object[] o : losses) {
      double t = (now - (Long) o[3]) / (double) LOSS_MS;
      if (t < 0 && !(o.length > 6 && Boolean.TRUE.equals(o[6]))) continue;
      t = Math.max(0, t);   // a unit eliminated: its blocks stand where it stood until its dice have landed
      t = Math.min(1, t);
      BufferedImage im = (BufferedImage) o[0]; double sc = (Double) o[4]; boolean fig = (Boolean) o[5];
      double w = im.getWidth() * sc, h = im.getHeight() * sc, x = (Double) o[1], y = (Double) o[2];
      Graphics2D g = (Graphics2D) g0.create();
      float alpha = (float) Math.max(0, 1 - Math.max(0, t - 0.35) / 0.65);
      g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
      if (fig) {   // topples over its feet and fades, like the fallen figures in the video
        double ang = Math.toRadians(85 * Math.min(1, t * 1.6) * Math.min(1, t * 1.6));
        g.translate(x, y + h / 2 - 4); g.rotate(ang);
        g.drawImage(im, (int) (-w / 2), (int) (-h), (int) w, (int) h, null);
      } else {     // a block lifts away and fades
        double toward = o.length > 7 ? (Double) o[7] : -1;
        g.translate(x, y + toward * R * 0.9 * t); double z = 1 + 0.25 * t;
        g.drawImage(im, (int) (-w * z / 2), (int) (-h * z / 2), (int) (w * z), (int) (h * z), null);
      }
      g.dispose();
    }
  }

  private int landAt; private int movesRollsSeen = -1, placeLogSeen = -1;
  /** Called on refresh: pieces that changed hex since the last refresh slide there hex by hex. */
  void animateMoves() {
    Game gm = g(); if (gm == null) return;
    if (remotePendAhead != null && gm.historySize() >= (Integer) remotePendAhead[0]) {   // the step it waited for has come
      Object[] a = remotePendAhead; remotePendAhead = null;
      if (gm.historySize() == (Integer) a[0]) javax.swing.SwingUtilities.invokeLater(() -> remotePending((Integer) a[0], (Integer) a[1], (Hex) a[2]));
    }
    plays.update(gm, panel != null && (panel.c.replayingLog() || panel.c.reviewing()));   // a review game (#464) is stepped like a log
    int hs = gm.historySize();
    boolean small = stepOfPlay(lastPosHistory, hs) || (film && lastPosHistory >= 0 && hs > lastPosHistory && hs - lastPosHistory <= filmBurst);   // a film's wave of moves walks out too
    if (!small && hs != lastPosHistory) { held.clear(); ghosts.clear(); gains.clear(); }   // a load, an undo or a jump: the blocks as they are
    noteLosses(gm, small);
    // a move made in the same step as dice (a retreat, Retire and Reform, a Leader's retreat): it starts once the dice have
    // landed and their hits have come off (Mark, 16 Nov 2026, Rolica [t6.5.129]: "the retire move of R&R cav should be after
    // the dice roll has finished and any hits have been applied")
    // ... once the step's last roll, thrown in turn after any before it in the step, has landed (review of 14 Dec 2026,
    // finding 3: a fixed 2.45 s, so in a step with two rolls the unit moved about 1.1 s before its own dice appeared)
    boolean rolled = small && gm.rolls.size() > movesRollsSeen && movesRollsSeen >= 0;
    long moveStart = Clock.now() + (rolled ? settleMs() + LOSS_MS / 2 : 0);
    if (rolled && trayStart > 0) moveStart = Math.max(moveStart, resultsAt() - 450 + LOSS_MS / 2);
    movesRollsSeen = gm.rolls.size();
    // Call Forward Reserves, and Short Supply (Mark, Czarnowo, 18 Nov 2026: "the same visuals as CFR - flash and place"):
    // placed, not moved
    List<Msg> lg = gm.logMsgs(); boolean supply = false; List<Integer> suppliedIds = new ArrayList<>(), forcedIds = new ArrayList<>();
    List<Integer> suppliedTurnsAgo = new ArrayList<>();   // how many turns have begun since each was placed (a jump ahead covers several)
    List<Boolean> suppliedTac = new ArrayList<>();   // placed by the Tactician card (else the Command card, a scenario rule or the CDG bot)
    for (int[] v : supplyMark.values()) v[2] = 0;   // placed before these steps
    if (placeLogSeen > lg.size() || (!small && hs < lastPosHistory)) supplyMark.clear();   // an undo or a load: marks as the game now stands
    for (int i = Math.max(0, placeLogSeen < 0 || placeLogSeen > lg.size() ? lg.size() : placeLogSeen); i < lg.size(); i++) {
      if (lg.get(i).key.equals("log.retreatOnlyWay") && lg.get(i).args.length > 0) {   // a retreat with one way open: announced first
        Object a0 = lg.get(i).args[0];
        if (a0 instanceof Msg.Ref) forcedIds.add(((Msg.Ref) a0).id()); else if (a0 instanceof Msg.P) forcedIds.add(((Msg.P) a0).id);
      }
      if (lg.get(i).key.equals("log.shortSupplied") || lg.get(i).key.equals("log.tacMoved.SHORT_SUPPLY")) {
        supply = true;
        Object a0 = lg.get(i).args.length > 0 ? lg.get(i).args[0] : null;
        int before = suppliedIds.size();
        if (a0 instanceof Msg.Ref) suppliedIds.add(((Msg.Ref) a0).id()); else if (a0 instanceof Msg.P) suppliedIds.add(((Msg.P) a0).id);
        if (suppliedIds.size() > before) { int ago = 0; for (int j = i + 1; j < lg.size(); j++) if (lg.get(j).key.equals("log.turn")) ago++; suppliedTurnsAgo.add(ago); suppliedTac.add(lg.get(i).key.startsWith("log.tacMoved")); }
      }
    }
    placeLogSeen = lg.size();
    // Short Supply played on your unit (Mark, Rolica v Bernabot, 1 Dec 2026 [t7.2.145]: "I saw no hint as to which unit
    // Short Supply was played on"): the computer's or the other player's card came with the turn's end in one batch of
    // steps, too many for the flash. The unit placed now flashes however many steps came at once, and keeps an amber
    // ring and a "Short Supply" tag: the Command card's until that turn is over, the Tactician card's until ordering
    // starts (Mark, 21 Dec 2026: "should disappear once the turn finishes (base game) or as the ordering phase starts
    // (Tactician deck game)"; before, both stayed until the unit's own side's next turn was over).
    // The mark keeps the turn its own side's turn ends with, not a watch for that side becoming active: a film that skips
    // turns ahead (a highlights interlude) never saw the side's turn come and go, and the mark stayed on for the rest of
    // the film (Mark, 2 Dec 2026, of MD15: "you have left Short Supply labels in place after the turn").
    for (int n = 0; n < suppliedIds.size(); n++) {
      Integer id = suppliedIds.get(n);
      Piece p = gm.piece(id); if (p == null || p.gone || p.hex == null) continue;
      int ago = suppliedTurnsAgo.get(n), then = gm.turnNumber() - ago;   // the turn it was placed in
      supplyMark.put(id, new int[] { then, suppliedTac.get(n) ? 1 : 0, 1 });
      Hex was = lastPos.get(id);
      if (!small && was != null && !was.equals(p.hex)) { placing.put(id, new Object[] { was, p.hex, Clock.now() }); placeTimer.start(); }
    }
    supplyMark.entrySet().removeIf(e -> {
      Piece p = gm.piece(e.getKey()); if (p == null || p.gone || p.hex == null) return true;
      return supplyGone(gm, e.getValue());
    });
    boolean placed = small && ("prompt.tacHex.RESERVES".equals(lastDecKey) || supply);
    if (placed) {
      long now = Clock.now();
      for (Piece p : gm.pieces()) {
        Hex was = lastPos.get(p.id);
        if (p.gone || p.hex == null || was == null || was.equals(p.hex)) continue;
        placing.put(p.id, new Object[] { was, p.hex, now });
      }
      if (!placing.isEmpty()) placeTimer.start();
    }
    // a forced retreat is announced (core standard, Mark 1 Dec 2026): the unit ringed, its one way drawn and its end lit,
    // and the prompt says so, for about 1.5 seconds before it moves (never skipped in a live game); not for a retreat
    // this player has just chosen by clicking its end hex
    forcedNotice = null;
    if (small && !forcedIds.isEmpty()) for (Integer id : forcedIds) {
      Piece p = gm.piece(id); Hex was = lastPos.get(id);
      if (p == null || was == null || (chosenRetreat == id && Clock.now() - chosenAt < 3000)) continue;
      Hex end = p.gone || p.hex == null ? null : p.hex;
      List<Hex> way = end == null ? Collections.<Hex>emptyList() : hexPath(gm, was, end, p);
      long until = moveStart + FORCED_MS;
      forcedNotice = new Object[] { id, was, end, way, until, I18n.t("ui.retreat.forced", I18n.piece(gm, p)) };
      moveStart = until;
      javax.swing.Timer t = new javax.swing.Timer((int) Math.max(1, until - Clock.now()) + 30, e -> { repaint(); if (panel != null) panel.refreshPrompt(); });
      t.setRepeats(false); t.start();
      break;
    }
    if (small && !placed && ViewOptions.on(Opt.MOVE_ANIM)) {
      Integer mover = null;
      for (Piece p : gm.pieces()) {
        Hex was = lastPos.get(p.id);
        if (p.gone || p.hex == null || was == null || was.equals(p.hex)) continue;
        List<Hex> path = hexPath(gm, was, p.hex, p);
        if (Boolean.getBoolean("film.debug")) System.out.println("ROUTE " + p.id + " " + gm.phase() + " " + was + "->" + p.hex + " took=" + gm.routes.get(p.id) + " path=" + path);
        List<Point2D> pts = new ArrayList<>(); for (Hex h : path) pts.add(centre(h));
        moving.put(p.id, new Object[] { pts, moveStart });
        if (mover == null || !p.isLeader()) mover = p.id;
        landAt = Math.max(landAt, (int) (moveStart - Clock.now()) + hexMs() * (pts.size() - 1));
      }
      if (landAt > 0) Sounds.putDown(landAt);   // blocks: the block is set down (one click for the batch)
      landAt = 0;
      if (mover != null && camera.active()) closeUpRetreat(mover, moveStart);
      if (!moving.isEmpty()) moveTimer.start();
    }
    lastPos.clear(); for (Piece p : gm.pieces()) if (!p.gone && p.hex != null) lastPos.put(p.id, p.hex);
    // the other player's tentative move, already walked out on this screen, is where its unit is shown: the real move,
    // when it comes, starts there and is not walked out a second time (Mark, 3 Dec 2026, MD15 v Riclev d9c25e
    // [t17.3.412]: "my moves are shown twice to my opponent"; every refresh put the unit back at its old hex here)
    if (remotePendId != null && remotePendHex != null && remotePendHistory == hs) {
      Piece rp = gm.piece(remotePendId);
      if (rp != null && !rp.gone && rp.hex != null) {
        Piece rider = rp.isLeader() ? null : gm.leaderAt(rp.hex);
        lastPos.put(rp.id, remotePendHex);
        if (rider != null && rider.side == rp.side && !(rider.ordered && rider.detachOrdered)) lastPos.put(rider.id, remotePendHex);
      }
    }
    lastPosHistory = hs;
    Decision nd = gm.decision(); lastDecKey = nd == null || nd.msg == null ? null : nd.msg.key;
  }
  /** How long a forced retreat is announced before the unit moves. */
  static final int FORCED_MS = 1500;
  /** The forced retreat being announced: {unit id, from, end (null: eliminated), the way, until (Clock), the words}. */
  Object[] forcedNotice;
  /** The words of the forced retreat being announced now, or null. */
  String forcedNoticeText() { Object[] f = forcedNotice; return f != null && Clock.now() < (Long) f[4] ? (String) f[5] : null; }
  /** The unit whose retreat this player chose by clicking its end hex, and when (no announcement for it). */
  int chosenRetreat = -1; long chosenAt;
  void paintForcedNotice(Graphics2D g0) {
    Object[] f = forcedNotice; if (f == null || Clock.now() >= (Long) f[4]) return;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    Hex from = (Hex) f[1], end = (Hex) f[2]; @SuppressWarnings("unchecked") List<Hex> way = (List<Hex>) f[3];
    if (end != null) { Path2D hp = hexPath(centre(end), R - 3); g.setColor(new Color(255, 160, 40, 130)); g.fill(hp); g.setColor(new Color(200, 110, 20)); g.setStroke(new BasicStroke(3f)); g.draw(hp); }
    if (way.size() > 1) {
      Path2D line = new Path2D.Double(); Point2D p0 = centre(way.get(0)); line.moveTo(p0.getX(), p0.getY());
      for (int i = 1; i < way.size(); i++) { Point2D q = centre(way.get(i)); line.lineTo(q.getX(), q.getY()); }
      g.setColor(new Color(120, 60, 0, 210)); g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 2, 10 }, 0)); g.draw(line);
    }
    g.setColor(new Color(255, 230, 90, 230)); g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 10, 6 }, 0)); g.draw(hexPath(centre(from), R - 5));
    g.dispose();
  }
  /** A tentative move is shown at once: the unit (and a Leader riding with it) marches from where it is shown to the new hex. */
  void animateTentative(Game gm, Piece p, Hex from, Hex to) {
    if (!ViewOptions.on(Opt.MOVE_ANIM) || from.equals(to)) return;
    List<Hex> path = hexPath(gm, from, to, p);
    List<Point2D> pts = new ArrayList<>(); for (Hex h : path) pts.add(centre(h));
    long now = Clock.now();
    moving.put(p.id, new Object[] { pts, now });
    Piece rider = p.isLeader() ? null : gm.leaderAt(p.hex);
    if (rider != null && rider.side == p.side && !(rider.ordered && rider.detachOrdered)) moving.put(rider.id, new Object[] { pts, now });
    moveTimer.start();
    Sounds.move(p, path.size() - 1);
    Sounds.putDown(hexMs() * (path.size() - 1));
  }
  /** A plausible route for the animation: shortest path over passable hexes not held by other units. */
  static List<Hex> hexPath(Game gm, Hex from, Hex to, Piece p) {
    // the legal route (playtest 3 Nov 2026); a Leader displaced outside movement (a retreat, an escape) goes straight
    boolean straight = p.isLeader() && gm.phase() != Game.Phase.MOVE;
    // a unit displaced outside movement (a retreat, Retire and Reform) goes the direct way, through terrain that would
    // stop a move (Wertingen playtest, 23 Nov 2026, [t10.4.320]: "The retiring French HC should have taken the direct
    // route through the Forest")
    boolean displaced = !p.isLeader() && gm.phase() != Game.Phase.MOVE;
    // the route found as it moved, before other units moved on (core standard, Mark 3 Dec 2026), whatever the phase now:
    // the last move of a turn ends the movement (the battles, or the turn's end, come in the same step), and that move was
    // drawn the short way through hexes the rules barred (Mark, 5 Dec 2026, Halle film: "movement not following legal
    // routes"). Game.routes holds this turn's moves only (cleared as each card is played), so a retreat or a later turn's
    // displacement never takes an old move's way.
    List<Hex> took = gm.offBoard(to) ? null : gm.routes.get(p.id);
    if (took != null && took.size() > 1 && took.get(0).equals(from) && took.get(took.size() - 1).equals(to)) return took;
    if (!straight && !displaced && !gm.offBoard(to)) {
      List<Hex> legal = gm.route(p, from, to); if (legal != null) return legal;
    }
    // a Leader moved outside combat (a Tactician card's or a Leader of Honor's move at the turn's end, Epic) moves: the
    // legal way, never through the enemy (Mark, 17 Dec 2026, Epic Medellín film); only a retreat or an escape goes straight
    if (straight && gm.phase() != Game.Phase.COMBAT && !gm.offBoard(to)) {
      List<Hex> legal = gm.route(p, from, to); if (legal != null) return legal;
    }
    // ... and straight back: each step into one of the two hexes behind, through units of either side (Czarnowo, 17 Nov
    // 2026, [t3.3.117]: "Retreating or escaping leaders should move directly back through one of the two hexes behind it.
    // Including through own units ... show this in the animation as well")
    // ... the route the engine took to the hex he chose (the lowest risk: Mark, 17 Nov 2026, "the target final hex for
    // the retreat may determine which units the leader has to retreat through - always take the lowest risk retreat to
    // the selected destination"), pausing on each enemy unit he escapes through ("pausing if it has to go through an
    // enemy for an escape roll")
    List<Hex> taken = p.retreatPath;
    if (straight && taken != null && taken.size() >= 2 && taken.get(0).equals(from) && taken.get(taken.size() - 1).equals(to)) {
      List<Hex> path = new ArrayList<>();
      for (Hex h : taken) {
        path.add(h);
        Piece u = gm.unitAt(h);
        if (!h.equals(from) && !h.equals(to) && u != null && u.side != p.side) { path.add(h); path.add(h); }   // the escape roll: a pause there
      }
      return path;
    }
    if (straight && from.r != to.r) {
      int dir = Integer.signum(to.r - from.r);
      Map<Hex, Hex> back = new HashMap<>(); Deque<Hex> bq = new ArrayDeque<>(); back.put(from, from); bq.add(from);
      while (!bq.isEmpty()) {
        Hex h = bq.poll(); if (h.equals(to)) break;
        List<Hex> ns = new ArrayList<>(gm.board.neighbours(h));
        ns.sort(Comparator.comparingInt(n -> Math.abs(n.x() - to.x())));   // the nearer of the two first
        for (Hex n : ns) {
          if (n.r - h.r != dir || back.containsKey(n)) continue;
          Terrain t = gm.board.terrain(n);
          if (!n.equals(to) && (t == Terrain.RIVER || t == Terrain.RUGGED_HILL)) continue;
          back.put(n, h); bq.add(n);
        }
      }
      if (back.containsKey(to)) { LinkedList<Hex> path = new LinkedList<>(); for (Hex h = to; ; h = back.get(h)) { path.addFirst(h); if (h.equals(from)) break; } return path; }
    }
    Map<Hex, Hex> prev = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>(); prev.put(from, from); q.add(from);
    while (!q.isEmpty()) {
      Hex h = q.poll(); if (h.equals(to)) break;
      List<Hex> ns = new ArrayList<>(gm.board.neighbours(h));
      final double ax = from.x(), ay = from.r * 1.732, bx = to.x(), by = to.r * 1.732;
      ns.sort(Comparator.comparingDouble(n -> Game.lineDist(n, ax, ay, bx, by)));   // the straightest of equal routes
      for (Hex n : ns) {
        if (prev.containsKey(n)) continue;
        Terrain t = gm.board.terrain(n);
        // a Leader goes through units, friend or foe (Rolica playtest, Mark, 13 Nov 2026, [t10.4.258]: "would have been nice
        // to see Trant retreating through the French Light Cav"): the straightest way, not round them
        if (!n.equals(to) && (t == Terrain.RIVER || t == Terrain.RUGGED_HILL || (!p.isLeader() && gm.unitAt(n) != null && gm.unitAt(n) != p))) continue;
        prev.put(n, h); q.add(n);
      }
    }
    LinkedList<Hex> path = new LinkedList<>();
    if (!prev.containsKey(to)) { path.add(from); path.add(to); return path; }
    for (Hex h = to; ; h = prev.get(h)) { path.addFirst(h); if (h.equals(from)) break; }
    return path;
  }
  /** How far a moving block is lifted (0 on the board, 1 carried): up quickly, carried, set down at the end. */
  double liftAt(int id) {
    Object[] m = moving.get(id); if (m == null) return 0;
    double total = hexMs() * Math.max(1, ((List<?>) m[0]).size() - 1), f = (Clock.now() - (Long) m[1]) / total;
    return Math.max(0, Math.min(1, Math.min(f / 0.15, (1 - f) / 0.15)));
  }
  /** A moving piece's stride (core ccue.ui.Stride; Mark, 3 Dec 2026: figures' legs move as they move and retreat):
   *  {hexes covered, eased as it is drawn; the route's hexes}, or null when it is not moving. */
  double[] strideAt(int id) {
    Object[] m = moving.get(id); if (m == null) return null;
    int hexes = Math.max(1, ((List<?>) m[0]).size() - 1);
    return new double[] { ccue.ui.Stride.travelled((Clock.now() - (Long) m[1]) / (double) hexMs(), hexes), hexes };
  }
  /** How a unit's figures go: foot, horse or wheels (horse artillery rides with its guns). */
  static ccue.ui.Stride.Gait gait(Piece u) {
    if (u.isLeader()) return ccue.ui.Stride.Gait.HORSE;
    if (u.type.arm == Arm.CAVALRY) return ccue.ui.Stride.Gait.HORSE;
    if (u.type.arm == Arm.ARTILLERY) return ccue.ui.Stride.Gait.WHEELS;
    return ccue.ui.Stride.Gait.FOOT;
  }
  /** Draws a figure picture, striding while its piece moves (figures only; blocks are carried, not walked). */
  void drawFigure(Graphics2D g, Piece u, BufferedImage im, double x, double y, double w, double h, int k) {
    double[] st = figures() ? strideAt(u.id) : null;
    if (st == null) { drawArt(g, im, x, y, w, h); return; }
    ccue.ui.Stride.Gait gait = gait(u);
    // infantry march in step; riders and teams a little apart, as horses never gallop in step
    double offset = gait == ccue.ui.Stride.Gait.FOOT ? 0 : k * 0.23;
    ccue.ui.Stride.draw(g, im, x, y, w, h, gait, st[0], st[1], offset);
  }
  /** Where a moving piece is drawn now (null when it is not animating). */
  Point2D movingAt(int id) {
    Object[] m = moving.get(id); if (m == null) return null;
    @SuppressWarnings("unchecked") List<Point2D> pts = (List<Point2D>) m[0];
    double t = (Clock.now() - (Long) m[1]) / (double) hexMs();
    int i = Math.min(pts.size() - 2, (int) t); if (i < 0) return pts.get(0);
    double f = Math.min(1, t - i);
    f = f * f * (3 - 2 * f);   // ease between hexes, like a marching step
    Point2D a = pts.get(i), b = pts.get(i + 1);
    return new Point2D.Double(a.getX() + (b.getX() - a.getX()) * f, a.getY() + (b.getY() - a.getY()) * f);
  }

  /** Until when combat effects queued by {@link #animateNewRolls} may still be playing. */
  long animsUntil;
  /** Something is still being shown on the battlefield: a combat effect (playing or queued), a move, blocks falling, or
   *  dice still tumbling into the tray. The side bars wait for this before they mark banners won or lost. */
  public boolean busy() { return !film && stepsWaiting.getAsBoolean() || animating(); }
  /** Steps received and waiting their turn to be shown (CCNUEModule's queue): the board is not done while any wait. */
  public static java.util.function.BooleanSupplier stepsWaiting = () -> false;
  /** The board's "shown" signal (core ccue.show.Shown, v0.96.0): whatever waits for the board asks it, whenShown/whenIdle
   *  in place of its own timer polling busy() (review of 14 Dec 2026, finding 15). */
  public final ccue.show.Shown shown = new ccue.show.Shown(() -> { Game gm = g(); return gm == null ? 0 : gm.historySize(); }, this::busy, HOLD_MAX_MS, Clock::now);
  /** The board itself is still showing a step: {@link #busy()} without the steps waiting to be applied. */
  public boolean animating() {
    long now = Clock.now();
    if (film) return !anims.isEmpty() || !moving.isEmpty() || !losses.isEmpty() || !placing.isEmpty() || now < animsUntil || Clock.pending()
      || now < diceUntil();   // a film: the timers' work is done by filmTick
    return !anims.isEmpty() || animTimer.isRunning() || moveTimer.isRunning() || lossTimer.isRunning() || now < animsUntil
      || now < diceUntil() || now < goneUntil();
  }
  /** Until when the step's dice are being shown: thrown, settled, their hits fallen and a moment to read them. It was a
   *  fixed 2.2 s a roll, shorter than five dice or lancers take, so the prompt, the log and the computer's next step came
   *  up to 0.9 s before the dice had landed (review of 14 Dec 2026, finding 6): now each roll's own settling time. */
  long diceUntil() {
    if (trayStart <= 0) return 0;
    return Math.max(trayStart + 2200 + (long) trayExtra() * rollStepMs(), resultsAt());
  }
  /** This refresh takes in a jump (BoardCanvas.STEP_BURST): asked before animateMoves takes the steps in. */
  public boolean jumpNow() { Game gm = g(); return gm != null && lastPosHistory >= 0 && gm.historySize() != lastPosHistory && !stepOfPlay(lastPosHistory, gm.historySize()); }
  /** When the step's first roll has landed and its hits fall (Clock ms), or 0 when no dice are being thrown. */
  public long firstHitsAt() {
    Game gm = g(); if (gm == null || trayStart <= 0 || trayFrom < 0 || trayFrom >= gm.rolls.size()) return 0;
    return trayStart + settleMs(gm.rolls.get(trayFrom), trayFrom);
  }
  /** The board has taken in every step of the game (its last refresh saw the game's history as it stands). */
  public boolean caughtUp() { Game gm = g(); return gm == null || lastPosHistory == gm.historySize(); }
  /** More steps than this taken in at once are a jump (a load, a catch-up): shown as they stand, not animated. One rule for
   *  moves, hits, dice, sounds and banners (review of 14 Dec 2026, finding 2: moves and hits animated up to 3 steps, dice
   *  up to 6 rolls, sounds 30 lines and banners 30 steps, so a burst showed its hits and moves and then threw the dice). */
  public static final int STEP_BURST = 3;
  /** Whether going from {@code from} steps to {@code to} is a step of play the board shows (not an undo, a load or a jump). */
  public static boolean stepOfPlay(int from, int to) { return from >= 0 && to > from && to - from <= STEP_BURST; }
  /** Drawn for a film (GameFilm): no controls on the battlefield, and the animation timers' work done by {@link #filmTick}. */
  public boolean film;
  /** A film shows the cards played on the battlefield, as at the table (Epic and Grand Battle films: Mark, 17 Dec 2026). */
  public boolean filmCardPlays;
  /** The history steps a film's current step spans (GameFilm: a highlights wave of moves), animated as one step of play. */
  public int filmBurst;
  /** A film's scale for screen-scale panels (frame height over 864). */
  public double filmU = 1;
  /** A film's effect choices (Make video; Mark, 2 Dec 2026: "animation and sound options to cover the available
   *  animations"): each attack's arrow, and dust under cavalry and horse artillery on the move. On at the table. */
  public static boolean filmAttackArrows = true, moveDust = true;
  /** Where the dice on the battlefield and the units in the fight were drawn in the last paint (device coordinates of the
   *  Graphics painted on: a film's frame); nothing laid over the battlefield may cover them (Mark, 2 Dec 2026: "don't
   *  cover up dice results or pieces involved in a melee - with any other elements such as captions"). */
  public final List<Rectangle2D> filmKeep = new ArrayList<>();
  void keepClear(Graphics2D g, Shape boardShape) { if (film && boardShape != null) filmKeep.add(g.getTransform().createTransformedShape(boardShape).getBounds2D()); }
  void keepClear(Graphics2D g, Point2D c) { if (film && c != null) keepClear(g, new Ellipse2D.Double(c.getX() - R, c.getY() - R, 2 * R, 2 * R)); }
  /**
   * A frame of a film (GameFilm, on the film clock: {@link Clock}, as CCA's): what the animation timers do at the table,
   * done now, so the moves, volleys, lost blocks, dice and the battle close-up go on at the film's time. Returns whether
   * anything is still playing.
   */
  public boolean filmTick() {
    long now = Clock.now();
    moving.values().removeIf(m -> now - (Long) m[1] > (long) hexMs() * (((List<?>) m[0]).size() - 1));
    follow();
    if (moving.isEmpty()) followId = null;
    losses.removeIf(o -> now - (Long) o[3] > LOSS_MS + 400);
    anims.removeIf(CombatAnim::done);
    clouds.removeIf(cl -> cl.gone(now));
    placing.values().removeIf(m -> now - (Long) m[2] > PLACE_MS + 500);
    flares.prune(now);
    if (filmCardPlays) { plays.tick(); plays.timer.stop(); }   // the cards on the battlefield, on the film clock
    if (camera.active()) { camera.timer().stop(); camera.tick(); }
    for (javax.swing.Timer t : new javax.swing.Timer[] { animTimer, moveTimer, lossTimer, cloudTimer, placeTimer, flareTimer, trayTimer }) t.stop();
    return busy() || camera.active();
  }
  /** Decisions that follow the dice on the board (a Leader casualty check, battle back, flags, retreat, take ground): they
   *  wait until the dice and their hits have been shown (Eylau playtest, 11 Nov 2026, [t3.4.80]: "Leader Check came up
   *  before the hits had been fully applied"). The prompt's text shows at once; its buttons and the die on the map follow. */
  static final EnumSet<Kind> HOLD_KINDS = EnumSet.of(Kind.LEADER_CHECK, Kind.BATTLE_BACK, Kind.IGNORE_FLAGS, Kind.RETREAT, Kind.LEADER_RETREAT, Kind.ADVANCE, Kind.BONUS_ATTACK);
  /** Never held longer than this after the step that brought the decision (a safety net). */
  public static final long HOLD_MAX_MS = 9000;
  private int holdStep = -1; private long holdSince;
  boolean holdPrompt(Decision d) {
    Game gm = g();
    if (d == null || gm == null || !HOLD_KINDS.contains(d.kind)) return false;
    if (c != null && c.stepWaiting() != null) return true;   // answered already: the answer is on its way
    if (gm.historySize() != holdStep) { holdStep = gm.historySize(); holdSince = Clock.now(); }
    return busy() && Clock.now() - holdSince < HOLD_MAX_MS;
  }
  void animateNewRolls() {
    Game gm = g(); if (gm == null) return;
    int n = gm.rolls.size();
    // the same game rebuilt (the table's copy, a resync, the other player's undo of a step with no dice), with no dice
    // added or taken away: the tray goes on as it was, so dice already seen or dismissed are not shown again (Mark, P406
    // Halle v toganalper, 4 Dec 2026 [t5.5.140]: "keep re-displaying dice when they were dismissed")
    if (gm != rollsGame && rollsGame != null && ccue.ui.DiceSeen.sameTable(rollsGame.firstAction(), gm.firstAction(), rollsSeen, n)) rollsGame = gm;   // core DiceSeen
    // the dice tray (Mark, 4 Nov 2026): emptied for each new roll; the dice of the latest action's rolls tumble in
    // the game replaced (an undo, the table's copy, a load) or many rolls at once: the last roll shows still, and goes as
    // any other once its battle is over (Mark, 15 Nov 2026: "dice still hang around ... even reappeared": it stayed until
    // the next roll, so an undo brought the turn's last dice back for good)
    boolean jump = lastPosHistory >= 0 && gm.historySize() != lastPosHistory && !stepOfPlay(lastPosHistory, gm.historySize());
    int seenNext = ccue.ui.DiceSeen.decide(gm == rollsGame, rollsSeen, n, jump);
    if (seenNext == ccue.ui.DiceSeen.RESET) { trayFrom = Math.max(0, n - 1); trayStart = 0; diceStep = gm.historySize(); diceTurnStart = turnRollStart(gm); diceOrdering = false; diceFadeStart = 0; }
    else if (seenNext == ccue.ui.DiceSeen.NEW) { trayFrom = Math.max(rollsSeen, turnRollStart(gm)); trayStart = ViewOptions.on(Opt.ANIMATION) ? Clock.now() : 0; if (trayStart > 0) trayTimer.start(); cwClosedAt = -1; diceStep = gm.historySize(); diceTurnStart = turnRollStart(gm); diceOrdering = ordering(gm); diceFadeStart = 0; diceTimeline = timelineRoll(gm); if (diceTimeline) diceOrdering = false;
      // the step's dice were thrown before it ended the turn (the turn's last attack, the turn then over): they are the
      // ended turn's and are shown as such, until the next player event (Mark, MD15 v BernaBot, 3 Dec 2026: "it is the
      // last combat roll of that previous turn that is not getting seen"; until 0.1.304 the tray began at the new turn's
      // first roll, so they were never drawn; a film does the same with filmRollFloor)
      if (!film && rollsSeen < gm.turnRollStart && n <= gm.turnRollStart && !diceTimeline) { trayFrom = Math.max(rollsSeen, n - TRAY_CHAIN); diceTurnStart = -2; diceOrdering = false; }
      if (trayStart > 0) holdCombat(gm, rollsSeen, n); }   // the attack keeps its outlines while its dice and hits are shown
    if (gm != rollsGame || gm.historySize() < combatHoldStep) combatHold = null;   // another game, or taken back
    if (gm != rollsGame || rollsSeen < 0 || n < rollsSeen || n - rollsSeen > 6 || jump || !(ViewOptions.on(Opt.ANIMATION) && ViewOptions.on(Opt.FIGURES) || ViewOptions.on(Opt.BATTLE_CLOSEUP) || film && filmPanel)) { rollsGame = gm; rollsSeen = n; return; }   // blocks: no battle effects, unless the battle close-up (or a film's combat panel) is on
    long delay = 0; boolean cuAsked = false;
    for (int i = rollsSeen; i < n; i++) {
      CombatAnim a = CombatAnim.of(gm, gm.rolls.get(i), this::centre);
      if (a != null) {
        if (film && filmPanel) panelFor(gm, i, a);   // the film's contained combat panel, in place of the close-up
        else if (!cuAsked) {   // the battle close-up (Mark, 15 Nov 2026): the board zooms in on it, then the fire begins
          cuAsked = true; boolean was = !camera.active(); closeUpStart(a.from, a.to);
          if (was && camera.zoomingIn()) delay = CU_IN;
        }
        if (film && filmAttackArrows) filmArrows.add(new Object[] { a.from, a.to, Clock.now() + delay, -1L });   // the attack's arrow (GameFilm)
        final CombatAnim fa = a; final boolean flipAt = flipped;
        if (delay == 0) { anims.add(fa); addClouds(fa); }
        else Clock.later((int) delay, () -> {   // on the film clock in a video (GameFilm)
          boolean turned = flipped != flipAt;   // the board flipped while it waited
          CombatAnim na = fa.later(turned, this::mirror);
          anims.add(na); addClouds(na); animTimer.start(); });
        delay += 950;
      }
    }
    rollsSeen = n;
    if (delay > 0) animsUntil = Math.max(animsUntil, Clock.now() + delay + 900);
    camera.holdUntil(Math.max(animsUntil, Clock.now() + CombatAnim.DUR) + CU_HOLD);
    { long end = Math.max(animsUntil, Clock.now() + CombatAnim.DUR) + CU_HOLD; for (Object[] fa : filmArrows) if ((Long) fa[3] < 0) fa[3] = end; }
    if (!anims.isEmpty()) animTimer.start();
  }
  // ---------------------------------------------------------------- the contained combat panel (a film style)
  /** A film's fights told whole in a panel beside them (core ccue.film.CombatPanel, FilmStyle.Combat.PANEL; Mark, 3 Dec
   *  2026: "a style option for the popups that the video uses where the combat is fully contained"), in place of the
   *  close-up's zoom: the battlefield stays as it is. */
  public static boolean filmPanel;
  /** Who rolls (a film's players by side), for the panel's heading; null: the side's name. */
  public static java.util.function.Function<Side, String> filmRoller;
  /** The panel up now: the roll it tells, its attacker and defender, their hexes, when it opened, when its dice were
   *  thrown, when it closes (-1: not yet known). */
  static final class CPanel { int roll, attacker, target; Hex ha, hb; long open, dice, close = -1; boolean back; String kind; Point2D place; }
  CPanel cpanel;
  /** How long the panel stays once its dice have settled and their hits are shown: time to read it. */
  static final long PANEL_READ_MS = 2000;
  /** A fight's roll comes in: the panel opens (or, for the same two units, as a battle back, stays and tells it). */
  void panelFor(Game gm, int ri, CombatAnim a) {
    Combat.Roll r = gm.rolls.get(ri);
    Piece at; try { at = gm.piece(((Msg.P) r.title.args[0]).id); } catch (RuntimeException e) { return; }
    Piece tg = gm.piece(r.targetId); if (at == null || tg == null) return;
    long now = Clock.now();
    CPanel c = new CPanel(); c.roll = ri; c.attacker = at.id; c.target = tg.id; c.ha = at.hex; c.hb = r.at != null ? r.at : tg.hex;
    String k = r.title.key;
    c.back = k.equals("roll.battlesBack");
    c.kind = c.back ? "back" : k.equals("roll.strikesFirst") || k.equals("roll.squareFirst") ? "first" : k.equals("roll.firesAt") ? "fire" : "melee";
    boolean same = cpanel != null && (cpanel.close < 0 || now < cpanel.close) && (cpanel.attacker == c.target && cpanel.target == c.attacker || cpanel.attacker == c.attacker && cpanel.target == c.target);
    c.open = same ? cpanel.open : now; c.dice = now + (same ? 0 : 200);
    c.close = c.dice + settleMs(r, ri) + PANEL_READ_MS;
    if (same) c.place = cpanel.place;
    cpanel = c;
    animsUntil = Math.max(animsUntil, c.close + (long) ccue.film.CombatPanel.CLOSE_MS);
  }
  /** The panel is up (its dice tell the roll: the board's own dice and combat window stand aside). */
  boolean panelUp() { return film && filmPanel && cpanel != null && Clock.now() < cpanel.close + (long) ccue.film.CombatPanel.CLOSE_MS; }
  /** Draws the panel over the film's frame: {@code ox, oy} the battlefield's corner in the frame, {@code u} the film's
   *  scale. Placed beside the fight, clear of its units and dice (filmKeep). Its units are this game's blocks, as at the
   *  table, whatever the film's pieces; they lose their blocks as the battlefield's do. */
  public void paintCombatPanel(Graphics2D g, double ox, double oy, double vw, double vh, double u) { paintCombatPanel(g, ox, oy, new Rectangle2D.Double(ox, oy, vw, vh), u); }
  /** The same, the battlefield seen in the frame being {@code area} (a wide film's canvas is cropped to the frame). */
  public void paintCombatPanel(Graphics2D g, double ox, double oy, Rectangle2D area, double u) {
    if (!panelUp()) return;
    Game gm = g(); if (gm == null || cpanel.roll >= gm.rolls.size()) return;
    CPanel c = cpanel; Combat.Roll r = gm.rolls.get(c.roll); long now = Clock.now();
    double open = ccue.film.CombatPanel.openness(now, c.open, c.close);
    if (open <= 0) return;
    Piece at = gm.piece(c.attacker), tg = gm.piece(c.target);
    if (at == null || tg == null) return;
    ccue.film.CombatPanel.Content ct = new ccue.film.CombatPanel.Content();
    ct.title = I18n.t("ui.film.panel." + c.kind);
    String who = filmRoller != null ? filmRoller.apply(r.side) : null;
    ct.roller = I18n.t("ui.film.panel.rolls", who == null || who.isEmpty() ? I18n.side(gm, r.side) : who);
    // "Austrian Line Infantry [5]", as the Dresden video's panels (the English "unit" left off: the strength says it)
    ct.nameA = I18n.piece(gm, at).replaceAll("\\s+unit$", "") + (at.isLeader() ? "" : " [" + at.blocks + "]");
    ct.nameB = I18n.piece(gm, tg).replaceAll("\\s+unit$", "") + (tg.isLeader() ? "" : " [" + Math.max(0, tg.blocks) + "]");
    ct.colA = forDark(sideColor(at.side)); ct.colB = forDark(sideColor(tg.side)); ct.back = c.back;
    List<Face> faces = r.faces == null ? new ArrayList<>() : r.faces;
    long settled = c.dice + faces.size() * DIE_GAP_MS + TUMBLE_MS;
    if (now >= settled) { String res = rollResult(r); if (!res.isEmpty()) ct.lines.add(res); }
    boolean gone = tg.hex == null && !tg.isLeader();
    if (gone && now >= settled + 300) { ct.stamp = I18n.t("ui.film.panel.eliminated"); ct.stampColour = ccue.film.CombatPanel.RED; }
    // placed near the fight, clear of what must be seen
    Point2D pa = toScreen(centre(c.ha).getX(), centre(c.ha).getY()), pb = toScreen(centre(c.hb).getX(), centre(c.hb).getY());
    Point2D mid = new Point2D.Double(ox + (pa.getX() + pb.getX()) / 2, oy + (pa.getY() + pb.getY()) / 2);
    ccue.film.CombatPanel.Layout l0 = ccue.film.CombatPanel.layout(0, 0, u, faces.size(), Math.max(1, ct.lines.size()));
    List<Rectangle2D> keep = new ArrayList<>(filmKeep);
    double hr = R * scaleAt(centre(c.ha)) * 1.1;
    keep.add(new Rectangle2D.Double(ox + pa.getX() - hr, oy + pa.getY() - hr, 2 * hr, 2 * hr));
    keep.add(new Rectangle2D.Double(ox + pb.getX() - hr, oy + pb.getY() - hr, 2 * hr, 2 * hr));
    if (c.place == null) c.place = ccue.film.CombatPanel.place(l0.box.getWidth(), l0.box.getHeight(), area, keep, mid);
    ccue.film.CombatPanel.Layout l = ccue.film.CombatPanel.layout(c.place.getX(), c.place.getY(), u, faces.size(), Math.max(1, ct.lines.size()));
    Graphics2D q = ccue.film.CombatPanel.open(g, l, open);
    try {
      ccue.film.CombatPanel.frame(q, l, ct);
      // the two hexes, as on the battlefield (its own orientation), with the units on them as blocks
      // the two hexes side by side as they face each other on the battlefield (a ranged target a little further off),
      // however far apart they stand there, so the units are seen large
      Point2D ca0 = centre(c.ha), cb0 = centre(c.hb);
      double ddx = cb0.getX() - ca0.getX(), ddy = cb0.getY() - ca0.getY(), dl = Math.max(1e-6, Math.hypot(ddx, ddy));
      double span = 2 * R * Math.cos(Math.PI / 6) * (Board.distance(c.ha, c.hb) <= 1 ? 1.0 : 1.4);
      Point2D ca = new Point2D.Double(-ddx / dl * span / 2, -ddy / dl * span / 2), cb = new Point2D.Double(ddx / dl * span / 2, ddy / dl * span / 2);
      java.awt.geom.AffineTransform tv = ccue.film.CombatPanel.bodyView(l, ca, cb, R * 0.95, 4.0);
      Graphics2D b = (Graphics2D) q.create();
      b.clip(l.body); b.transform(tv);
      double ux = tv.getScaleX();
      ccue.film.CombatPanel.hex(b, hexPath(ca, R * 0.94), ccue.film.CombatPanel.GOLD, u / ux);
      ccue.film.CombatPanel.hex(b, hexPath(cb, R * 0.94), ccue.film.CombatPanel.RED, u / ux);
      panelPaint = true;
      try {
        if (at.hex != null && at.hex.equals(c.ha)) paintUnitOrLeader(b, at, ca);
        if (tg.hex != null && tg.hex.equals(c.hb)) paintUnitOrLeader(b, tg, cb);
      } finally { panelPaint = false; }
      // the attack's arrow between them, grown over its first moments (gold; red for a battle back)
      double dx = cb.getX() - ca.getX(), dy = cb.getY() - ca.getY(), len = Math.hypot(dx, dy);
      if (len > 1) {
        Point2D from = c.back ? cb : ca, to = c.back ? ca : cb; double ux2 = (to.getX() - from.getX()) / len, uy2 = (to.getY() - from.getY()) / len;
        double s0 = len / 2 - R * 0.42, s1 = len / 2 + R * 0.42;
        double grow = Math.min(1, (now - c.dice) / 380.0);
        ccue.film.CombatPanel.arrow(b, new Point2D.Double(from.getX() + ux2 * s0, from.getY() + uy2 * s0), new Point2D.Double(from.getX() + ux2 * s1, from.getY() + uy2 * s1), R * 0.2, c.back ? ccue.film.CombatPanel.RED : ccue.film.CombatPanel.GOLD, grow);
      }
      b.dispose();
      // the dice, thrown in turn, tumbling, then the real faces
      for (int i = 0; i < faces.size(); i++) {
        Point2D d = l.diceAt.get(i); long d0 = c.dice + i * DIE_GAP_MS; double t = (now - d0) / (double) TUMBLE_MS;
        if (t <= 0) continue;
        Face shown = t < 0.8 ? Face.DIE[(int) (t * 14 + i * 3) % 6] : faces.get(i);
        double e = Math.min(1, t), sz = l.die * (1.15 - 0.15 * Math.min(1, e));
        drawDie(q, shown, d.getX() - (sz - l.die) / 2, d.getY() - (sz - l.die) / 2, sz, t >= 1 ? 0 : (1 - e) * Math.PI * 2 * (i % 2 == 0 ? 1 : -1));
      }
      ccue.film.CombatPanel.lines(q, l, ct);
      if (ct.stamp != null) { Point2D sb = tv.transform(cb, null); ccue.film.CombatPanel.stamp(q, ct.stamp, ct.stampColour, sb.getX(), sb.getY(), u, (now - settled - 300) / 1000.0); }
    } finally { q.dispose(); }
  }
  /** A unit, or a Leader alone, drawn at a point (the panel). */
  void paintUnitOrLeader(Graphics2D g, Piece p, Point2D at) {
    if (p.isLeader()) paintLeader(g, p, at, false, null); else paintUnit(g, p, at, null);
  }
  /** Drawing the panel's units: blocks, whatever the film shows. */
  boolean panelPaint;
  /** A side's colour lightened to read on the panel's dark ground. */
  static Color forDark(Color c) {
    float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
    return Color.getHSBColor(hsb[0], Math.min(hsb[1], 0.75f), Math.max(hsb[2], 0.92f));
  }
  /** A film's attack arrows (CCA's films, Mark, 1 Dec 2026, from the MD15 film: "the dashed attack arrow from attacker
   *  to target"): {from, to (board units), shown from, gone at (film clock)}. Drawn from the attacker's hex to the
   *  target's over the first moments of the attack, held through the fight, then faded; a battle back's runs the other way. */
  final List<Object[]> filmArrows = new ArrayList<>();
  static final long ARROW_GROW_MS = 380, ARROW_FADE_MS = 300;
  /** A film's crosses where units fell in a stretch it left out (the segue, as CCA's): {where (board units), from, to}. */
  final List<Object[]> filmCrosses = new ArrayList<>();
  /** The film skips ahead (a stretch left out): the position is shown as it now is, with no slide, no dice of the
   *  stretch, no close-up and nothing held from before. */
  void filmJump() {
    Game gm = g(); if (gm == null) return;
    rollsGame = gm; rollsSeen = gm.rolls.size(); trayFrom = gm.rolls.size(); trayStart = 0; diceStep = gm.historySize();
    combatHold = null; lastPosHistory = -1; held.clear(); ghosts.clear(); gains.clear(); filmArrows.clear(); filmCrosses.clear();
    if (camera.active()) camera.cancel();
  }
  void paintFilmCrosses(Graphics2D g) {
    if (filmCrosses.isEmpty()) return;
    long now = Clock.now();
    filmCrosses.removeIf(c -> now > (Long) c[2] + ARROW_FADE_MS);
    for (Object[] c : filmCrosses) {
      long t0 = (Long) c[1], t1 = (Long) c[2]; if (now < t0) continue;
      double a = Math.min(Math.min(1, (now - t0) / (double) ARROW_GROW_MS), now < t1 ? 1 : Math.max(0, 1 - (now - t1) / (double) ARROW_FADE_MS));
      Point2D p = (Point2D) c[0]; double r = R * 0.34 * (0.7 + 0.3 * Math.min(1, (now - t0) / (double) ARROW_GROW_MS));
      Graphics2D gg = (Graphics2D) g.create();
      gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) a));
      java.awt.geom.Path2D x = new java.awt.geom.Path2D.Double();
      x.moveTo(p.getX() - r, p.getY() - r); x.lineTo(p.getX() + r, p.getY() + r); x.moveTo(p.getX() + r, p.getY() - r); x.lineTo(p.getX() - r, p.getY() + r);
      gg.setColor(new Color(0, 0, 0, 170)); gg.setStroke(new BasicStroke((float) (R * 0.2), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); gg.draw(x);
      gg.setColor(new Color(0xc8281e)); gg.setStroke(new BasicStroke((float) (R * 0.12), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); gg.draw(x);
      gg.dispose();
    }
  }
  void paintFilmArrows(Graphics2D g) {
    paintFilmCrosses(g);
    if (filmArrows.isEmpty()) return;
    long now = Clock.now();
    filmArrows.removeIf(a -> (Long) a[3] >= 0 && now > (Long) a[3] + ARROW_FADE_MS);
    for (Object[] a : filmArrows) {
      long t0 = (Long) a[2], t1 = (Long) a[3]; if (now < t0) continue;
      Point2D f = (Point2D) a[0], t = (Point2D) a[1];
      double dx = t.getX() - f.getX(), dy = t.getY() - f.getY(), len = Math.hypot(dx, dy); if (len < 1) continue;
      double ux = dx / len, uy = dy / len, s0 = R * 0.45, s1 = Math.max(s0 + 1, len - R * 0.55);
      double grow = Math.min(1, (now - t0) / (double) ARROW_GROW_MS); grow = 1 - Math.pow(1 - grow, 3);
      double alpha = t1 < 0 || now < t1 ? 1 : Math.max(0, 1 - (now - t1) / (double) ARROW_FADE_MS);
      double e = s0 + (s1 - s0) * grow;
      double x0 = f.getX() + ux * s0, y0 = f.getY() + uy * s0, x1 = f.getX() + ux * e, y1 = f.getY() + uy * e;
      Graphics2D gg = (Graphics2D) g.create();
      gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
      double thick = a.length > 5 ? (Double) a[5] : 1;   // a section's thrust (interludes): thicker
      float wd = (float) (R * 0.09 * thick), dash = (float) (R * 0.22 * thick);
      java.awt.geom.Path2D head = new java.awt.geom.Path2D.Double();
      double hl = R * 0.36 * Math.sqrt(thick), hw = R * 0.22 * Math.sqrt(thick);
      head.moveTo(x1 + ux * hl * 0.35, y1 + uy * hl * 0.35);
      head.lineTo(x1 - ux * hl * 0.65 - uy * hw, y1 - uy * hl * 0.65 + ux * hw);
      head.lineTo(x1 - ux * hl * 0.65 + uy * hw, y1 - uy * hl * 0.65 - ux * hw); head.closePath();
      java.awt.geom.Line2D shaft = new java.awt.geom.Line2D.Double(x0, y0, x1 - ux * hl * 0.5, y1 - uy * hl * 0.5);
      gg.setColor(new Color(0, 0, 0, 150));   // a dark edge, so it reads on any ground
      gg.setStroke(new BasicStroke(wd * 2.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f, new float[] { dash, dash * 0.6f }, 0f)); gg.draw(shaft);
      gg.setStroke(new BasicStroke(wd * 0.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); gg.draw(head); gg.fill(head);
      Color tint = a.length > 4 ? (Color) a[4] : null;   // a move in a stretch left out: in its army's colour (the segue)
      gg.setColor(tint == null ? new Color(0xfff3c4) : tint.brighter());
      gg.setStroke(new BasicStroke(wd, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10f, new float[] { dash, dash * 0.6f }, 0f)); gg.draw(shaft);
      gg.setColor(tint == null ? new Color(0xd9a520) : tint); gg.fill(head);
      gg.dispose();
    }
  }
  final javax.swing.Timer hoverTimer = new javax.swing.Timer(450, e -> showHover());

  /** Render a scenario's opening position as a picture (scenario browser preview). */
  public static BufferedImage preview(Game g, int width) { return preview(g, width, false); }
  /** The preview seen from the other end when flip (the chooser: the chosen side's army at the bottom). */
  public static BufferedImage preview(Game g, int width, boolean flip) { return preview(g, width, flip, false); }
  /** The same, tilted (the battlefield seen from the player's chair, the blocks standing up) when tilt. */
  public static BufferedImage preview(Game g, int width, boolean flip, boolean tilt) {
    BoardCanvas bc = probe(g, width, flip, tilt);
    BufferedImage im = new BufferedImage(bc.getWidth(), bc.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics(); bc.paintComponent(gr); gr.dispose();
    return im;
  }
  /** A battlefield laid out exactly as its preview picture (width pixels wide), for finding what lies under a point of it. */
  static BoardCanvas probe(Game g, int width) { return probe(g, width, false); }
  static BoardCanvas probe(Game g, int width, boolean flip) { return probe(g, width, flip, false); }
  static BoardCanvas probe(Game g, int width, boolean flip, boolean tilt) {
    Controller stub = new Controller() {
      public Game game() { return g; }
      public boolean canAct(Side s) { return false; }
      public Side viewSide() { return Side.BOTTOM; }
      public void act(ccnue.engine.Action a) { }
      public void requestUndo() { }
      public void requestOverride(ccnue.engine.Action a) { }
    };
    BoardCanvas bc = new BoardCanvas(null, stub);
    bc.flipped = flip; bc.tiltPreview = tilt;
    int h = (int) Math.round(width * bc.viewH() / bc.viewW());
    bc.setSize(width, h); bc.layoutView();
    return bc;
  }
  /** Picture point (of a probe's preview) to the board's hex there, or null. */
  Hex hexAtPicture(double x, double y) { return hexAt(new Point((int) Math.round(x), (int) Math.round(y))); }
  /** A hex's outline in picture pixels (of a probe's preview). */
  Shape hexOutline(Hex h) {
    return onScreen(hexPath(centre(h), R - 3));
  }
  /** The hover card for a hex (as on the battlefield), or null for an empty hex; obj: the pointer is on its objective marker. */
  JComponent hoverCard(Hex h, boolean obj) {
    Game gm = g(); if (gm == null || h == null) return null;
    if (obj) return Magnifier.piece(vbImage(gm, objectiveSide(gm, h)), null, objectiveHtml(gm, h));
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    BufferedImage ui = u == null ? null : Art.get("label_" + artName(u) + ".png");
    BufferedImage li = l == null ? null : leaderLabel(l);
    String html = hoverHtml(h, ui == null);
    if (ui == null && li == null && html.equals("<html></html>")) return null;   // open ground with nothing on it
    return Magnifier.piece(ui, li, html, u, hoverTile(h), hoverPlace(h));
  }
  /** The card of one kind of piece at a hex, for the chooser's tours (Mark, 12 Nov 2026: "only include the card for the
   *  type being toured"): "U" the unit alone, "L" the Leader alone, "T" the terrain alone; anything else the whole card. */
  JComponent typeCard(Hex h, String kind) {
    Game gm = g(); if (gm == null || h == null) return null;
    if ("U".equals(kind)) {
      Piece u = gm.unitAt(h); if (u == null) return hoverCard(h, false);
      BufferedImage ui = Art.get("label_" + artName(u) + ".png");
      return Magnifier.piece(ui, null, "<html>" + MiniAid.unit(gm, u, ui == null) + "</html>", u, null, null);
    }
    if ("L".equals(kind)) {
      Piece l = gm.leaderAt(h); if (l == null) return hoverCard(h, false);
      return Magnifier.piece(null, leaderLabel(l), "<html>" + I18n.t("ui.board.hover.leaderAlone", I18n.piece(gm, l)) + "</html>");
    }
    if ("T".equals(kind)) return Magnifier.piece(null, null, "<html>" + MiniAid.terrain(gm, h) + "</html>", null, hoverTile(h), hoverPlace(h));
    return hoverCard(h, false);
  }
  boolean objectiveAtPicture(Hex h, double x, double y) { return objectiveIconAt(h, new Point((int) Math.round(x), (int) Math.round(y))); }

  BoardCanvas(GamePanel panel, Controller c) {
    this.panel = panel; this.c = c;
    if (panel != null) { synchronized (SHOWN) { SHOWN.put(this, Boolean.TRUE); } }
    setOpaque(true);
    ccue.ui.UnitDetails.install();   // Unit details: Shift on its own shows the full details (core v0.208.0)
    if (panel != null) ccue.ui.UnitDetails.listen(() -> { if (hover != null && isShowing() && !onObjIcon) { Magnifier.hide(); hoverTimer.stop(); showHover(); } });
    MouseAdapter m = new MouseAdapter() {
      @Override public void mouseMoved(MouseEvent e) {
        lastMouse = e.getPoint();
        plays.pointer(e.getPoint());   // a played card pointed at: its put-away hint, enlarged when too small to read (core v0.207.0)
        if (readyFrom != null && readyFrom.distance(e.getPoint()) >= 3) readyFrom = null;   // moved since the click that set the target
        boolean onStrip = rulesStrip != null && g() != null && g().anyManual() && rulesStrip.contains(e.getPoint());
        setToolTipText(onStrip ? I18n.t("ui.rulesOff.stripTip") : null);
        if (onStrip) { setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); hover = null; hoverTimer.stop(); Magnifier.hide(); return; }
        int eb = edgeBannerAt(e.getPoint());
        if (eb >= 0) {
          hover = null; hoverTimer.stop();
          JLabel lab = new JLabel("<html>" + edgeTips.get(eb) + "</html>"); lab.setOpaque(true); lab.setBackground(new Color(0xf6f0dc));
          lab.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0x8c7a52), 2), BorderFactory.createEmptyBorder(3, 6, 3, 6)));
          Point sp = new Point(e.getPoint()); SwingUtilities.convertPointToScreen(sp, BoardCanvas.this);
          Magnifier.show(BoardCanvas.this, "edge" + eb, lab, new Point(sp.x + 16, sp.y - 34));
          return;
        }
        Hex h = overlayAt(e.getPoint()) != 0 ? null : hexAt(e.getPoint());   // nothing under a pinned aid or the dice tray is hovered
        boolean oi = h != null && objectiveIconAt(h, e.getPoint());
        Scenario.Objective go = h == null || oi || !ViewOptions.on(Opt.PLACE_LABELS) ? null : groupMarkAt(e.getPoint());   // a group's own marker
        if (go != null) { oi = true; h = go.hexes.get(0); }
        if (!Objects.equals(h, hover) || oi != onObjIcon || go != hoverGroup) { hover = h; onObjIcon = oi; hoverGroup = go; Magnifier.hide(); hoverTimer.setInitialDelay(ViewOptions.hoverDelay()); hoverTimer.restart(); repaint(); }
      }
      @Override public void mouseExited(MouseEvent e) { plays.pointer(null); if (Magnifier.dodge()) return; hover = null; hoverTimer.stop(); Magnifier.hide(); repaint(); }
      @Override public void mousePressed(MouseEvent e) {
        if (e.isShiftDown()) ccue.ui.UnitDetails.used();   // Shift-click picks the Leader: not the details
        hoverTimer.stop(); Magnifier.hide();
        if (overlayPress(e)) { pressAt = null; return; }   // a pinned aid or the dice tray: any button, nothing under it reacts
        if (SwingUtilities.isLeftMouseButton(e) && rulesStrip != null && g() != null && g().anyManual() && rulesStrip.contains(e.getPoint())) { pressAt = null; if (panel != null) panel.offerRulesBack(); return; }   // the Rules OFF strip: the rules back on?
        if (SwingUtilities.isLeftMouseButton(e) && plays.grab(toBoard(e.getX(), e.getY()).getX(), toBoard(e.getX(), e.getY()).getY(), e.getPoint())) { pressAt = null; return; }   // a card played: clicked or dragged (#157)
        Hex h = hexAt(e.getPoint());
        if (SwingUtilities.isMiddleMouseButton(e) || (e.isAltDown() && SwingUtilities.isLeftMouseButton(e))) return;   // pan / reset zoom
        if (SwingUtilities.isRightMouseButton(e) || e.isPopupTrigger()) { contextMenu(e, h); return; }
        if (SwingUtilities.isLeftMouseButton(e) && zoomClick(e.getPoint())) { pressAt = null; return; }
        if (losMode && SwingUtilities.isLeftMouseButton(e) && e.getClickCount() >= 2) { pressAt = null; losDragging = false; setLosMode(false); repaint(); return; }   // a double-click on the board ends Line of Sight mode (Mark, 3 Dec 2026)
        if (losMode && SwingUtilities.isLeftMouseButton(e)) {   // the line of sight thread: from the hex pressed to the hex released on
          pressAt = null; losDragging = true; los = h == null ? null : new LosThread<>(h); losModifiers(e); repaint(); return;
        }
        // Rules OFF: a banner on the board's edge taken back off the track (Mark, 17 Nov 2026)
        if (SwingUtilities.isLeftMouseButton(e) && rulesOffTools() && ViewOptions.on(Opt.EDGE_BANNERS)) {
          int eb = edgeBannerAt(e.getPoint()); Game gm0 = g();
          Piece back = eb < 0 || eb >= edgePiece.size() || edgePiece.get(eb) == 0 ? null : gm0.piece(edgePiece.get(eb));
          if (back != null && back.gone && (c.canAct(back.side) || manualAll(gm0))) { manualDrag = back.id; manualDragAt = null; manualRecall = true; manualAsk = false; pressAt = e.getPoint(); dragged = false; return; }
        }
        // a click on a banner along the edge opens that side's Victory Banner track (core standard "Victory Banners along the
        // board's edge", from Samurai Battles 0.0.54; 29 Dec 2026)
        if (SwingUtilities.isLeftMouseButton(e) && panel != null && g() != null) {
          int eb = edgeBannerAt(e.getPoint());
          if (eb >= 0 && eb < edgeSide.size()) { pressAt = null; BannerTrack.toggle(BoardCanvas.this, panel, edgeSide.get(eb)); return; }
        }
        // a press on the Leader's own figure takes the Leader alone (Mark, 17 Nov 2026: "Leader detach ... click on leader
        // (only)"); elsewhere on the unit, the unit with its Leader, unless both are ordered: then which is asked on the drop
        if (SwingUtilities.isLeftMouseButton(e) && manualAttacker == null && overrideMovePiece == null) {
          boolean ldr = e.isShiftDown() || (h != null && g().leaderAt(h) != null && g().unitAt(h) != null && onLeader(h, e));
          Piece mp = manualPieceAt(h, ldr);
          if (mp != null) {
            manualDrag = mp.id; manualDragAt = null; manualRecall = false;
            Piece ml = mp.isLeader() ? null : g().leaderAt(h);
            manualAsk = rulesOffTools() && ml != null && ml.side == mp.side && mp.ordered && ml.ordered;
          }
        }
        // v4 mode (CCN 5.2, Mark, 20 Nov 2026): a piece that may move, retreat or advance now can be dragged to its hex,
        // within the rules; with the override key held, any of the player's own pieces, placed as an override
        if (SwingUtilities.isLeftMouseButton(e) && manualDrag == null && ViewOptions.on(Opt.DRAG_MOVE) && !myManual()) {
          Piece dp = ruleDragPiece(h, e);
          if (dp != null) { manualDrag = dp.id; manualDragAt = null; manualRecall = false; manualAsk = false; ruleDrag = true; }
        }
        pressAt = e.getPoint(); dragged = false;   // a left press acts on release, unless the map was dragged meanwhile
      }
      @Override public void mouseDragged(MouseEvent e) {
        if (losDragging) { if (los != null) { Hex h = hexAt(e.getPoint()); if (h != null) los.to = h.equals(los.from) ? null : h; losModifiers(e); } repaint(); return; }
        if (plays.holding()) { plays.drag(toBoard(e.getX(), e.getY()).getX(), toBoard(e.getX(), e.getY()).getY(), e.getPoint()); return; }
        if (manualDrag != null && pressAt != null && manualDragAt == null && ruleDrag && pressAt.distance(e.getPoint()) >= 6) ruleDragPick(manualDrag, pressAt);
        if (manualDrag != null && pressAt != null && (manualDragAt != null || pressAt.distance(e.getPoint()) >= 6)) { manualDragAt = e.getPoint(); dragged = true; setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); repaint(); return; }
        overlayDrag(e.getPoint());
      }
      @Override public void mouseReleased(MouseEvent e) {
        if (losDragging) { losDragging = false; losReleased(e); return; }
        if (plays.holding()) { plays.release(e.getPoint()); return; }
        if (manualDrag != null) {   // Manual: the piece goes where it is dropped (a logged move); dropped on its own hex, nothing
          Integer id = manualDrag; boolean moved = manualDragAt != null, recalled = manualRecall, ask = manualAsk, rule = ruleDrag;
          manualDrag = null; manualDragAt = null; manualRecall = false; manualAsk = false; ruleDrag = false; setCursor(Cursor.getDefaultCursor());
          if (rule && moved) { Point from = pressAt; pressAt = null; dragged = false; repaint(); ruleDrop(id, from, e); return; }
          if (rule) { /* not dragged: an ordinary click, below */ }
          else if (moved) {
            Point pressAt0 = pressAt;
            pressAt = null; dragged = false; repaint();
            Hex to = hexAt(e.getPoint()); Game gm = g(); Piece p = gm == null ? null : gm.piece(id);
            if (recalled) { if (to != null) recall(p, to); return; }
            if (to == null && p != null && rulesOffTools()) {   // dropped on the other side's track: eliminated, the banner to it
              Rectangle2D band = edgeBand.get(p.side.other());
              if (band != null && band.contains(toBoard(e.getX(), e.getY()))) panel.overrideWithReason("ELIM", String.valueOf(id));
              return;
            }
            if (to != null && p != null && !to.equals(p.hex)) {
              if (ask) {   // the unit and its Leader both ordered: which was meant
                Piece ml = gm.leaderAt(p.hex); Point at = e.getPoint();
                JPopupMenu pm = new JPopupMenu();
                pm.add(item(I18n.t("ui.rulesOff.moveBoth", I18n.piece(gm, p), I18n.piece(gm, ml)), () -> panel.overrideWithReason("PLACE", String.valueOf(id), to.toString())));
                pm.add(item(I18n.t("ui.rulesOff.moveUnit", I18n.piece(gm, p)), () -> panel.overrideWithReason("PLACE", String.valueOf(id), to.toString(), "ALONE")));
                pm.add(item(I18n.t("ui.rulesOff.moveLeader", I18n.piece(gm, ml)), () -> panel.overrideWithReason("PLACE", String.valueOf(ml.id), to.toString())));
                pm.show(BoardCanvas.this, at.x, at.y);
                return;
              }
              // a move the rules allow now is simply made, with no override asked (Rolica playtest, 22 Nov 2026, [t4.1.154]:
              // "a manual command that is VALID should not trigger the override prompt - it should just be executed")
              if (pressAt0 != null && validDrop(id, pressAt0, to, e)) return;
              panel.overrideWithReason("PLACE", String.valueOf(id), to.toString());
            }
            return;
          }
        }
        if (overlayRelease(e)) return;
        if (pressAt == null || !SwingUtilities.isLeftMouseButton(e) || e.isAltDown()) { pressAt = null; return; }
        boolean was = dragged; pressAt = null; dragged = false;
        if (was) return;
        Hex h = clickHex(e.getPoint());
        // a second click a moment later is a click of its own, not a double-click (Rolica playtest, Mark, 13 Nov 2026, [t10.1.217]:
        // "click a second time (not a double click) should UNORDER"): the system's double-click time can be long
        long since = e.getWhen() - lastReleaseWhen; lastReleaseWhen = e.getWhen();
        if (e.getClickCount() >= 2 && since > DOUBLE_CLICK_MS) e = new MouseEvent(BoardCanvas.this, MouseEvent.MOUSE_RELEASED, e.getWhen(), e.getModifiersEx(), e.getX(), e.getY(), 1, false, e.getButton());
        if (h != null) click(h, e);
      }
    };
    addMouseListener(m); addMouseMotionListener(m);
    // Rules OFF: a piece dragged in from the Off the battlefield window (OffBoardWindow) is brought back where it is dropped
    setTransferHandler(new TransferHandler() {
      @Override public boolean canImport(TransferHandler.TransferSupport ts) { return ts.isDataFlavorSupported(java.awt.datatransfer.DataFlavor.stringFlavor); }
      @Override public boolean importData(TransferHandler.TransferSupport ts) {
        try {
          String v = (String) ts.getTransferable().getTransferData(java.awt.datatransfer.DataFlavor.stringFlavor);
          if (v == null || !v.startsWith(OffBoardWindow.FLAVOR)) return false;
          Piece p = g().piece(Integer.parseInt(v.substring(OffBoardWindow.FLAVOR.length())));
          Hex to = hexAt(ts.getDropLocation().getDropPoint());
          if (to == null) return false;
          recall(p, to); return true;
        } catch (Exception ex) { return false; }
      }
    });
    MouseAdapter zoom = new MouseAdapter() {
      Point drag;
      boolean panButton(MouseEvent e) { return SwingUtilities.isMiddleMouseButton(e) || (e.isAltDown() && SwingUtilities.isLeftMouseButton(e)); }
      @Override public void mouseWheelMoved(MouseWheelEvent e) {
        if (e.isShiftDown()) ccue.ui.UnitDetails.used();   // Shift + wheel slides the map: not the details
        if (!ViewOptions.on(Opt.WHEEL_ZOOM) || g() == null) return;
        closeUpCancel();
        // tilted: Alt (Option on the Mac) + wheel raises or lowers the camera, the board's centre staying in view
        if (tilting() && e.isAltDown()) {
          tiltSetup();
          if (tilt.setElevation(tilt.elevation() - e.getPreciseWheelRotation() * 3)) { tiltSetup(); layoutView(); Magnifier.hide(); repaint(); }
          return;
        }
        // standard map controls: wheel / two-finger scroll moves the map (Shift: sideways); Ctrl or Cmd + wheel (and a
        // two-finger scroll with Ctrl/Cmd held) zooms about the pointer
        if (!(e.isControlDown() || e.isMetaDown())) {
          double d = e.getPreciseWheelRotation() * 36;
          if (e.isShiftDown()) panX -= d; else panY -= d;
          layoutView(); Magnifier.hide(); repaint(); return;
        }
        double old = scale, z = Math.max(1, Math.min(4, userZoom * Math.pow(1.12, -e.getPreciseWheelRotation())));
        if (z == userZoom) return;
        Coach.signal(z > userZoom ? "map.zoomIn" : "map.zoomOut");   // the module tutorial
        double bx = (e.getX() - ox) / old, by = (e.getY() - oy) / old;   // board point under the pointer stays put
        userZoom = z; layoutView();
        panX += e.getX() - (ox + bx * scale); panY += e.getY() - (oy + by * scale);
        layoutView(); Magnifier.hide(); repaint();
      }
      Point altAt;   // an Alt / Option press: a flare if released where it was pressed, a pan if dragged
      @Override public void mousePressed(MouseEvent e) {
        altAt = e.isAltDown() && SwingUtilities.isLeftMouseButton(e) ? e.getPoint() : null;
        if (overlayAt(e.getPoint()) != 0) { drag = null; return; }
        if (losMode && SwingUtilities.isLeftMouseButton(e) && !e.isAltDown()) { drag = null; return; }   // the line of sight thread, not a pan   // a pinned aid or the dice tray is moved, not the map
        if (panButton(e) || SwingUtilities.isLeftMouseButton(e)) drag = e.getPoint();
        if (SwingUtilities.isMiddleMouseButton(e) && e.getClickCount() == 2) { fitView(); repaint(); }
      }
      @Override public void mouseDragged(MouseEvent e) {
        if (drag == null || manualDrag != null) return;
        // a left-button drag pans once it has moved a few pixels (a still press is a click)
        if (SwingUtilities.isLeftMouseButton(e) && !e.isAltDown() && !dragged) {
          if (pressAt == null || pressAt.distance(e.getPoint()) < 6) return;
          dragged = true; Magnifier.hide(); setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }
        closeUpCancel();
        panX += e.getX() - drag.x; panY += e.getY() - drag.y; drag = e.getPoint(); layoutView(); repaint();
      }
      @Override public void mouseReleased(MouseEvent e) {
        drag = null; setCursor(losMode ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : Cursor.getDefaultCursor());
        altAt = null;   // (Alt / Option + click: the pointer, Pointer.java)
      }
    };
    addMouseWheelListener(zoom); addMouseListener(zoom); addMouseMotionListener(zoom);
    // Ctrl/Cmd + 0: the whole battlefield again (for trackpads without a middle button)
    for (int mask : new int[] { java.awt.event.InputEvent.CTRL_DOWN_MASK, java.awt.event.InputEvent.META_DOWN_MASK }) {
      getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_0, mask), "ccnuefit");
    }
    getActionMap().put("ccnuefit", new AbstractAction() {
      @Override public void actionPerformed(java.awt.event.ActionEvent e) { closeUpCancel(); fitView(); layoutView(); repaint(); }
    });
    hoverTimer.setRepeats(false);
  }

  Game g() { return c.game(); }

  /** Wheel zoom (1 = the whole board fitted to the window; a battle opens at {@link #openingView}) and pan offsets in screen pixels. */
  double userZoom = 1, panX, panY;
  /** Where the left button went down, and whether the map has been dragged since (then the release is not a click). */
  Point pressAt; boolean dragged;
  /** Fit the board to the window, apply the wheel zoom and keep the board covering the view when zoomed. */
  void layoutView() {
    if (!ViewOptions.on(Opt.WHEEL_ZOOM) && !camera.active()) fitView();
    double fit = Math.min(getWidth() / viewW(), getHeight() / viewH());
    boolean open = false;
    if (!camera.active()) {
      if (openView && (Math.abs(userZoom - opened[0]) > 1e-6 || Math.abs(panX - opened[1]) > 0.01 || Math.abs(panY - opened[2]) > 0.01)) openView = false;   // zoomed or moved since: the player's own view
      if (open = openView) { double[] o = openingView(fit); userZoom = o[0]; panX = o[1]; panY = o[2]; }
    }
    scale = fit * userZoom;
    double w = viewW() * scale, h = viewH() * scale;
    double cx = (getWidth() - w) / 2, cy = (getHeight() - h) / 2;
    panX = clampPan(panX, cx, w, getWidth()); panY = clampPan(panY, cy, h, getHeight());
    if (film) { panX = fillPan(panX, cx, w, getWidth()); panY = fillPan(panY, cy, h, getHeight()); }   // a film's close-up never shows past the battlefield's edge
    if (open) opened = new double[] { userZoom, panX, panY };
    ox = cx + panX; oy = cy + panY;
    // the board's corner on a whole screen pixel (125%, 150%, 175% display scaling): a drag then moves the kept board
    // picture (BoardLayer) instead of redrawing the whole board at nearly every step; board, pieces and clicks all go by
    // ox/oy, so they move together. The pan itself stays unrounded, so a slow drag loses no movement. Not in films or the
    // close-up camera (their own smooth moves).
    if (!film && !camera.active() && paintScale > 0) { ox = Math.round(ox * paintScale) / paintScale; oy = Math.round(oy * paintScale) / paintScale; }
  }
  /** The view is the one a battle opens with (until the player zooms or moves the map), and that view as last worked out. */
  boolean openView = true; double[] opened = { 1, 0, 0 };
  /** Back to the view a battle opens with (the fit button, Ctrl/Cmd + 0, a double click of the middle button). */
  void fitView() { openView = true; userZoom = opened[0]; panX = opened[1]; panY = opened[2]; }
  /**
   * The view a battle opens with, {zoom, panX, panY} (#224, Mark, 2 Jan 2027: "This is the set default zoom size ... This
   * what using the full window means. Do the equivalent for Epic and Grand Battles as well"): on the tilted board the
   * nearest row of hexes fills the window's width and only the picture's frame is cut at the sides, as long as the far
   * row's standing pieces and the near side's name fit its height. Zooming out still shows the whole board (zoom 1).
   * The flat board, films and the browser's pictures keep the whole board fitted.
   */
  double[] openingView(double fit) {
    double[] whole = { 1, 0, 0 }; Game gm = g();
    if (film || Game.alphaRules || panel == null || gm == null || fit <= 0 || !tilting()) return whole;
    double back = Double.MAX_VALUE, front = -Double.MAX_VALUE, x0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE;
    for (Hex h : gm.board.allHexes()) { double y = centre(h).getY(); back = Math.min(back, y); front = Math.max(front, y); }
    for (Hex h : gm.board.allHexes()) { Point2D c = centre(h); if (c.getY() > front - 1) { x0 = Math.min(x0, c.getX()); x1 = Math.max(x1, c.getX()); } }
    if (x0 > x1) return whole;
    double half = R * SQ3 / 2, mid = boardW() / 2;
    tiltSetup();
    double left = tilt.toTilt(x0 - half, front).getX(), right = tilt.toTilt(x1 + half, front).getX();
    double top = tilt.toTilt(mid, back - R * 1.5).getY(), foot = tilt.toTilt(mid, Math.max(front + R * 1.45, boardH())).getY();
    double z = Math.min(4, Math.min(getWidth() / ((right - left) * fit), getHeight() / ((foot - top) * fit)));
    if (!(z > 1)) return whole;
    double sc = fit * z;
    return new double[] { z, (viewW() - left - right) * sc / 2, (viewH() - top - foot) * sc / 2 };
  }
  /** The screen's scale at the last paint (1.25 at 125% display scaling), for {@link #layoutView}. */
  double paintScale = 1;
  /** A zoomed map kept filling the view (a film): no edge of it comes inside the view. */
  static double fillPan(double pan, double centred, double size, double view) { return size < view ? pan : Math.max(view - size - centred, Math.min(-centred, pan)); }
  /** The map may be moved freely, at any zoom, as long as at least a third of it (or of the view) stays in sight. */
  static double clampPan(double pan, double centred, double size, double view) {
    double keep = Math.min(size, view) / 3;
    double lo = keep - size - centred, hi = view - keep - centred;   // board left/top edge between keep-size and view-keep
    return Math.max(lo, Math.min(hi, pan));
  }

  // ---------------------------------------------------------------- geometry

  /** Board art and its hex grid, measured from the art: doubled-x step (half a hex), first-row centre, row step. */
  static final class Geo {
    final String art; final double w, h, x0, xstep, y1, ystep, s; final boolean printedLines;
    Geo(String art, double w, double h, double x0, double xstep, double y1, double ystep, boolean printedLines) {
      this.art = art; this.w = w; this.h = h; this.x0 = x0; this.xstep = xstep; this.y1 = y1; this.ystep = ystep; s = R / (ystep / 1.5);
      this.printedLines = printedLines;
    }
  }
  // The GMT standard board (C&C Napoleonics Map-4, 4500 x 3000) and the EPIC board (two EPIC boards side by side, 20 x 11).
  static final Geo STANDARD = new Geo("board_standard.jpg", 4500, 3000, 123, 163.925, 373.14, 284.16, true);
  static final Geo EPIC = new Geo("board_epic.jpg", 1800, 880, 25.25, 43.75, 60, 75.8, false);
  // The Grand Battle board (26 x 11), cut from the Epic v4 module's Grand Battle map; its art carries the section lines.
  static final Geo GRAND = new Geo("board_grand.jpg", 2325, 880, 25.25, 43.75, 60, 75.8, false);   // its printed red lines are taken out of the art (build_xgb_art.py)
  // No side-name bands any more (Mark, 9 Nov 2026: the player's own side is always at the bottom; the room goes to the
  // board). A slim strip at each edge only where the board art has no margin for the Victory Banners (EPIC, GB boards).
  /** Beyond the board picture at the top and bottom: the army's name band (NAME_BAND), and inside it, on a map with no
   *  room for the Victory Banners along its edge, their strip (bannerBand). */
  double band() { return bannerBand() + NAME_BAND; }
  double bannerBand() { Geo o = geo(); return ViewOptions.on(Opt.EDGE_BANNERS) && (o.y1 - o.ystep / 1.5) * o.s < R * 0.6 ? R * 0.8 : 0; }
  /** The army names' bands outside the board picture, Medieval's depth (Mark, 30 Dec 2026: "Band outside the board"; the
   *  tint and plate over GMT's border art, core v0.127.0, are gone). */
  static final double NAME_BAND = 28;
  // The extended Grand Battle maps (28 x 11; Borodino, Waterloo), cut the same way from the v4 module's maps; each draws
  // its own section lines, so the scenario names its picture (boardart:).
  static final Map<String, Geo> XGB = new HashMap<>();
  static Geo xgb(String art) { return XGB.computeIfAbsent(art == null ? "board_xgb_borodino.jpg" : art, a -> new Geo(a, 2500, 880, 25.25, 43.75, 60, 75.8, false)); }
  // The Breakthrough boards (Community maps by Michael Dippel and Mark McGilchrist), made from the EPIC board by
  // tools/build_bt_art.py: 17 x 13 (three hex columns out, two rows in) and 13 x 17 (seven columns out, six rows in).
  static final Geo BT_WIDE = new Geo("board_bt_wide.jpg", 1538, 1032, 25.25, 43.75, 60, 75.8, false);
  static final Geo BT_DEEP = new Geo("board_bt_deep.jpg", 1188, 1335, 25.25, 43.75, 60, 75.8, false);
  Geo geo() { Game gm = g(); return gm == null ? STANDARD : gm.board.cols == 17 ? BT_WIDE : gm.board.rows == 17 ? BT_DEEP : gm.board.cols == 28 ? xgb(gm.scenario.boardArt) : gm.board.cols == 26 ? GRAND : gm.board.cols >= 20 ? EPIC : STANDARD; }

  /**
   * Epic: each section's Guerrilla counters on the battlefield (Mark, Epic Medellín, 17 Dec 2026: "show the Guerrilla
   * counters on the board in their sections"; and later that day: "GA counter position - raised just above the edge of the
   * board, follow 3d perspective if setting is selected, stack multiples with an offset enough to show the count"): on the
   * holder's margin just beyond the hexes of its baseline, as near the section's middle as the banners on the edge track
   * allow, lying on the board (in perspective when the battlefield is tilted) but raised off it by its shadow; two or more
   * are a stack, each counter stepped aside and up from the one under it so they can be counted.
   */
  void paintGuerrillas(Graphics2D gr) {
    Game g = g(); if (g == null || !g.board.isEpic()) return;
    double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
    for (Hex h : g.board.allHexes()) { double y = centre(h).getY(); minY = Math.min(minY, y); maxY = Math.max(maxY, y); }
    for (Side s : Side.values()) {
      if (!g.scenario.guerrilla.containsKey(s)) continue;
      boolean bottom = plays.down(s);
      int size = (int) Math.round(CONSCRIPT_MM * UNITS_PER_MM);   // GMT's 3/4" round counter (Mark, 22 Dec 2026)
      double rowY = bottom ? maxY : minY;
      for (Board.Flank f : Board.Flank.values()) {
        int n = g.guerrillaIn(s, f); if (n <= 0) continue;
        double step = size * 0.30, lift = size * 0.10, sw = size + step * (n - 1);   // the stack: each one aside and up
        // just beyond the board's edge, on the strip where the edge track's banners stand (or as far out as the canvas goes)
        double gap = R * 0.06, cy = bottom ? boardH() - band() + gap + size / 2.0 + lift * (n - 1) : band() - gap - size / 2.0;
        cy = bottom ? Math.min(cy, boardH() - size / 2.0) : Math.max(cy, size / 2.0 + lift * (n - 1));
        // the notches of this section's baseline row, nearest the section's middle first
        List<Double> xs = new ArrayList<>();
        for (Hex h : g.board.allHexes()) { Point2D c = centre(h); if (Math.abs(c.getY() - rowY) < 1) { java.util.EnumSet<Board.Flank> fl = g.board.flanks(h, s); if (fl.contains(f)) xs.add(c.getX()); } }
        Collections.sort(xs);
        double mid = plays.sectionX(g, s, f), x = mid;
        List<Double> spots = new ArrayList<>(); spots.add(mid);
        for (int i = 1; i < xs.size(); i++) spots.add((xs.get(i - 1) + xs.get(i)) / 2);
        for (double hx : xs) spots.add(hx);
        spots.sort(java.util.Comparator.comparingDouble(v -> Math.abs(v - mid)));
        for (double nx : spots) {
          Rectangle2D r = new Rectangle2D.Double(nx - sw / 2.0, cy - size / 2.0 - lift * (n - 1), sw, size + lift * (n - 1)); boolean free = true;
          for (Rectangle2D e : edgeRects) if (e.intersects(r)) { free = false; break; }
          if (free) { x = nx; break; }
        }
        BufferedImage im = GamePanel.counterIcon(new GamePanel.Count("GU", 1, I18n.t("ui.panel.cnt.gu", 1)), size);
        Graphics2D q = (Graphics2D) gr.create();
        try {
          q.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
          q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
          double x0 = x - sw / 2.0;
          for (int i = 0; i < n; i++) {
            double cx0 = x0 + step * i, cy0 = cy - size / 2.0 - lift * i;
            // raised off the board: a soft shadow well below it (the bottom one's on the board, the others' on the one below)
            // (the counter is round)
            q.setColor(new Color(0, 0, 0, i == 0 ? 110 : 80));
            q.fill(new java.awt.geom.Ellipse2D.Double(cx0 + size * 0.07, cy0 + size * 0.11, size, size));
            if (im != null) q.drawImage(im, (int) Math.round(cx0), (int) Math.round(cy0), size, size, null);
            else { q.setColor(new Color(60, 70, 50)); q.fill(new java.awt.geom.Ellipse2D.Double(cx0, cy0, size, size)); GamePanel.paintCountShape(q, "GU", (int) Math.round(cx0 + size / 4.0), (int) Math.round(cy0 + size / 6.0), size / 2, size * 2 / 3, false); }
            q.setColor(new Color(20, 20, 14, 150)); q.setStroke(new BasicStroke(Math.max(1f, size / 40f)));
            q.draw(new java.awt.geom.Ellipse2D.Double(cx0, cy0, size, size));   // its rim, so the stack's counters part
          }
        } finally { q.dispose(); }
      }
    }
  }
  double boardW() { Geo o = geo(); return o.w * o.s; }
  double boardH() { Geo o = geo(); return o.h * o.s + 2 * band(); }

  Point2D centre(Hex h) {
    Geo o = geo();
    double x = (o.x0 + h.x() * o.xstep) * o.s, y = band() + (o.y1 + (h.r - 1) * o.ystep) * o.s;
    if (flipped) { x = boardW() - x; y = boardH() - y; }
    return new Point2D.Double(x, y);
  }
  Path2D hexPath(Point2D p, double rr) {
    Path2D path = new Path2D.Double();
    for (int i = 0; i < 6; i++) {
      double a = Math.toRadians(60 * i - 30);
      double x = p.getX() + rr * Math.cos(a), y = p.getY() + rr * Math.sin(a);
      if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
    }
    path.closePath();
    return path;
  }
  /** The hex a click is for: a die standing on a hex (the Leader check, a target's dice) counts for its own hex before
   *  whatever lies under or behind it (Austerlitz playtest, 26 Nov 2026, [t2.5.71]: "LCC roll not working from 3d mode by
   *  click on the LCC dice icon": tilted, the die stands up above its hex and half of it was read as the hex behind). */
  Hex clickHex(Point pt) { Hex dh = dieHexAt(pt); return dh != null ? dh : hexAt(pt); }   // (hexAt: the piece drawn on top there, core PressCheck)
  /** The hex whose die (as hexDie draws it for the decision now) is under the point, or null. */
  Hex dieHexAt(Point pt) {
    Game gm = g(); Decision d = gm == null ? null : gm.decision();
    if (d == null || c == null || holdPrompt(d)) return null;
    List<Hex> hs = new ArrayList<>(); double dx = 0, dy = -R * 0.72, hw = 30, hh = 20;
    if (d.kind == Kind.LEADER_CHECK && c.canAct(d.side)) { hs.addAll(d.hexes); dx = R * 0.62; dy = -R * 0.58; hw = hh = 42 * 0.55 + 4; }
    else if (d.kind == Kind.BATTLE_BACK) hs.addAll(d.hexes);
    else if (d.kind == Kind.MOVE) hs.addAll(moveDice().keySet());   // the dice on the targets of the unit just moved
    else if (d.kind == Kind.RESPOND && d.msg != null && "prompt.confirmAttack".equals(d.msg.key)) hs.addAll(d.hexes);   // the target's die (Confirmed rolls; a RESPOND: as COMBAT it never matched, so tilted the die's top half went to the hex behind)
    else if (d.kind == Kind.COMBAT && selected != null && gm.piece(selected) != null && c.canAct(d.side)) hs.addAll(Combat.targets(gm, gm.piece(selected)));   // the dice on the targets
    else return null;
    hs.sort(Comparator.comparingDouble(h -> -centre(h).getY()));   // the nearest first, as drawn last
    for (Hex h : hs) {
      Point2D c0 = centre(h), q = toBoardUpright(pt.x, pt.y, c0);
      if (Math.abs(q.getX() - c0.getX() - dx) <= hw && Math.abs(q.getY() - c0.getY() - dy) <= hh) return h;
    }
    return null;
  }
  Hex hexAt(Point pt) {
    if (g() == null) return null;
    // the topmost piece drawn at the point, else the ground's hex there (core PressCheck.hexAt, v0.252.0; Mark, 2 Jan 2027,
    // tilted-board review: the fixed box round an occupied hex sent 8% of presses on a drawn piece to another hex)
    if (!hits.isEmpty() && !film) return ccue.ui.PressCheck.hexAt(hits, id -> { Piece q = g().piece(id); return q == null || q.gone ? null : q.hex; }, (x, y) -> groundHex(x, y), pt.getX() + 0.5, pt.getY() + 0.5);   // the pressed pixel's middle
    if (tilting()) {   // (before the first paint: the old box)   // a standing piece first, nearest the player first: its picture covers the hexes behind it
      List<Hex> hs = new ArrayList<>(g().board.allHexes());
      hs.sort(Comparator.comparingDouble(h -> -centre(h).getY()));
      for (Hex h : hs) {
        if (g().unitAt(h) == null && g().leaderAt(h) == null) continue;
        Point2D c = centre(h), q = toBoardUpright(pt.x, pt.y, c);
        double dx = q.getX() - c.getX(), dy = q.getY() - c.getY();
        if (Math.abs(dx) < R * 0.62 && dy > -R * 0.85 && dy < R * 0.45) return h;
      }
    }
    return groundHex(pt.getX(), pt.getY());
  }
  /** The hex of the ground at this point of the component (the board's own mapping, flat or tilted; pieces ignored). */
  Hex groundHex(double sx, double sy) {
    if (g() == null) return null;
    Point2D bp0 = toBoard(sx, sy);
    double x = bp0.getX(), y = bp0.getY();
    Hex best = null; double bd = R * R * 0.85;
    for (Hex h : g().board.allHexes()) { Point2D p = centre(h); double d = p.distanceSq(x, y); if (d < bd) { bd = d; best = h; } }
    if (best == null) for (Hex h : offBoardTargets()) { Point2D p = centre(h); double d = p.distanceSq(x, y); if (d < bd) { bd = d; best = h; } }
    return best;
  }
  /** Hexes off the battlefield that a click can choose now (Mark, 19 Nov 2026, Schleiz [t5.2.204]: the exit was shown but
   *  a click off the board did nothing): where the selected unit may move off (an exit), and an advance or retreat's
   *  off-board hexes (a breakthrough off the far edge, GX01 Borodino). */
  List<Hex> offBoardTargets() {
    List<Hex> l = new ArrayList<>(); Game gm = g(); Decision d = gm == null ? null : gm.decision();
    if (d == null || !c.canAct(d.side)) return l;
    for (Hex h : d.hexes) if (gm.offBoard(h)) l.add(h);
    if (d.kind == Kind.MOVE && selected != null) { Piece p = gm.piece(selected); if (p != null && !p.gone) for (Hex h : gm.reachable(p).keySet()) if (gm.offBoard(h)) l.add(h); }
    return l;
  }

  // ---------------------------------------------------------------- the battle close-up
  /**
   * Battle close-up (Mark, 15 Nov 2026: "figures, animation and sound for the firing and hits stage of combat, not leader
   * check or retreats, and a zoom in which it happens; all display modes"). Display › Battle close-up: for each attack
   * (fire, melee, battle back, First Strike) the board zooms in on the two units, draws the battlefield as figures with
   * the fire and its hits animated and heard, whatever the display mode, then goes back to the view it had. Leader checks
   * and retreats keep the player's own display. A wheel zoom, a drag or a zoom button meanwhile leaves the view where it is.
   */
  /** The close-up's camera (core CloseUpCamera, v0.30.0): zoom in, hold, back to the player's own view, follow a retreat. */
  final ccue.ui.CloseUpCamera camera = new ccue.ui.CloseUpCamera(new ccue.ui.CloseUpCamera.View() {
    @Override public double zoom() { return userZoom; }
    @Override public double panX() { return panX; }
    @Override public double panY() { return panY; }
    @Override public void set(double z, double px, double py) { userZoom = z; panX = px; panY = py; layoutView(); }
    @Override public int width() { return getWidth(); }
    @Override public int height() { return getHeight(); }
    @Override public double boardW() { return BoardCanvas.this.boardW(); }
    @Override public double boardH() { return BoardCanvas.this.boardH(); }
    @Override public double hexR() { return R; }
    @Override public void repaint() { BoardCanvas.this.repaint(); }
  }, () -> !anims.isEmpty() || (film ? !losses.isEmpty() : lossTimer.isRunning()) || lccOpen());
  /** A Leader casualty check waiting for this player's click: the close-up stays in place so its icon is easy to click
   *  (Wertingen playtest, 23 Nov 2026, [t8.4.257]: "leave the camera zoom in place so the LCC icon is easier to click"). */
  boolean lccOpen() {
    Game gm = g(); Decision d = gm == null ? null : gm.decision();
    return d != null && d.kind == Kind.LEADER_CHECK && c != null && c.canAct(d.side);
  }
  static final int CU_IN = ccue.ui.CloseUpCamera.IN_MS, CU_HOLD = ccue.ui.CloseUpCamera.HOLD_MS;
  /** The battlefield drawn as figures: the display's choice, or a battle close-up under way. */
  boolean figures() { return !panelPaint && (ViewOptions.on(Opt.FIGURES) || camera.active() && ViewOptions.on(Opt.CLOSEUP_FIGURES)); }
  boolean closeUp() { return camera.active(); }
  /** The close-up's phase, for the harness: 0 none, 1 zooming in, 2 holding, 3 zooming out. */
  int cuPhase() { return camera.zoomingIn() ? 1 : camera.closing() ? 2 : camera.returning() ? 3 : 0; }
  void closeUpStart(Point2D a, Point2D b) {
    if (!ViewOptions.on(Opt.BATTLE_CLOSEUP) || getWidth() <= 0 || getHeight() <= 0 || a == null || b == null) return;
    camera.start(a, b, CombatAnim.DUR);
    Magnifier.hide();
  }
  /**
   * A unit retreats (or retires, or takes ground) out of the close-up (Mark, 20 Nov 2026: "if a unit retreats... zoom
   * back to the player's previous zoom and follow the retreating unit"): the board zooms back to the player's own view as
   * the move begins, and the map then keeps the moving unit in sight.
   */
  void closeUpRetreat(int id, long moveStart) { followId = id; camera.retreat(moveStart); }
  /** The unit the map follows while it moves (a retreat out of a close-up), or null. */
  Integer followId;
  /** Keeps the followed unit in sight: when it nears the edge of the view the map moves with it, at the player's zoom. */
  void follow() {
    if (followId == null || openView) return;   // (the opening view shows every hex)
    Point2D b = movingAt(followId); if (b == null) return;
    camera.follow(toScreen(b.getX(), b.getY()), R * scaleAt(b));
  }
  /** The player zoomed or moved the map during a close-up: it ends, and the view goes back to the player's own first, so
   *  the wheel, drag or button acts on that (Czarnowo, 17 Nov 2026, [t2.2.28]: "Restore to user's prior setting after a
   *  combat zoom sequence - even on that player's own turn"). */
  void closeUpCancel() { camera.cancel(); }

  // ---------------------------------------------------------------- zoom buttons (top right of the battlefield)

  /** On-screen zoom controls: zoom in, zoom out, whole battlefield. */
  Rectangle zoomButton(int i) { if (i >= 3 && !BattlefieldWindow.allowed()) i--; return new Rectangle(getWidth() - 40, 10 + i * 36, 30, 30); }   // no battlefield-window button in v4's look: the ones below move up
  /** The battlefields made (the module tutorial points at the one showing, the front one first). */
  static final Map<BoardCanvas, Boolean> SHOWN = new WeakHashMap<>();
  static {
    // the module tutorial's anchors: the map buttons down the battlefield's right edge, and the battlefield itself
    String[] names = { "zoomIn", "zoomOut", "fit", "window", "los", "comment" };
    for (int k = 0; k < names.length; k++) { final int i = k; Coach.region("map." + names[k], () -> onScreen(b -> b.zoomButton(i))); }
    Coach.region("map.buttons", () -> onScreen(b -> { Rectangle r = b.zoomButton(0); r.add(b.zoomButton(b.commentButton() ? BoardCanvas.COMMENT_BUTTON : BoardCanvas.LOS_BUTTON)); return r; }));
    Coach.region("map.board", () -> onScreen(b -> new Rectangle(0, 0, b.getWidth(), b.getHeight())));
  }
  static Rectangle onScreen(java.util.function.Function<BoardCanvas, Rectangle> part) {
    List<BoardCanvas> l; synchronized (SHOWN) { l = new ArrayList<>(SHOWN.keySet()); }
    BoardCanvas best = null;
    for (BoardCanvas b : l) if (b.isShowing() && (best == null || SwingUtilities.getWindowAncestor(b) != null && SwingUtilities.getWindowAncestor(b).isFocused())) best = b;
    if (best == null) return null;
    Rectangle r = part.apply(best); Point p = best.getLocationOnScreen(); r.translate(p.x, p.y); return r;
  }
  static final int LOS_BUTTON = 4, COMMENT_BUTTON = 5;
  /** The dice tray window's button (issue 93): under the comment button, or in its place while there is none. */
  int diceButton() { return commentButton() ? COMMENT_BUTTON + 1 : COMMENT_BUTTON; }
  boolean diceTrayButton() { return panel != null && lesson() == null && g() != null; }
  /** The screen x a hover card keeps left of: the map's buttons stay clear (Mark, 14 Nov 2026). */
  int buttonsLeft() { Point p = new Point(zoomButton(0).x - 6, 0); SwingUtilities.convertPointToScreen(p, this); return p.x; }
  void paintZoomButtons(Graphics2D g) {
    // the fourth: the battlefield in its own window, or back (#385)
    String[] t = { "+", "−", "⤢", panel != null && panel.battleWin.isOpen() ? "⧈" : "⧉" };
    for (int i = 0; i < (BattlefieldWindow.allowed() ? 4 : 3); i++) {
      Rectangle r = zoomButton(i);
      g.setColor(new Color(255, 250, 235, 215)); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      g.setColor(new Color(0x8c7a52)); g.setStroke(new BasicStroke(1.5f)); g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      g.setColor(new Color(0x2a1d0a)); g.setFont(new Font("SansSerif", Font.BOLD, i >= 2 ? 16 : 20));
      if (i == 3) { windowIcon(g, r, panel != null && panel.battleWin.isOpen()); continue; }
      FontMetrics fm = g.getFontMetrics(); g.drawString(t[i], r.x + (r.width - fm.stringWidth(t[i])) / 2, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
    }
    {   // the fifth: the line of sight thread (Mark, 20 Nov 2026), lit while it is on
      Rectangle r = zoomButton(LOS_BUTTON);
      g.setColor(losMode ? new Color(255, 214, 120, 235) : new Color(255, 250, 235, 215)); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      g.setColor(losMode ? new Color(0xb0402a) : new Color(0x8c7a52)); g.setStroke(new BasicStroke(losMode ? 2.2f : 1.5f)); g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      LosThread.icon(g, r, losMode);
    }
    if (commentButton()) {   // the sixth: a comment on the last action (Mark, 15 Nov 2026)
      Rectangle r = zoomButton(COMMENT_BUTTON);
      g.setColor(new Color(255, 250, 235, 215)); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      g.setColor(new Color(0x8c7a52)); g.setStroke(new BasicStroke(1.5f)); g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      commentIcon(g, r);
    }
    if (diceTrayButton()) {   // the dice tray in a window of its own, lit while it is open (Mark, Rolica 53d6de [t12.4.207])
      Rectangle r = zoomButton(diceButton()); boolean on = panel.diceTray.isOpen();
      g.setColor(on ? new Color(255, 214, 120, 235) : new Color(255, 250, 235, 215)); g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      g.setColor(on ? new Color(0xb0402a) : new Color(0x8c7a52)); g.setStroke(new BasicStroke(on ? 2.2f : 1.5f)); g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
      diceIcon(g, r);
    }
  }
  /** Two dice, drawn: the dice tray window's button (core BoardButtons.diceIcon, v0.138.0). */
  static void diceIcon(Graphics2D g, Rectangle r) { ccue.ui.BoardButtons.diceIcon(g, r); }
  /** The comment button shows once the game has an action to comment on. */
  public boolean commentButton() { return lesson() != null ? g() != null : GamePanel.comment != null && g() != null && g().historySize() > 0; }
  /** The lesson this battlefield shows, or null in a game. */
  LessonWindow lesson() { return panel != null && panel.c instanceof LessonWindow ? (LessonWindow) panel.c : null; }
  /** A speech bubble with lines of writing, drawn. */
  static void commentIcon(Graphics2D g, Rectangle r) {
    g.setStroke(new BasicStroke(1.6f)); g.setColor(new Color(0x2a1d0a));
    int x = r.x + 6, y = r.y + 7, w = 18, h = 12;
    g.drawRoundRect(x, y, w, h, 5, 5);
    g.drawLine(x + 4, y + h, x + 3, y + h + 5); g.drawLine(x + 3, y + h + 5, x + 9, y + h);
    g.setStroke(new BasicStroke(1.2f));
    g.drawLine(x + 4, y + 4, x + w - 4, y + 4); g.drawLine(x + 4, y + 8, x + w - 7, y + 8);
  }
  /** The battlefield-window button's icon, drawn (no font has it everywhere): a window coming out of another, or going back. */
  static void windowIcon(Graphics2D g, Rectangle r, boolean back) {
    g.setStroke(new BasicStroke(1.6f)); g.setColor(new Color(0x2a1d0a));
    int x = r.x + 7, y = r.y + 8, w = 12, h = 10;
    g.drawRect(x, y + 4, w, h);   // the main window
    if (back) { g.drawLine(x + w + 3, y, x + 6, y + 8); g.drawLine(x + 6, y + 8, x + 6, y + 4); g.drawLine(x + 6, y + 8, x + 10, y + 8); }   // an arrow in
    else { g.setColor(new Color(255, 250, 235)); g.fillRect(x + 5, y, w, h); g.setColor(new Color(0x2a1d0a)); g.drawRect(x + 5, y, w, h); g.drawLine(x + 5, y + 3, x + 5 + w, y + 3); }   // a window out of it
  }
  /** A click on a zoom button (true if handled). Zooms about the centre of the view. */
  boolean zoomClick(Point pt) {
    for (int i = 0; i < 3; i++) if (zoomButton(i).contains(pt)) closeUpCancel();
    if (panel != null && BattlefieldWindow.allowed() && zoomButton(3).contains(pt)) { Magnifier.hide(); panel.battleWin.toggle(); return true; }
    if (panel != null && zoomButton(LOS_BUTTON).contains(pt)) { Magnifier.hide(); setLosMode(!losMode); if (losMode) Coach.signal("map.los"); return true; }
    if (diceTrayButton() && zoomButton(diceButton()).contains(pt)) { Magnifier.hide(); panel.diceTray.toggle(); repaint(); return true; }
    if (commentButton() && zoomButton(COMMENT_BUTTON).contains(pt)) {
      Magnifier.hide();
      // in a lesson the bubble is the lesson's Feedback… (#199, 0.1.519, Marc: "the Bubble button does not work from this
      // display"; it commented on the module's own game, which a lesson has not)
      LessonWindow lw = lesson();
      if (lw != null) { if (lw.feedback != null && lw.feedback.isEnabled()) SwingUtilities.invokeLater(lw.feedback::doClick); }
      else SwingUtilities.invokeLater(GamePanel.comment);
      return true;
    }
    for (int i = 0; i < 3; i++) if (zoomButton(i).contains(pt)) {
      Coach.signal(i == 0 ? "map.zoomIn" : i == 1 ? "map.zoomOut" : "map.fit");   // the module tutorial
      if (i == 2) { fitView(); }
      else {
        double old = scale, z = Math.max(1, Math.min(4, userZoom * (i == 0 ? 1.25 : 0.8)));
        double cx = getWidth() / 2.0, cy = getHeight() / 2.0, bx = (cx - ox) / old, by = (cy - oy) / old;
        userZoom = z; layoutView(); panX += cx - (ox + bx * scale); panY += cy - (oy + by * scale);
      }
      layoutView(); Magnifier.hide(); repaint(); return true;
    }
    return false;
  }

  // ---------------------------------------------------------------- painting

  /** Run after each paint (the choices bubble follows the view, #130). */
  Runnable afterPaint;
  @Override protected void paintComponent(Graphics g0) {
    { double ps = ((Graphics2D) g0).getTransform().getScaleX(); if (ps > 0 && Math.abs(ps - paintScale) > 1e-9) { paintScale = ps; layoutView(); } }
    refreshHoverCard();
    // light graphics (core GraphicsPower): real frames while something moves, never in the 3D view, and only frames that
    // reused the board picture: a frame that drew the whole board again (a zoom step of the close-up, a board too big for
    // the picture) is not a sign of a slow computer (Mark, 18 Dec 2026: his 8-core iMac had been judged slow)
    boolean timed = !film && panel != null && animating() && !tilting();
    long t0 = timed ? System.nanoTime() : 0; int full0 = boardLayer.fullDrawings();
    try { paintComponent0(g0); } finally {
      if (timed && boardLayer.fullDrawings() == full0) ccue.ui.GraphicsPower.frame(System.nanoTime() - t0);
      if (afterPaint != null) SwingUtilities.invokeLater(afterPaint);
    }
  }
  void paintComponent0(Graphics g0) {
    hitLive = !film && panel != null;
    if (hitLive) { hits.clear(); try { hitBase = ((Graphics2D) g0).getTransform().createInverse(); } catch (java.awt.geom.NoninvertibleTransformException ex) { hitBase = null; } }
    try { paintComponent1(g0); } finally { hitLive = false; }
  }
  void paintComponent1(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(FRAME); g.fillRect(0, 0, getWidth(), getHeight());
    filmKeep.clear();
    if (g() == null) { g.dispose(); return; }
    trackTurn();
    layoutView();
    g.translate(ox, oy); g.scale(scale, scale);
    if (tilting()) paintTilted(g); else paintFlat(g);
    g.dispose();
    Graphics2D sg = (Graphics2D) g0.create();   // player aids at screen scale, always readable
    sg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    paintAids(sg);
    paintArrivalTrack(sg);
    if (panel != null && !film) paintZoomButtons(sg);   // not on the scenario browser's preview
    if (panel != null && !film && g() != null && g().anyManual()) paintRulesOff(sg);   // never in a film: a correction is shown as its end result (Mark, 2 Dec 2026)
    sg.dispose();
  }
  /** The battlefield seen from above (g in board units). */
  void paintFlat(Graphics2D g) {
    boardLayer.paint(g, -R, -R, boardW() + R, boardH() + R, layerKey(), this::paintBoard);   // drawn once, reused each frame
    paintLabels(g, false);   // the objective markers just above the terrain, beneath everything else (Mark, Czarnowo, 18 Nov 2026: they were drawn over the blocks)
    paintWash(g);
    paintArrivalHexes(g);
    if (!hintsOff()) paintHighlights(g);
    paintStillToMove(g); paintOrderSwap(g);
    if (ViewOptions.on(Opt.ARROWS) && !ViewOptions.on(Opt.MOVE_ANIM)) paintArrows(g);
    paintLabels(g, true);   // the place names under the units (Mark, 11 Nov 2026: "the building label should be below the unit layer")
    paintEdgeNames(g);
    paintPieces(g);
    if (film) paintFilmArrows(g);
    paintTourOutlines(g, null);
    paintFlankMarch(g);   // over the terrain tiles: the closed hexes read as closed
    paintFlankForce(g);   // R204: the Flanking Force marker on the enemy baseline
    paintRaftBridge(g);   // WO02: the raft bridge's explosive marker
    if (ViewOptions.on(Opt.EDGE_BANNERS)) paintEdgeBanners(g);
    paintBatteryPartners(g);
    paintV4Counters(g);
    paintLeaderCheck(g);
    paintInPlaceCards(g);
    paintLosses(g);
    if (ViewOptions.on(Opt.DICE_PREVIEW) && !hintsOff()) paintTargetsInfo(g);
    if (!clouds.isEmpty()) { long now = Clock.now(); for (CombatAnim.Cloud cl : clouds) cl.paint(g, now); }
    for (CombatAnim a : anims) { a.paint(g, R); keepClear(g, a.from); keepClear(g, a.to); }
    paintGuerrillas(g);
    if (!film || filmCardPlays) plays.paint(g);   // the cards played (#157, #177); a film shows the card in play beside the battlefield
    paintManualDrag(g);
    paintCombatWindow(g);
    if (!flares.isEmpty()) paintFlares(g);
    if (!overrideMarks.isEmpty()) paintOverrideMarks(g);
    paintFlagEndsTop(g);   // the retreat labels above the pieces, the settled dice and their captions (Mark, 1 Dec 2026)
    paintLosThreads(g);   // uppermost: the line of sight's line, marks and label above every piece (core standard, Mark 17 Dec 2026)
  }

  /** Manual: the piece in hand, under the pointer (standing up there when the board is tilted). */
  void paintManualDrag(Graphics2D g) {
    if (manualDrag == null || manualDragAt == null) return;
    Piece dp = g().piece(manualDrag);
    if (dp == null) return;
    Point2D at = toBoard(manualDragAt.x, manualDragAt.y);
    Graphics2D gg = (Graphics2D) g.create(); gg.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.75f));
    if (tilting()) gg.transform(tilt.upright(at));
    if (!dp.isLeader()) paintUnit(gg, dp, at, null);
    else { gg.setColor(new Color(255, 230, 160)); gg.fill(new java.awt.geom.Ellipse2D.Double(at.getX() - R * 0.35, at.getY() - R * 0.35, R * 0.7, R * 0.7)); }
    gg.dispose();
  }
  /** A screen point is on this box (board units), as drawn: lying on the board when flat, standing up at its centre when
   *  tilted (the combat window, the cards on the battlefield, the dice: ProjectingGraphics.Mode.UPRIGHT). */
  boolean hitsUpright(Rectangle2D r, double sx, double sy) {
    if (r == null) return false;
    return r.contains(toBoardUpright(sx, sy, new Point2D.Double(r.getCenterX(), r.getCenterY())));
  }
  /** The part of the battlefield in view, in board units (tilted: the box round what is seen of the board). */
  Rectangle2D visibleBoard() {
    Rectangle2D v = filmView != null ? filmView : new Rectangle2D.Double(0, 0, getWidth(), getHeight());   // a film: the part of the canvas its frame shows
    if (!tilting()) return new Rectangle2D.Double((v.getX() - ox) / scale, (v.getY() - oy) / scale, v.getWidth() / scale, v.getHeight() / scale);
    double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
    for (double[] c : new double[][] { { v.getMinX(), v.getMinY() }, { v.getMaxX(), v.getMinY() }, { v.getMaxX(), v.getMaxY() }, { v.getMinX(), v.getMaxY() } }) {
      Point2D b = toBoard(c[0], c[1]);
      x0 = Math.min(x0, b.getX()); y0 = Math.min(y0, b.getY()); x1 = Math.max(x1, b.getX()); y1 = Math.max(y1, b.getY());
    }
    x0 = Math.max(x0, -R); y0 = Math.max(y0, -R); x1 = Math.min(x1, boardW() + R); y1 = Math.min(y1, boardH() + R);
    return new Rectangle2D.Double(x0, y0, Math.max(0, x1 - x0), Math.max(0, y1 - y0));
  }

  // ---------------------------------------------------------------- the tilted battlefield (TiltView)

  /** The tilted view's camera and board pictures. */
  final TiltView tilt = new TiltView();
  /** Drawing tilted now: the option is on, in a game window (never the scenario browser's preview or a setup sheet). */
  /** The strength numbers and labels printed over the blocks (and the edge banners): tilted, only with their own option
   *  (Mark, 26 Nov 2026: "Labels are both. Dropped from the edge of the board and from units on the board, as the default
   *  setting for perspective mode, a player may change this"). */
  boolean labelsShown() { return !tilting() || ViewOptions.on(Opt.TILT_LABELS); }
  boolean tilting() { return g() != null && (tiltPreview || panel != null && ViewOptions.on(Opt.TILT)) && ViewOptions.tiltView(); }   // One block and Labels: flat (core v0.232.0)
  /** A scenario browser preview drawn tilted (its own choice, whatever the battlefield's setting; Mark, 25 Nov 2026). */
  boolean tiltPreview;
  /** A shape in board units as it lies on this canvas (projected onto the tilted board when tilted). */
  Shape onScreen(Shape s) {
    if (!tilting()) { AffineTransform t = new AffineTransform(); t.translate(ox, oy); t.scale(scale, scale); return t.createTransformedShape(s); }
    Path2D.Double p = new Path2D.Double(); double[] c = new double[6];
    for (java.awt.geom.PathIterator it = s.getPathIterator(null, 0.4); !it.isDone(); it.next()) {
      int k = it.currentSegment(c);
      if (k == java.awt.geom.PathIterator.SEG_CLOSE) { p.closePath(); continue; }
      Point2D q = toScreen(c[0], c[1]);
      if (k == java.awt.geom.PathIterator.SEG_MOVETO) p.moveTo(q.getX(), q.getY()); else p.lineTo(q.getX(), q.getY());
    }
    return p;
  }
  /** A step's outlines over this canvas's picture (g in its pixels; the scenario browser's preview), tilted or not. */
  boolean outlineTourOn(Graphics2D g, List<Hex> tour, String spec, int kind, double pulse) {
    Graphics2D pg = boardGraphics(g), gt = null;
    if (tilting()) { gt = (Graphics2D) g.create(); gt.translate(ox, oy); gt.scale(scale, scale); }
    try { return outlineTour(pg, gt, tour, spec, kind, pulse); } finally { pg.dispose(); if (gt != null) gt.dispose(); }
  }
  /** Graphics in board units over this canvas's picture (g in its pixels): lying on the tilted board when tilted. */
  Graphics2D boardGraphics(Graphics2D g) {
    Graphics2D g2 = (Graphics2D) g.create(); g2.translate(ox, oy); g2.scale(scale, scale);
    if (!tilting()) return g2;
    tiltSetup(); return new ProjectingGraphics(g2, tilt, ProjectingGraphics.Mode.PLANE);
  }
  /**
   * What a film of a wide (Epic, Grand Battle) battlefield must keep in its frame, in view units (as {@link #viewW}): the
   * hexes edge to edge, the edge tracks (Victory Banners, casualties) and, tilted, room above the far row for its standing
   * pieces and their names. The board picture's margins and a tilted board's near corners outside it may be cropped (Mark,
   * 17 Dec 2026, Epic Medellín film: "The Epic map can be zoomed slightly more. It is ok to crop the corners, as long as the
   * hex board and pieces are not cropped (including casualties)"). Null before a game is shown.
   */
  Rectangle2D filmContent() {
    Game gm = g(); if (gm == null) return null;
    double x0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y0 = Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
    for (Hex h : gm.board.allHexes()) { Point2D c = centre(h); x0 = Math.min(x0, c.getX()); x1 = Math.max(x1, c.getX()); y0 = Math.min(y0, c.getY()); y1 = Math.max(y1, c.getY()); }
    if (x0 > x1) return null;
    double half = R * Math.sqrt(3) / 2 + 2;
    x0 = Math.max(0, x0 - half); x1 = Math.min(boardW(), x1 + half);
    if (bannerBand() > 0) { y0 = 0; y1 = boardH(); }   // the edge tracks have their own strips at the edges
    else { y0 = Math.max(0, y0 - R * 1.6); y1 = Math.min(boardH(), y1 + R * 1.6); }   // ... or sit on the picture's margin
    if (!tilting()) return new Rectangle2D.Double(x0, y0, x1 - x0, y1 - y0);
    tiltSetup();
    double tx0 = Double.MAX_VALUE, tx1 = -Double.MAX_VALUE, ty0 = Double.MAX_VALUE, ty1 = -Double.MAX_VALUE;
    for (double[] c : new double[][] { { x0, y0 }, { x1, y0 }, { x0, y1 }, { x1, y1 } }) {
      Point2D t = tilt.toTilt(c[0], c[1]); tx0 = Math.min(tx0, t.getX()); tx1 = Math.max(tx1, t.getX()); ty0 = Math.min(ty0, t.getY()); ty1 = Math.max(ty1, t.getY());
    }
    ty0 -= R * 1.1 * tilt.scaleAt((x0 + x1) / 2, y0);   // the far row's standing figures and their names
    return new Rectangle2D.Double(tx0, Math.max(0, ty0), tx1 - tx0, Math.min(viewH(), ty1) - Math.max(0, ty0));
  }
  /**
   * The whole tilted board at the window's fitted size, drawn under the sharp picture. TiltView's sharp picture covers
   * only the part in view (a quarter more each way) and is remade on its worker after a zoom, so on the way back out of
   * a close-up (or a wheel zoom out) the rest of the board came only after the zoom had ended: pieces stood on the empty
   * background for a second or two (Mark, 17 Dec 2026, Epic Medellín film: "when zooming back out - make sure that all
   * of the image is back on displayed before the viewer notices. At the moment the board is drawn after the image zooms
   * out"). This picture is made at once (on this thread) and only when the board's look, the camera or the window
   * changes, so the whole board is always there; the sharp one draws over it as soon as it is ready.
   */
  void paintUnderlay(Graphics2D g) {
    double k = scale / Math.max(1e-6, userZoom);   // pixels per tilt unit with the board fitted to the window
    if (k <= 0 || getWidth() <= 0) return;
    double x0 = -R, y0 = -R, x1 = boardW() + R, y1 = boardH() + R;
    Rectangle2D whole = tilt.tiltBounds(x0, y0, x1, y1);
    Object key = Arrays.asList(layerKey(), tilt.toString(), Math.round(k * 1000));
    if (underlay == null || !key.equals(underlayKey)) {
      int w = (int) Math.ceil(whole.getWidth() * k), h = (int) Math.ceil(whole.getHeight() * k);
      if (w <= 0 || h <= 0 || (long) w * h > ccue.ui.TiltView.MAX_PIXELS) return;
      BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
      Graphics2D ig = im.createGraphics();
      try {
        ig.setRenderingHints(g.getRenderingHints());
        ig.scale(k, k); ig.translate(-whole.getX(), -whole.getY());
        underTilt.forget();   // a new picture made now, never left to the worker
        underTilt.setElevation(tilt.elevation()); underTilt.setup(boardW(), boardH(), R * 1.3, R);
        underTilt.paintBoard(ig, layerKey(), this::paintBoard, x0, y0, x1, y1, whole, () -> { });
      } finally { ig.dispose(); }
      underlay = im; underlayKey = key; underlayAt = whole;
    }
    Graphics2D d = (Graphics2D) g.create();
    try {
      d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      AffineTransform at = AffineTransform.getTranslateInstance(underlayAt.getX(), underlayAt.getY());
      at.scale(underlayAt.getWidth() / underlay.getWidth(), underlayAt.getHeight() / underlay.getHeight());
      d.drawImage(underlay, at, null);
    } finally { d.dispose(); }
  }
  /** The camera that makes {@link #underlay} (TiltView keeps one picture per camera). */
  final ccue.ui.TiltView underTilt = new ccue.ui.TiltView();
  BufferedImage underlay; Object underlayKey; Rectangle2D underlayAt;
  /** The width and height that the view fits to the window: the board's, or the tilted board's. */
  double viewW() { if (!tilting()) return boardW(); tiltSetup(); return tilt.width(); }
  double viewH() { if (!tilting()) return boardH(); tiltSetup(); return tilt.height(); }
  void tiltSetup() { tilt.setup(boardW(), boardH(), R * 1.3, R); }
  /** A point on this canvas, in board units (on the board's plane when tilted). */
  Point2D toBoard(double sx, double sy) {
    double x = (sx - ox) / scale, y = (sy - oy) / scale;
    if (!tilting()) return new Point2D.Double(x, y);
    tiltSetup(); return tilt.toBoard(x, y);
  }
  /** A point in board units, on this canvas. */
  Point2D toScreen(double bx, double by) {
    if (tilting()) { tiltSetup(); Point2D t = tilt.toTilt(bx, by); bx = t.getX(); by = t.getY(); }
    return new Point2D.Double(ox + bx * scale, oy + by * scale);
  }
  /** How many screen pixels one board unit is at this board point (R * this is a hex's radius there). */
  double scaleAt(Point2D b) { if (!tilting()) return scale; tiltSetup(); return scale * tilt.scaleAt(b.getX(), b.getY()); }
  /** A click, in board units, on the upright pieces drawn at board point a (the inverse of what paintPieces draws). */
  Point2D toBoardUpright(double sx, double sy, Point2D a) {
    if (!tilting()) return toBoard(sx, sy);
    tiltSetup(); return tilt.toBoardUpright((sx - ox) / scale, (sy - oy) / scale, a);
  }
  /**
   * The battlefield tilted (Mark, 25 Nov 2026): g is in tilt units. The board picture comes warped from TiltView; what
   * lies on the board is drawn through a PLANE ProjectingGraphics; the pieces stand up (paintPieces, each hex upright at
   * its own place and size); what is held up to the player (the combat window, dice, cards, animations) is drawn UPRIGHT.
   */
  void paintTilted(Graphics2D g) {
    tiltSetup();
    Rectangle2D view = new Rectangle2D.Double(-ox / scale, -oy / scale, getWidth() / scale, getHeight() / scale);
    paintUnderlay(g);
    tilt.paintBoard(g, layerKey(), this::paintBoard, -R, -R, boardW() + R, boardH() + R, view, this::repaint);
    ProjectingGraphics pg = new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.PLANE);
    try {
      paintLabels(pg, false);
      paintWash(pg);
      paintArrivalHexes(pg);
      if (!hintsOff()) paintHighlights(pg);
      paintStillToMove(pg); paintOrderSwap(pg);
      if (ViewOptions.on(Opt.ARROWS) && !ViewOptions.on(Opt.MOVE_ANIM)) paintArrows(pg);
      paintLabels(pg, true);
      paintEdgeNames(pg);
      paintFlankMarch(pg);
      paintFlankForce(pg);
      paintRaftBridge(pg);
      if (ViewOptions.on(Opt.EDGE_BANNERS)) { standRaw = g; try { paintEdgeBanners(pg); } finally { standRaw = null; } }   // lying on the edge (see stand)
      paintGuerrillas(pg);   // lying on the margin, in perspective
      paintBatteryPartners(pg);
      if (!flares.isEmpty()) paintFlares(pg);
      if (!overrideMarks.isEmpty()) paintOverrideMarks(pg);
    } finally { pg.dispose(); }
    paintPieces(g);   // each hex upright (see paintPieces)
    ProjectingGraphics tg = new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.PLANE);
    try { if (film) paintFilmArrows(tg); paintTourOutlines(tg, g); } finally { tg.dispose(); }   // over the pieces, as when flat: a piece's outline stands round it
    paintManualDrag(g);
    ProjectingGraphics ug = new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.UPRIGHT);
    tiltRaw = g;   // the dice on hexes stand with their pieces (hexDie)
    try {
      paintV4Counters(ug);
      paintLeaderCheck(ug);
      paintInPlaceCards(ug);
      paintLosses(ug);
      if (ViewOptions.on(Opt.DICE_PREVIEW) && !hintsOff()) paintTargetsInfo(ug);
      if (!clouds.isEmpty()) { long now = Clock.now(); for (CombatAnim.Cloud cl : clouds) cl.paint(ug, now); }
      for (CombatAnim a : anims) { a.paint(ug, R); keepClear(ug, a.from); keepClear(ug, a.to); }
      if (!film || filmCardPlays) plays.paint(ug);
      paintCombatWindow(ug);
    } finally { ug.dispose(); tiltRaw = null; }
    ProjectingGraphics lg = new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.PLANE);
    try {
      paintFlagEndsTop(lg);   // the retreat labels above the pieces and the dice (Mark, 1 Dec 2026)
      paintLosThreads(lg);   // uppermost, lying on the board: the blocks standing in front never hide it (core standard, Mark 17 Dec 2026)
    } finally { lg.dispose(); }
  }

  /** Victory Banners along the board edge as on the table (Mark, 9 Nov 2026): each side's banners in the margin by its
   *  own baseline, in the order won, a single block each (with its strength when eliminated, an option), the leader's
   *  block, the objective's tile, or a banner; hover for what it was and when. Beside the bar's count and the track window.
   *  Placing (Mark, 9 Nov 2026): one block centred under each notch of the edge (where two edge hexes meet, not under
   *  a hex's apex), and centred between the notch and the end of the table; from the notch between the first and second hexes to the
   *  one just beyond the last. When the banners to win would not all fit, the
   *  first hex's place is used too, and the rest wrap round from the start, each layer stacked down and to the left of
   *  the one before so the strengths behind stay in view. */
  final List<Rectangle2D> edgeRects = new ArrayList<>(); final List<String> edgeTips = new ArrayList<>();
  /** The eliminated piece behind each edge banner (0: none), parallel to edgeRects; and each side's track margin (board
   *  coordinates), where a piece dropped in Rules OFF is eliminated onto that side's track. */
  final List<Integer> edgePiece = new ArrayList<>(); final List<Side> edgeSide = new ArrayList<>(); final Map<Side, Rectangle2D> edgeBand = new EnumMap<>(Side.class);
  /** Tilted: a graphics standing up at foot (board units), placed and sized as the board is there (for the near side of
   *  a banner's block lying on the board's edge). Flat: a copy of g. */
  Graphics2D stand(Graphics2D g, Point2D foot) {
    if (standRaw == null) return (Graphics2D) g.create();
    Graphics2D gg = (Graphics2D) standRaw.create();
    gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    gg.transform(tilt.upright(foot)); return gg;
  }
  /** A copy of g for one thing drawn in several calls: tilted (an upright ProjectingGraphics), every call stands at
   *  (x, y), so its parts keep together (core v0.53.0, ProjectingGraphics.anchored); flat, a plain copy. */
  static Graphics2D anchored(Graphics2D g, double x, double y) {
    if (g instanceof ProjectingGraphics && ((ProjectingGraphics) g).mode() == ProjectingGraphics.Mode.UPRIGHT)
      return ((ProjectingGraphics) g).anchored(new Point2D.Double(x, y));
    return (Graphics2D) g.create();
  }
  static Point2D foot(Rectangle2D r) { return new Point2D.Double(r.getCenterX(), r.getMaxY()); }
  /**
   * Army names on the board's edges (core standard "Army names on the board's edges", EdgeBands.band, as Medieval,
   * Ancients, Samurai Battles and Neptune): a band in each army's colour beyond the board picture on its baseline's edge,
   * the name in capitals in the middle; GMT's border art is left as it is (Mark, 30 Dec 2026).
   */
  void paintEdgeNames(Graphics2D g) {
    Game gm = g(); if (gm == null) return;
    for (Side sd : Side.values()) {
      boolean bottom = (sd == Side.BOTTOM) != flipped;
      ccue.ui.EdgeBands.band(g, new Rectangle2D.Double(0, bottom ? boardH() - NAME_BAND : 0, boardW(), NAME_BAND), I18n.side(gm, sd), sideColor(sd));
    }
  }
  /** While the tilted battlefield draws the edge banners (paintTilted), its graphics in tilt units; else null. */
  Graphics2D standRaw;
  void paintEdgeBanners(Graphics2D g) {
    edgeRects.clear(); edgeTips.clear(); edgePiece.clear(); edgeSide.clear(); edgeBand.clear();
    Game gm = g(); Geo o = geo();
    // the apexes of the top and bottom rows of hexes, left to right
    double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
    for (Hex h : gm.board.allHexes()) { double y = centre(h).getY(); minY = Math.min(minY, y); maxY = Math.max(maxY, y); }
    List<Double> topX = new ArrayList<>(), botX = new ArrayList<>();
    for (Hex h : gm.board.allHexes()) { Point2D c = centre(h); if (Math.abs(c.getY() - minY) < 1) topX.add(c.getX()); if (Math.abs(c.getY() - maxY) < 1) botX.add(c.getX()); }
    Collections.sort(topX); Collections.sort(botX);
    // centred between the apex and the end of the table (Mark, 9 Nov 2026: not the gold line of the art's frame)
    double topEdge = 0, botEdge = boardH();
    for (Side sd : Side.values()) {
      List<Game.BannerMark> track = shownTrack(gm, sd);
      // the temporary objective banners held now, after the won ones (Mark, 16 Nov 2026, Friedland: "not displayed for
      // temporary banners"): the objective's marker, faint, one for each banner it is worth
      List<Hex> temp = new ArrayList<>(); for (Object[] t : gm.temporaryBanners(sd)) for (int k = 0; k < (Integer) t[2]; k++) temp.add((Hex) t[1]);
      { boolean bt = (sd == Side.BOTTOM) != flipped; double ap = bt ? maxY + R / 2 : minY - R / 2, ed = bt ? botEdge : topEdge;
        edgeBand.put(sd, new Rectangle2D.Double(0, Math.min(ap, ed), boardW(), Math.abs(ed - ap))); }   // where a piece dropped goes onto this side's track
      if (track.isEmpty() && temp.isEmpty() && !v5Pieces()) continue;
      boolean bottom = (sd == Side.BOTTOM) != flipped;
      List<Double> ax = bottom ? botX : topX; if (ax.size() < 2) continue;
      double apex = bottom ? maxY + R / 2 : minY - R / 2, edge = bottom ? botEdge : topEdge;   // the notches' line
      int count = Math.max(gm.bannersNeeded(sd), track.size() + temp.size());   // TC01: per side (SCEN_1118)
      // the notch after each hex, from the one between the first and second hexes to the one just beyond the last (Mark,
      // 9 Nov 2026: that first notch is the first place); the space before the first hex only when a wrap will be needed;
      // as large as fits; the whole stack centred in the margin (core EdgeBanners)
      ccue.ui.EdgeBanners.Layout lay = ccue.ui.EdgeBanners.layout(ax, apex, edge, count, R); if (lay == null) continue;
      double gap = lay.gap, sz = lay.size;
      BufferedImage vb = vbImage(gm, sd);
      // CCN 5.2: a grey banner in each place a banner won will take, exactly where it will go (Mark, 20 Nov 2026: "only do
      // that if pieces are going to be displayed on the board edge")
      // Classic Vassal: none of the new banner features (Mark, 29 Nov 2026: "no special VB features either. Just use the old
      // standard, vb's for objectives. the unit or leader piece (with a counter) for elimination banners")
      boolean classic = GamePanel.classicLook;
      if (v5Pieces() && vb != null && !classic) {
        BufferedImage gv = greyed(vb);
        double ps = sz * 0.62, pw = vb.getWidth() >= vb.getHeight() ? ps : ps * vb.getWidth() / vb.getHeight(), ph = pw * vb.getHeight() / vb.getWidth();
        Composite c0 = g.getComposite(); g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.85f));
        for (int i = track.size() + temp.size(); i < gm.bannersNeeded(sd); i++) {
          double[] ce = lay.centre(i); double cx = ce[0], cy = ce[1];
          drawArt(g, gv, cx - pw / 2, cy - ph / 2, pw, ph);
        }
        g.setComposite(c0);
      }
      Font f = lay.badgeFont();
      for (int i = 0; i < track.size() + temp.size(); i++) {
        if (i >= track.size()) {   // a temporary banner: as on the Banner track, the objective's tile with a bright banner and the hourglass
          // (Mark, 17 Nov 2026, Czarnowo: "a good way to represent temp banners on the edge of the board"; [t2.5.118]: "a bit
          // small and dull. Larger and marked with a bright mini-VB (even when temporary)")
          Hex th = temp.get(i - track.size());
          Rectangle2D r = lay.cell(i); double x = r.getX(), y = r.getY();
          if (!classic) paintObjectiveBanner(g, objectiveTile(th), vb, r, true);
          else if (vb != null) { double sc = Math.min(sz / vb.getWidth(), sz / vb.getHeight()) * 0.62, w = vb.getWidth() * sc, h = vb.getHeight() * sc;
            drawArt(g, vb, x + (sz - w) / 2, y + (sz - h) / 2, w, h); }
          edgeRects.add(r); edgeTips.add(I18n.t("ui.track.temporary", objectiveName(th))); edgePiece.add(0); edgeSide.add(sd);
          continue;
        }
        Game.BannerMark bm = track.get(i);
        Rectangle2D r = lay.cell(i); double x = r.getX(), y = r.getY();
        Graphics2D gi = (Graphics2D) g.create();
        // no shadow box behind it (Mark, 9 Nov 2026): the block art has its own sides, as on the battlefield
        BufferedImage im = bm.unit == null ? null : Art.get("mini_" + prefix(bm.nation) + "_" + BannerTrack.art(bm.unit, bm.nation) + ".png");
        boolean objective = !classic && im == null && bm.hex != null && objectiveTile(bm.hex) != null;
        if (objective) paintObjectiveBanner(gi, objectiveTile(bm.hex), vb, r, false);   // a permanent objective: as a temporary one, without the hourglass
        if (im == null && !objective) im = vb;
        Rectangle2D drawn = r;
        if (im != null) {
          // an objective or plain banner at about a block's size (Mark, 16 Nov 2026, Friedland: "Victory Banners are too large")
          double sc = Math.min(sz / im.getWidth(), sz / im.getHeight()) * (bm.unit == null ? 0.62 : 1);
          // a unit's block at its size on the battlefield (Mark, 15 Nov 2026: "these blocks are not the same size as the
          // equivalents on the main battleboard"): infantry 18 mm, cavalry 22, artillery 28, as blockScale; held to the
          // margin's height, sitting on the slot's foot
          double tru = trueBlockScale(bm, im);
          if (tru > 0) sc = Math.min(tru, gap * 0.9 / im.getHeight());
          double w = im.getWidth() * sc, h = im.getHeight() * sc;
          double ix = x + (sz - w) / 2, iy = tru > 0 ? y + sz - h : y + (sz - h) / 2;
          boolean lying = tru > 0 && standRaw != null;
          if (lying) {
            // tilted, a banner's block lies on its back on the table's edge (Mark, 26 Nov 2026: "Only the block that
            // represents a victory banner on the edge of the board" lies flat), the size of those on the battlefield
            // (Rolica playtest, 25 Nov 2026, [t13.5.308]). Drawn as one picture standing at its foot, as seen from the
            // chair: its near side (a block's 8 mm, foreshortened by the view's height) and on it the face alone, lying,
            // foreshortened the other way. Until 0.1.279 the whole block picture (with its own sides) lay a little above
            // a separate dark strip and read as a tilted block floating over a slab (Mark, MD15, 30 Nov 2026: "Doesn't
            // look right")
            double el = Math.toRadians(tilt.elevation()), up = Math.sin(el), across = Math.cos(el);
            int fx = ART_CLEAR, fy = ART_PAD_H - ART_CLEAR, fwPx = im.getWidth() - ART_PAD_W, fhPx = im.getHeight() - ART_PAD_H;
            BufferedImage face = fwPx > 4 && fhPx > 4 ? im.getSubimage(fx, fy, fwPx, fhPx) : im;
            double fw = face.getWidth() * sc, fh = face.getHeight() * sc, thick = BLOCK_DEPTH_MM * UNITS_PER_MM * across, top = fh * up;
            double fx0 = ix + (w - fw) / 2, foot = iy + h;
            Graphics2D ge = stand(g, new Point2D.Double(ix + w / 2, foot));
            Color side = new Color(im.getRGB(Math.max(0, im.getWidth() - 3), im.getHeight() * 2 / 3), true);
            if (side.getAlpha() < 200) side = new Color(110, 100, 80);
            ge.setColor(new Color((int) (side.getRed() * 0.8), (int) (side.getGreen() * 0.8), (int) (side.getBlue() * 0.8))); ge.fill(new Rectangle2D.Double(fx0, foot - thick, fw, thick));
            ge.drawImage(face, (int) Math.round(fx0), (int) Math.round(foot - thick - top), (int) Math.round(fw), (int) Math.max(1, Math.round(top)), null);
            ge.setColor(new Color(0, 0, 0, 90)); ge.setStroke(new BasicStroke(0.8f)); ge.draw(new Rectangle2D.Double(fx0, foot - thick - top, fw, thick + top));
            if (bm.unit != null && !"LDR".equals(bm.unit) && ViewOptions.on(Opt.EDGE_BANNER_STRENGTH) && labelsShown())
              BannerTrack.badge(ge, String.valueOf(bm.strength), new Rectangle2D.Double(fx0, foot - thick - top, fw, thick + top).getBounds(), f, strengthNumeral());
            ge.dispose();
            drawn = null;
          }
          else if (tru > 0 && bm.unit != null) {
            // flat, a banner's block lies on the track too: its face up, its thickness below and to the right, so the
            // track shows its bottom edge, not its top (core BannerTrack.drawLaidFlat v0.255.0; Mark, 2 Jan 2027)
            int fx = ART_CLEAR, fy = ART_PAD_H - ART_CLEAR, fwPx = im.getWidth() - ART_PAD_W, fhPx = im.getHeight() - ART_PAD_H;
            BufferedImage face = fwPx > 4 && fhPx > 4 ? im.getSubimage(fx, fy, fwPx, fhPx) : im;
            Color side = new Color(im.getRGB(Math.max(0, im.getWidth() - 3), im.getHeight() * 2 / 3), true);
            if (side.getAlpha() < 200) side = new Color(110, 100, 80);
            Rectangle2D box = new Rectangle2D.Double(ix, iy, w, h);
            ccue.ui.BannerTrack.drawLaidFlat(gi, face, side, box, BLOCK_DEPTH_MM / Math.max(1e-6, fhPx * sc / UNITS_PER_MM) * 0.5);
          }
          else gi.drawImage(im, (int) ix, (int) iy, (int) w, (int) h, null);
          if (tru > 0 && drawn != null) drawn = new Rectangle2D.Double(ix, iy, w, h);
        }
        if (drawn != null && bm.unit != null && !"LDR".equals(bm.unit) && ViewOptions.on(Opt.EDGE_BANNER_STRENGTH) && labelsShown()) BannerTrack.badge(gi, String.valueOf(bm.strength), drawn.getBounds(), f, strengthNumeral());
        gi.dispose();
        String what = bm.unit != null ? I18n.t("LDR".equals(bm.unit) ? "ui.track.leader" : "ui.track.unit", BannerTrack.unitName(bm), bm.strength)
            : bm.hex != null ? I18n.t("ui.track.objective", hoverPlace(bm.hex) != null ? hoverPlace(bm.hex) : bm.hex.toString()) : bm.why != null ? I18n.r(gm, bm.why) : I18n.t("ui.track.banner");
        edgeRects.add(r); edgeTips.add(what + (bm.turn > 0 ? " \u2014 " + I18n.t("ui.track.turn", (bm.turn + 1) / 2) : "")); edgePiece.add(bm.pieceId); edgeSide.add(sd);
      }
    }
  }
  /** An objective's banner at the board's edge: its terrain tile on a faint slot, a bright banner at the lower right, and
   *  (temporary) the hourglass, as the Banner track draws it. */
  static void paintObjectiveBanner(Graphics2D g, BufferedImage tile, BufferedImage vb, Rectangle2D r, boolean temporary) { ccue.ui.EdgeBanners.objective(g, tile, vb, r, temporary); }
  /** A banner block's scale as the unit's or Leader's block on the battlefield (0: an objective or plain banner, or a type unknown). */
  static double trueBlockScale(Game.BannerMark bm, BufferedImage im) {
    if (bm.unit == null || im == null || faceWidth(im) <= 0) return 0;
    if ("LDR".equals(bm.unit)) return leaderTrueScale(im);   // a Leader's block: 22 mm, as a Leader on the battlefield (Mark, 15 Nov 2026)
    Arm arm;
    try { arm = Types.type(bm.nation, bm.unit).arm; } catch (RuntimeException e) { return 0; }
    double mm = arm == Arm.INFANTRY ? 18 : arm == Arm.CAVALRY ? 22 : 28;
    return mm * UNITS_PER_MM / faceWidth(im);
  }
  /** The edge banner under the mouse (board coordinates), or -1. */
  int edgeBannerAt(Point pt) {
    Point2D bq = toBoard(pt.x, pt.y); double x = bq.getX(), y = bq.getY();
    return ccue.ui.EdgeBanners.at(edgeRects, x, y);   // the top of a stack first (core v0.138.0)
  }

  void trackTurn() {
    lastMovedId = null;
    Game gm = g();
    if (gm.turn() != turnSeen) {
      turnSeen = gm.turn(); turnStart.clear();
      for (Piece p : gm.pieces()) if (!p.gone && p.hex != null) turnStart.put(p.id, p.hex);
      selected = null; pendingTarget = null; cacChosen.clear();
    }
  }

  /** The board as {@link #paintBoard} draws it, kept as a picture between frames (Mark, 24 Nov 2026: the biggest win). */
  final BoardLayer boardLayer = new BoardLayer();
  /** Everything {@link #paintBoard} reads that can change: the picture is redrawn when this does. */
  Object layerKey() {
    Game gm = g(); Board b = gm.board;
    long sig = 1;
    for (Hex h : b.allHexes()) { sig = sig * 31 + b.tile(h).ordinal(); if (b.hasFieldWorks(h)) sig = sig * 31 + b.fieldWorks(h).hashCode(); }
    Geo o = geo();
    return Arrays.asList(gm, b, gm.scenario, sig, flipped, o, Art.get(o.art), gm.firstAction(), v5Pieces(), band(), boardW(), boardH(),
        ViewOptions.on(Opt.RED_LINES), ViewOptions.on(Opt.PLACE_LABELS), ViewOptions.on(Opt.HEX_COORDS), gm.turn() == 0);
  }
  void paintBoard(Graphics2D g) {
    Game gm = g(); Board b = gm.board;
    Geo o = geo(); BufferedImage art = Art.get(o.art);
    if (art != null) {
      AffineTransform at = new AffineTransform();
      if (flipped) { at.translate(boardW(), boardH() - band()); at.rotate(Math.PI); } else at.translate(0, band());
      at.scale(o.w * o.s / art.getWidth(), o.h * o.s / art.getHeight());
      g.drawImage(art, at, null);
    } else {
      g.setColor(new Color(0x6f8f3a)); g.fill(new Rectangle2D.Double(0, band(), boardW(), o.h * o.s));
      for (Hex h : b.allHexes()) { g.setColor(FIELD); g.fill(hexPath(centre(h), R)); }
    }
    for (Hex h : b.allHexes()) {
      Point2D p = centre(h);
      String tile = variant(tileFor(b.tile(h)), h);
      if (tile == null) continue;
      BufferedImage im = Art.get(tile);
      if (im != null) g.drawImage(im, (int) Math.round(p.getX() - SQ3 / 2 * R), (int) Math.round(p.getY() - R), (int) Math.round(SQ3 * R), (int) Math.round(2 * R), null);
    }
    paintRivers(g);
    paintFieldWorks(g);
    // section lines as GMT prints them on the standard board: a fine, very dark green dash-dot line. The standard board's
    // art already carries them; the other boards get them drawn (Mark, 4 Nov 2026: the Grand Battle maps' red lines are
    // replaced by the standard board's green, with the sub-section lines lighter).
    // the red lines go over the printed ones on the standard board too, whatever the pieces (Mark, P406 Halle, 4 Dec 2026:
    // "Section lines in red is not working (live at least) - it should"; only the v5.1 pieces drew them there)
    if (b.sideways) {   // PF02 London, played from left to right: the North, Middle and South sections are the board's thirds from top to bottom
      boolean red = ViewOptions.on(Opt.RED_LINES);
      g.setColor(red ? new Color(204, 28, 28, 235) : new Color(24, 48, 0, 235));
      g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] { 11, 4, 2.5f, 4 }, 0));
      int t = Math.max(1, b.rows / 3);
      for (int r : new int[] { t, b.rows - t }) {
        double y = (centre(Board.hex(1, r)).getY() + centre(Board.hex(1, r + 1)).getY()) / 2;
        g.draw(new Line2D.Double(centre(Board.hex(1, 1)).getX() - SQ3 / 2 * R, y, centre(Board.hex(b.cols, 1)).getX() + SQ3 / 2 * R, y));
      }
    }
    if (!b.sideways && (!o.printedLines || ViewOptions.on(Opt.RED_LINES))) {
      boolean red = ViewOptions.on(Opt.RED_LINES);   // display option (Mark, 4 Nov 2026): red, and a lighter red for the sub-sections
      g.setColor(red ? new Color(204, 28, 28, 235) : new Color(24, 48, 0, 235));
      g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] { 11, 4, 2.5f, 4 }, 0));
      for (int ex : b.sectionLines()) {
        double x = centre(Board.fromX(ex, ex % 2 == 1 ? 1 : 2)).getX();
        g.draw(new Line2D.Double(x, band() + 0.15 * R, x, boardH() - band() - 0.15 * R));
      }
      // Grand Battles: the lines halving each Corps Commander's section, the same dash-dot in a lighter green
      g.setColor(red ? new Color(232, 118, 112, 235) : new Color(53, 86, 14, 235));   // lighter than the Corps lines (Mark, 4 Nov 2026: 40% of the way back towards them)
      g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] { 11, 4, 2.5f, 4 }, 0));
      for (int ex : b.subLines()) {
        double x = centre(Board.fromX(ex, ex % 2 == 1 ? 1 : 2)).getX();
        g.draw(new Line2D.Double(x, band() + 0.15 * R, x, boardH() - band() - 0.15 * R));
      }
    }
    // objective hexes: a gold outline on the ground (their flags and the place names are drawn above the pieces)
    // a location of several touching hexes is outlined as one (Mark, 4 Nov 2026), a lone hex as before
    // only before the battle: from the deal on, the banner markers alone (Mark, 19 Nov 2026: "remove the VB location
    // highlighting (not the mini VB markers) at game start - when cards are dealt")
    if (ViewOptions.on(Opt.PLACE_LABELS) && gm.turn() == 0) for (Set<Hex> loc : objectiveLocations(gm)) {
      g.setColor(v5Pieces() ? new Color(225, 20, 20, 230) : new Color(255, 215, 80, 200)); g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));   // v5.1: red
      if (loc.size() == 1) { g.draw(hexPath(centre(loc.iterator().next()), R - 5)); continue; }
      g.draw(outline(loc, R - 3));
    }
    if (ViewOptions.on(Opt.PLACE_LABELS)) paintExitHexes(g, gm);
    // hex coordinates (Display option; Memoir '44's scheme, A1 the bottom left hex): small, at the top of each hex, under the pieces
    if (ViewOptions.on(Opt.HEX_COORDS)) {
      g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17)); FontMetrics fm = g.getFontMetrics();
      for (Hex h : gm.board.allHexes()) {
        String t = gm.board.coord(h); Point2D c = centre(h);
        float x = (float) (c.getX() - fm.stringWidth(t) / 2.0), y = (float) (c.getY() - R * 0.62);
        g.setColor(new Color(255, 255, 255, 170)); g.drawString(t, x + 1, y + 1);
        g.setColor(new Color(40, 30, 10, 200)); g.drawString(t, x, y);
      }
    }
  }

  /**
   * Place names and objective flags, drawn above the units and Leaders (only transient things - the combat window,
   * dice, cards - go over them). They sit where no piece stands: the flag in the hex's lower right, the held
   * banner beside it toward the middle, the name across the hex's lower edge.
   */
  void paintLabels(Graphics2D g, boolean namesPass) {
    Game gm = g(); Board b = gm.board;
    // Mark, 10 Nov 2026 (Q28): every place name before the game starts, rivers and streams too, as the v5 saves showed
    // them; once it has started, as the player chooses (Display: Place names during the game). The objective outlines
    // and banner markers stay with their own tick. Mark, 11 Nov 2026: the names are drawn under the units (the first
    // pass), the banners over them (the second)
    boolean markers = !namesPass && ViewOptions.on(Opt.PLACE_LABELS), names = namesPass && namesShown(gm);
    if (!markers && !names) return;
    Map<Hex, Point2D> placed = names ? namePlaces(g) : null;
    for (Hex h : b.allHexes()) {
      String l = names ? b.label(h) : null;
      Point2D p = centre(h);
      boolean obj = false;
      if (markers) for (List<Hex> os : gm.scenario.turnStartObjectives.values()) if (os.contains(h)) obj = true;
      if (obj && isAnchor(gm, h)) {   // one set of markers per location
        // a small Victory Banner of the side that can gain it, in the hex's lower right (hover: the rule and status)
        List<Side> bens = objectiveSides(gm, h);
        Rectangle2D r = objIconRect(p);
        // Mark, 4 Nov 2026: the side holding it now in full colour, on top; a side that does not hold it greyed, beneath
        Hex held = null; for (Set<Hex> loc : objectiveLocations(gm)) if (loc.contains(h)) for (Hex x : loc) if (held == null && gm.objectiveHolderShown(x) != null) held = x;
        Side holder = held == null ? null : gm.objectiveHolderShown(held);
        if (holder == null && gm.historySize() == 0)   // set out, not yet begun: the side the scenario gives it to (Mark, 4 Nov 2026)
          for (Scenario.Objective o : gm.scenario.objectives) if (o.hexes.contains(h)) {
            if (o.startHolder != null) holder = o.startHolder;
            else if (gm.scenario.objectivesAtStart && "majority".equals(o.kind))   // scored as the battle begins: whoever holds most of it now
              for (Side sd : Side.values()) { int n = 0; for (Hex x : o.hexes) { Piece q = gm.unitAt(x); if (q != null && q.side == sd) n++; } if (2 * n > o.hexes.size()) holder = sd; }
          }
        List<Side> order = new ArrayList<>(bens);
        if (holder != null && order.remove(holder)) order.add(holder);   // drawn last: on top
        for (int k = 0; k < order.size(); k++) {
          Side sd = order.get(k);
          BufferedImage sb = vbImage(gm, sd);
          if (sb == null) continue;
          boolean on = sd == holder;
          double x = r.getX() + k * (r.getWidth() * 0.55), y = r.getY() + k * 4;   // shared objectives: both banners, overlapping
          // outlined, with a soft shadow, so it reads over any highlight (core "Markers stand off highlights", Mark, 1 Dec 2026)
          ccue.ui.MarkerContrast.draw(g, on ? sb : greyed(sb), new Rectangle2D.Double(x, y, r.getWidth(), r.getHeight()));
        }
      }
      // an objective with no name of its own is not labelled: its outline and the sides' banners say enough (Mark, 5 Nov 2026)
      if (l != null && !l.matches("((British|French) )?Objective\\s*\\d*")) {
        g.setFont(new Font("Serif", Font.BOLD | Font.ITALIC, 14)); g.setColor(new Color(0x2a1d0a));
        String shown = l.contains("British Objective") ? l.replace("British Objective", I18n.t("ui.board.objective")) : I18n.text().scenarioText(gm, "label." + h, l);
        // a town's name under it; a river's name across the water (at the edge it fell on the next hex)
        List<Hex> span = gm.scenario.labelSpans.get(h);
        if (span != null) {   // a feature over several hexes: its name in the middle of them (Mark, 4 Nov 2026)
          double sx = 0, sy = 0; for (Hex x : span) { Point2D q = centre(x); sx += q.getX(); sy += q.getY(); }
          drawCentred(g, shown, inside(g, shown, sx / span.size()), sy / span.size() + R * 0.55, 3);
        } else if (watery(b.terrain(h))) drawWaterName(g, b, h, shown);
        else if (EXIT_LABEL.matcher(l).matches()) {   // in its hex, as the v5 saves had it
          // P406 (Mark, 3 Dec 2026): seen from the other side the pointer pointed away from the run, at the board's edge, so
          // it turns with the board; and it sits on the far side of the hex from the exit arrow
          if (flipped) shown = "<-" + shown.replaceAll("\\s*-*>\\s*$", "").trim();
          Side es = exitHexes(gm).get(h); Point2D d = es == null ? null : exitDirection(gm, h, es);
          drawCentred(g, shown, inside(g, shown, p.getX()), p.getY() - R * 0.35 * (d != null && d.getY() < 0 ? -1 : 1), 3);
        }
        else {   // a town's name set off its hexes as GMT's sheets set them, so the terrain shows (namePlaces)
          Point2D at = placed.get(h);
          if (at != null) drawCentred(g, shown, at.getX(), at.getY() + g.getFontMetrics().getAscent() * 0.36, 3);
        }
      }
    }
    if (markers) paintGroupMarks(g, gm);
  }
  /** The group-marked objectives' markers (Game.groupMarked), with where each was drawn, for the hover. */
  final List<Object[]> groupMarks = new ArrayList<>();
  /**
   * One marker for each group-marked objective (Mark, 20 Nov 2026, Talavera EPIC: "Only one British symbol should be
   * present (and lit up when held) for each group. Position it separate from the French (individual hex banners) at a
   * border between two hexes in the group, that does not get obscured by pieces"): the side's small banner, in colour
   * while it holds the group, greyed while it does not, on the border between two side-by-side hexes of the group (the
   * gap between their pieces), the uppermost such border, else any border of the group.
   */
  void paintGroupMarks(Graphics2D g, Game gm) {
    groupMarks.clear();
    for (Scenario.Objective o : gm.scenario.objectives) {
      if (!gm.groupMarked(o) || gm.mirroredGroup(o) != null) continue;   // a mirrored clear objective: on its group's marker
      Side sd = o.side; if (sd == null) continue;
      Point2D at = null; boolean flat = false;
      for (Hex a : o.hexes) for (Hex b : gm.board.neighbours(a)) {
        if (!o.hexes.contains(b)) continue;
        Point2D pa = centre(a), pb = centre(b);
        boolean side = Math.abs(pa.getY() - pb.getY()) < 1;   // side by side: the border between them is upright, clear of both pieces
        Point2D m = new Point2D.Double((pa.getX() + pb.getX()) / 2, (pa.getY() + pb.getY()) / 2);
        if (at == null || (side && !flat) || (side == flat && (m.getY() < at.getY() - 1 || (Math.abs(m.getY() - at.getY()) < 1 && m.getX() < at.getX())))) { at = m; flat = side; }
      }
      if (at == null) continue;
      // one marker for the one banner: the side holding it in colour; when the other side can gain it too (a mirrored
      // "keep it clear" objective, EPIC15 Sortlach), its banner greyed beneath while not held, as the hexes' markers do
      Side holder = gm.groupMarkHolder(o);
      List<Side> order = new ArrayList<>(); order.add(sd); Scenario.Objective mo = gm.mirrorOf(o); if (mo != null && mo.side != null && !order.contains(mo.side)) order.add(mo.side);
      if (holder != null) { order.remove(holder); order.add(holder); }
      if (holder != null) order.retainAll(Collections.singletonList(holder));   // held: that side's banner alone
      double w = 24, h = 22; Rectangle2D r = new Rectangle2D.Double(at.getX() - w / 2, at.getY() - h / 2, w + (order.size() - 1) * w * 0.55, h);
      for (int k = 0; k < order.size(); k++) {
        BufferedImage sb = vbImage(gm, order.get(k)); if (sb == null) continue;
        boolean on = order.get(k) == holder;
        double x = r.getX() + k * w * 0.55, y = r.getY() + k * 4;
        g.setColor(new Color(0, 0, 0, on ? 70 : 40)); g.fill(new Ellipse2D.Double(x + 2, y + h - 4, w - 2, 6));
        g.drawImage(on ? sb : greyed(sb), (int) x, (int) y, (int) w, (int) h, null);
      }
      groupMarks.add(new Object[] { r, o });
    }
  }
  /** The group-marked objective whose marker is under the point (screen), or null. */
  Scenario.Objective groupMarkAt(Point pt) {
    Point2D bq = toBoard(pt.x, pt.y); double x = bq.getX(), y = bq.getY();
    for (Object[] m : groupMarks) { Rectangle2D r = (Rectangle2D) m[0]; if (r.getX() - 4 <= x && x <= r.getMaxX() + 4 && r.getY() - 4 <= y && y <= r.getMaxY() + 4) return (Scenario.Objective) m[1]; }
    return null;
  }

  /**
   * Where each town's name goes on the painted battlefield (Mark, 11 Nov 2026: "note how the labels are offset on the
   * GMT originals - this is so that terrain can be viewed easily"): the centre of its text, chosen among the places GMT's
   * EPIC sheets use (just outside the place, above to the right, above to the left, beside it, then below; SetupSheet's
   * measured offsets), the first that covers the least terrain (any tile but open ground, its own included) and no
   * other name, and stays on the battlefield; under the place, as before, when nothing is better. Worked out once for
   * a battlefield and language; units are not avoided: the names are drawn under them.
   */
  Map<Hex, Point2D> namePlaces(Graphics2D g) {
    // the key holds the view side and the battlefield's size: the places are screen positions, worked out from centre(),
    // which turns with the battlefield (Mark and Richard, MD15, 1 Dec 2026, [t0.1.0]: "Need to ensure place move with the
    // upturned map", "placenames being in the wrong locations when viewed from the British player perspective": worked
    // out before the battlefield was turned for the Allied player, the names stayed where the French player sees them,
    // so a pointer on a place's hex looked to be at the far end of the map)
    Game gm = g(); Board b = gm.board; String key = I18n.text().lang + "|" + System.identityHashCode(b) + "|" + gm.scenario.code + "|" + flipped + "|" + boardW() + "x" + boardH();
    if (key.equals(namePlacesKey) && namePlacesCache != null) return namePlacesCache;
    Map<Hex, Point2D> out = new HashMap<>();
    Font f = new Font("Serif", Font.BOLD | Font.ITALIC, 14); FontMetrics fm = g.getFontMetrics(f);
    double th = fm.getAscent() * 0.72 + 4;   // the text's box height (capitals and a little room)
    List<Rectangle2D> taken = new ArrayList<>();
    for (Hex h : b.allHexes()) {
      String l = b.label(h);
      if (l == null || l.matches("((British|French) )?Objective\\s*\\d*") || gm.scenario.labelSpans.get(h) != null || watery(b.terrain(h)) || EXIT_LABEL.matcher(l).matches()) continue;
      String shown = l.contains("British Objective") ? l.replace("British Objective", I18n.t("ui.board.objective")) : I18n.text().scenarioText(gm, "label." + h, l);
      Point2D p = centre(h); double w = fm.stringWidth(shown) + 6;
      double cx = p.getX(), lo = p.getX(), hi = p.getX(); List<Hex> place = b.placeHexes(h);
      if (place != null) { double sx = 0; int n = 0; for (Hex q : place) if (q.r == h.r) { double qx = centre(q).getX(); sx += qx; n++; lo = Math.min(lo, qx); hi = Math.max(hi, qx); } if (n > 0) cx = sx / n; }
      double ac = R * 0.35 + w / 2, bs = R * 0.9 + w / 2, ab = R * 1.0;
      double[][] at = { { 1, ac, -ab }, { -1, -ac, -ab }, { -1, -bs, 0 }, { 1, bs, 0 }, { 1, ac, ab }, { -1, -ac, ab }, { 0, 0, R * 0.99 } };
      Rectangle2D best = null; double bestScore = Double.MAX_VALUE;
      for (double[] q : at) {
        double x = (q[0] == 0 ? cx : q[0] > 0 ? hi : lo) + q[1], y = p.getY() + q[2];
        Rectangle2D box = new Rectangle2D.Double(x - w / 2, y - th / 2, w, th);
        if (box.getX() < R * 0.1 || box.getMaxX() > boardW() - R * 0.1 || box.getY() < band() || box.getMaxY() > boardH() - band()) continue;
        double score = 0;
        for (int i = 0; i <= 8; i++) for (int j = 0; j <= 2; j++) {
          double sx = box.getX() + box.getWidth() * i / 8, sy = box.getY() + box.getHeight() * j / 2;
          Hex u = null; double bd = R * R; for (Hex o : b.allHexes()) { double d = centre(o).distanceSq(sx, sy); if (d < bd) { bd = d; u = o; } }
          if (u == null) score += 0.5; else if (b.tile(u) != Terrain.CLEAR) score += 1;
        }
        for (Rectangle2D t : taken) if (t.intersects(box)) score += 100;
        if (score < bestScore - 1e-9) { bestScore = score; best = box; }
      }
      if (best == null) { double x = inside(g, shown, cx); best = new Rectangle2D.Double(x - w / 2, p.getY() + R * 0.99 - th / 2, w, th); }
      taken.add(best); out.put(h, new Point2D.Double(best.getCenterX(), best.getCenterY()));
    }
    namePlacesKey = key; namePlacesCache = out;
    return out;
  }
  String namePlacesKey; Map<Hex, Point2D> namePlacesCache;

  /**
   * The scenario's exit hexes (P406 Halle, Mark, 3 Dec 2026: "4 exit hexes, the one marked and the 3 adjacent ... the
   * marking is wrong or confusing"): the "EXIT->" pointer named only one end of the run. Every hex a side's units may
   * leave the battlefield from is now outlined, the run as one shape, in that side's colour, with an arrow in each hex
   * over the edge it is left by. Only exits named hex by hex: a whole baseline or flank needs no marking.
   */
  void paintExitHexes(Graphics2D g, Game gm) {
    Map<Hex, Side> hexes = exitHexes(gm);
    if (hexes.isEmpty()) return;
    Map<Side, Set<Hex>> runs = new LinkedHashMap<>();
    for (Map.Entry<Hex, Side> e : hexes.entrySet()) runs.computeIfAbsent(e.getValue(), k -> new LinkedHashSet<>()).add(e.getKey());
    Stroke was = g.getStroke();
    for (Map.Entry<Side, Set<Hex>> run : runs.entrySet()) {
      Color c = sideColor(run.getKey());
      Path2D edge = new Path2D.Double();   // the run's whole edge, its sides on the board's own edge too (outline() leaves those out)
      for (Hex h : run.getValue()) {
        Point2D c0 = centre(h);
        for (int i = 0; i < 6; i++) {
          double nx = c0.getX() + SQ3 * R * Math.cos(Math.toRadians(60 * i)), ny = c0.getY() + SQ3 * R * Math.sin(Math.toRadians(60 * i));
          boolean inside = false; for (Hex o : run.getValue()) if (centre(o).distance(nx, ny) < R * 0.5) inside = true;
          if (inside) continue;
          double rr = R - 4, a0 = Math.toRadians(60 * i - 30), a1 = Math.toRadians(60 * i + 30);
          edge.moveTo(c0.getX() + rr * Math.cos(a0), c0.getY() + rr * Math.sin(a0)); edge.lineTo(c0.getX() + rr * Math.cos(a1), c0.getY() + rr * Math.sin(a1));
        }
      }
      g.setStroke(new BasicStroke(6.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(255, 255, 255, 190)); g.draw(edge);
      g.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10, new float[] { 10, 6 }, 0)); g.setColor(c); g.draw(edge);
      for (Hex h : run.getValue()) {
        Point2D p = centre(h), d = exitDirection(gm, h, run.getKey());
        if (d == null) continue;
        double dx = d.getX(), dy = d.getY(), nx = -dy, ny = dx;   // along the arrow, and across it
        double a0 = R * 0.30, a1 = R * 0.84, hl = R * 0.30, sw = R * 0.09, hw = R * 0.24;
        double bx = p.getX() + dx * (a1 - hl), by = p.getY() + dy * (a1 - hl);
        Path2D ar = new Path2D.Double();
        ar.moveTo(p.getX() + dx * a0 + nx * sw, p.getY() + dy * a0 + ny * sw);
        ar.lineTo(bx + nx * sw, by + ny * sw); ar.lineTo(bx + nx * hw, by + ny * hw);
        ar.lineTo(p.getX() + dx * a1, p.getY() + dy * a1);
        ar.lineTo(bx - nx * hw, by - ny * hw); ar.lineTo(bx - nx * sw, by - ny * sw);
        ar.lineTo(p.getX() + dx * a0 - nx * sw, p.getY() + dy * a0 - ny * sw); ar.closePath();
        g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 225)); g.fill(ar);
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(255, 255, 255, 230)); g.draw(ar);
      }
    }
    g.setStroke(was);
  }
  /** The hexes a side may leave the battlefield from, by side, when the scenario names them hex by hex (exit: ... hex= or
   *  hexes=); in the scenario's order. A hex not on the baseline its exit leaves by (a side edge exit's hex aside) is left out. */
  static Map<Hex, Side> exitHexes(Game gm) {
    Map<Hex, Side> m = new LinkedHashMap<>();
    if (gm == null) return m;
    Board b = gm.board;
    for (Scenario.Exit e : gm.scenario.exits) {
      List<Hex> l = new ArrayList<>(); if (e.hex != null) l.add(e.hex); l.addAll(e.hexes);
      for (Hex h : l) {
        if (!(e.edge || e.group())) { int row = (e.side == Side.TOP) != e.enemy ? 1 : b.rows; if (h.r != row) continue; }
        m.putIfAbsent(h, e.side);
      }
    }
    return m;
  }
  /** The screen direction (a unit vector) from an exit hex over the edge its units leave by, or null. */
  Point2D exitDirection(Game gm, Hex h, Side s) {
    Board b = gm.board; Hex off = null;
    for (Scenario.Exit e : gm.scenario.exits) {
      if (e.side != s || !(h.equals(e.hex) || e.hexes.contains(h))) continue;
      if (e.edge) off = Board.hex(h.c == 1 ? 0 : b.cols + 1, h.r);
      else if (e.group()) off = h.c == 1 && h.r > 1 && h.r < b.rows ? Board.hex(0, h.r) : Board.hex(h.c, h.r == 1 ? 0 : b.rows + 1);
      else off = Board.hex(h.c, (e.side == Side.TOP) != e.enemy ? 0 : b.rows + 1);
      break;
    }
    if (off == null) return null;
    Point2D p = centre(h), q = centre(off);
    boolean side = off.c < 1 || off.c > b.cols;
    return side ? new Point2D.Double(Math.signum(q.getX() - p.getX()), 0) : new Point2D.Double(0, Math.signum(q.getY() - p.getY()));
  }

  /** An exit pointer ("EXIT->" on P401 and R202, "Exit->" on S102, Mark, 11 Nov 2026: as in the v5 saves): drawn in
   *  the upper half of its own hex, where v5 put it, not under the hex as a place name is. */
  static final java.util.regex.Pattern EXIT_LABEL = java.util.regex.Pattern.compile("(?i)\\s*exit\\s*-*>\\s*");
  /** Place names on the battlefield: always before the game starts; once it has, unless the player hides them (Q28). */
  static boolean namesShown(Game gm) { return gm.historySize() == 0 || !"HIDE".equals(ViewOptions.placeNames()); }

  /**
   * A watercourse's name along the water (Mark, 5 Nov 2026): turned to the river's run through the hex (from the water
   * on one side to the water on the other), always reading left to right (upward when the river runs straight up and
   * down), in white on the blue with a dark halo, a little larger than the other place names.
   */
  void drawWaterName(Graphics2D g, Board b, Hex h, String s) {
    Point2D p = centre(h);
    List<Point2D> wet = new ArrayList<>();
    for (Hex n : b.neighbours(h)) if (watery(b.terrain(n))) wet.add(centre(n));
    double ang = 0;
    if (wet.size() >= 2) {   // the two neighbours furthest apart: the river's line through this hex
      Point2D a = wet.get(0), c = wet.get(1); double best = -1;
      for (int i = 0; i < wet.size(); i++) for (int j = i + 1; j < wet.size(); j++) { double d = wet.get(i).distance(wet.get(j)); if (d > best + 0.5) { best = d; a = wet.get(i); c = wet.get(j); } }
      ang = Math.atan2(c.getY() - a.getY(), c.getX() - a.getX());
    } else if (wet.size() == 1) ang = Math.atan2(wet.get(0).getY() - p.getY(), wet.get(0).getX() - p.getX());
    if (ang > Math.PI / 2 + 1e-6) ang -= Math.PI; else if (ang <= -Math.PI / 2 - 1e-6) ang += Math.PI;   // readable: left to right
    if (Math.abs(ang - Math.PI / 2) < 1e-6) ang = -Math.PI / 2;   // straight down the screen: read upward
    Graphics2D q = (Graphics2D) g.create();
    q.setFont(new Font("Serif", Font.BOLD | Font.ITALIC, 16));
    q.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    FontMetrics fm = q.getFontMetrics();
    double x = p.getX(), y = p.getY();
    if (Math.abs(ang) < 1e-6) x = inside(q, s, x);   // level: kept on the battlefield as the other names are
    q.translate(x, y); q.rotate(ang);
    float sx = (float) (-fm.stringWidth(s) / 2.0), sy = (float) ((fm.getAscent() - fm.getDescent()) / 2.0);
    q.setColor(new Color(10, 25, 60, 200));
    for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) if (dx != 0 || dy != 0) q.drawString(s, sx + dx * 1.4f, sy + dy * 1.4f);
    q.setColor(Color.WHITE); q.drawString(s, sx, sy);
    q.dispose();
  }

  /** The terrain tile shown beside the hover card's terrain table (Mark, 4 Nov 2026), or null for open ground. */
  BufferedImage hoverTile(Hex h) {
    Game gm = g(); if (gm == null || h == null || !(ViewOptions.on(Opt.TOOLTIPS) || ViewOptions.unitSummary)) return null;
    Terrain t = gm.board.tile(h);
    String f = tileFor(t);
    if (f == null && watery(t)) f = t == Terrain.FORD ? "tile_RiverFord.png" : t == Terrain.BRIDGE ? "tile_RiverBridge.png" : "tile_River.png";
    if (gm.board.hasFieldWorks(h)) {   // GMT's Field Works tile over the hex's own, along its fortified sides as on the board (Mark, 18 Dec 2026)
      java.awt.image.BufferedImage base = f == null ? null : Art.get(f);
      int w = 325, ht = 375;
      java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w, ht, java.awt.image.BufferedImage.TYPE_INT_ARGB);
      Graphics2D g2 = im.createGraphics();
      g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      if (base != null) g2.drawImage(base, 0, 0, w, ht, null);
      java.util.List<Point2D> to = new ArrayList<>(); for (Hex n : gm.board.fieldWorks(h)) to.add(centre(n));
      Point2D c = centre(h), mid = new Point2D.Double(w / 2.0, ht / 2.0);
      boolean drawn = fieldWorksTile(g2, mid, ht / 2.0, fwSides(c, to), base == null && !watery(t));
      g2.dispose();
      if (drawn) return im;
    }
    return f == null ? null : Art.get(f);
  }
  /** The terrain tile for an objective's icon in the side bars: the hex's own tile (open ground: none). */
  BufferedImage objectiveTile(Hex h) { Game gm = g(); if (gm == null || h == null) return null; String f = tileFor(gm.board.tile(h)); return f == null ? null : Art.get(f); }
  /** The name of the town or natural feature at a hex (shown under the terrain tile), or null. */
  /** The hexes of an objective pointed at on a side's bar (Czarnowo, 17 Nov 2026, [t8.4.343]: "Red for opponent owned,
   *  blue for own side owned, yellow for indeterminate"), by the bar's side; empty when none. */
  final Map<Hex, Color> objLit = new LinkedHashMap<>();
  void lightObjective(List<Hex> hexes, Side own) {
    Map<Hex, Color> m = new LinkedHashMap<>();
    Game gm = g();
    if (hexes != null && gm != null) for (Hex h : hexes) {
      Piece u = gm.unitAt(h);
      m.put(h, u == null ? new Color(240, 200, 40) : u.side == own ? new Color(40, 110, 235) : new Color(225, 45, 45));
    }
    if (!m.equals(objLit)) { objLit.clear(); objLit.putAll(m); repaint(); }
  }
  /** The infantry a section button of a lifted Force March card would march, pointed at (Mark, 28 Dec 2026: the section
   *  chosen on the card itself, with its count): their hexes in gold; empty when none. Only while the game stands as it did
   *  when pointed at: a prompt button pressed goes without the pointer ever leaving it, and the hexes stayed lit (#229). */
  final Set<Hex> marchLit = new LinkedHashSet<>();
  private int marchAt = -1;
  boolean marchShown() { Game gm = g(); return !marchLit.isEmpty() && gm != null && gm.historySize() == marchAt; }
  void lightMarch(Collection<Hex> hexes) {
    Set<Hex> m = hexes == null ? Collections.<Hex>emptySet() : new LinkedHashSet<>(hexes);
    int at = g() == null ? -1 : g().historySize();
    if (!m.equals(marchLit) || at != marchAt) { marchLit.clear(); marchLit.addAll(m); marchAt = at; repaint(); }
  }
  /** An objective hex's short name (the Banner track and the board edge): the place (Czarnowo), else its field works,
   *  else its terrain (Bridge). Mark, 17 Nov 2026: enough to tell the objectives apart, short enough for the slot. */
  String objectiveName(Hex h) {
    String place = hoverPlace(h);
    if (place != null && !place.isEmpty()) return place;
    Game gm = g(); if (gm == null || h == null) return String.valueOf(h);
    if (gm.board.hasFieldWorks(h)) return I18n.t("ui.aid.fieldWorks");
    return I18n.text().raw("terrain." + ccnue.engine.Text.tileKey(gm, h, gm.board.tile(h)));
  }
  String hoverPlace(Hex h) {
    Game gm = g(); if (gm == null || h == null) return null;
    String n = gm.board.label(h);
    if (n == null || n.isEmpty() || n.startsWith("British Objective") || n.startsWith("French Objective") || EXIT_LABEL.matcher(n).matches()) n = gm.board.feature(h);
    return n == null || n.isEmpty() ? null : I18n.text().scenarioText(gm, "label." + h, n);
  }
  /** Several pictures of the same terrain (tile_Hill.png, tile_Hill_2.png ...: Mark, 10 Nov 2026, the printed tiles).
   *  On each battlefield the hexes of a terrain take them in turn, row by row, so every picture is used before any
   *  repeats (Mark: "prefer one that you haven't used yet, and cycle around"); a battlefield always looks the same. */
  static final Map<String, Integer> VARIANTS = new HashMap<>();
  static int variants(String base) {
    return VARIANTS.computeIfAbsent(base, k -> { int c = 1; while (Art.get(k.replace(".png", "_" + (c + 1) + ".png")) != null) c++; return c; });
  }
  final Map<Board, Map<String, String>> tilePick = new WeakHashMap<>();
  /** A number fixed by the battlefield's terrain (the same battlefield, the same pictures every time). */
  static int layoutSeed(Board b) { int seed = 17; for (Hex x : b.allHexes()) seed = seed * 31 + b.tile(x).ordinal() * 7 + x.c; return seed; }
  String variant(String base, Hex h) {
    if (base == null) return null;
    int n = variants(base); if (n <= 1) return base;
    Game gm = g(); Board b = gm.board;
    Map<String, String> pick = tilePick.computeIfAbsent(b, k -> new HashMap<>());
    // Mark, 10 Nov 2026: a fresh shuffle each new game (both players, saves and logs alike: from the game's own start
    // seed, the first action recorded); the scenario preview, with no game yet, from the battlefield itself
    String first = gm.firstAction();
    if (!first.equals(pick.get("#start"))) { pick.clear(); pick.put("#start", first); }
    String key = base + "@" + h;
    String v = pick.get(key);
    if (v != null) return v;
    long seed = (long) layoutSeed(b) * 31 + first.hashCode();
    Map<String, Integer> next = new HashMap<>();
    for (Hex x : b.allHexes()) {
      String t = tileFor(b.tile(x)); if (t == null && watery(b.tile(x))) t = "tile_River.png";   // the river straights: the only water with several
      if (t == null || !t.equals(base)) continue;
      int i = next.merge(t, 1, Integer::sum) - 1, round = i / n;
      List<Integer> order = new ArrayList<>(); for (int q = 0; q < n; q++) order.add(q);
      Collections.shuffle(order, new Random((seed * 31 + base.hashCode()) * 1009 + round));
      int j = order.get(i % n);
      pick.put(base + "@" + x, j == 0 ? base : base.replace(".png", "_" + (j + 1) + ".png"));
    }
    v = pick.get(key); if (v == null) { v = base; pick.put(key, v); }
    return v;
  }
  /** A frozen lake (Eylau playtest, 11 Nov 2026: "Frozen Lake graphic? Please."): the lake tile in ice colours with a light
   *  crackle, made from the Lake tile by tools/make_frozen_lake.py; the standard lake tile when that art is missing. The
   *  hover card, the Battle notes and the tour still name it Frozen Lake. */
  static String frozenLake() { return Art.get("tile_LakeFrozen.png") != null ? "tile_LakeFrozen.png" : "tile_Lake.png"; }
  static String tileFor(Terrain t) {
    switch (t) {
      case FOREST: return "tile_Forest.png"; case HILL: return "tile_Hill.png"; case RUGGED_HILL: return "tile_HillRugged.png";
      case TOWN: return "tile_Town.png"; case WINDMILL: return "tile_TownWindmill.png"; case SAND_QUARRY: return "tile_SandQuarry.png";
      case MARSH: return "tile_Marsh.png"; case CHURCH: return "tile_Church.png";
      case ORCHARD: return "tile_Orchard.png"; case WALLED_FARM: return "tile_WalledFarm.png";
      case CASTLE: return Art.get("tile_Castle.png") != null ? "tile_Castle.png" : "tile_Church.png";   // (made by tools/make_castle_tile.py)
      case WALLED_GARDEN: return "tile_WalledGarden.png"; case LAKE: return "tile_Lake.png"; case FROZEN_LAKE: return frozenLake(); default: return null;
    }
  }

  static boolean watery(Terrain t) { return t == Terrain.RIVER || t == Terrain.FORDABLE_RIVER || t == Terrain.BRIDGE || t == Terrain.FORD; }
  /** Screen direction (0 = E, 1 = NE, 2 = NW, 3 = W, 4 = SW, 5 = SE) from one hex centre to another. */
  static int sideTo(Point2D p, Point2D q) {
    double a = Math.toDegrees(Math.atan2(-(q.getY() - p.getY()), q.getX() - p.getX()));
    return (int) Math.floorMod(Math.round(a / 60.0), 6);
  }
  static final int[][] NB = { {2, 0}, {1, -1}, {-1, -1}, {-2, 0}, {-1, 1}, {1, 1} };

  /**
   * GMT's Field Works tile on the hex centred at p (radius r, corner to centre), its earthwork along each side d (0 = E,
   * counter-clockwise) where sides[d] (Mark, 18 Dec 2026: "field works do not show the actual GMT tiles, I've asked for
   * this to be remedied so many times"): the earthwork cut from GMT's printed tile (tools/make_fieldworks_art.py), each
   * side's two halves joined to a fortified neighbour or ending the run as the tile ends it, so 2-, 3- and 4-sided works
   * look as GMT's own tiles. With ground, first the Field Works tile's green (the hex has no other tile: Clear). False when
   * the art is missing (the caller draws its own stand-in).
   */
  static boolean fieldWorksTile(Graphics2D g, Point2D p, double r, boolean[] sides, boolean ground) {
    java.awt.image.BufferedImage jcw = Art.get("fw_join_cw.png"), jccw = Art.get("fw_join_ccw.png"), ccw0 = Art.get("fw_cap_cw.png"), cccw = Art.get("fw_cap_ccw.png");
    if (jcw == null || jccw == null || ccw0 == null || cccw == null) return false;
    double w = Math.sqrt(3) * r, h = 2 * r, x = p.getX() - w / 2, y = p.getY() - h / 2;
    Graphics2D q = (Graphics2D) g.create();
    q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    java.awt.image.BufferedImage gr = ground ? Art.get("tile_FieldWorksClear.png") : null;
    if (gr != null) q.drawImage(gr, (int) Math.round(x), (int) Math.round(y), (int) Math.round(w), (int) Math.round(h), null);
    for (int d = 0; d < 6; d++) {
      if (!sides[d]) continue;
      Graphics2D t = (Graphics2D) q.create();
      t.rotate(-Math.toRadians(60 * (d - 5)), p.getX(), p.getY());   // the art is the SE side (5); turned counter-clockwise to d
      java.awt.geom.AffineTransform at = new java.awt.geom.AffineTransform(); at.translate(x, y);
      for (java.awt.image.BufferedImage im : new java.awt.image.BufferedImage[] { sides[(d + 5) % 6] ? jcw : ccw0, sides[(d + 1) % 6] ? jccw : cccw }) {
        java.awt.geom.AffineTransform a = new java.awt.geom.AffineTransform(at); a.scale(w / im.getWidth(), h / im.getHeight());
        t.drawImage(im, a, null);
      }
      t.dispose();
    }
    q.dispose();
    return true;
  }
  /** The fortified sides of a hex, by screen direction (0 = E, counter-clockwise), from each side's neighbour's centre. */
  static boolean[] fwSides(Point2D p, java.util.Collection<Point2D> towards) {
    boolean[] s = new boolean[6];
    for (Point2D q : towards) { double a = Math.toDegrees(Math.atan2(-(q.getY() - p.getY()), q.getX() - p.getX())); s[(int) Math.floorMod(Math.round(a / 60.0), 6)] = true; }
    return s;
  }
  /** Official river tiles, rotated to each hex's connections; river ends bend off the battlefield edge. */
  /** Field works: an earthwork bank along each fortified hexside, inside the hex. */
  void paintFieldWorks(Graphics2D g) {
    Board b = g().board;
    for (Hex h : b.allHexes()) {
      if (!b.hasFieldWorks(h)) continue;
      Point2D p = centre(h);
      // GMT's own Field Works tile: its green on Clear, its earthwork over any other tile (Mark, 18 Dec 2026)
      java.util.List<Point2D> to = new ArrayList<>(); for (Hex n : b.fieldWorks(h)) to.add(centre(n));
      if (fieldWorksTile(g, p, R, fwSides(p, to), tileFor(b.tile(h)) == null && !watery(b.tile(h)))) continue;
      for (Hex n : b.fieldWorks(h)) {
        int k = sideTo(p, centre(n));
        // the hexside facing direction k (0 = E ...): its two corners are at angles 60k-30 and 60k+30 (screen y down)
        double a1 = Math.toRadians(-60 * k - 30), a2 = Math.toRadians(-60 * k + 30), rr = R - 9;
        Point2D c1 = new Point2D.Double(p.getX() + rr * Math.cos(a1), p.getY() + rr * Math.sin(a1)), c2 = new Point2D.Double(p.getX() + rr * Math.cos(a2), p.getY() + rr * Math.sin(a2));
        g.setStroke(new BasicStroke(11f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(92, 64, 34, 230)); g.draw(new Line2D.Double(c1, c2));
        g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(176, 134, 82)); g.draw(new Line2D.Double(c1, c2));
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 3, 4 }, 0)); g.setColor(new Color(60, 40, 20)); g.draw(new Line2D.Double(c1, c2));
      }
    }
  }

  void paintRivers(Graphics2D g) { for (Hex h : g().board.allHexes()) paintRiverHex(g, h, 1.0); }
  /** A watercourse hex's tile, drawn larger than its hex when grow &gt; 1 (a tour step's fords flashing, Mark, 10 Nov 2026). */
  void paintRiverHex(Graphics2D g, Hex h, double grow) {
    Object[] rt = riverTile(h);
    if (rt == null) return;
    String tile = (String) rt[0]; int rot = (Integer) rt[1];
    Point2D p = centre(h);
    BufferedImage im = tile == null ? null : Art.get(variant(tile, h));   // the straights: three pictures in turn
    Path2D hp = hexPath(p, R * grow);
    if (im == null) { g.setColor(new Color(0x2f6688)); g.fill(hexPath(p, R * 0.45 * grow)); return; }
    Graphics2D g2 = (Graphics2D) g.create();
    g2.clip(hp);
    g2.rotate(-rot * Math.PI / 3, p.getX(), p.getY());
    double r = R * grow;
    g2.drawImage(im, (int) Math.round(p.getX() - SQ3 / 2 * r), (int) Math.round(p.getY() - r), (int) Math.round(SQ3 * r) + 1, (int) (2 * r) + 1, null);
    g2.dispose();
  }
  /**
   * The exits of a watercourse tile's art at no turn, in screen directions (0 = E, counter-clockwise): the straights,
   * fords and bridges W-E; the bends and the bend ford NW-E; the bend bridge W-SE (its art is drawn the other way round);
   * the Y with its branch NE, the right Y with its branch NW; the fork NW, SW and E; the end E. Null for a name not known.
   */
  static int[] tileExits(String tile) {
    if (tile == null) return null;
    switch (tile.replace(".png", "")) {
      case "tile_River": case "tile_RiverBridge": case "tile_RiverFord": return new int[] { 0, 3 };
      case "tile_RiverBend": case "tile_RiverBendFord": return new int[] { 0, 2 };
      case "tile_RiverBendBridge": return new int[] { 3, 5 };
      case "tile_RiverY": return new int[] { 0, 1, 3 };
      case "tile_RiverYRight": return new int[] { 0, 2, 3 };
      case "tile_RiverFork": return new int[] { 0, 2, 4 };
      case "tile_RiverEnd": return new int[] { 0 };
      default: return null;
    }
  }
  /** The exits of the tile drawn in a hex (screen directions), or null. */
  int[] riverExits(Hex h) {
    Object[] rt = riverTile(h); if (rt == null) return null;
    int[] base = tileExits((String) rt[0]); if (base == null) return null;
    int[] o = new int[base.length]; for (int i = 0; i < o.length; i++) o[i] = Math.floorMod(base[i] + (Integer) rt[1], 6);
    return o;
  }
  /**
   * The watercourse tile for a hex and its turn in sixths counter-clockwise ({tile, rot}), or null for a hex with no
   * water: the published setup's own tile, else the one whose exits meet the watercourse hexes beside it (a river that
   * ends at the battlefield's edge leaves by it).
   */
  Object[] riverTile(Hex h) {
    Board b = g().board;
    Terrain t = b.tile(h);
    if (!watery(t)) return null;
    String[] ex = g().scenario.riverTiles.get(h);
    if (ex != null) return new Object[] { ex[0], Integer.parseInt(ex[1]) + (flipped ? 3 : 0) };   // the published setup's own tile and turn (half a turn more when the battlefield is turned)
    Point2D p = centre(h);
    List<Integer> sides = new ArrayList<>();
    List<Integer> offBoard = new ArrayList<>();
    for (int[] d : NB) {
      int nx = h.x() + d[0], nr = h.r + d[1];
      Hex n = Board.fromX(nx, nr);
      int k = sideTo(p, centre(n));
      if (!b.onBoard(n) || n.x() != nx) offBoard.add(k);
      else if (watery(b.tile(n))) sides.add(k);
    }
    if (sides.size() == 1 && !offBoard.isEmpty()) { // the river leaves the battlefield here
      int s0 = sides.get(0), best = -1, score = -1;
      for (int k : offBoard) { int d = Math.floorMod(k - s0, 6); d = Math.min(d, 6 - d); int sc = d == 2 ? 3 : d == 3 ? 2 : 1; if (sc > score) { score = sc; best = k; } }
      sides.add(best);
    }
    boolean bridge = t == Terrain.BRIDGE, ford = t == Terrain.FORD;
    String want = sides.size() == 2 && Math.floorMod(sides.get(1) - sides.get(0), 6) % 3 == 0
        ? (bridge ? "tile_RiverBridge.png" : ford ? "tile_RiverFord.png" : "tile_River.png")
        : sides.size() == 2 ? (bridge ? "tile_RiverBendBridge.png" : ford ? "tile_RiverBendFord.png" : "tile_RiverBend.png")
        : sides.size() == 1 ? "tile_RiverEnd.png" : null;
    String[] tiles = want != null ? new String[] { want } : new String[] { "tile_RiverY.png", "tile_RiverYRight.png", "tile_RiverFork.png" };
    Set<Integer> need = new HashSet<>(sides);
    for (String tile : tiles) {   // the tile and turn whose exits are the watercourse's
      int[] base = tileExits(tile);
      for (int r = 0; r < 6; r++) {
        Set<Integer> got = new HashSet<>(); for (int e : base) got.add(Math.floorMod(e + r, 6));
        if (got.equals(need)) return new Object[] { tile, r };
      }
    }
    return new Object[] { sides.isEmpty() ? "tile_RiverEnd.png" : null, 0 };
  }

  Color sideColor(Side s) {
    Game gm = g();
    if (gm == null) return s == Side.BOTTOM ? new Color(0x1d3f8a) : new Color(0x8a1d1d);   // no game open (window closing)
    return nationColor(gm.scenario.sideNation.get(s));
  }

  /** The hexes of the log line under the pointer (BGA style: hover a line, see where it happened). */
  List<Hex> logHexes = Collections.emptyList();
  /** A tour step shows its lit hexes alone only before the first card is played: once the game is under way the units'
   *  states (ordered, moved, done) are drawn on this screen too, while its player is still reading the tour (Mark, MD15
   *  vs Richard, 1 Dec 2026, [t1.2.5]: "Are auto-orders shown to all players? Other player could not see ordered units"). */
  boolean tourHidesStates() { Game gm = g(); return gm == null || gm.historySize() <= 1; }
  void paintHighlights(Graphics2D g) {
    for (int i = 0; i < logHexes.size(); i++) {   // the first named piece's hex in blue, the others in orange
      Path2D hp = hexPath(centre(logHexes.get(i)), R - 4);
      Color k = i == 0 ? new Color(40, 120, 230) : new Color(235, 130, 20);
      g.setColor(new Color(k.getRed(), k.getGreen(), k.getBlue(), 70)); fillOrRing(g, logHexes.get(i), hp);
      g.setColor(k); g.setStroke(new BasicStroke(6f)); g.draw(hp);
    }
    for (Map.Entry<Hex, Color> e : objLit.entrySet()) {   // an objective pointed at on a side's bar
      Path2D hp = hexPath(centre(e.getKey()), R - 3); Color k = e.getValue();
      g.setColor(new Color(k.getRed(), k.getGreen(), k.getBlue(), 80)); fillOrRing(g, e.getKey(), hp); g.setColor(k); g.setStroke(new BasicStroke(5f)); g.draw(hp);
    }
    if (marchShown()) for (Hex h : marchLit) {   // the infantry a Force March section button would march
      Path2D hp = hexPath(centre(h), R - 3); Color k = new Color(212, 175, 55);
      g.setColor(new Color(k.getRed(), k.getGreen(), k.getBlue(), 90)); fillOrRing(g, h, hp); g.setColor(k); g.setStroke(new BasicStroke(5f)); g.draw(hp);
    }
    List<Hex> tour = panel == null ? Collections.emptyList() : panel.tourHexes();
    if (!tour.isEmpty()) {
      String spec = panel.tourSpec();
      if (Tour.twoPhase(spec)) { paintTourWater(g, tour, spec, panel.tourPhases.phase(), panel.tourPhases.pulse()); if (!tourHidesStates()) paintUnitStates(g); return; }
      // a tour lights what a step is about by outlining it in medium blue, over the pieces (paintTourOutlines); the hexes
      // are lit here only for objectives and in a lesson, also in medium blue (Mark, 22 Nov 2026: "in all places where
      // hexes or blocks are highlighted for a tour or tutorial - use medium blue"; core TourHighlight)
      if (!panel.inLesson() && !Tour.objectiveStep(spec)) { if (!tourHidesStates()) paintUnitStates(g); return; }
      for (Hex h : tour) {
        Path2D hp = hexPath(centre(h), R - 3);
        Color k = GamePanel.tourColor(g(), spec, h);   // watercourses by kind and sections by section (each with its legend); the rest blue
        if (k == null && hasMarker(h)) k = ccue.ui.TourHighlight.BLUE;   // an objective's banner in the hex: a ring, not a fill (below)
        if (k == null) { ccue.ui.TourHighlight.light(g, hp); continue; }
        g.setColor(new Color(k.getRed(), k.getGreen(), k.getBlue(), 110)); fillOrRing(g, h, hp);
        g.setColor(k); g.setStroke(new BasicStroke(5f)); g.draw(hp);
      }
      // a lesson's lit hexes sit under the units' states (Mark, 13 Nov 2026: units ordered earlier keep their blue outline
      // while a later step lights something else); a tour shows its lit hexes alone, before the game is under way
      if (!panel.inLesson()) { if (!tourHidesStates()) paintUnitStates(g); return; }
    }
    if (onObjIcon && hover != null) for (Hex x : objectiveGroup(g(), hover)) {   // the whole objective group under a pointed-at marker
      Path2D hp = hexPath(centre(x), R - 3);
      g.setColor(new Color(255, 215, 60, 90)); fillOrRing(g, x, hp); g.setColor(new Color(255, 200, 30)); g.setStroke(new BasicStroke(4f)); g.draw(hp);
    }
    // the units' states (Mark, 11 Nov 2026): one outline per hex, with an inner glow (paintUnitStates), over the hexes lit
    // for a choice so that a target's dotted red is not lost in the red of the targets offered
    Decision d = g().decision(); if (d == null) { paintUnitStates(g); return; }
    boolean mine = c.canAct(d.side);
    Color col = null;
    List<Hex> hs = new ArrayList<>();
    if (d.kind == Kind.MOVE && selected != null && mine) { hs.addAll(g().reachable(g().piece(selected)).keySet()); col = new Color(80, 200, 90, 110); }
    else if (d.kind == Kind.COMBAT && selected != null && mine) {
      Piece lead = g().piece(selected);
      for (Hex t : Combat.targets(g(), lead))   // with batteries chosen: only the targets they can all fire at together
        if (cacChosen.isEmpty() || pendingTarget != null || (Board.distance(lead.hex, t) < 2 ? lead.arm() == Arm.ARTILLERY || Combat.combinedArmsCandidates(g(), lead, t).containsAll(cacChosen) : Combat.isGrandBattery(g(), lead, t, new ArrayList<>(cacChosen)))) hs.add(t);
      col = new Color(230, 60, 40, 120);
    }
    else if (d.kind == Kind.IGNORE_FLAGS && mine && !flagEnds().isEmpty()) { hs.addAll(flagEnds().keySet()); col = new Color(255, 160, 40, 130); }
    else if (d.kind == Kind.SELECT_HEX && mine && arrivalPicked(g()) != null) { hs.addAll(g().arrivalHexes((Integer) arrivalPicked(g())[0])); col = new Color(80, 200, 90, 110); }
    else if (!d.hexes.isEmpty()) { hs.addAll(d.hexes); col = d.kind == Kind.RETREAT || d.kind == Kind.LEADER_RETREAT || d.kind == Kind.IGNORE_FLAGS ? new Color(255, 160, 40, 130) : d.kind == Kind.BONUS_ATTACK ? new Color(230, 60, 40, 120) : new Color(80, 200, 90, 110); }
    Map<Hex, Object[]> ends = d.kind == Kind.IGNORE_FLAGS && mine ? flagEnds() : Collections.emptyMap();
    if (col != null) for (Hex h : hs) {
      if (h.equals(pendingTarget)) continue;   // the chosen target: its dotted red outline alone
      Path2D hp = hexPath(centre(h), R - 3);
      Object[] end = ends.get(h);
      if (end != null && Boolean.TRUE.equals(end[2])) {   // Stay: the unit's own hex, dashed green
        g.setColor(new Color(60, 170, 80, 230)); g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 10, 7 }, 0)); g.draw(hexPath(centre(h), R - 5));
        continue;
      }
      g.setColor(col); fillOrRing(g, h, hp);
      g.setColor(col.darker()); g.setStroke(new BasicStroke(3f)); g.draw(hp);
    }
    if (d.kind == Kind.MOVE && selected != null && mine && ViewOptions.on(Opt.MOVE_SIGNS)) paintMoveSigns(g, g().piece(selected));
    paintUnitStates(g);
    paintForcedNotice(g);   // the retreat labels (flag ends) are drawn above the pieces: paintFlagEndsTop
    // the pointed-at hex (Mark, 10 Nov 2026: not on open ground; 16 Nov 2026, Friedland [t6.2.41]: not terrain alone, only
    // a hex with a piece or a Victory Banner objective, and no objective once an attack is being set up)
    if (hover != null) {
      boolean pieceThere = g().unitAt(hover) != null || g().leaderAt(hover) != null;
      boolean attacking = d.kind == Kind.COMBAT && (selected != null || pendingTarget != null);
      boolean objective = !attacking && !objectiveGroup(g(), hover).isEmpty();
      if (pieceThere || objective) { g.setColor(new Color(255, 255, 255, 120)); g.setStroke(new BasicStroke(3f)); g.draw(hexPath(centre(hover), R - 2)); }
    }
    paintMovedFrom(g);
    if (pendingTarget != null && selected != null) for (Integer id : supportCandidatesNow(g(), g().piece(selected), pendingTarget)) {
      // partners that could join and have not: a white dashed ring (an offer, not a state); once chosen they are a
      // Combined Arms partner or inside the Grand Battery's outline (paintUnitStates)
      if (cacChosen.contains(id)) continue;
      Piece q = g().piece(id);
      g.setColor(new Color(255, 255, 255, 200)); g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 8, 6 }, 0));
      g.draw(hexPath(centre(q.hex), R - 6));
    }
  }

  // ---------------------------------------------------------------- unit states on the board (Mark, 11 Nov 2026)
  /**
   * What each hex's outline says about the piece(s) in it, after Memoir '44 on Board Game Arena: one state per hex, the
   * first that applies in this order (the enum's order is the priority). Each is an outline in the state's colour with
   * the colour fading a short way into the hex (an inner glow); the units themselves are never tinted.
   */
  enum UnitState {
    /** Attacking now (the battle being fought, or selected to attack): solid yellow. */
    ATTACKING,
    /** The target of the attack being set up or fought: dotted red. */
    TARGET,
    /** A Combined Arms partner in the attack: dashed yellow. (A Grand Battery is one solid yellow outline round all its
     *  batteries' hexes instead: {@link #paintGroupState}.) */
    PARTNER,
    /** Combat phase: ordered, has not moved, may still battle: mid-blue, as ORDERED. */
    CAN_BATTLE,
    /** Combat phase: ordered, has moved, may still battle (moving can cost dice): light blue, as MOVED. */
    CAN_BATTLE_MOVED,
    /** Ordered and moved, with something left to do: light blue. */
    MOVED,
    /** Ordered, not yet moved: mid-blue (dashed on a march). */
    ORDERED,
    /** Finished for the turn (doneShown): grey. */
    DONE
  }
  /** The states' colours, each defined once (Mark, 11 Nov 2026). Chosen to read on every tile (grass, snow, hills, towns,
   *  rivers) with a thin dark keyline inside the colour, and apart for colour-blind players: the blues against the
   *  ambers, the ambers and the yellow apart in lightness as well as hue, the target red also dotted. */
  static final Color ATTACK_YELLOW = ccue.ui.UnitStates.ATTACK_YELLOW;   // #FFDD00 attacking; Combined Arms partners; a Grand Battery
  static final Color TARGET_RED = ccue.ui.UnitStates.TARGET_RED;         // #E21E1E the target, dotted
  static final Color MOVED_BLUE = ccue.ui.UnitStates.MOVED_BLUE;         // #80CCFF ordered and moved
  static final Color DONE_GREY = ccue.ui.UnitStates.DONE_GREY;           // #86888E finished for the turn
  // ORDER_BLUE (#1C6CDC, ordered, not yet moved) is defined above
  /** Core's state of the same name (core ccue.ui.UnitStates, v0.129.0: colours, widths, dashes and the outline). */
  static ccue.ui.UnitStates.State core(UnitState s) { return ccue.ui.UnitStates.State.valueOf(s.name()); }
  // after the movement phase a unit that may still battle keeps its blue; only the unit attacking turns yellow
  // (Mark, 20 Nov 2026: "pieces still able to battle should retain blue highlighting - only go to dark yellow when
  // actually attacking"; core standard "Unit states as outlines")
  static Color stateColour(UnitState s) { return ccue.ui.UnitStates.colour(core(s)); }
  static final double GLOW_DEPTH = ccue.ui.UnitStates.GLOW_DEPTH, GLOW_ALPHA = ccue.ui.UnitStates.GLOW_ALPHA, GLOW_ALPHA_DONE = ccue.ui.UnitStates.GLOW_ALPHA_DONE;
  /** The outline's width (board units, inside the hex) for a state; selected: a little heavier. */
  static float stateWidth(UnitState s, boolean sel) { return ccue.ui.UnitStates.width(core(s), sel); }
  /** The outline's dashes: dotted for a target, dashed for a partner or a march, solid otherwise (null). */
  static float[] stateDash(UnitState s, boolean march) { return ccue.ui.UnitStates.dash(core(s), march); }

  /**
   * A piece's own state from the board alone (no selection): DONE (doneShown, with Q32 and Q33), CAN_BATTLE or
   * CAN_BATTLE_MOVED for an ordered unit in the combat phase, MOVED or ORDERED for an ordered piece otherwise; null for a
   * piece not ordered (and not done). Artillery Reposition (Q33): a unit offered it, or taking its extra move, is blue.
   */
  static UnitState pieceState(Game gm, Piece p, Set<Integer> dflt) {
    if (gm == null || p == null || p.gone || p.hex == null) return null;
    if (doneShown(gm, p, dflt)) return UnitState.DONE;
    // Short Supply: the unit sent to its baseline is marked while its hex is chosen (Mark, 3 Dec 2026, MD15 47b83f)
    if (Integer.valueOf(p.id).equals(gm.shortSupplyPiece()) && gm.decision() != null && gm.decision().kind == Kind.SELECT_HEX && gm.decision().msg != null && "prompt.shortSupplyHex".equals(gm.decision().msg.key)) return UnitState.TARGET;
    if (!p.ordered) return null;
    boolean moved = p.moved > 0;
    if (repositionNow(gm, p)) return moved ? UnitState.MOVED : UnitState.ORDERED;
    if (gm.phase() == Game.Phase.COMBAT) {
      if (p.isLeader()) return null;   // a Leader goes with his unit in combat (alone, he is done)
      return moved ? UnitState.CAN_BATTLE_MOVED : UnitState.CAN_BATTLE;
    }
    return moved ? UnitState.MOVED : UnitState.ORDERED;
  }
  /** On this board: with the panel's default-action Leaders. */
  UnitState pieceState(Piece p) { return pieceState(g(), p, panel == null ? null : panel.defaultLeaderCandidates()); }
  static UnitState first(UnitState a, UnitState b) { return a == null ? b : b == null ? a : a.ordinal() <= b.ordinal() ? a : b; }

  /**
   * Each hex's state as drawn now: the pieces' own states, then the attack's (the attacker, its target, its partners).
   * The hexes of a Grand Battery (the firing battery and the batteries chosen with it) are left out and added to
   * battery: they get one outline round them all.
   */
  Map<Hex, UnitState> hexStates(List<Hex> battery) {
    Game gm = g(); Decision d = gm.decision();
    Map<Hex, UnitState> m = new HashMap<>();
    for (Piece p : gm.pieces()) {
      // a Leader ordered on his own to detach (Rolica playtest, 12 Nov 2026, [t7.2.130]: "clicking on the leader alone
      // orders the unit as well"): the hex is not outlined, since his unit is not ordered; his own cue marks him
      if (p.isLeader() && p.ordered && p.detachOrdered && p.hex != null) { Piece u = gm.unitAt(p.hex); if (u != null && u.side == p.side && !u.ordered) continue; }
      UnitState s = pieceState(p); if (s != null) m.merge(p.hex, s, BoardCanvas::first);
    }
    Integer att = null; Hex tgt = null; List<Integer> partners = new ArrayList<>(); boolean ranged = false;
    Object[] bs = gm.battleInProgress();
    if (bs != null) {   // the attacker stays marked until its battle is over (playtest 3 Nov 2026): battle back, retreats, Take Ground
      att = (Integer) bs[0]; tgt = (Hex) bs[1];
      if (bs.length > 3) { @SuppressWarnings("unchecked") List<Integer> ps = (List<Integer>) bs[2]; partners.addAll(ps); ranged = (Boolean) bs[3]; }
    } else if (d != null && (d.kind == Kind.COMBAT || d.kind == Kind.BONUS_ATTACK)) {   // the attack being set up
      if (d.kind == Kind.COMBAT && selected != null) att = selected;
      tgt = pendingTarget;
      partners.addAll(cacChosen);
      Piece a = att == null ? null : gm.piece(att);
      ranged = a != null && a.hex != null && (tgt == null ? a.arm() == Arm.ARTILLERY : Board.distance(a.hex, tgt) > 1);
    }
    Piece ap = att == null ? null : gm.piece(att);
    if (ap != null && (ap.gone || ap.hex == null)) ap = null;
    List<Piece> ps = new ArrayList<>();
    for (Integer id : partners) { Piece q = gm.piece(id); if (q != null && !q.gone && q.hex != null) ps.add(q); }
    if (ranged && ap != null && !ps.isEmpty()) {   // a Grand Battery: one outline round all its hexes
      battery.add(ap.hex); for (Piece q : ps) battery.add(q.hex);
      for (Hex h : battery) m.remove(h);
    } else {
      for (Piece q : ps) m.put(q.hex, UnitState.PARTNER);
      if (ap != null) m.put(ap.hex, UnitState.ATTACKING);
    }
    if (tgt != null && !battery.contains(tgt)) m.put(tgt, UnitState.TARGET);
    heldStates(gm, m, battery);
    return m;
  }

  // ---------------------------------------------------------------- the attack's outlines stay until it has been shown
  /** The step's attack as the board showed it when its dice were thrown (attacker, target, Combined Arms partners or the
   *  Grand Battery), held while its dice, hits, falling blocks and moves are shown (Mark, 25 Nov 2026: never "a unit
   *  highlight going grey before the combat has completely finished - including animations"; core standard "The board
   *  never runs ahead of the game"). {Map<Hex, UnitState>, battery hexes, attacker id, target id}, or null. */
  private Object[] combatHold; private int combatHoldStep = -1; private long combatHoldSince;
  /** The outlines as last drawn (taken for the hold when an attack's dice are thrown). */
  private Map<Hex, UnitState> lastStates = Collections.emptyMap(); private List<Hex> lastBattery = Collections.emptyList();
  final javax.swing.Timer holdTimer = new javax.swing.Timer(200, e -> { Game gm = g(); if (gm == null || combatHeld(gm) == null) { ((javax.swing.Timer) e.getSource()).stop(); repaint(); } });
  /** The first attack among this step's new rolls: its outlines, held. */
  void holdCombat(Game gm, int from, int n) {
    for (int i = from; i < n; i++) {
      Combat.Roll r = gm.rolls.get(i);
      if (CombatAnim.of(gm, r, this::centre) == null) continue;
      try {
        Piece a = gm.piece(((Msg.P) r.title.args[0]).id), t = gm.piece(r.targetId);
        Hex ah = lastPos.containsKey(a.id) ? lastPos.get(a.id) : a.hex, th = r.at != null ? r.at : lastPos.containsKey(t.id) ? lastPos.get(t.id) : t.hex;
        if (ah == null || th == null) return;
        Map<Hex, UnitState> m = new HashMap<>();
        for (Map.Entry<Hex, UnitState> e : lastStates.entrySet()) if (e.getValue() == UnitState.PARTNER) m.put(e.getKey(), e.getValue());
        List<Hex> bat = lastBattery.contains(ah) ? new ArrayList<>(lastBattery) : new ArrayList<>();
        if (!bat.contains(ah)) m.put(ah, UnitState.ATTACKING);
        m.put(th, UnitState.TARGET);
        combatHold = new Object[] { m, bat, a.id, t.id }; combatHoldStep = gm.historySize(); combatHoldSince = Clock.now();
        if (!holdTimer.isRunning()) holdTimer.start();
      } catch (RuntimeException e) { combatHold = null; }
      return;
    }
  }
  /** The held attack while the board is still showing it, else null. */
  Object[] combatHeld(Game gm) {
    if (combatHold == null) return null;
    if (gm.historySize() < combatHoldStep || !busy() || Clock.now() - combatHoldSince > HOLD_MAX_MS) { combatHold = null; return null; }
    return combatHold;
  }
  @SuppressWarnings("unchecked")
  void heldStates(Game gm, Map<Hex, UnitState> m, List<Hex> battery) {
    Object[] hold = combatHeld(gm);
    if (hold == null) return;
    long now = Clock.now();
    Object[] ma = moving.get((Integer) hold[2]), mt = moving.get((Integer) hold[3]);
    Piece a = gm.piece((Integer) hold[2]), t = gm.piece((Integer) hold[3]);
    for (Map.Entry<Hex, UnitState> e : ((Map<Hex, UnitState>) hold[0]).entrySet()) {
      UnitState s = e.getValue();
      if (s == UnitState.ATTACKING && ma != null && now >= (Long) ma[1]) continue;   // it has moved off (a retire)
      if (s == UnitState.TARGET && mt != null && now >= (Long) mt[1]) continue;     // the target retreats: its own state from there
      if (battery.contains(e.getKey())) continue;
      m.put(e.getKey(), s);
    }
    if (a != null && a.hex != null && m.get(a.hex) == UnitState.DONE && !((Map<Hex, UnitState>) hold[0]).containsKey(a.hex) && (ma == null || now < (Long) ma[1])) m.remove(a.hex);
    if (t != null && t.hex != null && !((Map<Hex, UnitState>) hold[0]).containsKey(t.hex) && (mt == null || now < (Long) mt[1])) m.remove(t.hex);
    List<Hex> hb = (List<Hex>) hold[1];
    if (battery.isEmpty() && !hb.isEmpty()) { battery.addAll(hb); for (Hex h : hb) m.remove(h); }
  }

  /** The unit-state outlines: one per hex (hexStates), a Grand Battery as one group. */
  void paintUnitStates(Graphics2D g) {
    Game gm = g(); if (gm == null) return;
    List<Hex> battery = new ArrayList<>();
    Map<Hex, UnitState> m = hexStates(battery);
    if (combatHold == null) { lastStates = new HashMap<>(m); lastBattery = new ArrayList<>(battery); }
    Decision d = gm.decision();
    boolean moving = d != null && d.kind == Kind.MOVE;
    List<Map.Entry<Hex, UnitState>> es = new ArrayList<>(m.entrySet());
    es.sort((x, y) -> y.getValue().ordinal() - x.getValue().ordinal());   // the strongest drawn last
    for (Map.Entry<Hex, UnitState> e : es) {
      Hex h = e.getKey(); UnitState s = e.getValue();
      Piece u = gm.unitAt(h), l = gm.leaderAt(h);
      boolean sel = moving && selected != null && ((u != null && u.id == selected) || (l != null && l.id == selected));
      boolean march = (u != null && u.ordered && u.march) || (u == null && l != null && l.ordered && l.march);
      paintState(g, hexPath(centre(h), R - 2), s, sel, march);
    }
    if (!battery.isEmpty()) paintGroupState(g, battery);
  }

  /** One state's outline and inner glow on a shape (a hex, or a Grand Battery's group): core UnitStates.paint. */
  static void paintState(Graphics2D g0, Shape area, UnitState s, boolean sel, boolean march) { ccue.ui.UnitStates.paint(g0, area, core(s), sel, march, R); }
  /** Dots: the pattern spaced so the gaps stay open at the outline's width. */
  static float[] dash(float[] d, float w) { return d[0] < 1 ? new float[] { d[0], d[1] + w * 2 } : d; }

  /**
   * A Grand Battery (Mark, 11 Nov 2026: "outline the entire battery"): one solid yellow outline round the outer edge of
   * all its batteries' hexes, with the glow inside, not one per hex. Solid, as for the attacker: the battery attacks as
   * one; its shape (several hexes in one outline, no edges between them) tells it from a single attacker, and its being
   * solid tells it from a Combined Arms partner (dashed).
   */
  void paintGroupState(Graphics2D g, List<Hex> hexes) {
    // each hex set in as a single hex's outline is, and the gap between neighbouring hexes bridged by the quad between
    // their facing sides (Mark, 13 Nov 2026: "outline should follow the outline of the contiguous hexes"): the result is
    // the battery's outer edge, set in evenly, with no notch where two hexes meet
    double in = R - 2;
    Area inner = new Area();
    for (Hex h : hexes) inner.add(new Area(hexPath(centre(h), in)));
    for (int i = 0; i < hexes.size(); i++) for (int j = i + 1; j < hexes.size(); j++) {
      Hex a = hexes.get(i), b = hexes.get(j);
      if (Board.distance(a, b) != 1) continue;
      Point2D ca = centre(a), cb = centre(b), m = new Point2D.Double((ca.getX() + cb.getX()) / 2, (ca.getY() + cb.getY()) / 2);
      Point2D[] va = nearest2(ca, in, m), vb = nearest2(cb, in, m);
      // pair each of a's two corners with b's corner on the same side of the line between the centres
      if (va[0].distance(vb[0]) > va[0].distance(vb[1])) { Point2D t = vb[0]; vb[0] = vb[1]; vb[1] = t; }
      Path2D q = new Path2D.Double();
      q.moveTo(va[0].getX(), va[0].getY()); q.lineTo(va[1].getX(), va[1].getY()); q.lineTo(vb[1].getX(), vb[1].getY()); q.lineTo(vb[0].getX(), vb[0].getY()); q.closePath();
      inner.add(new Area(q));
    }
    paintState(g, inner, UnitState.ATTACKING, false, false);
  }
  /** The two corners of a hex (centre c, radius r) nearest a point (the middle of a side it shares). */
  Point2D[] nearest2(Point2D c, double r, Point2D m) {
    List<Point2D> v = new ArrayList<>();
    for (int i = 0; i < 6; i++) { double a = Math.toRadians(60 * i - 30); v.add(new Point2D.Double(c.getX() + r * Math.cos(a), c.getY() + r * Math.sin(a))); }
    v.sort(Comparator.comparingDouble(p -> p.distance(m)));
    return new Point2D[] { v.get(0), v.get(1) };
  }

  /**
   * A tour step about a watercourse and its exceptions, in two phases (Mark, 10 Nov 2026), the same in the game and in
   * the scenario chooser's preview ({@link TourPhases}). First the named watercourse lit in its kind's colour (its fords
   * and bridges too); then the exceptions in their own colour, their tiles flashing (three pulses: a gold halo, the tile
   * swollen), the watercourse staying lit (Mark: "retain the named watercourse in view").
   */
  /**
   * A tour step's units, Leaders or terrain hexes outlined in medium blue (core TourHighlight, the ordered units' blue) (Mark, 21 Nov 2026: "outline the
   * units or leader blocks or terrain hexes ... flash them if there's less than 2 adjacent to each other"): round the
   * blocks for a step about units or Leaders, round the hex for terrain; one with no lit neighbour pulses, so a lone
   * unit or hex is found at once. Objectives and lessons light their hexes in the same blue; watercourses keep their two phases.
   */
  void paintTourOutlines(Graphics2D g, Graphics2D gt) {
    if (panel == null || panel.inLesson()) { tourFlash.stop(); return; }
    List<Hex> tour = panel.tourHexes();
    String spec = tour.isEmpty() ? null : panel.tourSpec();
    if (!outlinedStep(spec)) { tourFlash.stop(); return; }
    int kind = Tour.pieceStep(spec);
    if (kind == 0 && panel.tourMode == Tour.LEADERS) kind = 2;   // the Leaders tour names each Leader's hex
    boolean any = outlineTour(g, gt, tour, spec, kind, tourPulse());
    if (any && ViewOptions.on(Opt.ANIMATION) && tourClock == null) tourFlash.start(); else tourFlash.stop();
  }
  /** A probe's blocks laid out as its preview draws them (nothing drawn), once, so a tour step can outline them. */
  void layoutPieces(boolean figures) {
    if (!pieceBoxes.isEmpty()) return;
    boolean was = ViewOptions.on(Opt.FIGURES);
    ViewOptions.setQuiet(Opt.FIGURES, figures);
    BufferedImage b = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB); Graphics2D g = b.createGraphics();
    try { paintPieces(g); } finally { g.dispose(); ViewOptions.setQuiet(Opt.FIGURES, was); }
  }
  /** A step outlined (paintTourOutlines), not lit: neither a watercourse's two phases nor objectives. */
  static boolean outlinedStep(String spec) { return spec != null && !Tour.twoPhase(spec) && !Tour.objectiveStep(spec); }
  /**
   * Draws a step's outlines at board scale (the game's board and the scenario chooser's preview): kind as
   * Tour.pieceStep, round the blocks drawn at the last paint (pieceBoxes), else round the hex. True if any is alone (so pulses).
   * Tilted, gt is in tilt units: a piece's outline stands round the standing piece (its hex's upright transform, as
   * paintPieces draws it), while a hex's lies on the board (g0); flat, gt is null.
   */
  boolean outlineTour(Graphics2D g0, Graphics2D gt, List<Hex> tour, String spec, int kind, double pulse) {
    Game gm = g(); if (gm == null) return false;
    Set<Hex> lit = new HashSet<>(tour);
    boolean any = false;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    for (Hex h : tour) {
      boolean alone = true;
      for (Hex n : gm.board.neighbours(h)) if (lit.contains(n)) { alone = false; break; }
      any |= alone;
      float a = alone ? (float) (0.25 + 0.75 * pulse) : 1f;
      List<Shape> shapes = new ArrayList<>();
      if (kind != 0) {
        Piece u = gm.unitAt(h), l = gm.leaderAt(h);
        Rectangle2D bu = u != null ? pieceBoxes.get(u.id) : null, bl = l != null ? pieceBoxes.get(l.id) : null;
        if ((kind & 1) != 0 && (bu != null || bl != null)) shapes.add(round(bu != null ? bu : bl));   // its unit (or a Leader on his own)
        if ((kind & 2) != 0 && bl != null && (shapes.isEmpty() || bu != null)) shapes.add(round(bl));
        if (shapes.size() == 2 && bu.intersects(bl)) { shapes.clear(); shapes.add(round(bu.createUnion(bl))); }
      }
      Color k = GamePanel.tourColor(gm, spec, h);
      Graphics2D gs = g;
      if (shapes.isEmpty()) shapes.add(hexPath(centre(h), R - 3));
      else if (gt != null) {
        gs = (Graphics2D) gt.create(); gs.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        gs.transform(tilt.upright(centre(h)));
      }
      for (Shape s : shapes) {
        gs.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, a));
        gs.setColor(ccue.ui.TourHighlight.EDGE); gs.setStroke(new BasicStroke(6.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); gs.draw(s);
        gs.setColor(k != null ? k : ccue.ui.TourHighlight.BLUE); gs.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); gs.draw(s);
      }
      if (gs != g) gs.dispose();
    }
    g.dispose();
    return any;
  }
  static Shape round(Rectangle2D r) { double m = 4; return new RoundRectangle2D.Double(r.getX() - m, r.getY() - m, r.getWidth() + 2 * m, r.getHeight() + 2 * m, 9, 9); }
  /** The lone items' flash, 0 to 1 (a steady 1 with animation off; headless shots set tourClock). */
  double tourPulse() { return tourPulse(tourClock); }
  static double tourPulse(Long clock) {
    if (!ViewOptions.on(Opt.ANIMATION) && clock == null) return 1;
    long t = clock != null ? clock : Clock.now();
    return 0.5 + 0.5 * Math.cos(2 * Math.PI * (t % 1100) / 1100.0);
  }
  /** A highlight's fill, or on a hex carrying an objective's banner a ring inside its edge, so the banner keeps the board
   *  under it (core standard "Markers stand off highlights", Mark, 1 Dec 2026). In the graphics' current colour. */
  void fillOrRing(Graphics2D g, Hex h, Shape hp) {
    if (hasMarker(h)) ccue.ui.MarkerContrast.ring(g, hp, g.getColor(), (float) (R * 0.16));
    else g.fill(hp);
  }
  /** Whether a hex carries an objective's banner marker (drawn by the place labels' second pass). */
  boolean hasMarker(Hex h) {
    Game gm = g(); return gm != null && h != null && ViewOptions.on(Opt.PLACE_LABELS) && !objectiveSides(gm, h).isEmpty() && isAnchor(gm, h);
  }
  Long tourClock;
  final javax.swing.Timer tourFlash = new javax.swing.Timer(80, e -> repaint());
  void paintTourWater(Graphics2D g, List<Hex> tour, String spec, int ph, double pulse) {
    List<Hex> specials = new ArrayList<>();
    for (Hex h : tour) {
      Color k = Tour.colour(g(), spec, h, ph); if (k == null) continue;
      if (ph >= 2 && Tour.special(g(), spec, h)) { specials.add(h); continue; }
      Path2D hp = hexPath(centre(h), R - 3);
      g.setColor(new Color(k.getRed(), k.getGreen(), k.getBlue(), 110)); g.fill(hp);
      g.setColor(k); g.setStroke(new BasicStroke(5f)); g.draw(hp);
    }
    for (Hex h : specials) {   // the exceptions: over the rest, their own tile clear and flashing
      Color k = Tour.colour(g(), spec, h, ph);
      if (pulse > 0) {   // a glow behind, then the tile again, swollen
        Path2D glow = hexPath(centre(h), R * (1.0 + 0.22 * pulse));
        g.setColor(new Color(255, 245, 170, (int) Math.round(210 * pulse))); g.fill(glow);
        paintRiverHex(g, h, 1.0 + 0.12 * pulse);
      }
      Path2D hp = hexPath(centre(h), R - 3);
      g.setColor(new Color(k.getRed(), k.getGreen(), k.getBlue(), (int) Math.round(55 * (1 - pulse)))); g.fill(hp);   // clear at the peak: the tile itself shows
      g.setColor(pulse > 0 ? ScenarioBrowser.blend(k, Color.WHITE, 0.55 * pulse) : k); g.setStroke(new BasicStroke((float) (6 + 4 * pulse))); g.draw(hp);
    }
  }

  /** A unit (or Leader) pointed at that has moved this turn (Mark, 9 Nov 2026): where it started the turn, a faint dotted
   *  blue hex, and a faint dotted line from there to where it is now; in the movement and combat phases. */
  void paintMovedFrom(Graphics2D g) {
    Game gm = g(); if (gm == null || hover == null || (gm.phase() != Game.Phase.MOVE && gm.phase() != Game.Phase.COMBAT)) return;
    Piece p = gm.unitAt(hover); if (p == null) p = gm.leaderAt(hover);
    if (p == null) return;
    Hex from = turnStart.get(p.id);
    if (from == null || from.equals(p.hex)) return;
    Color blue = new Color(70, 140, 255, 175);
    float[] dots = { 2f, 6f };
    g.setColor(new Color(70, 140, 255, 35)); g.fill(hexPath(centre(from), R - 4));
    g.setColor(blue); g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, dots, 0f)); g.draw(hexPath(centre(from), R - 4));
    // hex by hex along the way it went, never straight across (#206, Mark 29 Dec 2026: "You are not tracing the movement
    // trail hex by hex"; core standard "Moves along a legal route")
    g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, dots, 0f)); g.draw(polyline(trailPoints(gm, p, from, p.hex)));
  }
  /** The hexes a piece went through from {@code from} (where it started the turn) to {@code to} (where it is): the legal
   *  route the engine found as it moved (Game.routes), then, when it has been displaced since (a retreat), on from that
   *  move's end the way it was displaced. Hex by hex, never a straight line across (#206; core "Moves along a legal route"). */
  static List<Hex> trailHexes(Game gm, Piece p, Hex from, Hex to) {
    List<Hex> took = gm.offBoard(to) ? null : gm.routes.get(p.id);
    if (took != null && took.size() > 1 && took.get(0).equals(from)) {
      Hex end = took.get(took.size() - 1);
      if (end.equals(to)) return took;
      List<Hex> way = new ArrayList<>(took), on = hexPath(gm, end, to, p);
      way.addAll(on.subList(1, on.size()));
      return way;
    }
    return hexPath(gm, from, to, p);
  }
  /** The centres of {@link #trailHexes}, a pause (a hex twice over) left out. */
  List<Point2D> trailPoints(Game gm, Piece p, Hex from, Hex to) {
    List<Point2D> pts = new ArrayList<>(); Hex last = null;
    for (Hex h : trailHexes(gm, p, from, to)) { if (!h.equals(last)) pts.add(centre(h)); last = h; }
    return pts;
  }
  static Path2D polyline(List<Point2D> pts) {
    Path2D line = new Path2D.Double();
    for (int i = 0; i < pts.size(); i++) { Point2D q = pts.get(i); if (i == 0) line.moveTo(q.getX(), q.getY()); else line.lineTo(q.getX(), q.getY()); }
    return line;
  }
  void paintArrows(Graphics2D g) {
    Game gm = g();
    for (Piece p : gm.pieces()) {
      Hex s = turnStart.get(p.id);
      if (p.gone || p.hex == null || s == null || s.equals(p.hex) || p.side != gm.active()) continue;
      if (p.isLeader() && gm.unitAt(p.hex) != null && turnStart.get(gm.unitAt(p.hex).id) != null && s.equals(turnStart.get(gm.unitAt(p.hex).id))) continue;
      drawArrow(g, trailPoints(gm, p, s, p.hex), new Color(sideColor(p.side).getRed(), sideColor(p.side).getGreen(), sideColor(p.side).getBlue(), 70), 4);   // hex by hex (#206)
    }
  }
  /** An arrow along a route of hex centres: the line from just past the first to short of the last, the head on the last
   *  step (#206: movement arrows follow the way the piece went, hex by hex). */
  static void drawArrow(Graphics2D g, List<Point2D> pts, Color col, float w) {
    if (pts.size() < 2) return;
    if (pts.size() == 2) { drawArrow(g, pts.get(0), pts.get(1), col, w); return; }
    Point2D a = pts.get(0), a1 = pts.get(1), y = pts.get(pts.size() - 2), b = pts.get(pts.size() - 1);
    double sx = a1.getX() - a.getX(), sy = a1.getY() - a.getY(), sl = Math.hypot(sx, sy);
    double dx = b.getX() - y.getX(), dy = b.getY() - y.getY(), len = Math.hypot(dx, dy);
    if (sl < 1 || len < 1) return;
    double ux = dx / len, uy = dy / len, end = len - 34;
    double bx = y.getX() + ux * end, by = y.getY() + uy * end;
    Path2D line = new Path2D.Double();
    line.moveTo(a.getX() + sx / sl * 20, a.getY() + sy / sl * 20);
    for (int i = 1; i < pts.size() - 1; i++) line.lineTo(pts.get(i).getX(), pts.get(i).getY());
    line.lineTo(bx - ux * 10, by - uy * 10);
    g.setColor(col); g.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(line);
    Path2D head = new Path2D.Double();
    double hs = Math.max(6, w * 1.6);
    head.moveTo(bx + ux * hs, by + uy * hs); head.lineTo(bx - ux * hs - uy * hs, by - uy * hs + ux * hs); head.lineTo(bx - ux * hs + uy * hs, by - uy * hs - ux * hs); head.closePath();
    g.fill(head);
  }
  static void drawArrow(Graphics2D g, Point2D a, Point2D b, Color col, float w) {
    double dx = b.getX() - a.getX(), dy = b.getY() - a.getY(), len = Math.hypot(dx, dy);
    if (len < 1) return;
    double ux = dx / len, uy = dy / len, end = len - 34;
    double bx = a.getX() + ux * end, by = a.getY() + uy * end;
    g.setColor(col); g.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(new Line2D.Double(a.getX() + ux * 20, a.getY() + uy * 20, bx - ux * 10, by - uy * 10));
    Path2D head = new Path2D.Double();
    double hs = Math.max(6, w * 1.6);
    head.moveTo(bx + ux * hs, by + uy * hs); head.lineTo(bx - ux * hs - uy * hs, by - uy * hs + ux * hs); head.lineTo(bx - ux * hs + uy * hs, by - uy * hs - ux * hs); head.closePath();
    g.fill(head);
  }

  // formation offsets (fractions of R) for 1..6 blocks; back row first
  static final double[][][] FORM = {
    {}, { {0, 0} }, { {-.25, 0}, {.25, 0} }, { {0, -.24}, {-.27, .16}, {.27, .16} }, { {-.25, -.22}, {.25, -.22}, {-.25, .18}, {.25, .18} },
    { {-.25, -.24}, {.25, -.24}, {-.42, .17}, {0, .17}, {.42, .17} }, { {-.42, -.24}, {0, -.24}, {.42, -.24}, {-.42, .17}, {0, .17}, {.42, .17} } };

  /**
   * A Grand Battery must be one group of adjacent batteries with the firing battery. Batteries can join on either side
   * of it (and beyond, battery by battery); leaving one out also leaves out any that only linked through it.
   */
  void keepLinkedBatteries(Game gm, Piece lead) {
    Set<Hex> group = new HashSet<>(); group.add(lead.hex);
    Set<Integer> kept = new LinkedHashSet<>(); boolean grew = true;
    while (grew) {
      grew = false;
      for (Integer id : cacChosen) {
        if (kept.contains(id)) continue;
        Piece p = gm.piece(id);
        for (Hex h : group) if (gm.board.adjacent(h, p.hex)) { group.add(p.hex); kept.add(id); grew = true; break; }
      }
    }
    cacChosen.retainAll(kept);
  }
  /**
   * GX02 Prussian Flank March: while it marches its hexes are shaded (closed to both sides) and the marker, the marker unit
   * with its Leader, stands on its path; once deployed the hexes are ordinary battlefield.
   */
  void paintFlankMarch(Graphics2D g) {
    Game gm = g();
    if (gm == null || !gm.flankClosed()) return;
    g.setColor(new Color(40, 40, 40, 70));
    for (Hex h : gm.flankArea()) if (gm.board.onBoard(h)) g.fill(hexPath(centre(h), R));
    Hex m = gm.flankMarker(); if (m == null) return;
    Point2D p = centre(m);
    BufferedImage im = Art.get("mini_prus_LN.png"), ld = Art.get("mini_prus_LDR.png");
    double k = UNITS_PER_MM / ART_PX_PER_MM;   // true size
    if (ld != null) { double w = ld.getWidth() * k, h = ld.getHeight() * k; g.drawImage(ld, (int) (p.getX() - w * 0.9), (int) (p.getY() - h / 2 - 6), (int) w, (int) h, null); }
    if (im != null) { double w = im.getWidth() * k, h = im.getHeight() * k; g.drawImage(im, (int) (p.getX() - w / 2 + 6), (int) (p.getY() - h / 2), (int) w, (int) h, null); }
    g.setColor(new Color(230, 200, 60)); g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 8, 5 }, 0)); g.draw(hexPath(p, R - 4));
    g.setFont(new Font("Serif", Font.BOLD | Font.ITALIC, 13)); g.setColor(new Color(0x2a1d0a));
    drawCentred(g, I18n.t("roll.flankMarch"), p.getX(), p.getY() + R * 0.78, 3);
  }

  /** The hexes where reinforcements still to come set up (arrival:, GG02, MD15...), outlined in white as the scenario's
   *  map marks them (MD15 playtest, 30 Nov 2026: Paul "Where are the white hex entry hexes?", Mark "Mark the prussian
   *  entry hexes"). Under the pieces; gone once the group has arrived. */
  void paintArrivalHexes(Graphics2D g) {
    Game gm = g(); if (gm == null) return;
    Set<Hex> hx = new LinkedHashSet<>(); for (Game.Waiting w : gm.waiting()) hx.addAll(w.hexes);
    if (hx.isEmpty()) return;
    Stroke was = g.getStroke();
    for (Hex h : hx) {
      if (!gm.board.onBoard(h)) continue;
      Shape s = hexPath(centre(h), R - 5);
      g.setColor(new Color(0, 0, 0, 70)); g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(s);
      g.setColor(new Color(255, 255, 255, 235)); g.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(s);
    }
    g.setStroke(was);
  }
  /** The reinforcement timeline as a track (timeline:, GG02, MD15; Mark, 30 Nov 2026: "display Prussian count down/up on
   *  a special tracker"): a panel on the battlefield's border nearest the white hexes, at the side of the view nearest them, the arriving army's Leader, a box
   *  for each step to the last group's arrival (filled up to the count now, a gold rim where a group arrives) and
   *  "N of M". At screen scale; gone once every group has arrived. */
  /** Where the track was last drawn (screen), or null; {@code trackLit}: drawn lit in the tour's blue (a film's tour stop
   *  about the reinforcements; Mark, 2 Dec 2026: "highlight the prussian tracker when covering that special rule"). */
  java.awt.Rectangle trackBounds; boolean trackLit;
  void paintArrivalTrack(Graphics2D sg) {
    trackBounds = null;
    Game gm = g(); if (gm == null || gm.scenario.timeline == null) return;
    int max = 0; Nation n = null; Set<Integer> stops = new TreeSet<>(); Set<Hex> hx = new LinkedHashSet<>();
    for (Game.Waiting w : gm.waiting()) {
      if (!w.kind.equals("timeline")) continue;
      int at; try { at = Integer.parseInt(w.detail); } catch (NumberFormatException e) { continue; }
      max = Math.max(max, at); stops.add(at); if (n == null) n = w.nation; hx.addAll(w.hexes);
    }
    if (max <= 0 || max > 30) return;
    int now = Math.max(0, Math.min(trackCount(gm), max));
    Graphics2D g = (Graphics2D) sg.create();
    // a film draws it as large for its frame as the table does for a 1080-line screen (filmU); laid out in those units
    double kk = film ? filmU : 1; g.scale(kk, kk); int W = (int) Math.round(getWidth() / kk), H = (int) Math.round(getHeight() / kk);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    Font tf = new Font("SansSerif", Font.BOLD, 11), nf = new Font("SansSerif", Font.BOLD, 15);
    String title = I18n.t("ui.arrival.track"), of = I18n.t("ui.arrival.of", now, max);
    int box = 13, gap = 3, pad = 8, track = max * box + (max - 1) * gap;
    BufferedImage ld = n == null ? null : Art.get("mini_" + prefix(n) + "_LDR.png");
    int ih = 34, iw = ld == null ? 0 : (int) Math.round(ld.getWidth() * (double) ih / ld.getHeight());
    FontMetrics tm = g.getFontMetrics(tf), nm = g.getFontMetrics(nf);
    int textW = Math.max(tm.stringWidth(title), track + 8 + nm.stringWidth(of));
    int w = pad + (iw > 0 ? iw + 8 : 0) + textW + pad, h = pad + Math.max(ih, tm.getAscent() + 5 + box + 2) + pad;
    // the corner nearest the white hexes (the zoom buttons keep the top right)
    double sx = 0, sy = 0; int k = 0;
    for (Hex q : hx) { Point2D c = centre(q); sx += (ox + c.getX() * scale) / kk; sy += (oy + c.getY() * scale) / kk; k++; }
    boolean left = k > 0 ? sx / k < W / 2.0 : true, top = k > 0 ? sy / k < H / 2.0 : false;
    int x = left ? 10 : W - w - (top && panel != null && !film ? 50 : 10), y = top ? 10 : H - h - 10;
    // on the battlefield's own edge, the army-coloured border nearest the white hexes, clear of the hexes (Mark, 2 Dec 2026:
    // "put the prussian widget on the lower border (blue) of the board, so it is more clear of the hexes"); its middle on
    // the border, kept in the view
    { double bandW = band() * scale / kk, edge = top ? oy / kk + bandW : (oy + boardH() * scale) / kk - bandW;
      int ey = (int) Math.round(edge - h / 2.0 + (top ? 3 : -3));
      if (ey >= 2 && ey + h <= H - 2) y = ey; else if (!top && ey + h > H - 2 && edge < H) y = H - h - 2; }
    trackBounds = new java.awt.Rectangle((int) Math.round(x * kk), (int) Math.round(y * kk), (int) Math.round(w * kk), (int) Math.round(h * kk));
    if (trackLit) {   // a glow in the tour's blue, as the hexes it lights
      for (int r = 18; r >= 3; r -= 3) { g.setColor(new Color(70, 160, 255, 55)); g.setStroke(new BasicStroke(r * 2f)); g.drawRoundRect(x, y, w, h, 12, 12); }
    }
    g.setColor(new Color(16, 18, 22, 225)); g.fillRoundRect(x, y, w, h, 12, 12);
    if (trackLit) { g.setColor(new Color(70, 160, 255, 70)); g.fillRoundRect(x, y, w, h, 12, 12); g.setColor(new Color(110, 190, 255)); g.setStroke(new BasicStroke(4f)); }
    else { g.setColor(new Color(220, 185, 80, 150)); g.setStroke(new BasicStroke(1.2f)); }
    g.drawRoundRect(x, y, w, h, 12, 12);
    int cx = x + pad;
    if (ld != null) { g.drawImage(ld, cx, y + (h - ih) / 2, iw, ih, null); cx += iw + 8; }
    g.setFont(tf); g.setColor(new Color(255, 255, 255, 220));
    int ty = y + pad + tm.getAscent(); g.drawString(title, cx, ty);
    int by = ty + 5;
    for (int i = 1; i <= max; i++) {
      int bx = cx + (i - 1) * (box + gap);
      if (i <= now) { g.setColor(new Color(0xF2C94C)); g.fillRect(bx, by, box, box); }
      else { g.setColor(new Color(255, 255, 255, 40)); g.fillRect(bx, by, box, box); }
      boolean stop = stops.contains(i);
      g.setColor(stop ? new Color(0xF2C94C) : new Color(255, 255, 255, 140)); g.setStroke(new BasicStroke(stop ? 2f : 1f)); g.drawRect(bx, by, box, box);
    }
    g.setFont(nf); g.setColor(new Color(0xF2C94C)); g.drawString(of, cx + track + 8, by + box);
    g.dispose();
  }

  /** The count the track shows, and the game and step it was taken at. */
  private int trackShown = -1, trackStep = -1; private Game trackGame; private javax.swing.Timer trackTimer;
  /**
   * The timeline count to show: the new count only once the roll that brought it has settled on the board (Mark, 1 Dec
   * 2026: "watch out that the reinforcement track is not updated until the reinforcement dice roll has settled on the
   * board"; core standard "The board never runs ahead of the game"). Another game, a step taken back, or no dice shown:
   * at once.
   */
  int trackCount(Game gm) {
    int now = gm.timeline();
    if (gm != trackGame || trackShown < 0 || gm.historySize() < trackStep) { trackGame = gm; trackShown = now; trackStep = gm.historySize(); return now; }
    trackStep = gm.historySize();
    if (now == trackShown) return now;
    if (timelineRoll(gm) && ViewOptions.on(Opt.ANIMATION)) {
      boolean unseen = rollsGame != gm || rollsSeen != gm.rolls.size();   // the roll not yet taken up by the tray
      long until = trayStart == 0 ? 0 : trayStart + settleMs(gm.rolls.isEmpty() ? null : gm.rolls.get(gm.rolls.size() - 1), gm.rolls.size() - 1);
      long left = until - Clock.now();
      if (unseen || (diceTimeline && gm.historySize() == diceStep && left > 0)) {
        if (trackTimer == null) { trackTimer = new javax.swing.Timer(100, e -> repaint()); trackTimer.setRepeats(false); }
        trackTimer.setInitialDelay((int) Math.max(60, Math.min(4000, unseen ? 120 : left + 20))); trackTimer.restart();
        return trackShown;
      }
    }
    trackShown = now; return now;
  }

  /** WO02 Crossing the Douro (raft:, SCEN_1117): the raft bridge's explosive marker, as the scenario's notes place it (Marc,
   *  #186): a round counter with a powder bomb on the bridge's upper corner while it stands, and a sabre die beside it for
   *  each sabre rolled on it so far (the notes' pennies). Gone with the bridge. */
  void paintRaftBridge(Graphics2D g) {
    Game gm = g();
    if (gm == null) return;
    Hex h = gm.raftBridge(); if (h == null) return;
    Point2D p = centre(h);
    double r = R * 0.27, cx = p.getX() + R * 0.42, cy = p.getY() - R * 0.50;
    Object aa = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    java.awt.Stroke st0 = g.getStroke();
    g.setColor(new Color(0, 0, 0, 90)); g.fill(new java.awt.geom.Ellipse2D.Double(cx - r + 1.5, cy - r + 2, 2 * r, 2 * r));   // shadow
    g.setColor(new Color(0xF1E6C8)); g.fill(new java.awt.geom.Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    g.setColor(new Color(0x9A1F14)); g.setStroke(new BasicStroke((float) (r * 0.16))); g.draw(new java.awt.geom.Ellipse2D.Double(cx - r * 0.92, cy - r * 0.92, r * 1.84, r * 1.84));
    double br = r * 0.42, bx = cx - r * 0.08, by = cy + r * 0.14;   // the bomb, its fuse and spark
    g.setColor(new Color(0x1A1A1A)); g.fill(new java.awt.geom.Ellipse2D.Double(bx - br, by - br, 2 * br, 2 * br));
    g.fill(new java.awt.geom.Rectangle2D.Double(bx + br * 0.35, by - br * 1.2, br * 0.55, br * 0.5));
    g.setColor(new Color(255, 255, 255, 110)); g.fill(new java.awt.geom.Ellipse2D.Double(bx - br * 0.6, by - br * 0.6, br * 0.55, br * 0.45));
    g.setColor(new Color(0x6B4A2B)); g.setStroke(new BasicStroke((float) (r * 0.09), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    Path2D fuse = new Path2D.Double(); fuse.moveTo(bx + br * 0.62, by - br * 1.15); fuse.quadTo(bx + br * 1.0, by - br * 1.9, bx + br * 1.45, by - br * 1.55); g.draw(fuse);
    g.setColor(new Color(0xF2A21B)); double sx = bx + br * 1.5, sy = by - br * 1.6, sr = r * 0.17;
    Path2D sp = new Path2D.Double();
    for (int i = 0; i < 12; i++) { double an = i * Math.PI / 6, rr = i % 2 == 0 ? sr : sr * 0.45; double x = sx + rr * Math.cos(an), y = sy + rr * Math.sin(an); if (i == 0) sp.moveTo(x, y); else sp.lineTo(x, y); }
    sp.closePath(); g.fill(sp);
    int n = Math.min(gm.raftSabres(), gm.raftSabresNeeded());
    BufferedImage die = n > 0 ? Art.get("die_SABRE.png") : null;
    if (die != null) {   // a sabre die for each sabre so far, in a row under the counter
      double d = r * 0.95, x0 = cx - (n * d + (n - 1) * 2) / 2, y0 = cy + r + 2;
      for (int i = 0; i < n; i++) g.drawImage(die, (int) Math.round(x0 + i * (d + 2)), (int) Math.round(y0), (int) Math.round(d), (int) Math.round(d), null);
    }
    g.setStroke(st0); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
  }

  /** R204 Mohrungen (flankforce:, SCEN_1113): the Flanking Force, a Leader block of its side on its path along the
   *  enemy baseline, outlined as the Flank March marker is, with its name under it. */
  void paintFlankForce(Graphics2D g) {
    Game gm = g();
    if (gm == null) return;
    Hex m = gm.flankForceMarker(); if (m == null) return;
    Point2D p = centre(m);
    Side s = gm.scenario.flankForce.side; Nation n = gm.scenario.sideNation.get(s);
    BufferedImage ld = n == null ? null : Art.get("mini_" + prefix(n) + "_LDR.png");
    double k = UNITS_PER_MM / ART_PX_PER_MM;   // true size
    if (gm.scenario.flankForce.everyTurn) {   // A317: the Baggage Train, a white star as on the battle-notes map
      Path2D st = new Path2D.Double(); double r1 = R * 0.42, r2 = r1 * 0.42;
      for (int i = 0; i < 10; i++) { double a = -Math.PI / 2 + i * Math.PI / 5, r = i % 2 == 0 ? r1 : r2; double x = p.getX() + r * Math.cos(a), y = p.getY() - 6 + r * Math.sin(a); if (i == 0) st.moveTo(x, y); else st.lineTo(x, y); }
      st.closePath();
      g.setColor(Color.WHITE); g.fill(st); g.setColor(new Color(90, 90, 90)); g.setStroke(new BasicStroke(1.5f)); g.draw(st);
      ld = null;
    }
    if (ld != null) { double w = ld.getWidth() * k, h = ld.getHeight() * k; g.drawImage(ld, (int) (p.getX() - w / 2), (int) (p.getY() - h / 2 - 6), (int) w, (int) h, null); }
    g.setColor(new Color(230, 200, 60)); g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 8, 5 }, 0)); g.draw(hexPath(p, R - 4));
    g.setFont(new Font("Serif", Font.BOLD | Font.ITALIC, 13)); g.setColor(new Color(0x2a1d0a));
    drawCentred(g, I18n.t(gm.scenario.flankForce.everyTurn ? "ui.baggageTrain" : "ui.flankForce"), p.getX(), p.getY() + R * 0.78, 3);
  }

  /** The wash under figures, 0–255: forests and towns, churches and walled farms, hills, other terrain (Mark, 10 Nov 2026:
   *  tunable in Preferences › Game System, "176,114,70,120" by default; none on open ground or a sand quarry). */
  public static volatile int[] figureWash = { 176, 114, 70, 120 };
  public static void setFigureWash(String v) {
    int[] w = { 176, 114, 70, 120 };
    if (v != null) { String[] f = v.split("[,;\\s]+"); for (int i = 0, k = 0; i < f.length && k < 4; i++) { if (f[i].isEmpty()) continue; try { w[k] = Math.max(0, Math.min(255, Integer.parseInt(f[i].trim()))); } catch (NumberFormatException e) { } k++; } }
    figureWash = w;
  }

  /** Figures only: the wash under occupied hexes, drawn before the unit-state outlines so it does not cover them. */
  void paintWash(Graphics2D g) {
    Game gm = g();
    if (figures()) { // the video's wash: terrain softened under occupied hexes so figures stand out (hills half)
      for (Hex h : gm.board.allHexes()) {
        if (!gm.occupied(h)) continue;
        Terrain t = gm.board.terrain(h);
        // Mark, 10 Nov 2026: the figures must stand out, the terrain under them still read. No wash on open ground or a
        // sand quarry; forests (and walled gardens) and buildings 5% lighter than before; hills only lightly (they show
        // the rise)
        if (t == Terrain.CLEAR || t == Terrain.SAND_QUARRY) continue;
        int[] w = figureWash;   // tunable in Preferences › Game System
        int a = t == Terrain.FOREST || t == Terrain.TOWN ? w[0] : t == Terrain.CHURCH ? w[1] : t == Terrain.HILL ? w[2] : w[3];
        if (a <= 0) continue;
        g.setColor(new Color(206, 220, 158, a));
        g.fill(hexPath(centre(h), R - 2));
      }
    }
  }
  /** F7: the battlefield's terrain alone, the pieces hidden (Mark, 16 Nov 2026). */
  boolean terrainOnly;
  /** Where each piece's blocks were drawn this paint (board units), for the tour's outlines. */
  final Map<Integer, Rectangle2D> pieceBoxes = new HashMap<>();
  /** What a click on the board means: the topmost piece drawn at that point, from this paint's pictures (core PieceHit,
   *  v0.251.1; Mark, 2 Jan 2027: "by which drawn layer occurs first (highest) at the click point"). Filled only while the
   *  live board paints itself ({@link #hitLive}); in component coordinates, as the clicks come. */
  final ccue.ui.PieceHit hits = new ccue.ui.PieceHit(3);
  /** The paint's device transform undone: board drawing to component coordinates. */
  java.awt.geom.AffineTransform hitBase;
  boolean hitLive;
  ccue.ui.PieceHit.Role hitRole(int id) { Piece q = g() == null ? null : g().piece(id); return q != null && q.isLeader() ? ccue.ui.PieceHit.Role.LEADER : ccue.ui.PieceHit.Role.UNIT; }
  /** A piece's picture, as drawn (g's transform now): only its drawn pixels take clicks. */
  void hitArt(Graphics2D g, int id, BufferedImage im, double x, double y, double w, double h) {
    if (!hitLive || hitBase == null || im == null || w <= 0 || h <= 0) return;
    java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform(hitBase); t.concatenate(g.getTransform());
    t.translate(x, y); t.scale(w / im.getWidth(), h / im.getHeight());
    hits.addImage(id, hitRole(id), im, t);
  }
  /** A block drawn face-on with its top and right side (depth up and right): its outline, the clear corners left out. */
  void hitBlock(Graphics2D g, int id, double x, double y, double fw, double fh, double dep) {
    if (!hitLive || hitBase == null) return;
    java.awt.geom.Path2D.Double b = new java.awt.geom.Path2D.Double();
    b.moveTo(x, y); b.lineTo(x + dep, y - dep); b.lineTo(x + fw + dep, y - dep); b.lineTo(x + fw + dep, y + fh - dep); b.lineTo(x + fw, y + fh); b.lineTo(x, y + fh); b.closePath();
    java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform(hitBase); t.concatenate(g.getTransform());
    hits.add(id, hitRole(id), t.createTransformedShape(b));
  }
  /** Any shape drawn as part of a piece (g's transform now). */
  void hitShape(Graphics2D g, int id, java.awt.Shape sh) {
    if (!hitLive || hitBase == null) return;
    java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform(hitBase); t.concatenate(g.getTransform());
    hits.add(id, hitRole(id), t.createTransformedShape(sh));
  }
  /** A piece drawn as a plain shape (a label, a counter face, a block with no picture). */
  void hitBox(Graphics2D g, int id, double x, double y, double w, double h) {
    if (!hitLive || hitBase == null) return;
    java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform(hitBase); t.concatenate(g.getTransform());
    hits.add(id, hitRole(id), t.createTransformedShape(new Rectangle2D.Double(x, y, w, h)));
  }
  void noteBox(int id, double x, double y, double w, double h) {
    Rectangle2D r = new Rectangle2D.Double(x, y, w, h), o = pieceBoxes.get(id);
    pieceBoxes.put(id, o == null ? r : o.createUnion(r));
  }
  /** A block picture's block (the art's clear margins and the right-hand column left out). */
  void noteArt(int id, double x, double y, double iw, double ih, double sc, boolean figures) {
    if (figures) { noteBox(id, x + iw * 0.12, y + ih * 0.05, iw * 0.76, ih * 0.9); return; }
    noteBox(id, x + ART_CLEAR * sc, y + ART_CLEAR * sc, iw - (ART_CLEAR + ART_RIGHT) * sc, ih - 2 * ART_CLEAR * sc);
  }
  void paintPieces(Graphics2D g0) {
    Graphics2D g = g0;
    pieceBoxes.clear();
    if (terrainOnly) return;
    Game gm = g(); Decision d = gm.decision();
    List<Hex> hexes = new ArrayList<>(gm.board.allHexes());
    hexes.sort(Comparator.comparingDouble(h -> centre(h).getY()));
    validatePending();
    sharePendingIfChanged(gm, d);
    Integer pendIdShown = pendingId; Hex pendHexShown = pendingHex;
    if (pendIdShown == null && remotePendingValid(gm, d)) { pendIdShown = remotePendId; pendHexShown = remotePendHex; }   // the mover's tentative move, on this screen too
    final Hex pendingHex = pendHexShown;   // (shadows the field: this screen's own tentative move, else the other player's)
    Piece pend = pendIdShown != null && pendingHex != null ? gm.piece(pendIdShown) : null;
    Hex pendFrom = pend != null ? pend.hex : null;
    Piece pendRider = pend != null && !pend.isLeader() ? gm.leaderAt(pendFrom) : null;
    if (pendRider != null && (pendRider.side != pend.side || pendRider.ordered && pendRider.detachOrdered)) pendRider = null;
    if (pend != null && !ViewOptions.on(Opt.MOVE_ANIM)) {   // ghost at the start (click it to cancel) and an arrow to the tentative destination
      Point2D a = centre(pendFrom), b = centre(pendingHex);
      Graphics2D gq = tilting() ? new ProjectingGraphics((Graphics2D) g0.create(), tilt, ProjectingGraphics.Mode.PLANE) : g0;   // on the board's plane
      gq.setColor(new Color(255, 255, 255, 70)); gq.fill(hexPath(a, R - 6));
      gq.setColor(new Color(255, 205, 60, 230)); gq.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 10, 7 }, 0));
      List<Point2D> way = new ArrayList<>(); for (Hex h : hexPath(gm, pendFrom, pendingHex, pend)) way.add(centre(h));   // hex by hex along the legal route (#206)
      gq.draw(way.size() > 1 ? polyline(way) : new Line2D.Double(a, b));
      if (gq != g0) gq.dispose();
    }
    for (Hex h : hexes) {
      Piece u = gm.unitAt(h), l = gm.leaderAt(h);
      if (u == null) u = ghostAt(gm, h, false);   // gone in this step, its dice not yet landed
      if (l == null) l = ghostAt(gm, h, true);
      if (pend != null) {
        if (h.equals(pendFrom)) { if (u == pend) u = null; if (l == pend || l == pendRider) l = null; }
        if (h.equals(pendingHex)) { if (pend.isLeader()) l = pend; else { u = pend; if (pendRider != null) l = pendRider; } }
      }
      if (u == null && l == null) continue;
      Point2D p = centre(h);
      planeBase = tilting() ? g0 : null;
      if (tilting()) {   // tilted: this hex's pieces stand up, placed and sized as the board is where they stand
        Point2D mv0 = movingAt(u != null ? u.id : l.id);
        g = (Graphics2D) g0.create(); g.transform(tilt.upright(mv0 != null ? mv0 : p));
        uprightAt = mv0 != null ? mv0 : p;
      } else uprightAt = null;
      Composite comp0 = g.getComposite();
      // Call Forward Reserves: out where it was, in where it is placed (a Leader already on the hex stays as he is)
      Piece lead = u != null ? u : l;
      double pf = placeAt(lead.id);
      boolean leaderToo = l != null && (l == lead || placeAt(l.id) >= 0);
      Point2D stay = p;
      if (pf >= 0) {
        if (pf < 0.5) p = centre((Hex) placing.get(lead.id)[0]);
        g.setComposite(placeAlpha(pf));
      }
      Point2D mv = u != null ? movingAt(u.id) : movingAt(l.id);
      if (mv != null) p = mv;
      if (mv != null && !figures()) {
        // blocks (Mark, 4 Nov 2026): the block is picked up, carried and set down, its shadow on the board beneath it
        double lift = liftAt(u != null ? u.id : l.id);
        g.setColor(new Color(0, 0, 0, (int) (70 * lift))); g.fill(new Ellipse2D.Double(p.getX() - R * 0.5, p.getY() + R * 0.18, R * 1.0, R * 0.36));
        p = new Point2D.Double(p.getX(), p.getY() - 12 * lift);
      }
      boolean leaderBehind = u != null && l != null && !figures() && !v4Labels() && !v5Pieces() && !leaderDisc(l);   // blocks: the Leader stands tucked in behind the unit (Labels and Counters: in front, core PieceSizes)
      if (leaderBehind) { Composite cu = g.getComposite(); if (pf >= 0 && !leaderToo) g.setComposite(comp0); leaderScale = leaderBlockScale(l, u); leaderOf = u; leaderGround = pf >= 0 && !leaderToo ? stay : p; try { if (!Game.alphaRules && !tilting() && !figures() && u.inSquare()) { /* the square or Battalion Mass counter behind the Leader's block too (Mark, 1 Jan 2027 17:32: "counters & markers behind blocks! including leader blocks") */ unitWithLeader = true; squareSpot = null; preSquared = paintSquareUnder(g, u, pf >= 0 && !leaderToo ? stay : p, new double[0][], null, null, 1, 1, 1, null, Double.NaN); unitWithLeader = false; } paintLeader(g, l, leaderSpot(pf >= 0 && !leaderToo ? stay : p, u), true, d); } finally { leaderOf = null; } g.setComposite(cu); }
      if (moveDust && u != null && mv != null && figures() && (u.arm() == Arm.CAVALRY || u.type.code.equals("HA") || u.type.is(Trait.ROCKET))) {
        // figures (Mark, 3 Nov 2026): a little dust under cavalry, horse artillery and rocket batteries on the move
        long t = Clock.now();
        for (int i = 0; i < 4; i++) {
          double ph = ((t / 90 + i * 7) % 12) / 12.0, ox = Math.sin(i * 2.1 + t / 400.0) * R * 0.4;
          CombatAnim.dust(g, p.getX() + ox, p.getY() + R * 0.32, R * (0.2 + 0.25 * ph), (int) (120 * (1 - ph)));
        }
        // and a trail of dust left behind as they ride (Mark, 18 Nov 2026), thinning over a second or two
        int key = u.id; Long last = trailAt.get(key);
        if (ViewOptions.on(Opt.ANIMATION) && (last == null || t - last > 110)) {
          trailAt.put(key, t);
          clouds.add(new CombatAnim.Cloud(p.getX() + (Math.random() - 0.5) * R * 0.5, p.getY() + R * 0.3, R * 0.22, R * 0.4, t, u.arm() == Arm.CAVALRY ? 1800 : 1300, u.arm() == Arm.CAVALRY ? 170 : 120, true));
          cloudTimer.start();
        }
      }
      // figures (Mark, 17 Nov 2026): "leader should always be a layer directly beneath a unit"
      boolean leaderUnder = u != null && l != null && figures();
      if (leaderUnder) paintLeader(g, l, leaderSpot(p, u), true, d);
      boolean leaderBack = u != null && l != null && !figures() && !leaderDisc(l) && (v4Labels() || v5Pieces());   // Labels and Counters: the Leader behind his unit (Mark, 30 Dec 2026, 15:56; core PieceSizes)
      if (u != null && counterPlaces(u) != null) { paintOneMarker(g, u, p); paintOneFlat(g, u, p); }   // One block and Labels: the counters behind the Leader and the unit, as the approved sheets (core OneBlockLayout, LabelLayout)
      if (leaderBack) paintLeader(g, l, leaderSpot(p, u), true, d);
      if (u != null) {
        Point2D pu = p;
        for (CombatAnim a : anims) if (a.shooterId == u.id) { Point2D o = a.lunge(); pu = new Point2D.Double(p.getX() + o.getX(), p.getY() + o.getY()); }
        unitTop = Double.NaN; v5Bottom = Double.NaN;
        unitWithLeader = leaderBehind; unitLed = l != null && !figures() && !leaderDisc(l) && (v4Labels() || v5Pieces());
        try { paintUnit(g, u, pu, d); } finally { unitWithLeader = false; unitLed = false; }
      }
      if (pf >= 0 && !leaderToo) { g.setComposite(comp0); p = stay; }
      if (leaderBehind) { paintBehindName(g, l, leaderStoodAt != null ? leaderStoodAt : leaderSpot(p, u)); leaderScale = 0; leaderStoodAt = null; leaderBeside = false; }
      if (l != null && !leaderBehind && !leaderUnder && !leaderBack) paintLeader(g, l, u == null || leaderDisc(l) ? p : leaderSpot(p, u), u != null, d);
      g.setComposite(comp0);
      if (g != g0) { g.dispose(); g = g0; }
    }
    if (!placing.isEmpty()) {   // on the board's plane, in perspective when tilted (Mark's MD15 game, 30 Nov 2026)
      Graphics2D gq = tilting() ? new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.PLANE) : g;
      try { paintPlacements(gq); } finally { if (gq != g) gq.dispose(); }
    }
    if (!supplyMark.isEmpty()) {
      Graphics2D gq = tilting() ? new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.PLANE) : g;
      try { paintSupplyMarks(gq); } finally { if (gq != g) gq.dispose(); }
    }
    if (attackerFlashHex != null && attackerFlashTimer.isRunning()) {
      Graphics2D gq = tilting() ? new ProjectingGraphics((Graphics2D) g.create(), tilt, ProjectingGraphics.Mode.PLANE) : g;
      try { paintAttackerFlash(gq); } finally { if (gq != g) gq.dispose(); }
    }
  }

  /** The tentative move: piece and destination, not yet sent. */
  Integer pendingId; Hex pendingHex;
  /** The piece whose move was sent last (double-clicking it finishes movement). */
  Integer lastMovedId;
  /** Sends the tentative move (if any) as the real move. */
  void commitPending() {
    if (pendingId == null || pendingHex == null) { pendingId = null; pendingHex = null; return; }
    Integer id = pendingId; Hex to = pendingHex; pendingId = null; pendingHex = null;
    // the unit has already been seen marching there: don't animate the same move again when it is sent
    Piece mp = g().piece(id); Piece rider = mp.isLeader() ? null : g().leaderAt(mp.hex);
    lastPos.put(id, to); if (rider != null && rider.side == mp.side && !(rider.ordered && rider.detachOrdered)) lastPos.put(rider.id, to);
    Decision d = g().decision();
    if (d != null && d.kind == Kind.MOVE && c.canAct(d.side)) { act(new Action(Action.Type.MOVE, String.valueOf(id), to.toString())); lastMovedId = id; }
  }
  /** Undo with a tentative move on the board takes that move back first, and nothing else (Paul, MD15 [t7.2.233], 30 Nov
   *  2026: "I move Cav then HA and wanted to undo HA and it undid Cav first": the Horse Artillery stood at its new hex,
   *  but its move was still tentative, not yet sent, so Undo took back the cavalry's, the last move sent). True when a
   *  tentative move was dropped. */
  boolean undoTentative() {
    if (pendingId == null || pendingHex == null) return false;
    Integer id = pendingId; pendingId = null; pendingHex = null; selected = id;   // back where it stood, still picked up
    repaint(); if (panel != null) panel.refresh();
    Coach.signal("undo");   // the module tutorial
    return true;
  }
  boolean hasTentative() { return pendingId != null && pendingHex != null; }
  /** An arrival being set up (MD15's Prussians): the item the player picked to set up next (-1: the next in the scenario's
   *  order): its label (a unit's key or the Leader's name), so the same kind stays picked while one is left. */
  String arrivalKind;
  /** The arrival item to be set up by the next click, as { item, count, label }, or null when no arrival is being set up
   *  (or only one kind is left: the engine's own next). */
  public Object[] arrivalPicked(Game gm) {
    List<Object[]> ch = gm == null ? Collections.emptyList() : gm.arrivalChoices();
    if (ch.size() < 2) return null;
    for (Object[] x : ch) if (x[2].equals(arrivalKind)) return x;
    // none of the kind picked is left (or none was picked): the next in the scenario's order
    return ch.get(0);
  }
  /** The tentative move shared with the other players (Mark, MD15 vs Richard, 1 Dec 2026, [t4.3.83] and [t6.1.136]: a move
   *  shown on the mover's screen was not on the opponent's until Finish movement). Sent whenever it changes. */
  String pendingShared = "";
  void sharePendingIfChanged(Game gm, Decision d) {
    boolean mine = d != null && d.kind == Kind.MOVE && c.canAct(d.side) && !c.replayingLog();
    Integer id = mine && pendingHex != null ? pendingId : null; Hex to = id == null ? null : pendingHex;
    String key = id == null ? "" : gm.historySize() + "|" + id + "|" + to;
    if (key.equals(pendingShared)) return;
    pendingShared = key;
    c.sharePending(gm.historySize(), id, to);
  }
  /** The other player's tentative move: the unit, the hex it is going to and the game's history size when it was made. */
  Integer remotePendId; Hex remotePendHex; int remotePendHistory = -1;
  /** A tentative-move message that came ahead of the step it follows (its history is later than this game's): held
   *  until that step arrives. {history, id, to} */
  Object[] remotePendAhead;
  public void remotePending(int history, Integer id, Hex to) {
    Game gm = g(); if (gm == null) return;
    // the mover's next message can come before the move it follows (it is sent once the move is made on the mover's
    // screen): taken now, it walked the unit back to where it started, and then the move itself walked it out again, so
    // every move was seen twice on the other screen (Mark, 3 Dec 2026, MD15 v Riclev d9c25e [t17.3.412]: "my moves are
    // shown twice to my opponent (throughout game). I don't see the same effect"). It now waits for that move.
    if (history > gm.historySize()) { remotePendAhead = new Object[] { history, id, to }; return; }
    remotePendAhead = null;
    Integer was = remotePendId; Hex wasHex = remotePendHex;
    if (id == null || to == null || history != gm.historySize()) { remotePendId = null; remotePendHex = null; remotePendHistory = -1; }
    else { remotePendId = id; remotePendHex = to; remotePendHistory = history; }
    Piece p = remotePendId != null ? gm.piece(remotePendId) : was != null ? gm.piece(was) : null;
    if (p != null && p.hex != null) {
      Hex shownAt = was != null && was.equals(p.id) && wasHex != null ? wasHex : p.hex, goes = remotePendId != null ? remotePendHex : p.hex;
      if (!shownAt.equals(goes)) animateTentative(gm, p, shownAt, goes);
      Piece rider = p.isLeader() ? null : gm.leaderAt(p.hex);
      lastPos.put(p.id, goes); if (rider != null && rider.side == p.side && !(rider.ordered && rider.detachOrdered)) lastPos.put(rider.id, goes);   // the real move, when it comes, is not marched again
    }
    if (was != null && !was.equals(remotePendId)) {   // another unit picked: the earlier one's move is sent as the real move next
      Piece q = gm.piece(was);
      if (q != null && wasHex != null) { lastPos.put(q.id, wasHex); }
    }
    repaint(); if (panel != null) panel.refresh();
  }
  boolean remotePendingValid(Game gm, Decision d) {
    if (remotePendId == null || remotePendHex == null) return false;
    if (remotePendHistory != gm.historySize() || d == null || d.kind != Kind.MOVE || c.canAct(d.side) || !d.pieces.contains(remotePendId)) { remotePendId = null; remotePendHex = null; return false; }
    Piece p = gm.piece(remotePendId);
    return p != null && !p.gone && gm.reachable(p).containsKey(remotePendHex);
  }
  /** Drops a tentative move that no longer applies (phase changed, piece moved, undo). */
  void validatePending() {
    if (pendingId == null) return;
    Decision d = g() == null ? null : g().decision();
    if (d == null || d.kind != Kind.MOVE || !d.pieces.contains(pendingId) || !g().reachable(g().piece(pendingId)).containsKey(pendingHex)) { pendingId = null; pendingHex = null; }
  }

  /** Where an attached Leader is drawn (and clicked): at the top of the unit's hex, in its upper corner. */
  Point2D leaderSpot(Point2D p) { return leaderSpot(p, null); }
  Point2D leaderSpot(Point2D p, Piece u) {   // blocks: tucked in behind the unit (see leaderOffset); figures: above it
    if (figures() || u == null) return new Point2D.Double(p.getX(), p.getY() - R * (figures() ? 0.60 : 0.80));
    if (v4Labels() || v5Pieces()) {   // Labels and Counters: his tall counter or block behind the unit, at its upper right (core PieceSizes)
      double[] o = behindPlaces(u)[1];
      return new Point2D.Double(p.getX() + o[0] * UNITS_PER_MM, p.getY() + o[1] * UNITS_PER_MM);
    }
    Point2D o = leaderOffset(u);
    return new Point2D.Double(p.getX() + o.getX(), p.getY() + o.getY());
  }
  /** True when a click (board coordinates) lands on the attached Leader's figure rather than the unit. */
  boolean onLeader(Hex h, MouseEvent e) {
    if (!hits.isEmpty() && !film) {   // the topmost piece drawn at the point (core PieceHit); nothing drawn there: the unit
      int id = hits.at(e.getX(), e.getY()); Piece l = g().leaderAt(h);
      return id >= 0 && l != null && id == l.id;
    }
    Piece u = g().unitAt(h);
    Point2D c = leaderSpot(centre(h), u);
    Point2D bq = toBoardUpright(e.getX(), e.getY(), centre(h)); double x = bq.getX(), y = bq.getY();
    if (u != null && (v4Labels() || v5Pieces())) {   // the part of him that shows round his unit
      double[] b = v4LeaderBox(c); double[] um = protoMm(u), uo = behindPlaces(u)[0]; Point2D pc = centre(h);
      double ux0 = pc.getX() + (uo[0] - um[0] / 2) * UNITS_PER_MM, uy0 = pc.getY() + (uo[1] - um[1] / 2) * UNITS_PER_MM;
      double ux1 = ux0 + um[0] * UNITS_PER_MM, uy1 = uy0 + um[1] * UNITS_PER_MM;
      boolean inL = x >= b[0] && x <= b[0] + b[2] && y >= b[1] && y <= b[1] + b[3];
      boolean middle = Math.hypot(x - pc.getX(), y - pc.getY()) < R * 0.25;   // the hex's middle stays the unit's
      return inL && !middle && !(x >= ux0 && x <= ux1 && y >= uy0 && y <= uy1);
    }
    if (u != null && v5Pieces()) {   // Counters: his block's front face, in front of the unit's (its right side face is the unit's, so the hex's middle stays the unit's)
      double[] fl = v5Face(V5_LDR, u);
      double lx = c.getX() - (fl[0] + fl[2]) / 2, ltop = c.getY() - (fl[1] - fl[2]) / 2 - fl[2];
      return x >= lx && x <= lx + fl[0] && y >= ltop && y <= ltop + fl[1] + fl[2];
    }
    if (u != null && !figures())   // blocks: the part of the Leader block that shows, above the unit's blocks
      return Math.abs(x - c.getX()) < R * 0.30 && y > c.getY() - R * 0.50 && y < c.getY() + R * 0.05;
    return Math.abs(x - c.getX()) < R * 0.34 && y > c.getY() - R * 0.45 && y < c.getY() + R * 0.32;
  }


  /**
   * The base cue: an imaginary elliptical base of which only the front half is outlined.
   * Figures: side colour (gold when ordered). Blocks: no faction colour, only state (ordered / can act / selected).
   */
  /** Finished for this turn, as shown: spent in movement or combat, or any ordered piece once combat is over (the end
   *  of the turn: Mark, 5 Nov 2026, after a Fire and Hold the units still looked ready to act). */
  static boolean spentShown(Game gm, Piece p) {
    if (p == null) return false;
    if (actingNow(gm, p)) return false;
    if (gm.isSpent(p)) return true;
    return p.ordered && !p.gone && p.side == gm.active() && gm.phase() == Game.Phase.END;
  }
  /** Acting now, whatever its own state: the attacker of the battle being fought, or a piece the side to act is asked to
   *  move, battle or advance (Take Ground, a breakthrough, Artillery Reposition after its combat). Public: the decision is
   *  on the table for both players. */
  static boolean actingNow(Game gm, Piece p) {
    Object[] bs = gm.battleInProgress();
    if (bs != null && p.id == (Integer) bs[0]) return true;
    Decision d = gm.decision();
    return d != null && d.side == p.side && (d.kind == Kind.MOVE || d.kind == Kind.COMBAT || d.kind == Kind.ADVANCE) && d.pieces.contains(p.id);
  }
  /**
   * Done, as shown (Mark, 10 Nov 2026): an ordered unit or Leader with no legal action left this turn, given the board as
   * it is now, has a grey hex outline (Mark, 11 Nov 2026: an outline, not a cast over the unit); it lights up again as soon as the board lets it act (an enemy unit retreating into
   * its range, say). Always on. It comes from Game.isSpent, which reads only the board, the played cards and the units'
   * own state, never a hand: the grey tells neither player anything they could not see. Units not ordered this turn are
   * never shown done. A Leader with an ordered unit that can still act is not shown done (it goes with the unit).
   */
  static boolean doneShown(Game gm, Piece p) {
    if (gm == null || p == null || !spentShown(gm, p)) return false;
    if (p.isLeader() && p.hex != null) {
      Piece u = gm.unitAt(p.hex);
      if (u != null && u.side == p.side && u.ordered && !spentShown(gm, u)) return false;
    }
    return true;
  }
  /**
   * Done as shown on this board (Mark, 10 Nov 2026): {@link #doneShown(Game, Piece)}, and
   * <ul>
   * <li>Q32, a Tactician card's default action (click the card, then an eligible Leader, who moves up to 3 hexes): while
   *     a Leader is being chosen, the eligible ones are lit; once one is chosen, every other Leader is shown done until he
   *     has moved; a Leader who has had a card's default action played on him this turn stays done;</li>
   * <li>Q33, Artillery Reposition: a unit for which it is offered, or that is taking its extra move, is lit.</li>
   * </ul>
   * dflt: the Leaders the selected card's default action could move now (GamePanel.defaultLeaderCandidates).
   */
  static boolean doneShown(Game gm, Piece p, Set<Integer> dflt) {
    if (gm == null || p == null) return false;
    if (repositionNow(gm, p)) return false;
    if (p.isLeader()) {
      if (dflt != null && dflt.contains(p.id)) return false;
      Integer mover = defaultMover(gm);
      if (mover != null) return p.id != mover;
      // ... but a Leader ordered by Leader Bonus Orders is ordered, and shown so until he is done (Mark, 15 Nov 2026: "LBO
      // should highlight the ordered leader or unit as normal. It was showing a grey highlight")
      if (!gm.tacticiansOn(p).isEmpty() && !actingNow(gm, p) && !(p.ordered && p.extraOrder && !gm.isSpent(p))) return true;
    }
    return doneShown(gm, p);
  }
  /** On this board: with the panel's default-action Leaders. */
  boolean shownDone(Piece p) { return doneShown(g(), p, panel == null ? null : panel.defaultLeaderCandidates()); }
  /** The Leader moving by a card's default action now (its hex is being chosen), or null. */
  static Integer defaultMover(Game gm) {
    Decision d = gm.decision();
    return d != null && d.kind == Kind.SELECT_HEX && d.msg != null && "prompt.tacHex.DEFAULT".equals(d.msg.key) && d.pieces.size() == 1 ? d.pieces.get(0) : null;
  }
  /** Artillery Reposition is offered for this unit now, or it is taking the card's extra move. */
  static boolean repositionNow(Game gm, Piece p) {
    Decision d = gm.decision();
    if (d == null || d.side != p.side || p.isLeader()) return false;
    if (d.kind == Kind.ADVANCE) return d.msg != null && "prompt.moveAfter.REPOSITION".equals(d.msg.key) && d.pieces.contains(p.id);
    if (d.kind != Kind.RESPOND) return false;
    String want = "TAC:" + Tactician.ARTILLERY_REPOSITION.name() + ":" + p.id;
    for (String o : d.options) if (GamePanel.bare(o).equals(want)) return true;
    return false;
  }
  void base(Graphics2D g, Piece p, Point2D c0, double w, double hgt, Decision d) {
    boolean figures = figures();
    Arc2D front = new Arc2D.Double(c0.getX() - w / 2, c0.getY() - hgt / 2 + 6, w, hgt, 180, 180, Arc2D.OPEN);
    boolean dflt = panel != null && panel.defaultLeaderCandidates().contains(p.id);   // a Leader that a card's default action could move
    boolean cand = (d != null && d.pieces.contains(p.id) && c.canAct(d.side) && ViewOptions.on(Opt.ORDER_HINTS) && !hintsOff()) || dflt;
    boolean sel = selected != null && selected == p.id;
    Stroke cap = null;
    if (figures && ViewOptions.on(Opt.FIGURE_BASES)) {   // the half-ring bases: a sub-option of figures (Mark, 10 Nov 2026)
      // a light ground base under the figures (as in the video), not a dark shadow
      g.setColor(new Color(236, 238, 205, 13)); g.fill(new Ellipse2D.Double(c0.getX() - w / 2, c0.getY() - hgt / 2 + 6, w, hgt));   // 95% transparent
      Color sc = sideColor(p.side);
      g.setColor(sc); g.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(front);   // orders are the blue hex border now
      hitShape(g, p.id, g.getStroke().createStrokedShape(front));   // a press on the unit's half-ring base means the unit (it crosses into the hex in front when tilted)
    }
    Object[] bat0 = g().battleInProgress();
    if (cand && bat0 != null && p.hex != null && p.hex.equals(bat0[1])) cand = false;   // the target: no white ring (Mark, 9 Nov 2026)
    if (cand && pendingTarget != null && p.hex != null && p.hex.equals(pendingTarget)) cand = false;
    if (cand && (!p.ordered || takeBack.piece() == p.id)) { g.setColor(new Color(255, 255, 255, 230)); g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 8, 5 }, 0)); g.draw(front); }
    // the selected unit: marked by its hex outline (paintUnitStates), not here
  }

  void paintUnit(Graphics2D g, Piece u, Point2D p, Decision d) {
    // a Garrison (Mark, 11 Nov 2026, as the rule has it): a spare Line Infantry block of its nation, drawn as any one-block
    // unit, with the Garrison marker the size and in the place of the square marker (below)
    boolean figures = figures();
    if (ViewOptions.on(Opt.LABELS) && !figures && !panelPaint && paintLabelPiece(g, u, p, d)) return;
    if (ViewOptions.on(Opt.V5) && !figures && !panelPaint && paintV5Piece(g, u, p, d)) return;
    String key = (figures ? "fig_" : "mini_") + artName(u) + ".png";
    BufferedImage im = figures ? Art.get(key) : slim(Art.get(key));
    int n = shownBlocks(u);
    // a unit in square keeps its blocks as they are (Mark, 5 Nov 2026: the blocks do not change size); the square counter shows it
    double[][] f = u.inSquare() && figures() ? squareForm(n) : FORM[Math.min(n, 6)];
    double w = u.type.arm == Arm.ARTILLERY ? R * 1.5 : R * 1.35, hh = R * 0.85;
    if (figures) { w = R * 1.62; hh = R * 0.98; }
    boolean spaced = !figures && im != null;   // blocks as on the GMT table: each block stands clear of the next
    if (spaced) { w = R * 1.55; hh = R * 1.2; }
    base(g, u, new Point2D.Double(p.getX(), p.getY() + (spaced ? R * 0.02 : R * 0.12)), w, hh, d);
    double sc = u.type.arm == Arm.INFANTRY ? 1.0 : u.type.arm == Arm.CAVALRY ? 0.9 : 0.88;
    if (u.type.arm == Arm.ARTILLERY && n <= 3) f = new double[][][] { {}, { {0, 0} }, { {-.28, -.12}, {.28, .14} }, { {-.32, -.22}, {.32, -.22}, {0, .17} } }[n];
    // figures stand where the unit's blocks would, each scaled up to fill its block's place, feet on the block's base
    // (Mark, 29 Nov 2026: "scale the figures up to use the space that the block would have used"); in square, the ring
    double boxH = Double.NaN;
    BufferedImage blockIm = figures && im != null && !u.inSquare() ? slim(Art.get("mini_" + artName(u) + ".png")) : null;
    if (blockIm != null) {
      double bsc = blockScale(u, blockIm);
      f = twoUp(u) ? twoUpForm(n, bsc, blockIm) : fileForm(n, bsc, blockIm);
      sc = figureScale(u, im); boxH = blockIm.getHeight() * bsc;
    } else if (figures && im != null) sc = figureScale(u, im);
    if (spaced) {
      // as on the back of the GMT box: each block stands a little behind and to the right of the one in front, drawn from
      // the back so the front block is whole. Cavalry and artillery in one file; infantry two up (Mark, 3 Nov 2026).
      boolean twoUp = twoUp(u);
      sc = blockScale(u, im);
      f = twoUp ? twoUpForm(n, sc, im) : fileForm(n, sc, im);
    }
    Composite old = g.getComposite();
    double spreadX = figures && blockIm == null ? 1.42 : 1.0, spreadY = figures && blockIm == null ? 1.12 : 1.0;
    double frontX = Double.NaN, frontY = 0, frontW = 0, frontH = 0, frontSc = 1;   // the front-right block (for the strength number)
    boolean groupShadow = figures && im != null;   // one shadow for the group (core GroupShadow)
    ccue.ui.GroupShadow.Edges edges = groupShadow ? new ccue.ui.GroupShadow.Edges() : null;
    int fk = 0, bi = 0;
    double[][] ground = spaced && im != null && groundStanding() ? groundForm(n, groundTwoUp(u, n), faceWidth(im) / ART_PX_PER_MM, unitWithLeader, fileMore(u), fileSpread(u)) : null;
    double sc0 = sc;
    if (ground != null && u.inSquare()) ground = backForSquare(ground, faceWidth(im) / ART_PX_PER_MM, f.length);
    pairSpots = null;
    double[][] pair = ground == null || Game.alphaRules || unitWithLeader ? null : centredPair(u, f.length, ground, im);
    if (pair != null) ground = pair;   // with its counters, centred in the hex together (pairSpots)
    squareSpot = null;
    if (preSquared) { preSquared = false; squareDrawn = true; }   // drawn already, behind the Leader's block
    else squareDrawn = u.inSquare() && im != null && f.length > 0 && paintSquareUnder(g, u, p, f, ground, im, sc0, spreadX, spreadY, blockIm, boxH);
    // a round counter (Conscript, trained, Paper Strength) on the ground, before the blocks: tilted, flat on the board's
    // plane in a clear spot of the hex, clear of the square counter (Mark, 22 Dec 2026: "keep the markers out of the way
    // and respect the 'lie flat' 3d perspective"); else tucked under the front-left block's foot
    if (f.length == 0 || !(ground != null || spaced && (u.paperStrength() || u.hungarian)) || !paintCounterOnPlane(g, u, p, f, ground, im, sc0, spreadX, spreadY, boxH)) paintConscript(g, u, p, spaced ? f : null, sc0, im, spreadX, spreadY);
    if (groupShadow) {   // one shadow for the whole group, on the ground before any figure: never per figure, never over
      // another figure (Mark, 29 Dec 2026: "shadowing should be done for the group as a whole, not individual figures and
      // definately not obscuring other figures"; core GroupShadow)
      List<Shape> feet = new ArrayList<>(); int gi = 0;
      for (double[] o : f) {
        double fx = p.getX() + o[0] * R * spreadX, fy = p.getY() + o[1] * R * spreadY, fs = sc0;
        if (ground != null) { double[] st = standOn(p, ground[gi++], im, sc0); fx = st[0]; fy = st[1]; fs = st[2]; }
        double iw = im.getWidth() * fs, ih = im.getHeight() * fs;
        if (!Double.isNaN(boxH)) fy += (boxH - ih) / 2;
        feet.add(ccue.ui.GroupShadow.foot(fx, fy + ih * 0.48, iw * 0.913));
      }
      ccue.ui.GroupShadow.paint(g, feet);
    }
    for (double[] o : f) {
      double bx = p.getX() + o[0] * R * spreadX, by = p.getY() + o[1] * R * spreadY;
      if (ground != null) {   // tilted: each block stands on its own place on the ground of its hex (Mark, 18 Dec 2026)
        double[] st = standOn(p, ground[bi++], im, sc0); bx = st[0]; by = st[1]; sc = st[2];
      }
      if (im != null) {
        double iw = im.getWidth() * sc, ih = im.getHeight() * sc;
        if (!Double.isNaN(boxH)) by += (boxH - ih) / 2;   // a figure's feet where its block's base would be
        if (figures) {   // a very faint edge on the figures already drawn behind (core GroupShadow.Edges, Mark "ok+")
          if (edges != null) edges.before(g, im, bx - iw / 2, by - ih / 2, iw, ih);
          drawFigure(g, u, im, bx - iw / 2, by - ih / 2, iw, ih, fk++);   // striding while it moves
          if (edges != null) edges.after(im, bx - iw / 2, by - ih / 2, iw, ih);
        }
        else { if (tilting()) blockShadow(g, im, bx - iw / 2, by - ih / 2, sc); drawArt(g, im, bx - iw / 2, by - ih / 2, iw, ih); }   // to the sub-pixel: true size at any zoom
        noteArt(u.id, bx - iw / 2, by - ih / 2, iw, ih, sc, figures); hitArt(g, u.id, im, bx - iw / 2, by - ih / 2, iw, ih);
        double top = by - ih / 2 + ART_CLEAR * sc;   // (the art has a clear row above the block)
        if (Double.isNaN(unitTop) || top < unitTop) unitTop = top;
        if (Double.isNaN(frontX) || by > frontY + 1 || (Math.abs(by - frontY) <= 1 && bx > frontX)) { frontX = bx; frontY = by; frontW = iw; frontH = ih; frontSc = sc; }
      } else { g.setColor(sideColor(u.side)); g.fill(new Rectangle2D.Double(bx - 14, by - 14, 28, 28)); noteBox(u.id, bx - 14, by - 14, 28, 28); hitBox(g, u.id, bx - 14, by - 14, 28, 28); }
    }
    g.setComposite(old);
    try { paintUnitMarkers(g, u, p); } finally { squareDrawn = false; pairSpots = null; }
    if (ViewOptions.on(Opt.LABELS) && !figures && labelsShown()) paintV4Label(g, u, p);
    // strength pip (not on the chooser's preview: Mark, 4 Nov 2026); always with Labels (#323)
    if ((ViewOptions.on(Opt.STRENGTH) || ViewOptions.on(Opt.LABELS)) && panel != null && labelsShown()) {
    String s = String.valueOf(n);
    if (spaced && !Double.isNaN(frontX)) {   // blocks: at the bottom right of the front block, on its side, clear of the label
      // One block's numeral at its one size on the front-right block's picture (core PieceSizes.numeralMm, v0.199.0; Mark,
      // 30 Dec 2026, 19:25: "the multi-block may as well use the same form of strength number label as single block.
      // placed on the front-right block"); the block art (tools/blocks.py): face at (CLEAR, CLEAR + DEPTH_Y), the art
      // PAD_W wider and PAD_H taller than it, the picture 1 mm inside it
      double k = frontSc, mm = ART_PX_PER_MM * k, fx = frontX - frontW / 2 + ART_CLEAR * k, fy = frontY - frontH / 2 + (ART_CLEAR + ART_DEPTH_Y) * k;
      double fw = frontW - ART_PAD_W * k, fh = frontH - ART_PAD_H * k;
      ccue.ui.PieceSizes.numeralMm(g, n, fx + mm, fy + mm, fw - 2 * mm, fh - 2 * mm, mm);
    } else ccue.ui.PieceSizes.strengthDisc(g, s, p.getX() - R * 0.62, p.getY() + R * 0.55, ccue.ui.PieceSizes.STRENGTH_MM * UNITS_PER_MM);
    }
  }
  /** The counter a unit in square shows (on the board, and under its label on the hover card): the lead army's square
   *  marker for the whole side (Mark, 5 Nov 2026: the Portuguese have none of their own; British here), numbered by its
   *  card slot; 200-299 a spare marker (Hasty Square), the generic one (Mark, 29 Nov 2026); a Battalion Mass (100-199) the
   *  Battalion Mass counter (Wertingen playtest, 23 Nov 2026, [t7.4.203]). Null when not in square. */
  static BufferedImage squareCounter(Game gm, Piece u) {
    if (u == null || !u.inSquare()) return null;
    Nation lead = gm == null ? u.nation : gm.scenario.sideNation.getOrDefault(u.side, u.nation);
    BufferedImage sq = squareMarker(lead, u.squareSlot >= 300 ? Math.min(4, u.squareSlot - 300) : Game.hastyMarker(u) ? u.squareSlot - Game.HASTY_MARKER : u.squareSlot >= 200 ? 0 : u.squareSlot >= 100 ? Math.min(4, u.squareSlot - 100) : u.squareSlot);
    if (u.squareSlot >= 100 && u.squareSlot < 200) { BufferedImage bm = Art.get("counter_BM.png"); if (bm != null) sq = bm; }
    return sq;
  }
  /** Shadows in the shape of the counter's own art (its alpha), cached per image and alpha. */
  static final Map<BufferedImage, BufferedImage> COUNTER_SHADOWS = Collections.synchronizedMap(new java.util.WeakHashMap<>());
  /**
   * A counter's drop shadow, size sz at (x, y): the counter's own outline, so a round counter (Battalion Mass) casts a
   * round shadow (Mark, 13 Dec 2026: "the square background is not required and looks messy (to the round BM counter)");
   * a square counter still casts a square one.
   */
  static void counterShadow(Graphics2D g, BufferedImage im, int x, int y, int sz, int alpha) {
    BufferedImage sh = COUNTER_SHADOWS.computeIfAbsent(im, k -> {
      BufferedImage b = new BufferedImage(k.getWidth(), k.getHeight(), BufferedImage.TYPE_INT_ARGB);
      for (int yy = 0; yy < k.getHeight(); yy++) for (int xx = 0; xx < k.getWidth(); xx++) b.setRGB(xx, yy, ((k.getRGB(xx, yy) >>> 24) & 0xff) << 24);
      return b;
    });
    java.awt.Composite c = g.getComposite();
    g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, alpha / 255f));
    g.drawImage(sh, x, y, sz, sz, null);
    g.setComposite(c);
  }
  /** A unit in square, tilted: its blocks (and Leader) stand as far back in the hex as they fit, leaving the ground in
   *  front for the square counter (a copy: the layouts are cached). */
  static double[][] backForSquare(double[][] ground, double w, int n) { return GROUND_BLOCKS.standBack(ground, w, n); }
  /** The square counter was drawn under this unit, on the ground (paintSquareUnder), so paintUnitMarkers leaves it out. */
  boolean squareDrawn;
  /** The square counter was drawn before the unit's Leader (flat, with a Leader). */
  boolean preSquared;
  /** Where paintSquareUnder put the square counter (its centre, board units from the hex centre), or null. */
  double[] squareSpot;
  /**
   * Tilted Blocks view, full build: the square (or Battalion Mass) counter [0] and the round counter [1] (Paper Strength,
   * Hungarian +1) lie on the board beside or behind the blocks where the whole counter shows, 1.5 mm clear of every block,
   * of the ground a block hides and of each other; in front of the blocks only when nothing else fits; up to 3 mm over
   * the hex's edge, ranked by the share outside (Mark, 1 Jan 2027: the tilted One block rule "beside/behind where fully
   * visible, front only if no room"; 21:37 "CCN is good to go"). Null for a counter the unit does not show. Units from
   * the hex centre, x right, y towards the player. 12 Days (alphaRules) never calls it.
   */
  double[][] tiltedSpots(Piece u, int nBlocks, double[][] ground, BufferedImage im) {
    if (ground == null || im == null) return null;
    boolean sq = u.inSquare(), rd = g() != null && conscriptShown(g(), u);
    if (!sq && !rd) return null;
    double mm = UNITS_PER_MM, gap = 1.5 * mm, side = ART_DEPTH_X / ART_PX_PER_MM, w = faceWidth(im) / ART_PX_PER_MM;
    List<double[]> hide = new ArrayList<>();
    double minX = 1e9, maxX = -1e9, frontY = -1e9, backY = 1e9;
    for (int i = 0; i < ground.length; i++) {
      double[] o = ground[i]; double ww = i >= nBlocks ? 22 : w, hh = ww;   // the block's face is about as tall as wide
      // its footprint and the ground it hides behind it (a 45 degree board: as far back as it stands tall)
      hide.add(new double[] { (o[0] - ww / 2) * mm, (o[1] - BLOCK_DEPTH_MM - hh) * mm, (o[0] + ww / 2 + side) * mm, o[1] * mm });
      minX = Math.min(minX, (o[0] - ww / 2) * mm); maxX = Math.max(maxX, (o[0] + ww / 2 + side) * mm);
      frontY = Math.max(frontY, o[1] * mm); backY = Math.min(backY, (o[1] - BLOCK_DEPTH_MM - hh) * mm);
    }
    double c30 = Math.cos(Math.PI / 6), rr = R - 1 / c30, hx = rr * c30, over = 3 * mm;
    double[][] out = new double[2][];
    double[] sizes = { sq ? squareSize(u) : 0, rd ? counterMm(u) * mm : 0 };
    for (int k = 0; k < 2; k++) {
      if (sizes[k] <= 0) continue;
      double half = sizes[k] / 2, best = 1e18; double[] spot = null;
      for (double cy = -R; cy <= R; cy += 1)
        for (double cx = -R; cx <= R; cx += 1) {
          boolean ok = true;
          for (double x : new double[] { cx - half, cx + half }) for (double y : new double[] { cy - half, cy + half })
            if (Math.abs(x) > hx + over || Math.abs(x) / SQ3 + Math.abs(y) > rr + over / c30) ok = false;
          if (!ok) continue;
          int all = 0, shown = 0, near = 0, outN = 0;
          for (int a = 0; a < 9; a++) for (int b = 0; b < 9; b++) {
            double x = cx - half + sizes[k] * (a + 0.5) / 9, y = cy - half + sizes[k] * (b + 0.5) / 9;
            all++;
            boolean hid = false, close = false;
            for (double[] h : hide) {
              if (x > h[0] && x < h[2] && y > h[1] && y < h[3]) hid = true;
              if (x > h[0] - gap && x < h[2] + gap && y > h[1] - gap && y < h[3] + gap) close = true;
            }
            if (!hid) shown++;
            if (close) near++;
            if (Math.abs(x) > hx || Math.abs(x) / SQ3 + Math.abs(y) > rr) outN++;
          }
          // nearest the blocks: beside them, or behind the ground they hide; in front only if nothing else fits
          double dx = Math.max(0, Math.max(minX - (cx + half), (cx - half) - maxX)), dy = Math.max(0, Math.max(backY - (cy + half), (cy - half) - frontY));
          boolean front = cy > frontY;   // its middle in front of the front blocks' feet
          double cost = (near == 0 ? 0 : 5000 + (all - shown) * 100000.0 / all) + outN * 3000.0 / all + (front ? 2000 : 0) + Math.hypot(dx, dy) + (cx < (minX + maxX) / 2 ? 0.5 : 0);
          if (cost < best) { best = cost; spot = new double[] { cx, cy }; }
        }
      if (spot != null) { out[k] = spot; hide.add(new double[] { spot[0] - half, spot[1] - half, spot[0] + half, spot[1] + half }); }
    }
    return out;
  }
  /** Where centredPair put the counters of the unit being painted ({square, round}), or null. */
  double[][] pairSpots;
  /**
   * A unit with no Leader and its counters stand centred in the hex together (#227, Mark, 2 Jan 2027: "the single block
   * & counter combination should be positioned centred within its hex"): the blocks where they stand, the counters by
   * them (tiltedSpots), then all of it moved so that the middle of the whole, as seen, is the middle of the hex; less far
   * when that would put more of it over the hex's edge. Gives the blocks' places and sets {@link #pairSpots}; null (and
   * nothing set) for a unit that shows no counter. With a Leader the places Mark approved on 1 Jan 2027 stay.
   */
  double[][] centredPair(Piece u, int nBlocks, double[][] ground, BufferedImage im) {
    double[][] ts = tiltedSpots(u, nBlocks, ground, im);
    if (ts == null || ts[0] == null && ts[1] == null) return null;
    double mm = UNITS_PER_MM, side = ART_DEPTH_X / ART_PX_PER_MM, w = faceWidth(im) / ART_PX_PER_MM;
    List<double[]> foot = new ArrayList<>(), seen = new ArrayList<>();   // what touches the board; what is seen (core CentredPair)
    for (double[] o : ground) {
      foot.add(new double[] { (o[0] - w / 2) * mm, (o[1] - BLOCK_DEPTH_MM) * mm, (o[0] + w / 2) * mm, o[1] * mm });
      seen.add(new double[] { (o[0] - w / 2) * mm, (o[1] - BLOCK_DEPTH_MM - w) * mm, (o[0] + w / 2 + side) * mm, o[1] * mm });   // seen as far back as it stands tall
    }
    for (int k = 0; k < 2; k++) if (ts[k] != null) {
      double half = (k == 0 ? squareSize(u) : counterMm(u) * mm) / 2; double[] b = { ts[k][0] - half, ts[k][1] - half, ts[k][0] + half, ts[k][1] + half };
      foot.add(b); seen.add(b);
    }
    double[] d = ccue.ui.CentredPair.shift(seen, foot, R); double dx = d[0], dy = d[1];
    double[][] out = new double[ground.length][];
    for (int i = 0; i < ground.length; i++) { out[i] = ground[i].clone(); out[i][0] += dx / mm; out[i][1] += dy / mm; }
    for (double[] t : ts) if (t != null) { t[0] += dx; t[1] += dy; }
    pairSpots = ts;
    return out;
  }
  /** How far the worst corner of these boxes, moved by (dx, dy), lies over the hex's edge (board units; 0: all inside). */
  static double overEdge(List<double[]> boxes, double dx, double dy) { return ccue.ui.CentredPair.overEdge(boxes, dx, dy, R); }
  /**
   * The unit's round counter (tilted: Conscript, trained, Paper Strength; flat: Paper Strength; see {@link #conscriptShown}) lies flat on
   * the board's plane, in perspective, in a clear spot of its hex (Mark, 22 Dec 2026: "keep the markers out of the way
   * and respect the 'lie flat' 3d perspective"), as the square counter does (paintSquareUnder): as near the front-left
   * block's foot as leaves it whole in sight, never on ground a block hides, never on the square counter. Drawn before
   * the blocks. False when it has nothing to show or no spot is clear (paintConscript then draws it as before).
   */
  boolean paintCounterOnPlane(Graphics2D g, Piece u, Point2D p, double[][] f, double[][] ground, BufferedImage im, double sc, double spreadX, double spreadY, double boxH) {
    if (g() == null || im == null || !conscriptShown(g(), u)) return false;
    boolean plane = ground != null;
    if (plane && (!tilting() || planeBase == null || panelPaint)) return false;
    BufferedImage art = markerArt(u);
    double d = counterMm(u) * UNITS_PER_MM, r = d / 2, c30 = Math.cos(Math.PI / 6);
    List<double[]> hide = new ArrayList<>();
    double tx, ty;
    if (plane) {
      double side = ART_DEPTH_X / ART_PX_PER_MM, w = faceWidth(im) / ART_PX_PER_MM, minX = 1e9, frontY = -1e9;
      for (int i = 0; i < ground.length; i++) {
        double[] o = ground[i]; double ww = i >= f.length ? 22 : w;   // an attached Leader's block is the last entry
        hide.add(new double[] { (o[0] - ww / 2) * UNITS_PER_MM, (o[1] - BLOCK_DEPTH_MM - ww) * UNITS_PER_MM, (o[0] + ww / 2 + side) * UNITS_PER_MM, o[1] * UNITS_PER_MM });
        if (i < f.length) { minX = Math.min(minX, o[0] - ww / 2); frontY = Math.max(frontY, o[1]); }
      }
      tx = minX * UNITS_PER_MM + r; ty = frontY * UNITS_PER_MM + r * 0.6;   // just in front of the front-left block's foot
    } else {   // flat: every block picture; as near the front-left block's foot as leaves it whole in sight
      double minX = 1e9, foot = -1e9;
      for (double[] o : f) {
        double bx = o[0] * R * spreadX, by = o[1] * R * spreadY, iw = im.getWidth() * sc, ih = im.getHeight() * sc;
        if (!Double.isNaN(boxH)) by += (boxH - ih) / 2;
        hide.add(new double[] { bx - iw / 2 + 2, by - ih / 2 + 2, bx + iw / 2 - 2, by + ih / 2 - 2 });
        minX = Math.min(minX, bx - iw / 2); foot = Math.max(foot, by + ih / 2);
      }
      if (unitWithLeader) { Point2D ls = leaderSpot(p, u); double lh = 22 * UNITS_PER_MM / 2; hide.add(new double[] { ls.getX() - p.getX() - lh, ls.getY() - p.getY() - lh, ls.getX() - p.getX() + lh, ls.getY() - p.getY() + lh }); }
      tx = minX + r; ty = foot + r * 0.4;
    }
    if (squareSpot != null) { double h = squareSize(u) / 2 + 1; hide.add(new double[] { squareSpot[0] - h, squareSpot[1] - h, squareSpot[0] + h, squareSpot[1] + h }); }
    else if (u.inSquare()) { double sx = -R * 1.0 + SQUARE_SZ / 2, sy = -R * 0.72 + SQUARE_SZ / 2, h = SQUARE_SZ / 2 + 1; hide.add(new double[] { sx - h, sy - h, sx + h, sy + h }); }   // drawn over the unit at the upper left
    double rr = R - 2 / c30, hx = rr * c30, best = -1e18;
    double[] spot = null;
    for (double cy = -R; cy <= R; cy += 1.5)
      for (double cx = -R; cx <= R; cx += 1.5) {
        boolean in = true;
        for (int a = 0; a < 8 && in; a++) {   // the disc's rim inside the hex
          double x = cx + r * Math.cos(a * Math.PI / 4), y = cy + r * Math.sin(a * Math.PI / 4);
          if (Math.abs(x) > hx || Math.abs(x) / SQ3 + Math.abs(y) > rr) in = false;
        }
        if (!in) continue;
        int shown = 0, all = 0;
        for (int a = 0; a < 7; a++) for (int b = 0; b < 7; b++) {
          double x = cx - r + d * (a + 0.5) / 7, y = cy - r + d * (b + 0.5) / 7;
          if (Math.hypot(x - cx, y - cy) > r) continue;
          all++;
          boolean hid = false;
          for (double[] h : hide) if (x > h[0] && x < h[2] && y > h[1] && y < h[3]) { hid = true; break; }
          if (!hid) shown++;
        }
        double score = (all - shown == 0 ? 100000 : shown * 1000) - Math.hypot(cx - tx, cy - ty);
        if (score > best) { best = score; spot = new double[] { cx, cy }; }
      }
    if (plane && !Game.alphaRules) { double[][] ts = pairSpots != null ? pairSpots : tiltedSpots(u, f.length, ground, im); if (ts != null && ts[1] != null) spot = ts[1]; }   // tilted: beside or behind, whole (tiltedSpots)
    if (spot == null) return false;
    Graphics2D gq = plane ? new ProjectingGraphics((Graphics2D) planeBase.create(), tilt, ProjectingGraphics.Mode.PLANE) : (Graphics2D) g.create();
    try {
      gq.setComposite(g.getComposite());
      gq.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      gq.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      double x = p.getX() + spot[0] - r, y = p.getY() + spot[1] - r;
      if (flatBevel() && !plane) art = ccue.ui.Bevel.of(art);   // flat: bevelled (core Bevel)
      else { gq.setColor(new Color(20, 22, 10, 80)); gq.fill(new Ellipse2D.Double(x + 1.5, y + 2, d, d)); }   // its contact shadow
      if (art != null) gq.drawImage(art, (int) Math.round(x), (int) Math.round(y), (int) Math.round(d), (int) Math.round(d), null);
      else { gq.setColor(new Color(0x2f6b2f)); gq.fill(new Ellipse2D.Double(x, y, d, d)); }
    } finally { gq.dispose(); }
    return true;
  }
  /** Counters and markers bevelled, face-on, with no drop shadow: the flat views of the full build (core Bevel). */
  boolean flatBevel() { return !Game.alphaRules && !tilting(); }
  /** paintPieces' own Graphics while tilted, for drawing on the board's plane from inside a hex's upright drawing. */
  Graphics2D planeBase;
  /** The square counter's size on the board (units: 44, about 18 mm). */
  static final double SQUARE_SZ = 44;
  /** The counter a unit in square shows, across (units): the square counter's 44, or the round Battalion Mass counter's
   *  3/4" (GMT's round counter one step up from the common size; Mark, 22 Dec 2026). */
  static double squareSize(Piece u) { return u != null && u.squareSlot >= 100 && u.squareSlot < 200 ? CONSCRIPT_MM * UNITS_PER_MM : SQUARE_SZ; }
  /**
   * The square counter under the unit, flat on the ground in a clear spot of its hex (Mark, 19 Dec 2026: "square tokens
   * should underlay figures, and be placed 'on the board' in perspective mode. shift the marker into a clear area within
   * the infantry unit's hex where space allows"): drawn before the blocks or figures, on the board's plane when tilted, as
   * near its old place at the hex's upper left as leaves it whole in sight (tilted, not behind a block, which hides the
   * ground behind it). False when no spot is clear: it then goes over the unit at the upper left as before.
   */
  boolean paintSquareUnder(Graphics2D g, Piece u, Point2D p, double[][] f, double[][] ground, BufferedImage im, double sc, double spreadX, double spreadY, BufferedImage blockIm, double boxH) {
    BufferedImage sq = squareCounter(g(), u);
    if (sq == null) return false;
    double size = squareSize(u), half = size / 2, c30 = Math.cos(Math.PI / 6);
    // candidate spots inside the hex, each scored by how much of the counter shows (the rest under the blocks or figures,
    // or, tilted, on ground a block hides), then by nearness to where it would sit beside the unit's front at the left
    List<double[]> hide = new ArrayList<>();   // regions that hide the counter, in board units from the hex centre
    double tx, ty;
    if (ground != null) {   // tilted blocks: each block's footprint and the ground behind it, as far back as it stands tall
      double side = ART_DEPTH_X / ART_PX_PER_MM, w = faceWidth(im) / ART_PX_PER_MM, minX = 1e9, frontY = -1e9;
      for (int i = 0; i < ground.length; i++) {
        double[] o = ground[i]; double ww = i >= f.length ? 22 : w;   // an attached Leader's block is the last entry
        hide.add(new double[] { (o[0] - ww / 2) * UNITS_PER_MM, (o[1] - BLOCK_DEPTH_MM - ww) * UNITS_PER_MM, (o[0] + ww / 2 + side) * UNITS_PER_MM, o[1] * UNITS_PER_MM });
        if (i < f.length) { minX = Math.min(minX, o[0] - ww / 2); frontY = Math.max(frontY, o[1]); }
      }
      tx = minX * UNITS_PER_MM - half - 2; ty = frontY * UNITS_PER_MM - half;
    } else {   // flat, or figures: every block or figure picture
      for (double[] o : f) {
        double bx = o[0] * R * spreadX, by = o[1] * R * spreadY, iw = im.getWidth() * sc, ih = im.getHeight() * sc;
        if (!Double.isNaN(boxH)) by += (boxH - ih) / 2;
        hide.add(new double[] { bx - iw / 2 + 2, by - ih / 2 + 2, bx + iw / 2 - 2, by + ih / 2 - 2 });
      }
      if (unitWithLeader) { Point2D ls = leaderSpot(p, u); double lh = 22 * UNITS_PER_MM / 2; hide.add(new double[] { ls.getX() - p.getX() - lh, ls.getY() - p.getY() - lh, ls.getX() - p.getX() + lh, ls.getY() - p.getY() + lh }); }
      tx = -R + half; ty = -R * 0.72 + half;
    }
    double rr = R - 2 / c30, hx = rr * c30, best = -1e18;
    double[] spot = null;
    for (double cy = -R; cy <= R; cy += 2)
      for (double cx = -R; cx <= R; cx += 2) {
        boolean in = true;
        for (double x : new double[] { cx - half, cx + half }) for (double y : new double[] { cy - half, cy + half })
          if (Math.abs(x) > hx || Math.abs(x) / SQ3 + Math.abs(y) > rr) in = false;
        if (!in) continue;
        int shown = 0;
        for (int a = 0; a < 7; a++) for (int b = 0; b < 7; b++) {
          double x = cx - half + size * (a + 0.5) / 7, y = cy - half + size * (b + 0.5) / 7;
          boolean hid = false;
          for (double[] h : hide) if (x > h[0] && x < h[2] && y > h[1] && y < h[3]) { hid = true; break; }
          if (!hid) shown += b < 2 ? 3 : 1;   // the top, with SQUARE and its number, counts most
        }
        double score = shown * 1000 - Math.hypot(cx - tx, cy - ty);
        if (score > best) { best = score; spot = new double[] { cx, cy }; }
      }
    if (ground != null && !Game.alphaRules) { double[][] ts = pairSpots != null ? pairSpots : tiltedSpots(u, f.length, ground, im); if (ts != null && ts[0] != null) spot = ts[0]; }   // tilted: beside or behind, whole (tiltedSpots)
    if (ground == null && unitWithLeader && !Game.alphaRules && !tilting()) {   // flat with a Leader: right of his block, raised as far as the hex allows (core FlatBlocks; Mark, 1 Jan 2027 17:27-17:33)
      BufferedImage bi = slim(Art.get("mini_" + artName(u) + ".png"));
      if (bi != null) {
        ccue.ui.FlatBlocks.Ask a = flatAsk(shownBlocks(u), twoUp(u), blockScale(u, bi), bi, true); a.marker = true;
        double[] m = flat().markerNear(a, flat().solve(a), size / UNITS_PER_MM);
        spot = new double[] { m[0] * UNITS_PER_MM, m[1] * UNITS_PER_MM };
      }
    }
    if (spot == null) return false;
    squareSpot = spot;
    boolean plane = tilting() && planeBase != null && !panelPaint;
    Graphics2D gq = plane ? new ProjectingGraphics((Graphics2D) planeBase.create(), tilt, ProjectingGraphics.Mode.PLANE) : (Graphics2D) g.create();
    try {
      gq.setComposite(g.getComposite());
      gq.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      int sz = (int) Math.round(size), x = (int) Math.round(p.getX() + spot[0] - half), y = (int) Math.round(p.getY() + spot[1] - half);
      if (flatBevel() && !plane) sq = ccue.ui.Bevel.of(sq);   // flat: bevelled, no drop shadow (core Bevel; Mark, 1 Jan 2027)
      else counterShadow(gq, sq, x + 3, y + 3, sz, 90);   // the counter's own shape (round for Battalion Mass)
      gq.drawImage(sq, x, y, sz, sz, null);
    } finally { gq.dispose(); }
    return true;
  }
  /** The markers on a unit: square, Garrison, La Garde Recule's banner (Paper Strength, Hungarian +1: paintConscript). */
  void paintUnitMarkers(Graphics2D g, Piece u, Point2D p) {
    if (u.inSquare() && !squareDrawn) {   // the GMT square counter, at the hex's upper left, over the blocks' edge, with a shadow so it reads on any ground
      // the lead army's counters for the whole side (Mark, 5 Nov 2026: the Portuguese have none of their own; British here)
      BufferedImage sq = squareCounter(g(), u);
      if (sq != null) {
        int sz = (int) Math.round(squareSize(u)), sx = (int) (p.getX() - R * 1.0), sy = (int) (p.getY() - R * 0.72);
        if (flatBevel()) sq = ccue.ui.Bevel.of(sq);
        else counterShadow(g, sq, sx + 3, sy + 3, sz, 90);   // the counter's own shape: round for Battalion Mass (Mark, 13 Dec 2026)
        g.drawImage(sq, sx, sy, sz, sz, null);
      }
    }
    if (u.type != null && u.type.code.equals("GAR")) {   // the Garrison marker where a square marker goes, the same size
      BufferedImage gm0 = Art.get("garrison_" + garrisonCode(u.nation) + ".png");
      if (gm0 != null) {
        int sz = 44, sx = (int) (p.getX() - R * 1.0), sy = (int) (p.getY() - R * 0.72);
        g.setColor(new Color(0, 0, 0, 90)); g.fillRoundRect(sx + 3, sy + 3, sz, sz, 6, 6);
        Object oldI = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(gm0, sx, sy, sz, sz, null);
        if (oldI != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oldI);
        g.setColor(new Color(30, 30, 30)); g.setStroke(new BasicStroke(1f)); g.drawRoundRect(sx, sy, sz, sz, 6, 6);
      }
    }
    if (g() != null && Community.gardeToken(g(), u)) {   // The Grumblers: La Garde Recule!, the French Victory Banner token on an Old Guard unit
      BufferedImage vb = Art.get("vb_FRENCH.png");
      if (vb != null) {
        int vh = 26, vw = Math.max(1, vb.getWidth() * vh / Math.max(1, vb.getHeight()));
        int mx = (int) (p.getX() + R * 0.72 - vw / 2.0), my = (int) (p.getY() - R * 0.62 - vh / 2.0);
        g.setColor(new Color(0, 0, 0, 90)); g.fillRoundRect(mx + 2, my + 2, vw, vh, 4, 4);
        g.drawImage(vb, mx, my, vw, vh, null);
      }
    }
  }
  /**
   * Labels, the v4 module's way (Mark, 14 Nov 2026: "the pictogram - without the unit type strip, but with the mnemonic
   * above and a strength indicator (white circle, black number 1-6)"): one picture of the unit (its block sticker with
   * the strip naming the unit type cut off), the mnemonic on its tag above, and the strength in a white circle. The
   * markers (square, Garrison, Conscript and the rest) are drawn as with blocks. False when the picture is missing (blocks
   * are drawn instead).
   */
  boolean paintLabelPiece(Graphics2D g, Piece u, Point2D p, Decision d) {
    BufferedImage im = pictogram(artName(u));
    if (im == null) return false;
    // the v4 counter (CCNapoleonics 4.2.10, e.g. fre_LN.png, 57 x 55): a frame in the nation's colour, a band across the
    // top (10 of 55) that carries the mnemonic tag, a thin edge (2 of 57) round the picture; the strength (str4.png) on a
    // white disc at the lower right corner. Drawn here from the UE stickers at full resolution.
    // sizes measured from the v4 module at Rolica (Mark, 20 Nov 2026: "this is what the sizes should be relative to each
    // other and to the hexs"): a counter 0.65 of the hex's width and 0.95 of that high, artillery 1.2 times as wide
    // sizes: the shared label sizes, the same in every game (core PieceSizes; Mark, 30 Dec 2026: "go with medium but
    // the CCN will need an army colour border"): the frame's edge is that border, 1.2 mm
    ccue.ui.PieceSizes.Kind kind = sharedKind(u);
    double[] pm = protoMm(u);   // GMT's block sizes, the label the size of its block; one army-colour edge on every label (core PieceSizes.BORDER_MM)
    double w4 = 16 * UNITS_PER_MM, w = pm[0] * UNITS_PER_MM, side = ccue.ui.PieceSizes.BORDER_MM * UNITS_PER_MM, band = w4 * 10 / 57.0, h = pm[1] * UNITS_PER_MM;
    double picW = w - 2 * side, picH = h - band - side;
    p = sharedUnitAt(u, p, false);
    double x = p.getX() - w / 2, y = p.getY() - h / 2;
    base(g, u, new Point2D.Double(p.getX(), p.getY() + R * 0.02), R * 1.55, R * 1.2, d);
    // the frame, the band and the picture filling its window, cropped evenly (core PieceLook.labelCounter)
    ccue.ui.OneBlockLayout.Places lp = labelLayout(u);
    if (lp != null) ccue.ui.PieceLook.labelCounterBevelled(g, im, nationColour(blockNation(u)), x, y, w, h, side, band, BoardCanvas::drawArt);   // face-on, bevelled (the approved labels sheet)
    else ccue.ui.PieceLook.labelCounter(g, im, nationColour(blockNation(u)), x, y, w, h, side, band, BoardCanvas::drawArt);
    unitTop = Double.isNaN(unitTop) || y < unitTop ? y : unitTop;
    noteBox(u.id, x, y, w, h); hitBox(g, u.id, x, y, w, h);
    if (!(lp != null && lp.flat != null && markerArt(u) != null)) paintConscript(g, u, p, null, 1, null, 1, 1);   // Labels: drawn already, behind (paintOneFlat)
    boolean sq0 = squareDrawn; if (lp != null && lp.marker != null) squareDrawn = true;   // Labels: drawn already, behind the Leader (paintOneMarker)
    try { paintUnitMarkers(g, u, p); } finally { squareDrawn = sq0; }
    Object aa = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    if (labelSizes()) ccue.ui.PieceSizes.codeMm(g, v4Mnemonic(u), p.getX(), y + band / 2, UNITS_PER_MM);   // the code in the numeral's form, one size on every label (core v0.215.0)
    else ccue.ui.PieceLook.labelTag(g, v4Mnemonic(u), p.getX(), y, band);   // the tag in the top band: black capitals on white, as v4's unit_*.png
    if (panel != null)   // the strength: Medieval's numeral, as far from the picture's corner as in every game (core PieceSizes)
      ccue.ui.PieceSizes.numeralMm(g, shownBlocks(u), x + side, y + band, w - 2 * side, h - band - side, UNITS_PER_MM);   // one size on every piece (core v0.199.0; Mark, 30 Dec 2026, 19:06)
    if (aa != null) g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa);
    return true;
  }
  /**
   * The v5 module's counter (CCN 5.2, Mark, 18 Nov 2026: "looks like v5.1"): one block standing on the hex, seen a little
   * from above and to the right, as v5's fre_LN.png and the rest draw it (90 x 90: a front face of 76 with the sticker
   * inside a 5-wide frame in the nation's colour, the block's top and right side 14 deep, lighter and darker). The whole
   * sticker is on the face, its unit-type strip included. The strength is on a white disc at the lower right, as with
   * Labels; the markers are drawn as with blocks. False when the sticker is missing (blocks are drawn instead).
   */
  boolean paintV5Piece(Graphics2D g, Piece u, Point2D p, Decision d) {
    BufferedImage im = Art.get("label_" + artName(u) + ".png");
    if (im == null) return false;
    // v5.1 keeps CCN's relative block sizes (Mark, 18 Nov 2026): infantry the smallest square, cavalry a larger square,
    // artillery the larger block on its side (fre_LN 90 x 90, fre_LC 100 x 100, fre_FA 120 x 100, with the depth included)
    double[] f = v5Face(u.type.arm == Arm.ARTILLERY ? V5_ART : u.type.arm == Arm.CAVALRY ? V5_CAV : V5_INF, u);
    double fw = f[0], fh = f[1], dep = f[2], frame = ccue.ui.PieceSizes.BLOCK_MARGIN_MM * UNITS_PER_MM;   // the sticker fills the face less 1 mm all round, no outline (Mark, 30 Dec 2026, 18:30)
    Point2D hexAt = p; ccue.ui.OneBlockLayout.Places op = onePlaces(u); boolean one = op != null;
    Graphics2D g0 = g; double[] st = one ? standOne(hexAt, op.unit) : null;
    if (st != null) {   // tilted One block: standing at its own foot, sized as the board is there
      g = (Graphics2D) g.create(); g.translate(st[0], st[1]); g.scale(st[2], st[2]);
      p = new Point2D.Double(dep / 2, -(fh + dep) / 2);
    } else p = sharedUnitAt(u, p, true);
    double x = p.getX() - (fw + dep) / 2, y = p.getY() - (fh - dep) / 2;
    base(g, u, new Point2D.Double(p.getX(), p.getY() + R * 0.02), R * 1.55, R * 1.2, d);
    paintV5Block(g, nationColour(blockNation(u)), x, y, fw, fh, dep);
    noteBox(u.id, x, y - dep, fw + dep, fh + dep);   // the whole block, for the tour's outline
    hitBlock(g, u.id, x, y, fw, fh, dep);
    double pw = fw - 2 * frame, ph = fh - 2 * frame;   // never stretched: core PieceSizes.onBlock fits it to the face's shape
    drawArt(g, onBlockArt(artName(u), im, pw, ph), x + frame, y + frame, pw, ph);
    unitTop = Double.isNaN(unitTop) || y - dep < unitTop ? y - dep : unitTop;
    if (!(one && onePlaces(u).flat != null && markerArt(u) != null)) paintConscript(g, u, p, null, 1, null, 1, 1);   // One block: drawn already, behind (paintOneFlat)
    boolean sq0 = squareDrawn; if (one) squareDrawn = true;   // One block: drawn already, behind the Leader (paintOneMarker)
    try { paintUnitMarkers(g, u, p); } finally { squareDrawn = sq0; }
    {   // v5.1's Game Options, "Show unit blocks as": icons (default) or a number (the chooser's preview too, as v5 shows it)
      // the number half v4's size, on the block's right side at the bottom, clear of the sticker's text (Mark, 20 Nov 2026)
      // one size on every block, the cavalry block's (Mark, 20 Nov 2026: "same for the strength labels ... standardise on the Cavalry ones")
      double[] cav = v5Face(V5_CAV);
      if (ViewOptions.v5Number()) ccue.ui.PieceSizes.numeralMm(g, shownBlocks(u), x + (fw - pw) / 2, y + (fh - ph) / 2, pw, ph, UNITS_PER_MM);   // Medieval's numeral at its one size, from the sticker's corner (core PieceSizes, v0.199.0)
      else paintStrengthIcons(g, shownBlocks(u), x + fw, y, fh, cav[1], dep);
    }
    String code = ViewOptions.v5Code() ? v4Mnemonic(u) : null;
    if (code != null) {   // "Show unit code": the mnemonic on top of the piece, black capitals on white
      Object aa = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      double lh = v5Face(V5_INF)[1];   // one size for every block: the infantry label's (Mark, 20 Nov 2026)
      g.setFont(new Font("SansSerif", Font.BOLD, (int) Math.max(8, Math.round(lh * 0.2)))); FontMetrics fm = g.getFontMetrics();
      // above the sticker, on the block's top edge (Mark, 20 Nov 2026)
      double tw = fm.stringWidth(code) + lh * 0.1, th = fm.getAscent() * 1.05, tx = x + dep / 2 + (fw - tw) / 2, ty = y - dep / 2 - th / 2;
      g.setColor(new Color(255, 255, 255, 230)); g.fill(new Rectangle2D.Double(tx, ty, tw, th));
      g.setColor(Color.BLACK); g.drawString(code, (float) (tx + (tw - fm.stringWidth(code)) / 2), (float) (ty + fm.getAscent() * 0.92));
      if (aa != null) g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa);
    }
    v5Bottom = y + fh;
    if (st != null) { g.dispose(); v5Bottom = st[1] + v5Bottom * st[2]; unitTop = st[1] + unitTop * st[2]; }   // back in the hex's upright graphics
    return true;
  }
  /** A sticker made ready for a block's face of w x h board units (core PieceSizes.onBlock: no frame, never stretched), cached. */
  static final Map<String, BufferedImage> ON_BLOCK = new HashMap<>();
  static BufferedImage onBlockArt(String key, BufferedImage im, double w, double h) {
    String k = key + "@" + Math.round(w * 10) + "x" + Math.round(h * 10);
    return ON_BLOCK.computeIfAbsent(k, z -> ccue.ui.PieceSizes.onBlock(im, w / UNITS_PER_MM + 2 * ccue.ui.PieceSizes.BLOCK_MARGIN_MM, h / UNITS_PER_MM + 2 * ccue.ui.PieceSizes.BLOCK_MARGIN_MM));
  }
  /** v5.1's block faces in its own pixels (width, height, depth of the top and side), from its counter images. */
  static final double[] V5_INF = { 79, 79, 11 }, V5_CAV = { 89, 89, 11 }, V5_ART = { 109, 89, 11 }, V5_LDR = { 89, 109, 11 };
  /** v5 pixels to the board: an infantry face 0.46 of the hex's width, 0.80 R (measured on v5.1's Rolica, Mark's
   *  screenshot, 20 Nov 2026: "Scale is wrong for blocks"). */
  double v5k() { return R * 0.80 / V5_INF[0]; }
  /** Leader names: as the option says; with v5's counters (v5.1, "Show leader name on block"), always before the game
   *  starts (the scenario chooser's preview, and the battlefield until Start game). */
  boolean leaderNamesShown() { return ViewOptions.on(Opt.LEADER_NAMES) || v5Pieces() && (panel == null || g() == null || g().historySize() == 0); }
  /** Labels, the v4 module's counters (not figures, not v5 blocks). */
  /** Strengths in Medieval's numeral (Labels, Counters) or the small black disc (Blocks, Figures): core standard
   *  "Strength numbers" (Mark, 30 Dec 2026, 17:38: "that's fine for the multi block format. keep to the other labelling
   *  for single label and block displays"); the edge and the Banner track follow the board. */
  boolean strengthNumeral() { return !ViewOptions.on(Opt.FIGURES); }   // Labels, Counters and multi-block: the numeral; Figures: the disc (core v0.199.0)
  boolean v4Labels() { return ViewOptions.on(Opt.LABELS) && !figures() && !v5Pieces(); }
  /** The v4 counter's width: 0.65 of the hex's width (R * sqrt 3), as the v4 module at Rolica. */
  double v4W() { return R * Math.sqrt(3) * 0.65; }
  /** The v4 Leader counter: 0.71 of a counter's width, 0.84 of it high, in front of his unit at its lower left. */
  double[] v4LeaderBox(Point2D p) { double lw = protoMm(null)[0] * UNITS_PER_MM, lh = protoMm(null)[1] * UNITS_PER_MM; return new double[] { p.getX() - lw / 2, p.getY() - lh / 2, lw, lh }; }   // the shared tall Leader label, 18 x 22 mm (core PieceSizes)
  boolean v5Pieces() { return ViewOptions.on(Opt.V5) && !figures() && Art.get("label_brit_LDR.png") != null; }
  /** A Counters block's face (w, h) and depth at the shared size of its piece type (core PieceSizes: the label's size,
   *  the block a seventh larger round it; Mark, 30 Dec 2026, "go with medium"). */
  /** One block: the scale of the unit and Leader being drawn (core PieceSizes.onePairScale: a cavalry, artillery or large
   *  unit with a Leader, and he, at 85%, so he can be recognised); 1 otherwise. Set round each drawing by {@link #pair}. */
  double pairScale = 1;
  /** The One block scale for unit u's hex (u null: none). */
  double pairFor(Piece u) { return u == null || !oneSizes() || u.hex == null || g() == null || g().leaderAt(u.hex) == null ? 1 : ccue.ui.PieceSizes.onePairScale(sharedKind(u)); }
  /** v5Face for unit u's hex (its Leader's too), at the One block pair scale. */
  double[] v5Face(double[] v, Piece u) { double was = pairScale; pairScale = pairFor(u); try { return v5Face(v); } finally { pairScale = was; } }
  double[] v5Face(double[] v) {
    ccue.ui.PieceSizes.Kind k = v == V5_ART ? ccue.ui.PieceSizes.Kind.WIDE : v == V5_CAV ? ccue.ui.PieceSizes.Kind.MOUNTED : v == V5_LDR ? ccue.ui.PieceSizes.Kind.LEADER : ccue.ui.PieceSizes.Kind.FOOT;
    double f = UNITS_PER_MM;
    if (oneSizes()) { double q = pairScale; return new double[] { k.oneW() * f * q, k.oneH() * f * q, k.oneD() * f * q }; }   // One block: 85% of the Labels sizes, its thickness in proportion (core v0.238.0; Mark, 1 Jan 2027, 12:16)
    double[] m = { k.blockMm(), k.hMm };   // the blocks at GMT's sizes (core PieceSizes)
    return new double[] { m[0] * f, m[1] * f, 16 * f * 11 / 79.0 };
  }
  /** v5's block: the front face at (x, y), w wide and h high, with its top and right side dep deep (core PieceLook). */
  static void paintV5Block(Graphics2D g, Color c, double x, double y, double w, double h, double dep) { ccue.ui.PieceLook.classicBlock(g, c, x, y, w, h, dep); }
  /** c lighter (f > 1) or darker (f < 1) (core PieceLook). */
  static Color shade(Color c, double f) { return ccue.ui.PieceLook.shade(c, f); }
  /** The bottom of the last v5 unit face drawn (where its Leader's name goes). */
  double v5Bottom = Double.NaN;
  /** v5's strength icons (core PieceLook.strengthIcons). */
  static void paintStrengthIcons(Graphics2D g, int n, double rightX, double topY, double faceH, double stdH, double dep) { ccue.ui.PieceLook.strengthIcons(g, n, rightX, topY, faceH, stdH, dep); }
  /** v5's Leader name (core PieceLook.classicName). */
  static void paintV5Name(Graphics2D g, String nm, double cx, double top, double size) { ccue.ui.PieceLook.classicName(g, nm, cx, top, size); }
  /** The strength as v4 and v5 show it (core PieceLook.strengthDisc). */
  static void paintStrengthDisc(Graphics2D g, int n, double cornerX, double cornerY, double r) { ccue.ui.PieceLook.strengthDisc(g, n, cornerX, cornerY, r); }
  /** The nation's colour on its v4 counters (the frame of fre_LN.png and the rest). */
  static Color nationColour(Nation n) {
    switch (n) {
      case FRENCH: return new Color(0, 66, 134);
      case BRITISH: return new Color(218, 33, 41);
      case PORTUGUESE: return new Color(127, 51, 0);
      case SPANISH: return new Color(254, 211, 23);
      case RUSSIAN: return new Color(41, 117, 36);
      case AUSTRIAN: return new Color(229, 229, 229);
      default: return new Color(96, 96, 96);   // Prussian
    }
  }
  /** The unit's sticker picture without its unit-type strip (the coloured band at the foot naming the type), cached. */
  static final Map<String, BufferedImage> PICTOS = new HashMap<>();
  static BufferedImage pictogram(String art) {
    if (PICTOS.containsKey(art)) return PICTOS.get(art);
    BufferedImage src = Art.get("label_" + art + ".png"), out = null;
    if (src != null) {
      int h = src.getHeight(), x0 = Math.min(2, src.getWidth() - 1), base = src.getRGB(x0, h - 3), y = h - 3;
      while (y > 0 && colourNear(src.getRGB(x0, y), base)) y--;   // up the left edge while still in the strip's colour
      int cut = h - 1 - y;
      if (cut < h * 0.08 || cut > h * 0.30) cut = (int) Math.round(h * 0.15);   // no clear strip found: the usual depth
      out = src.getSubimage(0, 0, src.getWidth(), h - cut);
    }
    PICTOS.put(art, out);
    return out;
  }
  static boolean colourNear(int a, int b) {
    return Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)) + Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)) + Math.abs((a & 255) - (b & 255)) < 40;
  }
  /**
   * The v4 module's unit mnemonic (#323, Mark, 13 Nov 2026: "Labels being v4 approach … Upgrade the v4 unit mnemonics in a
   * comparable font at hi resolution"): v4's own codes (LN for Line Infantry, MLC for Militia Cavalry …), in black
   * capitals on a white tag above the unit's blocks, drawn as text so it is sharp at any zoom.
   */
  static String v4Mnemonic(Piece u) {
    if (u.type == null) return null;
    switch (u.type.code) {
      case "SW": case "GAR": return "LN";   // v4's tag for Line Infantry (unit_LI.png reads LN): the Swiss and a Garrison's Line block too
      case "MC": return "MLC";
      default: return u.type.code;
    }
  }
  void paintV4Label(Graphics2D g, Piece u, Point2D p) {
    String t = v4Mnemonic(u); if (t == null) return;
    Font f = new Font("Serif", Font.BOLD, (int) Math.round(R * 0.27));
    g.setFont(f); FontMetrics fm = g.getFontMetrics();
    double tw = fm.stringWidth(t), th = fm.getAscent() * 0.82, padX = R * 0.06, padY = R * 0.035;
    double top = Double.isNaN(unitTop) ? p.getY() - R * 0.70 : unitTop;
    double w = tw + 2 * padX, h = th + 2 * padY, x = p.getX() - w / 2, y = top - h - R * 0.04;
    Piece ldr = u.hex == null ? null : g().leaderAt(u.hex);
    if (ldr != null && !figures()) {   // a Leader behind the unit: his block and name are on the left above the
      // blocks, so the label goes to the right and above the name's line (paintBehindName: unitTop - 8)
      x = p.getX() + R * 0.62 - w; y = top - 8 - R * 0.20 - h;
    }
    Object aa = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(new Color(0, 0, 0, 70)); g.fill(new java.awt.geom.RoundRectangle2D.Double(x + 1.5, y + 1.5, w, h, R * 0.06, R * 0.06));
    g.setColor(Color.WHITE); g.fill(new java.awt.geom.RoundRectangle2D.Double(x, y, w, h, R * 0.06, R * 0.06));
    g.setColor(new Color(20, 20, 20)); g.setStroke(new BasicStroke(1f)); g.draw(new java.awt.geom.RoundRectangle2D.Double(x, y, w, h, R * 0.06, R * 0.06));
    g.setColor(Color.BLACK); g.drawString(t, (float) (x + padX), (float) (y + padY + th));
    if (aa != null) g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa);
  }
  /** The round counters on a unit (French Conscript, Paper Strength), 3/4" across: GMT's round counter one step up from
   *  the common size (Mark, 22 Dec 2026: "the conscript counter, Spanish Guerilla and Battalion Mass are all the same size
   *  of the PS counter"; also the Battalion Mass counter, squareSize, the Guerrilla counters and the Hungarian +1), at the board's true scale. */
  static final double CONSCRIPT_MM = 19.05;
  static double counterMm(Piece u) { return CONSCRIPT_MM; }
  /** A round counter lying on the table, in the blocks' oblique view: depth at half length at ART_THETA, so a circle of
   *  radius r spans FLAT_X r either side across and FLAT_Y r up and down. */
  static final double FLAT_KX = 0.5 * Math.cos(Math.toRadians(30)), FLAT_KY = 0.5 * Math.sin(Math.toRadians(30));   // ART_THETA
  static final double FLAT_X = Math.sqrt(1 + FLAT_KX * FLAT_KX), FLAT_Y = FLAT_KY;
  /** The counter's thickness as drawn (mm): a punched card counter. */
  static final double CONSCRIPT_THICK_MM = 1.0;
  /**
   * A Conscript unit's counter, lying on the table in front of the unit's blocks (Mark, 11 Nov 2026: "Conscript marker
   * below the block? angled to indicate it lying on the board"): the round counter foreshortened in the blocks' own
   * oblique view (a flat ellipse, its far side receding up and to the right), with a thin edge and a soft contact
   * shadow, its far edge just tucked under the foot of the front-left block. Left of the strength number (front-right block)
   * and clear of an attached Leader (behind, upper left). With figures, on the ground in front of them. With the unit
   * until it is eliminated. Only where it tells units apart (see {@link #conscriptShown}).
   * f: the block positions (null with figures or without block art), drawn before the blocks.
   */
  void paintConscript(Graphics2D g0, Piece u, Point2D p, double[][] f, double sc, BufferedImage blockIm, double spreadX, double spreadY) {
    if (g() == null || !conscriptShown(g(), u)) return;
    BufferedImage im = markerArt(u);
    double d = counterMm(u) * UNITS_PER_MM, r = d / 2, cx, cy;
    if (f != null && f.length > 0 && blockIm != null) {
      double fy = -1e9, fx = 1e9;
      for (double[] o : f) fy = Math.max(fy, o[1]);
      for (double[] o : f) if (Math.abs(o[1] - fy) < 1e-6) fx = Math.min(fx, o[0]);
      double bx = p.getX() + fx * R * spreadX, by = p.getY() + fy * R * spreadY;
      double iw = blockIm.getWidth() * sc, ih = blockIm.getHeight() * sc;
      double left = bx - iw / 2 + ART_CLEAR * sc, foot = by + ih / 2 - ART_CLEAR * sc;
      cx = left + r * FLAT_X + 1;                   // its left edge at the block's left edge
      cy = foot + r * FLAT_Y * 0.6;                // its far edge (a fifth of it) under the block's foot: more hides the picture
    } else { cx = p.getX() + R * 0.08; cy = p.getY() + R * 0.62; }
    double t = CONSCRIPT_THICK_MM * UNITS_PER_MM;
    // board coordinates of the counter's top face: (ix, iy) on a d x d square, the top (iy = 0) the far side
    boolean faceOn = flatBevel();   // the flat view: face-on and bevelled (Mark, 1 Jan 2027 14:23); tilted and 12 Days: lying on the board
    AffineTransform top = faceOn ? new AffineTransform(1, 0, 0, 1, cx - r, cy - r) : new AffineTransform(1, 0, -FLAT_KX, FLAT_KY, cx - r + r * FLAT_KX, cy - r * FLAT_KY);
    if (faceOn) im = ccue.ui.Bevel.of(im);
    Shape disc = top.createTransformedShape(new Ellipse2D.Double(0, 0, d, d));
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    // contact shadow: soft, a little to the right and down, under the counter's edge
    if (!faceOn) for (int k = 4; k >= 1; k--) {
      double grow = k * 1.1;
      Shape s = AffineTransform.getTranslateInstance(1.5, t + 0.8).createTransformedShape(
          top.createTransformedShape(new Ellipse2D.Double(-grow, -grow, d + 2 * grow, d + 2 * grow)));
      g.setColor(new Color(20, 22, 10, 22)); g.fill(s);
    }
    // the edge: the disc lowered by its thickness, joined to it
    Shape low = AffineTransform.getTranslateInstance(0, t).createTransformedShape(disc);
    Area edge = new Area(low);
    edge.add(new Area(new Rectangle2D.Double(cx - r * FLAT_X, cy, 2 * r * FLAT_X, t)));
    if (!faceOn) { g.setColor(new Color(38, 44, 58)); g.fill(edge); }
    if (im != null) {
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      AffineTransform at = new AffineTransform(top); at.scale(d / im.getWidth(), d / im.getHeight());
      g.drawImage(im, at, null);
    } else {   // no art: a plain blue disc with a white ring
      g.setColor(new Color(0x1f6fc0)); g.fill(disc);
      g.setColor(Color.WHITE); g.setStroke(new BasicStroke(1.5f)); g.draw(top.createTransformedShape(new Ellipse2D.Double(d * 0.14, d * 0.14, d * 0.72, d * 0.72)));
    }
    g.dispose();
  }
  /**
   * The Conscript counter is shown only where it tells units apart (Mark, 11 Nov 2026: "no need to label French Line
   * Conscripts in scenarios where there are no standard French Line, only conscripts ... if the battle notes say 'French
   * Line are conscripts' then no marker is required"): a unit with the counter, in a scenario where the same side has
   * units of its nation and type without it. The units play as Conscripts either way, and the hover aid says so.
   */
  static boolean conscriptShown(Game gm, Piece u) {
    if (u == null || u.isLeader() || u.type == null || !hasMarker(u)) return false;
    if (u.paperStrength() || u.hungarian) return true;   // always: it says the unit may be restored to its extra block (Mark, 22 Dec 2026)
    for (Piece o : gm.pieces()) if (!o.isLeader() && o.type != null && o.side == u.side && o.nation == u.nation && o.type.code.equals(u.type.code) && !hasMarker(o)) return true;
    return false;
  }
  /** A scenario's trained unit (unit flag latewar: NC01 Sagunto, "identified by a Spanish victory banner"). */
  static boolean trained(Piece u) { return u != null && u.sr.contains("latewar"); }
  /** Carries a counter beside its blocks: the French Conscript counter, or a trained unit's banner counter. */
  static boolean hasMarker(Piece u) { return u != null && u.type != null && (u.conscriptCounter() || trained(u) || u.paperStrength() || u.hungarian); }
  /** The round counter a unit carries ({@link #hasMarker}): the Conscript counter, or the army's victory banner on a round
   *  counter for a trained unit; null for others. */
  static BufferedImage markerArt(Piece u) {
    if (u == null) return null;
    if (u.conscriptCounter()) return Art.get("marker_conscript.png");
    if (u.paperStrength()) return Art.get("marker_paper.png");   // the v4 modules' round Paper Strength counter
    if (u.hungarian) return hungarianCounter();
    if (!trained(u)) return null;
    String key = "trained:" + u.nation.name();
    BufferedImage c = TRAINED.get(key); if (c != null) return c;
    int d = 128; c = new BufferedImage(d, d, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = c.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setColor(new Color(0xF2C200)); g.fillOval(1, 1, d - 2, d - 2);   // Spanish yellow (never red: Mark, 17 Dec 2026)
    g.setColor(new Color(0x7a1010)); g.setStroke(new BasicStroke(6f)); g.drawOval(4, 4, d - 8, d - 8);
    BufferedImage vb = Art.get("vb_" + u.nation.name() + ".png");
    if (vb != null) {
      double f = Math.min(d * 0.64 / vb.getWidth(), d * 0.64 / vb.getHeight());
      int w = (int) Math.round(vb.getWidth() * f), h = (int) Math.round(vb.getHeight() * f);
      g.drawImage(vb, (d - w) / 2, (d - h) / 2, w, h, null);
    } else { g.setColor(new Color(0xB01818)); g.fillRect(d / 4, d * 3 / 8, d / 2, d / 4); }
    g.dispose(); TRAINED.put(key, c); return c;
  }
  private static final Map<String, BufferedImage> TRAINED = new HashMap<>();
  /** Archduke (Iconic): the Hungarian +1 counter, a round 3/4" counter like the others (Mark, 22 Dec 2026), drawn as before:
   *  red, a white ring, a green rim, "+1". */
  static BufferedImage hungarianCounter() {
    if (!Game.alphaRules) { BufferedImage c = Art.get("marker_hungarian.png"); if (c != null) return c; }   // GMT's counter (Grand Battles rule book p. 18), where the art has it
    BufferedImage c = TRAINED.get("hungarian"); if (c != null) return c;
    int d = 128; c = new BufferedImage(d, d, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = c.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(new Color(196, 32, 38)); g.fillOval(1, 1, d - 2, d - 2);
    g.setColor(new Color(240, 240, 235)); g.setStroke(new BasicStroke(9f)); g.drawOval(14, 14, d - 28, d - 28);
    g.setColor(new Color(40, 120, 60)); g.setStroke(new BasicStroke(7f)); g.drawOval(4, 4, d - 8, d - 8);
    g.setFont(new Font("SansSerif", Font.BOLD, 58)); g.setColor(Color.WHITE);
    FontMetrics fm = g.getFontMetrics(); String t = "+1";
    g.drawString(t, (d - fm.stringWidth(t)) / 2f, d / 2f + fm.getAscent() * 0.36f);
    g.dispose(); TRAINED.put("hungarian", c); return c;
  }
  /**
   * Block positions (in hex radii) as the blocks stand on the GMT board: upright, side by side with a small gap, in two
   * rows (the back row on top), never overlapping. 1: centred; 2: side by side; 3: one behind two; 4: two by two;
   * 5: two behind three; 6: three by three.
   */
  static double[][] spacedForm(int n, double bw, double bh) {
    double gap = 5, dx = (bw + gap) / R, dy = (bh + gap) / 2 / R;
    switch (Math.max(1, Math.min(n, 6))) {
      case 1: return new double[][] { {0, 0} };
      case 2: return new double[][] { {-dx / 2, 0}, {dx / 2, 0} };
      case 3: return new double[][] { {0, -dy}, {-dx / 2, dy}, {dx / 2, dy} };
      case 4: return new double[][] { {-dx / 2, -dy}, {dx / 2, -dy}, {-dx / 2, dy}, {dx / 2, dy} };
      case 5: return new double[][] { {-dx / 2, -dy}, {dx / 2, -dy}, {-dx, dy}, {0, dy}, {dx, dy} };
      default: return new double[][] { {-dx, -dy}, {0, -dy}, {dx, -dy}, {-dx, dy}, {0, dy}, {dx, dy} };
    }
  }
  /*
   * Blocks to the rule book's measurements (Mark, 3 Nov 2026; drawn true, 11 Nov 2026): infantry 18x18x8 mm, cavalry
   * 22x22x8, artillery 28 wide x 22 high x 8, Leaders 22 wide x 28 high x 8. The block pictures (tools/blocks.py) are
   * drawn at ART_PX_PER_MM with the face to size, in one oblique (cabinet) projection: the 8 mm depth at half length,
   * 30 degrees above the horizontal, so the side shows 4 cos 30 = 3.46 mm across and the top 4 sin 30 = 2 mm up. A
   * picture is the face plus ART_PAD_W across and ART_PAD_H up: ART_CLEAR px clear on the left, top and bottom, the
   * depth (ART_DEPTH_X across, ART_DEPTH_Y up), and the rest of the last column. All blocks are drawn at one scale, so
   * the sizes compare as on the table.
   */
  static final double ART_PX_PER_MM = 5, BLOCK_DEPTH_MM = 8, ART_THETA = Math.toRadians(30);
  static final double ART_DEPTH_X = BLOCK_DEPTH_MM / 2 * Math.cos(ART_THETA) * ART_PX_PER_MM, ART_DEPTH_Y = BLOCK_DEPTH_MM / 2 * Math.sin(ART_THETA) * ART_PX_PER_MM;
  static final int ART_CLEAR = 1, ART_PAD_W = 20, ART_PAD_H = 12;
  /** Clear columns right of the block's side (art px). */
  static final double ART_RIGHT = ART_PAD_W - ART_CLEAR - ART_DEPTH_X;
  /** Each block stands one block's thickness plus 2 mm behind the one in front, in the same projection: art px across and up. */
  static final double STEP_X = (BLOCK_DEPTH_MM + 2) / 2 * Math.cos(ART_THETA) * ART_PX_PER_MM, STEP_Y = (BLOCK_DEPTH_MM + 2) / 2 * Math.sin(ART_THETA) * ART_PX_PER_MM;
  /** Infantry two up: the gap between the two files' faces (art px): the left block's side face, 3.46 mm across, and
   *  2.5 mm of open ground beyond it, so the two files stand clear of each other as on the GMT box (Mark, 18 Dec 2026:
   *  "the infantry blocks are separated slightly"; it was 1.2 mm, the left block's side hidden by the right block). */
  static final double FILE_GAP = ART_DEPTH_X + 2.5 * ART_PX_PER_MM;
  /**
   * Each block's shadow on the table (Mark, 18 Dec 2026, from the GMT box photograph: "an appropriate shadow for each
   * block"): the light from the front left and above, so a block's shadow falls to its right and a little behind it,
   * on the ground and on the lower part of a block standing behind it; tilted views only (Mark, 18 Dec 2026: "no shadow
   * in flat views"). Drawn in the block picture's own
   * oblique projection (so it lies on the ground in the flat and the tilted views alike), just before the block, so
   * the blocks behind (drawn earlier) take the shadow of the ones in front. SHADOW_ANGLE is the shadow's direction in the
   * picture, degrees up from the right (Mark, 18 Dec 2026: "pointing about 45 degrees more sharply to the rear" than the
   * first samples' near-level shadow); SHADOW_LENGTH its reach per unit of the block's height.
   */
  static final double SHADOW_ANGLE = Double.parseDouble(System.getProperty("ccnue.shadowAngle", "42")),
      SHADOW_LENGTH = Double.parseDouble(System.getProperty("ccnue.shadowLength", "0.45")), SHADOW_BLUR_MM = Double.parseDouble(System.getProperty("ccnue.shadowBlur", "0.5"));
  static final int SHADOW_ALPHA = Integer.getInteger("ccnue.shadowAlpha", 165);
  static boolean BLOCK_SHADOWS_ON = !Boolean.getBoolean("ccnue.noBlockShadows");
  /** The blocks standing on the tilted ground (core StandingBlocks), to CCN's sizes and pictures. */
  static final ccue.ui.StandingBlocks GROUND_BLOCKS = new ccue.ui.StandingBlocks(groundSpec());
  static ccue.ui.StandingBlocks.Spec groundSpec() {
    ccue.ui.StandingBlocks.Spec s = new ccue.ui.StandingBlocks.Spec();
    s.hexR = R; s.unitsPerMm = 2 * R * Math.cos(Math.PI / 6) / 54;   // UNITS_PER_MM (declared further down, not yet set here) s.pxPerMm = ART_PX_PER_MM; s.depthMm = BLOCK_DEPTH_MM; s.depthX = ART_DEPTH_X; s.depthY = ART_DEPTH_Y;
    s.clear = ART_CLEAR; s.padW = ART_PAD_W; s.padH = ART_PAD_H; s.leaderMm = 22;
    s.fileGap = GROUND_FILE_GAP; s.rowGap = GROUND_ROW_GAP; s.shift = GROUND_SHIFT; s.marginMm = GROUND_MARGIN_MM; s.rearShow = GROUND_REAR_SHOW;
    s.shadowAngle = SHADOW_ANGLE; s.shadowLength = SHADOW_LENGTH; s.shadowBlurMm = SHADOW_BLUR_MM; s.shadowAlpha = SHADOW_ALPHA;
    return s;
  }
  /** The block picture's shadow drawn under it: im's top left at (x, y), scale sc (core StandingBlocks). */
  static void blockShadow(Graphics2D g, BufferedImage im, double x, double y, double sc) {
    GROUND_BLOCKS.spec.shadows = BLOCK_SHADOWS_ON; GROUND_BLOCKS.shadow(g, im, x, y, sc);
  }
  /** While paintPieces draws a hex tilted: the board point its upright graphics stands at; else null. */
  Point2D uprightAt;
  /** While an attached Leader is drawn behind his unit: the unit, and its hex's centre. */
  Piece leaderOf; Point2D leaderGround;
  /** Tilted: where the attached Leader behind the unit was drawn (for his name), and whether the unit drawn has one. */
  Point2D leaderStoodAt; boolean unitWithLeader;
  /** The unit being drawn has its Leader with it in the Labels or Counters view (its place moves right and low). */
  boolean unitLed;
  /** A unit's piece type for the Labels and Counters views, whose sizes are the same in every game (core PieceSizes,
   *  standard "Labels and one block at shared sizes"; Mark, 30 Dec 2026, "go with medium but the CCN will need an army
   *  colour border"). */
  static ccue.ui.PieceSizes.Kind sharedKind(Piece u) {
    return u.type.arm == Arm.ARTILLERY ? ccue.ui.PieceSizes.Kind.WIDE : u.type.arm == Arm.CAVALRY ? ccue.ui.PieceSizes.Kind.MOUNTED : ccue.ui.PieceSizes.Kind.FOOT;
  }
  /** The unit's centre in the Labels and Counters views: to the right and low when its Leader is with it. */
  Point2D sharedUnitAt(Piece u, Point2D p, boolean block) {
    if (!unitLed && onePlaces(u) == null && labelLayout(u) == null) return p;
    double[] o = behindPlaces(u)[0];
    return new Point2D.Double(p.getX() + o[0] * UNITS_PER_MM, p.getY() + o[1] * UNITS_PER_MM);
  }
  /** GMT's block size of a piece in mm (core PieceSizes; Mark, 30 Dec 2026, 15:56: "scale to match GMT relative
   *  dimensions"): Labels the size of the block, Counters the block itself; null = a Leader (tall). */
  double[] protoMm(Piece u) {
    ccue.ui.PieceSizes.Kind k = u == null ? ccue.ui.PieceSizes.Kind.LEADER : sharedKind(u);
    if (labelSizes()) return new double[] { k.labelW(), k.labelH() };   // the Labels view's own sizes (core v0.215.0)
    if (oneSizes()) return new double[] { k.oneW(), k.oneH() };   // One block at the same sizes (core v0.230.0)
    return new double[] { k.wMm, k.hMm };
  }
  /** The One block view at the Labels view's sizes, keeping its block thickness, on the flat board (core v0.232.0; Mark,
   *  1 Jan 2027, 11:09: "block bottom edges should always appear grounded to the board!! the blocks should be bigger in
   *  this single block and label view. Adopt the absolute scaling from CCN for single block and label views"; 11:34:
   *  blocks are "drawn 3d isomorphic", the tilted board only for multi-block and figures). Not in a 12 Days or a 5.2
   *  build, which keep their look. */
  boolean oneSizes() { return v5Pieces() && ViewOptions.fiveChoices; }
  /** The One block view's places for unit u's hex from core OneBlockLayout (Mark, 1 Jan 2027, 17:15: the single block
   *  views approved; core v0.243.0): its unit, attached Leader, square or Battalion Mass counter and round counter laid
   *  flat (Paper Strength, Hungarian +1, Conscript); on the tilted board each block stands at its own foot and the
   *  counters lie on the board (standOne, the approved tilted sheet). Not in
   *  a 12 Days build, which keeps its look; null when not in use. */
  ccue.ui.OneBlockLayout.Places onePlaces(Piece u) {
    if (!oneSizes() || Game.alphaRules || panelPaint || u == null || u.type == null || u.isLeader() || u.hex == null || g() == null) return null;
    Piece l = g().leaderAt(u.hex);
    ccue.ui.OneBlockLayout.Marker mk = !u.inSquare() ? ccue.ui.OneBlockLayout.Marker.NONE : squareSize(u) != SQUARE_SZ ? ccue.ui.OneBlockLayout.Marker.ROUND : ccue.ui.OneBlockLayout.Marker.SQUARE;
    boolean flat = conscriptShown(g(), u) && markerArt(u) != null;
    return ccue.ui.OneBlockLayout.get(new ccue.ui.OneBlockLayout.Mix(sharedKind(u), l != null && !leaderDisc(l), mk, flat, false, tilting()));
  }
  /** The Labels view's places for unit u's hex from core LabelLayout (Mark, 1 Jan 2027, 21:48: "Yes to the labels sheet";
   *  core v0.244.0): its label, the attached Leader's, the square or Battalion Mass counter and the round counter laid flat,
   *  each whole, the Paper Strength tucked partly under the labels. Not in a 12 Days build, which keeps its look; null
   *  when not in use. */
  ccue.ui.OneBlockLayout.Places labelLayout(Piece u) {
    if (!labelSizes() || panelPaint || u == null || u.type == null || u.isLeader() || u.hex == null || g() == null) return null;
    Piece l = g().leaderAt(u.hex);
    ccue.ui.OneBlockLayout.Marker mk = !u.inSquare() ? ccue.ui.OneBlockLayout.Marker.NONE : squareSize(u) != SQUARE_SZ ? ccue.ui.OneBlockLayout.Marker.ROUND : ccue.ui.OneBlockLayout.Marker.SQUARE;
    boolean flat = conscriptShown(g(), u) && markerArt(u) != null;
    return ccue.ui.LabelLayout.get(new ccue.ui.OneBlockLayout.Mix(sharedKind(u), l != null && !leaderDisc(l), mk, flat, false, false));
  }
  /** The places the counters of unit u's hex take: One block's or the Labels view's (core); null when neither is in use. */
  ccue.ui.OneBlockLayout.Places counterPlaces(Piece u) { ccue.ui.OneBlockLayout.Places op = onePlaces(u); return op != null ? op : labelLayout(u); }
  /** The tilted One block view: a Leader alone in his hex, at core OneBlockLayout's place; null otherwise (12 Days unchanged). */
  ccue.ui.OneBlockLayout.Places oneLeaderAlone(Piece l) {
    if (!oneSizes() || Game.alphaRules || panelPaint || !tilting() || l == null || l.hex == null || g() == null || g().unitAt(l.hex) != null) return null;
    return ccue.ui.OneBlockLayout.get(new ccue.ui.OneBlockLayout.Mix(null, true, ccue.ui.OneBlockLayout.Marker.NONE, false, false, true));
  }
  /** The tilted One block view: where a block whose front face's foot stands at ground (mm from the hex's centre)
   *  has that foot in the hex's upright graphics, and its scale there: {x, y, scale} (further back stands smaller). */
  double[] standOne(Point2D hex, double[] ground) {
    if (!tilting() || uprightAt == null || ground == null) return null;
    double fx = hex.getX() + ground[0] * UNITS_PER_MM, fy = hex.getY() + ground[1] * UNITS_PER_MM;
    Point2D tf = tilt.toTilt(fx, fy), l = tilt.toBoardUpright(tf.getX(), tf.getY(), uprightAt);
    return new double[] { l.getX(), l.getY(), tilt.scaleAt(fx, fy) / tilt.scaleAt(uprightAt.getX(), uprightAt.getY()) };
  }
  /** A counter's Graphics: the board's plane when tilted (it lies on the board), else g itself. */
  Graphics2D oneCounterG(Graphics2D g) { return tilting() && planeBase != null ? new ProjectingGraphics((Graphics2D) planeBase.create(), tilt, ProjectingGraphics.Mode.PLANE) : g; }
  /** One block: unit u's square or Battalion Mass counter at its core place (hex: the hex's centre), face-on and
   *  bevelled, behind the Leader and the unit. */
  void paintOneMarker(Graphics2D g, Piece u, Point2D hex) {
    ccue.ui.OneBlockLayout.Places op = counterPlaces(u);
    BufferedImage sq = op == null || op.marker == null ? null : squareCounter(g(), u);
    if (sq == null) return;
    double sz = squareSize(u);
    double x = hex.getX() + op.marker[0] * UNITS_PER_MM - sz / 2, y = hex.getY() + op.marker[1] * UNITS_PER_MM - sz / 2;
    Graphics2D gq = oneCounterG(g);
    try { drawArt(gq, ccue.ui.Bevel.of(sq), x, y, sz, sz); } finally { if (gq != g) gq.dispose(); }
  }
  /** One block: unit u's round counter laid flat at its core place, face-on and bevelled, behind the Leader and the unit. False when
   *  there is none to draw there. */
  boolean paintOneFlat(Graphics2D g, Piece u, Point2D hex) {
    ccue.ui.OneBlockLayout.Places op = counterPlaces(u);
    BufferedImage art = op == null || op.flat == null ? null : markerArt(u);
    if (art == null) return false;
    double d = counterMm(u) * UNITS_PER_MM;
    Graphics2D gq = oneCounterG(g);
    try { drawArt(gq, ccue.ui.Bevel.of(art), hex.getX() + op.flat[0] * UNITS_PER_MM - d / 2, hex.getY() + op.flat[1] * UNITS_PER_MM - d / 2, d, d); } finally { if (gq != g) gq.dispose(); }
    return true;
  }   // (tilted too since core v0.237.0: Mark, 12:06)
  /** The Labels view at its own sizes, the Leader closer in and the code in the numeral's form (core v0.215.0; Mark, 31
   *  Dec 2026, 22:29: "fix that label formatting approach. make it core and roll out to all modules"). Not in a 12 Days
   *  build, which keeps its look. */
  boolean labelSizes() { return v4Labels() && !Game.alphaRules; }
  /** The unit's and its Leader's centres (mm from the hex centre), core PieceSizes.places: the Leader behind the unit at
   *  its upper right (Mark, 30 Dec 2026, 16:54: "right for the single block / label"), all inside the hex. */
  double[][] behindPlaces(Piece u) {
    ccue.ui.OneBlockLayout.Places lp = labelLayout(u);
    if (lp != null)   // Labels: core LabelLayout's places (the labels' centres)
      return new double[][] { lp.unit != null ? lp.unit.clone() : new double[2], lp.leader != null ? lp.leader.clone() : new double[] { 8, -8 } };
    ccue.ui.OneBlockLayout.Places op = onePlaces(u);
    if (op != null) {   // One block: core OneBlockLayout's places (face centres) as picture centres, the depth up and right
      double du = sharedKind(u).oneD() / 2, dl = ccue.ui.PieceSizes.Kind.LEADER.oneD() / 2;
      double[] lu = op.unit != null ? op.unit.clone() : new double[2], ll = op.leader != null ? op.leader.clone() : new double[] { 8, -8 };
      if (tilting()) { lu[1] -= sharedKind(u).oneH() / 2; ll[1] -= ccue.ui.PieceSizes.Kind.LEADER.oneH() / 2; }   // tilted: the places are the feet
      return new double[][] { { lu[0] + du, lu[1] - du }, { ll[0] + dl, ll[1] - dl } };
    }
    ccue.ui.PieceSizes.Places pl = labelSizes() ? ccue.ui.PieceSizes.labelPlaces(sharedKind(u), ccue.ui.PieceSizes.Kind.LEADER)
        : oneSizes() ? ccue.ui.PieceSizes.onePlaces(sharedKind(u), ccue.ui.PieceSizes.Kind.LEADER)
        : ccue.ui.PieceSizes.places(sharedKind(u), ccue.ui.PieceSizes.Kind.LEADER, v5Pieces());
    return new double[][] { { pl.unit.getX(), pl.unit.getY() }, { pl.leader.getX(), pl.leader.getY() } };
  }
  /** Tilted: the attached Leader stands beside his unit's single file (his name goes over his own block). */
  boolean leaderBeside;
  /** Blocks stand each on its own ground (the tilted battlefield, not the side panel's pictures). */
  boolean groundStanding() { return tilting() && uprightAt != null && !panelPaint; }
  /**
   * Where a block picture is drawn so that its front face's foot stands on the ground at foot (mm from the hex's centre,
   * x right, y towards the player), in the hex's upright graphics: {picture centre x, y, scale}. Further back stands
   * smaller, as the board is there.
   */
  double[] standOn(Point2D hex, double[] footMm, BufferedImage im, double sc) { return GROUND_BLOCKS.standOn(tilt, uprightAt, hex, footMm, im, sc); }
  /** Ground between the two infantry files, and between a block and the one behind it (mm). */
  static final double GROUND_FILE_GAP = 5.0, GROUND_ROW_GAP = 3.0, GROUND_SHIFT = 0.28, GROUND_MARGIN_MM = 1.5, GROUND_REAR_SHOW = 2.5,
      /** A cavalry file: this much more of each rear block's face and label beside the one in front (Mark, 18 Dec 2026: "about 2mm"). */
      GROUND_FILE_MORE = 2.0;
  /**
   * The unit's blocks on the ground of its hex, tilted (Mark, 18 Dec 2026, from the GMT box: "blocks stay within the
   * confines of a single hex"): each block's front-face foot, mm from the hex's centre, back rows first (the drawing
   * order). Infantry two up in two files GROUND_FILE_GAP apart; every block behind another GROUND_ROW_GAP behind it and
   * GROUND_SHIFT of its width to the right (as the box photographs). The spacing closes up as far as it must for every
   * block's footprint (its face by its 8 mm depth) to lie inside the hex with GROUND_MARGIN_MM clear, the whole set
   * centred. leader: one more entry, last, for an attached Leader's 22 mm block, behind the unit at its left.
   */
  /** The extra face shown by each rear block of this unit's single file (mm): cavalry only (Mark, 18 Dec 2026: artillery
   *  "is ok"). */
  static double fileMore(Piece u) { return u.type.arm == Arm.CAVALRY ? GROUND_FILE_MORE : 0; }
  /** How many times the usual strip of each rear block shows beside the block in front: four in a cavalry file (Mark,
   *  18 Dec 2026: "quadruple the gap at least"), as far as the hex allows. */
  static double fileSpread(Piece u) { return u.type.arm == Arm.CAVALRY ? 4 : 1; }
  static double[][] groundForm(int n0, boolean twoUp, double w, boolean leader, double more) { return groundForm(n0, twoUp, w, leader, more, 1); }
  static double[][] groundForm(int n0, boolean twoUp, double w, boolean leader, double more, double spread) { return GROUND_BLOCKS.ground(n0, twoUp, w, leader, more, spread); }
  /** The block picture as drawn (kept as a seam: the pictures are now drawn to the block's true depth, nothing to narrow). */
  static BufferedImage slim(BufferedImage im) { return im; }
  /** Draws a picture at a position and size given to the sub-pixel (drawImage's int box truncates a block by up to one
   *  board unit, 0.4 mm). */
  static void drawArt(Graphics2D g, BufferedImage im, double x, double y, double w, double h) {
    AffineTransform at = new AffineTransform(); at.translate(x, y); at.scale(w / im.getWidth(), h / im.getHeight());
    g.drawImage(im, at, null);
  }
  /** Width of a block picture's face (art pixels). */
  static int faceWidth(BufferedImage im) { return im.getWidth() - ART_PAD_W; }
  static boolean twoUp(Piece u) { return u.type.arm == Arm.INFANTRY && u.blocks >= 2 || !Game.alphaRules && u.type.arm == Arm.CAVALRY && u.blocks >= 5; }   // 5 or 6 cavalry two up too (Mark, 1 Jan 2027; not 12 Days)
  /** Standing on the tilted ground in two columns: infantry, and cavalry of 5 or 6 blocks (Mark, 18 Dec 2026: "for 5-6
   *  blocks present the blocks in 2 columns, likely meaning a lesser offset between the rows"). */
  static boolean groundTwoUp(Piece u, int n) { return twoUp(u) || u.type.arm == Arm.CAVALRY && n >= 5; }
  /** Board units to the millimetre: a hex is 54 mm across the flats (2026 rule book), drawn 2R·cos 30° units across. */
  static final double UNITS_PER_MM = ccue.ui.TrueSize.unitsPerMm(R, ccue.ui.TrueSize.GMT_HEX_MM);   // core TrueSize (v0.179.0): 54 mm hex
  /** True to size on the hex (#189, Mark, 10 Nov 2026, the 2026 rule book): blocks 18 × 18 mm (infantry), 22 × 22 mm
   *  (cavalry) and 28 mm wide (artillery, 28 × 22), whatever the unit's number of blocks: a unit of 5 or 6 stands deeper,
   *  never smaller (Mark, 29 Nov 2026: "blocks should be scaled to the board and their physical size in the real world.
   *  Same for figures"; it was drawn 10% smaller to fit the hex). */
  static double blockScale(Piece u, BufferedImage im) {
    double mm = u.type.arm == Arm.INFANTRY ? 18 : u.type.arm == Arm.CAVALRY ? 22 : 28;
    return im == null || faceWidth(im) <= 0 ? 1.5 : mm * UNITS_PER_MM / faceWidth(im);
  }
  /** A figure stands on the ground its block would take: as wide as the block's picture at true size (blockScale), its
   *  height following, as a figure stands taller than a block (Mark, 29 Nov 2026: "scale the figures up to use the space
   *  that the block would have used"): one size per arm and army, whatever the number of figures. */
  static double figureScale(Piece u, BufferedImage fig) {
    BufferedImage b = slim(Art.get("mini_" + artName(u) + ".png"));
    if (fig == null || b == null) return fig == null ? 1 : (u.type.arm == Arm.INFANTRY ? 56.0 : u.type.arm == Arm.CAVALRY ? 74.0 : 58.0) / fig.getHeight();
    // One scale per arm, in proportion to the block (Mark, 2 Dec 2026: "Old Guard is way bigger than Line - scale figures
    // proportional to the size occupied by their block"). The figure art is drawn at one scale (men about 150 px tall,
    // horse and rider about 195, guns about 190), so one art scale per arm keeps every figure true to the others: a
    // narrow picture (Old Guard, lancers, a front-on horseman) is no longer stretched to the block's width.
    return b.getWidth() * blockScale(u, b) / FIG_REF_W[u.type.arm == Arm.INFANTRY ? 0 : u.type.arm == Arm.CAVALRY ? 1 : 2];
  }
  /** The art width (px) of the figure picture that fills its block's width: French Line, Heavy Cavalry and Foot Artillery. */
  static final double[] FIG_REF_W = { 149, 195, 257 };
  /** A Leader block: 22 mm wide (a portrait 22 × 28 mm block), whatever unit it is with (#189). */
  static double leaderTrueScale(BufferedImage slimLeader) { return slimLeader == null || faceWidth(slimLeader) <= 0 ? 0.95 : 22 * UNITS_PER_MM / faceWidth(slimLeader); }
  /**
   * Where a Leader attached to this unit stands in the blocks view (offset from the hex centre, in board units), tucked
   * in behind: infantry two up, where a further block would stand at the back on the left; a single file, above the
   * front block and left of the ones behind. It is drawn before the blocks, so its top shows; it is clicked there.
   */
  Point2D leaderOffset(Piece u) {
    BufferedImage im = slim(Art.get("mini_" + artName(u) + ".png"));
    if (im == null) return new Point2D.Double(-R * 0.50, -R * 0.42);
    double sc = blockScale(u, im), iw = im.getWidth() * sc, ih = im.getHeight() * sc;
    int n = Math.max(1, Math.min(u.blocks, 6));
    double[] o = flat().solve(flatAsk(n, twoUp(u), sc, im, true)).leader;   // as far apart as the blocks stand (core FlatBlocks)
    return new Point2D.Double(o[0] * UNITS_PER_MM, o[1] * UNITS_PER_MM);
  }
  /** The flat multi-block layout (core FlatBlocks, Mark 1 Jan 2027: "the layout model here is core"): 12 Days keeps the
   *  spacing it had; the full build spreads cavalry like the infantry (6 mm more at full spread), infantry rows 3 mm
   *  further right each and the whole two-up formation 4 mm right (Mark, 1 Jan 2027 17:17-17:33). */
  static final ccue.ui.FlatBlocks FLAT = new ccue.ui.FlatBlocks(flatSpec(true)), FLAT_12DAYS = new ccue.ui.FlatBlocks(flatSpec(false));
  static ccue.ui.FlatBlocks flat() { return Game.alphaRules ? FLAT_12DAYS : FLAT; }
  static ccue.ui.FlatBlocks.Spec flatSpec(boolean full) {
    ccue.ui.FlatBlocks.Spec s = new ccue.ui.FlatBlocks.Spec();
    s.hexMm = 2 * R * Math.cos(Math.PI / 6) / UNITS_PER_MM; s.fitMarginMm = STAGGER_MARGIN_MM;
    s.stepXmm = STEP_X / ART_PX_PER_MM; s.stepYmm = STEP_Y / ART_PX_PER_MM; s.kMax = s.kMaxMounted = STAGGER_MAX;
    s.twoUpGapMm = FILE_GAP / ART_PX_PER_MM; s.markerRefMm = 11; s.markerMarginMm = 2 / UNITS_PER_MM; s.markerPullIn = false;
    if (full) { s.mountedMoreMm = 6; s.rowMoreMm = 3; s.footShiftMm = 4; }
    return s;
  }
  /** This unit's pieces for core FlatBlocks, from its block picture at scale sc (board units per art px). */
  static ccue.ui.FlatBlocks.Ask flatAsk(int n, boolean twoUp, double sc, BufferedImage slim, boolean leader) {
    ccue.ui.FlatBlocks.Ask a = new ccue.ui.FlatBlocks.Ask(); double mm = sc / UNITS_PER_MM;
    a.n = Math.max(1, Math.min(n, 6)); a.twoUp = twoUp; a.picW = slim.getWidth() * mm; a.picH = slim.getHeight() * mm;
    a.faceW = faceWidth(slim) * mm; a.clear = ART_CLEAR * mm; a.sideX = ART_DEPTH_X * mm;
    a.mounted = faceWidth(slim) / ART_PX_PER_MM > 20 && slim.getWidth() <= slim.getHeight() * 1.2;   // cavalry (artillery's art is wide)
    if (leader) { a.leaderW = 22; a.leaderH = 28; }
    return a;
  }
  /** An attached Leader block: 22 × 28 mm, the same whatever unit it is with (#189). */
  double leaderBlockScale(Piece l, Piece u) { return leaderTrueScale(slim(Art.get("mini_" + prefix(l.nation) + "_LDR.png"))); }
  /** The top of the unit's highest block as last drawn (board units), for an attached Leader's name. */
  double unitTop = Double.NaN;
  /** Set while an attached Leader is drawn behind its unit: the scale for its block. */
  double leaderScale = 0;
  /** Infantry two up (Mark, 3 Nov 2026, from the GMT box): two files side by side, each block behind the one in front;
   *  block positions in hex radii, back row first (core FlatBlocks). */
  static double[][] twoUpForm(int n, double sc, BufferedImage slim) { return coreForm(n, true, sc, slim); }
  /** Block positions (in hex radii) in a file receding up and to the right, back block first, centred on the hex. */
  static double[][] fileForm(int n, double sc, BufferedImage slim) { return coreForm(n, false, sc, slim); }
  static double[][] coreForm(int n, boolean twoUp, double sc, BufferedImage slim) {
    double[][] b = flat().solve(flatAsk(n, twoUp, sc, slim, false)).blocks, f = new double[b.length][];
    for (int i = 0; i < b.length; i++) f[i] = new double[] { b[i][0] * UNITS_PER_MM / R, b[i][1] * UNITS_PER_MM / R };
    return f;
  }
  /** The most a unit's blocks stand apart: each block this many times its thickness-and-a-bit behind and to the right of
   *  the one in front, so part of its face shows, as in the photographs on the back of the GMT box (Mark, 2 Dec 2026:
   *  "offset the blocks so that part of the block behind can be seen"); less while any block would leave its hex. */
  static final double STAGGER_MAX = 2.2;
  /** Clear ground kept inside the hex's edge (mm). */
  static final double STAGGER_MARGIN_MM = 1.0;
  static double[][] squareForm(int n) {
    double[][] f = new double[n][];
    for (int i = 0; i < n; i++) { double a = Math.PI / 2 + i * 2 * Math.PI / Math.max(n, 1) + Math.PI / 4; f[i] = new double[] { Math.cos(a) * .33, Math.sin(a) * .25 - .02 }; }
    Arrays.sort(f, Comparator.comparingDouble(x -> x[1]));
    return f;
  }
  /** The army whose blocks a unit is drawn with: its own, but the Swiss at Bailén borrow (the scenario's rule: French
   *  Swiss British line infantry blocks, Spanish Swiss brown Portuguese ones; Mark, 15 Nov 2026). */
  public static Nation blockNation(Piece u) {
    if (u.type != null && u.type.code.equals("SW")) return u.nation == Nation.FRENCH ? Nation.BRITISH : Nation.PORTUGUESE;
    return u.nation;
  }
  /** Art name for a unit: nation prefix and type code (Swiss borrow other armies' blocks, as the Bailén notes direct). */
  static String artName(Piece u) {
    if (u.type.code.equals("GAR")) return prefix(u.nation) + "_LN";   // a Line Infantry block, with the Garrison badge
    if (u.type.code.equals("SW")) return prefix(blockNation(u)) + "_LN";
    if (u.type.code.equals("RB")) return prefix(u.nation) + "_RA";   // the Rocket Battery's sticker is the module's "RA"
    return prefix(u.nation) + "_" + u.type.code;
  }
  /** A Garrison as its marker (Mark, 9 Nov 2026, as in the v5 module): the nation's Garrison counter in the hex. */
  void paintGarrison(Graphics2D g, Piece u, Point2D p, Decision d) {
    BufferedImage im = Art.get("garrison_" + garrisonCode(u.nation) + ".png");
    double sz = R * 1.05;
    base(g, u, new Point2D.Double(p.getX(), p.getY() + R * 0.05), sz * 1.15, sz * 0.9, d);
    int x = (int) (p.getX() - sz / 2), y = (int) (p.getY() - sz / 2);
    g.setColor(new Color(0, 0, 0, 110)); g.fillRoundRect(x + 3, y + 3, (int) sz, (int) sz, 6, 6);
    if (im != null) {
      Object old = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.drawImage(im, x, y, (int) sz, (int) sz, null);
      if (old != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, old);
    } else { g.setColor(sideColor(u.side)); g.fillRoundRect(x, y, (int) sz, (int) sz, 6, 6); }
    g.setColor(new Color(30, 30, 30)); g.setStroke(new BasicStroke(1.2f)); g.drawRoundRect(x, y, (int) sz, (int) sz, 6, 6);
    if (Double.isNaN(unitTop) || y < unitTop) unitTop = y;
  }
  static String garrisonCode(Nation n) {
    // Portuguese: the British marker (Mark, 9 Nov 2026: the published game has no brown ones)
    switch (n) { case FRENCH: return "fre"; case BRITISH: case PORTUGUESE: return "brit"; case SPANISH: return "spa"; case RUSSIAN: return "rus"; case AUSTRIAN: return "aus"; default: return "pru"; }
  }
  static String prefix(Nation n) {
    switch (n) { case FRENCH: return "fre"; case BRITISH: return "brit"; case PORTUGUESE: return "port"; case SPANISH: return "span"; case RUSSIAN: return "rus"; case AUSTRIAN: return "aut"; default: return "prus"; }
  }

  /** A Leader's label: the nation's Leader sticker, or for a Leader of Honor (the scenario's honor lines) his own
   *  character label (Mark, 1 Dec 2026, Lemming100 MD15 [t11.4.436]: "use the character label from the module - or -
   *  with the historical option selected (as used for CiC icons) - my historical ones from Inspired Tacticians (or what
   *  you can find from public domain art for any that I haven't produced a label for)"). */
  BufferedImage leaderLabel(Piece l) {
    if (l == null) return null;
    Game gm = g();
    if (gm != null && l.name != null && gm.honorShown(l)) { BufferedImage im = honorLabel(l.name, l.nation); if (im != null) return im; }
    return Art.get("label_" + prefix(l.nation) + "_LDR.png");
  }
  /** A Leader of Honor's picture: with Historical portraits, Mark's Inspired Tacticians portrait (loh_), else a public
   *  domain one (hist_NAT_Name.jpg); otherwise, or with none, the module's character label (ldr_NAT_Name.png). */
  static BufferedImage honorLabel(String name, Nation n) {
    if (ViewOptions.on(Opt.HISTORICAL_PORTRAITS)) {
      String k = HonorPanel.key(LOH_ALIAS.getOrDefault(name, name));
      BufferedImage im = GamePanel.namesake(name, n) != null ? null : Art.get("loh_" + k + ".png");   // never his namesake's
      if (im != null) return im;
      String nat = n == Nation.FRENCH ? "FRA" : n == Nation.BRITISH ? "ENG" : n == Nation.PRUSSIAN ? "PRU" : n == Nation.AUSTRIAN ? "AUS" : n == Nation.RUSSIAN ? "RUS" : n == Nation.SPANISH ? "SPA" : "DBL";
      im = Art.get("hist_" + nat + "_" + HonorPanel.key(name) + ".jpg");
      if (im != null) return im;
    }
    return GamePanel.commanderPortrait(name, n);
  }
  /** The painted face of a mini_ Leader block (130 x 152 art): inside its edge, below its top. */
  static final Rectangle2D.Double MINI_LDR_FACE = new Rectangle2D.Double(6, 16, 99, 130);
  /**
   * A Leader of Honor's block shows his portrait on its face (Mark, 2 Dec 2026, MD15: "the MD15 scenario should show the
   * Leaders of Honor portraited too"): the same picture as his label ({@link #honorLabel}), filling the block's painted
   * face. Other Leaders keep the nation's Leader block.
   */
  void honorFace(Graphics2D g, Piece l, double x, double y, double sc) {
    Game gm = g();
    if (gm == null || l.name == null || !gm.honorShown(l)) return;
    BufferedImage pt = honorLabel(l.name, l.nation);
    if (pt == null) return;
    double fx = x + MINI_LDR_FACE.x * sc, fy = y + MINI_LDR_FACE.y * sc, fw = MINI_LDR_FACE.width * sc, fh = MINI_LDR_FACE.height * sc;
    double k = Math.max(fw / pt.getWidth(), fh / pt.getHeight()), pw = pt.getWidth() * k, ph = pt.getHeight() * k;
    Shape clip0 = g.getClip(); g.clip(new Rectangle2D.Double(fx, fy, fw, fh));
    drawArt(g, pt, fx + (fw - pw) / 2, fy + (fh - ph) / 2, pw, ph);
    g.setClip(clip0);
  }
  /** Scenario spellings of Leaders of Honor whose Inspired Tacticians portrait is named otherwise. */
  static final Map<String, String> LOH_ALIAS = new HashMap<>();
  static { LOH_ALIAS.put("Raevski", "Raevsky"); LOH_ALIAS.put("Saint-Cyr", "StCyr"); LOH_ALIAS.put("Gouvion Saint-Cyr", "StCyr"); LOH_ALIAS.put("La Romana", "Romana"); LOH_ALIAS.put("de Tolly", "Barclay"); LOH_ALIAS.put("D'Erlon", "dErlon"); LOH_ALIAS.put("Tolstoi", "Ostermann"); }
  /** A film shows a Leader of Honor as his portrait in a disc with his name (CCA's films; Mark, 1 Dec 2026, from the MD15
   *  film: "Leader icons"), in the Figures view only and only for the scenario's own Leaders of Honor (Mark, 2 Dec 2026:
   *  "leader portrait discs - appropriate in figures mode. otherwise use the blocks (only use portraits for actual leaders
   *  of honor"; Drouet (d'Erlon) is no Leader of Honor in MD15). Every other Leader, and every Leader with blocks or the
   *  legacy labels, keeps his own piece. */
  boolean leaderDisc(Piece l) {
    Game gm = g();
    return film && figures() && gm != null && l != null && gm.honorShown(l) && honorLabel(l.name, l.nation) != null;
  }
  /** A Leader of Honor's portrait as an oval miniature, as the 18th century painted them (Mark, 2 Dec 2026: "discs should
   *  be ovals like c18th miniature portraits"): his portrait in an upright oval, a gilt frame with a fine line of his
   *  army's colour inside it, a small gilt bow on top, his name on a pale ribbon under it. With a unit, smaller, at the
   *  hex's upper right over the unit's figures; on his own, in the middle of the hex. {@code p}: the hex's centre. */
  void paintLeaderDisc(Graphics2D g0, Piece l, Point2D p, boolean attached) {
    double ry = attached ? R * 0.34 : R * 0.44, rx = ry * 0.76;
    double cx = attached ? p.getX() + R * 0.50 : p.getX(), cy = attached ? p.getY() - R * 0.46 : p.getY() - R * 0.10;
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    double fr = ry * 0.13;   // the gilt frame's width
    Ellipse2D outer = new Ellipse2D.Double(cx - rx, cy - ry, 2 * rx, 2 * ry);
    g.setColor(new Color(0, 0, 0, 120)); g.fill(new Ellipse2D.Double(cx - rx + ry * 0.07, cy - ry + ry * 0.10, 2 * rx, 2 * ry));
    g.setPaint(new LinearGradientPaint(new Point2D.Double(cx - rx, cy - ry), new Point2D.Double(cx + rx, cy + ry),
        new float[] { 0f, 0.35f, 0.55f, 1f }, new Color[] { new Color(0xf6e08a), new Color(0xb8862a), new Color(0xe9c45a), new Color(0x7a5414) }));
    g.fill(outer);
    double ix = rx - fr, iy = ry - fr;
    Ellipse2D inner = new Ellipse2D.Double(cx - ix, cy - iy, 2 * ix, 2 * iy);
    g.setColor(nationColour(l.nation)); g.fill(inner);
    double px = ix - fr * 0.35, py = iy - fr * 0.35;
    Ellipse2D face = new Ellipse2D.Double(cx - px, cy - py, 2 * px, 2 * py);
    g.setColor(new Color(0x2a2418)); g.fill(face);
    BufferedImage im = l.name != null ? honorLabel(l.name, l.nation) : null;
    if (im != null) {   // the portrait fills the oval: the picture's upper part, where the face is
      double k = Math.max(2 * px / im.getWidth(), 2 * py / (im.getHeight() * 0.80)), iw = im.getWidth() * k, ih = im.getHeight() * k;
      Shape c0 = g.getClip(); g.clip(face);
      g.drawImage(im, (int) Math.round(cx - iw / 2), (int) Math.round(cy - py - ih * 0.03), (int) Math.round(iw), (int) Math.round(ih), null);
      g.setClip(c0);
    }
    g.setStroke(new BasicStroke((float) Math.max(1, ry * 0.03))); g.setColor(new Color(0x5a3c0c));
    g.draw(outer); g.draw(inner);
    // the bow on top, gilt, as a miniature hung from its ribbon
    double bw = rx * 0.34, bh = ry * 0.16, by0 = cy - ry - bh * 0.35;
    java.awt.geom.Path2D bow = new java.awt.geom.Path2D.Double();
    bow.moveTo(cx, by0 + bh * 0.5); bow.curveTo(cx - bw * 0.6, by0 - bh * 0.2, cx - bw, by0 + bh * 0.2, cx - bw * 0.9, by0 + bh * 0.8); bow.closePath();
    bow.moveTo(cx, by0 + bh * 0.5); bow.curveTo(cx + bw * 0.6, by0 - bh * 0.2, cx + bw, by0 + bh * 0.2, cx + bw * 0.9, by0 + bh * 0.8); bow.closePath();
    g.setColor(new Color(0xd9a520)); g.fill(bow); g.setColor(new Color(0x5a3c0c)); g.draw(bow);
    g.setColor(new Color(0xe9c45a)); g.fill(new Ellipse2D.Double(cx - bh * 0.32, by0 + bh * 0.18, bh * 0.64, bh * 0.64));
    if (!genericLeader(l)) {
      String nm = I18n.piece(g(), l);
      g.setFont(new Font(Font.SERIF, Font.BOLD | Font.ITALIC, (int) Math.max(9, Math.round(R * (attached ? 0.17 : 0.19)))));
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      FontMetrics fm = g.getFontMetrics(); double tw = fm.stringWidth(nm) + R * 0.12, th = fm.getAscent() + fm.getDescent() * 0.6, ty = cy + ry - th * 0.30;
      g.setColor(new Color(0xf4ecd6)); g.fill(new java.awt.geom.RoundRectangle2D.Double(cx - tw / 2, ty, tw, th, th * 0.5, th * 0.5));
      g.setColor(new Color(0xd9a520)); g.setStroke(new BasicStroke(1f)); g.draw(new java.awt.geom.RoundRectangle2D.Double(cx - tw / 2, ty, tw, th, th * 0.5, th * 0.5));
      g.setColor(new Color(0x2a1d0a)); g.drawString(nm, (float) (cx - fm.stringWidth(nm) / 2.0), (float) (ty + fm.getAscent() * 0.95));
    }
    g.dispose();
  }
  /** Figures view: a Leader of Honor keeps the standard Leader figure and carries a gilt oval portrait, head and shoulders,
   *  at his upper left (Mark, 30 Dec 2026, 19:53, on the options: "this would be a better place for the portrait, which
   *  needs to contain at least the head and shoulders of the leader's full portrait"). 12 mm wide at true scale, its
   *  centre 10.5 mm left of the figure's middle and 8 mm below its top; with a unit, 8 mm left and 20 mm down. {@code cx}: the figure's middle; {@code top}: its top. */
  void honorOval(Graphics2D g0, Piece l, double cx0, double top, boolean attached) {
    Game gm = g();
    if (gm == null || l == null || l.name == null || !gm.honorShown(l)) return;
    BufferedImage im = honorLabel(l.name, l.nation); if (im == null) return;
    double mm = UNITS_PER_MM, rx = 6 * mm, ry = rx / 0.76, cx = cx0 - (attached ? 8 : 10.5) * mm, cy = top + (attached ? 20 : 8) * mm;   // with a unit: lower, beside his horse (Mark, 30 Dec 2026, on the Waterloo picture: "lower portrait here (attached leaders)")
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    double fr = ry * 0.10;
    Ellipse2D outer = new Ellipse2D.Double(cx - rx, cy - ry, 2 * rx, 2 * ry);
    g.setColor(new Color(0, 0, 0, 110)); g.fill(new Ellipse2D.Double(cx - rx + ry * 0.06, cy - ry + ry * 0.08, 2 * rx, 2 * ry));
    g.setPaint(new LinearGradientPaint(new Point2D.Double(cx - rx, cy - ry), new Point2D.Double(cx + rx, cy + ry),
        new float[] { 0f, 0.35f, 0.55f, 1f }, new Color[] { new Color(0xf6e08a), new Color(0xb8862a), new Color(0xe9c45a), new Color(0x7a5414) }));
    g.fill(outer);
    double px = rx - fr, py = ry - fr;
    Ellipse2D face = new Ellipse2D.Double(cx - px, cy - py, 2 * px, 2 * py);
    g.setColor(new Color(0x2a2418)); g.fill(face);
    double k = Math.max(2 * px / im.getWidth(), 2 * py / im.getHeight()), iw = im.getWidth() * k, ih = im.getHeight() * k;   // the whole portrait, trimmed to the oval: head and shoulders at least
    Shape c0 = g.getClip(); g.clip(face);
    g.drawImage(im, (int) Math.round(cx - iw / 2), (int) Math.round(cy - py), (int) Math.round(iw), (int) Math.round(ih), null);
    g.setClip(c0);
    g.setStroke(new BasicStroke((float) Math.max(1, ry * 0.03))); g.setColor(new Color(0x5a3c0c)); g.draw(outer); g.draw(face);
    g.dispose();
  }
  void paintLeader(Graphics2D g, Piece l, Point2D p, boolean attached, Decision d) {
    if (leaderDisc(l)) { paintLeaderDisc(g, l, p, attached); return; }
    boolean figures = figures();
    BufferedImage im = Art.get((figures ? "fig_" : "mini_") + prefix(l.nation) + "_LDR.png");
    if (!figures) im = slim(im);
    double sc = figures ? (attached ? 1.15 : 1.35) : leaderTrueScale(im);   // a Leader on its own: true size too (#189)
    if (attached && !figures && leaderScale > 0) sc = leaderScale;   // tucked in behind the unit, as tall as an artillery block
    if (figures && im != null) sc = (attached ? 72.0 : 80.0) / im.getHeight();
    if (!attached) base(g, l, new Point2D.Double(p.getX(), p.getY() + R * 0.12), R * 0.85, R * 0.6, d);
    else if ((l.ordered && l.detachOrdered) || (selected != null && selected == l.id) || (panel != null && panel.defaultLeaderCandidates().contains(l.id))) {
      // attached Leaders are not marked; only one ordered on its own (to detach) or picked to move
      base(g, l, new Point2D.Double(p.getX(), p.getY() + 6), 56, 22, d);
    }
    if (im != null) { BufferedImage art = im; double iw = im.getWidth() * sc, ih = im.getHeight() * sc;
      BufferedImage lp = (ViewOptions.on(Opt.LABELS) || ViewOptions.on(Opt.V5)) && !figures ? leaderLabel(l) : null;
      if (lp != null) { Color ec = new Color(lp.getRGB(0, lp.getHeight() / 2)); int fw0 = Math.max(ec.getRed(), Math.max(ec.getGreen(), ec.getBlue())) - Math.min(ec.getRed(), Math.min(ec.getGreen(), ec.getBlue())) > 80 ? Math.min(4, ccue.ui.PieceSizes.frameWidth(lp)) : 0;   // a strong-coloured line only, not the portrait's pale ground   // a line drawn into the portrait (Wellington's red) is taken off: every label gets the same edge (Mark, 30 Dec 2026)
        if (fw0 > 0 && lp.getWidth() > 2 * fw0 + 4 && lp.getHeight() > 2 * fw0 + 4) lp = lp.getSubimage(fw0, fw0, lp.getWidth() - 2 * fw0, lp.getHeight() - 2 * fw0); }
      if (lp != null && ViewOptions.on(Opt.V5)) {   // v5 (fre_block_ldr.png): the tall Leader block, his picture on its face
        double[] f = v5Face(V5_LDR, attached && l.hex != null ? g().unitAt(l.hex) : null); double fw = f[0], fh = f[1], dep = f[2], e = ccue.ui.PieceSizes.BLOCK_MARGIN_MM * UNITS_PER_MM;   // 1 mm all round (Mark, 30 Dec 2026, 18:30)
        Graphics2D gl = g; ccue.ui.OneBlockLayout.Places lop = attached && l.hex != null ? onePlaces(g().unitAt(l.hex)) : null;
        double[] lst = lop != null ? standOne(centre(l.hex), lop.leader) : null;
        if (!attached && lst == null) { ccue.ui.OneBlockLayout.Places alone = oneLeaderAlone(l); if (alone != null && alone.leader != null) lst = standOne(p, alone.leader); }   // tilted One block: a Leader alone at core's place (Mark, 1 Jan 2027, 21:15: "bottom edge slightly back"; core v0.243.4)
        if (lst != null) { g = (Graphics2D) g.create(); g.translate(lst[0], lst[1]); g.scale(lst[2], lst[2]); p = new Point2D.Double(dep / 2, -(fh + dep) / 2); }   // tilted One block: at his own foot
        double fx = p.getX() - (fw + dep) / 2, fy = p.getY() - (fh - dep) / 2;   // full size behind his unit too (v5.1)
        if (!attached) v5Bottom = lst != null ? lst[1] + (fy + fh) * lst[2] : fy + fh;
        paintV5Block(g, nationColour(l.nation), fx, fy, fw, fh, dep);
        noteBox(l.id, fx, fy - dep, fw + dep, fh + dep); hitBlock(g, l.id, fx, fy, fw, fh, dep);
        { double pw = fw - 2 * e, ph = fh - 2 * e, k = Math.max(pw / lp.getWidth(), ph / lp.getHeight()), iw2 = lp.getWidth() * k, ih2 = lp.getHeight() * k;   // his portrait fills the tall face (core PieceSizes)
          Shape clip0 = g.getClip(); g.clip(new Rectangle2D.Double(fx + e, fy + e, pw, ph));
          drawArt(g, lp, fx + e + (pw - iw2) / 2, fy + e + (ph - ih2) / 2, iw2, ih2); g.setClip(clip0); }
        if (lst != null) { g.dispose(); g = gl; }
      } else if (lp != null) {   // Labels (v4, fre_LDR.png): his picture in a thin frame of the nation's colour, in the block's place
        double[] b = v4LeaderBox(attached || labelSizes() ? p : new Point2D.Double(p.getX(), p.getY() - R * 0.06));   // Labels: a Leader alone in the hex's middle (core LabelLayout)
        double fx = b[0], fy = b[1], fw = b[2], fh = b[3], e = ccue.ui.PieceSizes.BORDER_MM * UNITS_PER_MM, pw = fw - 2 * e;   // the same edge as his army's labels
        if (labelSizes()) { ccue.ui.PieceLook.labelCounterBevelled(g, lp, nationColour(l.nation), fx, fy, fw, fh, e, e, BoardCanvas::drawArt); noteBox(l.id, fx, fy, fw, fh); hitBox(g, l.id, fx, fy, fw, fh); }   // face-on, bevelled (the approved labels sheet, core v0.244.0)
        else {
        g.setColor(new Color(0, 0, 0, 90)); g.fill(new Rectangle2D.Double(fx + 2, fy + 2, fw, fh));
        g.setColor(nationColour(l.nation)); g.fill(new Rectangle2D.Double(fx, fy, fw, fh)); noteBox(l.id, fx, fy, fw, fh); hitBox(g, l.id, fx, fy, fw, fh);
        { double ph = fh - 2 * e, k = Math.max(pw / lp.getWidth(), ph / lp.getHeight()), iw2 = lp.getWidth() * k, ih2 = lp.getHeight() * k;
          Shape clip0 = g.getClip(); g.clip(new Rectangle2D.Double(fx + e, fy + e, pw, ph));
          drawArt(g, lp, fx + e + (pw - iw2) / 2, fy + e + (ph - ih2) / 2, iw2, ih2); g.setClip(clip0); }
        }
        if (leaderNamesShown() && !genericLeader(l)) {   // v4: the name under his counter, grey italics on a pale strip
          String nm = I18n.piece(g(), l);
          g.setFont(new Font("SansSerif", Font.BOLD | Font.ITALIC, (int) Math.max(9, Math.round(R * 0.21)))); FontMetrics fm = g.getFontMetrics();
          double tw = fm.stringWidth(nm) + 6, th = fm.getAscent() + 2, ty = attached ? fy - th - 1 : fy + fh + 1;   // above him when he stands behind his unit, never on a piece (Mark, 30 Dec 2026)
          g.setColor(new Color(255, 255, 255, 110)); g.fill(new Rectangle2D.Double(fx + fw / 2 - tw / 2, ty, tw, th));
          Object aa = g.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
          g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
          g.setColor(new Color(0x55, 0x55, 0x55)); drawCentred(g, nm, fx + fw / 2, ty + fm.getAscent() * 0.9, 2);
          if (aa != null) g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa);
        }
        if (attached && l.ordered && l.detachOrdered && l.moved == 0) {   // ordered on his own (to detach): outlined round his counter
          java.awt.geom.RoundRectangle2D box = new java.awt.geom.RoundRectangle2D.Double(fx - 3, fy - 3, fw + 6, fh + 6, 7, 7);
          Stroke s0 = g.getStroke(); g.setStroke(new BasicStroke(4.5f)); g.setColor(new Color(20, 20, 30, 200)); g.draw(box);
          g.setStroke(new BasicStroke(3f)); g.setColor(ORDER_BLUE); g.draw(box); g.setStroke(s0);
        }
        return;
      } else {
        if (!figures && attached && leaderOf != null && leaderGround != null && groundStanding()) {   // tilted: on the ground behind his unit
          BufferedImage ui = slim(Art.get("mini_" + artName(leaderOf) + ".png"));
          double[][] gf = ui == null ? null : groundForm(Math.max(1, Math.min(shownBlocks(leaderOf), 6)), groundTwoUp(leaderOf, Math.max(1, Math.min(shownBlocks(leaderOf), 6))), faceWidth(ui) / ART_PX_PER_MM, true, fileMore(leaderOf), fileSpread(leaderOf)); if (gf != null && leaderOf.inSquare()) gf = backForSquare(gf, faceWidth(ui) / ART_PX_PER_MM, gf.length - 1);
          if (gf != null) {
            double[] st = standOn(leaderGround, gf[gf.length - 1], im, sc); sc = st[2]; iw = im.getWidth() * sc; ih = im.getHeight() * sc;
            p = new Point2D.Double(st[0], st[1] + 4); leaderStoodAt = p; leaderBeside = !groundTwoUp(leaderOf, Math.max(1, Math.min(shownBlocks(leaderOf), 6))); leaderScale = sc;
          }
        }
        if (figures) drawFigure(g, l, art, p.getX() - iw / 2, p.getY() - ih / 2 - 4, iw, ih, 1);
        if (figures) honorOval(g, l, p.getX(), p.getY() - ih / 2 - 4, attached);
        else { if (tilting()) blockShadow(g, art, p.getX() - iw / 2, p.getY() - ih / 2 - 4, sc); drawArt(g, art, p.getX() - iw / 2, p.getY() - ih / 2 - 4, iw, ih); }
        noteArt(l.id, p.getX() - iw / 2, p.getY() - ih / 2 - 4, iw, ih, sc, figures); hitArt(g, l.id, art, p.getX() - iw / 2, p.getY() - ih / 2 - 4, iw, ih);
        if (!figures) honorFace(g, l, p.getX() - iw / 2, p.getY() - ih / 2 - 4, sc);
      }
      // an attached Leader ordered on his own (to detach) gets the ordered outline round his own figure, not round the hex
      // (Rolica playtest, 12 Nov 2026: the hex outline read as his unit ordered too)
      if (attached && l.ordered && l.detachOrdered && l.moved == 0) {
        java.awt.geom.RoundRectangle2D box = new java.awt.geom.RoundRectangle2D.Double(p.getX() - iw / 2 - 3, p.getY() - ih / 2 - 7, iw + 6, ih + 6, 7, 7);
        Stroke s0 = g.getStroke(); g.setStroke(new BasicStroke(4.5f)); g.setColor(new Color(20, 20, 30, 200)); g.draw(box);
        g.setStroke(new BasicStroke(3f)); g.setColor(ORDER_BLUE); g.draw(box); g.setStroke(s0);
      }
    }
    if (!leaderNamesShown() || genericLeader(l)) return;
    if (!figures && attached && leaderScale > 0) return;   // tucked in behind: named after the unit is drawn (paintBehindName)
    if (!figures && !attached && im != null) {
      // on its own (Mark, 3 Nov 2026): the name runs down beside the block, the base of the letters on its right edge
      double iw = im.getWidth() * sc, ih = im.getHeight() * sc, edge = p.getX() - iw / 2 + (im.getWidth() - ART_RIGHT) * sc;
      double top = p.getY() - ih / 2 - 4 + ART_CLEAR * sc;
      if (v5Pieces()) {   // v5.1: on its blue label under the block
        double[] f = v5Face(V5_LDR);
        paintV5Name(g, I18n.piece(g(), l), p.getX() - f[2] / 2, p.getY() + (f[1] + f[2]) / 2 + 2, Math.max(9, R * 0.22));
        return;
      }
      namePlate(g, l, p.getX() - iw / 2 + (ART_CLEAR + (im.getWidth() - ART_PAD_W) / 2.0) * sc, top);   // centred over his block's face (Mark, 30 Dec 2026: names above the pieces)
      return;
    }
    if (im != null && figures) {   // over the figure's head
      double ih = im.getHeight() * sc;
      namePlate(g, l, p.getX(), p.getY() - ih / 2 - 4);
    } else namePlate(g, l, p.getX(), attached ? p.getY() - (im != null ? im.getHeight() * sc / 2 : 30) : p.getY() - 30);
  }
  /** A Leader's name on its cream plate, centred at cx just above top (core LeaderName, v0.199.0; Mark, 30 Dec 2026,
   *  19:24: readable over any background, off by default in game). */
  void namePlate(Graphics2D g, Piece l, double cx, double top) {
    ccue.ui.LeaderName.plate(g, I18n.piece(g(), l), cx, top, UNITS_PER_MM, null, l.hex == null ? null : hexPath(centre(l.hex), R - 2));   // inside his own hex, never over another hex's pieces (Mark, 30 Dec 2026, 19:56)
  }

  /**
   * The name of a Leader tucked in behind its unit (Mark, 3 Nov 2026): from the Leader block's right edge, running on in
   * the open space above the unit's blocks.
   */
  void paintBehindName(Graphics2D g, Piece l, Point2D p) {
    if (!leaderNamesShown() || genericLeader(l)) return;
    if (v5Pieces() && !Double.isNaN(v5Bottom)) {   // v5.1: under the stack, on its blue label
      Piece u = g().unitAt(l.hex); double dep = v5Face(V5_INF)[2];
      double cx = u != null && u.hex != null ? centre(u.hex).getX() - dep / 2 : p.getX();
      paintV5Name(g, I18n.piece(g(), l), cx, v5Bottom + 2, Math.max(9, R * 0.22)); return;
    }
    BufferedImage im = slim(Art.get("mini_" + prefix(l.nation) + "_LDR.png"));
    if (im == null || leaderScale <= 0) return;
    double sc = leaderScale, iw = im.getWidth() * sc, ih = im.getHeight() * sc;
    double x = p.getX() - iw / 2 + (im.getWidth() - ART_RIGHT) * sc + 2;
    double y = Double.isNaN(unitTop) ? p.getY() - ih / 2 - 5 : unitTop - 8;   // 5 higher (Mark, 4 Nov 2026)
    double ownTop = p.getY() - ih / 2 + ART_CLEAR * sc, faceCx = p.getX() - iw / 2 + (ART_CLEAR + (im.getWidth() - ART_PAD_W) / 2.0) * sc;
    if (leaderBeside) {   // tilted, beside a single file: over his own block, centred
      leaderBeside = false;
      namePlate(g, l, faceCx, ownTop); return;
    }
    namePlate(g, l, faceCx, Double.isNaN(unitTop) ? ownTop : Math.min(ownTop, unitTop));   // over his block, clear of the unit's blocks
  }

  /** GMT's battle die from the Army Reference Cards (Mark, 9 Nov 2026), with a count beside it on the cards' orange cell
   *  when there is one (dice on a combat target), or alone (the Leader casualty check: click here). */
  static void paintDie(Graphics2D g, double x, double y, double d0, String label) { paintDie(g, x, y, d0, label, 0); }
  /** state 0: as it is; 1: not ready (the attack can still take partners or cards): greyed, a small "…" mark; 2: ready
   *  (nothing more to add): a small tick. Either way a click on it attacks (Mark, 9 Nov 2026). 3: settled but the other
   *  side's choice: greyed with the tick; 4: this player's choice and still open: bright with the "…" (Mark, 19 Nov 2026). */
  static void paintDie(Graphics2D g, double x, double y, double d0, String label, int state) {
    if (state != 0 && label != null) {
      paintDie(g, x, y, d0, label, 0);
      g.setFont(new Font("SansSerif", Font.BOLD, (int) Math.round(d0 * 0.62))); double tw = g.getFontMetrics().stringWidth(label);
      double w = d0 * 0.95 + tw + 10, h = d0 * 0.9, x0 = x - w / 2, y0 = y - h / 2;
      boolean dull = state == 1 || state == 3, open = state == 1 || state == 4;
      if (dull) { g.setColor(new Color(120, 120, 120, 170)); g.fill(new java.awt.geom.RoundRectangle2D.Double(x0, y0, w, h, 8, 8)); }
      double r = d0 * 0.24, bx = x0 + w - r * 0.6, by = y0 - r * 0.4;   // the small mark at the top right corner
      g.setColor(open ? new Color(90, 90, 90) : dull ? new Color(60, 110, 70) : new Color(40, 140, 60)); g.fill(new Ellipse2D.Double(bx - r, by - r, 2 * r, 2 * r));
      g.setColor(Color.WHITE); g.setStroke(new BasicStroke((float) Math.max(1.6, r * 0.28), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      if (open) { for (int k = -1; k <= 1; k++) g.fill(new Ellipse2D.Double(bx + k * r * 0.5 - r * 0.13, by - r * 0.13, r * 0.26, r * 0.26)); }
      else { Path2D t = new Path2D.Double(); t.moveTo(bx - r * 0.45, by); t.lineTo(bx - r * 0.1, by + r * 0.35); t.lineTo(bx + r * 0.5, by - r * 0.35); g.draw(t); }
      return;
    }
    if (label == null) {
      g.setColor(new Color(0, 0, 0, 90)); g.fill(new Ellipse2D.Double(x - d0 * 0.55, y - d0 * 0.55 + 2, d0 * 1.1, d0 * 1.1));
      g.setColor(new Color(0xf8c896)); g.fill(new Ellipse2D.Double(x - d0 * 0.55, y - d0 * 0.55, d0 * 1.1, d0 * 1.1));
      g.setColor(new Color(0x8c5a2a)); g.setStroke(new BasicStroke(1.5f)); g.draw(new Ellipse2D.Double(x - d0 * 0.55, y - d0 * 0.55, d0 * 1.1, d0 * 1.1));
      AidIcons.paintBattleDie(g, x, y, d0 * 0.9);
      return;
    }
    g.setFont(new Font("SansSerif", Font.BOLD, (int) Math.round(d0 * 0.62))); double tw = g.getFontMetrics().stringWidth(label);
    double w = d0 * 0.95 + tw + 10, h = d0 * 0.9, x0 = x - w / 2, y0 = y - h / 2;
    java.awt.geom.RoundRectangle2D cell = new java.awt.geom.RoundRectangle2D.Double(x0, y0, w, h, 8, 8);
    g.setColor(new Color(0, 0, 0, 100)); g.fill(new java.awt.geom.RoundRectangle2D.Double(x0 + 2, y0 + 3, w, h, 8, 8));
    g.setColor(new Color(0xf8c896)); g.fill(cell);
    g.setColor(new Color(0x8c5a2a)); g.setStroke(new BasicStroke(1.4f)); g.draw(cell);
    AidIcons.paintBattleDie(g, x0 + d0 * 0.5, y, d0 * 0.78);
    g.setColor(new Color(0x2a1d0a)); g.drawString(label, (float) (x0 + d0 * 0.95), (float) (y + d0 * 0.22));
  }
  /** The Leader casualty check: GMT's battle die on each Leader's hex to click (or the prompt's button). */
  void paintLeaderCheck(Graphics2D g) {
    Decision d = g().decision();
    if (d == null || d.kind != Kind.LEADER_CHECK || !c.canAct(d.side) || holdPrompt(d)) return;   // after the hits have been shown
    for (Hex h : d.hexes) hexDie(g, centre(h), R * 0.62, -R * 0.58, 42, null, 0);
  }
  /** A die on a hex (the Leader check, a combat target's dice), placed from the hex centre c. Tilted, the whole die is
   *  drawn through the hex's one upright transform, as paintPieces draws the blocks: drawn through an UPRIGHT
   *  ProjectingGraphics each part (top face, the crossed sabres, the sides) was placed by its own centre and the
   *  sabres were lost from the top face (Mark, 25 Nov 2026). */
  void hexDie(Graphics2D g, Point2D c, double dx, double dy, double d0, String label, int state) {
    Graphics2D gg = tiltRaw != null ? (Graphics2D) tiltRaw.create() : (Graphics2D) g.create();
    try {
      if (tiltRaw != null) { gg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); gg.transform(tilt.upright(c)); }
      paintDie(gg, c.getX() + dx, c.getY() + dy, d0, label, state);
    } finally { gg.dispose(); }
  }
  /** While the tilted battlefield draws what stands up (paintTilted), its graphics in tilt units; else null. */
  Graphics2D tiltRaw;

  /** Tactician cards in place: the units the picked card can go on (gold rings), and a small card on each armed unit. */
  void paintInPlaceCards(Graphics2D g) {
    if (panel == null) return;
    // the rings lie on the board (in perspective when tilted; Mark's MD15 game, 30 Nov 2026)
    Graphics2D rg = tiltRaw != null ? new ProjectingGraphics((Graphics2D) tiltRaw.create(), tilt, ProjectingGraphics.Mode.PLANE) : g;
    try {
      for (Integer id : panel.pickUnits()) {
        Piece p = g().piece(id); if (p == null || p.hex == null) continue;
        Point2D c0 = centre(p.hex);
        rg.setColor(new Color(240, 200, 60, 200)); rg.setStroke(new BasicStroke(4f)); rg.draw(hexPath(c0, R * 0.92));
      }
    } finally { if (rg != g) rg.dispose(); }
    if (panel != null) return;   // the armed cards: CardPlays keeps each on its unit (it flies there from the hand)
    for (Map.Entry<Integer, String> e : panel.armedCards().entrySet()) {
      Piece p = g().piece(e.getKey()); if (p == null || p.hex == null) continue;
      Point2D c0 = centre(p.hex); double x = c0.getX() - R * 0.78, y = c0.getY() - R * 0.62;
      BufferedImage im = CardFaces.tactician(Tactician.valueOf(GamePanel.bare(e.getValue()).split(":")[1]));
      double w = R * 0.42, h = w * 87 / 62;
      g.setColor(new Color(0, 0, 0, 120)); g.fill(new Rectangle2D.Double(x + 2, y + 2, w, h));
      if (im != null) g.drawImage(im, (int) x, (int) y, (int) w, (int) h, null);
      g.setColor(new Color(240, 200, 60)); g.setStroke(new BasicStroke(2f)); g.draw(new Rectangle2D.Double(x, y, w, h));
    }
  }
  void paintTargetsInfo(Graphics2D g) {
    Decision d = g().decision();
    // battle back (Eylau playtest, 11 Nov 2026, [t11.4.238]: "does it make sense for dice icon (and number) to display on the
    // battle-back target? Click to do battle back"): the die on the unit it would battle back against, with the dice it
    // would roll; a click there battles back (the strip keeps Battle back, the Battle Back Bonus and Don't battle back)
    // ... and on the other side's screen too (Wertingen playtest, 23 Nov 2026, [t2.4.41]: "Missing dice icon / number (4)
    // on the french cavalry that are now subject to battle back. It's a core design standard"), in the other side's style
    if (d != null && d.kind == Kind.BATTLE_BACK) {
      if (holdPrompt(d)) return;   // after the attacker's dice and hits have been shown
      boolean mine = c.canAct(d.side);
      Integer n = battleBackDice(d);
      if (n != null && mine && panel != null && panel.bbChoice(g()) != null) n += 1;   // a Battle Back Bonus played on it
      for (Hex h : d.hexes) { Point2D p = centre(h); hexDie(g, p, 0, -R * 0.72, 36, n == null ? null : lbl(n), n == null ? 0 : mine ? 2 : 3); }
      return;
    }
    // a square battling first (Rolica playtest, 22 Nov 2026, [t3.5.153]): its die on the cavalry it battles, seen by both
    // sides; the cavalry's side clicks it (or Continue) to let the square roll
    if (d != null && d.kind == Kind.RESPOND && d.msg != null && "prompt.squareFirst".equals(d.msg.key) && !d.hexes.isEmpty() && d.msg.args.length > 1 && d.msg.args[1] instanceof Number) {
      Point2D p = centre(d.hexes.get(0)); hexDie(g, p, 0, -R * 0.72, 36, lbl(d.msg.args[1]), c.canAct(d.side) ? 2 : 3);
      return;
    }
    // a first strike coming (Wertingen playtest, 23 Nov 2026, [t10.4.305]: "when the Austrian FA played Artillery Canister,
    // its battle die icon appeared on itself and not on the French cavalry"): the striker's die on the unit it strikes
    if (d != null && d.kind == Kind.RESPOND && d.msg != null && "prompt.smokeFirstStrike".equals(d.msg.key) && d.msg.args.length > 3
        && d.msg.args[2] instanceof Msg.P && d.msg.args[3] instanceof Integer) {
      Piece at = g().piece(((Msg.P) d.msg.args[2]).id);
      if (at != null && at.hex != null) {
        Point2D p = centre(at.hex);
        hexDie(g, p, 0, -R * 0.72, 36, String.valueOf(d.msg.args[3]), c.canAct(d.side) ? 2 : 3);
        return;
      }
    }
    if (d != null && d.kind == Kind.MOVE) {   // the dice the unit just moved would roll, once movement ends (CLICK_THROUGH)
      for (Map.Entry<Hex, Integer> t : moveDice().entrySet()) hexDie(g, centre(t.getKey()), 0, -R * 0.72, 36, lbl(t.getValue()), 0);
      return;
    }
    if (d == null || d.kind != Kind.COMBAT || selected == null || !c.canAct(d.side)) {
      Object[] bd = g() == null ? null : battleDice(g());   // the attack set up: its die stays on the target until it rolls (#169)
      // once the attacker's dice are thrown the die and its tick go (Eylau playtest, 11 Nov 2026, [t15.5.348]: "once dice
      // are rolled, the 'roll dice' icon can be cleared, along with the tick"); the hover card still gives the dice thrown
      // ... and on this player's side it goes at the click that rolls (Rolica playtest, 12 Nov 2026, [t6.5.101]: "clear the
      // die icon immediately before the dice roll happens (ie on the click to roll)"); the other players still see it
      if (bd == null) rollClicked = null;
      Object[] ip = bd == null ? null : g().battleInProgress(); Piece by = ip == null ? null : g().piece((Integer) ip[0]);
      if (by != null && d != null && d.kind == Kind.RESPOND && d.side == by.side && c.canAct(d.side)) rollClicked = null;   // the attacker still to choose before the roll: the die stays
      if (bd != null && rollClicked != null && rollClicked.equals(bd[0].toString())) bd = null;
      if (bd != null && !Boolean.TRUE.equals(bd[3])) {   // greyed with the "…" mark while the defender decides how to react (#161), then ready
        Object[] bp = g().battleInProgress(); Piece at = bp == null ? null : g().piece((Integer) bp[0]);
        // (Mark, 19 Nov 2026, Schleiz [t9.4.292]) bright when the next choice is this player's (the defender answering, the
        // attacker's Ready or cards), dull while the other side chooses; the tick once the attacker's count is settled, the
        // "…" while he may still change it (his cards, or Ready with Confirmed rolls)
        boolean attackerChoosing = d != null && d.kind == Kind.RESPOND && at != null && d.side == at.side;
        boolean mine = d != null && d.side != null && c.canAct(d.side);
        boolean settled = !attackerChoosing;
        Point2D p = centre((Hex) bd[0]); hexDie(g, p, 0, -R * 0.72, 36, lbl(bd[1]), mine ? (settled ? 2 : 4) : (settled ? 3 : 1));
      }
      return;
    }
    Piece a = g().piece(selected);
    List<Integer> battery = new ArrayList<>(cacChosen);
    for (Hex h : Combat.targets(g(), a)) {
      int n = Combat.previewDice(g(), a, h, null);
      // a card armed on the attacker, played with the attack (Mark, 15 Nov 2026: Artillery Combat Bonus played and worked,
      // but its +1 die was not on the target's die): counted as if played
      Tactician armedTac = panel == null || a.tac != null ? null : panel.armedFor(a.id);
      if (armedTac != null) { a.tac = armedTac; try { n = Combat.previewDice(g(), a, h, null); } finally { a.tac = null; } }
      // a Grand Battery being chosen (Mark, 9 Nov 2026): the batteries joining add their dice to the count shown
      if (!battery.isEmpty() && Board.distance(a.hex, h) > 1 && Combat.isGrandBattery(g(), a, h, battery))
        n += Combat.rangedDice(g(), a, h, battery) - Combat.rangedDice(g(), a, h, Collections.emptyList());
      // ... and Combined Arms partners joining a melee (Mark, 11 Nov 2026: "show total dice on target icon")
      if (!battery.isEmpty() && Board.distance(a.hex, h) == 1 && (h.equals(pendingTarget) || pendingTarget == null) && a.arm() != Arm.ARTILLERY && Combat.combinedArmsCandidates(g(), a, h).containsAll(battery))
        n = Combat.meleeDiceWith(g(), a, h, battery);
      int state = 0;
      if (h.equals(pendingTarget)) {   // the attack being set up: greyed while partners or cards could still be added
        List<Integer> cands = supportCandidatesNow(g(), a, h);
        boolean more = false; for (Integer id : cands) if (!cacChosen.contains(id)) more = true;
        if (panel != null) { Set<String> lifted = new HashSet<>(panel.liftedCards(g(), d)); lifted.removeAll(panel.armedNames()); if (!lifted.isEmpty()) more = true; }
        state = more ? 1 : 2;
      }
      Point2D p = centre(h);
      // a die with the count (Mark, 9 Nov 2026: a die, as on GMT's cards), at the top of the hex, clear of the unit's
      // strength number at its lower right
      hexDie(g, p, 0, -R * 0.72, 36, lbl(n), state);
    }
  }
  /** On the hover card of a target whose die shows "?": why the count is hidden and how to show it (Mark, 6 Dec 2026: "my
   *  settings and my screen - seems the opposite way round?", v4 style with "Dice counts on combat targets" ticked). */
  static String countHidden() { return "<br><font size=2 color='#666666'><i>" + I18n.t(GamePanel.extras ? "ui.board.hover.countHiddenTable" : "ui.board.hover.countHiddenV4") + "</i></font>"; }
  /** The count on a die drawn before the roll: "?" with v4 dice in 5.2 (no hints, Mark 22 Nov 2026). */
  static String lbl(Object n) { return GamePanel.noCounts() ? "?" : String.valueOf(n); }

  /** The dice a battle back would roll: the prompt's own count (prompt.battleBack: unit, attacker, dice), or null. */
  static Integer battleBackDice(Decision d) {
    if (d == null || d.msg == null || !"prompt.battleBack".equals(d.msg.key) || d.msg.args.length < 3 || !(d.msg.args[2] instanceof Integer)) return null;
    return (Integer) d.msg.args[2];
  }

  /** The combat window can be moved by its title bar and closed with its ×, until the next roll (playtest 3 Nov 2026). */
  /** The dice on the battlefield as their parts (each roll's dice, each caption); null: the tray, which is all one. */
  List<Rectangle2D> cwParts;
  Rectangle2D cwRect; double cwDX, cwDY; int cwFrom = -1, cwClosedAt = -1;
  /** Film: the rolls on the board at the last frame, and those shown and gone (never shown again). */
  int filmShownFrom = -1, filmShownTo = -1; final Set<Integer> filmUsed = new HashSet<>();
  /**
   * The pinned player aids and the dice tray (Mark, 5 Nov 2026): press and drag anywhere on one to move it; a single
   * click on it closes it. Nothing under them reacts to any button, and nothing under them is hovered.
   * overlayAt: 0 none, -1 the dice tray, or 1 + the index of a pinned aid in {@link #aidRects} (the topmost wins).
   */
  final LinkedHashMap<Integer, Rectangle2D> aidRects = new LinkedHashMap<>();   // unit id -> the aid on screen, as last painted
  final Map<Integer, Point2D> aidOff = new HashMap<>();                           // unit id -> where it was dragged to (screen px)
  int ovKind; Integer ovAid; Point ovStart, ovLast; boolean ovMoved;
  int overlayAt(Point pt) {
    List<Integer> ids = new ArrayList<>(aidRects.keySet());
    for (int i = ids.size() - 1; i >= 0; i--) if (aidRects.get(ids.get(i)).contains(pt)) return 1 + i;
    // dice on the battlefield: only a roll's dice or its caption, so a unit beside or between them keeps its click
    // (core DiceLanding.pressed; Neptune found it, 31 Dec 2026)
    if (cwRect != null && (cwParts == null ? hitsUpright(cwRect, pt.x, pt.y) : ccue.ui.DiceLanding.pressed(cwParts, r -> hitsUpright(r, pt.x, pt.y)))) return -1;
    return 0;
  }
  boolean overlayPress(MouseEvent e) {
    int k = overlayAt(e.getPoint()); if (k == 0) return false;
    if (!SwingUtilities.isLeftMouseButton(e) || e.isAltDown()) return true;   // other buttons: swallowed
    ovKind = k; ovAid = k > 0 ? new ArrayList<>(aidRects.keySet()).get(k - 1) : null; ovStart = ovLast = e.getPoint(); ovMoved = false;
    return true;
  }
  void overlayDrag(Point pt) {
    if (ovKind == 0) return;
    if (!ovMoved && ovStart.distance(pt) < 4) return;   // a still press is a click
    if (!ovMoved) { ovMoved = true; setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR)); }
    double dx = pt.x - ovLast.x, dy = pt.y - ovLast.y; ovLast = pt;
    if (ovKind < 0) { cwDX += dx / scale; cwDY += dy / scale; }
    else { Point2D o = aidOff.getOrDefault(ovAid, new Point2D.Double()); aidOff.put(ovAid, new Point2D.Double(o.getX() + dx, o.getY() + dy)); }
    repaint();
  }
  boolean overlayRelease(MouseEvent e) {
    if (ovKind == 0) return false;
    if (!ovMoved) {   // a click: close it (the tray until the next roll)
      if (ovKind < 0) { cwClosedAt = g().rolls.size(); cwRect = null; cwParts = null; }
      else { aids.remove(ovAid); aidOff.remove(ovAid); aidRects.remove(ovAid); }
    }
    ovKind = 0; ovAid = null; ovMoved = false; setCursor(Cursor.getDefaultCursor()); repaint();
    return true;
  }
  /**
   * The dice tray (Mark, 4 Nov 2026): the rolls of the latest action (usually one; Charge if Charged makes two), emptied
   * for each new roll. The dice tumble in from the unit that rolled them and land; lancers keep the dice that stood on the
   * left and add the re-rolled flags beside them. Moved by its title bar, closed with its × until the next roll.
   */
  int trayFrom = -1; long trayStart;
  /** The game's step when the dice shown were rolled, and the turn's first roll then (-1: a game just opened). Mark, 13
   *  Nov 2026 (Rolica playtest): "any subsequent action should remove the last set displayed, except rally and elan which
   *  track ordering and are removed when ordering phase moves to movement phase. For other, fade the dice away once the
   *  results have been applied." */
  int diceStep = -1, diceTurnStart = -1;
  /** A film's step whose dice were thrown before the turn ended in the same step (a First Strike that eliminates the
   *  attacker, so the turn ends with it): the rolls from here on are still this turn's for the dice tray, so they are
   *  shown (Mark, 2 Dec 2026: "I didn't notice a dice roll from the French first strike (young guard)"). -1: none. */
  int filmRollFloor = -1;
  int turnRollStart(Game gm) { return filmRollFloor >= 0 ? Math.min(gm.turnRollStart, filmRollFloor) : gm.turnRollStart; }
  /** The dice shown were rolled while ordering (an Élan or Rally roll): they stay until the movement phase. */
  boolean diceOrdering;
  /** The dice shown are a reinforcement timeline's roll (MD15, GG02), made by itself at the start of the turn: they stay
   *  until the next step, the card played (Mark, 1 Dec 2026: "keep the dice displayed - clear them if still there when
   *  the British player plays their card"). */
  boolean diceTimeline;
  static boolean timelineRoll(Game gm) {
    int n = gm.historySize(); if (n == 0) return false;
    List<String> h = gm.encodedHistory(); ccnue.engine.Action a = ccnue.engine.Action.decode(h.get(n - 1));
    return a.type == ccnue.engine.Action.Type.RESPOND && "TIMELINE_ROLL".equals(a.arg(0));
  }
  /** When the dice shown began to fade (0: not yet). */
  long diceFadeStart;
  /** Once the results are applied the dice stay this long, then fade away over DICE_FADE_MS. */
  static final int DICE_HOLD_MS = 900, DICE_FADE_MS = 900;
  static boolean ordering(Game gm) { return gm.phase() == Game.Phase.CARD || gm.phase() == Game.Phase.ORDER; }
  /** How much of the dice shown is still to be seen: 1 in full, 0 gone. */
  float diceAlpha(Game gm) {
    if (diceStep < 0) return 1;
    if (diceOrdering) return ordering(gm) && turnRollStart(gm) == diceTurnStart ? 1 : 0;   // Élan, Rally: until the units move
    long now = Clock.now(), settled = trayStart == 0 ? 0 : trayStart + 2200 + (long) trayExtra() * rollStepMs();
    if (diceTimeline) {   // the timeline roll: shown through the card played and the orders, gone when the units move
      // (Mark, MD15 vs Richard, 1 Dec 2026, [t1.1.18] "dice disappeared before allowing us to see it", [t2.1.38] "Pause
      // after a dice roll to allow players to see it": until 0.1.294 the card played cleared them, often before they landed)
      if (now < settled + DICE_SEEN_MS) return 1;
      return ordering(gm) && turnRollStart(gm) == diceTurnStart ? 1 : 0;
    }
    if (now < settled) return 1;   // still landing, their hits still falling
    boolean moved = gm.historySize() > diceStep || turnRollStart(gm) != diceTurnStart;
    // a next action of your own: gone at once. When the game went on without you (the turn ended by itself, the other
    // player or the computer acted), the dice are still seen: held, then faded, as when the results are applied (Mark,
    // Rolica v Bernabot, 1 Dec 2026 [t23.1.340]: "last rolled dice cleared before they could be seen at end turn")
    if (moved && ownStepSince(gm, diceStep)) return 0;
    // the last combat roll of a turn that ended by itself stays, in full, until the next player event: the other side's
    // Command card played (the computer's too, which first waits for them to be read: lastDiceRead), a step of this
    // screen's own, or new dice (Mark, MD15 v BernaBot, 3 Dec 2026: "it is the last combat roll of that previous turn that
    // is not getting seen. so leave those on screen until the next player event ... the other side playing a command
    // card"; until 0.1.304 they were held 0.9 s, then faded, as the computer and the timeline roll went on)
    if (!film && panel != null && lastTurnDice(gm) && !cardSince(gm, diceStep)) { diceFadeStart = 0; return 1; }
    if (!moved && gm.battleInProgress() != null) { diceFadeStart = 0; return 1; }   // its results not all applied yet (flags, retreat, battle back)
    if (diceFadeStart == 0) { diceFadeStart = now; if (!trayTimer.isRunning()) trayTimer.start(); }
    long t = now - diceFadeStart - DICE_HOLD_MS;
    return t <= 0 ? 1 : Math.max(0f, 1f - t / (float) DICE_FADE_MS);
  }
  /** The dice shown have landed and been on the board long enough to be read (no automatic step may replace them before:
   *  Mark, MD15 vs Richard, 1 Dec 2026, [t2.1.38] "never automatically progress"). */
  static final int DICE_SEEN_MS = 2500;
  public boolean diceSeen() {
    if (trayStart == 0) return true;
    return Clock.now() >= trayStart + 2200 + (long) trayExtra() * rollStepMs() + DICE_SEEN_MS;
  }
  /** A step from `from` on taken by a side played on this screen (not one the game or the other side took). The automatic
   *  timeline roll is the game's step, not the player's: the dice before it stay to be seen ([t1.1.18]). */
  boolean ownStepSince(Game gm, int from) {
    if (panel == null || panel.c == null) return true;
    List<String> h = gm.encodedHistory();
    for (int i = Math.max(0, from); i < gm.historySize(); i++) {
      Side a = gm.stepActor(i); if (a == null || !panel.c.canAct(a) || computerSide(gm, a)) continue;
      try { ccnue.engine.Action x = ccnue.engine.Action.decode(h.get(i)); if (x.type == ccnue.engine.Action.Type.RESPOND && "TIMELINE_ROLL".equals(x.arg(0))) continue; } catch (RuntimeException e) { }
      return true;
    }
    return false;
  }
  /** The dice shown were rolled in an earlier turn than this one (the turn ended with them). */
  boolean lastTurnDice(Game gm) { return diceStep >= 0 && !diceTimeline && !diceOrdering && !gm.rolls.isEmpty() && turnRollStart(gm) != diceTurnStart; }
  /** A Command card played from `from` on. */
  static boolean cardSince(Game gm, int from) {
    List<String> h = gm.encodedHistory();
    for (int i = Math.max(0, from); i < gm.historySize(); i++) {
      try { if (ccnue.engine.Action.decode(h.get(i)).type == ccnue.engine.Action.Type.PLAY_CARD) return true; } catch (RuntimeException e) { }
    }
    return false;
  }
  /** The last turn's dice are still on the battlefield, to be read: an automatic roll of the new turn (the reinforcement
   *  timeline) waits for a press instead of replacing them (Mark, MD15 v BernaBot, 3 Dec 2026). */
  /** The last turn's dice have been on the battlefield long enough to be read: the computer plays its card no sooner. */
  public boolean lastDiceRead() {
    if (trayStart == 0) return true;
    return Clock.now() >= trayStart + 2200 + (long) trayExtra() * rollStepMs() + DICE_READ_MS;
  }
  static final int DICE_READ_MS = 4000;
  public boolean lastTurnDiceShowing() {
    Game gm = g(); if (gm == null || film || !lastTurnDice(gm)) return false;
    return diceAlpha(gm) > 0;
  }
  /** A side's banner track as the table shows it: a banner won in a step the board is still showing (its dice landing,
   *  its hits falling) is placed once that has been seen, as the side bar's count (GamePanel.heldBanners; Mark, MD15 v
   *  BernaBot, 3 Dec 2026: "victory banners (as unit blocks) appear before the dice result is settled on the board"). */
  List<Game.BannerMark> shownTrack(Game gm, Side sd) {
    List<Game.BannerMark> t = gm.bannerTrack(sd);
    int held = film || panel == null ? 0 : panel.heldBanners(sd);
    return held > 0 ? t.subList(0, Math.max(0, t.size() - held)) : t;
  }
  static boolean computerSide(Game gm, Side s) { for (String o : gm.options()) if (o.startsWith("AI:" + s.name() + ":")) return true; return false; }
  /** The tray timer may stop: the dice have landed and are not fading. */
  boolean trayIdle() {
    long now = Clock.now();
    if (diceFadeStart > 0 && now < diceFadeStart + DICE_HOLD_MS + DICE_FADE_MS + 100) return false;
    return trayStart == 0 || now - trayStart > 2400 + (long) trayExtra() * rollStepMs();
  }
  static final int TUMBLE_MS = 560, DIE_GAP_MS = 70, REROLL_MS = 700, BOX_MS = 450;
  final javax.swing.Timer trayTimer = new javax.swing.Timer(30, e -> { if (trayIdle()) ((javax.swing.Timer) e.getSource()).stop(); repaint(); });   // (runs through a fade, so the dice clear by themselves)
  /** One step that rolls more than once (First Strike and the attacker's roll, Charge if Charged): the tray still shows one
   *  roll, each in turn for ROLL_STEP_MS, so the first is seen before the next replaces it (Mark, 8 Nov 2026). */
  public static final int ROLL_STEP_MS = 2500;   // 1800 until the Eylau playtest (11 Nov 2026): the dice land, then their hits fall, before the next roll
  /** The time each roll of a chain is shown: longer for dice thrown onto the battlefield, which take about 1.7 s to settle. */
  public static int rollStepMs() { return ViewOptions.on(Opt.DICE_ON_BOARD) ? 3600 : ROLL_STEP_MS; }   // (2700 until 11 Nov 2026: settle 1.9 s + hits 1.1 s + a look)
  int trayExtra() { Game gm = g(); return gm == null || trayFrom < 0 ? 0 : Math.max(0, Math.min(TRAY_CHAIN - 1, gm.rolls.size() - 1 - trayFrom)); }
  /** Rolls of one step shown one after another (#144, Mark, 9 Nov 2026: an attack, battle back, Leader checks and
   *  retreats chained automatically went by too fast); more than this and only the last is shown. */
  static final int TRAY_CHAIN = 6;
  void paintCombatWindow(Graphics2D g) {
    Game gm = g();
    float a = gm == null ? 1 : diceAlpha(gm);
    if (a > 0 && a < 1) { Graphics2D ga = (Graphics2D) g.create(); ga.setComposite(AlphaComposite.SrcOver.derive(a)); try { paintCombatWindow(ga, a); } finally { ga.dispose(); } }
    else paintCombatWindow(g, a);
  }
  void paintCombatWindow(Graphics2D g, float alpha) {
    filmShowing = false;
    try { paintCombatWindow0(g, alpha); }
    finally { if (film && !filmShowing && filmShownFrom >= 0) { for (int k = filmShownFrom; k < filmShownTo; k++) filmUsed.add(k); filmShownFrom = filmShownTo = -1; } }
  }
  boolean filmShowing;
  void paintCombatWindow0(Graphics2D g, float alpha) {
    Game gm = g();
    cwRect = null; cwParts = null;
    if (!ViewOptions.on(Opt.COMBAT_WINDOW)) return;
    if (panelUp()) return;   // a film's combat panel holds the dice
    if (cwClosedAt >= 0 && gm.rolls.size() == cwClosedAt) return;   // closed until the next roll
    cwClosedAt = -1;
    int n = gm.rolls.size();
    if (trayFrom < 0 || trayFrom >= n) return;
    if (alpha <= 0 || n <= turnRollStart(gm) && !lastTurnDice(gm)) return;   // their time is over; (a game just opened) nothing rolled this turn yet
    // taking ground (Eylau playtest, 11 Nov 2026, [t13.4.304]: "take ground - clear dice from previous combat!!"): once the
    // dice and their hits have been shown, the combat's dice leave the board for the choice of where to go
    Decision dn = gm.decision();
    if (dn != null && (dn.kind == Kind.ADVANCE || dn.kind == Kind.BONUS_ATTACK) && !holdPrompt(dn)) return;
    // a Leader check waiting (Mark, 16 Nov 2026, Rolica [t4.4.94]: "the combat dice should have disappeared. The hits have
    // been applied! Now I can't easily see the LCC icon"): the dice that called for it leave once their hits are shown
    if (dn != null && dn.kind == Kind.LEADER_CHECK && !holdPrompt(dn)) return;
    int from = n - 1;   // only the last roll (Mark, 5 Nov 2026; the full account is in the battle log)
    long t0 = trayStart; int chainN = 1, chainK = 1;
    if (trayStart > 0 && trayFrom < n - 1 && n - 1 - trayFrom < TRAY_CHAIN) {   // several rolls in one step: each in turn
      int k = (int) Math.min(n - 1 - trayFrom, (Clock.now() - trayStart) / rollStepMs());
      from = trayFrom + k; t0 = trayStart + (long) k * rollStepMs();
      chainN = n - trayFrom; chainK = k + 1;
    }
    // a chain: one roll at a time (#144: the first frame stacked them all), the tray kept where the chain began so it
    // does not jump when battle back aims at the attacker
    // flags to answer (Mark, 20 Nov 2026, Flags and retreats lesson: "the dice have rolled and disappeared due to the
    // leader check"): the roll that brought the flags stays, with the Leader check after it, until they are answered
    // ... but not once a Leader check has been rolled (Mark, EPIC15 Friedland, 30 Nov 2026 [t9.4.223]: "displayed all dice
    // from prior combat roll when rolling a Leader Check - don't do that. Just display the new roll"): its dice alone
    Combat.Roll lastRoll = gm.rolls.get(n - 1);
    boolean lccLast = lastRoll.title != null && "roll.leaderCheck".equals(lastRoll.title.key);
    if (!film && !lccLast && chainN == 1 && dn != null && (dn.kind == Kind.IGNORE_FLAGS || dn.kind == Kind.RETREAT) && !dn.pieces.isEmpty())   // not in a film: no dice shown again
      for (int j = n - 1; j >= Math.max(0, Math.max(turnRollStart(gm), n - 3)); j--) {
        Combat.Roll r = gm.rolls.get(j);
        // ... only a roll that brought flags: a Retire and Reform (no flags to answer) lets the Leader check's roll
        // displace it (Wertingen playtest, 23 Nov 2026, [t5.4.170]: "LCC roll should displace any previous dice")
        if (r.targetId == dn.pieces.get(0) && CombatAnim.attackRoll(r)) { if (r.faces != null && r.faces.contains(Face.FLAG) && !(r.title != null && "roll.attacksRetire".equals(r.title.key))) from = j; break; }
      }
    List<Combat.Roll> show = chainN > 1 ? gm.rolls.subList(from, from + 1) : gm.rolls.subList(from, n);
    if (film) {   // a film never shows used dice again (Mark, 30 Nov 2026: "do not re-display used dice either - it is confusing to the viewer")
      int to = chainN > 1 ? from + 1 : n;
      if (filmShownFrom >= 0 && (filmShownFrom != from || filmShownTo != to)) for (int k = filmShownFrom; k < filmShownTo; k++) if (k < from || k >= to) filmUsed.add(k);
      filmShownFrom = from; filmShownTo = to;
      int k0 = from; while (k0 < to && filmUsed.contains(k0)) k0++;
      if (k0 >= to) return;
      if (k0 > from) { show = gm.rolls.subList(k0, to); from = k0; }
      filmShowing = true;
    }
    Combat.Roll first = chainN > 1 ? gm.rolls.get(trayFrom) : show.get(0);
    if (ViewOptions.on(Opt.DICE_ON_BOARD)) { paintBoardDice(g, show, from, t0); return; }
    Point2D at = new Point2D.Double(boardW() / 2, boardH() / 2);
    if (first.targetId > 0) { Piece t = gm.piece(first.targetId); if (t.hex != null) at = centre(t.hex); else if (first.at != null) at = centre(first.at); }   // eliminated by the roll: where it stood, not mid-board
    int dw = 46, maxN = 1; for (Combat.Roll r : show) maxN = Math.max(maxN, slots(r));
    // the tray grows so the dice stay readable on screen (Mark, 5 Nov 2026): at least ~40 px a die, up to 2.2 times its size
    double k = Math.max(1, Math.min(2.2, 40.0 / (dw * Math.max(scale, 1e-3))));
    double w0 = Math.max(380, maxN * (dw + 6) + 40), h = 0; for (Combat.Roll r : show) h = Math.max(h, boxH(r, dw));
    {   // wide enough for each roll's heading (up to half as wide again)
      FontMetrics fm = g.getFontMetrics(new Font("SansSerif", Font.BOLD, 13));
      for (Combat.Roll r : show) { String hd; try { hd = r.title != null ? I18n.r(gm, filmTitle(r.title)) : ""; } catch (RuntimeException e) { hd = ""; } w0 = Math.max(w0, Math.min(570, fm.stringWidth(hd) + 96)); }
    }
    for (Combat.Roll r : show) h = Math.max(h, boxH(r, dw) + rollExtra(r, w0));   // a heading or result that wraps makes the boxes taller
    double total0 = h * show.size() + 6 * (show.size() - 1);
    double w = w0 * k, total = total0 * k;
    // clear of every unit in or near the battle (Mark, 4 Nov 2026): the attacker, the target and the units next to
    // either; of the places around the battle, the one that covers fewest of them
    Object[] bat = gm.battleInProgress();
    Piece att = bat == null ? null : gm.piece((Integer) bat[0]);
    if (att == null && first.title != null && first.title.args.length > 0 && first.title.args[0] instanceof Msg.P) att = gm.piece(((Msg.P) first.title.args[0]).id);
    List<Point2D> involved = new ArrayList<>();
    Set<Hex> near = new HashSet<>();
    { Hex th = first.targetId <= 0 ? null : gm.piece(first.targetId).hex != null ? gm.piece(first.targetId).hex : first.at; if (th != null) { near.add(th); near.addAll(gm.board.neighbours(th)); } }
    if (att != null && att.hex != null) { near.add(att.hex); near.addAll(gm.board.neighbours(att.hex)); }
    for (Hex hx : near) if (gm.unitAt(hx) != null || gm.leaderAt(hx) != null) involved.add(centre(hx));
    double[][] spots = { { R, -total / 2 }, { -R - w, -total / 2 }, { -w / 2, -R * 1.2 - total }, { -w / 2, R * 1.2 },
        { R * 2.6, -total / 2 }, { -R * 2.6 - w, -total / 2 }, { -w / 2, -R * 2.8 - total }, { -w / 2, R * 2.8 },
        { R * 1.8, -R * 1.8 - total }, { -R * 1.8 - w, -R * 1.8 - total }, { R * 1.8, R * 1.8 }, { -R * 1.8 - w, R * 1.8 },
        { R * 4.2, -total / 2 }, { -R * 4.2 - w, -total / 2 }, { -w / 2, -R * 4.4 - total }, { -w / 2, R * 4.4 } };
    // the place: on screen whole, through a zoom too, and clear of every unit in or near the battle (Mark, 4 Nov 2026; and
    // 17 Dec 2026, Epic film: "if the dice tray is displayed, keep it fully on screen during zooms but never overlaying
    // the pieces/graphics involved in the action"). Both are judged where they are seen (a tilted board's units stand up
    // from their hexes): first a place that covers none of them and is all in view, else the fewest covered, moved into
    // view. A battle keeps its place while it still does both, so the tray does not hop as the camera moves.
    int battle = Math.max(gm.battleRollStart, turnRollStart(gm));
    if (battle != cwFrom) { cwFrom = battle; cwDX = cwDY = 0; traySpot = -1; }      // a new battle opens in its own place
    Rectangle2D view = trayView();
    List<Rectangle2D> standing = new ArrayList<>(); for (Point2D c : involved) standing.add(pieceOnScreen(c));
    double x = at.getX() + R, y = at.getY() - total / 2; double best = Double.MAX_VALUE; int bestK = -1;
    for (int pass = 0; pass < 2 && bestK < 0; pass++)
      for (int i = 0; i < spots.length; i++) {
        if (pass == 0 && i != traySpot) continue;   // the battle's place so far, first
        double[] sp = spots[i];
        double sx = Math.max(10, Math.min(at.getX() + sp[0], boardW() - w - 10)), sy = Math.max(10, Math.min(at.getY() + sp[1], boardH() - total - 10));
        Rectangle2D sr = trayOnScreen(sx, sy, w, total);
        int hit = 0; for (Rectangle2D pr : standing) if (sr.intersects(pr)) hit++;
        double out = outside(sr, view);
        double score = hit * 1e6 + out;
        if (pass == 0 && score > 0) break;   // no longer clear and in view: choose again
        if (score < best) { best = score; bestK = i; x = sx; y = sy; if (score == 0) break; }
      }
    traySpot = bestK;
    x = Math.max(-w + 60, Math.min(x + cwDX, boardW() - 60)); y = Math.max(0, Math.min(y + cwDY, boardH() - 30));
    if (cwDX == 0 && cwDY == 0) {   // still out of view somewhere: moved in, as it is seen
      Rectangle2D sr = trayOnScreen(x, y, w, total); double sk = Math.max(1e-6, sr.getWidth() / w);
      double dx = Math.max(0, view.getMinX() - sr.getMinX()) - Math.max(0, sr.getMaxX() - view.getMaxX());
      double dy = Math.max(0, view.getMinY() - sr.getMinY()) - Math.max(0, sr.getMaxY() - view.getMaxY());
      x += dx / sk; y += dy / sk;
    }
    cwRect = new Rectangle2D.Double(x, y, w, total); cwParts = null;   // the tray: all of it
    double y0 = y;
    trayK = k; trayAt = new Point2D.Double(x, y);
    Graphics2D gt = anchored(g, cwRect.getCenterX(), cwRect.getCenterY()); gt.translate(x, y); gt.scale(k, k); gt.translate(-x, -y);   // drawn at its own size, scaled; tilted, the tray stands as one (core v0.53.0)
    for (int b = 0; b < show.size(); b++) { paintRollBox(gt, show.get(b), x, y, w0, h, dw, t0 == 0 ? 0 : t0 + b * BOX_MS); y += h + 6; }
    // close box on the first title bar
    gt.setColor(new Color(255, 255, 255, 220)); gt.setStroke(new BasicStroke(2.2f));
    double cx = x + w0 - 15, cy = y0 + 15;
    gt.draw(new Line2D.Double(cx - 5, cy - 5, cx + 5, cy + 5)); gt.draw(new Line2D.Double(cx - 5, cy + 5, cx + 5, cy - 5));
    if (chainN > 1) {   // which roll of the chain this is ("2 / 4"), beside the close box
      String cs = chainK + " / " + chainN; gt.setFont(new Font("SansSerif", Font.BOLD, 12));
      gt.drawString(cs, (float) (cx - 16 - gt.getFontMetrics().stringWidth(cs)), (float) (cy + 4));
    }
    gt.dispose(); trayK = 1;
  }
  /**
   * Dice thrown onto the battlefield (#189, Mark, 10 Nov 2026), instead of the tray: the dice of the roll fly from the
   * unit that rolled them, tumble, bounce and settle beside the target with the rolled face up, true to size (18 mm on a
   * 54 mm hex, never under about 30 px on screen); then the scoring dice are ringed, a hit red and a flag yellow, and
   * the result is written under them. They stay until the next roll; a click clears them, a drag moves them.
   */
  double[][] lastDice; Set<Hex> lastKeep;
  /** The hexes in the combat of the rolls shown: each target's and each rolling unit's. */
  Set<Hex> combatHexes(Game gm, List<Combat.Roll> show) {
    Set<Hex> l = new HashSet<>();
    for (Combat.Roll r : show) {
      if (r.targetId > 0) { try { Piece t = gm.piece(r.targetId); if (t.hex != null) l.add(t.hex); else if (r.at != null) l.add(r.at); } catch (RuntimeException ignored) { } }
      if (r.title != null && r.title.args.length > 0 && r.title.args[0] instanceof Msg.P) { try { Piece pc = gm.piece(((Msg.P) r.title.args[0]).id); if (pc.hex != null) l.add(pc.hex); } catch (RuntimeException ignored) { } }
    }
    return l;
  }
  /** Where n dice land round c (rows of three, a little jumbled as thrown dice lie; the k-th die of the roll first),
   *  kept on the battlefield and on screen; the last entry is the group's centre after that. */
  double[][] diceAt(Point2D c, int n, int b, int from, int k0, ccue.ui.DiceLanding.Size ds) {   // core DiceLanding
    return ccue.ui.DiceLanding.group(c, n, b, from, k0, ds, R, boardW(), boardH(), visibleBoard(), cwDX, cwDY);
  }
  /** No die near the middle of a hex in the combat (a small overlap at its edge is fine), and no such hex with two. */
  boolean diceClear(Game gm, double[][] pos, Set<Hex> keep) { return ccue.ui.DiceLanding.clear(pos, centres(keep), R); }
  List<Point2D> centres(Collection<Hex> hs) { List<Point2D> l = new ArrayList<>(); for (Hex h : hs) l.add(centre(h)); return l; }
  void paintBoardDice(Graphics2D g, List<Combat.Roll> show, int from, long t0) {
    Game gm = g(); if (show.isEmpty()) return;
    // with rings shown the dice lie a little further apart, so a ring round one never runs under the next (Mark, 11 Nov 2026)
    boolean rings = ViewOptions.on(Opt.RING_DICE);
    ccue.ui.DiceLanding.Size ds = ccue.ui.DiceLanding.size(18 * UNITS_PER_MM, scale, rings);
    double dieU = ds.dieU, gap = ds.gap;
    double t = t0 == 0 ? 99 : (Clock.now() - t0) / 1000.0;
    Rectangle2D all = null; List<Rectangle2D> parts = new ArrayList<>();
    for (int b = 0; b < show.size(); b++) {
      Combat.Roll r = show.get(b);
      boolean lancers = r.reroll != null && r.kept != null && !r.reroll.isEmpty();
      List<Face> dice = new ArrayList<>(); List<Boolean> again = new ArrayList<>();
      if (lancers) { for (Face f : r.kept) { dice.add(f); again.add(false); } for (Face f : r.reroll) { dice.add(f); again.add(true); } }
      else for (Face f : r.faces) { dice.add(f); again.add(false); }
      // beside the target: the neighbouring hex with fewest pieces, away from the unit that rolled
      Hex th = r.targetId > 0 ? (gm.piece(r.targetId).hex != null ? gm.piece(r.targetId).hex : r.at) : null;
      Point2D src = null; Hex srcHex = null;
      if (r.title != null && r.title.args.length > 0 && r.title.args[0] instanceof Msg.P) { try { Piece pc = gm.piece(((Msg.P) r.title.args[0]).id); if (pc.hex != null) { src = centre(pc.hex); srcHex = pc.hex; } } catch (RuntimeException ignored) { } }
      int n = dice.size(), per = Math.min(3, Math.max(1, n)), rows = (n + per - 1) / per;
      double rowW = per * dieU + (per - 1) * gap, rowH = ds.rowH;
      // the dice never leave the table (Mark, 11 Nov 2026): the landed group, its caption under it and the throw's
      // start are kept inside the battlefield, whatever the target's hex, the rolls stacked under it or a drag (core DiceLanding)
      // where they land (Mark, 30 Nov 2026, for the films: "make sure that the dice can't end up where they obscure a unit
      // that is in the combat ... not a die central on an attacking or target hex or multiple dice in the hex ... If it's
      // needed have the dice fall in two groups around the affected hexes"): the hexes next to the target or the unit
      // that rolled, best first, and the first where no die lies near the middle of a hex in the combat and no hex in the
      // combat has two dice; failing that, the dice in two groups on two such hexes
      Set<Hex> keep = combatHexes(gm, show);
      List<Point2D> cands = new ArrayList<>();
      if (th == null && src == null && r.section != null) {   // Élan and Rally in Epic: over the section the card was played in (t11.2.343)
        List<Hex> in = new ArrayList<>(); double sx = 0, sy = 0;
        for (Hex q : gm.board.allHexes()) { EnumSet<Board.Flank> fl = gm.board.flanks(q, r.side); if (fl.size() == 1 && fl.contains(r.section)) { in.add(q); Point2D qc = centre(q); sx += qc.getX(); sy += qc.getY(); } }
        if (!in.isEmpty()) {
          final Point2D mid = new Point2D.Double(sx / in.size(), sy / in.size());
          in.sort(Comparator.comparingDouble(q -> (gm.unitAt(q) != null ? 1000 : 0) + (gm.leaderAt(q) != null ? 400 : 0) + centre(q).distance(mid)));
          for (Hex q : in) cands.add(centre(q));
        }
      }
      if (th == null) { if (cands.isEmpty()) cands.add(src != null ? src : new Point2D.Double(boardW() / 2, boardH() / 2)); }
      else {
        Point2D tc = centre(th); List<Hex> near = new ArrayList<>(gm.board.neighbours(th));
        if (srcHex != null) for (Hex q : gm.board.neighbours(srcHex)) if (!near.contains(q)) near.add(q);
        final Point2D fsrc = src;
        java.util.function.ToDoubleFunction<Hex> score = nb -> ccue.ui.DiceLanding.score(keep.contains(nb), gm.unitAt(nb) != null, gm.leaderAt(nb) != null, gm.board.adjacent(nb, th), fsrc != null ? centre(nb).distance(fsrc) : 0);
        near.removeIf(q -> !gm.board.onBoard(q));
        near.sort(Comparator.comparingDouble(score));
        for (Hex q : near) cands.add(centre(q));
        if (cands.isEmpty()) cands.add(tc);
      }
      // ... and, of those, first where every die is in view (Mark, 17 Dec 2026, Epic film: "keep it fully on screen during
      // zooms but never overlaying the pieces/graphics involved in the action"); else in two groups (core DiceLanding)
      ccue.ui.DiceLanding.Landing ln = ccue.ui.DiceLanding.place(cands, n, b, from, ds, R, boardW(), boardH(), visibleBoard(), cwDX, cwDY, centres(keep), q -> diceInView(q, n, dieU));
      double[][] pos = ln.pos; Point2D land = ln.land; int split = ln.split;
      lastDice = pos; lastKeep = keep;   // (for the checks in harness/FilmDiceCheck)
      if (film) {   // the dice, their caption and the fight's hexes, kept clear of the film's captions
        for (int i = 0; i < n; i++) keepClear(g, new Rectangle2D.Double(pos[i][0] - dieU * 0.75, pos[i][1] - dieU * 0.75, dieU * 1.5, dieU * 1.5 + ds.capH));
        for (Hex q : keep) keepClear(g, hexOutline(q));
      }
      int rowsA = (Math.min(split, n) + per - 1) / per; int perA = Math.min(3, Math.max(1, Math.min(split, n)));
      double rowWA = perA * dieU + (perA - 1) * gap;
      double x0 = land.getX() - rowWA / 2 + dieU / 2, y0 = land.getY() - (rowsA - 1) * rowH / 2;
      rowW = rowWA; rows = rowsA;
      if (src == null) src = new Point2D.Double(land.getX() + R * 2, land.getY() - R);
      src = new Point2D.Double(Math.max(dieU, Math.min(boardW() - dieU, src.getX())), Math.max(dieU * 1.3, Math.min(boardH() - dieU, src.getY())));
      { Rectangle2D vb = visibleBoard(); double vx0 = vb.getX(), vy0 = vb.getY(), vx1 = vb.getMaxX(), vy1 = vb.getMaxY();   // thrown from where it is seen
        if (vx1 - vx0 > 2 * dieU && vy1 - vy0 > 2.3 * dieU) src = new Point2D.Double(Math.max(vx0 + dieU, Math.min(vx1 - dieU, src.getX())), Math.max(vy0 + dieU * 1.3, Math.min(vy1 - dieU, src.getY()))); }
      List<Dice3D.Throw> throwsL = new ArrayList<>(); double end = 0;
      for (int i = 0; i < n; i++) {
        double lx = pos[i][0], ly = pos[i][1];
        Dice3D.Throw d = new Dice3D.Throw(dice.get(i), src.getX(), src.getY(), lx, ly, (from + b) * 104729L + i, again.get(i) ? 1.0 : i * 0.06);
        throwsL.add(d); end = Math.max(end, d.end());
      }
      // the ones in the air last, so a die landing is not covered by one still flying
      List<Dice3D.Throw> order = new ArrayList<>(throwsL); order.sort(Comparator.comparingDouble(d -> d.landed(t) ? 0 : 1));
      Graphics2D gd = (Graphics2D) g.create();
      gd.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      boolean settled = t >= end + 0.15;
      // the dice that took effect ringed, a hit red and a flag yellow (Mark, 10 Nov 2026), as a display option, off by
      // default (Eylau playtest, 11 Nov 2026: "don't ring rolled dice or at least have an option that can be turned off");
      // only the dice that counted: no overkill, no flags on a unit the hits eliminated, flags unringed once ignored.
      // The ring lies on the table round the die's base, drawn before the dice so it never covers one (Mark, 11 Nov 2026:
      // "should trace at the base of the die as if on the board and not cover any dice")
      if (settled && rings) {
        int[] eff = DiceEffect.of(gm, from + b); int hitsLeft = eff[0], flagsLeft = eff[1];
        for (Dice3D.Throw d : throwsL) {
          boolean hit = r.hitFaces != null && r.hitFaces.contains(d.face), flag = !hit && d.face == Face.FLAG;
          if (hit) { if (hitsLeft <= 0) continue; hitsLeft--; }
          else if (flag) { if (flagsLeft <= 0) continue; flagsLeft--; }
          if (!hit && !flag) continue;
          ccue.ui.DiceLanding.ring(gd, d.lx, d.ly, dieU, hit);
        }
      }
      for (Dice3D.Throw d : order) Dice3D.paint(gd, d, t, dieU);
      // the dice that took effect ringed, a hit red and a flag yellow (Mark, 10 Nov 2026), as a display option, off by
      // default (Eylau playtest, 11 Nov 2026: "don't ring rolled dice or at least have an option that can be turned off");
      // only the dice that counted: no overkill, no flags on a unit the hits eliminated, flags unringed once ignored
      // the caption: who rolls while they fly, the result once they have settled
      String cap; try { cap = settled && r.result != null ? I18n.r(gm, r.result) : r.title != null ? I18n.r(gm, filmTitle(r.title)) : I18n.t("ui.board.trayTitle", I18n.side(gm, r.side)); } catch (RuntimeException e) { cap = ""; }
      Rectangle2D box = new Rectangle2D.Double(x0 - dieU * 0.9, y0 - dieU * 0.9, rowW + dieU * 0.8, (rows - 1) * rowH + dieU * 1.8);
      if (n == 0) { cap = I18n.t("ui.board.noDice") + (cap.isEmpty() ? "" : " — " + cap); }
      if (cap != null && !cap.isEmpty()) {
        // the caption never covers a unit in the fight (Mark, 2 Dec 2026: "the "French firing" label covers the target
        // unit here"): under the dice, else above them, else beside (core DiceLanding)
        List<Shape> fightHexes = new ArrayList<>(); for (Hex q : keep) fightHexes.add(hexPath(centre(q), R));
        Rectangle2D cr = ccue.ui.DiceLanding.caption(gd, cap, land.getX(), box, fightHexes, boardH(), sideColor(r.side), R, scale);
        parts.add(box.getBounds2D()); parts.add(cr.getBounds2D());
        box.add(cr);
        if (film) keepClear(g, cr);
      }
      if (cap == null || cap.isEmpty()) parts.add(box.getBounds2D());   // no caption: the dice alone
      gd.dispose();
      if (all == null) all = box; else all.add(box);
    }
    cwRect = all;   // a click clears them (until the next roll), a drag moves them, as the tray
    cwParts = parts;   // but only a roll's dice or its caption takes the press, never the board between them
  }
  /** The ring round a die at rest, on the table at its base (the die's footprint, seen at the board's slant, as its shadow):
   *  centred a little below the die's middle, wider than deep; it shows round the die's sides and in front of it, and
   *  reaches no more than 0.86 of an edge across or 0.8 down from the die's centre (the dice lie 1.62 apart, rows 1.6). */
  static Ellipse2D baseRing(double lx, double ly, double dieU) { return ccue.ui.DiceLanding.baseRing(lx, ly, dieU); }
  /** Die places across the tray: the dice (Lancers: the first throw; the re-roll is a second row under the flags). */
  static int slots(Combat.Roll r) { return r.reroll != null && r.kept != null && !r.reroll.isEmpty() ? r.kept.size() + r.reroll.size() : r.faces.size(); }
  /** A roll's box height: one row of dice, two for a re-roll. */
  static final Font ROLL_FONT = new Font("SansSerif", Font.BOLD, 13);
  String rollHead(Combat.Roll r) {
    String head; try { head = r.title != null ? I18n.r(g(), r.title) : null; } catch (RuntimeException e) { head = null; }
    return head == null || head.isEmpty() ? I18n.t("ui.board.trayTitle", I18n.side(g(), r.side)) : head;
  }
  String rollResult(Combat.Roll r) { try { return r.result == null ? "" : I18n.r(g(), r.result); } catch (RuntimeException e) { return ""; } }
  /** The lines a roll box's heading and result take, wrapped and never cut (core "Wrap, never truncate"). */
  int[] rollLines(Combat.Roll r, double w) {
    FontMetrics fm = getFontMetrics(ROLL_FONT);
    return new int[] { TextFit.count(fm, rollHead(r), (int) (w - 84)), TextFit.count(fm, rollResult(r), (int) (w - 30)) };
  }
  double rollExtra(Combat.Roll r, double w) { int[] n = rollLines(r, w); return (n[0] - 1 + Math.max(0, n[1] - 1)) * getFontMetrics(ROLL_FONT).getHeight(); }
  static double boxH(Combat.Roll r, int dw) { return 136 + (r.reroll != null && r.kept != null && !r.reroll.isEmpty() ? dw + 12 : 0); }
  /** The tray's scale while it is painted, and its corner: dice tumbling in from a unit are placed in its own coordinates. */
  double trayK = 1; Point2D trayAt;
  /** The battle's place for the dice tray (an index into its places), kept while it stays clear and in view. */
  int traySpot = -1;
  /** A film's battlefield bigger than its frame: the part of this canvas the frame shows (pixels); null: all of it. */
  public Rectangle2D filmView;
  /** Where the dice tray may stand on screen: what is shown of this canvas, less a margin. */
  Rectangle2D trayView() {
    Rectangle2D v = filmView != null ? filmView : new Rectangle2D.Double(0, 0, getWidth(), getHeight());
    return new Rectangle2D.Double(v.getX() + 8, v.getY() + 8, v.getWidth() - 16, v.getHeight() - 16);
  }
  /** The dice tray at board units (x, y, w, h) as it is seen: drawn upright about its centre (see anchored). */
  Rectangle2D trayOnScreen(double x, double y, double w, double h) {
    Point2D c = new Point2D.Double(x + w / 2, y + h / 2), sc = toScreen(c.getX(), c.getY()); double k = scaleAt(c);
    return new Rectangle2D.Double(sc.getX() - w * k / 2, sc.getY() - h * k / 2, w * k, h * k);
  }
  /** A unit at board point c as it is seen: its blocks (about half a hex each way), standing up from the hex when tilted. */
  Rectangle2D pieceOnScreen(Point2D c) {
    Point2D sc = toScreen(c.getX(), c.getY()); double k = scaleAt(c), up = tilting() ? R * 1.6 : R * 0.55;
    return new Rectangle2D.Double(sc.getX() - R * 0.6 * k, sc.getY() - up * k, R * 1.2 * k, (up + R * 0.55) * k);
  }
  /** Are the first n dice of q (board units, dieU across) all in the part of the battlefield seen? */
  boolean diceInView(double[][] q, int n, double dieU) {
    Rectangle2D v = trayView();
    for (int i = 0; i < n; i++) { Point2D c = new Point2D.Double(q[i][0], q[i][1]), sc = toScreen(c.getX(), c.getY()); double r = dieU * scaleAt(c) * 0.75;
      if (sc.getX() - r < v.getMinX() || sc.getX() + r > v.getMaxX() || sc.getY() - r < v.getMinY() || sc.getY() + r > v.getMaxY()) return false; }
    return true;
  }
  /** How far rectangle r reaches outside v (pixels, summed over its sides). */
  static double outside(Rectangle2D r, Rectangle2D v) {
    return Math.max(0, v.getMinX() - r.getMinX()) + Math.max(0, r.getMaxX() - v.getMaxX()) + Math.max(0, v.getMinY() - r.getMinY()) + Math.max(0, r.getMaxY() - v.getMaxY());
  }
  void paintRollBox(Graphics2D g, Combat.Roll r, double x, double y, double w, double h, int dw, long start) {
    RoundRectangle2D box = new RoundRectangle2D.Double(x, y, w, h, 16, 16);
    g.setColor(new Color(0, 0, 0, 90)); g.fill(new RoundRectangle2D.Double(x + 5, y + 6, w, h, 16, 16));
    g.setColor(new Color(0xf6f0dc)); g.fill(box);
    Color sc = forText(sideColor(r.side));
    int[] nl = rollLines(r, w); int lh = getFontMetrics(ROLL_FONT).getHeight(), top = (nl[0] - 1) * lh;
    g.setColor(sc); g.fill(new RoundRectangle2D.Double(x, y, w, 30 + top, 16, 16)); g.fill(new Rectangle2D.Double(x, y + 15, w, 15 + top));
    g.setColor(new Color(0x8c7a52)); g.setStroke(new BasicStroke(2f)); g.draw(box);
    g.setColor(Color.WHITE); g.setFont(ROLL_FONT);
    // what this roll is ("Line Infantry battles back", #144: chained rolls told apart), else "British roll"; the side's
    // colour is the bar; room kept for the chain counter and the close box; a long one wraps and the bar grows
    TextFit.draw(g, rollHead(r), x + 12, y + 20, w - 84, -1);
    // Lancers (Mark, 5 Nov 2026, #21): the first throw on the top row, the flags that are thrown again dimmed and marked;
    // under them, on a second row, the dice of the re-roll, landing after the first throw has settled
    boolean lancers = r.reroll != null && r.kept != null && !r.reroll.isEmpty();
    // the tray: green baize in a wooden rim (two rows of dice for a re-roll)
    double tx = x + 10, ty = y + 36 + top, tw = w - 20, th = dw + 18 + (lancers ? dw + 12 : 0);
    g.setColor(new Color(0x6b4a26)); g.fill(new RoundRectangle2D.Double(tx - 3, ty - 3, tw + 6, th + 6, 12, 12));
    g.setPaint(new GradientPaint((float) tx, (float) ty, new Color(0x1f5a32), (float) tx, (float) (ty + th), new Color(0x2e7444)));
    g.fill(new RoundRectangle2D.Double(tx, ty, tw, th, 9, 9));
    g.setColor(new Color(0, 0, 0, 60)); g.setStroke(new BasicStroke(3f)); g.draw(new RoundRectangle2D.Double(tx + 1.5, ty + 1.5, tw - 3, th - 3, 8, 8));
    List<Face> dice = new ArrayList<>(); List<Boolean> again = new ArrayList<>(); List<Integer> row = new ArrayList<>(); List<Double> xs = new ArrayList<>();
    double dx = tx + 9;
    if (lancers) {
      for (Face f : r.kept) { dice.add(f); again.add(false); row.add(0); xs.add(dx); dx += dw + 6; }
      double flagX = dx;
      for (int i = 0; i < r.reroll.size(); i++) { dice.add(Face.FLAG); again.add(false); row.add(-1); xs.add(dx); dx += dw + 6; }   // the flags thrown again
      for (int i = 0; i < r.reroll.size(); i++) { dice.add(r.reroll.get(i)); again.add(true); row.add(1); xs.add(flagX + i * (dw + 6)); }
    } else for (Face f : r.faces) { dice.add(f); again.add(false); row.add(0); xs.add(dx); dx += dw + 6; }
    // where the dice come from: the unit that rolled them
    Point2D src = null;
    if (r.title != null && r.title.args.length > 0 && r.title.args[0] instanceof Msg.P) { try { Piece pc = g().piece(((Msg.P) r.title.args[0]).id); if (pc.hex != null) { src = centre(pc.hex); if (trayK != 1 && trayAt != null) src = new Point2D.Double(trayAt.getX() + (src.getX() - trayAt.getX()) / trayK, trayAt.getY() + (src.getY() - trayAt.getY()) / trayK); } } catch (RuntimeException ignored) { } }
    long now = Clock.now(); boolean allDown = true; int k = 0, firstN = 0; for (int rw : row) if (rw <= 0) firstN++;
    if (lancers) {   // the second row's label, under the dice that stood
      double ly = ty + 9 + dw + 12 + dw / 2.0 + 4;
      g.setColor(new Color(255, 255, 255, 210)); g.setFont(new Font("SansSerif", Font.BOLD, 11));
      String lab = I18n.t("ui.board.reroll");
      double lx = r.kept.isEmpty() ? tx + 9 : tx + 9 + (r.kept.size() * (dw + 6) - 6) / 2.0;
      if (r.kept.isEmpty()) g.drawString(lab, (float) lx, (float) (ly - dw / 2.0 - 6)); else drawCentred(g, lab, lx, ly, 0);
    }
    for (int i = 0; i < dice.size(); i++) {
      double sx = xs.get(i), sy = ty + 9 + (row.get(i) == 1 ? dw + 12 : 0);
      long d0 = start == 0 ? 0 : start + (again.get(i) ? REROLL_MS + firstN * DIE_GAP_MS : 0) + (k++) * DIE_GAP_MS;
      double t = start == 0 ? 1 : (now - d0) / (double) TUMBLE_MS;
      if (t >= 1) {
        drawDie(g, dice.get(i), sx, sy, dw, 0);
        if (row.get(i) == -1) {   // a flag thrown again: dimmed, with a small turning arrow
          g.setColor(new Color(20, 40, 25, 95)); g.fill(new RoundRectangle2D.Double(sx, sy, dw, dw, 8, 8));
          g.setColor(new Color(255, 230, 150)); g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
          double cx = sx + dw / 2.0, cy = sy + dw / 2.0, rr = dw * 0.24;
          g.draw(new Arc2D.Double(cx - rr, cy - rr, 2 * rr, 2 * rr, 60, 280, Arc2D.OPEN));
          double ax = cx + rr * Math.cos(Math.toRadians(60)), ay = cy - rr * Math.sin(Math.toRadians(60));
          g.draw(new Line2D.Double(ax, ay, ax + 6, ay - 1)); g.draw(new Line2D.Double(ax, ay, ax + 1, ay - 6));
        }
      } else if (t > 0) {
        allDown = false;
        double e = 1 - Math.pow(1 - t, 3);   // fast, then settling
        double fx = src != null ? src.getX() : sx + 120, fy = src != null ? src.getY() : sy - 60;
        double cx = fx + (sx - fx) * e, cy = fy + (sy - fy) * e - Math.sin(Math.PI * Math.min(1, t * 1.1)) * 50;
        Face shown = t < 0.8 ? Face.DIE[(int) (t * 14 + i * 3) % 6] : dice.get(i);   // tumbling faces, then the real one
        drawDie(g, shown, cx, cy, dw * (1.15 - 0.15 * e), (1 - e) * Math.PI * 3 * (i % 2 == 0 ? 1 : -1));
      } else allDown = false;
    }
    if (dice.isEmpty()) { g.setColor(new Color(235, 235, 220)); g.setFont(new Font("SansSerif", Font.ITALIC, 13)); g.drawString(I18n.t("ui.board.noDice"), (float) tx + 12, (float) (ty + th / 2 + 5)); }
    if (allDown) { g.setColor(new Color(0x3a2a10)); g.setFont(ROLL_FONT); TextFit.draw(g, rollResult(r), x + 15, y + h - 14 - Math.max(0, nl[1] - 1) * lh, w - 30, -1); }
  }
  void drawDie(Graphics2D g, Face f, double x, double y, double size, double angle) {
    BufferedImage im = Art.get("die_" + f.name() + ".png");
    java.awt.geom.AffineTransform at = g.getTransform();
    g.translate(x + size / 2, y + size / 2); if (angle != 0) g.rotate(angle);
    g.setColor(new Color(0, 0, 0, 70)); g.fill(new RoundRectangle2D.Double(-size / 2 + 3, -size / 2 + 4, size, size, 8, 8));
    if (im != null) g.drawImage(im, (int) (-size / 2), (int) (-size / 2), (int) size, (int) size, null);
    else { g.setColor(Color.GRAY); g.fill(new Rectangle2D.Double(-size / 2, -size / 2, size, size)); }
    g.setTransform(at);
  }

  /** A name's centre moved in from the battlefield's edge so it is never cut off (Mark, 4 Nov 2026: GB01). */
  double inside(Graphics2D g, String s, double x) {
    double half = g.getFontMetrics().stringWidth(s) / 2.0 + 4, lo = R * 0.15 + half, hi = boardW() - R * 0.15 - half;
    return hi < lo ? x : Math.max(lo, Math.min(hi, x));
  }
  static void drawCentred(Graphics2D g, String s, double x, double y, int halo) {
    FontMetrics fm = g.getFontMetrics(); float sx = (float) (x - fm.stringWidth(s) / 2.0);
    Color c0 = g.getColor();
    if (halo > 0) {
      g.setColor(new Color(255, 255, 240, 210));
      for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) g.drawString(s, sx + dx * 1.6f, (float) y + dy * 1.6f);
    }
    g.setColor(c0);
    g.drawString(s, sx, (float) y);
  }

  // ---------------------------------------------------------------- tooltips

  void updateTip() { /* hover information is shown by showHover() */ }

  // ---------------------------------------------------------------- player aids (click the unit's strip / strength badge)

  /** A click on a unit's strip (the lower part of the hex, where the strength badge sits) toggles its player aid. */
  boolean toggleAidAt(Point pt) {
    Game gm = g(); if (gm == null) return false;
    for (Piece u : gm.pieces()) {
      if (u.gone || u.isLeader() || u.hex == null) continue;
      Point2D p = centre(u.hex), bq = toBoardUpright(pt.x, pt.y, p); double x = bq.getX(), y = bq.getY();
      double sy = flipped ? -1 : 1;
      if (Math.abs(x - (p.getX() - R * 0.62)) < 15 && Math.abs(y - (p.getY() + R * 0.55)) < 15) { if (!aids.remove(u.id)) aids.add(u.id); repaint(); return true; }
    }
    return false;
  }

  void paintAids(Graphics2D g) {
    Game gm = g();
    aidRects.clear();
    for (Iterator<Integer> it = aids.iterator(); it.hasNext();) {
      Piece u = gm.piece(it.next());
      if (u.gone || u.hex == null) { it.remove(); aidOff.remove(u.id); continue; }
      JLabel lab = new JLabel(aidHtml(gm, u));
      lab.setOpaque(true); lab.setBackground(new Color(0xf6f0dc));
      lab.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(sideColor(u.side), 3), BorderFactory.createEmptyBorder(2, 4, 2, 4)));
      BufferedImage sticker = Art.get("label_" + artName(u) + ".png");
      Dimension d = lab.getPreferredSize();
      int iw = sticker == null ? 0 : 58;
      // a Conscript unit's counter under its sticker, at its size against it (16 mm across; see Magnifier.conscriptCounter),
      // the two centred together in the sticker's column (Mark, 11 Nov 2026: "below the block label ... centre the two")
      BufferedImage cons = sticker != null && hasMarker(u) ? markerArt(u) : null;
      int cd = cons == null ? 0 : (int) Math.round(52 * counterMm(u) / (u.type.arm == Arm.INFANTRY ? 16 : u.type.arm == Arm.CAVALRY ? 20 : 26));
      int sth = sticker == null ? 0 : 52 * sticker.getHeight() / sticker.getWidth();
      Point2D bp = centre(u.hex);
      Point2D p = toScreen(bp.getX(), bp.getY());
      double rr = R * scale;
      double w = d.width + iw, h = Math.max(d.height, sticker == null ? 0 : 58);
      // the gap between sticker and counter: as much as 10 px, less (down to 3) before the aid grows taller
      int cgap = cons == null ? 0 : (int) Math.max(3, Math.min(10, h - 6 - sth - cd));
      if (cons != null) h = Math.max(h, sth + cgap + cd + 6);
      double x = p.getX() + rr * 0.9, y = p.getY() - h / 2;
      if (x + w > getWidth() - 4) x = p.getX() - rr * 0.9 - w;
      Point2D off = aidOff.get(u.id);
      if (off != null) { x += off.getX(); y += off.getY(); }
      x = Math.max(-w + 40, Math.min(x, getWidth() - 40));   // dragged: a part always stays in reach
      y = Math.max(off == null ? 4 : -h + 20, Math.min(y, getHeight() - (off == null ? h + 4 : 20)));
      aidRects.put(u.id, new Rectangle2D.Double(x, y, w, h));
      g.setColor(new Color(0, 0, 0, 80)); g.fill(new Rectangle2D.Double(x + 4, y + 5, w, h));
      g.setColor(new Color(0xf6f0dc)); g.fill(new Rectangle2D.Double(x, y, w, h));
      if (sticker != null && cons == null) g.drawImage(sticker, (int) x + 3, (int) (y + (h - 52) / 2), 52, sth, null);
      if (cons != null) {
        int top = (int) Math.round(y + (h - (sth + cgap + cd)) / 2);
        g.drawImage(sticker, (int) x + 3, top, 52, sth, null);
        Object oi = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(cons, (int) x + 3 + (52 - cd) / 2, top + sth + cgap, cd, cd, null);
        if (oi != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, oi);
      }
      lab.setSize(d);
      Graphics2D lg = (Graphics2D) g.create((int) (x + iw), (int) y, d.width, d.height);
      lab.paint(lg); lg.dispose();
    }
  }

  /** The unit's National Unit Reference row, plus its current state, attached Leader and card effects. */
  static String aidHtml(Game gm, Piece u) {
    List<String> state = new ArrayList<>();
    if (u.ordered) state.add(I18n.t("ui.board.aid.ordered") + orderedBy(gm, u) + (u.march ? I18n.t("ui.board.stateMarch") : "") + (u.moved > 0 ? I18n.t("ui.board.stateMoved", u.moved) : "") + (u.battled ? I18n.t("ui.board.stateBattled") : u.noBattle || u.shortSupplied ? I18n.t("ui.board.stateMayNotBattle") : ""));
    if (gm.isSpent(u)) state.add(I18n.t("ui.board.aid.finished"));
    Card c = gm.effectiveCard();
    if (u.ordered && c != null && !c.section) state.add(I18n.t("ui.board.aid.cardInEffect", I18n.card(c)));
    StringBuilder sb = new StringBuilder("<html>").append(MiniAid.unit(gm, u));
    sb.append("<br><font size=2>").append(String.join(" · ", state)).append(state.isEmpty() ? "" : " &nbsp;").append(I18n.t("ui.board.aid.closeHint")).append("</font></html>");
    return sb.toString();
  }

  /** " by the Left Corps Commander": the general whose card ordered the piece, in team play (Mark, 22 Nov 2026); "" otherwise. */
  static String orderedBy(Game gm, Piece p) {
    String by = gm.orderedBy(p);
    return by == null ? "" : I18n.t("ui.board.hover.orderedBy", I18n.t("seat." + by));
  }
  /** Leaders without a proper name (e.g. "French Leader") are not labelled on the battlefield. */
  static boolean genericLeader(Piece l) { return l.name == null || l.name.equals("Leader") || l.name.endsWith(" Leader"); }

  String hoverHtml(Hex at) { return hoverHtml(at, true); }
  /** squares: the blocks as text (false: drawn beside the unit label). */
  String hoverHtml(Hex at, boolean squares) {
    Game gm = g();
    StringBuilder sb = new StringBuilder("<html>");
    boolean full = ViewOptions.on(Opt.ACCESSIBLE_TEXT);
    // the place's name only when it has one (the terrain band below names the tile): "Goldbach" over a stream of it,
    // "Telnitz" over the town; nothing over unnamed ground (Mark, 4 Nov 2026)
    String lbl = gm.board.label(at), feat = lbl != null && !lbl.isEmpty() ? lbl : gm.board.feature(at);
    String place = full ? I18n.describe(gm, at) : feat == null ? null
        : lbl != null && (lbl.startsWith("British Objective") || lbl.startsWith("French Objective")) ? I18n.place(gm, at) : I18n.text().scenarioText(gm, "label." + at, feat);
    // the name stays off the top when it is printed under the terrain tile (Mark, 4 Nov 2026)
    boolean head = place != null && !place.isEmpty() && (full || hoverTile(at) == null || hoverPlace(at) == null)
        && (full || Game.alphaRules || gm.scenario.ruleNamed(at, lbl) == null);   // a name the special rule gives heads the terrain band instead (core TerrainByRule)
    if (head) sb.append("<b>").append(Character.toUpperCase(place.charAt(0))).append(place.substring(1)).append("</b>");
    if (full && gm.board.flanks(at, Side.BOTTOM).size() > 1) sb.append("<br>").append(I18n.t("ui.board.hover.boundary"));
    Piece u = gm.unitAt(at), l = gm.leaderAt(at);
    if (u != null) {
      sb.append(MiniAid.unit(gm, shown(u), squares));   // its strength as the board shows it
      if (u.ordered) sb.append("<br><font size=2>").append(I18n.t(staysOrdered(gm, u) ? "ui.board.hover.orderedStays" : "ui.board.hover.ordered")).append(orderedBy(gm, u)).append(u.march ? I18n.t("ui.board.stateMarch") : "").append(u.moved > 0 ? I18n.t("ui.board.stateMoved", u.moved) : "").append(u.battled ? I18n.t("ui.board.stateBattled") : "").append(u.noBattle || u.shortSupplied ? I18n.t("ui.board.stateMayNotBattle") : "").append("</font>");
      sb.append(orderHint(gm, u));
    } else if (l != null) sb.append("<br>").append(I18n.t("ui.board.hover.leaderAlone", I18n.piece(gm, l))).append(l.ordered ? I18n.t("ui.board.hover.leaderOrdered") + orderedBy(gm, l) : "");
    if (l != null) sb.append(orderHint(gm, l));
    // the Tactician card(s) the unit or Leader has had this turn: no other card of that side may go on it (#177); a
    // unit's own card in effect is already in its notes (MiniAid)
    for (Piece x : new Piece[] { u, l }) {
      if (x == null || gm.tacticiansOn(x).isEmpty()) continue;
      List<String> names = new ArrayList<>(); for (Tactician t : gm.tacticiansOn(x)) if (!(x == u && t == u.tac)) names.add(I18n.text().tactician(t));
      if (names.isEmpty()) continue;
      sb.append("<br><font size=2 color='#7a5a10'>").append(I18n.t("ui.board.hover.tacOn", u != null && l != null && x == l ? I18n.piece(gm, l) + ": " + String.join(", ", names) : String.join(", ", names))).append("</font>");
    }
    boolean plain = gm.board.tile(at) == Terrain.CLEAR && !gm.board.hasFieldWorks(at);   // open ground: no "Clear" band
    if (!plain) sb.append(head || u != null || l != null ? "<hr>" : "").append(MiniAid.terrain(gm, at));
    Decision d = gm.decision();
    if (d != null && d.kind == Kind.COMBAT && selected != null) {
      Piece a = gm.piece(selected);
      if (Combat.targets(gm, a).contains(at) && !GamePanel.noCounts()) { List<Object> why = new ArrayList<>(); int n = Combat.previewDice(gm, a, at, why); sb.append("<br><font color='#aa1111'><b>").append(I18n.t("ui.dice", n)).append("</b> (").append(I18n.r(gm, Msg.of("list", Msg.join(why)))).append(")</font>"); }
      else if (Combat.targets(gm, a).contains(at) && ViewOptions.on(Opt.DICE_PREVIEW)) sb.append(countHidden());
    } else {   // the attack set up: its dice stay on the target until the combat is over (#169)
      Object[] bd = battleDice(gm);
      if (bd != null && at.equals(bd[0]) && (!GamePanel.noCounts() || Boolean.TRUE.equals(bd[3]))) sb.append("<br><font color='#aa1111'><b>").append(I18n.t("ui.dice", (Integer) bd[1])).append("</b>").append(bd[2] == null ? "" : " (" + bd[2] + ")").append("</font>");
      else if (bd != null && at.equals(bd[0]) && ViewOptions.on(Opt.DICE_PREVIEW)) sb.append(countHidden());
    }
    return sb.append("</html>").toString();
  }

  /** The battle in progress, as last read: "attacker@target", its dice and their itemised reasons (null: none known). */
  String battleKey; int battleN; String battleWhy;
  /**
   * The dice of the battle in progress (#169: they vanished from the target's hover card once the attack was set up),
   * as {target hex, dice, reasons or null}, or null when no battle is in progress. Until the attacker rolls, the count is
   * worked out as when the attack was chosen (so a card played as the attack is declared shows); once the dice are
   * thrown, it is the number actually thrown (Battlefield Smoke, a Grand Battery's partners), with the reasons last read
   * while they still added up.
   */
  Object[] battleDice(Game gm) {
    Object[] bp = gm.battleInProgress();
    if (bp == null) { battleKey = null; return null; }
    int att = (Integer) bp[0]; Hex target = (Hex) bp[1]; Piece a = gm.piece(att);
    String key = att + "@" + target;
    if (!key.equals(battleKey)) { battleKey = key; battleN = -1; battleWhy = null; }
    Combat.Roll thrown = null;   // the attacker's own roll at this target, since the battle was declared
    for (int i = Math.max(0, gm.battleRollStart); i < gm.rolls.size(); i++) {
      Combat.Roll r = gm.rolls.get(i);
      if (a != null && r.side == a.side && target.equals(r.at) && r.targetId > 0 && r.faces != null) { thrown = r; break; }
    }
    if (thrown == null && a != null && !a.gone && a.hex != null) {
      List<Object> why = new ArrayList<>();
      try { int all = Combat.battleDiceNow(gm, why); battleN = all >= 0 ? all : Combat.previewDice(gm, a, target, why); battleWhy = why.isEmpty() ? null : I18n.r(gm, Msg.of("list", Msg.join(why))); }
      catch (RuntimeException e) { /* the position is changing under the battle: keep the last count */ }
    }
    if (thrown != null) {
      int n = thrown.faces.size();
      if (n != battleN) battleWhy = null;   // the reasons no longer add up to the dice thrown
      battleN = n;
    }
    return battleN < 0 ? null : new Object[] { target, battleN, battleWhy, thrown != null };
  }

  /** The unit's name without the word "unit" (a named Leader is just the name; an unnamed one "French Leader"); a French
   *  Conscript unit is named so, "French Line Infantry (Conscripts)", in every scenario, whether or not its counter is
   *  shown on the board (Mark, 11 Nov 2026: "mouseover should always name the unit (Conscripts)"). */
  static String summaryName(Game gm, Piece u) {
    String n = plainSummaryName(gm, u);
    if (trained(u) && !u.isLeader()) return I18n.t("ui.board.hover.trained", n);   // NC01, NC02: the Spanish trained troops
    return u.conscript && !u.isLeader() ? I18n.t("ui.board.hover.conscripts", n) : n;
  }
  private static String plainSummaryName(Game gm, Piece u) {
    String n = I18n.piece(gm, u), pat = I18n.t("ui.board.hover.unitWord");
    if (u.isLeader() || pat == null || pat.isEmpty() || pat.equals("ui.board.hover.unitWord")) return n;
    try { String t = n.replaceAll(pat, "").trim(); return t.isEmpty() ? n : Character.toUpperCase(t.charAt(0)) + t.substring(1); } catch (RuntimeException e) { return n; }
  }
  boolean onObjIcon;
  /** The group-marked objective whose own marker is pointed at (with onObjIcon), or null. */
  Scenario.Objective hoverGroup;
  /**
   * Objective locations: the shown objective hexes split into groups of touching hexes that belong to the same objective
   * (a town of three hexes is one location; the hexes of a majority spread over the field are several).
   */
  List<Set<Hex>> objectiveLocations(Game gm) {
    if (gm == locGame && locs != null && locFlip == flipped) return locs;
    Set<Hex> shown = new HashSet<>(); for (List<Hex> l : gm.scenario.turnStartObjectives.values()) shown.addAll(l);
    List<Set<Hex>> out = new ArrayList<>(); Set<Hex> placed = new HashSet<>();
    for (Scenario.Objective o : gm.scenario.objectives) {
      if (gm.groupMarked(o)) continue;   // shown by its own marker (paintGroupMarks), not as a location of the hexes
      Set<Hex> pool = new LinkedHashSet<>(o.hexes); pool.retainAll(shown); pool.removeAll(placed);
      while (!pool.isEmpty()) {
        Hex s0 = pool.iterator().next(); Set<Hex> comp = new LinkedHashSet<>(); Deque<Hex> q = new ArrayDeque<>(); q.add(s0); comp.add(s0);
        boolean each = "each".equals(o.kind) || "eachclear".equals(o.kind);   // each hex is a place of its own
        while (!q.isEmpty() && !each) { Hex x = q.poll(); for (Hex n : gm.board.neighbours(x)) if (pool.contains(n) && comp.add(n)) q.add(n); }
        pool.removeAll(comp); placed.addAll(comp); out.add(comp);
      }
    }
    for (Hex h : shown) if (!placed.contains(h)) out.add(new LinkedHashSet<>(Collections.singleton(h)));
    locGame = gm; locs = out; locFlip = flipped;
    return out;
  }
  private Game locGame; private List<Set<Hex>> locs; private boolean locFlip;
  /** The hex of a location that carries its banner markers: the top-left one as seen. */
  Hex anchorOf(Set<Hex> loc) {
    Hex best = null; Point2D bp = null;
    for (Hex h : loc) { Point2D p = centre(h); if (best == null || p.getY() < bp.getY() - 1 || (Math.abs(p.getY() - bp.getY()) <= 1 && p.getX() < bp.getX())) { best = h; bp = p; } }
    return best;
  }
  /** Is this hex the one that carries its location's markers? */
  boolean isAnchor(Game gm, Hex h) {
    for (Set<Hex> loc : objectiveLocations(gm)) if (loc.contains(h)) return anchorOf(loc).equals(h);
    return true;
  }
  /** The outer edge of a group of hexes (edges shared by two of its hexes are left out). */
  Path2D outline(Set<Hex> loc, double rr) {
    Path2D path = new Path2D.Double();
    for (Hex h : loc) {
      Point2D c = centre(h);
      for (Hex n : g().board.neighbours(h)) {
        if (loc.contains(n)) continue;
        Point2D cn = centre(n);
        double ang = Math.toDegrees(Math.atan2(cn.getY() - c.getY(), cn.getX() - c.getX()));
        int i = (int) Math.round(Math.floorMod((long) Math.round(ang), 360) / 60.0) % 6;   // edge i lies between corners i and i+1
        double a0 = Math.toRadians(60 * i - 30), a1 = Math.toRadians(60 * i + 30);
        path.moveTo(c.getX() + rr * Math.cos(a0), c.getY() + rr * Math.sin(a0)); path.lineTo(c.getX() + rr * Math.cos(a1), c.getY() + rr * Math.sin(a1));
      }
    }
    return path;
  }
  /** Every hex of the objectives this hex is part of (a majority or group lights up whole when one marker is pointed at). */
  List<Hex> objectiveGroup(Game gm, Hex h) {
    if (hoverGroup != null && h != null && h.equals(hover)) return new ArrayList<>(hoverGroup.hexes);   // a group's own marker: that group
    List<Hex> l = new ArrayList<>();
    for (Scenario.Objective o : gm.scenario.objectives) if (o.hexes.contains(h)) for (Hex x : o.hexes) if (!l.contains(x)) l.add(x);
    return l;
  }
  /** Board-space rectangle of the small objective banner in a hex. */
  Rectangle2D objIconRect(Point2D p) { return new Rectangle2D.Double(p.getX() - 18, p.getY() + R * 0.42, 24, 22); }   // low in the middle, under the unit and above the name (Mark, 4 Nov 2026)
  static Side objectiveSide(Game gm, Hex h) {
    for (Map.Entry<Side, List<Hex>> e : gm.scenario.turnStartObjectives.entrySet()) if (e.getValue().contains(h)) return e.getKey();
    return null;
  }
  /** A banner greyed and faded: a side that does not hold the objective now. */
  static final Map<BufferedImage, BufferedImage> GREY = new java.util.WeakHashMap<>();
  static BufferedImage greyed(BufferedImage im) {
    return GREY.computeIfAbsent(im, x -> {
      BufferedImage argb = new BufferedImage(x.getWidth(), x.getHeight(), BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = argb.createGraphics(); g.drawImage(x, 0, 0, null); g.dispose();
      for (int yy = 0; yy < argb.getHeight(); yy++) for (int xx = 0; xx < argb.getWidth(); xx++) {
        int c = argb.getRGB(xx, yy), a = c >>> 24, v = (((c >> 16) & 255) * 30 + ((c >> 8) & 255) * 59 + (c & 255) * 11) / 100;
        v = 70 + v * 130 / 255;   // grey, still readable on the light board
        argb.setRGB(xx, yy, ((a * 9 / 10) << 24) | (v << 16) | (v << 8) | v);
      }
      return argb;
    });
  }
  /** The Victory Banner of a side's army (its nation's flag). */
  public static BufferedImage vbImage(Game gm, Side s) {
    Nation n = s == null ? null : gm.scenario.sideNation.get(s);
    BufferedImage im = n == null ? null : Art.get("vb_" + n.name() + ".png");
    return im != null ? im : Art.get(n == Nation.FRENCH ? "vb_FRENCH.png" : "vb_ALLIES.png");
  }
  /** Sides that can gain an objective on this hex (both for shared objectives). */
  static List<Side> objectiveSides(Game gm, Hex h) {
    List<Side> l = new ArrayList<>();
    for (Map.Entry<Side, List<Hex>> e : gm.scenario.turnStartObjectives.entrySet()) {
      if (!e.getValue().contains(h) || l.contains(e.getKey())) continue;
      // a side whose only objective here is a group-marked one shows on that group's marker, not on the hex
      boolean own = false; for (Scenario.Objective o : gm.scenario.objectives) if (o.hexes.contains(h) && o.forSide(e.getKey()) && !gm.groupMarked(o)) own = true;
      if (own) l.add(e.getKey());
    }
    return l;
  }
  static Nation sideNation(Game gm, Side s) {
    for (Piece p : gm.pieces()) if (p.side == s && !p.isLeader()) return p.nation;
    return null;
  }
  boolean objectiveIconAt(Hex h, Point pt) {
    Game gm = g(); if (gm == null || !ViewOptions.on(Opt.PLACE_LABELS) || objectiveSides(gm, h).isEmpty() || !isAnchor(gm, h)) return false;
    Rectangle2D r = objIconRect(centre(h));
    int n = Math.max(1, objectiveSides(gm, h).size());   // shared objectives: both banners, the greyed one too (Mark, 4 Nov 2026)
    Point2D bq = toBoard(pt.x, pt.y); double x = bq.getX(), y = bq.getY(), w = r.getWidth() * (1 + 0.55 * (n - 1)), hh = r.getHeight() + 4 * (n - 1), m = 6;
    return r.getX() - m <= x && x <= r.getX() + w + m && r.getY() - m <= y && y <= r.getY() + hh + m;
  }
  /** An objective hex: what it is worth and to whom, who holds it now and how the hexes are occupied, and the scenario's rule. */
  static String objectiveHtml(Game gm, Hex h) { return objectiveHtml(gm, h, null); }
  /** As above; only: a group-marked objective's own marker (its rule and its holder alone). */
  static String objectiveHtml(Game gm, Hex h, Scenario.Objective only) {
    Scenario sc = gm.scenario;
    StringBuilder sb = new StringBuilder("<html><div style='width:320px'>");
    List<Hex> group = Collections.singletonList(h); Scenario.Objective found = null;
    for (Scenario.Objective o : sc.objectives) {
      if (!o.hexes.contains(h) || (only != null && o != only) || (only == null && gm.groupMarked(o))) continue;
      boolean shown = false; for (List<Hex> l : sc.turnStartObjectives.values()) if (l.contains(h)) shown = true;
      if (!shown) continue;
      group = o.hexes; found = o;
      sb.append("<b>").append(I18n.t("ui.aid.objective." + o.kind, o.side == null ? I18n.t("ui.aid.eitherSide") : I18n.side(gm, o.side), I18n.worth(gm, o), o.need, o.hexes.size()))
        .append(o.permanent ? " " + I18n.t("ui.aid.permanent") : "").append(o.retake > 0 ? " " + I18n.t("ui.aid.retake", o.retake) : "").append("</b>");
      if (o.hexes.size() > 1) {
        int top = 0, bottom = 0;
        for (Hex x : o.hexes) { Piece u = gm.unitAt(x); if (u != null) { if (u.side == Side.TOP) top++; else bottom++; } }
        // only the count that decides the banner (core standards, Mark 22 Nov 2026: "it is enough to say French hold 0 of
        // 12"): the objective's own side; both only when either side can score it
        if (o.side != null) sb.append("<br>").append(I18n.t("ui.board.objectiveHeldCount", I18n.side(gm, o.side), o.side == Side.TOP ? top : bottom, o.hexes.size()));
        else sb.append("<br>").append(I18n.t("ui.board.objectiveCount", I18n.side(gm, Side.TOP), top, I18n.side(gm, Side.BOTTOM), bottom, o.hexes.size()));
      }
      break;
    }
    Scenario.Objective mirror = only == null ? null : gm.mirrorOf(only);
    if (mirror != null)   // the other side's way to the same banner (EPIC15: the French, when no Russian is in the woods)
      sb.append("<br><b>").append(I18n.t("ui.aid.objective." + mirror.kind, I18n.side(gm, mirror.side), I18n.worth(gm, mirror), mirror.need, mirror.hexes.size())).append("</b>");
    Side holder = only != null ? gm.groupMarkHolder(only) : gm.objectiveHolderShown(h);
    sb.append("<br><b>").append(holder != null ? I18n.t("ui.aid.heldBy", I18n.side(gm, holder)) : I18n.t("ui.board.objectiveNotHeld")).append("</b>");
    // the scenario's own rule for this objective (Scenario.ruleFor: its places, its side, its ground; never only the other side's)
    int n = 0;
    if (found != null) n = sc.ruleFor(found, gm.board);
    else for (int i = 0; i < sc.specialRules.size() && n <= 0; i++) { String r = sc.specialRules.get(i).toLowerCase(Locale.ROOT); if (r.contains("objective") || r.contains("victory banner")) n = i + 1; }
    if (sc.objectiveRule > 0) n = sc.objectiveRule;
    if (n > 0) sb.append("<br><br><font size=2><i>").append(I18n.text().scenarioPart(sc, "rule." + n)).append("</i></font>");
    int n2 = mirror == null ? 0 : sc.ruleFor(mirror, gm.board);
    if (n2 > 0 && n2 != n) sb.append("<br><font size=2><i>").append(I18n.text().scenarioPart(sc, "rule." + n2)).append("</i></font>");
    return sb.append("</div></html>").toString();
  }

  void showHover() {
    if (hover == null || g() == null || !isShowing()) return;
    if (onObjIcon ? !ViewOptions.on(Opt.HOVER_OBJ) : !(ViewOptions.on(Opt.TOOLTIPS) || ViewOptions.on(Opt.HOVER_MINIMAL))) return;   // objective markers: their own option
    if (hoverOff()) return;   // Manual: right-click › Show player aid instead
    Game gm = g();
    if (onObjIcon) {
      Point sp = new Point(lastMouse); SwingUtilities.convertPointToScreen(sp, this);
      BufferedImage vb = vbImage(gm, hoverGroup != null ? (gm.groupMarkHolder(hoverGroup) != null ? gm.groupMarkHolder(hoverGroup) : hoverGroup.side) : objectiveSide(gm, hover));
      Magnifier.show(this, "obj" + hover + (hoverGroup != null ? "g" : ""), Magnifier.piece(vb, null, objectiveHtml(gm, hover, hoverGroup)), new Point(sp.x + 22, sp.y + 22), buttonsLeft());
      return;
    }
    Piece u = shown(gm.unitAt(hover)), l = gm.leaderAt(hover);
    hoverShown = hoverSig(gm, hover);
    boolean shiftFull = ViewOptions.on(Opt.HOVER_MINIMAL) && ccue.ui.UnitDetails.shiftHeld();   // Unit details: Shift held, the full details
    if (!shiftFull && (ViewOptions.on(Opt.HOVER_MINIMAL) || !ViewOptions.on(Opt.TOOLTIPS))) {   // playtest 3 Nov 2026: just nationality, unit type and strength
      if (u == null && l == null) return;
      if (ViewOptions.unitSummary && !ccue.ui.UnitDetails.summary()) return;   // Unit summary on hover off: only Shift shows anything
      StringBuilder sb = new StringBuilder("<html>");
      if (u != null) sb.append("<b>").append(summaryName(gm, u)).append("</b> &nbsp;").append(I18n.t("ui.board.hover.minBlocks", u.blocks));   // name and blocks on one line
      if (l != null) sb.append(u != null ? "<br>" : "<b>").append(I18n.piece(gm, l)).append(u != null ? "" : "</b>");
      if (ViewOptions.unitSummary && ccue.ui.UnitDetails.hint()) sb.append("<br><span style='color:#8a7f66'><small>").append(I18n.t("ui.unitDetails.hint")).append("</small></span>");   // until Shift is found (core)
      JLabel lab = new JLabel(sb.append("</html>").toString());
      lab.setOpaque(true); lab.setBackground(new Color(0xf6f0dc));
      lab.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(sideColor((u != null ? u : l).side), 2), BorderFactory.createEmptyBorder(3, 6, 3, 6)));
      Point sp = new Point(lastMouse); SwingUtilities.convertPointToScreen(sp, this);
      Magnifier.show(this, "min" + hover, lab, new Point(sp.x + 18, sp.y + 18));
      return;
    }
    BufferedImage ui = u == null ? null : Art.get("label_" + artName(u) + ".png");
    BufferedImage li = l == null ? null : leaderLabel(l);
    Point sp = new Point(lastMouse); SwingUtilities.convertPointToScreen(sp, this);
    String html = hoverHtml(hover, ui == null);
    if (ui == null && li == null && html.equals("<html></html>")) return;   // open ground with nothing on it
    JComponent card = Magnifier.piece(ui, li, html, u, hoverTile(hover), hoverPlace(hover));
    Window win = SwingUtilities.getWindowAncestor(this);
    if ((u != null || l != null) && win != null) {   // a unit's details: beside its hex and its neighbours, never over them (core UnitDetails)
      Point2D c = centre(hover), at = toScreen(c.getX(), c.getY()); Point us = new Point((int) Math.round(at.getX()), (int) Math.round(at.getY()));
      SwingUtilities.convertPointToScreen(us, this);
      Point place = ccue.ui.UnitDetails.place(card.getPreferredSize(), us, R * scaleAt(c), win.getBounds());
      if (shiftFull) ccue.ui.UnitDetails.shownFull();   // counts toward the label's Shift hint going (core v0.224.0)
      Magnifier.show(this, (shiftFull ? "shift" : "") + hover, card, place);
      return;
    }
    Magnifier.show(this, hover, card, new Point(sp.x + 22, sp.y + 22), buttonsLeft());
  }

  // ---------------------------------------------------------------- input

  /** The longest gap between two clicks that still makes a double-click on the battlefield. */
  static final int DOUBLE_CLICK_MS = ccue.ui.DoubleClick.MS;   // core: 0.4 s
  /**
   * The movement signs (core MoveSigns; Mark, 20 Nov 2026: "pick up on the stop / no battle iconography. Implementation
   * in 5.2 is the model"): on each hex the picked unit may reach, v5's Stop sign where the terrain stops it, No Battle
   * where it could not battle after moving there, both where both (Game.moveSigns works them out as the move would).
   */
  void paintMoveSigns(Graphics2D g, Piece p) {
    if (p == null || p.gone) return;
    for (Map.Entry<Hex, Integer> e : g().reachable(p).entrySet()) {
      Hex h = e.getKey(); if (h.equals(p.hex)) continue;
      boolean[] sg = g().moveSigns(p, h, e.getValue());
      Point2D c0 = centre(h);
      if (sg[1] && sabreNoBattle && sabreArt() != null) paintSabreSigns(g, c0.getX(), c0.getY(), sg[0]);
      else ccue.ui.MoveSigns.paint(g, c0.getX(), c0.getY(), R, sg[0], sg[1]);
    }
  }
  /** The No Battle sign (Mark, 23 Nov 2026, from the training video): crossed sabres struck through in red, the module's
   *  own; v5's blue disc in the v4 and v5 styles (Preferences, "No Battle sign"). */
  public static boolean sabreNoBattle = true;
  static java.awt.image.BufferedImage sabreArt() { return Art.get("nobattle_sabres.png"); }
  /** As core MoveSigns.paint, in the same places and sizes, with the sabres for the No Battle sign. */
  void paintSabreSigns(Graphics2D g0, double cx, double cy, boolean stop) {
    Graphics2D g = (Graphics2D) g0.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      double sz = R * 0.46, x = cx + R * 0.30, y = cy - R * 0.78, u = sz / 25.0;
      java.awt.image.BufferedImage im = sabreArt();
      if (stop) { double d = 24 * u; g.drawImage(im, (int) Math.round(x + 11 * u), (int) Math.round(y), (int) Math.round(d), (int) Math.round(d), null); ccue.ui.MoveSigns.stop(g, x, y + 9 * u, sz); }
      else g.drawImage(im, (int) Math.round(x), (int) Math.round(y), (int) Math.round(sz), (int) Math.round(sz), null);
    } finally { g.dispose(); }
  }
  long lastReleaseWhen;
  /** The override modifier (CCN 5.2): Ctrl on Windows and Linux, Cmd on the Mac (the menu-shortcut key; Alt is the v5
   *  flare and UE's pan, Shift picks a Leader alone, Ctrl-click on the Mac is a right-click). */
  static boolean overrideKey(InputEvent e) {
    try { return e != null && (e.getModifiersEx() & GamePanel.menuMask()) != 0; }
    catch (HeadlessException ex) { return e != null && e.isControlDown(); }
  }
  /** v4 mode: the piece a left press at h picks up to drag, or null. Within the rules, one the current step lets this
   *  player move, retreat or advance; with the override key, any piece of a side this player plays. */
  Piece ruleDragPiece(Hex h, MouseEvent e) {
    Game gm = g(); Decision d = gm == null ? null : gm.decision();
    if (h == null || d == null || c == null) return null;
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    boolean ldr = l != null && (u == null || e.isShiftDown() || onLeader(h, e));
    Piece p = ldr ? l : u;
    if (p == null) return null;
    if (overrideKey(e)) return c.canAct(p.side) && c.canActPiece(p) ? p : null;
    if (!c.canAct(d.side) || !c.canActPiece(p)) return null;
    switch (d.kind) {
      case MOVE: {
        return d.pieces.contains(p.id) ? p : null;
      }
      case RETREAT: case IGNORE_FLAGS: case ADVANCE: case LEADER_RETREAT:
        return d.pieces.isEmpty() || d.pieces.contains(p.id) ? p : null;
      default: return null;
    }
  }
  /** v4 mode: the piece taken up is picked as a click on it would (MOVE), so the hexes it may reach are lit while it is
   *  dragged (Mark, 20 Nov 2026: "the clickable mask should still appear - it indicates where is valid to drop"). */
  void ruleDragPick(Integer id, Point from) {
    Game gm = g(); Decision d = gm == null ? null : gm.decision(); Piece p = gm == null ? null : gm.piece(id);
    if (d == null || p == null || d.kind != Kind.MOVE || !d.pieces.contains(p.id) || (selected != null && selected == p.id)) return;
    MouseEvent pick = new MouseEvent(this, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), p.isLeader() ? InputEvent.SHIFT_DOWN_MASK : 0, from.x, from.y, 1, false, MouseEvent.BUTTON1);
    commitPending(); selected = null; click(p.hex, pick); repaint();
  }
  /** v4 mode: piece id dropped at the release point of e (picked up at from). Within the rules the drop does what the
   *  same two clicks would (the piece, then its hex); a hex the rules do not allow puts it back, with the reason. With the
   *  override key held, a drop the rules do not allow is placed there as an override (asked for with a reason and
   *  logged, as every override), the hex lit red for a moment; never into impassable terrain (Mark, 20 Nov 2026). */
  void ruleDrop(Integer id, Point from, MouseEvent e) {
    Game gm = g(); Piece p = gm == null ? null : gm.piece(id);
    Hex to = hexAt(e.getPoint());
    if (p == null || to == null || to.equals(p.hex)) return;
    Decision d = gm.decision();
    MouseEvent at = new MouseEvent(this, MouseEvent.MOUSE_RELEASED, e.getWhen(), 0, e.getX(), e.getY(), 1, false, MouseEvent.BUTTON1);
    boolean ok = false;
    if (d != null && c.canAct(d.side)) {
      if (d.kind == Kind.MOVE && d.pieces.contains(p.id)) {
        ruleDragPick(id, from);
        ok = selected != null && selected == p.id && g().reachable(g().piece(p.id)).containsKey(to);
      } else if (d.kind != Kind.MOVE) ok = d.hexes.contains(to) && (d.pieces.isEmpty() || d.pieces.contains(p.id));
    }
    if (ok) { click(to, at); return; }
    if (validDrop(id, from, to, e)) return;
    if (overrideKey(e)) {
      if (gm.impassableFor(to, p)) { if (panel != null) panel.flash(I18n.t("ui.drag.impassable", I18n.piece(gm, p), to.toString())); repaint(); return; }
      // red, with a red trail from where it was, held while the reason is asked; then it fades (Mark, 20 Nov 2026: "hold
      // the red colour and a movement trail (red) until the reason is typed in")
      Object[] mk = overrideMark(to, p.hex, true);
      boolean asked = false;
      try { asked = panel.overrideWithReason("PLACE", String.valueOf(id), to.toString()); }
      finally {
        // cancelled: the red goes at once, with no fade (Rolica playtest, 22 Nov 2026, [t4.1.154]: "Cancel of some action
        // that has highlighted the display should immediately cancel the highlighting without any Fade")
        if (!asked) overrideMarks.remove(mk);
        else { mk[1] = Clock.now(); mk[3] = Boolean.FALSE; overrideTimer.start(); }
        repaint();
      }
      return;
    }
    if (panel != null) panel.flash(I18n.t("ui.drag.notAllowed", I18n.piece(gm, p), to.toString()));
    repaint();
  }
  /** A drop the rules allow at this step, made as the same clicks would make it; false (nothing done) when they do not.
   *  Besides a move or retreat of the piece the step is waiting for: a unit not yet ordered that the card may order now
   *  is ordered, and moved there when its orders allow it (v4 habit: the piece is simply moved). */
  boolean validDrop(Integer id, Point from, Hex to, MouseEvent e) {
    Game gm = g(); Piece p = gm == null ? null : gm.piece(id); Decision d = gm == null ? null : gm.decision();
    if (p == null || d == null || to == null || p.hex == null || !c.canAct(d.side) || !c.canActPiece(p)) return false;
    MouseEvent at = new MouseEvent(this, MouseEvent.MOUSE_RELEASED, e.getWhen(), 0, e.getX(), e.getY(), 1, false, MouseEvent.BUTTON1);
    if (d.kind == Kind.MOVE && d.pieces.contains(p.id)) {
      ruleDragPick(id, from);
      if (selected != null && selected == p.id && gm.reachable(gm.piece(p.id)).containsKey(to)) { click(to, at); return true; }
      return false;
    }
    if (d.kind == Kind.ORDER && d.pieces.contains(p.id) && !p.ordered) {
      // would it reach the hex once ordered? Checked on a copy, so a drop it could not make orders nothing
      Game probe = gm.quickCopy(); if (probe == null) return false;
      Decision pd;
      try {
        probe.apply(new Action(Action.Type.ORDER, String.valueOf(p.id)));
        pd = probe.decision();
        if (pd != null && pd.kind == Kind.ORDER) probe.apply(new Action(Action.Type.ORDERS_DONE));
      } catch (IllegalArgumentException no) { return false; }
      pd = probe.decision();
      if (pd == null || pd.kind != Kind.MOVE || !pd.pieces.contains(p.id) || !probe.reachable(probe.piece(p.id)).containsKey(to)) return false;
      act(new Action(Action.Type.ORDER, String.valueOf(p.id)));
      Decision nd = g().decision();
      if (nd != null && nd.kind == Kind.ORDER) act(new Action(Action.Type.ORDERS_DONE));
      nd = g().decision();
      if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(p.id)) { ruleDragPick(id, from); if (selected != null && selected == p.id) click(to, at); }
      return true;
    }
    if (d.kind != Kind.MOVE && d.kind != Kind.ORDER && d.hexes.contains(to) && (d.pieces.isEmpty() || d.pieces.contains(p.id))) { click(to, at); return true; }
    return false;
  }
  /** Hexes an override drop went to (Mark, 20 Nov 2026: "highlight in red and then fade"), with when. */
  final List<Object[]> overrideMarks = new ArrayList<>();
  static final int OVERRIDE_MARK_MS = 2500;
  final javax.swing.Timer overrideTimer = new javax.swing.Timer(60, e -> {
    long now = Clock.now(); overrideMarks.removeIf(f -> !Boolean.TRUE.equals(f[3]) && now - (Long) f[1] > OVERRIDE_MARK_MS);
    if (overrideMarks.isEmpty()) ((javax.swing.Timer) e.getSource()).stop();
    repaint();
  });
  /** A red mark at h (with a red trail from from, when given), held at full strength while held is true. Entries: { hex,
   *  when (fading from), from, held }. */
  Object[] overrideMark(Hex h, Hex from, boolean held) { Object[] f = { h, Clock.now(), from, held }; overrideMarks.add(f); overrideTimer.start(); repaint(); return f; }
  void overrideMark(Hex h) { overrideMark(h, null, false); }
  /** The toolbar's zoom (v5.1's magnifier): in (0), out (1) or fit (2), about the middle of the view. */
  public void zoomStep(int i) {
    Coach.signal(i == 0 ? "map.zoomIn" : i == 1 ? "map.zoomOut" : "map.fit");   // the module tutorial
    if (i == 2) { fitView(); }
    else {
      double old = scale, z = Math.max(1, Math.min(4, userZoom * (i == 0 ? 1.25 : 0.8)));
      double cx = getWidth() / 2.0, cy = getHeight() / 2.0, bx = (cx - ox) / old, by = (cy - oy) / old;
      userZoom = z; layoutView(); panX += cx - (ox + bx * scale); panY += cy - (oy + by * scale);
    }
    layoutView(); repaint();
  }
  void paintOverrideMarks(Graphics2D g) {
    long now = Clock.now();
    for (Object[] f : overrideMarks) {
      double t = Boolean.TRUE.equals(f[3]) ? 0 : Math.min(1, (now - (Long) f[1]) / (double) OVERRIDE_MARK_MS);
      int a = (int) (170 * (1 - t));
      if (f[2] != null) {   // the trail: from the piece's hex to the drop, red, dashed like a movement trail
        Point2D p0 = centre((Hex) f[2]), p1 = centre((Hex) f[0]);
        g.setColor(new Color(200, 20, 20, Math.min(255, a + 60)));
        g.setStroke(new BasicStroke((float) Math.max(3, R * 0.07), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { (float) (R * 0.18), (float) (R * 0.12) }, 0f));
        g.draw(new Line2D.Double(p0, p1));
        g.setStroke(new BasicStroke(3f)); g.draw(hexPath(p0, R - 3));
      }
      Path2D hp = hexPath(centre((Hex) f[0]), R - 3);
      g.setColor(new Color(220, 30, 30, a)); g.fill(hp);
      g.setColor(new Color(150, 0, 0, Math.min(255, a + 60))); g.setStroke(new BasicStroke(4f)); g.draw(hp);
    }
  }
  void click(Hex h, MouseEvent e) {
    Game gm = g(); Decision d = gm.decision();
    if (d == null) return;
    // A double-click's second click never acts on a choice its own first click brought up (Mark, 9 Nov 2026, Ordal Cross:
    // a double-click on the Take Ground hex moved the cavalry, then its second click, on the cavalry now in that hex, read
    // as "stay" and declined the breakthrough's extra hex, or after it the Bonus Attack)
    // (an order's double-click still works: its first click orders the unit, its second ends the orders)
    if (e == null || e.getClickCount() < 2) { firstClickStep = gm.historySize(); firstClickKind = d.kind; }
    else if (firstClickStep >= 0 && gm.historySize() != firstClickStep
        && (d.kind != firstClickKind || d.kind == Kind.ADVANCE || d.kind == Kind.BONUS_ATTACK)) return;
    if (manualAttacker != null) {   // Manual: the attacker marked, this click is its target
      Integer aid = manualAttacker; manualAttacker = null;
      Piece ap = gm.piece(aid), tp = gm.unitAt(h); if (tp == null) tp = gm.leaderAt(h);
      boolean own = ap != null && tp != null && tp.side == ap.side;
      if (own && ViewOptions.on(Opt.CLICK_O_MATIC) && !correction()) { /* Click-o-Matic: a unit of its own side, taken below */ }
      else if (ap == null || tp == null || own) { clickAttacker = null; panel.flash(I18n.t("ui.manual.noTarget")); repaint(); return; }
      else { clickAttacker = null; panel.manualAttack(ap, tp); repaint(); return; }
    }
    // Manual (#282 stage 3): correction mode: a click selects only (corrections by drag and the right-click menus);
    // Click-o-Matic: a unit of a side in Manual is ordered by a click, marked as the attacker by the next, and its order
    // cancelled by the one after; with an attacker marked, the click on the target is taken above
    if (overrideMovePiece == null && myManual()) {
      Piece cu = gm.unitAt(h);
      if (correction()) { selected = cu != null && manualMay(gm, cu.side) ? cu.id : null; repaint(); return; }
      if (ViewOptions.on(Opt.CLICK_O_MATIC) && cu != null && manualMay(gm, cu.side)) {
        String id = String.valueOf(cu.id);
        if (!cu.ordered) panel.overrideWithReason("ORDERED", id, "1");
        else if (!Integer.valueOf(cu.id).equals(clickAttacker)) { clickAttacker = cu.id; manualAttacker = cu.id; panel.flash(I18n.t("ui.manual.pickTarget", I18n.piece(gm, cu))); }
        else { clickAttacker = null; manualAttacker = null; panel.overrideWithReason("ORDERED", id, "0"); }
        repaint(); return;
      }
    }
    if (overrideMovePiece != null) {
      String id = overrideMovePiece; overrideMovePiece = null;
      // a click on the piece's own hex drops it back where it stands: the move is cancelled, with no dialog (#168, Mark,
      // 10 Nov 2026: too easy to click the unit's own hex and so ask for a move that does not happen)
      Piece mp = gm.piece(Integer.parseInt(id));
      if (mp != null && h.equals(mp.hex)) { panel.flash(I18n.t("ui.panel.overridePlaceSame", I18n.piece(gm, mp))); repaint(); return; }
      // never into terrain the scenario makes impassable, even by override (Mark, 20 Nov 2026)
      if (mp != null && gm.impassableFor(h, mp)) { panel.flash(I18n.t("ui.drag.impassable", I18n.piece(gm, mp), h.toString())); repaint(); return; }
      if (mp != null && !mp.gone) overrideMark(h);
      panel.overrideWithReason("PLACE", id, h.toString()); return;
    }
    // team play: the general of a section next to the hex may order or unorder its unit with the card holder's card
    // (Mark, 22 Nov 2026), one click at a time (ending the ordering stays the card holder's)
    boolean otherGeneral = !c.canAct(d.side) && d.kind == Kind.ORDER && e != null && e.getClickCount() < 2 && c.mayOrderAt(h);
    boolean forAbsent = !c.canAct(d.side) && c.answersFor(d);   // play by email: the absent opponent's retreat, assumed for them
    if (!c.canAct(d.side) && !otherGeneral && !forAbsent) return;
    if (holdPrompt(d)) return;   // the dice before it are still being shown
    if (forAbsent && d.kind != Kind.RETREAT && d.kind != Kind.LEADER_RETREAT && d.kind != Kind.IGNORE_FLAGS) return;
    // the override key held on a target, the attacker picked (Mark, 20 Nov 2026: "to override the dice, press the modifier
    // key and get a dice menu instead of the default (rules based) roll"): the players' own dice, the rules' count shown
    // beside them and the roll logged against it (mon.diceOk / mon.diceBreach), as in Manual
    if (d.kind == Kind.COMBAT && selected != null && panel != null && overrideKey(e)) {
      Piece att = gm.piece(selected), tgt = gm.unitAt(h);
      if (att != null && tgt != null && tgt.side != att.side && att.hex != null) {
        pendingTarget = null; cacChosen.clear(); panel.manualAttack(att, tgt); repaint(); return;
      }
    }
    if (panel != null) SwingUtilities.invokeLater(panel::repaintHands);   // the lifted Tactician cards follow the selection
    if (panel != null) {   // a Tactician card waiting on its unit, clicked: back to the hand (Mark, 14 Nov 2026)
      int back = plays.localCardAt(e.getPoint());
      if (back >= 0 && panel.takeBack(back)) { repaint(); return; }
    }
    if (panel != null && panel.pickTac != null && (d.kind == Kind.ORDER || d.kind == Kind.COMBAT || d.kind == Kind.MOVE)) {   // a card picked in the hand: its unit
      if (panel.inPlaceBoardClick(gm, gm.unitAt(h) != null ? gm.unitAt(h) : gm.leaderAt(h))) { repaint(); return; }   // a lone Leader too (Leader Bonus Orders)
    }
    if (e.getClickCount() >= 2 && takeBack.cancel()) repaint();   // a double-click's second click: no take-back (it ends the ordering)
    if (e.getClickCount() >= 2 && skipToNextPhase(gm, d, h, e)) return;   // the module's double-click paradigm
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    // single clicks do the work (Mark, 8 Nov 2026: marking, ordering, setting up a combat); a double-click only ends a
    // phase or a step. Its second click therefore never repeats or undoes what the first one did (a battery added and
    // taken away again, a target fired at twice), except where it means "end here" (stay after a win)
    if (e.getClickCount() >= 2 && d.kind != Kind.ADVANCE && d.kind != Kind.BONUS_ATTACK) return;
    try {
      switch (d.kind) {
        case RESPOND: {
          // Confirmed rolls (Mark, 19 Nov 2026): "ready roll" is a click on the die showing on the target, once the pointer
          // has moved since the click that set the target; the attacker's own menu still has it
          if (d.msg != null && "prompt.squareFirst".equals(d.msg.key) && d.options.contains("SEEN") && c.canAct(d.side) && d.hexes.contains(h) && !GamePanel.tablePace()) { act(new Action(Action.Type.RESPOND, "SEEN")); return; }   // the square's die on the cavalry, or the cavalry itself
          // (Mark, 1 Dec 2026: the die or anywhere on the target's hex is Ready; the die alone was too small a mark)
          if (d.msg != null && "prompt.confirmAttack".equals(d.msg.key) && d.options.contains("READY") && c.canAct(d.side) && d.hexes.contains(h)) {
            if (GamePanel.tablePace()) return;   // the board game's pace: the roll is its count, in the prompt
            if (readyFrom == null) act(new Action(Action.Type.RESPOND, "READY"));
            return;
          }
          // Combined Arms (Mark, 19 Nov 2026): an artillery unit of the attack clicked again before its dice roll comes out
          // of it; any Tactician card played on it goes back to the hand (the attack is taken back and declared again)
          if (u != null && c.canAct(d.side) && panel.droppablePartners(d).contains(u.id)) { panel.dropPartner(u.id); repaint(); return; }
          // ... and an artillery unit that could still join, clicked after the target was chosen, goes into it (Mark, 1 Dec
          // 2026): the attack is declared again with it, the cards played on the others played again, and the dice updated
          if (u != null && c.canAct(d.side) && panel.addablePartners(d).contains(u.id)) { panel.addPartner(u.id); repaint(); return; }
          // Mother Russia (Mark, Czarnowo, 18 Nov 2026: "clicking ... should be enough to set up the choice. Flag can be used
          // for anything. In an ambiguous situation, prompt on the click"): a click on the unit to strengthen, or the hex for
          // a Cossack or field works, uses a die that can do it: its own die first, the Flag only when no other can; asked
          // only when the choices differ
          if (d.msg != null && (d.msg.key.equals("prompt.motherRussiaNext") || d.msg.key.equals("prompt.motherRussiaFlag")) && c.canAct(d.side)) {
            List<List<Action>> routes = new ArrayList<>(); mrRoutes(g(), new ArrayList<>(), u, h, routes, 0);
            if (routes.isEmpty()) return;
            List<List<Action>> plain = new ArrayList<>(); for (List<Action> r : routes) if (!r.get(0).arg(0).equals("MRD_FLAG") && !r.get(0).arg(0).startsWith("MR_")) plain.add(r);
            List<List<Action>> use = plain.isEmpty() ? routes : plain;
            Map<String, List<Action>> distinct = new LinkedHashMap<>();
            for (List<Action> r : use) distinct.putIfAbsent(r.get(r.size() - 2).arg(0), r);   // the same result by either route is one choice
            if (distinct.size() == 1) { for (Action x : use.get(0)) act(x); return; }
            JPopupMenu m = new JPopupMenu();
            for (List<Action> r : distinct.values()) {
              String k = r.get(r.size() - 2).arg(0); String lab; try { lab = I18n.t("ui.panel.respond." + k); } catch (RuntimeException ex) { lab = k; }
              m.add(item(lab, () -> { for (Action x : r) act(x); }));
            }
            m.show(this, e.getX(), e.getY()); return;
          }
          // a Garrison waiting to be placed (Mark, 11 Nov 2026: "point and click on the map is enough"): a click on the
          // building left places it; a click on the unit that moved, or on another unit to move, is "no Garrison", and
          // the unit clicked is picked up to move
          if (d.msg != null && "prompt.garrison".equals(d.msg.key) && c.canAct(d.side)) {
            if (d.hexes.contains(h) && d.options.contains("GARRISON")) { act(new Action(Action.Type.RESPOND, "GARRISON")); return; }
            Piece pick = u != null && u.side == d.side ? u : l != null && l.side == d.side ? l : null;
            if (pick != null) {
              act(new Action(Action.Type.RESPOND, "NONE"));
              Decision n = g().decision();
              if (n != null && n.kind == Kind.MOVE && n.pieces.contains(pick.id) && c.canActPiece(pick) && !d.pieces.contains(pick.id)) { selected = pick.id; pendingHex = null; pendingId = null; }
              repaint(); panel.refresh(); return;
            }
          }
          // the default action of the selected Tactician card: click an eligible Leader; the card is discarded and it moves
          if (l != null && panel.defaultLeaderCandidates().contains(l.id) && (u == null || onLeader(h, e) || u.side != l.side)) {
            panel.defaultMove(l.id); repaint(); return;
          }
          // a Tactician window: the cards playable on the unit or Leader clicked
          List<String> mine = new ArrayList<>();
          for (String o : panel.myOpts(d)) { String[] q = GamePanel.bare(o).split(":"); if (q.length == 3 && !q[0].equals("DEFAULT") && ((u != null && q[2].equals(String.valueOf(u.id))) || (l != null && q[2].equals(String.valueOf(l.id))))) mine.add(o); }
          if (mine.isEmpty() && l != null && panel.defaultLeaderCandidates().contains(l.id)) { panel.defaultMove(l.id); repaint(); return; }
          // a card chosen, then a piece (Mark and Lars, EPIC15 Friedland, 30 Nov 2026 [t10.4.338]): it goes on that piece at
          // once; a piece it cannot go on says why, rather than nothing happening
          if (panel.highlightTac != null && c.canAct(d.side)) {
            String want = panel.highlightTac.name();
            List<String> forCard = new ArrayList<>(); for (String o : mine) if (GamePanel.bare(o).split(":")[1].equals(want)
                && !(panel.ownChosen && o.startsWith("DEFAULT:")) && !(panel.defaultChosen && !o.startsWith("DEFAULT:"))) forCard.add(o);   // the bar's choice: own action or Default Action
            Piece on = u != null && !(l != null && onLeader(h, e)) ? u : l != null ? l : u;
            if (forCard.size() == 1) { String o = forCard.get(0); panel.highlightTac = null; panel.defaultChosen = false; panel.ownChosen = false; act(new Action(Action.Type.RESPOND, o)); repaint(); return; }
            if (forCard.isEmpty() && on != null) { panel.flashWhyNot(panel.highlightTac, on); repaint(); return; }
            if (!forCard.isEmpty()) mine = forCard;
          }
          // the attacking unit clicked while its attack waits for Ready: cancel the whole attack, after asking (Mark, 1 Dec
          // 2026: "Click the attacker to cancel the whole attack needs a prompt"); its cards go back to the hand
          if (d.msg != null && "prompt.confirmAttack".equals(d.msg.key) && c.canAct(d.side) && u != null && !d.pieces.isEmpty() && d.pieces.get(0) == u.id && c.canUndo()) {
            if (panel.confirmCancelAttack()) panel.cancelAttack();
            repaint(); return;
          }
          // a defender's pause: a click on its own unit lets the dice roll (Mark, 11 Nov 2026: "simply click on your unit")
          if (mine.isEmpty() && d.options.contains("NONE") && d.msg != null && (d.msg.key.equals("prompt.respondAttack") || d.msg.key.equals("prompt.smokeBattleBack") || d.msg.key.equals("prompt.smokeFirstStrike"))
              && ((u != null && d.pieces.contains(u.id)) || (u == null && l != null && d.pieces.contains(l.id)))) { act(new Action(Action.Type.RESPOND, "NONE")); return; }
          if (mine.isEmpty() && (u == null || !d.pieces.contains(u.id))) return;
          JPopupMenu m = new JPopupMenu();
          for (String o : mine.isEmpty() ? panel.myOpts(d) : mine) m.add(item(GamePanel.respondLabel(gm, d, o), () -> act(new Action(Action.Type.RESPOND, o))));
          if (d.msg != null && "prompt.confirmAttack".equals(d.msg.key) && c.canAct(d.side) && u != null && d.pieces.contains(u.id) && c.canUndo())
            m.add(item(I18n.t("ui.panel.cancelAttack"), panel::cancelAttack));   // the attacker's menu cancels it too
          m.show(this, e.getX(), e.getY()); return;
        }
        case ORDER: {
          // a click on the hex orders the unit (an attached Leader goes with it); a click on the Leader's own figure
          // orders the Leader separately (to detach)
          List<Piece> cands = new ArrayList<>();
          boolean leaderClick = l != null && u != null && onLeader(h, e);
          // Take Command is issued to a Leader: until one is chosen, a click on a hex with an eligible Leader orders him
          // (his unit goes with him, and the hexes next to him open up). Austerlitz playtest, 4 Nov 2026.
          if (gm.takeCommandLeaderPending() && l != null && l.side == d.side && d.pieces.contains(l.id)) leaderClick = true;
          for (Piece p : leaderClick ? new Piece[] { l } : u != null ? new Piece[] { u } : new Piece[] { l })
            if (p != null && (d.pieces.contains(p.id) || p.ordered)) cands.add(p);
          // (a click on the unit is the unit's: it does not pass through to the Leader, who is ordered only by a click on
          // his own piece; Mark, 5 Nov 2026)
          if (orderSwap != null || (cands.size() <= 1 && ordersFull(gm, d))) { if (fullOrdersClick(gm, d, cands.isEmpty() ? (leaderClick ? l : u != null ? u : l) : cands.get(0))) return; }
          if (cands.isEmpty()) { whyNotOrdered(gm, d, leaderClick ? l : u != null ? u : l); return; }
          // a click on an ordered unit takes its order back, even with every order given (Rolica playtest, Mark, 13 Nov 2026,
          // [t10.1.217]: "click a second time (not a double click) should UNORDER"; from the first Rolica playtest until then
          // it ended the ordering and picked the unit up: a double-click on it does that)
          // a unit (or Leader) ordered by Leader Bonus Orders, or by a special rule, besides the card (FIX_1111C; Eylau playtest,
          // 11 Nov 2026, [t1.2.25]: a click on it took its order back, so it could not move): it stays ordered. A click on it
          // is "move it": it is picked up as soon as the ordering ends; never an UNORDER
          // Take Command: the Leader's own unit is ordered with him; a second click on the hex meant "order it too", and
          // took its order back, leaving him ordered alone (Corunna, Mark, 16 Nov 2026 [t4.2.125], three times). It stays;
          // the Leader alone is ordered by a click on his own figure
          Integer tcl = gm.takeCommandLeader();
          if (cands.size() == 1 && !leaderClick && tcl != null && cands.get(0).ordered && cands.get(0).viaLeadership && !cands.get(0).isLeader()
              && gm.piece(tcl).hex != null && gm.piece(tcl).hex.equals(cands.get(0).hex)) {
            if (panel != null) panel.flash(I18n.t("ui.panel.tcWithLeader", I18n.piece(gm, cands.get(0)), I18n.piece(gm, gm.piece(tcl))));
            repaint(); return;
          }
          if (cands.size() == 1 && staysOrdered(gm, cands.get(0))) {
            Piece p = cands.get(0);
            if (panel != null) { panel.focusUnit = p.id; panel.flash(I18n.t("ui.panel.lboStays", I18n.piece(gm, p))); }
            repaint(); return;
          }
          // a unit in square is ordered as any other: it leaves its square, if it may, by a click in the movement phase
          // (Mark, 15 Nov 2026: no question while ordering)
          if (cands.size() == 1) { if (cands.get(0).ordered) orderedClick(gm, cands.get(0)); else toggleOrder(cands.get(0)); return; }
          JPopupMenu m = new JPopupMenu();
          for (Piece p : cands) {
            if (p.ordered) { m.add(item(I18n.t("ui.board.cancelOrder", I18n.piece(gm, p)), () -> toggleOrder(p))); continue; }
            m.add(item(I18n.t(p.isLeader() && u != null ? "ui.board.orderDetach" : "ui.board.order", I18n.piece(gm, p)), () -> toggleOrder(p)));
          }
          m.show(this, e.getX(), e.getY());
          return;
        }
        case MOVE: {
          // a click on an ordered unit in square that may leave it: out of square, then picked up to move (Mark, 15 Nov 2026)
          { Piece sq = gm.unitAt(h);
            boolean target = selected != null && gm.reachable(gm.piece(selected)).containsKey(h);
            if (!target && sq != null && sq.inSquare() && sq.ordered && sq.side == d.side && c.canActPiece(sq) && sq.moved == 0 && !sq.moveDone) {
              if (!gm.mayLeaveSquare(sq)) { if (panel != null) panel.flash(I18n.t("err.cavalryAdjacentSquare")); return; }
              act(new Action(Action.Type.MOVE, String.valueOf(sq.id), "unsquare"));
              Decision nd = g().decision();
              // and picked up; only once it is out: a step refused, or still being answered elsewhere, ends the click (it called itself without end: Mark, 28 Dec 2026)
              if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(sq.id) && !g().piece(sq.id).inSquare() && e != null) click(h, e);
              return;
            } }
          if (enemyClick(gm, d, h, e)) return;   // an enemy one of the ordered units can battle: on to combat (clickThrough)
          // Tentative moves: a selected unit can be moved again and again (re-targeted) until another unit is picked or
          // movement is finished; clicking its starting hex cancels the move. The move sent is always the best legal route
          // from the starting hex (shortest, avoiding stops where possible), as the engine computes it.
          if (selected != null) {
            Piece sp = gm.piece(selected);
            // a Leader that has moved, then a click on another ordered piece (his old unit at his starting hex too): that
            // piece is picked, as for a unit that has moved (Mark, 5 Dec 2026, Halle 1741a5 [t7.3.252]: "target locations
            // continue to be live for the leader - including backwards to their original position ... consistency with
            // normal unit moves"; chose "Next click picks the unit"). Clicking the Leader again picks him up; Undo takes
            // back his move.
            if (sp != null && sp.isLeader() && pendingHex != null && selected.equals(pendingId) && !h.equals(pendingHex)) {
              Piece other = null;
              for (Piece q : new Piece[] { gm.unitAt(h), gm.leaderAt(h) }) if (q != null && q != sp && d.pieces.contains(q.id) && c.canActPiece(q)) { other = q; break; }
              if (other != null) {
                int oid = other.id;
                commitPending();
                Game ng = g(); Decision nd = ng.decision();
                selected = nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(oid) && c.canActPiece(ng.piece(oid)) ? oid : null;
                repaint(); panel.refresh(); return;
              }
            }
            if (h.equals(sp.hex)) {
              if (pendingHex != null) { pendingHex = null; pendingId = null; repaint(); panel.refresh(); }
              // a second click on the unit picked up puts it down; it keeps its order (Mark, 23 Nov 2026, Hougoumont [t4.4.94],
              // [t8.2.235]: until 0.1.234 it took the order back, so each extra click on an artillery unit about to fire, or
              // on Byng, took the order back and the next gave it again). A spare order is taken back from the right-click menu.
              else { selected = null; repaint(); if (panel != null) panel.refresh(); }
              return;
            }
            if (gm.reachable(sp).containsKey(h)) {
              // the hex also holds another piece that can move (a Leader's move onto a friendly unit, a unit's onto a lone
              // Leader): ask which was meant, move there or select that piece (Mark, 5 Nov 2026)
              Piece other = null;
              for (Piece q : new Piece[] { gm.unitAt(h), gm.leaderAt(h) }) if (q != null && q != sp && d.pieces.contains(q.id) && c.canActPiece(q)) { other = q; break; }
              if (other != null && e != null && e.getComponent() == this) { moveOrSelectMenu(gm, sp, other, h, e); return; }
              Hex shownAt = pendingHex != null && selected.equals(pendingId) ? pendingHex : sp.hex;
              boolean again = pendingHex != null && selected.equals(pendingId);
              pendingId = selected; pendingHex = h;
              animateTentative(gm, sp, shownAt, h);
              if (c.tentativeMoves()) Coach.signal(again ? "move.changed" : "move.shown");   // the module tutorial
              if (!c.tentativeMoves()) { commitPending(); selected = null; }   // a lesson: the move is made at once
              repaint(); panel.refresh(); return;
            }
            if (h.equals(pendingHex)) return;
          }
          commitPending();
          gm = g(); d = gm.decision(); if (d == null || d.kind != Kind.MOVE) return;
          u = gm.unitAt(h); l = gm.leaderAt(h);
          if (lateClick(gm, d, u, l, h, e)) return;   // spare orders: a move taken back, or a unit ordered
          // a unit with a Leader (Mark, 5 Nov 2026): the Leader moves on his own only when he was ordered on his own, and
          // then only a click on his own piece picks him; otherwise a click on either piece picks the unit, and he rides
          Integer pick = null;
          if (u != null && l != null) {
            boolean own = gm.leaderMovesAlone(l);   // (FIX_1111C: also a Take Command or Leadership Leader, who may leave his unit)
            if (own && onLeader(h, e)) pick = l.id;
            else if (d.pieces.contains(u.id)) pick = u.id;
            else if (d.pieces.contains(l.id) && onLeader(h, e)) pick = l.id;
          } else if (u != null) { if (d.pieces.contains(u.id)) pick = u.id; }
          else if (l != null && d.pieces.contains(l.id)) pick = l.id;
          if (pick != null && !c.canActPiece(gm.piece(pick))) { panel.flash(I18n.t("ui.panel.notYourUnit")); return; }   // another seat's unit
          selected = pick; repaint(); panel.refresh(); return;
        }
        case COMBAT: {
          // spare orders before the first combat (LATE_ORDERS): a unit ordered now, or an ordered unit yet to move, opens
          // movement again; a unit that could battle is the attack's, as before
          if (pendingTarget == null && cacChosen.isEmpty() && gm.lateOrderWindow()) {
            Piece op = latePick(gm, d, u, l, h, e);
            if (op != null && !d.pieces.contains(op.id) && c.canActPiece(op)) {
              if (!op.ordered && gm.lateOrderable().contains(op.id)) { act(new Action(Action.Type.ORDER, String.valueOf(op.id))); pickUp(op.id); return; }
              if (op.ordered && gm.lateMovable(op)) {
                // a unit next to an enemy that would roll no dice (one block in a fordable river): say why it cannot battle
                // first; a second click on it opens movement (Marc, Crossing the Douro, vassal-module-issues #195: each
                // click opened movement again, unexplained, and it looked like a loop)
                Msg why = Combat.noDiceWhy(gm, op);
                if (why != null && noDiceWarned == op.id && e != null && e.getClickCount() >= 2) return;   // the warning click's double
                if (why != null && noDiceWarned != op.id) { noDiceWarned = op.id; selected = null; panel.flash(I18n.r(gm, why) + " " + I18n.t("ui.board.noDiceMove")); repaint(); panel.refresh(); return; }
                noDiceWarned = -1;
                act(new Action(Action.Type.MOVE, String.valueOf(op.id), "reopen")); pickUp(op.id); return;
              }
            }
          }
          // a unit left selected from the move phase is marked as the attacker: a click on a target it can reach attacks with
          // it, however many others could (Mark, 19 Nov 2026, Schleiz [t4.4.142]: the "pick the attacker" warning was not needed)
          // choosing Combined Arms / Grand Battery partners: click their figures on the battlefield to add or remove them
          if (selected != null && pendingTarget != null && u != null && supportCandidatesNow(gm, gm.piece(selected), pendingTarget).contains(u.id)) {
            if (e != null && e.getClickCount() >= 2) return;   // a double-click's second click: no second toggle (Mark, Game 004: the battery would not add)
            if (!cacChosen.remove(u.id)) cacChosen.add(u.id);
            if (Board.distance(gm.piece(selected).hex, pendingTarget) > 1) keepLinkedBatteries(gm, gm.piece(selected));
            panel.refresh(); repaint(); return;
          }
          // Grand Battery before the target (Mark, 5 Nov 2026): with an artillery unit selected, the batteries that could join
          // it are ringed; a click adds or removes one, and the target then fires with them all
          // Combined Arms the same way (Mark, 19 Nov 2026: the Combined Arms clicks "inconsistent with other combats and ...
          // too long winded"): with an infantry or cavalry unit selected, the artillery that could join its melee is ringed;
          // a click adds or removes one, and the target then attacks at once with them, as every other combat does
          if (selected != null && pendingTarget == null && u != null && prePartners(gm, gm.piece(selected), cacChosen).contains(u.id)) {
            if (e != null && e.getClickCount() >= 2) return;   // as above: a double-click adds the battery once
            boolean gb = gm.piece(selected).arm() == Arm.ARTILLERY;
            if (!cacChosen.remove(u.id)) cacChosen.add(u.id); else if (gb) keepLinkedBatteries(gm, gm.piece(selected));   // one taken off: those it linked go too
            panel.refresh(); repaint(); return;
          }
          if (selected != null && pendingTarget == null && !cacChosen.isEmpty() && Combat.targets(gm, gm.piece(selected)).contains(h)) {
            Piece lead = gm.piece(selected);
            if (Board.distance(lead.hex, h) > 1) {
              if (Combat.isGrandBattery(gm, lead, h, new ArrayList<>(cacChosen))) { attack(selected, h); return; }
              panel.flash(I18n.t("ui.board.gbNotHere")); return;
            }
            if (lead.arm() != Arm.ARTILLERY) {   // Combined Arms chosen first: the melee goes ahead with them, or waits for more
              List<Integer> cands = Combat.combinedArmsCandidates(gm, lead, h);
              if (!cands.containsAll(cacChosen)) { panel.flash(I18n.t("ui.board.caNotHere")); return; }
              if (cacChosen.containsAll(cands)) { attack(selected, h); return; }
              pendingTarget = h; panel.refresh(); repaint(); return;   // another artillery could still join: click it, or the target's die
            }
            cacChosen.clear();   // a melee: the batteries chosen for fire do not join it
          }
          // the target being set up clicked again (its die): the attack goes ahead with what has been chosen (Mark, 9 Nov 2026)
          if (selected != null && pendingTarget != null && h.equals(pendingTarget)) {
            if (e != null && e.getClickCount() >= 2) return;   // the second click of the click that chose it
            Piece lead = gm.piece(selected);
            if (Board.distance(lead.hex, h) > 1 && !cacChosen.isEmpty() && !Combat.isGrandBattery(gm, lead, h, new ArrayList<>(cacChosen))) { panel.flash(I18n.t("ui.board.gbNotHere")); return; }
            attack(selected, h); return;
          }
          if (selected != null && !pickedNow(gm) && Combat.targets(gm, gm.piece(selected)).contains(h)) {
            // left selected from the move phase: it battles only when no other unit could battle that target (Mark, 15 Dec
            // 2026, Rolica #42e8ad, as cc-ue-issues #18): otherwise the units that could are outlined, to click one first
            List<Integer> att = attackersOf(gm, d, h);
            if (att.size() > 1) { selected = null; showAttackers(att, h); Piece en = gm.unitAt(h) != null ? gm.unitAt(h) : gm.leaderAt(h);
              if (panel != null) panel.flash(I18n.t("ui.board.pickWhich", en == null ? h.toString() : I18n.piece(gm, en))); repaint(); panel.refresh(); return; }
          }
          if (selected != null && Combat.targets(gm, gm.piece(selected)).contains(h)) {
            List<Integer> cac = supportCandidates(gm, gm.piece(selected), h);
            if (cac.isEmpty()) { attack(selected, h); return; }
            if (Board.distance(gm.piece(selected).hex, h) > 1) { gunlineMenu(gm, gm.piece(selected), h, e); return; }   // Grand Battery: the firing choices, as a menu
            pendingTarget = h; cacChosen.clear();
            panel.refresh(); repaint(); return;
          }
          if (u != null && d.pieces.contains(u.id) && !c.canActPiece(u)) { panel.flash(I18n.t("ui.panel.notYourUnit")); return; }   // another seat's unit
          // the attacker clicked again (Mark, 19 Nov 2026: the combat "can be canceled ... from the main attacker"): what was
          // being set up (its target, its artillery) is cancelled; clicked again with nothing set up, it is put down
          if (u != null && u.id == (selected == null ? -1 : selected) && pendingTarget == null && cacChosen.isEmpty()) { selected = null; pickedInCombat = null; repaint(); panel.refresh(); return; }
          if (u != null && u.side == d.side && !d.pieces.contains(u.id)) { Msg why = Combat.noDiceWhy(gm, u); if (why != null) panel.flash(I18n.r(gm, why)); }   // #195: why it cannot battle
          selected = (u != null && d.pieces.contains(u.id)) ? u.id : null; pendingTarget = null; cacChosen.clear(); pickedInCombat = selected; pickedTurn = gm.turn();
          repaint(); panel.refresh(); return;
        }
        case RETREAT: if (d.hexes.contains(h)) act(new Action(Action.Type.RETREAT, h.toString())); return;
        case IGNORE_FLAGS: {
          // point-and-click retreats (Mark, 1 Dec 2026): every hex the unit may end on is lit, for each number of flags it
          // may ignore; one click ignores the flags needed and makes the whole retreat. The unit's own hex, when it may
          // ignore every flag, is Stay. Clicked elsewhere on the unit: the flags it may ignore, as before.
          Object[] end = flagEnds().get(h);
          if (end != null) { flagClick(d, h, end); return; }
          if (d.hexes.contains(h)) { act(new Action(Action.Type.RETREAT, h.toString())); return; }
          if (u != null && d.pieces.contains(u.id)) ignoreMenu(d, e);
          return;
        }
        case LEADER_RETREAT: if (d.hexes.contains(h)) act(new Action(Action.Type.LEADER_RETREAT, h.toString())); return;
        case LEADER_CHECK: if (d.hexes.contains(h) && !holdPrompt(d)) act(new Action(Action.Type.RESPOND, "LEADER_CHECK")); return;
        case BATTLE_BACK: if (d.hexes.contains(h) && d.options.contains("BB:YES") && !holdPrompt(d)) { if (panel != null) panel.battleBack(); else act(new Action(Action.Type.RESPOND, "BB:YES")); } return;   // the die on the attacker: battle back (with a Battle Back Bonus played)
        case ADVANCE:
          if (d.hexes.contains(h)) { act(new Action(Action.Type.ADVANCE, h.toString())); return; }
          if (stayClick(d, u, e)) return;   // a double-click on the unit itself: it stays (Mark, 8 Nov 2026)
          nextBattler(gm, d, u);   // the next unit to battle clicked: no advance, on with the combat (Mark, 5 Nov 2026)
          return;
        case BONUS_ATTACK: {
          Piece att = gm.piece(d.pieces.get(0));
          // Combined Arms as in any melee, in either order: the ringed artillery clicked before or after the target; the
          // attack goes when nothing more could join, or on the target's die clicked again
          Collection<Hex> on = pendingTarget != null ? Collections.singletonList(pendingTarget) : d.hexes;
          if (u != null && !d.hexes.contains(h) && caPartners(gm, att, on, cacChosen).contains(u.id)) {
            if (e != null && e.getClickCount() >= 2) return;
            if (!cacChosen.remove(u.id)) cacChosen.add(u.id);
            panel.refresh(); repaint(); return;
          }
          if (u != null && u.id == att.id && (pendingTarget != null || !cacChosen.isEmpty())) { pendingTarget = null; cacChosen.clear(); panel.refresh(); repaint(); return; }   // the attacker: cancel the set-up
          if (!d.hexes.contains(h)) { if (!stayClick(d, u, e)) nextBattler(gm, d, u); return; }
          if (h.equals(pendingTarget)) { if (e != null && e.getClickCount() >= 2) return; readyFrom = new Point(lastMouse); bonusAttack(h); return; }
          List<Integer> cands = Combat.combinedArmsCandidates(gm, att, h);
          if (!cands.containsAll(cacChosen)) { panel.flash(I18n.t("ui.board.caNotHere")); return; }
          if (!cacChosen.containsAll(cands)) { pendingTarget = h; panel.refresh(); repaint(); return; }
          readyFrom = new Point(lastMouse); bonusAttack(h); return;
        }
        case SELECT_HEX: {
          Object[] ap = arrivalPicked(gm);   // an arrival: the unit or Leader picked from the prompt's buttons goes there
          if (ap != null) { int it = (Integer) ap[0]; if (gm.arrivalHexes(it).contains(h)) act(new Action(Action.Type.SELECT_HEX, h.toString(), "ARRIVE:" + it)); return; }
          if (d.hexes.contains(h)) act(new Action(Action.Type.SELECT_HEX, h.toString())); return;
        }
        case SELECT_PIECE: {
          Piece p = (u != null && d.pieces.contains(u.id)) ? u : (l != null && d.pieces.contains(l.id)) ? l : null;
          if (p != null) act(new Action(Action.Type.SELECT_PIECE, String.valueOf(p.id)));
          return;
        }
        default:
      }
    } catch (IllegalArgumentException ex) { panel.refused(I18n.err(g(), ex)); }
  }

  /**
   * Grand Battery, as in normal combat: clicking the target offers the ways to fire, with their dice: the whole
   * battery, each smaller group of adjacent batteries that still includes the firing one, or the battery alone.
   * Hovering an option shows its batteries on the battlefield.
   */
  /** The retreating unit's menu: retreat in full, or ignore 1 or more flags (as the prompt's buttons). */
  void ignoreMenu(Decision d, MouseEvent e) {
    JPopupMenu m = new JPopupMenu();
    if (d.options.contains("SQUARE")) {   // a square: the same two choices as the prompt's buttons
      int fr = 0; for (String o : d.options) if (o.startsWith("NORMAL:")) fr = Integer.parseInt(o.substring(7));
      final int f0 = fr;
      m.add(item(I18n.t("ui.panel.squareTakeLoss", f0, d.max - f0), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(f0)))));
      for (int k = 1; k <= GamePanel.squareIronWill(d); k++) { final int n = f0 + k; m.add(item(GamePanel.squareIronWillLabel(d, f0, k), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n))))); }   // IW_SQUARE
      if (d.options.contains("HOLD_THE_LINE_LEADER")) m.add(item(I18n.t("ui.panel.tacHoldTheLine", I18n.text().tactician(Tactician.HOLD_THE_LINE_LEADER)), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "HTL"))));
      m.show(this, e.getX(), e.getY()); return;
    }
    int normal = d.max; boolean htl = d.options.stream().anyMatch(o -> o.startsWith("NORMAL:"));
    if (htl) for (String o : d.options) if (o.startsWith("NORMAL:")) normal = Integer.parseInt(o.substring(7));
    for (int i = 0; i <= normal; i++) { final int n = i; m.add(item(GamePanel.ignoreLabel(d, i), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n))))); }
    if (d.options.contains("HOLD_THE_LINE_LEADER")) m.add(item(I18n.t("ui.panel.tacHoldTheLine", I18n.text().tactician(Tactician.HOLD_THE_LINE_LEADER)), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "HTL"))));
    for (String o : d.options) if (o.startsWith("HOLD_THE_LINE_COUP:"))   // Inspired Tacticians: a Leader of Honor's Coup de Main
      m.add(item(I18n.t("ui.panel.it.htlCoup", I18n.piece(g(), g().piece(Integer.parseInt(o.substring(19))))), () -> act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "COUP"))));
    m.show(this, e.getX(), e.getY());
  }

  void gunlineMenu(Game gm, Piece lead, Hex h, MouseEvent e) {
    List<Integer> cand = Combat.grandBatteryCandidates(gm, lead, h);
    List<List<Integer>> groups = new ArrayList<>();
    int n = Math.min(cand.size(), 10);
    for (int mask = 1; mask < (1 << n); mask++) {
      List<Integer> ids = new ArrayList<>(); for (int i = 0; i < n; i++) if ((mask & (1 << i)) != 0) ids.add(cand.get(i));
      if (Combat.isGrandBattery(gm, lead, h, ids)) groups.add(ids);
    }
    groups.sort((x, y) -> Combat.rangedDice(gm, lead, h, y) - Combat.rangedDice(gm, lead, h, x) != 0 ? Combat.rangedDice(gm, lead, h, y) - Combat.rangedDice(gm, lead, h, x) : y.size() - x.size());
    JPopupMenu m = new JPopupMenu();
    m.add(new JLabel("  " + I18n.t("ui.board.gunlineTitle", I18n.piece(gm, gm.unitAt(h)))));
    m.addSeparator();
    for (List<Integer> ids : groups) {
      JMenuItem it = item(I18n.t("ui.board.gunlineGroup", ids.size() + 1, Combat.rangedDice(gm, lead, h, ids)), () -> { cacChosen.clear(); cacChosen.addAll(ids); attack(lead.id, h); });
      it.addChangeListener(ev -> { if (it.isArmed()) { pendingTarget = h; cacChosen.clear(); cacChosen.addAll(ids); repaint(); } });
      m.add(it);
    }
    JMenuItem alone = item(I18n.t("ui.board.gunlineAlone", Combat.rangedDice(gm, lead, h, Collections.emptyList())), () -> { cacChosen.clear(); attack(lead.id, h); });
    alone.addChangeListener(ev -> { if (alone.isArmed()) { pendingTarget = h; cacChosen.clear(); repaint(); } });
    m.add(alone);
    m.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {
      public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent ev) { }
      public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent ev) { SwingUtilities.invokeLater(() -> { if (selected != null && pendingTarget == h) { pendingTarget = null; cacChosen.clear(); repaint(); } }); }
      public void popupMenuCanceled(javax.swing.event.PopupMenuEvent ev) { }
    });
    m.show(this, e.getX(), e.getY());
  }

  /**
   * Double-click on a piece (setting "Double-click"): end the current phase where that is legitimate (a Tactician window
   * passes, orders are done, movement ends) - but only if the piece can act in the next phase; then the piece gets its
   * single click there (ordered, or selected to move or to battle). The skip is tried on a copy of the game first: if
   * the piece could not act, or (setting "only if it can be undone") the skip would roll dice or draw cards, nothing
   * happens. With "Next phase" (Full auto) such a skip asks first and goes on only on OK (Mark, 19 Dec 2026: "I'm not sure
   * I want a mode where double click ends the phase irrevocably", then "have it wherever double click ends a phase but with
   * a confirmation prompt").
   */
  boolean skipToNextPhase(Game gm, Decision d, Hex h, MouseEvent e) {
    String mode = ViewOptions.doubleClick();
    if ("NONE".equals(mode)) return false;
    Piece u = gm.unitAt(h), l = gm.leaderAt(h);
    Piece p = u != null && !(l != null && onLeader(h, e)) ? u : l;
    if (d.kind == Kind.MOVE && pendingHex != null && h.equals(pendingHex) && pendingId != null) p = gm.piece(pendingId);   // the unit shown at its tentative new hex
    if (p == null || p.side != d.side) return false;
    List<Action> skip = new ArrayList<>();
    boolean endOrders = false;   // the last order given: ending ordering is what is asked, whether or not this unit acts next
    switch (d.kind) {
      case RESPOND: if (!d.options.contains("PASS") || d.side != gm.active()) return false; skip.add(new Action(Action.Type.RESPOND, "PASS")); break;   // the side's own Tactician window
      case ORDER: {
        // the double-click's first click took this unit's order back: undo that click (the units a Take Command chain
        // brought with it come back too), then end the ordering as below
        if (unorderClick != null && unorderClick[0] == p.id && Clock.now() - unorderClick[2] < 2000 && !p.ordered
            && g().historySize() == unorderClick[1] + 1 && g().encodedHistory().get((int) unorderClick[1]).startsWith("UNORDER|" + p.id) && c.canUndo()) {
          long[] uc = unorderClick; unorderClick = null;
          c.requestUndo();
          if (g().historySize() != uc[1]) return true;   // not undone (refused or waiting): leave it to the player
          gm = g(); d = gm.decision(); p = gm.piece(p.id);
          if (d == null || d.kind != Kind.ORDER) return true;
        }
        // a double-click orders this unit (never takes its order back) and ends the ordering, however many orders are left
        // (Mark, 15 Nov 2026: Fire and Hold, and any card with fewer than its maximum ordered, did not move on; it goes
        // on to the movement phase, or straight to combat when nothing moves). Until 0.1.150 it only ordered the unit
        // while more could be ordered (0.1.75, one of two ordered by a slip); a slip is undone with Undo.
        if (!p.ordered && d.pieces.contains(p.id)) skip.add(new Action(Action.Type.ORDER, String.valueOf(p.id))); skip.add(new Action(Action.Type.ORDERS_DONE)); endOrders = true; break;
      }
      case MOVE: commitPending(); if (g().decision() == null || g().decision().kind != Kind.MOVE) return true; skip.add(new Action(Action.Type.MOVES_DONE)); break;
      default: return false;
    }
    // try it on a copy (core DoubleClick, v0.180.0: Napoleonics' rule moved to core): the piece must be able to act in the
    // next phase (from core v0.183.0: the side, not only this piece), ending the orders always goes on (Mark, 15 Nov 2026: Fire and Hold with no target ends the turn, and a
    // card is drawn); dice or a card: nothing ("only if it can be undone") or asked ("Next phase"). A quick copy first
    // (Game.quickCopy); a refusal there is confirmed on a full replay of the game.
    final Side side = p.side; final Game base = gm; final boolean eo = endOrders;
    java.util.function.Predicate<SkipTrial> acts = t -> {
      Decision nd = t.g.decision();
      return nd != null && nd.side == side && !nd.pieces.isEmpty() && (nd.kind == Kind.ORDER || nd.kind == Kind.MOVE || nd.kind == Kind.COMBAT);   // the side can act (Mark, 30 Dec 2026: "End movement anyway"), not only this piece
    };
    ccue.ui.DoubleClick.Verdict v = ccue.ui.DoubleClick.judge(mode, skip, eo, () -> { Game q = g().quickCopy(); return q == null ? null : new SkipTrial(q); }, acts);
    if (v == ccue.ui.DoubleClick.Verdict.PASS) v = ccue.ui.DoubleClick.judge(mode, skip, eo, () -> new SkipTrial(g().again()), acts);
    if (v == ccue.ui.DoubleClick.Verdict.PASS) return false;
    if (v == ccue.ui.DoubleClick.Verdict.NOTHING) return true;   // not eligible, or not undoable: no action
    if (v == ccue.ui.DoubleClick.Verdict.ASK && !confirmIrrevocable()) return true;
    for (Action a : skip) act(a);
    Decision now = g().decision();
    if (now != null && c.canAct(now.side)) click(h, new MouseEvent(this, MouseEvent.MOUSE_CLICKED, e.getWhen(), e.getModifiersEx(), e.getX(), e.getY(), 1, false, e.getButton()));   // its single click in the new phase
    return true;
  }

  /** A copy of the game that a double-click's skip is tried on (core DoubleClick.Trial). */
  static final class SkipTrial implements ccue.ui.DoubleClick.Trial<Action> {
    final Game g; SkipTrial(Game g) { this.g = g; }
    public void apply(Action a) { g.apply(a.fresh()); }
    public boolean lastRevealed() { return g.lastStepRevealed(); }
  }

  /** Full auto's double-click, before a phase end that dice or a card draw makes final: OK goes on, Cancel leaves the
   *  game as it is (Mark, 19 Dec 2026). A test may answer for the player. */
  static java.util.function.BooleanSupplier irrevocableAnswer;
  boolean confirmIrrevocable() {
    if (irrevocableAnswer != null) return irrevocableAnswer.getAsBoolean();
    return JOptionPane.showConfirmDialog(this, I18n.t("ui.dblclick.confirm"), I18n.t("ui.dblclick.confirmTitle"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION;
  }

  /**
   * The batteries that may join the selected artillery in a Grand Battery, drawn over the units so they are seen (Mark,
   * 5 Nov 2026: the first rings were hidden under the blocks): a white dashed ring and a "+" badge; once chosen, a tick
   * badge, the battery inside the Grand Battery's one yellow outline (Mark, 11 Nov 2026: paintGroupState).
   */
  void paintBatteryPartners(Graphics2D g) {
    Game gm = g(); Decision d = gm.decision();
    if (d == null || !c.canAct(d.side)) return;
    Set<Integer> offer;
    if (d.kind == Kind.COMBAT && selected != null && pendingTarget == null) offer = prePartners(gm, gm.piece(selected), cacChosen);
    else if (d.kind == Kind.COMBAT && selected != null && Board.distance(gm.piece(selected).hex, pendingTarget) == 1 && gm.piece(selected).arm() != Arm.ARTILLERY)
      offer = caPartners(gm, gm.piece(selected), Collections.singletonList(pendingTarget), cacChosen);   // the target first: the artillery that can join it
    else if (d.kind == Kind.BONUS_ATTACK && !d.pieces.isEmpty() && !holdPrompt(d)) offer = caPartners(gm, gm.piece(d.pieces.get(0)), pendingTarget != null ? Collections.singletonList(pendingTarget) : d.hexes, cacChosen);
    else if (d.kind == Kind.RESPOND && d.msg != null && "prompt.confirmAttack".equals(d.msg.key)) {   // the attack waiting for Ready: what may still join, and what may come out
      offer = new LinkedHashSet<>(panel.addablePartners(d)); Set<Integer> in = new HashSet<>(panel.droppablePartners(d)); offer.addAll(in);
      if (offer.isEmpty()) return;
      for (Integer id : offer) paintPartnerMark(g, gm.piece(id), in.contains(id));
      return;
    }
    else return;
    for (Integer id : offer) paintPartnerMark(g, gm.piece(id), cacChosen.contains(id));
  }
  /** One battery's mark: an offer (white dashed ring and "+") or in the attack (a tick). */
  void paintPartnerMark(Graphics2D g, Piece q, boolean on) {
    {
      Point2D p = centre(q.hex);
      if (!on) {   // an offer: white dashed, as a Combined Arms partner that could join
        g.setColor(new Color(0, 0, 0, 110)); g.setStroke(new BasicStroke(6f)); g.draw(hexPath(p, R - 6));
        g.setColor(new Color(255, 255, 255, 220));
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 8, 6 }, 0));
        g.draw(hexPath(p, R - 6));
      }
      double bx = p.getX() + R * 0.55, by = p.getY() - R * 0.62, br = 13;
      g.setColor(on ? ATTACK_YELLOW : new Color(40, 30, 10, 230)); g.fill(new Ellipse2D.Double(bx - br, by - br, 2 * br, 2 * br));
      g.setColor(on ? new Color(40, 30, 10) : ATTACK_YELLOW); g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      if (on) { g.draw(new Line2D.Double(bx - 6, by, bx - 2, by + 5)); g.draw(new Line2D.Double(bx - 2, by + 5, bx + 6, by - 5)); }
      else { g.draw(new Line2D.Double(bx - 6, by, bx + 6, by)); g.draw(new Line2D.Double(bx, by - 6, bx, by + 6)); }
    }
  }
  /**
   * A take-ground, breakthrough or bonus-attack choice is waiting and the player clicks another of his ordered units that
   * has yet to battle: that is "no", and the clicked unit is selected to battle next.
   */
  /** Take ground, the breakthrough's extra hex or a bonus attack: a double-click on the unit itself declines it, as the bar's
   *  Stay / No Bonus Attack button does (Mark, 8 Nov 2026: "double click on the unit didn't force it to stay"). */
  boolean stayClick(Decision d, Piece u, MouseEvent e) {
    if ("NONE".equals(ViewOptions.doubleClick()) || u == null || !d.canDecline || !d.pieces.contains(u.id) || e == null || e.getClickCount() < 2 || !c.canActPiece(u)) return false;
    act(new Action(Action.Type.DECLINE)); return true;
  }
  void nextBattler(Game gm, Decision d, Piece u) {
    if (u == null || !d.canDecline || u.side != d.side || !u.ordered || u.battled || d.pieces.contains(u.id) || !c.canActPiece(u)) return;
    act(new Action(Action.Type.DECLINE));
    Decision n = g().decision();
    if (n != null && n.kind == Kind.COMBAT && n.pieces.contains(u.id)) { selected = u.id; pickedInCombat = u.id; pickedTurn = g().turn(); pendingTarget = null; cacChosen.clear(); panel.refresh(); repaint(); }
  }
  /** A click on a hex the selected piece can reach that holds another piece that can move: move there, or select it. */
  void moveOrSelectMenu(Game gm, Piece sp, Piece other, Hex h, MouseEvent e) {
    JPopupMenu m = new JPopupMenu();
    m.add(item(I18n.t("ui.board.moveHere", I18n.piece(gm, sp)), () -> {
      Hex shownAt = pendingHex != null && sp.id == (pendingId == null ? -1 : pendingId) ? pendingHex : sp.hex;
      boolean again = pendingHex != null && Integer.valueOf(sp.id).equals(pendingId);
      pendingId = sp.id; pendingHex = h; animateTentative(gm, sp, shownAt, h);
      if (c.tentativeMoves()) Coach.signal(again ? "move.changed" : "move.shown");   // the module tutorial
      if (!c.tentativeMoves()) { commitPending(); selected = null; }
      repaint(); panel.refresh();
    }));
    m.add(item(I18n.t("ui.board.selectToMove", I18n.piece(gm, other)), () -> {
      commitPending();
      Decision n = g().decision();
      if (n != null && n.kind == Kind.MOVE && n.pieces.contains(other.id)) selected = other.id;
      repaint(); panel.refresh();
    }));
    m.show(this, e.getX(), e.getY());
  }
  /** Batteries that could join the selected artillery in a Grand Battery against any target it may fire at. */
  static Set<Integer> gbPartners(Game gm, Piece lead) { return gbPartners(gm, lead, Collections.<Integer>emptySet()); }
  /** ... with chosen already picked: only batteries linked to the lead battery or a chosen one (one adjacent group). */
  static Set<Integer> gbPartners(Game gm, Piece lead, Collection<Integer> chosen) {
    Set<Integer> s = new LinkedHashSet<>();
    if (lead == null || lead.arm() != Arm.ARTILLERY || !gm.option("GRAND_BATTERY")) return s;
    for (Hex t : Combat.targets(gm, lead)) if (Board.distance(lead.hex, t) > 1) s.addAll(Combat.grandBatteryLinkable(gm, lead, t, chosen));
    return s;
  }
  /** Artillery that could join this unit's melee (Combined Arms) against one of the targets, before the target is chosen;
   *  with some already chosen, only those that could join them against a common target (and the chosen, to take off). */
  static Set<Integer> caPartners(Game gm, Piece lead, Collection<Hex> targets, Collection<Integer> chosen) {
    Set<Integer> s = new LinkedHashSet<>();
    if (lead == null || lead.hex == null || lead.arm() == Arm.ARTILLERY) return s;
    for (Hex t : targets) if (Board.distance(lead.hex, t) == 1) { List<Integer> c = Combat.combinedArmsCandidates(gm, lead, t); if (c.containsAll(chosen)) s.addAll(c); }
    s.addAll(chosen);
    return s;
  }
  /** The partners offered before the target: Grand Battery batteries for artillery, Combined Arms artillery for the others. */
  static Set<Integer> prePartners(Game gm, Piece lead, Collection<Integer> chosen) {
    if (lead == null) return Collections.emptySet();
    return lead.arm() == Arm.ARTILLERY ? gbPartners(gm, lead, chosen) : caPartners(gm, lead, Combat.targets(gm, lead), chosen);
  }
  /** Artillery that may join: Combined Arms for a melee, Grand Battery (if in use) for artillery fire: only batteries
   *  that can form one with this one (linked through adjacent batteries), so a battery with none just fires, with no
   *  "this battery alone" choice (Mark, 30 Nov 2026: "Do not offer the null choice for Artillery to fire individually
   *  when no Grand Battery (or Combined Arms) is possible"). */
  static List<Integer> supportCandidates(Game gm, Piece a, Hex h) {
    return Board.distance(a.hex, h) == 1 ? Combat.combinedArmsCandidates(gm, a, h) : Combat.grandBatteryDefault(gm, a, h);
  }
  /** The partners that may be added (or taken off) now: a Grand Battery grows only by batteries linked to it. */
  List<Integer> supportCandidatesNow(Game gm, Piece a, Hex h) {
    return Board.distance(a.hex, h) == 1 ? Combat.combinedArmsCandidates(gm, a, h) : Combat.grandBatteryLinkable(gm, a, h, cacChosen);
  }

  // ---------------------------------------------------------------- clicks that move on to the next step
  // (Mark, 26 Nov 2026, Austerlitz playtest [t2.5.61]: "Need a smooth mechanic for point and click to transition from move
  // to combat"; then "providing all order units that can move have either done so or are in range of combat - then
  // clicking on an enemy will battle. or in movement - if max orders have been given, clicking on an ordered unit moves to
  // movement - click on an unordered unit - asks click on highlighted unit or leader to cancel order or on newly highlighted
  // one to cancel that"; "or special highlighting - has / have not moved"). A click that only makes sense in the next step
  // takes the player there when nothing is lost by moving on; else the units it would cost are outlined and a second click
  // goes on anyway. Display option CLICK_THROUGH (on by default); the double-click paradigm is unchanged.

  /** The unit waiting for an order from a swap (every order given, an unordered unit clicked), or null. */
  Integer orderSwap;
  /** The ordered units that have not moved and could not battle from where they stand, outlined after an enemy was
   *  clicked in the movement phase (the second click on that enemy battles anyway); when, and the enemy's hex. */
  List<Integer> stillToMove = new ArrayList<>(); long stillAt; Hex stillEnemy;
  final javax.swing.Timer stillTimer = new javax.swing.Timer(60, ev -> { if (Clock.now() - stillAt > STILL_MS) { stillToMove.clear(); ((javax.swing.Timer) ev.getSource()).stop(); } repaint(); });
  static final long STILL_MS = 6000;

  /** Every order given: a click on an ordered piece ends the ordering and picks it up to move; on an unordered piece,
   *  a swap (its order from the next ordered piece clicked; the same piece again leaves the orders as they are). */
  boolean fullOrdersClick(Game gm, Decision d, Piece p) {
    if (!c.clickThrough() || p == null || p.side != d.side || !c.canActPiece(p)) return false;
    if (orderSwap != null) {
      Piece nw = gm.piece(orderSwap); orderSwap = null;
      if (nw == null || p.id == nw.id || !p.ordered) { if (panel != null) panel.flash(I18n.t("ui.board.swapKept")); repaint(); return true; }
      if (staysOrdered(gm, p)) { if (panel != null) panel.flash(I18n.t("ui.panel.lboStays", I18n.piece(gm, p))); repaint(); return true; }
      act(new Action(Action.Type.UNORDER, String.valueOf(p.id)));
      act(new Action(Action.Type.ORDER, String.valueOf(nw.id)));
      Game ng = g(); Piece got = ng == null ? null : ng.piece(nw.id);
      if (panel != null && got != null && got.ordered) panel.flash(I18n.t("ui.board.swapDone", I18n.piece(ng, ng.piece(p.id)), I18n.piece(ng, got)));
      if (got != null && got.ordered) Coach.signal("order.swap");   // the module tutorial
      repaint(); return true;
    }
    if (p.ordered) {   // on to movement, this piece picked up
      act(new Action(Action.Type.ORDERS_DONE));
      Game ng = g(); Decision nd = ng == null ? null : ng.decision();
      if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(p.id)) { selected = p.id; pendingHex = null; pendingId = null; }
      repaint(); if (panel != null) panel.refresh(); return true;
    }
    // an unordered piece: could it take an order in place of one given? (tried on a copy)
    Game t = gm.quickCopy(); boolean ok = false;
    if (t != null) for (Piece q : gm.pieces()) {
      if (!q.ordered || q.side != d.side || staysOrdered(gm, q)) continue;
      try { Game t2 = gm.quickCopy(); t2.apply(new Action(Action.Type.UNORDER, String.valueOf(q.id))); t2.apply(new Action(Action.Type.ORDER, String.valueOf(p.id))); ok = t2.piece(p.id).ordered; } catch (RuntimeException ex) { ok = false; }
      break;
    }
    if (!ok) return false;
    orderSwap = p.id;
    if (panel != null) panel.flash(I18n.t("ui.board.swapOrder", I18n.piece(gm, p)));
    repaint(); return true;
  }
  /** The movement phase, an enemy clicked: when an ordered unit could battle it once movement ends, movement ends and that
   *  attack is set up (or made) as the same click would in the combat phase. The units that have not moved and could not
   *  battle from where they stand are outlined first; a second click on the enemy goes on anyway. */
  boolean enemyClick(Game gm, Decision d, Hex h, MouseEvent e) {
    if (!c.clickThrough() || e == null || !c.canAct(d.side)) return false;
    Piece en = gm.unitAt(h); if (en == null) en = gm.leaderAt(h);   // a Leader alone can be battled too
    if (en == null || en.side == d.side) return false;
    Integer prefer = pendingId != null ? pendingId : selected != null ? selected : moveDiceUnit;
    Game t = gm.quickCopy(); if (t == null) return false;
    try {
      if (pendingId != null && pendingHex != null) t.apply(new Action(Action.Type.MOVE, String.valueOf(pendingId), pendingHex.toString()));
      t.apply(new Action(Action.Type.MOVES_DONE));
    } catch (RuntimeException ex) { return false; }
    Decision td = t.decision();
    if (td == null || td.kind != Kind.COMBAT || !c.canAct(td.side)) return false;
    List<Integer> att = new ArrayList<>();
    for (int id : td.pieces) { Piece a = t.piece(id); if (a != null && !a.isLeader() && Combat.targets(t, a).contains(h)) att.add(id); }
    if (att.isEmpty()) { if (panel != null) panel.flash(I18n.t("ui.board.noneCanBattle", I18n.piece(gm, en))); return true; }
    // who has not moved and could not battle from where he stands (an ordered unit whose move would be lost)
    List<Integer> still = new ArrayList<>();
    for (int id : d.pieces) {
      Piece q = gm.piece(id), tq = t.piece(id);
      if (q == null || q.isLeader() || q.moved > 0 || (pendingId != null && pendingId == id) || tq == null || !Combat.targets(t, tq).isEmpty()) continue;
      still.add(id);
    }
    boolean again = h.equals(stillEnemy) && Clock.now() - stillAt < STILL_MS;
    if (ccue.engine.PlayFlow.enemyClick(still.size(), again) == ccue.engine.PlayFlow.OUTLINE) {   // core PlayFlow
      stillToMove = still; stillAt = Clock.now(); stillEnemy = h; stillTimer.restart();
      List<String> names = new ArrayList<>(); for (int id : still) names.add(I18n.piece(gm, gm.piece(id)));
      if (panel != null) panel.flash(I18n.t("ui.board.stillToMove", String.join(", ", names), I18n.t(still.size() == 1 ? "ui.board.stillHas" : "ui.board.stillHave"), I18n.piece(gm, en)));
      repaint(); return true;
    }
    stillToMove = new ArrayList<>(); stillEnemy = null; stillTimer.stop();
    commitPending();
    act(new Action(Action.Type.MOVES_DONE));
    Game ng = g(); Decision nd = ng == null ? null : ng.decision();
    if (nd == null || nd.kind != Kind.COMBAT) { repaint(); return true; }   // a Tactician window or the like first: the player goes on from there
    // the unit just moved battles only when no other unit could battle that enemy (Mark, 15 Dec 2026, Rolica #42e8ad:
    // "I thought I battled first with the Light Infantry", and the Line, the last unit moved, battled): otherwise the
    // player clicks the attacker first, the units that could are outlined
    Integer a = att.size() == 1 ? att.get(0) : null;
    if (a == null) { selected = null; showAttackers(att, h); if (panel != null) panel.flash(I18n.t("ui.board.pickWhich", I18n.piece(ng, ng.unitAt(h) != null ? ng.unitAt(h) : en))); repaint(); return true; }
    selected = a; pendingTarget = null; cacChosen.clear(); pickedInCombat = a; pickedTurn = ng.turn();
    click(h, new MouseEvent(this, MouseEvent.MOUSE_RELEASED, e.getWhen(), 0, e.getX(), e.getY(), 1, false, MouseEvent.BUTTON1));   // as the click on the target in the combat phase
    return true;
  }
  /** Movement: the unit just moved (the tentative move, else the one picked up if it has moved, else the last moved) and
   *  the dice it would roll at each unit it could battle once movement ends (worked out on a copy, kept until the game or
   *  the tentative move changes). Mark, 26 Nov 2026 (idea 3): "target dice appear as soon as a move ends in range". */
  Integer moveDiceUnit; Map<Hex, Integer> moveDiceMap = Collections.emptyMap(); String moveDiceKey;
  Map<Hex, Integer> moveDice() {
    Game gm = g(); Decision d = gm == null ? null : gm.decision();
    if (d == null || d.kind != Kind.MOVE || !ViewOptions.on(Opt.CLICK_THROUGH) || !ViewOptions.on(Opt.DICE_PREVIEW) || hintsOff() || !c.canAct(d.side)) return Collections.emptyMap();
    Integer id = pendingId != null && pendingHex != null ? pendingId : null;
    if (id == null && selected != null && gm.piece(selected) != null && gm.piece(selected).moved > 0) id = selected;
    if (id == null) {   // the last unit moved this turn
      List<String> hist = gm.encodedHistory();
      for (int i = hist.size() - 1; i >= 0 && id == null; i--) {
        String a = hist.get(i);
        if (a.startsWith("MOVES_DONE") || a.startsWith("ORDERS_DONE")) break;
        if (a.startsWith("MOVE|")) { try { int q = Integer.parseInt(a.split("\\|")[1]); if (d.pieces.contains(q) || (gm.piece(q) != null && gm.piece(q).ordered)) id = q; } catch (RuntimeException ex) { } }
      }
    }
    String key = gm.historySize() + "|" + id + "|" + pendingHex;
    if (key.equals(moveDiceKey)) return moveDiceMap;
    moveDiceKey = key; moveDiceUnit = id; moveDiceMap = Collections.emptyMap();
    if (id == null) return moveDiceMap;
    Game t = gm.quickCopy(); if (t == null) return moveDiceMap;
    try {
      if (pendingId != null && pendingId.equals(id) && pendingHex != null) t.apply(new Action(Action.Type.MOVE, String.valueOf(id), pendingHex.toString()));
      t.apply(new Action(Action.Type.MOVES_DONE));
      Decision td = t.decision(); Piece a = t.piece(id);
      if (td == null || td.kind != Kind.COMBAT || a == null || !td.pieces.contains(id)) return moveDiceMap;
      Map<Hex, Integer> m = new LinkedHashMap<>();
      for (Hex h : Combat.targets(t, a)) m.put(h, Combat.previewDice(t, a, h, null));
      moveDiceMap = m;
    } catch (RuntimeException ex) { }
    return moveDiceMap;
  }

  /** The units that could battle the clicked target, outlined (pulsing) for a moment: the player clicks one of them. */
  void showAttackers(List<Integer> att, Hex h) { stillToMove = new ArrayList<>(att); stillAt = Clock.now(); stillEnemy = null; stillTimer.restart(); }
  /** The units still to move, outlined (pulsing) for a moment after an enemy was clicked. */
  void paintStillToMove(Graphics2D g) {
    if (stillToMove.isEmpty() || g() == null) return;
    double ph = (Clock.now() - stillAt) / 500.0, a = 0.55 + 0.45 * Math.abs(Math.sin(ph * Math.PI));
    for (int id : stillToMove) {
      Piece q = g().piece(id); if (q == null || q.hex == null) continue;
      Path2D hp = hexPath(centre(q.hex), R - 2);
      g.setColor(new Color(255, 150, 20, (int) (90 * a))); g.fill(hp);
      g.setColor(new Color(255, 120, 0, (int) (255 * a))); g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 10, 7 }, (float) (ph * 8))); g.draw(hp);
    }
  }
  /** The swap waiting: the piece to take an order ringed. */
  void paintOrderSwap(Graphics2D g) {
    if (orderSwap == null || g() == null) return;
    Decision d = g().decision(); if (d == null || d.kind != Kind.ORDER) { orderSwap = null; return; }
    Piece p = g().piece(orderSwap); if (p == null || p.hex == null) return;
    Path2D hp = hexPath(centre(p.hex), R - 2);
    g.setColor(new Color(255, 150, 20, 70)); g.fill(hp);
    g.setColor(new Color(255, 120, 0)); g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 10, 7 }, 0)); g.draw(hp);
  }

  /** No further order can be given: none left on the card, or no unordered piece could take one. */
  static boolean ordersFull(Game g, Decision d) {
    if (d.max == 0) return true;
    for (int id : d.pieces) if (!g.piece(id).ordered) return false;
    return true;
  }
  void toggleOrder(Piece p) {
    if (staysOrdered(g(), p)) return;   // never an UNORDER for a piece the engine keeps ordered (FIX_1111C)
    if (p.ordered) unorderClick = new long[] { p.id, g().historySize(), Clock.now() };
    act(new Action(p.ordered ? Action.Type.UNORDER : Action.Type.ORDER, String.valueOf(p.id)));
  }
  /** The pointer's hint over an ordered piece while orders are still to give: "Click: take back this order", or why the
   *  rules keep it; nothing once every order is given (core row "A click on an ordered piece takes its order back"). */
  String orderHint(Game gm, Piece p) {
    Decision d = gm == null ? null : gm.decision();
    if (p == null || !p.ordered || d == null || d.kind != Kind.ORDER || c == null || !c.canAct(d.side) || p.side != d.side || ordersFull(gm, d) || staysOrdered(gm, p)) return "";
    String why = takeBackRefusal(gm, p);
    return "<br><font size=2><i>" + (why == null ? I18n.t("ui.order.takeBackHint") : I18n.t("ui.order.hintKeeps", why)) + "</i></font>";
  }
  /** The take-back waiting for the double-click time (core OrderedClick, v0.251.1). */
  final ccue.ui.OrderedClick.Pending takeBack = new ccue.ui.OrderedClick.Pending();
  /**
   * A single click on an ordered piece while orders are still to give (Mark, 2 Jan 2027, all games: "Take the order back,
   * visibly"; his 13 Nov 2026 rule): the order is taken back once the double-click time has passed (a double-click ends the
   * ordering instead), the press shows at once (the piece's ring as unordered), and the game says so. Where the rules keep
   * the order, nothing changes and the game says why. Off the screen (checks) it is taken back at once.
   */
  void orderedClick(Game gm, Piece p) {
    String why = takeBackRefusal(gm, p);
    if (ccue.ui.OrderedClick.judge(false, why == null) == ccue.ui.OrderedClick.Verdict.REFUSE) {
      if (panel != null) panel.flash(I18n.t("ui.order.keeps", I18n.piece(gm, p), why));
      repaint(); return;
    }
    int id = p.id; long hs = gm.historySize(); Hex hx = p.hex;
    Runnable go = () -> {
      Game g2 = g(); Piece q = g2 == null ? null : g2.piece(id); Decision d2 = g2 == null ? null : g2.decision();
      if (q == null || !q.ordered || q.hex == null || !q.hex.equals(hx) || g2.historySize() != hs || d2 == null || d2.kind != Kind.ORDER) { repaint(); return; }
      toggleOrder(q);
      Game g3 = g(); Piece q3 = g3 == null ? null : g3.piece(id);
      if (panel != null && q3 != null && !q3.ordered) panel.flash(I18n.t("ui.order.takenBack", I18n.piece(g3, q3)));
      repaint();
    };
    if (isShowing()) { takeBack.start(id, go); repaint(); } else go.run();
  }
  /** Why the rules keep this piece's order now (the engine's own words, tried on a copy), or null when it may be taken back. */
  String takeBackRefusal(Game gm, Piece p) {
    try {
      Game t = gm.quickCopy(); if (t == null) return null;
      t.apply(new Action(Action.Type.UNORDER, String.valueOf(p.id)));
      return t.piece(p.id).ordered ? I18n.t("ui.order.rulesKeep") : null;
    } catch (IllegalArgumentException ex) { return I18n.err(gm, ex); }
    catch (RuntimeException ex) { return null; }
  }
  /** A click on one of the player's own pieces that the ordering cannot take: say why, never a silent click (core row
   *  "No silent clicks while ordering"). */
  void whyNotOrdered(Game gm, Decision d, Piece p) {
    if (p == null || panel == null || d == null || p.side != d.side || c == null || !c.canAct(d.side)) return;
    String why;
    try {
      Game t = gm.quickCopy(); if (t == null) return;
      t.apply(new Action(Action.Type.ORDER, String.valueOf(p.id)));
      why = I18n.t("ui.order.notThisCard");
    } catch (IllegalArgumentException ex) { why = I18n.err(gm, ex); }
    catch (RuntimeException ex) { return; }
    panel.flash(I18n.t("ui.order.cannot", I18n.piece(gm, p), why));
  }
  /** The last click that took an order back: {piece, history size before it, when}. A double-click's first click on an
   *  ordered unit takes its order back (and, in a Take Command chain, the orders of the units it brought); the second click
   *  then puts it all back as it was before ending the ordering (Mark, 19 Nov 2026, Schleiz [t4.4.142]). */
  long[] unorderClick;
  /** Ordered besides the Command card (Leader Bonus Orders, or a special rule) in a game with FIX_1111C: its order cannot
   *  be taken back (Orders refuses the UNORDER). Older games behave as before. */
  static boolean staysOrdered(Game gm, Piece p) { return gm != null && p != null && p.ordered && p.extraOrder && p.orderCard == null && gm.option(Game.FIX_1111C); }
  /** The target of the attack this player has just clicked to roll: its die is no longer drawn there. */
  String rollClicked;
  /** Confirmed rolls: where the click that set up the attack was, until the pointer moves away from it. A click on the
   *  target's die is Ready only once it has (Mark, 19 Nov 2026: "providing the pointer has moved there since the click
   *  that establish the target (ie avoid an accidental double click)"). */
  Point readyFrom;
  void attack(int att, Hex h) {
    rollClicked = h.toString(); readyFrom = new Point(lastMouse);
    List<String> args = new ArrayList<>(Arrays.asList(String.valueOf(att), h.toString()));
    for (Integer id : cacChosen) args.add(String.valueOf(id));
    selected = null; pendingTarget = null; cacChosen.clear();
    act(new Action(Action.Type.ATTACK, args.toArray(new String[0])));
  }
  void bonusAttack(Hex h) {
    rollClicked = h.toString(); readyFrom = new Point(lastMouse);
    List<String> args = new ArrayList<>(); args.add(h.toString());
    for (Integer id : cacChosen) args.add(String.valueOf(id));
    pendingTarget = null; cacChosen.clear();
    act(new Action(Action.Type.BONUS_ATTACK, args.toArray(new String[0])));
  }
  /** Mother Russia: the ways to reach the unit or hex clicked from the current choice (a die, the Flag's choice, then the
   *  piece or hex), each the actions to send; tried on a copy of the game. */
  static void mrRoutes(Game gm, List<Action> so, Piece u, Hex h, List<List<Action>> out, int depth) {
    if (depth > 3) return;
    Game t;
    try { t = gm.tryOn(so); } catch (RuntimeException ex) { return; }   // a quick copy per route, not a replay of the game
    Decision d = t.decision(); if (d == null) return;
    if (d.kind == Kind.RESPOND && d.msg != null && (d.msg.key.equals("prompt.motherRussiaNext") || d.msg.key.equals("prompt.motherRussiaFlag"))) {
      for (String o : d.options) { List<Action> n = new ArrayList<>(so); n.add(new Action(Action.Type.RESPOND, o)); mrRoutes(gm, n, u, h, out, depth + 1); }
    } else if (!so.isEmpty() && d.kind == Kind.SELECT_PIECE && u != null && d.pieces.contains(u.id)) {
      List<Action> n = new ArrayList<>(so); n.add(new Action(Action.Type.SELECT_PIECE, String.valueOf(u.id))); out.add(n);
    } else if (!so.isEmpty() && d.kind == Kind.SELECT_HEX && h != null && d.hexes.contains(h)) {
      List<Action> n = new ArrayList<>(so); n.add(new Action(Action.Type.SELECT_HEX, h.toString())); out.add(n);
    }
  }
  /**
   * v4's piece keys in the v4 profile (CCN 5.2 audit fix 2), on the unit under the pointer: Ctrl+O order (or take the
   * order back), Ctrl+A the attacker, Ctrl+T the target, Alt+A artillery added to the attack, Ctrl+U out of square,
   * Ctrl+V (and F6) the attack being set up cancelled. Each is the click the rules allow there, made as that click; null
   * when it acted, else the note to show.
   */
  /** v4's Attacker or Target counter dropped at this point on the screen: v4's Ctrl+A or Ctrl+T on the hex there. Null
   *  when it acted (or was dropped off the battlefield), else the note to show. */
  String dropV4Counter(boolean attacker, Point screen) {
    if (!isShowing()) return null;
    Point p = new Point(screen); SwingUtilities.convertPointFromScreen(p, this);
    if (!new Rectangle(getSize()).contains(p) || hexAt(p) == null) return null;
    lastMouse = p;
    return v4Key(attacker ? KeyEvent.VK_A : KeyEvent.VK_T, false);
  }
  /** v4's Attacker and Target counters on the attack being set up here, or declared (both players see a declared one):
   *  the v4 style only. Drawn at the unit's upper left, as v4 placed its markers. */
  void paintV4Counters(Graphics2D g) {
    if (!GamePanel.v4Keys()) return;
    Game gm = g(); if (gm == null) return;
    Hex attHex = null, tgtHex = null;
    Object[] bp = gm.battleInProgress();
    if (bp != null) { Piece a = gm.piece((Integer) bp[0]); attHex = a == null || a.gone ? null : a.hex; tgtHex = (Hex) bp[1]; }
    else {
      Decision d = gm.decision();
      if (d != null && (d.kind == Kind.COMBAT || d.kind == Kind.BONUS_ATTACK) && c.canAct(d.side)) {
        Piece a = selected != null ? gm.piece(selected) : d.kind == Kind.BONUS_ATTACK && !d.pieces.isEmpty() ? gm.piece(d.pieces.get(0)) : null;
        attHex = a == null || a.gone ? null : a.hex; tgtHex = pendingTarget;
      }
    }
    double sz = R * 0.62;
    for (int i = 0; i < 2; i++) {
      Hex h = i == 0 ? attHex : tgtHex; BufferedImage im = Art.get(i == 0 ? "v4_attacker.png" : "v4_target.png");
      if (h == null || im == null) continue;
      Point2D c0 = centre(h); double x = c0.getX() - R * 0.55, y = c0.getY() - R * 0.55;
      Graphics2D ga = anchored(g, x, y);
      ga.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      ga.drawImage(im, (int) (x - sz / 2), (int) (y - sz / 2), (int) sz, (int) sz, null); ga.dispose();
    }
  }
  String v4Key(int k, boolean alt) {
    Game gm = g(); Decision d = gm == null ? null : gm.decision();
    if (d == null || !c.canAct(d.side)) return I18n.t("ui.v4keys.notYourTurn");
    Hex h = hexAt(lastMouse);
    Piece u = h == null ? null : gm.unitAt(h), l = h == null ? null : gm.leaderAt(h);
    MouseEvent at = new MouseEvent(this, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, lastMouse.x, lastMouse.y, 1, false, MouseEvent.BUTTON1);
    if (alt && k == KeyEvent.VK_A) {   // artillery added to the attack being set up
      boolean ok = false;
      if (d.kind == Kind.COMBAT && selected != null && u != null)
        ok = pendingTarget != null ? supportCandidatesNow(gm, gm.piece(selected), pendingTarget).contains(u.id) : prePartners(gm, gm.piece(selected), cacChosen).contains(u.id);
      if (d.kind == Kind.BONUS_ATTACK && u != null) ok = caPartners(gm, gm.piece(d.pieces.get(0)), pendingTarget != null ? Collections.singletonList(pendingTarget) : d.hexes, cacChosen).contains(u.id);
      if (!ok) return I18n.t("ui.v4keys.addArtillery");
      click(h, at); return null;
    }
    switch (k) {
      case KeyEvent.VK_O: {
        if (d.kind != Kind.ORDER) return I18n.t("ui.v4keys.orderWhen");
        boolean ok = (u != null && u.side == d.side && (d.pieces.contains(u.id) || u.ordered)) || (l != null && l.side == d.side && (d.pieces.contains(l.id) || l.ordered));
        if (!ok) return I18n.t("ui.v4keys.orderNot");
        click(h, at); return null;
      }
      case KeyEvent.VK_A: {
        if (d.kind != Kind.COMBAT) return I18n.t("ui.v4keys.attackWhen");
        if (u == null || !d.pieces.contains(u.id) || !c.canActPiece(u)) return I18n.t("ui.v4keys.attackerNot");
        if (selected != null && selected == u.id) return null;   // already the attacker (a click would put it down)
        click(h, at); return null;
      }
      case KeyEvent.VK_T: {
        boolean ok = (d.kind == Kind.COMBAT && selected != null && h != null && Combat.targets(gm, gm.piece(selected)).contains(h))
            || (d.kind == Kind.BONUS_ATTACK && h != null && d.hexes.contains(h));
        if (!ok) return I18n.t(d.kind == Kind.COMBAT && selected == null ? "ui.v4keys.attackerFirst" : "ui.v4keys.targetNot");
        click(h, at); return null;
      }
      case KeyEvent.VK_U: {
        if (d.kind != Kind.MOVE || u == null || !u.inSquare() || !u.ordered || u.side != d.side || u.moved != 0 || u.moveDone) return I18n.t("ui.v4keys.unsquare");
        click(h, at); return null;
      }
      case KeyEvent.VK_V: {   // the attack being set up cancelled; a marked attack not yet rolled, No Battle
        if ((d.kind == Kind.COMBAT || d.kind == Kind.BONUS_ATTACK) && (selected != null || pendingTarget != null || !cacChosen.isEmpty())) {
          if (d.kind == Kind.COMBAT) selected = null;
          pendingTarget = null; cacChosen.clear(); pickedInCombat = null; repaint(); panel.refresh();
          return I18n.t("ui.v4keys.cancelled");
        }
        if (panel.answerKey(KeyEvent.VK_N)) return null;
        return I18n.t("ui.v4keys.nothingToCancel");
      }
      default: return null;
    }
  }
  // ---------------------------------------------------------------- point-and-click retreats (core "Flags on the battlefield")
  private String flagKey; private Map<Hex, Object[]> flagMap = Collections.emptyMap();
  /** The key of the flags question whose hexes are known (tests wait for it). */
  volatile String flagReady;
  /**
   * For the player's own flags question: each hex the unit could end on, as {flags ignored (-1: retreat in full, the hex
   * itself answers), the way there, Stay, a lone Leader there (the retreat stops), Iron Will counters spent}. Worked out
   * by the engine's own retreat rules, each number of flags tried on a copy of the game off the event thread; the hexes
   * light up when they are known. A square, and anything unexpected: no hexes, the buttons stay.
   */
  Map<Hex, Object[]> flagEnds() {
    Game gm = g(); Decision d = gm == null ? null : gm.decision();
    if (d == null || d.kind != Kind.IGNORE_FLAGS || film || panel == null || !c.canAct(d.side) || d.pieces.isEmpty() || d.options.contains("SQUARE")) return Collections.emptyMap();
    final int unit = d.pieces.get(0); Piece pu = gm.piece(unit); if (pu == null || pu.hex == null || pu.inSquare()) return Collections.emptyMap();
    String key = System.identityHashCode(gm) + "#" + gm.historySize() + "#" + unit;
    if (key.equals(flagKey)) return flagMap;
    flagKey = key;
    // in full (no flag ignored, or only those it must): the engine's routes, at once
    final Hex at = pu.hex;
    Map<Hex, Object[]> now = new LinkedHashMap<>();
    for (Map.Entry<Hex, List<Hex>> e : gm.retreatRoutes().entrySet()) if (!e.getKey().equals(at) && d.hexes.contains(e.getKey()))
      now.put(e.getKey(), new Object[] { -1, new ArrayList<>(e.getValue()), false, leaderStop(gm, pu, e.getKey()), 0 });
    flagMap = now;
    int free = d.max; for (String o : d.options) if (o.startsWith("FREE:")) free = Integer.parseInt(o.substring(5));
    int lo = 1; for (String o : d.options) if (o.startsWith("MIN:")) lo = Math.max(1, Integer.parseInt(o.substring(4)));
    final int max = d.max, fr = free, lo0 = lo;
    final List<String> h = new ArrayList<>(gm.encodedHistory()); final Scenario sc = gm.scenario;
    Thread t = new Thread(() -> {
      Map<Hex, Object[]> m = new LinkedHashMap<>();
      try {
        // the free answers first, most flags first (it can lose no more blocks), then those that spend Iron Will
        List<Integer> ks = new ArrayList<>();
        for (int k = Math.min(fr, max); k >= lo0; k--) ks.add(k);
        for (int k = Math.max(fr + 1, lo0); k <= max; k++) ks.add(k);
        Game base = Game.replay(sc, h);
        for (int k : ks) {
          if (k > fr) for (Map.Entry<Hex, Object[]> e : now.entrySet()) m.putIfAbsent(e.getKey(), e.getValue());   // in full, before any Iron Will is spent
          Game cp;
          try { cp = base.tryOn(Collections.singletonList(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(k)))); } catch (RuntimeException ex) { continue; }
          Decision x = cp.decision(); Piece q = cp.piece(unit);
          if (q == null || q.gone || q.hex == null) continue;
          if (x != null && x.kind == Kind.RETREAT && !x.pieces.isEmpty() && x.pieces.get(0) == unit) {   // a retreat with a choice: each end and its way
            for (Map.Entry<Hex, List<Hex>> e : cp.retreatRoutes().entrySet()) if (x.hexes.contains(e.getKey()) && !m.containsKey(e.getKey()))
              m.put(e.getKey(), new Object[] { k, new ArrayList<>(e.getValue()), false, leaderStop(base, base.piece(unit), e.getKey()), Math.max(0, k - fr) });
          } else if (x != null && x.kind == Kind.IGNORE_FLAGS && !x.pieces.isEmpty() && x.pieces.get(0) == unit) {
            continue;   // asked again (a card's pause): not a hex
          } else if (!m.containsKey(q.hex)) {   // no choice to make: where the retreat took it, or Stay
            boolean stay = q.hex.equals(at);
            m.put(q.hex, new Object[] { k, new ArrayList<Hex>(), stay, !stay && leaderStop(base, base.piece(unit), q.hex), Math.max(0, k - fr) });
          }
        }
        for (Map.Entry<Hex, Object[]> e : now.entrySet()) m.putIfAbsent(e.getKey(), e.getValue());
      } catch (RuntimeException ex) { m.clear(); m.putAll(now); }
      SwingUtilities.invokeLater(() -> { if (key.equals(flagKey)) { flagMap = m; flagReady = key; repaint(); if (panel != null) panel.refreshPrompt(); } });
    }, "flag-ends");
    t.setDaemon(true); t.start();
    return flagMap;
  }
  /** A lone Leader of the unit's side on the hex: a retreat onto it stops there (Mark, 1 Dec 2026). */
  static boolean leaderStop(Game gm, Piece u, Hex h) {
    if (u == null) return false;
    Piece l = gm.leaderAt(h);
    return l != null && l.side == u.side && gm.unitAt(h) == null;
  }
  /** A lit end hex clicked: the flags it needs ignored, then the whole way there. */
  void flagClick(Decision d, Hex h, Object[] end) {
    int k = (Integer) end[0];
    if (!d.pieces.isEmpty()) { chosenRetreat = d.pieces.get(0); chosenAt = Clock.now(); }
    if (k < 0) { act(new Action(Action.Type.RETREAT, h.toString())); return; }
    act(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(k)));
    Game gm = g(); Decision x = gm == null ? null : gm.decision();
    if (x != null && x.kind == Kind.RETREAT && x.hexes.contains(h) && !d.pieces.isEmpty() && !x.pieces.isEmpty() && x.pieces.get(0).equals(d.pieces.get(0)))
      act(new Action(Action.Type.RETREAT, h.toString()));
  }
  /** The lit end hexes' labels (Stay, Join Leader, the flags ignored with Iron Will when it is spent), and the way to the
   *  hex pointed at. */
  /** The retreat hexes' labels, drawn after the pieces so no unit or its card covers them (Mark's screenshot, 1 Dec 2026:
   *  "Stay" under a Guard Heavy Cavalry's card; core standard "Flags on the battlefield"). */
  void paintFlagEndsTop(Graphics2D g) {
    if (g() == null || hintsOff()) return;
    Decision d = g().decision();
    if (d == null || d.kind != Kind.IGNORE_FLAGS || !c.canAct(d.side)) return;
    Map<Hex, Object[]> ends = flagEnds();
    if (!ends.isEmpty()) paintFlagEnds(g, d, ends);
  }
  void paintFlagEnds(Graphics2D g0, Decision d, Map<Hex, Object[]> ends) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    Piece u = d.pieces.isEmpty() ? null : g().piece(d.pieces.get(0));
    Object[] he = hover == null ? null : ends.get(hover);
    if (he != null && u != null && u.hex != null && !Boolean.TRUE.equals(he[2])) {
      @SuppressWarnings("unchecked") List<Hex> way = (List<Hex>) he[1];
      Path2D line = new Path2D.Double(); Point2D p0 = centre(u.hex); line.moveTo(p0.getX(), p0.getY());
      for (Hex w : way) { Point2D q = centre(w); line.lineTo(q.getX(), q.getY()); }
      if (way.isEmpty() || !way.get(way.size() - 1).equals(hover)) { Point2D q = centre(hover); line.lineTo(q.getX(), q.getY()); }
      g.setColor(new Color(120, 60, 0, 210)); g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] { 2, 10 }, 0)); g.draw(line);
    }
    Font f = new Font("SansSerif", Font.BOLD, Math.max(10, (int) Math.round(R * 0.30)));
    g.setFont(f); FontMetrics fm = g.getFontMetrics();
    for (Map.Entry<Hex, Object[]> e : ends.entrySet()) {
      Object[] v = e.getValue(); int k = (Integer) v[0], iw = (Integer) v[4];
      // Stay is the flags all ignored: the official mark and its count, like the others (Mark, 1 Dec 2026: "the 'stay' logo
      // for ignoring flags prob needs to actually be a flag ignore logo like the others")
      boolean stay = Boolean.TRUE.equals(v[2]);
      String txt = stay && k <= 0 ? I18n.t("ui.retreat.stay") : !stay && Boolean.TRUE.equals(v[3]) ? I18n.t("ui.retreat.leader") : k > 0 ? "\u00d7" + k : null;
      boolean flag = k > 0 && (stay || !Boolean.TRUE.equals(v[3]));
      if (txt == null) continue;
      Point2D ct = centre(e.getKey());
      // the dice labels' look (core HexLabel; Mark, 1 Dec 2026: "Make them look nice like the dice icon boxes look nice"),
      // every label at the top of its hex (Stay too)
      java.awt.Image lead = flag ? (ccue.ui.PromptKit.ignoreFlagArt() != null ? ccue.ui.PromptKit.ignoreFlagArt() : crossedFlagImage()) : null;
      java.awt.Image tail = iw > 0 ? Art.get("counter_IW.png") : null;
      double h = R * 0.40;
      ccue.ui.HexLabel.paint(g, ct.getX(), ct.getY() - R * 0.80, h, lead, txt, tail);
    }
    g.dispose();
  }
  /** The Army Reference Card's "May Ignore" mark: a black flag with a red cross. */
  /** The drawn stand-in for the "May Ignore" mark, as an image (when the official art is missing). */
  static java.awt.Image crossedFlagImage() {
    BufferedImage im = new BufferedImage(48, 48, BufferedImage.TYPE_INT_ARGB); Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); paintCrossedFlag(g, 2, 2, 44); g.dispose(); return im;
  }
  static void paintCrossedFlag(Graphics2D g, int x, int y, int s) {
    java.awt.Image art = ccue.ui.PromptKit.ignoreFlagArt();   // the official mark (Mark, 1 Dec 2026: "use the official GMT ignore flag icon please")
    if (art != null) {
      Object was = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.drawImage(art, x, y, s, s, null);
      if (was != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, was);
      return;
    }
    g.setColor(Color.BLACK); g.setStroke(new BasicStroke(Math.max(1f, s / 10f)));
    g.drawLine(x + s / 5, y, x + s / 5, y + s);
    Path2D fl = new Path2D.Double(); fl.moveTo(x + s / 5.0, y); fl.lineTo(x + s * 0.95, y + s * 0.25); fl.lineTo(x + s / 5.0, y + s * 0.5); fl.closePath(); g.fill(fl);
    g.setColor(new Color(0xd0201a)); g.setStroke(new BasicStroke(Math.max(1.5f, s / 7f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.drawLine(x, y + s / 8, x + s, y + s * 7 / 8); g.drawLine(x + s, y + s / 8, x, y + s * 7 / 8);
  }
  void act(Action a) {
    takeBack.cancel();
    if (a.type != Action.Type.SETTING && c.stepWaiting() != null) return;   // the last step is still being answered
    // the attacker passing the last choice before the roll: that is the click that rolls, so the die goes now
    Decision d0 = g() == null ? null : g().decision(); Object[] ip = g() == null ? null : g().battleInProgress();
    Piece by = ip == null ? null : g().piece((Integer) ip[0]);
    if (by != null && d0 != null && d0.kind == Kind.RESPOND && d0.side == by.side && a.type == Action.Type.RESPOND && "PASS".equals(a.arg(0))) rollClicked = String.valueOf(ip[1]);
    try { c.act(a); } catch (IllegalArgumentException ex) { panel.refused(I18n.err(g(), ex)); }
    panel.refresh();
  }
  JMenuItem item(String s, Runnable r) { JMenuItem i = new JMenuItem(s); i.addActionListener(ev -> r.run()); return i; }
  JMenuItem check(String s, boolean on, Runnable r) { JCheckBoxMenuItem i = new JCheckBoxMenuItem(s, on); i.addActionListener(ev -> r.run()); return i; }

  /** Right-click: information and umpire overrides. */
  void contextMenu(MouseEvent e, Hex h) {
    if (h == null) return;
    Game gm = g();
    JPopupMenu m = new JPopupMenu();
    JMenuItem title = new JMenuItem(I18n.place(gm, h)); title.setEnabled(false); m.add(title);
    Piece au = gm.unitAt(h);
    Piece lh = gm.leaderAt(h);   // a Leader of Honor: his Personality card
    if (lh != null && panel.cards.has(lh.id)) m.add(item(I18n.t("ui.pc.open", I18n.piece(gm, lh)), () -> panel.cards.open(lh.id)));
    if (au != null) m.add(item(I18n.t(aids.contains(au.id) ? "ui.board.hideAid" : "ui.board.showAid"), () -> { if (!aids.remove(au.id)) aids.add(au.id); repaint(); }));
    // Manual (#282 stage 2): a lost unit or Leader brought back onto this hex, at its full strength
    if (panel != null) {
      JMenu back = new JMenu(I18n.t("ui.manual.bringBack"));
      for (Piece p : gm.pieces()) if (p.gone && gm.manual(p.side) && (c.canAct(p.side) || manualAll(gm)) && (p.isLeader() ? gm.leaderAt(h) == null : au == null))
        back.add(item(I18n.piece(gm, p), () -> recall(p, h)));
      if (back.getItemCount() > 0) m.add(back);
    }
    // the movement phase: an order not yet used taken back (spare orders), now that a second click no longer does it
    { Decision dm = gm.decision();
      if (dm != null && dm.kind == Kind.MOVE && c.canAct(dm.side) && !myManual())
        for (Piece p : new Piece[] { gm.unitAt(h), gm.leaderAt(h) })
          if (p != null && gm.lateUnorderable().contains(p.id) && c.canActPiece(p))
            m.add(item(I18n.t("ui.board.cancelOrder", I18n.piece(gm, p)), () -> {
              if (Integer.valueOf(p.id).equals(selected)) selected = null;
              if (Integer.valueOf(p.id).equals(pendingId)) { pendingId = null; pendingHex = null; }
              act(new Action(Action.Type.UNORDER, String.valueOf(p.id)));
              if (panel != null) panel.flash(I18n.t("ui.board.lateUnordered", I18n.piece(g(), g().piece(p.id))));
              repaint(); }));
    }
    for (Piece p : new Piece[] { gm.unitAt(h), gm.leaderAt(h) }) {
      if (p == null || !(c.canAct(Side.TOP) || c.canAct(Side.BOTTOM))) continue;
      String id = String.valueOf(p.id);
      // the override key held (Ctrl, Cmd on the Mac; Mark, 20 Nov 2026: "right-click commands will be as now and rules
      // policed but the same modifier key will allow override"): the same v4 commands, each logged with its reason
      boolean ov = overrideKey(e) && c.canAct(p.side) && !gm.manual(p.side);
      if (gm.manual(p.side) && (c.canAct(p.side) || manualAll(gm)) || ov) {   // Manual (#282; MANUAL_ALL: either player, any piece, Czarnowo 17 Nov 2026): the v4 commands, at the top of the menu, each a logged move
        m.addSeparator();
        if (ov) { JMenuItem oh = new JMenuItem(I18n.t("ui.override.menuHead", I18n.piece(gm, p))); oh.setEnabled(false); m.add(oh); }
        if (!p.isLeader()) {
          if (p.blocks > 1) m.add(item(I18n.t("ui.manual.takeHit"), () -> panel.overrideWithReason("BLOCKS", id, String.valueOf(p.blocks - 1))));
          if (p.blocks < p.type.blocks) m.add(item(I18n.t("ui.manual.recoverHit"), () -> panel.overrideWithReason("BLOCKS", id, String.valueOf(p.blocks + 1))));
          if (p.arm() == Arm.INFANTRY) m.add(item(I18n.t(p.inSquare() ? "ui.board.takeOutOfSquare" : "ui.board.formSquare"), () -> panel.overrideWithReason("SQUARE", id, p.inSquare() ? "0" : "1")));
        }
        m.add(item(I18n.t(p.ordered ? "ui.manual.unorder" : "ui.manual.order"), () -> panel.overrideWithReason("ORDERED", id, p.ordered ? "0" : "1")));
        m.add(item(I18n.t("ui.manual.moveTo"), () -> { overrideMovePiece = id; panel.flash(I18n.t("ui.board.clickToPlace", I18n.piece(gm, p))); }));
        if (!p.isLeader() && p.hex != null) m.add(item(I18n.t("ui.manual.attack"), () -> { manualAttacker = p.id; panel.flash(I18n.t("ui.manual.pickTarget", I18n.piece(gm, p))); }));
        m.add(item(I18n.t("ui.manual.eliminate"), () -> panel.overrideWithReason("REMOVE", id)));
        if (rulesOffTools()) {
          m.add(item(I18n.t("ui.rulesOff.elimTrack", I18n.side(gm, p.side.other())), () -> panel.overrideWithReason("ELIM", id)));
          JMenu mk = new JMenu(I18n.t("ui.rulesOff.markers"));   // markers and counters set by hand (Mark, 17 Nov 2026)
          if (!p.isLeader() && p.nation == Nation.RUSSIAN && (p.type.code.equals("LN") || p.type.code.equals("LT")))
            mk.add(check(I18n.t("ui.rulesOff.paper"), p.paperMarker, () -> panel.overrideWithReason("MARKER", "PAPER", id, p.paperMarker ? "0" : "1")));
          if (mk.getItemCount() > 0) m.add(mk);
        }
        continue;
      }
      // the old umpire overrides are gone (#282 stage 3): changes outside the rules are made in Manual (More… › Manual);
      // old saves and logs keep their override actions, and the engine still plays them
    }
    if (rulesOffTools()) {   // the hex's field works, by hand
      m.addSeparator();
      if (gm.board.hasFieldWorks(h)) m.add(item(I18n.t("ui.rulesOff.fwOff"), () -> panel.overrideWithReason("MARKER", "FW", h.toString(), "0")));
      else for (Side fs : Side.values()) m.add(item(I18n.t("ui.rulesOff.fwOn", I18n.side(gm, fs)), () -> panel.overrideWithReason("MARKER", "FW", h.toString(), "1", fs.name())));
    }
    if (m.getComponentCount() > 1 || true) m.show(this, e.getX(), e.getY());
  }
  /** Spare orders (LATE_ORDERS), a click in the movement phase: on the unit (or Leader) that has just moved, its move is
   *  taken back (an undo, within Undo's limits) and it is picked up again; on a unit not yet ordered that the card can
   *  still order, it is ordered and picked up. True if the click was used. */
  boolean lateClick(Game gm, Decision d, Piece u, Piece l, Hex h, MouseEvent e) {
    if (!gm.lateFlex()) return false;
    int ro = gm.reopenable();
    if (ro >= 0 && ((u != null && u.id == ro) || (l != null && l.id == ro)) && c.canUndo() && c.canActPiece(gm.piece(ro))) {
      String name = I18n.piece(gm, gm.piece(ro));
      c.requestUndo();
      Game ng = g(); Decision nd = ng == null ? null : ng.decision();
      if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(ro)) { selected = ro; pendingHex = null; pendingId = null; }
      if (panel != null) { panel.flash(I18n.t("ui.board.moveReopened", name)); panel.refresh(); }
      repaint(); return true;
    }
    Piece op = latePick(gm, d, u, l, h, e);
    if (op == null || op.ordered || !gm.lateOrderable().contains(op.id) || !c.canActPiece(op)) return false;
    act(new Action(Action.Type.ORDER, String.valueOf(op.id)));
    pickUp(op.id); return true;
  }
  /** The piece a click means for a spare order: the Leader when his own figure is clicked, else the unit. */
  /** The unit whose "no battle dice" reason was just shown in the combat phase: a second click on it opens movement (#195). */
  int noDiceWarned = -1;
  Piece latePick(Game gm, Decision d, Piece u, Piece l, Hex h, MouseEvent e) {
    if (l != null && l.side == d.side && (u == null || (e != null && onLeader(h, e) && u.side == l.side))) return l;
    return u != null && u.side == d.side ? u : null;
  }
  /** After a spare order or movement opened again: the piece picked up to move, when it can. */
  void pickUp(int id) {
    Game ng = g(); Decision nd = ng == null ? null : ng.decision();
    if (nd != null && nd.kind == Kind.MOVE && nd.pieces.contains(id)) { selected = id; pendingHex = null; pendingId = null; }
    if (panel != null && ng != null) { panel.flash(I18n.t("ui.board.lateOrdered", I18n.piece(ng, ng.piece(id)))); panel.refresh(); }
    repaint();
  }
}

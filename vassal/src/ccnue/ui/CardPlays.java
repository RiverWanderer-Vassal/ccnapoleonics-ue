// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccnue.engine.At;
import ccnue.engine.Board;
import ccnue.engine.Board.Flank;
import ccnue.engine.Board.Hex;
import ccnue.engine.Card;
import ccnue.engine.Game;
import ccnue.engine.Piece;
import ccnue.engine.Tactician;
import ccnue.ui.ViewOptions.Opt;
import ccue.ui.CardLanding;
import ccue.ui.ProjectingGraphics;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;

/**
 * Cards played, on the battlefield (#157, #177; Mark, 9 and 10 Nov 2026).
 * <ul>
 * <li>A Command card played comes in from its player's edge and lands, large, over the section it orders (the middle of
 *     the battlefield for a card that orders more than one section or none); clicked, it flies to its place in the In
 *     Play area (Mark, 17 Dec 2026; {@link #flights}), or, where that area is not beside it, off toward its player's edge. A new turn sends it
 *     off too. Counter-attack lands overprinted with the card it became, over that card's section. It waits there for its
 *     viewer to acknowledge it: a click, or a drag onto the decks window (the card table), puts it on the played pile; a
 *     drag elsewhere moves it aside, off the units being ordered, and it stays where it is dropped. A card this screen's
 *     player plays from the hand's own window is not landed on his battlefield ({@link #ownWindow}).</li>
 * <li>A Tactician card played comes in the same way, is held a moment, then shrinks onto the unit or Leader it was played
 *     on, where it stays until its dice are rolled (played in combat) or until the turn ends (played as units are ordered
 *     or move, #168); a card played on no piece goes off again. The piece's hover says, for the rest of the turn, which
 *     card it has had.</li>
 * </ul>
 * Only what the rules make public is shown: the cards come from the log lines that name them as they are played (Command
 * cards played, Tactician cards played face up). A card in a hand, a Tactician card paid face down or a Dispatch is never
 * named there, so never shown. With the Animation view option off nothing moves: a Command card is simply shown where it
 * landed until clicked, and Tactician cards are not shown. The timer runs only while something moves.
 */
final class CardPlays extends CardLanding<Side, CardPlays.Play> {
  /** A CCN card on its way, landed, or leaving: the core play with the card it is. */
  static final class Play extends CardLanding.Play<Side> {
    final Card card; final Tactician tac;
    /** The section it lands over (null: the middle), and the card that decides it (Counter-attack: the card it became). */
    Flank flank; Card sectionCard;
    Play(BufferedImage im, Side side, boolean command, Card card, Tactician tac) { super(im, side, command); this.card = card; this.tac = tac; }
    boolean done(long now, Game g) { return done(now, g == null ? -1 : g.rolls.size()); }
  }

  final BoardCanvas bc;
  /** The game and log lines already seen. */
  Game seenGame; int seenLog = -1, seenHist = -1;

  CardPlays(BoardCanvas bc) { this.bc = bc; CardLanding.time = Clock::now; }   // the film clock while a video is made

  // ---------------------------------------------------------------- the board's answers (core CardLanding)

  @Override protected double boardW() { return bc.boardW(); }
  @Override protected double boardH() { return bc.boardH(); }
  @Override protected double hexR() { return BoardCanvas.R; }
  /** Its player's edge on this screen: down (true) for the side seen at the bottom. */
  @Override protected boolean down(Side s) { return (s == Side.BOTTOM) != bc.flipped; }
  @Override protected Color sideColor(Side s) { return bc.sideColor(s); }
  @Override protected double placeX(Play p, Set<Long> used) { Game g = bc.g(); return g == null ? bc.boardW() / 2 : placeX(g, p, used); }
  @Override protected Point2D pieceCentre(Play p) {
    Game g = bc.g(); Piece pc = g == null || p.pieceId < 0 ? null : g.piece(p.pieceId);
    return pc != null && !pc.gone && pc.hex != null ? bc.centre(pc.hex) : null;
  }
  @Override protected Shape pieceRing(Point2D c) { return bc.hexPath(c, BoardCanvas.R * 0.92); }
  /** Tilted, the outline and the line to it lie on the board, as the rings of a card being chosen do (#226). */
  @Override protected Graphics2D onBoardPlane(Graphics2D g) {
    return bc.tiltRaw != null ? new ProjectingGraphics((Graphics2D) bc.tiltRaw.create(), bc.tilt, ProjectingGraphics.Mode.PLANE) : super.onBoardPlane(g);
  }
  @Override protected int rolls() { Game g = bc.g(); return g == null ? -1 : g.rolls.size(); }
  @Override protected boolean animate() { return ViewOptions.on(Opt.ANIMATION); }
  @Override protected boolean hints() { return ViewOptions.on(Opt.CARD_HINTS); }
  @Override protected String acknowledgeText() { return I18n.t("ui.cardplay.acknowledge"); }
  @Override protected boolean film() { return bc.film; }
  @Override protected void repaint() { bc.repaint(); }
  @Override protected void repaintTable() { if (bc.panel != null) bc.panel.table.repaint(); }
  @Override protected Graphics2D anchored(Graphics2D g, double cx, double cy) { return BoardCanvas.anchored(g, cx, cy); }
  @Override protected boolean hits(Rectangle2D r, Point at) { return bc.hitsUpright(r, at.x, at.y); }
  @Override protected javax.swing.JComponent board() { return bc; }
  @Override protected Point2D toScreen(double x, double y) { return bc.toScreen(x, y); }
  @Override protected double scaleAt(Point2D b) { return bc.scaleAt(b); }
  @Override protected javax.swing.JComponent cornerTarget() { return bc.panel == null ? null : bc.panel.table; }
  @Override protected Rectangle cornerSlot(Play p) { Game g = bc.g(); return g == null || bc.panel == null ? null : bc.panel.table.slotOf(g, p.card); }
  /** A card played, on the battlefield: a third larger since 15 Nov 2026 (Mark: "increase the size of cards as they are played
   *  to the board"; the hands and the In Play area keep their size). */
  @Override protected void landed(Play p, Rectangle2D r) { if (p.card != null) lastX.put(p.card, r.getCenterX()); }
  @Override protected void paintFlights(Graphics2D g, Component on) { if (bc.g() == null || bc.panel == null || bc.film) return; super.paintFlights(g, on); }
  /** The last card taken from the Courier Rack still on the table, or null. */
  Play rackPlay() { Play r = null; for (Play p : plays) if (p.command && p.rack) r = p; return r; }

  // ---------------------------------------------------------------- following the log

  /** Called on refresh: the cards named as played in the log lines since the last call. Nothing is shown for lines
   *  already there when a game is opened, stepped through as a log, or jumped (an undo, a long catch-up of moves). */
  void update(Game g, boolean replaying) {
    if (g == null) return;
    List<Msg> lm = g.logMsgs(); int n = lm.size(), h = g.historySize();
    boolean jump = seenLog < 0 || replaying || n < seenLog || h < seenHist || h - seenHist > 3 || (g != seenGame && n < seenLog);
    if (jump) { if (n < seenLog || h < seenHist || replaying) { plays.removeIf(p -> p.localOpt == null || replaying); rects.clear(); } seenGame = g; seenLog = n; seenHist = h; return; }
    boolean anim = ViewOptions.on(Opt.ANIMATION);
    long now = now(), tacAt = now;
    for (Play p : plays) if (!p.command && p.offAt == 0) tacAt = Math.max(tacAt, p.t0 + STAGGER_MS);
    Map<Play, Integer> playedAt = new IdentityHashMap<>();
    for (int i = seenLog; i < n; i++) {
      Msg m = lm.get(i); Object[] a = m.args;
      switch (m.key) {
        case "log.turn": case "log.catchUpStart": case "log.catchUpEnd": sendOffAll(); break;
        case "log.initRoll": rollShownUntil = Math.max(rollShownUntil, now + BoardCanvas.rollStepMs()); break;   // the cards wait for it
        case "log.plays": case "log.rackTakes": case "log.mcgSubPlays":
          if (a.length > 1 && a[0] instanceof Side && a[1] instanceof Card) {
            command(g, (Side) a[0], (Card) a[1], now, anim);
            if (m.key.equals("log.rackTakes")) fromRack(last((Card) a[1]), now, anim);
          }
          break;
        case "log.gbOwnPlays":
          if (a.length > 2 && a[0] instanceof Side && a[2] instanceof Card) command(g, (Side) a[0], (Card) a[2], now, anim); break;
        case "log.epicPlaysIn": case "log.epicPlaysCic": case "log.epicPlaysAsIn": case "log.epicPlaysAsCic":   // EPIC_ONEPASS: one line, the card and where it goes
          if (a.length > 1 && a[0] instanceof Side && a[1] instanceof Card) {
            command(g, (Side) a[0], (Card) a[1], now, anim);
            Play p = last((Card) a[1]);
            if (p != null && a.length > 4 && a[4] instanceof Card) p.shown = CardFaces.layered(p.im, java.util.Collections.singletonList((Card) a[4]), null, true);   // a Counter-attack overprinted at once
            if (p != null && a.length > 3 && a[3] instanceof Flank) retarget(p, (Flank) a[3], null, now, anim);
            if (p != null && a[1] == g.rackTakenFirst()) fromRack(p, now, anim);
          }
          break;
        case "log.epicSection":   // a card that names no section: it goes over the one chosen for it
          if (a.length > 2 && a[1] instanceof Card && a[2] instanceof Flank) { Play p = last((Card) a[1]); if (p != null) retarget(p, (Flank) a[2], null, now, anim); } break;
        case "log.counterBecomes":   // overprinted with the card it became, over that card's section (#158)
          if (a.length > 0 && a[0] instanceof Card) {
            Play p = last(Card.COUNTER_ATTACK);
            if (p != null) { p.shown = CardFaces.layered(p.im, java.util.Collections.singletonList((Card) a[0]), null, true); retarget(p, sectionOf((Card) a[0]), (Card) a[0], now, anim); }
          }
          break;
        case "log.tacPlayed": case "log.tacDefault": case "log.tacPlayedAlone":
          if (a.length < 2 || !(a[0] instanceof Side) || !(a[1] instanceof Tactician)) break;
          int pid = a.length > 2 && a[2] instanceof At ? ((At) a[2]).id : -1;
          if (!anim) { Play here0 = localOn(pid, (Tactician) a[1]); if (here0 != null) { here0.localOpt = null; here0.rollsAt = g.rolls.size(); playedAt.put(here0, i); } break; }
          Play here = localOn(pid, (Tactician) a[1]);
          if (here != null) { here.localOpt = null; here.rollsAt = g.rolls.size(); playedAt.put(here, i); break; }   // set on its unit here already: it stays until the roll
          Play p = new Play(CardFaces.tactician((Tactician) a[1]), (Side) a[0], false, null, (Tactician) a[1]);
          if (p.im == null) break;
          p.pieceId = pid; p.shrink = pid >= 0 && m.key.equals("log.tacPlayed");
          p.ack = theirs((Side) a[0]);
          if (p.shrink && g.phase() == Game.Phase.COMBAT) { p.rollsAt = g.rolls.size(); playedAt.put(p, i); }   // on the unit until the dice are rolled
          else if (p.shrink) p.turnLong = true;   // played as units are ordered or move: on the piece for the rest of the turn
          p.t0 = tacAt; tacAt += STAGGER_MS;
          plays.add(p);
          break;
        default:
      }
    }
    // a card whose dice were thrown in the same step (no pause before the roll): rolled already
    for (Map.Entry<Play, Integer> e : playedAt.entrySet()) for (int j = e.getValue() + 1; j < n; j++) if (GamePanel.hasDice(lm.get(j))) { e.getKey().rolled = true; e.getKey().hold = HOLD_MS + BoardCanvas.rollStepMs(); break; }
    seenGame = g; seenLog = n; seenHist = h;
    if (!g.cardsBeingPlayed()) release(now);   // the turn's cards are all on the table: they go, in turn
    // a card kept on its unit until its dice: gone once they are rolled, even when nothing else is moving (the timer had
    // stopped, so it stayed until something else started it)
    plays.removeIf(p -> !p.command && p.rollsAt >= 0 && p.done(now, g));
    startTimer();
  }
  /** The card set on a unit here (waiting or played and kept), or null. */
  Play localOn(int pid, Tactician t) {
    for (Play p : plays) if (!p.command && p.kept() && p.pieceId == pid && p.tac == t && (p.localOpt != null || p.rollsAt >= 0)) return p;
    return null;
  }
  /**
   * The cards set on units on this screen (GamePanel's armed map, piece id -> option), as Plays: one set now flies in
   * from where it was in the hand (from, board coordinates; null: its player's edge), is shown, and shrinks onto its unit,
   * where it stays; one taken back, or reset by a change of combat, goes back to the hand (removed); one the window has
   * just played (justPlayed) is kept, waiting for its log line. With the Animation option off it is simply on its unit.
   */
  void syncLocal(Game g, Map<Integer, String> armed, Set<String> justPlayed, Point2D from) {
    if (g == null) return;
    long now = now(); boolean anim = ViewOptions.on(Opt.ANIMATION);
    plays.removeIf(p -> p.localOpt != null && p.rollsAt < 0 && !p.localOpt.equals(armed.get(p.pieceId)) && !justPlayed.contains(p.localOpt));
    for (Map.Entry<Integer, String> e : armed.entrySet()) {
      boolean have = false; for (Play p : plays) if (e.getValue().equals(p.localOpt) && p.pieceId == e.getKey()) have = true;
      if (have) continue;
      Piece pc = g.piece(e.getKey()); if (pc == null) continue;
      Tactician t; try { t = Tactician.valueOf(GamePanel.bare(e.getValue()).split(":")[1]); } catch (RuntimeException ex) { continue; }
      Play p = new Play(CardFaces.tactician(t), pc.side, false, null, t);   // (without its picture it is still kept: nothing is drawn)
      p.pieceId = e.getKey(); p.shrink = true; p.localOpt = e.getValue(); p.from = from;
      p.t0 = anim && from != null ? now : now - FLY_MS - HOLD_MS - SHRINK_MS - 1;
      plays.add(p);
    }
    startTimer();
  }
  void command(Game g, Side s, Card c, long now, boolean anim) {
    lastX.remove(c);   // where it stood last time is no guide to where it stands now (the corner's order: cornerX)
    // the other side's card has had its turn; the opponent's waits for this viewer's click, or goes when this viewer plays his
    // own (Mark, 16 Nov 2026, Corunna [t2.5.85]: "then show the current Command card(s), then stop after your own are played")
    for (Play p : plays) if (p.command && p.offAt == 0 && p.side != s && !p.auto && (!theirs(p.side) || mineOnline(s))) sendOff(p);
    if (plays.stream().anyMatch(p -> p.auto && p.side != s)) release(now);
    if (ownWindow(s)) return;   // played from the hand's own window on this screen: straight to the In Play area
    boolean auto = autoDiscard() || mineOnline(s) || bc.film;   // a film: nobody clicks, it goes by itself   // this player's own card, online: it goes by itself (Mark, 16 Nov 2026, Corunna [t1.2.23])
    if (auto && !anim) return;   // nothing moves: straight to the In Play area
    BufferedImage im = CardFaces.image(c); if (im == null) return;
    Play p = new Play(im, s, true, c, null);
    p.flank = sectionOf(c); p.sectionCard = c;
    p.t0 = anim ? now : now - FLY_MS;
    p.auto = auto;   // it waits for the turn's other cards (EPIC, Grand Battles) and any initiative roll: release()
    plays.add(p);
  }
  /** A card taken from the Courier Rack: in a film it waits in the rack while the rack slides in. */
  void fromRack(Play p, long now, boolean anim) {
    if (p == null) return;
    p.rack = true;
    if (filmIn && anim && rects.get(p) == null) p.t0 = now + RACK_IN_MS;
  }
  void retarget(Play p, Flank f, Card sc, long now, boolean anim) {
    if (Objects.equals(p.flank, f)) { if (sc != null) p.sectionCard = sc; return; }
    moveFrom(p, now, anim);   // not yet shown: it simply flies to its section; else from where it stands
    p.flank = f; if (sc != null) p.sectionCard = sc;
  }
  Play last(Card c) { for (int i = plays.size() - 1; i >= 0; i--) { Play p = plays.get(i); if (p.command && p.card == c && p.offAt == 0) return p; } return null; }
  /** The section a card orders (its player's view), or null for several or none: Take Command's own, a section card's one. */
  static Flank sectionOf(Card c) {
    if (c == null) return null;
    if (c.isTakeCommand()) return c.takeCommandFlank();
    if (!c.section) return null;
    Flank only = null; int k = 0;
    for (Flank f : Flank.values()) if (c.orders(f) != 0) { only = f; k++; }
    return k == 1 ? only : null;
  }
  /**
   * Mark, 10 Nov 2026 (#157): "the card is waiting to be acknowledged... Click or drag to the decks window to place on
   * played pile. This appearance on centre of board doesn't need to happen for the player who has the detached card play
   * window active/open." The detached card window is the hand's own window (GamePanel.handWin), from which this screen's
   * player plays his cards: a card he plays from it is not landed on his battlefield. Every other screen (the opponent,
   * observers), and his own when the hand is docked, shows it landed until acknowledged.
   */
  /** Solo and against the computer, with the Auto discard option (Mark, 11 Nov 2026, on by default): a Command card
   *  played lands, is held a moment, and goes to the In Play area by itself ({@link #release}); nobody else needs to see
   *  it acknowledged. Never with another person in the game ({@link Controller#soloScreen}). */
  boolean autoDiscard() { return ViewOptions.on(Opt.SOLO_AUTO_DISCARD) && bc.panel != null && bc.panel.c.soloScreen(); }
  /**
   * Who dismisses a Command card (Mark, 16 Nov 2026, Corunna [t1.2.23]: "dismiss of card by opponent is the key thing -
   * active player's card can disappear on its own"): at a table of two screens, the card the other player played stays
   * on this battlefield until this player clicks it (a new turn does not send it off), and this player's own goes by
   * itself once it has been seen. Solo and hot-seat are as before.
   */
  @Override protected boolean theirs(Side s) { return bc.panel != null && !bc.panel.c.soloScreen() && bc.panel.c.playerSide() != null && !bc.panel.c.canAct(s); }
  boolean mineOnline(Side s) { return bc.panel != null && !bc.panel.c.soloScreen() && bc.panel.c.playerSide() != null && bc.panel.c.canAct(s); }
  boolean ownWindow(Side s) { return bc.panel != null && bc.panel.handWin.isOpen() && bc.panel.c.canAct(s); }

  /** The x of a section's middle on this screen, seen by side s (null: the battlefield's middle). */
  double sectionX(Game g, Side s, Flank f) {
    if (f == null) return bc.boardW() / 2;
    double sum = 0; int n = 0;
    for (Hex h : g.board.allHexes()) { EnumSet<Flank> fl = g.board.flanks(h, s); if (fl.size() == 1 && fl.contains(f)) { sum += bc.centre(h).getX(); n++; } }
    return n == 0 ? bc.boardW() / 2 : sum / n;
  }
  /**
   * Where a landed Command card stands across the battlefield: over the section it orders; on an Epic or Grand Battle
   * board a card ordering several sections stands on a section line between two of them (Mark, 17 Dec 2026, Epic Medellín
   * film: "play to the board in the section (or Epic multisection, on one of the two boundaries between sections)"): the
   * line between the two it orders, else one no other card of the turn stands on. {@code used}: the lines taken so far.
   */
  double placeX(Game g, Play p, Set<Long> used) {
    if (p.flank != null || !g.board.isEpic() || p.sectionCard == null || g.board.sectionLines().length == 0) return sectionX(g, p.side, p.flank);
    List<Double> xs = new ArrayList<>();
    for (int ex : g.board.sectionLines()) xs.add(bc.centre(Board.fromX(ex, ex % 2 == 1 ? 1 : 2)).getX());
    Collections.sort(xs);
    Card c = p.sectionCard; List<Flank> ordered = new ArrayList<>();
    if (c.section) for (Flank f : Flank.values()) if (c.orders(f) != 0) ordered.add(f);
    double want;
    if (ordered.size() == 2) want = (sectionX(g, p.side, ordered.get(0)) + sectionX(g, p.side, ordered.get(1))) / 2;
    else { want = Double.NaN; for (double x : xs) if (!used.contains(Math.round(x))) { want = x; break; } if (Double.isNaN(want)) want = xs.get(0); }
    double best = xs.get(0); for (double x : xs) if (Math.abs(x - want) < Math.abs(best - want)) best = x;
    used.add(Math.round(best));
    return best;
  }
  // ---------------------------------------------------------------- off the battlefield, into the In Play corner

  /**
   * Mark, 17 Dec 2026 (Epic Medellín): "cards flow on to the board then off to their corner display position, maintain
   * screen order of the two cards in the corner (left - multi - center - multi - right). cards must look as though moved
   * to the corner, not displayed twice." A Command card sent off once landed flies from where it stood to its place in the
   * In Play corner (the card table beside the battlefield; in a film, the strip's card place), shrinking as it goes; the
   * corner leaves its place empty while the card is still on the battlefield ({@link #onBoard}), and orders the turn's two
   * cards as they stood across the battlefield ({@link #cornerX}).
   */
  final Map<Card, Double> lastX = new EnumMap<>(Card.class);
  /** Is card c still on the battlefield (landing, landed, or on its way to the corner)? The corner leaves it out until then. */
  boolean onBoard(Card c) {
    if (c == null) return false;
    long now = now(); Game g = bc.g();
    for (Play p : plays) if (p.command && p.card == c && !p.done(now, g)) return true;
    return false;
  }
  /** Where card c stood (or would stand) across the battlefield on this screen: the corner keeps that order. */
  double cornerX(Game g, Card c) {
    Double x = lastX.get(c); if (x != null) return x;
    return sectionX(g, g.active(), sectionOf(c));
  }
  /** Can a card fly to the card table here (a film draws the flight to its strip itself: GameFilm). */
  @Override protected boolean cornerReady() { if (bc.film) return bc.filmCardPlays; return super.cornerReady(); }
}

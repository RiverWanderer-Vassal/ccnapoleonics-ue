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
final class CardPlays {
  static final int FLY_MS = 480, HOLD_MS = 1100, SHRINK_MS = 520, OFF_MS = 620, STAGGER_MS = 700;
  /** Headless renders: the time painted at (0: the clock). */
  static long clock;
  static long now() { return clock > 0 ? clock : Clock.now(); }

  /** One card on its way, landed, or leaving. */
  static final class Play {
    final BufferedImage im; final Side side; final boolean command; final Card card; final Tactician tac;
    /** The section it lands over (null: the middle), and the card that decides it (Counter-attack: the card it became). */
    Flank flank; Card sectionCard;
    /** The piece a Tactician card shrinks onto (-1: none), and whether it does (combat). */
    int pieceId = -1; boolean shrink;
    /** Where it comes from (null: its player's edge), when it set off, and when it was sent off (0: not yet). */
    Point2D from; long t0, offAt;
    /** Solo with Auto discard (Mark, 11 Nov 2026): it goes off by itself, without a click; and when (0: not yet known,
     *  the turn's cards are still being played). */
    boolean auto; long autoOffAt;
    /** A Tactician card set on a unit on this screen (Mark, 14 Nov 2026: "a played tactician card (marking a unit) should
     *  not also appear in the hand - it should animate a move from hand, display itself on the screen and then shrink into
     *  position on the unit, and stay until the dice are rolled"): its option while it waits on the unit; and, once it is
     *  played (or played by the other side, in combat), the number of rolls then: it stays on the unit until the next roll. */
    String localOpt; int rollsAt = -1;
    /** Played on a unit or Leader outside combat (Infantry Forward Leader, Cavalry Forward...): it stays on the piece
     *  until the turn ends (#168, Marc, 24 Dec 2026: "i cant see on Neys hex any indication that the card is applied"). */
    boolean turnLong;
    /** Its dice were rolled in the same step as it was played (no pause before the roll): it goes once it has landed. */
    boolean rolled;
    /** How long it is held in view once landed (a card whose dice roll at once: until the dice have been shown; Mark, 16 Nov
     *  2026, Friedland [t6.4.35]: "card should show on board (away from combat) until dice roll completes"). */
    long hold = HOLD_MS;
    /** The other player's card at a table of two screens: it waits in view until this player clicks it (Mark, 16 Nov
     *  2026, Friedland [t6.4.56]: "these type of cards need to play to the screen - then pause to the player to
     *  acknowledge the card"). */
    boolean ack;
    /** Where its viewer dragged it to (its centre, board coordinates; null: over its section). It stays there. */
    Point2D placed;
    BufferedImage shown;
    /** Where it stood once landed (board coordinates), and whether it goes from there to its place in the In Play corner
     *  ({@link #flights}) rather than off its player's edge. */
    Rectangle2D landed; boolean toCorner;
    /** Taken from the Courier Rack (Epic), not played from the hand: a film plays it out of the rack ({@link #filmIn}). */
    boolean rack;
    Play(BufferedImage im, Side side, boolean command, Card card, Tactician tac) { this.im = im; shown = im; this.side = side; this.command = command; this.card = card; this.tac = tac; }
    boolean done(long now) { return done(now, null); }
    boolean done(long now, Game g) {
      if (offAt > 0) return now - offAt > OFF_MS;
      if (command) return false;
      if (ack) return false;   // waiting for its viewer's click
      if (turnLong) return false;   // on its piece until the turn ends (sendOffAll)
      if (rollsAt >= 0) return (rolled || g != null && g.rolls.size() != rollsAt) && now > t0 + FLY_MS + hold + SHRINK_MS;   // until the dice are rolled
      if (localOpt != null) return false;   // waiting on its unit: until it is played or taken back
      long end = t0 + FLY_MS + hold + (shrink ? SHRINK_MS : OFF_MS);
      return now > end;
    }
    /** Moving now (the timer is needed). */
    boolean moving(long now) { return offAt > 0 || autoOffAt > 0 || now < t0 + FLY_MS || (!command && !ack && (kept() ? now < t0 + FLY_MS + hold + SHRINK_MS : true)); }
    /** It stays on its unit once it has shrunk there. */
    boolean kept() { return localOpt != null || rollsAt >= 0 || turnLong; }
  }

  final BoardCanvas bc;
  final List<Play> plays = new ArrayList<>();
  final javax.swing.Timer timer;
  /** Auto discard: an initiative roll is on show until then (the cards wait for it). */
  long rollShownUntil;
  /** The game and log lines already seen. */
  Game seenGame; int seenLog = -1, seenHist = -1;
  /** The landed card's caption area and the cards' rectangles as last painted (board coordinates), for clicks. */
  final Map<Play, Rectangle2D> rects = new IdentityHashMap<>();

  CardPlays(BoardCanvas bc) {
    this.bc = bc;
    timer = new javax.swing.Timer(25, e -> tick());
  }
  void tick() {
    long now = now();
    for (Play p : plays) if (p.autoOffAt > 0 && p.offAt == 0 && now >= p.autoOffAt) sendOff(p);
    Game g = bc.g();
    boolean gone = plays.removeIf(p -> p.done(now, g));
    boolean any = false; for (Play p : plays) if (p.moving(now)) any = true;
    if (!any) timer.stop();
    bc.repaint();
    if (gone && bc.panel != null) bc.panel.table.repaint();   // a card arrived in the In Play corner: shown there now
    if (overlay != null) overlay.repaint();
  }
  /** How long a Command card stays landed before it goes by itself: a film holds the turn's cards long enough to be read
   *  (Mark, 17 Dec 2026, Epic Medellín film: "play to the board in the section"). */
  long holdMs() { return bc.film ? FILM_HOLD_MS : HOLD_MS; }
  static final int FILM_HOLD_MS = 3200;
  /**
   * A film of a wide battlefield (GameFilm) draws each Command card's flight onto the battlefield itself, from where it
   * comes in the frame (Mark, 17 Dec 2026, Epic film: "cards played from hand "emerge" from the relevant icon. when the
   * card is played from the Courier rack, the rack appears from the bottom right ... and the card plays from there"):
   * this draws the card only once landed, and lists it in {@link #arriving} meanwhile.
   */
  boolean filmIn;
  /** A Courier Rack card waits this long in the rack while the rack slides in, before it flies (films, filmIn). */
  static final int RACK_IN_MS = 700;
  /** The cards on their way in, as last painted (filmIn): the play, where it lands (board coordinates), its progress
   *  (under 0: not yet set off). */
  final List<Object[]> arriving = new ArrayList<>();
  /** The last card taken from the Courier Rack still on the table, or null. */
  Play rackPlay() { Play r = null; for (Play p : plays) if (p.command && p.rack) r = p; return r; }
  void startTimer() { if (ViewOptions.on(Opt.ANIMATION) && !timer.isRunning()) timer.start(); }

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
    Rectangle2D r = rects.get(p);
    if (r == null && now < p.t0 + FLY_MS) { p.flank = f; if (sc != null) p.sectionCard = sc; return; }   // not yet shown: it simply flies to its section
    p.from = anim && r != null ? new Point2D.Double(r.getCenterX(), r.getCenterY()) : null;
    p.flank = f; if (sc != null) p.sectionCard = sc;
    if (anim && p.from != null) p.t0 = now; else p.t0 = now - FLY_MS;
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
  void sendOff(Play p) {
    if (p.offAt > 0) return;
    if (ViewOptions.on(Opt.ANIMATION)) { p.toCorner = p.command && p.landed != null && cornerReady(); p.offAt = now(); startTimer(); }
    else p.offAt = now() - OFF_MS - 1;
    if (bc.panel != null) bc.panel.table.repaint();
  }
  void sendOffAll() {
    release(now()); for (Play p : plays) if (p.command && !p.auto && !theirs(p.side)) sendOff(p);   // the opponent's stays until this viewer clicks it
    // a Tactician card played on a unit goes with its turn, rolled or not (Mark, 15 Nov 2026: one stayed on its unit across
    // the turn's end until an undo)
    plays.removeIf(p -> !p.command && (p.rollsAt >= 0 || p.turnLong) && !p.ack);
    if (!ViewOptions.on(Opt.ANIMATION)) plays.removeIf(p -> p.done(now()));
  }
  /**
   * Auto discard (Mark, 11 Nov 2026: "card appears (then 2nd or 3rd ones in Epic/GB, initiative roll completed if any),
   * then cards leave table in the order that they arrived in"): the cards waiting are given their time to go, in the order
   * they landed, one after another: each is held at least HOLD_MS once landed, none goes before an initiative roll has
   * been shown, and each goes when the one before it has gone.
   */
  void release(long now) {
    long next = Math.max(now, rollShownUntil);
    for (Play p : plays) if (p.auto && p.autoOffAt > 0) next = Math.max(next, (p.offAt > 0 ? p.offAt : p.autoOffAt) + OFF_MS);
    boolean any = false;
    for (Play p : plays) if (p.command && p.auto && p.autoOffAt == 0 && p.offAt == 0) {
      p.autoOffAt = Math.max(next, (bc.film ? Math.max(p.t0 + FLY_MS, now) : p.t0 + FLY_MS) + holdMs()); next = p.autoOffAt + OFF_MS; any = true;   // a film: the turn's cards seen together
    }
    if (any) startTimer();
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
  boolean theirs(Side s) { return bc.panel != null && !bc.panel.c.soloScreen() && bc.panel.c.playerSide() != null && !bc.panel.c.canAct(s); }
  boolean mineOnline(Side s) { return bc.panel != null && !bc.panel.c.soloScreen() && bc.panel.c.playerSide() != null && bc.panel.c.canAct(s); }
  boolean ownWindow(Side s) { return bc.panel != null && bc.panel.handWin.isOpen() && bc.panel.c.canAct(s); }

  // ---------------------------------------------------------------- acknowledging: a click, or a drag (#157)

  /** The landed card being pressed or dragged, the pointer's offset from its centre, and where the press was (screen). */
  Play held; double grabDx, grabDy; Point pressScreen; boolean moved;
  /** The card is over the decks window (the card table): dropped there, it goes onto the played pile. */
  boolean overTable;
  static final int DRAG_PX = 6;

  /** A press (board coordinates; the canvas point for the click threshold) on a landed Command card picks it up.
   *  True when one was hit: nothing under it reacts. */
  boolean grab(double x, double y, Point at) {
    for (int i = plays.size() - 1; i >= 0; i--) {
      Play p = plays.get(i); Rectangle2D r = rects.get(p);
      if (!p.command && p.ack && now() >= p.t0 + FLY_MS && bc.hitsUpright(r, at.x, at.y)) {   // the other player's Tactician card: seen
        p.ack = false; p.t0 = now() - FLY_MS - p.hold; startTimer(); bc.repaint(); return true;
      }
      if (p.command && p.offAt == 0 && !p.auto && now() >= p.t0 + FLY_MS && bc.hitsUpright(r, at.x, at.y)) {
        held = p; grabDx = x - r.getCenterX(); grabDy = y - r.getCenterY(); pressScreen = at; moved = false; overTable = false;
        return true;
      }
    }
    return false;
  }
  /** The unit whose waiting card (set here, not yet played) is at this board point, or -1. */
  int localCardAt(Point at) {   // screen point: the card as drawn (standing up when the battlefield is tilted)
    for (Play p : plays) if (p.localOpt != null && p.rollsAt < 0) { Rectangle2D r = rects.get(p); if (bc.hitsUpright(r, at.x, at.y)) return p.pieceId; }
    return -1;
  }
  boolean holding() { return held != null; }
  /** Dragged: the card follows the pointer anywhere (it may be moved off the units being ordered). */
  void drag(double x, double y, Point at) {
    if (held == null) return;
    if (!moved && pressScreen != null && pressScreen.distance(at) < DRAG_PX) return;
    moved = true;
    held.placed = new Point2D.Double(x - grabDx, y - grabDy);
    boolean ot = onTable(at);
    if (ot != overTable) { overTable = ot; if (bc.panel != null) bc.panel.table.repaint(); }
    bc.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
    bc.repaint();
  }
  /** Released: a click (no drag) or a drop on the decks window puts it on the played pile; a drop elsewhere leaves it there. */
  void release(Point at) {
    Play p = held; held = null; bc.setCursor(Cursor.getDefaultCursor());
    if (p == null) return;
    boolean toPile = !moved || onTable(at);
    if (overTable) { overTable = false; if (bc.panel != null) bc.panel.table.repaint(); }
    if (toPile) {
      if (moved || !ViewOptions.on(Opt.ANIMATION)) { plays.remove(p); rects.remove(p); }   // dropped on the pile: it is there already
      else sendOff(p);
    }
    bc.repaint();
  }
  /** Is this point (on the board canvas) over the decks window (the card table with the played pile)? */
  boolean onTable(Point at) {
    if (bc.panel == null || !bc.panel.table.isVisible() || bc.panel.table.getParent() == null) return false;
    Point q = javax.swing.SwingUtilities.convertPoint(bc, at, bc.panel.table);
    return bc.panel.table.contains(q);
  }
  /** The decks window while a landed card is dragged over it: a gold edge, and the card shown where it will go (the In
   *  Play place), since the battlefield cannot draw it beyond its own edge. */
  void paintDropHint(Graphics2D g, Component table, Rectangle play) {
    g.setColor(new Color(240, 200, 60)); g.setStroke(new BasicStroke(4f)); g.drawRoundRect(4, 4, table.getWidth() - 8, table.getHeight() - 8, 14, 14);
    Play p = held; if (p == null || p.im == null) return;
    Graphics2D t = (Graphics2D) g.create();
    t.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.75f));
    t.drawImage(p.im, play.x, play.y, play.width, play.height, null);
    t.setComposite(AlphaComposite.SrcOver); t.setColor(new Color(240, 200, 60)); t.setStroke(new BasicStroke(3f));
    t.drawRoundRect(play.x - 2, play.y - 2, play.width + 4, play.height + 4, 10, 10);
    t.dispose();
  }

  // ---------------------------------------------------------------- painting (board coordinates)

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
  /** A card played, on the battlefield: a third larger since 15 Nov 2026 (Mark: "increase the size of cards as they are played
   *  to the board"; the hands and the In Play area keep their size). */
  double cardH() { return Math.min(BoardCanvas.R * 3.6, bc.boardH() * 0.48); }
  /** Its player's edge on this screen: down (true) for the side seen at the bottom. */
  boolean down(Side s) { return (s == Side.BOTTOM) != bc.flipped; }
  static double ease(double t) { t = Math.max(0, Math.min(1, t)); return 1 - (1 - t) * (1 - t) * (1 - t); }

  void paint(Graphics2D g0) {
    arriving.clear();
    Game g = bc.g(); if (g == null || plays.isEmpty()) return;
    long now = now();
    rects.clear();
    double ch = cardH(), gap = BoardCanvas.R * 0.25;
    // landed Command cards over the same section stand side by side
    Map<String, List<Play>> groups = new LinkedHashMap<>();
    Map<Play, Double> at = new IdentityHashMap<>(); Set<Long> lines = new HashSet<>();
    for (Play p : plays) if (p.command && p.placed == null) {
      double x = placeX(g, p, lines); at.put(p, x);
      groups.computeIfAbsent(p.side + ":" + Math.round(x), k -> new ArrayList<>()).add(p);
    }
    for (List<Play> grp : groups.values()) {
      double tw = 0; for (Play p : grp) tw += ch * p.im.getWidth() / p.im.getHeight(); tw += gap * (grp.size() - 1);
      double cx0 = at.get(grp.get(0)), x = cx0 - tw / 2;
      x = Math.max(gap, Math.min(bc.boardW() - tw - gap, x));
      for (Play p : grp) {
        double cw = ch * p.im.getWidth() / p.im.getHeight();
        paintCommand(g0, p, new Rectangle2D.Double(x, (bc.boardH() - ch) / 2, cw, ch), now);
        x += cw + gap;
      }
    }
    for (Play p : plays) if (p.command && p.placed != null) {   // moved by its viewer: where he dropped it
      double cw = ch * p.im.getWidth() / p.im.getHeight();
      paintCommand(g0, p, new Rectangle2D.Double(p.placed.getX() - cw / 2, p.placed.getY() - ch / 2, cw, ch), now);
    }
    for (Play p : plays) if (!p.command) paintTactician(g0, g, p, now);
  }
  Point2D edgePoint(Side s, double x, double h) { return new Point2D.Double(x, down(s) ? bc.boardH() + h * 0.7 : -h * 0.7); }

  void paintCommand(Graphics2D g0, Play p, Rectangle2D land, long now) {
    double t = (now - p.t0) / (double) FLY_MS;
    if (filmIn && p.offAt == 0 && p.from == null && t < 1) { arriving.add(new Object[] { p, land, t }); return; }   // the film draws its way in
    Point2D to = new Point2D.Double(land.getCenterX(), land.getCenterY());
    Point2D from = p.from != null ? p.from : edgePoint(p.side, to.getX(), land.getHeight());
    double e = ease(t), sc = p.from != null ? 1 : 0.55 + 0.45 * e, alpha = 1;
    double cx = from.getX() + (to.getX() - from.getX()) * e, cy = from.getY() + (to.getY() - from.getY()) * e;
    if (t >= 1) { cx = to.getX(); cy = to.getY(); p.from = null; }
    if (p.offAt > 0) {   // toward its player's edge, then to the In Play area
      double u = Math.min(1, (now - p.offAt) / (double) OFF_MS), k = u * u;
      Point2D edge = edgePoint(p.side, to.getX(), land.getHeight());
      cy = to.getY() + (edge.getY() - to.getY()) * k; sc = 1 - 0.45 * k; alpha = 1 - 0.7 * u;
    }
    double w = land.getWidth() * sc, h = land.getHeight() * sc;
    boolean layered = p.shown != p.im && p.shown != null && p.im != null;   // Counter-Attack with the card it became laid over it (#158)
    if (layered) { w *= p.shown.getWidth() / (double) p.im.getWidth(); h *= p.shown.getHeight() / (double) p.im.getHeight(); }
    Rectangle2D r = new Rectangle2D.Double(cx - w / 2, cy - h / 2, w, h);
    if (p.offAt == 0) { rects.put(p, r); if (t >= 1) { p.landed = r; if (p.card != null) lastX.put(p.card, r.getCenterX()); } }
    if (p.offAt > 0 && p.toCorner) return;   // on its way to the In Play corner, drawn over the whole window (flights)
    drawCard(g0, p.shown, r, layered ? null : bc.sideColor(p.side), (float) alpha, 4f);
    if (p == held && moved) {   // in the hand: outlined; gold over the decks window, where it goes onto the played pile
      Graphics2D g = BoardCanvas.anchored(g0, r.getCenterX(), r.getCenterY());
      g.setColor(overTable ? new Color(240, 200, 60, 230) : new Color(255, 255, 255, 150)); g.setStroke(new BasicStroke(5f));
      g.draw(new RoundRectangle2D.Double(r.getX() - 4, r.getY() - 4, r.getWidth() + 8, r.getHeight() + 8, 14, 14));
      g.dispose();
    }
    if (t >= 1 && p.offAt == 0 && !p.auto && !(p == held && moved) && ViewOptions.on(ViewOptions.Opt.CARD_HINTS)) {   // how to put it away
      String cap = I18n.t("ui.cardplay.acknowledge");
      Graphics2D g = (Graphics2D) g0.create();
      g.setFont(new Font("SansSerif", Font.BOLD, 19)); FontMetrics fm = g.getFontMetrics();
      double cw = fm.stringWidth(cap) + 16, chh = fm.getHeight() + 6, x = r.getCenterX() - cw / 2, y = down(p.side) ? r.getMaxY() + 6 : r.getY() - chh - 6;
      { Graphics2D ga = BoardCanvas.anchored(g, x + cw / 2, y + chh / 2); g.dispose(); g = ga; }   // the caption on its background, as one
      g.setColor(new Color(20, 24, 18, 200)); g.fill(new RoundRectangle2D.Double(x, y, cw, chh, 10, 10));
      g.setColor(new Color(240, 225, 180)); g.drawString(cap, (float) (x + 8), (float) (y + 3 + fm.getAscent()));
      g.dispose();
    }
  }

  void paintTactician(Graphics2D g0, Game g, Play p, long now) {
    long el = now - p.t0; if (el < 0 || p.im == null) return;
    double ch = cardH() * 0.85, cw = ch * p.im.getWidth() / p.im.getHeight();
    Piece pc = p.pieceId >= 0 ? g.piece(p.pieceId) : null;
    Point2D unit = pc != null && !pc.gone && pc.hex != null ? bc.centre(pc.hex) : null;
    // held where both players see it: beside the piece (on the board's side of it), else the battlefield's middle
    double hx = unit != null ? Math.max(cw / 2 + 8, Math.min(bc.boardW() - cw / 2 - 8, unit.getX() + (unit.getX() < bc.boardW() / 2 ? 1 : -1) * (BoardCanvas.R + cw / 2))) : bc.boardW() / 2;
    double hy = unit != null ? Math.max(ch / 2 + 8, Math.min(bc.boardH() - ch / 2 - 8, unit.getY())) : bc.boardH() / 2;
    Point2D from = p.from != null ? p.from : edgePoint(p.side, hx, ch);
    double cx, cy, w = cw, h = ch; float alpha = 1;
    long hold = p.hold;
    if (p.ack) el = Math.min(el, FLY_MS + hold - 1);   // held in view until its viewer clicks it
    if (p.turnLong && unit == null && el >= FLY_MS + hold) return;   // its piece has gone: so has the card
    if (p.kept() && unit != null && el >= FLY_MS + hold + SHRINK_MS) {   // on its unit: the small card, until the roll
      Rectangle2D mini = miniRect(unit);
      drawCard(g0, p.shown, mini, new Color(240, 200, 60), 1f, 2f);
      rects.put(p, mini);
      return;
    }
    if (el < FLY_MS) { double e = ease(el / (double) FLY_MS); cx = from.getX() + (hx - from.getX()) * e; cy = from.getY() + (hy - from.getY()) * e; w *= 0.55 + 0.45 * e; h *= 0.55 + 0.45 * e; }
    else if (el < FLY_MS + hold) { cx = hx; cy = hy; }
    else if (p.shrink && unit != null) {   // onto the piece: the small copy it keeps for the turn
      double u = ease((el - FLY_MS - hold) / (double) SHRINK_MS);
      Rectangle2D mini = miniRect(unit);
      cx = hx + (mini.getCenterX() - hx) * u; cy = hy + (mini.getCenterY() - hy) * u;
      w = cw + (mini.getWidth() - cw) * u; h = ch + (mini.getHeight() - ch) * u;
      double fade = (el - FLY_MS - hold) / (double) SHRINK_MS; alpha = p.kept() ? 1f : (float) (fade < 0.7 ? 1 : Math.max(0, 1 - (fade - 0.7) / 0.3));
    } else {
      double u = Math.min(1, (el - FLY_MS - hold) / (double) OFF_MS), k = u * u;
      cx = hx; cy = hy + (from.getY() - hy) * k; alpha = (float) (1 - 0.8 * u); w *= 1 - 0.4 * k; h *= 1 - 0.4 * k;
    }
    drawCard(g0, p.shown, new Rectangle2D.Double(cx - w / 2, cy - h / 2, w, h), bc.sideColor(p.side), alpha, w > BoardCanvas.R ? 4f : 2f);
    if (p.ack && el >= FLY_MS) {   // waiting: where it is, and how to put it away
      Rectangle2D rr = new Rectangle2D.Double(cx - w / 2, cy - h / 2, w, h); rects.put(p, rr);
      String cap = I18n.t("ui.cardplay.acknowledge");
      if (ViewOptions.on(ViewOptions.Opt.CARD_HINTS)) {
      Graphics2D gc = (Graphics2D) g0.create();
      gc.setFont(new Font("SansSerif", Font.BOLD, 17)); FontMetrics fm = gc.getFontMetrics();
      double capW = fm.stringWidth(cap) + 16, capH = fm.getHeight() + 6, x = rr.getCenterX() - capW / 2, y = rr.getMaxY() + 6;
      { Graphics2D ga = BoardCanvas.anchored(gc, x + capW / 2, y + capH / 2); gc.dispose(); gc = ga; }   // the caption on its background, as one
      gc.setColor(new Color(20, 24, 18, 200)); gc.fill(new RoundRectangle2D.Double(x, y, capW, capH, 10, 10));
      gc.setColor(new Color(240, 225, 180)); gc.drawString(cap, (float) (x + 8), (float) (y + 3 + fm.getAscent()));
      gc.dispose();
      }
    }
    if (unit != null && el >= FLY_MS && el < FLY_MS + hold) {   // a line to the piece it is played on
      Graphics2D gl = (Graphics2D) g0.create();
      gl.setColor(new Color(240, 200, 60, 200)); gl.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[] { 10, 8 }, 0));
      double ex = cx + (unit.getX() < cx ? -w / 2 : w / 2);
      gl.draw(new Line2D.Double(ex, cy, unit.getX(), unit.getY()));
      gl.draw(bc.hexPath(unit, BoardCanvas.R * 0.92));
      gl.dispose();
    }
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
  /** The cards flying to the corner now: {play, landed rectangle (board coordinates), progress 0..1}. */
  List<Object[]> flights() {
    List<Object[]> l = new ArrayList<>(); long now = now();
    for (Play p : plays) if (p.command && p.toCorner && p.offAt > 0 && p.landed != null) l.add(new Object[] { p, p.landed, Math.min(1, Math.max(0, (now - p.offAt) / (double) OFF_MS)) });
    return l;
  }
  /** A card flying from rectangle a to rectangle b (the same coordinates), u of the way, eased in and out, lifted a
   *  little on its way (its shadow further below), its edge in its side's colour. */
  static void drawFlight(Graphics2D g0, BufferedImage im, Rectangle2D a, Rectangle2D b, double u, Color edge) {
    if (im == null) return;
    double e = u < 0.5 ? 4 * u * u * u : 1 - Math.pow(-2 * u + 2, 3) / 2;
    double cx = a.getCenterX() + (b.getCenterX() - a.getCenterX()) * e, cy = a.getCenterY() + (b.getCenterY() - a.getCenterY()) * e;
    double w = a.getWidth() + (b.getWidth() - a.getWidth()) * e, h = a.getHeight() + (b.getHeight() - a.getHeight()) * e;
    double lift = Math.sin(Math.PI * e) * Math.max(6, h * 0.08);
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    double arc = Math.max(4, w / 14);
    g.setColor(new Color(0, 0, 0, 100)); g.fill(new RoundRectangle2D.Double(cx - w / 2 + 3 + lift * 0.6, cy - h / 2 + 4 + lift, w, h, arc, arc));
    g.drawImage(im, (int) Math.round(cx - w / 2), (int) Math.round(cy - h / 2), (int) Math.round(w), (int) Math.round(h), null);
    if (edge != null) { g.setColor(edge); g.setStroke(new BasicStroke((float) Math.max(1.5, 4 * w / Math.max(1, a.getWidth())))); g.draw(new RoundRectangle2D.Double(cx - w / 2, cy - h / 2, w, h, arc, arc)); }
    g.dispose();
  }
  /** A picture fitted into r (its aspect kept), at r's top left. */
  static Rectangle2D fitted(BufferedImage im, Rectangle2D r) {
    if (im == null) return r;
    double f = Math.min(r.getWidth() / im.getWidth(), r.getHeight() / im.getHeight());
    return new Rectangle2D.Double(r.getX(), r.getY(), im.getWidth() * f, im.getHeight() * f);
  }
  /** Over the whole window (the battlefield cannot draw beyond its own edge): the cards flying to the card table. */
  javax.swing.JComponent overlay;
  /** Can a card fly to the card table here: animated, at the table, with the card table showing in the battlefield's window. */
  boolean cornerReady() {
    if (bc.film) return bc.filmCardPlays;   // a film draws the flight to its strip itself (GameFilm)
    if (bc.panel == null || !ViewOptions.on(Opt.ANIMATION) || !bc.isShowing() || !bc.panel.table.isShowing()) return false;
    javax.swing.JRootPane rp = javax.swing.SwingUtilities.getRootPane(bc);
    if (rp == null || rp != javax.swing.SwingUtilities.getRootPane(bc.panel.table)) return false;
    javax.swing.JLayeredPane lp = rp.getLayeredPane();
    if (overlay == null) {
      overlay = new javax.swing.JComponent() {
        @Override public boolean contains(int x, int y) { return false; }   // never takes the mouse
        @Override protected void paintComponent(Graphics g) { paintFlights((Graphics2D) g, this); }
      };
      overlay.setOpaque(false);
    }
    if (overlay.getParent() != lp) { if (overlay.getParent() != null) overlay.getParent().remove(overlay); lp.add(overlay, javax.swing.JLayeredPane.DRAG_LAYER); }
    overlay.setBounds(0, 0, lp.getWidth(), lp.getHeight());
    return true;
  }
  /** The flights, in component on's coordinates: from the card as it stood on the battlefield to its place on the card table. */
  void paintFlights(Graphics2D g, Component on) {
    Game gm = bc.g(); if (gm == null || bc.panel == null || bc.film) return;
    for (Object[] f : flights()) {
      Play p = (Play) f[0]; Rectangle2D land = (Rectangle2D) f[1];
      Point2D c = bc.toScreen(land.getCenterX(), land.getCenterY()); double k = bc.scaleAt(new Point2D.Double(land.getCenterX(), land.getCenterY()));
      Point a = javax.swing.SwingUtilities.convertPoint(bc, (int) Math.round(c.getX()), (int) Math.round(c.getY()), on);
      Rectangle2D from = new Rectangle2D.Double(a.x - land.getWidth() * k / 2, a.y - land.getHeight() * k / 2, land.getWidth() * k, land.getHeight() * k);
      Rectangle slot = bc.panel.table.slotOf(gm, p.card); if (slot == null) continue;
      Rectangle to = javax.swing.SwingUtilities.convertRectangle(bc.panel.table, slot, on);
      drawFlight(g, p.shown, from, fitted(p.shown, to), (double) f[2], p.shown != p.im ? null : bc.sideColor(p.side));
    }
  }

  static void drawCard(Graphics2D g0, BufferedImage im, Rectangle2D r, Color edge, float alpha, float stroke) {
    if (im == null || alpha <= 0) return;
    Graphics2D g = BoardCanvas.anchored(g0, r.getCenterX(), r.getCenterY());   // tilted, the card, its shadow and frame stand as one
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha))));
    double arc = Math.max(4, r.getWidth() / 14);
    if (edge != null) { g.setColor(new Color(0, 0, 0, 110)); g.fill(new RoundRectangle2D.Double(r.getX() + 5, r.getY() + 7, r.getWidth(), r.getHeight(), arc, arc)); }   // (a layered picture has its own shadows)
    g.drawImage(im, (int) Math.round(r.getX()), (int) Math.round(r.getY()), (int) Math.round(r.getWidth()), (int) Math.round(r.getHeight()), null);
    if (edge != null) { g.setColor(edge); g.setStroke(new BasicStroke(stroke)); g.draw(new RoundRectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight(), arc, arc)); }
    g.dispose();
  }

  /** Where a Tactician card shrinks to on the piece it was played on: a small card at the hex's upper left. */
  static Rectangle2D miniRect(Point2D c) {
    double w = BoardCanvas.R * 0.36, h = w * 87 / 62;
    return new Rectangle2D.Double(c.getX() - BoardCanvas.R * 0.80, c.getY() - BoardCanvas.R * 0.66, w, h);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Msg;

import ccue.engine.Side;

import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Tactician cards (GMT deck): the moments of a turn where they may be played ("windows"), and their effects.
 * A window is a procedure offering the side's playable cards as RESPOND options ("TAC:CARD" or "TAC:CARD:pieceId") plus
 * "PASS"; a played card is discarded, applied, and the window offered again until the side passes.
 * Windows of the side on turn: BEFORE_ORDERS (after its Command card, before any unit is ordered), AFTER_ORDERS (on its
 * ordered units, before movement), END_TURN (after combat, before drawing; also every card's default action).
 * The side not on turn reacts to attacks inside the combat procedures (Combat).
 */
final class Tactics {
  private Tactics() {}

  /** AFTER_ROLL: after an Élan or Rally roll, before its units are chosen: Leader Bonus Orders (ANSWERS_1110), and from
   *  ROLL_FIRST Leader Unit Reform (Mark, 23 Nov 2026: the roll determines the orders available; allocating them is a separate step). */
  enum Window { BEFORE_ORDERS, AFTER_ORDERS, END_TURN, DECLARE, AFTER_BATTLE, MELEE_WON, SQUARE_BATTLED, BREAKTHROUGH, AFTER_ROLL }

  /**
   * The cards' own timing (Mark, 5 Nov 2026: "the card specifies in its text"; games started from 0.1.69): the combat
   * cards are played when the attacker declares the combat, before the defender reacts and before any dice (Artillery
   * Combat Bonus, Infantry Melee / Ranged Leader, Cavalry Leader, Sappers, Superb Infantry Training); Artillery
   * Reposition may also be played after its unit battles (to move 2 hexes); Inspired Infantry Leader after a melee the
   * attacker wins. Earlier games keep them all in the window after ordering.
   */
  static final String TAC_TIMING = "TAC_TIMING";
  static boolean newTiming(Game g) { return g.option(TAC_TIMING); }
  /**
   * Mark's rulings of 5 Nov 2026 (#23, #25-#27; games started from 0.1.71):
   * <ul>
   * <li>Break The Square when its text says: after the square's battle, if the cavalry survived and can still attack.</li>
   * <li>Cavalry Forward one way or the other: +1 hex of movement (played after ordering) or +1 breakthrough hex (played
   *     when the unit breaks through), not both.</li>
   * <li>Hold the Line Leader: every unit pauses on public knowledge (a friendly Leader with it or next to it, a copy of the
   *     card not yet discarded), not only squares, so the pause tells nothing.</li>
   * <li>One Tactician card per piece per turn by each side: a card played by the other side (Battlefield Smoke, Short
   *     Supply) does not use the piece's own allowance; a Leader who is only a condition of a card keeps his own, so his
   *     Default Action is still open (and a card on the Leader does not take his unit's).</li>
   * </ul>
   */
  static final String TAC_TIMING2 = "TAC_TIMING2";
  static boolean timing2(Game g) { return g.option(TAC_TIMING2); }
  /** The per-turn record of a card played by side s on piece p (games from 0.1.71: per side, the piece alone). */
  static int slotKey(Side s, Piece p) { return s == p.side ? p.id : -p.id - 1; }
  static void mark(Game g, Side s, Piece p) {
    if (timing2(g)) { g.tacUsedOn.add(slotKey(s, p)); return; }
    g.tacUsedOn.add(p.id); Piece al = rider(g, p); if (al != null) g.tacUsedOn.add(al.id);
  }
  /** Ground a unit makes no bonus melee from once it has taken it (Combat, the bonus attack). */
  static boolean noBonusFrom(Terrain t) { return t == Terrain.FOREST || t == Terrain.TOWN || t == Terrain.CHURCH; }
  /** Cards that, with the cards' own timing, are no longer offered after ordering. */
  static boolean atCombat(Game g, Tactician t) {
    if (!newTiming(g)) return false;
    switch (t) {
      case ARTILLERY_COMBAT_BONUS: case INFANTRY_MELEE_LEADER: case INFANTRY_RANGED_LEADER: case CAVALRY_LEADER: case SAPPERS:
      case SUPERB_INFANTRY_TRAINING: case INSPIRED_INFANTRY_LEADER: return true;
      case BREAK_THE_SQUARE: return timing2(g) && !Inspired.on(g);   // after the square's battle (Inspired Tacticians keep their own card)
      default: return false;
    }
  }
  /** The cards the side may play on its attacking unit a in one of the combat windows. */
  static List<String> forAttack(Game g, Side s, Window w, Piece a, boolean melee, Hex target) {
    List<String> l = new ArrayList<>();
    if (!on(g) || !newTiming(g) || a == null || a.gone || a.hex == null || !free(g, a)) return l;
    boolean priv = g.privateTac(), ldr = attachedLeader(g, a) != null; Arm arm = a.arm();
    for (String seat : g.tacPlaySeats()) {
      if (!mine(g, s, seat, a)) continue;
      Set<Tactician> held = new LinkedHashSet<>(priv ? g.tacticianHand(s, seat) : g.tacHands.get(s));
      String sfx = priv ? "@" + seat : "";
      for (Tactician t : held) {
        boolean ok;
        switch (w) {
          case DECLARE:
            switch (t) {
              case ARTILLERY_COMBAT_BONUS: ok = arm == Arm.ARTILLERY; break;
              case INFANTRY_MELEE_LEADER: ok = melee && arm == Arm.INFANTRY && ldr; break;
              case INFANTRY_RANGED_LEADER: ok = !melee && arm == Arm.INFANTRY && ldr; break;
              case CAVALRY_LEADER: ok = melee && arm == Arm.CAVALRY && ldr; break;
              case SAPPERS: ok = melee && arm == Arm.INFANTRY && (g.option(Game.SHAKEDOWN_1110C) ? Combat.sappersTarget(g, a.hex, target) : g.board.terrain(target) != Terrain.CLEAR); break;
              case SUPERB_INFANTRY_TRAINING: ok = !melee && arm == Arm.INFANTRY && a.moved > 0; break;
              default: ok = false;
            }
            break;
          case AFTER_BATTLE: ok = t == Tactician.ARTILLERY_REPOSITION && arm == Arm.ARTILLERY && a.moved <= a.type.move && !repositionBarred(g, a); break;
          case MELEE_WON: ok = t == Tactician.INSPIRED_INFANTRY_LEADER && arm == Arm.INFANTRY && ldr && !(g.option(Game.IIL_GROUND) && target != null && (g.option(Game.IIL_LIGHT) ? Game.entryStopsBattle(a, g.board.terrain(target)) : noBonusFrom(g.board.terrain(target)))); break;   // IIL_GROUND: no second melee from that ground
          case SQUARE_BATTLED: ok = t == Tactician.BREAK_THE_SQUARE && arm == Arm.CAVALRY && melee; break;
          case BREAKTHROUGH: ok = t == Tactician.CAVALRY_FORWARD && arm == Arm.CAVALRY; break;
          default: ok = false;
        }
        if (ok) l.add(opt(t, a) + sfx);
      }
      if (!priv) break;
    }
    return l;
  }

  static boolean on(Game g) { return g.gmtDeck(); }

  /** Artillery Reposition is not played with Bombard, Fire and Hold or La Grande Manoeuvre (docs/gmt-deck-spec.md;
   *  Fire and Hold: "may not move before or after combat"; rules review, 18 Nov 2026). */
  static boolean repositionBarred(Game g, Piece p) {
    if (!g.option(Game.REVIEW_1118)) return false;
    Card c = g.cardFor(p);
    return c == Card.BOMBARD || c == Card.FIRE_AND_HOLD || c == Card.LA_GRANDE_MANOEUVRE;
  }
  /**
   * The artillery cards on the batteries that join a combat (Combined Arms, Grand Battery): one card, one unit (Mark,
   * 18 Nov 2026: "can be played on a unit in Combined Arms or any Artillery in a Grand Battery. Same applies to any card
   * that is valid for artillery ... It is one card, one unit"). Artillery Combat Bonus when the combat is declared,
   * Artillery Reposition after it.
   */
  static List<String> forPartners(Game g, Side s, Window w, List<Integer> cac) {
    List<String> l = new ArrayList<>();
    if (!on(g) || !newTiming(g) || !g.option(Game.REVIEW_1118) || cac == null || cac.isEmpty()) return l;
    if (w != Window.DECLARE && w != Window.AFTER_BATTLE) return l;
    boolean priv = g.privateTac();
    for (Integer id : cac) {
      Piece b = g.piece(id);
      if (b == null || b.gone || b.hex == null || b.arm() != Arm.ARTILLERY || !b.ordered || !free(g, b)) continue;
      for (String seat : g.tacPlaySeats()) {
        if (!mine(g, s, seat, b)) continue;
        Set<Tactician> held = new LinkedHashSet<>(priv ? g.tacticianHand(s, seat) : g.tacHands.get(s));
        String sfx = priv ? "@" + seat : "";
        Tactician t = w == Window.DECLARE ? Tactician.ARTILLERY_COMBAT_BONUS : Tactician.ARTILLERY_REPOSITION;
        boolean ok = held.contains(t) && (w == Window.DECLARE || (b.moved <= b.type.move && !repositionBarred(g, b)));
        if (ok && !l.contains(opt(t, b) + sfx)) l.add(opt(t, b) + sfx);
        if (!priv) break;
      }
    }
    return l;
  }

  /**
   * Light Infantry Skirmish may also be played while its unit moves, and in the combat phase until the turn's first
   * combat (Mark, 10 Nov 2026, #164; games started after 0.1.125, upgradable). Played after the unit has moved, the
   * hex it may go back to is the one it started the turn from.
   */
  static final String LIS_MOVE = "LIS_MOVE";
  /** A Light Infantry Skirmish unit may fire after moving: up to the card's 3 hexes (with override placements counted as
   *  moves, PLACE_MOVES, a unit placed further on is beyond what the card allows). */
  static boolean skirmishFires(Game g, Piece p) {
    return p.tac == Tactician.LIGHT_INFANTRY_SKIRMISH && (!g.option(Overrides.PLACE_MOVES) || p.moved <= 3);
  }
  /** The Light Infantry Skirmish plays open to side s now, outside the windows ("TAC:LIGHT_INFANTRY_SKIRMISH:id", with
   *  "@seat" for private hands): its turn, the movement phase or the combat phase before any combat, an ordered Light
   *  Infantry unit with no card on it yet. */
  public static List<String> duringMove(Game g, Side s) {
    List<String> l = new ArrayList<>();
    lboNow(g, s, l);
    lateNow(g, s, l);
    boolean fix = g.option(Game.FIX_1111);
    if (!on(g) || !(g.option(LIS_MOVE) || fix) || s != g.active || !g.procs.isEmpty() || (g.phase != Game.Phase.MOVE && g.phase != Game.Phase.COMBAT)) return l;
    Decision d = g.decision; if (d == null || (d.kind != Kind.MOVE && d.kind != Kind.COMBAT)) return l;
    boolean anyBattled = false; for (Piece q : g.own(s)) if (q.battled) anyBattled = true;
    boolean priv = g.privateTac();
    for (String seat : g.tacPlaySeats()) {
      Collection<Tactician> held = priv ? g.tacticianHand(s, seat) : g.tacHands.get(s);
      for (Tactician t : new LinkedHashSet<>(held)) {
        for (Piece p : g.own(s)) {
          if (p.tac != null || p.battled || !onOrderedUnit(g, t, p) || !mine(g, s, seat, p)) continue;
          if (!movePlay(g, t, p, d.kind, anyBattled)) continue;
          String o = opt(t, p);
          if (!barred(g, o) && !l.contains(o + (priv ? "@" + seat : ""))) l.add(o + (priv ? "@" + seat : ""));
        }
      }
    }
    return l;
  }
  /**
   * Leader Bonus Orders from the Command card until movement starts (LBO_ORDERING; Mark, 16 Nov 2026, Corunna [t1.2.5]:
   * "allow LBO to be played any time between command play and the start of the movement phase"): while ordering, and in
   * the movement or combat phase until a unit of the side has moved or battled. Played from the hand on the unit or
   * Leader, as the other cards in place; the window before the orders no longer offers it.
   */
  static void lboNow(Game g, Side s, List<String> l) {
    if (!on(g) || !g.option(Game.LBO_ORDERING) || s != g.active || !g.procs.isEmpty()) return;
    Decision d = g.decision; if (d == null || d.side != s) return;
    if (d.kind == Kind.MOVE || d.kind == Kind.COMBAT) {
      if (g.lateFlex()) { if (g.combatBegun()) return; }   // LATE_ORDERS: until the first combat (the piece ordered has not moved)
      else for (Piece q : g.own(s)) if (q.moved > 0 || q.moveDone || q.battled) return;
    }
    else if (d.kind != Kind.ORDER) return;
    boolean priv = g.privateTac();
    for (String seat : g.tacPlaySeats()) {
      Collection<Tactician> held = priv ? g.tacticianHand(s, seat) : g.tacHands.get(s);
      if (!held.contains(Tactician.LEADER_BONUS_ORDERS)) continue;
      for (Piece p : g.own(s)) if ((bonusOrderable(g, p) || lboConvertible(g, p)) && mine(g, s, seat, p)) {
        String o = opt(Tactician.LEADER_BONUS_ORDERS, p) + (priv ? "@" + seat : "");
        if (!barred(g, o) && !l.contains(o)) l.add(o);
      }
    }
  }
  /**
   * LATE_ORDERS (Mark, 18 Nov 2026: "LBO or SS should remain playable - though not highlighted - during the movement
   * phase even, LUR during ordering, as long as pieces haven't moved"): from the hand on the piece, while ordering, moving
   * and in the combat phase before the first combat: Short Supply on a unit that has not moved, Leader Unit Reform on a
   * unit that has not moved with a Leader who was with it or next to it at the start of the turn; and on a unit given a
   * spare order, before it moves, the cards the window after the orders offers.
   */
  static void lateNow(Game g, Side s, List<String> l) {
    if (!on(g) || !g.lateFlex() || s != g.active || !g.procs.isEmpty()) return;
    Decision d = g.decision; if (d == null || d.side != s) return;
    if (d.kind == Kind.MOVE || d.kind == Kind.COMBAT) { if (g.combatBegun()) return; }
    else if (d.kind != Kind.ORDER) return;
    boolean priv = g.privateTac();
    for (String seat : g.tacPlaySeats()) {
      Collection<Tactician> held = priv ? g.tacticianHand(s, seat) : g.tacHands.get(s);
      String sfx = priv ? "@" + seat : "";
      if (held.contains(Tactician.LEADER_UNIT_REFORM)) for (Piece p : g.own(s)) if (reformable(g, p) && mine(g, s, seat, p)) add(g, l, opt(Tactician.LEADER_UNIT_REFORM, p) + sfx);
      if (held.contains(Tactician.SHORT_SUPPLY)) for (Piece p : g.pieces) if (!Orders.pieceMoved(g, p) && shortSuppliable(g, s, p) && mine(g, s, seat, p)) add(g, l, opt(Tactician.SHORT_SUPPLY, p) + sfx);
    }
    if (d.kind == Kind.ORDER) return;
    List<String> after = null;
    for (Piece p : g.own(s)) if (Orders.lateOrdered(g, p) && !Orders.pieceMoved(g, p)) {
      if (after == null) after = playable(g, s, Window.AFTER_ORDERS);
      for (String o : after) if (seatOf(o)[0].startsWith("TAC:") && seatOf(o)[0].endsWith(":" + p.id)) add(g, l, o);
    }
  }
  private static void add(Game g, List<String> l, String o) { if (!barred(g, seatOf(o)[0]) && !l.contains(o)) l.add(o); }
  /** Leader Unit Reform's Leader for p: one who was with it (first) or next to it at the start of the turn (LATE_ORDERS),
   *  or with it or next to it now; null if none. */
  static Piece reformLeader(Game g, Piece p) {
    Piece best = null;
    for (Piece l : g.own(p.side)) {
      if (!l.isLeader() || l.gone || l.hex == null || !SpecialRules.commands(g, l, p)) continue;
      Hex h = g.option(Game.LATE_ORDERS) ? g.startHex(l) : l.hex;
      if (h == null) continue;
      if (h.equals(p.hex)) return l;
      if (best == null && Board.distance(h, p.hex) == 1) best = l;
    }
    return best;
  }
  /** May card t be played on p now, while moving (kind MOVE) or in the combat phase (kind COMBAT)?
   *  Light Infantry Skirmish (LIS_MOVE): until the turn's first combat. FIX_1111 (Mark, 11 Nov 2026: "Not being able to
   *  play IFL is critical"; the window after the orders passes by itself when no card was armed while ordering, so the
   *  movement cards could never be played once the units were moving): Infantry Forward Leader and Loop-Hole Buildings
   *  until the unit battles (played after its move, its battle is as the card allows); Cavalry Forward and Artillery
   *  Reposition before the unit moves. */
  static boolean movePlay(Game g, Tactician t, Piece p, Kind k, boolean anyBattled) {
    switch (t) {
      case LIGHT_INFANTRY_SKIRMISH: return g.option(LIS_MOVE) && !anyBattled;
      case INFANTRY_FORWARD_LEADER:
        if (g.option(Game.IFL_ENGINE)) return k == Kind.MOVE && iflNow(g, p);
        // FIX_1111B (Mark, 11 Nov 2026): "on the unit currently selected to move, even if it
        // has started moving; NOT playable otherwise": while moving, on a unit that has not yet made its move (the screen
        // offers it on the unit picked up, its tentative move not yet sent); not in the combat phase
        if (g.option(Game.FIX_1111B)) return k == Kind.MOVE && p.moved == 0 && !p.moveDone && g.canStillMove(p);
        return g.option(Game.FIX_1111);
      case LOOP_HOLE_BUILDINGS:   // FIX_1111B (Mark: "play during combat setup"): in the combat phase on a unit that moved
        // onto a building this turn (the one the card lets battle); while moving, before the unit moves, as before
        if (g.option(Game.FIX_1111B) && k == Kind.COMBAT) return p.moved > 0 && building(g.board.terrain(p.hex));
        return g.option(Game.FIX_1111);
      case CAVALRY_FORWARD: case ARTILLERY_REPOSITION: return (t != Tactician.ARTILLERY_REPOSITION || !repositionBarred(g, p)) && g.option(Game.FIX_1111) && k == Kind.MOVE && p.moved == 0 && !p.moveDone && g.canStillMove(p);
      default: return false;
    }
  }
  /** IFL_ENGINE (Mark, 11 Nov 2026): "playable on the unit (Inf + ldr) currently selected to move, even if it has
   *  started moving. NOT playable otherwise." A unit yet to move (the screen offers it on the one picked up), or the
   *  unit moved last with no other piece moved and no battle since, not battled, that has come a shorter way from its
   *  starting hex (shortest non-stop legal route) than the card's allowance. */
  /** IFL_ENGINE: movement stays open after the last move while Infantry Forward Leader could still be played on the unit
   *  that has just moved (it qualifies, and the side could hold the card: Tactician cards in hand and a copy not yet
   *  discarded), so the player may play it and move on; judged without looking at the hand, so the pause tells the
   *  opponent nothing. */
  static boolean iflHold(Game g) {
    if (!g.option(Game.IFL_HOLD) || !g.option(Game.IFL_ENGINE) || !on(g) || g.iflMover < 0 || g.active == null) return false;
    Piece p = g.piece(g.iflMover);
    if (p == null || p.side != g.active || p.moved <= 0 || p.tac != null || !p.ordered || !free(g, p) || p.arm() != Arm.INFANTRY) return false;
    if (g.tacHands.get(g.active).isEmpty()) return false;   // no Tactician card in its hand (the count is public)
    int out = 0; for (Tactician t : g.tacDiscard) if (t == Tactician.INFANTRY_FORWARD_LEADER) out++;   // face up: discarded or played already
    if (out >= Tactician.INFANTRY_FORWARD_LEADER.count) return false;
    return iflNow(g, p) && iflUseful(g, p);
  }
  /** Would the card change anything for the unit that has just moved: a hex further to go, or a battle it could not
   *  otherwise make? (Mark, 11 Nov 2026: no prompt that cannot matter.) Worked out on the battlefield alone. */
  static boolean iflUseful(Game g, Piece p) {
    Tactician tac = p.tac; boolean done = p.moveDone, noB = p.noBattle; int moved = p.moved;
    boolean before = g.battleAllowedAfterMove(p);
    try {
      p.tac = Tactician.INFANTRY_FORWARD_LEADER; p.moved = g.iflDistance(p); p.moveDone = false;
      if (!g.iflOnward(p).isEmpty()) return true;
      if (before) return false;
      g.recheckBattle(p);
      return !p.noBattle && !Combat.targets(g, p).isEmpty();
    } finally { p.tac = tac; p.moveDone = done; p.noBattle = noB; p.moved = moved; }
  }
  static boolean iflNow(Game g, Piece p) {
    if (p.battled || p.isLeader() || attachedLeader(g, p) == null) return false;
    if (p.moved == 0 && !p.moveDone) return g.canStillMove(p);
    if (g.iflMover != p.id || p.fwCrossed) return false;
    Tactician was = p.tac; p.tac = Tactician.INFANTRY_FORWARD_LEADER;
    int allow; try { allow = g.moveAllowance(p); } finally { p.tac = was; }
    return g.iflDistance(p) < allow;
  }
  /** Terrain where a unit that moved in may not battle unless Loop-Hole Buildings is played (Game.move). */
  static boolean building(Terrain t) { return t == Terrain.TOWN || t == Terrain.CHURCH; }
  /** Plays one of {@link #duringMove}'s options. */
  static void playDuringMove(Game g, String o) {
    if (!duringMove(g, g.active).contains(o)) throw g.err("err.notLegalNow");
    String[] so = seatOf(o); Tactician t = Tactician.valueOf(so[0].split(":")[1]);
    Piece p = g.piece(Integer.parseInt(so[0].split(":")[2]));
    g.removeTac(g.active, t, so[1]); g.tacDiscard.add(t); g.tacSeat = so[1];
    mark(g, g.active, p); g.noteTacOn(p, t);
    g.log("log.tacPlayed", g.active, t, Msg.p(p));
    if (t == Tactician.LEADER_BONUS_ORDERS) { apply(g, g.active, t, p); return; }   // LBO_ORDERING: the extra order
    if (t == Tactician.SHORT_SUPPLY) { apply(g, g.active, t, p); return; }   // LATE_ORDERS: its hex next
    if (t == Tactician.LEADER_UNIT_REFORM) { reformLog(g, p); apply(g, g.active, t, p); return; }
    p.tac = t;
    if (t == Tactician.LIGHT_INFANTRY_SKIRMISH && p.moved > 0 && p.turnFrom != null && p.skirmishFrom == null) p.skirmishFrom = p.turnFrom;   // it may go back to where it started
    if (t != Tactician.LIGHT_INFANTRY_SKIRMISH && p.moved > 0) g.recheckBattle(p);   // played after its move: may it battle now?
    if (t == Tactician.INFANTRY_FORWARD_LEADER && g.option(Game.IFL_ENGINE) && p.moved > 0) { p.moved = g.iflDistance(p); p.moveDone = false; g.recheckBattle(p); }   // it may go on moving
  }

  /**
   * Cards played in place (Mark, 9 Nov 2026, as in the v4 and v5 modules): the Tactician cards side s could play now on
   * piece p from the hand, without a prompt. While ordering: the ordered-unit cards for p (they are played in the window
   * after the orders). In combat: the cards for p's attack on any of its targets (played as the attack is declared).
   * Options as the windows name them ("TAC:CARD:id", with "@seat" for private hands).
   */
  public static List<String> inPlace(Game g, Side s, Piece p) {
    List<String> out = new ArrayList<>();
    Decision d = g.decision();
    if (!on(g) || d == null || p == null || p.gone || p.hex == null || p.side != s || d.side != s) return out;
    if (d.kind == Kind.ORDER) {
      for (String o : playable(g, s, Window.AFTER_ORDERS)) if (seatOf(o)[0].endsWith(":" + p.id) && seatOf(o)[0].startsWith("TAC:")) out.add(o);
    } else if (d.kind == Kind.COMBAT && d.pieces.contains(p.id)) {
      for (Hex h : Combat.targets(g, p)) {
        boolean melee = Board.distance(p.hex, h) == 1 && Combat.meleeAllowed(g, p);
        for (String o : forAttack(g, s, Window.DECLARE, p, melee, h)) if (!out.contains(o)) out.add(o);
      }
    }
    if (d.kind == Kind.MOVE || d.kind == Kind.COMBAT || d.kind == Kind.ORDER)   // Light Infantry Skirmish while moving or before the first combat, Leader Bonus Orders until movement starts (LBO_ORDERING): played at once
      for (String o : duringMove(g, s)) if (seatOf(o)[0].endsWith(":" + p.id) && !out.contains(o)) out.add(o);
    return out;
  }
  /** A prompt that in-place play answers by itself: the window after the orders, and the attacker's at the declaration. */
  public static boolean inPlaceWindow(Decision d) {
    return d != null && d.kind == Kind.RESPOND && d.msg != null && (d.msg.key.equals("prompt.tactician.AFTER_ORDERS") || d.msg.key.equals("prompt.tactician.DECLARE"));
  }

  // ------------------------------------------------------------------ what may be played

  /**
   * The cards the side may play now. With private hands (EPIC 6 and 8 players) each option names the seat whose card it is
   * ("TAC:CARD:piece@L"), and a card is offered only on pieces in that seat's section(s).
   */
  static List<String> playable(Game g, Side s, Window w) {
    List<String> l = new ArrayList<>();
    if (!on(g)) return l;
    boolean priv = g.privateTac();
    for (String seat : g.tacPlaySeats()) {
      Set<Tactician> held = new LinkedHashSet<>(priv ? g.tacticianHand(s, seat) : g.tacHands.get(s));
      String sfx = priv ? "@" + seat : "";
      List<String> part = new ArrayList<>();
      for (Tactician t : held) {
        switch (w) {
          case BEFORE_ORDERS:
            if (t == Tactician.LEADER_UNIT_REFORM && !rollFirst(g)) for (Piece p : g.own(s)) if (reformable(g, p) && mine(g, s, seat, p)) part.add(opt(t, p));
            if (t == Tactician.SHORT_SUPPLY) for (Piece p : g.pieces) if (shortSuppliable(g, s, p) && mine(g, s, seat, p)) part.add(opt(t, p));
            if (t == Tactician.LEADER_BONUS_ORDERS && !g.option(Game.LBO_ORDERING)) for (Piece p : g.own(s)) if (bonusOrderable(g, p) && mine(g, s, seat, p)) part.add(opt(t, p));   // LBO_ORDERING: played while ordering (duringMove)
            break;
          case AFTER_ROLL:   // Leader Bonus Orders after an Élan or Rally roll (Mark, 10 Nov 2026; Borg, Nov 2015)
            if (t == Tactician.LEADER_BONUS_ORDERS && g.option(Game.ANSWERS_1110)) for (Piece p : g.own(s)) if (bonusOrderable(g, p) && mine(g, s, seat, p)) part.add(opt(t, p));
            if (t == Tactician.LEADER_UNIT_REFORM && rollFirst(g)) for (Piece p : g.own(s)) if (reformable(g, p) && mine(g, s, seat, p)) part.add(opt(t, p));   // ROLL_FIRST
            break;
          case AFTER_ORDERS:
            if (atCombat(g, t)) break;   // played at the combat (the cards' own timing)
            if (t.when == Tactician.When.ORDERED_UNIT || t == Tactician.CAVALRY_LEADER)
              for (Piece p : g.own(s)) if (onOrderedUnit(g, t, p) && mine(g, s, seat, p)) part.add(opt(t, p));
            break;
          case END_TURN:
            if (t == Tactician.CALL_FORWARD_RESERVES) for (Piece p : g.own(s)) if (!reserveHexes(g, p).isEmpty() && mine(g, s, seat, p)) part.add(opt(t, p));
            if (t == Tactician.CAPABLE_TACTICIAN && !g.tacDiscard.isEmpty()) part.add("TAC:" + t.name());
            break;
        }
      }
      if (w == Window.END_TURN) for (Tactician t : held) for (Piece p : g.own(s)) if (p.isLeader() && freeFor(g, s, p) && !leaderHexes(g, p).isEmpty() && mine(g, s, seat, p)) part.add("DEFAULT:" + t.name() + ":" + p.id);
      for (String o : part) if (!barred(g, o)) l.add(o + sfx);
    }
    l.addAll(Inspired.options(g, s, w));   // Leaders of Honor (Inspired Tacticians)
    return l;
  }
  /** GX02: no Tactician card on or against a Flank March unit until it is part of the battle. */
  static boolean barred(Game g, String o) {
    String[] p = o.split(":");
    if (p.length < 3) return false;
    try { return FlankMarch.tacticianBarred(g, g.piece(Integer.parseInt(p[2]))); } catch (RuntimeException e) { return false; }
  }
  /** May this seat's cards be played on the piece (always, unless hands are private)? */
  static boolean mine(Game g, Side s, String seat, Piece p) { return !g.privateTac() || g.tacSeatsFor(s, p).contains(seat); }
  /** "TAC:CARD:12@L" -> {"TAC:CARD:12", "L"}; the seat is null when the option names none. */
  static String[] seatOf(String o) { int i = o.indexOf('@'); return i < 0 ? new String[] { o, null } : new String[] { o.substring(0, i), o.substring(i + 1) }; }
  static String opt(Tactician t, Piece p) { return "TAC:" + t.name() + ":" + p.id; }

  /** No card yet this turn on this piece by its own side. */
  static boolean free(Game g, Piece p) { return freeFor(g, p.side, p); }
  /** No card yet this turn on this piece by side s (earlier games: by either side, nor on its attached Leader). */
  static boolean freeFor(Game g, Side s, Piece p) {
    if (p.march) return false;
    if (timing2(g)) return !g.tacUsedOn.contains(slotKey(s, p));
    return !g.tacUsedOn.contains(p.id) && !(rider(g, p) != null && g.tacUsedOn.contains(rider(g, p).id));
  }
  static Piece attachedLeader(Game g, Piece u) { Piece l = rider(g, u); return l != null && SpecialRules.commands(g, l, u) ? l : null; }   // TC01: a Leader leads only his own contingent (SCEN_1118)
  /** The friendly Leader on the unit's hex, whoever he leads (he goes where it goes). */
  static Piece rider(Game g, Piece u) { if (u.isLeader()) return null; Piece l = g.leaderAt(u.hex); return l != null && l.side == u.side ? l : null; }

  /**
   * The most blocks a unit may be restored to (Leader Unit Reform; rally = the Rally card, its Inspired Action, Vive
   * l'Empereur!). ANSWERS_1110B (Mark, 10 Nov 2026, Q23: "Reform is right": never above the unit's starting blocks):
   * both stop at the blocks it began the battle with (a Russian paper-strength unit deployed one block short is not
   * rallied to four; one the scenario or Mother Russia brought to four goes back to four). Before: Reform to its
   * deployed strength, Rally to its type's full strength.
   */
  static int restoreCap(Game g, Piece p, boolean rally) {
    if (!g.option(Game.ANSWERS_1110B)) return rally ? p.full() : p.deployCap();
    return p.startBlocks > 0 ? p.startBlocks : p.deployCap();
  }
  /** LATE_ORDERS: the play says which Leader passed the test (Mark, 18 Nov 2026: "The card play will need to indicate
   *  this test is passed"). */
  static void reformLog(Game g, Piece p) {
    Piece l = reformLeader(g, p); if (l == null) return;
    g.log(g.startHex(l).equals(p.hex) ? "log.reformLeaderWith" : "log.reformLeaderNext", Msg.p(l), Msg.p(p));
  }
  static boolean reformable(Game g, Piece p) {
    if (p.isLeader() || !g.onField(p) || p.blocks >= restoreCap(g, p, false) || !free(g, p)) return false;
    if (g.option(Game.LATE_ORDERS)) return !Orders.pieceMoved(g, p) && reformLeader(g, p) != null;   // a Leader with it or next to it at the start of the turn
    if (attachedLeader(g, p) != null) return true;
    for (Hex n : g.board.neighbours(p.hex)) { Piece l = g.leaderAt(n); if (l != null && l.side == p.side && SpecialRules.commands(g, l, p)) return true; }
    return false;
  }
  /** Tactician Short Supply: a unit friend or foe; not a lone Leader or a unit in square; Updated face: not an enemy unit
   *  with an attached Leader (the Classic face allows it; its Leader goes with it). */
  static boolean shortSuppliable(Game g, Side s, Piece p) {
    if (p.isLeader() || Game.isGarrison(p) || !g.onField(p) || p.inSquare() || !freeFor(g, s, p)) return false;
    if (g.updatedFace("TACTICIAN_SHORT_SUPPLY") && p.side != s && attachedLeader(g, p) != null) return false;
    if (g.shortSupplyBarred(s, p)) return false;
    return !Orders.shortSupplyHexes(g, p).isEmpty();
  }
  /** LBO_CONVERT: a unit with its Leader (or a Leader) already ordered by the Command card, not yet moved: Leader Bonus
   *  Orders takes over its order, and the card's order is free again (Mark, 23 Nov 2026). */
  static boolean lboConvertible(Game g, Piece p) {
    if (!g.option(Game.LBO_CONVERT) || !g.onField(p) || !p.ordered || p.extraOrder || p.orderCard != null || p.viaLeadership || !free(g, p)) return false;
    if (p.side != g.active || Orders.pieceMoved(g, p) || p.battled || g.catchUpLocked.contains(p.id) || SpecialRules.entered(g, p)) return false;
    if (g.takeCommandLeader() != null) return false;   // a Take Command chain: its orders hang together
    return p.isLeader() || attachedLeader(g, p) != null;
  }
  static boolean bonusOrderable(Game g, Piece p) {
    if (!g.onField(p) || p.ordered || !free(g, p)) return false;
    return p.isLeader() || attachedLeader(g, p) != null;
  }
  static boolean onOrderedUnit(Game g, Tactician t, Piece p) {
    if (p.isLeader() || !p.ordered || !g.onField(p) || !free(g, p)) return false;
    Arm a = p.arm(); boolean ldr = attachedLeader(g, p) != null;
    switch (t) {
      case ARTILLERY_COMBAT_BONUS: return a == Arm.ARTILLERY;
      case ARTILLERY_REPOSITION: return a == Arm.ARTILLERY && !repositionBarred(g, p);
      case BREAK_THE_SQUARE: case CAVALRY_FORWARD: return a == Arm.CAVALRY;
      case CAVALRY_LEADER: return a == Arm.CAVALRY && ldr;
      case INFANTRY_FORWARD_LEADER: case INFANTRY_MELEE_LEADER: case INFANTRY_RANGED_LEADER: case INSPIRED_INFANTRY_LEADER: return a == Arm.INFANTRY && ldr;
      case LIGHT_INFANTRY_SKIRMISH: return a == Arm.INFANTRY && p.type.is(Trait.LIGHT_INF);
      case LOOP_HOLE_BUILDINGS: case SAPPERS: case SUPERB_INFANTRY_TRAINING: return a == Arm.INFANTRY;
      default: return false;
    }
  }

  /** Call Forward Reserves: from its baseline to an open hex of the same section next to a friendly Leader, or onto a lone
   *  friendly Leader's hex. */
  /** Games started from 0.1.40 play the Updated Design of Call Forward Reserves as Richard Borg modified it. */
  static final String CFR_RB = "CFR_RB";
  /** Games from 0.1.81: Call Forward Reserves finds its hexes before the card is marked as played on the unit. From 0.1.71
   *  (one card per piece by each side) the mark came first, so the unit was no longer "free" and the card did nothing. */
  static final String CFR_HEXES = "CFR_HEXES";
  /** Games from 0.1.89: Capable Tactician closes the end-of-turn window; no Tactician card may follow it. */
  static final String CT_LAST = "CT_LAST";
  /**
   * Why card t may not be played on piece p for its own action now, as a message key ("ui.tacWhy.*") and its arguments
   * {card, piece}; null when nothing more specific than "not on this piece" can be said. For the screen (Mark and Lars,
   * EPIC15 Friedland, 30 Nov 2026 [t10.4.338]: a click on a unit Call Forward Reserves could not take did nothing).
   */
  /**
   * When a card is played, for the timing tag on the cards in the hand (Mark and Lars's Epic Friedland, 30 Nov 2026: when
   * a Tactician card can be played was not obvious): START (after the Command card, before ordering), ORDERS (on an
   * ordered unit, before it moves), ORDERING (while ordering), COMBAT (when its unit's battle is declared), AFTER (after its unit's battle),
   * DEFEND (by the side attacked), EITHER (by either side when a battle is declared), END (at the end of the turn).
   */
  public static String phase(Game g, Tactician t) {
    switch (t) {
      case LEADER_BONUS_ORDERS: return g.option(Game.LBO_ORDERING) ? "ORDERING" : "START";
      case LEADER_UNIT_REFORM: case SHORT_SUPPLY: return "START";
      case CALL_FORWARD_RESERVES: case CAPABLE_TACTICIAN: return "END";
      case BATTLEFIELD_SMOKE: case CAVALRY_LEADER: return "EITHER";
      case INSPIRED_INFANTRY_LEADER: case BREAK_THE_SQUARE: return atCombat(g, t) ? "AFTER" : "ORDERS";
      default:
        if (t.when == Tactician.When.OFF_TURN) return "DEFEND";
        return atCombat(g, t) ? "COMBAT" : "ORDERS";
    }
  }
  public static String[] whyNot(Game g, Tactician t, Piece p) {
    if (p == null || t == null) return null;
    if (t == Tactician.CALL_FORWARD_RESERVES) {
      if (p.isLeader()) return new String[] { "ui.tacWhy.cfrLeader" };
      if (p.side != g.active) return new String[] { "ui.tacWhy.ownUnit" };
      if (!g.onField(p)) return null;
      if (p.hex.r != g.board.baselineRow(p.side)) return new String[] { "ui.tacWhy.cfrBaseline" };
      if (!free(g, p)) return new String[] { "ui.tacWhy.used" };
      if (reserveHexes(g, p).isEmpty()) return new String[] { "ui.tacWhy.cfrNoHex" };
      return null;
    }
    if (t.when == Tactician.When.ORDERED_UNIT || t == Tactician.CAVALRY_LEADER) {
      if (p.side != g.active) return new String[] { "ui.tacWhy.ownUnit" };
      if (p.isLeader()) return new String[] { "ui.tacWhy.unitNotLeader" };
      if (!p.ordered) return new String[] { "ui.tacWhy.notOrdered" };
      if (!free(g, p)) return new String[] { "ui.tacWhy.used" };
      if (t == Tactician.SUPERB_INFANTRY_TRAINING && p.arm() == Arm.INFANTRY && g.onField(p)) {   // Mark, 1 Dec 2026: SIT "hard to get right"
        if (p.moved == 0) return new String[] { "ui.tacWhy.sitNotMoved" };
        if (g.adjacentToEnemyUnit(p.hex, p.side)) return new String[] { "ui.tacWhy.sitMelee" };
      }
      return new String[] { "ui.tacWhy.wrongType" };
    }
    return null;
  }
  static List<Hex> reserveHexes(Game g, Piece p) {
    List<Hex> l = new ArrayList<>();
    if (p.isLeader() || Game.isGarrison(p) || !g.onField(p) || !free(g, p) || p.hex.r != g.board.baselineRow(p.side)) return l;
    EnumSet<Section> sec = g.board.screenSections(p.hex);
    for (Hex h : g.board.allHexes()) {
      if (h.equals(p.hex) || g.unitAt(h) != null || g.impassable(h, p)) continue;
      EnumSet<Section> hs = g.board.screenSections(h); hs.retainAll(sec); if (hs.isEmpty()) continue;
      Piece lone = g.leaderAt(h);
      // CFR_ONE_LEADER: a unit with its own Leader may not join another Leader (the card never separates them)
      if (lone != null) { if (lone.side == p.side && !(g.option(Game.CFR_ONE_LEADER) && rider(g, p) != null)) l.add(h); continue; }
      // Classic (wording clarified): a hex with no terrain adjacent to a friendly Leader. Updated Design (Richard Borg,
      // games from 0.1.40): any hex adjacent to a friendly Leader
      if (!(g.option(CFR_RB) && g.updatedFace("CALL_FORWARD_RESERVES")) && g.board.terrain(h) != Terrain.CLEAR) continue;
      for (Hex n : g.board.neighbours(h)) { Piece ld = g.leaderAt(n); if (ld != null && ld.side == p.side && !n.equals(p.hex) && SpecialRules.commands(g, ld, p)) { l.add(h); break; } }
    }
    return l;
  }

  /** Default action: a Leader moves up to 3 hexes (terrain restrictions apply; not through enemy units; ends on an
   *  empty hex or a friendly unit). */
  static List<Hex> leaderHexes(Game g, Piece l) {
    List<Hex> out = new ArrayList<>();
    Map<Hex, Integer> dist = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>(); dist.put(l.hex, 0); q.add(l.hex);
    while (!q.isEmpty()) {
      Hex h = q.poll(); int d = dist.get(h);
      if (d > 0) {
        Piece u = g.unitAt(h), o = g.leaderAt(h);
        if ((u == null || u.side == l.side) && o == null) out.add(h);
      }
      if (d == 3) continue;
      if (d > 0 && g.stopTerrain(g.board.terrain(h))) continue;
      for (Hex n : g.board.neighbours(h)) {
        if (dist.containsKey(n) || g.impassable(n, l)) continue;
        Piece u = g.unitAt(n); if (u != null && u.side != l.side) continue;
        Piece el = g.leaderAt(n); if (el != null && el.side != l.side && g.option(Game.REVIEW_1118)) continue;   // nor through an enemy Leader (Core p. 8; REVIEW_1118)
        dist.put(n, d + 1); q.add(n);
      }
    }
    return out;
  }

  /** The way a Leader's default move goes to {@code to}, by the same rules as {@link #leaderHexes} (up to 3 hexes, not
   *  through enemy units, stopping terrain ends it), nearest the straight line among the shortest: kept in
   *  {@link Game#routes} so the board and films draw the legal way, never through the enemy (core standard "Moves along a
   *  legal route"; Mark, 17 Dec 2026, Epic Medellín film [t12.5.733]: "the movement track follows a path through
   *  enemy (illegal) ... should follow a legal path"). Null if there is none. */
  static List<Hex> leaderWay(Game g, Piece l, Hex to) {
    if (l.hex == null || to == null) return null;
    Map<Hex, Integer> dist = new HashMap<>(); Map<Hex, Hex> prev = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>();
    dist.put(l.hex, 0); q.add(l.hex);
    final double ax = l.hex.x(), ay = l.hex.r * 1.732, bx = to.x(), by = to.r * 1.732;
    while (!q.isEmpty()) {
      Hex h = q.poll(); int d = dist.get(h);
      if (h.equals(to)) break;
      if (d == 3) continue;
      if (d > 0 && g.stopTerrain(g.board.terrain(h))) continue;
      List<Hex> ns = new ArrayList<>(g.board.neighbours(h));
      ns.sort(Comparator.comparingDouble(n -> Game.lineDist(n, ax, ay, bx, by)));
      for (Hex n : ns) {
        if (dist.containsKey(n) || g.impassable(n, l)) continue;
        Piece u = g.unitAt(n); if (u != null && u.side != l.side) continue;
        Piece el = g.leaderAt(n); if (el != null && el != l && el.side != l.side && g.option(Game.REVIEW_1118)) continue;
        dist.put(n, d + 1); prev.put(n, h); q.add(n);
      }
    }
    if (!prev.containsKey(to)) return null;
    LinkedList<Hex> way = new LinkedList<>();
    for (Hex h = to; h != null; h = prev.get(h)) way.addFirst(h);
    return way;
  }

  // ------------------------------------------------------------------ the window

  static final class WindowProc implements Game.Proc {
    final Window w; final Side side; boolean done;
    /** The combat windows: the attacking unit, melee or not, and the target. */
    final int att; final boolean melee; final Hex target;
    /** The batteries joining the combat (REVIEW_1118: their own artillery cards, one card, one unit). */
    final List<Integer> cac;
    WindowProc(Window w, Side side) { this(w, side, -1, false, null); }
    WindowProc(Window w, Side side, int att, boolean melee, Hex target) { this(w, side, att, melee, target, Collections.emptyList()); }
    WindowProc(Window w, Side side, int att, boolean melee, Hex target, List<Integer> cac) { this.w = w; this.side = side; this.att = att; this.melee = melee; this.target = target; this.cac = new ArrayList<>(cac); }
    List<String> options(Game g) {
      if (att < 0) return playable(g, side, w);
      List<String> l = forAttack(g, side, w, g.piece(att), melee, target);
      for (String o : forPartners(g, side, w, cac)) if (!l.contains(o)) l.add(o);
      return l;
    }
    @Override public Decision run(Game g) {
      if (done) return null;
      List<String> l = options(g);
      if (l.isEmpty()) { done = true; return null; }
      Decision d = g.dec(Kind.RESPOND, side, "prompt.tactician." + w, side);
      d.options.add("PASS"); d.options.addAll(l);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND) return false;
      String o = a.arg(0);
      if ("PASS".equals(o)) { done = true; return true; }
      if (!options(g).contains(o)) return false;
      if (o.startsWith("LOH:")) { Inspired.accept(g, o); return true; }
      String[] so = seatOf(o); String seat = so[1];
      String[] f = so[0].split(":");
      Tactician t = Tactician.valueOf(f[1]);
      Piece p = f.length > 2 ? g.piece(Integer.parseInt(f[2])) : null;
      g.removeTac(side, t, seat); g.tacDiscard.add(t); g.tacSeat = seat;
      List<Hex> reserves = t == Tactician.CALL_FORWARD_RESERVES && p != null && !f[0].equals("DEFAULT") && g.option(CFR_HEXES) ? reserveHexes(g, p) : null;
      if (p != null) { mark(g, side, p); g.noteTacOn(p, t); }
      if (f[0].equals("DEFAULT")) { g.log("log.tacDefault", side, t, Msg.p(p)); pick(g, side, p, leaderHexes(g, p), "DEFAULT"); return true; }
      if (p != null) g.log("log.tacPlayed", side, t, Msg.p(p)); else g.log("log.tacPlayedAlone", side, t);
      if (reserves != null) pick(g, side, p, reserves, "RESERVES"); else apply(g, side, t, p);
      if (w == Window.AFTER_BATTLE && t == Tactician.ARTILLERY_REPOSITION) g.push(new MoveAfterProc(p.id, "REPOSITION"));   // move 2 now
      if (t == Tactician.CAPABLE_TACTICIAN && g.option(CT_LAST)) done = true;   // the turn's last card: no more Tactician cards after it (Mark, 8 Nov 2026)
      if (att >= 0 && (cac.isEmpty() || !g.option(Game.REVIEW_1118))) done = true;   // one card at a combat (REVIEW_1118, batteries joining: one per unit)
      return true;
    }
  }

  /** Open a window for the side (skipped when it holds nothing playable); returns whether it was opened. */
  /** ROLL_FIRST: a Rally or Elan still to roll this turn, so Leader Unit Reform waits for its roll (the window after it). */
  static boolean rollFirst(Game g) {
    return g.option(Game.ROLL_FIRST) && (g.effective == Card.RALLY || (g.effective == Card.ELAN && g.elanPre == null));
  }
  static boolean open(Game g, Window w, Side s) {
    if (!on(g) || playable(g, s, w).isEmpty()) return false;
    g.push(new WindowProc(w, s));
    g.pump();   // offer it now (the caller may already have set the phase's own decision)
    return true;
  }

  // ------------------------------------------------------------------ effects

  static void apply(Game g, Side s, Tactician t, Piece p) {
    switch (t) {
      case LEADER_UNIT_REFORM: {
        List<Face> f = g.rollDice(2);
        int n = 0; Face match = p.arm() == Arm.INFANTRY ? Face.INFANTRY : p.arm() == Arm.CAVALRY ? Face.CAVALRY : Face.ARTILLERY;
        for (Face x : f) if (x == Face.FLAG || x == match) n++;
        int gain = Math.max(0, Math.min(n, restoreCap(g, p, false) - p.blocks)); p.blocks += gain;
        g.rolls.add(new Combat.Roll(s, Msg.of("roll.reform", Msg.p(p)), f, p.id));
        g.log("log.tacReform", Msg.p(p), Msg.dice(f), gain);
        break;
      }
      case SHORT_SUPPLY: pick(g, p.side, p, Orders.shortSupplyHexes(g, p), "SHORT_SUPPLY"); break;
      case LEADER_BONUS_ORDERS: {
        p.ordered = true; p.extraOrder = true;
        Piece al = rider(g, p); if (al != null) { al.ordered = true; al.extraOrder = true; }
        if (p.isLeader() && g.option(Game.SHAKEDOWN_1110C)) { Piece u = g.unitAt(p.hex); if (u != null && u.side == p.side) p.detachOrdered = true; }   // the Leader alone: ordered apart from his unit
        break;
      }
      case CALL_FORWARD_RESERVES: pick(g, s, p, reserveHexes(g, p), "RESERVES"); break;
      case CAPABLE_TACTICIAN: g.push(new ChooseDiscardProc(s, g.tacSeat)); break;
      default: p.tac = t;   // ordered-unit cards: read by movement and combat
    }
  }

  /** A hex choice that completes a card (Short Supply, Call Forward Reserves, a default action). */
  static void pick(Game g, Side s, Piece p, List<Hex> hexes, String what) {
    if (hexes.isEmpty()) return;
    g.push(new HexProc(s, p.id, hexes, what));
  }
  static final class HexProc implements Game.Proc {
    final Side side; final int pid; final List<Hex> hexes; final String what; boolean done;
    HexProc(Side s, int pid, List<Hex> h, String what) { side = s; this.pid = pid; hexes = new ArrayList<>(h); this.what = what; }
    @Override public Decision run(Game g) {
      if (done) return null;
      Decision d = g.dec(Kind.SELECT_HEX, side, "prompt.tacHex." + what, side, Msg.p(g.piece(pid)));
      d.hexes.addAll(hexes); d.pieces.add(pid);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.SELECT_HEX) return false;
      Hex h = Board.parse(a.arg(0)); if (!hexes.contains(h)) return false;
      Piece p = g.piece(pid);
      Piece rider = p.isLeader() ? null : rider(g, p);
      if ("DEFAULT".equals(what) && p.isLeader()) { List<Hex> way = leaderWay(g, p, h); g.routes.remove(p.id); if (way != null) g.routes.put(p.id, way); }   // the legal way, for the board's animation
      p.hex = h; if (rider != null) rider.hex = h;
      g.log("log.tacMoved." + what, Msg.p(p), h);
      g.refreshObjectives();
      done = true; return true;
    }
  }
  /** Capable Tactician: take any card of the Tactician discards into hand (not playable this turn: it is the turn's end). */
  static final class ChooseDiscardProc implements Game.Proc {
    final Side side; final String seat; boolean done;
    ChooseDiscardProc(Side s, String seat) { side = s; this.seat = seat; }
    @Override public Decision run(Game g) {
      if (done) return null;
      Set<Tactician> l;
      if (g.option(Game.CT_OTHER_COPY)) { List<Tactician> rest = new ArrayList<>(g.tacDiscard); rest.remove(Tactician.CAPABLE_TACTICIAN); l = new LinkedHashSet<>(rest); }   // only the copy just played is left out
      else { l = new LinkedHashSet<>(g.tacDiscard); l.remove(Tactician.CAPABLE_TACTICIAN); }
      List<String> rec = Inspired.capableRecover(g, side);   // Inspired Tacticians: or Recover a Fatigued Personality card
      if (l.isEmpty() && rec.isEmpty()) { done = true; return null; }
      Decision d = g.dec(Kind.RESPOND, side, "prompt.capableTactician", side);
      for (Tactician t : l) d.options.add("TAKE:" + t.name());
      d.options.addAll(rec);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND) return false;
      if (a.arg(0).startsWith("RECOVER:") && Inspired.capableRecover(g, side).contains(a.arg(0))) {
        Inspired.recover(g, g.it.honors.get(Integer.parseInt(a.arg(0).substring(8)))); done = true; return true;
      }
      if (!a.arg(0).startsWith("TAKE:")) return false;
      Tactician t = Tactician.valueOf(a.arg(0).substring(5));
      if (!g.tacDiscard.remove(t)) return false;
      g.addTac(side, t, seat); g.log("log.capableTactician", side);
      done = true; return true;
    }
  }

  // ------------------------------------------------------------------ effects read elsewhere

  /** Play a Tactician card from a side's hand on a piece (outside a window): discard it, mark the piece, log it. */
  static void spend(Game g, Side s, Tactician t, Piece on) { spend(g, s, t, on, null); }
  /** As above, from the given seat's cards (private hands). */
  static void spend(Game g, Side s, Tactician t, Piece on, String seat) {
    g.removeTac(s, t, seat); g.tacDiscard.add(t);
    if (on != null) { mark(g, s, on); g.noteTacOn(on, t); g.log("log.tacPlayed", s, t, Msg.p(on)); }
    else g.log("log.tacPlayedAlone", s, t);
  }
  static boolean holds(Game g, Side s, Tactician t) { return on(g) && g.tacHands.get(s).contains(t); }
  /** Hold the Line Leader: the side's unit, adjacent to a friendly Leader or with one attached, may ignore all flags. */
  static boolean holdTheLine(Game g, Piece u) {
    if (!holds(g, u.side, Tactician.HOLD_THE_LINE_LEADER) || u.isLeader() || !free(g, u)) return false;
    if (g.privateTac() && g.tacHoldersFor(u.side, Tactician.HOLD_THE_LINE_LEADER, u).isEmpty()) return false;   // held by this unit's commander
    if (attachedLeader(g, u) != null) return true;
    for (Hex n : g.board.neighbours(u.hex)) { Piece l = g.leaderAt(n); if (l != null && l.side == u.side && SpecialRules.commands(g, l, u)) return true; }
    return false;
  }

  /** A unit's short move outside the movement phase (Artillery Reposition after it battles; a skirmisher going back):
   *  the owner picks a hex or declines. */
  static final class MoveAfterProc implements Game.Proc {
    final int pid; final String what; List<Hex> hexes; boolean done;
    MoveAfterProc(int pid, String what) { this.pid = pid; this.what = what; }
    @Override public Decision run(Game g) {
      Piece p = g.piece(pid);
      if (done || p.gone) return null;
      if (hexes == null) {   // worked out once the combat is over
        hexes = new ArrayList<>();
        if (what.equals("REPOSITION")) hexes.addAll(within(g, p, 2));
        else if (g.option(Game.ANSWERS_1110)) {   // back to its starting hex if it legally may, or stay where it fired from (#164)
          if (skirmishBackOk(g, p)) { hexes.add(p.skirmishFrom); hexes.add(p.hex); }
        }
        else if (p.skirmishFrom != null && g.unitAt(p.skirmishFrom) == null && !p.skirmishFrom.equals(p.hex)) hexes.add(p.skirmishFrom);
      }
      if (hexes.isEmpty()) return null;
      Decision d = g.dec(Kind.ADVANCE, p.side, "prompt.moveAfter." + what, Msg.p(p));
      d.hexes.addAll(hexes); d.canDecline = true; d.pieces.add(pid);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done) return false;
      if (a.type == Action.Type.DECLINE) { done = true; return true; }
      if (a.type != Action.Type.ADVANCE) return false;
      Hex h = Board.parse(a.arg(0)); if (hexes == null || !hexes.contains(h)) return false;
      Piece p = g.piece(pid), rider = rider(g, p);
      if (h.equals(p.hex)) { g.log("log.skirmishStays", Msg.p(p), h); done = true; return true; }   // stays where it fired from (ANSWERS_1110)
      p.hex = h; if (rider != null) rider.hex = h;
      g.log("log.movesOn", Msg.p(p), h); g.refreshObjectives();
      done = true; return true;
    }
  }
  /**
   * Light Infantry Skirmish, after its ranged combat (ANSWERS_1110, Mark, 10 Nov 2026, #164: "It may return to its
   * starting hex only - IF it's legal to return there. OR it stays put where it fired from"): the starting hex is empty
   * of units (a friendly lone Leader there joins it, unless the unit already has one with it; an enemy Leader bars it) and
   * the unit can get back there as the card moves it: up to 3 hexes, through friendly units and non-impassable terrain,
   * not through enemy units or Leaders.
   * ANSWERS_1110B (Mark, 10 Nov 2026, Q34: "only the hex itself, since it has a route according to the card rules"):
   * only the hex must be legal to enter; the way back is not traced.
   */
  static boolean skirmishBackOk(Game g, Piece p) {
    Hex from = p.skirmishFrom;
    if (from == null || p.hex == null || from.equals(p.hex) || !g.board.onBoard(from)) return false;
    Piece u = g.unitAt(from), l = g.leaderAt(from);
    if (u != null && u != p) return false;
    if (l != null && (l.side != p.side || rider(g, p) != null)) return false;
    if (g.option(Game.ANSWERS_1110B)) return true;   // the hex itself only (Q34)
    Map<Hex, Integer> dist = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>();
    dist.put(p.hex, 0); q.add(p.hex);
    while (!q.isEmpty()) {
      Hex h = q.poll(); int d = dist.get(h);
      if (h.equals(from)) return true;
      if (d == 3) continue;
      for (Hex n : g.board.neighbours(h)) {
        if (dist.containsKey(n) || g.impassable(n, p)) continue;
        Piece nu = g.unitAt(n), nl = g.leaderAt(n);
        if ((nu != null && nu.side != p.side) || (nl != null && nl.side != p.side)) continue;
        dist.put(n, d + 1); q.add(n);
      }
    }
    return false;
  }
  /** Empty hexes a unit can reach in up to n steps (terrain stops apply; not through other units). */
  static List<Hex> within(Game g, Piece p, int n) {
    List<Hex> out = new ArrayList<>(); Map<Hex, Integer> dist = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>();
    dist.put(p.hex, 0); q.add(p.hex);
    while (!q.isEmpty()) {
      Hex h = q.poll(); int d = dist.get(h);
      if (d > 0) out.add(h);
      if (d == n || (d > 0 && g.stopsAt(h, p))) continue;
      for (Hex m : g.board.neighbours(h)) {
        if (dist.containsKey(m) || g.impassable(m, p) || g.unitAt(m) != null || g.leaderAt(m) != null) continue;
        dist.put(m, d + 1); q.add(m);
      }
    }
    return out;
  }

  /** Extra hexes of movement from an ordered-unit card (Cavalry Forward, Infantry Forward Leader, Artillery Reposition). */
  static int extraMove(Game g, Piece p, int base) {
    if (p.tac == null) return 0;
    switch (p.tac) {
      case CAVALRY_FORWARD: return 1;
      case INFANTRY_FORWARD_LEADER: return attachedLeader(g, p) != null ? 1 : 0;
      case ARTILLERY_REPOSITION: case LIGHT_INFANTRY_SKIRMISH: return Math.max(0, 3 - base);
      default: return 0;
    }
  }
  /** Extra battle dice from an ordered-unit card. */
  static int extraDice(Game g, Piece a, boolean melee, boolean active) {
    if (a.tac == null) return 0;
    if (a.tacSpent && !active && g.option(Combat.CARDS_2611)) return 0;   // a defender's card: for the one battle back it was played for
    if (a.tacSpent && active && g.option(Combat.LEADER_ONE) && Combat.oneCombatCard(a.tac)) return 0;   // an attacker's: for one combat
    switch (a.tac) {
      case BATTLE_BACK_BONUS: return melee && !active ? 1 : 0;
      case ARTILLERY_COMBAT_BONUS: return 1;
      case INFANTRY_MELEE_LEADER: return melee && attachedLeader(g, a) != null ? 1 : 0;
      case INFANTRY_RANGED_LEADER: return !melee && attachedLeader(g, a) != null ? 1 : 0;
      case CAVALRY_LEADER: return melee && attachedLeader(g, a) != null ? 1 : 0;
      default: return 0;
    }
  }
}

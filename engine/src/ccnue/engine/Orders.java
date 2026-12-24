// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.util.*;

/** The Order phase for every Command card, plus Scout card choice and Short Supply. */
final class Orders {
  private Orders() {}

  /** Own pieces the current card may order (EPIC Tactic cards: only in their section). */
  static List<Piece> own(Game g) { List<Piece> l = new ArrayList<>(); for (Piece p : g.own(g.active)) if (Epic.inPlay(g, p) && !FlankMarch.marchPiece(p)) l.add(p); return l; }   // GX02: no Command card orders the Flank March

  static void begin(Game g) {
    if (!g.tacBeforeDone) { g.tacBeforeDone = true; if (Tactics.open(g, Tactics.Window.BEFORE_ORDERS, g.active)) { g.pendingAfterWindow = 2; return; } }
    Card c = g.effective; Side s = g.active;
    switch (c) {
      case FIRST_STRIKE: g.noOrdersPossible(); return;
      case SHORT_SUPPLY: shortSupplyPick(g); return;
      case GIVE_THEM_COLD_STEEL: {
        int n = 0;
        for (Piece p : own(g)) if (!p.isLeader() && (g.option(Game.REVIEW_1118) ? g.adjacentToEnemy(p.hex, s) : g.adjacentToEnemyUnit(p.hex, s))) { p.ordered = true; n++; }   // REVIEW_1118 (Mark, 18 Nov 2026): a lone enemy Leader next to it counts
        if (n == 0) { g.noOrdersPossible(); return; }
        g.log("log.coldSteelOrders", n);
        g.beginMovement(); return;
      }
      case LEADERSHIP: {
        List<Piece> ldrs = new ArrayList<>(); for (Piece p : own(g)) if (p.isLeader()) ldrs.add(p);
        if (ldrs.isEmpty()) { orderOrAuto(g, Msg.of("note.noLeaders")); return; }
        for (Piece l : ldrs) {
          l.ordered = true;
          Piece u = g.unitAt(l.hex);
          if (u != null && !(g.option(Game.SHAKEDOWN_1110C) && u.ordered) && SpecialRules.commands(g, l, u)) { u.ordered = true; u.viaLeadership = true; }   // TC01: his own contingent (SCEN_1118)   // (not a unit another card ordered)
        }
        g.log("log.leadershipOrders", ldrs.size());
        g.beginMovement(); return;
      }
      case FORCE_MARCH: {
        boolean anyInf = false; for (Piece p : own(g)) if (p.arm() == Arm.INFANTRY) anyInf = true;
        if (!anyInf) { orderOrAuto(g, Msg.of("note.noInfantry")); return; }
        Decision d = g.dec(Kind.ORDER_SECTION, s, "prompt.forceMarch", s);
        for (Flank f : Flank.values()) d.options.add(f.name());
        g.decision = d; return;
      }
      case ELAN: {
        if (g.elanPre != null) {   // EPIC: rolled before the ordering began (ELAN_FIRST)
          g.elanInf += g.elanPre[0]; g.elanCav += g.elanPre[1]; g.elanArt += g.elanPre[2]; g.elanLdr += g.elanPre[3]; g.elanPre = null;
          elanNext(g); return;
        }
        List<Face> roll = g.rollDice(g.command);
        { Combat.Roll cr = new Combat.Roll(s, Msg.of("roll.elan"), roll, -1); cr.section = playedSection(g); g.rolls.add(cr); }
        for (Face f : roll) { if (f == Face.INFANTRY) g.elanInf++; else if (f == Face.CAVALRY) g.elanCav++; else if (f == Face.ARTILLERY) g.elanArt++; else if (f == Face.FLAG) g.elanLdr++; }
        g.log("log.elanRolls", Msg.dice(roll));
        if (afterRoll(g)) return;   // Leader Bonus Orders may be played now (ANSWERS_1110)
        g.elanInf = g.elanInf; elanNext(g); return;
      }
      case RALLY: {
        List<Face> roll = g.rollDice(g.command);
        { Combat.Roll cr = new Combat.Roll(s, Msg.of("roll.rally"), roll, -1); cr.section = playedSection(g); g.rolls.add(cr); }
        g.rallyLeft = new int[3];
        for (Face f : roll) { if (f == Face.INFANTRY) g.rallyLeft[0]++; else if (f == Face.CAVALRY) g.rallyLeft[1]++; else if (f == Face.ARTILLERY) g.rallyLeft[2]++; }
        g.log("log.rallyRolls", Msg.dice(roll));
        if (afterRoll(g)) return;   // Leader Bonus Orders may be played now (ANSWERS_1110)
        rallyNext(g); return;
      }
      default:
        if (SpecialRules.entryOffer(g)) return;   // TC01, MB04: reinforcements enter as the card's orders (SCEN_1118)
        if (c.isTakeCommand()) {
          if (orderable(g).isEmpty()) { g.noOrdersPossible(); return; }
          orderDecision(g, null); return;
        }
        if (c.section) {
          if (orderable(g).isEmpty()) { g.noOrdersPossible(); return; }
          orderOrAuto(g, null); return;
        }
        // Bayonet Charge, Bombard, Cavalry Charge, Fire and Hold, La Grande Manoeuvre
        if (orderable(g).isEmpty()) { g.noOrdersPossible(); return; }
        if (typeLimitedFallback(g)) g.markFallback(g.effective);
        orderOrAuto(g, typeLimitedFallback(g) ? Msg.of("note.noTroopType") : null);
    }
  }

  static String faces(List<Face> l) { StringBuilder sb = new StringBuilder(); for (Face f : l) { if (sb.length() > 0) sb.append(", "); sb.append(f.sym()); } return sb.toString(); }

  // --------------------------------------------------------------- generic order selection

  /** True when a tactic card's troop type is absent, so it orders one unit of the player's choice. */
  static boolean typeLimitedFallback(Game g) {
    Card c = g.effective; if (c.section) return false;
    if (c == Card.LEADERSHIP && g.option(Combat.CARDS_2611)) { for (Piece p : own(g)) if (p.isLeader()) return false; return true; }   // no Leaders: 1 unit of your choice
    for (Piece p : own(g)) if (!p.isLeader() && tacticType(c, p)) return false;
    switch (c) { case BAYONET_CHARGE: case BOMBARD: case CAVALRY_CHARGE: case FIRE_AND_HOLD: case LEADERSHIP: case FORCE_MARCH: return true; default: return false; }
  }
  static boolean tacticType(Card c, Piece p) {
    switch (c) {
      case BAYONET_CHARGE: case FORCE_MARCH: return p.arm() == Arm.INFANTRY;
      case BOMBARD: return p.arm() == Arm.ARTILLERY;
      case CAVALRY_CHARGE: return p.arm() == Arm.CAVALRY || (p.type != null && p.type.is(Trait.HORSE_ART));
      case FIRE_AND_HOLD: return p.arm() == Arm.INFANTRY || p.arm() == Arm.ARTILLERY;
      case LA_GRANDE_MANOEUVRE: return !p.inSquare();
      default: return true;
    }
  }
  static boolean fireAndHoldChance(Game g, Piece p) {
    if (g.option(Game.REVIEW_1118) && p.inSquare()) return true;   // a square may be ordered to come out of square, however far from the enemy (Mark, 18 Nov 2026)
    if (p.type == null || p.type.range < 2) return false;
    for (Piece e : g.pieces) if (!e.gone && e.hex != null && e.side != p.side && !e.isLeader() && Board.distance(e.hex, p.hex) <= p.type.range + 3) return true;
    return false;
  }
  static int tacticLimit(Game g) { return typeLimitedFallback(g) ? 1 : 4; }

  static void orderDecision(Game g, Msg note) {
    Side s = g.active;
    Decision d = note == null ? g.dec(Kind.ORDER, s, "prompt.order", s, g.effective) : g.dec(Kind.ORDER, s, "prompt.orderNote", s, g.effective, note);
    d.pieces.addAll(orderable(g));
    for (Piece p : g.own(s)) if (p.ordered && p.orderCard == null && !p.extraOrder && !d.pieces.contains(p.id) && !g.catchUpLocked.contains(p.id) && !SpecialRules.entered(g, p)) d.pieces.add(p.id);   // (TC01, MB04: a unit that has entered stays ordered)
    d.max = remaining(g);
    g.decision = d;
    if (g.option(Game.LATE_ORDERS)) g.marks.put("ORDDEC:" + g.turn + ":" + g.active, 1);   // spare orders may follow (LATE_ORDERS)
  }

  /** Pieces that could be added to the current orders. */
  static List<Integer> orderable(Game g) {
    List<Integer> l = new ArrayList<>();
    for (Piece p : own(g)) if (!p.ordered && canAdd(g, p)) l.add(p.id);
    return l;
  }

  /** Could the card order p as one more piece (YK02 the off-board battery)? */
  static boolean spareFor(Game g, Piece p) {
    Card c = g.effective;
    if (c == null || c.isTakeCommand() || c == Card.FORCE_MARCH || c == Card.ELAN || c == Card.RALLY || c == Card.LEADERSHIP || c == Card.GIVE_THEM_COLD_STEEL) return false;
    return canAdd(g, p);
  }
  static List<Piece> orderedPieces(Game g) {
    List<Piece> l = new ArrayList<>();
    for (Piece p : g.own(g.active)) if (p.ordered && !p.viaLeadership && !p.extraOrder && p.orderCard == null) l.add(p);
    if (SpecialRules.offBatteryOrdered(g)) l.add(SpecialRules.offBatteryPiece(g));   // YK02: the Lobau battery took an order (SCEN_1123B)
    return l;
  }

  /** Orders still usable: the most further pieces that can actually be ordered together (not just the card's nominal count). */
  static int remaining(Game g) {
    Card c = g.effective;
    if (c.isTakeCommand()) return orderable(g).isEmpty() ? 0 : g.tcLeader == null ? 1 : Math.max(0, tcLimit(g) - tcUsed(g));
    List<Piece> used = orderedPieces(g);
    List<Piece> cand = new ArrayList<>(); for (int id : orderable(g)) cand.add(g.piece(id));
    if (c.section && GrandBattle.on(g) && g.epicIdx >= 0) return GrandBattle.remaining(g, used, cand);
    if (c.section) {
      List<Piece> all = new ArrayList<>(used); all.addAll(cand);
      return Math.max(0, maxFit(g, all) - used.size());
    }
    return Math.max(0, Math.min(tacticLimit(g) + (SpecialRules.reserveOrder(g) ? 1 : 0) - used.size(), cand.size()));
  }

  /** Maximum number of the pieces (taken in order, so already-ordered ones first) that can be assigned to sections with capacity. */
  static int maxFit(Game g, List<Piece> set) {
    List<Integer> slotFlank = new ArrayList<>();
    for (Flank f : Flank.values()) for (int i = 0; i < Math.min(cap(g, f), set.size()); i++) slotFlank.add(f.ordinal());
    if (SpecialRules.reserveOrder(g)) slotFlank.add(3);   // PF02 Garrison Reserve
    int[] owner = new int[slotFlank.size()]; Arrays.fill(owner, -1);
    int n = 0;
    for (int i = 0; i < set.size(); i++) if (augment(g, set, i, slotFlank, owner, new boolean[owner.length])) n++;
    return n;
  }
  private static boolean augment(Game g, List<Piece> set, int i, List<Integer> slotFlank, int[] owner, boolean[] seen) {
    EnumSet<Flank> fl = EnumSet.noneOf(Flank.class); fl.addAll(g.oflanks(set.get(i).hex));
    for (int k = 0; k < owner.length; k++) {
      if (seen[k] || (slotFlank.get(k) == 3 ? !SpecialRules.reserveUnit(g, set.get(i)) : !fl.contains(Flank.values()[slotFlank.get(k)]))) continue;
      seen[k] = true;
      if (owner[k] < 0 || augment(g, set, owner[k], slotFlank, owner, seen)) { owner[k] = i; return true; }
    }
    return false;
  }

  /**
   * Start ordering. A Leader attached to a unit does not count: the unit is ordered as normal and its Leader goes with
   * it. When every eligible unit (and lone Leader) can be ordered together they are ordered for the player. With no
   * attached Leader and no square involved there is nothing to choose, so play moves on; with an attached Leader the
   * orders stay open, so the player can confirm them or change them (un-order a unit, order the Leader instead).
   */
  static void orderOrAuto(Game g, Msg note) {
    List<Integer> cand = orderable(g);
    if (cand.isEmpty() || g.effective.isTakeCommand()) { orderDecision(g, note); return; }
    // SQ_AUTO: a unit in square is ordered like any other: ordering it asks nothing, and it leaves its square in the movement
    // phase (#157, Marc, Roliça [t9.1.156]: four units for Assault's four orders, one in square, were left to pick by hand)
    List<Piece> units = new ArrayList<>(); boolean attached = false, square = false;
    for (int id : cand) {
      Piece p = g.piece(id);
      if (p.isLeader() && g.unitAt(p.hex) != null && g.unitAt(p.hex).side == p.side) { attached = true; continue; }
      if (p.inSquare()) square = true;
      units.add(p);
    }
    if ((square && !g.option(Game.SQ_AUTO)) || units.isEmpty()) { orderDecision(g, note); return; }
    if (g.effective == Card.LA_GRANDE_MANOEUVRE && g.option(Game.SHAKEDOWN_1110) && units.size() > 1) { orderDecision(g, note); return; }   // or 1 unit of your choice: the player chooses
    // every unit must fit the card at once; and once they are ordered nothing else (but attached Leaders) may remain
    List<Piece> done = new ArrayList<>();
    for (Piece p : units) { if (!canAdd(g, p)) break; p.ordered = true; done.add(p); }
    boolean all = done.size() == units.size();
    if (all) for (int id : orderable(g)) {
      Piece p = g.piece(id);
      if (!(p.isLeader() && g.unitAt(p.hex) != null)) all = false;
      else if (g.option(Game.SQ_AUTO)) attached = true;   // SQ_AUTO: e.g. the Leader of a square just ordered may now detach with a spare order: the player's choice
    }
    if (!all) { for (Piece p : done) p.ordered = false; orderDecision(g, note); return; }
    if (!attached) { g.log("log.autoOrdered", g.active, g.effective, units.size()); finishOrders(g); return; }
    g.log("log.preOrdered", g.active, g.effective, units.size());
    orderDecision(g, note);
  }
  static int cap(Game g, Flank f) { int n = g.effective.orders(f); return n < 0 ? g.command : n; }

  static boolean canAdd(Game g, Piece p) {
    Card c = g.effective; Side s = g.active;
    if (SpecialRules.escapeNoOrder(g, p)) return false;   // PF01: Joseph moves by the rule only (SCEN_1123B)
    if (c.isTakeCommand()) return tcCanAdd(g, p);
    if (p.isLeader()) {
      Piece u = g.unitAt(p.hex);
      if (u != null) { // attached: an order to detach
        // REVIEW_1118 (Core pp. 8, 19; Mark, 18 Nov 2026): a Leader in a square may be ordered to detach when the square is
        // ordered and no enemy cavalry is next to it (it may leave square)
        if (u.inSquare() && !(g.option(Game.REVIEW_1118) && u.ordered && !g.adjacentEnemyCavalry(u.hex, u.side))) return false;
        if (!(c.allowsDetach())) return false;
      }
    } else if (p.inSquare() && c == Card.LA_GRANDE_MANOEUVRE && !(g.option(Game.SHAKEDOWN_1110) && orderedPieces(g).isEmpty())) return false;   // in square: only as the 1 unit of your choice
    if (c == Card.LA_GRANDE_MANOEUVRE && g.option(Game.SHAKEDOWN_1110)) for (Piece q : orderedPieces(g)) if (q.inSquare()) return false;   // a square ordered: the card's one order
    if (c.section) {
      List<Piece> set = new ArrayList<>(orderedPieces(g)); set.add(p);
      return fits(g, set);
    }
    if (orderedPieces(g).size() >= tacticLimit(g)) return orderedPieces(g).size() == tacticLimit(g) && SpecialRules.reserveUnit(g, p);   // PF02 Garrison Reserve: 1 Infantry unit more
    if (typeLimitedFallback(g)) return !p.isLeader();
    if (c == Card.FIRE_AND_HOLD && g.adjacentToEnemyUnit(p.hex, s) && !p.isLeader()) return false;
    // Fire and Hold: only units that could get a target this turn (Mark, 5 Nov 2026; games from 0.1.69): a ranged unit with
    // an enemy unit within its range and 3 hexes more (an enemy may retreat into range or line of sight)
    if (c == Card.FIRE_AND_HOLD && !p.isLeader() && Tactics.newTiming(g) && !fireAndHoldChance(g, p)) return false;
    if (c == Card.LA_GRANDE_MANOEUVRE) return tacticType(c, p) || (g.option(Game.SHAKEDOWN_1110) && !p.isLeader() && orderedPieces(g).isEmpty());
    if (p.isLeader()) return false; // leaders on troop-type tactic cards only ride with their unit
    return tacticType(c, p);
  }

  /** Bipartite check that each ordered piece can be assigned to a flank with spare capacity. */
  static boolean fits(Game g, List<Piece> set) {
    if (GrandBattle.on(g) && g.epicIdx >= 0) return GrandBattle.fits(g, set);
    int[] cap = new int[4];
    for (Flank f : Flank.values()) cap[f.ordinal()] = cap(g, f);
    cap[3] = SpecialRules.reserveOrder(g) ? 1 : 0;   // PF02 Garrison Reserve: 1 Infantry unit in any section
    return assign(g, set, 0, cap);
  }
  private static boolean assign(Game g, List<Piece> set, int i, int[] cap) {
    if (i == set.size()) return true;
    if (cap[3] > 0 && SpecialRules.reserveUnit(g, set.get(i))) { cap[3]--; boolean ok = assign(g, set, i + 1, cap); cap[3]++; if (ok) return true; }
    for (Flank f : g.oflanks(set.get(i).hex)) {
      if (cap[f.ordinal()] > 0) { cap[f.ordinal()]--; boolean ok = assign(g, set, i + 1, cap); cap[f.ordinal()]++; if (ok) return true; }
    }
    return false;
  }

  // --------------------------------------------------------------- accept

  static void accept(Game g, Action a) {
    Decision d = g.decision;
    switch (d.kind) {
      case ORDER: {
        if (a.type == Action.Type.ORDERS_DONE) { finishOrders(g); return; }
        if (a.type == Action.Type.RESPOND) { Tactics.playDuringMove(g, a.arg(0)); orderDecision(g, null); return; }   // Leader Bonus Orders while ordering (LBO_ORDERING)
        Piece p = g.piece(a.intArg(0));
        if (a.type == Action.Type.UNORDER) {
          if (!p.ordered || p.side != g.active || p.orderCard != null || g.catchUpLocked.contains(p.id) || SpecialRules.entered(g, p)) throw g.err("err.notOrdered");   // TC01, MB04: entered (SCEN_1118)
          // FIX_1111C (Eylau playtest, 11 Nov 2026): a unit or Leader ordered by Leader Bonus Orders was ordered by the
          // Tactician card, not by the Command card: its order cannot be taken back here (a click on it un-ordered it,
          // so under Fire and Hold it could not move)
          if (p.extraOrder && g.option(Game.FIX_1111C)) throw g.err("err.notOrdered");
          unorderOne(g, p);
          orderDecision(g, null); return;
        }
        if (a.type != Action.Type.ORDER) throw g.err("err.orderOrFinish");
        if (p.side != g.active || p.ordered || !canAdd(g, p)) throw g.err("err.cannotOrder", Msg.p(p));
        orderOne(g, p, a);
        if (g.effective.isTakeCommand() && Inspired.asking(g)) return;   // a Leader of Honor: his choice first
        orderDecision(g, null); return;
      }
      case ORDER_SECTION: {
        if (g.epicStage == 2) { Epic.sectionPick(g, a); return; }
        if (g.epicStage == 6) { GrandBattle.halfPick(g, a); return; }
        if (a.type != Action.Type.ORDER_SECTION) throw g.err("err.chooseSection");
        Flank f = Flank.valueOf(a.arg(0)); g.forceMarchFlank = f;
        int n = 0;
        for (Piece p : g.own(g.active)) if (p.arm() == Arm.INFANTRY && !FlankMarch.marchPiece(p) && g.board.flanks(p.hex, g.active).contains(f)) { p.ordered = true; n++; }
        g.log("log.forceMarch", n, f);
        if (n == 0) { g.noOrdersPossible(); return; }
        g.beginMovement(); return;
      }
      case SELECT_PIECE: {
        if (g.otmOn) { Breakthrough.accept(g, a); return; }
        if (g.marchIdx >= 0) { Epic.marchAccept(g, a); return; }
        if (g.effective == Card.ELAN) { elanAccept(g, a); return; }
        if (g.effective == Card.RALLY) { rallyAccept(g, a); return; }
        if (g.effective == Card.SHORT_SUPPLY) { shortSupplyAccept(g, a); return; }
        throw g.err("err.notLegalNow");
      }
      case SELECT_HEX: { shortSupplyPlace(g, a); return; }
      case CHOOSE_CARD: {
        if (g.epicStage == 1) { Epic.rackPick(g, a); return; }
        if (g.epicStage == 5) { GrandBattle.ownCard(g, a); return; }
        if (g.epicStage == 8) { TwoBoards.subPick(g, a); return; }
        if (a.type != Action.Type.CHOOSE_CARD) throw g.err("err.chooseCard");
        Card keep = Card.valueOf(a.arg(0));
        if (!g.scoutDraw.contains(keep)) throw g.err("err.notDrawn");
        g.scoutDraw.remove(keep); g.hands.get(g.active).add(keep);
        g.log("log.scoutKeeps", g.active);
        if (GrandBattle.scoutGift(g) && !g.scoutDraw.isEmpty()) {   // Grand Battles 1st edition: the other to a Corps Commander
          Card other = g.scoutDraw.remove(0); g.discard.addAll(g.scoutDraw); g.scoutDraw = new ArrayList<>();
          g.push(new GrandBattle.ScoutGiftProc(other)); return;
        }
        g.discard.addAll(g.scoutDraw); g.scoutDraw = new ArrayList<>();
        g.nextTurn(); return;
      }
      default: throw g.err("err.notLegalNow");
    }
  }

  static void finishOrders(Game g) {
    List<Piece> l = orderedPieces(g);
    if (!l.isEmpty()) {
      List<Object> parts = new ArrayList<>();
      for (Piece p : l) parts.add(p.isLeader() && p.detachOrdered ? Msg.of("part.toDetach", Msg.p(p)) : Msg.p(p));
      g.log("log.orders", g.active, Msg.join(parts));
    } else g.log("log.noOrdersIssued", g.active);
    g.beginMovement();
  }

  // --------------------------------------------------------------- Élan

  /** Epic and Grand Battles: the section the card being ordered was played in (for where its dice land), else null. */
  static Board.Flank playedSection(Game g) {
    return g.epicSec != null && g.epicIdx >= 0 && g.epicIdx < g.epicSec.length ? g.epicSec[g.epicIdx] : null;
  }

  /**
   * Leader Bonus Orders after the Élan or Rally roll (ANSWERS_1110; Mark, 10 Nov 2026, as Borg ruled in Nov 2015): the
   * GMT deck's window of that one card, before the units are chosen. True if it is open; {@link #afterRollDone} goes on.
   */
  static boolean afterRoll(Game g) {
    if (!(g.option(Game.ANSWERS_1110) || g.option(Game.ROLL_FIRST)) || !Tactics.open(g, Tactics.Window.AFTER_ROLL, g.active)) return false;
    g.pendingAfterWindow = 4; return true;
  }
  static void afterRollDone(Game g) { if (g.effective == Card.RALLY) rallyNext(g); else elanNext(g); }
  static void elanNext(Game g) {
    Side s = g.active;
    Decision d = g.dec(Kind.SELECT_PIECE, s, g.option(ELAN_WILD) ? "prompt.elanWild" : "prompt.elan", s, g.elanInf, g.elanCav, g.elanArt, g.elanLdr);
    for (Piece p : own(g)) if (!p.ordered && elanFits(g, p)) d.pieces.add(p.id);
    d.canDecline = true;
    if (d.pieces.isEmpty()) { finishElan(g); return; }
    g.decision = d;
  }
  /** Élan's flags are wild (the card: "One unit or leader of your choice may be ordered for each Flag symbol rolled";
   *  Mark, 10 Nov 2026): new games, and upgradable. Before, a flag ordered a Leader only. */
  static final String ELAN_WILD = "ELAN_WILD";
  static boolean elanFits(Game g, Piece p) {
    boolean wild = g.option(ELAN_WILD) && g.elanLdr > 0;
    switch (p.arm()) {
      case INFANTRY: return g.elanInf > 0 || wild; case CAVALRY: return g.elanCav > 0 || wild; case ARTILLERY: return g.elanArt > 0 || wild;
      default: return g.elanLdr > 0;
    }
  }
  static void elanAccept(Game g, Action a) {
    if (a.type == Action.Type.DECLINE) { finishElan(g); return; }
    Piece p = g.piece(a.intArg(0));
    if (p.side != g.active || p.ordered || !elanFits(g, p)) throw g.err("err.notElan");
    p.ordered = true; p.elanBonus = !p.isLeader();
    switch (p.arm()) {   // a unit uses its own symbol first, a flag only when none is left
      case INFANTRY: if (g.elanInf > 0) g.elanInf--; else g.elanLdr--; break;
      case CAVALRY: if (g.elanCav > 0) g.elanCav--; else g.elanLdr--; break;
      case ARTILLERY: if (g.elanArt > 0) g.elanArt--; else g.elanLdr--; break;
      default: g.elanLdr--; if (g.unitAt(p.hex) != null) p.detachOrdered = true;
    }
    elanNext(g);
  }
  static void finishElan(Game g) {
    g.elanInf = g.elanCav = g.elanArt = g.elanLdr = 0;
    finishOrders(g);
  }

  // --------------------------------------------------------------- Rally

  static void rallyNext(Game g) {
    Side s = g.active;
    int[] r = g.rallyLeft;
    Decision d = g.dec(Kind.SELECT_PIECE, s, "prompt.rally", s, r[0], r[1], r[2]);
    for (Piece p : own(g)) if (!p.isLeader() && p.blocks < Tactics.restoreCap(g, p, true) && rallyFits(g, p)) d.pieces.add(p.id);
    d.canDecline = true;
    if (d.pieces.isEmpty()) { finishOrders(g); return; }
    g.decision = d;
  }
  static boolean rallyFits(Game g, Piece p) { int i = p.arm() == Arm.INFANTRY ? 0 : p.arm() == Arm.CAVALRY ? 1 : 2; return g.rallyLeft[i] > 0; }
  static void rallyAccept(Game g, Action a) {
    if (a.type == Action.Type.DECLINE) { g.rallyLeft = new int[3]; finishOrders(g); return; }
    Piece p = g.piece(a.intArg(0));
    if (p.side != g.active || p.isLeader() || p.blocks >= Tactics.restoreCap(g, p, true) || !rallyFits(g, p)) throw g.err("err.cannotRally");
    p.blocks++; p.ordered = true;
    g.rallyLeft[p.arm() == Arm.INFANTRY ? 0 : p.arm() == Arm.CAVALRY ? 1 : 2]--;
    g.log("log.rallies", Msg.p(p), p.blocks);
    rallyNext(g);
  }

  // --------------------------------------------------------------- Short Supply

  static void shortSupplyPick(Game g) {
    Side s = g.active;
    Decision d = g.dec(Kind.SELECT_PIECE, s, "prompt.shortSupply", s);
    // the Updated Design face (withdrawn for now: Game.WITHDRAWN_FACES; a game saved before may use it) has its own condition
    boolean upd = g.updatedFace("SHORT_SUPPLY");
    for (Piece p : g.pieces) if (g.onField(p) && Epic.inPlay(g, p) && !p.isLeader() && !Game.isGarrison(p) && !p.inSquare() && !shortSupplyHexes(g, p).isEmpty()
        && !(upd && p.side != s && g.leaderAt(p.hex) != null && g.leaderAt(p.hex).side == p.side) && !g.shortSupplyBarred(s, p)) d.pieces.add(p.id);
    if (d.pieces.isEmpty()) { g.noOrdersPossible(); return; }
    g.decision = d;
  }
  static List<Hex> shortSupplyHexes(Game g, Piece p) {
    List<Hex> l = new ArrayList<>();
    EnumSet<Section> sec = g.board.screenSections(p.hex);
    // REVIEW_1118 (Mark, 18 Nov 2026): the baseline, else the row in front, and so on, but only rows behind the unit: a
    // unit with no free hex behind it stays where it is, so the card may not be played on it
    int rows = 2;
    if (g.option(Game.REVIEW_1118)) rows = g.board.depth(p.hex, p.side);
    for (int pass = 0; pass < rows && l.isEmpty(); pass++) {
      for (Hex h : g.board.allHexes()) {
        if (g.board.depth(h, p.side) != pass || h.equals(p.hex)) continue;   // the line of hexes pass lines from the baseline (PF02: columns)
        EnumSet<Section> hs = g.board.screenSections(h); hs.retainAll(sec);
        if (hs.isEmpty() || g.impassable(h, p)) continue;
        if (g.unitAt(h) != null) continue;
        Piece ld = g.leaderAt(h);
        // REVIEW_1118 (Mark, 18 Nov 2026; Core p. 27 note: "not occupied by another unit"): a hex with a lone friendly
        // Leader may be chosen, on either face, by a unit with no Leader of its own (never two Leaders in a hex)
        if (ld != null && !(g.option(Game.REVIEW_1118) && ld.side == p.side && Tactics.rider(g, p) == null)) continue;
        l.add(h);
      }
    }
    return l;
  }
  static void shortSupplyAccept(Game g, Action a) {
    if (a.type != Action.Type.SELECT_PIECE) throw g.err("err.chooseUnit");
    Piece p = g.piece(a.intArg(0));
    if (!g.decision.pieces.contains(p.id)) throw g.err("err.notShortSupply");
    g.shortSupplyPiece = p.id;
    // the unit and where it stands, in the log and the prompt, before its new hex is chosen (Mark, 3 Dec 2026, MD15 v
    // BernaBot 47b83f [t10.2.191]: "you have to tell me who is being Short Supplied!!!!!!")
    g.log("log.shortSupplyOn", g.active, Msg.p(p), p.hex);
    Decision d = g.dec(Kind.SELECT_HEX, p.side, "prompt.shortSupplyHex", p.side, Msg.p(p), p.hex);
    d.hexes.addAll(shortSupplyHexes(g, p));
    g.decision = d;
  }
  static void shortSupplyPlace(Game g, Action a) {
    Hex h = Board.parse(a.arg(0));
    if (!g.decision.hexes.contains(h)) throw g.err("err.notShortSupplyHex");
    Piece p = g.piece(g.shortSupplyPiece); Piece l = g.leaderAt(p.hex);
    p.hex = h; if (l != null) l.hex = h;
    p.shortSupplied = true;
    g.log("log.shortSupplied", Msg.p(p), h);
    g.refreshObjectives();
    if (g.epicIdx >= 0 || g.bonusOrdered()) g.beginMovement(); else g.endTurn();   // a Leader Bonus Order still acts (SHAKEDOWN_1110)
  }
  // --------------------------------------------------------------- Take Command (GMT deck)
  // The card is issued to one Leader (in its section; any section for Take Command Any Section). The Leader and the units
  // in up to 3 adjacent, linked, contiguous hexes are ordered: each such hex adjacent to the Leader's hex or to another
  // ordered hex, possibly across sections. A unit the Leader is attached to is ordered with him while he stays with it.
  // Or: one unit of the player's choice.

  static boolean tcCanAdd(Game g, Piece p) {
    Card c = g.effective;
    List<Piece> used = orderedPieces(g);
    if (g.tcLeader == null) {
      // the one unit ordered, then its Leader (TC_1115, Mark, 15 Nov 2026: "if I click back on the leader and the order
      // group is still valid ... continue as if Take Command had started from that leader"): the unit is in his command
      if (!used.isEmpty()) return g.option(Game.TC_1115) && p.isLeader() && used.size() == 1 && tcFromUnit(g, p, used.get(0));
      if (p.isLeader()) {
        Flank f = c.takeCommandFlank();
        return f == null || g.oflanks(p.hex).contains(f);
      }
      return !(p.inSquare() && false);                          // any one unit of the player's choice
    }
    Piece ldr = g.piece(g.tcLeader);
    if (p.hex.equals(ldr.hex) || !SpecialRules.commands(g, ldr, p)) return false;   // TC01: his own contingent (SCEN_1118)
    Set<Hex> hexes = tcHexes(g);
    int nUsed = g.option(Game.TC_1110) ? tcUsed(g) : 0;
    if (tcRevertable(g, p)) nUsed--;   // TC_REVERT: the order moved to the Leader comes back for this unit
    if (g.option(Game.TC_1110) ? nUsed >= tcLimit(g) : !hexes.contains(p.hex) && hexes.size() >= 3) return false;   // TC_1110: a Leader detaching from an ordered unit's hex costs an order too
    if (hexes.contains(p.hex)) return true;                   // e.g. the Leader of a unit already ordered
    if (Board.distance(p.hex, ldr.hex) == 1) return true;
    for (Hex h : hexes) if (Board.distance(p.hex, h) == 1) return true;
    return false;
  }
  /** The Leader may take over the one unit already ordered: in his section (the card's), it in his own hex or next to
   *  it, and his to command. */
  static boolean tcFromUnit(Game g, Piece l, Piece u) {
    Flank f = g.effective.takeCommandFlank();
    if (f != null && !g.oflanks(l.hex).contains(f)) return false;
    if (u.isLeader() || u.orderCard != null || u.extraOrder || !SpecialRules.commands(g, l, u)) return false;
    return u.hex.equals(l.hex) || Board.distance(u.hex, l.hex) == 1;
  }
  /** The command's size: 3 hexes, 4 for a Leader of Honor (TC_1110: in every game; before, 3 for all). */
  static int tcLimit(Game g) { return g.option(Game.TC_1110) && g.tcLeader != null && g.leaderOfHonor(g.piece(g.tcLeader)) ? 4 : 3; }
  /** The orders the command has used: its hexes; with TC_1110 also each Leader ordered in a hex whose unit is ordered
   *  too (ordering a Leader to detach costs one order, Mark, 10 Nov 2026). */
  static int tcUsed(Game g) {
    Set<Hex> hexes = tcHexes(g);
    if (!g.option(Game.TC_1110) || g.tcLeader == null) return hexes.size();
    int n = 0; Hex lh = g.piece(g.tcLeader).hex;
    for (Piece q : orderedPieces(g)) if (!q.hex.equals(lh)) n++;   // a unit, a lone Leader, a Leader detaching: one order each
    if (g.option(Game.TC_1115) && g.piece(g.tcLeader).detachOrdered) n++;   // the command's Leader ordered to detach (TC_1115)
    return n;
  }
  /** Hexes ordered in the Take Command chain (not the Leader's own hex). */
  static Set<Hex> tcHexes(Game g) {
    Set<Hex> s = new LinkedHashSet<>();
    if (g.tcLeader == null) return s;
    Hex lh = g.piece(g.tcLeader).hex;
    for (Piece q : orderedPieces(g)) if (!q.hex.equals(lh)) s.add(q.hex);
    return s;
  }
  static void tcOrdered(Game g, Piece p) {
    if (g.tcLeader != null || !p.isLeader()) return;
    g.tcLeader = p.id;
    Piece u = g.unitAt(p.hex);
    // the unit ordered first was his own (TC_1115): it is now ordered with him, as while he stays with it
    if (g.option(Game.TC_1115) && u != null && u.side == p.side && u.ordered && u.orderCard == null && !u.extraOrder && !u.viaLeadership) u.ordered = false;
    if (u != null && u.side == p.side && g.option(Game.SHAKEDOWN_1110C) && u.ordered) p.detachOrdered = true;   // his unit has another card's order: he is ordered apart (EPIC, Grand Battles)
    else if (u != null && u.side == p.side && SpecialRules.commands(g, p, u)) { u.ordered = true; u.viaLeadership = true; }   // ordered while he stays with it (TC01: his own contingent)
    g.log("log.takeCommand", g.active, Msg.p(p));
    Inspired.takeCommand(g, p);   // a Leader of Honor: pay for his Inspired Action or draw at the end of the turn
  }
  /** TC_1115 (Mark, 15 Nov 2026: "un-order one unit and auto-switch that order to Delaborde"): an order taken back from
   *  the command goes to its Leader when he is with a unit he commands: he is ordered to detach and his unit keeps an
   *  order of its own (TC_1110: the Leader detaching costs one order). */
  /** TC_REVERT: may ordering p take back the order the module moved to the command's Leader? */
  static boolean tcRevertable(Game g, Piece p) {
    if (!g.option(Game.TC_REVERT) || !g.tcAutoDetach || g.tcLeader == null || p.isLeader()) return false;
    Piece l = g.piece(g.tcLeader); Piece u = g.unitAt(l.hex);
    return l.detachOrdered && u != null && u.side == l.side && u.ordered && tcUsed(g) >= tcLimit(g);
  }
  static void tcRevert(Game g, Piece p) {
    if (!tcRevertable(g, p)) return;
    Piece l = g.piece(g.tcLeader); Piece u = g.unitAt(l.hex);
    l.detachOrdered = false; u.viaLeadership = true; g.tcAutoDetach = false;
    g.log("log.tcRevert", Msg.p(l), Msg.p(u), Msg.p(p));
  }
  static void tcToLeader(Game g, Piece taken) {
    if (g.tcLeader == null) return;
    Piece l = g.piece(g.tcLeader); if (l.detachOrdered || !l.ordered) return;
    Piece u = g.unitAt(l.hex); if (u == null || u.side != l.side || !u.ordered || !u.viaLeadership) return;
    if (tcUsed(g) >= tcLimit(g)) return;
    // TC_CHOICE (Mark, 18 Nov 2026): "the module should not automatically transfer the order to the leader - unless there
    // is no other possible unit to order, it should leave the player to make the decision"
    if (g.option(Game.TC_CHOICE)) for (Piece q : g.own(g.active)) if (q != taken && !q.isLeader() && !q.ordered && !q.gone && q.hex != null && canAdd(g, q)) return;
    l.detachOrdered = true; u.viaLeadership = false; g.tcAutoDetach = true;
    g.log("log.tcToLeader", Msg.p(l), Msg.p(u));
  }
  static void tcUnordered(Game g, Piece p) {
    if (g.tcLeader != null && g.tcLeader == p.id) {               // the Leader: the whole command goes
      for (Piece q : g.own(g.active)) if (q.ordered && q.orderCard == null && !q.extraOrder) { q.ordered = false; q.viaLeadership = false; q.detachOrdered = false; }
      g.tcLeader = null; g.tcAutoDetach = false; return;
    }
    // keep only hexes still linked to the Leader
    if (g.tcLeader == null) return;
    Hex lh = g.piece(g.tcLeader).hex;
    Set<Hex> linked = new HashSet<>(); linked.add(lh);
    boolean grew = true;
    while (grew) {
      grew = false;
      for (Piece q : orderedPieces(g)) if (!linked.contains(q.hex)) for (Hex h : new ArrayList<>(linked)) if (Board.distance(q.hex, h) == 1) { linked.add(q.hex); grew = true; break; }
    }
    for (Piece q : orderedPieces(g)) if (!linked.contains(q.hex)) { q.ordered = false; q.detachOrdered = false; }
  }

  // --------------------------------------------------------------- spare orders (LATE_ORDERS)

  /** Has any piece the card ordered moved (or left its square)? Under Take Command the command is one chain. */
  static boolean chainMoved(Game g, Piece p) {
    if (g.effective != null && g.effective.isTakeCommand()) {
      for (Piece q : g.own(g.active)) if (q.ordered && q.orderCard == null && !q.extraOrder && pieceMoved(g, q)) return true;
      return false;
    }
    if (pieceMoved(g, p)) return true;
    Hex start = p.isLeader() ? g.startHex(p) : p.hex;
    for (Piece q : g.own(g.active)) {
      if (q == p || q.gone) continue;
      if (q.isLeader() && start != null && start.equals(g.startHex(q)) && pieceMoved(g, q)) return true;   // a Leader that was with it
      if (p.isLeader() && !q.isLeader() && q.hex != null && start != null && q.hex.equals(start) && pieceMoved(g, q)) return true;   // (a unit cannot have moved and still stand there)
    }
    return false;
  }
  static boolean pieceMoved(Game g, Piece q) { return q.moved > 0 || q.moveDone || q.battled || q.turnFrom != null || g.marks.containsKey("UNSQ:" + g.turn + ":" + q.id); }

  /** The pieces a spare order could go to: not yet ordered and not moved, that the card can still order. Take Command:
   *  only while nothing in the command has moved (its hexes are counted from where they stand). */
  static List<Integer> lateOrderable(Game g) {
    List<Integer> l = new ArrayList<>();
    if (g.effective == null || g.effective == Card.FORCE_MARCH || g.effective == Card.ELAN || g.effective == Card.RALLY || g.effective == Card.LEADERSHIP || g.effective == Card.GIVE_THEM_COLD_STEEL) return l;
    if (g.effective.isTakeCommand()) for (Piece q : g.own(g.active)) if (q.ordered && q.orderCard == null && !q.extraOrder && pieceMoved(g, q)) return l;
    if (remaining(g) <= 0) return l;
    for (int id : orderable(g)) { Piece p = g.piece(id); if (!pieceMoved(g, p) && !g.catchUpLocked.contains(id) && !SpecialRules.entered(g, p)) l.add(id); }
    return l;
  }
  /** May p's order be taken back now: ordered by the card (not Leader Bonus Orders, not a special rule), and nothing in
   *  its chain has moved (Mark, 18 Nov 2026: "Only if nothing in the chain moved"). */
  static boolean lateUnorderOk(Game g, Piece p) {
    if (!p.ordered || p.side != g.active || p.orderCard != null || p.extraOrder || p.gone || g.catchUpLocked.contains(p.id) || SpecialRules.entered(g, p)) return false;
    if (p.viaLeadership && !p.isLeader()) return false;   // ordered with its Leader: his order is the one to take back
    if (g.effective == null || g.effective == Card.FORCE_MARCH || g.effective == Card.LEADERSHIP || g.effective == Card.GIVE_THEM_COLD_STEEL) return false;
    return !chainMoved(g, p);
  }
  /** A spare order given, or an order taken back, in the movement phase or before the first combat. */
  static void late(Game g, Action a) {
    Piece p = g.piece(a.intArg(0));
    if (a.type == Action.Type.UNORDER) {
      if (!lateUnorderOk(g, p)) throw g.err("err.lateUnorder", Msg.p(p));
      unorderOne(g, p);
      g.log("log.lateUnordered", g.active, Msg.p(p));
    } else {
      if (p.side != g.active || p.ordered || !lateOrderable(g).contains(p.id)) throw g.err("err.cannotOrder", Msg.p(p));
      orderOne(g, p, a);
      g.marks.put("LATE:" + g.turn + ":" + p.id, 1);
      g.log("log.lateOrdered", g.active, Msg.p(p), remaining(g));
      if (Inspired.asking(g)) return;
    }
    g.phase = Game.Phase.MOVE;   // movement opens again (a spare order in the combat phase)
    g.moveDecision();
  }
  /** Was p given a spare order this turn? */
  static boolean lateOrdered(Game g, Piece p) { return g.marks.containsKey("LATE:" + g.turn + ":" + p.id); }

  /** Order one piece (the ORDER action's work, while ordering or for a spare order). */
  static void orderOne(Game g, Piece p, Action a) {
    if (g.effective.isTakeCommand()) tcRevert(g, p);   // TC_REVERT: the order the module gave the Leader comes back
    p.ordered = true;
    if (g.effective.isTakeCommand() && g.option(Game.TC_1110) && g.tcLeader != null && p.isLeader() && g.unitAt(p.hex) != null && g.unitAt(p.hex).side == p.side) p.detachOrdered = true;   // a Leader in the chain with a unit: ordered to detach (TC_1110)
    if (g.effective.isTakeCommand()) { tcOrdered(g, p); return; }
    if (p.isLeader() && g.unitAt(p.hex) != null) p.detachOrdered = true;
    if ("unsquare".equals(a.arg(1)) && g.option(Game.SQ_DEFER)) {   // marked to come out of square at the start of movement (in the movement phase, a spare order: at once)
      if (!p.inSquare()) throw g.err("err.notInSquare");
      if (g.adjacentEnemyCavalry(p.hex, p.side)) throw g.err("err.cavalryAdjacentSquare");
      if (g.phase == Game.Phase.ORDER) { g.marks.put(Game.SQOUT + p.id, 1); g.log("log.sqOutPending", Msg.p(p)); }
      else g.outOfSquareDeferred(p);
    } else if ("unsquare".equals(a.arg(1))) {
      if (!p.inSquare()) throw g.err("err.notInSquare");
      if (g.adjacentEnemyCavalry(p.hex, p.side)) throw g.err("err.cavalryAdjacentSquare");
      g.returnSquareCard(p);
      g.log("log.outOfSquare", Msg.p(p));
    }
  }
  /** Take one piece's order back. */
  static void unorderOne(Game g, Piece p) {
    p.ordered = false; p.detachOrdered = false;
    if (g.option(Game.SQ_DEFER)) g.squareBackIn(p);   // out of square by its order (or to be): in square again
    if (p.squareSlot < 0) p.squareSlot = -p.squareSlot; // undo a pending un-square
    if (g.effective.isTakeCommand()) { tcUnordered(g, p); if (g.option(Game.TC_1115)) tcToLeader(g, p); }
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Msg;

import ccue.engine.Side;

import ccnue.engine.Board.Hex;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * GX02 Waterloo: the Prussian Flank March (GMT, The Grand Battles 2025; commandsandcolors.net GX02 special rules).
 * <ul>
 * <li>While marching, the Flank March hexes are closed to both sides. At the start of each turn of the march's side, before
 *     any Command card, its commander rolls the march dice: each Infantry moves the marker one hex along its path.</li>
 * <li>When the marker reaches the enemy baseline, the enemy places its reinforcement (GX02: two French Line infantry and a
 *     Leader on the Plancenoit buildings, or next to them when they are taken), and the march side deploys all its march
 *     units and Leaders on the Flank March hexes, the marker unit and its Leader at the end of the path. The deployment
 *     counts as their movement: they may not move further but may battle. At the end of that turn the march commander
 *     draws a Tactician card and gains 3 Iron Will counters.</li>
 * <li>From then on the hexes are part of the battlefield; Tactician cards may be played on and against the march units.
 *     No Command card orders them: each turn of their side, after the Command cards' orders, they roll the march dice
 *     instead. Infantry, Cavalry, Artillery order a unit of that type, a Flag any unit, a Sabre a unit next to the enemy
 *     to melee (it may not move or take ground); two Sabres also draw a Tactician card.</li>
 * <li>A march infantry unit forms square by taking one of the order dice (no Command card). While it stands, that die
 *     is rolled for the square alone: Infantry or Flag orders it (it may then leave square, unless enemy cavalry is
 *     adjacent), a Sabre orders it to melee; any other face, nothing. Leaving square returns the die to the pool.</li>
 * </ul>
 */
final class FlankMarch {
  private FlankMarch() {}

  static boolean on(Game g) { return g.scenario.flankSide != null && !g.scenario.flankPath.isEmpty(); }
  static Hex marker(Game g) { return on(g) && g.flankStage == 0 && g.flankPos >= 0 ? g.scenario.flankPath.get(g.flankPos) : null; }
  static boolean closed(Game g, Hex h) { return on(g) && g.flankStage == 0 && g.scenario.flankArea.contains(h); }
  /** A march unit or Leader (never ordered by a Command card). */
  static boolean marchPiece(Piece p) { return p.reserve != null && !"counter".equals(p.reserve); }
  /** Tactician cards on or against march units only once they are part of the battle (the turn after deployment). */
  static boolean tacticianBarred(Game g, Piece p) { return on(g) && marchPiece(p) && g.flankStage < 2; }

  /** The fifth Allied player's seat (GX02, 8 players and the option): he commands the march, else the section's commander. */
  static final String SEAT = "PRU";
  static boolean prussianSeat(Game g) { return on(g) && g.option("FM_PRUSSIAN_PLAYER") && g.players() >= 8 && g.gbCicSeat() == null; }
  /** The seat that commands the march: the Prussian commander, or the commander of the hex's section. */
  static String marchSeat(Game g, Hex h) { return prussianSeat(g) ? SEAT : seatAt(g, g.scenario.flankSide, h); }

  /** The seat commanding a hex for side s (the decisions go to the commander there). */
  static String seatAt(Game g, Side s, Hex h) {
    if (g.players() <= 2) return "CIC";
    if (TwoBoards.four(g)) { for (int b : TwoBoards.boards(g.board, h, s)) return TwoBoards.seatOf(b); return "CIC"; }
    for (Board.Flank f : g.board.flanks(h, s)) return Epic.sectionSeat(g, f);
    return "CIC";
  }

  // ------------------------------------------------------------------ turn hooks

  /** Start of a turn: the march roll while marching (true: a step was pushed and the Command card waits for it). */
  static boolean turnStart(Game g) {
    if (!on(g) || g.active != g.scenario.flankSide || g.flankStage != 0) return false;
    if (g.flankPos < 0) g.flankPos = 0;
    g.push(new MarchRoll());
    return true;
  }
  /** End of a turn: the deployment turn's reward, then the march joins the battle. */
  static void turnEnd(Game g) {
    if (!on(g) || g.flankStage != 1 || g.active != g.scenario.flankSide) return;
    Side s = g.scenario.flankSide;
    String seat = marchSeat(g, end(g));
    if (g.gmtDeck()) g.drawTactician(s, g.privateTac() ? seat : "CIC");
    g.ironWill.put(s, g.ironWill(s) + 3);
    if (g.privateNat()) g.natSeat.merge("IW:" + s + ":" + seat, 3, Integer::sum);
    g.log("log.fmReward", s);
    g.flankStage = 2;
    g.log("log.fmJoined");
  }
  /** After the Command cards' orders, each turn once the march has deployed: the march units' own order roll. */
  static boolean orderRoll(Game g) {
    if (!on(g) || g.flankStage != 2 || g.active != g.scenario.flankSide || g.flankOrdersDone) return false;
    g.flankOrdersDone = true;
    boolean any = false; for (Piece p : g.own(g.active)) if (marchPiece(p) && !p.isLeader()) any = true;
    if (!any) return false;
    g.push(new OrderRoll());
    return true;
  }
  static Hex end(Game g) { List<Hex> p = g.scenario.flankPath; return p.get(p.size() - 1); }

  // ------------------------------------------------------------------ squares by order die

  /** Square slots from 300: a march unit in square under one of the order dice (100+: Battalion Mass, 200+: a spare marker). */
  static final int DIE_SQUARE = 300;
  static boolean dieSquare(Piece p) { return p.squareSlot >= DIE_SQUARE; }
  /** The march units in square, in piece order (each holds one order die). */
  static List<Piece> squares(Game g) {
    List<Piece> l = new ArrayList<>();
    if (on(g)) for (Piece p : g.pieces) if (!p.gone && p.side == g.scenario.flankSide && dieSquare(p)) l.add(p);
    return l;
  }
  /** The order dice left in the pool. */
  static int pool(Game g) { return Math.max(0, g.scenario.flankDice - squares(g).size()); }
  /** Squares by order die: a march infantry unit on the field, with a die still in the pool. */
  static boolean usesDie(Game g, Piece inf) { return on(g) && marchPiece(inf) && g.flankStage >= 1; }
  static boolean canSquare(Game g, Piece inf) { return usesDie(g, inf) && pool(g) > 0; }
  static void formSquare(Game g, Piece inf) {
    int k = 1; boolean used = true;
    while (used) { used = false; for (Piece p : g.pieces) if (!p.gone && p.side == inf.side && p.squareSlot == DIE_SQUARE + k) { used = true; k++; break; } }
    inf.squareSlot = DIE_SQUARE + k;
    g.log("log.fmSquare", Msg.p(inf), pool(g));
  }

  /** A Flank March procedure: its decisions go to the commander of its hexes. */
  interface Step extends Game.Proc { String seat(Game g); }

  // ------------------------------------------------------------------ the march roll

  static final class MarchRoll implements Step {
    boolean rolled; Deploy deploy;
    @Override public String seat(Game g) { return marchSeat(g, g.scenario.flankPath.get(Math.max(0, g.flankPos))); }
    @Override public Decision run(Game g) {
      if (!rolled) {
        Decision d = g.dec(Kind.RESPOND, g.scenario.flankSide, "prompt.fmRoll", g.scenario.flankSide, g.scenario.flankDice, g.scenario.flankPath.size() - 1 - g.flankPos);
        d.options.add("FM_ROLL");
        return d;
      }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (rolled || a.type != Action.Type.RESPOND || !"FM_ROLL".equals(a.arg(0))) return false;
      rolled = true;
      Side s = g.scenario.flankSide;
      List<Face> f = g.rollDice(g.scenario.flankDice);
      g.rolls.add(new Combat.Roll(s, Msg.of("roll.flankMarch"), f, -1));
      int n = 0; for (Face x : f) if (x == Face.INFANTRY) n++;
      int last = g.scenario.flankPath.size() - 1, was = g.flankPos;
      g.flankPos = Math.min(last, g.flankPos + n);
      g.log("log.fmRoll", s, Msg.dice(f), g.flankPos - was, last - g.flankPos);
      if (g.flankPos == last) {
        g.log("log.fmArrives", s);
        g.flankStage = 1;
        g.push(new Deploy(g));
      }
      return true;
    }
  }

  // ------------------------------------------------------------------ deployment

  /** The enemy's reinforcement, then the march units and Leaders, one piece at a time (SELECT_HEX). */
  static final class Deploy implements Step {
    final List<Integer> queue = new ArrayList<>();
    Deploy(Game g) {
      Side s = g.scenario.flankSide;
      for (Piece p : g.pieces) if ("counter".equals(p.reserve) && p.hex == null && !p.gone && p.isLeader() == false) queue.add(p.id);
      for (Piece p : g.pieces) if ("counter".equals(p.reserve) && p.hex == null && !p.gone && p.isLeader()) queue.add(p.id);
      // the marker unit and its Leader end the march at the end of the path
      Hex end = end(g);
      for (Piece p : g.pieces) if ("marker".equals(p.reserve) && p.hex == null && !p.gone && p.side == s) { place(g, p, end); g.log("log.fmPlaced", Msg.p(p), end); }
      for (Piece p : g.pieces) if ("flank".equals(p.reserve) && p.hex == null && !p.gone && !p.isLeader()) queue.add(p.id);
      for (Piece p : g.pieces) if ("flank".equals(p.reserve) && p.hex == null && !p.gone && p.isLeader()) queue.add(p.id);
    }
    Piece current(Game g) { return queue.isEmpty() ? null : g.piece(queue.get(0)); }
    @Override public String seat(Game g) {
      Piece p = current(g);
      if (p == null) return "CIC";
      if (!"counter".equals(p.reserve)) return marchSeat(g, end(g));
      Hex h = !g.scenario.counterHexes.isEmpty() ? g.scenario.counterHexes.get(0) : end(g);
      return seatAt(g, p.side, h);
    }
    List<Hex> hexes(Game g, Piece p) {
      List<Hex> l = new ArrayList<>();
      if ("counter".equals(p.reserve)) {
        List<Hex> on = new ArrayList<>(g.scenario.counterHexes), next = new ArrayList<>();
        for (Hex c : g.scenario.counterHexes) for (Hex n : g.board.neighbours(c)) if (!on.contains(n) && !next.contains(n) && !g.scenario.flankArea.contains(n)) next.add(n);
        for (Hex h : on) if (fits(g, p, h)) l.add(h);
        if (l.isEmpty() || p.isLeader()) for (Hex h : next) if (fits(g, p, h) && !l.contains(h)) l.add(h);
        return l;
      }
      for (Hex h : g.scenario.flankArea) if (fits(g, p, h)) l.add(h);
      return l;
    }
    /** A unit on an empty hex it could stand on; a Leader with a friendly unit that has no Leader, or alone. */
    boolean fits(Game g, Piece p, Hex h) {
      if (!g.board.onBoard(h) || g.impassable(h, p)) return false;
      Piece u = g.unitAt(h), l = g.leaderAt(h);
      if (!p.isLeader()) return u == null && (l == null || l.side == p.side);
      return l == null && (u == null || u.side == p.side);
    }
    @Override public Decision run(Game g) {
      while (!queue.isEmpty()) {
        Piece p = current(g);
        List<Hex> hx = hexes(g, p);
        if (hx.isEmpty()) { g.log("log.fmNoRoom", p.side, Msg.p(p)); queue.remove(0); continue; }
        Decision d = g.dec(Kind.SELECT_HEX, p.side, "counter".equals(p.reserve) ? "prompt.fmCounter" : "prompt.fmDeploy", p.side, Msg.p(p));
        d.hexes.addAll(hx);
        return d;
      }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      Piece p = current(g);
      if (p == null || a.type != Action.Type.SELECT_HEX) return false;
      Hex h = Board.parse(a.arg(0));
      if (!hexes(g, p).contains(h)) return false;
      place(g, p, h);
      g.log("counter".equals(p.reserve) ? "log.fmCounterPlaced" : "log.fmPlaced", Msg.p(p), h);
      queue.remove(0);
      return true;
    }
  }
  /** Free deployment: march pieces count as having moved and may battle (not move); the enemy's reinforcement just arrives. */
  static void place(Game g, Piece p, Hex h) {
    p.hex = h;
    if (marchPiece(p) && p.side == g.active) { p.ordered = true; p.extraOrder = true; p.moved = 1; p.moveDone = true; }
  }

  // ------------------------------------------------------------------ the order roll

  static final class OrderRoll implements Step {
    boolean rolled, done; final List<Face> faces = new ArrayList<>();
    /** The squares' own dice: unit id and face, after the pool's. */
    final List<Integer> sqUnit = new ArrayList<>(); final List<Face> sqFace = new ArrayList<>();
    @Override public String seat(Game g) { return marchSeat(g, end(g)); }
    List<Integer> candidates(Game g, Face f) {
      List<Integer> l = new ArrayList<>();
      for (Piece p : g.own(g.active)) {
        if (!marchPiece(p) || p.ordered || p.isLeader() || Game.isGarrison(p) || dieSquare(p)) continue;   // a square has its own die
        switch (f) {
          case INFANTRY: if (p.arm() == Arm.INFANTRY) l.add(p.id); break;
          case CAVALRY: if (p.arm() == Arm.CAVALRY) l.add(p.id); break;
          case ARTILLERY: if (p.arm() == Arm.ARTILLERY) l.add(p.id); break;
          case FLAG: l.add(p.id); break;
          case SABRE: if (g.adjacentToEnemyUnit(p.hex, p.side)) l.add(p.id); break;
          default:
        }
      }
      return l;
    }
    @Override public Decision run(Game g) {
      if (done) return null;
      Side s = g.scenario.flankSide;
      if (!rolled) {
        Decision d = g.dec(Kind.RESPOND, s, "prompt.fmOrders", s, g.scenario.flankDice);
        d.options.add("FM_ORDERS");
        return d;
      }
      while (!faces.isEmpty()) {
        Face f = faces.get(0); List<Integer> c = candidates(g, f);
        if (c.isEmpty()) { g.log("log.fmOrderNone", s, Msg.k("face." + f.name())); faces.remove(0); continue; }
        Decision d = g.dec(Kind.SELECT_PIECE, s, "prompt.fmPick." + f.name(), s);
        d.pieces.addAll(c); d.canDecline = true;
        return d;
      }
      while (!sqUnit.isEmpty()) {
        List<String> o = squareOptions(g);
        if (o.isEmpty()) { sqUnit.remove(0); sqFace.remove(0); continue; }
        Piece p = g.piece(sqUnit.get(0));
        Decision d = g.dec(Kind.RESPOND, s, sqFace.get(0) == Face.SABRE ? "prompt.fmSquareMelee" : "prompt.fmSquareOrder", s, Msg.p(p));
        d.options.addAll(o); d.pieces.add(p.id);
        return d;
      }
      done = true;
      g.beginMovement();
      return null;
    }
    /** The choices for the first square die (none: the face does nothing, or the unit is no longer in square). */
    List<String> squareOptions(Game g) {
      Piece p = g.piece(sqUnit.get(0)); Face f = sqFace.get(0); List<String> o = new ArrayList<>();
      if (p.gone || !dieSquare(p) || p.ordered) return o;
      if (f == Face.INFANTRY || f == Face.FLAG) {
        o.add("FM_SQ_ORDER");
        if (!g.adjacentEnemyCavalry(p.hex, p.side)) o.add("FM_SQ_LEAVE");
      } else if (f == Face.SABRE && g.adjacentToEnemyUnit(p.hex, p.side)) o.add("FM_SQ_MELEE");
      if (!o.isEmpty()) o.add("FM_SQ_SKIP");
      return o;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done) return false;
      Side s = g.scenario.flankSide;
      if (!rolled) {
        if (a.type != Action.Type.RESPOND || !"FM_ORDERS".equals(a.arg(0))) return false;
        rolled = true;
        List<Piece> sq = squares(g); int pool = pool(g);
        List<Face> f = g.rollDice(pool + sq.size());
        g.rolls.add(new Combat.Roll(s, Msg.of("roll.flankOrders"), f, -1));
        List<Face> mine = new ArrayList<>(f.subList(0, pool));
        g.log("log.fmOrderRoll", s, Msg.dice(mine));
        for (int i = 0; i < sq.size(); i++) {
          Face x = f.get(pool + i); sqUnit.add(sq.get(i).id); sqFace.add(x);
          g.log("log.fmSquareDie", Msg.p(sq.get(i)), Msg.dice(Collections.singletonList(x)));
        }
        int sabres = 0; for (Face x : f) if (x == Face.SABRE) sabres++;
        if (sabres >= 2 && g.gmtDeck()) { g.drawTactician(s, g.privateTac() ? seat(g) : "CIC"); g.log("log.fmTwoSabres", s); }
        faces.addAll(mine);
        return true;
      }
      if (faces.isEmpty()) {
        if (sqUnit.isEmpty() || a.type != Action.Type.RESPOND || !squareOptions(g).contains(a.arg(0))) return false;
        Piece p = g.piece(sqUnit.get(0)); String o = a.arg(0);
        sqUnit.remove(0); sqFace.remove(0);
        if (o.equals("FM_SQ_SKIP")) return true;
        if (o.equals("FM_SQ_LEAVE")) { g.returnSquareCard(p); g.log("log.fmSquareLeft", Msg.p(p), pool(g)); }
        p.ordered = true; p.extraOrder = true;
        if (o.equals("FM_SQ_MELEE")) { p.meleeOnly = true; p.moveDone = true; }
        Piece rider = g.leaderAt(p.hex);
        if (rider != null && rider.side == p.side) { rider.ordered = true; rider.extraOrder = true; if (p.meleeOnly || p.inSquare()) rider.moveDone = true; }
        g.log(o.equals("FM_SQ_MELEE") ? "log.fmOrderedMelee" : "log.fmOrdered", s, Msg.p(p));
        return true;
      }
      Face f = faces.get(0);
      if (a.type == Action.Type.DECLINE) { faces.remove(0); return true; }
      if (a.type != Action.Type.SELECT_PIECE || !candidates(g, f).contains(a.intArg(0))) return false;
      Piece p = g.piece(a.intArg(0));
      p.ordered = true; p.extraOrder = true;
      if (f == Face.SABRE) { p.meleeOnly = true; p.moveDone = true; }
      Piece rider = g.leaderAt(p.hex);
      if (rider != null && rider.side == p.side) { rider.ordered = true; rider.extraOrder = true; if (p.meleeOnly) rider.moveDone = true; }
      g.log(f == Face.SABRE ? "log.fmOrderedMelee" : "log.fmOrdered", s, Msg.p(p));
      faces.remove(0);
      return true;
    }
  }
}

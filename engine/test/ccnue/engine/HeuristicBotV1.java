// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccnue.engine.Types.*;
import ccue.engine.Side;
import java.util.*;

/**
 * FROZEN copy of HeuristicBot as merged in #37 (5 Nov 2026): the yardstick a new version must beat (BotMatch --vs v1). Do not edit.
 * The AI opponent, first level (cc-ue-core docs/ai-opponent.md: the CCN pilot). A heuristic player: it answers every
 * decision kind the engine asks, judging cards, orders, moves and battles by the expected hits the engine's own dice
 * give (Combat.diceVs and the hitting faces), threats to its units, objectives and support. No look-ahead yet.
 *
 * <p>It sees only what its seat may see: its own hand (the decision's cards and options), the battlefield, banners and
 * discards. It never reads the other side's hand. Anything it has no rule for is answered by a random legal choice from
 * its own random stream, and an action the engine refuses is retried that way, so it can never stall a game.
 *
 * <p>{@link #reason()} gives a short English explanation of the last choice (for the log, once the UI shows it).
 * Game-neutral seam (to become core's {@code ccue.ai.Bot}): {@code choose(game, random)} and {@code reason()}.
 */
public final class HeuristicBotV1 {
  private String reason = "";
  private String last; private int lastHist = -1, fails;
  private final Set<Integer> moveTried = new HashSet<>(); private int moveTurn = -1;

  /** The last choice explained (English), or "" when it was a fallback. */
  public String reason() { return reason; }

  /** The action for the decision in hand (the side to act is the decision's side). */
  public Action choose(Game g, Random r) {
    Decision d = g.decision(); int h = g.encodedHistory().size(); String key = String.valueOf(d);
    // asked the same again with nothing applied: the engine refused the last answer, so answer at random from here
    if (key.equals(last) && h == lastHist) { if (++fails > 1) { reason = ""; return RandomPlayer.choose(g, r); } } else fails = 0;
    last = key; lastHist = h; reason = "";
    try { Action a = pick(g, d, r); if (a != null) return a; } catch (RuntimeException e) { /* fall back */ }
    reason = ""; return RandomPlayer.choose(g, r);
  }

  // ================================================================ evaluation helpers

  static final double[] FACE_P = { 2 / 6.0, 1 / 6.0, 1 / 6.0 };   // infantry, cavalry, artillery faces on a die
  /** Chance one die hits a unit of this arm (sabres in melee when the attacker's type allows). */
  static double hitP(Piece attacker, Piece target, boolean melee) {
    double p = target.arm() == Arm.INFANTRY ? FACE_P[0] : target.arm() == Arm.CAVALRY ? FACE_P[1] : FACE_P[2];
    if (melee && attacker.type != null && attacker.type.sabreHits()) p += 1 / 6.0;
    return p;
  }
  static int dice(Game g, Piece a, Hex from, Hex to, boolean melee) {
    try { return Combat.diceVs(g, a, from, to, melee, true); } catch (RuntimeException e) { return 0; }
  }
  /** Expected hits of the best battle this unit could make from a hex (0 when none). */
  static double bestShot(Game g, Piece p, Hex from) {
    double best = 0;
    for (Piece t : enemies(g, p.side)) {
      int dist = Board.distance(from, t.hex);
      if (dist == 0) continue;
      boolean melee = dist == 1;
      if (!melee && (p.type == null || dist > range(p))) continue;
      double e = dice(g, p, from, t.hex, melee) * hitP(p, t, melee);
      best = Math.max(best, value(t, e));
    }
    return best;
  }
  /** Ranged reach of a unit (artillery 5, infantry 2, cavalry none); the engine checks the real rule at battle time. */
  static int range(Piece p) { if (p.type != null && p.type.range > 0) return p.type.range; return p.arm() == Arm.ARTILLERY ? 5 : p.arm() == Arm.INFANTRY ? 2 : 0; }
  /** A battle's worth: expected hits, with a bonus when they could take the target's last blocks (a banner). */
  static double value(Piece target, double expected) {
    double v = expected;
    if (expected >= target.blocks - 0.5) v += 1.5;
    if (target.blocks == 1) v += 0.5;
    return v;
  }
  static List<Piece> enemies(Game g, Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : g.own(s.other())) if (!p.isLeader()) l.add(p); return l; }
  static int distEnemy(Game g, Hex h, Side s) { int b = 99; for (Piece e : enemies(g, s)) b = Math.min(b, Board.distance(h, e.hex)); return b; }
  /** Expected hits the enemy could put on a unit standing on this hex next turn (adjacent melee and fire in range). */
  static double threat(Game g, Piece p, Hex at) {
    double t = 0;
    for (Piece e : enemies(g, p.side)) {
      int dist = Board.distance(at, e.hex);
      if (dist == 1) t += Math.max(1, dice(g, e, e.hex, at, true)) * hitP(e, p, true) * 0.6;
      else if (dist <= range(e) && dist > 1) t += 2 * hitP(e, p, false) * 0.4;
    }
    return t;
  }
  /** Friendly units next to a hex (support: two or more let a unit ignore a flag). */
  static int support(Game g, Side s, Hex h, Piece self) {
    int n = 0; for (Hex x : g.board.neighbours(h)) { Piece u = g.unitAt(x); if (u != null && u.side == s && u != self) n++; } return n;
  }
  /** Distance to the nearest objective hex the side scores (0 if none in the scenario). */
  static int distObjective(Game g, Side s, Hex h) {
    List<Hex> l = g.scenario.turnStartObjectives.get(s); if (l == null || l.isEmpty()) return 0;
    int b = 99; for (Hex o : l) b = Math.min(b, Board.distance(h, o)); return b;
  }
  static int terrainCover(Game g, Hex h) {
    switch (g.board.terrain(h)) { case FOREST: case TOWN: case CHURCH: return 2; case HILL: return 1; default: return 0; }
  }

  // ================================================================ decisions

  Action pick(Game g, Decision d, Random r) {
    Side s = d.side;
    switch (d.kind) {
      case PLAY_CARD: { Card c = bestCard(g, s, d.cards); reason = "plays " + c.title + " (" + String.format(Locale.ROOT, "%.1f", cardScore(g, s, c)) + " expected hits from the units it can order)"; return new Action(Action.Type.PLAY_CARD, c.name()); }
      case CHOOSE_CARD: { Card c = bestCard(g, s, d.cards); reason = "keeps " + c.title; return new Action(Action.Type.CHOOSE_CARD, c.name()); }
      case ORDER_SECTION: {
        String b = null; double bv = -1;
        for (String o : d.options) { double v = sectionValue(g, s, Board.Flank.valueOf(o), 4); if (v > bv) { bv = v; b = o; } }
        reason = "orders the " + b.toLowerCase(Locale.ROOT) + " section"; return new Action(Action.Type.ORDER_SECTION, b);
      }
      case ORDER: return order(g, d);
      case MOVE: return move(g, d);
      case COMBAT: return combat(g, d);
      case BATTLE_BACK: reason = "battles back"; return new Action(Action.Type.RESPOND, d.options.contains("BB:TURN") ? "BB:TURN" : d.options.contains("BB:YES") ? "BB:YES" : d.options.get(0));
      case LEADER_CHECK: reason = "checks for leader casualties"; return new Action(Action.Type.RESPOND, "LEADER_CHECK");
      case IGNORE_FLAGS: return ignore(g, d);
      case RETREAT: case LEADER_RETREAT: return retreat(g, d);
      case ADVANCE: {
        if (d.hexes.isEmpty()) return new Action(Action.Type.DECLINE);
        Piece p = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
        Hex b = null; double bv = -99;
        for (Hex h : d.hexes) { double v = p == null ? 0 : bestShot(g, p, h) - 0.5 * threat(g, p, h); if (v > bv) { bv = v; b = h; } }
        if (p != null && p.arm() != Arm.CAVALRY && bv < 0.3 && d.canDecline) { reason = "holds its ground"; return new Action(Action.Type.DECLINE); }
        reason = "takes ground"; return new Action(Action.Type.ADVANCE, b.toString());
      }
      case BONUS_ATTACK: {
        Piece p = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
        Hex b = null; double bv = -1;
        for (Hex h : d.hexes) { Piece t = g.unitAt(h); if (t == null || p == null) continue; double v = value(t, dice(g, p, p.hex, h, true) * hitP(p, t, true)); if (v > bv) { bv = v; b = h; } }
        if (b == null) { reason = "no bonus attack"; return new Action(Action.Type.DECLINE); }
        reason = "bonus attack on the weakest target"; return new Action(Action.Type.BONUS_ATTACK, b.toString());
      }
      case SELECT_PIECE:
        if (d.msg != null && d.msg.key.equals("prompt.shortSupply")) return shortSupplyPick(g, d);
        return selectPiece(g, d);
      case SELECT_HEX:
        if (d.msg != null && (d.msg.key.equals("prompt.shortSupplyHex") || d.msg.key.equals("prompt.tacHex.SHORT_SUPPLY"))) return shortSupplyPlace(g, d);
        return null;
      case RESPOND: return respond(g, d, r);
      default: return null;   // SELECT_HEX, ASSIGN and the rest: a random legal choice
    }
  }

  // ---------------------------------------------------------------- cards

  /** Expected-hit value of the units a section card could order there (the best `orders` of them). */
  double sectionValue(Game g, Side s, Board.Flank f, int n) {
    List<Double> v = new ArrayList<>();
    for (Piece p : g.own(s)) {
      if (p.isLeader() || !g.board.flanks(p.hex, s).contains(f)) continue;
      v.add(unitPotential(g, p));
    }
    v.sort(Collections.reverseOrder());
    double t = 0; for (int i = 0; i < Math.min(n, v.size()); i++) t += v.get(i);
    return t;
  }
  /** What ordering this unit would likely achieve: its best battle now, or one after a move, or getting out of danger. */
  double unitPotential(Game g, Piece p) {
    double now = bestShot(g, p, p.hex);
    double after = 0;
    try { for (Hex h : g.reachable(p).keySet()) after = Math.max(after, bestShot(g, p, h) * 0.7); } catch (RuntimeException e) { /* none */ }
    double escape = p.blocks < p.type.blocks && threat(g, p, p.hex) >= p.blocks - 0.5 ? 0.6 : 0;
    double objective = distObjective(g, p.side, p.hex) > 0 && distObjective(g, p.side, p.hex) <= 2 ? 0.4 : 0;
    return Math.max(now, after) + escape + objective;
  }
  double cardScore(Game g, Side s, Card c) {
    if (c.section) {
      double v = 0;
      for (Board.Flank f : Board.Flank.values()) { int o = c.orders(f); if (o == 0) continue; v += sectionValue(g, s, f, o < 0 ? 6 : o); }
      if (c.isScout() && g.scenario.scoutBanner.contains(s)) v += 2.0;
      if (c.isScout()) v += 0.3;
      return v;
    }
    if (c.isTakeCommand()) {
      double best = 0;
      for (Piece l : g.own(s)) if (l.isLeader() && (c.takeCommandFlank() == null || g.board.flanks(l.hex, s).contains(c.takeCommandFlank()))) {
        double v = 0; Piece u = g.unitAt(l.hex); if (u != null && u.side == s) v += unitPotential(g, u);
        for (Hex n : g.board.neighbours(l.hex)) { Piece x = g.unitAt(n); if (x != null && x.side == s) v += 0.6 * unitPotential(g, x); }
        best = Math.max(best, v);
      }
      return best;
    }
    switch (c) {
      case CAVALRY_CHARGE: return armValue(g, s, Arm.CAVALRY, 4) * 1.4;
      case BAYONET_CHARGE: return armValue(g, s, Arm.INFANTRY, 4) * 1.2;
      case FIRE_AND_HOLD: return (armValue(g, s, Arm.INFANTRY, 4) + armValue(g, s, Arm.ARTILLERY, 4)) * 0.6;
      case BOMBARD: return armValue(g, s, Arm.ARTILLERY, 4) * 1.1;
      case GIVE_THEM_COLD_STEEL: { double v = 0; for (Piece p : g.own(s)) if (!p.isLeader() && distEnemy(g, p.hex, s) == 1) v += bestShot(g, p, p.hex) + 0.3; return v; }
      case LEADERSHIP: case LA_GRANDE_MANOEUVRE: return sectionValue(g, s, Board.Flank.CENTER, 3) + 1.0;
      case FORCE_MARCH: return 1.5;
      case ELAN: return 2.5;
      case COUNTER_ATTACK: return 2.0;
      case RALLY: { double dmg = 0; for (Piece p : g.own(s)) if (!p.isLeader() && p.blocks < p.type.blocks) dmg += Math.min(2, p.type.blocks - p.blocks) * 0.7; return 0.5 + Math.min(4, dmg); }
      case SHORT_SUPPLY: return shortSupplyBest(g, s, null) == null ? 0 : shortSupplyValue(g, s, shortSupplyBest(g, s, null));
      case FIRST_STRIKE: return 0.2;   // kept for the defence
      default: return 1.0;
    }
  }
  double armValue(Game g, Side s, Arm a, int n) {
    List<Double> v = new ArrayList<>(); for (Piece p : g.own(s)) if (p.arm() == a) v.add(unitPotential(g, p));
    v.sort(Collections.reverseOrder()); double t = 0; for (int i = 0; i < Math.min(n, v.size()); i++) t += v.get(i); return t;
  }
  Card bestCard(Game g, Side s, List<Card> cs) { Card b = null; double bv = -1; for (Card c : cs) { double v = cardScore(g, s, c); if (v > bv) { bv = v; b = c; } } return b; }

  // ---------------------------------------------------------------- orders, moves, battles

  Action order(Game g, Decision d) {
    Side s = d.side;
    List<Piece> cand = new ArrayList<>(); for (int id : d.pieces) { Piece p = g.piece(id); if (!p.ordered) cand.add(p); }
    if (cand.isEmpty() || d.max == 0) { reason = "orders done"; return new Action(Action.Type.ORDERS_DONE); }
    if (g.takeCommandLeaderPending()) {   // Take Command: the Leader with the most around him
      Piece b = null; double bv = -1;
      for (Piece p : cand) if (p.isLeader()) { double v = 0; Piece u = g.unitAt(p.hex); if (u != null && u.side == s) v += unitPotential(g, u); for (Hex n : g.board.neighbours(p.hex)) { Piece x = g.unitAt(n); if (x != null && x.side == s) v += unitPotential(g, x); } if (v > bv) { bv = v; b = p; } }
      if (b == null) b = cand.get(0);
      reason = "takes command with " + b.name; return new Action(Action.Type.ORDER, String.valueOf(b.id));
    }
    Piece b = null; double bv = 0.15;
    for (Piece p : cand) { if (p.isLeader()) continue; double v = unitPotential(g, p); if (v > bv) { bv = v; b = p; } }
    if (b == null) { reason = "no unit worth ordering"; return new Action(Action.Type.ORDERS_DONE); }
    reason = "orders " + b.label() + String.format(Locale.ROOT, " (%.1f expected)", bv);
    if (b.inSquare() && !g.adjacentEnemyCavalry(b.hex, s)) return new Action(Action.Type.ORDER, String.valueOf(b.id), "unsquare");
    return new Action(Action.Type.ORDER, String.valueOf(b.id));
  }

  /** A hex's worth to a unit standing there: its best battle, less the danger, plus cover, support and objectives. */
  double hexValue(Game g, Piece p, Hex h) {
    double shot = bestShot(g, p, h);
    double danger = threat(g, p, h) * (p.blocks <= 2 ? 1.2 : 0.7);
    double cover = 0.25 * terrainCover(g, h) + 0.15 * Math.min(2, support(g, p.side, h, p));
    int dObj = distObjective(g, p.side, h); double obj = dObj == 0 ? 0 : Math.max(0, 0.6 - 0.15 * dObj);
    double closer = -0.05 * distEnemy(g, h, p.side);
    if (p.arm() == Arm.ARTILLERY && distEnemy(g, h, p.side) == 1) danger += 1.0;
    return shot - danger + cover + obj + closer;
  }

  Action move(Game g, Decision d) {
    if (moveTurn != g.turn()) { moveTried.clear(); moveTurn = g.turn(); }
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      if (moveTried.contains(id) || p.moved > 0 || p.moveDone || p.isLeader()) continue;
      moveTried.add(id);
      double here = hexValue(g, p, p.hex); Hex best = null; double bv = here + 0.2;
      for (Hex h : g.reachable(p).keySet()) { if (h.equals(p.hex)) continue; double v = hexValue(g, p, h); if (v > bv) { bv = v; best = h; } }
      if (best != null) { reason = "moves " + p.label() + " to " + best + String.format(Locale.ROOT, " (%.1f there against %.1f)", bv, here); return new Action(Action.Type.MOVE, String.valueOf(id), best.toString()); }
    }
    for (int id : d.pieces) {   // Leaders: join the most useful friendly unit within reach that has none
      Piece l = g.piece(id);
      if (!l.isLeader() || moveTried.contains(id) || l.moved > 0 || l.moveDone) continue;
      moveTried.add(id);
      Piece cur = g.unitAt(l.hex); if (cur != null && cur.side == l.side && distEnemy(g, l.hex, l.side) <= 3) continue;
      Hex best = null; int bv = 99;
      for (Hex h : g.reachable(l).keySet()) { Piece u = g.unitAt(h); if (u == null || u.side != l.side || g.leaderAt(h) != null) continue; int v = distEnemy(g, h, l.side); if (v < bv) { bv = v; best = h; } }
      if (best != null && !best.equals(l.hex)) { reason = l.name + " joins a unit nearer the fight"; return new Action(Action.Type.MOVE, String.valueOf(id), best.toString()); }
    }
    reason = "moves done"; return new Action(Action.Type.MOVES_DONE);
  }

  Action combat(Game g, Decision d) {
    Piece bp = null; Hex bh = null; double bv = 0;
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      for (Hex h : Combat.targets(g, p)) {
        Piece t = g.unitAt(h); boolean melee = Board.distance(p.hex, h) == 1;
        double e = t == null ? 0.3 : dice(g, p, p.hex, h, melee) * hitP(p, t, melee);
        double v = t == null ? 0.3 : value(t, e);
        if (melee && t != null) v -= 0.3 * dice(g, t, h, p.hex, true) * hitP(t, p, true);   // its battle back
        if (v > bv) { bv = v; bp = p; bh = h; }
      }
    }
    if (bp == null) { reason = "combat done"; return new Action(Action.Type.COMBAT_DONE); }
    reason = bp.label() + " battles " + bh + String.format(Locale.ROOT, " (%.1f)", bv);
    return new Action(Action.Type.ATTACK, String.valueOf(bp.id), bh.toString());
  }

  Action ignore(Game g, Decision d) {
    boolean card = d.options.contains("HOLD_THE_LINE_LEADER"); String coup = null;
    for (String o : d.options) if (o.startsWith("HOLD_THE_LINE_COUP")) coup = o;
    int normal = d.max; for (String o : d.options) if (o.startsWith("NORMAL:")) normal = Integer.parseInt(o.substring(7));
    Piece u = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
    if ((card || coup != null) && u != null && u.blocks >= 2) {
      reason = "holds the line";
      return coup != null ? new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "COUP") : new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max));
    }
    reason = "ignores the flags it may";
    return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(card || coup != null || d.options.contains("SQUARE") ? normal : d.max));
  }

  Action retreat(Game g, Decision d) {
    Piece p = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
    String b = null; double bv = -99;
    for (Hex h : d.hexes) {
      double v = distEnemy(g, h, d.side) + 0.5 * support(g, d.side, h, p) + 0.3 * terrainCover(g, h);
      if (d.kind == Decision.Kind.LEADER_RETREAT) { Piece u = g.unitAt(h); if (u != null && u.side == d.side) v += 3; }
      if (v > bv) { bv = v; b = h.toString(); }
    }
    if (b == null && !d.options.isEmpty()) b = d.options.get(0);
    if (b == null) return null;
    reason = "retreats toward safety and support";
    return new Action(d.kind == Decision.Kind.RETREAT ? Action.Type.RETREAT : Action.Type.LEADER_RETREAT, b);
  }

  Action selectPiece(Game g, Decision d) {
    if (d.pieces.isEmpty()) return new Action(Action.Type.DECLINE);
    if (d.prompt != null && d.prompt.contains("relocate")) return new Action(Action.Type.DECLINE);
    Piece b = null; double bv = -99;
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      double v = p.side != d.side ? (p.isLeader() ? 0 : 5 - p.blocks) : (p.isLeader() ? 0 : unitPotential(g, p) + (p.blocks < p.type.blocks ? 1 : 0));
      if (v > bv) { bv = v; b = p; }
    }
    reason = "chooses " + b.label();
    return new Action(Action.Type.SELECT_PIECE, String.valueOf(b.id));
  }

  // ---------------------------------------------------------------- Short Supply (Mark, 5 Nov 2026)
  // Played when the opponent has a threatening unit near you: often on a slow unit (artillery is often a good choice), or
  // in a section where the opponent has poor choices for placing it (the Spanish right flank at Espinosa). Or to rescue
  // your own depleted unit that is of no use and risks becoming a banner. Placing your own unit sent back: where it can
  // still strike or get back into the action, boundary hexes for flexibility (more cards can order it), the same section
  // as units it can use a Tactic card with (artillery with artillery for Bombard); a rescued unit goes somewhere safe,
  // behind blocking terrain or its own lines, perhaps giving support, out of immediate enemy reach.

  private String ssWhy = "";

  /** Expected hits this enemy unit could put on our units from where it stands. */
  static double menace(Game g, Piece e) {
    double best = 0;
    for (Piece u : g.own(e.side.other())) {
      if (u.isLeader() || u.hex == null) continue;
      int dist = Board.distance(e.hex, u.hex); if (dist == 0) continue;
      boolean melee = dist <= Math.max(1, e.type.moveBattle + 1) && e.arm() == Arm.CAVALRY || dist == 1;
      if (!melee && dist > range(e)) continue;
      double x = (melee ? Math.max(1, dice(g, e, e.hex, u.hex, dist == 1)) : dice(g, e, e.hex, u.hex, false)) * hitP(e, u, melee);
      if (x >= u.blocks - 0.5) x += 1.0;   // could take a banner
      best = Math.max(best, x);
    }
    return best;
  }
  /** How slowly a unit gets back into the fight (artillery slowest, cavalry quickest). */
  static double slowness(Piece p) { return p.arm() == Arm.ARTILLERY ? 1.0 : p.arm() == Arm.INFANTRY ? 0.6 : 0.25; }

  /** The worth of a baseline hex to the unit's owner, placing it there: back in the action, or safe when rescued. */
  double placeValue(Game g, Piece p, Hex h, boolean rescue) {
    Side s = p.side;
    double safety = Math.min(6, distEnemy(g, h, s)) * 0.3 - threatFrom(g, p, h) + 0.3 * terrainCover(g, h);
    if (rescue) return safety * 2 + 0.3 * Math.min(2, support(g, s, h, p));
    double v = 0;
    if (g.board.flanks(h, s).size() > 1) v += 0.8;   // boundary hex: more cards can order it
    else if (sectionEdge(g, h, s)) v += 0.4;          // one step from another section
    int dE = distEnemy(g, h, s), reach = Math.max(1, p.type.move) + Math.max(1, range(p));
    v += Math.max(0, 1.2 - 0.15 * Math.max(0, dE - reach));   // can strike or get back into the action soon
    EnumSet<Board.Flank> fl = g.board.flanks(h, s); int same = 0;
    for (Piece u : g.own(s)) if (u != p && !u.isLeader() && u.hex != null && u.arm() == p.arm() && !Collections.disjoint(g.board.flanks(u.hex, s), fl)) same++;
    v += 0.25 * Math.min(3, same);   // can share a Tactic card (Bombard, Cavalry Charge, Bayonet Charge)
    v += 0.15 * Math.min(2, support(g, s, h, p));
    return v + 0.3 * safety;
  }
  /** A hex next to a hex of another section (one move from being ordered by the neighbouring section's cards). */
  static boolean sectionEdge(Game g, Hex h, Side s) {
    EnumSet<Board.Flank> f = g.board.flanks(h, s);
    for (Hex n : g.board.neighbours(h)) if (!f.containsAll(g.board.flanks(n, s))) return true;
    return false;
  }
  /** Threat on a hex for a unit, counting line of sight for ranged fire (blocking terrain protects). */
  static double threatFrom(Game g, Piece p, Hex at) {
    double t = 0;
    for (Piece e : enemies(g, p.side)) {
      int dist = Board.distance(at, e.hex);
      if (dist == 1) t += Math.max(1, dice(g, e, e.hex, at, true)) * hitP(e, p, true) * 0.6;
      else if (dist > 1 && dist <= range(e)) { boolean see; try { see = Combat.los(g, e.hex, at, false); } catch (RuntimeException x) { see = true; } if (see) t += 2 * hitP(e, p, false) * 0.4; }
      else if (e.arm() == Arm.CAVALRY && dist <= e.type.move + 1) t += 0.3;
    }
    return t;
  }
  /** Is this own unit worth rescuing: depleted, little use where it is, and at risk of becoming a banner? */
  boolean rescueCase(Game g, Piece p) {
    return p.blocks == 1 && threatFrom(g, p, p.hex) >= 0.4 && bestShot(g, p, p.hex) < 0.6;
  }
  /** The value of sending this unit back, for the side playing Short Supply. */
  double shortSupplyValue(Game g, Side s, Piece p) {
    if (p.side == s) { ssWhy = "rescues a depleted unit before it becomes a banner"; return rescueCase(g, p) ? 1.2 + threatFrom(g, p, p.hex) : 0; }
    double m = menace(g, p);
    List<Hex> hs = Orders.shortSupplyHexes(g, p);
    double theirBest = -9; for (Hex h : hs) theirBest = Math.max(theirBest, placeValue(g, p, h, false));
    int back = 99; for (Hex h : hs) back = Math.min(back, distEnemy(g, h, p.side));
    double away = Math.max(0, Math.min(6, back) - distEnemy(g, p.hex, p.side));   // hexes it must come back
    double v = m * 1.2 + slowness(p) * away * 0.35 - 0.4 * Math.max(0, theirBest);
    if (p.arm() == Arm.ARTILLERY) v += 0.4;
    ssWhy = String.format(Locale.ROOT, "a threat (%.1f expected hits)%s%s", m, p.arm() == Arm.ARTILLERY ? ", slow artillery" : "", theirBest < 1.0 ? ", poor places to put it" : "");
    return v;
  }
  /** The best unit to send back among those allowed (all legal on the field when ids is null). */
  Piece shortSupplyBest(Game g, Side s, List<Integer> ids) {
    Piece b = null; double bv = 0.0001; String why = "";
    List<Piece> cand = new ArrayList<>();
    if (ids != null) for (int id : ids) cand.add(g.piece(id));
    else for (Piece p : g.pieces) if (g.onField(p) && !p.isLeader() && !Game.isGarrison(p) && !p.inSquare() && !g.shortSupplyBarred(s, p) && !Orders.shortSupplyHexes(g, p).isEmpty()) cand.add(p);
    for (Piece p : cand) { double v = shortSupplyValue(g, s, p); if (v > bv) { bv = v; b = p; why = ssWhy; } }
    ssWhy = why; return b;
  }
  Action shortSupplyPick(Game g, Decision d) {
    Piece b = shortSupplyBest(g, d.side, d.pieces);
    if (b == null) b = g.piece(d.pieces.get(0));
    reason = "Short Supply on " + b.label() + ": " + ssWhy;
    return new Action(Action.Type.SELECT_PIECE, String.valueOf(b.id));
  }
  Action shortSupplyPlace(Game g, Decision d) {
    Piece p = !d.pieces.isEmpty() ? g.piece(d.pieces.get(0)) : g.shortSupplyPiece != null ? g.piece(g.shortSupplyPiece) : null;
    if (p == null || d.hexes.isEmpty()) return null;
    boolean rescue = rescueCase(g, p) || p.blocks == 1;
    Hex b = null; double bv = -99;
    for (Hex h : d.hexes) { double v = placeValue(g, p, h, rescue); if (v > bv) { bv = v; b = h; } }
    reason = (rescue ? "puts " + p.label() + " somewhere safe at " : "puts " + p.label() + " back where it can rejoin the fight at ") + b
      + (rescue ? "" : g.board.flanks(b, p.side).size() > 1 ? " (a boundary hex)" : sectionEdge(g, b, p.side) ? " (by the section line)" : "");
    return new Action(Action.Type.SELECT_HEX, b.toString());
  }

  // ---------------------------------------------------------------- responses (reactions, Tactician windows, Inspired Tacticians)

  Action respond(Game g, Decision d, Random r) {
    List<String> o = d.options; Side s = d.side;
    if (o.contains("UNPAID")) {   // Inspired Tacticians: pay with the least useful card when holding two or more
      List<String> pays = new ArrayList<>(); for (String x : o) if (x.startsWith("PAY:")) pays.add(x);
      boolean pay = pays.contains("PAY:TUCKED") || g.tacticianHand(s).size() >= 2;
      reason = pay ? "pays for the Inspired Action" : "draws a Tactician card instead";
      return new Action(Action.Type.RESPOND, pay && !pays.isEmpty() ? (pays.contains("PAY:TUCKED") ? "PAY:TUCKED" : pays.get(pays.size() - 1)) : "UNPAID");
    }
    if (!o.isEmpty() && o.get(0).startsWith("PAY:")) return new Action(Action.Type.RESPOND, o.contains("PAY:TUCKED") ? "PAY:TUCKED" : o.get(o.size() - 1));
    if (o.contains("LUCKY")) { reason = "Lucky Generals"; return new Action(Action.Type.RESPOND, "LUCKY"); }
    for (String x : o) if (x.startsWith("RECOVER:")) { reason = "recovers a Leader of Honor"; return new Action(Action.Type.RESPOND, x); }
    if (o.contains("GARRISON")) { reason = "leaves a Garrison in the building"; return new Action(Action.Type.RESPOND, "GARRISON"); }
    if (d.msg != null && d.msg.key.equals("prompt.capableTactician")) {   // Recover a Leader of Honor first, else the most useful card
      String b = null; for (String x : o) if (x.startsWith("RECOVER:")) b = x;
      if (b == null) for (String x : o) if (x.startsWith("TAKE:") && (b == null || !x.contains("SHORT_SUPPLY"))) b = x;
      if (b != null) { reason = "Capable Tactician: " + b.toLowerCase(Locale.ROOT).replace('_', ' '); return new Action(Action.Type.RESPOND, b); }
    }
    // the defender's reactions to a melee
    if (o.contains("NONE") && d.pieces.size() == 1) {
      Piece du = g.piece(d.pieces.get(0));
      if (o.contains("SQUARE") && du.blocks >= 2) { reason = "forms square against cavalry"; return new Action(Action.Type.RESPOND, "SQUARE"); }
      if (o.contains("RETIRE") && du.blocks <= 2) { reason = "retires and reforms"; return new Action(Action.Type.RESPOND, "RETIRE"); }
      if (o.contains("FIRST_STRIKE")) { reason = "plays First Strike"; return new Action(Action.Type.RESPOND, "FIRST_STRIKE"); }
      for (String x : o) if (x.startsWith("TAC:") || x.startsWith("LOH:")) { reason = "reacts with " + x.split(":")[1].toLowerCase(Locale.ROOT).replace('_', ' '); return new Action(Action.Type.RESPOND, x); }
      reason = "no reaction"; return new Action(Action.Type.RESPOND, "NONE");
    }
    if (o.contains("PASS")) {   // a Tactician window on its own turn
      for (String x : o) if (x.startsWith("LOH:COUP:") || x.startsWith("LOH:SIG:")) {
        String[] f = x.split(":"); Piece u = g.piece(Integer.parseInt(f[4]));
        if (u != null && u.hex != null && distEnemy(g, u.hex, u.side) <= 2) { reason = "Leader of Honor: " + f[3].toLowerCase(Locale.ROOT).replace('_', ' '); return new Action(Action.Type.RESPOND, x); }
      }
      for (String x : o) {
        if (!x.startsWith("TAC:")) continue;
        String[] f = x.split(":"); Tactician t; try { t = Tactician.valueOf(f[1]); } catch (Exception e) { continue; }
        if (t == Tactician.LEADER_BONUS_ORDERS) continue;
        if (t == Tactician.SHORT_SUPPLY) continue;   // judged below, on the best unit to send
        if (f.length > 2) { Piece u = g.piece(Integer.parseInt(f[2].split("@")[0])); if (u == null || u.hex == null || distEnemy(g, u.hex, u.side) > 2) continue; }
        reason = "plays " + t.title; return new Action(Action.Type.RESPOND, x);
      }
      List<Integer> ss = new ArrayList<>();
      for (String x : o) if (x.startsWith("TAC:SHORT_SUPPLY:")) ss.add(Integer.parseInt(x.split(":")[2].split("@")[0]));
      if (!ss.isEmpty()) {
        Piece b = shortSupplyBest(g, s, ss);
        if (b != null && shortSupplyValue(g, s, b) >= 1.6) { reason = "plays Short Supply on " + b.label() + ": " + ssWhy; return new Action(Action.Type.RESPOND, "TAC:SHORT_SUPPLY:" + b.id); }
      }
      reason = "keeps its Tactician cards"; return new Action(Action.Type.RESPOND, "PASS");
    }
    return null;
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Scenario special rules that are not national rules (game-only, CCN):
 * <ul>
 * <li><b>redeploy: SIDE N</b>: before the battle, the side's Iconic Commander may relocate his units up to N hexes in
 *   total, e.g. 4 units 1 hex each or 2 units 2 hexes each (Wellington, as in the Waterloo Grand Battle; EPIC21 Quatre
 *   Bras; Mark, 4 Nov 2026). Each move goes to an empty hex the unit could stand on, counted as the straight hex distance.
 *   A Leader on the unit's hex stays where he is.</li>
 * <li><b>scoutbanner: SIDE</b>: time pressure (EPIC21): at the end of a turn in which a Scout card was played and its
 *   Corps Command Stars were not used, the side may take a Permanent Victory Banner instead of the Scout's second card
 *   (it draws one card, and the stars draw no Tactician card); not if that banner would win the battle.</li>
 * <li><b>reinforce: SIDE NATION hex=x,y dice=N FACE:K=CODE...</b> (M509 Lindenau, SCEN_1110): at the start of each turn
 *   of the side, before its Command card, a reinforcement roll; a unit of the type the dice give is placed on the hex if
 *   no unit (and no enemy Leader) is there. The roll is its own step (RESPOND "REINF_ROLL"), as the Flank March roll is.</li>
 * </ul>
 */
final class SpecialRules {
  private SpecialRules() {}

  // ------------------------------------------------------------------ M509 Lindenau: the reinforcement roll

  // ------------------------------------------------------------------ GG02, MD15: the reinforcement timeline (SCEN_1114)

  /** GG03's option for a new French player: no Prussian reinforcements (no timeline roll). */
  static final String NO_PRUSSIANS = "GG03_NO_PRUSSIANS";
  /** At the start of a turn: true (and the roll pushed) when the side on turn rolls for its reinforcement timeline. */
  static boolean timelineStart(Game g) {
    if (flankingStart(g)) return true;   // MB04: Prince Adam's flanking manoeuvre, rolled before the card (SCEN_1118)
    if (g.option(Game.SCEN_1115)) {   // KP01: a group that arrives on a given turn of its side
      boolean any = false;
      for (int i = g.scenario.arrivals.size() - 1; i >= 0; i--) {
        Scenario.Arrival r = g.scenario.arrivals.get(i);
        if (r.turn > 0 && r.side == g.active && (g.turn + 1) / 2 == r.turn) { g.push(new ArrivalProc(i)); any = true; }
        else if (r.defer && r.side == g.active && on7(g)) {   // AC03: units that found no free hex last turn (SCEN_1123B)
          ArrivalProc p = new ArrivalProc(i); p.only = new TreeSet<>();
          for (int k = 0; k < p.items(g); k++) if (g.marks.remove("DEFER:" + i + ":" + k) != null) p.only.add(k);
          if (!p.only.isEmpty()) { p.started = true; g.log("log.arrivalDeferredNow", r.side); g.push(p); any = true; }
        }
      }
      if (any) return true;
    }
    Scenario.Timeline t = g.scenario.timeline;
    if (t == null || t.side != g.active || !g.option(Game.SCEN_1114) || g.option(NO_PRUSSIANS)) return false;
    boolean left = false; for (Scenario.Arrival r : g.scenario.arrivals) if (r.at > g.timeline) left = true;
    if (!left) return false;
    g.push(new TimelineProc());
    return true;
  }
  static final class TimelineProc implements Game.Proc {
    boolean rolled;
    @Override public Decision run(Game g) {
      if (rolled) return null;
      Scenario.Timeline t = g.scenario.timeline;
      Decision d = g.dec(Kind.RESPOND, t.side, "prompt.timelineRoll", t.side, t.dice, g.timeline);
      d.options.add("TIMELINE_ROLL");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (rolled || a.type != Action.Type.RESPOND || !"TIMELINE_ROLL".equals(a.arg(0))) return false;
      rolled = true;
      Scenario.Timeline t = g.scenario.timeline;
      List<Face> f = g.rollDice(t.dice);
      g.rolls.add(new Combat.Roll(t.side, Msg.of("roll.timeline"), f, -1));
      int k = 0; for (Face x : f) if (x == t.face) k++;
      int step = t.not ? (k == 0 ? 1 : 0) : k;
      int was = g.timeline; g.timeline += step;
      g.log("log.timelineRoll", t.side, Msg.dice(f), step, g.timeline);
      for (int i = g.scenario.arrivals.size() - 1; i >= 0; i--) {   // pushed last first: the earliest group sets up first
        Scenario.Arrival r = g.scenario.arrivals.get(i);
        if (r.side == t.side && r.at > was && r.at <= g.timeline) g.push(new ArrivalProc(i));
      }
      return true;
    }
    @Override public Game.Proc rebind(Game g) { TimelineProc c = new TimelineProc(); c.rolled = rolled; return c; }
  }
  /** A reinforcement group sets up, one unit at a time (then its Leader), on free hexes of its zone. */
  /** End of a turn (SCEN_1115): the side's turn-numbered draws (GG07), then any group arriving now. True when a group
   *  sets up first (the turn then ends when it is done). */
  // ================================================================== PF02 Battle of London (Pedro Fernández)

  /** A fortification (PF02): a hex with Field Works (the London defences and the star fort of Buckingham Palace). */
  static boolean fortified(Game g, Hex h) { return h != null && g.board.hasFieldWorks(h); }
  /** elite: SIDE CODES (PF02 Elite Troops): a unit next to one of its side's units of these types has 1 die more. */
  static boolean elite(Game g, Piece a) {
    Set<String> c = g.scenario.elite.get(a.side);
    if (c == null || a.hex == null || a.isLeader()) return false;
    for (Hex n : g.board.neighbours(a.hex)) { Piece u = g.unitAt(n); if (u != null && u != a && u.side == a.side && u.type != null && c.contains(u.type.code)) return true; }
    return false;
  }
  /** London Defences and King George III (PF02): the hits unit u takes from the attack now resolved (the attacker stands
   *  on g.attackFrom), its first hit ignored when a rule shields it. The two rules shield the same first hit. */
  static int shieldHits(Game g, Piece u, int hits, Side by) {
    if (hits <= 0 || u.isLeader() || by == u.side || u.hex == null) return hits;
    Piece att = g.attackFrom == null ? null : g.unitAt(g.attackFrom);
    String why = null;
    if (g.scenario.londonDef == u.side && att != null && att.side == by && att.arm() == Arm.ARTILLERY && fortified(g, u.hex)) why = "log.londonDefences";
    else if (palaceShield(g, u)) why = "log.kingGeorge";
    if (why == null) return hits;
    g.log(why, Msg.p(u));
    return hits - 1;
  }
  /** palaceguard: SIDE HEX (PF02 King George III): while no enemy unit holds the Palace, the side's units in it and next to it. */
  static boolean palaceShield(Game g, Piece u) {
    Object[] pg = g.scenario.palaceGuard;
    if (pg == null || pg[0] != u.side || u.hex == null) return false;
    Hex ph = (Hex) pg[1]; Piece occ = g.unitAt(ph);
    if (occ != null && occ.side != u.side) return false;
    return u.hex.equals(ph) || g.board.adjacent(u.hex, ph);
  }
  /** explosive: SIDE... (PF02 Explosive Ammunition): artillery fire that scores a hit on a unit not in a fortification
   *  takes 1 block from each enemy unit next to the target (after the target's own hits). */
  static void explosive(Game g, Piece a, Hex th, int hits) {
    if (hits <= 0 || a.arm() != Arm.ARTILLERY || !g.scenario.explosive.contains(a.side) || fortified(g, th) || g.phase == Game.Phase.OVER) return;
    List<Piece> l = new ArrayList<>();
    for (Hex n : g.board.neighbours(th)) { Piece u = g.unitAt(n); if (u != null && !u.gone && u.side != a.side) l.add(u); }
    if (l.isEmpty()) return;
    g.log("log.explosive", Msg.p(a), l.size());
    Hex from = g.attackFrom;
    for (Piece u : l) {
      if (g.phase == Game.Phase.OVER) return;
      g.attackFrom = a.hex;
      Combat.resolveOnUnit(g, u, 1, 0, a.side, false, false);
    }
    g.attackFrom = from;
  }
  /** breakline: SIDE (PF02 Breaking the Line): the side's unit attacking an enemy unit in a fortification. */
  static boolean breakLine(Game g, Piece a, Hex target) { return g.scenario.breakLine == a.side && !a.isLeader() && fortified(g, target); }
  /** reserveorder: SIDE (PF02 Garrison Reserve): the card now ordered lets the side order 4 or more units. */
  static boolean reserveOrder(Game g) {
    Card c = g.effective; Side s = g.active;
    if (g.scenario.reserveOrder != s || c == null || c.isTakeCommand()) return false;
    if (!c.section) return Orders.tacticLimit(g) >= 4;
    int n = 0; for (Flank f : Flank.values()) n += Orders.cap(g, f);
    return n >= 4;
  }
  /** The unit p may be the Garrison Reserve's extra order (an Infantry unit, not a Leader). */
  static boolean reserveUnit(Game g, Piece p) { return !p.isLeader() && p.arm() == Arm.INFANTRY && reserveOrder(g); }

  /** merge: SIDE... (PF02 Unit Consolidation): at the start of its turn, before its Command card, the side may join two
   *  of its adjacent units of the same type with 2 blocks or fewer each; one leaves the battlefield, the other takes its
   *  blocks (up to the type's strength) and may not battle that turn. As many joins as the player wants. */
  static boolean mergeStart(Game g) {
    if (!g.scenario.merge.contains(g.active) || MergeProc.pairs(g).isEmpty()) return false;
    g.push(new MergeProc());
    return true;
  }
  static final class MergeProc implements Game.Proc {
    int stage; Integer unit;
    static boolean small(Game g, Piece p) { return !p.gone && p.hex != null && p.side == g.active && !p.isLeader() && p.type != null && p.blocks <= 2 && !p.inSquare() && g.onField(p); }
    static List<Piece> partners(Game g, Piece p) {
      List<Piece> l = new ArrayList<>();
      if (!small(g, p)) return l;
      for (Hex n : g.board.neighbours(p.hex)) { Piece u = g.unitAt(n); if (u != null && u != p && small(g, u) && u.type == p.type) l.add(u); }
      return l;
    }
    static List<Piece> pairs(Game g) { List<Piece> l = new ArrayList<>(); for (Piece p : g.pieces) if (!partners(g, p).isEmpty()) l.add(p); return l; }
    @Override public Decision run(Game g) {
      if (stage == 0) {
        if (pairs(g).isEmpty()) return null;
        Decision d = g.dec(Kind.RESPOND, g.active, "prompt.merge", g.active);
        d.options.add("MERGE_YES"); d.options.add("MERGE_NO");
        for (Piece p : pairs(g)) d.pieces.add(p.id);
        return d;
      }
      if (stage == 1) {
        Decision d = g.dec(Kind.SELECT_PIECE, g.active, "prompt.mergeUnit", g.active);
        for (Piece p : pairs(g)) d.pieces.add(p.id);
        return d;
      }
      if (stage == 2) {
        Piece p = g.piece(unit);
        Decision d = g.dec(Kind.SELECT_HEX, g.active, "prompt.mergeInto", Msg.p(p));
        for (Piece u : partners(g, p)) d.hexes.add(u.hex);
        d.pieces.add(p.id);
        return d;
      }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (stage == 0) {
        if (a.type != Action.Type.RESPOND) return false;
        if ("MERGE_NO".equals(a.arg(0))) { stage = 3; return true; }
        if (!"MERGE_YES".equals(a.arg(0))) return false;
        stage = 1; return true;
      }
      if (stage == 1) {
        if (a.type != Action.Type.SELECT_PIECE) return false;
        Piece p = g.piece(a.intArg(0)); if (p == null || partners(g, p).isEmpty()) return false;
        unit = p.id; stage = 2; return true;
      }
      if (stage == 2) {
        if (a.type != Action.Type.SELECT_HEX) return false;
        Piece p = g.piece(unit); Hex h = Board.parse(a.arg(0)); Piece k = g.unitAt(h);
        if (k == null || !partners(g, p).contains(k)) return false;
        int total = p.blocks + k.blocks, now = Math.min(total, k.type.blocks);
        Hex from = p.hex;
        k.blocks = now; k.battled = true;
        p.blocks = 0; p.gone = true; p.hex = null;
        g.log("log.merge", Msg.p(p), Msg.p(k), now);
        g.refreshObjectives();
        stage = 0; unit = null; return true;
      }
      return false;
    }
    @Override public Game.Proc rebind(Game g) { MergeProc c = new MergeProc(); c.stage = stage; c.unit = unit; return c; }
  }

  /** citywin (NC03 Saragossa): "If by the 15th turn of the French player there are no French units inside the city, the
   *  Spanish player wins": checked as that turn ends. */
  static void cityWin(Game g) {
    Object[] c = g.scenario.cityWin;
    if (c == null || g.phase == Game.Phase.OVER) return;
    Side s = (Side) c[0]; int n = (Integer) c[1];
    if (g.active != s.other() || (g.turn + 1) / 2 != n) return;
    @SuppressWarnings("unchecked") List<Hex> hx = (List<Hex>) c[2];
    for (Hex h : hx) { Piece u = g.unitAt(h); if (u != null && u.side == s.other()) return; }
    g.winner = s; g.phase = Game.Phase.OVER; g.procs.clear(); g.endReason = "sudden-death";
    g.log("log.cityWin", s, s.other(), n);
    g.decision = g.dec(Decision.Kind.GAME_OVER, null, "prompt.wins", s);
  }
  static boolean turnEnd(Game g) {
    if (!g.option(Game.SCEN_1115) || g.catchUp) return false;   // a catch-up replays the turn's end only in part: not these events again
    cardArrivalDraws(g);
    int k = (g.turn + 1) / 2;
    for (int[] d : g.scenario.turnDraws) {
      if (d[0] != g.active.ordinal() || d[1] != k) continue;
      int c = 0; for (int i = 0; i < d[2] && g.cardsLeft(); i++) { g.hands.get(g.active).add(g.drawCard(g.active)); c++; }
      if (c > 0) g.log("log.turnDrawCards", g.active, c, k);
      if (d[3] > 0 && g.gmtDeck()) { for (int i = 0; i < d[3]; i++) g.drawTactician(g.active); g.log("log.turnDrawTactician", g.active, d[3], k); }
    }
    boolean any = false;
    for (int i = g.scenario.arrivals.size() - 1; i >= 0; i--) {
      Scenario.Arrival r = g.scenario.arrivals.get(i);
      if (r.endTurn > 0 && r.side == g.active && r.endTurn == k) { ArrivalProc p = new ArrivalProc(i); if (!any) p.thenNext = true; g.push(p); any = true; }
    }
    return any;
  }
  static final class ArrivalProc implements Game.Proc {
    final int idx; int next; boolean started, thenNext, thenPlay;
    /** The items still to set up (AC03 deferred units), or null for the whole group. */
    Set<Integer> only;
    /** The order the items are set up in (an item: a unit of the arrival's list, then its Leaders): the scenario's order,
     *  changed as the player picks another item to set up next (Mark, MD15 vs Richard, 1 Dec 2026, [t10.1.283]: "Need more
     *  flexibility on placing Prussian - so that player can choose which units go where in accordance with the special
     *  rules"). Empty until first used: the scenario's order. */
    final List<Integer> order = new ArrayList<>();
    int item(Game g, int pos) { if (order.isEmpty()) for (int k = 0; k < items(g); k++) order.add(k); return order.get(pos); }
    int cur(Game g) { return item(g, next); }
    int left(Game g) { int n = 0; for (int k = next; k < items(g); k++) if (only == null || only.contains(item(g, k))) n++; return n; }
    void skip(Game g) { if (only != null) while (next < items(g) && !only.contains(cur(g))) next++; }
    final List<Hex> placed = new ArrayList<>();
    ArrivalProc(int idx) { this.idx = idx; }
    Scenario.Arrival arr(Game g) { return g.scenario.arrivals.get(idx); }
    int items(Game g) { return arr(g).units.size() + arr(g).leaders().size(); }
    String leaderName(Game g) { return arr(g).leaders().get(cur(g) - arr(g).units.size()); }
    boolean leaderNext(Game g) { return cur(g) >= arr(g).units.size(); }
    /** The items the player may set up now, one of each kind (the first of its kind still to place), with how many of that
     *  kind are left: { item, count }. The one to be set up next comes first. */
    List<int[]> choices(Game g) {
      Scenario.Arrival r = arr(g); Map<String, int[]> m = new LinkedHashMap<>();
      for (int k = next; k < items(g); k++) {
        int it = item(g, k); if (only != null && !only.contains(it)) continue;
        String key = label(g, it);
        int[] e = m.get(key); if (e == null) m.put(key, new int[] { it, 1 }); else e[1]++;
      }
      return new ArrayList<>(m.values());
    }
    /** Brings item it forward to be set up next (true when it is one still to place). */
    boolean pick(Game g, int it) {
      for (int k = next; k < items(g); k++) if (item(g, k) == it && (only == null || only.contains(it))) { order.set(k, order.get(next)); order.set(next, it); return true; }
      return false;
    }
    /** An item's label: its unit's i18n key, or the Leader's name. */
    String label(Game g, int it) { Scenario.Arrival r = arr(g); return it >= r.units.size() ? r.leaders().get(it - r.units.size()) : "unit." + r.nation.name() + "." + r.units.get(it); }
    List<Hex> free(Game g) {
      Scenario.Arrival r = arr(g);
      if (leaderNext(g) && r.with != null) {   // GG07: Desaix with the Light Infantry unit
        for (Hex h : placed) { Piece u = g.unitAt(h); if (u != null && u.type.code.equals(r.with) && g.leaderAt(h) == null) return new ArrayList<>(Collections.singletonList(h)); }
      }
      List<Hex> l = free(g, r.hexes);
      if (r.adjacent && !placed.isEmpty() && !leaderNext(g)) {   // GG07: next to one already placed ("if not enough free hexes, the extra units are lost")
        List<Hex> nb = new ArrayList<>(); for (Hex h : l) for (Hex q : placed) if (g.board.adjacent(h, q)) { nb.add(h); break; }
        return nb;
      }
      if (l.isEmpty() && r.overflow) {   // MD15: the hexes next to the marked ones
        Set<Hex> near = new LinkedHashSet<>(); for (Hex h : r.hexes) for (Hex n : g.board.neighbours(h)) if (!r.hexes.contains(n)) near.add(n);
        l = free(g, new ArrayList<>(near));
      }
      return l;
    }
    List<Hex> free(Game g, List<Hex> zone) {
      Scenario.Arrival r = arr(g); List<Hex> l = new ArrayList<>();
      for (Hex h : zone) {
        if (!g.board.onBoard(h) || g.board.terrain(h) == Terrain.RIVER || g.board.terrain(h) == Terrain.RUGGED_HILL || g.scenario.closed.contains(h)) continue;
        Piece u = g.unitAt(h), ld = g.leaderAt(h);
        if (leaderNext(g)) { if ((u == null || u.side == r.side) && ld == null) l.add(h); }
        else if (u == null && (ld == null || ld.side == r.side)) l.add(h);
      }
      return l;
    }
    @Override public Decision run(Game g) {
      Scenario.Arrival r = arr(g);
      if (!started) { started = true; if (r.cards > 0) g.log("log.arrivalCards", r.side, r.cards); else if (r.endTurn > 0) g.log("log.arrivalTurn", r.side, r.endTurn); else if (r.turn > 0) g.log("log.arrivalTurn", r.side, r.turn); else if (r.trigger) g.log("log.arrivalNow", r.side); else g.log("log.arrival", r.side, r.at); if (r.ironWill > 0) { g.ironWill.put(r.side, g.ironWill(r.side) + r.ironWill); g.log("log.arrivalIronWill", r.side, r.ironWill); }
        if (r.drawTac > 0 && r.cards == 0 && on7(g) && g.gmtDeck()) { for (int k = 0; k < r.drawTac; k++) g.drawTactician(r.side); g.log("log.arrivalDraws", r.side, 0, r.drawTac); } }   // GG03: the Prussians' Tactician cards (SCEN_1123B)
      skip(g);
      while (next < items(g) && free(g).isEmpty()) {   // no room: lost (AC03: or it waits for the next turn)
        Object what = leaderNext(g) ? (Object) leaderName(g) : Msg.k("unit." + r.nation.name() + "." + r.units.get(cur(g)));
        if (r.defer && on7(g)) { g.marks.put("DEFER:" + idx + ":" + cur(g), 1); g.log("log.arrivalDeferred", r.side, what); }
        else g.log("log.arrivalLost", r.side, what);
        next++; skip(g);
      }
      if (next >= items(g)) { if (thenNext) { thenNext = false; g.nextTurn(); } if (thenPlay) { thenPlay = false; g.procs.remove(this); g.afterPlay(g.played); } return null; }
      Decision d = leaderNext(g) ? g.dec(Kind.SELECT_HEX, r.side, "prompt.arrivalLeader", r.side, leaderName(g))
          : g.dec(Kind.SELECT_HEX, r.side, "prompt.arrivalUnit", r.side, Msg.k("unit." + r.nation.name() + "." + r.units.get(cur(g))), left(g));
      d.hexes.addAll(free(g));
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (next >= items(g) || a.type != Action.Type.SELECT_HEX) return false;
      Hex h = Board.parse(a.arg(0));
      // SELECT_HEX|hex|ARRIVE:item: that item set up there (0.1.296); without it, the next in order (older logs)
      if (a.args.size() > 1 && a.arg(1).startsWith("ARRIVE:")) {
        int it; try { it = Integer.parseInt(a.arg(1).substring(7)); } catch (NumberFormatException e) { return false; }
        int was = cur(g); if (!pick(g, it)) return false;
        if (!free(g).contains(h)) { pick(g, was); return false; }
      }
      if (!free(g).contains(h)) return false;
      Scenario.Arrival r = arr(g);
      int id = 0; for (Piece p : g.pieces) id = Math.max(id, p.id);
      placed.add(h);
      Piece p = leaderNext(g) ? new Piece(id + 1, r.side, r.nation, null, leaderName(g), h)
          : new Piece(id + 1, r.side, r.nation, Types.type(r.nation, r.units.get(cur(g)), g.options()), null, h);
      if (!p.isLeader()) p.startBlocks = p.blocks;
      g.pieces.add(p); next++; skip(g);
      if (r.firstHex) g.marks.put("ARR:" + p.id, g.turn);   // MD15: the set-up hex is the first of its move this turn
      g.log("log.arrivalPlaced", Msg.p(p), h);
      g.refreshObjectives();
      return true;
    }
    @Override public Game.Proc rebind(Game g) { ArrivalProc c = new ArrivalProc(idx); c.next = next; c.started = started; c.thenNext = thenNext; c.thenPlay = thenPlay; c.placed.addAll(placed); c.order.addAll(order); c.only = only == null ? null : new TreeSet<>(only); return c; }
  }

  /** Arrivals set up by the player (MD15's Prussians and the like): what may be set up now, one of each kind, as
   *  { item, count left of that kind, label (a unit's i18n key, or the Leader's name) }; the next in order first. Empty
   *  when no arrival is being set up. The choice goes with the hex: SELECT_HEX|hex|ARRIVE:item. */
  public static List<Object[]> arrivalChoices(Game g) {
    List<Object[]> out = new ArrayList<>();
    if (g.procs.isEmpty() || !(g.procs.peek() instanceof ArrivalProc) || g.decision() == null || g.decision().kind != Kind.SELECT_HEX) return out;
    ArrivalProc p = (ArrivalProc) g.procs.peek();
    for (int[] c : p.choices(g)) out.add(new Object[] { c[0], c[1], p.label(g, c[0]) });
    return out;
  }
  /** The hexes the arrival's item could be set up on now (as the decision's hexes, had it been picked next). */
  public static List<Hex> arrivalHexes(Game g, int item) {
    if (g.procs.isEmpty() || !(g.procs.peek() instanceof ArrivalProc)) return Collections.emptyList();
    ArrivalProc p = (ArrivalProc) g.procs.peek(); int was = p.cur(g);
    if (!p.pick(g, item)) return Collections.emptyList();
    try { return p.free(g); } finally { p.pick(g, was); }
  }
  /** At the start of a turn: true (and the roll pushed) when the side on turn makes a reinforcement roll. */
  static boolean reinforceStart(Game g) {
    Scenario.Reinforce r = g.scenario.reinforce.get(g.active);
    if (r == null || r.hex == null || !g.option(Game.SCEN_1110)) return false;
    g.push(new ReinforceProc(r));
    return true;
  }
  /** The unit type code the dice give (the face with the most dice that the table lists for that many), or null. */
  static String reinforcement(Scenario.Reinforce r, List<Face> dice) {
    String best = null; int bestK = 0;
    for (Face f : Face.values()) {
      int k = 0; for (Face x : dice) if (x == f) k++;
      String c = r.table.get(f.name() + ":" + k);
      if (c != null && k > bestK) { best = c; bestK = k; }
    }
    return best;
  }
  static final class ReinforceProc implements Game.Proc {
    final Scenario.Reinforce r; boolean rolled;
    ReinforceProc(Scenario.Reinforce r) { this.r = r; }
    @Override public Decision run(Game g) {
      if (rolled) return null;
      Decision d = g.dec(Kind.RESPOND, r.side, "prompt.reinfRoll", r.side, r.dice, r.hex);
      d.options.add("REINF_ROLL"); d.hexes.add(r.hex);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (rolled || a.type != Action.Type.RESPOND || !"REINF_ROLL".equals(a.arg(0))) return false;
      rolled = true;
      List<Face> f = g.rollDice(r.dice);
      g.rolls.add(new Combat.Roll(r.side, Msg.of("roll.reinforce"), f, -1));
      String code = reinforcement(r, f);
      if (code == null) { g.log("log.reinfNone", r.side, Msg.dice(f)); return true; }
      UnitType t = Types.type(r.nation, code, g.options());
      Piece u = g.unitAt(r.hex), l = g.leaderAt(r.hex);
      if (u != null || (l != null && l.side != r.side)) { g.log("log.reinfBlocked", r.side, Msg.dice(f), Msg.k("unit." + r.nation.name() + "." + code), r.hex); return true; }
      int id = 0; for (Piece p : g.pieces) id = Math.max(id, p.id);
      Piece p = new Piece(id + 1, r.side, r.nation, t, null, r.hex); p.startBlocks = p.blocks;
      g.pieces.add(p);
      g.log("log.reinfPlaced", r.side, Msg.dice(f), Msg.p(p), r.hex);
      return true;
    }
  }

  // ------------------------------------------------------------------ Iconic Commander: pre-battle relocation

  /** Before the first turn: true (and the procedure pushed) when a side may relocate units. */
  static boolean redeploy(Game g) {
    for (Side s : Side.values()) {
      int n = g.redeployHexes(s);
      if (n <= 0) continue;
      g.push(new RedeployProc(s, n));
      return true;
    }
    return false;
  }

  // ------------------------------------------------------------------ GG06 Fleurus: the French balloon (SCEN_1114)

  /** A Scout has been played: true (and the view pushed) when the scenario's side may now see the enemy's hand. */
  static boolean balloon(Game g, Card c) {
    Side s = g.scenario.balloon;
    if (s == null || c == null || !c.isScout() || !g.option(Game.SCEN_1114) || g.hands.get(s.other()).isEmpty()) return false;
    g.push(new BalloonProc(s));
    return true;
  }
  /** The side is shown the enemy's hand (only it: a decision of its own); any card closes the view. Then the turn goes on. */
  static final class BalloonProc implements Game.Proc {
    final Side side; boolean seen, resumed;
    BalloonProc(Side side) { this.side = side; }
    @Override public Decision run(Game g) {
      if (!seen) {
        Decision d = g.dec(Kind.CHOOSE_CARD, side, "prompt.balloon", side, side.other());
        d.cards.addAll(g.hands.get(side.other()));
        return d;
      }
      if (!resumed) { resumed = true; Orders.begin(g); }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (seen || a.type != Action.Type.CHOOSE_CARD) return false;
      seen = true;
      g.log("log.balloon", side, side.other());
      return true;
    }
    @Override public Game.Proc rebind(Game g) { BalloonProc c = new BalloonProc(side); c.seen = seen; c.resumed = resumed; return c; }
  }

  // ------------------------------------------------------------------ BH04 Lützen: the French choose their Conscripts (SCEN_1114)

  /** Before the first turn: true (and the procedure pushed) when the scenario's option has a side choose Conscripts. */
  static boolean conscripts(Game g) {
    String[] c = g.scenario.conscriptChoice;
    if (c == null || !g.option(c[2])) return false;
    Side s = Side.valueOf(c[0]);
    if (ConscriptProc.choices(g, s).isEmpty()) return false;
    g.push(new ConscriptProc(s, Integer.parseInt(c[1])));
    return true;
  }
  static final class ConscriptProc implements Game.Proc {
    final Side side; int left;
    ConscriptProc(Side side, int left) { this.side = side; this.left = left; }
    static List<Piece> choices(Game g, Side s) {
      List<Piece> l = new ArrayList<>();
      for (Piece p : g.pieces) if (!p.gone && p.hex != null && p.side == s && !p.isLeader() && p.type.code.equals("LN") && !p.conscript) l.add(p);
      return l;
    }
    @Override public Decision run(Game g) {
      if (left <= 0 || choices(g, side).isEmpty()) { g.beginBattle(); return null; }
      Decision d = g.dec(Kind.SELECT_PIECE, side, "prompt.conscriptChoice", side, left);
      for (Piece p : choices(g, side)) d.pieces.add(p.id);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (left <= 0 || a.type != Action.Type.SELECT_PIECE) return false;
      Piece p = g.piece(a.intArg(0));
      if (p == null || !choices(g, side).contains(p)) return false;
      p.conscript = true; left--;
      g.log("log.conscriptChosen", side, Msg.p(p));
      return true;
    }
    @Override public Game.Proc rebind(Game g) { return new ConscriptProc(side, left); }
  }

  // ------------------------------------------------------------------ Archduke Charles or John (Iconic): Hungarian line infantry

  /** Before the first turn (and any relocation): true (and the procedure pushed) when an Austrian Iconic Commander's side
   *  chooses its three Hungarian line infantry units (Grand Battles rule book 2025, section 6). */
  static boolean hungarian(Game g) {
    for (Side s : Side.values()) if (g.iconic(s, "ARCHDUKE") && !HungarianProc.choices(g, s).isEmpty()) { g.push(new HungarianProc(s)); return true; }
    return false;
  }
  static final class HungarianProc implements Game.Proc {
    final Side side; int left = 3;
    HungarianProc(Side side) { this.side = side; }
    /** Austrian line infantry not yet Hungarian. */
    static List<Piece> choices(Game g, Side s) {
      List<Piece> l = new ArrayList<>();
      for (Piece p : g.pieces) if (!p.gone && p.hex != null && p.side == s && !p.isLeader() && p.nation == Nation.AUSTRIAN && p.type.code.equals("LN") && !p.hungarian) l.add(p);
      return l;
    }
    @Override public Decision run(Game g) {
      if (left <= 0 || choices(g, side).isEmpty()) { g.beginBattle(); return null; }
      Decision d = g.dec(Kind.SELECT_PIECE, side, "prompt.hungarian", side, left);
      for (Piece p : choices(g, side)) d.pieces.add(p.id);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (left <= 0 || a.type != Action.Type.SELECT_PIECE) return false;
      Piece p = g.piece(a.intArg(0));
      if (p == null || !choices(g, side).contains(p)) return false;
      p.hungarian = true; p.blocks = p.full(); left--;
      g.log("log.hungarian", side, Msg.p(p), p.blocks);
      return true;
    }
    @Override public Game.Proc rebind(Game g) { HungarianProc c = new HungarianProc(side); c.left = left; return c; }
  }

  static final class RedeployProc implements Game.Proc {
    final Side side; int left; Integer sel; boolean done;
    RedeployProc(Side side, int left) { this.side = side; this.left = left; }

    /** Empty hexes the unit may be relocated to with the hexes left (its own hex: choose another unit instead). */
    List<Hex> targets(Game g, Piece p) {
      List<Hex> l = new ArrayList<>();
      for (Hex h : g.board.allHexes()) {
        int d = Board.distance(p.hex, h);
        if (d < 1 || d > left || g.occupied(h) || g.impassable(h, p)) continue;
        l.add(h);
      }
      return l;
    }
    List<Piece> movable(Game g) {
      List<Piece> l = new ArrayList<>();
      for (Piece p : g.pieces) if (!p.gone && p.hex != null && p.side == side && !p.isLeader() && !targets(g, p).isEmpty()) l.add(p);
      return l;
    }
    @Override public Decision run(Game g) {
      if (!done && sel == null && (left <= 0 || movable(g).isEmpty())) done = true;
      if (done) { g.log("log.redeployDone", side); g.beginBattle(); return null; }
      if (sel == null) {
        Decision d = g.dec(Kind.SELECT_PIECE, side, "prompt.redeploy", side, left);
        for (Piece p : movable(g)) d.pieces.add(p.id);
        d.canDecline = true;
        return d;
      }
      Piece p = g.piece(sel);
      Decision d = g.dec(Kind.SELECT_HEX, side, "prompt.redeployHex", side, Msg.p(p), left);
      d.hexes.addAll(targets(g, p)); d.hexes.add(p.hex); d.pieces.add(p.id);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done) return false;
      if (sel == null) {
        if (a.type == Action.Type.DECLINE) { done = true; return true; }
        if (a.type != Action.Type.SELECT_PIECE) return false;
        Piece p = g.piece(a.intArg(0));
        if (p == null || !movable(g).contains(p)) return false;
        sel = p.id; return true;
      }
      if (a.type != Action.Type.SELECT_HEX) return false;
      Piece p = g.piece(sel); Hex h = Board.parse(a.arg(0));
      if (h.equals(p.hex)) { sel = null; return true; }   // another unit instead
      if (!targets(g, p).contains(h)) return false;
      int d = Board.distance(p.hex, h);
      Hex from = p.hex; p.hex = h; left -= d; sel = null;
      g.log("log.redeploy", side, Msg.p(p), from, h, d, left);
      return true;
    }
    @Override public Game.Proc rebind(Game g) { RedeployProc c = new RedeployProc(side, left); c.sel = sel; c.done = done; return c; }
  }

  // ------------------------------------------------------------------ time pressure: a banner for a Scout card

  /** End of turn: the Scout card that may take a banner instead of its second card (index), or -1. */
  static int scoutBanner(Game g) {
    Side s = g.active;
    if (!g.scenario.scoutBanner.contains(s)) return -1;
    if (g.banners(s) + 1 >= g.bannersNeeded(s) && !(g.option(Game.SCEN_1214) && g.scenario.scoutBannerFinal.contains(s) && !g.option(Game.VB_FORMAL))) return -1;   // never the winning banner (unless the scenario's own words allow it, SCEN_1214)
    if (g.epicCards != null) {
      for (int i = 0; i < g.epicCards.length; i++) {
        Card c = g.epicCards[i]; if (c == null || !c.isScout()) continue;
        boolean marched = false;
        for (Piece p : g.pieces) if (p.side == s && p.march && p.orderIdx == i) marched = true;
        if (!marched) return i;   // its stars were not used
      }
      return -1;
    }
    return g.played != null && g.played.isScout() ? 0 : -1;
  }

  /** A318, P407, P420 as written (scoutvb:, SCEN_1214): at the end of the turn, a Permanent Victory Banner for each Scout
   *  card the side played, the card played as printed and its cards drawn as usual; the winning banner too. */
  static void scoutVb(Game g) {
    Side s = g.active;
    if (!g.scenario.scoutVb.contains(s) || !g.option(Game.SCEN_1214)) return;
    int n = 0;
    if (g.epicCards != null) { for (Card c : g.epicCards) if (c != null && c.isScout()) n++; }
    else if (g.played != null && g.played.isScout()) n = 1;
    for (int i = 0; i < n && g.phase() != Game.Phase.OVER; i++) { g.log("log.scoutVb", s); g.gainBanner(s, Msg.of("why.scoutVb")); }
  }

  static final class ScoutBannerProc implements Game.Proc {
    final int idx; boolean done;
    ScoutBannerProc(int idx) { this.idx = idx; }
    @Override public Decision run(Game g) {
      if (done) return null;
      Decision d = g.dec(Kind.RESPOND, g.active, "prompt.scoutBanner", g.active);
      d.options.add("SCOUT_BANNER"); d.options.add("DRAW");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND || !("SCOUT_BANNER".equals(a.arg(0)) || "DRAW".equals(a.arg(0)))) return false;
      done = true;
      if ("SCOUT_BANNER".equals(a.arg(0))) {
        String holder = g.epicSeat != null && idx < g.epicSeat.length && g.epicSeat[idx] != null ? g.epicSeat[idx] : "CIC";
        g.starsUnused.remove(holder);   // the stars draw no Tactician card
        g.scoutOne = true;
        g.log("log.scoutBanner", g.active);
        g.gainBanner(g.active, Msg.of("why.scoutBanner"));
      }
      if (g.phase() != Game.Phase.OVER) g.endTurn();
      return true;
    }
    @Override public Game.Proc rebind(Game g) { ScoutBannerProc c = new ScoutBannerProc(idx); c.done = done; return c; }
  }

  // ------------------------------------------------------------------ S116 Vitoria: the first cards, chosen face down (SCEN_1113)

  /** Before the first turn: true (and the procedure pushed) when the scenario has both sides choose their first card. */
  static boolean firstCard(Game g) {
    if (g.scenario.firstCardExclude == null || !g.option(Game.SCEN_1113) || Epic.on(g)) return false;
    if (Solo.cdg(g)) { g.push(new Solo.FirstCardsProc()); return true; }   // the CDG playsheet's Vitoria note: by the Fate Die
    g.push(new FirstCardProc());
    return true;
  }
  /** The cards side s may choose: its hand less the excluded cards. */
  static List<Card> firstChoices(Game g, Side s) {
    List<Card> l = new ArrayList<>();
    for (Card c : g.hands.get(s)) if (!g.scenario.firstCardExclude.contains(c) && !l.contains(c)) l.add(c);
    return l;
  }
  /**
   * The printed number of units a card orders, for "the card that orders the lowest printed number of units moves
   * first" (S116). Section cards: their orders added over the sections; Assault: equal to command (the cards in the hand,
   * this one included). Tactic cards "are assumed to order the maximum number of allowable units": 4 for the cards that
   * order "4 or fewer" (Bayonet Charge, Bombard, Cavalry Charge, Fire and Hold, La Grande Manoeuvre); Force March: the
   * side's infantry units in its section with the most; Give Them the Cold Steel: the side's units adjacent to the enemy;
   * Take Command: the Leader and the units of 3 more hexes (4); Short Supply orders none (0).
   */
  static int printedOrders(Game g, Side s, Card c) {
    if (c.section) {
      int n = 0;
      for (Flank f : Flank.values()) { int k = c.orders(f); n += k < 0 ? g.hands.get(s).size() : k; }
      return n;
    }
    switch (c) {
      case FORCE_MARCH: {
        int best = 0;
        for (Flank f : Flank.values()) {
          int k = 0; for (Piece p : g.own(s)) if (!p.isLeader() && p.arm() == Arm.INFANTRY && g.board.flanks(p.hex, s).contains(f)) k++;
          best = Math.max(best, k);
        }
        return best;
      }
      case GIVE_THEM_COLD_STEEL: { int k = 0; for (Piece p : g.own(s)) if (!p.isLeader() && g.adjacentToEnemyUnit(p.hex, s)) k++; return k; }
      case SHORT_SUPPLY: return 0;
      case TAKE_COMMAND_ANY: case TAKE_COMMAND_LEFT: case TAKE_COMMAND_CENTER: case TAKE_COMMAND_RIGHT: return 4;
      default: return 4;
    }
  }
  /** Each side in turn (the scenario's first side first) sets a card aside face down; then both are revealed. The
   *  choice is a hidden one, like a discard from the hand: the log does not name the card until both have chosen, and
   *  only the choosing side is shown its hand. */
  static final class FirstCardProc implements Game.Proc {
    boolean revealed;
    Side next(Game g) {
      Side a = g.scenario.first != null ? g.scenario.first : Side.TOP;
      for (Side s : new Side[] { a, a.other() }) if (!g.firstCard.containsKey(s) && !declined.contains(s)) return s;
      return null;
    }
    final Set<Side> declined = EnumSet.noneOf(Side.class);
    @Override public Decision run(Game g) {
      if (revealed) return null;
      Side s = next(g);
      if (s != null) {
        List<Card> ch = firstChoices(g, s);
        if (ch.isEmpty() && canRedraw(g, s)) { redraw(g, s); return run(g); }
        if (ch.isEmpty()) { declined.add(s); g.log("log.firstCardNone", s); return run(g); }
        Decision d = g.dec(Kind.CHOOSE_CARD, s, "prompt.firstCard", s);
        d.cards.addAll(ch);
        return d;
      }
      reveal(g);
      return null;
    }
    /** The cards shown because none was allowed: out of the deck (face up with the discards) until the card is chosen. */
    final List<Card> aside = new ArrayList<>();
    static boolean canRedraw(Game g, Side s) { return g.option(Game.FIRST_REDRAW) && !g.hands.get(s).isEmpty() && g.deck.size() >= g.hands.get(s).size(); }
    /** No card of the hand is allowed (FIRST_REDRAW): it is shown to both players and as many cards drawn. */
    void redraw(Game g, Side s) {
      List<Card> hand = g.hands.get(s), old = new ArrayList<>(hand);
      g.log("log.firstCardRedraw", s, Msg.join(old)); g.shown();   // no undo past cards shown
      hand.clear(); aside.addAll(old); g.discard.addAll(old);
      for (int i = 0; i < old.size(); i++) hand.add(g.drawCard(s, old.size() - i));
    }
    /** The card is chosen: the cards shown are shuffled back into the deck. */
    void putBack(Game g) {
      if (aside.isEmpty()) return;
      List<Card> keep = new ArrayList<>(g.discard); for (Card c : aside) keep.remove(c);   // (a card discarded at the deal stays discarded)
      g.discard.clear(); g.discard.addAll(aside); aside.clear();
      g.reshuffleDiscards("log.firstCardBack"); g.discard.addAll(keep);
    }
    void reveal(Game g) {
      revealed = true; g.shown();   // both first cards shown: no undo past here
      Side a = g.scenario.first != null ? g.scenario.first : Side.TOP, mover = a;
      int best = Integer.MAX_VALUE;
      for (Side s : new Side[] { a, a.other() }) {
        Card c = g.firstCard.get(s);
        if (c == null) continue;
        int n = printedOrders(g, s, c);
        g.log("log.firstCardReveal", s, c, n);
        if (n < best) { best = n; mover = s; }   // a tie: the scenario's first side
      }
      g.active = mover;
      g.log("log.firstCardMover", mover);
      g.beginBattle();
    }
    @Override public boolean accept(Game g, Action a) {
      Side s = next(g);
      if (!revealed && s != null && a.type == Action.Type.DECLINE && g.hh != null && canRedraw(g, s)) {   // hidden hands: only the player knows it; the cards are shown, and checked
        g.hh.showHand(g.hands.get(s), "no card allowed for the first turn");
        if (!firstChoices(g, s).isEmpty()) return false;
        redraw(g, s); return true;
      }
      if (revealed || s == null || a.type != Action.Type.CHOOSE_CARD) return false;
      Card c; try { c = Card.valueOf(a.arg(0)); } catch (RuntimeException e) { return false; }
      if (!firstChoices(g, s).contains(c)) return false;
      g.firstCard.put(s, c);
      g.log("log.firstCardChosen", s);   // not named: the other side has still to choose
      putBack(g);
      return true;
    }
    @Override public Game.Proc rebind(Game g) { FirstCardProc c = new FirstCardProc(); c.revealed = revealed; c.declined.addAll(declined); c.aside.addAll(aside); return c; }
  }

  // ------------------------------------------------------------------ R204 Mohrungen: the Flanking Force (SCEN_1113)

  /** A card has been played (as it takes effect: a Counter-attack copying a Scout is a Scout): the marker moves on. */
  static void flankForce(Game g, Card c) {
    Scenario.FlankForce f = g.scenario.flankForce;
    if (f == null || c == null || f.everyTurn || !g.option(Game.SCEN_1113) || g.forcePos >= f.path.size() - 1) return;
    boolean moves = (c.isScout() && f.scout.contains(g.active)) || (c == Card.LEADERSHIP && f.leadership.contains(g.active));
    if (!moves) return;
    advance(g, f);
  }
  /** A317 (flankforce: ... everyturn, SCEN_1114): once in each of the side's movement phases, one hex on (not into a unit
   *  of either side when blocked). */
  static void flankForceTurn(Game g) {
    Scenario.FlankForce f = g.scenario.flankForce;
    if (f == null || !f.everyTurn || g.active != f.side || !g.option(Game.SCEN_1114) || g.forcePos >= f.path.size() - 1 || g.forceTurn == g.turn) return;
    g.forceTurn = g.turn;
    Hex n = f.path.get(g.forcePos + 1);
    if (f.blocked && g.unitAt(n) != null) { g.log("log.baggageBlocked", f.side, n); return; }
    advance(g, f);
  }
  static void advance(Game g, Scenario.FlankForce f) {
    g.forcePos++;
    Hex h = f.path.get(g.forcePos);
    if (g.forcePos < f.path.size() - 1) { g.log(f.everyTurn ? "log.baggageMoves" : "log.flankForceMoves", f.side, h, f.path.size() - 1 - g.forcePos); return; }
    g.log(f.everyTurn ? "log.baggageArrives" : "log.flankForceArrives", f.side, h, f.banners);
    g.bannerHex = h;
    try { for (int i = 0; i < f.banners && g.phase() != Game.Phase.OVER; i++) g.gainBanner(f.side, Msg.of(f.everyTurn ? "why.baggage" : "why.flankForce")); } finally { g.bannerHex = null; }
  }
  /** Where the Flanking Force marker stands, or null (none, or it has arrived and is removed). */
  static Hex flankForceHex(Game g) {
    Scenario.FlankForce f = g.scenario.flankForce;
    if (f == null || !g.option(f.everyTurn ? Game.SCEN_1114 : Game.SCEN_1113) || g.forcePos >= f.path.size() - 1) return null;
    return f.path.get(g.forcePos);
  }

  // ------------------------------------------------------------------ EPIC22 Wavre: the bridge barricade

  /** After ordering: an ordered enemy unit that starts its turn on the barricade may remove it instead of moving and
   *  battling (a Permanent Victory Banner; the defending side's banner for it is lost). Null when there is no choice. */
  static Game.Proc barricade(Game g) {
    Hex h = g.scenario.barricadeHex;
    if (h == null || g.barricadeDown || g.active == g.scenario.barricadeSide) return null;
    Piece u = g.unitAt(h);
    if (u == null || u.side != g.active || !u.ordered || u.moved > 0 || u.moveDone) return null;
    return new BarricadeProc(u.id);
  }
  static final class BarricadeProc implements Game.Proc {
    final int unit; boolean done;
    BarricadeProc(int unit) { this.unit = unit; }
    @Override public Decision run(Game g) {
      if (done) return null;
      Decision d = g.dec(Kind.RESPOND, g.active, "prompt.barricade", Msg.p(g.piece(unit)));
      d.options.add("BARRICADE"); d.options.add("BARRICADE_NO"); d.pieces.add(unit);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND || !("BARRICADE".equals(a.arg(0)) || "BARRICADE_NO".equals(a.arg(0)))) return false;
      done = true;
      if ("BARRICADE".equals(a.arg(0))) {
        Piece u = g.piece(unit); u.moveDone = true; u.noBattle = true;
        g.barricadeDown = true;
        g.log("log.barricadeRemoved", Msg.p(u));
        for (int i = 0; i < g.scenario.objectives.size(); i++) if (g.scenario.objectives.get(i).kind.equals("barricade")) {
          String k = i + ":" + g.scenario.barricadeSide.name();
          if (g.objHeld.remove(k) != null) g.log("log.losesObjective", g.scenario.barricadeSide, g.scenario.barricadeHex);
          g.objStart.remove(k);
        }
        g.gainBanner(g.active, Msg.of("why.barricade"));
      }
      return true;
    }
    @Override public Game.Proc rebind(Game g) { BarricadeProc c = new BarricadeProc(unit); c.done = done; return c; }
  }

  // ================================================================== SCEN_1116: the fourth pass (docs/scenario-rules-status.md)

  static boolean on(Game g) { return g.option(Game.SCEN_1116); }

  // ------------------------------------------------------------------ A319 Wagram: Macdonald's formation

  /** The formation's Leader on the battlefield, or null (no formation without him: Borg's answer, 2013). */
  static Piece formationLeader(Game g) {
    String[] f = g.scenario.formation;
    if (f == null || !on(g)) return null;
    for (Piece p : g.pieces) if (p.isLeader() && !p.gone && p.hex != null && p.side == Side.valueOf(f[0]) && p.name != null && p.name.equalsIgnoreCase(f[2])) return p;
    return null;
  }
  /** The hexes of these that a chain of adjacent hexes links to the Leader's hex (a unit on his hex too). */
  static Set<Hex> linked(Game g, Hex leader, Collection<Hex> units) {
    Set<Hex> in = new HashSet<>(); boolean grew = true;
    while (grew) {
      grew = false;
      for (Hex h : units) if (!in.contains(h)) {
        boolean near = h.equals(leader) || g.board.adjacent(h, leader);
        if (!near) for (Hex x : in) if (g.board.adjacent(h, x)) { near = true; break; }
        if (near) { in.add(h); grew = true; }
      }
    }
    return in;
  }
  /** The infantry units in the formation now: the tagged units, not in square, in contiguous hexes adjacent to the Leader. */
  static List<Piece> formationMembers(Game g) {
    Piece m = formationLeader(g); List<Piece> l = new ArrayList<>();
    if (m == null) return l;
    Map<Hex, Piece> c = new LinkedHashMap<>();
    for (Piece p : g.pieces) if (!p.gone && p.hex != null && !p.isLeader() && p.side == m.side && g.scenario.formation[1].equals(p.tag) && p.arm() == Arm.INFANTRY && !p.inSquare()) c.put(p.hex, p);
    for (Hex h : linked(g, m.hex, c.keySet())) l.add(c.get(h));
    return l;
  }
  /** After the orders (once a turn): when any unit of the formation (or Macdonald himself) is ordered, all its units are.
   *  Those the card ordered are marked 2: as many of the formation may battle. */
  static void formationOrders(Game g) {
    String[] f = g.scenario.formation;
    if (f == null || !on(g) || Side.valueOf(f[0]) != g.active) return;
    for (Piece p : g.pieces) if (p.form != 0) return;
    List<Piece> mem = formationMembers(g);
    Piece m = formationLeader(g);
    if (mem.isEmpty() || m == null) return;
    int direct = 0; for (Piece p : mem) if (p.ordered) direct++;
    if (direct == 0 && !m.ordered) return;
    for (Piece p : mem) { p.form = p.ordered ? 2 : 1; p.ordered = true; }
    g.log("log.formationOrdered", g.active, mem.size(), direct);
  }
  /** A formation unit may battle while fewer of the formation have battled than the card ordered of it. */
  static boolean formationMayBattle(Game g, Piece p) {
    int cap = 0, used = 0;
    for (Piece q : g.pieces) if (q.side == p.side) { if (q.form == 2) cap++; if (q.form > 0 && q.battled && q != p) used++; }
    return used < cap;
  }
  /** Moves that keep the moving unit (or Macdonald) in the formation: none may be ordered to break away. */
  static void keepFormation(Game g, Piece p, Map<Hex, Integer> res) {
    Piece m = formationLeader(g);
    if (m == null || (p.form == 0 && p != m)) return;
    if (p == m) { boolean any = false; for (Piece q : g.pieces) if (q.form > 0) any = true; if (!any) return; }   // not this turn's formation
    List<Hex> others = new ArrayList<>();
    for (Piece q : g.pieces) if (q != p && q.form > 0 && !q.gone && q.hex != null && !q.inSquare()) others.add(q.hex);
    Piece rider = p.isLeader() ? null : g.riderOf(p);
    for (Iterator<Hex> it = res.keySet().iterator(); it.hasNext();) {
      Hex h = it.next();
      if (g.offBoard(h)) { it.remove(); continue; }
      if (p == m) {   // Macdonald alone: on or next to a unit of the formation
        boolean ok = false; for (Hex x : others) if (x.equals(h) || g.board.adjacent(x, h)) ok = true;
        if (!ok) it.remove();
        continue;
      }
      Hex lh = rider == m ? h : m.hex;
      List<Hex> all = new ArrayList<>(others); all.add(h);
      if (!linked(g, lh, all).contains(h)) it.remove();
    }
  }

  // ------------------------------------------------------------------ BH09 Schöngrabern: the banner held from the start

  /** A "fewer" objective: its side holds it (from the start) while, at the start of the enemy's turn, the enemy occupies
   *  fewer of its hexes than it needs; checked then only. */
  static void fewerCheck(Game g, int i, Scenario.Objective o) {
    String key = i + ":" + o.side.name();
    boolean met = g.occupiedBy(o.side.other(), o.hexes) >= o.need;
    if (met && g.objHeld.remove(key) != null) { g.objStart.remove(key); g.log("log.losesObjective", o.side, o.hexes.get(0)); }
    else if (!met && !g.objHeld.containsKey(key)) { g.objHeld.put(key, o.worth(o.side)); g.log("log.holdsObjective", o.side, o.hexes.get(0), g.banners(o.side), g.scenario.banners); }
  }

  // ------------------------------------------------------------------ MD08 Gebora: afraid Spanish cavalry

  /** Before an attack on an enemy unit by a cavalry unit of the scenario's nations: a die; on a flag the unit flees the
   *  battlefield (no banner) and does not attack. True when it fled. */
  static boolean afraid(Game g, Piece att, Hex target) {
    Set<Nation> ns = g.scenario.afraid.get(att.side);
    if (ns == null || !on(g) || att.arm() != Arm.CAVALRY || !ns.contains(att.nation)) return false;
    Piece t = g.unitAt(target);
    if (t == null || t.side == att.side) return false;
    List<Face> f = g.rollDice(1);
    g.rolls.add(new Combat.Roll(att.side, Msg.of("roll.afraid"), f, -1));
    if (f.get(0) != Face.FLAG) { g.log("log.afraidHolds", Msg.p(att), Msg.dice(f)); return false; }
    g.log("log.afraidFlees", Msg.p(att), Msg.dice(f));
    att.battled = true; att.noBanner = true;
    g.eliminate(att, null, "fled");
    return true;
  }

  // ------------------------------------------------------------------ KB01 Quatre Bras: reinforcements on a trigger

  /** After an action: when a unit first comes within the scenario's rows of the enemy's edge, both sides' trigger groups
   *  set up at once (the British first). True when they were pushed. */
  static boolean reachTrigger(Game g) {
    entryCriteria(g);   // TC01, MB04: reinforcement criteria, checked after every action (SCEN_1118)
    int[] t = g.scenario.reachTrigger;
    if ((t[0] == 0 && t[1] == 0) || !on(g) || g.marks.containsKey("REACH") || g.phase == Game.Phase.OVER || g.phase == Game.Phase.END || !g.procs.isEmpty() || g.turn == 0) return false;
    boolean hit = false;
    for (Piece p : g.pieces) {
      if (p.gone || p.hex == null || p.isLeader()) continue;
      int n = t[p.side.ordinal()];
      if (n > 0 && Math.abs(p.hex.r - g.board.baselineRow(p.side.other())) < n) { hit = true; break; }
    }
    if (!hit) return false;
    g.marks.put("REACH", g.turn);
    g.log("log.reachTrigger");
    List<Integer> l = new ArrayList<>();
    for (Side s : Side.values()) for (int i = 0; i < g.scenario.arrivals.size(); i++) { Scenario.Arrival r = g.scenario.arrivals.get(i); if (r.trigger && r.side == s) l.add(i); }
    if (l.isEmpty()) return false;
    if (g.phase == Game.Phase.CARD) g.cardDecisionPending = true;
    for (int k = l.size() - 1; k >= 0; k--) g.push(new ArrivalProc(l.get(k)));
    return true;
  }

  // ------------------------------------------------------------------ EA02 Castricum: artillery range, dunes

  /** The range a unit fires to (EA02: artillery at most the scenario's range). */
  static int range(Game g, Piece p) {
    int r = p.type.range;
    if (g.scenario.artRange > 0 && p.arm() == Arm.ARTILLERY && on(g)) r = Math.min(r, g.scenario.artRange);
    String v = srValue(p, "range"); if (v != null) r = Integer.parseInt(v);
    if (dismounted(g, p)) r = 2;   // AC02 (SCEN_1123B)   // MM10: the rifle-armed Highlanders (SCEN_1117)
    return r;
  }
  /** EA02: terrain that does not stop this arm (the dunes do not stop infantry). */
  static boolean noStop(Game g, Hex h, Piece p) {
    if (p.isLeader() || g.scenario.noStop.isEmpty() || !on(g)) return false;
    Set<Arm> a = g.scenario.noStop.get(g.board.terrain(h));
    return a != null && a.contains(p.arm());
  }

  // ------------------------------------------------------------------ BH01 Caldiero: fog

  static boolean fog(Game g) { return g.scenario.fogFrom > 0 && on(g) && !g.marks.containsKey("FOG_LIFTED"); }
  /** End of a turn: from the scenario's turn on, the player rolls a die; a flag lifts the fog. */
  static void fogRoll(Game g) {
    if (!fog(g) || g.turn < g.scenario.fogFrom || g.catchUp) return;
    List<Face> f = g.rollDice(1);
    g.rolls.add(new Combat.Roll(g.active, Msg.of("roll.fog"), f, -1));
    if (f.get(0) == Face.FLAG) { g.marks.put("FOG_LIFTED", g.turn); g.log("log.fogLifts", g.active, Msg.dice(f)); }
    else g.log("log.fogStays", g.active, Msg.dice(f));
  }

  // ------------------------------------------------------------------ BH03 Landshut: a Scout for a banner, once per section

  static boolean scoutSection(Game g, Card c) {
    Side s = g.scenario.scoutSection;
    if (s == null || s != g.active || c == null || !c.isScout() || !on(g) || Epic.on(g) || g.marks.containsKey("SCOUTSEC:" + c.name())) return false;
    g.push(new ScoutSectionProc(c));
    return true;
  }
  /** The side plays its Scout for 1 banner instead of its printed effects (no orders, the normal draw, no Tactician card),
   *  or plays it as normal. */
  static final class ScoutSectionProc implements Game.Proc {
    final Card card; boolean done, resumed;
    ScoutSectionProc(Card card) { this.card = card; }
    @Override public Decision run(Game g) {
      if (!done) {
        Decision d = g.dec(Kind.RESPOND, g.active, "prompt.scoutSection", g.active, card);
        d.options.add("SCOUT_SECTION_BANNER"); d.options.add("SCOUT_SECTION_PLAY");
        return d;
      }
      if (!resumed) { resumed = true; Orders.begin(g); }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND || !("SCOUT_SECTION_BANNER".equals(a.arg(0)) || "SCOUT_SECTION_PLAY".equals(a.arg(0)))) return false;
      done = true;
      if ("SCOUT_SECTION_BANNER".equals(a.arg(0))) {
        resumed = true;
        g.marks.put("SCOUTSEC:" + card.name(), g.turn); g.marks.put("NOPRINTED:" + g.turn, 1);
        g.scoutOne = true;
        g.log("log.scoutSection", g.active, card);
        g.gainBanner(g.active, Msg.of("why.scoutSection"));
        if (g.phase() != Game.Phase.OVER) g.endTurn();
      }
      return true;
    }
    @Override public Game.Proc rebind(Game g) { ScoutSectionProc c = new ScoutSectionProc(card); c.done = done; c.resumed = resumed; return c; }
  }

  // ------------------------------------------------------------------ BH04 Lützen: Blücher's slow start

  static boolean slowStart(Game g) {
    Side s = g.scenario.slowStart;
    if (s == null || !on(g) || g.marks.containsKey("SLOWSTART")) return false;
    g.marks.put("SLOWSTART", 1);
    if (g.hands.get(s.other()).isEmpty()) return false;
    g.push(new SlowStartProc(s));
    return true;
  }
  /** The side sees the enemy's opening hand and picks any of it, one card at a time (Done ends); the picks are discarded
   *  and as many cards drawn in their place, unseen. */
  static final class SlowStartProc implements Game.Proc {
    final Side side; final List<Card> picked = new ArrayList<>(); boolean done, finished;
    SlowStartProc(Side side) { this.side = side; }
    @Override public Decision run(Game g) {
      List<Card> hand = g.hands.get(side.other());
      List<Card> left = new ArrayList<>(hand);
      if (Solo.cdg(g)) for (Card c : picked) left.remove(c);   // CDG: the picks stay on their slots until the end
      if (!done && g.hh != null) g.hh.showHand(left, "the opening hand is shown (slow start)");   // hidden hands: "the French player is shown" it
      if (!done && !left.isEmpty()) {
        Decision d = g.dec(Kind.CHOOSE_CARD, side, "prompt.slowStart", side, side.other(), picked.size());
        d.cards.addAll(left); d.canDecline = true;
        return d;
      }
      if (finished) return null;
      done = finished = true;
      List<Card> p = new ArrayList<>(picked); picked.clear();
      if (Solo.cdg(g)) { for (Card c : p) g.solo.replace(g, side.other(), c); }   // CDG: each card's slot takes the new card
      else { g.discard.addAll(p); for (int i = 0; i < p.size(); i++) g.drawTo(hand); }
      g.log("log.slowStart", side, side.other(), p.size());
      g.beginBattle();
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done) return false;
      if (a.type == Action.Type.DECLINE) { done = true; return true; }
      if (a.type != Action.Type.CHOOSE_CARD) return false;
      Card c; try { c = Card.valueOf(a.arg(0)); } catch (RuntimeException e) { return false; }
      if (Solo.cdg(g)) { if (Collections.frequency(g.hands.get(side.other()), c) <= Collections.frequency(picked, c)) return false; }   // CDG: the card stays on its slot until the end
      else if (!g.hands.get(side.other()).remove(c)) return false;
      picked.add(c);
      return true;
    }
    @Override public Game.Proc rebind(Game g) { SlowStartProc c = new SlowStartProc(side); c.picked.addAll(picked); c.done = done; c.finished = finished; return c; }
  }

  // ------------------------------------------------------------------ BH02 Dürenstein: Paper Strength chosen

  static boolean paperChoice(Game g) {
    Side s = g.scenario.paperSide;
    if (s == null || !on(g) || g.marks.containsKey("PAPER")) return false;
    g.marks.put("PAPER", 1);
    g.push(new PaperChoiceProc(s));
    return true;
  }
  /** The side chooses a unit of each listed code in turn, for Paper Strength (its missing block). */
  static final class PaperChoiceProc implements Game.Proc {
    final Side side; int step; boolean ended;
    PaperChoiceProc(Side side) { this.side = side; }
    List<Piece> candidates(Game g) {
      List<Piece> l = new ArrayList<>(); String code = g.scenario.paperCodes.get(step);
      for (Piece p : g.pieces) if (p.side == side && Community.upgradable(g, p, code)) l.add(p);
      return l;
    }
    @Override public Decision run(Game g) {
      while (step < g.scenario.paperCodes.size()) {
        List<Piece> c = candidates(g);
        if (!c.isEmpty()) {
          Decision d = g.dec(Kind.SELECT_PIECE, side, "prompt.paperChoice", side, Msg.k("unit." + Nation.RUSSIAN.name() + "." + g.scenario.paperCodes.get(step)), g.scenario.paperCodes.size() - step);
          for (Piece p : c) d.pieces.add(p.id);
          return d;
        }
        step++;
      }
      if (!ended) { ended = true; g.log("log.paper.done", side); g.beginBattle(); }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (step >= g.scenario.paperCodes.size() || a.type != Action.Type.SELECT_PIECE) return false;
      Piece p = g.piece(a.intArg(0));
      if (p == null || !candidates(g).contains(p)) return false;
      Community.upgrade(g, p); step++;
      return true;
    }
    @Override public Game.Proc rebind(Game g) { PaperChoiceProc c = new PaperChoiceProc(side); c.step = step; c.ended = ended; return c; }
  }

  // ------------------------------------------------------------------ FG01 Alentejo: the Spanish Scout's Short Supply

  static List<Piece> supplyTargets(Game g, Side s) {
    List<Piece> l = new ArrayList<>(); boolean upd = g.updatedFace("SHORT_SUPPLY");
    for (Piece p : g.pieces) {
      if (!g.onField(p) || p.isLeader() || p.side == s || Game.isGarrison(p) || p.inSquare() || g.scenario.scoutSupplyExcept.contains(p.hex)) continue;
      if (Orders.shortSupplyHexes(g, p).isEmpty() || g.shortSupplyBarred(s, p)) continue;
      if (upd && g.leaderAt(p.hex) != null && g.leaderAt(p.hex).side == p.side) continue;
      l.add(p);
    }
    return l;
  }
  static boolean scoutSupply(Game g, Card c) {
    Side s = g.scenario.scoutSupply;
    if (s == null || s != g.active || c == null || !c.isScout() || !on(g) || Epic.on(g) || supplyTargets(g, s).isEmpty()) return false;
    g.push(new ScoutSupplyProc());
    return true;
  }
  /** First: Short Supply or not; then the enemy unit; then (its owner) the hex on its baseline. Then the Scout as normal,
   *  with one card drawn at the end of the turn instead of two. */
  static final class ScoutSupplyProc implements Game.Proc {
    int stage; Integer sel; boolean resumed;
    @Override public Decision run(Game g) {
      if (stage == 0) {
        Decision d = g.dec(Kind.RESPOND, g.active, "prompt.scoutSupply", g.active);
        d.options.add("SUPPLY_YES"); d.options.add("SUPPLY_NO");
        return d;
      }
      if (stage == 1) {
        Decision d = g.dec(Kind.SELECT_PIECE, g.active, "prompt.shortSupply", g.active);
        for (Piece p : supplyTargets(g, g.active)) d.pieces.add(p.id);
        if (!d.pieces.isEmpty()) return d;
        stage = 3;
      }
      if (stage == 2) {
        Piece p = g.piece(sel);
        Decision d = g.dec(Kind.SELECT_HEX, p.side, "prompt.shortSupplyHex", p.side, Msg.p(p), p.hex);
        d.hexes.addAll(Orders.shortSupplyHexes(g, p));
        return d;
      }
      if (!resumed) { resumed = true; Orders.begin(g); }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (stage == 0) {
        if (a.type != Action.Type.RESPOND || !("SUPPLY_YES".equals(a.arg(0)) || "SUPPLY_NO".equals(a.arg(0)))) return false;
        stage = "SUPPLY_YES".equals(a.arg(0)) ? 1 : 3;
        return true;
      }
      if (stage == 1) {
        if (a.type != Action.Type.SELECT_PIECE) return false;
        Piece p = g.piece(a.intArg(0));
        if (p == null || !supplyTargets(g, g.active).contains(p)) return false;
        sel = p.id; stage = 2; return true;
      }
      if (stage == 2) {
        if (a.type != Action.Type.SELECT_HEX) return false;
        Piece p = g.piece(sel); Hex h = Board.parse(a.arg(0));
        if (!Orders.shortSupplyHexes(g, p).contains(h)) return false;
        Piece l = g.leaderAt(p.hex);
        p.hex = h; if (l != null && l.side == p.side) l.hex = h;
        p.shortSupplied = true;
        g.log("log.shortSupplied", Msg.p(p), h);
        g.log("log.scoutSupply", g.active);
        g.scoutOne = true;
        g.refreshObjectives();
        stage = 3; return true;
      }
      return false;
    }
    @Override public Game.Proc rebind(Game g) { ScoutSupplyProc c = new ScoutSupplyProc(); c.stage = stage; c.sel = sel; c.resumed = resumed; return c; }
  }

  // ================================================================== SCEN_1117: the fifth pass (docs/scenario-rules-status.md)
  // Unit rules come as flags on the scenario's (since SCEN_1117) unit lines, kept in Piece.sr: rounddown, nosquare, nomove,
  // outfree, hatable, rangedplus, guardart, ignorecav, noexitbanner, range=N, stay=HEX+HEX.

  static boolean on5(Game g) { return g.option(Game.SCEN_1117); }
  static boolean sr(Piece p, String f) { return p != null && p.sr.contains(f); }
  /** A flag with a value (range=3), or null. */
  static String srValue(Piece p, String key) { if (p == null) return null; for (String f : p.sr) if (f.startsWith(key + "=")) return f.substring(key.length() + 1); return null; }

  /** A unit's own dice beyond its type's (rangedplus: Saxon Light Infantry +1 ranged; guardart: +1 in melee). */
  static int unitDie(Piece a, boolean melee) {
    int n = 0;
    if (!melee && sr(a, "rangedplus")) n++;
    if (melee && sr(a, "guardart")) n++;
    return n;
  }
  /** Flags a unit may ignore beyond the rest (guardart: 2, as Guard Foot Artillery; ignorecav: 1 more against cavalry). */
  static int extraIgnore(Game g, Piece u, Hex from) {
    int n = 0;
    if (sr(u, "guardart")) n += 2;
    if (sr(u, "ignorecav") && from != null) { Piece a = g.unitAt(from); if (a != null && a.arm() == Arm.CAVALRY) n++; }
    return n;
  }
  /** The artillery table a unit fires with (hatable: the Horse Artillery table, PM01's Spanish guns). */
  static UnitType artTable(Piece a) {
    if (sr(a, "hatable")) try { return Types.type(a.nation, "HA"); } catch (RuntimeException e) { return a.type; }
    return a.type;
  }
  /** A unit's battle dice reduced further for this target hex (firereduce: LC02 The Point redoubt, infantry fire). */
  static int extraReduction(Game g, Piece a, Hex ah, Hex th, boolean melee) {
    if (!on5(g) || g.scenario.fireReduce.isEmpty()) return 0;
    int n = 0;
    for (Object[] f : g.scenario.fireReduce) {
      if (!th.equals(f[0]) || (f[1] != null && f[1] != a.arm()) || (melee && !(Boolean) f[3])) continue;
      if ((Boolean) f[4] && !Combat.fwFront(g, th, ah)) continue;   // only through the works
      n += (Integer) f[2];
    }
    return n;
  }
  /** Moves a unit may make given its own rules (stay=: only within those hexes; nomove: none). Called with reachable's result. */
  static void limitMoves(Game g, Piece p, Map<Hex, Integer> res) {
    String st = srValue(p, "stay");
    if (st == null) return;
    Set<Hex> zone = new HashSet<>(); for (String x : st.split("\\+")) zone.add(Board.parse(x));
    boolean exit = sr(p, "noexitbanner");   // PM02: the gun may still leave the battlefield, for no banner
    res.keySet().removeIf(h -> g.offBoard(h) ? !exit : !zone.contains(h));
  }

  // ------------------------------------------------------------------ PS04 Austerlitz: thin ice (advanced rule)

  static boolean thinIce(Game g) { return g.scenario.thinIce != null && on5(g) && g.option(g.scenario.thinIce); }
  /** End of each player turn: every unit still on a frozen lake loses a block (no Leader casualty check). */
  static void thinIceEnd(Game g) {
    if (!thinIce(g) || g.catchUp) return;
    for (Piece p : new ArrayList<>(g.pieces)) {
      if (p.gone || p.hex == null || p.isLeader() || g.board.tile(p.hex) != Terrain.FROZEN_LAKE || g.phase == Game.Phase.OVER) continue;
      g.log("log.thinIce", Msg.p(p));
      iceLoss(g, p);
    }
  }
  /** A retreat step: leaving a frozen lake hex it only passed through costs a block (taken when the action ends). */
  static void iceStep(Game g, Piece u, Hex from, Hex start) {
    if (!thinIce(g) || from == null || from.equals(start) || g.board.tile(from) != Terrain.FROZEN_LAKE) return;
    g.marks.merge("ICE:" + u.id, 1, Integer::sum);
  }
  /** After an action: the blocks lost crossing thin ice in retreats. */
  static void iceAfter(Game g) {
    if (!thinIce(g)) return;
    for (String k : new ArrayList<>(g.marks.keySet())) {
      if (!k.startsWith("ICE:") || !g.procs.isEmpty()) continue;
      int n = g.marks.remove(k); Piece p = g.piece(Integer.parseInt(k.substring(4)));
      for (int i = 0; i < n && p != null && !p.gone && g.phase != Game.Phase.OVER; i++) { g.log("log.thinIceRetreat", Msg.p(p)); iceLoss(g, p); }
    }
  }
  static void iceLoss(Game g, Piece p) {
    Combat.applyHits(g, p, 1, p.side.other());
    if (p.blocks <= 0 && !p.gone) g.eliminate(p, p.side.other(), "eliminated");
  }

  // ------------------------------------------------------------------ KB02 Évora: a banner for the first block of a unit

  /** A unit of the scenario's side's enemy has lost blocks: its first block lost gives a banner (the last, its elimination, another). */
  static void firstBlock(Game g, Piece u, int lost, Side by) {
    Side s = g.scenario.firstBlock;
    if (s == null || by != s || lost <= 0 || !on5(g) || u.isLeader() || u.noBanner || g.marks.containsKey("FIRSTBLOCK:" + u.id) || g.phase == Game.Phase.OVER) return;
    g.marks.put("FIRSTBLOCK:" + u.id, 1);
    g.gainBanner(s, Msg.of("why.firstBlock", Msg.p(u)));   // (eliminated at once: its elimination gives the last block's banner too)
  }

  // ------------------------------------------------------------------ ML01 the Pyramids: the French square moves

  /** squaremove: SIDE: an ordered unit of the side in square may move 1 hex. */
  static boolean squareMoves(Game g, Piece p) { return g.scenario.squareMove == p.side && on5(g) && p.inSquare(); }

  // ------------------------------------------------------------------ PS05 Austerlitz (Centre): the opening card

  /** After the deal: the side's hand holds the named card (and the rest at random), with the scenario option. */
  static void openingCard(Game g) {
    openingCards(g);   // TC01: the fixed opening cards, the Hungarian option (SCEN_1118)
    Object[] o = g.scenario.openingCard;
    if (o == null || !on5(g) || !g.option((String) o[2])) return;
    Side s = (Side) o[0]; Card c = (Card) o[1]; List<Card> h = g.hands.get(s);
    if (h.contains(c) || !g.deck.contains(c) || h.isEmpty()) { g.log("log.openingCard", s, c); return; }
    Card back = h.remove(g.rand(h.size())); g.deck.add(back);
    g.deck.remove(c); h.add(c);
    g.log("log.openingCard", s, c);
  }

  // ------------------------------------------------------------------ MB02 Césanne: one Tactician card exchanged

  /** End of a turn (before the draws): a Tactician card that mentions cavalry or artillery may be exchanged for a fresh draw. */
  static boolean tacExchange(Game g) {
    if (g.scenario.tacExchange.isEmpty() || !on5(g) || !g.gmtDeck() || g.catchUp || g.privateTac() || g.marks.containsKey("TACX:" + g.turn)) return false;
    g.marks.put("TACX:" + g.turn, 1);   // once a turn (and endTurn comes back here)
    List<Tactician> h = g.tacHands.get(g.active);
    for (Tactician t : h) if (g.scenario.tacExchange.contains(t)) { g.push(new TacExchangeProc()); return true; }
    return false;
  }
  /** In the end of turn, after any reshuffle and before the draws: the chosen card to the discards and a fresh one drawn. */
  static void tacExchangeDraw(Game g) {
    Integer k = g.marks.remove("TACXCARD");
    if (k == null) return;
    Tactician t = Tactician.values()[k];
    if (!g.removeTac(g.active, t, null)) return;
    g.tacDiscard.add(t);
    g.drawTactician(g.active);
    g.log("log.tacExchange", g.active, t);
  }
  static final class TacExchangeProc implements Game.Proc {
    boolean done;
    @Override public Decision run(Game g) {
      if (done) return null;
      Decision d = g.dec(Kind.RESPOND, g.active, "prompt.tacExchange", g.active);
      Set<Tactician> seen = new LinkedHashSet<>();
      for (Tactician t : g.tacHands.get(g.active)) if (g.scenario.tacExchange.contains(t)) seen.add(t);
      for (Tactician t : seen) d.options.add("TACX:" + t.name());
      d.options.add("TACX_NO");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND) return false;
      String o = a.arg(0);
      if ("TACX_NO".equals(o)) { done = true; g.endTurn(); return true; }
      if (o == null || !o.startsWith("TACX:")) return false;
      Tactician t; try { t = Tactician.valueOf(o.substring(5)); } catch (RuntimeException e) { return false; }
      if (!g.scenario.tacExchange.contains(t) || !g.tacHands.get(g.active).contains(t)) return false;
      done = true;
      g.marks.put("TACXCARD", t.ordinal());   // exchanged after any reshuffle, before the draws
      g.endTurn();
      return true;
    }
    @Override public Game.Proc rebind(Game g) { TacExchangeProc c = new TacExchangeProc(); c.done = done; return c; }
  }

  // ------------------------------------------------------------------ ML01 the Pyramids: losses in the desert (optional)

  /** Before the battle, for each side whose option is chosen: as many dice as Command cards in hand; each Infantry,
   *  Cavalry or Artillery symbol costs a unit of that arm one block, the side choosing which (never its last block). */
  static boolean desert(Game g) {
    if (g.scenario.desert.isEmpty() || !on5(g)) return false;
    for (Map.Entry<Side, String> e : g.scenario.desert.entrySet()) {
      if (!g.option(e.getValue()) || g.marks.containsKey("DESERT:" + e.getKey())) continue;
      g.marks.put("DESERT:" + e.getKey(), 1);
      Side s = e.getKey();
      List<Face> f = g.rollDice(g.hands.get(s).size());
      g.rolls.add(new Combat.Roll(s, Msg.of("roll.desert"), f, -1));
      g.log("log.desert", s, Msg.dice(f));
      List<Arm> arms = new ArrayList<>();
      for (Face x : f) { if (x == Face.INFANTRY) arms.add(Arm.INFANTRY); else if (x == Face.CAVALRY) arms.add(Arm.CAVALRY); else if (x == Face.ARTILLERY) arms.add(Arm.ARTILLERY); }
      if (arms.isEmpty()) continue;
      g.push(new DesertProc(s, arms));
      return true;
    }
    return false;
  }
  static final class DesertProc implements Game.Proc {
    final Side side; final List<Arm> arms; boolean ended;
    DesertProc(Side side, List<Arm> arms) { this.side = side; this.arms = new ArrayList<>(arms); }
    List<Piece> choices(Game g, Arm a) {
      List<Piece> l = new ArrayList<>();
      for (Piece p : g.pieces) if (!p.gone && p.hex != null && p.side == side && !p.isLeader() && p.arm() == a && p.blocks > 1) l.add(p);
      return l;
    }
    @Override public Decision run(Game g) {
      while (!arms.isEmpty() && choices(g, arms.get(0)).isEmpty()) { g.log("log.desertNone", side, Msg.k("face." + arms.get(0).name())); arms.remove(0); }
      if (!arms.isEmpty()) {
        Decision d = g.dec(Kind.SELECT_PIECE, side, "prompt.desert", side, Msg.k("face." + arms.get(0).name()), arms.size());
        for (Piece p : choices(g, arms.get(0))) d.pieces.add(p.id);
        return d;
      }
      if (!ended) { ended = true; g.beginBattle(); }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (arms.isEmpty() || a.type != Action.Type.SELECT_PIECE) return false;
      Piece p = g.piece(a.intArg(0));
      if (p == null || !choices(g, arms.get(0)).contains(p)) return false;
      if (p.startBlocks < 0) p.startBlocks = p.blocks;   // its strength before the march: a loss like a battle loss
      p.blocks--; arms.remove(0);
      g.log("log.desertLoss", Msg.p(p), p.blocks);
      return true;
    }
    @Override public Game.Proc rebind(Game g) { DesertProc c = new DesertProc(side, arms); c.ended = ended; return c; }
  }

  // ------------------------------------------------------------------ WO02 Crossing the Douro: the raft bridge

  /** The raft bridge as a target for this unit (an artillery unit of the scenario's side, the hex empty, in range and
   *  sight), or null. */
  static Hex raftHex(Game g, Piece p) {
    Object[] r = g.scenario.raft;
    if (r == null || !on5(g) || p.isLeader() || p.side != r[1] || p.arm() != Arm.ARTILLERY || g.marks.containsKey("RAFT_DOWN")) return null;
    Hex h = (Hex) r[0];
    if (g.unitAt(h) != null || g.leaderAt(h) != null) return null;
    int d = Board.distance(p.hex, h);
    if (d < 2 || d > range(g, p) || !Combat.los(g, p.hex, h, false)) return null;
    return Combat.diceVs(g, p, p.hex, h, false, true) > 0 ? h : null;
  }
  /** Artillery fire on the raft bridge: its sabres are counted; at the scenario's number it is destroyed (a banner; the
   *  hex becomes the river). True when this was the attack. */
  static boolean raftFire(Game g, Piece a, Hex target) {
    Object[] r = g.scenario.raft;
    if (r == null || !on5(g) || !target.equals(r[0]) || g.unitAt(target) != null) return false;
    a.battled = true;
    int n = Combat.diceVs(g, a, a.hex, target, false, true);
    List<Face> f = g.rollDice(n);
    g.rolls.add(new Combat.Roll(a.side, Msg.of("roll.raft"), f, -1));
    int s = 0; for (Face x : f) if (x == Face.SABRE) s++;
    int total = g.marks.merge("RAFT", s, Integer::sum), need = (Integer) r[2];
    g.log("log.raftFire", Msg.p(a), Msg.dice(f), Math.min(total, need), need);
    if (total >= need) {
      g.marks.put("RAFT_DOWN", g.turn);
      g.board.setTerrain(target, (Terrain) r[3]);
      g.log("log.raftDown", a.side);
      g.gainBanner(a.side, Msg.of("why.raft"));
    }
    return true;
  }

  // ------------------------------------------------------------------ E606 Austerlitz (Soult Attacks South)

  /** firstroll: before the first turn each side rolls the dice; the most of the face moves first (a tie: the scenario's
   *  tie side). Once. */
  static void firstRoll(Game g) {
    openingTacticians(g);   // TC01: First Strike from the Tactician deck (SCEN_1118)
    Object[] r = g.scenario.firstRoll;
    if (r == null || !on5(g) || g.marks.containsKey("FIRSTROLL") || (Epic.on(g) && !on7(g))) return;   // MD23: in an Epic battle too (SCEN_1123B)
    g.marks.put("FIRSTROLL", 1);
    int[] n = new int[2];
    for (int k = 0; k < 20 && (k == 0 || r[2] == null && n[0] == n[1]); k++) {   // tie=AGAIN: roll again until one side has more
      n = new int[2];
      for (Side s : Side.values()) {
        List<Face> f = g.rollDice((Integer) r[0]);
        g.rolls.add(new Combat.Roll(s, Msg.of("roll.firstRoll"), f, -1));
        for (Face x : f) if (x == r[1]) n[s.ordinal()]++;
        g.log("log.firstRoll", s, Msg.dice(f), n[s.ordinal()]);
      }
    }
    Side m = n[0] > n[1] ? Side.values()[0] : n[1] > n[0] ? Side.values()[1] : r[2] != null ? (Side) r[2] : Side.TOP;
    g.active = m;
    g.log("log.firstRollMover", m);
  }
  /** noretreat: SIDE: the side's units do not retreat: each flag they cannot ignore costs a block where they stand. */
  static boolean noRetreat(Game g, Piece u) { return g.scenario.noRetreat == u.side && on5(g) || u.sr.contains("stand"); }   // stand: NC03 the Spanish foot artillery
  /** E606 (retreatnearest:, SCEN_1123): the French retreat toward the nearer baseline, whoever's it is ("regardless of
   *  nationality"); on the middle row, toward their own. The side whose rear the unit at h retreats to. */
  static Side retreatSide(Game g, Piece u, Hex h) {
    if (g.scenario.retreatNearest != u.side) return u.side;
    int own = Math.abs(h.r - g.board.baselineRow(u.side)), other = Math.abs(h.r - g.board.baselineRow(u.side.other()));
    return other < own ? u.side.other() : u.side;
  }
  /** ... and a lone Leader of the side who must retreat takes a casualty check and stays (Borg, 12 Sep 2016). True when
   *  he is dealt with here (no retreat). One check: a Leader who has just survived his own check stays. */
  static boolean leaderStays(Game g, Piece l, Side enemy) {
    if (!noRetreat(g, l)) return false;
    Combat.Roll last = g.rolls.isEmpty() ? null : g.rolls.get(g.rolls.size() - 1);
    boolean checked = last != null && last.targetId == l.id && last.title != null && "roll.leaderCheck".equals(last.title.key);
    if (!checked) {
      List<Face> f = g.rollDice(1);
      Combat.Roll r = new Combat.Roll(enemy, Msg.of("roll.leaderCheck", Msg.p(l)), f, l.id); g.rolls.add(r);
      if (f.get(0) == Face.SABRE) { g.log("log.leaderHit", Msg.p(l), Msg.dice(f)); g.eliminate(l, enemy, "casualty"); return true; }
      g.log("log.leaderSurvives", Msg.p(l), Msg.dice(f));
    }
    g.log("log.leaderStays", Msg.p(l));
    return true;
  }

  // ------------------------------------------------------------------ BH10 Katzbach, BH05 Lützen, MM11 Jemappes

  /** artminus: artillery battles at one die less except in melee (BH10). infnofire: infantry may not fire at range (BH10). */
  static int artMinus(Game g, Piece a, boolean melee) { return !melee && a.arm() == Arm.ARTILLERY && g.scenario.artMinus && on5(g) ? 1 : 0; }
  static boolean noInfantryFire(Game g, Piece a) { return g.scenario.infNoFire && on5(g) && a.arm() == Arm.INFANTRY; }
  /** redraw: CARD (BH10): a drawn card of these is discarded and replaced (the deal too). True: discard this one. */
  static boolean redrawn(Game g, Card c) {
    if (g.scenario.redraw.isEmpty() || !g.scenario.redraw.contains(c) || !on5(g)) return false;
    g.log("log.redraw", c);
    return true;
  }
  /** meleebonusnear: SIDE CODE (BH05): those Line Infantry get their melee die against infantry only with or next to a
   *  friendly Leader. */
  static boolean meleeBonusLost(Game g, Piece a) {
    String[] m = g.scenario.meleeBonusNear;
    if (m == null || !on5(g) || a.side != Side.valueOf(m[0]) || a.type == null || !a.type.code.equals(m[1])) return false;
    for (Piece l : g.pieces) if (l.isLeader() && !l.gone && l.hex != null && l.side == a.side && (l.hex.equals(a.hex) || g.board.adjacent(l.hex, a.hex))) return false;
    return true;
  }

  /** tacmove: SIDE opt=OPTION (MM11, optional): at the end of its turn the side may discard a Tactician card to move one
   *  unit one hex (no battle). */
  static boolean tacMove(Game g) {
    Object[] t = g.scenario.tacMove;
    if (t == null || !on5(g) || !g.option((String) t[1]) || g.active != t[0] || !g.gmtDeck() || g.catchUp || g.privateTac() || g.tacHands.get(g.active).isEmpty() || g.marks.containsKey("TACMOVE:" + g.turn)) return false;
    g.marks.put("TACMOVE:" + g.turn, 1);
    if (TacMoveProc.units(g).isEmpty()) return false;
    g.push(new TacMoveProc());
    return true;
  }
  static final class TacMoveProc implements Game.Proc {
    int stage; Integer unit;
    static List<Piece> units(Game g) {
      List<Piece> l = new ArrayList<>();
      for (Piece p : g.pieces) if (!p.gone && p.hex != null && p.side == g.active && !p.isLeader() && !p.inSquare() && !hexes(g, p).isEmpty()) l.add(p);
      return l;
    }
    static List<Hex> hexes(Game g, Piece p) {
      List<Hex> l = new ArrayList<>();
      for (Hex h : g.board.neighbours(p.hex)) if (g.unitAt(h) == null && g.leaderAt(h) == null && !g.impassable(h, p)) l.add(h);
      return l;
    }
    @Override public Decision run(Game g) {
      if (stage == 0) {
        Decision d = g.dec(Kind.RESPOND, g.active, "prompt.tacMove", g.active);
        for (Tactician t : new LinkedHashSet<>(g.tacHands.get(g.active))) d.options.add("TACM:" + t.name());
        d.options.add("TACM_NO");
        return d;
      }
      if (stage == 1) {
        Decision d = g.dec(Kind.SELECT_PIECE, g.active, "prompt.tacMoveUnit", g.active);
        for (Piece p : units(g)) d.pieces.add(p.id);
        return d;
      }
      if (stage == 2) {
        Piece p = g.piece(unit);
        Decision d = g.dec(Kind.SELECT_HEX, g.active, "prompt.tacMoveHex", Msg.p(p));
        d.hexes.addAll(hexes(g, p)); d.pieces.add(p.id);
        return d;
      }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (stage == 0) {
        if (a.type != Action.Type.RESPOND) return false;
        if ("TACM_NO".equals(a.arg(0))) { stage = 3; g.endTurn(); return true; }
        if (a.arg(0) == null || !a.arg(0).startsWith("TACM:")) return false;
        Tactician t; try { t = Tactician.valueOf(a.arg(0).substring(5)); } catch (RuntimeException e) { return false; }
        if (!g.removeTac(g.active, t, null)) return false;
        g.tacDiscard.add(t); g.log("log.tacMoveCard", g.active, t);
        stage = 1; return true;
      }
      if (stage == 1) {
        if (a.type != Action.Type.SELECT_PIECE) return false;
        Piece p = g.piece(a.intArg(0)); if (p == null || !units(g).contains(p)) return false;
        unit = p.id; stage = 2; return true;
      }
      if (stage == 2) {
        if (a.type != Action.Type.SELECT_HEX) return false;
        Piece p = g.piece(unit); Hex h = Board.parse(a.arg(0));
        if (!hexes(g, p).contains(h)) return false;
        Hex from = p.hex; Piece l = g.leaderAt(from);
        p.hex = h; if (l != null && l.side == p.side) l.hex = h;
        g.log("log.tacMove", Msg.p(p), from, h);
        g.refreshObjectives();
        stage = 3; g.endTurn(); return true;
      }
      return false;
    }
    @Override public Game.Proc rebind(Game g) { TacMoveProc c = new TacMoveProc(); c.stage = stage; c.unit = unit; return c; }
  }

  // ================================================================== SCEN_1118: the sixth pass (docs/scenario-rules-status.md)

  static boolean on6(Game g) { return g.option(Game.SCEN_1118); }

  // ------------------------------------------------------------------ TC01 Raszyn: each commander leads his own contingent

  /** Does Leader l lead unit u (his flag, Leadership, Take Command, Tactician cards)? commandby: the leaders named lead
   *  only the units of the tag (TC01: Polentz and the Saxons), the side's other leaders only its untagged units. */
  static boolean commands(Game g, Piece l, Piece u) {
    String[] c = g.scenario.commandBy;
    if (c == null || l == null || u == null || !l.isLeader() || u.isLeader() || l.side != u.side || !on6(g)) return true;
    boolean tagged = Arrays.asList(c[1].split("\\+")).contains(l.name);
    return tagged == c[0].equals(u.tag);
  }

  // ------------------------------------------------------------------ TC01 Raszyn: off their own baseline after a melee

  /** A unit of the scenario's side that a melee result drives back on its own baseline with hexes still to go: it may
   *  leave the battlefield instead (no banner, no return). True when the choice is pushed. */
  static boolean withdraw(Game g, Piece u, int left, boolean melee, Side by, boolean checked) { return withdraw(g, u, left, melee, by, checked, checked); }
  /** rollChecked: his Leader has made his check for this combat roll (Combat.ONE_LEADER_CHECK). */
  static boolean withdraw(Game g, Piece u, int left, boolean melee, Side by, boolean checked, boolean rollChecked) {
    if (g.scenario.withdrawAny && on7(g) && g.scenario.withdraw == u.side && left > 0 && !u.gone && u.hex != null && !u.inSquare() && edge(g, u.hex)) { g.push(new WithdrawProc(u.id, left, by, checked, rollChecked)); return true; }   // GG05: off any edge (SCEN_1123B)
    if (g.scenario.withdraw != u.side || !melee || left <= 0 || u.gone || u.hex == null || u.inSquare() || !on6(g) || u.hex.r != g.board.baselineRow(u.side)) return false;
    g.push(new WithdrawProc(u.id, left, by, checked, rollChecked));
    return true;
  }
  static final class WithdrawProc implements Game.Proc {
    final int uid, loss; final Side by; final boolean checked, rollChecked; boolean done;
    WithdrawProc(int uid, int loss, Side by, boolean checked) { this(uid, loss, by, checked, checked); }
    WithdrawProc(int uid, int loss, Side by, boolean checked, boolean rollChecked) { this.uid = uid; this.loss = loss; this.by = by; this.checked = checked; this.rollChecked = rollChecked; }
    @Override public Decision run(Game g) {
      Piece u = g.piece(uid);
      if (done || u.gone) return null;
      Decision d = g.dec(Kind.RESPOND, u.side, "prompt.withdraw", Msg.p(u), loss);
      d.options.add("WITHDRAW"); d.options.add("STAND"); d.pieces.add(u.id); d.hexes.add(u.hex);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      Piece u = g.piece(uid);
      if (done || a.type != Action.Type.RESPOND || !("WITHDRAW".equals(a.arg(0)) || "STAND".equals(a.arg(0)))) return false;
      done = true;
      if ("WITHDRAW".equals(a.arg(0))) {
        Piece l = Tactics.rider(g, u);
        if (l != null && l.detachOrdered && g.option(Game.ANSWERS_1112)) { g.log("log.withdrawsWithout", Msg.p(l), Msg.p(u)); l = null; }   // ordered on his own (Q143): he stays
        g.log("log.withdraws", Msg.p(u), u.hex);
        u.gone = true; u.exited = true; u.hex = null; u.squareSlot = 0;
        if (l != null) { l.gone = true; l.exited = true; l.hex = null; g.log("log.withdrawsWith", Msg.p(l), Msg.p(u)); }
        g.refreshObjectives();
        return true;
      }
      int n = Math.min(loss, u.blocks); Hex hex = u.hex;
      boolean had = g.leaderAt(hex) != null && g.leaderAt(hex).side == u.side;
      g.log("log.withdrawStands", Msg.p(u), n);
      Combat.applyHits(g, u, n, by);
      if (u.blocks == 0) {
        g.eliminate(u, by, "eliminated");
        if (g.phase != Game.Phase.OVER && had) Combat.leaderLeft(g, u, hex, by, rollChecked);
      } else if (had && n > 0 && !checked) Combat.leaderCheckSoon(g, u, hex, by, false);
      return true;
    }
    @Override public Game.Proc rebind(Game g) { WithdrawProc c = new WithdrawProc(uid, loss, by, checked, rollChecked); c.done = done; return c; }
  }

  // ------------------------------------------------------------------ TC01, MB04: reinforcements that enter when ordered

  /** 1 when the piece came onto the battlefield this turn as an order of the card: the entry hex was the first of its
   *  move (an attached Leader that came with a unit rides with it: 0). */
  static int entryUsed(Game g, Piece p) { return p.ordered && (entered(g, p) || arrivedOnMarked(g, p)) ? 1 : 0; }
  /** MD15 (arrival: ... firsthex): the piece set up on a marked hex this turn, which counts as the first hex of its move
   *  (Mark, 30 Nov 2026: "as the scenario says": a unit moves one hex less after it). */
  static boolean arrivedOnMarked(Game g, Piece p) { Integer v = g.marks.get("ARR:" + p.id); return v != null && v == g.turn && g.option(Game.ARR_FIRSTHEX); }
  static boolean entered(Game g, Piece p) { Integer v = g.marks.get("ENT:" + p.id); return v != null && v == g.turn && !g.scenario.entries.isEmpty(); }
  /** The entry hexes of a line: its hexes, or the side's baseline (in a section). */
  static List<Hex> entryHexes(Game g, Scenario.Entry e) {
    if (!e.hexes.isEmpty()) return e.hexes;
    List<Hex> l = new ArrayList<>(); int row = g.board.baselineRow(e.side);
    for (Hex h : g.board.allHexes()) if (h.r == row && (e.baseline.equals("ALL") || g.board.flanks(h, e.side).contains(Flank.valueOf(e.baseline)))) l.add(h);
    return l;
  }
  /** Banners gained in all, less noObj's objective banners (MB04: "Don't include the French objective"). */
  static int bannersGiven(Game g, Side noObj) { int n = 0; for (Side s : Side.values()) n += s == noObj ? g.banners.get(s) : g.banners(s); return n; }
  /** Whether entry line i is open to the side on turn now. */
  static boolean entryOpen(Game g, int i) {
    Scenario.Entry e = g.scenario.entries.get(i);
    if (e.side != g.active || (e.turn > 0 && (g.turn + 1) / 2 < e.turn)) return false;
    if (e.card != null && !(on7(g) && g.effective != null && ("TAKE_COMMAND".equals(e.card) ? g.effective.isTakeCommand() : g.effective.name().equals(e.card)))) return false;   // GB10 (SCEN_1123B)
    if ("centre".equals(e.mode) && g.marks.containsKey("FLANKTRY")) return false;   // MB04: the flanking manoeuvre tried
    if ("flank".equals(e.mode) && !g.marks.containsKey("FLANKON")) return false;
    return (e.banners <= 0 && e.across == null) || g.marks.containsKey("ENTRYOK:" + i);
  }
  /** After every action: a banner or area criterion met is met for the rest of the battle (MB04 "*"), logged once. The
   *  area one counts on the line's side's own turns ("On any French turn, where the Austrian side has one or more units
   *  on the French side of the Souffel"). */
  static void entryCriteria(Game g) {
    if (g.scenario.entries.isEmpty() || !on6(g) || g.turn == 0 || g.phase == Game.Phase.OVER) return;
    for (int i = 0; i < g.scenario.entries.size(); i++) {
      Scenario.Entry e = g.scenario.entries.get(i); String k = "ENTRYOK:" + i;
      if ((e.banners <= 0 && e.across == null) || g.marks.containsKey(k)) continue;
      if (e.banners > 0 && bannersGiven(g, e.noObj) < e.banners) continue;
      if (e.across != null) {
        if (g.active != e.side) continue;
        boolean any = false;
        for (Hex h : g.scenario.areas.getOrDefault(e.across, Collections.emptyList())) { Piece u = g.unitAt(h); if (u != null && u.side != e.side) any = true; }
        if (!any) continue;
      }
      g.marks.put(k, 1);
      g.log("log.entryOpens", e.side, e.group);
    }
  }
  static boolean canEnter(Game g, Piece p, Hex h) {
    if (!g.board.onBoard(h) || g.impassable(h, p) || g.unitAt(h) != null || g.leaderAt(h) != null) return false;
    p.hex = h;
    try { return g.baseAllowance(p) >= 1 && Orders.canAdd(g, p); } finally { p.hex = null; }
  }
  /** The pieces that may enter now, each with the hexes it may enter on (a Leader also on a unit that entered this turn). */
  static Map<Integer, List<Hex>> entryChoices(Game g) {
    Map<Integer, List<Hex>> m = new LinkedHashMap<>();
    for (int i = 0; i < g.scenario.entries.size(); i++) {
      Scenario.Entry e = g.scenario.entries.get(i);
      boolean any = false; for (Piece p : g.pieces) if (!p.gone && p.hex == null && ("entry:" + e.group).equals(p.reserve)) any = true;
      if (!any || !entryOpen(g, i)) continue;
      List<Hex> zone = entryHexes(g, e);
      for (Piece p : g.pieces) {
        if (p.gone || p.hex != null || !("entry:" + e.group).equals(p.reserve)) continue;
        List<Hex> l = m.computeIfAbsent(p.id, x -> new ArrayList<>());
        for (Hex h : zone) if (!l.contains(h) && canEnter(g, p, h)) l.add(h);
        if (p.isLeader()) for (Piece u : g.own(e.side)) if (!u.isLeader() && entered(g, u) && g.leaderAt(u.hex) == null && !l.contains(u.hex)) l.add(u.hex);
      }
    }
    m.values().removeIf(List::isEmpty);
    return m;
  }
  /** Orders phase (section, troop-type and La Grande Manoeuvre cards, Take Command): true (and the choice pushed) when
   *  the side on turn may bring reinforcements on first. Asked once a turn. */
  static boolean entryOffer(Game g) {
    if (g.scenario.entries.isEmpty() || !on6(g) || g.catchUp) return false;
    boolean byCard = false; for (Scenario.Entry e : g.scenario.entries) if (e.card != null) byCard = true;
    if (g.epicIdx >= 0 && !(byCard && on7(g))) return false;   // GB10: a card's entry in an Epic turn, asked for each card (SCEN_1123B)
    entryCriteria(g);
    if (byCard && on7(g)) { int at = g.turn * 4 + g.epicIdx + 1; Integer k = g.marks.get("ENTRYASK7"); if (k != null && k == at) return false; g.marks.put("ENTRYASK7", at); }
    else { Integer k = g.marks.get("ENTRYASK"); if (k != null && k == g.turn) return false; g.marks.put("ENTRYASK", g.turn); }
    if (entryChoices(g).isEmpty()) return false;
    g.push(new EntryProc());
    return true;
  }
  /** A piece onto its entry hex, ordered by the card (a Leader onto a unit's hex rides with it, unordered). */
  static void enter(Game g, Piece p, Hex h) {
    Piece host = p.isLeader() ? g.unitAt(h) : null; String reserve = p.reserve;
    g.marks.put("ENTG:" + p.reserve.substring(6), 1);   // the group has begun to enter (MB04: no flanking manoeuvre now)
    p.hex = h; p.reserve = null; g.marks.put("ENT:" + p.id, g.turn);
    if (host != null) { g.log("log.entersWith", Msg.p(p), Msg.p(host), h); g.refreshObjectives(); return; }
    p.ordered = true;
    if (g.effective != null && g.effective.isTakeCommand()) Orders.tcOrdered(g, p);
    p.moved = 1;
    if (!p.isLeader()) {
      if (g.stopsAt(h, p)) p.moveDone = true;   // terrain that stops movement: it stops on its entry hex
      if (on7(g)) for (Scenario.Entry e : g.scenario.entries) if (e.noMove && ("entry:" + e.group).equals(reserve)) p.moveDone = true;   // GB10: placing it is its move (SCEN_1123B)
      Terrain t = g.board.terrain(h);
      if ((t == Terrain.FOREST && !p.type.is(Trait.LIGHT_INF)) || t == Terrain.TOWN || t == Terrain.CHURCH) p.noBattle = true;
      if (!g.battleAllowedAfterMove(p)) p.noBattle = true;
    }
    g.log("log.enters", Msg.p(p), h);
    g.refreshObjectives();
  }
  /** After the entries: the card's other orders, as Orders.begin gives them. */
  static void afterEntry(Game g) {
    boolean any = false; for (Piece p : g.own(g.active)) if (p.ordered && entered(g, p)) any = true;
    Card c = g.effective;
    if (Orders.orderable(g).isEmpty()) { if (any) Orders.finishOrders(g); else g.noOrdersPossible(); return; }
    if (c.isTakeCommand()) { Orders.orderDecision(g, null); return; }
    if (c.section) { Orders.orderOrAuto(g, null); return; }
    if (Orders.typeLimitedFallback(g)) g.markFallback(g.effective);
    Orders.orderOrAuto(g, Orders.typeLimitedFallback(g) ? Msg.of("note.noTroopType") : null);
  }
  static final class EntryProc implements Game.Proc {
    Integer chosen; boolean stop, done;
    @Override public Decision run(Game g) {
      if (done) return null;
      Map<Integer, List<Hex>> ch = stop ? Collections.emptyMap() : entryChoices(g);
      if (chosen != null && ch.containsKey(chosen)) {
        Decision d = g.dec(Kind.SELECT_HEX, g.active, "prompt.entryHex", g.active, Msg.p(g.piece(chosen)));
        d.hexes.addAll(ch.get(chosen)); d.pieces.add(chosen);
        return d;
      }
      chosen = null;
      if (ch.isEmpty()) { done = true; afterEntry(g); return null; }
      int waiting = 0; for (Piece p : g.pieces) if (!p.gone && p.hex == null && p.reserve != null && p.reserve.startsWith("entry:") && p.side == g.active) waiting++;
      Decision d = g.dec(Kind.RESPOND, g.active, "prompt.entry", g.active, g.effective, waiting);
      Set<String> kinds = new HashSet<>();
      for (Map.Entry<Integer, List<Hex>> e : ch.entrySet()) {
        Piece p = g.piece(e.getKey());
        if (kinds.add(p.isLeader() ? "L:" + p.name : p.nation + ":" + p.type.code + ":" + p.reserve)) d.options.add("ENTER:" + p.id);
        for (Hex h : e.getValue()) if (!d.hexes.contains(h)) d.hexes.add(h);
      }
      d.options.add("ENTRY_DONE");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || stop) return false;
      if (chosen == null) {
        if (a.type != Action.Type.RESPOND || a.arg(0) == null) return false;
        if (a.arg(0).equals("ENTRY_DONE")) { stop = true; return true; }
        if (!a.arg(0).startsWith("ENTER:")) return false;
        int id = Integer.parseInt(a.arg(0).substring(6));
        if (!entryChoices(g).containsKey(id)) return false;
        chosen = id; return true;
      }
      if (a.type != Action.Type.SELECT_HEX) return false;
      Hex h = Board.parse(a.arg(0));
      List<Hex> l = entryChoices(g).get(chosen);
      if (l == null || !l.contains(h)) return false;
      enter(g, g.piece(chosen), h); chosen = null;
      return true;
    }
    @Override public Game.Proc rebind(Game g) { EntryProc c = new EntryProc(); c.chosen = chosen; c.stop = stop; c.done = done; return c; }
  }

  // ------------------------------------------------------------------ MB04 La Souffel: Prince Adam's flanking manoeuvre

  /** Start of the side's turn, before its card: true (and the roll offered) while the whole group waits and the
   *  manoeuvre is not yet under way. */
  static boolean flankingStart(Game g) {
    Object[] f = g.scenario.flanking;
    if (f == null || !on6(g) || f[0] != g.active || g.marks.containsKey("FLANKON") || g.catchUp) return false;
    if (g.marks.containsKey("ENTG:" + f[1])) return false;   // part of it has entered
    int n = 0; for (Piece p : g.pieces) if (("entry:" + f[1]).equals(p.reserve) && !p.gone && p.hex == null) n++;
    if (n == 0) return false;
    g.push(new FlankingProc());
    return true;
  }
  static final class FlankingProc implements Game.Proc {
    boolean done;
    @Override public Decision run(Game g) {
      if (done) return null;
      Object[] f = g.scenario.flanking;
      Decision d = g.dec(Kind.RESPOND, (Side) f[0], g.marks.containsKey("FLANKTRY") ? "prompt.flankingAgain" : "prompt.flanking", f[0], f[1], f[2]);
      d.options.add("FLANK_ROLL"); d.options.add("FLANK_NO");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND || !("FLANK_ROLL".equals(a.arg(0)) || "FLANK_NO".equals(a.arg(0)))) return false;
      done = true;
      if ("FLANK_NO".equals(a.arg(0))) return true;
      Object[] f = g.scenario.flanking; Side s = (Side) f[0];
      g.marks.put("FLANKTRY", 1);
      List<Face> roll = g.rollDice((Integer) f[2]);
      g.rolls.add(new Combat.Roll(s, Msg.of("roll.flanking"), roll, -1));
      boolean ok = roll.contains((Face) f[3]);
      if (ok) g.marks.put("FLANKON", 1);
      g.log(ok ? "log.flankingOn" : "log.flankingNot", s, f[1], Msg.dice(roll));
      return true;
    }
    @Override public Game.Proc rebind(Game g) { FlankingProc c = new FlankingProc(); c.done = done; return c; }
  }
  /** MB04 the Kolbenbach: a cavalry unit that began its turn on a stream hex that breaks a charge may still charge out. */
  static boolean chargeOut(Game g, Piece a, Hex ah) {
    Scenario.WaterRule w = ah == null ? null : g.scenario.waterRules.get(ah);
    return w != null && w.chargeOut && on6(g) && (a.turnFrom == null || a.turnFrom.equals(ah));
  }

  // ------------------------------------------------------------------ TC01: the opening cards; the Hungarian option

  /** After the deal (with PS05's openingCard): the scenario's fixed opening cards, and the Hungarian Line Infantry. */
  static void openingCards(Game g) {
    if (!on6(g)) return;
    for (Map.Entry<Side, List<Card>> e : g.scenario.openingCards.entrySet()) {
      Side s = e.getKey(); List<Card> h = g.hands.get(s);
      for (Card c : e.getValue()) {
        if (!h.contains(c) && !g.deck.contains(c) && g.gmtDeck()) {   // the GMT decks' First Strike is a Tactician card: that one, after the Tactician deal
          try { Tactician.valueOf(c.name()); g.marks.put("OPENTAC:" + s.name() + ":" + c.name(), 1); continue; } catch (IllegalArgumentException ex) { }
        }
        if (!h.contains(c) && g.deck.contains(c) && !h.isEmpty()) {
          int keep = 0; for (Card x : e.getValue()) if (h.contains(x)) keep++;
          List<Integer> free = new ArrayList<>(); for (int i = 0; i < h.size(); i++) if (!e.getValue().contains(h.get(i))) free.add(i);
          if (free.isEmpty()) continue;
          Card back = h.remove((int) free.get(g.rand(free.size()))); g.deck.add(back);
          g.deck.remove(c); h.add(c);
        }
        g.log("log.openingCard", s, c);
      }
    }
    if (g.scenario.hungarianOpt != null && g.option(g.scenario.hungarianOpt))
      for (Hex x : g.scenario.hungarianHexes) { Piece p = g.unitAt(x); if (p == null || p.hungarian) continue; p.hungarian = true; p.blocks = p.full(); g.log("log.hungarian", p.side, Msg.p(p), p.blocks); }
  }

  /** At the start of the battle, after the Tactician deal: an opening card the GMT decks have only as a Tactician card
   *  (TC01's First Strike) goes into the side's Tactician hand in place of one dealt at random. */
  static void openingTacticians(Game g) {
    for (String k : new ArrayList<>(g.marks.keySet())) {
      if (!k.startsWith("OPENTAC:")) continue;
      g.marks.remove(k);
      String[] p = k.split(":"); Side s = Side.valueOf(p[1]); Tactician t = Tactician.valueOf(p[2]);
      List<Tactician> h = g.tacHands.get(s);
      if (h == null || g.privateTac()) continue;
      if (!h.contains(t) && g.tacDeck.contains(t)) {
        if (!h.isEmpty()) g.tacDeck.add(h.remove(g.rand(h.size())));
        g.tacDeck.remove(t); h.add(t);
      }
      if (h.contains(t)) g.log("log.openingTactician", s, Msg.k("tac." + t.name()));
    }
  }

  // ------------------------------------------------------------------ PM01 Sagunto: the gunboats

  /** The column a hex is inland from the screen-left edge, and whether nothing stands or rises between it and the edge on its row. */
  static boolean gunboatSight(Game g, Hex h) {
    for (int c = 1; c < h.c; c++) {
      Hex x = Board.hex(c, h.r); Terrain t = g.board.terrain(x);
      if (g.occupied(x) || t == Terrain.FOREST || t == Terrain.TOWN || t == Terrain.CHURCH || t == Terrain.ORCHARD || t == Terrain.RUGGED_HILL || t == Terrain.HILL) return false;
    }
    return true;
  }
  static List<Piece> gunboatTargets(Game g, Collection<Integer> fired) {
    Scenario.Gunboats gb = g.scenario.gunboats; List<Piece> l = new ArrayList<>();
    for (Piece p : g.pieces) if (!p.gone && p.hex != null && !p.isLeader() && p.side != gb.side && p.hex.c <= gb.range && !fired.contains(p.id) && gunboatSight(g, p.hex)) l.add(p);
    return l;
  }
  /** Combat phase of the side (once a turn): true (and the fire pushed) when an enemy unit is within the gunboats' reach. */
  static boolean gunboats(Game g) {
    Scenario.Gunboats gb = g.scenario.gunboats;
    if (gb == null || !on6(g) || gb.side != g.active || g.marks.containsKey("GB:" + g.turn)) return false;
    g.marks.put("GB:" + g.turn, 1);
    if (gunboatTargets(g, Collections.emptySet()).isEmpty()) return false;
    g.push(new GunboatProc(gb.boats));
    return true;
  }
  static final class GunboatProc implements Game.Proc {
    int left; Integer target; boolean stop; final List<Integer> fired = new ArrayList<>();
    GunboatProc(int left) { this.left = left; }
    @Override public Decision run(Game g) {
      Scenario.Gunboats gb = g.scenario.gunboats;
      if (stop || left <= 0 || g.phase == Game.Phase.OVER) return null;
      if (target != null && (g.piece(target).gone || g.piece(target).hex == null)) target = null;
      if (target == null) {
        List<Piece> t = gunboatTargets(g, fired);
        if (t.isEmpty()) return null;
        Decision d = g.dec(Kind.SELECT_PIECE, gb.side, "prompt.gunboatTarget", gb.side, left);
        for (Piece p : t) { d.pieces.add(p.id); d.hexes.add(p.hex); }
        d.canDecline = true;
        return d;
      }
      Decision d = g.dec(Kind.RESPOND, gb.side, "prompt.gunboatCount", gb.side, Msg.p(g.piece(target)), left);
      for (int n = 1; n <= left; n++) d.options.add("GB:" + n);
      d.pieces.add(target);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (stop || left <= 0) return false;
      if (target == null) {
        if (a.type == Action.Type.DECLINE) { stop = true; g.log("log.gunboatsDone", g.scenario.gunboats.side); return true; }
        if (a.type != Action.Type.SELECT_PIECE) return false;
        int id = a.intArg(0); boolean ok = false; for (Piece p : gunboatTargets(g, fired)) if (p.id == id) ok = true;
        if (!ok) return false;
        target = id;
        if (left == 1) fire(g, 1);
        return true;
      }
      if (a.type != Action.Type.RESPOND || a.arg(0) == null || !a.arg(0).startsWith("GB:")) return false;
      int n; try { n = Integer.parseInt(a.arg(0).substring(3)); } catch (NumberFormatException e) { return false; }
      if (n < 1 || n > left) return false;
      fire(g, n);
      return true;
    }
    void fire(Game g, int n) {
      Scenario.Gunboats gb = g.scenario.gunboats; Piece t = g.piece(target);
      int[] tab = n >= 2 ? gb.combined : gb.single;
      int range = t.hex.c, dice = tab[Math.min(range, tab.length) - 1];
      Hex from = Board.hex(0, t.hex.r);
      Nation nat = g.scenario.sideNation.get(gb.side);
      Piece boats = new Piece(0, gb.side, nat, Types.type(nat, "FA"), null, from);   // the equivalent of foot artillery: its terrain reductions
      dice = Math.max(0, dice - Combat.terrainReduction(g, boats, from, t.hex, false));
      List<Face> f = g.rollDice(dice);
      int hits = Combat.countHits(f, t.arm(), false, false), flags = Combat.count(f, Face.FLAG);
      Combat.Roll r = new Combat.Roll(gb.side, Msg.of("roll.gunboats", n, Msg.p(t)), f, t.id); r.hitFaces = Combat.hitFaces(t.arm(), false, false); Combat.addRoll(g, r);
      g.log("log.gunboats", n, Msg.p(t), range, Msg.dice(f));
      left -= n; fired.add(t.id); target = null;
      g.attackFrom = from;
      if (hits > 0 || flags > 0) Combat.resolveOnUnit(g, t, hits, flags, gb.side, false, false);
    }
    @Override public Game.Proc rebind(Game g) { GunboatProc c = new GunboatProc(left); c.target = target; c.stop = stop; c.fired.addAll(fired); return c; }
  }

  // ================================================================== SCEN_1123B: the seventh pass (docs/scenario-rules-status.md)
  // Mark, 23 Nov 2026 (Hougoumont): "All special rules must be supported (core!!!!)": every rule still marked "Not
  // enforced", and the module's approximations, built here. Games begun before it keep what they had.

  static boolean on7(Game g) { return g.option(Game.SCEN_1123B); }
  static Set<Hex> area(Game g, String name) { List<Hex> l = name == null ? null : g.scenario.areas.get(name); return l == null ? Collections.emptySet() : new HashSet<>(l); }

  /** BH13: a grand battery of side s on the hexes: two (or more) of its artillery units there, adjacent to each other. */
  static boolean battery(Game g, Side s, Collection<Hex> hexes) {
    List<Hex> art = new ArrayList<>();
    for (Hex h : hexes) { Piece u = g.unitAt(h); if (u != null && u.side == s && u.arm() == Arm.ARTILLERY) art.add(h); }
    for (Hex a : art) for (Hex b : art) if (a != b && Board.distance(a, b) == 1) return true;
    return false;
  }

  /** elimworth: the banners an eliminated piece gives (JM02: each Imperial Guard unit 2; GG04: a French unit or Leader
   *  eliminated on the left bank 2). */
  static int elimWorth(Game g, Piece p, Side by, Hex was, int worth) {
    if (by == null || !on7(g)) return worth;
    for (Scenario.ElimWorth e : g.scenario.elimWorth) {
      if (e.by != by || p.side == by) continue;
      if (p.isLeader() ? !e.leaders : !e.units) continue;
      if (e.guard && (p.type == null || !p.type.is(Trait.GUARD))) continue;
      if (e.area != null && (was == null || !area(g, e.area).contains(was))) continue;
      return e.worth;
    }
    return worth;
  }

  /** GG04: a lone Leader of the side on the area may not leave the battlefield. */
  static boolean noLeaderOff(Game g, Piece l) {
    String a = g.scenario.noLeaderOff.get(l.side);
    return a != null && on7(g) && l.hex != null && area(g, a).contains(l.hex);
  }

  /** leaderoff: the named Leader has left the battlefield (GG04: 2 cards discarded at random; GG05: 3 banners). */
  static void leaderOff(Game g, Piece l) {
    Object[] r = g.scenario.leaderOff.get(l.side);
    if (r == null || !on7(g) || !l.name.equals(r[0]) || g.phase == Game.Phase.OVER) return;
    int dis = (Integer) r[1], ban = (Integer) r[2];
    for (int i = 0; i < dis; i++) {
      List<Card> hand = g.hands.get(l.side);
      if (hand.isEmpty()) break;
      Card c = hand.remove(g.rand(hand.size())); g.discard.add(c);
      g.log("log.leaderOffDiscard", Msg.p(l), c, hand.size());
    }
    for (int i = 0; i < ban && g.phase != Game.Phase.OVER; i++) g.gainBanner(l.side, Msg.of("why.leaderOff", Msg.p(l)));
  }

  /** After every action (GG05): once the named Leader has been on the area, the side's hand is cut at random to max. */
  /** AS01 (arrival: ... cards=N): when the side on turn plays its Nth Command card, the group sets up before the card's
   *  orders ("placed immediately after the Command cards are played, and can be ordered in that turn"); the enemy
   *  discards at random at once, and the side's extra draws wait for this turn's End Phase. True when a group was pushed
   *  (its proc then carries on with the card's play). */
  static boolean cardArrivals(Game g) {
    if (!on7(g)) return false;
    boolean any = false; for (Scenario.Arrival r : g.scenario.arrivals) if (r.cards > 0) any = true;
    if (!any) return false;
    String key = "CARDS:" + g.active;
    int n = g.marks.getOrDefault(key, 0) + 1; g.marks.put(key, n);
    ArrivalProc first = null;
    for (int i = g.scenario.arrivals.size() - 1; i >= 0; i--) {
      Scenario.Arrival r = g.scenario.arrivals.get(i);
      if (r.cards != n || r.side != g.active) continue;
      for (int k = 0; k < r.foeDiscard; k++) {
        List<Card> hand = g.hands.get(r.side.other());
        if (hand.isEmpty()) break;
        Card c = hand.remove(g.rand(hand.size())); g.discard.add(c);
        g.log("log.arrivalFoeDiscard", r.side.other(), c, hand.size());
      }
      if (r.drawCards > 0) g.marks.merge("ENDCMD:" + r.side, r.drawCards, Integer::sum);
      if (r.drawTac > 0) g.marks.merge("ENDTAC:" + r.side, r.drawTac, Integer::sum);
      ArrivalProc p = new ArrivalProc(i); if (first == null) { p.thenPlay = true; first = p; }
      g.push(p);
    }
    return first != null;
  }
  /** AS01: the extra cards a side's reinforcements bring, drawn in the End Phase of the turn they arrived. */
  static void cardArrivalDraws(Game g) {
    if (!on7(g)) return;
    Integer c = g.marks.remove("ENDCMD:" + g.active), t = g.marks.remove("ENDTAC:" + g.active);
    int n = 0; if (c != null) for (int i = 0; i < c && g.cardsLeft(); i++) { g.hands.get(g.active).add(g.drawCard(g.active)); n++; }
    int m = 0; if (t != null && g.gmtDeck()) for (int i = 0; i < t; i++) { g.drawTactician(g.active); m++; }
    if (n > 0 || m > 0) g.log("log.arrivalDraws", g.active, n, m);
  }
  /** apammo: SIDE (PF03): the side's artillery firing at a unit in a fortification (a Field Works hex) scores a hit
   *  with each sabre too. */
  static boolean apAmmo(Game g, Piece a, Hex target) { return g.scenario.apAmmo == a.side && a.arm() == Arm.ARTILLERY && on7(g) && g.board.hasFieldWorks(target); }
  /** sappers: (PF03, PF08): an infantry unit attacking in melee ignores the target hex's terrain reductions. */
  // ------------------------------------------------------------------ YK02 Wagram: the Lobau battery, the Guard's lances

  /** A Lancer unit, or one that took the lances (YK02). */
  static boolean lancer(Game g, Piece p) { return p.type != null && (p.type.is(Types.Trait.LANCER) || g.marks.containsKey("LANCES:" + p.id)); }
  /** After a retreat step in melee: a takelances: unit that made the victim retreat takes the Lancer rule. */
  static void takeLances(Game g, Piece u, Hex from) {
    String[] t = g.scenario.takeLances;
    if (t == null || !on7(g) || from == null || u.type == null || !u.type.code.equals(t[1])) return;
    Piece a = g.unitAt(from);
    if (a == null || a.side == u.side || a.type == null || !a.type.code.equals(t[0]) || g.marks.containsKey("LANCES:" + a.id)) return;
    g.marks.put("LANCES:" + a.id, g.turn);
    g.log("log.takesLances", Msg.p(a), Msg.p(u));
  }
  /** The off-board battery as a piece where it is ordered from (never on the map). */
  static Piece offBatteryPiece(Game g) {
    Scenario.OffBattery b = g.scenario.offBattery; Nation nat = g.scenario.sideNation.get(b.side);
    return new Piece(0, b.side, nat, Types.type(nat, "FA"), null, b.at);
  }
  static boolean offBatteryOrdered(Game g) { return g.scenario.offBattery != null && g.marks.containsKey("OFFB:" + g.turn + ":" + g.active); }
  static List<Piece> offBatteryTargets(Game g) {
    Scenario.OffBattery b = g.scenario.offBattery; List<Piece> l = new ArrayList<>();
    for (Hex h : b.targets) { Piece u = g.unitAt(h); if (u != null && u.side != b.side) l.add(u); }
    return l;
  }
  /** Start of the side's combat phase (once a turn): the battery may be ordered to fire, with one of the card's orders. */
  static boolean offBattery(Game g) {
    Scenario.OffBattery b = g.scenario.offBattery;
    if (b == null || !on7(g) || b.side != g.active || g.marks.containsKey("OFFBASK:" + g.turn)) return false;
    g.marks.put("OFFBASK:" + g.turn, 1);
    if (offBatteryTargets(g).isEmpty() || !Orders.spareFor(g, offBatteryPiece(g))) return false;
    g.push(new OffBatteryProc());
    return true;
  }
  static final class OffBatteryProc implements Game.Proc {
    boolean done;
    @Override public Decision run(Game g) {
      if (done || g.phase == Game.Phase.OVER) return null;
      List<Piece> t = offBatteryTargets(g);
      if (t.isEmpty()) return null;
      Decision d = g.dec(Kind.SELECT_PIECE, g.scenario.offBattery.side, "prompt.offBattery", g.scenario.offBattery.side, g.scenario.offBattery.dice);
      for (Piece p : t) { d.pieces.add(p.id); d.hexes.add(p.hex); }
      d.canDecline = true;
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done) return false;
      if (a.type == Action.Type.DECLINE) { done = true; return true; }
      if (a.type != Action.Type.SELECT_PIECE) return false;
      int id = a.intArg(0); Piece t = null; for (Piece p : offBatteryTargets(g)) if (p.id == id) t = p;
      if (t == null) return false;
      done = true;
      Scenario.OffBattery b = g.scenario.offBattery;
      g.marks.put("OFFB:" + g.turn + ":" + g.active, 1);
      List<Face> f = g.rollDice(b.dice);
      Arm arm = hitArm(g, t);
      int hits = Combat.countHits(f, arm, false, false), flags = Combat.count(f, Face.FLAG);
      Combat.Roll r = new Combat.Roll(b.side, Msg.of("roll.offBattery", Msg.p(t)), f, t.id); r.hitFaces = Combat.hitFaces(arm, false, false); Combat.addRoll(g, r);
      g.log("log.offBattery", b.side, Msg.p(t), Msg.dice(f));
      Hex from = null; for (Hex n : g.board.neighbours(t.hex)) if (n.c < t.hex.c) { from = n; break; }
      g.attackFrom = from != null ? from : Board.hex(0, t.hex.r);
      if (hits > 0 || flags > 0) Combat.resolveOnUnit(g, t, hits, flags, b.side, false, false);
      return true;
    }
    @Override public Game.Proc rebind(Game g) { OffBatteryProc c = new OffBatteryProc(); c.done = done; return c; }
  }

  /** dismounted: (AC02 Coruña): cavalry fights on foot. It melees with one die fewer than its blocks and fires at range 2
   *  (one die fewer standing, half its blocks rounded down after moving); no breakthrough or bonus melee; terrain reduces
   *  it as infantry; infantry cannot form square against it; it is hit as infantry. Cavalry Charge and Cavalry Leader leave the decks. */
  static boolean dismounted(Game g, Piece p) { return g.scenario.dismounted && p != null && !p.isLeader() && p.arm() == Arm.CAVALRY && on7(g); }
  /** AC02: the Cavalry Charge and Cavalry Leader cards are removed from the decks. */
  static boolean dismountedOut(Game g, Object card) { return g.scenario.dismounted && on7(g) && (card == Card.CAVALRY_CHARGE || card == Tactician.CAVALRY_LEADER); }
  /** The arm that scores hits on p (a dismounted cavalry unit is hit as infantry). */
  static Arm hitArm(Game g, Piece p) { return dismounted(g, p) ? Arm.INFANTRY : p.arm(); }
  static boolean sappers(Game g, Piece a) { return g.scenario.sappers && a.arm() == Arm.INFANTRY && on7(g); }
  /** PF08 (objective kind zonemajority): side s controls more than half of the hexes, a hex controlled by the side with
   *  more units on it and the hexes next to it ("count units occupying the bridge hex and the hexes adjacent to it"). */
  static boolean zoneMajority(Game g, Side s, List<Hex> hexes) {
    int held = 0;
    for (Hex h : hexes) {
      int[] n = new int[2];
      List<Hex> zone = new ArrayList<>(g.board.neighbours(h)); zone.add(h);
      for (Hex z : zone) { Piece u = g.unitAt(z); if (u != null) n[u.side.ordinal()]++; }
      if (n[s.ordinal()] > n[s.other().ordinal()]) held++;
    }
    return held * 2 > hexes.size();
  }
  // PF08 Coordinated Attack: once per game, a turn whose Command card ordered units in 2 or more sections gives +1 die to
  // the first combat of one unit in each section (asked as each ordered unit makes its first combat)
  static Set<Flank> secOf(Game g, Piece p) { Hex h = p.turnFrom != null ? p.turnFrom : p.hex; return h == null ? EnumSet.noneOf(Flank.class) : EnumSet.copyOf(g.board.flanks(h, p.side)); }
  static boolean coordOffer(Game g, Piece att) {
    if (!g.scenario.coordinated || !on7(g) || att.side != g.active || !att.ordered || g.catchUp) return false;
    Integer used = g.marks.get("COORD:" + att.side); if (used != null && used != g.turn) return false;
    if (g.marks.containsKey("COORDB:" + att.id)) return false;   // not its first combat
    g.marks.put("COORDB:" + att.id, g.turn);
    Set<Flank> sec = EnumSet.noneOf(Flank.class);
    for (Piece p : g.own(att.side)) if (p.ordered && !p.isLeader()) sec.addAll(secOf(g, p));
    if (sec.size() < 2) return false;
    for (Flank f : secOf(g, att)) if (!g.marks.containsKey("COORDS:" + g.turn + ":" + f)) return true;
    return false;
  }
  static boolean coordDie(Game g, Piece a) { Integer t = g.marks.get("COORDU:" + a.id); return t != null && t == g.turn && on7(g); }
  static final class CoordProc implements Game.Proc {
    final int id; boolean done;
    CoordProc(int id) { this.id = id; }
    @Override public Decision run(Game g) {
      if (done) return null;
      Piece a = g.piece(id);
      Decision d = g.dec(Kind.RESPOND, a.side, "prompt.coordinated", a.side, Msg.p(a));
      d.options.add("COORD_YES"); d.options.add("COORD_NO"); d.pieces.add(id);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND || !("COORD_YES".equals(a.arg(0)) || "COORD_NO".equals(a.arg(0)))) return false;
      done = true;
      if ("COORD_YES".equals(a.arg(0))) {
        Piece p = g.piece(id);
        g.marks.put("COORD:" + p.side, g.turn); g.marks.put("COORDU:" + id, g.turn);
        for (Flank f : secOf(g, p)) g.marks.put("COORDS:" + g.turn + ":" + f, 1);
        g.log("log.coordinated", p.side, Msg.p(p));
      }
      return true;
    }
    @Override public Game.Proc rebind(Game g) { CoordProc c = new CoordProc(id); c.done = done; return c; }
  }

  /** PF08 Line Counterattack: an infantry unit eliminated in combat; a friendly unit next to the enemy unit that did it
   *  may melee that unit at once. */
  static void lineCounter(Game g, Piece p, Side by, String how) {
    if (!g.scenario.lineCounter || !on7(g) || by == null || p.isLeader() || p.arm() != Arm.INFANTRY || g.attackFrom == null || g.phase == Game.Phase.OVER || g.catchUp) return;
    if (!(how.equals("hitInMelee") || how.equals("hitByFire") || how.equals("eliminated") || how.equals("noRetreat"))) return;
    Piece e = g.unitAt(g.attackFrom);
    if (e == null || e.side != by) return;
    g.marks.put("LCAP:" + p.side, e.id);   // asked once this combat is over (afterAction7)
  }
  /** JM03 the flotilla: with nothing else running, fire at each enemy unit that has entered a shore hex since the last
   *  look, and (once in the side's turn, as its movement or combat phase opens) at every enemy unit still on one. Units already there when the
   *  battle begins are fired on only on the side's turns. */
  static boolean shoreFireNow(Game g) {
    Scenario.ShoreFire sf = g.scenario.shoreFire;
    if (sf == null || !on7(g) || !g.battleBegun || !g.procs.isEmpty() || g.active == null) return false;
    if (g.phase != Game.Phase.MOVE && g.phase != Game.Phase.COMBAT) return false;   // where the phase's own decision is made again afterwards
    boolean init = !g.marks.containsKey("SHOREINIT");
    if (init) g.marks.put("SHOREINIT", 1);
    for (Iterator<String> it = g.marks.keySet().iterator(); it.hasNext(); ) {
      String k = it.next(); if (!k.startsWith("SHORE:")) continue;
      Piece p = g.piece(Integer.parseInt(k.substring(6)));
      if (p.gone || p.hex == null || !sf.hexes.contains(p.hex)) it.remove();
    }
    List<Piece> fire = new ArrayList<>();
    boolean turnFire = g.active == sf.side && !g.marks.containsKey("SHORET:" + g.turn);
    if (turnFire) g.marks.put("SHORET:" + g.turn, 1);
    for (Piece p : g.pieces) {
      if (p.gone || p.hex == null || p.isLeader() || p.side == sf.side || !sf.hexes.contains(p.hex)) continue;
      boolean fresh = !g.marks.containsKey("SHORE:" + p.id);
      if (fresh) g.marks.put("SHORE:" + p.id, g.turn);
      if ((fresh && !init) || turnFire) fire.add(p);
    }
    if (fire.isEmpty()) return false;
    for (Piece t : fire) {
      if (t.gone || t.hex == null || g.phase == Game.Phase.OVER) continue;
      List<Face> f = g.rollDice(sf.dice);
      Arm arm = hitArm(g, t);
      int hits = Combat.countHits(f, arm, false, false), flags = Combat.count(f, Face.FLAG);
      Combat.Roll r = new Combat.Roll(sf.side, Msg.of("roll.flotilla", Msg.p(t)), f, t.id); r.hitFaces = Combat.hitFaces(arm, false, false); Combat.addRoll(g, r);
      g.log("log.flotilla", Msg.p(t), Msg.dice(f));
      g.attackFrom = Board.hex(0, t.hex.r);
      if (hits > 0 || flags > 0) Combat.resolveOnUnit(g, t, hits, flags, sf.side, false, false);
    }
    return true;
  }
  static boolean lineCounterNow(Game g) {
    if (!g.procs.isEmpty() || g.phase == Game.Phase.OVER) return false;
    for (Side s : Side.values()) {
      Integer e = g.marks.remove("LCAP:" + s);
      if (e != null && !LineCounterProc.choices(g, s, g.piece(e)).isEmpty()) { g.push(new LineCounterProc(s, e)); return true; }
    }
    return false;
  }
  static final class LineCounterProc implements Game.Proc {
    final Side side; final int enemy; boolean done;
    LineCounterProc(Side side, int enemy) { this.side = side; this.enemy = enemy; }
    static List<Piece> choices(Game g, Side s, Piece e) {
      List<Piece> l = new ArrayList<>();
      if (e.gone || e.hex == null) return l;
      for (Hex n : g.board.neighbours(e.hex)) { Piece u = g.unitAt(n); if (u != null && u.side == s && Combat.diceVs(g, u, n, e.hex, true, false) > 0) l.add(u); }
      return l;
    }
    @Override public Decision run(Game g) {
      if (done) return null;
      Piece e = g.piece(enemy);
      List<Piece> c = choices(g, side, e);
      if (c.isEmpty()) return null;
      Decision d = g.dec(Kind.RESPOND, side, "prompt.lineCounter", side, Msg.p(e));
      for (Piece u : c) { d.options.add("LCA:" + u.id); d.pieces.add(u.id); }
      d.options.add("LCA_NO"); d.hexes.add(e.hex);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND || a.arg(0) == null) return false;
      if (a.arg(0).equals("LCA_NO")) { done = true; g.log("log.lineCounterNo", side); return true; }
      if (!a.arg(0).startsWith("LCA:")) return false;
      Piece e = g.piece(enemy), u = g.piece(Integer.parseInt(a.arg(0).substring(4)));
      if (!choices(g, side, e).contains(u)) return false;
      done = true;
      g.log("log.lineCounter", Msg.p(u), Msg.p(e));
      g.push(new Combat.MeleeProc(u.id, e.hex, new ArrayList<>(), true));
      return true;
    }
    @Override public Game.Proc rebind(Game g) { LineCounterProc c = new LineCounterProc(side, enemy); c.done = done; return c; }
  }
  static void afterAction7(Game g) {
    if (!on7(g) || g.phase == Game.Phase.OVER) return;
    anytime(g);
    for (int i = 0; i < g.scenario.exits.size(); i++) {   // AC01: the withdrawal begins (SCEN_1123B)
      Scenario.Exit e = g.scenario.exits.get(i);
      if (e.opens != null && !g.marks.containsKey("EXITOPEN:" + i) && exitOpen(g, e)) { g.marks.put("EXITOPEN:" + i, g.turn); g.log("log.withdrawalOpen", e.side); }
    }
    evacuate(g);   // PF04
    for (Map.Entry<Side, Object[]> e : g.scenario.handCap.entrySet()) {
      Side s = e.getKey(); Object[] r = e.getValue();
      String k = "HANDCAP:" + s.name();
      if (!g.marks.containsKey(k)) {
        for (Piece l : g.pieces) if (l.isLeader() && !l.gone && l.side == s && l.name.equals(r[0]) && l.hex != null && area(g, (String) r[1]).contains(l.hex)) {
          g.marks.put(k, g.turn); g.log("log.handCap", Msg.p(l), (Integer) r[2]);
        }
      }
      if (!g.marks.containsKey(k) || !g.procs.isEmpty()) continue;
      List<Card> hand = g.hands.get(s); int max = (Integer) r[2];
      while (hand.size() > max) { Card c = hand.remove(g.rand(hand.size())); g.discard.add(c); g.log("log.handCapDiscard", s, c, hand.size()); }
    }
  }

  /** GG05: a hex on any edge of the battlefield. */
  static boolean edge(Game g, Hex h) { return g.board.neighbours(h).size() < 6; }
  /** GG05: a move of more than one hex may pass through friendly units (not a retreat or a retire). */
  static boolean passFriendly(Game g, Piece p) { return g.scenario.passFriendly && on7(g) && !p.isLeader(); }
  /** The hexes a retreat may step to from at: toward the side's own baseline, or (GG05) any hex further from the hex the
   *  attack came from. */
  static List<Hex> retreatSteps(Game g, Piece u, Hex at, Hex from) {
    List<Hex> l;
    if (!g.scenario.anyRetreat || !on7(g) || from == null) l = g.board.rearNeighbours(at, retreatSide(g, u, u.hex));
    else { l = new ArrayList<>(); int d = Board.distance(at, from); for (Hex n : g.board.neighbours(at)) if (Board.distance(n, from) > d) l.add(n); }
    if (fwWall(g)) { l = new ArrayList<>(l); l.removeIf(n -> fwCross(g, at, n)); }   // MM15: not across a Fieldworks hexside
    return l;
  }
  /** fwwall: (MM15, SCEN_1123B): units and Leaders may not move, retreat or take ground across a Fieldworks hexside. */
  static boolean fwWall(Game g) { return g.scenario.fwWall && on7(g); }
  static boolean fwCross(Game g, Hex a, Hex b) { return fwWall(g) && a != null && b != null && (g.board.fieldWorksBetween(a, b) || g.board.fieldWorksBetween(b, a)); }

  /** A307: village hexes side s occupies, or that are uncontested for it (a unit of s on or next to the hex, and no enemy
   *  unit on or next to it). */
  static int uncontested(Game g, Side s, Collection<Hex> hexes) {
    int n = 0;
    for (Hex h : hexes) {
      Piece u = g.unitAt(h);
      if (u != null && u.side == s) { n++; continue; }
      boolean own = false, enemy = u != null && u.side != s;
      for (Hex x : g.board.neighbours(h)) { Piece v = g.unitAt(x); if (v != null) { if (v.side == s) own = true; else enemy = true; } }
      if (own && !enemy) n++;
    }
    return n;
  }
  /** GG01: a unit of the side that started its move (or its attack) in the section may not enter the area. */
  /** AC01 (exit: ... opens=TAG): the exit's hexes, closed to every move until the tagged units are each down to one block
   *  or eliminated (a retreat may still enter them). */
  static Scenario.Exit closedExit(Game g, Hex n) {
    if (!on7(g)) return null;
    for (Scenario.Exit e : g.scenario.exits) if (e.opens != null && e.hexes.contains(n) && !exitOpen(g, e)) return e;
    return null;
  }
  static boolean exitOpen(Game g, Scenario.Exit e) {
    if (e.opens == null) return true;
    if (!on7(g)) return false;
    for (Piece p : g.pieces) if (e.opens.equals(p.tag) && !p.gone && p.hex != null && p.blocks > 1) return false;
    return true;
  }
  // ------------------------------------------------------------------ PF01 Vitoria: Joseph's escape

  static Piece escapeLeader(Game g) {
    Object[] e = g.scenario.escape;
    if (e == null || !on7(g)) return null;
    for (Piece p : g.pieces) if (p.isLeader() && p.side == e[0] && p.name != null && p.name.equalsIgnoreCase((String) e[1])) return p;
    return null;
  }
  /** Joseph is moved by the rule, never by an order. */
  static boolean escapeNoOrder(Game g, Piece p) { return p.isLeader() && p == escapeLeader(g); }
  static Piece escort(Game g, Piece j) {
    Object[] e = g.scenario.escape;
    for (Piece p : g.pieces) if (!p.gone && p.hex != null && p.side == j.side && !p.isLeader() && p.type != null && p.type.code.equals(e[2]) && (p.hex.equals(j.hex) || g.board.adjacent(p.hex, j.hex))) return p;
    return null;
  }
  /** Start of the side's turn: Joseph's step. */
  @SuppressWarnings("unchecked")
  static void escapeStep(Game g) {
    Object[] e = g.scenario.escape;
    Piece j = escapeLeader(g);
    if (j == null || g.active != e[0] || j.gone || j.hex == null) return;
    List<Hex> route = (List<Hex>) e[3];
    int i = route.indexOf(j.hex);
    Piece esc = escort(g, j);
    if (i == route.size() - 1) {   // the end of the route: off the battlefield
      g.log("log.escapeOff", Msg.p(j));
      g.exitTo = Board.hex(j.hex.c, j.side == Side.TOP ? g.board.rows + 1 : 0); g.exit(j, null); g.exitTo = null;
      if (g.phase != Game.Phase.OVER && g.scenario.noBanners.contains(j.side)) {   // his escape wins the battle
        g.winner = j.side; g.phase = Game.Phase.OVER; g.procs.clear(); g.endReason = "sudden-death";
        g.log("log.escapeWin", j.side, Msg.p(j));
        g.decision = g.dec(Kind.GAME_OVER, null, "prompt.wins", j.side);
        return;
      }
      g.checkVictory(); return;
    }
    Hex next = null;
    if (i >= 0) next = route.get(i + 1);
    else for (int k = route.size() - 1; k >= 0 && next == null; k--) if (g.board.adjacent(j.hex, route.get(k))) next = route.get(k);   // driven off the route: back onto it
    if (next == null) { g.log("log.escapeLost", Msg.p(j)); return; }
    Piece u = g.unitAt(next), l = g.leaderAt(next);
    if (u != null && u.side != j.side && esc == null) {   // captured: no escort to prevent it
      g.log("log.escapeCaptured", Msg.p(j), Msg.p(u));
      g.eliminate(j, u.side, "captured"); g.checkVictory(); return;
    }
    if (u != null || l != null) { g.log("log.escapeBlocked", Msg.p(j), Msg.p(u != null ? u : l)); return; }
    Hex from = j.hex; j.hex = next;
    g.log("log.escapeMoves", Msg.p(j), next);
    if (esc != null && esc.hex.equals(from)) { esc.hex = next; g.log("log.escapeEscort", Msg.p(esc), next); }   // with him on his hex
    else if (esc != null) {
      for (String d : new String[] { "E", "NE", "NW", "W", "SW", "SE" }) if (next.equals(Board.step(from, d))) {
        Hex t = Board.step(esc.hex, d);
        if (t != null && !g.offBoard(t) && !t.equals(next) && !g.occupied(t) && !g.impassable(t, esc)) {
          Piece rider = g.leaderAt(esc.hex); if (rider != null && rider.side == esc.side) rider.hex = t;
          esc.hex = t; g.log("log.escapeEscort", Msg.p(esc), t);
        }
        break;
      }
    }
    g.refreshObjectives();
  }
  /** PF04: the side's baseline row, before the retreat is activated: closed to its units' moves. */
  static boolean evacClosed(Game g, Piece p, Hex n) {
    Object[] e = g.scenario.evacuate;
    if (e == null || !on7(g) || p.side != e[0] || p.isLeader() || g.marks.containsKey("EVAC")) return false;
    return n.r == (p.side == Side.TOP ? 1 : g.board.rows);
  }
  static boolean evacBlocksExit(Game g, Piece p) { Object[] e = g.scenario.evacuate; return e != null && on7(g) && p.side == e[0] && !g.marks.containsKey("EVAC"); }
  /** After each action: the retreat activated (the enemy in the town, or its banners), and units on the row evacuated. */
  static void evacuate(Game g) {
    Object[] e = g.scenario.evacuate;
    if (e == null || !on7(g) || g.phase == Game.Phase.OVER) return;
    Side s = (Side) e[0];
    if (!g.marks.containsKey("EVAC")) {
      boolean town = false; for (Object h : (List<?>) e[1]) { Piece u = g.unitAt((Hex) h); if (u != null && u.side != s) town = true; }
      if (!town && g.banners.get(s.other()) < (Integer) e[2]) return;
      g.marks.put("EVAC", g.turn); g.log("log.evacOpen", s);
    }
    if (!g.procs.isEmpty()) return;
    int row = s == Side.TOP ? 1 : g.board.rows;
    boolean any = false;
    for (Piece p : new ArrayList<>(g.pieces)) {
      if (p.gone || p.hex == null || p.isLeader() || p.side != s || p.hex.r != row) continue;
      g.log("log.evacuated", Msg.p(p));
      g.exitTo = Board.hex(p.hex.c, row == 1 ? 0 : g.board.rows + 1);
      g.exit(p, g.riderOf(p));
      g.exitTo = null;
      any = true;
      if (g.phase == Game.Phase.OVER) return;
    }
    if (any && g.option(Game.EVAC_LIST)) evacuatedOff(g);
  }
  /** EVAC_LIST (2 Jan 2027, PF04 Bubierca): the evacuation comes after the step that put the unit on the row, so the step's
   *  decision was made with the unit still there. It no longer offers a unit that has left, and a battle decision is made
   *  again: with no unit left that can battle, the turn ends as it does when nothing can battle. */
  static void evacuatedOff(Game g) {
    Decision d = g.decision;
    if (d == null) return;
    d.pieces.removeIf(id -> g.piece(id) == null || g.piece(id).gone);
    if (d.kind == Decision.Kind.COMBAT && g.phase == Game.Phase.COMBAT && g.procs.isEmpty()) g.combatDecision();
  }
  static boolean noClimb(Game g, Piece p, Hex n) {
    if (closedExit(g, n) != null) return true;   // AC01: the withdrawal hexes, closed until the withdrawal (SCEN_1123B)
    if (evacClosed(g, p, n)) return true;   // PF04: no retreating to the exit zone before the retreat (SCEN_1123B)
    Object[] r = g.scenario.noClimb;
    if (r == null || !on7(g) || p.side != r[0] || p.isLeader()) return false;
    Hex start = p.turnFrom != null ? p.turnFrom : p.hex;
    return start != null && g.board.screenSections(start).contains((Board.Section) r[1]) && area(g, (String) r[2]).contains(n) && !area(g, (String) r[2]).contains(start);
  }
  /** BH15: a Conscript of the type has the melee bonus with or next to a friendly Leader. */
  static boolean leaderBonus(Game g, Piece a) {
    String[] m = g.scenario.meleeBonusLeader;
    if (m == null || !on7(g) || a.side != Side.valueOf(m[0]) || a.type == null || !a.type.code.equals(m[1]) || a.hex == null) return false;
    for (Piece l : g.pieces) if (l.isLeader() && !l.gone && l.hex != null && l.side == a.side && (l.hex.equals(a.hex) || g.board.adjacent(l.hex, a.hex))) return true;
    return false;
  }
  /** BH02: side e has no unit in the screen-left section, or none in the screen-right section. */
  static boolean flankClear(Game g, Side e) {
    boolean left = false, right = false;
    for (Piece p : g.pieces) {
      if (p.gone || p.hex == null || p.isLeader() || p.side != e) continue;
      EnumSet<Board.Section> s = g.board.screenSections(p.hex);
      if (s.contains(Board.Section.SCREEN_LEFT)) left = true;
      if (s.contains(Board.Section.SCREEN_RIGHT)) right = true;
    }
    return !left || !right;
  }
  /** BH02: objectives gained the moment their condition holds (after every action). */
  static void anytime(Game g) {
    if (!on7(g) || !g.battleBegun || g.phase == Game.Phase.OVER) return;
    if (g.option(Game.SCEN_1214)) { for (Side s : new Side[] { g.active, g.active.other() }) { g.scoreObjectives(s, true); if (g.phase == Game.Phase.OVER) return; } g.checkVictory(); return; }   // every kind, hex by hex and permanent too
    for (int i = 0; i < g.scenario.objectives.size(); i++) {
      Scenario.Objective o = g.scenario.objectives.get(i);
      if (!o.anytime || o.permanent || Game.perHex(o)) continue;
      for (Side s : Side.values()) {
        if (!o.forSide(s)) continue;
        String key = i + ":" + s.name(); int v = g.objectiveValue(o, s, o.hexes.get(0));
        if (v > 0 && g.objHeld.getOrDefault(key, 0) < v) { g.objHeld.put(key, v); g.objEver.add(key); g.log(o.kind.equals("flankclear") ? "log.flankClearGained" : "log.holdsObjective", s, o.hexes.get(0), g.banners(s), g.bannersNeeded(s)); }
      }
    }
  }
}

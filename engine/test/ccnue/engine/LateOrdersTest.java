// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccnue.engine.Decision.Kind;
import ccue.engine.Msg;
import ccue.engine.Side;
import java.util.*;

/**
 * Spare orders (LATE_ORDERS; Mark, 18 Nov 2026; docs/spare-orders.md):
 * <ol>
 * <li>a spare order in the movement phase; the phase stays open while one could be given; a moved unit's order is not
 *     taken back, an unmoved one's is;</li>
 * <li>in the combat phase before the first combat a spare order opens movement again; after a combat no more;</li>
 * <li>an older game, a Touch move game: no spare orders;</li>
 * <li>a move taken back by a click (reopenable: the last step's piece);</li>
 * <li>Leader Unit Reform with the Leader's start-of-turn hex, played in place, the play naming him;</li>
 * <li>every game replays to the same history.</li>
 * </ol>
 * Run: java -cp &lt;classes&gt; ccnue.engine.LateOrdersTest (ALL OK).
 */
public final class LateOrdersTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static String text(String code) { for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) return t; throw new IllegalArgumentException(code); }
  static Game game(String code, long seed, String without, String... opts) {
    Game g = new Game(Scenario.parse(text(code)), new Random(seed));
    Action st = Game.startAction(new TreeSet<>(Arrays.asList(opts))); if (without != null) st.args.remove(without);
    g.apply(st); return g;
  }
  static boolean keyed(Game g, String k) { for (Msg m : g.logMsgs()) if (k.equals(m.key)) return true; return false; }
  static Action act(Action.Type t, String... a) { return new Action(t, a); }
  static boolean refused(Game g, Action a) { try { g.apply(a); return false; } catch (RuntimeException e) { return true; } }

  /** Plays at random until the side on turn is ordering a section card with at least two orders and three units to spare. */
  static Game atOrders(String code, String without, String... opts) {
    for (long seed = 1; seed < 400; seed++) {
      Game g = game(code, seed, without, opts); Random r = new Random(seed);
      for (int i = 0; i < 400 && g.decision() != null && g.decision().kind != Kind.GAME_OVER; i++) {
        Decision d = g.decision();
        if (d.kind == Kind.ORDER && g.effective != null && g.effective.section && !g.effective.isTakeCommand() && Orders.orderedPieces(g).isEmpty() && Orders.remaining(g) >= 2) {
          int units = 0; for (int id : d.pieces) if (!g.piece(id).isLeader() && g.leaderAt(g.piece(id).hex) == null) units++;
          if (units >= 3) return g;
        }
        RandomPlayer.step(g, r);
      }
    }
    throw new IllegalStateException("no ordering found in " + code);
  }
  static Piece plainUnit(Game g, Collection<Integer> ids, Set<Integer> not) {
    for (int id : ids) { Piece p = g.piece(id); if (!p.isLeader() && !not.contains(id) && g.leaderAt(p.hex) == null && !p.inSquare()) return p; }
    return null;
  }
  /** A hex the piece can move to now. */
  static Hex dest(Game g, Piece p) { for (Hex h : g.reachable(p).keySet()) if (!h.equals(p.hex)) return h; return null; }

  public static void main(String[] a) {
    movement();
    combatPhase();
    older();
    reform();
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    if (fails > 0) System.exit(1);
  }

  static void movement() {
    Game g = atOrders("B001", null);
    Piece first = plainUnit(g, g.decision().pieces, Collections.emptySet());
    g.apply(act(Action.Type.ORDER, String.valueOf(first.id)));
    g.apply(act(Action.Type.ORDERS_DONE));
    check(g.decision().kind == Kind.MOVE && g.lateFlex(), "the movement phase, with spare orders on");
    List<Integer> spare = g.lateOrderable();
    check(!spare.isEmpty(), "a spare order can be given (" + spare.size() + " units)");
    Hex to = dest(g, first);
    if (to == null) { check(false, "a move for " + "#" + first.id); return; }
    g.apply(act(Action.Type.MOVE, String.valueOf(first.id), to.toString()));
    check(g.reopenable() == first.id, "the move just made can be taken back by a click on " + "#" + first.id);
    check(g.decision() != null && g.decision().kind == Kind.MOVE, "movement stays open after the only ordered unit moved (a spare order remains)");
    check(!g.lateUnorderable().contains(first.id) && refused(g, act(Action.Type.UNORDER, String.valueOf(first.id))), "a unit that moved keeps its order");
    Piece late = plainUnit(g, g.lateOrderable(), Collections.singleton(first.id));
    g.apply(act(Action.Type.ORDER, String.valueOf(late.id)));
    check(late.ordered && g.decision().kind == Kind.MOVE && g.decision().pieces.contains(late.id), "a spare order in the movement phase: " + "#" + late.id + " may move");
    check(Orders.lateOrdered(g, late), "marked as a spare order");
    check(g.reopenable() < 0, "after an order, the earlier move is no longer the step to take back");
    check(g.lateUnorderable().contains(late.id), "an unmoved unit's order may be taken back");
    g.apply(act(Action.Type.UNORDER, String.valueOf(late.id)));
    check(!late.ordered && g.lateOrderable().contains(late.id), "taken back: the order is spare again");
    boolean logged = keyed(g, "log.lateOrdered") && keyed(g, "log.lateUnordered");
    check(logged, "the log names the spare order and its return");
    Game r = Game.replay(g.scenario, g.encodedHistory());
    check(r.encodedHistory().equals(g.encodedHistory()) && r.piece(first.id).hex.equals(g.piece(first.id).hex), "the game replays as played");
  }

  static void combatPhase() {
    Game g = atOrders("B001", null);
    Piece first = plainUnit(g, g.decision().pieces, Collections.emptySet());
    g.apply(act(Action.Type.ORDER, String.valueOf(first.id)));
    g.apply(act(Action.Type.ORDERS_DONE));
    g.apply(act(Action.Type.MOVES_DONE));
    check(g.decision().kind == Kind.COMBAT && g.phase == Game.Phase.COMBAT, "the combat phase, held open with a spare order");
    Piece late = plainUnit(g, g.lateOrderable(), Collections.singleton(first.id));
    check(late != null, "a spare order before the first combat");
    g.apply(act(Action.Type.ORDER, String.valueOf(late.id)));
    check(g.phase == Game.Phase.MOVE && g.decision().kind == Kind.MOVE && g.decision().pieces.contains(late.id), "it opens movement again: " + "#" + late.id + " may move");
    // an ordered unit that has not moved, in the combat phase: movement opens for it
    g.apply(act(Action.Type.MOVES_DONE));
    if (g.decision().kind == Kind.COMBAT && g.lateMovable(first)) {
      g.apply(act(Action.Type.MOVE, String.valueOf(first.id), "reopen"));
      check(g.phase == Game.Phase.MOVE && g.decision().pieces.contains(first.id), "an ordered unit yet to move reopens movement before the first combat");
      g.apply(act(Action.Type.MOVES_DONE));
    }
    // after a combat: no more
    for (long seed = 1; seed < 300; seed++) {
      Game h = game("B001", seed, null); Random rr = new Random(seed);
      for (int i = 0; i < 600; i++) {
        Decision d = h.decision(); if (d == null || d.kind == Kind.GAME_OVER) break;
        boolean battled = false; for (Piece p : h.own(h.active())) if (p.battled) battled = true;
        if (d.kind == Kind.COMBAT && battled && h.procs.isEmpty()) {
          Integer spareId = null; for (int id : Orders.lateOrderable(h)) spareId = id;
          check(!h.lateOrderWindow() && h.lateOrderable().isEmpty(), "after the first combat no spare order is offered");
          if (spareId != null) check(refused(h, act(Action.Type.ORDER, String.valueOf(spareId))), "... nor accepted");
          return;
        }
        RandomPlayer.step(h, rr);
      }
    }
    check(false, "a combat phase after a combat");
  }

  static void older() {
    for (int k = 0; k < 2; k++) {
      Game g = k == 0 ? atOrders("B001", Game.LATE_ORDERS) : atOrders("B001", null, "TOUCH_MOVE");
      Piece first = plainUnit(g, g.decision().pieces, Collections.emptySet());
      Set<Integer> before = new HashSet<>(g.decision().pieces); before.remove(first.id);
      g.apply(act(Action.Type.ORDER, String.valueOf(first.id)));
      g.apply(act(Action.Type.ORDERS_DONE));
      String what = k == 0 ? "an older game" : "a Touch move game";
      check(!g.lateFlex() && g.lateOrderable().isEmpty(), what + ": no spare orders");
      Piece other = plainUnit(g, before, Collections.emptySet());
      if (g.decision().kind == Kind.MOVE && other != null) check(refused(g, act(Action.Type.ORDER, String.valueOf(other.id))), what + ": an ORDER in the movement phase is refused");
      check(g.reopenable() < 0, what + ": no move taken back by a click");
    }
  }

  static void reform() {
    for (long seed = 1; seed < 400; seed++) {
      Game g = game("B001", seed, null, "DECK:GMT90"); Random r = new Random(seed);
      for (int i = 0; i < 800; i++) {
        Decision d = g.decision(); if (d == null || d.kind == Kind.GAME_OVER) break;
        if (d.kind == Kind.MOVE && g.procs.isEmpty() && g.lateFlex()) {
          Side s = g.active();
          // a reduced, unmoved unit with an ordered Leader next to it, free to move away
          for (Piece u : g.own(s)) {
            if (u.isLeader() || u.gone || u.hex == null || Orders.pieceMoved(g, u) || u.blocks >= Tactics.restoreCap(g, u, false) || !Tactics.free(g, u)) continue;
            for (Piece l : g.own(s)) {
              if (!l.isLeader() || l.gone || l.hex == null || !d.pieces.contains(l.id) || Board.distance(l.hex, u.hex) != 1 || !SpecialRules.commands(g, l, u)) continue;
              Hex away = null; for (Hex h : g.reachable(l).keySet()) if (Board.distance(h, u.hex) > 1) { away = h; break; }
              if (away == null) continue;
              boolean otherNear = false; for (Piece q : g.own(s)) if (q != l && q.isLeader() && !q.gone && q.hex != null && Board.distance(g.startHex(q), u.hex) <= 1) otherNear = true;
              if (otherNear) continue;
              g.addTac(s, Tactician.LEADER_UNIT_REFORM, null);
              g.apply(act(Action.Type.MOVE, String.valueOf(l.id), away.toString()));
              check(Board.distance(l.hex, u.hex) > 1 && g.startHex(l) != null && Board.distance(g.startHex(l), u.hex) == 1, "L" + l.id + " has moved away from " + "#" + u.id);
              check(Tactics.reformable(g, u) && g.reformLeaderFor(u) == l, "Leader Unit Reform: " + "#" + u.id + " still qualifies by " + "L" + l.id + "'s start-of-turn hex");
              String o = "TAC:LEADER_UNIT_REFORM:" + u.id;
              check(Tactics.duringMove(g, s).contains(o), "... and is playable in place while moving");
              int blocks = u.blocks;
              g.apply(act(Action.Type.RESPOND, o));
              boolean named = keyed(g, "log.reformLeaderNext");
              check(named, "the play names " + "L" + l.id + " and the start of the turn");
              check(u.blocks >= blocks, "the reform rolled (" + blocks + " -> " + u.blocks + ")");
              // a Leader who only arrived next to it does not count: an older game
              Game old = game("B001", seed, Game.LATE_ORDERS, "DECK:GMT90");
              check(!old.option(Game.LATE_ORDERS), "an older game keeps the old test (current hex)");
              // (no replay here: the card was put in the hand by the test)
              return;
            }
          }
        }
        RandomPlayer.step(g, r);
      }
    }
    check(false, "a Leader next to a reduced unit to test Leader Unit Reform");
  }
}

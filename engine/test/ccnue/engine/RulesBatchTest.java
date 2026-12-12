// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;
import ccue.engine.Side;
import ccnue.engine.Board.Hex;
import ccnue.engine.Board.Terrain;
import ccnue.engine.Types.*;

/**
 * The rules batch of 10 Nov 2026 (option RULES_1110B, new games), against legacy games:
 * <ul>
 * <li>#166: cancelling a unit's order by override, then ordering it again, leaves the game in its phase with the unit
 *     under the same card (it used to end the phase, and with the last unit the turn, when nothing else could act).</li>
 * <li>#167: hand corrections by override: draw a card, or discard one at random (Command or Tactician cards).</li>
 * <li>#171: a lone Leader is offered retreat paths through enemy units (Leader Escape) only when every retreat is blocked;
 *     a lone enemy Leader may be passed (no dice).</li>
 * <li>#23: Tactician cards by their own text in every sequence: Hold the Line Leader for the cavalry charged back by
 *     Charge if Charged (a check: the module already did so).</li>
 * </ul>
 */
public class RulesBatchTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static String text(String code) { for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) return t; throw new IllegalStateException(code); }
  static Game start(String code, long seed, boolean fixed, String... opts) {
    Game g = new Game(Scenario.parse(text(code)), new Random(seed));
    Set<String> o = new TreeSet<>(Arrays.asList(opts));
    if (fixed) g.start(o); else { Game.legacyStart = true; try { g.start(o); } finally { Game.legacyStart = false; } }
    return g;
  }
  static Action override(Game g, String... args) {
    List<String> l = new ArrayList<>(); l.add(g.active().name()); l.addAll(Arrays.asList(args)); l.add("test");
    return new Action(Action.Type.OVERRIDE, l.toArray(new String[0]));
  }

  // ------------------------------------------------------------------ #166

  /** Rolica, Bayonet Charge on one infantry unit: cancel its order and order it again in the movement phase. */
  static void cancelOneUnit() {
    for (boolean fixed : new boolean[] { true, false }) {
      Game g = start(Scenario.parse(Scenario.ROLICA).code, 4, fixed);
      check(g.option(Game.RULES_1110B) == fixed, "RULES_1110B " + fixed);
      EngineTest.playCard(g, Card.BAYONET_CHARGE);
      Piece inf = null;
      for (Integer id : g.decision().pieces) { Piece p = g.piece(id); if (p.arm() == Arm.INFANTRY && !p.inSquare()) { inf = p; break; } }
      g.apply(new Action(Action.Type.ORDER, String.valueOf(inf.id)));
      g.apply(new Action(Action.Type.ORDERS_DONE));
      check(g.decision().kind == Decision.Kind.MOVE, "movement phase");
      g.apply(override(g, "ORDERED", String.valueOf(inf.id), "0"));
      if (fixed) {
        check(g.decision().kind == Decision.Kind.MOVE && g.phase == Game.Phase.MOVE, "cancelled: still the movement phase (" + g.decision().kind + ")");
        g.apply(override(g, "ORDERED", String.valueOf(inf.id), "1"));
        check(g.decision().kind == Decision.Kind.MOVE && g.decision().pieces.contains(inf.id), "ordered again: it may move");
        check(g.cardFor(inf) == Card.BAYONET_CHARGE && g.moveAllowance(inf) == 2, "under Bayonet Charge again: " + g.cardFor(inf) + " move " + g.moveAllowance(inf));
      } else check(g.phase != Game.Phase.MOVE, "legacy: the movement phase ended at once (" + g.phase + ")");
    }
  }

  /** Random games (standard and EPIC): at every movement and combat decision, cancel the first ordered unit's order and
   *  order it again; the game stays where it was and the unit keeps its card. */
  static void cancelReorderSoak() {
    for (String code : new String[] { "EPIC15", Scenario.parse(Scenario.ROLICA).code }) {
      for (boolean fixed : new boolean[] { true, false }) {
        int n = 0, moved = 0;
        for (long seed = 1; seed <= 3; seed++) {
          Game g = start(code, seed, fixed); Random r = new Random(seed);
          for (int step = 0; step < 2500 && g.phase != Game.Phase.OVER; step++) {
            Decision d = g.decision();
            if (d != null && GameCopy.copyable(g) && (d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT)) {
              for (Piece p : g.own(g.active())) if (p.ordered && !p.isLeader()) {
                Game c = GameCopy.copy(g, new Random(1)); c.options.clear(); c.options.addAll(g.options); Piece q = c.piece(p.id);
                Card before = c.cardFor(q); Card eff = c.effective;
                c.apply(override(c, "ORDERED", String.valueOf(q.id), "0"));
                c.apply(override(c, "ORDERED", String.valueOf(q.id), "1"));
                n++;
                boolean same = c.decision().kind == d.kind && c.cardFor(q) == before && c.effective == eff;
                if (fixed) check(same, code + " seed " + seed + ": " + d.kind + " " + q + " " + before + " -> " + c.decision().kind + " " + c.cardFor(q));
                else if (!same) moved++;
                break;
              }
            }
            RandomPlayer.step(g, r);
          }
        }
        check(n > 50, code + " cases " + n);
        if (!fixed) check(moved > 0, code + " legacy: some overrides moved the game on (" + moved + ")");
        System.out.println("#166 " + code + (fixed ? " new" : " legacy") + ": " + n + " cancel and re-order cases" + (fixed ? "" : ", game moved on " + moved));
      }
    }
  }

  // ------------------------------------------------------------------ #167

  static boolean refused(Game g, Action a) { try { g.apply(a); return false; } catch (IllegalArgumentException e) { return true; } }
  /** Hand corrections: draw a card, or discard one at random (Command or Tactician); logged, replayed identically; not in
   *  a competitive game, no Tactician card without the GMT deck. */
  static void handCorrections() {
    Game g = start(Scenario.parse(Scenario.ROLICA).code, 5, true, "DECK:GMT90");
    for (Side s : Side.values()) {
      int h = g.hands.get(s).size(), d = g.deck.size(), x = g.discard.size(), th = g.tacHands.get(s).size(), td = g.tacDiscard.size();
      int ov = g.overrides;
      g.apply(override(g, "DRAW", s.name()));
      check(g.hands.get(s).size() == h + 1 && g.deck.size() == d - 1, s + " draws a Command card");
      g.apply(override(g, "DISCARD", s.name()));
      check(g.hands.get(s).size() == h && g.discard.size() == x + 1, s + " discards a Command card at random");
      g.apply(override(g, "DRAW", s.name(), "TAC"));
      check(g.tacHands.get(s).size() == th + 1, s + " draws a Tactician card");
      g.apply(override(g, "DISCARD", s.name(), "TAC"));
      check(g.tacHands.get(s).size() == th && g.tacDiscard.size() == td + 1 && g.tacOwner.get(s).size() == g.tacHands.get(s).size(), s + " discards a Tactician card at random");
      check(g.overrides == ov + 4, "each correction counts as an override");
    }
    Game r = Game.replay(g.scenario, g.encodedHistory());
    for (Side s : Side.values()) check(r.hands.get(s).equals(g.hands.get(s)) && r.tacHands.get(s).equals(g.tacHands.get(s)), "replayed: " + s + " hands the same");
    check(r.discard.equals(g.discard) && r.tacDiscard.equals(g.tacDiscard), "replayed: discards the same");
    // an empty hand has nothing to discard
    { Side s = Side.TOP; g.hands.get(s).clear(); check(refused(g, override(g, "DISCARD", s.name())), "no discard from an empty hand"); }
    // (a game of the RULES_1110B batch; ANSWERS_1110 allows them by agreement: AnswersTest. A refusal replays the game,
    // which brings the option back, so each refusal is checked on a game of its own)
    for (String op : new String[] { "DRAW", "DISCARD" }) {
      Game c = start(Scenario.parse(Scenario.ROLICA).code, 5, true, "DECK:GMT90", "COMPETITIVE");
      c.options.remove(Game.ANSWERS_1110);
      check(refused(c, override(c, op, "TOP")), op + ": not in a competitive game");
    }
    Game b = start(Scenario.parse(Scenario.ROLICA).code, 5, true);
    check(refused(b, override(b, "DRAW", "TOP", "TAC")), "no Tactician card without the GMT deck");
    check(!refused(b, override(b, "DRAW", "TOP")), "the base deck: a Command card");
  }

  // ------------------------------------------------------------------ #171

  /** A lone Leader's retreat, with an enemy unit placed on one of the hexes behind him (and, in a second pass, a lone enemy
   *  Leader), on every hex of the Rolica battlefield: new games offer a path through the enemy only when every retreat is
   *  blocked by it; legacy games offer them all. */
  static void leaderRetreat() {
    int dropped = 0, blockedAll = 0, through = 0, positions = 0;
    for (boolean ldrBlock : new boolean[] { false, true }) {
      Game g = start(Scenario.parse(Scenario.ROLICA).code, 6, true);
      g.options.remove(Game.ANSWERS_1110);   // the RULES_1110B handling (ANSWERS_1110 lets the player choose: AnswersTest)
      Piece l = null; for (Piece p : g.pieces) if (p.isLeader() && p.side == Side.TOP && p.hex != null) { l = p; break; }
      Piece eu = null, el = null;
      for (Piece p : g.pieces) if (p.side == Side.BOTTOM && p.hex != null) { if (p.isLeader()) { if (el == null) el = p; } else if (eu == null) eu = p; }
      Piece blocker = ldrBlock ? el : eu;
      Hex lh = l.hex, bh = blocker.hex;
      for (Hex h : g.board.allHexes()) {
        if (g.board.isBaseline(h, Side.TOP) || g.unitAt(h) != null || (g.leaderAt(h) != null && g.leaderAt(h) != l)) continue;
        List<Hex> rear = g.board.rearNeighbours(h, Side.TOP);
        if (rear.isEmpty()) continue;
        Hex b = rear.get(0);
        if (g.unitAt(b) != null || (g.leaderAt(b) != null && g.leaderAt(b) != blocker) || g.impassable(b, l)) continue;
        // a second blocker: every hex behind him held by enemy units (or lone Leaders) when there are two and they are free
        l.hex = h; blocker.hex = b;
        Combat.LeaderRetreatProc lr = new Combat.LeaderRetreatProc(l.id, Side.BOTTOM);
        boolean[] offN = new boolean[1], offL = new boolean[1];
        Map<Hex, List<Hex>> nw = lr.paths(g, l, offN);
        g.options.remove(Game.RULES_1110B);
        Map<Hex, List<Hex>> old = lr.paths(g, l, offL);
        g.options.add(Game.RULES_1110B);
        positions++;
        boolean clean = false;
        for (List<Hex> p : old.values()) if (Combat.LeaderRetreatProc.blocked(g, p, l) == 0) clean = true;
        for (Map.Entry<Hex, List<Hex>> e : nw.entrySet()) {
          if (clean) check(Combat.LeaderRetreatProc.blocked(g, e.getValue(), l) == 0, "a clean retreat exists: no path through the enemy (" + h + " -> " + e.getKey() + " via " + e.getValue() + ")");
          if (!old.containsKey(e.getKey())) { check(ldrBlock, "only a lone enemy Leader opens a new destination (" + h + " -> " + e.getKey() + ")"); through++; }
        }
        for (Map.Entry<Hex, List<Hex>> e : old.entrySet()) {
          boolean dirty = Combat.LeaderRetreatProc.blocked(g, e.getValue(), l) > 0;
          if (!dirty) check(nw.containsKey(e.getKey()), "every clean destination kept (" + h + " -> " + e.getKey() + ")");
          else if (clean) { check(!nw.containsKey(e.getKey()), "dropped: " + e.getKey()); dropped++; }
          else if (!ldrBlock) check(nw.containsKey(e.getKey()), "all blocked: the escape is still offered (" + e.getKey() + ")");
        }
        if (!clean && !old.isEmpty()) blockedAll++;
        l.hex = lh; blocker.hex = bh;
      }
    }
    check(positions > 100 && dropped > 0 && through > 0, "#171 coverage: positions " + positions + ", paths through the enemy dropped " + dropped + ", through a lone Leader " + through + ", all blocked " + blockedAll);
    System.out.println("#171: positions " + positions + ", paths through the enemy dropped " + dropped + ", new paths through a lone enemy Leader " + through + ", all blocked " + blockedAll);
    // every way back held by enemy units: he escapes through them as before
    {
      Game g = start(Scenario.parse(Scenario.ROLICA).code, 6, true);
      Piece l = null; for (Piece p : g.pieces) if (p.isLeader() && p.side == Side.TOP && p.hex != null) { l = p; break; }
      List<Piece> en = new ArrayList<>(); for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader() && p.hex != null) en.add(p);
      int done = 0;
      for (Hex h : g.board.allHexes()) {
        if (done > 0 || h.r < 4 || g.unitAt(h) != null || g.leaderAt(h) != null) continue;
        List<Hex> rear = g.board.rearNeighbours(h, Side.TOP);
        if (rear.size() != 2) continue;
        boolean free = true; for (Hex r : rear) if (g.unitAt(r) != null || g.leaderAt(r) != null || g.impassable(r, l)) free = false;
        if (!free) continue;
        Hex lh = l.hex, a0 = en.get(0).hex, a1 = en.get(1).hex;
        l.hex = h; en.get(0).hex = rear.get(0); en.get(1).hex = rear.get(1);
        Map<Hex, List<Hex>> nw = new Combat.LeaderRetreatProc(l.id, Side.BOTTOM).paths(g, l, new boolean[1]);
        check(!nw.isEmpty(), "all blocked at " + h + ": escape paths offered");
        for (List<Hex> p : nw.values()) check(Combat.LeaderRetreatProc.enemyCount(g, p, l) > 0, "all blocked: each path is an escape");
        l.hex = lh; en.get(0).hex = a0; en.get(1).hex = a1; done++;
      }
      check(done == 1, "all-blocked case found");
    }
  }

  // ------------------------------------------------------------------ #23

  /**
   * Each Tactician card is offered by its own text, in every sequence (Mark, 9 Nov 2026): during Charge if Charged the
   * unit attacked by the counter-charge (the attacking cavalry) may play Hold the Line Leader after the dice are rolled.
   * The defender, who played Charge if Charged on its unit, has used that unit's card for the turn (one card per unit per
   * turn by each side, 5 Nov 2026), so it is offered no other.
   */
  static void cardTiming() {
    int offered = 0, played = 0, cic = 0;
    for (long seed = 1; seed <= 300 && played < 5; seed++) {
      Game g = start(Scenario.parse(Scenario.ROLICA).code, seed, true, "DECK:GMT90");
      Side me = g.active(), op = me.other();
      Piece a = null, d = null, ldr = null;
      for (Piece p : g.pieces) if (p.hex != null && !p.isLeader() && p.arm() == Arm.CAVALRY) { if (p.side == me && a == null) a = p; if (p.side == op && d == null) d = p; }
      for (Piece p : g.pieces) if (p.hex != null && p.isLeader() && p.side == me && g.unitAt(p.hex) == null) { ldr = p; break; }
      if (a == null || d == null || ldr == null) throw new IllegalStateException("Rolica: no cavalry or lone Leader");
      // three clear hexes: d, a next to it, the Leader next to a (not next to d)
      Hex hd = null, ha = null, hl = null;
      search:
      for (Hex x : g.board.allHexes()) {
        if (!free(g, x, a, d, ldr) || g.board.isBaseline(x, op) || g.board.isBaseline(x, me)) continue;
        for (Hex y : g.board.neighbours(x)) {
          if (!free(g, y, a, d, ldr) || g.board.isBaseline(y, me)) continue;
          for (Hex z : g.board.neighbours(y)) if (!z.equals(x) && free(g, z, a, d, ldr) && Board.distance(z, x) == 2) { hd = x; ha = y; hl = z; break search; }
        }
      }
      for (Piece p : g.pieces) if (p != a && p != d && p != ldr && p.hex != null && (Board.distance(p.hex, hd) <= 2 || Board.distance(p.hex, ha) <= 2)) { p.hex = null; p.gone = true; }   // a quiet corner
      d.hex = hd; a.hex = ha; ldr.hex = hl;
      EngineTest.tacHand(g, op, Tactician.CHARGE_IF_CHARGED, Tactician.BATTLE_BACK_BONUS);
      EngineTest.tacHand(g, me, Tactician.HOLD_THE_LINE_LEADER);
      g.effective = g.played = Card.PROBE_CENTER; a.ordered = true; g.phase = Game.Phase.COMBAT; g.combatDecision();
      if (!g.decision().pieces.contains(a.id)) continue;
      g.apply(new Action(Action.Type.ATTACK, String.valueOf(a.id), hd.toString()));
      boolean sawCic = false;
      for (int step = 0; step < 40 && g.phase == Game.Phase.COMBAT; step++) {
        Decision dc = g.decision();
        if (dc.kind == Decision.Kind.COMBAT) break;
        if (dc.kind == Decision.Kind.RESPOND && dc.side == op && dc.options.contains("TAC:CHARGE_IF_CHARGED")) { g.apply(new Action(Action.Type.RESPOND, "TAC:CHARGE_IF_CHARGED")); sawCic = true; cic++; continue; }
        if (dc.kind == Decision.Kind.IGNORE_FLAGS && dc.pieces.contains(a.id) && sawCic) {
          check(dc.options.contains("HOLD_THE_LINE_LEADER"), "Charge if Charged: the attacker may play Hold the Line Leader " + dc.options);
          offered++;
          int turn = g.turn;
          g.apply(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(dc.max)));
          boolean spent = g.tacDiscard.contains(Tactician.HOLD_THE_LINE_LEADER);   // (not when the flags could all be ignored anyway)
          if (spent) played++;
          if (g.turn == turn) check(spent == !Tactics.free(g, a), "Hold the Line Leader, when played, uses the unit's card for the turn");   // (the turn may have ended with the combat)
          continue;
        }
        if (dc.kind == Decision.Kind.IGNORE_FLAGS && dc.pieces.contains(d.id)) check(!dc.options.contains("HOLD_THE_LINE_LEADER"), "the defender's unit already had Charge if Charged");
        if (dc.kind == Decision.Kind.BATTLE_BACK && dc.pieces.contains(d.id)) check(!dc.options.contains("BB:TAC:BATTLE_BACK_BONUS"), "no second card on the defender's unit");
        RandomPlayer.step(g, new Random(seed * 7 + step));
      }
    }
    check(cic > 0 && offered > 0 && played > 0, "#23 coverage: Charge if Charged " + cic + ", Hold the Line offered " + offered + ", played " + played);
    System.out.println("#23: Charge if Charged " + cic + " times; the attacker offered Hold the Line Leader " + offered + " times, played it " + played);
  }
  static boolean free(Game g, Hex h, Piece... mine) {
    if (h == null || g.board.terrain(h) != Terrain.CLEAR) return false;
    Piece u = g.unitAt(h), l = g.leaderAt(h);
    return (u == null || Arrays.asList(mine).contains(u)) && (l == null || Arrays.asList(mine).contains(l));
  }

  public static void main(String[] a) {
    cancelOneUnit();
    cancelReorderSoak();
    handCorrections();
    leaderRetreat();
    cardTiming();
    System.out.println(fails == 0 ? "RulesBatchTest ALL OK (" + checks + " checks)" : "RulesBatchTest FAILURES: " + fails);
    if (fails > 0) System.exit(1);
  }
}

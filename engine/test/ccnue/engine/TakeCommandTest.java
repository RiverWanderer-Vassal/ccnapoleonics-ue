// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;
import ccue.engine.Side;
import ccnue.engine.Board.Hex;
import ccnue.engine.Decision.Kind;

/**
 * Take Command, Mark's answers of 10 Nov 2026 (#181), option TC_1110 (new games; earlier games replay as they were):
 * <ol>
 * <li>A lone Leader may be one of the linked hexes (the card's bicorne).</li>
 * <li>A Leader of Honor (a scenario honor line, with or without Inspired Tacticians) commands up to 4 hexes; others 3.</li>
 * <li>Ordering a Leader to detach costs one order, whether he moves or stays: under Take Command a Leader ordered in a
 *     hex whose unit is ordered too counts as one more order, and is ordered to detach; under a section card, as before.</li>
 * </ol>
 * Run: java -cp <classes> ccnue.engine.TakeCommandTest (ALL OK).
 */
public class TakeCommandTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static final boolean[] BOTH = { true, false };

  /** Rolica, GMT deck, British to play; on: TC_1110 (a new game), else as a game without it. */
  static Game game(boolean on) {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(5));
    g.start(new TreeSet<>(Arrays.asList("DECK:GMT90")));
    if (!on) g.options.remove(Game.TC_1110);
    check(g.option(Game.TC_1110) == on, "option TC_1110 " + on);
    EngineTest.tacHand(g, Side.TOP); EngineTest.tacHand(g, Side.BOTTOM);
    return g;
  }
  static Piece at(Game g, String h) { return EngineTest.at(g, h); }
  static boolean order(Game g, Piece p) {
    try { g.apply(new Action(Action.Type.ORDER, String.valueOf(p.id))); return true; } catch (IllegalArgumentException e) { return false; }
  }
  /** Orders units of the chain, one at a time, until the card allows no more; returns how many were ordered. */
  static int fill(Game g) {
    int n = 0;
    for (boolean more = true; more; ) {
      more = false;
      if (g.decision().kind != Kind.ORDER || g.decision().max <= 0) break;
      for (int id : new ArrayList<>(g.decision().pieces)) { Piece p = g.piece(id); if (!p.ordered && !p.isLeader() && order(g, p)) { n++; more = true; break; } }
    }
    return n;
  }
  static Hex emptyNextTo(Game g, Hex h) { for (Hex n : g.board.neighbours(h)) if (g.unitAt(n) == null && g.leaderAt(n) == null && !g.impassable(n, g.leaderAt(Board.parse("11,2")))) return n; return null; }

  public static void main(String[] a) {
    for (boolean on : BOTH) {
      // 2. the command's size: 3 hexes; a Leader of Honor 4 (TC_1110)
      for (boolean honor : BOTH) {
        Game g = game(on);
        Piece w = g.leaderAt(Board.parse("6,1"));
        if (honor) g.scenario.honors.add(new String[] { "TOP", w.name, null, null, null });
        check(g.leaderOfHonor(w) == honor, "Wellesley a Leader of Honor: " + honor);
        EngineTest.playCard(g, Card.TAKE_COMMAND_ANY);
        check(order(g, w), "Take Command issued to Wellesley");
        int n = fill(g);
        int want = honor && on ? 4 : 3;
        check(n == want, "2. " + (honor ? "a Leader of Honor" : "a Leader") + " commands " + want + " hexes (" + on + "), got " + n);
      }
      // 1. a lone Leader as one of the linked hexes
      { Game g = game(on);
        Piece w = g.leaderAt(Board.parse("6,1")), fe = g.leaderAt(Board.parse("11,2"));
        Hex spot = emptyNextTo(g, Board.parse("6,2"));
        fe.hex = spot;
        EngineTest.playCard(g, Card.TAKE_COMMAND_ANY);
        order(g, w);
        check(order(g, at(g, "6,2")), "1. 6,2 linked to Wellesley");
        check(g.decision().pieces.contains(fe.id) && order(g, fe), "1. a lone Leader next to it may be a linked hex (" + on + ")");
        check(fe.ordered && Orders.tcHexes(g).contains(spot), "1. ... and is one of the hexes");
      }
      // 3. Take Command: a Leader detaching from an ordered unit costs one order, and is ordered to detach
      { Game g = game(on);
        Piece w = g.leaderAt(Board.parse("6,1")), tr = g.leaderAt(Board.parse("1,2"));
        Piece u = at(g, "6,2"); tr.hex = u.hex;   // Trant attached to the unit at 6,2, next to Wellesley
        EngineTest.playCard(g, Card.TAKE_COMMAND_ANY);
        order(g, w);
        check(order(g, u), "3. 6,2 ordered");
        int before = g.decision().max;
        check(order(g, tr), "3. Trant may be ordered too");
        int after = g.decision().max;
        check(before - after == (on ? 1 : 0), "3. ordering Trant to detach " + (on ? "costs one order" : "was free") + " (" + on + "): " + before + " -> " + after);
        check(tr.detachOrdered == on, "3. Trant is ordered to detach (" + on + ")");
        check(Orders.tcUsed(g) == (on ? 2 : 1), "3. the command has used " + (on ? "2 orders" : "1 hex") + ", got " + Orders.tcUsed(g));
        // he may stay where he is while his unit moves away
        g.apply(new Action(Action.Type.ORDERS_DONE)); EngineTest.pass(g);
        if (on && g.decision().kind == Kind.MOVE) {
          Hex from = u.hex, to = null;
          for (Map.Entry<Hex, Integer> e : g.reachable(u).entrySet()) if (g.unitAt(e.getKey()) == null && g.leaderAt(e.getKey()) == null) { to = e.getKey(); break; }
          if (to != null) { g.apply(new Action(Action.Type.MOVE, String.valueOf(u.id), to.toString())); check(tr.hex.equals(from) && u.hex.equals(to), "3. the unit moves away, Trant stays (one order each)"); }
        }
      }
      // 3. section card: ordering an attached Leader to detach is one order, his unit a second (as before)
      { Game g = game(on);
        Piece u = at(g, "6,2"), tr = g.leaderAt(Board.parse("1,2")); tr.hex = u.hex;
        EngineTest.playCard(g, Card.PROBE_CENTER);
        int m0 = g.decision().max;
        check(order(g, tr) && tr.detachOrdered, "3. Probe Center: Trant ordered to detach");
        check(g.decision().max == m0 - 1, "3. ... one order (" + on + ")");
        check(order(g, u) && g.decision().max == m0 - 2, "3. ... and his unit a second (" + on + ")");
      }
    }
    System.out.println(checks + " checks, " + fails + " failed");
    System.out.println(fails == 0 ? "ALL OK" : "FAILED");
    if (fails > 0) System.exit(1);
  }
}

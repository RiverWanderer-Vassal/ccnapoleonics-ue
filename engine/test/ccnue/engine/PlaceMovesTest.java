// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;
import ccue.engine.Msg;
import ccnue.engine.Board.Hex;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;

/**
 * #164 (Mark, 10 Nov 2026), new games against legacy:
 * <ul>
 * <li>PLACE_MOVES: a unit placed by umpire override in its own movement phase has moved there (the Friedland Light
 *     Infantry placed 3 hexes on fired with its standing dice); placed back on the hex it started the turn from, it
 *     has not moved.</li>
 * <li>A unit with Light Infantry Skirmish on it still fires after an override placement, with its moving dice, within the
 *     card's 3 hexes.</li>
 * <li>LIS_MOVE: Light Infantry Skirmish may be played in the movement phase, and in the combat phase until the first
 *     combat of the turn.</li>
 * </ul>
 */
public class PlaceMovesTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static Game atMove(boolean fixed) {
    Game g;
    if (fixed) g = EngineTest.rolica(4);
    else { Game.legacyStart = true; try { g = EngineTest.rolica(4); } finally { Game.legacyStart = false; } }
    EngineTest.playCard(g, Card.PROBE_CENTER);
    g.apply(new Action(Action.Type.ORDER, String.valueOf(EngineTest.at(g, "5,2").id)));
    g.apply(new Action(Action.Type.ORDERS_DONE));
    return g;
  }
  static Hex emptyAt(Game g, Hex from, int dist, Piece p) {
    for (Hex h : g.board.allHexes()) if (Board.distance(from, h) == dist && g.unitAt(h) == null && g.leaderAt(h) == null && !g.impassable(h, p)) return h;
    return null;
  }
  static void place(Game g, Piece p, Hex h) { g.apply(new Action(Action.Type.OVERRIDE, g.active().name(), "PLACE", String.valueOf(p.id), h.toString(), "moved by hand")); }

  /** A GMT-deck game in its movement phase with an ordered Light Infantry unit of the side on turn and Light Infantry
   *  Skirmish in hand. */
  static Game lisGame(boolean fixed) {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(7));
    if (fixed) g.start(new TreeSet<>(Arrays.asList("DECK:GMT90")));
    else { Game.legacyStart = true; try { g.start(new TreeSet<>(Arrays.asList("DECK:GMT90"))); } finally { Game.legacyStart = false; } }
    EngineTest.tacHand(g, g.active(), Tactician.LIGHT_INFANTRY_SKIRMISH);
    Piece li = light(g);
    li.ordered = true; g.phase = Game.Phase.MOVE; g.moveDecision();
    return g;
  }
  static Piece light(Game g) { for (Piece p : g.pieces) if (!p.isLeader() && !p.gone && p.hex != null && p.side == g.active() && p.type.is(Trait.LIGHT_INF)) return p; return null; }
  static Piece enemy(Game g) { for (Piece p : g.pieces) if (!p.isLeader() && !p.gone && p.hex != null && p.side != g.active()) return p; return null; }
  static boolean movingDice(Game g, Piece p) {
    List<Object> why = new ArrayList<>(); Combat.dice(g, p, p.hex, enemy(g).hex, false, true, why);
    for (Object o : why) if (o instanceof Msg && ((Msg) o).key.equals("why.movedHalf")) return true;
    return false;
  }

  public static void main(String[] a) {
    // 1. override placements count as moves; back on the start hex, not
    for (boolean fixed : new boolean[] { true, false }) {
      Game g = atMove(fixed);
      check(g.option(Overrides.PLACE_MOVES) == fixed, "option PLACE_MOVES " + fixed);
      check(g.decision().kind == Kind.MOVE, "movement phase (" + fixed + ")");
      Piece p = EngineTest.at(g, "5,2"), other = EngineTest.at(g, "7,2");
      check(p.ordered && p.arm() == Arm.INFANTRY && !p.isLeader(), "5,2: ordered infantry");
      Hex start = p.hex, to = emptyAt(g, start, 2, p);
      place(g, p, to);
      check(p.hex.equals(to), "placed (" + fixed + ")");
      check(p.moved == (fixed ? 2 : 0), "moved 2 hexes counted (" + fixed + "): " + p.moved);
      check(Combat.rangedAllowed(g, p) == !fixed, "infantry placed 2 hexes on may not fire (" + fixed + ")");
      Hex on = emptyAt(g, to, 1, p);
      place(g, p, on);
      check(p.moved == (fixed ? 3 : 0), "a second placement adds its hexes (" + fixed + "): " + p.moved);
      place(g, p, start);
      check(p.hex.equals(start) && p.moved == 0 && !p.moveDone, "placed back on its start hex: not moved (" + fixed + "): " + p.moved);
      check(Combat.rangedAllowed(g, p), "back on its start hex it may fire (" + fixed + ")");
      // a unit not ordered is only placed
      Hex o2 = emptyAt(g, other.hex, 1, other);
      place(g, other, o2);
      check(!other.ordered && other.moved == 0, "an unordered unit is only placed (" + fixed + ")");
    }
    // a unit that moved, then placed back where it started the turn, has not moved
    { Game g = EngineTest.rolica(4); EngineTest.playCard(g, Card.PROBE_CENTER);   // two units ordered: the phase goes on after one moves
      g.apply(new Action(Action.Type.ORDER, String.valueOf(EngineTest.at(g, "5,2").id)));
      g.apply(new Action(Action.Type.ORDER, String.valueOf(EngineTest.at(g, "6,2").id)));
      g.apply(new Action(Action.Type.ORDERS_DONE));
      Piece p = EngineTest.at(g, "5,2"); Hex start = p.hex;
      Hex to = null; for (Map.Entry<Hex, Integer> e : g.reachable(p).entrySet()) if (e.getValue() == 1) { to = e.getKey(); break; }
      g.apply(new Action(Action.Type.MOVE, String.valueOf(p.id), to.toString()));
      check(p.moved == 1 && start.equals(p.turnFrom), "moved 1 from its start hex: moved " + p.moved + " from " + p.turnFrom);
      check(g.decision().kind == Kind.MOVE, "still the movement phase");
      place(g, p, start);
      check(p.moved == 0 && !p.moveDone, "moved, then placed back on its start hex: not moved, got " + p.moved);
    }

    // 2. Light Infantry Skirmish on the unit: it fires after an override placement, with moving dice, up to 3 hexes
    { Game g = lisGame(true); Piece li = light(g);
      check(li != null && g.decision().kind == Kind.MOVE, "Light Infantry ordered, movement phase");
      String o = "TAC:LIGHT_INFANTRY_SKIRMISH:" + li.id;
      check(g.tacDuringMove(g.active()).contains(o), "3. Light Infantry Skirmish offered in the movement phase");
      check(Tactics.inPlace(g, g.active(), li).contains(o), "3. ... and in place on the unit picked up to move");
      g.apply(new Action(Action.Type.RESPOND, o));
      check(li.tac == Tactician.LIGHT_INFANTRY_SKIRMISH && g.tacticianHand(g.active()).isEmpty() && g.decision().kind == Kind.MOVE, "played while moving: on the unit, discarded, still moving");
      check(!g.tacDuringMove(g.active()).contains(o), "not offered twice on the unit");
      Hex start = li.hex, three = emptyAt(g, start, 3, li);
      place(g, li, three);
      check(li.moved == 3, "placed 3 hexes on: moved 3, got " + li.moved);
      check(Combat.rangedAllowed(g, li) && g.battleAllowedAfterMove(li), "2. Light Infantry Skirmish: may fire after the placement");
      check(movingDice(g, li), "2. ... with its moving (halved) dice");
      check(!Combat.meleeAllowed(g, li), "2. ... ranged combat only");
      Hex four = emptyAt(g, start, 4, li);
      place(g, li, start); place(g, li, four);
      check(li.moved == 4 && !Combat.rangedAllowed(g, li), "placed 4 hexes on, beyond the card's 3: may not fire");
    }
    // the legacy game: no play while moving
    { Game g = lisGame(false); Piece li = light(g);
      check(g.tacDuringMove(g.active()).isEmpty(), "legacy: no Light Infantry Skirmish in the movement phase");
      boolean threw = false; try { g.apply(new Action(Action.Type.RESPOND, "TAC:LIGHT_INFANTRY_SKIRMISH:" + li.id)); } catch (IllegalArgumentException e) { threw = true; }
      check(threw && li.tac == null, "legacy: refused");
    }
    // 3. in the combat phase until the turn's first combat
    { Game g = lisGame(true); Piece li = light(g);
      g.phase = Game.Phase.COMBAT; g.decision = g.dec(Kind.COMBAT, g.active(), "prompt.combat", g.active());   // (whether or not it has a target)
      if (g.decision().kind == Kind.COMBAT) {
        String o = "TAC:LIGHT_INFANTRY_SKIRMISH:" + li.id;
        check(g.tacDuringMove(g.active()).contains(o), "3. offered in the combat phase before any combat");
        Piece someone = null; for (Piece p : g.pieces) if (!p.isLeader() && p.side == g.active() && p != li && !p.gone) { someone = p; break; }
        someone.battled = true;
        check(g.tacDuringMove(g.active()).isEmpty(), "3. not offered once the first combat has occurred");
        boolean threw = false; try { g.apply(new Action(Action.Type.RESPOND, o)); } catch (IllegalArgumentException e) { threw = true; }
        check(threw && li.tac == null, "3. refused after the first combat");
      } else check(false, "combat decision expected, got " + g.decision().kind);
    }
    System.out.println(fails == 0 ? "PlaceMovesTest ALL OK (" + checks + " checks)" : "PlaceMovesTest FAILURES: " + fails);
    if (fails > 0) System.exit(1);
  }
}

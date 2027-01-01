// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccue.engine.GameError;
import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Mark's Eylau playtest (R207 Murat's Cavalry Charge, against the computer, 0.1.137, 11 Nov 2026): option FIX_1111C for
 * the engine's rule changes (games begun before it keep what they had); the bots' choices need no option.
 *  1. [t1.2.25] a unit ordered by Leader Bonus Orders under Fire and Hold could not move: a click on it in the order step
 *     took its order back. Its order is the Tactician card's and now cannot be taken back.
 *  2. [t6.5.140] the bot's artillery on hill H7 fired at the French artillery on hill h4 across hill H5, a different hill:
 *     a Hill hex blocks the line of sight between two units on hills unless all three are on one connected hill.
 *  3. [t13.2.293] under Take Command a Leader attached to a unit could not be picked up on his own to detach.
 *  4. [t9.5.199, t12.5.257] the bot attacked from square, uphill, with 0 dice: the bots never choose a battle without
 *     dice; the square's 1 die is never raised by a bonus, while artillery joining it (Combined Arms) adds its own.
 *  5. [t3.4.80] First Strike, then the attack, then the hits, then the Leader casualty check: the engine's order.
 * Run: java -cp &lt;classes&gt; ccnue.engine.Fix1111cTest (ALL OK).
 */
public class Fix1111cTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }

  public static void main(String[] a) {
    lboFireAndHold(); losEylau(); losAid(); takeCommandDetach(); zeroDiceBots(); squareDice(); firstStrikeOrder();
    System.out.println(fail == 0 ? "Fix1111cTest ALL OK (" + pass + ")" : "Fix1111cTest FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }

  /** A small battlefield: BOTTOM French, TOP Russian; GMT 75 deck with the Tactician deck. old: a game begun before FIX_1111C. */
  static Game game(boolean bottomFirst, boolean old, long seed, String body) {
    String sc = "name: Fix1111c\nboard: 13 9\nside: TOP Russian RUSSIAN cards=5" + (bottomFirst ? "" : " first") + "\nside: BOTTOM French FRENCH cards=5"
      + (bottomFirst ? " first" : "") + "\ntactician: TOP 2\ntactician: BOTTOM 2\nbanners: 9\n" + body;
    // without LBO_ORDERING (0.1.159): this test plays Leader Bonus Orders in the window before the orders, as such games
    // do (AnswersTest C1 has the new way)
    Game g = EngineTest.startWithout(Scenario.parse(sc), seed, new HashSet<>(Collections.singleton("DECK:GMT75")), Game.LBO_ORDERING);
    if (old) g.options.remove(Game.FIX_1111C);
    return g;
  }
  static void tac(Game g, Side s, Tactician... t) {
    g.tacHands.get(s).clear(); g.tacOwner.get(s).clear();
    for (Tactician x : t) { g.tacHands.get(s).add(x); g.tacOwner.get(s).add("CIC"); }
  }
  static Piece at(Game g, int c, int r) { return g.unitAt(Board.hex(c, r)); }
  /** Is the order step's action refused? (Asked of the order step itself: the test set the hands by hand, which a
   *  refused action's restore by replay would not reproduce.) */
  static boolean refused(Game g, Action x) { try { Orders.accept(g, x); return false; } catch (GameError e) { return true; } }
  /** Order these pieces (unless the card ordered them already) and finish the orders. */
  static void order(Game g, Piece... ps) {
    if (g.decision().kind != Kind.ORDER) return;
    for (Piece p : ps) if (!p.ordered) g.apply(new Action(Action.Type.ORDER, String.valueOf(p.id)));
    if (g.decision().kind == Kind.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE));
  }
  /** Answer the reaction and Tactician windows with "no" until a decision of this kind comes up (or none). */
  static void until(Game g, Kind k) {
    for (int i = 0; i < 40 && g.decision() != null && g.decision().kind != k; i++) {
      Decision d = g.decision();
      if (d.options.contains("PASS")) g.apply(new Action(Action.Type.RESPOND, "PASS"));
      else if (d.options.contains("NONE")) g.apply(new Action(Action.Type.RESPOND, "NONE"));
      else if (d.kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
      else return;
    }
  }

  // ------------------------------------------------------------------ 1. Leader Bonus Orders under Fire and Hold

  static void lboFireAndHold() {
    for (boolean old : new boolean[] { false, true }) {
      // French Line Infantry within range of a Russian unit, Murat on Heavy Cavalry behind; Fire and Hold, Leader Bonus Orders
      Game g = game(true, old, 7, "unit: BOTTOM FRENCH LN 6,6\nunit: BOTTOM FRENCH LN 8,6\nunit: BOTTOM FRENCH LN 10,6\nunit: BOTTOM FRENCH FA 4,6\nunit: BOTTOM FRENCH LN 2,6\nunit: BOTTOM FRENCH HC 5,8\nleader: BOTTOM FRENCH Murat 5,8\nunit: TOP RUSSIAN LN 6,3\nunit: TOP RUSSIAN LN 9,3\nunit: TOP RUSSIAN LN 2,2\n");
      g.hands.get(Side.BOTTOM).set(0, Card.FIRE_AND_HOLD); tac(g, Side.BOTTOM, Tactician.LEADER_BONUS_ORDERS);
      Piece hc = at(g, 5, 8), ln = at(g, 6, 6);
      g.apply(new Action(Action.Type.PLAY_CARD, "FIRE_AND_HOLD"));
      String lbo = "TAC:LEADER_BONUS_ORDERS:" + hc.id;
      check(g.decision().options.contains(lbo), "LBO offered on Murat's cavalry before the orders (" + g.decision().options + ")");
      g.apply(new Action(Action.Type.RESPOND, lbo));
      if (g.decision().kind != Kind.ORDER) System.out.println("  (after LBO: " + g.decision() + " " + g.log().subList(Math.max(0, g.log().size() - 3), g.log().size()) + ")");
      check(g.decision().kind == Kind.ORDER && hc.ordered && hc.extraOrder, "the Heavy Cavalry is ordered by Leader Bonus Orders");
      check(!g.decision().pieces.contains(hc.id), "its order is not among the order step's pieces");
      boolean no = refused(g, new Action(Action.Type.UNORDER, String.valueOf(hc.id)));
      if (old) { check(!no && !hc.ordered, "game begun before FIX_1111C: the click took the LBO order back, as in Mark's game"); continue; }
      check(no && hc.ordered, "FIX_1111C: the Leader Bonus Order cannot be taken back in the order step");
      g.apply(new Action(Action.Type.ORDER, String.valueOf(ln.id)));
      g.apply(new Action(Action.Type.ORDERS_DONE));
      until(g, Kind.MOVE);
      Decision d = g.decision();
      check(d.kind == Kind.MOVE && d.pieces.contains(hc.id) && !d.pieces.contains(ln.id), "Fire and Hold: the LBO unit moves, the card's unit does not (" + d + ")");
      check(Combat.meleeAllowed(g, hc) && g.cardFor(hc) == null, "the LBO unit has no Fire and Hold restriction or bonus");
    }
  }

  // ------------------------------------------------------------------ 2. Hill line of sight

  /** Mark's game: Russian artillery on H7 (8,3), French artillery on h4 (8,6); H5 (8,5) is a hill of its own group. */
  static void losEylau() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = new Game(ScenarioAnswersTest.scen("R207"), new Random(1)); g.start(new HashSet<>(Collections.singleton("DECK:GMT75")));
      if (old) g.options.remove(Game.FIX_1111C);
      Hex h7 = Board.hex(8, 3), h4 = Board.hex(8, 6), H5 = Board.hex(8, 5);
      check(g.board.coord(h7).equals("H7") && g.board.coord(h4).equals("h4") && g.board.coord(H5).equals("H5"), "R207 hexes as Mark names them");
      check(!Combat.sameHill(g.board, h7, h4) && Combat.sameHill(g.board, H5, h4), "H7 and h4 are different hills; H5 is h4's hill");
      check(Combat.los(g, h7, h4, false) == old, "R207 H7 to h4 across hill H5: " + (old ? "open in a game begun before FIX_1111C" : "blocked (a different hill)"));
      check(Combat.los(g, h4, h7, false) == old, "and back from h4 to H7");
      Piece fa = at(g, 8, 3);
      check(fa != null && fa.arm() == Arm.ARTILLERY, "the Russian Foot Artillery stands on H7 at the start");
    }
  }

  /** The Hill line-of-sight aid (Plateau and same hill): the rule book's diagram, row by row from the top (rows 3 to 7). */
  static void losAid() {
    for (boolean old : new boolean[] { false, true }) {
      String body = "terrain: HILL 5,3 6,3 8,3 9,3 4,4 5,4 8,4 5,5 6,5 6,6\nterrain: FOREST 8,6\nunit: BOTTOM FRENCH FA 6,5\nunit: TOP RUSSIAN LN 1,1\n";
      Game g = game(true, old, 1, body);
      Hex f = Board.hex(6, 5);
      int[][] open = { { 5, 3 }, { 4, 4 }, { 6, 3 }, { 8, 4 }, { 10, 5 }, { 7, 6 }, { 6, 7 }, { 3, 7 } };   // the arrows and "Plateau Effect"
      int[][] shut = { { 3, 3 }, { 4, 3 }, { 10, 3 }, { 3, 4 }, { 9, 4 }, { 3, 5 }, { 4, 5 }, { 3, 6 }, { 9, 6 }, { 7, 7 }, { 8, 7 }, { 9, 7 }, { 10, 7 } };   // "LoS Blocked"
      for (int[] h : open) check(Combat.los(g, f, Board.hex(h[0], h[1]), false), "aid: open to " + g.board.coord(Board.hex(h[0], h[1])) + (old ? " (old)" : ""));
      for (int[] h : shut) check(!Combat.los(g, f, Board.hex(h[0], h[1]), false), "aid: blocked to " + g.board.coord(Board.hex(h[0], h[1])) + (old ? " (old)" : ""));
      // the hill hex marked "LoS Blocked" beyond the hill hex of another group: the fix
      check(Combat.los(g, f, Board.hex(9, 3), false) == old, "aid: the far hill of another group " + (old ? "was seen (before FIX_1111C)" : "is blocked"));
      // same hill (B): two units on one hill see across lower empty ground between them
      Game b = game(true, old, 1, "terrain: HILL 4,6 5,6 6,7 7,7 7,6\nunit: BOTTOM FRENCH FA 4,6\nunit: TOP RUSSIAN LN 1,1\n");
      check(Combat.sameHill(b.board, Board.hex(4, 6), Board.hex(7, 6)) && Combat.los(b, Board.hex(4, 6), Board.hex(7, 6), false), "aid B: same hill, across hill and lower ground");
      // Combined Arms (strict): any hill between blocks, as before
      check(!Combat.los(g, f, Board.hex(5, 3), true), "Combined Arms: the plateau does not open a strict line");
    }
  }

  // ------------------------------------------------------------------ 3. Take Command: the Leader detaches

  static void takeCommandDetach() {
    for (boolean old : new boolean[] { false, true }) {
      // Napoleon on the Foot Artillery at E3 (5,7); Line Infantry next to him at e4 and F3
      Game g = game(true, old, 3, "unit: BOTTOM FRENCH FA 5,7\nleader: BOTTOM FRENCH Napoleon 5,7\nunit: BOTTOM FRENCH LN 6,7\nunit: BOTTOM FRENCH LN 5,6\nunit: TOP RUSSIAN LN 6,3\nunit: TOP RUSSIAN LN 2,2\n");
      g.hands.get(Side.BOTTOM).set(0, Card.TAKE_COMMAND_ANY); tac(g, Side.BOTTOM);
      Piece nap = g.leaderAt(Board.hex(5, 7)), fa = at(g, 5, 7), l1 = at(g, 5, 6);
      g.apply(new Action(Action.Type.PLAY_CARD, "TAKE_COMMAND_ANY"));
      until(g, Kind.ORDER);
      g.apply(new Action(Action.Type.ORDER, String.valueOf(nap.id)));
      check(nap.ordered && fa.ordered && fa.viaLeadership, "Take Command on Napoleon: his unit ordered while he stays with it");
      g.apply(new Action(Action.Type.ORDER, String.valueOf(l1.id)));
      g.apply(new Action(Action.Type.ORDERS_DONE));
      until(g, Kind.MOVE);
      check(g.decision().kind == Kind.MOVE && g.decision().pieces.contains(nap.id), "Napoleon may move");
      check(g.leaderMovesAlone(nap) == !old, "the screen picks Napoleon on his own (detaching): " + (old ? "not before FIX_1111C (Mark's game)" : "yes"));
      check(g.riderOf(fa) == nap, "a move of his unit still carries him");
      Hex to = Board.hex(4, 6);
      check(g.reachable(nap).containsKey(to), "Napoleon can reach d4");
      g.apply(new Action(Action.Type.MOVE, String.valueOf(nap.id), to.toString()));
      check(nap.hex.equals(to) && !fa.ordered && g.unitAt(Board.hex(5, 7)) == fa, "Napoleon detached alone; the Foot Artillery he left is no longer ordered");
    }
  }

  // ------------------------------------------------------------------ 4. 0-dice battles and squares

  /** A Russian Line Infantry unit in square on clear ground at F5 (6,5): French Cuirassiers uphill at e4 (5,6), French
   *  Line Infantry in the open at f4 (6,6) (Mark's game, Russian turn 9). */
  static Game squareGame(boolean withLine, long seed) {
    Game g = game(false, false, seed, "terrain: HILL 5,6\nunit: TOP RUSSIAN LN 6,5\nunit: BOTTOM FRENCH CU 5,6\n" + (withLine ? "unit: BOTTOM FRENCH LN 6,6\n" : "") + "unit: BOTTOM FRENCH LN 12,8\n");
    tac(g, Side.TOP); tac(g, Side.BOTTOM);
    Piece sq = at(g, 6, 5); sq.squareSlot = 1;
    g.hands.get(Side.TOP).set(0, Card.FORWARD);
    g.apply(new Action(Action.Type.PLAY_CARD, "FORWARD"));
    until(g, Kind.ORDER);
    if (g.decision().kind == Kind.ORDER) {   // games before SQ_AUTO (0.1.491): the square is ordered by hand
      g.apply(new Action(Action.Type.ORDER, String.valueOf(sq.id)));   // stays in square
      g.apply(new Action(Action.Type.ORDERS_DONE));
    }   // (new games, SQ_AUTO: the only unit, in square, is ordered for the player)
    until(g, Kind.COMBAT);
    return g;
  }
  static void zeroDiceBots() {
    for (boolean withLine : new boolean[] { true, false }) {
      Game g = squareGame(withLine, 5);
      Piece sq = at(g, 6, 5); Hex hill = Board.hex(5, 6), open = Board.hex(6, 6);
      check(g.decision().kind == Kind.COMBAT && sq.inSquare(), "the square may battle (" + g.decision() + ")");
      check(Combat.targets(g, sq).contains(hill) && Combat.previewDice(g, sq, hill, null) == 0, "the engine offers the uphill Cuirassiers, with 0 dice (a rules question: see the report)");
      if (withLine) check(Combat.previewDice(g, sq, open, null) == 1, "against the Line Infantry in the open: 1 die (the square's maximum)");
      for (int k = 0; k < 2; k++) {
        Action x = k == 0 ? new HeuristicBot().choose(g, new Random(1)) : new LookaheadBot().choose(g, new Random(1));
        String who = k == 0 ? "HeuristicBot" : "LookaheadBot";
        check(!x.core().equals("ATTACK|" + sq.id + "|" + hill), who + ": no 0-dice battle against the uphill Cuirassiers (" + x.core() + ")");
        if (withLine) check(x.core().equals("ATTACK|" + sq.id + "|" + open) || x.type == Action.Type.COMBAT_DONE, who + ": the Line Infantry with its 1 die, or no battle (" + x.core() + ")");
        else check(x.type == Action.Type.COMBAT_DONE, who + ": with only a 0-dice battle, ends combat (" + x.core() + ")");
      }
    }
    Piece one = new Piece(998, Side.BOTTOM, Nation.FRENCH, Types.type(Nation.FRENCH, "LN"), null, Board.hex(1, 1)); one.blocks = 1;
    check(HeuristicBot.value(one, 0) == 0, "a battle without dice is worth nothing, even on a 1-block unit");
  }

  /** The square's dice (Mark: "no bonus die can be added to square inf vs cav and vice versa; can add to the Artillery
   *  in combined arms though"). */
  static void squareDice() {
    // a square against cavalry on clear ground: 1 die, whatever the card (Give Them the Cold Steel would add one)
    Game g = game(false, false, 9, "unit: TOP RUSSIAN LN 6,5\nunit: TOP RUSSIAN FA 6,4\nunit: BOTTOM FRENCH CU 6,6\nunit: BOTTOM FRENCH LN 12,8\n");
    tac(g, Side.TOP); tac(g, Side.BOTTOM);
    Piece sq = at(g, 6, 5), art = at(g, 6, 4), cu = at(g, 6, 6); sq.squareSlot = 1;
    g.hands.get(Side.TOP).set(0, Card.GIVE_THEM_COLD_STEEL);
    g.apply(new Action(Action.Type.PLAY_CARD, "GIVE_THEM_COLD_STEEL"));
    until(g, Kind.COMBAT);
    List<Object> why = new ArrayList<>();
    check(sq.ordered && Combat.previewDice(g, sq, cu.hex, why) == 1, "square vs cavalry with Give Them the Cold Steel: still 1 die (" + why + ")");
    // the cavalry against the square: 1 die however many it has (its own +1 and a Cavalry Charge do not add)
    Game h = game(true, false, 9, "unit: TOP RUSSIAN LN 6,5\nunit: BOTTOM FRENCH CU 6,6\nunit: BOTTOM FRENCH LN 12,8\nunit: TOP RUSSIAN LN 1,1\n");
    tac(h, Side.TOP); tac(h, Side.BOTTOM);
    at(h, 6, 5).squareSlot = 1;
    h.hands.get(Side.BOTTOM).set(0, Card.CAVALRY_CHARGE);
    h.apply(new Action(Action.Type.PLAY_CARD, "CAVALRY_CHARGE"));
    until(h, Kind.ORDER);
    Piece hcu = at(h, 6, 6);
    if (h.decision().kind == Kind.ORDER) { if (!hcu.ordered) h.apply(new Action(Action.Type.ORDER, String.valueOf(hcu.id))); h.apply(new Action(Action.Type.ORDERS_DONE)); }
    until(h, Kind.COMBAT);
    check(hcu.ordered && Combat.previewDice(h, hcu, Board.hex(6, 5), null) == 1, "Cuirassiers with Cavalry Charge against a square: 1 die");
    // Combined Arms with a square: the artillery adds its own dice (and the square keeps its 1)
    Game c = game(false, false, 9, "unit: TOP RUSSIAN LN 6,5\nunit: TOP RUSSIAN FA 7,5\nunit: BOTTOM FRENCH CU 6,6\nunit: BOTTOM FRENCH LN 12,8\n");
    tac(c, Side.TOP); tac(c, Side.BOTTOM);
    Piece csq = at(c, 6, 5), cart = at(c, 7, 5); csq.squareSlot = 1;
    c.hands.get(Side.TOP).set(0, Card.FORWARD);
    c.apply(new Action(Action.Type.PLAY_CARD, "FORWARD"));
    until(c, Kind.ORDER);
    if (c.decision().kind == Kind.ORDER) {   // games before SQ_AUTO (0.1.491); new games order both for the player
      if (!csq.ordered) c.apply(new Action(Action.Type.ORDER, String.valueOf(csq.id)));
      if (!cart.ordered) c.apply(new Action(Action.Type.ORDER, String.valueOf(cart.id)));
      c.apply(new Action(Action.Type.ORDERS_DONE));
    }
    until(c, Kind.COMBAT);
    Hex t = Board.hex(6, 6);
    List<Integer> ca = Combat.combinedArmsCandidates(c, csq, t);
    int artDice = Combat.previewDice(c, cart, t, null);
    check(ca.contains(cart.id) && artDice > 0, "the artillery may join the square's melee (Combined Arms) with " + artDice + " dice");
    check(Combat.meleeDiceWith(c, csq, t, ca) == 1 + artDice, "square + artillery: the square's 1 die and the artillery's " + artDice + " (" + Combat.meleeDiceWith(c, csq, t, ca) + ")");
    check(art.arm() == Arm.ARTILLERY, "setup");
  }

  // ------------------------------------------------------------------ 5. First Strike, the attack, the Leader check

  /** Mark's game, French turn 3: Horse Artillery attacks Line Infantry with Sacken; the Russians play First Strike. The
   *  engine: the First Strike roll, then the attacker's roll, its hits taken, and only then the Leader casualty check. */
  static void firstStrikeOrder() {
    int seen = 0;
    for (long seed = 1; seed < 400 && seen < 3; seed++) {
      Game g = game(true, false, seed, "unit: TOP RUSSIAN LN 6,5\nleader: TOP RUSSIAN Sacken 6,5\nunit: BOTTOM FRENCH HA 6,6\nunit: BOTTOM FRENCH LN 12,8\nunit: TOP RUSSIAN LN 1,1\n");
      tac(g, Side.TOP); tac(g, Side.BOTTOM);
      Piece ha = at(g, 6, 6), ln = at(g, 6, 5);
      g.hands.get(Side.BOTTOM).set(0, Card.FORWARD); g.hands.get(Side.TOP).set(0, Card.FIRST_STRIKE);
      g.apply(new Action(Action.Type.PLAY_CARD, "FORWARD"));
      until(g, Kind.ORDER);
      order(g, ha);
      until(g, Kind.COMBAT);
      if (g.decision().kind != Kind.COMBAT) continue;
      g.apply(new Action(Action.Type.ATTACK, String.valueOf(ha.id), ln.hex.toString()));
      Decision d = g.decision();
      if (d == null || !d.options.contains("FIRST_STRIKE")) continue;
      int before = g.log().size(), blocks = ln.blocks;
      g.apply(new Action(Action.Type.RESPOND, "FIRST_STRIKE"));
      d = g.decision();
      if (d == null || d.kind != Kind.LEADER_CHECK || ha.gone || ln.gone) continue;   // the case: hits on the unit, Sacken to check
      seen++;
      List<String> l = g.log().subList(before, g.log().size());
      int fs = -1, att = -1, loss = -1;
      for (int i = 0; i < l.size(); i++) { String s = l.get(i); if (fs < 0 && s.contains("battles first")) fs = i; if (att < 0 && s.startsWith("French Horse Artillery") && s.contains("dice")) att = i; if (loss < 0 && s.startsWith("Russian Line Infantry unit loses")) loss = i; }
      check(fs >= 0 && att > fs && loss > att, "seed " + seed + ": First Strike roll, then the attack, then the loss (" + l + ")");
      check(ln.blocks < blocks, "seed " + seed + ": the hits are taken before the Leader casualty check is asked");
      check(d.pieces.contains(g.leaderAt(ln.hex).id), "seed " + seed + ": the check is Sacken's");
    }
    check(seen > 0, "a First Strike combat with hits and a Leader check was found");
  }
}

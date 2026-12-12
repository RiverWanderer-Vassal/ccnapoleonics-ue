// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;
import ccue.engine.Side;
import ccnue.engine.Board.Hex;
import ccnue.engine.Board.Terrain;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;

/**
 * The open defects of the shakedown of 10 Nov 2026 (#181), option SHAKEDOWN_1110 (new games; earlier games replay as
 * they were). One check per defect, new game against legacy:
 * <ol>
 * <li>Battlefield Smoke may be played against ranged fire: the defender is asked before the dice; the fire rolls 2.</li>
 * <li>La Grande Manoeuvre "-Or- Issue an order to 1 unit of your choice": the one unit ordered may battle as normal (a
 *     square may be that unit); two or more units ordered make the strategic move and do not battle.</li>
 * <li>Leadership and Take Command: the unit is no longer ordered once its Leader moves off it.</li>
 * <li>Leader Bonus Orders: the bonus unit moves under Fire and Hold, and acts when the Command card orders nothing.</li>
 * <li>Force March: "with an attached Leader" is judged where the unit starts, not where it ends.</li>
 * <li>Sappers: no reduction for battling out of a stream when the target is on non-clear terrain.</li>
 * <li>Card texts: the GMT deck's Tactician draw is on Scout, Élan, Leadership, Rally, Cold Steel and La Grande Manoeuvre.</li>
 * </ol>
 * Mark's answers (SHAKEDOWN_1110C), against a game with SHAKEDOWN_1110 only: Battlefield Smoke when a lone Leader is
 * attacked or fired on; La Grande Manoeuvre's one unit may be a lone Leader; Leader Bonus Orders keeps a turn going only
 * with the GMT deck; Force March needs the Leader to go with the unit, and Leader Bonus Orders on the Leader alone orders
 * him apart; Leadership leaves a unit another card ordered alone; Sappers counts field works crossed on a clear hex.
 * Run: java -cp <classes> ccnue.engine.ShakedownTest (ALL OK).
 */
public class ShakedownTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static final boolean[] BOTH = { true, false };

  /** Rolica, British to play; fixed: a new game, else started as an earlier game replays (no SHAKEDOWN_1110). */
  static Game game(boolean fixed, String deck) {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(5));
    Set<String> o = deck == null ? Collections.<String>emptySet() : Collections.singleton(deck);
    // a new game without LBO_ORDERING (0.1.159): Leader Bonus Orders in the window before the orders, as this test plays it
    if (fixed) { Action st = Game.startAction(o); st.args.remove(Game.LBO_ORDERING); g.apply(st); } else { Game.legacyStart = true; try { g.start(o); } finally { Game.legacyStart = false; } }
    check(g.option(Game.SHAKEDOWN_1110) == fixed, "option SHAKEDOWN_1110 " + fixed);
    if (g.gmtDeck()) { EngineTest.tacHand(g, Side.TOP); EngineTest.tacHand(g, Side.BOTTOM); }
    return g;
  }
  static Piece at(Game g, String h) { return EngineTest.at(g, h); }
  static void act(Game g, Action.Type t, String... a) { g.apply(new Action(t, a)); }
  static void order(Game g, Piece p) { act(g, Action.Type.ORDER, String.valueOf(p.id)); }
  /** On to the movement phase, passing any Tactician window. */
  static void toMove(Game g) {
    if (g.decision().kind == Kind.ORDER) act(g, Action.Type.ORDERS_DONE);
    EngineTest.pass(g);
  }
  /** An empty clear hex the piece reaches in d hexes (clear: no terrain that stops its battle). */
  static Hex emptyReach(Game g, Piece p, int d) {
    for (Map.Entry<Hex, Integer> e : g.reachable(p).entrySet()) if (e.getValue() == d && g.unitAt(e.getKey()) == null && g.leaderAt(e.getKey()) == null && g.board.terrain(e.getKey()) == Terrain.CLEAR) return e.getKey();
    return null;
  }
  static boolean refused(Game g, Action a) { try { g.apply(a); return false; } catch (IllegalArgumentException e) { return true; } }

  public static void main(String[] args) {
    smoke(); grandeManoeuvre(); leaderLeaves(); bonusOrders(); forceMarch(); sappers(); cardTexts();
    answers();
    System.out.println(checks + " checks, " + fails + " failed");
    System.out.println(fails == 0 ? "ALL OK" : "FAILED");
    if (fails > 0) System.exit(1);
  }

  // 1. Battlefield Smoke against ranged fire
  static void smoke() {
    for (boolean fixed : BOTH) for (int held = 0; held < 3; held++) {   // 0: Battlefield Smoke; 1: another card; 2: none, and Battlefield Smoke discarded
      Game g = game(fixed, "DECK:GMT90");
      if (held == 0) EngineTest.tacHand(g, Side.BOTTOM, Tactician.BATTLEFIELD_SMOKE);
      if (held == 1) EngineTest.tacHand(g, Side.BOTTOM, Tactician.SAPPERS);
      if (held == 2) { EngineTest.tacHand(g, Side.BOTTOM, Tactician.SAPPERS); g.tacDeck.remove(Tactician.BATTLEFIELD_SMOKE); g.tacDiscard.add(Tactician.BATTLEFIELD_SMOKE); }
      Piece sh = at(g, "5,2"); sh.hex = Board.parse("5,4");   // British Line Infantry, 2 hexes from the French on the ridge
      EngineTest.playCard(g, Card.ATTACK_CENTER);
      order(g, sh); toMove(g);
      if (g.decision().kind == Kind.MOVE) act(g, Action.Type.MOVES_DONE);
      check(g.decision().kind == Kind.COMBAT, "1. combat phase (" + fixed + ")");
      Hex t = null; for (Hex h : g.attackTargets(sh)) { Piece e = g.unitAt(h); if (e != null && Board.distance(sh.hex, h) == 2 && Combat.dice(g, sh, sh.hex, h, false, true, null) > 2) t = h; }
      check(t != null, "1. a target for fire with more than 2 dice");
      if (t == null) continue;
      Piece tu = g.unitAt(t); int dice = Combat.dice(g, sh, sh.hex, t, false, true, null), rolls = g.rolls.size();
      act(g, Action.Type.ATTACK, String.valueOf(sh.id), t.toString());
      Decision d = g.decision();
      boolean asked = d.kind == Kind.RESPOND && d.side == Side.BOTTOM && d.pieces.contains(tu.id);
      if (!fixed) { check(!asked && g.rolls.size() > rolls, "1. legacy: no window before ranged fire (held " + held + ")"); continue; }
      if (held == 2) { check(!asked && g.rolls.size() > rolls, "1. Battlefield Smoke discarded: no pause"); continue; }
      check(asked && g.rolls.size() == rolls, "1. the defender is asked before the dice (held " + held + ")");
      check(asked && d.options.contains("TAC:BATTLEFIELD_SMOKE") == (held == 0), "1. Battlefield Smoke offered only when held (held " + held + ")");
      check(asked && d.options.contains("NONE") && d.options.contains("NONE:TURN"), "1. stand and fight, or skip the pauses");
      if (held == 1) { act(g, Action.Type.RESPOND, "NONE"); check(g.rolls.get(rolls).faces.size() == dice, "1. no card: the full " + dice + " dice"); continue; }
      act(g, Action.Type.RESPOND, "TAC:BATTLEFIELD_SMOKE");
      check(g.rolls.size() > rolls && g.rolls.get(rolls).faces.size() == 2, "1. Battlefield Smoke: the fire rolls 2 dice, not " + dice);
      check(g.tacticianDiscard().contains(Tactician.BATTLEFIELD_SMOKE) && g.tacticianHand(Side.BOTTOM).isEmpty(), "1. the card is discarded");
    }
  }

  // 2. La Grande Manoeuvre: or 1 unit of your choice
  static void grandeManoeuvre() {
    for (boolean fixed : BOTH) {
      Game g = game(fixed, null);
      EngineTest.playCard(g, Card.LA_GRANDE_MANOEUVRE);
      check(g.decision().kind == Kind.ORDER, "2. order decision (" + fixed + ")");
      Piece p = at(g, "5,2"); order(g, p); toMove(g);
      check(g.decision().kind == Kind.MOVE, "2. movement");
      check(g.moveAllowance(p) == 4, "2. may still make the strategic move of 4 hexes (" + fixed + ")");
      check(g.lgmSingle(p) == fixed, "2. the one unit of your choice (" + fixed + ")");
      // as if moved (a real move with no target ends the turn): 1 hex, within its own movement; 3 hexes, the strategic move
      p.moved = 1;
      check((g.battleAllowedAfterMove(p) && Combat.canBattle(g, p)) == fixed, "2. the one unit ordered, moved 1: may battle as normal (" + fixed + ")");
      p.moved = 3;
      check(!g.battleAllowedAfterMove(p), "2. strategic move of 3: no battle (" + fixed + ")");
      p.moved = 0;
      check(Combat.canBattle(g, p) == fixed, "2. not moved: may battle (" + fixed + ")");
      // two units ordered: the card's strategic move, no battle
      g = game(fixed, null); EngineTest.playCard(g, Card.LA_GRANDE_MANOEUVRE);
      p = at(g, "5,2"); Piece q = at(g, "6,2"); order(g, p); order(g, q); toMove(g);
      check(!g.lgmSingle(p) && !Combat.canBattle(g, p) && !Combat.canBattle(g, q), "2. two units ordered: neither battles (" + fixed + ")");
      // a unit in square: only as the one unit of your choice
      g = game(fixed, null);
      Piece sq = at(g, "5,2"); sq.squareSlot = 1;
      EngineTest.playCard(g, Card.LA_GRANDE_MANOEUVRE);
      boolean no = refused(g, new Action(Action.Type.ORDER, String.valueOf(sq.id)));
      check(no == !fixed, "2. a unit in square may be the 1 unit of your choice (" + fixed + ")");
      if (fixed) check(refused(g, new Action(Action.Type.ORDER, String.valueOf(at(g, "6,2").id))), "2. ... and then no other order");
      g = game(fixed, null);
      sq = at(g, "5,2"); sq.squareSlot = 1;
      EngineTest.playCard(g, Card.LA_GRANDE_MANOEUVRE);
      order(g, at(g, "6,2"));
      check(refused(g, new Action(Action.Type.ORDER, String.valueOf(sq.id))), "2. a square is not one of the card's 4 (" + fixed + ")");
    }
  }

  // 3. Leadership / Take Command: the unit is ordered only while its Leader stays
  static void leaderLeaves() {
    for (boolean fixed : BOTH) for (Card c : new Card[] { Card.LEADERSHIP, Card.TAKE_COMMAND_ANY }) {
      Game g = game(fixed, c.isTakeCommand() ? "DECK:GMT90" : null);
      Piece u = at(g, "6,1"), w = g.leaderAt(u.hex);
      EngineTest.playCard(g, c);
      if (c.isTakeCommand()) order(g, w);
      toMove(g);
      check(g.decision().kind == Kind.MOVE && u.ordered && u.viaLeadership && w.ordered, "3. " + c + ": Wellesley and his unit ordered (" + fixed + ")");
      Hex to = null; for (Map.Entry<Hex, Integer> e : g.reachable(w).entrySet()) if (g.unitAt(e.getKey()) == null && g.leaderAt(e.getKey()) == null) { to = e.getKey(); break; }
      act(g, Action.Type.MOVE, String.valueOf(w.id), to.toString());
      check(u.ordered == !fixed, "3. " + c + ": his unit no longer ordered once he moves off (" + fixed + ")");
      check(g.decision().kind != Kind.MOVE || g.decision().pieces.contains(u.id) == !fixed, "3. " + c + ": ... and may not move (" + fixed + ")");
    }
  }

  // 4. Leader Bonus Orders: moves under Fire and Hold; acts when the card orders nothing
  static void bonusOrders() {
    for (boolean fixed : BOTH) for (Card c : new Card[] { Card.FIRE_AND_HOLD, Card.GIVE_THEM_COLD_STEEL }) {
      Game g = game(fixed, "DECK:GMT90");
      EngineTest.tacHand(g, Side.TOP, Tactician.LEADER_BONUS_ORDERS);
      Piece u = at(g, "6,1");
      EngineTest.playCard(g, c);
      check(g.decision().kind == Kind.RESPOND, "4. " + c + ": Leader Bonus Orders offered before the orders");
      act(g, Action.Type.RESPOND, "TAC:LEADER_BONUS_ORDERS:" + u.id);
      check((u.ordered && u.extraOrder) || (!fixed && c == Card.GIVE_THEM_COLD_STEEL), "4. " + c + ": the bonus unit ordered (legacy Cold Steel: the turn is already over)");
      EngineTest.pass(g);
      toMove(g);
      // Fire and Hold orders nothing here (no unit has a target within range + 3); Cold Steel: no unit next to the enemy
      boolean moves = g.decision().kind == Kind.MOVE && g.decision().side == Side.TOP && g.decision().pieces.contains(u.id);
      check(moves == fixed, "4. " + c + ": the bonus unit may move (" + fixed + "): " + g.decision().kind + " " + g.decision().side);
      if (fixed) check(g.moveAllowance(u) == u.type.move, "4. " + c + ": with its own movement, no card restriction");
    }
  }

  // 5. Force March: with an attached Leader where it starts
  static void forceMarch() {
    for (boolean fixed : BOTH) {
      // a Line Infantry unit that moves 2 onto a lone Leader: not "with an attached Leader" where it started
      Game g = game(fixed, null);
      Piece p = at(g, "5,2"), ld = g.leaderAt(Board.parse("11,2"));
      EngineTest.playCard(g, Card.FORCE_MARCH);
      check(g.decision().kind == Kind.ORDER_SECTION, "5. Force March: choose the section");
      act(g, Action.Type.ORDER_SECTION, g.board.flanks(p.hex, Side.TOP).iterator().next().name());
      EngineTest.pass(g);
      check(g.decision().kind == Kind.MOVE && p.ordered, "5. 5,2 ordered");
      Hex two = emptyReach(g, p, 2);
      ld.hex = two;
      act(g, Action.Type.MOVE, String.valueOf(p.id), two.toString());
      check(p.hex.equals(two) && g.leaderAt(two) == ld, "5. joined the lone Leader 2 hexes on");
      check(p.noBattle == fixed, "5. joined a Leader at the end: may not battle after 2 hexes (" + fixed + ")");
      // a unit with Wellesley attached where it starts, and he goes with it
      g = game(fixed, null);
      Piece u = at(g, "5,2"), w = g.leaderAt(Board.parse("6,1")); w.hex = u.hex;
      EngineTest.playCard(g, Card.FORCE_MARCH);
      act(g, Action.Type.ORDER_SECTION, g.board.flanks(u.hex, Side.TOP).iterator().next().name());
      EngineTest.pass(g);
      Hex t2 = emptyReach(g, u, 2);
      if (t2 == null) { check(false, "5. a 2-hex move for Wellesley's unit"); continue; }
      act(g, Action.Type.MOVE, String.valueOf(u.id), t2.toString());
      check(w.hex.equals(t2) && !u.noBattle, "5. with an attached Leader from its start: may battle after 2 hexes (" + fixed + ")");
    }
  }

  // 6. Sappers: battling out of a stream, too
  static void sappers() {
    for (boolean fixed : BOTH) {
      Game g = game(fixed, "DECK:GMT90");
      Piece lt = at(g, "9,2");   // British Light Infantry in the stream
      Hex forest = Board.parse("9,3"), clear = Board.parse("8,3");
      check(g.board.terrain(lt.hex) == Terrain.FORDABLE_RIVER && g.board.terrain(forest) == Terrain.FOREST && g.board.terrain(clear) == Terrain.CLEAR, "6. terrain as expected");
      int plain = Combat.terrainReduction(g, lt, lt.hex, forest, true), plainClear = Combat.terrainReduction(g, lt, lt.hex, clear, true);
      lt.tac = Tactician.SAPPERS;
      int sap = Combat.terrainReduction(g, lt, lt.hex, forest, true), sapClear = Combat.terrainReduction(g, lt, lt.hex, clear, true);
      check(plain == 2, "6. without Sappers: forest and out of the stream, got " + plain);
      check(sap == (fixed ? 0 : 1), "6. Sappers into the forest from the stream: " + (fixed ? "no reduction" : "the stream's") + " (" + fixed + "), got " + sap);
      check(sapClear == plainClear, "6. Sappers needs a target on non-clear terrain: clear target unchanged (" + fixed + ")");
      check(Combat.terrainReduction(g, lt, lt.hex, forest, false) == Combat.terrainReduction(g, withoutTac(lt), lt.hex, forest, false), "6. ranged combat unchanged");
      lt.tac = null;
    }
  }
  static Piece withoutTac(Piece p) { p.tac = null; return p; }

  // 7. Card texts: the GMT deck's Tactician draw
  static void cardTexts() {
    for (String lang : new String[] { "en", "de", "fr", "ja" }) {
      Text tx = Text.of(lang);
      for (Card c : Card.values()) {
        String base = tx.cardText(c), gmt = tx.cardText(c, true);
        check(tx.cardText(c, false).equals(base), "7. base deck text unchanged: " + c);
        String own = tx.rawOr("cardtext.gmt." + c.name(), base);   // the green card's own wording where it differs (#217)
        if (!c.drawsTactician()) { check(gmt.equals(own), "7. no draw on " + c + " (" + lang + ")"); continue; }
        String line = tx.raw(c == Card.ELAN ? "cardtext.gmtTacDrawEach" : "cardtext.gmtTacDraw");
        check(!line.startsWith("cardtext.") && gmt.startsWith(own) && gmt.endsWith("*" + line + "*"), "7. GMT deck: " + c + " says it draws a Tactician card (" + lang + ")");
      }
    }
    for (Card c : new Card[] { Card.SCOUT_LEFT, Card.SCOUT_CENTER, Card.SCOUT_RIGHT, Card.ELAN, Card.LEADERSHIP, Card.RALLY, Card.GIVE_THEM_COLD_STEEL, Card.LA_GRANDE_MANOEUVRE })
      check(c.drawsTactician(), "7. " + c + " draws a Tactician card");
    check(Text.EN.cardText(Card.ELAN, true).contains("Each side will draw 1 Tactician card"), "7. Élan: each side draws");
  }

  // ------------------------------------------------------------------ Mark's answers (SHAKEDOWN_1110C)

  /** A new game (c) or one with SHAKEDOWN_1110 and not SHAKEDOWN_1110C (as 0.1.131 started it). */
  static Game gameC(boolean c, String deck) {
    Game g = game(true, deck);
    if (!c) g.options.remove(Game.SHAKEDOWN_1110C);
    check(g.option(Game.SHAKEDOWN_1110) && g.option(Game.SHAKEDOWN_1110C) == c, "C: options " + c);
    return g;
  }
  static Hex emptyClearAt(Game g, Hex from, int dist) {
    for (Hex h : g.board.allHexes()) if (Board.distance(from, h) == dist && g.unitAt(h) == null && g.leaderAt(h) == null && g.board.terrain(h) == Terrain.CLEAR) return h;
    return null;
  }

  static void answers() {
    for (boolean c : BOTH) {
      // 3. Battlefield Smoke when a lone Leader is the target: ranged, then melee
      for (int range : new int[] { 2, 1 }) {
        Game g = gameC(c, "DECK:GMT90");
        EngineTest.tacHand(g, Side.BOTTOM, Tactician.BATTLEFIELD_SMOKE);
        Piece sh = at(g, "5,2"); sh.hex = Board.parse("5,4");
        Piece dl = g.leaderAt(Board.parse("6,7"));
        EngineTest.playCard(g, Card.ATTACK_CENTER);
        order(g, sh); toMove(g);
        if (g.decision().kind == Kind.MOVE) act(g, Action.Type.MOVES_DONE);
        Hex t = null;
        for (Hex h : g.board.allHexes()) {
          if (Board.distance(sh.hex, h) != range || g.unitAt(h) != null || g.leaderAt(h) != null || g.board.terrain(h) != Terrain.CLEAR) continue;
          Hex was = dl.hex; dl.hex = h;
          if (g.attackTargets(sh).contains(h) && Combat.dice(g, sh, sh.hex, h, range == 1, true, null) > 2) { t = h; break; }
          dl.hex = was;
        }
        check(t != null, "C3. a lone Leader to attack at range " + range);
        if (t == null) continue;
        int rolls = g.rolls.size();
        act(g, Action.Type.ATTACK, String.valueOf(sh.id), t.toString());
        Decision d = g.decision();
        boolean offered = d.kind == Kind.RESPOND && d.side == Side.BOTTOM && d.options.contains("TAC:BATTLEFIELD_SMOKE");
        check(offered == c, "C3. Battlefield Smoke offered when a lone Leader is " + (range == 1 ? "attacked" : "fired on") + " (" + c + ")");
        if (!offered) continue;
        act(g, Action.Type.RESPOND, "TAC:BATTLEFIELD_SMOKE");
        check(g.rolls.size() > rolls && g.rolls.get(rolls).faces.size() == 2, "C3. ... the attack rolls 2 dice (range " + range + ")");
        check(g.tacticianDiscard().contains(Tactician.BATTLEFIELD_SMOKE), "C3. ... the card is discarded");
      }
      // 4. La Grande Manoeuvre: a lone Leader as the 1 unit of your choice
      { Game g = gameC(c, null);
        Piece sq = at(g, "5,2"); sq.squareSlot = 1;
        Piece fe = g.leaderAt(Board.parse("11,2"));
        EngineTest.playCard(g, Card.LA_GRANDE_MANOEUVRE);
        order(g, fe);
        check(g.lgmSingle(fe) == c, "C4. a lone Leader is the one order of your choice (" + c + ")");
        check(refused(g, new Action(Action.Type.ORDER, String.valueOf(sq.id))), "C4. ... then no square unit (" + c + ")");
      }
      // 6. Leader Bonus Orders is GMT-deck only: a base-deck piece ordered besides the card does not keep the turn going
      { Game g = gameC(c, null);
        Piece u = at(g, "5,2"); u.ordered = true; u.extraOrder = true;
        check(g.bonusOrdered() == !c, "C6. base deck: no bonus order (" + c + ")");
        g = gameC(c, "DECK:GMT90"); u = at(g, "5,2"); u.ordered = true; u.extraOrder = true;
        check(g.bonusOrdered(), "C6. GMT deck: the bonus order still counts (" + c + ")");
      }
      // 7. Force March: Leader Bonus Orders on the Leader alone orders him apart; the unit then moves without him
      { Game g = gameC(c, "DECK:GMT90");
        Piece u = at(g, "5,2"), w = g.leaderAt(Board.parse("6,1")); w.hex = u.hex;
        EngineTest.tacHand(g, Side.TOP, Tactician.LEADER_BONUS_ORDERS);
        EngineTest.playCard(g, Card.FORCE_MARCH);
        act(g, Action.Type.RESPOND, "TAC:LEADER_BONUS_ORDERS:" + w.id);
        check(w.ordered && w.extraOrder && w.detachOrdered == c, "C7. Leader Bonus Orders on the Leader alone: ordered apart (" + c + ")");
        EngineTest.pass(g);
        act(g, Action.Type.ORDER_SECTION, g.board.flanks(u.hex, Side.TOP).iterator().next().name());
        EngineTest.pass(g);
        Hex start = u.hex, two = emptyReach(g, u, 2);
        act(g, Action.Type.MOVE, String.valueOf(u.id), two.toString());
        check(w.hex.equals(c ? start : two), "C7. the Leader " + (c ? "stays" : "goes with it") + " (" + c + ")");
        check(u.noBattle == c, "C7. moved 2 without its Leader: no battle (" + c + ")");
      }
      // 7. ... the Leader who goes with it: Force March as before
      { Game g = gameC(c, null);
        Piece u = at(g, "5,2"), w = g.leaderAt(Board.parse("6,1")); w.hex = u.hex;
        EngineTest.playCard(g, Card.FORCE_MARCH);
        act(g, Action.Type.ORDER_SECTION, g.board.flanks(u.hex, Side.TOP).iterator().next().name());
        EngineTest.pass(g);
        Hex two = emptyReach(g, u, 2);
        act(g, Action.Type.MOVE, String.valueOf(u.id), two.toString());
        check(w.hex.equals(two) && !u.noBattle, "C7. with its Leader going with it: may battle after 2 hexes (" + c + ")");
      }
      // Leadership does not take over a unit already ordered (as by another card in EPIC)
      { Game g = gameC(c, null);
        Piece u = at(g, "6,1"); u.ordered = true;
        EngineTest.playCard(g, Card.LEADERSHIP);
        check(u.ordered && u.viaLeadership == !c, "C. Leadership leaves a unit with its own order alone (" + c + ")");
      }
      // 8. Sappers: field works on a clear target hex, attacked across their hexside
      { Game g = gameC(c, "DECK:GMT90");
        Piece lt = at(g, "9,2"); Hex clear = Board.parse("10,3");   // a clear hex next to the stream hex 9,2
        g.board.addFieldWorks(clear, lt.hex);
        check(g.board.terrain(clear) == Terrain.CLEAR && g.board.fieldWorksBetween(clear, lt.hex), "C8. field works on 10,3 facing 9,2");
        lt.tac = Tactician.SAPPERS;
        int r = Combat.terrainReduction(g, lt, lt.hex, clear, true);
        check(r == (c ? 0 : 1), "C8. Sappers across field works on a clear hex: " + (c ? "no reduction" : "the stream's") + " (" + c + "), got " + r);
        check(Combat.sappersTarget(g, lt.hex, clear) == c, "C8. counts as non-clear terrain (" + c + ")");
        check(!Combat.sappersTarget(g, lt.hex, Board.parse("10,1")), "C8. a clear hex without field works is not");
      }
    }
  }
}

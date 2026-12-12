// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;
import ccue.engine.Msg;
import ccue.engine.Side;
import ccnue.engine.Board.Hex;
import ccnue.engine.Board.Terrain;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;

/**
 * Mark's further answers of 10 Nov 2026, option ANSWERS_1110B (new games, upgradable; earlier games replay as they
 * were):
 * <ol>
 * <li>Q23 Rally (and Leader Unit Reform) never above a unit's starting blocks.</li>
 * <li>Q34 Light Infantry Skirmish's way back: the starting hex only, no route traced.</li>
 * <li>Q38 Leader Orders a Fall Back from a town: the town's restrictions for every unit in the attack (the Combined Arms
 *     artillery's dice, Cavalry Charge's bonus not given), as ANSWERS_1110 has it: checked.</li>
 * <li>Q39 hand corrections: no approval with one person at the computer, nor outside competitive games; standard EPIC
 *     2 and 4 players: the Commander in Chief's hand only; McGilchrist's four players: the sub-commander's too.</li>
 * <li>Q41 Community rule GB1_CORPS_HAND: draw, then discard down (his choice); Square Track cards count.</li>
 * <li>Q22 Austrian Line and Militia Infantry: 1 hex at most under Bayonet Charge and Force March.</li>
 * </ol>
 * Run: java -cp <classes> ccnue.engine.Answers2Test (ALL OK).
 */
public class Answers2Test {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static final boolean[] BOTH = { true, false };
  static void act(Game g, Action.Type t, String... a) { g.apply(new Action(t, a)); }
  static boolean refused(Game g, Action a) { try { g.apply(a); return false; } catch (IllegalArgumentException e) { return true; } }
  static String text(String code) { for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) return t; throw new IllegalStateException(code); }
  /** A new game (on) or one without ANSWERS_1110B (as a game of 0.1.133 replays). */
  static Game game(Scenario sc, long seed, boolean on, String... opts) {
    Game g = new Game(sc, new Random(seed));
    g.start(new TreeSet<>(Arrays.asList(opts)));
    check(g.option(Game.ANSWERS_1110B), "option ANSWERS_1110B in a new game");
    if (!on) g.options.remove(Game.ANSWERS_1110B);
    return g;
  }
  static Game rolicaWithout(String without, String... opts) {
    Game g = EngineTest.startWithout(Scenario.parse(Scenario.ROLICA), 5, new TreeSet<>(Arrays.asList(opts)), without);
    if (g.gmtDeck()) { EngineTest.tacHand(g, Side.TOP); EngineTest.tacHand(g, Side.BOTTOM); } return g;
  }
  static Game rolica(boolean on, String... opts) { Game g = game(Scenario.parse(Scenario.ROLICA), 5, on, opts); if (g.gmtDeck()) { EngineTest.tacHand(g, Side.TOP); EngineTest.tacHand(g, Side.BOTTOM); } return g; }
  static boolean free(Game g, Hex h) { return h != null && g.board.onBoard(h) && g.unitAt(h) == null && g.leaderAt(h) == null; }

  public static void main(String[] a) {
    rally(); skirmish(); fallBack(); handFixes(); corpsHand(); austrians();
    System.out.println(checks + " checks, " + fails + " failed");
    System.out.println(fails == 0 ? "Answers2Test ALL OK" : "Answers2Test FAILED");
    if (fails > 0) System.exit(1);
  }

  // ------------------------------------------------------------------ 1. Q23 Rally: never above the starting blocks

  static void rally() {
    for (boolean on : BOTH) {
      Game g = game(Scenario.parse(text("R201")), 7, on);
      Random r = new Random(7);
      for (int i = 0; i < 200 && !g.battleBegun; i++) RandomPlayer.step(g, r);   // the Mother Russia roll
      check(g.battleBegun, "1. the battle begins");
      for (Piece p : g.pieces) if (p.type != null && p.hex != null) check(p.startBlocks == p.blocks, "1. starting blocks noted: " + p);
      // to the Russian turn
      for (int i = 0; i < 400 && !(g.active() == Side.TOP && g.decision().kind == Kind.PLAY_CARD); i++) RandomPlayer.step(g, r);
      check(g.active() == Side.TOP && g.decision().kind == Kind.PLAY_CARD, "1. the Russian turn");
      List<Piece> paper = new ArrayList<>();
      for (Piece p : g.own(Side.TOP)) if (!p.isLeader() && p.type.paper && p.type.code.equals("LN") && p.startBlocks == 3 && p.blocks == 3) paper.add(p);
      check(paper.size() >= 2, "1. two paper-strength Line Infantry units at their 3 blocks: " + paper.size());
      if (paper.size() < 2) continue;
      Piece atStart = paper.get(0), down = paper.get(1);
      down.blocks = 2;
      check(Tactics.restoreCap(g, atStart, true) == (on ? 3 : 4), "1. Rally's cap for a paper-strength unit: " + (on ? "its 3 starting blocks" : "legacy: its type's 4"));
      EngineTest.playCard(g, Card.RALLY);
      check(g.decision().kind == Kind.SELECT_PIECE, "1. Rally: the units (" + g.decision().kind + ")");
      g.rallyLeft = new int[] { 3, 3, 3 }; Orders.rallyNext(g);
      Decision d = g.decision();
      check(d.pieces.contains(down.id), "1. a unit below its starting blocks may rally");
      check(d.pieces.contains(atStart.id) == !on, "1. a paper-strength unit at its starting 3 blocks " + (on ? "may not" : "(legacy) may") + " rally");
      if (on) { boolean no = false; try { Orders.rallyAccept(g, new Action(Action.Type.SELECT_PIECE, String.valueOf(atStart.id))); } catch (RuntimeException e) { no = true; } check(no && atStart.blocks == 3, "1. ... and is refused"); }
      Piece dn = down;
      act(g, Action.Type.SELECT_PIECE, String.valueOf(dn.id));
      check(dn.blocks == 3, "1. rallied to 3");
      check(g.decision().kind != Kind.SELECT_PIECE || g.decision().pieces.contains(dn.id) == !on, "1. ... and no further " + (on ? "" : "(legacy: on to 4)"));
      // a unit that began at four (the scenario's blocks=4, or Mother Russia's block): back to four, Reform too
      Piece four = g.piece(atStart.id); four.startBlocks = 4; four.blocks = 3;
      check(Tactics.restoreCap(g, four, true) == 4 && Tactics.restoreCap(g, four, false) == (on ? 4 : 3), "1. a unit that began at 4: Rally to 4, Reform to " + (on ? "4" : "3 (legacy: its deployed strength)"));
      // Leader Unit Reform as before for a unit at its deployed strength
      Piece fr = null; for (Piece p : g.own(Side.BOTTOM)) if (!p.isLeader()) { fr = p; break; }
      check(Tactics.restoreCap(g, fr, false) == fr.type.deployBlocks() && Tactics.restoreCap(g, fr, true) == (on ? fr.startBlocks : fr.full()), "1. a French unit: caps unchanged at its starting strength");
      // a piece that came into play later: its deployed strength
      four.startBlocks = -1; check(Tactics.restoreCap(g, four, true) == (on ? 3 : 4), "1. no starting blocks noted: the deployed strength");
    }
  }

  // ------------------------------------------------------------------ 3. Q38 Leader Orders a Fall Back from a town

  /** Rolica, the French Line Infantry at 6,6 (made a town) with Delaborde; the British Heavy Cavalry next to it under
   *  Cavalry Charge, with a Foot Artillery unit in Combined Arms 2 hexes away. The defender falls back to a clear hex:
   *  the attack rolls the dice of the attack on the town (ANSWERS_1110), not on the clear hex (before). */
  static void fallBack() {
    for (boolean on : BOTH) {
      Game g = rolicaWithout(Game.FALLBACK_AFTER, "DECK:GMT90");   // the fall back before the dice: games before FALLBACK_AFTER (0.1.159; EngineTest has the new order)
      if (!on) g.options.remove(Game.ANSWERS_1110);
      EngineTest.tacHand(g, Side.BOTTOM, Tactician.LEADER_ORDERS_FALL_BACK);
      Piece du = EngineTest.at(g, "6,6"), ldr = g.leaderAt(Board.parse("6,7")), cav = EngineTest.at(g, "12,1"), art = EngineTest.at(g, "7,2");
      Hex target = du.hex;
      g.board.setTerrain(target, Terrain.TOWN);
      ldr.hex = target;
      cav.hex = Board.parse("6,5");
      Hex ah = null;
      for (Hex h : g.board.allHexes()) if (Board.distance(h, target) == 2 && free(g, h) && !g.adjacentToEnemyUnit(h, Side.TOP) && g.board.terrain(h) == Terrain.CLEAR && Combat.los(g, h, target, true)) { ah = h; break; }
      check(ah != null, "3. a hex for the artillery"); if (ah == null) continue;
      art.hex = ah;
      EngineTest.playCard(g, Card.CAVALRY_CHARGE);
      if (g.decision().kind == Kind.ORDER) { if (!cav.ordered) act(g, Action.Type.ORDER, String.valueOf(cav.id)); act(g, Action.Type.ORDERS_DONE); }
      check(cav.ordered, "3. the cavalry ordered");
      for (int i = 0; i < 10 && g.decision().kind != Kind.COMBAT; i++) { EngineTest.pass(g); if (g.decision().kind == Kind.MOVE) act(g, Action.Type.MOVES_DONE); }
      check(g.decision().kind == Kind.COMBAT, "3. on to combat (" + g.decision().kind + ")");
      art.ordered = true;   // (in Combined Arms with it)
      check(Combat.combinedArmsCandidates(g, cav, target).contains(art.id), "3. the artillery may join in Combined Arms (" + on + ")");
      int cavTown = Combat.dice(g, cav, cav.hex, target, du, true, true, null), artTown = Combat.dice(g, art, art.hex, target, du, false, true, null);
      act(g, Action.Type.ATTACK, String.valueOf(cav.id), target.toString(), String.valueOf(art.id));
      Random r = new Random(4); boolean fell = false; Hex back = null; int rolledAt = -1;
      for (int i = 0; i < 40; i++) {
        Decision d = g.decision();
        if (d.kind == Kind.RESPOND && d.side == Side.BOTTOM && d.options.contains("TAC:LEADER_ORDERS_FALL_BACK")) { act(g, Action.Type.RESPOND, "TAC:LEADER_ORDERS_FALL_BACK"); fell = true; continue; }
        if (fell && d.side == Side.BOTTOM && (d.kind == Kind.RETREAT || d.kind == Kind.IGNORE_FLAGS) && !d.hexes.isEmpty()) {
          Hex pick = null; for (Hex h : d.hexes) if (g.board.terrain(h) == Terrain.CLEAR) { pick = h; break; }
          if (pick == null) break;
          rolledAt = g.rolls.size(); back = pick; act(g, Action.Type.RETREAT, pick.toString()); break;
        }
        if (d.kind == Kind.COMBAT || g.phase == Game.Phase.OVER) break;
        RandomPlayer.step(g, r);
      }
      check(fell && back != null, "3. the defender fell back to a clear hex (" + on + ")");
      if (back == null) continue;
      Combat.Roll roll = null; for (int i = rolledAt; i < g.rolls.size(); i++) if (g.rolls.get(i).title.key.equals("roll.attacks")) roll = g.rolls.get(i);
      check(roll != null, "3. the attack rolled after the fall back"); if (roll == null) continue;
      // against the clear hex fallen back to: Cavalry Charge's die, no town reduction for either unit
      int cavClear = Combat.dice(g, cav, cav.hex, back, du, Board.distance(cav.hex, back) == 1, true, null), artClear = Combat.dice(g, art, art.hex, back, du, Board.distance(art.hex, back) == 1, true, null);
      g.board.setTerrain(target, Terrain.CLEAR);
      int artOpen = Combat.dice(g, art, art.hex, target, du, false, true, null);
      g.board.setTerrain(target, Terrain.TOWN);
      check(cavClear > cavTown && artOpen > artTown, "3. the town costs both units dice: cavalry " + cavTown + " (clear hex fallen back to: " + cavClear + "), artillery " + artTown + " (the same hex in the open: " + artOpen + ")");
      int want = on ? cavTown + artTown : cavClear + artClear;
      check(roll.faces.size() == want, "3. the attack rolls " + want + " dice (" + (on ? "the town attacked, for both units" : "legacy: the hex fallen back to") + "), got " + roll.faces.size());
      check(Combat.dice(g, cav, cav.hex, target, du, true, true, null) == cavTown, "3. no Cavalry Charge die into the town");
    }
  }

  // ------------------------------------------------------------------ 4. Q39 hand corrections (#167)

  static Action override(Game g, String... args) {
    List<String> l = new ArrayList<>(); l.add(g.active().name()); l.addAll(Arrays.asList(args)); l.add("test");
    return new Action(Action.Type.OVERRIDE, l.toArray(new String[0]));
  }
  static void handFixes() {
    // approval: never with one person at the computer; in a multiplayer game only when competitive
    { Game c = rolica(true, "COMPETITIVE"), f = rolica(true);
      check(!Overrides.handFixNeedsApproval(c, true), "4. competitive, solo or hot-seat (both CICs here): no approval");
      check(Overrides.handFixNeedsApproval(c, false), "4. competitive, multiplayer: the opponent approves");
      check(!Overrides.handFixNeedsApproval(f, false) && !Overrides.handFixNeedsApproval(f, true), "4. not competitive: no approval");
      int h = c.hand(Side.TOP).size();
      check(!refused(c, override(c, "DRAW", "TOP")) && c.hand(Side.TOP).size() == h + 1, "4. a competitive game: the correction applies (approved, or one person at the computer)");
    }
    // standard EPIC, 2 and 4 players: the Commander in Chief's hand only
    for (String players : new String[] { "PLAYERS:2", "PLAYERS:4" }) {
      Game g = game(Scenario.parse(text("EPIC01")), 3, true, "DECK:GMT90", players);
      check(g.board.isEpic() && Overrides.handFixSeats(g).isEmpty(), "4. EPIC " + players + ": no seat's Command hand but the CIC's: " + Overrides.handFixSeats(g));
      for (Side s : Side.values()) check(Overrides.tacFixSeats(g, s).equals(Collections.singletonList("CIC")), "4. EPIC " + players + ": the CIC's Tactician cards only: " + Overrides.tacFixSeats(g, s));
      for (String x : new String[] { "L", "C", "R", "SUB", "CIC" }) check(refused(g, override(g, "DRAW", "TOP", "@" + x)), "4. EPIC " + players + ": no correction to the " + x + " hand by seat");
      int h = g.hand(Side.TOP).size();
      check(!refused(g, override(g, "DRAW", "TOP")) && g.hand(Side.TOP).size() == h + 1, "4. EPIC " + players + ": the CIC's hand corrected");
    }
    // McGilchrist's four players on a Grand Battle board: the sub-commander's hand as well
    { Game g = game(Scenario.parse(text("GB01")), 3, true, "DECK:GMT90", "PLAYERS:4", "GBP:MCG");
      check(TwoBoards.four(g) && Overrides.handFixSeats(g).equals(Collections.singletonList("SUB")), "4. McGilchrist, four players: the sub-commander's hand: " + Overrides.handFixSeats(g));
      int h = GrandBattle.hand(g, Side.TOP, "SUB").size();
      check(!refused(g, override(g, "DRAW", "TOP", "@SUB")) && GrandBattle.hand(g, Side.TOP, "SUB").size() == h + 1, "4. ... corrected");
    }
  }

  // ------------------------------------------------------------------ 5. Q41 GB1_CORPS_HAND: draw, then discard down

  static Game gb1(long seed, String... more) {
    Scenario sc = Scenario.parse(text("GB01"));
    sc.cards.put(Side.TOP, 3);   // the Russian CIC's hand 3: the Left Corps Commander's 4 is over it
    List<String> o = new ArrayList<>(Arrays.asList("DECK:GMT90", "PLAYERS:8", "GB1", GrandBattle.CORPS_HAND)); o.addAll(Arrays.asList(more));
    return game(sc, seed, true, o.toArray(new String[0]));
  }
  static boolean corpsDiscard(Decision d) { return d != null && d.kind == Kind.CHOOSE_CARD && d.msg != null && "prompt.gbCorpsDiscard".equals(d.msg.key); }
  static void corpsHand() {
    // the deal: the Left Corps Commander takes his 4, then discards one of his choice
    { Game g = gb1(3); Random r = new Random(3);
      for (int i = 0; i < 300 && !corpsDiscard(g.decision()) && !g.battleBegun; i++) RandomPlayer.step(g, r);
      Decision d = g.decision();
      check(corpsDiscard(d) && d.side == Side.TOP && "L".equals(g.seatNow()), "5. the deal: the Left Corps Commander discards down (" + d.kind + " " + d.msg.key + ", seat " + g.seatNow() + ")");
      if (corpsDiscard(d)) {
        List<Card> h = new ArrayList<>(g.corpsHand(Side.TOP, "L"));
        check(h.size() == 4 && new HashSet<>(d.cards).equals(new HashSet<>(h)), "5. dealt his 4, choosing among them: " + d.cards);
        Card pick = h.get(2);
        int disc = g.discard.size();
        act(g, Action.Type.CHOOSE_CARD, pick.name());
        List<Card> now = g.corpsHand(Side.TOP, "L");
        check(now.size() == 3 && !now.contains(pick) || Collections.frequency(now, pick) == Collections.frequency(h, pick) - 1, "5. the card he chose is discarded");
        check(g.discard.size() == disc + 1, "5. ... onto the discard pile");
        check(!corpsDiscard(g.decision()) || g.decision().side != Side.TOP || !"L".equals(g.seatNow()), "5. ... once: back at the limit");
        Game rp = Game.replay(g.scenario, g.encodedHistory());
        check(rp.log().equals(g.log()) && rp.corpsHand(Side.TOP, "L").equals(now), "5. replays identically");
      }
    }
    // the Square Track counts; the Scout card goes to any commander (he discards down after)
    { Game g = gb1(5); Random r = new Random(5);
      for (int i = 0; i < 400 && !(g.battleBegun && g.procs.isEmpty() && g.decision().kind == Kind.PLAY_CARD); i++) RandomPlayer.step(g, r);
      Side s = Side.TOP; int lim = GrandBattle.corpsLimit(g, s);
      check(lim == 3, "5. the Russian limit 3");
      List<Card> c = GrandBattle.hand(g, s, "C"); while (c.size() > 2) g.discard.add(c.remove(0)); while (c.size() < 2) c.add(g.drawCard());
      check(GrandBattle.corpsOver(g, s, "C") == 0, "5. two cards: under the limit");
      g.squareOwner.put(s.name() + ":5", "C"); g.squareOwner.put(s.name() + ":6", "C");
      check(GrandBattle.corpsHeld(g, s, "C") == 4 && GrandBattle.corpsOver(g, s, "C") == 1, "5. two cards on the Square Track count: one over");
      check(GrandBattle.limitDue(g), "5. a discard is due");
      g.squareOwner.remove(s.name() + ":5"); g.squareOwner.remove(s.name() + ":6");
      List<Card> l = GrandBattle.hand(g, s, "L"); while (l.size() < lim) l.add(g.drawCard());
      GrandBattle.corpsDraw(g, s, "L", "log.gbDraw");
      check(l.size() == lim + 1, "5. a commander at the limit draws (" + l.size() + ")");
      Decision sd = new GrandBattle.ScoutGiftProc(Card.SCOUT_CENTER).run(g);
      check(sd != null && sd.options.containsAll(Arrays.asList("SEAT:L", "SEAT:C", "SEAT:R")), "5. Scout: any Corps Commander may take it: " + (sd == null ? null : sd.options));
      while (l.size() > lim) g.discard.add(l.remove(0));
    }
    // random games: whenever a turn begins, every Corps Commander is within the limit (his hand and Square Track
    // cards), or has discarded his whole hand; never "no card is drawn"
    int discards = 0, turns = 0, draws = 0, initDraws = 0;
    for (long seed = 1; seed <= 3; seed++) for (String dice : new String[] { "", "GB1_DICE" }) {
      Game g = dice.isEmpty() ? gb1(seed) : gb1(seed, dice); Random r = new Random(seed * 7);
      for (int step = 0; step < 2500 && g.phase() != Game.Phase.OVER; step++) {
        Decision d = g.decision();
        if (corpsDiscard(d)) {
          discards++;
          check(d.cards.equals(g.corpsHand(d.side, g.seatNow())), "5. the cards offered are the discarding commander's hand");
        }
        if (d != null && d.kind == Kind.PLAY_CARD && g.procs.isEmpty() && g.battleBegun) {
          turns++;
          for (Side s : Side.values()) for (String x : Arrays.asList("L", "C", "R"))
            check(GrandBattle.corpsHeld(g, s, x) <= GrandBattle.corpsLimit(g, s) || g.corpsHand(s, x).isEmpty(), "5. " + s + " " + x + " within the limit at the turn's start: " + GrandBattle.corpsHeld(g, s, x));
        }
        Action ra = RandomPlayer.choose(g, r);
        try { g.apply(ra); } catch (RuntimeException e) { check(false, "5. a legal step refused (seed " + seed + " " + dice + ", step " + step + "): " + ra + " at " + d.kind + " " + d.msg.key + " procs " + g.procs + ": " + e.getMessage()); break; }
      }
      String all = String.join("\n", g.log());
      check(!all.contains("no card is drawn"), "5. never \"no card is drawn\"");
      for (Msg m : g.logMsgs()) { if (m.key.equals("log.gbDraw") || m.key.equals("log.gbStarsDraw")) draws++; if (m.key.startsWith("log.gbInit")) initDraws++; }
      Game rp = Game.replay(g.scenario, g.encodedHistory());
      check(rp.log().equals(g.log()), "5. a random game replays identically (seed " + seed + " " + dice + ")");
    }
    check(discards > 0 && turns > 20 && draws > 0, "5. coverage: discards " + discards + ", turns " + turns + ", draws " + draws + ", initiative draws " + initDraws);
    System.out.println("5. Q41: discards " + discards + ", turns checked " + turns + ", corps draws " + draws + ", initiative draws " + initDraws);
  }

  // ------------------------------------------------------------------ 6. Q22 Austrian Line and Militia: 1 hex

  /** A315 (Austrians first): under Bayonet Charge and Force March, Austrian Line and Militia Infantry move 1 hex at most;
   *  their Grenadiers and Light Infantry 2 as other infantry; and the French Line Infantry 2. */
  static void austrians() {
    int moved = 0;
    for (boolean on : BOTH) for (Card c : new Card[] { Card.BAYONET_CHARGE, Card.FORCE_MARCH }) {
      Game g = game(Scenario.parse(text("A315")), 3, on);
      check(g.active() == Side.TOP && g.scenario.sideNation.get(Side.TOP) == Nation.AUSTRIAN, "6. the Austrians first");
      EngineTest.playCard(g, c);
      for (Piece p : g.pieces) {
        if (p.gone || p.hex == null || p.isLeader() || p.arm() != Arm.INFANTRY || p.type.is(Trait.GARRISON)) continue;
        boolean one = on && p.nation == Nation.AUSTRIAN && (p.type.code.equals("LN") || p.type.code.equals("MI"));
        check(g.baseAllowance(p) == (one ? 1 : 2), "6. " + c + " " + (on ? "" : "(legacy) ") + p.nation + " " + p.type.code + ": " + (one ? 1 : 2) + " hexes, got " + g.baseAllowance(p));
      }
      // ordered and moving: no hex 2 away for an Austrian Line or Militia unit
      Decision d = g.decision();
      if (d.kind == Kind.ORDER_SECTION) {   // Force March: the section of an Austrian Militia unit
        for (Piece p : g.own(Side.TOP)) if (!p.isLeader() && p.nation == Nation.AUSTRIAN && p.type.code.equals("MI")) {
          for (Board.Flank f : g.board.flanks(p.hex, Side.TOP)) if (d.options.contains(f.name())) { act(g, Action.Type.ORDER_SECTION, f.name()); break; }
          break;
        }
        d = g.decision();
      }
      if (d.kind != Kind.ORDER && d.kind != Kind.MOVE) { check(false, "6. " + c + ": the orders (" + d.kind + ")"); continue; }
      Piece u = null;
      for (int id : d.pieces) { Piece p = g.piece(id); if (!p.isLeader() && p.nation == Nation.AUSTRIAN && (p.type.code.equals("MI") || p.type.code.equals("LN")) && g.leaderAt(p.hex) == null) { u = p; if (p.type.code.equals("MI")) break; } }
      if (u == null) { check(false, "6. an Austrian Line or Militia unit to order"); continue; }
      if (d.kind == Kind.ORDER) {   // (Force March orders the section's units itself)
        act(g, Action.Type.ORDER, String.valueOf(u.id));
        if (g.decision().kind == Kind.ORDER) act(g, Action.Type.ORDERS_DONE);
      }
      EngineTest.pass(g);
      check(g.decision().kind == Kind.MOVE && g.decision().pieces.contains(u.id), "6. " + c + ": " + u.type.code + " may move (" + g.decision().kind + ")");
      int far = 0; for (Map.Entry<Hex, Integer> e : g.reachable(u).entrySet()) far = Math.max(far, e.getValue());
      check(far == (on ? 1 : 2), "6. " + c + " " + (on ? "" : "(legacy) ") + "Austrian " + u.type.code + " reaches " + (on ? "1 hex" : "2 hexes") + " at most, got " + far);
      moved++;
    }
    check(moved == 4, "6. coverage: " + moved + " moves checked");
  }

  // ------------------------------------------------------------------ 2. Q34 Light Infantry Skirmish: the hex itself

  static void skirmish() {
    int ringed = 0;
    for (boolean on : BOTH) {
      Game g = rolica(on, "DECK:GMT90"); Piece li = PlaceMovesTest.light(g);
      check(g.option(Game.ANSWERS_1110), "2. ANSWERS_1110 (the way back offered)");
      Hex start = li.hex, there = null;
      for (Hex h : g.board.allHexes()) if (Board.distance(h, start) == 2 && free(g, h) && !g.impassable(h, li)) { there = h; break; }
      li.tac = Tactician.LIGHT_INFANTRY_SKIRMISH; li.skirmishFrom = start; li.hex = there;
      check(Tactics.skirmishBackOk(g, li), "2. an empty starting hex 2 away: legal (" + on + ")");
      // the hex itself still decides: an enemy Leader bars it, a friendly lone Leader joins, a unit there bars it
      Piece el = null; for (Piece p : g.pieces) if (p.isLeader() && p.side == Side.BOTTOM && p.hex != null) { el = p; break; }
      Hex eh = el.hex; el.hex = start;
      check(!Tactics.skirmishBackOk(g, li), "2. an enemy Leader on the starting hex: not legal (" + on + ")");
      el.hex = eh;
      Piece fl = null; for (Piece p : g.pieces) if (p.isLeader() && p.side == Side.TOP && p.hex != null && g.unitAt(p.hex) == null) { fl = p; break; }
      if (fl != null) { Hex fh = fl.hex; fl.hex = start; check(Tactics.skirmishBackOk(g, li), "2. a friendly lone Leader there: legal (" + on + ")"); fl.hex = fh; }
      Piece mate = null; for (Piece p : g.own(Side.TOP)) if (!p.isLeader() && p != li && g.leaderAt(p.hex) == null) { mate = p; break; }
      Hex mh = mate.hex; mate.hex = start;
      check(!Tactics.skirmishBackOk(g, li), "2. a unit on the starting hex: not legal (" + on + ")");
      mate.hex = mh;
      // ring the skirmisher with enemy units: no route back, but the hex itself is legal (Q34)
      List<Piece> en = new ArrayList<>(); for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader() && p.hex != null) en.add(p);
      int k = 0;
      for (Hex n : g.board.neighbours(there)) { if (k >= en.size()) break; if (g.unitAt(n) != null && g.unitAt(n).side == Side.TOP) continue; en.get(k++).hex = n; }
      boolean ring = true; for (Hex n : g.board.neighbours(there)) { Piece u = g.unitAt(n); if (u == null || u.side == Side.TOP) { if (!g.impassable(n, li)) ring = false; } }
      if (ring) { ringed++; check(Tactics.skirmishBackOk(g, li) == on, "2. cut off by enemy units: " + (on ? "legal (the hex itself)" : "legacy: not legal")); }
    }
    check(ringed == 2, "2. coverage: the ringed case built " + ringed);
  }
}

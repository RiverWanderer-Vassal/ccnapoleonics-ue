// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;
import ccue.engine.Side;
import ccnue.engine.Board.Hex;
import ccnue.engine.Board.Terrain;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;

/**
 * Mark's answers to the rules questions of 10 Nov 2026, option ANSWERS_1110 (new games, upgradable; earlier games replay
 * as they were):
 * <ol>
 * <li>#164 Light Infantry Skirmish after its fire: back to the starting hex if that is legal, or stay; both offered.</li>
 * <li>#171 a lone Leader's retreat: paths through enemy units offered alongside the clear ones, each with its escape roll;
 *     a lone enemy Leader still does not block.</li>
 * <li>Leader Bonus Orders after an Élan or Rally roll (GMT deck).</li>
 * <li>Artillery Reposition: a Horse Artillery unit that moved and fired may take the 2 hexes (already so: checked).</li>
 * <li>Leader Orders a Fall Back: the attack's dice against the hex originally targeted.</li>
 * <li>#167 hand corrections: every hand; never a Tactician card for a Grand Battle CIC; competitive games by agreement.</li>
 * <li>#166 a unit ordered by override after the orders in EPIC: the player chooses which of the turn's cards.</li>
 * <li>Community rule GB1_CORPS_HAND: 1st-edition Grand Battles, a Corps Commander's hand capped at his CIC's starting
 *     hand.</li>
 * </ol>
 * Run: java -cp <classes> ccnue.engine.AnswersTest (ALL OK).
 */
public class AnswersTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static final boolean[] BOTH = { true, false };
  static void act(Game g, Action.Type t, String... a) { g.apply(new Action(t, a)); }
  static boolean refused(Game g, Action a) { try { g.apply(a); return false; } catch (IllegalArgumentException e) { return true; } }
  static String text(String code) { for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) return t; throw new IllegalStateException(code); }
  /** A new game (on) or one without ANSWERS_1110 (as a game of 0.1.132 replays). A refused action replays the game, which
   *  brings the option back: the tests below make none on a game with the option taken out. */
  static Game game(Scenario sc, long seed, boolean on, String... opts) {
    Game g = new Game(sc, new Random(seed));
    g.start(new TreeSet<>(Arrays.asList(opts)));
    if (!on) g.options.remove(Game.ANSWERS_1110);
    check(g.option(Game.ANSWERS_1110) == on, "option ANSWERS_1110 " + on);
    return g;
  }
  /** A new game started without one of the options new games carry (as a game of an earlier version starts). */
  static Game startWithout(Scenario sc, long seed, String drop, String... opts) {
    Game g = new Game(sc, new Random(seed));
    List<String> args = new ArrayList<>(Game.startAction(new TreeSet<>(Arrays.asList(opts))).args); args.remove(drop);
    g.apply(new Action(Action.Type.CONCEDE, args.toArray(new String[0])));
    check(!g.option(drop) && g.option(Game.ANSWERS_1110), "started without " + drop);
    return g;
  }
  static Game rolica(boolean on, String... opts) { Game g = game(Scenario.parse(Scenario.ROLICA), 5, on, opts); if (g.gmtDeck()) { EngineTest.tacHand(g, Side.TOP); EngineTest.tacHand(g, Side.BOTTOM); } return g; }
  /** Plays the Pre-Battle rolls (Mother Russia) at random until the cards are dealt: the deal comes last (0.1.189). */
  static void dealt(Game g) {
    Random r = new Random(5);
    for (int i = 0; i < 60 && cards(g) == 0 && g.decision() != null; i++) RandomPlayer.step(g, r);
  }
  static int cards(Game g) {
    int n = 0;
    for (Side s : Side.values()) { n += g.hands.get(s).size(); for (String x : Arrays.asList("L", "C", "R")) n += g.corpsHand(s, x).size(); }
    return n;
  }
  static Action override(Game g, String... args) {
    List<String> l = new ArrayList<>(); l.add(g.active().name()); l.addAll(Arrays.asList(args)); l.add("test");
    return new Action(Action.Type.OVERRIDE, l.toArray(new String[0]));
  }
  static boolean free(Game g, Hex h) { return h != null && g.board.onBoard(h) && g.unitAt(h) == null && g.leaderAt(h) == null; }

  public static void main(String[] a) {
    skirmish(); leaderRetreat(); bonusAfterRoll(); corunna(); reposition(); fallBack(); handCorrections(); overrideCard(); corpsHand();
    System.out.println(checks + " checks, " + fails + " failed");
    System.out.println(fails == 0 ? "AnswersTest ALL OK" : "AnswersTest FAILED");
    if (fails > 0) System.exit(1);
  }

  // ------------------------------------------------------------------ 1. Light Infantry Skirmish (#164)

  /** Rolica, GMT deck, the British Light Infantry ordered and moving with Light Infantry Skirmish in hand. It moves 1 hex,
   *  the card is played (after moving: its way back is to where it started the turn), it moves 1 more, an enemy unit
   *  is put 2 hexes from it, and it fires. mode 0: stays, 1: goes back, 2: its starting hex taken by a friendly unit. */
  static void skirmishCase(boolean on, int mode) {
    Game g = rolica(on, "DECK:GMT90");
    EngineTest.tacHand(g, Side.TOP, Tactician.LIGHT_INFANTRY_SKIRMISH);
    Piece li = EngineTest.at(g, "9,2");   // the British Light Infantry
    EngineTest.playCard(g, Card.PROBE_CENTER);
    act(g, Action.Type.ORDER, String.valueOf(li.id)); act(g, Action.Type.ORDER, String.valueOf(EngineTest.at(g, "6,2").id));   // (a second unit keeps the phase open)
    act(g, Action.Type.ORDERS_DONE); EngineTest.pass(g);
    Hex start = li.hex;
    Hex one = null; for (Map.Entry<Hex, Integer> e : g.reachable(li).entrySet()) if (e.getValue() == 1 && free(g, e.getKey()) && g.board.terrain(e.getKey()) == Terrain.CLEAR) { one = e.getKey(); break; }
    act(g, Action.Type.MOVE, String.valueOf(li.id), one.toString());
    String o = "TAC:LIGHT_INFANTRY_SKIRMISH:" + li.id;
    if (on) act(g, Action.Type.RESPOND, o);
    else { li.tac = Tactician.LIGHT_INFANTRY_SKIRMISH; li.skirmishFrom = start; g.tacHands.get(Side.TOP).clear(); }   // (legacy: played after the orders)
    check(li.tac == Tactician.LIGHT_INFANTRY_SKIRMISH && start.equals(li.skirmishFrom), "1. played after moving: its way back is its starting hex (" + on + ")");
    Hex two = null; for (Map.Entry<Hex, Integer> e : g.reachable(li).entrySet()) if (free(g, e.getKey()) && g.board.terrain(e.getKey()) == Terrain.CLEAR && Board.distance(e.getKey(), start) == 2) { two = e.getKey(); break; }
    if (two != null) act(g, Action.Type.MOVE, String.valueOf(li.id), two.toString());
    Hex at = li.hex;
    // an enemy unit 2 hexes away, in sight
    Piece en = PlaceMovesTest.enemy(g); Hex tgt = null;
    for (Hex h : g.board.allHexes()) if (Board.distance(at, h) == 2 && free(g, h) && g.board.terrain(h) == Terrain.CLEAR && Combat.los(g, at, h, false) && !h.equals(start)) { tgt = h; break; }
    en.hex = tgt;
    if (mode == 2) { Piece mate = null; for (Piece p : g.own(Side.TOP)) if (!p.isLeader() && p != li && p.hex != null && g.leaderAt(p.hex) == null) { mate = p; break; } mate.hex = start; }
    if (g.decision().kind == Kind.MOVE) act(g, Action.Type.MOVES_DONE);
    EngineTest.pass(g);
    check(g.decision().kind == Kind.COMBAT && Combat.targets(g, li).contains(tgt), "1. the skirmisher may fire at " + tgt + " (" + on + ", " + g.decision().kind + ")");
    act(g, Action.Type.ATTACK, String.valueOf(li.id), tgt.toString());
    Random r = new Random(3);
    for (int i = 0; i < 40; i++) {
      Decision d = g.decision();
      if (d == null || g.phase == Game.Phase.OVER || d.kind == Kind.COMBAT || (d.kind == Kind.ADVANCE && d.pieces.contains(li.id))) break;
      RandomPlayer.step(g, r);
    }
    Decision d = g.decision();
    boolean asked = d.kind == Kind.ADVANCE && d.pieces.contains(li.id);
    if (mode == 2) {
      check(!asked || !on, "1. its starting hex taken: no choice, the game moves on (" + on + ", " + d.kind + ")");
      if (!on) check(!asked, "1. legacy: no way back to a taken hex either");
      return;
    }
    check(asked, "1. after its fire: the way back is offered (" + on + ")");
    if (!asked) return;
    Set<Hex> want = new HashSet<>(on ? Arrays.asList(start, at) : Collections.singletonList(start));
    check(new HashSet<>(d.hexes).equals(want), "1. offered " + d.hexes + ", want " + want + " (" + on + ")");
    if (!on) { check(d.canDecline, "1. legacy: stay by declining"); return; }
    act(g, Action.Type.ADVANCE, (mode == 0 ? at : start).toString());
    check(li.hex.equals(mode == 0 ? at : start), "1. " + (mode == 0 ? "stays where it fired from" : "goes back to its starting hex") + ": " + li.hex);
    check(!(g.decision().kind == Kind.ADVANCE && g.decision().pieces.contains(li.id)), "1. the choice is made once");
    check(g.log().get(g.log().size() - 1).length() > 0 && (mode != 0 || String.join("\n", g.log()).contains("Light Infantry Skirmish")), "1. logged");
  }
  static void skirmish() {
    for (int mode = 0; mode < 3; mode++) skirmishCase(true, mode);
    skirmishCase(false, 0); skirmishCase(false, 2);
    // an enemy Leader on the starting hex, or the way back cut off by enemy units: no legal way back
    { Game g = rolica(true, "DECK:GMT90"); Piece li = PlaceMovesTest.light(g);
      g.options.remove(Game.ANSWERS_1110B);   // the route traced, as ANSWERS_1110 had it (Answers2Test: the hex itself)
      Hex start = li.hex, there = null;
      for (Hex h : g.board.allHexes()) if (Board.distance(h, start) == 2 && free(g, h) && !g.impassable(h, li)) { there = h; break; }
      li.tac = Tactician.LIGHT_INFANTRY_SKIRMISH; li.skirmishFrom = start; li.hex = there;
      check(Tactics.skirmishBackOk(g, li), "1. an empty starting hex 2 away: legal");
      Piece el = null; for (Piece p : g.pieces) if (p.isLeader() && p.side == Side.BOTTOM && p.hex != null) { el = p; break; }
      Hex eh = el.hex; el.hex = start;
      check(!Tactics.skirmishBackOk(g, li), "1. an enemy Leader on the starting hex: not legal");
      el.hex = eh;
      Piece fl = null; for (Piece p : g.pieces) if (p.isLeader() && p.side == Side.TOP && p.hex != null && g.unitAt(p.hex) == null) { fl = p; break; }
      if (fl != null) { Hex fh = fl.hex; fl.hex = start; check(Tactics.skirmishBackOk(g, li), "1. a friendly lone Leader there: legal (he joins it)"); fl.hex = fh; }
      // ring the skirmisher with enemy units: no way back
      List<Piece> en = new ArrayList<>(); for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader() && p.hex != null) en.add(p);
      Map<Piece, Hex> was = new HashMap<>(); int k = 0;
      for (Hex n : g.board.neighbours(there)) { if (k >= en.size()) break; if (g.unitAt(n) != null && g.unitAt(n).side == Side.TOP) continue; Piece e = en.get(k++); was.put(e, e.hex); e.hex = n; }
      boolean ringed = true; for (Hex n : g.board.neighbours(there)) { Piece u = g.unitAt(n); if (u == null || u.side == Side.TOP) { if (!g.impassable(n, li)) ringed = false; } }
      if (ringed) check(!Tactics.skirmishBackOk(g, li), "1. cut off by enemy units: not legal");
      for (Map.Entry<Piece, Hex> e : was.entrySet()) e.getKey().hex = e.getValue();
    }
  }

  // ------------------------------------------------------------------ 2. Leader retreat (#171)

  static void leaderRetreat() {
    int choice = 0, positions = 0, throughLdr = 0;
    for (boolean ldrBlock : BOTH) {
      Game g = rolica(true);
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
        l.hex = h; blocker.hex = b; positions++;
        Combat.LeaderRetreatProc lr = new Combat.LeaderRetreatProc(l.id, Side.BOTTOM);
        Map<Hex, List<Hex>> nw = lr.paths(g, l, new boolean[1]);
        g.options.remove(Game.ANSWERS_1110);
        Map<Hex, List<Hex>> b11 = lr.paths(g, l, new boolean[1]);   // RULES_1110B: escape only when all blocked
        g.options.remove(Game.RULES_1110B);
        Map<Hex, List<Hex>> old = lr.paths(g, l, new boolean[1]);   // before both
        g.options.add(Game.RULES_1110B); g.options.add(Game.ANSWERS_1110);
        boolean clean = false, dirty = false;
        for (List<Hex> p : nw.values()) { if (Combat.LeaderRetreatProc.blocked(g, p, l) == 0) clean = true; else dirty = true; }
        if (clean && dirty) choice++;
        // every destination of RULES_1110B is still offered; and every one the earliest games offered (more through a lone Leader)
        for (Hex d : b11.keySet()) check(nw.containsKey(d), "2. a RULES_1110B destination kept: " + h + " -> " + d);
        for (Hex d : old.keySet()) check(nw.containsKey(d), "2. a legacy destination kept: " + h + " -> " + d);
        for (Hex d : nw.keySet()) if (!old.containsKey(d)) { check(ldrBlock, "2. only a lone enemy Leader opens a new destination: " + h + " -> " + d); throughLdr++; }
        // with a unit behind him, he may choose the path through it (its escape) though a clear one exists
        if (!ldrBlock) for (Map.Entry<Hex, List<Hex>> e : old.entrySet()) if (Combat.LeaderRetreatProc.blocked(g, e.getValue(), l) > 0)
          check(nw.containsKey(e.getKey()) && Combat.LeaderRetreatProc.enemyCount(g, nw.get(e.getKey()), l) == Combat.LeaderRetreatProc.enemyCount(g, e.getValue(), l), "2. the path through the enemy offered, with its escapes: " + e.getKey());
        l.hex = lh; blocker.hex = bh;
      }
    }
    check(positions > 100 && choice > 0 && throughLdr > 0, "2. coverage: positions " + positions + ", clear and escape paths both offered " + choice + ", through a lone Leader " + throughLdr);
    System.out.println("2. #171: positions " + positions + ", a clear retreat and a path through the enemy both offered " + choice + ", new destinations through a lone enemy Leader " + throughLdr);
    // taking the path through an enemy unit rolls the Leader Escape
    { Game g = rolica(true);
      Piece l = null; for (Piece p : g.pieces) if (p.isLeader() && p.side == Side.TOP && p.hex != null) { l = p; break; }
      Piece eu = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader() && p.hex != null) { eu = p; break; }
      boolean done = false;
      for (Hex h : g.board.allHexes()) {
        if (done || g.board.isBaseline(h, Side.TOP) || !free(g, h)) continue;
        List<Hex> rear = g.board.rearNeighbours(h, Side.TOP);
        if (rear.size() != 2 || !free(g, rear.get(0)) || !free(g, rear.get(1)) || g.impassable(rear.get(0), l) || g.impassable(rear.get(1), l)) continue;
        l.hex = h; eu.hex = rear.get(0);
        Combat.LeaderRetreatProc lr = new Combat.LeaderRetreatProc(l.id, Side.BOTTOM);
        Map<Hex, List<Hex>> ps = lr.paths(g, l, new boolean[1]);
        Hex via = null; for (Map.Entry<Hex, List<Hex>> e : ps.entrySet()) if (Combat.LeaderRetreatProc.enemyCount(g, e.getValue(), l) > 0) { via = e.getKey(); break; }
        if (via == null || !ps.containsKey(rear.get(1))) continue;
        int rolls = g.rolls.size();
        check(lr.accept(g, new Action(Action.Type.LEADER_RETREAT, via.toString())), "2. the path through the enemy may be taken");
        check(g.rolls.size() == rolls + 1 && g.rolls.get(rolls).title.key.equals("roll.escape"), "2. ... with its Leader Escape roll");
        done = true;
      }
      check(done, "2. an escape case found");
    }
  }

  // ------------------------------------------------------------------ Corunna and Friedland, 16 Nov 2026 (0.1.159)

  static void corunna() {
    // Leader Bonus Orders while ordering (LBO_ORDERING): no window before the orders; played from the hand among the orders
    Game g = rolica(true, "DECK:GMT90");
    check(g.option(Game.LBO_ORDERING), "C1. new games play Leader Bonus Orders while ordering");
    EngineTest.tacHand(g, Side.TOP, Tactician.LEADER_BONUS_ORDERS);
    EngineTest.playCard(g, Card.PROBE_CENTER);
    check(g.decision().kind == Kind.ORDER, "C1. straight to the orders: " + g.decision().kind + " " + g.decision().msg.key);
    List<String> lbo = g.tacDuringMove(Side.TOP);
    check(!lbo.isEmpty() && lbo.stream().allMatch(o -> o.startsWith("TAC:LEADER_BONUS_ORDERS:")), "C1. offered while ordering: " + lbo);
    int first = g.decision().pieces.get(0);
    act(g, Action.Type.ORDER, String.valueOf(first));
    String pick = null; for (String o : g.tacDuringMove(Side.TOP)) { Piece q = g.piece(Integer.parseInt(o.split(":")[2])); if (!q.isLeader() && !q.ordered) { pick = o; break; } }
    check(pick != null, "C1. still offered after an order");
    if (pick != null) {
      Piece q = g.piece(Integer.parseInt(pick.split(":")[2]));
      act(g, Action.Type.RESPOND, pick);
      check(q.ordered && q.extraOrder && g.decision().kind == Kind.ORDER, "C1. the bonus order given, the ordering goes on");
      check(g.tacDuringMove(Side.TOP).isEmpty(), "C1. the card is spent");
    }
    // Epic: an empty card slot at the turn's end (Friedland online: NullPointerException)
    check(Epic.sectionOf(null) == null, "C2. an empty card slot has no section");
  }

  // ------------------------------------------------------------------ 3. Leader Bonus Orders after an Élan or Rally roll

  static void bonusAfterRoll() {
    for (boolean on : BOTH) for (Card c : new Card[] { Card.ELAN, Card.RALLY }) {
      Game g = rolica(on, "DECK:GMT90");
      g.options.remove(Game.LBO_ORDERING);   // the window before the orders, as in games before 0.1.159 (LboOrderingTest below has the new way)
      EngineTest.tacHand(g, Side.TOP, Tactician.LEADER_BONUS_ORDERS);
      Piece u = EngineTest.at(g, "6,1");
      if (c == Card.RALLY) { EngineTest.at(g, "6,2").blocks = 2; EngineTest.at(g, "12,1").blocks = 2; EngineTest.at(g, "12,2").blocks = 2; }
      EngineTest.playCard(g, c);
      check(g.decision().kind == Kind.RESPOND && g.decision().msg.key.equals("prompt.tactician.BEFORE_ORDERS"), "3. " + c + ": Leader Bonus Orders offered before the orders, as before (" + on + ")");
      act(g, Action.Type.RESPOND, "PASS");
      Decision d = g.decision();
      boolean offered = d.kind == Kind.RESPOND && d.msg.key.equals("prompt.tactician.AFTER_ROLL");
      check(offered == on, "3. " + c + ": offered after the roll (" + on + "): " + d.kind + " " + d.msg.key);
      if (!offered) { check(d.kind == Kind.SELECT_PIECE, "3. legacy: on to the units (" + d.kind + ")"); continue; }
      check(d.options.contains("TAC:LEADER_BONUS_ORDERS:" + u.id) && d.options.size() <= 1 + g.own(Side.TOP).size(), "3. " + c + ": only Leader Bonus Orders: " + d.options);
      act(g, Action.Type.RESPOND, "TAC:LEADER_BONUS_ORDERS:" + u.id);
      check(u.ordered && u.extraOrder, "3. " + c + ": the bonus unit ordered");
      EngineTest.pass(g);
      d = g.decision();
      check(d.kind == Kind.SELECT_PIECE || d.kind == Kind.MOVE, "3. " + c + ": then the card's units (" + d.kind + ")");
      if (c == Card.ELAN && d.kind == Kind.SELECT_PIECE) check(!d.pieces.contains(u.id), "3. Élan: the bonus unit is not one of its units");
    }
    // the base deck: no Tactician cards
    { Game g = rolica(true); EngineTest.playCard(g, Card.ELAN); check(g.decision().kind == Kind.SELECT_PIECE, "3. base deck: no window after the roll (" + g.decision().kind + ")"); }
  }

  // ------------------------------------------------------------------ 4. Artillery Reposition: Horse Artillery that moved

  static void reposition() {
    for (boolean on : BOTH) for (boolean before : BOTH) {
      Game g = rolica(on, "DECK:GMT90");
      EngineTest.tacHand(g, Side.TOP, Tactician.ARTILLERY_REPOSITION);
      Piece ha = EngineTest.at(g, "12,2"), fr = EngineTest.at(g, "9,7");
      fr.hex = Board.parse("11,5");
      EngineTest.playCard(g, Card.ATTACK_LEFT);
      act(g, Action.Type.ORDER, String.valueOf(ha.id)); act(g, Action.Type.ORDERS_DONE);
      if (before) act(g, Action.Type.RESPOND, "TAC:ARTILLERY_REPOSITION:" + ha.id);
      EngineTest.pass(g);
      Hex to = null; for (Map.Entry<Hex, Integer> e : g.reachable(ha).entrySet()) if (e.getValue() == 1 && g.unitAt(e.getKey()) == null && Board.distance(e.getKey(), fr.hex) <= 3) { to = e.getKey(); break; }
      act(g, Action.Type.MOVE, String.valueOf(ha.id), to.toString());
      if (g.decision().kind == Kind.MOVE) act(g, Action.Type.MOVES_DONE);
      check(ha.moved == 1 && Combat.targets(g, ha).contains(fr.hex), "4. Horse Artillery moved 1 and may fire (" + on + ", " + before + ")");
      act(g, Action.Type.ATTACK, String.valueOf(ha.id), fr.hex.toString());
      Random r = new Random(2); boolean asked = false;
      for (int i = 0; i < 30; i++) {
        Decision d = g.decision();
        if (d.kind == Kind.ADVANCE && d.pieces.contains(ha.id) && d.msg.key.equals("prompt.moveAfter.REPOSITION")) { asked = true; break; }
        if (d.kind == Kind.RESPOND && d.side == Side.TOP && d.options.contains("TAC:ARTILLERY_REPOSITION:" + ha.id)) { act(g, Action.Type.RESPOND, "TAC:ARTILLERY_REPOSITION:" + ha.id); continue; }
        if (d.kind == Kind.COMBAT || g.phase == Game.Phase.OVER) break;
        RandomPlayer.step(g, r);
      }
      check(asked, "4. after its fire the moved Horse Artillery may take the 2 hexes (" + on + ", card " + (before ? "before moving" : "after battling") + ")");
    }
  }

  // ------------------------------------------------------------------ 5. Leader Orders a Fall Back

  static void fallBack() {
    for (boolean on : BOTH) {
      Game g = rolica(on, "DECK:GMT90");
      g.options.remove(Game.FALLBACK_AFTER);   // the fall back first, as before 0.1.159 (corunna() has the new order)
      EngineTest.tacHand(g, Side.BOTTOM, Tactician.LEADER_ORDERS_FALL_BACK);
      Piece du = EngineTest.at(g, "6,6"), ldr = g.leaderAt(Board.parse("6,7")), att = EngineTest.at(g, "6,2");
      ldr.hex = du.hex;   // Delaborde with the unit on the hill
      att.hex = Board.parse("6,5");
      check(g.board.terrain(du.hex) == Terrain.HILL, "5. the defender on a hill");
      EngineTest.playCard(g, Card.PROBE_CENTER);
      if (!g.decision().pieces.contains(att.id)) { check(false, "5. the attacker cannot be ordered"); continue; }
      act(g, Action.Type.ORDER, String.valueOf(att.id)); act(g, Action.Type.ORDERS_DONE); EngineTest.pass(g);
      if (g.decision().kind == Kind.MOVE) act(g, Action.Type.MOVES_DONE);
      EngineTest.pass(g);
      Hex target = du.hex;
      int onHill = Combat.dice(g, att, att.hex, target, true, true, null);
      act(g, Action.Type.ATTACK, String.valueOf(att.id), target.toString());
      Random r = new Random(4); boolean fell = false; Hex back = null; int rolledAt = -1;
      for (int i = 0; i < 40; i++) {
        Decision d = g.decision();
        if (d.kind == Kind.RESPOND && d.side == Side.BOTTOM && d.options.contains("TAC:LEADER_ORDERS_FALL_BACK")) { act(g, Action.Type.RESPOND, "TAC:LEADER_ORDERS_FALL_BACK"); fell = true; continue; }
        if (fell && d.side == Side.BOTTOM && (d.kind == Kind.RETREAT || d.kind == Kind.IGNORE_FLAGS) && !d.hexes.isEmpty()) {
          Hex pick = d.hexes.get(0); for (Hex h : d.hexes) if (g.board.terrain(h) == Terrain.CLEAR) { pick = h; break; }
          rolledAt = g.rolls.size(); back = pick; act(g, Action.Type.RETREAT, pick.toString()); break;
        }
        if (d.kind == Kind.COMBAT || g.phase == Game.Phase.OVER) break;
        RandomPlayer.step(g, r);
      }
      check(fell && back != null, "5. the defender fell back (" + on + ")");
      if (back == null) continue;
      Combat.Roll roll = null; for (int i = rolledAt; i < g.rolls.size(); i++) if (g.rolls.get(i).title.key.equals("roll.attacks")) roll = g.rolls.get(i);
      check(roll != null, "5. the attack rolled after the fall back");
      if (roll == null) continue;
      check(!g.board.terrain(back).equals(Terrain.HILL), "5. fell back off the hill to " + back);
      int want = on ? onHill : onHill + 1;   // the hill takes 1 die from infantry melee; the hex fallen back to is clear
      check(roll.faces.size() == want, "5. the attack rolls " + want + " dice (" + (on ? "the hill attacked" : "legacy: the clear hex fallen back to") + "), got " + roll.faces.size());
    }
  }

  // ------------------------------------------------------------------ 6. Hand corrections (#167)

  static Game gb(long seed, boolean on, String... more) {
    List<String> o = new ArrayList<>(Arrays.asList("DECK:GMT90", "PLAYERS:8")); o.addAll(Arrays.asList(more));
    return game(Scenario.parse(text("GB01")), seed, on, o.toArray(new String[0]));
  }
  static void handCorrections() {
    { Game g = gb(3, true);
      check(GrandBattle.on(g), "6. a Grand Battle with Corps Commanders");
      check(Overrides.handFixSeats(g).equals(Arrays.asList("L", "C", "R")), "6. the Corps Commanders' hands may be corrected: " + Overrides.handFixSeats(g));
      for (Side s : Side.values()) {
        check(!Overrides.tacFixSeats(g, s).contains("CIC") && Overrides.tacFixSeats(g, s).containsAll(Arrays.asList("L", "C", "R")), "6. " + s + ": Tactician cards for the Corps Commanders only, never the CIC: " + Overrides.tacFixSeats(g, s));
        for (String x : Arrays.asList("L", "C", "R")) {
          int h = g.corpsHand(s, x).size();
          g.apply(override(g, "DRAW", s.name(), "@" + x));
          check(g.corpsHand(s, x).size() == h + 1, "6. " + s + " " + x + " draws a Command card");
          g.apply(override(g, "DISCARD", s.name(), "@" + x));
          check(g.corpsHand(s, x).size() == h, "6. " + s + " " + x + " discards one at random");
          int t = g.tacticianHand(s, x).size();
          g.apply(override(g, "DRAW", s.name(), "TAC", "@" + x));
          check(g.tacticianHand(s, x).size() == t + 1, "6. " + s + " " + x + " draws a Tactician card");
          g.apply(override(g, "DISCARD", s.name(), "TAC", "@" + x));
          check(g.tacticianHand(s, x).size() == t && g.tacOwner.get(s).size() == g.tacHands.get(s).size(), "6. " + s + " " + x + " discards a Tactician card at random");
        }
        int ch = g.hand(s).size();
        g.apply(override(g, "DRAW", s.name()));
        check(g.hand(s).size() == ch + 1, "6. " + s + ": the CIC's Command hand as before");
      }
      Game r = Game.replay(g.scenario, g.encodedHistory());
      check(r.log().equals(g.log()), "6. corrections replay identically");
      check(refused(g, override(g, "DRAW", "TOP", "TAC", "@CIC")), "6. no Tactician card for a Grand Battle CIC");
      check(refused(g, override(g, "DRAW", "TOP", "TAC")), "6. ... nor one without a seat");
      check(refused(g, override(g, "DRAW", "TOP", "@SUB")), "6. no hand that is not in the game");
    }
    { Game g = gb(3, false); check(Overrides.handFixSeats(g).isEmpty(), "6. legacy: the CIC's hand only"); }
    { Game g = gb(3, true); g.options.remove(Game.ANSWERS_1110); check(Overrides.handFixSeats(g).isEmpty(), "6. legacy: no seat hands"); }
    // a standard game: as before, the side's hands
    { Game g = rolica(true, "DECK:GMT90");
      check(Overrides.handFixSeats(g).isEmpty() && Overrides.tacFixSeats(g, Side.TOP).equals(Collections.singletonList("CIC")), "6. a standard game: the side's own hands");
      int t = g.tacticianHand(Side.TOP).size();
      g.apply(override(g, "DRAW", "TOP", "TAC"));
      check(g.tacticianHand(Side.TOP).size() == t + 1, "6. a standard game: a Tactician card drawn as before");
    }
    // competitive: by agreement (the module asks the opponent first): the engine applies it
    { Game g = rolica(true, "DECK:GMT90", "COMPETITIVE");
      int h = g.hand(Side.TOP).size();
      check(!refused(g, override(g, "DRAW", "TOP")) && g.hand(Side.TOP).size() == h + 1, "6. a competitive game: a correction once agreed");
    }
  }

  // ------------------------------------------------------------------ 7. A unit ordered by override after the orders (#166)

  static void overrideCard() {
    int asked = 0, legacy = 0;
    for (boolean on : BOTH) for (long seed = 1; seed <= 6; seed++) {
      Game g = game(Scenario.parse(text("EPIC15")), seed, true); Random r = new Random(seed);
      for (int step = 0; step < 3000 && g.phase != Game.Phase.OVER; step++) {
        Decision d = g.decision();
        if (d != null && d.kind == Kind.MOVE && Overrides.OrderCardProc.cards(g).size() > 1) {
          Piece p = null; for (Piece q : g.own(g.active())) if (!q.isLeader() && !q.ordered && g.onField(q) && q.orderCard == null && !q.extraOrder) { p = q; break; }
          if (p != null) {
            Game c = g;   // (this game ends here: the override and the choice go into its own record, which replays)
            if (!on) c.options.remove(Game.ANSWERS_1110);
            Piece q = c.piece(p.id); Card eff = c.effective;
            List<Card> cards = Overrides.OrderCardProc.cards(c);
            c.apply(override(c, "ORDERED", String.valueOf(q.id), "1"));
            Decision cd = c.decision();
            if (on) {
              check(cd.kind == Kind.CHOOSE_CARD && new HashSet<>(cd.cards).equals(new HashSet<>(cards)), "7. EPIC: the card is asked for, among " + cards + " (" + cd.kind + " " + cd.cards + ")");
              Card pick = cards.get(cards.size() - 1 == 0 ? 0 : (int) (seed % cards.size()));
              c.apply(new Action(Action.Type.CHOOSE_CARD, pick.name()));
              // Fire and Hold and Give Them the Cold Steel order units that may not move (Mark, 27 Dec 2026): under them it
              // is not offered a move; under any other card it is
              boolean stays = pick == Card.FIRE_AND_HOLD || pick == Card.GIVE_THEM_COLD_STEEL;
              boolean offered = c.decision() != null && c.decision().kind == Kind.MOVE && c.decision().pieces.contains(q.id);
              check(c.cardFor(q) == pick && offered != stays, "7. under the card chosen (" + pick + "), and it " + (stays ? "may not move" : "may move"));
              Game rp = Game.replay(c.scenario, c.encodedHistory());
              check(rp.cardFor(rp.piece(q.id)) == pick, "7. replays under the same card");
              asked++;
            } else {
              check(cd.kind == Kind.MOVE && c.cardFor(q) == eff, "7. legacy: the turn's last card, no question");
              legacy++;
            }
            break;
          }
        }
        RandomPlayer.step(g, r);
      }
    }
    check(asked > 0 && legacy > 0, "7. coverage: asked " + asked + ", legacy " + legacy);
    System.out.println("7. #166: EPIC cases asked " + asked + ", legacy " + legacy);
    // a standard game: the turn's last card, no question
    { Game g = rolica(true);
      EngineTest.playCard(g, Card.PROBE_CENTER);
      Piece a = EngineTest.at(g, "5,2"); act(g, Action.Type.ORDER, String.valueOf(a.id)); act(g, Action.Type.ORDERS_DONE);
      Piece u = EngineTest.at(g, "12,3");
      g.apply(override(g, "ORDERED", String.valueOf(u.id), "1"));
      check(g.decision().kind == Kind.MOVE && g.cardFor(u) == Card.PROBE_CENTER, "7. a standard game: the turn's card, no question (" + g.decision().kind + ")");
    }
  }

  // ------------------------------------------------------------------ 8. Community: Corps Commander hand limit

  static void corpsHand() {
    for (boolean opt : BOTH) {
      Scenario sc = Scenario.parse(text("GB01"));
      sc.cards.put(Side.TOP, 3);   // the Russian CIC's hand 3: the Left Corps Commander's 4 is over it
      List<String> o = new ArrayList<>(Arrays.asList("DECK:GMT90", "PLAYERS:8", "GB1")); if (opt) o.add(GrandBattle.CORPS_HAND);
      Game g = startWithout(sc, 3, Game.ANSWERS_1110B, o.toArray(new String[0]));   // "not drawn" (Answers2Test: draw, then discard down)
      dealt(g);
      check(g.option(GrandBattle.CORPS_HAND) == opt, "8. option " + opt);
      int left = g.corpsHand(Side.TOP, "L").size();
      check(left == (opt ? 3 : 4), "8. the Left Corps Commander's deal " + (opt ? "capped at the CIC's 3" : "of 4 as the notes give it") + ": " + left);
      for (Side s : Side.values()) for (String x : Arrays.asList("L", "C", "R")) if (opt) check(g.corpsHand(s, x).size() <= sc.cards.get(s), "8. " + s + " " + x + " within the limit");
      int before = g.corpsHand(Side.TOP, "L").size();
      GrandBattle.corpsDraw(g, Side.TOP, "L", "log.gbDraw");
      check(g.corpsHand(Side.TOP, "L").size() == (opt ? before : before + 1), "8. a commander at the limit draws " + (opt ? "nothing" : "as before"));
      if (opt) {
        GrandBattle.hand(g, Side.TOP, "C").clear();
        GrandBattle.corpsDraw(g, Side.TOP, "C", "log.gbDraw");
        check(g.corpsHand(Side.TOP, "C").size() == 1, "8. a commander below the limit draws");
        check(GrandBattle.corpsLimit(g, Side.BOTTOM) == 6, "8. the French limit: Napoleon's hand of 6, without his extra card");
        // the CIC's Scout card goes to a commander with room
        Game.Proc sp = new GrandBattle.ScoutGiftProc(Card.SCOUT_CENTER);
        Decision d = sp.run(g);
        check(d != null && !d.options.contains("SEAT:L") && d.options.contains("SEAT:C"), "8. Scout: not to a commander at the limit: " + (d == null ? null : d.options));
      }
    }
    // not in a 2nd-edition Grand Battle, nor a standard game
    { List<String> o = Arrays.asList("DECK:GMT90", "PLAYERS:8", GrandBattle.CORPS_HAND);
      Game g = game(Scenario.parse(text("GB01")), 3, true, o.toArray(new String[0]));
      check(GrandBattle.corpsLimit(g, Side.TOP) == Integer.MAX_VALUE, "8. 2nd edition: no limit"); }
    check(Community.applies(Scenario.parse(text("GB01")), GrandBattle.CORPS_HAND) && !Community.applies(Scenario.parse(Scenario.ROLICA), GrandBattle.CORPS_HAND), "8. offered for Grand Battles only");
  }
}

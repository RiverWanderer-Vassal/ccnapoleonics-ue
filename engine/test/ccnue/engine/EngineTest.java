// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;

import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.util.*;

/** Self-contained tests (no JUnit available offline). Run: java -cp build ccnue.engine.EngineTest [games] */
public final class EngineTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static void eq(Object a, Object b, String what) { check(Objects.equals(a, b), what + " — expected " + b + ", got " + a); }

  static Game rolica(long seed) { Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(seed)); g.start(); return g; }
  static Piece at(Game g, String hex) { Piece p = g.unitAt(Board.parse(hex)); if (p == null) p = g.leaderAt(Board.parse(hex)); return p; }

  public static void main(String[] args) {
    board(); setup(); dice(); los(); ordering(); movement(); combatScripted(); squareAndRetire(); overrides(); conscripts(); shortSupplyFaces(); garrison(); autoOrderAttached(); handShown(); leaderNames(); scenarioWriter(); losThread(); optionOverride(); freshOverride(); gmtDeck(); takeCommand(); tacticianDeck(); tacticianCards(); tacticianReactions(); tacticianTiming();
    int games = args.length > 0 ? Integer.parseInt(args[0]) : 300;
    randomGames(games);
    System.out.println("passed " + pass + ", failed " + fail);
    if (fail > 0) System.exit(1);
  }

  static void board() {
    Board b = new Board(13, 9);
    eq(b.allHexes().size(), 13 * 5 + 12 * 4, "hex count");
    eq(b.neighbours(Board.hex(1, 1)).size(), 2, "corner neighbours");
    eq(b.neighbours(Board.hex(6, 5)).size(), 6, "interior neighbours");
    eq(Board.distance(Board.hex(1, 1), Board.hex(13, 1)), 12, "row distance");
    eq(Board.distance(Board.hex(1, 1), Board.hex(1, 3)), 2, "two rows down same col");
    eq(Board.distance(Board.hex(5, 6), Board.hex(6, 2)), 4, "rolica distance");
    // sections: even-row hex 4 is cut by the left dotted line; odd-row hex 4 is left only
    eq(b.screenSections(Board.hex(4, 2)), EnumSet.of(Section.SCREEN_LEFT, Section.CENTRE), "even 4 cut");
    eq(b.screenSections(Board.hex(4, 1)), EnumSet.of(Section.SCREEN_LEFT), "odd 4 left");
    eq(b.screenSections(Board.hex(9, 2)), EnumSet.of(Section.CENTRE, Section.SCREEN_RIGHT), "even 9 cut");
    eq(b.screenSections(Board.hex(10, 1)), EnumSet.of(Section.SCREEN_RIGHT), "odd 10 right");
    eq(b.flanks(Board.hex(1, 1), Side.TOP), EnumSet.of(Flank.RIGHT), "top player's right is screen left");
    eq(b.flanks(Board.hex(1, 9), Side.BOTTOM), EnumSet.of(Flank.LEFT), "bottom player's left is screen left");
    eq(b.rearNeighbours(Board.hex(5, 5), Side.BOTTOM).size(), 2, "rear neighbours");
    Game g = rolica(9);
    check(g.describe(Board.hex(4, 6)).endsWith("French Left/Center"), "boundary hex described in both sections: " + g.describe(Board.hex(4, 6)));
    check(g.describe(Board.hex(5, 5)).endsWith("French Center"), "centre hex: " + g.describe(Board.hex(5, 5)));
  }

  static void setup() {
    Game g = rolica(1);
    eq(g.hand(Side.TOP).size(), 6, "British cards");
    eq(g.hand(Side.BOTTOM).size(), 5, "French cards");
    eq(g.active(), Side.TOP, "British move first");
    eq(g.deckSize(), 70 - 11, "deck after deal");
    eq(at(g, "6,1").type.code, "LN", "Wellesley's line");
    check(g.leaderAt(Board.parse("6,1")) != null, "Wellesley attached");
    eq(at(g, "4,3").type.nation, Nation.PORTUGUESE, "Portuguese light");
    eq(at(g, "4,3").blocks, 3, "Portuguese LT 3 blocks");
    eq(at(g, "5,2").blocks, 4, "British LN 4 blocks");
    eq(at(g, "3,8").blocks, 4, "French LC 4 blocks");
    eq(g.decision().kind, Kind.PLAY_CARD, "first decision");
  }

  static void dice() {
    Game g = rolica(2);
    Piece bl = at(g, "5,2");          // British LN
    eq(Combat.dice(g, bl, bl.hex, Board.parse("5,4"), false, false, null), 5, "British LN standing fire 4+1");
    bl.moved = 1;
    eq(Combat.dice(g, bl, bl.hex, Board.parse("5,4"), false, false, null), 2, "British LN moving fire half 4 = 2");
    bl.moved = 0;
    Piece flt = at(g, "4,6");         // French LT on hill
    flt.moved = 1;
    eq(Combat.dice(g, flt, flt.hex, Board.parse("4,4"), false, false, null), 3, "French LT moving 2+1");
    flt.moved = 0;
    Piece plt = at(g, "4,3");         // Portuguese LT (3) moving -> 1 + 1
    plt.moved = 1;
    eq(Combat.dice(g, plt, plt.hex, Board.parse("4,5"), false, false, null), 2, "Portuguese LT moving round down 1+1");
    plt.moved = 0;
    Piece fa = at(g, "7,2");
    eq(Combat.dice(g, fa, fa.hex, Board.parse("7,5"), false, false, null), 2, "FA at range 3");
    eq(Types.artilleryDice(Types.type(Nation.BRITISH, "HA"), 3, 4, true), 0, "HA moved no 4-range");
    eq(Types.artilleryDice(Types.type(Nation.BRITISH, "FA"), 1, 5, false), 0, "1-block FA range 4 max");
    // French line vs infantry melee: 4 +1; target on hill and attacker not on hill: -1
    Piece fln = at(g, "5,7");
    eq(Combat.dice(g, fln, fln.hex, Board.parse("5,6"), true, false, null) >= 0, true, "melee dice computed");
    // uphill infantry ranged: target on hill
    eq(Combat.terrainReduction(g, bl, Board.parse("5,4"), Board.parse("5,6"), false), 1, "uphill -1");
    eq(Combat.terrainReduction(g, flt, Board.parse("4,6"), Board.parse("5,6"), false), 1, "hill to hill infantry ranged -1");
    eq(Combat.terrainReduction(g, flt, Board.parse("4,6"), Board.parse("5,6"), true), 0, "hill to hill melee 0");
    // fordable river: unit on it -1 both; target on it melee -1
    Piece wl = at(g, "6,1");
    eq(Combat.terrainReduction(g, wl, wl.hex, Board.parse("6,3"), false), 1, "battling out of a fordable river");
    eq(Combat.countHits(Arrays.asList(Face.INFANTRY, Face.SABRE, Face.FLAG), Arm.INFANTRY, true, true), 2, "melee hits");
    eq(Combat.countHits(Arrays.asList(Face.INFANTRY, Face.SABRE, Face.FLAG), Arm.INFANTRY, false, true), 1, "ranged ignores sabres");
    eq(Combat.countHits(Arrays.asList(Face.SABRE), Arm.CAVALRY, true, false), 0, "militia/rifles no sabre hits");
  }

  static void los() {
    Game g = rolica(3);
    // French FA on hill 7,6 to British FA at 7,2: intervening forest at 7,3 / row 4-5 clear?
    check(Combat.los(g, Board.parse("7,6"), Board.parse("7,2"), false), "line along a hexside with forest on one side only is clear");
    check(!Combat.los(g, Board.parse("9,5"), Board.parse("9,1"), false), "forest 9,3 on the line blocks");
    check(Combat.los(g, Board.parse("5,5"), Board.parse("5,3"), false), "adjacent-ish clear line 5,5->5,3 (forest is the target)");
    // units block
    check(!Combat.los(g, Board.parse("5,4"), Board.parse("5,8"), false) || g.unitAt(Board.parse("5,6")) == null, "units block");
    // hill: low to second hill blocked; 5,5 -> 5,7 passes 5,6/4,6 hill line? target hex terrain never blocks
    check(Combat.los(g, Board.parse("6,4"), Board.parse("6,6"), false), "low onto first hill");
  }

  static Game playCard(Game g, Card c) {
    // force a card into the active hand for scripted tests
    List<Card> h = g.hands.get(g.active());
    if (!h.contains(c)) { g.deck.remove(c); h.set(0, c); }
    g.decision().cards.clear(); g.decision().cards.addAll(h);
    g.apply(new Action(Action.Type.PLAY_CARD, c.name()));
    return g;
  }

  static void ordering() {
    Game g = playCard(rolica(4), Card.PROBE_CENTER);
    eq(g.decision().kind, Kind.ORDER, "order decision");
    // British centre (screen centre): 5,2 6,2 7,2 8,2 (9,2 shared) 6,1 ... Probe Center = 2
    g.apply(new Action(Action.Type.ORDER, String.valueOf(at(g, "5,2").id)));
    g.apply(new Action(Action.Type.ORDER, String.valueOf(at(g, "6,2").id)));
    boolean threw = false;
    try { g.apply(new Action(Action.Type.ORDER, String.valueOf(at(g, "7,2").id))); } catch (IllegalArgumentException e) { threw = true; }
    check(threw, "third order rejected on Probe Center");
    check(g.log().size() > 0, "log");
    // British left flank (TOP => screen right): 12,1 HC is right of screen => British LEFT
    eq(g.board.flanks(Board.parse("12,1"), Side.TOP), EnumSet.of(Flank.LEFT), "12,1 is British left");
    g.apply(new Action(Action.Type.ORDERS_DONE));
    eq(g.decision().kind, Kind.MOVE, "move phase");
  }

  static void movement() {
    Game g = playCard(rolica(5), Card.ATTACK_RIGHT); // British right = screen left: Portuguese
    Piece lc = at(g, "1,2");
    g.apply(new Action(Action.Type.ORDER, String.valueOf(lc.id)));
    g.apply(new Action(Action.Type.ORDERS_DONE));
    Map<Hex, Integer> r = g.reachable(lc);
    check(!r.containsKey(Board.parse("1,1")), "cannot enter friendly unit hex");
    check(!r.containsKey(Board.parse("2,3")), "cannot enter occupied hill");
    check(r.containsKey(Board.parse("2,2")), "can enter forest");
    check(!r.containsKey(Board.parse("2,1")) || r.get(Board.parse("2,1")) <= 3, "within 3");
    // forest stops: nothing reachable only via 2,2
    check(r.values().stream().allMatch(d -> d <= 3), "LC moves up to 3");
    g.apply(new Action(Action.Type.MOVE, String.valueOf(lc.id), "1,5"));
    eq(lc.hex, Board.parse("1,5"), "moved");
    check(g.leaderAt(Board.parse("1,5")) != null, "Trant rides with the cavalry");
    boolean threw = false;
    try { g.apply(new Action(Action.Type.MOVE, String.valueOf(lc.id), "1,4")); } catch (IllegalArgumentException e) { threw = true; }
    check(threw, "cannot move twice");
  }

  static void combatScripted() {
    // put a British LN adjacent to a French LN and melee
    Game g = playCard(rolica(6), Card.ATTACK_CENTER);
    Piece b = at(g, "5,2");
    g.apply(new Action(Action.Type.ORDER, String.valueOf(b.id)));
    g.apply(new Action(Action.Type.ORDERS_DONE));
    g.apply(new Action(Action.Type.MOVE, String.valueOf(b.id), "5,3")); // into forest: stops, cannot battle
    // the only ordered unit entered a forest (stops, may not battle) and nothing else can move or battle: the turn ends by itself
    if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    if (g.decision().kind == Kind.COMBAT) { check(!g.decision().pieces.contains(b.id), "not offered for combat"); g.apply(new Action(Action.Type.COMBAT_DONE)); }
    check(g.log().stream().noneMatch(x -> x.contains("no unit can battle")) && g.active() == Side.BOTTOM, "line infantry entering forest may not battle");
    eq(g.active(), Side.BOTTOM, "French turn");
    eq(g.hand(Side.TOP).size(), 6, "British drew a card");
  }

  static void squareAndRetire() {
    // Hand-built position: French LC attacks British LN; British may form square
    String sc = "name: Test\nboard: 13 9\nside: TOP British BRITISH cards=6\nside: BOTTOM French FRENCH cards=5 first\nbanners: 5\n"
        + "unit: TOP BRITISH LN 6,4\nunit: TOP BRITISH LN 1,1\nunit: BOTTOM FRENCH LC 6,6\nunit: BOTTOM FRENCH LN 1,9\n";
    for (long seed = 1; seed < 40; seed++) {
      Game g = new Game(Scenario.parse(sc), new Random(seed)); g.start();
      playCard(g, Card.ATTACK_CENTER);
      Piece lc = at(g, "6,6");
      eq(g.decision().kind, Decision.Kind.MOVE, "lone eligible unit ordered automatically");
      eq(lc.ordered, true, "French LC auto-ordered");
      g.apply(new Action(Action.Type.MOVE, String.valueOf(lc.id), "6,5"));
      if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
      g.apply(new Action(Action.Type.ATTACK, String.valueOf(lc.id), "6,4"));
      eq(g.decision().kind, Kind.RESPOND, "defender asked");
      check(g.decision().options.contains("SQUARE"), "square offered");
      g.apply(new Action(Action.Type.RESPOND, "SQUARE"));
      Piece ln = g.piece(1);
      check(ln.inSquare() || ln.gone, "in square");
      eq(g.hand(Side.TOP).size() + (ln.inSquare() ? 1 : 0) >= 5, true, "card moved to the track");
      // finish whatever decisions remain randomly
      Random r = new Random(seed);
      int guard = 0;
      while (g.phase() != Game.Phase.OVER && g.active() == Side.BOTTOM && guard++ < 50) step(g, r);
      check(ln.gone || ln.blocks >= 1, "square state sane");
    }
  }

  static void overrides() {
    Game g = rolica(7);
    Piece p = at(g, "5,2");
    g.apply(new Action(Action.Type.OVERRIDE, "TOP", "BLOCKS", String.valueOf(p.id), "2", "test: errata"));
    eq(p.blocks, 2, "override blocks");
    eq(g.overrideCount(), 1, "override counted");
    check(g.log().get(g.log().size() - 1).startsWith("OVERRIDE #1"), "override logged");
    boolean threw = false;
    try { g.apply(new Action(Action.Type.OVERRIDE, "TOP", "BLOCKS", String.valueOf(p.id), "3", " ")); } catch (IllegalArgumentException e) { threw = true; }
    check(threw, "override needs a reason");
  }

  // ------------------------------------------------------------------ random play

  public static void step(Game g, Random r) { RandomPlayer.step(g, r); }

  static void invariants(Game g) {
    Map<Hex, Integer> units = new HashMap<>(), leaders = new HashMap<>();
    for (Piece p : g.pieces()) {
      if (p.gone) { if (p.hex != null) throw new IllegalStateException("gone piece on board " + p); continue; }
      if (p.hex == null || !g.board.onBoard(p.hex)) throw new IllegalStateException("off board " + p);
      if (!p.isLeader() && (p.blocks < 1 || p.blocks > p.type.blocks)) throw new IllegalStateException("blocks " + p);
      Map<Hex, Integer> m = p.isLeader() ? leaders : units;
      if (m.merge(p.hex, 1, Integer::sum) > 1) throw new IllegalStateException("stacking " + p);
      if (g.impassable(p.hex, p)) throw new IllegalStateException("impassable " + p);
    }
    for (Map.Entry<Hex, Integer> e : leaders.entrySet()) {
      Piece l = g.leaderAt(e.getKey()), u = g.unitAt(e.getKey());
      if (u != null && u.side != l.side) throw new IllegalStateException("leader with enemy unit " + l);
    }
    int cards = g.deckSize() + g.discardSize() + g.hand(Side.TOP).size() + g.hand(Side.BOTTOM).size() + g.scoutDraw.size();
    for (Side s : Side.values()) for (Card c : g.squareTrack(s)) if (c != null) cards++;
    if (g.played != null && g.phase() != Game.Phase.CARD && g.phase() != Game.Phase.END && !(g.decision().kind == Kind.CHOOSE_CARD)) cards++;
    if (g.decision().kind == Kind.CHOOSE_CARD) cards += 0;
    // the time-pressure prompt (banner or second card) comes before the Scout card is discarded
    if (g.played != null && g.phase() == Game.Phase.END && g.decision().kind == Kind.RESPOND && g.decision().options.contains("SCOUT_BANNER")) cards++;
    if (cards != 70 && g.phase() != Game.Phase.OVER) throw new IllegalStateException("card count " + cards + " phase " + g.phase() + " " + g.decision().kind);
    for (Side s : Side.values()) {
      int sq = 0; for (Card c : g.squareTrack(s)) if (c != null) sq++;
      int ps = 0; for (Piece p : g.pieces()) if (p.side == s && (!p.gone && p.inSquare() || g.squareCardPending(p))) ps++;   // SQ_DEFER: out of square, its card still on the track until combat begins
      if (sq != ps) throw new IllegalStateException("square track mismatch");
    }
  }

  static void randomGames(int n) {
    int finished = 0, turns = 0, steps = 0, combats = 0;
    Map<Kind, Integer> kinds = new EnumMap<>(Kind.class);
    for (int i = 0; i < n; i++) {
      Random r = new Random(1000 + i);
      Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(5000 + i));
      g.start(i % 2 == 0 ? Collections.singleton("GRAND_BATTERY") : Collections.emptySet());
      try {
        int guard = 0;
        while (g.phase() != Game.Phase.OVER && guard++ < 4000) {
          kinds.merge(g.decision().kind, 1, Integer::sum);
          step(g, r); steps++;
          invariants(g);
        }
        if (g.phase() == Game.Phase.OVER) finished++;
        turns += g.turn();
        combats += g.rolls.size();
        // determinism: replay from encoded history reproduces the log
        Game h = Game.replay(Scenario.parse(Scenario.ROLICA), g.encodedHistory());
        if (!h.log().equals(g.log())) { check(false, "replay mismatch in game " + i); }
      } catch (RuntimeException ex) {
        check(false, "random game " + i + " crashed: " + ex);
        ex.printStackTrace(System.out);
        List<String> l = g.log(); for (int k = Math.max(0, l.size() - 12); k < l.size(); k++) System.out.println("   " + l.get(k));
        if (fail > 5) return;
      }
    }
    check(finished > n * 0.8, "most random games finish (" + finished + "/" + n + ")");
    System.out.println("random games: " + n + ", finished " + finished + ", avg turns " + (turns / Math.max(1, n)) + ", steps " + steps + ", rolls " + combats);
    System.out.println("decision kinds seen: " + kinds);
  }

  /** French Conscripts retreat 2 hexes for each flag (2026 French ARC); other Line Infantry 1. */
  static void conscripts() {
    Piece ln = new Piece(900, Side.BOTTOM, Types.Nation.FRENCH, Types.type(Types.Nation.FRENCH, "LN"), null, Board.hex(5, 5));
    eq(Combat.retreatHexes(ln, 2), 2, "French Line retreats 1 per flag");
    ln.conscript = true;
    eq(Combat.retreatHexes(ln, 1), 2, "Conscripts retreat 2 for one flag");
    eq(Combat.retreatHexes(ln, 2), 4, "Conscripts retreat 4 for two flags");
    eq(Combat.retreatHexes(ln, 0), 0, "no flags, no retreat");
  }

  /** Short Supply: an enemy unit with an attached Leader under the Classic face and the Updated Design face. The
   *  designer's Short Supply faces are withdrawn for now (Mark, 23 Dec 2026): a new game always plays Classic, whatever its
   *  options; a game saved before (no FACES_WITHDRAWN in its start) plays on as it was. */
  static void shortSupplyFaces() {
    for (boolean old : new boolean[] { false, true })
      for (boolean classic : new boolean[] { false, true }) {
        Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(1));
        Set<String> o = classic ? Collections.singleton("CLASSIC_CARDS") : Collections.emptySet();
        if (old) startBeforeWithdrawal(g, o); else g.start(o);
        Side me = g.active, foe = me.other();
        Piece withLeader = null;
        for (Piece p : g.pieces) if (!p.isLeader() && p.side == foe && g.onField(p) && g.leaderAt(p.hex) != null) withLeader = p;
        check(withLeader != null, "Rolica has an enemy unit with an attached Leader");
        if (withLeader == null) return;
        Orders.shortSupplyPick(g);
        boolean offered = g.decision.pieces.contains(withLeader.id);
        eq(offered, classic || !old, (old ? "saved game, " : "new game, ") + (classic ? "Classic" : "Updated") + " Short Supply: enemy unit with attached Leader");
        // and the replay of the saved game agrees
        eq(Game.replay(g.scenario, g.encodedHistory()).updatedFace("SHORT_SUPPLY"), old && !classic, (old ? "saved" : "new") + " game replays its Short Supply face");
      }
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(1));
    g.start(new HashSet<>(Arrays.asList("CLASSIC_CARDS", "SWAP_FACE:SHORT_SUPPLY")));
    check(!g.updatedFace("SHORT_SUPPLY") && !g.updatedFace("CALL_FORWARD_RESERVES"), "a withdrawn face cannot be swapped back to the Updated face");
    check(g.updatedFace("BREAK_THE_SQUARE") && g.updatedFace("LEADER_UNIT_REFORM"), "redrawn cards always use their new face");
    Game c = new Game(Scenario.parse(Scenario.ROLICA), new Random(1)); c.start(new HashSet<>(Arrays.asList("DECK:GMT90", "CLASSIC_CARDS", "SWAP_FACE:CALL_FORWARD_RESERVES")));
    check(c.updatedFace("CALL_FORWARD_RESERVES") && !c.updatedFace("TACTICIAN_SHORT_SUPPLY"), "Call Forward Reserves can still be swapped to its Updated face");
    check(!Game.faceOffered("SHORT_SUPPLY") && !Game.faceOffered("TACTICIAN_SHORT_SUPPLY") && Game.faceOffered("CALL_FORWARD_RESERVES"), "only Call Forward Reserves offers a choice of faces");
    List<String> ch = Overrides.changeableOptions(g);
    check(!ch.contains("SWAP_FACE:SHORT_SUPPLY") && !ch.contains("CLASSIC_CARDS"), "base deck: no card faces to change in the game: " + ch);
    List<String> cg = Overrides.changeableOptions(c);
    check(cg.contains("SWAP_FACE:CALL_FORWARD_RESERVES") && cg.contains("CLASSIC_CARDS") && !cg.contains("SWAP_FACE:TACTICIAN_SHORT_SUPPLY"), "GMT deck: only Call Forward Reserves changes face in the game: " + cg);
    // a saved game that swapped its Short Supply face during play still replays
    Game s = new Game(Scenario.parse(Scenario.ROLICA), new Random(1)); startBeforeWithdrawal(s, Collections.emptySet());
    s.apply(new Action(Action.Type.OVERRIDE, "BOTTOM", "OPTION", "SWAP_FACE:SHORT_SUPPLY", "1", "try the other face"));
    check(!s.updatedFace("SHORT_SUPPLY") && !Game.replay(s.scenario, s.encodedHistory()).updatedFace("SHORT_SUPPLY"), "a saved game's face swap replays");
  }
  /** A game started as before 0.1.497, when the designer's Short Supply faces could be chosen. */
  static void startBeforeWithdrawal(Game g, Set<String> o) {
    Action a = Game.startAction(o); a.args.remove(Game.FACES_WITHDRAWN); g.apply(a);
  }

  /** Garrison: an infantry unit leaving a building may leave a 1-block Garrison; it gives no banner; a friendly unit
   *  relieves it by moving in. */
  static void garrison() {
    Game g = pass(gmt(5, "DECK:GMT90"));
    check(g.option("GARRISON"), "the GMT deck turns Garrison on");
    Hex town = null; for (Hex h : g.board.allHexes()) if (g.garrisonTerrain(h) && g.unitAt(h) == null && g.leaderAt(h) == null) { town = h; break; }
    check(town != null, "Rolica has a building hex"); if (town == null) return;
    Piece u = null; for (Piece p : g.pieces) if (!p.isLeader() && !p.gone && p.side == g.active && p.arm() == Types.Arm.INFANTRY && p.blocks >= 2) { u = p; break; }
    g.push(new Game.GarrisonProc(u.id, town)); g.pump();
    check(g.decision().kind == Kind.RESPOND && g.decision().options.contains("GARRISON"), "the Garrison choice is offered");
    int before = g.pieces.size();
    g.apply(new Action(Action.Type.RESPOND, "GARRISON"));
    Piece gar = g.unitAt(town);
    check(g.pieces.size() == before + 1 && gar != null && gar.type.is(Types.Trait.GARRISON), "a Garrison is left in the building");
    if (gar == null) return;
    eq(gar.blocks, 1, "the Garrison is 1 block"); eq(gar.side, u.side, "the Garrison is the unit's side");
    check(gar.type.move == 0, "a Garrison does not move");
    int banners = g.banners(u.side.other());
    g.eliminate(gar, u.side.other(), "eliminated");
    eq(g.banners(u.side.other()), banners, "an eliminated Garrison gives no banner");
    check(Text.EN.piece(g, gar).contains("Garrison"), "the Garrison has a name: " + Text.EN.piece(g, gar));
  }

  /** Auto ordering ignores an attached Leader: the unit is ordered for the player, but the orders stay open to
   *  confirm or change (Mark, 3 Nov 2026). */
  static void autoOrderAttached() {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(2)); g.start();
    Side s = g.active; Piece u = null, l = null;
    for (Piece p : g.pieces) if (!p.isLeader() && !p.gone && p.side == s && g.leaderAt(p.hex) != null && g.board.flanks(p.hex, s).size() == 1) { u = p; l = g.leaderAt(p.hex); break; }
    check(u != null, "a unit with an attached Leader in one section"); if (u == null) return;
    Board.Flank f = g.board.flanks(u.hex, s).iterator().next();
    for (Piece p : g.pieces) if (p != u && p != l && p.side == s && !p.gone && p.hex != null && g.board.flanks(p.hex, s).contains(f)) { p.gone = true; p.hex = null; }
    Card probe = Card.valueOf("PROBE_" + f.name());
    g.hands.get(s).add(probe);
    g.apply(new Action(Action.Type.PLAY_CARD, probe.name()));
    eq(g.decision().kind, Kind.ORDER, "orders stay open when a Leader is attached");
    check(u.ordered && !l.ordered, "the unit is ordered for the player, its Leader goes with it");
    check(g.log().get(g.log().size() - 1).contains("ordered for you"), "the log says so: " + g.log().get(g.log().size() - 1));
    g.apply(new Action(Action.Type.UNORDER, String.valueOf(u.id)));
    check(!u.ordered, "the player can un-order it");
  }

  /** The line of sight thread (Mark, 20 Nov 2026): its blocking hexes agree with the rules' line of sight, every pair of hexes. */
  static void losThread() {
    int pairs = 0, blocked = 0, bad = 0, worksSeen = 0;
    for (String code : new String[] { "B002", "B005" }) {
      String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) text = t;
      Game g = new Game(Scenario.parse(text), new Random(1)); g.start();
      List<Board.Hex> all = new ArrayList<>(g.board.allHexes());
      for (Board.Hex a : all) for (Board.Hex b : all) {
        if (a.equals(b) || Board.distance(a, b) > 5) continue;
        pairs++;
        Set<Board.Hex> bl = Combat.losBlockers(g, a, b, false);
        if ((bl == null) != Combat.los(g, a, b, false)) bad++;
        if (bl != null) { blocked++; for (Board.Hex h : bl) if (h.equals(a) || h.equals(b)) bad++; }
        if (Combat.fieldWorksProtect(g, b, a) != null) worksSeen++;
      }
    }
    check(bad == 0 && blocked > 0 && blocked < pairs, "line of sight thread: blockers agree with the rules (" + blocked + " of " + pairs + " blocked)");
    check(worksSeen > 0, "line of sight thread: Field Works tested at Talavera");
  }

  /** Save scenario (Mark, 20 Nov 2026): the battle as it stands written back as scenario text that reads the same. */
  /** Every built-in scenario's Leaders have plain names (Mark, 23 Nov 2026, MD15 "leaders messed up": names copied with
   *  the v5.1 counters' HTML), and each Leader of Honor placed on the map is a Leader of that name. */
  static void leaderNames() {
    int bad = 0;
    for (String t : Scenario.builtIn()) {
      Scenario s = Scenario.parse(t);
      for (String[] l : s.leaders) if (l[2] == null || l[2].matches(".*[<>&;´].*")) { bad++; System.out.println("leader name: " + s.code + " " + l[2]); }
      for (String[] h : s.honors) {
        if (h[2] != null || (h.length > 3 && h[3] != null) || (h.length > 4 && h[4] != null)) continue;   // replaces=, offboard, flipifl
        boolean found = false; for (String[] l : s.leaders) if (l[0].equals(h[0]) && l[2].replace('_', ' ').equals(h[1])) found = true;
        boolean arrives = t.contains("leader=" + h[1].replace(' ', '_')) || t.contains("leader=" + h[1]);
        if (!found && !arrives) { bad++; System.out.println("honor without its Leader: " + s.code + " " + h[1]); }
      }
    }
    check(bad == 0, "built-in scenarios: plain Leader names, each Leader of Honor on the map or arriving (" + bad + " problems)");
  }
  static void scenarioWriter() {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(3)); g.start();
    check(g.beforeFirstCard(), "a new game is before its first card");
    Piece u = null; for (Piece p : g.pieces) if (!p.isLeader() && p.hex != null && g.leaderAt(p.hex) == null) { u = p; break; }
    Board.Hex to = null; for (Board.Hex h : g.board.allHexes()) if (g.unitAt(h) == null && g.leaderAt(h) == null && g.board.terrain(h) == Board.Terrain.CLEAR) { to = h; break; }
    u.hex = to; u.blocks = u.blocks - 1;   // as a Manual move and hit would leave it
    String text = ScenarioWriter.write(g, "U1", "Rolica (mine)", "Tester");
    Scenario s = Scenario.parse(text);
    eq(s.code, "U1", "the new code"); eq(s.name, "Rolica (mine)", "the new name"); check(!s.official, "never official");
    eq(s.collection, ScenarioWriter.COLLECTION, "listed under My scenarios");
    Game h = new Game(s, new Random(3)); h.start();
    Piece v = h.unitAt(to);
    check(v != null && v.type == u.type && v.blocks == u.blocks, "the unit moved and hit is where it was left, as strong");
    List<String> a = ScenarioWriter.pieceLines(g), b = ScenarioWriter.pieceLines(h); Collections.sort(a); Collections.sort(b);
    eq(b, a, "every piece as it stood");
    eq(h.scenario.terrain, g.scenario.terrain, "the terrain kept");
    g.apply(new Action(Action.Type.PLAY_CARD, g.hand(g.active).get(0).name()));
    check(!g.beforeFirstCard(), "after a card is played it is too late");
  }

  /** The Command hand's size shown keeps the card played this turn (Mark, 20 Nov 2026, "Command size preservation"). */
  static void handShown() {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(2)); g.start();
    Side s = g.active, o = s == Side.TOP ? Side.BOTTOM : Side.TOP; int n = g.hand(s).size(), m = g.handShown(o);
    eq(g.handShown(s), n, "before the play: the hand as it is");
    String c = g.hand(s).get(0).name();
    g.apply(new Action(Action.Type.PLAY_CARD, c));
    eq(g.hand(s).size(), n - 1, "the card has left the hand");
    eq(g.handShown(s), n, "the size shown keeps the card played this turn");
    eq(g.handShown(o), m, "the other side's size is unchanged");
  }

  /** Optional rules can be changed during the game as a logged override (Mark, 3 Nov 2026); the deck's own rules cannot. */
  static void optionOverride() {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(4)); g.start();
    check(!g.option("GRAND_BATTERY"), "base deck: Grand Battery off by default");
    g.apply(new Action(Action.Type.OVERRIDE, "BOTTOM", "OPTION", "GRAND_BATTERY", "1", "agreed before the game"));
    check(g.option("GRAND_BATTERY"), "Grand Battery switched on in the game");
    check(g.log().get(g.log().size() - 1).contains("OVERRIDE") || g.log().get(g.log().size() - 1).contains("Grand Battery"), "logged as an override: " + g.log().get(g.log().size() - 1));
    boolean swapRefused = false;   // the designer's Short Supply faces are withdrawn: nothing to swap in a new game
    try { g.apply(new Action(Action.Type.OVERRIDE, "BOTTOM", "OPTION", "SWAP_FACE:SHORT_SUPPLY", "1", "try the other face")); } catch (IllegalArgumentException e) { swapRefused = true; }
    check(swapRefused && !g.updatedFace("SHORT_SUPPLY"), "no Short Supply face swap in a new game");
    boolean refused = false;
    try { g.apply(new Action(Action.Type.OVERRIDE, "BOTTOM", "OPTION", "DECK:GMT90", "1", "no")); } catch (IllegalArgumentException e) { refused = true; }
    check(refused && !g.option("DECK:GMT90"), "the deck cannot be changed in the game");
    Game r = Game.replay(g.scenario, g.encodedHistory());
    check(r.option("GRAND_BATTERY") && !r.updatedFace("SHORT_SUPPLY"), "option changes survive a replay");
    check(!Overrides.changeableOptions(g).contains("SUVOROV") && !Overrides.changeableOptions(g).contains("LATE_WAR"), "army variants locked once the set-up is over");
    Game gm = gmt(4, "DECK:GMT90");
    check(!Overrides.changeableOptions(gm).contains("GRAND_BATTERY") && !Overrides.changeableOptions(gm).contains("GARRISON"), "GMT deck: Grand Battery and Garrison stay on");
  }

  /** "Allow it to move and battle again": in its own turn the unit is ordered again; in the other side's turn it acts at
   *  once, out of turn, and play resumes exactly where it was (Mark's report, 3 Nov 2026: it was accepted but did nothing). */
  static void freshOverride() {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(6)); g.start();
    Side me = g.active, foe = me.other();
    check(g.decision().kind == Kind.PLAY_CARD && g.decision().side == me, "game starts with a card to play");
    Piece u = null; for (Piece p : g.pieces) if (!p.isLeader() && !p.gone && p.side == foe && g.moveAllowance(p) > 0) { u = p; break; }
    Decision before = g.decision();
    g.apply(new Action(Action.Type.OVERRIDE, foe.name(), "FRESH", String.valueOf(u.id), "forgot to move it"));
    check(g.decision().kind == Kind.MOVE && g.decision().side == foe && g.decision().pieces.contains(u.id), "out of turn: the unit may move now");
    Hex to = null; for (Hex h : g.reachable(u).keySet()) if (!h.equals(u.hex)) { to = h; break; }
    check(to != null, "it has somewhere to go"); if (to == null) return;
    g.apply(new Action(Action.Type.MOVE, String.valueOf(u.id), to.toString()));
    check(u.hex.equals(to), "it moved");
    while (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    if (g.decision().kind == Kind.COMBAT && g.decision().side == foe) g.apply(new Action(Action.Type.COMBAT_DONE));
    check(g.decision().kind == before.kind && g.decision().side == me && g.active == me, "play resumes where it was: " + g.decision());
    Game r = Game.replay(g.scenario, g.encodedHistory());
    check(r.log().equals(g.log()), "the out-of-turn action replays identically");
  }

  /** Pass any open Tactician window (GMT deck). */
  static Game pass(Game g) {
    while (g.decision() != null && g.decision().kind == Kind.RESPOND && g.decision().options.contains("PASS")) g.apply(new Action(Action.Type.RESPOND, "PASS"));
    return g;
  }
  /** A game begun as one of an older version did, without these rule options (they stay off through any replay,
   *  where removing them from the live game's options would not). */
  static Game startWithout(Scenario sc, long seed, Set<String> opts, String... without) {
    Game g = new Game(sc, new Random(seed)); Action st = Game.startAction(opts);
    for (String w : without) st.args.remove(w);
    g.apply(st); return g;
  }
  static Game gmt(long seed, String deck) { Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(seed)); g.start(Collections.singleton(deck)); return g; }
  /** A game started as before 0.1.69 (every ordered-unit Tactician card after ordering), as saved games replay. */
  static Game gmtOld(long seed, String deck) { Game.legacyStart = true; try { return gmt(seed, deck); } finally { Game.legacyStart = false; } }

  /** The GMT decks: 90 and 75 cards, no First Strike or Short Supply Command cards, Grand Battery and Garrison on. */
  static void gmtDeck() {
    for (String d : new String[] { "DECK:GMT90", "DECK:GMT75" }) {
      Game g = gmt(3, d);
      List<Card> all = new ArrayList<>(g.deck); all.addAll(g.discard); for (Side s : Side.values()) all.addAll(g.hands.get(s));
      eq(all.size(), d.endsWith("90") ? 90 : 75, d + " size");
      check(!all.contains(Card.FIRST_STRIKE) && !all.contains(Card.SHORT_SUPPLY), d + ": no First Strike / Short Supply Command cards");
      eq(Collections.frequency(all, Card.TAKE_COMMAND_ANY), 3, d + ": 3 Take Command Any Section");
      check(g.option("GRAND_BATTERY") && g.option("GARRISON"), d + ": Grand Battery and Garrison always on");
    }
    Game b = rolica(3);
    check(!b.gmtDeck() && !b.option("GARRISON"), "base deck by default, Garrison off");
  }

  /** Take Command: the Leader, his unit, then up to 3 linked hexes; or one unit of the player's choice. */
  static void takeCommand() {
    Game g = pass(playCard(gmt(4, "DECK:GMT90"), Card.TAKE_COMMAND_ANY));
    eq(g.decision().kind, Kind.ORDER, "Take Command: order decision");
    Piece w = g.leaderAt(Board.parse("6,1")); Piece wu = g.unitAt(Board.parse("6,1"));
    g.apply(new Action(Action.Type.ORDER, String.valueOf(w.id)));
    check(wu.ordered, "the Leader's own unit is ordered with him");
    // add linked units one by one: always one adjacent to the Leader or to an ordered hex
    Set<Hex> chain = new HashSet<>(); chain.add(w.hex); int added = 0;
    while (added < 3) {
      Piece next = null;
      for (int id : g.decision().pieces) { Piece p = g.piece(id); if (p.ordered || p.isLeader()) continue; for (Hex h : chain) if (Board.distance(p.hex, h) == 1) next = p; }
      if (next == null) break;
      g.apply(new Action(Action.Type.ORDER, String.valueOf(next.id))); chain.add(next.hex); added++;
    }
    eq(added, 3, "three linked hexes ordered");
    boolean threw = false; Piece far = null;
    for (Piece p : g.pieces) if (p.side == g.active() && !p.isLeader() && g.onField(p) && !p.ordered) far = p;
    try { g.apply(new Action(Action.Type.ORDER, String.valueOf(far.id))); } catch (IllegalArgumentException e) { threw = true; }
    check(threw, "no fourth hex");
    // a unit not linked to the chain is refused even with room left
    Game h = pass(playCard(gmt(4, "DECK:GMT90"), Card.TAKE_COMMAND_ANY));
    h.apply(new Action(Action.Type.ORDER, String.valueOf(h.leaderAt(Board.parse("6,1")).id)));
    threw = false;
    try { h.apply(new Action(Action.Type.ORDER, String.valueOf(h.unitAt(Board.parse("12,1")).id))); } catch (IllegalArgumentException e) { threw = true; }
    check(threw, "a unit away from the Leader cannot be ordered");
    // the alternative: one unit of the player's choice, and nothing else
    Game k = pass(playCard(gmt(4, "DECK:GMT90"), Card.TAKE_COMMAND_LEFT));
    k.apply(new Action(Action.Type.ORDER, String.valueOf(k.unitAt(Board.parse("12,1")).id)));
    // TC_1115 (Mark, 15 Nov 2026): only its Leader may still be ordered, and the command then goes on from him
    eq(k.decision().pieces.stream().filter(id -> !k.piece(id).ordered && !k.piece(id).isLeader()).count(), 0L, "one-unit alternative: no other unit to order");
    { Game o = gmtOld(4, "DECK:GMT90"); pass(playCard(o, Card.TAKE_COMMAND_LEFT)); o.apply(new Action(Action.Type.ORDER, String.valueOf(o.unitAt(Board.parse("12,1")).id)));
      eq(o.decision().pieces.stream().filter(id -> !o.piece(id).ordered).count(), 0L, "one-unit alternative (before TC_1115): nothing more to order"); }
    // Take Command Left: a Leader in the Center may not be the one
    threw = false;
    Game l = pass(playCard(gmt(4, "DECK:GMT90"), Card.TAKE_COMMAND_LEFT));
    try { l.apply(new Action(Action.Type.ORDER, String.valueOf(l.leaderAt(Board.parse("6,1")).id))); } catch (IllegalArgumentException e) { threw = true; }
    check(threw, "Take Command Left: Wellesley (Center) cannot take the order");
  }

  /** Tactician deck: 50 cards; the scenario's starting hands (Rolica: British 5, French 4); draws at end of turn. */
  static void tacticianDeck() {
    Game g = gmt(5, "DECK:GMT90");
    eq(g.tacticianHand(Side.TOP).size(), 5, "British start with 5 Tactician cards");
    eq(g.tacticianHand(Side.BOTTOM).size(), 4, "French start with 4 Tactician cards");
    eq(g.tacticianDeckSize() + 9, 50, "50 Tactician cards");
    Game b = rolica(5);
    eq(b.tacticianHand(Side.TOP).size() + b.tacticianDeckSize(), 0, "no Tactician cards with the base deck");
    // a Leadership turn draws one; a Probe turn does not
    for (Card c : new Card[] { Card.LEADERSHIP, Card.PROBE_CENTER }) {
      Game x = playCard(gmt(6, "DECK:GMT90"), c);
      Side me = x.active(); int from = x.log().size();
      Random r = new Random(1); int n = 0;
      while (x.active() == me && x.winner() == null && n++ < 500) x.apply(RandomPlayer.choose(x, r));
      long draws = x.log().subList(from, x.log().size()).stream().filter(l -> l.contains("draws a Tactician card")).count();
      eq(draws, c == Card.LEADERSHIP ? 1L : 0L, c + ": Tactician draw at end of turn");
    }
  }

  /** Put exactly these Tactician cards in a side's hand (tests). */
  static void tacHand(Game g, Side s, Tactician... t) { g.tacHands.get(s).clear(); g.tacHands.get(s).addAll(Arrays.asList(t)); }
  static String tacOpt(Game g, String prefix) { for (String o : g.decision().options) if (o.startsWith(prefix)) return o; return null; }

  static void tacticianCards() {
    // Leader Bonus Orders: Wellesley's unit is ordered on top of a Probe Center's two orders, without its bonuses
    Game g = gmtOld(7, "DECK:GMT90"); tacHand(g, g.active(), Tactician.LEADER_BONUS_ORDERS);
    playCard(g, Card.PROBE_LEFT);
    eq(g.decision().kind, Kind.RESPOND, "Leader Bonus Orders offered before ordering");
    Piece wu = g.unitAt(Board.parse("6,1"));
    g.apply(new Action(Action.Type.RESPOND, "TAC:LEADER_BONUS_ORDERS:" + wu.id));
    pass(g);
    check(wu.ordered && wu.extraOrder, "Leader Bonus Orders: unit with attached Leader ordered");
    eq(g.decision().kind, Kind.ORDER, "then the Command card's orders");
    eq(g.decision().max, 2, "Probe still gives its 2 orders");

    // Cavalry Forward: +1 hex; Artillery Combat Bonus: +1 die
    g = gmtOld(8, "DECK:GMT90"); tacHand(g, g.active(), Tactician.CAVALRY_FORWARD, Tactician.ARTILLERY_COMBAT_BONUS);
    pass(playCard(g, Card.ATTACK_LEFT));
    Piece hc = g.unitAt(Board.parse("12,1")); Piece ha = g.unitAt(Board.parse("12,2"));
    g.apply(new Action(Action.Type.ORDER, String.valueOf(hc.id))); g.apply(new Action(Action.Type.ORDER, String.valueOf(ha.id)));
    int base = g.moveAllowance(hc);
    g.apply(new Action(Action.Type.ORDERS_DONE));
    eq(g.decision().kind, Kind.RESPOND, "after orders: Tactician window");
    g.apply(new Action(Action.Type.RESPOND, "TAC:CAVALRY_FORWARD:" + hc.id));
    g.apply(new Action(Action.Type.RESPOND, "TAC:ARTILLERY_COMBAT_BONUS:" + ha.id));
    eq(g.moveAllowance(hc), base + 1, "Cavalry Forward: one hex more");
    Hex far = Board.parse("12,6");
    eq(Combat.dice(g, ha, ha.hex, far, false, true, null) - Types.artilleryDice(ha.type, ha.blocks, Board.distance(ha.hex, far), false), 1, "Artillery Combat Bonus: +1 die");
    eq(g.tacticianHand(g.active()).size(), 0, "both cards discarded");
    eq(g.decision().kind, Kind.MOVE, "window closes when nothing more is playable");

    // one card per unit per turn
    g = gmtOld(8, "DECK:GMT90"); tacHand(g, g.active(), Tactician.CAVALRY_FORWARD, Tactician.BREAK_THE_SQUARE);
    pass(playCard(g, Card.ATTACK_LEFT));
    hc = g.unitAt(Board.parse("12,1"));
    g.apply(new Action(Action.Type.ORDER, String.valueOf(hc.id))); g.apply(new Action(Action.Type.ORDERS_DONE));
    g.apply(new Action(Action.Type.RESPOND, "TAC:CAVALRY_FORWARD:" + hc.id));
    check(tacOpt(g, "TAC:BREAK_THE_SQUARE:" + hc.id) == null, "a second card on the same unit is not offered");

    // default action: discard a card to move a Leader up to 3 hexes at the end of the turn
    g = gmtOld(9, "DECK:GMT90"); tacHand(g, g.active(), Tactician.SAPPERS);
    pass(playCard(g, Card.PROBE_CENTER));
    g.apply(new Action(Action.Type.ORDER, String.valueOf(g.unitAt(Board.parse("6,2")).id)));
    g.apply(new Action(Action.Type.ORDERS_DONE));
    if (g.decision().kind == Kind.RESPOND) g.apply(new Action(Action.Type.RESPOND, "PASS"));   // the after-orders window
    if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    if (g.decision().kind == Kind.COMBAT) g.apply(new Action(Action.Type.COMBAT_DONE));
    String d = tacOpt(g, "DEFAULT:SAPPERS:");
    check(d != null, "end of turn: default action offered");
    Piece ldr = g.piece(Integer.parseInt(d.split(":")[2])); Hex from = ldr.hex;
    g.apply(new Action(Action.Type.RESPOND, d));
    eq(g.decision().kind, Kind.SELECT_HEX, "choose the Leader's hex");
    Hex to = g.decision().hexes.get(0);
    check(Board.distance(from, to) <= 3, "within 3 hexes");
    g.apply(new Action(Action.Type.SELECT_HEX, to.toString()));
    eq(ldr.hex, to, "Leader moved");
    check(g.tacticianDiscard().contains(Tactician.SAPPERS), "card discarded");

    // Tactician Short Supply on an enemy unit with an attached Leader, Classic and Updated faces
    for (boolean classic : new boolean[] { false, true }) {
      Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90")); if (classic) o.add("CLASSIC_CARDS");
      Game x = new Game(Scenario.parse(Scenario.ROLICA), new Random(10)); x.start(o);
      Side foe = x.active().other(); Piece fu = null;
      for (Piece p : x.pieces) if (p.side == foe && !p.isLeader() && x.onField(p) && x.leaderAt(p.hex) != null) fu = p;
      tacHand(x, x.active(), Tactician.SHORT_SUPPLY);
      playCard(x, Card.PROBE_CENTER);
      eq(tacOpt(x, "TAC:SHORT_SUPPLY:" + fu.id) != null, true, (classic ? "Classic" : "Updated (withdrawn: plays Classic)") + " Tactician Short Supply on an enemy unit with a Leader");
    }
    {   // a game saved before the designer's faces were withdrawn plays the Updated face it was started with
      Game x = new Game(Scenario.parse(Scenario.ROLICA), new Random(10)); startBeforeWithdrawal(x, new HashSet<>(Arrays.asList("DECK:GMT90")));
      Side foe = x.active().other(); Piece fu = null;
      for (Piece p : x.pieces) if (p.side == foe && !p.isLeader() && x.onField(p) && x.leaderAt(p.hex) != null) fu = p;
      tacHand(x, x.active(), Tactician.SHORT_SUPPLY);
      playCard(x, Card.PROBE_CENTER);
      eq(tacOpt(x, "TAC:SHORT_SUPPLY:" + fu.id) != null, false, "saved game: Updated Tactician Short Supply on an enemy unit with a Leader");
    }
  }

  /** British HC (12,1) attacks a French unit moved next to it; the French hold the given Tactician cards. */
  static Game melee(long seed, String frenchHex, boolean withLeader, Tactician... french) {
    Game g = gmt(seed, "DECK:GMT90");
    Piece hc = g.unitAt(Board.parse("12,1")), d = g.unitAt(Board.parse(frenchHex));
    // open ground: the cavalry on a clear empty hex, the French unit in front of it, with two clear empty hexes behind
    Hex at = null, spot = null;
    for (Hex h : g.board.allHexes()) {
      if (at != null) break;
      if (h.r < 3 || h.r > 5 || g.board.terrain(h) != Terrain.CLEAR || g.unitAt(h) != null || g.leaderAt(h) != null) continue;
      for (Hex n : g.board.neighbours(h)) {
        if (n.r != h.r + 1 || g.board.terrain(n) != Terrain.CLEAR || g.unitAt(n) != null || g.leaderAt(n) != null) continue;
        int rear = 0; for (Hex m : g.board.rearNeighbours(n, Side.BOTTOM)) if (g.unitAt(m) == null && g.board.terrain(m) == Terrain.CLEAR) rear++;
        if (rear >= 2) { at = h; spot = n; break; }
      }
    }
    hc.hex = at; d.hex = spot;
    if (withLeader) { Piece l = g.leaderAt(Board.parse("6,7")); l.hex = spot; }
    tacHand(g, Side.TOP); tacHand(g, Side.BOTTOM, french);
    playCard(g, Card.FORWARD);
    g.apply(new Action(Action.Type.ORDER, String.valueOf(hc.id))); g.apply(new Action(Action.Type.ORDERS_DONE));
    if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    g.apply(new Action(Action.Type.ATTACK, String.valueOf(hc.id), spot.toString()));
    return g;
  }

  static void tacticianReactions() {
    Game g = melee(11, "3,8", false, Tactician.CHARGE_IF_CHARGED);
    check(g.decision().options.contains("TAC:CHARGE_IF_CHARGED"), "Charge if Charged offered to attacked cavalry");
    g.apply(new Action(Action.Type.RESPOND, "TAC:CHARGE_IF_CHARGED"));
    check(g.log().stream().anyMatch(l -> l.startsWith("Charge if Charged:")), "both cavalry units roll at once");

    g = melee(12, "5,6", false, Tactician.HASTY_SQUARE);
    check(g.decision().options.contains("TAC:HASTY_SQUARE"), "Hasty Square offered to infantry attacked by cavalry");
    Piece inf = g.unitAt(Board.parse(g.decision().pieces.isEmpty() ? "5,6" : g.piece(g.decision().pieces.get(0)).hex.toString()));
    int hand = g.hands.get(Side.BOTTOM).size();
    g.apply(new Action(Action.Type.RESPOND, "TAC:HASTY_SQUARE"));
    check(g.log().stream().anyMatch(l -> l.contains("forms square")), "the square is formed");
    eq(g.hands.get(Side.BOTTOM).size(), hand, "Hasty Square: no Command card goes on the track");

    g = melee(13, "3,8", true, Tactician.LEADER_ORDERS_FALL_BACK);
    check(g.decision().options.contains("TAC:LEADER_ORDERS_FALL_BACK"), "Fall Back offered to a unit with an attached Leader");
    Piece lc = g.piece(g.decision().pieces.get(0)); Hex before = lc.hex;
    g.apply(new Action(Action.Type.RESPOND, "TAC:LEADER_ORDERS_FALL_BACK"));
    Random r = new Random(2); int n = 0;
    // FALLBACK_AFTER (new games): the dice and the Leader check first, then the fall back
    while ((g.decision().kind == Kind.RETREAT || g.decision().kind == Kind.LEADER_CHECK) && n++ < 6) {
      if (g.decision().kind == Kind.LEADER_CHECK) g.apply(new Action(Action.Type.RESPOND, "LEADER_CHECK"));
      else g.apply(new Action(Action.Type.RETREAT, g.decision().hexes.get(r.nextInt(g.decision().hexes.size())).toString()));
    }
    check(lc.gone || Board.distance(before, lc.hex) == 2, "falls back 2 hexes");
    check(g.log().stream().anyMatch(l -> l.contains("falling-back unit") || l.contains("unit ordered to fall back")), "the attack still rolls, unit symbols only");

    g = melee(14, "3,8", false, Tactician.FIRST_STRIKE);
    g.apply(new Action(Action.Type.RESPOND, "TAC:FIRST_STRIKE"));
    check(g.log().stream().anyMatch(l -> l.contains("battles first with")), "Tactician First Strike: the defender battles first");
    check(g.tacticianDiscard().contains(Tactician.FIRST_STRIKE), "First Strike discarded");

    // Hold the Line Leader: find a seed where the attack rolls a flag on the unit with an attached Leader
    boolean seen = false;
    for (long seed = 20; seed < 120 && !seen; seed++) {
      Game x = melee(seed, "3,8", true, Tactician.HOLD_THE_LINE_LEADER);
      if (x.decision().kind == Kind.RESPOND) x.apply(new Action(Action.Type.RESPOND, "NONE"));
      if (x.decision().kind == Kind.IGNORE_FLAGS && x.decision().options.contains("HOLD_THE_LINE_LEADER")) {
        x.apply(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(x.decision().max)));
        seen = x.tacticianDiscard().contains(Tactician.HOLD_THE_LINE_LEADER);   // used only when the flags exceed the usual ignores
      }
    }
    check(seen, "Hold the Line Leader offered after a flag is rolled");
  }
  /** The cards' own timing (games from 0.1.69): Artillery Combat Bonus when the combat is declared, not after ordering. */
  static void tacticianTiming() {
    Game g = gmt(8, "DECK:GMT90"); tacHand(g, g.active(), Tactician.ARTILLERY_COMBAT_BONUS);
    pass(playCard(g, Card.PROBE_CENTER));
    Piece ha = g.unitAt(Board.parse("8,2"));
    g.apply(new Action(Action.Type.ORDER, String.valueOf(ha.id))); g.apply(new Action(Action.Type.ORDERS_DONE));
    check(g.decision().kind == Kind.MOVE, "new timing: no window after ordering for Artillery Combat Bonus");
    g.apply(new Action(Action.Type.MOVES_DONE));
    eq(g.decision().kind, Kind.COMBAT, "combat");
    Hex t = null; for (Hex h : Combat.targets(g, ha)) if (Board.distance(ha.hex, h) > 1) { t = h; break; }
    check(t != null, "a target at range");
    int n = Combat.dice(g, ha, ha.hex, t, false, true, null);
    int rolls = g.rolls.size();
    g.apply(new Action(Action.Type.ATTACK, String.valueOf(ha.id), t.toString()));
    eq(g.decision().kind, Kind.RESPOND, "declared: the attacker's card window");
    String o = tacOpt(g, "TAC:ARTILLERY_COMBAT_BONUS:" + ha.id);
    check(o != null, "Artillery Combat Bonus offered at the declaration");
    eq(g.rolls.size(), rolls, "no dice before the card window");
    g.apply(new Action(Action.Type.RESPOND, o));
    check(g.rolls.size() > rolls, "then the dice");
    eq(g.rolls.get(rolls).faces.size(), n + 1, "Artillery Combat Bonus: +1 die at the declaration");
  }

}

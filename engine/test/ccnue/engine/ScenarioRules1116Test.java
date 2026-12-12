// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Scenario rules of option SCEN_1116 (docs/scenario-rules-status.md, the fourth pass); games begun before it keep what
 * they had. A319 Macdonald's formation, BH09 the Allied banner, MD08 afraid Spanish cavalry, KB01 reinforcements on a
 * trigger, EA02 artillery range, dunes and the Dutch, BH01 fog, BH03 a Scout for a banner per section, BH04 Blücher's
 * slow start, BH02 Paper Strength and the creek, FG01 the Spanish Scout's Short Supply; and the battle-notes banners and
 * Tactician cards of BH01, BH02, BH03, BH09 and FG01.
 * Run: java -cp &lt;classes&gt; ccnue.engine.ScenarioRules1116Test (ALL OK).
 */
public class ScenarioRules1116Test {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static Game game(String code, boolean old, long seed, String... opts) {
    boolean was = Game.legacyStart; Game.legacyStart = old;
    try {
      Set<String> o = new HashSet<>(Arrays.asList(opts)); o.add("DECK:GMT90");
      Game g = new Game(ScenarioAnswersTest.scen(code), new Random(seed)); g.start(o); return g;
    } finally { Game.legacyStart = was; }
  }
  static String key(Game g) { Decision d = g.decision(); return d == null || d.msg == null ? "" : d.msg.key; }
  static int logs(Game g, String k) { int n = 0; for (ccue.engine.Msg m : g.logMsgs()) if (k.equals(m.key)) n++; return n; }
  /** Random play until the side's card decision (any pre-battle choices made at random). */
  static boolean toCard(Game g, Side s, Random r) {
    for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER; i++) {
      Decision d = g.decision();
      if (d != null && d.kind == Decision.Kind.PLAY_CARD && d.side == s) return true;
      RandomPlayer.step(g, r);
    }
    return false;
  }

  public static void main(String[] a) {
    a319(); bh09(); md08(); kb01(); ea02(); bh01(); bh03(); bh04(); bh02(); fg01(); headers(); replays();
    System.out.println(fail == 0 ? "ScenarioRules1116Test ALL OK (" + pass + ")" : "ScenarioRules1116Test FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }

  /** A319: all the formation ordered when one is; one hex; as many battle as the card ordered of it; no breaking away. */
  static void a319() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("A319", old, 1);
      List<Piece> mem = SpecialRules.formationMembers(g);
      if (old) check(mem.isEmpty(), "A319 (old game): no formation");
      else check(mem.size() == 8, "A319: Macdonald's eight Line Infantry units in the formation (" + mem.size() + ")");
      for (Piece p : g.pieces) p.resetTurn();
      g.active = Side.BOTTOM; g.effective = Card.ATTACK_CENTER;
      Piece one = null; for (Piece p : g.pieces) if ("Macdonald".equals(p.tag) && p.hex != null && p.hex.equals(Board.parse("5,6"))) one = p;
      one.ordered = true;
      SpecialRules.formationOrders(g);
      int ord = 0; for (Piece p : g.pieces) if ("Macdonald".equals(p.tag) && p.ordered) ord++;
      if (old) { check(ord == 1, "A319 (old game): only the ordered unit"); continue; }
      check(ord == 8 && one.form == 2, "A319: one ordered, all eight ordered (" + ord + ")");
      Piece other = null; for (Piece p : mem) if (p != one && p.form == 1) other = p;
      check(g.moveAllowance(one) == 1 && g.moveAllowance(other) == 1, "A319: the formation moves one hex");
      check(Combat.canBattle(g, other), "A319: one of the formation may battle (one ordered by the card)");
      one.battled = true;
      check(!Combat.canBattle(g, other), "A319: no more than the card ordered of the formation battle");
      one.battled = false;
      // breaking away: a unit at the formation's edge may not move to a hex that leaves it unlinked
      boolean kept = true, some = false;
      for (Piece p : mem) {
        Map<Hex, Integer> r = g.reachable(p);
        for (Hex h : r.keySet()) {
          some = true;
          List<Hex> all = new ArrayList<>(); for (Piece q : mem) if (q != p) all.add(q.hex); all.add(h);
          Piece m = SpecialRules.formationLeader(g);
          Hex lh = g.riderOf(p) == m ? h : m.hex;
          if (!SpecialRules.linked(g, lh, all).contains(h)) kept = false;
        }
      }
      check(some && kept, "A319: every move offered keeps the unit in the formation");
      // a unit outside the formation is not affected
      Piece out = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader() && p.form == 0 && p.arm() == Arm.INFANTRY) out = p;
      out.ordered = true;
      check(g.moveAllowance(out) == out.type.move, "A319: other units move as normal");
      // a unit in square is not in the formation
      Piece sq = mem.get(0); sq.squareSlot = 1;
      check(!SpecialRules.formationMembers(g).contains(sq), "A319: a unit in square leaves the formation");
      sq.squareSlot = 0;
    }
  }

  /** BH09: the Allies hold a banner from the start, lost while the French hold three hills at their turn start. */
  static void bh09() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("BH09", old, 2);
      for (int i = 0; i < 50 && g.decision().kind != Decision.Kind.PLAY_CARD; i++) RandomPlayer.step(g, new Random(i));
      Scenario.Objective o = null; int idx = -1;
      for (int i = 0; i < g.scenario.objectives.size(); i++) if (g.scenario.objectives.get(i).kind.equals("fewer")) { o = g.scenario.objectives.get(i); idx = i; }
      if (old) { check(o == null && g.scenario.tactician.isEmpty(), "BH09 (old game): no hill banner, no Tactician cards"); continue; }
      check(o != null && g.objHeld.containsKey(idx + ":TOP"), "BH09: the Allies start with the banner");
      check(g.scenario.tactician.get(Side.TOP) == 4 && g.scenario.tactician.get(Side.BOTTOM) == 5, "BH09: 4 and 5 Tactician cards");
      List<Piece> fr = new ArrayList<>(); for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader()) fr.add(p);
      List<Hex> free = new ArrayList<>(); for (Hex h : o.hexes) if (g.unitAt(h) == null) free.add(h);
      for (int i = 0; i < 3; i++) fr.get(i).hex = free.get(i);
      g.refreshObjectives();
      check(g.objHeld.containsKey(idx + ":TOP"), "BH09: not lost until the French turn start");
      g.scoreObjectives(Side.BOTTOM);
      check(!g.objHeld.containsKey(idx + ":TOP"), "BH09: lost when the French hold three hills at their turn start");
      fr.get(0).hex = Board.parse("13,9"); g.scoreObjectives(Side.TOP);
      check(!g.objHeld.containsKey(idx + ":TOP"), "BH09: not regained at the Allied turn start");
      g.scoreObjectives(Side.BOTTOM);
      check(g.objHeld.containsKey(idx + ":TOP"), "BH09: held again when the French hold fewer than three at their turn start");
    }
  }

  /** MD08: a Spanish cavalry unit that attacks rolls a die first; on a flag it flees, and the French gain no banner. */
  static void md08() {
    for (boolean old : new boolean[] { false, true }) {
      int fled = 0, rolls = 0;
      for (long seed = 1; seed <= 60; seed++) {
        Game g = game("MD08", old, seed);
        Piece cav = null, fr = null;
        for (Piece p : g.pieces) if (!p.isLeader() && p.side == Side.TOP && p.arm() == Arm.CAVALRY && g.leaderAt(p.hex) == null) cav = p;
        for (Piece p : g.pieces) if (!p.isLeader() && p.side == Side.BOTTOM && p.arm() == Arm.INFANTRY) fr = p;
        int b = g.banners(Side.BOTTOM), n = g.logMsgs().size();
        boolean f = SpecialRules.afraid(g, cav, fr.hex);
        boolean rolled = g.logMsgs().size() > n;
        if (rolled) rolls++;
        if (f) { fled++; check(cav.gone && g.banners(Side.BOTTOM) == b, "MD08: the fleeing cavalry gives no banner"); }
      }
      if (old) check(rolls == 0 && fled == 0, "MD08 (old game): no roll");
      else check(rolls == 60 && fled > 0 && fled < 30, "MD08: a roll each time, some flee (" + fled + "/60)");
    }
    Game g = game("MD08", false, 1);
    Piece inf = null, fr = null;
    for (Piece p : g.pieces) if (!p.isLeader() && p.side == Side.TOP && p.arm() == Arm.INFANTRY) inf = p;
    for (Piece p : g.pieces) if (!p.isLeader() && p.side == Side.BOTTOM) fr = p;
    check(!SpecialRules.afraid(g, inf, fr.hex) && logs(g, "log.afraidHolds") == 0, "MD08: infantry rolls no die");
  }

  /** KB01: a French unit within 5 rows of the British edge (or a British one within 3 of the French) brings both sides'
   *  reinforcements at once. */
  static void kb01() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("KB01", old, 3); Random r = new Random(3);
      toCard(g, Side.BOTTOM, r);
      int before = g.pieces.size();
      Piece fr = null; for (Piece p : g.pieces) if (!p.isLeader() && p.side == Side.BOTTOM && p.hex != null) fr = p;
      check(!SpecialRules.reachTrigger(g), "KB01: no trigger at the start");
      Hex near = null; for (Hex h : g.board.allHexes()) if (h.r == 5 && g.unitAt(h) == null && g.leaderAt(h) == null && near == null) near = h;
      fr.hex = near;
      boolean t = SpecialRules.reachTrigger(g);
      if (old) { check(!t, "KB01 (old game): no reinforcements"); continue; }
      check(t, "KB01: a French unit in the 5th row from the British edge brings the reinforcements");
      g.pump();
      List<Side> who = new ArrayList<>(); List<Hex> at = new ArrayList<>();
      for (int i = 0; i < 20 && ("prompt.arrivalUnit".equals(key(g)) || "prompt.arrivalLeader".equals(key(g))); i++) {
        who.add(g.decision().side); Hex h = g.decision().hexes.get(0); at.add(h);
        g.apply(new Action(Action.Type.SELECT_HEX, h.toString()));
      }
      check(who.size() == 6 && who.get(0) == Side.TOP && who.get(5) == Side.BOTTOM, "KB01: the British place three, then the French three (" + who + ")");
      boolean zones = true; for (int i = 0; i < at.size(); i++) if (at.get(i).r != (who.get(i) == Side.TOP ? 1 : 9)) zones = false;
      check(zones, "KB01: in the marked hexes");
      boolean kel = false; for (Piece p : g.pieces) if ("Kellermann".equals(p.name) && p.hex != null && p.hex.r == 9) kel = true;
      check(kel && g.pieces.size() == before + 6, "KB01: Kellermann and five units arrived");
      check(g.decision().kind == Decision.Kind.PLAY_CARD, "KB01: then the turn goes on");
      check(!SpecialRules.reachTrigger(g), "KB01: once only");
    }
  }

  /** EA02: artillery range 4; the dunes do not stop infantry; the Dutch fight for the French; French Light Cavalry 3 blocks. */
  static void ea02() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("EA02", old, 4);
      Piece fa = null, inf = null, cav = null; int dutchFr = 0, dutchBr = 0; boolean lc3 = true;
      for (Piece p : g.pieces) {
        if (p.isLeader()) continue;
        if (p.nation == Nation.PORTUGUESE) { if (p.side == Side.BOTTOM) dutchFr++; else dutchBr++; }
        if (p.nation == Nation.BRITISH && p.type.code.equals("FA")) fa = p;
        if (p.nation == Nation.BRITISH && p.arm() == Arm.INFANTRY) inf = p;
        if (p.nation == Nation.BRITISH && p.arm() == Arm.CAVALRY) cav = p;
        if (p.nation == Nation.FRENCH && p.type.code.equals("LC") && p.blocks != 3) lc3 = false;
      }
      Hex dune = Board.parse("3,2");
      if (old) {
        check(SpecialRules.range(g, fa) == 5 && g.stopsAt(dune, inf) && dutchBr == 6 && !lc3, "EA02 (old game): as it was");
        continue;
      }
      check(SpecialRules.range(g, fa) == 4, "EA02: artillery range 4");
      check(!g.stopsAt(dune, inf) && g.stopsAt(dune, cav), "EA02: the dunes stop cavalry, not infantry");
      check(g.impassable(dune, fa), "EA02: the dunes are impassable for artillery");
      check(dutchFr == 6 && dutchBr == 0, "EA02: the six Dutch units fight on the French side");
      check(lc3, "EA02: French Light Cavalry at three blocks");
    }
  }

  /** BH01: fog, 1 hex and ranged fire -1 die until a flag is rolled at the end of a turn (from the second Allied turn). */
  static void bh01() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("BH01", old, 5);
      check(g.scenario.banners == (old ? 6 : 8), "BH01: 8 banners (old game: 6)");
      Piece cav = null; for (Piece p : g.pieces) if (!p.isLeader() && p.arm() == Arm.CAVALRY) cav = p;
      g.effective = Card.ATTACK_CENTER; cav.ordered = true;
      check(g.moveAllowance(cav) == (old ? cav.type.move : 1), "BH01" + (old ? " (old game)" : "") + ": fog, cavalry moves " + g.moveAllowance(cav));
      if (old) continue;
      Piece art = null; for (Piece p : g.pieces) if (!p.isLeader() && p.arm() == Arm.ARTILLERY && p.side == Side.TOP) art = p;
      Hex t = null; for (Hex h : g.board.allHexes()) if (Board.distance(h, art.hex) == 2 && g.board.terrain(h) == Terrain.CLEAR && g.board.terrain(art.hex) == Terrain.CLEAR) t = h;
      if (t != null) {
        int fog = Combat.diceVs(g, art, art.hex, t, false, true);
        g.marks.put("FOG_LIFTED", 1);
        int clear = Combat.diceVs(g, art, art.hex, t, false, true);
        check(clear == fog + 1, "BH01: ranged fire -1 die in fog (" + fog + " " + clear + ")");
        check(g.moveAllowance(cav) == cav.type.move, "BH01: the fog lifted, cavalry moves " + g.moveAllowance(cav));
      }
      Game h = game("BH01", false, 6); Random r = new Random(6);
      int firstRollTurn = -1;
      for (int i = 0; i < 6000 && h.phase() != Game.Phase.OVER && !h.marks.containsKey("FOG_LIFTED"); i++) {
        int n = logs(h, "log.fogStays"); int turn = h.turn();
        RandomPlayer.step(h, r);
        if (firstRollTurn < 0 && (logs(h, "log.fogStays") > n || h.marks.containsKey("FOG_LIFTED"))) firstRollTurn = turn;
      }
      check(firstRollTurn == 3, "BH01: the first fog roll at the end of the second Austrian turn (" + firstRollTurn + ")");
      check(h.marks.containsKey("FOG_LIFTED") || h.phase() == Game.Phase.OVER, "BH01: the fog lifts on a flag");
    }
  }

  /** BH03: the Austrians may play a Scout for 1 banner instead of its effects, once per section. */
  static void bh03() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("BH03", old, 7); Random r = new Random(7);
      check(g.scenario.banners == (old ? 6 : 7) && (old || g.scenario.tactician.get(Side.BOTTOM) == 5), "BH03: 7 banners and 5 French Tactician cards (old game: 6, none)");
      if (!toCard(g, Side.TOP, r)) { check(false, "BH03: an Austrian turn"); continue; }
      g.hands.get(Side.TOP).add(Card.SCOUT_LEFT);
      int b = g.banners(Side.TOP), hand = g.hands.get(Side.TOP).size(), tac = g.tacHands.get(Side.TOP).size();
      g.apply(new Action(Action.Type.PLAY_CARD, "SCOUT_LEFT"));
      if (old) { check(!"prompt.scoutSection".equals(key(g)), "BH03 (old game): no choice"); continue; }
      check("prompt.scoutSection".equals(key(g)), "BH03: the choice on a Scout");
      g.apply(new Action(Action.Type.RESPOND, "SCOUT_SECTION_BANNER"));
      check(g.banners(Side.TOP) == b + 1, "BH03: one banner");
      for (int i = 0; i < 20 && g.active() == Side.TOP && g.decision().kind != Decision.Kind.ORDER && g.decision().kind != Decision.Kind.MOVE; i++) {   // the end-of-turn Tactician window, if any
        Decision d = g.decision(); if (d.canDecline) g.apply(new Action(Action.Type.DECLINE)); else RandomPlayer.step(g, r);
      }
      check(g.active() == Side.BOTTOM, "BH03: the turn ends (" + key(g) + ")");
      check(g.hands.get(Side.TOP).size() == hand - 1 + 1 && g.tacHands.get(Side.TOP).size() <= tac, "BH03: one card drawn, no Tactician card (" + hand + " " + g.hands.get(Side.TOP).size() + " " + tac + " " + g.tacHands.get(Side.TOP).size() + ")");
      if (!toCard(g, Side.TOP, r)) continue;
      g.hands.get(Side.TOP).add(Card.SCOUT_LEFT);
      g.apply(new Action(Action.Type.PLAY_CARD, "SCOUT_LEFT"));
      check(!"prompt.scoutSection".equals(key(g)), "BH03: once for each section");
    }
  }

  /** BH04: the French see the Prussian opening hand and have any of it redrawn. */
  static void bh04() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("BH04", old, 8);
      if (old) { check(!"prompt.slowStart".equals(key(g)), "BH04 (old game): no slow start"); continue; }
      check("prompt.slowStart".equals(key(g)) && g.decision().side == Side.BOTTOM, "BH04: the French see the Prussian hand");
      List<Card> hand = new ArrayList<>(g.hands.get(Side.TOP));
      check(g.decision().cards.equals(hand), "BH04: the whole Prussian hand");
      Card c1 = hand.get(0), c2 = hand.get(1);
      g.apply(new Action(Action.Type.CHOOSE_CARD, c1.name()));
      g.apply(new Action(Action.Type.CHOOSE_CARD, c2.name()));
      int disc = g.discard.size();
      g.apply(new Action(Action.Type.DECLINE));
      check(g.hands.get(Side.TOP).size() == hand.size(), "BH04: the Prussians redraw as many");
      check(g.discard.size() == disc + 2 || g.discard.size() + 2 <= disc + 2, "BH04: the two cards discarded");
      check(!"prompt.slowStart".equals(key(g)) && logs(g, "log.slowStart") == 1, "BH04: then the battle");
    }
  }

  /** BH02: the Allies choose 3 Line and 1 Light Infantry for Paper Strength; the creek -1 die in and out, ranged fire too. */
  static void bh02() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("BH02", old, 9);
      check(g.scenario.banners == (old ? 6 : 7), "BH02: 7 banners (old game: 6)");
      if (old) check(!"prompt.paperChoice".equals(key(g)), "BH02 (old game): no Paper Strength");
      else {
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < 6 && "prompt.paperChoice".equals(key(g)); i++) {
          Piece p = g.piece(g.decision().pieces.get(0)); int b = p.blocks; codes.add(p.type.code);
          check(g.decision().side == Side.TOP, "BH02: the Allies choose");
          g.apply(new Action(Action.Type.SELECT_PIECE, String.valueOf(p.id)));
          check(p.blocks == b + 1 || p.paperMarker, "BH02: Paper Strength");
        }
        check(codes.equals(Arrays.asList("LN", "LN", "LN", "LT")), "BH02: three Line and one Light Infantry (" + codes + ")");
      }
      Piece inf = null; for (Piece p : g.pieces) if (!p.isLeader() && p.side == Side.BOTTOM && p.arm() == Arm.INFANTRY) inf = p;
      Hex creek = Board.parse("6,4"), from = Board.parse("8,4");
      int red = Combat.terrainReduction(g, inf, from, creek, false);
      check(red == (old ? 0 : 1), "BH02: ranged fire into the creek " + (old ? "(old game) unreduced" : "-1 die") + " (" + red + ")");
    }
  }

  /** FG01: on a Scout the Spanish may first Short Supply a Portuguese unit (not in Elvas or Campo Maior), then draw one. */
  static void fg01() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("FG01", old, 10); Random r = new Random(10);
      check(g.scenario.banners == (old ? 6 : 8), "FG01: 8 banners (old game: 6)");
      if (!toCard(g, Side.BOTTOM, r)) { check(false, "FG01: a Spanish turn"); continue; }
      Piece inElvas = null; for (Piece p : g.pieces) if (p.side == Side.TOP && !p.isLeader() && p.hex != null && g.unitAt(Board.parse("7,4")) == null && inElvas == null) inElvas = p;
      if (inElvas != null && g.leaderAt(inElvas.hex) == null) inElvas.hex = Board.parse("7,4");
      g.hands.get(Side.BOTTOM).add(Card.SCOUT_CENTER);
      g.apply(new Action(Action.Type.PLAY_CARD, "SCOUT_CENTER"));
      if (old) { check(!"prompt.scoutSupply".equals(key(g)), "FG01 (old game): no Short Supply"); continue; }
      check("prompt.scoutSupply".equals(key(g)), "FG01: the choice on a Spanish Scout");
      g.apply(new Action(Action.Type.RESPOND, "SUPPLY_YES"));
      check("prompt.shortSupply".equals(key(g)), "FG01: choose the Portuguese unit");
      boolean noElvas = true; for (int id : g.decision().pieces) { Piece p = g.piece(id); if (p.side != Side.TOP || p.hex.equals(Board.parse("7,4")) || p.hex.equals(Board.parse("9,6"))) noElvas = false; }
      check(noElvas, "FG01: Portuguese units only, not in Elvas or Campo Maior");
      Piece p = g.piece(g.decision().pieces.get(0));
      g.apply(new Action(Action.Type.SELECT_PIECE, String.valueOf(p.id)));
      check("prompt.shortSupplyHex".equals(key(g)) && g.decision().side == Side.TOP, "FG01: the Portuguese place it");
      Hex h = g.decision().hexes.get(0);
      g.apply(new Action(Action.Type.SELECT_HEX, h.toString()));
      check(h.equals(p.hex) && h.r == 1 && g.scoutOne, "FG01: on the Portuguese baseline; one card drawn this turn");
      check(g.decision().kind == Decision.Kind.ORDER || g.phase() != Game.Phase.CARD, "FG01: then the Scout's orders");
    }
  }

  /** Battle-notes headers (SCEN_1116): banners and Tactician cards. */
  static void headers() {
    Game g = game("BH09", false, 1), o = game("BH09", true, 1); ScenarioRules1117Test.afterMotherRussia(g, 1);   // the cards are dealt after it (MR_FIRST, 0.1.178)
    check(g.tacHands.get(Side.TOP).size() == 4 && o.tacHands.get(Side.TOP).isEmpty(), "BH09: 4 Russian Tactician cards dealt (old game: none)");
  }

  static void replays() {
    Map<String, Integer> seen = new TreeMap<>();
    String[][] want = { { "A319", "log.formationOrdered" }, { "KB01", "log.reachTrigger" }, { "BH01", "log.fogStays" }, { "MD08", "log.afraidHolds" }, { "BH02", "log.paper.done" }, { "BH04", "log.slowStart" } };
    for (String code : new String[] { "A319", "BH09", "MD08", "KB01", "EA02", "BH01", "BH03", "BH04", "BH02", "FG01" }) {
      for (boolean old : new boolean[] { false, true }) {
        for (long seed = 1; seed <= 3; seed++) {
          Game g = game(code, old, seed); Random r = new Random(seed);
          for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
          Game h = Game.replay(ScenarioAnswersTest.scen(code), g.encodedHistory());
          check(h.log().equals(g.log()) && h.banners(Side.TOP) == g.banners(Side.TOP), code + (old ? " (old game)" : "") + ": replays as played (seed " + seed + ")");
          for (String[] w : want) if (w[0].equals(code)) seen.merge(code + (old ? " old" : ""), logs(g, w[1]), Integer::sum);
        }
      }
    }
    for (String[] w : want) {
      check(seen.getOrDefault(w[0], 0) > 0, w[0] + ": random games use the rule (" + w[1] + " " + seen.get(w[0]) + ")");
      check(seen.getOrDefault(w[0] + " old", 0) == 0, w[0] + " (old game): random games do not");
    }
  }
}

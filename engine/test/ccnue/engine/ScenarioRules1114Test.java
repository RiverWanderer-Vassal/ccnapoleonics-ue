// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Battle-notes corrections (option SCEN_1114; "since/until SCEN_1114:" scenario lines; docs/scenario-rules-status.md).
 * Games begun before it keep what they had. Also Mark's answer of 12 Nov 2026 on R204/MD20 ("c./attack always does what
 * the c/attacked card did - so yes for scout and flanking force").
 * Run: java -cp &lt;classes&gt; ccnue.engine.ScenarioRules1114Test (ALL OK).
 */
public class ScenarioRules1114Test {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static Game game(String code, boolean old, long seed, String... opts) {
    boolean was = Game.legacyStart; Game.legacyStart = old;
    try {
      Set<String> o = new HashSet<>(Arrays.asList(opts)); o.add("DECK:GMT90");
      Game g = new Game(ScenarioAnswersTest.scen(code), new Random(seed)); g.start(o); return g;
    } finally { Game.legacyStart = was; }
  }

  public static void main(String[] a) {
    bh04(); bh06bh07(); bh11(); e601(); gg01(); gg02(); a317(); gg06(); counterAttackScout(); replays();
    System.out.println(fail == 0 ? "ScenarioRules1114Test ALL OK (" + pass + ")" : "ScenarioRules1114Test FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }

  static void bh04() {
    Game g = game("BH04", false, 1), o = game("BH04", true, 1);
    Scenario.Objective n = g.scenario.objectives.get(0), p = o.scenario.objectives.get(0);
    check(n.kind.equals("group") && n.need == 2 && n.hexes.size() == 4, "BH04: four buildings, two needed (" + n.kind + " " + n.need + "/" + n.hexes.size() + ")");
    check(p.kind.equals("majority") && p.hexes.size() == 5, "BH04 (old game): the five-hex majority");
    check(g.scenario.fieldWorksNoFlag && !o.scenario.fieldWorksNoFlag, "BH04: field works give no flag in new games only");
    Piece art = null; for (Piece x : g.pieces) if (!x.isLeader() && x.arm() == Arm.ARTILLERY) art = x;
    Piece art2 = null; for (Piece x : o.pieces) if (!x.isLeader() && x.arm() == Arm.ARTILLERY) art2 = x;
    check(g.impassable(Board.hex(1, 6), art) && !o.impassable(Board.hex(1, 6), art2), "BH04: artillery may not enter the Flossgraben (new games)");
    Piece inf = null; for (Piece x : g.pieces) if (!x.isLeader() && x.arm() == Arm.INFANTRY) inf = x;
    check(!g.impassable(Board.hex(1, 6), inf), "BH04: infantry may enter the Flossgraben");
    check(g.scenario.specialRules.size() == o.scenario.specialRules.size() + 2, "BH04: two more rules in new games");
    // the Conscripts option: the French choose four Line Infantry units
    Game c = game("BH04", false, 2, "BH04_CONSCRIPTS");
    int chosen = 0;
    for (int i = 0; i < 10 && c.decision() != null && "prompt.conscriptChoice".equals(c.decision().msg.key); i++) {
      check(c.decision().side == Side.BOTTOM, "BH04: the French choose");
      c.apply(new Action(Action.Type.SELECT_PIECE, String.valueOf(c.decision().pieces.get(0)))); chosen++;
    }
    int cons = 0; for (Piece x : c.pieces) if (x.side == Side.BOTTOM && x.conscript) cons++;
    check(chosen == 4 && cons == 4, "BH04: four French Line Infantry units are Conscripts (" + chosen + ", " + cons + ")");
    int none = 0; for (Piece x : g.pieces) if (x.conscript) none++;
    check(none == 0, "BH04: no Conscripts without the option");
  }

  static void bh06bh07() {
    for (String code : new String[] { "BH06", "BH07" }) {
      Game g = game(code, false, 3), o = game(code, true, 3);
      check(g.motherRussiaBonus(Side.TOP) + g.scenario.cards.get(Side.TOP) == 4, code + ": a 4-dice Mother Russia roll");
      check(o.motherRussiaBonus(Side.TOP) + o.scenario.cards.get(Side.TOP) == 2, code + " (old game): 2 dice");
    }
    check(game("BH06", false, 3).ironWill(Side.TOP) == 3 && game("BH06", true, 3).ironWill(Side.TOP) == 0, "BH06: Prussia receives 3 Iron Will (new games)");
  }

  static void bh11() {
    Game g = game("BH11", false, 4), o = game("BH11", true, 4);
    int groups = 0; for (Scenario.Objective x : g.scenario.objectives) if (x.kind.equals("group")) { groups++; check(x.need >= 3, "BH11: only beyond the second village"); }
    check(groups == 2, "BH11: two French group objectives (3 and 4 villages)");
    check(g.banners(Side.TOP) == 1 && o.banners(Side.TOP) == 0, "BH11: the Allies start with a banner (new games only)");
    Piece f = null; for (Piece x : g.pieces) if (x.side == Side.BOTTOM && !x.isLeader()) f = x;
    Hex v = Board.hex(2, 5); Piece there = g.unitAt(v); if (there != null) there.hex = Board.hex(13, 9);
    f.hex = v; g.refreshObjectives();
    check(g.banners(Side.TOP) == 0, "BH11: lost when the French hold a village");
  }

  static void e601() {
    check(game("E601", false, 5).scenario.motherRussia.containsKey(Side.TOP), "E601: the Mother Russia roll (new games)");
    check(!game("E601", true, 5).scenario.motherRussia.containsKey(Side.TOP), "E601 (old game): no roll");
    Set<String> f = game("E601", false, 5).scenario.motherRussia.get(Side.TOP);
    check(f != null && !f.contains("SABRE") && !f.contains("CAVALRY"), "E601: sabres and cavalry have no effect");
  }

  static void gg01() {
    Scenario.Objective n = game("GG01", false, 6).scenario.objectives.get(0), p = game("GG01", true, 6).scenario.objectives.get(0);
    check(n.side == null && n.kind.equals("majority") && n.hexes.size() == 15, "GG01: Pratzen a majority objective for either side");
    check(p.side == Side.BOTTOM && p.kind.equals("group"), "GG01 (old game): the French objective as before");
  }

  /** Mark, 12 Nov 2026: a Counter-attack copying a Scout moves the Flanking Force (and MD20's Reinforcement Force). */
  static void counterAttackScout() {
    for (String code : new String[] { "R204", "MD20" }) {
      Game g = game(code, false, 7); Random r = new Random(7);
      for (int i = 0; i < 400 && !(g.decision() != null && g.decision().kind == Decision.Kind.PLAY_CARD && g.decision().side == Side.TOP); i++) RandomPlayer.step(g, r);
      if (g.decision() == null || g.decision().kind != Decision.Kind.PLAY_CARD) { check(false, code + ": no Russian card play reached"); continue; }
      Hex before = g.flankForceMarker();
      g.lastPlayed.put(Side.BOTTOM, Card.SCOUT_CENTER);
      g.hands.get(Side.TOP).add(Card.COUNTER_ATTACK);
      g.apply(new Action(Action.Type.PLAY_CARD, Card.COUNTER_ATTACK.name()));
      Hex after = g.flankForceMarker();
      check(before != null && !before.equals(after), code + ": a Counter-attack copying a Scout moves the marker (" + before + " -> " + after + ")");
    }
  }

  /** GG02: the 3 French building objectives; the Prussian timeline (one die each Allied turn, +1 without a Flag) and the
   *  two groups at 10 and 12, set up on the marked hexes. */
  static void gg02() {
    Game o = game("GG02", true, 9);
    check(o.scenario.objectives.isEmpty() && o.scenario.timeline == null, "GG02 (old game): as before");
    boolean arrived = false;
    for (long seed = 1; seed <= 12 && !arrived; seed++) {
      Game g = game("GG02", false, seed); Random r = new Random(seed);
      check(g.scenario.objectives.size() == 1 && g.scenario.objectives.get(0).hexes.size() == 3, "GG02: the 3 French building objectives");
      for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER && !"prompt.timelineRoll".equals(key(g)); i++) RandomPlayer.step(g, r);
      if (!"prompt.timelineRoll".equals(key(g))) continue;
      check(g.decision().side == Side.TOP, "GG02: the Allies roll");
      g.timeline = 9;
      int pieces = g.pieces.size(), iw = g.ironWill(Side.TOP);
      g.apply(new Action(Action.Type.RESPOND, "TIMELINE_ROLL"));
      if (g.timeline() < 10) { check(g.timeline() == 9, "GG02: a Flag: no step"); continue; }
      arrived = true;
      List<Hex> zone = g.scenario.arrivals.get(0).hexes;
      int placed = 0;
      while ("prompt.arrivalUnit".equals(key(g)) || "prompt.arrivalLeader".equals(key(g))) {
        check(zone.containsAll(g.decision().hexes) && !g.decision().hexes.isEmpty(), "GG02: set up on the marked hexes");
        g.apply(new Action(Action.Type.SELECT_HEX, g.decision().hexes.get(0).toString())); placed++;
      }
      int prus = 0; for (Piece p : g.pieces) if (p.nation == Nation.PRUSSIAN && !p.isLeader()) prus++;
      check(placed == 6 && g.pieces.size() == pieces + 6 && prus == 5, "GG02: Bulow and five units at 10 (" + placed + ", " + prus + ")");
      check(g.ironWill(Side.TOP) == iw + 2, "GG02: two Iron Will counters");
      check(g.decision().kind == Decision.Kind.PLAY_CARD, "GG02: then the Allied card");
    }
    check(arrived, "GG02: a timeline roll without a Flag in twelve games");
  }
  /** A317: the Baggage Train moves one hex in each Austrian movement phase, not into a unit; 2 banners at St. Michael. */
  static void a317() {
    Game g = game("A317", false, 10);
    check(Board.hex(1, 1).equals(g.flankForceMarker()), "A317: the Baggage Train starts on A9");
    check(game("A317", true, 10).flankForceMarker() == null, "A317 (old game): none");
    g.active = Side.TOP; g.turn = 101;
    SpecialRules.flankForceTurn(g); SpecialRules.flankForceTurn(g);
    check(Board.hex(2, 1).equals(g.flankForceMarker()), "A317: one hex a turn");
    SpecialRules.flankForce(g, Card.SCOUT_LEFT);
    check(Board.hex(2, 1).equals(g.flankForceMarker()), "A317: cards do not move it");
    Piece u = null; for (Piece p : g.pieces) if (!p.isLeader() && p.hex != null && p.side == Side.BOTTOM) u = p;
    Hex was = u.hex; Piece there = g.unitAt(Board.hex(3, 1)); u.hex = Board.hex(3, 1);
    g.turn = 103; SpecialRules.flankForceTurn(g);
    check(Board.hex(2, 1).equals(g.flankForceMarker()), "A317: blocked by a unit");
    u.hex = was; if (there != null) there.hex = Board.hex(13, 9);
    for (int k = 0; k < 20; k++) { for (Hex h : g.scenario.flankForce.path) { Piece q = g.unitAt(h); if (q != null) q.hex = null; } g.turn += 2; SpecialRules.flankForceTurn(g); }
    check(g.flankForceMarker() == null && g.banners(Side.TOP) >= 2, "A317: two banners at St. Michael");
  }
  /** GG06: on a Scout, the French see the whole Allied hand, then the turn goes on. */
  static void gg06() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("GG06", old, 11); Random r = new Random(11);
      for (int i = 0; i < 400 && !(g.decision() != null && g.decision().kind == Decision.Kind.PLAY_CARD); i++) RandomPlayer.step(g, r);
      Side s = g.decision().side;
      g.hands.get(s).add(Card.SCOUT_CENTER);
      g.apply(new Action(Action.Type.PLAY_CARD, Card.SCOUT_CENTER.name()));
      if (old) { check(!"prompt.balloon".equals(key(g)), "GG06 (old game): no balloon"); continue; }
      check("prompt.balloon".equals(key(g)) && g.decision().side == Side.BOTTOM && new HashSet<>(g.decision().cards).equals(new HashSet<>(g.hand(Side.TOP))), "GG06: the French see the Allied hand");
      g.apply(new Action(Action.Type.CHOOSE_CARD, g.decision().cards.get(0).name()));
      check(g.decision().side == s && !"prompt.balloon".equals(key(g)), "GG06: then the turn goes on");
    }
  }
  static String key(Game g) { Decision d = g.decision(); return d == null || d.msg == null ? "" : d.msg.key; }

  static void replays() {
    for (String code : new String[] { "BH04", "BH06", "BH07", "BH11", "E601", "GG01", "GG02", "P410", "P411", "MD15", "FG01", "A317", "GG06" }) {
      for (boolean old : new boolean[] { false, true }) {
        Game g = game(code, old, 8); Random r = new Random(8);
        for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
        Game h = Game.replay(ScenarioAnswersTest.scen(code), g.encodedHistory());
        check(h.log().equals(g.log()) && h.banners(Side.TOP) == g.banners(Side.TOP), code + (old ? " (old game)" : "") + ": replays as played");
      }
    }
  }
}

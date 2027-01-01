// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import java.util.*;

/**
 * Community objectives without an option (SCEN_1229, Mark 29 Dec 2026, after Crossing the Douro):
 * WO02's Town of Oporto is its two town hexes, two Victory Banners while the British hold both at the start of their
 * turn and lost the moment either is not occupied (the base game's Vimeiro), its note saying so; the Community battles
 * no longer offer VB_FORMAL while the official ones do; a game begun before it keeps the one hex, the note and the
 * option it had; and Scenario.copyFor reads a battle with only the options given (what the scenario browser shows).
 */
public final class ObjectiveTerms1229Test {
  static int bad = 0;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }
  /** A game begun before SCEN_1229, with these options. */
  static Game before(String code, String... opts) {
    Set<String> o = new HashSet<>(Arrays.asList(opts)); o.add("DECK:GMT90");
    Action st = Game.startAction(o); List<String> l = new ArrayList<>(st.args); l.remove(Game.SCEN_1229);
    Game g = new Game(ScenarioAnswersTest.scen(code), new Random(1)); g.apply(new Action(st.type, l.toArray(new String[0]))); return g;
  }
  static void put(Game g, Side s, Hex h) {
    Piece there = g.unitAt(h); if (there != null && there.side == s) return;
    if (there != null) there.hex = null;
    for (Piece l : g.pieces) if (l.isLeader() && h.equals(l.hex) && l.side != s) l.hex = null;
    for (Piece p : g.pieces) if (p.side == s && !p.isLeader() && !p.gone && p.hex != null && !isOporto(p.hex)) { p.hex = h; return; }
    throw new IllegalStateException("no unit to place");
  }
  static boolean isOporto(Hex h) { return h.equals(Board.parse("7,6")) || h.equals(Board.parse("8,7")); }

  public static void main(String[] a) {
    Hex h1 = Board.parse("7,6"), h2 = Board.parse("8,7");
    // --- WO02 in a new game
    Game g = ObjectiveTerms1214Test.game("WO02", false, 1);
    Scenario sc = g.scenario;
    check(g.option(Game.SCEN_1229), "a new game has SCEN_1229");
    check(sc.objectives.size() == 1, "WO02: one objective, found " + sc.objectives.size());
    Scenario.Objective o = sc.objectives.get(0);
    check(o.hexes.size() == 2 && o.hexes.contains(h1) && o.hexes.contains(h2), "WO02: Oporto is its two town hexes " + o.hexes);
    check(g.board.adjacent(h1, h2) && g.board.tile(h1) == Terrain.TOWN && g.board.tile(h2) == Terrain.TOWN, "WO02: two adjacent town hexes");
    check(o.side == Side.TOP && !o.permanent && !o.anytime && o.kind.equals("group"), "WO02: British, temporary, at the turn start, as a group (" + o.kind + ")");
    check(sc.specialRules.size() == 3, "WO02: three special rules, found " + sc.specialRules.size());
    check(sc.specialRules.get(1).contains("both hexes") && sc.specialRules.get(1).contains("start of the British player") && sc.specialRules.get(1).contains("immediately lost"), "WO02: the note says both hexes, turn start, lost at once");
    for (String r : sc.specialRules) check(!r.contains("GMT's formal") && !r.matches(".*\\b\\d+,\\d+\\b.*"), "WO02: no formal-definitions rule, no hex coordinates: " + r);
    check(!ScenarioAnswersTest.scen("WO02").scenOptions.contains(Game.VB_FORMAL), "WO02: no option offered");
    // scoring: nothing while the French hold it; one hex is not enough; both at the British turn start: two banners;
    // lost the moment either is left
    int base = g.banners(Side.TOP);
    g.scoreObjectives(Side.TOP); g.refreshObjectives();
    check(g.banners(Side.TOP) == base, "WO02: no banner while the French hold Oporto");
    put(g, Side.TOP, h1); Piece f = g.unitAt(h2);
    g.scoreObjectives(Side.TOP); g.refreshObjectives();
    check(g.banners(Side.TOP) == base, "WO02: one hex of the two is not enough (the French in the other)");
    if (f != null) f.hex = null;
    g.scoreObjectives(Side.TOP); g.refreshObjectives();
    check(g.banners(Side.TOP) == base, "WO02: one hex of the two is not enough (the other empty)");
    put(g, Side.TOP, h2);
    g.scoreObjectives(Side.TOP, true); g.refreshObjectives();
    check(g.banners(Side.TOP) == base, "WO02: not gained the moment it is occupied");
    g.scoreObjectives(Side.BOTTOM); g.refreshObjectives();
    check(g.banners(Side.TOP) == base && g.banners(Side.BOTTOM) == 0, "WO02: nothing at the French turn start, and never for the French");
    g.scoreObjectives(Side.TOP); g.refreshObjectives();
    check(g.banners(Side.TOP) == base + 2, "WO02: both hexes at the British turn start: two banners, got " + (g.banners(Side.TOP) - base));
    g.unitAt(h1).hex = null; g.refreshObjectives();
    check(g.banners(Side.TOP) == base, "WO02: both banners lost the moment one hex is not occupied");

    // --- WO02 in a game begun before: one hex worth two, the note and the option as they were
    Game b = before("WO02"), bf = before("WO02", Game.VB_FORMAL);
    check(!b.option(Game.SCEN_1229) && b.scenario.objectives.size() == 1 && b.scenario.objectives.get(0).hexes.equals(Collections.singletonList(h2)) && !b.scenario.objectives.get(0).anytime, "WO02 before: the one hex at the turn start");
    check(b.scenario.specialRules.size() == 3 && b.scenario.specialRules.get(1).equals("The Town of Oporto is worth two Victory Banners to the British."), "WO02 before: the note as it was");
    check(b.scenario.scenOptions.contains(Game.VB_FORMAL), "WO02 before: the option it was offered");
    check(bf.scenario.objectives.size() == 1 && bf.scenario.objectives.get(0).anytime && bf.scenario.specialRules.size() == 4, "WO02 before, formal: gained at once, its fourth rule");
    for (Game og : new Game[] { b, bf }) {
      Random rnd = new Random(4);
      try { for (int i = 0; i < 800 && og.phase() != Game.Phase.OVER; i++) RandomPlayer.step(og, rnd); check(Game.replay(og.scenario, og.encodedHistory()).log().equals(og.log()), "WO02 before: replays identically"); }
      catch (RuntimeException e) { check(false, "WO02 before: " + e); }
    }

    // --- the option: Community battles no longer, official battles still; old games keep it
    int comm = 0, off = 0;
    for (String t : Scenario.builtIn()) {
      Scenario s = Scenario.parse(t);
      if (!s.condOptions.contains(Game.VB_FORMAL)) { check(!s.scenOptions.contains(Game.VB_FORMAL), s.code + ": offers VB_FORMAL without a line for it"); continue; }
      boolean offered = s.scenOptions.contains(Game.VB_FORMAL);
      if (s.official) { off++; check(offered, s.code + " (official): still offers VB_FORMAL"); }
      else {
        comm++; check(!offered, s.code + " (Community): no longer offers VB_FORMAL");
        Set<String> old = new TreeSet<>(Game.startAction(Collections.emptySet()).args); old.remove(Game.SCEN_1229);
        check(s.forOptions(old).scenOptions.contains(Game.VB_FORMAL), s.code + ": a game begun before keeps the option");
      }
      // what the browser shows: the option's rule only with the option
      Set<String> now = new TreeSet<>(Game.startAction(Collections.emptySet()).args);
      Scenario plain = s.copyFor(now); boolean rule = false; for (String r : plain.specialRules) rule |= r.startsWith("GMT's formal");
      check(!rule, s.code + ": no formal-definitions rule shown without the option");
      check(plain != s, s.code + ": copyFor gives a fresh scenario");
      if (offered) {
        now.add(Game.VB_FORMAL); rule = false; for (String r : s.copyFor(now).specialRules) rule |= r.startsWith("GMT's formal");
        check(rule, s.code + ": the formal-definitions rule shown with the option");
        check(s.copyFor(now).specialRules.size() == plain.specialRules.size() + 1, s.code + ": the option adds one rule, at the end");
      }
    }
    check(comm == 14 && off == 14, "VB_FORMAL battles: Community " + comm + ", official " + off);
    // Sand Quarry and Waterloo's own options in the browser's reading
    Scenario w = ScenarioAnswersTest.scen("B015");
    Set<String> now = new TreeSet<>(Game.startAction(Collections.emptySet()).args);
    boolean sq = false, towns = false, farms = false;
    for (String r : w.copyFor(now).specialRules) { sq |= r.startsWith("Sand Quarry as originally"); towns |= r.contains("are Towns"); farms |= r.contains("are Walled Farms"); }
    check(!sq && !towns && farms, "B015 unticked: Walled Farms, no original Sand Quarry rule");
    now.add(Game.SQ_ORIGINAL); now.add("B015_TOWNS"); sq = towns = farms = false;
    for (String r : w.copyFor(now).specialRules) { sq |= r.startsWith("Sand Quarry as originally"); towns |= r.contains("are Towns"); farms |= r.contains("are Walled Farms"); }
    check(sq && towns && !farms, "B015 ticked: Towns and the original Sand Quarry rule");

    // --- WO02 new games play out and replay
    for (long seed = 1; seed <= 6; seed++) {
      Game p = ObjectiveTerms1214Test.game("WO02", false, seed); Random rnd = new Random(seed * 31);
      try {
        for (int i = 0; i < 20000 && p.phase() != Game.Phase.OVER; i++) {
          RandomPlayer.step(p, rnd);
          boolean both = p.unitAt(h1) != null && p.unitAt(h1).side == Side.TOP && p.unitAt(h2) != null && p.unitAt(h2).side == Side.TOP;
          boolean held = false; for (String k : p.objHeld.keySet()) held |= k.startsWith("0:TOP");
          if (p.phase() != Game.Phase.OVER) check(!held || both, "WO02 seed " + seed + ": banners held without both hexes");
        }
        check(Game.replay(p.scenario, p.encodedHistory()).log().equals(p.log()), "WO02 seed " + seed + ": replays identically");
      } catch (RuntimeException e) { check(false, "WO02 seed " + seed + ": " + e); e.printStackTrace(); }
    }
    System.out.println("ObjectiveTerms1229Test: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

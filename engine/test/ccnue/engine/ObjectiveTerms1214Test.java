// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Victory Banner objectives on each scenario's own terms (SCEN_1214, Mark 14 Dec 2026) and the scenario options
 * VB_FORMAL (GMT's formal definitions) and SQ_ORIGINAL (the 2012-2016 Sand Quarry):
 * A318/P407/P420 gain a banner for every Scout card as written (formal Time Pressure with the option, and in games
 * begun before SCEN_1214); exits over the enemy baseline need no turn start there unless VB_FORMAL (Mark, 14 Dec 2026:
 * Möckern EPIC10/GB08 too; Expansion 5's own scenarios M510/M511/M515/M517 always, in new games); named Temporary objectives with no turn-start words are gained the moment they are
 * occupied; the Sand Quarry's infantry dice by option; every scenario starts, plays and replays with each option.
 */
public final class ObjectiveTerms1214Test {
  static int bad = 0;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }
  static Game game(String code, boolean old, long seed, String... opts) {
    boolean was = Game.legacyStart; Game.legacyStart = old;
    try {
      Set<String> o = new HashSet<>(Arrays.asList(opts)); o.add("DECK:GMT90");
      Game g = new Game(ScenarioAnswersTest.scen(code), new Random(seed)); g.start(o); return g;
    } finally { Game.legacyStart = was; }
  }
  static int logs(Game g, String k) { int n = 0; for (ccue.engine.Msg m : g.logMsgs()) if (k.equals(m.key)) n++; return n; }

  /** Random games: [scoutVb logs, time-pressure prompts, games over]. */
  static int[] play(String code, boolean old, String... opts) {
    int vb = 0, asked = 0, over = 0;
    for (long seed = 1; seed <= 6; seed++) {
      Game g = game(code, old, seed, opts); Random rnd = new Random(seed * 17);
      for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        if (d.msg != null && d.msg.key.equals("prompt.scoutBanner")) {
          asked++;
          check(g.banners(d.side) + 1 < g.bannersNeeded(d.side), code + ": time pressure offered for the winning banner");
          g.apply(new Action(Action.Type.RESPOND, rnd.nextBoolean() ? "SCOUT_BANNER" : "DRAW")); continue;
        }
        try { RandomPlayer.step(g, rnd); } catch (RuntimeException e) { check(false, code + " seed " + seed + ": " + e); break; }
      }
      vb += logs(g, "log.scoutVb");
      if (g.phase() == Game.Phase.OVER) over++;
      boolean was = Game.legacyStart; Game.legacyStart = old;
      Game copy; try { copy = Game.replay(g.scenario, g.encodedHistory()); } finally { Game.legacyStart = was; }
      check(copy.log().equals(g.log()), code + " " + Arrays.toString(opts) + (old ? " old" : "") + ": replay identical, seed " + seed);
    }
    return new int[] { vb, asked, over };
  }

  public static void main(String[] a) {
    // --- Time Pressure as written (A318, P407, P420)
    for (String c : new String[] { "A318", "P407", "P420" }) {
      int[] w = play(c, false), f = play(c, false, Game.VB_FORMAL), o = play(c, true);
      System.out.println(c + " as written: scout banners " + w[0] + ", prompts " + w[1] + "; formal: " + f[0] + "/" + f[1] + "; old game: " + o[0] + "/" + o[1]);
      check(w[0] > 0 && w[1] == 0, c + ": a banner for every Scout card, no time-pressure choice");
      check(f[0] == 0 && f[1] > 0, c + ": VB_FORMAL plays the formal Time Pressure");
      check(o[0] == 0 && o[1] > 0, c + ": a game begun before SCEN_1214 keeps the formal Time Pressure");
      check(ScenarioAnswersTest.scen(c).scenOptions.contains(Game.VB_FORMAL), c + ": offers the VB_FORMAL option");
    }
    // EPIC05/GB05 (Raab): a banner for a Scout card is Time Pressure (Mark, 14 Dec 2026): never the winning banner; FG01
    // (Community, unnamed) may win with it as written, not with the option
    for (String c : new String[] { "EPIC05", "GB05" }) {
      Scenario e = ScenarioAnswersTest.scen(c);
      check(!e.forOptions(new HashSet<>(Arrays.asList(Game.SCEN_1214))).scoutBannerFinal.contains(Side.TOP) && !e.scenOptions.contains(Game.VB_FORMAL), c + ": Time Pressure, never the winning banner, no option");
    }
    Scenario fg = ScenarioAnswersTest.scen("FG01");
    check(fg.forOptions(new HashSet<>(Arrays.asList(Game.SCEN_1114, Game.SCEN_1214))).scoutBannerFinal.contains(Side.TOP), "FG01: as written the Scout banner may win");
    check(!fg.forOptions(new HashSet<>(Arrays.asList(Game.SCEN_1114, Game.SCEN_1214, Game.VB_FORMAL))).scoutBannerFinal.contains(Side.TOP), "FG01: formal, never the winning banner");

    // --- Breakthrough: P406's exit hexes; a unit that moved onto the hex this turn
    for (boolean formal : new boolean[] { false, true }) {
      Game g = formal ? game("P406", false, 1, Game.VB_FORMAL) : game("P406", false, 1);
      Piece u = null; for (Piece p : g.pieces) if (p.side == Side.TOP && !p.isLeader() && !p.gone) { u = p; break; }
      Hex ex = Board.parse("2,9"); Piece there = g.unitAt(ex); if (there != null) there.hex = null;
      u.hex = ex; u.moved = 1;
      check((g.exitFrom(ex, u) != null) == !formal, "P406 " + (formal ? "formal" : "as written") + ": exit after moving onto the hex " + (formal ? "refused" : "allowed"));
      u.moved = 0;
      check(g.exitFrom(ex, u) != null, "P406: exit from the hex the unit started on");
    }
    for (String c : new String[] { "EPIC10", "GB08", "M510", "M511", "M515", "M517" }) {
      boolean exp5 = c.startsWith("M5");   // Expansion 5, where the formal definitions began: formal in new games
      Game g = game(c, false, 1), f = exp5 ? g : game(c, false, 1, Game.VB_FORMAL), o = game(c, true, 1);
      boolean nw = false, fo = false, ol = false;
      for (Scenario.Exit x : g.scenario.exits) nw |= g.exitFromStart(x); for (Scenario.Exit x : f.scenario.exits) fo |= f.exitFromStart(x); for (Scenario.Exit x : o.scenario.exits) ol |= o.exitFromStart(x);
      check(nw == exp5 && fo && !ol, c + ": start on the baseline " + (exp5 ? "in new games" : "with the option only"));
      check(ScenarioAnswersTest.scen(c).scenOptions.contains(Game.VB_FORMAL) != exp5, c + ": VB_FORMAL offered " + !exp5);
    }

    // --- named Temporary objectives with no turn-start words: gained the moment they are occupied (CK01's ford)
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("CK01", old, 3); Hex ford = Board.parse("4,9");
      int i = -1; for (int k = 0; k < g.scenario.objectives.size(); k++) if (g.scenario.objectives.get(k).hexes.contains(ford)) i = k;
      Side mover = g.active();
      Piece u = null; for (Piece p : g.pieces) if (p.side == mover && !p.isLeader() && !p.gone && p.hex != null) { u = p; break; }
      Piece there = g.unitAt(ford); if (there != null) there.hex = null;
      u.hex = ford;
      SpecialRules.anytime(g);
      boolean held = g.objHeld.containsKey(i + ":" + mover.name() + ":" + ford);
      check(held == !old, "CK01 " + (old ? "old game" : "new game") + ": the ford " + (old ? "waits for the turn start" : "held the moment it is occupied"));
    }
    // R208 option: the Russian towns immediate, the French at turn start
    Game r = game("R208", false, 1, Game.VB_FORMAL);
    int anyT = 0, tsB = 0; for (Scenario.Objective o : r.scenario.objectives) { if (o.anytime && o.side == Side.TOP) anyT++; if (!o.anytime && o.side == Side.BOTTOM) tsB++; }
    check(anyT == 1 && tsB == 1, "R208 formal: Russian towns immediate, French at turn start");
    check(game("R208", false, 1).scenario.objectives.size() == 1, "R208 as written: one objective as before");

    // --- Sand Quarry (B015's 7,3): infantry dice into and out of it, 2026 and original
    for (boolean orig : new boolean[] { false, true }) {
      Game g = orig ? game("B015", false, 1, Game.SQ_ORIGINAL) : game("B015", false, 1);
      Hex q = Board.parse("7,3"); Hex n = null; for (Hex h : g.board.neighbours(q)) if (g.board.tile(h) == Terrain.CLEAR) { n = h; break; }
      Piece inf = null; for (Piece p : g.pieces) if (!p.isLeader() && !p.gone && p.arm() == Arm.INFANTRY) { inf = p; break; }
      Hex home = inf.hex;
      inf.hex = n;
      int inMelee = Combat.terrainReduction(g, inf, n, q, true), inFire = Combat.terrainReduction(g, inf, n, q, false);
      inf.hex = q;
      int outMelee = Combat.terrainReduction(g, inf, q, n, true), outFire = Combat.terrainReduction(g, inf, q, n, false);
      inf.hex = home;
      String w = orig ? "original" : "2026";
      check(inMelee == (orig ? 1 : 0) && inFire == (orig ? 0 : 1), "Sand Quarry " + w + ": infantry into it, melee " + inMelee + " ranged " + inFire);
      check(outMelee == (orig ? 1 : 0) && outFire == (orig ? 1 : 0), "Sand Quarry " + w + ": infantry out of it, melee " + outMelee + " ranged " + outFire);
    }
    int sq = 0; for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); boolean has = t.contains("terrain: SAND_QUARRY"); if (has) { sq++; check(s.scenOptions.contains(Game.SQ_ORIGINAL), s.code + ": a Sand Quarry battlefield offers the original definition"); } }
    check(sq >= 9, "Sand Quarry scenarios found: " + sq);

    // --- every scenario with each option: starts, plays a while and replays identically
    int n = 0;
    for (String t : Scenario.builtIn()) {
      Scenario s = Scenario.parse(t);
      List<String[]> sets = new ArrayList<>(); sets.add(new String[0]);
      if (s.scenOptions.contains(Game.VB_FORMAL)) sets.add(new String[] { Game.VB_FORMAL });
      if (s.scenOptions.contains(Game.SQ_ORIGINAL)) sets.add(new String[] { Game.SQ_ORIGINAL });
      if (sets.size() == 1 && !t.contains("SCEN_1214")) continue;   // and those whose objectives changed in new games
      for (String[] o : sets) for (boolean old : new boolean[] { false, true }) {
        if (old && o.length > 0) continue;
        try {
          Game g = game(s.code, old, 5, o); Random rnd = new Random(9);
          for (int i = 0; i < 600 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, rnd);
          boolean was = Game.legacyStart; Game.legacyStart = old;   // a game begun before SCEN_1110 replays as one (MB03)
          Game copy; try { copy = Game.replay(g.scenario, g.encodedHistory()); } finally { Game.legacyStart = was; }
          check(copy.log().equals(g.log()), s.code + " " + Arrays.toString(o) + (old ? " old" : "") + ": replay identical");
          n++;
        } catch (RuntimeException e) { check(false, s.code + " " + Arrays.toString(o) + ": " + e); e.printStackTrace(); }
      }
    }
    System.out.println("scenario/option games played and replayed: " + n);
    System.out.println("ObjectiveTerms1214Test: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

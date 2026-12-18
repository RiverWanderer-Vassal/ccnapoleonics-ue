// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;
import ccnue.engine.Board.Hex;
import ccnue.engine.Board.Terrain;
import ccnue.engine.Types.*;
import java.nio.file.*;
import java.util.*;
/** NC01 Sagunto, NC02 Toulouse (Heights of Calvinet), NC03 EPIC Saragossa (commandsandcolors.net, 14 Dec 2026): their
 *  special rules (trained Spanish units, Baker rifles, loop-holed buildings, militia sabres, siege batteries, breaches,
 *  the Huerva, the city-held win). Run from the repository root: java -cp <classes> ccnue.engine.NcScenariosTest. */
public final class NcScenariosTest {
  static int checks, fails;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static Game game(String code) throws Exception {
    Scenario s = Scenario.parse(new String(Files.readAllBytes(Paths.get("engine/src/ccnue/scenarios/" + code + ".txt")), "UTF-8"));
    Game g = new Game(s, new Random(1)); g.start(new TreeSet<>()); return g;
  }
  static Piece at(Game g, String h) { return g.unitAt(Board.parse(h)); }
  public static void main(String[] a) throws Exception {
    // NC01: the Army of Extremadura's trained units use the Late War card, the rest stay Spanish
    Game g = game("NC01");
    Piece ln = at(g, "8,3"), lt = at(g, "11,3"), gr = at(g, "5,4"), plain = at(g, "15,3"), ha = at(g, "3,1");
    check(ln.type.retreatPerFlag() == 1 && ln.blocks == 4, "NC01 trained Line Infantry retreats 1 hex a flag");
    check(lt.blocks == 4 && plain.blocks == 5, "NC01 trained Light Infantry 4 blocks, the other Spanish one 5");
    check(gr.type.mayIgnore == 1, "NC01 trained Grenadiers ignore a flag");
    check(at(g, "14,2").type.retreatPerFlag() == 2, "NC01 untrained Line Infantry retreats 2 hexes a flag");
    check(ha.nation == Nation.BRITISH && ha.type.code.equals("HA"), "NC01 the British Horse Artillery");
    check(g.scenario.shoreFire != null, "NC01 shore fire");
    // a change of army variant keeps the trained units Late War (and LATE_WAR on turns them all)
    g.applyVariants(Collections.<String>emptyList());
    check(at(g, "8,3").type.retreatPerFlag() == 1, "NC01 trained unit stays Late War after the variants are applied");
    // NC02
    g = game("NC02");
    Piece rifles = at(g, "12,3"), other = at(g, "13,3");
    check(SpecialRules.srValue(rifles, "range").equals("3") && rifles.sr.contains("rounddown"), "NC02 Baker rifles range 3, round down");
    check(other.sr.isEmpty(), "NC02 the other Portuguese Light Infantry is plain");
    check(at(g, "19,5").blocks == 3 && at(g, "3,7").blocks == 3, "NC02 French cavalry 3 blocks");
    check(at(g, "15,6").conscript && at(g, "5,11").conscript && !at(g, "10,6").conscript, "NC02 conscripts");
    check(at(g, "4,3").type.mayIgnore == 1 && at(g, "2,2").type.retreatPerFlag() == 1, "NC02 trained Spanish");
    check(g.board.terrain(Board.parse("8,10")) == Terrain.RIVER && g.board.terrain(Board.parse("13,10")) == Terrain.BRIDGE, "NC02 canal and bridges");
    check(g.scenario.exits.size() == 1 && g.scenario.exits.get(0).hexes.size() == 17, "NC02 breakthrough hexes behind the canal");
    // NC03
    g = game("NC03");
    Piece mi = at(g, "5,2"), sln = at(g, "13,6"), fln = at(g, "8,10"), fa = at(g, "12,6"), ffa = at(g, "5,11"), fha = at(g, "2,10");
    check(!Game.entryStopsBattle(mi, Terrain.TOWN) && !Game.entryStopsBattle(sln, Terrain.CHURCH), "NC03 Spanish infantry loop-holed");
    check(Game.entryStopsBattle(fln, Terrain.TOWN), "NC03 French infantry stop in a town");
    check(Combat.sabres(g, mi), "NC03 militia in a town hit with sabres");
    Piece open = at(g, "7,5"); Hex was = open.hex; open.hex = Board.parse("6,5");
    check(!Combat.sabres(g, open), "NC03 militia in the open do not"); open.hex = was;
    check(SpecialRules.noRetreat(g, fa) && SpecialRules.noRetreat(g, ffa) && !SpecialRules.noRetreat(g, fha) && !SpecialRules.noRetreat(g, mi), "NC03 foot artillery stand, horse artillery and others retreat");
    check(fa.sr.contains("nomove") && ffa.sr.contains("nomove"), "NC03 foot artillery cannot move");
    check(at(g, "15,6").blocks == 2 && fa.blocks == 3, "NC03 two-block Spanish battery");
    check(g.option("GRAND_BATTERY"), "NC03 Grand Battery (Epic, GMT deck)");
    // the breaches: 14,6 is a town with works W and E, breached SW and SE
    Hex t = Board.parse("14,6"), sw = Board.step(t, "SW"), se = Board.step(t, "SE"), w = Board.step(t, "W");
    check(g.scenario.breached(t, sw) && g.scenario.breached(t, se) && !g.scenario.breached(t, w), "NC03 breach sides");
    check(Combat.terrainReduction(g, fln, sw, t, true) == 0, "NC03 melee through a breach: open ground");
    check(Combat.terrainReduction(g, fln, w, t, true) > 0, "NC03 melee through the works: reduced");
    Hex p9 = Board.parse("9,7");
    check(!Combat.fwFront(g, p9, Board.step(p9, "SE")) && Combat.fwFront(g, p9, Board.step(p9, "SW")), "NC03 9,7 breached SE only");
    // the Huerva
    Scenario.WaterRule hu = g.scenario.waterRules.get(Board.parse("12,10"));
    check(hu != null && hu.breakBayonet && hu.stop.isEmpty(), "NC03 the Huerva breaks a Bayonet Charge, does not stop movement");
    // the city-held win, at the end of the French player's 15th turn
    check(g.scenario.cityWin != null, "NC03 city win");
    g.active = Side.BOTTOM; g.turn = 29;
    Piece inCity = at(g, "8,10"); inCity.hex = Board.parse("9,6");
    SpecialRules.cityWin(g);
    check(g.phase() != Game.Phase.OVER, "NC03 a French unit in the city: no win");
    inCity.hex = Board.parse("8,10"); g.turn = 27;
    SpecialRules.cityWin(g);
    check(g.phase() != Game.Phase.OVER, "NC03 the 14th French turn: no win yet");
    g.turn = 29; SpecialRules.cityWin(g);
    check(g.phase() == Game.Phase.OVER && g.winner() == Side.TOP, "NC03 no French unit in the city after their 15th turn: Spain wins");
    System.out.println(checks + " checks, " + fails + " failed");
    System.out.println(fails == 0 ? "NcScenariosTest ALL OK" : "NcScenariosTest FAILED");
    if (fails > 0) System.exit(1);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;

import ccnue.engine.Board.Hex;
import ccnue.engine.Types.*;
import java.util.*;

/** GX01 Borodino's own rules: deal 7 discard 1, Napoleon's Scout, the watercourses, the objectives, cavalry exits, Short Supply. */
public class Gb02Test {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) {
    String t = null; for (String s : Scenario.builtIn()) if (Scenario.parse(s).code.equals("GX01")) t = s;
    for (String pl : new String[] { "2", "8" }) {
      Game g = new Game(Scenario.parse(t), new Random(3));
      g.start(new HashSet<>(Arrays.asList("DECK:GMT90", "PLAYERS:" + pl)));
      // the Pre-Battle Mother Russia roll comes first; the cards are dealt last (0.1.189)
      Random mr = new Random(5);
      for (int i = 0; i < 40 && g.decision().side == Side.TOP && g.decision().kind != Decision.Kind.CHOOSE_CARD; i++) RandomPlayer.step(g, mr);
      Decision d = g.decision();
      check(d.kind == Decision.Kind.CHOOSE_CARD && d.side == Side.BOTTOM && g.hands.get(Side.BOTTOM).size() == 7, pl + " players: French dealt 7 and asked to discard");
      g.apply(new Action(Action.Type.CHOOSE_CARD, d.cards.get(0).name()));
      check(g.hands.get(Side.BOTTOM).size() == 6 && g.hands.get(Side.TOP).size() == 5, pl + " players: hands 6 and 5 after the discard");
      Game c = Game.replay(g.scenario, g.encodedHistory()); check(c.log().equals(g.log()), pl + " players: replay");
    }
    Game g = new Game(Scenario.parse(t), new Random(3)); g.start(new HashSet<>(Arrays.asList("DECK:GMT90")));
    // a probe of each arm, moved onto the hexes tested
    Piece inf = null, cav = null, art = null;
    for (Piece p : g.pieces) if (p.side == Side.TOP && !p.isLeader()) { if (inf == null && p.arm() == Arm.INFANTRY) inf = p; if (cav == null && p.arm() == Arm.CAVALRY) cav = p; if (art == null && p.arm() == Arm.ARTILLERY) art = p; }
    Hex sem = Board.parse("14,8"), semFord = Board.parse("16,8"), kolFord = Board.parse("9,9"), kol = Board.parse("4,5");
    check(!g.stopsAt(sem, inf) && g.stopsAt(sem, cav) && g.stopsAt(sem, art), "Semenovka stops cavalry and artillery only");
    check(!g.stopsAt(semFord, cav) && !g.stopsAt(semFord, art), "the Semenovka ford stops nobody");
    check(!g.stopsAt(kolFord, inf) && !g.stopsAt(kolFord, cav), "the Kolocha fords stop nobody");
    check(g.stopsAt(kol, inf), "the Kolocha stops infantry");
    // battle restrictions: from the Semenovka, infantry battles in full, cavalry at -1; from a Kolocha ford everyone at -1
    Hex open = Board.parse("14,7");
    Hex was = inf.hex; inf.hex = sem; int ri = Combat.terrainReduction(g, inf, sem, open, false); inf.hex = was;
    was = cav.hex; cav.hex = sem; int rc = Combat.terrainReduction(g, cav, sem, open, true); cav.hex = was;
    check(ri == 0 && rc == 1, "Semenovka battle restrictions: infantry " + ri + ", cavalry " + rc);
    was = inf.hex; inf.hex = kolFord; int rk = Combat.terrainReduction(g, inf, kolFord, Board.parse("9,8"), false); inf.hex = was;
    check(rk == 1, "battling out of a Kolocha ford is reduced: " + rk);
    // objectives: the Great Redoubt for the French while the Russians do not hold both hexes
    Scenario.Objective gr = null; for (Scenario.Objective o : g.scenario.objectives) if (o.kind.equals("notall")) gr = o;
    check(gr != null && g.objectiveValue(gr, Side.BOTTOM, null) == 0, "the French have no Great Redoubt banners while the Russians hold both");
    Piece r1 = g.unitAt(Board.parse("10,5")); Hex h1 = r1.hex; r1.hex = Board.parse("10,4");
    check(g.objectiveValue(gr, Side.BOTTOM, null) == 2, "two French banners once a Great Redoubt hex is lost");
    r1.hex = h1;
    // Short Supply: not against the Russians on the Great Redoubt
    check(g.shortSupplyBarred(Side.BOTTOM, g.unitAt(Board.parse("11,5"))) && !g.shortSupplyBarred(Side.TOP, g.unitAt(Board.parse("11,5"))), "Short Supply barred on the Great Redoubt");
    // exits: Russian cavalry from the French baseline, only from the hex it started on; infantry never
    Hex base = Board.parse("5,11"); Hex cw = cav.hex; int cm = cav.moved;
    cav.hex = base; cav.moved = 0; check(g.exitFrom(base, cav) != null, "Russian cavalry may exit from the French baseline");
    cav.moved = 1; check(g.exitFrom(base, cav) == null, "not after moving onto the baseline this turn");
    cav.hex = cw; cav.moved = cm;
    Hex iw = inf.hex; inf.hex = base; inf.moved = 0; check(g.exitFrom(base, inf) == null, "infantry may not exit"); inf.hex = iw;
    check(g.exitFrom(Board.parse("5,1"), cav) == null || cav.hex.r == 1, "no exit over the Russians' own baseline");
    System.out.println("GX01: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

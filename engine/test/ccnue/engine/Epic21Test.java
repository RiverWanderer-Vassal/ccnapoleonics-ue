// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;

import ccnue.engine.Board.Hex;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * EPIC21 Quatre Bras (Mark, 4 Nov 2026): Wellington's pre-battle relocation (up to 4 hexes in total), the Quatre Bras
 * objective (1 banner to the British, 2 to the French, the British holding it from the start), the stream (movement
 * not stopped, melee into or out of it at -1 die, ranged fire out of it not reduced), and the French time pressure (a
 * Scout card may take a Permanent Victory Banner, never the winning one). Random games finish and replay identically.
 */
public class Epic21Test {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }

  public static void main(String[] a) {
    String text = null;
    for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("EPIC21")) text = t;
    check(text != null, "EPIC21 is in the library");
    Scenario sc = Scenario.parse(text);
    Scenario.Objective qb = sc.objectives.get(0);
    check(qb.worth(Side.TOP) == 1 && qb.worth(Side.BOTTOM) == 2 && qb.startHolder == Side.TOP, "Quatre Bras worth 1 British / 2 French, British start");
    check(sc.redeploy.get(Side.TOP) == 4 && sc.scoutBanner.contains(Side.TOP), "redeploy and scoutbanner read");
    check(sc.banners == 15 && sc.tactician.get(Side.TOP) == 6 && sc.tactician.get(Side.BOTTOM) == 4, "banners and Tactician cards");

    // Wellington's relocation, then the battle with the British holding Quatre Bras
    Game g = new Game(Scenario.parse(text), new Random(5));
    g.start(new HashSet<>(Arrays.asList("DECK:GMT90")));
    Decision d = g.decision();
    check(d.kind == Decision.Kind.SELECT_PIECE && d.side == Side.TOP && d.msg.key.equals("prompt.redeploy") && d.canDecline, "first the British relocation: " + d);
    check(g.banners(Side.TOP) == 1, "the start-held Quatre Bras banner is shown before the battle begins (0.1.211)");
    int moved = 0;
    while (g.decision().msg != null && g.decision().msg.key.startsWith("prompt.redeploy") && moved < 10) {
      Decision s = g.decision();
      if (s.kind == Decision.Kind.SELECT_PIECE) { g.apply(new Action(Action.Type.SELECT_PIECE, String.valueOf(s.pieces.get(0)))); continue; }
      Piece p = g.piece(s.pieces.get(0)); Hex far = null;
      for (Hex h : s.hexes) if (!h.equals(p.hex) && (far == null || Board.distance(p.hex, h) > Board.distance(p.hex, far))) far = h;
      int before = Board.distance(p.hex, far);
      g.apply(new Action(Action.Type.SELECT_HEX, far.toString()));
      check(p.hex.equals(far), "the unit moved");
      moved += before;
    }
    check(moved == 4, "four hexes relocated in all (" + moved + ")");
    check(g.banners(Side.TOP) == 1, "British start with the Quatre Bras banner (" + g.banners(Side.TOP) + ")");
    check(g.log().stream().anyMatch(l -> l.contains("finished relocating")), "relocation logged as done");

    // optional rule (Mark, 4 Nov 2026): the Allied line infantry retreat 2 hexes a flag only when chosen
    check(sc.scenOptions.contains("QB_RETREAT2"), "the 2-hex retreat is offered as an option");
    for (boolean opt : new boolean[] { false, true }) {
      Game q = new Game(Scenario.parse(text), new Random(2));
      Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90")); if (opt) o.add("QB_RETREAT2");
      q.start(o);
      int r2 = 0, ln = 0; for (Piece p : q.pieces) if (!p.isLeader() && p.nation == Nation.PORTUGUESE && p.type.code.equals("LN")) { ln++; if (p.retreat2) r2++; }
      check(ln == 6 && r2 == (opt ? 6 : 0), "Allied line infantry retreat 2 only with the option (" + opt + ": " + r2 + "/" + ln + ")");
    }

    // the stream: melee into or out at -1, ranged fire out of it not reduced
    Hex stream = Board.parse("14,7"), bank = Board.parse("14,6");
    check(sc.waterRules.get(stream) != null && sc.waterRules.get(stream).meleeOnly && sc.waterRules.get(stream).stop.isEmpty(), "stream rule read");
    Piece inf = null; for (Piece p : g.pieces) if (!p.isLeader() && p.arm() == Arm.INFANTRY && !p.gone) { inf = p; break; }
    Hex home = inf.hex;
    if (g.unitAt(stream) == null && g.unitAt(bank) == null) {
      inf.hex = stream;
      check(Combat.terrainReduction(g, inf, stream, bank, true) == 1, "melee out of the stream -1");
      check(Combat.terrainReduction(g, inf, stream, bank, false) == 0, "fire out of the stream not reduced");
      inf.hex = bank;
      check(Combat.terrainReduction(g, inf, bank, stream, true) == 1, "melee into the stream -1");
      check(Combat.terrainReduction(g, inf, bank, stream, false) == 0, "fire into the stream not reduced");
      check(!g.stopsAt(stream, inf), "the stream does not stop movement");
      inf.hex = home;
    } else check(false, "test hexes 14,6 and 14,7 occupied");

    // random games: the time-pressure choice comes up, never for the winning banner; games end and replay identically
    int asked = 0, taken = 0, over = 0;
    for (long seed = 1; seed <= 12; seed++) {
      Game r = new Game(Scenario.parse(text), new Random(seed));
      r.start(new HashSet<>(Arrays.asList("DECK:GMT90")));
      Random rnd = new Random(seed * 31);
      for (int i = 0; i < 20000 && r.phase() != Game.Phase.OVER; i++) {
        Decision x = r.decision();
        if (x.msg != null && x.msg.key.equals("prompt.scoutBanner")) {
          asked++;
          check(r.banners(x.side) + 1 < r.scenario.banners, "asked when the banner would win");
          int b = r.banners(x.side);
          String pick = rnd.nextBoolean() ? "SCOUT_BANNER" : "DRAW";
          r.apply(new Action(Action.Type.RESPOND, pick));
          if (pick.equals("SCOUT_BANNER")) { taken++; check(r.banners(x.side) == b + 1, "the banner was gained"); }
          continue;
        }
        try { RandomPlayer.step(r, rnd); } catch (RuntimeException e) { check(false, "seed " + seed + ": " + e); break; }
      }
      if (r.phase() == Game.Phase.OVER) over++;
      Game copy = Game.replay(r.scenario, r.encodedHistory());
      check(copy.log().equals(r.log()), "replay identical, seed " + seed);
    }
    System.out.println("EPIC21: games over " + over + "/12, time-pressure choices " + asked + ", banners taken " + taken);
    check(over == 12 && asked > 0 && taken > 0, "games end and the time pressure is used");
    System.out.println("EPIC21 Quatre Bras: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

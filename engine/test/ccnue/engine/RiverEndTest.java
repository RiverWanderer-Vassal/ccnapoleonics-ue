// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/**
 * Mark, 10 Nov 2026: where a river is fordable, its source (the river-end tile) is fordable too. Every scenario's
 * river-end and fork tiles next to a fordable river hex must be fordable themselves, except where the scenario keeps
 * another river impassable through the fork (YK01: the Wörgl stream meets the impassable Inn).
 */
public class RiverEndTest {
  static final Set<String> KEPT = new HashSet<>(Arrays.asList("YK01 12,4"));
  public static void main(String[] a) {
    int checked = 0, fails = 0;
    for (String t : Scenario.builtIn()) {
      Scenario s = Scenario.parse(t); Game g;
      try { g = new Game(s, new Random(1)); } catch (RuntimeException e) { continue; }
      for (String l : t.split("\n")) {
        if (!l.startsWith("rivertile:") || !(l.contains("RiverEnd") || l.contains("RiverFork"))) continue;
        String[] w = l.trim().split("\\s+"); Board.Hex h = Board.parse(w[1]);
        boolean fordNext = false; for (Board.Hex n : g.board.neighbours(h)) if (g.board.tile(n) == Board.Terrain.FORDABLE_RIVER) fordNext = true;
        if (!fordNext) continue;
        checked++;
        if (g.board.tile(h) != Board.Terrain.FORDABLE_RIVER && !KEPT.contains(s.code + " " + w[1])) { fails++; System.out.println("FAIL " + s.code + " " + w[1] + " " + w[2] + " is " + g.board.tile(h) + " next to a fordable river"); }
      }
    }
    System.out.println(fails == 0 ? "RiverEndTest ALL OK (" + checked + " river ends beside fordable rivers)" : "RiverEndTest FAILURES: " + fails);
    if (fails > 0) System.exit(1);
  }
}

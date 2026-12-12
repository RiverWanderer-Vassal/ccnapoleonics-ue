// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Mark, 10 Nov 2026 (Vimeiro's name a row below its town): every place-name label sits on what it names. A river or
 * lake name on water, a hill name on a hill, a wood on a forest; a village name not on an open hex beside an unnamed
 * building. The names are sorted as tools/scen/labels.py sorts them (the converter that places them).
 */
public class LabelPlaceTest {
  static final Pattern WATER = Pattern.compile("(?i).*\\b(river|stream|brook|creek|rio|arroyo|canal|mere|lake|pond|ford)\\b.*");
  static final Pattern HILL = Pattern.compile("(?i).*\\b(hill|hills|heights|ridge|ridgeline|plateau|knoll)\\b.*");
  static final Pattern WOOD = Pattern.compile("(?i).*\\b(wood|woods|forest|copse|grove)\\b.*");
  static final Pattern EXIT = Pattern.compile("(?i).*\\b(exit|escape)\\b.*");
  static boolean building(Board.Terrain t) {
    switch (t) { case TOWN: case WINDMILL: case WALLED_FARM: case WALLED_GARDEN: case CHURCH: case ORCHARD: case SAND_QUARRY: return true; default: return false; }
  }
  static boolean water(Board.Terrain t) {
    switch (t) { case RIVER: case FORDABLE_RIVER: case FORD: case BRIDGE: case LAKE: case FROZEN_LAKE: return true; default: return false; }
  }
  public static void main(String[] a) {
    int checked = 0, fails = 0;
    for (String t : Scenario.builtIn()) {
      Scenario s = Scenario.parse(t); Game g;
      try { g = new Game(s, new Random(1)); } catch (RuntimeException e) { continue; }
      for (Map.Entry<Board.Hex, String> e : s.labels.entrySet()) {   // a label over several hexes ("x,y+x,y") by its first
        Board.Hex h = e.getKey(); String name = e.getValue(); Board.Terrain tile = g.board.tile(h);
        checked++; String why = null;
        boolean edge = h.c == 1 || h.r == 1 || h.r == g.board.rows || h.c >= g.board.cols - (h.r % 2 == 0 ? 1 : 0);
        if (WATER.matcher(name).matches()) { if (!water(tile) && !edge) why = "a water name"; }   // at the edge: water beyond the map (P410's lakes)
        else if (HILL.matcher(name).matches()) { if (tile != Board.Terrain.HILL && tile != Board.Terrain.RUGGED_HILL && !building(tile)) why = "a hill name"; }
        else if (WOOD.matcher(name).matches()) { if (tile != Board.Terrain.FOREST && !building(tile)) why = "a wood name"; }
        else if (!EXIT.matcher(name).matches() && tile == Board.Terrain.CLEAR)
          for (Board.Hex n : g.board.neighbours(h)) if (building(g.board.tile(n)) && g.board.label(n) == null) { why = "a place name beside the unnamed " + g.board.tile(n) + " " + n; break; }
        if (why != null) { fails++; System.out.println("FAIL " + s.code + " " + h + " " + name + ": " + why + " on " + tile); }
      }
      // Mark, 10 Nov 2026 (Q28): every name shows before the start, rivers and streams too (Talavera's Portina Brook had
      // gone missing): a named watercourse the scenario knows only hex by hex ("feature:") must have a label of its own
      Set<String> named = new HashSet<>(); for (String n : s.labels.values()) named.add(n.toLowerCase(Locale.ROOT));
      Set<String> rivers = new TreeSet<>();
      for (Map.Entry<Board.Hex, String> e : s.featureNames.entrySet()) if (water(g.board.tile(e.getKey()))) rivers.add(e.getValue());
      for (String r : rivers) {
        checked++; boolean ok = false;
        for (String n : named) if (n.contains(r.toLowerCase(Locale.ROOT)) || r.toLowerCase(Locale.ROOT).contains(n)) ok = true;
        if (!ok) { fails++; System.out.println("FAIL " + s.code + " " + r + ": a watercourse with no label (its name would not show)"); }
      }
    }
    System.out.println(fails == 0 ? "LabelPlaceTest ALL OK (" + checked + " labels)" : "LabelPlaceTest FAILURES: " + fails);
    if (fails > 0) System.exit(1);
  }
}

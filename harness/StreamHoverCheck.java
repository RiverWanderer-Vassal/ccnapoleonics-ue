package ccnue.engine;
import java.util.*;
import ccnue.engine.Board.Hex;
import ccnue.engine.Board.Terrain;
import ccnue.engine.Types.Arm;
/** The hover card's line for every stream, river and ford is what the engine plays, in every scenario (Mark, Marengo's
 *  Fontanone, 2 Jan 2027): the dice lost battling into and out of it, by arm, melee and ranged, and whether it stops. */
public final class StreamHoverCheck {
  static int bad = 0, n = 0;
  static void check(boolean ok, String what) { n++; if (!ok) { bad++; System.out.println("FAIL " + what); } }
  static int cell(String c, boolean melee) {
    if (c.isEmpty() || c.startsWith("0")) return 0;
    if (c.contains("\u1D39") && !melee) return 0;
    return Integer.parseInt(c.replaceAll("[^0-9]", ""));
  }
  public static void main(String[] a) {
    int battles = 0;
    for (String t : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(t); Game g;
      try { g = new Game(sc, new Random(1)); g.start(Collections.emptySet()); } catch (RuntimeException e) { check(false, sc.code + " does not start: " + e); continue; }
      Set<String> seen = new HashSet<>();
      for (Hex h : g.board.allHexes()) {
        Terrain tr = g.board.tile(h); Scenario.WaterRule w = g.scenario.waterRules.get(h);
        if (w == null && tr != Terrain.FORDABLE_RIVER && tr != Terrain.FORD) continue;
        if (g.board.hasFieldWorks(h) || g.scenario.steepHills.contains(h)) continue;
        Hex c = null; for (Hex x : g.board.neighbours(h)) if (g.board.onBoard(x) && g.board.terrain(x) == Terrain.CLEAR && !g.scenario.waterRules.containsKey(x) && !g.board.hasFieldWorks(x)) { c = x; break; }
        if (c == null || !seen.add(tr + "/" + (w == null ? "" : w.stop + "" + w.battle + w.out + w.meleeOnly + w.intoAll + w.impassable))) continue;
        String[] r = ccnue.ui.StreamHoverLine.of(g, h);
        for (Arm arm : Arm.values()) {
          int k = arm == Arm.INFANTRY ? 0 : arm == Arm.CAVALRY ? 1 : arm == Arm.ARTILLERY ? 2 : -1; if (k < 0) continue;
          Piece p = null; for (Piece x : g.pieces) if (!x.isLeader() && x.arm() == arm && SpecialRules.hitArm(g, x) == arm && !SpecialRules.sappers(g, x)) { p = x; break; }
          if (p == null || g.impassable(h, p)) continue;
          for (boolean melee : new boolean[] { true, false }) {
            int in = Combat.terrainReduction(g, p, c, h, melee), out = Combat.terrainReduction(g, p, h, c, melee);
            String at = sc.code + " " + h + " " + tr + " " + arm + (melee ? " melee" : " ranged");
            check(cell(r[2 + k], melee) == in, at + " into: card " + r[2 + k] + ", played -" + in);
            check(cell(r[5 + k], melee) == out, at + " out: card " + r[5 + k] + ", played -" + out);
          }
          check(r[1].equals("free") == !g.stopsAt(h, p) || (w != null && !w.stop.isEmpty() && w.stop.size() < 3), sc.code + " " + h + " " + arm + ": card " + r[1] + ", stops " + g.stopsAt(h, p));
        }
      }
      if (!seen.isEmpty()) battles++;
    }
    check(battles > 60, "battles with a stream: " + battles);
    System.out.println(bad == 0 ? "ALL OK (" + n + " checks, " + battles + " battles)" : bad + " of " + n + " FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }
}

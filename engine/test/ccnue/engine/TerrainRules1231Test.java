package ccnue.engine;
import java.util.*;
import ccnue.engine.Board.Hex;
import ccnue.engine.Board.Terrain;
import ccnue.engine.Types.Arm;

/** Terrain special rules played as written (SCEN_1231, core row "Terrain a special rule changes", Mark, 31 Dec 2026):
 *  new games of the full build play each corrected battle by its words; games begun before it, and the 12 Days build,
 *  play as they did. */
public final class TerrainRules1231Test {
  static int bad = 0, checks = 0;
  static void check(boolean ok, String what) { checks++; if (!ok) { bad++; System.out.println("FAIL: " + what); } }
  static Game game(String code, boolean before, boolean alpha) {
    boolean was = Game.alphaRules; Game.alphaRules = alpha;
    try {
      Set<String> o = new HashSet<>(); o.add("DECK:GMT90");
      Action st = Game.startAction(o); List<String> l = new ArrayList<>(st.args); if (before) l.remove(Game.SCEN_1231);
      Game g = new Game(ScenarioAnswersTest.scen(code), new Random(1)); g.apply(new Action(st.type, l.toArray(new String[0]))); return g;
    } finally { Game.alphaRules = was; }
  }
  static Piece of(Game g, Arm arm) { for (Piece p : g.pieces) if (!p.isLeader() && p.arm() == arm) return p; throw new IllegalStateException("no " + arm); }
  static Hex first(Game g, Terrain t) { for (Hex h : g.board.allHexes()) if (g.board.terrain(h) == t) try { clearBeside(g, h); return h; } catch (IllegalStateException e) { } throw new IllegalStateException("no " + t); }
  static Hex clearBeside(Game g, Hex h) { for (Hex n : g.board.neighbours(h)) if (g.board.onBoard(n) && g.board.terrain(n) == Terrain.CLEAR && !g.scenario.waterRules.containsKey(n)) return n; throw new IllegalStateException("no clear hex by " + h); }
  /** { stops infantry, infantry melee into, infantry out, artillery ranged into } on this hex. */
  static int[] look(Game g, Hex h) {
    Piece inf = of(g, Arm.INFANTRY), art = of(g, Arm.ARTILLERY); Hex c = clearBeside(g, h);
    return new int[] { g.stopsAt(h, inf) ? 1 : 0, Combat.terrainReduction(g, inf, c, h, true), Combat.terrainReduction(g, inf, h, c, true), Combat.terrainReduction(g, art, c, h, false) };
  }
  public static void main(String[] a) {
    // streams the rule only frees of the stop: movement goes on, battle dice as any stream
    for (String code : new String[] { "B011", "B014", "EPIC08", "JH01", "KB01" }) {
      Game n = game(code, false, false), o = game(code, true, false), t = game(code, false, true);
      Hex h = first(n, Terrain.FORDABLE_RIVER);
      check(n.option(Game.SCEN_1231) && !t.option(Game.SCEN_1231), code + ": new full-build games have SCEN_1231, the 12 Days build not");
      check(Arrays.equals(look(n, h), new int[] { 0, 1, 1, 0 }), code + " new: no stop, melee into -1, out -1: " + Arrays.toString(look(n, h)));
      check(Arrays.equals(look(o, h), new int[] { 0, 0, 1, 0 }), code + " before: as it was " + Arrays.toString(look(o, h)));
      check(Arrays.equals(look(t, h), look(o, h)), code + " 12 Days: as it was");
    }
    { Game n = game("KP01", false, false), o = game("KP01", true, false); Hex h = first(n, Terrain.FORDABLE_RIVER);   // the Goldbach: a fordable stream
      check(Arrays.equals(look(n, h), new int[] { 1, 1, 1, 0 }), "KP01 new: the Goldbach stops and reduces " + Arrays.toString(look(n, h)));
      check(Arrays.equals(look(o, h), new int[] { 0, 0, 1, 0 }), "KP01 before: as it was " + Arrays.toString(look(o, h))); }
    for (String code : new String[] { "BH06", "R209" }) {   // the shallow fords: no stop, no dice lost
      Game n = game(code, false, false), o = game(code, true, false); Hex h = first(n, Terrain.FORD);
      check(n.scenario.waterRules.containsKey(h), code + ": the ford has its watercourse rule");
      check(Arrays.equals(look(n, h), new int[] { 0, 0, 0, 0 }), code + " new: the ford stops nothing, costs no die " + Arrays.toString(look(n, h)));
      check(Arrays.equals(look(o, h), new int[] { 0, 1, 1, 0 }), code + " before: as it was " + Arrays.toString(look(o, h)));
    }
    { Game n = game("BH07", false, false), o = game("BH07", true, false); Hex h = null; for (Hex x : new TreeSet<>(n.scenario.waterRules.keySet())) try { clearBeside(n, x); h = x; break; } catch (IllegalStateException e) { }   // artillery -1 into it, infantry free
      check(look(n, h)[3] == 1 && look(n, h)[1] == 0 && look(n, h)[0] == 1, "BH07 new: artillery -1 battling into the stream " + Arrays.toString(look(n, h)));
      check(look(o, h)[3] == 0, "BH07 before: as it was"); }
    { Game n = game("GG01", false, false), o = game("GG01", true, false); Piece inf = of(n, Arm.INFANTRY);   // the Littawa: not fordable but at its two fords; the Goldbach no stop
      for (String x : new String[] { "7,1", "8,2", "9,2", "11,2", "12,3", "12,4", "13,5" }) { Hex h = Board.parse(x);
        check(n.impassable(h, inf) && !o.impassable(h, of(o, Arm.INFANTRY)), "GG01 " + x + ": the Littawa impassable in new games only"); }
      check(!n.impassable(Board.parse("8,1"), inf) && !n.impassable(Board.parse("10,2"), inf), "GG01: its two fords fordable");
      Hex gb = Board.parse("10,6"); check(Arrays.equals(look(n, gb), new int[] { 0, 1, 1, 0 }), "GG01 new: the Goldbach " + Arrays.toString(look(n, gb)));
      check(Arrays.equals(look(o, gb), new int[] { 0, 0, 1, 0 }), "GG01 before: the Goldbach as it was"); }
    { Game n = game("E601", false, false); Hex h = first(n, Terrain.FORDABLE_RIVER);   // unchanged: no dice lost battling into the Goldbach
      check(Arrays.equals(look(n, h), new int[] { 0, 0, 1, 0 }), "E601 unchanged " + Arrays.toString(look(n, h))); }
    System.out.println(bad == 0 ? "ALL OK (" + checks + " checks)" : bad + " FAILED");
  }
}

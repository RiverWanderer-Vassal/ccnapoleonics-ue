// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccnue.engine.Board.Terrain;
import ccue.engine.Side;
import java.util.*;

/** SCEN_0102 (Mark's Marengo games, 2 Jan 2027, #222 and #228): GG07 Marengo in new games gives the French 6 Command cards
 *  (squares included) at the end of their turn 3 and the brook's western hexes are the fordable Fontanone; games begun
 *  before keep 7 cards and the impassable hexes, and both replay as played. */
public class MarengoTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static int cards(Game g, Side s) { int n = g.hands.get(s).size(); for (Object c : g.squareTrack.get(s)) if (c != null) n++; return n; }

  public static void main(String[] a) {
    String t = null; for (String x : Scenario.builtIn()) if (Scenario.parse(x).code.equals("GG07")) t = x;
    if (t == null) { System.out.println("MarengoTest: GG07 not in the library (bash tools/get-scenarios.sh)"); System.exit(1); }
    for (boolean now : new boolean[] { true, false }) {
      int seen = 0;
      for (int s = 1; s <= 12; s++) {
        Game g = new Game(Scenario.parse(t), new Random(s));
        Action st = Game.startAction(new HashSet<>(Collections.singleton("DECK:GMT75"))); List<String> l = new ArrayList<>(st.args); if (!now) { l.remove(Game.SCEN_0102); l.remove(Game.SCEN_0102B); }
        g.apply(new Action(st.type, l.toArray(new String[0])));
        check(g.option(Game.SCEN_0102) == now, "seed " + s + ": SCEN_0102 " + now);
        for (String h : new String[] { "2,3", "1,4" }) {
          Terrain want = now ? Terrain.FORDABLE_RIVER : Terrain.RIVER;
          check(g.board.tile(Board.parse(h)) == want, h + " is " + want + " (" + g.board.tile(Board.parse(h)) + ")");
          if (now) check(g.place(Board.parse(h)).contains("Fontanone"), h + " named " + g.place(Board.parse(h)));
        }
        for (String h : new String[] { "2,1", "1,2" }) check(g.board.tile(Board.parse(h)) == Terrain.RIVER && g.place(Board.parse(h)).contains("Bormida"), h + " is the Bormida: " + g.place(Board.parse(h)));
        if (now) for (Hex h : g.board.allHexes()) if (g.board.tile(h) == Terrain.FORDABLE_RIVER) check(!g.place(h).contains("Bormida"), h + " is not the Bormida: " + g.place(h));
        Random r = new Random(s * 7L);
        while (g.phase() != Game.Phase.OVER && g.turn() < 7) {   // to the start of the Allied turn 4
          String cic = g.commander(Side.BOTTOM); if (!"Victor".equals(cic)) check(false, "seed " + s + ", turn " + g.turn() + ": Victor commands the French, not " + cic);
          RandomPlayer.step(g, r);
        }
        if (g.phase() == Game.Phase.OVER) continue;
        int n = cards(g, Side.BOTTOM); seen++;
        check(n == (now ? 6 : 7), "seed " + s + (now ? " (new)" : " (old)") + ": the French have " + n + " cards after turn 3");
        check("Napoleon".equals(g.commander(Side.BOTTOM)) && "Michael Von Melas".equals(g.commander(Side.TOP)), "seed " + s + ": Napoleon commands from the end of the French turn 3: " + g.commander(Side.BOTTOM));
        check(Game.replay(g.scenario, g.encodedHistory()).stateDigest().equals(g.stateDigest()), "seed " + s + ": replays identically");
      }
      check(seen > 5, "games that reached turn 4: " + seen);
    }
    // SCEN_0102B: in the Fontanone a unit battles with 1 die less; battling into it costs none, and it stops nobody
    for (int mode = 0; mode < 3; mode++) {   // new; 0.1.547 and 0.1.548; before
      Action st = Game.startAction(new HashSet<>(Collections.singleton("DECK:GMT75"))); List<String> l = new ArrayList<>(st.args);
      check(l.contains(Game.SCEN_0102B), "new games have SCEN_0102B"); if (mode > 0) l.remove(Game.SCEN_0102B); if (mode > 1) l.remove(Game.SCEN_0102);
      Game g = new Game(Scenario.parse(t), new Random(1)); g.apply(new Action(st.type, l.toArray(new String[0]))); int brook = 0;
      for (Hex h : g.board.allHexes()) if (g.board.tile(h) == Terrain.FORDABLE_RIVER) {
        brook++;
        for (Types.Arm arm : Types.Arm.values()) {
          Piece p = null; for (Piece x : g.pieces) if (!x.isLeader() && x.arm() == arm) p = x;
          if (p == null) continue;
          check(!g.stopsAt(h, p), mode + " " + h + ": the brook does not stop " + arm);
          for (Hex c : g.board.neighbours(h)) if (g.board.onBoard(c) && g.board.terrain(c) == Terrain.CLEAR) for (boolean melee : new boolean[] { true, false }) {
            int in = mode > 0 && (melee || arm == Types.Arm.CAVALRY) ? 1 : 0;
            check(Combat.terrainReduction(g, p, c, h, melee) == in, mode + " " + arm + " from " + c + " into the brook " + h + ", melee " + melee + ": -" + in);
            check(Combat.terrainReduction(g, p, h, c, melee) == 1, mode + " " + arm + " out of the brook " + h + " to " + c + ", melee " + melee + ": -1");
          }
        }
      }
      check(brook == (mode == 2 ? 13 : 15), mode + ": brook hexes " + brook);
    }
    System.out.println(fail == 0 ? "MarengoTest ALL OK (" + pass + ")" : "MarengoTest FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }
}

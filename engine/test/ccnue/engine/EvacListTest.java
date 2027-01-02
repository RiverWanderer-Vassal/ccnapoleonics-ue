// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/** EVAC_LIST (2 Jan 2027): in PF04 Bubierca a Spanish unit that ends its move on its own baseline row is evacuated after the
 *  step, so the battle decision made in that step still offered it (the turn waited for Finish with nothing to battle, and
 *  the random player failed on it). New games: no decision offers a unit that has left, and every unit a battle decision
 *  offers can battle. Games begun before keep the old list and replay as they were. */
public class EvacListTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static int exited(Game g) { int n = 0; for (Piece p : g.pieces) if (p.exited) n++; return n; }

  public static void main(String[] a) {
    String t = null; for (String x : Scenario.builtIn()) if (Scenario.parse(x).code.equals("PF04")) t = x;
    if (t == null) { System.out.println("EvacListTest: PF04 not in the library (bash tools/get-scenarios.sh)"); System.exit(1); }
    int newSeen = 0, oldSeen = 0, oldStale = 0;
    List<Integer> seeds = new ArrayList<>();   // seed 102: a Spanish unit's last move puts it on the row with a battle still to come
    for (String x : System.getProperty("seeds", "1,2,3,4,5,6,7,8,9,10,102").split(",")) if (x.contains("-")) { for (int i = Integer.parseInt(x.split("-")[0]); i <= Integer.parseInt(x.split("-")[1]); i++) seeds.add(i); } else seeds.add(Integer.parseInt(x));
    for (boolean newRule : new boolean[] { true, false }) for (int s : seeds) {
      Game g = new Game(Scenario.parse(t), new Random(s));
      Action st = Game.startAction(new HashSet<>());
      List<String> args = new ArrayList<>(); for (int i = 0; st.arg(i) != null; i++) if (newRule || !st.arg(i).equals(Game.EVAC_LIST)) args.add(st.arg(i));
      g.apply(new Action(st.type, args.toArray(new String[0])));   // without EVAC_LIST: a game begun before it
      check(g.option(Game.EVAC_LIST) == newRule, "seed " + s + ": EVAC_LIST " + (newRule ? "on for a new game" : "off"));
      Random r = new Random(s * 13L);
      for (int i = 0; i < 30000 && g.phase() != Game.Phase.OVER; i++) {
        int before = exited(g);
        RandomPlayer.step(g, r);
        if (exited(g) == before) continue;
        Decision d = g.decision();
        boolean stale = false, noTarget = false;
        for (int id : d.pieces) { Piece p = g.piece(id); if (p.gone) stale = true; else if (d.kind == Decision.Kind.COMBAT && Combat.targets(g, p).isEmpty()) noTarget = true; }
        if (newRule) { newSeen++; check(!stale, "seed " + s + " step " + i + ": a unit that has left is not offered (" + d + ")"); check(!noTarget, "seed " + s + " step " + i + ": every unit offered can battle (" + d + ")"); }
        else { oldSeen++; if (stale) oldStale++; }
      }
      check(Game.replay(g.scenario, g.encodedHistory()).log().equals(g.log()), "seed " + s + (newRule ? " (new)" : " (old)") + ": replays identically");
    }
    check(newSeen > 0, "units left the board in the new games (" + newSeen + ")");
    check(oldStale > 0, "the old list still offers a unit that has left, so old games replay as they were (" + oldStale + " of " + oldSeen + ")");
    System.out.println("exits seen: new games " + newSeen + ", old games " + oldSeen + " (" + oldStale + " with the old list's departed unit)");
    System.out.println(fail == 0 ? "EvacListTest ALL OK (" + pass + ")" : "EvacListTest FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }
}

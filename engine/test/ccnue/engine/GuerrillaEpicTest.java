// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/**
 * EPIC and Grand Battle Guerrilla Action, on test versions of Austerlitz whose Russian line and light infantry are made
 * Spanish (with Guerrilla counters): a card is stopped only by a counter held facing it (one a turn, never a
 * multi-section card), Scout gains go where at least four Spanish units are, and games replay identically. Also the
 * sub-commander's Scout choice on McGilchrist's two boards.
 */
public class GuerrillaEpicTest {
  static String spanish(String t, boolean corps) {
    t = t.replace("TOP RUSSIAN LN ", "TOP SPANISH LN ").replace("TOP RUSSIAN LT ", "TOP SPANISH LT ").replaceAll("(?m)^motherrussia:.*\\n", "");
    t = t + "\nguerrilla: TOP 3 6\n";
    if (corps) t = t.replace("corps: TOP RIGHT cards=3 tactician=3 russia=3", "corps: TOP RIGHT cards=3 tactician=3 guerrilla=1").replace("corps: TOP CENTER cards=2 tactician=2 russia=1", "corps: TOP CENTER cards=2 tactician=2 guerrilla=1").replace("corps: TOP LEFT cards=4 tactician=3 russia=3", "corps: TOP LEFT cards=4 tactician=3 guerrilla=1");
    return t;
  }
  public static void main(String[] a) {
    String epic = null, gb = null;
    for (String t : Scenario.builtIn()) { String c = Scenario.parse(t).code; if (c.equals("EPIC01")) epic = spanish(t, false); if (c.equals("GB01")) gb = spanish(t, true); }
    int bad = 0;
    String[][] runs = { { "EPIC 2", "E", "" }, { "EPIC 6", "E", "PLAYERS:6" }, { "EPIC 8", "E", "PLAYERS:8" }, { "GB 8", "G", "PLAYERS:8" }, { "GB two boards 4", "G", "PLAYERS:4,GBP:MCG" } };
    for (String[] run : runs) {
      int asked = 0, ahead = 0, stopped = 0, gains = 0, subScouts = 0, oldMarch = 0; Set<String> starStops = new HashSet<>();
      for (long seed = 1; seed <= 10; seed++) {
        Game g = new Game(Scenario.parse(run[1].equals("E") ? epic : gb), new Random(seed));
        Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90")); for (String x : run[2].split(",")) if (!x.isEmpty()) o.add(x);
        boolean old = seed % 2 == 0;   // even seeds: an older game, without GU_ORDERS_ONLY
        g.start(o);
        if (old) g.options.remove(Epic.GU_ORDERS_ONLY);
        if (seed % 3 == 0) g.options.remove(Epic.GU_FIRST);   // every third seed: before GU_FIRST
        Random r = new Random(seed);
        for (int i = 0; i < 2000 && g.phase() != Game.Phase.OVER; i++) {
          Decision d = g.decision();
          if (d.msg != null && d.msg.key.equals("prompt.guerrilla")) {
            asked++;
            NationalRules.EpicGuerrillaProc p = (NationalRules.EpicGuerrillaProc) g.procs.peek();
            Card c = g.epicCards[p.idx];
            if (Epic.multi(c)) { bad++; System.out.println(run[0] + ": a multi-section card may be stopped: " + c); }
            if (NationalRules.counters(g, d.side, p.seat) <= 0) { bad++; System.out.println(run[0] + ": asked with no counter at " + p.seat); }
            if (g.guUsed) { bad++; System.out.println(run[0] + ": a second counter in one turn"); }
            if (g.option(Epic.GU_FIRST)) {   // GU_FIRST (Mark, Epic Medellín [t2.2.85]): asked before any unit of the turn is ordered
              if (p.idx != p.then) ahead++;
              for (Piece u : g.pieces) if (u.side == g.active && u.ordered && !u.gone) { bad++; System.out.println(run[0] + " seed " + seed + ": guerrilla asked after " + u + " was ordered"); break; }
            }
          }
          if (d.msg != null && d.msg.key.equals("prompt.mcgSubScout")) subScouts++;
          if (d.msg != null && d.msg.key.equals("prompt.marchMove") && g.stopped(g.epicCards[g.marchIdx])) {   // GU_ORDERS_ONLY (Mark, 17 Dec 2026)
            if (g.option(Epic.GU_ORDERS_ONLY)) { bad++; System.out.println(run[0] + ": March Moves offered for a stopped card " + g.epicCards[g.marchIdx]); }
            else oldMarch++;
          }
          if (g.epicCards != null && g.epicIdx >= 0 && g.epicIdx < g.epicCards.length && g.stopped(g.epicCards[g.epicIdx]) && g.epicCards[g.epicIdx].threeStars()) starStops.add(seed + ":" + g.turn);
          try { RandomPlayer.step(g, r); } catch (RuntimeException e) { bad++; System.out.println(run[0] + " seed " + seed + " step " + i + ": " + e + " at " + d); e.printStackTrace(System.out); break; }
        }
        for (String l : g.log()) { if (l.contains("plays a Guerrilla counter") && l.contains("orders nothing")) stopped++; if (l.contains("takes a Guerrilla counter")) gains++; }
        if (old || seed % 3 == 0) continue;   // (its options were changed after the start, which a replay does not see)
        Game copy = Game.replay(g.scenario, g.encodedHistory());
        if (!copy.log().equals(g.log())) { bad++; System.out.println(run[0] + ": replay differs, seed " + seed); }
      }
      System.out.println(run[0] + ": stop questions " + asked + " (second card asked ahead " + ahead + "), stops " + stopped + ", Scout gains " + gains + ", three-star cards stopped " + starStops.size() + ", older games' March Moves on a stopped card " + oldMarch + (run[0].contains("two boards") ? ", sub-commander Scout choices " + subScouts : ""));
      if (asked == 0 || ahead == 0) bad++;
    }
    System.out.println("EPIC guerrilla: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccnue.engine.*;
import ccnue.results.CcnResults;
import ccue.results.RollInfo;
import ccue.results.Summariser;
import java.util.*;

/**
 * Results soak (cc-ue-core results handover, item 4): random-play games over many scenarios, each summarised by the
 * core summariser through CcnResults. Checks that the replayed winner equals the live one, that the luck over all dice
 * is within chance, that no roll title is unmapped, and that each roll's hits agree with the hits the engine counted.
 * Usage: java -cp build/mod:... ResultsSoak [gamesPerScenario] [stepCap] [filter]
 */
public class ResultsSoak {
  public static void main(String[] a) throws Exception {
    int per = a.length > 0 ? Integer.parseInt(a[0]) : 2, cap = a.length > 1 ? Integer.parseInt(a[1]) : 4000;
    String filter = a.length > 2 ? a[2] : "";
    CcnResults hooks = new CcnResults();
    int games = 0, finished = 0, winnerOk = 0, winnerBad = 0, failed = 0;
    long dice = 0, hits = 0; double expected = 0;
    Map<String, double[]> byPurpose = new TreeMap<>();   // dice, hits, expected
    Set<String> unmapped = new TreeSet<>(), titles = new TreeSet<>(), reasons = new TreeSet<>();
    Map<String, Integer> mismatch = new TreeMap<>();
    int leaderChecks = 0, leadersHit = 0;
    long seed = 1;
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text);
      if (!filter.isEmpty() && !sc.code.matches(filter)) continue;
      for (int k = 0; k < per; k++, seed++) {
        games++;
        try {
          Game g = new Game(sc, new Random(seed));
          Set<String> opts = new HashSet<>();
          g.start(opts);
          Random r = new Random(seed * 7919);
          for (int i = 0; i < cap && g.phase() != Game.Phase.OVER; i++) {
            Action x = RandomPlayer.choose(g, r); if (x == null) break;
            try { g.apply(x); } catch (RuntimeException e) { /* a rejected random move: choose again */ }
          }
          String ref = null; for (Map.Entry<String, String> e : CcnResults.scenarioKeys().entrySet()) if (e.getValue().equals(text)) ref = e.getKey();
          Map<String, Object> s = Summariser.summarise(hooks, ref, g.encodedHistory(), null, "soak-" + seed, Collections.emptyMap());
          @SuppressWarnings("unchecked") Map<String, Object> res = (Map<String, Object>) s.get("result");
          if (g.phase() == Game.Phase.OVER) {
            finished++;
            if (String.valueOf(g.winner()).equals(String.valueOf(res.get("winner")))) winnerOk++; else { winnerBad++; System.out.println("WINNER MISMATCH " + sc.code + " seed " + seed + ": live " + g.winner() + " summary " + res.get("winner")); }
            reasons.add(String.valueOf(res.get("reason")));
          }
          @SuppressWarnings("unchecked") Map<String, Map<String, Object>> d = (Map<String, Map<String, Object>>) s.get("dice");
          for (Map<String, Object> sd : d.values()) {
            @SuppressWarnings("unchecked") List<String> u = (List<String>) sd.get("unmappedTitles"); if (u != null) unmapped.addAll(u);
            @SuppressWarnings("unchecked") Map<String, Object> lc = (Map<String, Object>) sd.get("leaderChecks");
            leaderChecks += (Integer) lc.get("rolled"); leadersHit += (Integer) lc.get("leadersHit");
          }
          // every roll: tally by purpose, and compare its hits with the engine's own count ("res.hitsFlags" / "res.retireHits")
          for (int i = 0; i < g.rolls.size(); i++) {
            Combat.Roll cr = g.rolls.get(i); RollInfo ri = hooks.roll(g, i);
            titles.add(cr.title.key);
            if (ri.hits < 0 || "leader-check".equals(ri.purpose)) continue;
            double e = ri.expectedHits(hooks.die());
            dice += ri.faces.size(); hits += ri.hits; expected += e;
            double[] p = byPurpose.computeIfAbsent(ri.purpose, z -> new double[3]); p[0] += ri.faces.size(); p[1] += ri.hits; p[2] += e;
            if (cr.result != null && (cr.result.key.equals("res.hitsFlags") || cr.result.key.equals("res.retireHits"))) {
              int counted = (Integer) cr.result.args[0];
              if (counted != ri.hits) mismatch.merge(cr.title.key + (counted == ri.hits - 1 ? " (one fewer: Cuirassiers?)" : " (other)"), 1, Integer::sum);
              if (cr.result.key.equals("res.hitsFlags") && (Integer) cr.result.args[1] != ri.flags) mismatch.merge(cr.title.key + " flags", 1, Integer::sum);
            }
          }
        } catch (Exception | Error e) {
          failed++; System.out.println("FAILED " + sc.code + " seed " + seed + ": " + e); e.printStackTrace(System.out);
        }
      }
    }
    double sd = Math.sqrt(dice * 0.18);   // rough: per-die variance of a hit is at most p(1-p) with p up to 1/2
    System.out.printf("games %d, finished %d, winner equal %d, winner different %d, failed %d%n", games, finished, winnerOk, winnerBad, failed);
    System.out.printf("hit dice %d: hits %d, expected %.1f, luck %+.1f = %+.2f per 100 dice (one sd about %.2f per 100)%n", dice, hits, expected, hits - expected, 100.0 * (hits - expected) / Math.max(1, dice), 100.0 * sd / Math.max(1, dice));
    for (Map.Entry<String, double[]> e : byPurpose.entrySet()) System.out.printf("  %-13s dice %7.0f hits %7.0f expected %9.1f luck %+.2f per 100%n", e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2], 100.0 * (e.getValue()[1] - e.getValue()[2]) / Math.max(1, e.getValue()[0]));
    System.out.println("leader checks " + leaderChecks + ", leaders hit " + leadersHit);
    System.out.println("roll titles seen " + titles);
    System.out.println("end reasons " + reasons);
    System.out.println("unmappedTitles " + unmapped);
    System.out.println("hits differing from the engine's count " + mismatch);
  }
}

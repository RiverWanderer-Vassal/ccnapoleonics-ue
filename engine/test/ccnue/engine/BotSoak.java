// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * Bot against bot: whole games of one scenario with the given options, Standard (HeuristicBot) or Stronger
 * (LookaheadBot) on each side, every game replayed. Reports results by side, game length, stalls (a bot whose choice
 * the engine refuses 200 times running) and how often each Community rule and Leader of Honor action came up in the log.
 *   java -cp <classes> ccnue.engine.BotSoak GX01 games=20 opts=DECK:GMT90,IT6,NAP_UNWELL top=S bottom=L seed=1
 */
public class BotSoak {
  static final String[][] EVENTS = {
    { "La Garde Recule", "garde" }, { "play Vive", "vive" }, { "Last Reserve", "lastReserve" }, { "Night falls", "night" },
    { "battle is a draw", "draw" }, { "arrives on the battlefield", "honorEntry" }, { "flips his card for a free", "iflFlip" },
    { "Paper Strength marker (+1", "paperMarker" }, { "takes the Paper Strength marker:", "paperBlock" }, { "Coup de Main", "coup" },
    { "Signature Action", "signature" }, { "The Emperor", "emperor" }, { "Breakthrough Victory", "breakthroughWin" },
    { "Dispatch", "dispatch" }, { "Battlefield Council", "council" }, { "ignores", "flagsIgnored" }, { "supported by the Guard Lancers", "guardLancers" }, { "the Guard Lancers' support is spent", "guardLancersSpent" },
  };
  public static void main(String[] a) {
    String code = a[0]; int games = 10; long seed = 1; String top = "S", bottom = "S";
    Set<String> opts = new HashSet<>(Collections.singletonList("DECK:GMT90"));
    for (int i = 1; i < a.length; i++) {
      String[] kv = a[i].split("=", 2);
      switch (kv[0]) {
        case "games": games = Integer.parseInt(kv[1]); break;
        case "seed": seed = Long.parseLong(kv[1]); break;
        case "opts": opts.clear(); opts.addAll(Arrays.asList(kv[1].split(","))); break;
        case "top": top = kv[1]; break;
        case "bottom": bottom = kv[1]; break;
      }
    }
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) text = t;
    if (text == null) { System.out.println(code + ": not in the library"); System.exit(1); }
    Map<String, Integer> wins = new TreeMap<>(), ev = new TreeMap<>(), ends = new TreeMap<>();
    int over = 0, stalls = 0, rep = 0, turns = 0, errors = 0; long t0 = System.currentTimeMillis();
    List<String> banners = new ArrayList<>();
    for (int s = 0; s < games; s++) {
      Scenario sc = Scenario.parse(text);
      Game g = new Game(sc, new Random(seed + s)); g.start(opts);
      Random r = new Random((seed + s) * 7919);
      Object[] bots = new Object[2];
      for (Side sd : Side.values()) { String k = sd == Side.TOP ? top : bottom; bots[sd.ordinal()] = k.equals("L") ? new LookaheadBot() : new HeuristicBot(); }
      boolean stalled = false;
      try {
        int rej = 0;
        for (int i = 0; i < 40000 && g.phase() != Game.Phase.OVER; i++) {
          Decision d = g.decision();
          Side who = d.side == null ? g.active() : d.side;
          Object b = bots[who.ordinal()];
          Action x = b instanceof LookaheadBot ? ((LookaheadBot) b).choose(g, r) : ((HeuristicBot) b).choose(g, r);
          if (x == null) { RandomPlayer.step(g, r); rej = 0; continue; }
          try { g.apply(x); rej = 0; } catch (RuntimeException e) { if (++rej > 200) { stalled = true; break; } RandomPlayer.step(g, r); }
        }
      } catch (RuntimeException e) { errors++; System.out.println(code + " game " + s + ": " + e); e.printStackTrace(System.out); continue; }
      if (stalled) stalls++;
      if (g.phase() == Game.Phase.OVER) {
        over++;
        String w = g.winner() == null ? "draw" : g.scenario.sideName.getOrDefault(g.winner(), g.winner().name());
        wins.merge(w, 1, Integer::sum); ends.merge(String.valueOf(g.endReason()), 1, Integer::sum);
        banners.add(g.banners(Side.TOP) + "-" + g.banners(Side.BOTTOM));
      }
      turns += g.turn();
      if (!Game.replay(sc, g.encodedHistory()).log().equals(g.log())) rep++;
      for (String l : g.log()) for (String[] e : EVENTS) if (l.contains(e[0])) ev.merge(e[1], 1, Integer::sum);
    }
    System.out.printf("%s %s | %s(TOP) v %s(BOTTOM) | games %d over %d stalls %d errors %d replay-diffs %d | avg half-turns %.1f | %.0f s%n",
        code, opts, top, bottom, games, over, stalls, errors, rep, games == 0 ? 0.0 : (double) turns / games, (System.currentTimeMillis() - t0) / 1000.0);
    System.out.println("  results " + wins + " ends " + ends);
    System.out.println("  final banners (TOP-BOTTOM) " + banners);
    System.out.println("  events " + ev);
  }
}

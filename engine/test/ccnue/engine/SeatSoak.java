// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * Seat bots against seat bots ({@link SeatBots}): whole 6- or 8-player games of one scenario, a bot for each commander.
 * Reports results, stalls, errors, replay differences, and (with check=1) whether each game plays out the same with one
 * thread as with several. Also counts the decisions each seat made, stale proposals and Dispatches.
 *   java -cp <classes> ccnue.engine.SeatSoak EPIC21 games=10 players=8 opts=DECK:GMT90,DISPATCHES threads=4 check=1
 */
public class SeatSoak {
  public static void main(String[] a) {
    String code = a[0]; int games = 10, players = 6, threads = 4; long seed = 1; boolean check = false;
    Set<String> opts = new LinkedHashSet<>(Arrays.asList("DECK:GMT90", Dispatches.OPT));
    for (int i = 1; i < a.length; i++) {
      String[] kv = a[i].split("=", 2);
      switch (kv[0]) {
        case "games": games = Integer.parseInt(kv[1]); break;
        case "players": players = Integer.parseInt(kv[1]); break;
        case "threads": threads = Integer.parseInt(kv[1]); break;
        case "seed": seed = Long.parseLong(kv[1]); break;
        case "check": check = kv[1].equals("1"); break;
        case "opts": opts.clear(); if (!kv[1].isEmpty()) opts.addAll(Arrays.asList(kv[1].split(","))); break;
      }
    }
    opts.add("PLAYERS:" + players);
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) text = t;
    if (text == null) { System.out.println(code + ": not in the library"); System.exit(1); }
    Map<String, Integer> wins = new TreeMap<>(), ev = new TreeMap<>();
    int over = 0, stalls = 0, errors = 0, rep = 0, threadDiffs = 0, turns = 0; long t0 = System.currentTimeMillis(), steps = 0;
    List<String> banners = new ArrayList<>();
    SeatBots.Stats total = null; Map<String, Integer> bySeat = new TreeMap<>(); int[] sum = new int[9]; Map<String, Integer> cards = new TreeMap<>();
    for (int s = 0; s < games; s++) {
      Game g;
      try (SeatBots bots = new SeatBots(seed + s, threads)) {
        g = play(text, opts, seed + s, bots);
        SeatBots.Stats st = bots.stats;
        st.bySeat.forEach((k, v) -> bySeat.merge(k, v, Integer::sum)); st.dspCards.forEach((k, v) -> cards.merge(k, v, Integer::sum));
        int[] x = { st.proposals, st.stale, st.rounds, st.dspPrepared, st.dspRead, st.councils, st.tacBySeat, st.assigns, st.refused };
        for (int i = 0; i < x.length; i++) sum[i] += x[i];
      } catch (RuntimeException e) { errors++; System.out.println(code + " game " + s + ": " + e); e.printStackTrace(System.out); continue; }
      steps += g.historySize();
      if (g.phase() != Game.Phase.OVER) stalls++;
      else {
        over++;
        String w = g.winner() == null ? "draw" : g.scenario.sideName.getOrDefault(g.winner(), g.winner().name());
        wins.merge(w, 1, Integer::sum);
        banners.add(g.banners(Side.TOP) + "-" + g.banners(Side.BOTTOM));
      }
      turns += g.turn();
      if (!Game.replay(Scenario.parse(text), g.encodedHistory()).log().equals(g.log())) rep++;
      if (check) try (SeatBots one = new SeatBots(seed + s, 1)) { if (!play(text, opts, seed + s, one).log().equals(g.log())) threadDiffs++; }
      for (String l : g.log()) for (String[] e : BotSoak.EVENTS) if (l.contains(e[0])) ev.merge(e[1], 1, Integer::sum);
      System.out.flush();
    }
    System.out.printf("%s %s | threads %d | games %d over %d stalls %d errors %d replay-diffs %d%s | avg half-turns %.1f, actions %d | %.0f s%n",
        code, opts, threads, games, over, stalls, errors, rep, check ? " thread-diffs " + threadDiffs : "", games == 0 ? 0.0 : (double) turns / games, steps, (System.currentTimeMillis() - t0) / 1000.0);
    System.out.println("  results " + wins + "  final banners (TOP-BOTTOM) " + banners);
    System.out.println("  decisions by seat " + bySeat);
    System.out.printf("  together: rounds %d, proposals %d, stale %d | hand-outs %d | Tactician cards by their seat %d | refused %d%n", sum[2], sum[0], sum[1], sum[7], sum[6], sum[8]);
    System.out.printf("  Dispatches: prepared %d, received %d, Councils sent %d | cards %s%n", sum[3], sum[4], sum[5], cards);
    System.out.println("  events " + ev);
  }

  static Game play(String text, Set<String> opts, long seed, SeatBots bots) {
    Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(opts);
    for (int i = 0; i < 60000 && g.phase() != Game.Phase.OVER; i++) bots.step(g);
    return g;
  }
}

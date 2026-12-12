// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * The computer opponent in two-player Community Grand Battles (GbPlan with HeuristicBot; Mark, 11 Nov 2026). Every
 * Grand Battle scenario, McGilchrist's two boards and GG's three sections, both editions (2nd, and 1st: option GB1):
 * <ul>
 * <li>bot against bot, and bot against random play on each side: every game must end within the step limit, every
 *     action the bot gives must be accepted (a refusal is a rule breach), and the game must replay identically;</li>
 * <li>the bot's random fallbacks are counted by decision;</li>
 * <li>the bot's score against random play, and against the same bot without the turn plan (yardstick).</li>
 * </ul>
 * Run: java -cp &lt;classes&gt; ccnue.engine.GbBotTest [games per scenario, format, edition and side; default 2]
 *      [--vs random|noplan|bot|all] [--scen GB01,...] [--fmt MCG,GG] [--ed 1|2|both] (ALL OK).
 */
public final class GbBotTest {
  interface P { Action choose(Game g, Random r); String reason(); }
  static P heuristic(boolean plan) { HeuristicBot b = plan ? new HeuristicBot() : new HeuristicBot().noPlan(); return new P() { public Action choose(Game g, Random r) { return b.choose(g, r); } public String reason() { return b.reason(); } }; }
  static P random() { return new P() { public Action choose(Game g, Random r) { return RandomPlayer.choose(g, r); } public String reason() { return "random"; } }; }

  public static void main(String[] a) {
    int n = 2; String vs = "all";
    String[] codes = { "GB01", "GB02", "GX01", "GX02" }, formats = { "MCG", "GG" }, editions = { "", "GB1" };
    for (int i = 0; i < a.length; i++) {
      if (a[i].equals("--vs")) vs = a[++i];
      else if (a[i].equals("--scen")) codes = a[++i].split(",");
      else if (a[i].equals("--fmt")) formats = a[++i].split(",");
      else if (a[i].equals("--ed")) editions = a[++i].equals("2") ? new String[] { "" } : a[i].equals("1") ? new String[] { "GB1" } : editions;
      else n = Integer.parseInt(a[i]);
    }
    List<String> opps = vs.equals("all") ? Arrays.asList("bot", "random", "noplan") : Collections.singletonList(vs);
    int problems = 0;
    for (String opp : opps) {
      int games = 0, wins = 0, losses = 0, draws = 0, stuck = 0, refused = 0, differ = 0, cannot = 0; long choices = 0, fallbacks = 0;
      Map<String, Integer> fb = new TreeMap<>(); List<Integer> turns = new ArrayList<>(); long t0 = System.currentTimeMillis();
      Map<String, int[]> byFmt = new TreeMap<>();
      for (String code : codes) {
        String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) text = t;
        for (String fmt : formats) for (String ed : editions) for (Side botSide : Side.values()) for (int i = 0; i < n; i++) {
          long seed = 7000L * (i + 1) + code.hashCode() + fmt.hashCode() * 31L + ed.hashCode();
          Set<String> opts = new LinkedHashSet<>(Arrays.asList("PLAYERS:2", "GBP:" + fmt)); if (!ed.isEmpty()) opts.add(ed);
          Game g;
          try { g = new Game(Scenario.parse(text), new Random(seed)); g.start(opts); }
          catch (RuntimeException e) { cannot++; System.out.println("  CANNOT START " + code + " " + opts + ": " + e); continue; }
          P bot = heuristic(true), other = opp.equals("random") ? random() : heuristic(!opp.equals("noplan"));
          Random rb = new Random(seed * 7919 + 13), ro = new Random(seed * 104729 + 3);
          int steps = 0, rej = 0;
          while (g.phase() != Game.Phase.OVER && steps < 40000) {
            Decision d = g.decision(); boolean mine = d.side == botSide;
            boolean botty = mine || !opp.equals("random");   // every bot's action counts, either side
            P who = mine ? bot : other;
            Action act = who.choose(g, mine ? rb : ro);
            if (botty) { choices++; if (who.reason().isEmpty()) { fallbacks++; fb.merge(d.kind + (d.msg == null ? "" : " " + d.msg.key), 1, Integer::sum); } }
            try { g.apply(act); steps++; rej = 0; }
            catch (RuntimeException e) {
              if (botty) { refused++; System.out.println("  REFUSED " + code + " " + opts + " seed " + seed + " " + act.core() + " at " + d + ": " + e.getMessage()); }
              if (++rej > 50) break;
            }
          }
          games++; turns.add(g.turn() / 2);
          int[] f = byFmt.computeIfAbsent(fmt + (ed.isEmpty() ? " 2nd" : " 1st"), k -> new int[2]); f[1]++;
          if (g.phase() != Game.Phase.OVER) { stuck++; System.out.println("  STUCK " + code + " " + opts + " seed " + seed + " at step " + steps + ": " + g.decision()); continue; }
          if (g.winner() == null) draws++; else if (g.winner() == botSide) { wins++; f[0]++; } else losses++;
          if (!Game.replay(g.scenario, g.encodedHistory()).log().equals(g.log())) { differ++; System.out.println("  REPLAY DIFFERS " + code + " " + opts + " seed " + seed); }
        }
      }
      Collections.sort(turns);
      double sc = games == 0 ? 0 : (wins + 0.5 * draws) / games; double[] ci = ccue.ai.Match.Tally.wilson(sc, games);
      System.out.printf(Locale.ROOT, "GbBotTest vs %s: %d games, bot won %d, lost %d, no winner %d (score %.0f%%, 95%% interval %.0f-%.0f%%); by format %s; stuck %d, refused %d, replay differences %d, cannot start %d; fallbacks %d of %d choices %s; turns per side median %d (%.0f s)%n",
        opp, games, wins, losses, draws, 100 * sc, 100 * ci[0], 100 * ci[1], fmtWins(byFmt), stuck, refused, differ, cannot, fallbacks, choices, fb, turns.isEmpty() ? 0 : turns.get(turns.size() / 2), (System.currentTimeMillis() - t0) / 1000.0);
      problems += stuck + refused + differ + cannot;
      if (opp.equals("random") && ci[0] <= 0.5) { problems++; System.out.println("  the bot does not clearly beat random play"); }
    }
    System.out.println(problems == 0 ? "ALL OK" : "FAILED (" + problems + ")");
    if (problems > 0) System.exit(1);
  }
  static String fmtWins(Map<String, int[]> m) { StringBuilder b = new StringBuilder(); for (Map.Entry<String, int[]> e : m.entrySet()) b.append(b.length() == 0 ? "" : ", ").append(e.getKey()).append(' ').append(e.getValue()[0]).append('/').append(e.getValue()[1]); return b.toString(); }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.results;

import ccnue.engine.*;
import ccue.results.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Headless games for testing and balance work (the run-kit). Plays complete games of a scenario with a policy for each
 * side, saves each game as a plain state line (<out>/<code>-<seed>.game, readable by ccue.results.Summarise and by
 * Game.replay), and writes one results summary per game plus a CSV.
 *
 *   java -cp <classes> ccnue.results.Play <scenario code> [--games N] [--seed S] [--opts DECK:GMT90,PLAYERS:2]
 *        [--policy <class>] [--steps MAX] [--out DIR]
 *
 * The default policy is RandomPlayer (a uniformly random legal action). A policy is any class with a public no-argument
 * constructor implementing Play.Policy; write your own to play sensibly (balance figures from random play only show
 * whether the rules run, not which side is stronger).
 */
public final class Play {
  /** Chooses the next action for whoever must act now. */
  public interface Policy { Action choose(Game g, Random r); }

  /** RandomPlayer as a policy. */
  public static final class RandomPolicy implements Policy {
    public Action choose(Game g, Random r) { return RandomPlayer.choose(g, r); }
  }

  public static void main(String[] args) throws Exception {
    if (args.length < 1) { System.err.println("usage: Play <scenario code> [--games N] [--seed S] [--opts A,B] [--policy class] [--steps MAX] [--out DIR]"); System.exit(2); }
    String code = args[0]; int games = 10; long seed = 1; int maxSteps = 20000;
    Set<String> opts = new LinkedHashSet<>(); Path out = Paths.get("play-out"); Policy policy = new RandomPolicy();
    for (int i = 1; i < args.length; i++) {
      switch (args[i]) {
        case "--games": games = Integer.parseInt(args[++i]); break;
        case "--seed": seed = Long.parseLong(args[++i]); break;
        case "--opts": for (String o : args[++i].split(",")) if (!o.isBlank()) opts.add(o.trim()); break;
        case "--policy": policy = (Policy) Class.forName(args[++i]).getDeclaredConstructor().newInstance(); break;
        case "--steps": maxSteps = Integer.parseInt(args[++i]); break;
        case "--out": out = Paths.get(args[++i]); break;
        default: throw new IllegalArgumentException("unknown argument " + args[i]);
      }
    }
    String text = CcnResults.scenarioText(code);
    Files.createDirectories(out.resolve("json"));
    StringBuilder csv = new StringBuilder(String.join(",", Summarise.CSV)).append('\n');
    int finished = 0, stuck = 0, replayMismatch = 0;
    Map<String, Integer> wins = new TreeMap<>();
    for (int i = 0; i < games; i++) {
      long s = seed + i;
      Game g = new Game(Scenario.parse(text), new Random(s));
      g.start(opts);
      Random r = new Random(s * 7919 + 13);
      int steps = 0, rejects = 0;
      while (g.phase() != Game.Phase.OVER && steps < maxSteps) {
        Action a = policy.choose(g, r);
        try { g.apply(a); steps++; rejects = 0; }
        catch (RuntimeException e) { if (++rejects > 200) break; }
      }
      if (g.phase() == Game.Phase.OVER) finished++; else stuck++;
      List<String> h = g.encodedHistory();
      String ref = null;   // the module's own key: "name — date", or "name — date (CODE)" for a second format (GB01 Austerlitz)
      for (Map.Entry<String, String> e : CcnResults.scenarioKeys().entrySet()) if (e.getValue().equals(text)) ref = e.getKey();
      Path file = out.resolve(code + "-" + s + ".game");
      Files.write(file, ("CCN6S\t" + ref + "\t" + String.join("\u0001", h)).getBytes(StandardCharsets.UTF_8));
      // replay check: the saved history must rebuild the same result
      Game re = Game.replay(Scenario.parse(text), h);
      if (re.phase() != g.phase() || !Objects.equals(re.winner(), g.winner())) replayMismatch++;
      CcnResults hooks = new CcnResults();
      GameLog log = GameLog.read(file, hooks.stateTag(), hooks.actionTag());
      Map<String, Object> sum = Summariser.summarise(hooks, log.scenarioRef, log.history, null, log.hashId(hooks.module()), Map.of());
      Files.write(out.resolve("json").resolve(code + "-" + s + ".json"), Json.write(sum).getBytes(StandardCharsets.UTF_8));
      csv.append(Summarise.row(file, sum, 0)).append('\n');
      wins.merge(g.winner() == null ? "none" : g.sideName(g.winner()), 1, Integer::sum);
    }
    Files.write(out.resolve(code + ".csv"), csv.toString().getBytes(StandardCharsets.UTF_8));
    System.out.printf("%s: %d games, %d finished, %d stopped (step limit or stuck), %d replay mismatches; wins %s; output in %s%n",
      code, games, finished, stuck, replayMismatch, wins, out);
    if (replayMismatch > 0) System.exit(1);
  }
}

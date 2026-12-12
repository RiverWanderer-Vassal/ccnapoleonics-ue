// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.results;

import ccnue.engine.*;
import ccue.engine.Side;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * A combined test of several bot ideas at once (bot thread, Mark 13 Nov 2026: "each idea individually may fail, but in
 * combination you may find success"). Every game gives the first-level bot one of the 2^k on/off mixes of the ideas, spread
 * evenly over scenarios, sides and seeds; the opponent is the bot with all of them off (the bot on main). Each game counts
 * towards every idea, so a main effect is judged on half of all the games against the other half, and pairs that only work
 * together show up as interactions. Writes one CSV line per game; tools/ai/factorial.py reads it.
 *
 *   java -cp <classes> ccnue.results.Factorial [seeds per scenario and side, default 32] [--scen core] [--threads 2] [--out file.csv]
 *
 * Ideas: A threatMap, B withdraw, C artyRule, D cavRank, E realMoves with staging, F waves, G squareCalc, H pace.
 * --vary FGH sets the ideas varied (default ABCDE); --fixed ABCD switches ideas on in every game; --opp lookahead plays
 * against the Stronger level (LookaheadBot) instead of the plain first level; --seeds N shifts the seeds.
 */
public final class Factorial {
  static final String[] ALL = { "A threatMap", "B withdraw", "C artyRule", "D cavRank", "E realMoves+staging", "F waves", "G squareCalc", "H pace", "I scoreAhead", "J scoreFlags", "K paceNeed", "L humanTarget" };
  static String[] IDEAS = { "A threatMap", "B withdraw", "C artyRule", "D cavRank", "E realMoves+staging" };
  static String fixed = ""; static long seedBase = 0; static String oppName = "main", meName = "first";

  /** The letters on in this game: the fixed ones plus the varied ideas whose bit is set. */
  /** A position-score model file (ccue.ai.Fit.Model format) for --me lookahead-model:<file>. */
  static ccue.ai.Fit.Model model(String f) {
    try { return ccue.ai.Fit.Model.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(f)), java.nio.charset.StandardCharsets.UTF_8)); }
    catch (java.io.IOException e) { throw new IllegalStateException(e); }
  }
  /** --plan-top / --plan-bottom: battle plan files (ccnue.engine.BattlePlan) for --me lookahead-plan[-x<k>]. */
  static String planTop, planBottom;
  static ccnue.engine.BattlePlan plan(Side s) {
    String f = s == Side.TOP ? planTop : planBottom; if (f == null) return null;
    try { return ccnue.engine.BattlePlan.parse(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(f)), java.nio.charset.StandardCharsets.UTF_8)); }
    catch (java.io.IOException e) { throw new IllegalStateException(e); }
  }
  static String letters(int cfg) { StringBuilder k = new StringBuilder(fixed); for (int i = 0; i < IDEAS.length; i++) if ((cfg >> i & 1) != 0) k.append(IDEAS[i].charAt(0)); return k.toString(); }
  static HeuristicBot bot(String k) {
    HeuristicBot b = new HeuristicBot();
    b.threatMap = k.contains("A"); b.withdraw = k.contains("B"); b.artyRule = k.contains("C"); b.cavRank = k.contains("D");
    b.realMoves = b.staging = k.contains("E"); b.waves = k.contains("F"); b.squareCalc = k.contains("G"); b.pace = k.contains("H"); b.paceNeed = k.contains("K"); b.humanTarget = k.contains("L");
    return b;
  }

  public static void main(String[] a) throws Exception {
    int n = 32, threads = 2; String scen = "core", out = "factorial.csv";
    for (int i = 0; i < a.length; i++) {
      if (a[i].equals("--scen")) scen = a[++i]; else if (a[i].equals("--threads")) threads = Integer.parseInt(a[++i]);
      else if (a[i].equals("--out")) out = a[++i];
      else if (a[i].equals("--fixed")) fixed = a[++i];
      else if (a[i].equals("--seeds")) seedBase = Long.parseLong(a[++i]);
      else if (a[i].equals("--opp")) oppName = a[++i];
      else if (a[i].equals("--me")) meName = a[++i];
      else if (a[i].equals("--plan-top")) planTop = a[++i];
      else if (a[i].equals("--plan-bottom")) planBottom = a[++i];   // first (the first level with the mix) or lookahead-std (the Stronger level built on the Standard)   // main (the plain first level) or lookahead (the Stronger level)
      else if (a[i].equals("--vary")) { List<String> v = new ArrayList<>(); for (char c : a[++i].toCharArray()) for (String x : ALL) if (x.charAt(0) == c) v.add(x); IDEAS = v.toArray(new String[0]); }
      else n = Integer.parseInt(a[i]);
    }
    int configs = 1 << IDEAS.length;
    List<Callable<String>> jobs = new ArrayList<>(); int si = 0;
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text);
      if (!scen.equals("core") ? !Arrays.asList(scen.split(",")).contains(sc.code) : !"Base Game".equals(sc.collection)) continue;
      final int scIndex = si++;
      for (int i = 0; i < n; i++) for (Side botSide : Side.values()) {
        final int seedIdx = i; final Side side = botSide;
        // a balanced spread: over each scenario's seeds every mix comes up equally, offset by scenario and side
        final int cfg = (seedIdx + 7 * scIndex + (side == Side.TOP ? 0 : configs / 2 + 3)) % configs;
        jobs.add(() -> play(text, sc.code, side, seedIdx, cfg));
      }
    }
    ExecutorService ex = Executors.newFixedThreadPool(threads); long t0 = System.currentTimeMillis();
    try (PrintWriter w = new PrintWriter(new FileWriter(out))) {
      StringBuilder hd = new StringBuilder("scenario,side,seed,cfg"); for (String x : IDEAS) hd.append(",").append(x.charAt(0)); w.println(hd + ",score,turns,status,fallbacks,rejects");
      int done = 0;
      // each game written as it finishes, so a run that is stopped keeps what it has played
      CompletionService<String> cs = new ExecutorCompletionService<>(ex); for (Callable<String> j : jobs) cs.submit(j);
      for (int k = 0; k < jobs.size(); k++) { w.println(cs.take().get()); w.flush(); if (++done % 50 == 0) System.out.printf("%d/%d games (%.0f s)%n", done, jobs.size(), (System.currentTimeMillis() - t0) / 1000.0); }
    }
    ex.shutdown();
    System.out.printf("Factorial: %d games written to %s (%.0f s)%n", jobs.size(), out, (System.currentTimeMillis() - t0) / 1000.0);
  }

  static String play(String text, String code, Side botSide, int i, int cfg) {
    long seed = 1000L * (i + 1) + 7 + seedBase;   // --seeds N: fresh seeds for a confirmation run
    StringBuilder bb = new StringBuilder(); for (int k = 0; k < IDEAS.length; k++) bb.append(k == 0 ? "" : ",").append(cfg >> k & 1); String bits = bb.toString();
    String head = code + "," + botSide + "," + seed + "," + cfg + (bits.isEmpty() ? "" : "," + bits) + ",";
    try {
      Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(new LinkedHashSet<>());
      Random r = new Random(seed * 7919 + 13), ro = new Random(seed * 104729 + 3);
      HeuristicBot me = bot(letters(cfg)); LookaheadBot meL = meName.equals("lookahead-std") ? new LookaheadBot().onStandard() : meName.equals("lookahead") ? new LookaheadBot() : meName.equals("lookahead-react") ? noLast(new LookaheadBot()) : meName.startsWith("lookahead-caution:") ? caution(meName.substring(18)) : meName.equals("lookahead-aa") ? new LookaheadBot().before1116() : meName.equals("lookahead-react2") ? noLast(new LookaheadBot()).noRetireOnDice() : meName.startsWith("lookahead-x") ? LookaheadBot.deeper(Integer.parseInt(meName.substring(11))) : meName.startsWith("lookahead-see-x") ? LookaheadBot.allSeeing(Integer.parseInt(meName.substring(15)), false) : meName.startsWith("lookahead-full-x") ? LookaheadBot.allSeeing(Integer.parseInt(meName.substring(16)), true) : meName.startsWith("lookahead-plan") ? (meName.startsWith("lookahead-plan-x") ? LookaheadBot.deeper(Integer.parseInt(meName.substring(16))) : new LookaheadBot()).withPlan(plan(botSide)) : meName.startsWith("lookahead-model:") ? new LookaheadBot(0, model(meName.substring(16))) : null;
      if (meL != null) { String k = letters(cfg); meL.scoreAhead = k.contains("I"); meL.scoreFlags = k.contains("J"); } HeuristicBot oppH = oppName.startsWith("lookahead") ? null : oppName.equals("standard") ? HeuristicBot.standard() : new HeuristicBot(); LookaheadBot oppL = oppH != null ? null : oppName.equals("lookahead-before") ? new LookaheadBot().before1116() : oppName.startsWith("lookahead-x") ? LookaheadBot.deeper(Integer.parseInt(oppName.substring(11))) : new LookaheadBot();
      int steps = 0, rejects = 0, rejectsAll = 0, fallbacks = 0;
      while (g.phase() != Game.Phase.OVER && steps < 30000) {
        Decision dec = g.decision(); boolean mine = dec.side == botSide;
        Action act = mine ? (meL != null ? meL.choose(g, r) : me.choose(g, r)) : oppH != null ? oppH.choose(g, ro) : oppL.choose(g, ro);
        if (mine && (meL != null ? meL.reason() : me.reason()).isEmpty()) fallbacks++;   // a random fallback (the bot found no answer or threw)
        try { g.apply(act); steps++; rejects = 0; } catch (RuntimeException e) { rejectsAll++; if (++rejects > 200) break; }
      }
      String tail = "," + fallbacks + "," + rejectsAll;
      if (g.phase() != Game.Phase.OVER) return head + ",," + "stuck" + tail;
      double score = g.winner() == null ? 0.5 : g.winner() == botSide ? 1 : 0;
      return head + score + "," + g.turn() / 2 + ",ok" + tail;
    } catch (RuntimeException e) { return head + ",,failed " + e.getClass().getSimpleName(); }
  }
  static LookaheadBot noLast(LookaheadBot b) { b.lastBanner = false; return b; }
  /** lookahead-caution:<threat>,<chance>: the current Stronger level with its own caution dial (weight tuning). */
  static LookaheadBot caution(String a) { String[] f = a.split(","); return new LookaheadBot().withCaution(Double.parseDouble(f[0]), Double.parseDouble(f[1])); }
}

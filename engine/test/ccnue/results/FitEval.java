// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.results;

import ccnue.engine.*;
import ccue.ai.Fit;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Fits the look-ahead's position score to who went on to win (cc-ue-core docs/ai-opponent.md, "Direction", point 2):
 * self-play games of the first-level bot on both sides, positions at each turn start from both sides' view, the terms
 * of {@link EvalFeatures} weighed by core's {@code ccue.ai.Fit}. A quarter of the games are held out. The report sets
 * the fit beside the hand-tuned score (its one scale fitted the same way), and the model (terms and
 * scenario terms) is written for {@code -Dai.la.model=<file>}.
 *
 *   java -cp <classes> ccnue.results.FitEval [games per scenario, default 20] [--scen core|<codes>] [--l2 1.0] [--out model.txt] [--seed 1]
 */
public final class FitEval {
  public static void main(String[] a) throws Exception {
    int per = 20; String scen = "core", out = null; double l2 = 1.0; long seed = 1;
    for (int i = 0; i < a.length; i++) {
      if (a[i].equals("--scen")) scen = a[++i]; else if (a[i].equals("--out")) out = a[++i];
      else if (a[i].equals("--l2")) l2 = Double.parseDouble(a[++i]); else if (a[i].equals("--seed")) seed = Long.parseLong(a[++i]);
      else per = Integer.parseInt(a[i]);
    }
    List<String> texts = new ArrayList<>();
    for (String t : Scenario.builtIn()) if (BotMatch.wanted(Scenario.parse(t), scen)) texts.add(t);
    final List<String> sc = texts; final long sd = seed;
    LookaheadBot host = new LookaheadBot(0, null); ccue.ai.Search<Game, Action> rules = host.adapter();
    EvalFeatures base = new EvalFeatures();
    // one fixed term per scenario and side soaks up how unbalanced each scenario is, so the terms are weighed within a
    // battle (holding an objective looked bad only because the side that must take objectives loses more often)
    List<String> fixed = new ArrayList<>(); for (String t : sc) for (ccue.engine.Side s : ccue.engine.Side.values()) fixed.add("fixed " + Scenario.parse(t).code + " " + s);
    List<String> names = new ArrayList<>(base.names()); names.addAll(fixed);
    ccue.ai.Features<Game> f = new ccue.ai.Features<Game>() {
      public List<String> names() { return names; }
      public double[] of(Game g, ccue.engine.Side me) {
        double[] x = Arrays.copyOf(base.of(g, me), names.size());
        x[base.names().size() + fixed.indexOf("fixed " + g.scenario.code + " " + me)] = 1; return x;
      }
    };
    int nb = base.names().size();
    long t0 = System.currentTimeMillis();
    Fit.Data d = Fit.selfPlay(rules, i -> { Game g = new Game(Scenario.parse(sc.get(i % sc.size())), new Random(sd * 7_919L + i)); g.start(new LinkedHashSet<>()); return g; },
      s -> wrap(new HeuristicBot()), f, per * sc.size(), seed, 30000);
    Fit.Data[] tt = d.split(0.25);
    Fit.Model full = Fit.logistic(tt[0], l2);
    // the bot's model: the terms only (the fixed terms are the same for every candidate in a game), intercept 0
    Fit.Model fit = new Fit.Model(base.names(), Arrays.copyOf(full.w, nb), 0);
    // the hand-tuned score as one feature, its scale fitted the same way: a fair comparison of what each predicts
    Fit.Data[] hand = { new Fit.Data(Collections.singletonList("hand score")), new Fit.Data(Collections.singletonList("hand score")) };
    double[] hw = EvalFeatures.handWeights();
    for (int k = 0; k < 2; k++) for (Fit.Row r : tt[k].rows) { double v = 0; for (int j = 0; j < hw.length; j++) v += hw[j] * r.x[j]; hand[k].add(new double[] { v }, r.y, r.game); }
    Fit.Model handFit = Fit.logistic(hand[0], 0);
    Fit.Data[] terms = { new Fit.Data(base.names()), new Fit.Data(base.names()) };
    for (int k = 0; k < 2; k++) for (Fit.Row r : tt[k].rows) terms[k].add(Arrays.copyOf(r.x, nb), r.y, r.game);
    System.out.printf("FitEval: %d scenarios, %d positions from %d games (%.0f s)%n", sc.size(), d.rows.size(), d.games(), (System.currentTimeMillis() - t0) / 1000.0);
    System.out.println("  fitted, with scenario terms: " + Fit.check(full, tt[1]));
    System.out.println("  fitted, terms only (bot):   " + Fit.check(fit, terms[1]));
    System.out.println("  hand score:                 " + Fit.check(handFit, hand[1]) + String.format(Locale.ROOT, " (scale %.3f per block)", handFit.w[0]));
    System.out.println("  term          fitted   hand x scale");
    for (int j = 0; j < hw.length; j++) System.out.printf(Locale.ROOT, "  %-12s %7.3f   %7.3f%n", f.names().get(j), fit.w[j], hw[j] * handFit.w[0]);
    if (out != null) { Files.write(Paths.get(out), ("# FitEval " + String.join(" ", a) + "\n" + full.toText()).getBytes(StandardCharsets.UTF_8)); System.out.println("  model written to " + out); }
  }
  static ccue.ai.Bot<Game, Action> wrap(HeuristicBot b) {
    return new ccue.ai.Bot<Game, Action>() { public Action choose(Game g, Random r) { return b.choose(g, r); } public String reason() { return b.reason(); } };
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccue.engine.Side;
import java.util.*;

/**
 * A position score learned from self-play (bot thread, 10 Dec 2026), for {@link Ismcts}: Stronger's hand-tuned score
 * plus fitted corrections. The terms are {@link EvalFeatures}' and a few for scenario aims the hand score does not see
 * (exits, banners still needed). A logistic regression of who went on to win on these terms, with Stronger's score as an
 * offset, gives a weight per term; the correction is those weights over the offset's own weight, so it reads in blocks
 * like the score it corrects. Fitting a whole score to who won predicted well but played worse twice (docs/ai-tactics.md),
 * so this keeps the hand score and learns only what it misses, regularised towards no change.
 *
 * <p>Results (11 Dec 2026, 3,000 Standard self-play games, tools/ai/fit_learned_score.py): the corrections predict the
 * winner a little better (held-out log loss 0.659 against 0.664) but inside {@link Ismcts} they lost 5-15 to the same search
 * without them, a third time that a score fitted to who won played worse. Fitted instead to Stronger's own score a turn
 * later (tools/ai/fit_td_score.py, TD(0)), the corrections are tiny (R2 0.008): the hand score is already consistent one turn
 * ahead. Next, if any: tune the corrections by play (SPSA), which gave Stronger +2.8% (TUNED_DELTA).
 */
public final class LearnedScore {
  /** The extra terms, after EvalFeatures.NAMES. */
  static final List<String> EXTRA = Arrays.asList("exit_near", "need_left", "turn_obj");

  /** All the terms: EvalFeatures' then the extra ones. */
  public static List<String> names() { List<String> l = new ArrayList<>(EvalFeatures.NAMES); l.addAll(EXTRA); return l; }

  public static double[] features(Game c, Side me) {
    double[] e = LookaheadBot.EVAL_FEATURES.of(c, me);
    double[] f = Arrays.copyOf(e, e.length + EXTRA.size());
    int k = e.length;
    f[k] = exitNear(c, me) - exitNear(c, me.other());
    Side o = me.other();
    int need = Math.max(1, c.bannersNeeded()), lm = Math.max(1, c.bannersNeeded(me) - c.banners(me)), lo = Math.max(1, c.bannersNeeded(o) - c.banners(o));
    f[k + 1] = 1.0 / lm - 1.0 / lo;
    // objectives a side must hold at its turn start: held by its units now
    double t = 0;
    for (Side s : Side.values()) { List<Hex> obj = c.scenario.turnStartObjectives.get(s); if (obj == null) continue; for (Hex h : obj) { Piece u = c.unitAt(h); if (u != null && u.side == s) t += s == me ? 1 : -1; } }
    f[k + 2] = t;
    return f;
  }

  /** Units of a side near a baseline they may leave by for banners (rows to go, up to 4), each worth the exit's banners over its count. */
  static double exitNear(Game c, Side s) {
    double t = 0;
    for (Scenario.Exit e : c.scenario.exits) {
      if (e.side != s || e.edge || e.group()) continue;
      int row = (s == Side.TOP) != e.enemy ? 1 : c.board.rows;
      double each = Math.max(1, e.worth) / (double) Math.max(1, e.per);
      for (Piece p : c.own(s)) {
        if (p.isLeader() || p.gone || p.hex == null || (e.arm != null && p.arm() != e.arm)) continue;
        if (e.reduced && p.blocks >= p.full()) continue;
        if (e.flank != null && !c.board.flanks(p.hex, s).contains(e.flank)) continue;
        int d = Math.abs(p.hex.r - row);
        if (d <= 3) t += each * (4 - d) / 4.0;
      }
    }
    return t;
  }

  /** A fitted correction: weights per term, in blocks. */
  public static final class Model {
    final double[] w; final List<String> names;
    Model(List<String> names, double[] w) { this.names = names; this.w = w; }
    public static Model parse(String text) {
      List<String> all = names(); double[] w = new double[all.size()];
      for (String line : text.split("\\R")) { line = line.trim(); if (line.isEmpty() || line.startsWith("#")) continue;
        int eq = line.lastIndexOf('='); int i = all.indexOf(line.substring(0, eq).trim()); if (i >= 0) w[i] = Double.parseDouble(line.substring(eq + 1).trim()); }
      return new Model(all, w);
    }
    public double correction(Game c, Side me) { double[] f = features(c, me); double t = 0; for (int i = 0; i < w.length; i++) t += w[i] * f[i]; return t; }
  }
}

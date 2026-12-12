// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccue.engine.Side;
import java.util.*;

/**
 * The look-ahead's position score split into its terms (cc-ue-core docs/ai-opponent.md, "Direction", point 2), so that
 * core's {@code ccue.ai.Fit} can weigh them by who went on to win instead of by hand. Each term is the same as in
 * {@link LookaheadBot#eval} with its hand weight left out, and reads "good for me" when positive: me minus the other
 * side wherever the term has two sides. {@code wins} records which hand-tuned weight each term stands for.
 */
public final class EvalFeatures implements ccue.ai.Features<Game> {
  static final List<String> NAMES = Collections.unmodifiableList(Arrays.asList(
    "banner", "close", "block", "fragile", "threat", "chance", "leader", "dist", "support", "cover", "obj_held", "obj_near", "hand"));

  public List<String> names() { return NAMES; }

  public double[] of(Game c, Side me) {
    Side o = me.other();
    double[] f = new double[NAMES.size()];
    int need = Math.max(1, c.bannersNeeded()), mb = c.banners(me), ob = c.banners(o);
    f[0] = mb - ob;
    f[1] = ((double) mb * mb - (double) ob * ob) / need;
    for (Piece p : c.pieces) {
      if (p.gone || p.hex == null) continue;
      double sign = p.side == me ? 1 : -1;
      if (p.isLeader()) { Piece u = c.unitAt(p.hex); if (u != null && u.side == p.side) f[6] += sign; continue; }
      f[2] += sign * p.blocks;
      f[3] -= sign * LookaheadBot.fragile(p.blocks);
      double t = HeuristicBot.threat(c, p, p.hex) + LookaheadBot.W_REACH * LookaheadBot.reach(c, p);
      if (t > 0) {
        double hits = Math.min(t, p.blocks);
        double banner = t >= p.blocks - 0.5 ? 0.5 : t >= p.blocks - 1 ? 0.2 : 0;
        double loss = hits + LookaheadBot.W_BANNER * banner;
        if (p.side == me) f[4] -= loss; else f[5] += loss;   // what the enemy could hit next turn; what we could
      }
      f[7] -= sign * Math.min(8, HeuristicBot.distEnemy(c, p.hex, p.side));
      f[8] += sign * Math.min(2, HeuristicBot.support(c, p.side, p.hex, p));
      if (HeuristicBot.distEnemy(c, p.hex, p.side) <= 3) f[9] += sign * HeuristicBot.terrainCover(c, p.hex);
    }
    for (Side s : Side.values()) {
      List<Hex> obj = c.scenario.turnStartObjectives.get(s); if (obj == null) continue;
      double sign = s == me ? 1 : -1;
      for (Hex h : obj) {
        Piece u = c.unitAt(h);
        if (u != null && u.side == s) { if (c.objectiveHolder(h) != s) f[10] += sign; continue; }
        int d = 99; for (Piece p : c.own(s)) if (!p.isLeader() && p.hex != null) d = Math.min(d, Board.distance(p.hex, h));
        if (d <= 3) f[11] += sign * (4 - d) / 4.0;
      }
    }
    f[12] = LookaheadBot.handWorth(c, me) - c.command(o);
    return f;
  }

  /** The hand-tuned weights in {@link LookaheadBot#eval}, term by term (for comparing a fit with them). */
  public static double[] handWeights() {
    return new double[] { LookaheadBot.W_BANNER, LookaheadBot.W_CLOSE, LookaheadBot.W_BLOCK, LookaheadBot.W_FRAGILE, LookaheadBot.W_THREAT,
      LookaheadBot.W_CHANCE, LookaheadBot.W_LEADER, LookaheadBot.W_DIST, LookaheadBot.W_SUPPORT, LookaheadBot.W_COVER,
      LookaheadBot.W_BANNER * 0.6, LookaheadBot.W_OBJ, LookaheadBot.W_HAND };
  }
}

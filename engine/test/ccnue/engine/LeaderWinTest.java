// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/** PF06 Corunna: the French gain no banners and win only when Moore falls (nobanners:, leaderwin:). Random games. */
public class LeaderWinTest {
  public static void main(String[] a) {
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("PF06")) text = t;
    int bad = 0, moore = 0, british = 0, other = 0;
    for (long seed = 1; seed <= 60; seed++) {
      Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(new HashSet<>());
      Random r = new Random(seed);
      for (int i = 0; i < 6000 && g.phase() != Game.Phase.OVER; i++) {
        RandomPlayer.step(g, r);
        if (g.banners(Side.BOTTOM) > 0) { bad++; System.out.println("French banner, seed " + seed); break; }
      }
      boolean offField = false; for (Object o : g.log()) if (String.valueOf(o).startsWith("Moore retreats off the battlefield")) offField = true;   // he escaped: not eliminated
      boolean mooreGone = false; for (Piece p : g.pieces) if (p.isLeader() && "Moore".equals(p.name) && p.gone && !p.exited && !offField) mooreGone = true;
      if (g.winner == Side.BOTTOM) { if (!mooreGone) { bad++; System.out.println("French win without Moore, seed " + seed); } moore++; }
      else if (g.winner == Side.TOP) { british++; if (mooreGone) { bad++; System.out.println("Moore fell but British won, seed " + seed); } }
      else other++;
      Game copy = Game.replay(g.scenario, g.encodedHistory());
      if (!copy.log().equals(g.log())) { bad++; System.out.println("replay differs, seed " + seed); }
    }
    System.out.println("PF06: French by Moore " + moore + ", British " + british + ", unfinished " + other + ", problems " + bad);
    if (bad > 0 || moore == 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

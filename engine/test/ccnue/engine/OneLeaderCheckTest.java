// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;
import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;

/**
 * One Leader casualty check per combat roll (Combat.ONE_LEADER_CHECK; Mark, 28 Dec 2026): a unit with a Leader takes hits, he
 * passes his check, and the unit then loses its last block because it cannot retreat. New games: he only retreats. Games
 * begun before: he checks again with 1 die. Flags alone (no check made yet): he checks with 1 die in both.
 * Run: java -cp <classes> ccnue.engine.OneLeaderCheckTest (ALL OK).
 */
public final class OneLeaderCheckTest {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }

  static final Hex MID = Board.parse("6,5"), BASE = Board.parse("6,1");

  /** A top unit with a Leader at the hex; for MID the two hexes behind it are held by friends, so it cannot retreat. */
  static String scenario(Hex at) {
    StringBuilder b = new StringBuilder("code: TEST02\ncollection: Test\nofficial: no\nname: One Leader check\ndate: 28 December 2026\nboard: 13 9\n"
        + "side: TOP Austrian AUSTRIAN cards=4 commander=A\nside: BOTTOM French FRENCH cards=5 first commander=B\nbanners: 7\n"
        + "unit: TOP AUSTRIAN LN " + at + "\nleader: TOP AUSTRIAN Alpha " + at + "\nunit: TOP AUSTRIAN LN 12,2\n");
    if (at.equals(MID)) for (Hex n : new Game(Scenario.parse(Scenario.ROLICA), new Random(1)).board.neighbours(at)) if (n.r < at.r) b.append("unit: TOP AUSTRIAN LN " + n + "\n");
    return b.append("unit: BOTTOM FRENCH LN 6,8\n").toString();
  }

  /** The unit has hits + 1 blocks, takes the hits and one flag it does not ignore; 2 dice to pass, seeds tried until he does. */
  static Game run(Hex at, boolean newGame, int hits) {
    for (int seed = 1; seed < 200; seed++) {
      Game g = new Game(Scenario.parse(scenario(at)), new Random(seed)); g.start();
      if (!newGame) g.options.remove(Combat.ONE_LEADER_CHECK);
      for (String o : Arrays.asList(Combat.AUTO_IGNORE, Game.SHORT_IGNORE, Game.BLOCKED_IGNORE)) g.options.remove(o);
      Piece u = g.unitAt(at); u.blocks = hits + 1; g.attackFrom = Board.parse("6,6");
      Combat.resolveOnUnit(g, u, hits, 1, Side.BOTTOM, false); g.pump();
      if (hits > 0) {
        if (g.decision().kind != Kind.LEADER_CHECK) { check(false, "a check follows the hits, not " + g.decision()); return g; }
        g.apply(new Action(Action.Type.RESPOND, "LEADER_CHECK"));
        if (g.leaderAt(at) == null) continue;   // he fell: another seed
      }
      if (g.decision().kind == Kind.IGNORE_FLAGS) g.apply(new Action(Action.Type.IGNORE_FLAGS, "0"));
      check(u.gone, "the unit at " + at + " is lost: it cannot retreat");
      return g;
    }
    throw new IllegalStateException("no seed found");
  }

  public static void main(String[] a) {
    check(Game.startAction(new TreeSet<>()).args.contains(Combat.ONE_LEADER_CHECK), "new games have the rule");
    Game g = run(MID, true, 1);
    check(g.decision().kind == Kind.LEADER_RETREAT, "new game: he retreats without a second check (" + g.decision().kind + ")");
    Game r = Game.replay(Scenario.parse(scenario(MID)), new ArrayList<>(g.encodedHistory().subList(0, 1)));
    check(r.option(Combat.ONE_LEADER_CHECK), "the rule is kept in the game's record");
    g = run(MID, false, 1);
    check(g.decision().kind == Kind.LEADER_CHECK, "game begun before: a second check, as it was (" + g.decision().kind + ")");
    g = run(MID, true, 0);
    check(g.decision().kind == Kind.LEADER_CHECK, "new game, a flag alone: his only check is still made (" + g.decision().kind + ")");
    g = run(BASE, true, 1);
    if (g.decision().kind == Kind.LEADER_RETREAT) g.apply(new Action(Action.Type.LEADER_RETREAT, "OFF"));
    check(g.leaderAt(BASE) == null && g.pieces().stream().anyMatch(p -> p.isLeader() && p.gone), "new game, own baseline: he leaves the battlefield");
    System.out.println(fails == 0 ? "OneLeaderCheckTest ALL OK" : "OneLeaderCheckTest FAILURES: " + fails);
    if (fails > 0) System.exit(1);
  }
}

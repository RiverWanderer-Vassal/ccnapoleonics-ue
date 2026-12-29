// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;
import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;

/**
 * The retreat flags rule (Game.FEWEST_IGNORE; Mark, 29 Dec 2026): a unit two hexes from its own baseline takes 2 flags, so a
 * full retreat costs a block. It ignores by itself only the flags that save it (1), then may retreat; ignoring more is
 * voluntary, so it is asked (with 1 as the least) when it could ignore more, and not asked when it could not. Games begun
 * before keep SHORT_IGNORE's "every flag it may". Run: java -cp <classes> ccnue.engine.FewestFlagsTest (ALL OK).
 */
public final class FewestFlagsTest {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static final Hex AT = Board.parse("6,3");   // two hexes from its baseline (an Austrian line unit falls back 2 hexes a flag)

  static String scenario(boolean support) {
    StringBuilder b = new StringBuilder("code: TEST03\ncollection: Test\nofficial: no\nname: Fewest flags\ndate: 29 December 2026\nboard: 13 9\n"
        + "side: TOP Austrian AUSTRIAN cards=4 commander=A\nside: BOTTOM French FRENCH cards=5 first commander=B\nbanners: 7\n"
        + "unit: TOP AUSTRIAN LN " + AT + "\nleader: TOP AUSTRIAN Alpha " + AT + "\n");
    if (support) for (Hex n : new Game(Scenario.parse(Scenario.ROLICA), new Random(1)).board.neighbours(AT)) if (n.r == AT.r) b.append("unit: TOP AUSTRIAN LN " + n + "\n");
    return b.append("unit: TOP AUSTRIAN LN 12,6\nunit: BOTTOM FRENCH LN 6,8\n").toString();
  }
  static Game run(boolean support, boolean newGame) {
    Game g = new Game(Scenario.parse(scenario(support)), new Random(1)); g.start();
    if (!newGame) g.options.remove(Game.FEWEST_IGNORE);
    Piece u = g.unitAt(AT);
    for (Hex n : g.board.neighbours(AT)) if (n.r > AT.r && g.unitAt(n) == null) { g.attackFrom = n; break; }
    Combat.resolveOnUnit(g, u, 0, 2, Side.BOTTOM, false); g.pump();
    return g;
  }
  /** Supported (1 free ignore), no Leader with it; a lone friendly Leader on the way back at lone. */
  static Game loneLeader(Hex lone) {
    String sc = scenario(true).replace("leader: TOP AUSTRIAN Alpha " + AT + "\n", "leader: TOP AUSTRIAN Alpha " + lone + "\n");
    Game g = new Game(Scenario.parse(sc), new Random(1)); g.start();
    Piece u = g.unitAt(AT);
    for (Hex n : g.board.neighbours(AT)) if (n.r > AT.r && g.unitAt(n) == null) { g.attackFrom = n; break; }
    Combat.resolveOnUnit(g, u, 0, 2, Side.BOTTOM, false); g.pump();
    return g;
  }
  public static void main(String[] a) {
    check(Game.startAction(new TreeSet<>()).args.contains(Game.FEWEST_IGNORE), "new games have the rule");
    Game g = run(true, true); Decision d = g.decision();
    check(d != null && d.kind == Kind.IGNORE_FLAGS && d.options.contains("MIN:1") && d.max == 2,
        "supported, with a Leader (2 free): asked, 1 flag the least, 2 the most (" + (d == null ? null : d.kind + " " + d.options + " max " + d.max) + ")");
    check(d != null && !d.hexes.isEmpty(), "the retreat's end hexes are on the board with the question");
    Piece u = g.unitAt(AT); int blocks = u.blocks;
    g.apply(new Action(Action.Type.IGNORE_FLAGS, "1")); g.pump();
    if (g.decision() != null && g.decision().kind == Kind.RETREAT) g.apply(new Action(Action.Type.RETREAT, g.decision().hexes.get(0).toString()));
    check(u.blocks == blocks && !u.hex.equals(AT), "1 ignored: it falls back to its baseline, no block lost");
    g = run(false, true); d = g.decision();
    check(d == null || d.kind != Kind.IGNORE_FLAGS, "only the Leader (1 free): nothing more to ignore, no flags question (" + (d == null ? null : d.kind) + ")");
    g = run(true, false); d = g.decision();
    check(d == null || d.kind != Kind.IGNORE_FLAGS, "game begun before: every flag it may, by itself, as it was (" + (d == null ? null : d.kind) + ")");
    check(g.unitAt(AT) != null, "game begun before: it holds its hex");
    // Mark, 29 Dec 2026: "a retreating unit that stops on a lone leader will ignore all further retreats and stop on that
    // leader, it is one final way of preventing loss of blocks": a lone Leader one hex back (short of the 4 hexes), so no
    // flag is ignored by itself; ignoring is the player's choice, and his hex is an end hex
    Hex lone = Board.parse("6,2");
    g = loneLeader(lone); d = g.decision(); u = g.unitAt(AT);
    check(d != null && d.kind == Kind.IGNORE_FLAGS && !d.options.contains("MIN:1") && d.hexes.contains(lone),
        "a lone Leader on the way back: nothing ignored by itself, asked, his hex an end hex (" + d + ")");
    check(!String.join(" ", g.log()).contains("ignores"), "no flag ignored by itself");
    blocks = u.blocks;
    g.apply(new Action(Action.Type.IGNORE_FLAGS, "0")); g.pump();
    if (g.decision() != null && g.decision().kind == Kind.RETREAT) g.apply(new Action(Action.Type.RETREAT, lone.toString()));
    check(u.hex.equals(lone) && u.blocks == blocks, "it stops on the Leader with every block (" + u.hex + ", " + u.blocks + "/" + blocks + ")");
    // Mark, 29 Dec 2026: "it provides an alternative to ignoring flags ... it is a player choice if neither option results
    // in block loss": the same question, ignoring the flag instead, falls back in full with every block
    g = loneLeader(lone); u = g.unitAt(AT); blocks = u.blocks;
    g.apply(new Action(Action.Type.IGNORE_FLAGS, "1")); g.pump();
    if (g.decision() != null && g.decision().kind == Kind.RETREAT) g.apply(new Action(Action.Type.RETREAT, g.decision().hexes.get(0).toString()));
    check(!u.hex.equals(lone) && u.hex.r < AT.r && u.blocks == blocks, "or it ignores the flag instead, the player's choice: back with every block (" + u.hex + ")");
    System.out.println(fails == 0 ? "FewestFlagsTest ALL OK" : "FewestFlagsTest FAILURES: " + fails);
    if (fails > 0) System.exit(1);
  }
}

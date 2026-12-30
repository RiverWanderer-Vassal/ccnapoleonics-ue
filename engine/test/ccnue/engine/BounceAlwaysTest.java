// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;
import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;

/**
 * Every flag of an infantry unit in square against cavalry is a bounce flag (Combat.BOUNCE_ALWAYS): the cavalry, with a Leader,
 * may not ignore it when the square attacks, battles back or battles first. Games begun before: only when it battles first.
 * Infantry not in square, and a square against infantry, are as they were: the Leader may ignore a flag.
 * Run: java -cp <classes> ccnue.engine.BounceAlwaysTest (ALL OK).
 */
public final class BounceAlwaysTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static final Hex SQUARE = Board.parse("6,5"), ENEMY = Board.parse("6,4");

  /** The top side to move when it attacks the square (cavalryTurn), else the bottom side with the square. */
  static Scenario scenario(String enemy, boolean cavalryTurn) {
    return Scenario.parse("code: TEST03\ncollection: Test\nofficial: no\nname: Bounce flags\ndate: 30 December 2026\nboard: 13 9\n"
        + "side: TOP Austrian AUSTRIAN cards=5" + (cavalryTurn ? " first" : "") + " commander=A\nside: BOTTOM French FRENCH cards=5" + (cavalryTurn ? "" : " first") + " commander=B\nbanners: 7\n"
        + "unit: TOP AUSTRIAN " + enemy + " " + ENEMY + "\nleader: TOP AUSTRIAN Alpha " + ENEMY + "\nunit: TOP AUSTRIAN LN 12,2\nunit: BOTTOM FRENCH LN " + SQUARE + "\nunit: BOTTOM FRENCH LN 12,8\n");
  }

  /** The square (or line) and its enemy meet; the roll wanted is made with seeds tried until it has a flag and no hit. */
  static Game fight(String how, boolean newGame, boolean inSquare, String enemy) {
    for (int seed = 1; seed < 400; seed++) {
      Game g = new Game(scenario(enemy, false), new Random(seed)); g.start();
      if (!newGame) g.options.remove(Combat.BOUNCE_ALWAYS);
      for (String o : Arrays.asList(Combat.AUTO_IGNORE, Game.SHORT_IGNORE, Game.FEWEST_IGNORE)) g.options.remove(o);
      Piece sq = g.unitAt(SQUARE), en = g.unitAt(ENEMY); int full = en.blocks;
      if (inSquare) { sq.squareSlot = 1; g.squareTrack.get(Side.BOTTOM)[0] = g.hands.get(Side.BOTTOM).remove(0); }
      Combat.MeleeProc m = "attacks".equals(how) ? new Combat.MeleeProc(sq.id, ENEMY, new ArrayList<>(), false) : new Combat.MeleeProc(en.id, SQUARE, new ArrayList<>(), false);
      if ("attacks".equals(how)) m.attackRoll(g, sq, en); else if ("back".equals(how)) m.battleBack(g, sq, en); else m.strikeFirst(g, sq, en, inSquare);
      List<Combat.Roll> rs = g.rolls; Combat.Roll r = rs.get(rs.size() - 1);
      if (Collections.frequency(r.faces, Types.Face.FLAG) != 1 || en.blocks < full) continue;
      g.pump(); return g;
    }
    throw new IllegalStateException("no seed found");
  }
  static boolean mayIgnore(Game g) { return g.decision().kind == Kind.IGNORE_FLAGS; }
  static boolean mustGo(Game g) { return g.decision().kind == Kind.RETREAT || !ENEMY.equals(g.unitAt(ENEMY) == null ? null : ENEMY); }

  public static void main(String[] a) {
    check(Game.startAction(new TreeSet<>()).args.contains(Combat.BOUNCE_ALWAYS), "new games have the rule");
    check(!Game.UPGRADABLE.contains(Combat.BOUNCE_ALWAYS), "a game in progress stays as it was begun");
    for (String how : Arrays.asList("attacks", "back", "first")) {
      Game g = fight(how, true, true, "LC");
      check(!mayIgnore(g) && mustGo(g), "new game, the square " + how + ": the cavalry must retreat, its Leader cannot help (" + g.decision().kind + ")");
      g = fight(how, false, true, "LC");
      check("first".equals(how) ? !mayIgnore(g) && mustGo(g) : mayIgnore(g), "game begun before, the square " + how + ": as it was (" + g.decision().kind + ")");
    }
    for (String how : Arrays.asList("attacks", "back")) {
      check(mayIgnore(fight(how, true, false, "LC")), "infantry not in square " + how + ": the cavalry's Leader may ignore the flag");
      check(mayIgnore(fight(how, true, true, "LN")), "the square " + how + " infantry: the Leader may ignore the flag");
    }
    Game g = fight("attacks", true, true, "LC"); Game r = Game.replay(scenario("LC", false), new ArrayList<>(g.encodedHistory().subList(0, 1)));
    check(r.option(Combat.BOUNCE_ALWAYS), "the rule is kept in the game's record");
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }
}

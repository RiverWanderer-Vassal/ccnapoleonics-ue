// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * MD15 Waterloo (Alternate): "Note, that the marked hexes count as first hex of movement" (Mark, 30 Nov 2026: "as the
 * scenario says"). A Prussian set up on a marked hex this turn, then ordered, moves one hex less (Prussian Light Cavalry, 3 on its card, 2 more);
 * on a later turn, or in a game begun without ARR_FIRSTHEX, it moves its full allowance. The white hexes are reported
 * while the Prussians wait (Game.Waiting.hexes) and no longer once they have arrived.
 */
public class Md15EntryTest {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }

  public static void main(String[] a) {
    String text = null;
    for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MD15")) text = t;
    check(text != null && Scenario.parse(text).arrivals.get(0).firstHex, "MD15 read, firsthex");
    int arrived = 0;
    for (long seed = 1; seed <= 12 && arrived < 3; seed++) {
      Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(Collections.emptySet());
      check(g.option(Game.ARR_FIRSTHEX), "new games have ARR_FIRSTHEX");
      Random rnd = new Random(seed);
      boolean rolled = false;
      for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER && !rolled; i++) {
        Decision d = g.decision();
        if (d != null && d.msg != null && d.msg.key.equals("prompt.timelineRoll")) {
          boolean waits = false; for (Game.Waiting w : g.waiting()) if (w.kind.equals("timeline") && w.hexes.size() == 10) waits = true;
          check(waits, "seed " + seed + ": the white hexes are reported while the Prussians wait");
          g.timeline = 7; g.apply(new Action(Action.Type.RESPOND, "TIMELINE_ROLL")); rolled = true;
        } else RandomPlayer.step(g, rnd);
      }
      if (!rolled || g.timeline < 8) continue;
      for (int i = 0; i < 20; i++) {   // the set-up, one piece at a time
        Decision d = g.decision();
        if (d == null || d.msg == null || !(d.msg.key.equals("prompt.arrivalUnit") || d.msg.key.equals("prompt.arrivalLeader"))) break;
        g.apply(new Action(Action.Type.SELECT_HEX, d.hexes.get(0).toString()));
      }
      arrived++;
      for (Game.Waiting w : g.waiting()) check(!w.kind.equals("timeline"), "seed " + seed + ": nothing waits on the timeline once arrived");
      int lc = 0;
      for (Piece p : g.pieces) {
        if (p.side != Side.TOP || p.nation != Types.Nation.PRUSSIAN || p.hex == null || p.isLeader()) continue;
        boolean was = p.ordered; p.ordered = true;
        int base = g.baseAllowance(p), now = g.moveAllowance(p);
        check(now == Math.max(0, base - 1) || (Tactics.extraMove(g, p, base - 1) > 0), "seed " + seed + ": " + p.type.code + " ordered on its arrival turn moves " + now + " (allowance " + base + ")");
        if (p.type.code.equals("LC")) { lc++; check(base == 3 && now == 2, "seed " + seed + ": Prussian Light Cavalry (3 on its card) moves 2 more on arrival, not " + now); }
        g.marks.put("ARR:" + p.id, g.turn - 2);
        check(g.moveAllowance(p) == base || Tactics.extraMove(g, p, base) > 0, "seed " + seed + ": a later turn: full allowance");
        g.marks.put("ARR:" + p.id, g.turn);
        g.options.remove(Game.ARR_FIRSTHEX);
        check(g.moveAllowance(p) == base || Tactics.extraMove(g, p, base) > 0, "seed " + seed + ": without ARR_FIRSTHEX: full allowance");
        g.options.add(Game.ARR_FIRSTHEX);
        p.ordered = was;
      }
      check(lc == 2, "seed " + seed + ": both Light Cavalry set up (" + lc + ")");
      // ARR_MOVED: an ordered Prussian still on its marked hex has moved when the battles begin
      for (Piece p : g.pieces) if (p.side == Side.TOP && p.nation == Types.Nation.PRUSSIAN && p.hex != null && !p.isLeader()) {
        boolean was = p.ordered; int m = p.moved; p.ordered = true; p.moved = 0;
        g.arrivedMoved(); check(p.moved == 1, "seed " + seed + ": ordered on its arrival hex: moved 1 (" + p.moved + ")");
        p.moved = 0; g.options.remove(Game.ARR_MOVED); g.arrivedMoved(); check(p.moved == 0, "seed " + seed + ": without ARR_MOVED: not moved"); g.options.add(Game.ARR_MOVED);
        p.ordered = was; p.moved = m;
      }
      // Impetuous British Cavalry (IMP_KEEP): British cavalry only
      check(g.option(Game.IMP_KEEP), "new games have IMP_KEEP");
      for (Piece p : g.pieces) if (p.side == Side.TOP && p.hex != null && p.arm() == Types.Arm.CAVALRY) {
        boolean brit = p.nation == Types.Nation.BRITISH;
        check(Combat.impetuousCav(g, p) == brit, "seed " + seed + ": " + p.label() + " impetuous " + Combat.impetuousCav(g, p));
      }
    }
    // B015 (2026 revision, REVIEW_1118): no Impetuous British Cavalry unless its option is chosen
    String b15 = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B015")) b15 = t;
    Game b = new Game(Scenario.parse(b15), new Random(1)); b.start(Collections.emptySet());
    for (Piece p : b.pieces) if (p.side == Side.TOP && p.hex != null && p.arm() == Types.Arm.CAVALRY) check(!Combat.impetuousCav(b, p), "B015: " + p.label() + " not impetuous");
    check(arrived >= 2, "the Prussians arrived in at least 2 games (" + arrived + ")");
    System.out.println(bad == 0 ? "MD15 entry: ALL OK (" + arrived + " arrivals)" : "MD15 entry: problems " + bad);
    System.exit(bad == 0 ? 0 : 1);
  }
}

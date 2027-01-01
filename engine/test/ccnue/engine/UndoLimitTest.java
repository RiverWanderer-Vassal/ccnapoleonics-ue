// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/** Undo and Redo (#332, core's Undo): the limit over random games, and Redo putting back the same game. */
public final class UndoLimitTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL " + what); } }

  public static void main(String[] a) {
    int undoable = 0, blockedReveal = 0, blockedOther = 0, deep = 0, redone = 0;
    for (int i = 0; i < 20; i++) {
      Random r = new Random(700 + i);
      Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(900 + i));
      g.start();
      for (int step = 0; step < 400 && g.phase() != Game.Phase.OVER; step++) {
        RandomPlayer.step(g, r);
        int n = g.historySize();
        check(g.undoLimit(null) == 1, "solo/hot-seat: no limit");
        for (Side s : Side.values()) {
          int lim = g.undoLimit(s);
          check(lim >= 1 && lim <= n, "limit in range");
          for (int k = lim; k < n; k++) check(s == g.stepActor(k) && !g.stepRevealed(k), "only own, unrevealing steps undone (game " + i + ", step " + k + ")");
          if (lim > 1) check(!(s == g.stepActor(lim - 1) && !g.stepRevealed(lim - 1)), "the limit stops at a reveal or another's decision");
          if (lim < n) { undoable++; if (n - lim > 1) deep++; }
          else if (g.stepRevealed(n - 1)) blockedReveal++; else blockedOther++;
        }
        // the actor recorded is the side whose decision the step answered (as the old check found by replaying)
        if (step % 25 == 0) {
          List<String> h = g.encodedHistory();
          Game before = Game.replay(g.scenario, h.subList(0, n - 1));
          Decision d = before.decision();
          Action last = Action.decode(h.get(n - 1));
          if (last.type != Action.Type.OVERRIDE && last.type != Action.Type.SETTING) check(d != null && d.side == g.stepActor(n - 1), "step actor is the deciding side");
        }
        // redo: undo back to the limit of the side that just acted, then put the steps back as recorded: the same game
        Side me = g.stepActor(n - 1);
        if (me != null && step % 10 == 0) {
          int lim = g.undoLimit(me);
          if (lim < n) {
            List<String> h = g.encodedHistory();
            Game back = Game.replay(g.scenario, h.subList(0, lim));
            for (int k = lim; k < n; k++) back.applyRecorded(Action.decode(h.get(k)));
            check(back.log().equals(g.log()) && back.encodedHistory().equals(h), "redo gives the same game");
            redone++;
          }
        }
      }
    }
    // the redo list
    ccue.engine.Undo.Redo rd = new ccue.engine.Undo.Redo();
    rd.undone("c", 10); rd.undone("b", 9);
    check(rd.canRedo(8) && "b".equals(rd.redo(8)) && rd.canRedo(9) && "c".equals(rd.redo(9)) && !rd.canRedo(10), "redo puts back in order");
    rd.undone("x", 10); check(!rd.canRedo(10) && rd.canRedo(9), "redo only at the length it was undone to");
    rd.clear(); check(!rd.canRedo(9), "a new action clears redo");
    System.out.println("undo possible " + undoable + " (more than one step " + deep + "), blocked by a reveal " + blockedReveal + ", by another's decision " + blockedOther + "; redo checks " + redone);
    check(undoable > 0 && blockedReveal > 0 && blockedOther > 0 && deep > 0 && redone > 0, "all cases seen");
    System.out.println("passed " + pass + ", failed " + fail);
    if (fail > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

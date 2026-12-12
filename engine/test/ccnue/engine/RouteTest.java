// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;

/**
 * The route a move is drawn along (Mark, 10 Nov 2026): the shortest legal route, and among those one that does not
 * cross a field works hexside (where movement must stop) when it need not. Before, a hex first reached across field
 * works was treated as a stop even when another way in, as short, crossed none, so routes beyond it went the long way.
 */
public class RouteTest {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static boolean free(Game g, Hex h) { return g.board.terrain(h) == Terrain.CLEAR && g.unitAt(h) == null && g.leaderAt(h) == null; }
  static boolean crosses(Game g, List<Hex> r) {
    for (int i = 1; i < r.size(); i++) if (g.board.fieldWorksBetween(r.get(i), r.get(i - 1)) || g.board.fieldWorksBetween(r.get(i - 1), r.get(i))) return true;
    return false;
  }
  public static void main(String[] a) {
    int cases = 0;
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(1)); g.start();
    Piece p = null; for (Piece x : g.pieces) if (!x.isLeader() && !x.gone) { p = x; break; }
    for (Hex f : g.board.allHexes()) {
      if (!free(g, f)) continue;
      for (Hex m : g.board.neighbours(f)) {
        if (!free(g, m)) continue;
        for (Hex t : g.board.neighbours(m)) {
          if (t.equals(f) || g.board.neighbours(f).contains(t) || !free(g, t)) continue;
          // a hex beyond t, three from f, so a stop at the middle hex would force a detour
          for (Hex u : g.board.neighbours(t)) {
            if (!free(g, u) || u.equals(m)) continue;
            List<Hex> before = g.route(p, f, u); if (before == null || before.size() != 4) continue;
            Hex mid = before.get(1), x = before.get(2);
            boolean other = false; for (Hex n : g.board.neighbours(f)) if (!n.equals(mid) && free(g, n) && g.board.neighbours(n).contains(x)) other = true;
            if (!other) continue;
            g.board.addFieldWorks(x, mid);   // field works on the hexside between the first and second steps
            cases++;
            List<Hex> toX = g.route(p, f, x), toU = g.route(p, f, u);
            check(toX != null && toX.size() == 3 && !crosses(g, toX), "field works avoided " + f + "->" + x + ": " + toX);
            check(toU != null && toU.size() == 4 && !crosses(g, toU), "shortest kept " + f + "->" + u + ": " + toU + " (was " + before + ")");
            removeFw(g, x, mid);
            if (cases > 200) break;
          }
        }
      }
    }
    check(cases > 20, "enough cases (" + cases + ")");
    // the way round, when the movement allowance reaches (Mark, 10 Nov 2026): a neighbour across field works
    Piece fast = null, slow = null;
    for (Piece x : g.pieces) if (!x.isLeader() && !x.gone) { int m = g.moveAllowance(x); if (m >= 2 && fast == null) fast = x; if (m == 1 && slow == null) slow = x; }
    int round = 0;
    for (Hex f : g.board.allHexes()) {
      if (!free(g, f) || round > 50) continue;
      for (Hex t : g.board.neighbours(f)) {
        if (!free(g, t)) continue;
        boolean via = false; for (Hex n : g.board.neighbours(f)) if (free(g, n) && g.board.neighbours(n).contains(t) && !n.equals(t)) via = true;
        if (!via) continue;
        g.board.addFieldWorks(t, f); round++;
        List<Hex> r1 = g.route(fast, f, t), r2 = slow == null ? null : g.route(slow, f, t);
        check(r1 != null && r1.size() == 3 && !crosses(g, r1), "goes round with allowance " + g.moveAllowance(fast) + " " + f + "->" + t + ": " + r1);
        if (slow != null) check(r2 != null && r2.size() == 2, "crosses with allowance 1 " + f + "->" + t + ": " + r2);
        removeFw(g, t, f);
      }
    }
    check(round > 20, "enough way-round cases (" + round + ")"); cases += round;
    System.out.println(fails == 0 ? "RouteTest ALL OK (" + cases + " cases)" : "RouteTest FAILURES: " + fails);
    if (fails > 0) System.exit(1);
  }
  static void removeFw(Game g, Hex h, Hex facing) { g.board.fieldWorks(h).size(); try { java.lang.reflect.Field f = Board.class.getDeclaredField("fieldWorks"); f.setAccessible(true); @SuppressWarnings("unchecked") Map<Hex, Set<Hex>> m = (Map<Hex, Set<Hex>>) f.get(g.board); Set<Hex> s = m.get(h); if (s != null) { s.remove(facing); if (s.isEmpty()) m.remove(h); } } catch (Exception e) { throw new RuntimeException(e); } }
}

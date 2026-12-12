// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Types.*;
import java.util.*;

/**
 * BernaBot's orders and cards (bot thread, 3 Dec 2026; MD15 against Mark, game 47b83f, turn 41: Fire and Hold ordered
 * Line Infantry with nothing in range, and they did nothing). A unit not yet ordered has no move range in the engine, so
 * the bot judged cards as if no unit could move (realReach); and with spareReal no unit is ordered that can neither
 * move nor battle. Run: java -cp <classes> ccnue.engine.SpareRealTest (ALL OK).
 */
public final class SpareRealTest {
  public static void main(String[] a) {
    int fails = 0;
    Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals("MD15")) sc = q; }
    Game g = new Game(sc, new Random(11)); g.start(new LinkedHashSet<>());
    Decision d = g.decision(); ccue.engine.Side me = d.side;
    // 1. an unordered unit: no range in the engine, a range as if ordered
    Piece inf = null; for (Piece p : g.own(me)) if (!p.isLeader() && p.arm() == Arm.INFANTRY && !p.inSquare()) { inf = p; break; }
    boolean ok = g.reachable(inf).isEmpty() && HeuristicBot.asOrdered(g, inf).size() > 1;
    System.out.println((ok ? "ok    " : "FAIL  ") + "an unordered unit's move range is counted as if ordered (" + HeuristicBot.asOrdered(g, inf).size() + " hexes)"); if (!ok) fails++;
    // 2. Fire and Hold: no order for a unit with nothing in range
    g.hands.get(me).set(0, Card.FIRE_AND_HOLD);
    g.apply(new Action(Action.Type.PLAY_CARD, Card.FIRE_AND_HOLD.name()));
    for (Action x = null; g.decision().kind != Decision.Kind.ORDER && g.decision().side == me; ) { x = new HeuristicBot().choose(g, new Random(1)); g.apply(x); }
    HeuristicBot b = new HeuristicBot(); b.spareReal = true; int bad = 0, ordered = 0;
    for (int i = 0; i < 20 && g.decision().kind == Decision.Kind.ORDER; i++) {
      Action x = b.choose(g, new Random(1));
      if (x.type == Action.Type.ORDER) { Piece p = g.piece(x.intArg(0)); ordered++; if (!p.isLeader() && b.shotFrom(g, p, p.hex) <= 0 && !p.inSquare()) bad++; }
      g.apply(x); if (x.type != Action.Type.ORDER) break;
    }
    ok = bad == 0; System.out.println((ok ? "ok    " : "FAIL  ") + "Fire and Hold orders " + ordered + " units, " + bad + " with nothing in range"); if (!ok) fails++;
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }
}

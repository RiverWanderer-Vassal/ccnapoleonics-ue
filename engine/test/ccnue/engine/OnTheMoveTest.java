// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/** Breakthrough "on the move" (MD18, MM07): offered after the card's orders by Attack (1), Probe and Scout (2), anywhere;
 *  the units move but never battle; not from square; with OTM_MARCH, never next to the enemy. Games replay identically. */
public class OnTheMoveTest {
  public static void main(String[] a) {
    int bad = 0, offers = 0, ordered = 0, moved = 0;
    for (String code : new String[] { "MD18", "MM07" }) for (boolean march : new boolean[] { false, true }) for (long seed = 1; seed <= 12; seed++) {
      String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) text = t;
      Game g = new Game(Scenario.parse(text), new Random(seed));
      Set<String> o = new HashSet<>(); if (march) o.add(Breakthrough.AS_MARCH);
      g.start(o);
      Random r = new Random(seed);
      for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.SELECT_PIECE && d.msg.key.startsWith("prompt.onTheMove")) {
          offers++;
          int n = Breakthrough.count(g.effective);
          if (n == 0) { bad++; System.out.println("offered on " + g.effective); }
          if (g.otmLeft > n) { bad++; System.out.println("too many: " + g.otmLeft + " on " + g.effective); }
          for (int id : d.pieces) { Piece p = g.piece(id);
            if (p.inSquare() || p.ordered || p.isLeader()) { bad++; System.out.println("not eligible: " + p); }
            if (march && g.adjacentToEnemy(p.hex, p.side)) { bad++; System.out.println("next to the enemy: " + p); } }
        }
        if (d.kind == Decision.Kind.COMBAT) for (int id : d.pieces) if (g.piece(id).otm) { bad++; System.out.println("on the move unit may battle: " + g.piece(id)); }
        for (Piece p : g.pieces) if (p.otm && !p.isLeader()) { if (march && p.moved > 0 && g.adjacentToEnemy(p.hex, p.side) && d.kind == Decision.Kind.MOVE) { bad++; System.out.println("march next to the enemy: " + p); } }
        int before = 0; for (Piece p : g.pieces) if (p.otm) before++;
        RandomPlayer.step(g, r);
        int after = 0; for (Piece p : g.pieces) if (p.otm) { after++; if (p.moved > 0) moved++; }
        if (after > before) ordered += after - before;
      }
      Game copy = Game.replay(g.scenario, g.encodedHistory());
      if (!copy.log().equals(g.log())) { bad++; System.out.println(code + " replay differs, seed " + seed); }
    }
    System.out.println("on the move: offers " + offers + ", units ordered " + ordered + ", move steps " + moved + ", problems " + bad);
    if (bad > 0 || offers == 0 || ordered == 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

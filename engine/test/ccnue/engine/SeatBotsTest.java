// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/** Seat bots: 6- and 8-player games finish, replay, play the same with 1 thread as with 4, and every seat takes part. */
public class SeatBotsTest {
  public static void main(String[] a) {
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("EPIC21")) text = t;
    int bad = 0;
    for (int players : new int[] { 6, 8 }) {
      Set<String> opts = new LinkedHashSet<>(Arrays.asList("DECK:GMT90", Dispatches.OPT, "PLAYERS:" + players));
      Game g; SeatBots.Stats st;
      try (SeatBots b = new SeatBots(3, 4)) { g = SeatSoak.play(text, opts, 3, b); st = b.stats; }
      Game one; try (SeatBots b = new SeatBots(3, 1)) { one = SeatSoak.play(text, opts, 3, b); }
      if (g.phase() != Game.Phase.OVER) { bad++; System.out.println(players + " players: the game did not finish"); }
      if (!one.log().equals(g.log())) { bad++; System.out.println(players + " players: 1 thread and 4 threads differ"); }
      if (!Game.replay(Scenario.parse(text), g.encodedHistory()).log().equals(g.log())) { bad++; System.out.println(players + " players: replay differs"); }
      for (Side s : Side.values()) for (String seat : g.seats(s)) if (st.bySeat.getOrDefault(s + ":" + seat, 0) == 0) { bad++; System.out.println(players + " players: " + s + " " + seat + " never acted"); }
      if (st.dspPrepared == 0 || st.dspRead == 0) { bad++; System.out.println(players + " players: no Dispatches sent or received"); }
      if (st.proposals == 0) { bad++; System.out.println(players + " players: no proposals"); }
      System.out.println(players + " players: " + st.bySeat + ", proposals " + st.proposals + ", stale " + st.stale + ", Dispatches " + st.dspPrepared + "/" + st.dspRead + ", refused " + st.refused);
    }
    System.out.println("seat bots: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

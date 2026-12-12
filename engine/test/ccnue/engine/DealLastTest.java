// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * DEAL_LAST (Mark, 19 Nov 2026: "Don't deal cards until after the Mother Russia roll has been applied - or various start
 * game tokens allocated in the case of Epic / GB"): in a new game no Command card is in a hand, on the Courier Rack or
 * in a Corps Commander's hand until the counters are handed out and the Mother Russia roll is done; then they are all
 * dealt, and the game plays on. Games begun before it deal at the start, as they did.
 */
public class DealLastTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static int cards(Game g) {
    int n = g.rack.size();
    for (Side s : Side.values()) { n += g.hands.get(s).size(); Map<Flank, List<Card>> m = g.corpsHands.get(s); if (m != null) for (List<Card> h : m.values()) n += h.size(); }
    return n;
  }
  static int first(Game g, String prefix) { int i = 0; for (ccue.engine.Msg m : g.logMsgs()) { if (m.key.startsWith(prefix)) return i; i++; } return -1; }

  public static void main(String[] a) {
    Map<String, String> sc = new HashMap<>();
    for (String t : Scenario.builtIn()) { String c = Scenario.parse(t).code; if (c.equals("EPIC01") || c.equals("GB01") || c.equals("BH09")) sc.put(c, t); }
    String[][] runs = { { "plain", "BH09", "" }, { "EPIC 2", "EPIC01", "" }, { "EPIC 6", "EPIC01", "PLAYERS:6" }, { "EPIC 8", "EPIC01", "PLAYERS:8" }, { "GB 8", "GB01", "PLAYERS:8" }, { "GB two boards 4", "GB01", "PLAYERS:4,GBP:MCG" } };
    for (String[] run : runs) for (long seed = 1; seed <= 4; seed++) for (boolean old : new boolean[] { false, true }) {
      boolean was = Game.legacyStart; Game.legacyStart = old;
      Game g;
      try {
        g = new Game(Scenario.parse(sc.get(run[1])), new Random(seed));
        Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90")); for (String x : run[2].split(",")) if (!x.isEmpty()) o.add(x);
        g.start(o);
      } finally { Game.legacyStart = was; }
      String w = run[0] + " seed " + seed + (old ? " (old game)" : "");
      if (old) { check(cards(g) > 0, w + ": dealt at the start"); continue; }
      check(g.option(Game.DEAL_LAST) && g.dealDeferred, w + ": the deal waits");
      check(cards(g) == 0, w + ": no card before the counters and Mother Russia (" + cards(g) + ")");
      Random r = new Random(seed);
      for (int i = 0; i < 400 && g.dealDeferred; i++) { check(cards(g) == 0, w + ": a card before the deal"); RandomPlayer.step(g, r); }
      check(!g.dealDeferred && cards(g) > 0, w + ": dealt once the pre-battle steps are done");
      int mr = first(g, "log.motherRussia"), dealt = first(g, "log.handsDealt");
      check(mr >= 0 && dealt > mr, w + ": Mother Russia (" + mr + ") before the deal (" + dealt + ")");
      try { for (int i = 0; i < 300 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r); check(true, w); }
      catch (RuntimeException e) { check(false, w + ": " + e); }
    }
    System.out.println(fail == 0 ? "DealLastTest ALL OK (" + pass + ")" : "DealLastTest FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }
}

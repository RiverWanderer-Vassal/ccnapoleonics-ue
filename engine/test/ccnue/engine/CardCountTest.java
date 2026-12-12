// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * The bots count cards (Mark, 12 Nov 2026: perfect awareness of their own cards and of the cards the other player
 * could hold). The look-ahead fills the other hand only from cards it has not seen (the draw deck, that hand, the
 * Square Tracks), never from the discards: with every First Strike discarded since the last reshuffle, no sample may
 * hold one; with one still unseen, some samples must. Run: java -cp <classes> ccnue.engine.CardCountTest (ALL OK).
 */
public final class CardCountTest {
  public static void main(String[] a) {
    int fails = 0;
    Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals("B001")) sc = q; }
    Game g = new Game(sc, new Random(11)); g.start(new LinkedHashSet<>());
    Side me = g.decision().side, o = me.other();
    ccue.ai.Search<Game, Action> ad = new LookaheadBot(0, null).adapter();
    for (boolean allGone : new boolean[] { true, false }) {
      Game c = GameCopy.copy(g, new Random(1));
      // every First Strike out of the unseen pool into the discards (or all but one, left in the deck)
      List<Card> fs = new ArrayList<>();
      for (Iterator<Card> it = c.deck.iterator(); it.hasNext();) { Card k = it.next(); if (k == Card.FIRST_STRIKE) { fs.add(k); it.remove(); } }
      for (Iterator<Card> it = c.hands.get(o).iterator(); it.hasNext();) { Card k = it.next(); if (k == Card.FIRST_STRIKE) { fs.add(k); it.remove(); c.hands.get(o).add(c.deck.remove(0)); break; } }
      if (fs.isEmpty()) { System.out.println("FAIL  no First Strike in the deck to move"); fails++; break; }
      if (!allGone) c.deck.add(fs.remove(0));
      c.discard.addAll(fs);
      int with = 0, n = 300;
      for (int i = 0; i < n; i++) if (ad.sample(c, me, new Random(i)).hands.get(o).contains(Card.FIRST_STRIKE)) with++;
      boolean ok = allGone ? with == 0 : with > 0;
      System.out.println((ok ? "ok    " : "FAIL  ") + (allGone ? "every First Strike discarded: " : "one First Strike unseen: ") + with + " of " + n + " sampled hands hold one");
      if (!ok) fails++;
    }
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }
}

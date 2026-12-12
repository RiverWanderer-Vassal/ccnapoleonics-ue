// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/** LboClickCheck's battlefield (Fix1111cTest's): its hands are set here, in the engine's package. */
public final class LboClickSetup {
  private LboClickSetup() {}
  /** French Line Infantry in range of the Russians, Murat on Heavy Cavalry behind; Fire and Hold and Leader Bonus Orders
   *  in the French hands. old: a game begun before FIX_1111C. */
  public static Game game(boolean old) {
    String sc = "name: LboClick\nboard: 13 9\nside: TOP Russian RUSSIAN cards=5\nside: BOTTOM French FRENCH cards=5 first\ntactician: TOP 2\ntactician: BOTTOM 2\nbanners: 9\n"
        + "unit: BOTTOM FRENCH LN 6,6\nunit: BOTTOM FRENCH LN 8,6\nunit: BOTTOM FRENCH LN 10,6\nunit: BOTTOM FRENCH FA 4,6\nunit: BOTTOM FRENCH LN 2,6\nunit: BOTTOM FRENCH HC 5,8\nleader: BOTTOM FRENCH Murat 5,8\n"
        + "unit: TOP RUSSIAN LN 6,3\nunit: TOP RUSSIAN LN 9,3\nunit: TOP RUSSIAN LN 2,2\n";
    Game g = new Game(Scenario.parse(sc), new Random(7));
    g.start(new HashSet<>(Collections.singleton("DECK:GMT75")));
    if (old) g.options.remove(Game.FIX_1111C);
    g.hands.get(Side.BOTTOM).set(0, Card.FIRE_AND_HOLD);
    g.tacHands.get(Side.BOTTOM).clear(); g.tacOwner.get(Side.BOTTOM).clear();
    g.tacHands.get(Side.BOTTOM).add(Tactician.LEADER_BONUS_ORDERS); g.tacOwner.get(Side.BOTTOM).add("CIC");
    return g;
  }
}

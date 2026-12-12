// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;
import ccue.engine.Side;
import ccnue.engine.Types.*;

/** Steering (the v4 turn reader, Mark 6 Dec 2026): the dice and cards a classic log has go into the game in place of
 *  random ones, are recorded in its actions, and the history replays the same without the log. Unsteered games are as
 *  before. */
public class SteerTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static String state(Game g) {
    StringBuilder b = new StringBuilder(g.phase() + " " + g.active() + " " + g.turn);
    for (Piece p : g.pieces) b.append('|').append(p.id).append(p.hex).append(':').append(p.blocks).append(p.gone ? "x" : "");
    for (Side s : Side.values()) b.append('|').append(s).append(g.hands.get(s)).append(g.banners(s));
    return b.toString();
  }
  public static void main(String[] a) {
    for (int seed = 1; seed <= 6; seed++) {
      Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(seed));
      g.start(new TreeSet<>(Arrays.asList("DECK:GMT90")));
      // every die an Infantry symbol; the cards in turn through the lists
      int[] dice = new int[1];
      g.steerDie = () -> { dice[0]++; return Face.INFANTRY; };
      int[] k = new int[1];
      g.steerCard = () -> Card.values()[k[0]++ % Card.values().length];   // a card not in the deck: drawn at random
      g.steerTac = () -> Tactician.values()[k[0]++ % Tactician.values().length];
      Random r = new Random(seed);
      int steps = 0;
      try { for (; steps < 400 && g.phase() != Game.Phase.OVER; steps++) RandomPlayer.step(g, r); }
      catch (RuntimeException e) { check(false, "seed " + seed + " step " + steps + ": " + e); continue; }
      check(dice[0] > 0, "seed " + seed + ": dice steered");
      // replay without the hooks
      Game r2 = new Game(Scenario.parse(Scenario.ROLICA), new Random(99));
      List<String> h = g.encodedHistory();
      try { for (String x : h) r2.applyRecorded(Action.decode(x)); }
      catch (RuntimeException e) { check(false, "seed " + seed + ": replay " + e); continue; }
      check(state(g).equals(state(r2)), "seed " + seed + ": the replay matches");
    }
    // unsteered: two games with one seed play the same (rand unchanged)
    Game x = new Game(Scenario.parse(Scenario.ROLICA), new Random(5)), y = new Game(Scenario.parse(Scenario.ROLICA), new Random(5));
    x.start(new TreeSet<>(Arrays.asList("DECK:GMT90"))); y.start(new TreeSet<>(Arrays.asList("DECK:GMT90")));
    Random rx = new Random(3), ry = new Random(3);
    for (int i = 0; i < 200 && x.phase() != Game.Phase.OVER; i++) { RandomPlayer.step(x, rx); RandomPlayer.step(y, ry); }
    check(state(x).equals(state(y)), "unsteered games unchanged");
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    if (fails > 0) System.exit(1);
  }
}

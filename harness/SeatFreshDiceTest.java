// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.*;
import java.util.*;

/**
 * 12 Days 0.1.523.3: in a battle of 6 or 8 players with Bernabotte, each computer commander works its step out on a copy of
 * the game (SeatBots.stepActions), whose dice never change, and the module played the step with the copy's dice: every
 * roll came out the same. The step is now played with dice made in the real game (#465).
 *   java -cp <build/mod>:<harness classes>:<vassal>/* ccnue.vassal.SeatFreshDiceTest [E605,GB07]
 */
public final class SeatFreshDiceTest {
  static int bad;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) bad++; }

  public static void main(String[] args) {
    System.setProperty("java.awt.headless", "true");
    String codes = args.length > 0 ? args[0] : "E605,GB07";
    for (String code : codes.split(",")) for (int players : new int[] { 6, 8 }) {
      Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(code)) sc = s; }
      if (sc == null) { check(false, code + ": in the library"); continue; }
      Set<String> opts = new TreeSet<>(Collections.singleton("PLAYERS:" + players));
      Game probe = new Game(sc, new Random(1)); try { probe.start(opts); } catch (RuntimeException e) { System.out.println("skip  " + code + " " + players + " players: " + e.getMessage()); continue; }
      if (probe.players() != players) { System.out.println("skip  " + code + ": no table of " + players); continue; }
      int withDice = 0, sameAsCopy = 0; Set<String> seeds = new HashSet<>();
      CCNUEModule m = new CCNUEModule();
      m.game = new Game(sc, new java.security.SecureRandom()); m.game.start(opts);
      try (SeatBots b = new SeatBots(11, 1)) {
        for (int round = 0; round < 400 && m.game.phase() != Game.Phase.OVER && withDice < 15; round++) {
          List<String> hist = m.game.encodedHistory();
          List<Action> acts = b.stepActions(Game.replay(sc, hist));   // as the module does for the computer's commanders
          if (acts.isEmpty()) break;
          for (Action x : acts) {
            int at = m.game.historySize();
            try { m.aiApply(x, "", m.game.decision().side); } catch (Throwable t) { /* no Vassal window here: the step is in the game by then */ }
            if (m.game.historySize() != at + 1) { try { m.game.apply(x.fresh()); } catch (RuntimeException e) { break; } }
            Action played = Action.decode(m.game.encodedHistory().get(at));
            if (played.seed() == null) continue;
            withDice++; seeds.add(played.seed());
            if (played.seed().equals(x.seed())) sameAsCopy++;
          }
        }
      }
      check(withDice >= 10, code + " " + players + " players: computer steps with dice played (" + withDice + ")");
      check(sameAsCopy == 0, code + " " + players + " players: none rolled with the copy's dice (" + sameAsCopy + " of " + withDice + " did)");
      check(seeds.size() == withDice, code + " " + players + " players: every roll different (" + seeds.size() + " different of " + withDice + ")");
    }
    System.out.println(bad == 0 ? "SeatFreshDiceTest ALL OK" : "SeatFreshDiceTest " + bad + " FAILED"); System.exit(bad == 0 ? 0 : 1);
  }
}

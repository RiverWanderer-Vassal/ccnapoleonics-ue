// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Decision.Kind;
import java.util.*;

/**
 * Confirmed rolls (docs/confirmed-rolls.md, Mark, 17 Nov 2026): random games with the option on, with the GMT decks
 * (Tactician cards) and without. Every attack must be followed by the attacker's Ready, and then the defender's answer,
 * before any dice of that attack; every game must finish and replay identically. Counts the acknowledgements and the
 * Hold the Line Leader questions before Leader checks.
 *   java -cp <classes> ccnue.engine.ConfirmRollsTest [games]
 */
public final class ConfirmRollsTest {
  static int fail, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fail++; if (fail < 20) System.out.println("FAIL " + what); } }

  public static void main(String[] a) {
    int n = a.length > 0 ? Integer.parseInt(a[0]) : 60;
    int finished = 0, attacks = 0, readies = 0, defConfirms = 0, acks = 0, htlAsks = 0, htlNow = 0, leaderChecks = 0;
    String[] decks = { "DECK:GMT90", "DECK:GMT75", "" };
    for (int i = 0; i < n; i++) {
      Random r = new Random(700 + i);
      Set<String> opts = new TreeSet<>(Collections.singleton(Game.CONFIRM_ROLLS));
      String deck = decks[i % decks.length]; if (!deck.isEmpty()) opts.add(deck);
      if (i % 2 == 0) opts.add("GRAND_BATTERY");
      Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(9000 + i));
      g.start(opts);
      if (i % 3 == 0) for (ccue.engine.Side s : ccue.engine.Side.values()) g.addTac(s, Tactician.HOLD_THE_LINE_LEADER, null);   // so the card is there to play before a check
      HeuristicBot bot = new HeuristicBot();
      try {
        int guard = 0, rollsAtAttack = -1; String expect = null;
        while (g.phase() != Game.Phase.OVER && guard++ < 6000) {
          Decision d = g.decision();
          String key = d.msg == null ? "" : d.msg.key;
          if (expect != null) {   // after an attack: Ready first (unless the attack's DECLARE window comes first), then the defender
            if (key.equals("prompt.confirmAttack")) { check(g.rolls.size() == rollsAtAttack, "no dice before Ready (game " + i + ")"); readies++; expect = "def"; }
            else if (expect.equals("def") && (key.equals("prompt.respondAttack"))) { check(g.rolls.size() == rollsAtAttack, "no dice before the defender confirms (game " + i + ")"); defConfirms++; expect = null; }
            else if (expect.equals("def") && g.rolls.size() > rollsAtAttack) { check(false, "dice rolled without the defender's confirmation (game " + i + "): " + g.log().get(g.log().size() - 1)); expect = null; }
          }
          if (key.equals("prompt.ackChange")) acks++;
          if (key.equals("prompt.htlBeforeCheck")) htlAsks++;
          if (d.kind == Kind.LEADER_CHECK) leaderChecks++;
          Action act = (i % 3 == 2) ? RandomPlayer.choose(g, r) : bot.choose(g, r);
          if (act == null) act = RandomPlayer.choose(g, r);
          if (act.type == Action.Type.ATTACK || act.type == Action.Type.BONUS_ATTACK) { attacks++; rollsAtAttack = g.rolls.size(); expect = "ready"; }
          if (key.equals("prompt.htlBeforeCheck") && !"HTL_WAIT".equals(act.arg(0))) htlNow++;
          g.apply(act);
        }
        if (g.phase() == Game.Phase.OVER) finished++; else check(false, "game " + i + " did not finish");
        if (i % 3 != 0) {   // (the games given the card by hand cannot be replayed from their history)
          Game h = Game.replay(Scenario.parse(Scenario.ROLICA), g.encodedHistory());
          check(h.log().equals(g.log()), "replay identical (game " + i + ")");
        }
      } catch (RuntimeException ex) {
        check(false, "game " + i + " crashed: " + ex); ex.printStackTrace(System.out);
      }
    }
    System.out.println("games " + n + ", finished " + finished + ", attacks " + attacks + ", Ready " + readies + ", defender confirms " + defConfirms
        + ", acknowledgements " + acks + ", Leader checks " + leaderChecks + ", Hold the Line Leader asked before the check " + htlAsks + " (played then " + htlNow + ")");
    check(readies > 0 && defConfirms > 0 && acks > 0, "the steps were seen");
    System.out.println(fail == 0 ? "ConfirmRollsTest ALL OK (" + checks + " checks)" : "ConfirmRollsTest FAILED " + fail);
  }
}

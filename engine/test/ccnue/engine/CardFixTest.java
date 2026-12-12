// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;
import ccue.engine.Side;
import ccnue.engine.Types.*;

/** The card fixes of the shakedown (Mark, 10 Nov 2026; option CARDS_2611, ELAN_WILD, RU_MI_DOWN), new games against legacy. */
public class CardFixTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static Game game(boolean fixed) {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(7));
    if (fixed) g.start(new TreeSet<>(Arrays.asList("DECK:GMT90")));
    else { Game.legacyStart = true; try { g.start(new TreeSet<>(Arrays.asList("DECK:GMT90"))); } finally { Game.legacyStart = false; } }
    return g;
  }
  public static void main(String[] a) {
    for (boolean fixed : new boolean[] { true, false }) {
      Game g = game(fixed);
      check(g.option(Combat.CARDS_2611) == fixed && g.option(Orders.ELAN_WILD) == fixed && g.option(Combat.RU_MI_DOWN) == fixed, "options " + fixed);
      g.effective = Card.PROBE_CENTER; g.played = Card.PROBE_CENTER;
      int lis = 0, ifl = 0;
      for (Piece p : g.pieces) {
        if (p.isLeader() || p.side != g.active() || p.arm() != Arm.INFANTRY) continue;
        p.ordered = true;
        if (p.type.is(Trait.LIGHT_INF)) {
          p.tac = Tactician.LIGHT_INFANTRY_SKIRMISH; lis++;
          for (int m = 2; m <= 3; m++) { p.moved = m; check(g.battleAllowedAfterMove(p) == fixed && Combat.rangedAllowed(g, p) == fixed, "Light Infantry Skirmish fires after " + m + " (" + fixed + ")"); }
        } else if (g.leaderAt(p.hex) != null) {
          p.tac = Tactician.INFANTRY_FORWARD_LEADER; ifl++;
          p.moved = 2; check(g.battleAllowedAfterMove(p) && Combat.rangedAllowed(g, p) == fixed, "Infantry Forward Leader: ranged after the extra hex (" + fixed + ")");
        }
        p.ordered = false; p.tac = null; p.moved = 0;
      }
      check(lis > 0 && ifl > 0, "cases found");
      // Leadership with no Leaders: 1 unit
      for (Piece p : g.pieces) if (p.isLeader() && p.side == g.active()) { p.gone = true; p.hex = null; }
      g.effective = Card.LEADERSHIP;
      check(Orders.typeLimitedFallback(g) == fixed, "Leadership with no Leaders orders 1 unit (" + fixed + ")");
    }
    // Élan: a flag orders a unit of any type
    for (boolean fixed : new boolean[] { true, false }) {
      Game g = game(fixed); g.elanInf = g.elanCav = g.elanArt = 0; g.elanLdr = 1;
      Piece inf = null; for (Piece p : g.pieces) if (!p.isLeader() && p.side == g.active() && p.arm() == Arm.INFANTRY) { inf = p; break; }
      check(Orders.elanFits(g, inf) == fixed, "Élan flag orders an infantry unit (" + fixed + ")");
    }
    // Russian Militia rounds down; the Suvorov variant's rounds up
    { Game g = game(true);
      check(Combat.roundsDown(g, Types.type(Nation.RUSSIAN, "MI", Collections.<String>emptyList())), "Russian Militia rounds down");
      check(!Combat.roundsDown(g, Types.type(Nation.RUSSIAN, "MI", Collections.singleton("SUVOROV"))), "Suvorov Militia rounds up"); }
    // the attacker's Cavalry Leader: one combat
    for (boolean fixed : new boolean[] { true, false }) {
      Game g = game(fixed); Piece cav = null;
      for (Piece p : g.pieces) if (!p.isLeader() && p.arm() == Arm.CAVALRY) { cav = p; break; }
      cav.tac = Tactician.CAVALRY_LEADER;
      int before = Tactics.extraDice(g, cav, true, true);
      Combat.spendAttackCard(g, cav);
      int after = Tactics.extraDice(g, cav, true, true);
      check(fixed ? after == 0 : after == before, "Cavalry Leader once (" + fixed + "): " + before + " then " + after);
    }
    // Counter-attack copying Élan: its end of turn
    for (boolean fixed : new boolean[] { true, false }) {
      Game g = game(fixed); g.played = Card.COUNTER_ATTACK; g.effective = Card.ELAN;
      check((g.endCard() == Card.ELAN) == fixed, "Counter-attack ends as the card it copies (" + fixed + ")");
    }
    System.out.println(fails == 0 ? "CardFixTest ALL OK (" + checks + " checks)" : "CardFixTest FAILURES: " + fails);
    if (fails > 0) System.exit(1);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * Dispatches (Community option DISPATCHES), GX01 Borodino with eight players:
 * <ul>
 * <li>prepared during the opposing side's turn only; Special Orders of 15 words at most; no more copies than the deck;</li>
 * <li>the Aide-de-Camp phase: own section received at once, next section next turn; used ones go back to the deck;</li>
 * <li>the Battlefield Council: activated, a Command card set aside and taken back at the end of the next turn; no
 *     Dispatches while it is in play;</li>
 * <li>random games with the option end or run on, and replay identically.</li>
 * </ul>
 */
public class DispatchesTest {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }
  static Scenario scen() { for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals("GX01")) return s; } throw new IllegalStateException(); }
  static Game game() {
    Game g = new Game(scen(), new Random(8));
    g.start(new HashSet<>(Arrays.asList("DECK:GMT90", "PLAYERS:8", Dispatches.OPT)));
    for (int i = 0; i < 400 && !(g.battleBegun && g.decision().kind == Decision.Kind.PLAY_CARD); i++) RandomPlayer.step(g, new Random(i));
    return g;
  }
  static boolean ok(Game g, String... args) { try { g.apply(new Action(Action.Type.SETTING, args)); return true; } catch (IllegalArgumentException e) { return false; } }
  /** Play on until the given side's turn has started (its Command card decision). */
  static void toTurnOf(Game g, Side s, Random r) {
    int t = g.turn();
    for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER && !(g.turn() > t && g.active() == s && g.phase() == Game.Phase.CARD); i++) RandomPlayer.step(g, r);
  }

  public static void main(String[] a) {
    Game g = game(); Random r = new Random(3);
    check(Dispatches.on(g), "Dispatches on with eight players");
    Side fr = g.active(), ru = fr.other();
    check(fr == Side.BOTTOM, "the French move first");
    check(Dispatches.cicAt(g, ru) == Board.Flank.CENTER, "the Russian marker in the centre");
    check(!ok(g, fr.name(), "DSP_PREP", "C", "ENGAGE", ""), "not on one's own turn");
    check(ok(g, ru.name(), "DSP_PREP", "C", "ENGAGE", "Semyanovskaya — infantry"), "the Russians prepare for the Centre during the French turn");
    check(ok(g, ru.name(), "DSP_PREP", "R", "ENGAGE", "Utitza"), "and for the Right");
    check(!ok(g, ru.name(), "DSP_PREP", "L", "ENGAGE", ""), "no third Engage (two copies)");
    check(!ok(g, ru.name(), "DSP_PREP", "L", "SPECIAL_ORDERS", "one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen"), "Special Orders: 16 words refused");
    check(ok(g, ru.name(), "DSP_PREP", "L", "SPECIAL_ORDERS", "Hold the Gorki Heights at all costs"), "Special Orders: 7 words");
    boolean logged = false; for (String l : g.log()) if (l.contains("— infantry") || l.contains("Gorki Heights at all")) logged = true;
    check(!logged, "the contents are not logged");
    toTurnOf(g, ru, r);
    check(Dispatches.received(g, ru, "C") != null, "own section: received at once");
    Dispatches.D right = null; for (Dispatches.D d : Dispatches.live(g, ru)) if (d.to.equals("R")) right = d;
    check(right != null && right.hops == 1, "the next section: upright on the boundary (" + (right == null ? "-" : right.hops) + ")");
    toTurnOf(g, fr, r);
    check(Dispatches.received(g, ru, "C") == null, "the used Dispatch is back in the deck");
    check(Dispatches.available(g, ru, Dispatches.Card.ENGAGE) == 1, "one Engage back (" + Dispatches.available(g, ru, Dispatches.Card.ENGAGE) + ")");
    toTurnOf(g, ru, r);
    check(Dispatches.received(g, ru, "R") != null, "the Right receives it next turn");
    // the Battlefield Council, to the Centre (his own section: at once)
    toTurnOf(g, fr, r);
    check(ok(g, ru.name(), "DSP_PREP", "C", "BATTLEFIELD_COUNCIL", ""), "the Council prepared");
    int hand = -1;
    int t = g.turn();
    for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER; i++) {
      Decision d = g.decision();
      if (d.kind == Decision.Kind.RESPOND && d.options.contains("COUNCIL_RETURN")) {
        check(d.side == ru && d.options.contains("COUNCIL_ACTIVATE"), "the Council asks the Russian Commander in Chief");
        hand = g.hands.get(ru).size();
        g.apply(new Action(Action.Type.RESPOND, "COUNCIL_ACTIVATE")); break;
      }
      RandomPlayer.step(g, r);
    }
    check(hand > 0 && g.hands.get(ru).size() == hand - 1, "activated: a Command card set aside");
    check(Dispatches.councilInPlay(g, ru) && "C".equals(Dispatches.councilWith(g, ru)), "in council with the Centre");
    toTurnOf(g, fr, r);
    check(!Dispatches.mayPrepare(g, ru), "no Dispatches while the Council is in play");
    toTurnOf(g, ru, r); toTurnOf(g, fr, r);
    check(!Dispatches.councilInPlay(g, ru) && Dispatches.mayPrepare(g, ru), "after the next Russian turn: over, Dispatches again");
    check(Game.replay(g.scenario, g.encodedHistory()).log().equals(g.log()), "the game replays identically");
    System.out.println("Dispatches: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

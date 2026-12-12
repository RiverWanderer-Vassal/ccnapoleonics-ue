// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Decision.Kind;
import ccue.engine.Msg;
import ccue.engine.Side;
import java.util.*;

/**
 * ROLL_FIRST (Mark, 23 Nov 2026, Wertingen [t4.1.104]: "The roll determines available orders. Allocating them is a
 * separate step", "And elan"): with Rally or Élan, Leader Unit Reform is offered after the roll, before the units are
 * chosen, never before the roll; an older game offers it before the roll as it did. Every game replays to the same history.
 * Run: java -cp &lt;classes&gt; ccnue.engine.RollFirstTest (ALL OK).
 */
public final class RollFirstTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static String text(String code) { for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) return t; throw new IllegalArgumentException(code); }
  static Game game(String code, long seed, boolean old) {
    Game g = new Game(Scenario.parse(text(code)), new Random(seed));
    Action st = Game.startAction(new TreeSet<>(Arrays.asList("DECK:GMT90"))); if (old) st.args.remove(Game.ROLL_FIRST);
    g.apply(st); return g;
  }
  static int rollsOf(Game g, String key) { int n = 0; for (Msg m : g.logMsgs()) if (key.equals(m.key)) n++; return n; }
  static boolean offersReform(Decision d) { if (d == null) return false; for (String o : d.options) if (o.startsWith("TAC:LEADER_UNIT_REFORM:")) return true; return false; }

  /** Plays at random until the side on turn may play card c with a unit Leader Unit Reform could restore; then plays it. */
  static void run(Card c, boolean old) {
    String what = (old ? "older game, " : "") + c.title;
    for (long seed = 1; seed < 600; seed++) {
      Game g = game("B001", seed, old); Random r = new Random(seed);
      for (int i = 0; i < 900; i++) {
        Decision d = g.decision(); if (d == null || d.kind == Kind.GAME_OVER) break;
        if (d.kind == Kind.PLAY_CARD && g.procs.isEmpty()) {
          Side s = g.active();
          boolean reformable = false; for (Piece p : g.own(s)) if (Tactics.reformable(g, p)) reformable = true;
          if (reformable && d.cards.contains(c)) {
            g.addTac(s, Tactician.LEADER_UNIT_REFORM, null);
            String key = c == Card.RALLY ? "log.rallyRolls" : "log.elanRolls";
            int before = rollsOf(g, key);
            g.apply(new Action(Action.Type.PLAY_CARD, c.name()));
            Decision w = g.decision();
            boolean rolled = rollsOf(g, key) > before;
            if (old) {
              check(!rolled && offersReform(w), what + ": Leader Unit Reform offered before the roll");
            } else {
              check(rolled, what + ": the dice are rolled first");
              check(offersReform(w) && w.msg != null && "prompt.tactician.AFTER_ROLL".equals(w.msg.key), what + ": then Leader Unit Reform is offered, before the units are chosen");
              String o = null; for (String x : w.options) if (x.startsWith("TAC:LEADER_UNIT_REFORM:")) { o = x; break; }
              g.apply(new Action(Action.Type.RESPOND, o));
              check(g.decision() != null && (g.decision().kind == Kind.SELECT_PIECE || g.decision().kind == Kind.RESPOND || g.decision().kind == Kind.MOVE || g.decision().kind == Kind.COMBAT), what + ": played, the units are then chosen (" + (g.decision() == null ? null : g.decision().kind) + ")");
            }
            return;
          }
        }
        RandomPlayer.step(g, r);
      }
    }
    check(false, what + ": a game where it could be played");
  }

  public static void main(String[] a) {
    run(Card.RALLY, false);
    run(Card.ELAN, false);
    run(Card.RALLY, true);
    run(Card.ELAN, true);
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    if (fails > 0) System.exit(1);
  }
}

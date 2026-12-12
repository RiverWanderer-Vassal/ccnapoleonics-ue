// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.ai.AiReply;

import ccnue.engine.Board.Hex;
import ccue.engine.Side;
import java.util.*;

/** Paste mode for outside AIs (#391): the reply reader, the position text, the numbered options and the plans. */
public final class AiTextTest {
  static int fails = 0, checks = 0;
  static void ok(boolean c, String what) { checks++; if (!c) { fails++; System.out.println("FAIL: " + what); } }

  public static void main(String[] a) {
    replies();
    neighbours();
    choices();
    plans();
    primer();
    System.out.println(fails == 0 ? "AiTextTest: ALL OK (" + checks + " checks)" : "AiTextTest: " + fails + " FAILED of " + checks);
    if (fails > 0) System.exit(1);
  }

  static void replies() {
    AiReply r = AiReply.parse("I think the best move is to fire.\n\n**CHOICE 3**\nREASON: softens the line before the charge");
    ok(r.ok() && r.choice == 3 && !r.isPlan(), "CHOICE inside prose and bold");
    ok(r.reason.equals("softens the line before the charge"), "REASON read: " + r.reason);
    r = AiReply.parse("```\nPLAN\n- CARD Probe Center\n- ORDER 5,7\n2. MOVE 5,7 -> 6,6\nATTACK 6,6 -> 6,5\n```\nREASON press the centre");
    ok(r.ok() && r.isPlan() && r.plan.size() == 4, "PLAN with bullets, numbering and fences: " + r.plan);
    ok(r.plan.get(2).equals("MOVE 5,7 -> 6,6"), "step cleaned: " + r.plan.get(2));
    ok(r.reason.equals("press the centre"), "plan reason");
    ok(!AiReply.parse("").ok(), "empty reply refused");
    ok(!AiReply.parse("I would attack on the left").ok(), "no CHOICE or PLAN refused");
    ok(AiReply.parse("choice: 12").choice == 12, "lower case and colon");
  }

  /** The primer's adjacency rule matches the board. */
  static void neighbours() {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(1)); g.start();
    Set<String> even = names(g.board.neighbours(Board.hex(5, 4))), odd = names(g.board.neighbours(Board.hex(5, 5)));
    ok(even.equals(new HashSet<>(Arrays.asList("4,4", "6,4", "5,3", "6,3", "5,5", "6,5"))), "even-row neighbours as the primer says: " + even);
    ok(odd.equals(new HashSet<>(Arrays.asList("4,5", "6,5", "4,4", "5,4", "4,6", "5,6"))), "odd-row neighbours as the primer says: " + odd);
  }
  static Set<String> names(List<Hex> l) { Set<String> s = new HashSet<>(); for (Hex h : l) s.add(h.toString()); return s; }

  /** Games where one side answers every decision by number from the listed options: every option is legal. */
  static void choices() {
    int decisions = 0, games = 0;
    for (long seed = 1; seed <= 12; seed++) {
      Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(seed)); g.start();
      Random r = new Random(seed * 31);
      for (int step = 0; step < 4000 && g.phase() != Game.Phase.OVER; step++) {
        Decision d = g.decision();
        if (d.side == Side.TOP) {
          String text = AiText.request(g, Side.TOP, step == 0);
          List<AiText.Option> opts = AiText.options(g);
          ok(!opts.isEmpty(), "options for " + d.kind);
          if (opts.isEmpty()) break;
          ok(text.contains("== DECISION ==") && text.contains("1. " + opts.get(0).text), "request lists the options");
          int n = 1 + r.nextInt(opts.size());
          AiReply rep = AiReply.parse("CHOICE " + n + "\nREASON test");
          try { g.apply(opts.get(rep.choice - 1).action); decisions++; }
          catch (RuntimeException ex) { ok(false, "option " + n + " of " + d.kind + " refused: " + opts.get(n - 1).text + ": " + ex.getMessage()); break; }
        } else RandomPlayer.step(g, r);
      }
      games++;
    }
    ok(decisions > 500, "many decisions answered by number: " + decisions);
    System.out.println("  choices: " + games + " games, " + decisions + " numbered answers, all legal");
  }

  /** A turn planned on a copy, written as PLAN lines, then played from the lines on the real game: the same actions. */
  static void plans() {
    int turns = 0, steps = 0;
    for (long seed = 1; seed <= 12; seed++) {
      Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(seed)); g.start();
      Random r = new Random(seed * 7);
      for (int step = 0; step < 3000 && g.phase() != Game.Phase.OVER; step++) {
        Decision d = g.decision();
        if (d.side == Side.TOP && d.kind == Decision.Kind.PLAY_CARD && turns < 60) {
          // plan the card, orders and moves on a copy (no dice before the battles), and the first attack
          Game c = GameCopy.copy(g, new Random(seed));
          List<String> plan = new ArrayList<>(); List<String> expect = new ArrayList<>();
          while (c.phase() != Game.Phase.OVER && c.decision().side == Side.TOP && AiText.PLAN_KINDS.contains(c.decision().kind) && c.decision().kind != Decision.Kind.ORDER_SECTION) {
            Decision cd = c.decision();
            List<AiText.Option> opts = AiText.options(c);
            AiText.Option o = opts.get(r.nextInt(opts.size()));
            String line = AiText.line(c, o.action);
            if (line == null) break;
            plan.add(line); expect.add(o.action.core());
            c.apply(o.action);
            if (cd.kind == Decision.Kind.COMBAT) break;   // stop at the first battle: dice differ between the copy and the game
          }
          // play it from the lines
          Deque<String> q = new ArrayDeque<>(plan); List<String> got = new ArrayList<>();
          while (!q.isEmpty() && g.decision().side == Side.TOP) {
            AiText.Step s = AiText.step(g, q.peek());
            if (s.problem != null) { ok(false, "plan stopped: " + s.problem + " at " + q.peek() + " plan " + plan); break; }
            if (s.action == null) { if (s.consumed) q.poll(); else break; continue; }
            g.apply(s.action); got.add(s.action.core()); if (s.consumed) q.poll(); steps++;
          }
          ok(got.equals(expect), "plan played as planned: " + plan + " got " + got + " expected " + expect);
          turns++;
        } else RandomPlayer.step(g, r);
      }
    }
    ok(turns > 40, "turns planned: " + turns);
    System.out.println("  plans: " + turns + " turns, " + steps + " steps played from PLAN lines");
  }

  static void primer() {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(1)); g.start();
    String p = AiText.primer(g);
    ok(p.contains("PRIMER FOR AN AI PLAYER") || p.contains("THIS BATTLE"), "primer text present");
    ok(p.contains("THIS BATTLE") && p.contains("Victory Banners"), "battle and victory conditions in the primer");
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * The v4 profile's engine side (CCN 5.2 audit, fixes 5 and 6; Mark, 23 Nov 2026): light confirmations (with Confirmed
 * rolls the defender is asked only when he has something to decide) and standing instructions (SQUARE, RETIRE: ASK,
 * ALWAYS or NEVER; CARDS: ASK or NEVER), applied by the engine. Random games on Rolica, with and without the GMT decks;
 * every game must finish and replay identically.
 *   java -cp <classes> ccnue.engine.V4ProfileTest [games]
 */
public final class V4ProfileTest {
  static int fail, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fail++; if (fail < 20) System.out.println("FAIL " + what); } }

  public static void main(String[] a) {
    int n = a.length > 0 ? Integer.parseInt(a[0]) : 40;
    String[] decks = { "DECK:GMT90", "" };
    int lightDefAsks = 0, lightNoneOnly = 0, autoSquares = 0, squaresOffered = 0, neverSquareOffered = 0, cardsOffered = 0, readies = 0;
    // the settings themselves
    { Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(1)); g.start(new TreeSet<>());
      g.apply(new Action(Action.Type.SETTING, "TOP", "STANDING", "SQUARE", "ALWAYS"));
      check("ALWAYS".equals(g.standing(Side.TOP, "SQUARE")) && "ASK".equals(g.standing(Side.BOTTOM, "SQUARE")), "a standing instruction is set for its side only");
      g.apply(new Action(Action.Type.SETTING, "TOP", "STANDING", "SQUARE", "ASK"));
      check("ASK".equals(g.standing(Side.TOP, "SQUARE")), "ASK takes it back");
      boolean refused = false; try { g.apply(new Action(Action.Type.SETTING, "TOP", "STANDING", "CARDS", "ALWAYS")); } catch (RuntimeException ex) { refused = true; }
      check(refused, "CARDS cannot be ALWAYS");
      Game c = g.quickCopy(); check(c == null || "ASK".equals(c.standing(Side.TOP, "SQUARE")), "the copy has the same instructions"); }
    for (int i = 0; i < n; i++) {
      Random r = new Random(4100 + i);
      Set<String> opts = new TreeSet<>(Arrays.asList(Game.CONFIRM_ROLLS, Game.CONFIRM_LIGHT));
      String deck = decks[i % decks.length]; if (!deck.isEmpty()) opts.add(deck);
      Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(7100 + i));
      g.start(opts);
      // even games: the bottom side always squares and never plays reaction cards; odd: the bottom never squares
      List<Action> pre = new ArrayList<>();
      if (i % 2 == 0) { pre.add(new Action(Action.Type.SETTING, "BOTTOM", "STANDING", "SQUARE", "ALWAYS")); pre.add(new Action(Action.Type.SETTING, "BOTTOM", "STANDING", "CARDS", "NEVER")); }
      else pre.add(new Action(Action.Type.SETTING, "BOTTOM", "STANDING", "SQUARE", "NEVER"));
      for (Action x : pre) g.apply(x);
      HeuristicBot bot = new HeuristicBot();
      try {
        int guard = 0;
        while (g.phase() != Game.Phase.OVER && guard++ < 6000) {
          Decision d = g.decision();
          String key = d.msg == null ? "" : d.msg.key;
          if (key.equals("prompt.confirmAttack")) readies++;
          if (key.equals("prompt.respondAttack")) {
            lightDefAsks++;
            boolean onlyNone = true; for (String o : d.options) if (!o.startsWith("NONE")) onlyNone = false;
            if (onlyNone && !d.options.contains("NONE:NEXT")) { lightNoneOnly++; check(false, "light confirmations: the defender asked with nothing to decide (game " + i + ")"); }
            if (d.side == Side.BOTTOM && d.options.contains("SQUARE")) { squaresOffered++; if (i % 2 == 1) neverSquareOffered++; if (i % 2 == 0) check(false, "SQUARE ALWAYS: the square asked about (game " + i + ")"); }
            if (d.side == Side.BOTTOM && i % 2 == 0) for (String o : d.options) if (o.startsWith("TAC:") || o.equals("FIRST_STRIKE")) cardsOffered++;
          }
          Action act = (i % 3 == 2) ? RandomPlayer.choose(g, r) : bot.choose(g, r);
          if (act == null) act = RandomPlayer.choose(g, r);
          g.apply(act);
        }
        for (ccue.engine.Msg m : g.logMsgs()) if (m.key.startsWith("log.standingUsed.")) autoSquares++;
        check(g.phase() == Game.Phase.OVER, "game " + i + " finished");
        Game h = Game.replay(Scenario.parse(Scenario.ROLICA), g.encodedHistory());
        check(h.log().equals(g.log()), "replay identical (game " + i + ")");
      } catch (RuntimeException ex) {
        check(false, "game " + i + " crashed: " + ex); ex.printStackTrace(System.out);
      }
    }
    check(neverSquareOffered == 0, "SQUARE NEVER: never offered (" + neverSquareOffered + ")");
    check(cardsOffered == 0, "CARDS NEVER: no reaction card offered (" + cardsOffered + ")");
    check(readies > 0, "the attacker's Ready is still asked");
    check(autoSquares > 0, "SQUARE ALWAYS was used");
    System.out.println("games " + n + ", Ready " + readies + ", defender asked " + lightDefAsks + " (with nothing to decide " + lightNoneOnly + "), squares made by standing instruction " + autoSquares);
    System.out.println(fail == 0 ? "V4ProfileTest ALL OK (" + checks + " checks)" : "V4ProfileTest FAILED " + fail);
  }
}

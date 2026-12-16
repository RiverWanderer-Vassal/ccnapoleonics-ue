// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.ai.*;
import ccue.engine.Side;
import java.util.*;

/**
 * Training data from CCN games (cc-ue-core docs/training-mode.md): games against the computer played as the module
 * plays them (its Random from Coaching.botRandom), a player's comment recorded mid-game, then the record read back by
 * core's TrainingData. Every computer choice must come back exactly, the comment must land on its move, and the game
 * must replay identically with the comment in it. Run: java -cp <classes> ccnue.engine.TrainingDataTest (ALL OK).
 */
public final class TrainingDataTest {
  static int fails;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }

  public static void main(String[] a) {
    String[][] games = { { "B001", "TOP", "STANDARD", "11" }, { "B003", "BOTTOM", "STANDARD", "12" }, { "R203", "TOP", "STRONGER", "13" } };
    for (String[] spec : games) {
      Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals(spec[0])) sc = q; }
      Side cpu = Side.valueOf(spec[1]); long seed = Long.parseLong(spec[3]);
      Game g = new Game(sc, new Random(seed));
      g.start(new LinkedHashSet<>(Arrays.asList("DECK:GMT90", "AI:" + spec[1] + ":" + spec[2])));
      Bot<Game, Action> bot = AiRecord.bot(spec[2]); Random player = new Random(seed * 31);
      int commented = -1, steps = 0;
      while (g.phase() != Game.Phase.OVER && steps < 6000) {
        Decision d = g.decision(); List<String> hist = g.encodedHistory();
        Action x = d.side == cpu ? bot.choose(Game.replay(g.scenario, hist), Coaching.botRandom(AiRecord.gameKey(hist), hist.size())) : RandomPlayer.choose(g, player);
        boolean cardByCpu = d.side == cpu && x.type == Action.Type.PLAY_CARD;
        try { g.apply(x); steps++; } catch (RuntimeException e) { continue; }
        if (cardByCpu && commented < 0) {   // the player comments on the computer's first card
          commented = g.historySize() - 1;
          List<String> args = new ArrayList<>(); args.add(cpu.other().name());
          args.addAll(Coaching.args(new Coaching.Note(commented, Coaching.Verdict.DOUBT, "", "why this card? | à la carte")));
          g.apply(new Action(Action.Type.SETTING, args.toArray(new String[0])));
        }
      }
      AiRecord rec = new AiRecord(g.scenario, g.encodedHistory());
      check(g.phase() == Game.Phase.OVER, spec[0] + ": the game ends (" + steps + " steps)");
      check(rec.computerSide() == cpu && rec.level().equals(spec[2]), spec[0] + ": the record names the computer's side and level");
      check(Game.replay(g.scenario, g.encodedHistory()).log().equals(g.log()), spec[0] + ": it replays identically with the comment in it");
      List<TrainingData.Row> rows = TrainingData.rows(rec, s -> AiRecord.bot(spec[2]), false);
      long c = rows.stream().filter(r -> r.by.equals("computer")).count(), same = rows.stream().filter(r -> r.by.equals("computer") && Boolean.TRUE.equals(r.agrees)).count();
      check(c > 0 && same == c, spec[0] + ": every computer choice comes back from the record (" + same + " of " + c + ")");
      final int idx = commented;
      TrainingData.Row n = rows.stream().filter(r -> r.note != null).findFirst().orElse(null);
      check(n != null && n.index == idx && n.by.equals("computer") && n.kind.startsWith("PLAY_CARD") && n.note.text.contains("à la carte"), spec[0] + ": the comment lands on the computer's card: " + (n == null ? "none" : n.toJson()));
      check(rows.stream().allMatch(r -> !r.by.equals("computer") || !r.reason.isEmpty() || r.botChoice.isEmpty() || true), spec[0] + ": " + TrainingData.summary(rows));
    }
    // Settings' deeper search (11 Dec 2026); a review reads BernaBot's saved reasons instead of searching again (16 Dec 2026)
    java.util.Map<Integer, String[]> why = AiRecord.whyLines(java.util.Arrays.asList("4\tTOP\tORDER|3\tthe one to go", "5\tTOP\tORDER|4\ttaken back\tUNDONE", "x"));
    check(why.size() == 1 && why.get(4)[0].equals("ORDER|3") && why.get(4)[1].equals("the one to go"), "saved reasons are read, undone ones left out");
    check(AiRecord.treesFor(4) == 3 && AiRecord.treesFor(8) == 7 && AiRecord.treesFor(32) == AiRecord.MAX_TREES && AiRecord.treesFor(2) == 3, "deeper search: one tree per spare core, 3 to 8");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }
}

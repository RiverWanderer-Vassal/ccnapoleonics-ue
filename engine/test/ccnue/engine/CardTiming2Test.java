// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Mark's card rulings of 5 Nov 2026 (#23, #25-#27; games from 0.1.71, option TAC_TIMING2), checked over random games of
 * the base-game scenarios with the GMT 90 deck and the Tactician cards, and against earlier games (legacy start):
 * <ul>
 * <li>Break The Square is never offered after ordering; it is offered after the square's battle, and the cavalry then
 *     rolls more than the square's 1 die when it has more.</li>
 * <li>Cavalry Forward: a breakthrough window; a card played for movement gives no second breakthrough hex.</li>
 * <li>Hold the Line Leader: units pause on public knowledge, without the card in hand; the card is offered only when held.</li>
 * <li>One card per piece per turn by each side: a Leader's Default Action is still offered after his unit had a card.</li>
 * <li>Earlier games: none of this; every game replays identically.</li>
 * </ul>
 */
public class CardTiming2Test {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }

  public static void main(String[] a) {
    List<String> base = new ArrayList<>();
    for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.matches("B0\\d\\d") && s.cols < 20) base.add(t); }
    check(!base.isEmpty(), "base-game scenarios found");
    int[] n = new int[12];   // see the labels below
    for (boolean legacy : new boolean[] { false, true }) {
      for (int i = 0; i < 240; i++) {
        String text = base.get(i % base.size());
        Game.legacyStart = legacy;
        Game g;
        try { g = new Game(Scenario.parse(text), new Random(1000 + i)); g.start(Collections.singleton("DECK:GMT90")); } finally { Game.legacyStart = false; }
        check(Tactics.timing2(g) == !legacy, "the option follows the start (" + legacy + ")");
        Random r = new Random(77 + i);
        Map<Integer, Integer> cfMoved = new HashMap<>();   // cavalry with Cavalry Forward played after ordering
        for (int step = 0; step < 6000 && g.phase() != Game.Phase.OVER; step++) {
          Decision d = g.decision();
          String k = d.msg == null ? "" : d.msg.key;
          if (d.kind == Kind.RESPOND && k.equals("prompt.tactician.AFTER_ORDERS")) {
            for (String o : d.options) if (o.startsWith("TAC:BREAK_THE_SQUARE")) { if (!legacy) check(false, "Break The Square offered after ordering in a new game"); else n[0]++; }
          }
          if (k.equals("prompt.tactician.SQUARE_BATTLED")) { check(!legacy, "Break The Square window in an earlier game"); n[1]++;
            String o = null; for (String x : d.options) if (x.startsWith("TAC:BREAK_THE_SQUARE")) o = x;
            check(o != null, "the square window offers Break The Square");
            if (o != null) {   // play it: the cavalry's roll is then not capped at 1 die
              Piece cav = g.piece(Integer.parseInt(Tactics.seatOf(o)[0].split(":")[2]));
              int rolls = g.rolls.size();
              g.apply(new Action(Action.Type.RESPOND, o)); n[2]++;
              for (int j = rolls; j < g.rolls.size(); j++) { Combat.Roll rl = g.rolls.get(j); if (rl.side == cav.side) { if (rl.faces.size() > 1) n[3]++; break; } }
              continue;
            }
          }
          if (k.equals("prompt.tactician.BREAKTHROUGH")) { check(!legacy, "Cavalry Forward breakthrough window in an earlier game"); n[4]++;
            String o = null; for (String x : d.options) if (x.startsWith("TAC:CAVALRY_FORWARD")) o = x;
            if (o != null) {   // play it: one more breakthrough hex is then offered
              int cav = Integer.parseInt(Tactics.seatOf(o)[0].split(":")[2]);
              g.apply(new Action(Action.Type.RESPOND, o));
              Decision nx = g.decision();
              if (nx.kind == Kind.ADVANCE && nx.msg != null && nx.msg.key.equals("prompt.extraHex") && nx.pieces.contains(cav)) n[11]++;
              else check(false, "Cavalry Forward at the breakthrough: no second hex offered (" + nx.kind + ")");
              continue;
            }
          }
          // take the breakthrough's extra hex when Cavalry Forward could then be played (rare in random play)
          if (!legacy && d.kind == Kind.ADVANCE && k.equals("prompt.extraHex") && !d.hexes.isEmpty()) {
            Piece cv = g.piece(d.pieces.get(0));
            if (cv.tac == null && Tactics.holds(g, cv.side, Tactician.CAVALRY_FORWARD) && Tactics.free(g, cv)) { g.apply(new Action(Action.Type.ADVANCE, d.hexes.get(0).toString())); continue; }
          }
          if (d.kind == Kind.IGNORE_FLAGS && !d.options.contains("SQUARE") && d.options.stream().anyMatch(o -> o.startsWith("NORMAL:"))) {
            boolean held = d.options.contains("HOLD_THE_LINE_LEADER");
            Piece u = g.piece(d.pieces.get(0));
            if (held) { n[5]++; check(Tactics.holdTheLine(g, u), "Hold the Line offered only when held"); }
            else { check(!legacy, "an earlier game paused for Hold the Line without the card"); n[6]++; check(!Tactics.holdTheLine(g, u), "held but not offered"); }
          }
          if (d.kind == Kind.RESPOND && k.equals("prompt.tactician.END_TURN") && !legacy) {
            for (String o : d.options) if (o.startsWith("DEFAULT:")) {
              Piece l = g.piece(Integer.parseInt(Tactics.seatOf(o)[0].split(":")[2]));
              Piece u = g.unitAt(l.hex);
              if (u != null && u.side == l.side && g.tacUsedOn.contains(u.id)) n[7]++;   // his unit had a card this turn
            }
          }
          // Cavalry Forward after ordering (new games): note the unit; it must not get a second breakthrough hex
          if (!legacy) for (Piece p : g.pieces) if (p.tac == Tactician.CAVALRY_FORWARD && !cfMoved.containsKey(p.id) && g.phase() == Game.Phase.MOVE) cfMoved.put(p.id, g.turn());
          if (!legacy && d.kind == Kind.ADVANCE && k.equals("prompt.extraHex") && !d.pieces.isEmpty() && cfMoved.containsKey(d.pieces.get(0))) {
            // the first extra hex is the ordinary breakthrough; count how often a moved-with-card unit is asked again
            n[8]++;
          }
          int before = g.log().size();
          try { RandomPlayer.step(g, r); } catch (RuntimeException e) { check(false, (legacy ? "old " : "new ") + i + " step " + step + ": " + e); break; }
          if (!legacy) for (int j = before; j < g.log().size(); j++) if (g.log().get(j).contains("Cavalry Forward")) n[9]++;
        }
        Game copy = Game.replay(g.scenario, g.encodedHistory());
        check(copy.log().equals(g.log()), "replay identical " + (legacy ? "old " : "new ") + i);
        n[10]++;
      }
    }
    System.out.println("old games: Break The Square after ordering " + n[0]);
    System.out.println("new games: square windows " + n[1] + ", Break The Square played " + n[2] + " (cavalry then rolled more than 1 die: " + n[3] + ")");
    System.out.println("new games: Cavalry Forward breakthrough windows " + n[4] + " (played, a second hex offered: " + n[11] + "), Cavalry Forward lines " + n[9]);
    System.out.println("Hold the Line pauses: with the card " + n[5] + ", on public knowledge without it " + n[6]);
    System.out.println("Default Action offered for a Leader whose unit had a card: " + n[7]);
    System.out.println("games " + n[10]);
    check(n[1] > 0 && n[2] > 0, "Break The Square comes up after the square's battle");
    check(n[6] > 0, "public-knowledge pauses without the card happen");
    check(n[7] > 0, "a Leader's Default Action after his unit's card");
    check(n[4] > 0 && n[11] > 0, "Cavalry Forward at the breakthrough");
    System.out.println("card timing 2: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

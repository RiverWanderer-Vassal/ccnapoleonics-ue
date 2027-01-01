// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import java.nio.file.*; import java.util.*;
/** Grand Battles with eight players (2025 rules and the first edition): random GB01 games run, replay identically, and every card orders only in its holder's section. */
public class GrandBattleTest {
  public static void main(String[] a) throws Exception {
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("GB01")) text = t;
    for (boolean first : new boolean[] { false, true }) { int games = 12;
    int bad = 0, own = 0, halves = 0, squares = 0, steps = 0, over = 0;
    for (long seed = 1; seed <= games; seed++) {
      Game g = new Game(Scenario.parse(text), new Random(seed));
      Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90", "PLAYERS:8")); if (first) o.add("GB1");
      if (seed % 2 == 0) o.add("GBCIC:C");
      if (first && seed % 3 != 0) { o.add("GB1_DICE"); o.add("GB1_TYPED"); }   // the first edition's set-up options (default on); every third game as printed   // six players: the CIC also plays the centre Corps Commander
      g.start(o);
      Random r = new Random(seed);
      for (int i = 0; i < 2500 && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.ORDER && g.epicIdx >= 0 && g.epicSeat != null) {
          Board.Flank f = GrandBattle.corps(g);
          for (int id : d.pieces) { Piece p = g.piece(id); if (!p.ordered && f != null && !g.board.flanks(p.hex, p.side).contains(f) && !(g.effective.isTakeCommand() && g.tcLeader != null)) { bad++; if (bad < 6) System.out.println("outside corps: " + g.effective + " " + g.epicSeat[g.epicIdx] + " " + p); } }
        }
        if (g.gbCicSeat() != null && g.phase() != Game.Phase.OVER) {   // the CIC's own part of the turn vs his Corps Commander seat
          boolean cic = g.cicRoleNow(g.active()), want = d.kind == Decision.Kind.PLAY_CARD || d.kind == Decision.Kind.ASSIGN || (d.kind == Decision.Kind.CHOOSE_CARD && (g.epicStage == 1 || "prompt.scout".equals(d.msg.key))) || "prompt.gbScoutGive".equals(d.msg.key);
          if (d.side == g.active() && cic != want && !d.msg.key.startsWith("prompt.extra.")) { bad++; if (bad < 6) System.out.println("CIC role " + cic + " at " + d); }
        }
        try { RandomPlayer.step(g, r); } catch (RuntimeException e) { bad++; System.out.println("seed " + seed + " step " + i + ": " + e + " at " + d); e.printStackTrace(); break; }
        steps++;
      }
      for (String l : g.log()) { if (l.contains("from his own hand") || l.contains(" instead of ")) own++; if (l.contains("plays") && l.contains("section.")) halves++; if (l.contains("forms square")) squares++; }
      if (g.phase() == Game.Phase.OVER) over++;
      Game copy = Game.replay(g.scenario, g.encodedHistory());
      if (!copy.log().equals(g.log())) { bad++; System.out.println("replay differs, seed " + seed); }
    }
    System.out.println("GB games " + games + (first ? " (1st ed)" : "") + ": finished " + over + ", steps " + steps + ", own-hand plays " + own + ", half choices " + halves + ", squares " + squares + ", problems " + bad);
    if (bad > 0) System.exit(1); }
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

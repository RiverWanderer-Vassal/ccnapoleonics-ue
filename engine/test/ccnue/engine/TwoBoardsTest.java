// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/** Grand Battle boards for 2 and 4 players: McGilchrist's two boards (each card orders only on its board, a Section card
 *  in that section of it) and GG's three wide sections (EPIC rules); random GB01 games run and replay identically. */
public class TwoBoardsTest {
  public static void main(String[] a) {
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("GB01")) text = t;
    int bad = 0;
    for (String fmt : new String[] { "MCG", "GG" }) for (int players : new int[] { 2, 4 }) {
      int steps = 0, boardsChosen = 0, subCards = 0, checked = 0;
      for (long seed = 1; seed <= 8; seed++) {
        Game g = new Game(Scenario.parse(text), new Random(seed));
        Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90", "GBP:" + fmt)); if (players == 4) o.add("PLAYERS:4");
        g.start(o);
        Random r = new Random(seed);
        for (int i = 0; i < 2000 && g.phase() != Game.Phase.OVER; i++) {
          Decision d = g.decision();
          if (fmt.equals("MCG") && d.kind == Decision.Kind.ORDER && g.epicBoard != null && g.epicIdx >= 0 && !(g.effective.isTakeCommand() && g.tcLeader != null)) {
            int b = TwoBoards.current(g);
            for (int id : d.pieces) { Piece p = g.piece(id); if (p.ordered) continue; checked++;
              if (!TwoBoards.onBoard(g.board, p.hex, p.side, b)) { bad++; if (bad < 6) System.out.println(fmt + players + ": " + g.effective + " on board " + b + " offers " + p); }
              Board.Flank s = Epic.sectionOf(g.effective);
              if (s != null && !TwoBoards.flanks(g.board, p.hex, p.side, b).contains(s)) { bad++; if (bad < 6) System.out.println(fmt + players + ": " + g.effective + " offers " + p + " outside " + s + " of board " + b); }
            }
          }
          if (d.msg != null && (d.msg.key.equals("prompt.mcgBoards") || d.msg.key.equals("prompt.mcgBoardOne"))) boardsChosen++;
          if (d.msg != null && d.msg.key.equals("prompt.mcgSubCard")) subCards++;
          try { RandomPlayer.step(g, r); } catch (RuntimeException e) { bad++; System.out.println(fmt + players + " seed " + seed + " step " + i + ": " + e + " at " + d); e.printStackTrace(System.out); break; }
          steps++;
        }
        Game copy = Game.replay(g.scenario, g.encodedHistory());
        if (!copy.log().equals(g.log())) { bad++; System.out.println(fmt + players + ": replay differs, seed " + seed); }
      }
      System.out.println(fmt + " " + players + " players: steps " + steps + ", board choices " + boardsChosen + ", sub-commander cards " + subCards + ", orders checked " + checked);
      if (fmt.equals("MCG") && (checked == 0 || (players == 2 && boardsChosen == 0) || (players == 4 && subCards == 0))) bad++;
    }
    System.out.println("two boards: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

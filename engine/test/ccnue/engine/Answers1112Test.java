// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * Mark's answers of 12 Nov 2026 (open questions page, ANSWERS_1112): A311's Schloss is a Castle tile in new games and
 * stays a town in games begun before (Q105); the book map's spellings and R216's commander (Q103, Q107).
 * Run: java -cp <classes> ccnue.engine.Answers1112Test (ALL OK).
 */
public final class Answers1112Test {
  static int fails;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  static Scenario scen(String code) { for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(code)) return s; } throw new IllegalStateException(code); }
  public static void main(String[] a) {
    Game g = new Game(scen("A311"), new Random(1)); g.start(new LinkedHashSet<>());
    check(g.board.tile(Board.hex(5, 4)) == Board.Terrain.CASTLE && g.board.terrain(Board.hex(5, 4)) == Board.Terrain.CHURCH, "A311 new game: the Schloss is a Castle, with a Church's rules");
    check(g.board.tile(Board.hex(7, 5)) == Board.Terrain.TOWN, "A311: Eggmühl still a town");
    List<String> h = new ArrayList<>(g.encodedHistory());
    String start = h.get(0);
    String old = start.replace("|ANSWERS_1112", "");
    check(!old.equals(start), "the start action carries ANSWERS_1112");
    Game o = Game.replay(scen("A311"), Collections.singletonList(old));
    check(o.board.tile(Board.hex(5, 4)) == Board.Terrain.TOWN, "A311 game begun before: the Schloss stays a town");
    check(scen("B003").name.equals("Vimeiro"), "B003 Vimeiro");
    check(scen("R216").commander.get(Side.TOP).equals("Kutuzov"), "R216 commander Kutuzov (Miloradovich before the SCEN_1123 source audit)");
    // Q132: a side the scenario calls "Allies" keeps that name: "The Allies' side wins"
    Scenario al = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if ("Allies".equals(q.sideName.get(Side.TOP)) || "Allies".equals(q.sideName.get(Side.BOTTOM))) { al = q; break; } }
    if (al != null) {
      Game ga = new Game(al, new Random(1)); Side as = "Allies".equals(al.sideName.get(Side.TOP)) ? Side.TOP : Side.BOTTOM;
      String w = Text.EN.render(ga, new ccue.engine.Msg("prompt.wins", as)), p = Text.EN.render(ga, new ccue.engine.Msg("log.playsFirstStrike", as));
      check(w.equals("The Allies' side wins") && p.equals("Allies plays First Strike."), al.code + ": " + w + " / " + p);
    } else check(false, "a scenario with an Allies side");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }
}

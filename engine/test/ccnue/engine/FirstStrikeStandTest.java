// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Types.*;
import java.util.*;
/**
 * FS_NO_STAND (Mark, 5 Dec 2026, P406 Halle v toganalper 1741a5 [t4.4.153]): the Prussian Line Infantry's +1 melee die
 * is for its own attack; battling first on a First Strike or Infantry Fight First card it rolls one die a block. Checked
 * on P406: a Prussian Line unit against an adjacent French unit, battling first (no +1), attacking (+1), and a game
 * begun without the rule (the +1, as games before 0.1.324 replay). Also: only the Prussian Line has such a bonus.
 * Prints ALL OK.
 */
public class FirstStrikeStandTest {
  public static void main(String[] a) throws Exception {
    List<String> problems = new ArrayList<>();
    String text = ccnue.results.CcnResults.scenarioText("P406");
    Game g = new Game(Scenario.parse(text), new Random(1));
    g.start(new LinkedHashSet<>(Arrays.asList("DECK:GMT75")));
    if (!g.option(Game.FS_NO_STAND)) problems.add("a new game does not take FS_NO_STAND");
    Piece ln = null; Piece fr = null;
    for (Piece p : g.pieces()) if (!p.isLeader() && p.type != null && p.type.nation == Nation.PRUSSIAN && p.type.code.equals("LN") && p.hex != null) { ln = p; break; }
    for (Piece p : g.pieces()) if (!p.isLeader() && p.type != null && p.type.nation == Nation.FRENCH && p.hex != null) { fr = p; break; }
    if (ln == null || fr == null) throw new IllegalStateException("no Prussian Line or French unit in P406");
    Board.Hex th = fr.hex;
    int first = Combat.dice(g, ln, ln.hex, th, fr, true, false, null, true);
    int attack = Combat.dice(g, ln, ln.hex, th, fr, true, true, null, false);
    int back = Combat.dice(g, ln, ln.hex, th, fr, true, false, null, false);
    int terrain = attack - (ln.blocks + 1);   // what the target's ground takes off, the same for all three
    if (first != ln.blocks + terrain) problems.add("battling first: " + first + " dice, want " + (ln.blocks + terrain) + " (no +1)");
    if (attack != ln.blocks + 1 + terrain) problems.add("attacking: " + attack + " dice, want " + (ln.blocks + 1 + terrain));
    if (back != attack) problems.add("battle back: " + back + " dice, want " + attack + " (unchanged)");
    g.options.remove(Game.FS_NO_STAND);
    int old = Combat.dice(g, ln, ln.hex, th, fr, true, false, null, true);
    if (old != attack) problems.add("without FS_NO_STAND battling first: " + old + " dice, want " + attack + " (as before)");
    // no other unit type loses a bonus this way
    for (UnitType t : Types.allTypes()) if (t.meleeMoved < 0 && t.melee > 0 && !(t.nation == Nation.PRUSSIAN && t.code.equals("LN"))) problems.add("also affected: " + t.nation + " " + t.code);
    System.out.println("first " + first + ", attack " + attack + ", battle back " + back + ", old rule first " + old);
    if (problems.isEmpty()) System.out.println("ALL OK"); else { for (String p : problems) System.out.println("FAIL " + p); System.exit(1); }
  }
}

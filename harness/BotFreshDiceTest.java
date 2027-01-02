// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.*;
import java.util.*;

/**
 * The computer's dice are made as its step is played, never before (Mark's two Marengo games, 2 Jan 2027: every roll
 * Bernabotte set off was the same, Cavalry, Infantry, Flag...). Its step is tried on a copy first ("does it end the
 * turn?"), whose dice never change, and applying an action writes its dice on it: the real game then used them.
 * 1. Trying a step leaves no dice on it. 2. A step that comes with dice on it (a team's bots work theirs out on a copy)
 * is played with new ones. 3. Two games played the same way by the module's own steps roll different dice.
 */
public final class BotFreshDiceTest {
  static int bad;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) bad++; }
  static String bare(Action a) { return a.fresh().encode(); }

  public static void main(String[] args) {
    System.setProperty("java.awt.headless", "true");
    Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals("B001")) sc = s; }
    // 1. every step of a battle tried as the module does
    Game g = new Game(sc, new Random(5)); g.start(Collections.emptySet()); HeuristicBot bot = new HeuristicBot(); Random r = new Random(7);
    int tried = 0, marked = 0, rolled = 0;
    while (g.phase() != Game.Phase.OVER && g.historySize() < 250 && g.decision() != null) {
      Action a = bot.choose(Game.replay(sc, g.encodedHistory()), r); String before = bare(a);
      CCNUEModule.endsTurn(sc, g.encodedHistory(), a, Collections.emptyList()); tried++;
      if (a.seed() != null || !a.encode().equals(before)) marked++;
      Action real = a.fresh(); try { g.apply(real); } catch (RuntimeException e) { RandomPlayer.step(g, r); continue; } if (real.seed() != null) rolled++;
    }
    check(tried > 100 && rolled > 20, "a battle's steps tried: " + tried + ", with dice or cards " + rolled);
    check(marked == 0, "no step carries dice from the trial (" + marked + " did)");
    // 2. and 3. the module's own way of playing the computer's step, twice from the same point
    List<String> h = g.encodedHistory(); int at = -1;
    for (int i = 1; i < h.size() && at < 0; i++) if (h.get(i).startsWith("ATTACK") && Action.decode(h.get(i)).seed() != null) at = i;
    check(at > 0, "an attack with dice found");
    Set<String> seeds = new HashSet<>();
    String old = Action.decode(h.get(at)).seed();
    for (int k = 0; k < 2; k++) {
      CCNUEModule m = new CCNUEModule(); m.game = Game.replay(sc, h.subList(0, at), new java.security.SecureRandom());
      try { m.aiApply(Action.decode(h.get(at)), "", m.game.decision().side); } catch (Throwable t) { /* no Vassal window here: the step is in the game by then */ }
      check(m.game.historySize() == at + 1, "the step is played");
      seeds.add(Action.decode(m.game.encodedHistory().get(at)).seed());
    }
    check(!seeds.contains(old) && !seeds.contains(null), "played with new dice, not those it came with");
    check(seeds.size() == 2, "different dice each time");
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED"); System.exit(bad == 0 ? 0 : 1);
  }
}

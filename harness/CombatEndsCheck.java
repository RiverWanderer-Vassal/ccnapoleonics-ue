package ccnue.engine;
import java.util.*;
/** Core row "Combat ends by itself when it is over" (v0.210.2): once a combat has been fought, the player is never left at a
 *  combat prompt with no unit that can still battle (only the Finish combat press is skipped; the turn's end is still asked). */
public final class CombatEndsCheck {
  public static void main(String[] a) {
    int prompts = 0, empty = 0, games = 0;
    for (String t : Scenario.builtIn()) { Scenario sc = Scenario.parse(t); if (!sc.code.matches("B0[0-2][0-9]")) continue;
      for (int seed = 1; seed <= 4; seed++) { games++;
        Game g = new Game(sc, new Random(seed)); g.start(Collections.emptySet());
        HeuristicBot bot = new HeuristicBot(); Random r = new Random(seed);
        for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER && g.decision() != null; i++) {
          Decision d = g.decision();
          if (d.kind == Decision.Kind.COMBAT && g.combatBegun()) { prompts++;
            if (d.pieces.isEmpty() && !g.overrideHold) { empty++; if (empty < 6) System.out.println("EMPTY " + sc.code + " seed " + seed + " turn " + g.turn); } }
          g.apply(bot.choose(g, r));
        }
      } }
    System.out.println(games + " games, " + prompts + " combat prompts after a fight, " + empty + " with nothing left to battle");
    System.out.println(empty == 0 && prompts > 0 ? "ALL OK" : "FAILED");
    System.exit(0);
  }
}

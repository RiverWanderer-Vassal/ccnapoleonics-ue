package ccnue.engine;
import java.util.*;
import ccnue.engine.Board.Hex;
/** Battle back or decline (BB_ASK): every battle back is asked with BB:NO and no BB:TURN; the bot declines only to keep a weakened attacker in reach. */
public final class BbAskCheck {
  public static void main(String[] a) {
    int asked = 0, bad = 0, declined = 0, yes = 0;
    for (String t : Scenario.builtIn()) { Scenario sc = Scenario.parse(t); if (!sc.code.matches("B00[1-9]|B01[0-9]")) continue;
      for (int seed = 1; seed <= 6; seed++) {
        Game g = new Game(sc, new Random(seed)); g.start(Collections.emptySet());
        if (!g.option(Game.BB_ASK)) { System.out.println("BB_ASK not on"); bad++; }
        HeuristicBot bot = new HeuristicBot(); Random r = new Random(seed);
        for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER && g.decision() != null; i++) {
          Decision d = g.decision();
          if (d.kind == Decision.Kind.BATTLE_BACK) { asked++;
            if (!d.options.contains("BB:NO") || d.options.contains("BB:TURN")) { bad++; System.out.println("BAD options " + d.options); } }
          Action act = bot.choose(g, r);
          if (d.kind == Decision.Kind.BATTLE_BACK) { if ("BB:NO".equals(act.arg(0))) declined++; else yes++; }
          g.apply(act);
        }
      } }
    System.out.println("asked " + asked + ", battled back " + yes + ", declined " + declined + ", bad " + bad);
    System.out.println(bad == 0 && asked > 0 && yes > declined ? "ALL OK" : "FAILED");
  }
}

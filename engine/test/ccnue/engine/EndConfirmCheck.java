// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import java.nio.file.*; import java.util.*;
/** END_CONFIRM (0.1.476): bot games with the base and GMT decks; every turn ends with its player's press (End turn, or the
 *  Tactician end-of-turn window), Back from the press stands, replays agree. Run from the repo root:
 *  java -cp "/tmp/et:$V/*" ccnue.engine.EndConfirmCheck B002,B003,A301 */
public class EndConfirmCheck {
  public static void main(String[] a) throws Exception {
    int bad = 0, holds = 0, turns = 0, ss = 0, tacEnd = 0;
    String[] codes = a[0].split(",");
    for (String deck : new String[] { null, "DECK:GMT75" }) for (String code : codes) for (int seed = 1; seed <= 3; seed++) {
      String txt = new String(Files.readAllBytes(Paths.get("engine/src/ccnue/scenarios/" + code + ".txt")), "UTF-8");
      Scenario sc = Scenario.parse(txt);
      Game g = new Game(sc, new Random(seed));
      Set<String> o = new TreeSet<>(); o.add(Game.END_CONFIRM); if (deck != null) o.add(deck);
      g.start(o);
      HeuristicBot bot = new HeuristicBot(); Random r = new Random(seed);
      int lastTurn = g.turnNumber(); boolean sawHold = false;
      for (int i = 0; i < 1500 && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        if (d == null) { System.out.println("NULL decision " + code); bad++; break; }
        boolean hold = d.msg != null && "prompt.endTurnConfirm".equals(d.msg.key);
        if (d.msg != null && "prompt.tactician.END_TURN".equals(d.msg.key)) { tacEnd++; sawHold = true; }
        if (hold) {
          holds++; sawHold = true;
          // Back from the hold: the game replayed without its last step must stand where it did before
          List<String> h = g.encodedHistory();
          Game back = Game.replay(sc, h.subList(0, h.size() - 1));
          if (back.decision() == null) { System.out.println("BACK lost decision " + code); bad++; }
        }
        Action act = bot.choose(g, r);
        g.apply(act);
        if (g.turnNumber() != lastTurn) {
          turns++;
          boolean endedBy = act.type == Action.Type.RESPOND && ("END_TURN".equals(act.arg(0)) || "PASS".equals(act.arg(0)));
          if (!endedBy && !sawHold) { System.out.println("TURN without press " + code + " " + deck + " t" + lastTurn + " by " + act.encode()); bad++; }
          lastTurn = g.turnNumber(); sawHold = false;
        }
      }
      for (Object m : g.logMsgs()) { String k = ((ccue.engine.Msg) m).key; if (k.equals("log.shortSupplied") || k.equals("log.tacMoved.SHORT_SUPPLY")) ss++; }
      Game rp = Game.replay(sc, g.encodedHistory());
      if (rp.turnNumber() != g.turnNumber() || rp.phase() != g.phase()) { System.out.println("REPLAY differs " + code); bad++; }
    }
    System.out.println("holds " + holds + " turns " + turns + " tacEndWindows " + tacEnd + " shortSupply " + ss + " bad " + bad);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
// Run: compile with the engine, then java ccnue.engine.MotherRussiaNotesCheck engine/src/ccnue/scenarios (after tools/get-scenarios.sh; needs the i18n properties).
package ccnue.engine;
import ccue.engine.Side; import java.nio.file.*; import java.util.*;
/** MD09-MD11 CIC's extra Mother Russia dice and BH07's sword reroll: old vs new games, 2/4/8 players, bots, replay. */
public class MotherRussiaNotesCheck {
  static int bad = 0;
  static void check(boolean ok, String m) { System.out.println((ok ? "ok   " : "FAIL ") + m); if (!ok) bad++; }
  static String text(String dir, String c) throws Exception { return new String(Files.readAllBytes(Paths.get(dir, c + ".txt")), "UTF-8"); }
  static Game start(String t, long seed, boolean fresh, String... opts) {
    Game g = new Game(Scenario.parse(t), new Random(seed));
    Action st = Game.startAction(new TreeSet<>(Arrays.asList(opts)));
    if (!fresh) { List<String> l = new ArrayList<>(st.args); l.remove("SCEN_1228"); st = new Action(st.type, l.toArray(new String[0])); }
    g.apply(st); return g;
  }
  /** Plays decisions (the bot, or random) until the battle begins; returns the Mother Russia dice rolled. */
  static int toBattle(Game g, long seed, boolean bot) {
    Random r = new Random(seed); HeuristicBot hb = new HeuristicBot();
    for (int i = 0; i < 400 && !g.battleBegunPublic() && g.phase() != Game.Phase.OVER; i++) {
      if (bot) { Action a = hb.choose(g, r); if (a != null) { g.apply(a); continue; } }
      RandomPlayer.step(g, r);
    }
    return 0;
  }
  public static void main(String[] a) throws Exception {
    String dir = a[0];
    for (String c : new String[] { "MD09", "MD10", "MD11" }) {
      String t = text(dir, c);
      for (boolean fresh : new boolean[] { false, true }) {
        String tag = c + (fresh ? " new" : " old");
        // two players, McGilchrist: the CIC's one roll
        Game g = start(t, 1, fresh, "DECK:GMT90", "PLAYERS:2", "GBP:MCG", "SOLO"); toBattle(g, 1, false);
        int rolled = -1; for (Combat.Roll r : g.rolls) if (r.side == Side.TOP) { rolled = r.faces.size(); break; }
        check(rolled == (fresh ? 8 : 6), tag + ", 2 players: one roll of " + rolled + " dice (want " + (fresh ? 8 : 6) + ")");
        // GG's three wide sections
        g = start(t, 2, fresh, "DECK:GMT90", "PLAYERS:2", "GBP:GG"); toBattle(g, 2, true);
        rolled = -1; for (Combat.Roll r : g.rolls) if (r.side == Side.TOP) { rolled = r.faces.size(); break; }
        check(rolled == (fresh ? 8 : 6), tag + ", 2 players GG, bot: one roll of " + rolled + " dice");
        // eight players: each Corps Commander rolls his own, the CIC hands out 2 more
        for (boolean bot : new boolean[] { false, true }) {
          g = start(t, 3, fresh, "DECK:GMT90", "PLAYERS:8"); int handed = 0; boolean asked = false;
          Random r = new Random(3); HeuristicBot hb = new HeuristicBot();
          for (int i = 0; i < 400 && !g.battleBegunPublic(); i++) {
            Decision d = g.decision(); if (d.msg != null && d.msg.key.equals("prompt.extra.MR")) asked = true;
            if (bot) { Action x = hb.choose(g, r); if (x != null) { g.apply(x); continue; } }
            RandomPlayer.step(g, r);
          }
          int total = 0; for (Combat.Roll x : g.rolls) if (x.side == Side.TOP) total += x.faces.size();
          for (String l : g.log()) if (l.contains("Mother Russia die goes to")) handed++;
          check(total == (fresh ? 8 : 6) && handed == (fresh ? 2 : 0) && asked == fresh, tag + ", 8 players" + (bot ? ", bot" : "") + ": " + total + " dice, CIC handed out " + handed);
          Game copy = Game.replay(g.scenario, g.encodedHistory());
          check(copy.log().equals(g.log()), tag + ", 8 players: online replay matches");
        }
        // four players, McGilchrist: per board, CIC hands 2 more to a board's commander
        g = start(t, 4, fresh, "DECK:GMT90", "PLAYERS:4", "GBP:MCG"); toBattle(g, 4, false);
        int total = 0; for (Combat.Roll x : g.rolls) if (x.side == Side.TOP) total += x.faces.size();
        check(total == (fresh ? 8 : 6), tag + ", 4 players: " + total + " dice");
        check(Game.replay(g.scenario, g.encodedHistory()).log().equals(g.log()), tag + ", 4 players: online replay matches");
      }
    }
    String t = text(dir, "BH07"); int rer = 0, sab = 0;
    for (long seed = 1; seed <= 40; seed++) for (boolean fresh : new boolean[] { false, true }) {
      Game g = start(t, seed, fresh, "DECK:GMT90", "SOLO"); toBattle(g, seed, seed % 2 == 0);
      boolean said = false; for (String l : g.log()) if (l.contains("rolled again")) { said = true; if (seed < 4 || rer == 0) System.out.println("     " + l); }
      int n = -1; boolean sabre = false; for (Combat.Roll x : g.rolls) if (x.side == Side.TOP) { n = x.faces.size(); sabre = x.faces.contains(Types.Face.SABRE); break; }
      if (n != 4) { bad++; System.out.println("FAIL BH07 seed " + seed + " dice " + n); }
      if (!fresh && said) { bad++; System.out.println("FAIL BH07 old game rerolled"); }
      if (fresh && said) rer++; if (!fresh && sabre) sab++;
      if (!Game.replay(g.scenario, g.encodedHistory()).log().equals(g.log())) { bad++; System.out.println("FAIL BH07 replay seed " + seed); }
    }
    check(rer > 0 && sab > 0, "BH07: 4 dice every game; new games rerolled swords in " + rer + "/40, old games kept swords in " + sab + "/40");
    System.out.println(bad == 0 ? "ALL OK" : bad + " problems"); System.exit(bad == 0 ? 0 : 1);
  }
}

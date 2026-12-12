// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Decision.Kind;
import ccue.engine.Msg;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Mark and Lars's Epic Friedland (EPIC15, 0.1.280, 30 Nov 2026; harness/fixtures/EPIC15-Friedland-26113001.hist): the rule
 * handling it asked for, each switched on at the start of the turn concerned (SETTING|ALL|UPGRADE), then the recorded moves:
 * <ul><li>ELAN_FIRST_CA [t10.2.261]: Coordinated Advance and a Counter-attack copying the Russian Élan: the Élan dice are
 * rolled before Coordinated Advance's units are ordered.</li>
 * <li>LEADERSHIP_SEC [t8.2.188]: Leadership goes only to a section with a Russian Leader (Borg, Epic / GB FAQ, 12 Sep 2016),
 * so not to the Left in Russian turn 7, which had none.</li>
 * <li>Unchanged: the game itself replays in full as it was played.</li></ul>
 * Run from the repository root: java -cp &lt;classes&gt; ccnue.engine.FriedlandFixesTest (ALL OK).
 */
public final class FriedlandFixesTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static List<String> hist;
  static Scenario scen;
  static void load() throws Exception {
    Path p = Paths.get(System.getProperty("fixture", "harness/fixtures/EPIC15-Friedland-26113001.hist"));
    hist = new ArrayList<>(); for (String l : Files.readAllLines(p, StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
    for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("EPIC15")) scen = Scenario.parse(t);
  }
  /** The game after the recorded moves up to k, with the option (if any) taken at the start of the turn begun at k0. */
  static Game at(int k0, int k, String opt) {
    Game g = Game.replay(scen, hist.subList(0, k0));
    check(g.decision() != null && g.decision().kind == Kind.PLAY_CARD, opt + ": step " + k0 + " is the start of a turn");
    if (opt != null) g.applyRecorded(Action.decode("SETTING|ALL|UPGRADE|" + opt));
    for (int i = k0; i < k; i++) g.applyRecorded(Action.decode(hist.get(i)));
    return g;
  }
  static int logged(Game g, String key) { int n = 0; for (Msg m : g.logMsgs()) if (key.equals(m.key)) n++; return n; }
  static String dec(Game g) { Decision d = g.decision(); return d == null ? "none" : d.kind + " " + d.side + " " + (d.msg == null ? "" : d.msg.key) + " " + d.options; }

  public static void main(String[] a) throws Exception {
    load();
    Game full = Game.replay(scen, hist);
    check(full.historySize() == hist.size() && full.phase() == Game.Phase.OVER, "the game replays in full as played (" + full.historySize() + " steps, " + full.phase() + ")");

    // ELAN_FIRST_CA: French turn 10 (step 254): Coordinated Advance, Counter-attack from the rack, the Counter-attack to the Right
    { Game before = at(254, 257, null);
      int rolls = logged(before, "log.elanRolls");
      check(before.decision().kind == Kind.ORDER && before.elanPre == null, "as played: Coordinated Advance is ordered first, no Élan roll yet (" + dec(before) + ")");
      Game g = at(254, 257, Epic.ELAN_FIRST_CA);
      check(logged(g, "log.elanRolls") == rolls + 1 && g.elanPre != null, "ELAN_FIRST_CA: the copied Élan is rolled before any ordering");
      check(g.decision().kind == Kind.ORDER, "ELAN_FIRST_CA: then Coordinated Advance's units are ordered (" + dec(g) + ")");
      Combat.Roll er = g.rolls.get(g.rolls.size() - 1);
      check("roll.elan".equals(er.title.key) && er.section == Board.Flank.RIGHT, "P9: the Élan's dice belong to the Right section, where its card was played (" + er.section + ")");
      int[] pre = g.elanPre.clone();
      for (int i = 257; i < 262; i++) g.applyRecorded(Action.decode(hist.get(i)));   // the four guns, orders done
      check(logged(g, "log.elanRolls") == rolls + 1, "ELAN_FIRST_CA: the Counter-attack's Élan uses that roll, no second roll");
      check(g.elanPre == null && g.decision() != null, "ELAN_FIRST_CA: the roll is spent on the Élan's orders (" + Arrays.toString(pre) + "; " + dec(g) + ")");
    }

    // LEADERSHIP_SEC: Russian turn 7 (step 126): Probe Center, Leadership from the rack, Leadership to the Left (no Russian Leader there)
    { Game asPlayed = at(126, 128, null);
      Decision d0 = asPlayed.decision();
      check(d0.kind == Kind.ORDER_SECTION && d0.options.contains("LEFT"), "as played: Leadership may go to the Left (" + dec(asPlayed) + ")");
      Game g = at(126, 128, GrandBattle.LEADERSHIP_SEC);
      Decision d = g.decision();
      check(d.kind == Kind.ORDER_SECTION && !d.options.contains("LEFT") && !d.options.isEmpty(), "LEADERSHIP_SEC: not to the Left, which has no Leader (" + dec(g) + ")");
      boolean leaderThere = true;
      for (String f : d.options) { boolean any = false; for (Piece p : g.own(g.active)) if (p.isLeader() && g.onField(p) && g.board.flanks(p.hex, g.active).contains(Board.Flank.valueOf(f))) any = true; leaderThere &= any; }
      check(leaderThere, "LEADERSHIP_SEC: every section offered has a Russian Leader");
    }
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Decision.Kind;
import ccnue.engine.Board.Hex;
import ccue.engine.Msg;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Mark's Hougoumont game against Lemming100 (M518, 0.1.231, 23 Nov 2026; harness/fixtures/M518-Hougoumont-26112301.hist):
 * the rule handling it asked for, each switched on at the start of the turn concerned (SETTING|ALL|UPGRADE, as a game in
 * progress takes it), then the recorded moves:
 * <ul><li>GAR_FLAGS [t10.4.365]: the Garrison may not ignore the flag; it is eliminated and the attacker may take ground.</li>
 * <li>GAR_RETREAT [t9.4.320]: the British Light Infantry may retreat through the British Garrison's hex, which is
 * eliminated (Mark: "eliminate the garrison and carry on the retreat").</li>
 * <li>LBO_CONVERT [t6.2.132]: Leader Bonus Orders on the cavalry already ordered by the card frees the card's order.</li>
 * <li>BB_NOCONFIRM [t8.4.249], [t15.4.597]: no confirmation of a Battle Back Bonus battle back, nor of one with no dice.</li>
 * <li>Unchanged: the game itself replays in full as it was played.</li></ul>
 * Run from the repository root: java -cp &lt;classes&gt; ccnue.engine.HougoumontFixesTest (ALL OK).
 */
public final class HougoumontFixesTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static List<String> hist;
  static Scenario scen;
  static void load() throws Exception {
    Path p = Paths.get(System.getProperty("fixture", "harness/fixtures/M518-Hougoumont-26112301.hist"));
    hist = new ArrayList<>(); for (String l : Files.readAllLines(p, StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
    for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("M518")) scen = Scenario.parse(t);
  }
  /** The game after the recorded moves up to k, with the option taken at the start of the last turn begun by k0. */
  static Game at(int k0, int k, String opt) {
    Game g = Game.replay(scen, hist.subList(0, k0));
    check(g.decision() != null && g.decision().kind == Kind.PLAY_CARD, opt + ": step " + k0 + " is the start of a turn");
    g.applyRecorded(Action.decode("SETTING|ALL|UPGRADE|" + opt));
    for (int i = k0; i < k; i++) {
      try { g.applyRecorded(Action.decode(hist.get(i))); }
      catch (RuntimeException ex) { throw new IllegalStateException(opt + ": step " + i + " " + hist.get(i).replaceAll("\\|~S.*", "") + " refused at " + dec(g) + " " + g.decision().hexes, ex); }
    }
    return g;
  }
  static boolean logged(Game g, String key) { for (Msg m : g.logMsgs()) if (key.equals(m.key)) return true; return false; }
  static String dec(Game g) { Decision d = g.decision(); return d == null ? "none" : d.kind + " " + d.side + " " + (d.msg == null ? "" : d.msg.key); }

  public static void main(String[] a) throws Exception {
    load();
    // unchanged: the game as played
    Game full = Game.replay(scen, hist);
    check(full.historySize() == hist.size() && full.phase() == Game.Phase.OVER, "the game replays in full as played (" + full.historySize() + " steps, " + full.phase() + ")");

    // GAR_FLAGS: French Light Infantry (13) attacks the British Garrison (43) in Hougoumont 6,4 and rolls a flag
    { Game g = at(349, 366, Game.GAR_FLAGS);
      Piece gar = g.piece(43);
      check(gar.gone, "GAR_FLAGS: the Garrison is eliminated by the flag (" + dec(g) + ")");
      check(g.decision() == null || g.decision().kind != Kind.IGNORE_FLAGS, "GAR_FLAGS: it is not asked to ignore the flag");
      check(logged(g, "log.garrisonLost"), "GAR_FLAGS: logged");
      Decision d = g.decision();
      check(d != null && d.kind == Kind.ADVANCE && d.hexes.contains(Board.parse("6,4")), "GAR_FLAGS: the attacker may take ground into Hougoumont (" + dec(g) + ")");
      int vb = 0; for (Msg m : g.logMsgs()) if ("log.gainsBanner".equals(m.key)) vb++;
      Game before = Game.replay(scen, hist.subList(0, 365)); int vb0 = 0; for (Msg m : before.logMsgs()) if ("log.gainsBanner".equals(m.key)) vb0++;
      check(vb == vb0, "GAR_FLAGS: no Victory Banner for a Garrison");
    }
    // GAR_RETREAT: British Light Infantry (31) forced back 3 hexes by 3 flags at [t9.4.319] (it went to 5,3); British
    // Garrisons 44 in 6,3 and 43 in 6,4. Mark's ruling: the Garrison is eliminated and the retreat carries on.
    { Game g0 = Game.replay(scen, hist.subList(0, 319));
      Hex gh = g0.piece(44).hex, from = g0.piece(31).hex;
      Game g = at(289, 320, Game.GAR_RETREAT);
      Decision d = g.decision();
      check(gh != null, "GAR_RETREAT: the British Garrison stands in " + gh);
      Combat.RetreatProc rp = null; for (Object pr : g.procs) if (pr instanceof Combat.RetreatProc) rp = (Combat.RetreatProc) pr;
      boolean whole = rp != null && d != null && d.kind == Kind.RETREAT && !d.hexes.isEmpty();
      if (whole) for (List<Hex> r : rp.bestRoutes(g, g.piece(31), 3, new int[1]).values()) if (r.size() != 3) whole = false;
      check(whole, "GAR_RETREAT: every retreat offered goes its full 3 hexes, none stops in a Garrison's hex (" + (d == null ? null : d.hexes) + ")");
      Hex through = null;
      if (rp != null) for (Map.Entry<Hex, List<Hex>> e : rp.bestRoutes(g, g.piece(31), 3, new int[1]).entrySet()) if (e.getValue().contains(gh) || e.getValue().contains(g0.piece(43).hex)) { through = e.getKey(); break; }
      check(through != null, "GAR_RETREAT: a full retreat through a Garrison's hex is offered (to " + through + ", from " + from + ")");
      if (through != null) {
        List<Hex> route = rp.bestRoutes(g, g.piece(31), 3, new int[1]).get(through);
        Hex garHex = route.contains(gh) ? gh : g0.piece(43).hex; int gid = route.contains(gh) ? 44 : 43;
        g.apply(new Action(Action.Type.RETREAT, through.toString()));
        check(through.equals(g.piece(31).hex), "GAR_RETREAT: the Light Infantry retreats its full 3 hexes, to " + g.piece(31).hex);
        check(g.piece(gid).gone && logged(g, "log.garrisonOverrun"), "GAR_RETREAT: the Garrison in " + garHex + " is eliminated");
        int vb = 0, vb0 = 0; for (Msg m : g.logMsgs()) if ("log.gainsBanner".equals(m.key)) vb++; for (Msg m : g0.logMsgs()) if ("log.gainsBanner".equals(m.key)) vb0++;
        check(vb == vb0, "GAR_RETREAT: no Victory Banner for it");
      }
    }
    // ROUTE_BEST (Mark, 7 Dec 2026: the route "to maximum benefit" of the retreating player): an end hex the Light Infantry
    // can reach without going through a friendly Garrison is reached that way, the Garrison kept
    { Game g0 = Game.replay(scen, hist.subList(0, 319));
      Hex gh = g0.piece(44).hex, gh2 = g0.piece(43).hex;
      Game g = at(289, 320, Game.GAR_RETREAT); g.options.add(Combat.ROUTE_BEST);
      Game o = at(289, 320, Game.GAR_RETREAT); o.options.add(Game.GAR_ORIGINAL);
      Combat.RetreatProc rp = null, op = null; for (Object pr : g.procs) if (pr instanceof Combat.RetreatProc) rp = (Combat.RetreatProc) pr; for (Object pr : o.procs) if (pr instanceof Combat.RetreatProc) op = (Combat.RetreatProc) pr;
      int[] c1 = new int[1], c2 = new int[1];
      Map<Hex, List<Hex>> best = rp.bestRoutes(g, g.piece(31), 3, c1), clean = op.bestRoutes(o, o.piece(31), 3, c2);
      int kept = 0, passed = 0;
      for (Map.Entry<Hex, List<Hex>> e : best.entrySet()) {
        boolean through = e.getValue().contains(gh) || e.getValue().contains(gh2);
        if (through) passed++;
        if (c1[0] == c2[0] && clean.containsKey(e.getKey())) { kept++; check(!through, "ROUTE_BEST: to " + e.getKey() + " round the Garrisons, not through (" + e.getValue() + ")"); }
      }
      check(kept > 0, "ROUTE_BEST: some end hex can be reached round the Garrisons (" + clean.keySet() + ")");
      check(passed > 0, "ROUTE_BEST: the ends only reached through a Garrison are still offered (" + best + ")");
    }
    // ... and with the Garrison moved to the first hex the search tries (5,4) and the other one gone, 6,3 is reachable
    // through it or round it by 6,4: new games go round; older games keep the first route found (through it)
    for (boolean on : new boolean[] { true, false }) {
      Game g = at(289, 320, Game.GAR_RETREAT); if (on) g.options.add(Combat.ROUTE_BEST);
      g.piece(43).gone = true; g.piece(43).hex = null; g.piece(44).hex = Board.parse("5,4");
      Combat.RetreatProc rp = null; for (Object pr : g.procs) if (pr instanceof Combat.RetreatProc) rp = (Combat.RetreatProc) pr;
      List<Hex> r = rp.bestRoutes(g, g.piece(31), 3, new int[1]).get(Board.parse("6,3"));
      boolean through = r != null && r.contains(Board.parse("5,4"));
      check(r != null && through != on, (on ? "ROUTE_BEST" : "older games") + ": to 6,3 " + (on ? "round" : "through") + " the Garrison in 5,4 (" + r + ")");
    }
    // GAR_ORIGINAL (set-up option, off by default): the original rule, a Garrison blocks friendly retreats too
    { Game g0 = Game.replay(scen, hist.subList(0, 319));
      Hex gh = g0.piece(44).hex, gh2 = g0.piece(43).hex;
      Game g = at(289, 320, Game.GAR_RETREAT); g.options.add(Game.GAR_ORIGINAL);
      Combat.RetreatProc rp = null; for (Object pr : g.procs) if (pr instanceof Combat.RetreatProc) rp = (Combat.RetreatProc) pr;
      boolean none = rp != null;
      if (rp != null) for (List<Hex> r : rp.bestRoutes(g, g.piece(31), 3, new int[1]).values()) if (r.contains(gh) || r.contains(gh2)) none = false;
      check(none, "GAR_ORIGINAL: no retreat route goes into or through a friendly Garrison's hex");
    }
    // LBO_CONVERT: Attack Left Flank (3 orders); the Light Cavalry (9, with Pire) ordered, then Leader Bonus Orders on it
    { Game g = at(122, 134, Game.LBO_CONVERT);
      check(g.piece(9).ordered && !g.piece(9).extraOrder, "LBO_CONVERT: the cavalry has the card's order");
      String o = "TAC:LEADER_BONUS_ORDERS:9";
      check(Tactics.duringMove(g, g.active()).contains(o), "LBO_CONVERT: Leader Bonus Orders is offered on it");
      g.apply(new Action(Action.Type.RESPOND, o));
      check(g.piece(9).extraOrder, "LBO_CONVERT: it now has the Leader Bonus Order");
      for (String u : new String[] { "11", "2", "1" }) g.apply(new Action(Action.Type.ORDER, u));
      check(g.piece(11).ordered && g.piece(2).ordered && g.piece(1).ordered, "LBO_CONVERT: the card's 3 orders go to 3 other units");
      Game old = Game.replay(scen, hist.subList(0, 134));
      check(!Tactics.duringMove(old, old.active()).contains(o), "older handling: not offered on an ordered unit");
    }
    // BB_NOCONFIRM: Battle Back Bonus [t8.4.248]: no Battlefield Smoke confirmation for the attacker
    { Game g = at(234, 249, Game.BB_NOCONFIRM);
      check(g.decision() != null && g.decision().kind == Kind.COMBAT && logged(g, "log.battlesBack"), "BB_NOCONFIRM: Battle Back Bonus battles back at once (" + dec(g) + ")");
    }
    // BB_NOCONFIRM: a battle back with no dice [t15.4.593]
    { Game g = at(573, 594, Game.BB_NOCONFIRM);
      check(g.decision() != null && g.decision().kind == Kind.COMBAT, "BB_NOCONFIRM: no confirmation of a battle back with no dice (" + dec(g) + ")");
      Game old = Game.replay(scen, hist.subList(0, 594));
      check("prompt.smokeBattleBack".equals(old.decision().msg.key), "older handling: the confirmation stays");
    }
    System.out.println(fails == 0 ? "ALL OK (" + checks + ")" : fails + " FAILED of " + checks);
    if (fails > 0) System.exit(1);
  }
}

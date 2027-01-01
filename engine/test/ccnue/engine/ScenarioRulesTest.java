// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Scenario rules added with the v5.1 conversions (6 Nov 2026), checked directly:
 * <ul>
 * <li>leaderbanners: P404 Auerstädt, 2 banners for the French for each Prussian leader eliminated.</li>
 * <li>elimwin: S105 Somosierra, the French win at once when the third Spanish artillery unit is eliminated; R207 Eylau,
 *     each Eylau hex the Russians hold at the start of their turn counts as a French cavalry unit eliminated.</li>
 * <li>exit afterloss: PD02 Venta del Pozo, the British escape hex opens only once each side has lost a unit.</li>
 * <li>MD07 Polotsk: the battle-notes version (SCEN_1115), Spas and Prismenitza for both sides.</li>
 * </ul>
 */
public class ScenarioRulesTest {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }
  static Scenario scen(String code) { for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(code)) return s; } throw new IllegalStateException(code); }
  static Game game(String code) { Game g = new Game(scen(code), new Random(3)); g.start(new HashSet<>()); for (int i = 0; i < 60 && g.decision().kind != Decision.Kind.PLAY_CARD; i++) RandomPlayer.step(g, new Random(i)); return g; }
  static List<Piece> all(Game g, Side s, Arm arm) { List<Piece> l = new ArrayList<>(); for (Piece p : g.pieces) if (p.side == s && !p.gone && (arm == null ? p.isLeader() : !p.isLeader() && p.arm() == arm)) l.add(p); return l; }

  public static void main(String[] a) {
    { // P404: 2 banners per Prussian leader
      Game g = game("P404"); int b = g.banners(Side.BOTTOM);
      Piece l = all(g, Side.TOP, null).get(0); g.eliminate(l, Side.BOTTOM, "casualty");
      check(g.banners(Side.BOTTOM) == b + 2, "P404: 2 banners for a Prussian leader (" + (g.banners(Side.BOTTOM) - b) + ")");
      Piece u = all(g, Side.TOP, Arm.INFANTRY).get(0); b = g.banners(Side.BOTTOM); g.eliminate(u, Side.BOTTOM, "eliminated");
      check(g.banners(Side.BOTTOM) == b + 1, "P404: 1 banner for a unit");
    }
    { // S105: the third Spanish artillery unit
      Game g = game("S105"); List<Piece> art = all(g, Side.TOP, Arm.ARTILLERY);
      check(art.size() == 3, "S105: three Spanish artillery units (" + art.size() + ")");
      for (int i = 0; i < art.size(); i++) {
        g.eliminate(art.get(i), Side.BOTTOM, "eliminated");
        check((g.phase() == Game.Phase.OVER) == (i == art.size() - 1), "S105: over only after the last artillery (" + (i + 1) + ")");
      }
      check(g.winner() == Side.BOTTOM, "S105: the French win");
    }
    { // R207: Eylau hexes count as French cavalry eliminated, at the start of the Russian turn
      Game g = game("R207"); List<Piece> cav = all(g, Side.BOTTOM, Arm.CAVALRY);
      for (int i = 0; i < 3; i++) g.eliminate(cav.get(i), Side.TOP, "eliminated");
      check(g.phase() != Game.Phase.OVER, "R207: not over at 3 cavalry");
      Piece r1 = all(g, Side.TOP, Arm.INFANTRY).get(0), r2 = all(g, Side.TOP, Arm.INFANTRY).get(1);
      for (Hex h : new Hex[] { Board.parse("2,8"), Board.parse("2,9") }) { Piece o = g.unitAt(h); if (o != null) o.hex = null; }
      r1.hex = Board.parse("2,8"); r2.hex = Board.parse("2,9");
      g.elimWin(Side.TOP, false);
      check(g.phase() != Game.Phase.OVER, "R207: the towns count only at the start of the Russian turn");
      g.elimWin(Side.TOP, true);
      check(g.phase() == Game.Phase.OVER && g.winner() == Side.TOP, "R207: 3 cavalry + 2 Eylau hexes at the turn start win for the Russians");
    }
    { // PD02: the escape hex opens once each side has lost a unit
      Game g = game("PD02"); Hex esc = Board.parse("7,1");
      Piece u = all(g, Side.TOP, Arm.CAVALRY).get(0); u.hex = esc;
      check(g.exitFrom(esc, u) == null, "PD02: no escape before any loss");
      g.eliminate(all(g, Side.BOTTOM, Arm.CAVALRY).get(0), Side.TOP, "eliminated");
      check(g.exitFrom(esc, u) == null, "PD02: no escape before the British have lost a unit");
      g.eliminate(all(g, Side.TOP, Arm.INFANTRY).get(0), Side.BOTTOM, "eliminated");
      check(g.exitFrom(esc, u) != null, "PD02: escape once each side has lost a unit");
      Hex other = Board.parse("6,1"); u.hex = other;
      check(g.exitFrom(other, u) == null, "PD02: only from the marked hex");
    }
    { // MD07: the battle-notes version from SCEN_1115 (Spas and Prismenitza for both sides); games before it keep the
      // Polotsk sudden death (ScenarioRules1115Test)
      Game g = game("MD07");
      Scenario.Objective o = g.scenario.objectives.isEmpty() ? null : g.scenario.objectives.get(0);
      check(o != null && !o.win && o.side == null && o.hexes.size() == 2, "MD07: Spas and Prismenitza, for both sides");
    }
    System.out.println("Scenario rules: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

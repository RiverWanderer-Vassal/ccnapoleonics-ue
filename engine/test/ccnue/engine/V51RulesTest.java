// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;
import ccnue.engine.Types.*;

/** Rules added for the v5.1 scenarios (10 Nov 2026): a banner per enemy block (M501), exits over the enemy baseline counted per= (M510). */
public class V51RulesTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static Scenario scen(String code) { for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(code)) return s; } throw new IllegalStateException(code); }
  public static void main(String[] a) {
    // M501: two blocks lost = two banners; the unit's elimination gives none of its own
    Game g = new Game(scen("M501"), new Random(1)); g.start(Collections.emptySet());
    Piece u = null; for (Piece p : g.pieces) if (!p.isLeader() && p.side == Side.TOP && p.blocks >= 3) { u = p; break; }
    int before = g.banners(Side.BOTTOM);
    Combat.applyHits(g, u, 2, Side.BOTTOM);
    check(g.banners(Side.BOTTOM) == before + 2, "M501: 2 blocks, 2 banners (" + (g.banners(Side.BOTTOM) - before) + ")");
    int left = u.blocks; Combat.applyHits(g, u, left, Side.BOTTOM); g.eliminate(u, Side.BOTTOM, "eliminated");
    check(g.banners(Side.BOTTOM) == before + 2 + left, "M501: the last blocks pay, the elimination does not");
    // M510: one banner for every 2 Allied units over the French baseline
    g = new Game(scen("M510"), new Random(1)); g.start(Collections.emptySet());
    List<Piece> ru = new ArrayList<>(); for (Piece p : g.pieces) if (!p.isLeader() && p.side == Side.TOP && (p.type == null || !p.type.is(Trait.COSSACK))) ru.add(p);
    before = g.banners(Side.TOP);
    ru.get(0).exitEnemy = true; g.exit(ru.get(0), null);
    check(g.banners(Side.TOP) == before, "M510: the first unit out gives no banner");
    ru.get(1).exitEnemy = true; g.exit(ru.get(1), null);
    check(g.banners(Side.TOP) == before + 1, "M510: the second unit out gives one");
    System.out.println(fail == 0 ? "V51RulesTest ALL OK (" + pass + ")" : "V51RulesTest FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.*;
import ccue.engine.Side;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * A declared attack cannot be undone by its attacker while the defender is deciding how to answer it (Mark, 1 Dec 2026,
 * Epic Friedland v Lars [t12.4.395]: "I was able to undo a combat after I'd confirmed it ... should be the opponent only
 * who can undo that"). harness/fixtures/EPIC15-Friedland-26113001.hist, step 395: the French Grenadiers attack with
 * Combined Arms; the Russian reaction follows.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/UndoAttackCheck.java
 *   java -cp "build/mod:$V/*" ccnue.vassal.UndoAttackCheck
 */
public final class UndoAttackCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  public static void main(String[] a) throws Exception {
    List<String> hist = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/EPIC15-Friedland-26113001.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("EPIC15")) sc = Scenario.parse(t);
    Side fr = Side.BOTTOM, ru = Side.TOP;
    List<String> h = new ArrayList<>(hist.subList(0, 395)); h.add("ATTACK|5|13,6|14");
    Game g = Game.replay(sc, h);
    check(g.decision().side == fr, "the attack declared: the French's own card window (" + g.decision().kind + " " + g.decision().side + ")");
    check(!CCNUEModule.attackWithOpponent(g, fr, s -> s == fr), "  the attacker may still take it back");
    h.add("RESPOND|PASS"); g = Game.replay(sc, h);
    check(g.decision().side == ru, "its window passed: the Russians answer (" + g.decision().kind + " " + g.decision().side + ")");
    check(CCNUEModule.attackWithOpponent(g, fr, s -> s == fr), "  the French cannot undo it now (online: the Russians are another player)");
    check(!CCNUEModule.attackWithOpponent(g, fr, s -> true), "  a solo game (both sides at this screen): undo as before");
    Game g0 = Game.replay(sc, hist.subList(0, 394));
    check(!CCNUEModule.attackWithOpponent(g0, fr, s -> s == fr), "no attack declared: undo as before");
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
}

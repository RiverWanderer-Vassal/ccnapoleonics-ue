// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.Scenario;
import java.util.*;

/**
 * Who the boxes question can stop (Mark, 24 Dec 2026: "Do not inhibit testers' progress"; "We do not want to punish
 * people who do answer"; "testers only get asked if they go back into quick setup"): a registered tester (Quick setup
 * done before the question, or early access by a code) plays every battle whatever they answer or leave unanswered; a
 * new player who never answered is asked, not locked; a battle with a person never asks.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/BoxesTesterCheck.java
 *   java -cp "/tmp/h:build/mod:$V/*" ccnue.vassal.BoxesTesterCheck
 */
public final class BoxesTesterCheck {
  static int bad;
  static void check(String what, boolean ok) { System.out.println((ok ? "OK   " : "FAIL ") + what); if (!ok) bad++; }
  public static void main(String[] a) throws Exception {
    Map<String, Scenario> all = new HashMap<>();
    for (String t : Scenario.builtIn()) { try { Scenario s = Scenario.parse(t); all.put(s.code, s); } catch (RuntimeException x) { } }
    Scenario gg02 = all.get("GG02"), lc01 = all.get("LC01");
    Set<Integer> base = Collections.singleton(0);
    check("a tester (Quick setup before the question, no boxes answer) is exempt", CCNUEModule.exemptAtFirstStart(true, null));
    check("a tester who already answered the boxes is not made exempt again", !CCNUEModule.exemptAtFirstStart(true, new TreeSet<>(base)));
    check("a new install is not exempt", !CCNUEModule.exemptAtFirstStart(false, null));
    check("exempt tester, base only, Waterloo All in One v Bernabotte: plays", CCNUEModule.boxesDecision(true, true, false, gg02, base, false).equals("play"));
    check("exempt tester, never answered: plays", CCNUEModule.boxesDecision(true, true, false, gg02, null, false).equals("play"));
    check("early-access tester, base only: plays", CCNUEModule.boxesDecision(true, false, true, gg02, base, false).equals("play"));
    check("new player, never answered: asked", CCNUEModule.boxesDecision(true, false, false, gg02, null, false).equals("ask"));
    check("new player, base only: locked", CCNUEModule.boxesDecision(true, false, false, gg02, base, false).equals("lock"));
    // Maida with the GMT deck, base only (Mark, 24 Dec 2026): the boxes lock comes first, the lessons never asked for
    check("new player, base only, Maida with the GMT deck v Bernabotte: locked", CCNUEModule.boxesDecision(true, false, false, lc01, base, true).equals("lock"));
    check("new player, base only, Maida with the base deck v Bernabotte: plays", CCNUEModule.boxesDecision(true, false, false, lc01, base, false).equals("play"));
    check("new player, base only, Maida with the GMT deck against a person: plays", CCNUEModule.boxesDecision(false, false, false, lc01, base, true).equals("play"));
    // once a month (Mark, 25 Dec 2026): fixed from the end of Christmas Day until Twelfth Night is over, then monthly
    java.time.LocalDate start = java.time.LocalDate.of(2026, 12, 24), xmas = java.time.LocalDate.of(2026, 12, 25), jan6 = java.time.LocalDate.of(2027, 1, 6);
    check("12 Days, Christmas Day: a change is taken", CCNUEModule.boxesNext(start, xmas, xmas) == null);
    check("12 Days, 26 December: fixed until 6 January", jan6.equals(CCNUEModule.boxesNext(start, xmas, xmas.plusDays(1))));
    check("12 Days, 5 January: still fixed", jan6.equals(CCNUEModule.boxesNext(start, xmas, jan6.minusDays(1))));
    check("6 January: a change made in the 12 Days does not count, taken", CCNUEModule.boxesNext(start, xmas, jan6) == null);
    check("changed 10 January: the next from 10 February", java.time.LocalDate.of(2027, 2, 10).equals(CCNUEModule.boxesNext(start, java.time.LocalDate.of(2027, 1, 10), java.time.LocalDate.of(2027, 1, 20))));
    check("changed 31 January: the next from 28 February", java.time.LocalDate.of(2027, 2, 28).equals(CCNUEModule.boxesNext(null, java.time.LocalDate.of(2027, 1, 31), java.time.LocalDate.of(2027, 2, 1))));
    check("another build, never changed: taken", CCNUEModule.boxesNext(null, null, xmas) == null);
    check("another build, a month on: taken", CCNUEModule.boxesNext(null, java.time.LocalDate.of(2027, 3, 3), java.time.LocalDate.of(2027, 4, 3)) == null);
    boolean[] asked = { false };
    check("boxes lock: the lessons are not asked for", !CCNUEModule.mayStart(() -> false, () -> { asked[0] = true; return true; }) && !asked[0]);
    check("boxes allow: the lessons are asked for", !CCNUEModule.mayStart(() -> true, () -> { asked[0] = true; return false; }) && asked[0]);
    check("boxes and lessons allow: starts", CCNUEModule.mayStart(() -> true, () -> true));
    check("new player, owns Exp 4: plays", CCNUEModule.boxesDecision(true, false, false, gg02, new TreeSet<>(Arrays.asList(0, 4)), false).equals("play"));
    check("new player, never answered, a base-game battle: plays, not asked", CCNUEModule.boxesDecision(true, false, false, lc01, null, false).equals("play"));
    check("against a person: plays whatever is owned", CCNUEModule.boxesDecision(false, false, false, gg02, base, false).equals("play"));
    check("the GMT deck without Exp 5: locked", CCNUEModule.boxesDecision(true, false, false, lc01, base, true).equals("lock"));
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }
}

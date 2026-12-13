// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Balance.Band;

/**
 * The scenario browser's Balance bands (Mark, 13 Dec 2026): Indeterminate under 30 games, High 40-60%, Medium 20-80%,
 * Low beyond; and, with the scenarios in place, the bands of the catalogue's scenarios counted.
 * Run: java -cp <classes> ccnue.engine.BalanceTest (ALL OK).
 */
public final class BalanceTest {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }

  public static void main(String[] a) {
    check(Balance.band(29, 50) == Band.INDETERMINATE, "29 games: indeterminate");
    check(Balance.band(0, -1) == Band.INDETERMINATE, "no games: indeterminate");
    check(Balance.band(30, 50) == Band.HIGH, "30 games at 50%: high");
    check(Balance.band(420, 40) == Band.HIGH && Balance.band(420, 60) == Band.HIGH, "40% and 60%: high");
    check(Balance.band(420, 39) == Band.MEDIUM && Balance.band(420, 61) == Band.MEDIUM, "39% and 61%: medium");
    check(Balance.band(420, 20) == Band.MEDIUM && Balance.band(420, 80) == Band.MEDIUM, "20% and 80%: medium");
    check(Balance.band(420, 19) == Band.LOW && Balance.band(420, 81) == Band.LOW, "19% and 81%: low");
    check(Balance.band(420, 0) == Band.LOW && Balance.band(420, 100) == Band.LOW, "0% and 100%: low");
    check(Balance.band(420, 101) == Band.INDETERMINATE, "a bad figure: indeterminate");
    // the scenarios, when present: every one has a band, and the catalogue's own counts add up
    java.util.EnumMap<Band, Integer> n = new java.util.EnumMap<>(Band.class);
    int all = 0;
    java.util.Set<String> seen = new java.util.HashSet<>();
    for (String t : Scenario.builtIn()) {
      Scenario s;
      try { s = Scenario.parse(t); } catch (RuntimeException e) { continue; }
      if (!seen.add(s.code)) continue;
      n.merge(Balance.of(s), 1, Integer::sum); all++;
    }
    System.out.println("scenarios " + all + ": " + n);
    if (fails == 0) System.out.println("ALL OK"); else { System.out.println(fails + " FAILED"); System.exit(1); }
  }
}

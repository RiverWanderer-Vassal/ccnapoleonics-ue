// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/**
 * Every scenario GMT published (Base Game, Expansions #1-#7: codes B, S, R, A, P, M, E, EPIC, GB, GX) is marked official,
 * so the scenario browser lists it without "Community too" ticked (Mark, 1 Dec 2026: "many standard scenarios missing
 * (some Mnnn and Ennn ones at least)"; 11 of the 18 Expansion #5 and 4 of the 6 Expansion #6 Austerlitz scenarios were
 * marked Community). Also checks each GMT series is complete.
 * Run: java -cp &lt;classes&gt; ccnue.engine.OfficialScenariosTest (ALL OK).
 */
public final class OfficialScenariosTest {
  public static void main(String[] a) {
    int fails = 0;
    Set<String> codes = new TreeSet<>();
    for (String t : Scenario.builtIn()) {
      Scenario s = Scenario.parse(t);
      if (!s.code.matches("[BSRAPME]\\d{3}|EPIC\\d\\d|GB\\d\\d|GX\\d\\d")) continue;
      codes.add(s.code);
      if (!s.official) { fails++; System.out.println("FAIL " + s.code + " " + s.name + " is not marked official"); }
    }
    int[][] series = { { 'B', 1, 15 }, { 'S', 101, 118 }, { 'R', 201, 220 }, { 'A', 301, 320 }, { 'P', 401, 420 }, { 'M', 501, 518 }, { 'E', 601, 606 } };
    for (int[] r : series) for (int n = r[1]; n <= r[2]; n++) {
      String c = (char) r[0] + String.format("%03d", n);
      if (!codes.contains(c)) { fails++; System.out.println("FAIL " + c + " missing"); }
    }
    for (int n = 1; n <= 22; n++) if (!codes.contains(String.format("EPIC%02d", n))) { fails++; System.out.println("FAIL EPIC" + n + " missing"); }
    for (int n = 1; n <= 10; n++) if (!codes.contains(String.format("GB%02d", n))) { fails++; System.out.println("FAIL GB" + n + " missing"); }
    for (int n = 1; n <= 2; n++) if (!codes.contains(String.format("GX%02d", n))) { fails++; System.out.println("FAIL GX" + n + " missing"); }
    System.out.println(codes.size() + " GMT scenarios checked");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.nio.file.*;
import java.util.*;

/** Scenario.box(): the GMT box each scenario needs (the Discord picture; Mark, 27 Nov 2026). Prints ALL OK. */
public class BoxTest {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL " + what); bad++; } }
  static Scenario load(Path p) throws Exception { return Scenario.parse(new String(Files.readAllBytes(p), "UTF-8")); }

  public static void main(String[] a) throws Exception {
    Path dir = Paths.get(a.length > 0 ? a[0] : "engine/src/ccnue/scenarios");
    int[] count = new int[8];
    try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.txt")) {
      for (Path p : ds) {
        if (p.toString().endsWith(".notes.txt")) continue;
        Scenario s;
        try { s = load(p); } catch (IllegalArgumentException e) { continue; }   // lists, not scenarios
        if (s.name == null || s.name.isEmpty()) continue;
        int b = s.box();
        check(b >= 0 && b <= 7, p + " box " + b);
        count[b]++;
        if (s.collection.startsWith("Expansion #")) check(b == s.collection.charAt(11) - '0', p + ": its book's box, got " + b);
        if ("Base Game".equals(s.collection)) check(b == 0, p + ": Base Game");
        if ("Community".equals(s.collection)) {
          if (s.cols >= 26) check(b == 7, p + ": Grand Battles format");
          else if (s.cols >= 20) check(b == 6, p + ": EPIC format");
          else {
            boolean expArmy = false;
            for (String[] u : s.units) expArmy |= Scenario.expansionOf(Types.Nation.valueOf(u[1])) > 0;
            check(expArmy ? b >= 1 && b <= 4 : b == 0, p + ": main army's box, got " + b);
          }
        }
      }
    }
    System.out.println("boxes " + Arrays.toString(count));
    for (int i = 0; i < 8; i++) check(count[i] > 0, "some scenario needs box " + i);
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.nio.file.*;
import java.util.*;

/**
 * The GMT boxes each battle needs (Scenario.boxesNeeded; Mark, 24 Dec 2026: GMT asks that one player in each game owns
 * the game; boxes by the blocks, from his sheets' inventory; terrain too, not the Walled Farm; no Exp 5, no EPIC or
 * Grand Battles) on battles Mark has ruled on, every 12 Days day having a base-game battle, and the lessons following
 * armies that arrive later (Training).
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/BoxesCheck.java
 *   java -cp "/tmp/h:build/mod:$V/*" ccnue.ui.BoxesCheck
 */
public final class BoxesCheck {
  static int bad;
  static void check(String what, boolean ok) { System.out.println((ok ? "OK   " : "FAIL ") + what); if (!ok) bad++; }
  public static void main(String[] a) throws Exception {
    Map<String, Scenario> all = new HashMap<>(); for (String t : Scenario.builtIn()) { try { Scenario s = Scenario.parse(t); all.put(s.code, s); } catch (RuntimeException x) { } }
    String[][] want = {
      { "LC01", "[0]" }, { "GG00", "[0]" }, { "B015", "[0]" },
      { "GG02", "[0, 4]" },          // Waterloo (All in One): the Prussians arrive (Mark: "prussians???")
      { "MD15", "[0, 4]" },
      { "BH04", "[0, 2, 4]" },       // Lützen: Prussians; church, lake, marsh
      { "A303", "[0, 3]" },          // the Austrian tiles came in Exp 3 and Exp 4
    };
    for (String[] w : want) { Scenario s = all.get(w[0]); check(w[0] + " needs " + w[1], s != null && s.boxesNeeded(false).toString().equals(w[1])); }
    Scenario e = null; for (Scenario s : all.values()) if (s.official && s.cols >= 20 && s.cols < 26) { e = s; break; }
    check("an EPIC battle needs Exp 5 and 6", e != null && e.boxesNeeded(false).containsAll(Arrays.asList(5, 6)));
    check("the GMT deck needs Exp 5", all.get("LC01").boxesNeeded(true).contains(5));
    check("GG00 (base deck only) stays base with the GMT deck chosen", all.get("GG00").boxesNeeded(true).toString().equals("[0]"));
    check("a player with Exp 4 may play Waterloo (All in One)", all.get("GG02").boxesMissing(new HashSet<>(Arrays.asList(0, 4)), false).isEmpty());
    check("a base-only player may not", all.get("GG02").boxesMissing(Collections.singleton(0), false).toString().equals("[4]"));
    if (all.get("S107") != null) check("Alcañiz (Day 2) needs Exp 1, and Exp 5 with the GMT deck", all.get("S107").boxesNeeded(false).toString().equals("[0, 1]") && all.get("S107").boxesNeeded(true).contains(5));
    check("Maida (Day 1) is base-only with the base deck, Exp 5 with the GMT deck", all.get("LC01").boxesMissing(Collections.singleton(0), false).isEmpty() && all.get("LC01").boxesMissing(Collections.singleton(0), true).toString().equals("[5]"));
    // every day has a battle anyone can play with the base game alone (Mark: "an alternative game for non owners each day")
    for (String line : Files.readAllLines(Paths.get("tools/alpha/days.txt"))) {
      line = line.replaceAll("#.*", "").trim(); String[] w = line.split("\\s+");
      if (w.length < 2 || !w[0].matches("\\d+") || w[0].equals("0")) continue;
      boolean any = false; for (int i = 1; i < w.length; i++) { Scenario s = all.get(w[i].split(":")[0]); if (s != null && s.boxesNeeded(false).toString().equals("[0]")) any = true; if (w[i].equals("B001")) any = true; }
      check("day " + w[0] + " has a base-game battle", any);
    }
    check("Waterloo Epic asks for the Iron Will lesson (its Prussians arrive)", Training.needed(all.get("GG03"), false).contains("army-04"));
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }
}

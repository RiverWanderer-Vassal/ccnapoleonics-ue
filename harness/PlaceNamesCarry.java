// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

/**
 * Q83 (Mark, 11 Nov 2026, "No"): a player who had turned the old "Place names and objective outlines" tick off must not
 * see the place names again. Checks {@link ViewOptions#placeNamesCarried}, which CCNUEModule applies once to the
 * stored preferences (ccnue.PLACE_NAMES, ccnue.PLACE_LABELS) when it registers Place names.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/PlaceNamesCarry.java
 *   java -cp "build/mod:$V/*" ccnue.ui.PlaceNamesCarry
 */
public final class PlaceNamesCarry {
  public static void main(String[] a) {
    String[][] cases = {   // stored Place names, stored old tick, expected carried value (null: leave as it stands)
      { null, "false", "HIDE" },       // the old tick off, Place names never set: Hide
      { null, "true", null },          // the old tick on: the default (Show)
      { null, null, null },            // a new player: the default (Show)
      { "Show", "false", null },       // Place names already chosen (Show after the carry-over): kept
      { "Hide", "false", null },       // ... and Hide: kept as it is
      { "SHOW", "true", null } };
    int fails = 0;
    for (String[] c : cases) {
      String got = ViewOptions.placeNamesCarried(c[0], c[1]);
      boolean ok = c[2] == null ? got == null : c[2].equals(got);
      if (!ok) { fails++; System.out.println("FAIL names=" + c[0] + " oldTick=" + c[1] + ": " + got + ", expected " + c[2]); }
    }
    System.out.println(fails == 0 ? "PlaceNamesCarry ALL OK (" + cases.length + " cases)" : "PlaceNamesCarry FAILURES: " + fails);
    if (fails > 0) System.exit(1);
  }
}

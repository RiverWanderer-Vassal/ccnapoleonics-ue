// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

/**
 * Runs Tools › "Make a v4 log of a game…" the way the module does (V4Launch: a second, hidden and silent Vassal) from a
 * packaged module, with no Vassal of its own: java -cp "<.vmod>:$V/*" ccnue.vassal.V4LaunchCheck <.vmod> <ue.vlog> <v4.vmod> <out.vlog>
 * Prints V4LAUNCH OK and the differences, or V4LAUNCH FAILED and why.
 */
public class V4LaunchCheck {
  public static void main(String[] a) {
    V4Launch.Result r = V4Launch.run(java.nio.file.Paths.get(a[1]), new java.io.File(a[2]), java.nio.file.Paths.get(a[3]), System.out::println, a[0]);
    System.out.println(r.ok() ? "V4LAUNCH OK " + r.log + ", " + r.problems.size() + " differences" : "V4LAUNCH FAILED " + r.failure);
    for (String p : r.problems) System.out.println("  " + p);
    System.exit(r.ok() ? 0 : 1);
  }
}

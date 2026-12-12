// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.results;

import ccnue.engine.Scenario;
import ccnue.legacy.V5Export;
import ccue.results.GameLog;
import java.io.OutputStream;
import java.nio.file.*;

/**
 * A CCN UE game log as a log for the CCN v5 module (cc-ue-core docs/legacy-logs.md):
 *   java -cp "<classes>:$V/*" ccnue.results.V5Log <UE .vlog> <CCN v5, v4 or Epic v4 .vmod> [<out .vlog>]   (default: <UE log>_v5.vlog, _v4 for a v4 module)
 * ($V: VASSAL's lib folder, for its XZ reader: UE autologs are XZ-compressed.)
 */
public final class V5Log {
  public static void main(String[] a) throws Exception {
    if (a.length < 2) { System.out.println("usage: V5Log <UE .vlog> <CCN v5, v4 or Epic v4 .vmod> [<out .vlog>]"); return; }
    V5Export.Target t; try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(a[1])) { t = V5Export.Target.of(z); }
    Path in = Paths.get(a[0]), out = a.length > 2 ? Paths.get(a[2]) : V5Export.outputFor(in, t == null ? V5Export.Target.V5 : t);
    GameLog log = GameLog.read(in, "CCN6S", "CCN6A");
    if (log == null) { System.out.println(in + ": no CCN UE game in it"); return; }
    Scenario sc = Scenario.parse(CcnResults.scenarioText(log.scenarioRef));
    try (OutputStream o = Files.newOutputStream(out)) {
      V5Export.Result r = V5Export.export(log.history, sc, Paths.get(a[1]), o, ccue.vlog.Seats.roster(GameLog.decode(in)));   // the log's own seats (scrubbed ids are locked)
      System.out.println(out + ": " + r.summary());
      for (String p : r.problems) System.out.println("  " + p);
    }
  }
}

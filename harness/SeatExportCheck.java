// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;
import java.nio.file.*; import java.util.*;
/** The export rule for seats (Mark, 2 Dec 2026). args: ueVmod ueLog v4vmod out [live]: plays the UE log again in v4 and checks the export rule's seats. */
public class SeatExportCheck {
  public static void main(String[] a) throws Exception {
    List<ccue.vlog.Seats.Seat> live = a.length > 4 ? Arrays.asList(new ccue.vlog.Seats.Seat("pw-of-mark-1234", "Mark B", "French"), new ccue.vlog.Seats.Seat("pw-of-riclev-99", "Riclev", "Allies"), new ccue.vlog.Seats.Seat("pw-watch", "Watcher", "<observer>")) : null;
    V4Launch.Result r = V4Launch.run(Paths.get(a[1]), new java.io.File(a[2]), Paths.get(a[3]), null, a[0], live);
    System.out.println("ok=" + r.ok() + " failure=" + r.failure + " problems=" + r.problems.size());
    if (!r.ok()) { System.exit(1); }
    for (ccue.vlog.Seats.Seat s : ccue.vlog.Seats.roster(ccue.results.GameLog.decode(Paths.get(a[3]))))
      System.out.println("  side=" + s.side + " name=" + s.name + " id=" + (s.locked() ? "LOCK " + s.id.length() : s.id));
    System.out.println("all passwords in file: " + ccue.vassal.RosterScrub.passwords(Paths.get(a[3]).toFile()).size());
    System.exit(0);
  }
}

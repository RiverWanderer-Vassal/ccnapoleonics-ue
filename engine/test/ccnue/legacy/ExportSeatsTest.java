// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.legacy;

import ccue.vlog.Seats;
import java.util.*;

/** The export rule's seats for the CCN legacy logs (Mark, 2 Dec 2026): UE sides to v4/v5/Epic v4 sides. Prints ALL OK. */
public class ExportSeatsTest {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { System.out.println("FAIL " + what); bad++; } }
  static final String V4 = "<VASSAL.build.module.PlayerRoster buttonIcon=\"icn_door_out.png\">\n<entry>Allies</entry>\n<entry>French</entry>\n<entry>Solitaire</entry>\n</VASSAL.build.module.PlayerRoster>";
  static final String EPIC = "<VASSAL.build.module.PlayerRoster buttonIcon=\"icn_door_out.png\"><entry>Allies</entry><entry>French</entry><entry>Solitaire</entry><entry>Allies Right</entry><entry>Allies Center</entry><entry>Allies Left</entry><entry>French Left</entry><entry>French Center</entry><entry>French Right</entry></VASSAL.build.module.PlayerRoster>";
  static String setup() { return ccue.vlog.Seq.join(ccue.vlog.SavedGame.ESC, "begin_save", "PLAYER\tmaker\tMaker\t<observer>", "end_save"); }

  public static void main(String[] a) {
    V5Export.Target v4 = V5Export.Target.V4, epic = V5Export.Target.EPIC_V4;
    check("French".equals(V5Export.legacySide("French", v4)) && "Allies".equals(V5Export.legacySide("allies", v4)) && "Solitaire".equals(V5Export.legacySide("Solo", v4)), "v4 sides");
    check(V5Export.legacySide("French Left Corps Commander", v4) == null && V5Export.legacySide("<observer>", v4) == null, "v4: no wings, no observers");
    check("French Center".equals(V5Export.legacySide("French Centre Corps Commander", epic)) && "Allies Left".equals(V5Export.legacySide("Allies Left Corps Commander", epic)) && "Allies Right".equals(V5Export.legacySide("Allies Right Corps Commander", epic)), "Epic wings");
    check(V5Export.legacySide("Allies Prussian Commander", epic) == null && V5Export.legacySide("French Corps Commander", epic) == null, "Epic: no Prussian Commander or lone Corps Commander seat");

    List<Seats.Seat> ue = Arrays.asList(new Seats.Seat("pw1", "Mark B", "French"), new Seats.Seat("pw2", "Riclev", "Allies"), new Seats.Seat("pw3", "Lars", "French Left Corps Commander"), new Seats.Seat("pw4", "Obs", "<observer>"));
    List<Seats.Seat> r = Seats.roster(V5Export.seated(setup(), V4, v4, ue));
    check(r.size() == 3 && side(r, "French").locked() && side(r, "French").name.equals("Mark B") && side(r, "Allies").locked() && side(r, "Allies").name.equals("Riclev") && side(r, "Solitaire").locked(), "v4 seated " + r);
    r = Seats.roster(V5Export.seated(setup(), EPIC, epic, ue));
    check(r.size() == 9 && side(r, "French Left").locked() && side(r, "French Left").name.equals("Lars"), "Epic: wing kept " + r);
    int locks = 0; for (Seats.Seat s : r) if (s.locked()) locks++;
    check(locks == 9, "Epic: all nine sides locked");
    for (Seats.Seat s : r) check(!s.id.startsWith("pw") && !s.id.equals("maker") && !s.name.equals("Obs"), "no player id, no set-up roster, no observer");
    r = Seats.roster(V5Export.seated(setup(), V4, v4, Collections.emptyList()));
    check(r.size() == 3 && side(r, "French").locked() && side(r, "Allies").locked(), "no seats known: all locked");
    try { V5Export.seated(setup(), "<none/>", v4, ue); check(false, "a module without a roster refused"); } catch (IllegalArgumentException e) { }

    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    if (bad > 0) System.exit(1);
  }
  static Seats.Seat side(List<Seats.Seat> r, String s) { for (Seats.Seat x : r) if (x.side.equals(s)) return x; return new Seats.Seat("", "", "none"); }
}

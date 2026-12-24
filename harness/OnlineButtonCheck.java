// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.util.*;
import javax.swing.*;

/**
 * The scenario browser's commandsandcolors.net button (Mark, 24 Dec 2026: "clicking on ccn .net does nothing"): an open
 * battle's button opens its page; a 12 Days battle not open yet (selected is null) keeps a page to open, its own,
 * never the battle shown before it, and a code the catalogue does not know greys the button.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/OnlineButtonCheck.java
 *   xvfb-run -a java -cp "build/mod:$V/*" ccnue.ui.OnlineButtonCheck
 */
public final class OnlineButtonCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      ScenarioBrowser b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "online", (x, y) -> {});
      Scenario rolica = null; for (Scenario s : b.all) if ("B001".equals(s.code)) rolica = s;
      b.select(rolica);
      check(b.online.isEnabled() && b.onlineUrl != null && b.onlineUrl.contains("/001-"), "open battle B001: lit, its page " + b.onlineUrl);
      b.selectLocked(new ScenarioBrowser.Locked("LC01", "Maida", "4 July 1806", 1806, 1, false, null));
      check(b.selected == null, "locked battle: nothing selected (as the 12 Days alpha shows it)");
      check(b.online.isEnabled() && b.onlineUrl != null && b.onlineUrl.contains("lc01-maida"), "locked LC01: lit, its own page " + b.onlineUrl);
      b.selectLocked(new ScenarioBrowser.Locked("ZZ99", "Nowhere", "", 1800, 3, false, null));
      check(!b.online.isEnabled() && b.onlineUrl == null, "a code without a page: greyed, nothing to open");
      b.select(rolica);
      check(b.online.isEnabled() && b.onlineUrl.contains("/001-"), "back to B001: lit again");
    });
    System.out.println(fails == 0 ? "ALL OK (" + checks + ")" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
}

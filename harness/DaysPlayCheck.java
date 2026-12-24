// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The 12 Days window's Play button (#ccnue, Marc, 24 Dec 2026: "Play Alcañiz" opened the browser still on The Lost
 * Battle): the browser built earlier, on The Lost Battle, is shown again with the Play button's battle chosen, for every
 * battle of the 12 days, whatever filters the player had left set (Community unticked, a search, another grouping).
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/DaysPlayCheck.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.DaysPlayCheck
 */
public final class DaysPlayCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static final String[][] CALENDAR = { { "GG00" }, { "B001", "LC01" }, { "S107", "FG01" }, { "R214", "MD07" }, { "A303", "MM11" },
      { "P414", "BH04" }, { "M502", "PD03" }, { "E605", "GG03" }, { "GB07", "CK01" }, { "MD20", "PF04" }, { "PS04", "WO04" },
      { "PM04", "KP02" }, { "MB02", "JM02" } };
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    List<String> texts = new ArrayList<>(Scenario.builtIn());
    Set<String> have = new HashSet<>(); for (String t : texts) try { have.add(Scenario.parse(t).code); } catch (RuntimeException e) { }
    for (String[] d : CALENDAR) for (String c : d) if (!have.contains(c)) {
      Path p = Paths.get("engine/src/ccnue/scenarios", c + ".txt"); if (Files.exists(p)) { texts.add(new String(Files.readAllBytes(p), "UTF-8")); have.add(c); }
    }
    for (int d = 0; d < CALENDAR.length; d++) for (String c : CALENDAR[d]) ScenarioBrowser.DAYS.put(c, d);
    SwingUtilities.invokeAndWait(() -> {
      ScenarioBrowser.presetScenario("GG00");
      ScenarioBrowser br = new ScenarioBrowser(texts, null, Collections.emptySet(), "days", (x, y) -> {});
      JFrame f = new JFrame(); f.setContentPane(br); f.setBounds(0, 0, 1440, 875); f.setVisible(true); f.validate();
      check(br.selected != null && "GG00".equals(br.selected.code), "the browser first opens on The Lost Battle");
      for (int d = 1; d < CALENDAR.length; d++) for (String c : CALENDAR[d]) {
        if (!have.contains(c)) { check(false, c + " is in the module"); continue; }
        // the player leaves filters set that would hide the battle
        br.fanToo.setSelected(false); br.search.setText("Waterloo"); br.groupBy.setSelectedIndex(0);
        ScenarioBrowser.presetScenario(c);
        br.applyFirstBattle();   // what showing the browser card again does (CCNUEModule.show("start"))
        check(br.selected != null && c.equals(br.selected.code), "Day " + d + ": Play " + c + " chooses it: " + (br.selected == null ? null : br.selected.code));
        check(br.tree.getSelectionPath() != null, "Day " + d + ": " + c + " is selected in the list");
        check(ScenarioBrowser.firstBattle == null, "Day " + d + ": the preset is taken once");
      }
      String before = br.selected == null ? null : br.selected.code;
      br.applyFirstBattle();
      check(Objects.equals(before, br.selected == null ? null : br.selected.code), "with nothing preset, showing the browser changes nothing");
      f.dispose();
    });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " of " + checks + " checks FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}

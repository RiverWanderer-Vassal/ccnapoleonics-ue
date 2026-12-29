// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.util.*;
import javax.swing.*;

/**
 * The scenario browser shows a battle as the boxes ticked would play it (Mark, 29 Dec 2026, after Crossing the Douro:
 * the formal Victory Banner option's rule stood in the special rules and the tour with its box unticked). Drives the
 * browser: Crossing the Douro (WO02) has no option, three rules and Oporto on both its hexes; Abensberg (A309) lists
 * its formal-definitions rule, in the details and in the Special rules tour, only while the box is ticked; Waterloo
 * (B015) likewise for the original Sand Quarry and the Towns option.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/oc harness/OptionRulesShownCheck.java
 *   xvfb-run -a java -cp "build/mod:/tmp/oc:$V/*" ccnue.ui.OptionRulesShownCheck
 */
public class OptionRulesShownCheck {
  static int bad;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) bad++; }
  static ScenarioBrowser b;
  static void pick(String code) throws Exception {
    SwingUtilities.invokeAndWait(() -> { for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (code.equals(s.code)) b.select(s); } });
    SwingUtilities.invokeAndWait(() -> { });
  }
  static void tick(String key) throws Exception {
    SwingUtilities.invokeAndWait(() -> { for (JCheckBox x : b.scenBoxes) if (key.equals(x.getActionCommand())) x.doClick(); });
    SwingUtilities.invokeAndWait(() -> { });
  }
  static boolean box(String key) { for (JCheckBox x : b.scenBoxes) if (key.equals(x.getActionCommand())) return true; return false; }
  static boolean tour(String words) { for (String[] s : Tour.steps(b.previewGame, Tour.NORMAL)) if (s[1].contains(words)) return true; return false; }
  public static void main(String[] a) throws Exception {
    I18n.setLanguage("en");
    SwingUtilities.invokeAndWait(() -> {
      b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "check", (x, y) -> { });
      JFrame f = new JFrame(); f.add(b); f.pack(); f.setVisible(true);
    });
    final String formal = "GMT's formal Victory Banner definitions (scenario option)";   // the rule itself (the "Special rule types" line names the option a battle offers)
    pick("WO02");
    check(b.selected != null && "WO02".equals(b.selected.code), "Crossing the Douro selected");
    check(!box("VB_FORMAL"), "Douro: no formal-definitions box");
    check(!b.detailsBody.contains(formal) && !tour(formal), "Douro: no formal-definitions rule in the details or the tour");
    check(b.detailsBody.contains("both hexes") && tour("both hexes"), "Douro: the Oporto note says both hexes, in the details and the tour");
    check(b.previewGame.scenario.specialRules.size() == 3 && b.previewGame.scenario.objectives.size() == 1 && b.previewGame.scenario.objectives.get(0).hexes.size() == 2, "Douro: three rules, one objective of two hexes");
    check(b.previewGame.pieces().size() > 0, "Douro: the preview has its pieces");

    pick("A309");
    check(box("VB_FORMAL"), "A309 (official): the formal-definitions box is offered");
    check(!b.detailsBody.contains(formal) && !tour(formal), "A309 unticked: its rule is not listed, nor in the tour");
    int plain = b.previewGame.scenario.specialRules.size();
    tick("VB_FORMAL");
    check(b.detailsBody.contains(formal) && tour(formal), "A309 ticked: its rule is listed, and in the tour");
    check(b.previewGame.scenario.specialRules.size() == plain + 1, "A309 ticked: one rule more");
    check(b.chosenOptions().contains("VB_FORMAL"), "A309 ticked: a game would start with it");
    tick("VB_FORMAL");
    check(!b.detailsBody.contains(formal) && !tour(formal) && b.previewGame.scenario.specialRules.size() == plain, "A309 unticked again: gone");

    pick("B015");
    check(!b.detailsBody.contains("Sand Quarry as originally defined (scenario option)") && b.detailsBody.contains("are Walled Farms") && !b.detailsBody.contains("are Towns"), "Waterloo unticked: Walled Farms, no original Sand Quarry rule");
    check(b.previewGame.board.tile(Board.parse("6,4")) == Board.Terrain.WALLED_FARM, "Waterloo unticked: La Haye Sainte drawn as a Walled Farm");
    tick("SQ_ORIGINAL"); tick("B015_TOWNS");
    check(b.detailsBody.contains("Sand Quarry as originally defined (scenario option)") && b.detailsBody.contains("are Towns") && !b.detailsBody.contains("are Walled Farms"), "Waterloo ticked: Towns and the original Sand Quarry rule");
    check(b.previewGame.board.tile(Board.parse("6,4")) == Board.Terrain.TOWN, "Waterloo ticked: La Haye Sainte drawn as a Town");

    // every battle: selected with nothing ticked, the browser reads what a game started so would read
    int n = 0, diff = 0;
    for (String t : Scenario.builtIn()) {
      Scenario s = Scenario.parse(t); if (s.condOptions.isEmpty()) continue;
      Game g = new Game(Scenario.parse(t)); try { g.start(new TreeSet<>()); } catch (RuntimeException e) { continue; }
      Scenario shown = s.copyFor(new TreeSet<>(Game.startAction(new TreeSet<>()).args));
      n++; if (!shown.specialRules.equals(g.scenario.specialRules) || shown.objectives.size() != g.scenario.objectives.size()) { diff++; System.out.println("  differs: " + s.code); }
    }
    check(diff == 0 && n > 100, "battles with conditional lines: the browser's reading is a new game's (" + n + " checked, " + diff + " differ)");
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }
}

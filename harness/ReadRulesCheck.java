// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The browser's Variant (Community) list (#221, Mark, 2 Jan 2027: "read the rules does not thing"): in every battle that
 * shows it, "Read the rules…" opens a window with the rules of each variant the list offers.
 *   xvfb-run -a java -cp "build/mod:$V/*:out" ccnue.ui.ReadRulesCheck
 */
public final class ReadRulesCheck {
  static int fails, seen;
  static void check(boolean ok, String what) { if (!ok) { fails++; System.out.println("FAIL " + what); } else seen++; }
  static JFrame window() { for (Frame f : Frame.getFrames()) if (f instanceof JFrame && f.isShowing() && I18n.t("ui.crules.title").equals(f.getTitle())) return (JFrame) f; return null; }
  public static void main(String[] a) { try { SwingUtilities.invokeAndWait(ReadRulesCheck::run); } catch (Throwable t) { t.printStackTrace(); fails++; }
    System.out.println(fails == 0 ? "ALL OK (" + seen + ")" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1); }
  static void run() {
    Map<String, Scenario> first = new LinkedHashMap<>();   // one battle for each different list of variants
    for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); first.putIfAbsent(CommunityRules.options(s).toString(), s); if (s.code.equals("B001")) first.put("Roliça", s); }
    ScenarioBrowser b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "check", (x, y) -> { });
    JFrame f = new JFrame("browser"); f.add(b); f.setSize(1300, 850); f.setVisible(true);
    for (Map.Entry<String, Scenario> e : first.entrySet()) {
      Scenario s = e.getValue(); ScenarioBrowser.presetScenario(s.code); b.applyFirstBattle();
      if (b.selected == null || !s.code.equals(b.selected.code)) { check(false, s.code + ": not selected"); continue; }
      JButton read = null; List<String> offered = new ArrayList<>();
      for (Component c : b.communityList.getComponents()) { if ("ui.crules.readAll".equals(c.getName())) read = (JButton) c; if (c instanceof JCheckBox) offered.add(c == b.lateWar ? "LATE_WAR" : c == b.suvorov ? "SUVOROV" : ((JCheckBox) c).getActionCommand()); }
      if (offered.isEmpty()) { check(read == null && !b.communityButton.isVisible(), s.code + ": nothing offered, no list"); continue; }
      if (read == null) { check(false, s.code + ": no Read the rules button for " + offered); continue; }
      CommunityRules.close(); read.doClick(); JFrame w = window();
      check(w != null, s.code + ": Read the rules opens a window for " + offered); if (w == null) continue;
      JTabbedPane tabs = (JTabbedPane) w.getContentPane().getComponent(0); List<String> titles = new ArrayList<>(); for (int i = 0; i < tabs.getTabCount(); i++) titles.add(tabs.getTitleAt(i));
      for (String o : offered) { boolean in = false; for (CommunityRules.RuleSet r : CommunityRules.SETS) in |= r.opts.contains(o) && titles.contains(r.name()); check(in, s.code + ": the rules of " + o + " are in the window " + titles); }
      System.out.println("ok   " + s.code + " " + offered + " -> " + titles);
    }
  }
}

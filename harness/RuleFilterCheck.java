// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;

/**
 * The scenario browser's special rule type filter (Mark, 23 Nov 2026; cc-ue-core "The scenario browser"): every type a
 * built-in scenario plays under has a name, the nested menu has no menu longer than NestedFilterMenu.MAX entries, each
 * type shows as many scenarios in the list as the menu counts, and a category shows each of its types' scenarios.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/RuleFilterCheck.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.RuleFilterCheck [shot.png]
 */
public final class RuleFilterCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static int leaves(JTree t) {
    int n = 0; DefaultMutableTreeNode r = (DefaultMutableTreeNode) t.getModel().getRoot();
    for (Enumeration<?> e = r.depthFirstEnumeration(); e.hasMoreElements();) { DefaultMutableTreeNode d = (DefaultMutableTreeNode) e.nextElement(); if (d.isLeaf() && d != r && d.getUserObject() instanceof ScenarioBrowser.Item) n++; }
    return n;
  }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    List<Scenario> all = new ArrayList<>(); for (String t : Scenario.builtIn()) all.add(Scenario.parse(t));
    Map<String, SortedMap<String, Integer>> idx = RuleTypes.index(all);
    int types = 0; for (Map<String, Integer> m : idx.values()) types += m.size();
    System.out.println(all.size() + " scenarios, " + types + " rule types in " + idx.size() + " categories");
    for (Map.Entry<String, SortedMap<String, Integer>> c : idx.entrySet()) {
      System.out.println("  " + RuleTypes.categoryLabel(c.getKey()) + ": " + c.getValue().size());
      check(!"other".equals(c.getKey()), "no type falls in Other: " + c.getValue().keySet());
      for (String k : c.getValue().keySet()) check(k.startsWith("OPT:") ? I18n.has(Overrides.optKey(k.substring(4))) : I18n.has("ruletype." + k), "a name for " + k);
    }
    for (String k : RuleTypes.CAT.keySet()) check(I18n.has("ruletype." + k.toUpperCase(Locale.ROOT)), "a name for every rule keyword: " + k);
    for (String[] o : RuleTypes.OBJ) check(I18n.has("ruletype." + o[1]), "a name for " + o[1]);
    int none = 0; for (Scenario s : all) if (!s.specialRules.isEmpty() && RuleTypes.of(s).isEmpty()) none++;
    System.out.println("  scenarios with special rules text but no rule type the engine plays: " + none);
    JPopupMenu m = NestedFilterMenu.build(idx, RuleTypes::categoryLabel, RuleTypes::label, "any", c -> "any " + c, "", f -> { });
    for (Component c : m.getComponents()) if (c instanceof JMenu) {
      JMenu j = (JMenu) c; check(j.getItemCount() <= NestedFilterMenu.MAX + 2, j.getText() + ": " + j.getItemCount() + " items");
      for (int i = 0; i < j.getItemCount(); i++) if (j.getItem(i) instanceof JMenu) check(((JMenu) j.getItem(i)).getItemCount() <= NestedFilterMenu.MAX, "run " + j.getItem(i).getText());
    }
    String[] shot = { a.length > 0 ? a[0] : null };
    SwingUtilities.invokeAndWait(() -> {
      ScenarioBrowser b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "rules", (x, y) -> {});
      b.setSize(1440, 875); SheetShot.lay(b);
      if (!b.fanToo.isSelected()) b.fanToo.doClick();
      int whole = leaves(b.tree);
      for (Map.Entry<String, SortedMap<String, Integer>> c : idx.entrySet()) {
        int most = 0;
        for (Map.Entry<String, Integer> e : c.getValue().entrySet()) { b.setRuleFilter(e.getKey()); int n = leaves(b.tree); check(n == e.getValue(), e.getKey() + ": list " + n + ", menu " + e.getValue()); most = Math.max(most, n); }
        b.setRuleFilter("cat:" + c.getKey()); int n = leaves(b.tree); check(n >= most && n <= whole, c.getKey() + ": " + n);
      }
      b.setRuleFilter(""); check(leaves(b.tree) == whole, "Any shows them all again");
      b.setRuleFilter("MOTHERRUSSIA"); SheetShot.lay(b);
      check(b.ruleButton.getText().startsWith(I18n.t("ruletype.MOTHERRUSSIA")), "the button names the filter: " + b.ruleButton.getText());
      if (shot[0] != null) try {
        BufferedImage im = new BufferedImage(1440, 875, BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics(); b.paint(g); g.dispose();
        javax.imageio.ImageIO.write(im, "png", new File(shot[0]));
      } catch (Exception ex) { throw new RuntimeException(ex); }
    });
    System.out.println(fails == 0 ? "ALL OK (" + checks + ")" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
}

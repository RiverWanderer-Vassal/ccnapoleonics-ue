package ccnue.ui;

import ccnue.engine.Scenario;
import java.util.*;
import javax.swing.*;
import javax.swing.tree.*;

/**
 * A Community battle can be found while "Include community scenarios" is unticked (Mark, 23 Dec 2026: a search for
 * LC01 found nothing): a search for its exact code finds it, other searches still leave it out, and the 12 Days
 * window's Play (presetScenario) ticks the box and selects it.
 *   xvfb-run -a java -cp "build/mod:<out>:$V/*" ccnue.ui.CommunityFindCheck
 */
public class CommunityFindCheck {
  static int bad;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) bad++; }
  static List<String> listed(ScenarioBrowser b) {
    List<String> out = new ArrayList<>();
    TreeNode root = (TreeNode) b.tree.getModel().getRoot();
    for (int i = 0; i < root.getChildCount(); i++) for (int k = 0; k < root.getChildAt(i).getChildCount(); k++)
      out.add(((DefaultMutableTreeNode) root.getChildAt(i).getChildAt(k)).getUserObject().toString());
    return out;
  }
  static boolean has(List<String> l, String code) { for (String s : l) if (s.startsWith(code + " ")) return true; return false; }
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> {
      ScenarioBrowser b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "check", (x, y) -> {});
      String code = null, name = null;
      for (Scenario s : b.all) if (!s.official && !s.name.isEmpty()) { code = s.code; name = s.name; break; }
      check(code != null, "a Community battle to look for: " + code + " " + name);
      b.fanToo.setSelected(false); b.groupBy.setSelectedIndex(0);
      b.search.setText(code.toLowerCase(Locale.ROOT)); b.rebuild();
      check(has(listed(b), code), "unticked: a search for its code finds it");
      b.search.setText(code); b.rebuild();
      check(has(listed(b), code), "unticked: the code in capitals finds it too");
      b.search.setText(name); b.rebuild();
      check(!has(listed(b), code), "unticked: a search for its name still leaves it out");
      b.fanToo.setSelected(true); b.rebuild();
      check(has(listed(b), code), "ticked: the name finds it");
      b.fanToo.setSelected(false); b.search.setText(""); b.rebuild();
      ScenarioBrowser.presetScenario(code); b.applyFirstBattle();
      check(b.fanToo.isSelected(), "Play from the 12 Days window ticks Include community scenarios");
      check(b.selected != null && code.equals(b.selected.code), "and selects the battle");
      String off = null; for (Scenario s : b.all) if (s.official) { off = s.code; break; }
      b.fanToo.setSelected(false); ScenarioBrowser.presetScenario(off); b.applyFirstBattle();
      check(!b.fanToo.isSelected(), "Play on a game box battle leaves the tick as it was");
    });
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }
}

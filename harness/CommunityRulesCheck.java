// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * The Community rules named for each battle (CommunityRules; Mark, 22 Dec 2026). Lists, for every scenario, the rule sets
 * its browser details name; checks every option the browser offers belongs to a set and every page picture is in art/;
 * prints the 12 Days battles (tools/alpha/days.txt) with theirs; with an out folder, draws the browser's details and
 * each set's window tabs for the codes given.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/CommunityRulesCheck.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.CommunityRulesCheck [outdir CODE...]
 */
public final class CommunityRulesCheck {
  public static void main(String[] a) throws Exception {
    String art = System.getProperty("ccnue.art", "art"); Standalone.setArt(art);
    Map<String, Scenario> all = new TreeMap<>(); for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); all.put(s.code, s); }
    int bad = 0; Map<String, Integer> count = new TreeMap<>();
    for (Scenario s : all.values()) {
      Set<String> o = CommunityRules.options(s); Set<String> covered = new HashSet<>();
      List<String> ids = new ArrayList<>();
      for (CommunityRules.RuleSet r : CommunityRules.sets(s)) { ids.add(r.id); covered.addAll(r.opts); count.merge(r.id, 1, Integer::sum); }
      for (String k : o) if (!covered.contains(k) && !(k.equals("SQUARE_ADJ") && o.size() == 1)) {   // Squares hold alone is not named (Mark, 22 Dec 2026)
        bad++; System.out.println("BAD " + s.code + ": option " + k + " in no rule set"); }
      if (ids.size() > 1 || (ids.size() == 1 && !ids.get(0).equals("squares"))) System.out.println(s.code + " " + ids);
    }
    for (CommunityRules.RuleSet r : CommunityRules.SETS) for (int i = 1; i < r.pages.length; i += 2)
      if (!new File(art, r.pages[i]).isFile() && !new File(art, r.pages[i].replace(".jpg", ".png")).isFile()) { bad++; System.out.println("MISSING art " + r.pages[i]); }
    System.out.println("battles naming each set: " + count);
    System.out.println("--- 12 Days");
    for (String line : Files.readAllLines(Paths.get("tools/alpha/days.txt"))) {
      if (line.startsWith("#") || line.startsWith("start") || line.trim().isEmpty()) continue;
      String[] w = line.trim().split("\\s+"); StringBuilder b = new StringBuilder("day " + w[0] + ":");
      for (int i = 1; i < w.length; i++) { Scenario s = all.get(w[i].split(":")[0]); if (s == null) continue; List<String> ids = new ArrayList<>(); for (CommunityRules.RuleSet r : CommunityRules.sets(s)) ids.add(r.id); b.append(" ").append(w[i]).append(ids); }
      System.out.println(b);
    }
    if (a.length > 0) {
      File out = new File(a[0]); out.mkdirs();
      for (int i = 1; i < a.length; i++) {
        Scenario s = all.get(a[i]); if (s == null) continue;
        JEditorPane ep = new JEditorPane("text/html", "<html><body>" + CommunityRules.browserHtml(s) + "</body></html>"); ep.setSize(620, 10);
        ep.setSize(620, ep.getPreferredSize().height); shot(ep, new File(out, "browser_" + a[i] + ".png"));
        Set<String> opts = CommunityRules.options(s);
        for (CommunityRules.RuleSet r : CommunityRules.sets(s)) {
          JFrame f = new JFrame(); f.add(CommunityRules.tabs(Collections.singletonList(r), opts, s)); f.setSize(900, 900); f.setVisible(true);
          Thread.sleep(400); BufferedImage im = new BufferedImage(900, 900, BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics(); f.getContentPane().paint(g); g.dispose();
          ImageIO.write(im, "png", new File(out, "window_" + a[i] + "_" + r.id + ".png")); f.dispose();
        }
      }
    }
    System.out.println("bad: " + bad);
    System.exit(bad == 0 ? 0 : 1);
  }
  static void shot(JComponent c, File f) throws Exception {
    BufferedImage im = new BufferedImage(c.getWidth(), Math.max(1, c.getHeight()), BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics();
    g.setColor(Color.WHITE); g.fillRect(0, 0, im.getWidth(), im.getHeight()); c.paint(g); g.dispose(); ImageIO.write(im, "png", f);
  }
}

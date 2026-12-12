// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Action;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/** Pictures of the prompt strip at a few steps of Mark and Lars's Friedland (prompt buttons, core v0.67.0).
 *  xvfb-run java -cp "build/mod:$V/*" ccnue.ui.PromptShot <out-folder> */
public final class PromptShot {
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(a[0]); } catch (Exception e) { e.printStackTrace(); } });
    System.exit(0);
  }
  static void lay(java.awt.Component c) { c.doLayout(); if (c instanceof java.awt.Container) for (java.awt.Component k : ((java.awt.Container) c).getComponents()) lay(k); }
  static void run(String out) throws Exception {
    List<String> hist = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/EPIC15-Friedland-26113001.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("EPIC15")) sc = Scenario.parse(t);
    Game walk = Game.replay(sc, Collections.<String>emptyList());
    Map<Kind, Integer> seen = new EnumMap<>(Kind.class);
    for (int i = 0; i < hist.size(); i++) {
      Decision d = walk.decision();
      if (d != null && !seen.containsKey(d.kind) && i > 2) seen.put(d.kind, i);
      walk.applyRecorded(Action.decode(hist.get(i)));
    }
    System.out.println("steps " + seen);
    for (Map.Entry<Kind, Integer> e : seen.entrySet()) {
      Game x = Game.replay(sc, hist.subList(0, e.getValue()));
      SectionOnCardCheck.Panelled p = new SectionOnCardCheck.Panelled(x);
      for (int k = 0; k < 3; k++) { p.s.panel.refresh(); SectionOnCardCheck.flush(); }
      Standalone.layout(p.s.panel); JPanel pr = p.s.panel.prompt; lay(pr);
      java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(pr.getWidth() * 2, pr.getHeight() * 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
      java.awt.Graphics2D gr = im.createGraphics(); gr.scale(2, 2); pr.printAll(gr); gr.dispose();
      javax.imageio.ImageIO.write(im, "png", new java.io.File(out, "prompt-" + e.getKey() + ".png"));
      StringBuilder sb = new StringBuilder();
      for (java.awt.Component c : p.s.panel.promptButtons.getComponents()) if (c instanceof JButton) sb.append("[").append(GamePanel.label((JButton) c)).append(" ").append(GamePanel.roleOf((JButton) c)).append("] ");
      System.out.println("  south=" + (((java.awt.BorderLayout) p.s.panel.promptRow.getLayout()).getLayoutComponent(java.awt.BorderLayout.SOUTH) != null) + " tour=" + p.s.panel.tourStep + " classic=" + GamePanel.classicLook + " pw=" + p.s.panel.prompt.getWidth());
      System.out.println(e.getKey() + " @" + e.getValue() + ": tag " + p.s.panel.promptTag.getText() + " | " + p.s.panel.promptText.getText().replaceAll("<[^>]+>", "") + " | " + sb + " h=" + pr.getHeight());
    }
  }
}

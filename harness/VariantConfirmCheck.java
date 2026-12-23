// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * A battle started with Community rules ticked asks first (Mark, 23 Dec 2026): the rules named, a tick to start without
 * any, Start and Cancel; and the Special rules tour and the set-out prompt cover the Community rules in play. Drives the
 * scenario browser on Maida (LC01) with Squares hold against cavalry ticked: Cancel starts nothing; Start starts with the
 * rule; the tick starts without it. With an out folder, draws the confirmation (in each language given).
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/vc harness/VariantConfirmCheck.java
 *   xvfb-run -a java -cp "build/mod:/tmp/vc:$V/*" ccnue.ui.VariantConfirmCheck [outdir [lang...]]
 */
public class VariantConfirmCheck {
  static int bad;
  static void check(boolean ok, String what) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) bad++; }
  static Component named(Container c, String n) {
    for (Component x : c.getComponents()) { if (n.equals(x.getName())) return x; if (x instanceof Container) { Component y = named((Container) x, n); if (y != null) return y; } }
    return null;
  }
  static ScenarioBrowser b; static final AtomicReference<Set<String>> started = new AtomicReference<>();
  /** Press Start, wait for the confirmation, run what (on the dialog), and say whether a game was started. */
  static JDialog press(java.util.function.Consumer<JDialog> what, String shot) throws Exception {
    started.set(null);
    SwingUtilities.invokeLater(() -> b.start.doClick());
    JDialog d = null; for (int i = 0; i < 100 && d == null; i++) { Thread.sleep(50); JDialog x = b.confirmDialog; if (x != null && x.isShowing()) d = x; }
    if (d == null) return null;
    final JDialog dd = d;
    if (shot != null) SwingUtilities.invokeAndWait(() -> {
      BufferedImage im = new BufferedImage(dd.getContentPane().getWidth(), dd.getContentPane().getHeight(), BufferedImage.TYPE_INT_RGB);
      Graphics2D g = im.createGraphics(); dd.getContentPane().paint(g); g.dispose();
      try { ImageIO.write(im, "png", new File(shot)); } catch (Exception e) { throw new RuntimeException(e); }
    });
    SwingUtilities.invokeAndWait(() -> what.accept(dd));
    for (int i = 0; i < 40 && b.confirmDialog != null; i++) Thread.sleep(50);
    SwingUtilities.invokeAndWait(() -> { });
    return d;
  }
  static void tickSquares() throws Exception {
    SwingUtilities.invokeAndWait(() -> { for (JCheckBox x : b.communityBoxes) if ("SQUARE_ADJ".equals(x.getActionCommand())) x.setSelected(true); });
  }
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : null;
    List<String> langs = new ArrayList<>(); for (int i = 1; i < a.length; i++) langs.add(a[i]); if (langs.isEmpty()) langs.add("en");
    for (String lang : langs) {
      I18n.setLanguage(lang);
      SwingUtilities.invokeAndWait(() -> {
        b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "check", (x, y) -> started.set(b.chosenOptions()));
        JFrame f = new JFrame(); f.add(b); f.pack(); f.setVisible(true);
        ScenarioBrowser.presetScenario("LC01"); b.applyFirstBattle();
      });
      check(b.selected != null && "LC01".equals(b.selected.code), lang + ": Maida (LC01) selected");
      // nothing ticked: no question
      SwingUtilities.invokeAndWait(() -> { started.set(null); b.start.doClick(); });
      check(started.get() != null && b.confirmDialog == null, lang + ": no Community rule ticked: starts at once");
      tickSquares();
      JDialog d = press(x -> ((JButton) named(x.getContentPane(), "ui.crules.confirmCancel")).doClick(), out == null ? null : out + "/variant-confirm-" + lang + ".png");
      check(d != null, lang + ": Squares hold ticked: Start asks first");
      check(started.get() == null, lang + ": Cancel starts nothing");
      boolean still = false; for (JCheckBox x : b.communityBoxes) if ("SQUARE_ADJ".equals(x.getActionCommand()) && x.isSelected()) still = true;
      check(still, lang + ": and leaves the tick as it was");
      if (!lang.equals("en")) { SwingUtilities.invokeAndWait(() -> SwingUtilities.getWindowAncestor(b).dispose()); continue; }
      press(x -> ((JButton) named(x.getContentPane(), "ui.crules.confirmStart")).doClick(), null);
      check(started.get() != null && started.get().contains("SQUARE_ADJ"), "Start starts with Squares hold");
      tickSquares();
      press(x -> { ((JCheckBox) named(x.getContentPane(), "ui.crules.confirmNone")).setSelected(true); ((JButton) named(x.getContentPane(), "ui.crules.confirmStart")).doClick(); }, null);
      check(started.get() != null && CommunityRules.variants(started.get()).isEmpty(), "the tick starts without any Community rules: " + started.get());
      boolean off = true; for (JCheckBox x : b.communityBoxes) if (x.isSelected()) off = false;
      check(off, "and the browser shows them unticked");
      SwingUtilities.invokeAndWait(() -> SwingUtilities.getWindowAncestor(b).dispose());
    }
    I18n.setLanguage("en");
    // the tour and the set-out prompt
    Scenario lc = null; for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if ("LC01".equals(s.code)) lc = s; }
    Game with = new Game(lc); with.start(new TreeSet<>(Arrays.asList("SQUARE_ADJ")));
    Game without = new Game(lc); without.start(new TreeSet<>());
    List<String[]> tw = Tour.steps(with, Tour.NORMAL), to = Tour.steps(without, Tour.NORMAL);
    String last = tw.get(tw.size() - 1)[1];
    check(tw.size() == to.size() + (to.size() == 1 && to.get(0)[1].equals(I18n.t("ui.tour.noRules")) ? 0 : 1) && last.contains("Squares hold against cavalry"), "Special rules tour: a step for Squares hold: " + last);
    List<String[]> tut = Tour.steps(with, Tour.TUTORIAL); boolean inTut = false; for (String[] s : tut) if (s[1].contains("Squares hold against cavalry")) inTut = true;
    check(inTut, "the Tutorial tour covers it too");
    check(GamePanel.readyVariants(with).contains("Squares hold against cavalry") && GamePanel.readyVariants(without).isEmpty(), "set-out prompt: " + GamePanel.readyVariants(with));
    Game gx = null; for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if ("GX01".equals(s.code)) { gx = new Game(s); gx.start(new TreeSet<>(Arrays.asList("RUSSIAN_PAPER", "SUVOROV", "NAP_UNWELL")));} }
    if (gx != null) { int n = 0; for (String[] s : Tour.steps(gx, Tour.NORMAL)) if (s[1].startsWith("Community rule in play")) n++; check(n == 3, "GX01 with three Community rules: three steps (" + n + ")"); }
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }
}

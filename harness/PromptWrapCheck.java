// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The prompt's question never lies under its answers (core PromptWrap, v0.259.0; register promptWrap.check): the real
 * prompt strip laid out at both core BrowserFrame.CHECK_SIZES, then again with BrowserFrame.macFonts(), in English and the
 * longest languages (German, French), with the widest answers Napoleonics offers (flags to ignore with Iron Will and Stay;
 * a combat answer with its cards) and a long question. Fails on any PromptWrap.overlaps fault.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/PromptWrapCheck.java
 *   xvfb-run -a -s '-screen 0 1600x1000x24' java -cp "build/mod:$V/*" ccnue.ui.PromptWrapCheck [outDir]
 */
public final class PromptWrapCheck {
  static int fails, checks;
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : null; if (out != null) new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals("B003")) sc = q; }
    for (int mac = 0; mac < 2; mac++) {
      if (mac == 1) SwingUtilities.invokeAndWait(ccue.ui.BrowserFrame::macFonts);
      final int macOn = mac;
      for (int[] size : ccue.ui.BrowserFrame.CHECK_SIZES) for (String lang : new String[] { "en", "de", "fr" }) {
        I18n.setLanguage(lang);
        Game g = new Game(sc, new Random(3)); g.start(new HashSet<>());
        Standalone[] s = { null }; JFrame[] f = { null };
        SwingUtilities.invokeAndWait(() -> { s[0] = new Standalone(g); s[0].panel = new GamePanel(s[0]); s[0].panel.tourStep = -1; s[0].panel.tourShown = true;
          f[0] = new JFrame("Napoleonics"); f[0].setContentPane(s[0].panel); f[0].setBounds(0, 0, size[0], size[1]); f[0].setVisible(true); s[0].panel.refresh(); s[0].panel.validate(); });
        GamePanel p = s[0].panel; Thread.sleep(400);
        String unit = "French Line Infantry with Marshal Ney", foe = "British Light Infantry with the Duke of Wellington";
        for (int kase = 0; kase < 3; kase++) {
          final int k = kase; String[] what = { null };
          SwingUtilities.invokeAndWait(() -> {
            p.promptButtons.removeAll();
            if (k == 0) {   // flags to ignore, with Iron Will counters, and Stay
              p.promptText.setText(I18n.t("prompt.retreat", unit, 2));
              p.button(I18n.t("ui.panel.retreatInFull"), () -> { }, ccue.ui.PromptKit.Role.OPTIONAL);
              for (int i = 1; i <= 2; i++) p.button(I18n.t("ui.panel.ignoreFlagsIW", i, i), () -> { }, ccue.ui.PromptKit.Role.COSTLY);
              p.button(I18n.t("ui.panel.stay"), () -> { }, ccue.ui.PromptKit.Role.OPTIONAL);
              what[0] = "flags with Iron Will";
            } else if (k == 1) {   // an answer to an attack: its question and two ways to answer
              p.promptText.setText(I18n.t("prompt.respondAttack", I18n.t("ui.side.TOP"), foe, unit, 4));
              p.button(I18n.t("ui.panel.ignoreFlags", 1), () -> { }, ccue.ui.PromptKit.Role.OPTIONAL);
              p.button(I18n.t("ui.panel.retreatInFull"), () -> { }, ccue.ui.PromptKit.Role.OPTIONAL);
              p.button(I18n.t("ui.panel.stay"), () -> { }, ccue.ui.PromptKit.Role.DECLINE);
              what[0] = "answer to an attack";
            } else {   // a long question with the widest answers: it must go under them or wrap beside them, never under
              p.promptText.setText(I18n.t("prompt.respond", unit + ", " + unit + ", " + unit, foe + ", " + foe));
              p.button(I18n.t("ui.panel.retreatInFull"), () -> { }, ccue.ui.PromptKit.Role.OPTIONAL);
              for (int i = 1; i <= 2; i++) p.button(I18n.t("ui.panel.ignoreFlagsIW", i, i), () -> { }, ccue.ui.PromptKit.Role.COSTLY);
              what[0] = "long question";
            }
            p.wrapPrompt(); f[0].validate(); Standalone.layout(f[0].getContentPane());
          });
          Thread.sleep(150);
          SwingUtilities.invokeAndWait(() -> {
            p.wrapPrompt(); f[0].validate(); Standalone.layout(f[0].getContentPane());
            List<String> bad = ccue.ui.PromptWrap.overlaps(p.prompt, p.promptText);
            boolean below = p.answersBelow || ((BorderLayout) p.promptRow.getLayout()).getLayoutComponent(BorderLayout.SOUTH) == p.promptButtons;
            String tag = size[0] + "x" + size[1] + (macOn == 1 ? " Mac fonts" : "") + " " + lang + " " + what[0] + (below ? " (answers below)" : " (answers beside)");
            checks++;
            if (bad.isEmpty()) System.out.println("ok   " + tag); else { fails++; System.out.println("FAIL " + tag + ": " + bad); }
          });
          if (out != null) {
            java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(p.prompt.getWidth(), p.prompt.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
            SwingUtilities.invokeAndWait(() -> { Graphics2D q = im.createGraphics(); p.prompt.paint(q); q.dispose(); });
            javax.imageio.ImageIO.write(im, "png", new File(out, "prompt-" + size[0] + "-" + mac + "-" + lang + "-" + kase + ".png"));
          }
        }
        SwingUtilities.invokeAndWait(() -> f[0].dispose());
      }
    }
    I18n.setLanguage("en");
    System.out.println(checks + " prompts laid out; " + (fails == 0 ? "ALL OK" : fails + " FAILED"));
    System.exit(fails == 0 ? 0 : 1);
  }
}

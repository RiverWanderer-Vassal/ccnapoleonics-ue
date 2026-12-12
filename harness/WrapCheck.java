// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;

/**
 * Core standard "Wrap, never truncate" (Mark, 25 Nov 2026): no on-screen message, status line, label or caption is cut
 * short. At the benchmark size (1440 x 875, -Dccnue.w/-Dccnue.h), in each language given (-Dccnue.langs=en,de,…; default
 * all eleven) this shows the scenario browser on every scenario, then plays random games through the interface, drawing
 * the whole screen after every step; it fails on any Swing label or button whose text Swing would cut ("...") and on any
 * painted text TextFit.cut records (a place with no room to grow).
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/WrapCheck.java
 *   xvfb-run -a java -Dccnue.art=art -cp "/tmp/h:build/mod:$V/*" ccnue.ui.WrapCheck [steps per game, default 60] [games, default 12]
 */
public final class WrapCheck {
  static final Map<String, String> found = new TreeMap<>();
  static int screens;
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    int steps = a.length > 0 ? Integer.parseInt(a[0]) : 60, games = a.length > 1 ? Integer.parseInt(a[1]) : 12;
    int W = Integer.getInteger("ccnue.w", 1440), H = Integer.getInteger("ccnue.h", 875);
    BufferedImage im = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    String[] langs = System.getProperty("ccnue.langs", "en,da,de,es,fr,it,ja,ko,nl,pl,zh").split(",");
    java.util.List<String> texts = Scenario.builtIn();
    for (String lang : langs) {
      I18n.setLanguage(lang);
      ScenarioBrowser[] bh = new ScenarioBrowser[1];
      JFrame[] fr = new JFrame[1];
      SwingUtilities.invokeAndWait(() -> { bh[0] = new ScenarioBrowser(texts, null, Collections.emptySet(), "wrap", (x, y) -> {}); fr[0] = shown(bh[0], W, H); lay(bh[0]); });
      ScenarioBrowser b = bh[0];
      for (Scenario s : new ArrayList<>(b.all)) {   // the events a choice queues (a label's new height) run before it is looked at, as live
        SwingUtilities.invokeAndWait(() -> { b.select(s); lay(b); });
        SwingUtilities.invokeAndWait(() -> lay(b));
        SwingUtilities.invokeAndWait(() -> { lay(b); look(b, im, lang + " browser " + s.code); });
      }
      SwingUtilities.invokeAndWait(() -> fr[0].dispose());
      java.util.List<String> order = new ArrayList<>(texts); Collections.shuffle(order, new Random(lang.hashCode()));
      int played = 0;
      for (String text : order) {
        if (played >= games) break;
        Scenario sc; try { sc = Scenario.parse(text); } catch (RuntimeException e) { continue; }
        played++;
        String code = lang + " " + sc.code;
        SwingUtilities.invokeAndWait(() -> {
          Game g = new Game(sc, new Random(code.hashCode()));
          Standalone s = new Standalone(g); GamePanel p = s.panel = new GamePanel(s);
          JFrame f = shown(p, W, H); Standalone.layout(p);
          Random r = new Random(code.hashCode() + 1);
          try {
            g.start(); lay(p); p.refresh(); lay(p); look(p, im, code + " start");   // laid out first: what fits itself to its width (the rules button) sees its width, as its resize event does live
            for (int i = 0; i < steps && g.phase() != Game.Phase.OVER; i++) {
              Decision d = g.decision();
              if (d != null && (d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) && !d.pieces.isEmpty()) p.board().selected = d.pieces.get(0);
              p.refreshPrompt(); lay(p); look(p, im, code + " step " + g.historySize() + " " + (d == null ? "" : d.kind));
              p.board().selected = null;
              Action ra; try { ra = RandomPlayer.choose(g, r); } catch (RuntimeException e) { break; }
              if (ra == null) break;
              g.apply(ra); p.refresh(); lay(p);
              look(p, im, code + " step " + g.historySize());
            }
          } catch (RuntimeException ex) { System.out.println("UI FAIL " + code + ": " + ex); ex.printStackTrace(System.out); found.put("UI FAIL " + code, ex.toString()); }
          f.dispose();
        });
      }
    }
    System.out.println("WRAP CHECK: " + screens + " screens drawn at " + W + "x" + H + " in " + langs.length + " languages, " + found.size() + " texts cut");
    for (Map.Entry<String, String> e : found.entrySet()) System.out.println("CUT " + e.getKey() + "   [first seen: " + e.getValue() + "]");
    System.out.println(found.isEmpty() ? "WRAP OK" : "WRAP FAIL");
    System.exit(found.isEmpty() ? 0 : 1);
  }
  static void look(JComponent c, BufferedImage im, String where) {
    TextFit.CUTS.clear();
    Graphics2D gr = im.createGraphics(); c.printAll(gr); gr.dispose(); screens++;
    for (String s : TextFit.scan(c)) found.putIfAbsent(s, where);
    synchronized (TextFit.CUTS) { for (String s : TextFit.CUTS) found.putIfAbsent("painted " + s, where); }
  }
  /** In a real window (xvfb), as live: Swing lays out only what can be shown, so a label that grows to its wrapped
   *  height is honoured only there. */
  static JFrame shown(JComponent c, int w, int h) {
    JFrame f = new JFrame(); f.setUndecorated(true); f.setContentPane(c); f.setSize(w, h); f.setVisible(true); f.validate(); return f;
  }
  static void lay(Component c) { lay1(c); lay1(c); }   // twice: a label that wraps asks for its height once it knows its width
  static void lay1(Component c) { c.doLayout(); if (c instanceof Container) for (Component k : ((Container) c).getComponents()) lay1(k); c.validate(); }
}

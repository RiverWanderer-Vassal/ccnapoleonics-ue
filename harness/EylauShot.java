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
 * Pictures of Mark's Eylau game (R207 against the computer, 0.1.137, 11 Nov 2026) at the 13" benchmark, for his UI notes:
 * the game replayed from harness/fixtures/R207-Eylau-26111101.hist to a step, then drawn. Uses only what main has too, so
 * the same pictures can be drawn before and after a change.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/EylauShot.java
 *   java -Djava.awt.headless=true -Dccnue.w=1440 -Dccnue.h=875 -Dccnue.art=<art> -cp "build/mod:$V/*" ccnue.ui.EylauShot <outdir> <what> ...
 * what:
 *   at K NAME [ring]             the board after K actions (settled: no animation playing); ring: the ring option on (when the build has it)
 *   play K NAME MS,MS,... [MS@K2,...]  the board at K-1, then action K played as it happens, drawn MS after it; then
 *                                action K2 played MS after action K, and so on
 *   zoom K NAME X Y W H [ring]   a close-up of the board after K actions (screen pixels, drawn at twice the size)
 *   stats NAME                   the Statistics tab at the end of the game
 */
public final class EylauShot {
  public static void main(String[] a) throws Exception {
    if (a.length > 1 && a[1].equals("play")) { play(a); System.exit(0); }
    int[] rc = { 0 };
    SwingUtilities.invokeAndWait(() -> { try { run(a); } catch (Throwable t) { t.printStackTrace(); rc[0] = 1; } });
    System.exit(rc[0]);
  }
  static List<String> hist() throws Exception {
    String f = System.getProperty("eylau.hist", "harness/fixtures/R207-Eylau-26111101.hist");
    List<String> h = new ArrayList<>(); for (String l : Files.readAllLines(Paths.get(f))) if (!l.startsWith("#") && !l.isEmpty()) h.add(l);
    return h;
  }
  static Scenario scen() { String c = System.getProperty("eylau.scen", "R207"); for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(c)) return s; } throw new IllegalStateException(c); }
  static void ring(boolean on) {
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) if (o.name().equals("RING_DICE")) ViewOptions.setQuiet(o, on);
  }
  static Standalone at(int k) throws Exception {
    Game g = Game.replay(scen(), hist().subList(0, k));
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.board.setFlipped(false);   // Mark's view: the French (BOTTOM) at the bottom
    s.panel.refresh();
    return s;
  }
  /** Action K played as it happens: the Swing timers run (the waiting is done off the event thread), each picture drawn on it. */
  static void play(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    int k = Integer.parseInt(a[2]);
    Standalone[] s = new Standalone[1]; long[] t0 = new long[1];
    SwingUtilities.invokeAndWait(() -> { try {
      Standalone.setArt(System.getProperty("ccnue.art", "art"));
      s[0] = at(k - 1);
      Standalone.snap(s[0], out + "/" + a[3] + "_start.png");   // drawn once first: the art loaded, so the times below are true
      for (String f : new String[] { "die_INFANTRY.png" }) Art.get(f);
      s[0].game.applyRecorded(ccnue.engine.Action.decode(hist().get(k - 1)));
      t0[0] = System.currentTimeMillis(); s[0].panel.refresh();
    } catch (Exception e) { throw new RuntimeException(e); } });
    // later actions (optional): "MS@K,..." plays action K at MS after the first
    TreeMap<Long, Integer> then = new TreeMap<>();
    if (a.length > 5) for (String e : a[5].split(",")) { String[] p = e.split("@"); then.put(Long.parseLong(p[0]), Integer.parseInt(p[1])); }
    for (String ms : a[4].split(",")) {
      long until = t0[0] + Long.parseLong(ms);
      for (Map.Entry<Long, Integer> e : new ArrayList<>(then.headMap(Long.parseLong(ms), true).entrySet())) {
        while (System.currentTimeMillis() < t0[0] + e.getKey()) Thread.sleep(5);
        int kk = e.getValue(); then.remove(e.getKey());
        SwingUtilities.invokeAndWait(() -> { try { s[0].game.applyRecorded(ccnue.engine.Action.decode(hist().get(kk - 1))); s[0].panel.refresh(); } catch (Exception x) { throw new RuntimeException(x); } });
      }
      while (System.currentTimeMillis() < until) Thread.sleep(5);
      SwingUtilities.invokeAndWait(() -> { try {
        Standalone.snap(s[0], out + "/" + a[3] + "_" + ms + "ms.png");
        System.out.println(a[3] + " " + ms + "ms: prompt buttons " + s[0].panel.promptButtons.getComponentCount() + ", board busy " + s[0].panel.board.busy() + ", tray " + s[0].panel.board.trayFrom + "/" + s[0].game.rolls.size() + " start+" + (s[0].panel.board.trayStart - t0[0]));
      } catch (Exception e) { throw new RuntimeException(e); } });
    }
  }
  static void run(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    String what = a[1];
    if (what.equals("at")) {
      ring(a.length > 4 && a[4].equals("ring"));
      Standalone s = at(Integer.parseInt(a[2]));
      Standalone.snap(s, out + "/" + a[3] + ".png");
    } else if (what.equals("zoom")) {
      ring(a.length > 8 && a[8].equals("ring"));
      Standalone s = at(Integer.parseInt(a[2]));
      Standalone.snap(s, out + "/" + a[3] + "_full.png");
      BufferedImage full = ImageIO.read(new File(out + "/" + a[3] + "_full.png"));
      int x = Integer.parseInt(a[4]), y = Integer.parseInt(a[5]), w = Integer.parseInt(a[6]), h = Integer.parseInt(a[7]);
      BufferedImage z = new BufferedImage(w * 2, h * 2, BufferedImage.TYPE_INT_RGB);
      Graphics2D g = z.createGraphics(); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.drawImage(full.getSubimage(x, y, w, h), 0, 0, w * 2, h * 2, null); g.dispose();
      ImageIO.write(z, "png", new File(out + "/" + a[3] + ".png"));
      new File(out + "/" + a[3] + "_full.png").delete();
    } else if (what.equals("stats")) {
      List<String> h = hist(); Game g = Game.replay(scen(), h);
      String html = GameStats.html(g.scenario, h);
      PlayerAids.game = () -> g;
      JTabbedPane tabs = new JTabbedPane(); GameStats st = new GameStats(() -> g); tabs.addTab(I18n.t("ui.panel.battleNotes"), new JLabel()); tabs.addTab(I18n.t("ui.aids.tabStats"), st); tabs.setSelectedIndex(1);
      JPanel win = new JPanel(new BorderLayout()); win.add(tabs);
      for (Component c : st.getComponents()) if (c instanceof JScrollPane) { JEditorPane p = (JEditorPane) ((JScrollPane) c).getViewport().getView(); p.setText(html); }
      // the whole page, not just the window's first screen
      JEditorPane ep = new JEditorPane("text/html", html); ep.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE); ep.setFont(new JLabel().getFont());
      ep.setSize(1000, 10); ep.setSize(1000, ep.getPreferredSize().height);
      BufferedImage im = new BufferedImage(ep.getWidth(), ep.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D gr = im.createGraphics(); ep.printAll(gr); gr.dispose();
      ImageIO.write(im, "png", new File(out + "/" + a[2] + ".png"));
    }
  }
}

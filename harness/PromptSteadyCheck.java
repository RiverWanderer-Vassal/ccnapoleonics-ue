// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import java.util.*;
import ccnue.engine.Action;
import javax.swing.*;

/**
 * The battlefield keeps its size while a card is raised and played (Mark, 11 Dec 2026, Classic Vassal: "when a card is
 * selected the screen shrinks and then enlarges again when it is played ... very distracting"): the prompt bar is the
 * same height with and without the card's face ahead of the sentence, and with and without its Play and Cancel buttons.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/PromptSteadyCheck.java
 *   xvfb-run java -Dccnue.art=<art> -cp "build/mod:$V/*" ccnue.ui.PromptSteadyCheck
 */
public final class PromptSteadyCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  /** Every part's size, for comparing before and after. */
  static String sizes(GamePanel p) {
    StringBuilder b = new StringBuilder();
    for (javax.swing.JComponent k : new javax.swing.JComponent[] { p.board, p.prompt, p.hand, p.rowTop, p.rowBottom, p.band, p.bandHand })
      b.append(k.isVisible() ? k.getWidth() + "x" + k.getHeight() : "-").append(' ');
    return b.toString().trim();
  }
  static void paint(javax.swing.JComponent b) {
    if (b.getWidth() <= 0 || b.getHeight() <= 0) return;
    java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(b.getWidth(), b.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
    java.awt.Graphics2D gr = im.createGraphics(); b.paint(gr); gr.dispose();
  }
  /** Each hand layout (Mark, 11 Dec 2026: "For horizontal hand panels, the card needs to go to the size (I guess), to stop
   *  the same problem?"): raising a card changes no part's size, and the raised card stays inside its hand's room. */
  static void layouts(Scenario sc, List<String> hist, int step) {
    for (boolean classic : new boolean[] { true, false })
      for (String lay : new String[] { "COLUMN", "ROWS", "BAND" }) {
        GamePanel.classicLook = classic; ViewOptions.setHandLayout(lay);
        Game g = Game.replay(sc, hist.subList(0, step));
        Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
        s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh(); s.panel.placeHands(); Standalone.layout(s.panel);
        String tag = (classic ? "Classic" : "Updated") + " " + lay + ": ";
        String before = sizes(s.panel);
        for (Card cd : new LinkedHashSet<>(g.decision().cards)) {
          s.panel.selectedCard = cd; s.panel.refresh(); s.panel.placeHands(); Standalone.layout(s.panel);
          String after = sizes(s.panel);
          boolean inside = true; String where = "";
          for (GamePanel.HandBar hb : new GamePanel.HandBar[] { s.panel.hand, s.panel.rowTop, s.panel.rowBottom, s.panel.bandHand }) {
            if (!hb.isVisible()) continue; paint(hb);
            int i = hb.cards.indexOf(cd); if (i < 0) continue;
            java.awt.Rectangle r = hb.rects.get(i); where = r.toString().replace("java.awt.Rectangle", "") + " in " + hb.getWidth() + "x" + hb.getHeight();
            if (r.y < 0 || r.y + r.height > hb.getHeight()) inside = false;
          }
          check(after.equals(before) && inside, tag + cd + " raised: " + before + (after.equals(before) ? "" : " -> " + after) + "; card " + where);
          s.panel.selectedCard = null; s.panel.selectedPos = -1; s.panel.refresh(); s.panel.placeHands(); Standalone.layout(s.panel);
          check(sizes(s.panel).equals(before), tag + cd + " put back: same sizes");
        }
      }
    ViewOptions.setHandLayout("AUTO");
  }

  /** Larger screens (Mark, 11 Dec 2026): the bar, and the card's face in it, grow with the window, and still nothing moves
   *  when a card is raised. */
  static void screens(Scenario sc, List<String> hist, int step) {
    int lastIcon = 0;
    for (int[] wh : new int[][] { { 1440, 875 }, { 1920, 1080 }, { 2560, 1440 } }) {
      GamePanel.classicLook = true;
      Game g = Game.replay(sc, hist.subList(0, step));
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
      s.panel.setSize(wh[0], wh[1]); Standalone.layout(s.panel); s.panel.refresh(); Standalone.layout(s.panel);
      String before = sizes(s.panel);
      Card cd = g.decision().cards.get(0);
      s.panel.selectedCard = cd; s.panel.refresh(); Standalone.layout(s.panel);
      int ic = s.panel.promptText.getIcon() == null ? 0 : s.panel.promptText.getIcon().getIconHeight();
      check(sizes(s.panel).equals(before) && ic >= lastIcon, wh[0] + "x" + wh[1] + ": " + cd + " raised, card face " + ic + " px, bar " + s.panel.prompt.getHeight() + ": " + before);
      lastIcon = ic;
    }
  }

  static void run() throws Exception {
    List<String> hist = new ArrayList<>();
    for (String l : java.nio.file.Files.readAllLines(java.nio.file.Paths.get("harness/fixtures/B002-Rolica2-26111201.hist"))) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B002")) sc = Scenario.parse(t);
    int step = 0; { Game w = Game.replay(sc, Collections.<String>emptyList()); while (step < hist.size() && (w.decision() == null || w.decision().kind != Kind.PLAY_CARD)) w.applyRecorded(Action.decode(hist.get(step++))); }
    layouts(sc, hist, step);
    screens(sc, hist, step);
    for (boolean classic : new boolean[] { true, false }) {
      GamePanel.classicLook = classic;
      Game g = Game.replay(sc, hist.subList(0, step));
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
      s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh(); Standalone.layout(s.panel);
      Decision d = g.decision();
      check(d != null && d.kind == Kind.PLAY_CARD, (classic ? "Classic" : "Updated") + ": " + sc.code + " opens on a card to play");
      int ph = s.panel.prompt.getHeight(), bh = s.panel.board.getHeight();
      for (Card cd : new LinkedHashSet<>(d.cards)) {
        s.panel.selectedCard = cd; s.panel.refresh(); Standalone.layout(s.panel);
        int ph2 = s.panel.prompt.getHeight(), bh2 = s.panel.board.getHeight();
        check(ph2 == ph && bh2 == bh, (classic ? "Classic" : "Updated") + ": " + cd + " raised: prompt " + ph + " -> " + ph2 + ", battlefield " + bh + " -> " + bh2
            + " (icon " + (s.panel.promptText.getIcon() == null ? "none" : s.panel.promptText.getIcon().getIconHeight()) + ")");
        s.panel.selectedCard = null; s.panel.selectedPos = -1; s.panel.refresh(); Standalone.layout(s.panel);
        check(s.panel.prompt.getHeight() == ph && s.panel.board.getHeight() == bh, (classic ? "Classic" : "Updated") + ": " + cd + " put back: same size");
      }
      // against the computer: the step bar (Pause, Next move, Auto) comes and goes with the computer's steps, and the
      // battlefield stays put
      boolean[] toPlay = { false };
      ccue.ui.BotStepBar bar = new ccue.ui.BotStepBar(ccue.seat.BotSteps.SHARED, new ccue.ui.BotStepBar.Host() {
        public String botName() { return "BernaBot"; }
        public boolean botToPlay() { return toPlay[0]; }
        public void setPace(int i) { }
      });
      s.panel.botBar = bar; s.panel.prompt.add(bar, java.awt.BorderLayout.SOUTH);
      s.panel.refresh(); Standalone.layout(s.panel);
      int ph0 = s.panel.prompt.getHeight(), bh0 = s.panel.board.getHeight();
      for (int k = 0; k < 4; k++) {
        toPlay[0] = !toPlay[0]; bar.refresh(); s.panel.refresh(); Standalone.layout(s.panel);
        check(s.panel.prompt.getHeight() == ph0 && s.panel.board.getHeight() == bh0, (classic ? "Classic" : "Updated") + ": step bar " + (toPlay[0] ? "up" : "down")
            + ": prompt " + ph0 + " -> " + s.panel.prompt.getHeight() + ", battlefield " + bh0 + " -> " + s.panel.board.getHeight());
      }
      check(bh0 < bh, (classic ? "Classic" : "Updated") + ": the step bar's room is kept (" + bh + " -> " + bh0 + ")");
      Card cd = d.cards.get(0); s.panel.selectedCard = cd; s.panel.refresh(); Standalone.layout(s.panel);
      check(s.panel.prompt.getHeight() == ph0 && s.panel.board.getHeight() == bh0, (classic ? "Classic" : "Updated") + ": with the step bar, " + cd + " raised: same size");
      s.panel.selectedCard = null; s.panel.selectedPos = -1; bar.dispose();
    }
  }
}

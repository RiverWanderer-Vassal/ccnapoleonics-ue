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

  static void run() throws Exception {
    List<String> hist = new ArrayList<>();
    for (String l : java.nio.file.Files.readAllLines(java.nio.file.Paths.get("harness/fixtures/B002-Rolica2-26111201.hist"))) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B002")) sc = Scenario.parse(t);
    int step = 0; { Game w = Game.replay(sc, Collections.<String>emptyList()); while (step < hist.size() && (w.decision() == null || w.decision().kind != Kind.PLAY_CARD)) w.applyRecorded(Action.decode(hist.get(step++))); }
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

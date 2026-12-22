// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The answers in one fixed spot (0.1.493): three real games replayed step by step at 1440x875 in the Updated look, answers
 * on the right and on the left (left-handed): the battlefield never moves or changes size, the gold edge shows whenever
 * the game waits for an answer, and a lone Continue is green.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d <out> harness/FixedSpotCheck.java
 *   xvfb-run java -cp "build/mod:<out>:$V/*" ccnue.ui.FixedSpotCheck
 */
public final class FixedSpotCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static List<JButton> buttons(Container c, List<JButton> out) {
    for (Component k : c.getComponents()) { if (k instanceof JButton && k.isShowing()) out.add((JButton) k); if (k instanceof Container) buttons((Container) k, out); }
    return out;
  }
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static void run() throws Exception {
    for (String fx : new String[] { "B001-Rolica-26121101", "MD15-Riclev-26120101", "R207-Eylau-26111101" }) {
      List<String> hist = new ArrayList<>();
      for (String l : java.nio.file.Files.readAllLines(java.nio.file.Paths.get("harness/fixtures/" + fx + ".hist"))) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
      String code = fx.substring(0, fx.indexOf('-'));
      Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario p = Scenario.parse(t); if (p.code.equals(code)) sc = p; }
      for (boolean left : new boolean[] { false, true }) {
        GamePanel.classicLook = false; GamePanel.answersLeft = left;
        Game g = Game.replay(sc, Collections.<String>emptyList());
        Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
        JFrame f = new JFrame(); f.setContentPane(s.panel); f.setSize(1440, 875); f.setVisible(true); f.validate();
        s.panel.refresh(); f.validate(); Standalone.layout(s.panel);
        Rectangle board0 = null; int bad = 0, moved = 0, steps = 0, asks = 0, gold = 0, lone = 0, green = 0, sideOk = 0, sideAsks = 0; String firstMove = null;
        for (String line : hist) {
          try { g.applyRecorded(ccnue.engine.Action.decode(line)); } catch (RuntimeException e) { break; }
          s.panel.refresh(); f.validate(); Standalone.layout(s.panel); steps++;
          Rectangle b = SwingUtilities.convertRectangle(s.panel.board.getParent(), s.panel.board.getBounds(), f.getContentPane());
          if (board0 == null) board0 = b; else if (!b.equals(board0)) { moved++; if (firstMove == null) firstMove = "step " + steps + " " + line + ": " + board0 + " -> " + b; }
          List<JButton> bs = buttons(s.panel.prompt, new ArrayList<>());
          Decision d = g.decision();
          if (d != null && !bs.isEmpty()) {
            if (GamePanel.ASK_KINDS.contains(d.kind)) { asks++; if (s.panel.attention.shown()) gold++; }
            if (bs.size() == 1 && bs.get(0).getText() != null && bs.get(0).getText().contains(I18n.t("ui.panel.continue"))) { lone++; if (GamePanel.roleOf(bs.get(0)) == ccue.ui.PromptKit.Role.GO) green++; }
            // the answers keep their end of the strip
            sideAsks++; int mid = s.panel.prompt.getWidth() / 2; boolean ok = true;
            // the way on (the slot) at the strip's own end; the rest beside it on that half, unless many long answers fill more
            // than half the strip (MD15's arrivals: four unit names), which grow from that end
            JButton slot = left ? bs.get(0) : bs.get(bs.size() - 1); Rectangle sr = SwingUtilities.convertRectangle(slot.getParent(), slot.getBounds(), s.panel.prompt);
            int w = 0; for (JButton x : bs) w += x.getWidth();
            if (left ? sr.x > s.panel.prompt.getWidth() / 4 : sr.x + sr.width < s.panel.prompt.getWidth() * 3 / 4) ok = false;
            if (w < mid) for (JButton x : bs) { int cx = SwingUtilities.convertPoint(x, x.getWidth() / 2, 0, s.panel.prompt).x; if (left ? cx > mid : cx < mid) ok = false; }
            if (ok) sideOk++; else if (bad++ < 3) System.out.println("     off side: " + d.kind + " " + bs.stream().map(x -> x.getText() + "@" + SwingUtilities.convertPoint(x, x.getWidth() / 2, 0, s.panel.prompt).x).collect(java.util.stream.Collectors.joining(", ")) + " (strip " + s.panel.prompt.getWidth() + ")");
          }
        }
        String tag = code + (left ? " answers left" : " answers right") + ": ";
        check(moved == 0, tag + steps + " steps, battlefield " + board0 + (moved == 0 ? " never moved" : " moved " + moved + " times, first " + firstMove));
        check(gold == asks, tag + "gold edge at " + gold + " of " + asks + " questions");
        check(green == lone, tag + "lone Continue green " + green + " of " + lone);
        check(sideOk == sideAsks, tag + "answers on their side at " + sideOk + " of " + sideAsks);
        f.dispose();
      }
    }
    GamePanel.answersLeft = false;
  }
}

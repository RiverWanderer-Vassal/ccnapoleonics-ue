// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.Rectangle;
import java.util.*;
import javax.swing.*;

/** A tour's Back, Next and Start game / End tour keep their places on every page (core FixedButtons; Mark, 31 Dec 2026:
 *  "fix ccn buttons to (core) standard now used by the rest"): Back greyed on the first page, Next greyed on the last,
 *  in every tour kind, both hands, the UE and Classic looks, before the game and during it.
 *  xvfb-run java -cp "build/mod:<out>:$V/*" ccnue.ui.TourButtonsCheck */
public final class TourButtonsCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static void run() throws Exception {
    int pages = 0;
    for (boolean classic : new boolean[] { false, true }) for (boolean left : new boolean[] { false, true }) for (String code : new String[] { "B001", "B008", "MD15" }) {
      String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) text = t;
      if (text == null) continue;
      GamePanel.classicLook = classic;
      Game g = new Game(Scenario.parse(text), new Random(1)); g.start(Collections.emptySet());
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourShown = true;
      s.panel.setSize(1440, 875); Standalone.layout(s.panel);
      GamePanel.setAnswersLeft(left);
      for (int mode : new int[] { Tour.NORMAL, Tour.TUTORIAL, Tour.UNITS, Tour.TERRAIN, Tour.OBJECTIVES, Tour.LEADERS }) {
        s.panel.tourMode = mode; int n = Tour.steps(g, mode).size(); if (n < 2) continue;
        Map<String, Rectangle> first = null; String where = code + " mode " + mode + (classic ? " Classic" : "") + (left ? " left-handed" : "");
        for (int i = 0; i < n; i++) {
          s.panel.tourStep = i; s.panel.refresh(); SectionOnCardCheck.flush(); Standalone.layout(s.panel); s.panel.validate();
          Map<String, Rectangle> now = new LinkedHashMap<>();
          for (Map.Entry<String, Rectangle> e : s.panel.tourFixed.places().entrySet()) now.put(e.getKey(), SwingUtilities.convertRectangle(s.panel.tourFixed, e.getValue(), s.panel));
          pages++;
          check(now.keySet().equals(new HashSet<>(Arrays.asList("back", "next", "end"))) , where + " page " + (i + 1) + ": places " + now.keySet());
          // across, as core FixedButtons.moved counts it (the strip itself may grow taller with a longer page)
          if (first == null) first = now; else for (String k : first.keySet()) { Rectangle w0 = first.get(k), w1 = now.get(k); check(w1 != null && w0.x == w1.x && w0.width == w1.width, where + " page " + (i + 1) + ": " + k + " moved " + w0 + " -> " + w1); }
          JButton back = button(s.panel.tourFixed, I18n.t("ui.panel.tourBack")), next = button(s.panel.tourFixed, I18n.t("ui.panel.tourNext"));
          check(back != null && back.isEnabled() == (i > 0), where + " page " + (i + 1) + ": Back " + (i > 0 ? "live" : "greyed"));
          check(next != null && next.isEnabled() == (i < n - 1), where + " page " + (i + 1) + ": Next " + (i < n - 1 ? "live" : "greyed"));
        }
      }
    }
    GamePanel.classicLook = false;
    check(pages > 50, "pages stepped: " + pages);
  }
  static JButton button(java.awt.Container c, String text) {
    for (java.awt.Component x : c.getComponents()) {
      if (x instanceof JButton && ccue.ui.PromptKit.text((JButton) x).equals(text)) return (JButton) x;
      if (x instanceof java.awt.Container) { JButton b = button((java.awt.Container) x, text); if (b != null) return b; }
    }
    return null;
  }
}

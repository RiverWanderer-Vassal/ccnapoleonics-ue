// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import java.awt.event.MouseEvent;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * A second click on a unit picked up in the movement phase (Mark's Hougoumont game, 23 Nov 2026, [t4.4.94], [t8.2.235]:
 * each extra click on the British Foot Artillery about to fire, and on Byng, took its order back and the next click gave it
 * again; harness/fixtures/M518-Hougoumont-26112301.hist, British turn 5, step 113). Now the second click puts the unit
 * down and it keeps its order; the order is taken back only from the right-click menu.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/SecondClickCheck.java
 *   java -cp "build/mod:$V/*" ccnue.ui.SecondClickCheck   (with a display, e.g. xvfb-run)
 */
public final class SecondClickCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static MouseEvent click(JComponent on) { return new MouseEvent(on, MouseEvent.MOUSE_CLICKED, 0, 0, 10, 10, 1, false); }

  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static void run() throws Exception {
    List<String> hist = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/M518-Hougoumont-26112301.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("M518")) sc = Scenario.parse(t);
    Game g = Game.replay(sc, hist.subList(0, 113));   // British turn 5, movement: the Foot Artillery ordered, not yet moved
    check(hist.get(113).startsWith("UNORDER|"), "the game: step 113 took an order back (" + hist.get(113) + ")");
    Piece art = g.piece(Integer.parseInt(hist.get(113).split("\\|")[1]));
    Decision d = g.decision();
    check(d != null && d.kind == Kind.MOVE && art.ordered && d.pieces.contains(art.id), "the movement phase, " + art.type.code + " ordered and free to move");
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh();
    BoardCanvas b = s.panel.board;
    int before = g.historySize();
    b.click(art.hex, click(b));
    check(b.selected != null && b.selected == art.id, "the first click picks it up");
    b.click(art.hex, click(b));
    check(g.historySize() == before && art.ordered, "the second click sends no UNORDER: it keeps its order");
    check(b.selected == null, "the second click puts it down");
    b.click(art.hex, click(b));
    check(b.selected != null && b.selected == art.id && g.historySize() == before, "a third click picks it up again, nothing sent");
    check(g.lateUnorderable().contains(art.id), "its order may still be taken back (right-click menu)");
  }
}

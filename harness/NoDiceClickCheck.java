// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Game.Phase;
import ccue.engine.Msg;
import java.awt.event.MouseEvent;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * Marc's Crossing the Douro (25 Dec 2026, CCN 0.1.517, game 514ddb, vassal-module-issues #195; fixture
 * harness/fixtures/WO02-Marc-26122501.hist, step 135): British turn 6, Probe Left Flank, the Grenadiers moved and the
 * one-block Portuguese Line stayed in the fordable river next to the French Line. With -1 die for the river it has no
 * dice, so no target; each click on it opened movement again, unexplained ("the game jumps back to Movement ... loops
 * forever"). Now the first click says why it cannot battle and a second click opens movement.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/NoDiceClickCheck.java
 *   xvfb-run java -cp "build/mod:$V/*" ccnue.ui.NoDiceClickCheck
 */
public final class NoDiceClickCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static MouseEvent click(JComponent on, int n) { return new MouseEvent(on, MouseEvent.MOUSE_CLICKED, 0, 0, 10, 10, n, false); }

  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static void run() throws Exception {
    List<String> hist = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/WO02-Marc-26122501.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("WO02")) sc = Scenario.parse(t);
    { Game all = Game.replay(sc, hist); check(all.historySize() == hist.size(), "the report's " + hist.size() + " actions replay"); }
    Game g = Game.replay(sc, hist.subList(0, 135));
    Decision d = g.decision();
    Piece line = g.piece(13), gren = g.piece(14);
    check(d != null && d.kind == Kind.COMBAT && d.pieces.equals(Collections.singletonList(14)), "combat: only the Grenadiers can battle (" + d + ")");
    check(line.blocks == 1 && g.board.terrain(line.hex) == Board.Terrain.FORDABLE_RIVER && g.lateMovable(line), "the Portuguese Line: one block, in the fordable river, ordered and yet to move");
    Msg why = Combat.noDiceWhy(g, line);
    check(why != null, "the engine says why it cannot battle: " + (why == null ? "-" : I18n.r(g, why)));
    check(Combat.noDiceWhy(g, gren) == null, "and nothing for the Grenadiers, which can battle");

    Panelled p = new Panelled(g);
    int before = g.historySize();
    p.b.click(line.hex, click(p.b, 1));
    String said = p.s.panel.flashText == null ? "" : p.s.panel.flashText;
    check(p.s.game().historySize() == before && p.s.game().phase() == Phase.COMBAT, "a click on the Portuguese Line sends nothing: combat stays");
    check(said.contains("no dice") && said.contains("again"), "and says why, and how to move it: " + said);
    p.b.click(line.hex, click(p.b, 2));
    check(p.s.game().historySize() == before, "the same click's double sends nothing");
    p.b.click(line.hex, click(p.b, 1));
    check(p.s.game().historySize() == before + 1 && p.s.game().phase() == Phase.MOVE, "a second click opens movement for it, as before");

    // the Grenadiers still attack at once
    Game x = Game.replay(sc, hist.subList(0, 135)); Panelled q = new Panelled(x);
    q.b.click(x.piece(14).hex, click(q.b, 1));
    check(q.b.selected != null && q.b.selected == 14, "a click on the Grenadiers picks them to battle");
  }

  static final class Panelled {
    final Standalone s; final BoardCanvas b;
    Panelled(Game g) {
      s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
      s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh(); b = s.panel.board;
    }
  }
}

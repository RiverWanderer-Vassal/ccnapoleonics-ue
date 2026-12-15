// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.nio.file.*;
import java.util.*;

/**
 * The attacker left selected from the move phase (Mark, 15 Dec 2026, Roliça #42e8ad: "I thought I battled first with the
 * Light Infantry", and the Line, the last unit moved, battled). Replays the game's log to the combat phase after the Line's
 * move, the Line left selected: a click on the French Light Infantry, which the British Light Infantry could battle too,
 * battles with neither and outlines both; then the British Light Infantry and the target: it battles with the Light Infantry.
 * A unit clicked in this combat phase still battles at once.
 * Under xvfb: bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/PickAttackerCheck.java
 *   xvfb-run -a java -cp "build/mod:$V/*" ccnue.ui.PickAttackerCheck <CCNB001-...-42e8ad.vlog>
 * (the log is in the project's files, ccn-logs/rolica-bernabot-2026-12-15/, not in this repo).
 */
public final class PickAttackerCheck {
  static int fails;
  static void check(boolean ok, String what) { System.out.println((ok ? "  ok   " : "  FAIL ") + what); if (!ok) fails++; }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    ccue.results.GameLog log = ccue.results.GameLog.parse(String.join("\u001b", ccue.vlog.SavedGame.flat(ccue.results.GameLog.decode(Paths.get(a[0])))), "CCN6S", "CCN6A");
    String text = null; Set<String> seen = new HashSet<>();
    for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); String k = q.name + (q.date.isEmpty() ? "" : " — " + q.date); if (!seen.add(k)) k += " (" + q.code + ")"; if (log.scenarioRef.equals(k)) text = t; }
    Game g = Game.replay(Scenario.parse(text), log.history.subList(0, 194));
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
    GamePanel p = s.panel; p.refresh(); p.setSize(1440, 875); Standalone.layout(p);
    BoardCanvas b = p.board; b.userZoom = 1; b.panX = b.panY = 0; b.layoutView();
    Hex target = Board.parse("8,6"), light = Board.parse("9,5");
    check(b.g().decision().kind == Decision.Kind.COMBAT, "combat phase");
    b.selected = 13;   // the Line, left selected from its move
    int h0 = b.g().historySize();
    click(b, target);
    check(b.g().historySize() == h0, "the target clicked: no battle with the Line left selected");
    check(b.selected == null && b.stillToMove.containsAll(Arrays.asList(10, 13)), "both units that could battle it outlined " + b.stillToMove);
    click(b, light); click(b, target);
    String last = b.g().encodedHistory().get(b.g().historySize() - 1);
    check(last.startsWith("ATTACK|10|8,6"), "the Light Infantry clicked, then the target: it battles (" + last.replaceAll("\\|~S.*", "") + ")");
    System.out.println(fails == 0 ? "ALL OK" : "FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
  static void click(BoardCanvas b, Hex h) {
    Point2D c = b.centre(h); Point2D sp = b.toScreen(c.getX(), c.getY());
    b.click(h, new MouseEvent(b, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, (int) sp.getX(), (int) sp.getY(), 1, false, MouseEvent.BUTTON1));
  }
}

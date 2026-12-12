// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * The reinforcement track waits for its dice (Mark, 1 Dec 2026: "watch out that the reinforcement track is not updated
 * until the reinforcement dice roll has settled on the board"): MD15 with Paul (harness/fixtures/MD15-Paul-26113001.hist),
 * each timeline roll that moves the count. The track shows the old count while the dice land, the new one after.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/TrackSettleCheck.java
 *   xvfb-run java -cp "build/mod:$V/*" ccnue.ui.TrackSettleCheck
 */
public final class TrackSettleCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, true);
    List<String> h = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/MD15-Paul-26113001.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) h.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MD15")) sc = Scenario.parse(t);
    int tested = 0;
    for (int i = 0; i < h.size() && tested < 2; i++) {
      if (!h.get(i).startsWith("RESPOND|TIMELINE_ROLL")) continue;
      Game g = Game.replay(sc, h.subList(0, i));
      int before = g.timeline();
      Game probe = Game.replay(sc, h.subList(0, i + 1)); if (probe.timeline() == before) continue;
      tested++;
      final Scenario fsc = sc; final List<String> fh = h; final int fi = i;
      Standalone[] s = new Standalone[1]; int[] seen = new int[3];
      SwingUtilities.invokeAndWait(() -> {
        s[0] = new Standalone(g); s[0].panel = new GamePanel(s[0]); s[0].panel.tourStep = -1; s[0].panel.tourShown = true;
        s[0].panel.setSize(1440, 875); Standalone.layout(s[0].panel); s[0].panel.refresh();
        seen[0] = s[0].panel.board.trackCount(g);
        s[0].act(ccnue.engine.Action.decode(fh.get(fi))); s[0].panel.refresh();
        seen[1] = s[0].panel.board.trackCount(s[0].game());
      });
      Thread.sleep(4500);
      SwingUtilities.invokeAndWait(() -> seen[2] = s[0].panel.board.trackCount(s[0].game()));
      int after = s[0].game().timeline();
      check(seen[0] == before, "step " + i + ": the track shows " + before + " before the roll (" + seen[0] + ")");
      check(seen[1] == before, "while the dice land it still shows " + before + " (" + seen[1] + ", the game is at " + after + ")");
      check(seen[2] == after, "once they have settled it shows " + after + " (" + seen[2] + ")");
    }
    check(tested > 0, "timeline rolls that move the count were found");
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
}

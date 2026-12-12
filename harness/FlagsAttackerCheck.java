// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * Who brought the flags (Mark, MD15 v Bernabot, 1 Dec 2026 [t10.4.292]: "what happened to the GHC battleback against the
 * P-LN ??" - the Guards' 2 flags came from a British Line Infantry two hexes away, while a Portuguese unit stood beside
 * them): at the flags question the prompt says "(ranged attack by British Line Infantry unit)" and the attacker's hex
 * flashes three times; no hex references. harness/fixtures/MD15-Bernabot-26120102.hist, step 291.
 *   xvfb-run java -cp "build/mod:<out>:$V/*" ccnue.ui.FlagsAttackerCheck   (prints ALL OK)
 */
public class FlagsAttackerCheck {
  static int checks, fails;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { run(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static void run() throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art")); ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MD15")) sc = Scenario.parse(t);
    List<String> h = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/MD15-Bernabot-26120102.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) h.add(l);
    Game g = Game.replay(sc, h.subList(0, 291));
    Decision d = g.decision();
    check(d.kind == Decision.Kind.IGNORE_FLAGS, "the Guards' flags question (" + d.kind + ")");
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh();
    String by = BoardCanvas.flagsBy(g, d);
    check(by != null && by.equals(I18n.t("ui.flags.byFire", I18n.piece(g, g.piece(37)))), "the fire is named: " + by);
    check(by != null && !by.matches(".*\\d+,\\d+.*"), "no hex reference in it");
    String t = s.panel.promptText.getText();
    check(t != null && t.contains(by), "the prompt says who fired: " + t);
    BoardCanvas b = s.panel.board;
    check(g.piece(37).hex.equals(b.attackerFlashHex), "the firing unit's hex flashes (not the Portuguese beside the Guards)");
    check(b.attackerFlashTimer.isRunning(), "the flash runs");
    long start = b.attackerFlashStart; s.panel.refresh();
    check(b.attackerFlashStart == start, "a second refresh does not start it again");
    // the next flags question: the Portuguese fire on the Light Cavalry, battle back by none, melee words for a melee
    Game g2 = Game.replay(sc, h.subList(0, 292));
    check(g2.decision().kind != Decision.Kind.IGNORE_FLAGS || BoardCanvas.flagsBy(g2, g2.decision()) == null, "after the answer nothing is named");
    // a melee: the first flags question of the game made by a melee, if there is one
    for (int i = 1; i < h.size(); i++) {
      Game gi = Game.replay(sc, h.subList(0, i)); Decision di = gi.decision();
      if (di == null || (di.kind != Decision.Kind.IGNORE_FLAGS && di.kind != Decision.Kind.RETREAT)) continue;
      Combat.Roll r = BoardCanvas.flagsRoll(gi, di);
      if (r == null || !"roll.attacks".equals(r.title.key)) continue;
      String m = BoardCanvas.flagsBy(gi, di);
      check(m != null && m.equals(I18n.t("ui.flags.byMelee", I18n.piece(gi, BoardCanvas.rollAttacker(gi, r)))), "a melee's flags: " + m + " (step " + i + ")");
      break;
    }
  }
}

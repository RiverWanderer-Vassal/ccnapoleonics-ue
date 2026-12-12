// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccue.engine.Side;
import java.awt.event.MouseEvent;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;

/**
 * Bugs from the #comments of Mark's recent games (1 Dec 2026), checked on the screen:
 * - Undo with a tentative move on the board (Paul, MD15 [t7.2.233], harness/fixtures/MD15-Paul-26113001.hist step 235:
 *   the Cuirassiers had moved, the Horse Artillery stood at its new hex, not yet sent): Undo takes back the Horse
 *   Artillery's tentative move, not the Cuirassiers'.
 * - Short Supply played by Bernabot (Rolica [t7.2.145], harness/fixtures/B001-Bernabot-26120101.hist steps 143-145, in
 *   one batch with the turn's end): the unit is marked until its own turn is over.
 * - Dice at the turn's end (Rolica [t23.1.340]): the last dice are still seen when the computer acts next, gone at once
 *   when you act.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/GameCommentsCheck.java
 *   xvfb-run java -cp "build/mod:$V/*" ccnue.ui.GameCommentsCheck
 */
public final class GameCommentsCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static MouseEvent click(JComponent on) { return new MouseEvent(on, MouseEvent.MOUSE_CLICKED, 0, 0, 10, 10, 1, false); }
  static List<String> hist(String f) throws Exception {
    List<String> h = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get(f), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) h.add(l);
    return h;
  }
  static Scenario scen(String code) { for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) return Scenario.parse(t); throw new IllegalArgumentException(code); }

  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false); undo(); supply(); dice(); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static Standalone panelled(Game g) {
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh(); return s;
  }

  static void undo() throws Exception {
    Scenario sc = scen("MD15"); List<String> h = hist("harness/fixtures/MD15-Paul-26113001.hist");
    check(h.get(235).equals("MOVE|14|3,4") && h.get(236).equals("MOVE|4|2,7"), "MD15 fixture: the Cuirassiers' move at step 235, the Horse Artillery's at 236");
    Standalone s = panelled(Game.replay(sc, h.subList(0, 236))); BoardCanvas b = s.panel.board;
    b.selected = 4; b.click(Board.parse("2,7"), click(b));
    check(b.hasTentative() && s.game.historySize() == 236, "the Horse Artillery shown at 2,7, its move tentative (history " + s.game.historySize() + ")");
    s.panel.refresh();
    check(s.panel.undo.isEnabled() && s.panel.undo.getToolTipText().contains(I18n.piece(s.game, s.game.piece(4))), "Undo offered for the Horse Artillery's move: " + s.panel.undo.getToolTipText().replaceAll("<[^>]+>", " ").trim());
    s.panel.undoPressed();
    check(!b.hasTentative() && s.game.historySize() == 236 && s.game.piece(14).hex.equals(Board.parse("3,4")), "Undo took back the Horse Artillery's tentative move; the Cuirassiers stay at 3,4");
    check(b.selected != null && b.selected == 4, "  the Horse Artillery is still picked up, at its own hex");
    s.panel.undoPressed();
    check(s.game.historySize() == 235, "a second Undo takes back the Cuirassiers' move (history " + s.game.historySize() + ")");
  }

  static void supply() throws Exception {
    Scenario sc = scen("B001"); List<String> h = hist("harness/fixtures/B001-Bernabot-26120101.hist");
    int play = -1; for (int i = 0; i < h.size(); i++) if (h.get(i).startsWith("PLAY_CARD|SHORT_SUPPLY")) { play = i; break; }
    check(play > 0, "Rolica fixture: Bernabot plays Short Supply at step " + play);
    Standalone s = panelled(Game.replay(sc, h.subList(0, play))); BoardCanvas b = s.panel.board;
    int end = play + 1; while (end < h.size() && Game.replay(sc, h.subList(0, end)).active() == Side.BOTTOM) end++;
    s.game = Game.replay(sc, h.subList(0, end)); s.panel.refresh();   // the card, the unit placed and the turn's end in one batch
    check(b.supplyMark.size() == 1, "after " + (end - play) + " steps at once, one unit is marked Short Supply: " + b.supplyMark.keySet());
    int id = b.supplyMark.isEmpty() ? -1 : b.supplyMark.keySet().iterator().next();
    check(id >= 0 && s.game.piece(id).side == Side.TOP, "  a British unit: " + (id >= 0 ? I18n.piece(s.game, s.game.piece(id)) : "-"));
    check(b.placing.containsKey(id), "  it flashes, the hex left in blue and the hex taken in red");
    int k = end; while (k < h.size() && Game.replay(sc, h.subList(0, k)).active() == Side.TOP) { s.game = Game.replay(sc, h.subList(0, ++k)); s.panel.refresh(); if (b.supplyMark.isEmpty()) break; }
    check(b.supplyMark.isEmpty(), "the mark is gone once the British turn is over (step " + k + ")");
  }

  static void dice() throws Exception {
    Scenario sc = scen("B001"); List<String> h = hist("harness/fixtures/B001-Bernabot-26120101.hist");
    // the British's last fire of turn 22, then the turn ends and Bernabot plays
    int r = -1; for (int i = h.size() - 1; i > 0; i--) { Game g = Game.replay(sc, h.subList(0, i + 1)), g0 = Game.replay(sc, h.subList(0, i));
      if (g.rolls.size() > g0.rolls.size() && g.stepActor(i) == Side.TOP && i < 330) { r = i + 1; break; } }
    check(r > 0, "Rolica fixture: the British's last roll before step 330 is step " + (r - 1));
    Standalone s = panelled(Game.replay(sc, h.subList(0, r))); BoardCanvas b = s.panel.board;
    s.panel.refresh();
    check(b.diceAlpha(s.game) > 0, "the dice are shown after the roll");
    int n = r; while (n < h.size() && Game.replay(sc, h.subList(0, n + 1)).stepActor(n) != Side.BOTTOM) n++;
    s.game = Game.replay(sc, h.subList(0, n + 1)); s.panel.refresh();
    check(b.diceAlpha(s.game) > 0, "Bernabot acts next (step " + n + ", " + h.get(n) + "): the dice are still seen (" + b.diceAlpha(s.game) + ")");
    Standalone t = panelled(Game.replay(sc, h.subList(0, r))); BoardCanvas tb = t.panel.board; t.panel.refresh();
    int m = r; while (m < h.size() && Game.replay(sc, h.subList(0, m + 1)).stepActor(m) != Side.TOP) m++;
    if (m < n) { t.game = Game.replay(sc, h.subList(0, m + 1)); t.panel.refresh(); check(tb.diceAlpha(t.game) == 0, "your own next step (" + h.get(m) + "): the dice go at once"); }
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Decision.Kind;
import ccue.engine.Side;
import java.util.*;
import javax.swing.*;

/** First Strike held but not offered because the player chose "skip pauses until I ask again" (Marc, #188, Crossing the
 *  Douro): the attack rolls at once, so the player's next prompt says so and offers "Ask me about First Strike again".
 *  The other side's player is told nothing (the note would give away a card in hand).
 *  xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.FsNotOfferedCheck */
public final class FsNotOfferedCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  public static void main(String[] a) throws Exception {
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("B001")) sc = Scenario.parse(t);
    Game found = null; boolean sawFsAnswer = false;
    for (int seed = 1; seed < 400 && found == null; seed++) {
      Game x = new Game(sc, new Random(seed)); x.start(Collections.emptySet()); Random rnd = new Random(seed);
      for (int i = 0; i < 4000 && x.phase() != Game.Phase.OVER && x.decision() != null; i++) {
        Decision d = x.decision();
        if (d.kind == Kind.RESPOND && d.side == Side.TOP && d.options.contains("NONE:ALWAYS") && x.firstStrikeSkipMode(Side.TOP) == 0) {
          x.apply(new Action(Action.Type.RESPOND, "NONE:ALWAYS")); sawFsAnswer = true; continue; }
        RandomPlayer.step(x, rnd);
        if (x.reactionSkippedThisTurn(Side.TOP) && x.hand(Side.TOP).contains(Card.FIRST_STRIKE) && x.active() == Side.BOTTOM
            && x.decision() != null && x.decision().side == Side.TOP) { found = x; break; }
      }
    }
    check(sawFsAnswer, "a player answered \"skip pauses until I ask again\"");
    check(found != null, "an enemy attack later rolled at once while that player held First Strike");
    if (found == null) { finish(); return; }
    Game g = Game.replay(sc, found.encodedHistory());
    check(g.reactionSkippedThisTurn(Side.TOP), "the skip is rebuilt by a replay (Back, Reset, loading)");
    final Game fg = g;
    SwingUtilities.invokeAndWait(() -> {
      try {
        Standalone.setArt(System.getProperty("ccnue.art", "art"));
        Standalone s = new Standalone(fg); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
        s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh();
        String text = s.panel.promptText.getText().replaceAll("<[^>]*>", " ");
        check(text.contains(I18n.t("ui.panel.fsNotOffered", I18n.side(fg, Side.TOP)).replaceAll("<[^>]*>", " ")), "the prompt says First Strike was not offered: " + text.trim());
        JButton b = find(s.panel.prompt, I18n.t("ui.panel.blockBtn"));
        check(b != null, "the prompt offers \"" + I18n.t("ui.panel.blockBtn") + "\"");
        s.panel.slotGuardUntil = 0;
        if (b != null) b.doClick();
        check(fg.firstStrikeSkipMode(Side.TOP) == 0, "the button puts the question back");
        check(!fg.reactionSkippedThisTurn(Side.TOP), "and the note goes");
        s.panel.refresh();
        String after = s.panel.promptText.getText().replaceAll("<[^>]*>", " ");
        check(!after.contains(I18n.t("ui.panel.fsNotOffered", I18n.side(fg, Side.TOP))), "the prompt no longer says it");
        check(find(s.panel.prompt, I18n.t("ui.panel.blockBtn")) == null, "the button is gone");
      } catch (Exception e) { e.printStackTrace(); fails++; }
    });
    finish();
  }
  static JButton find(java.awt.Container c, String label) {
    for (java.awt.Component k : c.getComponents()) {
      if (k instanceof JButton && k.isVisible() && ((JButton) k).getText().replaceAll("<[^>]*>", "").trim().equals(label)) return (JButton) k;
      if (k instanceof java.awt.Container) { JButton r = find((java.awt.Container) k, label); if (r != null) return r; }
    }
    return null;
  }
  static void finish() { System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks); System.exit(fails == 0 ? 0 : 1); }
}

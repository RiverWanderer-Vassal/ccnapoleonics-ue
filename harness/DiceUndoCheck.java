// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.lang.reflect.*;
import java.util.*;
import javax.swing.*;

/** Dice after an undo (Mark, 15 Nov 2026: "dice ... even reappeared"): a roll, a later step undone (the game replaced by a
 *  replay); the turn's last dice must not stay on the board.  xvfb-run -a java -cp "build/mod:/tmp/et:$V/*:out" ccnue.ui.DiceUndoCheck */
public final class DiceUndoCheck {
  public static void main(String[] a) throws Exception {
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MB02")) text = t;
    Game g = new Game(Scenario.parse(text), new Random(3)); g.start(Collections.emptySet());
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(3);
    // play until this turn has a roll and the step just made revealed nothing (so it can be undone)
    for (int i = 0; i < 5000; i++) {
      try { g.apply(bot.choose(g, r)); } catch (RuntimeException e) { RandomPlayer.step(g, r); }
      if (g.rolls.size() > g.turnRollStart && g.battleInProgress() == null && !g.lastStepRevealed() && g.historySize() > 30 && g.rolls.size() > 3) break;
    }
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1];
    SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); s.panel = p[0]; JFrame f = new JFrame(); f.add(p[0]); f.setSize(1440, 875); f.setVisible(true); p[0].refresh(); });
    Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> s.requestUndo());
    float[] at = new float[2];
    Thread.sleep(300); SwingUtilities.invokeAndWait(() -> { p[0].board().repaint(); at[0] = p[0].board().diceAlpha(s.game); });
    Thread.sleep(3500); SwingUtilities.invokeAndWait(() -> { p[0].board().paintImmediately(p[0].board().getBounds()); at[1] = p[0].board().diceAlpha(s.game); });
    System.out.println("CHECK undone at " + s.game.historySize() + ", rolls this turn " + (s.game.rolls.size() - s.game.turnRollStart) + ", battle " + s.game.battleInProgress()
        + ": dice alpha just after " + at[0] + ", 3.5 s later " + at[1] + (at[1] == 0 ? "  OK" : "  STILL SHOWN"));
    System.exit(0);
  }
}

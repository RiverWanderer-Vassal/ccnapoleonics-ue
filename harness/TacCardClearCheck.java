// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.lang.reflect.*;
import java.util.*;
import javax.swing.*;

/** A Tactician card kept on its unit goes once its dice are rolled, and at the latest with its turn (Mark, 15 Nov 2026:
 *  one stayed across the turn's end).  xvfb-run -a java -cp "build/mod:/tmp/et:$V/*:out" ccnue.ui.TacCardClearCheck */
public final class TacCardClearCheck {
  public static void main(String[] a) throws Exception {
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MB02")) text = t;
    Game g = new Game(Scenario.parse(text), new Random(4)); g.start(Collections.emptySet());
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1];
    SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); s.panel = p[0]; JFrame f = new JFrame(); f.add(p[0]); f.setSize(1440, 875); f.setVisible(true); p[0].refresh(); });
    Thread.sleep(800);
    CardPlays cp = p[0].board().plays;
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(4);
    // case 1: kept until a roll; nothing else moving
    int unit = -1; for (Piece x : g.pieces()) if (!x.isLeader() && x.hex != null) { unit = x.id; break; }
    CardPlays.Play c1 = new CardPlays.Play(new java.awt.image.BufferedImage(10, 14, 2), g.active(), false, null, Tactician.values()[0]);
    c1.pieceId = unit; c1.shrink = true; c1.rollsAt = g.rolls.size(); c1.t0 = System.currentTimeMillis() - 10000;
    SwingUtilities.invokeAndWait(() -> cp.plays.add(c1));
    int rolls = g.rolls.size(), turn = g.turn();
    for (int i = 0; i < 400 && g.rolls.size() == rolls; i++) { ccnue.engine.Action x = bot.choose(g, r); SwingUtilities.invokeAndWait(() -> { s.act(x); p[0].refresh(); }); }
    Thread.sleep(300);
    System.out.println("CHECK after its roll: still on the unit " + cp.plays.contains(c1) + " (rolls " + rolls + " -> " + g.rolls.size() + ", timer " + cp.timer.isRunning() + ")");
    // case 2: never rolled: goes with its turn
    CardPlays.Play c2 = new CardPlays.Play(new java.awt.image.BufferedImage(10, 14, 2), g.active(), false, null, Tactician.values()[0]);
    c2.pieceId = unit; c2.shrink = true; c2.rollsAt = Integer.MAX_VALUE; c2.t0 = System.currentTimeMillis() - 10000;
    SwingUtilities.invokeAndWait(() -> cp.plays.add(c2));
    turn = g.turn();
    for (int i = 0; i < 600 && g.turn() == turn; i++) { ccnue.engine.Action x = bot.choose(g, r); SwingUtilities.invokeAndWait(() -> { s.act(x); p[0].refresh(); }); }
    Thread.sleep(300);
    System.out.println("CHECK after the turn's end (" + turn + " -> " + g.turn() + "): still on the unit " + cp.plays.contains(c2));
    // case 3: a card set on a unit here (armed) and never played: back to the hand at the turn's end
    int u3 = -1; for (Piece x : g.pieces()) if (!x.isLeader() && x.hex != null && x.side == g.active()) { u3 = x.id; break; }
    final int uu = u3; final String opt = "TAC:" + Tactician.values()[0].name();
    SwingUtilities.invokeAndWait(() -> { p[0].armedTurnCheck(g); p[0].armed.put(uu, opt); p[0].refresh(); });
    Thread.sleep(300);
    boolean on = false; for (CardPlays.Play q : cp.plays) if (opt.equals(q.localOpt)) on = true;
    System.out.println("CHECK armed: on its unit " + on);
    turn = g.turn();
    for (int i = 0; i < 600 && g.turn() == turn; i++) { ccnue.engine.Action x = bot.choose(g, r); SwingUtilities.invokeAndWait(() -> { s.act(x); p[0].refresh(); }); }
    Thread.sleep(300);
    on = false; for (CardPlays.Play q : cp.plays) if (opt.equals(q.localOpt)) on = true;
    System.out.println("CHECK armed, after the turn's end (" + turn + " -> " + g.turn() + "): still on its unit " + on + ", armed " + p[0].armed);
    System.exit(0);
  }
}

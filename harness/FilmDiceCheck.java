// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import javax.swing.*;

/** Where the dice land on the battlefield (Mark, 30 Nov 2026, for the films): no die near the middle of a hex in the
 *  combat and no such hex with two dice. Bot games; each roll's dice placed and checked; a few pictures saved.
 *  xvfb-run -a java -cp "build/mod:out:$V/*" ccnue.ui.FilmDiceCheck <out> [games] [scenario] */
public final class FilmDiceCheck {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs(); int games = a.length > 1 ? Integer.parseInt(a[1]) : 3; String code = a.length > 2 ? a[2] : "MD15";
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    ViewOptions.setQuiet(ViewOptions.Opt.DICE_ON_BOARD, true); ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, false);
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) text = t;
    int rolls = 0, clear = 0, shots = 0;
    for (int seed = 1; seed <= games; seed++) {
      Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(Collections.emptySet());
      Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
      Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1]; JFrame[] fr = new JFrame[1];
      SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); s.panel = p[0]; fr[0] = new JFrame(); fr[0].add(p[0]); fr[0].setSize(1440, 875); fr[0].setVisible(true); p[0].refresh(); });
      HeuristicBot bot = new HeuristicBot(); Random r = new Random(seed);
      BoardCanvas b = p[0].board; int seen = g.rolls.size();
      for (int i = 0; i < 1500 && g.phase() != Game.Phase.OVER; i++) {
        SwingUtilities.invokeAndWait(() -> { try { g.apply(bot.choose(g, r)); } catch (RuntimeException e) { RandomPlayer.step(g, r); } p[0].refresh(); });
        if (g.rolls.size() == seen) continue;
        seen = g.rolls.size();
        BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
        b.lastDice = null;
        SwingUtilities.invokeAndWait(() -> { java.awt.Graphics2D g2 = im.createGraphics(); b.paint(g2); g2.dispose(); });
        if (b.lastDice == null || b.lastDice.length < 2) continue;
        rolls++;
        if (b.diceClear(g, b.lastDice, b.lastKeep)) clear++;
        else if (shots < 6) javax.imageio.ImageIO.write(im, "png", new File(out + "/notclear" + (shots++) + ".png"));
        if (rolls % 40 == 1) javax.imageio.ImageIO.write(im, "png", new File(out + "/roll" + rolls + ".png"));
      }
      SwingUtilities.invokeAndWait(() -> fr[0].dispose());
    }
    System.out.println("dice placed: rolls " + rolls + ", clear " + clear + ", not clear " + (rolls - clear));
    System.exit(0);
  }
}

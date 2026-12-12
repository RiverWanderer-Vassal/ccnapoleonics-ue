// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.*;
import java.util.*;
import javax.swing.*;

/** A Command card played, landed on the battlefield.  xvfb-run -a java -cp "build/mod:/tmp/et:$V/*:out" ccnue.ui.PlayedCardShot <out> [code] */
public final class PlayedCardShot {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs(); String code = a.length > 1 ? a[1] : "MB02";
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) text = t;
    Game g = new Game(Scenario.parse(text), new Random(4)); g.start(Collections.emptySet());
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1];
    SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); s.panel = p[0]; JFrame f = new JFrame(); f.add(p[0]); f.setSize(1440, 875); f.setVisible(true); p[0].refresh(); });
    Thread.sleep(1200);
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(4);
    while (g.decision().kind != Decision.Kind.PLAY_CARD) g.apply(bot.choose(g, r));
    SwingUtilities.invokeAndWait(() -> p[0].refresh()); Thread.sleep(300);
    ccnue.engine.Action x = bot.choose(g, r);
    SwingUtilities.invokeAndWait(() -> { if (p[0].handWin.win != null) p[0].handWin.win.dispose(); });   // as an opponent's card: landed here
    System.out.println("action " + x.encode() + " hist " + g.historySize());
    SwingUtilities.invokeAndWait(() -> { s.act(x); p[0].refresh(); });
    System.out.println("handWin " + p[0].handWin.isOpen() + " seenLog " + p[0].board().plays.seenLog + " n " + g.logMsgs().size() + " auto " + p[0].board().plays.autoDiscard()); System.out.println("plays " + p[0].board().plays.plays.size() + " log tail " + g.logMsgs().get(g.logMsgs().size() - 1).key);
    Thread.sleep(800);
    JComponent b = p[0].board();
    BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> b.paint(im.getGraphics()));
    javax.imageio.ImageIO.write(im, "png", new File(out + "/played_" + code + ".png"));
    System.exit(0);
  }
}

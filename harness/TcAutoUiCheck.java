// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import java.lang.reflect.Method;
import java.util.*;
import javax.swing.*;

/** The screen orders the Take Command group by itself once the Leader is ordered (GamePanel.autoTakeCommand), once:
 *  taking a unit back does not bring it back.  xvfb-run -a java -cp "build/mod:/tmp/et:$V/*:out" ccnue.ui.TcAutoUiCheck */
public final class TcAutoUiCheck {
  public static void main(String[] a) throws Exception {
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    Class<?> et = Class.forName("ccnue.engine.EngineTest");
    Method gmt = et.getDeclaredMethod("gmt", long.class, String.class); gmt.setAccessible(true);
    Method play = et.getDeclaredMethod("playCard", Game.class, Card.class); play.setAccessible(true);
    Game g = (Game) gmt.invoke(null, 1L, "DECK:GMT90"); play.invoke(null, g, Card.TAKE_COMMAND_ANY);
    Piece w = g.leaderAt(Board.parse("6,1"));
    java.lang.reflect.Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1];
    SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); try { java.lang.reflect.Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(s, p[0]); } catch (Exception e) { } });
    SwingUtilities.invokeAndWait(() -> { s.act(new Action(Action.Type.ORDER, String.valueOf(w.id))); p[0].refresh(); });
    Thread.sleep(500); SwingUtilities.invokeAndWait(() -> p[0].refresh()); Thread.sleep(300);
    List<String> ord = new ArrayList<>(); for (Piece x : g.pieces()) if (x.ordered && x.side == g.active()) ord.add(x.name + "@" + x.hex);
    System.out.println("CHECK after ordering Wellesley the screen ordered: " + ord + " (orders left " + g.decision().max + ")");
    Piece one = null; for (Piece x : g.pieces()) if (x.ordered && !x.isLeader() && !x.hex.equals(w.hex)) one = x;
    final Piece take = one;
    SwingUtilities.invokeAndWait(() -> { s.act(new Action(Action.Type.UNORDER, String.valueOf(take.id))); p[0].refresh(); });
    Thread.sleep(500); SwingUtilities.invokeAndWait(() -> p[0].refresh()); Thread.sleep(300);
    System.out.println("CHECK took back " + take.hex + ": still not ordered " + !take.ordered + ", Wellesley to detach " + w.detachOrdered);
    System.exit(0);
  }
}

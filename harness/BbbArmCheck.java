// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Decision.Kind;
import java.lang.reflect.*;
import java.util.*;
import javax.swing.*;

/** Battle Back Bonus played like any combat card (Mark, 15 Nov 2026): its button plays it (the die gains +1), Battle back
 *  then rolls with it; a second click takes it back.  xvfb-run -a java -cp "build/mod:/tmp/et:$V/*:out" ccnue.ui.BbbArmCheck */
public final class BbbArmCheck {
  public static void main(String[] a) throws Exception {
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    Class<?> et = Class.forName("ccnue.engine.EngineTest");
    Method gmt = et.getDeclaredMethod("gmt", long.class, String.class); gmt.setAccessible(true);
    Method th = et.getDeclaredMethod("tacHand", Game.class, ccue.engine.Side.class, Tactician[].class); th.setAccessible(true);
    Game g = null;
    for (long seed = 1; seed < 400 && g == null; seed++) {
      Game x = (Game) gmt.invoke(null, seed, "DECK:GMT90");
      for (ccue.engine.Side s : ccue.engine.Side.values()) th.invoke(null, x, s, new Tactician[] { Tactician.BATTLE_BACK_BONUS, Tactician.BATTLE_BACK_BONUS });
      Random r = new Random(seed);
      for (int i = 0; i < 600; i++) {
        Decision d = x.decision(); if (d == null || x.phase() == Game.Phase.OVER) break;
        if (d.kind == Kind.BATTLE_BACK) { boolean has = false; for (String o : d.options) if (o.startsWith("BB:TAC:")) has = true; if (has) { g = x; break; } }
        RandomPlayer.step(x, r);
      }
    }
    if (g == null) { System.out.println("CHECK no battle back with the card found"); System.exit(1); }
    Decision d = g.decision();
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1];
    SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); try { Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(s, p[0]); } catch (Exception e) { } p[0].refresh(); });
    int base = BoardCanvas.battleBackDice(d);
    List<String> labels = new ArrayList<>(); JButton[] bbb = new JButton[1], yes = new JButton[1];
    SwingUtilities.invokeAndWait(() -> { for (java.awt.Component c : p[0].promptButtons.getComponents()) if (c instanceof JButton) { JButton b = (JButton) c; labels.add(b.getText()); if (b.getIcon() != null && bbb[0] == null) bbb[0] = b; if (yes[0] == null) yes[0] = b; } });
    System.out.println("strip: " + labels + ", die " + base);
    SwingUtilities.invokeAndWait(() -> bbb[0].doClick()); Thread.sleep(200);
    int hist = g.historySize();
    System.out.println("CHECK after the card: nothing sent " + (g.historySize() == hist) + ", played " + p[0].bbChoice(g) + ", die " + (base + (p[0].bbChoice(g) != null ? 1 : 0)));
    List<String> labels2 = new ArrayList<>(); SwingUtilities.invokeAndWait(() -> { for (java.awt.Component c : p[0].promptButtons.getComponents()) if (c instanceof JButton) labels2.add(((JButton) c).getText()); });
    System.out.println("strip now: " + labels2);
    SwingUtilities.invokeAndWait(() -> p[0].battleBack()); Thread.sleep(200);
    String last = g.encodedHistory().get(g.encodedHistory().size() - 1);
    System.out.println("CHECK Battle back sent: " + last.substring(0, Math.min(60, last.length())));
    System.exit(0);
  }
}

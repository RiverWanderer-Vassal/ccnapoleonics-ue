// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.swing.*;

/**
 * A 12 Days battle with Bernabotte fixed to one side (days.txt "GG00:bot=BOTTOM"; Mark, 24 Dec 2026, The Lost Battle on
 * Day 1: "Fixed with bern[a]botte on the favoured side"): choosing it leaves only the other side for the player, Bernabotte
 * as the opponent and the game here, all fixed; choosing another battle gives the choices back. Saves a picture.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/h harness/FixedBotCheck.java
 *   xvfb-run -a -s "-screen 0 2000x1300x24" java -cp "/tmp/h:build/mod:$V/*" ccnue.ui.FixedBotCheck <outdir> art
 */
public final class FixedBotCheck {
  static ScenarioBrowser b; static int bad;
  static void check(String what, boolean ok) { System.out.println((ok ? "OK   " : "FAIL ") + what); if (!ok) bad++; }
  static Scenario find(String code) { for (Scenario x : b.all) if (code.equals(x.code)) return x; return null; }
  public static void main(String[] a) throws Exception {
    { java.lang.reflect.Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, a[1]); }
    new File(a[0]).mkdirs();
    ScenarioBrowser.FIXED_BOT.put("GG00", ccue.engine.Side.BOTTOM);
    SwingUtilities.invokeAndWait(() -> {
      b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "shot", (x, y) -> {});
      JFrame f = new JFrame("main"); f.setContentPane(b); f.setBounds(0, 0, 1440, 875); f.setVisible(true);
      b.sideButtons.get(ScenarioBrowser.SOLO).setSelected(true);
      b.select(find("GG00"));
      check("GG00: the player is the Allies", b.sideButtons.get(ScenarioBrowser.ALLIES).isSelected());
      check("GG00: French, Random, hot-seat and Observer greyed", !b.sideButtons.get(ScenarioBrowser.FRENCH).isEnabled() && !b.sideButtons.get(ScenarioBrowser.RANDOM).isEnabled()
          && !b.sideButtons.get(ScenarioBrowser.SOLO).isEnabled() && !b.sideButtons.get(ScenarioBrowser.OBSERVER).isEnabled());
      check("GG00: Bernabotte, fixed", b.opponent.getSelectedIndex() == 1 && !b.opponent.isEnabled());
      check("GG00: here", ScenarioBrowser.HERE.equals(b.where()) && !b.whereOnline.isEnabled() && !b.whereEmail.isEnabled());
      check("GG00: Bernabotte takes the French", b.chosenOptions().contains("AI:BERNABOT"));
      check("GG00: Against the computer chosen, the other three tiles greyed", b.modes.mode() == ccue.ui.PlayModes.Mode.COMPUTER
          && b.modes.offered(ccue.ui.PlayModes.Mode.COMPUTER) && !b.modes.offered(ccue.ui.PlayModes.Mode.TWO)
          && !b.modes.offered(ccue.ui.PlayModes.Mode.SOLO) && !b.modes.offered(ccue.ui.PlayModes.Mode.WATCH));
      b.opponentView();
      check("GG00: still fixed after the opponent view redraws", !b.opponent.isEnabled());
    });
    Thread.sleep(1200);
    SwingUtilities.invokeAndWait(() -> {
      BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
      Graphics2D g = im.createGraphics(); b.paint(g); g.dispose();
      try { javax.imageio.ImageIO.write(im, "png", new File(a[0], "fixed-bot-GG00.png")); } catch (Exception e) { throw new RuntimeException(e); }
      b.select(find("LC01"));
      check("LC01: every side offered again", b.sideButtons.get(ScenarioBrowser.FRENCH).isEnabled() && b.sideButtons.get(ScenarioBrowser.SOLO).isEnabled() && b.sideButtons.get(ScenarioBrowser.RANDOM).isEnabled());
      check("LC01: every tile offered again", b.modes.offered(ccue.ui.PlayModes.Mode.TWO) && b.modes.offered(ccue.ui.PlayModes.Mode.SOLO) && b.modes.offered(ccue.ui.PlayModes.Mode.WATCH));
      check("LC01: opponent free again", b.opponent.isEnabled());
      b.sideButtons.get(ScenarioBrowser.FRENCH).doClick();
      check("LC01: the player may take the French", b.sideButtons.get(ScenarioBrowser.FRENCH).isSelected());
      b.modes.choose(ccue.ui.PlayModes.Mode.TWO);
      check("LC01: Other players shows Where and keeps an army chosen", b.whereHere.isShowing() && (b.sideButtons.get(ScenarioBrowser.FRENCH).isSelected() || b.sideButtons.get(ScenarioBrowser.ALLIES).isSelected()));
      b.modes.choose(ccue.ui.PlayModes.Mode.SOLO);
      check("LC01: Solo picks both sides", b.sideButtons.get(ScenarioBrowser.SOLO).isSelected() && b.opponent.getSelectedIndex() == 0);
      b.modes.choose(ccue.ui.PlayModes.Mode.WATCH);
      check("LC01: Watch is the observer", b.sideButtons.get(ScenarioBrowser.OBSERVER).isSelected());
    });
    System.out.println(bad == 0 ? "ALL OK" : bad + " FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }
}

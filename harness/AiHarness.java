// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccue.engine.Side;
import VASSAL.build.GameModule;
import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.vassal.CCNUEModule;
import java.io.*;
import java.util.*;
import javax.swing.*;

/**
 * A game against the computer inside the real VASSAL Player (6 Nov 2026): the player takes the French, chooses
 * Computer (Standard or Stronger) as the opponent and starts; a heuristic player answers the player's own decisions
 * through the module (as clicks would), and the module's own computer opponent answers the other side's. Checks that
 * the game is recorded as a computer game, that its dice are rolled locally (no Fair Play service), that the game is
 * played out (or reaches the step limit) without a stall, and that a save reloads identically and the computer goes on.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d out harness/AiHarness.java harness/V6Harness.java
 *   HOME=<empty dir> xvfb-run -a java -Duser.home=<same> -Dscen="Rolica (French First" -Dlevel=STANDARD -cp "out:$V/*" AiHarness build/CCNapoleonicsUltimate.vmod <out dir> <max steps>
 */
public class AiHarness {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1]; int steps = Integer.parseInt(a[2]);
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/ai-harness.log"), true, "UTF-8");
    V6Harness.log = log; V6Harness.killDialogs();   // the game-over and other dialogs are answered (V6Harness's way)
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
    idle();
    CCNUEModule m = CCNUEModule.getInstance();
    String level = System.getProperty("level", "STANDARD");
    SwingUtilities.invokeAndWait(() -> { try {
        java.lang.reflect.Method claim = CCNUEModule.class.getDeclaredMethod("claimSide", String.class); claim.setAccessible(true);
        claim.invoke(m, ccnue.ui.ScenarioBrowser.FRENCH);
        java.lang.reflect.Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class, java.util.Set.class); s.setAccessible(true);
        java.lang.reflect.Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true);
        String want = System.getProperty("scen", "Rolica (French First"); String key = null;
        for (Object k : ((java.util.Map<?, ?>) sm.invoke(null)).keySet()) { String ks = String.valueOf(k); if (ks.startsWith(want) && key == null) key = ks; }
        Set<String> opts = new TreeSet<>(); opts.add("AI:" + level); for (String o : System.getProperty("opts", "").split(",")) if (!o.isEmpty()) opts.add(o);
        log.println("SCENARIO " + key + " OPTIONS " + opts);
        s.invoke(m, key, opts);
      } catch (Exception e) { e.printStackTrace(log); } });
    idle();
    SwingUtilities.invokeAndWait(m::startGame); idle();
    for (int w = 0; w < 100 && m.game().historySize() == 0; w++) Thread.sleep(150);
    Game g0 = m.game();
    String aiOpt = null; for (String o : g0.options()) if (o.startsWith("AI:")) aiOpt = o;
    log.println("STARTED options " + g0.options());
    log.println("CHECK ai option recorded: " + (aiOpt != null && aiOpt.matches("AI:(TOP|BOTTOM):" + level + ":.+")) + " (" + aiOpt + ")");
    log.println("CHECK no dice service: " + (g0.diceGame() == null));
    Side me = null; for (Side s : Side.values()) if (m.canAct(s)) me = s;
    Side ai = Side.valueOf(aiOpt.split(":")[1]);
    log.println("CHECK sides: player " + me + ", computer " + ai + ", " + (me != null && me == ai.other() && !m.canAct(ai)));
    log.println("CHECK computer name: " + m.playerName(ai));
    snap(gm, out + "/1_started.png");
    HeuristicBot human = new HeuristicBot(); Random r = new Random(7);
    int mine = 0, rejected = 0; long waitStart = System.currentTimeMillis(), longest = 0; int hist = m.game().historySize();
    boolean thinkingShown = false;
    for (int i = 0; i < steps && m.game().phase() != Game.Phase.OVER; i++) {
      Decision d = m.game().decision();
      if (d != null && d.side == me) {
        final Action[] act = new Action[1];
        SwingUtilities.invokeAndWait(() -> { act[0] = human.choose(m.game(), r); try { m.act(act[0]); } catch (IllegalArgumentException e) { log.println("REJECTED " + act[0] + ": " + e.getMessage()); } });
        mine++;
      } else {
        if (m.opponentNote() != null) thinkingShown = true;
        Thread.sleep(50);
      }
      int h = m.game().historySize();
      if (h != hist) { hist = h; longest = Math.max(longest, System.currentTimeMillis() - waitStart); waitStart = System.currentTimeMillis(); }
      else if (System.currentTimeMillis() - waitStart > 120000) { log.println("STALL at " + m.game().decision()); break; }
      if (i == steps / 3) { idle(); snap(gm, out + "/2_midgame.png"); }
    }
    idle();
    Game g = m.game(); int aiSteps = 0;
    log.println("PLAYED history " + g.historySize() + ", player actions " + mine + ", phase " + g.phase() + ", turn " + g.turnLabel() + ", banners " + g.banners(Side.TOP) + "-" + g.banners(Side.BOTTOM) + (g.phase() == Game.Phase.OVER ? ", winner " + g.winner() : ""));
    log.println("CHECK thinking line shown: " + thinkingShown + "; longest wait for a step " + longest + " ms");
    { int[] rc = g.randomCounts(); log.println("DICE secured " + rc[0] + " unsecured " + rc[1] + " service game " + g.diceGame()); }
    snap(gm, out + "/3_after_play.png");
    List<String> before = g.encodedHistory();
    File save = new File(out + "/ai_test.vsav");
    SwingUtilities.invokeAndWait(() -> { try { gm.getGameState().saveGame(save); } catch (Exception e) { e.printStackTrace(log); } });
    SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(false)); idle();
    SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGameInForeground(save)); idle(); Thread.sleep(1500); idle();
    log.println("CHECK reloaded identically: " + before.equals(m.game().encodedHistory()));
    if (m.game().phase() != Game.Phase.OVER) {   // the computer goes on after the reload
      int h0 = m.game().historySize();
      for (int i = 0; i < 400 && m.game().historySize() < h0 + 10 && m.game().phase() != Game.Phase.OVER; i++) {
        Decision d = m.game().decision();
        if (d != null && d.side == me) SwingUtilities.invokeAndWait(() -> { try { m.act(human.choose(m.game(), r)); } catch (IllegalArgumentException e) { } });
        else Thread.sleep(100);
      }
      log.println("CHECK play goes on after the reload: " + (m.game().historySize() > h0) + " (" + h0 + " -> " + m.game().historySize() + ")");
    }
    log.println("DONE");
    Runtime.getRuntime().halt(0);
  }
  static void idle() throws Exception { for (int i = 0; i < 6; i++) { SwingUtilities.invokeAndWait(() -> { }); Thread.sleep(150); } }
  static void snap(GameModule gm, String file) {
    try { SwingUtilities.invokeAndWait(() -> { try { javax.swing.JFrame f = gm.getPlayerWindow(); java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(f.getWidth(), f.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB); f.paint(im.getGraphics()); javax.imageio.ImageIO.write(im, "png", new File(file)); } catch (Exception e) { e.printStackTrace(log); } }); } catch (Exception e) { e.printStackTrace(log); }
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.vassal.CCNUEModule;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The game's times in its own log, by play by email (Mark, 16 Nov 2026), in the real VASSAL Player, two runs.
 * send <vmod> <out>: begin a log by hand (as a PBEM player does) before starting Rolica, play 30 actions (both sides),
 *   write <out>/turn1.vlog.
 * receive <vmod> <out>: open turn1.vlog, step through it, begin a new log by hand, play on 30 actions, write turn2.vlog.
 *   Then (outside): java ccnue.results.Stats out/turn2.vlog shows every action timed and 2 sessions.
 * Logs begun by hand hold no times in their starting state at the first turn, so this checks that each action carries
 * its own time, and that the times of the turns before travel on in the next file's starting state.
 */
public class PbemTimesCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String mode = a[0], vmod = a[1], out = a[2];
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/times_" + mode + ".log"), true, "UTF-8");
    V6Harness.log = log;
    V6Harness.killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    final String who = mode.equals("send") ? "sender" : "receiver";
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, who); gm.getPrefs().setValue(GameModule.SECRET_NAME, who + "-pw"); GameModule.setUserId(who + "-pw"); });
    CCNUEModule m = CCNUEModule.getInstance();
    BasicLogger bl = gm.getBasicLogger();
    if (mode.equals("auto")) {   // the automatic log (every game): its file holds the times too
      SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
      V6Harness.idle();
      SwingUtilities.invokeAndWait(() -> { try {
        Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
        Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
        for (Object k : ((Map<?, ?>) sm.invoke(null)).keySet()) if (String.valueOf(k).startsWith("Rolica (French First")) key = String.valueOf(k);
        s.invoke(m, key, new TreeSet<String>()); } catch (Exception e) { e.printStackTrace(log); } });
      V6Harness.idle();
      SwingUtilities.invokeLater(() -> m.startGame()); V6Harness.idle();
      for (int w = 0; w < 100 && m.game().historySize() == 0; w++) Thread.sleep(150);
      V6Harness.idle();
      play(m, 40, new Random(7));
      Thread.sleep(1000); V6Harness.idle();
      Field cf = Class.forName("ccnue.vassal.AutoLog").getDeclaredField("current"); cf.setAccessible(true);
      log.println("AUTOLOG " + cf.get(null) + " history " + m.game().historySize());
      log.println("DONE");
      Runtime.getRuntime().halt(0);
    }
    if (mode.equals("send")) {
      SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
      V6Harness.idle();
      SwingUtilities.invokeAndWait(() -> { try {
        Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
        Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
        for (Object k : ((Map<?, ?>) sm.invoke(null)).keySet()) if (String.valueOf(k).startsWith("Rolica (French First")) key = String.valueOf(k);
        s.invoke(m, key, new TreeSet<String>()); } catch (Exception e) { e.printStackTrace(log); } });
      V6Harness.idle();
      begin(gm, bl, new File(out, "turn1.vlog"));
      SwingUtilities.invokeLater(() -> m.startGame()); V6Harness.idle();
      for (int w = 0; w < 100 && m.game().historySize() == 0; w++) Thread.sleep(150);
      play(m, 30, new Random(5));
    } else {
      SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGameInForeground(new File(out, "turn1.vlog")));
      V6Harness.idle(); Thread.sleep(1500); V6Harness.idle();
      Method step = BasicLogger.class.getDeclaredMethod("step"); step.setAccessible(true);
      int steps = 0;
      while (bl.isReplaying() && steps < 2000) { SwingUtilities.invokeAndWait(() -> { try { step.invoke(bl); } catch (Exception e) { e.printStackTrace(log); } }); steps++; }
      V6Harness.idle();
      log.println("STEPPED " + steps + " history " + m.game().historySize());
      Thread.sleep(2500);   // the time between turns: a session break, not play
      begin(gm, bl, new File(out, "turn2.vlog"));
      play(m, 30, new Random(9));
    }
    SwingUtilities.invokeAndWait(() -> { try { bl.write(); } catch (Exception e) { e.printStackTrace(log); } });
    log.println("WROTE history " + m.game().historySize());
    new PrintStream(new FileOutputStream(out + "/" + mode + "_history.txt"), true, "UTF-8").print(m.game().historySize());
    log.println("DONE");
    Runtime.getRuntime().halt(0);
  }

  /** What BasicLogger.beginOutput does (File › Begin logfile), without its file chooser. */
  static void begin(GameModule gm, BasicLogger bl, File f) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try {
      Field of = BasicLogger.class.getDeclaredField("outputFile"); of.setAccessible(true); of.set(bl, f);
      Field lo = BasicLogger.class.getDeclaredField("logOutput"); lo.setAccessible(true); ((List<?>) lo.get(bl)).clear();
      Field nu = BasicLogger.class.getDeclaredField("nextUndo"); nu.setAccessible(true); nu.setInt(bl, -1);
      Field bs = BasicLogger.class.getDeclaredField("beginningState"); bs.setAccessible(true); bs.set(bl, gm.getGameState().getRestoreCommand());
      Field md = BasicLogger.class.getDeclaredField("metadata"); md.setAccessible(true); md.set(bl, new VASSAL.build.module.metadata.SaveMetaData());
    } catch (Exception e) { e.printStackTrace(log); } });
    log.println("LOGGING " + bl.isLogging() + " to " + f);
  }

  /** n actions, both sides played here (hot seat), a little apart. */
  static void play(CCNUEModule m, int n, Random r) throws Exception {
    int acts = 0;
    for (int i = 0; i < n * 3 && acts < n && m.game().phase() != Game.Phase.OVER; i++) {
      SwingUtilities.invokeAndWait(() -> { Action x = RandomPlayer.choose(m.game(), r); try { m.act(x); } catch (IllegalArgumentException e) { log.println("REJECTED " + x + ": " + e.getMessage()); } });
      V6Harness.waitService(m);
      acts++; Thread.sleep(40);
    }
    log.println("PLAYED " + acts + " history " + m.game().historySize());
  }
}

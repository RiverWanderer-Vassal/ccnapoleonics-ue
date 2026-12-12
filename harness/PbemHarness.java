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
 * Play by email in the real VASSAL Player (two runs, two users).
 * send <vmod> <out>: as the Allies, start Rolica, log the game, play on with assumed answers for the French at their
 *   reaction points, and write <out>/pbem.vlog.
 * receive <vmod> <out>: as the French (another user), open that log, step through it, answer the first assumed answer
 *   differently, and check that the rest of the log is dropped and play goes on from there.
 */
public class PbemHarness {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String mode = a[0], vmod = a[1], out = a[2];
    new File(out).mkdirs();
    log = new PrintStream(new FileOutputStream(out + "/pbem_" + mode + ".log"), true, "UTF-8");
    V6Harness.log = log;
    V6Harness.killDialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) {
      Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT loading"); Runtime.getRuntime().halt(2); }
    }
    GameModule gm = GameModule.getGameModule();
    log.println("MODULE LOADED " + gm.getGameVersion());
    // a name and password, as a player has (otherwise VASSAL keeps asking before logging)
    final String who = mode.equals("send") ? "sender" : "receiver";
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, who); gm.getPrefs().setValue(GameModule.SECRET_NAME, who + "-pw"); GameModule.setUserId(who + "-pw"); });
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().setSize(1600, 1000));
    CCNUEModule m = CCNUEModule.getInstance();
    BasicLogger bl = gm.getBasicLogger();
    if (mode.equals("send")) {
      SwingUtilities.invokeAndWait(() -> gm.getGameState().setup(true));
      V6Harness.idle();
      if (!Boolean.getBoolean("soloStart")) SwingUtilities.invokeAndWait(() -> roster(gm).add(GameModule.getUserId(), "sender", "Allies"));
      SwingUtilities.invokeAndWait(() -> { try {
        Method s = CCNUEModule.class.getDeclaredMethod("startNew", String.class, Set.class); s.setAccessible(true);
        Method sm = CCNUEModule.class.getDeclaredMethod("scenarios"); sm.setAccessible(true); String key = null;
        for (Object k : ((Map<?, ?>) sm.invoke(null)).keySet()) if (String.valueOf(k).startsWith("Rolica (French First")) key = String.valueOf(k);
        s.invoke(m, key, new TreeSet<String>()); } catch (Exception e) { e.printStackTrace(log); } });
      V6Harness.idle();
      log.println("SET OUT " + m.game());
      // the log begins before the deal, as a player would begin it
      SwingUtilities.invokeAndWait(() -> { try {
        Field f = BasicLogger.class.getDeclaredField("outputFile"); f.setAccessible(true); f.set(bl, new File(out + "/pbem.vlog"));
        // what BasicLogger.beginOutput does, without its file chooser
        Field lo = BasicLogger.class.getDeclaredField("logOutput"); lo.setAccessible(true); ((List<?>) lo.get(bl)).clear();
        Field nu = BasicLogger.class.getDeclaredField("nextUndo"); nu.setAccessible(true); nu.setInt(bl, -1);
        Field bs = BasicLogger.class.getDeclaredField("beginningState"); bs.setAccessible(true); bs.set(bl, gm.getGameState().getRestoreCommand());
        Field md = BasicLogger.class.getDeclaredField("metadata"); md.setAccessible(true); md.set(bl, new VASSAL.build.module.metadata.SaveMetaData());
      } catch (Exception e) { e.printStackTrace(log); } });
      log.println("LOGGING " + bl.isLogging());
      SwingUtilities.invokeLater(() -> m.startGame()); V6Harness.idle();
      for (int w = 0; w < 100 && m.game().historySize() == 0; w++) Thread.sleep(150);
      if (Boolean.getBoolean("soloStart")) { log.println("STARTED SOLO: dice game " + m.game().diceGame()); SwingUtilities.invokeAndWait(() -> roster(gm).add(GameModule.getUserId(), "sender", "Allies")); }
      log.println("SIDE " + PlayerRoster() + " dice game " + m.game().diceGame() + " decision " + m.game().decision());
      Random r = new Random(5); int assumed = 0, acts = 0;
      for (int i = 0; i < 400 && assumed < 3 && m.game().phase() != Game.Phase.OVER; i++) {
        final String[] what = new String[1];
        SwingUtilities.invokeAndWait(() -> {
          Decision d = m.game().decision();
          if (m.canAct(d.side)) { Action x = RandomPlayer.choose(m.game(), r); try { m.act(x); what[0] = "ACT"; } catch (IllegalArgumentException e) { log.println("REJECTED " + x + ": " + e.getMessage()); what[0] = "REJ"; } }
          else { List<Object[]> as = m.assumable();
            if (as.isEmpty()) {   // earlier exchanges: the French turn, played here as the French
              VASSAL.build.module.PlayerRoster ro = roster(gm); ro.remove(GameModule.getUserId()); ro.add(GameModule.getUserId(), "sender", "French");
              Action x = RandomPlayer.choose(m.game(), r); try { m.act(x); what[0] = "ACT"; } catch (IllegalArgumentException e) { log.println("REJECTED(F) " + x + ": " + e.getMessage()); what[0] = "REJ"; }
              ro.remove(GameModule.getUserId()); ro.add(GameModule.getUserId(), "sender", "Allies");
              return;
            } Object[] o = as.get(0); log.println("ASSUME '" + o[0] + "' at history " + m.game().historySize()); m.assume((Action) o[1]); what[0] = "ASSUME"; }
        });
        V6Harness.waitService(m);
        if (what[0].startsWith("STUCK")) { log.println(what[0]); break; }
        if (what[0].equals("ASSUME")) { assumed++; if (assumed == 1) { V6Harness.idle(); V6Harness.snap(gm, out + "/send_after_assume.png"); } }
        else acts++;
      }
      log.println("SENT acts " + acts + " assumed " + assumed + " history " + m.game().historySize() + " rolls " + Arrays.toString(m.game().randomCounts()));
      new PrintStream(new FileOutputStream(out + "/sender_history.txt"), true, "UTF-8").print(String.join("\n", m.game().encodedHistory()));
      SwingUtilities.invokeAndWait(() -> { try { bl.write(); } catch (Exception e) { e.printStackTrace(log); } });
      log.println("WROTE " + new File(out + "/pbem.vlog").length() + " bytes");
    } else {
      SwingUtilities.invokeAndWait(() -> gm.getGameState().loadGameInForeground(new File(out + "/pbem.vlog")));
      V6Harness.idle(); Thread.sleep(1500); V6Harness.idle();
      SwingUtilities.invokeAndWait(() -> roster(gm).add(GameModule.getUserId(), "receiver", "French"));
      log.println("LOADED: side " + PlayerRoster() + " replaying " + bl.isReplaying() + " history " + (m.game() == null ? -1 : m.game().historySize()));
      Method step = BasicLogger.class.getDeclaredMethod("step"); step.setAccessible(true);
      int steps = 0; boolean forked = false;
      while (bl.isReplaying() && steps < 2000) {
        SwingUtilities.invokeAndWait(() -> { try { step.invoke(bl); } catch (Exception e) { e.printStackTrace(log); } });
        steps++;
        final boolean[] can = new boolean[1]; SwingUtilities.invokeAndWait(() -> can[0] = m.canAnswerDifferently());
        if (can[0]) {
          V6Harness.idle(); V6Harness.snap(gm, out + "/receive_assumed.png");
          int h = m.game().historySize();
          log.println("ASSUMED STEP after " + steps + " steps, history " + h + ", last log: " + m.game().log().get(m.game().log().size() - 1));
          SwingUtilities.invokeAndWait(() -> m.answerDifferently());
          V6Harness.idle();
          Decision d = m.game().decision();
          log.println("FORKED: history " + m.game().historySize() + " (was " + h + ") replaying " + bl.isReplaying() + " decision " + d + " mine " + m.canAct(d.side));
          forked = true; break;
        }
      }
      if (!forked) { log.println("NO ASSUMED STEP after " + steps + " steps"); Runtime.getRuntime().halt(1); }
      V6Harness.snap(gm, out + "/receive_forked.png");
      // answer for real and play on a little as the French
      Random r = new Random(9); int acts = 0;
      for (int i = 0; i < 40 && m.game().phase() != Game.Phase.OVER; i++) {
        final boolean[] stop = new boolean[1];
        SwingUtilities.invokeAndWait(() -> {
          Decision d = m.game().decision();
          if (!m.canAct(d.side)) { stop[0] = true; return; }
          Action x = RandomPlayer.choose(m.game(), r); try { m.act(x); } catch (IllegalArgumentException e) { log.println("REJECTED " + x + ": " + e.getMessage()); }
        });
        V6Harness.waitService(m);
        if (stop[0]) break; acts++;
      }
      V6Harness.idle(); V6Harness.snap(gm, out + "/receive_played_on.png");
      log.println("PLAYED ON " + acts + " actions; history " + m.game().historySize() + "; decision " + m.game().decision() + "; log output " + logOutputSize(bl));
    }
    log.println("DONE");
    Runtime.getRuntime().halt(0);
  }
  static VASSAL.build.module.PlayerRoster roster(GameModule gm) { return gm.getComponentsOf(VASSAL.build.module.PlayerRoster.class).get(0); }
  static String PlayerRoster() { return VASSAL.build.module.PlayerRoster.getMySide(); }
  static int logOutputSize(BasicLogger bl) { try { Field f = BasicLogger.class.getDeclaredField("logOutput"); f.setAccessible(true); return ((List<?>) f.get(bl)).size(); } catch (Exception e) { return -1; } }
}

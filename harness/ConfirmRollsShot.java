// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import ccnue.engine.*;
import ccnue.engine.Action;
import java.io.*;
import java.util.*;
import javax.swing.*;

/**
 * Confirmed rolls and Call Forward Reserves in the real VASSAL Player (docs/confirmed-rolls.md): Rolica set out with
 * CONFIRM_ROLLS and the GMT 90 deck, played by the bot for both sides through the module. Screenshots of the attacker's
 * Ready, the defender's confirmation, an acknowledgement and a Call Forward Reserves placement (mid-fade), as they come.
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -Dccnue.testReports=off -cp "build/mod:$V/*:out" ccnue.vassal.ConfirmRollsShot <vmod> <out>
 */
public final class ConfirmRollsShot {
  public static void main(String[] a) throws Exception {
    String out = a[1]; new File(out).mkdirs();
    PrintStream log = new PrintStream(new FileOutputStream(out + "/confirm.log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = "host"; TestReportCheck.log = log; TestReportCheck.closer();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule();
    SwingUtilities.invokeAndWait(() -> { gm.getPrefs().setValue(GameModule.REAL_NAME, "Mark"); gm.getPlayerWindow().setBounds(0, 0, 1440, 875); });
    Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { for (java.awt.Window x : java.awt.Window.getWindows()) if (x instanceof JDialog && x.isVisible()) x.dispose(); });
    CCNUEModule m = CCNUEModule.getInstance();
    OnlineCheck.setOut(gm, m); Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> {
      try { java.lang.reflect.Field ts = ccnue.ui.GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true); ts.setInt(m.panel, -1); } catch (Exception e) { }
      m.pendingOptions = new TreeSet<>(Arrays.asList("CONFIRM_ROLLS", "DECK:GMT90"));
      m.startGame();
    });
    Thread.sleep(2500);
    // a Call Forward Reserves card for each side, so a placement is seen
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Method add = Game.class.getDeclaredMethod("addTac", ccue.engine.Side.class, Tactician.class, String.class); add.setAccessible(true);
      for (ccue.engine.Side s : ccue.engine.Side.values()) add.invoke(m.game, s, Tactician.CALL_FORWARD_RESERVES, null); } catch (Exception e) { e.printStackTrace(log); } });
    log.println("options " + m.game.option("CONFIRM_ROLLS"));
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(3);
    Set<String> shot = new HashSet<>();
    for (int i = 0; i < 3000 && m.game.phase() != Game.Phase.OVER && shot.size() < 5; i++) {
      Game g = m.game; Decision d = g.decision();
      String key = d == null || d.msg == null ? "" : d.msg.key;
      String tag = key.equals("prompt.confirmAttack") ? (d.side == ccue.engine.Side.BOTTOM ? "ready_mine" : "ready_theirs")
          : key.equals("prompt.respondAttack") ? (d.side == ccue.engine.Side.BOTTOM ? "defend_mine" : null) : key.equals("prompt.ackChange") ? "ack" : null;
      if (tag != null && !shot.contains(tag)) { Thread.sleep(2500); OnlineCheck.shot(out + "/" + tag + ".png"); shot.add(tag); log.println("SHOT " + tag + " at step " + g.historySize() + ": " + d.msg.key); }
      boolean placing = key.equals("prompt.tacHex.RESERVES");
      Action act; try { act = bot.choose(g, r); } catch (RuntimeException e) { act = null; }
      if (act == null) act = RandomPlayer.choose(g, r);
      if (!placing && d != null && d.kind == Decision.Kind.PLAY_CARD) {   // play Call Forward Reserves when offered, to see it
      }
      final Action fa = act;
      SwingUtilities.invokeAndWait(() -> { try { m.actLocal(fa); } catch (RuntimeException e) { try { m.actLocal(RandomPlayer.choose(m.game, r)); } catch (RuntimeException e2) { } } });
      if (placing && !shot.contains("cfr")) { Thread.sleep(500); OnlineCheck.shot(out + "/cfr_fade.png"); Thread.sleep(700); OnlineCheck.shot(out + "/cfr_in.png"); shot.add("cfr"); log.println("SHOT cfr"); }
      Thread.sleep(40);
    }
    log.println("DONE shots " + shot + ", steps " + m.game.historySize());
    Runtime.getRuntime().halt(0);
  }
}

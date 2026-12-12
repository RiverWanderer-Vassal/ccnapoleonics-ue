// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import VASSAL.build.GameModule;
import ccnue.engine.*;
import ccnue.engine.Action;
import ccue.engine.Side;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * #282 Manual, stage 3, in VASSAL (hot-seat Rolica): started in Manual from the chooser's choice; Click-o-Matic (order,
 * mark attacker, target: the combat panel); correction mode (a click selects only); the hover card off and hints off as
 * set; Supervised Manual's monitor in the log; back to the rules with the return check and play going on as it stands (one OK);
 * the battle log marked "Manual at actions".
 *   xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.ui.ManualStage3Check <vmod> <out>
 */
public final class ManualStage3Check {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1];
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/manual3.log"), true, "UTF-8");
    ccnue.vassal.OnlineCheckBridge.dialogs(log);
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule();
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().setSize(1440, 875));
    Thread.sleep(2000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && !((JDialog) x).isModal()) x.dispose(); });
    Object m = ccnue.vassal.OnlineCheckBridge.setOutSolo(gm);
    GamePanel panel = (GamePanel) ManualStage2Check.get(m, "panel");
    // started in Manual (the chooser's choice), through the module's own start
    set(m, "startInManual", true);
    SwingUtilities.invokeAndWait(() -> { try { m.getClass().getMethod("startGame").invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
    for (int i = 0; i < 40 && ManualStage2Check.game(m).historySize() == 0; i++) Thread.sleep(500);
    Thread.sleep(1500);
    Game g = ManualStage2Check.game(m);
    log.println("CHECK started in Manual: " + (g.manual(Side.TOP) && g.manual(Side.BOTTOM)) + " (history " + g.historySize() + ")");
    BoardCanvas b = panel.board;
    ViewOptions.setQuiet(ViewOptions.Opt.MANUAL_HOVER, false); ViewOptions.setQuiet(ViewOptions.Opt.MANUAL_HINTS, false);
    log.println("CHECK hover card off and hints off in Manual: " + b.hoverOff() + " " + b.hintsOff());
    ViewOptions.setQuiet(ViewOptions.Opt.MANUAL_HINTS, true);
    log.println("CHECK hints back on by the option: " + !b.hintsOff());
    // Click-o-Matic: a unit not ordered; click: ordered; click: attacker; click an enemy: the combat panel
    Piece u = null, enemy = null; int best = 99;
    for (Piece p : g.pieces()) if (!p.gone && !p.isLeader() && p.hex != null && !p.ordered) for (Piece q : g.pieces()) if (!q.gone && !q.isLeader() && q.hex != null && q.side != p.side) { int d = Board.distance(p.hex, q.hex); if (d < best) { best = d; u = p; enemy = q; } }
    final Piece cu = u, ce = enemy;
    click(b, cu.hex); Thread.sleep(700);
    log.println("CHECK Click-o-Matic, first click orders: " + ManualStage2Check.game(m).piece(cu.id).ordered);
    click(b, cu.hex); Thread.sleep(500);
    log.println("CHECK second click marks the attacker: " + Integer.valueOf(cu.id).equals(b.manualAttacker));
    click(b, ce.hex); Thread.sleep(900);
    log.println("CHECK a click on the enemy opens the combat panel: " + (panel.manualCombat != null));
    OnlineCheckShot.shot(out + "/clickomatic_panel.png", log);
    SwingUtilities.invokeAndWait(() -> { if (panel.manualCombat != null) panel.manualCombat.dispose(); });
    click(b, cu.hex); Thread.sleep(400); click(b, cu.hex); Thread.sleep(700);
    log.println("CHECK clicks again: attacker, then the order cancelled: " + !ManualStage2Check.game(m).piece(cu.id).ordered);
    // correction mode: a click selects only
    ViewOptions.setQuiet(ViewOptions.Opt.MANUAL_CORRECTION, true);
    int h0 = ManualStage2Check.game(m).historySize();
    click(b, cu.hex); Thread.sleep(600);
    log.println("CHECK correction mode: the click selects " + Integer.valueOf(cu.id).equals(b.selected) + ", nothing played " + (ManualStage2Check.game(m).historySize() == h0) + ", hints off " + b.hintsOff() + ", hover off " + b.hoverOff());
    ViewOptions.setQuiet(ViewOptions.Opt.MANUAL_CORRECTION, false);
    // Supervised Manual: TOP off, then on again supervised; a long drag reported as a breach
    Side top = Side.TOP;
    SwingUtilities.invokeAndWait(() -> ManualStage2Check.act(m, new Action(Action.Type.OVERRIDE, top.name(), "MANUAL", top.name(), "0", "test")));
    SwingUtilities.invokeAndWait(() -> ManualStage2Check.act(m, new Action(Action.Type.OVERRIDE, top.name(), "MANUAL", top.name(), "2", "test")));
    g = ManualStage2Check.game(m);
    Piece tu = null; Board.Hex far = null;
    for (Piece p : g.pieces()) if (p.side == top && !p.gone && !p.isLeader() && p.hex != null && g.leaderAt(p.hex) == null) {
      for (Board.Hex h : g.board.allHexes()) if (Board.distance(h, p.hex) >= 4 && g.unitAt(h) == null && g.leaderAt(h) == null) { far = h; break; }
      if (far != null) { tu = p; break; }
    }
    int logN = g.log().size();
    final Piece ft = tu; final Board.Hex ff = far;
    SwingUtilities.invokeAndWait(() -> ManualStage2Check.act(m, new Action(Action.Type.OVERRIDE, top.name(), "PLACE", String.valueOf(ft.id), ff.toString(), "Manual")));
    List<String> nl = ManualStage2Check.game(m).log().subList(logN, ManualStage2Check.game(m).log().size());
    log.println("CHECK Supervised Manual reports in the log: " + nl);
    SwingUtilities.invokeAndWait(() -> ManualStage2Check.act(m, new Action(Action.Type.OVERRIDE, top.name(), "PLACE", String.valueOf(ft.id), ft.hex.toString(), "Manual")));
    // back to the rules: the check, then one OK (Mark, 20 Nov 2026: at once); play goes on as it stands
    Side act = ManualStage2Check.game(m).active();
    SwingUtilities.invokeAndWait(() -> panel.endManual(Arrays.asList(Side.values())));
    Thread.sleep(1500);
    g = ManualStage2Check.game(m);
    log.println("CHECK back to the rules at once: Manual off " + !g.anyManual() + ", still " + act + "'s turn: " + (g.decision() != null && g.active() == act));
    String bl = ccnue.results.BattleReport.logText(g);
    log.println("CHECK the battle log is marked: " + bl.split("\\R")[0]);
    log.println("CHECK the results are marked: " + new ccnue.results.CcnResults().extra(g).get("manual"));
    Game re = Game.replay(g.scenario, g.encodedHistory());
    log.println("CHECK the game replays to the same: " + re.stateDigest().equals(g.stateDigest()));
    OnlineCheckShot.shot(out + "/manual3_after.png", log);
    log.println("DONE"); Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
  static void click(BoardCanvas b, Board.Hex h) throws Exception {
    SwingUtilities.invokeAndWait(() -> { Point p = ManualStage2Check.screen(b, h);
      b.dispatchEvent(new MouseEvent(b, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), InputEvent.BUTTON1_DOWN_MASK, p.x, p.y, 1, false, MouseEvent.BUTTON1));
      b.dispatchEvent(new MouseEvent(b, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis() + 5, 0, p.x, p.y, 1, false, MouseEvent.BUTTON1)); });
  }
  static void set(Object o, String f, Object v) { try { Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); x.set(o, v); } catch (Exception e) { throw new RuntimeException(e); } }
}

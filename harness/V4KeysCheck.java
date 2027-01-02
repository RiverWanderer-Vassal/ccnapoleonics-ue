// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Board.Hex;
import ccnue.engine.Decision.Kind;
import ccue.engine.Side;
import VASSAL.build.GameModule;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.geom.Point2D;
import java.io.*;
import java.util.*;
import javax.swing.*;

/**
 * CCN 5.2 v4 profile (audit fixes 2, 3, 5, 7; Mark, 23 Nov 2026), in the running module: Rolica hot-seat with Confirmed
 * rolls and light confirmations. v4's keys on the unit under the pointer: Ctrl+O orders, Ctrl+A picks the attacker,
 * Ctrl+V cancels it, Ctrl+T attacks; Ctrl+1 and F5 answer with a note; F10 says the blocks lost; the quick override asks
 * nothing with both sides here; the Coming from v4 aid opens (screenshot).
 *   xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.ui.V4KeysCheck <vmod> <out>
 */
public final class V4KeysCheck {
  static PrintStream log;
  static void check(boolean ok, String what) { log.println("CHECK " + what + ": " + ok); }
  static Point at(BoardCanvas b, Hex h) { Point2D c = b.centre(h); return new Point((int) Math.round(c.getX() * b.scale + b.ox), (int) Math.round(c.getY() * b.scale + b.oy)); }
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1];
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/v4keys.log"), true, "UTF-8");
    ccnue.vassal.OnlineCheckBridge.dialogs(log);
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule();
    Thread.sleep(2000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && !((JDialog) x).isModal()) x.dispose(); });
    Object m = ccnue.vassal.OnlineCheckBridge.setOutSolo(gm);
    GamePanel panel = (GamePanel) ManualStage2Check.get(m, "panel");
    @SuppressWarnings("unchecked") Set<String> po = (Set<String>) ManualStage2Check.get(m, "pendingOptions");
    po.add("CONFIRM_ROLLS"); po.add("CONFIRM_LIGHT");
    SwingUtilities.invokeAndWait(() -> { try { m.getClass().getMethod("startGame").invoke(m); } catch (Exception e) { e.printStackTrace(log); } });
    for (int i = 0; i < 40 && ManualStage2Check.game(m).historySize() == 0; i++) Thread.sleep(500);
    Thread.sleep(800);
    GamePanel.v4Profile = true; GamePanel.extras = false;   // the v4 keys go with the v4/v5 look ("Came from v4" at the welcome; CCNUEModule.v5Look), which this check does not pick
    log.println("v4Keys " + GamePanel.v4Keys() + ", options " + ManualStage2Check.game(m).options());
    BoardCanvas b = panel.board;
    // the quick override with both sides here: no question
    String[] qr = new String[1]; SwingUtilities.invokeAndWait(() -> qr[0] = panel.quickReason("t"));
    check(I18n.t("ui.override.reasonOwn").equals(qr[0]), "quick override asks nothing in hot seat (" + qr[0] + ")");
    // keys with no meaning under the rules: a note
    SwingUtilities.invokeAndWait(() -> panel.v4Key(KeyEvent.VK_1, true, false, false));
    check(I18n.t("ui.v4keys.hits").equals(panel.flashText), "Ctrl+1 says hits are applied (" + panel.flashText + ")");
    SwingUtilities.invokeAndWait(() -> panel.fnKeys.dispatchKeyEvent(new KeyEvent(panel, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_F10, KeyEvent.CHAR_UNDEFINED)));
    log.println("F10 note: " + panel.flashText);
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(3);
    boolean ordered = false, attackerPicked = false, cancelled = false, attacked = false, lightSeen = false;
    for (int step = 0; step < 3000 && !(ordered && attacked); step++) {
      Game g = ManualStage2Check.game(m); Decision d = g.decision();
      if (d == null || g.winner() != null) break;
      if (!ordered && d.kind == Kind.ORDER) {
        Piece u = null; for (int id : d.pieces) { Piece p = g.piece(id); if (!p.isLeader() && !p.ordered && p.hex != null && g.leaderAt(p.hex) == null) { u = p; break; } }
        if (u != null) {
          Piece fu = u; Point pt = at(b, u.hex);
          SwingUtilities.invokeAndWait(() -> { b.lastMouse = pt; panel.v4Key(KeyEvent.VK_O, true, false, false); });
          Thread.sleep(300);
          ordered = ManualStage2Check.game(m).piece(fu.id).ordered;
          check(ordered, "Ctrl+O orders the unit under the pointer (" + fu.id + " at " + fu.hex + ")");
          continue;
        }
      }
      if (!attacked && d.kind == Kind.COMBAT) {
        Piece att = null; Hex tgt = null;
        for (int id : d.pieces) { Piece p = g.piece(id); if (!BoardCanvas.prePartners(g, p, new ArrayList<>()).isEmpty()) continue;
          for (Hex t : Combat.targets(g, p)) if (BoardCanvas.supportCandidates(g, p, t).isEmpty()) { att = p; tgt = t; break; } if (att != null) break; }
        if (att != null) {
          Piece fa = att; Hex ft = tgt; Point pa = at(b, fa.hex), pt = at(b, ft);
          SwingUtilities.invokeAndWait(() -> { b.lastMouse = pa; panel.v4Key(KeyEvent.VK_A, true, false, false); });
          attackerPicked = b.selected != null && b.selected == fa.id;
          check(attackerPicked, "Ctrl+A picks the attacker under the pointer");
          SwingUtilities.invokeAndWait(() -> panel.v4Key(KeyEvent.VK_V, true, false, false));
          cancelled = b.selected == null;
          check(cancelled, "Ctrl+V cancels the attack being set up (" + panel.flashText + ")");
          int h0 = g.historySize();
          SwingUtilities.invokeAndWait(() -> { b.lastMouse = pa; panel.v4Key(KeyEvent.VK_A, true, false, false); b.lastMouse = pt; panel.v4Key(KeyEvent.VK_T, true, false, false); });
          Thread.sleep(400);
          Game g2 = ManualStage2Check.game(m);
          attacked = g2.historySize() > h0;
          check(attacked, "Ctrl+T attacks the target under the pointer (now " + (g2.decision() == null ? null : g2.decision().msg == null ? g2.decision().kind : g2.decision().msg.key) + ")");
          // Ready by the ribbon: the rules' count
          int[] lit = new int[1]; SwingUtilities.invokeAndWait(() -> lit[0] = panel.ribbonLit());
          int[] st = Combat.ribbonStep(g2);
          if (st != null) {
            int h1 = g2.historySize();
            SwingUtilities.invokeAndWait(() -> panel.ribbonPress(st[1], false)); Thread.sleep(400);
            Game g3 = ManualStage2Check.game(m); Decision d3 = g3.decision();
            boolean defAsked = d3 != null && d3.msg != null && "prompt.respondAttack".equals(d3.msg.key);
            lightSeen = g3.historySize() > h1 && (!defAsked || d3.options.size() > 1);
            check(lightSeen, "the ribbon's count is the Ready, and the defender is asked only with a choice (now " + (d3 == null ? null : d3.msg == null ? d3.kind : d3.msg.key + " " + d3.options) + ")");
          }
          continue;
        }
      }
      Action x = bot.choose(g, r);
      if (x == null) { Thread.sleep(100); continue; }
      SwingUtilities.invokeAndWait(() -> panel.act(x));
      Thread.sleep(20);
    }
    SwingUtilities.invokeAndWait(() -> panel.fnKeys.dispatchKeyEvent(new KeyEvent(panel, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_F5, KeyEvent.CHAR_UNDEFINED)));
    check(I18n.t("ui.v4keys.f5").equals(panel.flashText), "F5 says where its job went");
    SwingUtilities.invokeAndWait(() -> panel.fnKeys.dispatchKeyEvent(new KeyEvent(panel, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, KeyEvent.VK_F10, KeyEvent.CHAR_UNDEFINED)));
    log.println("F10 note: " + panel.flashText);
    check(panel.flashText != null && panel.flashText.startsWith(I18n.t("ui.v4keys.lost", "").replace(".", "").trim()), "F10 says the blocks lost");
    SwingUtilities.invokeAndWait(() -> PlayerAids.showV4(panel));
    Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> { for (Window w : Window.getWindows()) if (w instanceof JFrame && w.isVisible() && I18n.t("ui.aids.title").equals(((JFrame) w).getTitle())) {
      w.setSize(1000, 820); w.validate();
      java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w.getWidth(), w.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
      Graphics2D g2 = im.createGraphics(); w.paint(g2); g2.dispose();
      try { javax.imageio.ImageIO.write(im, "png", new File(out + "/v4aid.png")); log.println("SHOT v4aid.png"); } catch (IOException e) { e.printStackTrace(log); }
    } });
    log.println("DONE");
    Runtime.getRuntime().halt(0);
  }
}

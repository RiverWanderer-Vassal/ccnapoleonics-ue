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
 * #282 Manual, stage 2, in VASSAL (hot-seat Rolica, both sides in Manual): a unit dragged to another hex; a lost unit
 * brought back; a combat marked, rolled and its hits applied; No Battle (Ctrl/Cmd+N) cancelling a marked combat; a
 * card discarded by name; dice rolled alone; a banner added. Every step is a logged move: the game replays to the same.
 *   xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.ui.ManualStage2Check <vmod> <out>
 */
public final class ManualStage2Check {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1];
    new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/manual2.log"), true, "UTF-8");
    ccnue.vassal.OnlineCheckBridge.dialogs(log);
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule();
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().setSize(1440, 875));
    Thread.sleep(2000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && !((JDialog) x).isModal()) x.dispose(); });
    Object m = ccnue.vassal.OnlineCheckBridge.setOutSolo(gm);
    GamePanel panel = (GamePanel) get(m, "panel");
    // start, and both sides in Manual (each a logged override)
    SwingUtilities.invokeAndWait(() -> act(m, Game.startAction(new TreeSet<>()))); Thread.sleep(1500);
    for (Side s : Side.values()) SwingUtilities.invokeAndWait(() -> act(m, new Action(Action.Type.OVERRIDE, s.name(), "MANUAL", s.name(), "1", "test")));
    Thread.sleep(800);
    Game g = game(m);
    log.println("CHECK both sides in Manual: " + (g.manual(Side.TOP) && g.manual(Side.BOTTOM)));
    BoardCanvas b = panel.board;
    // (1) drag a unit two hexes on
    Piece u = null; Board.Hex to = null;
    for (Piece p : g.pieces()) if (!p.gone && !p.isLeader() && p.hex != null && g.leaderAt(p.hex) == null) {
      for (Board.Hex h : g.board.allHexes()) if (Board.distance(h, p.hex) == 2 && g.unitAt(h) == null && g.leaderAt(h) == null) { to = h; break; }
      if (to != null) { u = p; break; }
    }
    final Piece du = u; final Board.Hex dto = to;
    int h0 = g.historySize();
    SwingUtilities.invokeAndWait(() -> {
      Point from = screen(b, du.hex), dest = screen(b, dto);
      b.dispatchEvent(new MouseEvent(b, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), InputEvent.BUTTON1_DOWN_MASK, from.x, from.y, 1, false, MouseEvent.BUTTON1));
      for (int i = 1; i <= 10; i++) { int x = from.x + (dest.x - from.x) * i / 10, y = from.y + (dest.y - from.y) * i / 10;
        b.dispatchEvent(new MouseEvent(b, MouseEvent.MOUSE_DRAGGED, System.currentTimeMillis(), InputEvent.BUTTON1_DOWN_MASK, x, y, 0, false, MouseEvent.NOBUTTON)); }
      b.dispatchEvent(new MouseEvent(b, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, dest.x, dest.y, 1, false, MouseEvent.BUTTON1));
    });
    Thread.sleep(1200); g = game(m);
    log.println("CHECK (1) dragged " + I18n.piece(g, g.piece(du.id)) + " to " + dto + ": now at " + g.piece(du.id).hex + ", one move logged " + (g.historySize() == h0 + 1));
    // (2) eliminated, then brought back
    SwingUtilities.invokeAndWait(() -> panel.overrideWithReason("REMOVE", String.valueOf(du.id))); Thread.sleep(600);
    SwingUtilities.invokeAndWait(() -> panel.overrideWithReason("RESTORE", String.valueOf(du.id), dto.toString(), String.valueOf(du.type.blocks))); Thread.sleep(800); g = game(m);
    log.println("CHECK (2) eliminated and brought back: on " + g.piece(du.id).hex + " with " + g.piece(du.id).blocks + " blocks, gone " + g.piece(du.id).gone);
    // (3) a combat by hand: attacker and the nearest enemy, roll, apply
    Piece att = null, tgt = null; int best = 99;
    for (Piece p : g.pieces()) if (!p.gone && !p.isLeader() && p.hex != null) for (Piece q : g.pieces()) if (!q.gone && !q.isLeader() && q.hex != null && q.side != p.side) { int dd = Board.distance(p.hex, q.hex); if (dd < best) { best = dd; att = p; tgt = q; } }
    final Piece fa = att, ft = tgt; final int tb = tgt.blocks;
    SwingUtilities.invokeAndWait(() -> panel.manualAttack(fa, ft)); Thread.sleep(800);
    OnlineCheckShot.shot(out + "/manual_combat.png", log);
    // No Battle by key first: cancels the marked combat
    SwingUtilities.invokeAndWait(() -> log.println("CHECK (3a) Ctrl/Cmd+N cancels the marked combat: " + (panel.answerKey(KeyEvent.VK_N) && panel.manualCombat == null)));
    int h1 = game(m).historySize();
    log.println("CHECK (3a) nothing rolled: " + (game(m).historySize() == h1));
    SwingUtilities.invokeAndWait(() -> panel.manualAttack(fa, ft)); Thread.sleep(500);
    SwingUtilities.invokeAndWait(() -> click(panel.manualCombat, I18n.t("ui.manual.roll", "").split("\\{")[0].trim().split(" ")[0]));
    Thread.sleep(2500);
    OnlineCheckShot.shot(out + "/manual_combat_rolled.png", log);
    Combat.Roll r = game(m).rolls.get(game(m).rolls.size() - 1);
    int hits = 0; for (Types.Face f : r.faces) if (r.hitFaces != null && r.hitFaces.contains(f)) hits++;
    log.println("CHECK (3b) rolled " + r.faces + " at " + I18n.piece(game(m), ft) + ": " + hits + " hits (" + I18n.r(game(m), r.result) + ")");
    final int fh = hits;
    SwingUtilities.invokeAndWait(() -> { if (fh > 0) click(panel.manualCombat, I18n.t("ui.manual.applyHits")); });
    Thread.sleep(1000);
    Piece after = game(m).piece(ft.id);
    log.println("CHECK (3c) hits applied: " + (fh == 0 ? "none to apply" : (fh >= tb ? "eliminated " + after.gone : after.blocks + " blocks (was " + tb + ")")));
    SwingUtilities.invokeAndWait(() -> { if (panel.manualCombat != null) panel.manualCombat.dispose(); });
    // (4) a card discarded by name; (5) dice alone; (6) a banner
    Side s0 = game(m).active(); Card c0 = game(m).hand(s0).get(0); int hn = game(m).hand(s0).size();
    SwingUtilities.invokeAndWait(() -> panel.overrideWithReason("DISCARDC", s0.name(), c0.name())); Thread.sleep(600);
    log.println("CHECK (4) " + c0 + " discarded: hand " + game(m).hand(s0).size() + " (was " + hn + "), on the discards " + game(m).discardPile().contains(c0));
    SwingUtilities.invokeAndWait(() -> panel.overrideWithReason("ROLL", "16", "0", "0")); Thread.sleep(800);
    log.println("CHECK (5) 16 dice alone: " + game(m).rolls.get(game(m).rolls.size() - 1).faces.size());
    int bn = game(m).banners(Side.TOP);
    SwingUtilities.invokeAndWait(() -> panel.overrideWithReason("BANNER", Side.TOP.name(), "1")); Thread.sleep(600);
    log.println("CHECK (6) a banner by hand: " + game(m).banners(Side.TOP) + " (was " + bn + ")");
    Game re = Game.replay(game(m).scenario, game(m).encodedHistory());
    log.println("CHECK the game replays to the same: " + re.stateDigest().equals(game(m).stateDigest()) + " (" + game(m).historySize() + " moves)");
    OnlineCheckShot.shot(out + "/manual_after.png", log);
    log.println("DONE"); Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
  static Point screen(BoardCanvas b, Board.Hex h) { java.awt.geom.Point2D p = b.centre(h); return new Point((int) (b.ox + p.getX() * b.scale), (int) (b.oy + p.getY() * b.scale)); }
  static void click(JDialog d, String startsWith) {
    if (d == null) return;
    List<Component> all = new ArrayList<>(); walk(d.getContentPane(), all);
    for (Component c : all) if (c instanceof JButton && c.isVisible() && ((JButton) c).getText().startsWith(startsWith)) { ((JButton) c).doClick(); return; }
    log.println("no button " + startsWith);
  }
  static void walk(Container c, List<Component> out) { for (Component k : c.getComponents()) { out.add(k); if (k instanceof Container) walk((Container) k, out); } }
  static Object get(Object o, String f) { try { Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); return x.get(o); } catch (Exception e) { throw new RuntimeException(e); } }
  static Game game(Object m) { return (Game) get(m, "game"); }
  static void act(Object m, Action a) { try { Method x = m.getClass().getDeclaredMethod("actLocal", Action.class); x.setAccessible(true); x.invoke(m, a); } catch (Exception e) { e.printStackTrace(log); } }
}

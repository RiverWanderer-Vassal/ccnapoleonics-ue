// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.lang.reflect.*;
import java.util.*;
import javax.swing.*;

/** The keys Mark asked for (16 Nov 2026; 20 Nov: "F12 ... still not working in UE"), pressed for real (java.awt.Robot)
 *  with the focus where it usually is in VASSAL: an empty chat line in the main window; then from the hand's own window.
 *  xvfb-run -a java -cp "build/mod:$V/*:out" ccnue.ui.KeysCheck */
public final class KeysCheck {
  static Robot robot; static int fails;
  static void press(int k) throws Exception { Window aw = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow(); System.out.println("  key " + KeyEvent.getKeyText(k) + " active=" + (aw == null ? null : aw.getClass().getSimpleName() + (aw instanceof Frame ? ":" + ((Frame) aw).getTitle() : aw instanceof Dialog ? ":" + ((Dialog) aw).getTitle() : ""))); robot.keyPress(k); robot.keyRelease(k); robot.waitForIdle(); Thread.sleep(250); }
  /** Bare X has no window manager to give the focus back: a click on the chat line does. */
  static void focusChat(JTextField c) throws Exception {
    Point[] at = new Point[1]; SwingUtilities.invokeAndWait(() -> { Point p = c.getLocationOnScreen(); at[0] = new Point(p.x + 20, p.y + c.getHeight() / 2); });
    robot.mouseMove(at[0].x, at[0].y); robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); robot.waitForIdle(); Thread.sleep(300);
  }
  static void check(String what, boolean ok) { System.out.println((ok ? "OK   " : "FAIL ") + what); if (!ok) fails++; }
  public static void main(String[] a) throws Exception {
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MB02")) text = t;
    Game g = new Game(Scenario.parse(text), new Random(4)); g.start(Collections.emptySet());
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(4);
    // to a Move decision, where Finish movement is offered
    for (int i = 0; i < 3000 && !(g.decision() != null && g.decision().kind == Decision.Kind.MOVE && g.historySize() > 6); i++) { try { g.apply(bot.choose(g, r)); } catch (RuntimeException e) { RandomPlayer.step(g, r); } }
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1]; JTextField[] chat = new JTextField[1]; JFrame[] f = new JFrame[1];
    SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); s.panel = p[0]; f[0] = new JFrame(); f[0].setLayout(new BorderLayout()); f[0].add(p[0], BorderLayout.CENTER);
      chat[0] = new JTextField(30); f[0].add(chat[0], BorderLayout.SOUTH); f[0].setSize(1440, 875); f[0].setVisible(true); p[0].refresh(); });
    Thread.sleep(1500); robot = new Robot(); robot.setAutoDelay(30);
    SwingUtilities.invokeAndWait(() -> { f[0].toFront(); chat[0].requestFocusInWindow(); }); Thread.sleep(400);
    System.out.println("focus: " + KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner().getClass().getSimpleName() + ", decision " + g.decision().kind);
    boolean t0 = p[0].board.terrainOnly; press(KeyEvent.VK_F7); check("F7 terrain alone (focus in the empty chat line)", p[0].board.terrainOnly != t0); press(KeyEvent.VK_F7);
    press(KeyEvent.VK_F1); Thread.sleep(300); check("F1 player aids open", visible("PlayerAids", f[0]) ); press(KeyEvent.VK_F1); Thread.sleep(300);
    focusChat(chat[0]);
    int h = g.historySize(); Decision.Kind before = g.decision().kind; press(KeyEvent.VK_F12); Thread.sleep(500);
    check("F12 finishes the phase (" + before + " -> " + (g.decision() == null ? "-" : g.decision().kind) + ", history " + h + " -> " + g.historySize() + ")", g.historySize() > h);
    focusChat(chat[0]);
    press(KeyEvent.VK_F6); Thread.sleep(600); check("F6 battlefield in its own window", BattlefieldWindow.isOpen());
    press(KeyEvent.VK_F3); Thread.sleep(600); check("F3 every window back into the main one", !BattlefieldWindow.isOpen());
    press(KeyEvent.VK_F3); Thread.sleep(600); check("F3 again: as they were", BattlefieldWindow.isOpen());
    SwingUtilities.invokeAndWait(() -> { if (BattlefieldWindow.isOpen()) p[0].battleWin.toggle(); }); Thread.sleep(500); focusChat(chat[0]);
    press(KeyEvent.VK_ESCAPE); Thread.sleep(500); check("Esc the hand in its own window", p[0].handWin.isOpen());
    // from the hand's window
    { Point[] at = new Point[1]; SwingUtilities.invokeAndWait(() -> { JDialog d = p[0].handWin.win; Point q = d.getLocationOnScreen(); at[0] = new Point(q.x + d.getWidth() / 2, q.y + d.getHeight() - 12); });
      robot.mouseMove(at[0].x, at[0].y); robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK); robot.waitForIdle(); Thread.sleep(400); }
    System.out.println("active: " + KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow());
    t0 = p[0].board.terrainOnly; press(KeyEvent.VK_F7); check("F7 from the hand's window", p[0].board.terrainOnly != t0); press(KeyEvent.VK_F7);
    press(KeyEvent.VK_ESCAPE); Thread.sleep(500); check("Esc from the hand's window: back in the main one", !p[0].handWin.isOpen());
    // Esc while typing a chat line stays the chat's
    focusChat(chat[0]); SwingUtilities.invokeAndWait(() -> chat[0].setText("hello"));
    press(KeyEvent.VK_ESCAPE); Thread.sleep(400); check("Esc while typing is left alone", !p[0].handWin.isOpen());
    SwingUtilities.invokeAndWait(() -> chat[0].setText(""));
    // undo still works
    h = s.game().historySize(); robot.keyPress(KeyEvent.VK_CONTROL); press(KeyEvent.VK_Z); robot.keyRelease(KeyEvent.VK_CONTROL); Thread.sleep(600);
    check("Ctrl+Z undo (history " + h + " -> " + s.game().historySize() + ", the game is replayed without its last step)", s.game().historySize() < h);
    // F12 through the turn's phases: Finish movement, Finish combat, then the next player's Done ordering where offered
    for (int i = 0; i < 4; i++) {
      Decision d0 = s.game().decision(); if (d0 == null) break;
      int hh = s.game().historySize(); String what = d0.kind + (d0.msg == null ? "" : " " + d0.msg.key);
      focusChat(chat[0]); press(KeyEvent.VK_F12); Thread.sleep(500);
      System.out.println("  F12 at " + what + ": history " + hh + " -> " + s.game().historySize());
      if (s.game().historySize() == hh) break;
    }
    System.out.println("RESULT keys: " + fails + " failures");
    System.exit(0);
  }
  static boolean visible(String cls, Window main) {
    for (Window w : Window.getWindows()) if (w.isShowing() && w != main && w instanceof JFrame) return true;
    return false;
  }
}

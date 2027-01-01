// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.event.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** The hand window docks only with Shift held (core HandDock; Mark, 31 Dec 2026: "re-docking should occur by shift-drag of
 *  the hand window to the docking zone"); 12 Days keeps hold-to-dock. xvfb-run java -cp "build/mod:$V/*" ccnue.ui.HandDockCheck */
public final class HandDockCheck {
  static int fails;
  static void check(String what, boolean ok) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; }
  /** Shift pressed or let go, as the module sees it (a key event on the game's panel). */
  static void shift(Component c, boolean on) {
    Runnable r = () -> c.dispatchEvent(new KeyEvent(c, on ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED, System.currentTimeMillis(), on ? InputEvent.SHIFT_DOWN_MASK : 0, KeyEvent.VK_SHIFT, KeyEvent.CHAR_UNDEFINED));
    if (SwingUtilities.isEventDispatchThread()) r.run(); else try { SwingUtilities.invokeAndWait(r); } catch (Exception e) { throw new RuntimeException(e); }
  }
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> Standalone.setArt(System.getProperty("ccnue.art", "art")));
    java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").clear();
    List<String> h = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/MD15-Paul-26113001.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) h.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MD15")) sc = Scenario.parse(t);
    Game g = Game.replay(sc, h.subList(0, 6));
    Standalone[] s = { null }; JFrame[] f = { null };
    SwingUtilities.invokeAndWait(() -> { s[0] = new Standalone(g); s[0].panel = new GamePanel(s[0]); s[0].panel.tourStep = -1; s[0].panel.tourShown = true;
      f[0] = new JFrame(); f[0].setContentPane(s[0].panel); f[0].setBounds(0, 0, 1440, 875); f[0].setVisible(true); s[0].panel.refresh(); });
    Thread.sleep(500);
    GamePanel p = s[0].panel;
    SwingUtilities.invokeAndWait(() -> p.handWin.open());
    Thread.sleep(1000);
    check("the hand window is open", p.handWin.isOpen());
    check("the core hand window", p.handWin.core != null && p.handWin.core.isOpen() && p.handWin.win == p.handWin.core.window());
    Point[] gp = new Point[1]; SwingUtilities.invokeAndWait(() -> gp[0] = p.getLocationOnScreen());
    // a plain drag to the top edge: held there longer than the old 1.3 s, it stays a window
    shift(p, false);
    SwingUtilities.invokeAndWait(() -> p.handWin.win.setLocation(gp[0].x + 300, gp[0].y + 3));
    Thread.sleep(1800);
    check("a plain drag to the edge never docks", p.handWin.isOpen() && p.handWin.core.hint() == null);
    // with Shift: lit, then docked at rest
    // Shift held (the test screen's pointer says it is up, so keep saying it is down)
    Thread holder = new Thread(() -> { try { while (!Thread.interrupted()) { shift(p, true); Thread.sleep(20); } } catch (InterruptedException e) { } });
    holder.setDaemon(true); holder.start();
    SwingUtilities.invokeAndWait(() -> { shift(p, true); p.handWin.win.setLocation(gp[0].x + 301, gp[0].y + 4); });
    Thread.sleep(150);
    check("Shift: the band's zone lit", "BAND".equals(p.handWin.core.hintMode()) && p.handWin.core.hint() != null);
    Thread.sleep(800);
    check("Shift held at rest: docked above the battlefield", !p.handWin.isOpen() && "BAND".equals(ViewOptions.handLayout()));
    holder.interrupt(); shift(p, false);
    // out again, minimised (the Mac's yellow button, as the module sees it), and back from the button
    SwingUtilities.invokeAndWait(() -> p.handWin.open());
    Thread.sleep(600);
    SwingUtilities.invokeAndWait(() -> { Window w = p.handWin.win; if (w instanceof JDialog) { w.dispatchEvent(new java.awt.event.WindowEvent(w, java.awt.event.WindowEvent.WINDOW_ICONIFIED)); }
      else ((Frame) w).setExtendedState(Frame.ICONIFIED); });
    Thread.sleep(300);
    SwingUtilities.invokeAndWait(() -> p.handWin.open());
    Thread.sleep(300);
    check("the button brings a minimised window back", p.handWin.isOpen() && p.handWin.win.isShowing() && !ccue.ui.OwnWindow.minimised(p.handWin.win));
    SwingUtilities.invokeAndWait(() -> p.handWin.close());
    // the button's tooltip says Shift
    check("tooltip names Shift", ccue.ui.HandDock.tip(I18n::t).contains("Shift"));
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}

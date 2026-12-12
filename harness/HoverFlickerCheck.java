// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import VASSAL.build.GameModule;
import java.awt.*;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * Mark, 14 Nov 2026: at some pointer positions the hover card opened and closed rapidly. The real pointer (Robot) rests on
 * units near the board's foot and right side; the card must open once and stay, and never lie under the pointer.
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.ui.HoverFlickerCheck <vmod> <out>
 */
public final class HoverFlickerCheck {
  public static void main(String[] a) throws Exception {
    new File(a[1]).mkdirs(); PrintStream log = new PrintStream(new FileOutputStream(a[1] + "/flicker.log"), true, "UTF-8");
    ccnue.vassal.OnlineCheck.log = log; ccnue.vassal.OnlineCheck.who = "host"; ccnue.vassal.OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule();
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().setBounds(0, 0, 1440, 875));
    Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible()) x.dispose(); });
    ccnue.vassal.CCNUEModule m = ccnue.vassal.CCNUEModule.getInstance();
    ccnue.vassal.OnlineCheck.setOut(gm, m);
    Thread.sleep(3000);
    java.lang.reflect.Field pf = ccnue.vassal.CCNUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    GamePanel p = (GamePanel) pf.get(m);
    java.lang.reflect.Field ts = GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { ts.setInt(p, -1); p.refresh(); } catch (Exception e) { } });
    Thread.sleep(1500);
    BoardCanvas bc = p.board();
    java.lang.reflect.Field gf = ccnue.vassal.CCNUEModule.class.getDeclaredField("game"); gf.setAccessible(true);
    ccnue.engine.Game game = (ccnue.engine.Game) gf.get(m);
    final List<Point> found = new ArrayList<>();
    SwingUtilities.invokeAndWait(() -> {
      int w = bc.getWidth(), h = bc.getHeight(); Set<Object> seen = new HashSet<>();
      for (int y = 10; y < h - 4; y += 9) for (int x = 10; x < w - 4; x += 9) {
        boolean edge = y > h * 0.7 || x > w * 0.7; if (!edge) continue;
        ccnue.engine.Board.Hex hx = bc.hexAt(new Point(x, y)); if (hx == null || game.unitAt(hx) == null) continue;
        Object key = hx + ":" + (x * 3 / Math.max(1, w / 20)) + ":" + (y * 3 / Math.max(1, h / 20)); if (!seen.add(key)) continue;
        Point s = new Point(x, y); SwingUtilities.convertPointToScreen(s, bc); found.add(s);
      }
    });
    List<Point> pts = found; Collections.shuffle(pts, new Random(7)); if (pts.size() > 30) pts = pts.subList(0, 30);
    Robot r = new Robot(); int bad = 0, under = 0, shown = 0;
    for (Point s : pts) {
      r.mouseMove(s.x - 30, s.y - 30); Thread.sleep(150); r.mouseMove(s.x, s.y);
      int changes = 0; Object last = null; boolean wasUnder = false;
      for (int i = 0; i < 60; i++) {
        Thread.sleep(30); Object k = Magnifier.key();
        if (!Objects.equals(k, last)) { changes++; last = k; }
        if (k != null) for (Window w : Window.getWindows()) if (w.isVisible() && w != gm.getPlayerWindow() && w.getBounds().contains(s)) { wasUnder = true; if (i == 59) log.println("  window " + w.getClass().getName() + " " + w.getBounds()); }
        if (k != null) { JLayeredPane lp = ((JFrame) gm.getPlayerWindow()).getLayeredPane(); for (Component c : lp.getComponentsInLayer(JLayeredPane.POPUP_LAYER)) if (c.isShowing()) { Rectangle q = new Rectangle(c.getLocationOnScreen(), c.getSize()); if (q.contains(s)) { wasUnder = true; if (i == 59) log.println("  layer " + c.getClass().getName() + " " + q + " key " + k); } } }
      }
      if (last != null) shown++;
      if (changes > 2) bad++; if (wasUnder) under++;
      if (changes > 2 || wasUnder) log.println("POINT " + s + ": key changes " + changes + ", card under the pointer " + wasUnder);
    }
    log.println("CHECK " + pts.size() + " points on units near the foot and right side: cards shown " + shown + ", flickering " + bad + ", under the pointer " + under);
    Runtime.getRuntime().halt(0);
  }
}

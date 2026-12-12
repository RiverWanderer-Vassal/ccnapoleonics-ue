// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import VASSAL.build.GameModule;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * #385, the battlefield in a window of its own: from the chooser (set-up: the battle being chosen shows there), on into
 * the game in the same window, F6, the board's button, closing (back in the main window) and remembered on this computer.
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.ui.BattleWindowCheck <vmod> <out>
 */
public final class BattleWindowCheck {
  static PrintStream log;
  public static void main(String[] a) throws Exception {
    String out = a[1]; new File(out).mkdirs(); log = new PrintStream(new FileOutputStream(out + "/battlewin.log"), true, "UTF-8");
    BattlefieldWindow.prefs().clear();
    ccnue.vassal.OnlineCheck.log = log; ccnue.vassal.OnlineCheck.who = "host"; ccnue.vassal.OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", a[0] }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) Thread.sleep(300);
    GameModule gm = GameModule.getGameModule(); JFrame main = (JFrame) gm.getPlayerWindow();
    SwingUtilities.invokeAndWait(() -> main.setBounds(0, 0, 1440, 875));
    Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible()) x.dispose(); });
    ccnue.vassal.CCNUEModule m = ccnue.vassal.CCNUEModule.getInstance();
    java.lang.reflect.Method ss = ccnue.vassal.CCNUEModule.class.getDeclaredMethod("showStart"); ss.setAccessible(true);
    SwingUtilities.invokeAndWait(() -> { try { ss.invoke(m); } catch (Exception e) { e.printStackTrace(log); } }); Thread.sleep(2500);
    ScenarioBrowser b = browser(main);
    SwingUtilities.invokeAndWait(b::toggleBattlefield); Thread.sleep(1500);
    log.println("CHECK set-up: window open " + BattlefieldWindow.isOpen() + ", shows the chosen battle " + BattlefieldWindow.holds(b.bigPane) + ", title '" + frame().getTitle() + "', bounds " + frame().getBounds() + ", preview image " + (b.bigPreview != null && b.bigPreview.im != null));
    shot(frame(), out + "/1_setup_window.png"); shot(main, out + "/1_setup_main.png");
    // on into a game: the same window takes the battlefield
    Window before = frame();
    ccnue.vassal.OnlineCheck.setOut(gm, m); Thread.sleep(3500);
    java.lang.reflect.Field pf = ccnue.vassal.CCNUEModule.class.getDeclaredField("panel"); pf.setAccessible(true);
    GamePanel p = (GamePanel) pf.get(m);
    SwingUtilities.invokeAndWait(p::refresh); Thread.sleep(1500);
    log.println("CHECK game: same window " + (frame() == before) + ", holds the battlefield " + p.battleWin.isOpen() + ", main shows the placeholder " + (p.right.getLeftComponent() == p.battleWin.placeholder) + ", board " + p.board().getWidth() + "x" + p.board().getHeight());
    shot(frame(), out + "/2_game_window.png"); shot(main, out + "/2_game_main.png");
    // Start game in the window: the battle begins there, with its prompt
    SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Field ts = GamePanel.class.getDeclaredField("tourStep"); ts.setAccessible(true); ts.setInt(p, -1); } catch (Exception e) { } m.startGame(); p.refresh(); });
    Thread.sleep(2500);
    java.lang.reflect.Field gf = ccnue.vassal.CCNUEModule.class.getDeclaredField("game"); gf.setAccessible(true);
    ccnue.engine.Game g = (ccnue.engine.Game) gf.get(m);
    log.println("CHECK started in the window: history " + g.historySize() + ", decision " + (g.decision() == null ? null : g.decision().kind) + ", prompt '" + p.promptText.getText().replaceAll("<[^>]*>", "").trim() + "', still in the window " + p.battleWin.isOpen());
    shot(frame(), out + "/2b_started_window.png");
    // F6 swaps (the key in the main window's root pane)
    JRootPane rp = main.getRootPane();
    log.println("CHECK F6 bound in the main window " + (rp.getActionForKeyStroke(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_F6, 0)) != null) + ", in the battlefield window " + (frame().getRootPane().getActionForKeyStroke(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_F6, 0)) != null));
    // closing: back in the main window
    SwingUtilities.invokeAndWait(() -> BattlefieldWindow.close(true)); Thread.sleep(1500);
    log.println("CHECK closed: window open " + BattlefieldWindow.isOpen() + ", battlefield back " + (p.right.getLeftComponent() == p.centre) + ", board " + p.board().getWidth() + "x" + p.board().getHeight() + ", wanted " + BattlefieldWindow.wanted());
    shot(main, out + "/3_closed_main.png");
    // the board's ⧉ button opens it again
    SwingUtilities.invokeAndWait(() -> p.board().zoomClick(new Point(p.board().zoomButton(3).x + 5, p.board().zoomButton(3).y + 5))); Thread.sleep(1500);
    log.println("CHECK board button: window open " + p.battleWin.isOpen() + ", wanted " + BattlefieldWindow.wanted());
    // remembered: a refresh after the window went away (as a new session) opens it again
    SwingUtilities.invokeAndWait(() -> { BattlefieldWindow.release(p.centre); BattlefieldWindow.close(false); }); Thread.sleep(800);
    SwingUtilities.invokeAndWait(p::refresh); Thread.sleep(1500);
    log.println("CHECK remembered: reopened on refresh " + p.battleWin.isOpen());
    log.println("DONE"); Thread.sleep(300); Runtime.getRuntime().halt(0);
  }
  static JFrame frame() { JFrame f = BattlefieldWindow.frame(); return f != null ? f : new JFrame("none"); }
  static ScenarioBrowser browser(Container c) { List<Component> all = new ArrayList<>(); ccnue.vassal.OnlineCheck.walk(c, all); for (Component k : all) if (k instanceof ScenarioBrowser) return (ScenarioBrowser) k; throw new IllegalStateException("no browser"); }
  static void shot(Window w, String f) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { BufferedImage im = new BufferedImage(Math.max(1, w.getWidth()), Math.max(1, w.getHeight()), BufferedImage.TYPE_INT_RGB); w.paint(im.getGraphics()); javax.imageio.ImageIO.write(im, "png", new File(f)); } catch (Exception e) { e.printStackTrace(log); } });
  }
}

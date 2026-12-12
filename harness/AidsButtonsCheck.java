// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.io.*;
import javax.swing.*;

/**
 * Mark, 14 Nov 2026: (1) the chooser's hover card covered the map's buttons; (2) after the credits, Battle notes had pale,
 * centred text (core ScrollingCredits styled Swing's shared style sheet; core v0.8.1). Hovers along the map's right side
 * until a card shows, checks it stays left of the buttons; shows the credits, then Battle notes, and shoots both.
 *   xvfb-run -a java -Duser.home=H -cp "build/mod:$V/*:out" ccnue.vassal.AidsButtonsCheck <vmod> <out>
 */
public final class AidsButtonsCheck {
  public static void main(String[] a) throws Exception {
    String vmod = a[0], out = a[1]; new File(out).mkdirs();
    PrintStream log = new PrintStream(new FileOutputStream(out + "/aids.log"), true, "UTF-8");
    OnlineCheck.log = log; OnlineCheck.who = "host"; OnlineCheck.dialogs();
    new Thread(() -> { try { VASSAL.launch.Player.main(new String[] { "--load", vmod }); } catch (Throwable t) { t.printStackTrace(log); } }).start();
    long t0 = System.currentTimeMillis();
    while (GameModule.getGameModule() == null || GameModule.getGameModule().getPlayerWindow() == null || !GameModule.getGameModule().getPlayerWindow().isVisible()) { Thread.sleep(300); if (System.currentTimeMillis() - t0 > 120000) { log.println("TIMEOUT"); Runtime.getRuntime().halt(2); } }
    GameModule gm = GameModule.getGameModule(); CCNUEModule m = CCNUEModule.getInstance();
    SwingUtilities.invokeAndWait(() -> gm.getPlayerWindow().setBounds(0, 0, 1440, 875));
    Thread.sleep(3000);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible()) x.dispose(); });
    SwingUtilities.invokeAndWait(m::showStart); Thread.sleep(2500);
    ccnue.ui.ScenarioBrowser b = MainRoomCheck.browser(m);
    JComponent fit = (JComponent) MainRoomCheck.field(b, "preview");
    boolean shown = false;
    for (int dx = 60; dx < 400 && !shown; dx += 14) for (int y = 40; y < fit.getHeight() - 40 && !shown; y += 18) {
      final int x = fit.getWidth() - dx, yy = y;
      SwingUtilities.invokeAndWait(() -> fit.dispatchEvent(new MouseEvent(fit, MouseEvent.MOUSE_MOVED, System.currentTimeMillis(), 0, x, yy, 0, false)));
      Thread.sleep(40);
      if (ccnue.ui.Magnifier.key() != null) shown = true;
      else { Thread.sleep(600); shown = ccnue.ui.Magnifier.key() != null; }
      if (shown) {
        Thread.sleep(400);
        Point fs = fit.getLocationOnScreen(); int buttons = fs.x + fit.getWidth() - 34;
        int right = -1; for (Window w : Window.getWindows()) if (w.isVisible() && w != gm.getPlayerWindow() && w.getWidth() < 900) right = Math.max(right, w.getX() + w.getWidth());
        JLayeredPane lp = ((JFrame) gm.getPlayerWindow()).getLayeredPane();
        for (Component c : lp.getComponentsInLayer(JLayeredPane.POPUP_LAYER)) if (c.isVisible()) { Point q = c.getLocationOnScreen(); right = Math.max(right, q.x + c.getWidth()); }
        log.println("CHECK hover card at map x " + x + ": card right edge " + right + ", buttons start " + buttons + ", clear " + (right <= buttons));
      }
    }
    if (!shown) log.println("CHECK no hover card found");
    OnlineCheck.shot(out + "/hover.png");
    SwingUtilities.invokeAndWait(ccnue.ui.Magnifier::hide);
    // the credits, then Battle notes
    SwingUtilities.invokeLater(() -> ccue.ui.ScrollingCredits.show(gm.getPlayerWindow(), "Credits", "<h1>Credits</h1><p class=names>Someone</p>", "Close"));
    Thread.sleep(2500);
    SwingUtilities.invokeAndWait(() -> { for (Window x : Window.getWindows()) if (x instanceof JDialog && x.isVisible() && "Credits".equals(((JDialog) x).getTitle())) x.dispose(); });
    javax.swing.text.html.StyleSheet ss = new javax.swing.text.html.HTMLEditorKit().getStyleSheet();
    log.println("CHECK shared style sheet after the credits: h1 colour " + ss.getRule("h1").getAttribute(javax.swing.text.html.CSS.Attribute.COLOR) + ", body align " + ss.getRule("body").getAttribute(javax.swing.text.html.CSS.Attribute.TEXT_ALIGN));
    SwingUtilities.invokeAndWait(() -> ccnue.ui.BattleNotes.show(gm.getPlayerWindow(), (ccnue.engine.Game) MainRoomCheck.field(b, "previewGame")));
    Thread.sleep(2000);
    SwingUtilities.invokeAndWait(() -> { try { for (Window w : Window.getWindows()) if (w instanceof JFrame && w.isVisible() && w != gm.getPlayerWindow()) {
      java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(w.getWidth(), w.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
      w.paint(im.getGraphics()); javax.imageio.ImageIO.write(im, "png", new File(out + "/notes.png")); } } catch (Exception e) { e.printStackTrace(log); } });
    log.println("DONE"); Thread.sleep(500); Runtime.getRuntime().halt(0);
  }
}

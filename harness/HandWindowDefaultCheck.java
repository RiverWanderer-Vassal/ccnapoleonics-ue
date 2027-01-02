// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** The hand in its own window by default, sized just right (core v0.248.0; Mark, 2 Jan 2027), also for a player who
 *  docked before that default (core v0.261.2; the five-card game starts from an old saved docked choice): a game whose side to play
 *  holds five Command cards and one with six; the window opens by itself once the cards are dealt, the cards' room is
 *  core's size for that hand, the six-card room one card and a gap wider, the battlefield keeps no strip for the hand.
 *  Screenshots (the whole screen, window and all) to the folder given. Run under a window manager:
 *  xvfb-run -s "-screen 0 1440x900x24" bash -c 'openbox & sleep 1; java -cp "build/mod:$V/*:out" ccnue.ui.HandWindowDefaultCheck [outDir]' */
public final class HandWindowDefaultCheck {
  static int fails, checks;
  static void check(String what, boolean ok) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : null; if (out != null) new File(out).mkdirs();
    SwingUtilities.invokeAndWait(() -> Standalone.setArt(System.getProperty("ccnue.art", "art")));
    java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").clear();
    // the first game starts from a "docked" saved before the window became the default (Mark, 2 Jan 2027, 0.1.548: the
    // window never opened for him): core v0.261.2 sets it aside once; the second starts from nothing saved
    java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").putBoolean("hand.detached", false);
    Map<Integer, Scenario> bySize = new TreeMap<>();
    for (String t : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(t);
      try { Game g = new Game(sc, new Random(0)); g.start(); int n = g.handShown(g.active()); if ((n == 5 || n == 6) && !bySize.containsKey(n) && sc.code.matches("B00\\d|[A-Z]\\d{3}") && !GrandBattleCheckOff(g)) bySize.put(n, sc); } catch (Exception e) { }
      if (bySize.size() == 2) break;
    }
    check("scenarios with five and six cards found " + bySize.keySet(), bySize.size() == 2);
    int room5 = -1;
    for (Map.Entry<Integer, Scenario> e : bySize.entrySet()) {
      int n = e.getKey(); Scenario sc = e.getValue();
      Game g = new Game(sc, new Random(0)); g.start();
      Standalone[] s = { null }; JFrame[] f = { null };
      SwingUtilities.invokeAndWait(() -> { s[0] = new Standalone(g); s[0].panel = new GamePanel(s[0]); s[0].panel.tourStep = -1; s[0].panel.tourShown = true;
        f[0] = new JFrame("Napoleonics"); f[0].setContentPane(s[0].panel); f[0].setBounds(0, 0, 1440, 875); f[0].setVisible(true); s[0].panel.refresh(); });
      GamePanel p = s[0].panel;
      Thread.sleep(2500);
      SwingUtilities.invokeAndWait(() -> { p.refresh(); p.placeHands(); p.revalidate(); });
      Thread.sleep(1500);
      int[] room = { 0 };
      SwingUtilities.invokeAndWait(() -> {
        check(n + " cards: the window opened by itself" + (n == 5 ? " (from an old saved docked choice)" : ""), p.handWin.isOpen());
        check(n + " cards: no hand strip kept on the battlefield", !p.bandHand.isShowing() || p.bandHand.getHeight() == 0);
        GamePanel.HandBar b = p.handWin.bar;
        if (b == null) return;
        Dimension want = ccue.ui.HandStrip.windowSize(n, 0, GamePanel.HandBar.CW0, GamePanel.HandBar.CH0, p.handWin.core().screen());
        check(n + " cards: the cards' room " + b.getSize() + " = " + want, b.getWidth() == want.width && b.getHeight() == want.height);
        check(n + " cards: " + (b.strip == null ? "no strip" : b.strip.problems()), b.strip != null && b.strip.problems().isEmpty());
        room[0] = b.getWidth();
        System.out.println("  " + sc.code + " " + n + " cards: window " + p.handWin.win.getBounds() + ", cards " + b.strip.cw + "x" + b.strip.ch);
      });
      if (n == 5) {   // the hand layout choices (core v0.261.2): In its own window first, ticked while out; a docked layout docks
        SwingUtilities.invokeAndWait(() -> {
          ccue.ui.HandWin hw = p.handWin.core();
          check("In its own window ticked while the hand is out", hw.ticked(ccue.ui.HandWin.WINDOW, ViewOptions.handLayout(), ccue.ui.HandWin.DEFAULT_OUT));
          p.chooseHandLayout("ROWS");
        });
        Thread.sleep(600);
        SwingUtilities.invokeAndWait(() -> {
          ccue.ui.HandWin hw = p.handWin.core();
          check("Rows chosen: the hand docked", !p.handWin.isOpen() && !hw.out(ccue.ui.HandWin.DEFAULT_OUT) && hw.ticked("ROWS", ViewOptions.handLayout(), ccue.ui.HandWin.DEFAULT_OUT));
          check("a dock after the default is kept", !ccue.ui.HandWin.adoptDefault(p.handWin.prefs(), "hand") && !p.handWin.prefs().getBoolean("hand.detached", true));
          p.chooseHandLayout(ccue.ui.HandWin.WINDOW);
        });
        Thread.sleep(1200);
        SwingUtilities.invokeAndWait(() -> check("In its own window chosen: the window opens", p.handWin.isOpen() && p.handWin.core().ticked(ccue.ui.HandWin.WINDOW, ViewOptions.handLayout(), ccue.ui.HandWin.DEFAULT_OUT)));
        room5 = room[0];
      } else if (room5 > 0) check("six cards: one card and a gap wider (" + room5 + " to " + room[0] + ")", room[0] - room5 == ccue.ui.HandStrip.HAND_CH * GamePanel.HandBar.CW0 / GamePanel.HandBar.CH0 + ccue.ui.HandStrip.HAND_GX);
      if (out != null) { BufferedImage im = new Robot().createScreenCapture(new Rectangle(0, 0, 1440, 900)); javax.imageio.ImageIO.write(im, "png", new File(out, "ccn-hand-window-" + n + "-cards.png")); }
      SwingUtilities.invokeAndWait(() -> { p.handWin.close(); f[0].dispose(); });
      java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").clear();
    }
    System.out.println(checks + " checks");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
  static boolean GrandBattleCheckOff(Game g) { return !g.corpsSeats().isEmpty(); }
}

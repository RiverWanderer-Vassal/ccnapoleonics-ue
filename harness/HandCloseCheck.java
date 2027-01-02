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

/** Closing the hand window only closes it, the card-count icon and Escape bring it back (core v0.230.0 HandWin; Mark,
 *  1 Jan 2027, 11:12 and 11:17). xvfb-run java -cp "build/mod:$V/*" ccnue.ui.HandCloseCheck */
public final class HandCloseCheck {
  static int fails;
  static void check(String what, boolean ok) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; }
  static void ui(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }
  public static void main(String[] a) throws Exception {
    ui(() -> Standalone.setArt(System.getProperty("ccnue.art", "art")));
    java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").clear();
    java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").putBoolean("hand.detached", false); java.util.prefs.Preferences.userRoot().node("ccnue/cardWindows").putBoolean("hand.outDefault", true);   // begins docked (the window is the default since core v0.248.0)
    List<String> h = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/MD15-Paul-26113001.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) h.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MD15")) sc = Scenario.parse(t);
    Game g = Game.replay(sc, h.subList(0, 6));
    Standalone[] s = { null }; JFrame[] f = { null };
    ui(() -> { s[0] = new Standalone(g); s[0].panel = new GamePanel(s[0]); s[0].panel.tourStep = -1; s[0].panel.tourShown = true;
      f[0] = new JFrame(); f[0].setContentPane(s[0].panel); f[0].setBounds(0, 0, 1440, 875); f[0].setVisible(true); s[0].panel.refresh(); });
    Thread.sleep(500);
    GamePanel p = s[0].panel;
    check("docked to begin with", !p.handAway());
    ui(() -> p.handWin.open()); Thread.sleep(800);
    check("the hand window is open", p.handWin.isOpen() && p.handAway());
    ui(() -> p.handWin.win.dispatchEvent(new WindowEvent(p.handWin.win, WindowEvent.WINDOW_CLOSING))); Thread.sleep(500);
    check("its close box closes it", !p.handWin.isOpen());
    check("and does not dock the hand", p.handAway() && p.handWin.core.closedByPlayer());
    boolean needs = g.phase() == Game.Phase.CARD && s[0].canAct(g.active());
    if (!needs) { ui(() -> p.refresh()); Thread.sleep(800); check("a refresh does not reopen it", !p.handWin.isOpen() && p.handAway()); }
    else System.out.println("     (a card to play now: the refresh would reopen it once)");
    ui(() -> p.handWindowKey()); Thread.sleep(800);
    check("Escape opens it again", p.handWin.isOpen());
    ui(() -> p.handWindowKey()); Thread.sleep(500);
    check("Escape closes it, not docked", !p.handWin.isOpen() && p.handAway());
    ui(() -> p.handWin.open()); Thread.sleep(800);
    check("the hand icon opens it", p.handWin.isOpen());
    ui(() -> { p.handWin.win.dispatchEvent(new WindowEvent(p.handWin.win, WindowEvent.WINDOW_CLOSING)); }); Thread.sleep(500);
    ui(() -> p.refresh()); Thread.sleep(800);
    check("a card to play: " + (needs ? "it opens once" : "no card needed, stays closed"), p.handWin.isOpen() == needs);
    // closed by the player, then a prompt needs a card: core opens it again by itself, with its cards (#225: an error, no window)
    if (p.handWin.isOpen()) { ui(() -> p.handWin.win.dispatchEvent(new WindowEvent(p.handWin.win, WindowEvent.WINDOW_CLOSING))); Thread.sleep(500); }
    Throwable[] err = { null }; ui(() -> Thread.currentThread().setUncaughtExceptionHandler((t, e) -> err[0] = e));
    ui(() -> { p.handWin.core().cardNeeded(false); p.handWin.core().cardNeeded(true); }); Thread.sleep(800);
    check("a prompt that needs a card opens it again" + (err[0] == null ? "" : ": " + err[0]), err[0] == null && p.handWin.isOpen() && p.handWin.bar != null && p.handWin.bar.isShowing());
    ui(() -> f[0].dispose());
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.Combat;
import ccnue.engine.Game;
import java.awt.*;
import java.util.List;
import javax.swing.*;

/**
 * The dice tray in a window of its own (Mark, Rolica 53d6de [t12.4.207], issue 93: "There should be a dice tray display
 * accessible from a map button - a separate window that displays the current/last dice roll, as it would be display on
 * the map"), as v4's Dice Tray window. Opened and shut by the dice button among the battlefield's buttons (and, in
 * Classic Vassal, More tools for the battlefield). It shows the last roll, or each roll of the last step that rolled
 * several times (First Strike or a square, then the attack; battle back), drawn as the battlefield's tray draws them,
 * settled; it keeps them after the battlefield's tray has faded or been closed, until the next roll. Core
 * {@link ccue.ui.DiceTrayWindow} (v0.125.0) holds the window; this game draws the rolls.
 */
final class DiceTrayWindow {
  private final ccue.ui.DiceTrayWindow<Combat.Roll> w;
  DiceTrayWindow(GamePanel panel) {
    w = new ccue.ui.DiceTrayWindow<>(new ccue.ui.DiceTrayWindow.Host<Combat.Roll>() {
      @Override public Component owner() { return panel.c.game() == null ? null : panel; }
      @Override public Component board() { return panel.board(); }
      @Override public List<Combat.Roll> rolls() { Game g = panel.c.game(); return g == null ? null : g.rolls; }
      @Override public int chainFrom() {
        Game g = panel.c.game(); int n = g == null ? 0 : g.rolls.size(); BoardCanvas b = panel.board();
        return b.trayFrom >= 0 && b.trayFrom < n && n - b.trayFrom <= BoardCanvas.TRAY_CHAIN ? b.trayFrom : -1;
      }
      @Override public int slots(Combat.Roll r) { return BoardCanvas.slots(r); }
      @Override public double boxH(Combat.Roll r, double wd, int dw) { return BoardCanvas.boxH(r, dw) + panel.board().rollExtra(r, wd); }
      @Override public void paintRoll(Graphics2D g, Combat.Roll r, double x, double y, double wd, double h, int dw) { panel.board().paintRollBox(g, r, x, y, wd, h, dw, 0); }
      @Override public String title() { return I18n.t("ui.diceTray.title"); }
      @Override public String none() { return I18n.t("ui.diceTray.none"); }
      @Override public java.util.prefs.Preferences prefs() { return DiceTrayWindow.prefs(); }
    });
  }
  static java.util.prefs.Preferences prefs() { return java.util.prefs.Preferences.userRoot().node("ccnue/diceTrayWindow"); }
  boolean isOpen() { return w.isOpen(); }
  void toggle() { w.toggle(); }
  void close() { w.close(); }
  void open() { w.open(); }
  /** After each step: the newest rolls, if there are new ones (or the game changed, or an undo took them back). */
  void update() { w.update(); }
  List<Combat.Roll> shown() { return w.shown(); }
}

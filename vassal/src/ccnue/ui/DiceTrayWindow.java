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
 * settled; it keeps them after the battlefield's tray has faded or been closed, until the next roll.
 */
final class DiceTrayWindow {
  private final GamePanel panel;
  private JDialog win;
  private final Tray tray = new Tray();
  /** The rolls shown: from (inclusive) to (exclusive) in the game's rolls; the game they are from. */
  private int from = -1, to = -1; private Game of;
  DiceTrayWindow(GamePanel panel) { this.panel = panel; }
  static java.util.prefs.Preferences prefs() { return java.util.prefs.Preferences.userRoot().node("ccnue/diceTrayWindow"); }

  boolean isOpen() { return win != null && win.isVisible(); }
  void toggle() { if (isOpen()) close(); else open(); }
  void close() {
    if (win == null) return;
    Point p = win.getLocation(); prefs().putInt("x", p.x); prefs().putInt("y", p.y);
    win.setVisible(false); win.dispose(); win = null;
    panel.board().repaint();   // the map button shows it shut
  }
  void open() {
    if (panel.c.game() == null) return;
    Window owner = SwingUtilities.getWindowAncestor(panel);
    win = new JDialog(owner, I18n.t("ui.diceTray.title"), Dialog.ModalityType.MODELESS);
    win.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    win.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosing(java.awt.event.WindowEvent e) { close(); } });
    win.setFocusableWindowState(false);   // never takes the keys from the game
    win.setContentPane(tray);
    update();
    win.pack();
    int x = prefs().getInt("x", Integer.MIN_VALUE), y = prefs().getInt("y", Integer.MIN_VALUE);
    if (x == Integer.MIN_VALUE || !onAScreen(x, y)) { Point b = panel.board().getLocationOnScreen(); x = b.x + panel.board().getWidth() - win.getWidth() - 60; y = b.y + 20; }
    win.setLocation(x, y);
    win.setVisible(true);
    panel.board().repaint();
  }
  static boolean onAScreen(int x, int y) {
    for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) if (d.getDefaultConfiguration().getBounds().contains(x + 40, y + 10)) return true;
    return false;
  }
  /** After each step: the newest rolls, if there are new ones (or the game changed, or an undo took them back). */
  void update() {
    if (win == null) return;
    Game g = panel.c.game();
    if (g == null) { close(); return; }
    int n = g.rolls.size();
    BoardCanvas b = panel.board();
    int f = b.trayFrom >= 0 && b.trayFrom < n && n - b.trayFrom <= BoardCanvas.TRAY_CHAIN ? b.trayFrom : n - 1;
    if (g == of && f == from && n == to) return;
    of = g; from = f; to = n;
    Dimension was = tray.getPreferredSize();
    tray.revalidate();
    if (!tray.getPreferredSize().equals(was)) win.pack();
    tray.repaint();
  }
  List<Combat.Roll> shown() {
    Game g = panel.c.game();
    if (g == null || from < 0 || to > g.rolls.size() || from >= to) return java.util.Collections.emptyList();
    return g.rolls.subList(from, to);
  }

  /** The rolls, each in the battlefield tray's box, at its own size (one under the other). */
  final class Tray extends JComponent {
    static final int DW = 46, PAD = 8;
    double boxW() { int maxN = 1; for (Combat.Roll r : shown()) maxN = Math.max(maxN, BoardCanvas.slots(r)); return Math.max(380, maxN * (DW + 6) + 40); }
    double boxH(Combat.Roll r, double w) { return BoardCanvas.boxH(r, DW) + panel.board().rollExtra(r, w); }
    @Override public Dimension getPreferredSize() {
      List<Combat.Roll> l = shown(); double w = boxW();
      if (l.isEmpty()) return new Dimension((int) w + 2 * PAD, 90);
      double h = 0; for (Combat.Roll r : l) h += boxH(r, w) + 6;
      return new Dimension((int) Math.ceil(w) + 2 * PAD + 6, (int) Math.ceil(h) + 2 * PAD);
    }
    @Override protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
      g.setColor(new Color(0x2b2418)); g.fillRect(0, 0, getWidth(), getHeight());
      List<Combat.Roll> l = shown(); double w = boxW(), y = PAD;
      if (l.isEmpty()) {
        g.setColor(new Color(235, 228, 205)); g.setFont(new Font("SansSerif", Font.ITALIC, 13));
        TextFit.draw(g, I18n.t("ui.diceTray.none"), PAD + 6, 48, getWidth() - 2 * PAD - 12, -1);
      }
      try { for (Combat.Roll r : l) { double h = boxH(r, w); panel.board().paintRollBox(g, r, PAD, y, w, h, DW, 0); y += h + 6; } }
      catch (RuntimeException e) { /* a game changing under the paint: the next update draws it again */ }
      g.dispose();
    }
  }
}

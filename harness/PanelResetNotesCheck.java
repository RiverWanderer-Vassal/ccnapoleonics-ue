// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import java.awt.*;
import java.util.*;
import javax.swing.*;

/**
 * The commands panel's Reset and Battle notes (coordinator, 1 Jan 2027: as in Ancients, so all five games match; 12 Days
 * keeps its panel). Rolica, seeded, played by the engine's RandomPlayer to a movement phase with two moves made; the
 * panel's buttons pressed as a player would, at the 13" laptop size (1440 x 875).
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/PanelResetNotesCheck.java
 *   xvfb-run -a java -cp "build/mod:$V/*" ccnue.ui.PanelResetNotesCheck [picture.png]
 */
public final class PanelResetNotesCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(a.length > 0 ? a[0] : null); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static GamePanel panel(Game g) {
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh(); return s.panel;
  }
  /** Every word shows: one line within the button, or lines that each fit (the label wraps rather than cut). */
  static boolean whole(JButton b) {
    String t = b.getText(); Insets in = b.getInsets(); int room = b.getWidth() - in.left - in.right;
    if (!t.startsWith("<html>")) return b.getFontMetrics(b.getFont()).stringWidth(t) <= room;
    for (String l : t.replaceAll("</?(html|center)>", "").split("<br>")) if (b.getFontMetrics(b.getFont()).stringWidth(l) > room) return false;
    return b.getPreferredSize().height <= b.getHeight() + 2;
  }

  static void run(String picture) throws Exception {
    // 12 Days: the panel as it was (no Reset, no Battle notes)
    ViewOptions.panelResetNotes = false;
    Game g0 = new Game(Scenario.parse(Scenario.ROLICA), new Random(7)); g0.start(); GamePanel old = panel(g0);
    check(old.panelReset.getParent() == null && old.panelNotes.getParent() == null, "12 Days: no Reset or Battle notes in the commands panel");

    ViewOptions.panelResetNotes = true;
    Random r = new Random(7);
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(7)); g.start();
    GamePanel p = panel(g);
    Container grid = p.panelReset.getParent();
    check(grid != null && grid == p.panelNotes.getParent() && grid.getLayout() instanceof GridLayout && ((GridLayout) grid.getLayout()).getRows() == 3,
        "full build: Reset and Battle notes in the commands panel, three rows of two");
    check(!p.panelReset.isEnabled(), "Reset greyed with nothing done: " + p.panelReset.getToolTipText());
    Game x = p.c.game();
    for (int i = 0; i < 3000 && !(x.phase() == Game.Phase.MOVE && x.decision() != null && x.decision().kind == Kind.MOVE && x.decision().pieces.size() >= 3); i++) { RandomPlayer.step(x, r); x = p.c.game(); }
    int start = x.historySize();
    for (int i = 0; i < 50 && x.historySize() < start + 2 && x.phase() == Game.Phase.MOVE; i++) {
      Decision d = x.decision(); if (d == null || d.kind != Kind.MOVE) break;
      ccnue.engine.Action mv = null; for (int t = 0; t < 30; t++) { ccnue.engine.Action c = RandomPlayer.choose(x, r); if (c.type == ccnue.engine.Action.Type.MOVE) { mv = c; break; } }
      if (mv == null) break; x.apply(mv);
    }
    p.refresh();
    check(x.phase() == Game.Phase.MOVE && x.historySize() > start, "units moved (" + (x.historySize() - start) + " steps)");
    check(p.panelReset.isEnabled(), "Reset offered: " + String.valueOf(p.panelReset.getToolTipText()).replaceAll("<[^>]*>", ""));
    p.panelReset.doClick(); x = p.c.game();
    check(x.phase() == Game.Phase.MOVE && x.historySize() == start, "Reset: the movement phase from its start (" + x.historySize() + " vs " + start + ")");
    // the panel at the laptop size: every label whole
    p.validate(); p.doLayout(); Standalone.layout(p);
    { SecondaryLoop loop = Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop(); SwingUtilities.invokeLater(loop::exit); loop.enter(); }   // (the resize events, as the event thread runs them)
    for (JButton b : new JButton[] { p.panelReset, p.panelNotes, p.undo, p.redo })
      check(b.getWidth() > 0 && whole(b), "'" + (b.getText().isEmpty() ? b.getAccessibleContext().getAccessibleName() : b.getText()) + "' fits (" + b.getPreferredSize().width + " in " + b.getWidth() + ")");
    if (picture != null) {
      Rectangle r0 = SwingUtilities.convertRectangle(grid.getParent(), grid.getBounds(), p);
      java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(p.getWidth(), p.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
      Graphics2D g2 = im.createGraphics(); p.printAll(g2); g2.dispose();
      int x0 = Math.max(0, r0.x - 20), y0 = Math.max(0, r0.y - 140);
      javax.imageio.ImageIO.write(im.getSubimage(x0, y0, Math.min(im.getWidth() - x0, r0.width + 40), Math.min(im.getHeight() - y0, r0.height + 160)), "png", new java.io.File(picture));
    }
    // Battle notes: opens, and a second press closes it
    p.panelNotes.doClick();
    boolean open = false; for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JFrame && I18n.t("ui.panel.battleNotes").equals(((JFrame) w).getTitle())) open = true;
    check(open, "Battle notes opens this battle's notes");
    p.panelNotes.doClick();
    boolean still = false; for (Window w : Window.getWindows()) if (w.isVisible() && w instanceof JFrame && I18n.t("ui.panel.battleNotes").equals(((JFrame) w).getTitle())) still = true;
    check(!still, "a second press closes them");
  }
}

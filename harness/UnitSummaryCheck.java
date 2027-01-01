// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** Core Unit summary on hover (v0.224.0; Mark, 1 Jan 2027): the small label on rest (with "Hold Shift for details" until
 *  Shift has been used three times), nothing with the setting off, and the full details with Shift either way.
 *  xvfb-run java -Dccnue.art=<art> -cp "build/mod:$V/*:out" ccnue.ui.UnitSummaryCheck */
public final class UnitSummaryCheck {
  static int fails;
  static void check(String what, boolean ok) { System.out.println((ok ? "ok   " : "FAIL ") + what); if (!ok) fails++; }
  static String text(Component c) {
    StringBuilder b = new StringBuilder();
    if (c instanceof JLabel) b.append(((JLabel) c).getText()).append(' ');
    if (c instanceof Container) for (Component k : ((Container) c).getComponents()) b.append(text(k));
    return b.toString();
  }
  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> Standalone.setArt(System.getProperty("ccnue.art", "art")));
    ViewOptions.unitSummary = true; ViewOptions.setUnitSummary(true);
    List<String> h = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/MD15-Paul-26113001.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) h.add(l);
    Scenario sc = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MD15")) sc = Scenario.parse(t);
    Game g = Game.replay(sc, h.subList(0, 6));
    Standalone[] s = { null }; JFrame[] f = { null };
    SwingUtilities.invokeAndWait(() -> { s[0] = new Standalone(g); s[0].panel = new GamePanel(s[0]); s[0].panel.tourStep = -1; s[0].panel.tourShown = true;
      f[0] = new JFrame(); f[0].setContentPane(s[0].panel); f[0].setBounds(0, 0, 1440, 875); f[0].setVisible(true); s[0].panel.refresh(); });
    Thread.sleep(1500);
    BoardCanvas bc = s[0].panel.board();
    Board.Hex unit = null; for (Piece pc : g.pieces()) if (pc.hex != null && g.unitAt(pc.hex) != null && g.leaderAt(pc.hex) == null) { unit = pc.hex; break; }
    final Board.Hex u = unit;
    java.lang.reflect.Field sf = ccue.ui.UnitDetails.class.getDeclaredField("uses"); sf.setAccessible(true);
    java.lang.reflect.Field tf = ccue.ui.UnitDetails.class.getDeclaredField("testing"); tf.setAccessible(true); tf.set(null, true);
    sf.set(null, 0);
    Runnable hover = () -> { try { SwingUtilities.invokeAndWait(() -> { Magnifier.hide(); bc.hover = u; java.awt.geom.Point2D cc = bc.centre(u), at = bc.toScreen(cc.getX(), cc.getY()); bc.lastMouse = new Point((int) at.getX(), (int) at.getY()); bc.showHover(); }); Thread.sleep(300); } catch (Exception e) { throw new RuntimeException(e); } };
    java.lang.reflect.Field cf = Magnifier.class.getDeclaredField("shownContent"); cf.setAccessible(true);
    String hint = I18n.t("ui.unitDetails.hint");
    hover.run(); hover.run();   // the first card of a session can close at once here: the real pointer is not on the hex
    check("rest: the small label " + Magnifier.key(), String.valueOf(Magnifier.key()).startsWith("min"));
    check("rest: the label carries the Shift hint", text((Component) cf.get(null)).contains(hint));
    for (int i = 0; i < 3; i++) {
      java.lang.reflect.Method key = ccue.ui.UnitDetails.class.getDeclaredMethod("key", int.class, int.class, int.class); key.setAccessible(true);
      key.invoke(null, java.awt.event.KeyEvent.KEY_PRESSED, java.awt.event.KeyEvent.VK_SHIFT, java.awt.event.InputEvent.SHIFT_DOWN_MASK);
      hover.run();
      check("Shift " + (i + 1) + ": the full details " + Magnifier.key(), String.valueOf(Magnifier.key()).startsWith("shift"));
      key.invoke(null, java.awt.event.KeyEvent.KEY_RELEASED, java.awt.event.KeyEvent.VK_SHIFT, 0);
    }
    hover.run();
    check("after three uses of Shift: the label without the hint", String.valueOf(Magnifier.key()).startsWith("min") && !text((Component) cf.get(null)).contains(hint));
    SwingUtilities.invokeAndWait(() -> ViewOptions.setUnitSummary(false));
    hover.run();
    check("summary off: nothing on rest (" + Magnifier.key() + ")", Magnifier.key() == null);
    java.lang.reflect.Method key = ccue.ui.UnitDetails.class.getDeclaredMethod("key", int.class, int.class, int.class); key.setAccessible(true);
    key.invoke(null, java.awt.event.KeyEvent.KEY_PRESSED, java.awt.event.KeyEvent.VK_SHIFT, java.awt.event.InputEvent.SHIFT_DOWN_MASK);
    hover.run();
    check("summary off: Shift still gives the full details", String.valueOf(Magnifier.key()).startsWith("shift"));
    key.invoke(null, java.awt.event.KeyEvent.KEY_RELEASED, java.awt.event.KeyEvent.VK_SHIFT, 0);
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}

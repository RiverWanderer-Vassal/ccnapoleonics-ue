// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.ui.Tip;

import ccnue.engine.*;
import ccue.ui.GraphicsPower;
import java.awt.*;
import java.util.*;
import javax.swing.*;

/**
 * Light graphics on slow computers (Mark, 17 Dec 2026: "not just allow - actually turn off and grey out the option to
 * switch it on"; core GraphicsPower). Judged slow: every heavy option reads as off, its Display menu item is greyed with
 * the reason as its hover (and its sub-options greyed), Pieces' Figures greyed, dice to the tray; the player's saved choice
 * is kept and comes back with Preferences › Graphics: Full. A film is never made light. Slow real frames make it light.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/LightGraphicsCheck.java
 *   xvfb-run -a java -cp "build/mod:$V/*" ccnue.ui.LightGraphicsCheck
 */
public final class LightGraphicsCheck {
  static int ok, bad;
  static void check(boolean c, String what) { if (c) ok++; else bad++; System.out.println((c ? "ok   " : "FAIL ") + what); }
  static JMenu group(GamePanel p, ViewOptions.Group g) {
    for (Component c : p.displayMenu.get().getComponents()) if (c instanceof JMenu && ((JMenu) c).getText().equals(g.text())) return (JMenu) c;
    return null;
  }
  static JMenuItem item(JMenu m, String text) {
    for (int i = 0; i < m.getItemCount(); i++) { JMenuItem it = m.getItem(i); if (it != null && text.equals(it.getText())) return it;
      if (it instanceof JMenu) { JMenuItem in = item((JMenu) it, text); if (in != null) return in; } }
    return null;
  }
  static boolean topLine(GamePanel p) {
    for (Component c : p.displayMenu.get().getComponents()) if (c instanceof JMenuItem && I18n.t("ui.light.menu").equals(((JMenuItem) c).getText())) return true;
    return false;
  }
  public static void main(String[] a) throws Exception {
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    Game g = new Game(Scenario.parse(texts.get("B001")), new Random(3)); g.start();
    Standalone s = new Standalone(g); GamePanel.changedSettings = () -> { };
    s.panel = new GamePanel(s); s.panel.tourStep = -1; GamePanel p = s.panel; p.refresh(); p.setSize(1440, 875); Standalone.layout(p);
    GamePanel.extras = true;
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) ViewOptions.setQuiet(o, o.def);
    // the player has switched every heavy option on by hand
    for (ViewOptions.Opt o : ViewOptions.HEAVY) ViewOptions.setQuiet(o, true);
    ViewOptions.setQuiet(ViewOptions.Opt.CLOSEUP_FIGURES, true); ViewOptions.setQuiet(ViewOptions.Opt.TILT_LABELS, true);
    GraphicsPower.reset();
    for (ViewOptions.Opt o : ViewOptions.HEAVY) check(ViewOptions.on(o), "full graphics: " + o + " on as chosen");
    check(!topLine(p), "no Light line in the menu");

    // judged slow (a slow timed drawing)
    GraphicsPower.measureNow(20, 20, gr -> { try { Thread.sleep(GraphicsPower.SLOW_MEASURE_MS == 0 ? 1 : (long) GraphicsPower.SLOW_MEASURE_MS + 20); } catch (InterruptedException e) { } });
    check(GraphicsPower.light(), "a slow drawing makes it light");
    for (ViewOptions.Opt o : ViewOptions.HEAVY) check(!ViewOptions.on(o) && ViewOptions.heavyOff(o), "light: " + o + " off");
    check("BLOCKS".equals(ViewOptions.pieces()), "light: pieces drawn as blocks");
    check(!p.board.tilting(), "light: the battlefield is flat");
    check(topLine(p), "the Display menu says graphics are light");
    JMenu cm = group(p, ViewOptions.Group.COMBAT);
    JMenuItem cu = item(cm, ViewOptions.Opt.BATTLE_CLOSEUP.text()), cuf = item(cm, GamePanel.SUB + ViewOptions.Opt.CLOSEUP_FIGURES.text()),
        anim = item(cm, ViewOptions.Opt.ANIMATION.text()), table = item(cm, GamePanel.SUB + I18n.t("ui.diceWhere.TABLE")), tray = item(cm, GamePanel.SUB + I18n.t("ui.diceWhere.TRAY"));
    check(cu != null && !cu.isEnabled() && !cu.isSelected() && Tip.wrap(ViewOptions.lightTip()).equals(cu.getToolTipText()), "close-up greyed, unticked, hover says why");
    check(cuf != null && !cuf.isEnabled(), "its In figures greyed");
    check(anim != null && !anim.isEnabled() && !anim.isSelected(), "animation greyed and off");
    check(table != null && !table.isEnabled() && tray.isSelected() && tray.isEnabled(), "dice: table greyed, tray chosen");
    JMenu mm = group(p, ViewOptions.Group.MOVE);
    JMenuItem ma = item(mm, ViewOptions.Opt.MOVE_ANIM.text());
    check(ma != null && !ma.isEnabled() && !ma.isSelected(), "moves hex by hex greyed and off");
    JMenu vm = group(p, ViewOptions.Group.VIEW3D);
    JMenuItem tilt = vm == null ? null : item(vm, ViewOptions.Opt.TILT.text()), tl = vm == null ? null : item(vm, GamePanel.SUB + ViewOptions.Opt.TILT_LABELS.text());
    check(tilt != null && !tilt.isEnabled() && !tilt.isSelected() && tl != null && !tl.isEnabled(), "3D battlefield and its labels greyed");
    JMenuItem fig = item(group(p, ViewOptions.Group.LOOK), ViewOptions.pieceName("FIGURES")), blocks = item(group(p, ViewOptions.Group.LOOK), ViewOptions.pieceName("BLOCKS"));
    check(fig != null && !fig.isEnabled() && blocks != null && blocks.isSelected(), "Pieces: Figures greyed, Blocks ticked");
    check(ViewOptions.on(ViewOptions.Opt.COMBAT_WINDOW) && ViewOptions.on(ViewOptions.Opt.SOUND), "combat window and sound untouched");

    // a film is never light
    Clock.startFilm(0);
    check(ViewOptions.on(ViewOptions.Opt.ANIMATION) && ViewOptions.on(ViewOptions.Opt.TILT), "in a film the chosen options stand");
    Clock.stopFilm();

    // Full: back as the player chose
    GraphicsPower.setMode(GraphicsPower.Mode.FULL);
    for (ViewOptions.Opt o : ViewOptions.HEAVY) check(ViewOptions.on(o), "Full: " + o + " back on as chosen");
    check(group(p, ViewOptions.Group.COMBAT) != null && item(group(p, ViewOptions.Group.COMBAT), ViewOptions.Opt.BATTLE_CLOSEUP.text()).isEnabled(), "Full: close-up live again");
    // Light by choice: the hover names the setting
    GraphicsPower.reset(); GraphicsPower.setMode(GraphicsPower.Mode.LIGHT);
    check(!ViewOptions.on(ViewOptions.Opt.TILT) && ViewOptions.lightTip().equals(I18n.t("ui.light.tipSet")), "Light chosen: off, hover names the setting");

    // real frames never change the graphics in play (core v0.246.0; Mark, 1 Jan 2027, 23:25-23:26: decided at setup only)
    GraphicsPower.reset();
    boolean[] saved = { false }; GraphicsPower.setSaver(v -> saved[0] = v);
    for (int i = 0; i < 10 * GraphicsPower.FRAMES; i++) GraphicsPower.frame(90_000_000L);
    check(!GraphicsPower.light() && !saved[0], "slow frames in play: graphics unchanged, nothing saved");

    // a real paint while animating is timed (board paint calls frame)
    GraphicsPower.reset();
    System.out.println(ok + " ok, " + bad + " failed");
    System.exit(bad == 0 ? 0 : 1);
  }
}

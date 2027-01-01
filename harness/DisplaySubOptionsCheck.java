// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.swing.*;

/**
 * Display menu sub-options (Mark, 14 Dec 2026: "sub options aren't clearly marked as such"). Each sub-option sits
 * under its parent, indented with the branch mark, and is greyed while the parent is off; Dice counts, Sound effects
 * a choice of three; the hover is one tick, Unit summary on hover (core v0.224.0) (no contradictory pair of ticks); no menu ends in a divider.
 * Writes the Combat and dice menu as build/display-combat.png.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/DisplaySubOptionsCheck.java
 *   xvfb-run -a java -cp "build/mod:$V/*" ccnue.ui.DisplaySubOptionsCheck
 */
public final class DisplaySubOptionsCheck {
  static int ok, bad;
  static void check(boolean c, String what) { if (c) ok++; else bad++; System.out.println((c ? "ok   " : "FAIL ") + what); }
  static JMenu group(GamePanel p, ViewOptions.Group g) {
    for (Component c : p.displayMenu.get().getComponents()) if (c instanceof JMenu && ((JMenu) c).getText().equals(g.text())) return (JMenu) c;
    return null;
  }
  static JMenuItem item(JMenu m, String text) { for (int i = 0; i < m.getItemCount(); i++) { JMenuItem it = m.getItem(i); if (it != null && text.equals(it.getText())) return it; } return null; }
  static int index(JMenu m, JMenuItem it) { for (int i = 0; i < m.getItemCount(); i++) if (m.getItem(i) == it) return i; return -1; }
  static String sub(ViewOptions.Opt o) { return GamePanel.SUB + o.text(); }
  public static void main(String[] a) throws Exception {
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    Game g = new Game(Scenario.parse(texts.get("B001")), new Random(3)); g.start();
    Standalone s = new Standalone(g); GamePanel.changedSettings = () -> { };
    s.panel = new GamePanel(s); s.panel.tourStep = -1; GamePanel p = s.panel; p.refresh(); p.setSize(1440, 875); Standalone.layout(p);
    GamePanel.extras = true;
    ccue.ui.GraphicsPower.setMode(ccue.ui.GraphicsPower.Mode.FULL);   // a display without a graphics card reads as light,
    // which greys "onto the battlefield" (tools/tests.txt runs this under xvfb)
    ViewOptions.unitSummary = true;   // the full build (CCNUEModule: !alpha()); 12 Days keeps its three choices
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) ViewOptions.setQuiet(o, o.def);

    JMenu cm = group(p, ViewOptions.Group.COMBAT);
    check(cm != null, "Combat and dice menu");
    JMenuItem show = item(cm, ViewOptions.Opt.COMBAT_WINDOW.text()), table = item(cm, GamePanel.SUB + I18n.t("ui.diceWhere.TABLE")),
        tray = item(cm, GamePanel.SUB + I18n.t("ui.diceWhere.TRAY")), ring = item(cm, sub(ViewOptions.Opt.RING_DICE)),
        cu = item(cm, ViewOptions.Opt.BATTLE_CLOSEUP.text()), cuf = item(cm, sub(ViewOptions.Opt.CLOSEUP_FIGURES)),
        anim = item(cm, ViewOptions.Opt.ANIMATION.text());
    check(show != null && table != null && tray != null && ring != null && cu != null && cuf != null && anim != null, "every combat item found, sub-options marked");
    check(index(cm, table) == index(cm, show) + 1 && index(cm, tray) == index(cm, show) + 2 && index(cm, ring) == index(cm, show) + 3, "where the dice go and the rings directly under Show the dice");
    check(index(cm, cuf) == index(cm, cu) + 1, "In figures directly under Battle close-up");
    check(table.isSelected() && !tray.isSelected() && table.isEnabled() && ring.isEnabled() && cuf.isEnabled() == ViewOptions.on(ViewOptions.Opt.BATTLE_CLOSEUP),
        "defaults: dice thrown onto the battlefield, sub-options live (In figures with Battle close-up, off by default)");
    ViewOptions.setQuiet(ViewOptions.Opt.COMBAT_WINDOW, false); ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, false);
    cm = group(p, ViewOptions.Group.COMBAT);
    check(!item(cm, GamePanel.SUB + I18n.t("ui.diceWhere.TABLE")).isEnabled() && !item(cm, sub(ViewOptions.Opt.RING_DICE)).isEnabled(), "dice hidden: where and rings greyed");
    check(!item(cm, sub(ViewOptions.Opt.CLOSEUP_FIGURES)).isEnabled(), "close-up off: In figures greyed");
    ViewOptions.setQuiet(ViewOptions.Opt.COMBAT_WINDOW, true); ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, true);

    // Dice counts: one of three
    cm = group(p, ViewOptions.Group.COMBAT);
    JMenuItem shown = item(cm, GamePanel.SUB + I18n.t("ui.diceCounts.SHOWN")), hidden = item(cm, GamePanel.SUB + I18n.t("ui.diceCounts.HIDDEN")), pace = item(cm, GamePanel.SUB + I18n.t("ui.diceCounts.PACE"));
    check(item(cm, ViewOptions.Opt.DICE_PREVIEW.text()) == null && item(cm, ViewOptions.Opt.TABLE_PACE.text()) == null, "no separate counts and pace ticks");
    check(shown != null && shown.isSelected() && !hidden.isSelected() && !pace.isSelected(), "Dice counts: shown by default");
    pace.doClick();
    check(ViewOptions.on(ViewOptions.Opt.TABLE_PACE) && !ViewOptions.on(ViewOptions.Opt.DICE_PREVIEW) && GamePanel.noCounts(), "board game's pace: pace on, counts off");
    cm = group(p, ViewOptions.Group.COMBAT); item(cm, GamePanel.SUB + I18n.t("ui.diceCounts.HIDDEN")).doClick();
    check(!ViewOptions.on(ViewOptions.Opt.TABLE_PACE) && !ViewOptions.on(ViewOptions.Opt.DICE_PREVIEW), "not shown: both off");
    cm = group(p, ViewOptions.Group.COMBAT); check(item(cm, GamePanel.SUB + I18n.t("ui.diceCounts.HIDDEN")).isSelected(), "menu reopened: Not shown chosen");
    item(cm, GamePanel.SUB + I18n.t("ui.diceCounts.SHOWN")).doClick();
    check(!ViewOptions.on(ViewOptions.Opt.TABLE_PACE) && ViewOptions.on(ViewOptions.Opt.DICE_PREVIEW) && !GamePanel.noCounts(), "shown: counts on, pace off");
    ViewOptions.setQuiet(ViewOptions.Opt.TABLE_PACE, true); ViewOptions.setQuiet(ViewOptions.Opt.DICE_PREVIEW, true);
    cm = group(p, ViewOptions.Group.COMBAT); check(item(cm, GamePanel.SUB + I18n.t("ui.diceCounts.PACE")).isSelected() && !item(cm, GamePanel.SUB + I18n.t("ui.diceCounts.SHOWN")).isSelected(), "old contradictory pair (both ticked) reads as the board game's pace");
    ViewOptions.setQuiet(ViewOptions.Opt.TABLE_PACE, false);

    // Sound and Hover: one of three each
    JMenu sm = group(p, ViewOptions.Group.SOUND);
    JMenuItem on = item(sm, GamePanel.SUB + I18n.t("ui.sound.ON")), key = item(sm, GamePanel.SUB + I18n.t("ui.sound.KEY")), off = item(sm, GamePanel.SUB + I18n.t("ui.sound.OFF"));
    check(on != null && key != null && off != null && on.isSelected() && !(item(sm, ViewOptions.Opt.SOUND.text()) instanceof JCheckBoxMenuItem), "Sound effects: On / Key moments only / Off, On chosen");
    key.doClick(); check(ViewOptions.on(ViewOptions.Opt.SOUND) && ViewOptions.on(ViewOptions.Opt.SOUND_KEY_ONLY), "key moments");
    group(p, ViewOptions.Group.SOUND); off = item(group(p, ViewOptions.Group.SOUND), GamePanel.SUB + I18n.t("ui.sound.OFF")); off.doClick();
    check(!ViewOptions.on(ViewOptions.Opt.SOUND) && !ViewOptions.on(ViewOptions.Opt.SOUND_KEY_ONLY), "sound off");
    item(group(p, ViewOptions.Group.SOUND), GamePanel.SUB + I18n.t("ui.sound.ON")).doClick();
    // Unit summary on hover: one tick, on by default; Shift always gives the full details (core v0.224.0, Mark 1 Jan 2027)
    JMenu hm = group(p, ViewOptions.Group.HOVER);
    JMenuItem sum = item(hm, I18n.t("ui.unitDetails.summary"));
    check(sum instanceof JCheckBoxMenuItem && sum.isSelected() && item(hm, GamePanel.SUB + I18n.t("ui.unitDetails.SHIFT")) == null
        && item(hm, ViewOptions.Opt.HOVER_MINIMAL.text()) == null, "Hover: one tick, Unit summary on hover, on by default");
    sum.doClick(); check(!ccue.ui.UnitDetails.summary(), "summary off");
    item(group(p, ViewOptions.Group.HOVER), I18n.t("ui.unitDetails.summary")).doClick(); check(ccue.ui.UnitDetails.summary(), "summary on again");

    // 3D labels and banner strengths under their parents
    ViewOptions.setQuiet(ViewOptions.Opt.TILT, false); ViewOptions.setQuiet(ViewOptions.Opt.EDGE_BANNERS, false);
    JMenu vm = group(p, ViewOptions.Group.VIEW3D), lm = group(p, ViewOptions.Group.LOOK);
    JMenuItem tl = vm == null ? null : item(vm, sub(ViewOptions.Opt.TILT_LABELS)), bs = item(lm, sub(ViewOptions.Opt.EDGE_BANNER_STRENGTH));
    check(tl != null && !tl.isEnabled(), "3D labels marked and greyed with the 3D view off");
    check(bs != null && !bs.isEnabled() && index(lm, bs) == index(lm, item(lm, ViewOptions.Opt.EDGE_BANNERS.text())) + 1, "banner strengths marked, under the edge banners, greyed with them off");
    ViewOptions.setQuiet(ViewOptions.Opt.TILT, ViewOptions.Opt.TILT.def); ViewOptions.setQuiet(ViewOptions.Opt.EDGE_BANNERS, true);

    boolean trailing = false;
    for (Component c : p.displayMenu.get().getComponents()) if (c instanceof JMenu) { JMenu m = (JMenu) c; int n = m.getMenuComponentCount();
      if (n > 0 && (m.getMenuComponent(n - 1) instanceof JSeparator || m.getMenuComponent(0) instanceof JSeparator)) trailing = true; }
    check(!trailing, "no menu starts or ends with a divider");

    // a picture of Combat and dice for the notes
    cm = group(p, ViewOptions.Group.COMBAT); JPopupMenu pm = cm.getPopupMenu(); pm.pack(); Dimension d = pm.getPreferredSize(); pm.setSize(d);
    layoutAll(pm);
    BufferedImage img = new BufferedImage(d.width, d.height, BufferedImage.TYPE_INT_RGB); Graphics2D g2 = img.createGraphics();
    g2.setColor(Color.WHITE); g2.fillRect(0, 0, d.width, d.height); pm.printAll(g2); g2.dispose();
    javax.imageio.ImageIO.write(img, "png", new java.io.File("build/display-combat.png"));
    System.out.println(ok + " ok, " + bad + " failed");
    System.out.println(bad == 0 ? "ALL OK" : "FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }
  static void layoutAll(Container c) { c.doLayout(); for (Component k : c.getComponents()) if (k instanceof Container) layoutAll((Container) k); }
}

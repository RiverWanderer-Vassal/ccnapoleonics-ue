// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.*;
import java.awt.*;
import java.util.*;
import javax.swing.*;

/**
 * The target's "?" die explained (Mark, 6 Dec 2026: v4 style, "Dice counts on combat targets" ticked and "At the board
 * game's pace" unticked, yet the die read "?"). In the v4 and v5 styles (GamePanel.extras off) Display › Combat and dice
 * has no board-game-pace tick (it did nothing there) and offers Active dice hints in its place while the v4 ribbon is in
 * use; ticking it shows the count. The hover card on a target with a "?" die says why and how to show it. In the new look
 * the pace tick is there as before.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/DiceCountMenuCheck.java
 *   xvfb-run -a java -cp "build/mod:$V/*" ccnue.ui.DiceCountMenuCheck
 */
public final class DiceCountMenuCheck {
  static int ok, bad;
  static void check(boolean c, String what) { if (c) ok++; else bad++; System.out.println((c ? "ok   " : "FAIL ") + what); }
  static JMenu combat(GamePanel p) {
    JPopupMenu m = p.displayMenu.get(); String name = ViewOptions.Group.COMBAT.text();
    for (Component c : m.getComponents()) if (c instanceof JMenu && ((JMenu) c).getText().equals(name)) return (JMenu) c;
    return null;
  }
  static JMenuItem item(JMenu m, String text) { for (int i = 0; i < m.getItemCount(); i++) { JMenuItem it = m.getItem(i); if (it != null && text.equals(it.getText())) return it; } return null; }
  public static void main(String[] a) throws Exception {
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    Game g = new Game(Scenario.parse(texts.get("B001")), new Random(3)); g.start();
    HeuristicBot bot = new HeuristicBot(); Random r = new Random(3);
    Piece att = null; Hex tgt = null;
    for (int guard = 0; guard < 4000 && g.phase() != Game.Phase.OVER; guard++) {
      Decision d = g.decision();
      if (d != null && d.kind == Decision.Kind.COMBAT) {
        for (Piece p : g.pieces()) if (!p.gone && p.hex != null && p.side == d.side && !Combat.targets(g, p).isEmpty()) { att = p; tgt = Combat.targets(g, p).get(0); break; }
        if (att != null) break;
      }
      g.apply(bot.choose(g, r));
    }
    check(att != null, "a combat with a target found");
    Standalone s = new Standalone(g); GamePanel.changedSettings = () -> { };
    s.panel = new GamePanel(s); s.panel.tourStep = -1; GamePanel p = s.panel; p.refresh(); p.setSize(1440, 875); Standalone.layout(p);
    BoardCanvas b = p.board(); b.selected = att.id;
    String pace = ViewOptions.Opt.TABLE_PACE.text(), hints = I18n.t("ui.v5prefs.activeDice");
    String v4note = I18n.t("ui.board.hover.countHiddenV4"), tableNote = I18n.t("ui.board.hover.countHiddenTable");
    ViewOptions.setQuiet(ViewOptions.Opt.DICE_PREVIEW, true);

    // the v4 style with its ribbon, no hints: the count hidden, the menu offers the hints, not the pace
    GamePanel.extras = false; GamePanel.moderated = false; GamePanel.activeDice = false; GamePanel.activeDiceSaver = null;
    check(GamePanel.noCounts(), "v4 ribbon: no counts");
    check(BoardCanvas.lbl(4).equals("?"), "v4 ribbon: target die reads ?");
    JMenu cm = combat(p);
    check(cm != null && item(cm, pace) == null, "v4 style: no board-game-pace tick in Display › Combat and dice");
    JMenuItem ad = cm == null ? null : item(cm, hints);
    check(ad != null && !ad.isSelected(), "v4 style: Active dice hints offered, unticked");
    String h = b.hoverHtml(tgt);
    check(h.contains(v4note), "v4 style: the target's hover says why the count is hidden");
    if (ad != null) ad.doClick();
    check(GamePanel.activeDice && !GamePanel.noCounts() && BoardCanvas.lbl(4).equals("4"), "ticking Active dice hints shows the count");
    check(!b.hoverHtml(tgt).contains(v4note), "with the hints on, no note on the hover");
    cm = combat(p); check(item(cm, hints) != null && item(cm, hints).isSelected(), "menu reopened: Active dice hints ticked");

    // the v5 dice (Moderated Roll): counts shown, nothing to add
    GamePanel.activeDice = false; GamePanel.moderated = true;
    cm = combat(p);
    check(!GamePanel.noCounts() && item(cm, hints) == null && item(cm, pace) == null, "v5 Roll button: counts shown, neither item");

    // the new look: the pace tick as before, no hints item
    GamePanel.extras = true; GamePanel.moderated = false;
    cm = combat(p);
    String paceRadio = GamePanel.SUB + I18n.t("ui.diceCounts.PACE");   // (from 0.1.383 one of the three Dice counts choices)
    check(item(cm, paceRadio) != null && item(cm, pace) == null && item(cm, hints) == null, "new look: board-game-pace choice under Dice counts, no hints item");
    ViewOptions.setQuiet(ViewOptions.Opt.TABLE_PACE, true);
    check(GamePanel.noCounts() && b.hoverHtml(tgt).contains(tableNote), "new look at the board game's pace: hover explains the ?");
    ViewOptions.setQuiet(ViewOptions.Opt.TABLE_PACE, false);
    check(!GamePanel.noCounts() && !b.hoverHtml(tgt).contains(tableNote), "new look, pace off: counts, no note");
    System.out.println(ok + " ok, " + bad + " failed");
    System.out.println(bad == 0 ? "ALL OK" : "FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Msg;
import ccue.ui.DiceRecord.Row;
import ccue.ui.DiceRecord.Status;
import ccnue.engine.Game;
import java.util.*;
import java.util.List;
import javax.swing.SwingUtilities;

/**
 * The Dice record (Mark, 20 Nov 2026: "players will need an actual reference to what the roll was for ... how does that
 * map (easily and visibly) to the game / battle log?"), in core since v0.30.0 ({@code ccue.ui.DiceRecord}). What stays
 * here is CCN's reading of its rows: every history step that rolled or drew, with its battle log lines, side, index and
 * how it was secured.
 */
final class DiceRecord {
  private DiceRecord() { }
  static final String KEY = "ccn.diceRecord";

  /** The rows of a game, in the order played: every action that rolled or drew, and the numbers undone actions used. */
  static List<Row> rows(Game g) {
    List<Row> out = new ArrayList<>();
    List<Msg> lm = g.logMsgs();
    Map<Integer, List<Integer>> lines = new HashMap<>();
    for (int i = 0; i < lm.size(); i++) if (!lm.get(i).key.equals("log.turn")) lines.computeIfAbsent(g.logStep(i), k -> new ArrayList<>()).add(i);
    for (int step = 0; step < g.historySize(); step++) {
      char how = g.randomAt(step);
      if (how == ' ') continue;
      List<Integer> ls = lines.getOrDefault(step, Collections.emptyList());
      int line = ls.isEmpty() ? -1 : ls.get(0);   // its first line, where the battle log shows the roll's number
      StringBuilder what = new StringBuilder();
      for (int j : ls) if (g.logMark(j) != ' ' || GamePanel.hasDice(lm.get(j))) { if (what.length() > 0) what.append("  ·  "); what.append(plain(g, lm.get(j))); }
      if (what.length() == 0) for (int j : ls) { if (what.length() > 0) what.append("  ·  "); what.append(plain(g, lm.get(j))); }
      if (what.length() == 0) {   // no line of its own: a card drawn face down (the hand's owner alone sees it); shown at the line before it
        what.append(I18n.t("ui.dice.hiddenDraw"));
        for (int i = 0; i < lm.size() && g.logStep(i) <= step; i++) if (g.logStep(i) >= 0) line = i;
      }
      int n = how == 'S' ? g.serviceNAt(step) : 0;
      ccue.engine.Side s = g.stepActor(step);
      out.add(new Row(n, n, line, how == 'S' ? Status.SERVICE : how == 'L' ? Status.LOCAL : Status.BOTH, s == null ? "" : I18n.side(g, s), g.stepIndex(step) == null ? "" : g.stepIndex(step), what.toString()));
    }
    return ccue.ui.DiceRecord.withGaps(out, I18n::t);
  }
  static String plain(Game g, Msg m) {
    ccnue.engine.Text.PLAIN.set(Boolean.TRUE);
    try { return I18n.r(g, m).replaceAll("[\u0001-\u0004]", ""); } finally { ccnue.engine.Text.PLAIN.set(Boolean.FALSE); }
  }
  static String status(Row r) { return ccue.ui.DiceRecord.status(r, I18n::t); }

  /** Open the record (or bring the open one to the front). */
  static void open(GamePanel p) {
    Game g = p.c.game(); if (g == null) return;
    Runnable svc = g.diceGame() == null ? null : () -> { Game gg = p.c.game(); if (gg != null && gg.diceGame() != null) p.c.openDiceAudit(gg.diceGame()); };
    ccue.ui.DiceRecord.open(SwingUtilities.getWindowAncestor(p), KEY, I18n::t, () -> { Game gg = p.c.game(); return gg == null ? new ArrayList<>() : rows(gg); }, p::showLogLine, svc);
  }

  /** The open record follows the game: new rolls added, undone ones gone. */
  static void refresh(GamePanel p) {
    if (ccue.ui.OneWindow.get(KEY) == null) return;
    Game g = p.c.game(); if (g == null) return;
    ccue.ui.DiceRecord.refresh(KEY, () -> rows(g));
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.Decision;
import ccnue.engine.Game;
import java.awt.*;
import java.awt.geom.Rectangle2D;
import java.util.*;
import java.util.List;
import javax.swing.JTextPane;
import javax.swing.text.*;

/**
 * What happened since your last action, in the log (#183; Mark, 10 Nov 2026, after the Bussaco militia that seemed to
 * have room to retreat).
 * <ul>
 * <li>The lines written since the viewer's last action, by the other side's actions, sit on a soft band; after his next
 *     action the band is fainter, after the one after it gone ("the band fades away over the next action or two").</li>
 * <li>The significant lines (cards played, Victory Banners, objectives, retreats that cost blocks, Leader casualties,
 *     units lost) are bold, for good.</li>
 * </ul>
 * The viewer is the side this screen plays; in solo and hot-seat play the side deciding now; observers and a log stepped
 * through get no band. Which action wrote each line is the game's own record ({@link Game#logStep}, {@link Game#stepActor}),
 * so a game opened from a save shows the same bands.
 */
final class LogBands {
  /** Lines in bold for good: they change the game's course. */
  static final Set<String> SIGNIFICANT = new HashSet<>(Arrays.asList(
      "log.plays", "log.epicPlaysIn", "log.epicPlaysCic", "log.epicPlaysAsIn", "log.epicPlaysAsCic", "log.rackTakes", "log.epicSection", "log.counterBecomes", "log.playsFirstStrike", "log.gbOwnPlays", "log.gbReplaces", "log.mcgSubPlays",
      "log.tacPlayed", "log.tacPlayedAlone", "log.tacDefault", "log.guerrillaPlayed", "log.vive.played",
      "log.gainsBanner", "log.holdsObjective", "log.losesObjective", "log.winsWith", "log.elimWin", "log.scoutBanner",
      "log.cannotRetreat", "log.cannotRetreatWhy", "log.cannotRetreatHexes", "log.squareNoRetreat", "log.squareNoRetreatLoses", "log.garrisonLost",
      "log.leaderHit", "log.leaderOff", "log.cossackNoBanner", "log.swissDesert",
      "log.garde.recule", "log.garde.lost", "log.garde.lastLost", "log.lastReserve", "log.it.emperor", "log.it.cardLost"));
  static boolean significant(String key) { return SIGNIFICANT.contains(key); }

  static final Color NEW = new Color(255, 214, 110, 120), OLDER = new Color(255, 214, 110, 52);
  final JTextPane pane;
  final List<Object> tags = new ArrayList<>();
  LogBands(JTextPane pane) { this.pane = pane; }

  /** The side whose "last action" the bands count from (null: none). */
  static Side viewer(Controller c, Game g) {
    if (g == null || c.isObserver() || c.replayingLog()) return null;
    boolean top = c.canAct(Side.TOP), bottom = c.canAct(Side.BOTTOM);
    if (top != bottom) return top ? Side.TOP : Side.BOTTOM;
    if (!top) return null;
    Decision d = g.decision();
    return d != null && d.side != null ? d.side : g.active();
  }

  /** The bands again, for the lines as laid out in the pane ({offset, message index} spans; -1 for struck lines). */
  void apply(Game g, Side viewer, List<int[]> spans) {
    Highlighter hl = pane.getHighlighter();
    for (Object t : tags) hl.removeHighlight(t);
    tags.clear();
    if (g == null || viewer == null) return;
    int t1 = -1, t2 = -1;   // the viewer's last two actions (history steps)
    for (int s = g.historySize() - 1; s >= 0 && t2 < 0; s--) if (g.stepActor(s) == viewer) { if (t1 < 0) t1 = s; else t2 = s; }
    if (t1 < 0) return;   // he has not acted yet: everything would be new
    int len = pane.getDocument().getLength();
    int runStart = -1, runEnd = -1; Color runCol = null;
    for (int j = 0; j <= spans.size(); j++) {
      Color col = null; int start = len, end = len;
      if (j < spans.size()) {
        int[] sp = spans.get(j); start = sp[0]; end = j + 1 < spans.size() ? spans.get(j + 1)[0] : len;
        if (sp[1] >= 0) {
          int step = g.logStep(sp[1]);
          if (step > t1) col = NEW; else if (step > t2 && step < t1 && g.stepActor(step) != viewer) col = OLDER;
        }
      }
      if (col != runCol || (col != null && start != runEnd)) {
        if (runCol != null) add(hl, runStart, runEnd, runCol);
        runCol = col; runStart = start;
      }
      runEnd = end;
    }
  }
  void add(Highlighter hl, int a, int b, Color col) {
    try { tags.add(hl.addHighlight(a, Math.max(a, b - 1), new Band(col))); } catch (BadLocationException ignored) { }
  }

  /** A band the width of the pane behind a run of lines. */
  static final class Band implements Highlighter.HighlightPainter {
    final Color col; Band(Color col) { this.col = col; }
    @Override public void paint(Graphics g0, int p0, int p1, Shape bounds, JTextComponent c) {
      try {
        Rectangle2D r0 = c.modelToView2D(p0), r1 = c.modelToView2D(p1);
        if (r0 == null || r1 == null) return;
        Graphics2D g = (Graphics2D) g0.create();
        g.setColor(col);
        int y0 = (int) r0.getY(), y1 = (int) (r1.getY() + r1.getHeight());
        g.fillRect(0, y0, c.getWidth(), y1 - y0);
        g.setColor(col.darker()); g.fillRect(0, y0, 3, y1 - y0);   // a mark at the edge, readable on any background
        g.dispose();
      } catch (BadLocationException ignored) { }
    }
  }
}

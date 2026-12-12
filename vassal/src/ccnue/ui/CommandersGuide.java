// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;

import ccnue.engine.*;
import ccnue.engine.Types.*;
import java.awt.*;
import javax.swing.*;

/**
 * The Commander's Guide for team games (EPIC with 4, 6 or 8 players; Grand Battles with 6 or 8): who sits where, and
 * the limits on what the Commander in Chief may say to his commanders. The C&C: Napoleonics rules set none of their own;
 * Mark (4 Nov 2026) applies the C&C: Ancients rule (Epic Ancients II, section 3, "Overall Commander and Field General
 * Communication", with its optional historical command) to every UE team game. Shown like the Battle Notes: from More…,
 * from the Battle Notes, and once by itself when a team game starts. The module enforces the seats; the talking is on
 * the players' honour.
 */
public final class CommandersGuide {
  private CommandersGuide() {}
  private static JFrame frame;

  public static boolean applies(Game g) { return g != null && g.players() > 2; }
  public static boolean historical(Game g) { return g != null && g.option(Game.HISTORICAL_COMMAND); }

  /** The guide as seen from a seat (side null: no seat of one's own, e.g. solo or observer). */
  public static String html(Game g, Side side, String seat) {
    int n = g.tablePlayers();
    StringBuilder sb = new StringBuilder("<html><body style='font-family:serif; margin:10px; background:#f6f0dc'>");
    sb.append("<h2 style='margin:0'>").append(I18n.t("guide.title")).append("</h2>");
    sb.append("<i>").append(I18n.t("guide.subtitle", n)).append("</i>");
    if (side != null && seat != null) sb.append("<p style='background:#e8dcb4; padding:4px'><b>").append(I18n.t("guide.you", BattleNotes.esc(ScenarioBrowser.army(g.scenario, side)), I18n.t("seat." + seat))).append("</b></p>");
    // who sits where
    sb.append("<h3>").append(I18n.t("guide.table")).append("</h3><ul>");
    boolean boards = g.twoBoardsFour(), grand = g.grandBattle();
    sb.append("<li><b>").append(I18n.t("seat.CIC")).append("</b> — ").append(I18n.t(boards ? "guide.cicJobBoard" : "guide.cicJob"));
    if (n == 6 && !grand) sb.append(" ").append(I18n.t("guide.cicAlso", I18n.t("guide.sec." + g.cicSection().name())));
    if (g.gbCicSeat() != null) sb.append(" ").append(I18n.t("guide.cicAlsoCorps", I18n.t("seat." + g.gbCicSeat())));
    sb.append("</li>");
    for (String s : g.visitSeats())
      sb.append("<li><b>").append(I18n.t("seat." + s)).append("</b> — ")
        .append(I18n.t(boards ? "guide.subJobBoard" : grand ? "guide.corpsJob" : "SUB".equals(s) ? "guide.subJob" : "guide.secJob")).append("</li>");
    sb.append("</ul><p><font size=2>").append(I18n.t("guide.experienced")).append("</font></p>");
    // what may be said
    boolean hist = historical(g);
    sb.append("<h3>").append(I18n.t(hist ? "guide.histTitle" : "guide.talkTitle")).append("</h3>");
    list(sb, hist ? "guide.hist." : "guide.talk.", 6);
    sb.append("<h3>").append(I18n.t("guide.fgTitle")).append("</h3>");
    list(sb, hist ? "guide.fgHist." : "guide.fg.", 3);
    if (!hist) sb.append("<p><font size=2><i>").append(I18n.t("guide.optional")).append("</i></font></p>");
    sb.append("<h3>").append(I18n.t("guide.vassalTitle")).append("</h3>");
    list(sb, hist ? "guide.vassalHist." : "guide.vassal.", 4);
    sb.append("<h3>").append(I18n.t("guide.moduleTitle")).append("</h3>");
    list(sb, "guide.module.", 5);
    sb.append("<p><font size=2>").append(I18n.t("guide.source")).append("</font></p>");
    return sb.append("</body></html>").toString();
  }
  private static void list(StringBuilder sb, String prefix, int count) {
    sb.append("<ul>");
    for (int i = 1; i <= count; i++) if (I18n.has(prefix + i)) sb.append("<li>").append(I18n.t(prefix + i)).append("</li>");
    sb.append("</ul>");
  }

  public static void show(Component near, Controller c) {
    Game g = c.game(); if (!applies(g)) return;
    Side side = c.canAct(Side.TOP) && c.canAct(Side.BOTTOM) ? null : c.playerSide();
    String seat = side == null ? null : c.mySeatName();
    if (frame != null) frame.dispose();
    frame = new JFrame(I18n.t("guide.title"));
    JEditorPane ep = new JEditorPane("text/html", html(g, side, seat)); ep.setEditable(false); ep.setCaretPosition(0);
    JScrollPane sp = new JScrollPane(ep); sp.getVerticalScrollBar().setUnitIncrement(20);
    frame.add(sp); frame.setSize(640, Math.min(760, Toolkit.getDefaultToolkit().getScreenSize().height - 80)); frame.setLocationRelativeTo(near);
    frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE); frame.setVisible(true);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;

import ccnue.engine.*;
import ccnue.engine.Types.*;
import java.awt.*;
import javax.swing.*;

/** The scenario's Battle Notes: armies, commanders, cards, who moves first, victory, special rules, national rules, history. */
public final class BattleNotes {
  private BattleNotes() {}
  private static JFrame frame; private static Object shownFor;
  /** Closes the window, if open (a game closed: GameWindows). */
  static void close() { if (frame != null) { frame.dispose(); frame = null; } }

  public static String html(Game g) {
    Scenario sc = g.scenario; Text t = I18n.text();
    StringBuilder sb = new StringBuilder("<html><body style='font-family:serif; margin:10px; background:#f6f0dc'>");
    sb.append("<h2 style='margin:0'>").append(esc(t.scenarioPart(sc, "name"))).append("</h2>");
    if (!sc.date.isEmpty()) sb.append("<i>").append(esc(t.scenarioPart(sc, "date"))).append("</i>");
    sb.append("<h3>").append(I18n.t("ui.notes.battleNotes")).append("</h3><table cellpadding=4><tr>");
    for (Side s : new Side[] { Side.TOP, Side.BOTTOM }) {
      sb.append("<td valign=top width=50%><b>").append(I18n.t("ui.notes.army", I18n.side(g, s))).append("</b><br>");
      String cmd = sc.commander.get(s); if (cmd != null) sb.append("• ").append(I18n.t("ui.notes.commander", esc(cmd))).append("<br>");
      sb.append("• ").append(I18n.t("ui.notes.cards", sc.cards.get(s))).append("<br>");
      int tc = sc.tactician.getOrDefault(s, 0);   // Tactician cards dealt (GMT deck)
      if (tc > 0) sb.append("• ").append(I18n.t(g.gmtDeck() ? "ui.notes.tactician" : "ui.notes.tacticianGmt", tc)).append("<br>");
      if (sc.first == s) sb.append("• <b>").append(I18n.t("ui.notes.moveFirst")).append("</b><br>");
      if (sc.ironWill.containsKey(s)) sb.append("• ").append(I18n.t(sc.armies(s).size() > 1 ? "ui.notes.ironWillPrussian" : "ui.notes.ironWill", sc.ironWill.get(s))).append("<br>");
      if (sc.guerrilla.containsKey(s)) sb.append("• ").append(I18n.t("ui.notes.guerrilla", sc.guerrilla.get(s)[0])).append("<br>");
      if (sc.motherRussia.containsKey(s)) sb.append("• ").append(I18n.t("ui.notes.motherRussia")).append("<br>");
      if (sc.battalionMass.contains(s) || g.battalionMassFree(s) >= 0) sb.append("• ").append(I18n.t("ui.notes.battalionMass")).append("<br>");
      sb.append(corpsHtml(sc, s, I18n.side(g, s), true));
      sb.append("</td>");
    }
    sb.append("</tr></table><h3>").append(I18n.t("ui.notes.victory")).append("</h3>").append(I18n.t("ui.notes.banners", sc.banners));
    // commandsandcolors.net's special-rule tags: each at the end of the rule it covers, the rest in the lead-in (RuleTags)
    java.util.List<java.util.List<String>> tags = RuleTags.place(sc);
    sb.append("<h3>").append(I18n.t("ui.notes.specialRules")).append(RuleTags.html(tags.get(0), 0)).append("</h3>");
    if (sc.specialRules.isEmpty()) sb.append(I18n.t("ui.notes.none"));
    else { sb.append("<ul>"); for (int i = 1; i <= sc.specialRules.size(); i++) sb.append("<li>").append(esc(t.scenarioPart(sc, "rule." + i))).append(RuleTags.html(tags.get(i), i)).append("</li>"); sb.append("</ul>"); }
    if (!sc.faqs.isEmpty()) {   // the scenario's FAQ, after its special rules, each with its author and date
      sb.append("<h3>").append(I18n.t("ui.notes.faq")).append("</h3><ul>");
      for (int i = 1; i <= sc.faqs.size(); i++) {
        String[] f = sc.faqs.get(i - 1);
        sb.append("<li>").append(esc(t.scenarioPart(sc, "faq." + i)));
        if (!f[0].isEmpty()) sb.append(" <i>(").append(esc(f[1].isEmpty() ? f[0] : I18n.t("ui.notes.faqBy", f[0], f[1]))).append(")</i>");
        sb.append("</li>");
      }
      sb.append("</ul>");
    }
    String hist = t.scenarioText(sc, "history", sc.history());
    if (!hist.isEmpty()) {
      sb.append("<h3>").append(I18n.t("ui.notes.history")).append("</h3>");
      for (String p : hist.split("\n\n")) sb.append("<p>").append(esc(p)).append("</p>");
    }
    if (g != null && CommandersGuide.applies(g)) sb.append("<h3>").append(I18n.t("ui.notes.teamTitle")).append("</h3>").append(I18n.t("ui.notes.team", g.tablePlayers()));
    String url = scenarioUrl(sc);
    if (url != null) sb.append("<p><a href='").append(url).append("'>").append(I18n.t("ui.notes.online")).append("</a></p>");
    return sb.append("</body></html>").toString();
  }
  /**
   * A Grand Battle side's Corps Commanders, as GMT's Battle Notes print them (Mark, 18 Dec 2026: "Grand Battles - you
   * aren't showing the Corps Commander setups"): a table headed "&lt;army&gt; Corps Commanders" with a column for each
   * Corps Commander (Right, Centre, Left, as the scenario books order them) and a row for each thing he starts with:
   * Command cards, Tactician cards (when shown), then the scenario's extras (Mother Russia roll dice, Iron Will,
   * Guerrilla). Empty when the battle has none.
   */
  static String corpsHtml(Scenario sc, Side s, String army, boolean tactician) {
    java.util.Map<Board.Flank, java.util.Map<String, Integer>> c = sc.corps.get(s);
    if (c == null || c.isEmpty()) return "";
    Board.Flank[] cols = { Board.Flank.RIGHT, Board.Flank.CENTER, Board.Flank.LEFT };
    String[][] rows = { { "cards", "ui.notes.corpsCommand" }, { "tactician", "ui.notes.corpsTactician" }, { "russia", "ui.notes.corpsRussia" }, { "ironwill", "ui.notes.corpsIronWill" }, { "guerrilla", "ui.notes.corpsGuerrilla" } };
    StringBuilder b = new StringBuilder("<div style='margin-top:4px'><b><i>").append(I18n.t("ui.notes.corps", esc(army))).append("</i></b></div>");
    b.append("<table cellspacing=0 cellpadding=2><tr><td></td>");
    for (Board.Flank f : cols) if (c.containsKey(f)) b.append("<td align=center><b><i>").append(I18n.t("ui.notes.corps" + (f == Board.Flank.RIGHT ? "Right" : f == Board.Flank.LEFT ? "Left" : "Centre"))).append("</i></b></td>");
    b.append("</tr>");
    int shaded = 0;
    for (String[] r : rows) {
      if (r[0].equals("tactician") && !tactician) continue;
      boolean any = false; for (java.util.Map<String, Integer> m : c.values()) if (m.containsKey(r[0])) any = true;
      if (!any) continue;
      b.append("<tr").append(shaded++ % 2 == 0 ? " bgcolor='#dfe6cf'" : "").append("><td>").append(I18n.t(r[1])).append("&nbsp;&nbsp;</td>");
      for (Board.Flank f : cols) if (c.containsKey(f)) { Integer v = c.get(f).get(r[0]); b.append("<td align=center>").append(v == null ? "–" : v).append("</td>"); }
      b.append("</tr>");
    }
    return b.append("</table>").toString();
  }
  static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
  /** commandsandcolors.net scenario page (core B001 -> maps/001.html; others by code). */
  public static String scenarioUrl(Scenario sc) {
    if (sc == null || sc.code.isEmpty()) return null;
    // the page as the site's catalogue names it (Mark, 20 Nov 2026: "Official scenario pages are named for the number e.g.
    // 001 not B001"; they sit in a folder by campaign); else the number, without the box letter (B001, A301 -> 001, 301)
    String[] cat = sc.catalogue(); if (cat != null && cat.length > 2 && !cat[2].isEmpty()) return cat[2];
    String c = sc.code; if (c.matches("[A-Z]\\d+")) { c = c.substring(1); while (c.length() < 3) c = "0" + c; }
    return "https://www.commandsandcolors.net/napoleonics/maps/" + c + ".html";
  }
  static JEditorPane pane(Game g) {
    JEditorPane ep = new JEditorPane("text/html", html(g)); ep.setEditable(false); ep.setCaretPosition(0);
    ep.addHyperlinkListener(e -> { if (e.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED && e.getURL() != null) try { Desktop.getDesktop().browse(e.getURL().toURI()); } catch (Exception ignored) { } });
    RuleTags.hover(ep, () -> g.scenario);   // the special-rule tags: their rule on hover
    return ep;
  }

  /** The Battle notes buttons (Mark, 5 Nov 2026): open the notes, or close them when they are already open for this battle. */
  public static void toggle(Component near, Game g) {
    if (g != null && frame != null && frame.isDisplayable() && frame.isVisible() && shownFor == g.scenario && frame.getState() != java.awt.Frame.ICONIFIED) { frame.dispose(); frame = null; return; }
    show(near, g);
  }
  public static void show(Component near, Game g) {
    if (g == null) return;
    // already open for this battle: bring it forward rather than open another
    if (frame != null && frame.isDisplayable() && shownFor == g.scenario) { frame.setState(java.awt.Frame.NORMAL); frame.setVisible(true); frame.toFront(); return; }
    if (frame != null) frame.dispose();
    shownFor = g.scenario;
    frame = new JFrame(I18n.t("ui.panel.battleNotes"));
    JScrollPane sp = new JScrollPane(pane(g)); sp.getVerticalScrollBar().setUnitIncrement(20);
    frame.add(sp); frame.setSize(640, 760); frame.setLocationRelativeTo(near);
    frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE); frame.setVisible(true);
  }
}

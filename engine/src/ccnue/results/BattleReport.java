// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.results;
import ccue.results.MatchScore;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccnue.engine.*;
import java.util.*;

/**
 * A battle report for a blog or forum post (Mark, 11 Nov 2026: "Exit - ... create blog post"), in Markdown, built from
 * the game's own log: the result, the score, a turn-by-turn summary (the cards played and what each turn won or lost)
 * and the key moments, each with its action index (t3.2.57) so it can be found in the logs. It is in English, as the
 * game's plain log is. Saved beside the game's log as "&lt;name&gt; report.md".
 */
public final class BattleReport {
  private BattleReport() {}

  /** Log lines that tell a turn's story (cards, banners, objectives, Leaders, units that could not retreat). */
  static final Set<String> STORY = new HashSet<>(Arrays.asList(
      "log.gainsBanner", "log.holdsObjective", "log.losesObjective", "log.scoutBanner", "log.leaderHit", "log.leaderOff",
      "log.cannotRetreat", "log.cannotRetreatWhy", "log.cannotRetreatHexes", "log.squareNoRetreat", "log.squareNoRetreatLoses", "log.garrisonLost",
      "log.garde.recule", "log.garde.lost", "log.garde.lastLost", "log.lastReserve", "log.it.emperor"));
  static final Set<String> CARDS = new HashSet<>(Arrays.asList("log.plays", "log.epicPlaysIn", "log.epicPlaysCic", "log.epicPlaysAsIn", "log.epicPlaysAsCic", "log.playsFirstStrike", "log.rackTakes", "log.epicSection", "log.gbOwnPlays", "log.tacPlayed", "log.tacPlayedAlone"));
  /** The log lines that end a battle. */
  public static final Set<String> END = new HashSet<>(Arrays.asList("log.winsWith", "log.elimWin", "log.suddenDeath", "log.breakthroughVictory", "log.concedes", "log.night.lost", "log.night.draw"));

  /**
   * @param players  the players of TOP and BOTTOM (null or empty: not shown)
   * @param version  the module version
   * @param picture  the battlefield picture's file name beside the report, or null
   */
  public static String markdown(Game g, String[] players, String version, String picture, java.time.LocalDate day) {
    Scenario sc = g.scenario;
    MatchScore.Figures f = GameFigures.of(g);
    String[] side = { g.sideName(Side.TOP), g.sideName(Side.BOTTOM) };
    StringBuilder b = new StringBuilder();
    String winner = f.winner < 0 ? null : Text.EN.winnerName(g, f.winner == 0 ? Side.TOP : Side.BOTTOM);
    b.append("# ").append(sc.name).append(sc.date.isEmpty() ? "" : " (" + sc.date + ")").append(": ")
        .append(winner == null ? (g.phase() == Game.Phase.OVER ? "a draw" : "not finished") : winner + " wins")
        .append(' ').append(f.banners[0]).append('–').append(f.banners[1]).append("\n\n");
    b.append(version != null && version.startsWith("5.") ? "*Commands & Colors: Napoleonics " : "*Commands & Colors: Napoleonics Ultimate Edition ").append(version).append(", scenario ").append(sc.code)
        .append(day == null ? "" : ", played " + day).append(".*\n\n");
    if (picture != null) b.append("![The battlefield at the end](").append(picture.replace(" ", "%20")).append(")\n\n");
    b.append("**").append(side[0]).append("**").append(who(players, 0)).append(": ").append(f.banners[0]).append(" banners. ")
        .append("**").append(side[1]).append("**").append(who(players, 1)).append(": ").append(f.banners[1]).append(" banners. ")
        .append(g.bannersNeeded()).append(" to win.\n\n");

    // the result: the log's own closing line(s)
    List<String> log = g.log(); List<Msg> msgs = g.logMsgs();
    b.append("## Result\n\n");
    boolean any = false;
    for (int i = 0; i < msgs.size(); i++) if (END.contains(msgs.get(i).key)) { b.append(log.get(i)).append(idx(g, i)).append("\n\n"); any = true; }
    if (!any) b.append(g.phase() == Game.Phase.OVER ? "The game is over.\n\n" : "The game was not finished.\n\n");
    b.append("The battle lasted ").append(turns(g)).append(" turns (").append(g.historySize()).append(" actions).\n\n");

    b.append("| | ").append(side[0]).append(" | ").append(side[1]).append(" |\n|---|---|---|\n");
    row(b, "Victory Banners", f.banners[0], f.banners[1]);
    // the tie-breaks in the Match window's order (Mark, 11 Nov 2026)
    b.append("| Dice: hits / expected | ").append(luck(f, 0)).append(" | ").append(luck(f, 1)).append(" |\n");
    row(b, "Objective banners", f.objective[0], f.objective[1]);
    row(b, g != null && !GameFigures.hasGuard(g) ? "Leaders lost" : "Leaders and Guard lost", f.leaders[0], f.leaders[1]);
    row(b, "Blocks lost", f.blocksLost[0], f.blocksLost[1]);
    b.append('\n');

    // turn by turn
    b.append("## Turn by turn\n\n");
    String turn = null; List<String> items = new ArrayList<>();
    for (int i = 0; i < msgs.size(); i++) {
      String k = msgs.get(i).key;
      if (k.equals("log.turn")) { flush(b, turn, items); turn = log.get(i).replace("—", "").trim(); items = new ArrayList<>(); continue; }
      if (CARDS.contains(k) || STORY.contains(k) || END.contains(k)) items.add(log.get(i) + idx(g, i));
    }
    flush(b, turn, items);
    b.append("\n*Indexes ([t3.2.57]: turn, phase, action) match the game's chat and battle logs.*\n");
    return b.toString();
  }
  /** The battle log in English, each line with the index of the action that wrote it ("...  [t3.2.57]" at its end; the set-up
   *  lines "t0.0.-"): "&lt;name&gt; battle.txt" beside the game's log. */
  public static String logText(Game g) {
    StringBuilder sb = new StringBuilder();
    // any use of Manual is marked (#282, Mark 12 Nov 2026), at the head of the battle log
    List<String> spans = g.manualSpans();
    if (!spans.isEmpty()) sb.append("Manual at actions ").append(String.join(", ", spans)).append(System.lineSeparator()).append(System.lineSeparator());
    List<String> l = g.log(); String idx = "";
    for (int i = 0; i < l.size(); i++) {
      String x = g.stepIndex(g.logStep(i)); if (x != null) idx = x;
      sb.append(l.get(i)).append(suffix(idx.isEmpty() ? "t0.0.-" : idx)).append(System.lineSeparator());
    }
    return sb.toString();
  }
  static String who(String[] players, int i) { return players == null || players.length <= i || players[i] == null || players[i].isEmpty() ? "" : " (" + players[i] + ")"; }
  static String idx(Game g, int line) { String x = g.stepIndex(g.logStep(line)); return x == null ? "" : "  `[" + x + "]`"; }
  /** An index as the end of a line (Mark, 11 Nov 2026: "best as suffix"): two spaces, then [t3.2.57]. */
  public static String suffix(String idx) { return idx == null ? "" : "  [" + idx + "]"; }
  static void row(StringBuilder b, String label, int a, int c) { b.append("| ").append(label).append(" | ").append(a).append(" | ").append(c).append(" |\n"); }
  static String luck(MatchScore.Figures f, int s) {
    if (f.expected[s] <= 0) return "–";
    return round(f.hits[s]) + " / " + round(f.expected[s]) + " (" + Math.round(100 * f.hits[s] / f.expected[s]) + "%)";
  }
  static int turns(Game g) { return (g.turn() + 1) / 2; }
  static void flush(StringBuilder b, String turn, List<String> items) {
    if (turn == null && items.isEmpty()) return;
    b.append("- **").append(turn == null ? "Before the first turn" : turn).append("**");
    if (items.isEmpty()) { b.append(": no cards played or banners won.\n"); return; }
    b.append('\n');
    for (String s : items) b.append("  - ").append(s).append('\n');
  }
  static String round(double v) { return String.valueOf(Math.round(v * 100) / 100.0); }
}

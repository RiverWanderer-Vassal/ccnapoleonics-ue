// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccue.results.ResultsHooks;
import ccue.results.Summariser;
import ccnue.engine.*;
import ccnue.engine.Types.*;
import ccnue.results.CcnResults;
import ccnue.results.GameFigures;
import ccnue.results.MatchScore;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The Statistics page of the Player aids (Mark, 11 Nov 2026: "the full page of improved stats (based on CCN v5) as a
 * player aid tab"). CCN v5's stats report (Game Stats: banners, blocks lost, dice rolled, hits against expected, ranged
 * and melee dice by face, Leader casualty checks) made live for the game in hand, side by side:
 * <ul>
 * <li>the result so far: Victory Banners by kind and the side turns played;</li>
 * <li>the dice: hits against expected (the luck figure of the game-over window and the Match tie-break), the dice
 *     thrown and each face against its expected count, the rolls by kind, Leader casualty checks and flags;</li>
 * <li>the losses: blocks, units by arm, Leaders, and the Leaders and Guard figure of the tie-break;</li>
 * <li>turn by turn: each side turn's dice, hits and expected hits.</li>
 * </ul>
 * Every figure comes from what the game-over window and the results service already count ({@link GameFigures},
 * {@link Summariser} with {@link CcnResults}), by replaying the game's own record off the event thread; nothing new is
 * counted in the engine. Only what both players have seen is shown (never a hand). Display only: no rule reads it.
 */
public final class GameStats extends JPanel {
  private final java.util.function.Supplier<Game> game;
  private final JEditorPane pane = new JEditorPane("text/html", "");
  private final javax.swing.Timer timer;
  private Object shownFor; private int shownSize = -1; private String shownLast; private boolean busy;

  GameStats(java.util.function.Supplier<Game> game) {
    super(new BorderLayout());
    this.game = game;
    pane.setEditable(false); pane.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    pane.setFont(new JLabel().getFont());
    JScrollPane sp = new JScrollPane(pane); sp.getVerticalScrollBar().setUnitIncrement(20); sp.setBorder(null);
    add(sp);
    pane.setText(page(I18n.t("ui.aids.stats.working")));
    // live: looked at again every two seconds while the page is on screen, worked out again when the game has moved on
    timer = new javax.swing.Timer(2000, e -> refresh());
    addHierarchyListener(e -> { if (isShowing()) { timer.start(); refresh(); } else timer.stop(); });
  }

  /** Work the figures out again if the game has moved on since they were shown. */
  void refresh() {
    Game g = game.get();
    if (g == null) { pane.setText(page(I18n.t("ui.aids.stats.noGame"))); shownFor = null; return; }
    String last = g.historySize() == 0 ? "" : g.encodedHistory().get(g.historySize() - 1);
    if (busy || (g == shownFor && g.historySize() == shownSize && last.equals(shownLast))) return;
    busy = true;
    final List<String> hist = g.encodedHistory(); final Scenario sc = g.scenario; final int size = g.historySize();
    new SwingWorker<String, Void>() {
      @Override protected String doInBackground() { return html(sc, hist); }
      @Override protected void done() {
        busy = false;
        try { String h = get(); shownFor = g; shownSize = size; shownLast = last; int y = scrollY(); pane.setText(h); restore(y); }
        catch (Exception ex) { pane.setText(page(I18n.t("ui.aids.stats.failed"))); }
      }
    }.execute();
  }
  int scrollY() { JViewport v = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, pane); return v == null ? 0 : v.getViewPosition().y; }
  void restore(int y) { SwingUtilities.invokeLater(() -> { JViewport v = (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, pane); if (v != null) v.setViewPosition(new Point(0, Math.max(0, Math.min(y, pane.getHeight() - v.getHeight())))); }); }

  /**
   * A game's summary for the results service (results/1; Mark, 15 Nov 2026: for the Dashboard's figures, time per turn
   * and luck): the game replayed with the core summariser and CCN's hooks, its own scenario (a Community or edited one
   * too), each roll counted on the side turn it was thrown in (as the record page below), with this computer's timeline.
   */
  @SuppressWarnings("unchecked")
  public static Map<String, Object> summary(Scenario sc, List<String> hist, ccue.results.Timeline timeline, String gameId, String version) {
    Game[] kept = new Game[1]; int[] before = { 0 };
    ResultsHooks<Game> base = new CcnResults();
    ResultsHooks<Game> hooks = (ResultsHooks<Game>) java.lang.reflect.Proxy.newProxyInstance(GameStats.class.getClassLoader(), new Class<?>[] { ResultsHooks.class },
        (p, m, a) -> {
          if (m.getName().equals("newGame")) return kept[0] = new Game(sc, new Random(0));
          if (m.getName().equals("version")) return version;
          if (m.getName().equals("sideTurn") && before[0] > 0) return before[0];
          Object r; try { r = m.invoke(base, a); } catch (java.lang.reflect.InvocationTargetException e) { throw e.getCause(); }
          if (m.getName().equals("sideOnTurn") && kept[0] != null) before[0] = kept[0].turn();
          return r;
        });
    return Summariser.summarise(hooks, sc.code, hist, timeline, gameId, null);
  }

  /** The page for a game's record (static: the harness draws it without a window). */
  @SuppressWarnings("unchecked")
  static String html(Scenario sc, List<String> hist) {
    // the results service's summary, its game kept: the game replayed to now
    Game[] kept = new Game[1];
    Map<Integer, Side> movers = new HashMap<>();   // each side turn's side, as the replay passes through it
    int[] before = { 0 };                           // the side turn before the action being replayed
    ResultsHooks<Game> base = new CcnResults();
    ResultsHooks<Game> hooks = (ResultsHooks<Game>) java.lang.reflect.Proxy.newProxyInstance(GameStats.class.getClassLoader(), new Class<?>[] { ResultsHooks.class },
        (p, m, a) -> {
          if (m.getName().equals("newGame")) return kept[0] = new Game(sc, new Random(0));   // the game's own scenario (a Community or edited one too)
          // each roll counted on the side turn it was thrown in: the turn before the action that threw it (the action
          // that throws a turn's last dice also ends the turn, and the summary would count them on the next one)
          if (m.getName().equals("sideTurn") && before[0] > 0) return before[0];
          Object r; try { r = m.invoke(base, a); } catch (java.lang.reflect.InvocationTargetException e) { throw e.getCause(); }
          if (m.getName().equals("sideOnTurn") && kept[0] != null) { before[0] = kept[0].turn(); if (before[0] > 0) movers.putIfAbsent(before[0], kept[0].active()); }
          return r;
        });
    Map<String, Object> sum = Summariser.summarise(hooks, sc.code, hist, null, "", null);
    Game g = kept[0];
    MatchScore.Figures f = GameFigures.of(g);
    Side[] sides = { Side.TOP, Side.BOTTOM };
    Map<String, Object> dice = (Map<String, Object>) sum.get("dice");
    Map<String, Object> d0 = (Map<String, Object>) dice.get("TOP"), d1 = (Map<String, Object>) dice.get("BOTTOM");
    Map<String, Object>[] d = new Map[] { d0, d1 };

    StringBuilder b = new StringBuilder();
    b.append("<h2>").append(esc(I18n.t("ui.aids.stats.heading", sc.name))).append("</h2>");
    int turns = (g.turn() + 1) / 2;
    b.append("<p class=sub>").append(esc(I18n.t(g.phase() == Game.Phase.OVER ? "ui.aids.stats.over" : "ui.aids.stats.live", turns, g.historySize()))).append("</p>");

    // ---- the result so far
    section(b, I18n.t("ui.aids.stats.result"), g);
    row(b, I18n.t("ui.flow.row.banners", g.bannersNeeded()), "" + f.banners[0], "" + f.banners[1], true);
    Map<String, Object> reasons = (Map<String, Object>) ((Map<String, Object>) sum.get("result")).get("bannerReasons");
    String[] kinds = { "unit", "leader", "objective", "objective-held", "exit" };
    for (String k : kinds) {
      int a = num(((Map<String, Object>) reasons.get("TOP")).get(k)), c = num(((Map<String, Object>) reasons.get("BOTTOM")).get(k));
      if (a + c > 0) row(b, "&nbsp;&nbsp;&nbsp;" + esc(I18n.t("ui.aids.stats.banner." + k.replace("-", "_"))), "" + a, "" + c, false, true);
    }
    int[] other = new int[2];
    for (int i = 0; i < 2; i++) for (Map.Entry<String, Object> e : ((Map<String, Object>) reasons.get(sides[i].name())).entrySet()) if (!Arrays.asList(kinds).contains(e.getKey())) other[i] += num(e.getValue());
    if (other[0] + other[1] > 0) row(b, "&nbsp;&nbsp;&nbsp;" + esc(I18n.t("ui.aids.stats.banner.other")), "" + other[0], "" + other[1], false, true);
    int[] sideTurns = new int[2];
    for (Side s : movers.values()) sideTurns[s == Side.TOP ? 0 : 1]++;   // the side turns begun
    row(b, I18n.t("ui.aids.stats.sideTurns"), "" + sideTurns[0], "" + sideTurns[1], false);
    b.append("</table>");

    // ---- the dice
    section(b, I18n.t("ui.aids.stats.dice"), g);
    row(b, I18n.t("ui.flow.row.luck"), luck(f.hits[0], f.expected[0]), luck(f.hits[1], f.expected[1]), true);
    row(b, I18n.t("ui.aids.stats.luckPer100"), signed(d0.get("luckPer100Dice")), signed(d1.get("luckPer100Dice")), false);
    row(b, I18n.t("ui.aids.stats.hitRolls"), num(d0.get("rolls")) + " · " + num(d0.get("dice")), num(d1.get("rolls")) + " · " + num(d1.get("dice")), false);
    // each face thrown (every die, Leader casualty checks and re-rolls too) against its expected count
    int[] thrown = new int[2];
    for (int i = 0; i < 2; i++) for (Object v : ((Map<String, Object>) d[i].get("faces")).values()) thrown[i] += num(v);
    row(b, I18n.t("ui.aids.stats.thrown"), "" + thrown[0], "" + thrown[1], false);
    for (Face face : new Face[] { Face.INFANTRY, Face.CAVALRY, Face.ARTILLERY, Face.SABRE, Face.FLAG }) {
      int per = 0; for (Face x : Face.DIE) if (x == face) per++;
      String[] v = new String[2];
      for (int i = 0; i < 2; i++) {
        int n = num(((Map<String, Object>) d[i].get("faces")).get(face.name())); double exp = thrown[i] * per / (double) Face.DIE.length;
        v[i] = n + " / " + String.format(Locale.ROOT, "%.1f", exp) + (exp > 0 ? "  " + bar(n / exp) : "");
      }
      row(b, "&nbsp;&nbsp;&nbsp;" + esc(I18n.t("ui.aids.stats.face", I18n.t("face." + face.name()))), v[0], v[1], false, true);
    }
    // the rolls by kind (ranged, melee, battle back, first strike...), each its hits against expected
    Set<String> purposes = new LinkedHashSet<>(Arrays.asList("ranged", "melee", "battle-back", "first-strike", "bonus"));
    for (int i = 0; i < 2; i++) purposes.addAll(((Map<String, Object>) d[i].get("byPurpose")).keySet());
    for (String pu : purposes) {
      Map<String, Object> a = (Map<String, Object>) ((Map<String, Object>) d0.get("byPurpose")).get(pu), c = (Map<String, Object>) ((Map<String, Object>) d1.get("byPurpose")).get(pu);
      if (a == null && c == null) continue;
      String label = I18n.text().rawOr("ui.aids.stats.purpose." + pu.replace("-", "_"), pu);
      row(b, esc(label), purpose(a), purpose(c), false);
    }
    Map<String, Object> lc0 = (Map<String, Object>) d0.get("leaderChecks"), lc1 = (Map<String, Object>) d1.get("leaderChecks");
    row(b, I18n.t("ui.aids.stats.leaderChecks"), I18n.t("ui.aids.stats.ofWhichHit", num(lc0.get("rolled")), num(lc0.get("leadersHit"))), I18n.t("ui.aids.stats.ofWhichHit", num(lc1.get("rolled")), num(lc1.get("leadersHit"))), false);
    b.append("</table>");

    // ---- the losses
    section(b, I18n.t("ui.aids.stats.losses"), g);
    row(b, I18n.t("ui.flow.row.blocks"), "" + f.blocksLost[0], "" + f.blocksLost[1], true);
    int[][] units = new int[2][4]; int[] leaders = new int[2];
    for (Piece p : g.pieces()) {
      if (!p.gone || p.exited || p.exitEnemy) continue;
      int s = p.side == Side.TOP ? 0 : 1;
      if (p.isLeader()) { leaders[s]++; continue; }
      units[s][0]++; units[s][p.type.arm == Arm.INFANTRY ? 1 : p.type.arm == Arm.CAVALRY ? 2 : 3]++;
    }
    row(b, I18n.t("ui.aids.stats.units"), "" + units[0][0], "" + units[1][0], false);
    String[] arms = { "inf", "cav", "art" };
    for (int k = 0; k < 3; k++) if (units[0][k + 1] + units[1][k + 1] > 0) row(b, "&nbsp;&nbsp;&nbsp;" + esc(I18n.t("ui.aids.stats.arm." + arms[k])), "" + units[0][k + 1], "" + units[1][k + 1], false, true);
    row(b, I18n.t("ui.aids.stats.leaders"), "" + leaders[0], "" + leaders[1], false);
    if (ccnue.results.GameFigures.hasGuard(g)) row(b, I18n.t("ui.flow.row.leaders"), "" + f.leaders[0], "" + f.leaders[1], false);   // no Guard in the battle: the Leaders row above says it (Mark, 5 Dec 2026)
    // CCN v5's "Combat dice per Block taken": the dice a side threw for hits for each enemy block it took
    row(b, I18n.t("ui.aids.stats.dicePerBlock"), per(num(d0.get("dice")), f.blocksLost[1]), per(num(d1.get("dice")), f.blocksLost[0]), false);
    b.append("</table>");

    // ---- turn by turn
    TreeMap<Integer, double[][]> byTurn = new TreeMap<>();
    for (int i = 0; i < 2; i++) for (Object o : (List<Object>) d[i].get("byTurn")) {
      Map<String, Object> t = (Map<String, Object>) o;
      byTurn.computeIfAbsent(num(t.get("sideTurn")), k -> new double[2][3])[i] = new double[] { num(t.get("dice")), num(t.get("hits")), dbl(t.get("expectedHits")) };
    }
    if (!byTurn.isEmpty()) {
      section(b, I18n.t("ui.aids.stats.byTurn"), g);
      double[][] run = new double[2][2];
      for (Map.Entry<Integer, double[][]> e : byTurn.entrySet()) {
        int t = e.getKey(); Side mover = movers.get(t);
        String[] v = new String[2];
        for (int i = 0; i < 2; i++) {
          double[] x = e.getValue()[i];
          run[i][0] += x[1]; run[i][1] += x[2];
          // the turn's own luck beside its figures, the luck so far apart and named (Eylau playtest, 11 Nov 2026, "Dice
          // luck stats cannot be correct": the running figure in brackets read as the turn's, e.g. "0 / 0.3 (71%)")
          v[i] = x[0] == 0 ? "–" : esc(I18n.t("ui.aids.stats.turnCell2", (int) x[0], (int) x[1], String.format(Locale.ROOT, "%.1f", x[2]), pct(x[1], x[2])))
              + "  <span class=soft>" + esc(I18n.t("ui.aids.stats.soFar", pct(run[i][0], run[i][1]))) + "</span>";
        }
        row(b, esc(mover == null ? I18n.t("ui.aids.stats.turnNo", t) : I18n.t("ui.aids.stats.turn", t, I18n.side(g, mover))), v[0], v[1], false, true, true);
      }
      b.append("</table><p class=note>").append(esc(I18n.t("ui.aids.stats.turnNote2"))).append("</p>");
    }
    b.append("<p class=note>").append(esc(I18n.t("ui.aids.stats.note"))).append(' ').append(esc(I18n.t("ui.aids.stats.dieNote"))).append("</p>");
    return page(b.toString());
  }

  static String page(String body) {
    return "<html><head><style>body{font-family:sans-serif;font-size:12pt;color:#2b2418;background:#fffdf6;margin:10px 16px}"
        + "h2{font-size:16pt;margin:4px 0 2px 0} h3{font-size:13pt;margin:14px 0 4px 0;color:#6b5a37}"
        + "p.sub{color:#6b5a37;margin:0 0 4px 0} p.note{color:#6b5a37;font-size:10pt;font-style:italic;margin:6px 0}"
        + "td{padding:3px 10px 3px 4px;border-bottom:1px solid #e6dcc2} th{padding:3px 10px 3px 4px;border-bottom:2px solid #2b2418;text-align:left}"
        + "td.n{text-align:left} td.sub{color:#4a3f2a;font-size:11pt} .soft{color:#8c8577} .bar{font-family:monospace}</style></head><body>" + body + "</body></html>";
  }
  static void section(StringBuilder b, String title, Game g) {
    b.append("<h3>").append(esc(title)).append("</h3><table cellspacing=0 width='100%'><tr><th width='44%'></th><th width='28%'>").append(esc(I18n.side(g, Side.TOP)))
        .append("</th><th width='28%'>").append(esc(I18n.side(g, Side.BOTTOM))).append("</th></tr>");
  }
  static void row(StringBuilder b, String label, String a, String c, boolean bold) { row(b, label, a, c, bold, false); }
  static void row(StringBuilder b, String label, String a, String c, boolean bold, boolean sub) { row(b, label, a, c, bold, sub, false); }
  /** A row; the label may carry HTML (already escaped), a value plain text or (html) markup. */
  static void row(StringBuilder b, String label, String a, String c, boolean bold, boolean sub, boolean html) {
    String o = bold ? "<b>" : "", x = bold ? "</b>" : "", cls = sub ? " class=sub" : "";
    b.append("<tr><td").append(cls).append('>').append(o).append(label.contains("&nbsp;") || html ? label : esc(label)).append(x).append("</td><td").append(cls).append('>')
        .append(o).append(html || a.contains("<span") ? a : esc(a)).append(x).append("</td><td").append(cls).append('>').append(o).append(html || c.contains("<span") ? c : esc(c)).append(x).append("</td></tr>");
  }
  /** Hits / expected (luck), as the game-over window shows it. */
  static String luck(double hits, double expected) {
    if (expected <= 0) return "–";
    return Math.round(hits) + " / " + String.format(Locale.ROOT, "%.1f", expected) + "  (" + Math.round(100 * hits / expected) + "%)";
  }
  /** A roll kind's dice and hits against expected. */
  @SuppressWarnings("unchecked")
  static String purpose(Map<String, Object> m) {
    if (m == null) return "–";
    int dice = num(m.get("dice")), hits = num(m.get("hits")); double exp = dbl(m.get("expectedHits"));
    return I18n.t("ui.aids.stats.purposeCell", num(m.get("rolls")), dice, hits, String.format(Locale.ROOT, "%.1f", exp)) + (exp > 0 ? " (" + Math.round(100 * hits / exp) + "%)" : "");
  }
  /** Hits as a percentage of the hits expected ("–" with none expected). */
  static String pct(double hits, double expected) { return expected > 0 ? Math.round(100 * hits / expected) + "%" : "–"; }
  /** A face's count as a percentage of its expected count. */
  static String bar(double ratio) { long pct = Math.round(100 * ratio); return "(" + pct + "%)"; }
  static String signed(Object v) { if (v == null) return "–"; double d = dbl(v); return (d > 0 ? "+" : "") + String.format(Locale.ROOT, "%.1f", d); }
  static String per(int dice, int blocks) { return blocks <= 0 ? "–" : String.format(Locale.ROOT, "%.1f", dice / (double) blocks); }
  static int num(Object o) { return o instanceof Number ? ((Number) o).intValue() : 0; }
  static double dbl(Object o) { return o instanceof Number ? ((Number) o).doubleValue() : 0; }
  static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
}

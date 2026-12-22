// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;
import ccue.vassal.LogNames;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccnue.engine.Game;
import ccnue.results.BattleReport;
import ccnue.results.GameFigures;
import ccnue.results.MatchScore;
import ccnue.results.MatchScore.Tie;
import ccnue.ui.EndDialog;
import ccnue.ui.I18n;
import ccnue.ui.ViewOptions;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;
import VASSAL.build.GameModule;

/**
 * What happens when a game ends (Mark, 11 Nov 2026): the score and how it was won; then play again, change sides and
 * play it as a Match, or save and exit (the game as a VASSAL save, a picture of the battlefield with the score, a
 * battle report for a blog). A Match is two games of one scenario with the sides changed for the second; at its end
 * the winner is the player with more banners over both, with tie-breaks the player may switch ({@link MatchScore}).
 * Restart (with or without changing sides) is offered during the game too. In a game against a connected opponent, a
 * restart is asked of the opponent first, and each client changes its own seat.
 */
final class GameFlow {
  final CCNUEModule m;
  GameFlow(CCNUEModule m) { this.m = m; }

  /** The game-over window was shown for this game (its first action and length), so it opens once by itself. */
  String shownFor;
  JDialog open;

  // ---------------------------------------------------------------- game over

  /** After each action: the game has just ended here (not while a log is stepped through): show the score. */
  void afterAction() {
    Game g = m.game;
    if (g == null || g.phase() != Game.Phase.OVER || m.replayingLog()) return;
    m.alphaGameDone();   // the 12 Days: the finished game counts whether or not Score… is pressed (Marc, 22 Dec 2026)
    String key = g.firstAction() + "#" + g.historySize();
    if (key.equals(shownFor)) return;
    shownFor = key;
    // once the battlefield has shown the deciding battle (its dice landed, its blocks fallen, the banner counted): core
    // standard "The board never runs ahead of the game" (Mark, 25 Nov 2026)
    final long since = System.currentTimeMillis();
    javax.swing.Timer wait = new javax.swing.Timer(150, null);
    wait.addActionListener(e -> {
      if (m.panel != null && m.panel.board().busy() && System.currentTimeMillis() - since < 9000) return;
      wait.stop(); showOver();
    });
    wait.setInitialDelay(0); wait.start();
    // the test report is offered when the game is closed, not now (Mark, 6 Dec 2026: "Wait for the close of the game or the module itself")
    if (GameResults.enabled()) SwingUtilities.invokeLater(() -> GameResults.gameOver(m));   // the results service, parked (Mark, 16 Nov 2026)
    // results are posted on commandsandcolors.net as the game's log, saved by itself (Mark, 16 Nov 2026): where it is
    if (m.aiSide() == null && AutoLog.current != null) { java.io.File f = AutoLog.current; SwingUtilities.invokeLater(() -> { AutoLog.flush(); VASSAL.build.GameModule.getGameModule().warn(ccnue.ui.I18n.t("ui.post.gameOver", f.getPath())); }); }
  }

  void showOver() {
    Game g = m.game; if (g == null || g.phase() != Game.Phase.OVER) return;
    if (open != null) open.dispose();
    open = EndDialog.show(m.holder, overModel(g, new String[] { m.shownPlayer(Side.TOP), m.shownPlayer(Side.BOTTOM) }));
  }

  /** The game-over window's content. */
  EndDialog.Model overModel(Game g, String[] players) {
    MatchScore.Figures f = GameFigures.of(g);
    Object[] match = MatchScore.parse(g.options());
    boolean second = match != null && (Integer) match[1] == 2 && match[2] != null;
    return new EndDialog.Model() {
      @Override public String title() { return I18n.t("ui.flow.over.title"); }
      @Override public String heading() { return f.winner < 0 ? I18n.t("ui.flow.over.draw") : I18n.r(g, new Msg("prompt.wins", f.winner == 0 ? Side.TOP : Side.BOTTOM)); }
      @Override public String sub() {
        String end = endLine(g);
        String len = I18n.t("ui.flow.over.length", (g.turn() + 1) / 2, g.historySize());
        String s = (end == null ? "" : end + "\n") + len;
        if (match != null) s += "\n" + I18n.t(second ? "ui.flow.over.match2" : "ui.flow.over.match1");
        return s;
      }
      @Override public String[] columns() { return new String[] { column(g, Side.TOP, players[0]), column(g, Side.BOTTOM, players[1]) }; }
      @Override public int winnerColumn() { return f.winner; }
      @Override public List<EndDialog.Row> rows() {
        List<EndDialog.Row> r = scoreRows(f, g.bannersNeeded(), ccnue.results.GameFigures.hasGuard(g));
        // Mark, Czarnowo, 18 Nov 2026: the dice rolled and the orders given, side by side
        int[] dice = diceRolled(g);
        r.add(new EndDialog.Row(I18n.t("ui.flow.row.dice"), "" + dice[0], "" + dice[1]));
        // orders used out of those given (Mark, 2 Dec 2026, Rolica v Bernabot [t23.1.340]: "Add Orders used out of
        // (potential) ... to the game over summary"), counted as the film's end card counts them (FilmFigures.orders)
        int[][] ou = ccnue.ui.FilmFigures.orders(g);
        r.add(new EndDialog.Row(I18n.t("ui.flow.row.ordersUsed"), I18n.t("ui.flow.row.ordersUsedVal", ou[1][0], ou[0][0]), I18n.t("ui.flow.row.ordersUsedVal", ou[1][1], ou[0][1]), null, false, I18n.t("ui.flow.row.ordersUsedTip")));
        return r;
      }
      @Override public String note() { return siteLine(g); }
      @Override public List<EndDialog.Button> buttons() {
        EndDialog.Button matchBtn = second
            ? new EndDialog.Button(I18n.t("ui.flow.btn.matchResult"), null, GameFlow.this::showMatch, true, true)
            : new EndDialog.Button(I18n.t("ui.flow.btn.swap"), I18n.t("ui.flow.btn.swapTip"), () -> restart(true, true), match == null, true);
        if (CCNUEModule.guest() && !second) return EndDialog.buttons(   // the Guest Module never starts a game: no play again or Match (core standards)
            new EndDialog.Button(I18n.t("ui.flow.btn.exit"), I18n.t("ui.flow.btn.exitTip"), GameFlow.this::exitDialog, false, true),
            new EndDialog.Button(I18n.t("ui.flow.btn.close"), null, () -> { }, false, true));
        return EndDialog.buttons(
            new EndDialog.Button(I18n.t("ui.flow.btn.replay"), I18n.t("ui.flow.btn.replayTip"), () -> restart(false, false), false, true),
            matchBtn,
            new EndDialog.Button(I18n.t("ui.flow.btn.exit"), I18n.t("ui.flow.btn.exitTip"), GameFlow.this::exitDialog, false, true),
            new EndDialog.Button(I18n.t("ui.flow.btn.close"), null, () -> { }, false, true));
      }
    };
  }
  /** How the scenario has gone on commandsandcolors.net (its catalogue: games, top and bottom win %), or null. */
  static String siteLine(Game g) {
    String[] c = g.scenario.catalogue();
    if (c == null || c[3].isEmpty() || c[3].equals("0")) return null;
    try { return I18n.t("ui.flow.over.site", I18n.side(g, Side.TOP), Integer.parseInt(c[4]), I18n.side(g, Side.BOTTOM), Integer.parseInt(c[5]), Integer.parseInt(c[3])); }
    catch (RuntimeException e) { return null; }
  }
  /** Dice rolled by each side (TOP, BOTTOM): every roll, Leader casualty checks and the scenarios' own rolls too. */
  static int[] diceRolled(Game g) {
    int[] n = new int[2];
    for (ccnue.engine.Combat.Roll r : g.rolls) if (r.side != null) n[r.side == Side.TOP ? 0 : 1] += r.faces.size();
    return n;
  }
  static String column(Game g, Side s, String player) { return "<html><center>" + esc(I18n.side(g, s)) + (player == null ? "" : "<br><span style='font-weight:normal'>" + esc(player) + "</span>") + "</center></html>"; }
  static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;"); }
  /** The log's closing line (who won and how), in the player's language, or null. */
  static String endLine(Game g) {
    List<Msg> l = g.logMsgs();
    for (int i = l.size() - 1; i >= 0; i--) if (BattleReport.END.contains(l.get(i).key)) return I18n.r(g, l.get(i));
    return null;
  }

  static List<EndDialog.Row> scoreRows(MatchScore.Figures f, int target, boolean guard) {
    List<EndDialog.Row> r = new ArrayList<>();
    r.add(new EndDialog.Row(I18n.t("ui.flow.row.banners", target), "" + f.banners[0], "" + f.banners[1], null, true, null));
    // the tie-breaks in the Match window's order (Mark, 11 Nov 2026): luck, Objective banners, Leaders, blocks
    r.add(new EndDialog.Row(I18n.t("ui.flow.row.luck"), luck(f.hits[0], f.expected[0]), luck(f.hits[1], f.expected[1]), null, false, I18n.t("ui.flow.row.luckTip")));
    r.add(new EndDialog.Row(I18n.t("ui.flow.row.objective"), "" + f.objective[0], "" + f.objective[1]));
    r.add(new EndDialog.Row(I18n.t(guard ? "ui.flow.row.leaders" : "ui.flow.row.leadersOnly"), "" + f.leaders[0], "" + f.leaders[1]));
    r.add(new EndDialog.Row(I18n.t("ui.flow.row.blocks"), "" + f.blocksLost[0], "" + f.blocksLost[1]));
    return r;
  }
  static String luck(double hits, double expected) {
    if (expected <= 0) return "–";
    return Math.round(hits) + " / " + String.format(Locale.ROOT, "%.1f", expected) + "  (" + Math.round(100 * hits / expected) + "%)";
  }

  // ---------------------------------------------------------------- Match over

  /** The Match tie-breaks chosen (Preferences › Game set-up), in the module's order. */
  static List<Tie> ties() {
    List<Tie> l = new ArrayList<>();
    if (ViewOptions.on(ViewOptions.Opt.MATCH_TB_LUCK)) l.add(Tie.LUCK);
    if (ViewOptions.on(ViewOptions.Opt.MATCH_TB_OBJECTIVES)) l.add(Tie.OBJECTIVES);
    if (ViewOptions.on(ViewOptions.Opt.MATCH_TB_LEADERS)) l.add(Tie.LEADERS);
    if (ViewOptions.on(ViewOptions.Opt.MATCH_TB_BLOCKS)) l.add(Tie.BLOCKS);
    return l;
  }
  static ViewOptions.Opt opt(Tie t) {
    switch (t) { case LUCK: return ViewOptions.Opt.MATCH_TB_LUCK; case OBJECTIVES: return ViewOptions.Opt.MATCH_TB_OBJECTIVES; case LEADERS: return ViewOptions.Opt.MATCH_TB_LEADERS; default: return ViewOptions.Opt.MATCH_TB_BLOCKS; }
  }

  void showMatch() {
    Game g = m.game; if (g == null) return;
    Object[] match = MatchScore.parse(g.options());
    if (match == null || match[2] == null || g.phase() != Game.Phase.OVER) return;
    if (open != null) open.dispose();
    // player A held TOP in game 1 and holds BOTTOM now
    String a = m.shownPlayer(Side.BOTTOM), b = m.shownPlayer(Side.TOP);
    open = EndDialog.show(m.holder, matchModel(g, (MatchScore.Figures) match[2], GameFigures.of(g), a, b));
  }

  /** The Match-over window: game 1 and game 2 (this one, the players having changed sides). */
  EndDialog.Model matchModel(Game g, MatchScore.Figures g1, MatchScore.Figures g2, String nameA, String nameB) {
    boolean same = nameA == null || nameA.equals(nameB);
    String[] who = { same ? I18n.t("ui.flow.match.playerN", 1) : nameA, same ? I18n.t("ui.flow.match.playerN", 2) : nameB };
    // each player's column: his name, and the sides he played (game 1, then game 2)
    String[] cols = { "<html><center>" + esc(who[0]) + "<br><span style='font-weight:normal'>" + esc(I18n.t("ui.flow.match.sides", I18n.side(g, Side.TOP), I18n.side(g, Side.BOTTOM))) + "</span></center></html>",
        "<html><center>" + esc(who[1]) + "<br><span style='font-weight:normal'>" + esc(I18n.t("ui.flow.match.sides", I18n.side(g, Side.BOTTOM), I18n.side(g, Side.TOP))) + "</span></center></html>" };
    return new EndDialog.Model() {
      MatchScore.Result r() { return MatchScore.decide(g1, g2, ties(), ViewOptions.on(ViewOptions.Opt.MATCH_TB_GUARD)); }
      @Override public String title() { return I18n.t("ui.flow.match.title"); }
      @Override public String heading() { MatchScore.Result r = r(); return r.winner < 0 ? I18n.t("ui.flow.match.draw") : I18n.t("ui.flow.match.wins", who[r.winner]); }
      @Override public String sub() {
        MatchScore.Result r = r();
        String s = I18n.t("ui.flow.match.sub", r.banners[0], r.banners[1]);
        if (r.decidedBy != null) s += "\n" + I18n.t("ui.flow.match.byTie", I18n.t("ui.flow.tie." + r.decidedBy.name()));
        else if (r.winner < 0) s += "\n" + I18n.t("ui.flow.match.level");
        return s;
      }
      @Override public String[] columns() { return cols; }
      @Override public int winnerColumn() { return r().winner; }
      @Override public List<EndDialog.Row> rows() {
        MatchScore.Result r = r();
        List<EndDialog.Row> l = new ArrayList<>();
        l.add(new EndDialog.Row(I18n.t("ui.flow.match.game", 1), "" + g1.banners[0], "" + g1.banners[1]));
        l.add(new EndDialog.Row(I18n.t("ui.flow.match.game", 2), "" + g2.banners[1], "" + g2.banners[0]));
        l.add(new EndDialog.Row(I18n.t("ui.flow.match.total"), "" + r.banners[0], "" + r.banners[1], null, r.decidedBy == null && r.winner >= 0, null));
        for (Tie t : Tie.values()) {
          String a, b;
          switch (t) {
            case LUCK: a = pct(r.luck(0)); b = pct(r.luck(1)); break;
            case OBJECTIVES: a = "" + r.objective[0]; b = "" + r.objective[1]; break;
            case LEADERS: a = "" + r.lost(0); b = "" + r.lost(1); break;
            default: a = "" + r.blocksLost[0]; b = "" + r.blocksLost[1];
          }
          String k = t == Tie.LEADERS && !r.withGuard ? "LEADERS_ONLY" : t.name();   // the Guard counted or not (its own choice, Mark 19 Dec 2026)
          l.add(new EndDialog.Row(I18n.t("ui.flow.tie." + k), a, b, ViewOptions.on(opt(t)), r.decidedBy == t, I18n.t("ui.flow.tieTip." + k)));
        }
        return l;
      }
      @Override public void ticked(int row, boolean on) { int i = row - 3; if (i >= 0 && i < Tie.values().length) { ViewOptions.Opt o = opt(Tie.values()[i]); ViewOptions.setQuiet(o, on); savePref(o, on); } }
      @Override public String note() { return I18n.t("ui.flow.match.note"); }
      @Override public List<EndDialog.Button> buttons() {
        return EndDialog.buttons(
            new EndDialog.Button(I18n.t("ui.flow.btn.matchAgain"), I18n.t("ui.flow.btn.matchAgainTip"), () -> restart(true, true), true, true),
            new EndDialog.Button(I18n.t("ui.flow.btn.exit"), I18n.t("ui.flow.btn.exitTip"), GameFlow.this::exitDialog, false, true),
            new EndDialog.Button(I18n.t("ui.flow.btn.close"), null, () -> { }, false, true));
      }
    };
  }
  static String pct(double v) { return Double.isNaN(v) ? "–" : Math.round(100 * v) + "%"; }
  /** A tie-break ticked in the Match window is kept as the preference. */
  static void savePref(ViewOptions.Opt o, boolean on) {
    try { GameModule.getGameModule().getPrefs().setValue("ccnue." + o.name(), on); } catch (RuntimeException ignored) { }
  }

  // ---------------------------------------------------------------- restart, play again, Match

  /**
   * Start this scenario again with the same options: the same sides, or the sides changed. asMatch: the new game is
   * the return game of a Match (game 1 just ended), or game 1 of a new Match (after a Match). With an opponent
   * connected, he is asked first.
   */
  void restart(boolean swap, boolean asMatch) {
    Game g = m.game; if (g == null || m.scenarioName == null) return;
    if (CCNUEModule.guest()) { m.panelFlash(I18n.t("ui.guest.cannotStart")); return; }   // the Guest Module starts no game
    if (m.opponentPresent()) {   // both clients change seats; the opponent agrees first
      String id = CCNUEModule.REQ + "-x" + (++m.requestSeq);
      String kind = asMatch ? "MATCH" : swap ? "SWAP" : "SAME";
      pending.put(id, () -> doRestart(swap, asMatch));
      GameModule.getGameModule().getServer().sendToOthers(new CCNUEModule.RequestCmd(id, "RESTART", m.mySide().name(), kind));
      m.panelFlash(I18n.t("ui.flow.restartProposed"));
      return;
    }
    doRestart(swap, asMatch);
  }
  /** From the menu during a game: confirm first (the game in hand ends; its log is kept). */
  void restartAsked(boolean swap) {
    Game g = m.game; if (g == null || g.historySize() == 0) return;
    int ok = JOptionPane.showConfirmDialog(m.holder, I18n.t(swap ? "ui.flow.restartAskSwap" : "ui.flow.restartAsk"), I18n.t("ui.flow.restartTitle"), JOptionPane.OK_CANCEL_OPTION);
    if (ok == JOptionPane.OK_OPTION) restart(swap, false);
  }
  final Map<String, Runnable> pending = new HashMap<>();

  /** The other player asks to restart: agree or refuse (when the sides change, the asking player swaps both). */
  void answerRestart(CCNUEModule.RequestCmd r) {
    Game g = m.game; if (g == null) return;
    String who = I18n.side(g, Side.valueOf(r.from));
    String q = I18n.t("MATCH".equals(r.payload) ? "ui.flow.askMatch" : "SWAP".equals(r.payload) ? "ui.flow.askSwap" : "ui.flow.askRestart", who);
    int ok = JOptionPane.showConfirmDialog(m.holder, q, I18n.t("ui.flow.restartTitle"), JOptionPane.YES_NO_OPTION);
    boolean yes = ok == JOptionPane.YES_OPTION;
    // the sides change in one step when the asking player starts the new game (swapSidesAtTable): taking the other
    // seat here now was refused, as the asking player still held it (4 Dec 2026)
    GameModule.getGameModule().getServer().sendToOthers(new CCNUEModule.ReplyCmd(r.id, yes));
  }
  /** A reply to our restart request; true when it was one. */
  boolean onReply(CCNUEModule.ReplyCmd r) {
    Runnable run = pending.remove(r.id); if (run == null) return false;
    SwingUtilities.invokeLater(() -> { if (r.accepted) run.run(); else m.panelFlash(I18n.t("ui.module.declined")); });
    return true;
  }

  /** This computer's player takes the other side (a side held here; solo and hot-seat play both and keep them). */
  void swapMySeat() {
    Side mine = m.mySide(); if (mine == null || m.game == null) return;
    m.claimSide(CCNUEModule.toChoice(m.rosterName(mine.other())));
  }

  void doRestart(boolean swap, boolean asMatch) {
    Game g = m.game; if (g == null) return;
    String scen = m.scenarioName;
    Set<String> o = new TreeSet<>();
    String ai = null; String[] f = m.aiOption(); if (f != null) ai = f[2];
    for (String x : g.options()) if (!x.startsWith("DICE:") && !x.startsWith("AI:") && !x.startsWith(MatchScore.OPTION)) o.add(x);
    if (ai != null) o.add("AI:" + ai);   // the computer takes the side the player leaves
    if (asMatch) {
      Object[] match = MatchScore.parse(g.options());
      boolean secondNow = match != null && (Integer) match[1] == 2;
      String id = Integer.toHexString(g.firstAction().hashCode() & 0x7fffffff);
      // after game 1: the return game, carrying game 1's figures; after a Match: game 1 of a new one
      o.add(secondNow ? MatchScore.option(id, 1, null) : MatchScore.option(match != null ? (String) match[0] : id, 2, GameFigures.of(g)));
    }
    if (swap) {
      if (m.opponentPresent()) m.swapSidesAtTable();   // online: both players change sides in one step
      else swapMySeat();
    }
    if (open != null) { open.dispose(); open = null; }
    AutoLog.end(g);   // this game's log is finished; the new game is logged on its own
    m.startNew(scen, o);
    m.startGame();
    m.showGame();
  }

  // ---------------------------------------------------------------- save and exit

  /** The folder and base name for the game's exports: beside its log, or a new name in the scenario's log folder. */
  File[] exportBase() {
    File log = AutoLog.current;
    if (log != null) return new File[] { log.getParentFile(), LogNames.beside(log, "") };
    Game g = m.game;
    File dir = AutoLog.folder(m.scenarioName);
    String key = CCNUEModule.gameKey(g);
    String name = !key.isEmpty() ? LogNames.name("CCN", g.scenario.code, m.logPlayer(Side.TOP), m.logPlayer(Side.BOTTOM), key)
        : LogNames.name("CCN", g.scenario.code, m.logPlayer(Side.TOP), m.logPlayer(Side.BOTTOM), java.time.LocalDate.now(), LogNames.nextFor(dir, LogNames.stem("CCN", g.scenario.code, m.logPlayer(Side.TOP), m.logPlayer(Side.BOTTOM), java.time.LocalDate.now())));
    File d = new File(dir, name); d.mkdirs();
    return new File[] { d, new File(d, name) };
  }

  void exitDialog() {
    Game g = m.game; if (g == null) return;
    JCheckBox vsav = new JCheckBox(I18n.t("ui.flow.exit.vsav"), true), jpg = new JCheckBox(I18n.t("ui.flow.exit.jpg"), true), blog = new JCheckBox(I18n.t("ui.flow.exit.blog"), true);
    JCheckBox video = new JCheckBox(I18n.t("ui.flow.exit.video"), false); video.setEnabled(false); video.setToolTipText(I18n.t("ui.flow.exit.videoTip"));
    JPanel p = new JPanel(); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    for (JComponent c : new JComponent[] { vsav, jpg, blog, video }) p.add(c);
    p.add(Box.createVerticalStrut(6));
    p.add(new JLabel(I18n.t("ui.flow.exit.where", exportBase()[0].getPath())));
    Object[] opts = { I18n.t("ui.flow.exit.saveExit"), I18n.t("ui.flow.exit.saveOnly"), I18n.t("ui.flow.exit.cancel") };
    int ch = JOptionPane.showOptionDialog(m.holder, p, I18n.t("ui.flow.exit.title"), JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, opts, opts[0]);
    if (ch != 0 && ch != 1) return;
    List<String> done = save(vsav.isSelected(), jpg.isSelected(), blog.isSelected());
    if (!done.isEmpty()) GameModule.getGameModule().warn(I18n.t("ui.flow.saved", String.join(", ", done)));
    if (ch == 0) SwingUtilities.invokeLater(() -> GameModule.getGameModule().getGameState().closeGame());
  }

  /** Save the chosen exports beside the game's log; the files written. */
  List<String> save(boolean vsav, boolean jpg, boolean blog) {
    List<String> out = new ArrayList<>();
    Game g = m.game; if (g == null) return out;
    File base = exportBase()[1];
    String pic = null;
    if (jpg) {
      File f = new File(base.getPath() + ".jpg");
      try { javax.imageio.ImageIO.write(picture(g), "jpg", f); out.add(f.getName()); pic = f.getName(); } catch (Exception e) { GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", f.getName(), String.valueOf(e.getMessage()))); }
    }
    if (blog) {
      File f = new File(base.getPath() + " report.md");
      String md = BattleReport.markdown(g, new String[] { m.shownPlayer(Side.TOP), m.shownPlayer(Side.BOTTOM) }, CCNUEModule.VERSION, pic, java.time.LocalDate.now());
      try { java.nio.file.Files.write(f.toPath(), md.getBytes(java.nio.charset.StandardCharsets.UTF_8)); out.add(f.getName()); } catch (Exception e) { GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", f.getName(), String.valueOf(e.getMessage()))); }
    }
    if (vsav) {   // a finished game's save without the players' passwords (AutoLog.scrub)
      File f = new File(base.getPath() + ".vsav");
      try { GameModule.getGameModule().getGameState().saveGame(f); if (g.phase() == Game.Phase.OVER) AutoLog.scrub(f); out.add(f.getName()); } catch (Exception e) { GameModule.getGameModule().warn(I18n.t("ui.flow.saveFailed", f.getName(), String.valueOf(e.getMessage()))); }
    }
    return out;
  }

  /** The battlefield as it stands, with a band above it naming the battle and the score. */
  BufferedImage picture(Game g) {
    JComponent board = m.panel.board();
    int w = Math.max(400, board.getWidth()), h = Math.max(300, board.getHeight()), band = 44;
    BufferedImage im = new BufferedImage(w, h + band, BufferedImage.TYPE_INT_RGB);
    Graphics2D g2 = im.createGraphics();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g2.setColor(new Color(0x2f3b2a)); g2.fillRect(0, 0, w, band);
    MatchScore.Figures f = GameFigures.of(g);
    String title = I18n.text().scenarioPart(g.scenario, "name") + "  —  " + (f.winner < 0 ? I18n.t("ui.flow.over.draw") : I18n.r(g, new Msg("prompt.wins", f.winner == 0 ? Side.TOP : Side.BOTTOM)))
        + "  " + I18n.side(g, Side.TOP) + " " + f.banners[0] + " – " + f.banners[1] + " " + I18n.side(g, Side.BOTTOM);
    g2.setColor(new Color(0xf3ecd6)); g2.setFont(new Font("SansSerif", Font.BOLD, 18)); g2.drawString(title, 14, 29);
    g2.translate(0, band);
    if (board.getWidth() > 0 && board.getHeight() > 0) board.printAll(g2);
    g2.dispose();
    return im;
  }
}

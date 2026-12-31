// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;
import ccue.vassal.LogNames;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccnue.engine.Game;
import ccnue.engine.Piece;
import ccnue.results.BattleReport;
import ccnue.results.GameFigures;
import ccue.results.MatchScore;
import ccue.results.MatchScore.Tie;
import ccue.ui.EndDialog;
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

  /** The game-over and Match windows: core's (cc-ue-core v0.121.0, moved there from here); this game supplies the host. */
  final ccue.ui.GameOver over = new ccue.ui.GameOver(new Host(null, null));

  /**
   * What core's game-over window asks of this game: the game in play (or the one given, for checks and pictures), its
   * side and player names, its figures and rows, and what Play again, Swap sides and Save and exit do.
   */
  final class Host implements ccue.ui.GameOver.Host, ccue.ui.GameOver.WorstScore {
    final Game fixed; final String[] players;
    Host(Game g, String[] players) { fixed = g; this.players = players; }
    Game g() { return fixed != null ? fixed : m.game; }
    Side side(int i) { return i == 0 ? Side.TOP : Side.BOTTOM; }
    @Override public String text(String key, Object... args) { return I18n.t(key, args); }
    @Override public Component owner() { return m.holder; }
    @Override public String sideName(int i) { return I18n.side(g(), side(i)); }
    @Override public String player(int i) { return players != null ? players[i] : m.shownPlayer(side(i)); }
    @Override public String winsLine(int i) { return I18n.r(g(), new Msg("prompt.wins", side(i))); }
    @Override public String endLine() { return GameFlow.endLine(g()); }
    @Override public int turns() { return (g().turn() + 1) / 2; }
    @Override public int actions() { return g().historySize(); }
    @Override public MatchScore.Figures figures() { return GameFigures.of(g()); }
    @Override public int bannersNeeded() { return g().bannersNeeded(); }
    @Override public boolean hasGuard() { return GameFigures.hasGuard(g()); }
    @Override public List<EndDialog.Row> extraRows() {
      Game g = g(); List<EndDialog.Row> r = new ArrayList<>();
      // Mark, Czarnowo, 18 Nov 2026: the dice rolled and the orders given, side by side
      int[] dice = diceRolled(g);
      r.add(new EndDialog.Row(I18n.t("ui.flow.row.dice"), "" + dice[0], "" + dice[1]));
      // orders used out of those given (Mark, 2 Dec 2026, Rolica v Bernabot [t23.1.340]: "Add Orders used out of
      // (potential) ... to the game over summary"), counted as the film's end card counts them (FilmFigures.orders)
      // Mark, 30 Dec 2026 (Log result prototype): "Bonus combat dice used", above Orders used
      int[] bonus = bonusDice(g);
      if (full()) r.add(new EndDialog.Row(I18n.t("ui.flow.row.bonus"), "" + bonus[0], "" + bonus[1], null, false, I18n.t("ui.flow.row.bonusTip")));
      int[][] ou = ccnue.ui.FilmFigures.orders(g);
      r.add(new EndDialog.Row(I18n.t("ui.flow.row.ordersUsed"), I18n.t("ui.flow.row.ordersUsedVal", ou[1][0], ou[0][0]), I18n.t("ui.flow.row.ordersUsedVal", ou[1][1], ou[0][1]), null, false, I18n.t("ui.flow.row.ordersUsedTip")));
      return r;
    }
    @Override public String note() { return siteLine(g()); }
    @Override public Collection<String> options() { return g().options(); }
    @Override public boolean canStart() { return !CCNUEModule.guest(); }   // the Guest Module never starts a game (core standards)
    @Override public void restart(boolean swap, boolean asMatch) { GameFlow.this.restart(swap, asMatch); }
    @Override public void saveAndExit() { exitDialog(); }
    @Override public boolean tie(Tie t) { return ViewOptions.on(opt(t)); }
    @Override public void setTie(Tie t, boolean on) { ViewOptions.Opt o = opt(t); ViewOptions.setQuiet(o, on); savePref(o, on); TIE_SET.add(o); }
    @Override public boolean withGuard() { return ViewOptions.on(ViewOptions.Opt.MATCH_BY_GUARD); }   // the Guard counted or not (its own choice, Mark 19 Dec 2026)
    // a Match begun before 30 Dec 2026's defaults (12 Days players have some under way) is decided as it was going to be:
    // the old defaults (all on) and the player's old choices
    @Override public boolean tieBefore(Tie t) { return before(opt(t)); }
    @Override public boolean withGuardBefore() { return before(ViewOptions.Opt.MATCH_BY_GUARD); }
    @Override public boolean busy() { return m.panel != null && m.panel.board().busy(); }
    // ---- Log result on commandsandcolors.net and the lead-in (core v0.177.0; Mark, 30 Dec 2026)
    @Override public boolean sitePages() { return full(); }
    @Override public String scenarioPage() { return ccnue.ui.BattleNotes.scenarioUrl(g().scenario); }
    @Override public java.time.LocalDate endDate() { return fixed != null ? null : ccue.results.GameEnd.live(0).date(); }
    @Override public String botName() { return fixed == null && m.aiSide() != null ? m.aiName() : null; }
    @Override public Collection<String> knownNames() {
      List<String> l = new ArrayList<>();
      for (Side s : Side.values()) { String n = players != null ? players[s == Side.TOP ? 0 : 1] : (s == m.aiSide() ? null : m.logPlayer(s)); if (n != null) l.add(n); }
      return l;
    }
    @Override public boolean bothSides() { return botName() == null && players == null && m.logPlayer(Side.TOP) != null && m.logPlayer(Side.TOP).equals(m.logPlayer(Side.BOTTOM)); }
    @Override public double[] dieChances(int side) { return full() ? GameFlow.dieChances(g(), side) : null; }
    @Override public int[] siteFigures() {
      String[] c = g().scenario.catalogue();
      try { return c == null || c[3].isEmpty() ? null : new int[] { Integer.parseInt(c[3]), Integer.parseInt(c[4]), Integer.parseInt(c[5]) }; } catch (RuntimeException e) { return null; }
    }
    @Override public String armyName(int i) { String raw = g().scenario.sideName.get(side(i)); return raw == null ? sideName(i) : I18n.t("army." + raw + ".people").startsWith("army.") ? sideName(i) : I18n.t("army." + raw + ".people"); }
    @Override public int[] worstScore(int side) { return full() ? GameFlow.worstScore(g(), side(side)) : null; }
    @Override public int worstDeficit(int side) { return full() ? GameFlow.worstDeficit(g(), side(side)) : -1; }
    @Override public ccue.ui.GameOver.Finish finish() { return full() ? GameFlow.finish(g()) : null; }
    @Override public String gameKey() { return g().firstAction(); }
  }

  /** The Log result button, Top/Bottom Army, luck share, lead-in and bonus dice row: the full build only, never the 12 Days
   *  alpha (coordinator for Mark, 30 Dec 2026). */
  static boolean full() { try { return !CCNUEModule.alpha(); } catch (RuntimeException e) { return true; } }

  // ---------------------------------------------------------------- game over

  /** A Match's game in its first turn: its tie-breaks told, if they differ from the standard and this player was not asked. */
  void matchBegins() {
    Game g = m.game;
    if (g != null && g.phase() != Game.Phase.OVER && g.historySize() > 0 && !m.replayingLog()) over.matchBegins();
  }

  /** After each action: the game has just ended here (not while a log is stepped through): show the score. */
  void afterAction() {
    Game g = m.game;
    matchBegins();
    if (g == null || g.phase() != Game.Phase.OVER || m.replayingLog()) return;
    m.alphaGameDone();   // the 12 Days: the finished game counts whether or not Score… is pressed (Marc, 22 Dec 2026)
    // once a game, once the battlefield has shown the deciding battle (its dice landed, its blocks fallen, the banner
    // counted): core standard "The board never runs ahead of the game" (Mark, 25 Nov 2026)
    if (!over.gameEnded(g.firstAction() + "#" + g.historySize())) return;
    // the test report is offered when the game is closed, not now (Mark, 6 Dec 2026: "Wait for the close of the game or the module itself")
    if (GameResults.enabled()) SwingUtilities.invokeLater(() -> GameResults.gameOver(m));   // the results service, parked (Mark, 16 Nov 2026)
    // results are posted on commandsandcolors.net as the game's log, saved by itself (Mark, 16 Nov 2026): where it is
    if (m.aiSide() == null && AutoLog.current != null) { java.io.File f = AutoLog.current; SwingUtilities.invokeLater(() -> { AutoLog.flush(); VASSAL.build.GameModule.getGameModule().warn(ccnue.ui.I18n.t("ui.post.gameOver", f.getPath())); }); }
  }

  void showOver() {
    Game g = m.game; if (g == null || g.phase() != Game.Phase.OVER) return;
    over.showOver();
  }

  /** The game-over window's content (players: the names shown for TOP and BOTTOM). */
  EndDialog.Model overModel(Game g, String[] players) { return ccue.ui.GameOver.overModel(new ccue.ui.GameOver(new Host(g, players))); }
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
  /** Each die a side threw for hits, as its chance of a hit (as the game decided for that roll; Leader checks left out):
   *  "Luck better than this share of games" (core v0.177.0). */
  static double[] dieChances(Game g, int side) {
    ccnue.results.CcnResults hooks = new ccnue.results.CcnResults();
    List<String> die = hooks.die();
    List<Double> l = new ArrayList<>();
    for (int i = 0; i < g.rolls.size(); i++) {
      ccue.results.RollInfo x;
      try { x = hooks.roll(g, i); } catch (RuntimeException e) { continue; }
      if ("leader-check".equals(x.purpose) || x.hits < 0) continue;
      if (("TOP".equals(x.side) ? 0 : 1) != side) continue;
      double p = ccue.results.RollInfo.chance(die, x.hitFaces);
      if (Double.isNaN(p)) continue;
      for (int k = 0; k < x.faces.size(); k++) l.add(p);
    }
    double[] d = new double[l.size()];
    for (int i = 0; i < d.length; i++) d[i] = l.get(i);
    return d;
  }

  /** Battle dice added by Command and Tactician cards (each card's "+N" in the dice's reasons), per side (TOP, BOTTOM). */
  static int[] bonusDice(Game g) {
    int[] n = new int[2];
    for (Msg m : g.logMsgs()) {
      switch (m.key) {
        case "log.firesAt": case "log.firesAtAll": case "log.firesAtLeader": case "log.meleeRoll": case "log.meleeRollAll": case "log.strikesFirst": break;
        default: continue;
      }
      Piece by = null;
      for (Object o : m.args) { int id = refId(o); if (id < 0) continue; try { by = g.piece(id); } catch (IllegalArgumentException e) { } break; }
      if (by == null) continue;
      n[by.side == Side.TOP ? 0 : 1] += cardDice(m.args);
    }
    return n;
  }
  static int cardDice(Object[] args) {
    int t = 0;
    for (Object o : args) {
      if (o instanceof Msg) {
        Msg x = (Msg) o;
        if ("why.unitPlus".equals(x.key) && x.args.length > 1 && x.args[1] instanceof Msg.K && x.args[0] instanceof Integer) {
          String k = ((Msg.K) x.args[1]).key;
          if (k.startsWith("card.") || k.startsWith("tac.")) t += (Integer) x.args[0];
        } else t += cardDice(x.args);
      } else if (o instanceof Msg.Join) t += cardDice(((Msg.Join) o).parts.toArray());
    }
    return t;
  }

  /** {s's banners, the other's} at s's worst moment, or null. */
  static int[] worstScore(Game g, Side s) {
    int[] b = new int[2]; int worst = -1; int[] at = null;
    for (Msg m : g.logMsgs()) {
      int k;
      if ("log.gainsBanner".equals(m.key)) k = 1;
      else if ("log.holdsObjective".equals(m.key) || "log.flankClearGained".equals(m.key)) k = 2;
      else continue;
      if (m.args.length <= k || !(m.args[0] instanceof Side) || !(m.args[k] instanceof Integer)) continue;
      b[m.args[0] == Side.TOP ? 0 : 1] = (Integer) m.args[k];
      int mine = b[s == Side.TOP ? 0 : 1], theirs = b[s == Side.TOP ? 1 : 0];
      if (theirs - mine > worst) { worst = theirs - mine; at = new int[] { mine, theirs }; }
    }
    return at;
  }
  /** The most banners side s was behind at any point (from the banner lines of the log), or -1 with none logged. */
  static int worstDeficit(Game g, Side s) {
    int[] b = new int[2]; int worst = -1;
    for (Msg m : g.logMsgs()) {
      int at;
      if ("log.gainsBanner".equals(m.key)) at = 1;
      else if ("log.holdsObjective".equals(m.key) || "log.flankClearGained".equals(m.key)) at = 2;
      else continue;
      if (m.args.length <= at || !(m.args[0] instanceof Side) || !(m.args[at] instanceof Integer)) continue;
      b[m.args[0] == Side.TOP ? 0 : 1] = (Integer) m.args[at];
      int mine = b[s == Side.TOP ? 0 : 1], theirs = b[s == Side.TOP ? 1 : 0];
      worst = Math.max(worst, theirs - mine);
    }
    return worst;
  }

  static final Set<String> NO_RETREAT = new HashSet<>(Arrays.asList("log.cannotRetreat", "log.cannotRetreatHexes", "log.cannotRetreatWhy", "log.squareNoRetreatLoses", "log.leaderNoRetreat"));

  /**
   * How the winning banner came, read from the log's last turn (core v0.177.0; Mark, 30 Dec 2026): three or more banners
   * in the winner's last turn, a unit picked off down to its last block, a unit that could not retreat, objective banners,
   * a Leader lost; and the deciding attack with its chance of scoring the hits it needed. Null: not a banner win.
   */
  static ccue.ui.GameOver.Finish finish(Game g) {
    Side w = g.winner(); if (w == null) return null;
    List<Msg> l = g.logMsgs();
    int end = -1;
    for (int i = l.size() - 1; i >= 0; i--) if (BattleReport.END.contains(l.get(i).key)) { end = i; break; }
    if (end < 0 || !"log.winsWith".equals(l.get(end).key) && !"log.elimWin".equals(l.get(end).key)) return null;
    int turnAt = 0;
    for (int i = end; i >= 0; i--) if ("log.turn".equals(l.get(i).key)) { turnAt = i; break; }
    int inTurn = 0; Msg last = null; int lastAt = -1;
    for (int i = turnAt; i <= end; i++) {
      Msg m = l.get(i);
      if (m.args.length == 0 || m.args[0] != w) continue;
      if ("log.gainsBanner".equals(m.key) || "log.holdsObjective".equals(m.key) || "log.flankClearGained".equals(m.key)) {
        if ("log.gainsBanner".equals(m.key)) inTurn++;
        else if (m.args.length > 2 && m.args[2] instanceof Integer) inTurn++;
        last = m; lastAt = i;
      }
    }
    if (last == null) return null;
    ccue.ui.GameOver.Finish f;
    if (!"log.gainsBanner".equals(last.key)) {
      f = new ccue.ui.GameOver.Finish(ccue.ui.GameOver.Finish.Kind.OBJECTIVE);
      if (last.args.length > 1 && last.args[1] instanceof ccnue.engine.Board.Hex) f.place = I18n.place(g, (ccnue.engine.Board.Hex) last.args[1]);
      return f.place == null ? null : f;
    }
    Msg why = last.args.length > 3 && last.args[3] instanceof Msg ? (Msg) last.args[3] : null;
    if (why != null && "why.objective".equals(why.key) && why.args.length > 0 && why.args[0] instanceof ccnue.engine.Board.Hex) {
      f = new ccue.ui.GameOver.Finish(ccue.ui.GameOver.Finish.Kind.OBJECTIVE);
      f.place = I18n.place(g, (ccnue.engine.Board.Hex) why.args[0]);
      return f;
    }
    Piece lost = null;
    if (why != null) for (Object o : why.args) { int id = refId(o); if (id < 0) continue; try { lost = g.piece(id); } catch (IllegalArgumentException e) { } break; }
    boolean noRetreat = false;
    if (lost != null) for (int i = turnAt; i <= lastAt; i++) {
      Msg m = l.get(i);
      if (NO_RETREAT.contains(m.key) && m.args.length > 0 && refId(m.args[0]) == lost.id) noRetreat = true;
    }
    ccue.ui.GameOver.Finish.Kind k = inTurn >= 3 ? ccue.ui.GameOver.Finish.Kind.STORM
        : lost == null ? ccue.ui.GameOver.Finish.Kind.OTHER
        : lost.isLeader() ? ccue.ui.GameOver.Finish.Kind.LEADER
        : noRetreat ? ccue.ui.GameOver.Finish.Kind.NO_RETREAT
        : lost.lostFrom == 1 ? ccue.ui.GameOver.Finish.Kind.PICKED_OFF : ccue.ui.GameOver.Finish.Kind.OTHER;
    f = new ccue.ui.GameOver.Finish(k);
    f.banners = inTurn;
    if (lost != null) f.unit = lost.isLeader() ? I18n.piece(g, lost) : unitPhrase(g, lost);
    // the deciding attack: the winner's last roll at that unit
    if (lost != null) {
      for (int i = g.rolls.size() - 1; i >= 0; i--) {
        ccnue.engine.Combat.Roll r = g.rolls.get(i);
        if (r.side != w || r.targetId != lost.id || r.title == null || r.title.args.length == 0 || refId(r.title.args[0]) < 0) continue;
        Piece a; try { a = g.piece(refId(r.title.args[0])); } catch (IllegalArgumentException e) { break; }
        if (a.isLeader()) break;
        f.attackers = I18n.t(r.title.key.startsWith("roll.fires") ? "ui.flow.lead.byFire" : "ui.flow.lead.byMelee", unitPhrase(g, a));
        if (!noRetreat && r.hitFaces != null && !r.faces.isEmpty()) {
          int need = lost.isLeader() ? 1 : Math.max(1, lost.lostFrom);
          List<String> die = new ccnue.results.CcnResults().die();
          Set<String> hf = new HashSet<>(); for (Object x : r.hitFaces) hf.add(String.valueOf(x));
          double p = ccue.results.RollInfo.chance(die, hf);
          if (!Double.isNaN(p) && !lost.isLeader()) { double[] d = new double[r.faces.size()]; Arrays.fill(d, p); f.chance = ccue.results.LuckShare.atLeast(d, need); }
        }
        break;
      }
    }
    return f;
  }
  /** A piece named in a message (Msg.P, or a logged At), or -1. */
  static int refId(Object o) { return o instanceof Msg.P ? ((Msg.P) o).id : o instanceof Msg.Ref ? ((Msg.Ref) o).id() : -1; }
  /** "a British Line Infantry unit": the game's formal unit name with its article (Mark, 30 Dec 2026). */
  static String unitPhrase(Game g, Piece p) {
    String n = p.isLeader() || p.type == null ? I18n.piece(g, p) : I18n.t("unitname." + p.nation.name() + "." + p.type.code);   // the formal type, without "unit"
    boolean vowel = !n.isEmpty() && "AEIOUaeiou".indexOf(n.charAt(0)) >= 0;
    return I18n.t(vowel ? "ui.flow.lead.unitAn" : "ui.flow.lead.unit", n);
  }

  /** The log's closing line (who won and how), in the player's language, or null. */
  static String endLine(Game g) {
    List<Msg> l = g.logMsgs();
    for (int i = l.size() - 1; i >= 0; i--) if (BattleReport.END.contains(l.get(i).key)) return I18n.r(g, l.get(i));
    return null;
  }
  /** The score rows in the Match tie-breaks' order (core's), in this game's words. */
  static List<EndDialog.Row> scoreRows(MatchScore.Figures f, int target, boolean guard) {
    return ccue.ui.GameOver.scoreRows(new ccue.ui.GameOver(new ccue.ui.GameOver.Host() {
      @Override public String text(String key, Object... args) { return I18n.t(key, args); }
      @Override public Component owner() { return null; }
      @Override public String sideName(int side) { return ""; }
      @Override public String player(int side) { return null; }
      @Override public String winsLine(int side) { return ""; }
      @Override public int turns() { return 0; }
      @Override public int actions() { return 0; }
      @Override public MatchScore.Figures figures() { return f; }
      @Override public int bannersNeeded() { return target; }
      @Override public Collection<String> options() { return Collections.emptyList(); }
      @Override public void restart(boolean swap, boolean asMatch) { }
      @Override public void saveAndExit() { }
      @Override public boolean tie(Tie t) { return false; }
      @Override public void setTie(Tie t, boolean on) { }
    }), f, target, guard);
  }

  // ---------------------------------------------------------------- Match over

  static ViewOptions.Opt opt(Tie t) {
    switch (t) { case LUCK: return ViewOptions.Opt.MATCH_BY_LUCK; case OBJECTIVES: return ViewOptions.Opt.MATCH_BY_OBJECTIVES; case LEADERS: return ViewOptions.Opt.MATCH_BY_LEADERS; default: return ViewOptions.Opt.MATCH_BY_BLOCKS; }
  }

  void showMatch() {
    Game g = m.game; if (g == null || g.phase() != Game.Phase.OVER) return;
    over.showMatch();   // player A held TOP in game 1 and holds BOTTOM now
  }

  /** The Match-over window: game 1 and game 2 (this one, the players having changed sides). */
  EndDialog.Model matchModel(Game g, MatchScore.Figures g1, MatchScore.Figures g2, String nameA, String nameB) {
    return ccue.ui.GameOver.matchModel(new ccue.ui.GameOver(new Host(g, null)), g1, g2, nameA, nameB);
  }
  /** Tie-breaks ticked or unticked in a Match window this session. */
  private static final Set<ViewOptions.Opt> TIE_SET = EnumSet.noneOf(ViewOptions.Opt.class);
  /** A tie-break in a Match begun before the defaults of 30 Dec 2026: ticked in its window this session, else the choice saved
   *  then (under the old name MATCH_TB_..., which Vassal keeps), or on where none was. */
  static boolean before(ViewOptions.Opt o) { return TIE_SET.contains(o) ? ViewOptions.on(o) : !"false".equals(stored(o)); }
  /** The choice saved by a build before 30 Dec 2026, or null. Vassal saves every setting at its first save, so new defaults
   *  reach a player only under a new name: MATCH_BY_ since then, MATCH_TB_ before. */
  static String stored(ViewOptions.Opt o) {
    try { return GameModule.getGameModule().getPrefs().getStoredValue("ccnue." + o.name().replace("MATCH_BY_", "MATCH_TB_")); } catch (RuntimeException e) { return null; }
  }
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
    String tag = asMatch ? over.matchTag() : "";   // the starter's tie-breaks, for both players (Mark, 30 Dec 2026)
    if (CCNUEModule.guest()) { m.panelFlash(I18n.t("ui.guest.cannotStart")); return; }   // the Guest Module starts no game
    if (m.opponentPresent()) {   // both clients change seats; the opponent agrees first
      String id = CCNUEModule.REQ + "-x" + (++m.requestSeq) + tag;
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
    if ("MATCH".equals(r.payload)) q = over.askMatch(q, r.id);   // tie-breaks that differ from the standard, told before the start (Mark, 30 Dec 2026)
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
    for (String x : g.options()) if (!x.startsWith("DICE:") && !x.startsWith("AI:") && !x.startsWith(MatchScore.OPTION)
        && !x.equals(ccnue.engine.HiddenHands.OPTION) && !x.equals(ccnue.engine.HiddenHands.ROLLS) && !x.startsWith(ccnue.engine.HiddenHands.TAC_OPTION + ":")) o.add(x);   // (hidden hands: the new game asks again, for decks of its own)
    if (ai != null) o.add("AI:" + ai);   // the computer takes the side the player leaves
    if (asMatch)   // after game 1: the return game, carrying game 1's figures; after a Match: game 1 of a new one
      o.add(over.nextMatchOption(Integer.toHexString(g.firstAction().hashCode() & 0x7fffffff), GameFigures.of(g)));
    if (swap) {
      if (m.opponentPresent()) m.swapSidesAtTable();   // online: both players change sides in one step
      else swapMySeat();
    }
    over.close();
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

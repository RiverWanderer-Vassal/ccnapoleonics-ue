// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccue.engine.Side;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.*;
import javax.swing.border.*;

/**
 * The First battle path (Mark, 13 Dec 2026: "full release ... it's a beast, so I think players need an 'easy in'"; he
 * chose the First battle path): the Start Screen's <b>Start here</b> opens three steps to a first battle against
 * Bernabot (the rules lessons, the module course, then a small even battle from the base game), and that battle shows a
 * hint for each step of the player's turn in a small window of its own beside the game (never in the prompt area: the
 * battlefield keeps its size, core "Steady battlefield"). Both end once the player has finished a battle against
 * Bernabot. Players who chose the v4 or v5 look are never shown Start here (Mark, 13 Dec 2026: v4 players "not notice a
 * thing"). Possibly core later (docs/seeding.md): the steps and the hint window are game-neutral, the game supplies the
 * starter scenarios and the words.
 */
public final class FirstBattle {
  private FirstBattle() {}

  /** The starter battles: base game, five or six banners, even on commandsandcolors.net (Balance High, hundreds of
   *  games each), no special rules beyond Roliça's turn-start banner. Roliça (French First Position) is the base game's
   *  first scenario. */
  public static final List<String> STARTERS = Collections.unmodifiableList(Arrays.asList("B001", "B004", "B007", "B010"));
  /** The rules lessons step 1 counts as done (the first five of the rules course). */
  static final List<String> RULES_LESSONS = Arrays.asList("base-01", "base-02", "base-03", "base-04", "base-05");

  // core ccue.ui.StartHere (v0.146.0) holds the Start here window, the gold frame and the hint window, from this class
  /** What the Start here window needs from the module. */
  public static final class Host {
    /** The player said they know the board game (Quick setup): the module course is suggested first, not the rules. */
    public boolean knowsBoardGame;
    /** The lessons finished (ids). */
    public Set<String> lessonsDone = Collections.emptySet();
    /** The scenarios the module has (texts), to name the starters. */
    public List<String> scenarioTexts = Collections.emptyList();
    public java.util.function.Consumer<String> openCourse = c -> { };   // "base" (the rules) or "module", started at its first lesson not done
    /** Open the scenario browser on this starter, a side at random, against Bernabot. */
    public Consumer<String> play = c -> { };
    public BooleanSupplier hintsOn = () -> true;
    public Consumer<Boolean> setHints = v -> { };
    /** "Don't show Start here again". */
    public Runnable never = () -> { };
  }

  static JDialog open;

  static boolean rulesDone(Set<String> done) { return done.containsAll(RULES_LESSONS); }
  /** The module course is done when all its lessons are (one lesson done ticked it, 0.1.378). */
  static boolean moduleDone(Set<String> done) {
    List<String> moduleLessons = new ArrayList<>(); for (ccnue.lessons.Lesson l : LessonGame.library()) if ("module".equals(l.course)) moduleLessons.add(l.id);
    return !moduleLessons.isEmpty() && done.containsAll(moduleLessons);
  }
  /** The step suggested for this player (1 to 3), as the Start Screen's "Start here · step N of 3" says: the module
   *  course for those who know the board game, else the rules; the battle once both are done. */
  public static int suggested(Set<String> done, boolean knowsBoardGame) {
    return ccue.ui.StartHere.suggested(rulesDone(done), moduleDone(done), knowsBoardGame);
  }
  /** The Start Screen's Start here button framed in gold (core StartHere.goldFrame). */
  public static final Color GOLD = ccue.ui.StartHere.GOLD;
  public static void goldFrame(Container page, String label) { ccue.ui.StartHere.goldFrame(page, label); }

  /** The Start here window (one at a time). */
  public static void show(Window owner, Host h) {
    ccue.ui.StartHere.Host c = new ccue.ui.StartHere.Host();
    c.words = I18n::t; c.knowsBoardGame = h.knowsBoardGame; c.rulesDone = rulesDone(h.lessonsDone); c.moduleDone = moduleDone(h.lessonsDone);
    List<ccue.ui.StartHere.Starter> st = new ArrayList<>();
    for (Scenario s : starters(h.scenarioTexts)) st.add(new ccue.ui.StartHere.Starter(s.code, "<html><b>" + ScenarioBrowser.name(s) + "</b> &nbsp;·&nbsp; " + I18n.t("ui.first.scenario", s.banners) + "</html>"));
    c.starters = st; c.openCourse = h.openCourse; c.play = h.play; c.hintsOn = h.hintsOn; c.setHints = h.setHints; c.never = h.never; c.windowKey = "ccn.firstBattle";
    open = ccue.ui.StartHere.show(owner, c);
  }

  /** The starter scenarios the module has, in STARTERS' order. */
  public static List<Scenario> starters(List<String> texts) {
    Map<String, Scenario> by = new HashMap<>();
    for (String t : texts) { try { Scenario s = Scenario.parse(t); if (STARTERS.contains(s.code)) by.putIfAbsent(s.code, s); } catch (RuntimeException ignored) { } }
    List<Scenario> l = new ArrayList<>(); for (String c : STARTERS) if (by.containsKey(c)) l.add(by.get(c));
    return l;
  }

  // ------------------------------------------------------------------ the hints in the first battles (core StartHere.Hints)

  /** The hint for the step the game is at, as this screen's player sees it: the goal, then what to do now. */
  public static String text(Game g, Side me) {
    Decision d = g.decision();
    String now;
    if (g.phase() == Game.Phase.OVER || d != null && d.kind == Decision.Kind.GAME_OVER) now = I18n.t("ui.first.hint.OVER");
    else if (d == null || me == null || d.side != me) now = I18n.t("ui.first.hint.WAIT");
    else {
      String k = "ui.first.hint." + d.kind.name();
      now = I18n.has(k) ? I18n.t(k) : I18n.t("ui.first.hint.OTHER");
    }
    return "<span style='color:#6b5a37'>" + I18n.t("ui.first.goal", g.scenario.banners) + "</span><br><br>" + now;
  }

  static ccue.ui.StartHere.Hints current;
  /**
   * Called five times a second by the module: opens the hint window when a battle against Bernabot is on screen, the
   * player has not finished one yet and hints are on; once a game, so Hide keeps it closed for that game. It follows
   * the game by its first action, not the object (the module rebuilds its Game at every action, Back and Reset).
   */
  public static void watch(Window owner, Game g, Side me, boolean againstBernabot, boolean wanted, Runnable onOver, Runnable stopAll) {
    if (!wanted || g == null || !againstBernabot || me == null || owner == null || !owner.isShowing()) return;
    if (current != null || lastGame != null && same(g, lastGame)) return;   // Hide keeps it closed for this game, rebuilt or not
    lastGame = g;
    Game[] forGame = { g };
    ccue.ui.StartHere.Hints[] h = new ccue.ui.StartHere.Hints[1];
    h[0] = new ccue.ui.StartHere.Hints(owner, I18n::t, () -> {
      Game now = currentGame == null ? null : currentGame.get();
      if (now == null || forGame[0] != null && !same(now, forGame[0])) return null;
      forGame[0] = now;
      return text(now, mySide == null ? null : mySide.get());
    }, () -> forGame[0] != null && forGame[0].phase() == Game.Phase.OVER, onOver, stopAll, "ccn.battleLog", () -> { if (current == h[0]) current = null; });
    current = h[0];
    current.start();
  }
  static Game lastGame;
  /**
   * The same game: the same object, or a rebuild of it (the same scenario and first action; a set-out game and the
   * game started from it count as one).
   */
  static boolean same(Game a, Game b) {
    if (a == b) return true;
    if (a == null || b == null || a.scenario == null || b.scenario == null || !a.scenario.name.equals(b.scenario.name)) return false;
    String fa = a.firstAction(), fb = b.firstAction();
    return fa.isEmpty() || fb.isEmpty() || fa.equals(fb);
  }
  /** The module's game and side, for the hint window to follow. */
  public static Supplier<Game> currentGame; public static Supplier<Side> mySide;
  /** Closes the hint window (the module closing, hints switched off). */
  public static void closeHints() { if (current != null) current.close(); }
}

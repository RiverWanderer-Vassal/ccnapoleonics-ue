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

  static final Color INK = new Color(0x2b2418), PAPER = new Color(0xf8f3e4), LINE = new Color(0xc9b88f), BROWN = new Color(0x6b5a37),
      DONE = new Color(0x2e6b2e), TINT = new Color(0xf0e6c8);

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
    return knowsBoardGame || rulesDone(done) ? (moduleDone(done) ? 3 : 2) : 1;
  }
  /** The Start Screen's Start here button framed in gold (Mark, 15 Dec 2026: "gold then"): a frame round the button,
   *  the button's own face untouched (a border of its own changes the Mac's button). Possibly core: a highlighted verb. */
  public static final Color GOLD = new Color(0xe8c870);
  public static void goldFrame(Container page, String label) {
    JButton b = findButton(page, label);
    if (b == null || b.getParent() == null || "first.gold".equals(b.getParent().getName())) return;
    Container row = b.getParent(); int at = -1;
    for (int i = 0; i < row.getComponentCount(); i++) if (row.getComponent(i) == b) at = i;
    JPanel frame = new JPanel(new BorderLayout()) {
      @Override protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(GOLD); g2.setStroke(new BasicStroke(3f));
        g2.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, 12, 12); g2.dispose();
      }
    };
    frame.setName("first.gold"); frame.setOpaque(false); frame.setBorder(new EmptyBorder(4, 4, 4, 4));
    row.remove(b); frame.add(b); row.add(frame, at);
    row.revalidate(); row.repaint();
  }
  static JButton findButton(Container c, String label) {
    for (Component k : c.getComponents()) {
      if (k instanceof JButton && label.equals(((JButton) k).getText())) return (JButton) k;
      if (k instanceof Container) { JButton b = findButton((Container) k, label); if (b != null) return b; }
    }
    return null;
  }

  /** The Start here window (one at a time). */
  public static void show(Window owner, Host h) {
    if (open != null && open.isDisplayable()) { open.toFront(); return; }
    JDialog d = new JDialog(owner, I18n.t("ui.first.title"), Dialog.ModalityType.MODELESS);
    open = d;
    JPanel root = new JPanel(); root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
    root.setBackground(PAPER); root.setBorder(new EmptyBorder(16, 20, 14, 20));
    root.add(text("<b style='font-size:15pt'>" + I18n.t("ui.first.title") + "</b><br>" + I18n.t("ui.first.intro"), 640));
    root.add(Box.createVerticalStrut(10));
    // every way on closes this window first: left open, it sat over the Start Screen that the module course points at,
    // with the course's outline drawn over it and the About page opening hidden behind it (Mark, 13 Dec 2026)
    boolean rulesDone = rulesDone(h.lessonsDone), moduleDone = moduleDone(h.lessonsDone);
    int suggest = suggested(h.lessonsDone, h.knowsBoardGame);
    root.add(step(I18n.t("ui.first.step1"), I18n.t("ui.first.step1Text"), rulesDone, suggest == 1, button(I18n.t("ui.first.startRules"), () -> { d.dispose(); h.openCourse.accept("base"); })));
    root.add(Box.createVerticalStrut(8));
    root.add(step(I18n.t("ui.first.step2"), I18n.t("ui.first.step2Text"), moduleDone, suggest == 2, button(I18n.t("ui.first.startModule"), () -> { d.dispose(); h.openCourse.accept("module"); })));
    root.add(Box.createVerticalStrut(8));
    JPanel battles = new JPanel(new GridLayout(0, 1, 0, 4)); battles.setOpaque(false);
    for (Scenario s : starters(h.scenarioTexts)) {
      String label = "<html><b>" + ScenarioBrowser.name(s) + "</b> &nbsp;·&nbsp; " + I18n.t("ui.first.scenario", s.banners) + "</html>";
      JButton b = button(label, () -> { d.dispose(); h.play.accept(s.code); });
      b.setName("first.play." + s.code); b.setHorizontalAlignment(SwingConstants.LEFT);
      battles.add(b);
    }
    root.add(step(I18n.t("ui.first.step3"), I18n.t("ui.first.step3Text"), false, suggest == 3, battles));
    root.add(Box.createVerticalStrut(10));
    JCheckBox hints = new JCheckBox(I18n.t("ui.first.hints"), h.hintsOn.getAsBoolean()); hints.setOpaque(false);
    hints.addActionListener(e -> h.setHints.accept(hints.isSelected()));
    JPanel foot = new JPanel(new BorderLayout(10, 0)); foot.setOpaque(false); foot.setAlignmentX(0f);
    JPanel left = new JPanel(new GridLayout(0, 1)); left.setOpaque(false); left.add(hints);
    JCheckBox never = new JCheckBox(I18n.t("ui.first.never")); never.setOpaque(false);
    never.addActionListener(e -> { if (never.isSelected()) h.never.run(); });
    left.add(never);
    foot.add(left, BorderLayout.CENTER);
    JButton close = button(I18n.t("ui.first.close"), d::dispose);
    JPanel cp = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0)); cp.setOpaque(false); cp.add(close);
    foot.add(cp, BorderLayout.EAST);
    root.add(foot);
    d.setContentPane(root); d.getRootPane().setDefaultButton(close);
    d.pack(); d.setResizable(false); d.setLocationRelativeTo(owner);
    ccue.ui.OneWindow.track("ccn.firstBattle", d);
    d.setVisible(true);
  }

  /** The starter scenarios the module has, in STARTERS' order. */
  public static List<Scenario> starters(List<String> texts) {
    Map<String, Scenario> by = new HashMap<>();
    for (String t : texts) { try { Scenario s = Scenario.parse(t); if (STARTERS.contains(s.code)) by.putIfAbsent(s.code, s); } catch (RuntimeException ignored) { } }
    List<Scenario> l = new ArrayList<>(); for (String c : STARTERS) if (by.containsKey(c)) l.add(by.get(c));
    return l;
  }

  static JComponent step(String head, String body, boolean done, boolean suggested, JComponent action) {
    JPanel p = new JPanel(new BorderLayout(0, 6)); p.setAlignmentX(0f);
    p.setBackground(suggested ? TINT : PAPER);
    p.setBorder(new CompoundBorder(new LineBorder(suggested ? BROWN : LINE, suggested ? 2 : 1, true), new EmptyBorder(8, 12, 10, 12)));
    String tag = done ? " &nbsp;<span style='color:#2e6b2e'>✓ " + I18n.t("ui.first.done") + "</span>"
        : suggested ? " &nbsp;<span style='color:#6b5a37'>" + I18n.t("ui.first.suggested") + "</span>" : "";
    p.add(text("<b style='font-size:12pt'>" + head + "</b>" + tag + "<br>" + body, 470), BorderLayout.NORTH);
    JPanel a = new JPanel(new BorderLayout()); a.setOpaque(false); a.add(action, action instanceof JPanel ? BorderLayout.CENTER : BorderLayout.WEST);
    p.add(a, BorderLayout.CENTER);
    p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height));
    return p;
  }
  static JLabel text(String html, int width) {
    JLabel l = new JLabel("<html><body style='width:" + width + "px'>" + html + "</body></html>");
    l.setForeground(INK); l.setAlignmentX(0f);
    return l;
  }
  static JButton button(String label, Runnable r) {
    JButton b = new ccue.ui.ReadableButton(label); b.setFocusable(true);
    b.addActionListener(e -> r.run());
    return b;
  }

  // ------------------------------------------------------------------ the hints in the first battles

  /**
   * The hint window of a battle against Bernabot (until the player has finished one): a short, narrow window at the
   * screen's right edge, kept in front, telling what this step of the turn asks and how to do it in the module. It
   * follows the game by itself (five times a second) and closes when the game is no longer shown.
   */
  public static final class Hints {
    final JDialog win; final JLabel body = new JLabel(); final Supplier<Game> game; final Supplier<Side> mySide;
    final javax.swing.Timer timer; final Runnable onOver; String shown; Game forGame; boolean overTold;

    Hints(Window owner, Supplier<Game> game, Supplier<Side> mySide, Runnable onOver, Runnable stopAll) {
      this.game = game; this.mySide = mySide; this.onOver = onOver;
      win = new JDialog(owner, I18n.t("ui.first.hintsTitle"), Dialog.ModalityType.MODELESS);
      win.setFocusableWindowState(false);   // never takes the keyboard from the game; kept in front of it by follow()
      JPanel root = new JPanel(new BorderLayout(0, 8)); root.setBackground(PAPER); root.setBorder(new EmptyBorder(10, 12, 10, 12));
      body.setForeground(INK); body.setVerticalAlignment(SwingConstants.TOP);
      root.add(body, BorderLayout.CENTER);
      JPanel bp = new JPanel(new GridLayout(0, 1, 0, 4)); bp.setOpaque(false);   // stacked: the window fits the battle log's width
      bp.add(button(I18n.t("ui.first.hide"), this::close));
      bp.add(button(I18n.t("ui.first.stop"), () -> { stopAll.run(); close(); }));
      root.add(bp, BorderLayout.SOUTH);
      win.setContentPane(root);
      timer = new javax.swing.Timer(200, e -> follow());
    }
    void close() { timer.stop(); win.dispose(); if (current == this) current = null; }
    void follow() {
      Game g = game.get();
      // the module rebuilds its Game object at every action, Back and Reset (a replay of the history), so the window
      // follows the game by its first action, not the object: the hints had closed at the first card raised (Mark's
      // iMac walk, 14 Dec 2026)
      if (g == null || forGame != null && !same(g, forGame) || owner() == null || !owner().isShowing()) { close(); return; }
      forGame = g;
      // in front of its game window while that window is the active one, and only then: on the Mac a click on the game
      // window raised it over this non-focusable window, which then stayed hidden behind it (Mark's iMac walk, 14 Dec
      // 2026); never over another program or another of the module's windows (13 Dec 2026)
      boolean front = owner().isActive();
      if (win.isAlwaysOnTop() != front) win.setAlwaysOnTop(front);
      String t = text(g, mySide.get());
      if (g.phase() == Game.Phase.OVER && !overTold) { overTold = true; onOver.run(); }
      if (t.equals(shown)) return;
      shown = t;
      // over the lower part of the battle log, as wide as it: off the battlefield, the prompt, the cards in play and the
      // player bars (Mark, 13 Dec 2026: no window may cover another); the screen's right edge when there is no log
      Component logPane = find(owner(), "ccn.battleLog");
      Rectangle lr = logPane != null && logPane.isShowing() ? new Rectangle(logPane.getLocationOnScreen(), logPane.getSize()) : null;
      int textW = lr != null ? Math.max(150, lr.width - 64) : 290;   // the window no wider than the log
      body.setText("<html><body style='width:" + textW + "px;font-size:12px'>" + t + "</body></html>");
      win.pack();
      boolean moved = placedAt != null && !placedAt.equals(win.getLocation());   // the player moved it: it stays there
      if (!win.isVisible() || !moved) {
        Rectangle scr = owner().getGraphicsConfiguration().getBounds();
        Point at = lr != null ? new Point(lr.x + lr.width - win.getWidth(), lr.y + lr.height - win.getHeight() - 4)
            : new Point(scr.x + scr.width - win.getWidth() - 12, scr.y + 110);
        win.setLocation(at); placedAt = win.getLocation();
        if (!win.isVisible()) win.setVisible(true);
      }
    }
    Point placedAt;
    static Component find(Container c, String name) {
      if (c == null) return null;
      for (Component k : c.getComponents()) { if (name.equals(k.getName())) return k; if (k instanceof Container) { Component f = find((Container) k, name); if (f != null) return f; } }
      return null;
    }
    Window owner() { return win.getOwner(); }
  }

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

  static Hints current;
  /**
   * Called five times a second by the module: opens the hint window when a battle against Bernabot is on screen, the
   * player has not finished one yet and hints are on; once a game, so Hide keeps it closed for that game.
   */
  public static void watch(Window owner, Game g, Side me, boolean againstBernabot, boolean wanted, Runnable onOver, Runnable stopAll) {
    if (!wanted || g == null || !againstBernabot || me == null || owner == null || !owner.isShowing()) return;
    if (current != null || lastGame != null && same(g, lastGame)) return;   // Hide keeps it closed for this game, rebuilt or not
    lastGame = g;
    current = new Hints(owner, () -> currentGame == null ? null : currentGame.get(), () -> mySide == null ? null : mySide.get(), onOver, stopAll);
    current.forGame = g;
    current.timer.start();
    current.follow();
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

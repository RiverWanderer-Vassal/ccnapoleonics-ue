// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.ui.Coach;

import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.lessons.Lesson;
import ccue.engine.Side;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.border.*;

/**
 * A lesson of the tutorial in its own window (Mark, 12 Nov 2026): the battlefield as in a game, with the coach beside it.
 * The coach gives each step; the player's actions are checked against it (anything else is refused with the step's
 * text); the other side answers by a fixed policy. Then "Try it yourself" with a goal. Nothing is logged or saved, and
 * the lesson ends with its try: there is no going on with it as a game (Guest Module rules, ccancients-ue #20).
 */
public final class LessonWindow implements Controller {
  final LessonGame lg; final Consumer<String> onFinished;
  /** The lesson's battlefield (null in the module course: the coach stands beside the module's own windows). */
  final Window win; final GamePanel panel;
  final JButton hintBtn = button(I18n.t("ui.coach.hint"));
  /** The hints shown in this try. */
  final List<String> hintsShown = new ArrayList<>();
  /** Keeps a display option as the player's own setting for every game (a step's "keep:"): set by the module. */
  public static java.util.function.BiConsumer<ViewOptions.Opt, Boolean> keeper;
  /** The tick box of a step's "keep:" option: the battlefield shows it at once, and it is kept for every game. */
  final JCheckBox keepBox = new JCheckBox();
  ViewOptions.Opt keepOpt;
  /** "keep: HOVER_PIECES": the hover pop-up over pieces, one choice of three (Full, Summary, None: the module's own
   *  setting, Display… and Settings), shown at once and kept for every game (Mark, 22 Dec 2026: "help to disable this or
   *  just summarise"). */
  static final String[] HOVER = { "FULL", "SUMMARY", "NONE" };
  final JRadioButton[] hoverChoice = new JRadioButton[3];
  final JPanel hoverBox = new JPanel();
  final JCheckBox summaryTick = new JCheckBox();   // core v0.224.0 (the full build)
  boolean hoverStep;
  /** Keeps the hover choice (FULL, SUMMARY or NONE) for every game: set by the module. */
  public static Consumer<String> hoverKeeper;
  /** The hover choice now: 0 Full, 1 Summary, 2 None. */
  static int hoverNow() { return ccue.ui.HoverLevel.of(ViewOptions.on(ViewOptions.Opt.TOOLTIPS), ViewOptions.on(ViewOptions.Opt.HOVER_MINIMAL)).ordinal(); }   // core HoverLevel: 0 Full, 1 Summary, 2 None
  /** What the module shows when a step asks for it ("open: start", "browser", "setup"...): set by the module. */
  public static Consumer<String> opener;
  /** Stops listening to the module's signals (the window closed). */
  Runnable unlisten;
  /** A key's words for the coach: its text, with any "{0}" and what follows matched as "anything". */
  static String words(String key) {
    String t = I18n.t(key); int b = t.indexOf('{');
    return b < 0 ? t : t.substring(0, b).trim() + "*";
  }
  /** A wait pattern's words: "click:key:ui.x" -> "click:" + the words of ui.x; "key:F5" (a key) is left as it is. */
  static String waitWords(String p) {
    int k = p.indexOf("key:ui."); if (k < 0) k = p.indexOf("key:start."); if (k < 0) k = p.indexOf("key:setup.");
    if (k < 0) return p;
    return p.substring(0, k) + words(p.substring(k + 4));
  }
  final JLabel head = new JLabel(), stepNo = new JLabel();
  final JEditorPane text = new JEditorPane("text/html", "");
  final JButton back = button(I18n.t("ui.lessons.back"));
  final JButton next = button(I18n.t("ui.lessons.next")), restartStep = button(I18n.t("ui.lessons.restartStep")), restartLesson = button(I18n.t("ui.lessons.restartLesson")),
    tryAgain = button(I18n.t("ui.lessons.tryAgain")), finish = button(I18n.t("ui.lessons.finish")), close = button(I18n.t("ui.lessons.close"));
  /** The try's outcome on show: 0 under way, 1 the goal met, 2 the turn over without it. */
  int outcome;

  static JButton button(String t) { JButton b = new ccue.ui.ReadableButton(t); b.setFocusable(true); return b; }

  public LessonWindow(Window owner, Lesson l, Consumer<String> onFinished) {
    this.lg = new LessonGame(l); this.onFinished = onFinished;
    lg.resolveWait = LessonWindow::waitWords;
    String title = I18n.t("ui.lessons.title") + " — " + l.title;
    // a lesson with its own battlefield is a window of its own, with Maximise on every system (a dialog has only Close on
    // Windows; Marc Gliddon, alpha, issue 165; Mark, 23 Dec 2026: "ok with that first type having maximise. As long as the
    // window estate is utilised"): it closes with the module's window, as the dialog did. The module course's coach stays a
    // narrow dialog beside the module's own windows.
    if (l.inModule()) win = new JDialog(owner, title, Dialog.ModalityType.MODELESS);
    else {
      JFrame f = new JFrame(title, owner != null ? owner.getGraphicsConfiguration() : null);
      if (owner != null && !owner.getIconImages().isEmpty()) f.setIconImages(owner.getIconImages());
      if (owner != null) {
        java.awt.event.WindowAdapter ownerGone = new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { f.dispose(); } };
        owner.addWindowListener(ownerGone);
        f.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { owner.removeWindowListener(ownerGone); } });
      }
      win = f;
    }
    // the title bar's close ends the lesson as Close does (it only hid it: the lesson list stayed away)
    if (win instanceof JDialog) ((JDialog) win).setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE); else ((JFrame) win).setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    panel = l.inModule() ? null : new GamePanel(this);
    JPanel coach = new JPanel(new BorderLayout(0, 8));
    coach.setBackground(new Color(0xfbf6e8)); coach.setBorder(new CompoundBorder(new MatteBorder(0, 2, 0, 0, new Color(0xc9a640)), new EmptyBorder(12, 14, 12, 14)));
    coach.setPreferredSize(new Dimension(340, 600));
    this.coach = coach; setHead();
    JPanel top = new JPanel(new BorderLayout(0, 6)); top.setOpaque(false); top.add(head, BorderLayout.NORTH); top.add(stepNo, BorderLayout.SOUTH);
    stepNo.setForeground(new Color(0x6b5a37));
    text.setEditable(false); text.setOpaque(false); text.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    text.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
    JScrollPane sp = new JScrollPane(text); sp.setBorder(null); sp.setOpaque(false); sp.getViewport().setOpaque(false);
    JPanel buttons = new JPanel(); buttons.setLayout(new BoxLayout(buttons, BoxLayout.Y_AXIS)); buttons.setOpaque(false);   // hidden buttons take no room
    // Feedback… (cc-ue-core Feedback; Mark, 23 Nov 2026: "in tutorials ... have the comment button for feedback - via github issues")
    JButton feedback = ccue.vassal.Feedback.button(ccue.vassal.Feedback.TUTORIAL, this::where);
    feedbackKey(feedback); this.feedback = feedback;
    keepBox.setOpaque(false); keepBox.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13)); keepBox.setVisible(false);
    keepBox.setAlignmentX(Component.LEFT_ALIGNMENT); buttons.add(keepBox); buttons.add(Box.createVerticalStrut(6));
    hoverBox.setLayout(new BoxLayout(hoverBox, BoxLayout.Y_AXIS)); hoverBox.setOpaque(false); hoverBox.setVisible(false);
    hoverBox.setAlignmentX(Component.LEFT_ALIGNMENT);
    JLabel hoverHead = new JLabel(I18n.t("ui.unitDetails.label")); hoverHead.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13)); hoverBox.add(hoverHead);
    ButtonGroup hg = new ButtonGroup();
    for (int i = 0; i < 3; i++) {
      final int k = i; JRadioButton rb = new JRadioButton(I18n.t("ui.unitDetails." + (i == 0 ? "HOVER" : i == 1 ? "SHIFT" : "OFF")));   // Unit details (core UnitDetails) rb.setOpaque(false); rb.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
      hg.add(rb); hoverChoice[i] = rb;
      rb.addActionListener(e -> {
        ViewOptions.setQuiet(ViewOptions.Opt.TOOLTIPS, k != 2); ViewOptions.setQuiet(ViewOptions.Opt.HOVER_MINIMAL, k == 1);
        if (hoverKeeper != null) hoverKeeper.accept(HOVER[k]);
        if (panel != null) panel.refresh();
      });
    }
    if (ViewOptions.unitSummary) {   // core v0.224.0: one tick, Unit summary on hover (the full build)
      hoverHead.setText(I18n.t("ui.unitDetails.summary")); hoverHead.setToolTipText(ccue.ui.Tip.wrap(I18n.t("ui.unitDetails.summaryTip")));
      summaryTick.setOpaque(false); summaryTick.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13)); summaryTick.setText(I18n.t("ui.unitDetails.summary"));
      summaryTick.addActionListener(e -> { if (hoverKeeper != null) hoverKeeper.accept(summaryTick.isSelected() ? "SUMMARY" : "NONE"); else ViewOptions.setUnitSummary(summaryTick.isSelected()); if (panel != null) panel.refresh(); });
      hoverHead.setVisible(false); hoverBox.add(summaryTick);
    } else { hoverBox.add(hoverChoice[1]); hoverBox.add(hoverChoice[0]); hoverBox.add(hoverChoice[2]); }   // With Shift key first
    hoverBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, hoverBox.getPreferredSize().height));
    buttons.add(hoverBox); buttons.add(Box.createVerticalStrut(6));
    keepBox.addActionListener(e -> {
      if (keepOpt == null) return;
      boolean v = keepBox.isSelected(); ViewOptions.setQuiet(keepOpt, v);
      if (keeper != null) keeper.accept(keepOpt, v);
      if (panel != null) panel.refresh();
      Coach.signal("option:" + keepOpt.name() + (v ? ":on" : ":off"));
    });
    for (JButton b : new JButton[] { next, hintBtn, tryAgain, finish, back, restartStep, restartLesson, close, feedback }) {
      b.setAlignmentX(Component.LEFT_ALIGNMENT); b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30)); buttons.add(b); buttons.add(Box.createVerticalStrut(6)); coachButtons.add(b);
    }
    coach.add(top, BorderLayout.NORTH); coach.add(sp, BorderLayout.CENTER); coach.add(buttons, BorderLayout.SOUTH);
    next.addActionListener(e -> { lg.next(); outcome = 0; refresh(); });
    back.addActionListener(e -> { nextFor = -1; lg.back(); outcome = 0; hintsShown.clear(); refresh(); });
    restartStep.addActionListener(e -> { nextFor = -1; lg.restartStep(); outcome = 0; refresh(); });
    restartLesson.addActionListener(e -> { nextFor = -1; lg.restartLesson(); outcome = 0; refresh(); });
    tryAgain.addActionListener(e -> { lg.startTry(); outcome = 0; refresh(); });
    finish.addActionListener(e -> { reportDone(); win.dispose(); });
    close.addActionListener(e -> win.dispose());
    hintBtn.addActionListener(e -> { String h = lg.nextHint(); if (h != null) hintsShown.add(h); refresh(); });
    // the module's own windows: what the player does there comes back as signals (Coach), lit anchors follow the steps
    unlisten = Coach.listen(s -> {
      if (!win.isDisplayable()) return;
      LessonGame.Result r = lg.signal(s);
      // the try achieved: the lesson counts as done at once, even if the window is closed rather than Finished (Mark,
      // 20 Dec 2026: "I did movement lesson but it didn't catch on that I'd completed it")
      if (r == LessonGame.Result.TRY_SUCCESS) { outcome = 1; reportDone(); }
      if (r != LessonGame.Result.REFUSED) refresh();
    });
    win.addWindowListener(new java.awt.event.WindowAdapter() {
      @Override public void windowClosed(java.awt.event.WindowEvent e) { if (nextWatch != null) nextWatch.stop(); if (unlisten != null) unlisten.run(); unlisten = null; Coach.clear(); }
    });
    // with no battlefield the coach is the whole window, so a coach dragged wider gives its text the room (an empty grey
    // area beside a narrow column before: Mark, 23 Dec 2026)
    JPanel root = new JPanel(new BorderLayout()); if (panel != null) { root.add(panel, BorderLayout.CENTER); root.add(coach, BorderLayout.EAST); } else root.add(coach, BorderLayout.CENTER);
    ((RootPaneContainer) win).setContentPane(root);
    if (panel == null) {
      // the module course: a narrow coach, kept in front, the module's windows beside it
      coach.setPreferredSize(new Dimension(330, 560));
      win.setAlwaysOnTop(true); win.setFocusableWindowState(true);
      Coach.coachWindow = win;
    }
    refresh();
    place(owner, coach);
  }

  /** Where each kind of lesson window was left ("board" with a battlefield, "coach" without), "x,y,w,h": kept for each set
   *  of screens with the module's other layouts (ScreenLayoutsCcn), apart from Vassal's settings. */
  public static final String NODE = "ccnue/lessonWindows";
  /** The bounds the window opened with: kept on closing only when the player moved or resized it. */
  Rectangle opened;

  /**
   * The window's size and place as it opens, never changed by the steps after (Marc Gliddon, alpha, 23 Dec 2026, issue
   * 165: "I always need to resize them to comfortably see all the text (in particular on cards and units on map)"; Mark:
   * open at a size that fits, never bigger than the screen, and remember the size dragged to). As the player last left
   * this kind of window on these screens; else a battlefield lesson takes the screen's room (the board, and the words on
   * its cards and units, grow with it), and the coach on its own is a narrow column at the screen's right edge, tall
   * enough for the longest step of this lesson in the player's language (so no step needs scrolling, and the window does
   * not jump from step to step). Always within the screen.
   */
  void place(Window owner, JPanel coach) {
    GraphicsConfiguration gc = owner != null ? owner.getGraphicsConfiguration() : GraphicsEnvironment.isHeadless() ? null : GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration();
    Rectangle scr = gc != null ? gc.getBounds() : new Rectangle(0, 0, 1440, 875);
    if (gc != null) { Insets i = Toolkit.getDefaultToolkit().getScreenInsets(gc); scr = new Rectangle(scr.x + i.left, scr.y + i.top, scr.width - i.left - i.right, scr.height - i.top - i.bottom); }
    boolean board = panel != null;
    Rectangle kept = kept(board ? "board" : "coach");
    Rectangle r;
    if (board) {
      r = kept != null ? kept : new Rectangle(scr.x, scr.y, scr.width, scr.height);
      if (keptMax(board ? "board" : "coach")) SwingUtilities.invokeLater(() -> ((Frame) win).setExtendedState(Frame.MAXIMIZED_BOTH));
    } else {
      // the room the text needs: the coach laid out at its width, with the tallest step's text in place of this one's
      int cw = kept != null ? kept.width : 340, ch = 620;
      win.setSize(cw, ch); win.addNotify(); win.validate();   // laid out as it will show (a window without its peer is not)
      Container vp = text.getParent();
      int tw = vp != null && vp.getWidth() > 0 ? vp.getWidth() : 300, now = vp != null && vp.getHeight() > 0 ? vp.getHeight() : 300;
      int need = ch - now + tallestText(tw) + 72;   // 72: the buttons a try adds (Hint, Try again)
      int h = Math.max(kept != null ? kept.height : 0, Math.max(420, need));
      r = kept != null ? new Rectangle(kept.x, kept.y, kept.width, h) : new Rectangle(scr.x + scr.width - 340 - 12, scr.y + 60, 340, h);
    }
    r = within(r, scr);
    win.setBounds(r); opened = new Rectangle(r); normal = new Rectangle(r);
    if (board) {
      rezoom();
      win.addComponentListener(new java.awt.event.ComponentAdapter() {
        @Override public void componentResized(java.awt.event.ComponentEvent e) { if (!maximised()) normal = win.getBounds(); rezoom(); }
        @Override public void componentMoved(java.awt.event.ComponentEvent e) { if (!maximised()) normal = win.getBounds(); }
      });
    }
    win.addWindowListener(new java.awt.event.WindowAdapter() {
      @Override public void windowClosed(java.awt.event.WindowEvent e) { keep(board ? "board" : "coach"); }
    });
  }
  /** {@code r} moved and shrunk to lie within {@code scr}. */
  static Rectangle within(Rectangle r, Rectangle scr) {
    int w = Math.min(r.width, scr.width), h = Math.min(r.height, scr.height);
    int x = Math.max(scr.x, Math.min(r.x, scr.x + scr.width - w)), y = Math.max(scr.y, Math.min(r.y, scr.y + scr.height - h));
    return new Rectangle(x, y, w, h);
  }
  /** The tallest text of this lesson's steps and its try at the text's width {@code w}, in the language the lesson shows. */
  int tallestText(int w) {
    JEditorPane p = new JEditorPane("text/html", ""); p.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE); p.setFont(text.getFont());
    int max = 0; String open = "<html><body style='font-family:sans-serif;font-size:13px'>", end = "</body></html>";
    List<String> bodies = new ArrayList<>();
    for (Lesson.Step st : lg.lesson.steps) {
      bodies.add(st.say + "<p><b>" + st.todo + "</b></p>"); bodies.add(st.say + "<p><b>" + st.done + "</b></p>");
    }
    if (lg.lesson.tryIt != null) bodies.add(lg.lesson.tryIt.say + "<p><b>" + lg.lesson.tryIt.success + "</b></p><p>" + I18n.t("ui.lessons.notThisTime") + "</p>");
    for (String b : bodies) { p.setText(open + b + end); p.setSize(w, Short.MAX_VALUE); max = Math.max(max, p.getPreferredSize().height); }
    return max;
  }
  /** The bounds this kind of window was left with on these screens, or null (none kept, or no longer on a screen). */
  static Rectangle kept(String kind) {
    try {
      String v = java.util.prefs.Preferences.userRoot().node(NODE).get(kind, null); if (v == null) return null;
      if (v.startsWith("max,")) v = v.substring(4);
      String[] q = v.split(","); Rectangle r = new Rectangle(Integer.parseInt(q[0]), Integer.parseInt(q[1]), Integer.parseInt(q[2]), Integer.parseInt(q[3]));
      if (GraphicsEnvironment.isHeadless() || r.width < 200 || r.height < 200) return null;
      for (GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
        Rectangle i = d.getDefaultConfiguration().getBounds().intersection(r);
        if (!i.isEmpty() && i.width >= 120 && i.height >= 80) return r;
      }
    } catch (RuntimeException ignored) { }
    return null;
  }
  /** Whether this kind of window was left maximised. */
  static boolean keptMax(String kind) { String v = java.util.prefs.Preferences.userRoot().node(NODE).get(kind, null); return v != null && v.startsWith("max,") && kept(kind) != null; }
  /** Keeps the window's bounds for its kind, when the player moved or resized it. */
  void keep(String kind) {
    boolean max = maximised();
    Rectangle r = max && normal != null ? normal : win.getBounds();   // maximised: kept with the size it comes back to
    if (opened == null || (r.equals(opened) && !max) || r.width < 200 || r.height < 200) return;
    java.util.prefs.Preferences.userRoot().node(NODE).put(kind, (max ? "max," : "") + r.x + "," + r.y + "," + r.width + "," + r.height);
  }
  boolean maximised() { return win instanceof Frame && (((Frame) win).getExtendedState() & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH; }
  /** The window's last bounds while not maximised. */
  Rectangle normal;

  // ------------------------------------------------------------------------------------- the coach grows with the window
  /** The coach column, its buttons, and how much it is grown: 1 at the 13" benchmark (1440 × 875) and below, more as a
   *  battlefield lesson's window is made bigger (maximised on a big screen), up to 2.2, so the text and its column use
   *  the room as the board does (Mark, 23 Dec 2026: "As long as the window estate is utilised"). */
  JPanel coach;
  final List<JComponent> coachButtons = new ArrayList<>();
  float zoom = 1f;
  static float zoomFor(int w, int h) { return Math.max(1f, Math.min(2.2f, Math.min(w / 1440f, h / 875f))); }
  void setHead() {
    head.setText("<html><b style='font-size:" + Math.round(15 * zoom) + "px'>" + lg.lesson.title + "</b><br><span style='color:#6b5a37;font-size:" + Math.round(11 * zoom) + "px'>" + lg.lesson.rules + "</span></html>");
  }
  /** The window's size changed: the coach's column, type and buttons follow (a battlefield lesson only). */
  void rezoom() {
    if (panel == null || coach == null) return;
    float z = zoomFor(win.getWidth(), win.getHeight());
    if (Math.abs(z - zoom) < 0.02f) return;
    zoom = z;
    coach.setPreferredSize(new Dimension(Math.round(340 * z), 600));
    setHead();
    Font sf = stepNo.getFont(); if (baseStep == null) baseStep = sf; stepNo.setFont(baseStep.deriveFont(baseStep.getSize2D() * z));
    text.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.round(14 * z)));
    for (JComponent b : coachButtons) {
      Font f = baseFonts.computeIfAbsent(b, k -> k.getFont());
      b.setFont(f.deriveFont(f.getSize2D() * z)); b.setMaximumSize(new Dimension(Integer.MAX_VALUE, Math.round(30 * z)));
    }
    refresh();
    coach.revalidate(); coach.repaint();
  }
  Font baseStep;
  final Map<JComponent, Font> baseFonts = new HashMap<>();
  /** The lesson's Feedback… button: the battlefield's speech-bubble button presses it too (#199). */
  JButton feedback;
  public void show() { ccue.ui.OneWindow.track("ccn.lesson", win); win.setVisible(true); }

  /** Ctrl/Cmd+J presses a Feedback… button in its window, as it comments on the last action in a game (Mark, 22 Dec 2026:
   *  "focus on the buttons with [F8] as a side mention"; F8 holds the clocks). */
  public static void feedbackKey(javax.swing.AbstractButton b) {
    KeyStroke k = KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_J, java.awt.Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx());
    b.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(k, "ccue.feedback");
    b.getActionMap().put("ccue.feedback", new AbstractAction() { @Override public void actionPerformed(java.awt.event.ActionEvent e) { if (b.isShowing() && b.isEnabled()) b.doClick(); } });
  }
  /** Where the player is, for feedback: "L2 Infantry: step 4 of 9", or "…: try it yourself". */
  public String where() {
    String at = lg.inTry() ? "try it yourself" : "step " + (lg.step + 1) + " of " + lg.lesson.steps.size();
    return lg.lesson.id + " " + lg.lesson.title + ": " + at;
  }

  /** A step that waits on something it points at, which cannot be found on the screen for 3 seconds (hidden, scrolled
   *  out of sight, off the screen): Next is offered, so the lesson never stops there (Mark, 20 Dec 2026, issue #136: "this
   *  part of the tutorial is not working - highlights a button that is somewhere else or simply not available"). */
  boolean unreachable; int reachFor = -1; long unseenSince; javax.swing.Timer reach;
  void watchReach(Lesson.Step st, boolean tryShown) {
    boolean watch = !tryShown && st != null && !st.waits.isEmpty() && !lg.stepDone && !st.point.isEmpty();
    if (reachFor != lg.step || !watch) { reachFor = lg.step; unreachable = false; unseenSince = 0; }
    if (!watch) { if (reach != null) reach.stop(); return; }
    if (reach == null) reach = new javax.swing.Timer(500, e -> {
      Lesson.Step s = lg.current();
      if (s == null || lg.inTry() || lg.stepDone || unreachable || !win.isShowing()) return;
      if (Coach.litNow().length > 0) { unseenSince = 0; return; }
      long now = System.currentTimeMillis();
      if (unseenSince == 0) { unseenSince = now; return; }
      if (now - unseenSince >= 3000) { unreachable = true; if (nextFor != lg.step) { nextFor = lg.step; nextSeen = nextUsable(); } updateNext(false); }
    });
    reach.start();
  }
  private boolean reported;
  /** The lesson done: told once (the list ticks it; in the 12 Days trial the server hears of it). */
  /** The lessons teach the click-through, so it is on in them whatever the display option says. */
  @Override public boolean clickThrough() { return true; }
  /** Whether the lesson would take this action now (Finish movement does not commit a move the step would then strand). */
  @Override public boolean accepts(Action a) { return lg.wouldAccept(a, true); }
  void reportDone() { if (reported || onFinished == null) return; reported = true; onFinished.accept(lg.lesson.id); }
  /** The step whose Next has been offered (it stays offered until the step changes, unless nextBlocked). */
  int nextFor = -1;
  /** Whether the next part's anchor could be used when this step's Next was first offered. */
  Boolean nextSeen;
  javax.swing.Timer nextWatch;
  /** Next offered, or held while the next part cannot go on (checked twice a second while the step is done). */
  void updateNext(boolean tryShown) {
    boolean blocked = !tryShown && nextFor == lg.step && nextBlocked();
    ccue.ui.FrontDoor.available(next, !tryShown && nextFor == lg.step && !blocked, null);
    next.setToolTipText(blocked ? I18n.t("ui.coach.nextBlocked") : unreachable ? I18n.t("ui.coach.unreachable") : null);
    if (nextWatch == null) nextWatch = new javax.swing.Timer(500, e -> { if (win.isShowing() && !lg.inTry() && nextFor == lg.step) updateNext(false); });
    if (!tryShown && nextFor == lg.step) nextWatch.start(); else nextWatch.stop();
  }
  /**
   * The next part cannot go on as things are: it sets nothing up itself (no "open:"), it points at the module, none of
   * what it points at can be used now, and something of it could when this step was done (so it is the player's change
   * since, not a part that only shows later).
   */
  boolean nextBlocked() { return Boolean.TRUE.equals(nextSeen) && !nextUsable(); }
  /** Whether the next part needs nothing on the screen, or something it points at is there and usable now. */
  boolean nextUsable() {
    String point;
    if (lg.step + 1 < lg.lesson.steps.size()) { Lesson.Step n = lg.lesson.steps.get(lg.step + 1); if (!n.open.isEmpty() || n.isRead()) return true; point = n.point; }   // a step that only reads cannot be stopped
    else point = lg.lesson.tryIt == null ? "" : lg.lesson.tryIt.point;
    if (point == null || point.trim().isEmpty()) return true;
    for (String sp : point.trim().split("\\s+")) if (Coach.usable(sp, LessonWindow::words)) return true;
    return false;
  }
  /** The step whose "open:" was last done (each step opens its window once, as it begins). */
  int openedFor = -1;
  void refresh() {
    Lesson.Step st = lg.current();
    boolean tryShown = lg.inTry();
    if (st != null && openedFor != lg.step) { openedFor = lg.step; if (!st.open.isEmpty() && opener != null) { String o = st.open; SwingUtilities.invokeLater(() -> opener.accept(o)); } }
    if (tryShown && openedFor != -2) {
      openedFor = -2; hintsShown.clear();
      // the try's own window (#ccnue, Allan, 23 Dec 2026: "How much the module does for you": the Quick setup had ended in
      // the battle browser, so the Start Screen's Quick setup… button the try waits for was not on screen)
      Lesson.Try t0 = lg.lesson.tryIt;
      if (t0 != null && !t0.open.isEmpty() && opener != null) { String o = t0.open; SwingUtilities.invokeLater(() -> opener.accept(o)); }
    }
    String point = tryShown ? (lg.lesson.tryIt == null || outcome == 1 ? "" : lg.lesson.tryIt.point) : st.point;
    Coach.light(point, LessonWindow::words);
    StringBuilder b = new StringBuilder("<html><body style='font-family:sans-serif;font-size:" + Math.round(13 * zoom) + "px'>");
    if (!tryShown) {
      stepNo.setText(I18n.t("ui.lessons.step", lg.step + 1, lg.lesson.steps.size()));
      b.append(st.say);
      if (lg.stepDone && !st.done.isEmpty()) b.append("<p style='color:#2e6b2e'><b>").append(st.done).append("</b></p>");
      if (!lg.stepDone && !st.todo.isEmpty() && st.waits.isEmpty()) b.append("<p style='color:#2e6b2e'><b>").append(st.todo).append("</b></p>");   // any step that asks for something says what, and where (0.1.437)
      if (!st.waits.isEmpty() && !lg.stepDone) {
        if (!st.todo.isEmpty()) b.append("<p style='color:#2e6b2e'><b>").append(st.todo).append("</b></p>");   // what to do, and where
        else b.append("<p style='color:#6b5a37'><i>").append(I18n.t("ui.coach.waiting")).append("</i></p>");
      }
      if (panel != null) panel.lessonSpec = st.light;
      keepOpt = null; hoverStep = "HOVER_PIECES".equals(st.keep.trim());
      if (hoverStep) { if (ViewOptions.unitSummary) summaryTick.setSelected(ccue.ui.UnitDetails.summary()); else hoverChoice[hoverNow()].setSelected(true); }
      hoverBox.setVisible(hoverStep);
      if (!st.keep.isEmpty() && !hoverStep) try { keepOpt = ViewOptions.Opt.valueOf(st.keep.trim()); } catch (IllegalArgumentException ignored) { }
      if (keepOpt != null) { keepBox.setText("<html><body style='width:215px'>" + I18n.t("ui.opt." + keepOpt.name()) + "</body></html>"); keepBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, keepBox.getPreferredSize().height)); keepBox.setSelected(ViewOptions.on(keepOpt)); }
      keepBox.setVisible(keepOpt != null);
    } else {
      Lesson.Try t = lg.lesson.tryIt;
      stepNo.setText(I18n.t("ui.lessons.try"));
      if (t != null) b.append(t.say);
      for (String h : hintsShown) b.append("<p style='color:#1f4e8c'>").append(I18n.t("ui.coach.hintText", h)).append("</p>");
      if (outcome == 1 && t != null && !t.success.isEmpty()) b.append("<p style='color:#2e6b2e'><b>").append(t.success).append("</b></p>");
      if (outcome == 1 && t != null && !t.hints.isEmpty()) b.append("<p style='color:#2e6b2e'>").append(score()).append("</p>");
      if (outcome == 2) b.append("<p style='color:#9a3412'><b>").append(I18n.t("ui.lessons.notThisTime")).append("</b></p>");
      if (panel != null) panel.lessonSpec = null;
      keepOpt = null; keepBox.setVisible(false); hoverStep = false; hoverBox.setVisible(false);
    }
    text.setText(b.append("</body></html>").toString()); text.setCaretPosition(0);
    boolean noGoal = tryShown && (lg.lesson.tryIt == null || "none".equals(lg.lesson.tryIt.goal));
    // once a step's Next is offered it stays offered, whatever the player changes after (Mark, 20 Dec 2026: "make this a
    // general rule for this type of lesson"), unless the change stops the next part going on ("modify the general rule -
    // unless the change the user does prevents progress in the next part of the lesson"): see nextBlocked
    if (!tryShown && (lg.canNext() || unreachable) && nextFor != lg.step) { nextFor = lg.step; nextSeen = nextUsable(); }
    next.setVisible(!tryShown); updateNext(tryShown);
    watchReach(st, tryShown);
    restartStep.setVisible(!tryShown);
    back.setVisible(lg.canBack());   // every step after the first, and the try (Mark, 19 Dec 2026)
    tryAgain.setVisible(tryShown && !noGoal); ccue.ui.FrontDoor.available(tryAgain, outcome != 0 || lg.trying, null);
    finish.setVisible(tryShown); ccue.ui.FrontDoor.available(finish, noGoal || outcome != 0, null);
    if (lg.game == null) { restartStep.setVisible(false); tryAgain.setVisible(false); ccue.ui.FrontDoor.available(finish, noGoal || outcome == 1, null); }   // the module course: nothing to set back
    hintBtn.setVisible(tryShown && outcome != 1 && lg.lesson.tryIt != null && lg.hintsShown < lg.lesson.tryIt.hints.size());
    if (panel != null) panel.refresh();
    SwingUtilities.invokeLater(() -> { if (next.isVisible() && !ccue.ui.FrontDoor.suppressed(next)) next.requestFocusInWindow(); else if (finish.isVisible() && !ccue.ui.FrontDoor.suppressed(finish)) finish.requestFocusInWindow(); });
  }

  // ---------------------------------------------------------------- Controller
  @Override public Game game() { return lg.game; }
  @Override public boolean canAct(Side s) { return s == lg.player && (lg.game == null || lg.game.decision() == null || s != lg.game.decision().side || lg.seatAnswers()); }
  @Override public Side viewSide() { return lg.player; }
  @Override public Side playerSide() { return lg.player; }
  @Override public boolean isHotSeat() { return false; }
  // team play (the "EPIC with 4 to 8 players" course): the seat the step gives the player; as Commander in Chief he
  // plays every seat, as in a game where nobody holds the others
  @Override public boolean isCic() { return "CIC".equals(lg.seat()); }
  @Override public String mySeatName() { return lg.seat(); }
  @Override public boolean holdsSeat(Side s, String seat) { return s == lg.player && ("CIC".equals(lg.seat()) || seat.equals(lg.seat())); }
  @Override public boolean canActPiece(ccnue.engine.Piece p) { return lg.seatActs(p); }
  @Override public boolean soloScreen() { return true; }
  @Override public boolean tourWanted() { return false; }
  /** In the courses about the module's controls (not the rules course), a practice step and the Try it yourself move as
   *  a game does: the unit stands on its new hex, still picked up, and the move is made when the next unit is picked or
   *  movement is finished (Mark, 19 Dec 2026: "getting the user up to speed on the movement controls"). A step that asks
   *  for one move makes it at once. */
  @Override public boolean tentativeMoves() {
    if ("base".equals(lg.lesson.course)) return false;
    Lesson.Step st = lg.current();
    return lg.inTry() || (st != null && st.isFree()) || lg.leadsIntoPractice();   // a read step before practice: as the practice (#151)
  }
  javax.swing.Timer refusedLater;
  @Override public void act(Action a) {
    LessonGame.Result r = lg.act(a);
    switch (r) {
      case REFUSED: {
        // said a moment later, and not if an action is taken meanwhile: the first click of a double-click (which ends the
        // orders, as Done ordering does) is refused on its own (Mark, 20 Nov 2026, Lesson 3: "press done or double click
        // on an ordered piece")
        String say = "next".equals(lg.hint) ? I18n.t("ui.lessons.pressNext") : I18n.t("ui.lessons.notNow", plain(lg.hint));
        int at = lg.game.historySize();
        if (refusedLater != null) refusedLater.stop();
        boolean blank = !"next".equals(lg.hint) && plain(lg.hint).isEmpty();   // a try met or over: nothing to say ("In this lesson:" alone)
        refusedLater = new javax.swing.Timer(BoardCanvas.DOUBLE_CLICK_MS + 150, e -> { if (lg.game.historySize() == at && !blank && panel != null) panel.flash(say); });
        refusedLater.setRepeats(false); refusedLater.start();
        break;
      }
      case TRY_SUCCESS: outcome = 1; reportDone(); break;   // counted at once, Finish pressed or not
      case TRY_OVER: outcome = 2; break;
      default:
    }
    refresh();
  }
  static String plain(String html) { return html == null ? "" : html.replaceAll("<[^>]+>", "").replaceAll("\\s+", " ").trim(); }
  /** An exercise's result: at the first try with no hints, three stars; a star less for each further try or hint. */
  String score() {
    int stars = Math.max(1, 3 - Math.max(0, lg.tries - 1) - lg.hintsShown);
    String s = "\u2605\u2605\u2605".substring(0, stars) + "\u2606\u2606\u2606".substring(stars);
    return I18n.t("ui.coach.score", s, lg.tries, lg.hintsShown);
  }
  /** Undo (Back, the left arrow, Ctrl/Cmd+Z): the player's last action in this step or try is taken back, as in a game
   *  (Mark, 19 Dec 2026; until 0.1.437 the whole step or try started again). */
  @Override public void requestUndo() {
    if (!lg.undo()) { if (panel != null) panel.flash(I18n.t("ui.lessons.nothingBack")); return; }
    outcome = 0; refresh(); Coach.signal("undo");
  }
  @Override public boolean canUndo() { return lg.canUndo(); }
  @Override public int undoFloor() { return lg.undoFloor(); }
  @Override public void requestOverride(Action a) { }

  // ---------------------------------------------------------------- the course list

  /**
   * The Tutorial (the intro screen's button): the courses and their lessons, each ticked once finished. Using the module,
   * the base game, the practice exercises, Generals, Marshals & Tacticians (before EPIC and Grand Battles, which take it as read; Mark, 19 Dec 2026), EPIC with 2 and with 4 to 8 players and Grand Battles (2nd edition) have lessons so far; the others are listed as coming
   * (Mark, 12 Nov 2026: base game, each army
   * expansion, Generals Marshals & Tacticians, EPIC 2nd edition, Grand Battles 1st and 2nd editions).
   */
  public static void showCourses(Window owner, Set<String> done, Consumer<String> markDone) { showCourses(owner, done, markDone, null, null); }
  /** The same, starting the first lesson not yet done of {@code course} ("module", "base") at once when it is given: the
   *  Start here window's steps go straight into their course (Mark, 13 Dec 2026: "make sure it flows smoothly"), and
   *  {@code back} runs when the list is closed (back to Start here, with the step ticked). */
  /** The 12 Days order (Mark, 21 Dec 2026: "an unrestricted release of all the tutorials ... accessible in the order in
   *  which the 12 days programme will sequence them"): each day's heading with the lessons it brings, or null (the
   *  courses as usual). The lessons in no day follow under their courses. */
  public static volatile java.util.function.Supplier<List<Map.Entry<String, List<String>>>> dayPlan;
  public static void showCourses(Window owner, Set<String> done, Consumer<String> markDone, String course, Runnable back) {
    if (course == null && ccue.ui.OneWindow.front("ccn.lessons")) return;   // one window of each kind (core standards)
    Window was = ccue.ui.OneWindow.get("ccn.lessons"); if (was != null) was.dispose();
    List<Lesson> all = LessonGame.library();
    JDialog d = new JDialog(owner, I18n.t("ui.lessons.title"), Dialog.ModalityType.MODELESS);
    DefaultListModel<Object> m = new DefaultListModel<>();
    // Using the module first (Mark, 30 Nov 2026: "walk a newbie through how to use the module"), then the rules, then
    // the practice exercises
    // ... and the module's controls for EPIC with 2 players (Mark, 19 Dec 2026: "Priority is a module tutorial for Epic 1 v 1"),
    // in the rule books' order: the Army expansions, GM&T (a prerequisite for EPIC and Grand Battles), EPIC, team play, Grand Battles
    String[][] courses = { { "module", "ui.coach.courseModule" }, { "base", "ui.lessons.courseBase" }, { "practice", "ui.coach.coursePractice" }, { "armies", "ui.coach.courseArmies" }, { "gmt", "ui.coach.courseGmt" }, { "epic", "ui.coach.courseEpic" }, { "team", "ui.coach.courseTeam" }, { "gb", "ui.coach.courseGb" }, { "variants", "ui.coach.courseVariants" } };
    Set<String> heads = new HashSet<>();
    Set<String> listed = new HashSet<>();
    java.util.function.Supplier<List<Map.Entry<String, List<String>>>> dp = dayPlan;
    List<Map.Entry<String, List<String>>> plan = dp == null ? null : dp.get();
    if (plan != null) for (Map.Entry<String, List<String>> day : plan) {
      List<Lesson> ls = new ArrayList<>();
      for (String id : day.getValue()) for (Lesson l : all) if (l.id.equals(id) && listed.add(id)) ls.add(l);
      if (ls.isEmpty()) continue;
      m.addElement(day.getKey()); heads.add(day.getKey()); for (Lesson l : ls) m.addElement(l);
    }
    for (String[] c : courses) {
      boolean any = false; for (Lesson l : all) if (l.course.equals(c[0]) && !listed.contains(l.id)) any = true;
      if (!any) continue;
      m.addElement(I18n.t(c[1])); heads.add(I18n.t(c[1]));
      for (Lesson l : all) if (l.course.equals(c[0]) && !listed.contains(l.id)) m.addElement(l);
    }
    JList<Object> list = new JList<>(m);
    int[] n = { 0 };
    boolean[] listClosed = { false };   // the list's own Close (it is not yet displayable when a course starts at once)
    list.setCellRenderer(new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> li, Object v, int i, boolean sel, boolean f) {
        if (v instanceof Lesson) {
          Lesson l = (Lesson) v; int k = 0; for (int j = 0; j <= i; j++) k = li.getModel().getElementAt(j) instanceof Lesson ? k + 1 : 0;   // numbered within its course
          JLabel c = (JLabel) super.getListCellRendererComponent(li, (done.contains(l.id) ? "✓  " : "     ") + k + ".  " + l.title, i, sel, f);
          c.setBorder(new EmptyBorder(4, 18, 4, 8)); return c;
        }
        JLabel c = (JLabel) super.getListCellRendererComponent(li, v, i, false, false);
        c.setFont(c.getFont().deriveFont(Font.BOLD)); c.setForeground(heads.contains(v.toString()) ? new Color(0x2b2418) : Color.GRAY);
        c.setBorder(new EmptyBorder(8, 6, 2, 6)); return c;
      }
    });
    list.setSelectionModel(new DefaultListSelectionModel() {
      @Override public void setSelectionInterval(int a, int b) { if (m.getElementAt(b) instanceof Lesson) super.setSelectionInterval(a, b); }
    });
    // a course, or a list of lessons ("module-02,module-05": the training path's next lessons, Training)
    // one lesson alone is a list too ("squares-01": a battle that asks for one lesson; it was read as a course, so the
    // list started the first lesson of all, one already done: #ccnue, Marc, 23 Dec 2026, Maida)
    final boolean ids = course != null && (course.contains(",") || all.stream().anyMatch(l -> l.id.equals(course)));
    java.util.function.Predicate<Lesson> in = course == null ? l -> true : ids ? l -> Arrays.asList(course.split(",")).contains(l.id) : l -> l.course.equals(course);
    for (int i = 0; i < m.size(); i++) if (m.get(i) instanceof Lesson && !done.contains(((Lesson) m.get(i)).id) && in.test((Lesson) m.get(i))) { list.setSelectedIndex(i); break; }
    if (course != null && list.getSelectedIndex() < 0) for (int i = 0; i < m.size(); i++) if (m.get(i) instanceof Lesson && in.test((Lesson) m.get(i))) { list.setSelectedIndex(i); break; }
    if (list.getSelectedIndex() < 0) for (int i = 0; i < m.size(); i++) if (m.get(i) instanceof Lesson) { list.setSelectedIndex(i); break; }
    JButton start = new ccue.ui.ReadableButton(I18n.t("ui.lessons.start")), close = new ccue.ui.ReadableButton(I18n.t("ui.lessons.close"));
    Runnable[] goRef = new Runnable[1]; boolean[] justDone = { false };
    Runnable go = () -> {
      Object v = list.getSelectedValue(); if (!(v instanceof Lesson)) return;
      if (ccue.ui.OneWindow.front("ccn.lesson")) return;   // one lesson at a time: the open one comes to the front
      LessonWindow lw = new LessonWindow(owner, (Lesson) v, id -> {
        done.add(id); if (markDone != null) markDone.accept(id); justDone[0] = true;
        // finished: the list moves on to the next lesson (Mark, 13 Nov 2026: "bump the lesson number on")
        int at = -1; for (int i = 0; i < m.size(); i++) if (m.get(i) instanceof Lesson && ((Lesson) m.get(i)).id.equals(id)) at = i;
        for (int i = at + 1; at >= 0 && i < m.size(); i++) if (m.get(i) instanceof Lesson && (course == null || !ids || (in.test((Lesson) m.get(i)) && !done.contains(((Lesson) m.get(i)).id)))) { list.setSelectedIndex(i); list.ensureIndexIsVisible(i); break; }
        list.repaint();
      });
      // the list steps aside while a lesson runs (it sat over the Start Screen the module course points at) and comes
      // back when the lesson closes, on the next lesson (Mark, 13 Dec 2026)
      lw.win.addWindowListener(new java.awt.event.WindowAdapter() {
        @Override public void windowClosed(java.awt.event.WindowEvent e) {
          if (listClosed[0]) return;
          // a course of set lessons (the 12 Days trial's Christmas Eve): a lesson done goes straight on to the next one not
          // done, without the list in between (the Christmas Eve review, 20 Dec 2026: "get this working as a slick introduction")
          boolean chain = justDone[0] && ids && list.getSelectedValue() instanceof Lesson && !done.contains(((Lesson) list.getSelectedValue()).id);
          justDone[0] = false;
          if (chain) { SwingUtilities.invokeLater(goRef[0]); return; }
          d.setVisible(true); d.toFront(); start.requestFocusInWindow();
        }
      });
      d.setVisible(false);
      lw.show();
    };
    goRef[0] = go;
    start.addActionListener(e -> go.run()); close.addActionListener(e -> d.dispose());
    list.addMouseListener(new java.awt.event.MouseAdapter() { @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (e.getClickCount() == 2) go.run(); } });
    ccue.ui.FrontDoor.available(start, !all.isEmpty(), null);
    JPanel bs = new JPanel(new FlowLayout(FlowLayout.RIGHT)); JButton fb = ccue.vassal.Feedback.button(ccue.vassal.Feedback.TUTORIAL, () -> "the list of lessons"); feedbackKey(fb); bs.add(fb); bs.add(start); bs.add(close);
    JPanel p = new JPanel(new BorderLayout(0, 8)); p.setBorder(new EmptyBorder(10, 10, 10, 10));
    p.add(new JScrollPane(list), BorderLayout.CENTER); p.add(bs, BorderLayout.SOUTH);
    d.setContentPane(p); d.setSize(460, 520); d.setLocationRelativeTo(owner); ccue.ui.OneWindow.track("ccn.lessons", d);
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { listClosed[0] = true; } });
    if (back != null) d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosed(java.awt.event.WindowEvent e) { SwingUtilities.invokeLater(back); } });
    if (course != null && list.getSelectedValue() instanceof Lesson) { go.run(); return; }   // straight into the course; the list follows the lesson
    d.setVisible(true);
    SwingUtilities.invokeLater(start::requestFocusInWindow);
  }
}

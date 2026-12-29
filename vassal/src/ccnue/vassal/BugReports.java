// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccue.ui.Coach;

import ccnue.engine.Game;
import ccnue.ui.I18n;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import VASSAL.build.GameModule;
import VASSAL.tools.BrowserSupport;
import VASSAL.tools.ErrorDialog;
import VASSAL.tools.bug.BugHandler;

/**
 * Takes errors raised in this module's own code before VASSAL's bug dialog sees them (VASSAL 3.8
 * {@link ErrorDialog#addBugHandler}), so they come to the module's issue tracker instead of VASSAL's.
 * Errors with no frame from this module in them are left to VASSAL: they are VASSAL's. Faults that
 * turn out to be VASSAL's are forwarded to vassalengine/vassal after triage, with a minimal repro.
 *
 * Nothing is sent automatically: the player sees one dialog per session and chooses whether to open
 * the pre-filled GitHub form. Every error is also written to VASSAL's errorLog.
 */
final class BugReports implements BugHandler {
  /** Classes from this module: any frame from them marks an error as ours. */
  static final String PACKAGE = "ccnue.";
  static final String MODULE = "CCN UE";
  /**
   * The shared public issue tracker of the UE modules (issues only; the code stays private), with this module's own
   * bug form, which adds its labels. While the repository is unavailable errors are left to VASSAL's own dialog.
   */
  static final String REPO = "https://github.com/RiverWanderer-Vassal/cc-ue-issues";
  static final String ISSUES = REPO + "/issues/new";
  static final String FORM = "ccn-ue.yml";
  static final int TRACE_CHARS = 3000;

  private static final Logger LOG = LoggerFactory.getLogger(BugReports.class);
  private static final AtomicBoolean SHOWN = new AtomicBoolean();
  private static boolean installed;
  /** Set once a background check finds the repository public. Until then, accept() declines. */
  private static volatile boolean available;

  /** Registers the handler once (called from the module's addTo). */
  static synchronized void install() {
    if (installed) return;
    ErrorDialog.addBugHandler(new BugReports());
    installed = true;
    Thread t = new Thread(BugReports::checkRepo, MODULE + " issue tracker check");
    t.setDaemon(true);
    t.start();
  }

  /** The repository is usable when its public page answers 200 (a private or missing one answers 404). */
  static void checkRepo() {
    try {
      HttpURLConnection c = (HttpURLConnection) new URL(REPO).openConnection();
      c.setRequestMethod("HEAD");
      c.setConnectTimeout(5000);
      c.setReadTimeout(5000);
      c.setInstanceFollowRedirects(true);
      available = c.getResponseCode() == 200;
      c.disconnect();
    }
    catch (Exception e) {
      available = false;   // offline or blocked: VASSAL's dialog still catches the error
    }
  }

  @Override public boolean accept(Throwable thrown) { return ccue.vassal.ModuleReplaced.is(thrown) || (available && ours(thrown)); }

  @Override public void handle(Throwable thrown) { report(thrown, null); }

  /** True when any frame in the cause chain belongs to this module. */
  static boolean ours(Throwable thrown) {
    Map<Throwable, Boolean> seen = new IdentityHashMap<>();
    for (Throwable t = thrown; t != null && seen.put(t, Boolean.TRUE) == null; t = t.getCause())
      for (StackTraceElement e : t.getStackTrace())
        if (e.getClassName().startsWith(PACKAGE)) return true;
    return false;
  }

  /** For errors the module catches itself (e.g. a replay mismatch): logs and offers the same report. */
  static void report(Throwable thrown, String context) {
    if (ccue.vassal.ModuleReplaced.is(thrown)) {   // core v0.15.2: the module file changed under VASSAL: say "restart", not "report"
      LOG.warn(MODULE + ": module file replaced while open", thrown);
      ccue.vassal.ModuleReplaced.notice(null, I18n.t("ui.bug.title"), I18n.t("ui.bug.moduleReplaced"), null);
      return;
    }
    LOG.error(MODULE + " error" + (context == null ? "" : " (" + context + ")"), thrown);
    if (!SHOWN.compareAndSet(false, true)) return;   // one dialog per session, as VASSAL does
    SwingUtilities.invokeLater(() -> show(thrown, context));
  }

  private static void show(Throwable thrown, String context) {
    // in a game in play: the one stop shop, its test report with the error (Mark, 6 Dec 2026), in place of this dialog
    try { if (TestReports.crashed(thrown)) return; } catch (RuntimeException | LinkageError e) { LOG.warn("test report prompt", e); }
    String details = details(thrown, context);
    String[] options = { I18n.t("ui.bug.report"), I18n.t("ui.bug.copy"), I18n.t("ui.bug.close") };
    GameModule gm = GameModule.getGameModule();
    java.awt.Component parent = gm == null ? null : gm.getPlayerWindow();
    int choice = JOptionPane.showOptionDialog(parent,
      new Object[] { I18n.t("ui.bug.message", logPath()), reportNote() }, I18n.t("ui.bug.title"),
      JOptionPane.DEFAULT_OPTION, JOptionPane.ERROR_MESSAGE, null, options, options[0]);
    if (choice == 0) open(gameDebug(), thrown, context);
    else if (choice == 1) Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(details), null);
  }

  /**
   * Help › Report an issue… and More… › Report an issue (Mark, 5 Nov 2026), and the sync-difference report: core's
   * report window (cc-ue-core v0.12.0; relay only since v0.93.0, Mark 13 Dec 2026). The player picks a problem or a
   * request, writes what happened and ticks the module's own files (this game's log, a saved game, the debug details,
   * a screenshot); Send report sends them through the report service. No GitHub form, no other files.
   */
  static void reportIssue(String debug) { ccue.ui.Coach.signal("report.issue"); open(debug, null, null); }   // the signal: the module tutorial
  /** The debug details for the dialog now open (null with no game). */
  private static String debugNow;
  static void open(String debug, Throwable thrown, String context) {
    debugNow = debug;
    try { ccue.vassal.IssueReporter.open(HOST, thrown, context); } finally { debugNow = null; }
  }
  static String gameDebug() {
    CCNUEModule m = CCNUEModule.getInstance();
    try { return m == null || m.game == null ? null : ccnue.ui.GamePanel.debugText(m.game); } catch (RuntimeException e) { return null; }
  }
  /** What core's report dialog needs from CCN UE. */
  static final ccue.vassal.IssueReporter.Host HOST = new ccue.vassal.IssueReporter.Host() {
    @Override public String shortName() { return MODULE; }
    @Override public String fullName() { return "Commands & Colors: Napoleonics UE"; }   // as in request.yml's list
    @Override public String version() { return CCNUEModule.VERSION; }
    @Override public String form() { return FORM; }
    @Override public String environment() { return BugReports.environment(); }
    @Override public String scenario() { return BugReports.scenario(); }
    @Override public String gameState(String context) { return state(context); }
    @Override public java.io.File gameLog() { AutoLog.flush(); CCNUEModule m = CCNUEModule.getInstance(); return AutoLog.forReport(m == null ? null : m.scenarioName); }   // a game opened from its log too: its own log and the computer's reasons (Mark, 18 Dec 2026)
    @Override public java.io.File reportsFolder() { return new java.io.File(AutoLog.base(), "Reports"); }
    @Override public boolean gameOpen() { CCNUEModule m = CCNUEModule.getInstance(); return m != null && m.game != null; }
    @Override public String text(String key, Object... args) { return I18n.t(key, args); }
    @Override public java.awt.Window window() { GameModule gm = GameModule.getGameModule(); return gm == null ? null : gm.getPlayerWindow(); }
    @Override public String debugDetails() { return debugNow; }
    @Override public String relayModule() { return TestReports.RELAY_MODULE; }   // reports go only through the relay (core v0.93.0)
  };
  /** Feedback from the tutorial and the scenario browser (cc-ue-core v0.41.0 Feedback): through the report relay. */
  static void installFeedback() {
    ccue.vassal.Feedback.install(new ccue.vassal.Feedback.Host() {
      @Override public String relayModule() { return TestReports.RELAY_MODULE; }
      @Override public String shortName() { return MODULE; }
      @Override public String fullName() { return HOST.fullName(); }
      @Override public String version() { return CCNUEModule.VERSION; }
      @Override public String environment() { return BugReports.environment(); }
      @Override public String text(String key, Object... args) { return I18n.t(key, args); }
    });
  }
  /**
   * Help › Submit (Mark, 13 Nov 2026: "an option to submit a scenario, a variation or a feature request"): core's report
   * window with Request chosen and the title begun. It once opened the tracker's GitHub forms; since 13 Dec 2026 reports
   * go only from the module, with only the module's own files (Mark: no attachments from outside the module).
   */
  static final String[] SUBMIT_FORMS = { "scenario", "variation", "feature" };
  static void submit(String kind) {
    ccue.ui.Coach.signal("report.submit");   // the module tutorial
    String title = kind.equals("scenario") ? "[Scenario] " : kind.equals("variation") ? "[Variation] " : "[Feature] ";
    debugNow = gameDebug();
    try { ccue.vassal.IssueReporter.openRequest(HOST, title); } finally { debugNow = null; }
  }
  static String details(Throwable thrown, String context) {
    return "[" + MODULE + " " + CCNUEModule.VERSION + "]\n" + environment() + "\n\nScenario: " + scenario()
      + "\n" + state(context) + "\n\n" + trace(thrown, Integer.MAX_VALUE);
  }

  /** The report dialogs' one-line privacy note with its Privacy link (cc-ue-core docs/privacy.md, #488). */
  static javax.swing.JComponent reportNote() { return ccue.ui.PrivacyNotice.note(I18n::t, "ui.privacy.reportNote", null); }

  static String environment() {
    return "Module " + MODULE + " " + CCNUEModule.VERSION + (CCNUEModule.guest() ? " (Guest Module)" : "")
      + "\nVassal " + VASSAL.Info.getVersion()
      + "\nJava " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")"
      + "\nOS " + System.getProperty("os.name") + " " + System.getProperty("os.version") + " " + System.getProperty("os.arch")
      + "\nMax heap " + (Runtime.getRuntime().maxMemory() / 1048576) + " MB"
      + "\n" + ccue.ui.GraphicsCards.line();
  }

  static String scenario() {
    CCNUEModule m = CCNUEModule.getInstance();
    if (m == null || m.game == null) return "(no game open)";
    String code = m.game.scenario == null ? "" : m.game.scenario.code;
    return (m.scenarioName == null ? "" : m.scenarioName) + (code == null || code.isEmpty() ? "" : " (" + code + ")");
  }

  static String state(String context) { return state(context, AutoLog.current); }
  /** The game's state, with the log named: a report made at a game's close names the log just ended (Medellín, 17 Dec 2026: "Game log: -"). */
  static String state(String context, java.io.File log) {
    CCNUEModule m = CCNUEModule.getInstance();
    Game g = m == null ? null : m.game;
    return "Actions: " + (g == null ? 0 : g.historySize())
      + (context == null ? "" : "\nWhile: " + context)
      + "\nGame log: " + (log == null ? "-" : log.getAbsolutePath());
  }

  static String logPath() { return AutoLog.current == null ? "-" : AutoLog.current.getAbsolutePath(); }

  static String trace(Throwable thrown, int max) {
    StringWriter w = new StringWriter();
    thrown.printStackTrace(new PrintWriter(w));
    String s = w.toString();
    return s.length() <= max ? s : s.substring(0, max) + "\n…";
  }

  private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20"); }

  private BugReports() { }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;
import ccue.vassal.LogNames;
import ccue.vassal.TestReportPrompt;

import ccue.engine.Side;
import ccnue.engine.Game;
import ccnue.results.BattleReport;
import ccnue.ui.I18n;
import ccnue.ui.ViewOptions;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import VASSAL.build.GameModule;

/**
 * Test reports for the alpha (Mark, 15 Nov 2026: "integrate end of game reporting: generate a github test report which
 * should include all the logs, automatically reported"). When a game ends here, one report goes through the report
 * relay ({@link ReportRelay}) to the public tracker cc-ue-issues, labelled test-report: the result, the players'
 * comments ({@link ActionComments}), the debug details (every action, so the game replays exactly), a picture of the
 * battlefield, and a zip of all the game's files (the VASSAL log, the chat and battle logs, the undo record, the seats
 * and times). Paths name the home folder as ~.
 *
 * <ul>
 * <li>Every player's computer sends its own copy, once (a local record); the relay opens the game's issue from the first
 *     copy and posts the others on it as comments, each with its own computer's details and private files (Mark, 16 Nov
 *     2026; fairplay-service #9). Observers send none.</li>
 * <li>The alpha's notice (Mark, 16 Nov 2026), once, at start-up or at the first game's end: what is sent and kept, and
 *     Accept or Quit ("no accept, no game"). After that each report goes by itself, with one chat line naming the
 *     issue; Preferences › Game Setup stops them, and play goes on.</li>
 * <li>The tracker is public, so the issue's text names the sides, never the players (their names, in the log file
 *     names too, become the side's name); the game files, which hold the names and the chat, are kept privately by
 *     the relay for the developers (fairplay-service: admin token only) and deleted within 180 days. A nightly job in
 *     the private RiverWanderer-Vassal/vassal-test-reports repo replays them and comments the figures on the issue (its ccn-test-reports.yml).</li>
 * <li>If the relay can't be reached, the zip is kept in the game's folder and the chat line says where.</li>
 * <li>Never from a log being stepped through, a game loaded already over, or a run with {@code -Dccnue.testReports=off}
 *     (the harnesses).</li>
 * </ul>
 */
final class TestReports {
  private TestReports() {}

  /** The relay's id for this module (fairplay-service src/reports.js MODULES). */
  static final String RELAY_MODULE = "CCNue";
  /** Files past this size leave the zip (the relay takes up to 5 MB a zip, 2 MB a picture: fairplay-service limits). */
  static final long ZIP_LIMIT = 4_800_000L;
  static Preferences prefs() { return Preferences.userRoot().node("ccnue/testReports"); }

  /** An action was played here (live, not a log being stepped through): the game is one to offer a report of at its close. */
  static void acted(CCNUEModule m) {
    Game g = m.game;
    if (g == null || g.historySize() < 2 || m.replayingLog()) return;
    String key = key(g);
    if (TestReportPrompt.actedIn(key)) return;   // cheap after the first
    // marked whatever the preference, so a crash (or Vassal dying) can always offer its report (Mark, 19 Dec 2026)
    crashing = true;
    try { TestReportPrompt.acted(HOST, key, title(m, g, key), BugReports.scenario(), AutoLog.current); } finally { crashing = false; }
  }

  /** The game is closing (File › Close, another game or log, Vassal quitting), its logs written: offer its report when
   *  actions were taken in it here and it has not been reported (the prompt is modal; Vassal waits for it). Nothing is
   *  offered at the moment a game ends (Mark, 6 Dec 2026: "Wait for the close of the game or the module itself"): a
   *  finished game is offered here, at its close. */
  static void closed(CCNUEModule m, File log) {
    Game g = m.game;
    if (g == null || m.replayingLog()) return;
    if (g.historySize() < 2) { TestReportPrompt.forget(HOST, key(g)); return; }
    if (!HOST.wanted()) { TestReportPrompt.forget(HOST, key(g)); return; }   // no report at a close: the marker (kept for a crash) goes
    closingLog = log;   // the automatic log has just ended: its files are found by its name
    try { TestReportPrompt.offer(HOST, g.phase() == Game.Phase.OVER ? TestReportPrompt.Reason.OVER : TestReportPrompt.Reason.CLOSED, null); } finally { closingLog = null; }
  }
  /** The log of the game being closed (AutoLog.current is already cleared then). */
  private static File closingLog;

  /** An error in a game in play: its report, with the error, in place of the error dialog; false when there is none to offer. */
  static boolean crashed(Throwable thrown) {
    CCNUEModule m = CCNUEModule.getInstance();
    if (m == null || m.game == null) return false;
    // a crash's report is always offered, whatever the Alpha testing preference says (Mark, 19 Dec 2026: "A report of a
    // crash should always be offered"); the preference is for the report at a game's close
    crashing = true;
    try { return TestReportPrompt.offer(HOST, TestReportPrompt.Reason.CRASH, thrown); } finally { crashing = false; }
  }
  /** While a crash's report is being offered (or a game marked as played, so that it can be): wanted whatever the preference. */
  private static boolean crashing;

  private static boolean startedUp;
  /** Once a session, when the module is open: a game Vassal closed under last time is offered now. */
  static void startUp() {
    if (startedUp) return;
    startedUp = true;
    crashing = true;   // a game Vassal closed under last time is a crash: offered whatever the preference (Mark, 19 Dec 2026)
    try { TestReportPrompt.startUp(HOST); } finally { crashing = false; }
  }

  /** What core's test-report prompt needs from CCN UE. */
  static final TestReportPrompt.Host HOST = new TestReportPrompt.Host() {
    @Override public String relayModule() { return RELAY_MODULE; }
    @Override public boolean wanted() {
      CCNUEModule m = CCNUEModule.getInstance();
      // every player at the table may report (Mark, 16 Nov 2026); once one has, no one else is asked (Mark, 6 Dec 2026)
      return !"off".equalsIgnoreCase(System.getProperty("ccnue.testReports", "")) && (crashing || ViewOptions.on(ViewOptions.Opt.TEST_REPORTS)) && m != null && !m.isObserver();
    }
    @Override public TestReportPrompt.Draft draft(TestReportPrompt.Reason why) {
      CCNUEModule m = CCNUEModule.getInstance();
      Game g = m == null ? null : m.game;
      if (g == null || m.replayingLog() || g.historySize() < 2) return null;
      AutoLog.flush();   // the log, and the battle log, complete
      String key = key(g);
      Report r = build(m, g, key);
      TestReportPrompt.Draft d = new TestReportPrompt.Draft();
      d.key = key; d.title = r.title; d.fields.putAll(r.fields); d.files.putAll(r.files); d.picture = r.picture; d.keepAt = r.keepAt;
      d.scenario = m.scenarioName == null ? g.scenario.name : m.scenarioName;
      return d;
    }
    @Override public File logsFolder() { return AutoLog.base(); }
    @Override public java.awt.Window window() { GameModule gm = GameModule.getGameModule(); return gm == null ? null : gm.getPlayerWindow(); }
    @Override public void chat(String line) { GameModule gm = GameModule.getGameModule(); if (gm != null && gm.getGameState().isGameStarted()) gm.warn(line); }
    @Override public String text(String key, Object... args) { return I18n.t(key, args); }
    @Override public String environment() { return BugReports.environment(); }
  };

  /** The notice's version: a new one (what is sent or kept changes) is asked again. */
  static final String NOTICE = "1";
  static boolean noticeNeeded() {
    return !"off".equalsIgnoreCase(System.getProperty("ccnue.testReports", "")) && !NOTICE.equals(prefs().get("notice", ""));
  }
  private static boolean noticeOpen;
  /**
   * The alpha's notice (Mark, 16 Nov 2026): what goes and is kept, and Accept or Quit. Accept: noted, and then accepted
   * runs (the front door, or this game's report). Quit, or the window's close box: the module closes. Modal, so nothing
   * is played before the answer.
   */
  static void notice(java.awt.Component owner, Runnable accepted) {
    if (noticeOpen) return;
    noticeOpen = true;
    String[] o = { I18n.t("ui.notice.accept"), I18n.t("ui.notice.quit") };
    JOptionPane op = new JOptionPane(new Object[] { "<html><div style='width:540px'>" + I18n.t("ui.notice.text").replace("&", "&amp;").replace("<", "&lt;").replace("\n", "<br>") + "</div></html>", BugReports.reportNote() },
        JOptionPane.INFORMATION_MESSAGE, JOptionPane.DEFAULT_OPTION, null, o, o[0]);
    javax.swing.JDialog d = op.createDialog(owner, I18n.t("ui.notice.title"));
    d.setDefaultCloseOperation(javax.swing.WindowConstants.DO_NOTHING_ON_CLOSE);
    final boolean[] quit = { false };
    d.addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosing(java.awt.event.WindowEvent e) { quit[0] = true; d.dispose(); } });
    d.setVisible(true);   // modal
    noticeOpen = false;
    Object v = op.getValue();
    if (quit[0] || o[1].equals(v)) {
      GameModule gm = GameModule.getGameModule();
      javax.swing.JFrame w = gm == null ? null : gm.getPlayerWindow();
      if (w != null) SwingUtilities.invokeLater(() -> w.dispatchEvent(new java.awt.event.WindowEvent(w, java.awt.event.WindowEvent.WINDOW_CLOSING)));
      return;
    }
    if (!o[0].equals(v)) return;   // closed by a program (the harnesses): asked again next time
    prefs().put("notice", NOTICE);
    prefs().put("agreed", "yes");
    if (accepted != null) accepted.run();
  }

  /** What goes, gathered on the event thread. */
  static final class Report {
    String key, title; Map<String, String> fields; byte[] picture; File folder; String base; File keepAt;
    /** The game's files as they were when the report was made (read on the event thread, right after the last save:
     *  read later, in the sending thread, a log being rewritten came out empty). */
    final Map<String, byte[]> files = new java.util.LinkedHashMap<>();
  }

  static Report build(CCNUEModule m, Game g, String key) {
    Report r = new Report();
    r.key = key;
    String code = g.scenario.code == null ? "" : g.scenario.code;
    r.title = title(m, g, key);
    File log = AutoLog.current != null ? AutoLog.current : closingLog;
    List<String> comments = comments(log);
    StringBuilder sum = new StringBuilder();
    String end = endLine(g);
    sum.append(end == null ? "The game ended." : end).append('\n');
    sum.append("\nSides: ").append(g.scenario.sideName.get(Side.TOP)).append(" v ").append(g.scenario.sideName.get(Side.BOTTOM));
    sum.append("\nPlayed: ").append(where(m));
    Side mine = m.playerSide();
    sum.append("\nReported from: ").append(mine != null && (OnlineTable.others().size() > 0 || m.aiSide() != null) ? "the " + g.scenario.sideName.get(mine) + " player's computer" : "the computer that played both sides");
    sum.append("\nLength: ").append((g.turn() + 1) / 2).append(" turns, ").append(g.historySize()).append(" actions");
    sum.append("\nUndos: ").append(ccue.vassal.GameFiles.undos().size());
    sum.append("\nComments: ").append(comments.size());
    r.fields = ccue.vassal.ReportRelay.fields();
    r.fields.put("what-happened", sum.toString());
    r.fields.put("comments", comments.isEmpty() ? "_None._" : String.join("\n", comments));
    r.fields.put("scenario", BugReports.scenario());
    r.fields.put("environment", BugReports.environment());
    r.fields.put("game-state", BugReports.state(null, log) + "\nOptions: " + new java.util.TreeSet<>(g.options()));
    r.fields.put("debug", ccnue.ui.GamePanel.debugText(g));
    try {
      ByteArrayOutputStream b = new ByteArrayOutputStream();
      javax.imageio.ImageIO.write(m.flow.picture(g), "jpg", b);
      r.picture = b.toByteArray();
    } catch (Exception | Error e) { r.picture = null; }
    if (log != null) { r.folder = log.getParentFile(); r.base = LogNames.beside(log, "").getName(); r.keepAt = LogNames.beside(log, " test report.zip"); snapshot(r); }
    else r.keepAt = new File(AutoLog.folder(m.scenarioName), "CCN" + LogNames.part(code) + "-" + key + " test report.zip");
    // (no save of the game: VASSAL asks for a save's comments, and the log replays the game from its start anyway)
    // the tracker is public: this computer's home folder (the player's account name) leaves every path
    String home = System.getProperty("user.home");
    if (home != null && home.length() > 1) r.fields.replaceAll((k, v) -> v == null ? null : v.replace(home, "~"));
    // and the players' names leave the text: each becomes its side's name (the files keep them, privately)
    Map<String, String> names = names(m, g);
    String logName = r.base, plain = "CCN" + LogNames.part(code) + "-game";
    r.fields.replaceAll((k, v) -> v == null ? null : anon(logName == null || logName.isEmpty() ? v : v.replace(logName, plain), names));
    return r;
  }

  /**
   * The players' #comments (Mark, Epic Medellín, 17 Dec 2026: the report said "Comments: 0" with ten in the game). A
   * report offered at the game's close comes after the automatic log has ended, which empties the chat kept in memory,
   * so the comments are read from the saved chat beside the log ("&lt;name&gt; chat.txt"), the one the player keeps.
   */
  static List<String> comments(File log) {
    List<String> live = ActionComments.inChat();
    if (log == null) return live;
    File chat = LogNames.beside(log, " chat.txt");
    if (!chat.isFile()) return live;
    try {
      List<String> lines = java.nio.file.Files.readAllLines(chat.toPath(), java.nio.charset.StandardCharsets.UTF_8);
      List<String> saved = new java.util.ArrayList<>();
      for (String s : ccue.vassal.ActionComments.fromChat(lines)) saved.add(s.replaceFirst("\\*\\* \\(bot\\)", "** (Computer Opponent)"));
      return saved.size() >= live.size() ? saved : live;
    } catch (java.io.IOException | RuntimeException e) { return live; }
  }

  /** The issue's title: "[CCN UE 0.1.327] Test report: Bailén (S101) #a1b2c3" (the key at the end: the relay knows the game by it). */
  static String title(CCNUEModule m, Game g, String key) {
    String code = g.scenario.code == null ? "" : g.scenario.code;
    return "[" + BugReports.MODULE + " " + CCNUEModule.VERSION + "] Test report: " + (m.scenarioName == null ? g.scenario.name : m.scenarioName)
        + (code.isEmpty() ? "" : " (" + code + ")") + " #" + key;
  }

  /** Each player's name, as it may appear in the text, and the side it becomes. */
  static Map<String, String> names(CCNUEModule m, Game g) {
    Map<String, String> n = new java.util.LinkedHashMap<>();
    for (Side s : Side.values()) {
      String side = g.scenario.sideName.get(s);
      for (String who : new String[] { m.humanPlayer(s), m.shownPlayer(s) }) if (who != null && !who.isEmpty()) n.merge(who, side, (x, y) -> x.equals(y) ? x : "a player");   // both sides: "a player"
    }
    for (Map.Entry<String, String> e : m.seatNames.entrySet()) if (e.getValue() != null && !e.getValue().isEmpty()) n.putIfAbsent(e.getValue(), e.getKey());
    try { Object me = GameModule.getGameModule().getPrefs().getValue(GameModule.REAL_NAME); if (me != null && !String.valueOf(me).isEmpty()) n.putIfAbsent(String.valueOf(me), "a player"); } catch (RuntimeException ignored) { }
    for (String side : g.scenario.sideName.values()) n.remove(side);   // a side's own name stays
    return n;
  }
  /** The text with each name (as a whole word) replaced by its side; longest names first. */
  static String anon(String text, Map<String, String> names) {
    List<String> keys = new ArrayList<>(names.keySet());
    keys.sort((a, b) -> b.length() - a.length());
    for (String k : keys) {
      if (k.trim().length() < 2) continue;
      text = text.replaceAll("(?<![\\p{L}\\p{N}])" + java.util.regex.Pattern.quote(k) + "(?![\\p{L}\\p{N}])", java.util.regex.Matcher.quoteReplacement(names.get(k)));
    }
    return text;
  }

  /** The game's files (those named after its log, in its folder), read now. */
  static void snapshot(Report r) {
    File[] in = r.folder == null ? null : r.folder.listFiles();
    if (in == null) return;
    java.util.Arrays.sort(in);
    long total = 0;
    for (File f : in) {
      if (!f.isFile() || !f.getName().startsWith(r.base) || !ccue.vassal.TestReport.zipType(f.getName())) continue;   // only game file types (core v0.93.0): not its film, Report.html, pictures or a kept report zip
      if (total + f.length() > ZIP_LIMIT) continue;
      try { byte[] b = Files.readAllBytes(f.toPath()); r.files.put(f.getName(), b); total += b.length; } catch (Exception ignored) { }
    }
  }

  static void send(Report r) {
    byte[] zip;
    try { zip = zip(r); } catch (Exception e) { zip = null; }
    List<ccue.vassal.ReportRelay.Attachment> files = new ArrayList<>();
    if (zip != null) files.add(new ccue.vassal.ReportRelay.Attachment("game files.zip", zip));
    if (r.picture != null && r.picture.length < 2_000_000) files.add(new ccue.vassal.ReportRelay.Attachment("battlefield.jpg", r.picture));
    String line;
    try {
      ccue.vassal.ReportRelay.Result res;
      try { res = ccue.vassal.ReportRelay.send(RELAY_MODULE, "test", r.title, r.fields, files); }
      catch (ccue.vassal.ReportRelay.Failed f) {
        // a relay from before test reports (fairplay-service 0.2.0) knows only problems and requests
        if (f.status != 400 || !String.valueOf(f.getMessage()).contains("kind")) throw f;
        Map<String, String> asProblem = ccue.vassal.ReportRelay.fields();
        asProblem.putAll(r.fields);
        asProblem.put("what-happened", "Test report (alpha), sent at the end of a game.\n\n" + r.fields.get("what-happened") + "\n\nPlayers' comments:\n" + r.fields.get("comments"));
        asProblem.remove("comments");
        res = ccue.vassal.ReportRelay.send(RELAY_MODULE, "problem", r.title, asProblem, files);
      }
      record(r.key, res.issue);
      line = res.issue <= 0 ? I18n.t("ui.test.joined")   // another player's copy, waiting for the game's issue to open
          : I18n.t("ui.test.sent", "#" + res.issue, res.url == null ? BugReports.REPO + "/issues/" + res.issue : res.url);
    } catch (ccue.vassal.ReportRelay.Failed f) {
      String kept = keep(r, zip);
      line = I18n.t("ui.test.failed", f.status == 0 ? f.getMessage() : f.status + ": " + f.getMessage(), kept == null ? "-" : kept);
    }
    String l = line;
    SwingUtilities.invokeLater(() -> { GameModule gm = GameModule.getGameModule(); if (gm != null) gm.warn(l); });
  }

  /** All the game's files (those named after its log, in its folder), and the debug details. */
  static byte[] zip(Report r) throws Exception {
    ByteArrayOutputStream b = new ByteArrayOutputStream();
    try (ZipOutputStream z = new ZipOutputStream(b)) {
      for (Map.Entry<String, byte[]> f : r.files.entrySet()) { z.putNextEntry(new ZipEntry(f.getKey())); z.write(scrub(f.getKey(), f.getValue())); z.closeEntry(); }
      z.putNextEntry(new ZipEntry("debug details.txt")); z.write(r.fields.get("debug").getBytes(StandardCharsets.UTF_8)); z.closeEntry();
    }
    return b.toByteArray();
  }

  /** A text file's paths with the home folder as ~ (the chat's first line names the log's full path: cc-ue-issues #14);
   *  the VASSAL log and other files as they are. */
  static byte[] scrub(String name, byte[] b) {
    if (ccue.vassal.RosterScrub.gameFile(name)) return ccue.vassal.RosterScrub.scrub(b);   // the players' VASSAL passwords out (core fair-play.md rule 11)
    String home = System.getProperty("user.home");
    if (home == null || home.length() < 2 || !(name.endsWith(".txt") || name.endsWith(".md") || name.endsWith(".undo"))) return b;
    return new String(b, StandardCharsets.UTF_8).replace(home, "~").getBytes(StandardCharsets.UTF_8);
  }
  /** The report kept beside the game's log when it couldn't be sent; its path, or null. */
  static String keep(Report r, byte[] zip) {
    if (zip == null || r.keepAt == null) return null;
    try {
      r.keepAt.getParentFile().mkdirs();
      try (ZipOutputStream z = new ZipOutputStream(new java.io.FileOutputStream(r.keepAt))) {
        z.putNextEntry(new ZipEntry("game files.zip")); z.write(zip); z.closeEntry();
        StringBuilder t = new StringBuilder(r.title).append("\n\n");
        for (Map.Entry<String, String> e : r.fields.entrySet()) if (!e.getKey().equals("debug")) t.append("### ").append(e.getKey()).append("\n\n").append(e.getValue()).append("\n\n");
        z.putNextEntry(new ZipEntry("report.txt")); z.write(t.toString().getBytes(StandardCharsets.UTF_8)); z.closeEntry();
        if (r.picture != null) { z.putNextEntry(new ZipEntry("battlefield.jpg")); z.write(r.picture); z.closeEntry(); }
      }
      return r.keepAt.getAbsolutePath();
    } catch (Exception e) { return null; }
  }

  /** The closing log line (in English), or null. */
  static String endLine(Game g) {
    List<ccue.engine.Msg> ms = g.logMsgs(); List<String> l = g.log();
    for (int i = Math.min(ms.size(), l.size()) - 1; i >= 0; i--) if (BattleReport.END.contains(ms.get(i).key)) return l.get(i);
    return null;
  }
  static String where(CCNUEModule m) {
    if (!OnlineTable.others().isEmpty()) return "online";
    if (m.aiSide() != null) return "against the computer (" + m.aiName() + ")";
    if (m.soloGame()) return "solo";
    return "on one computer";
  }

  /** A game's own key: its scenario and every action (six hex digits of their hash), the same on every client. */
  /** The game's key (Mark, 16 Nov 2026): the same as in its log's name, from its first action; every player's report of
   *  the game carries it. (Before: a hash of the whole game at its end.) */
  static String key(Game g) {
    String k = CCNUEModule.gameKey(g);
    if (!k.isEmpty()) return k;
    try {
      MessageDigest d = MessageDigest.getInstance("SHA-256");
      d.update(String.valueOf(g.scenario.code).getBytes(StandardCharsets.UTF_8));
      for (String a : g.encodedHistory()) { d.update((byte) '\n'); d.update(a.getBytes(StandardCharsets.UTF_8)); }
      byte[] h = d.digest();
      return String.format("%02x%02x%02x", h[0], h[1], h[2]);
    } catch (Exception e) { return Integer.toHexString(g.encodedHistory().hashCode()); }
  }
  static File record() { return new File(AutoLog.base(), ".test-reports.txt"); }
  static boolean sent(String key) {
    try { return record().isFile() && Files.readAllLines(record().toPath()).stream().anyMatch(s -> s.startsWith(key + "\t")); } catch (Exception e) { return false; }
  }
  static void record(String key, int issue) {
    try { Files.write(record().toPath(), (key + "\t" + issue + "\t" + java.time.LocalDateTime.now().withNano(0) + System.lineSeparator()).getBytes(StandardCharsets.UTF_8), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND); } catch (Exception ignored) { }
  }
}

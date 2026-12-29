// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;
import ccue.vassal.LogNames;
import ccue.vassal.ChatLog;

import VASSAL.build.GameModule;
import VASSAL.build.module.BasicLogger;
import ccnue.ui.I18n;
import ccnue.ui.ViewOptions;
import java.io.File;
import java.lang.reflect.Field;
import java.util.List;

/**
 * Every game is logged without asking: Documents/C&amp;C Ultimate Edition for Vassal/Napoleonics/&lt;scenario&gt;/&lt;name&gt;/&lt;name&gt;.vlog (names: {@link LogNames}), a standard VASSAL log file
 * (open it with File › Load Saved Game to step through it). The file is rewritten after each action, so it is
 * always complete, even if VASSAL is closed without ending the log. On by default (Preferences › CCN Ultimate Edition).
 *
 * VASSAL's logger has no API to start a log on a given file without a file chooser, so this sets the logger's own
 * fields as its "Begin logfile" does (VASSAL 3.8 BasicLogger.beginOutput), with the file chosen here.
 */
final class AutoLog {
  private AutoLog() {}
  static File current;
  /** The game as the log began, encoded: VASSAL's write() appends the moves to its starting state each time it runs, so
   *  a fresh copy is put back before every save (otherwise the moves would be written again and again). */
  private static String startState;
  private static int retries;

  // ---- results timeline (cc-ue-core docs/results-format.md): "Game NNN.times" and "Game NNN.seats" beside the log
  /** The game's history size now, and this computer's {side, seats} (null: no side, e.g. an observer); set by the module. */
  static java.util.function.IntSupplier historySize = () -> 0;
  static java.util.function.Supplier<String[]> seat = () -> null;
  private static ccue.results.TimelineRecorder rec;
  private static int seen = -1;
  private static String seatsWritten;

  /** After actions were applied here: time each new one (local = made on this computer), and note any change of seat. */
  static void actions(boolean local) {
    if (rec == null) return;
    int n = historySize.getAsInt();
    for (int i = seen + 1; i < n; i++) rec.action(i, local);   // the recorder keeps the first time seen (undo/redo)
    seen = Math.max(seen, n - 1);
    seatsNow(n);
  }
  /** This computer's side or seats may have changed (side change, hot seat, AI take-over): noted from action from on. */
  static void seatsNow(int from) {
    if (rec == null) return;
    String[] s = seat.get(); String key = s == null ? null : s[0] + "\t" + s[1];
    if (key == null || key.equals(seatsWritten)) return;
    seatsWritten = key; rec.seats(Math.max(0, from), s[0], s[1]);
  }

  /** The logs folder (Mark, 4 Nov 2026: the player chooses it; Preferences). Default (Mark, 24 Nov 2026; core LogFolders):
   *  Documents/C&amp;C Ultimate Edition for Vassal/Napoleonics, into which the old default Documents/CCNUE Logs is moved
   *  the first time it is used in a session. A folder the player chose is never moved. */
  static File chosen;
  static final String GAME = "Napoleonics", OLD = "CCNUE Logs";
  static File defaultBase() { return ccue.vassal.LogFolders.of(GAME); }
  /** The player's own Documents folder, as each system has it (core LogFolders.documents, from CCN 5 Nov 2026). */
  static File documents() { return ccue.vassal.LogFolders.documents(); }
  /** Is this path the old default (Documents/CCNUE Logs), as Preferences may have stored it before 24 Nov 2026? */
  static boolean oldDefault(String path) {
    if (path == null || path.trim().isEmpty()) return false;
    File f = new File(path.trim()).getAbsoluteFile();
    return f.equals(new File(documents(), OLD).getAbsoluteFile()) || f.equals(new File(new File(System.getProperty("user.home"), "Documents"), OLD).getAbsoluteFile());
  }
  static File base() {
    if (chosen != null && !chosen.getPath().trim().isEmpty() && !oldDefault(chosen.getPath())) return chosen;
    return ccue.vassal.LogFolders.forGame(GAME, OLD);
  }
  private static boolean movedTold;
  /** Once a session, after the old folder was moved: say where the games went (and what stayed behind). */
  static void tellMoved(GameModule gm) {
    if (movedTold) return; movedTold = true;
    ccue.vassal.LogFolders.Moved m = ccue.vassal.LogFolders.moved(GAME);
    if (m == null || gm == null) return;
    if (m.any()) gm.warn(I18n.t("ui.log.moved", m.from.getPath(), m.to.getPath()));
    if (!m.left.isEmpty()) gm.warn(I18n.t("ui.log.movedLeft", m.left.size(), m.from.getPath()));
  }
  static boolean fellBack;
  static boolean usable(File dir) { return (dir.isDirectory() || dir.mkdirs()) && dir.canWrite(); }
  static boolean on() { return ViewOptions.on(ViewOptions.Opt.AUTO_LOG); }

  /** No "Start new logfile?" question at the start of a session while automatic logging is on. */
  static void quietPrompts() {
    try {
      if (on()) { GameModule.getGameModule().getPrefs().setValue("PromptNewLogAtStart", Boolean.FALSE); GameModule.getGameModule().getPrefs().setValue("PromptNewLogEnd", Boolean.FALSE); }
    } catch (RuntimeException ignored) { }
  }

  /** The logs folder for a scenario: &lt;logs folder&gt;/&lt;scenario name&gt;. */
  static File folder(String scenario) {
    String safe = scenario == null ? "Unknown" : scenario.replace("\u2014", "-").replace("\u2013", "-").replaceAll("[\\\\/:*?\"<>|]", "-").trim();
    if (safe.length() > 80) safe = safe.substring(0, 80).trim();
    return new File(base(), safe);
  }
  /** The game's {scenario code, player 1 (TOP), player 2 (BOTTOM), game key} for its log name (set by the module), or null. */
  static java.util.function.Supplier<String[]> names = () -> null;
  /**
   * The next free game in the folder (Mark, 11 Nov 2026): "CCN&lt;code&gt;-&lt;player 1&gt;Vs&lt;player 2&gt;-&lt;yymmdd&gt;&lt;NN&gt;/" with
   * the log and its companions inside ({@link LogNames}); NN counts the games with the same scenario, players and day. Logs made
   * before then ("Game NNN/Game NNN.vlog" from 9 Nov 2026, "Game NNN.vlog" loose before that) keep their names.
   */
  static File nextFile(File dir) {
    int n = LogNames.next(dir);
    String[] nm = null; try { nm = names.get(); } catch (RuntimeException ignored) { }
    java.time.LocalDate day = java.time.LocalDate.now();
    if (nm != null && nm.length > 3 && nm[3] != null && !nm[3].isEmpty()) {   // by the game's key (Mark, 16 Nov 2026): one folder per game, its sessions inside
      String name = LogNames.name("CCN", nm[0], nm[1], nm[2], nm[3]);
      File game = new File(dir, name);
      if (!game.isDirectory() && !game.mkdirs()) return LogNames.session(dir, name);
      return LogNames.session(game, name);
    }
    String name = nm == null ? String.format("Game %03d", n) : LogNames.name("CCN", nm[0], nm[1], nm[2], day, LogNames.nextFor(dir, LogNames.stem("CCN", nm[0], nm[1], nm[2], day)));   // NN: games with the same scenario, players and day (Q133)
    File game = new File(dir, name);
    if (!game.isDirectory() && !game.mkdirs()) return new File(dir, name + ".vlog");   // cannot make the folder: beside the others
    return new File(game, name + ".vlog");
  }

  /**
   * The game's log for Help › Report an issue… (Mark, 18 Dec 2026: the computer's reasons, "&lt;log&gt;.why", must go with a
   * report): the log being written; else, for a game opened from its log (a log replayed is not logged again) or with
   * logging off, the newest log in the game's own folder in this scenario's logs folder, found by the game's key, so
   * the report carries that game's files, its earlier sessions and the computer's reasons among them. Null if none.
   */
  static File forReport(String scenario) {
    if (current != null) return current;
    String[] nm = null; try { nm = names.get(); } catch (RuntimeException ignored) { }
    if (nm == null || nm.length < 4 || nm[3] == null || nm[3].isEmpty() || scenario == null) return null;
    String key = "-" + nm[3];
    File[] games = folder(scenario).listFiles(f -> f.isDirectory() && f.getName().endsWith(key));
    File best = null;
    if (games != null) for (File g : games) {
      File[] logs = g.listFiles(f -> f.isFile() && f.getName().endsWith(".vlog") && !ccue.vassal.TestReport.v4Copy(f.getName()));
      if (logs != null) for (File l : logs) if (best == null || l.lastModified() > best.lastModified()) best = l;
    }
    return best;
  }

  /** Start logging this game (a new game, or a saved game opened to continue it). Not while a log is being replayed. */
  static void begin(String scenario) { begin(scenario, false); }
  /** startedHere: this computer has just made the START action (else a save, log or received game is continued). */
  static void begin(String scenario, boolean startedHere) {
    if (Boolean.getBoolean("ccnue.debugLog")) System.err.println("AUTOLOG begin on=" + on() + " scen=" + scenario);
    if (!on()) return;
    GameModule gm = GameModule.getGameModule(); if (gm == null) return;
    BasicLogger bl = gm.getBasicLogger();
    if (Boolean.getBoolean("ccnue.debugLog")) System.err.println("AUTOLOG logger=" + bl + " logging=" + (bl != null && bl.isLogging()) + " replaying=" + (bl != null && bl.isReplaying()));
    if (bl == null || bl.isLogging() || bl.isReplaying()) return;
    try {
      File dir = folder(scenario);
      if (!usable(dir) && !base().getAbsoluteFile().equals(defaultBase().getAbsoluteFile())) {   // the chosen folder cannot be written (gone, a drive not there): the default folder
        File was = chosen; chosen = null; dir = folder(scenario);
        if (!fellBack) { fellBack = true; gm.warn(ccnue.ui.I18n.t("ui.log.fallback", was.getPath(), dir.getParent())); }
      }
      if (!usable(dir)) return;
      File f = nextFile(dir);
      VASSAL.command.Command start = gm.getGameState().isGameStarted() ? gm.getGameState().getRestoreCommand() : null;
      if (start == null) {   // a saved game still loading: try again when it has finished
        if (retries++ < 20) { javax.swing.Timer t = new javax.swing.Timer(500, e -> begin(scenario, startedHere)); t.setRepeats(false); t.start(); }
        return;
      }
      retries = 0;
      set(bl, "outputFile", f);
      ((List<?>) get(bl, "logOutput")).clear();
      set(bl, "nextUndo", -1);
      startState = gm.encode(start);
      set(bl, "beginningState", start);
      set(bl, "dontUndoPast", 0);
      action(bl, "undoAction", false);
      action(bl, "endLogAction", false);   // the log ends and is saved by itself; no "save the log?" question on closing
      action(bl, "newLogAction", false);
      gm.setGameFile(f.getName(), GameModule.GameFileMode.LOGGING_GAME);
      Object prompt = gm.getPrefs().getValue("promptLogComment");
      try { gm.getPrefs().setValue("promptLogComment", Boolean.FALSE); } catch (RuntimeException ignored) { }
      set(bl, "metadata", new VASSAL.build.module.metadata.SaveMetaData());
      try { if (prompt != null) gm.getPrefs().setValue("promptLogComment", prompt); } catch (RuntimeException ignored) { }
      current = f;
      undoRecord.clear();   // a new log, a new game: the undos noted are this game's (Czarnowo, 17 Nov 2026: a new game's report listed the last game's)
      ChatLog.saveTo(LogNames.beside(f, " chat.txt").toPath());   // the chat, indexed, saved beside the log as it goes
      startTimeline(f, startedHere);
      tellMoved(gm);
      gm.warn(I18n.t("ui.module.autoLog", f.getPath()));
      bl.write();
    } catch (Exception | LinkageError e) {
      current = null;
      if (Boolean.getBoolean("ccnue.debugLog")) e.printStackTrace();
      gm.warn(I18n.t("ui.module.autoLogFailed", String.valueOf(e.getMessage())));
    }
  }

  /** The timeline for a new log file: a fresh game is timed from START; a continued one starts with RESUME. */
  private static void startTimeline(File f, boolean startedHere) {
    try {
      rec = new ccue.results.TimelineRecorder(f.toPath()); seatsWritten = null;
      int n = historySize.getAsInt();
      if (startedHere && n == 1) { rec.action(0, true); seen = 0; }
      else { rec.resume(n); seen = n - 1; }
      seatsNow(n - 1 < 0 ? 0 : (startedHere ? 0 : n));
    } catch (RuntimeException e) { rec = null; }
  }

  /**
   * Save the log after an action, so it is complete whenever the game is closed: compressed and written in the
   * background (core LogSaver, v0.45.1; Mark, 24 Nov 2026: VASSAL rewrites and compresses the whole log each time, which
   * held the screen's thread longer the longer the game). At the game's end it is written at once.
   */
  static void flushSoon() { flush(true); }
  /** Save the log now (a report, the results, the game's end). */
  static void flush() { flush(false); }
  static void flush(boolean background) {
    GameModule gm = GameModule.getGameModule(); if (gm == null || current == null) return;
    BasicLogger bl = gm.getBasicLogger();
    ccnue.engine.Game g = game.get();
    // (hidden hands: the end-of-game exports wait for the published cards, recorded in the game once both seats agree)
    boolean over = g != null && g.phase() == ccnue.engine.Game.Phase.OVER && (!g.hiddenHands() || g.hiddenPublished());
    final File f = current;
    Runnable after = () -> { if (over) { scrub(f); v5(g, f); v4(g, f); battleLog(g, f); } };
    try {
      if (bl == null || !current.equals(get(bl, "outputFile"))) { current = null; rec = null; return; }   // the game was closed or another log begun
      fillOpen(bl);
      if (startState != null) { VASSAL.command.Command b = gm.decode(startState); b.append(CCNUEModule.timesAll()); set(bl, "beginningState", b); }   // with the game's times as they are now
      LogParts.keepWhole(bl);   // every part of a logged compound reaches the file (seat changes; until core's LogSaver does it)
      try {
        if (background && !over) { ccue.vassal.LogSaver.write(bl, after, e -> saveFailed(gm, e)); return; }
        ccue.vassal.LogSaver.writeNow(bl, () -> write(bl));
      } finally { LogParts.keepWhole(bl); }
    } catch (Exception e) { saveFailed(gm, e); return; }   // tried again after the next action
    after.run();
  }

  /**
   * A seat that was open when the log was named has been taken (Mark, 16 Nov 2026: Corunna logged as "OpenVsMarkB",
   * the game started before Nick was back in the room): the game's folder and files take the player's name. Only "Open"
   * is replaced; a name already given is never changed (a player who leaves and another who sits keep the first name).
   */
  static void fillOpen(BasicLogger bl) {
    if (current == null) return;
    String[] nm; try { nm = names.get(); } catch (RuntimeException e) { return; }
    if (nm == null || nm.length < 4 || nm[3] == null || nm[3].isEmpty()) return;
    File dir = current.getParentFile(); if (dir == null) return;
    String have = dir.getName(), p1 = nm[1], p2 = nm[2];
    String want = LogNames.name("CCN", nm[0], p1, p2, nm[3]);
    if (have.equals(want) || !have.contains("Open")) return;
    String to = null;   // the name with only its Open parts filled
    for (String[] c : new String[][] { { "Open", p2 }, { p1, "Open" }, { "Open", "Open" } })
      if (have.equals(LogNames.name("CCN", nm[0], c[0], c[1], nm[3]))) {
        String n1 = "Open".equals(c[0]) ? p1 : c[0], n2 = "Open".equals(c[1]) ? p2 : c[1];
        to = LogNames.name("CCN", nm[0], n1, n2, nm[3]);
      }
    if (to == null || to.equals(have)) return;
    File newDir = new File(dir.getParentFile(), to);
    if (newDir.exists()) return;
    try {
      java.nio.file.Files.move(dir.toPath(), newDir.toPath());
      File[] fs = newDir.listFiles();
      if (fs != null) for (File f : fs) if (f.getName().startsWith(have)) f.renameTo(new File(newDir, to + f.getName().substring(have.length())));
      String cur = current.getName();
      File moved = new File(newDir, cur.startsWith(have) ? to + cur.substring(have.length()) : cur);
      current = moved;
      set(bl, "outputFile", moved);
      GameModule gm = GameModule.getGameModule(); if (gm != null) gm.setGameFile(moved.getName(), GameModule.GameFileMode.LOGGING_GAME);
      ChatLog.moveTo(LogNames.beside(moved, " chat.txt").toPath());
      if (rec != null) rec = new ccue.results.TimelineRecorder(moved.toPath());
      LOG.info("CCNue: the game log is now named " + to + " (was " + have + ")");
    } catch (Exception e) { LOG.warn("CCNue: the game log could not be renamed from " + have, e); }
  }

  /**
   * A finished game's file without the players' VASSAL passwords (Mark, 19 Nov 2026; cc-ue-core RosterScrub, fair-play.md
   * rule 11): each becomes the lower-case side it took ("french", "allies"). Players share these files; a finished game
   * never needs its passwords (a replay does not look at seats). Each save of the log after the game is over is scrubbed.
   */
  static void scrub(File f) {
    if (f == null || !f.isFile()) return;
    try { if (ccue.vassal.RosterScrub.scrubFile(f)) LOG.info("CCNue: players' passwords replaced by their sides in " + f.getName()); }
    catch (Exception e) { LOG.warn("CCNue: the players' passwords could not be taken out of " + f.getName(), e); }
  }

  /** Saves that failed in a row; the player is told once (Mark, 16 Nov 2026: two logs stopped half-way, unnoticed). */
  private static int failures; private static boolean told;
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(AutoLog.class);
  /**
   * The log written. VASSAL's own save takes an exclusive lock on the file, which a folder kept by a cloud service
   * (iCloud's Documents, OneDrive, Dropbox) can refuse while it is uploading the file: then the log is written to a
   * temporary file and copied into place, which needs no lock (cc-ue-issues #18, #19: both logs stopped there).
   */
  static void write(BasicLogger bl) throws Exception {
    try { bl.write(); }
    catch (Exception locked) {
      File tmp = File.createTempFile("ccnue-log", ".vlog");
      try {
        set(bl, "outputFile", tmp);
        LogParts.keepWhole(bl);   // the failed write has already wrapped (and stripped) the log's compounds
        try { bl.write(); } finally { set(bl, "outputFile", current); }
        java.nio.file.Files.copy(tmp.toPath(), current.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        LOG.info("CCNue: the game log was saved by copy (" + locked + ")");
      } finally { tmp.delete(); }
    }
    if (failures > 0) { failures = 0; GameModule gm = GameModule.getGameModule(); if (told && gm != null) gm.warn(I18n.t("ui.module.logSavedAgain")); told = false; }
  }
  /** A save that failed: in VASSAL's error log each time, and once in the chat, with where the log is. */
  static void saveFailed(GameModule gm, Exception e) {
    failures++;
    LOG.warn("CCNue: the game log could not be saved to " + current + " (" + failures + " in a row)", e);
    if (!told && gm != null) { told = true; gm.warn(I18n.t("ui.module.logSaveFailed", String.valueOf(e.getMessage()), current == null ? "-" : current.getPath())); }
  }

  /**
   * The battle log beside the log, "&lt;name&gt; battle.txt": each line in English with the index of the action that wrote
   * it (t3.2.57), so the chat and the log can be matched to it. Written when the game ends and when it is closed.
   */
  static void battleLog(ccnue.engine.Game g, File log) {
    if (g == null || log == null) return;
    try { java.nio.file.Files.write(LogNames.beside(log, " battle.txt").toPath(), ccnue.results.BattleReport.logText(g).getBytes(java.nio.charset.StandardCharsets.UTF_8)); } catch (Exception ignored) { }
  }

  /**
   * This game's log is finished (Mark, 11 Nov 2026: the chat and battle log saved at game end or close): its files
   * are written, and the logger is let go so the next game (a restart, the return game of a Match) begins a log of its
   * own. Nothing happens when no game is being logged here.
   */
  static void end(ccnue.engine.Game g) {
    File f = current;
    if (f == null) { ChatLog.saveTo(null); return; }
    flush();
    battleLog(g, f);
    ChatLog.saveTo(null);
    GameModule gm = GameModule.getGameModule();
    BasicLogger bl = gm == null ? null : gm.getBasicLogger();
    try {
      if (bl != null && f.equals(get(bl, "outputFile"))) {
        ((List<?>) get(bl, "logOutput")).clear();
        set(bl, "outputFile", null); set(bl, "beginningState", null); set(bl, "nextUndo", -1);
        action(bl, "newLogAction", true);
      }
    } catch (Exception ignored) { }
    current = null; rec = null; startState = null; seen = -1;
  }

  // ---- undone steps (Mark, 7 Nov 2026): kept for debugging, out of the VASSAL log
  /** Every undo this session: "time, from step, by, the undone actions" (also in the bug report). */
  static final List<String> undoRecord = new java.util.ArrayList<>();
  /** The steps from step "at" on were undone: noted (Game NNN.undo beside the log, and for the bug report) and taken
   *  out of the VASSAL log, so the log and its replays show the game as finally played. */
  static void undone(int at, List<String> actions, String by) {
    String when = java.time.LocalDateTime.now().withNano(0).toString();
    StringBuilder sb = new StringBuilder(when).append("\tundo from step ").append(at).append(" (").append(actions.size()).append(" step").append(actions.size() == 1 ? "" : "s").append(")").append(by == null || by.isEmpty() ? "" : " by " + by).append('\n');
    for (String a : actions) sb.append('\t').append(a).append('\n');
    undoRecord.add(sb.toString());
    BotWhy.undone(at);   // the computer's reasons for those steps stay, marked undone (#449)
    File f = current;
    if (f != null) {
      String n = f.getName(); File u = new File(f.getParentFile(), (n.endsWith(".vlog") ? n.substring(0, n.length() - 5) : n) + ".undo");
      try { java.nio.file.Files.write(u.toPath(), sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND); } catch (Exception ignored) { }
    }
    dropFromLog(actions.size());
  }
  /** Take the last n actions out of the VASSAL log being written (other entries, e.g. chat, stay). */
  @SuppressWarnings("unchecked")
  static void dropFromLog(int n) {
    GameModule gm = GameModule.getGameModule(); if (gm == null || n <= 0) return;
    BasicLogger bl = gm.getBasicLogger(); if (bl == null) return;
    try {
      List<VASSAL.command.Command> out = (List<VASSAL.command.Command>) get(bl, "logOutput");
      for (int i = out.size() - 1; i >= 0 && n > 0; i--) if (out.get(i) instanceof CCNUEModule.ActionCmd) { out.remove(i); n--; }
      set(bl, "nextUndo", -1);
    } catch (Exception ignored) { }
  }

  // ---- the "_v5" log (cc-ue-core docs/legacy-logs.md): the game as a log for the CCN v5 module, beside the autolog
  /** The game in play (set by the module). */
  static java.util.function.Supplier<ccnue.engine.Game> game = () -> null;
  /** The CCN v5 module chosen in the preferences, or null (then the newest one in VASSAL's module library). */
  static File v5Chosen;
  /** The autolog a _v5 log was made (or refused) for: once per log. */
  private static File v5Done;
  /** At the end of a game: write "Game NNN_v5.vlog" beside the log, in the background; one chat line either way. */
  static void v5(ccnue.engine.Game g, File log) {
    if (log == null || log.equals(v5Done)) return;
    v5Done = log;
    final List<String> history = new java.util.ArrayList<>(g.encodedHistory()); final ccnue.engine.Scenario sc = g.scenario;
    final List<ccue.vlog.Seats.Seat> seats = seats();
    Thread t = new Thread(() -> {
      String msg;
      File m = v5Module();
      java.nio.file.Path out = ccnue.legacy.V5Export.outputFor(log.toPath());
      if (m == null) msg = I18n.t("ui.log.v5.noModule");
      else {
        String setup = null;
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(m)) { setup = ccnue.legacy.V5Export.setupName(z, sc.code); } catch (Exception e) { /* below */ }
        if (setup == null) msg = I18n.t("ui.log.v5.noSetup", sc.code, m.getName());
        else {
          java.nio.file.Path tmp = out.resolveSibling(out.getFileName() + ".part");
          try {
            try (java.io.OutputStream os = new java.io.BufferedOutputStream(java.nio.file.Files.newOutputStream(tmp))) { ccnue.legacy.V5Export.export(history, sc, m.toPath(), os, seats); }
            java.nio.file.Files.move(tmp, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            msg = I18n.t("ui.log.v5.written", out.toString());
          } catch (Exception | OutOfMemoryError e) {
            try { java.nio.file.Files.deleteIfExists(tmp); } catch (Exception ignored) { }
            msg = I18n.t("ui.log.v5.failed", String.valueOf(e.getMessage()));
          }
        }
      }
      final String say = msg;
      javax.swing.SwingUtilities.invokeLater(() -> { GameModule gm = GameModule.getGameModule(); if (gm != null) gm.warn(say); });
    }, "ccnue-v5-log");
    t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
  }
  // ---- the "_v4" log: the game as a log for the classic CCN v4.2.11 module, or for CCN Epic v4 when it was played on
  // an Epic board (Mark, 30 Nov 2026: "it would need an epic variant too"). Silent when the player has no such module.
  /** The CCN v4 and Epic v4 modules chosen in the preferences, or null (then the newest one in VASSAL's module library). */
  static File v4Chosen, epic4Chosen;
  private static File v4Done;
  /** At the end of a game: write "Game NNN_v4.vlog" beside the log, in the background, when the player has the module. */
  static void v4(ccnue.engine.Game g, File log) {
    if (log == null || log.equals(v4Done)) return;
    v4Done = log;
    final ccnue.legacy.V5Export.Target want = g.board.isEpic() ? ccnue.legacy.V5Export.Target.EPIC_V4 : ccnue.legacy.V5Export.Target.V4;
    final List<String> history = new java.util.ArrayList<>(g.encodedHistory()); final ccnue.engine.Scenario sc = g.scenario;
    final List<ccue.vlog.Seats.Seat> seats = seats();
    Thread t = new Thread(() -> {
      File m = legacyModule(want == ccnue.legacy.V5Export.Target.EPIC_V4 ? epic4Chosen : v4Chosen, want);
      if (m == null) return;   // no v4 module: nothing to say (most players have none)
      String msg;
      java.nio.file.Path out = ccnue.legacy.V5Export.outputFor(log.toPath(), want);
      String setup = null;
      try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(m)) { setup = ccnue.legacy.V5Export.setupName(z, sc.code); } catch (Exception e) { /* below */ }
      if (setup == null) msg = I18n.t("ui.log.v4.noSetup", sc.code, m.getName());
      else {   // played again in v4 itself, through its own controls (Mark, 1 Dec 2026); Epic in Epic v4 (Mark, 17 Dec 2026)
        V4Launch.Result r = V4Launch.run(log.toPath(), m, out, null, seats);
        String written = want == ccnue.legacy.V5Export.Target.EPIC_V4 ? "ui.log.v4.writtenEpic" : "ui.log.v4.written";
        msg = !r.ok() ? I18n.t("ui.log.v4.failed", String.valueOf(r.failure))
          : r.problems.isEmpty() ? I18n.t(written, out.toString()) : I18n.t("ui.v4log.differencesShort", out.toString(), r.problems.size());
        msg += " " + V4Launch.moduleLine(m);   // which v4 module and version (Mark, 18 Dec 2026)
      }
      final String say = msg;
      javax.swing.SwingUtilities.invokeLater(() -> { GameModule gm = GameModule.getGameModule(); if (gm != null) gm.warn(say); });
    }, "ccnue-v4-log");
    t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); t.start();
  }
  /**
   * The game's seats for the _v4 and _v5 logs (the export rule, cc-ue-core Seats; Mark, 2 Dec 2026): VASSAL's roster as
   * the game ends: each player's name with the side taken, for the names on the locked sides. The ids (VASSAL
   * passwords) are never read: every side of an exported file is locked with a random id (fair-play.md rule 11).
   */
  static List<ccue.vlog.Seats.Seat> seats() {
    List<ccue.vlog.Seats.Seat> out = new java.util.ArrayList<>();
    try {
      GameModule gm = GameModule.getGameModule(); if (gm == null) return out;
      for (VASSAL.build.module.PlayerRoster pr : gm.getComponentsOf(VASSAL.build.module.PlayerRoster.class))
        for (VASSAL.build.module.PlayerRoster.PlayerInfo pi : pr.getPlayers()) out.add(new ccue.vlog.Seats.Seat("", pi.playerName, pi.getSide()));
    } catch (Exception | LinkageError e) { /* none known: every side locked */ }
    return out;
  }

  /** The chosen module if it exists, else the newest module of that kind in VASSAL's module library, else null. */
  static File legacyModule(File chosen, ccnue.legacy.V5Export.Target want) {
    if (chosen != null) return chosen.isFile() ? chosen : null;
    File best = null; String bestVer = null;
    try {
      for (File f : EarlierModules.libraryModules()) {   // the Module Manager's list ("Modules": "modules" alone found nothing)
        String ver = legacyVersion(f, want);
        if (ver != null && (bestVer == null || compareVersions(ver, bestVer) > 0)) { best = f; bestVer = ver; }
      }
    } catch (Exception | LinkageError e) { return best; }
    return best;
  }
  /** The module's version if it is a module of that kind (by its moduledata), else null. */
  static String legacyVersion(File f, ccnue.legacy.V5Export.Target want) {
    if (!f.isFile() || !f.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".vmod")) return null;
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
      java.util.zip.ZipEntry e = z.getEntry("moduledata"); if (e == null) return null;
      if (z.getEntry("ccnue/vassal/CCNUEModule.class") != null) return null;   // UE itself
      String md = new String(z.getInputStream(e).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
      if (ccnue.legacy.V5Export.Target.of(md) != want) return null;
      java.util.regex.Matcher v = java.util.regex.Pattern.compile("<version>([^<]*)</version>").matcher(md);
      return v.find() ? v.group(1).trim() : null;
    } catch (Exception e) { return null; }
  }
  /** The chosen CCN v5 module if it exists, else the newest CCN v5 module in VASSAL's module library, else null. */
  static File v5Module() {
    if (v5Chosen != null) return v5Chosen.isFile() ? v5Chosen : null;
    File best = null; String bestVer = null;
    try {
      for (File f : EarlierModules.libraryModules()) {   // the Module Manager's list ("Modules": "modules" alone found nothing)
        String ver = v5Version(f);
        if (ver != null && (bestVer == null || compareVersions(ver, bestVer) > 0)) { best = f; bestVer = ver; }
      }
    } catch (Exception | LinkageError e) { return best; }
    return best;
  }
  /** The module's version if it is a CCN v5 module (its moduledata: a Napoleonics module, version 5.x, not UE), else null. */
  static String v5Version(File f) {
    if (!f.isFile() || !f.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".vmod")) return null;
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
      java.util.zip.ZipEntry e = z.getEntry("moduledata"); if (e == null) return null;
      if (z.getEntry("ccnue/vassal/CCNUEModule.class") != null) return null;   // CCN 5.2 (this engine at a 5.x version): not a v5 module
      String md = new String(z.getInputStream(e).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
      java.util.regex.Matcher n = java.util.regex.Pattern.compile("<name>([^<]*)</name>").matcher(md), v = java.util.regex.Pattern.compile("<version>([^<]*)</version>").matcher(md);
      if (!n.find() || !v.find()) return null;
      String name = n.group(1), ver = v.group(1).trim();
      if (!name.contains("Napoleonics") || name.contains("UE") || name.contains("Ultimate") || !ver.startsWith("5")) return null;
      return ver;
    } catch (Exception e) { return null; }
  }
  /** Versions compared part by part as numbers where they are numbers (5.1.0 &gt; 5.0.12). */
  static int compareVersions(String a, String b) {
    String[] x = a.split("[.\\-_ ]"), y = b.split("[.\\-_ ]");
    for (int i = 0; i < Math.max(x.length, y.length); i++) {
      String p = i < x.length ? x[i] : "0", q = i < y.length ? y[i] : "0";
      int c;
      try { c = Integer.compare(Integer.parseInt(p.replaceAll("\\D.*", "")), Integer.parseInt(q.replaceAll("\\D.*", ""))); } catch (NumberFormatException e) { c = p.compareTo(q); }
      if (c != 0) return c;
    }
    return 0;
  }

  private static Field field(String n) throws NoSuchFieldException { Field f = BasicLogger.class.getDeclaredField(n); f.setAccessible(true); return f; }
  private static void set(BasicLogger bl, String n, Object v) throws Exception { field(n).set(bl, v); }
  private static Object get(BasicLogger bl, String n) throws Exception { return field(n).get(bl); }
  private static void action(BasicLogger bl, String n, boolean on) throws Exception { Object a = get(bl, n); if (a instanceof javax.swing.Action) ((javax.swing.Action) a).setEnabled(on); }
}

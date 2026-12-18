// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import ccnue.ui.I18n;

/**
 * Starts {@link V4Play} in a Vassal of its own: a separate Java process, run with the same Java and Vassal as this one,
 * the UE module's classes and a temporary Vassal home (so the player's own Vassal settings and module library are never
 * touched). Its windows stay off the screen. Tools › "Make a v4 log of a game…" and the automatic _v4 log at a game's
 * end both come here.
 */
final class V4Launch {
  private V4Launch() { }

  /** What came of it: the log written (or null), the differences from the UE game, or why it failed. */
  static final class Result {
    Path log; final List<String> problems = new ArrayList<>(); String failure;
    boolean ok() { return failure == null && log != null && Files.isRegularFile(log); }
  }

  /** The _v4 log beside a UE log ("Game NNN.vlog" gives "Game NNN_v4.vlog"). */
  static Path outputFor(Path ueLog) { return ccnue.legacy.V5Export.outputFor(ueLog, ccnue.legacy.V5Export.Target.V4); }

  /** Plays the UE game again in the v4 module and waits for it (minutes: call it off the UI thread). */
  static Result run(Path ueLog, File v4mod, Path out, Consumer<String> progress) { return run(ueLog, v4mod, out, progress, (List<ccue.vlog.Seats.Seat>) null); }
  /** As above, seated by the export rule with these UE seats (the game's roster at its end); null: the UE log's own roster. */
  static Result run(Path ueLog, File v4mod, Path out, Consumer<String> progress, List<ccue.vlog.Seats.Seat> seats) {
    String ue;
    try { ue = VASSAL.build.GameModule.getGameModule().getDataArchive().getName(); }
    catch (Exception e) { Result r = new Result(); r.failure = String.valueOf(e.getMessage()); return r; }
    return run(ueLog, v4mod, out, progress, ue, seats);
  }
  /** As above, with the UE module's file named (a test runs it without a Vassal of its own). */
  static Result run(Path ueLog, File v4mod, Path out, Consumer<String> progress, String ue) { return run(ueLog, v4mod, out, progress, ue, null); }
  /** One v4 replay at a time (Mark's MacBook, 2 Dec 2026: two at once, one ran out of memory; both wrote the same
   *  ".part" file). A second request waits for the first to finish, then runs. */
  private static final Object ONE_AT_A_TIME = new Object();
  static Result run(Path ueLog, File v4mod, Path out, Consumer<String> progress, String ue, List<ccue.vlog.Seats.Seat> seats) {
    synchronized (ONE_AT_A_TIME) { return runNow(ueLog, v4mod, out, progress, ue, seats); }
  }
  /** The memory the replay's own Java is given: 2 GB where the computer has 8 GB or more, else a quarter of it, never
   *  under 1 GB (1 GB ran out on a 2016 MacBook with a Retina screen, where Vassal's images take four times the room). */
  static String heap() {
    long mb = 8192;
    try { mb = ((com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getTotalPhysicalMemorySize() >> 20; }
    catch (Throwable ignored) { }
    return "-Xmx" + Math.max(1024, Math.min(2048, mb / 4)) + "m";
  }
  private static Result runNow(Path ueLog, File v4mod, Path out, Consumer<String> progress, String ue, List<ccue.vlog.Seats.Seat> seats) {
    Result r = new Result();
    Path home = null;
    try {
      home = Files.createTempDirectory("ccnue-v4-");
      Path part = out.resolveSibling(out.getFileName() + ".part");
      // an Epic game in Epic v4, through Epic v4's own procedures (Mark, 17 Dec 2026: "Real Epic v4 replay")
      List<String> cmd = child(home, ue, epic(ueLog) ? "ccnue.vassal.EpicPlay" : "ccnue.vassal.V4Play", Collections.emptyList(), ueLog.toString(), v4mod.toString(), part.toString());
      ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
      pb.environment().put("APPDATA", home.resolve("AppData").toString());   // Windows keeps Vassal's settings there
      Process p = pb.start();
      List<String> tail = new ArrayList<>();
      try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
        for (String l; (l = in.readLine()) != null; ) {
          if (l.startsWith("V4PLAY ")) { if (l.startsWith("V4PLAY FAILED")) r.failure = l.substring(14); continue; }
          if (l.startsWith("PROBLEM ")) { String m = l.substring(8); if (!r.problems.contains(m)) r.problems.add(m); continue; }
          if (l.startsWith("checked ") && progress != null) progress.accept(l);
          tail.add(l); if (tail.size() > 20) tail.remove(0);
        }
      }
      int code = p.waitFor();
      if (code != 0 && code != 2 && r.failure == null) r.failure = "exit " + code + ": " + String.join(" / ", tail);
      if (Files.isRegularFile(part) && r.failure == null) {
        seat(part, ueLog, v4mod, seats);   // before it is put in place: never a _v4 log with the wrong seats
        Files.move(part, out, StandardCopyOption.REPLACE_EXISTING); r.log = out;
      }
      else Files.deleteIfExists(part);
      if (r.log != null && !r.problems.isEmpty()) {   // the differences, beside the log
        Path notes = out.resolveSibling(out.getFileName().toString().replaceAll("\\.vlog$", "") + " differences.txt");
        Files.write(notes, r.problems, StandardCharsets.UTF_8);
      }
    } catch (Exception e) {
      r.failure = String.valueOf(e.getMessage());
    } finally {
      if (home != null) deleteTree(home.toFile());   // the temporary Vassal home this made
    }
    return r;
  }

  /**
   * The command line of a hidden v4 Vassal in its own Java (V4Play, V4Room): its own temporary Vassal home, out of sight
   * (no Dock icon on a Mac, javaw.exe on Windows), and Vassal's two sound classes replaced by silent ones ahead of
   * Vassal's own, so that process never opens Java's sound system (Mark, 2 Dec 2026: hearing it counts as a failure).
   */
  static List<String> child(Path home, String ue, String main, List<String> props, String... args) throws Exception {
    File vengine = new File(VASSAL.build.GameModule.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    Path bin = Paths.get(System.getProperty("java.home"), "bin");
    String java = (File.separatorChar == '\\' ? (Files.isRegularFile(bin.resolve("javaw.exe")) ? bin.resolve("javaw.exe") : bin.resolve("java.exe")) : bin.resolve("java")).toString();
    Path hush = home.resolve("hush"), tools = hush.resolve("VASSAL").resolve("tools"); Files.createDirectories(tools);
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(ue)) {
      for (String c : new String[] { "AudioSystemClip", "Mp3AudioClip" }) {
        java.util.zip.ZipEntry e = z.getEntry("ccnue/vassal/hush/" + c + ".bin");
        if (e == null) throw new IOException("this module has no silent " + c);
        try (InputStream in = z.getInputStream(e)) { Files.copy(in, tools.resolve(c + ".class"), StandardCopyOption.REPLACE_EXISTING); }
      }
    }
    String cp = hush + File.pathSeparator + vengine.getParent() + File.separator + "*" + File.pathSeparator + ue;
    List<String> cmd = new ArrayList<>(Arrays.asList(java, "-Xss64m", heap(), "-Duser.home=" + home, "-Dapple.awt.UIElement=true",
      "-Dv4play.hidden=true", "-Djava.io.tmpdir=" + home));
    cmd.addAll(props);
    cmd.addAll(Arrays.asList("-cp", cp, main)); cmd.addAll(Arrays.asList(args));
    return cmd;
  }

  /**
   * The export rule for seats (cc-ue-core Seats, fair-play.md rule 11 "Exported files"; Mark, 2 Dec 2026): V4Play sat
   * both sides under stand-in ids; every side of v4 (Solitaire and the computer's side too) is locked with its own
   * strong random id instead, the players' sides under their names, and observers go. No player's id is kept.
   */
  static void seat(Path v4log, Path ueLog, File v4mod, List<ccue.vlog.Seats.Seat> seats) throws IOException {
    if (seats == null) seats = ccue.vlog.Seats.roster(ccue.results.GameLog.decode(ueLog));
    String build;
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(v4mod)) {
      java.util.zip.ZipEntry e = z.getEntry("buildFile.xml"); if (e == null) e = z.getEntry("buildFile");
      if (e == null) throw new IOException(v4mod.getName() + " has no buildFile");
      try (InputStream in = z.getInputStream(e)) { build = new String(in.readAllBytes(), StandardCharsets.UTF_8); }
    }
    List<String> sides = ccue.vlog.Seats.sides(build);
    if (sides.isEmpty()) throw new IOException(v4mod.getName() + " has no player roster");
    // Epic v4 (4.0.8): its join action "Set Name for side including CiC if Solitaire is taking the role" reports Bad Data
    // when a player opens the log with every side taken (it reads an empty side). Solitaire stays free there, so the
    // player opening the log meets Epic v4's side wizard as in any Epic v4 game (Mark, 17 Dec 2026: Bad Data on opening).
    if (epic(ueLog)) { sides = new ArrayList<>(sides); sides.remove("Solitaire"); }
    ccue.vassal.RosterScrub.reseatFile(v4log.toFile(), ccnue.legacy.V5Export.legacySeats(seats, ccnue.legacy.V5Export.Target.V4), sides);
  }

  static void deleteTree(File f) {
    File[] in = f.listFiles(); if (in != null) for (File x : in) deleteTree(x);
    f.delete();
  }

  /** Tools › "Make a v4 log of a game…": a UE game log, played again in the player's CCN v4.2.11 module. */
  static void choose(CCNUEModule m, java.awt.Component owner) {
    File f = ccue.ui.FilePicker.openOne(owner, I18n.t("ui.v4log.chooseTitle"), null, I18n.t("ui.legacy.fileType"), "vlog");
    if (f == null) return;
    boolean epic = epic(f.toPath());
    File v4 = epic ? AutoLog.legacyModule(AutoLog.epic4Chosen, ccnue.legacy.V5Export.Target.EPIC_V4) : AutoLog.legacyModule(AutoLog.v4Chosen, ccnue.legacy.V5Export.Target.V4);
    if (v4 == null) { message(owner, I18n.t(epic ? "ui.v4log.noEpicModule" : "ui.v4log.noModule"), true); return; }
    final String using = moduleLine(v4);   // which v4 module and version is used (Mark, 18 Dec 2026)
    String started = I18n.t("ui.v4log.started", f.getName()) + "\n" + using;
    m.panelFlash(started);
    // a small window of its own while it runs (Mark, 2 Dec 2026: from the Start Screen nothing seemed to happen, as the
    // chat line is not on screen there); it takes no focus and closes when the result is shown
    javax.swing.JDialog busy = working(owner, started);
    Thread t = new Thread(() -> {
      String fail; Result res = null;
      try {
        String why = check(f.toPath());
        if (why == null) res = run(f.toPath(), v4, outputFor(f.toPath()), null);
        fail = why != null ? why : res.failure;
      } catch (Throwable e) { fail = String.valueOf(e); }   // never silent: whatever went wrong is shown
      final Result r = res; final String why = fail;
      javax.swing.SwingUtilities.invokeLater(() -> {
        busy.dispose();
        if (why != null || r == null || !r.ok()) message(owner, I18n.t("ui.v4log.failed", why == null ? "?" : why) + "\n" + using, true);
        else if (r.problems.isEmpty()) message(owner, I18n.t("ui.v4log.done", r.log.toString()) + "\n" + using, false);
        else message(owner, I18n.t("ui.v4log.differences", r.log.toString(), r.problems.size(), String.join("\n", r.problems.subList(0, Math.min(8, r.problems.size())))) + "\n" + using, true);
      });
    }, "ccnue-v4-play");
    t.setDaemon(true); t.start();
  }

  /**
   * "Played in <module name>, version <n> (<file>)." for the v4 or Epic v4 module a log is made with, read from its
   * moduledata (Mark, 18 Dec 2026: "when converting to v4 say what version of v4 is being used").
   */
  static String moduleLine(File v4mod) {
    String name = null, version = null;
    try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(v4mod)) {
      java.util.zip.ZipEntry e = z.getEntry("moduledata");
      if (e != null) try (InputStream in = z.getInputStream(e)) {
        String d = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        name = tag(d, "name"); version = tag(d, "version");
      }
    } catch (IOException ignored) { /* the file name alone, below */ }
    return I18n.t("ui.v4log.module", name == null ? v4mod.getName() : name, version == null ? "?" : version, v4mod.getName());
  }

  private static String tag(String xml, String t) {
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("<" + t + ">([^<]*)</" + t + ">").matcher(xml);
    if (!m.find()) return null;
    String v = m.group(1).replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&").trim();
    return v.isEmpty() ? null : v;
  }

  /** The window shown while a v4 log is made: the text and a moving bar, not modal, and it takes no focus. */
  static javax.swing.JDialog working(java.awt.Component owner, String text) {
    java.awt.Window w = owner == null ? null : javax.swing.SwingUtilities.getWindowAncestor(owner);
    if (owner instanceof java.awt.Window) w = (java.awt.Window) owner;
    javax.swing.JDialog d = new javax.swing.JDialog(w, I18n.t("ui.v4log.title"), java.awt.Dialog.ModalityType.MODELESS);
    javax.swing.JTextArea a = new javax.swing.JTextArea(text, 3, 34); a.setLineWrap(true); a.setWrapStyleWord(true); a.setEditable(false); a.setOpaque(false); a.setFocusable(false);
    javax.swing.JProgressBar bar = new javax.swing.JProgressBar(); bar.setIndeterminate(true);
    javax.swing.JPanel p = new javax.swing.JPanel(new java.awt.BorderLayout(0, 10)); p.setBorder(javax.swing.BorderFactory.createEmptyBorder(14, 16, 14, 16));
    p.add(a, java.awt.BorderLayout.CENTER); p.add(bar, java.awt.BorderLayout.SOUTH);
    d.setContentPane(p); d.setDefaultCloseOperation(javax.swing.WindowConstants.HIDE_ON_CLOSE);
    d.setAutoRequestFocus(false); d.setFocusableWindowState(false);
    d.pack(); d.setLocationRelativeTo(w); d.setVisible(true);
    return d;
  }

  /** Whether this UE log is a game on an Epic board (played again in Epic v4 by EpicPlay). */
  static boolean epic(Path log) {
    try {
      ccue.results.GameLog gl = ccue.results.GameLog.read(log, "CCN6S", "CCN6A");
      if (gl == null) return false;
      return new ccnue.engine.Game(ccnue.engine.Scenario.parse(ccnue.results.CcnResults.scenarioText(gl.scenarioRef)), new Random(0)).board.isEpic();
    } catch (Exception | LinkageError e) { return false; }
  }

  /** Why this log cannot be played in v4, or null. */
  static String check(Path log) {
    try {
      ccue.results.GameLog gl = ccue.results.GameLog.read(log, "CCN6S", "CCN6A");
      if (gl == null) return I18n.t("ui.v4log.notUe", log.getFileName().toString());
      ccnue.engine.Scenario sc = ccnue.engine.Scenario.parse(ccnue.results.CcnResults.scenarioText(gl.scenarioRef));
      new ccnue.engine.Game(sc, new Random(0));
      return null;
    } catch (Exception | LinkageError e) { return String.valueOf(e.getMessage()); }
  }

  static void message(java.awt.Component owner, String text, boolean warn) {
    javax.swing.JTextArea a = new javax.swing.JTextArea(text, Math.min(14, 2 + text.length() / 60), 60); a.setLineWrap(true); a.setWrapStyleWord(true); a.setEditable(false); a.setOpaque(false);
    javax.swing.JOptionPane.showMessageDialog(owner, a, I18n.t("ui.v4log.title"), warn ? javax.swing.JOptionPane.WARNING_MESSAGE : javax.swing.JOptionPane.INFORMATION_MESSAGE);
  }
}

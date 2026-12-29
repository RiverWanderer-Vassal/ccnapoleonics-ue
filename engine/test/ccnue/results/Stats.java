// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.results;

import ccue.results.LogTimes;

import ccue.results.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.stream.*;

/**
 * Statistics from posted game logs (Mark, 16 Nov 2026: players post their .vlog on commandsandcolors.net; the figures
 * come later, by replaying the logs). Each log is replayed by the engine; its times come from the game's own CCN6T
 * records ({@link LogTimes}), or a ".times" file beside an older log. Two players' copies of one game count once, their
 * times merged (each move keeps its maker's time).
 *
 *   java -cp "$O:$V/*" ccnue.results.Stats <file or folder>... [--csv games.csv] [--out json-folder]
 *
 * VASSAL's lib is needed on the class path only for logs saved by VASSAL 3.8 (XZ-compressed).
 */
public final class Stats {
  private Stats() {}
  static final String[] EXTRA = { "copies", "players", "min_per_turn", "sessions", "copies_agree" };
  private static final Pattern SEATS = Pattern.compile("CCN6P\t([^\u001b\\\\]*)");

  static final class One { GameLog log; String times = ""; String players = ""; final List<Path> files = new ArrayList<>(); String legacyTimes;
    /** Each copy's history: the copies agree when each is the start of the longest (a copy may stop early). */
    final List<List<String>> histories = new ArrayList<>();
    boolean agree() { for (List<String> h : histories) if (!h.equals(log.history.subList(0, Math.min(h.size(), log.history.size())))) return false; return true; }
  }

  public static void main(String[] args) throws Exception {
    Path csv = null, out = null; List<Path> in = new ArrayList<>();
    for (int i = 0; i < args.length; i++) {
      if (args[i].equals("--csv")) csv = Paths.get(args[++i]);
      else if (args[i].equals("--out")) out = Paths.get(args[++i]);
      else in.add(Paths.get(args[i]));
    }
    if (in.isEmpty()) { System.err.println("usage: Stats <file or folder>... [--csv games.csv] [--out json-folder]"); System.exit(2); }
    List<Path> files = new ArrayList<>();
    for (Path p : in) {
      if (Files.isDirectory(p)) try (Stream<Path> s = Files.walk(p)) { s.filter(f -> f.toString().matches("(?i).*\\.(vlog|vsav)$") && !f.toString().matches("(?i).*_v5\\.vlog$")).sorted().forEach(files::add); }
      else files.add(p);
    }
    CcnResults hooks = new CcnResults();
    Map<String, One> games = new LinkedHashMap<>();
    int skipped = 0, failed = 0;
    for (Path f : files) {
      try {
        // each entry on its own: a save's state can sit inside a compound entry (the module's versions, state, seats and
        // times), escaped, and core's GameLog takes each top-level entry as one command
        String text = String.join("\u001b", ccue.vlog.SavedGame.flat(GameLog.decode(f)));
        GameLog log = GameLog.parse(text, hooks.stateTag(), hooks.actionTag());
        if (log == null || log.history.isEmpty()) { skipped++; continue; }
        String id = log.hashId(hooks.module());
        One g = games.computeIfAbsent(id, k -> new One());
        if (g.log == null || log.history.size() > g.log.history.size()) g.log = log;
        g.histories.add(log.history);   // the longest copy (one may stop before the end)
        String key = LogTimes.key(log.history.get(0)), t = LogTimes.collect(text, "CCN6T", key);
        if (!t.isEmpty()) g.times = g.times.isEmpty() ? t : g.times + "," + t;
        Path tf = f.resolveSibling(f.getFileName().toString().replaceFirst("(?i)\\.(vlog|vsav)$", "") + ".times");
        if (t.isEmpty() && Files.exists(tf)) g.legacyTimes = (g.legacyTimes == null ? "" : g.legacyTimes) + new String(Files.readAllBytes(tf), StandardCharsets.UTF_8);
        Matcher m = SEATS.matcher(text); String seats = null; while (m.find()) seats = m.group(1);
        if (seats != null && !seats.isEmpty()) g.players = seats.replace('\u0001', '=').replace("\u0002", "; ");
        g.files.add(f);
      } catch (Exception | Error e) { failed++; System.err.println("FAILED " + f + ": " + e); }
    }
    if (out != null) Files.createDirectories(out);
    StringBuilder rows = new StringBuilder(String.join(",", Summarise.CSV)).append(',').append(String.join(",", EXTRA)).append('\n');
    int ok = 0;
    for (Map.Entry<String, One> e : games.entrySet()) {
      One g = e.getValue();
      try {
        Timeline tl = !g.times.isEmpty() ? Timeline.parse(LogTimes.timelineText(g.times)) : g.legacyTimes != null ? Timeline.parse(g.legacyTimes) : null;
        Map<String, Object> s = Summariser.summarise(hooks, g.log.scenarioRef, g.log.history, tl, e.getKey(), Map.of());
        if (out != null) Files.write(out.resolve(e.getKey() + ".json"), Json.write(s).getBytes(StandardCharsets.UTF_8));
        rows.append(Summarise.row(g.files.get(0), s, g.log.undos)).append(',').append(extra(g, s)).append('\n');
        ok++;
      } catch (Exception | Error ex) { failed++; System.err.println("FAILED " + g.files + ": " + ex); }
    }
    if (csv != null) Files.write(csv, rows.toString().getBytes(StandardCharsets.UTF_8)); else System.out.print(rows);
    System.err.printf("%d games from %d files (%d without a CCN UE game), %d failed%n", ok, files.size() - skipped - failed, skipped, failed);
    if (failed > 0) System.exit(1);
  }

  static String cell(Object o) {
    String s = o == null ? "" : String.valueOf(o);
    return s.matches("(?s).*[,\"\n].*") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
  }

  @SuppressWarnings("unchecked")
  static String extra(One g, Map<String, Object> s) {
    Map<String, Object> t = (Map<String, Object>) s.get("time"), r = (Map<String, Object>) s.get("result");
    Object played = t.get("playedS"), turns = r.get("sideTurns");
    String mpt = played instanceof Number && turns instanceof Number && ((Number) turns).intValue() > 0
      ? String.format(Locale.ROOT, "%.1f", ((Number) played).doubleValue() / 60 / ((Number) turns).intValue()) : "";
    return Stream.of(String.valueOf(g.files.size()), g.players, mpt, t.get("sessions") == null ? "" : String.valueOf(t.get("sessions")), g.agree() ? "yes" : "NO")
      .map(Stats::cell).collect(Collectors.joining(","));
  }
}

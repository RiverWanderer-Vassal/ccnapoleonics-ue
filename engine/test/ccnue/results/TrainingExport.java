// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.results;

import ccnue.engine.*;
import ccue.ai.TrainingData;
import ccue.results.GameLog;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * Training data from CCN UE games (cc-ue-core docs/training-mode.md): every decision of every game in the logs or saves
 * given, one JSON line each (position, options, choice, player or computer, the computer's reason, the player's
 * comment; BernaBot's reasons from the game's ".why" file beside it, where there is one). With --ask-player the computer is also asked in the player's place, to measure how often it picks what the
 * player picked.
 *
 *   java -cp <run-kit classes>:<VASSAL lib>/xz-*.jar ccnue.results.TrainingExport <.vlog|.vsav|folder>... [--ask-player] [--out rows.jsonl]
 */
public final class TrainingExport {
  public static void main(String[] a) throws Exception {
    boolean ask = false; String out = null; List<Path> files = new ArrayList<>();
    for (int i = 0; i < a.length; i++) {
      if (a[i].equals("--ask-player")) ask = true; else if (a[i].equals("--out")) out = a[++i];
      else { Path p = Paths.get(a[i]); if (Files.isDirectory(p)) try (DirectoryStream<Path> ds = Files.newDirectoryStream(p)) { for (Path f : ds) { String n = f.toString(); if (n.endsWith(".vlog") || n.endsWith(".vsav")) files.add(f); } } else files.add(p); }
    }
    Collections.sort(files);
    PrintStream o = out == null ? System.out : new PrintStream(new FileOutputStream(out), true, "UTF-8");
    int games = 0, rows = 0;
    for (Path f : files) {
      GameLog log; try { log = GameLog.read(f, "CCN6S", "CCN6A"); } catch (IOException e) { System.err.println("skip " + f + ": " + e.getMessage()); continue; }
      if (log == null || log.history.isEmpty()) continue;
      Scenario sc; try { sc = Scenario.parse(CcnResults.scenarioText(log.scenarioRef)); } catch (RuntimeException e) { System.err.println("skip " + f + ": " + e.getMessage()); continue; }
      AiRecord rec = new AiRecord(sc, log.history);
      final String level = rec.level().isEmpty() ? "STANDARD" : rec.level();
      List<TrainingData.Row> r;
      // BernaBot's own choices and reasons as the game saved them beside the log, where it did (16 Dec 2026)
      String n = f.getFileName().toString(); Path wf = f.resolveSibling((n.endsWith(".vlog") ? n.substring(0, n.length() - 5) : n) + ".why");
      Map<Integer, String[]> why = Files.isRegularFile(wf) ? AiRecord.whyLines(Files.readAllLines(wf, StandardCharsets.UTF_8)) : new HashMap<>();
      try { r = TrainingData.rows(rec, s -> AiRecord.recorded(why, AiRecord.bot(level)), ask); } catch (RuntimeException e) { System.err.println("skip " + f + ": " + e); continue; }
      String game = f.getFileName().toString().replace("\\", "\\\\").replace("\"", "\\\"");
      for (TrainingData.Row x : r) o.println("{\"game\":\"" + game + "\",\"scenario\":\"" + sc.code + "\"," + x.toJson().substring(1));
      games++; rows += r.size();
      System.err.println(f.getFileName() + ": " + TrainingData.summary(r));
    }
    System.err.println("TrainingExport: " + games + " games, " + rows + " rows");
    if (out != null) o.close();
  }
}

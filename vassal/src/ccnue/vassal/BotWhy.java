// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * The computer opponent's reasons, kept beside the game's log (ccnapoleonics-ue #449, the bot thread at Mark's request,
 * 16 Nov 2026: "a hidden log for the bot to explain itself"): "<log>.why", one line per computer action,
 * {@code <action index>\t<side>\t<encoded action>\t<reason>}, whatever the AI_WHY view option says. Hidden from the
 * player (a file, not chat); it travels in the test report's game files, being named after the log. A line whose action
 * was later undone stays, marked "\tUNDONE": the choice taken back is often the one commented on. English bot text.
 */
final class BotWhy {
  private BotWhy() {}
  /** {index, side, action, reason, undone} for this game, in order. */
  private static final List<String[]> lines = new ArrayList<>();
  private static String gameKey;

  /** A computer choice, made at history index {@code index} (the action's own index once applied). */
  static synchronized void add(String key, int index, String side, String action, String reason) {
    if (!key.equals(gameKey)) { lines.clear(); gameKey = key; }
    markUndone(index);
    lines.add(new String[] { String.valueOf(index), side, action, reason == null ? "" : reason.replace('\t', ' ').replace('\n', ' '), "" });
    write();
  }
  /** Lines at or after this index are of actions since undone. */
  static synchronized void markUndone(int fromIndex) {
    for (String[] l : lines) if (Integer.parseInt(l[0]) >= fromIndex && l[4].isEmpty()) l[4] = "UNDONE";
  }
  /** Steps from {@code at} on were undone. */
  static synchronized void undone(int at) { markUndone(at); write(); }
  /** The reasons of the last {@code n} actions still in the game (for the debug details). */
  static synchronized List<String> last(String key, int historySize, int n) {
    List<String> out = new ArrayList<>();
    if (!key.equals(gameKey)) return out;
    for (String[] l : lines) {
      int i = Integer.parseInt(l[0]);
      if (i >= historySize - n && i < historySize && l[4].isEmpty()) out.add("  #" + l[0] + " " + l[1] + " " + l[2].replaceAll("\\|~.*", "") + " \u2014 " + l[3]);
    }
    return out;
  }
  private static void write() {
    File log = AutoLog.current; if (log == null) return;
    File f = ccue.vassal.LogNames.beside(log, ".why");
    StringBuilder sb = new StringBuilder();
    for (String[] l : lines) sb.append(l[0]).append('\t').append(l[1]).append('\t').append(l[2]).append('\t').append(l[3]).append(l[4].isEmpty() ? "" : "\t" + l[4]).append('\n');
    try { Files.write(f.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { }
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import java.util.*;

/**
 * The game's wall-clock times, carried inside the game's own files (Mark, 16 Nov 2026: one file per game, for posting on
 * commandsandcolors.net; the statistics come later, by replaying the log). The actions carry no times, so each client
 * keeps this record and writes it into the files as a {@link CCNUEModule.TimesCmd} (tag CCN6T, which older modules
 * skip): the whole record with every save and join, and in the starting state of the log being written, kept current
 * as play goes on, so a log begun by hand (play by email) still holds the times of the moves made in it.
 *
 * <p>Copies merge by the earliest time seen for each action, so each move keeps its maker's time; the actions
 * themselves are untouched, so two players' logs still replay the same game. A session break (a save or log opened to
 * play on, as in play by email) is marked before the next action made here, so the days between turns are not counted
 * as play. Payload: entries "i:ms" and "Ri" (a break before action i), comma-separated.
 */
final class GameTimes {
  private GameTimes() {}
  private static String key = "";
  private static final TreeMap<Integer, Long> times = new TreeMap<>();
  private static final TreeSet<Integer> breaks = new TreeSet<>();
  private static int stamped = -1;
  private static boolean breakNext;

  static String keyOf(String firstAction) { return ccnue.results.LogTimes.key(firstAction); }

  /** Another game (or none): the record starts again. */
  static synchronized void game(String firstAction) {
    String k = keyOf(firstAction);
    if (k.equals(key)) return;
    key = k; times.clear(); breaks.clear(); stamped = -1; breakNext = false;
    StringBuilder e = early.remove(k); early.clear();
    if (e != null) add(e.toString());
  }

  /** Actions up to n-1 are in the game: time the new ones now (not while a log is being stepped through: those carry
   *  their own times). */
  static synchronized void seen(String firstAction, int n, boolean replaying) {
    game(firstAction);
    if (replaying) { stamped = Math.max(stamped, n - 1); return; }
    long now = System.currentTimeMillis();
    for (int i = stamped + 1; i < n; i++) {
      if (breakNext && i > 0) { breaks.add(i); }
      breakNext = false;
      times.merge(i, now, Math::min);
    }
    stamped = Math.max(stamped, n - 1);
  }

  /** A save or log was opened to play on here (not an undo, not a game arriving from the table): the next action made
   *  here starts a new session. */
  static synchronized void resumed(String firstAction, int n) {
    game(firstAction);
    stamped = Math.max(stamped, n - 1);
    breakNext = true;
  }

  /** Records for a game not yet here (a log begun before its start carries them before the START): kept until it is. */
  private static final Map<String, StringBuilder> early = new HashMap<>();

  /** A record read from a file or another client: merged when it is this game's. */
  static synchronized void merge(String k, String payload) {
    if (k == null || k.isEmpty() || payload == null) return;
    if (!k.equals(key)) { if (early.size() < 4 || early.containsKey(k)) early.computeIfAbsent(k, x -> new StringBuilder()).append(',').append(payload); return; }
    add(payload);
  }
  private static void add(String payload) {
    for (String e : payload.split(",")) {
      try {
        if (e.startsWith("R")) breaks.add(Integer.parseInt(e.substring(1)));
        else { int c = e.indexOf(':'); if (c > 0) times.merge(Integer.parseInt(e.substring(0, c)), Long.parseLong(e.substring(c + 1)), Math::min); }
      } catch (NumberFormatException ignored) { }
    }
  }

  static synchronized String key() { return key; }
  /** The whole record. */
  static synchronized String all() {
    StringBuilder b = new StringBuilder();
    for (Map.Entry<Integer, Long> e : times.entrySet()) { if (breaks.contains(e.getKey())) b.append('R').append(e.getKey()).append(','); b.append(e.getKey()).append(':').append(e.getValue()).append(','); }
    return b.length() == 0 ? "" : b.substring(0, b.length() - 1);
  }
  static synchronized String timelineText() { return ccnue.results.LogTimes.timelineText(all()); }

  /** For tests. */
  static synchronized void reset() { early.clear(); key = ""; times.clear(); breaks.clear(); stamped = -1; breakNext = false; }
}

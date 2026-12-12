// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.results;

import java.util.*;
import java.util.regex.*;

/**
 * The times a CCN UE game carries in its own files (tag CCN6T, from 0.1.155; Mark, 16 Nov 2026): the whole record with
 * each save and in the starting state of the log being written, kept current. Each record is "CCN6T \t key \t entries", the
 * key being the first 12 hex digits of SHA-256 of the game's first action, the entries "i:ms" and "Ri" (a session break
 * before action i). This reads them back for the statistics, which come from replaying the log.
 */
public final class LogTimes {
  private LogTimes() {}
  public static final String TAG = "CCN6T";
  private static final Pattern REC = Pattern.compile(TAG + "\t([0-9a-f]{12})\t([0-9:,R]*)");

  /** Every CCN6T payload in a decoded game text, for the game with this key (null: any key). */
  public static String collect(String gameText, String key) {
    StringBuilder b = new StringBuilder();
    Matcher m = REC.matcher(gameText);
    while (m.find()) if ((key == null || m.group(1).equals(key)) && !m.group(2).isEmpty()) { if (b.length() > 0) b.append(','); b.append(m.group(2)); }
    return b.toString();
  }

  /** The game's key from its first action. */
  public static String key(String firstAction) {
    if (firstAction == null || firstAction.isEmpty()) return "";
    try {
      byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(firstAction.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      StringBuilder h = new StringBuilder(); for (int i = 0; i < 6; i++) h.append(String.format("%02x", d[i]));
      return h.toString();
    } catch (java.security.NoSuchAlgorithmException e) { return ""; }
  }

  /** Entries as core's Timeline reads them (docs/results-format.md): "index \t ms" lines, RESUME before a break;
   *  each action keeps its earliest time. */
  public static String timelineText(String payload) {
    TreeMap<Integer, Long> t = new TreeMap<>(); TreeSet<Integer> r = new TreeSet<>();
    for (String e : payload.split(",")) {
      try {
        if (e.startsWith("R")) r.add(Integer.parseInt(e.substring(1)));
        else { int c = e.indexOf(':'); if (c > 0) t.merge(Integer.parseInt(e.substring(0, c)), Long.parseLong(e.substring(c + 1)), Math::min); }
      } catch (NumberFormatException ignored) { }
    }
    StringBuilder b = new StringBuilder();
    for (Map.Entry<Integer, Long> e : t.entrySet()) { if (r.contains(e.getKey())) b.append("RESUME\n"); b.append(e.getKey()).append('\t').append(e.getValue()).append('\n'); }
    return b.toString();
  }
}

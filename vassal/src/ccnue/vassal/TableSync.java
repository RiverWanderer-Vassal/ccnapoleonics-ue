// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Game fingerprints and recovery (#362; core standard of that name). Every action sent online is followed by a short,
 * unlogged note with two fingerprints: of the action list so far and of the game it builds. A client whose fingerprints
 * differ knows the move where the table parted, and mends it by cause:
 * <ul><li><b>Lost messages</b> (one copy is the other with moves missing): the longer list is taken; nothing finished is lost.
 * <li><b>Crossed messages</b> (the lists part: two seats acted at once): the host's order is the table's order; the other
 * copy steps back to the last move both agree on and replays the host's list; a move of this player's that lost the race
 * is offered back.
 * <li><b>The same moves, different games</b> (a bug): the game goes on with the host's moves, everyone is told, and a report
 * with both fingerprints is offered.</ul>
 * Messages without fingerprints (an older module) are accepted unchecked. Possibly core: no CCN types; the game supplies
 * its list, its digest, and how to adopt a list (the {@link Seam}); the channel is the module's unlogged one.
 */
final class TableSync {
  /** What the game supplies. */
  interface Seam {
    List<String> history();
    String stateDigest();
    /** This copy rebuilt from the table's list (stepping back and replaying); not sent to anyone. */
    void adopt(List<String> list);
    String describe(String action);
    void note(String text);
    void reportDifference(String details);
    /** Send a note to the other players (unlogged). */
    void send(String kind, int n, String fa, String fs, List<String> list);
    String myId();
    String hostId();
    boolean online();
  }
  final Seam seam;
  final Map<Integer, String> stateAt = new HashMap<>();
  /** The moves this client sent (offered back if one loses a race). */
  final Set<String> sentHere = new HashSet<>();
  int notedAt = -1;
  TableSync(Seam seam) { this.seam = seam; }

  static String hash(List<String> l, int n) {
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      for (int i = 0; i < n && i < l.size(); i++) { md.update(l.get(i).getBytes(StandardCharsets.UTF_8)); md.update((byte) 1); }
      byte[] h = md.digest(); StringBuilder x = new StringBuilder(); for (int i = 0; i < 6; i++) x.append(String.format("%02x", h[i]));
      return x.toString();
    } catch (Exception e) { return ""; }
  }
  boolean host() { String h = seam.hostId(); return h != null && h.equals(seam.myId()); }

  /** A move applied here (this player's or another's): its game digest kept for comparing. */
  void applied() {
    List<String> h = seam.history(); int n = h.size();
    stateAt.put(n, seam.stateDigest());
    if (stateAt.size() > 400) stateAt.keySet().removeIf(k -> k < n - 300);
  }
  /** A move of this player's just sent: its fingerprints follow it. */
  void sent() {
    applied();
    if (!seam.online()) return;
    List<String> h = seam.history(); int n = h.size();
    if (n > 0) sentHere.add(h.get(n - 1));
    seam.send("FP", n, hash(h, n), stateAt.get(n), null);
  }
  /** Out of step on receiving a move: the table is asked for its list (the host keeps its own order). */
  void stuck() {
    if (!seam.online()) return;
    if (host()) { List<String> h = seam.history(); if (notedAt != h.size()) { notedAt = h.size(); seam.note(I18n.t("ui.sync.hostOrder")); } seam.send("LIST", h.size(), hash(h, h.size()), "", h); }
    else seam.send("ASK", seam.history().size(), "", "", null);
  }

  void onFp(String from, int n, String fa, String fs) {
    List<String> h = seam.history();
    if (h.size() >= n) {
      if (!hash(h, n).equals(fa)) { stuck(); return; }
      String mine = stateAt.get(n);
      if (fs != null && !fs.isEmpty() && mine != null && !mine.equals(fs)) sameMovesDifferentGames(from, n, fs, mine);
      return;
    }
    // moves not arrived yet: give them a moment, then ask
    Timer t = new Timer(4000, e -> { if (seam.history().size() < n) seam.send("ASK", seam.history().size(), "", "", null); });
    t.setRepeats(false); t.start();
  }
  void onAsk(String from) {
    // the host answers; so does any copy that is ahead (it holds moves the others lack)
    List<String> h = seam.history();
    seam.send("LIST", h.size(), hash(h, h.size()), "", h);
  }
  void onList(String from, List<String> theirs) {
    List<String> mine = new ArrayList<>(seam.history());
    if (mine.equals(theirs)) return;
    int k = 0; while (k < mine.size() && k < theirs.size() && mine.get(k).equals(theirs.get(k))) k++;
    if (k == mine.size()) {   // theirs is mine and more: moves that had not arrived here
      seam.adopt(theirs);
      seam.note(I18n.t("ui.sync.caughtUp", theirs.size() - mine.size()));
      return;
    }
    if (k == theirs.size()) { seam.send("LIST", mine.size(), hash(mine, mine.size()), "", mine); return; }   // ours has more: send it
    // the lists part at move k + 1: the host's order is the table's
    String hostId = seam.hostId();
    if (from.equals(hostId)) {
      List<String> lost = new ArrayList<>(); for (int i = k; i < mine.size(); i++) if (!theirs.contains(mine.get(i)) && sentHere.contains(mine.get(i))) lost.add(mine.get(i));
      seam.adopt(theirs);
      seam.note(I18n.t("ui.sync.mended", k + 1));
      for (String a : lost) seam.note(I18n.t("ui.sync.offeredBack", seam.describe(a)));
    } else if (host()) seam.send("LIST", mine.size(), hash(mine, mine.size()), "", mine);
    else seam.send("ASK", mine.size(), "", "", null);
  }
  final Set<Integer> reported = new HashSet<>();
  void sameMovesDifferentGames(String from, int n, String theirs, String mine) {
    if (!reported.add(n)) return;
    seam.note(I18n.t("ui.sync.differs", n));
    seam.send("DIFF", n, "", "", null);   // everyone at the table is told
    if (!host()) {
      seam.adopt(new ArrayList<>(seam.history()));   // rebuilt from the table's moves (the host's copy goes on)
      SwingUtilities.invokeLater(() -> seam.reportDifference("Game fingerprints differ after move " + n + " (same moves): this copy " + mine + ", " + from + "'s " + theirs));
    }
  }
  /** Another copy found the same moves building a different game: said here too. */
  void onDiff(int n) { if (reported.add(n)) seam.note(I18n.t("ui.sync.differs", n)); }
  /** I18n through the UI's bundle. */
  static final class I18n { static String t(String k, Object... a) { return ccnue.ui.I18n.t(k, a); } }
}

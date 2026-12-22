// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;
import java.util.*;
/** The 12 Days' finished-game queue (0.1.491) against a local service (fairplay-service wrangler dev with scripts/alpha-days-test.json,
 *  ALPHA_NOW 2026-12-26T09:00:00Z, the stand-in Discord): kept while it cannot count, sent until counted, once per player.
 *    J=$(node harness/alpha-pending-prep.mjs); java -Djava.util.prefs.userRoot=/tmp/p -cp "out:build/mod:$V/*" ccnue.vassal.AlphaPendingCheck "$J" */
public class AlphaPendingCheck {
  static int fails; static void check(boolean ok, String w) { System.out.println((ok ? "ok   " : "FAIL ") + w); if (!ok) fails++; }
  static String v(String json, String k) { int i = json.indexOf("\"" + k + "\":\"") + k.length() + 4; return json.substring(i, json.indexOf('"', i)); }
  static String done(ccue.vassal.AlphaDays.Status st) { StringBuilder b = new StringBuilder(); for (ccue.vassal.AlphaDays.Step s : st.steps) if (s.done) b.append(b.length() > 0 ? "," : "").append(s.id); return b.toString(); }
  public static void main(String[] a) throws Exception {
    String j = a[0], url = "http://127.0.0.1:8787";
    String E = v(j, "E"), F = v(j, "F"), G = v(j, "G");
    java.io.File dir = java.nio.file.Files.createTempDirectory("ap").toFile();
    ccue.vassal.AlphaDays d = new ccue.vassal.AlphaDays("CCNue", dir, new ccue.vassal.AlphaContent(k -> null, (k, x) -> { }));
    CCNUEModule.alphaPendingSet(new ArrayList<>());
    String solo = "B001|" + v(j, "solo") + "|BOTTOM";
    CCNUEModule.alphaPendingSet(new ArrayList<>(Collections.singletonList(solo)));
    check(!CCNUEModule.alphaSendPending(d, "http://127.0.0.1:1", E) && CCNUEModule.alphaPending().contains(solo), "no connection: the finished game stays queued");
    check(!CCNUEModule.alphaSendPending(d, url, "0".repeat(96)) && CCNUEModule.alphaPending().contains(solo), "not signed in with Discord: stays queued");
    check(CCNUEModule.alphaSendPending(d, url, E) && CCNUEModule.alphaPending().isEmpty(), "signed in: counted and off the queue (Marc's solo Roliça, 72 rolls, the ç label)");
    check(done(d.sync(url, E)).startsWith("s0,d1"), "the service shows Day 1 done: " + done(d.sync(url, E)));
    // a game begun before signing in (no owner), sent once signed in
    String uns = "B001|" + v(j, "unsigned") + "|TOP";
    CCNUEModule.alphaPendingSet(new ArrayList<>(Collections.singletonList(uns)));
    check(CCNUEModule.alphaSendPending(d, url, F) && done(d.sync(url, F)).startsWith("s0,d1"), "a game started before signing in counts once signed in");
    // two players: each player's module sends the same game; a third cannot use it
    String two = "B003|" + v(j, "two") + "|TOP";
    for (String s : new String[] { F, E }) { CCNUEModule.alphaPendingSet(new ArrayList<>(Collections.singletonList(two))); check(CCNUEModule.alphaSendPending(d, url, s), "two players: counted for each seat"); }
    check(done(d.sync(url, E)).equals("s0,d1,d2") && done(d.sync(url, F)).equals("s0,d1,d2"), "both players: Day 2 done");
    CCNUEModule.alphaPendingSet(new ArrayList<>(Arrays.asList(uns)));
    check(CCNUEModule.alphaSendPending(d, url, G), "a third tester's Day 1 (the game above had one player): Day 2 opens for G");
    CCNUEModule.alphaPendingSet(new ArrayList<>(Arrays.asList(two)));
    check(!CCNUEModule.alphaSendPending(d, url, G) && CCNUEModule.alphaPending().isEmpty(), "a third player: refused for good, off the queue");
    // a day not open for this player: kept for later
    String shut = "B007|" + v(j, "shut") + "|TOP";
    CCNUEModule.alphaPendingSet(new ArrayList<>(Collections.singletonList(shut)));
    check(!CCNUEModule.alphaSendPending(d, url, G) && CCNUEModule.alphaPending().contains(shut), "a day not open yet: kept to send again");
    CCNUEModule.alphaPendingSet(new ArrayList<>());
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * Leaders of Honor, the full roster (6 Nov 2026): in each scenario given, every leader whose name is on the Inspired
 * Tacticians roster becomes a Leader of Honor (option IT6, GMT 90 deck); random and bot-against-bot games must end and
 * replay identically. Counts which Inspired Actions, Signature Actions and Coups de Main were used, so the newly built
 * ones are seen to happen.
 *   java -cp <classes> ccnue.engine.LohSoakTest EPIC20,EPIC13,GX02,... [games]
 */
public class LohSoakTest {
  public static void main(String[] a) {
    int games = a.length > 1 ? Integer.parseInt(a[1]) : 8, bad = 0;
    Map<String, Integer> seen = new TreeMap<>();
    for (String code : a[0].split(",")) {
      String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) text = t;
      if (text == null) { System.out.println(code + ": not in the library"); bad++; continue; }
      int over = 0, rep = 0, honors = 0;
      for (int s = 1; s <= games; s++) {
        Scenario sc = Scenario.parse(text); sc.honors.clear();
        Set<String> names = new LinkedHashSet<>();
        for (String[] l : sc.leaders) if (Inspired.ROSTER.containsKey(Inspired.canon(l[2])) && names.add(l[0] + l[2])) sc.honors.add(new String[] { l[0], l[2], null });
        honors = sc.honors.size();
        Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90", "IT6"));
        Game g = new Game(sc, new Random(s)); g.start(o); Random r = new Random(s * 31);
        boolean bots = s % 2 == 0; HeuristicBot[] b = { new HeuristicBot(), new HeuristicBot() };
        try {
          int rej = 0;
          for (int i = 0; i < 30000 && g.phase() != Game.Phase.OVER; i++) {
            if (!bots) { RandomPlayer.step(g, r); continue; }
            Action x = b[g.decision().side.ordinal()].choose(g, r);
            try { g.apply(x); rej = 0; } catch (RuntimeException e) { if (++rej > 200) break; }
          }
        } catch (RuntimeException e) { System.out.println(code + " seed " + s + ": " + e); e.printStackTrace(System.out); bad++; continue; }
        if (g.phase() == Game.Phase.OVER) over++;
        if (!Game.replay(sc, g.encodedHistory()).log().equals(g.log())) rep++;
        for (String l : g.log()) {
          if (l.contains("Coup de Main")) seen.merge("coup " + l.replaceAll(".*Coup de Main, (.*?) on .*", "$1"), 1, Integer::sum);
          else if (l.contains("Signature Action") || l.matches(".*: .*'s .* on .*")) seen.merge("sig " + l.replaceAll(".*: [^,]*'s (.*?) on .*", "$1"), 1, Integer::sum);
        }
        if (g.it != null) for (Inspired.Honor h : g.it.honors.values()) if (h.inspired != null) seen.merge("inspired " + h.inspired, 1, Integer::sum);
      }
      System.out.printf("%s: %d Leaders of Honor | over %d/%d | replay diffs %d%n", code, honors, over, games, rep);
      if (rep > 0) bad++;
    }
    System.out.println("seen: " + seen);
    System.out.println("problems " + bad);
    if (bad > 0) System.exit(1);
  }
}

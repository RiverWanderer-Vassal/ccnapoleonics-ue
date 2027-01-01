// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/**
 * The short log lines (BGA Memoir '44 style, Mark 7 Nov 2026): whole games written out in every language, with hex
 * coordinates on and off. Every line must render without an error or an unfilled "{…}", a move/retreat with
 * coordinates must name both hexes, and the engine's own English log must be unchanged by the style (plain lines).
 */
public class ShortLogTest {
  public static void main(String[] a) {
    int bad = 0, lines = 0;
    String[] langs = { "en", "da", "de", "es", "fr", "it", "ja", "ko", "nl", "pl", "zh" };
    for (String code : new String[] { "B001", "B005", "EPIC01" }) {
      String t = null; for (String x : Scenario.builtIn()) if (Scenario.parse(x).code.equals(code)) t = x;
      Game g = new Game(Scenario.parse(t), new Random(3)); g.start(new HashSet<>(Arrays.asList("DECK:GMT90")));
      Random r = new Random(3); HeuristicBot b = new HeuristicBot();
      for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER; i++) { Action x = b.choose(g, r); try { g.apply(x); } catch (RuntimeException e) { RandomPlayer.step(g, r); } }
      List<String> plain = new ArrayList<>(g.log());
      boolean sawFromTo = false;
      for (boolean coords : new boolean[] { false, true }) {
        Text.showCoords = coords; Text.shortLog = true; Text.LOG.set(true);
        try {
          for (String l : langs) {
            Text tx = Text.of(l);
            for (ccue.engine.Msg m : g.logMsgs()) {
              lines++;
              String s;
              try { s = tx.render(g, m); } catch (RuntimeException e) { bad++; System.out.println(code + " " + l + " " + m.key + ": " + e); continue; }
              if (s.matches(".*\\{[0-9].*")) { bad++; if (bad < 20) System.out.println(code + " " + l + " " + m.key + ": unfilled: " + s); }
              if (coords && l.equals("en") && m.key.equals("log.moves") && s.contains("→")) sawFromTo = true;
            }
          }
        } finally { Text.LOG.set(false); Text.showCoords = false; }
      }
      if (!sawFromTo) { bad++; System.out.println(code + ": no move line with d4 → E5 hexes"); }
      if (!plain.equals(g.log())) { bad++; System.out.println(code + ": the engine log changed"); }
      // a hex mark ("→ E5"); Lancers' "Flag → Inf" is the line itself
      for (String p : plain) if (p.contains("\u0002") || p.matches(".*→ [A-Za-z]{1,2}[0-9].*")) { bad++; System.out.println(code + ": engine log carries short-line marks: " + p); break; }
    }
    System.out.println("short log lines: " + lines + " rendered, problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

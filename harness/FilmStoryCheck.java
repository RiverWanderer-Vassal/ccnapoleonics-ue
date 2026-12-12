// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
// Films: which turns a highlights film shows of the MD15 fixtures, and whether any First Strike-type event falls in a
// skipped stretch (expect none SKIPPED); also lists Short Supply placements by turn. Compile with -cp "build/mod:$V/*".
// Run: java -cp "<out>:build/mod:$V/*" FilmStoryCheck harness/fixtures/MD15-*.hist
import ccnue.engine.*; import ccnue.ui.*; import ccue.engine.Msg; import java.nio.file.*; import java.util.*;
public class FilmStoryCheck {
  public static void main(String[] a) throws Exception {
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("MD15")) text = t;
    for (String f : a) {
      List<String> h = new ArrayList<>(); for (String l : Files.readAllLines(Paths.get(f))) if (!l.startsWith("#") && !l.isEmpty()) h.add(l);
      Scenario sc = Scenario.parse(text);
      StoryReader r = new StoryReader(sc, h);
      System.out.println("== " + f + " steps " + h.size());
      for (boolean ov : new boolean[] { true, false }) {
        List<int[]> st = r.stretches(ov); StringBuilder sb = new StringBuilder(ov ? "overview" : "extended");
        for (int[] s : st) sb.append(" ").append(s[0]).append("-").append(s[1]);
        System.out.println(sb);
        for (ccue.film.Story.Event e : r.story.events) if (e.kind == ccue.film.Story.Kind.FIRST_STRIKE) {
          boolean in = false; for (int[] s : st) if (e.step >= s[0] && e.step < s[1]) in = true;
          System.out.println("  first strike at step " + e.step + (in ? " shown" : " SKIPPED"));
        }
      }
      Game g = new Game(sc, new Random(0));
      for (int i = 0; i < h.size(); i++) { int m0 = g.logMsgs().size();
        try { g.applyRecorded(Action.decode(h.get(i))); } catch (RuntimeException e) { continue; }
        List<Msg> ms = g.logMsgs();
        for (int k = m0; k < ms.size(); k++) if (ms.get(k).key.equals("log.shortSupplied") || ms.get(k).key.equals("log.tacMoved.SHORT_SUPPLY") || ms.get(k).key.startsWith("log.strikes") || ms.get(k).key.startsWith("log.squareFirst"))
          System.out.println("  step " + i + " turn " + g.turnNumber() + " active " + g.active() + ": " + ms.get(k).key + " " + Arrays.toString(ms.get(k).args));
      }
    }
  }
}

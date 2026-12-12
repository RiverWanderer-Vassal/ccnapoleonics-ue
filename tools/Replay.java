// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccnue.engine.*;
import java.nio.file.*;
import java.util.*;

public class Replay {
  public static void main(String[] a) throws Exception {
    String s = new String(Files.readAllBytes(Paths.get(a[0])), "UTF-8");
    String[] parts = s.split("\u001b");
    Game g = null; Scenario sc = null; int logShown = 0; int n = 0;
    for (String p : parts) {
      String c = p.startsWith("LOG\t") ? p.substring(4) : p;
      if (c.startsWith("CCN6S\t")) {
        String[] f = c.split("\t", 3);
        String text = null;
        // the module's scenario keys: "name — date", and "name — date (CODE)" for the same battle in another format (EPIC01 / GB01)
        Set<String> seen = new HashSet<>();
        for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); String k = q.name + (q.date.isEmpty() ? "" : " — " + q.date); if (!seen.add(k)) k += " (" + q.code + ")"; if (f[1].equals(k)) text = t; }
        sc = Scenario.parse(text);
        List<String> h = f.length < 3 || f[2].isEmpty() ? new ArrayList<>() : Arrays.asList(f[2].split("\u0001"));
        int before = g == null ? -1 : g.historySize();
        g = Game.replay(sc, h);
        System.out.println("=== STATE (" + h.size() + " actions" + (before >= 0 ? ", was " + before + (h.size() < before ? " -> UNDO" : "") : "") + ")");
        logShown = 0; if (before >= 0) logShown = Math.min(g.log().size(), Integer.MAX_VALUE);
        if (before < 0) { for (String l : g.log()) System.out.println("   " + l); logShown = g.log().size(); }
        continue;
      }
      if (c.startsWith("CCN6A\t")) {
        String[] f = c.split("\t", 3);
        Action act = Action.decode(f[2]); n++;
        try { g.applyRecorded(act); }
        catch (RuntimeException ex) { System.out.println("!!! REJECTED " + f[2].replaceAll("~S.*", "") + " : " + ex.getMessage()); continue; }
        String mark = act.seed() == null ? "" : (" [" + act.provenance() + "]");
        System.out.println("> " + f[1] + " " + act.core() + mark);
        List<String> l = g.log(); for (int i = logShown; i < l.size(); i++) System.out.println("   " + l.get(i)); logShown = l.size();
        continue;
      }
      if (c.startsWith("CHAT") || c.startsWith("PLAYER") || c.startsWith("PY")) System.out.println("--- " + c.replace('\t', ' '));
    }
    System.out.println("END decision: " + g.decision());
  }
}

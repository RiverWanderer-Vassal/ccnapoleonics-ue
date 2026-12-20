// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.Scenario;
import ccnue.engine.Types.Nation;
import ccue.engine.Side;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/**
 * What the scenario browser's filters need to know about a 12 days battle whose files are still locked (Mark, 20 Dec
 * 2026: "other scenarios are not listing in filters eg.. Epic"): its heading lines (name, date, box, campaign, board,
 * sides, banners), its armies and its rule types, with no battlefield, set-up or special rule. tools/alpha/days.py
 * writes ccnue/alpha-digest.txt with it, before the scenario files leave the module; the browser files and groups a
 * locked battle by it, as it does an open one.
 *   AlphaDigest <scenario dir> <out file> CODE...
 */
public final class AlphaDigest {
  private AlphaDigest() { }
  /** The scenario lines a digest keeps (the heading; never terrain, units, leaders or rules). */
  static final Set<String> KEEP = new HashSet<>(Arrays.asList("code", "collection", "campaign", "designer", "official", "name", "date", "board", "side", "banners", "tactician", "deck"));
  static final String ARMIES = "#armies:", TYPES = "#ruletypes:", END = "#end";

  /** One scenario's digest (lines ending with {@link #END}). */
  public static String of(String text) {
    Scenario s = Scenario.parse(text);
    StringBuilder b = new StringBuilder();
    for (String raw : text.split("\n")) {
      String l = raw.trim(); int k = l.indexOf(':');
      if (k > 0 && KEEP.contains(l.substring(0, k).trim().toLowerCase(Locale.ROOT))) b.append(l).append('\n');
    }
    for (Side sd : Side.values()) { List<Nation> a = s.armies(sd); if (a.isEmpty()) continue;
      b.append(ARMIES).append(' ').append(sd.name()); for (Nation n : a) b.append(' ').append(n.name()); b.append('\n'); }
    b.append(TYPES); for (String t : RuleTypes.of(s)) b.append(' ').append(t); b.append('\n');
    return b.append(END).append('\n').toString();
  }

  /** The digests in a file, read: each as a scenario (heading only), its armies and rule types alongside. */
  static final class Entry { final Scenario s; final EnumMap<Side, List<Nation>> armies = new EnumMap<>(Side.class); final Set<String> types = new LinkedHashSet<>();
    Entry(Scenario s) { this.s = s; } }
  static Map<String, Entry> read(String all) {
    Map<String, Entry> m = new LinkedHashMap<>();
    if (all == null) return m;
    StringBuilder cur = new StringBuilder(); List<String> extra = new ArrayList<>();
    for (String raw : all.split("\n")) {
      String l = raw.trim();
      if (l.equals(END)) {
        try {
          Entry e = new Entry(Scenario.parse(cur.toString()));
          for (String x : extra) {
            String[] w = x.split("\\s+");
            if (w[0].equals(ARMIES) && w.length > 2) { List<Nation> a = new ArrayList<>(); for (int i = 2; i < w.length; i++) a.add(Nation.valueOf(w[i])); e.armies.put(Side.valueOf(w[1]), a); }
            else if (w[0].equals(TYPES)) for (int i = 1; i < w.length; i++) e.types.add(w[i]);
          }
          if (!e.s.code.isEmpty()) m.put(e.s.code, e);
        } catch (RuntimeException ex) { System.err.println("CCNue: alpha digest skipped: " + ex); }
        cur.setLength(0); extra.clear(); continue;
      }
      if (l.startsWith(ARMIES) || l.startsWith(TYPES)) extra.add(l); else cur.append(l).append('\n');
    }
    return m;
  }

  public static void main(String[] a) throws Exception {
    StringBuilder out = new StringBuilder("# The 12 days battles' headings, armies and rule types, for the scenario browser (ccnue.ui.AlphaDigest)\n");
    for (int i = 2; i < a.length; i++) out.append(of(new String(Files.readAllBytes(Paths.get(a[0], a[i] + ".txt")), StandardCharsets.UTF_8)));
    Files.write(Paths.get(a[1]), out.toString().getBytes(StandardCharsets.UTF_8));
    System.out.println("alpha digest: " + (a.length - 2) + " battles");
  }
}

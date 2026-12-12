// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccnue.engine.*;
import ccnue.ui.*;
import java.io.File;
import java.nio.file.Files;
import java.util.*;

/**
 * The special-rules tour of every scenario (#113, Friedland: too many steps, objectives lit twice): its steps, and any
 * hex lit by two objective steps. Objectives larger than an area (a side of the river) may overlap others: those are
 * listed but are not failures.
 * Two-phase watercourse steps (Mark, 10 Nov 2026): a rule about a watercourse and its fords is one step of two phases
 * where it was a step per kind of watercourse. The counts before (a step per kind) and after are reported, and each
 * two-phase step says whether its text was split between the phases ("split") or shown whole in the first ("whole").
 * Named watercourses (Mark, 10 Nov 2026: "one step per named watercourse"): a rule naming a watercourse lights that one
 * only, with its own fords and bridges. Each such step is checked: every hex it lights is a watercourse hex, and each
 * watercourse the rule names is one connected piece (a stray hex, or one cut off from its watercourse, is a FAIL).
 * Bridges (Mark, 10 Nov 2026: "if the special rule doesn't mention the bridge, don't highlight it at all"): a step that
 * lights a bridge for a rule not mentioning one fails, and so does a watercourse rule mentioning a bridge that lights none.
 * After `bash tools/dev_build.sh`: javac -cp "build/mod:$V/*" -d /tmp/tc harness/TourCheck.java;
 * java -cp "/tmp/tc:build/mod:$V/*" TourCheck engine/src/ccnue/scenarios [code-regex] [-v]
 */
public class TourCheck {
  public static void main(String[] a) throws Exception {
    File[] fs = new File(a[0]).listFiles((d, n) -> n.endsWith(".txt") && !n.endsWith(".notes.txt"));
    Arrays.sort(fs);
    String only = a.length > 1 && !a[1].equals("-v") ? a[1] : null;
    boolean verbose = Arrays.asList(a).contains("-v");
    int steps = 0, twoPhase = 0, split = 0, twice = 0, scens = 0, named = 0, namedBad = 0, byKind = 0, bridgeLit = 0, bridgeBad = 0, bridgeMissed = 0;
    List<String> bridgeList = new ArrayList<>();
    List<String> twoList = new ArrayList<>(), namedList = new ArrayList<>();
    for (File f : fs) {
      String code = f.getName().replace(".txt", "");
      if (only != null && !code.matches(only)) continue;
      Scenario sc;
      try { sc = Scenario.parse(new String(Files.readAllBytes(f.toPath()), "UTF-8")); } catch (Exception e) { continue; }
      if (sc == null) continue;
      Game g = new Game(sc, new Random(1));
      List<String[]> st = Tour.steps(g, Tour.NORMAL);
      for (int i = 0; i < st.size(); i++) {
        String[] s = st.get(i);
        String spec0 = s[0].replaceAll(" ONLY:.*", " ONLY:…");
        if (Tour.phase2(s) != null) {
          twoPhase++; if (Tour.textSplit(s)) split++;
          twoList.add(code + " step " + (i + 1) + " [" + spec0 + "] " + (Tour.textSplit(s) ? "split" : "whole"));
        }
        if (s[0].startsWith("WATER:") && (!Tour.named(s[0]) || Tour.byKind(s[0]))) byKind++;
        // bridges (Mark, 10 Nov 2026): "if the special rule doesn't mention the bridge, don't highlight it at all"
        if (s[0].startsWith("WATER:") || s[0].startsWith("TERRAIN:")) {
          java.util.regex.Matcher rm = java.util.regex.Pattern.compile("rule (\\d+)").matcher(plain(s[1]));
          String rule = rm.find() ? sc.specialRules.get(Integer.parseInt(rm.group(1)) - 1) : "";
          boolean says = rule.toLowerCase(Locale.ROOT).matches("(?s).*\\bbridges?\\b.*");
          int nb = 0; for (Board.Hex h : Tour.hexes(g, s[0])) if (g.board.tile(h) == Board.Terrain.BRIDGE) nb++;
          boolean onMap = false; for (Board.Hex h : g.board.allHexes()) if (g.board.tile(h) == Board.Terrain.BRIDGE) onMap = true;
          if (nb > 0) bridgeLit++;
          if (nb > 0 && !says) { bridgeBad++; bridgeList.add(code + " step " + (i + 1) + ": " + nb + " bridges lit, rule does not mention one FAIL"); }
          if (nb == 0 && says && onMap && s[0].startsWith("WATER:")) { bridgeMissed++; bridgeList.add(code + " step " + (i + 1) + ": rule mentions a bridge, none lit FAIL"); }
        }
        if (Tour.named(s[0]) && !Tour.byKind(s[0])) {
          named++;
          java.util.regex.Matcher m = java.util.regex.Pattern.compile("rule (\\d+)").matcher(plain(s[1]));
          int r = m.find() ? Integer.parseInt(m.group(1)) - 1 : -1;
          Map<String, Set<Board.Hex>> names = r >= 0 ? Tour.namesIn(g, sc.specialRules.get(r)) : new HashMap<>();
          List<Board.Hex> litHexes = Tour.hexes(g, s[0]);
          List<String> bad = new ArrayList<>();
          for (Board.Hex h : litHexes) if (!Tour.wet(g.board.tile(h))) bad.add(h + " not a watercourse");
          Set<Board.Hex> covered = new HashSet<>();
          for (Map.Entry<String, Set<Board.Hex>> e : names.entrySet()) {
            covered.addAll(e.getValue());
            int pieces = pieces(g, e.getValue());
            if (pieces != 1) bad.add(e.getKey() + " in " + pieces + " pieces");
          }
          for (Board.Hex h : litHexes) if (!covered.contains(h)) bad.add(h + " not of a watercourse the rule names");
          if (!bad.isEmpty()) namedBad++;
          namedList.add(code + " rule " + (r + 1) + ": " + names.keySet() + ", " + litHexes.size() + " hexes, [" + spec0 + "]" + (bad.isEmpty() ? "" : " FAIL: " + bad));
        }
      }
      steps += st.size(); scens++;
      Map<Board.Hex, Integer> lit = new HashMap<>();
      for (String[] s : st) if (s[0].contains("OBJ:")) for (Board.Hex h : Tour.hexes(g, s[0])) lit.merge(h, 1, Integer::sum);
      int dup = 0; for (int v : lit.values()) if (v > 1) dup++;
      boolean area = false; for (Scenario.Objective o : sc.objectives) if (o.hexes.size() > 20) area = true;
      if (dup > 0 && !area) twice++;
      if (verbose || dup > 0) {
        System.out.println(code + ": " + st.size() + " steps" + (dup > 0 ? ", " + dup + " hexes lit twice" + (area ? " (large-area objectives)" : "") : ""));
        if (verbose) for (String[] s : st) {
          System.out.println("   [" + s[0] + "] " + plain(s[1]));
          if (Tour.phase2(s) != null) System.out.println("      then: " + plain(Tour.phase2(s)));
        }
      }
    }
    System.out.println("two-phase watercourse steps: " + twoPhase + " (" + split + " with the text split, " + (twoPhase - split) + " whole)");
    for (String s : twoList) System.out.println("   " + s);
    System.out.println("named-watercourse steps: " + named + " (" + namedBad + " failing); watercourse steps lit by kind: " + byKind);
    for (String s : namedList) System.out.println("   " + s);
    System.out.println("steps " + steps + " in " + scens + " scenarios");
    System.out.println("watercourse steps lighting bridges: " + bridgeLit + "; bridges lit by a rule not mentioning one: " + bridgeBad + "; watercourse rules mentioning a bridge that light none: " + bridgeMissed);
    for (String s : bridgeList) System.out.println("   " + s);
    boolean ok = twice == 0 && namedBad == 0 && bridgeBad == 0 && bridgeMissed == 0;
    System.out.println("scenarios with a hex lit in two objective steps: " + twice + "; named-watercourse steps failing: " + namedBad + "; bridge steps failing: " + (bridgeBad + bridgeMissed) + (ok ? " - ALL OK" : " - FAIL"));
  }
  /** The connected pieces of a set of hexes. */
  static int pieces(Game g, Set<Board.Hex> hs) {
    Set<Board.Hex> seen = new HashSet<>(); int n = 0;
    for (Board.Hex h : hs) {
      if (!seen.add(h)) continue;
      n++; Deque<Board.Hex> q = new ArrayDeque<>(List.of(h));
      while (!q.isEmpty()) for (Board.Hex x : g.board.neighbours(q.poll())) if (hs.contains(x) && seen.add(x)) q.add(x);
    }
    return n;
  }
  static String plain(String s) { return s.replaceAll("<[^>]+>", " ").replace("&#9632;", "■").replace("&nbsp;", " ").replaceAll("\\s+", " ").trim(); }
}

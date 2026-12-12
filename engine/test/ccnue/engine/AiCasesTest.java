// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.nio.file.*;
import java.util.*;

/**
 * Position tests from players' comments (cc-ue-core ccue.ai.Cases, docs/training-mode.md): every file in
 * engine/test/ccnue/engine/ai-cases is a game replayed to the commented decision and the rule the comment set
 * (avoid, prefer, keep), checked for the Standard bot (one sample) and the Stronger bot (three samples). Each file
 * names its scenario with a "scenario:" line. The first cases are Mark's Rolica game of 12 Nov 2026 (#279).
 *   java -cp <classes> ccnue.engine.AiCasesTest [dir]
 */
public final class AiCasesTest {
  public static void main(String[] a) throws Exception {
    Path dir = Paths.get(a.length > 0 ? a[0] : "engine/test/ccnue/engine/ai-cases");
    int n = 0, fail = 0;
    List<Path> files = new ArrayList<>(); try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.txt")) { for (Path p : ds) files.add(p); }
    Collections.sort(files);
    for (Path f : files) {
      String text = new String(Files.readAllBytes(f), "UTF-8");
      ccue.ai.Cases.Case c = ccue.ai.Cases.parse(text);
      String code = ""; for (String l : text.split("\\r?\\n")) if (l.startsWith("scenario:")) code = l.substring(9).trim();
      Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(code)) sc = s; }
      if (sc == null) { System.out.println("FAIL " + c.id + ": no scenario " + code); fail++; continue; }
      AiRecord rec = new AiRecord(sc, c.history);
      for (String level : new String[] { "STANDARD", "STRONGER" }) {
        ccue.ai.Cases.Result r = ccue.ai.Cases.check(rec, () -> AiRecord.bot(level), c, level.equals("STRONGER") ? 3 : 1);
        n++; if (!r.passed) fail++;
        System.out.println((r.passed ? "ok   " : "FAIL ") + c.id + " " + level + " " + c.rule.name().toLowerCase(Locale.ROOT) + " " + c.action + ": " + r);
      }
    }
    System.out.println(fail == 0 ? "ALL OK (" + n + " checks)" : fail + " of " + n + " FAILED");
    if (fail > 0) System.exit(1);
  }
}

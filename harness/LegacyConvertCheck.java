// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
/**
 * CCN 5.2 converter check (Mark, 23 Nov 2026): every v4.2.11 / v5.1.0-beta17 file given (saves, logs, or folders of them)
 * read, its scenario found and converted; the CONVERT applied to the scenario's game, replayed, and the position compared
 * with the old one. A setup save must convert with every piece where it set up. A log is converted at its end and at
 * steps part way (every N steps) as test positions.
 *   java -cp "build/mod:<out>:$V/*" ccnue.legacy.LegacyConvertCheck [-steps N] [-v] file|dir ...
 */
package ccnue.legacy;
import ccnue.engine.*; import ccue.engine.Side; import java.io.File; import java.util.*;
public class LegacyConvertCheck {
  public static void main(String[] a) throws Exception {
    int every = 0; boolean verbose = false, any = false; List<File> files = new ArrayList<>();
    for (int i = 0; i < a.length; i++) {
      if (a[i].equals("-any")) any = true; else if (a[i].equals("-steps")) every = Integer.parseInt(a[++i]); else if (a[i].equals("-v")) verbose = true;
      else { File f = new File(a[i]); if (f.isDirectory()) { File[] l = f.listFiles(); Arrays.sort(l); for (File x : l) if (x.getName().endsWith(".vsav") || x.getName().endsWith(".vlog")) files.add(x); } else files.add(f); }
    }
    List<String> lib = Scenario.builtIn();
    int ok = 0, bad = 0, skipped = 0;
    for (File f : files) {
      VassalSave s;
      try { s = VassalSave.read(f); } catch (Exception e) { System.out.println("READFAIL " + f.getName() + " " + e); bad++; continue; }
      if (!any && !CcnLegacy.supported(s)) { System.out.println("SKIP " + f.getName() + " (" + s.moduleName + " " + s.moduleVersion + ")"); skipped++; continue; }
      List<Integer> at = new ArrayList<>();
      if (s.log && every > 0) for (int k = every; k < s.stepCount(); k += every) at.add(k);
      at.add(s.stepCount());
      for (int step : at) {
        s.playTo(step);
        String tag = f.getName() + (s.log ? " @" + step + "/" + s.stepCount() : "");
        try {
          CcnLegacy.Result r = CcnLegacy.convert(s, lib);
          if (r.scenario == null) { System.out.println("NOSCEN " + tag + " hint=" + r.nameHint); bad++; continue; }
          CcnLegacy.Candidate c0 = r.candidates.get(0), c1 = r.candidates.size() > 1 ? r.candidates.get(1) : null;
          Game g = new Game(r.scenario, new Random(1)); g.start(r.options);
          g.apply(new Action(Action.Type.OVERRIDE, r.active.name(), "CONVERT", r.source, r.payload, "converted"));
          Game rp = Game.replay(r.scenario, g.encodedHistory());
          boolean same = rp.log().equals(g.log());
          boolean setup = !s.log && f.getParentFile() != null && f.getParentFile().getName().equals("dist");
          int moved = 0; for (Piece p : g.pieces()) { Piece q = null; for (Piece x : new Game(r.scenario, new Random(0)).pieces()) if (x.id == p.id) q = x; if (q != null && !Objects.equals(q.hex, p.hex)) moved++; }
          boolean good = same && r.problems.isEmpty() && (!setup || moved == 0);
          System.out.println((good ? "OK " : "BAD ") + tag + " -> " + r.scenario.code + " " + r.scenario.name + String.format(" terrain %.2f%s", c0.terrain, c0.named ? " named" : "")
            + (c1 == null ? "" : String.format(" (next %s %.2f)", c1.scenario.code, c1.score)) + " units " + r.matched + "/" + r.units + " moved " + moved + " active " + r.active + " turn " + r.turn
            + " banners " + g.banners(Side.TOP) + "/" + g.banners(Side.BOTTOM) + " hands " + g.hand(Side.TOP).size() + "/" + g.hand(Side.BOTTOM).size() + (same ? "" : " REPLAY-DIFFERS") + " decision " + g.decision());
          if (!good || verbose) { for (String l : CcnLegacy.lines(r)) System.out.println("    " + l); if (verbose) System.out.println("    payload " + r.payload); }
          if (good) ok++; else bad++;
        } catch (RuntimeException e) { System.out.println("FAIL " + tag + " " + e); e.printStackTrace(System.out); bad++; }
      }
    }
    System.out.println("files " + files.size() + " ok " + ok + " bad " + bad + " skipped " + skipped);
  }
}

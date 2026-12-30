// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.*;
import ccue.ui.EndDialog;
import ccue.ui.GameOver;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * The game-over window's Log result parts (core v0.177.0; Mark, 30 Dec 2026), headless: bot games played to their end
 * in several scenarios; for each, the Top/Bottom Army tags, the luck share row, the bonus dice row above Orders used, how
 * the last banner came and the lead-in. Prints each game's lead-in. With an output folder, draws each window.
 *   javac -cp "build/mod:$V/*:/tmp/gfc" -d /tmp/lrc harness/GameFlowCheck.java harness/LogResultCheck.java
 *   java -Djava.awt.headless=true -cp "/tmp/lrc:build/mod:$V/*" ccnue.vassal.LogResultCheck [shots dir]
 */
public class LogResultCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) throws Exception {
    String dir = a.length > 0 ? a[0] : null;
    GameFlow flow = new GameFlow(null);
    String[] codes = { "MB02", "B001", "B002", "B005", "B010", "A301" };
    Set<GameOver.Finish.Kind> kinds = EnumSet.noneOf(GameOver.Finish.Kind.class);
    int n = 0;
    for (String code : codes) {
      String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) text = t;
      if (text == null) { System.out.println("no " + code); continue; }
      Scenario sc = Scenario.parse(text);
      for (long seed = 1; seed <= 4; seed++) {
        Game g = GameFlowCheck.play(sc, Collections.emptySet(), seed * 7 + code.hashCode());
        if (g.phase() != Game.Phase.OVER || g.winner() == null) continue;
        n++;
        EndDialog.Model m = flow.overModel(g, new String[] { "Mark", "Lars" });
        String[] cols = m.columns();
        check(cols[0].contains("Top Army") && cols[1].contains("Bottom Army"), code + ": tags");
        check(m.columnTip(0).contains("top edge"), code + ": tag hover");
        List<String> labels = new ArrayList<>(); for (EndDialog.Row r : m.rows()) labels.add(r.label);
        int share = labels.indexOf("Luck better than this share of games"), luck = labels.indexOf("Dice: hits / expected (luck)");
        check(share == luck + 1 && share > 0, code + ": luck share under luck " + labels);
        int bonus = labels.indexOf("Bonus combat dice used"), orders = labels.indexOf("Orders used");
        check(bonus >= 0 && bonus == orders - 1, code + ": bonus dice above Orders used " + labels);
        boolean logBtn = false; for (EndDialog.Button b : m.buttons()) if (b.text.startsWith("Log result")) logBtn = true;
        check(logBtn, code + ": Log result button");
        GameOver.Finish f = GameFlow.finish(g);
        if (f != null) kinds.add(f.kind);
        String sub = m.sub();
        check(!sub.toLowerCase().contains("battalion"), code + ": formal unit names");
        check(!sub.contains("{") && !sub.contains("ui.flow"), code + ": no raw keys: " + sub);
        System.out.println(code + " seed " + seed + " " + (f == null ? "-" : f.kind + (f.chance >= 0 ? String.format(" %.2f", f.chance) : "")) + "\n  " + sub.replace("\n", "\n  "));
        if (dir != null && n <= 3) ImageIO.write(EndDialog.render(m, 900), "png", new File(dir, "logresult_" + code + "_" + seed + ".png"));
      }
    }
    check(n >= 10, "games played to the end: " + n);
    System.out.println("finish kinds seen: " + kinds);
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
}

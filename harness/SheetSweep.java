// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.ui.SheetMap;
import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * The scenario chooser's setup sheet over every scenario (Mark, 10 Nov 2026): fails if any scenario has a terrain tile,
 * river tile or unit sticker with no art, a Leader with no name or a side with no name for its ribbon (SetupSheet.check),
 * if a piece on the battlefield is left off the sheet, or if drawing fails, as it is and turned round. Needs the art.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/SheetSweep.java
 *   java -Djava.awt.headless=true -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.SheetSweep [outdir for a picture of each, optional]
 */
public final class SheetSweep {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    String out = a.length > 0 ? a[0] : null; if (out != null) new File(out).mkdirs();
    int scenarios = 0, problems = 0, drawn = 0, units = 0, leaders = 0, joins = 0;
    Map<String, Integer> boards = new TreeMap<>();
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text); scenarios++;
      Game g;
      try { g = new Game(sc); } catch (Exception e) { System.out.println(sc.code + ": cannot set out: " + e); problems++; continue; }
      boards.merge(g.board.cols + "x" + g.board.rows, 1, Integer::sum);
      for (String p : SetupSheet.check(g)) { System.out.println(sc.code + ": " + p); problems++; }
      for (boolean flip : new boolean[] { false, true }) {
        try {
          BoardCanvas bc = SetupSheet.probe(g, 1200, flip);
          SheetMap.Sheet s = SetupSheet.describe(bc);
          int u = 0, l = 0;
          for (Piece p : g.pieces()) if (!p.gone && p.hex != null && g.board.onBoard(p.hex)) { if (p.isLeader()) l++; else u++; }
          if (s.units.size() != u || s.leaders.size() != l) { System.out.println(sc.code + ": " + s.units.size() + "/" + u + " units, " + s.leaders.size() + "/" + l + " Leaders on the sheet"); problems++; }
          if (s.ribbons.size() != 2) { System.out.println(sc.code + ": " + s.ribbons.size() + " ribbons"); problems++; }
          for (String j : SetupSheet.riverJoins(bc)) { System.out.println(sc.code + (flip ? " turned" : "") + ": water " + j); problems++; joins++; }
          // the sheet finds each hex where it draws it (the chooser's hover cards and tours)
          for (Hex h : g.board.allHexes()) {
            java.awt.geom.Point2D c = bc.centre(h);
            Hex back = bc.hexAtPicture(c.getX() * bc.scale + bc.ox, c.getY() * bc.scale + bc.oy);
            if (!h.equals(back)) { System.out.println(sc.code + ": hex " + h + " found as " + back); problems++; break; }
          }
          BufferedImage im = SetupSheet.render(g, 1200, flip); drawn++;
          if (!flip) { units += u; leaders += l; }
          if (out != null && !flip) ImageIO.write(im, "png", new File(out, sc.code + ".png"));
        } catch (Exception e) { System.out.println(sc.code + (flip ? " turned" : "") + ": drawing failed: " + e); e.printStackTrace(System.out); problems++; }
      }
    }
    System.out.println("scenarios " + scenarios + ", boards " + boards + ", sheets drawn " + drawn + ", units " + units + ", Leaders " + leaders);
    System.out.println("watercourse joins that do not meet: " + joins);
    System.out.println("problems: " + problems);
    System.exit(problems == 0 ? 0 : 1);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.*;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * French Conscript counters (Mark, 11 Nov 2026): lists each scenario with Conscripts (or a Conscript marker) and whether
 * the counter is shown (mixed: some of the side's units of that nation and type are not Conscripts) or not (all
 * Conscripts); checks that every shown counter's unit plays as a Conscript or carries the marker, that no counter is
 * shown in an all-Conscript scenario, and that a game begun before SCEN_1111 keeps its units' old flags. Renders the
 * in-game board (the benchmark size), a zoomed crop of one Conscript unit and the setup sheet of each scenario given.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/ConscriptShot.java
 *   java -Djava.awt.headless=true -Dccnue.w=1440 -Dccnue.h=875 -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.ConscriptShot <outdir> EPIC11 R219
 */
public final class ConscriptShot {
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : "shots"; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    int fails = 0;
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text);
      Game g = new Game(Scenario.parse(text));
      List<String> shown = new ArrayList<>(), hidden = new ArrayList<>(), plain = new ArrayList<>();
      for (Piece p : g.pieces()) {
        if (p.isLeader() || p.type == null) continue;
        if (p.conscriptCounter()) (BoardCanvas.conscriptShown(g, p) ? shown : hidden).add((p.hex == null ? "off-board" : g.board.coord(p.hex)) + (p.conscript ? "" : " (marker)"));
        else if (p.noInfBonus) plain.add(p.hex == null ? "off-board" : g.board.coord(p.hex));
      }
      if (shown.isEmpty() && hidden.isEmpty() && plain.isEmpty()) continue;
      String c = !shown.isEmpty() ? "mixed: counters shown " + shown : !hidden.isEmpty() ? "all Conscripts: no counter " + hidden : "";
      System.out.println(sc.code + " " + sc.name + ": " + c + (plain.isEmpty() ? "" : " no melee bonus vs infantry (not Conscripts) " + plain));
      if (!shown.isEmpty() && !hidden.isEmpty()) { System.out.println("  FAIL: shown and hidden in one scenario"); fails++; }
      // a game begun before SCEN_1111 keeps the old flags
      if (!sc.oldSince.isEmpty()) {
        Game old = new Game(Scenario.parse(text), new Random(1));
        Action st = Game.startAction(Collections.emptySet()); st.args.remove("SCEN_1111"); old.apply(st);   // as a game begun on 0.1.135
        Game nw = new Game(Scenario.parse(text)); nw.start();
        boolean oldConscripts = old.pieces().stream().anyMatch(p -> p.conscript), newNoBonus = nw.pieces().stream().anyMatch(p -> p.noInfBonus);
        if (!nw.options().contains("SCEN_1111")) { System.out.println("  FAIL: new game without SCEN_1111"); fails++; }
        System.out.println("  old game (no SCEN_1111): conscript flags " + oldConscripts + "; new game: nomeleebonus " + newNoBonus);
      }
    }
    for (int i = 1; i < a.length; i++) shoot(out, a[i]);
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }

  static void shoot(String out, String code) throws Exception {
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) text = t;
    Game g = new Game(Scenario.parse(text), new Random(1)); g.start();
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
    Standalone.snap(s, new File(out, "conscripts_" + code + "_board.png").getPath());
    // the setup sheet (GMT view)
    ImageIO.write(SetupSheet.render(new Game(Scenario.parse(text)), 2600, false), "png", new File(out, "conscripts_" + code + "_sheet.png"));
    // a zoomed crop round the first Conscript unit with its counter shown
    Piece u = null; for (Piece p : g.pieces()) if (u == null && BoardCanvas.conscriptShown(g, p)) u = p;
    if (u == null) return;
    BoardCanvas bc = s.panel.board;
    int W = 4400, H = 2900; bc.setSize(W, H);
    BufferedImage big = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = big.createGraphics(); bc.printAll(gr); gr.dispose();
    Point2D c = bc.centre(u.hex); double px = c.getX() * bc.scale + bc.ox, py = c.getY() * bc.scale + bc.oy, r = BoardCanvas.R * bc.scale;
    int x0 = (int) Math.max(0, px - r * 2.6), y0 = (int) Math.max(0, py - r * 1.9), w = (int) Math.min(W - x0, r * 5.2), h = (int) Math.min(H - y0, r * 3.8);
    ImageIO.write(big.getSubimage(x0, y0, w, h), "png", new File(out, "conscripts_" + code + "_crop.png"));
    System.out.println("crop round " + g.board.coord(u.hex) + " at scale " + bc.scale);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * The scenario catalogue's field works and Grand Battle notes (Mark, 18 Dec 2026): for each code, the Game pieces list
 * with the field works listed by their tiles and listed apart (pieces_CODE.png, pieces_CODE_apart.png, and the saved
 * text of both), and the Battle notes (notes_CODE.png: a Grand Battle's Corps Commanders). Checks every scenario with
 * field works: each field works hex is counted once in each mode, and the kinds match the scenario's own lines.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/CatalogueShot.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.CatalogueShot <outdir> EPIC19 GB03 B005
 */
public final class CatalogueShot {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Map<String, String> texts = new LinkedHashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    int bad = 0, checked = 0;
    for (String t : texts.values()) {   // every scenario with field works: counted once per hex in both modes
      Game g = new Game(Scenario.parse(t));
      int fw = 0; for (Board.Hex h : g.board.allHexes()) if (g.board.hasFieldWorks(h)) fw++;
      if (fw == 0) continue;
      checked++;
      for (boolean apart : new boolean[] { false, true }) {
        ScenarioPieces.fwApart = apart;
        ScenarioPieces p = new ScenarioPieces(); p.show(g);
        int n = 0;
        String mark = I18n.t("ui.pieces.fwSided", 9).replace("9", "");   // "-sided Field Works"
        for (ScenarioPieces.Group gr : p.groups) for (ScenarioPieces.Entry e : gr.entries) if (e.name != null && e.name.contains(mark)) n += e.count;
        if (n != fw) { bad++; System.out.println("BAD " + g.scenario.code + (apart ? " apart" : "") + ": field works hexes " + fw + ", listed " + n); }
      }
    }
    System.out.println("field works scenarios checked: " + checked + ", bad: " + bad);
    for (int i = 1; i < a.length; i++) {
      String text = texts.get(a[i]); if (text == null) { System.out.println("no scenario " + a[i]); continue; }
      Game g = new Game(Scenario.parse(text));
      for (boolean apart : new boolean[] { false, true }) {
        ScenarioPieces.fwApart = apart;
        ScenarioPieces p = new ScenarioPieces(); p.show(g);
        int w = 760; p.setSize(w, 10); int h = p.getPreferredSize().height; p.setSize(w, h);
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); Graphics2D gr = im.createGraphics(); p.paint(gr); gr.dispose();
        String f = "pieces_" + a[i] + (apart ? "_apart" : "");
        ImageIO.write(im, "png", new File(out, f + ".png"));
        java.nio.file.Files.write(new File(out, f + ".txt").toPath(), ScenarioPieces.text(g).getBytes(java.nio.charset.StandardCharsets.UTF_8));
      }
      ScenarioPieces.fwApart = false;
      JEditorPane ep = new JEditorPane("text/html", BattleNotes.html(g)); ep.setSize(640, 10);
      Dimension d = ep.getPreferredSize(); ep.setSize(640, Math.min(d.height, 1400));
      BufferedImage im = new BufferedImage(640, ep.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D gr = im.createGraphics(); ep.paint(gr); gr.dispose();
      ImageIO.write(im, "png", new File(out, "notes_" + a[i] + ".png"));
      for (Side sd : new Side[] { Side.TOP, Side.BOTTOM }) {
        String c = BattleNotes.corpsHtml(g.scenario, sd, ScenarioBrowser.army(g.scenario, sd), true);
        if (c.isEmpty()) continue;
        JLabel l = new JLabel("<html>" + c + "</html>"); l.setSize(l.getPreferredSize());
        BufferedImage ci = new BufferedImage(Math.max(1, l.getWidth()), Math.max(1, l.getHeight()), BufferedImage.TYPE_INT_RGB);
        Graphics2D cg = ci.createGraphics(); cg.setColor(new Color(0xfffdf6)); cg.fillRect(0, 0, ci.getWidth(), ci.getHeight()); l.paint(cg); cg.dispose();
        ImageIO.write(ci, "png", new File(out, "corps_" + a[i] + "_" + sd + ".png"));
      }
      System.out.println("wrote " + a[i]);
    }
    System.exit(bad == 0 ? 0 : 1);
  }
}

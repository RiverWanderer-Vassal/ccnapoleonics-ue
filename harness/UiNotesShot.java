// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * Renders for Mark's presentation notes of 11 Nov 2026 (UI only), at the 13" benchmark.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/UiNotesShot.java
 *   java -Djava.awt.headless=true -Dccnue.w=1440 -Dccnue.h=875 -cp "build/mod:$V/*" ccnue.ui.UiNotesShot <outdir> <what> [args]
 * what: browser CODE VIEW(0 VASSAL,1 GMT,2 pieces) [terrainOnly] | game CODE [steps] | stats CODE [actions] | piecestext CODE...
 */
public final class UiNotesShot {
  public static void main(String[] a) throws Exception {
    int[] rc = { 0 };
    SwingUtilities.invokeAndWait(() -> { try { run(a); } catch (Throwable t) { t.printStackTrace(); rc[0] = 1; } });
    System.exit(rc[0]);
  }
  static void run(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    String what = a[1];
    int bw = Integer.getInteger("ccnue.w", 1440), bh = Integer.getInteger("ccnue.h", 875);
    if (what.equals("browser")) {
      String code = a[2]; int view = Integer.parseInt(a[3]); boolean tOnly = a.length > 4 && Boolean.parseBoolean(a[4]);
      ScenarioBrowser.view = view; ScenarioBrowser.terrainOnly = tOnly;
      ScenarioBrowser b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "ui1111", (x, y) -> {});
      b.setSize(bw, bh); lay(b); b.select(scen(code)); lay(b); b.setSize(bw, bh); lay(b);
      if (Boolean.getBoolean("swap")) { b.swap(); lay(b); }
      if (Integer.getInteger("faces") != null) { b.faceChoice.setSelectedIndex(Integer.getInteger("faces")); inval(b); b.setSize(bw, bh); lay(b); }
      if (Integer.getInteger("deck") != null) { b.deckChoice.setSelectedIndex(Integer.getInteger("deck")); b.setSize(bw, bh); lay(b); }
      { JList<String> jl = new JList<>(); Component cr = b.faceChoice.getRenderer().getListCellRendererComponent(jl, b.faceChoice.getItemAt(2), 2, false, false); System.out.println("custom enabled: " + cr.isEnabled() + " (changed cards: " + b.shownSwaps().size() + ")"); }
      // the face choice's list, drawn open under the card box (a headless render has no popup)
      if (Boolean.getBoolean("facelist")) {
        JList<String> jl = new JList<>(); jl.setFont(b.faceChoice.getFont());
        BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D gr = im.createGraphics(); b.printAll(gr);
        Point fp = SwingUtilities.convertPoint(b.faceChoice, 0, b.faceChoice.getHeight(), b); int w = b.faceChoice.getWidth() + 60, y = fp.y;
        for (int i = 0; i < b.faceChoice.getItemCount(); i++) {
          JComponent cr = (JComponent) b.faceChoice.getRenderer().getListCellRendererComponent(jl, b.faceChoice.getItemAt(i), i, i == b.faceChoice.getSelectedIndex(), false);
          int h = cr.getPreferredSize().height + 2; cr.setSize(w, h); cr.setOpaque(true); if (i != b.faceChoice.getSelectedIndex()) cr.setBackground(Color.WHITE);
          Graphics2D lg = (Graphics2D) gr.create(fp.x, y, w, h); cr.printAll(lg); lg.dispose(); y += h;
        }
        gr.setColor(Color.GRAY); gr.drawRect(fp.x, fp.y, w, y - fp.y); gr.dispose();
        ImageIO.write(im, "png", new File(out + "/browser_" + code + "_facelist.png")); return;
      }
      paint(b, out + "/" + (a.length > 5 ? a[5] : "browser_" + code + "_v" + view + (tOnly ? "_t" : "") + (Boolean.getBoolean("swap") ? "_swap" : "")) + ".png");
      for (ScenarioPieces.Group gr : b.pieces.groups) for (ScenarioPieces.Entry e : gr.entries) if (e.tip.contains("<br>")) System.out.println("tip: " + e.tip);
    } else if (what.equals("dice")) {   // a roll whose target stands on a baseline row: the dice stay on the table
      String code = a[2]; Game g = new Game(scen(code), new Random(1)); g.start(); Random r = new Random(Long.parseLong(a.length > 3 ? a[3] : "7"));
      int want = a.length > 4 ? Integer.parseInt(a[4]) : 1, found = 0;
      for (int i = 0; i < 4000 && g.winner() == null; i++) {
        int n = g.rolls.size(); RandomPlayer.step(g, r);
        if (g.rolls.size() > n) { Combat.Roll ro = g.rolls.get(g.rolls.size() - 1); Board.Hex h = ro.at != null ? ro.at : ro.targetId > 0 ? g.piece(ro.targetId).hex : null;
          if (h != null && (h.r == 1 || h.r == g.board.rows) && ++found >= want) { System.out.println("roll at " + h + " " + ro); break; } }
      }
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
      s.panel.refresh();
      Standalone.snap(s, out + "/" + (a.length > 5 ? a[5] : "dice_" + code) + ".png");
    } else if (what.equals("garrison")) {   // a Garrison on the board, and its hover card
      String code = a[2]; Piece gar = null; Game g = null;
      for (long seed = 1; seed < 400 && gar == null; seed++) {
        g = new Game(scen(code), new Random(seed)); g.start(new TreeSet<>(Arrays.asList(a.length > 3 ? a[3].split(",") : new String[] { "GARRISON" })));
        Random r = new Random(seed);
        for (int i = 0; i < 1500 && g.winner() == null && gar == null; i++) { RandomPlayer.step(g, r); for (Piece p : g.pieces()) if (!p.gone && p.hex != null && p.type != null && "GAR".equals(p.type.code)) gar = p; }
      }
      System.out.println("garrison " + gar);
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true; s.panel.refresh();
      Standalone.snap(s, out + "/garrison_" + code + "_board.png");
      JComponent card = s.panel.board.hoverCard(gar.hex, false);
      Dimension d = card.getPreferredSize(); card.setSize(d); lay(card);
      BufferedImage im = new BufferedImage(d.width, d.height, BufferedImage.TYPE_INT_RGB); Graphics2D gr = im.createGraphics(); card.printAll(gr); gr.dispose();
      ImageIO.write(im, "png", new File(out + "/garrison_" + code + "_aid.png"));
      // the board around it, at 2x
      BufferedImage full = ImageIO.read(new File(out + "/garrison_" + code + "_board.png"));
      java.awt.geom.Point2D c = s.panel.board.centre(gar.hex); BoardCanvas b = s.panel.board;
      Point bp = SwingUtilities.convertPoint(b, 0, 0, s.panel);
      int cx = (int) (bp.x + b.ox + c.getX() * b.scale), cy = (int) (bp.y + b.oy + c.getY() * b.scale);
      int x0 = Math.max(0, cx - 160), y0 = Math.max(0, cy - 110);
      BufferedImage z = full.getSubimage(x0, y0, Math.min(320, full.getWidth() - x0), Math.min(220, full.getHeight() - y0));
      BufferedImage z2 = new BufferedImage(z.getWidth() * 2, z.getHeight() * 2, BufferedImage.TYPE_INT_RGB); Graphics2D zg = z2.createGraphics();
      zg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); zg.drawImage(z, 0, 0, z2.getWidth(), z2.getHeight(), null); zg.dispose();
      ImageIO.write(z2, "png", new File(out + "/garrison_" + code + "_zoom.png"));
    } else if (what.equals("aid")) {   // hover cards of the first unit of each type code given (scenario set out)
      Game g = new Game(scen(a[2]), new Random(1));
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true; s.panel.refresh();
      Standalone.snap(s, out + "/aid_" + a[2] + "_board.png");
      for (String code : a[3].split(",")) {
        Piece u = null; for (Piece p : g.pieces()) if (u == null && !p.gone && p.hex != null && p.type != null && p.type.code.equals(code)) u = p;
        if (u == null) { System.out.println("no " + code); continue; }
        JComponent card = s.panel.board.hoverCard(u.hex, false);
        Dimension d = card.getPreferredSize(); card.setSize(d); lay(card);
        BufferedImage im = new BufferedImage(d.width, d.height, BufferedImage.TYPE_INT_RGB); Graphics2D gr = im.createGraphics(); card.printAll(gr); gr.dispose();
        ImageIO.write(im, "png", new File(out + "/aid_" + a[2] + "_" + code + ".png"));
      }
    } else if (what.equals("prompt")) {   // a decision about one unit (take ground, battle back ...): its buttons in the cream strip
      Game g = new Game(scen(a[2]), new Random(3)); g.start(); Random r = new Random(11);
      Set<String> kinds = new HashSet<>(Arrays.asList((a.length > 3 ? a[3] : "ADVANCE,BATTLE_BACK").split(",")));
      for (int i = 0; i < 3000 && g.winner() == null; i++) { Decision d = g.decision(); if (d != null && kinds.contains(d.kind.name()) && i > 20) break; RandomPlayer.step(g, r); }
      System.out.println("decision " + g.decision().kind);
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true; s.panel.refresh();
      Standalone.snap(s, out + "/prompt_" + a[2] + ".png");
    } else if (what.equals("labels")) {   // every scenario: town names placed off the terrain, none over another
      int n = 0, onTerrain = 0, under = 0, clash = 0;
      for (String t : Scenario.builtIn()) {
        Scenario sc = Scenario.parse(t); Game g; try { g = new Game(sc); } catch (RuntimeException e) { continue; }
        BoardCanvas bc = BoardCanvas.probe(g, 1800, false);
        Graphics2D gr = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB).createGraphics();
        Map<Board.Hex, java.awt.geom.Point2D> m = bc.namePlaces(gr);
        List<java.awt.geom.Point2D> seen = new ArrayList<>();
        for (Map.Entry<Board.Hex, java.awt.geom.Point2D> e : m.entrySet()) {
          n++; java.awt.geom.Point2D p = e.getValue(), c = bc.centre(e.getKey());
          if (Math.abs(p.getX() - c.getX()) < 1 && p.getY() > c.getY() + BoardCanvas.R * 0.9) under++;
          Board.Hex at = null; double bd = 1e18; for (Board.Hex o : g.board.allHexes()) { double d = bc.centre(o).distanceSq(p); if (d < bd) { bd = d; at = o; } }
          if (at != null && g.board.tile(at) != Board.Terrain.CLEAR) { onTerrain++; System.out.println("on terrain: " + sc.code + " " + g.board.label(e.getKey()) + " centre on " + g.board.tile(at)); }
          for (java.awt.geom.Point2D q : seen) if (Math.abs(q.getX() - p.getX()) < 40 && Math.abs(q.getY() - p.getY()) < 10) { clash++; System.out.println("close names: " + sc.code + " " + g.board.label(e.getKey())); }
          seen.add(p);
        }
      }
      System.out.println("labels " + n + ", centre on a terrain tile " + onTerrain + ", under the place (fallback) " + under + ", close to another " + clash);
    } else if (what.equals("sheet")) {   // GMT's setup sheet as the chooser draws it
      Game g = new Game(scen(a[2])); ImageIO.write(SetupSheet.render(g, Integer.parseInt(a.length > 3 ? a[3] : "1400"), false), "png", new File(out + "/" + (a.length > 4 ? a[4] : "sheet_" + a[2]) + ".png"));
    } else if (what.equals("stats")) {   // the Player aids' Statistics page for a game played by the computer (CODE [actions, else to the end])
      String code = a[2]; int steps = a.length > 3 ? Integer.parseInt(a[3]) : 100000;
      Game g = new Game(scen(code), new Random(3)); g.start(); HeuristicBot bot = new HeuristicBot(); Random r = new Random(3);
      for (int i = 0; i < steps && g.phase() != Game.Phase.OVER; i++) { try { g.apply(bot.choose(g, r)); } catch (RuntimeException e) { RandomPlayer.step(g, r); } }
      long t0 = System.nanoTime(); String h = GameStats.html(g.scenario, g.encodedHistory());
      System.out.println("stats for " + g.historySize() + " actions in " + (System.nanoTime() - t0) / 1000000 + " ms");
      JEditorPane ep = new JEditorPane("text/html", h); ep.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE); ep.setFont(new JLabel().getFont());
      ep.setSize(1000, 10); ep.setSize(1000, ep.getPreferredSize().height);
      paint(ep, out + "/" + (a.length > 4 ? a[4] : "stats_" + code) + ".png");
      // and the tab in the Player aids window at the benchmark size
      PlayerAids.game = () -> g;
      JTabbedPane tabs = new JTabbedPane(); GameStats st = new GameStats(() -> g); tabs.addTab(I18n.t("ui.panel.battleNotes"), new JLabel()); tabs.addTab(I18n.t("ui.aids.tabStats"), st); tabs.setSelectedIndex(1);
      JPanel win = new JPanel(new BorderLayout()); win.add(tabs); win.setSize(1000, 840); lay(win);
      for (Component c : st.getComponents()) if (c instanceof JScrollPane) { JEditorPane p = (JEditorPane) ((JScrollPane) c).getViewport().getView(); p.setText(h); }
      win.setSize(1000, 840); lay(win); lay(win);
      paint(win, out + "/" + (a.length > 4 ? a[4] : "stats_" + code) + "_tab.png");
    } else if (what.equals("piecestext")) {   // the Game pieces list as the text file it saves (CODE...)
      for (int i = 2; i < a.length; i++) java.nio.file.Files.write(new File(out, a[i] + " pieces.txt").toPath(), ScenarioPieces.text(new Game(scen(a[i]))).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    } else if (what.equals("game")) {
      String code = a[2]; int steps = a.length > 3 ? Integer.parseInt(a[3]) : 0;
      Game g = new Game(scen(code), new Random(1));
      if (steps >= 0) { g.start(); Random r = new Random(7); for (int i = 0; i < steps; i++) RandomPlayer.step(g, r); }
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
      s.panel.refresh(); s.panel.board.cwClosedAt = g.rolls.size();
      Standalone.snap(s, out + "/" + (a.length > 4 ? a[4] : "game_" + code + "_" + steps) + ".png");
    }
  }
  static Scenario scen(String code) { for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(code)) return s; } throw new IllegalArgumentException(code); }
  static void paint(JComponent c, String file) throws Exception {
    BufferedImage im = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics(); c.printAll(gr); gr.dispose();
    ImageIO.write(im, "png", new File(file));
  }
  static void inval(Container c) { c.invalidate(); for (Component k : c.getComponents()) if (k instanceof Container) inval((Container) k); }
  static void lay(Container c) { c.doLayout(); for (Component k : c.getComponents()) if (k instanceof Container) lay((Container) k); }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;

import ccnue.engine.*;
import ccnue.engine.Action;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * Stand-alone hot-seat window for testing the rules outside VASSAL.
 *   java -Dccnue.art=<art dir> -cp ccnue.jar ccnue.ui.Standalone
 * With "--shots <dir> <seed>" it plays a scripted random game headlessly and writes screenshots.
 */
public class Standalone implements Controller {   // (not final: harnesses play one side against a person elsewhere)
  Game game; GamePanel panel; final Deque<List<String>> undo = new ArrayDeque<>();

  Standalone(Game g) { game = g; }
  @Override public Game game() { return game; }
  @Override public boolean canAct(Side s) { return true; }
  @Override public Side viewSide() { Decision d = game.decision(); return d != null && d.side != null ? d.side : game.active(); }
  @Override public void act(Action a) { game.apply(a); }
  @Override public void requestUndo() {
    List<String> h = game.encodedHistory(); if (h.size() <= 1 || game.lastStepRevealed()) return;
    game = Game.replay(game.scenario, h.subList(0, h.size() - 1), new java.util.Random()); panel.logShown = Integer.MAX_VALUE; panel.refresh();
  }
  @Override public void requestOverride(Action a) { game.apply(a); }

  static void setArt(String dir) { Art.setLoader(n -> { try { File f = new File(dir, n); if (!f.exists()) f = new File(dir + "_extra", n); return new FileInputStream(f); } catch (IOException e) { return null; } }); }

  public static void main(String[] args) throws Exception {
    setArt(System.getProperty("ccnue.art", "art"));
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) { String v = System.getProperty("ccnue." + o.name()); if (v != null) ViewOptions.setQuiet(o, Boolean.parseBoolean(v)); }
    Game g = new Game(Scenario.parse(Scenario.ROLICA)); g.start();
    if (args.length > 0 && args[0].equals("--shots")) { shots(args[1], Long.parseLong(args[2])); return; }
    Standalone s = new Standalone(g);
    SwingUtilities.invokeLater(() -> {
      JFrame f = new JFrame(I18n.t("ui.standalone.title", "Rolica"));
      s.panel = new GamePanel(s); f.add(s.panel); s.panel.refresh();
      f.setSize(1600, 1000); f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE); f.setVisible(true);
    });
  }

  /** Headless: render the panel at a few points of a random game. */
  static void shots(String dir, long seed) throws Exception {
    new File(dir).mkdirs();
    String want = System.getProperty("ccnue.scen");   // e.g. EPIC01
    String text = Scenario.ROLICA;
    if (want != null) for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(want)) text = t;
    Game g = new Game(Scenario.parse(text), new Random(seed));
    String deck = System.getProperty("ccnue.deck");   // e.g. DECK:GMT90: shots of the Tactician windows
    if (Boolean.getBoolean("ccnue.preStart")) {   // the set-out battlefield and its tour, before the start
      g.preview(deck != null ? Collections.singleton(deck) : Collections.emptySet());
      Standalone s0 = new Standalone(g); s0.panel = new GamePanel(s0);
      s0.panel.tourStep = -1; snap(s0, dir + "/pre_ready.png");
      int n = s0.panel.tourSteps(g).size();
      String only = System.getProperty("ccnue.tourSteps");   // e.g. 3,5: just these steps (1-based)
      s0.panel.tourPhases.clock = 1_000_000L;   // a fixed clock: a two-phase step is shot in its first phase, mid-flash and settled
      for (int i = 0; i < n; i++) {
        if (only != null && !Arrays.asList(only.split(",")).contains(String.valueOf(i + 1))) continue;
        s0.panel.tourStep = i; snap(s0, dir + "/pre_tour" + (i + 1) + ".png");
        if (s0.panel.tourPhase() < 2) {
          s0.panel.tourPhase2(); s0.panel.tourPhases.clock += 200; snap(s0, dir + "/pre_tour" + (i + 1) + "b_flash.png");
          s0.panel.tourPhases.clock += 5000; snap(s0, dir + "/pre_tour" + (i + 1) + "c_final.png");
        }
        s0.panel.tourStopPhases();
      }
      return;
    }
    if (deck != null) g.start(Collections.singleton(deck)); else g.start();
    Standalone s = new Standalone(g);
    s.panel = new GamePanel(s);
    Random r = new Random(seed);
    int shot = 0;
    snap(s, dir + "/shot0_setup.png");
    s.panel.tourStep = -1;   // the scenario tour is shown once; the later shots show the prompts
    for (int step = 0; step < 4000 && g.phase() != Game.Phase.OVER && shot < 8; step++) {
      Decision d = g.decision();
      boolean interesting = (d.kind == Decision.Kind.COMBAT && g.rolls.size() > s.panel.rollsAtTurnStart && step > 40)
          || (d.kind == Decision.Kind.RESPOND && (Boolean.getBoolean("ccnue.tacOnly") ? d.options.stream().anyMatch(o -> o.contains(":")) : true)) || d.kind == Decision.Kind.RETREAT || (d.kind == Decision.Kind.MOVE && step > 20 && r.nextInt(30) == 0);
      String kinds = System.getProperty("ccnue.kinds");   // e.g. CHOOSE_CARD,IGNORE_FLAGS: shots of just these decisions
      if (kinds != null) interesting = Arrays.asList(kinds.split(",")).contains(d.kind.name()) && g.decision().side != null;
      if (interesting && (kinds != null || r.nextInt(3) == 0)) {
        if (d.kind == Decision.Kind.MOVE && !d.pieces.isEmpty()) s.panel.board.selected = d.pieces.get(0);
        if (d.kind == Decision.Kind.COMBAT && !d.pieces.isEmpty()) s.panel.board.selected = d.pieces.get(0);
        s.panel.refresh();
        snap(s, dir + "/shot" + (++shot) + "_" + d.kind + ".png");
        s.panel.board.selected = null;
      }
      RandomPlayer.step(g, r);
      s.panel.refresh();
    }
  }
  static void snap(Standalone s, String file) throws Exception {
    GamePanel p = s.panel; p.refresh();
    int w = Integer.getInteger("ccnue.w", 1600), h = Integer.getInteger("ccnue.h", 1000);
    p.setSize(w, h); layout(p);
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics(); p.printAll(g); g.dispose();
    ImageIO.write(im, "png", new File(file));
  }
  static void layout(Container c) { c.doLayout(); for (Component k : c.getComponents()) if (k instanceof Container) layout((Container) k); }
}

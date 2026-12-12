// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import ccnue.ui.BoardCanvas.UnitState;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * Unit states on the board (Mark, 11 Nov 2026): renders, from random games, each state in a real position, with a crop
 * of each (2x) round the hexes that show it:
 *   move    a Base Game scenario mid-movement: ordered-not-moved, moved and finished units;
 *   combat  the combat phase: can battle, moved and can battle, an attacker with a Combined Arms partner, its target;
 *   battery a Grand Battery (GMT 90 deck): its one outline round the batteries, and its target;
 *   epic    the Austerlitz EPIC (EPIC01) mid-movement;
 * and checks that every piece is shown done (the grey outline) exactly when doneShown says so.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/UnitStatesShot.java
 *   java -Djava.awt.headless=true -Dccnue.w=1440 -Dccnue.h=875 -cp "build/mod:$V/*" ccnue.ui.UnitStatesShot <outdir> [seeds]
 */
public final class UnitStatesShot {
  static int checks, fails;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }

  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : "shots"; new File(out).mkdirs();
    int seeds = a.length > 1 ? Integer.parseInt(a[1]) : 40;
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    ImageIO.write(BoardColours.chart(), "png", new File(out + "/unit_states_legend.png"));   // Help › Board colours
    boolean move = false, combat = false, battery = false, epic = false;
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text);
      boolean isEpic = sc.code.equals("EPIC01"), anyEpic = sc.code.startsWith("EPIC");   // Grand Batteries: EPIC too
      if (!sc.collection.startsWith("Core") && !anyEpic) continue;
      if (anyEpic && !isEpic && battery) continue;
      if (isEpic && epic && battery) continue;
      for (int seed = 1; seed <= seeds && !(move && combat && battery && epic); seed++) {
        if (anyEpic && (isEpic ? epic && battery : battery)) break;
        Set<String> opts = Collections.singleton("DECK:GMT90");
        Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(opts);
        Random r = new Random(seed * 13L);
        for (int step = 0; step < 1500 && g.phase() != Game.Phase.OVER; step++) {
          Decision d = g.decision();
          Map<UnitState, Integer> n = counts(g);
          for (Piece p : g.pieces()) if (!p.gone && p.hex != null)
            check((BoardCanvas.pieceState(g, p, null) == UnitState.DONE) == BoardCanvas.doneShown(g, p, null), "grey outline exactly when done: " + sc.code + " " + p);
          if (d != null && d.kind == Decision.Kind.MOVE && step > 20) {
            if (isEpic && !epic && n.get(UnitState.ORDERED) >= 2 && n.get(UnitState.MOVED) >= 2) {
              System.out.println("EPIC " + sc.code + " seed " + seed + " step " + step + " " + n);
              shoot(text, opts, seed, step, out + "/unit_states_epic_austerlitz.png", null); epic = true;
            }
            if (!isEpic && !move && n.get(UnitState.ORDERED) >= 1 && n.get(UnitState.MOVED) >= 1 && n.get(UnitState.DONE) >= 1) {
              System.out.println("MOVE " + sc.code + " seed " + seed + " step " + step + " " + n);
              shoot(text, opts, seed, step, out + "/unit_states_move.png", null); move = true;
            }
          }
          if (d != null && d.kind == Decision.Kind.COMBAT && g.battleInProgress() == null) {
            if (!anyEpic && !combat && n.get(UnitState.CAN_BATTLE) >= 1 && n.get(UnitState.CAN_BATTLE_MOVED) >= 1) {
              for (int id : d.pieces) {   // an attacker with a Combined Arms partner
                Piece att = g.piece(id); if (att.arm() == Types.Arm.ARTILLERY) continue;
                for (Hex t : Combat.targets(g, att)) {
                  if (Board.distance(att.hex, t) != 1) continue;
                  List<Integer> ca = Combat.combinedArmsCandidates(g, att, t);
                  if (ca.isEmpty()) continue;
                  int still = 0, stillMoved = 0;   // both ambers still showing beside the attack
                  for (Piece q : g.pieces()) {
                    if (q.isLeader() || q.id == id || q.id == ca.get(0)) continue;
                    UnitState qs = BoardCanvas.pieceState(g, q, null);
                    if (qs == UnitState.CAN_BATTLE) still++; else if (qs == UnitState.CAN_BATTLE_MOVED) stillMoved++;
                  }
                  if (still < 1 || stillMoved < 1) continue;
                  System.out.println("COMBAT " + sc.code + " seed " + seed + " step " + step + " " + n + " attacker " + att + " target " + t + " CA " + ca);
                  shoot(text, opts, seed, step, out + "/unit_states_combat.png", b -> { b.selected = id; b.pendingTarget = t; b.cacChosen.add(ca.get(0)); });
                  combat = true; break;
                }
                if (combat) break;
              }
            }
            if (!battery) for (int id : d.pieces) {   // a Grand Battery of two batteries or more
              Piece att = g.piece(id); if (att.arm() != Types.Arm.ARTILLERY) continue;
              for (Hex t : Combat.targets(g, att)) {
                if (Board.distance(att.hex, t) < 2) continue;
                List<Integer> gb = Combat.grandBatteryDefault(g, att, t);   // linked to the lead through adjacent batteries
                if (gb.size() < Integer.getInteger("gb", 2)) continue;
                System.out.println("BATTERY " + sc.code + " seed " + seed + " step " + step + " lead " + att + " target " + t + " batteries " + gb);
                shoot(text, opts, seed, step, out + "/unit_states_grand_battery.png", b -> { b.selected = id; b.cacChosen.addAll(gb); b.pendingTarget = t; });
                battery = true; break;
              }
              if (battery) break;
            }
          }
          RandomPlayer.step(g, r);
        }
      }
    }
    System.out.println("checks " + checks + ", failed " + fails + (move ? "" : ", NO move shot") + (combat ? "" : ", NO combat shot") + (battery ? "" : ", NO battery shot") + (epic ? "" : ", NO EPIC shot"));
    System.exit(fails == 0 && move && combat && battery && epic ? 0 : 1);
  }

  static Map<UnitState, Integer> counts(Game g) {
    Map<UnitState, Integer> m = new EnumMap<>(UnitState.class);
    for (UnitState s : UnitState.values()) m.put(s, 0);
    for (Piece p : g.pieces()) { if (p.isLeader()) continue; UnitState s = BoardCanvas.pieceState(g, p, null); if (s != null) m.merge(s, 1, Integer::sum); }
    return m;
  }

  interface Setup { void apply(BoardCanvas b); }

  /** Replays the game to the step, sets up the board (a selection), renders it, and writes a 2x crop round the hexes
   *  that show a state. */
  static void shoot(String text, Set<String> opts, int seed, int upTo, String file, Setup setup) throws Exception {
    // on the event thread: the battle log's HTML must not be laid out by the EDT while it is painted here
    Exception[] err = { null };
    SwingUtilities.invokeAndWait(() -> { try { shoot0(text, opts, seed, upTo, file, setup); } catch (Exception e) { err[0] = e; } });
    if (err[0] != null) throw err[0];
  }
  static void shoot0(String text, Set<String> opts, int seed, int upTo, String file, Setup setup) throws Exception {
    Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(opts);
    Random r = new Random(seed * 13L);
    for (int step = 0; step < upTo; step++) RandomPlayer.step(g, r);
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
    s.panel.refresh(); s.panel.board.cwClosedAt = g.rolls.size();
    Standalone.snap(s, file);   // a first paint: the turn is tracked (it clears a selection)
    BoardCanvas b = s.panel.board;
    if (setup != null) { setup.apply(b); Standalone.snap(s, file); }
    List<Hex> battery = new ArrayList<>();
    Map<Hex, UnitState> st = b.hexStates(battery);
    Set<Hex> all = new HashSet<>(st.keySet()); all.addAll(battery);
    for (Map.Entry<Hex, UnitState> e : st.entrySet()) System.out.println("  " + e.getKey() + " " + e.getValue());
    if (!battery.isEmpty()) System.out.println("  battery " + battery);
    // the crop: the hexes of the attack (or every state hex), in screen pixels
    Set<Hex> focus = new HashSet<>();
    for (Map.Entry<Hex, UnitState> e : st.entrySet()) if (e.getValue().ordinal() <= UnitState.PARTNER.ordinal()) focus.add(e.getKey());
    focus.addAll(battery);
    if (focus.isEmpty()) focus = all;
    BufferedImage im = ImageIO.read(new File(file));
    Point o = SwingUtilities.convertPoint(b, 0, 0, s.panel);
    double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9;
    for (Hex h : focus) {
      java.awt.geom.Point2D c = b.centre(h);
      double x = o.x + b.ox + c.getX() * b.scale, y = o.y + b.oy + c.getY() * b.scale;
      x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y);
    }
    double pad = BoardCanvas.R * b.scale * 2.2;
    int cx0 = (int) Math.max(0, x0 - pad), cy0 = (int) Math.max(0, y0 - pad);
    int cx1 = (int) Math.min(im.getWidth(), x1 + pad), cy1 = (int) Math.min(im.getHeight(), y1 + pad);
    if (cx1 - cx0 > 720) { int m = (int) ((x0 + x1) / 2); cx0 = Math.max(0, m - 360); cx1 = Math.min(im.getWidth(), m + 360); }
    if (cy1 - cy0 > 440) { int m = (int) ((y0 + y1) / 2); cy0 = Math.max(0, m - 220); cy1 = Math.min(im.getHeight(), m + 220); }
    BufferedImage crop = im.getSubimage(cx0, cy0, cx1 - cx0, cy1 - cy0);
    BufferedImage z = new BufferedImage(crop.getWidth() * 2, crop.getHeight() * 2, BufferedImage.TYPE_INT_RGB);
    Graphics2D zg = z.createGraphics();
    zg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    zg.drawImage(crop, 0, 0, z.getWidth(), z.getHeight(), null); zg.dispose();
    ImageIO.write(z, "png", new File(file.replace(".png", "_zoom.png")));
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import java.io.File;
import java.util.*;

/**
 * Done units (Mark, 10 Nov 2026; a grey hex outline since 11 Nov 2026): finds, in random games, an ordered unit that is
 * done (grey outline) at one Combat decision and lit again (amber, or lighter amber if it has moved) at a later one in
 * the same turn because an enemy unit retreated into its range, and renders both, plus a mid-turn board with done and
 * still-able ordered units. Also checks that, at every Combat decision, an ordered unit of the side to act has the grey
 * outline exactly when the engine offers it no battle, and an amber one exactly when it is offered one.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/DoneShot.java
 *   java -Djava.awt.headless=true -Dccnue.w=1440 -Dccnue.h=875 -cp "build/mod:$V/*" ccnue.ui.DoneShot <outdir> [seeds] [scenario codes]
 */
public final class DoneShot {
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : "shots"; new File(out).mkdirs();
    int seeds = a.length > 1 ? Integer.parseInt(a[1]) : 40;
    Set<String> only = a.length > 2 ? new HashSet<>(Arrays.asList(a[2].split(","))) : null;
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) { String v = System.getProperty("ccnue." + o.name()); if (v != null) ViewOptions.setQuiet(o, Boolean.parseBoolean(v)); }   // e.g. -Dccnue.FIGURES=true
    String tag = System.getProperty("ccnue.tag", "");   // added to the file names
    int combats = 0, mismatches = 0; boolean litShot = false, midShot = false;
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text);
      if (only != null ? !only.contains(sc.code) : sc.code.startsWith("EPIC") || sc.code.startsWith("GB")) continue;
      for (int seed = 1; seed <= seeds; seed++) {
        Game g = new Game(Scenario.parse(text), new Random(seed)); g.start();
        Random r = new Random(seed * 31L);
        Map<Integer, Integer> doneAt = new HashMap<>();   // unit id -> step it was last seen greyed at a Combat decision
        Map<Integer, Hex> enemyAt = new HashMap<>(); int turn = -1;
        for (int step = 0; step < 3000 && g.phase() != Game.Phase.OVER; step++) {
          Decision d = g.decision();
          if (g.turn() != turn) { turn = g.turn(); doneAt.clear(); }
          if (d != null && d.kind == Decision.Kind.COMBAT && g.battleInProgress() == null) {
            combats++;
            int able = 0, done = 0;
            for (Piece p : g.pieces()) {
              if (p.gone || p.hex == null || p.side != g.active() || p.isLeader() || !p.ordered) continue;
              boolean grey = BoardCanvas.doneShown(g, p), offered = d.pieces.contains(p.id);
              BoardCanvas.UnitState st = BoardCanvas.pieceState(g, p, null);
              boolean amber = st == BoardCanvas.UnitState.CAN_BATTLE || st == BoardCanvas.UnitState.CAN_BATTLE_MOVED;
              if ((st == BoardCanvas.UnitState.DONE) != grey || amber != offered || (amber && (st == BoardCanvas.UnitState.CAN_BATTLE_MOVED) != (p.moved > 0))) { mismatches++; System.out.println("STATE MISMATCH " + sc.code + " seed " + seed + " step " + step + " " + p.id + " state=" + st + " grey=" + grey + " offered=" + offered); }
              if (grey == offered) { mismatches++; System.out.println("MISMATCH " + sc.code + " seed " + seed + " step " + step + " " + p.id + " grey=" + grey + " offered=" + offered); }
              if (grey) done++; else able++;
              if (!grey && doneAt.containsKey(p.id) && !litShot) {   // lit again: was an enemy unit's retreat the reason?
                for (Hex t : Combat.targets(g, p)) {
                  Piece e = g.unitAt(t);
                  if (e != null && e.side != p.side && !t.equals(enemyAt.get(e.id))) {
                    System.out.println("LIT " + sc.code + " seed " + seed + " steps " + doneAt.get(p.id) + "->" + step + " unit " + p.id + " " + p.type.code + "@" + p.hex + " target " + e.type.code + " now " + t + " was " + enemyAt.get(e.id));
                    shoot(text, seed, doneAt.get(p.id), out + "/done_units_lit_before" + tag + ".png", p.id);
                    shoot(text, seed, step, out + "/done_units_lit_after" + tag + ".png", p.id);
                    litShot = true; break;
                  }
                }
              }
              if (grey) doneAt.put(p.id, step);
            }
            if (!midShot && done >= 1 && able >= 2 && step > 30) { System.out.println("MID " + sc.code + " seed " + seed + " step " + step); shoot(text, seed, step, out + "/done_units_mid" + tag + ".png", null); midShot = true; }
            enemyAt.clear();
            for (Piece e : g.pieces()) if (!e.gone && e.hex != null && e.side != g.active()) enemyAt.put(e.id, e.hex);
          }
          RandomPlayer.step(g, r);
        }
        if (litShot && midShot && only == null && System.getProperty("all") == null) break;
      }
      if (litShot && midShot && only == null && System.getProperty("all") == null) break;
    }
    System.out.println("combat decisions " + combats + ", mismatches " + mismatches + (litShot ? "" : ", NO lit-again case found"));
    System.exit(mismatches == 0 ? 0 : 1);
  }

  /** Replays the same game to the step and renders it. */
  static void shoot(String text, int seed, int upTo, String file, Integer mark) throws Exception {
    Game g = new Game(Scenario.parse(text), new Random(seed)); g.start();
    Random r = new Random(seed * 31L);
    for (int step = 0; step < upTo; step++) RandomPlayer.step(g, r);
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
    s.panel.refresh(); s.panel.board.cwClosedAt = g.rolls.size();   // the last roll's window closed: the board in full
    Standalone.snap(s, file);
  }
}

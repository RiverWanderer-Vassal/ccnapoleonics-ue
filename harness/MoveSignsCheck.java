// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import java.io.File;
import java.util.*;

/**
 * The movement signs (core MoveSigns; Mark, 20 Nov 2026): in random games, at every Move decision, for every unit offered
 * and every hex it may reach, the No Battle sign (Game.moveSigns) must say what the move itself then does (the unit's
 * noBattle on a trial copy with that move made, while the turn is still on); renders one board with the signs showing.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/MoveSignsCheck.java
 *   xvfb-run java -Dccnue.w=1440 -Dccnue.h=875 -cp "build/mod:$V/*" ccnue.ui.MoveSignsCheck <outdir> [seeds]
 */
public final class MoveSignsCheck {
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : "shots"; new File(out).mkdirs();
    int seeds = a.length > 1 ? Integer.parseInt(a[1]) : 3;
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    int checked = 0, wrong = 0, stops = 0, nobs = 0; boolean shot = false;
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text);
      if (sc.code.startsWith("EPIC") || sc.code.startsWith("GB")) continue;
      for (int seed = 1; seed <= seeds; seed++) {
        Game g = new Game(Scenario.parse(text), new Random(seed)); g.start();
        Random r = new Random(seed * 31L);
        for (int step = 0; step < 600 && g.phase() != Game.Phase.OVER; step++) {
          Decision d = g.decision();
          if (d != null && d.kind == Decision.Kind.MOVE) {
            for (int id : d.pieces) {
              Piece p = g.piece(id); if (p.isLeader()) continue;
              int s = 0, n = 0;
              for (Map.Entry<Hex, Integer> e : g.reachable(p).entrySet()) {
                Hex h = e.getKey(); if (h.equals(p.hex)) continue;
                boolean[] sg = g.moveSigns(p, h, e.getValue());
                Game t;
                try { t = g.trial(new Action(Action.Type.MOVE, String.valueOf(id), h.toString())); } catch (RuntimeException ex) { continue; }
                if (t.turn() != g.turn() || t.piece(id).moved == 0) continue;   // the turn ran on past the move (nothing could battle): nothing left to compare
                checked++; if (sg[0]) s++; if (sg[1]) n++;
                if (t.piece(id).noBattle != sg[1]) { wrong++; if (wrong < 20) System.out.println("WRONG " + sc.code + " seed " + seed + " step " + step + " " + p.type.code + " " + p.hex + "->" + h + " sign " + sg[1] + " move " + t.piece(id).noBattle); }
              }
              stops += s; nobs += n;
              if (!shot && s > 0 && n > s) { shoot(g, id, out + "/move_signs.png"); shot = true; System.out.println("SHOT " + sc.code + " seed " + seed + " step " + step + " unit " + p.type.code + "@" + p.hex); }
            }
          }
          RandomPlayer.step(g, r);
        }
      }
    }
    System.out.println("hexes checked " + checked + " (stop signs " + stops + ", no battle " + nobs + "), wrong " + wrong);
    System.exit(wrong == 0 ? 0 : 1);
  }
  static void shoot(Game g, int id, String file) throws Exception {
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
    s.panel.refresh(); s.panel.board.cwClosedAt = g.rolls.size(); s.panel.board.selected = id;
    Standalone.snap(s, file);
  }
}

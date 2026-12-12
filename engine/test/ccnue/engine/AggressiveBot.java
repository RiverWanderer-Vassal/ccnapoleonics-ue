// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import java.util.*;

/**
 * A yardstick that plays boldly (cc-ue-core docs/ai-opponent.md, "Measuring": measuring only against a copy of the
 * same cautious bot rewards caution). It orders the units nearest the enemy, moves every ordered unit as close to the
 * enemy as it can (preferring a hex it can battle from), and battles with every unit that has a target, the best shot
 * first. Everything else is the first-level bot's. Frozen: do not tune it; it is a measuring stick.
 */
public final class AggressiveBot {
  private final HeuristicBot base = new HeuristicBot();
  private final Set<Integer> moved = new HashSet<>(); private int movedTurn = -1;
  private String reason = "";
  public String reason() { return reason; }

  public Action choose(Game g, Random r) {
    Decision d = g.decision();
    if (d != null && g.players() == 2 && !Epic.on(g)) {
      try {
        switch (d.kind) {
          case ORDER: {
            Piece best = null; int bd = 99;
            for (int id : d.pieces) { Piece p = g.piece(id); if (p.ordered || p.isLeader()) continue; int v = HeuristicBot.distEnemy(g, p.hex, p.side); if (v < bd) { bd = v; best = p; } }
            if (best != null) { reason = "orders the unit nearest the enemy"; return new Action(Action.Type.ORDER, String.valueOf(best.id)); }
            break;
          }
          case MOVE: {
            if (movedTurn != g.turn()) { moved.clear(); movedTurn = g.turn(); }
            for (int id : d.pieces) {
              Piece p = g.piece(id); if (p.isLeader() || p.moved > 0 || p.moveDone || !moved.add(id)) continue;
              Hex best = null; double bv = -1e9;
              for (Hex h : g.reachable(p).keySet()) { double v = -HeuristicBot.distEnemy(g, h, p.side) + 0.3 * HeuristicBot.bestShot(g, p, h); if (v > bv) { bv = v; best = h; } }
              if (best != null && !best.equals(p.hex) && HeuristicBot.distEnemy(g, best, p.side) < HeuristicBot.distEnemy(g, p.hex, p.side)) { reason = "closes with the enemy"; return new Action(Action.Type.MOVE, String.valueOf(id), best.toString()); }
            }
            break;
          }
          case COMBAT: {
            Piece ba = null; Hex bt = null; double bv = -1;
            for (int id : d.pieces) { Piece p = g.piece(id); for (Hex t : Combat.targets(g, p)) { double v = HeuristicBot.bestShot(g, p, p.hex); if (v > bv) { bv = v; ba = p; bt = t; } } }
            if (ba != null) { reason = "battles"; return new Action(Action.Type.ATTACK, String.valueOf(ba.id), bt.toString()); }
            break;
          }
          default:
        }
      } catch (RuntimeException e) { /* the first-level bot answers */ }
    }
    Action a = base.choose(g, r); reason = base.reason(); return a;
  }
}

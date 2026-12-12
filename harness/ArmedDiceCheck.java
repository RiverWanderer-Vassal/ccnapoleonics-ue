// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;
import ccnue.engine.Board.Hex;

/** Every attacker's Tactician card that changes the dice of an attack (Mark, 15 Nov 2026: "It won't just be ACB will it"):
 *  the die on the target counts the card armed on the attacker as if played (BoardCanvas: a.tac set for the preview).
 *  Each card in a position where it applies: the preview without it and with it.  java -cp "/tmp/et:$V/*:out" ccnue.engine.ArmedDiceCheck */
public final class ArmedDiceCheck {
  static Game g;
  static Piece put(String code, Side s, String hex) {
    for (Piece p : g.pieces) if (!p.isLeader() && p.side == s && (code.equals("*") || p.type.code.equals(code)) && !used.contains(p)) { used.add(p); p.hex = Board.parse(hex); return p; }
    throw new IllegalStateException("no " + code);
  }
  static Set<Piece> used = new HashSet<>();
  static void row(String card, Tactician t, Piece a, String target) {
    Hex h = Board.parse(target);
    int without = Combat.previewDice(g, a, h, null);
    a.tac = t; int with = Combat.previewDice(g, a, h, null); a.tac = null;
    System.out.printf("%-26s %s at %s: %d without, %d with (%+d)%n", card, a.type.code, target, without, with, with - without);
  }
  public static void main(String[] x) {
    g = EngineTest.gmt(1, "DECK:GMT90");
    for (Piece p : g.pieces) p.hex = null;   // an empty field: each case set out on its own
    Side B = g.scenario.sideNation.get(Side.TOP) == Types.Nation.FRENCH ? Side.BOTTOM : Side.TOP, F = B.other();
    // artillery firing at range 2
    Piece art = put("FA", B, "4,4"); Piece tgt = put("*", F, "4,6");
    row("Artillery Combat Bonus", Tactician.ARTILLERY_COMBAT_BONUS, art, "4,6");
    // infantry with a Leader: melee and ranged
    Piece inf = put("LN", B, "8,4"); Piece ldr = null; for (Piece p : g.pieces) if (p.isLeader() && p.side == B) { ldr = p; break; } ldr.hex = inf.hex;
    Piece adj = put("*", F, "8,5"); Piece far = put("*", F, "9,6");
    row("Infantry Melee Leader", Tactician.INFANTRY_MELEE_LEADER, inf, "8,5");
    adj.hex = null; row("Infantry Ranged Leader", Tactician.INFANTRY_RANGED_LEADER, inf, "9,6");
    // cavalry with a Leader, melee
    Piece cav = put("HC", B, "12,4"); Piece l2 = null; for (Piece p : g.pieces) if (p.isLeader() && p.side == B && p != ldr) { l2 = p; break; } l2.hex = cav.hex;
    put("*", F, "12,5");
    row("Cavalry Leader", Tactician.CAVALRY_LEADER, cav, "12,5");
    // moved infantry firing (Superb Infantry Training: not halved)
    Piece mv = put("LN", B, "2,2"); mv.moved = 1; put("*", F, "2,4");
    row("Superb Infantry Training", Tactician.SUPERB_INFANTRY_TRAINING, mv, "2,4");
    // cavalry against a square (Break The Square: no 1-die cap)
    Piece c2 = put("LC", B, "6,2"); Piece sq = put("*", F, "6,3"); while (sq.arm() != Types.Arm.INFANTRY) { sq.hex = null; sq = put("*", F, "6,3"); } sq.squareSlot = 100;
    row("Break The Square", Tactician.BREAK_THE_SQUARE, c2, "6,3");
    System.out.println("(Sappers acts on terrain: it shows where the target is in a town or forest.)");
  }
}

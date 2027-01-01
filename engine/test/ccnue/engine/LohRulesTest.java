// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Leaders of Honor beyond the Quatre Bras four (full roster, 6 Nov 2026), set up directly in EPIC20 Ligny:
 * <ul>
 * <li>the roster: 46 cards; aliases (Wellington, Massena, Saint-Cyr) find their card;</li>
 * <li>off-turn reactions offered to the defender: First Strike (Napoleon's Coup, his unit or an adjacent one), Charge
 *     if Charged (Murat), Leader Orders a Fall Back (Charles, attached only), Cavalry Leader (Uxbridge's Signature,
 *     attached), Battle Back Bonus (Davout's Signature, adjacent);</li>
 * <li>a Fatigued card offers no Coup; a used Coup is not offered again;</li>
 * <li>The Emperor: Napoleon eliminated, 3 banners to the enemy and a Command card lost.</li>
 * </ul>
 */
public class LohRulesTest {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }
  static Scenario scen(String code) { for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(code)) return s; } throw new IllegalStateException(code); }

  /** EPIC20 with one French leader made a Leader of Honor under the given card name, the French not on turn. */
  static Game game(String card) {
    Scenario s = scen("EPIC20"); s.honors.clear();
    String ld = null; for (String[] l : s.leaders) if (l[0].equals("BOTTOM")) { ld = l[2]; break; }
    s.honors.add(new String[] { "BOTTOM", card, ld });
    Game g = new Game(s, new Random(5)); g.start(new HashSet<>(Arrays.asList("DECK:GMT90", "IT6")));
    for (int i = 0; i < 80 && g.decision().kind != Decision.Kind.PLAY_CARD; i++) RandomPlayer.step(g, new Random(i));
    g.active = Side.TOP;
    return g;
  }
  static Piece leader(Game g) { return g.piece(g.it.honors.keySet().iterator().next()); }
  /** A French unit of this arm, placed with the leader (attached) or next to him, clear of everything else. */
  static Piece place(Game g, Arm arm, boolean attached) {
    Piece l = leader(g); Hex at = Board.parse("10,6");
    for (Piece p : g.pieces) if (p.hex != null && Board.distance(p.hex, at) <= 2) p.hex = null;
    l.hex = at;
    Piece u = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader() && !p.gone && p.arm() == arm && p.hex != null) { u = p; break; }
    u.hex = attached ? at : Board.parse("11,6");
    return u;
  }
  static Piece enemy(Game g, Arm arm, Piece du) {
    Piece e = null; for (Piece p : g.pieces) if (p.side == Side.TOP && !p.isLeader() && !p.gone && p.arm() == arm && p.hex != null) { e = p; break; }
    for (Hex n : g.board.neighbours(du.hex)) if (g.unitAt(n) == null && g.leaderAt(n) == null) { e.hex = n; break; }
    return e;
  }
  static boolean has(List<String> l, String what) { for (String o : l) if (o.contains(":" + what + ":")) return true; return false; }

  public static void main(String[] a) {
    check(Inspired.ROSTER.size() == 46, "the roster has 46 cards (" + Inspired.ROSTER.size() + ")");
    check(Inspired.ROSTER.containsKey(Inspired.canon("Wellington")) && Inspired.ROSTER.containsKey(Inspired.canon("Massena")) && Inspired.ROSTER.containsKey(Inspired.canon("Saint-Cyr")), "aliases find their cards");
    { // Napoleon: First Strike for his unit or an adjacent one
      Game g = game("Napoleon"); Piece du = place(g, Arm.INFANTRY, false); Piece e = enemy(g, Arm.INFANTRY, du);
      check(has(Inspired.meleeOptions(g, e, du, false, false), "FIRST_STRIKE"), "Napoleon: First Strike offered for an adjacent unit");
      Inspired.Honor h = g.it.honors.values().iterator().next(); h.coupUsed = true;
      check(!has(Inspired.meleeOptions(g, e, du, false, false), "FIRST_STRIKE"), "Napoleon: not offered once used");
      h.coupUsed = false; h.fatigued = true;
      check(!has(Inspired.meleeOptions(g, e, du, false, false), "FIRST_STRIKE"), "Napoleon: not offered Fatigued");
    }
    { // Murat: Charge if Charged, cavalry against cavalry
      Game g = game("Murat"); Piece du = place(g, Arm.CAVALRY, true); Piece e = enemy(g, Arm.CAVALRY, du); Piece ei = enemy(g, Arm.INFANTRY, du);
      check(has(Inspired.meleeOptions(g, e, du, false, false), "CHARGE_IF_CHARGED"), "Murat: Charge if Charged against cavalry");
      check(!has(Inspired.meleeOptions(g, ei, du, false, false), "CHARGE_IF_CHARGED"), "Murat: not against infantry");
    }
    { // Charles: Leader Orders a Fall Back, attached only
      Game g = game("Charles"); Piece du = place(g, Arm.INFANTRY, true); Piece e = enemy(g, Arm.INFANTRY, du);
      check(has(Inspired.meleeOptions(g, e, du, false, true), "LEADER_ORDERS_FALL_BACK"), "Charles: Fall Back with him attached");
      Game g2 = game("Charles"); Piece du2 = place(g2, Arm.INFANTRY, false); Piece e2 = enemy(g2, Arm.INFANTRY, du2);
      check(!has(Inspired.meleeOptions(g2, e2, du2, false, true), "LEADER_ORDERS_FALL_BACK"), "Charles: not for an adjacent unit");
    }
    { // Uxbridge: Cavalry Leader as his Signature, attached
      Game g = game("Uxbridge"); Piece du = place(g, Arm.CAVALRY, true); Piece e = enemy(g, Arm.INFANTRY, du);
      check(has(Inspired.meleeOptions(g, e, du, false, false), "CAVALRY_LEADER"), "Uxbridge: Cavalry Leader when his cavalry is attacked");
    }
    { // Davout: Battle Back Bonus for an adjacent unit
      Game g = game("Davout"); Piece du = place(g, Arm.INFANTRY, false);
      check(Inspired.offTurnSig(g, Tactician.BATTLE_BACK_BONUS, du) != null, "Davout: Battle Back Bonus for an adjacent unit");
      g.tacHands.get(Side.BOTTOM).clear();
      check(Inspired.offTurnSig(g, Tactician.BATTLE_BACK_BONUS, du) == null, "Davout: not without a Tactician card to pay");
    }
    { // The Emperor
      Game g = game("Napoleon"); Piece l = leader(g); int b = g.banners(Side.TOP), hand = g.hands.get(Side.BOTTOM).size();
      g.eliminate(l, Side.TOP, "casualty");
      check(g.banners(Side.TOP) == b + 4, "The Emperor: his banner and 3 more (" + (g.banners(Side.TOP) - b) + ")");
      check(g.hands.get(Side.BOTTOM).size() == hand - 1, "The Emperor: a Command card lost");
    }
    System.out.println("Leaders of Honor rules: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

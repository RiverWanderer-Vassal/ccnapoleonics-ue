// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;
import ccue.engine.Side;

/**
 * GB1_GIFT_KEPT and the at-most-6 cap (Mark, 27 Dec 2026, from his Grand Battles (1st Edition) Quick Reference, "Corps
 * Commander hand size (variant)": "If the new card is donated by the CiC, a different card must be discarded"): random
 * 8-player first-edition Grand Battles with the Community hand limit. Checks: whenever a Corps Commander discards down to
 * the limit, the Scout card his CIC gave him this turn is never offered or taken (unless it is all he holds); the
 * limit is never above 6; no Corps Commander starts a turn over it; games replay exactly; without the option (older
 * games) the gift may be discarded as before.
 */
public class GiftKeptTest {
  public static void main(String[] a) {
    int bad = 0, limitAsks = 0, giftAsks = 0, oldGiftOffered = 0, games = 0;
    List<String> gb = new ArrayList<>();
    for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.startsWith("GB")) gb.add(t); }
    int n = Integer.getInteger("games", 40);
    for (int k = 0; k < n; k++) {
      String text = gb.get(k % gb.size()); long seed = 500 + k; boolean old = k % 5 == 4;
      Game g = new Game(Scenario.parse(text), new Random(seed));
      g.start(new HashSet<>(Arrays.asList("DECK:GMT90", "PLAYERS:8", "GB1", GrandBattle.CORPS_HAND)));
      if (old) g.options.remove(GrandBattle.GIFT_KEPT);
      games++;
      for (Side s : Side.values()) if (GrandBattle.corpsLimit(g, s) > 6) { bad++; System.out.println(g.scenario.code + ": limit above 6"); }
      Random r = new Random(seed); int lastTurn = -1;
      for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        if (g.turn() != lastTurn) {   // a new turn: nobody over the limit
          lastTurn = g.turn();
          if (d != null && !"prompt.gbCorpsDiscard".equals(d.msg == null ? "" : d.msg.key))
            for (Side s : Side.values()) for (Board.Flank f : Board.Flank.values()) if (GrandBattle.corpsOver(g, s, GrandBattle.seat(f)) > 0) { bad++; System.out.println(g.scenario.code + " seed " + seed + ": " + s + " " + f + " over the limit at turn start"); }
        }
        if (d != null && d.msg != null && "prompt.gbCorpsDiscard".equals(d.msg.key)) {
          limitAsks++;
          Game.Proc p = g.procs.peek();
          if (p instanceof GrandBattle.CorpsLimitProc) {
            GrandBattle.CorpsLimitProc c = (GrandBattle.CorpsLimitProc) p;
            Integer o = g.marks.get("GIFT:" + c.side + ":" + c.seat);
            List<Card> h = GrandBattle.hand(g, c.side, c.seat);
            if (o != null && Collections.frequency(h, Card.values()[o]) == 1 && h.size() > 1) {
              giftAsks++;
              if (d.cards.contains(Card.values()[o])) { bad++; System.out.println(g.scenario.code + " seed " + seed + ": the CIC's gift offered for discard"); }
              Game t = g.quickCopy();
              try { t.apply(new Action(Action.Type.CHOOSE_CARD, Card.values()[o].name())); bad++; System.out.println(g.scenario.code + ": the gift was taken"); } catch (RuntimeException e) { /* refused, as it should be */ }
            }
          }
          if (old) for (Map.Entry<String, Integer> e : g.marks.entrySet()) if (e.getKey().startsWith("GIFT:")) { bad++; System.out.println("older game marked a gift"); }
        }
        Action act;
        try { act = RandomPlayer.choose(g, r); } catch (RuntimeException e) { bad++; System.out.println(g.scenario.code + " seed " + seed + " step " + i + ": " + e); break; }
        try { g.apply(act); } catch (RuntimeException e) { bad++; System.out.println(g.scenario.code + " seed " + seed + " step " + i + ": " + e + " for " + act.encode()); break; }
      }
      if (!old && !Game.replay(g.scenario, g.encodedHistory()).log().equals(g.log())) { bad++; System.out.println(g.scenario.code + ": replay differs, seed " + seed); }
    }
    System.out.println("Gift kept: games " + games + ", discards to the limit asked " + limitAsks + ", of them with the CIC's gift in hand " + giftAsks);
    if (giftAsks == 0) { bad++; System.out.println("no case of a gift over the limit was played"); }
    System.out.println("Gift kept: problems " + bad);
  }
}

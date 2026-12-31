package ccnue.engine;
import java.util.*;
import ccue.engine.Side;
/** Each unit's Victory Banner strength = its blocks at the start of the combat that eliminated it. */
public final class BannerStrengthCheck {
  public static void main(String[] a) {
    int checked = 0, bad = 0, multi = 0;
    for (String t : Scenario.builtIn()) { Scenario sc = Scenario.parse(t); if (!sc.code.matches("B00[1-9]|B01[0-9]")) continue;
      for (int seed = 1; seed <= 15; seed++) {
        Game g = new Game(sc, new Random(seed)); g.start(Collections.emptySet()); Random r = new Random(seed);
        Map<Integer, Integer> atStart = new HashMap<>(); int lastCombat = g.combatNo;
        for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER && g.decision() != null; i++) {
          Map<Integer, Integer> pre = new HashMap<>(); for (Piece p : g.pieces()) if (!p.gone) pre.put(p.id, p.blocks);
          RandomPlayer.step(g, r);
          if (g.combatNo != lastCombat) { lastCombat = g.combatNo; atStart = pre; }
          for (Side s : Side.values()) for (Game.BannerMark bm : g.bannerTrack(s)) if (bm.pieceId != 0 && bm.unit != null && !"LDR".equals(bm.unit) && !seen.contains(bm)) {
            seen.add(bm); Integer st = atStart.get(bm.pieceId); if (st == null) continue; checked++;
            if (bm.strength != Math.max(1, st)) { bad++; System.out.println("BAD " + sc.code + " " + seed + ": " + bm.strength + " vs " + st); } else if (st > 1) multi++; }
        }
      } }
    System.out.println("checked " + checked + ", wrong " + bad + ", shown above 1: " + multi); System.out.println(bad == 0 && checked > 0 ? "ALL OK" : "FAILED");
  }
  static Set<Game.BannerMark> seen = Collections.newSetFromMap(new IdentityHashMap<>());
}

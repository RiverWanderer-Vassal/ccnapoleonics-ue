// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;


import ccue.engine.Side;
import java.util.*;

/**
 * How the bot uses its units (bot thread, Mark 12 Nov 2026: "Light Infantry are great for move and fire"). Bot against
 * bot over the Base Game scenarios; for every unit ordered in a turn, whether it moved, fired (range 2+), meleed, or
 * did nothing, tallied for Light Infantry types (Light, Rifles, Grenzers, Young Guard) against Line Infantry.
 *
 *   java -cp <classes> ccnue.engine.UnitUse [games per scenario and side, default 2] [--bot heuristic|lookahead]
 */
public final class UnitUse {
  public static void main(String[] a) {
    int n = 2; String botName = "heuristic";
    for (int i = 0; i < a.length; i++) { if (a[i].equals("--bot")) botName = a[++i]; else n = Integer.parseInt(a[i]); }
    Map<String, int[]> tally = new TreeMap<>();   // kind -> {orderedTurns, movedFired, stoodFired, movedOnly, melee, nothing}
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text); if (!"Base Game".equals(sc.collection)) continue;
      for (int i = 0; i < 2 * n; i++) {
        Game g = new Game(Scenario.parse(text), new Random(500 + i)); g.start(new LinkedHashSet<>());
        HeuristicBot hb = new HeuristicBot(); LookaheadBot lb = botName.equals("lookahead") ? new LookaheadBot() : null;
        Random r = new Random(77 + i); int steps = 0, turn = -1;
        Set<Integer> ordered = new HashSet<>(), moved = new HashSet<>(), fired = new HashSet<>(), meleed = new HashSet<>();
        String[] card = { "" };
        while (g.phase() != Game.Phase.OVER && steps < 20000) {
          if (g.turn() != turn) { close(g, ordered, moved, fired, meleed, tally, card[0]); turn = g.turn(); card[0] = ""; }
          Action act = lb != null ? lb.choose(g, r) : hb.choose(g, r);
          try {
            int id = act.arg(0) != null && act.arg(0).matches("\\d+") ? Integer.parseInt(act.arg(0)) : -1;
            Piece p = id >= 0 ? g.piece(id) : null; Board.Hex from = p == null ? null : p.hex;
            g.apply(act); steps++;
            if (act.type == Action.Type.PLAY_CARD) card[0] = act.arg(0);
            if (p == null) continue;
            switch (act.type) {
              case ORDER: ordered.add(id); break;
              case MOVE: moved.add(id); break;
              case ATTACK: { Board.Hex t = Board.parse(act.arg(1)); if (from != null && t != null && Board.distance(from, t) >= 2) fired.add(id); else meleed.add(id); break; }
              default:
            }
          } catch (RuntimeException e) { steps++; }
        }
        close(g, ordered, moved, fired, meleed, tally, card[0]);
      }
    }
    System.out.println("UnitUse (" + botName + "): per ordered unit-turn");
    System.out.println("  idle at range 2, by card played: " + idleCards);
    for (Map.Entry<String, int[]> e : tally.entrySet()) {
      int[] t = e.getValue(); double d = Math.max(1, t[0]);
      if (e.getKey().endsWith("idle at")) { System.out.printf("  %-26s distance to the nearest enemy: 1=%d 2=%d 3=%d 4=%d 5+=%d%n", e.getKey(), t[1], t[2], t[3], t[4], t[5]); continue; }
      System.out.printf(Locale.ROOT, "  %-14s %5d ordered: moved+fired %4.0f%%, stood+fired %4.0f%%, moved only %4.0f%%, melee %4.0f%%, nothing %4.0f%%%n",
        e.getKey(), t[0], 100 * t[1] / d, 100 * t[2] / d, 100 * t[3] / d, 100 * t[4] / d, 100 * t[5] / d);
    }
  }
  static int nearestEnemy(Game g, Piece p) { int b = 99; for (Piece e : g.own(p.side.other())) if (!e.isLeader() && e.hex != null) b = Math.min(b, Board.distance(p.hex, e.hex)); return b; }
  static final Map<String, Integer> idleCards = new TreeMap<>();
  static void close(Game g, Set<Integer> ordered, Set<Integer> moved, Set<Integer> fired, Set<Integer> meleed, Map<String, int[]> tally, String card) {
    for (int id : ordered) {
      Piece p = g.piece(id); if (p == null || p.type == null) continue;
      String kind = p.type.is(Types.Trait.LIGHT_INF) ? "Light Infantry" : p.type.code.equals("LN") ? "Line Infantry" : null;
      if (kind == null) continue;
      int[] t = tally.computeIfAbsent(kind, k -> new int[6]); t[0]++;
      boolean m = moved.contains(id), f = fired.contains(id), me = meleed.contains(id);
      if (me) t[4]++; else if (m && f) t[1]++; else if (f) t[2]++; else if (m) t[3]++; else {
        t[5]++;
        int d = p.hex == null ? 9 : nearestEnemy(g, p);
        tally.computeIfAbsent(kind + " idle at", k -> new int[6])[Math.min(5, d)]++;
        if (d == 2) idleCards.merge(card, 1, Integer::sum);
      }
    }
    ordered.clear(); moved.clear(); fired.clear(); meleed.clear();
  }
}

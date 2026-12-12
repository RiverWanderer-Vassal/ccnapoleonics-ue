// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.Hex;
import ccnue.engine.Types.Arm;
import java.util.*;

/**
 * Loss autopsy (bot thread, Mark 13 Nov 2026: "are you looking at the reasons for failure?"). Bot against bot over the
 * Base Game scenarios. For every game it records, for the winner and the loser separately:
 *  - how each banner given away was lost (a unit left weak and exposed, lone infantry in cavalry reach, a unit that
 *    advanced and was not ordered again, an attacker lost in its own melee, objectives, other);
 *  - melee exchanges, split by whether the target was softened first (already short of blocks or hit this turn) and
 *    whether cavalry was involved (target in square or next to own cavalry): blocks taken for blocks lost;
 *  - artillery fire at artillery: cheap (1-2 dice at a supported battery of 2+ blocks) or strong (3+ dice).
 * A mistake the loser makes much more often than the winner, or that gives away many banners, is the next thing to fix.
 *
 *   java -cp <classes> ccnue.engine.Autopsy [games per scenario and side, default 2] [--bot heuristic|lookahead]
 */
public final class Autopsy {
  static final String[] CAUSE = { "weak+exposed", "lone inf in cav reach", "advanced, not ordered again", "lost attacking", "leader", "in range 2, <2 supports", "in range 2, supported", "out: enemy artillery 2+ dice", "out: enemy cavalry reach", "out: enemy inf move+fire", "out of all reach", "in own turn (other)" };
  /** Cavalry melee detail, both sides together: key -> {attacks, target blocks lost, cavalry blocks lost, targets eliminated, cavalry blocks lost by the end of the opponent's next turn}. */
  static final Map<String, double[]> CAV = new TreeMap<>();
  static final List<Object[]> FOLLOW = new ArrayList<>();   // {key, attackerId, blocksAfter, turnSettled}
  static final Map<Integer, Integer> ATTACKS_ON = new HashMap<>();

  static final class Tally {
    int games; double[] bannersBy = new double[CAUSE.length]; double[] blocksBy = new double[CAUSE.length]; int objBanners;
    int weakExposed, lone, stranded;            // occurrences at end of own turn
    int[] melee = new int[8];                   // [kind*2]: blocks taken, [kind*2+1]: blocks lost; kind 0 unsoftened inf-only, 1 softened inf-only, 2 unsoftened with cav, 3 softened with cav
    int[] meleeN = new int[4];
    int artCheap, artStrong; int[] artHits = new int[2];
  }

  public static void main(String[] a) {
    int n = 2; String botName = "heuristic";
    for (int i = 0; i < a.length; i++) { if (a[i].equals("--bot")) botName = a[++i]; else n = Integer.parseInt(a[i]); }
    Tally win = new Tally(), lose = new Tally(); int stuck = 0;
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text); if (!"Base Game".equals(sc.collection)) continue;
      for (int i = 0; i < 2 * n; i++) {
        Game g = new Game(Scenario.parse(text), new Random(900 + i)); g.start(new LinkedHashSet<>());
        HeuristicBot hb = new HeuristicBot(); LookaheadBot lb = botName.equals("lookahead") ? new LookaheadBot() : null;
        Random r = new Random(31 + i);
        EnumMap<Side, Tally> t = new EnumMap<>(Side.class); t.put(Side.TOP, new Tally()); t.put(Side.BOTTOM, new Tally());
        Map<Integer, Integer> flag = new HashMap<>();        // piece id -> cause index flagged at the end of its side's last turn
        Set<Integer> movedNear = new HashSet<>(), hitThisTurn = new HashSet<>(), attackers = new HashSet<>();
        Map<Integer, Integer> blocks = new HashMap<>(); for (Piece p : g.pieces()) blocks.put(p.id, p.blocks);
        Set<Integer> goneSeen = new HashSet<>(); for (Piece p : g.pieces()) if (p.gone) goneSeen.add(p.id);
        int turn = g.turn(), steps = 0; Side mover = g.active();
        int[] pend = null; int pendTurn = -1; pendKey = null; ATTACKS_ON.clear(); FOLLOW.clear();                                   // pending melee: {kind, attackerId, targetId, aBlocks, tBlocks}
        while (g.phase() != Game.Phase.OVER && steps < 20000) {
          if (g.turn() != turn) {                           // the side that just moved ends its turn
            endTurn(g, mover, t.get(mover), flag, movedNear);
            hitThisTurn.clear(); attackers.clear(); ATTACKS_ON.clear(); followUp(g); turn = g.turn(); mover = g.active();
            for (Piece p : g.pieces()) if (p.side == mover && flag.getOrDefault(p.id, -1) == 2 && !p.ordered) { } // checked at its end of turn
          }
          Action act = lb != null ? lb.choose(g, r) : hb.choose(g, r);
          if (pend != null && (act.type == Action.Type.ATTACK || act.type == Action.Type.COMBAT_DONE || act.type == Action.Type.PLAY_CARD || g.turn() != pendTurn)) { settle(g, t, pend); pend = null; }
          Piece att = null, tgt = null; boolean meleeAct = false;
          if (act.type == Action.Type.ATTACK || act.type == Action.Type.BONUS_ATTACK) {
            try { att = g.piece(Integer.parseInt(act.arg(0))); Hex th = Board.parse(act.arg(1)); tgt = th == null ? null : g.unitAt(th); } catch (RuntimeException e) { att = null; }
            if (att != null && tgt != null && att.hex != null) {
              meleeAct = Board.distance(att.hex, tgt.hex) == 1;
              Tally ta = t.get(att.side);
              if (meleeAct) {
                boolean soft = tgt.blocks < tgt.full() || hitThisTurn.contains(tgt.id);
                boolean cav = att.arm() == Arm.CAVALRY || tgt.squareSlot > 0 || g.adjacentEnemyCavalry(tgt.hex, tgt.side);
                if (att.arm() == Arm.CAVALRY && tgt.arm() != Arm.INFANTRY) cav = false;
                int kind = (cav ? 2 : 0) + (soft ? 1 : 0);
                pend = new int[] { kind, att.id, tgt.id, att.blocks, tgt.blocks }; pendTurn = g.turn(); attackers.add(att.id);
                int before = ATTACKS_ON.merge(tgt.id, 1, Integer::sum) - 1;
                if (att.arm() == Arm.CAVALRY) pendKey = "cav vs " + (tgt.squareSlot > 0 ? "square" : tgt.arm().name().toLowerCase()) + (supports(g, tgt) >= 2 ? ", supported" : ", unsupported")
                    + (act.type == Action.Type.BONUS_ATTACK ? ", bonus" : before > 0 ? ", 2nd+ attack on it" : ", 1st attack on it");
                else pendKey = null;
              } else if (att.arm() == Arm.ARTILLERY && tgt.arm() == Arm.ARTILLERY) {
                int d = HeuristicBot.dice(g, att, att.hex, tgt.hex, false);
                boolean cheap = d <= 2 && tgt.blocks > 1 && supports(g, tgt) >= 2;
                if (cheap) ta.artCheap++; else if (d >= 3) ta.artStrong++;
                pend = new int[] { cheap ? -1 : d >= 3 ? -2 : -3, att.id, tgt.id, att.blocks, tgt.blocks }; pendTurn = g.turn();
              }
            }
          }
          if (act.type == Action.Type.MOVE) { try { Piece p = g.piece(Integer.parseInt(act.arg(0))); movedNear.add(p.id); } catch (RuntimeException e) { } }
          try { g.apply(act); } catch (RuntimeException e) { stuck++; break; }
          steps++;
          for (Piece p : g.pieces()) {
            Integer b = blocks.get(p.id); int now = p.gone ? 0 : p.blocks;
            if (b != null && now < b) { hitThisTurn.add(p.id); if (!p.isLeader()) t.get(p.side).blocksBy[p.side == mover ? (attackers.contains(p.id) ? 3 : 11) : flag.getOrDefault(p.id, 10)] += b - now; }
            blocks.put(p.id, now);
            if (p.gone && !goneSeen.contains(p.id)) {
              goneSeen.add(p.id);
              if (p.exited || p.noBanner) continue;
              int cause = p.isLeader() ? 4 : p.side == mover ? (attackers.contains(p.id) ? 3 : 11) : flag.getOrDefault(p.id, 10);
              t.get(p.side).bannersBy[cause]++;
            }
          }
        }
        if (g.phase() != Game.Phase.OVER || g.winner() == null) continue;
        Side w = g.winner();
        for (Side s : Side.values()) {
          Tally gt = t.get(s), into = s == w ? win : lose;
          int unitBanners = 0; for (double x : gt.bannersBy) unitBanners += (int) x;
          gt.objBanners = Math.max(0, g.banners(s.other()) - unitBanners);
          add(into, gt);
        }
      }
    }
    System.out.println("Autopsy (" + botName + " self-play, Base Game, " + win.games + " finished games, " + stuck + " stuck)");
    System.out.printf("%-34s %17s %17s%n", "per game: banners (blocks) lost", "winner", "loser");
    for (int c = 0; c < CAUSE.length; c++) System.out.printf("  %-32s %8.2f (%5.1f) %8.2f (%5.1f)%n", CAUSE[c], win.bannersBy[c] / win.games, win.blocksBy[c] / win.games, lose.bannersBy[c] / lose.games, lose.blocksBy[c] / lose.games);
    System.out.printf("  %-32s %8.2f %8.2f%n", "objectives (to the other side)", (double) win.objBanners / win.games, (double) lose.objBanners / lose.games);
    System.out.printf("%-34s %8s %8s%n", "end-of-turn exposure, per game", "", "");
    System.out.printf("  %-32s %8.2f %8.2f%n", "weak unit within range 2", (double) win.weakExposed / win.games, (double) lose.weakExposed / lose.games);
    System.out.printf("  %-32s %8.2f %8.2f%n", "lone infantry in cavalry reach", (double) win.lone / win.games, (double) lose.lone / lose.games);
    System.out.printf("  %-32s %8.2f %8.2f%n", "advanced into range, not ordered", (double) win.stranded / win.games, (double) lose.stranded / lose.games);
    String[] mk = { "melee, unsoftened, infantry only", "melee, softened, infantry only", "melee, unsoftened, with cavalry", "melee, softened, with cavalry" };
    System.out.println("melee exchanges: per game (blocks taken : blocks lost)");
    for (int k = 0; k < 4; k++) System.out.printf("  %-32s %6.2f (%4.2f:%4.2f) %6.2f (%4.2f:%4.2f)%n", mk[k],
        (double) win.meleeN[k] / win.games, ratio(win.melee[k * 2], win.meleeN[k]), ratio(win.melee[k * 2 + 1], win.meleeN[k]),
        (double) lose.meleeN[k] / lose.games, ratio(lose.melee[k * 2], lose.meleeN[k]), ratio(lose.melee[k * 2 + 1], lose.meleeN[k]));
    System.out.printf("artillery at artillery, per game: cheap %.2f (%.2f hits each) / strong %.2f (%.2f) | loser cheap %.2f (%.2f) / strong %.2f (%.2f)%n",
        (double) win.artCheap / win.games, ratio(win.artHits[0], win.artCheap), (double) win.artStrong / win.games, ratio(win.artHits[1], win.artStrong),
        (double) lose.artCheap / lose.games, ratio(lose.artHits[0], lose.artCheap), (double) lose.artStrong / lose.games, ratio(lose.artHits[1], lose.artStrong));
    printCav();
  }

  static void settle(Game g, EnumMap<Side, Tally> t, int[] pend) {
    Piece pa = g.piece(pend[1]), pt = g.piece(pend[2]);
    int lostA = Math.max(0, pend[3] - (pa.gone ? 0 : pa.blocks)), lostT = Math.max(0, pend[4] - (pt.gone ? 0 : pt.blocks));
    Tally ta = t.get(pa.side);
    if (pend[0] >= 0) { ta.melee[pend[0] * 2] += lostT; ta.melee[pend[0] * 2 + 1] += lostA; ta.meleeN[pend[0]]++; }
    if (pend[0] >= 0 && pendKey != null && pa.arm() == Arm.CAVALRY) {
      double[] v = CAV.computeIfAbsent(pendKey, k -> new double[5]); v[0]++; v[1] += lostT; v[2] += lostA; if (pt.gone) v[3]++;
      FOLLOW.add(new Object[] { pendKey, pa.id, pa.gone ? 0 : pa.blocks, g.turn() });
    }
    else if (pend[0] == -1) ta.artHits[0] += lostT; else if (pend[0] == -2) ta.artHits[1] += lostT;
  }

  static String pendKey;

  /** Adds what each cavalry attacker lost in the opponent's following turn, once that turn is over. */
  static void followUp(Game g) {
    for (Iterator<Object[]> it = FOLLOW.iterator(); it.hasNext(); ) {
      Object[] f = it.next(); if (g.turn() < (int) f[3] + 2) continue;
      Piece p = g.piece((int) f[1]); CAV.get((String) f[0])[4] += Math.max(0, (int) f[2] - (p.gone ? 0 : p.blocks)); it.remove();
    }
  }

  static double ratio(int a, int b) { return b == 0 ? 0 : (double) a / b; }

  static void add(Tally into, Tally g) {
    into.games++; for (int c = 0; c < CAUSE.length; c++) { into.bannersBy[c] += g.bannersBy[c]; into.blocksBy[c] += g.blocksBy[c]; } into.objBanners += g.objBanners;
    into.weakExposed += g.weakExposed; into.lone += g.lone; into.stranded += g.stranded;
    for (int k = 0; k < 8; k++) into.melee[k] += g.melee[k]; for (int k = 0; k < 4; k++) into.meleeN[k] += g.meleeN[k];
    into.artCheap += g.artCheap; into.artStrong += g.artStrong; into.artHits[0] += g.artHits[0]; into.artHits[1] += g.artHits[1];
  }

  static void printCav() {
    System.out.println("cavalry melee (both sides): attacks | per attack: target blocks, cavalry blocks lost, target eliminated, cavalry lost in opponent's next turn");
    for (Map.Entry<String, double[]> e : CAV.entrySet()) { double[] v = e.getValue(); if (v[0] < 5) continue;
      System.out.printf("  %-52s %5d | %4.2f %4.2f %4.2f %4.2f%n", e.getKey(), (int) v[0], v[1] / v[0], v[2] / v[0], v[3] / v[0], v[4] / v[0]); }
  }

  static int supports(Game g, Piece u) { int n = 0; for (Hex x : g.board.neighbours(u.hex)) { Piece o = g.unitAt(x); if (o != null && o.side == u.side) n++; } return n; }

  /** Flags the side's units as it hands over: weak and in range, lone infantry in cavalry reach, advanced and left. */
  static void endTurn(Game g, Side s, Tally t, Map<Integer, Integer> flag, Set<Integer> movedNear) {
    for (Piece p : g.pieces()) {
      if (p.side != s || p.gone || p.isLeader() || p.hex == null) continue;
      int dEnemy = 99, dCav = 99;
      for (Piece e : g.pieces()) if (e.side != s && !e.gone && !e.isLeader() && e.hex != null) {
        int d = Board.distance(p.hex, e.hex); dEnemy = Math.min(dEnemy, d); if (e.arm() == Arm.CAVALRY) dCav = Math.min(dCav, d);
      }
      int cause = -1;
      if (p.blocks <= 1 || (p.blocks <= 2 && p.full() >= 4)) { if (dEnemy <= 2) { t.weakExposed++; cause = 0; } }
      if (cause < 0 && p.arm() == Arm.INFANTRY && p.squareSlot == 0 && supports(g, p) == 0 && dCav <= 3) { t.lone++; cause = 1; }
      if (cause < 0 && movedNear.contains(p.id) && dEnemy <= 2) { t.stranded++; cause = 2; }
      if (cause < 0 && dEnemy <= 2) cause = supports(g, p) < 2 ? 5 : 6;
      if (cause < 0) {
        int art = 0; boolean cav = false, inf = false;
        for (Piece e : g.pieces()) if (e.side != s && !e.gone && !e.isLeader() && e.hex != null) {
          int d = Board.distance(p.hex, e.hex);
          if (e.arm() == Arm.ARTILLERY && d <= 6) art = Math.max(art, HeuristicBot.dice(g, e, e.hex, p.hex, false));
          if (e.arm() == Arm.CAVALRY && d <= e.type.moveBattle + 1) cav = true;
          if (e.arm() == Arm.INFANTRY && d <= e.type.moveBattle + Math.max(1, e.type.range)) inf = true;
        }
        cause = art >= 2 ? 7 : cav ? 8 : inf ? 9 : 10;
      }
      flag.put(p.id, cause);
    }
    movedNear.removeIf(id -> g.piece(id).side == s);
  }
}

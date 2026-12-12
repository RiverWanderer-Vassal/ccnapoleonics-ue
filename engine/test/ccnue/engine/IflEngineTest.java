// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Infantry Forward Leader enforced by the engine (option IFL_ENGINE; Mark, 11 Nov 2026: "playable on the unit (Inf +
 * ldr) currently selected to move, even if it has started moving. NOT playable otherwise" ... "surely, it will know how
 * far it has moved (shortest non-stop, legal route to original hex)?"). Games begun before it keep FIX_1111B's rule.
 * Run: java -cp &lt;classes&gt; ccnue.engine.IflEngineTest (ALL OK).
 */
public class IflEngineTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static final String[] SCENS = { "A301", "A302", "A303", "A305", "B001", "B003" };
  static Game game(String code, long seed, boolean old) {
    Game g = new Game(ScenarioAnswersTest.scen(code), new Random(seed)); g.start(new HashSet<>(Collections.singleton("DECK:GMT90")));
    if (old) g.options.remove(Game.IFL_ENGINE);
    return g;
  }
  static String opt(Piece p) { return "TAC:INFANTRY_FORWARD_LEADER:" + p.id; }
  static boolean ifl(Piece p) { return p.arm() == Arm.INFANTRY && !p.isLeader() && p.tac == null && !p.battled; }
  /** Random play to a MOVE decision with an unmoved ordered Line Infantry unit with a Leader that has a 1-hex move. */
  static Piece toMove(Game g, Random r) {
    for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER; i++) {
      Decision d = g.decision();
      if (d.kind == Decision.Kind.MOVE) for (int id : d.pieces) {
        Piece p = g.piece(id);
        if (!ifl(p) || p.moved > 0 || !"LN".equals(p.type.code) || Tactics.attachedLeader(g, p) == null || !Tactics.free(g, p)) continue;
        // a Line Infantry unit's usual 1 hex (+1 with IFL): not under Bayonet Charge (2 hexes, so 3 with IFL); and its Leader
        // not ordered on his own, so he goes with it (an ordered Leader may stay behind, and IFL is then rightly not offered)
        if (g.effective == Card.BAYONET_CHARGE || Tactics.attachedLeader(g, p).ordered) continue;
        for (Map.Entry<Hex, Integer> e : g.reachable(p).entrySet()) if (e.getValue() == 1 && g.board.terrain(e.getKey()) == Terrain.CLEAR) return p;
      }
      RandomPlayer.step(g, r);
    }
    return null;
  }
  static Hex oneHex(Game g, Piece p) { for (Map.Entry<Hex, Integer> e : g.reachable(p).entrySet()) if (e.getValue() == 1 && g.board.terrain(e.getKey()) == Terrain.CLEAR) return e.getKey(); return null; }

  /** IFL_HOLD: a 0.1.137 game (IFL_ENGINE without IFL_HOLD) where the last unit to move is an infantry unit with its
   *  Leader that IFL could still help goes straight on to combat, and replays so; a new game holds movement open there. */
  static void holdReplay() {
    int found = 0;
    for (int k = 0; k < 120 && found < 3; k++) {
      Scenario sc = ScenarioAnswersTest.scen(SCENS[k % SCENS.length]);
      Set<String> o = new HashSet<>(Collections.singleton("DECK:GMT90"));
      Action start = Game.startAction(o); start.args.remove(Game.IFL_HOLD);   // as 0.1.137 started it
      Game g = new Game(sc, new Random(6000 + k)); g.apply(start);
      check(g.option(Game.IFL_ENGINE) && !g.option(Game.IFL_HOLD), "a 0.1.137 game: IFL_ENGINE without IFL_HOLD");
      Random r = new Random(6000 + k);
      for (int i = 0; i < 6000 && g.phase() != Game.Phase.OVER; i++) {
        Action x = RandomPlayer.choose(g, r);
        boolean hadTac = g.active() != null && !g.tacHands.get(g.active()).isEmpty();   // as the move is made (the probe below runs later, after the turn may have drawn one)
        try { g.apply(x); } catch (IllegalArgumentException e) { continue; }
        if (x.type != Action.Type.MOVE || g.decision().kind == Decision.Kind.MOVE || !hadTac) continue;
        // movement has just ended by itself: would a new game have held it open here?
        g.options.add(Game.IFL_HOLD); boolean would = Tactics.iflHold(g); g.options.remove(Game.IFL_HOLD);
        if (!would) continue;
        found++;
        List<String> h = g.encodedHistory();
        Game old = Game.replay(sc, h, new Random(6000 + k));
        check(old.decision().kind == g.decision().kind && old.decision().kind != Decision.Kind.MOVE && !old.option(Game.IFL_HOLD), "0.1.137 game replays unchanged: on to " + old.decision().kind);
        Game played = old;
        check(played.historySize() == g.historySize(), "0.1.137 game: every action replays");
        Action withHold = Game.startAction(o); withHold.args.clear(); withHold.args.addAll(start.args); withHold.args.add(Game.IFL_HOLD);
        List<String> nh = new ArrayList<>(h); nh.set(0, withHold.encode());   // the same game with IFL_HOLD (only: later options change other things)
        Game now = Game.replay(sc, nh, new Random(6000 + k));
        check(now.option(Game.IFL_HOLD) && now.decision().kind == Decision.Kind.MOVE && now.decision().pieces.isEmpty(), "a game begun now holds movement open there (" + now.decision() + ")");
        break;
      }
    }
    check(found > 0, "IFL_HOLD situations found (" + found + ")");
  }

  public static void main(String[] a) {
    int cases = 0;
    for (int k = 0; k < 40 && cases < 4; k++) {
      Game g = game(SCENS[k % SCENS.length], 3000 + k, false); Random r = new Random(3000 + k);
      Piece p = toMove(g, r); if (p == null) continue;
      cases++;
      Side s = p.side; g.addTac(s, Tactician.INFANTRY_FORWARD_LEADER, null); g.addTac(s, Tactician.INFANTRY_FORWARD_LEADER, null);
      // 1. before the move
      check(g.tacDuringMove(s).contains(opt(p)), "IFL before the move: offered");
      // 2. after a 1-hex move, nothing else since: offered; then one hex more and it may battle
      Hex h1 = oneHex(g, p); Hex start = p.hex;
      g.apply(new Action(Action.Type.MOVE, String.valueOf(p.id), h1.toString()));
      while (g.decision().kind == Decision.Kind.RESPOND && g.decision().options.contains("GARRISON")) g.apply(new Action(Action.Type.RESPOND, "NONE"));
      check(p.moved == 1 && g.iflDistance(p) == 1, "after a 1-hex move: 1 hex from its start (" + g.iflDistance(p) + ")");
      check(g.tacDuringMove(s).contains(opt(p)), "IFL after a 1-hex move, nothing else moved: offered");
      g.apply(new Action(Action.Type.RESPOND, opt(p)));
      check(p.tac == Tactician.INFANTRY_FORWARD_LEADER && g.decision().kind == Decision.Kind.MOVE && g.decision().pieces.contains(p.id), "IFL played after the move: the unit may go on moving");
      Map<Hex, Integer> on = g.reachable(p);
      boolean within = true; for (Map.Entry<Hex, Integer> e : on.entrySet()) if (e.getValue() > 2) within = false;
      check(within && !on.isEmpty(), "IFL: onward hexes no further than 2 from its start by the shortest route (" + on + ")");
      Hex h2 = null; for (Map.Entry<Hex, Integer> e : on.entrySet()) if (e.getValue() == 2 && g.board.terrain(e.getKey()) == Terrain.CLEAR && !e.getKey().equals(start)) h2 = e.getKey();
      if (h2 != null) {
        g.apply(new Action(Action.Type.MOVE, String.valueOf(p.id), h2.toString()));
        check(p.moved == 2 && p.hex.equals(h2) && g.battleAllowedAfterMove(p) && !p.noBattle, "IFL: one hex more (2 in all) and it may still battle");
        check(g.reachable(p).isEmpty(), "IFL: no further than its allowance");
      }
    }
    check(cases > 0, "IFL: cases found (" + cases + ")");
    // 3. another unit moved since: refused; 4. after a battle: refused
    int other = 0, battled = 0;
    for (int k = 0; k < 40 && (other < 2 || battled < 2); k++) {
      Game g = game(SCENS[k % SCENS.length], 3500 + k, false); Random r = new Random(3500 + k);
      Piece p = toMove(g, r); if (p == null) continue;
      Side s = p.side; g.addTac(s, Tactician.INFANTRY_FORWARD_LEADER, null);
      g.apply(new Action(Action.Type.MOVE, String.valueOf(p.id), oneHex(g, p).toString()));
      while (g.decision().kind == Decision.Kind.RESPOND && g.decision().options.contains("GARRISON")) g.apply(new Action(Action.Type.RESPOND, "NONE"));
      Decision d = g.decision(); Piece q = null;
      if (d.kind == Decision.Kind.MOVE) for (int id : d.pieces) { Piece x = g.piece(id); if (x != p && !g.reachable(x).isEmpty() && (g.riderOf(p) == null || x != g.riderOf(p))) q = x; }
      if (q != null) {
        Hex qh = g.reachable(q).keySet().iterator().next();
        g.apply(new Action(Action.Type.MOVE, String.valueOf(q.id), qh.toString()));
        while (g.decision().kind == Decision.Kind.RESPOND && g.decision().options.contains("GARRISON")) g.apply(new Action(Action.Type.RESPOND, "NONE"));
        if (g.decision().kind == Decision.Kind.MOVE) {
          other++;
          check(!g.tacDuringMove(s).contains(opt(p)), "IFL after another unit has moved since: refused");
          boolean refused = false; try { g.apply(new Action(Action.Type.RESPOND, opt(p))); } catch (IllegalArgumentException e) { refused = true; }
          check(refused, "IFL after another unit has moved since: the engine refuses it");
        }
      }
      // a battle: the moved unit cannot have it any more
      for (int i = 0; i < 200 && g.decision().kind == Decision.Kind.MOVE; i++) g.apply(new Action(Action.Type.MOVES_DONE));
      d = g.decision();
      if (d.kind == Decision.Kind.COMBAT && !d.pieces.isEmpty()) {
        Piece b = g.piece(d.pieces.get(0)); List<Hex> t = Combat.targets(g, b);
        if (!t.isEmpty()) {
          g.apply(new Action(Action.Type.ATTACK, String.valueOf(b.id), t.get(0).toString()));
          battled++;
          check(g.iflMover == -1, "a battle declared: no unit is moving any more");
          check(!g.tacDuringMove(s).contains(opt(p)), "IFL after a battle: refused");
        }
      }
    }
    check(other > 0 && battled > 0, "IFL refusals exercised (" + other + " after another move, " + battled + " after a battle)");
    // 5. the distance is the shortest non-stop legal route from the start, not the hexes as the crow flies
    int around = 0, checked = 0;
    for (int k = 0; k < 30 && around < 2; k++) {
      Game g = game(SCENS[k % SCENS.length], 4000 + k, false); Random r = new Random(4000 + k);
      for (int i = 0; i < 6000 && g.phase() != Game.Phase.OVER && around < 2; i++) {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.MOVE) for (Piece p : g.own(d.side)) {
          if (p.isLeader() || p.moved <= 0 || p.turnFrom == null) continue;
          // only while nothing else has moved: the route is measured on the battlefield as it stands, and a unit moved since
          // may stand on the way it came (IFL is refused then anyway: "after another move")
          int movers = 0; for (Piece q : g.own(d.side)) if (!q.isLeader() && q.moved > 0) movers++;
          if (movers > 1) continue;
          int route = g.iflDistance(p), crow = Board.distance(p.turnFrom, p.hex);
          checked++;
          if (route < crow || route > p.moved) check(false, "route distance between the crow-flies distance and the move made (" + crow + " <= " + route + " <= " + p.moved + ")");
          if (route > crow) around++;
        }
        RandomPlayer.step(g, r);
      }
    }
    check(checked > 0, "route distances checked (" + checked + "; " + around + " longer than the hex distance, around terrain or units)");
    // a constructed case: the straight way blocked, the route goes round
    Game g = game("A301", 77, false);
    Piece p = null; for (Piece x : g.pieces) if (!x.isLeader() && x.arm() == Arm.INFANTRY && x.hex != null) { p = x; break; }
    Hex from = p.hex; Hex mid = null, far = null;
    for (Hex n : g.board.neighbours(from)) for (Hex n2 : g.board.neighbours(n)) if (Board.distance(from, n2) == 2 && g.unitAt(n2) == null && g.leaderAt(n2) == null && !g.impassable(n2, p)) { mid = n; far = n2; }
    if (far != null) {
      // block every hex between from and far: the way round is longer
      List<Piece> blockers = new ArrayList<>(); Piece blk = null;
      for (Hex n : g.board.neighbours(from)) if (g.board.neighbours(far).contains(n) && g.unitAt(n) == null) {
        for (Piece x : g.pieces) if (x != p && !x.isLeader() && x.side != p.side && x.hex != null && !blockers.contains(x)) { blk = x; break; }
        if (blk != null) { blockers.add(blk); blk.hex = n; }
      }
      p.turnFrom = from; p.hex = far; p.moved = 2;
      int d = g.iflDistance(p);
      check(d > 2, "the straight way blocked by enemy units: the route round is longer than 2 (" + d + ")");
    }
    // 6. games begun before IFL_ENGINE: FIX_1111B's rule (not offered once the unit has moved)
    int oldCases = 0;
    for (int k = 0; k < 20 && oldCases < 2; k++) {
      Game o = game(SCENS[k % SCENS.length], 4500 + k, true); Random r = new Random(4500 + k);
      Piece q = toMove(o, r); if (q == null) continue;
      oldCases++;
      o.addTac(q.side, Tactician.INFANTRY_FORWARD_LEADER, null);
      check(o.tacDuringMove(q.side).contains(opt(q)), "old game: offered before the move");
      o.apply(new Action(Action.Type.MOVE, String.valueOf(q.id), oneHex(o, q).toString()));
      while (o.decision().kind == Decision.Kind.RESPOND && o.decision().options.contains("GARRISON")) o.apply(new Action(Action.Type.RESPOND, "NONE"));
      check(!o.tacDuringMove(q.side).contains(opt(q)), "old game: not offered once the unit has moved (FIX_1111B)");
    }
    check(oldCases > 0, "old games exercised");
    holdReplay();
    System.out.println(fail == 0 ? "IflEngineTest ALL OK (" + pass + ")" : "IflEngineTest FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }
}

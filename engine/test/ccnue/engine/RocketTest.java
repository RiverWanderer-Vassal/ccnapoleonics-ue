// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;
import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;

/**
 * The British Rocket Battery (Army Reference Card page 2; Mark, 10 Nov 2026), new games: ranged fire needs no line of
 * sight, may not target a lone Leader, is not reduced by terrain, needs two matching unit symbols per hit, its flags may
 * not be ignored, and two sabres hit the Rocket Battery itself; it joins no Combined Arms and no Grand Battery, and Cavalry
 * Charge does not order it (#173). Melee is ordinary (as Horse Artillery). Games without the ROCKETS option fire as before.
 */
public class RocketTest {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static Scenario scen() { for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals("M504")) return s; } throw new IllegalStateException(); }
  static Game game(long seed, boolean rockets) {
    Game g = new Game(scen(), new Random(seed));
    if (rockets) g.start(); else { Game.legacyStart = true; try { g.start(); } finally { Game.legacyStart = false; } }
    return g;
  }
  static Piece rb(Game g) { for (Piece p : g.pieces) if (!p.gone && p.type != null && p.type.code.equals("RB")) return p; throw new IllegalStateException("no RB"); }
  public static void main(String[] a) {
    check(game(1, true).option(Combat.ROCKETS), "new games have ROCKETS");
    check(!game(1, false).option(Combat.ROCKETS), "legacy games do not");
    // dice: terrain does not reduce rocket fire; melee is ordinary
    int terrainCases = 0;
    for (boolean on : new boolean[] { true, false }) {
      Game g = game(1, on); Piece r = rb(g);
      Piece e = null; for (Piece x : g.pieces) if (!x.gone && !x.isLeader() && x.side != r.side && x.hex != null) { e = x; break; }
      Hex was = e.hex;
      for (Hex h : g.board.allHexes()) {
        int d = Board.distance(r.hex, h); if (d < 2 || d > 5 || g.unitAt(h) != null || g.leaderAt(h) != null) continue;
        e.hex = h;
        int red = Combat.terrainReduction(g, r, r.hex, h, false);
        if (red == 0) continue;
        int n = Combat.dice(g, r, r.hex, h, false, true, null);
        check(on ? n == 2 : n == Math.max(0, 2 - red), (on ? "rockets ignore terrain" : "legacy reduces") + " vs " + h + " " + g.board.terrain(h) + ": " + n);
        terrainCases++;
      }
      e.hex = was;
    }
    // no Grand Battery: neither leads nor joins (Mark, 10 Nov 2026)
    {
      Game g = game(3, true); g.options.add("GRAND_BATTERY"); Piece r = rb(g);
      Piece t = null; for (Piece e : g.pieces) if (!e.gone && !e.isLeader() && e.side != r.side && e.hex != null) { t = e; break; }
      check(Combat.grandBatteryCandidates(g, r, t.hex).isEmpty(), "Rocket Battery leads no Grand Battery");
      for (Piece o : g.own(r.side)) if (o.arm() == Arm.ARTILLERY && o != r) check(!Combat.grandBatteryCandidates(g, o, t.hex).contains(r.id), "Rocket Battery joins no Grand Battery");
    }
    // no Combined Arms (the British card), new games only; not ordered by Cavalry Charge (Mark, 10 Nov 2026: it is not
    // Horse Artillery for that card, only in melee)
    int caCases = 0;
    for (boolean on : new boolean[] { true, false }) {
      Game g = game(4, on); Piece r = rb(g);
      check(!Orders.tacticType(Card.CAVALRY_CHARGE, r), "Cavalry Charge does not order the Rocket Battery (" + on + ")");
      Piece inf = null; for (Piece p : g.own(r.side)) if (p.arm() == Arm.INFANTRY && p.hex != null) { inf = p; break; }
      Piece e = null; for (Piece x : g.pieces) if (!x.gone && !x.isLeader() && x.side != r.side && x.hex != null) { e = x; break; }
      outer:
      for (Hex h1 : g.board.neighbours(e.hex)) {
        if (g.unitAt(h1) != null || g.leaderAt(h1) != null || g.board.terrain(h1) != Terrain.CLEAR) continue;
        for (Hex h2 : g.board.allHexes()) {
          if (h2.equals(h1) || Board.distance(h2, e.hex) != 2 || g.unitAt(h2) != null || g.leaderAt(h2) != null || g.board.terrain(h2) != Terrain.CLEAR) continue;
          Hex wi = inf.hex, wr = r.hex; inf.hex = h1; r.hex = h2;
          boolean adjEnemy = g.adjacentToEnemyUnit(h2, r.side);
          if (adjEnemy || !Combat.los(g, h2, e.hex, true)) { inf.hex = wi; r.hex = wr; continue; }
          inf.ordered = r.ordered = true;
          boolean in = Combat.combinedArmsCandidates(g, inf, e.hex).contains(r.id);
          check(on ? !in : in, (on ? "no Combined Arms for the Rocket Battery" : "legacy: the Rocket Battery may join") + " at " + h2);
          caCases++;
          inf.hex = wi; r.hex = wr; inf.ordered = r.ordered = false;
          break outer;
        }
      }
    }
    check(caCases == 2, "Combined Arms cases " + caCases);
    // targets: line of sight not needed, no lone Leader
    {
      Game g = game(2, true); Piece r = rb(g); r.ordered = true;
      Piece enemyUnit = null, enemyLeader = null;
      for (Piece e : g.pieces) if (!e.gone && e.side != r.side && e.hex != null) { if (e.isLeader() && g.unitAt(e.hex) == null) enemyLeader = e; else if (!e.isLeader()) enemyUnit = e; }
      // move the Rocket Battery to range 3 of an enemy unit, away from other enemy units
      Hex spot = null;
      for (Hex h : g.board.allHexes()) {
        if (g.unitAt(h) != null || g.leaderAt(h) != null || g.board.terrain(h) != Terrain.CLEAR || g.adjacentToEnemyUnit(h, r.side)) continue;
        if (Board.distance(h, enemyUnit.hex) == 3) { spot = h; break; }
      }
      r.hex = spot;
      boolean los = Combat.los(g, spot, enemyUnit.hex, false);
      check(Combat.targets(g, r).contains(enemyUnit.hex), "targets " + enemyUnit.hex + " from " + spot + " (line of sight " + los + ")");
      if (enemyLeader != null && Board.distance(spot, enemyLeader.hex) <= 5 && Board.distance(spot, enemyLeader.hex) >= 2) check(!Combat.targets(g, r).contains(enemyLeader.hex), "no lone Leader target");
      // a lone Leader placed in range
      for (Hex h : g.board.allHexes()) { int d = Board.distance(spot, h); if (d >= 2 && d <= 5 && g.unitAt(h) == null && g.leaderAt(h) == null && !g.board.neighbours(h).contains(spot)) {
        Piece l = null; for (Piece e : g.pieces) if (!e.gone && e.side != r.side && e.isLeader()) { l = e; break; }
        if (l != null) { Hex was = l.hex; l.hex = h; check(!Combat.targets(g, r).contains(h), "lone Leader at " + h + " not a target"); l.hex = was; }
        break; } }
    }
    // the fire: hits in pairs, no ignoring flags, two sabres hit the battery
    int fired = 0, backfires = 0, pairs = 0;
    for (long seed = 1; seed <= 400; seed++) {
      Game g = game(seed, true); Piece r = rb(g);
      Piece t = null; for (Piece e : g.pieces) if (!e.gone && !e.isLeader() && e.side != r.side && e.hex != null) { t = e; break; }
      Hex spot = null;
      for (Hex h : g.board.allHexes()) if (g.unitAt(h) == null && g.leaderAt(h) == null && g.board.terrain(h) == Terrain.CLEAR && Board.distance(h, t.hex) == 3) { spot = h; break; }
      r.hex = spot; r.ordered = true;
      int before = t.blocks, rbBefore = r.blocks;
      g.procs.clear();
      new Combat.RangedProc(r.id, t.hex).run(g);
      Combat.Roll roll = g.rolls.get(g.rolls.size() - 1);
      int match = 0, sab = 0, flags = 0;
      for (Face f : roll.faces) { if (f == Face.SABRE) sab++; else if (f == Face.FLAG) flags++; else if ((f == Face.INFANTRY && t.arm() == Arm.INFANTRY) || (f == Face.CAVALRY && t.arm() == Arm.CAVALRY) || (f == Face.ARTILLERY && t.arm() == Arm.ARTILLERY)) match++; }
      fired++; if (match >= 2) pairs++;
      check(roll.faces.size() == 2, "two dice");
      check(before - Math.max(t.blocks, 0) == Math.min(before, match / 2) || t.gone, "hits in pairs: " + roll.faces + " " + before + "->" + t.blocks);
      boolean retreatNoIgnore = false, backfire = false;
      for (Game.Proc p : g.procs) { if (p instanceof Combat.RetreatProc && ((Combat.RetreatProc) p).noIgnore) retreatNoIgnore = true; if (p instanceof Combat.RocketBackfire) backfire = true; }
      if (!t.gone && flags > 0) check(retreatNoIgnore, "flags may not be ignored " + roll.faces);
      check(backfire == (sab >= 2), "backfire on two sabres " + roll.faces);
      if (backfire) {
        backfires++;
        Combat.RocketBackfire bf = null; for (Game.Proc p : g.procs) if (p instanceof Combat.RocketBackfire) bf = (Combat.RocketBackfire) p;
        bf.run(g);
        check(r.blocks == rbBefore - 1 || r.gone, "the battery loses a block");
      }
    }
    check(terrainCases > 0 && pairs > 0 && backfires > 0, "coverage: terrain " + terrainCases + ", pairs " + pairs + ", backfires " + backfires);
    System.out.println(fails == 0 ? "RocketTest ALL OK (" + checks + " checks; fired " + fired + ", pairs " + pairs + ", backfires " + backfires + ", terrain " + terrainCases + ")" : "RocketTest FAILURES: " + fails);
    if (fails > 0) System.exit(1);
  }
}

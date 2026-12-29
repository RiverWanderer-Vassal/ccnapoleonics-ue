// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.results;
import ccue.results.MatchScore;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.engine.Types.*;
import ccue.results.RollInfo;
import java.util.*;

/**
 * A CCN game's figures for the game-over score and the Match (Mark, 11 Nov 2026), from the engine's own records:
 * banners, objective banners (Time Pressure banners left out), Leaders and Guard infantry or cavalry lost (the Old
 * Guard twice), blocks lost, and the dice's luck (hits rolled against hits expected, as the results summary counts
 * them: {@link CcnResults#roll}). Side 0 is TOP, side 1 BOTTOM. Reads the game only.
 */
public final class GameFigures {
  private GameFigures() {}
  static final Side[] SIDES = { Side.TOP, Side.BOTTOM };

  public static MatchScore.Figures of(Game g) {
    MatchScore.Figures f = new MatchScore.Figures();
    Game start = startOf(g);
    for (int i = 0; i < 2; i++) {
      Side s = SIDES[i];
      f.banners[i] = g.banners(s);
      f.objective[i] = objectiveBanners(g, s);
      f.leaders[i] = leadersAndGuardLost(g, s);
      f.guard[i] = guardLost(g, s);
      f.blocksLost[i] = blocksLost(start, g, s);
    }
    double[][] luck = luck(g);
    for (int i = 0; i < 2; i++) { f.hits[i] = luck[i][0]; f.expected[i] = luck[i][1]; }
    f.winner = g.phase() == Game.Phase.OVER && g.winner() != null ? (g.winner() == Side.TOP ? 0 : 1) : -1;
    f.reason = g.phase() == Game.Phase.OVER ? (g.endReason() != null ? g.endReason() : "banners") : null;
    return f;
  }

  /** The game just after its START action (the forces as they began). */
  public static Game startOf(Game g) {
    List<String> h = g.encodedHistory();
    return h.isEmpty() ? g : Game.replay(g.scenario, h.subList(0, 1));
  }

  /** Objective banners: permanent ones gained for a location objective or a breakthrough (units leaving by the enemy baseline), and temporary ones held now (not Time Pressure). */
  public static int objectiveBanners(Game g, Side s) {
    int n = 0;
    List<Msg> l = g.bannerLog(s);
    // location objectives and breakthrough banners (units exiting by the enemy's baseline): Mark, 12 Nov 2026, Q136
    for (Msg w : l) if ("why.objective".equals(w.key) || "why.exited".equals(w.key) || "why.blocksExited".equals(w.key) || "why.commandExited".equals(w.key)) n++;
    return n + Math.max(0, g.banners(s) - l.size());
  }
  /** Leaders lost (to battle dice or a Leader casualty check), and Guard infantry or cavalry units lost (the Old Guard
   *  counts twice). Units and Leaders that left the battlefield are not lost. */
  public static int leadersAndGuardLost(Game g, Side s) {
    int n = 0;
    // a Leader counts only when lost to battle dice or a Leader casualty check (Mark, Czarnowo, 18 Nov 2026: "DO NOT COUNT
    // LEADERS LOST UNLESS THEY FALL DUE TO BATTLE DICE OR A LEADER CASUALTY CHECK"): one who retreated off the battlefield
    // (no Victory Banner) is not lost
    Set<Integer> off = new HashSet<>();
    for (Msg m : g.logMsgs()) if ("log.leaderOff".equals(m.key) && m.args.length > 0) { Object o = m.args[0]; if (o instanceof Msg.P) off.add(((Msg.P) o).id); else if (o instanceof At) off.add(((At) o).id); }
    for (Piece p : g.pieces()) {
      if (p.side != s || !p.gone || p.exited || p.exitEnemy) continue;
      if (p.isLeader()) { if (!off.contains(p.id)) n++; continue; }
      if (p.type == null || !p.type.traits.contains(Trait.GUARD) || p.type.arm == Arm.ARTILLERY) continue;
      n += "OG".equals(p.type.code) ? 2 : 1;
    }
    return n;
  }
  /** Guard infantry or cavalry units lost (the Old Guard counts twice): the Guard part of {@link #leadersAndGuardLost}. */
  public static int guardLost(Game g, Side s) {
    int n = 0;
    for (Piece p : g.pieces()) {
      if (p.side != s || !p.gone || p.exited || p.exitEnemy || p.isLeader()) continue;
      if (p.type == null || !p.type.traits.contains(Trait.GUARD) || p.type.arm == Arm.ARTILLERY) continue;
      n += "OG".equals(p.type.code) ? 2 : 1;
    }
    return n;
  }
  /** Whether the battle has any Guard infantry or cavalry (the figure that counts them is then "Leaders lost" alone: Mark,
   *  5 Dec 2026, Halle: "when there are no guard in the actual scenario don't both to mention them in the game summary!!"). */
  public static boolean hasGuard(Game g) {
    for (Piece p : g.pieces()) if (!p.isLeader() && p.type != null && p.type.traits.contains(Trait.GUARD) && p.type.arm != Arm.ARTILLERY) return true;
    return false;
  }
  /** Blocks lost: each unit's blocks at the start (or as it entered) less its blocks now (none once eliminated). */
  public static int blocksLost(Game start, Game g, Side s) {
    int lost = 0;
    for (Piece p : g.pieces()) {
      if (p.side != s || p.isLeader()) continue;
      int was;
      try { was = start.piece(p.id).blocks; } catch (IllegalArgumentException e) { was = p.startBlocks > 0 ? p.startBlocks : p.blocks; }
      int now = p.gone && !p.exited && !p.exitEnemy ? 0 : p.blocks;
      lost += Math.max(0, was - now);
    }
    return lost;
  }
  /** Per side {hits rolled, hits expected} over the rolls for hits (leader checks and rolls not for hits left out). */
  public static double[][] luck(Game g) {
    double[][] r = new double[2][2];
    CcnResults hooks = new CcnResults();
    List<String> die = hooks.die();
    for (int i = 0; i < g.rolls.size(); i++) {
      RollInfo x;
      try { x = hooks.roll(g, i); } catch (RuntimeException e) { continue; }
      if ("leader-check".equals(x.purpose) || x.hits < 0) continue;
      double exp = x.expectedHits(die);
      if (Double.isNaN(exp)) continue;
      int s = "TOP".equals(x.side) ? 0 : 1;
      r[s][0] += x.hits; r[s][1] += exp;
    }
    return r;
  }
}

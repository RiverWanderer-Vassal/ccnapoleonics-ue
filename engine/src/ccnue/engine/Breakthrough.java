// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Decision.Kind;
import ccue.engine.Msg;

/**
 * The Community Breakthrough maps' "on the move" orders (scenario key onthemove; MD18 Waterloo, MM07 Hohenlinden; Mark,
 * 22 Nov 2026: "enforce them"). After the Command card's own orders, an Attack card orders 1 more unit "on the move", a
 * Probe or Scout card 2, anywhere on the battlefield: they move as normal but may not battle this turn, and a unit in
 * square cannot use it to leave the square. Set-up option OTM_MARCH plays them as EPIC March Moves instead (not from
 * next to the enemy, not moving next to it). Game-only: core has no Command cards.
 */
final class Breakthrough {
  private Breakthrough() {}
  /** Set-up option: play "on the move" orders as March Moves. */
  static final String AS_MARCH = "OTM_MARCH";

  /** The units a card orders on the move: Attack 1, Probe and Scout 2. */
  static int count(Card c) {
    if (c == null) return 0;
    switch (c) {
      case ATTACK_LEFT: case ATTACK_CENTER: case ATTACK_RIGHT: return 1;
      case PROBE_LEFT: case PROBE_CENTER: case PROBE_RIGHT: case SCOUT_LEFT: case SCOUT_CENTER: case SCOUT_RIGHT: return 2;
      default: return 0;
    }
  }

  /** Called as the orders end: offers the card's "on the move" orders once a turn. True when it took over. */
  static boolean offer(Game g) {
    if (!g.scenario.onTheMove || g.otmDone || g.epicCards != null) return false;
    g.otmDone = true;
    int n = count(g.effective);
    if (n == 0) return false;
    g.otmOn = true; g.otmLeft = n;
    next(g);
    return true;
  }

  static boolean eligible(Game g, Piece p) {
    if (p.side != g.active || p.isLeader() || p.ordered || p.gone || p.hex == null || !g.onField(p) || Game.isGarrison(p) || FlankMarch.marchPiece(p)) return false;
    if (p.inSquare()) return false;   // cannot use it to come out of square
    if (g.option(AS_MARCH) && (g.adjacentToEnemy(p.hex, p.side) || g.tacUsedOn.contains(p.id))) return false;
    return true;
  }

  static void next(Game g) {
    Decision d = g.dec(Kind.SELECT_PIECE, g.active, g.option(AS_MARCH) ? "prompt.onTheMoveMarch" : "prompt.onTheMove", g.active, g.effective, g.otmLeft);
    if (g.otmLeft > 0) for (Piece p : g.own(g.active)) if (eligible(g, p)) d.pieces.add(p.id);
    d.canDecline = true;
    if (d.pieces.isEmpty()) { done(g); return; }
    g.decision = d;
  }

  static void accept(Game g, Action a) {
    if (a.type == Action.Type.DECLINE) { done(g); return; }
    if (a.type != Action.Type.SELECT_PIECE) throw g.err("err.notLegalNow");
    Piece p = g.piece(a.intArg(0));
    if (!eligible(g, p) || g.otmLeft <= 0) throw g.err("err.cannotOrder", Msg.p(p));
    boolean march = g.option(AS_MARCH);
    p.ordered = true; p.otm = true; p.march = march; p.orderCard = g.effective;
    Piece rider = g.leaderAt(p.hex);
    if (rider != null && rider.side == p.side && !rider.ordered) { rider.ordered = true; rider.otm = true; rider.march = march; }
    g.otmLeft--;
    g.log("log.onTheMove", g.active, Msg.p(p));
    next(g);
  }

  static void done(Game g) {
    g.otmOn = false; g.otmLeft = 0;
    g.beginMovement();
  }
}

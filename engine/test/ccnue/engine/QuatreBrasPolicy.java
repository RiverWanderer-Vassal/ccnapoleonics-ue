// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;

import ccnue.engine.Board.Hex;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * A greedy run-kit policy for balance runs of EPIC21 Quatre Bras with Inspired Tacticians v6 (test code; not in the
 * module). Tactics: play the card that orders the most units near the enemy (a British Scout scores its banner), order
 * the units closest to the enemy, close in, attack the target with the most dice per enemy block, battle back, retreat
 * away from the enemy. A Leader of Honor not with a suitable unit near the enemy (cavalry for Kellermann, infantry for
 * the others) is ordered on his own and rides to one, from his fixed scenario hex. Anything it has no rule for, or an
 * action the engine rejects, falls back to RandomPlayer.
 *
 * <p>Behaviour is set with system properties (java -D...), defaults in brackets:
 * <ul>
 * <li>it.pay2 [0.9], it.pay1 [0.4]: pay for an Inspired Action holding 2+ / exactly 1 Tactician card (a tucked card is always used);</li>
 * <li>it.sig [0.25]: a paid Signature Action that fits (hand of 3+; the free one is always taken when it fits);</li>
 * <li>it.coup [0.6]: a Coup de Main that fits; it.dog [0.5], it.dogMin [2]: Death or Glory near the enemy, holding at least dogMin cards;</li>
 * <li>it.recover [0.85]: Recover rather than draw; it.foy [COUP]: COUP or CARD when Foy's Hold the Line and the card are both available;</li>
 * <li>tac.play [0.5], tac.range [1]: an ordinary Tactician card on a unit within range of the enemy (reactions readily);</li>
 * <li>pol.leaders [1]: 0 leaves Leaders of Honor where the scenario puts them.</li>
 * </ul>
 * The "active" profile used for the 5 Nov 2026 results: -Dtac.play=1.0 -Dtac.range=2 -Dit.coup=1.0 -Dit.sig=0.6 -Dit.dog=0.8 -Dit.dogMin=1.
 * Counts of Foy's choice print at exit ("policy counts").
 */
public class QuatreBrasPolicy implements ccnue.results.Play.Policy {
  static double d(String k, double def) { String v = System.getProperty(k); return v == null ? def : Double.parseDouble(v); }
  static String s(String k, String def) { String v = System.getProperty(k); return v == null ? def : v; }
  // Inspired Tacticians behaviour
  final double pay2 = d("it.pay2", 0.9), pay1 = d("it.pay1", 0.4);           // pay for the Inspired Action with 2+ / 1 card
  final double sigPaid = d("it.sig", 0.25);                                  // paid Signature Action when it fits (hand >= 3)
  final double coupP = d("it.coup", 0.6);                                    // take a Coup de Main when it fits
  final double dogP = d("it.dog", 0.5); final int dogMin = (int) d("it.dogMin", 2);
  final double recoverP = d("it.recover", 0.85);
  final String foy = s("it.foy", "COUP");                                    // Foy's Hold the Line: COUP or CARD when both
  final double tacP = d("tac.play", 0.5);                                    // ordinary Tactician card when it fits
  public static final Map<String, Integer> COUNT = new TreeMap<>();
  static void count(String k) { synchronized (COUNT) { COUNT.merge(k, 1, Integer::sum); } }

  static { Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("policy counts: " + COUNT))); }
  Decision last; int lastHist = -1; int fails;
  final Set<Integer> noMove = new HashSet<>(); int moveTurn = -1;

  @Override public Action choose(Game g, Random r) {
    Decision dd = g.decision(); int h = g.encodedHistory().size();
    if (dd == last && h == lastHist) { if (++fails > 2) return RandomPlayer.choose(g, r); } else fails = 0;
    last = dd; lastHist = h;
    try { Action a = pick(g, dd, r); return a != null ? a : RandomPlayer.choose(g, r); }
    catch (RuntimeException e) { return RandomPlayer.choose(g, r); }
  }

  // ---------------------------------------------------------------- helpers
  static List<Piece> enemies(Game g, Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : g.own(s.other())) if (!p.isLeader()) l.add(p); return l; }
  static int distEnemy(Game g, Hex h, Side s) { int b = 99; for (Piece e : enemies(g, s)) b = Math.min(b, Board.distance(h, e.hex)); return b; }
  static int hand(Game g, Side s) { return g.tacticianHand(s).size(); }
  static Arm prefArm(String n) { return "Kellermann".equals(n) ? Arm.CAVALRY : Arm.INFANTRY; }
  final boolean leaders = d("pol.leaders", 1) > 0;
  /** A Leader of Honor whose unit does not suit his actions (e.g. Foy with a battery): he should go to the right unit. */
  boolean misplaced(Game g, Piece l) {
    Inspired.Honor x = honor(g, l.id); if (x == null || x.discarded || l.hex == null) return false;
    Piece u = g.unitAt(l.hex); return u == null || u.arm() != prefArm(x.name) || distEnemy(g, l.hex, l.side) > 3;
  }
  Inspired.Honor honor(Game g, int id) { return g.it == null ? null : g.it.honors.get(id); }

  /** Units near the enemy in a section. */
  static int engaged(Game g, Side s, Board.Flank f, int within) {
    int n = 0; for (Piece p : g.own(s)) if (!p.isLeader() && p.hex != null && g.board.flanks(p.hex, s).contains(f) && distEnemy(g, p.hex, s) <= within) n++; return n;
  }
  static int count(Game g, Side s, Arm a, int within) { int n = 0; for (Piece p : g.own(s)) if (p.arm() == a && distEnemy(g, p.hex, s) <= within) n++; return n; }

  double cardScore(Game g, Side s, Card c) {
    double v = 0;
    if (c.section) {
      for (Board.Flank f : Board.Flank.values()) { int o = c.orders(f); if (o == 0) continue; if (o < 0) o = 4; v += Math.min(o, engaged(g, s, f, 3)) + 0.3 * Math.min(o, engaged(g, s, f, 6)); }
      if (c.isScout()) v += 0.5 + (s == Side.TOP ? 2.5 : 0);   // EPIC21: a British Scout may take a banner
      return v;
    }
    if (c.isTakeCommand()) {
      v = 2.5;
      if (g.it != null) for (Inspired.Honor x : Inspired.active(g, s)) { Piece l = g.piece(x.leader); if (l.hex != null && (c.takeCommandFlank() == null || g.board.flanks(l.hex, s).contains(c.takeCommandFlank())) && distEnemy(g, l.hex, s) <= 3) v += 1.5; }
      return v;
    }
    switch (c) {
      case CAVALRY_CHARGE: return 1.4 * Math.min(4, count(g, s, Arm.CAVALRY, 3));
      case BAYONET_CHARGE: return 1.2 * Math.min(4, count(g, s, Arm.INFANTRY, 2));
      case FIRE_AND_HOLD: return 0.9 * Math.min(4, count(g, s, Arm.INFANTRY, 2) + count(g, s, Arm.ARTILLERY, 4));
      case BOMBARD: return 1.0 * Math.min(4, count(g, s, Arm.ARTILLERY, 5));
      case GIVE_THEM_COLD_STEEL: return 1.0 * Math.min(4, count(g, s, Arm.INFANTRY, 1));
      case LEADERSHIP: case LA_GRANDE_MANOEUVRE: return 3.0;
      case FORCE_MARCH: return 2.0;
      case ELAN: return 2.5;
      case COUNTER_ATTACK: return 2.0;
      case RALLY: { int dmg = 0; for (Piece p : g.own(s)) if (!p.isLeader() && p.blocks < p.type.blocks) dmg++; return 1.0 + Math.min(3, dmg); }
      default: return 1.0;
    }
  }

  Card bestCard(Game g, Side s, List<Card> cs) { Card b = null; double bv = -1; for (Card c : cs) { double v = cardScore(g, s, c); if (v > bv) { bv = v; b = c; } } return b; }

  /** The least useful Tactician card to pay with. */
  String cheapest(List<String> pays) {
    if (pays.contains("PAY:TUCKED")) return "PAY:TUCKED";
    String[] order = { "LEADER_BONUS_ORDERS", "SHORT_SUPPLY", "LOOP_HOLE_BUILDINGS", "SAPPERS", "ARTILLERY_REPOSITION", "CALL_FORWARD_RESERVES",
      "LEADER_UNIT_REFORM", "SUPERB_INFANTRY_TRAINING", "INFANTRY_RANGED_LEADER", "INFANTRY_FORWARD_LEADER", "CAVALRY_FORWARD", "BATTLEFIELD_SMOKE" };
    for (String o : order) if (pays.contains("PAY:" + o)) return "PAY:" + o;
    return pays.get(0);
  }

  // ---------------------------------------------------------------- decisions
  Action pick(Game g, Decision d, Random r) {
    Side s = d.side;
    switch (d.kind) {
      case PLAY_CARD: return new Action(Action.Type.PLAY_CARD, bestCard(g, s, d.cards).name());
      case CHOOSE_CARD: return new Action(Action.Type.CHOOSE_CARD, bestCard(g, s, d.cards).name());
      case ORDER_SECTION: {
        String b = null; int bv = -1;
        for (String o : d.options) { int v = engaged(g, s, Board.Flank.valueOf(o), 3) * 10 + engaged(g, s, Board.Flank.valueOf(o), 6); if (v > bv) { bv = v; b = o; } }
        return new Action(Action.Type.ORDER_SECTION, b);
      }
      case ASSIGN: return new Action(Action.Type.ASSIGN, d.options.get(0));
      case ORDER: return order(g, d);
      case MOVE: return move(g, d);
      case COMBAT: return combat(g, d);
      case BATTLE_BACK: return new Action(Action.Type.RESPOND, d.options.contains("BB:TURN") ? "BB:TURN" : "BB:YES");
      case LEADER_CHECK: return new Action(Action.Type.RESPOND, "LEADER_CHECK");
      case IGNORE_FLAGS: return ignore(g, d);
      case RETREAT: case LEADER_RETREAT: {
        Hex b = null; int bv = -1;
        for (Hex h : d.hexes) { int v = distEnemy(g, h, s); if (v > bv) { bv = v; b = h; } }
        if (b == null) return null;
        return new Action(d.kind == Decision.Kind.RETREAT ? Action.Type.RETREAT : Action.Type.LEADER_RETREAT, b.toString());
      }
      case ADVANCE: if (d.hexes.isEmpty()) return new Action(Action.Type.DECLINE); return new Action(Action.Type.ADVANCE, d.hexes.get(0).toString());
      case BONUS_ATTACK: {
        Hex b = null; int bv = 99; for (Hex h : d.hexes) { Piece u = g.unitAt(h); int v = u == null ? 50 : u.blocks; if (v < bv) { bv = v; b = h; } }
        return b == null ? new Action(Action.Type.DECLINE) : new Action(Action.Type.BONUS_ATTACK, b.toString());
      }
      case SELECT_PIECE: return selectPiece(g, d);
      case RESPOND: return respond(g, d, r);
      default: return null;   // SELECT_HEX and the rest: random
    }
  }

  Action order(Game g, Decision d) {
    Side s = d.side;
    List<Piece> cand = new ArrayList<>();
    for (int id : d.pieces) { Piece p = g.piece(id); if (!p.ordered) cand.add(p); }
    if (cand.isEmpty() || d.max == 0) return new Action(Action.Type.ORDERS_DONE);
    // Take Command: a Leader of Honor first (his Inspired Action)
    if (g.takeCommandLeaderPending()) {
      for (Piece p : cand) if (p.isLeader() && honor(g, p.id) != null && !honor(g, p.id).discarded && distEnemy(g, p.hex, s) <= 4) return new Action(Action.Type.ORDER, String.valueOf(p.id));
    }
    if (leaders) for (Piece p : cand) if (p.isLeader() && misplaced(g, p) && d.max >= 2) return new Action(Action.Type.ORDER, String.valueOf(p.id));
    Piece b = null; int bv = 999;
    for (Piece p : cand) {
      if (p.isLeader()) continue;
      int v = distEnemy(g, p.hex, s) * 10 - (p.arm() == Arm.CAVALRY ? 3 : 0) - (p.blocks < p.type.blocks ? 0 : 1);
      if (v < bv) { bv = v; b = p; }
    }
    if (b == null) { if (g.takeCommandLeaderPending()) b = cand.get(0); else return new Action(Action.Type.ORDERS_DONE); }
    if (bv > 80 && !g.takeCommandLeaderPending()) return new Action(Action.Type.ORDERS_DONE);
    if (b.inSquare() && !g.adjacentEnemyCavalry(b.hex, s)) return new Action(Action.Type.ORDER, String.valueOf(b.id), "unsquare");
    return new Action(Action.Type.ORDER, String.valueOf(b.id));
  }

  Action move(Game g, Decision d) {
    Side s = d.side;
    if (moveTurn != g.turn()) { noMove.clear(); moveTurn = g.turn(); }
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      if (noMove.contains(id) || p.moved > 0 || p.moveDone) continue;
      noMove.add(id);
      int here = distEnemy(g, p.hex, s);
      if (p.isLeader()) {
        Inspired.Honor x = honor(g, p.id); if (x == null || !leaders) continue;
        Hex best = null; int bv = 999;
        for (Hex h : g.reachable(p).keySet()) { Piece u = g.unitAt(h); if (u == null || u.side != s) continue; int v = distEnemy(g, h, s) * 10 + (u.arm() == prefArm(x.name) ? 0 : 25); if (v < bv) { bv = v; best = h; } }
        if (best != null && !best.equals(p.hex)) return new Action(Action.Type.MOVE, String.valueOf(id), best.toString());
        continue;
      }
      if (here <= 1) continue;                                   // already in contact: stay and melee
      if (p.arm() == Arm.ARTILLERY && here <= 3) continue;      // in range: fire
      Hex best = null; int bv = here * 10;
      for (Map.Entry<Hex, Integer> e : g.reachable(p).entrySet()) {
        Hex h = e.getKey(); int de = distEnemy(g, h, s);
        if (p.arm() == Arm.ARTILLERY && de < 2) continue;
        int v = de * 10 + (g.adjacentEnemyCavalry(h, s) && p.arm() == Arm.INFANTRY ? 5 : 0);
        if (v < bv) { bv = v; best = h; }
      }
      if (best != null) return new Action(Action.Type.MOVE, String.valueOf(id), best.toString());
    }
    return new Action(Action.Type.MOVES_DONE);
  }

  Action combat(Game g, Decision d) {
    Piece bp = null; Hex bh = null; double bv = -1;
    for (int id : d.pieces) {
      Piece p = g.piece(id);
      for (Hex h : Combat.targets(g, p)) {
        Piece t = g.unitAt(h); boolean melee = Board.distance(p.hex, h) == 1;
        int dice; try { dice = Combat.diceVs(g, p, p.hex, h, melee, true); } catch (RuntimeException e) { dice = 1; }
        double v = dice / (t == null ? 1.0 : Math.max(1, t.blocks)) + (t == null ? 0.5 : 0);
        if (v > bv) { bv = v; bp = p; bh = h; }
      }
    }
    if (bp == null) return new Action(Action.Type.COMBAT_DONE);
    List<String> args = new ArrayList<>(Arrays.asList(String.valueOf(bp.id), bh.toString()));
    return new Action(Action.Type.ATTACK, args.toArray(new String[0]));
  }

  Action ignore(Game g, Decision d) {
    boolean card = d.options.contains("HOLD_THE_LINE_LEADER"); String coup = null;
    for (String o : d.options) if (o.startsWith("HOLD_THE_LINE_COUP")) coup = o;
    int normal = d.max; for (String o : d.options) if (o.startsWith("NORMAL:")) normal = Integer.parseInt(o.substring(7));
    if (card || coup != null) {
      Piece u = g.piece(d.pieces.get(0));
      boolean worth = u != null && u.blocks >= 2;
      if (card && coup != null) count("foyChoiceArose");
      if (worth) {
        if (coup != null && (!card || foy.equals("COUP"))) { count("foyCoupUsed"); return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "COUP"); }
        if (card) { count("htlCardUsed"); return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max)); }
      }
      return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(normal));
    }
    return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max));
  }

  Action selectPiece(Game g, Decision d) {
    if (d.prompt != null && d.prompt.contains("relocate")) return new Action(Action.Type.DECLINE);
    if (d.pieces.isEmpty()) return new Action(Action.Type.DECLINE);
    boolean march = d.prompt != null && d.prompt.contains("March Move");
    Piece b = null; int bv = 999;
    for (int id : d.pieces) { Piece p = g.piece(id); if (p.side != d.side) { b = p; break; } int v = p.hex == null ? 50 : distEnemy(g, p.hex, p.side); if (march && (p.isLeader() || v <= 2)) continue; if (v < bv) { bv = v; b = p; } }
    if (b == null) return new Action(Action.Type.DECLINE);
    return new Action(Action.Type.SELECT_PIECE, String.valueOf(b.id));
  }

  Action respond(Game g, Decision d, Random r) {
    Side s = d.side; List<String> o = d.options;
    // Inspired Action: pay or draw
    if (o.contains("UNPAID")) {
      List<String> pays = new ArrayList<>(); for (String x : o) if (x.startsWith("PAY:")) pays.add(x);
      int n = hand(g, s); boolean tucked = pays.contains("PAY:TUCKED");
      boolean pay = tucked || (n >= 2 && r.nextDouble() < pay2) || (n == 1 && r.nextDouble() < pay1);
      return new Action(Action.Type.RESPOND, pay && !pays.isEmpty() ? cheapest(pays) : "UNPAID");
    }
    if (!o.isEmpty() && o.get(0).startsWith("PAY:")) return new Action(Action.Type.RESPOND, cheapest(o));
    if (o.contains("LUCKY")) return new Action(Action.Type.RESPOND, "LUCKY");
    if (o.contains("DRAW") && o.stream().anyMatch(x -> x.startsWith("RECOVER:"))) {
      String rec = o.stream().filter(x -> x.startsWith("RECOVER:")).findFirst().get();
      return new Action(Action.Type.RESPOND, r.nextDouble() < recoverP ? rec : "DRAW");
    }
    if (o.stream().anyMatch(x -> x.startsWith("RECOVER:")) && r.nextDouble() < recoverP)   // Capable Tactician
      return new Action(Action.Type.RESPOND, o.stream().filter(x -> x.startsWith("RECOVER:")).findFirst().get());
    if (o.contains("PASS")) {
      int n = hand(g, s);
      // Leaders of Honor first
      for (String x : o) if (x.startsWith("LOH:DOG:")) {
        Piece l = g.piece(Integer.parseInt(x.split(":")[2]));
        if (n >= dogMin && l.hex != null && distEnemy(g, l.hex, s) <= 2 && r.nextDouble() < dogP) return new Action(Action.Type.RESPOND, x);
      }
      for (String x : o) if (x.startsWith("LOH:COUP:")) {
        String[] f = x.split(":"); Piece u = g.piece(Integer.parseInt(f[4]));
        boolean fits = u.hex != null && distEnemy(g, u.hex, u.side) <= 1;
        if (f[3].equals("HASTY_SQUARE")) fits = true;   // offered only when cavalry attack his infantry
        if (fits && r.nextDouble() < coupP) return new Action(Action.Type.RESPOND, x);
      }
      for (String x : o) if (x.startsWith("LOH:SIG:")) {
        String[] f = x.split(":"); Piece u = g.piece(Integer.parseInt(f[4])); Inspired.Honor hh = honor(g, Integer.parseInt(f[2]));
        boolean fits = u.hex != null && distEnemy(g, u.hex, u.side) <= (f[3].equals("CAVALRY_FORWARD") ? 3 : 1);
        if (fits && hh != null && (hh.freeSig || hh.dog)) return new Action(Action.Type.RESPOND, x);
        if (fits && n >= 3 && r.nextDouble() < sigPaid) return new Action(Action.Type.RESPOND, x);
      }
      // ordinary Tactician cards: reactions readily, own-turn ones on a unit in contact
      List<String> good = new ArrayList<>();
      for (String x : o) {
        if (!x.startsWith("TAC:")) continue;
        String[] f = x.split(":"); Tactician t; try { t = Tactician.valueOf(f[1]); } catch (Exception e) { continue; }
        if (t == Tactician.LEADER_BONUS_ORDERS || t == Tactician.SHORT_SUPPLY) continue;
        if (t == Tactician.CAPABLE_TACTICIAN) { if (g.it != null && !Inspired.fatigued(g, s).isEmpty()) good.add(x); continue; }
        if (t.when == Tactician.When.OFF_TURN) { good.add(x); continue; }
        if (f.length > 2) { Piece u = g.piece(Integer.parseInt(f[2].split("@")[0])); if (u != null && u.hex != null && distEnemy(g, u.hex, u.side) <= (int) d("tac.range", 1)) good.add(x); }
        else if (t == Tactician.LEADER_UNIT_REFORM) good.add(x);
      }
      if (!good.isEmpty() && r.nextDouble() < tacP) return new Action(Action.Type.RESPOND, good.get(r.nextInt(good.size())));
      return new Action(Action.Type.RESPOND, "PASS");
    }
    return null;   // other responses: random
  }
}

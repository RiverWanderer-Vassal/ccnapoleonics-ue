// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.Hex;
import ccue.engine.GameError;
import java.util.*;

/**
 * Bot rules audit (Mark, 11 Nov 2026: "any rule breach by the module or by a bot is critical"): the heuristic bot plays
 * both sides of every Official scenario in 2-player mode with each deck. Before each action is applied it is checked
 * against what the engine offered for the decision (the card among the decision's cards, the unit among its pieces, the
 * hex among the reachable or target hexes, the answer among its options or the cards playable while moving); after it,
 * the battlefield is checked (one unit and one Leader a hex at most, nothing on impassable ground, a unit that battled was
 * ordered, Austrian Line Infantry squares under FIX_1111 are Battalion Mass). Every game is replayed and must end alike.
 *   java -cp <classes> ccnue.engine.BotRulesSoak [games per scenario and deck] [seed] [codes,... | all]
 * A battle chosen with no dice to roll is a finding too ("zeroDice"; Eylau playtest, 11 Nov 2026: a square attacked
 * cavalry uphill with 0 dice). With a fourth argument "lookahead" the TOP side is the look-ahead bot (the "stronger"
 * opponent), the BOTTOM side the heuristic.
 *   java -cp <classes> ccnue.engine.BotRulesSoak [games per scenario and deck] [seed] [codes,... | all] [lookahead]
 * Prints one line per finding and a summary; exit status 1 on any finding.
 */
public class BotRulesSoak {
  static int findings, games, actions, refused, finished, battles, zeroDice;
  static boolean lookahead;
  static final Map<String, Integer> kinds = new TreeMap<>();
  static void find(String kind, String what) { findings++; kinds.merge(kind, 1, Integer::sum); if (kinds.get(kind) <= 5) System.out.println("FINDING " + kind + ": " + what); }

  public static void main(String[] a) {
    int per = a.length > 0 ? Integer.parseInt(a[0]) : 1; long seed = a.length > 1 ? Long.parseLong(a[1]) : 1;
    Set<String> only = a.length > 2 && !a[2].equals("all") ? new HashSet<>(Arrays.asList(a[2].split(","))) : null;
    lookahead = a.length > 3 && a[3].equals("lookahead");
    String[] decks = { "", "DECK:GMT75", "DECK:GMT90" };
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text);
      if (!sc.official || (only != null && !only.contains(sc.code))) continue;
      for (String deck : decks) for (int k = 0; k < per; k++) play(sc, deck, seed++);
    }
    System.out.println("BotRulesSoak" + (lookahead ? " (look-ahead TOP)" : "") + ": " + games + " games (" + finished + " finished), " + actions + " actions, " + battles + " battles chosen (" + zeroDice + " with 0 dice), " + refused + " refused by the engine, " + findings + " findings " + kinds);
    if (findings > 0) System.exit(1);
  }

  static void play(Scenario sc, String deck, long seed) {
    games++;
    String id = sc.code + " " + (deck.isEmpty() ? "base" : deck.substring(5)) + " seed " + seed;
    Game g;
    try { g = new Game(sc, new Random(seed)); Set<String> o = new HashSet<>(); if (!deck.isEmpty()) o.add(deck); g.start(o); }
    catch (RuntimeException e) { find("start", id + ": " + e); return; }
    HeuristicBot bottom = new HeuristicBot(); Random r = new Random(seed * 31);
    LookaheadBot look = lookahead ? new LookaheadBot() : null; HeuristicBot top = new HeuristicBot();
    int stall = 0;
    for (int i = 0; i < 6000 && g.phase() != Game.Phase.OVER; i++) {
      Decision d = g.decision(); if (d == null) { find("noDecision", id); return; }
      Action x;
      try { x = d.side == Side.TOP ? (look != null ? look.choose(g, r) : top.choose(g, r)) : bottom.choose(g, r); } catch (RuntimeException e) { find("botError", id + ": " + e); return; }
      if (x == null) { find("botNull", id + " at " + d); return; }
      String off = offered(g, d, x);
      int dice = battleDice(g, x); String at = String.valueOf(d);
      try { g.apply(x); actions++; stall = 0; }
      catch (GameError e) { refused++; if (++stall > 300) { find("stall", id + " at " + d); return; } continue; }
      catch (RuntimeException e) { find("engineError", id + ": " + x + " at " + d + ": " + e); return; }
      if (dice >= 0) { battles++; if (dice == 0) { zeroDice++; find("zeroDice", id + ": " + x.core() + " rolls no dice, at " + at); } }
      if (off != null) find("notOffered", id + ": " + x.core() + " (" + off + ") accepted at " + d);
      check(g, id, x);
    }
    if (g.phase() == Game.Phase.OVER) finished++;
    try {
      Game h = Game.replay(sc, g.encodedHistory());
      if (h.phase() != g.phase() || h.banners(Side.TOP) != g.banners(Side.TOP) || h.banners(Side.BOTTOM) != g.banners(Side.BOTTOM)) find("replay", id + ": the replay ends differently");
    } catch (RuntimeException e) { find("replay", id + ": " + e); }
  }

  /** The dice of the battle this action declares (with its Combined Arms or Grand Battery partners), or -1 when it
   *  declares none. */
  static int battleDice(Game g, Action x) {
    try {
      if (x.type == Action.Type.ATTACK) {
        Piece p = g.piece(x.intArg(0)); Hex h = Board.parse(x.arg(1));
        List<Integer> partners = new ArrayList<>(); for (int i = 2; i < x.args.size(); i++) partners.add(Integer.parseInt(x.arg(i)));
        if (Board.distance(p.hex, h) == 1) return Combat.meleeDiceWith(g, p, h, partners);
        int n = Combat.previewDice(g, p, h, null);
        for (int id : partners) { Piece b = g.piece(id); n += Combat.previewDice(g, b, h, null); }
        return n;
      }
      if (x.type == Action.Type.BONUS_ATTACK) { Decision d = g.decision(); if (d.pieces.isEmpty()) return -1; Piece p = g.piece(d.pieces.get(0)); return Combat.previewDice(g, p, Board.parse(x.arg(0)), null); }
    } catch (RuntimeException e) { return -1; }
    return -1;
  }

  /** Why the action was not among the decision's offers, or null when it was (as far as the decision lists them). */
  static String offered(Game g, Decision d, Action x) {
    try {
      switch (x.type) {
        case PLAY_CARD: return d.kind == Decision.Kind.PLAY_CARD && !d.cards.contains(Card.valueOf(x.arg(0))) ? "card not in the hand offered" : null;
        case ORDER: return d.kind == Decision.Kind.ORDER && !d.pieces.contains(x.intArg(0)) ? "piece not orderable" : null;
        case MOVE: {
          Piece p = g.piece(x.intArg(0)); Hex h = Board.parse(x.arg(1));
          if (d.kind == Decision.Kind.MOVE && !d.pieces.contains(p.id)) return "piece may not move";
          return g.reachable(p).containsKey(h) ? null : "hex not reachable";
        }
        case ATTACK: {
          Piece p = g.piece(x.intArg(0)); Hex h = Board.parse(x.arg(1));
          if (d.kind == Decision.Kind.COMBAT && !d.pieces.contains(p.id)) return "unit may not battle";
          if (!Combat.targets(g, p).contains(h)) return "not a target";
          List<Integer> partners = new ArrayList<>(); for (int i = 2; i < x.args.size(); i++) partners.add(Integer.parseInt(x.arg(i)));
          if (!partners.isEmpty()) {
            if (Board.distance(p.hex, h) == 1) { if (!Combat.combinedArmsCandidates(g, p, h).containsAll(partners)) return "Combined Arms partner not offered"; }
            else if (!Combat.isGrandBattery(g, p, h, partners)) return "Grand Battery not legal";
          }
          return null;
        }
        case RESPOND: {
          if (d.options.contains(x.arg(0))) return null;
          if ((d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) && g.tacDuringMove(d.side).contains(x.arg(0))) return null;
          return d.options.isEmpty() ? null : "answer not among the options";
        }
        case SELECT_PIECE: return !d.pieces.isEmpty() && !d.pieces.contains(x.intArg(0)) ? "piece not offered" : null;
        case SELECT_HEX: case RETREAT: case LEADER_RETREAT: case ADVANCE: case BONUS_ATTACK:
          return !d.hexes.isEmpty() && !d.hexes.contains(Board.parse(x.arg(0))) ? "hex not offered" : null;
        case CHOOSE_CARD: return !d.cards.isEmpty() && !d.cards.contains(Card.valueOf(x.arg(0))) ? "card not offered" : null;
        case ORDER_SECTION: return !d.options.isEmpty() && !d.options.contains(x.arg(0)) ? "section not offered" : null;
        case DECLINE: return d.kind == Decision.Kind.ADVANCE || d.kind == Decision.Kind.BONUS_ATTACK || d.canDecline || d.kind == Decision.Kind.SELECT_PIECE || d.kind == Decision.Kind.SELECT_HEX ? null : "may not decline";
        case OVERRIDE: return "a bot used an override";
        default: return null;
      }
    } catch (RuntimeException e) { return "unreadable: " + e; }
  }

  static void check(Game g, String id, Action x) {
    Map<Hex, Integer> units = new HashMap<>(), leaders = new HashMap<>();
    for (Piece p : g.pieces) {
      if (p.gone || p.hex == null || !g.onField(p)) continue;
      (p.isLeader() ? leaders : units).merge(p.hex, 1, Integer::sum);
      if (!p.isLeader() && g.impassable(p.hex, p) && !Game.isGarrison(p)) find("impassable", id + ": " + p + " on impassable ground after " + x.core());
      if (!p.isLeader() && p.battled && !p.ordered && p.side == g.active()) find("battledUnordered", id + ": " + p + " battled without an order after " + x.core());
      if (g.option(Game.FIX_1111) && p.inSquare() && NationalRules.battalionMass(g, p) && !(p.squareSlot >= 100)) find("battalionMass", id + ": " + p + " squared with a card");   // (slot 100-199: a Battalion Mass counter; 200+: a spare marker, Hasty Square: no card either way)
    }
    for (Map.Entry<Hex, Integer> e : units.entrySet()) if (e.getValue() > 1) find("stacked", id + ": " + e.getValue() + " units on " + e.getKey() + " after " + x.core());
    for (Map.Entry<Hex, Integer> e : leaders.entrySet()) if (e.getValue() > 1) find("leadersStacked", id + ": " + e.getValue() + " Leaders on " + e.getKey() + " after " + x.core());
  }
}

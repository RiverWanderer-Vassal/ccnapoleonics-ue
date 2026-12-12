// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Flank;
import ccnue.engine.Board.Hex;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.Arm;
import ccue.engine.Side;
import java.util.*;

/**
 * The computer opponent's turn plan for a two-player Community Grand Battle (Mark, 11 Nov 2026: "do add a bot for the
 * community Grand Battles 2 player game"): McGilchrist's two boards (GBP:MCG) and GG's three wide sections under the EPIC
 * rules (GBP:GG). Each turn the Commander in Chief plays a card from his hand and one from the Courier Rack, so the
 * standard bot's one-card judgement is not enough: the two cards are judged together.
 *
 * <p>A plan is the two cards with where each orders: its board (two boards) and, for a Tactic card on GG's board, its
 * section. Its worth is the units the cards could order, each unit counted once (a unit two cards could order goes to
 * the one it is worth more to; a unit on the line between McGilchrist's boards is on both), from {@link
 * HeuristicBot#unitPotential}: the expected hits of its best battle now or after a move, getting out of danger, objectives.
 * Section cards take that many units of their section; Tactic cards up to four of their troop type in their board or
 * section (Fire and Hold not next to the enemy, Give Them the Cold Steel only next to it); Take Command the best Leader
 * and the units around him; the rest a fixed worth as the standard bot gives them.
 *
 * <p>Used at four decisions: the hand card (each card with its best rack partner and placing), the rack card, which card
 * goes on which board, and a Tactic card's section. It only ever answers with a card or option the decision lists. It
 * reads the side's own hand and the Courier Rack (face up to both players), never the other hand or the deck.
 * Game-only (CCN's cards and sections); every other decision is the standard bot's.
 */
final class GbPlan {
  private final HeuristicBot bot; private final Game g; private final Side s;
  private final Map<Integer, Double> pot = new HashMap<>();
  private final boolean mcg;
  String why = "";

  private GbPlan(HeuristicBot bot, Game g, Side s) { this.bot = bot; this.g = g; this.s = s; mcg = TwoBoards.on(g); }

  /**
   * The wide board: far from the enemy a unit's best battle is worth nothing to the standard bot, which then neither
   * plays cards to bring its units up nor orders them forward. In these games closing the distance is worth W_APPROACH
   * a hex beyond FAR hexes from the nearest enemy unit (a unit's worth to an order, and a hex's worth to a move).
   */
  static final double W_APPROACH = HeuristicBot.w("gbApproach", 0.12);
  static final int FAR = 3;

  /** A two-player Community Grand Battle (either way). */
  static boolean on(Game g) { return TwoBoards.small(g) && g.players() == 2 && Epic.on(g); }

  /** The planner's answer, or null to leave the decision to the standard bot. */
  static Action pick(HeuristicBot bot, Game g, Decision d) {
    if (!on(g) || d.side == null || d.side != g.active()) return null;
    GbPlan p = new GbPlan(bot, g, d.side);
    String key = d.msg == null ? "" : d.msg.key;
    Action a = null;
    if (d.kind == Kind.PLAY_CARD && !d.cards.isEmpty()) a = p.handCard(d);
    else if (d.kind == Kind.CHOOSE_CARD && "prompt.rackCard".equals(key) && !d.cards.isEmpty()) a = p.rackCard(d);
    else if (d.kind == Kind.ASSIGN && ("prompt.mcgBoards".equals(key) || "prompt.mcgBoardOne".equals(key)) && !d.options.isEmpty()) a = p.boards(d);
    else if (d.kind == Kind.ORDER_SECTION && "prompt.epicSection".equals(key) && !d.options.isEmpty()) a = p.section(d);
    if (a != null) bot.setReason(p.why);
    return a;
  }

  // ================================================================ where a card orders

  /** A card placed: its board (two boards; -1 on GG's board) and its section (a Tactic card on GG's board, Force March;
   *  null otherwise). */
  static final class Ctx {
    final Card card; final int board; final Flank sec;
    Ctx(Card c, int b, Flank f) { card = c; board = b; sec = f; }
    @Override public String toString() { return card.name() + "@" + board + ":" + sec; }
  }
  /** Units a card could order (unit id to its worth there) and how many it orders. */
  static final class Group {
    final Map<Integer, Double> v = new LinkedHashMap<>(); final int n;
    Group(int n) { this.n = n; }
  }

  /** The sections of a hex for a card on this board. */
  EnumSet<Flank> flanks(Hex h, int board) { return mcg && board >= 0 ? TwoBoards.flanks(g.board, h, s, board) : g.board.flanks(h, s); }
  boolean inScope(Piece p, Ctx c) {
    if (p.hex == null) return false;
    if (mcg && c.board >= 0 && !TwoBoards.onBoard(g.board, p.hex, s, c.board)) return false;
    return c.sec == null || flanks(p.hex, c.board).contains(c.sec);
  }
  double pot(Piece p) { return pot.computeIfAbsent(p.id, k -> bot.unitPotential(g, p)); }
  List<Piece> units() { List<Piece> l = new ArrayList<>(); for (Piece p : g.own(s)) if (!p.isLeader() && !Game.isGarrison(p) && !p.ordered) l.add(p); return l; }
  int command() { return Math.max(1, g.command(s)); }

  /** Groups and fixed worth of one placed card. */
  double place(Ctx c, List<Group> out) {
    Card card = c.card;
    if (card.section) {
      for (Flank f : Flank.values()) {
        int o = card.orders(f); if (o == 0) continue;
        Group gr = new Group(o < 0 ? command() : o);
        for (Piece p : units()) if (flanks(p.hex, c.board).contains(f) && (!mcg || c.board < 0 || TwoBoards.onBoard(g.board, p.hex, s, c.board))) gr.v.put(p.id, pot(p));
        out.add(gr);
      }
      double v = 0;
      if (card.isScout()) v += 0.3 + (g.scenario.scoutBanner.contains(s) ? 2.0 : 0);
      return v;
    }
    if (card.isTakeCommand()) {   // the best Leader in reach of the card and the units around him (up to 3 linked hexes)
      Group best = null; double bv = 0;
      for (Piece l : g.own(s)) {
        if (!l.isLeader() || l.hex == null || !inScope(l, c)) continue;
        if (card.takeCommandFlank() != null && !flanks(l.hex, c.board).contains(card.takeCommandFlank())) continue;
        Group gr = new Group(4); double t = 0;
        Piece u = g.unitAt(l.hex); if (u != null && u.side == s && !u.ordered) { gr.v.put(u.id, pot(u)); t += pot(u); }
        for (Hex n : g.board.neighbours(l.hex)) { Piece x = g.unitAt(n); if (x != null && x.side == s && !x.isLeader() && !x.ordered) { gr.v.put(x.id, 0.8 * pot(x)); t += 0.8 * pot(x); } }
        if (t > bv) { bv = t; best = gr; }
      }
      if (best != null) out.add(best);
      return 0;
    }
    if (card == Card.COUNTER_ATTACK) {   // the other side's last card, mirrored (public: it was played face up); nothing to copy: worth nothing
      Card copy = g.counterAttackCopy(s);
      if (copy == null || copy == Card.COUNTER_ATTACK) return 0;
      return place(new Ctx(copy, c.board, copy.section ? null : c.sec), out);
    }
    if (card == Card.ELAN) {   // dice equal to the hand: about two in three order a unit of the type rolled
      Group gr = new Group(Math.max(1, (int) Math.round(command() * 2 / 3.0)));
      for (Piece p : units()) if (inScope(p, c)) gr.v.put(p.id, 0.8 * pot(p));
      out.add(gr);
      return 0.3;
    }
    double mult; boolean typed = true;
    switch (card) {
      case CAVALRY_CHARGE: mult = 1.4; break;
      case BAYONET_CHARGE: mult = 1.2; break;
      case BOMBARD: mult = 1.1; break;
      case FIRE_AND_HOLD: mult = 0.6; break;
      case FORCE_MARCH: mult = 0.5; break;
      case LEADERSHIP: case LA_GRANDE_MANOEUVRE: mult = 0.9; break;
      case GIVE_THEM_COLD_STEEL: mult = 1.0; break;
      default: typed = false; mult = 0;
    }
    if (!typed) return scoped(c);
    Group gr = new Group(4);
    for (Piece p : units()) {
      if (!inScope(p, c) || !Orders.tacticType(card, p)) continue;
      boolean adj = g.adjacentToEnemyUnit(p.hex, s);
      if (card == Card.FIRE_AND_HOLD && adj) continue;
      if (card == Card.GIVE_THEM_COLD_STEEL) { if (adj) gr.v.put(p.id, HeuristicBot.bestShot(g, p, p.hex) + 0.3); continue; }
      gr.v.put(p.id, mult * pot(p));
    }
    out.add(gr);
    return card == Card.LEADERSHIP || card == Card.LA_GRANDE_MANOEUVRE ? 0.5 : 0;
  }
  /** The standard bot's worth for the cards it judges as a whole (Élan, Counter-attack, Rally, Short Supply, First Strike). */
  double scoped(Ctx c) {
    switch (c.card) {
      case RALLY: { double dmg = 0; for (Piece p : g.own(s)) if (!p.isLeader() && p.hex != null && inScope(p, c) && p.blocks < p.type.blocks) dmg += Math.min(2, p.type.blocks - p.blocks) * 0.7; return 0.5 + Math.min(4, dmg); }
      default: return bot.cardScore(g, s, c.card);
    }
  }

  /** The worth of a plan: fixed worth plus the units, each to one card, best first. */
  double value(List<Ctx> plan) {
    List<Group> gs = new ArrayList<>(); double fixed = 0;
    for (Ctx c : plan) fixed += place(c, gs);
    List<double[]> e = new ArrayList<>();   // [worth, group, unit]
    for (int i = 0; i < gs.size(); i++) for (Map.Entry<Integer, Double> x : gs.get(i).v.entrySet()) if (x.getValue() > 0) e.add(new double[] { x.getValue(), i, x.getKey() });
    e.sort((a, b) -> a[0] != b[0] ? Double.compare(b[0], a[0]) : a[1] != b[1] ? Double.compare(a[1], b[1]) : Double.compare(a[2], b[2]));
    int[] left = new int[gs.size()]; for (int i = 0; i < gs.size(); i++) left[i] = gs.get(i).n;
    Set<Integer> used = new HashSet<>(); double t = fixed;
    for (double[] x : e) { int gi = (int) x[1], id = (int) x[2]; if (left[gi] <= 0 || used.contains(id)) continue; left[gi]--; used.add(id); t += x[0]; }
    return t;
  }

  // ================================================================ the plans the rules allow

  /** Where a card could order, given nothing else is fixed: each board (two boards), each section for a Tactic card on
   *  GG's board. */
  List<Ctx> places(Card c) {
    List<Ctx> l = new ArrayList<>();
    boolean asks = !c.section && c.takeCommandFlank() == null;   // a Tactic card: GG asks its section
    if (mcg) {
      for (int b = 0; b < 2; b++) {
        if (c == Card.FORCE_MARCH) for (Flank f : Flank.values()) l.add(new Ctx(c, b, f));
        else l.add(new Ctx(c, b, null));
      }
    } else if (asks) for (Flank f : Flank.values()) l.add(new Ctx(c, -1, f));
    else l.add(new Ctx(c, -1, null));
    return l;
  }
  /** The one section a placed card orders in, for GG's rule that a Tactic card goes where the other card does not. */
  static Flank usedSection(Ctx c) { Flank f = Epic.sectionOf(c.card); return f != null ? f : !c.card.section ? c.sec : null; }
  boolean compatible(Ctx a, Ctx b) {
    if (mcg) return a.board != b.board;
    Flank fa = usedSection(a), fb = usedSection(b);
    boolean askA = !a.card.section && a.card.takeCommandFlank() == null, askB = !b.card.section && b.card.takeCommandFlank() == null;
    if (askA && fb != null && fa == fb) return false;
    if (askB && fa != null && fa == fb) return false;
    return true;
  }
  /** The best plan from each card's possible places (one list per card): the plan and its worth. */
  Object[] best(List<List<Ctx>> options) {
    List<Ctx> bp = null; double bv = -1e9;
    if (options.size() == 1) for (Ctx a : options.get(0)) { double v = value(Collections.singletonList(a)); if (v > bv) { bv = v; bp = Collections.singletonList(a); } }
    else for (Ctx a : options.get(0)) for (Ctx b : options.get(1)) {
      if (!compatible(a, b)) continue;
      double v = value(Arrays.asList(a, b)); if (v > bv) { bv = v; bp = Arrays.asList(a, b); }
    }
    return new Object[] { bp, bv };
  }
  /** Rack cards the rules let go with this hand card (GG: not a Section card for the same one section, unless every card in
   *  hand and on the rack is for that section; two boards: any). */
  List<Card> rackFor(Card h, List<Card> hand) {
    LinkedHashSet<Card> l = new LinkedHashSet<>();
    Flank f1 = Epic.sectionOf(h);
    boolean same = true; Flank f = null;
    List<Card> all = new ArrayList<>(hand); all.addAll(g.rack);
    for (Card c : all) { Flank x = Epic.sectionOf(c); if (x == null) { same = false; break; } if (f == null) f = x; else if (f != x) { same = false; break; } }
    for (Card c : g.rack) if (mcg || f1 == null || Epic.sectionOf(c) != f1 || same) l.add(c);
    return new ArrayList<>(l);
  }

  // ================================================================ the decisions

  Action handCard(Decision d) {
    Card bc = null, br = null; double bv = -1e9;
    for (Card h : new LinkedHashSet<>(d.cards)) {
      List<Card> rs = rackFor(h, d.cards);
      if (rs.isEmpty()) { double v = (double) best(Collections.singletonList(places(h)))[1]; if (v > bv) { bv = v; bc = h; br = null; } continue; }
      for (Card r : rs) { double v = (double) best(Arrays.asList(places(h), places(r)))[1]; if (v > bv) { bv = v; bc = h; br = r; } }
    }
    if (bc == null) return null;
    why = String.format(Locale.ROOT, "plays %s, with %s from the Courier Rack in mind (%.1f expected from the units the two cards can order)", bc.title, br == null ? "no card" : br.title, bv);
    return new Action(Action.Type.PLAY_CARD, bc.name());
  }
  Action rackCard(Decision d) {
    Card h = g.epicCards == null || g.epicCards.length == 0 ? null : g.epicCards[0];
    if (h == null) return null;
    Card br = null; double bv = -1e9;
    for (Card r : new LinkedHashSet<>(d.cards)) { double v = (double) best(Arrays.asList(places(h), places(r)))[1]; if (v > bv) { bv = v; br = r; } }
    if (br == null) return null;
    why = String.format(Locale.ROOT, "takes %s from the Courier Rack to go with %s (%.1f expected)", br.title, h.title, bv);
    return new Action(Action.Type.CHOOSE_CARD, br.name());
  }
  /** Two boards: "0" puts the first card on the side's left board (the second on the right), "1" the other way. */
  Action boards(Decision d) {
    Card[] cs = g.epicCards; if (cs == null || cs.length == 0) return null;
    String bo = null; double bv = -1e9;
    for (String o : d.options) {
      int b0 = Integer.parseInt(o);
      List<List<Ctx>> opts = new ArrayList<>();
      for (int i = 0; i < cs.length; i++) { int b = i == 0 ? b0 : 1 - b0; List<Ctx> l = new ArrayList<>(); for (Ctx c : places(cs[i])) if (c.board == b) l.add(c); opts.add(l); }
      double v = (double) best(opts)[1];
      if (v > bv) { bv = v; bo = o; }
    }
    if (bo == null) return null;
    int b0 = Integer.parseInt(bo);
    why = cs.length > 1 ? String.format(Locale.ROOT, "plays %s on the %s board and %s on the %s (%.1f expected)", cs[0].title, b0 == 0 ? "left" : "right", cs[1].title, b0 == 0 ? "right" : "left", bv)
        : String.format(Locale.ROOT, "plays %s on the %s board (%.1f expected)", cs[0].title, b0 == 0 ? "left" : "right", bv);
    return new Action(Action.Type.ASSIGN, bo);
  }
  /** A Tactic card's section (GG's board), or Force March's section on its board (two boards). */
  Action section(Decision d) {
    Card[] cs = g.epicCards; int i = g.epicSecIdx;
    if (cs == null || i < 0 || i >= cs.length) return null;
    String bo = null; double bv = -1e9;
    for (String o : d.options) {
      Flank f; try { f = Flank.valueOf(o); } catch (RuntimeException e) { return null; }
      List<List<Ctx>> opts = new ArrayList<>();
      for (int k = 0; k < cs.length; k++) {
        int b = mcg && g.epicBoard != null && k < g.epicBoard.length ? g.epicBoard[k] : -1;
        List<Ctx> l = new ArrayList<>();
        if (k == i) l.add(new Ctx(cs[k], b, f));
        else if (g.epicSec != null && k < g.epicSec.length && g.epicSec[k] != null) l.add(new Ctx(cs[k], b, cs[k].section ? null : g.epicSec[k]));
        else for (Ctx c : places(cs[k])) if (!mcg || c.board == b) l.add(c);
        opts.add(l);
      }
      if (opts.size() == 2) {   // the asked card's own place must be compatible with the other card's (or the rules would not offer it): keep only the other card's places that fit
        List<Ctx> other = new ArrayList<>(); for (Ctx c : opts.get(1 - i)) if (mcg || compatible(opts.get(i).get(0), c)) other.add(c);
        if (other.isEmpty()) other = opts.get(1 - i);
        opts.set(1 - i, other);
      }
      double v = opts.size() == 2 && !mcg ? valueAny(opts) : (double) best(opts)[1];
      if (v > bv) { bv = v; bo = o; }
    }
    if (bo == null) return null;
    why = String.format(Locale.ROOT, "orders %s in the %s section (%.1f expected)", cs[i].title, bo.toLowerCase(Locale.ROOT), bv);
    return new Action(Action.Type.ORDER_SECTION, bo);
  }
  /** The best worth over the places given, the asked section being fixed (its compatibility already checked by the engine). */
  double valueAny(List<List<Ctx>> opts) {
    double bv = -1e9;
    for (Ctx a : opts.get(0)) for (Ctx b : opts.get(1)) bv = Math.max(bv, value(Arrays.asList(a, b)));
    return bv;
  }
}

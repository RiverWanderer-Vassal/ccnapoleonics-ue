// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccnue.engine.Types.Arm;
import ccue.engine.Side;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/**
 * Paste mode for outside AIs (cc-ue-core docs/ai-seat.md, sections 4–4b; ccnapoleonics-ue #391): the position from one
 * seat's view and the decision in hand as plain English text for any chat AI, and the AI's reply turned back into
 * actions. The engine still checks every action, so nothing the AI writes can break a rule.
 *
 * <p>Reactions (retreats, squares, flags, First Strike, leader checks, advances, bonus attacks) are the player's by
 * default (Mark, 15 Nov 2026): a plan covers the card, the orders, the moves and the battles only.
 */
public final class AiText {
  private AiText() {}

  /** The text format's version, in every request and in the log note. */
  public static final String VERSION = "ccnue-ai-1";
  /** The primer resource (English): rules essentials, the reply format and the bots' tactics, summarised and credited. */
  static final String PRIMER = "ccnue/ai/primer_en.txt";

  /** The decisions a plan covers; every other kind is answered by the player. */
  public static final Set<Decision.Kind> PLAN_KINDS = EnumSet.of(Decision.Kind.PLAY_CARD, Decision.Kind.ORDER,
      Decision.Kind.ORDER_SECTION, Decision.Kind.MOVE, Decision.Kind.COMBAT);

  /** One numbered option: its words and the action it plays. */
  public static final class Option {
    public final String text; public final Action action;
    Option(String text, Action action) { this.text = text; this.action = action; }
  }

  // ------------------------------------------------------------------ the request

  /** The whole text to paste: the primer when asked for, then the position, the decision and the reply format. */
  public static String request(Game g, Side s, boolean withPrimer) {
    StringBuilder b = new StringBuilder();
    if (withPrimer) b.append(primer(g)).append("\n\n");
    b.append(position(g, s)).append('\n');
    b.append(decision(g, s));
    return b.toString();
  }

  /** The primer: the fixed text, then this battle's name, victory conditions and notes. */
  public static String primer(Game g) {
    StringBuilder b = new StringBuilder();
    b.append(resource(PRIMER)).append('\n');
    Scenario sc = g.scenario;
    b.append("== THIS BATTLE ==\n");
    b.append(sc.name).append(sc.date.isEmpty() ? "" : " (" + sc.date + ")").append(", scenario ").append(sc.code).append('\n');
    for (Side s : Side.values()) b.append(g.sideName(s)).append(" (").append(s).append(") needs ").append(g.bannersNeeded(s)).append(" Victory Banners.\n");
    if (!sc.notes.trim().isEmpty()) b.append("Scenario rules: ").append(sc.notes.trim()).append('\n');
    String notes = sc.history();
    if (!notes.isEmpty()) b.append("Battle notes:\n").append(notes).append('\n');
    return b.toString();
  }

  /** The battlefield from side {@code s}'s view: terrain, every unit and leader, the hands as that side may see them. */
  public static String position(Game g, Side s) {
    StringBuilder b = new StringBuilder();
    Side o = s == Side.TOP ? Side.BOTTOM : Side.TOP;
    b.append("== POSITION (").append(VERSION).append(") ==\n");
    b.append("You are ").append(g.sideName(s)).append(" (").append(s).append(", your baseline is row ")
        .append(s == Side.TOP ? 1 : g.board.rows).append("). Turn ").append(g.turn()).append(", phase ").append(g.phase()).append(".\n");
    b.append("Victory Banners: you ").append(g.banners(s)).append(" of ").append(g.bannersNeeded(s)).append("; enemy ")
        .append(g.banners(o)).append(" of ").append(g.bannersNeeded(o)).append(".\n");
    b.append("Battlefield: ").append(g.board.cols).append(" columns x ").append(g.board.rows)
        .append(" rows. Hexes are written column,row; odd rows are shifted half a hex to the left.\n");
    // terrain (all but clear), grouped by kind
    Map<String, List<String>> ter = new TreeMap<>();
    for (int r = 1; r <= g.board.rows; r++) for (int c = 1; c <= g.board.cols; c++) {
      Hex h = Board.hex(c, r);
      Board.Terrain t = g.board.terrain(h);
      if (t == null || t == Board.Terrain.CLEAR) continue;
      ter.computeIfAbsent(t.label, k -> new ArrayList<>()).add(h.toString());
    }
    if (!ter.isEmpty()) { b.append("Terrain (everything else is clear):\n"); for (Map.Entry<String, List<String>> e : ter.entrySet()) b.append("  ").append(e.getKey()).append(": ").append(String.join(" ", e.getValue())).append('\n'); }
    for (Side side : new Side[] { s, o }) {
      b.append(side == s ? "Your units:\n" : "Enemy units:\n");
      for (Piece p : sorted(g, side)) b.append("  ").append(unitLine(g, p, s)).append('\n');
    }
    b.append("Your hand:").append(g.hand(s).isEmpty() ? " (none)\n" : "\n");
    for (Card c : g.hand(s)) {
      String t = Text.EN.cardText(c, g.gmtDeck(), Game.ALTERNATE_FACES.contains(c.name()) && g.updatedFace(c.name())).replace("*", "").replaceAll("\\s+", " ").trim();
      b.append("  ").append(c.title).append(t.isEmpty() ? "" : ": " + t).append('\n');
    }
    b.append("Enemy hand: ").append(g.hand(o).size()).append(" cards (hidden). Deck: ").append(g.deckSize())
        .append(" cards; discards: ").append(g.discardSize()).append(".\n");
    if (!g.discardPile().isEmpty()) {
      List<String> d = new ArrayList<>(); List<Card> pile = g.discardPile();
      for (int i = Math.max(0, pile.size() - 6); i < pile.size(); i++) d.add(pile.get(i).title);
      b.append("Last cards played: ").append(String.join("; ", d)).append(".\n");
    }
    return b.toString();
  }

  /** A unit's line: kind, strength, hex, sections, state, and what enemy it touches or can reach with fire. */
  static String unitLine(Game g, Piece p, Side view) {
    StringBuilder b = new StringBuilder();
    b.append(p.hex).append(' ');
    if (p.isLeader()) b.append("Leader ").append(Text.EN.piece(g, p));
    else {
      b.append(p.type.displayName()).append(" [").append(p.type.code).append("] ").append(p.blocks).append('/').append(p.full()).append(" blocks");
      b.append(", move ").append(p.type.move).append(" (battle after ").append(p.type.moveBattle).append(")");
      if (p.type.range > 1) b.append(", range ").append(p.type.range);
      if (p.inSquare()) b.append(", IN SQUARE");
      Piece ld = g.leaderAt(p.hex); if (ld != null && ld.side == p.side) b.append(", with Leader ").append(Text.EN.piece(g, ld));
    }
    List<String> sec = new ArrayList<>(); for (Board.Flank f : g.board.flanks(p.hex, view)) sec.add(f.name().toLowerCase());
    b.append(" {").append(String.join("/", sec)).append(" section}");
    if (p.ordered) b.append(" ORDERED");
    if (p.moveDone || p.moved > 0) b.append(" moved ").append(p.moved);
    if (p.battled) b.append(" battled");
    List<String> adj = new ArrayList<>();
    for (Hex n : g.board.neighbours(p.hex)) { Piece u = g.unitAt(n); if (u != null && u.side != p.side) adj.add(n.toString()); }
    if (!adj.isEmpty()) b.append("; adjacent enemy at ").append(String.join(" ", adj));
    return b.toString();
  }

  static List<Piece> sorted(Game g, Side s) {
    List<Piece> l = new ArrayList<>();
    for (Piece p : g.pieces()) if (p.side == s && !p.gone && p.hex != null) l.add(p);
    l.sort(Comparator.comparing((Piece p) -> p.hex).thenComparing(p -> p.isLeader()));
    return l;
  }

  /** The decision in hand, its numbered options, and the reply format. */
  public static String decision(Game g, Side s) {
    Decision d = g.decision();
    StringBuilder b = new StringBuilder("== DECISION ==\n");
    if (d == null || d.kind == Decision.Kind.GAME_OVER) return b.append("The game is over.\n").toString();
    if (d.side != s) return b.append("Nothing for you to decide now: the enemy is to act.\n").toString();
    b.append(d.prompt).append('\n');
    List<Option> opts = options(g);
    for (int i = 0; i < opts.size(); i++) b.append(i + 1).append(". ").append(opts.get(i).text).append('\n');
    b.append("\n== REPLY ==\n");
    if (PLAN_KINDS.contains(d.kind) && d.kind != Decision.Kind.ORDER_SECTION)
      b.append("Either answer this decision with one line \"CHOICE <number>\", or plan the rest of your turn: a line \"PLAN\" followed by one step per line:\n")
       .append("  CARD <card name>        (only when a card is to be played)\n")
       .append("  ORDER <hex>             (one line per unit or leader to order; add \"leader\" for the leader in a hex with a unit; add \"unsquare\" to leave a square)\n")
       .append("  MOVE <from hex> -> <to hex>\n")
       .append("  ATTACK <from hex> -> <target hex>\n")
       .append("  DONE                    (ends the current step early: ordering, moving or battling)\n")
       .append("Steps run in order: cards, then orders, then moves, then battles. Use the hexes as they will be when the step comes (a unit that moved attacks from its new hex).\n");
    else b.append("Answer with one line \"CHOICE <number>\".\n");
    b.append("Then one line \"REASON <a short reason>\". Write nothing else after these lines.\n");
    return b.toString();
  }

  /** Every legal answer to the decision in hand, in words, numbered from 1 in this order. */
  public static List<Option> options(Game g) {
    Decision d = g.decision(); List<Option> l = new ArrayList<>();
    if (d == null) return l;
    switch (d.kind) {
      case PLAY_CARD: for (Card c : new LinkedHashSet<>(d.cards)) l.add(new Option("Play " + c.title, new Action(Action.Type.PLAY_CARD, c.name()))); break;
      case CHOOSE_CARD: for (Card c : new LinkedHashSet<>(d.cards)) l.add(new Option("Keep " + c.title, new Action(Action.Type.CHOOSE_CARD, c.name()))); break;
      case ORDER:
        for (int id : d.pieces) {
          Piece p = g.piece(id); if (p.ordered || d.max == 0) continue;
          l.add(new Option("Order " + name(g, p) + " at " + p.hex, new Action(Action.Type.ORDER, String.valueOf(id))));
          if (p.inSquare() && !g.adjacentEnemyCavalry(p.hex, p.side)) l.add(new Option("Order " + name(g, p) + " at " + p.hex + " and leave its square", new Action(Action.Type.ORDER, String.valueOf(id), "unsquare")));
        }
        l.add(new Option("Finish ordering", new Action(Action.Type.ORDERS_DONE))); break;
      case MOVE:
        for (int id : d.pieces) { Piece p = g.piece(id); for (Hex h : g.reachable(p).keySet()) l.add(new Option("Move " + name(g, p) + " from " + p.hex + " to " + h, new Action(Action.Type.MOVE, String.valueOf(id), h.c + "," + h.r))); }
        l.add(new Option("Finish moving", new Action(Action.Type.MOVES_DONE))); break;
      case COMBAT:
        for (int id : d.pieces) {
          Piece p = g.piece(id);
          for (Hex h : Combat.targets(g, p)) {
            int dist = Board.distance(p.hex, h); Piece t = g.unitAt(h); if (t == null) t = g.leaderAt(h);
            int dice = Combat.diceVs(g, p, p.hex, h, dist == 1, true);
            l.add(new Option((dist == 1 ? "Melee: " : "Fire: ") + name(g, p) + " at " + p.hex + " battles " + (t == null ? "" : name(g, t) + " ") + "at " + h + " (" + dice + " dice before cards)",
                new Action(Action.Type.ATTACK, String.valueOf(id), h.toString())));
          }
        }
        l.add(new Option("Finish battling", new Action(Action.Type.COMBAT_DONE))); break;
      case ORDER_SECTION: case RESPOND: case BATTLE_BACK: case ASSIGN:
        for (String o : d.options) l.add(new Option(o, new Action(d.kind == Decision.Kind.ORDER_SECTION ? Action.Type.ORDER_SECTION : d.kind == Decision.Kind.ASSIGN ? Action.Type.ASSIGN : Action.Type.RESPOND, o))); break;
      case LEADER_CHECK: l.add(new Option("Roll the Leader casualty check", new Action(Action.Type.RESPOND, "LEADER_CHECK"))); break;
      case IGNORE_FLAGS: for (int n = 0; n <= d.max; n++) l.add(new Option("Ignore " + n + " flag" + (n == 1 ? "" : "s"), new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n)))); break;
      case RETREAT: for (Hex h : d.hexes) l.add(new Option("Retreat to " + h, new Action(Action.Type.RETREAT, h.toString()))); break;
      case LEADER_RETREAT: for (Hex h : d.hexes) l.add(new Option("Leader to " + h, new Action(Action.Type.LEADER_RETREAT, h.toString())));
        for (String o : d.options) l.add(new Option("Leader: " + o, new Action(Action.Type.LEADER_RETREAT, o))); break;
      case ADVANCE: for (Hex h : d.hexes) l.add(new Option("Take ground into " + h, new Action(Action.Type.ADVANCE, h.toString())));
        if (d.canDecline) l.add(new Option("Do not take ground", new Action(Action.Type.DECLINE))); break;
      case BONUS_ATTACK: for (Hex h : d.hexes) l.add(new Option("Bonus attack on " + h, new Action(Action.Type.BONUS_ATTACK, h.toString())));
        l.add(new Option("No bonus attack", new Action(Action.Type.DECLINE))); break;
      case SELECT_PIECE: for (int id : d.pieces) l.add(new Option("Choose " + name(g, g.piece(id)) + " at " + g.piece(id).hex, new Action(Action.Type.SELECT_PIECE, String.valueOf(id))));
        if (d.canDecline) l.add(new Option("Decline", new Action(Action.Type.DECLINE))); break;
      case SELECT_HEX: for (Hex h : d.hexes) l.add(new Option("Choose " + h, new Action(Action.Type.SELECT_HEX, h.toString()))); break;
      default: break;
    }
    return l;
  }

  static String name(Game g, Piece p) { return p.isLeader() ? "Leader " + Text.EN.piece(g, p) : p.type.displayName() + " (" + p.blocks + ")"; }

  // ------------------------------------------------------------------ the reply

  /** The next step of a plan for the decision in hand. */
  public static final class Step {
    /** The action to play, or null when the plan cannot go on (see {@link #problem}) or the decision is the player's. */
    public final Action action;
    /** The plan's first line was used up by this step. */
    public final boolean consumed;
    /** Why the plan stops here, or null. */
    public final String problem;
    Step(Action a, boolean consumed, String problem) { action = a; this.consumed = consumed; this.problem = problem; }
  }

  private static final Pattern HEX = Pattern.compile("(\\d+)\\s*,\\s*(\\d+)");

  /** The action for the decision in hand from the plan's next line ({@code line} may be null when the plan is used up). */
  public static Step step(Game g, String line) {
    Decision d = g.decision();
    if (d == null || !PLAN_KINDS.contains(d.kind)) return new Step(null, false, null);
    String verb = line == null ? "" : line.trim().split("\\s+")[0].toUpperCase(Locale.ROOT);
    List<Hex> hexes = new ArrayList<>(); if (line != null) { Matcher m = HEX.matcher(line); while (m.find()) hexes.add(Board.hex(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)))); }
    boolean leader = line != null && line.toLowerCase(Locale.ROOT).contains("leader");
    switch (d.kind) {
      case PLAY_CARD: {
        if (!verb.equals("CARD")) return new Step(null, false, "a card is to be played, but the next step is: " + (line == null ? "(none)" : line));
        String want = line.trim().substring(4).trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9éè ]", " ").replaceAll("\\s+", " ").trim();
        for (Card c : d.cards) if (c.title.toLowerCase(Locale.ROOT).equals(want) || c.name().toLowerCase(Locale.ROOT).replace('_', ' ').equals(want)) return new Step(new Action(Action.Type.PLAY_CARD, c.name()), true, null);
        for (Card c : d.cards) if (!want.isEmpty() && c.title.toLowerCase(Locale.ROOT).contains(want)) return new Step(new Action(Action.Type.PLAY_CARD, c.name()), true, null);
        return new Step(null, false, "no card in your hand matches: " + line);
      }
      case ORDER_SECTION: {
        if (!verb.equals("SECTION")) return new Step(null, false, "a section is to be chosen, but the next step is: " + (line == null ? "(none)" : line));
        for (String o : d.options) if (line.toUpperCase(Locale.ROOT).contains(o.toUpperCase(Locale.ROOT))) return new Step(new Action(Action.Type.ORDER_SECTION, o), true, null);
        return new Step(null, false, "no such section: " + line);
      }
      case ORDER: {
        if (!verb.equals("ORDER")) return new Step(new Action(Action.Type.ORDERS_DONE), verb.equals("DONE"), null);
        if (hexes.isEmpty()) return new Step(null, false, "no hex in: " + line);
        Piece p = pick(g, d.pieces, hexes.get(0), leader);
        if (p == null) return new Step(null, false, "nothing of yours to order at " + hexes.get(0));
        boolean unsq = line.toLowerCase(Locale.ROOT).contains("unsquare") || line.toLowerCase(Locale.ROOT).contains("leave");
        return new Step(unsq ? new Action(Action.Type.ORDER, String.valueOf(p.id), "unsquare") : new Action(Action.Type.ORDER, String.valueOf(p.id)), true, null);
      }
      case MOVE: {
        if (!verb.equals("MOVE")) return new Step(new Action(Action.Type.MOVES_DONE), verb.equals("DONE"), null);
        if (hexes.size() < 2) return new Step(null, false, "a move needs two hexes: " + line);
        Piece p = pick(g, d.pieces, hexes.get(0), leader);
        if (p == null) return new Step(null, false, "nothing of yours ordered to move at " + hexes.get(0));
        if (hexes.get(0).equals(hexes.get(1))) return new Step(null, true, null);   // "move" in place: nothing to do
        if (!g.reachable(p).containsKey(hexes.get(1))) return new Step(null, false, name(g, p) + " at " + hexes.get(0) + " cannot reach " + hexes.get(1));
        Hex t = hexes.get(1);
        return new Step(new Action(Action.Type.MOVE, String.valueOf(p.id), t.c + "," + t.r), true, null);
      }
      case COMBAT: {
        if (!verb.equals("ATTACK")) return new Step(new Action(Action.Type.COMBAT_DONE), verb.equals("DONE"), null);
        if (hexes.size() < 2) return new Step(null, false, "an attack needs two hexes: " + line);
        Piece p = pick(g, d.pieces, hexes.get(0), leader);
        if (p == null) return new Step(null, false, "nothing of yours may battle from " + hexes.get(0));
        if (!Combat.targets(g, p).contains(hexes.get(1))) return new Step(null, false, name(g, p) + " at " + hexes.get(0) + " cannot battle " + hexes.get(1));
        return new Step(new Action(Action.Type.ATTACK, String.valueOf(p.id), hexes.get(1).toString()), true, null);
      }
      default: return new Step(null, false, null);
    }
  }

  /** The PLAN line that plays an action (the inverse of {@link #step}), or null for an action a plan does not cover. */
  public static String line(Game g, Action a) {
    switch (a.type) {
      case PLAY_CARD: return "CARD " + Card.valueOf(a.arg(0)).title;
      case ORDER_SECTION: return "SECTION " + a.arg(0);
      case ORDER: { Piece p = g.piece(a.intArg(0)); return "ORDER " + p.hex + (p.isLeader() ? " leader" : "") + (a.args.size() > 1 ? " unsquare" : ""); }
      case MOVE: { Piece p = g.piece(a.intArg(0)); return "MOVE " + p.hex + " -> " + a.arg(1) + (p.isLeader() ? " leader" : ""); }
      case ATTACK: { Piece p = g.piece(a.intArg(0)); return "ATTACK " + p.hex + " -> " + a.arg(1) + (p.isLeader() ? " leader" : ""); }
      case ORDERS_DONE: case MOVES_DONE: case COMBAT_DONE: return "DONE";
      default: return null;
    }
  }

  /** The piece of the decision's list at {@code h}: the unit, or the leader when asked for (or when it is alone). */
  static Piece pick(Game g, List<Integer> ids, Hex h, boolean leader) {
    Piece unit = null, ld = null;
    for (int id : ids) { Piece p = g.piece(id); if (!h.equals(p.hex)) continue; if (p.isLeader()) ld = p; else unit = p; }
    return leader ? (ld != null ? ld : unit) : (unit != null ? unit : ld);
  }

  static String resource(String path) {
    try (InputStream in = AiText.class.getClassLoader().getResourceAsStream(path)) {
      if (in == null) return "";
      ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
      while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
      return new String(o.toByteArray(), StandardCharsets.UTF_8);
    } catch (IOException e) { return ""; }
  }
}

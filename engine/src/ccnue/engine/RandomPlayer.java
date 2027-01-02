// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import java.util.*;

/** Plays a uniformly random legal action. Used for soak tests, screenshots and as a placeholder opponent. */
public final class RandomPlayer {
  private RandomPlayer() {}
  public static void step(Game g, Random r) { g.apply(choose(g, r)); }

  /** A random legal action for the current decision. */
  /** Spare orders in random play (LATE_ORDERS): off by default, so seeded games stay as they were; the fuzzer turns it on
   *  with -Dccnue.randomLate=true. */
  static final boolean LATE = Boolean.getBoolean("ccnue.randomLate");
  /** EPIC_ONEPASS: a section for card c added to the action (most of the time), when it needs one. */
  static Action withSection(Game g, Random r, Action a, Card c) {
    List<Board.Flank> f = g.epicSectionChoices(c);
    if (!f.isEmpty() && r.nextInt(4) != 0) a.args.add("SEC:" + f.get(r.nextInt(f.size())).name());
    return a;
  }
  public static Action choose(Game g, Random r) {
    Decision d = g.decision();
    Action a;
    if (LATE && (d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) && r.nextInt(8) == 0) {
      List<Integer> on = g.lateOrderable(), off = g.lateUnorderable();
      if (!on.isEmpty() && (off.isEmpty() || r.nextBoolean())) return new Action(Action.Type.ORDER, String.valueOf(on.get(r.nextInt(on.size()))));
      if (!off.isEmpty() && r.nextBoolean()) return new Action(Action.Type.UNORDER, String.valueOf(off.get(r.nextInt(off.size()))));
      if (d.kind == Decision.Kind.COMBAT) for (Piece p : g.own(g.active())) if (g.lateMovable(p)) return new Action(Action.Type.MOVE, String.valueOf(p.id), "reopen");
    }
    switch (d.kind) {
      case PLAY_CARD: {
        if (g.epicOnePass()) {   // EPIC_ONEPASS: sometimes the Courier Rack card first; a section given with the card
          List<Card> rf = g.rackFirstChoices();
          if (!rf.isEmpty() && r.nextInt(3) == 0) { Card c = rf.get(r.nextInt(rf.size())); a = withSection(g, r, new Action(Action.Type.PLAY_CARD, c.name(), "RACK"), c); break; }
          Card c = d.cards.get(r.nextInt(d.cards.size()));
          a = withSection(g, r, new Action(Action.Type.PLAY_CARD, c.name()), c); break;
        }
        a = new Action(Action.Type.PLAY_CARD, d.cards.get(r.nextInt(d.cards.size())).name()); break;
      }
      case ORDER: {
        List<Integer> cand = new ArrayList<>();
        for (int id : d.pieces) if (!g.piece(id).ordered) cand.add(id);
        if (cand.isEmpty() || d.max == 0 || r.nextInt(5) == 0) a = new Action(Action.Type.ORDERS_DONE);
        else {
          int id = cand.get(r.nextInt(cand.size())); Piece p = g.piece(id);
          a = p.inSquare() && r.nextBoolean() && !g.adjacentEnemyCavalry(p.hex, p.side) ? new Action(Action.Type.ORDER, String.valueOf(id), "unsquare") : new Action(Action.Type.ORDER, String.valueOf(id));
        }
        break;
      }
      case ORDER_SECTION: a = new Action(Action.Type.ORDER_SECTION, d.options.get(r.nextInt(d.options.size()))); break;
      case MOVE: {
        List<int[]> opts = new ArrayList<>();
        for (int id : d.pieces) for (Hex h : g.reachable(g.piece(id)).keySet()) opts.add(new int[] { id, h.c, h.r });
        if (opts.isEmpty() || r.nextInt(6) == 0) a = new Action(Action.Type.MOVES_DONE);
        else { int[] o = opts.get(r.nextInt(opts.size())); a = new Action(Action.Type.MOVE, String.valueOf(o[0]), o[1] + "," + o[2]); }
        break;
      }
      case COMBAT: {
        List<Integer> can = new ArrayList<>(); for (int id : d.pieces) { Piece x = g.piece(id); if (x != null && !x.gone && !Combat.targets(g, x).isEmpty()) can.add(id); }   // (only a unit with a target: an older game's list can hold one that has left)
        if (can.isEmpty() || r.nextInt(8) == 0) { a = new Action(Action.Type.COMBAT_DONE); break; }
        Piece p = g.piece(can.get(r.nextInt(can.size())));
        List<Hex> t = Combat.targets(g, p);
        Hex h = t.get(r.nextInt(t.size()));
        List<String> args = new ArrayList<>(Arrays.asList(String.valueOf(p.id), h.toString()));
        for (int id : Combat.combinedArmsCandidates(g, p, h)) if (r.nextBoolean()) args.add(String.valueOf(id));
        if (Board.distance(p.hex, h) > 1) {
          List<Integer> gb = Combat.grandBatteryCandidates(g, p, h); List<Integer> pick = new ArrayList<>();
          for (int id : gb) if (r.nextBoolean()) pick.add(id);
          if (!pick.isEmpty() && Combat.validGrandBattery(g, p, h, pick)) for (int id : pick) args.add(String.valueOf(id));
        }
        a = new Action(Action.Type.ATTACK, args.toArray(new String[0]));
        break;
      }
      case RESPOND: a = new Action(Action.Type.RESPOND, d.options.get(r.nextInt(d.options.size()))); break;
      case LEADER_CHECK: a = new Action(Action.Type.RESPOND, "LEADER_CHECK"); break;
      case BATTLE_BACK: a = new Action(Action.Type.RESPOND, d.options.get(r.nextInt(d.options.size()))); break;
      case IGNORE_FLAGS: {
        if (d.options.contains("SQUARE")) {   // a square: ignore what it may (a block a flag for the rest), or Hold the Line Leader
          int free = 0; for (String o : d.options) if (o.startsWith("NORMAL:")) free = Integer.parseInt(o.substring(7));
          boolean htl = d.options.contains("HOLD_THE_LINE_LEADER"), coup = false; for (String o : d.options) if (o.startsWith("HOLD_THE_LINE_COUP")) coup = true;
          if ((htl || coup) && r.nextBoolean()) a = coup && (!htl || r.nextBoolean()) ? new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "COUP") : new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "HTL");
          else { int iw = 0; for (String o : d.options) if (o.startsWith("IW:")) iw = Integer.parseInt(o.substring(3));   // IW_SQUARE: Iron Will counters too
            a = new Action(Action.Type.IGNORE_FLAGS, String.valueOf(free + (iw > 0 ? r.nextInt(iw + 1) : 0))); }
          break;
        }
        boolean coup = false; for (String o : d.options) if (o.startsWith("HOLD_THE_LINE_COUP")) coup = true;
        int n = r.nextInt(d.max + 1);
        a = coup && n == d.max && r.nextBoolean() ? new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n), "COUP") : new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n));
        break;
      }
      case RETREAT: a = new Action(Action.Type.RETREAT, d.hexes.get(r.nextInt(d.hexes.size())).toString()); break;
      case LEADER_RETREAT: {
        List<String> o = new ArrayList<>(); for (Hex h : d.hexes) o.add(h.toString()); o.addAll(d.options);
        a = new Action(Action.Type.LEADER_RETREAT, o.get(r.nextInt(o.size()))); break;
      }
      case ADVANCE: a = d.canDecline && r.nextInt(3) == 0 ? new Action(Action.Type.DECLINE) : new Action(Action.Type.ADVANCE, d.hexes.get(r.nextInt(d.hexes.size())).toString()); break;
      case BONUS_ATTACK: {
        if (r.nextInt(3) == 0) { a = new Action(Action.Type.DECLINE); break; }
        Hex h = d.hexes.get(r.nextInt(d.hexes.size()));
        List<String> args = new ArrayList<>(); args.add(h.toString());
        for (int id : Combat.combinedArmsCandidates(g, g.piece(d.pieces.get(0)), h)) if (r.nextBoolean()) args.add(String.valueOf(id));
        a = new Action(Action.Type.BONUS_ATTACK, args.toArray(new String[0])); break;
      }
      case CHOOSE_CARD: {
        if (d.cards.isEmpty() && d.canDecline) { a = new Action(Action.Type.DECLINE); break; }   // a commander with nothing he may play
        Card c = d.cards.get(r.nextInt(d.cards.size()));
        a = g.epicOnePass() && d.msg != null && ("prompt.rackCard".equals(d.msg.key) || d.msg.key.startsWith("prompt.gbOwn")) ? withSection(g, r, new Action(Action.Type.CHOOSE_CARD, c.name()), c) : new Action(Action.Type.CHOOSE_CARD, c.name());
        break;
      }
      case ASSIGN: a = new Action(Action.Type.ASSIGN, d.options.get(r.nextInt(d.options.size()))); break;
      case SELECT_PIECE: a = (d.canDecline && r.nextInt(4) == 0) || d.pieces.isEmpty() ? new Action(Action.Type.DECLINE) : new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(r.nextInt(d.pieces.size())))); break;
      case SELECT_HEX: a = new Action(Action.Type.SELECT_HEX, d.hexes.get(r.nextInt(d.hexes.size())).toString()); break;
      default: throw new IllegalStateException("No action for " + d);
    }
    return a;
  }

}

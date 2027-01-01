// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * The solo role (Mark, 18 Dec 2026): a person takes one seat of a multiplayer EPIC or Grand Battle game, bots play his
 * fellow commanders (together, never seeing his own Tactician cards) and the whole other side. Played here as the module
 * plays it: the fellow commanders choose on a copy with the person's cards hidden ({@link GameCopy#hideSeats}) and their
 * actions are applied to the game; the "person" is another set of seat bots that leaves the fellow commanders' seats
 * alone, and ends a movement or battle phase only once the fellow commanders are done (as the module holds his Done).
 * Checks: every game finishes or reaches the step cap without a stall, the fellow commanders never move or battle with
 * the person's units nor answer his seat's decisions, the person's seat takes part, and the firewall holds (the fellow
 * commanders choose the same whatever cards the person holds).
 */
public class SoloRoleTest {
  public static void main(String[] a) {
    int games = a.length > 0 ? Integer.parseInt(a[0]) : 12, foeRefused = 0, bad = 0, peekChecks = 0, mateActs = 0, personActs = 0;
    List<String> texts = new ArrayList<>();
    for (String t : Scenario.builtIn()) { String c = Scenario.parse(t).code; if (c.matches("EPIC0[1-6]|EPIC21|GB0[1-3]")) texts.add(t); }
    int[] counts = { 4, 6, 8 };
    for (int n = 0; n < games; n++) {
      String text = texts.get(n % texts.size()); Scenario sc = Scenario.parse(text);
      int players = counts[n % counts.length];
      Random pick = new Random(1000 + n);
      Set<String> opts = new LinkedHashSet<>(Arrays.asList("DECK:GMT90", "PLAYERS:" + players));
      Game g = new Game(sc, new Random(n)); g.start(opts);
      if (g.players() != players) continue;
      Side me = pick.nextBoolean() ? Side.TOP : Side.BOTTOM;
      List<String> seats = g.seats(me); String seat = seats.get(pick.nextInt(seats.size()));
      Set<String> mine = new HashSet<>(Collections.singleton(seat));
      Set<String> theirs = new HashSet<>(seats); theirs.removeAll(mine);
      HeuristicBot foe = new HeuristicBot(); Random fr = new Random(7 + n);
      int steps = 0, stalls = 0; String why = null;
      try (SeatBots mates = new SeatBots(11 + n, 1); SeatBots person = new SeatBots(13 + n, 1)) {
        mates.only = me; mates.leave.addAll(mine);
        person.only = me; person.leave.addAll(theirs);
        while (g.phase() != Game.Phase.OVER && steps < 20000 && why == null) {
          steps++;
          Decision d = g.decision(); Side side = d.side == null ? g.active() : d.side;
          if (side != me) {
            Action x = null; try { x = SeatBots.withSeat(d, foe.choose(g, fr)); } catch (RuntimeException e) { }
            try { g.apply(x == null ? RandomPlayer.choose(g, fr) : x); } catch (RuntimeException e) { foeRefused++; System.out.println(sc.code + " " + players + "p foe refused at " + d.kind + " seat " + g.seatNow() + ": " + (x == null ? null : x.encode()) + " options " + d.options); g.apply(RandomPlayer.choose(g, fr)); }
            continue;
          }
          int h = g.historySize();
          // the fellow commanders: on a copy, with the person's cards hidden
          Game view = GameCopy.copyable(g) ? GameCopy.copy(g, new Random(0)) : Game.replay(sc, g.encodedHistory());
          GameCopy.hideSeats(view, me, mine, new Random(h));
          if (peekChecks < 60 && h % 7 == 0 && !hidden(g, me, mine).isEmpty()) {   // the firewall: other cards in the person's hand, same choice
            peekChecks++;
            Game alt = GameCopy.copyable(g) ? GameCopy.copy(g, new Random(0)) : Game.replay(sc, g.encodedHistory());
            swapHeld(alt, me, mine, new Random(h * 31L));
            GameCopy.hideSeats(alt, me, mine, new Random(h));
            Game v2 = GameCopy.copyable(g) ? GameCopy.copy(g, new Random(0)) : Game.replay(sc, g.encodedHistory());
            GameCopy.hideSeats(v2, me, mine, new Random(h));
            List<Action> x1, x2;
            try (SeatBots m1 = fresh(me, mine, n); SeatBots m2 = fresh(me, mine, n)) { x1 = m1.stepActions(v2); x2 = m2.stepActions(alt); }
            if (!enc(x1).equals(enc(x2))) { bad++; System.out.println(sc.code + " " + players + "p step " + h + ": fellow commanders chose differently with other cards in the person's hand: " + enc(x1) + " v " + enc(x2)); }
          }
          List<Action> l = mates.stepActions(view);
          if (!mates.waiting && !l.isEmpty()) {
            for (Action x : l) {
              String s = actorSeat(g, x);
              if (s != null && mine.contains(s)) { bad++; why = "fellow commander acted for the person: " + x.encode(); break; }
              try { g.apply(x); mateActs++; } catch (RuntimeException e) { break; }   // stale on the game: they think again
            }
            continue;
          }
          // the person's turn (his seat, his units, or his answer)
          person.step(g);
          if (g.historySize() > h) { personActs++; stalls = 0; continue; }
          if (person.waiting && (d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT)) {   // both done: he presses Done
            g.apply(new Action(d.kind == Decision.Kind.MOVE ? Action.Type.MOVES_DONE : Action.Type.COMBAT_DONE)); personActs++; continue;
          }
          if (person.waiting && d.kind == Decision.Kind.RESPOND) {   // both pass: he answers for the side
            String o = null; for (String x : d.options) if (!x.contains("@")) { o = x; break; }
            g.apply(new Action(Action.Type.RESPOND, o == null ? d.options.get(0) : o)); personActs++; continue;
          }
          if (++stalls > 3) why = "stall at " + d.kind + " seat " + g.seatNow() + " (person " + seat + ")";
        }
      }
      if (why != null) { bad++; System.out.println(sc.code + " " + players + "p " + me + " " + seat + ": " + why); }
      else System.out.println(sc.code + " " + players + "p " + me + " " + seat + ": " + (g.phase() == Game.Phase.OVER ? "over" : "cap") + " after " + steps + " steps");
    }
    if (personActs == 0 || mateActs == 0) { bad++; System.out.println("no actions: person " + personActs + ", fellow commanders " + mateActs); }
    if (peekChecks == 0) { bad++; System.out.println("no firewall checks made"); }
    System.out.println("solo role: other side refused " + foeRefused + ", person acted " + personActs + ", fellow commanders " + mateActs + ", firewall checks " + peekChecks + ", problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
  static SeatBots fresh(Side me, Set<String> mine, int n) { SeatBots b = new SeatBots(11 + n, 1); b.only = me; b.leave.addAll(mine); return b; }
  static List<Tactician> hidden(Game g, Side s, Set<String> seats) {
    List<Tactician> l = new ArrayList<>(); List<Tactician> h = g.tacHands.get(s); List<String> o = g.tacOwner.get(s);
    for (int i = 0; i < h.size(); i++) if (seats.contains(o.get(i))) l.add(h.get(i));
    return l;
  }
  /** The person's Tactician cards swapped for others from the deck (same seats). */
  static void swapHeld(Game g, Side s, Set<String> seats, Random r) {
    List<Tactician> h = g.tacHands.get(s); List<String> o = g.tacOwner.get(s);
    for (int i = 0; i < h.size(); i++) if (seats.contains(o.get(i)) && !g.tacDeck.isEmpty()) {
      int k = r.nextInt(g.tacDeck.size()); Tactician t = g.tacDeck.get(k); g.tacDeck.set(k, h.get(i)); h.set(i, t);
    }
  }
  /** The seat a move or battle is made by (null for other actions). */
  static String actorSeat(Game g, Action x) {
    if (x.type != Action.Type.MOVE && x.type != Action.Type.ATTACK) return null;
    try { Piece p = g.piece(Integer.parseInt(x.arg(0))); return p == null ? null : g.seatOfPiece(p); } catch (RuntimeException e) { return null; }
  }
  static List<String> enc(List<Action> l) { List<String> o = new ArrayList<>(); for (Action x : l) o.add(x.encode()); return o; }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * The computer opponent never uses what its seat cannot see (an independent review, 6 Nov 2026: no-peeking was a
 * convention, with no test). In positions from real play, the cards the deciding side cannot see (the other side's
 * Command and Tactician hands, and the order of both decks) are swapped with others from the same unseen pool, and
 * both bots, given the same Random, must choose exactly the same action. Also two-player Community Grand Battles (both
 * formats), with the turn plan's own decisions. Run: java -cp <classes> ccnue.engine.NoPeekTest (ALL OK).
 */
public final class NoPeekTest {
  public static void main(String[] a) {
    String[] codes = { "B001", "B003", "R203", "A302" };
    int checked = 0, fails = 0, seeingChecked = 0, seeingDiffers = 0;
    for (String code : codes) {
      Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals(code)) sc = q; }
      Game g = new Game(sc, new Random(code.hashCode())); g.start(new LinkedHashSet<>(Arrays.asList("DECK:GMT90")));
      Random r = new Random(5); int steps = 0, here = 0;
      while (g.phase() != Game.Phase.OVER && steps < 3000 && here < 12) {
        Decision d = g.decision();
        if (d != null && GameCopy.copyable(g) && LookaheadBot.searchable(g, d) && steps % 9 == 0) {
          Game base = GameCopy.copy(g, new Random(1)), other = GameCopy.copy(g, new Random(1));
          swapHidden(other, d.side, new Random(steps));
          if (!sameHidden(base, other, d.side)) {
            for (int b = 0; b < 3; b++) {   // the choice and its reason: the look-ahead's reason carries its scores, which move with anything it saw
              HeuristicBot hx = new HeuristicBot(), hy = new HeuristicBot(); LookaheadBot lx = new LookaheadBot(), ly = new LookaheadBot();
              Ismcts mx = new Ismcts(), my = new Ismcts(); mx.iters = my.iters = 60;   // the tree search (bot thread, 11 Dec 2026)
              Action x = b == 0 ? hx.choose(base, new Random(99)) : b == 1 ? lx.choose(base, new Random(99)) : mx.choose(base, new Random(99));
              Action y = b == 0 ? hy.choose(other, new Random(99)) : b == 1 ? ly.choose(other, new Random(99)) : my.choose(other, new Random(99));
              String wx = b == 0 ? hx.reason() : b == 1 ? lx.reason() : mx.reason(), wy = b == 0 ? hy.reason() : b == 1 ? ly.reason() : my.reason();
              checked++;
              if (!x.core().equals(y.core()) || !wx.equals(wy)) { fails++; System.out.println("FAIL  " + code + " step " + steps + " " + (b == 0 ? "HeuristicBot" : b == 1 ? "LookaheadBot" : "Ismcts") + ": " + x.core() + " (" + wx + ") vs " + y.core() + " (" + wy + ") at " + d.kind); }
            }
            // the all-seeing development bot does use the other hand: its scores move with it (shows the test can fail)
            LookaheadBot ax = LookaheadBot.allSeeing(0, null), ay = LookaheadBot.allSeeing(0, null);
            ax.choose(base, new Random(99)); ay.choose(other, new Random(99)); seeingChecked++;
            if (!ax.reason().equals(ay.reason())) seeingDiffers++;
            here++;
          }
        }
        try { g.apply(RandomPlayer.choose(g, r)); } catch (RuntimeException e) { }
        steps++;
      }
    }
    // two-player Community Grand Battles (GbPlan, 11 Nov 2026): the turn plan's decisions (hand card, rack card, boards,
    // a Tactic card's section) and others, on both of McGilchrist's boards and GG's sections; the look-ahead plays these
    // as the heuristic bot does, and both are checked
    int gbChecked = 0, gbPlan = 0;
    for (String code : new String[] { "GB01", "GB02", "GX01", "GX02" }) for (String fmt : new String[] { "MCG", "GG" }) {
      Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals(code)) sc = q; }
      Game g = new Game(sc, new Random((code + fmt).hashCode())); g.start(new LinkedHashSet<>(Arrays.asList("PLAYERS:2", "GBP:" + fmt)));
      Random r = new Random(5); int steps = 0, here = 0; HeuristicBot driver = new HeuristicBot();
      while (g.phase() != Game.Phase.OVER && steps < 4000 && here < 16) {
        Decision d = g.decision();
        String key = d == null || d.msg == null ? "" : d.msg.key;
        boolean planned = d != null && (d.kind == Decision.Kind.PLAY_CARD || key.equals("prompt.rackCard") || key.startsWith("prompt.mcgBoard") || key.equals("prompt.epicSection"));
        if (d != null && GameCopy.copyable(g) && (planned || steps % 11 == 0)) {
          Game base = GameCopy.copy(g, new Random(1)), other = GameCopy.copy(g, new Random(1));
          swapHidden(other, d.side, new Random(steps));
          if (!sameHidden(base, other, d.side)) {
            for (int b = 0; b < 2; b++) {
              HeuristicBot hx = new HeuristicBot(), hy = new HeuristicBot(); LookaheadBot lx = new LookaheadBot(), ly = new LookaheadBot();
              Action x = b == 0 ? hx.choose(base, new Random(99)) : lx.choose(base, new Random(99));
              Action y = b == 0 ? hy.choose(other, new Random(99)) : ly.choose(other, new Random(99));
              String wx = b == 0 ? hx.reason() : lx.reason(), wy = b == 0 ? hy.reason() : ly.reason();
              checked++; gbChecked++; if (planned) gbPlan++;
              if (!x.core().equals(y.core()) || !wx.equals(wy)) { fails++; System.out.println("FAIL  " + code + " " + fmt + " step " + steps + " " + (b == 0 ? "HeuristicBot" : "LookaheadBot") + ": " + x.core() + " (" + wx + ") vs " + y.core() + " (" + wy + ") at " + d.kind); }
            }
            here++;
          }
        }
        // half the moves by the bot, so the positions reached are ones it plays into
        try { g.apply(steps % 2 == 0 ? driver.choose(g, r) : RandomPlayer.choose(g, r)); } catch (RuntimeException e) { }
        steps++;
      }
    }
    // sides firewalled (Mark, 18 Dec 2026: "Bots on opposite sides are firewalled and can't cooperate"): the tree search on
    // two-player Grand Battle boards (0.1.409), and the per-commander bots of a 6-player Epic side (SeatBots)
    int gbSearch = 0, seatChecked = 0;
    for (String code : new String[] { "MD06", "GB01" }) {
      Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals(code)) sc = q; }
      Game g = new Game(sc, new Random(code.hashCode())); g.start(new LinkedHashSet<>(Arrays.asList("PLAYERS:2")));
      Random r = new Random(5); int steps = 0, here = 0; HeuristicBot driver = new HeuristicBot();
      while (g.phase() != Game.Phase.OVER && steps < 3000 && here < 6) {
        Decision d = g.decision();
        if (d != null && GameCopy.copyable(g) && steps % 13 == 0) {
          Ismcts probe = new Ismcts(); probe.grand = true;
          if (probe.searchable(g, d)) {
            Game base = GameCopy.copy(g, new Random(1)), other = GameCopy.copy(g, new Random(1));
            swapHidden(other, d.side, new Random(steps));
            if (!sameHidden(base, other, d.side)) {
              Ismcts mx = new Ismcts(), my = new Ismcts(); mx.grand = my.grand = true; mx.iters = my.iters = 40;
              Action x = mx.choose(base, new Random(99)), y = my.choose(other, new Random(99));
              checked++; gbSearch++; here++;
              if (!x.core().equals(y.core()) || !mx.reason().equals(my.reason())) { fails++; System.out.println("FAIL  " + code + " step " + steps + " Ismcts (Grand Battle): " + x.core() + " vs " + y.core() + " at " + d.kind); }
            }
          }
        }
        try { g.apply(steps % 2 == 0 ? driver.choose(g, r) : RandomPlayer.choose(g, r)); } catch (RuntimeException e) { }
        steps++;
      }
    }
    {
      Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals("EPIC21")) sc = q; }
      Game g = new Game(sc, new Random(21)); g.start(new LinkedHashSet<>(Arrays.asList("DECK:GMT90", "PLAYERS:6")));
      Random r = new Random(5); int steps = 0, here = 0; HeuristicBot driver = new HeuristicBot();
      while (g.phase() != Game.Phase.OVER && steps < 6000 && here < 20) {
        Decision d = g.decision();
        if (d != null && d.side != null && GameCopy.copyable(g) && steps % 7 == 0) {
          Game base = GameCopy.copy(g, new Random(1)), other = GameCopy.copy(g, new Random(1));
          swapHidden(other, d.side, new Random(steps));
          if (!sameHidden(base, other, d.side)) {
            List<String> x = new ArrayList<>(), y = new ArrayList<>();
            try (SeatBots sx = new SeatBots(7, 1); SeatBots sy = new SeatBots(7, 1)) {
              sx.only = sy.only = d.side;
              for (Action c : sx.stepActions(base)) x.add(c.core());
              for (Action c : sy.stepActions(other)) y.add(c.core());
            }
            checked++; seatChecked++; here++;
            if (!x.equals(y)) { fails++; System.out.println("FAIL  EPIC21 6 players step " + steps + " SeatBots: " + x + " vs " + y + " at " + d.kind); }
          }
        }
        try { g.apply(steps % 2 == 0 ? driver.choose(g, r) : RandomPlayer.choose(g, r)); } catch (RuntimeException e) { }
        steps++;
      }
    }
    System.out.println("Grand Battle tree search positions checked: " + gbSearch + "; 6-player per-commander bots: " + seatChecked);
    if (gbSearch == 0 || seatChecked == 0) fails++;
 System.out.println("all-seeing bot: its choice or scores moved with the other hand in " + seeingDiffers + " of " + seeingChecked + " positions");
    if (seeingDiffers == 0) fails++;
    System.out.println("two-player Grand Battle positions checked: " + gbChecked + " (" + gbPlan + " at the turn plan's decisions)");
    if (gbPlan == 0) fails++;
    System.out.println("positions checked (both bots): " + checked + ", different choices: " + fails);
    System.out.println(fails == 0 && checked > 0 ? "ALL OK" : "FAILED");
    if (fails > 0 || checked == 0) System.exit(1);
  }

  /** Swaps the other side's hands with cards from the decks, and reorders the decks: what the side to act cannot see. */
  static void swapHidden(Game g, Side me, Random r) {
    Side o = me.other();
    List<Card> hand = g.hands.get(o);
    for (int i = 0; i < hand.size() && !g.deck.isEmpty(); i++) { int j = r.nextInt(g.deck.size()); Card c = hand.get(i); hand.set(i, g.deck.get(j)); g.deck.set(j, c); }
    Collections.shuffle(g.deck, r);
    List<Tactician> th = g.tacHands.get(o);
    for (int i = 0; i < th.size() && !g.tacDeck.isEmpty(); i++) { int j = r.nextInt(g.tacDeck.size()); Tactician c = th.get(i); th.set(i, g.tacDeck.get(j)); g.tacDeck.set(j, c); }
    Collections.shuffle(g.tacDeck, r);
  }
  static boolean sameHidden(Game x, Game y, Side me) {
    Side o = me.other();
    return x.hands.get(o).equals(y.hands.get(o)) && new ArrayList<>(x.deck).equals(new ArrayList<>(y.deck)) && x.tacHands.get(o).equals(y.tacHands.get(o));
  }
}

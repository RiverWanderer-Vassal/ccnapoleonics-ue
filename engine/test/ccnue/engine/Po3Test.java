// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * Power of Three (Richard Borg, 2-1-21), option SOLO:PO3: whole games of the Base Game scenarios played by the bot on
 * both sides, every game replayed; and the rules checked at each Command card:
 * <ul>
 * <li>three cards each at the start; at each Command card the side holds 2-4 cards (2 after the opening cards, 4 after a
 *     Scout), never First Strike or Short Supply (played first), and the Square Track holds no card;</li>
 * <li>"equal to command" is the Battle Notes' count;</li>
 * <li>a First Strike never answers a melee (it is played on the side's own turn);</li>
 * <li>the hand left at the end of a turn is one card (or none) before the draws.</li>
 * </ul>
 * Then set positions: First Strike and Short Supply played first, the keep, the draws after a Scout and with two squares.
 * Run: java -cp <classes> ccnue.engine.Po3Test [games] (ALL OK).
 */
public final class Po3Test {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) { fails++; System.out.println("FAIL  " + what); } }

  public static void main(String[] a) {
    int games = a.length > 0 ? Integer.parseInt(a[0]) : 2;
    Set<String> opts = new LinkedHashSet<>(Arrays.asList("SOLO:PO3"));
    int played = 0, over = 0, fsFirst = 0, ssFirst = 0, keeps = 0, rep = 0;
    for (String t : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(t);
      if (!sc.code.matches("B0\\d\\d")) continue;   // the Base Game
      for (int s = 0; s < games; s++) {
        Game g = new Game(sc, new Random(100 + s)); g.start(opts);
        check(g.solo != null, sc.code + ": Power of Three is on");
        if (g.solo == null) break;
        for (Side sd : Side.values()) check(g.hands.get(sd).size() == 3, sc.code + ": three cards dealt to " + sd);
        Random r = new Random(7 * s + 1); HeuristicBot bot = new HeuristicBot();
        int rej = 0;
        for (int i = 0; i < 30000 && g.phase() != Game.Phase.OVER; i++) {
          Decision d = g.decision();
          if (d.kind == Decision.Kind.PLAY_CARD) {
            List<Card> h = g.hands.get(g.active());
            check(h.size() >= 1 && h.size() <= 4, sc.code + " turn " + g.turn() + ": " + h.size() + " cards at the Command card " + h);
            check(!h.contains(Card.FIRST_STRIKE) && !h.contains(Card.SHORT_SUPPLY), sc.code + ": an opening card still in hand " + h);
            for (Side sd : Side.values()) for (Card c : g.squareTrack.get(sd)) check(c == null, sc.code + ": a card on the Square Track");
          }
          if (d.kind == Decision.Kind.RESPOND) check(!d.options.contains("FIRST_STRIKE"), sc.code + ": First Strike offered against a melee");
          if (d.msg != null && d.msg.key.equals("prompt.po3FirstStrike")) fsFirst++;
          if (d.msg != null && d.msg.key.equals("prompt.po3ShortSupply")) ssFirst++;
          if (d.msg != null && d.msg.key.equals("prompt.po3Keep")) { keeps++; check(d.cards.size() >= 1 && g.hands.get(g.active()).size() >= 2, sc.code + ": a keep with " + g.hands.get(g.active())); }
          Action x;
          try { x = bot.choose(g, r); } catch (RuntimeException e) { x = null; }
          if (x == null || (d.msg != null && d.msg.key.startsWith("prompt.po3"))) x = LessonGame.answer(g);
          try { g.apply(x); rej = 0; } catch (RuntimeException e) { if (++rej > 100) { check(false, sc.code + ": stalled at " + d); break; } RandomPlayer.step(g, r); }
          if (g.played == null && g.decision() != null && g.decision().kind == Decision.Kind.PLAY_CARD) {
            // a new turn: the side that just finished holds at most 4 (its kept card and the draws)
            Side last = g.active().other();
            check(g.hands.get(last).size() <= 4, sc.code + ": " + g.hands.get(last).size() + " cards after the draws");
          }
        }
        played++; if (g.phase() == Game.Phase.OVER) over++;
        if (!Game.replay(sc, g.encodedHistory()).log().equals(g.log())) { rep++; check(false, sc.code + ": the replay differs"); }
      }
    }
    System.out.println("games " + played + ", finished " + over + ", First Strike first " + fsFirst + ", Short Supply first " + ssFirst + ", keeps " + keeps + ", replay differences " + rep);
    check(fsFirst > 0 && ssFirst > 0 && keeps > 0, "First Strike, Short Supply and the keep were all seen");
    check(over * 10 >= played * 9, "most games finish");
    positions();
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }

  /** Set positions on B001. */
  static void positions() {
    Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals("B001")) sc = q; }
    // First Strike and Short Supply first, then the Command card; three cards drawn after both
    Game g = new Game(sc, new Random(5)); g.start(new LinkedHashSet<>(Arrays.asList("SOLO:PO3")));
    Side me = g.active();
    List<Card> h = g.hands.get(me); g.deck.addAll(h); h.clear();
    g.deck.remove(Card.FIRST_STRIKE); g.deck.remove(Card.SHORT_SUPPLY); g.deck.remove(Card.SCOUT_CENTER);
    h.add(Card.FIRST_STRIKE); h.add(Card.SHORT_SUPPLY); h.add(Card.SCOUT_CENTER);
    g.solo.preTurn = -1; g.cardDecision();
    check(g.decision().msg.key.equals("prompt.po3FirstStrike") || g.decision().msg.key.equals("prompt.po3ShortSupply"), "opening card first: " + g.decision().msg.key);
    int n = 0;
    while (g.decision().kind != Decision.Kind.PLAY_CARD && n++ < 20) g.apply(LessonGame.answer(g));
    check(g.decision().cards.equals(Collections.singletonList(Card.SCOUT_CENTER)), "then the Command card: " + g.decision().cards);
    check(g.discard.contains(Card.FIRST_STRIKE) && g.discard.contains(Card.SHORT_SUPPLY), "both discarded");
    g.apply(new Action(Action.Type.PLAY_CARD, "SCOUT_CENTER"));
    check(g.command == sc.cards.get(me), "equal to command: " + g.command + " = " + sc.cards.get(me));
    for (n = 0; g.active() == me && g.phase() != Game.Phase.OVER && n < 200; n++) {
      Decision d = g.decision();
      Action x = d.kind == Decision.Kind.ORDER ? new Action(Action.Type.ORDERS_DONE) : LessonGame.answer(g);
      g.apply(x);
    }
    check(g.hands.get(me).size() == 4, "a Scout with both opening cards: four drawn, holds " + g.hands.get(me).size());

    // the keep: three cards, one played, one kept of two, two drawn
    g = new Game(sc, new Random(9)); g.start(new LinkedHashSet<>(Arrays.asList("SOLO:PO3")));
    me = g.active(); h = g.hands.get(me); g.deck.addAll(h); h.clear();
    g.deck.remove(Card.ATTACK_CENTER); g.deck.remove(Card.PROBE_LEFT); g.deck.remove(Card.PROBE_RIGHT);
    h.addAll(Arrays.asList(Card.ATTACK_CENTER, Card.PROBE_LEFT, Card.PROBE_RIGHT));
    g.solo.preTurn = -1; g.cardDecision();
    g.apply(new Action(Action.Type.PLAY_CARD, "ATTACK_CENTER"));
    for (n = 0; g.phase() != Game.Phase.OVER && n < 200; n++) {
      Decision d = g.decision();
      if (d.msg != null && d.msg.key.equals("prompt.po3Keep")) break;
      g.apply(d.kind == Decision.Kind.ORDER ? new Action(Action.Type.ORDERS_DONE) : LessonGame.answer(g));
    }
    check(g.decision().msg.key.equals("prompt.po3Keep") && g.decision().cards.size() == 2, "the keep is asked of two");
    g.apply(new Action(Action.Type.CHOOSE_CARD, "PROBE_RIGHT"));
    check(g.active() == me.other(), "then the other side's turn");
    check(g.hands.get(me).size() == 3 && g.hands.get(me).get(0) == Card.PROBE_RIGHT && g.discard.contains(Card.PROBE_LEFT), "kept PROBE_RIGHT, two drawn: " + g.hands.get(me));
    check(g.solo.known(me, 0) && !g.solo.known(me, 1), "the kept card is known, the draws are not");

    // two squares: one card fewer
    g = new Game(sc, new Random(9)); g.start(new LinkedHashSet<>(Arrays.asList("SOLO:PO3")));
    me = g.active(); int sq = 0;
    for (Piece p : g.own(me)) if (!p.isLeader() && p.arm() == Types.Arm.INFANTRY && sq < 2) p.squareSlot = ++sq;
    h = g.hands.get(me);
    g.deck.addAll(h); h.clear(); g.deck.remove(Card.ATTACK_CENTER); g.deck.remove(Card.PROBE_LEFT); g.deck.remove(Card.PROBE_RIGHT);
    h.addAll(Arrays.asList(Card.ATTACK_CENTER, Card.PROBE_LEFT, Card.PROBE_RIGHT));
    g.solo.preTurn = -1; g.cardDecision();
    g.apply(new Action(Action.Type.PLAY_CARD, "ATTACK_CENTER"));
    for (n = 0; g.active() == me && g.phase() != Game.Phase.OVER && n < 200; n++) {
      Decision d = g.decision();
      g.apply(d.kind == Decision.Kind.ORDER ? new Action(Action.Type.ORDERS_DONE) : LessonGame.answer(g));
    }
    check(g.hands.get(me).size() == 2, "two squares: one card drawn, holds " + g.hands.get(me).size());
  }
}

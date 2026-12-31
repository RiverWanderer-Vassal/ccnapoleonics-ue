// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/** Vitoria (S116), FIRST_REDRAW with open hands: a hand with no card allowed for the first turn is shown and drawn again, and
 *  the cards shown go back into the deck; bots play it; a game begun without the option goes on as before. (Hidden hands:
 *  HiddenHandsTest with -Dexclude=...) */
public final class FirstRedrawTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static int cards(Game g) { int n = g.deck.size() + g.discard.size(); for (Side s : Side.values()) n += g.hands.get(s).size(); return n; }

  public static void main(String[] args) {
    String text = null; for (String t : Scenario.builtIn()) if ("S116".equals(Scenario.parse(t).code)) text = t;
    if (text == null) throw new IllegalStateException("no S116");
    Set<Card> real = Scenario.parse(text).firstCardExclude;
    StringBuilder most = new StringBuilder(); for (Card c : Card.values()) if (!c.isHidden() && !c.section) most.append(most.length() > 0 ? "," : "").append(c.name());
    for (Side s : Side.values()) for (Card c : Card.values()) if (!c.isHidden() && c.section && c.ordinal() % 2 == 0 && s == Side.TOP) most.append(",").append(c.name());
    String wide = text.replaceAll("(?m)^firstcard:.*$", "firstcard: exclude=" + most);
    int again = 0, old = 0;
    for (int seed = 0; seed < 60; seed++) for (boolean before : new boolean[] { false, true }) {
      Game g = new Game(Scenario.parse(wide), new Random(seed)); Action st = Game.startAction(new TreeSet<>()); if (before) st.args.removeIf(Game.FIRST_REDRAW::equals);
      int total = cards(g); g.apply(st);
      Set<Card> no = g.scenario.firstCardExclude; HeuristicBot bot = new HeuristicBot(); Random rb = new Random(seed);
      boolean redrawn = false; int asked = 0;
      while (g.decision() != null && g.decision().msg != null && "prompt.firstCard".equals(g.decision().msg.key)) {
        Decision d = g.decision(); asked++;
        check(!d.canDecline && !d.cards.isEmpty() && d.cards.stream().noneMatch(no::contains), "only allowed cards offered");
        if (!g.discard.isEmpty()) { redrawn = true; check(g.discard.size() % g.hands.get(d.side).size() == 0 && cards(g) == total, "whole hands lie shown, no card lost, seed " + seed); }
        g.apply(bot.choose(g, rb));
        check(g.discard.isEmpty() || g.decision().side != d.side, "the cards shown are back in the deck");
      }
      check(cards(g) == total, "no card lost");
      if (before) { check(!redrawn, "a game begun before draws no new hand"); if (asked < 2) old++; } else { check(asked == 2, "both sides choose a first card, seed " + seed); if (redrawn) again++; }
      for (int i = 0; i < 40 && g.phase() != Game.Phase.OVER; i++) g.apply(bot.choose(g, rb));
      Game r = Game.replay(Scenario.parse(wide), new ArrayList<>(g.encodedHistory()));
      check(r.stateDigest().equals(g.stateDigest()), "the replay is the same game, seed " + seed);
    }
    check(again > 5 && old > 5, "hands were drawn again (" + again + ") and, before, not (" + old + ")");
    int n = 0, bad = 0; Scenario s = Scenario.parse(text); Random r = new Random(1); List<Card> deck = new ArrayList<>(new Game(s, r).deck);
    for (; n < 2000000; n++) { boolean all = true; for (int i = 0; i < 5; i++) { Collections.swap(deck, i, i + r.nextInt(deck.size() - i)); if (!real.contains(deck.get(i))) { all = false; break; } } if (all) bad++; }
    System.out.println("hands of 5 with no allowed card: about 1 in " + (bad == 0 ? "?" : n / bad) + "; " + again + " redraws tested");
    System.out.println(fail == 0 ? "FirstRedrawTest ALL OK (" + pass + ")" : "FirstRedrawTest FAILURES: " + fail);
  }
}

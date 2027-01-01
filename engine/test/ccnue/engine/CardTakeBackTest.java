// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/** Back takes back a Command card play with Touch move off (core v0.234.0, standard "Back and Reset take back a card
 *  play"; Mark, 1 Jan 2027, 11:35): in the Base, Epic, Grand Battle and Tactician scenarios' opening hands, every play
 *  that draws or shuffles nothing can be undone by its player, and undoing it puts the card back in the hand with the
 *  card play to make again. java -cp <out> ccnue.engine.CardTakeBackTest */
public final class CardTakeBackTest {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) { fails++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) {
    int plays = 0, back = 0, stays = 0;
    for (String t : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(t);
      if (!sc.code.matches("B0\\d\\d|EPIC0\\d|GB0\\d|TC0\\d")) continue;
      for (int seed = 1; seed <= 3; seed++) {
        Game g = new Game(sc, new Random(seed));
        try { g.start(Collections.emptySet()); } catch (Exception e) { continue; }
        Decision d = g.decision(); if (d == null || d.cards == null) continue;
        for (Card c : new ArrayList<>(d.cards)) {
          Game h = Game.replay(sc, g.encodedHistory(), new Random(seed)); int n0 = h.historySize(); Side me = h.active();
          try { h.apply(new Action(Action.Type.PLAY_CARD, c.name())); } catch (Exception e) { continue; }
          plays++;
          int n = h.historySize();
          if (h.stepRevealed(n - 1)) { stays++; continue; }   // it drew or shuffled: it stays (never past a card drawn)
          check(h.undoLimit(me) <= n0, sc.code + " " + c + ": its player may take the play back");
          Game u = Game.replay(sc, h.encodedHistory().subList(0, n0), new Random(seed));
          check(u.hand(me).contains(c) && u.decision() != null && u.decision().cards != null && u.decision().cards.contains(c), sc.code + " " + c + ": taken back, the card is in the hand to play again");
          back++;
        }
      }
    }
    System.out.println(plays + " card plays: " + back + " taken back, " + stays + " stay (a card drawn or a shuffle)");
    check(plays > 200 && back > plays / 2, "enough plays tried");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}

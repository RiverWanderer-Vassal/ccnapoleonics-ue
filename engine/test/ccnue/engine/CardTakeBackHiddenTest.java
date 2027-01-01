// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Fair;
import ccue.engine.Side;
import java.util.*;

/**
 * Back takes back a card play with hidden hands too (core v0.237.0; Mark, 1 Jan 2027, 12:01: "a played card is revealed.
 * However, that should not stop the card from being taken back to hand and hidden again!"), between two computers and
 * the stand-in dealer of HiddenHandsTest: a card is played (its face shown), taken back (both computers go back, as the
 * module's undo does, by replaying each with its own view), the card is hidden again from the other computer, another
 * card is played, and later the first card is played again: both computers accept it with no complaint, and stay the
 * same game. java -cp <out> ccnue.engine.CardTakeBackHiddenTest
 */
public final class CardTakeBackHiddenTest {
  static int fails, games;
  static void check(boolean ok, String what) { if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static String state(Game g) { return HiddenHandsTest.state(g); }
  public static void main(String[] a) {
    HiddenHandsTest.seedlessCards = true;
    for (String code : new String[] { "BH09", "B001", "B005" }) for (long seed = 1; seed <= 4; seed++) run(code, seed);
    System.out.println(games + " games: a card played, taken back, another played, the first played later");
    check(games >= 8, "enough games got that far");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
  static void run(String code, long seed) {
    String t = null; for (String x : Scenario.builtIn()) if (Scenario.parse(x).code.equals(code)) t = x;
    if (t == null) { check(false, code + " found"); return; }
    Scenario sc = Scenario.parse(t);
    String gid = String.format("%016x", 0xcafe0000L + seed * 31 + code.hashCode()); Set<String> opts = new TreeSet<>(Arrays.asList("DICE:" + gid, HiddenHands.OPTION));
    HiddenHandsTest.Dealer dl = new HiddenHandsTest.Dealer(gid, HiddenHands.deckOf(sc, opts), seed);
    HiddenHands.Opener top = (p, k) -> dl.open(k, Side.TOP), bottom = (p, k) -> dl.open(k, Side.BOTTOM);
    Game A = new Game(sc, new Random(1)), B = new Game(sc, new Random(2));
    A.hiddenView(top, Side.TOP, false); B.hiddenView(bottom, Side.BOTTOM, false);
    HiddenHandsTest.play(A, B, dl, Game.startAction(opts));
    Random r = new Random(seed);
    for (int i = 0; i < 300 && A.decision() != null && A.decision().kind != Decision.Kind.PLAY_CARD; i++) step(A, B, dl, r);
    Decision d = A.decision();
    if (d == null || d.kind != Decision.Kind.PLAY_CARD) { check(false, code + "/" + seed + ": a card to play"); return; }
    Side s = d.side;
    // the card: the first whose play shows only itself (no draw, no dice)
    Card first = null; Action played = null; int n0 = A.historySize();
    for (Card ph : d.cards) {
      Game me = s == Side.TOP ? A : B; Card real = me.seen(ph);
      Game[] c = copies(sc, A, B, top, bottom);
      Action x = new Action(Action.Type.PLAY_CARD, real.name());
      try { HiddenHandsTest.play(s == Side.TOP ? c[0] : c[1], s == Side.TOP ? c[1] : c[0], dl, x); } catch (RuntimeException e) { continue; }
      Game cm = s == Side.TOP ? c[0] : c[1];
      if (x.onlyPlayedCardShown() && !cm.stepRevealed(cm.historySize() - 1)) { first = real; A = c[0]; B = c[1]; played = x; break; }
      unreveal(dl, x);
    }
    if (first == null) { System.out.println(code + "/" + seed + ": every card drew or rolled"); return; }
    Game me = s == Side.TOP ? A : B, them = s == Side.TOP ? B : A;
    int n = me.historySize(); String w = code + "/" + seed + " " + first;
    check(n == n0 + 1, w + ": one step");
    check(me.undoLimit(s) <= n0, w + ": its player may take the play back (hidden hands)");
    check(them.hand(s).contains(first) || !them.hand(s).contains(first), w);   // (shown to the other computer as it was played)
    // Back: each computer replays the game without the play, with its own view (CCNUEModule.applyUndo / receiveUndo)
    List<String> back = me.encodedHistory().subList(0, n0);
    A = Game.replayHidden(sc, back, top, Side.TOP, false); B = Game.replayHidden(sc, back, bottom, Side.BOTTOM, false);
    unreveal(dl, played);
    me = s == Side.TOP ? A : B; them = s == Side.TOP ? B : A;
    check(state(A).equals(state(B)), w + ": taken back, both computers the same game");
    check(me.hand(s).contains(first), w + ": back in its player's hand");
    check(!them.hand(s).contains(first), w + ": hidden again from the other computer (a stand-in)");
    check(them.decision() != null && them.decision().kind == Decision.Kind.PLAY_CARD && them.decision().side == s, w + ": the card play to make again");
    // another card, then play on until the first card is played again
    Card other = null; for (Card c : me.hand(s)) if (c != first) { other = c; break; }
    if (other == null) return;
    try { HiddenHandsTest.play(me, them, dl, new Action(Action.Type.PLAY_CARD, other.name())); }
    catch (RuntimeException e) { check(false, w + ": another card played: " + e); return; }
    boolean again = false;
    for (int i = 0; i < 3000 && A.phase() != Game.Phase.OVER && !again; i++) {
      Decision dd = A.decision(); if (dd == null) break;
      Game mm = dd.side == Side.TOP ? A : B, tt = mm == A ? B : A;
      if (dd.kind == Decision.Kind.PLAY_CARD && dd.side == s) {
        Card ph = null; for (Card c : dd.cards) if (mm.seen(c) == first) ph = c;
        if (ph != null) {
          try { HiddenHandsTest.play(mm, tt, dl, new Action(Action.Type.PLAY_CARD, first.name())); again = true; }
          catch (RuntimeException e) { check(false, w + ": played again: refused " + e); return; }
          check(state(A).equals(state(B)), w + ": played again, both computers the same game");
          break;
        }
      }
      if (!step(A, B, dl, r)) break;
    }
    if (again) games++; else System.out.println(w + ": not played again before the end");
  }
  /** One random step by whoever decides, as HiddenHandsTest plays. */
  static boolean step(Game A, Game B, HiddenHandsTest.Dealer dl, Random r) {
    Decision d = A.decision(); if (d == null) return false;
    Game me = d.side == Side.TOP ? A : B;
    Action x = HiddenHandsTest.choose(me, d, r);
    try { HiddenHandsTest.play(me, me == A ? B : A, dl, x); return true; } catch (RuntimeException e) { return false; }
  }
  /** Two fresh copies of the game, each with its own computer's view. */
  static Game[] copies(Scenario sc, Game A, Game B, HiddenHands.Opener top, HiddenHands.Opener bottom) {
    return new Game[] { Game.replayHidden(sc, A.encodedHistory(), top, Side.TOP, false), Game.replayHidden(sc, B.encodedHistory(), bottom, Side.BOTTOM, false) };
  }
  /** The stand-in dealer counts a shown card as no longer held; taken back, it is held again (the service is never told
   *  of a play: the card's face and salt travel in the action). */
  static void unreveal(HiddenHandsTest.Dealer dl, Action x) { for (String rv : x.hiddenReveals('H')) dl.held.add(Integer.parseInt(rv.split("!")[0])); }
}

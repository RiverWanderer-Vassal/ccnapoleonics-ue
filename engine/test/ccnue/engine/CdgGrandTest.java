// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * The CDG Solo System in Grand Battles (eight seats; the CDG EPIC playsheet's La Grande Battles): every Grand Battle
 * played at random in both editions and replayed, checking at every step that
 * <ul>
 * <li>each side has its Commander in Chief's display and its Corps Commanders' display, each mirrored by its hand (the
 *     three Corps Commander seats share the Corps display's cards), and no card is lost or made;</li>
 * <li>each display's second cards follow the Max Hand Size difference with the other side's display of the same kind;</li>
 * <li>a Corps Commander is offered only face-up cards of the Corps display, as its own Fate Die allows, and only the one
 *     the Commander in Chief gave no card plays (one Corps card a turn);</li>
 * <li>squares change the Commander in Chief's display only; both displays are full at each Command card.</li>
 * </ul>
 * Run: java -cp &lt;classes&gt; ccnue.engine.CdgGrandTest [games per scenario] (ALL OK).
 */
public final class CdgGrandTest {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) { fails++; if (fails < 60) System.out.println("FAIL  " + what); } }

  public static void main(String[] a) {
    int games = a.length > 0 ? Integer.parseInt(a[0]) : 2;
    int played = 0, over = 0, corpsPlays = 0, corpsFates = 0, corpsFlips = 0, squares = 0, rep = 0;
    for (String t : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(t);
      if (!sc.code.matches("GB\\d\\d")) continue;
      for (int s = 0; s < games; s++) {
        boolean first = s % 2 == 1;
        Set<String> o = new LinkedHashSet<>(Arrays.asList("SOLO:CDG", "PLAYERS:8")); if (first) o.add("GB1"); if (s % 3 == 2) o.add("DECK:GMT90");
        Game g = new Game(sc, new Random(500 + s)); g.start(o);
        String w0 = sc.code + "#" + s + (first ? " 1st" : "");
        check(Solo.cdg(g) && g.solo.corps != null, w0 + ": CDG with a Corps display");
        if (!Solo.cdg(g) || g.solo.corps == null) continue;
        for (Side sd : Side.values()) {
          int m = 0; for (Board.Flank f : Board.Flank.values()) m = Math.max(m, GrandBattle.notes(g, sd, f).getOrDefault("cards", 0));
          check(g.solo.corps.level.get(sd) == m, w0 + ": " + sd + " Corps Max Hand Size " + g.solo.corps.level.get(sd) + " not " + m);
        }
        int total = total(g);
        Random r = new Random(17 * s + 5);
        int lastTurn = -1, corpsThisTurn = 0, logAt = 0; boolean copied = false;
        for (int i = 0; i < 30000 && g.phase() != Game.Phase.OVER; i++) {
          Decision d = g.decision();
          String where = w0 + " t" + g.turn();
          if (g.turn() != lastTurn) { lastTurn = g.turn(); corpsThisTurn = 0; }
          check(total(g) == total, where + ": cards " + total(g) + " not " + total);
          for (Side sd : Side.values()) {
            for (Solo so : new Solo[] { g.solo, g.solo.corps }) {
              List<Card> fl = new ArrayList<>(); for (Solo.Slotted x : so.flat(sd)) fl.add(x.card);
              check(fl.equals(so.hand(g, sd)), where + ": " + (so.isCorps ? "Corps" : "CIC") + " hand " + so.hand(g, sd) + " is not the display " + fl);
              int diff = so.level.get(sd) - so.level.get(sd.other());
              Set<Integer> want = new TreeSet<>(); for (int k : Solo.extraSlots(Math.max(0, diff))) want.add(k);
              check(want.equals(so.doubled.get(sd)), where + ": " + sd + (so.isCorps ? " Corps" : " CIC") + " second cards " + so.doubled.get(sd) + " for a difference of " + diff);
            }
            check(GrandBattle.hand(g, sd, "L") == GrandBattle.hand(g, sd, "R"), where + ": the Corps Commanders share one display");
          }
          if (d.kind == Decision.Kind.PLAY_CARD && g.played == null) {
            for (Side sd : Side.values()) for (Solo so : new Solo[] { g.solo, g.solo.corps }) for (int k = 0; k < 5; k++)
              check(!so.display.get(sd).get(k).isEmpty() || g.deck.isEmpty(), where + ": " + sd + (so.isCorps ? " Corps" : " CIC") + " slot " + "ABCDE".charAt(k) + " empty at the Command card");
          }
          if (d.msg != null && "prompt.cdgCorpsPlay".equals(d.msg.key)) {
            check(g.cdgCorpsNow(), where + ": the Corps display is in play");
            for (Card c : d.cards) { boolean up = false; for (Solo.Slotted x : g.solo.corps.flat(d.side)) if (x.card == c && x.up) up = true; check(up, where + ": Corps card " + c + " offered face down"); }
            check(!Arrays.asList(g.epicSeat).contains(g.gbSeat), where + ": a Corps Commander with the CIC's card plays from the Corps display");
          }
          if (g.turn() == 6 && !copied && GameCopy.copyable(g)) {   // the game copy (undo, hints) keeps both displays
            copied = true; Game c = GameCopy.copy(g, new Random(0));
            for (Side sd : Side.values()) { List<Card> x = new ArrayList<>(); for (Solo.Slotted y : c.solo.corps.flat(sd)) x.add(y.card); check(x.equals(GrandBattle.hand(g, sd, "C")) && x.equals(GrandBattle.hand(c, sd, "C")), where + ": the copy's Corps display"); }
          }
          if (d.kind == Decision.Kind.RESPOND && g.cdgCorpsNow() && d.options.stream().anyMatch(x -> x.startsWith("CDG_FLIP:"))) corpsFlips++;
          try { RandomPlayer.step(g, r); } catch (RuntimeException e) { check(false, where + ": " + e + " at " + d); e.printStackTrace(); break; }
          List<String> log = g.log();
          for (; logAt < log.size(); logAt++) {
            String l = log.get(logAt);
            if (l.contains("of the Corps Commanders' display.")) { corpsPlays++; corpsThisTurn++; check(corpsThisTurn <= 1, where + ": two Corps display cards in one turn"); }
            if (l.contains("rolls the Fate Die for the Corps Commanders' display")) corpsFates++;
            if (l.contains("Max Hand Size falls")) squares++;
          }
        }
        played++; if (g.phase() == Game.Phase.OVER) over++;
        if (!Game.replay(sc, g.encodedHistory()).log().equals(g.log())) { rep++; check(false, w0 + ": the replay differs"); }
      }
    }
    System.out.println("GB games " + played + ", finished " + over + ", Corps plays " + corpsPlays + ", Corps Fate rolls " + corpsFates + ", Corps turned up " + corpsFlips + ", squares " + squares + ", replay differences " + rep);
    check(played > 0 && corpsPlays > 0 && corpsFates >= corpsPlays, "Corps display cards were played by the Fate Die");
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }

  /** Every Command card: deck, discards, both displays (hands), the cards waiting beside them, the Square Tracks, the
   *  Courier Rack and the cards in play. */
  static int total(Game g) {
    int n = g.deck.size() + g.discard.size() + g.rack.size();
    for (Side s : Side.values()) {
      n += g.hands.get(s).size() + GrandBattle.hand(g, s, "C").size();
      for (Card c : g.squareTrack.get(s)) if (c != null) n++;
      n += g.solo.back.get(s).size() + g.solo.corps.back.get(s).size();
    }
    if (g.solo.extraDrawn != null) n++;
    if (g.played != null && !g.playedDiscarded) n++;
    if (g.epicCards != null && !g.playedDiscarded) for (int i = 1; i < g.epicCards.length; i++) if (g.epicCards[i] != null) n++;
    return n;
  }
}

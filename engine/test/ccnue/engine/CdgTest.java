// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/**
 * The CDG Solo System (option SOLO:CDG): whole games played by the bot on both sides, every game replayed, with the
 * playsheet's rules checked at every step:
 * <ul>
 * <li>each display has its five slots filled at the Command card (a second card where the Command difference asks), the
 *     hand mirrors the display, and no card is lost or made (deck, discards, hands, Square Tracks, rack, play);</li>
 * <li>the second cards follow the Max Hand Size difference by the variable hand size table;</li>
 * <li>the card offered is face up, never First Strike; First Strike answers a melee only when face up;</li>
 * <li>a square lowers its side's Max Hand Size; its dissolving raises it again.</li>
 * </ul>
 * Then set positions: the deal, the Fate Die and the T result's turning up, the Scout's face-up refill, Vitoria's first
 * cards, Medellín's note, Krasnoi's card by the chart. Run: java -cp &lt;classes&gt; ccnue.engine.CdgTest [games] (ALL OK).
 */
public final class CdgTest {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) { fails++; if (fails < 60) System.out.println("FAIL  " + what); } }
  static final Set<String> OPTS = new LinkedHashSet<>(Arrays.asList("SOLO:CDG"));

  public static void main(String[] a) {
    int games = a.length > 0 ? Integer.parseInt(a[0]) : 2;
    String codes = a.length > 1 ? a[1] : "B0\\d\\d|S1\\d\\d|R2\\d\\d|P4\\d\\d|EPIC0[1-5]";
    int played = 0, over = 0, flips = 0, scoutsUp = 0, squares = 0, fsFace = 0, rep = 0, rerolls = 0, forced = 0;
    for (String t : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(t);
      if (!sc.code.matches(codes)) continue;
      for (int s = 0; s < games; s++) {
        Game g = new Game(sc, new Random(300 + s)); g.start(OPTS);
        check(Solo.cdg(g), sc.code + ": CDG is on");
        if (!Solo.cdg(g)) break;
        int total = total(g);
        Random r = new Random(11 * s + 3); HeuristicBot bot = new HeuristicBot();
        int rej = 0, logAt = 0;
        for (int i = 0; i < 40000 && g.phase() != Game.Phase.OVER; i++) {
          Decision d = g.decision();
          String where = sc.code + "#" + s + " t" + g.turn();
          check(total(g) == total, where + ": cards " + total(g) + " not " + total);
          for (Side sd : Side.values()) {
            List<Card> fl = new ArrayList<>(); for (Solo.Slotted x : g.solo.flat(sd)) fl.add(x.card);
            check(fl.equals(g.hands.get(sd)), where + ": hand " + g.hands.get(sd) + " is not the display " + fl);
            int diff = g.solo.level.get(sd) - g.solo.level.get(sd.other());
            Set<Integer> want = new TreeSet<>(); for (int k : Solo.extraSlots(Math.max(0, diff))) want.add(k); want.addAll(g.solo.noteSlots(g, sd));
            check(want.equals(g.solo.doubled.get(sd)), where + ": " + sd + " second cards " + g.solo.doubled.get(sd) + " for a difference of " + diff);
          }
          if (d.kind == Decision.Kind.PLAY_CARD && g.played == null) {
            Side sd = g.active();
            for (int k = 0; k < 5; k++) if (g.solo.display.get(sd).get(k).isEmpty()) {
              check(false, where + ": slot " + "ABCDE".charAt(k) + " empty at the Command card (deck " + g.deck.size() + ")");
              if (System.getProperty("cdg.debug") != null) { List<String> lg = g.log(); for (int q = Math.max(0, lg.size() - 25); q < lg.size(); q++) System.out.println("    " + lg.get(q)); }
            }
            check(!d.cards.isEmpty(), where + ": no card offered");
            for (Card c : d.cards) {
              boolean up = false; for (Solo.Slotted x : g.solo.flat(sd)) if (x.card == c && x.up) up = true;
              check(up, where + ": " + c + " offered face down");
              check(c != Card.FIRST_STRIKE, where + ": First Strike offered on its own turn");
            }
            if (g.solo.forced != null) forced++;
          }
          if (d.kind == Decision.Kind.RESPOND && d.options.contains("FIRST_STRIKE")) { fsFace++; check(g.solo.faceUpFs(d.side) != null, where + ": First Strike offered face down"); }
          if (d.kind == Decision.Kind.RESPOND && d.options.stream().anyMatch(o -> o.startsWith("CDG_FLIP:"))) flips++;
          Action x;
          try { x = bot.choose(g, r); } catch (RuntimeException e) { x = null; }
          if (x == null || (d.kind == Decision.Kind.RESPOND && d.options.stream().anyMatch(o -> o.startsWith("CDG_FLIP:")))) x = LessonGame.answer(g);
          try { g.apply(x); rej = 0; } catch (RuntimeException e) { if (++rej > 100) { check(false, where + ": stalled at " + d + " " + e); break; } try { RandomPlayer.step(g, r); } catch (RuntimeException e2) { check(false, where + ": " + e2); break; } }
          List<String> log = g.log();
          for (; logAt < log.size(); logAt++) {
            String l = log.get(logAt);
            if (l.contains("face up") && l.contains("refill")) scoutsUp++;
            if (l.startsWith("CDG Solo System: the Fate Die is rolled again")) rerolls++;
            if (l.contains("Max Hand Size falls")) squares++;
          }
        }
        played++; if (g.phase() == Game.Phase.OVER) over++;
        if (!Game.replay(sc, g.encodedHistory()).log().equals(g.log())) { rep++; check(false, sc.code + "#" + s + ": the replay differs"); }
      }
    }
    System.out.println("games " + played + ", finished " + over + ", turned up " + flips + ", Scout refills face up " + scoutsUp + ", squares " + squares
        + ", First Strikes offered " + fsFace + ", rerolls " + rerolls + ", forced " + forced + ", replay differences " + rep);
    check(over * 10 >= played * 9, "most games finish");
    check(flips > 0 && scoutsUp > 0 && squares > 0, "turning up, the Scout's refill and squares were all seen");
    positions();
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }

  /** Every Command card: deck, discards, hands, Square Tracks, the Courier Rack and the card(s) in play. */
  static int total(Game g) {
    int n = g.deck.size() + g.discard.size() + g.rack.size();
    for (Side s : Side.values()) { n += g.hands.get(s).size(); for (Card c : g.squareTrack.get(s)) if (c != null) n++; n += g.solo.back.get(s).size(); }
    if (g.solo.extraDrawn != null) n++;
    if (g.played != null && !g.playedDiscarded) n++;
    if (g.epicCards != null && !g.playedDiscarded) for (int i = 1; i < g.epicCards.length; i++) if (g.epicCards[i] != null) n++;
    return n;
  }

  static Scenario sc(String code) { for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals(code)) return q; } throw new IllegalStateException(code); }

  static void positions() {
    // the deal: B001: five slots each (a second card in A for a larger Command), A and B face up; the side not on turn
    // still as dealt
    Game g = new Game(sc("B001"), new Random(5)); g.start(OPTS);
    for (Side s : Side.values()) {
      int diff = g.solo.level.get(s) - g.solo.level.get(s.other());
      check(g.solo.flat(s).size() == 5 + Solo.extraSlots(Math.max(0, diff)).length, "B001: " + g.solo.flat(s).size() + " cards on " + s + "'s display");
      if (s != g.active()) for (int k = 0; k < 5; k++) check(g.solo.display.get(s).get(k).get(0).up == (k < 2), "B001: slot " + k + " face " + (k < 2 ? "up" : "down"));
    }
    // a larger Command: Medellín (Spanish 6, French 5): a second card in the Spanish slot A
    g = new Game(sc("S106"), new Random(5)); g.start(OPTS);
    check(g.solo.display.get(Side.TOP).get(0).size() == 2 && g.solo.doubled.get(Side.TOP).equals(new TreeSet<>(Arrays.asList(0))), "S106: the Spanish second card in A");
    check(g.solo.flat(Side.BOTTOM).size() == 5, "S106: five French cards");
    // Medellín's note: a Spanish banner lost costs no Spanish card; the French add a second card to A (then B, then D)
    g.banners.put(Side.BOTTOM, 1); g.handLoss(Side.TOP);
    check(g.solo.display.get(Side.BOTTOM).get(0).size() == 2 && g.solo.level.get(Side.TOP) == 6 && g.solo.flat(Side.TOP).size() == 6, "S106: the note after one banner: French A " + g.solo.display.get(Side.BOTTOM).get(0).size() + ", Spanish level " + g.solo.level.get(Side.TOP));
    g.banners.put(Side.BOTTOM, 3); g.handLoss(Side.TOP);
    check(g.solo.doubled.get(Side.BOTTOM).equals(new TreeSet<>(Arrays.asList(0, 1, 3))) && g.solo.flat(Side.BOTTOM).size() == 8, "S106: the note after three banners: French " + g.solo.doubled.get(Side.BOTTOM));
    // a square: the side's Max Hand Size falls by one, a face-up card goes to the track, its slot refilled; the other side's
    // second card in A follows
    g = new Game(sc("B001"), new Random(7)); g.start(OPTS);
    Side sq = g.solo.level.get(Side.TOP) <= g.solo.level.get(Side.BOTTOM) ? Side.TOP : Side.BOTTOM;   // the side not larger
    int before = g.solo.level.get(sq), had = g.solo.flat(sq).size(), otherHad = g.solo.flat(sq.other()).size();
    Card c = g.solo.squareCard(g, sq);
    check(c != null && g.solo.level.get(sq) == before - 1, "a square: the Max Hand Size falls");
    check(g.solo.flat(sq).size() == had, "a square: the slot is refilled");
    check(g.solo.doubled.get(sq.other()).contains(0) && g.solo.flat(sq.other()).size() == otherHad + (g.solo.level.get(sq.other()) - before == 0 ? 1 : 1), "a square: the other side's second card");
    g.solo.squareBack(g, sq, c);
    check(g.solo.level.get(sq) == before, "the square dissolves: its Max Hand Size again");
    check(g.solo.back.get(sq).contains(c), "the square's card waits to refill the next empty slot");
    // the Fate Die: over many turns every face is rolled, and the T result asks for cards to be turned up
    Set<String> faces = new TreeSet<>(); int tSeen = 0;
    for (int seed = 1; seed < 8; seed++) {
      g = new Game(sc("B001"), new Random(seed)); g.start(OPTS);
      Random r = new Random(seed);
      for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.RESPOND && d.options.stream().anyMatch(o -> o.startsWith("CDG_FLIP:"))) tSeen++;
        if (d.kind == Decision.Kind.PLAY_CARD && g.solo.fate >= 0) faces.add(Solo.FATE[g.solo.fate]);
        try { g.apply(LessonGame.answer(g)); } catch (RuntimeException e) { RandomPlayer.step(g, r); }
      }
    }
    check(faces.size() == 6 && tSeen > 0, "the Fate Die's results: " + faces + ", turned up " + tSeen);
    // Vitoria: the first cards by the Fate Die; a side with one moves first only with the lower printed count
    int vit = 0;
    for (int seed = 1; seed < 20; seed++) {
      g = new Game(sc("S116"), new Random(seed)); g.start(OPTS);
      for (int i = 0; i < 20 && g.turn() == 0; i++) {
        Decision d = g.decision();
        check(d.kind != Decision.Kind.CHOOSE_CARD && !(d.kind == Decision.Kind.RESPOND && d.options.stream().anyMatch(o -> o.startsWith("CDG_FLIP:"))), "S116: the module decides the first cards (" + d.kind + ")");
        g.apply(LessonGame.answer(g));
      }
      if (g.turn() > 0) vit++;
      boolean logged = false; for (String l : g.log()) if (l.contains("Fate Die")) logged = true;
      check(logged, "S116: the Fate Die rolled before the battle");
    }
    check(vit > 0, "S116: the battle begins after the first cards");
    // Napoleon (Iconic): an extra card at the deal replaces the face-up card with the lowest order count, itself included
    int extras = 0;
    for (String code : new String[] { "EPIC01", "EPIC02", "EPIC03" }) {
      g = new Game(sc(code), new Random(9)); g.start(OPTS);
      Random r = new Random(9);
      for (int i = 0; i < 30 && (g.turn() == 0 || g.solo.extraDrawn != null); i++) { try { g.apply(LessonGame.answer(g)); } catch (RuntimeException e) { RandomPlayer.step(g, r); } }
      for (String l : g.log()) if (l.contains("draws an extra card")) extras++;
      check(g.solo.extraDrawn == null, code + ": the extra card placed");
      for (Side sd : Side.values()) check(g.solo.flat(sd).size() == 5 + Solo.extraSlots(Math.max(0, g.solo.level.get(sd) - g.solo.level.get(sd.other()))).length, code + ": " + sd + " display size after the extra card");
    }
    check(extras > 0, "Napoleon's extra card drawn: " + extras);
    // a deck that runs out takes the displays' face-down cards too; the slots are refilled after
    g = new Game(sc("B001"), new Random(4)); g.start(OPTS);
    int tot = total(g);
    g.discard.addAll(g.deck); g.deck.clear();
    g.discard.add(g.drawCard());
    check(g.solo.faceDownTotal() == 0 && g.solo.reshuffled, "the reshuffle took the face-down cards");
    g.solo.reconcile(g);
    for (Side sd : Side.values()) for (int k = 0; k < 5; k++) check(!g.solo.display.get(sd).get(k).isEmpty(), "after the reshuffle: slot " + k + " refilled");
    check(total(g) == tot, "after the reshuffle: no card lost or made");
    // Krasnoi: the Russian card lost by the chart lowers the Max Hand Size
    g = new Game(sc("R216"), new Random(3)); g.start(OPTS);
    int lv = g.solo.level.get(Side.TOP);
    Card lost = g.solo.loseRandom(g, Side.TOP);
    check(lost != null && g.solo.level.get(Side.TOP) == lv - 1 && g.discard.contains(lost), "R216: the card lost by the chart");
  }
}

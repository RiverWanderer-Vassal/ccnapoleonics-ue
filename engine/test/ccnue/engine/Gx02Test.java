// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;

import ccnue.engine.Types.*;
import java.util.*;

/**
 * GX02 Waterloo (work in progress): the scenario reads, Wellington's pre-battle relocation (redeploy, up to 4 hexes in
 * total) comes first, and random games with the Prussian Flank March run without errors and replay identically, with
 * and without Inspired Tacticians' new-games options alongside.
 */
public class Gx02Test {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }

  public static void main(String[] a) {
    String text = null;
    for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("GX02")) text = t;
    check(text != null, "GX02 is in the library");
    if (text == null) { System.out.println("GX02 Waterloo: problems " + bad); System.exit(1); }
    Scenario sc = Scenario.parse(text);
    check(Integer.valueOf(4).equals(sc.redeploy.get(Side.TOP)), "Wellington's redeploy read");

    Game g = new Game(Scenario.parse(text), new Random(5));
    g.start(new HashSet<>(Arrays.asList("DECK:GMT90")));
    // the French discard down to their hand first (dealt 7), then Wellington relocates, all before the first card
    Random rd = new Random(9); boolean relocation = false;
    for (int i = 0; i < 10 && !relocation; i++) {
      Decision d = g.decision();
      if (d.msg != null && d.msg.key.equals("prompt.redeploy") && d.side == Side.TOP) relocation = true;
      else if (d.kind == Decision.Kind.CHOOSE_CARD && d.side == Side.BOTTOM && d.msg.key.contains("iscard")) RandomPlayer.step(g, rd);
      else break;
    }
    check(relocation, "the British relocation comes before the battle: " + g.decision());

    int over = 0, flank = 0, steps = 0, formed = 0, sqDice = 0, left = 0, sqChoices = 0;
    for (long seed = 1; seed <= 8; seed++) {
      Game r = new Game(Scenario.parse(text), new Random(seed));
      r.start(new HashSet<>(Arrays.asList("DECK:GMT90")));
      Random rnd = new Random(seed * 31);
      boolean sawFlank = false;
      for (int i = 0; i < 20000 && r.phase() != Game.Phase.OVER; i++, steps++) {
        Decision x = r.decision();
        if (x.msg != null && x.msg.key.startsWith("prompt.fm")) sawFlank = true;
        if (x.msg != null && x.msg.key.startsWith("prompt.fmSquare")) sqChoices++;
        int sq = FlankMarch.squares(r).size();
        if (sq + FlankMarch.pool(r) != r.scenario.flankDice) check(false, "seed " + seed + ": squares " + sq + " + pool " + FlankMarch.pool(r));
        for (Piece p : FlankMarch.squares(r)) if (!FlankMarch.marchPiece(p) || p.arm() != Arm.INFANTRY) check(false, "seed " + seed + ": a die square on " + p);
        for (Piece p : r.pieces) if (FlankMarch.marchPiece(p) && p.inSquare() && !p.gone && !FlankMarch.dieSquare(p)) check(false, "seed " + seed + ": a Prussian square under a card " + p);
        try { RandomPlayer.step(r, rnd); } catch (RuntimeException e) { check(false, "seed " + seed + " step " + i + ": " + e); break; }
      }
      if (r.phase() == Game.Phase.OVER) over++;
      for (String l : r.log()) { if (l.contains("one Prussian order die is placed")) formed++; if (l.contains("rolls its order die")) sqDice++; if (l.contains("its order die returns")) left++; }
      if (sawFlank) flank++;
      Game copy = Game.replay(r.scenario, r.encodedHistory());
      check(copy.log().equals(r.log()), "replay identical, seed " + seed);
    }
    System.out.println("GX02: games over " + over + "/8, with Flank March rolls " + flank + ", steps " + steps
      + "; Prussian squares formed " + formed + ", square dice rolled " + sqDice + ", square choices " + sqChoices + ", left square " + left);
    check(flank > 0, "the Flank March comes up");
    // the fifth Allied player (8 players and the option): the march, the Prussians and their cards are his; else the Left
    int pruDecisions = 0, pruCards = 0, leftDecisions = 0;
    for (boolean fifth : new boolean[] { true, false }) for (long seed = 1; seed <= 3; seed++) {
      Game r = new Game(Scenario.parse(text), new Random(seed));
      Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90", "PLAYERS:8")); if (fifth) o.add("FM_PRUSSIAN_PLAYER");
      r.start(o);
      check(r.seats(Side.TOP).contains("PRU") == fifth && !r.seats(Side.BOTTOM).contains("PRU"), "the Prussian seat only on the Allied side, with the option (" + fifth + ")");
      Random rnd = new Random(seed * 17);
      for (int i = 0; i < 20000 && r.phase() != Game.Phase.OVER; i++) {
        Decision x = r.decision(); String k = x.msg == null ? "" : x.msg.key;
        boolean march = k.equals("prompt.fmRoll") || k.equals("prompt.fmDeploy") || k.equals("prompt.fmOrders") || k.startsWith("prompt.fmPick") || k.startsWith("prompt.fmSquare");
        if (march) {
          String want = fifth ? "PRU" : "L";
          if (!want.equals(r.seatNow())) check(false, "seed " + seed + " " + k + ": seat " + r.seatNow() + ", not " + want);
          if (fifth) pruDecisions++; else leftDecisions++;
        }
        if (fifth) for (Piece p : r.pieces) if (FlankMarch.marchPiece(p) && !"PRU".equals(r.seatOfPiece(p))) { check(false, "seed " + seed + ": " + p + " acts for " + r.seatOfPiece(p)); break; }
        if (fifth) pruCards = Math.max(pruCards, r.tacticianHand(Side.TOP, "PRU").size());
        try { RandomPlayer.step(r, rnd); } catch (RuntimeException e) { check(false, "8 players seed " + seed + ": " + e); break; }
      }
      if (!fifth) check(r.tacticianHand(Side.TOP, "PRU").isEmpty(), "no Prussian seat cards without the option");
    }
    System.out.println("GX02 fifth player: Prussian Commander decisions " + pruDecisions + ", his most Tactician cards " + pruCards + "; without him, Left Corps Commander decisions " + leftDecisions);
    check(pruDecisions > 0 && pruCards > 0 && leftDecisions > 0, "the Prussian seat is used");
    System.out.println("GX02 Waterloo: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

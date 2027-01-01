// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;

import ccnue.engine.Types.*;
import java.util.*;

/**
 * Inspired Tacticians v6 on the Quatre Bras taster (EPIC21 with option IT6): the Leaders of Honor replace Guiton, Kempt
 * and Halkett; random games (also with the tucked card and the section Recover) end, replay identically, and use every
 * part of the expansion: Inspired Actions paid and unpaid, Signature Actions, Coups de Main (flipping the card), Leader
 * Bonus Orders, Reposition, Lucky Generals, Death or Glory and Recover. Checks the rules each time they are used.
 */
public class InspiredTest {
  static int bad, htlChoices, htlBoth;
  static void check(boolean ok, String what) { if (!ok) { bad++; if (bad < 40) System.out.println("FAIL: " + what); } }

  public static void main(String[] a) {
    String text = null;
    for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("EPIC21")) text = t;

    // set-up: the replacements, Front up, nothing without the option
    Game off = new Game(Scenario.parse(text), new Random(1)); off.start(new HashSet<>(Arrays.asList("DECK:GMT90")));
    check(off.it == null, "no Personality cards without IT6");
    boolean guiton = false; for (Piece p : off.pieces) if (p.isLeader() && "Guiton".equals(p.name)) guiton = true;
    check(guiton, "Guiton without IT6");
    Game g = new Game(Scenario.parse(text), new Random(1)); g.start(new HashSet<>(Arrays.asList("DECK:GMT90", "IT6", "IT6_TUCK")));
    check(g.it != null && g.it.honors.size() == 4, "four Leaders of Honor");
    Set<String> names = new TreeSet<>(); for (Inspired.Honor h : g.it.honors.values()) { names.add(h.name); check(!h.fatigued && h.tucked != null, h.name + " Front up with a tucked card"); }
    check(names.equals(new TreeSet<>(Arrays.asList("Alten", "Foy", "Kellermann", "Picton"))), "the four: " + names);
    for (Piece p : g.pieces) if (p.isLeader()) check(!Arrays.asList("Guiton", "Kempt", "Halkett").contains(p.name), "replaced: " + p.name);

    String[][] runs = { { "IT6" }, { "IT6", "IT6_TUCK" }, { "IT6", "IT6_SECREC" }, { "IT6", "IT6_TUCK", "IT6_SECREC" } };
    int[] total = new int[Inspired.STATS.length];
    for (String[] run : runs) {
      int over = 0;
      for (long seed = 1; seed <= 15; seed++) {
        Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90")); o.addAll(Arrays.asList(run));
        Game r = new Game(Scenario.parse(text), new Random(seed));
        r.start(o);
        Random rnd = new Random(seed * 17 + run.length);
        for (int i = 0; i < 30000 && r.phase() != Game.Phase.OVER; i++) {
          Decision d = r.decision();
          // rule checks at the moments they apply
          if (d.msg != null && d.msg.key.equals("prompt.it.inspired")) {
            Inspired.Honor h = r.it.honors.get(d.pieces.get(0));
            check(r.effective != null && r.effective.isTakeCommand() && r.tcLeader != null && r.tcLeader == h.leader, "Inspired choice only for the Take Command leader");
            check(d.options.contains("UNPAID"), "spend nothing is always possible");
          }
          if (d.kind == Decision.Kind.RESPOND) for (String x : d.options) if (x.startsWith("LOH:DOG")) check(d.msg.key.equals("prompt.tactician.BEFORE_ORDERS"), "Death or Glory only alongside the Command card: " + d.msg.key);
          if (d.kind == Decision.Kind.IGNORE_FLAGS) for (String x : d.options) if (x.startsWith("HOLD_THE_LINE_COUP")) { htlChoices++; if (d.options.contains("HOLD_THE_LINE_LEADER")) htlBoth++; }
          if (d.kind == Decision.Kind.RESPOND) for (String x : d.options) if (x.startsWith("LOH:") && !x.startsWith("LOH:DOG")) {
            Inspired.Honor h = r.it.honors.get(Integer.parseInt(x.split(":")[2]));
            check(!h.sigUsed && !h.recovered, "one Tactician-icon action a turn: " + x);
            if (x.startsWith("LOH:COUP") || x.startsWith("LOH:REPO")) check(h.front(), "Coup de Main and Reposition from the Front only: " + x);
            if (x.startsWith("LOH:COUP")) check(!h.coupUsed || h.dog, "one Coup de Main a battle: " + x);
          }
          if (d.msg != null && d.msg.key.equals("prompt.it.lucky")) check(Inspired.luckyEligible(r, r.piece(d.pieces.get(0))), "Lucky Generals from the Front only");
          try { RandomPlayer.step(r, rnd); }
          catch (RuntimeException e) { check(false, Arrays.toString(run) + " seed " + seed + " step " + i + ": " + e + " at " + d); if (bad < 5) e.printStackTrace(System.out); break; }
        }
        if (r.phase() == Game.Phase.OVER) over++;
        for (Side s : Side.values()) { int[] v = r.it.stats.get(s); for (int k = 0; k < v.length; k++) total[k] += v[k]; }
        Game copy = Game.replay(r.scenario, r.encodedHistory());
        check(copy.log().equals(r.log()), Arrays.toString(run) + ": replay identical, seed " + seed);
      }
      System.out.println(Arrays.toString(run) + ": games over " + over + "/15");
      check(over == 15, "games end " + Arrays.toString(run));
    }
    StringBuilder sb = new StringBuilder("totals:");
    for (int k = 0; k < total.length; k++) sb.append(' ').append(Inspired.STATS[k]).append('=').append(total[k]);
    System.out.println(sb + "\nFoy's Hold the Line Coup offered " + htlChoices + " times (" + htlBoth + " beside the card)");
    for (int k : new int[] { Inspired.PAID, Inspired.UNPAID, Inspired.SIGS, Inspired.COUPS, Inspired.LBO, Inspired.REPO, Inspired.DOG, Inspired.RECOVERS, Inspired.TUCKED })
      check(total[k] > 0, "used in random play: " + Inspired.STATS[k]);
    System.out.println("Inspired Tacticians: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

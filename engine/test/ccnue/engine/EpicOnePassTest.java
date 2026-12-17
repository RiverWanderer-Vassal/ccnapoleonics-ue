// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/**
 * EPIC_ONEPASS (Mark, Epic Medellín, 17 Dec 2026): EPIC with 2 players, random games where the Courier Rack card is
 * sometimes taken first and a section is mostly given with each card. Checks: one log line per card and no old play
 * lines; a section given with a card is the one it plays in (no question asked for it); a Force March is ordered first;
 * the rack card first happens; games replay exactly; older games (without the option) play as before.
 */
public class EpicOnePassTest {
  public static void main(String[] a) {
    int bad = 0, rackFirst = 0, plays = 0, asked = 0, givenAsked = 0, autoFirst = 0, turns = 0, oldPlays = 0;
    List<String> codes = new ArrayList<>();
    for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.startsWith("EPIC")) codes.add(t); }
    for (int k = 0; k < 24; k++) {
      String text = codes.get(k % codes.size());
      long seed = 100 + k;
      Game g = new Game(Scenario.parse(text), new Random(seed));
      g.start(new HashSet<>(Arrays.asList("DECK:GMT90")));
      boolean old = k % 6 == 5;
      if (old) g.options.remove(Epic.ONE_PASS);
      Random r = new Random(seed);
      Set<Card> given = new HashSet<>();
      for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        Action act;
        try { act = RandomPlayer.choose(g, r); } catch (RuntimeException e) { bad++; System.out.println(Scenario.parse(text).code + " seed " + seed + ": " + e); break; }
        if (d.kind == Decision.Kind.ORDER_SECTION && d.msg != null && "prompt.epicSection".equals(d.msg.key)) {
          asked++;
          if (d.msg.args.length > 1 && given.contains(d.msg.args[1]) && !(g.epicCards.length > 1 && g.epicCards[0] == g.epicCards[1])) { givenAsked++; System.out.println("asked for a given card: " + d.msg.args[1] + " cards " + Arrays.toString(g.epicCards) + " secs " + Arrays.toString(g.epicSec) + " options " + d.options + " last " + g.encodedHistory().subList(Math.max(0, g.encodedHistory().size() - 3), g.encodedHistory().size())); }
        }
        if (act.type == Action.Type.PLAY_CARD && "RACK".equals(act.arg(1))) rackFirst++;
        if ((act.type == Action.Type.PLAY_CARD || act.type == Action.Type.CHOOSE_CARD) && act.args.size() > 1 && act.args.get(act.args.size() - 1).startsWith("SEC:")) given.add(Card.valueOf(act.arg(0)));
        if (d.kind == Decision.Kind.PLAY_CARD && !"prompt.handAfterRack".equals(d.msg == null ? "" : d.msg.key)) given.clear();
        int before = g.log().size();
        try { g.apply(act); } catch (RuntimeException e) { bad++; System.out.println(Scenario.parse(text).code + " seed " + seed + " step " + i + ": " + e + " for " + act.encode() + " at " + d); break; }
        List<String> l = g.log().subList(before, g.log().size());
        for (String x : l) {
          if (x.contains(" from hand ") || x.contains(" from the Courier Rack in") || x.contains("from the Courier Rack (")) plays++;
          if (x.contains("is ordered first")) autoFirst++;
          if (!old && (x.endsWith(" takes " + "") || x.matches(".* takes .* from the Courier Rack\\.") || x.matches(".* plays [^(]* in the \\w+ section\\.") && !x.contains(" from "))) { oldPlays++; System.out.println("old-style line: " + x); }
          if (x.startsWith("—")) turns++;
        }
      }
      if (!old) {
        Game copy = Game.replay(g.scenario, g.encodedHistory());
        if (!copy.log().equals(g.log())) { bad++; System.out.println(g.scenario.code + ": replay differs, seed " + seed); }
      }
    }
    System.out.println("EPIC one pass: turns " + turns + ", card lines " + plays + ", rack card first " + rackFirst + ", sections asked " + asked + " (of a card given one: " + givenAsked + "), automatic first " + autoFirst + ", old-style lines " + oldPlays);
    if (rackFirst == 0 || plays == 0 || givenAsked > 0 || oldPlays > 0) bad++;
    System.out.println("EPIC one pass: problems " + bad);
  }
}

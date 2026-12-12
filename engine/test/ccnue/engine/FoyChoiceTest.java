// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Types.*;
import java.util.*;
/**
 * Inspired Tacticians v6, EPIC21: Foy's Hold the Line Leader Coup de Main against a Hold the Line Leader card when both
 * are available (the player's choice, Mark 4 Nov 2026). Rare in play, so the French are kept supplied with the card
 * while QuatreBrasPolicy plays; at each case where Hold the Line is needed (more flags than the unit may ignore normally)
 * it alternates: COUP must flip Foy and keep the card; CARD must spend the card and leave Foy as he was. Prints ALL OK.
 */
public class FoyChoiceTest {
  public static void main(String[] a) throws Exception {
    String text = ccnue.results.CcnResults.scenarioText("EPIC21");
    QuatreBrasPolicy pol = new QuatreBrasPolicy(); int found = 0, coupOk = 0, cardOk = 0; List<String> problems = new ArrayList<>();
    for (long seed = 1; seed <= 400 && found < 6; seed++) {
      Game g = new Game(Scenario.parse(text), new Random(seed));
      g.start(new LinkedHashSet<>(Arrays.asList("DECK:GMT90", "IT6")));
      Random r = new Random(seed * 31);
      for (int step = 0; step < 6000 && g.phase() != Game.Phase.OVER; step++) {
        if (!g.tacHands.get(Side.BOTTOM).contains(Tactician.HOLD_THE_LINE_LEADER)) g.addTac(Side.BOTTOM, Tactician.HOLD_THE_LINE_LEADER, null);
        Decision d = g.decision();
        boolean card = d.kind == Decision.Kind.IGNORE_FLAGS && d.options.contains("HOLD_THE_LINE_LEADER");
        String coup = null; if (d.kind == Decision.Kind.IGNORE_FLAGS) for (String o : d.options) if (o.startsWith("HOLD_THE_LINE_COUP")) coup = o;
        int normal = d.max; if (d.kind == Decision.Kind.IGNORE_FLAGS) for (String o : d.options) if (o.startsWith("NORMAL:")) normal = Integer.parseInt(o.substring(7));
        if (card && coup != null && d.max > normal) {
          found++;
          Inspired.Honor foy = g.it.honors.get(Integer.parseInt(coup.split(":")[1]));
          boolean before = foy.fatigued;
          int htlBefore = Collections.frequency(g.tacHands.get(Side.BOTTOM), Tactician.HOLD_THE_LINE_LEADER);
          boolean useCoup = found % 2 == 1;
          Piece u = g.piece(d.pieces.get(0));
          String desc = "seed " + seed + " step " + step + " unit " + u + " flags max " + d.max + " opts " + d.options + " -> " + (useCoup ? "COUP" : "CARD");
          try {
            g.apply(useCoup ? new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "COUP") : new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max)));
          } catch (RuntimeException e) { problems.add(desc + " REJECTED " + e); break; }
          int htlAfter = Collections.frequency(g.tacHands.get(Side.BOTTOM), Tactician.HOLD_THE_LINE_LEADER);
          boolean flipped = foy.fatigued;
          if (useCoup) { if (flipped && htlAfter == htlBefore && foy.coupUsed) coupOk++; else problems.add(desc + " coup: fatigued=" + flipped + " coupUsed=" + foy.coupUsed + " htl " + htlBefore + "->" + htlAfter); }
          else { if (flipped == before && htlAfter == htlBefore - 1) cardOk++; else problems.add(desc + " card: fatigued=" + flipped + " htl " + htlBefore + "->" + htlAfter); }
          System.out.println(desc + " | Foy fatigued=" + foy.fatigued + " HTL in hand " + htlBefore + "->" + htlAfter + " | unit now " + u);
          // replay check: the history must rebuild (the injected cards are not in it, so only check the Coup branch rebuilds without error)
          break;
        }
        Action x = pol.choose(g, r);
        try { g.apply(x); } catch (RuntimeException e) { try { g.apply(RandomPlayer.choose(g, r)); } catch (RuntimeException e2) {} }
      }
    }
    System.out.println("found " + found + ", coup branch ok " + coupOk + ", card branch ok " + cardOk + ", problems " + problems.size());
    for (String p : problems) System.out.println("PROBLEM " + p);
    if (problems.isEmpty() && coupOk > 0 && cardOk > 0) System.out.println("ALL OK"); else System.exit(1);
  }
}

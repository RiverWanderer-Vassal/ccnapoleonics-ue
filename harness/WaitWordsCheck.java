package ccnue.vassal;
import ccnue.engine.*;
import java.util.*;
/**
 * The words shown while a step is on its way (CCNUEModule.tryStep; Mark, 28 Dec 2026: "Rolling the dice..." only when the
 * player is actually rolling dice), against what the step then really does, over random games: dice in it, "Dice"; the
 * deck shuffled, "Shuffle"; a card off the deck, "Cards"; else "Moment". And no "secure", "client" or "service" in the words.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/WaitWordsCheck.java
 *   java -Djava.awt.headless=true -cp "build/mod:$V/*" ccnue.vassal.WaitWordsCheck
 */
public final class WaitWordsCheck {
  public static void main(String[] a) {
    int bad = 0, n = 0; Map<String, Integer> seen = new TreeMap<>(); List<Scenario> all = new ArrayList<>();
    for (String t : Scenario.builtIn()) try { Scenario s = Scenario.parse(t); new Game(s, new Random(0)); all.add(s); } catch (RuntimeException e) { }
    for (int seed = 1; seed <= 24; seed++) {
      Game g = new Game(all.get(seed * 7 % all.size()), new Random(seed)); g.start(new TreeSet<>(Collections.singleton(Game.END_CONFIRM))); Random r = new Random(seed);
      for (int i = 0; i < 500 && g.decision() != null && g.phase() != Game.Phase.OVER; i++) {
        Action x; try { x = RandomPlayer.choose(g, r); } catch (RuntimeException e) { break; }
        Game c = g.quickCopy(); boolean copy = c != null; if (c == null) { if (r.nextInt(8) > 0 && !x.core().contains("END_TURN")) c = null; else c = Game.replay(g.scenario, g.encodedHistory()); } String k = null; try { if (c != null) k = CCNUEModule.tryStep(c, g.deckSize(), x).replace("!", ""); } catch (RuntimeException e) { break; } int rolls = g.rolls.size(), deck = g.deckSize(), log = g.logMsgs().size();
        try { g.apply(x); } catch (RuntimeException e) { break; }
        boolean sh = false; for (int j = log; j < g.logMsgs().size(); j++) sh |= g.logMsgs().get(j).key.matches("log\\.(deckExhausted|elanReshuffle)");
        String is = g.rolls.size() > rolls ? "Dice" : sh ? "Shuffle" : g.deckSize() < deck ? "Cards" : "Moment"; n++;
        if (k != null && !k.equals(is)) { if (bad++ < 10) System.out.println("FAIL " + g.scenario.code + " " + x.core() + ": " + k + ", really " + is); }
        if (k != null) seen.merge(is + (copy ? "" : " (on a replay)"), 1, Integer::sum);
      }
    }
    for (String k : new String[] { "Dice", "Cards", "Shuffle", "Moment" }) { String w = ccnue.ui.I18n.t("ui.module.wait" + k); System.out.println(k + ": " + w); if (w.matches("(?i).*(secur|client|service|ui\\.module).*")) bad++; if (k.equals("Moment") ? false : !seen.containsKey(k) && !seen.containsKey(k + " (on a replay)")) { bad++; System.out.println("FAIL never seen: " + k); } }
    System.out.println((bad == 0 ? "ALL OK" : bad + " FAILED") + " (" + n + " steps) " + seen); System.exit(bad == 0 ? 0 : 1);
  }
}

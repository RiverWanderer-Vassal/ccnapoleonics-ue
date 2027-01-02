// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.*;
import java.util.*;

/**
 * Module versions on core's RuleVersions (v0.249.0): every option a new game can start with has its entry, so an older
 * module never plays a newer rule the old way; a game's needs are never newer than this module.
 *   java -cp "build/mod:$V/*:out" ccnue.vassal.VersionsTest      (no VASSAL window; prints ALL OK)
 */
public final class VersionsTest {
  static int fails, checks;
  static void check(String what, boolean ok) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  public static void main(String[] a) {
    // (1) the options every new game switches on
    Action start = Game.startAction(Collections.emptySet());
    Set<String> always = new TreeSet<>(start.args.subList(1, start.args.size()));
    List<String> un = Versions.LIST.unlisted(always);
    check("every option a new game switches on has an entry " + un, un.isEmpty());
    // (2) the optional rules a player may change, in base-deck and GMT-deck games (faces, army variants, square rule)
    Set<String> changeable = new TreeSet<>();
    int games = 0;
    for (String t : Scenario.builtIn()) {
      try {
        Scenario sc = Scenario.parse(t);
        for (String deck : new String[] { "BASE", "GMT" }) {
          Game g = new Game(sc, new Random(0));
          g.start(new TreeSet<>(Collections.singleton("DECK:" + deck)));
          changeable.addAll(Overrides.changeableOptions(g)); games++;
        }
      } catch (RuntimeException e) { /* a scenario this deck can't start: not an option question */ }
    }
    check("games started for the optional rules (" + games + ")", games > 20);
    un = Versions.LIST.unlisted(changeable);
    check("every optional rule has an entry " + un, un.isEmpty());
    // (3) what the module itself adds to a new game (dice, bots, hidden hands, matches, tournaments, the set-up choices)
    List<String> module = Arrays.asList("DICE:abc", "AI:BERNABOT", HiddenHands.OPTION, HiddenHands.ROLLS, HiddenHands.TAC_OPTION + ":x", HiddenPlay.NO_OPTION,
        ccue.results.MatchScore.OPTION + "m:1", "TOURNAMENT:t:r:G1:P0:TOP", "PLAYERS:4", "SOLO:CDG", "DECK:GMT", "GRAND_BATTERY", "GARRISON", "CLASSIC_CARDS",
        "SWAP_FACE:SHORT_SUPPLY", "LATE_WAR", "SUVOROV", Game.END_CONFIRM, Game.ICONIC_OFF + "x", "UPDATED_FACES", "VB_FORMAL", "SQ_ORIGINAL");
    un = Versions.LIST.unlisted(module);
    check("every option the module adds has an entry " + un, un.isEmpty());
    // (4) needs: a new game needs the newest of its options, never more than this module
    String need = Versions.LIST.needs(always, null, null);
    check("a new game needs 0.1.533 or later (" + need + ")", Versions.compare(need, "0.1.533") >= 0);
    check("never newer than this module", Versions.compare(Versions.needs(always, Collections.emptyList()), CCNUEModule.VERSION) <= 0);
    check("an old game's needs are kept (" + Versions.needs(new TreeSet<>(Arrays.asList("TC_1115", "PATHS")), Collections.emptyList()) + ")",
        Versions.needs(new TreeSet<>(Arrays.asList("TC_1115", "PATHS")), Collections.emptyList()).equals("0.1.153"));
    List<String> newer = Versions.LIST.newerThan(CCNUEModule.VERSION);
    if (!newer.isEmpty()) System.out.println("note: entries newer than this build's number " + CCNUEModule.VERSION + " (capped, so its own games still play): " + newer.size());
    System.out.println(checks + " checks, " + fails + " failed");
    System.out.println(fails == 0 ? "ALL OK" : "FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}

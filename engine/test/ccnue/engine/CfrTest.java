// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/**
 * Call Forward Reserves (Mark Benson's game, 0.1.77, B001 with the Stronger computer opponent): from 0.1.71 the card was
 * marked as played on the unit before its hexes were found, so the unit was no longer free and the card did nothing.
 * New games (CFR_HEXES) offer the hexes; the game as it was played still replays as it was.
 */
public class CfrTest {
  static final String[] HISTORY = {
    "CONCEDE|START|AI:BOTTOM:STRONGER:0.1.77|AUTO_IGNORE|CFR_RB|DECK:GMT90|GARRISON|GRAND_BATTERY|GUSEC|ICONIC|LEADER_PAUSE|MARCH|REACT_PAUSE|RETREAT_ROUTES|SEEDED|SQUARE_KEEPS_CARD|TACTIC_SEC|TAC_TIMING|TAC_TIMING2|~SL:809acd279ae75bcc1bddde30f755a16d74c9912b131f27b4dabb99ff189da4e8",
    "PLAY_CARD|FORWARD",
    "ORDER|12",
    "ORDER|26",
    "ORDER|10",
    "ORDER|8",
    "ORDER|4",
    "ORDER|3",
    "ORDERS_DONE",
    "MOVE|10|10,4",
    "MOVE|26|10,2",
    "MOVE|12|10,2",
    "MOVE|4|3,4",
    "MOVE|3|1,4",
    "MOVES_DONE",
    "ATTACK|4|4,6|~SL:c0f74b82cf84c1a678ebd60a2b84a0fe902b963129abf9ae383433e01d9bd879",
    "ATTACK|8|8,6|~SL:c7e8773484ffe27474ee29e644dfadacff7147c3d349db77923a7ead9d71f025",
    "IGNORE_FLAGS|1",
    "RESPOND|PASS|~SL:aabda5846a460911b938733d41b514d64cb52b6066177b890b9b07c544359c56",
    "PLAY_CARD|RALLY|~SL:33a464d2b68ffd50d01d5b4105265c3b57a62bfe40d34057d31dc344e02ca5fb",
    "SELECT_PIECE|15",
    "MOVES_DONE",
    "ATTACK|15|3,4|~SL:6a3436f4286beeaca053e763c4ad620c6c3cd5b6eee27170374c0d78ad70a12a",
    "RETREAT|4,3",
    "RESPOND|PASS|~SL:8096cced44f1c3d346a8ed6d77f6fd6f03fea1923d34480cba4ee64757ed3388",
    "PLAY_CARD|ATTACK_LEFT",
    "ORDER|12",
    "ORDER|10",
    "ORDER|13",
    "ORDERS_DONE",
    "MOVE|13|11,4",
    "MOVE|12|10,3",
    "MOVE|10|10,5",
    "ATTACK|10|8,6|~SL:2da0a3677be06617d64fb54c30920bcd460be8289e1e0f198e7afc527308fc98",
    "ATTACK|12|8,6|~SL:4aba8c5f18906d5f1c638be1f565c34b463ef49df9567820ff99d4efadce147b",
    "IGNORE_FLAGS|1",
    "RESPOND|PASS|~SL:dc4a6536f6aed52bb8e9c1c5e0d55dad47f892284cf27002b0097e939a99f3a4",
    "PLAY_CARD|ELAN",
    "RESPOND|TAC:LEADER_UNIT_REFORM:19|~SL:a761c235f56af23aa40bc6fdbb40f7e61ecc36b2b86cee04023e1d903ac434a0",
    "SELECT_PIECE|19",
    "SELECT_PIECE|27",
    "SELECT_PIECE|28",
    "MOVE|27|8,6",
    "MOVES_DONE",
    "ATTACK|19|10,5|~SL:ac383cfbe0f7548d11ad8fc10f0967d38b252572ba9f202de538b02192b59adc",
    "RETREAT|9,3",
    "RESPOND|PASS|~SL:362b91301e5007a48bd4de8f21bb94fac71e6fbfc45088751fcd86cf79cfaca0",
    "PLAY_CARD|PROBE_RIGHT",
    "ORDER|4",
    "ORDER|2",
    "ORDERS_DONE",
    "MOVE|4|3,4",
    "MOVE|2|2,5",
    "ATTACK|4|4,6|~SL:bbd43d9ba34f8c1d98c85540629cfcfbe105f02d4650205e25b405008b02f690"
  };
  static final String CFR = "RESPOND|TAC:CALL_FORWARD_RESERVES:1";
  public static void main(String[] a) {
    int bad = 0;
    Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals("B001")) sc = s; }
    List<String> old = new ArrayList<>(Arrays.asList(HISTORY)); old.add(CFR);
    Game g = Game.replay(sc, old);
    if (g.decision().kind != Decision.Kind.RESPOND) { bad++; System.out.println("FAIL: the game as played should replay unchanged (" + g.decision().kind + ")"); }
    List<String> neu = new ArrayList<>(old); neu.set(0, neu.get(0).replace("|DECK:GMT90|", "|CFR_HEXES|DECK:GMT90|"));
    Game n = Game.replay(sc, neu);
    Decision d = n.decision();
    if (d.kind != Decision.Kind.SELECT_HEX || d.hexes.isEmpty() || !d.pieces.contains(1)) { bad++; System.out.println("FAIL: new games: the reserve's hexes are offered (" + d.kind + " " + d.hexes + ")"); }
    else {
      n.apply(new Action(Action.Type.SELECT_HEX, d.hexes.get(0).toString()));
      if (!d.hexes.get(0).equals(n.piece(1).hex)) { bad++; System.out.println("FAIL: the reserve moves to the hex chosen"); }
      if (!Game.replay(sc, n.encodedHistory()).log().equals(n.log())) { bad++; System.out.println("FAIL: replay differs"); }
    }
    System.out.println("Call Forward Reserves: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

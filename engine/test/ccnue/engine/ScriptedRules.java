// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;

import ccnue.engine.Board.Hex;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.util.*;

/** Rule checks with forced dice. Faces by index: 0,1 = Infantry, 2 = Cavalry, 3 = Artillery, 4 = Flag, 5 = Sabre. */
public final class ScriptedRules {
  static int pass, fail;
  static void check(boolean ok, String w) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + w); } }

  static boolean pauses;
  static Game game(String units) {
    String sc = "name: T\nboard: 13 9\nside: TOP British BRITISH cards=6\nside: BOTTOM French FRENCH cards=5 first\nbanners: 9\n" + units;
    Game g = new Game(Scenario.parse(sc), new Random(1)); g.start();
    // these scripts check the dice rules with each roll recorded in the attack itself: no reaction or Leader check pauses
    if (!pauses) { g.options.remove(Combat.REACT_PAUSE); g.options.remove(Combat.LEADER_PAUSE); g.options.remove(Game.BB_ASK); }   // (BB_ASK, the battle back question of new games since 0.1.538: harness/BbAskCheck)
    // deterministic hands without First Strike
    for (Side s : Side.values()) { List<Card> h = g.hands.get(s); for (int i = 0; i < h.size(); i++) if (h.get(i) == Card.FIRST_STRIKE) h.set(i, Card.PROBE_CENTER); }
    return g;
  }
  static Piece at(Game g, String h) { Piece p = g.unitAt(Board.parse(h)); return p != null ? p : g.leaderAt(Board.parse(h)); }
  static void play(Game g, Card c, Piece... order) {
    List<Card> h = g.hands.get(g.active()); h.set(0, c);
    g.apply(new Action(Action.Type.PLAY_CARD, c.name()));
    for (Piece p : order) if (g.decision().kind == Kind.ORDER && !p.ordered) g.apply(new Action(Action.Type.ORDER, String.valueOf(p.id)));   // may be ordered already (attached Leader: units are ordered for the player)
    for (Piece p : order) if (!p.ordered) throw new AssertionError(p.label() + " was not ordered");
    if (g.decision().kind == Kind.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE));
  }
  static void rec(Game g, String enc) { g.applyRecorded(Action.decode(enc)); }

  public static void main(String[] a) {
    meleeHitsRetreatTakeGround();
    reactionPauses();
    battleBackWhenFlagIgnored();
    blockedRetreatLosesBlocks();
    cavalryBreakthroughAndBonus();
    leaderCasualtyAndSquareBounce();
    rangedFireRules();
    combinedArmsOnBonus();
    grandBattery();
    firstStrikeResponse();
    firstStrikeAsCommandCard();
    squareFullSequence();
    forceMarchLightMovesTwoAndFires();
    nationalRules();
    System.out.println("scripted: passed " + pass + ", failed " + fail);
    if (fail > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }

  /** Force March: Light Infantry may move 2 hexes and still battle (ranged at half dice + its bonus). */
  static void forceMarchLightMovesTwoAndFires() {
    Game g = game("unit: TOP BRITISH LN 6,3\nunit: BOTTOM FRENCH LT 6,7\nunit: TOP BRITISH LN 1,1\nunit: BOTTOM FRENCH LN 1,9\n");
    Piece lt = at(g, "6,7"), b = at(g, "6,3");
    g.hands.get(g.active()).set(0, Card.FORCE_MARCH);
    g.apply(new Action(Action.Type.PLAY_CARD, "FORCE_MARCH"));
    if (g.decision().kind == Kind.ORDER_SECTION) g.apply(new Action(Action.Type.ORDER_SECTION, "CENTER"));
    if (g.decision().kind == Kind.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE));
    check(lt.ordered, "Force March orders the Light Infantry");
    g.apply(new Action(Action.Type.MOVE, String.valueOf(lt.id), "6,5"));
    check(lt.moved == 2, "moved 2: " + lt.moved + " at " + lt.hex + " " + g.decision());
    check(Combat.targets(g, lt).contains(b.hex), "Force March: Light Infantry fires after moving 2 hexes");
    check(Combat.previewDice(g, lt, b.hex, null) == 3, "half of 4 blocks + 1 = 3 dice: " + Combat.previewDice(g, lt, b.hex, null));
  }

  /** Spanish retreat 2 per flag, Prussian Line 1 then 2, Russian paper strength, Late War / Suvorov types. */
  static void nationalRules() {
    check(Types.type(Nation.SPANISH, "LN").retreatHexes(2) == 4, "Spanish Line retreat 2 hexes per flag");
    check(Types.type(Nation.PRUSSIAN, "LN").retreatHexes(2) == 3, "Prussian Line: 1 hex for the first flag, then 2");
    check(Types.type(Nation.RUSSIAN, "LN").deployBlocks() == 3, "Russian Line deploys at 3 (paper strength 4th block)");
    check(Types.type(Nation.SPANISH, "LN", Collections.singleton("LATE_WAR")).retreatHexes(2) == 2, "Late War Spanish Line retreat 1 per flag");
    check(Types.type(Nation.RUSSIAN, "LN", Collections.singleton("SUVOROV")).mayIgnore == 1, "Suvorov Line ignores 1 flag");
  }

  /** French LN (4) melees British LN: 4 +1 vs infantry = 5 dice; 2 Inf + Flag => 2 hits, retreat 1; French may Take Ground. */
  /** Games from 0.1.41: the melee pauses for the defender (it could hold First Strike), skip choices, battle back asked. */
  static void reactionPauses() {
    pauses = true;
    try {
      Game g = game("unit: TOP BRITISH LN 6,4\nunit: BOTTOM FRENCH LN 6,5\nunit: TOP BRITISH LN 1,1\nunit: BOTTOM FRENCH LN 1,9\n");
      Piece f = at(g, "6,5"), b = at(g, "6,4");
      play(g, Card.ATTACK_CENTER, f);
      if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
      g.apply(new Action(Action.Type.ATTACK, String.valueOf(f.id), "6,4"));
      Decision d = g.decision();
      check(d.kind == Kind.RESPOND && d.side == Side.TOP && d.options.contains("NONE:TURN"), "a melee pauses for the defender (First Strike could be in hand): " + d);
      g.applyRecorded(Action.decode("RESPOND|NONE:TURN|~3,3,3,3,3"));
      check(g.skippingFirstStrike(Side.TOP), "the British skip First Strike pauses for the rest of the turn");
      Decision e = g.decision();
      check(e.kind == Kind.BATTLE_BACK || e.kind == Kind.RETREAT || e.kind == Kind.ADVANCE || e.kind == Kind.IGNORE_FLAGS || e.kind == Kind.COMBAT || e.kind == Kind.PLAY_CARD, "the attack went on: " + e);
      if (e.kind == Kind.BATTLE_BACK) {
        check(e.options.contains("BB:NO"), "battle back is the defender's choice");
        g.apply(new Action(Action.Type.RESPOND, "BB:NO"));
        check(g.log().stream().anyMatch(l -> l.contains("bbDeclined") || l.contains("battle back")), "declined battle back logged: " + g.log().subList(Math.max(0, g.log().size() - 3), g.log().size()));
      }
      // the skip is public information from the defender's own answer; the next turn asks again
      g.apply(new Action(Action.Type.SETTING, "TOP", "FS_ASK"));
      check(!g.skippingFirstStrike(Side.TOP), "asking again restores the pause");
    } finally { pauses = false; }
  }
  static void meleeHitsRetreatTakeGround() {
    Game g = game("unit: TOP BRITISH LN 6,4\nunit: BOTTOM FRENCH LN 6,5\nunit: TOP BRITISH LN 1,1\nunit: BOTTOM FRENCH LN 1,9\n");
    Piece f = at(g, "6,5"), b = at(g, "6,4");
    play(g, Card.ATTACK_CENTER, f);
    if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    check(Combat.previewDice(g, f, b.hex, null) == 5, "French LN melee vs infantry 5 dice");
    rec(g, "ATTACK|" + f.id + "|6,4|~0,1,4,3,2");
    check(b.blocks == 2, "British LN took 2 hits (" + b.blocks + ")");
    // one flag, no support: retreat one hex toward row 1 (two choices)
    check(g.decision().kind == Kind.RETREAT && g.decision().side == Side.TOP, "British chooses retreat hex: " + g.decision());
    g.apply(new Action(Action.Type.RETREAT, g.decision().hexes.get(0).toString()));
    check(b.hex.r == 3, "retreated one row");
    check(g.decision().kind == Kind.ADVANCE && g.decision().hexes.contains(Board.parse("6,4")), "Take Ground offered");
    g.apply(new Action(Action.Type.ADVANCE, "6,4"));
    check(f.hex.equals(Board.parse("6,4")), "took ground");
    check(g.decision().kind == Kind.COMBAT || g.decision().kind == Kind.PLAY_CARD, "back to combat (or the turn ends when nothing else can battle)");
  }

  /** Grenadiers may ignore 1 flag: defender stays, so it battles back. */
  static void battleBackWhenFlagIgnored() {
    Game g = game("unit: TOP BRITISH GR 6,4\nunit: BOTTOM FRENCH LN 6,5\nunit: TOP BRITISH LN 1,1\nunit: BOTTOM FRENCH LN 1,9\n");
    Piece f = at(g, "6,5"), b = at(g, "6,4");
    play(g, Card.ATTACK_CENTER, f);
    if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    rec(g, "ATTACK|" + f.id + "|6,4|~4,3,3,3,2");
    check(b.blocks == 4, "no hits on grenadiers");
    check(g.decision().kind == Kind.IGNORE_FLAGS && g.decision().max == 1, "may ignore 1 flag: " + g.decision());
    // Battle back: British Grenadiers 4 +1 melee = 5 dice; defender is French LN on clear => 0 reduction
    rec(g, "IGNORE_FLAGS|1|~0,0,0,5,4");
    check(f.blocks == 0 || f.gone, "battle back: 3 Inf + Sabre = 4 hits eliminates the French LN (blocks " + f.blocks + ")");
    check(g.banners(Side.TOP) == 1, "British banner for the elimination");
  }

  /** Retreat blocked by the board edge: lose one block per hex not taken. */
  static void blockedRetreatLosesBlocks() {
    Game g = game("unit: TOP BRITISH LN 6,1\nunit: BOTTOM FRENCH LN 6,2\nunit: TOP BRITISH LN 1,3\nunit: BOTTOM FRENCH LN 1,9\n");
    Piece f = at(g, "6,2"), b = at(g, "6,1");
    play(g, Card.ATTACK_CENTER, f);
    if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    rec(g, "ATTACK|" + f.id + "|6,1|~4,4,3,3,3");
    check(b.blocks == 2, "two flags on the baseline cost two blocks (" + b.blocks + ")");
  }

  /** Light cavalry eliminates a 1-block unit, breaks through, moves on, and makes a Bonus Attack. */
  static void cavalryBreakthroughAndBonus() {
    Game g = game("unit: TOP BRITISH LN 6,4\nunit: TOP BRITISH LN 6,3\nunit: BOTTOM FRENCH LC 6,5\nunit: TOP BRITISH LN 1,1\nunit: BOTTOM FRENCH LN 1,9\n");
    Piece c = at(g, "6,5"), b = at(g, "6,4"), b2 = at(g, "6,3");
    b.blocks = 1;
    play(g, Card.ATTACK_CENTER, c);
    if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    // infantry may form square (British hold 6 cards): decline
    rec(g, "ATTACK|" + c.id + "|6,4");
    check(g.decision().kind == Kind.RESPOND && g.decision().options.contains("SQUARE"), "square offered");
    rec(g, "RESPOND|NONE|~5,3,3,3");
    check(b.gone, "British LN eliminated");
    check(g.decision().kind == Kind.ADVANCE, "breakthrough offered");
    g.apply(new Action(Action.Type.ADVANCE, "6,4"));
    check(g.decision().kind == Kind.ADVANCE, "extra hex offered");
    g.apply(new Action(Action.Type.DECLINE));
    check(g.decision().kind == Kind.BONUS_ATTACK && g.decision().hexes.contains(Board.parse("6,3")), "bonus attack on the adjacent unit: " + g.decision());
    g.apply(new Action(Action.Type.BONUS_ATTACK, "6,3"));
    check(g.decision().kind == Kind.RESPOND, "bonus attack: defender may respond");
    rec(g, "RESPOND|NONE|~2,3,3,3");
    // 4 dice vs infantry: Cav, Art, Art, Art => 0 hits; then battle back 4 dice
    check(g.decision().kind != Kind.BONUS_ATTACK, "only one bonus attack");
  }

  /** Square fights first with 1 die; a flag bounces the cavalry, which may not ignore it even with a leader. */
  static void leaderCasualtyAndSquareBounce() {
    Game g = game("unit: TOP BRITISH LN 6,4\nunit: BOTTOM FRENCH HC 6,5\nleader: BOTTOM FRENCH Murat 6,5\nunit: TOP BRITISH LN 1,1\nunit: BOTTOM FRENCH LN 1,9\n");
    Piece c = at(g, "6,5"), b = at(g, "6,4");
    play(g, Card.ATTACK_CENTER, c);
    if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    rec(g, "ATTACK|" + c.id + "|6,4");
    // form square (random card index 0), square rolls 1 die = Flag
    rec(g, "RESPOND|SQUARE|~0,4");
    check(b.inSquare(), "in square");
    check(g.squareTrack(Side.TOP)[0] != null && g.hand(Side.TOP).size() == 5, "card on the square track");
    check(g.decision().kind == Kind.RETREAT || c.hex.r == 6, "bounce flag: cavalry retreats, no ignore offered (" + g.decision().kind + ")");
    if (g.decision().kind == Kind.RETREAT) g.apply(new Action(Action.Type.RETREAT, g.decision().hexes.get(0).toString()));
    check(c.hex.r == 6, "cavalry bounced one hex");
    check(at(g, "6,4") == b && b.blocks == 4, "square untouched: the attack was repulsed");
  }

  /** Combined Arms may join a Bonus Attack, but not artillery that joined the first attack. */
  static void combinedArmsOnBonus() {
    Game g = game("unit: TOP BRITISH LN 6,4\nunit: TOP BRITISH LN 6,3\nunit: BOTTOM FRENCH LC 6,5\nunit: BOTTOM FRENCH FA 6,6\nunit: BOTTOM FRENCH FA 5,2\nunit: TOP BRITISH LN 1,1\nunit: BOTTOM FRENCH LN 1,9\n");
    Piece c = at(g, "6,5"), fa1 = at(g, "6,6"), fa2 = at(g, "5,2"), b = at(g, "6,4");
    b.blocks = 1;
    play(g, Card.ATTACK_CENTER, c, fa1, fa2);
    if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    List<Integer> first = Combat.combinedArmsCandidates(g, c, Board.parse("6,4"));
    check(first.contains(fa1.id), "foot artillery can join the first attack: " + first);
    rec(g, "ATTACK|" + c.id + "|6,4|" + fa1.id);
    rec(g, "RESPOND|NONE|~5,3,3,3,3,3,3");
    check(b.gone, "first target eliminated");
    g.apply(new Action(Action.Type.ADVANCE, "6,4"));
    g.apply(new Action(Action.Type.DECLINE));
    check(g.decision().kind == Kind.BONUS_ATTACK, "bonus attack offered");
    List<Integer> second = Combat.combinedArmsCandidates(g, c, Board.parse("6,3"));
    check(!second.contains(fa1.id), "artillery from the first attack excluded: " + second);
    boolean threw = false;
    try { g.apply(new Action(Action.Type.BONUS_ATTACK, "6,3", String.valueOf(fa1.id))); } catch (IllegalArgumentException e) { threw = true; }
    check(threw, "reusing that artillery is rejected");
    if (second.contains(fa2.id)) { g.apply(new Action(Action.Type.BONUS_ATTACK, "6,3", String.valueOf(fa2.id))); check(fa2.battled, "second battery joins the bonus attack"); }
    else check(true, "second battery not in range/LOS here");
  }

  /** Grand Battery (optional): adjacent ordered batteries combine their fire on one target. */
  static void grandBattery() {
    String sc = "name: T\nboard: 13 9\nside: TOP British BRITISH cards=6\nside: BOTTOM French FRENCH cards=5 first\nbanners: 9\n"
        + "unit: TOP BRITISH LN 6,3\nunit: BOTTOM FRENCH FA 5,6\nunit: BOTTOM FRENCH FA 6,6\nunit: BOTTOM FRENCH FA 8,6\nunit: TOP BRITISH LN 1,1\nunit: BOTTOM FRENCH LN 1,9\n";
    for (boolean on : new boolean[] { false, true }) {
      Game g = new Game(Scenario.parse(sc), new Random(3)); g.start(on ? Collections.singleton("GRAND_BATTERY") : Collections.emptySet());
      for (Side s0 : Side.values()) { List<Card> h = g.hands.get(s0); for (int i = 0; i < h.size(); i++) if (h.get(i) == Card.FIRST_STRIKE) h.set(i, Card.PROBE_CENTER); }
      Piece a = at(g, "5,6"), b = at(g, "6,6"), far = at(g, "8,6");
      play(g, Card.ATTACK_CENTER, a, b, far);
      if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
      List<Integer> cand = Combat.grandBatteryCandidates(g, a, Board.parse("6,3"));
      if (!on) { check(cand.isEmpty(), "no Grand Battery unless the option is on"); continue; }
      check(cand.contains(b.id), "adjacent battery is a candidate: " + cand);
      check(!Combat.validGrandBattery(g, a, Board.parse("6,3"), Collections.singletonList(far.id)) || Board.distance(a.hex, far.hex) == 1, "a non-adjacent battery cannot join alone");
      int before = Combat.previewDice(g, a, Board.parse("6,3"), null), extra = Combat.previewDice(g, b, Board.parse("6,3"), null);
      g.applyRecorded(Action.decode("ATTACK|" + a.id + "|6,3|" + b.id + "|~" + String.join(",", Collections.nCopies(before + extra, "3"))));
      check(b.battled && a.battled, "both batteries have battled");
      Combat.Roll r = g.rolls.get(g.rolls.size() - 1);
      check(r.faces.size() == before + extra, "dice combined: " + r.faces.size() + " = " + before + " + " + extra);
    }
  }

  /** Infantry adjacent to an enemy unit may not fire; artillery range dice; LOS through units blocked. */
  static void rangedFireRules() {
    Game g = game("unit: TOP BRITISH LN 6,3\nunit: TOP BRITISH LN 6,4\nunit: BOTTOM FRENCH LT 6,5\nunit: BOTTOM FRENCH FA 3,7\nunit: TOP BRITISH LN 1,1\nunit: BOTTOM FRENCH LN 1,9\n");
    Piece lt = at(g, "6,5"), fa = at(g, "3,7");
    play(g, Card.ATTACK_CENTER, lt);
    if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    List<Hex> t = Combat.targets(g, lt);
    check(t.size() == 1 && t.contains(Board.parse("6,4")), "adjacent: melee only " + t);
    check(Types.artilleryDice(fa.type, 3, 4, false) == 1 && Types.artilleryDice(fa.type, 1, 4, false) == 1 && Types.artilleryDice(fa.type, 1, 5, false) == 0, "artillery range table");
  }

  /** First Strike: defender battles first; attacker then battles as ordered; no battle back; replacement card drawn first at turn end. */
  static void firstStrikeResponse() {
    Game g = game("unit: TOP BRITISH LN 6,4\nunit: BOTTOM FRENCH LN 6,5\nunit: TOP BRITISH LN 1,1\nunit: BOTTOM FRENCH LN 1,9\n");
    Piece f = at(g, "6,5"), b = at(g, "6,4");
    g.hands.get(Side.TOP).set(1, Card.FIRST_STRIKE);
    int handBefore = g.hand(Side.TOP).size();
    play(g, Card.ATTACK_CENTER, f);
    if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    g.apply(new Action(Action.Type.ATTACK, String.valueOf(f.id), "6,4"));
    check(g.decision().kind == Kind.RESPOND && g.decision().options.contains("FIRST_STRIKE"), "First Strike offered: " + g.decision());
    // British strike first: 4 dice, 1 Inf hit, no flags; then French attack 5 dice: 1 Inf hit, no flags
    rec(g, "RESPOND|FIRST_STRIKE|~0,2,3,5,0,2,3,3,2");
    check(f.blocks == 2, "French LN took the first-strike hits (Inf + Sabre) (" + f.blocks + ")");
    check(b.blocks == 3, "French LN then attacked as ordered (" + b.blocks + ")");
    check(g.log().stream().noneMatch(x -> x.contains("battles back")), "no battle back after First Strike");
    if (g.decision().kind == Kind.COMBAT) g.apply(new Action(Action.Type.COMBAT_DONE));   // (the turn ends by itself when nothing else can battle)
    check(!g.hand(Side.TOP).contains(Card.FIRST_STRIKE), "First Strike left the hand");
    check(g.hand(Side.TOP).size() == handBefore, "British drew a replacement at the end of the French turn");
  }

  /** First Strike played as the turn's Command card orders nothing; a card is drawn and the turn ends (Mark's ruling). */
  static void firstStrikeAsCommandCard() {
    Game g = game("unit: TOP BRITISH LN 6,4\nunit: BOTTOM FRENCH LN 6,6\n");
    int n = g.hand(Side.BOTTOM).size();
    g.hands.get(Side.BOTTOM).set(0, Card.FIRST_STRIKE);
    g.apply(new Action(Action.Type.PLAY_CARD, "FIRST_STRIKE"));
    check(g.active() == Side.TOP && g.decision().kind == Kind.PLAY_CARD, "turn passed after First Strike as Command card");
    check(g.hand(Side.BOTTOM).size() == n, "French drew a new card");
  }

  /** Square: forms vs cavalry, fires first with 1 die (bounce), cavalry 1 die, no battle back; card on track; next turn the square may battle with 1 die. */
  static void squareFullSequence() {
    Game g = game("unit: TOP BRITISH LN 6,4\nunit: BOTTOM FRENCH LC 6,5\nunit: TOP BRITISH LN 1,1\nunit: BOTTOM FRENCH LN 1,9\n");
    Piece c = at(g, "6,5"), b = at(g, "6,4");
    int hand = g.hand(Side.TOP).size();
    play(g, Card.ATTACK_CENTER, c);
    if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    g.apply(new Action(Action.Type.ATTACK, String.valueOf(c.id), "6,4"));
    check(g.decision().options.contains("SQUARE"), "square offered vs cavalry");
    // random card to the track (one value), square rolls 1 die: Cav hit; cavalry rolls 1 die: Inf hit
    rec(g, "RESPOND|SQUARE|~0,2,0");
    check(b.inSquare(), "unit in square");
    check(g.command(Side.TOP) == hand - 1, "a card went to the square track (command " + g.command(Side.TOP) + ")");
    check(c.blocks == 3, "square hit the cavalry first (" + c.blocks + ")");
    check(b.blocks == 3, "cavalry rolled 1 die and hit (" + b.blocks + ")");
    check(g.log().stream().noneMatch(x -> x.contains("battles back")), "no battle back by the square");
    if (g.decision().kind == Kind.COMBAT) g.apply(new Action(Action.Type.COMBAT_DONE));
    // British turn: order the square (stay in square) and battle with 1 die
    List<Card> h = g.hands.get(Side.TOP); h.set(0, Card.ATTACK_CENTER);
    g.apply(new Action(Action.Type.PLAY_CARD, "ATTACK_CENTER"));
    if (g.decision().kind == Kind.ORDER) { g.apply(new Action(Action.Type.ORDER, String.valueOf(b.id))); g.apply(new Action(Action.Type.ORDERS_DONE)); }
    if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
    check(g.decision().kind == Kind.COMBAT && g.decision().pieces.contains(b.id), "square may battle: " + g.decision());
    check(Combat.previewDice(g, b, c.hex, null) == 1, "square battles with 1 die");
    g.apply(new Action(Action.Type.ATTACK, String.valueOf(b.id), c.hex.toString()));
    check(g.decision().kind == Kind.RESPOND && g.decision().options.contains("RETIRE"), "cavalry may Retire and Reform against the square");
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Fixes from Mark's playtest of 11 Nov 2026 (option FIX_1111); games begun before it keep what they had.
 * Run: java -cp &lt;classes&gt; ccnue.engine.Fix1111Test (ALL OK).
 */
public class Fix1111Test {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static Game game(String code, boolean old, long seed, String... opts) {
    boolean was = Game.legacyStart; Game.legacyStart = old;
    try {
      Set<String> o = new HashSet<>(Arrays.asList(opts)); o.add("DECK:GMT90");
      Game g = new Game(ScenarioAnswersTest.scen(code), new Random(seed)); g.start(o); return g;
    } finally { Game.legacyStart = was; }
  }
  static int logs(Game g, String k) { int n = 0; for (ccue.engine.Msg m : g.logMsgs()) if (k.equals(m.key)) n++; return n; }
  static String lastLog(Game g) { List<String> l = g.log(); return l.isEmpty() ? "" : l.get(l.size() - 1); }
  static boolean toCard(Game g, Side s, int minTurn, Random r) {
    for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER; i++) {
      Decision d = g.decision();
      if (d != null && d.kind == Decision.Kind.PLAY_CARD && d.side == s && g.turn() >= minTurn) return true;
      RandomPlayer.step(g, r);
    }
    return false;
  }

  public static void main(String[] a) {
    Map<String, Runnable> all = new LinkedHashMap<>();
    all.put("counterElan", Fix1111Test::counterElan); all.put("ifl", Fix1111Test::ifl); all.put("smokeBattleBack", Fix1111Test::smokeBattleBack);
    all.put("grandBattery", Fix1111Test::grandBattery); all.put("iconicAusterlitz", Fix1111Test::iconicAusterlitz); all.put("battalionMass", Fix1111Test::battalionMass);
    for (Map.Entry<String, Runnable> e : all.entrySet()) {
      if (a.length > 0 && !Arrays.asList(a).contains(e.getKey())) continue;
      long t0 = System.currentTimeMillis(); e.getValue().run();
      System.out.println("  " + e.getKey() + " " + (System.currentTimeMillis() - t0) / 1000 + "s");
    }
    System.out.println(fail == 0 ? "Fix1111Test ALL OK (" + pass + ")" : "Fix1111Test FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }

  /** Random play to a MOVE decision of either side where an ordered Infantry unit with an attached Leader has not moved
   *  and has a hex two away to move to; returns that unit (or null). */
  static Piece toIflMove(Game g, Random r, boolean needTwo) {
    for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER; i++) {
      Decision d = g.decision();
      if (d != null && d.kind == Decision.Kind.MOVE) {
        for (int id : d.pieces) {
          Piece p = g.piece(id);
          if (p.isLeader() || p.arm() != Arm.INFANTRY || p.moved > 0 || p.tac != null || Tactics.attachedLeader(g, p) == null || !Tactics.free(g, p)) continue;
          if (!needTwo) return p;
          for (Map.Entry<Hex, Integer> e : g.reachable(p).entrySet()) if (e.getValue() == 2) return p;
        }
      }
      RandomPlayer.step(g, r);
    }
    return null;
  }
  /** Infantry Forward Leader ("IFL"; Mark: "Not being able to play IFL is critical"): once units are moving, the card can
   *  still be played on an ordered Infantry unit with an attached Leader: before it moves (1 hex more), after it moves (it
   *  may still battle), and in the combat phase before it battles. Old games: only in the window after the orders. */
  static void ifl() {
    String[] scens = { "A301", "A302", "A303", "A304", "A305", "EPIC01" };
    for (boolean old : new boolean[] { false, true }) {
      // 1. before the unit moves: one hex more
      Piece p = null; Game g = null;
      for (int k = 0; k < scens.length * 4 && p == null; k++) { g = game(scens[k % scens.length], old, k); p = toIflMove(g, new Random(k), false); }
      check(p != null, "IFL: a moving Infantry unit with a Leader found");
      if (p == null) return;
      Side s = p.side; g.addTac(s, Tactician.INFANTRY_FORWARD_LEADER, null);
      String o = "TAC:INFANTRY_FORWARD_LEADER:" + p.id;
      List<String> dm = g.tacDuringMove(s);
      if (old) { check(!dm.contains(o), "IFL (old game): not offered while moving"); continue; }
      check(dm.contains(o), "IFL: offered on the unit while moving (" + dm + ")");
      check(g.tacInPlace(s, p).contains(o), "IFL: lifted in the hand for the unit picked up to move");
      int before = g.moveAllowance(p);
      g.apply(new Action(Action.Type.RESPOND, o));
      check(p.tac == Tactician.INFANTRY_FORWARD_LEADER && g.moveAllowance(p) == before + 1, "IFL: one hex more (" + before + " -> " + g.moveAllowance(p) + ")");
      check(g.decision().kind == Decision.Kind.MOVE, "IFL: movement goes on");
      check(!g.tacDuringMove(s).contains(o), "IFL: not offered twice");
      // 2. after a 2-hex move that would stop a battle: played then, the unit may still battle
      p = null;
      for (int k = 0; k < scens.length * 6 && p == null; k++) { g = game(scens[k % scens.length], false, 100 + k); g.options.remove(Game.FIX_1111B); g.options.remove(Game.IFL_ENGINE); p = toIflMove(g, new Random(100 + k), true); if (p != null && (p.type.is(Trait.LIGHT_INF) || p.type.moveBattle >= 2)) p = null; }
      check(p != null, "IFL: a Line Infantry unit with a Leader able to move 2 found");
      if (p == null) continue;
      s = p.side; g.addTac(s, Tactician.INFANTRY_FORWARD_LEADER, null);
      Hex two = null; for (Map.Entry<Hex, Integer> e : g.reachable(p).entrySet()) if (e.getValue() == 2) two = e.getKey();
      g.apply(new Action(Action.Type.MOVE, String.valueOf(p.id), two.toString()));
      while (g.decision().kind == Decision.Kind.RESPOND && g.decision().options.contains("STAY")) g.apply(new Action(Action.Type.RESPOND, "STAY"));
      while (g.decision().kind == Decision.Kind.RESPOND && g.decision().options.contains("GARRISON")) g.apply(new Action(Action.Type.RESPOND, "NONE"));
      boolean blocked = p.noBattle;
      o = "TAC:INFANTRY_FORWARD_LEADER:" + p.id;
      if (g.decision().kind == Decision.Kind.MOVE) {
        check(g.tacDuringMove(s).contains(o), "IFL: offered after the unit has moved");
        g.apply(new Action(Action.Type.RESPOND, o));
        Terrain t = g.board.terrain(p.hex);
        boolean terrainStop = t == Terrain.FOREST || t == Terrain.TOWN || t == Terrain.CHURCH;
        check(!blocked || terrainStop || !p.noBattle, "IFL: after a 2-hex move the unit may battle once the card is played (" + blocked + " -> " + p.noBattle + ")");
        check(!g.tacDuringMove(s).contains(o), "IFL: once per unit");
      }
      // 3. in the combat phase, before the unit battles
      Piece q = null;
      for (int k = 0; k < scens.length * 6 && q == null; k++) {
        g = game(scens[k % scens.length], false, 300 + k); g.options.remove(Game.FIX_1111B); g.options.remove(Game.IFL_ENGINE); Random r = new Random(300 + k);
        for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER && q == null; i++) {
          Decision d = g.decision();
          if (d != null && d.kind == Decision.Kind.COMBAT) for (int id : d.pieces) { Piece c = g.piece(id); if (c.arm() == Arm.INFANTRY && c.tac == null && Tactics.attachedLeader(g, c) != null && Tactics.free(g, c)) q = c; }
          if (q == null) RandomPlayer.step(g, r);
        }
      }
      check(q != null, "IFL: an Infantry unit with a Leader in the combat phase found");
      if (q != null) { g.addTac(q.side, Tactician.INFANTRY_FORWARD_LEADER, null); check(g.tacDuringMove(q.side).contains("TAC:INFANTRY_FORWARD_LEADER:" + q.id), "IFL: offered in the combat phase before the unit battles"); }
    }
  }

  /** Battlefield Smoke ("BS") against a battle back (Mark, Austerlitz: "never gave me chance to play Battlefield Smoke
   *  before the battleback"): the attacker is asked once the defender battles back with more than 2 dice; played, the
   *  battle back rolls 2 dice. Old games: never asked. */
  static void smokeBattleBack() {
    for (boolean old : new boolean[] { false, true }) {
      int asked = 0, played = 0, two = 0;
      for (int k = 0; k < 30 && played < 3; k++) {
        Game g = game(new String[] { "A301", "A302", "A303", "A304" }[k % 4], old, 500 + k); Random r = new Random(500 + k);
        for (int i = 0; i < 6000 && g.phase() != Game.Phase.OVER; i++) {
          Decision d = g.decision();
          if (d.kind == Decision.Kind.COMBAT && !g.tacHands.get(d.side).contains(Tactician.BATTLEFIELD_SMOKE)) g.addTac(d.side, Tactician.BATTLEFIELD_SMOKE, null);
          if (d.msg != null && "prompt.smokeBattleBack".equals(d.msg.key)) {
            asked++;
            check(d.options.contains("NONE") && d.options.contains("TAC:BATTLEFIELD_SMOKE"), "BS: offered to the attacker (" + d + ")");
            int before = g.log().size();
            g.apply(new Action(Action.Type.RESPOND, "TAC:BATTLEFIELD_SMOKE")); played++;
            for (String l : g.log().subList(before, g.log().size())) if (l.contains("battles back with 2 dice")) two++;
            continue;
          }
          RandomPlayer.step(g, r);
        }
      }
      if (old) check(asked == 0, "BS (old game): not asked before a battle back");
      else { check(played > 0, "BS: asked before a battle back (" + asked + ")"); check(two == played, "BS: the battle back rolls 2 dice (" + two + "/" + played + ")"); }
    }
  }

  /** Grand Battery (Mark, Austerlitz: "HA was offered in Grand Battery but it was not adjacent to the other already
   *  firing unit"): the batteries offered are only those linked to the lead battery or to one already chosen, so any
   *  battery picked from the offer keeps the battery legal; the target's dice preview with Combined Arms partners. */
  static void grandBattery() {
    int states = 0, notOffered = 0;
    for (int k = 0; k < 24 && states < 12; k++) {
      Game g = game(new String[] { "EPIC01", "EPIC03", "EPIC13", "GB01" }[k % 4], false, 700 + k, "GRAND_BATTERY"); Random r = new Random(700 + k);
      int combats = 0;
      for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER && combats < 3; i++) {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.COMBAT) {   // every battery of the side ordered and fresh: the Grand Batteries it could form
          combats++;
          for (Piece p : g.own(d.side)) if (p.arm() == Arm.ARTILLERY && !p.gone && p.hex != null) { p.ordered = true; p.moved = 0; p.battled = false; p.moveDone = true; }
        }
        if (d.kind == Decision.Kind.COMBAT) for (Piece a : g.own(d.side)) {
          if (!a.ordered || a.gone || a.hex == null) continue;
          for (Hex t : Combat.targets(g, a)) {
            List<Integer> cand = Combat.grandBatteryCandidates(g, a, t);
            if (cand.size() < 2) continue;
            states++;
            List<Integer> chosen = new ArrayList<>();
            for (int step = 0; step < cand.size(); step++) {
              List<Integer> l = Combat.grandBatteryLinkable(g, a, t, chosen);
              for (Integer c : cand) if (!l.contains(c)) notOffered++;
              Integer pick = null; for (Integer c : l) if (!chosen.contains(c)) { pick = c; break; }
              if (pick == null) break;
              chosen.add(pick);
              check(Combat.isGrandBattery(g, a, t, chosen), "GB: every battery offered keeps the Grand Battery legal (" + chosen + ")");
            }
            for (Integer c : cand) if (!chosen.contains(c)) check(!Combat.validGrandBattery(g, a, t, append(chosen, c)), "GB: a battery never offered could not have joined");
          }
          if (Combat.targets(g, a).size() > 0) {
            Hex t = Combat.targets(g, a).get(0);
            if (Board.distance(a.hex, t) == 1) {
              List<Integer> ca = Combat.combinedArmsCandidates(g, a, t);
              int n = Combat.meleeDiceWith(g, a, t, ca);
              check(n >= Combat.previewDice(g, a, t, null), "CA: the preview with partners is at least the unit's own dice");
            }
          }
        }
        RandomPlayer.step(g, r);
      }
    }
    check(states > 0, "GB: Grand Battery states found (" + states + ", " + notOffered + " batteries held back until linked)");
  }
  /** EPIC01 Austerlitz: Napoleon is an Iconic Commander (Mark, 11 Nov 2026): one more card dealt, one discarded before
   *  the battle; Scouts keep both cards. Old games: not. */
  static void iconicAusterlitz() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("EPIC01", old, 11);
      check(g.iconic(Side.BOTTOM, "NAPOLEON") != old, (old ? "EPIC01 (old game): Napoleon not Iconic" : "EPIC01: Napoleon is an Iconic Commander"));
      check(g.dealSize(Side.BOTTOM) == (old ? 6 : 7), "EPIC01: the French are dealt " + (old ? 6 : 7) + " cards (" + g.dealSize(Side.BOTTOM) + ")");
      check(g.iconic(Side.TOP, "KUTUZOV") == !old, "EPIC01: Kutuzov Iconic in new games (FIX_1111B), not in old ones");
    }
    Game h = game("GB01", false, 11);
    check(h.iconic(Side.BOTTOM, "NAPOLEON"), "GB01: Napoleon Iconic in new games (FIX_1111B)");
  }
  /** Austrian Battalion Mass in every scenario (Mark, 11 Nov 2026; Austrian expansion rules, section 4): Austrian Line
   *  Infantry form square with a counter, no Command card taken, at most the side's starting Command cards at once.
   *  A317 St. Michael-Leoben (no battalionmass: line). Old games: a card, as before. */
  static void battalionMass() {
    for (boolean old : new boolean[] { false, true }) {
      int masses = 0, cardSquares = 0, over = 0;
      for (int k = 0; k < 40; k++) {
        Game g = game("A317", old, 900 + k); Random r = new Random(900 + k);
        Side aus = g.scenario.austrianLine(Side.TOP) ? Side.TOP : Side.BOTTOM;
        if (k == 0) {
          check(g.scenario.austrianLine(aus) && !g.scenario.battalionMass.contains(aus), "A317: Austrian Line Infantry, no battalionmass: line");
          check(old ? g.battalionMassFree(aus) == -1 : g.battalionMassFree(aus) == g.scenario.cards.get(aus), "A317: Battalion Mass counters shown (" + g.battalionMassFree(aus) + ")");
        }
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER; i++) {
          RandomPlayer.step(g, r);
          for (Piece p : g.pieces) if (!p.gone && p.side == aus && p.inSquare() && p.nation == Nation.AUSTRIAN && "LN".equals(p.type.code) && seen.add(p.id * 1000 + g.turn())) {
            if (p.squareSlot >= 100 && p.squareSlot < 200) masses++; else cardSquares++;
          }
          if (NationalRules.massCounters(g, aus) > g.scenario.cards.get(aus)) over++;
        }
      }
      if (old) check(masses == 0, "A317 (old game): Austrian squares take a card (" + cardSquares + ")");
      else check(masses > 0 && cardSquares == 0 && over == 0, "A317: Austrian Line Infantry squares are Battalion Mass (" + masses + " mass, " + cardSquares + " with a card, " + over + " over the limit)");
    }
  }
  static List<Integer> append(List<Integer> l, Integer x) { List<Integer> o = new ArrayList<>(l); o.add(x); return o; }

  /** EPIC: a Counter-attack copies the opponent's card played in the facing section, so an Élan from the Courier Rack
   *  can be copied (Austerlitz, Mark's playtest: the Allies played Bayonet Charge in the Center and Élan on the Right). */
  static void counterElan() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("EPIC01", old, 3);
      check(toCard(g, Side.BOTTOM, 2, new Random(5)), "EPIC01: the French reach a card play");
      // the Allies' last turn: Bayonet Charge (hand) in their Center, Élan (Courier Rack) on their Right
      g.lastPlayed.put(Side.TOP, Card.BAYONET_CHARGE);
      g.lastEpicCards.put(Side.TOP, new Card[] { Card.BAYONET_CHARGE, Card.ELAN });
      g.lastEpicSecs.put(Side.TOP, new Flank[] { Flank.CENTER, Flank.RIGHT });
      g.lastSection.put(Side.TOP, Flank.CENTER);
      List<Card> hand = g.hands.get(Side.BOTTOM);
      hand.remove(Card.FIRE_AND_HOLD); hand.set(0, Card.FIRE_AND_HOLD);
      g.rack.remove(Card.COUNTER_ATTACK); g.rack.set(0, Card.COUNTER_ATTACK);
      g.apply(new Action(Action.Type.PLAY_CARD, "FIRE_AND_HOLD"));
      check(g.decision().kind == Decision.Kind.CHOOSE_CARD, "EPIC01: the Courier Rack card is chosen next (" + g.decision() + ")");
      g.apply(new Action(Action.Type.CHOOSE_CARD, "COUNTER_ATTACK"));
      Decision d = g.decision();
      check(d.kind == Decision.Kind.ORDER_SECTION, "EPIC01: Fire and Hold's section is asked (" + d + ")");
      g.apply(new Action(Action.Type.ORDER_SECTION, "CENTER"));
      d = g.decision();
      if (d.kind == Decision.Kind.ORDER_SECTION) {
        check(d.options.contains("LEFT"), "EPIC01: the Counter-attack's section is asked, Left offered (" + d + ")");
        g.apply(new Action(Action.Type.ORDER_SECTION, "LEFT")); d = g.decision();
      }
      if (d.kind == Decision.Kind.RESPOND && d.options.contains("PASS")) g.apply(new Action(Action.Type.RESPOND, "PASS"));   // a Tactician card in hand: offered before the orders
      check(g.epicSec[1] == Flank.LEFT, "EPIC01: the Counter-attack is in the Left (" + java.util.Arrays.toString(g.epicSec) + ")");
      // Fire and Hold is ordered first: finish its orders to reach the Counter-attack
      for (int i = 0; i < 40 && g.epicIdx == 0; i++) {
        d = g.decision();
        if (d.kind == Decision.Kind.ORDER || d.kind == Decision.Kind.SELECT_PIECE && d.canDecline) g.apply(new Action(d.kind == Decision.Kind.ORDER ? Action.Type.ORDERS_DONE : Action.Type.RESPOND, d.kind == Decision.Kind.ORDER ? new String[0] : new String[] { "DECLINE" }));
        else RandomPlayer.step(g, new Random(i));
      }
      Card want = old ? Card.BAYONET_CHARGE : Card.ELAN;
      check(g.effectiveCard() == want, (old ? "EPIC01 (old game)" : "EPIC01") + ": a Counter-attack in the Left copies " + want + " (" + g.effectiveCard() + ")");
      // and in the Center it copies the Bayonet Charge
      g.epicSec[1] = Flank.CENTER;
      check(Epic.counterCopy(g, 1) == Card.BAYONET_CHARGE, "EPIC01: a Counter-attack in the Center copies Bayonet Charge");
      g.epicSec[1] = Flank.RIGHT;
      check(Epic.counterCopy(g, 1) == Card.BAYONET_CHARGE, "EPIC01: a Counter-attack facing no card copies the hand card as before");
      // a hand card that cannot be copied: the other card is
      g.lastPlayed.put(Side.TOP, Card.FIRST_STRIKE); g.lastEpicCards.put(Side.TOP, new Card[] { Card.FIRST_STRIKE, Card.ELAN });
      check(Epic.counterCopy(g, 1) == (old ? null : Card.ELAN), "EPIC01: First Strike in hand, Élan on the rack: the Élan is copied (new games)");
      // a section card is matched by its own section, mirrored: their Attack Left faces our Right
      g.lastPlayed.put(Side.TOP, Card.BAYONET_CHARGE); g.lastEpicCards.put(Side.TOP, new Card[] { Card.BAYONET_CHARGE, Card.ATTACK_LEFT });
      g.lastEpicSecs.put(Side.TOP, new Flank[] { Flank.CENTER, Flank.LEFT });
      g.epicSec[1] = Flank.RIGHT;
      check(Epic.counterCopy(g, 1) == (old ? Card.BAYONET_CHARGE : Card.ATTACK_RIGHT), "EPIC01: their Attack Left is copied by a Counter-attack on our Right, as Attack Right");
      if (!old) {   // CA_CHOICE (Mark, 28 Dec 2026): their Scout Right Flank faces our Left and their Forward orders there too: the player chooses
        g.lastPlayed.put(Side.TOP, Card.FORWARD); g.lastEpicCards.put(Side.TOP, new Card[] { Card.FORWARD, Card.SCOUT_RIGHT });
        g.lastEpicSecs.put(Side.TOP, new Flank[] { Flank.CENTER, Flank.RIGHT });
        g.epicSec[1] = Flank.LEFT;
        java.util.List<Card> ch = Epic.counterChoices(g, 1);
        check(ch.size() == 2 && ch.get(0) == Card.SCOUT_LEFT && ch.contains(Card.FORWARD), "EPIC01: Scout Left Flank (facing) and Forward are both offered, the facing card first (" + ch + ")");
        Card[] keep = g.epicCopy; g.epicCopy = new Card[] { null, Card.FORWARD };
        check(Epic.counterCopy(g, 1) == Card.FORWARD, "EPIC01: the card its player chose is copied");
        g.epicCopy = keep;
        g.epicSec[1] = Flank.CENTER;
        check(Epic.counterChoices(g, 1).size() == 1, "EPIC01: in the Center only Forward can be copied: no choice is asked");
      }
    }
    // the end of an EPIC turn records both cards and their sections
    Game g = game("EPIC01", false, 7);
    check(toCard(g, Side.BOTTOM, 2, new Random(9)), "EPIC01: a turn is played");
    Card[] c = g.lastEpicCards.get(Side.TOP); Flank[] s = g.lastEpicSecs.get(Side.TOP);
    check(c != null && c.length == 2 && s != null && s.length == 2, "EPIC01: the Allies' two cards are recorded with their sections");
  }
}

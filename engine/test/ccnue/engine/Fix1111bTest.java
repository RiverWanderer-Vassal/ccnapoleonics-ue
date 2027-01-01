// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Mark's answers of 11 Nov 2026 to the FIX_1111 questions (option FIX_1111B); games begun before it keep what they had.
 * Battlefield Smoke before a First Strike; Infantry Forward Leader only on a unit yet to move, not in the combat phase;
 * Loop-Hole Buildings in combat setup on a unit that moved onto a building; Napoleon and Kutuzov Iconic at Austerlitz.
 * Run: java -cp &lt;classes&gt; ccnue.engine.Fix1111bTest (ALL OK).
 */
public class Fix1111bTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  /** old: a game as begun under FIX_1111 alone (the B option taken off). */
  static Game game(String code, boolean old, long seed) {
    Game g = new Game(ScenarioAnswersTest.scen(code), new Random(seed));
    Set<String> o = new HashSet<>(Collections.singleton("DECK:GMT90"));
    g.start(o);
    if (old) g.options.remove(Game.FIX_1111B);
    return g;
  }

  public static void main(String[] a) {
    counterFacing(); counterStandard(); iconicAll(); smokeFirstStrike(); ifl(); loopHole(); iconic();
    System.out.println(fail == 0 ? "Fix1111bTest ALL OK (" + pass + ")" : "Fix1111bTest FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }

  /** The EPIC Counter-attack is played only in a section facing a card it can copy (Mark: "facing section,
   *  absolutely"; Austerlitz Game 002, Allied turn 4: the French played Take Command Any Section on their Left and
   *  Leadership in the Center; the bot played its Counter-attack in its Left, facing nothing). From the bot's side. */
  static void counterFacing() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("EPIC01", old, 3);
      check(Fix1111Test.toCard(g, Side.TOP, 2, new Random(5)), "EPIC01: the Allies reach a card play");
      g.lastPlayed.put(Side.BOTTOM, Card.TAKE_COMMAND_ANY);
      g.lastEpicCards.put(Side.BOTTOM, new Card[] { Card.TAKE_COMMAND_ANY, Card.LEADERSHIP });
      g.lastEpicSecs.put(Side.BOTTOM, new Flank[] { Flank.LEFT, Flank.CENTER });
      List<Card> hand = g.hands.get(Side.TOP);
      hand.remove(Card.PROBE_CENTER); hand.set(0, Card.PROBE_CENTER);
      g.rack.remove(Card.COUNTER_ATTACK); g.rack.set(0, Card.COUNTER_ATTACK);
      g.apply(new Action(Action.Type.PLAY_CARD, "PROBE_CENTER"));
      if (Epic.onePass(g)) {   // new games (EPIC_ONEPASS, Mark 17 Dec 2026): the section goes with the card; one open section is not asked
        if (old) { check(Epic.sectionChoices(g, Card.COUNTER_ATTACK).equals(Arrays.asList(Flank.LEFT, Flank.RIGHT)), "EPIC01 (FIX_1111 game): any open section, as before (" + Epic.sectionChoices(g, Card.COUNTER_ATTACK) + ")"); continue; }
        check(Epic.sectionChoices(g, Card.COUNTER_ATTACK).equals(Collections.singletonList(Flank.RIGHT)), "EPIC01: only the Right, facing the French Left (" + Epic.sectionChoices(g, Card.COUNTER_ATTACK) + ")");
        Action bot = new HeuristicBot().choose(g, new Random(1));
        check(!"COUNTER_ATTACK".equals(bot.arg(0)) || bot.arg(1) == null || bot.arg(1).endsWith("RIGHT"), "EPIC01: the bot would play it on its Right (" + bot.core() + ")");
        g.apply(new Action(Action.Type.CHOOSE_CARD, "COUNTER_ATTACK"));
        check(g.decision().kind != Decision.Kind.ORDER_SECTION, "EPIC01: no section asked (" + g.decision() + ")");
        int i = g.epicCards()[0] == Card.COUNTER_ATTACK ? 0 : 1;
        check(Epic.counterCopy(g, i) == Card.TAKE_COMMAND_ANY && g.epicSec[i] == Flank.RIGHT, "EPIC01: it copies Take Command Any Section on its Right");
        continue;
      }
      g.apply(new Action(Action.Type.CHOOSE_CARD, "COUNTER_ATTACK"));
      Decision d = g.decision();
      check(d.kind == Decision.Kind.ORDER_SECTION, "EPIC01: the Counter-attack's section is asked (" + d + ")");
      if (old) { check(d.options.equals(Arrays.asList("LEFT", "RIGHT")), "EPIC01 (FIX_1111 game): any open section, as before (" + d.options + ")"); continue; }
      check(d.options.equals(Collections.singletonList("RIGHT")), "EPIC01: only the Right, facing the French Left (" + d.options + ")");
      Action bot = new HeuristicBot().choose(g, new Random(1));
      check(bot.core().equals("ORDER_SECTION|RIGHT"), "EPIC01: the bot plays it on its Right (" + bot.core() + ")");
      g.apply(bot);
      int i = g.epicCards()[0] == Card.COUNTER_ATTACK ? 0 : 1;
      check(Epic.counterCopy(g, i) == Card.TAKE_COMMAND_ANY && g.epicSec[i] == Flank.RIGHT, "EPIC01: it copies Take Command Any Section on its Right");
      boolean mirror = true;   // the opponent's Left faces our Right, hex by hex
      for (Hex h : g.board.allHexes()) if (g.board.flanks(h, Side.TOP).contains(Flank.RIGHT) != g.board.flanks(h, Side.BOTTOM).contains(Flank.LEFT)) mirror = false;
      check(mirror, "EPIC01: every hex of the French Left is on the Allied Right");
    }
  }
  /** Standard game: a Counter-attack copying Probe Left orders on the counter-attacker's own Right Flank. */
  static void counterStandard() {
    for (Side s : Side.values()) {
      Game g = game("A301", false, 21);
      check(Fix1111Test.toCard(g, s, 2, new Random(8)), "A301: a card play");
      g.lastPlayed.put(s.other(), Card.PROBE_LEFT);
      List<Card> hand = g.hands.get(s); hand.remove(Card.COUNTER_ATTACK); hand.set(0, Card.COUNTER_ATTACK);
      g.apply(new Action(Action.Type.PLAY_CARD, "COUNTER_ATTACK"));
      check(g.effectiveCard() == Card.PROBE_RIGHT, "A301 " + s + ": Counter-attack copying Probe Left becomes Probe Right (" + g.effectiveCard() + ")");
      Decision d = g.decision();
      boolean right = true; int n = 0;
      if (d.kind == Decision.Kind.ORDER) for (int id : d.pieces) { Piece p = g.piece(id); if (p.hex == null) continue; n++; if (!g.board.flanks(p.hex, s).contains(Flank.RIGHT)) right = false; }
      check(right, "A301 " + s + ": it orders on its own Right Flank only (" + n + " offered)");
      boolean mirror = true;
      for (Hex h : g.board.allHexes()) if (g.board.flanks(h, s).contains(Flank.RIGHT) != g.board.flanks(h, s.other()).contains(Flank.LEFT)) mirror = false;
      check(mirror, "A301 " + s + ": the opponent's Left Flank is our Right, hex by hex");
    }
  }
  /** Iconic Commanders in every EPIC and Grand Battle scenario where one is present (Mark, 11 Nov 2026), new games only;
   *  Blücher beside Wellington at Waterloo (GX02) as a Community option, off by default. */
  static void iconicAll() {
    String[][] want = {
      { "EPIC01", "KUTUZOV", "NAPOLEON" }, { "EPIC02", "WELLINGTON", null }, { "EPIC03", null, "NAPOLEON" }, { "EPIC04", "ARCHDUKE", "NAPOLEON" },
      { "EPIC05", "ARCHDUKE", null }, { "EPIC06", "WELLINGTON", null }, { "EPIC07", "WELLINGTON", null }, { "EPIC08", "WELLINGTON", null },
      { "EPIC09", "WELLINGTON", null }, { "EPIC10", "BLUCHER", null }, { "EPIC11", "WELLINGTON", null }, { "EPIC12", "BLUCHER", "NAPOLEON" },
      { "EPIC13", null, "NAPOLEON" }, { "EPIC14", null, "NAPOLEON" }, { "EPIC15", null, "NAPOLEON" }, { "EPIC16", null, null },
      { "EPIC17", null, "NAPOLEON" }, { "EPIC18", null, "NAPOLEON" }, { "EPIC19", "WELLINGTON", null }, { "EPIC20", "BLUCHER", "NAPOLEON" },
      { "EPIC21", "WELLINGTON", null }, { "EPIC22", null, null }, { "GB01", "KUTUZOV", "NAPOLEON" }, { "GX01", "KUTUZOV", "NAPOLEON" },
      { "GX02", "WELLINGTON", "NAPOLEON" } };
    Set<String> changed = new HashSet<>(Arrays.asList("EPIC02", "EPIC03", "EPIC04", "EPIC05", "EPIC06", "EPIC07", "EPIC08", "EPIC09", "EPIC10", "EPIC11", "EPIC12"));
    for (String[] w : want) {
      Scenario sc = ScenarioAnswersTest.scen(w[0]);
      Set<String> all = new HashSet<>(Arrays.asList(Game.FIX_1111, Game.FIX_1111B)), before = new HashSet<>(Collections.singleton(Game.FIX_1111));
      check(Objects.equals(sc.forOptions(all).iconic.get(Side.TOP), w[1]) && Objects.equals(sc.forOptions(all).iconic.get(Side.BOTTOM), w[2]),
          w[0] + ": Iconic " + w[1] + " / " + w[2] + " (" + sc.forOptions(all).iconic + ")");
      if (changed.contains(w[0])) check(sc.forOptions(before).iconic.isEmpty(), w[0] + " (game begun before FIX_1111B): no Iconic Commander, as before");
      Game g = new Game(sc, new Random(4)); g.start(new HashSet<>(Collections.singleton("DECK:GMT90")));
      Random r = new Random(4);
      for (int i = 0; i < 600 && g.phase() != Game.Phase.OVER && g.turn() < 3; i++) RandomPlayer.step(g, r);
      check(g.turn() >= 2 || g.phase() == Game.Phase.OVER, w[0] + ": starts and plays with its Iconic Commanders (turn " + g.turn() + ")");
    }
    Scenario wl = ScenarioAnswersTest.scen("GX02");
    check(wl.scenOptions.contains(Community.BLUCHER_WL) && Community.SCENARIO_OPTIONS.contains(Community.BLUCHER_WL), "GX02: Blücher as Iconic Commander is a Community scenario option");
    for (boolean on : new boolean[] { false, true }) {
      Set<String> o = new HashSet<>(Collections.singleton("DECK:GMT90")); if (on) o.add(Community.BLUCHER_WL);
      Game g = new Game(wl, new Random(5)); g.start(o);
      check(g.iconic(Side.TOP, "WELLINGTON") && g.iconic(Side.TOP, "BLUCHER") == on, "GX02: Blücher Iconic " + (on ? "with" : "without") + " the option, Wellington always");
      check(!g.iconic(Side.BOTTOM, "BLUCHER"), "GX02: not for the French");
    }
  }

  /** The attacker is asked before the defender strikes first with more than 2 dice; played, the first strike rolls 2. */
  static void smokeFirstStrike() {
    for (boolean old : new boolean[] { false, true }) {
      int asked = 0, played = 0, two = 0;
      for (int k = 0; k < 40 && played < 3; k++) {
        Game g = game(new String[] { "A301", "A302", "A303", "A304" }[k % 4], old, 1500 + k); Random r = new Random(1500 + k);
        for (int i = 0; i < 6000 && g.phase() != Game.Phase.OVER; i++) {
          Decision d = g.decision();
          if (d.kind == Decision.Kind.COMBAT) {
            if (!g.tacHands.get(d.side).contains(Tactician.BATTLEFIELD_SMOKE)) g.addTac(d.side, Tactician.BATTLEFIELD_SMOKE, null);
            if (!g.tacHands.get(d.side.other()).contains(Tactician.FIRST_STRIKE)) g.addTac(d.side.other(), Tactician.FIRST_STRIKE, null);
          }
          if (d.kind == Decision.Kind.RESPOND && d.options.contains("TAC:FIRST_STRIKE") && d.msg != null && d.msg.key.equals("prompt.respondAttack")) { g.apply(new Action(Action.Type.RESPOND, "TAC:FIRST_STRIKE")); continue; }
          if (d.msg != null && "prompt.smokeFirstStrike".equals(d.msg.key)) {
            asked++;
            check(d.options.contains("TAC:BATTLEFIELD_SMOKE") && d.side == g.active(), "BS: offered to the attacker before the first strike (" + d + ")");
            int before = g.log().size();
            g.apply(new Action(Action.Type.RESPOND, "TAC:BATTLEFIELD_SMOKE")); played++;
            for (String l : g.log().subList(before, g.log().size())) if (l.contains("battles first with 2 dice")) two++;
            continue;
          }
          RandomPlayer.step(g, r);
        }
      }
      if (old) check(asked == 0, "BS (FIX_1111 game): not asked before a first strike");
      else { check(played > 0, "BS: asked before a first strike (" + asked + ")"); check(two == played, "BS: the first strike rolls 2 dice (" + two + "/" + played + ")"); }
    }
  }

  /** IFL: while moving, on a unit that has not moved; not after its move, not in the combat phase. */
  static void ifl() {
    for (boolean old : new boolean[] { false, true }) {
      int before = 0, after = 0, combat = 0, afterOk = 0, combatOk = 0;
      for (int k = 0; k < 24; k++) {
        Game g = game(new String[] { "A301", "A302", "A303", "A305" }[k % 4], old, 1700 + k); g.options.remove(Game.IFL_ENGINE); Random r = new Random(1700 + k);
        for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) {
          Decision d = g.decision();
          if (d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) {
            if (!g.tacHands.get(d.side).contains(Tactician.INFANTRY_FORWARD_LEADER)) g.addTac(d.side, Tactician.INFANTRY_FORWARD_LEADER, null);
            List<String> dm = g.tacDuringMove(d.side);
            for (Piece p : g.own(d.side)) {
              if (p.isLeader() || p.arm() != Arm.INFANTRY || !p.ordered || p.tac != null || p.battled || Tactics.attachedLeader(g, p) == null || !Tactics.free(g, p)) continue;
              boolean offered = dm.contains("TAC:INFANTRY_FORWARD_LEADER:" + p.id);
              if (d.kind == Decision.Kind.MOVE && p.moved == 0 && !p.moveDone && g.canStillMove(p)) { before++; check(offered, "IFL: offered on a unit yet to move"); }
              else if (d.kind == Decision.Kind.MOVE && p.moved > 0) { after++; if (!offered) afterOk++; }
              else if (d.kind == Decision.Kind.COMBAT) { combat++; if (!offered) combatOk++; }
            }
          }
          RandomPlayer.step(g, r);
        }
      }
      check(before > 0 && after > 0 && combat > 0, "IFL: situations found (" + before + " before, " + after + " after, " + combat + " in combat)");
      if (old) check(afterOk == 0 && combatOk == 0, "IFL (FIX_1111 game): still offered after the move and in combat as before");
      else check(afterOk == after && combatOk == combat, "IFL: not offered after the unit's move (" + (after - afterOk) + ") nor in the combat phase (" + (combat - combatOk) + ")");
    }
  }

  /** Loop-Hole Buildings in combat setup: an infantry unit that moved onto a town may then battle; not offered to others. */
  static void loopHole() {
    int found = 0;
    for (int k = 0; k < 60 && found < 3; k++) {
      Game g = game(new String[] { "A301", "A302", "A303", "A305", "EPIC01" }[k % 5], false, 1900 + k); Random r = new Random(1900 + k);
      for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER && found < 3; i++) {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.COMBAT) {
          if (!g.tacHands.get(d.side).contains(Tactician.LOOP_HOLE_BUILDINGS)) g.addTac(d.side, Tactician.LOOP_HOLE_BUILDINGS, null);
          List<String> dm = g.tacDuringMove(d.side);
          for (Piece p : g.own(d.side)) {
            if (p.isLeader() || p.arm() != Arm.INFANTRY || !p.ordered || p.tac != null || p.battled || !Tactics.free(g, p)) continue;
            String o = "TAC:LOOP_HOLE_BUILDINGS:" + p.id;
            boolean bld = p.moved > 0 && Tactics.building(g.board.terrain(p.hex));
            check(dm.contains(o) == bld, "LHB: offered in combat setup exactly on a unit that moved onto a building (" + p + ")");
            if (bld && p.noBattle && g.battleAllowedAfterMove(p) && found < 3) {   // the building alone stopped its battle
              found++;
              g.apply(new Action(Action.Type.RESPOND, o));
              boolean may = !p.noBattle && g.battleAllowedAfterMove(p);
              check(!may || (g.decision().kind == Decision.Kind.COMBAT && (g.decision().pieces.contains(p.id) || Combat.targets(g, p).isEmpty())), "LHB: the unit may now battle (" + p + " moved " + p.moved + " noBattle " + p.noBattle + ")");
              check(!p.noBattle, "LHB: the building no longer stops its battle");
              break;
            }
          }
        }
        RandomPlayer.step(g, r);
      }
    }
    check(found > 0, "LHB: a unit moved onto a building found (" + found + ")");
  }

  /** Napoleon and Kutuzov Iconic at Austerlitz (EPIC01 and GB01): Kutuzov's Mother Russia roll has a die more. */
  static void iconic() {
    for (String code : new String[] { "EPIC01", "GB01" }) for (boolean old : new boolean[] { false, true }) {
      boolean was = Game.legacyStart; Game.legacyStart = false;
      Scenario sc = ScenarioAnswersTest.scen(code);
      Set<String> opts = new HashSet<>(Collections.singleton("DECK:GMT90"));
      Game g = new Game(sc, new Random(3)); g.start(opts); Game.legacyStart = was;
      if (old) {   // the scenario as a game begun before FIX_1111B reads it
        Set<String> o = new HashSet<>(g.options()); o.remove(Game.FIX_1111B);
        check(!sc.forOptions(o).iconic.containsKey(Side.TOP), code + " (FIX_1111 game): Kutuzov not Iconic");
        check(code.equals("EPIC01") == sc.forOptions(o).iconic.containsKey(Side.BOTTOM), code + " (FIX_1111 game): Napoleon Iconic only at EPIC01, as before");
        continue;
      }
      check(g.iconic(Side.TOP, "KUTUZOV"), code + ": Kutuzov is an Iconic Commander");
      check(g.iconic(Side.BOTTOM, "NAPOLEON"), code + ": Napoleon is an Iconic Commander");
      check(g.motherRussiaBonus(Side.TOP) == 1, code + ": Kutuzov adds a die to the Mother Russia roll");
      check(g.dealSize(Side.BOTTOM) == sc.cards.get(Side.BOTTOM) + 1, code + ": Napoleon is dealt a card more");
    }
  }
}

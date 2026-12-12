// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Mark's answers to the scenario conversion questions (#188, 10 Nov 2026: "always check the battle notes and go off
 * that"), option SCEN_1110; games begun before it keep the rules and set-up they had:
 * <ul>
 * <li>CK01 Sahagun: the French start with one card and draw two a turn until they hold three.</li>
 * <li>M507 Liebertwolkwitz (Morning): Sudden Death at 7 enemy Cavalry and Artillery units eliminated (Russian Cossacks
 *     not counted for the French); 2 Iron Will counters for Prussian units only.</li>
 * <li>M509 Lindenau: the French reinforcement roll onto the bridge.</li>
 * <li>M511 Möckern (French Left): 4 Iron Will counters (the battle notes).</li>
 * <li>M516 Orthez (French Right): turn-start temporary banners are never cumulative, the two the French start with
 *     included; St. Boes' start banner is lost as soon as the Allies are in the village.</li>
 * <li>MB03 Tolentino: the Chienti impassable but for the bridge and ford, the Cassone stream with no effect on
 *     infantry, the Potenza a fordable stream; 7 banners, Neapolitans first, the commanders and Tactician cards.</li>
 * </ul>
 * Run: java -cp &lt;classes&gt; ccnue.engine.ScenarioAnswersTest (ALL OK).
 */
public class ScenarioAnswersTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static Scenario scen(String code) { for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(code)) return s; } throw new IllegalStateException(code); }
  /** A started game, new (SCEN_1110) or as games before it began. */
  static Game game(String code, boolean old, long seed) {
    boolean was = Game.legacyStart; Game.legacyStart = old;
    try { Game g = new Game(scen(code), new Random(seed)); g.start(new HashSet<>(Collections.singleton("DECK:GMT90"))); return g; }
    finally { Game.legacyStart = was; }
  }
  static String key(Game g) { Decision d = g.decision(); return d == null || d.msg == null ? "" : d.msg.key; }
  static List<Piece> units(Game g, Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : g.pieces) if (p.side == s && !p.isLeader() && !p.gone && p.hex != null) l.add(p); return l; }
  static int logged(Game g, String k) { int n = 0; for (Msg m : g.logMsgs()) if (k.equals(m.key)) n++; return n; }

  public static void main(String[] a) {
    ck01(); m507(); m509(); m511(); m516(); mb03(); ironWillPrussian();
    System.out.println(fail == 0 ? "ScenarioAnswersTest ALL OK (" + pass + ")" : "ScenarioAnswersTest FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }

  /** The French hand after each French turn (until the battle ends or n turns). */
  static List<Integer> frenchHands(Game g, int turns, long seed) {
    List<Integer> l = new ArrayList<>(); Random r = new Random(seed);
    for (int i = 0; i < 20000 && g.phase() != Game.Phase.OVER && l.size() < turns; i++) {
      Side was = g.active(); int t = g.turn();
      RandomPlayer.step(g, r);
      if (was == Side.BOTTOM && g.turn() != t && g.phase() != Game.Phase.OVER) l.add(g.hand(Side.BOTTOM).size());
    }
    return l;
  }
  static void ck01() {
    for (long seed = 1; seed <= 6; seed++) {
      Game g = game("CK01", false, seed);
      check(g.hand(Side.BOTTOM).size() == 1 && g.hand(Side.TOP).size() == 5, "CK01: the French start with 1 card, the British 5");
      List<Integer> h = frenchHands(g, 6, seed);
      if (h.size() < 2) continue;
      check(h.get(0) == 2, "CK01: two cards drawn at the end of the first French turn (hand " + h + ")");
      check(h.get(1) == 3, "CK01: three cards after the second French turn (hand " + h + ")");
      boolean capped = true; for (int i = 2; i < h.size(); i++) if (h.get(i) != 3) capped = false;
      check(capped, "CK01: then one card a turn, three in hand (" + h + ")");
      check(logged(g, "log.handGrow") >= 2, "CK01: the further draws are logged");
      Game o = game("CK01", true, seed);
      List<Integer> oh = frenchHands(o, 3, seed);
      check(oh.isEmpty() || oh.get(0) == 1, "CK01: a game begun before SCEN_1110 draws one card a turn (" + oh + ")");
    }
  }

  static void m507() {
    { // the Allies: 7 French cavalry and artillery
      Game g = game("M507", false, 3);
      List<Piece> fr = new ArrayList<>(); for (Piece p : units(g, Side.BOTTOM)) if (p.arm() != Arm.INFANTRY) fr.add(p);
      check(fr.size() >= 7, "M507: at least 7 French cavalry and artillery units (" + fr.size() + ")");
      Piece inf = null; for (Piece p : units(g, Side.BOTTOM)) if (p.arm() == Arm.INFANTRY) inf = p;
      g.eliminate(inf, Side.TOP, "eliminated");
      for (int i = 0; i < 6; i++) g.eliminate(fr.get(i), Side.TOP, "eliminated");
      check(g.phase() != Game.Phase.OVER, "M507: not over at 6 cavalry and artillery (and an infantry unit)");
      g.eliminate(fr.get(6), Side.TOP, "eliminated");
      check(g.phase() == Game.Phase.OVER && g.winner() == Side.TOP && "sudden-death".equals(g.endReason), "M507: the seventh wins for the Allies");
    }
    { // the French: 7 Allied cavalry and artillery, the Cossacks not counted
      Game g = game("M507", false, 4);
      List<Piece> cos = new ArrayList<>(), other = new ArrayList<>();
      for (Piece p : units(g, Side.TOP)) if (p.arm() != Arm.INFANTRY) (p.type.is(Trait.COSSACK) ? cos : other).add(p);
      check(cos.size() == 3 && other.size() >= 7, "M507: 3 Cossacks and 7+ other Allied cavalry and artillery (" + cos.size() + ", " + other.size() + ")");
      for (Piece p : cos) g.eliminate(p, Side.BOTTOM, "eliminated");
      for (int i = 0; i < 6; i++) g.eliminate(other.get(i), Side.BOTTOM, "eliminated");
      check(g.phase() != Game.Phase.OVER, "M507: Cossacks do not count (3 Cossacks and 6 others)");
      g.eliminate(other.get(6), Side.BOTTOM, "eliminated");
      check(g.phase() == Game.Phase.OVER && g.winner() == Side.BOTTOM, "M507: the seventh wins for the French");
    }
    { // Iron Will: 2 counters, Prussian units only
      Game g = game("M507", false, 5);
      check(g.ironWill(Side.TOP) == 2, "M507: 2 Iron Will counters (" + g.ironWill(Side.TOP) + ")");
      Piece pru = null, rus = null; for (Piece p : units(g, Side.TOP)) { if (p.nation == Nation.PRUSSIAN) pru = p; if (p.nation == Nation.RUSSIAN) rus = p; }
      check(g.ironWillFor(pru) == 2 && g.ironWillFor(rus) == 0, "M507: Iron Will for Prussian units only");
    }
    { // a game begun before: no Sudden Death rule, no counters
      Game g = game("M507", true, 3);
      check(g.ironWill(Side.TOP) == 0, "M507 old game: no Iron Will counters");
      List<Piece> fr = new ArrayList<>(); for (Piece p : units(g, Side.BOTTOM)) if (p.arm() != Arm.INFANTRY) fr.add(p);
      for (int i = 0; i < 7; i++) g.eliminate(fr.get(i), Side.TOP, "eliminated");
      check(!"sudden-death".equals(g.endReason), "M507 old game: no Sudden Death");
    }
  }

  static void m509() {
    Scenario.Reinforce r = scen("M509").reinforce.get(Side.BOTTOM);
    check(r != null && r.hex.equals(Board.parse("7,9")) && r.dice == 3, "M509: the reinforcement roll onto the bridge, 3 dice");
    Face I = Face.INFANTRY, C = Face.CAVALRY, A = Face.ARTILLERY, F = Face.FLAG, S = Face.SABRE;
    Object[][] t = { { I, I, F, "LN" }, { I, I, I, "LT" }, { C, C, S, "LC" }, { C, C, C, "HC" }, { A, A, I, "FA" }, { A, A, A, "HA" },
                     { I, C, A, null }, { F, F, S, null }, { S, S, S, null }, { F, F, F, null }, { I, C, C, "LC" } };
    for (Object[] x : t) {
      String got = SpecialRules.reinforcement(r, Arrays.asList((Face) x[0], (Face) x[1], (Face) x[2]));
      check(Objects.equals(got, x[3]), "M509: " + x[0] + " " + x[1] + " " + x[2] + " gives " + x[3] + " (" + got + ")");
    }
    int rolls = 0, placed = 0, blocked = 0, games = 0;
    for (long seed = 1; seed <= 6; seed++) {
      Game g = game("M509", false, seed); Random rnd = new Random(seed); games++;
      for (int i = 0; i < 6000 && g.phase() != Game.Phase.OVER; i++) {
        if ("prompt.reinfRoll".equals(key(g))) {
          check(g.active() == Side.BOTTOM && g.decision().options.equals(Collections.singletonList("REINF_ROLL")), "M509: the French roll, before the card");
          Piece onBridge = g.unitAt(r.hex); int n = g.pieces().size();
          g.apply(new Action(Action.Type.RESPOND, "REINF_ROLL")); rolls++;
          check(g.decision() != null && (g.decision().kind == Decision.Kind.PLAY_CARD || g.phase() == Game.Phase.OVER), "M509: then the Command card");
          if (g.pieces().size() > n) {
            placed++; Piece p = g.pieces().get(g.pieces().size() - 1);
            check(onBridge == null && r.hex.equals(p.hex) && p.side == Side.BOTTOM && p.nation == Nation.FRENCH, "M509: a French unit placed on the empty bridge");
          } else if (onBridge != null) blocked++;
          continue;
        }
        RandomPlayer.step(g, rnd);
      }
      Game h = Game.replay(g.scenario, g.encodedHistory());
      check(h.pieces().size() == g.pieces().size() && h.log().equals(g.log()), "M509: the game replays identically (seed " + seed + ")");
      Game o = game("M509", true, seed); Random ro = new Random(seed); boolean asked = false;
      for (int i = 0; i < 400 && o.phase() != Game.Phase.OVER; i++) { if ("prompt.reinfRoll".equals(key(o))) asked = true; RandomPlayer.step(o, ro); }
      check(!asked, "M509: no reinforcement roll in a game begun before SCEN_1110");
    }
    check(rolls > games && placed > 0, "M509: rolls made (" + rolls + ") and units placed (" + placed + ", " + blocked + " blocked)");
  }

  static void m511() {
    check(game("M511", false, 1).ironWill(Side.TOP) == 4, "M511: 4 Iron Will counters (the battle notes)");
    check(game("M511", true, 1).ironWill(Side.TOP) == 2, "M511: a game begun before keeps 2");
  }

  static void m516() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("M516", old, 2);
      if (old) { g.scoreObjectives(Side.BOTTOM); g.refreshObjectives(); }   // before OBJ_HELD_START the Church came at the first French turn start
      int fr = g.banners(Side.BOTTOM);
      if (!old) check(fr == 2, "M516: the French start with 2 banners (the Church and St. Boes) (" + fr + ")");
      for (int i = 0; i < 4; i++) { g.scoreObjectives(Side.BOTTOM); g.refreshObjectives(); }
      check(g.banners(Side.BOTTOM) == fr, "M516" + (old ? " old game" : "") + ": the start banners are not cumulative over turn starts (" + g.banners(Side.BOTTOM) + ")");
      // an Allied unit on a hill: one banner however many turn starts
      Hex hill = Board.parse("4,7"); Piece f = g.unitAt(hill); if (f != null) f.hex = null;
      Piece b = units(g, Side.TOP).get(0); b.hex = hill; int al = g.banners(Side.TOP);
      for (int i = 0; i < 4; i++) { g.scoreObjectives(Side.TOP); g.refreshObjectives(); }
      check(g.banners(Side.TOP) == al + 1, "M516: the hill banner once, not each turn start (" + (g.banners(Side.TOP) - al) + ")");
    }
    // St. Boes: the start banner is lost when the Allies enter the village (before any French turn start)
    Game g = game("M516", false, 2); int fr = g.banners(Side.BOTTOM);
    Hex boes = Board.parse("10,9"); Piece f = g.unitAt(boes); if (f != null) f.hex = null;
    units(g, Side.TOP).get(0).hex = boes; g.refreshObjectives();
    check(g.banners(Side.BOTTOM) == fr - 1, "M516: St. Boes' banner lost at once when the Allies enter (" + g.banners(Side.BOTTOM) + ")");
    g.scoreObjectives(Side.BOTTOM); g.refreshObjectives();
    check(g.banners(Side.BOTTOM) == fr - 1, "M516: not regained while they are there");
    g.unitAt(boes).hex = null; g.scoreObjectives(Side.BOTTOM);
    check(g.banners(Side.BOTTOM) == fr, "M516: regained at the French turn start once they have gone, and only one");
  }

  /** IW_PRUSSIAN (Mark, 11 Nov 2026: "Iron Will should be Prussian-only wherever an army mixes nations"). */
  static void ironWillPrussian() {
    for (String code : new String[] { "EPIC10", "BH05", "M507" }) {
      Game g = game(code, false, 7);
      check(g.mixedArmy(Side.TOP) && g.ironWill(Side.TOP) > 0, code + ": a mixed army with Iron Will counters");
      Piece pru = null, other = null; for (Piece p : units(g, Side.TOP)) { if (p.nation == Nation.PRUSSIAN) pru = p; else other = p; }
      check(g.ironWillFor(other) == 0, code + ": a " + other.nation + " unit is refused Iron Will");
      check(g.ironWillFor(pru) == g.ironWill(Side.TOP), code + ": a Prussian unit may use it (" + g.ironWillFor(pru) + ")");
      if (!code.equals("M507")) {
        Game o = game(code, true, 7);
        check(o.ironWillFor(o.piece(other.id)) == o.ironWill(Side.TOP), code + ": a game begun before IW_PRUSSIAN keeps the old way");
      }
    }
    { // GX02: the Prussian commander's counters after the Flank March, on a British, Portuguese and Prussian side
      Game g = game("GX02", false, 7);
      check(g.mixedArmy(Side.TOP), "GX02: the Allied army is mixed");
      g.ironWill.put(Side.TOP, 3);
      Piece pru = null, brit = null; for (Piece p : g.pieces) if (p.side == Side.TOP && !p.isLeader()) { if (p.nation == Nation.PRUSSIAN) pru = p; if (p.nation == Nation.BRITISH) brit = p; }
      check(g.ironWillFor(brit) == 0 && g.ironWillFor(pru) > 0, "GX02: the British refused, the Prussians may");
    }
    for (String code : new String[] { "P401", "EPIC20", "M511" }) {   // all Prussian: unaffected
      Game g = game(code, false, 7);
      Piece pru = units(g, Side.TOP).get(0);
      check(!g.mixedArmy(Side.TOP) && g.ironWillFor(pru) == g.ironWill(Side.TOP) && g.ironWill(Side.TOP) > 0, code + ": an all-Prussian side unaffected");
    }
  }

  static void mb03() {
    Game g = game("MB03", false, 1);
    Board b = g.board;
    for (String h : new String[] { "3,2", "3,3", "2,4", "2,5", "2,6", "3,7", "3,8" }) check(b.terrain(Board.parse(h)) == Terrain.RIVER, "MB03: the Chienti impassable at " + h);
    check(b.terrain(Board.parse("3,1")) == Terrain.BRIDGE && b.terrain(Board.parse("3,9")) == Terrain.FORD, "MB03: the Chienti's bridge and ford");
    Piece inf = null, cav = null; for (Piece p : units(g, Side.BOTTOM)) { if (p.arm() == Arm.INFANTRY) inf = p; if (p.arm() == Arm.CAVALRY) cav = p; }
    for (String h : new String[] { "4,4", "4,5", "4,6", "5,6" }) {
      Hex x = Board.parse(h);
      check(b.terrain(x) == Terrain.FORDABLE_RIVER && "Cassone stream".equals(b.feature(x)), "MB03: the Cassone stream at " + h);
      check(!g.impassable(x, inf) && !g.stopsAt(x, inf) && g.stopsAt(x, cav), "MB03: the stream stops cavalry, not infantry, at " + h);
    }
    for (String h : new String[] { "10,1", "10,2", "10,3", "9,4", "10,5", "10,6", "10,7", "11,9" }) {
      Hex x = Board.parse(h);
      check(b.terrain(x) == Terrain.FORDABLE_RIVER && "Potenza".equals(b.feature(x)) && g.stopsAt(x, inf), "MB03: the Potenza a fordable stream at " + h);
    }
    check(g.scenario.banners == 7 && g.scenario.first == Side.BOTTOM && g.active() == Side.BOTTOM, "MB03: 7 banners, the Neapolitans move first");
    check(g.tacticianHand(Side.TOP).size() == 3 && g.tacticianHand(Side.BOTTOM).size() == 2, "MB03: 3 and 2 Tactician cards");
    check("Bianchi".equals(g.scenario.commander.get(Side.TOP)) && "Murat".equals(g.scenario.commander.get(Side.BOTTOM)), "MB03: Bianchi and Murat");
    Game o = game("MB03", true, 1);
    check(o.scenario.banners == 6 && o.active() == Side.TOP && o.tacticianHand(Side.TOP).isEmpty(), "MB03 old game: 6 banners, the Austrians first, no Tactician cards");
    check(o.board.terrain(Board.parse("10,5")) == Terrain.FORD && o.board.terrain(Board.parse("4,5")) == Terrain.FORD && o.stopsAt(Board.parse("4,6"), inf), "MB03 old game: the fords and the stream as they were");
    Scenario fresh = scen("MB03");
    check(fresh.banners == 7 && fresh.oldLines.size() == 6, "MB03: the parsed scenario is not changed by an old game");
  }
}

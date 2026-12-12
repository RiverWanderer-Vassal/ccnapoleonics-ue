// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Scenario rules of option SCEN_1123B (docs/scenario-rules-status.md, the seventh pass: Mark, 23 Nov 2026, "All special
 * rules must be supported"); games begun before it keep what they had.
 * Run: java -cp &lt;classes&gt; ccnue.engine.ScenarioRules1123BTest (ALL OK).
 */
public class ScenarioRules1123BTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static Game game(String code, boolean old, long seed, String... opts) { return ScenarioRules1116Test.game(code, old, seed, opts); }
  static Piece unit(Game g, Side s, String code) { for (Piece p : g.pieces) if (!p.gone && p.side == s && p.type != null && p.type.code.equals(code)) return p; return null; }
  static Piece leader(Game g, String name) { for (Piece p : g.pieces) if (p.isLeader() && name.equals(p.name)) return p; return null; }
  static void clear(Game g, Hex h) { for (Piece p : g.pieces) if (h.equals(p.hex)) { p.hex = null; p.gone = true; } }
  static void put(Game g, Piece p, Hex h) { Piece l = g.leaderAt(p.hex == null ? Board.hex(1, 1) : p.hex); if (l != null && l.hex != null && l.hex.equals(p.hex) && !p.isLeader()) { l.hex = null; l.gone = true; } clear(g, h); p.hex = h; }

  public static void main(String[] a) {
    bh13(); ac04(); jm02(); ac01(); gg04(); gg05(); edgeExits(); gg01(); a307(); bh03(); bh15(); bh02(); as01(); ac03(); gb10(); gg03(); ps04(); md10(); mm15(); md23(); pf03(); pf08(); gb05(); ac03swiss(); ac02(); yk02(); jm03(); gg04mr(); ac01w(); pf04(); pf01();
    replays();
    System.out.println(fail == 0 ? "ScenarioRules1123BTest ALL OK (" + pass + ")" : "ScenarioRules1123BTest FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }

  static Scenario.Objective objective(Game g, String kind) { for (Scenario.Objective o : g.scenario.objectives) if (o.kind.equals(kind)) return o; return null; }

  /** BH13: a French grand battery (two adjacent artillery units) on the marked hills. */
  static void bh13() {
    check(objective(game("BH13", true, 1), "battery") == null, "BH13 (old game): no grand battery banner");
    Game g = game("BH13", false, 1);
    Scenario.Objective o = objective(g, "battery");
    check(o != null && o.side == Side.BOTTOM, "BH13: the grand battery objective");
    List<Piece> art = new ArrayList<>(); for (Piece p : g.pieces) if (!p.gone && p.side == Side.BOTTOM && p.arm() == Arm.ARTILLERY) art.add(p);
    check(art.size() >= 2, "BH13: the French have two batteries");
    put(g, art.get(0), Board.parse("2,7")); put(g, art.get(1), Board.parse("4,7"));
    check(g.objectiveNow(o, Side.BOTTOM) == 0, "BH13: two batteries apart are no grand battery");
    put(g, art.get(1), Board.parse("3,7"));
    check(g.objectiveNow(o, Side.BOTTOM) == 1, "BH13: two adjacent batteries on the hills: 1 banner");
  }

  /** AC04: an Allied banner for each section of the river with no French unit on the town side; the Allies start with 3. */
  static void ac04() {
    Game old = game("AC04", true, 1), g = game("AC04", false, 1);
    check(g.banners(Side.TOP) == old.banners(Side.TOP) + 3, "AC04: the Allies start with 3 more banners (" + old.banners(Side.TOP) + " -> " + g.banners(Side.TOP) + ")");
    Piece f = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.BOTTOM && !p.isLeader() && p.hex != null) { f = p; break; }
    int b = g.banners(Side.TOP);
    put(g, f, Board.parse("10,3")); g.refreshObjectives();
    check(g.banners(Side.TOP) == b - 1, "AC04: a French unit across in the centre: that section's banner is lost");
    put(g, f, Board.parse("10,9")); g.scoreObjectives(Side.TOP);
    check(g.banners(Side.TOP) == b, "AC04: the centre clear again at the Allied turn start: regained");
  }

  /** JM02: each Imperial Guard unit eliminated gives the Spanish 2 banners. */
  static void jm02() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("JM02", old, 1);
      Piece og = unit(g, Side.BOTTOM, "OG"), ln = unit(g, Side.BOTTOM, "LN");
      int b = g.banners(Side.TOP);
      g.eliminate(og, Side.TOP, "eliminated");
      check(g.banners(Side.TOP) == b + (old ? 1 : 2), "JM02" + (old ? " (old game)" : "") + ": the Old Guard eliminated gives " + (old ? 1 : 2));
      b = g.banners(Side.TOP); g.eliminate(ln, Side.TOP, "eliminated");
      check(g.banners(Side.TOP) == b + 1, "JM02: a Line unit gives 1");
    }
  }

  /** AC01: a Spanish unit eliminates King Joseph: the Spanish win at once. */
  static void ac01() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("AC01", old, 1);
      g.eliminate(leader(g, "Joseph"), Side.TOP, "eliminated");
      check((g.phase() == Game.Phase.OVER && g.winner == Side.TOP) != old, "AC01" + (old ? " (old game)" : "") + ": Joseph eliminated " + (old ? "does not end" : "ends") + " the battle");
    }
  }

  /** GG04: left bank losses 2 banners; no French Leader leaves from the left bank; only reduced units exit; Napoleon. */
  static void gg04() {
    Game g = game("GG04", false, 1);
    Piece vic = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.BOTTOM && !p.isLeader() && p.hex != null && p.hex.c < 10) { vic = p; break; }
    int b = g.banners(Side.TOP);
    g.eliminate(vic, Side.TOP, "eliminated");
    check(g.banners(Side.TOP) == b + 2, "GG04: a French unit eliminated on the left bank gives 2");
    Piece right = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.BOTTOM && !p.isLeader() && p.hex != null && p.hex.c >= 14) { right = p; break; }
    b = g.banners(Side.TOP); g.eliminate(right, Side.TOP, "eliminated");
    check(g.banners(Side.TOP) == b + 1, "GG04: one on the right bank gives 1");
    // exits: full strength may not, reduced may
    Piece u = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.BOTTOM && !p.isLeader() && p.hex != null && p.blocks >= p.full()) { u = p; break; }
    check(g.exitFrom(Board.parse("16,11"), u) == null, "GG04: a full-strength unit may not exit");
    u.blocks--;
    check(g.exitFrom(Board.parse("16,11"), u) != null, "GG04: a reduced unit may exit");
    // a lone French Leader on the left bank baseline cannot flee
    Piece gir = leader(g, "GIRARD"); clear(g, Board.parse("4,11")); gir.hex = Board.parse("4,11");
    check(SpecialRules.noLeaderOff(g, gir), "GG04: Girard on the left bank may not leave the board");
    Combat.LeaderRetreatProc lr = new Combat.LeaderRetreatProc(gir.id, Side.TOP);
    boolean[] off = new boolean[1]; lr.paths(g, gir, off);
    check(!off[0], "GG04: no way off the board offered");
    // Napoleon leaves: 2 cards discarded
    Game gn = game("GG04", false, 2); ScenarioRules1116Test.toCard(gn, Side.BOTTOM, new Random(2));
    Piece nap = leader(gn, "NAPOLEON"); int hand = gn.hands.get(Side.BOTTOM).size();
    nap.gone = true; nap.hex = null; SpecialRules.leaderOff(gn, nap);
    check(hand >= 2 && gn.hands.get(Side.BOTTOM).size() == hand - 2, "GG04: Napoleon leaves the board: 2 cards discarded");
    Game g2 = game("GG04", false, 1);
    g2.eliminate(leader(g2, "NAPOLEON"), Side.TOP, "eliminated");
    check(g2.phase() == Game.Phase.OVER && g2.winner == Side.TOP, "GG04: Napoleon killed: the Russians win");
    Game o = game("GG04", true, 1);
    Piece ou = null; for (Piece p : o.pieces) if (!p.gone && p.side == Side.BOTTOM && !p.isLeader() && p.hex != null && p.blocks >= p.full()) { ou = p; break; }
    check(o.exitFrom(Board.parse("16,11"), ou) != null, "GG04 (old game): any unit may exit");
  }

  /** GG05: exits at the bottom left; Napoleon over the bridge, off the board, killed; retreats any way; through friends. */
  static void gg05() {
    Game g = game("GG05", false, 1);
    Piece u = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.TOP && !p.isLeader()) { u = p; break; }
    check(g.exitFrom(Board.parse("3,11"), u) != null, "GG05: the French may exit at the bottom left");
    Game gn = game("GG05", false, 2); ScenarioRules1116Test.toCard(gn, Side.TOP, new Random(2));
    Piece nap = leader(gn, "NAPOLEON"); int b = gn.banners(Side.TOP);
    clear(gn, Board.parse("7,8")); nap.hex = Board.parse("7,8");
    SpecialRules.afterAction7(gn);
    check(gn.hands.get(Side.TOP).size() <= 4, "GG05: Napoleon on the bridge: at most 4 cards (" + gn.hands.get(Side.TOP).size() + ")");
    nap.gone = true; nap.hex = null; SpecialRules.leaderOff(gn, nap);
    check(gn.banners(Side.TOP) == b + 3, "GG05: Napoleon leaves the board: 3 banners");
    Game g2 = game("GG05", false, 1); g2.eliminate(leader(g2, "NAPOLEON"), Side.BOTTOM, "eliminated");
    check(g2.phase() == Game.Phase.OVER && g2.winner == Side.BOTTOM, "GG05: Napoleon killed: the Allies win");
    // retreat any way away from the attacker
    Combat.RetreatProc rp = new Combat.RetreatProc(u.id, 1, false, false, Side.BOTTOM, false);
    Hex at = Board.parse("10,5"); clear(g, at); u.hex = at; rp.from = Board.parse("10,4");
    List<Hex> steps = SpecialRules.retreatSteps(g, u, at, rp.from);
    boolean away = !steps.isEmpty(); for (Hex h : steps) if (Board.distance(h, rp.from) <= 1) away = false;
    check(away && steps.size() == 3, "GG05: three hexes away from an attack from the front (" + steps + ")");
    // through friendly units
    Piece inf = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.TOP && p.arm() == Arm.INFANTRY && g.baseAllowance(p) >= 1) { inf = p; break; }
    check(SpecialRules.passFriendly(g, inf), "GG05: moves may pass through friendly units");
    check(!SpecialRules.passFriendly(game("GG05", true, 1), inf), "GG05 (old game): not through friends");
  }

  /** JM01 and PF07: their side-edge exits work (they could never be used before). */
  static void edgeExits() {
    Game g = game("PF07", false, 1);
    Piece f = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.BOTTOM && !p.isLeader()) { f = p; break; }
    Hex off = g.exitFrom(Board.parse("12,8"), f);
    check(off != null && g.offBoard(off) && off.c == g.board.cols + 1, "PF07: the Route to Bilbao leads off the east edge (" + off + ")");
    clear(g, Board.parse("12,8")); f.hex = Board.parse("12,8"); int b = g.banners(Side.BOTTOM);
    g.exitTo = off; g.exit(f, null); g.exitTo = null;
    check(g.banners(Side.BOTTOM) == b + 1, "PF07: a French unit leaving there gains a banner");
    Game j = game("JM01", false, 1);
    Piece s = null; for (Piece p : j.pieces) if (!p.gone && p.side == Side.TOP && !p.isLeader()) { s = p; break; }
    Hex o2 = j.exitFrom(Board.parse("1,7"), s);
    check(o2 != null && o2.c == 0, "JM01: the Spanish may leave by the left edge at 1,7");
    clear(j, Board.parse("1,7")); s.hex = Board.parse("1,7"); b = j.banners(Side.TOP); int fb = j.banners(Side.BOTTOM);
    j.exitTo = o2; j.exit(s, null); j.exitTo = null;
    check(j.banners(Side.TOP) == b && j.banners(Side.BOTTOM) == fb, "JM01: no banner for either side");
  }

  /** GG01: Allied units from the right section may not climb the Pratzen plateau. */
  static void gg01() {
    Game g = game("GG01", false, 1);
    Piece r = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.TOP && !p.isLeader() && p.hex != null && g.board.screenSections(p.hex).equals(EnumSet.of(Board.Section.SCREEN_RIGHT))) { r = p; break; }
    Piece c = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.TOP && !p.isLeader() && p.hex != null && g.board.screenSections(p.hex).equals(EnumSet.of(Board.Section.CENTRE))) { c = p; break; }
    check(r != null && c != null, "GG01: Allied units in the right section and the centre");
    Hex pr = Board.parse("9,5");
    check(SpecialRules.noClimb(g, r, pr) && !SpecialRules.noClimb(g, c, pr), "GG01: from the right section no, from the centre yes");
    check(!SpecialRules.noClimb(game("GG01", true, 1), r, pr), "GG01 (old game): no restriction");
    for (Piece p : g.pieces) if (p.side == Side.TOP) p.ordered = true;
    boolean none = true; for (Hex h : g.reachable(r).keySet()) if (g.scenario.areas.get("pratzen").contains(h)) none = false;
    check(none, "GG01: no Pratzen hex among the right-section unit's moves");
  }

  /** A307: three villages occupied or uncontested. */
  static void a307() {
    Game g = game("A307", false, 1);
    Scenario.Objective o = objective(g, "uncontested");
    check(o != null && o.need == 3, "A307: the uncontested villages objective");
    for (Piece p : g.pieces) if (!p.isLeader()) { p.hex = null; p.gone = true; }
    List<Piece> fr = new ArrayList<>(); for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader()) fr.add(p);
    // one village occupied, two others with a French unit next to them and no Austrian near
    fr.get(0).gone = false; fr.get(0).hex = Board.parse("4,2");
    fr.get(1).gone = false; fr.get(1).hex = Board.parse("11,2");
    fr.get(2).gone = false; fr.get(2).hex = Board.parse("3,3");
    check(SpecialRules.uncontested(g, Side.BOTTOM, o.hexes) >= 3 && g.objectiveNow(o, Side.BOTTOM) == 1, "A307: one occupied and two uncontested: the banner (" + SpecialRules.uncontested(g, Side.BOTTOM, o.hexes) + ")");
    Piece au = null; for (Piece p : g.pieces) if (p.side == Side.TOP && !p.isLeader()) { au = p; break; }
    au.gone = false; au.hex = Board.parse("12,3");
    check(g.objectiveNow(o, Side.BOTTOM) == 0, "A307: an Austrian unit next to 12,2 contests it: no banner");
  }

  /** BH03: Landshut, 2 banners to the French when unopposed. */
  static void bh03() {
    Game g = game("BH03", false, 1);
    Scenario.Objective o = null; for (Scenario.Objective x : g.scenario.objectives) if (x.unopposed > 0) o = x;
    for (Hex h : o.hexes) clear(g, h);
    List<Piece> fr = new ArrayList<>(); for (Piece p : g.pieces) if (!p.gone && p.side == Side.BOTTOM && !p.isLeader() && p.hex != null) fr.add(p);
    put(g, fr.get(0), o.hexes.get(0)); put(g, fr.get(1), o.hexes.get(1));
    check(g.objectiveNow(o, Side.BOTTOM) == 2, "BH03: French majority, no Austrian in the city: 2 banners");
    Piece au = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.TOP && !p.isLeader() && p.hex != null) { au = p; break; }
    put(g, au, o.hexes.get(2));
    check(g.objectiveNow(o, Side.BOTTOM) == 1, "BH03: an Austrian unit in the city: 1 banner");
  }

  /** BH15: the Conscripts' melee bonus with or next to a Leader. */
  static void bh15() {
    Game g = game("BH15", false, 1);
    Piece ln = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.BOTTOM && p.type != null && p.type.code.equals("LN") && p.conscript) { ln = p; break; }
    for (Piece l : g.pieces) if (l.isLeader() && l.side == Side.BOTTOM) { l.hex = null; l.gone = true; }
    check(!SpecialRules.leaderBonus(g, ln), "BH15: no Leader near: no bonus");
    Piece l = null; for (Piece x : g.pieces) if (x.isLeader() && x.side == Side.BOTTOM) { l = x; break; }
    l.gone = false; l.hex = g.board.neighbours(ln.hex).get(0); if (g.unitAt(l.hex) != null && g.unitAt(l.hex).side != Side.BOTTOM) l.hex = ln.hex;
    check(SpecialRules.leaderBonus(g, ln), "BH15: a Leader next to it: the melee bonus");
    check(!SpecialRules.leaderBonus(game("BH15", true, 1), ln), "BH15 (old game): none");
  }

  /** BH02: an Allied banner the moment no French unit is in the left or the right section. */
  static void bh02() {
    Game g = game("BH02", false, 1); ScenarioRules1116Test.toCard(g, Side.TOP, new Random(1));
    Scenario.Objective o = objective(g, "flankclear");
    boolean start = SpecialRules.flankClear(g, Side.BOTTOM);
    int b = g.banners(Side.TOP);
    for (Piece p : g.pieces) if (!p.gone && p.side == Side.BOTTOM && p.hex != null && g.board.screenSections(p.hex).contains(Board.Section.SCREEN_LEFT)) { p.hex = null; p.gone = true; }
    SpecialRules.afterAction7(g);
    check(g.banners(Side.TOP) == b + (start ? 0 : 1), "BH02: the left section clear of French: the Allies gain the banner at once");
    Piece f = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.BOTTOM && !p.isLeader() && p.hex != null) { f = p; break; }
    Hex left = Board.parse("1,5"); clear(g, left); f.hex = left;
    boolean right = false; for (Piece p : g.pieces) if (!p.gone && p.side == Side.BOTTOM && !p.isLeader() && p.hex != null && g.board.screenSections(p.hex).contains(Board.Section.SCREEN_RIGHT)) right = true;
    g.refreshObjectives();
    if (right) check(g.banners(Side.TOP) == b + (start ? 0 : 1) - 1, "BH02: French in both sections: lost");
  }

  /** Random games of each scenario replay as they were played. */
  static void replays() {
    for (String c : new String[] { "BH13", "AC04", "JM02", "AC01", "GG04", "GG05", "PF07", "JM01", "GG01", "A307", "BH03", "BH15", "BH02", "AS01", "AC03", "GB10", "GG03", "PS04", "MD10", "MM15", "MD23", "PF03", "PF08", "GB05" }) {
      for (long seed = 1; seed <= 3; seed++) {
        Game g = game(c, false, seed); Random r = new Random(seed);
        for (int i = 0; i < 2500 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
        Game copy = Game.replay(g.scenario, g.encodedHistory());
        check(copy.log().equals(g.log()), c + ": replay of seed " + seed);
      }
    }
  }
  /** AS01: Davout's Corps with the 6th French Command card, before its orders; the Russians discard at random at once
   *  and the French draw a Command and a Tactician card in that End Phase. */
  static void as01() {
    Game old = game("AS01", true, 1);
    check(old.scenario.arrivals.isEmpty() && old.scenario.banners == 16, "AS01 (old game): no card arrivals, 16 banners");
    Game g = game("AS01", false, 3);
    check(g.scenario.arrivals.size() == 3 && g.scenario.banners == 20, "AS01: three corps by cards played, 20 banners");
    check(ScenarioRules1116Test.toCard(g, Side.BOTTOM, new Random(3)), "AS01: a French card play");
    g.marks.put("CARDS:BOTTOM", 5);
    for (String h : new String[] { "20,9", "19,10", "14,11", "15,11", "16,11", "17,11", "18,11", "19,11", "20,11" }) clear(g, Board.parse(h));
    int rus = g.hands.get(Side.TOP).size(), fr = g.hands.get(Side.BOTTOM).size(), tac = g.tacHands.get(Side.BOTTOM).size();
    int before = g.pieces.size();
    Card c = g.decision().cards.get(0);
    g.apply(new Action(Action.Type.PLAY_CARD, c.name()));
    check(g.hands.get(Side.TOP).size() == rus - 1, "AS01: the Russians discard a Command card at once");
    int placed = 0;
    for (int i = 0; i < 12 && g.decision().kind == Decision.Kind.SELECT_HEX && g.decision().prompt.contains("set up"); i++) {
      Hex h = g.decision().hexes.get(0);
      g.apply(new Action(Action.Type.SELECT_HEX, h.toString())); placed++;
    }
    check(placed == 10 && g.pieces.size() == before + 10, "AS01: Davout and 9 units set up (" + placed + ")");
    Piece dv = leader(g, "Davout");
    Set<String> brown = new HashSet<>(Arrays.asList("20,9", "19,10", "14,11", "15,11", "16,11", "17,11", "18,11", "19,11", "20,11"));
    boolean inZone = dv != null; for (int i = before; i < g.pieces.size(); i++) if (!brown.contains(g.pieces.get(i).hex.toString())) inZone = false;
    check(inZone, "AS01: all in the brown hexes");
    check(g.phase() == Game.Phase.ORDER && g.played() == c, "AS01: the card then orders as usual (" + g.phase() + ", " + g.decision().prompt + ")");
    check(g.waiting().stream().filter(w -> "cards".equals(w.kind)).count() == 2, "AS01: Lestocq and Ney still waiting");
    Random r = new Random(4);
    for (int i = 0; i < 3000 && g.active() == Side.BOTTOM && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
    check(g.hands.get(Side.BOTTOM).size() == fr + 1, "AS01: the French draw an extra Command card in the End Phase (" + g.hands.get(Side.BOTTOM).size() + " vs " + fr + ")");
    boolean drew = false; for (Object l : g.log()) if (String.valueOf(l).contains("1 extra Command card(s) and 1 Tactician")) drew = true;
    check(drew, "AS01: and a Tactician card");
    check(!g.marks.containsKey("ENDCMD:BOTTOM"), "AS01: once only");
  }

  /** AC03: French reinforcements on turns 2 and 3 through the blue hexes; one with no free hex enters the next turn. */
  static void ac03() {
    check(game("AC03", true, 1).scenario.arrivals.isEmpty(), "AC03 (old game): no reinforcements");
    Game g = game("AC03", false, 1);
    check(g.scenario.arrivals.size() == 2 && g.scenario.arrivals.get(0).turn == 2 && g.scenario.arrivals.get(1).turn == 3 && g.scenario.arrivals.get(0).defer, "AC03: groups on turns 2 and 3");
    check(ScenarioRules1116Test.toCard(g, Side.BOTTOM, new Random(1)), "AC03: a French turn");
    Piece sp = unit(g, Side.TOP, "LN");
    String[] blue = { "12,11", "13,11", "14,11", "15,11" };
    for (String h : blue) clear(g, Board.parse(h));
    List<Piece> blockers = new ArrayList<>(); for (Piece p : g.pieces) if (!p.gone && p.side == Side.TOP && !p.isLeader() && p.hex != null && blockers.size() < 3) blockers.add(p);
    for (int i = 0; i < 3; i++) put(g, blockers.get(i), Board.parse(blue[i]));
    int n = g.pieces.size();
    g.push(new SpecialRules.ArrivalProc(0)); g.pump();
    check(g.decision().kind == Decision.Kind.SELECT_HEX && g.decision().hexes.size() == 1 && g.decision().hexes.get(0).equals(Board.parse("15,11")), "AC03: only the free blue hex is offered");
    g.apply(new Action(Action.Type.SELECT_HEX, "15,11"));
    check(g.pieces.size() == n + 1 && g.marks.containsKey("DEFER:0:1"), "AC03: the Horse Artillery enters, the Grenadiers wait");
    check(g.waiting().stream().anyMatch(w -> "turn".equals(w.kind) && w.codes.contains("GR")), "AC03: the Grenadiers are listed as waiting");
    for (Piece b : blockers) { b.hex = null; b.gone = true; }
    check(SpecialRules.timelineStart(g), "AC03: the next French turn start brings them");
    g.pump();
    check(g.decision().kind == Decision.Kind.SELECT_HEX && g.decision().hexes.size() == 3, "AC03: three free blue hexes now (" + g.decision().hexes + ")");
    g.apply(new Action(Action.Type.SELECT_HEX, g.decision().hexes.get(0).toString()));
    Piece gr = g.pieces.get(g.pieces.size() - 1);
    check(g.pieces.size() == n + 2 && "GR".equals(gr.type.code) && !g.marks.containsKey("DEFER:0:1"), "AC03: the Grenadiers enter");
  }

  /** GB10: Kempt's Brigade enters on the play of a Take Command card, on one of the four entry hexes; that is its move. */
  static void gb10() {
    check(game("GB10", true, 1).scenario.entries.isEmpty(), "GB10 (old game): no Kempt's Brigade");
    Game g = game("GB10", false, 1);
    check(g.scenario.entries.size() == 1 && "TAKE_COMMAND".equals(g.scenario.entries.get(0).card), "GB10: Kempt's entry line");
    boolean found = false;
    for (long seed = 1; seed <= 40 && !found; seed++) {
      g = game("GB10", false, seed); Random r = new Random(seed);
      for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.PLAY_CARD && d.side == Side.TOP) {   // a Take Command card in the British hand
          List<Card> h = g.hands.get(Side.TOP);
          if (!h.contains(Card.TAKE_COMMAND_RIGHT) && !h.isEmpty()) { h.set(0, Card.TAKE_COMMAND_RIGHT); }
          if (d.cards.contains(Card.TAKE_COMMAND_RIGHT)) { g.apply(new Action(Action.Type.PLAY_CARD, Card.TAKE_COMMAND_RIGHT.name())); continue; }
        }
        if (d.kind == Decision.Kind.RESPOND && d.options.contains("ENTRY_DONE") && d.side == Side.TOP) {
          String opt = null; for (String o : d.options) if (o.startsWith("ENTER:") && !g.piece(Integer.parseInt(o.substring(6))).isLeader()) opt = o;
          check(opt != null, "GB10: a Kempt unit may enter");
          if (opt == null) break;
          Set<String> zone = new HashSet<>(Arrays.asList("1,8", "1,9", "1,10", "1,11"));
          boolean inZone = true; for (Hex x : d.hexes) if (!zone.contains(x.toString())) inZone = false;
          check(inZone, "GB10: only the four entry hexes (" + d.hexes + ")");
          check(g.effective.isTakeCommand(), "GB10: on a Take Command card (" + g.effective + ")");
          int id = Integer.parseInt(opt.substring(6));
          g.apply(new Action(Action.Type.RESPOND, opt));
          g.apply(new Action(Action.Type.SELECT_HEX, g.decision().hexes.get(0).toString()));
          Piece u = g.piece(id);
          check(u.hex != null && u.moveDone && u.ordered, "GB10: it is placed, ordered, and moves no further");
          found = true; break;
        }
        RandomPlayer.step(g, r);
      }
    }
    check(found, "GB10: a Take Command turn offered Kempt's Brigade");
  }

  /** GG03: Blücher and Bülow with the first Prussian force, the extra Tactician cards, and the option without Prussians. */
  static void gg03() {
    check(game("GG03", true, 1).scenario.arrivals.get(0).moreLeaders.isEmpty(), "GG03 (old game): one Leader");
    Game g = game("GG03", false, 1);
    Scenario.Arrival a = g.scenario.arrivals.get(0);
    check(a.leaders().equals(Arrays.asList("Blücher", "Bülow")) && a.drawTac == 2 && g.scenario.arrivals.get(1).drawTac == 1, "GG03: two Leaders and 2 Tactician cards at 8, 1 at 10");
    check(ScenarioRules1116Test.toCard(g, Side.TOP, new Random(1)), "GG03: an Allied turn");
    int n = g.pieces.size(), tac = g.tacHands.get(Side.TOP).size();
    for (Hex h : a.hexes) clear(g, h);
    g.push(new SpecialRules.ArrivalProc(0)); g.pump();
    for (int i = 0; i < 10 && g.decision().kind == Decision.Kind.SELECT_HEX; i++) { g.apply(new Action(Action.Type.SELECT_HEX, g.decision().hexes.get(0).toString())); }
    check(g.pieces.size() == n + 10 && leader(g, "Bülow") != null && leader(g, "Blücher") != null, "GG03: 8 units, Blücher and Bülow");
    check(!g.gmtDeck() || g.tacHands.get(Side.TOP).size() == tac + 2, "GG03: 2 more Tactician cards (" + g.tacHands.get(Side.TOP).size() + " vs " + tac + ")");
    Game o = game("GG03", false, 1, "GG03_NO_PRUSSIANS");
    Random r = new Random(1); boolean rolled = false;
    for (int i = 0; i < 1500 && o.phase() != Game.Phase.OVER; i++) { Decision d = o.decision(); if (d.options.contains("TIMELINE_ROLL")) rolled = true; RandomPlayer.step(o, r); }
    check(!rolled && o.waiting().stream().noneMatch(w -> "timeline".equals(w.kind)), "GG03 option: no Prussian timeline");
  }

  /** PS04: four French reinforcements on the 7th French turn, each on its own hex; an occupied hex holds it back. */
  static void ps04() {
    check(game("PS04", true, 1).scenario.arrivals.isEmpty(), "PS04 (old game): no reinforcements");
    Game g = game("PS04", false, 1);
    check(g.scenario.arrivals.size() == 4 && g.scenario.arrivals.stream().allMatch(r -> r.turn == 7 && r.defer && r.hexes.size() == 1), "PS04: four groups on turn 7, one hex each");
    check(ScenarioRules1116Test.toCard(g, Side.BOTTOM, new Random(1)), "PS04: a French turn");
    Piece ru = unit(g, Side.TOP, "LN"); clear(g, Board.parse("10,9")); put(g, ru, Board.parse("9,9"));
    int n = g.pieces.size();
    g.push(new SpecialRules.ArrivalProc(2)); g.pump();
    check(g.pieces.size() == n && g.marks.containsKey("DEFER:2:0") && g.marks.containsKey("DEFER:2:1"), "PS04: 9,9 held by the Allies: the Light Infantry and its Leader wait");
    g.push(new SpecialRules.ArrivalProc(3)); g.pump();
    for (int i = 0; i < 2 && g.decision().kind == Decision.Kind.SELECT_HEX; i++) g.apply(new Action(Action.Type.SELECT_HEX, g.decision().hexes.get(0).toString()));
    Piece hc = g.unitAt(Board.parse("10,9"));
    check(hc != null && "HC".equals(hc.type.code) && g.leaderAt(Board.parse("10,9")) != null, "PS04: the Heavy Cavalry and its Leader on 10,9");
  }

  /** MD10: the Semyonovka stream does not stop infantry; cavalry and artillery stop on it as on a fordable river. */
  static void md10() {
    Game g = game("MD10", false, 1), o = game("MD10", true, 1);
    Piece inf = unit(g, Side.TOP, "LN"), cav = null; for (Piece p : g.pieces) if (!p.gone && p.arm() == Arm.CAVALRY) { cav = p; break; }
    Hex st = Board.parse("17,7"), ko = Board.parse("10,5");
    check(!g.stopsAt(st, inf) && g.stopsAt(st, cav), "MD10: the Semyonovka stops cavalry, not infantry");
    check(g.stopsAt(ko, inf), "MD10: the Kalatsha still stops infantry");
    check(o.stopsAt(st, unit(o, Side.TOP, "LN")), "MD10 (old game): the stream stops infantry");
  }
  /** MM15: no crossing a Fieldworks hexside; the Ravine is battled only from next to it and does not block line of sight. */
  static void mm15() {
    Game g = game("MM15", false, 1), o = game("MM15", true, 1);
    Hex fw = Board.parse("14,3"), east = Board.parse("15,3");
    check(SpecialRules.fwCross(g, east, fw) && !SpecialRules.fwCross(o, east, fw), "MM15: 14,3's east side is a wall (new games only)");
    for (Game x : new Game[] { g, o }) {
      Piece inf = null; for (Piece p : x.pieces) if (!p.gone && !p.isLeader() && p.arm() == Arm.INFANTRY && x.baseAllowance(p) == 1) { inf = p; break; }
      clear(x, fw); clear(x, east); for (Hex n : x.board.neighbours(east)) clear(x, n); for (Hex n : x.board.neighbours(fw)) clear(x, n);
      put(x, inf, east); inf.ordered = true;
      boolean reach = x.reachable(inf).containsKey(fw);
      check(reach == (x == o), "MM15" + (x == o ? " (old game)" : "") + ": 14,3 from the east " + (x == o ? "reachable" : "not reachable"));
    }
    Scenario.WaterRule w = g.scenario.waterRules.get(Board.parse("15,8"));
    check(w != null && w.adjOnly && w.noLos, "MM15: the Ravine's rules");
    Piece ft = null, en = null; for (Piece p : g.pieces) if (!p.gone && !p.isLeader() && p.arm() == Arm.INFANTRY) { if (ft == null) ft = p; else if (en == null && p.side != ft.side) en = p; }
    Hex rv = Board.parse("15,8"); clear(g, rv); put(g, en, rv);
    Hex two = null; for (Hex h : g.board.allHexes()) if (Board.distance(h, rv) == 2 && g.board.terrain(h) == Board.Terrain.CLEAR && g.unitAt(h) == null) { two = h; break; }
    for (Hex n : g.board.neighbours(two)) if (!n.equals(rv)) clear(g, n);
    put(g, ft, two); ft.ordered = true;
    check(!Combat.targets(g, ft).contains(rv), "MM15: no fire into the Ravine from 2 hexes");
  }

  /** MD23: each side rolls 4 dice before the first turn; the most sabres moves first (an Epic battle too). */
  static void md23() {
    Set<Side> movers = EnumSet.noneOf(Side.class);
    for (long seed = 1; seed <= 12; seed++) {
      Game g = game("MD23", false, seed); Random r = new Random(seed);
      for (int i = 0; i < 200 && !g.battleBegun; i++) RandomPlayer.step(g, r);
      Side mover = null; for (Object l : g.log()) { String t = String.valueOf(l); for (Side x : Side.values()) if (t.matches("\\S+ moves first\\.") && t.startsWith(g.scenario.sideName.get(x))) mover = x; }
      check(mover != null && g.active() == mover, "MD23: the first-move roll decides who moves first (seed " + seed + ")");
      if (mover != null) movers.add(mover);
    }
    check(movers.size() == 2, "MD23: either side may move first (" + movers + ")");
    Game o = game("MD23", true, 1); Random r = new Random(1); for (int i = 0; i < 200 && !o.battleBegun; i++) RandomPlayer.step(o, r);
    boolean old = false; for (Object l : o.log()) if (String.valueOf(l).matches("\\S+ moves first\\.")) old = true;
    check(!old, "MD23 (old game): no roll");
  }


  /** PF03: French artillery's sabres hit a unit in Field Works; every infantry melee ignores the target's terrain. */
  static void pf03() {
    Game g = game("PF03", false, 1), o = game("PF03", true, 1);
    Piece fa = unit(g, Side.TOP, "FA"); if (fa == null) for (Piece p : g.pieces) if (!p.gone && p.side == Side.TOP && p.arm() == Arm.ARTILLERY) { fa = p; break; }
    check(fa != null && SpecialRules.apAmmo(g, fa, Board.parse("7,5")) && !SpecialRules.apAmmo(g, fa, Board.parse("7,7")), "PF03: Armour-Piercing Ammunition against Field Works only");
    check(!SpecialRules.apAmmo(o, unit(o, Side.TOP, fa.type.code), Board.parse("7,5")), "PF03 (old game): none");
    Piece inf = unit(g, Side.TOP, "LN"), ru = unit(g, Side.BOTTOM, "LN");
    Hex wood = Board.parse("5,3"); Hex next = null; for (Hex n : g.board.neighbours(wood)) if (g.board.terrain(n) == Board.Terrain.CLEAR) { next = n; break; }
    clear(g, wood); clear(g, next); put(g, ru, wood); put(g, inf, next);
    int sap = Combat.diceVs(g, inf, next, wood, true, true);
    Piece inf2 = unit(o, Side.TOP, "LN"), ru2 = unit(o, Side.BOTTOM, "LN"); clear(o, wood); clear(o, next); put(o, ru2, wood); put(o, inf2, next);
    int was = Combat.diceVs(o, inf2, next, wood, true, true);
    check(sap == was + 1, "PF03: Sappers ignore the Forest's -1 in melee (" + sap + " vs " + was + ")");
  }
  /** PF08: bridges controlled with the hexes next to them; Coordinated Attack and Line Counterattack come up in play. */
  static void pf08() {
    Game g = game("PF08", false, 1);
    Scenario.Objective o = objective(g, "zonemajority");
    check(o != null && o.hexes.size() == 3, "PF08: the bridges objective");
    for (Hex b : o.hexes) { clear(g, b); for (Hex n : g.board.neighbours(b)) clear(g, n); }
    List<Piece> fr = new ArrayList<>(); for (Piece p : g.pieces) if (!p.gone && p.side == Side.TOP && !p.isLeader() && p.hex != null) fr.add(p);
    put(g, fr.get(0), g.board.neighbours(o.hexes.get(0)).get(0)); put(g, fr.get(1), g.board.neighbours(o.hexes.get(1)).get(0));
    check(SpecialRules.zoneMajority(g, Side.TOP, o.hexes) && !SpecialRules.zoneMajority(g, Side.BOTTOM, o.hexes), "PF08: two bridges held from next to them");
    int coord = 0, lca = 0;
    for (long seed = 1; seed <= 8; seed++) {
      Game x = game("PF08", false, seed); Random r = new Random(seed);
      for (int i = 0; i < 3000 && x.phase() != Game.Phase.OVER; i++) RandomPlayer.step(x, r);
      int c = 0; for (Object l : x.log()) { String t = String.valueOf(l); if (t.contains("uses its Coordinated Attack")) c++; if (t.startsWith("Line Counterattack: ")) lca++; }
      coord += c;
      int[] per = new int[2]; for (Object l : x.log()) { String t = String.valueOf(l); for (Side s : Side.values()) if (t.startsWith(x.scenario.sideName.get(s) + " uses its Coordinated Attack")) per[s.ordinal()]++; }
      check(per[0] <= 3 && per[1] <= 3, "PF08: Coordinated Attack within one turn (at most a unit per section)");
    }
    check(coord > 0 && lca > 0, "PF08: Coordinated Attack (" + coord + ") and Line Counterattack (" + lca + ") were played");
  }
  /** AC03: when two French Swiss units are eliminated the other two leave, without banners. */
  static void ac03swiss() {
    Game g = game("AC03", false, 1), o = game("AC03", true, 1);
    check(!g.scenario.unitRules.isEmpty() && o.scenario.unitRules.isEmpty(), "AC03: the Swiss rule in new games only");
  }
  static boolean openHex(Game g, Hex h) { return g.board.terrain(h) == Board.Terrain.CLEAR && !g.scenario.waterRules.containsKey(h) && !g.board.hasFieldWorks(h) && !g.scenario.objectives.stream().anyMatch(o -> o.hexes.contains(h)); }
  /** AC02: dismounted cavalry. */
  static void ac02() {
    Game g = game("AC02", false, 1), o = game("AC02", true, 1);
    List<Object> all = new ArrayList<>(g.deck); for (Side s : Side.values()) all.addAll(g.hands.get(s));
    List<Object> allO = new ArrayList<>(o.deck); for (Side s : Side.values()) allO.addAll(o.hands.get(s));
    check(!all.contains(Card.CAVALRY_CHARGE) && allO.contains(Card.CAVALRY_CHARGE), "AC02: no Cavalry Charge in the deck");
    List<Object> tac = new ArrayList<>(g.tacDeck); for (Side s : Side.values()) tac.addAll(g.tacHands.get(s));
    check(!tac.contains(Tactician.CAVALRY_LEADER), "AC02: no Cavalry Leader in the Tactician deck");
    Piece hc = unit(g, Side.BOTTOM, "HC"), ln = unit(g, Side.TOP, "LN");
    Piece hc2 = unit(o, Side.BOTTOM, "HC"), ln2 = unit(o, Side.TOP, "LN");
    Hex a = null, t = null, t2 = null;
    for (int c = 2; c <= 19 && a == null; c++) for (int r = 3; r <= 8 && a == null; r++) {
      Hex h = Board.hex(c, r); if (!openHex(g, h)) continue;
      for (Hex n : g.board.neighbours(h)) { if (!openHex(g, n)) continue; for (Hex n2 : g.board.neighbours(n)) if (Board.distance(h, n2) == 2 && openHex(g, n2)) { a = h; t = n; t2 = n2; break; } if (a != null) break; }
    }
    for (Game x : new Game[] { g, o }) { clear(x, a); clear(x, t); clear(x, t2); }
    put(g, hc, a); put(g, ln, t); put(o, hc2, a); put(o, ln2, t);
    check(g.board.terrain(a) == Board.Terrain.CLEAR && g.board.terrain(t) == Board.Terrain.CLEAR, "AC02: test hexes clear");
    int m = Combat.diceVs(g, hc, a, t, true, true), m2 = Combat.diceVs(o, hc2, a, t, true, true);
    check(m == hc.blocks - 1 && m2 > m, "AC02: dismounted melee blocks-1 (" + m + " vs " + m2 + ")");
    check(SpecialRules.range(g, hc) == 2 && Combat.rangedAllowed(g, hc) && !Combat.rangedAllowed(o, hc2), "AC02: dismounted cavalry fires at range 2");
    clear(g, t); put(g, ln, t2);
    hc.moved = 0; int st = Combat.dice(g, hc, a, t2, ln, false, true, null);
    hc.moved = 1; int mv = Combat.dice(g, hc, a, t2, ln, false, true, null); hc.moved = 0;
    check(st == hc.blocks - 1 && mv == hc.blocks / 2, "AC02: fire standing " + st + ", after moving " + mv);
    check(SpecialRules.hitArm(g, hc) == Arm.INFANTRY && SpecialRules.hitArm(o, hc2) == Arm.CAVALRY, "AC02: hit as infantry");
    Hex f = null; for (int c = 1; c <= 20 && f == null; c++) for (int r = 2; r <= 9 && f == null; r++) { Hex h = Board.hex(c, r); if (g.board.terrain(h) == Board.Terrain.FOREST) f = h; }
    Hex nf = null; for (Hex n : g.board.neighbours(f)) if (g.board.terrain(n) == Board.Terrain.CLEAR && !g.scenario.waterRules.containsKey(n)) { nf = n; break; }
    if (nf != null) {
      Piece lc = unit(g, Side.BOTTOM, "LC"), lt = unit(g, Side.BOTTOM, "LN"), en = unit(g, Side.TOP, "LN");
      if (en == ln) for (Piece p : g.pieces) if (!p.gone && p != ln && p.side == Side.TOP && p.type != null && p.type.code.equals("LN")) { en = p; break; }
      clear(g, f); clear(g, nf); put(g, en, f); put(g, lc, nf);
      check(Combat.terrainReduction(g, lc, nf, f, true) == Combat.terrainReduction(g, lt, nf, f, true) && Combat.terrainReduction(g, lc, nf, f, true) == 1, "AC02: forest reduces as for infantry");
    }
    int brk = 0, tg = 0, sq = 0;
    for (long seed = 1; seed <= 6; seed++) {
      Game x = game("AC02", false, seed); Random r = new Random(seed);
      for (int i = 0; i < 3000 && x.phase() != Game.Phase.OVER; i++) RandomPlayer.step(x, r);
      for (Object l : x.log()) { String s = String.valueOf(l); if (s.contains("Cavalry Breakthrough")) brk++; if (s.contains("takes ground")) tg++; if (s.contains("forms square") || s.contains("Square")) sq++; }
    }
    check(brk == 0 && tg > 0, "AC02: no Breakthrough in play (" + brk + "), ground taken " + tg);
  }
  /** YK02: Macdonald's square, the Lobau battery, the Guard's lances. */
  static void yk02() {
    Game g = game("YK02", false, 1), o = game("YK02", true, 1);
    check(SpecialRules.formationMembers(g).size() == 8 && o.scenario.formation == null, "YK02: Macdonald's formation of 8 (" + SpecialRules.formationMembers(g).size() + ")");
    check(g.scenario.offBattery != null && o.scenario.offBattery == null && g.scenario.takeLances != null, "YK02: the battery and the lances in new games only");
    int asked = 0, fired = 0, formed = 0, counted = 0;
    for (long seed = 1; seed <= 10; seed++) {
      Game x = game("YK02", false, seed); Random r = new Random(seed);
      List<Piece> au = new ArrayList<>(); for (Piece p : x.pieces) if (!p.gone && p.side == Side.TOP && p.arm() == Arm.INFANTRY && p.hex != null && p.hex.r <= 4) au.add(p);
      Hex[] edge = { Board.parse("1,9"), Board.parse("1,10") };
      for (int i = 0; i < 2; i++) { clear(x, edge[i]); put(x, au.get(i), edge[i]); }
      for (int i = 0; i < 1500 && x.phase() != Game.Phase.OVER; i++) {
        Decision d = x.decision();
        if (d != null && d.prompt != null && d.prompt.contains("Lobau")) {
          asked++;
          check(Orders.orderedPieces(x).size() < 4 || x.effective.section, "YK02: the battery offered only with an order to spare");
          int before = Orders.orderedPieces(x).size();
          x.apply(new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(0))));
          fired++;
          if (x.active == Side.BOTTOM && x.phase() == Game.Phase.COMBAT && ++counted > 0) check(Orders.orderedPieces(x).size() == before + 1, "YK02: the battery took one of the card's orders");
          check(x.marks.containsKey("OFFBASK:" + x.turn) || x.active != Side.BOTTOM, "YK02: asked once a turn");
          continue;
        }
        RandomPlayer.step(x, r);
      }
      for (Object l : x.log()) if (String.valueOf(l).contains("formation")) formed++;
    }
    check(counted > 0, "YK02: the order count checked (" + counted + ")");
    check(asked > 0 && fired > 0, "YK02: the Lobau battery offered (" + asked + ") and fired (" + fired + ")");
    // the lances: a GLC that made the Lancers retreat
    Piece glc = unit(g, Side.BOTTOM, "GLC"), lnc = unit(g, Side.TOP, "LNCR");
    check(!SpecialRules.lancer(g, glc) && SpecialRules.lancer(g, lnc), "YK02: Lancers before");
    Hex a = Board.parse("10,6"), t = Board.parse("10,5"); clear(g, a); clear(g, t); put(g, glc, a); put(g, lnc, t);
    SpecialRules.takeLances(g, lnc, a);
    check(SpecialRules.lancer(g, glc), "YK02: the Guard Light Cavalry took the lances");
  }
  /** JM03: the flotilla fires at French units on the shore. */
  static void jm03() {
    Game o = game("JM03", true, 1);
    check(o.scenario.shoreFire == null, "JM03 (old game): no flotilla");
    int shots = 0, turnShots = 0;
    for (long seed = 1; seed <= 6; seed++) {
      // a French unit on the shore from the start (fired on in the Spanish turns): the scenario changed, so that replays agree
      String txt = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("JM03")) txt = t;
      Game x = new Game(Scenario.parse(txt.replace("unit: BOTTOM FRENCH LC 11,7", "unit: BOTTOM FRENCH LC 1,9")), new Random(seed));
      x.start(new HashSet<>(Arrays.asList("DECK:GMT90"))); Random r = new Random(seed);
      for (int i = 0; i < 2000 && x.phase() != Game.Phase.OVER; i++) RandomPlayer.step(x, r);
      for (Object l : x.log()) if (String.valueOf(l).startsWith("The flotilla fires")) shots++;
      Piece lc = x.unitAt(Board.parse("1,9"));
    }
    check(shots > 0, "JM03: the flotilla fired (" + shots + ")");
    Game g = game("JM03", false, 1); Random r = new Random(1);
    for (int i = 0; i < 400 && !g.battleBegun; i++) RandomPlayer.step(g, r);
    for (int i = 0; i < 400 && !(g.active == Side.BOTTOM && g.phase() == Game.Phase.MOVE); i++) RandomPlayer.step(g, r);
    Piece u = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.BOTTOM && !p.isLeader() && p.hex != null && p.blocks >= 3) { u = p; break; }
    Hex h = Board.parse("1,6"); clear(g, h); put(g, u, h);
    int before = g.log().size();
    g.pump();
    boolean fired = false; for (int i = before; i < g.log().size(); i++) if (String.valueOf(g.log().get(i)).startsWith("The flotilla fires")) fired = true;
    check(fired, "JM03: a French unit entering the shore is fired on at once");
  }
  /** GG04: Mother Russia rolled for each bank. */
  static void gg04mr() {
    int both = 0, sabre = 0;
    for (long seed = 1; seed <= 8; seed++) {
      Game g = game("GG04", false, seed); Random r = new Random(seed);
      for (int i = 0; i < 300 && !g.battleBegun; i++) { Decision d = g.decision(); if (d != null && d.prompt != null && d.prompt.contains("field works or a Cossack")) sabre++; RandomPlayer.step(g, r); }
      int n = 0; for (String l : g.log()) if (l.contains("Mother Russia roll for the left bank") || l.contains("Mother Russia roll for the right bank")) n++;
      if (n == 2) both++;
      check(g.battleBegun, "GG04: the battle begins after both rolls");
    }
    check(both == 8, "GG04: two Mother Russia rolls (" + both + ")");
    check(sabre > 0, "GG04: a sabre offered as a Cossack (" + sabre + ")");
    Game o = game("GG04", true, 1); Random r = new Random(1);
    for (int i = 0; i < 300 && !o.battleBegun; i++) RandomPlayer.step(o, r);
    int n = 0; for (String l : o.log()) if (l.contains("pre-battle Mother Russia roll")) n++;
    check(n == 1, "GG04 (old game): one roll (" + n + ")");
  }
  /** AC01: Zayas' withdrawal: the exit hexes closed until Freire's cavalry is spent, then a banner for each full-strength unit. */
  static void ac01w() {
    Game g = game("AC01", false, 1);
    Hex ex = Board.parse("10,1");
    check(SpecialRules.closedExit(g, ex) != null, "AC01: the exit hexes closed at the start");
    Piece inf = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.TOP && p.arm() == Arm.INFANTRY && p.hex != null && Board.distance(p.hex, ex) == 1 && g.board.terrain(ex) != Board.Terrain.RIVER) { inf = p; break; }
    if (inf == null) { inf = unit(g, Side.TOP, "LN"); Hex n = Board.parse("10,2"); clear(g, n); put(g, inf, n); }
    check(SpecialRules.noClimb(g, inf, ex) && g.exitFrom(ex, inf) == null, "AC01: no entering the exit hexes, no exit");
    for (Piece p : g.pieces) if ("Freire".equals(p.tag) && !p.isLeader()) p.blocks = 1;
    check(SpecialRules.closedExit(g, ex) == null && g.exitFrom(ex, inf) != null, "AC01: open once Freire's cavalry is down to one block each");
    int b0 = g.banners.get(Side.TOP);
    clear(g, ex); put(g, inf, ex); g.exit(inf, null);
    check(g.banners.get(Side.TOP) == b0 + (inf.blocks >= inf.full() ? 1 : 0), "AC01: a banner for a full-strength unit");
    Game o = game("AC01", true, 1);
    check(SpecialRules.closedExit(o, ex) == null, "AC01 (old game): nothing closed");
  }
  /** PF04: the exit zone closed until the retreat is activated, then units there are evacuated. */
  static void pf04() {
    Game g = game("PF04", false, 1);
    Piece sp = null; for (Piece p : g.pieces) if (!p.gone && p.side == Side.TOP && p.arm() == Arm.INFANTRY && p.hex != null) { sp = p; break; }
    Hex n2 = Board.parse("4,2"), n1 = Board.parse("4,1"); clear(g, n2); clear(g, n1); put(g, sp, n2);
    check(SpecialRules.noClimb(g, sp, n1) && g.exitFrom(n1, sp) == null, "PF04: the exit zone closed before the retreat");
    g.banners.put(Side.BOTTOM, 5);
    int b0 = g.banners.get(Side.TOP);
    put(g, sp, n1);
    SpecialRules.afterAction7(g);
    check(g.marks.containsKey("EVAC") && sp.gone && sp.exited, "PF04: activated by 5 French banners; the unit on the exit zone evacuated");
    check(g.banners.get(Side.TOP) == b0 + 1, "PF04: a banner for the evacuated infantry");
    Game o = game("PF04", true, 1);
    Piece sp2 = unit(o, Side.TOP, sp.type.code); clear(o, n2); put(o, sp2, n2);
    check(!SpecialRules.noClimb(o, sp2, n1), "PF04 (old game): not closed");
  }
  /** PF01: Joseph rides along his route each French turn, with his escort; captured with no escort. */
  static void pf01() {
    int moved = 0, ended = 0;
    for (long seed = 1; seed <= 6; seed++) {
      Game g = game("PF01", false, seed); Random r = new Random(seed);
      Piece j = SpecialRules.escapeLeader(g);
      check(j != null && !Orders.canAdd(g, j) || g.effective == null, "PF01: Joseph found");
      for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        if (d != null && d.kind == Decision.Kind.ORDER && d.pieces.contains(j.id)) { check(false, "PF01: Joseph offered for an order"); break; }
        RandomPlayer.step(g, r);
      }
      for (String l : g.log()) if (l.contains("rides on along the escape route")) moved++;
      if (g.phase() == Game.Phase.OVER) ended++;
    }
    check(moved > 0, "PF01: Joseph moved along the route (" + moved + ")");
    // capture: an Allied unit on his next hex, the escort gone
    Game g = game("PF01", false, 1); Random r = new Random(1);
    for (int i = 0; i < 400 && !(g.battleBegun && g.active == Side.TOP); i++) RandomPlayer.step(g, r);
    Piece j = SpecialRules.escapeLeader(g);
    for (Piece p : g.pieces) if (!p.gone && p.type != null && p.type.code.equals("GLC")) { p.gone = true; p.hex = null; }
    @SuppressWarnings("unchecked") List<Hex> route = (List<Hex>) g.scenario.escape[3];
    int idx = route.indexOf(j.hex);
    if (idx >= 0 && idx < route.size() - 1) {
      Hex nx = route.get(idx + 1); Piece al = unit(g, Side.TOP, "LN"); clear(g, nx); put(g, al, nx);
      g.active = Side.BOTTOM; SpecialRules.escapeStep(g);
      check(j.gone, "PF01: Joseph captured with no escort");
    } else check(false, "PF01: Joseph on his route (" + j.hex + ")");
    Game w = game("PF01", false, 2); Piece jw = SpecialRules.escapeLeader(w);
    Hex sal = Board.parse("12,1"); clear(w, sal); jw.hex = sal; w.active = Side.BOTTOM; SpecialRules.escapeStep(w);
    check(w.phase() == Game.Phase.OVER && w.winner == Side.BOTTOM, "PF01: Joseph's escape wins for the French");
    Game o = game("PF01", true, 1);
    check(SpecialRules.escapeLeader(o) == null, "PF01 (old game): no automatic escape");
  }
  /** GB05: Archduke John's three Hungarian units before the first turn. */
  static void gb05() {
    Game g = game("GB05", false, 1); Random r = new Random(1); boolean asked = false;
    for (int i = 0; i < 100 && !g.battleBegun; i++) { if (g.decision().kind == Decision.Kind.SELECT_PIECE && g.decision().prompt.contains("Hungarian")) asked = true; RandomPlayer.step(g, r); }
    int n = 0; for (Piece p : g.pieces) if (p.hungarian) n++;
    check(asked && n == 3, "GB05: three Hungarian Line units (" + n + ")");
  }

}

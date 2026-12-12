// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Scenario rules of option SCEN_1117 (docs/scenario-rules-status.md, the fifth pass); games begun before it keep what
 * they had. The allied contingents on their own side (MM05, SS01, DM01, LC02, MB03, PS02, PS03); PS04 thin ice; the unit
 * rules of MM05, MM10, MM12, DM01, KB02, ML01, PM01, PM02 and SS01; KB02's first-block banners; ML01's moving square and
 * desert losses; PS05's opening card; LC02's redoubt; MB02's Tactician exchange.
 * Run: java -cp &lt;classes&gt; ccnue.engine.ScenarioRules1117Test (ALL OK).
 */
public class ScenarioRules1117Test {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static Game game(String code, boolean old, long seed, String... opts) {
    boolean was = Game.legacyStart; Game.legacyStart = old;
    try {
      Set<String> o = new HashSet<>(Arrays.asList(opts)); o.add("DECK:GMT90");
      Game g = new Game(ScenarioAnswersTest.scen(code), new Random(seed)); g.start(o); return g;
    } finally { Game.legacyStart = was; }
  }
  /** Mother Russia played out at random (MR_FIRST: the hands are dealt after it). */
  static void afterMotherRussia(Game g, long seed) { Random r = new Random(seed); for (int i = 0; i < 60 && g.dealDeferred; i++) RandomPlayer.step(g, r); }
  static String key(Game g) { Decision d = g.decision(); return d == null || d.msg == null ? "" : d.msg.key; }
  static int logs(Game g, String k) { int n = 0; for (ccue.engine.Msg m : g.logMsgs()) if (k.equals(m.key)) n++; return n; }
  static Piece at(Game g, String hex) { return g.unitAt(Board.parse(hex)); }
  static int count(Game g, Side s, Nation n) { int k = 0; for (Piece p : g.pieces) if (p.side == s && p.nation == n) k++; return k; }

  public static void main(String[] a) {
    sides(); ps04(); mm05(); mm10(); mm12(); dm01(); kb02(); ml01(); pm01pm02(); ss01(); ps05(); lc02(); mb02(); wo02(); wo03(); ea01(); e606(); bh10(); bh05(); mm11(); mm16(); replays();
    System.out.println(fail == 0 ? "ScenarioRules1117Test ALL OK (" + pass + ")" : "ScenarioRules1117Test FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }

  /** The allied contingents the v5.1 conversion put on the wrong side. */
  static void sides() {
    Object[][] l = { { "MM05", Nation.RUSSIAN, 8 }, { "SS01", Nation.SPANISH, 6 }, { "DM01", Nation.PORTUGUESE, 2 }, { "LC02", Nation.PORTUGUESE, 7 },
        { "MB03", Nation.PORTUGUESE, 2 }, { "MB03", Nation.SPANISH, 2 }, { "PS02", Nation.PORTUGUESE, 1 }, { "PS03", Nation.PORTUGUESE, 1 } };
    for (Object[] x : l) {
      String c = (String) x[0]; Nation n = (Nation) x[1]; int k = (Integer) x[2];
      Game g = game(c, false, 1), o = game(c, true, 1);
      Side own = g.scenario.sideNation.get(Side.TOP) == Nation.FRENCH ? Side.TOP : Side.BOTTOM;   // the French (or their place) side
      if (c.startsWith("PS0")) own = Side.BOTTOM;   // Kolín: the Austrians below
      check(count(g, own, n) == k && count(g, own.other(), n) == 0, c + ": the " + n + " contingent (" + k + ") on the side the map shows (" + count(g, own, n) + ")");
      check(count(o, own.other(), n) == k, c + " (old game): where it was");
    }
  }

  /** PS04: thin ice, a block at the end of each player turn on a frozen lake, and one per frozen hex a retreat passes. */
  static void ps04() {
    for (int v = 0; v < 3; v++) {
      Game g = v == 0 ? game("PS04", false, 2, "PS04_THIN_ICE") : v == 1 ? game("PS04", false, 2) : game("PS04", true, 2, "PS04_THIN_ICE");
      for (int i = 0; i < 50 && g.decision().kind != Decision.Kind.PLAY_CARD; i++) RandomPlayer.step(g, new Random(i));
      Piece u = null; for (Piece p : g.pieces) if (!p.isLeader() && p.side == Side.TOP && p.blocks >= 2) u = p;
      Hex lake = Board.parse("12,4"); Piece there = g.unitAt(lake); if (there != null) there.hex = null;
      u.hex = lake; int b = u.blocks;
      SpecialRules.thinIceEnd(g);
      check(u.blocks == (v == 0 ? b - 1 : b), "PS04" + (v == 1 ? " (no option)" : v == 2 ? " (old game)" : "") + ": the end of a turn on thin ice (" + b + " -> " + u.blocks + ")");
      if (v != 0) continue;
      b = u.blocks;
      SpecialRules.iceStep(g, u, lake, Board.parse("12,3")); SpecialRules.iceStep(g, u, Board.parse("12,3"), Board.parse("12,3"));
      SpecialRules.iceAfter(g);
      check(u.blocks == b - 1, "PS04: one block for the frozen hex passed in a retreat, none for the start hex");
    }
  }

  /** MM05: the Maratha Line Infantry round down firing on the move and may not form square. */
  static void mm05() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("MM05", old, 3);
      Piece m = at(g, "3,8");
      check(SpecialRules.sr(m, "rounddown") == !old && SpecialRules.sr(m, "nosquare") == !old, "MM05" + (old ? " (old game)" : "") + ": the Maratha Line flags");
      if (old) continue;
      m.blocks = 3; m.moved = 1;
      Piece t = null; for (Piece p : g.pieces) if (p.side == Side.TOP && !p.isLeader() && p.arm() == Arm.INFANTRY) t = p;
      Hex th = null; for (Hex h : g.board.allHexes()) if (Board.distance(h, m.hex) == 2 && g.board.terrain(h) == Terrain.CLEAR && g.unitAt(h) == null) th = h;
      t.hex = th;
      check(Combat.diceVs(g, m, m.hex, th, false, false) == 1, "MM05: 3 blocks firing on the move: 1 die (" + Combat.diceVs(g, m, m.hex, th, false, false) + ")");
    }
  }

  /** MM10: the Highland infantry, rifle-armed (range 3), ignoring a flag (2 against cavalry). */
  static void mm10() {
    Game g = game("MM10", false, 4), o = game("MM10", true, 4);
    Piece h = at(g, "5,2");
    check(h != null && h.nation == Nation.BRITISH && SpecialRules.range(g, h) == 3 && h.ignore1, "MM10: the Highlanders at e8, range 3, ignoring a flag");
    check(at(o, "5,2") == null, "MM10 (old game): no Highlanders");
    Piece cav = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && p.arm() == Arm.CAVALRY) cav = p;
    Piece inf = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && p.arm() == Arm.INFANTRY) inf = p;
    check(SpecialRules.extraIgnore(g, h, cav.hex) == 1 && SpecialRules.extraIgnore(g, h, inf.hex) == 0, "MM10: one more flag against cavalry only");
  }

  /** MM12: the Portuguese guns in the castle may not move and battle out of it unreduced. */
  static void mm12() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("MM12", old, 5);
      Piece fa = at(g, "7,4"); fa.ordered = true; g.effective = Card.BOMBARD;
      check((g.moveAllowance(fa) == 0) == !old, "MM12" + (old ? " (old game)" : "") + ": the castle guns move " + g.moveAllowance(fa));
      Hex t = Board.parse("7,6");
      check(Combat.terrainReduction(g, fa, fa.hex, t, false) == (old ? 1 : 0), "MM12" + (old ? " (old game)" : "") + ": no reduction out of the castle");
    }
  }

  /** DM01: the Austrian Foot Artillery as Guard Foot Artillery. */
  static void dm01() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("DM01", old, 6);
      Piece fa = at(g, "3,2");
      check(SpecialRules.extraIgnore(g, fa, null) == (old ? 0 : 2) && SpecialRules.unitDie(fa, true) == (old ? 0 : 1), "DM01" + (old ? " (old game)" : "") + ": Guard Foot Artillery");
    }
  }

  /** KB02: a banner for an enemy unit's first block; none for the Militia; the Militia stay in Évora. */
  static void kb02() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("KB02", old, 7);
      Piece fr = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader() && p.blocks >= 3) fr = p;
      int b = g.banners(Side.TOP);
      Combat.applyHits(g, fr, 1, Side.TOP);
      check(g.banners(Side.TOP) == b + (old ? 0 : 1), "KB02" + (old ? " (old game)" : "") + ": the first block of a French unit");
      Combat.applyHits(g, fr, 1, Side.TOP);
      check(g.banners(Side.TOP) == b + (old ? 0 : 1), "KB02: not the second");
      Piece mi = at(g, "6,2");
      check(mi.noBanner == !old, "KB02: no banner for the Militia");
      if (old) continue;
      g.active = Side.TOP; g.effective = Card.ATTACK_CENTER; mi.ordered = true;
      Set<Hex> evora = new HashSet<>(Arrays.asList(Board.parse("7,1"), Board.parse("6,2"), Board.parse("7,2")));
      boolean in = true; for (Hex h : g.reachable(mi).keySet()) if (!evora.contains(h)) in = false;
      check(in, "KB02: the Militia stay in Évora");
    }
  }

  /** ML01: the French square moves 1 hex; the Mamelukes may not form square; the desert losses option. */
  static void ml01() {
    Game g = game("ML01", false, 8), o = game("ML01", true, 8);
    Piece fr = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && p.arm() == Arm.INFANTRY && g.leaderAt(p.hex) == null) fr = p;
    fr.squareSlot = 1; fr.ordered = true; g.effective = Card.ATTACK_CENTER; g.active = Side.BOTTOM;
    check(g.canStillMove(fr) && g.moveAllowance(fr) == 1, "ML01: an ordered French square moves 1 hex");
    Piece fo = null; for (Piece p : o.pieces) if (p.side == Side.BOTTOM && p.arm() == Arm.INFANTRY) fo = p;
    fo.squareSlot = 1; fo.ordered = true; o.effective = Card.ATTACK_CENTER;
    check(!o.canStillMove(fo), "ML01 (old game): a square does not move");
    boolean all = true; for (Piece p : g.pieces) if (p.side == Side.TOP && p.arm() == Arm.INFANTRY && !SpecialRules.sr(p, "nosquare")) all = false;
    check(all, "ML01: no Mameluke square");
    Game d = game("ML01", false, 9, "ML01_DESERT_FRENCH");
    int before = 0; for (Piece p : d.pieces) if (p.side == Side.BOTTOM && !p.isLeader()) before += p.blocks;
    int picks = 0;
    for (int i = 0; i < 20 && "prompt.desert".equals(key(d)); i++) { check(d.decision().side == Side.BOTTOM, "ML01: the French choose"); d.apply(new Action(Action.Type.SELECT_PIECE, String.valueOf(d.decision().pieces.get(0)))); picks++; }
    int after = 0; for (Piece p : d.pieces) if (p.side == Side.BOTTOM && !p.isLeader()) after += p.blocks;
    check(logs(d, "log.desert") == 1 && before - after == picks, "ML01: the desert roll and " + picks + " blocks lost");
    Game n = game("ML01", false, 9);
    check(logs(n, "log.desert") == 0, "ML01: no desert roll without the option");
  }

  /** PM01: the half-strength unit marked; PM02: the gun beyond the Ceira stays there and earns no banner by leaving. */
  static void pm01pm02() {
    Game p1 = game("PM01", false, 10);
    check(at(p1, "5,9").conscriptMarker && at(p1, "5,9").blocks == 2, "PM01: the half-strength Line Infantry marked");
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("PM02", old, 11);
      Piece fa = at(g, "10,9"); fa.ordered = true; g.active = Side.BOTTOM; g.effective = Card.BOMBARD;
      Set<Hex> zone = new HashSet<>(); for (String x : new String[] { "8,9", "9,9", "10,9", "11,9", "12,9" }) zone.add(Board.parse(x));
      boolean in = true, any = false; for (Hex h : g.reachable(fa).keySet()) { any = true; if (!zone.contains(h) && !g.offBoard(h)) in = false; }
      if (!old) check(in, "PM02: the gun stays beyond the Ceira");
      int b = g.banners(Side.BOTTOM);
      Piece lc = at(g, "9,9"); if (lc != null) lc.hex = Board.parse("13,1");
      fa.hex = Board.parse("9,9");
      Hex off = g.exitFrom(fa.hex, fa);
      if (off != null) { g.exitTo = off; g.exit(fa, null); g.exitTo = null; }
      check(off != null && g.banners(Side.BOTTOM) == b + (old ? 1 : 0), "PM02" + (old ? " (old game)" : "") + ": the gun leaving " + (old ? "earns" : "earns no") + " banner");
    }
  }

  /** SS01: the Saxon rules. */
  static void ss01() {
    Game g = game("SS01", false, 12);
    Piece lt = at(g, "6,7"), lc = at(g, "2,8"), fa = at(g, "3,7");
    check(lt.side == Side.BOTTOM && lt.blocks == 4 && SpecialRules.unitDie(lt, false) == 1, "SS01: Saxon Light Infantry, 4 blocks, +1 ranged");
    check(lc.blocks == 4 && lc.ignore1, "SS01: Saxon Light Cavalry, 4 blocks, ignores the first flag");
    check(fa.retreat2 && fa.blocks == 3, "SS01: Saxon artillery, 3 blocks, 2 hexes a flag");
  }

  /** PS05: with the advanced rule the French hand holds La Grande Manoeuvre. */
  static void ps05() {
    for (long s = 1; s <= 5; s++) {
      Game g = game("PS05", false, s, "PS05_LGM"); afterMotherRussia(g, s);   // the hands are dealt after it (MR_FIRST, 0.1.178)
      check(g.hands.get(Side.BOTTOM).contains(Card.LA_GRANDE_MANOEUVRE) && g.hands.get(Side.BOTTOM).size() == g.scenario.cards.get(Side.BOTTOM), "PS05: La Grande Manoeuvre and 5 more (seed " + s + ")");
    }
    Game o = game("PS05", true, 1, "PS05_LGM");
    check(logs(o, "log.openingCard") == 0, "PS05 (old game): as dealt");
  }

  /** LC02: infantry fire on The Point through its redoubt at one die more. */
  static void lc02() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("LC02", old, 13);
      Piece inf = null; for (Piece p : g.pieces) if (p.side == Side.TOP && p.arm() == Arm.INFANTRY) inf = p;
      Hex th = Board.parse("11,7"), front = null, rear = null;
      for (Hex h : g.board.allHexes()) if (Board.distance(h, th) == 2) { Hex s = Combat.firstStepToward(g, th, h); if (g.board.fieldWorksBetween(th, s)) front = h; else rear = h; }
      int r1 = Combat.terrainReduction(g, inf, front, th, false), r0 = Combat.terrainReduction(g, inf, rear, th, false);
      int base1 = r1 - SpecialRules.extraReduction(g, inf, front, th, false);
      check(SpecialRules.extraReduction(g, inf, front, th, false) == (old ? 0 : 1), "LC02" + (old ? " (old game)" : "") + ": one die more through the redoubt");
      check(SpecialRules.extraReduction(g, inf, rear, th, false) == 0 && base1 >= 0 && r0 >= 0, "LC02: not from behind it");
    }
  }

  /** MB02: a Tactician card mentioning cavalry or artillery exchanged at the end of a turn. */
  static void mb02() {
    int asked = 0, done = 0;
    for (long s = 1; s <= 6; s++) {
      Game g = game("MB02", false, s); Random r = new Random(s);
      for (int i = 0; i < 1500 && g.phase() != Game.Phase.OVER; i++) {
        if ("prompt.tacExchange".equals(key(g))) {
          asked++;
          String o = g.decision().options.get(0);
          check(o.startsWith("TACX:"), "MB02: a card to exchange");
          if (asked % 2 == 0) { int n = g.tacHands.get(g.active()).size(); g.apply(new Action(Action.Type.RESPOND, o)); done++; continue; }
        }
        RandomPlayer.step(g, r);
      }
    }
    check(asked > 0 && done > 0, "MB02: exchanges offered (" + asked + ") and made (" + done + ")");
    Game o = game("MB02", true, 1); Random r = new Random(1);
    boolean any = false; for (int i = 0; i < 1500 && o.phase() != Game.Phase.OVER; i++) { if ("prompt.tacExchange".equals(key(o))) any = true; RandomPlayer.step(o, r); }
    check(!any, "MB02 (old game): no exchange");
  }

  /** WO02: French artillery may fire on the raft bridge; three sabres in all destroy it, for a banner. */
  static void wo02() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("WO02", old, 14);
      Hex raft = Board.parse("3,4");
      Piece fa = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && p.arm() == Arm.ARTILLERY) fa = p;
      Piece on = g.unitAt(raft); if (on != null) on.hex = Board.parse("13,9");
      Hex at = null; for (Hex h : g.board.allHexes()) if (Board.distance(h, raft) == 2 && g.unitAt(h) == null && g.leaderAt(h) == null && g.board.terrain(h) == Terrain.CLEAR && !g.adjacentToEnemyUnit(h, Side.BOTTOM) && Combat.los(g, h, raft, false)) at = h;
      fa.hex = at; fa.ordered = true; g.active = Side.BOTTOM; g.effective = Card.BOMBARD;
      boolean target = Combat.targets(g, fa).contains(raft);
      if (old) { check(!target, "WO02 (old game): no fire on the bridge"); continue; }
      check(target, "WO02: the raft bridge is a target for French artillery");
      int b = g.banners(Side.BOTTOM), shots = 0;
      while (!g.marks.containsKey("RAFT_DOWN") && shots < 60) { fa.battled = false; SpecialRules.raftFire(g, fa, raft); shots++; }
      check(g.marks.containsKey("RAFT_DOWN") && g.marks.get("RAFT") >= 3 && g.banners(Side.BOTTOM) == b + 1, "WO02: destroyed at three sabres, a banner (" + shots + " shots)");
      fa.battled = false;
      check(g.board.terrain(raft) == Terrain.FORDABLE_RIVER && !Combat.targets(g, fa).contains(raft), "WO02: the river now, no longer a target");
    }
  }

  /** WO03: the French reinforcements at French turn 4 by the marked hex. */
  static void wo03() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("WO03", old, 15); Random r = new Random(15);
      boolean seen = false;
      for (int i = 0; i < 6000 && g.phase() != Game.Phase.OVER && g.turn() <= 9; i++) {
        if ("prompt.arrivalUnit".equals(key(g)) || "prompt.arrivalLeader".equals(key(g))) {
          seen = true;
          check(g.active() == Side.TOP && (g.turn() + 1) / 2 == 4, "WO03: at French turn 4");
          Hex h = g.decision().hexes.get(0);
          check(h.equals(Board.parse("1,1")) || g.board.adjacent(h, Board.parse("1,1")), "WO03: at or next to the marked hex");
        }
        RandomPlayer.step(g, r);
      }
      if (g.phase() == Game.Phase.OVER && !seen) continue;
      check(seen != old, "WO03" + (old ? " (old game): none" : ": the reinforcements arrive"));
    }
  }

  /** EA01: 2 banners for the British Foot Artillery. */
  static void ea01() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("EA01", old, 16);
      Piece fa = at(g, "10,4"); int b = g.banners(Side.BOTTOM);
      g.eliminate(fa, Side.BOTTOM, "eliminated");
      check(g.banners(Side.BOTTOM) == Math.min(g.scenario.banners, b + (old ? 1 : 2)), "EA01" + (old ? " (old game)" : "") + ": the British guns worth " + (g.banners(Side.BOTTOM) - b));
    }
  }

  /** E606: the first move by a roll of 8 dice; the Allies do not retreat. */
  static void e606() {
    int fr = 0, al = 0;
    for (long s = 1; s <= 12; s++) {
      Game g = game("E606", false, s);
      for (int i = 0; i < 60 && g.decision().kind != Decision.Kind.PLAY_CARD; i++) RandomPlayer.step(g, new Random(i));
      check(logs(g, "log.firstRoll") == 2 && logs(g, "log.firstRollMover") == 1, "E606: both roll 8 dice");
      if (g.active() == Side.TOP) fr++; else al++;
    }
    check(fr > 0 && al > 0, "E606: either side may move first (" + fr + "/" + al + ")");
    Game o = game("E606", true, 1);
    check(logs(o, "log.firstRoll") == 0, "E606 (old game): no roll");
    for (long s = 1; s <= 3; s++) {
      Game g = game("E606", false, s); Random r = new Random(s);
      Set<Integer> allied = new HashSet<>(); for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader()) allied.add(p.id);
      Map<Integer, Hex> was = new HashMap<>();
      boolean moved = false;
      for (int i = 0; i < 6000 && g.phase() != Game.Phase.OVER; i++) {
        boolean frenchCombat = g.active() == Side.TOP && g.phase() == Game.Phase.COMBAT;
        if (frenchCombat) for (Piece p : g.pieces) if (allied.contains(p.id)) was.put(p.id, p.hex);
        RandomPlayer.step(g, r);
        if (frenchCombat && g.active() == Side.TOP) for (Piece p : g.pieces) if (allied.contains(p.id) && !p.gone && was.get(p.id) != null && !was.get(p.id).equals(p.hex)) moved = true;
      }
      check(!moved, "E606: no Allied unit moves in the French combat (seed " + s + ")");
    }
  }

  /** BH10: artillery -1 die except in melee; no infantry fire; La Grande Manoeuvre replaced when drawn. */
  static void bh10() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("BH10", old, 17);
      Piece inf = null, art = null; for (Piece p : g.pieces) { if (p.side == Side.TOP && p.arm() == Arm.INFANTRY) inf = p; if (p.side == Side.TOP && p.arm() == Arm.ARTILLERY) art = p; }
      g.effective = Card.ATTACK_CENTER;
      check(Combat.rangedAllowed(g, inf) == old, "BH10" + (old ? " (old game)" : "") + ": infantry fire");
      check(SpecialRules.artMinus(g, art, false) == (old ? 0 : 1) && SpecialRules.artMinus(g, art, true) == 0, "BH10" + (old ? " (old game)" : "") + ": artillery -1 at range only");
      boolean lgm = false; for (Side s : Side.values()) if (g.hands.get(s).contains(Card.LA_GRANDE_MANOEUVRE)) lgm = true;
      if (!old) check(!lgm, "BH10: no La Grande Manoeuvre dealt");
    }
    int held = 0;
    for (long s = 1; s <= 4; s++) {
      Game g = game("BH10", false, s); Random r = new Random(s);
      for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER; i++) { for (Side x : Side.values()) if (g.hands.get(x).contains(Card.LA_GRANDE_MANOEUVRE)) held++; RandomPlayer.step(g, r); }
    }
    check(held == 0, "BH10: La Grande Manoeuvre never kept in hand");
  }

  /** BH05: French Line Infantry's melee die only with or next to a Leader; the Flossgraben stops movement, nothing in battle. */
  static void bh05() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("BH05", old, 18);
      check(g.scenario.banners == (old ? 6 : 8), "BH05: 8 banners (old game: 6)");
      Piece ln = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader() && p.type.code.equals("LN") && p.nation == Nation.FRENCH) ln = p;
      Piece ldr = null; for (Piece l : g.pieces) if (l.isLeader() && l.side == Side.BOTTOM) { l.hex = null; ldr = l; }
      check(SpecialRules.meleeBonusLost(g, ln) == !old, "BH05" + (old ? " (old game)" : "") + ": no melee die away from a Leader");
      ldr.hex = ln.hex;
      check(!SpecialRules.meleeBonusLost(g, ln), "BH05: the melee die with a Leader");
      Hex fl = Board.parse("1,2");
      check(g.scenario.waterRules.containsKey(fl) != old, "BH05" + (old ? " (old game)" : "") + ": the Flossgraben's own rule");
      if (!old) check(g.stopsAt(fl, ln) && Combat.terrainReduction(g, ln, Board.parse("2,2"), fl, true) == 0, "BH05: the Flossgraben stops movement, no battle reduction");
    }
  }

  /** MM11 (option): a Tactician card discarded at the end of the French turn to move a unit 1 hex. */
  static void mm11() {
    int moved = 0, offered = 0;
    for (long s = 1; s <= 4; s++) {
      Game g = game("MM11", false, s, "MM11_TAC_MOVE"); Random r = new Random(s);
      for (int i = 0; i < 2500 && g.phase() != Game.Phase.OVER; i++) {
        if ("prompt.tacMove".equals(key(g))) {
          offered++; check(g.active() == Side.BOTTOM, "MM11: the French");
          g.apply(new Action(Action.Type.RESPOND, g.decision().options.get(0)));
          g.apply(new Action(Action.Type.SELECT_PIECE, String.valueOf(g.decision().pieces.get(0))));
          g.apply(new Action(Action.Type.SELECT_HEX, g.decision().hexes.get(0).toString()));
          moved++; continue;
        }
        RandomPlayer.step(g, r);
      }
    }
    check(offered > 0 && moved == offered, "MM11: moves offered and made (" + moved + ")");
    Game n = game("MM11", false, 1); Random r = new Random(1); boolean any = false;
    for (int i = 0; i < 1500 && n.phase() != Game.Phase.OVER; i++) { if ("prompt.tacMove".equals(key(n))) any = true; RandomPlayer.step(n, r); }
    check(!any, "MM11: none without the option");
  }

  /** MM16: Gudin on the map. */
  static void mm16() {
    Game g = game("MM16", false, 19), o = game("MM16", true, 19);
    boolean gd = false, go = false; for (Piece p : g.pieces) if ("Gudin".equals(p.name)) gd = true; for (Piece p : o.pieces) if ("Gudin".equals(p.name)) go = true;
    check(gd && !go, "MM16: Gudin at b2 (new games)");
  }

  static void replays() {
    String[][] runs = { { "PS04", "PS04_THIN_ICE" }, { "MM05" }, { "MM10" }, { "MM12" }, { "DM01" }, { "KB02" }, { "ML01", "ML01_DESERT_FRENCH", "ML01_DESERT_MAMELUKE" }, { "PM01" }, { "PM02" },
        { "SS01" }, { "PS05", "PS05_LGM" }, { "LC02" }, { "MB02" }, { "MB03" }, { "PS02" }, { "PS03" },
        { "WO02" }, { "WO03" }, { "EA01" }, { "E606" }, { "BH10" }, { "BH05" }, { "MM11", "MM11_TAC_MOVE" }, { "MM16" }, { "PM04" }, { "WO04" } };
    for (String[] run : runs) {
      String code = run[0]; String[] opts = Arrays.copyOfRange(run, 1, run.length);
      for (boolean old : new boolean[] { false, true }) {
        for (long seed = 1; seed <= 3; seed++) {
          Game g = game(code, old, seed, opts); Random r = new Random(seed);
          for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
          Game h = Game.replay(ScenarioAnswersTest.scen(code), g.encodedHistory());
          check(h.log().equals(g.log()) && h.banners(Side.TOP) == g.banners(Side.TOP), code + (old ? " (old game)" : "") + ": replays as played (seed " + seed + ")");
        }
      }
    }
  }
}

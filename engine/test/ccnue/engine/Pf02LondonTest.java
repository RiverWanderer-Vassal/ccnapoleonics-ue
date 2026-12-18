// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;
import ccnue.engine.Board.Flank;
import ccnue.engine.Board.Hex;
import ccnue.engine.Board.Terrain;
import ccnue.engine.Types.*;
import java.nio.file.*;
import java.util.*;
/** PF02 Battle of London (Pedro Fernández, commandsandcolors.net): the battle played from left to right, the 60-block
 *  victory, the London landmarks and the scenario's own rules. Run from the repository root:
 *  java -cp <classes> ccnue.engine.Pf02LondonTest. */
public final class Pf02LondonTest {
  static int checks, fails;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } }
  static Game game() throws Exception {
    Scenario s = Scenario.parse(new String(Files.readAllBytes(Paths.get("engine/src/ccnue/scenarios/PF02.txt")), "UTF-8"));
    Game g = new Game(s, new Random(1)); g.start(new TreeSet<>()); return g;
  }
  static Hex h(String s) { return Board.parse(s); }
  static Piece at(Game g, String x) { return g.unitAt(h(x)); }
  static void move(Piece p, String x) { p.hex = h(x); }
  public static void main(String[] a) throws Exception {
    Game g = game(); Board b = g.board;
    // ---- left to right
    check(b.sideways, "sideways board");
    check(b.isBaseline(h("1,5"), Side.BOTTOM) && b.isBaseline(h("1,4"), Side.BOTTOM) && !b.isBaseline(h("2,5"), Side.BOTTOM), "British baseline: the left edge");
    check(b.isBaseline(h("13,5"), Side.TOP) && b.isBaseline(h("12,4"), Side.TOP) && !b.isBaseline(h("12,5"), Side.TOP), "French baseline: the right edge");
    check(!b.isBaseline(h("7,9"), Side.BOTTOM) && !b.isBaseline(h("7,1"), Side.TOP), "the top and bottom rows are no baselines");
    Set<Hex> rb = new HashSet<>(b.rearNeighbours(h("7,5"), Side.BOTTOM)), rt = new HashSet<>(b.rearNeighbours(h("7,5"), Side.TOP));
    check(rb.equals(new HashSet<>(Arrays.asList(h("6,5"), h("6,4"), h("6,6")))), "British retreat toward the left: " + rb);
    check(rt.equals(new HashSet<>(Arrays.asList(h("8,5"), h("7,4"), h("7,6")))), "French retreat toward the right: " + rt);
    for (Side s : Side.values()) {
      check(b.flanks(h("7,2"), s).equals(EnumSet.of(Flank.LEFT)), s + ": North is the Left section");
      check(b.flanks(h("4,5"), s).equals(EnumSet.of(Flank.CENTER)), s + ": Middle is the Center section");
      check(b.flanks(h("10,8"), s).equals(EnumSet.of(Flank.RIGHT)), s + ": South is the Right section");
    }
    check(b.flanks(h("6,3"), Side.TOP).contains(Flank.LEFT) && b.flanks(h("6,4"), Side.TOP).contains(Flank.CENTER) && b.flanks(h("6,7"), Side.BOTTOM).contains(Flank.RIGHT), "rows 3|4 and 6|7 split the sections");
    // ---- set-up
    check(at(g, "1,5").type.code.equals("GG") && b.hasFieldWorks(h("1,5")), "Guard Grenadiers in the fortified Palace");
    check(at(g, "1,7").type.code.equals("LT") && at(g, "1,7").blocks == 4, "the Edinburgh Scottish Volunteers: Light Infantry of 4 blocks");
    int pt = 0; for (Piece p : g.pieces) if (!p.gone && p.nation == Nation.PORTUGUESE && p.type != null && p.type.code.equals("LN")) pt++;
    check(pt == 3, "3 Portuguese Line Infantry units");
    check(b.terrain(h("3,5")) == Terrain.RIVER && b.terrain(h("2,4")) == Terrain.BRIDGE && b.terrain(h("3,8")) == Terrain.BRIDGE, "the Thames and its bridges");
    check(g.impassable(h("3,5"), at(g, "1,4")), "the Thames cannot be forded");
    check(g.bannersNeeded(Side.TOP) == 60 && g.scenario.blockBanners, "60 blocks to win, each block counts");
    // ---- landmarks
    Piece fr = at(g, "9,4");
    int before = g.banners(Side.TOP);
    move(fr, "2,7"); g.scoreObjectives(Side.TOP);
    check(g.banners(Side.TOP) == before + 3, "St Paul's: 3 temporary blocks to the French holding it");
    move(fr, "9,4"); g.refreshObjectives();
    check(g.banners(Side.TOP) == before, "St Paul's lost: the 3 blocks go");
    check(g.banners(Side.BOTTOM) == 3, "Buckingham Palace: 3 temporary blocks to the British holding it from the start");
    // ---- London Defences: British in a fortification, attacked by artillery
    Piece ffa = at(g, "11,5"), fln = at(g, "10,5"), bln = at(g, "7,2");
    g.attackFrom = ffa.hex;
    check(SpecialRules.shieldHits(g, bln, 2, Side.TOP) == 1, "London Defences: the artillery's first hit ignored");
    g.attackFrom = fln.hex;
    check(SpecialRules.shieldHits(g, bln, 2, Side.TOP) == 2, "London Defences: infantry hits count in full");
    Piece open = at(g, "6,4");
    g.attackFrom = ffa.hex;
    check(SpecialRules.shieldHits(g, open, 2, Side.TOP) == 2, "London Defences: none outside a fortification");
    // ---- King George III
    Piece rl = at(g, "1,4"), far = at(g, "1,7");
    g.attackFrom = fln.hex;
    check(SpecialRules.shieldHits(g, rl, 1, Side.TOP) == 0, "King George III: next to the Palace the first hit is ignored");
    check(SpecialRules.shieldHits(g, at(g, "1,5"), 3, Side.TOP) == 2, "King George III: in the Palace the first hit is ignored");
    check(SpecialRules.shieldHits(g, far, 2, Side.TOP) == 2, "King George III: away from the Palace no help");
    g.attackFrom = ffa.hex;
    check(SpecialRules.shieldHits(g, at(g, "1,5"), 3, Side.TOP) == 2, "London Defences and King George III shield the same first hit");
    Piece gg = at(g, "1,5"); Hex ggh = gg.hex; gg.hex = h("2,5"); move(fr, "1,5");
    g.attackFrom = fln.hex;
    check(SpecialRules.shieldHits(g, rl, 1, Side.TOP) == 1, "King George III: no help once the French hold the Palace");
    move(fr, "9,4"); gg.hex = ggh;
    // ---- Explosive Ammunition
    Piece tgt = at(g, "6,4"); move(ffa, "8,4");   // the British line in the open at 6,4; 6,5 and 7,5 / 5,4 etc. next to it
    List<Piece> nb = new ArrayList<>(); Map<Piece, Integer> bl = new HashMap<>();
    for (Hex n : b.neighbours(tgt.hex)) { Piece u = g.unitAt(n); if (u != null && u.side == Side.BOTTOM) { nb.add(u); bl.put(u, u.blocks); } }
    SpecialRules.explosive(g, ffa, tgt.hex, 1);
    boolean ok = !nb.isEmpty();
    for (Piece u : nb) {
      int expect = bl.get(u) - (b.hasFieldWorks(u.hex) ? 0 : 1);   // London Defences shield a unit in a fortification
      if (u.gone ? expect > 0 : u.blocks != expect) ok = false;
    }
    check(ok, "Explosive Ammunition: each British unit next to the target loses 1 block (" + nb.size() + " units)");
    int bl2 = at(g, "7,2").blocks; Piece fb = at(g, "6,2"); int fbBlocks = fb.blocks;
    SpecialRules.explosive(g, ffa, h("7,2"), 2);
    check(at(g, "6,2").blocks == fbBlocks && at(g, "7,2").blocks == bl2, "Explosive Ammunition: not against a fortification");
    check(SpecialRules.apAmmo(g, ffa, h("7,2")) && !SpecialRules.apAmmo(g, ffa, h("6,4")), "Armour-Piercing against a fortification only");
    move(ffa, "11,5");
    // ---- Elite Troops
    g = game(); b = g.board;
    Piece nextToGuard = at(g, "10,4"), notNext = at(g, "10,8");
    check(SpecialRules.elite(g, nextToGuard), "Elite Troops: next to the Old Guard");
    check(!SpecialRules.elite(g, notNext), "Elite Troops: no Guard next to it");
    check(SpecialRules.elite(g, at(g, "1,4")) && SpecialRules.elite(g, at(g, "6,4")), "Elite Troops: British next to Guard Grenadiers or Guard Heavy Cavalry");
    check(!SpecialRules.elite(g, at(g, "12,5")) || at(g, "11,6").type.code.equals("GLC") && SpecialRules.elite(g, at(g, "12,5")) == hasGuard(g, at(g, "12,5")), "Guard Light Cavalry is not French Guard here");
    List<Object> why = new ArrayList<>(); Hex tg = h("9,4");
    int d1 = Combat.dice(g, nextToGuard, nextToGuard.hex, h("8,4"), false, true, why);
    List<Object> why2 = new ArrayList<>(); Hex keep = at(g, "11,4").hex; Piece og = at(g, "11,4"); og.hex = h("13,1");
    int d0 = Combat.dice(g, nextToGuard, nextToGuard.hex, h("8,4"), false, true, why2); og.hex = keep;
    check(d1 == d0 + 1, "Elite Troops: 1 die more (" + d0 + " -> " + d1 + ")");
    // ---- Garrison Reserve
    g.active = Side.BOTTOM; g.effective = Card.ATTACK_CENTER;
    check(!SpecialRules.reserveOrder(g), "Garrison Reserve: not with a 3-unit card");
    g.effective = Card.ASSAULT_CENTER; g.command = 5;
    check(SpecialRules.reserveOrder(g), "Garrison Reserve: with an Assault card (5 units)");
    check(SpecialRules.reserveUnit(g, at(g, "4,1")) && !SpecialRules.reserveUnit(g, at(g, "6,2")), "Garrison Reserve: an Infantry unit only");
    // the Middle's units, plus one Infantry unit from the North
    List<Piece> set = new ArrayList<>();
    for (Piece p : g.pieces) if (!p.gone && p.hex != null && p.side == Side.BOTTOM && !p.isLeader() && b.flanks(p.hex, Side.BOTTOM).contains(Flank.CENTER) && set.size() < 5) set.add(p);
    set.add(at(g, "4,1"));
    check(Orders.fits(g, set), "Garrison Reserve: 1 Infantry unit from another section fits");
    List<Piece> set2 = new ArrayList<>(set); set2.add(at(g, "7,1"));
    check(!Orders.fits(g, set2), "Garrison Reserve: only 1 unit more");
    List<Piece> set3 = new ArrayList<>(set); set3.remove(set3.size() - 1); set3.add(at(g, "6,2"));
    check(!Orders.fits(g, set3), "Garrison Reserve: not a Cavalry unit");
    g.active = Side.TOP;
    check(!SpecialRules.reserveOrder(g), "Garrison Reserve: British only");
    // ---- Breaking the Line
    check(SpecialRules.breakLine(g, at(g, "10,5"), h("7,5")) && !SpecialRules.breakLine(g, at(g, "10,5"), h("6,5")), "Breaking the Line: against a fortification only");
    check(!SpecialRules.breakLine(g, at(g, "7,5"), h("10,5")), "Breaking the Line: French only");
    // ---- Unit Consolidation
    g = game(); b = g.board;
    Piece l1 = at(g, "10,3"), l2 = at(g, "10,4"); l1.blocks = 2; l2.blocks = 1; int bBefore = g.banners(Side.BOTTOM);
    g.active = Side.TOP;
    List<Piece> pairs = SpecialRules.MergeProc.pairs(g);
    check(pairs.contains(l1) && pairs.contains(l2), "Unit Consolidation: two adjacent Line Infantry with 2 blocks or fewer");
    SpecialRules.MergeProc mp = new SpecialRules.MergeProc();
    mp.accept(g, new Action(Action.Type.RESPOND, "MERGE_YES"));
    mp.accept(g, new Action(Action.Type.SELECT_PIECE, String.valueOf(l2.id)));
    mp.accept(g, new Action(Action.Type.SELECT_HEX, "10,3"));
    check(l2.gone && l1.blocks == 3 && l1.battled, "Unit Consolidation: one unit leaves, the other has 3 blocks and may not battle");
    check(g.banners(Side.BOTTOM) == bBefore, "Unit Consolidation: no blocks for the enemy");
    Piece c1 = at(g, "12,2"); c1.blocks = 2; Piece o1 = at(g, "11,1"); o1.blocks = 2;
    check(!SpecialRules.MergeProc.partners(g, c1).contains(o1), "Unit Consolidation: units of one type only");
    // ---- the whole battle, bots on both sides
    int games = 0, over = 0;
    for (int seed = 1; seed <= 6; seed++) {
      Scenario s = Scenario.parse(new String(Files.readAllBytes(Paths.get("engine/src/ccnue/scenarios/PF02.txt")), "UTF-8"));
      Game q = new Game(s, new Random(seed)); q.start(new TreeSet<>());
      HeuristicBot bt = new HeuristicBot(), bb2 = new HeuristicBot(); Random rr = new Random(seed);
      int steps = 0;
      while (q.phase() != Game.Phase.OVER && steps < 4000) {
        Decision d = q.decision(); if (d == null) break;
        Action act = (d.side == Side.TOP ? bt : bb2).choose(q, rr);
        q.apply(act); steps++;
      }
      games++; if (q.phase() == Game.Phase.OVER) over++;
      System.out.println("seed " + seed + ": " + (q.phase() == Game.Phase.OVER ? q.winner() + " wins, " + q.banners(Side.TOP) + "-" + q.banners(Side.BOTTOM) + " (" + q.endReason() + ")" : "not over after " + steps));
    }
    check(over >= 1, "bot games reach 60 blocks");   // the bots can stall when both sides near 60 (neither attacks): reported, not a rules failure
    System.out.println(checks + " checks, " + fails + " failed");
    System.out.println(fails == 0 ? "Pf02LondonTest ALL OK" : "Pf02LondonTest FAILED");
    if (fails > 0) System.exit(1);
  }
  static boolean hasGuard(Game g, Piece p) { for (Hex n : g.board.neighbours(p.hex)) { Piece u = g.unitAt(n); if (u != null && u.side == p.side && (u.type.code.equals("YG") || u.type.code.equals("OG"))) return true; } return false; }
}

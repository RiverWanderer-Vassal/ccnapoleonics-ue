// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * The engine rules added for the official EPIC scenarios (6 Nov 2026), checked directly:
 * <ul>
 * <li>EPIC05 Raab, the Pancza: impassable for artillery, Infantry and Cavalry stop on it, Cavalry -2 battling out of it,
 *     no reduction into it, and it breaks a Cavalry Charge; three sections clear of the French score at the start.</li>
 * <li>EPIC06 Talavera, the Sierra de Segurilla: entered as hills; Infantry -1 battling up, Cavalry -2 up and down.</li>
 * <li>EPIC10 Möckern: no exit banner for a Cossack unit.</li>
 * <li>EPIC11 Orthez: the Allies exit over the French left section of the French baseline only (also M517).</li>
 * <li>EPIC16 Medellín: a Spanish Command card lost at the 2nd, 4th and 6th banner lost, down to three cards; four
 *     squares from Command cards at a time.</li>
 * <li>EPIC22 Wavre: the bridge barricade stops a French unit, is offered for removal to an ordered French unit that starts
 *     on it, and its removal moves the banner from the Prussians to the French.</li>
 * <li>Iconic Commanders (Grand Battles rule book 2025, section 6; new games): Napoleon's extra card and discard (EPIC13) and
 *     Scout keep-both (EPIC20), Wellington's redeployment (EPIC19), Blücher's No Quarter (EPIC20), the Archduke's Hungarian
 *     line infantry (EPIC04 with an iconic: line), and none of them in a game started before (legacy start).</li>
 * </ul>
 */
public class EpicRulesTest {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }
  static Scenario scen(String code) { for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(code)) return s; } throw new IllegalStateException(code); }
  static Game game(String code) { Game g = new Game(scen(code), new Random(3)); g.start(new HashSet<>(Collections.singleton("DECK:GMT90"))); return g; }
  static Piece of(Game g, Side s, Arm arm) { for (Piece p : g.pieces) if (p.side == s && !p.isLeader() && p.arm() == arm && !p.gone) return p; return null; }

  static String key(Game g) { Decision d = g.decision(); return d == null || d.msg == null ? "" : d.msg.key; }
  static void toBattle(Game g) { for (int i = 0; i < 200 && g.decision().kind != Decision.Kind.PLAY_CARD; i++) RandomPlayer.step(g, new Random(i)); }
  /** A French unit alone in the open, a hex in from the Prussian side, hit by a Prussian unit for one flag. */
  static Piece lone(Game g, int blocks) {
    Piece u = of(g, Side.BOTTOM, Arm.INFANTRY);
    for (Hex h : g.board.allHexes()) {
      if (g.occupied(h) || g.board.terrain(h) != Terrain.CLEAR || g.board.tile(h) != Terrain.CLEAR) continue;
      boolean clear = true; for (Hex n : g.board.neighbours(h)) if (g.occupied(n) || g.board.terrain(n) != Terrain.CLEAR) clear = false;
      if (!clear || g.board.rearNeighbours(h, Side.BOTTOM).isEmpty()) continue;
      Piece l = g.leaderAt(u.hex); if (l != null && l.side == u.side) l.hex = Board.parse("1,1");
      u.hex = h; u.blocks = blocks; return u;
    }
    throw new IllegalStateException("no open hex");
  }
  static void iconic() {
    { // Napoleon: one more card dealt, one discarded before the battle
      Game g = game("EPIC13");
      check(key(g).equals("prompt.dealDiscard") && g.decision().side == Side.BOTTOM && g.hands.get(Side.BOTTOM).size() == 7, "Napoleon (Iconic): 7 cards dealt, one to discard (" + key(g) + ", " + g.hands.get(Side.BOTTOM).size() + ")");
      toBattle(g);
      check(g.hands.get(Side.BOTTOM).size() == 6 && g.hands.get(Side.TOP).size() == 5, "Napoleon (Iconic): 6 cards for the battle, the Russians 5");
      Game.legacyStart = true; Game o = game("EPIC13"); Game.legacyStart = false;
      check(!key(o).equals("prompt.dealDiscard") && o.hands.get(Side.BOTTOM).size() == 6, "Napoleon: no extra card in a game started before 0.1.74");
      check(g.scoutKeeps(Side.BOTTOM) && !g.scoutKeeps(Side.TOP) && !o.scoutKeeps(Side.BOTTOM), "Napoleon (Iconic): keeps both Scout cards in new games only");
    }
    { // Wellington: up to 4 hexes of redeployment
      Game g = game("EPIC19"); toBattleOr(g, "prompt.redeploy");
      check(key(g).equals("prompt.redeploy") && g.decision().side == Side.TOP && g.redeployHexes(Side.TOP) == 4, "Wellington (Iconic): redeploys 4 hexes before the battle (" + key(g) + ")");
      Game.legacyStart = true; Game o = game("EPIC19"); Game.legacyStart = false;
      check(o.redeployHexes(Side.TOP) == 0, "Wellington: no redeployment in a game started before 0.1.74");
      check(game("EPIC21").redeployHexes(Side.TOP) == 4, "EPIC21: Wellington's redeployment as before");
    }
    for (int blocks : new int[] { 3, 1 }) { // Blücher's No Quarter
      Game g = game("EPIC20"); toBattle(g);
      Piece u = lone(g, blocks); Hex at = u.hex; int iw = g.ironWill(Side.TOP), tb = g.banners(Side.TOP);
      check(iw > 0, "EPIC20: the Prussians have Iron Will counters");
      g.push(new Combat.RetreatProc(u.id, 1, false, false, Side.TOP, false)); g.pump();
      if (g.decision().kind == Decision.Kind.IGNORE_FLAGS) { g.procs.peek().accept(g, new Action(Action.Type.IGNORE_FLAGS, "0")); g.pump(); }
      if (g.decision().kind == Decision.Kind.RETREAT) { g.procs.peek().accept(g, new Action(Action.Type.RETREAT, g.decision().hexes.get(0).toString())); g.pump(); }
      check(!u.hex.equals(at), "No Quarter: the unit has retreated first");
      check(key(g).equals("prompt.noQuarter") && g.decision().side == Side.TOP, "Blücher (Iconic): No Quarter offered to the Prussians after the retreat (" + key(g) + ")");
      if (!key(g).equals("prompt.noQuarter")) continue;
      check(g.procs.peek().accept(g, new Action(Action.Type.RESPOND, "NO_QUARTER")), "No Quarter accepted"); g.pump();
      check(g.ironWill(Side.TOP) == iw - 1, "No Quarter: one Iron Will counter spent");
      if (blocks > 1) check(!u.gone && u.blocks == blocks - 1 && !u.hex.equals(at), "No Quarter: a block lost, then the retreat (" + u + ")");
      else check(u.gone && g.banners(Side.TOP) == tb + 1, "No Quarter: the unit's last block, eliminated for a banner");
      check(g.procs.isEmpty(), "No Quarter: the retreat is done (" + key(g) + ")");
    }
    { // ... asked when the end hex is clicked in place of ignoring flags: then the retreat to that hex
      Game g = game("EPIC20"); toBattle(g); Piece u = lone(g, 3); int iw = g.ironWill(Side.TOP);
      List<Hex> side = new ArrayList<>(g.board.neighbours(u.hex)); side.removeAll(g.board.rearNeighbours(u.hex, Side.BOTTOM));
      int put = 0; for (Piece p : g.pieces) if (put < 2 && p != u && p.side == Side.BOTTOM && !p.isLeader() && !p.gone && p.hex != null && g.leaderAt(p.hex) == null) p.hex = side.get(put++);   // support: one flag it may ignore, so it is asked
      g.push(new Combat.RetreatProc(u.id, 2, false, false, Side.TOP, false)); g.pump();
      check(g.decision().kind == Decision.Kind.IGNORE_FLAGS && !g.decision().hexes.isEmpty(), "No Quarter: the flags question with its end hexes (" + key(g) + ")");
      if (g.decision().kind == Decision.Kind.IGNORE_FLAGS && !g.decision().hexes.isEmpty()) {
        Hex end = g.decision().hexes.get(0);
        g.procs.peek().accept(g, new Action(Action.Type.RETREAT, end.toString())); g.pump();
        check(key(g).equals("prompt.noQuarter") && u.blocks == 3 && u.hex.equals(end), "No Quarter asked after the retreat to the hex clicked (" + key(g) + ")");
        g.procs.peek().accept(g, new Action(Action.Type.RESPOND, "NO_QUARTER")); g.pump();
        check(u.blocks <= 2 && g.ironWill(Side.TOP) == iw - 1 && (u.gone || u.hex.equals(end)), "No Quarter, then the retreat to " + end + " (" + u + ")");
      }
    }
    { // ... after a retirement too (any retreat), whoever caused it
      Game g = game("EPIC20"); toBattle(g); Piece u = lone(g, 3); Hex at = u.hex; int iw = g.ironWill(Side.TOP);
      Combat.RetreatProc rp = new Combat.RetreatProc(u.id, 0, false, true, Side.BOTTOM, true); g.push(rp); g.pump();
      if (g.decision().kind == Decision.Kind.RETREAT) { g.procs.peek().accept(g, new Action(Action.Type.RETREAT, g.decision().hexes.get(0).toString())); g.pump(); }
      check(key(g).equals("prompt.noQuarter") && !u.hex.equals(at), "No Quarter after a French unit retires (" + key(g) + ")");
      if (key(g).equals("prompt.noQuarter")) { g.procs.peek().accept(g, new Action(Action.Type.RESPOND, "NO_QUARTER")); g.pump(); check(u.blocks == 2 && g.ironWill(Side.TOP) == iw - 1, "No Quarter after retiring: a block lost"); }
      Piece pr = of(g, Side.TOP, Arm.INFANTRY); int iw2 = g.ironWill(Side.TOP);
      Combat.RetreatProc pp = new Combat.RetreatProc(pr.id, 0, false, true, Side.BOTTOM, true); g.push(pp); g.pump();
      for (int i = 0; i < 5 && g.procs.peek() == pp && g.decision().kind == Decision.Kind.RETREAT; i++) { pp.accept(g, new Action(Action.Type.RETREAT, g.decision().hexes.get(0).toString())); g.pump(); }
      boolean asked = false; for (Game.Proc x : g.procs) if (x instanceof Combat.NoQuarterProc) asked = true;
      check(!asked && !pp.noQuarter(g, pr) && g.ironWill(Side.TOP) == iw2, "No Quarter: never for a Prussian unit's own retreat");
    }
    { // ... declined, and not in a game started before 0.1.74
      Game g = game("EPIC20"); toBattle(g); Piece u = lone(g, 3); int iw = g.ironWill(Side.TOP);
      g.push(new Combat.RetreatProc(u.id, 1, false, false, Side.TOP, false)); g.pump();
      if (g.decision().kind == Decision.Kind.IGNORE_FLAGS) { g.procs.peek().accept(g, new Action(Action.Type.IGNORE_FLAGS, "0")); g.pump(); }
      if (key(g).equals("prompt.noQuarter")) { g.procs.peek().accept(g, new Action(Action.Type.RESPOND, "NO_QUARTER_NO")); g.pump(); }
      check(u.blocks == 3 && g.ironWill(Side.TOP) == iw, "No Quarter declined: nothing spent, no block lost");
      Game.legacyStart = true; Game o = game("EPIC20"); Game.legacyStart = false; toBattle(o); Piece v = lone(o, 3);
      o.push(new Combat.RetreatProc(v.id, 1, false, false, Side.TOP, false)); o.pump();
      if (o.decision().kind == Decision.Kind.IGNORE_FLAGS) { o.procs.peek().accept(o, new Action(Action.Type.IGNORE_FLAGS, "0")); o.pump(); }
      check(!key(o).equals("prompt.noQuarter") && v.blocks == 3, "No Quarter: not in a game started before 0.1.74");
    }
    { // the Archduke: three Hungarian line infantry, 5 blocks and +1 die
      Scenario s = scen("EPIC04"); s.iconic.put(Side.TOP, "ARCHDUKE");
      Game g = new Game(s, new Random(3)); g.start(new HashSet<>(Collections.singleton("DECK:GMT90")));
      toBattleOr(g, "prompt.hungarian");
      check(key(g).equals("prompt.hungarian") && g.decision().side == Side.TOP, "Archduke (Iconic): Hungarian line infantry chosen before the battle (" + key(g) + ")");
      List<Piece> hu = new ArrayList<>();
      for (int i = 0; i < 3 && key(g).equals("prompt.hungarian"); i++) { Piece p = g.piece(g.decision().pieces.get(0)); hu.add(p); g.apply(new Action(Action.Type.SELECT_PIECE, String.valueOf(p.id))); }
      check(hu.size() == 3 && !key(g).equals("prompt.hungarian"), "Archduke: three units");
      for (Piece p : hu) check(p.hungarian && p.blocks == 5 && p.nation == Nation.AUSTRIAN && p.type.code.equals("LN"), "Archduke: " + p + " Hungarian, 5 blocks");
      Piece h = hu.get(0), f = of(g, Side.BOTTOM, Arm.INFANTRY);
      int with = Combat.dice(g, h, h.hex, f.hex, true, false, null); h.hungarian = false; int without = Combat.dice(g, h, h.hex, f.hex, true, false, null); h.hungarian = true;
      check(with == without + 1, "Archduke: +1 die (" + with + " / " + without + ")");
      h.blocks = 3; check(h.full() == 5, "Archduke: rallies back to 5");
      Piece c = h.copy(); check(c.hungarian, "Archduke: the Hungarian marker survives a copy");
    }
  }
  static void toBattleOr(Game g, String k) { for (int i = 0; i < 200 && g.decision().kind != Decision.Kind.PLAY_CARD && !key(g).equals(k); i++) RandomPlayer.step(g, new Random(i)); }

  public static void main(String[] a) {
    { // EPIC05 the Pancza
      Game g = game("EPIC05"); Hex pz = Board.parse("9,6");
      Piece art = of(g, Side.BOTTOM, Arm.ARTILLERY), cav = of(g, Side.BOTTOM, Arm.CAVALRY), inf = of(g, Side.BOTTOM, Arm.INFANTRY);
      check(g.impassable(pz, art) && !g.impassable(pz, cav) && !g.impassable(pz, inf), "EPIC05: the Pancza is impassable for artillery only");
      check(g.stopsAt(pz, cav) && g.stopsAt(pz, inf), "EPIC05: the Pancza stops infantry and cavalry");
      Hex open = Board.parse("9,7");
      check(Combat.terrainReduction(g, cav, pz, open, true) == 2, "EPIC05: cavalry -2 battling out of the Pancza (" + Combat.terrainReduction(g, cav, pz, open, true) + ")");
      check(Combat.terrainReduction(g, inf, pz, open, true) == 0, "EPIC05: infantry no reduction out of the Pancza");
      check(Combat.terrainReduction(g, cav, open, pz, true) == 0 && Combat.terrainReduction(g, inf, open, pz, true) == 0, "EPIC05: no reduction battling into the Pancza");
      check(Combat.breaksCharge(g, pz) && !Combat.breaksCharge(g, open), "EPIC05: the Pancza breaks a charge");
      check(!g.stopsAt(Board.parse("3,4"), inf), "EPIC05: no restriction at the ford");
      for (int i = 0; i < 50 && g.decision().kind != Decision.Kind.PLAY_CARD; i++) RandomPlayer.step(g, new Random(i));
      check(g.banners(Side.TOP) == 3, "EPIC05: the Austrians start with 3 banners (" + g.banners(Side.TOP) + ")");
    }
    { // EPIC06 the Sierra de Segurilla
      Game g = game("EPIC06"); Hex st = Board.parse("19,4"), low = Board.parse("18,4");
      Piece inf = of(g, Side.BOTTOM, Arm.INFANTRY), cav = of(g, Side.BOTTOM, Arm.CAVALRY);
      check(g.board.terrain(st) == Terrain.HILL && !g.impassable(st, inf), "EPIC06: the Sierra de Segurilla may be entered");
      check(Combat.terrainReduction(g, inf, low, st, true) == 1, "EPIC06: infantry -1 battling up the Sierra");
      check(Combat.terrainReduction(g, cav, low, st, true) == 2 && Combat.terrainReduction(g, cav, st, low, true) == 2, "EPIC06: cavalry -2 battling up and down the Sierra");
    }
    { // EPIC10 no Cossack exit banner; EPIC11 the French left only
      Game g = game("EPIC10"); boolean nc = false; for (Scenario.Exit e : g.scenario.exits) if (e.noCossack) nc = true;
      check(nc, "EPIC10: Cossacks bring no exit banner");
      Game o = game("EPIC11"); Piece u = of(o, Side.TOP, Arm.INFANTRY); int ok = 0, no = 0;
      for (int c = 1; c <= 20; c++) { Hex h = Board.parse(c + "," + o.board.rows); if (!o.board.onBoard(h)) continue; u.moved = 0; u.hex = h; if (o.exitFrom(h, u) != null) { ok++; check(o.board.flanks(h, Side.TOP).contains(Flank.RIGHT), "EPIC11: an exit outside the French left at " + h); } else no++; }
      check(ok > 0 && no > 0, "EPIC11: exits over part of the French baseline only (" + ok + " of " + (ok + no) + ")");
    }
    { // EPIC16 the Spanish hand and squares
      Game g = game("EPIC16");
      for (int i = 0; i < 50 && g.decision().kind != Decision.Kind.PLAY_CARD; i++) RandomPlayer.step(g, new Random(i));
      int start = g.hands.get(Side.TOP).size();
      check(start == 6, "EPIC16: the Spanish start with 6 cards (" + start + ")");
      int[] after = new int[8];
      for (int b = 1; b <= 7; b++) { g.gainBanner(Side.BOTTOM, ccue.engine.Msg.of("why.exited", b)); after[b] = g.hands.get(Side.TOP).size(); }
      check(after[1] == 6 && after[2] == 5 && after[3] == 5 && after[4] == 4 && after[6] == 3 && after[7] == 3, "EPIC16: a card lost at the 2nd, 4th and 6th banner lost, never below 3: " + Arrays.toString(after));
      check(g.scenario.squareMax.get(Side.TOP) == 4, "EPIC16: four Spanish squares at a time");
    }
    { // SQ_SPARE (Mark, 19 Dec 2026): Medellín's Spanish track has 4 places, shrinking with the hand towards 2; Hasty Square on a spare marker
      Game g = game("EPIC16"); toBattle(g);
      check(g.option(Game.SQ_SPARE), "SQ_SPARE on in a new game");
      check(g.squarePlaces(Side.TOP) == 4 && g.squareTrack(Side.TOP).length == 4, "EPIC16: the Spanish track shows 4 places (" + g.squareTrack(Side.TOP).length + ")");
      check(g.squarePlaces(Side.BOTTOM) == 4, "EPIC16: the French track, 5 cards less one (" + g.squarePlaces(Side.BOTTOM) + ")");
      check(g.spareSquareMarker(Side.TOP) == 5, "EPIC16: a Hasty Square takes spare marker 5 (" + g.spareSquareMarker(Side.TOP) + ")");
      List<Piece> inf = new ArrayList<>(); for (Piece p : g.pieces) if (p.side == Side.TOP && !p.gone && p.arm() == Arm.INFANTRY && !p.inSquare()) inf.add(p);
      for (int k = 0; k < 4; k++) { int i = g.freeSquareSlot(Side.TOP); check(i == k, "EPIC16: square " + (k + 1) + " takes place " + (k + 1) + " (" + i + ")"); g.squareTrack.get(Side.TOP)[i] = g.hands.get(Side.TOP).remove(0); inf.get(k).squareSlot = i + 1; }
      check(g.freeSquareSlot(Side.TOP) == -1, "EPIC16: no fifth square by a Command card");
      int k5 = g.spareSquareMarker(Side.TOP); check(k5 == 5, "EPIC16: Hasty Square still possible, marker 5 (" + k5 + ")");
      inf.get(4).squareSlot = Game.HASTY_MARKER + k5;
      check(g.spareSquareMarker(Side.TOP) == 6 && g.squareTrack(Side.TOP).length == 4, "EPIC16: the next spare marker is 6, the track unchanged");
      inf.get(5).squareSlot = Game.HASTY_MARKER + 6;
      check(g.spareSquareMarker(Side.TOP) == 0, "EPIC16: a third Hasty Square shows a blank marker, never limited");
      g.returnSquareCard(inf.get(4)); check(!inf.get(4).inSquare() && g.spareSquareMarker(Side.TOP) == 5, "EPIC16: leaving a Hasty Square frees its marker, no card involved");
      for (int k = 0; k < 4; k++) g.returnSquareCard(inf.get(k));
      inf.get(5).squareSlot = 0;
      int[] places = new int[8];
      for (int b = 1; b <= 7; b++) { g.gainBanner(Side.BOTTOM, ccue.engine.Msg.of("why.exited", b)); places[b] = g.squarePlaces(Side.TOP); }
      check(places[1] == 4 && places[2] == 4 && places[4] == 3 && places[6] == 2 && places[7] == 2, "EPIC16: the track shrinks with the hand: " + Arrays.toString(places));
      check(g.spareSquareMarker(Side.TOP) == 3, "EPIC16: with 2 places, marker 3 is spare");
      Game b = game("S101"); toBattle(b);
      check(b.squarePlaces(Side.TOP) == 4 && b.spareSquareMarker(Side.TOP) == 0, "base game: a Hasty Square shows a blank marker (all four numbered ones belong to the track)");
      Piece bi = null; for (Piece p : b.pieces) if (p.side == Side.TOP && p.arm() == Arm.INFANTRY) { bi = p; break; }
      bi.squareSlot = Game.HASTY_MARKER;
      check(b.freeSquareSlot(Side.TOP) == 0, "base game: a Hasty Square takes no place on the track (" + b.freeSquareSlot(Side.TOP) + ")");
    }
    { // EPIC22 the bridge barricade
      Game g = game("EPIC22"); Hex br = g.scenario.barricadeHex;
      Piece fr = of(g, Side.BOTTOM, Arm.INFANTRY), pr = of(g, Side.TOP, Arm.INFANTRY);
      check(br != null && g.stopsAt(br, fr) && !g.stopsAt(br, pr), "EPIC22: the barricade stops a French unit, not a Prussian");
      for (int i = 0; i < 50 && g.decision().kind != Decision.Kind.PLAY_CARD; i++) RandomPlayer.step(g, new Random(i));
      check(g.banners(Side.TOP) >= 1, "EPIC22: the Prussians start with the barricade's banner");
      Piece on = g.unitAt(br); if (on != null) on.hex = Board.parse("1,1");
      fr.hex = br; fr.ordered = true; fr.moved = 0; fr.moveDone = false; g.active = Side.BOTTOM;
      Game.Proc p = SpecialRules.barricade(g);
      check(p != null, "EPIC22: removal offered to an ordered French unit that starts on the barricade");
      int t0 = g.banners(Side.TOP), b0 = g.banners(Side.BOTTOM);
      if (p != null) {
        Decision d = p.run(g);
        check(d.options.contains("BARRICADE") && d.options.contains("BARRICADE_NO"), "EPIC22: the two choices");
        p.accept(g, new Action(Action.Type.RESPOND, "BARRICADE"));
        check(g.barricadeDown && fr.moveDone && fr.noBattle, "EPIC22: removed, and the unit neither moves nor battles");
        check(g.banners(Side.BOTTOM) == b0 + 1 && g.banners(Side.TOP) == t0 - 1, "EPIC22: the French gain a permanent banner, the Prussians lose theirs (" + t0 + "/" + b0 + " -> " + g.banners(Side.TOP) + "/" + g.banners(Side.BOTTOM) + ")");
        check(!g.stopsAt(br, fr), "EPIC22: no restriction once removed");
        check(SpecialRules.barricade(g) == null, "EPIC22: not offered again");
      }
    }
    { // EPIC13 frozen lakes (2026 Terrain Chart): stop, -1 into (infantry and artillery in melee only) and out, artillery may enter
      Game g = game("EPIC13"); Hex fz = Board.parse("11,5"), open = Board.parse("12,5");
      Piece inf = of(g, Side.BOTTOM, Arm.INFANTRY), cav = of(g, Side.BOTTOM, Arm.CAVALRY), art = of(g, Side.BOTTOM, Arm.ARTILLERY);
      check(g.board.tile(fz) == Terrain.FROZEN_LAKE, "EPIC13: the frozen lakes");
      check(!g.impassable(fz, art) && g.stopsAt(fz, inf), "EPIC13: a frozen lake bears artillery and stops movement");
      check(Combat.terrainReduction(g, inf, open, fz, true) == 1 && Combat.terrainReduction(g, inf, open, fz, false) == 0, "EPIC13: infantry -1 into a frozen lake in melee only");
      check(Combat.terrainReduction(g, cav, open, fz, false) == 1 || Combat.terrainReduction(g, cav, open, fz, true) == 1, "EPIC13: cavalry -1 into a frozen lake");
      check(Combat.terrainReduction(g, art, fz, open, false) == 1, "EPIC13: -1 battling out of a frozen lake");
    }
    { // EPIC22 Stengel's command: from the exit hex at the left edge only, two banners when he and both units have left
      Game g = game("EPIC22"); Hex ex = Board.parse("1,4");
      List<Piece> cmd = new ArrayList<>(); for (Piece p : g.pieces) if (p.exitGroup > 0) cmd.add(p);
      check(cmd.size() == 3, "EPIC22: Stengel and two infantry units in the command (" + cmd.size() + ")");
      Piece other = null; for (Piece p : g.pieces) if (p.side == Side.TOP && !p.isLeader() && p.exitGroup == 0) { other = p; break; }
      check(other == null || g.exitFrom(ex, other) == null, "EPIC22: no other unit exits there");
      int b0 = g.banners(Side.TOP);
      for (int i = 0; i < cmd.size(); i++) {
        Piece p = cmd.get(i); Hex to = g.exitFrom(ex, p);
        check(to != null && g.offBoard(to), "EPIC22: " + p + " may leave from the exit hex");
        p.hex = ex; g.exit(p, null);
        check(g.banners(Side.TOP) == b0 + (i == cmd.size() - 1 ? 2 : 0), "EPIC22: banners after " + (i + 1) + " of the command left: " + (g.banners(Side.TOP) - b0));
      }
    }
    iconic();
    System.out.println("EPIC rules: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

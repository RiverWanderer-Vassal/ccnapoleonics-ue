// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Scenario rules of option SCEN_1115 (docs/scenario-rules-status.md); games begun before it keep what they had.
 * MD07: the battle-notes version of the scenario (a different map and set-up), with the old one kept for saved games
 * by since/until SCEN_1115 unit and leader lines (the pieces are made again when the set-up differs).
 * Run: java -cp &lt;classes&gt; ccnue.engine.ScenarioRules1115Test (ALL OK).
 */
public class ScenarioRules1115Test {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static Game game(String code, boolean old, long seed, String... opts) {
    boolean was = Game.legacyStart; Game.legacyStart = old;
    try {
      Set<String> o = new HashSet<>(Arrays.asList(opts)); o.add("DECK:GMT90");
      Game g = new Game(ScenarioAnswersTest.scen(code), new Random(seed)); g.start(o); return g;
    } finally { Game.legacyStart = was; }
  }
  static String key(Game g) { Decision d = g.decision(); return d == null || d.msg == null ? "" : d.msg.key; }
  static int count(Game g, Side s, Nation n, String code) { int k = 0; for (Piece p : g.pieces) if (!p.isLeader() && p.side == s && p.nation == n && p.type.code.equals(code)) k++; return k; }

  public static void main(String[] a) {
    md07();
    extra();
    replays();
    System.out.println(fail == 0 ? "ScenarioRules1115Test ALL OK (" + pass + ")" : "ScenarioRules1115Test FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }

  static void md07() {
    Game g = game("MD07", false, 1), o = game("MD07", true, 1);
    check(count(g, Side.BOTTOM, Nation.FRENCH, "SW") == 3, "MD07: three French Swiss units");
    check(count(g, Side.BOTTOM, Nation.RUSSIAN, "LN") == 5 && count(g, Side.BOTTOM, Nation.RUSSIAN, "LT") == 1, "MD07: the Bavarian Line and Light Infantry (Russian rules)");
    boolean four = true; for (Piece p : g.pieces) if (!p.isLeader() && p.side == Side.BOTTOM && p.nation == Nation.RUSSIAN && (p.type.code.equals("LN") || p.type.code.equals("LT")) && p.blocks != 4) four = false;
    check(four, "MD07: the Bavarian infantry at 4 blocks");
    check(count(o, Side.BOTTOM, Nation.FRENCH, "SW") == 0 && count(o, Side.BOTTOM, Nation.RUSSIAN, "LN") == 0, "MD07 (old game): the old set-up");
    check(g.scenario.first == Side.BOTTOM && o.scenario.first == Side.TOP, "MD07: the French move first (old game: the Russians)");
    check(g.board.terrain(Board.hex(8, 5)) == Terrain.RIVER && o.board.terrain(Board.hex(9, 7)) == Terrain.RIVER, "MD07: each game its own map (the lake)");
    check(g.board.hasFieldWorks(Board.hex(7, 7)) && !g.board.hasFieldWorks(Board.hex(10, 8)) && o.board.hasFieldWorks(Board.hex(10, 8)), "MD07: each game its own field works");
    check("Spas".equals(g.board.label(Board.hex(10, 5))) && o.board.label(Board.hex(10, 5)) == null, "MD07: each game its own labels");
    check(g.motherRussiaBonus(Side.TOP) == 3 && o.motherRussiaBonus(Side.TOP) == 0, "MD07: an 8-dice Mother Russia roll (old game: 5)");
    check(g.scenario.objectives.size() == 1 && g.scenario.objectives.get(0).side == null && !g.scenario.objectives.get(0).win, "MD07: Spas and Prismenitza for both sides");
    check(o.scenario.objectives.get(0).win, "MD07 (old game): the Sudden Death in Polotsk");
    Set<Integer> ids = new HashSet<>(); for (Piece p : o.pieces) ids.add(p.id);
    check(ids.size() == o.pieces.size(), "MD07 (old game): piece ids unique after the rebuild");
  }

  /** Further SCEN_1115 checks are added here as rules are implemented. */
  static void extra() { kp01(); moveCaps(); m501(); gg07(); }

  /** GG07: 2 Tactician cards at the end of French turn 2, 3 Command cards at the end of turn 3, Desaix's four units on
   *  adjacent baseline hexes at the end of turn 4 (Desaix with the Light Infantry). */
  static void gg07() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("GG07", old, 6); Random r = new Random(6);
      boolean placed = false; List<Hex> hexes = new ArrayList<>();
      for (int i = 0; i < 8000 && g.phase() != Game.Phase.OVER && g.turn() <= 10; i++) {
        if ("prompt.arrivalUnit".equals(key(g)) || "prompt.arrivalLeader".equals(key(g))) {
          placed = true;
          check(g.active() == Side.BOTTOM && (g.turn() + 1) / 2 == 4, "GG07: at the end of French turn 4");
          Hex h = g.decision().hexes.get(0); g.apply(new Action(Action.Type.SELECT_HEX, h.toString())); hexes.add(h); continue;
        }
        RandomPlayer.step(g, r);
      }
      int draws = 0, tac = 0; for (ccue.engine.Msg m : g.logMsgs()) { if ("log.turnDrawCards".equals(m.key)) draws++; if ("log.turnDrawTactician".equals(m.key)) tac++; }
      if (old) { check(!placed && draws == 0 && tac == 0, "GG07 (old game): no late reaction"); continue; }
      if (g.phase() == Game.Phase.OVER && !placed) continue;
      check(draws == 1 && tac == 1, "GG07: the late draws (" + draws + ", " + tac + ")");
      check(placed && hexes.size() >= 2, "GG07: units and Desaix placed (" + hexes.size() + ")");
      boolean adj = true; for (int k = 1; k < Math.min(4, hexes.size() - 1); k++) { boolean any = false; for (int j = 0; j < k; j++) if (g.board.adjacent(hexes.get(k), hexes.get(j))) any = true; if (!any) adj = false; }
      check(adj, "GG07: on adjacent hexes");
      Piece d = null; for (Piece p : g.pieces) if ("Desaix".equals(p.name)) d = p;
      check(d == null || d.hex == null || (g.unitAt(d.hex) != null && g.unitAt(d.hex).type.code.equals("LT")) || d.hex.equals(hexes.get(hexes.size() - 1)), "GG07: Desaix with the Light Infantry unit");
    }
  }

  /** M501: French cavalry and Leaders leave by the left-edge ford and bridge, a banner for each block. */
  static void m501() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("M501", old, 5);
      Piece cav = null, inf = null, ldr = null;
      for (Piece p : g.pieces) if (p.side == Side.BOTTOM && p.hex != null) { if (p.isLeader()) ldr = p; else if (p.arm() == Arm.CAVALRY) cav = p; else inf = p; }
      Hex bridge = Board.hex(1, 3);
      Piece there = g.unitAt(bridge); if (there != null && there != cav) there.hex = Board.hex(13, 9);
      cav.hex = bridge;
      Hex to = g.exitFrom(bridge, cav);
      if (old) { check(to == null, "M501 (old game): no exit"); continue; }
      check(to != null && to.c == 0, "M501: cavalry may leave by the bridge");
      if (inf != null) { inf.hex = Board.hex(1, 7); check(g.exitFrom(Board.hex(1, 7), inf) == null, "M501: not infantry"); }
      int b = g.banners(Side.BOTTOM), blocks = cav.blocks;
      g.exitTo = to; g.exit(cav, null); g.exitTo = null;
      check(g.banners(Side.BOTTOM) == Math.min(b + blocks, g.scenario.banners), "M501: a banner for each of its " + blocks + " blocks");
      if (ldr != null && g.phase() != Game.Phase.OVER) {
        ldr.hex = Board.hex(1, 7); Hex lt = g.exitFrom(Board.hex(1, 7), ldr);
        int lb = g.banners(Side.BOTTOM);
        check(lt != null, "M501: a Leader may leave by the ford");
        g.exitTo = lt; g.exit(ldr, null); g.exitTo = null;
        check(g.banners(Side.BOTTOM) == lb + 1, "M501: one banner for a Leader");
      }
    }
  }

  /** KP01: Davout, a Line Infantry and a Heavy Cavalry unit arrive at the start of French turn 4 on the right baseline. */
  static void kp01() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("KP01", old, 2); Random r = new Random(2);
      int before = g.pieces.size(); boolean seen = false;
      for (int i = 0; i < 6000 && g.phase() != Game.Phase.OVER && g.turn() <= 9; i++) {
        if ("prompt.arrivalUnit".equals(key(g)) || "prompt.arrivalLeader".equals(key(g))) {
          seen = true;
          check(g.active() == Side.BOTTOM && (g.turn() + 1) / 2 == 4, "KP01: at the start of French turn 4");
          check(g.decision().hexes.stream().allMatch(h -> h.r == 9 && h.c >= 10), "KP01: on the French right baseline");
        }
        RandomPlayer.step(g, r);
      }
      if (g.phase() == Game.Phase.OVER && !seen) continue;
      boolean davout = false; for (Piece p : g.pieces) if ("Davout".equals(p.name)) davout = true;
      if (old) check(!seen && !davout, "KP01 (old game): no reinforcements");
      else check(seen && davout && g.pieces.size() >= before + 3, "KP01: Davout and his two units arrived (" + seen + " " + davout + " " + (g.pieces.size() - before) + ")");
    }
  }

  /** BH11/BH12 mud: artillery 1 hex; BH11: heavy cavalry 2 hexes on a Cavalry Charge; MM06 snow: 2 hexes but La Grande Manoeuvre. */
  static void moveCaps() {
    for (String code : new String[] { "BH11", "BH12" }) {
      for (boolean old : new boolean[] { false, true }) {
        Game g = game(code, old, 3);
        Piece art = null; for (Piece p : g.pieces) if (!p.isLeader() && p.arm() == Arm.ARTILLERY) art = p;
        if (art == null) { check(false, code + ": an artillery unit"); continue; }
        g.effective = Card.BOMBARD;
        check(g.moveAllowance(art) == (old ? 3 : 1), code + (old ? " (old game)" : "") + ": artillery on Bombard moves " + g.moveAllowance(art));
      }
    }
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("BH11", old, 3);
      Piece hc = null; for (Piece p : g.pieces) if (!p.isLeader() && p.type.is(Trait.HEAVY_CAV)) hc = p;
      if (hc == null) continue;
      g.effective = Card.CAVALRY_CHARGE;
      check(g.moveAllowance(hc) == (old ? 3 : hc.type.move), "BH11" + (old ? " (old game)" : "") + ": heavy cavalry on a Cavalry Charge moves " + g.moveAllowance(hc));
    }
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("MM06", old, 4);
      Piece lc = null; for (Piece p : g.pieces) if (!p.isLeader() && p.arm() == Arm.CAVALRY && p.type.move >= 3) lc = p;
      if (lc == null) { check(false, "MM06: a 3-hex cavalry unit"); continue; }
      g.effective = Card.ATTACK_CENTER;
      check(g.moveAllowance(lc) == (old ? lc.type.move : 2), "MM06" + (old ? " (old game)" : "") + ": snow, cavalry moves " + g.moveAllowance(lc));
      g.effective = Card.LA_GRANDE_MANOEUVRE;
      check(g.moveAllowance(lc) == 4, "MM06: La Grande Manoeuvre still 4");
    }
  }

  static void replays() {
    for (String code : new String[] { "MD07", "KP01", "BH11", "BH12", "MM06", "M501", "GG07" }) {
      for (boolean old : new boolean[] { false, true }) {
        for (long seed = 1; seed <= 3; seed++) {
          Game g = game(code, old, seed); Random r = new Random(seed);
          for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
          Game h = Game.replay(ScenarioAnswersTest.scen(code), g.encodedHistory());
          check(h.log().equals(g.log()) && h.banners(Side.TOP) == g.banners(Side.TOP), code + (old ? " (old game)" : "") + ": replays as played (seed " + seed + ")");
        }
      }
    }
  }
}

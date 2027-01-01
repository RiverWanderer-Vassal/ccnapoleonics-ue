// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * GX01 Borodino with Mark Benson's battle notes (v3.3) as Community options, each on its own:
 * <ul>
 * <li>Duchy of Warsaw (WARSAW): the French right-most sub-section's Line Infantry and Foot Artillery ignore a flag;</li>
 * <li>Napoleon unwell (NAP_UNWELL): no Scout keep;</li>
 * <li>the Emperor's Last Reserve (LAST_RESERVE): a banner when the second Guard infantry or cavalry unit falls, once;</li>
 * <li>Leaders of Honor (IT6): the twelve cards; Barclay off the board until another Russian Leader of Honor leaves it,
 *     then placed on an empty Russian baseline hex of that sub-section;</li>
 * <li>Night Withdrawal (NIGHT_WITHDRAWAL): an outright French win without Utitza or the Gorki Heights; a night turn and a
 *     draw or a French win after it;</li>
 * <li>random two-player games with every option end and replay identically.</li>
 * </ul>
 */
public class BorodinoNotesTest {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }
  static Scenario scen() { for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals("GX01")) return s; } throw new IllegalStateException(); }
  static Game game(String... opts) {
    Game g = new Game(scen(), new Random(4));
    Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90")); o.addAll(Arrays.asList(opts));
    g.start(o);
    for (int i = 0; i < 200 && g.decision().kind != Decision.Kind.PLAY_CARD; i++) RandomPlayer.step(g, new Random(i));
    return g;
  }
  static Piece leader(Game g, String name) { for (Piece p : g.pieces) if (p.isLeader() && name.equals(p.name)) return p; return null; }
  static void clearHexes(Game g, List<Hex> hx) { for (Piece p : g.pieces) if (p.hex != null && hx.contains(p.hex)) p.hex = null; }
  static Piece spare(Game g, Side s) { for (Piece p : g.pieces) if (p.side == s && !p.isLeader() && !p.gone && p.hex != null && p.hex.r != 5 && p.hex.r != 6 && p.hex.r != 3 && p.hex.r != 4) return p; return null; }

  public static void main(String[] a) {
    { // Duchy of Warsaw
      Game g = game(Community.WARSAW), g0 = game();
      int n = 0; for (Piece p : g.pieces) if (p.ignore1) { n++; check(p.side == Side.BOTTOM && (p.type.code.equals("LN") || p.type.code.equals("FA")), "Warsaw: only French Line Infantry and Foot Artillery (" + p + ")"); }
      check(n == 4, "Warsaw: four units (" + n + ")");
      int n0 = 0; for (Piece p : g0.pieces) if (p.ignore1) n0++;
      check(n0 == 0, "without the option: none");
    }
    { // Napoleon unwell
      check(!game(Community.UNWELL).scoutKeeps(Side.BOTTOM), "Napoleon unwell: no Scout keep");
      check(game().scoutKeeps(Side.BOTTOM), "without it: the Scout keep");
    }
    { // the Emperor's Last Reserve
      Game g = game(Community.LAST_RESERVE); List<Piece> guard = new ArrayList<>();
      for (Piece p : g.pieces) if (p.side == Side.BOTTOM && p.type != null && p.type.is(Trait.GUARD) && p.arm() != Arm.ARTILLERY) guard.add(p);
      check(guard.size() == 3, "three Guard infantry and cavalry units (" + guard.size() + ")");
      int b = g.banners(Side.TOP);
      g.eliminate(guard.get(0), Side.TOP, "eliminated"); check(g.banners(Side.TOP) == b + 1, "first Guard unit: its banner only");
      g.eliminate(guard.get(1), Side.TOP, "eliminated"); check(g.banners(Side.TOP) == b + 3, "second: its banner and the Last Reserve (" + (g.banners(Side.TOP) - b) + ")");
      g.eliminate(guard.get(2), Side.TOP, "eliminated"); check(g.banners(Side.TOP) == b + 4, "third: its banner only");
      Piece art = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && p.type != null && p.type.code.equals("GFA")) art = p;
      Game g2 = game(Community.LAST_RESERVE); int c = g2.banners(Side.TOP); int k = 0;
      for (Piece p : g2.pieces) if (p.side == Side.BOTTOM && p.type != null && p.type.is(Trait.GUARD) && p.arm() == Arm.ARTILLERY) { g2.eliminate(p, Side.TOP, "eliminated"); k++; }
      if (k >= 1) { Piece og = null; for (Piece p : g2.pieces) if (Community.oldGuard(p)) og = p; g2.eliminate(og, Side.TOP, "eliminated"); check(g2.banners(Side.TOP) == c + k + 1, "Guard artillery does not count"); }
    }
    { // Leaders of Honor and Barclay
      Game g = game("IT6");
      check(g.it != null && g.it.honors.size() == 12, "twelve Leaders of Honor (" + (g.it == null ? 0 : g.it.honors.size()) + ")");
      Piece barclay = leader(g, "Barclay");
      check(barclay != null && barclay.hex == null && !barclay.gone && "honor".equals(barclay.reserve), "Barclay waits off the board");
      check(leader(g, "Dokhturov") != null && leader(g, "Kapsevich") == null, "Dokhturov in Kapsevich's place");
      check(Inspired.honor(g, barclay) == null, "Barclay's card is not in play while he is off the board");
      { // the free Infantry Forward Leader flip (Bagration, Barclay, Tuchkov)
        Game f = game("IT6"); f.active = Side.TOP; Piece tu = leader(f, "Tuchkov"); Inspired.Honor h = f.it.honors.get(tu.id);
        check(h.flipIfl && !leader(f, "Raevski").equals(tu) && !f.it.honors.get(leader(f, "Raevski").id).flipIfl, "the flip: Tuchkov has it, Raevski not");
        Piece u = f.unitAt(tu.hex);
        if (u == null) { for (Piece p : f.pieces) if (p.side == Side.TOP && !p.isLeader() && p.hex != null && p.arm() == Arm.INFANTRY && f.leaderAt(p.hex) == null) { u = p; break; } tu.hex = u.hex; }
        u.ordered = true;
        String opt = null; for (String o : Inspired.options(f, Side.TOP, Tactics.Window.AFTER_ORDERS)) if (o.startsWith("LOH:FLIP:")) opt = o;
        check(opt != null, "the flip is offered for his ordered infantry");
        if (opt != null) {
          Inspired.accept(f, opt);
          check(h.fatigued && h.flipUsed && u.tac == Tactician.INFANTRY_FORWARD_LEADER, "the flip: Fatigued, used, Infantry Forward Leader on the unit");
          h.fatigued = false; h.sigUsed = false; u.tac = null; f.tacUsedOn.clear();
          boolean again = false; for (String o : Inspired.options(f, Side.TOP, Tactics.Window.AFTER_ORDERS)) if (o.startsWith("LOH:FLIP:")) again = true;
          check(!again, "the flip: once in the battle");
        }
      }
      Piece bag = leader(g, "Bagration"); Hex was = bag.hex;
      g.procs.clear(); g.eliminate(bag, Side.BOTTOM, "casualty"); g.pump();
      Decision d = g.decision();
      check(d.kind == Decision.Kind.SELECT_HEX && d.side == Side.TOP && !d.hexes.isEmpty(), "Barclay: the Russians choose his hex (" + d.kind + ")");
      boolean ok = true; for (Hex h : d.hexes) if (h.r != 1 || g.occupied(h)) ok = false;
      check(ok, "Barclay: empty Russian baseline hexes only");
      boolean sameSub = true;
      for (Hex h : d.hexes) { boolean any = false; for (Board.Flank f : g.board.flanks(was, Side.TOP)) if (g.board.flanks(h, Side.TOP).contains(f)) for (Integer i : g.board.halves(was, Side.TOP, f)) if (g.board.halves(h, Side.TOP, f).contains(i)) any = true; if (!any) sameSub = false; }
      check(sameSub, "Barclay: in the sub-section Bagration left (" + was + ": " + d.hexes + ")");
      if (!d.hexes.isEmpty()) {
        Hex h = d.hexes.get(0);
        g.apply(new Action(Action.Type.SELECT_HEX, h.toString().replace(" ", "")));
        check(h.equals(barclay.hex) && barclay.reserve == null && Inspired.honor(g, barclay) != null, "Barclay placed and in play (" + barclay.hex + ")");
      }
    }
    { // Night Withdrawal
      Scenario s = scen();
      List<Hex> utitza = Arrays.asList(Board.parse("25,5"), Board.parse("25,6"));
      List<Hex> gorki = new ArrayList<>(); for (String x : "3,3 4,3 7,3 6,4 9,4".split(" ")) gorki.add(Board.parse(x));
      // (a) nothing held: the French win at once
      Game g = game(Community.NIGHT); clearHexes(g, utitza); clearHexes(g, gorki); g.objHeld.clear(); g.objStart.clear();
      g.banners.put(Side.BOTTOM, 23); g.banners.put(Side.TOP, 20); g.active = Side.BOTTOM; g.checkVictory();
      check(g.phase() == Game.Phase.OVER && g.winner() == Side.BOTTOM, "nothing held: the French win");
      // (b) the Gorki Heights held, 18 banners: night falls on the French turn; after it, a draw
      g = game(Community.NIGHT); clearHexes(g, utitza); clearHexes(g, gorki); g.objHeld.clear(); g.objStart.clear();
      Piece r1 = spare(g, Side.TOP); r1.hex = gorki.get(0); Piece r2 = spare(g, Side.TOP); r2.hex = gorki.get(1);
      g.banners.put(Side.BOTTOM, 23); g.banners.put(Side.TOP, 18); g.active = Side.BOTTOM; int t = g.turn;
      g.checkVictory();
      check(g.phase() != Game.Phase.OVER && g.marks.get("NIGHT") == t, "Gorki held with 18: night falls (" + g.marks + ")");
      g.banners.put(Side.BOTTOM, 24); g.checkVictory();
      check(g.phase() != Game.Phase.OVER, "nobody wins during the night");
      g.banners.put(Side.BOTTOM, 23); g.nextTurn();
      check(g.phase() == Game.Phase.OVER && g.winner() == null && "draw".equals(g.endReason()), "after the night: 18 + 5 = 23 against 23, a draw (" + g.winner() + ")");
      check(g.banners(Side.TOP) == 23 && g.banners(Side.BOTTOM) == 23, "a draw is 23:23 (" + g.banners(Side.TOP) + ":" + g.banners(Side.BOTTOM) + ")");
      // (c) 17 banners with Gorki only: below the threshold, the French win
      g = game(Community.NIGHT); clearHexes(g, utitza); clearHexes(g, gorki); g.objHeld.clear(); g.objStart.clear();
      r1 = spare(g, Side.TOP); r1.hex = gorki.get(0);
      g.banners.put(Side.BOTTOM, 23); g.banners.put(Side.TOP, 17); g.active = Side.BOTTOM; g.checkVictory();
      check(g.phase() == Game.Phase.OVER && g.winner() == Side.BOTTOM, "below the threshold: the French win");
      // (d) on the Russian turn: the next French turn is the Night turn; Utitza only, at most 22 + 2 = 24 against 26: the French win
      g = game(Community.NIGHT); clearHexes(g, utitza); clearHexes(g, gorki); g.objHeld.clear(); g.objStart.clear();
      r1 = spare(g, Side.TOP); r1.hex = utitza.get(0); r2 = spare(g, Side.TOP); r2.hex = utitza.get(1);
      g.banners.put(Side.BOTTOM, 26); g.banners.put(Side.TOP, 21); g.active = Side.TOP; t = g.turn;
      g.checkVictory();
      check(Integer.valueOf(t + 1).equals(g.marks.get("NIGHT")), "on the Russian turn: the next French turn is the night (" + g.marks + ")");
      g.nextTurn();   // the Russian turn ends: no assessment yet
      check(g.phase() != Game.Phase.OVER, "the Russian turn ends: the night goes on");
      g.procs.clear(); g.active = Side.BOTTOM; g.turn = t + 1; g.phase = Game.Phase.END;
      g.nextTurn();
      check(g.phase() == Game.Phase.OVER && g.winner() == Side.BOTTOM, "at most 24 against 26: the French win (" + g.winner() + ")");
      check(g.banners(Side.BOTTOM) == 23 && g.banners(Side.TOP) <= 22, "a French win is 23 against at most 22 (" + g.banners(Side.BOTTOM) + ":" + g.banners(Side.TOP) + ")");
      // without the option: the French simply win at 23
      g = game(); g.banners.put(Side.BOTTOM, 23); g.checkVictory();
      check(g.phase() == Game.Phase.OVER && g.winner() == Side.BOTTOM, "without the option: the French win at 23");
    }
    { // Suvorov: a Paper Strength marker instead of a 5th block
      Game g = game("SUVOROV");
      Piece ln = null; for (Piece p : g.pieces) if (p.nation == Nation.RUSSIAN && p.type != null && p.type.code.equals("LN") && !p.paperMarker && p.blocks == p.full()) { ln = p; break; }
      check(ln != null && NationalRules.suvorovMarker(g, ln, "INFANTRY") && !NationalRules.suvorovMarker(g, ln, "LIGHT"), "Suvorov: a full Line unit may take the marker for an Infantry result");
      Hex th = null; for (Hex n : g.board.neighbours(ln.hex)) { th = n; break; }
      int m0 = Combat.dice(g, ln, ln.hex, th, true, true, null);
      ln.paperMarker = true;
      check(Combat.dice(g, ln, ln.hex, th, true, true, null) == m0 + 1, "Suvorov: the marker adds a melee die to Line Infantry");
      check(!NationalRules.suvorovMarker(g, ln, "INFANTRY"), "Suvorov: one marker a unit");
      int ms = 0; for (String l : g.log()) if (l.contains("Paper Strength marker")) ms++;
      int mr = 0; for (String l : g.log()) if (l.contains("pre-battle Mother Russia roll:")) mr++;
      check(mr > 0, "Suvorov: the Mother Russia roll still happens (" + ms + " markers)");
    }
    { // Paper Strength upgrades instead of Mother Russia
      Game g = game(Community.PAPER);
      boolean roll = false, start = false; for (String l : g.log()) { if (l.contains("pre-battle Mother Russia roll:")) roll = true; if (l.contains("instead of the Mother Russia roll")) start = true; }
      check(start && !roll, "Paper Strength upgrades: no Mother Russia roll");
      int up = 0; for (String l : g.log()) if (l.contains("Mother Russia") && l.contains("block") || l.contains("Paper Strength marker")) up++;
      Game g0 = new Game(scen(), new Random(4));
      int before = 0, after = 0; for (Piece p : g0.pieces) if (p.nation == Nation.RUSSIAN && p.type != null) before += p.blocks;
      for (Piece p : g.pieces) if (p.nation == Nation.RUSSIAN && p.type != null && p.hex != null) after += p.blocks;
      check(after - before >= 1 && after - before <= 9, "Paper Strength upgrades: up to nine blocks (" + (after - before) + ")");
      Game gs = game(Community.PAPER, "SUVOROV"); int marks = 0; for (Piece p : gs.pieces) if (p.paperMarker) marks++;
      check(marks >= 1 && marks <= 8, "with Suvorov: markers on full-strength Line and Light units (" + marks + ")");
    }
    { // random games
      int over = 0, rep = 0;
      for (int sd = 1; sd <= 6; sd++) {
        Scenario sc = scen(); Game g = new Game(sc, new Random(sd));
        g.start(new HashSet<>(Arrays.asList("DECK:GMT90", "IT6", Community.WARSAW, Community.UNWELL, Community.LAST_RESERVE, Community.NIGHT, Community.GRUMBLERS, "SQUARE_ADJ")));
        Random r = new Random(sd * 13);
        for (int i = 0; i < 60000 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
        if (g.phase() == Game.Phase.OVER) over++;
        if (!Game.replay(sc, g.encodedHistory()).log().equals(g.log())) rep++;
      }
      check(rep == 0, "replays identical (" + rep + " differ)");
      System.out.println("random games over: " + over + "/6");
    }
    System.out.println("Borodino battle notes: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

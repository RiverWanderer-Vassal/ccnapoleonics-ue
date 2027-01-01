// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * The Grumblers (Community option GRUMBLERS, Mark Benson's mini-expansion), set up directly in EPIC20 Ligny:
 * <ul>
 * <li>offered only where the French field Old Guard;</li>
 * <li>La Garde Recule!: an Old Guard unit eliminated gives the enemy 2 banners in all; one retreating after melee gives 1,
 *     once only; after ranged fire, none; without the option, nothing more;</li>
 * <li>Vive l'Empereur!: offered after Movement when an Old Guard unit is adjacent to an enemy unit and another
 *     understrength French infantry unit is within 2 hexes; it rallies that unit a block (not the Old Guard), once in the
 *     battle; lost when Napoleon is eliminated;</li>
 * <li>random games with the option end and replay identically.</li>
 * </ul>
 */
public class GrumblersTest {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }
  static Scenario scen(String code) { for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(code)) return s; } throw new IllegalStateException(code); }

  static Game game(boolean on) {
    Game g = new Game(scen("EPIC20"), new Random(3));
    Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90")); if (on) o.add(Community.GRUMBLERS);
    g.start(o);
    for (int i = 0; i < 80 && g.decision().kind != Decision.Kind.PLAY_CARD; i++) RandomPlayer.step(g, new Random(i));
    return g;
  }
  static Piece og(Game g) { for (Piece p : g.pieces) if (Community.oldGuard(p) && !p.gone) return p; return null; }
  static Piece unit(Game g, Side s, Arm arm, Piece not) {
    for (Piece p : g.pieces) if (p != not && p.side == s && !p.isLeader() && !p.gone && p.hex != null && p.arm() == arm && !Community.oldGuard(p) && p.nation != null) return p;
    return null;
  }
  /** Clear a patch of the board and put the Old Guard at its centre. */
  static Hex clear(Game g, Piece guard) {
    Hex at = Board.parse("10,6");
    for (Piece p : g.pieces) if (p.hex != null && Board.distance(p.hex, at) <= 3) p.hex = null;
    guard.hex = at; return at;
  }

  public static void main(String[] a) {
    check(Community.applies(scen("EPIC20"), Community.GRUMBLERS), "offered in EPIC20 (French Old Guard)");
    check(!Community.applies(scen("EPIC02"), Community.GRUMBLERS), "not offered in EPIC02 Vimeiro (no Old Guard)");
    { // eliminated: 2 banners in all
      Game g = game(true); Piece p = og(g); int b = g.banners(Side.TOP);
      g.eliminate(p, Side.TOP, "eliminated");
      check(g.banners(Side.TOP) == b + 2, "Old Guard eliminated: 2 banners (" + (g.banners(Side.TOP) - b) + ")");
      Game g2 = game(false); Piece p2 = og(g2); int b2 = g2.banners(Side.TOP);
      g2.eliminate(p2, Side.TOP, "eliminated");
      check(g2.banners(Side.TOP) == b2 + 1, "without the option: 1 banner");
    }
    { // retreat after melee: 1 banner, once; after ranged fire: none
      Game g = game(true); Piece p = og(g); Hex at = clear(g, p); int b = g.banners(Side.TOP);
      Combat.RetreatProc rp = new Combat.RetreatProc(p.id, 1, false, false, Side.TOP, false); rp.melee = true; rp.left = 1;
      rp.step(g, p, Board.parse("10,7"));
      check(g.banners(Side.TOP) == b + 1, "melee retreat: 1 banner");
      check(!Community.gardeToken(g, p), "the token is gone");
      Combat.RetreatProc rp2 = new Combat.RetreatProc(p.id, 1, false, false, Side.TOP, false); rp2.melee = true; rp2.left = 1;
      rp2.step(g, p, at);
      check(g.banners(Side.TOP) == b + 1, "a second retreat: no further banner");
      g.eliminate(p, Side.TOP, "eliminated");
      check(g.banners(Side.TOP) == b + 2, "then eliminated: only the normal banner");
      Game g2 = game(true); Piece q = og(g2); clear(g2, q); int c = g2.banners(Side.TOP);
      Combat.RetreatProc r3 = new Combat.RetreatProc(q.id, 1, false, false, Side.TOP, false); r3.melee = false; r3.left = 1;
      r3.step(g2, q, Board.parse("10,7"));
      check(g2.banners(Side.TOP) == c, "ranged retreat: no banner");
    }
    { // Vive l'Empereur!
      Game g = game(true); g.active = Side.BOTTOM; Piece p = og(g); Hex at = clear(g, p);
      Piece e = unit(g, Side.TOP, Arm.INFANTRY, null); e.hex = Board.parse("11,6");   // the enemy in contact
      Piece ln = unit(g, Side.BOTTOM, Arm.INFANTRY, p); ln.hex = Board.parse("8,6"); ln.blocks = 2;   // 2 hexes away, understrength
      p.blocks = 2;   // the Old Guard itself does not rally
      check(Community.viveUnits(g, Side.BOTTOM).contains(ln) && !Community.viveUnits(g, Side.BOTTOM).contains(p), "Vive: the unit within 2 hexes, not the Old Guard");
      ln.hex = Board.parse("7,6");
      check(Community.viveUnits(g, Side.BOTTOM).isEmpty(), "Vive: not a unit 3 hexes away");
      ln.hex = Board.parse("8,6");
      g.procs.clear(); g.beginCombat();
      Decision d = g.decision();
      check(d.kind == Decision.Kind.RESPOND && d.options.contains("VIVE"), "Vive offered after Movement (" + d.kind + " " + d.options + ")");
      g.apply(new Action(Action.Type.RESPOND, "VIVE"));
      check(ln.blocks == 3 && p.blocks == 2, "Vive rallies the line unit a block (" + ln.blocks + "), not the Old Guard (" + p.blocks + ")");
      check(!g.decision().options.contains("VIVE"), "then on with the Combat phase");
      ln.blocks = 2; g.procs.clear(); g.marks.remove("VIVEASK:BOTTOM"); g.beginCombat();
      check(!g.decision().options.contains("VIVE"), "Vive: once in the battle");
      Game g2 = game(true); g2.active = Side.BOTTOM; Piece p2 = og(g2); clear(g2, p2);
      Piece e2 = unit(g2, Side.TOP, Arm.INFANTRY, null); e2.hex = Board.parse("11,6");
      Piece ln2 = unit(g2, Side.BOTTOM, Arm.INFANTRY, p2); ln2.hex = Board.parse("9,6"); ln2.blocks = 2;
      Piece nap = null; for (Piece x : g2.pieces) if (x.isLeader() && x.side == Side.BOTTOM && !x.gone) { nap = x; break; }
      nap.name = "Napoleon";
      g2.eliminate(nap, Side.TOP, "casualty");
      g2.procs.clear(); g2.beginCombat();
      check(!g2.decision().options.contains("VIVE") && !Community.viveUnits(g2, Side.BOTTOM).isEmpty(), "Vive: lost with Napoleon");
    }
    { // random games end and replay
      int over = 0, rep = 0, garde = 0, vive = 0;
      for (String code : new String[] { "EPIC20", "GX01", "M514" }) for (int s = 1; s <= 4; s++) {
        Scenario sc = scen(code); Game g = new Game(sc, new Random(s));
        g.start(new HashSet<>(Arrays.asList("DECK:GMT90", Community.GRUMBLERS))); Random r = new Random(s * 7);
        for (int i = 0; i < 40000 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
        if (g.phase() == Game.Phase.OVER) over++;
        for (String l : g.log()) { if (l.startsWith("La Garde Recule!")) garde++; if (l.contains("play Vive")) vive++; }
        if (!Game.replay(sc, g.encodedHistory()).log().equals(g.log())) rep++;
      }
      check(rep == 0, "replays identical (" + rep + " differ)");
      System.out.println("random games over: " + over + "/12; La Garde Recule! " + garde + ", Vive l'Empereur! played " + vive);
    }
    System.out.println("The Grumblers: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }
}

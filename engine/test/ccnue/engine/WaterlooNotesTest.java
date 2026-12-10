package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * GX02 Waterloo with options from Mark Benson's Grand Battle Waterloo Battle Notes, each on its own:
 * <ul>
 * <li>Allied line infantry retreat 2 (ALLIED_RETREAT2): the Allied Line Infantry retreat 2 hexes a flag;</li>
 * <li>impetuous British cavalry (WL_IMPETUOUS): British cavalry only, not Allied; the extra hex towards the nearest enemy;</li>
 * <li>La Garde Recule! (Waterloo, WL_GARDE): 1 banner, once, for the first melee retreat or the last Old Guard lost; The
 *     Grumblers' version then does not apply;</li>
 * <li>random games with every option end and replay identically.</li>
 * </ul>
 */
public class WaterlooNotesTest {
  static int bad;
  static void check(boolean ok, String what) { if (!ok) { bad++; System.out.println("FAIL: " + what); } }
  static Scenario scen() { for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals("GX02")) return s; } throw new IllegalStateException(); }
  static Game game(String... opts) {
    Game g = new Game(scen(), new Random(6));
    Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90")); o.addAll(Arrays.asList(opts));
    g.start(o);
    for (int i = 0; i < 200 && g.decision().kind != Decision.Kind.PLAY_CARD; i++) RandomPlayer.step(g, new Random(i));
    return g;
  }
  static List<Piece> og(Game g) { List<Piece> l = new ArrayList<>(); for (Piece p : g.pieces) if (Community.oldGuard(p) && !p.gone) l.add(p); return l; }

  public static void main(String[] a) {
    { // Allied retreat 2
      Game g = game(Community.ALLIED_RETREAT2), g0 = game();
      int n = 0, wrong = 0; for (Piece p : g.pieces) if (p.retreat2) { n++; if (p.nation != Nation.PORTUGUESE || !p.type.code.equals("LN")) wrong++; }
      check(n == 7 && wrong == 0, "Allied retreat 2: the seven Allied Line Infantry units (" + n + ", " + wrong + " wrong)");
      int n0 = 0; for (Piece p : g0.pieces) if (p.retreat2) n0++;
      check(n0 == 0, "without the option: none");
    }
    { // impetuous British cavalry
      Game g = game(Community.IMPETUOUS);
      Piece br = null, al = null; for (Piece p : g.pieces) if (p.arm() == Arm.CAVALRY && p.side == Side.TOP) { if (p.nation == Nation.BRITISH && br == null) br = p; if (p.nation == Nation.PORTUGUESE && al == null) al = p; }
      check(Combat.impetuousCav(g, br), "British cavalry are impetuous");
      check(!Combat.impetuousCav(g, al), "Allied cavalry are not");
      check(!Combat.impetuousCav(game(), br), "without the option: not impetuous");
      Piece e = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader() && p.hex != null) { e = p; break; }
      for (Piece p : g.pieces) if (p != e && p.side == Side.BOTTOM && !p.isLeader()) p.hex = null;
      Hex near = null, far = null; for (Hex n : g.board.neighbours(e.hex)) { near = n; break; }
      for (Hex h : g.board.allHexes()) if (Board.distance(h, e.hex) == 4) { far = h; break; }
      List<Hex> pick = Community.towardsEnemy(g, br, Arrays.asList(far, near));
      check(pick.size() == 1 && pick.get(0).equals(near), "the extra hex towards the nearest enemy (" + pick + ")");
    }
    { // Guard Lancers' support: the French Guard Heavy Cavalry re-roll up to 2 flags on attack, First Strike or Charge if Charged, once; never on Battle Back
      Game g = game(Community.GUARD_LANCERS);
      Piece fr = null, br = null; for (Piece p : g.pieces) if (p.type != null && "GHC".equals(p.type.code)) { if (p.nation == Nation.FRENCH) fr = p; else br = p; }
      Piece inf = null; for (Piece p : g.pieces) if (p.type != null && p.nation == Nation.BRITISH && "LN".equals(p.type.code)) inf = p;
      Piece cuir = new Piece(0, Side.TOP, Nation.FRENCH, Types.type(Nation.FRENCH, "CU"), null, fr.hex);
      check(fr != null && Community.guardLancersCarrier(g, fr) && Community.guardLancersReady(g, fr), "the French Guard Heavy Cavalry carry the Guard Lancers' support");
      check(br == null || !Community.guardLancersCarrier(g, br), "the British Guard Heavy Cavalry do not");
      check(!Community.guardLancersCarrier(game(), fr), "without the option: no support");
      List<Face> f = Arrays.asList(Face.FLAG, Face.FLAG, Face.FLAG, Face.INFANTRY);
      check(Community.guardLancersReroll(g, fr, cuir, f) == f && Community.guardLancersReady(g, fr), "against Cuirassiers: no re-roll, and not spent");
      List<Face> nf = Community.guardLancersReroll(g, fr, inf, f);
      check(nf != f && nf.get(2) == Face.FLAG && nf.get(3) == Face.INFANTRY, "2 flags re-rolled at most, the rest stand (" + nf + ")");
      check(Community.guardLancersSplit(f, nf)[1].size() == 2, "2 dice shown as re-rolled");
      check(Community.guardLancersReroll(g, fr, inf, f) == f && !Community.guardLancersReady(g, fr) && Community.guardLancersCarrier(g, fr), "once a battle (the marker stays, spent)");
      Game g2 = game(Community.GUARD_LANCERS); Piece fr2 = null; for (Piece p : g2.pieces) if (p.type != null && "GHC".equals(p.type.code) && p.nation == Nation.FRENCH) fr2 = p;
      List<Face> none = Arrays.asList(Face.INFANTRY, Face.SABRE);
      check(Community.guardLancersReroll(g2, fr2, inf, none) == none && !Community.guardLancersReady(g2, fr2), "first contact without a flag spends it");
      // in play: random games with the option, the French Guard Heavy Cavalry re-roll at most once, and never on a Battle Back
      int used = 0, bb = 0;
      for (long s = 1; s <= 12; s++) {
        Game x = new Game(scen(), new Random(s)); x.start(new HashSet<>(Arrays.asList("DECK:GMT90", Community.GUARD_LANCERS)));
        Random r = new Random(s); for (int i = 0; i < 20000 && x.phase() != Game.Phase.OVER; i++) RandomPlayer.step(x, r);
        int n = 0; List<String> lg = x.log();
        for (int i = 0; i < lg.size(); i++) {
          String l = lg.get(i);
          if (l.contains("supported by the Guard Lancers") || l.contains("the Guard Lancers' support is spent")) { n++; if (i + 1 < lg.size() && lg.get(i + 1).contains("battles back")) bb++; }
        }
        check(n <= 1, "seed " + s + ": the support used " + n + " times");
        used += n;
        check(Game.replay(scen(), x.encodedHistory()).log().equals(x.log()), "seed " + s + ": replays");
      }
      check(bb == 0, "the support never fires on a Battle Back (" + bb + ")");
      System.out.println("Guard Lancers' support used in " + used + " of 12 random games");
    }
    { // La Garde Recule! (Waterloo)
      Game g = game(Community.GARDE_WL, Community.GRUMBLERS); List<Piece> guard = og(g);
      check(guard.size() >= 2, "Old Guard on the board (" + guard.size() + ")");
      check(!Community.gardeToken(g, guard.get(0)), "no Grumblers token with the Waterloo version");
      int b = g.banners(Side.TOP);
      Combat.RetreatProc rp = new Combat.RetreatProc(guard.get(0).id, 1, false, false, Side.TOP, false); rp.melee = true; rp.left = 1;
      Hex to = null; for (Hex n : g.board.neighbours(guard.get(0).hex)) if (!g.occupied(n)) { to = n; break; }
      rp.step(g, guard.get(0), to);
      check(g.banners(Side.TOP) == b + 1, "first melee retreat: 1 banner (" + (g.banners(Side.TOP) - b) + ")");
      for (Piece p : guard) g.eliminate(p, Side.TOP, "eliminated");
      check(g.banners(Side.TOP) == b + 1 + guard.size(), "then the last lost: no further extra banner (1 at most)");
      Game g2 = game(Community.GARDE_WL); List<Piece> gd = og(g2); int c = g2.banners(Side.TOP);
      for (int i = 0; i < gd.size() - 1; i++) g2.eliminate(gd.get(i), Side.TOP, "eliminated");
      check(g2.banners(Side.TOP) == c + gd.size() - 1, "not before the last");
      g2.eliminate(gd.get(gd.size() - 1), Side.TOP, "eliminated");
      check(g2.banners(Side.TOP) == c + gd.size() + 1, "the last Old Guard lost: 1 more");
    }
    { // random games
      int over = 0, rep = 0;
      for (int sd = 1; sd <= 4; sd++) {
        Scenario sc = scen(); Game g = new Game(sc, new Random(sd));
        g.start(new HashSet<>(Arrays.asList("DECK:GMT90", Community.IMPETUOUS, Community.ALLIED_RETREAT2, Community.GARDE_WL)));
        Random r = new Random(sd * 17);
        for (int i = 0; i < 60000 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
        if (g.phase() == Game.Phase.OVER) over++;
        if (!Game.replay(sc, g.encodedHistory()).log().equals(g.log())) rep++;
      }
      check(rep == 0, "replays identical (" + rep + " differ)");
      System.out.println("random games over: " + over + "/4");
    }
    System.out.println("Waterloo battle notes: problems " + bad);
    if (bad > 0) System.exit(1);
  }
}

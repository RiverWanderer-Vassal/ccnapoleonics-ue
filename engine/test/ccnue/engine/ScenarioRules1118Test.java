// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Scenario rules of option SCEN_1118 (docs/scenario-rules-status.md, the sixth pass); games begun before it keep what
 * they had. TC01 Raszyn: the reinforcements of turns 3 and 5, each commander leading his own contingent, the Poles and
 * Saxons leaving by their baseline, the fixed opening cards, the banners of each side and the Hungarian option. MB04 La
 * Souffel: the Kolbenbach, the banner for four units across the Souffel, the three reinforcement groups and Prince
 * Adam's flanking manoeuvre. PM01 Sagunto: the gunboats and the two missing Spanish guns.
 * Run: java -cp &lt;classes&gt; ccnue.engine.ScenarioRules1118Test (ALL OK).
 */
public class ScenarioRules1118Test {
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
  static int logs(Game g, String k) { int n = 0; for (ccue.engine.Msg m : g.logMsgs()) if (k.equals(m.key)) n++; return n; }
  static Piece at(Game g, String hex) { return g.unitAt(Board.parse(hex)); }
  static Piece leader(Game g, String name) { for (Piece p : g.pieces) if (p.isLeader() && name.equals(p.name)) return p; return null; }
  static int waiting(Game g, Side s) { int n = 0; for (Piece p : g.pieces) if (p.side == s && !p.gone && p.hex == null && p.reserve != null && p.reserve.startsWith("entry:")) n++; return n; }
  /** Random play until it is side s's turn n (its own count) and it is to play a card. */
  static boolean toTurn(Game g, Side s, int n, Random r) {
    for (int i = 0; i < 6000 && g.phase() != Game.Phase.OVER; i++) {
      Decision d = g.decision();
      if (d != null && d.kind == Decision.Kind.PLAY_CARD && g.active() == s && (g.turn + 1) / 2 == n) return true;
      RandomPlayer.step(g, r);
    }
    return false;
  }

  public static void main(String[] a) {
    tc01(); tc01Entry(); tc01Withdraw(); mb04(); mb04Entry(); pm01(); random(); replays();
    System.out.println(fail == 0 ? "ScenarioRules1118Test ALL OK (" + pass + ")" : "ScenarioRules1118Test FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }

  /** TC01: each side's banners, the opening cards, the Hungarian option and the contingents' commanders. */
  static void tc01() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("TC01", old, 1);
      String o = old ? " (old game)" : "";
      check(g.bannersNeeded(Side.TOP) == (old ? 6 : 9) && g.bannersNeeded(Side.BOTTOM) == (old ? 6 : 7), "TC01" + o + ": banners " + g.bannersNeeded(Side.TOP) + "/" + g.bannersNeeded(Side.BOTTOM));
      check(waiting(g, Side.TOP) == (old ? 0 : 10), "TC01" + o + ": reinforcements waiting " + waiting(g, Side.TOP));
      List<Card> b = g.hands.get(Side.BOTTOM), t = g.hands.get(Side.TOP);
      if (!old) check(g.tacHands.get(Side.BOTTOM).contains(Tactician.FIRST_STRIKE) && b.contains(Card.COUNTER_ATTACK) && t.contains(Card.BOMBARD) && b.size() == 6 && t.size() == 5, "TC01: the opening cards " + b + " " + t + " (GMT deck: First Strike the Tactician card " + g.tacHands.get(Side.BOTTOM) + ")");
      else check(logs(g, "log.openingCard") == 0, "TC01 (old game): no fixed opening cards");
      if (!old) {   // the base deck: the Command card
        Game bd = new Game(ScenarioAnswersTest.scen("TC01"), new Random(1)); bd.start(new HashSet<>());
        List<Card> bb = bd.hands.get(Side.BOTTOM);
        check(bb.contains(Card.FIRST_STRIKE) && bb.contains(Card.COUNTER_ATTACK) && bd.hands.get(Side.TOP).contains(Card.BOMBARD) && bb.size() == 6, "TC01 (base deck): the opening cards " + bb);
      }
      Piece sx = at(g, "6,8"), pl = at(g, "5,7"), polentz = leader(g, "Polentz"), pon = leader(g, "Poniatowski");
      check("Polentz".equals(sx.tag) && "Polentz".equals(at(g, "6,9").tag) && "Polentz".equals(at(g, "7,9").tag) && pl.tag == null, "TC01" + o + ": the Saxon units tagged");
      check(SpecialRules.commands(g, polentz, sx) && SpecialRules.commands(g, pon, pl), "TC01" + o + ": a commander leads his own contingent");
      check(SpecialRules.commands(g, polentz, pl) == old && SpecialRules.commands(g, pon, sx) == old, "TC01" + o + ": ... and not the other (old games: all)");
      // the flag a Leader with the unit lets it ignore: Polentz on a Polish unit gives none
      Hex was = polentz.hex; polentz.hex = pl.hex;
      Piece k = leader(g, "Kamieniecki"); k.hex = Board.parse("1,1");
      int m = new Combat.RetreatProc(pl.id, 1, false, false, Side.TOP, false).maxIgnore(g, pl);
      polentz.hex = was;
      Piece kam = k; kam.hex = pl.hex;
      int m2 = new Combat.RetreatProc(pl.id, 1, false, false, Side.TOP, false).maxIgnore(g, pl);
      check(old ? m == m2 : m2 == m + 1, "TC01" + o + ": Polentz gives a Polish unit no flag to ignore (" + m + ", Kamieniecki " + m2 + ")");
      Game h = game("TC01", old, 1, "TC01_HUNGARIAN");
      check(at(h, "9,1").hungarian == !old && at(h, "12,1").hungarian == !old && at(h, "9,1").blocks == at(h, "9,1").full(), "TC01" + o + ": the Hungarian option");
      check(!at(g, "9,1").hungarian, "TC01" + o + ": no Hungarians without the option");
    }
  }

  /** TC01: the reinforcements of the 3rd and 5th Austrian turns enter as orders of the card. */
  static void tc01Entry() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("TC01", old, 2); Random r = new Random(2);
      String o = old ? " (old game)" : "";
      check(toTurn(g, Side.TOP, 2, r), "TC01" + o + ": to Austrian turn 2");
      clearBaseline(g);
      g.hands.get(Side.TOP).add(Card.PROBE_CENTER);
      g.apply(new Action(Action.Type.PLAY_CARD, Card.PROBE_CENTER.name()));
      check(!key(g).equals("prompt.entry"), "TC01" + o + ": no entry at turn 2 (" + key(g) + ")");
      if (old) continue;
      check(toTurn(g, Side.TOP, 3, r), "TC01: to Austrian turn 3");
      if (g.phase() == Game.Phase.OVER) continue;
      clearBaseline(g);
      g.hands.get(Side.TOP).add(Card.ATTACK_CENTER);
      g.apply(new Action(Action.Type.PLAY_CARD, Card.ATTACK_CENTER.name()));
      check(key(g).equals("prompt.entry"), "TC01: the entry is offered at turn 3 (" + key(g) + ")");
      Decision d = g.decision();
      Piece lc = null; for (String x : d.options) if (x.startsWith("ENTER:")) { Piece p = g.piece(Integer.parseInt(x.substring(6))); if (!p.isLeader() && p.type.code.equals("LC")) lc = p; }
      boolean mondet = false; for (String x : d.options) if (x.startsWith("ENTER:") && "Mondet".equals(g.piece(Integer.parseInt(x.substring(6))).name)) mondet = true;
      check(lc != null && !mondet, "TC01: the turn 3 group only");
      g.apply(new Action(Action.Type.RESPOND, "ENTER:" + lc.id));
      check(g.decision().kind == Decision.Kind.SELECT_HEX, "TC01: then its entry hex");
      Hex h = null; for (Hex x : g.decision().hexes) if (g.board.flanks(x, Side.TOP).contains(Flank.CENTER) && x.r == 1) h = x;
      boolean onBase = true; for (Hex x : g.decision().hexes) if (x.r != 1 || !g.board.flanks(x, Side.TOP).contains(Flank.CENTER)) onBase = false;
      check(h != null && onBase, "TC01: entry hexes on the Austrian baseline, in the section the card orders");
      int base = g.baseAllowance(lc);
      g.apply(new Action(Action.Type.SELECT_HEX, h.toString()));
      check(h.equals(lc.hex) && lc.ordered && lc.reserve == null && SpecialRules.entryUsed(g, lc) == 1 && g.moveAllowance(lc) == base - 1, "TC01: the unit enters ordered, its entry hex its first (" + g.moveAllowance(lc) + " of " + base + ")");
      check(logs(g, "log.enters") == 1, "TC01: logged");
      // a Leader with it
      d = g.decision(); Piece ld = null;
      for (String x : d.options) if (x.startsWith("ENTER:") && g.piece(Integer.parseInt(x.substring(6))).isLeader()) ld = g.piece(Integer.parseInt(x.substring(6)));
      if (ld != null) {
        g.apply(new Action(Action.Type.RESPOND, "ENTER:" + ld.id));
        check(g.decision().hexes.contains(h), "TC01: a Leader may enter with the unit");
        g.apply(new Action(Action.Type.SELECT_HEX, h.toString()));
        check(h.equals(ld.hex) && !ld.ordered && SpecialRules.entryUsed(g, ld) == 0, "TC01: ... riding with it, no order of his own");
      }
      g.apply(new Action(Action.Type.RESPOND, "ENTRY_DONE"));
      check(!key(g).equals("prompt.entry"), "TC01: Done goes on to the orders (" + key(g) + ")");
      // an entered unit cannot be un-ordered
      boolean refused = false; try { if (g.decision().kind == Decision.Kind.ORDER) g.apply(new Action(Action.Type.UNORDER, String.valueOf(lc.id))); else refused = true; } catch (IllegalArgumentException ex) { refused = true; }
      check(refused && lc.ordered, "TC01: an entered unit stays ordered");
      // it moves on from its entry hex, the entry counted
      for (int i = 0; i < 200 && g.phase() != Game.Phase.MOVE && g.phase() != Game.Phase.OVER; i++) {
        if (g.decision().kind == Decision.Kind.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE)); else RandomPlayer.step(g, r);
      }
      if (g.phase() == Game.Phase.MOVE && !lc.moveDone) {
        Map<Hex, Integer> re = g.reachable(lc); Hex to = null; for (Map.Entry<Hex, Integer> e : re.entrySet()) if (e.getValue() == 1 && !g.offBoard(e.getKey())) to = e.getKey();
        if (to != null) { g.apply(new Action(Action.Type.MOVE, String.valueOf(lc.id), to.toString())); check(lc.moved == 2, "TC01: a move of 1 hex after entering counts 2 (" + lc.moved + ")"); }
      }
    }
  }

  /** Room on the Austrian baseline's centre (the test moves what stands there away). */
  static void clearBaseline(Game g) { for (int c = 5; c <= 9; c++) { Piece u = g.unitAt(Board.hex(c, 1)), l = g.leaderAt(Board.hex(c, 1)); if (u != null) u.hex = null; if (l != null) l.hex = null; } }

  /** TC01: a Polish or Saxon unit driven back on its baseline by melee may leave the battlefield, no banner. */
  static void tc01Withdraw() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("TC01", old, 3);
      Piece u = at(g, "6,9");
      check(SpecialRules.withdraw(g, u, 1, true, Side.TOP, false) == !old, "TC01" + (old ? " (old game)" : "") + ": a melee retreat off the baseline offered");
      check(!SpecialRules.withdraw(g, u, 1, false, Side.TOP, false), "TC01: not after ranged fire");
      check(!SpecialRules.withdraw(g, at(g, "6,8"), 1, true, Side.TOP, false), "TC01: not off the baseline");
      if (old) continue;
      g.procs.clear();
      int b = g.banners(Side.TOP);
      SpecialRules.WithdrawProc p = new SpecialRules.WithdrawProc(u.id, 1, Side.TOP, false);
      check(p.accept(g, new Action(Action.Type.RESPOND, "WITHDRAW")) && u.gone && u.exited && u.hex == null && g.banners(Side.TOP) == b, "TC01: it leaves, no banner");
      Piece v = at(g, "7,9"); Piece pol = leader(g, "Polentz"); int bl = v.blocks;
      SpecialRules.WithdrawProc q = new SpecialRules.WithdrawProc(v.id, 1, Side.TOP, true);
      check(q.accept(g, new Action(Action.Type.RESPOND, "STAND")) && v.blocks == bl - 1 && !v.gone, "TC01: or stays and loses the blocks");
      Game h = game("TC01", false, 3); Piece w = at(h, "7,9"), pz = leader(h, "Polentz");
      new SpecialRules.WithdrawProc(w.id, 1, Side.TOP, false).accept(h, new Action(Action.Type.RESPOND, "WITHDRAW"));
      check(w.gone && pz.gone && pz.exited, "TC01: its Leader goes with it");
    }
  }

  /** MB04: the Kolbenbach, the banner for four units across the Souffel. */
  static void mb04() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("MB04", old, 4);
      String o = old ? " (old game)" : "";
      Hex k = Board.parse("2,3");
      check(g.board.terrain(k) == (old ? Terrain.RIVER : Terrain.FORDABLE_RIVER), "MB04" + o + ": the Kolbenbach (" + g.board.terrain(k) + ")");
      if (!old) {
        Piece inf = null, cav = null; for (Piece p : g.pieces) if (p.side == Side.TOP && !p.isLeader() && p.hex != null) { if (p.arm() == Arm.INFANTRY) inf = p; if (p.arm() == Arm.CAVALRY) cav = p; }
        check(!g.stopsAt(k, inf) && g.stopsAt(k, cav) && !g.impassable(k, inf), "MB04: the Kolbenbach stops cavalry, not infantry");
        check(Combat.breaksCharge(g, k), "MB04: it breaks a charge");
        Hex was = cav.hex; cav.hex = k; cav.turnFrom = null;
        check(SpecialRules.chargeOut(g, cav, k), "MB04: a unit that began its turn there charges out");
        cav.turnFrom = Board.parse("2,2");
        check(!SpecialRules.chargeOut(g, cav, k), "MB04: a unit that moved in does not");
        cav.hex = was; cav.turnFrom = null;
      }
      // four Allied units across the Souffel
      int n = g.scenario.objectives.size();
      check(n == (old ? 2 : 3), "MB04" + o + ": objectives " + n);
      List<Piece> top = new ArrayList<>(); for (Piece p : g.pieces) if (p.side == Side.TOP && !p.isLeader() && p.hex != null) top.add(p);
      String[] across = { "1,8", "2,8", "3,8", "1,9" };
      for (int i = 0; i < 4; i++) { Hex h = Board.parse(across[i]); Piece e = g.unitAt(h); if (e != null) e.hex = null; top.get(i).hex = h; }
      int b = g.banners(Side.TOP);
      g.scoreObjectives(Side.TOP);
      check(g.banners(Side.TOP) == b + (old ? 0 : 1), "MB04" + o + ": a banner for four units across (" + b + " -> " + g.banners(Side.TOP) + ")");
      top.get(0).hex = Board.parse("5,1"); g.refreshObjectives();
      check(g.banners(Side.TOP) == b, "MB04" + o + ": lost with three");
    }
  }

  /** MB04: the reinforcement groups' conditions and Prince Adam's flanking manoeuvre. */
  static void mb04Entry() {
    Game g = game("MB04", false, 5), o = game("MB04", true, 5);
    check(waiting(g, Side.TOP) == 7 && waiting(g, Side.BOTTOM) == 3 && waiting(o, Side.TOP) == 0, "MB04: the reinforcements waiting (" + waiting(g, Side.TOP) + "/" + waiting(g, Side.BOTTOM) + ")");
    Piece gl = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && "entry:Grandjean".equals(p.reserve) && p.type != null && p.type.code.equals("LN")) gl = p;
    check(gl != null && gl.conscript, "MB04: Grandjean's Line Infantry are Conscripts");
    // Emil after 5 banners in all, the French objective banners not counted
    g.banners.put(Side.TOP, 2); g.banners.put(Side.BOTTOM, 2); SpecialRules.entryCriteria(g);
    check(!g.marks.containsKey("ENTRYOK:2"), "MB04: Emil not yet at 4 banners");
    g.objHeld.put("0:BOTTOM", 1); SpecialRules.entryCriteria(g);
    check(!g.marks.containsKey("ENTRYOK:2"), "MB04: the French objective banner does not count");
    g.banners.put(Side.BOTTOM, 3); SpecialRules.entryCriteria(g);
    check(g.marks.containsKey("ENTRYOK:2") && g.marks.containsKey("ENTRYOK:1"), "MB04: at 5, Emil (and the flank entry's banners)");
    g.banners.put(Side.BOTTOM, 0); g.objHeld.clear();
    check(g.marks.containsKey("ENTRYOK:2"), "MB04: once met, met for the rest of the battle");
    // Grandjean on a French turn with an Austrian unit across the Souffel
    Game h = game("MB04", false, 6); Random r = new Random(6);
    check(toTurn(h, Side.BOTTOM, 1, r), "MB04: to the first French turn");
    Piece a = null; for (Piece p : h.pieces) if (p.side == Side.TOP && !p.isLeader() && p.hex != null) a = p;
    SpecialRules.entryCriteria(h);
    check(!h.marks.containsKey("ENTRYOK:3"), "MB04: Grandjean not while no Austrian is across");
    Hex x = Board.parse("8,8"); if (h.unitAt(x) != null) h.unitAt(x).hex = null; a.hex = x;
    SpecialRules.entryCriteria(h);
    check(h.marks.containsKey("ENTRYOK:3"), "MB04: Grandjean once an Austrian unit is across");
    // Adam: the flanking manoeuvre offered at the Austrian turn start while the whole division waits
    Game f = game("MB04", false, 7);
    check(key(f).equals("prompt.flanking"), "MB04: the flanking manoeuvre offered before the first card (" + key(f) + ")");
    check(SpecialRules.entryOpen(f, 0) == false, "MB04: Adam not in the centre before turn 2");
    f.apply(new Action(Action.Type.RESPOND, "FLANK_ROLL"));
    check(f.marks.containsKey("FLANKTRY") && f.decision().kind == Decision.Kind.PLAY_CARD, "MB04: rolled; then the card");
    check((f.marks.containsKey("FLANKON") ? 1 : 0) == logs(f, "log.flankingOn") && logs(f, "log.flankingOn") + logs(f, "log.flankingNot") == 1, "MB04: the roll logged");
    f.turn = 3;
    check(!SpecialRules.entryOpen(f, 0), "MB04: after an attempt, no entry in the centre");
    Game c = game("MB04", false, 8);
    c.apply(new Action(Action.Type.RESPOND, "FLANK_NO"));
    check(!c.marks.containsKey("FLANKTRY") && c.decision().kind == Decision.Kind.PLAY_CARD, "MB04: not now");
    c.turn = 3;
    check(SpecialRules.entryOpen(c, 0) && !SpecialRules.entryOpen(c, 1), "MB04: Adam in the centre from turn 2, not by the flank");
    check(SpecialRules.entryHexes(c, c.scenario.entries.get(0)).equals(Arrays.asList(Board.parse("5,1"), Board.parse("6,1"), Board.parse("7,1"), Board.parse("8,1"), Board.parse("9,1"))), "MB04: Adam's centre hexes E9 to I9 " + SpecialRules.entryHexes(c, c.scenario.entries.get(0)));
    check(SpecialRules.entryHexes(c, c.scenario.entries.get(2)).equals(Arrays.asList(Board.parse("1,1"), Board.parse("2,1"), Board.parse("3,1"), Board.parse("4,1"))), "MB04: Emil's hexes A9 to D9 (the Austrian right)");
    Game old = game("MB04", true, 7);
    check(old.decision().kind == Decision.Kind.PLAY_CARD, "MB04 (old game): no flanking roll");
  }

  /** PM01: the two Spanish guns of the battle notes (Horse Artillery table) and the gunboats. */
  static void pm01() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("PM01", old, 9);
      String o = old ? " (old game)" : "";
      Piece f1 = at(g, "3,4"), f2 = at(g, "10,3");
      check(old ? f1 == null && f2 == null : f1 != null && f2 != null && f1.type.code.equals("FA") && SpecialRules.sr(f1, "hatable") && f2.nation == Nation.SPANISH, "PM01" + o + ": the Spanish Foot Artillery");
      check((g.scenario.gunboats == null) == old, "PM01" + o + ": gunboats");
      if (old) { check(!SpecialRules.gunboats(g), "PM01 (old game): no gunboats"); continue; }
      // a French unit 2 hexes in on a clear row: in reach; with a unit between: not
      for (Piece p : g.pieces) if (p.hex != null && p.hex.r == 6) p.hex = null;
      Piece fr = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader() && p.hex != null && p.arm() == Arm.INFANTRY) fr = p;
      fr.hex = Board.parse("2,6");
      check(SpecialRules.gunboatTargets(g, Collections.emptySet()).contains(fr), "PM01: a French unit 2 hexes inland in reach");
      Piece sp = null; for (Piece p : g.pieces) if (p.side == Side.TOP && !p.isLeader() && p.hex != null) sp = p;
      Hex was = sp.hex; sp.hex = Board.parse("1,6");
      check(!SpecialRules.gunboatTargets(g, Collections.emptySet()).contains(fr), "PM01: not through a unit");
      sp.hex = was; fr.hex = Board.parse("4,6");
      check(!SpecialRules.gunboatTargets(g, Collections.emptySet()).contains(fr), "PM01: not 4 hexes inland");
      fr.hex = Board.parse("1,6");
      // fire: 3 together at range 1, 3 dice
      g.procs.clear();
      SpecialRules.GunboatProc gp = new SpecialRules.GunboatProc(3);
      int rolls = g.rolls.size();
      check(gp.accept(g, new Action(Action.Type.SELECT_PIECE, String.valueOf(fr.id))) && gp.accept(g, new Action(Action.Type.RESPOND, "GB:3")), "PM01: the gunboats fire together");
      check(g.rolls.size() == rolls + 1 && g.rolls.get(g.rolls.size() - 1).faces.size() == 3 && gp.left == 0, "PM01: 3 dice at 1 hex (" + g.rolls.get(g.rolls.size() - 1).faces + ")");
      // one alone at range 2: 1 die; two at range 3: 1 die
      Game h = game("PM01", false, 10);
      for (Piece p : h.pieces) if (p.hex != null && (p.hex.r == 6 || p.hex.r == 7)) p.hex = null;
      List<Piece> frs = new ArrayList<>(); for (Piece p : h.pieces) if (p.side == Side.BOTTOM && !p.isLeader() && p.hex != null && p.arm() == Arm.INFANTRY && p.blocks >= 3) frs.add(p);
      frs.get(0).hex = Board.parse("2,6"); frs.get(1).hex = Board.parse("3,7");
      SpecialRules.GunboatProc q = new SpecialRules.GunboatProc(3); h.procs.clear();
      q.accept(h, new Action(Action.Type.SELECT_PIECE, String.valueOf(frs.get(0).id))); q.accept(h, new Action(Action.Type.RESPOND, "GB:1"));
      check(h.rolls.get(h.rolls.size() - 1).faces.size() == 1, "PM01: one gunboat at 2 hexes: 1 die");
      h.procs.clear();
      boolean again = false; try { again = q.accept(h, new Action(Action.Type.SELECT_PIECE, String.valueOf(frs.get(0).id))); } catch (RuntimeException ex) { }
      check(!again, "PM01: each target once");
      q.accept(h, new Action(Action.Type.SELECT_PIECE, String.valueOf(frs.get(1).id))); q.accept(h, new Action(Action.Type.RESPOND, "GB:2"));
      check(h.rolls.get(h.rolls.size() - 1).faces.size() == 1 && q.left == 0, "PM01: two gunboats at 3 hexes: 1 die");
    }
  }

  /** Random games use the rules: reinforcements enter, gunboats fire; old games do not. */
  static void random() {
    Object[][] runs = { { "TC01", "log.enters" }, { "MB04", "log.enters" }, { "PM01", "log.gunboats" } };
    for (Object[] run : runs) {
      String code = (String) run[0], k = (String) run[1];
      int nNew = 0, nOld = 0;
      for (long seed = 1; seed <= 8; seed++) {
        Game g = game(code, false, seed), o = game(code, true, seed); Random r = new Random(seed), r2 = new Random(seed);
        for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
        for (int i = 0; i < 4000 && o.phase() != Game.Phase.OVER; i++) RandomPlayer.step(o, r2);
        nNew += logs(g, k); nOld += logs(o, k);
      }
      check(nNew > 0 && nOld == 0, code + ": random new games use the rule (" + k + " " + nNew + "), old games do not (" + nOld + ")");
    }
  }

  static void replays() {
    String[][] runs = { { "TC01" }, { "TC01", "TC01_HUNGARIAN" }, { "MB04" }, { "PM01" }, { "BH06" } };
    for (String[] run : runs) {
      String code = run[0]; String[] opts = Arrays.copyOfRange(run, 1, run.length);
      for (boolean old : new boolean[] { false, true }) {
        for (long seed = 1; seed <= 3; seed++) {
          Game g = game(code, old, seed, opts); Random r = new Random(seed);
          for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
          Game h = Game.replay(ScenarioAnswersTest.scen(code), g.encodedHistory());
          check(h.log().equals(g.log()) && h.banners(Side.TOP) == g.banners(Side.TOP), code + String.join("+", opts) + (old ? " (old game)" : "") + ": replays as played (seed " + seed + ")");
        }
      }
    }
  }
}

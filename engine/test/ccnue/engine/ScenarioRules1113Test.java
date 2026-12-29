// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * The scenario special rules of 11 Nov 2026 (option SCEN_1113; docs/scenario-rules-status.md); games begun before it
 * play as they did:
 * <ul>
 * <li>R216 Krasnoi: only Davout's six Line units may exit at the French baseline hex (a banner for the second and each
 *     after); the Russians lose a Command card at random for each; one Russian banner for every two eliminated, none
 *     for each one.</li>
 * <li>S116 Vitoria: both players choose a card face down; the lower printed number of units moves first (a tie: the
 *     British); each plays its card on its first turn.</li>
 * <li>R204 Mohrungen: the Flanking Force moves on each Scout (either side) and each Russian Leadership; on Mohrungen the
 *     Russians gain three banners.</li>
 * <li>P412 Lübeck: the Prussians start with a banner, lost when a French unit exits through the North Gate.</li>
 * <li>P420 Wavre: a French banner for each unit across the Dyle, as on a bridge.</li>
 * </ul>
 * Run: java -cp &lt;classes&gt; ccnue.engine.ScenarioRules1113Test (ALL OK).
 */
public class ScenarioRules1113Test {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static Game game(String code, boolean old, long seed) {
    boolean was = Game.legacyStart; Game.legacyStart = old;
    try { Game g = new Game(ScenarioAnswersTest.scen(code), new Random(seed)); g.start(new HashSet<>(Collections.singleton("DECK:GMT90"))); return g; }
    finally { Game.legacyStart = was; }
  }
  static int logged(Game g, String k) { int n = 0; for (Msg m : g.logMsgs()) if (k.equals(m.key)) n++; return n; }
  static List<Piece> tagged(Game g, String t) { List<Piece> l = new ArrayList<>(); for (Piece p : g.pieces) if (t.equals(p.tag) && !p.gone) l.add(p); return l; }

  public static void main(String[] a) {
    r216(); s116(); r204(); p412(); p420(); e601(); s115(); replays();
    System.out.println(fail == 0 ? "ScenarioRules1113Test ALL OK (" + pass + ")" : "ScenarioRules1113Test FAILURES: " + fail);
    if (fail > 0) System.exit(1);
  }

  static void r216() {
    Hex exitHex = Board.hex(4, 9);
    Game g = game("R216", false, 1);
    List<Piece> dv = tagged(g, "Davout");
    check(dv.size() == 6, "R216: Davout's six Line units are tagged (" + dv.size() + ")");
    boolean twoBlocks = true; for (Piece p : dv) if (p.blocks != 2 || !p.type.code.equals("LN")) twoBlocks = false;
    check(twoBlocks, "R216: Davout's units are two-block Line Infantry");
    Piece onExit = g.unitAt(exitHex);
    check(onExit != null && "Davout".equals(onExit.tag) && g.exitFrom(exitHex, onExit) != null, "R216: a Davout unit on the baseline hex may exit");
    Piece guard = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader() && p.arm() == Arm.INFANTRY && p.tag == null) guard = p;
    Hex was = guard.hex; guard.hex = exitHex; Piece keep = onExit; keep.hex = null;
    check(g.exitFrom(exitHex, guard) == null, "R216: another French infantry unit may not exit there");
    guard.hex = was; keep.hex = exitHex;
    // exits: the second and each one after give a French banner; each costs the Russians a card
    int ru = g.hand(Side.TOP).size(), fb = g.banners(Side.BOTTOM);
    g.exit(dv.get(0), null);
    check(g.banners(Side.BOTTOM) == fb, "R216: no banner for the first exit");
    check(g.hand(Side.TOP).size() == ru - 1, "R216: the Russians lose a card for the first exit");
    g.exit(dv.get(1), null);
    check(g.banners(Side.BOTTOM) == fb + 1, "R216: a banner when two have exited");
    g.exit(dv.get(2), null);
    check(g.banners(Side.BOTTOM) == fb + 2, "R216: and one for each after");
    check(g.hand(Side.TOP).size() == ru - 3 && logged(g, "log.exitCardLoss") == 3, "R216: three Russian cards lost");
    // eliminations: one Russian banner for every two
    int rb = g.banners(Side.TOP);
    g.eliminate(dv.get(3), Side.TOP, "eliminated");
    check(g.banners(Side.TOP) == rb, "R216: no banner for one of Davout's units eliminated");
    g.eliminate(dv.get(4), Side.TOP, "eliminated");
    check(g.banners(Side.TOP) == rb + 1, "R216: one banner for two eliminated");
    Piece other = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader() && !p.gone && p.tag == null) other = p;
    g.eliminate(other, Side.TOP, "eliminated");
    check(g.banners(Side.TOP) == rb + 2, "R216: other French units give a banner as usual");
    // a game begun before SCEN_1113
    Game o = game("R216", true, 1);
    List<Piece> od = tagged(o, "Davout");
    int ob = o.banners(Side.TOP), oh = o.hand(Side.TOP).size();
    o.eliminate(od.get(0), Side.TOP, "eliminated");
    check(o.banners(Side.TOP) == ob + 1, "R216 (old game): a banner for each unit, as before");
    o.exit(od.get(1), null);
    check(o.hand(Side.TOP).size() == oh, "R216 (old game): no card lost");
  }

  static void s116() {
    check(SpecialRules.printedOrders(game("S116", true, 1), Side.TOP, Card.SCOUT_LEFT) == 1, "S116: Scout orders 1");
    Game h = game("S116", true, 1);
    check(SpecialRules.printedOrders(h, Side.TOP, Card.ATTACK_CENTER) == 3 && SpecialRules.printedOrders(h, Side.TOP, Card.FORWARD) == 6
        && SpecialRules.printedOrders(h, Side.TOP, Card.COORDINATED_ADVANCE) == 4 && SpecialRules.printedOrders(h, Side.TOP, Card.BAYONET_CHARGE) == 4,
        "S116: printed orders (Attack 3, Forward 6, Coordinated Advance 4, Bayonet Charge 4)");
    check(SpecialRules.printedOrders(h, Side.TOP, Card.ASSAULT_LEFT) == h.hand(Side.TOP).size(), "S116: Assault orders equal to command");
    Set<Card> excl = EnumSet.of(Card.COUNTER_ATTACK, Card.ELAN, Card.FIRST_STRIKE, Card.LEADERSHIP, Card.RALLY);
    int movers = 0, ties = 0;
    for (long seed = 1; seed <= 40; seed++) {
      Game g = game("S116", false, seed);
      Decision d = g.decision();
      if (d.kind != Decision.Kind.CHOOSE_CARD) { check(logged(g, "log.firstCardNone") > 0, "S116: a side with no card it may choose is logged"); continue; }
      check("prompt.firstCard".equals(d.msg.key) && d.side == Side.TOP, "S116: the British choose first, face down");
      boolean none = true; for (Card c : d.cards) if (excl.contains(c)) none = false;
      check(none, "S116: excluded cards are not offered");
      Card t = d.cards.get(0);
      g.apply(new Action(Action.Type.CHOOSE_CARD, t.name()));
      check(logged(g, "log.firstCardChosen") == 1 && logged(g, "log.firstCardReveal") == 0, "S116: the first choice is not revealed");
      check(g.firstCardShown(Side.TOP) == null, "S116: the UI is not told the British card before the French choose");
      d = g.decision();
      if (d.kind != Decision.Kind.CHOOSE_CARD) continue;
      check(d.side == Side.BOTTOM, "S116: then the French");
      Card f = d.cards.get(d.cards.size() - 1);
      int nt = SpecialRules.printedOrders(g, Side.TOP, t), nf = SpecialRules.printedOrders(g, Side.BOTTOM, f);
      g.apply(new Action(Action.Type.CHOOSE_CARD, f.name()));
      Side mover = nf < nt ? Side.BOTTOM : Side.TOP;
      if (nf == nt) ties++;
      if (mover == Side.BOTTOM) movers++;
      check(logged(g, "log.firstCardReveal") == 2, "S116: both cards revealed");
      check(g.active() == mover, "S116: " + mover + " moves first (" + t + " " + nt + " v " + f + " " + nf + ")");
      d = g.decision();
      Card mine = mover == Side.TOP ? t : f;
      check(d.kind == Decision.Kind.PLAY_CARD && d.cards.equals(Collections.singletonList(mine)), "S116: the first mover must play its chosen card");
      g.apply(new Action(Action.Type.PLAY_CARD, mine.name()));
      Random r = new Random(seed);
      for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER && g.active() == mover; i++) RandomPlayer.step(g, r);
      if (g.phase() == Game.Phase.OVER) continue;
      d = g.decision(); Card theirs = mover == Side.TOP ? f : t;
      if (d.kind == Decision.Kind.PLAY_CARD && g.hand(mover.other()).contains(theirs))
        check(d.cards.equals(Collections.singletonList(theirs)), "S116: the other side then plays its chosen card");
    }
    check(movers > 0, "S116: the French moved first in some games (" + movers + ")");
    Game o = game("S116", true, 1);
    check(o.decision().kind == Decision.Kind.PLAY_CARD && o.active() == Side.TOP, "S116 (old game): the British move first, no choice");
  }

  static void r204() {
    Game g = game("R204", false, 2);
    check(Board.hex(13, 9).equals(g.flankForceMarker()), "R204: the Flanking Force starts in the lower right corner");
    int rb = g.banners(Side.TOP);
    g.active = Side.BOTTOM; SpecialRules.flankForce(g, Card.SCOUT_CENTER);
    check(Board.hex(12, 9).equals(g.flankForceMarker()), "R204: a French Scout moves it one hex");
    SpecialRules.flankForce(g, Card.LEADERSHIP);
    check(Board.hex(12, 9).equals(g.flankForceMarker()), "R204: a French Leadership does not");
    g.active = Side.TOP; SpecialRules.flankForce(g, Card.LEADERSHIP);
    check(Board.hex(11, 9).equals(g.flankForceMarker()), "R204: a Russian Leadership moves it");
    SpecialRules.flankForce(g, Card.ATTACK_LEFT);
    check(Board.hex(11, 9).equals(g.flankForceMarker()), "R204: other cards do not");
    SpecialRules.flankForce(g, Card.SCOUT_LEFT);
    check(g.banners(Side.TOP) == rb, "R204: no banner before Mohrungen");
    SpecialRules.flankForce(g, Card.SCOUT_RIGHT);
    check(g.flankForceMarker() == null && g.banners(Side.TOP) == Math.min(rb + 3, g.scenario.banners), "R204: three Russian banners on Mohrungen, the marker removed");
    Game o = game("R204", true, 2);
    check(o.flankForceMarker() == null, "R204 (old game): no Flanking Force");
    // MD20 Amstetten: the Russian Reinforcement Force, from the Allies' left corner along their baseline; Scout or Leadership by either side
    Game m = game("MD20", false, 2);
    check(Board.hex(13, 1).equals(m.flankForceMarker()) && m.board.flanks(Board.hex(13, 1), Side.TOP).contains(Flank.LEFT), "MD20: the marker starts on the Allies' left corner");
    m.active = Side.BOTTOM; SpecialRules.flankForce(m, Card.LEADERSHIP);
    check(Board.hex(12, 1).equals(m.flankForceMarker()), "MD20: a French Leadership moves it too");
    int mb = m.banners(Side.TOP);
    for (int i = 0; i < 3; i++) SpecialRules.flankForce(m, Card.SCOUT_LEFT);
    check(m.flankForceMarker() == null && m.banners(Side.TOP) == Math.min(mb + 3, m.scenario.banners), "MD20: three banners on reaching Amstetten");
  }

  static void p412() {
    Game g = game("P412", false, 3);
    check(g.banners(Side.TOP) == 1, "P412: the Prussians start with a banner (" + g.banners(Side.TOP) + ")");
    Piece f = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader()) f = p;
    int fb = g.banners(Side.BOTTOM);
    f.exitEnemy = true; g.exit(f, null);
    check(g.banners(Side.TOP) == 0, "P412: lost when a French unit exits");
    check(g.banners(Side.BOTTOM) == fb + 1, "P412: the French gain their exit banner (" + fb + " -> " + g.banners(Side.BOTTOM) + ")");
    g.scoreObjectives(Side.TOP);
    check(g.banners(Side.TOP) == 0, "P412: not regained");
    Game o = game("P412", true, 3);
    check(o.banners(Side.TOP) == 0, "P412 (old game): no starting banner");
  }

  /** Random games of each scenario, played out and replayed from their history: the same log and banners. */
  static void replays() {
    for (String code : new String[] { "R216", "S116", "R204", "MD20", "P412", "P420", "E601", "S115" }) {
      for (long seed = 1; seed <= 3; seed++) {
        Game g = game(code, false, seed); Random r = new Random(seed);
        for (int i = 0; i < 4000 && g.phase() != Game.Phase.OVER; i++) RandomPlayer.step(g, r);
        Game h = Game.replay(g.scenario, g.encodedHistory());
        check(h.log().equals(g.log()) && h.banners(Side.TOP) == g.banners(Side.TOP) && h.banners(Side.BOTTOM) == g.banners(Side.BOTTOM),
            code + ": a game replays as it was played (seed " + seed + ")");
      }
    }
  }

  /** E601: an Allied Temporary banner for each unit across the Goldbach, not a Cossack, not in a building. */
  static void e601() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("E601", old, 5);
      Piece ru = null, cos = null;
      for (Piece p : g.pieces) if (p.side == Side.TOP && !p.isLeader()) { if (p.type.is(Trait.COSSACK)) cos = p; else ru = p; }
      Hex across = Board.hex(4, 8), across2 = Board.hex(2, 9);
      check(g.unitAt(across) == null && g.unitAt(across2) == null, "E601: the test hexes across the Goldbach are empty");
      // counted before the unit is put there: until the battle begins banners() already shows what a side holds where it
      // stands (Game.heldView), so counting afterwards found the banner there before it was scored
      int b = g.banners(Side.TOP);
      ru.hex = across;
      g.scoreObjectives(Side.TOP);
      check(g.banners(Side.TOP) == b + (old ? 0 : 1), "E601" + (old ? " (old game): no banner" : ": a banner") + " for an Allied unit across the Goldbach");
      if (cos != null && !old) {
        int c = g.banners(Side.TOP); cos.hex = across2; g.scoreObjectives(Side.TOP);
        check(g.banners(Side.TOP) == c, "E601: none for a Cossack unit");
      }
    }
  }

  /** S115: on a French Cavalry Charge turn the British may not form square or play First Strike. */
  static void s115() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("S115", old, 6);
      Piece cav = null, inf = null;
      for (Piece p : g.pieces) if (!p.isLeader() && p.hex != null) {
        if (p.side == Side.BOTTOM && p.arm() == Arm.CAVALRY) cav = p;
        if (p.side == Side.TOP && p.arm() == Arm.INFANTRY && g.board.terrain(p.hex) == Board.Terrain.CLEAR && !g.board.hasFieldWorks(p.hex)) inf = p;
      }
      g.hands.get(Side.TOP).add(Card.FIRST_STRIKE); g.hands.get(Side.TOP).add(Card.SCOUT_LEFT);
      g.active = Side.BOTTOM;
      Combat.MeleeProc mp = new Combat.MeleeProc(cav.id, inf.hex, new ArrayList<>(), false);
      g.effective = Card.ATTACK_CENTER;
      List<String> r = mp.responses(g, cav, inf);
      check(r.contains("SQUARE") && r.contains("FIRST_STRIKE"), "S115: square and First Strike on another card's turn " + r);
      g.effective = Card.CAVALRY_CHARGE;
      r = mp.responses(g, cav, inf);
      if (old) check(r.contains("SQUARE"), "S115 (old game): square as before");
      else check(!r.contains("SQUARE") && !r.contains("FIRST_STRIKE"), "S115: Stewart's Folly: no square, no First Strike " + r);
    }
  }

  static void p420() {
    for (boolean old : new boolean[] { false, true }) {
      Game g = game("P420", old, 4);
      Piece f = null; for (Piece p : g.pieces) if (p.side == Side.BOTTOM && !p.isLeader()) f = p;
      Hex across = Board.hex(7, 2);
      check(g.unitAt(across) == null, "P420: the hex across the Dyle is empty");
      f.hex = across;
      int b = g.banners(Side.BOTTOM);
      g.scoreObjectives(Side.BOTTOM);
      check(g.banners(Side.BOTTOM) == b + (old ? 0 : 1), "P420" + (old ? " (old game): no banner" : ": a banner") + " for a French unit across the Dyle");
      if (old) continue;
      f.hex = Board.hex(6, 7);
      g.refreshObjectives();
      check(g.banners(Side.BOTTOM) == b, "P420: lost when it is back across");
    }
  }
}

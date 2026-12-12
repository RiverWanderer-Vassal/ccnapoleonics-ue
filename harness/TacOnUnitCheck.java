// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Board.Hex;
import java.util.*;
import javax.swing.SwingUtilities;

/**
 * A Tactician card set on a unit in combat (Mark, 14 Nov 2026: "a played tactician card (marking a unit) should not also
 * appear in the hand - it should animate a move from hand, display itself on the screen and then shrink into position on
 * the unit, and stay until the dice are rolled. changing the combat resets any pending Tactician cards back to hand").
 * In random GMT-deck games, at a combat decision with two units that a card in the hand may go on: the card is set on
 * the first (it leaves the hand, flies and stays on the unit), taken back by a click on it (back in the hand), set again,
 * reset to the hand when the second unit is picked to battle, set again, and played when the first unit attacks: it stays
 * on the unit until the dice are rolled, and goes after.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/TacOnUnitCheck.java
 *   xvfb-run -a java -cp "build/mod:$V/*" ccnue.ui.TacOnUnitCheck [cases]
 */
public final class TacOnUnitCheck {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static Object call(Object o, String m, Class<?>[] t, Object... a) throws Exception { java.lang.reflect.Method x = o.getClass().getDeclaredMethod(m, t); x.setAccessible(true); return x.invoke(o, a); }
  static void flush() throws Exception { for (int i = 0; i < 3; i++) SwingUtilities.invokeAndWait(() -> { }); }
  static int handCount(GamePanel p, Game g, Side s, Tactician t) { int n = 0; for (Tactician x : p.withoutArmed(g, s, p.myTacticians(g, s), null)) if (x == t) n++; return n; }
  static CardPlays.Play local(BoardCanvas b, int unit) { for (CardPlays.Play x : b.plays.plays) if (x.pieceId == unit && x.kept()) return x; return null; }

  public static void main(String[] a) throws Exception {
    int want = a.length > 0 ? Integer.parseInt(a[0]) : 4;
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    ViewOptions.setQuiet(ViewOptions.Opt.TAC_IN_PLACE, true);
    String[] scens = { "A301", "A302", "A303", "A305", "B001", "B003" };
    Tactician[] tryCards = Tactician.values();
    int done = 0, kept = 0;
    for (int k = 0; k < 300 && done < want; k++) {
      Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals(scens[k % scens.length])) sc = q; }
      Game g = new Game(sc, new Random(7000 + k)); g.start(new HashSet<>(Collections.singleton("DECK:GMT90")));
      Random r = new Random(7000 + k);
      Piece u1 = null, u2 = null; Tactician card = null; Hex target = null;
      for (int i = 0; i < 20000 && card == null && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.COMBAT && d.pieces.size() >= 2) {
          for (Tactician t : tryCards) {
            List<Piece> on = new ArrayList<>();
            Game probe = Game.replay(g.scenario, g.encodedHistory());   // tried on a copy: the game itself is changed only for the card used
            call(probe, "addTac", new Class<?>[] { Side.class, Tactician.class, String.class }, d.side, t, null);
            for (int id : d.pieces) { Piece p = g.piece(id); if (p.isLeader()) continue;
              Piece pp = probe.piece(id);
              for (String o : probe.tacInPlace(d.side, pp)) if (GamePanel.bare(o).split(":")[1].equals(t.name()) && !probe.tacDuringMove(d.side).contains(o)) { on.add(p); break; } }
            Piece first = null; for (Piece p : on) if (!Combat.targets(g, p).isEmpty()) { first = p; break; }
            if (first != null && on.size() >= 2) {
              u1 = first; for (Piece p : on) if (p != first) u2 = p; card = t; target = Combat.targets(g, first).iterator().next();
              call(g, "addTac", new Class<?>[] { Side.class, Tactician.class, String.class }, d.side, t, null);
              break;
            }
          }
        }
        if (card == null) RandomPlayer.step(g, r);
      }
      if (card == null) continue;
      done++;
      Side s = u1.side;
      final Game gg = g;
      Standalone st = new Standalone(g); GamePanel p = new GamePanel(st); st.panel = p; p.tourStep = -1;
      BoardCanvas b = p.board(); b.trackTurn();   // (a new panel's first look at the turn clears the selection)
      int inHand = handCount(p, g, s, card);
      // 1. set on the first unit: out of the hand, on the unit
      b.selected = u1.id; p.refresh();
      boolean set = p.inPlaceClick(g, g.decision(), card); flush();
      if (!(set && p.armed.containsKey(u1.id))) System.out.println("  set=" + set + " armed " + p.armed + " decision " + g.decision() + " lifted " + p.liftedCards(g, g.decision()) + " inPlaceOn " + p.inPlaceOn());
      check(set && p.armed.containsKey(u1.id), card + ": set on the unit");
      check(handCount(p, g, s, card) == inHand - 1, card + ": no longer shown in the hand");
      if (local(b, u1.id) == null) System.out.println("  plays: " + b.plays.plays.size() + " armed " + p.armed + " sel " + b.selected);
      check(local(b, u1.id) != null, card + ": on the battlefield, on its unit");
      // 2. a click on it there: back to the hand
      check(p.takeBack(u1.id) && !p.armed.containsKey(u1.id) && handCount(p, g, s, card) == inHand && local(b, u1.id) == null, card + ": taken back to the hand");
      // 3. set again, then the second unit picked to battle: back to the hand
      p.inPlaceClick(g, g.decision(), card); flush();
      b.selected = u2.id; p.refresh(); flush();
      check(!p.armed.containsKey(u1.id) && handCount(p, g, s, card) == inHand && local(b, u1.id) == null, card + ": back to the hand when another unit is picked to battle");
      // 4. set on the first unit again, and it attacks: played, kept on the unit until the roll
      b.selected = u1.id; p.refresh(); p.inPlaceClick(g, g.decision(), card); flush();
      int rolls0 = g.rolls.size();
      b.attack(u1.id, target); flush(); p.refresh(); flush();
      boolean played = u1.tac == card || g.tacticiansOn(u1).contains(card);
      if (!played) { System.out.println("  (" + card + " not played at the window: " + g.decision() + ")"); continue; }
      CardPlays.Play kp = local(b, u1.id);
      if (g.rolls.size() == rolls0) { check(kp != null && kp.rollsAt >= 0, card + ": played, and kept on the unit until the dice are rolled"); kept++; }
      // the roll: answer the steps to it, then the card goes once the dice are thrown
      for (int i = 0; i < 20 && g.rolls.size() == rolls0 && g.decision() != null && g.decision().side == s; i++) {
        Decision d = g.decision(); Action x = d.options.contains("ROLL") ? new Action(Action.Type.RESPOND, "ROLL") : RandomPlayer.choose(g, r);
        try { p.act(x); } catch (IllegalArgumentException e) { break; }
        flush();
      }
      if (g.rolls.size() != rolls0) {
        CardPlays.clock = System.currentTimeMillis() + 10000; b.plays.tick(); CardPlays.clock = 0;
        check(local(b, u1.id) == null, card + ": gone from the unit once the dice are rolled");
      }
    }
    System.out.println("cases " + done + " (kept until the roll checked in " + kept + ")");
    System.out.println(fail == 0 && done > 0 ? "ALL OK (" + pass + " checks)" : fail + " FAILED");
    System.exit(fail == 0 && done > 0 ? 0 : 1);
  }
}

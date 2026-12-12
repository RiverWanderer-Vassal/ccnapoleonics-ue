// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.engine.Action;
import ccnue.engine.Board.Hex;
import ccnue.engine.Board.Terrain;
import ccnue.engine.Types.*;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.util.*;

/**
 * Infantry Forward Leader on the unit that has just moved, on screen (Mark, 11 Nov 2026: "even if it has started
 * moving"; IFL_ENGINE): in random GMT-deck games, a Line Infantry unit with its Leader is moved 1 hex through the
 * battlefield (picked up, a hex clicked, the move sent), then the IFL card is played from the hand (a click on the card,
 * or the card dragged onto the unit); the card must be lifted and the prompt must say it can still be played; once
 * played the unit is picked up again with its onward hexes, moves 1 hex more (2 in all) and may battle.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/IflScreenCheck.java
 *   xvfb-run -a java -cp "build/mod:$V/*" ccnue.ui.IflScreenCheck [games]
 * Prints ALL OK, or the failures.
 */
public final class IflScreenCheck {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }
  static Object call(Object o, String m, Class<?>[] t, Object... a) throws Exception { java.lang.reflect.Method x = o.getClass().getDeclaredMethod(m, t); x.setAccessible(true); return x.invoke(o, a); }
  static Object call(Object nul, Class<?> c, String m, Game g, Piece p) throws Exception { java.lang.reflect.Method x = c.getDeclaredMethod(m, Game.class, Piece.class); x.setAccessible(true); return x.invoke(null, g, p); }
  static MouseEvent ev(BoardCanvas b, Hex h) { Point2D c = b.centre(h); return new MouseEvent(b, MouseEvent.MOUSE_PRESSED, 0, 0, (int) c.getX(), (int) c.getY(), 1, false); }

  public static void main(String[] a) throws Exception {
    int want = a.length > 0 ? Integer.parseInt(a[0]) : 6;
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    String[] scens = { "A301", "A302", "A303", "A305", "B001", "B003" };
    int done = 0, battles = 0, drags = 0;
    for (int k = 0; k < 200 && done < want; k++) {
      Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals(scens[k % scens.length])) sc = q; }
      Game g = new Game(sc, new Random(5000 + k)); g.start(new HashSet<>(Collections.singleton("DECK:GMT90")));
      Random r = new Random(5000 + k);
      Piece unit = null; Hex h1 = null;
      for (int i = 0; i < 20000 && unit == null && g.phase() != Game.Phase.OVER; i++) {
        Decision d = g.decision();
        if (d.kind == Decision.Kind.MOVE) for (int id : d.pieces) {
          Piece p = g.piece(id);
          if (p.isLeader() || !"LN".equals(p.type.code) || p.moved > 0 || p.tac != null || g.leaderAt(p.hex) == null || g.leaderAt(p.hex).side != p.side) continue;
          if (!(Boolean) call(null, Class.forName("ccnue.engine.Tactics"), "free", g, p)) continue;   // no Tactician card on it yet this turn
          for (Map.Entry<Hex, Integer> e : g.reachable(p).entrySet()) if (e.getValue() == 1 && g.board.terrain(e.getKey()) == Terrain.CLEAR) { unit = p; h1 = e.getKey(); }
          if (unit != null) break;
        }
        if (unit == null) RandomPlayer.step(g, r);
      }
      if (unit == null) continue;
      done++;
      boolean drag = done % 2 == 0;
      Side s = unit.side; call(g, "addTac", new Class<?>[] { Side.class, Tactician.class, String.class }, s, Tactician.INFANTRY_FORWARD_LEADER, null);
      Standalone st = new Standalone(g); GamePanel p = new GamePanel(st); st.panel = p;
      p.tourStep = -1;
      BoardCanvas b = p.board();
      // 1. pick the unit up, click a hex one away, send the move (another click elsewhere would)
      b.selected = unit.id; b.click(h1, ev(b, h1));
      check(b.pendingHex != null && b.pendingHex.equals(h1), "the tentative move is shown");
      b.commitPending(); b.selected = null; p.refresh();
      check(unit.hex.equals(h1) && unit.moved == 1, "the unit has moved 1 hex (" + unit.hex + ")");
      Decision d = g.decision();
      while (d.kind == Decision.Kind.RESPOND && d.options.contains("GARRISON")) { p.act(new Action(Action.Type.RESPOND, "NONE")); d = g.decision(); }
      Piece ldr = g.leaderAt(unit.hex);
      if (ldr == null || ldr.side != s) { done--; continue; }   // its Leader stayed behind: not a case
      check(d.kind == Decision.Kind.MOVE, "movement stays open while IFL could still be played (" + d + ")");
      if (d.kind != Decision.Kind.MOVE) continue;
      p.refresh();
      // 2. the card is lifted for it, and the prompt says it can still be played
      check(g.iflJustMoved(s) == unit, "the engine has it as the unit just moved");
      check(p.liftedCards(g, d).contains(Tactician.INFANTRY_FORWARD_LEADER.name()), "the IFL card is lifted in the hand");
      String hint = I18n.t("ui.panel.iflStill", I18n.text().tactician(Tactician.INFANTRY_FORWARD_LEADER), I18n.piece(g, unit));
      check(p.promptText.getText().contains(hint), "the prompt says IFL can still be played on it (" + p.promptText.getText() + ")");
      // 3. played from the hand: a click on the card, or the card dragged onto the unit
      boolean played;
      if (drag) { Point2D c = b.centre(unit.hex); played = p.dropTactician(Tactician.INFANTRY_FORWARD_LEADER, new Point((int) c.getX(), (int) c.getY())); drags++; }
      else played = p.inPlaceClick(g, g.decision(), Tactician.INFANTRY_FORWARD_LEADER);
      check(played && unit.tac == Tactician.INFANTRY_FORWARD_LEADER, (drag ? "dragged onto the unit" : "clicked in the hand") + ": IFL is played on it");
      check(b.selected != null && b.selected == unit.id, "the unit is picked up again");
      Map<Hex, Integer> on = g.reachable(unit);
      check(!on.isEmpty(), "its onward hexes are shown");
      Hex h2 = null; for (Map.Entry<Hex, Integer> e : on.entrySet()) if (e.getValue() == 2 && g.board.terrain(e.getKey()) == Terrain.CLEAR) h2 = e.getKey();
      if (h2 == null) continue;
      // 4. one hex more, then battle
      b.click(h2, ev(b, h2)); b.commitPending(); b.selected = null;
      check(unit.hex.equals(h2) && unit.moved == 2, "one hex more: 2 in all (" + unit.hex + ", " + unit.moved + ")");
      check(!unit.noBattle && (Boolean) call(g, "battleAllowedAfterMove", new Class<?>[] { Piece.class }, unit), "it may still battle");
      d = g.decision();
      while (d.kind == Decision.Kind.RESPOND && d.options.contains("GARRISON")) { p.act(new Action(Action.Type.RESPOND, "NONE")); d = g.decision(); }
      p.act(new Action(Action.Type.MOVES_DONE)); d = g.decision();
      List<Hex> t = Combat.targets(g, unit);
      if (d.kind == Decision.Kind.COMBAT && !t.isEmpty()) {
        check(d.pieces.contains(unit.id), "it is offered a battle");
        p.act(new Action(Action.Type.ATTACK, String.valueOf(unit.id), t.get(0).toString()));
        check(unit.battled, "it battles");
        battles++;
      }
    }
    check(done >= Math.min(want, 2) && drags > 0, "cases played (" + done + ", " + drags + " by dragging, " + battles + " battles)");
    check(battles > 0, "a unit moved on with IFL and battled (" + battles + ")");
    System.out.println(fail == 0 ? "IflScreenCheck ALL OK (" + pass + "; " + done + " games, " + battles + " battles)" : "IflScreenCheck FAILURES: " + fail);
    System.exit(fail > 0 ? 1 : 0);
  }
}

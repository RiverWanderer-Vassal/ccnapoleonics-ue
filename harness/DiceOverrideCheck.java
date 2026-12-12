// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
public final class DiceOverrideCheck {
  public static void main(String[] a) throws Exception {
    int ok = 0, bad = 0;
    for (String text : Scenario.builtIn()) {
      Game g0; try { g0 = new Game(Scenario.parse(text), new Random(3)); g0.start(Collections.emptySet()); } catch (RuntimeException e) { continue; }
      Decision d0 = g0.decision(); if (d0 == null || d0.kind != Kind.PLAY_CARD) continue;
      boolean done = false;
      for (Card cd : new ArrayList<>(d0.cards)) {
        if (done) break;
        Game g = Game.replay(g0.scenario, g0.encodedHistory(), new Random(3));
        try { g.apply(new Action(Action.Type.PLAY_CARD, cd.name()));
          while (g.decision() != null && g.decision().kind == Kind.ORDER) { Decision d = g.decision(); if (d.pieces.isEmpty()) break; boolean any=false; for (int id : d.pieces) { Piece p=g.piece(id); if (!p.ordered && !p.isLeader()) { g.apply(new Action(Action.Type.ORDER, String.valueOf(id))); any=true; break; } } if (!any || g.decision().kind != Kind.ORDER) break; }
          if (g.decision().kind == Kind.ORDER) g.apply(new Action(Action.Type.ORDERS_DONE));
          if (g.decision().kind == Kind.MOVE) g.apply(new Action(Action.Type.MOVES_DONE));
        } catch (RuntimeException e) { continue; }
        Decision d = g.decision(); if (d == null || d.kind != Kind.COMBAT) continue;
        for (int id : d.pieces) {
          Piece u = g.piece(id); if (u.isLeader()) continue;
          java.util.List<Board.Hex> ts = Combat.targets(g, u); if (ts.isEmpty()) continue;
          Board.Hex th = ts.get(0); Piece tp = g.unitAt(th); if (tp == null) continue;
          java.lang.reflect.Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
          Standalone st = k.newInstance(g); GamePanel p = new GamePanel(st);
          java.lang.reflect.Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(st, p);
          BoardCanvas bc = p.board(); bc.setSize(1440, 900); bc.layoutView(); p.refresh();
          int h0 = g.historySize();
          bc.selected = id;
          Point q = DragMoveCheck.screen(bc, th); long t = System.currentTimeMillis();
          int mask = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
          bc.click(th, new MouseEvent(bc, MouseEvent.MOUSE_RELEASED, t, mask, q.x, q.y, 1, false, MouseEvent.BUTTON1));
          boolean dialog = p.manualCombat != null, noRoll = st.game().historySize() == h0;
          System.out.println((dialog && noRoll ? "ok   " : "FAIL ") + g.scenario.code + " " + I18n.piece(g, u) + " -> " + I18n.piece(g, tp) + " dialog " + dialog + " noRuleRoll " + noRoll);
          if (dialog && noRoll) ok++; else bad++;
          if (p.manualCombat != null) p.manualCombat.dispose();
          done = true; break;
        }
      }
      if (ok + bad >= 8) break;
    }
    System.out.println("CHECK dice override: " + (ok + bad) + " cases, " + bad + " failed");
    System.exit(0);
  }
}

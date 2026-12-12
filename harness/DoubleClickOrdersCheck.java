// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import java.awt.event.MouseEvent;
import java.util.*;

/** Mark, 15 Nov 2026: a double-click on a unit while ordering ends the orders even with fewer than the card's maximum
 *  ordered (Fire and Hold), going on to movement, or straight to combat when nothing moves. Every card that reaches
 *  ordering in Base Game openings: play it, double-click one unit, see what comes next.
 *    java -cp "build/mod:$V/*:out" ccnue.ui.DoubleClickOrdersCheck */
public final class DoubleClickOrdersCheck {
  public static void main(String[] a) throws Exception {
    java.lang.reflect.Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    Map<String, String> seen = new TreeMap<>(); int fails = 0;
    List<String> scens = Scenario.builtIn();
    for (int seed = 1; seed <= 30; seed++) for (String text : scens) {
      Game g0; try { g0 = new Game(Scenario.parse(text), new Random(seed)); g0.start(Collections.emptySet()); } catch (RuntimeException e) { continue; }
      Decision d0 = g0.decision(); if (d0 == null || d0.kind != Kind.PLAY_CARD) continue;
      for (Card cd : new ArrayList<>(d0.cards)) {
        if (seen.containsKey(cd.name())) continue;
        Game g = Game.replay(g0.scenario, g0.encodedHistory(), new Random(seed));
        try { g.apply(new Action(Action.Type.PLAY_CARD, cd.name())); } catch (RuntimeException e) { continue; }
        Decision d = g.decision(); if (d == null || d.kind != Kind.ORDER) continue;
        Piece u = null; for (int id : d.pieces) { Piece x = g.piece(id); if (!x.isLeader()) { u = x; break; } }
        if (u == null) continue;
        java.lang.reflect.Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
        Standalone s = k.newInstance(g); GamePanel p = new GamePanel(s);
        java.lang.reflect.Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(s, p);
        BoardCanvas bc = p.board(); bc.setSize(1100, 760); bc.layoutView();
        java.awt.geom.Point2D c = bc.centre(u.hex);
        int px = (int) (c.getX() * bc.scale + bc.ox), py = (int) (c.getY() * bc.scale + bc.oy);
        int before = g.historySize(), max = d.max;
        MouseEvent e = new MouseEvent(bc, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, px, py, 2, false, MouseEvent.BUTTON1);
        bc.skipToNextPhase(g, d, u.hex, e);
        Decision nd = g.decision();
        boolean ok = nd != null && nd.kind != Kind.ORDER && g.historySize() > before;
        if (!ok) fails++;
        seen.put(cd.name(), (ok ? "ok   " : "FAIL ") + "max " + max + ", after the double-click: " + (nd == null ? null : nd.kind) + " (" + (g.historySize() - before) + " steps)");
      }
    }
    for (Map.Entry<String, String> x : seen.entrySet()) System.out.println(x.getKey() + ": " + x.getValue());
    System.out.println("CHECK cards " + seen.size() + ", double-click did not end the orders: " + fails);
    System.exit(0);
  }
}

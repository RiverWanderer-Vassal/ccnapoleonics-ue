// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import java.util.*;
import javax.swing.SwingUtilities;

/** Full auto (Quick setup, 0.1.229): with every order of the card given, the ordering ends by itself; not with the
 *  option off, not with an order left, and not again after an Undo back to that step.
 *    xvfb-run -a java -cp "build/mod:$V/*:out" ccnue.ui.AutoEndOrdersCheck */
public final class AutoEndOrdersCheck {
  static Standalone s; static GamePanel p;
  public static void main(String[] a) throws Exception {
    java.lang.reflect.Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    int ok = 0, bad = 0, cases = 0;
    for (int seed = 1; seed <= 8; seed++) for (boolean on : new boolean[] { true, false }) {
      ViewOptions.setQuiet(ViewOptions.Opt.AUTO_END_ORDERS, on);
      Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(seed)); g.start(Collections.emptySet());
      Decision d = g.decision(); Card cd = null;
      for (Card c : d.cards) if (c.name().startsWith("PROBE") || c.name().startsWith("ATTACK") || c.name().startsWith("ASSAULT")) { cd = c; break; }
      if (cd == null) continue;
      g.apply(new Action(Action.Type.PLAY_CARD, cd.name()));
      if (g.decision() == null || g.decision().kind != Kind.ORDER) continue;
      final Game g0 = g;
      SwingUtilities.invokeAndWait(() -> { try { java.lang.reflect.Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
        s = k.newInstance(g0); p = new GamePanel(s); s.panel = p; p.board().setSize(1100, 760); p.board().layoutView(); p.refresh(); } catch (Exception e) { throw new RuntimeException(e); } });
      // give the orders one at a time; before the last, nothing may end by itself
      boolean early = false;
      while (s.game().decision().kind == Kind.ORDER && s.game().decision().max > 0) {
        Decision dd = s.game().decision(); Integer id = null;
        for (int x : dd.pieces) { Piece u = s.game().piece(x); if (!u.ordered && !u.isLeader()) { id = x; break; } }
        if (id == null) break;
        final int fid = id; SwingUtilities.invokeAndWait(() -> p.act(new Action(Action.Type.ORDER, String.valueOf(fid))));
        Thread.sleep(1600); pump();
        if (s.game().decision().kind != Kind.ORDER && s.game().decision().max > 0) early = true;
      }
      Thread.sleep(1600); pump();
      Kind after = s.game().decision() == null ? null : s.game().decision().kind;
      boolean ended = after != Kind.ORDER;
      String note = cd + (on ? " on" : " off") + ": after the last order " + after;
      boolean good = !early && ended == on;
      if (on && ended) {   // Undo back to the orders: it stays there
        SwingUtilities.invokeAndWait(() -> s.requestUndo()); Thread.sleep(1800); pump();
        Kind u = s.game().decision().kind; note += "; after Undo " + u; if (u != Kind.ORDER) good = false;
      }
      cases++; if (good) ok++; else bad++;
      System.out.println((good ? "ok   " : "FAIL ") + "seed " + seed + " " + note);
    }
    System.out.println("CHECK cases " + cases + ", failures " + bad);
    System.exit(0);
  }
  static void pump() throws Exception { for (int i = 0; i < 3; i++) SwingUtilities.invokeAndWait(() -> { if (p != null) p.refresh(); }); }
}

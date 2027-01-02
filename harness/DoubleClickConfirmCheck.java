// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import java.awt.event.MouseEvent;
import java.util.*;

/** Mark, 19 Dec 2026 (Quick setup, Assisted dropped): "I'm not sure I want a mode where double click ends the phase
 *  irrevocably", then "have it wherever double click ends a phase but with a confirmation prompt". In random games, at
 *  every ordering, movement and Tactician-window decision, double-clicks each unit of the side to act:
 *  - "Next phase" (Full auto): a phase end that rolls dice or draws a card asks first; Cancel leaves the game as it was,
 *    OK goes on; an undoable phase end never asks.
 *  - "Next phase (if undoable)" (Standard): never asks, and never takes an irrevocable step (ending the orders aside).
 *    java -cp "build/mod:$V/*:out" ccnue.ui.DoubleClickConfirmCheck [games] [from]
 *  Each double-click builds a board of its own whose timers keep it alive: run one game per process (games 1, from 0..11;
 *  2 Jan 2027: 12 games in one process ran out of memory). */
public final class DoubleClickConfirmCheck {
  static int asked;
  public static void main(String[] a) throws Exception {
    // on Swing's thread, as every click of a player's is: run from the main thread, each board's prompt was laid out there
    // while its own timers laid it out on Swing's thread too, and the two together ran a button's size round in a loop
    // (StackOverflowError; the check itself, not the module)
    Throwable[] err = new Throwable[1];
    javax.swing.SwingUtilities.invokeAndWait(() -> { try { run(a); } catch (Throwable t) { err[0] = t; } });
    if (err[0] != null) { err[0].printStackTrace(); System.exit(2); }
  }
  static void run(String[] a) throws Exception {
    java.lang.reflect.Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    int games = a.length > 0 ? Integer.parseInt(a[0]) : 12;
    int tried = 0, askedCancel = 0, askedOk = 0, silent = 0, fails = 0, played = 0;
    List<String> scens = Scenario.builtIn();
    Random pick = new Random(19122026L);
    int from = a.length > 1 ? Integer.parseInt(a[1]) : 0;
    for (int s0 = 0; s0 < from; s0++) pick.nextInt(scens.size());
    for (int gi = from; gi < from + games; gi++) {
      String text = scens.get(pick.nextInt(scens.size()));
      Game g0; try { g0 = new Game(Scenario.parse(text), new Random(gi)); g0.start(Collections.emptySet()); } catch (RuntimeException e) { continue; }
      played++;
      Random r = new Random(gi * 31L + 7);
      for (int step = 0; step < 400 && g0.winner() == null; step++) {
        Decision d = g0.decision(); if (d == null) break;
        if ((d.kind == Kind.ORDER || d.kind == Kind.MOVE || d.kind == Kind.RESPOND) && step % 3 == 0) {
          List<Piece> own = new ArrayList<>(); for (Piece p : g0.pieces()) if (!p.gone && p.hex != null && p.side == d.side && !p.isLeader()) own.add(p);
          Collections.shuffle(own, r);
          for (Piece u : own.subList(0, Math.min(3, own.size()))) {
            for (String mode : new String[] { "ALWAYS", "UNDOABLE" }) for (boolean ok : mode.equals("ALWAYS") ? new boolean[] { false, true } : new boolean[] { true }) {
              Game g = Game.replay(g0.scenario, g0.encodedHistory(), new Random(gi));
              int before = g.historySize();
              ViewOptions.setDoubleClick(mode, false);
              asked = 0; BoardCanvas.irrevocableAnswer = () -> { asked++; return ok; };
              BoardCanvas bc = board(g);
              java.awt.geom.Point2D c = bc.centre(u.hex);
              MouseEvent e = new MouseEvent(bc, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, (int) (c.getX() * bc.scale + bc.ox), (int) (c.getY() * bc.scale + bc.oy), 2, false, MouseEvent.BUTTON1);
              try { bc.skipToNextPhase(g, g.decision(), u.hex, e); }
              catch (java.awt.IllegalComponentStateException ex) { /* the new phase's click opened a menu, which needs a window on screen */ }
              catch (RuntimeException ex) { fails++; System.out.println("FAIL threw " + ex); continue; }
              tried++;
              Game now = bc.c.game();
              boolean moved = now.historySize() > before, revealed = moved && now.revealedSince(before);
              boolean endOrders = d.kind == Kind.ORDER;
              if (mode.equals("UNDOABLE")) {
                if (asked > 0 || (revealed && !endOrders)) { fails++; System.out.println("FAIL undoable asked " + asked + " / revealed " + revealed + " at " + d.kind); }
              } else if (asked > 0) {
                if (!ok && now.historySize() != before) { fails++; System.out.println("FAIL Cancel changed the game at " + d.kind); }
                if (ok && !revealed) { fails++; System.out.println("FAIL OK went on without a reveal at " + d.kind); }
                if (ok) askedOk++; else askedCancel++;
              } else {
                if (revealed && !endOrders) { fails++; System.out.println("FAIL irrevocable step without asking at " + d.kind); }
                if (moved) silent++;
              }
            }
          }
        }
        try { RandomPlayer.step(g0, r); } catch (RuntimeException ex) { break; }
      }
    }
    BoardCanvas.irrevocableAnswer = null;
    System.out.println("CHECK games " + played + ", double-clicks " + tried + ", asked and cancelled " + askedCancel + ", asked and went on " + askedOk + ", undoable phase ends without asking " + silent + ", failures " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }
  static BoardCanvas board(Game g) throws Exception {
    java.lang.reflect.Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel p = new GamePanel(s);
    java.lang.reflect.Field f = Standalone.class.getDeclaredField("panel"); f.setAccessible(true); f.set(s, p);
    BoardCanvas bc = p.board(); bc.setSize(1100, 760); bc.layoutView();
    return bc;
  }
}

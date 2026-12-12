// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import java.awt.Point;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.*;

/**
 * Superb Infantry Training, every way of playing it from the screen (Mark, 1 Dec 2026: "Have you bottomed out any issues
 * that prevent or make difficult the playing of SIT?"). Mark v BernaBot, Epic Friedland, French combat of turn 3
 * (harness/fixtures/EPIC15-Friedland-26120101.hist, step 212): French Light Infantry 4 and 6 and Line Infantry 12 have
 * moved and may fire; the French hold one Superb Infantry Training. Clicks go through the battlefield and the hand as a
 * player's do; the in-place window answers itself on the event thread, as on screen.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/SitClickCheck.java
 *   xvfb-run java -cp "build/mod:$V/*" ccnue.ui.SitClickCheck
 */
public final class SitClickCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static final String SIT = "TAC:SUPERB_INFANTRY_TRAINING:";
  static final Tactician T = Tactician.SUPERB_INFANTRY_TRAINING;
  static List<String> hist = new ArrayList<>(); static Scenario sc;
  static final int K = 212;
  static Game at(int k) { return Game.replay(sc, hist.subList(0, k)); }
  static String last(Game g, int n) { List<String> h = g.encodedHistory(); List<String> r = new ArrayList<>(); for (String x : h.subList(Math.max(0, h.size() - n), h.size())) r.add(x.split("\\|~SL")[0]); return String.join(" / ", r); }
  static String added(Game g) { return last(g, g.historySize() - K); }
  /** Runs on the event thread, then lets what it queued (the window's own answer) run too. */
  static void ui(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); SwingUtilities.invokeAndWait(() -> { }); SwingUtilities.invokeAndWait(() -> { }); }
  static <X> X get(java.util.function.Supplier<X> s) throws Exception { AtomicReference<X> a = new AtomicReference<>(); SwingUtilities.invokeAndWait(() -> a.set(s.get())); return a.get(); }

  public static void main(String[] a) throws Exception {
    try { run(); } catch (Exception e) { e.printStackTrace(); fails++; }
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static void run() throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    for (String l : Files.readAllLines(Paths.get("harness/fixtures/EPIC15-Friedland-26120101.hist"), StandardCharsets.UTF_8)) if (!l.startsWith("#") && !l.isEmpty()) hist.add(l);
    for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("EPIC15")) sc = Scenario.parse(t);
    Game g = at(K); Decision d = g.decision();
    check(d.kind == Kind.COMBAT && g.tacInPlace(d.side, g.piece(4)).contains(SIT + "4"), "French combat: Light Infantry 4 may take the card (" + g.tacInPlace(d.side, g.piece(4)) + ")");
    Board.Hex tgt = Board.parse("14,3");

    // 1. the unit, then the card, then the target
    { Game x = at(K); Panelled p = new Panelled(x);
      p.unit(4);
      check(Integer.valueOf(4).equals(p.b.selected), "1. a click on 4 picks it to fire");
      check(get(() -> p.s.panel.liftedCards(x, x.decision()).contains(T.name())), "   the card lifts in the hand for it");
      p.card();
      check((SIT + "4").equals(p.s.panel.armed.get(4)), "   a click on the card sets it on 4: " + p.s.panel.flashText);
      p.hex(tgt);
      check(added(x).startsWith("ATTACK|4|14,3 / RESPOND|" + SIT + "4"), "   a click on the target fires with it: " + added(x));
      check(x.piece(4).tac == T, "   4 fires with the card on it (dice not halved)");
    }
    // 2. the card, then the unit, then the target (the order the card's "?" gives)
    { Game x = at(K); Panelled p = new Panelled(x);
      p.card();
      Set<Integer> lit = get(() -> p.s.panel.pickUnits());
      check(lit.containsAll(Arrays.asList(4, 6, 12)), "2. a click on the card lights the units it can go on: " + lit);
      p.unit(4);
      check((SIT + "4").equals(p.s.panel.armed.get(4)), "   a click on 4 sets it there");
      check(Integer.valueOf(4).equals(p.b.selected), "   and picks 4 to fire (selected " + p.b.selected + ")");
      p.hex(tgt);
      check(added(x).startsWith("ATTACK|4|14,3 / RESPOND|" + SIT + "4"), "   a click on the target fires with it: " + added(x));
    }
    // 3. the card not set: the fire's window passes by itself (the card was offered in the hand all along)
    { Game x = at(K); Panelled p = new Panelled(x);
      p.unit(4); p.hex(tgt);
      check(added(x).startsWith("ATTACK|4|14,3 / RESPOND|PASS"), "3. fired without setting it: " + added(x));
    }
    // 4. set on 4, then 12 picked instead: the card goes back to the hand, and 12 may take it
    { Game x = at(K); Panelled p = new Panelled(x);
      p.unit(4); p.card(); p.unit(12);
      check(p.s.panel.armed.isEmpty() && Integer.valueOf(12).equals(p.b.selected), "4. set on 4, then 12 picked: back in the hand (" + p.s.panel.armed + ")");
      p.card();
      check((SIT + "12").equals(p.s.panel.armed.get(12)), "   and set on 12 with a click");
    }
    // 5. set, then clicked again: taken back
    { Game x = at(K); Panelled p = new Panelled(x);
      p.unit(4); p.card(); p.card();
      check(p.s.panel.armed.isEmpty(), "5. the card clicked again: taken back (" + p.s.panel.armed + ")");
    }
    // 6. the card, then a unit it cannot go on (1: next to the enemy, melee only): nothing set, and why
    { Game x = at(K); Panelled p = new Panelled(x);
      p.card(); p.unit(1);
      String said = p.s.panel.flashText == null ? "" : p.s.panel.flashText;
      check(p.s.panel.armed.isEmpty() && said.contains("next to an enemy"), "6. the card, then 1 (next to the enemy): not set, and why: " + said);
    }
    // 7. set and fired, then the fire undone: the card back in the hand, to be set again
    { Game x = at(K); Panelled p = new Panelled(x);
      p.unit(4); p.card(); p.hex(tgt);
      ui(() -> { for (int i = 0; i < 10 && p.s.game().historySize() > K; i++) p.s.requestUndo(); p.s.panel.refresh(); });
      Game y = p.s.game();
      check(y.historySize() == K && p.s.panel.armed.isEmpty() && y.tacticianHand(y.decision().side).contains(T), "7. undone: the card is back in the hand (" + y.historySize() + ", " + p.s.panel.armed + ")");
      p.unit(4); p.card(); p.hex(tgt); y = p.s.game();
      check(added(y).startsWith("ATTACK|4|14,3 / RESPOND|" + SIT + "4"), "   and plays again: " + added(y));
    }
    // 8. the die on the target shows the unhalved count while the card waits on the unit
    { Game x = at(K); Panelled p = new Panelled(x);
      p.unit(4);
      int before = Combat.previewDice(x, x.piece(4), tgt, null);
      p.card();
      int with = get(() -> { Piece a = x.piece(4); a.tac = T; try { return Combat.previewDice(x, a, tgt, null); } finally { a.tac = null; } });
      check(with > before, "8. the target's die: " + before + " without the card, " + with + " with it");
    }
  }
  static String lastLog(Game g, String has) { List<String> l = g.log(); for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).contains(has)) return l.get(i); return "-"; }

  static final class Panelled {
    Standalone s; BoardCanvas b; Game g() { return s.game(); }
    Panelled(Game g) throws Exception {
      SwingUtilities.invokeAndWait(() -> {
        s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
        s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh(); b = s.panel.board;
      });
    }
    /** A click at the middle of a hex, as on screen (the small card set on a unit sits in its corner). */
    void hex(Board.Hex h) throws Exception {
      ui(() -> { Point2D c = b.centre(h); Point2D sp = b.toScreen(c.getX(), c.getY()); Point q = new Point((int) sp.getX(), (int) sp.getY());
        b.click(h, new MouseEvent(b, MouseEvent.MOUSE_CLICKED, 0, 0, q.x, q.y, 1, false)); s.panel.refresh(); });
    }
    void unit(int id) throws Exception { hex(g().piece(id).hex); }
    /** As HandBar's click on the card: in place first, else played. */
    void card() throws Exception { ui(() -> { Game g = g(); Decision d = g.decision(); if (!s.panel.inPlaceClick(g, d, T)) s.panel.playTactician(d, T); s.panel.refresh(); }); }
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import ccue.engine.Side;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.util.*;

/**
 * Clicks that move on to the next step (BoardCanvas.fullOrdersClick, enemyClick, moveDice; Mark, 26 Nov 2026), flat and
 * tilted, in games played at random to an order with every order given:
 *  - an unordered unit, then an ordered one: the order swapped; the unordered unit twice: nothing changed;
 *  - an ordered unit: movement, with that unit picked up;
 *  - a unit moved into range: dice on its targets, and a click on a die finds the target's hex;
 *  - an enemy clicked with units still to move: they are outlined and nothing else happens; again: movement ends, combat.
 * Under xvfb: bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/ClickThroughCheck.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.ClickThroughCheck [codes...]
 */
public final class ClickThroughCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("  FAIL " + what); } }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    for (ViewOptions.Opt o : ViewOptions.Opt.values()) { String v = System.getProperty("ccnue." + o.name()); if (v != null) ViewOptions.setQuiet(o, Boolean.parseBoolean(v)); }   // e.g. -Dccnue.LABELS=true, -Dccnue.V5=true
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    List<String> codes = a.length > 0 ? Arrays.asList(a) : Arrays.asList("B001", "B002", "B003", "B004", "B005", "B006");
    int swaps = 0, starts = 0, dice = 0, still = 0, battles = 0;
    for (String code : codes) for (int seed = 1; seed <= 6; seed++) for (boolean tilt : new boolean[] { false, true }) {
      ViewOptions.setQuiet(ViewOptions.Opt.TILT, tilt);
      Game g = new Game(Scenario.parse(texts.get(code)), new Random(seed)); g.start();
      Random r = new Random(seed * 31);
      // to an order of two or more, with every order given
      boolean found = false;
      for (int step = 0; step < 4000 && g.phase() != Game.Phase.OVER && !found; step++) {
        Decision d = g.decision(); if (d == null) break;
        if (d.kind == Decision.Kind.ORDER && d.max >= 2 && step > 3) {
          for (int k = 0; k < 20 && !BoardCanvas.ordersFull(g, g.decision()); k++) {
            Decision dd = g.decision(); Integer pick = null;
            for (int id : dd.pieces) if (!g.piece(id).ordered && !g.piece(id).isLeader()) { pick = id; break; }
            if (pick == null) break;
            try { g.apply(new Action(Action.Type.ORDER, String.valueOf(pick))); } catch (RuntimeException ex) { break; }
          }
          Decision dd = g.decision();
          int ordered = 0; for (Piece p : g.pieces()) if (p.ordered && !p.isLeader() && p.side == dd.side) ordered++;
          if (dd.kind == Decision.Kind.ORDER && BoardCanvas.ordersFull(g, dd) && ordered >= 2) { found = true; break; }
        }
        RandomPlayer.step(g, r);
      }
      if (!found) continue;
      Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1;
      GamePanel p = s.panel; p.refresh(); p.setSize(1440, 875); Standalone.layout(p);
      BoardCanvas b = p.board; b.userZoom = 1; b.panX = b.panY = 0; b.layoutView();
      String tag = code + "/" + seed + (tilt ? " tilt" : " flat");
      Decision d = b.g().decision(); Side side = d.side;
      // 1. the swap
      Piece un = null, ord = null;
      for (Piece q : b.g().pieces()) {
        if (q.gone || q.hex == null || q.isLeader() || q.side != side) continue;
        if (!q.ordered && un == null && swapWorks(b.g(), q)) un = q;
        if (q.ordered && !q.viaLeadership && ord == null && !BoardCanvas.staysOrdered(b.g(), q)) ord = q;
      }
      if (un != null && ord != null) {
        int h0 = b.g().historySize();
        click(b, un.hex); check(b.orderSwap != null && b.orderSwap == un.id, tag + ": swap waiting");
        click(b, un.hex); check(b.orderSwap == null && b.g().historySize() == h0, tag + ": the same unit again keeps the orders");
        click(b, un.hex); click(b, ord.hex);
        check(b.g().piece(un.id).ordered && !b.g().piece(ord.id).ordered, tag + ": order swapped from " + ord.id + " to " + un.id);
        swaps++;
      }
      // 2. an ordered unit: movement, picked up
      d = b.g().decision();
      Piece mover = null;
      for (Piece q : b.g().pieces()) if (q.ordered && !q.isLeader() && q.side == side && q.hex != null && !b.g().unitAt(q.hex).inSquare()) { mover = q; break; }
      if (mover == null || d.kind != Decision.Kind.ORDER) continue;
      click(b, mover.hex);
      d = b.g().decision();
      if (d == null || d.kind != Decision.Kind.MOVE) { check(d != null && d.kind != Decision.Kind.ORDER, tag + ": ordered unit clicked: movement (or straight to combat), got " + (d == null ? null : d.kind)); continue; }
      check(d.pieces.contains(mover.id) ? Objects.equals(b.selected, mover.id) : true, tag + ": the unit clicked is picked up");
      starts++;
      // 3. a unit moved into range: dice; a click on the die
      Hex enemyHex = null; Integer movedId = null;
      outer:
      for (int id : d.pieces) {
        Piece q = b.g().piece(id); if (q.isLeader()) continue;
        for (Hex to : b.g().reachable(q).keySet()) {
          Game t = b.g().quickCopy();
          try { t.apply(new Action(Action.Type.MOVE, String.valueOf(id), to.toString())); t.apply(new Action(Action.Type.MOVES_DONE)); } catch (RuntimeException ex) { continue; }
          if (t.decision() == null || t.decision().kind != Decision.Kind.COMBAT || !t.decision().pieces.contains(id)) continue;
          List<Hex> ts = Combat.targets(t, t.piece(id)); if (ts.isEmpty()) continue;
          try { b.g().apply(new Action(Action.Type.MOVE, String.valueOf(id), to.toString())); } catch (RuntimeException ex) { continue; }
          movedId = id; enemyHex = ts.get(0); break outer;
        }
      }
      if (movedId == null) continue;
      b.selected = null; b.pendingId = null; b.pendingHex = null; b.moveDiceKey = null;
      Map<Hex, Integer> md = b.moveDice();
      check(md.containsKey(enemyHex), tag + ": dice on " + enemyHex + " after the move (got " + md.keySet() + ")");
      if (md.containsKey(enemyHex)) {
        Point2D c0 = b.centre(enemyHex);
        // the die's screen area: every pixel near the hex whose die lookup finds it; then the die's centre among them
        Point2D sc = b.toScreen(c0.getX(), c0.getY()); int hits = 0;
        for (int dx = -90; dx <= 90; dx += 3) for (int dy = -120; dy <= 40; dy += 3)
          if (enemyHex.equals(b.dieHexAt(new java.awt.Point((int) sc.getX() + dx, (int) sc.getY() + dy)))) hits++;
        check(hits > 20, tag + ": the die on " + enemyHex + " can be clicked (" + hits + " points)");
        dice++;
      }
      // 4. the enemy clicked
      boolean others = false;
      for (int id : b.g().decision().pieces) { Piece q = b.g().piece(id); if (!q.isLeader() && q.moved == 0 && id != movedId) others = true; }
      int h1 = b.g().historySize();
      click(b, enemyHex);
      if (!b.stillToMove.isEmpty()) {
        check(b.g().historySize() == h1 && b.g().decision().kind == Decision.Kind.MOVE, tag + ": units still to move: nothing else happens");
        still++;
        click(b, enemyHex);
      } else check(true, "");
      Decision nd = b.g().decision();
      if (nd != null && nd.kind == Decision.Kind.MOVE) {
        Game t = b.g().quickCopy(); t.apply(new Action(Action.Type.MOVES_DONE));
        System.out.println("  enemy unit " + b.g().unitAt(enemyHex) + " leader " + b.g().leaderAt(enemyHex) + "; after MOVES_DONE " + (t.decision() == null ? null : t.decision().kind + " " + t.decision().side + " " + t.decision().msg) + "; still " + b.stillToMove);
      }
      check(b.g().historySize() > h1 && (nd == null || nd.kind != Decision.Kind.MOVE), tag + ": movement ended by the click on the enemy (" + (nd == null ? null : nd.kind) + ", others unmoved " + others + ")");
      if (nd != null && nd.kind != Decision.Kind.MOVE) battles++;
      System.out.println(tag + " ok");
    }
    System.out.printf("swaps %d, movement starts %d, move dice %d, still-to-move %d, battles %d; checks %d, failures %d%n", swaps, starts, dice, still, battles, checks, fails);
    System.out.println(fails == 0 && starts > 0 ? "ALL OK" : "FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
  static boolean swapWorks(Game g, Piece p) {
    for (Piece q : g.pieces()) {
      if (!q.ordered || q.side != p.side || q.isLeader() || BoardCanvas.staysOrdered(g, q)) continue;
      try { Game t = g.quickCopy(); t.apply(new Action(Action.Type.UNORDER, String.valueOf(q.id))); t.apply(new Action(Action.Type.ORDER, String.valueOf(p.id))); return t.piece(p.id).ordered; } catch (RuntimeException ex) { return false; }
    }
    return false;
  }
  static void click(BoardCanvas b, Hex h) {
    Point2D c = b.centre(h); Point2D sp = b.toScreen(c.getX(), c.getY());
    b.click(h, new MouseEvent(b, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, (int) sp.getX(), (int) sp.getY(), 1, false, MouseEvent.BUTTON1));
  }
}

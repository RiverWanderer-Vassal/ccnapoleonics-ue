// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Action;
import java.awt.event.MouseEvent;
import java.util.*;
import javax.swing.*;

/**
 * A unit ordered by Leader Bonus Orders, clicked on the map (Mark's Eylau game, 11 Nov 2026, [t1.2.25]: under Fire and
 * Hold a click on the Heavy Cavalry ordered by LBO sent UNORDER and took its order back, so it could not move). With
 * FIX_1111C the engine keeps it ordered; on screen a click on it picks it up to move and never sends UNORDER, the hover
 * says it stays ordered. A game begun before FIX_1111C behaves as before (the click takes the order back).
 * The battlefield is Fix1111cTest's: French Line Infantry in range of the Russians, Murat on Heavy Cavalry behind.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/LboClickSetup.java harness/LboClickCheck.java
 *   java -Djava.awt.headless=true -cp "build/mod:$V/*" ccnue.ui.LboClickCheck
 */
public final class LboClickCheck {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }

  public static void main(String[] a) throws Exception {
    SwingUtilities.invokeAndWait(() -> { try { Standalone.setArt(System.getProperty("ccnue.art", "art")); run(false); run(true); } catch (Exception e) { e.printStackTrace(); fails++; } });
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }

  static Game game(boolean old) { return LboClickSetup.game(old); }
  static MouseEvent click(JComponent on) { return new MouseEvent(on, MouseEvent.MOUSE_CLICKED, 0, 0, 10, 10, 1, false); }

  static void run(boolean old) throws Exception {
    String tag = old ? "[game before FIX_1111C] " : "[FIX_1111C] ";
    Game g = game(old);
    Piece hc = g.unitAt(Board.hex(5, 8)), ln = g.unitAt(Board.hex(6, 6));
    g.apply(new Action(Action.Type.PLAY_CARD, "FIRE_AND_HOLD"));
    g.apply(new Action(Action.Type.RESPOND, "TAC:LEADER_BONUS_ORDERS:" + hc.id));
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.setSize(1440, 875); Standalone.layout(s.panel); s.panel.refresh();
    BoardCanvas b = s.panel.board;
    check(g.decision().kind == Kind.ORDER && hc.ordered && hc.extraOrder, tag + "Fire and Hold, then Leader Bonus Orders on the Heavy Cavalry: ordered");
    int before = g.historySize();
    b.click(hc.hex, click(b));   // the click that, in Mark's game, sent UNORDER
    if (old) {
      Game g0 = s.game(); boolean un = false; for (int i = before; i < g0.historySize(); i++) if (g0.encodedHistory().get(i).startsWith("UNORDER")) un = true;
      check(!un && g0.piece(hc.id).ordered, tag + "the click picks it up too, never an UNORDER (Mark, 2 Jan 2027; the right-click menu takes orders back)");
      return;
    }
    // (Mark, 2 Jan 2027, core OrderedClick: a click on any ordered unit picks it up, ending the ordering; Back gives the
    // card's orders back. Before, this click only named the unit to pick up when the ordering ended.)
    Game g1 = s.game(); boolean unordered = false; for (int i = before; i < g1.historySize(); i++) if (g1.encodedHistory().get(i).startsWith("UNORDER")) unordered = true;
    check(!unordered && g1.piece(hc.id).ordered, tag + "the click sends no UNORDER: still ordered");
    check(g1.decision() != null && g1.decision().kind == Kind.MOVE && b.selected != null && b.selected == hc.id, tag + "the click picks it up for the moves (ordering ended)");
    // (Back after a pick-up: OrderedClickCheck; this game is set up by hand and cannot be replayed)
    before = g.historySize();
    String hover = b.hoverHtml(hc.hex, true);
    check(hover.contains(I18n.t("ui.board.hover.orderedStays")), tag + "the hover says it stays ordered");
    check(!I18n.t("ui.panel.lboStays", "x").startsWith("ui.") && !I18n.t("ui.panel.lboTip").startsWith("ui."), tag + "the prompt's words");
    b.toggleOrder(hc);   // any other way to its order, too
    check(hc.ordered && g.historySize() == before, tag + "never an UNORDER for it");
    // the moves (the ordering ended with the click): the Heavy Cavalry is picked up and moves
    for (int i = 0; i < 20 && g.decision() != null && g.decision().kind != Kind.MOVE; i++) {
      Decision d = g.decision();
      if (d.options.contains("PASS")) g.apply(new Action(Action.Type.RESPOND, "PASS")); else if (d.options.contains("NONE")) g.apply(new Action(Action.Type.RESPOND, "NONE")); else break;
    }
    s.panel.refresh();
    Decision d = g.decision();
    check(d.kind == Kind.MOVE && d.pieces.contains(hc.id), tag + "the moves: the LBO unit may move under Fire and Hold");
    check(b.selected != null && b.selected == hc.id, tag + "the unit clicked during the orders is picked up to move");
    Board.Hex to = null; for (Board.Hex h : g.reachable(hc).keySet()) if (!h.equals(hc.hex)) { to = h; break; }
    Board.Hex from = hc.hex;
    b.click(to, click(b)); b.commitPending();
    check(to != null && to.equals(hc.hex) && !from.equals(hc.hex), tag + "and it moves (" + from + " to " + hc.hex + ")");
  }
}

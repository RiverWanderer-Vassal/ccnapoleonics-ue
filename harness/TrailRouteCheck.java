// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import java.nio.file.*;
import java.util.*;

/**
 * Movement trails are traced hex by hex (vassal-module-issues #206, Mark 29 Dec 2026: "You are not tracing the movement
 * trail hex by hex"; core standard "Moves along a legal route"). Replays a game's actions (one encoded action a line, as
 * a report's "Actions (N, for replay)" list gives them) and, after every action, for every piece that has moved this
 * turn, checks the trail the board draws (BoardCanvas.trailHexes: the hover trail and the movement arrows) runs from
 * where the piece started the turn to where it is through adjacent hexes only, and, for a move just made, through as
 * many hexes as the move counted. Before the fix every trail was one straight line from start to end.
 *   java -cp "build/mod:$V/*:out" ccnue.ui.TrailRouteCheck <scenario code, e.g. WO02> <actions file>
 */
public final class TrailRouteCheck {
  public static void main(String[] a) throws Exception {
    java.io.InputStream in = TrailRouteCheck.class.getResourceAsStream("/ccnue/scenarios/" + a[0] + ".txt");
    if (in == null) throw new IllegalArgumentException("no scenario " + a[0]);
    Scenario s = Scenario.parse(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
    List<String> acts = new ArrayList<>();
    for (String l : Files.readAllLines(Paths.get(a[1]))) if (!l.trim().isEmpty()) acts.add(l.trim());
    Game g = new Game(s, new Random(0));
    Map<Integer, Hex> start = new HashMap<>(); int turn = -1, checked = 0, longer = 0, bad = 0;
    for (int i = 0; i < acts.size(); i++) {
      if (g.turn() != turn) { turn = g.turn(); start.clear(); for (Piece p : g.pieces()) if (!p.gone && p.hex != null) start.put(p.id, p.hex); }
      g.applyRecorded(Action.decode(acts.get(i)));
      if (g.turn() != turn) continue;   // the turn ended with this action: the next one starts afresh
      for (Piece p : g.pieces()) {
        Hex from = start.get(p.id);
        if (p.gone || p.hex == null || from == null || from.equals(p.hex) || g.offBoard(p.hex)) continue;
        List<Hex> way = BoardCanvas.trailHexes(g, p, from, p.hex);
        String why = null;
        if (!way.get(0).equals(from) || !way.get(way.size() - 1).equals(p.hex)) why = "does not run from its start to where it is";
        for (int k = 1; why == null && k < way.size(); k++) if (!way.get(k).equals(way.get(k - 1)) && !g.board.adjacent(way.get(k - 1), way.get(k))) why = "jumps " + way.get(k - 1) + " to " + way.get(k);
        List<Hex> took = g.routes.get(p.id);
        if (why == null && took != null && took.get(0).equals(from) && took.get(took.size() - 1).equals(p.hex) && way.size() - 1 != p.moved && !p.isLeader() && p.moved > 0 && took.size() - 1 == p.moved) why = "has " + (way.size() - 1) + " steps for a move of " + p.moved;
        checked++;
        if (way.size() - 1 > Board.distance(from, p.hex)) longer++;
        if (why != null) { bad++; System.out.println("BAD step " + (i + 1) + ": " + p + " trail " + way + " " + why); }
      }
    }
    System.out.println("trails checked: " + checked + ", longer than the straight line: " + longer + ", bad: " + bad);
    System.out.println(bad == 0 ? "ALL OK" : "FAILED");
    if (bad > 0) System.exit(1);
  }
}

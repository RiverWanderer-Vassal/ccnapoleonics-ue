// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.util.*;

/** Rules OFF tools (MANUAL_TOOLS, Mark, 17 Nov 2026): a piece eliminated onto the enemy's Banner track and brought back
 *  off it (the banner with it), a unit moved without its Leader, markers and counters by hand; the game replays
 *  identically. Prints ALL OK. */
public final class RulesOffTest {
  static int fail;
  static void check(boolean ok, String what) { if (!ok) { fail++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static void ov(Game g, Side by, String... a) {
    List<String> l = new ArrayList<>(); l.add(by.name()); l.addAll(Arrays.asList(a)); l.add("test"); g.apply(new Action(Action.Type.OVERRIDE, l.toArray(new String[0]))); }
  public static void main(String[] args) {
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(5)); g.start(); Random r = new Random(5);
    for (int i = 0; i < 30; i++) RandomPlayer.step(g, r);
    check(g.option(Game.MANUAL_TOOLS), "new games have the Rules OFF tools");
    Side s = g.active();
    ov(g, s, "MANUAL", s.name(), "1");
    // a unit with a Leader: moved alone, the Leader stays
    Piece u = null, l = null;
    for (Piece p : g.pieces()) if (!p.gone && p.isLeader() && p.hex != null && g.unitAt(p.hex) != null) { l = p; u = g.unitAt(p.hex); break; }
    Board.Hex empty = null; for (Board.Hex h : g.board.allHexes()) if (g.unitAt(h) == null && g.leaderAt(h) == null && !g.impassable(h, u)) { empty = h; break; }
    Board.Hex lh = l.hex;
    ov(g, u.side, "PLACE", String.valueOf(u.id), empty.toString(), "ALONE");
    check(u.hex.equals(empty) && l.hex.equals(lh), "PLACE … ALONE: the unit goes, its Leader stays");
    // eliminated onto the enemy's track, then brought back off it
    Side en = u.side.other();
    int b0 = g.banners(en), t0 = g.bannerTrack(en).size();
    ov(g, u.side, "ELIM", String.valueOf(u.id));
    check(u.gone && g.banners(en) == b0 + 1 && g.bannerTrack(en).size() == t0 + 1 && g.bannerTrack(en).get(t0).pieceId == u.id, "ELIM: gone, a banner to the enemy with the unit's block on the track");
    ov(g, u.side, "RECALL", String.valueOf(u.id), empty.toString(), "2");
    check(!u.gone && u.hex.equals(empty) && u.blocks == 2 && g.banners(en) == b0 && g.bannerTrack(en).size() == t0, "RECALL: back on the hex, its banner taken off the track");
    // a piece simply removed (no banner) brought back: no banner taken
    ov(g, u.side, "REMOVE", String.valueOf(u.id));
    ov(g, u.side, "RECALL", String.valueOf(u.id), empty.toString(), "3");
    check(!u.gone && g.banners(en) == b0, "RECALL of a piece removed without a banner: the banners stay");
    // markers and counters
    ov(g, u.side, "MARKER", "ELAN", String.valueOf(u.id), "1");
    check(u.elanBonus, "MARKER ELAN on");
    ov(g, u.side, "MARKER", "PAPER", String.valueOf(u.id), "1");
    check(u.paperMarker, "MARKER PAPER on");
    ov(g, u.side, "MARKER", "FW", empty.toString(), "1", u.side.name());
    check(g.board.hasFieldWorks(empty), "MARKER FW on");
    ov(g, u.side, "MARKER", "FW", empty.toString(), "0");
    check(!g.board.hasFieldWorks(empty), "MARKER FW off");
    ov(g, u.side, "MARKER", "IRONWILL", s.name(), "2");
    ov(g, u.side, "MARKER", "GUERRILLA", s.name(), "1");
    check(g.ironWill(s) == 2 && g.guerrilla(s) == 1, "MARKER IRONWILL and GUERRILLA");
    ov(g, u.side, "MARKER", "IRONWILL", s.name(), "-5");
    check(g.ironWill(s) == 0, "counters never below 0");
    ov(g, s, "MANUAL", s.name(), "0");
    Game h = Game.replay(g.scenario, g.encodedHistory());
    check(h.log().equals(g.log()), "replays identically");
    System.out.println(fail == 0 ? "RulesOffTest ALL OK" : "RulesOffTest FAILED " + fail);
  }
}

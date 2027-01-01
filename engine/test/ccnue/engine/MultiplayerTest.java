// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;

import ccnue.engine.Board.Flank;
import java.util.*;

/** EPIC with 4, 6 and 8 players: random games finish, replay identically, and the seats act as the rules say. */
public class MultiplayerTest {
  public static void main(String[] a) {
    String text = null; for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals("EPIC01")) text = t;
    int bad = 0;
    for (int players : new int[] { 4, 6, 8 }) {
      int teamAtt = 0, teamShared = 0, games = 0, assigns = 0, seatActs = 0, tacSeatPlays = 0, extras = 0, marches = 0, inits = 0, mrSeats = 0, ldrDetach = 0, sqOffered = 0;
      for (long seed = 1; seed <= 25; seed++) {
        Game g = new Game(Scenario.parse(text), new Random(seed));
        Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90", "PLAYERS:" + players));
        if (players == 6 && seed % 2 == 0) o.add("CICSEC:LEFT");
        if (seed % 3 == 0) o.add("MARCH_SQUARE");
        g.start(o);
        Random r = new Random(seed);
        for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER; i++) {
          Decision d = g.decision();
          if (d.kind == Decision.Kind.ASSIGN) assigns++;
          String seat = g.seatNow();
          if (!"CIC".equals(seat) && !"ANY".equals(seat)) seatActs++;
          if ((d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT) && g.seatOrder().size() > 1 && !"ANY".equals(seat)) { bad++; System.out.println("seat " + seat + " in " + d.kind); }
          // 6 and 8 players: a Tactic card orders only in its holder's section
          if (players >= 6 && d.kind == Decision.Kind.ORDER && g.epicSeat != null && g.epicIdx >= 0 && !g.effective.section && !g.effective.isTakeCommand()) {
            Flank f = Epic.sectionOfSeat(g, g.epicSeat[g.epicIdx]);
            if (f != null) for (int id : d.pieces) { Piece p = g.piece(id); if (!p.ordered && p.hex != null && !g.board.flanks(p.hex, p.side).contains(f)) { bad++; if (bad < 4) System.out.println("tactic " + g.effective + " held by " + g.epicSeat[g.epicIdx] + " offers " + p.label() + " at " + p.hex + " " + g.board.flanks(p.hex, p.side) + " epicSec " + Arrays.toString(g.epicSec) + " leader " + g.tcLeader); break; } }
          }
          // private Tactician hands: every card option names its seat, which holds the card and commands the piece's section
          if (players >= 6 && d.kind == Decision.Kind.RESPOND) for (String op : d.options) {
            if (op.startsWith("SEAT:")) { extras++; continue; }
            if (!(op.startsWith("TAC:") || op.startsWith("DEFAULT:"))) continue;
            int at = op.indexOf('@');
            if (at < 0) { bad++; System.out.println("no seat on " + op); continue; }
            String st = op.substring(at + 1), base = op.substring(0, at); String[] f = base.split(":");
            if (!g.seatHoldsTac(d.side, Tactician.valueOf(f[1]), st)) { bad++; System.out.println(st + " does not hold " + f[1]); }
            if (players == 8 && st.equals("CIC")) { bad++; System.out.println("8 players: the CIC plays " + op); }
            Piece on = f.length > 2 ? g.piece(Integer.parseInt(f[2])) : (d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0)));
            if (on != null && !g.tacSeatsFor(d.side, on).contains(st)) { bad++; if (bad < 8) System.out.println(op + " outside the seat's section: " + on.label() + " at " + on.hex); }
            tacSeatPlays++;
          }
          if (players >= 6 && i == 0 && g.history.size() <= 2) for (Side sd : Side.values()) if (players == 8 && !g.tacticianHand(sd, "CIC").isEmpty()) { bad++; System.out.println("8 players: the CIC holds Tactician cards"); }
          if (d.kind == Decision.Kind.SELECT_PIECE && "prompt.marchMove".equals(d.msg.key)) for (int id : d.pieces) {
            Piece p = g.piece(id);
            if (p.isLeader() && g.unitAt(p.hex) != null) ldrDetach++;
            if (p.inSquare()) { sqOffered++; if (!g.option("MARCH_SQUARE")) { bad++; System.out.println("square unit offered March Move: " + p); } }
            if (g.adjacentToEnemy(p.hex, p.side)) { bad++; System.out.println("March Move offered next to the enemy: " + p); }
          }
          if (d.kind == Decision.Kind.COMBAT) for (int id : d.pieces) if (g.piece(id).march) { bad++; System.out.println("March Move unit may battle: " + g.piece(id)); }
          if (d.kind == Decision.Kind.MOVE) for (Piece p : g.pieces) if (p.march && p.moved > 0 && g.adjacentToEnemy(p.hex, p.side)) { bad++; System.out.println("March Move unit next to the enemy: " + p); }
          // team play (Mark, 22 Nov 2026; core standards "Who controls a unit in team play"): an attacker stays its
          // ordering general's through its combat; the section's own general is always near; shared hexes have two
          if (players >= 6) for (Piece p : g.pieces) {
            if (p.hex == null) continue;
            String by = g.orderedBy(p), ps = g.seatOfPiece(p);
            if (by != null && (p.battled || g.attacking(p))) { teamAtt++; if (!ps.equals(by)) { bad++; if (bad < 8) System.out.println("attacker " + p.label() + " ordered by " + by + " now " + ps); } }
            Flank sf = Epic.sectionOfSeat(g, ps);
            if (by == null && sf != null && !g.sectionNear(ps, p.hex, p.side)) { bad++; if (bad < 8) System.out.println(ps + " not near its own " + p.label() + " at " + p.hex); }
            if (g.board.flanks(p.hex, p.side).size() > 1) teamShared++;
          }
          RandomPlayer.step(g, r);
        }
        for (String line : g.log()) { if (line.contains("to March Move")) marches++; if (line.contains("rolls for initiative")) inits++; if (line.contains("pre-battle Mother Russia roll:") && line.contains("'s")) mrSeats++; }
        // March Move units never battled, nor stood next to the enemy after moving (checked on the final position too)
        Game copy = Game.replay(g.scenario, g.encodedHistory());
        if (!copy.log().equals(g.log())) { bad++; System.out.println(players + " players: replay differs, seed " + seed); }
        games++; System.out.flush();
      }
      System.out.println(players + " players: games " + games + ", hand-outs " + assigns + ", decisions by a commander other than the CIC " + seatActs + ", Tactician options checked " + tacSeatPlays + ", left-over hand-out choices " + extras + ", March Move orders " + marches + ", initiative rolls " + inits + ", commanders' Mother Russia rolls " + mrSeats + ", attached Leaders offered March Move " + ldrDetach + ", squares offered (optional rule) " + sqOffered);
      if (ldrDetach == 0) bad++;
      if (players >= 6 && mrSeats == 0) bad++;
      if (marches == 0 || (players >= 6 && inits == 0)) bad++;
      if (players >= 6 && tacSeatPlays == 0) bad++;
      if (assigns == 0 || seatActs == 0) bad++;
      if (players >= 6) { System.out.println(players + " players: team play: attackers kept by their ordering general " + teamAtt + ", pieces on shared hexes seen " + teamShared); if (teamAtt == 0 || teamShared == 0) bad++; }
    }
    bad += visits(text);
    System.out.println("multiplayer: problems " + bad);
    if (bad > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }

  /** Commander's Guide: the CIC's one visit a turn (SETTING|side|VISIT|seat), to a commander of his, on his own turn. */
  static int visits(String text) {
    int bad = 0;
    for (boolean hist : new boolean[] { false, true }) {
      Game g = new Game(Scenario.parse(text), new Random(7));
      Set<String> o = new HashSet<>(Arrays.asList("DECK:GMT90", "PLAYERS:6", "CICSEC:LEFT"));
      if (hist) o.add(Game.HISTORICAL_COMMAND);
      g.start(o);
      Side on = g.active(), off = on.other();
      if (!g.visitSeats().equals(Arrays.asList("C", "R"))) { bad++; System.out.println("visit seats " + g.visitSeats()); }
      if (!g.log().toString().contains("Team play for 6 players")) { bad++; System.out.println("no team-play log line"); }
      if (!bad(g, new Action(Action.Type.SETTING, off.name(), "VISIT", "C"))) { bad++; System.out.println("the side not on turn rode out"); }
      if (!bad(g, new Action(Action.Type.SETTING, on.name(), "VISIT", "CIC"))) { bad++; System.out.println("the CIC visited himself"); }
      boolean ok = !bad(g, new Action(Action.Type.SETTING, on.name(), "VISIT", "R"));
      if (ok == hist) { bad++; System.out.println(hist ? "visit under historical command" : "visit refused"); }
      if (!hist) {
        if (!g.visitedThisTurn(on)) { bad++; System.out.println("visit not recorded"); }
        if (!bad(g, new Action(Action.Type.SETTING, on.name(), "VISIT", "C"))) { bad++; System.out.println("two visits a turn"); }
        Game copy = Game.replay(g.scenario, g.encodedHistory());
        if (!copy.visitedThisTurn(on) || !copy.log().equals(g.log())) { bad++; System.out.println("visit not replayed"); }
      }
    }
    System.out.println("visits: problems " + bad);
    return bad;
  }
  static boolean bad(Game g, Action a) { try { g.apply(a); return false; } catch (RuntimeException e) { return true; } }
}

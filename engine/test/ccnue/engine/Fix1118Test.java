// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccue.engine.Msg;
import ccue.engine.Side;
import java.util.*;

/**
 * The function-test fixes of 18 Nov 2026 (project doc claude/ccn-ue-function-tests-2026-11-18.md), each new-games-only
 * with older games replaying as they were:
 * <ol>
 * <li>CFR_ONE_LEADER (Mark: "the unit cannot be brought forward into that hex. CFR does not allow a unit to be separated
 *     from an attached leader"): a reserve unit with its own Leader is not offered a hex where another friendly Leader
 *     stands; a unit without one still is.</li>
 * <li>The Command card count (Manual's return check): constant over whole games (a card in play with a twin in the
 *     discards, the Scout draw, Epic and Grand Battle cards in play), and Manual begun mid-turn ends cleanly.</li>
 * <li>OWN_STRENGTH: Göhrde's and SS01's 4-block units pass Manual's return check and may be set to 4 in Manual.</li>
 * <li>TC_CHOICE (Mark: "the module should not automatically transfer the order to the leader - unless there is no other
 *     possible unit to order"): after an un-order in a Take Command the Leader takes the order only when no other unit
 *     could; and a copy of the game (the computer's look-ahead) accepts what the game accepts.</li>
 * </ol>
 * Run: java -cp &lt;classes&gt; ccnue.engine.Fix1118Test (ALL OK).
 */
public final class Fix1118Test {
  static int fails, checks;
  static void check(boolean ok, String what) { checks++; if (!ok) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what); }
  static String text(String code) { for (String t : Scenario.builtIn()) if (Scenario.parse(t).code.equals(code)) return t; throw new IllegalArgumentException(code); }
  static Game game(String code, long seed, String... opts) { return gameWithout(code, seed, null, opts); }
  /** A game begun without one of the new options (as an older module began it): it stays without it through replays. */
  static Game gameWithout(String code, long seed, String without, String... opts) {
    Game g = new Game(Scenario.parse(text(code)), new Random(seed));
    Action st = Game.startAction(new TreeSet<>(Arrays.asList(opts))); if (without != null) st.args.remove(without);
    g.apply(st); return g;
  }
  static void toCardPlay(Game g, Random r) { for (int i = 0; i < 200 && g.decision().kind != Decision.Kind.PLAY_CARD; i++) RandomPlayer.step(g, r); }

  public static void main(String[] a) {
    cfr();
    cardCount();
    ownStrength();
    tcChoice();
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    if (fails > 0) System.exit(1);
  }

  // ------------------------------------------------------------------ 1. Call Forward Reserves and attached Leaders

  static void cfr() {
    for (String code : new String[] { "B001", "B003", "B004", "R201" }) for (boolean on : new boolean[] { true, false }) {
      Game g = gameWithout(code, 1, on ? null : Game.CFR_ONE_LEADER, "DECK:GMT90");
      toCardPlay(g, new Random(1));
      Side s = g.active(); Piece u = null, rider = null, lone = null; Hex spot = null;
      List<Piece> leaders = new ArrayList<>(); for (Piece p : g.own(s)) if (p.isLeader() && !p.gone && p.hex != null) leaders.add(p);
      for (Piece p : g.own(s)) {
        if (p.isLeader() || p.gone || p.hex == null || p.hex.r != g.board.baselineRow(s) || g.leaderAt(p.hex) != null || leaders.size() < 2) continue;
        for (Hex h : g.board.allHexes()) {
          if (h.equals(p.hex) || g.unitAt(h) != null || g.leaderAt(h) != null || Board.distance(h, p.hex) > 3) continue;
          EnumSet<Board.Section> x = g.board.screenSections(h); x.retainAll(g.board.screenSections(p.hex)); if (x.isEmpty()) continue;
          u = p; spot = h; break;
        }
        if (u != null) break;
      }
      if (u == null) { check(false, code + ": a baseline unit and a free hex for the test"); continue; }
      rider = leaders.get(0); lone = leaders.get(1);
      lone.hex = spot;
      boolean alone = Tactics.reserveHexes(g, u).contains(spot);
      rider.hex = u.hex;
      boolean withLeader = Tactics.reserveHexes(g, u).contains(spot);
      check(alone, code + (on ? "" : " (older game)") + ": a reserve unit without a Leader may join " + lone.name + " at " + spot);
      check(withLeader == !on, code + (on ? ": a reserve unit with its Leader is not offered " : " (older game): as before, offered ") + "the hex where " + lone.name + " stands");
    }
  }

  // ------------------------------------------------------------------ 2. the Command card count

  static void cardCount() {
    int games = 0, changes = 0;
    for (String t : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(t);
      if (!sc.code.matches("B00[1-6]|R20[1-3]|EPIC0[1-3]|GB01")) continue;
      List<String[]> cfg = new ArrayList<>(Arrays.asList(new String[] {}, new String[] { "DECK:GMT90" }));
      if (sc.code.startsWith("EPIC") || sc.code.startsWith("GB")) { cfg.add(new String[] { "PLAYERS:4" }); cfg.add(new String[] { "PLAYERS:2", "GBP:MCG" }); }
      for (String[] o : cfg) {
        Game g = game(sc.code, ++games, o); Random r = new Random(games); int c0 = g.commandCardsCounted();
        for (int i = 0; i < 1200 && g.phase() != Game.Phase.OVER; i++) {
          try { g.apply(RandomPlayer.choose(g, r)); } catch (IllegalArgumentException e) { continue; }
          if (g.commandCardsCounted() != c0 && changes++ < 3) System.out.println("     " + sc.code + " " + Arrays.toString(o) + " step " + i + ": " + c0 + " -> " + g.commandCardsCounted());
        }
      }
    }
    check(changes == 0, "Command cards counted: the same at every step of " + games + " games (" + changes + " changes)");
    // Manual begun mid-turn under a card with a twin already discarded; back to the rules at the next card play
    for (String code : new String[] { "B001", "B004" }) {
      boolean found = false;
      for (long seed = 1; seed <= 20 && !found; seed++) {
        Game g = game(code, seed); Random r = new Random(seed);
        for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER; i++) {
          Decision d = g.decision();
          if (d.kind == Decision.Kind.MOVE && g.played != null && g.discard.contains(g.played)) { found = true; break; }
          try { g.apply(RandomPlayer.choose(g, r)); } catch (IllegalArgumentException e) { }
        }
        if (!found) continue;
        Side s = g.active();
        g.apply(new Action(Action.Type.OVERRIDE, s.name(), "MANUAL", s.name(), "1", "fix a move"));
        for (int j = 0; j < 500 && g.decision().kind != Decision.Kind.PLAY_CARD; j++) { try { g.apply(RandomPlayer.choose(g, r)); } catch (IllegalArgumentException e) { } }
        List<Msg> rc = g.returnCheck();
        check(rc.isEmpty(), code + ": Manual from the move phase under " + g.lastPlayed.get(s) + " (a twin in the discards) to the next card play: back to the rules" + (rc.isEmpty() ? "" : " (" + Text.EN.render(g, rc.get(0)) + ")"));
      }
      check(found, code + ": a card in play with a twin in the discards found");
    }
  }

  // ------------------------------------------------------------------ 3. units stronger than their type

  static void ownStrength() {
    for (String code : new String[] { "M504", "SS01" }) for (boolean on : new boolean[] { true, false }) {
      Game g = gameWithout(code, 1, on ? null : Game.OWN_STRENGTH);
      toCardPlay(g, new Random(1));
      Piece over = null; for (Piece p : g.pieces()) if (!p.isLeader() && !p.gone && p.hex != null && p.blocks > p.type.blocks) over = p;
      if (over == null) { check(false, code + ": a 4-block unit"); continue; }
      Side s = over.side;
      g.apply(new Action(Action.Type.OVERRIDE, s.name(), "MANUAL", s.name(), "1", "test"));
      boolean set; try { g.apply(new Action(Action.Type.OVERRIDE, s.name(), "BLOCKS", String.valueOf(over.id), "4", "x")); set = true; } catch (IllegalArgumentException e) { set = false; }
      boolean five; try { g.apply(new Action(Action.Type.OVERRIDE, s.name(), "BLOCKS", String.valueOf(over.id), "5", "x")); five = true; } catch (IllegalArgumentException e) { five = false; }
      String what = code + (on ? "" : " (older game)") + ": " + Text.EN.render(g, Msg.of("x", Msg.p(over))).replace("x", "").trim() + " " + over.type.code + " (" + over.blocks + " blocks)";
      check(g.returnCheck().isEmpty(), what + ": passes Manual's return check" + (on ? "" : " (a check only: older games too)"));
      check(set == on && !five, what + (on ? ": may be set to 4 in Manual, not 5" : ": as before, may not be set to 4"));
    }
  }

  // ------------------------------------------------------------------ 4. Take Command: the order back to the Leader

  static void tcChoice() {
    int unorders = 0, toLeader = 0, wrongly = 0, left = 0, copyCases = 0, copyDiffs = 0, old = 0;
    for (String t : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(t); if (!"Base Game".equals(sc.collection)) continue;
      for (long seed = 1; seed <= 6; seed++) for (boolean on : new boolean[] { true, false }) {
        Game g = gameWithout(sc.code, seed, on ? null : Game.TC_CHOICE, seed % 2 == 0 ? "DECK:GMT75" : "DECK:GMT90");
        Random r = new Random(seed);
        for (int i = 0; i < 3000 && g.phase() != Game.Phase.OVER; i++) {
          Decision d = g.decision();
          Action act = RandomPlayer.choose(g, r);
          Integer taken = null;
          if (d.kind == Decision.Kind.ORDER && g.effective != null && g.effective.isTakeCommand() && r.nextInt(3) == 0) {
            List<Integer> od = new ArrayList<>(); for (Piece p : g.own(d.side)) if (p.ordered && !p.gone && !p.isLeader() && p.orderCard == null && !p.extraOrder) od.add(p.id);
            if (!od.isEmpty()) { taken = od.get(r.nextInt(od.size())); act = new Action(Action.Type.UNORDER, String.valueOf(taken)); }
          }
          // a copy accepts and plays on as the game does (tcAutoDetach is copied)
          if (g.tcAutoDetach && d.kind == Decision.Kind.ORDER && act.type == Action.Type.ORDER && GameCopy.copyable(g)) {
            Game c = GameCopy.copy(g, new Random(1)); copyCases++;
            boolean ok1 = true, ok2 = true;
            Game real = Game.replay(g.scenario, g.encodedHistory());
            try { real.apply(act.fresh()); } catch (IllegalArgumentException e) { ok1 = false; }
            try { c.apply(act.fresh()); } catch (IllegalArgumentException e) { ok2 = false; }
            if (ok1 != ok2 || (ok1 && !String.valueOf(real.decision()).equals(String.valueOf(c.decision())))) { if (copyDiffs++ < 3) System.out.println("     " + sc.code + " seed " + seed + " step " + i + " " + act.encode() + " real " + ok1 + " copy " + ok2 + "\n       real " + real.decision() + "\n       copy " + c.decision()); }
          }
          boolean before = g.tcAutoDetach;
          try { g.apply(act); } catch (IllegalArgumentException e) { continue; }
          if (taken == null) continue;
          unorders++;
          // could another unit (not the one just un-ordered) take the order?
          boolean other = false;
          for (Piece q : g.own(g.active())) if (q.id != taken && !q.isLeader() && !q.ordered && !q.gone && q.hex != null && Orders.canAdd(g, q)) other = true;
          if (!before && g.tcAutoDetach) { if (!on) old++; else { toLeader++; if (other) wrongly++; } }
          else if (on && !before && other) left++;
        }
      }
    }
    check(toLeader > 0 && wrongly == 0, "TC_CHOICE: the order went to the Leader " + toLeader + " times, each with no other unit to order (" + wrongly + " with one)");
    check(left > 0, "TC_CHOICE: left to the player " + left + " times when another unit could be ordered (" + unorders + " un-orders)");
    check(old > 0, "older games: the order still goes to the Leader as before (" + old + " times)");
    check(copyCases > 0 && copyDiffs == 0, "a copy of the game accepts what the game accepts after the order went to the Leader (" + copyCases + " cases, " + copyDiffs + " differ)");
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;

import ccnue.engine.Decision.Kind;
import java.util.*;

/** Catch-up (Mark, 3 Nov 2026): the last turn completed under its own card, then Resume re-runs the start-of-turn checks. */
public final class CatchUpTest {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else { fail++; System.out.println("FAIL: " + what); } }

  static Action override(Side s, String op, String... args) {
    List<String> a = new ArrayList<>(); a.add(s.name()); a.add(op); a.addAll(Arrays.asList(args)); a.add("test");
    return new Action(Action.Type.OVERRIDE, a.toArray(new String[0]));
  }

  public static void main(String[] args) {
    int tried = 0, played = 0, newOrders = 0;
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text);
      for (long seed = 1; seed <= 6; seed++) {
        Game g = new Game(sc, new Random(seed)); g.start();
        Random r = new Random(seed * 7);
        int target = 3 + r.nextInt(8), steps = 0;
        // play until the start of a later turn, with the other side's card not yet played
        while (steps++ < 4000 && g.phase() != Game.Phase.OVER && !(g.turn >= target && g.catchUpAvailable())) RandomPlayer.step(g, r);
        if (!g.catchUpAvailable()) continue;
        tried++;
        Side x = g.lastTurn.side, y = g.active();
        int turn = g.turn; Map<Side, Integer> ban = new EnumMap<>(Side.class); for (Side s : Side.values()) ban.put(s, g.banners(s));
        Card card = g.lastTurn.played;
        // 1. catch up and resume at once: nothing changes but the log
        Game a = Game.replay(sc, g.encodedHistory());
        a.apply(override(x, "CATCHUP"));
        // with nothing left to do it ends at once (and play is back with the other side)
        if (a.catchingUp()) {
          check(a.active() == x, "catch-up starts for " + x + " " + sc.code + "/" + seed);
          check(a.played == card, "the last turn's card applies " + sc.code + "/" + seed);
          check(!a.catchUpAvailable(), "no second catch-up while one is running");
        }
        Decision d = a.decision();
        for (int id : d.pieces) {
          Piece p = a.piece(id);
          if (d.kind == Kind.MOVE) check(p.moved == 0, "a piece that moved does not move again: " + p + " " + sc.code + "/" + seed);
          if (d.kind == Kind.COMBAT) check(!p.battled, "a unit that battled does not battle again: " + p);
          if (d.kind == Kind.ORDER) check(!a.catchUpLocked.contains(id), "an ordered piece is not offered again: " + p);
        }
        if (d.kind == Kind.ORDER) newOrders++;
        while (a.catchingUp() && a.decision().kind == Kind.RESPOND) a.apply(new Action(Action.Type.RESPOND, "PASS"));
        if (a.catchingUp()) a.apply(override(x, "RESUME"));
        check(!a.catchingUp() && a.active() == y && a.turn == turn, "resume returns to " + y + "'s turn " + sc.code + "/" + seed);
        check(a.phase() == Game.Phase.OVER || a.decision().kind == Kind.PLAY_CARD, "the other side plays its card next");
        for (Side s : Side.values()) check(a.banners(s) == ban.get(s), "banners unchanged by an empty catch-up " + s + " " + sc.code + "/" + seed);
        Game rp = Game.replay(sc, a.encodedHistory());
        check(rp.log.equals(a.log), "replays identically (empty catch-up) " + sc.code + "/" + seed);
        // 2. catch up and play it out at random
        Game b = Game.replay(sc, g.encodedHistory());
        b.apply(override(x, "CATCHUP"));
        int n = 0;
        while (b.catchingUp() && b.phase() != Game.Phase.OVER && n++ < 400) RandomPlayer.step(b, r);
        check(!b.catchingUp() || b.phase() == Game.Phase.OVER, "the catch-up ends " + sc.code + "/" + seed);
        if (b.phase() != Game.Phase.OVER) check(b.active() == y && b.decision().kind == Kind.PLAY_CARD && b.turn == turn, "back to " + y + " after playing it out");
        Game rb = Game.replay(sc, b.encodedHistory());
        check(rb.log.equals(b.log), "replays identically (played out) " + sc.code + "/" + seed);
        // and the game goes on normally
        int m = 0; while (b.phase() != Game.Phase.OVER && m++ < 200) RandomPlayer.step(b, r);
        played++;
        // 3. once the other side has played its card, no catch-up
        Game c = Game.replay(sc, g.encodedHistory());
        if (c.decision().kind == Kind.PLAY_CARD) {
          c.apply(new Action(Action.Type.PLAY_CARD, c.decision().cards.get(0).name()));
          check(c.catchUpSide() != x, "no catch-up for " + x + " after the other side's card");
          if (!c.catchUpAvailable()) {   // (if the card gave no orders, that turn has ended and the window is the other side's)
            boolean refused = false; try { c.apply(override(x, "CATCHUP")); } catch (IllegalArgumentException ex) { refused = true; }
            check(refused, "a typed catch-up is refused after the card");
          }
        }
      }
    }
    System.out.println("catch-up: games " + tried + ", played out " + played + ", with new orders offered " + newOrders);
    tacticianRecord();
    System.out.println("catch-up: passed " + pass + ", failed " + fail);
    if (fail > 0) System.exit(1);
    System.out.println("ALL OK");   // (tools/tests.txt: test-all.sh needs it)
  }

  /**
   * #177 (Mark, 10 Nov 2026): a Tactician card played on a unit or Leader is recorded for the turn, and the record lasts to
   * the end of the catch-up: a catch-up starts with the pieces' cards as the turn ended (so no second card goes on them
   * and their hover still names the card), and the record is gone once the next turn starts. GMT deck games.
   */
  static void tacticianRecord() {
    int seen = 0, seenRunning = 0;
    for (String code : new String[] { "B001", "B003", "R203", "A302" }) {
      Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals(code)) sc = q; }
      if (sc == null) continue;
      for (long seed = 1; seed <= 12; seed++) {
        Game g = new Game(sc, new Random(seed)); g.start(new HashSet<>(Arrays.asList("DECK:GMT90")));
        Random r = new Random(seed * 13);
        int steps = 0;
        while (steps++ < 6000 && g.phase() != Game.Phase.OVER && !(g.catchUpAvailable() && !g.lastTurn.tacOn.isEmpty())) RandomPlayer.step(g, r);
        if (!g.catchUpAvailable() || g.lastTurn.tacOn.isEmpty()) continue;
        seen++;
        Side x = g.lastTurn.side;
        check(g.tacOn.isEmpty() || g.active() != x, "the new turn starts with no cards recorded " + code + "/" + seed);
        Game a = Game.replay(sc, g.encodedHistory());
        a.apply(override(x, "CATCHUP"));
        if (!a.catchingUp()) { check(a.tacOn.isEmpty() || a.active() != x, "a catch-up with nothing to do ends at once, the record cleared " + code + "/" + seed); continue; }
        seenRunning++;
        check(a.tacUsedOn.equals(g.lastTurn.tacUsedOn), "the catch-up keeps the turn's card record " + code + "/" + seed);
        for (Map.Entry<Integer, List<Tactician>> e : g.lastTurn.tacOn.entrySet()) {
          Piece p = a.piece(e.getKey());
          check(a.tacticiansOn(p).equals(e.getValue()), "the hover still names " + e.getValue() + " on " + p + " " + code + "/" + seed);
          if (a.catchingUp() && Tactics.timing2(a) && !p.gone && e.getValue().size() == 1) {
            boolean ownCard = a.tacUsedOn.contains(Tactics.slotKey(p.side, p));
            if (ownCard) check(!Tactics.free(a, p), "no second card of its side on " + p + " in the catch-up " + code + "/" + seed);
          }
        }
        // the catch-up played out: the record still there until it ends, then cleared with the next turn's start
        int n = 0;
        while (a.catchingUp() && a.phase() != Game.Phase.OVER && n++ < 400) {
          for (Integer id : g.lastTurn.tacOn.keySet()) check(!a.tacticiansOn(a.piece(id)).isEmpty(), "the record lasts through the catch-up " + code + "/" + seed);
          RandomPlayer.step(a, r);
        }
        if (!a.catchingUp() && a.phase() != Game.Phase.OVER && a.decision().kind == Kind.PLAY_CARD) check(a.tacOn.isEmpty(), "cleared when the next turn starts " + code + "/" + seed);
        Game rp = Game.replay(sc, a.encodedHistory());
        check(rp.tacOn.equals(a.tacOn), "the record replays identically " + code + "/" + seed);
      }
    }
    System.out.println("catch-up: Tactician card records checked in " + seen + " games (" + seenRunning + " catch-ups with something left to do)");
    check(seenRunning > 0, "some catch-up followed a turn with a Tactician card played on a piece");
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.legacy;

import ccnue.engine.Action;
import ccnue.engine.Board;
import ccnue.engine.Board.Hex;
import ccnue.engine.Card;
import ccnue.engine.Decision;
import ccnue.engine.Game;
import ccnue.engine.Piece;
import ccnue.engine.Scenario;
import ccnue.engine.Tactician;
import ccnue.engine.Types.Face;
import ccue.engine.Side;
import java.io.File;
import java.util.*;

/**
 * A classic CCN v4.2 log read turn by turn as a UE game: the turn reader of the live v4 bridge, phase 1 (Mark, 6 Dec
 * 2026: "Go: phase 1 turn reader"; scope doc https://claude.ai/artifact/5fHBiAjv8AdmDRAedzpwwE).
 * <p>Each turn of the log is played by the UE engine under the rules, steered by what the v4 player did: the card he
 * played, the units he moved (to where the log has them when the fighting starts), each attack he marked with the dice
 * he rolled, the flags he ignored, the retreats, advances and battles back he made, the cards he drew. Only end results
 * are judged (core standard, Mark 30 Nov 2026): any legal way to the log's position will do, and corrections within a
 * phase (a unit dragged and dragged back, a die rolled again) are the players' own, never slips. At the turn's end the
 * UE position is compared with the log's: units, strengths and hands. A turn read with no correction is "clean"; a
 * difference is put right by an override and reported as a Rules note with its reason.
 * <p>Phase 1 runs it over logs already played; the bridge will run the same reading live at each checkpoint (the end of
 * each fight and of each turn).
 */
public final class V4Replay {

  /** What came of reading a log. */
  public static final class Result {
    public String file = "", scenario = "", problem;
    public int turns, clean, corrected, skipped, unread;
    /** Live reading: the log stops inside a turn ("T<n> <side>"), read only as far as the log goes; null otherwise. */
    public String openTurn;
    public int rollsLog, rollsUsed, rollsAside, unloggedDice;
    public final List<String> notes = new ArrayList<>();
    /** Each turn: "T<n> <side>: clean" or the corrections it needed. */
    public final List<String> turnLines = new ArrayList<>();
    public final Map<String, Integer> reasons = new TreeMap<>();
    public Game game;
    /** Each UE piece's v4 counter id (the bridge drives the counters of the game it was given). */
    public final Map<Integer, String> v4ids = new HashMap<>();
    /** Live: a side's Command hand is short at the log's end (draws still to come). */
    public boolean drawsDue;
    /** The log's last step read. */
    public int steps;
    /** The bridge: what the reading waits for ("ue <decision>": the UE player; "v4 <decision>": the v4 player), or null. */
    public String waiting;
    /** Live: the v4 player's attack rolled fewer dice than the rules give and the log has not gone past it: the dice
     *  to ask for in chat ("<roll step>|<unit>|<dice due>|<rolled>|<why>"), null otherwise (Mark, 21 Dec 2026). */
    public String askDice;
    /** The bridge: UE answers taken from the queue. */
    public int queueUsed;
    /** The bridge: the history at the start of the last turn read, the log's step just before it, and the UE answers
     *  taken before it (the next reading goes on from there). */
    public List<String> turnStart; public int turnStartStep, turnStartQueue;
    public String summary() {
      if (problem != null) return file + ": " + problem;
      return String.format("%s [%s]: %d turns, %d clean (%.0f%%), %d corrected, %d skipped, " + unread + " unread; rolls %d/%d used, %d set aside, %d dice not in the log",
          file, scenario, turns, clean, turns == 0 ? 0.0 : 100.0 * clean / turns, corrected, skipped, rollsUsed, rollsLog, rollsAside, unloggedDice);
    }
  }

  // ------------------------------------------------------------------ the log, as turns and fights

  /** A roll of the log. */
  static final class Roll {
    final V4Turns.Ev ev; final Side side; boolean used, check, aside;
    Roll(V4Turns.Ev ev, Side side) { this.ev = ev; this.side = side; }
    @Override public String toString() { return ev.step + " " + side + " " + ev.faces + (check ? " (check)" : ""); }
  }
  /** One attack of the log: from its "attacks from" line to the next attack or the turn's end. */
  static final class Fight {
    V4Turns.Ev attack, target; int from, to; boolean bonus;
    final List<V4Turns.Ev> cas = new ArrayList<>();
    final List<Roll> rolls = new ArrayList<>();
    final List<V4Turns.Ev> evs = new ArrayList<>();
    Roll attackRoll, firstStrike, battleBack; boolean lateBack;
    String defenderTac, attackerTac; int defTacStep, attTacStep; boolean square, guerrilla, retire;
    @Override public String toString() { return "fight@" + from + " " + (attack == null ? "?" : attack.what + " " + attack.hex) + " > " + (target == null ? "?" : target.what + " " + target.hex); }
  }
  /** One player's turn of the log. */
  static final class Turn {
    int number, from, to, endAct, cardStep = -1; Side side; String v4side;
    /** Rejoining: the turn was under way (its card played) when the log began. */
    boolean mid;
    Card card; final List<Object[]> tacs = new ArrayList<>();   // [Side, Tactician] played in the turn
    /** Epic v4: the Courier Rack card, where each card was played (V4Turns.Ev.place) and whether the rack card came first. */
    Card rackCard; String cardPlace, rackPlace; boolean rackFirst;
    final List<Fight> fights = new ArrayList<>();
    final List<Roll> rolls = new ArrayList<>(), preRolls = new ArrayList<>();
    final List<V4Turns.Ev> evs = new ArrayList<>();
    /** The first step of the turn's fighting (or its end): where the units' moves are read. */
    int moveEnd;
  }

  final V4Turns log;
  final Result res = new Result();
  /**
   * Live reading (the bridge, Mark's plan 9 Dec 2026): a log that stops inside a turn is a game still being played, not
   * a turn left unfinished. That turn is read only as far as the log goes: its moves once its first fight is marked (the
   * move phase is over then), its fights up to the last one begun (that one may still be rolling), and nothing is
   * judged at its end, which has not come. Off: the log's last turn is played to its end as a finished log's is.
   */
  boolean live;
  /** The turn being read is the open last turn of a live log; the reading stopped where the log stops. */
  boolean open, stopped;
  /** An open turn: the history's length before the last step applied, and the turn's number then. */
  int lastStep, turnAt;
  /** The bridge: the game's history so far, known up to the log's step knownStep. */
  List<String> known; int knownStep;
  /** The bridge: the UE player's side, whose answers are the UE player's own (queued, never read from the log), and the
   *  queue (an answer the UE player gave for the v4 player, "Answer for them", starts with "*"). */
  Side ueSide; final Deque<String> ueQueue = new ArrayDeque<>();
  /** A live room before the deal, waiting for a side's Mother Russia: the log's units are not set against the game. */
  boolean preBattleWait;
  Side french;
  final List<Turn> turns = new ArrayList<>();
  final Map<String, Integer> ue = new HashMap<>();   // v4 id -> UE piece id
  final Map<Integer, String> v4 = new HashMap<>();
  Game g;

  V4Replay(V4Turns log) { this.log = log; }

  Side sideOf(String v4side) { return v4side == null ? null : "French".equals(v4side) ? french : french.other(); }

  static Card card(String name) {
    if (name != null && name.matches("(?i)counter-?attack \\(.*\\)\\s*")) name = "Counter-attack";   // Epic v4 names the card copied: "Counter-attack (Fire and Hold)"
    String n = CcnLegacy.norm(name);
    for (Card c : Card.values()) if (CcnLegacy.norm(c.title).equals(n)) return c;
    if (n.equals("elan")) return Card.ELAN; if (n.equals("counterattack")) return Card.COUNTER_ATTACK; if (n.equals("givethemthecoldsteel")) return Card.GIVE_THEM_COLD_STEEL;
    for (Card c : Card.values()) if (CcnLegacy.norm(c.title).equals(n + "flank")) return c;
    return null;
  }
  static Tactician tactician(String name) {
    String n = CcnLegacy.norm(name);
    for (Tactician t : Tactician.values()) if (CcnLegacy.norm(t.title).equals(n)) return t;
    return null;
  }

  /** Whether a "plays X" line was a Tactician card (First Strike is both a Command and a Tactician card): the card that
   *  left the hand in that step says. */
  boolean tacPlay(V4Turns.Ev e) {
    for (V4Turns.CardMove c : log.cards) if (c.step == e.step && c.name.equals(e.what) && c.fromHand()) return c.cardType.equals("Tactician");
    return card(e.what) == null && tactician(e.what) != null;
  }
  Card cmdPlay(V4Turns.Ev e) { return e.kind == V4Turns.Kind.PLAY && !tacPlay(e) ? card(e.what) : null; }
  Tactician tacOf(V4Turns.Ev e) { return e.kind == V4Turns.Kind.PLAY && tacPlay(e) ? tactician(e.what) : null; }

  /** The log cut into turns (v4.2 logs mostly have no "*** Side Turn n ***" line: a turn ends at the side's "ends turn"). */
  boolean implicitFirst;
  /** Rejoining (the bridge, the log begun just now from the room's game): the side whose turn was under way then, else null. */
  String midSide;
  void cut() {
    List<V4Turns.Ev> ev = log.events;
    // the turns: from the first Command card played; a side's turn ends at its "ends turn" line (or, where that is missing,
    // at the other side's next Command card that is not a reply such as First Strike, or at a "*** Side Turn n ***" line)
    String sd = null; int s0 = -1;
    List<int[]> spans = new ArrayList<>(); List<String> sides = new ArrayList<>(); List<Integer> numbers = new ArrayList<>();
    Map<String, Integer> count = new HashMap<>(); Map<Integer, Integer> ends = new HashMap<>();
    // the log begins inside the other side's turn (saved and logged from there): its "ends turn" before the first card
    // played starts the log with that turn, its card the one the log shows discarded
    if (midSide != null) {   // rejoining inside a turn: the log opens with the rest of it
      spans.add(new int[] { 1, -1 }); sides.add(midSide); numbers.add(count.merge(midSide, 1, Integer::sum)); implicitFirst = true;
      for (V4Turns.Ev e : ev) { if (cmdPlay(e) != null && cmdPlay(e) != Card.FIRST_STRIKE) break; if (e.kind == V4Turns.Kind.END && midSide.equals(e.side)) { ends.put(0, e.step); break; } }
    }
    else for (V4Turns.Ev e : ev) {
      if (cmdPlay(e) != null && cmdPlay(e) != Card.FIRST_STRIKE) break;
      if (e.kind == V4Turns.Kind.END && e.side != null) {
        boolean card = false; for (V4Turns.Ev x : ev) { if (x.step > e.step) break; if (x.kind == V4Turns.Kind.DISCARD && card(x.what) != null) card = true; }
        if (card) { spans.add(new int[] { 1, -1 }); sides.add(e.side); numbers.add(count.merge(e.side, 1, Integer::sum)); ends.put(0, e.step); implicitFirst = true; }
        break;
      }
    }
    for (V4Turns.Ev e : ev) {
      if (sd == null) {
        if (cmdPlay(e) != null && cmdPlay(e) != Card.FIRST_STRIKE) { sd = e.side; s0 = e.step; if (implicitFirst) spans.get(0)[1] = s0 - 1; }
        continue;
      }
      boolean otherCard = e.side != null && !e.side.equals(sd) && cmdPlay(e) != null && cmdPlay(e) != Card.FIRST_STRIKE && e.step > s0;
      boolean otherTurn = e.kind == V4Turns.Kind.TURN && !e.side.equals(sd) && e.step > s0;
      if (e.kind == V4Turns.Kind.END && sd.equals(e.side) && !ends.containsKey(spans.size())) ends.put(spans.size(), e.step);
      // the turn runs on past its "ends turn" line to the cards drawn after it: up to the other side's card
      if (otherCard || otherTurn) {
        // (Epic v4 writes the next turn's line in the step of the ending turn's draws: that step is still the turn's)
        boolean epicLine = otherTurn && log.epic;
        int end = epicLine ? e.step : e.step - 1;
        // a card played out of turn and taken back into the hand before any die (the players' own correction): no turn;
        // its steps go with the turn of the side whose card follows
        boolean withdrawn = false;
        if (otherCard && spans.isEmpty()) {
          V4Turns.Ev p = null; boolean rolled = false;
          // (a turn its player ended is no withdrawn card, whatever the hand holds: the card drawn at its end may be
          // another copy of the one played, the bridge test 21 Dec 2026)
          for (V4Turns.Ev x : ev) { if (x.step < s0 || x.step > end) continue; if (p == null && sd.equals(x.side) && cmdPlay(x) != null) p = x; if (x.kind == V4Turns.Kind.ROLL || x.kind == V4Turns.Kind.END && sd.equals(x.side)) rolled = true; }
          withdrawn = p != null && !rolled && log.handAt(sd, end).contains("C:" + p.what);
        }
        if (!withdrawn) { spans.add(new int[] { s0, end }); sides.add(sd); numbers.add(count.merge(sd, 1, Integer::sum)); s0 = epicLine ? e.step + 1 : e.step; }
        sd = sd.equals("French") ? "Allies" : "French";
      }
    }
    if (sd == null && midSide != null) spans.get(0)[1] = log.steps;   // nothing after the turn under way yet
    else if (sd == null) return;
    if (sd != null && s0 <= log.steps) { spans.add(new int[] { s0, log.steps }); sides.add(sd); numbers.add(count.merge(sd, 1, Integer::sum)); }
    for (int k = 0; k < spans.size(); k++) {
      Turn t = new Turn(); t.from = spans.get(k)[0]; t.to = spans.get(k)[1]; t.v4side = sides.get(k); t.side = sideOf(t.v4side); t.number = numbers.get(k);
      t.endAct = ends.getOrDefault(k, t.to);
      for (V4Turns.Ev e : ev) if (e.step >= t.from && e.step <= t.to) t.evs.add(e);
      // the card: the first Command card the side played; Tactician cards played are kept in order
      if (k == 0 && midSide != null) t.mid = true;
      else if (k == 0 && implicitFirst) for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.DISCARD && card(e.what) != null) { t.card = card(e.what); break; }
      V4Turns.Ev cardEv = null;
      for (V4Turns.Ev e : t.evs) if (t.v4side.equals(e.side) && cmdPlay(e) != null && e.step <= t.endAct) {
        if (log.epic) {   // Epic v4: a card from the hand and one from the Courier Rack, each to its section
          if (e.rack) { if (t.rackCard == null) { t.rackCard = cmdPlay(e); t.rackPlace = e.place; t.rackFirst = t.card == null; if (t.cardStep < 0) t.cardStep = e.step; } }
          else if (t.card == null) { t.card = cmdPlay(e); t.cardPlace = e.place; cardEv = e; if (t.cardStep < 0) t.cardStep = e.step; }
          continue;
        }
        if (t.card == null) { t.card = cmdPlay(e); cardEv = e; t.cardStep = e.step; continue; }
        // a card taken back into the hand before any die, and another played instead: the one played (a correction
        // within the phase, nothing revealed)
        boolean rolled = false; for (V4Turns.Ev x : t.evs) if (x.step > cardEv.step && x.step < e.step && x.kind == V4Turns.Kind.ROLL) rolled = true;
        if (!rolled && log.handAt(t.v4side, e.step - 1).contains("C:" + cardEv.what)) { t.card = cmdPlay(e); cardEv = e; }
      }
      for (V4Turns.Ev e : t.evs) if (tacOf(e) != null) t.tacs.add(new Object[] { sideOf(e.side), tacOf(e), e.step });
      // rolls and fights
      // a "targets" line whose Target counter was not put down with it: the unit it names, by army, kind and strength
      for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.TARGET && !e.marked && e.what != null) { Hex h = named(e, t); if (h != null) e.hex = h; }
      Fight f = null; boolean check = false; V4Turns.Ev pending = null; int cardRoll = -1;
      Set<String> ownArmies = new HashSet<>(), foeArmies = new HashSet<>();
      for (V4Turns.Unit u : log.units.values()) if (u.army != null) (t.v4side.equals(u.side) ? ownArmies : foeArmies).add(u.army);
      int ssPlay = -1;   // Short Supply played (its Target counter names the unit it sends back: not a fight)
      for (V4Turns.Ev e : t.evs) {
        if (e.step > t.endAct) break;
        if (e.kind == V4Turns.Kind.PLAY && tacOf(e) == Tactician.SHORT_SUPPLY) ssPlay = e.step;
        if (e.kind == V4Turns.Kind.ATTACK) ssPlay = -1;
        if (e.kind == V4Turns.Kind.TARGET && ssPlay >= 0 && e.step - ssPlay <= 6) { ssPlay = -1; continue; }
        if (e.kind == V4Turns.Kind.TARGET && ssSoon(t, e)) continue;   // (its Target counter put down just before the card)
        if (e.kind == V4Turns.Kind.TARGET && e.what != null) {   // a card's own unit marked (Leader Unit Reform's): not a fight's target
          boolean own = false, foe = false;
          for (String a : ownArmies) if (e.what.startsWith(a + " ")) own = true;
          for (String a : foeArmies) if (e.what.startsWith(a + " ")) foe = true;
          if (own && !foe) {
            // the Target counter put on its own unit by mistake and dragged on to an enemy before the dice: that enemy
            Integer nr = null; for (V4Turns.Ev x : t.evs) if (x.step > e.step && x.kind == V4Turns.Kind.ROLL) { nr = x.step; break; }
            Map.Entry<Integer, Hex> m = nr == null ? null : log.targetPut.floorEntry(nr);
            if (m == null || m.getKey() <= e.step || !foeAt(t, m.getValue(), e.step, nr)) continue;
            e.hex = m.getValue(); e.what = null;
          }
        }
        if (e.kind == V4Turns.Kind.ATTACK) {
          // the same bonus combat declared twice in a row (each player clicked it): one fight
          if (f != null && f.bonus && e.bonus && f.rolls.isEmpty() && e.step - f.from <= 3 && (e.hex == null || e.hex.equals(f.attack.hex))) {
            if (sideOf(e.side) == t.side) { Hex h = f.attack.hex; f.attack = e; if (e.hex == null) e.hex = h; }
            continue;
          }
          // the Attacker counter put on an enemy unit after the last fight's advance (no "targets" line): a bonus combat
          // on that unit by the unit that advanced
          boolean onFoe = false; if (e.what != null && e.hex != null) { boolean own = false; for (String a : ownArmies) if (e.what.startsWith(a + " ")) own = true; for (String a : foeArmies) if (e.what.startsWith(a + " ")) onFoe = !own; }
          if (onFoe && f != null && !f.rolls.isEmpty() && f.attack.hex != null && (pending == null || e.step - pending.step > 2)) {
            Hex from = null;
            for (V4Turns.Unit u : log.units.values()) if (!u.leader && t.v4side.equals(u.side) && f.attack.hex.equals(u.hexAt(f.from))) from = u.hexAt(e.step);
            if (from != null && !from.equals(f.attack.hex) && Board.distance(from, e.hex) == 1) {
              V4Turns.Ev tg = new V4Turns.Ev(V4Turns.Kind.TARGET, e.step, ""); tg.side = e.side; tg.hex = e.hex; tg.what = e.what; tg.strength = e.strength;
              V4Turns.Ev at = new V4Turns.Ev(V4Turns.Kind.ATTACK, e.step, ""); at.side = e.side; at.hex = from; at.targetHex = e.hex; at.bonus = true;
              f = new Fight(); f.attack = at; f.target = tg; f.from = e.step; f.bonus = true; t.fights.add(f); pending = null; continue;
            }
          }
          Fight pf = f;
          f = new Fight(); f.attack = e; f.from = e.step; f.bonus = e.bonus; t.fights.add(f);
          // a combat card played after the last fight's dice, before this attack's line: this fight's
          if (pf != null && !e.bonus && pf.attackerTac != null && !pf.rolls.isEmpty() && pf.attTacStep > pf.rolls.get(pf.rolls.size() - 1).ev.step) { f.attackerTac = pf.attackerTac; f.attTacStep = pf.attTacStep; pf.attackerTac = null; }
          if (pending != null && e.step - pending.step <= 2) f.target = pending;   // the "targets" line came first
          pending = null; continue;
        }
        if (e.kind == V4Turns.Kind.TARGET && (f == null || f.target != null || !f.rolls.isEmpty())) { pending = e; continue; }   // a fight that has rolled takes no new target: the next one's
        // a card's own roll (Leader Unit Reform's): in no fight
        if (e.kind == V4Turns.Kind.CARD_ROLL) { cardRoll = e.step; continue; }
        if (e.kind == V4Turns.Kind.ROLL && cardRoll >= 0 && e.step - cardRoll <= 1) { cardRoll = -1; t.rolls.add(new Roll(e, sideOf(e.side))); continue; }
        // a roll after the last fight's dice, its Attacker and Target counters put down anew with no "attacks from" line
        // (both counters dropped, perhaps on each other's unit): a fight of its own
        if (e.kind == V4Turns.Kind.ROLL && pending == null && !check && f != null && !f.rolls.isEmpty() && sideOf(e.side) == t.side) {
          int last = f.rolls.get(f.rolls.size() - 1).ev.step;
          Map.Entry<Integer, Hex> ae = log.attackerPut.floorEntry(e.step), te = log.targetPut.floorEntry(e.step);
          if (ae != null && te != null && ae.getKey() > last && te.getKey() > last) {
            Hex ah = ae.getValue(), th = te.getValue();
            if (foeAt(t, ah, last, e.step) && !foeAt(t, th, last, e.step)) { Hex x = ah; ah = th; th = x; }   // swapped
            if (!foeAt(t, ah, last, e.step) && foeAt(t, th, last, e.step)) {
              V4Turns.Ev at = new V4Turns.Ev(V4Turns.Kind.ATTACK, Math.min(ae.getKey(), te.getKey()), ""); at.hex = ah; at.targetHex = th;
              V4Turns.Ev tg = new V4Turns.Ev(V4Turns.Kind.TARGET, at.step, ""); tg.hex = th;
              Fight nf = new Fight(); nf.attack = at; nf.from = at.step; nf.target = tg; t.fights.add(nf);
              if (f.attackerTac != null && f.attTacStep > last) { nf.attackerTac = f.attackerTac; nf.attTacStep = f.attTacStep; f.attackerTac = null; }   // the card played for it
              f = nf;
            }
          }
        }
        if (f != null) f.evs.add(e);
        switch (e.kind) {
          case TARGET: if (f != null && f.target == null) f.target = e; break;
          case ADD_CA: if (f != null) f.cas.add(e); break;
          case LEADER_CHECK: check = true; break;
          case ROLL: {
            if (pending != null && !check && sideOf(e.side) == t.side && e.step - pending.step <= 5) {
              // a "targets" line with no "attacks from" line before the roll: a fight whose attacker the reader finds
              V4Turns.Ev at = new V4Turns.Ev(V4Turns.Kind.ATTACK, pending.step, ""); at.targetHex = pending.hex;
              at.hex = log.attackerPutBetween(Math.max(t.from, pending.step - 3), pending.step);   // the Attacker counter put down for it
              if (at.hex == null && f != null && f.rolls.isEmpty() && f.attack.hex != null) { at.hex = f.attack.hex; at.what = f.attack.what; at.strength = f.attack.strength; }   // else the attacker last marked, its own attack given up
              f = new Fight(); f.attack = at; f.from = pending.step; f.target = pending; t.fights.add(f); pending = null; f.evs.add(e);
            }
            Roll r = new Roll(e, sideOf(e.side)); r.check = check; check = false; t.rolls.add(r);
            // the defender's roll after the next "attacks from" line but before any of its dice, no First Strike played:
            // the last fight's battle back, rolled late
            Fight pf = t.fights.size() > 1 ? t.fights.get(t.fights.size() - 2) : null;
            boolean bbb = f != null && "TAC:BATTLE_BACK_BONUS".equals(f.defenderTac);   // a battle back card before this fight's dice: the last fight's
            if (f != null && !r.check && r.side != t.side && f.rolls.isEmpty() && (f.defenderTac == null || bbb) && !f.square && !sqTarget(f) && pf != null && !pf.rolls.isEmpty()) {
              boolean pfBack = false; for (Roll q : pf.rolls) if (q.side != t.side && !q.check) pfBack = true;
              if (!pfBack) { pf.rolls.add(r); if (bbb && pf.defenderTac == null) { pf.defenderTac = f.defenderTac; pf.defTacStep = f.defTacStep; f.defenderTac = null; } break; }
            }
            if (f != null) f.rolls.add(r);
            break;
          }
          case SQUARE: if (f != null && sideOf(e.side) != t.side) f.square = true; break;
          case RETIRE: if (f != null && sideOf(e.side) != t.side) f.retire = true; break;
          case PLAY: {
            if (f == null) break;
            Tactician tc = tacOf(e); Card cc = cmdPlay(e);
            if (sideOf(e.side) != t.side) { if (tc != null) f.defenderTac = "TAC:" + tc.name(); else if (cc == Card.FIRST_STRIKE) f.defenderTac = "FIRST_STRIKE"; f.defTacStep = e.step; }
            else if (tc != null && tc != Tactician.LEADER_UNIT_REFORM) { f.attackerTac = "TAC:" + tc.name(); f.attTacStep = e.step; }   // (Reform: a card of its own, not the fight's)
            break;
          }
          default: break;
        }
      }
      // a fight whose defender struck first (Infantry Combat First, First Strike) and whose attacker had not yet rolled when
      // the next attack was marked: the next fight's first attacker roll, its hits landing on this fight's target, is this
      // fight's own (thrown late)
      for (int i = 0; i + 1 < t.fights.size(); i++) {
        Fight pf = t.fights.get(i), nf = t.fights.get(i + 1);
        if (pf.defenderTac == null || pf.target == null || nf.target == null || pf.target.what == null) continue;
        boolean own = false; for (Roll r : pf.rolls) if (!r.check && r.side == t.side) own = true;
        if (own) continue;
        Roll r0 = null; for (Roll r : nf.rolls) if (!r.check && r.side == t.side) { r0 = r; break; }
        if (r0 == null) continue;
        V4Turns.Ev hit = null; for (V4Turns.Ev e : log.events) if (e.kind == V4Turns.Kind.HITS && e.step > r0.ev.step && e.step <= r0.ev.step + 3) { hit = e; break; }
        if (hit == null || hit.what == null || !hit.what.equals(pf.target.what) || (nf.target.what != null && nf.target.what.equals(pf.target.what))) continue;
        nf.rolls.remove(r0); pf.rolls.add(r0); if (pf.attackRoll == null) pf.attackRoll = r0; if (nf.attackRoll == r0) nf.attackRoll = null;
      }
      // an attack marked and given up before any die was rolled (the player marked it, then moved first or chose another):
      // the players' own correction within the phase, not a fight
      // dice rolled just before the "attacks from" line, in no fight yet (the player rolled first, then marked the
      // attacker): that fight's
      // a bonus combat with no dice of its own, the fight before it with a second roll of the attacker's after its first:
      // that roll was the bonus combat's, thrown before its "Bonus Combat" line
      for (int i = 1; i < t.fights.size(); i++) {
        Fight x = t.fights.get(i), pf = t.fights.get(i - 1);
        if (!x.bonus || x.rolls.stream().anyMatch(r -> !r.check)) continue;
        List<Roll> own = new ArrayList<>(); for (Roll r : pf.rolls) if (r.side == t.side && !r.check) own.add(r);
        if (own.size() >= 2) { Roll r = own.get(own.size() - 1); pf.rolls.remove(r); x.rolls.add(0, r); }
      }
      for (Fight x : t.fights) if (x.rolls.isEmpty()) {
        Set<Roll> inFight = new HashSet<>(); for (Fight y : t.fights) inFight.addAll(y.rolls);
        for (Roll r : t.rolls) if (!r.check && !inFight.contains(r) && r.ev.step < x.from && r.ev.step >= x.from - 4 && !playRoll(t, r)) x.rolls.add(r);
      }
      // (live: the last fight of the log's last turn is still being fought, its dice to come: the bridge test, 21 Dec 2026)
      final Fight going = live && k == spans.size() - 1 && !t.fights.isEmpty() ? t.fights.get(t.fights.size() - 1) : null;
      t.fights.removeIf(x -> x.rolls.isEmpty() && !x.square && x != going);   // a fight given up, unless the target formed square for it (then it was fought: its dice all missed)
      // the cards a fight's sides played are played in that fight, not as the turn's spare cards
      for (Fight x : t.fights) for (String o : new String[] { x.defenderTac, x.attackerTac }) if (o != null && o.startsWith("TAC:")) {
        for (Iterator<Object[]> it = t.tacs.iterator(); it.hasNext(); ) { Object[] y = it.next(); if (("TAC:" + ((Tactician) y[1]).name()).equals(o)) { it.remove(); break; } }
      }
      // a fight the log does not name the attacker of: the unit its battle back hits, else one next to the target, else
      // one two hexes off (each unit once)
      Set<String> took = new HashSet<>();
      for (Fight x : t.fights) if (x.attack.hex == null && x.target != null && x.target.hex != null) {
        String bb = null; for (V4Turns.Ev e : x.evs) if (e.kind == V4Turns.Kind.HITS && t.v4side.equals(e.side) && e.what != null) { bb = e.what; break; }
        V4Turns.Unit best = null; int bw = 0;
        Hex lastMark = log.attackerPutBetween(t.from, x.from);   // where the Attacker counter still stands (a bonus combat's attacker)
        Hex anyMark = log.attackerPutBetween(0, x.from);           // (put down in an earlier turn: the same gun firing again)
        for (V4Turns.Unit u : log.units.values()) {
          if (u.leader || took.contains(u.id) || !t.v4side.equals(u.side)) continue;
          Hex h = u.hexAt(x.from); if (h == null) continue;
          int d = Board.distance(h, x.target.hex); if (d > 2 && !h.equals(anyMark)) continue;   // (a gun far off: where the Attacker counter still stands)
          int w = (bb != null && bb.replaceAll("\\s*\\(.*?\\)", "").trim().equals(u.army + " " + typeLabel(u.code)) ? 10 : 0) + (d == 1 ? 2 : 1) + (h.equals(lastMark) ? 3 : 0);
          if (w > bw) { bw = w; best = u; }
        }
        if (best == null) {   // none within two hexes: the nearest gun in range (a long shot, the Attacker counter left elsewhere)
          int bd = 99;
          for (V4Turns.Unit u : log.units.values()) {
            if (u.leader || took.contains(u.id) || !t.v4side.equals(u.side) || !typeLabel(u.code).contains("Artillery")) continue;
            Hex h = u.hexAt(x.from); if (h == null) continue;
            int d = Board.distance(h, x.target.hex); if (d <= 5 && d < bd) { bd = d; best = u; }
          }
        }
        if (best != null) { took.add(best.id); x.attack.hex = best.hexAt(x.from); }
      }
      for (Fight x : t.fights) if (x.target == null && x.attack.targetHex != null) {   // no "targets" line: the same target again
        V4Turns.Ev tg = new V4Turns.Ev(V4Turns.Kind.TARGET, x.attack.step, ""); tg.hex = x.attack.targetHex; x.target = tg;
        // the Target counter left where an earlier fight had it, no enemy there within reach: the unit the hits name
        if (x.attack.hex != null) { Hex h = hitTarget(t, x, tg.hex); if (h != null) tg.hex = h; }   // the unit the hits name, when they name one near
      }
      // the Attacker counter put back on the last fight's attacker for its battle back (no dice of the side on turn, only
      // the defender's, at the same target): that fight's battle back, with any battle back card played since
      for (int i = 1; i < t.fights.size(); i++) {
        Fight pf = t.fights.get(i - 1), nf = t.fights.get(i);
        boolean own = false, theirs = false; for (Roll r : nf.rolls) if (!r.check) { if (r.side == t.side) own = true; else theirs = true; }
        boolean pfOwn = false, pfBack = false; for (Roll r : pf.rolls) if (!r.check) { if (r.side == t.side) pfOwn = true; else pfBack = true; }
        if (own || !theirs || !pfOwn || pfBack || pf.attack.hex == null || !pf.attack.hex.equals(nf.attack.hex)) continue;
        if (nf.target != null && nf.target.hex != null && pf.target != null && !nf.target.hex.equals(pf.target.hex)) continue;
        pf.rolls.addAll(nf.rolls); pf.evs.addAll(nf.evs);
        if (pf.defenderTac == null) for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY && e.step > pf.from && e.step < nf.from + 6 && sideOf(e.side) != t.side && tacOf(e) == Tactician.BATTLE_BACK_BONUS) { pf.defenderTac = "TAC:BATTLE_BACK_BONUS"; pf.defTacStep = e.step; }
        t.fights.remove(i); i--;
      }
      for (int i = 0; i < t.fights.size(); i++) {
        Fight x = t.fights.get(i); x.to = i + 1 < t.fights.size() ? t.fights.get(i + 1).from - 1 : t.endAct;
        boolean fs = x.defenderTac != null && (x.defenderTac.equals("FIRST_STRIKE") || x.defenderTac.equals("TAC:FIRST_STRIKE") || x.defenderTac.equals("TAC:INFANTRY_COMBAT_FIRST") || x.defenderTac.equals("TAC:ARTILLERY_CANISTER"));
        for (Roll r : x.rolls) {
          if (r.check) continue;
          if (r.side == t.side && x.attackRoll == null) x.attackRoll = r;
          else if (r.side != t.side && x.attackRoll == null && x.firstStrike == null) x.firstStrike = r;
          else if (r.side != t.side && x.attackRoll != null && x.battleBack == null) x.battleBack = r;
        }
      }
      t.moveEnd = t.fights.isEmpty() ? t.endAct : t.fights.get(0).from - 1;
      // a Call Forward Reserves played at the turn's end: its placement is not a move
      for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY && tacOf(e) == Tactician.CALL_FORWARD_RESERVES && e.step <= t.moveEnd) { t.moveEnd = e.step - 1; break; }
      // moves made after the first "attacks from" line but before its dice: still the move phase (moves are judged once,
      // before any die; Mark, 6 Dec 2026)
      if (!t.fights.isEmpty() && !t.fights.get(0).rolls.isEmpty()) {
        int r0 = t.fights.get(0).rolls.get(0).ev.step - 1;
        for (V4Turns.Unit u : log.units.values()) if (t.v4side.equals(u.side)) {
          Hex a = u.hexAt(t.moveEnd), b = u.hexAt(r0); if (a != null && b != null && !a.equals(b) && u.strengthAt(r0) > 0) { t.moveEnd = r0; break; }
        }
      }
      if (TRACE != null && TRACE.equals(t.v4side + t.number)) { System.out.println("    turn " + t.from + ".." + t.endAct + ".." + t.to + " evs " + t.evs); for (Fight x : t.fights) System.out.println("    fight " + x.attack + " -> " + x.target + " rolls " + x.rolls.stream().map(r -> r.ev.step + (r.check ? "c" : "")).collect(java.util.stream.Collectors.toList()) + (x.bonus ? " bonus" : "")); }
      // rolls after the last turn's end and before this card (MD15's timeline roll at the turn's start): this turn's
      if (!turns.isEmpty()) {
        Turn pt = turns.get(turns.size() - 1);
        // the last fight's battle back rolled after the attacker drew, before the defender's own card: that fight's (the
        // attacker's early draw does not take it away, and nothing hidden from the defender is revealed; Mark, 2 Dec 2026)
        Fight lf = pt.fights.isEmpty() ? null : pt.fights.get(pt.fights.size() - 1);
        for (V4Turns.Ev e : pt.evs) if (e.kind == V4Turns.Kind.ROLL && e.step > pt.endAct) {
          Roll r = new Roll(e, sideOf(e.side));
          boolean back = false; if (lf != null) for (Roll q : lf.rolls) if (!q.check && q.side != pt.side) back = true;
          if (lf != null && lf.attackRoll != null && !back && r.side != pt.side && t.side != pt.side && !e.text.contains("Leader Casualty") && hitsBack(pt, t, e.step)) { lf.rolls.add(r); pt.rolls.add(r); lf.battleBack = r; lf.lateBack = true; continue; }
          t.preRolls.add(r); t.rolls.add(r);
        }
        if (lf != null && lf.attackRoll != null && lf.battleBack == null && t.side != pt.side) {
          boolean back = false; for (Roll r : lf.rolls) if (!r.check && r.side != pt.side) back = true;
          Set<Roll> inF = new HashSet<>(); for (Fight x : t.fights) inF.addAll(x.rolls);
          if (!back) for (Roll r : t.rolls) {
            if (r.check || r.side != t.side || t.preRolls.contains(r) || inF.contains(r) || (t.cardStep >= 0 && r.ev.step > t.cardStep)) continue;
            if (t.cardStep < 0 && r.ev.step > t.from + 8) continue;
            if (!hitsBack(pt, t, r.ev.step)) continue;
            t.rolls.remove(r); lf.rolls.add(r); pt.rolls.add(r); lf.battleBack = r; lf.lateBack = true; break;
          }
        }
      }
      turns.add(t);
    }
  }

  // ------------------------------------------------------------------ the UE game

  /** The UE piece for a v4 unit id, or null. */
  Piece piece(String v4id) { Integer id = v4id == null ? null : ue.get(v4id); return id == null ? null : g.piece(id); }
  /** Where the log has a UE piece once step s had been played (null: off the battlefield, or not paired). */
  Hex logHex(Piece p, int s) { String id = v4.get(p.id); V4Turns.Unit u = id == null ? null : log.units.get(id); return u == null ? null : u.hexAt(s); }
  int logStrength(Piece p, int s) { String id = v4.get(p.id); V4Turns.Unit u = id == null ? null : log.units.get(id); return u == null ? -1 : u.strengthAt(s); }
  /** The UE unit (not a Leader) of a side on a hex, or the Leader alone there. */
  Piece at(Hex h, Side s) { if (h == null) return null; Piece u = g.unitAt(h); if (u != null && (s == null || u.side == s)) return u; Piece l = g.leaderAt(h); return l != null && (s == null || l.side == s) ? l : null; }

  final Deque<Face> dice = new ArrayDeque<>();
  /** The log's rolls in the dice queue: {dice, taken} each, front first. */
  final Deque<int[]> segs = new ArrayDeque<>();
  /** Epic: the Tactician cards each side draws at the turn's end, in the log's order for that side. */
  final Map<Side, Deque<Tactician>> sideTacs = new EnumMap<>(Side.class);
  int rollLeft = -1, excess;
  void take() { int[] h = segs.peekFirst(); if (h == null) return; h[1]++; if (h[1] >= h[0]) segs.pollFirst(); }
  void clearDice() { for (int[] h : segs) if (h[1] > 0 && h[0] > h[1]) excess += h[0] - h[1]; dice.clear(); segs.clear(); rollLeft = -1; }   // (a roll partly thrown: its other dice are excess)
  final Deque<Card> wantCards = new ArrayDeque<>();
  final Deque<Tactician> wantTacs = new ArrayDeque<>();
  final List<Object[]> elanTacs = new ArrayList<>();
  /** The side whose hand a v4 map is ("French Hand"), or null. */
  /** A card taken from a discard pile straight into a hand in the step the pile is reshuffled: v4 logs the reshuffle and
   *  the draw as one move (a Tactician card from its discards at Élan's end of turn). */
  boolean reshuffleDraw(V4Turns.CardMove c) {
    if (!c.toHand() || c.fromDeck == null || !c.fromDeck.contains("Discard")) return false;
    for (V4Turns.Ev e : log.events) if (e.step == c.step && e.kind == V4Turns.Kind.CHAT && e.text != null && e.text.contains("reshuffles " + c.cardType)) return true;
    return false;
  }
  Side sideOfHand(String map) { String h = V4Turns.handSide(map); return h == null ? null : sideOf(h); }
  final Deque<Card> handPicks = new ArrayDeque<>();
  int unlogged;

  void apply(Action a) { g.apply(a); }
  /** Applied if the engine takes it, silently refused if not. */
  boolean quiet(Action a) { try { g.apply(a); return true; } catch (RuntimeException e) { return false; } }
  boolean tryApply(Action a) {
    if (System.getProperty("v4.watch") != null) { Piece w = g.piece(Integer.getInteger("v4.watch")); Hex before = w == null ? null : w.hex; Decision wd = g.decision(); String wk = wd == null ? "-" : wd.kind + " " + (wd.msg == null ? "" : wd.msg.key) + " " + wd.side + " " + wd.pieces; boolean ok = tryApply0(a); if (w != null && !java.util.Objects.equals(before, w.hex)) System.out.println("    WATCH #" + w.id + " " + before + " -> " + w.hex + " by " + a.encode() + " ok " + ok + " at " + wk + " log " + (cur == null ? "" : logHex(w, cur.from - 1) + "/" + logHex(w, cur.moveEnd) + "/" + logHex(w, cur.to) + " T" + cur.v4side + cur.number)); return ok; }
    return tryApply0(a);
  }
  boolean tryApply0(Action a) {
    if (System.getProperty("v4.replaycheck") != null && !replayChecked) {
      Game r = new Game(g.scenario, new Random(0)); List<String> h = g.encodedHistory();
      for (int i = 0; i < h.size(); i++) try { r.applyRecorded(Action.decode(h.get(i))); } catch (RuntimeException e) {
        replayChecked = true; System.out.println("REPLAY DIVERGES at " + i + ": " + h.get(i) + " : " + e.getMessage());
        for (int k = Math.max(0, i - 8); k < i; k++) System.out.println("   " + k + " " + h.get(k));
        break;
      }
    }
    try { g.apply(a); return true; }
    catch (RuntimeException e) {
      if (!tentative.contains(a.encode())) note("refused " + a.encode() + ": " + e.getMessage());
      if (System.getProperty("v4.stack") != null) { Throwable c = e; while (c.getCause() != null) c = c.getCause(); c.printStackTrace(System.out); }
      return false;
    }
  }
  Turn cur; boolean replayChecked;
  void note(String s) { if (res.notes.size() < 3000) res.notes.add((cur == null ? "" : "T" + cur.number + " " + cur.side + ": ") + s); }
  int corrections;
  /** A die the log does not have, in a fight: a miss (Mark, 6 Dec 2026: the dice stand as rolled; missing dice count as
   *  misses, with a Rules note): a face that hits neither the attacker nor the target. Outside a fight: random (null). */
  boolean checkNoted;
  int checkNoRoll;   // a Leader casualty check the log did not roll: the Leader's id (-1 unknown), else 0
  Face miss() {
    if (checkNoRoll != 0) {   // a skipped check: it counts as passed
      Piece l = checkNoRoll > 0 ? g.piece(checkNoRoll) : null;
      if (!checkNoted) correction("a Leader whose unit takes a hit makes a casualty check; a check the players did not roll counts as passed", l == null ? "?" : l.toString());
      checkNoted = true; return Face.INFANTRY;
    }
    Fight f = fight; if (f == null || f.target == null) return null;
    Piece a = at(f.attack.hex, g.active()), tg = at(f.target.hex, g.active().other());
    Set<String> arms = new HashSet<>();
    for (Piece p : new Piece[] { a, tg }) if (p != null && p.type != null) arms.add(p.type.arm.name());
    if (missNoted != f && TRACE != null && a != null) { java.util.List<Object> why = new java.util.ArrayList<>(); int n = ccnue.engine.Combat.diceWhy(g, a, f.target.hex, why); System.out.println("    dice " + n + " blocks " + a.blocks + " type " + a.type.code + " moved " + a.moved + " tac " + a.tac + " why " + why); }
    boolean topUp = false;
    if (f.attackRoll != null) for (Roll r : f.rolls) if (r != f.attackRoll && !r.check && r.side == f.attackRoll.side && r.ev.step > f.attackRoll.ev.step) topUp = true;
    underFights.add(f);
    if (missNoted != f && !topUp && elanOther(a, f)) missNoted = f;   // (the other card's order: no Élan die, nothing to note)
    if (missNoted != f) { missNoted = f; correction(topUp ? "the dice stand as first rolled: dice added afterwards count only if both players agree in chat, so the missing dice count as misses" : underWhy(a, f), (a == null ? "?" : a.toString()) + " at " + f.target.hex); }
    for (Face x : new Face[] { Face.ARTILLERY, Face.CAVALRY, Face.INFANTRY }) if (!arms.contains(x.name())) return x;
    return null;
  }
  /** Live: the v4 player's last attack rolled short, nothing after it yet: the reading waits for the missing dice, which
   *  UE asks for in v4's chat (Mark, 21 Dec 2026); a top-up after that request is agreed, and play going on without it
   *  leaves the missing dice as misses. */
  boolean shortWait(Turn t, Fight f) {
    if (!live || ueSide == null || t.side == ueSide || f == null || f.attackRoll == null || f.attack == null || f.target == null || ended(t)) return false;
    if (t.fights.indexOf(f) != t.fights.size() - 1) return false;
    for (Roll r : f.rolls) if (r != f.attackRoll && !r.check && r.side == f.attackRoll.side && r.ev.step > f.attackRoll.ev.step) return false;
    for (V4Turns.Ev e : log.talk) {   // the v4 player answered in chat (the roll stands as it is, or a top-up refused)
      if (e.text == null || e.step <= f.attackRoll.ev.step) continue;
      java.util.regex.Matcher m = PCHAT.matcher(e.text.trim());
      if (m.matches() && sideOf(m.group(2)) == t.side && !m.group(3).trim().isEmpty()) return false;
    }
    Piece a = at(f.attack.hex, t.side);
    if (a == null || a.isLeader()) return false;
    // (the attacker hit before it rolled, a First Strike: its dice are counted after those hits, which the reading has not
    // taken yet; the Epic card test, 29 Dec 2026)
    for (V4Turns.Ev e : log.events) if (e.kind == V4Turns.Kind.HITS && sideOf(e.side) == t.side && e.step > f.attack.step && e.step < f.attackRoll.ev.step) return false;
    try {
      java.util.List<Object> why = new java.util.ArrayList<>(); int n = ccnue.engine.Combat.diceWhy(g, a, f.target.hex, why);
      int got = f.attackRoll.ev.faces.size();
      if (n <= got) return false;
      String w = why.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(", "));
      res.askDice = f.attackRoll.ev.step + "|" + a.label() + "|" + n + "|" + got + "|" + w;
      return true;
    } catch (RuntimeException e) { return false; }
  }
  /** Epic, Élan and another card: the log's roll is one die short, the Élan die, of a unit the other card may order too.
   *  The log does not say which card ordered it; the player gave the order to the other card (the bridge, Austerlitz). */
  boolean elanOther(Piece a, Fight f) {
    if (!log.epic || a == null || !a.elanBonus || f.target == null || f.target.hex == null || f.attackRoll == null) return false;
    Card[] ec = g.epicCards(); if (ec == null || ec.length < 2 || ec[1] == null || ec[0] != Card.ELAN || ec[1] == Card.ELAN) return false;
    if (!laterMayOrder(a, ec[1], g.epicPlace(1))) return false;
    try { int n = ccnue.engine.Combat.diceWhy(g, a, f.target.hex, new java.util.ArrayList<>()); return n - f.attackRoll.ev.faces.size() == 1; }
    catch (RuntimeException e) { return false; }
  }
  /** The rule for a short roll, with the dice the unit rolls here and why (Mark, 9 Dec 2026: notes must be specific). */
  String underWhy(Piece a, Fight f) {
    String plain = "a unit rolls more dice here than the log shows; the missing dice count as misses";
    if (a == null || f.target == null || f.target.hex == null) return plain;
    try {
      java.util.List<Object> why = new java.util.ArrayList<>(); int n = ccnue.engine.Combat.diceWhy(g, a, f.target.hex, why);
      int got = f.attackRoll == null ? 0 : f.attackRoll.ev.faces.size();
      if (n <= got) return plain;
      String w = why.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(", "));
      return "this attack rolls " + n + " dice" + (w.isEmpty() ? "" : " (" + w + ")") + " and " + got + (got == 1 ? " was" : " were") + " rolled; the missing " + (n - got == 1 ? "die counts as a miss" : "dice count as misses");
    } catch (RuntimeException e) { return plain; }
  }
  Fight missNoted;
  final Set<Fight> underFights = new HashSet<>();   // the turn's fights whose missing dice counted as misses
  /** p was the target (target) or the attacker (!target) of a fight of this turn whose missing dice counted as misses. */
  /** An earlier fight of this turn, with its missing dice counted as misses, next to hex h (the advance it no longer gave). */
  static final java.util.regex.Pattern PCHAT = java.util.regex.Pattern.compile("^<(.+?) \\((French|Allies)\\)> - (.*)$");
  /** The opponent of the roller said something in chat between a throw and its top-up (or just after it): agreed. */
  boolean agreedTopUp(Roll first, Roll up) {
    for (V4Turns.Ev e : log.talk) {
      if (e.text == null || e.step <= first.ev.step || e.step > up.ev.step + 2) continue;
      java.util.regex.Matcher m = PCHAT.matcher(e.text.trim()); if (!m.matches()) continue;
      String said = m.group(3).trim();
      if (said.startsWith("Override agreed:")) return true;   // UE's own override, agreed by both before it was sent (logs made before 28 Dec 2026; newer ones carry no such line)
      if (sideOf(m.group(2)) != first.side && !said.isEmpty() && !said.equals("-")) return true;
    }
    return false;
  }
  boolean lateAgreed;   // a battle after the draw that the opponent agreed to in chat: its hits count (Mark, 7 Dec 2026)
  /** The opponent said something in chat between the draw and a late roll (or just after it): the late battle agreed. */
  boolean agreedLate(Turn t, int roll) {
    for (V4Turns.Ev e : log.talk) {
      if (e.text == null || e.step <= t.endAct || e.step > roll + 2) continue;
      java.util.regex.Matcher m = PCHAT.matcher(e.text.trim()); if (!m.matches()) continue;
      String said = m.group(3).trim();
      if (said.startsWith("Override agreed:")) return true;
      if (sideOf(m.group(2)) != t.side && !said.isEmpty() && !said.equals("-")) return true;
    }
    return false;
  }
  /** An override the players agreed (UE's own, in a UE-made log from before 28 Dec 2026, when it was written as a chat line) in this turn: its changes are their own fix. */
  boolean overrideAgreed() {
    if (cur == null) return false;
    for (V4Turns.Ev e : log.talk) if (e.step >= cur.from && e.step <= cur.to && e.text != null && e.text.contains("> - Override agreed:")) return true;
    return false;
  }
  /** A unit of side t the rules retreated this turn that the log has on hex h at step s instead. */
  /** Hex h is where a fight of this turn was made from or at (a unit that held its hex, or advanced). */
  boolean heldOrAdvanced(Hex h) {
    if (cur == null || h == null) return false;
    for (Fight f : cur.fights) if ((f.attack != null && h.equals(f.attack.hex)) || (f.target != null && h.equals(f.target.hex))) return true;
    return false;
  }
  boolean retreatedFrom(Turn t, Hex h, int s) {
    if (h == null) return false;
    for (Piece q : g.pieces()) if (q.side == t.side && !q.isLeader() && h.equals(logHex(q, s)) && !h.equals(q.hex) && engineSaid(q, "log.retreatsTo", "log.retreatOnlyWay")) return true;
    return false;
  }
  boolean underNear(Hex h, int before) {
    if (h == null) return false;
    for (Fight f : underFights) if (f.from < before && f.target != null && f.target.hex != null && Board.distance(f.target.hex, h) <= 1) return true;
    return false;
  }
  boolean underFight(Piece p, Hex h, boolean target) {
    for (Fight f : underFights) {
      V4Turns.Ev e = target ? f.target : f.attack;
      if (e != null && e.hex != null && e.hex.equals(h)) return true;
    }
    return false;
  }
  /** A side as the scenario names it (French, Prussian). */
  String sideLabel(Side sd) { String n = g.scenario.sideName.get(sd); return n == null || n.isEmpty() ? sd.name() : n; }
  void correction(String reason, String detail) { corrections++; res.reasons.merge(reason, 1, Integer::sum); note("Rules note: " + reason + (detail == null ? "" : " (" + detail + ")")); }
  Action override(String op, String... args) {
    List<String> a = new ArrayList<>(); a.add(g.active().name()); a.add(op); a.addAll(Arrays.asList(args)); a.add("v4");
    return new Action(Action.Type.OVERRIDE, a.toArray(new String[0]));
  }

  void play(List<String> library) {
    CcnLegacy.Result id = CcnLegacy.identify(startSave(), library);
    if (id.candidates.isEmpty() || !CcnLegacy.good(id.candidates.get(0))) { res.problem = "scenario not found (" + id.nameHint + ")"; return; }
    String text = id.candidates.get(0).text;
    CcnLegacy.Result conv = CcnLegacy.convert(startSave(), text);
    Scenario sc = conv.scenario; res.scenario = sc.code + " " + sc.name;
    {   // the v4 module's own set-up of a scenario since corrected (a battle-notes correction in "since/until" lines): the
        // log's opening units, where they stand where the corrected set-up has another type, are the module's, not a slip
      Set<String> ou = CcnLegacy.oldUnits(startSave().on(CcnLegacy.MAIN), sc, CcnLegacy.grid(log.save));
      Scenario best = sc; int bh = unitHits(sc, ou);
      List<Scenario> vs = new ArrayList<>(); vs.add(CcnLegacy.earlier(sc));
      for (String o : sc.condOptions) { Set<String> keep = new TreeSet<>(sc.condOptions); keep.remove(o); vs.add(sc.forOptions(keep)); }
      for (Scenario v : vs) if (v != sc && sameHexes(v, sc)) { int h = unitHits(v, ou); if (h > bh) { best = v; bh = h; } }
      if (best != sc) { note("set-up: the v4 module's earlier set-up of the scenario"); sc = best; }
    }
    for (String l : CcnLegacy.lines(conv)) note("conversion: " + l);
    // the deck: the opening of a log is often before the deal (no cards out yet): counted at the log's end instead
    if (!conv.options.stream().anyMatch(o -> o.startsWith("DECK:"))) {
      int cmd = 0; boolean tacs = false;
      for (VassalSave.Piece p : log.save.pieces.values()) {
        String ct = p.prop("Cardtype"); if (!ct.equals("Command") && !ct.equals("Tactician")) continue;
        if (p.map.equals("HiddenDeckStorage") || p.map.isEmpty() || p.map.equals("null")) continue;
        if (ct.equals("Command")) cmd++; else tacs = true;
      }
      String deck = cmd >= 83 ? "GMT90" : cmd >= 73 || tacs ? "GMT75" : null;
      if (deck != null && !sc.baseDeckOnly) conv.options.add("DECK:" + deck);
    }
    // v4.2.x prints the Classic faces of Short Supply and Call Forward Reserves (an attached Leader goes with a short
    // supplied unit; reserves onto a hex with no terrain, next to a friendly Leader or onto a lone one): judged by them
    // (Epic v4 logs: by the faces the import's game gives them)
    if (!log.epic && !conv.options.contains("CLASSIC_CARDS")) conv.options.add("CLASSIC_CARDS");
    // the optional Grand Battery rule (base deck), when the log forms one
    if (!conv.options.contains("GRAND_BATTERY")) for (V4Turns.Ev e : log.events) if (e.text != null && e.text.contains("to Grand Battery attack")) { conv.options.add("GRAND_BATTERY"); break; }
    note("options " + conv.options);
    french = sc.frenchSide() != null ? sc.frenchSide() : Side.BOTTOM;
    ue.putAll(conv.ids); for (Map.Entry<String, Integer> e : conv.ids.entrySet()) v4.put(e.getValue(), e.getKey());
    if (known != null && knownStep == 0) {   // rejoining: the log begins inside the known game's turn
      Game kg = Game.replay(sc, known); Decision kd = kg.decision();
      if (kd != null && kd.kind != Decision.Kind.PLAY_CARD && kg.phase() != Game.Phase.OVER) { midSide = v4side(kg.active()); joinV4 = midSide; }
    }
    // a room joined while a turn is under way (the bridge's first reading of a room the v4 player opened and played in):
    // the turn goes on from its card, already on the table, as the room's game has it (Mark's test report, 21 Dec 2026:
    // "it's the opponent's turn and they need to end their turn - but it says 'my move'")
    // (both hands drawn: a game under way; a room where only the v4 player has drawn begins as usual, with the UE player's Draw)
    // (a card already played: before the first card the battle simply begins, the deal's own discards still to come)
    boolean cardPlayed = false; for (V4Turns.Ev e : log.events) if (e.kind == V4Turns.Kind.PLAY && card(e.what) != null) cardPlayed = true;
    Side joinSide = live && known == null && conv.allDealt && conv.active != null && cardPlayed ? conv.active : null;
    joinCard = joinSide != null ? conv.midCard : null;
    if (joinCard != null) { midSide = v4side(joinSide); joinV4 = midSide; }
    cut();
    res.v4ids.putAll(v4); res.steps = log.steps;
    if (turns.isEmpty() && !live) { res.problem = "no turns found"; return; }
    g = known != null ? Game.replay(sc, known) : new Game(sc, new Random(0));
    g.steerDie = () -> {
      if (rollLeft == 0) { unlogged++; return miss(); }   // this throw's log roll has no more dice: a miss, never the next roll's
      Face f = dice.pollFirst(); if (f == null) { unlogged++; f = miss(); } else take();
      if (rollLeft > 0) rollLeft--;
      return f;
    };
    g.steerRoll = n -> {
      if (n < 0) { rollLeft = -1; return; }
      int[] h = segs.peekFirst();
      if (h != null && h[1] > 0 && h[0] > h[1]) { for (int i = h[1]; i < h[0]; i++) dice.pollFirst(); segs.pollFirst(); excess += h[0] - h[1]; h = segs.peekFirst(); }   // the last roll's dice beyond what the rules gave it: discounted
      rollLeft = h == null ? -1 : h[0] - h[1];
    };
    g.steerCard = () -> { Card w = wantCards.pollFirst(); if (System.getProperty("v4.dealdbg") != null) System.out.println("      steerCard " + w + " left " + wantCards.size()); return w; };
    g.steerTac = () -> { Tactician w = wantTacs.pollFirst(); if (System.getProperty("v4.tacdbg") != null) System.out.println("      steerTac " + w + " left " + wantTacs); return w; };
    if (log.epic) g.steerTacFor = sd -> { Deque<Tactician> q = sideTacs.get(sd); Tactician w = q != null && !q.isEmpty() ? q.pollFirst() : wantTacs.pollFirst(); if (System.getProperty("v4.tacdbg") != null) System.out.println("      steerTac " + sd + " " + w + " left " + wantTacs + " " + sideTacs); return w; };
    g.steerHandCard = hand -> { for (Iterator<Card> it = handPicks.iterator(); it.hasNext(); ) { Card c = it.next(); if (hand.contains(c)) { it.remove(); return c; } } return null; };
    if (known != null) {   // the game so far is given (the live bridge): only the turns begun after its last step are read
      res.turnStart = new ArrayList<>(known); res.turnStartStep = knownStep; res.turnStartQueue = 0;
      // the deal's discard (Napoleon's extra card) still open when the bridge began: the log's discard, else wait for it
      for (int k = 0; k < 10 && g.decision() != null; k++) {
        Decision d = g.decision(); if (d.msg == null || !"prompt.dealDiscard".equals(d.msg.key)) break;
        Action a = dealDiscard(d);
        if (a == null) { res.waiting = "the deal's discard"; break; }
        String head = ueQueue.peekFirst();
        if (head != null && head.equals(a.encode())) { ueQueue.pollFirst(); res.queueUsed++; }
        if (!tryApply(a)) break;
      }
      int prevTo = knownStep;
      for (Turn t : turns) {
        if (t.from <= knownStep) continue;
        if (g.phase() == Game.Phase.OVER || res.waiting != null) break;
        res.turnStart = g.encodedHistory(); res.turnStartStep = prevTo; res.turnStartQueue = res.queueUsed; prevTo = t.to;
        cur = t;
        open = t == turns.get(turns.size() - 1) && (!ended(t) || drawsDue() || scoutPending(t.v4side) || napDiscardPending(t));
        if (!open) res.turns++;
        playTurn(t);
      }
      res.drawsDue = drawsDue();
      res.game = g;
      return;
    }
    // the deal, as the log dealt it: the hands just before the first card (the engine deals TOP, then BOTTOM)
    int before = turns.isEmpty() ? log.steps : turns.get(0).from - 1;
    // (Epic v4 deals in the step that opens the first turn, and Napoleon's discard follows it: the hands as last dealt
    // before the first card is played)
    if (!turns.isEmpty() && log.handAt("French", before).isEmpty() && log.handAt("Allies", before).isEmpty()) {
      int last = turns.get(0).cardStep > 0 ? turns.get(0).cardStep - 1 : turns.get(0).to;
      for (int k = before + 1; k <= last; k++) if (!log.handAt("French", k).isEmpty() || !log.handAt("Allies", k).isEmpty()) { dealStep = k; break; }
      if (dealStep > 0) before = dealStep;
    }
    for (Side s : Side.values()) {
      int w0 = wantCards.size();
      for (String c : log.handAt(v4side(s), before)) if (c.startsWith("C:")) { Card k = card(c.substring(2)); if (k != null) wantCards.add(k); }
      // (a card the deal gave and the side discarded before its first card, Napoleon's extra card: dealt too)
      int first = turns.isEmpty() ? before : turns.get(0).cardStep > 0 ? turns.get(0).cardStep : turns.get(0).to;
      if (turns.isEmpty() ? live : turns.get(0).from - 1 <= before) for (V4Turns.CardMove c : log.cards) if (c.step <= Math.min(before, first) && c.cardType.equals("Command") && v4side(s).equals(V4Turns.handSide(c.fromMap)) && c.toDeck != null && c.toDeck.contains("Discard")) { Card k = card(c.name); if (k != null) wantCards.add(k); }
      // (a log dealing Napoleon's side its plain hand is read without the Iconic Commander, else the extra card comes off
      // the Courier Rack's deal: Ligny, 4.0.0a18)
      Integer hand = sc.cards.get(s);
      if (log.epic && "NAPOLEON".equals(sc.iconic.get(s)) && hand != null && wantCards.size() - w0 == hand && !sc.deal.containsKey(s)) conv.options.add(Game.ICONIC_OFF + "NAPOLEON");
    }
    if (log.epic) for (String c : log.rackAt(before)) { Card k = card(c.substring(2)); if (k != null) wantCards.add(k); }   // Epic: the Courier Rack, dealt after the hands
    if (System.getProperty("v4.dealdbg") != null) System.out.println("    deal at " + before + ": " + wantCards + " rack " + log.rackAt(before));
    {   // (a side the log deals fewer Tactician cards than the scenario gives: a card the log never shows fills its place,
        // so the next side's cards still go to it; the opening's hand fix takes the filler back)
      // (the filler: a card the log never shows, else the one it first shows latest; never one of the dealt cards)
      Map<Tactician, Integer> firstSeen = new EnumMap<>(Tactician.class);
      for (V4Turns.CardMove c : log.cards) { Tactician k = tactician(c.name); if (k != null) firstSeen.putIfAbsent(k, c.step); }
      Set<Tactician> dealt = EnumSet.noneOf(Tactician.class);
      for (Side s : Side.values()) for (String c : log.handAt(v4side(s), before)) if (c.startsWith("T:")) { Tactician k = tactician(c.substring(2)); if (k != null) dealt.add(k); }
      List<Tactician> fl = new ArrayList<>(); for (Tactician k : Tactician.values()) if (k.count > 0 && !dealt.contains(k)) fl.add(k);
      fl.sort((x, y) -> Integer.compare(firstSeen.getOrDefault(y, Integer.MAX_VALUE), firstSeen.getOrDefault(x, Integer.MAX_VALUE)));
      Deque<Tactician> fill = new ArrayDeque<>(fl);
      for (Side s : Side.values()) {
        int n = 0; for (String c : log.handAt(v4side(s), before)) if (c.startsWith("T:")) { Tactician k = tactician(c.substring(2)); if (k != null) { wantTacs.add(k); n++; } }
        if (n > 0) for (int i = n; i < sc.tactician.getOrDefault(s, 0) && !fill.isEmpty(); i++) wantTacs.add(fill.pollFirst());
      }
    }
    // (Epic v4: Mother Russia's dice, rolled before the deal, and the paper blocks and Cossacks the log put down)
    final int mrAt = before;
    // (v4.2.11 too, 29 Dec 2026: the side rolls its Paper Strength Store's dice with the dice buttons before its first card)
    if (log.epic || !sc.motherRussia.isEmpty()) for (V4Turns.Ev e : log.events) if (e.kind == V4Turns.Kind.ROLL && e.step <= mrAt && !e.faces.isEmpty() && (turns.isEmpty() || e.step < turns.get(0).from)) { dice.addAll(e.faces); segs.addLast(new int[] { e.faces.size(), 0 }); }
    if (live) {
      // a live game (the bridge, the watcher): flags a unit could ignore are always the player's own question, as in v4.
      // A game read from a log asks them (the log answers); the UE player's game, replaying the same history without the
      // log, would otherwise skip them (AUTO_IGNORE, SHORT_IGNORE: games not steered by a log) and the two games part
      // (the bridge test, 21 Dec 2026)
      Action st = Game.startAction(conv.options);
      List<String> args = new ArrayList<>(st.args); args.remove("AUTO_IGNORE"); args.remove("SHORT_IGNORE");
      args.add(Game.HOLD_END);   // and a turn ends with its player's End Turn, as in v4 (Mark, 21 Dec 2026)
      g.apply(new Action(Action.Type.CONCEDE, args.toArray(new String[0])));
    } else g.start(conv.options);   // (a game that deals after its pre-battle steps takes the rest of the queues then)
    // pre-battle steps (Mother Russia and the like): answered as passively as the rules allow
    for (int k = 0; k < 200 && g.decision() != null && g.decision().kind != Decision.Kind.PLAY_CARD && g.phase() != Game.Phase.OVER; k++) { Action a = dealDiscard(g.decision()); if (a == null && live && g.decision().msg != null && "prompt.dealDiscard".equals(g.decision().msg.key)) break;   /* (a live room: the player's own discard, still to come) */ if (a == null) a = motherRussia(g.decision(), mrAt); if (a == null && live && g.decision().msg != null && g.decision().msg.key.startsWith("prompt.motherRussia")) { res.waiting = (ueSide != null && g.decision().side == ueSide ? "ue " : "v4 ") + "Mother Russia"; preBattleWait = true; break; }   /* (a live room: the roll or its counters still to come) */ if (a == null) a = guerrillaSection(g.decision()); if (a == null) a = passive(g.decision()); if (System.getProperty("v4.dealdbg") != null) System.out.println("      pre-battle " + g.decision().kind + " " + (g.decision().msg == null ? "" : g.decision().msg.key) + " " + g.decision().side + " -> " + a); if (a == null || !tryApply(a)) break; }
    if (dealStep > 0 && !turns.isEmpty()) before = turns.get(0).cardStep > 0 ? turns.get(0).cardStep - 1 : before;   // (the hands once the deal's discards are made)
    // a room's game under way: the position brought over whole, as the room's game has it (units, banners, hands, the
    // discard pile and so the draw deck, the side on turn), so the cards drawn from here on are cards v4's deck holds
    if (joinSide != null && !tryApply(override("CONVERT", "v4", conv.payload))) note("joined: the room's position could not be brought over");
    if (joinSide != null) {   // the side on turn in the room's game, and the card it has played
      Decision jd = g.decision();
      if (jd != null && jd.kind == Decision.Kind.PLAY_CARD && g.active() != joinSide) tryApply(override("PHASE", "TURN", joinSide.name()));
      jd = g.decision();
      if (joinCard != null && jd != null && jd.kind == Decision.Kind.PLAY_CARD && g.active() == joinSide) {
        if (!g.hand(joinSide).contains(joinCard)) handFix(joinSide, joinCard);   // (the brought-over hand has it back already)
        if (!tryApply(new Action(Action.Type.PLAY_CARD, joinCard.name()))) note("joined: the card " + joinCard.title + " could not be played");
      }
    }
    if (System.getProperty("v4.dealdbg") != null) System.out.println("    dealt: TOP " + g.hand(Side.TOP) + " BOTTOM " + g.hand(Side.BOTTOM) + (log.epic ? " rack " + g.rack() : "") + " options " + conv.options);
    syncUnits(before, "opening");
    boolean dealt = false; for (Side sd : Side.values()) dealt |= !g.hand(sd).isEmpty();
    // a live room whose players have not drawn yet (Mark, 28 Dec 2026: 11 "discarded from … hand — v4" lines before the
    // draw): the battle is shown with no cards dealt, quietly, not with UE's own deal discarded; the room's deal is read
    // when it comes, in a reading of its own
    boolean v4Dealt = false; for (Side sd : Side.values()) for (String w : log.handAt(v4side(sd), before)) if (w.startsWith("C:") || w.startsWith("T:")) v4Dealt = true;
    if (dealt && live && !v4Dealt && joinSide == null && turns.isEmpty() && tryApply(override("UNDEAL"))) dealt = false;
    if (dealt) { wantCards.clear(); wantTacs.clear(); sideTacs.clear(); syncHands(before); }
    res.turnStart = g.encodedHistory(); res.turnStartStep = turns.isEmpty() ? log.steps : turns.get(0).from - 1;
    int prevTo = res.turnStartStep;
    for (Turn t : turns) {
      if (live && g.phase() != Game.Phase.OVER) { res.turnStart = g.encodedHistory(); res.turnStartStep = prevTo; }
      prevTo = t.to;
      if (g.phase() == Game.Phase.OVER) { note("the game is over in UE (banners " + g.banners(Side.TOP) + "-" + g.banners(Side.BOTTOM) + ") with " + (turns.size() - turns.indexOf(t)) + " turns of the log left"); res.unread += turns.size() - turns.indexOf(t); break; }
      cur = t;
      open = live && t == turns.get(turns.size() - 1) && (!ended(t) || drawsDue() || scoutPending(t.v4side) || napDiscardPending(t));
      if (!open) res.turns++;
      playTurn(t);
    }
    for (Turn t : turns) for (Roll r : t.rolls) { res.rollsLog++; if (r.used) res.rollsUsed++; if (r.aside) res.rollsAside++; }
    res.unloggedDice = unlogged;
    res.drawsDue = live && drawsDue();
    res.game = g;
  }
  String v4side(Side s) { return s == french ? "French" : "Allies"; }
  /** The step Epic v4 dealt the hands in, when it is the first turn's own step (else 0). */
  int dealStep;
  final Set<Integer> dealDiscards = new HashSet<>();
  /** Epic v4's pre-battle Guerrilla counter, "allocates a Guerrilla counter to screen Left": the section it went to. */
  int guerrillaSeen;
  Action guerrillaSection(Decision d) {
    if (d.kind != Decision.Kind.RESPOND || d.options.stream().noneMatch(o -> o.startsWith("SEC:"))) return null;
    int n = 0;
    java.util.regex.Pattern p = java.util.regex.Pattern.compile("allocates a Guerrilla counter to screen (Left|Right|Center)");
    for (V4Turns.Ev e : log.events) {
      if (e.kind != V4Turns.Kind.CHAT || e.text == null) continue;
      java.util.regex.Matcher m = p.matcher(e.text); if (!m.find()) continue;
      if (n++ < guerrillaSeen) continue;
      Board.Flank f = epicSection(d.side, m.group(1).equals("Center") ? "CENTER" : "SCREEN_" + m.group(1).toUpperCase());
      if (f == null || !d.options.contains("SEC:" + f.name())) return null;
      guerrillaSeen++; return new Action(Action.Type.RESPOND, "SEC:" + f.name());
    }
    return null;
  }
  /** A discard after the deal (Napoleon, Iconic: one card more, then one discarded) as the log made it, else null. */
  Action dealDiscard(Decision d) {
    if (d.kind != Decision.Kind.CHOOSE_CARD || d.msg == null || !"prompt.dealDiscard".equals(d.msg.key) || (turns.isEmpty() && !live)) return null;
    int last = turns.isEmpty() ? Integer.MAX_VALUE : turns.get(0).cardStep > 0 ? turns.get(0).cardStep : turns.get(0).to;   // (a live room before the first card: any discard so far)
    for (int i = 0; i < log.cards.size(); i++) {
      V4Turns.CardMove c = log.cards.get(i);
      if (c.step > last || dealDiscards.contains(i) || !c.cardType.equals("Command") || !v4side(d.side).equals(V4Turns.handSide(c.fromMap)) || c.toDeck == null || !c.toDeck.contains("Discard")) continue;
      Card k = card(c.name); if (k == null || !d.cards.contains(k)) continue;
      // taken back (an Undo in v4, the bridge's Back: the card goes back to the hand): not the discard
      boolean back = false;
      for (int j = i + 1; j < log.cards.size() && !back; j++) { V4Turns.CardMove b = log.cards.get(j); if (b.step <= last && b.name.equals(c.name) && b.fromDeck != null && b.fromDeck.contains("Discard") && V4Turns.handSide(c.fromMap).equals(V4Turns.handSide(b.toMap))) back = true; }
      if (back) { dealDiscards.add(i); continue; }
      dealDiscards.add(i); return new Action(Action.Type.CHOOSE_CARD, k.name());
    }
    return null;
  }
  /** Whether the log has the turn's own End Turn. */
  /** At the log's end a side's Command hand is short: the turn's draws (End Turn, First Strike's replacement) are still to come. */
  /** The card on the table when the room was joined, and its side (v4's), else null. */
  Card joinCard; String joinV4;
  boolean drawsDue() { return drawsDue(null); }
  /** Epic v4: the side's Scout Draw window still holds cards it has not picked from (its turn's end goes on after the
   *  pick; the bridge test, 27 Dec 2026: read before it, the first card was kept). */
  /** Epic v4: Napoleon's Scout at the turn's end ("must now discard any Command card"): the side's discard from the hand
   *  has not come yet (the bridge test, 28 Dec 2026: read before it, the hand kept a card too many). */
  boolean napDiscardPending(Turn t) {
    if (!log.epic) return false;
    int at = -1;
    for (int i = Math.max(0, t.endAct - 1); i <= log.steps; i++) for (String c : log.save.chats(i)) if (c.contains("must now discard any Command card") && c.contains(t.v4side)) at = i;
    if (at < 0) return false;
    for (V4Turns.CardMove c : log.cards) if (c.step >= at && "Command".equals(c.cardType) && t.v4side.equals(V4Turns.handSide(c.fromMap)) && c.toDeck != null && c.toDeck.contains("Discard")) return false;
    return true;
  }
  boolean scoutPending(String v4side) {
    int n = 0; String w = v4side + " Scout Draw Window";
    for (V4Turns.CardMove c : log.cards) { if (w.equals(c.toMap)) n++; if (w.equals(c.fromMap)) n--; }
    return n > 0;
  }
  /** The same, a card on a Square Track (out of the hand, not a draw due) counted as held, as the game shows it. */
  boolean drawsDue(Game held) {
    int end = Integer.MAX_VALUE - 1;
    // (the side whose card was on the table when the room was joined holds it until its turn ends)
    boolean joinOpen = joinV4 != null; if (joinOpen) for (V4Turns.Ev e : log.events) if (e.kind == V4Turns.Kind.END && joinV4.equals(e.side)) joinOpen = false;
    for (Side sd : Side.values()) {
      int n = 0; for (String w : log.handAt(v4side(sd), end)) if (w.startsWith("C:")) n++;
      if (joinOpen && v4side(sd).equals(joinV4)) n++;
      if (held != null) { Card[] sq = held.squareTrack(sd); if (sq != null) for (Card c : sq) if (c != null) n++; }
      if (legalHand(sd) > 0 && n < legalHand(sd)) return true;
    }
    return false;
  }
  /** A roll the turn's card makes as it is played (Rally's, Élan's), not a fight's: a fight with no dice yet does not
   *  take it (the bridge test, 25 Dec 2026: Rally, a move, then an attack whose dice wait for the v4 player's answer). */
  boolean playRoll(Turn t, Roll r) {
    for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY && e.step < r.ev.step && r.ev.step - e.step <= 3) { Card c = card(e.what); if (c == Card.RALLY || c == Card.ELAN) return true; }
    return false;
  }
  static boolean ended(Turn t) { for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.END && t.v4side.equals(e.side)) return true; return false; }
  /** An open turn's fights that are over in the log: all but the last one begun, which may still be rolling. */
  int doneFights(Turn t) {
    if (open && ueSide != null) {   // the bridge: a fight is read once its attack is rolled (the rest waits on evidence)
      // (or once the log goes on past it: a later fight, or the v4 player's End Turn: an attacker that First Strike took
      // off the battlefield rolls nothing; the bridge test, 25 Dec 2026)
      int n = 0; boolean over = ended(t);
      for (int i = 0; i < t.fights.size(); i++) { if (t.fights.get(i).attackRoll == null && !over && i == t.fights.size() - 1) break; n++; }
      return n;
    }
    return open ? Math.max(0, t.fights.size() - 1) : t.fights.size();
  }
  /** The log as it stood just before the first Command card was played (a log may open on an empty battlefield and set
   *  the scenario up in its first steps: the logs the UE module makes for v4). */
  VassalSave startSave() {
    try {
      VassalSave s = VassalSave.read(new File(fileFor));
      int first = 0;
      for (V4Turns.Ev e : log.events) if (e.kind == V4Turns.Kind.PLAY && card(e.what) != null) { first = e.step - 1; break; }
      if (first > 0) s.playTo(first);
      else if (live && log.epic) s.playToEnd();   // (a live room, no card played yet: the battle as it stands, Mother Russia's counters down)
      return s;
    } catch (Exception e) { throw new IllegalStateException(e); }
  }
  String fileFor;

  // ------------------------------------------------------------------ one turn

  int rollIx; Fight fight; int fightIx;
  final Set<Integer> moved = new HashSet<>();
  /** This turn's units the log moves that the card's orders did not reach. */
  final Set<Integer> unordered = new HashSet<>();
  /** Units whose card order was taken back for a Leader Bonus Orders the log played on their Leader: not ordered by the card again. */
  final Set<Integer> lboHold = new HashSet<>();

  /** A unit of the side on turn that the log moves after the turn's first battle die, from a hex no fight attacked from
   *  or targeted (not a retreat, an advance or a fight's own move): a move made too late. */
  /** A unit of turn side t that the log moved onto hex h after the turn's first dice (by step s). */
  boolean lateTo(Turn t, Hex h, int s) {
    if (h == null) return false;
    for (Piece q : g.pieces()) if (q.side == t.side && !q.isLeader() && h.equals(logHex(q, s)) && movedAfterDice(q, s)) return true;
    return false;
  }
  /** A unit on a hex a fight the rules refused (its dice set aside) was aimed at, this turn. */
  boolean asideTarget(Piece p) {
    if (cur == null || p.hex == null) return false;
    for (Fight f : cur.fights) if (f.attackRoll != null && f.attackRoll.aside && f.target != null && p.hex.equals(f.target.hex)) return true;
    return false;
  }
  boolean asideAttacker(Piece p) {
    if (cur == null || p.hex == null) return false;
    for (Fight f : cur.fights) if (f.attackRoll != null && f.attackRoll.aside && f.attack != null && p.hex.equals(f.attack.hex)) return true;
    return false;
  }
  boolean movedAfterDice(Piece p, int s) {
    if (cur == null || p.side != cur.side) return false;
    int first = -1;
    for (Fight f : cur.fights) for (Roll r : f.rolls) if (!r.check && (first < 0 || r.ev.step < first)) first = r.ev.step;
    if (first < 0 || first > s) return false;
    Hex was = logHex(p, first - 1), now = logHex(p, s);
    if (was == null || now == null || was.equals(now)) return false;
    for (Fight f : cur.fights) {
      // a fight from or at the old hex: an advance or a retreat (a fight from the new hex came after the late move)
      if (f.attack != null && f.attack.hex != null && f.attack.hex.equals(was)) return false;
      if (f.target != null && f.target.hex != null && f.target.hex.equals(was)) return false;
    }
    return true;
  }
  final EnumMap<Side, List<Card>> trackTurn = new EnumMap<>(Side.class);   // the square tracks when the turn began
  /** A unit of the side not on turn that the log moves in this turn though no fight touched it (its own advance, made late). */
  boolean movedOffTurn(Piece p, int s) {
    if (cur == null || p.side == cur.side || p.isLeader()) return false;
    Hex was = logHex(p, cur.from - 1), now = logHex(p, s);
    if (was == null || now == null || was.equals(now) || !was.equals(p.hex)) return false;
    for (Fight f : cur.fights) if (f.target != null && f.target.hex != null && f.target.hex.equals(was)) return false;
    return true;
  }
  int msgTurn;      // the engine's log messages when the turn began
  /** The engine found no room for all of this unit's retreat in the turn (each hex short cost a block). */
  boolean shortRetreat(Piece p) { return engineSaid(p, "log.cannotRetreatWhy", "log.cannotRetreatHexes"); }
  /** The engine logged one of these lines about the piece in the turn. */
  boolean engineSaid(Piece p, String... keys) {
    List<ccue.engine.Msg> m = g.logMsgs();
    for (int i = Math.min(msgTurn, m.size()); i < m.size(); i++) {
      ccue.engine.Msg x = m.get(i);
      if (Arrays.asList(keys).contains(x.key) && x.args.length > 0 && x.args[0] instanceof ccue.engine.Msg.Ref && ((ccue.engine.Msg.Ref) x.args[0]).id() == p.id) return true;
    }
    return false;
  }
  int excessTurn;   // the excess dice count when the turn began
  /** Epic v4 March Move stars already read as a March Move. */
  final Set<int[]> marchUsed = Collections.newSetFromMap(new IdentityHashMap<>());
  void playTurn(Turn t) {
    int corr0 = corrections, unl0 = unlogged, note0 = res.notes.size(); excessTurn = excess; msgTurn = g.logMsgs().size(); wasOrdered.clear(); underFights.clear(); for (Side sd : Side.values()) trackTurn.put(sd, Arrays.asList(g.squareTrack(sd)));
    if (log.epic && System.getProperty("v4.rackdbg") != null) System.out.println("    rack T" + t.number + " " + t.v4side + " from " + t.from + ": UE " + g.rack() + " log " + log.rackAt(t.from) + "\n      UE T" + g.hand(Side.TOP) + g.tacticianHand(Side.TOP) + " B" + g.hand(Side.BOTTOM) + g.tacticianHand(Side.BOTTOM) + "\n      log " + log.handAt("Allies", t.from) + " / " + log.handAt("French", t.from));
    // steps the turn opens with before its card (a reply still owed, a start-of-turn choice): answered from the log
    for (int k = 0; k < 30 && g.phase() != Game.Phase.OVER && !t.mid; k++) {
      Decision d0 = g.decision(); if (d0 == null || d0.kind == Decision.Kind.PLAY_CARD) break;
      if (TRACE != null && TRACE.equals(t.v4side + t.number)) System.out.println("    (before card) " + d0.kind + " " + d0.side + " " + d0.options);
      if (dice.isEmpty()) for (Roll r : t.preRolls) if (!r.used && (r.side == d0.side || r.side == null)) { load(r); break; }
      Action a = choose(t, d0, new HashSet<>()); if (a == null) a = passive(d0);
      if (a == null || !tryApply(a)) { Action r = ccnue.engine.RandomPlayer.choose(g, new Random(k)); if (r == null || !tryApply(r)) break; }
    }
    clearDice();
    Decision d = g.decision();
    // the log's side plays while the game waits for the other side's card (v4 lets anyone move first, or twice): a
    // Rules note, then the log is followed, so the turn's moves are still judged (Mark's first live test, 8 Dec 2026:
    // the Prussians moved first at Auerstädt and a Cuirassier's 4-hex move went unread with the turn skipped)
    if (d != null && d.kind == Decision.Kind.PLAY_CARD && g.active() != t.side && !implicitFirst) {
      Side other = g.active();
      String reason = t == turns.get(0) && g.turnNumber() <= 1
        ? "the " + sideLabel(other) + " player moves first in this battle"
        : "the players take turns: after the " + sideLabel(t.side) + " turn it is the " + sideLabel(other) + " player's turn";
      if (tryApply(override("PHASE", "TURN", t.side.name()))) { correction(reason, null); d = g.decision(); }
    }
    if (!t.mid && (d == null || d.kind != Decision.Kind.PLAY_CARD || g.active() != t.side)) {
      note("the game waits for " + (d == null ? "nothing" : d.kind + " by " + d.side) + ", not " + t.side + "'s card: turn skipped");
      res.skipped++; syncUnits(t.to, "turn skipped"); syncHands(t.to); res.turnLines.add("T" + t.number + " " + t.v4side + ": skipped"); return;
    }
    // the cards the log drew this turn, in the order it drew them, for the engine's draws
    if (t != turns.get(0)) { wantCards.clear(); wantTacs.clear(); sideTacs.clear(); }   // (the first turn: the deal's cards first, if the game deals as the battle begins)
    // cards taken from a hand that were not played (a square's card, a card lost at random), in the log's order
    handPicks.clear();
    for (V4Turns.CardMove c : log.cards) if (c.step >= t.from && c.step <= t.to && c.cardType.equals("Command") && c.fromHand() && !c.toHand()) {
      boolean played = false; for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY && e.step == c.step && c.name.equals(e.what)) played = true;
      Card k = card(c.name); if (!played && k != null) handPicks.add(k);
    }
    // (the other side's draws in the turn, First Strike's replacement, come before the side's own draws at its end)
    List<Card> own = new ArrayList<>(), late = new ArrayList<>(), other = new ArrayList<>(), rackIn = new ArrayList<>();
    for (V4Turns.CardMove c : log.cards) if (drawOfTurn(t, c) && (c.fromDrawDeck() || reshuffleDraw(c))) {
      // a card drawn and put straight back on the draw deck (drawn too early, before a reshuffle): not a draw
      boolean back = false;
      for (V4Turns.CardMove b : log.cards) if (b.step > c.step && b.step <= t.to && b.name.equals(c.name) && b.fromMap.equals(c.toMap) && b.toDeck != null && !b.toDeck.contains("Discard") && (b.toDeck.contains("Deck") || b.toDeck.contains("Draw"))) back = true;
      if (back) continue;
      if (c.cardType.equals("Command")) {
        Card k = card(c.name); if (k == null) continue;
        if ("Courier Rack".equals(c.toMap)) { rackIn.add(k); continue; }   // (Epic: the rack is refilled after the hand's draws)
        if (v4side(t.side.other()).equals(V4Turns.handSide(c.toMap))) { if (fsBy(t, t.side.other())) other.add(k); }   // (any other draw of his in the turn: the players' own fix, made at the turn's end)
        else if (c.step >= t.endAct) late.add(k); else own.add(k);
      }
      else {
        Tactician k = tactician(c.name); if (k == null) continue;
        Side to = sideOfHand(c.toMap);
        if (log.epic && to != null && c.step >= t.endAct) { sideTacs.computeIfAbsent(to, x -> new ArrayDeque<>()).add(k); continue; }   // (Epic v4 deals the turn's end in its own order: each side's draws in that side's order)
        if ((t.card == Card.ELAN || t.rackCard == Card.ELAN) && c.step >= t.endAct) elanTacs.add(new Object[] { to, k }); else wantTacs.add(k);
      }
    }
    // Élan: each side draws a Tactician card, the engine in its own side order (v4: the player first)
    // (one each: a side's further Tactician cards at the turn's end, Epic's Corps Command Stars, come after them)
    List<Object[]> elanMore = new ArrayList<>();
    for (Side sd : Side.values()) { boolean one = false; for (Object[] x : elanTacs) if (x[0] == sd) { if (!one || !log.epic) wantTacs.add((Tactician) x[1]); else elanMore.add(x); one = true; } }
    for (Object[] x : elanTacs) if (x[0] == null) wantTacs.add((Tactician) x[1]);
    for (Object[] x : elanMore) wantTacs.add((Tactician) x[1]);
    elanTacs.clear();
    wantCards.addAll(own); wantCards.addAll(other); wantCards.addAll(late); wantCards.addAll(rackIn);
    boolean ok = true;
    if (t.mid) { }   // rejoined inside the turn: its card was played before the log began
    else if (ueSide != null && t.side == ueSide) {   // the bridge: the UE player's own turn, as UE played it (the card first)
      // (Epic: a Courier Rack card taken first, then the hand card: both plays from the queue)
      int turn0 = g.turnNumber();
      for (int k = 0; k < 3 && ok && res.waiting == null; k++) {
        Decision dc = g.decision();
        if (dc == null || dc.kind != Decision.Kind.PLAY_CARD || dc.side != ueSide || k > 0 && g.turnNumber() != turn0) break;
        ok = fromQueue(t, dc);
      }
    }
    else if (t.card == null && open) ok = false;   // the turn has only begun: its card is not on the table yet
    else if (t.card == null) { note("no Command card played in the log"); ok = false; }
    else {
      if (!g.hand(t.side).contains(t.card)) { handFix(t.side, t.card); }
      // rolls the side made before its first fight (Elan's and Rally's rolls, made as the card is played): the first dice
      for (Roll r : t.rolls) if (!r.check && !r.used && !t.preRolls.contains(r) && r.side == t.side && r.ev.step < t.moveEnd && !inFight(t, r)) load(r);
      if (log.epic) ok = epicPlay(t);
      else if (!tryApply(new Action(Action.Type.PLAY_CARD, t.card.name()))) ok = false;
    }
    int before = g.encodedHistory().size(); lastStep = before; turnAt = g.turnNumber();
    if (ok) ok = drive(t);
    // (the bridge, the UE player's own turn: its end is the hidden player's to make, once the reading has it)
    // (not when the log has that End Turn and every draw of it: a hand short only by a card on the Square Track kept the
    // turn open: the bridge test, 25 Dec 2026)
    if (open && g.phase() != Game.Phase.OVER && (g.active() != t.side || g.turnNumber() != turnAt) && !(ueSide != null && t.side == ueSide) && !(ended(t) && !drawsDue(g))) {
      // the turn ended by itself (no fight left to make): its end is the player's own, still to come in the log (his End
      // Turn, the cards he draws), so the game is taken back to just before the step that ended it
      List<String> h = g.encodedHistory();
      int keep = lastStep;
      if (keep < before) keep = before;
      Game back = Game.replay(g.scenario, h.subList(0, keep));
      if (back != null) { g = back; stopped = true; }
    }
    if (open) {   // read as far as the log goes: nothing more is judged until the turn goes on
      clearDice();
      res.openTurn = "T" + t.number + " " + t.v4side;
      res.turnLines.add("T" + t.number + " " + t.v4side + " " + (t.card == null ? "?" : t.card.title) + ": open (" + (stopped ? "read to the log's last checkpoint" : "read") + ")");
      return;
    }
    // fights the log rolls dice for that the rules never offered (the turn's combat was over): why not
    for (Fight f : t.fights) if (f.attackRoll != null && !f.attackRoll.used && fightIx <= t.fights.indexOf(f)) {
      Hex ah = f.attack.hex, th = f.target == null ? null : f.target.hex;
      Piece a = ah == null ? null : at(ah, t.side), tg = th == null ? null : at(th, t.side.other());
      if (a != null && a.isLeader()) { Piece u = g.unitAt(a.hex); if (u != null && u.side == t.side) a = u; }
      boolean again = false; for (Fight e : t.fights) if (e != f && e.from < f.from && e.attackRoll != null && e.attackRoll.used && !e.attackRoll.aside && ah != null && ah.equals(e.attack.hex)) again = true;
      if ((f.attack.what == null || f.attack.what.isEmpty()) && th != null && a != null && (a.battled || again)) { Piece u = looseAttacker(t, th); if (u != null) { a = u; again = false; } }
      boolean lateIn = false; if (tg == null && th != null) for (Piece q : g.pieces()) if (q.side != t.side && th.equals(logHex(q, f.from)) && movedOffTurn(q, f.from)) lateIn = true;
      String why = a == null && retreatedFrom(t, ah, f.from) ? "a unit that takes a flag it cannot ignore must retreat, so it could not advance and make a bonus combat" : a == null && underNear(ah, f.from) ? "the dice the players did not roll count as misses, so there was no advance and no bonus combat after it" : a == null ? (lateTo(t, ah, f.from) ? "every move is made before the first battle, so a unit moved onto that hex after the dice could not attack from it" : "no unit of the side to attack from that hex") : tg == null ? (lateIn ? "a unit moves only in its own side's turn, so the target was not on that hex" : "no enemy unit on the target hex") : a.battled || again ? "a unit battles once a turn; a bonus combat follows only a Momentum Advance" : !a.ordered && !wasOrdered.contains(a.id) ? "only an ordered unit may battle" : a.type != null && Math.max(a.moved, logMoved(t, a, f.from)) > a.type.moveBattle ? moveBattleWhy(a) : rangeWhy(a, th);
      if (takenBack(t, f)) note("players' own fix or no effect: a fight the rules do not allow left nothing on the board (" + why + ")");
      else correction(why, (a == null ? "?" : a.toString()) + " at " + th);
      f.attackRoll.used = true; f.attackRoll.aside = true;
    }
    if (g.active() == t.side && g.phase() != Game.Phase.OVER) finish(t);
    clearDice();
    // (the other player took the turn's last hits only after its End Turn, before the next card: the board as they left it)
    int us = t.to;
    { int ti = turns.indexOf(t); Turn nx = ti >= 0 && ti + 1 < turns.size() ? turns.get(ti + 1) : null;
      if (nx != null && nx.cardStep > t.to + 1) {
        int last = t.to; boolean onlyHits = true;
        for (V4Turns.Ev e : nx.evs) { if (e.step >= nx.cardStep) break; if (e.kind == V4Turns.Kind.HITS && e.side != null && sideOf(e.side) != t.side) last = e.step; else if (e.kind != V4Turns.Kind.CHAT) { onlyHits = false; break; } }
        if (onlyHits) us = last;
      } }
    syncSide = t.side; syncUnits(us, null); syncSide = null;
    // the log stops inside this turn (no "ends turn"): the turn's draws never came, so the hands are not compared
    boolean ended = false; for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.END && t.v4side.equals(e.side)) ended = true;
    if (ended || t.to < log.steps) {
      // Epic v4: a Tactician card its turn end did not deal is drawn from the hand just after (EpicPlay, players alike),
      // before the next card is played: the hands as they stand then
      int hs = t.to; int ti = turns.indexOf(t); Turn nx = ti >= 0 && ti + 1 < turns.size() ? turns.get(ti + 1) : null;
      if (log.epic && nx != null && nx.cardStep > t.to + 1) hs = nx.cardStep - 1;
      syncHands(hs);
    }
    syncBanners(t.to);
    if (implicitFirst && t == turns.get(0)) {   // begun before the log: only its end is seen, so it is not judged
      for (int i = res.notes.size() - 1; i >= note0; i--) res.notes.set(i, "T" + t.number + " " + t.side + ": (begun before the log) " + res.notes.get(i).replaceFirst("^T\\d+ \\w+: ", ""));
      for (int i = note0; i < res.notes.size(); i++) { String n = res.notes.get(i); java.util.regex.Matcher m = java.util.regex.Pattern.compile("Rules note: ([^(]*?) \\(").matcher(n); if (m.find()) res.reasons.merge(m.group(1), -1, Integer::sum); else if (n.contains(") hand ") && !n.contains("cannot take back")) res.reasons.merge("hand differs from the log", -1, Integer::sum); }
      res.reasons.values().removeIf(v -> v <= 0);
      corrections = corr0; unlogged = unl0; res.unread++; res.turnLines.add("T" + t.number + " " + t.v4side + ": begun before the log, not judged"); return;
    }
    boolean clean = ok && corrections == corr0 && unlogged == unl0;
    for (Fight f : t.fights) if (f.attackRoll != null && !f.attackRoll.used) clean = false;
    if (clean) res.clean++; else res.corrected++;
    String first = ""; for (int i = note0; i < res.notes.size(); i++) if (res.notes.get(i).contains("Rules note") || res.notes.get(i).contains("hand ") || res.notes.get(i).contains("refused")) { first = res.notes.get(i); break; }
    res.turnLines.add("T" + t.number + " " + t.v4side + " " + (t.card == null ? "?" : t.card.title) + ": " + (clean ? "clean" : (corrections - corr0) + " corrections" + (unlogged > unl0 ? ", " + (unlogged - unl0) + " dice not in the log" : "") + (ok ? "" : ", steps refused") + " FIRST " + first));
  }

  /**
   * Epic v4: the turn's two cards as the log played them, the Courier Rack card first if it came first, each given the
   * section the log played it to (EPIC_ONEPASS: a card's section is given with it). A section the engine still asks is
   * answered in {@link #choose} from the same places.
   */
  boolean epicPlay(Turn t) {
    Side s = t.side; Card h = t.card, r = t.rackCard;
    if (r != null && !g.rack().contains(r)) { correction("the Courier Rack card played is one the rack holds", r.title); r = null; }
    if (r != null && t.rackFirst && g.epicOnePass() && g.rackFirstChoices().contains(r)) {
      if (!tryApply(withSec(new Action(Action.Type.PLAY_CARD, r.name(), "RACK"), r, s, t.rackPlace))) return false;
      return tryApply(withSec(new Action(Action.Type.PLAY_CARD, h.name()), h, s, t.cardPlace));
    }
    if (!tryApply(withSec(new Action(Action.Type.PLAY_CARD, h.name()), h, s, t.cardPlace))) return false;
    Decision d = g.decision();
    if (d != null && d.kind == Decision.Kind.CHOOSE_CARD && d.msg != null && "prompt.rackCard".equals(d.msg.key)) {
      Card pick = r != null && d.cards.contains(r) ? r : null;
      if (r == null && open) { res.waiting = "v4 " + d.kind; stopped = true; return false; }   // (a live room: the rack card still to come)
      if (pick == null) { correction("the Courier Rack card goes to another section than the hand card", r == null ? "none played" : r.title); pick = d.cards.isEmpty() ? null : d.cards.get(0); }
      if (pick == null) return false;
      return tryApply(withSec(new Action(Action.Type.CHOOSE_CARD, pick.name()), pick, s, pick == r ? t.rackPlace : null));
    }
    return true;
  }
  /** The section a card was played to (EPIC_ONEPASS: given with it), when the engine asks for one. */
  Action withSec(Action a, Card c, Side s, String place) {
    Board.Flank f = epicSection(s, place);
    if (f != null && g.epicOnePass() && g.epicSectionChoices(c).contains(f)) a.args.add("SEC:" + f.name());
    return a;
  }
  /** Epic v4's place of a card as the side's own section: the top player's Screen Left is his Right (EpicPlay.playKey). */
  static Board.Flank epicSection(Side s, String place) {
    if (place == null) return null;
    if (place.equals("CENTER")) return Board.Flank.CENTER;
    if (!place.startsWith("SCREEN_")) return null;
    boolean left = place.equals("SCREEN_LEFT"); if (s == Side.TOP) left = !left;
    return left ? Board.Flank.LEFT : Board.Flank.RIGHT;
  }

  /** The engine's decisions answered from the log until the turn is over. False if a step had to be guessed. */
  boolean drive(Turn t) {
    rollIx = 0; fight = null; fightIx = 0; moved.clear(); unordered.clear(); lboHold.clear(); battleBackDone.clear(); heldRoll = null;
    boolean ok = true; int guard = 0; Set<String> refused = new HashSet<>();
    if (TRACE != null && TRACE.equals(t.v4side + t.number)) System.out.println("    banners " + g.banners(Side.BOTTOM) + "/" + g.banners(Side.TOP) + " phase " + g.phase() + " tacs T" + g.tacticianHand(Side.TOP) + " B" + g.tacticianHand(Side.BOTTOM) + " discard " + g.tacticianDiscard() + " hands T" + g.hand(Side.TOP) + " B" + g.hand(Side.BOTTOM) + (log.epic ? " rack " + g.rack() : ""));
    while (g.phase() != Game.Phase.OVER && g.active() == t.side && guard++ < 600) {
      Decision d = g.decision(); if (d == null) break;
      if (d.kind == Decision.Kind.PLAY_CARD) break;
      if (ueSide != null) {   // the bridge: the UE player's own answers from the queue; the v4 player's only on the log's evidence
        String head = ueQueue.peekFirst();
        boolean mine = d.side == ueSide, forThem = head != null && head.startsWith("*") && fitsThem(head, d);
        // the UE player's own answer to the v4 player's attack (no reaction, First Strike, a square, a Tactician card): its
        // dice and the attack's are the log's (Mark, 25 Dec 2026; as CCA 0.1.315)
        if (mine && d.kind == Decision.Kind.RESPOND && t.side != ueSide && fight != null && answersAttack(head, d)) {
          if (!answerAttack(t, d)) { ok = false; break; }
          if (res.waiting != null) break;
          continue;
        }
        // the v4 player's attack on a UE unit: a v4 attacker rolls without waiting for a reaction, so once the log has the
        // roll the UE player's answer is no reaction when they have none to make (only the hidden "no reaction" choices);
        // one they could make (First Strike, a square, a Tactician card) is theirs to give, the roll held till then
        if (mine && d.kind == Decision.Kind.RESPOND && t.side != ueSide && d.options.contains("NONE") && fight != null && fight.attackRoll != null
            && !reaction(head, d) && !realReaction(d)) {
          if (open && shortWait(t, fight)) { res.waiting = "v4 dice"; stopped = true; break; }   // the missing dice first
          if (head != null && head.startsWith("RESPOND|NONE")) { ueQueue.pollFirst(); res.queueUsed++; }   // (a later answer, battle back, waits its turn)
          if (open) { lastStep = g.encodedHistory().size(); turnAt = g.turnNumber(); }
          if (!tryApply(new Action(Action.Type.RESPOND, "NONE"))) { ok = false; break; }
          continue;
        }
        if (mine || forThem) {
          if (mine && forThem) { res.waiting = "ue " + d.kind; stopped = true; break; }
          if (!fromQueue(t, d)) { ok = false; break; }
          if (res.waiting != null) break;
          continue;
        }
        if (open && !evidence(t, d)) { res.waiting = "v4 " + d.kind; stopped = true; break; }
      }
      if (open && horizon(t, d)) { stopped = true; break; }
      boolean early = d.kind == Decision.Kind.COMBAT && early(t);
      Action a = choose(t, d, refused);
      if (a == null) a = passive(d);
      if (a == null) { note("no answer to " + d); return false; }
      if (early && !earlyOk(a)) { res.waiting = "v4 dice"; stopped = true; break; }   // the attack marked, not rolled: the UE player answers it first, else its dice
      // the bridge, the v4 player's turn still open: dice the log does not have yet are never made up here (they would be
      // the reader's own, not the v4 player's): the reading waits for the roll (a v4 attacker after a First Strike)
      if (open && ueSide != null && t.side != ueSide && d.side != ueSide && !ended(t) && dice.isEmpty() && fight != null && mayRoll(d) && needsDice(a, dice)) { res.waiting = "v4 dice"; stopped = true; break; }
      int left = dice.size();
      if (open) { lastStep = g.encodedHistory().size(); turnAt = g.turnNumber(); }
      boolean applied = tryApply(a);
      if (TRACE != null && TRACE.equals(t.v4side + t.number)) System.out.println("    " + d.kind + " " + d.side + " " + d.pieces + " " + d.options + " " + d.hexes + " -> " + a.encode() + (applied ? "" : " REFUSED") + " dice " + left + "->" + dice.size() + (System.getProperty("v4.segs") != null ? " q" + dice + " segs" + segs.stream().map(Arrays::toString).collect(java.util.stream.Collectors.joining()) : "") + " T" + g.tacticianHand(Side.TOP) + " D" + g.tacticianDiscard());
      if (TRACE != null && TRACE.equals(t.v4side + t.number) && System.getProperty("v4.glog") != null) { List<String> gl = g.log(); for (int i = glogSeen; i < gl.size(); i++) System.out.println("        | " + gl.get(i)); glogSeen = gl.size(); }
      if (!applied && tentative.remove(a.encode())) { refused.add(a.encode()); continue; }   // a guess the rules refuse: the next answer
      if (applied) { tentative.remove(a.encode()); if (d.kind == Decision.Kind.ORDER) refused.clear(); }   // a new state: an order refused before may be given now (Take Command: the Leader first)
      if (!applied) {
        ok = false; refused.add(a.encode());
        Action p = passive(d);
        if (p != null && !refused.contains(p.encode()) && tryApply(p)) continue;
        Action r = ccnue.engine.RandomPlayer.choose(g, new Random(guard));
        if (r == null || !tryApply(r)) return false;
      }
    }
    if (!stopped) heldOver();
    return ok;
  }
  static final String TRACE = System.getProperty("v4.trace");
  int glogSeen;   // e.g. French3
  /** The bridge: the queue's next answer applied as UE recorded it (its own dice and draws); waits when there is none. */
  boolean fromQueue(Turn t, Decision d) {
    String head = ueQueue.peekFirst();
    if (head == null) { res.waiting = "ue " + d.kind; stopped = true; return true; }
    Action q;
    try { q = Action.decode(head.startsWith("*") ? head.substring(1) : head); } catch (RuntimeException e) { note("bridge: unreadable UE answer " + head); res.waiting = "refused"; return false; }
    if (open) { lastStep = g.encodedHistory().size(); turnAt = g.turnNumber(); }
    // a UE step carries its own dice and draws (its seed): the log's dice never steer it (an Élan or Rally roll made as
    // the card is played was read as misses: the bridge test, 21 Dec 2026)
    // (every steer off: a game steered at all takes no seed, Game.rand)
    java.util.function.Supplier<Face> sd = g.steerDie; java.util.function.IntConsumer sr = g.steerRoll;
    java.util.function.Supplier<Card> sc = g.steerCard; java.util.function.Supplier<Tactician> st = g.steerTac;
    java.util.function.Function<List<Card>, Card> sh = g.steerHandCard; java.util.function.Function<Side, Tactician> sf = g.steerTacFor;
    g.steerDie = null; g.steerRoll = null; g.steerCard = null; g.steerTac = null; g.steerHandCard = null; g.steerTacFor = null;   // (Epic's per-side Tactician steer too)
    try { g.applyRecorded(q); }
    catch (RuntimeException e) { note("bridge: UE answer " + q.encode() + " refused: " + e.getMessage()); res.waiting = "refused"; return false; }
    finally { g.steerDie = sd; g.steerRoll = sr; g.steerCard = sc; g.steerTac = st; g.steerHandCard = sh; g.steerTacFor = sf; }
    ueQueue.pollFirst(); res.queueUsed++;
    if (q.type == Action.Type.PLAY_CARD && t.side == ueSide)   // the card's own rolls (Élan, Rally) are in the log too, as v4 made them
      for (Roll r : t.rolls) if (!r.check && !r.used && r.side == ueSide && r.ev.step < t.moveEnd && !inFight(t, r)) r.used = true;
    if ((q.type == Action.Type.ATTACK || q.type == Action.Type.BONUS_ATTACK) && t.side == ueSide) {
      // the fight the hidden player made of it in v4: the v4 player's dice in it (battle back) steer the engine
      while (fightIx < t.fights.size() && t.fights.get(fightIx).attackRoll != null && t.fights.get(fightIx).attackRoll.used) fightIx++;
      if (fightIx < t.fights.size()) { Fight f = t.fights.get(fightIx); startFight(f, fightIx); fightIx++; }
    }
    return true;
  }
  /** The bridge, the v4 player's open turn: their next attack is marked on the board (Attacker and Target counters) and
   *  not rolled yet, so it is read from its markers and the UE player may answer it before its dice (CCA 0.1.315). */
  boolean early(Turn t) {
    if (!live || !open || ueSide == null || t.side == ueSide || ended(t)) return false;
    int n = doneFights(t);
    if (fightIx != n || n != t.fights.size() - 1) return false;
    Fight f = t.fights.get(n);
    // (its own Target counter put down: one read from where the counter still lies may be the last fight's target, not
    // moved yet: the bridge test, 25 Dec 2026; the v4 player's dice then say which attack it is)
    return f.attackRoll == null && f.attack != null && f.attack.hex != null && f.target != null && f.target.hex != null && f.target.step != f.attack.step;
  }
  /** The attack read from its markers goes ahead only if it waits for the UE player's answer, with no dice yet. */
  boolean earlyOk(Action a) {
    if (a.type != Action.Type.ATTACK) return false;
    Game c = g.quickCopy();
    if (c == null) try { c = Game.replay(g.scenario, g.encodedHistory()); } catch (RuntimeException e) { return false; }
    c.steerDie = () -> { throw new NeedDice(); };
    try { c.apply(a.fresh()); } catch (RuntimeException e) { return false; }
    Decision cd = c.decision();
    return cd != null && cd.kind == Decision.Kind.RESPOND && cd.side == ueSide && realReaction(cd);
  }
  /** A decision whose answer may roll dice in a fight (the attack's, after its flags or an answer). */
  static boolean mayRoll(Decision d) {
    switch (d.kind) { case IGNORE_FLAGS: case RETREAT: case LEADER_RETREAT: case RESPOND: case ADVANCE: case BATTLE_BACK: return true; default: return false; }
  }
  /** A reaction the UE player could make to this attack besides the "no reaction" choices. */
  static boolean realReaction(Decision d) { for (String o : d.options) if (!o.startsWith("NONE")) return true; return false; }
  /** The queue's next step is the UE player's own answer to this attack (one of its choices, not one given for the v4
   *  player). */
  static boolean answersAttack(String head, Decision d) {
    if (head == null || head.startsWith("*") || !head.startsWith("RESPOND|") || d.msg == null || !"prompt.respondAttack".equals(d.msg.key)) return false;
    try { String r = Action.decode(head).arg(0); return r != null && d.options.contains(r); } catch (RuntimeException e) { return false; }
  }
  /** The bridge: the UE player's answer to the v4 player's attack, from the queue. Its own dice (a First Strike's, a
   *  square's), rolled in v4 by the hidden player once the UE player answered, come first, then the attack's, whether
   *  the v4 player rolled before the answer or after it; a roll made before a First Strike counts only if the attacker
   *  stays (the dice stand: Mark, 6 Dec 2026). Dice the log does not have yet are never made up: the reading waits. */
  boolean answerAttack(Turn t, Decision d) {
    Action q = Action.decode(ueQueue.peekFirst());
    Fight f = fight;
    boolean own = !String.valueOf(q.arg(0)).startsWith("NONE");
    List<Roll> ueR = new ArrayList<>(), v4R = new ArrayList<>();
    for (Roll r : f.rolls) if (!r.check) (r.side == ueSide ? ueR : v4R).add(r);
    if (own && !ueR.isEmpty()) {   // the answer's own dice first, before what the fight's start loaded (the attack's)
      List<Face> q2 = new ArrayList<>(); List<int[]> s2 = new ArrayList<>();
      for (Roll r : ueR) { r.used = true; q2.addAll(r.ev.faces); if (!r.ev.faces.isEmpty()) s2.add(new int[] { r.ev.faces.size(), 0 }); }
      q2.addAll(dice); s2.addAll(segs); dice.clear(); dice.addAll(q2); segs.clear(); segs.addAll(s2);
    }
    if (open && !ended(t) && needsDice(q, dice)) {
      res.waiting = own && ueR.isEmpty() && needsDice(q, Collections.emptyList()) ? "ue ROLL" : "v4 dice"; stopped = true; return true;
    }
    if (open && !own && v4R.size() > 0 && shortWait(t, f)) { res.waiting = "v4 dice"; stopped = true; return true; }   // the missing dice first
    if (open) { lastStep = g.encodedHistory().size(); turnAt = g.turnNumber(); }
    int g0 = g.rolls.size();
    if (!tryApply(q)) { note("bridge: UE answer " + q.encode() + " refused"); res.waiting = "refused"; return false; }
    ueQueue.pollFirst(); res.queueUsed++;
    if (own && !v4R.isEmpty() && !ueR.isEmpty() && v4R.get(0).ev.step < ueR.get(0).ev.step && strikesFirst(q.arg(0).split("@")[0])) { heldRoll = v4R.get(0); heldFrom = g0; heldSide = t.side; }
    return true;
  }
  /** The v4 attacker's roll made before the UE player's First Strike, and where the game's rolls stood then: it counts
   *  only if the attacker stays (checked once the fight is over). */
  Roll heldRoll; int heldFrom; Side heldSide;
  void heldOver() {
    if (heldRoll == null) return;
    boolean took = false; for (int i = heldFrom; i < g.rolls.size(); i++) if (g.rolls.get(i).side == heldSide) took = true;
    if (!took) note("the attack's roll " + heldRoll.ev.faces + ", made before the First Strike, did not count: the attacker did not stay");
    heldRoll = null;
  }
  /** Whether step a, made now, would roll more dice than have (tried on a copy whose dice throw when they run out). */
  boolean needsDice(Action a, Collection<Face> have) {
    Game c = g.quickCopy();
    if (c == null) try { c = Game.replay(g.scenario, g.encodedHistory()); } catch (RuntimeException e) { return false; }
    Deque<Face> q = new ArrayDeque<>(have);
    c.steerDie = () -> { Face x = q.pollFirst(); if (x == null) throw new NeedDice(); return x; };
    try { c.apply(a.fresh()); return false; }
    catch (RuntimeException e) { for (Throwable x = e; x != null; x = x.getCause()) if (x instanceof NeedDice) return true; return false; }
  }
  static final class NeedDice extends RuntimeException { NeedDice() { super(null, null, false, false); } }
  /** The UE player's next step is a reaction to this attack (First Strike, a square, a Tactician card), not no reaction. */
  static boolean reaction(String head, Decision d) {
    if (head == null || !head.startsWith("RESPOND|")) return false;
    String r = Action.decode(head.startsWith("*") ? head.substring(1) : head).arg(0);
    return r != null && !r.startsWith("NONE") && d.options.contains(r);
  }
  /** The bridge, an open turn: the log already shows the v4 player's answer to this decision (else the reading waits). */
  boolean evidence(Turn t, Decision d) {
    // the v4 player's Scout pick at the turn's end: the card it keeps from its Scout window, which comes after the End Turn
    // (Epic, the bridge test, 27 Dec 2026: a Counter-attack copying a Scout; read before the pick, the first card was kept)
    if (d.kind == Decision.Kind.CHOOSE_CARD && d.msg != null && "prompt.scout".equals(d.msg.key)) return scoutKept(t, d) != null;
    if (d.kind == Decision.Kind.CHOOSE_CARD && d.msg != null && "prompt.scoutDiscard".equals(d.msg.key)) return !napDiscardPending(t);   // Napoleon's Scout: the discard first
    if (ended(t)) return true;
    Fight f = fight;
    boolean later = f != null && t.fights.indexOf(f) < t.fights.size() - 1;
    if (later || f == null) return true;
    Piece u = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
    boolean movedOn = u != null && u.hex != null && !u.hex.equals(logHex(u, log.steps));
    switch (d.kind) {
      case BATTLE_BACK: return f.battleBack != null;
      case LEADER_CHECK: return nextCheck(t, d.side) != null;
      case RETREAT: case LEADER_RETREAT: case ADVANCE: return movedOn;
      case IGNORE_FLAGS: { if (movedOn) return true;
        // a retreat it could not make: the v4 player took the block it costs (or the unit went) and it stayed
        if (u != null && !u.isLeader() && u.hex != null) { int ls = logStrength(u, log.steps); if (logHex(u, log.steps) == null || ls >= 0 && ls < u.blocks) return true; } for (V4Turns.Ev e : f.evs) if (e.kind == V4Turns.Kind.IGNORE && sideOf(e.side) == d.side) return true; return false; }   // moved, or v4's "ignore N flags"
      // (the attacker's own choice of a combat card before the dice: what the log has so far, else none; a card it plays
      // later is read again from the turn's start. Epic, the bridge test, 27 Dec 2026: the reading waited on it for good)
      case RESPOND: return f.defenderTac != null || f.attackRoll != null && f.attackRoll.side != d.side || d.side == t.side && d.options.contains("PASS");
      default: return true;
    }
  }
  /** An open turn: whether this decision waits on a part of the turn the log has not reached yet. */
  boolean horizon(Turn t, Decision d) {
    Game.Phase ph = g.phase();
    if (d.kind == Decision.Kind.RESPOND && d.options.contains("END_TURN")) return !ended(t);   // the player's End Turn, once the log has it
    // a Guerrilla counter the other player may play against the card: read at once once the log has it played (the v4
    // player's counter against UE's card, 29 Dec 2026: the reading held at the orders and never took it)
    if (d.kind == Decision.Kind.RESPOND && d.side != t.side && d.options.contains("GUERRILLA") && d.options.contains("PASS")) {
      for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY_COUNTER && e.what.startsWith("Guerrilla") && sideOf(e.side) == d.side) return false;
    }
    if (d.kind == Decision.Kind.CHOOSE_CARD && d.msg != null && "prompt.caCopy".equals(d.msg.key)) return false;   // the card a Counter-attack copies: named as it is played
    if (ssUnnamed(t, d)) { res.waiting = "v4 Short Supply"; return true; }
    if (garrisonDue(t, d)) { res.waiting = "v4 Garrison"; return true; }
    if (ueSide != null && d.kind == Decision.Kind.SELECT_PIECE && d.msg != null && "prompt.shortSupply".equals(d.msg.key) && ssMarked(t, d) != null) return false;   // named: its owner answers next
    if (d.kind == Decision.Kind.SELECT_HEX && d.side != t.side) {   // the other player's answer in the turn (Short Supply's way back): once the log has the unit moved
      Piece u = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
      if (u != null) { Hex w = logHex(u, log.steps); return u.hex == null || w == null || w.equals(u.hex); }
      for (Piece p : g.pieces()) { Hex w = p.hex == null || p.side != d.side ? null : logHex(p, log.steps); if (w != null && !w.equals(p.hex) && d.hexes.contains(w)) return false; }
      return true;
    }
    // a Tactician card the v4 player has played already (Short Supply before the orders): read at once (the Epic bridge
    // test, 27 Dec 2026: the reading waited for a fight while the v4 player waited for the card to be taken)
    if (d.kind == Decision.Kind.RESPOND && d.side == t.side) for (Object[] x : t.tacs) { String n = ((Tactician) x[1]).name(); for (String o : d.options) if (o.equals("TAC:" + n) || o.startsWith("TAC:" + n + ":")) return false; }
    if ((ph == Game.Phase.ORDER || ph == Game.Phase.MOVE) && t.fights.isEmpty() && !ended(t)) return true;   // still moving: no fight marked yet (an ended turn open for its draws reads on)
    if (d.kind == Decision.Kind.COMBAT && fightIx >= doneFights(t) && !early(t)) return true;   // the next fight is not over in the log yet
    if (d.kind == Decision.Kind.COMBAT && fightIx < t.fights.size() && shortWait(t, t.fights.get(fightIx))) { res.waiting = "v4 dice"; return true; }
    if (d.kind == Decision.Kind.BONUS_ATTACK && fightIx >= doneFights(t)) return true;
    // (a Tactician card's default action at the turn's end, the turn ended in the log: read on; the card test, 29 Dec 2026)
    if (ph == Game.Phase.END && ended(t) && d.kind == Decision.Kind.RESPOND && d.options.stream().anyMatch(o -> o.startsWith("DEFAULT:"))) return false;
    if (ph == Game.Phase.END) return true;                                                      // the turn's end has not come
    if (d.kind == Decision.Kind.LEADER_CHECK && nextCheck(t, d.side) == null && (fight == null || t.fights.indexOf(fight) >= t.fights.size() - 1))
      return true;                                                                              // a casualty check the log has not rolled yet
    return false;
  }

  static boolean inFight(Turn t, Roll r) { for (Fight f : t.fights) if (f.rolls.contains(r)) return true; return false; }
  /** End the turn by the rules when the log's steps ran out: every remaining phase passed. */
  void finish(Turn t) {
    for (int k = 0; k < 100 && g.active() == t.side && g.phase() != Game.Phase.OVER; k++) {
      Decision d = g.decision(); if (d == null || d.kind == Decision.Kind.PLAY_CARD) break;
      Action a = passive(d);
      if (a == null || !tryApply(a)) { Action r = ccnue.engine.RandomPlayer.choose(g, new Random(k)); if (r == null || !tryApply(r)) break; }
    }
  }
  /** The answer that lets a step go by doing nothing. */
  /** Mother Russia (Epic v4): the units the log gave a paper block (stronger in the log than in UE), the Cossack the log
   *  put down (a cavalry unit where UE has none), as the log stands at step at. */
  Action motherRussia(Decision d, int at) {
    if (d.msg == null || !d.msg.key.startsWith("prompt.motherRussia")) return null;
    // (v4.2.11: the Paper Strength counter dropped on a unit puts a stronger counter in its place, under a new id)
    for (Piece p : g.pieces()) {
      if (p.side != d.side || p.isLeader() || p.hex == null || p.gone || p.type == null) continue;
      String id = v4.get(p.id); V4Turns.Unit old = id == null ? null : log.units.get(id);
      if (old == null || old.hexAt(at) != null) continue;
      for (V4Turns.Unit lu : log.units.values()) {
        if (ue.containsKey(lu.id) || lu.leader || !lu.code.equals(old.code) || !lu.army.equals(old.army) || !p.hex.equals(lu.hexAt(at))) continue;
        ue.remove(id); ue.put(lu.id, p.id); v4.put(p.id, lu.id); res.v4ids.put(p.id, lu.id); break;
      }
    }
    Map<String, Boolean> need = new HashMap<>();
    List<Piece> grown = new ArrayList<>();
    for (Piece p : g.pieces()) {
      if (p.side != d.side || p.isLeader() || p.hex == null || p.gone) continue;
      int ls = logStrength(p, at); if (ls <= p.blocks) continue;
      grown.add(p);
      need.put(p.arm() == ccnue.engine.Types.Arm.ARTILLERY ? "ARTILLERY" : p.type.code.equals("LT") ? "LIGHT" : "INFANTRY", true);
    }
    Hex cossack = null;
    for (V4Turns.Unit lu : log.units.values()) {
      if (ue.containsKey(lu.id) || lu.leader) continue;
      Hex h = lu.hexAt(at); if (h == null || g.unitAt(h) != null) continue;
      if (d.kind == Decision.Kind.SELECT_HEX ? d.hexes.contains(h) : true) { cossack = h; need.put("CAVALRY", true); break; }
    }
    switch (d.kind) {
      case SELECT_PIECE: for (Piece p : grown) if (d.pieces.contains(p.id)) return new Action(Action.Type.SELECT_PIECE, String.valueOf(p.id)); return null;
      case SELECT_HEX: return cossack != null && d.msg.key.endsWith("CAVALRY") ? new Action(Action.Type.SELECT_HEX, cossack.toString()) : null;
      case RESPOND:
        for (String o : d.options) {
          String k = o.startsWith("MRD_") ? o.substring(4) : o.startsWith("MR_") ? o.substring(3) : null; if (k == null) continue;
          if (k.equals("INFANTRY") && (need.containsKey("INFANTRY") || need.containsKey("LIGHT")) || need.containsKey(k)) return new Action(Action.Type.RESPOND, o);
        }
        return null;
      default: return null;
    }
  }
  Action passive(Decision d) {
    switch (d.kind) {
      case ORDER: return new Action(Action.Type.ORDERS_DONE);
      case MOVE: return new Action(Action.Type.MOVES_DONE);
      case COMBAT: return new Action(Action.Type.COMBAT_DONE);
      case ADVANCE: case BONUS_ATTACK: return d.canDecline ? new Action(Action.Type.DECLINE) : d.hexes.isEmpty() ? null : new Action(d.kind == Decision.Kind.ADVANCE ? Action.Type.ADVANCE : Action.Type.BONUS_ATTACK, d.hexes.get(0).toString());
      case IGNORE_FLAGS: return new Action(Action.Type.IGNORE_FLAGS, "0");
      case RETREAT: return d.hexes.isEmpty() ? null : new Action(Action.Type.RETREAT, d.hexes.get(0).toString());
      case LEADER_RETREAT: return !d.hexes.isEmpty() ? new Action(Action.Type.LEADER_RETREAT, d.hexes.get(0).toString()) : d.options.isEmpty() ? null : new Action(Action.Type.LEADER_RETREAT, d.options.get(0));
      case BATTLE_BACK: return new Action(Action.Type.RESPOND, d.options.contains("BB:NO") ? "BB:NO" : d.options.get(d.options.size() - 1));
      case LEADER_CHECK: return new Action(Action.Type.RESPOND, d.options.isEmpty() ? "LEADER_CHECK" : d.options.get(0));
      case RESPOND: {
        for (String o : new String[] { "NONE", "PASS", "NO", "TACX_NO", "DRAW", "TAKE" }) if (d.options.contains(o)) return new Action(Action.Type.RESPOND, o);
        return d.options.isEmpty() ? null : new Action(Action.Type.RESPOND, d.options.get(0));
      }
      case CHOOSE_CARD: return d.cards.isEmpty() ? null : new Action(Action.Type.CHOOSE_CARD, d.cards.get(0).name());
      case ORDER_SECTION: return d.options.isEmpty() ? null : new Action(Action.Type.ORDER_SECTION, d.options.get(0));
      case SELECT_PIECE: return d.canDecline ? new Action(Action.Type.DECLINE) : d.pieces.isEmpty() ? null : new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(0)));
      case SELECT_HEX: return d.canDecline ? new Action(Action.Type.DECLINE) : d.hexes.isEmpty() ? null : new Action(Action.Type.SELECT_HEX, d.hexes.get(0).toString());
      default: return null;
    }
  }

  // ------------------------------------------------------------------ the decisions

  static int unitHits(Scenario sc, Set<String> ou) { int n = 0; for (String[] x : sc.units) if (ou.contains(x[3].trim() + ":" + x[2])) n++; return n; }
  static boolean sameHexes(Scenario a, Scenario b) {
    if (a.units.size() != b.units.size()) return false;
    for (int i = 0; i < a.units.size(); i++) if (!a.units.get(i)[3].trim().equals(b.units.get(i)[3].trim())) return false;
    return true;
  }
  /** A fight the rules do not allow that left nothing behind: no hits line, and by its end every enemy unit stands where
   *  and as strong as it was when it began (the players undid its hits). The end result is legal, so it is no slip
   *  (core rule: judge end results; Mark, 9 Dec 2026, live test: "That log went away once the hits were undone"). */
  boolean takenBack(Turn t, Fight f) {
    for (V4Turns.Ev e : f.evs) if (e.kind == V4Turns.Kind.HITS) return false;
    int end = Math.max(f.to, f.from);
    for (Fight x : t.fights) if (x.from > f.from) { end = Math.max(f.from, x.from - 1); break; }
    if (end == f.from) end = t.to;
    for (Piece q : g.pieces()) {
      if (q.side == t.side || q.isLeader()) continue;
      Hex h0 = logHex(q, f.from), h1 = logHex(q, end);
      if (h0 == null ? h1 != null : !h0.equals(h1)) return false;
      if (logStrength(q, f.from) != logStrength(q, end)) return false;
    }
    return true;
  }
  /** Why a unit could not fire at a hex: the true reason, from distance, adjacency and line of sight. */
  String rangeWhy(Piece a, Hex th) {
    int d = th == null || a.hex == null ? 0 : Board.distance(a.hex, th);
    if (d >= 2) {
      for (Hex n : g.board.neighbours(a.hex)) { Piece u = g.unitAt(n); if (u != null && u.side != a.side) return "a unit next to an enemy unit may fight only an adjacent enemy, never fire at a more distant one"; }
      if (a.type != null && d > a.type.range) return a.type.range <= 0 ? "a " + a.type.name + " unit has no ranged fire" : "a " + a.type.name + " unit fires at most " + a.type.range + (a.type.range == 1 ? " hex" : " hexes");
      if (!ccnue.engine.Combat.los(g, a.hex, th, false)) return "a unit fires only at a target it can see; terrain or a unit in between blocks the line of sight";
      if (a.type != null && a.type.arm == ccnue.engine.Types.Arm.INFANTRY && a.moved >= 2) return "infantry that moves 2 hexes may not fire that turn";
      if (a.type != null && g.attackDiceAgainst(a, th) <= 0) return "a unit battles only with at least one die left after the reductions to its dice, and here they take off all of them";
    }
    if (TRACE != null && th != null && a.type != null) { java.util.List<Object> w = new java.util.ArrayList<>(); int n = ccnue.engine.Combat.diceWhy(g, a, th, w); System.out.println("      rangeWhy dice " + n + " " + w + " terrain " + g.board.terrain(th) + "/" + g.board.terrain(a.hex)); }
    if (d == 1 && a.type != null && g.attackDiceAgainst(a, th) <= 0) return "a unit battles only with at least one die left after the reductions to its dice, and here they take off all of them";
    if (System.getProperty("v4.trace") != null) System.out.println("      rangeWhy " + a + " d=" + d + " moved=" + a.moved + " battled=" + a.battled + " ordered=" + a.ordered + " noBattle=" + a.noBattle);
    return "the target is out of range or out of sight";
  }
  final Map<Integer, Hex> takenBack = new HashMap<>();   // Leaders whose card move the log took back: the hex he returned to
  final Set<Integer> wasOrdered = new HashSet<>();   // pieces ordered at some point of the turn (the turn's end clears the flags)
  Action choose(Turn t, Decision d, Set<String> refused) {
    checkNoRoll = 0; checkNoted = false;
    for (Piece p : g.pieces()) if (p.ordered) wasOrdered.add(p.id);
    newcomers(after(t));
    switch (d.kind) {
      case ORDER: return order(t, d, refused);
      case ORDER_SECTION: {   // the section most of the moved and fighting units are in
        if (log.epic && d.msg != null && "prompt.epicSection".equals(d.msg.key) && d.msg.args.length > 1) {   // Epic v4: where the log played the card
          Object c = d.msg.args[1];
          Board.Flank f = c == t.card ? epicSection(t.side, t.cardPlace) : c == t.rackCard ? epicSection(t.side, t.rackPlace) : null;
          if (f != null && d.options.contains(f.name())) return new Action(Action.Type.ORDER_SECTION, f.name());
        }
        Map<String, Integer> by = new HashMap<>();
        for (Piece p : g.pieces()) if (p.side == t.side && p.hex != null && wanted(t, p) > 0) for (Board.Flank fl : g.board.flanks(p.hex, t.side)) by.merge(fl.name(), wanted(t, p), Integer::sum);
        String best = null; for (String o : d.options) if (best == null || by.getOrDefault(o, 0) > by.getOrDefault(best, 0)) best = o;
        return best == null ? null : new Action(Action.Type.ORDER_SECTION, best);
      }
      case MOVE: return move(t, d, refused);
      case COMBAT: return combat(t, d, refused);
      case RESPOND: return respond(t, d);
      case BATTLE_BACK: {
        Fight f = fight;
        boolean bb = f != null && f.battleBack != null && !battleBackDone.contains(f);
        if (bb) {
          battleBackDone.add(f);
          if (f.defenderTac != null && d.options.contains("BB:" + f.defenderTac)) { String o = "BB:" + f.defenderTac; f.defenderTac = null; return new Action(Action.Type.RESPOND, o); }   // the card the log played for it (Battle Back Bonus)
          return new Action(Action.Type.RESPOND, d.options.contains("BB:YES") ? "BB:YES" : d.options.get(0));
        }
        return new Action(Action.Type.RESPOND, d.options.contains("BB:NO") ? "BB:NO" : d.options.get(d.options.size() - 1));
      }
      case LEADER_CHECK: {
        Roll r = nextCheck(t, d.side);
        checkNoRoll = r == null ? (d.pieces.isEmpty() ? -1 : d.pieces.get(0)) : 0;
        if (r != null) { r.used = true; List<Face> l = new ArrayList<>(r.ev.faces); Collections.reverse(l); for (Face x : l) dice.addFirst(x); if (!l.isEmpty()) segs.addFirst(new int[] { l.size(), 0 }); }
        return new Action(Action.Type.RESPOND, d.options.isEmpty() ? "LEADER_CHECK" : d.options.get(0));
      }
      case IGNORE_FLAGS: return ignore(t, d);
      case RETREAT: {
        Piece u = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
        Hex to = u == null ? null : logHex(u, afterRoll(t));
        Hex best = nearest(d.hexes, to);
        return best == null ? null : new Action(Action.Type.RETREAT, best.toString());
      }
      case LEADER_RETREAT: {
        Piece u = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
        Hex to = u == null ? null : logHex(u, afterRoll(t));
        // the log takes him off at once after a roll of the other side's (caught escaping through the enemy): the hex
        // only a way through the enemy reaches
        if (to == null && u != null && log.epic && caughtEscaping(t, u)) { Hex h = escapeHex(u, d.hexes); if (h != null) return new Action(Action.Type.LEADER_RETREAT, h.toString()); }
        if (to == null && d.options.contains("OFF")) return new Action(Action.Type.LEADER_RETREAT, "OFF");
        Hex best = nearest(d.hexes, to);
        return best != null ? new Action(Action.Type.LEADER_RETREAT, best.toString()) : null;
      }
      case ADVANCE: {   // where the log has the unit before the next fight; else the last hex of its way there the rules offer
        Piece u = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
        if (u != null) {   // a move after battle the log makes only at the turn's end (Light Infantry Skirmish's step back)
          Hex end = logHex(u, after(t)), late = logHex(u, t.endAct);
          if (TRACE != null) System.out.println("      advance? " + u + " fight " + (fight == null ? null : fight.from) + " after " + after(t) + " end " + end + " late " + late);
          boolean later = false; if (fight != null) for (Fight nf : t.fights) if (nf.from > fight.from && nf.attack != null && u.hex.equals(nf.attack.hex)) later = true;   // it battles again from here first
          if (!later && late != null && !late.equals(u.hex) && d.hexes.contains(late) && (end == null || end.equals(u.hex) || !d.hexes.contains(end))) return new Action(Action.Type.ADVANCE, late.toString());
        }
        if (u != null && fight != null) {
          Hex end = logHex(u, after(t));
          // a Bonus Attack follows from where it started: it went into the hex taken and came back (Cavalry Breakthrough)
          boolean bonusNext = false; for (Fight nf : t.fights) if ((nf.bonus || (fight.attack != null && end != null && end.equals(fight.attack.hex))) && nf.from > fight.from && nf.attack != null && nf.attack.hex != null && nf.attack.hex.equals(end)) bonusNext = true;   // marked bonus, or the same unit battling again from where it started
          if (end != null && end.equals(u.hex) && bonusNext && !d.hexes.isEmpty() && fight.attack != null && u.hex.equals(fight.attack.hex)) {
            for (int st = fight.from; st <= after(t); st++) { Hex h = logHex(u, st); if (h != null && !h.equals(u.hex) && d.hexes.contains(h)) return new Action(Action.Type.ADVANCE, h.toString()); }
            return new Action(Action.Type.ADVANCE, d.hexes.get(0).toString());
          }
          if (end == null || end.equals(u.hex)) return d.canDecline ? new Action(Action.Type.DECLINE) : null;
          if (d.hexes.contains(end)) return new Action(Action.Type.ADVANCE, end.toString());
          for (int st = after(t); st >= fight.from; st--) { Hex h = logHex(u, st); if (h == null || h.equals(u.hex)) break; if (d.hexes.contains(h)) return new Action(Action.Type.ADVANCE, h.toString()); }
          // dragged straight to its end, past the hex taken: by way of an offered hex next to that end (the advance goes on)
          for (Hex h : d.hexes) if (Board.distance(h, end) == 1) return new Action(Action.Type.ADVANCE, h.toString());
        }
        return d.canDecline ? new Action(Action.Type.DECLINE) : null;
      }
      case BONUS_ATTACK: {
        Piece u = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
        // the next fight of the log, marked a bonus attack (or from this unit's hex), against a hex the rules offer
        for (int i = fightIx; i < t.fights.size(); i++) {
          Fight f = t.fights.get(i);
          if (f.attackRoll != null && f.attackRoll.used) continue;
          Hex th = f.target == null ? null : f.target.hex;
          boolean mine = f.bonus || (u != null && f.attack.hex != null && f.attack.hex.equals(u.hex));
          if (mine && th != null && d.hexes.contains(th)) { startFight(f, i); return new Action(Action.Type.BONUS_ATTACK, th.toString()); }
          break;
        }
        return d.canDecline ? new Action(Action.Type.DECLINE) : null;
      }
      case SELECT_HEX: {   // a hex for the decision's piece (a Leader's move, a unit placed): where the log has it
        List<Object[]> arr = g.arrivalChoices();
        if (!arr.isEmpty()) {   // units coming on (MD15's Prussians): the log's next unit set up, of its kind, on its hex
          List<V4Turns.Unit> fresh = new ArrayList<>();
          for (V4Turns.Unit lu : log.units.values()) if (!ue.containsKey(lu.id) && lu.firstHex(after(t)) != null) fresh.add(lu);
          fresh.sort(Comparator.comparingInt(lu -> firstStep(lu)));
          for (V4Turns.Unit lu : fresh) for (Object[] c : arr) {
            String lab = String.valueOf(c[2]);
            boolean kind = lu.leader ? !lab.startsWith("unit.") && (lu.name == null || lu.name.contains(lab) || lab.contains(lu.name)) : lab.endsWith("." + lu.code);
            if (!kind) continue;
            Hex h = lu.firstHex(after(t));
            if (!g.arrivalHexes((Integer) c[0]).contains(h)) continue;
            Action x = new Action(Action.Type.SELECT_HEX, h.toString(), "ARRIVE:" + c[0]);
            if (!refused.contains(x.encode())) { tentative.add(x.encode()); return x; }
          }
        }
        Piece u = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
        if (u != null && !v4.containsKey(u.id) && u.type != null) {   // a unit coming on: where the log brings its kind on
          for (V4Turns.Unit lu : log.units.values()) {
            if (ue.containsKey(lu.id) || lu.leader != u.isLeader() || !lu.army.equals(u.nation.label) || (!u.isLeader() && !u.type.code.equals(lu.code))) continue;
            Hex h = lu.firstHex(after(t)); if (h == null || !d.hexes.contains(h)) continue;
            ue.put(lu.id, u.id); v4.put(u.id, lu.id);
            return new Action(Action.Type.SELECT_HEX, h.toString());
          }
        }
        Hex want = u == null ? null : logHex(u, g.phase() == Game.Phase.END ? t.to : after(t));   // (the turn's end: a Leader's default move, made as the turn ends)
        if (want != null && d.hexes.contains(want)) return new Action(Action.Type.SELECT_HEX, want.toString());
        if (u != null && d.msg != null && "prompt.tacHex.RESERVES".equals(d.msg.key)) {   // Call Forward Reserves: where the log has the unit at the turn's end (Epic v4: put there late)
          Hex late = logHex(u, t.to); if (late != null && d.hexes.contains(late)) return new Action(Action.Type.SELECT_HEX, late.toString());
        }
        // a Leader the log moved and then put back where he stood (a move taken back, nothing revealed): the hex it tried
        // first; the turn's check puts him back as the players' own correction
        if (u != null && u.isLeader() && want != null && want.equals(u.hex)) {
          String id = v4.get(u.id); V4Turns.Unit lu = id == null ? null : log.units.get(id);
          int from = g.phase() == Game.Phase.END ? t.from : fight != null ? fight.from : t.from, to = g.phase() == Game.Phase.END ? t.to : after(t);
          if (lu != null) for (int[] r : lu.track) if (r[0] > from && r[0] <= to && r[1] != 0) { Hex h = Board.hex(r[1], r[2]); if (d.hexes.contains(h)) { takenBack.put(u.id, want); return new Action(Action.Type.SELECT_HEX, h.toString()); } }
        }
        for (Piece p : g.pieces()) { Hex w = p.hex == null ? null : logHex(p, after(t)); if (w != null && !w.equals(p.hex) && d.hexes.contains(w) && p.side == d.side) return new Action(Action.Type.SELECT_HEX, w.toString()); }
        if (want != null) { Hex n = nearest(d.hexes, want); if (n != null) return new Action(Action.Type.SELECT_HEX, n.toString()); }
        return null;
      }
      case SELECT_PIECE: {   // the piece the log moves (or changes) next
        if (d.msg != null && "prompt.shortSupply".equals(d.msg.key)) { Integer id = ssMarked(t, d); if (id != null) return new Action(Action.Type.SELECT_PIECE, String.valueOf(id)); }
        if (d.msg != null && "prompt.marchMove".equals(d.msg.key) && d.canDecline && d.msg.args.length > 1 && d.msg.args[1] instanceof Card) {
          // Epic v4: "chooses Card Draw option for the Command Stars on <card>": no March Move with that card's stars
          String title = ((Card) d.msg.args[1]).title;
          for (V4Turns.Ev e : log.events) if (e.step >= t.from && e.step <= t.to && e.text != null && e.text.contains("chooses Card Draw option for the Command Stars on ") && card(e.text.replaceAll("^.*Command Stars on (.+?) \\(.*$", "$1")) == d.msg.args[1]) return new Action(Action.Type.DECLINE);
          // Epic v4 4.0.8: the card's stars dropped on the units they March Move (V4Turns.marchMarks)
          List<int[]> marks = new ArrayList<>(); for (int[] mk : log.marchMarks) if (mk[0] >= t.from && mk[0] <= t.to && !marchUsed.contains(mk)) marks.add(mk);
          if (TRACE != null && TRACE.equals(t.v4side + t.number)) { StringBuilder b = new StringBuilder(); for (int[] mk : log.marchMarks) b.append(Arrays.toString(mk)); System.out.println("    march marks " + b + " turn " + t.from + ".." + t.to + " candidates " + d.pieces); }
          if (!marks.isEmpty() || marchUsed.stream().anyMatch(mk -> mk[0] >= t.from && mk[0] <= t.to)) {
            for (int[] mk : marks) for (int id : d.pieces) {
              Piece p = g.piece(id); String v = v4.get(p.id); V4Turns.Unit u = v == null ? null : log.units.get(v);
              Hex h = u == null ? null : u.hexAt(mk[0]);
              if (h != null && h.c == mk[1] && h.r == mk[2]) { marchUsed.add(mk); return new Action(Action.Type.SELECT_PIECE, String.valueOf(id)); }
            }
            return new Action(Action.Type.DECLINE);
          }
        }
        if (d.msg != null && "prompt.rally".equals(d.msg.key)) {   // Rally: a block to the unit the log gives most blocks back to, before the first fight
          int at = t.fights.isEmpty() ? t.endAct : t.fights.get(0).from - 1;
          int best = -1, bw = 0;
          for (int id : d.pieces) { Piece p = g.piece(id); int w = logStrength(p, at) - p.blocks; if (w > bw) { bw = w; best = id; } }
          return best >= 0 ? new Action(Action.Type.SELECT_PIECE, String.valueOf(best)) : new Action(Action.Type.DECLINE);
        }
        {   // Elan and the like: the units the log orders, most wanted first
          int best = -1, bw = 0;
          for (int id : d.pieces) { int w = wanted(t, g.piece(id)); if (w > bw && !marchMarked(t, g.piece(id))) { bw = w; best = id; } }   // (a unit a March Move star orders waits for the stars)
          if (best >= 0) return new Action(Action.Type.SELECT_PIECE, String.valueOf(best));
          if (g.phase() == Game.Phase.ORDER && d.canDecline) return new Action(Action.Type.DECLINE);
        }
        for (int id : d.pieces) { Piece p = g.piece(id); Hex w = logHex(p, after(t)); if (p.hex != null && (w == null || !w.equals(p.hex) || logStrength(p, after(t)) != p.blocks)) return new Action(Action.Type.SELECT_PIECE, String.valueOf(id)); }
        return null;
      }
      case CHOOSE_CARD: {   // Scout: the card the log kept (the one that came to the hand from the board)
        if (d.msg != null && "prompt.caCopy".equals(d.msg.key)) {   // Epic: the card a Counter-attack copies, as v4 names it ("Counter-attack (Scout Right Flank)")
          for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY && e.what != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)counter-?attack \\((.*)\\)\\s*").matcher(e.what);
            if (!m.matches()) continue;
            Card k = card(m.group(1)); if (k == null) continue;
            for (Card x : new Card[] { k.mirrored(), k }) if (d.cards.contains(x)) return new Action(Action.Type.CHOOSE_CARD, x.name());
          }
          return new Action(Action.Type.CHOOSE_CARD, d.cards.get(0).name());   // (the facing card first, as Epic v4)
        }
        if (d.msg != null && "prompt.scoutDiscard".equals(d.msg.key)) {   // Napoleon's Scout (Iconic): the card the log discards from the hand after the draw
          for (V4Turns.CardMove c : log.cards) if (c.step >= t.from && c.step <= t.to + 3 && c.cardType.equals("Command") && v4side(d.side).equals(V4Turns.handSide(c.fromMap)) && c.toDeck != null && c.toDeck.contains("Discard")) {
            Card k = card(c.name); if (k != null && d.cards.contains(k)) return new Action(Action.Type.CHOOSE_CARD, k.name());
          }
          return null;
        }
        Card k = scoutKept(t, d); return k == null ? null : new Action(Action.Type.CHOOSE_CARD, k.name());
      }
      default: return null;
    }
  }
  /** Scout: the card the log kept (the one that came to the hand from the board, or Epic v4's Scout Draw window), or null. */
  Card scoutKept(Turn t, Decision d) {
    for (V4Turns.CardMove c : log.cards) if (c.step >= t.from && c.step <= t.to && c.toHand() && ("Main Map".equals(c.fromMap) || (c.fromMap != null && c.fromMap.contains("Scout")))) {
      Card k = card(c.name); if (k != null && d.cards.contains(k)) return k;
    }
    return null;
  }
  final Set<Fight> battleBackDone = new HashSet<>();
  int fightDice;
  static boolean strikesFirst(String o) { return o.equals("FIRST_STRIKE") || o.equals("TAC:FIRST_STRIKE") || o.equals("TAC:INFANTRY_COMBAT_FIRST") || o.equals("TAC:ARTILLERY_CANISTER"); }
  /** Whether the fight's dice rolled in the log before step s have all been used (a card played after them waits). */
  boolean rolledBefore(Fight f, int s) { int n = 0; for (Roll r : f.rolls) if (!r.check && r.ev.step < s) n += r.ev.faces.size(); return fightDice - dice.size() >= n; }
  final Set<V4Turns.CardMove> usedDefaults = new HashSet<>();
  /** The step up to which a retreat, an advance or a flag choice is read: the next fight's start, or the turn's end. */
  /** The hexes of the side's own units the log marked ("targets" its own unit) just after playing the card of option prefix pre. */
  /** A UE answer for the v4 player ("*...": the room's own no reaction, no battle back) fits only the decision it answers:
   *  a no battle back queued while the log still has the flags to answer waits for the battle back (the bridge test, 21
   *  Dec 2026: taken as the flags' answer, it was refused and the unit retreated instead of ignoring the flag). */
  static boolean fitsThem(String head, Decision d) {
    if (head.startsWith("*RESPOND|BB:")) return d.kind == Decision.Kind.BATTLE_BACK;
    if (head.startsWith("*RESPOND|")) return d.kind == Decision.Kind.RESPOND;
    return true;
  }
  /** Short Supply: the unit the v4 player put the Target counter on after playing the card (the live bridge: the owner
   *  moves it back, so the log names it before it moves). */
  Integer ssMarked(Turn t, Decision d) {
    if (t.cardStep < 0) return null;
    for (V4Turns.Ev x : t.evs) if (x.kind == V4Turns.Kind.TARGET && x.step > t.cardStep && x.step <= t.cardStep + 6 && x.what != null) {
      for (Hex h : new Hex[] { x.hex, named(x, t) }) if (h != null) for (int id : d.pieces) if (h.equals(g.piece(id).hex)) return id;
    }
    return null;
  }
  /** Short Supply in the live bridge: the v4 player has not named the unit yet (no Target counter on it, none moved). */
  boolean ssUnnamed(Turn t, Decision d) {
    if (d.kind != Decision.Kind.SELECT_PIECE || d.msg == null || !"prompt.shortSupply".equals(d.msg.key) || ueSide == null || d.side == ueSide) return false;
    if (ssMarked(t, d) != null) return false;
    for (int id : d.pieces) { Piece p = g.piece(id); Hex w = logHex(p, after(t)); if (p.hex != null && w != null && !w.equals(p.hex)) return false; }
    return true;
  }
  /** Epic v4: the side on turn dropped a Tactician card's marker on this unit in the turn's move phase. */
  boolean tacMarked(Turn t, V4Turns.Unit u) {
    // (not Short Supply: its marker goes on the unit it sends back, which takes no order: Möckern, 22 Dec 2026)
    for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY && tacOf(e) != null && tacOf(e) != Tactician.SHORT_SUPPLY && sideOf(e.side) == t.side && e.step < t.moveEnd)
      for (int[] mk : log.tacMarks) if (mk[0] > e.step && mk[0] <= e.step + 6) { Hex h = u.hexAt(mk[0]); if (h != null && h.c == mk[1] && h.r == mk[2]) return true; }
    return false;
  }
  /** A Target counter put down just before the side plays Short Supply (no attack between): the card's, not a fight's
   *  (the Epic bridge test, 27 Dec 2026: the reading took it for an attack and waited on it for good). */
  boolean ssSoon(Turn t, V4Turns.Ev target) {
    for (V4Turns.Ev e : t.evs) {
      if (e.step <= target.step || e.step > target.step + 3) continue;
      if (e.kind == V4Turns.Kind.ATTACK || e.kind == V4Turns.Kind.ROLL) return false;
      if (e.kind == V4Turns.Kind.PLAY && tacOf(e) == Tactician.SHORT_SUPPLY && sideOf(e.side) == sideOf(target.side)) return true;
    }
    return false;
  }
  List<Hex> cardMarks(Turn t, String pre) {
    List<Hex> out = new ArrayList<>();
    String[] f = pre.split(":"); if (f.length < 2) return out;
    Tactician tc; try { tc = Tactician.valueOf(f[1]); } catch (IllegalArgumentException e) { return out; }
    for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY && tc == tacOf(e) && sideOf(e.side) == t.side)
      for (V4Turns.Ev x : t.evs) if (x.kind == V4Turns.Kind.TARGET && (x.step > e.step || tc == Tactician.SHORT_SUPPLY && x.step >= e.step - 3) && x.step <= e.step + 3 && sideOf(x.side) == t.side && x.what != null) {   // (Short Supply: its Target counter may come just before the card)
        Hex h = named(x, t); if (h == null) h = x.hex; if (h != null) out.add(h);
      }
    // (Epic v4: the card's Tactician Card Marker dropped on the unit)
    for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY && tc == tacOf(e) && sideOf(e.side) == t.side)
      for (int[] mk : log.tacMarks) if (mk[0] > e.step && mk[0] <= e.step + 6) out.add(Board.hex(mk[1], mk[2]));
    return out;
  }
  /** The log moves the piece within three steps after playing the card of option prefix pre. */
  boolean movedAfterPlay(Turn t, String pre, Piece p) {
    String[] f = pre.split(":"); if (f.length < 2) return false;
    Tactician tc; try { tc = Tactician.valueOf(f[1]); } catch (IllegalArgumentException e) { return false; }
    String v = v4.get(p.id); V4Turns.Unit lu = v == null ? null : log.units.get(v); if (lu == null) return false;
    for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY && tc == tacOf(e) && sideOf(e.side) == t.side) {
      Hex h0 = lu.hexAt(e.step);
      for (int st = e.step + 1; st <= e.step + 3; st++) { Hex h = lu.hexAt(st); if (h != null && !h.equals(h0)) return true; }
    }
    return false;
  }
  /** A unit of the side not moving in turn t stands on h in the log between steps a and b. */
  boolean foeAt(Turn t, Hex h, int a, int b) {
    for (V4Turns.Unit u : log.units.values()) if (!u.leader && !t.v4side.equals(u.side)) { Hex x = u.hexAt(b); if (h.equals(x)) return true; }
    return false;
  }
  /** Hexes a unit retreats for each flag (its kind's rate; French Conscripts and scenario units 2). */
  static int perFlag(Piece u) { return u.conscript || u.retreat2 ? 2 : u.type == null ? 1 : Math.max(1, u.type.retreatHexes(1)); }
  /** As after(), but up to the next fight's first die: a retreat moved after the next "attacks from" line still belongs here. */
  int afterRoll(Turn t) {
    int a = after(t); if (fight == null) return a;
    int i = t.fights.indexOf(fight);
    if (i + 1 < t.fights.size()) {
      Fight nf = t.fights.get(i + 1);
      // the next fight on the same unit: what it does from that fight's start (a cavalry Retire) is that fight's
      if (nf.target != null && fight.target != null && nf.target.hex != null && nf.target.hex.equals(fight.target.hex)) return a;
      for (Roll r : nf.rolls) if (!r.check) return Math.max(a, r.ev.step - 1);
    }
    // the turn's last fight: the defender's retreat may come late, after the draw, until its own card is played (its
    // choice, with nothing hidden from it revealed: Mark, 2 Dec 2026, an adjustment ending in a legal position)
    int k = turns.indexOf(t);
    if (i + 1 == t.fights.size() && k >= 0 && k + 1 < turns.size()) { Turn nt = turns.get(k + 1); return Math.max(a, fight.lateBack && nt.cardStep > 0 ? nt.cardStep - 1 : nt.from - 1); }
    return a;
  }
  int after(Turn t) {
    if (fight == null) return t.endAct;
    int i = t.fights.indexOf(fight);
    return i + 1 < t.fights.size() ? t.fights.get(i + 1).from - 1 : t.endAct;
  }
  String section(Hex h) {
    int c = h.c, cols = g.scenario.cols;   // left flank, centre, right flank: as the board's dotted lines (13 columns: 1-4, 5-9, 10-13)
    if (cols == 13) return c <= 4 ? "LEFT" : c <= 9 ? "CENTER" : "RIGHT";
    return c <= cols / 3 ? "LEFT" : c <= 2 * cols / 3 ? "CENTER" : "RIGHT";
  }
  static Hex nearest(List<Hex> hs, Hex want) {
    if (hs.isEmpty()) return null; if (want == null) return null;
    Hex best = null; int bd = Integer.MAX_VALUE;
    for (Hex h : hs) { int dd = Board.distance(h, want); if (dd < bd) { bd = dd; best = h; } }
    return best;
  }

  /** How much the log wants a piece ordered: 3 it attacked, 2 it moved and attacked... 0 not at all. */
  /** A Combined Arms artillery the log names sees the target from where the log has it; or (the line of sight opening
   *  only as units move off it) no other artillery that matches the name does. */
  boolean caSees(Turn t, Fight f, V4Turns.Ev ca, Piece p, Hex end) {
    if (f.target == null || f.target.hex == null || ccnue.engine.Combat.los(g, end, f.target.hex, false)) return true;
    for (Piece q : g.pieces()) {
      if (q == p || q.side != p.side || q.isLeader() || q.hex == null || !nameMatches(q, ca.what)) continue;
      String v = v4.get(q.id); V4Turns.Unit u = v == null ? null : log.units.get(v); if (u == null) continue;
      Hex e = u.hexAt(t.moveEnd); if (e == null || (ca.strength > 0 && u.strengthAt(f.from) != ca.strength) || !adjacentTo(e, f.target)) continue;
      if (ccnue.engine.Combat.los(g, e, f.target.hex, false)) return false;
    }
    return true;
  }
  /** The log rolls for the side that is not the Leader's, then takes him off ("applies hit, eliminating" him). */
  boolean caughtEscaping(Turn t, Piece l) {
    String v = v4.get(l.id); V4Turns.Unit u = v == null ? null : log.units.get(v); if (u == null) return false;
    int from = fight == null ? t.from : fight.from, gone = -1;
    for (int s = from; s <= t.to + 1 && gone < 0; s++) if (u.hexAt(s) == null) gone = s;
    if (gone < 0) return false;
    int check = -1; V4Turns.Ev last = null;   // the last roll before he goes, after his casualty check
    for (V4Turns.Ev e : log.events) {
      if (e.step < from || e.step > gone) continue;
      if (e.kind == V4Turns.Kind.LEADER_CHECK) check = e.step;
      if (e.kind == V4Turns.Kind.ROLL && check >= 0 && e.step > check) last = e;
    }
    return last != null && last.side != null && !v4side(l.side).equals(last.side);
  }
  /** Of the hexes a Leader may retreat to, one every way to which passes the enemy (fewest such hexes first). */
  Hex escapeHex(Piece l, List<Hex> hexes) {
    Map<Hex, Integer> cost = new HashMap<>(); Deque<Object[]> q = new ArrayDeque<>(); q.add(new Object[] { l.hex, 0, 0 });
    while (!q.isEmpty()) {
      Object[] x = q.poll(); Hex at = (Hex) x[0]; int steps = (Integer) x[1], enemy = (Integer) x[2];
      if (steps == 3) continue;
      for (Hex n : g.board.rearNeighbours(at, l.side)) {
        Piece eu = g.unitAt(n); int e2 = enemy + (eu != null && eu.side != l.side ? 1 : 0);
        Integer c = cost.get(n); if (c == null || e2 < c) cost.put(n, e2);
        q.add(new Object[] { n, steps + 1, e2 });
      }
    }
    Hex best = null; int bc = Integer.MAX_VALUE;
    for (Hex h : hexes) { Integer c = cost.get(h); if (c != null && c > 0 && c < bc) { bc = c; best = h; } }
    return best;
  }
  int wanted(Turn t, Piece p) {
    String v = v4.get(p.id); if (v == null) return 0;
    V4Turns.Unit u = log.units.get(v);
    Hex from = u.hexAt(t.from - 1), end = u.hexAt(t.moveEnd);
    if (p.isLeader()) { int dm = defaultMoveStep(t, p, null); if (dm > 0 && dm <= t.moveEnd) end = u.hexAt(dm - 1); }   // a Tactician card's default action moves him, not an order
    boolean moved = from != null && (end != null ? !from.equals(end) : exits(t, p));
    // already where the log ends it, moved before the orders (Short Supply on the side's own unit: Möckern, 22 Dec 2026)
    if (moved && !p.isLeader() && !p.ordered && end != null && end.equals(p.hex)) moved = false;
    boolean attacked = false;
    for (Fight f : t.fights) if (f.attack.hex != null && !f.bonus && f.attack.hex.equals(u.hexAt(f.from)) && !p.isLeader()) attacked = true;
    for (Fight f : t.fights) for (V4Turns.Ev ca : f.cas) { /* combined arms: named only */ if (!p.isLeader() && end != null && nameMatches(p, ca.what) && (ca.strength <= 0 || u.strengthAt(f.from) == ca.strength) && caSees(t, f, ca, p, end)) attacked |= adjacentTo(end, f.target); }
    if (p.isLeader()) {
      if (!moved) {   // he stays while the unit he was with moves off: his own order keeps him there
        if (from != null) for (Piece q : g.pieces()) if (q.side == p.side && !q.isLeader() && q.hex != null && from.equals(logHex(q, t.from - 1)) && !from.equals(logHex(q, t.moveEnd)) && logHex(q, t.moveEnd) != null) return 1;
        return 0;
      }
      // a Leader with a unit a March Move star orders moves on that unit's order
      for (Piece q : g.pieces()) if (q.side == p.side && !q.isLeader() && q.hex != null && from.equals(logHex(q, t.from - 1)) && marchMarked(t, q)) return 0;
      // a Leader who went with a unit needs no order of his own
      for (Piece q : g.pieces()) if (q.side == p.side && !q.isLeader() && q.hex != null && from.equals(logHex(q, t.from - 1)) && end.equals(logHex(q, t.moveEnd))) return 0;
      return 1;
    }
    if (!attacked && !moved && !p.isLeader() && p.side == t.side && tacMarked(t, u)) return 1;   // (Epic v4: a Tactician card's marker on it, a card for an ordered unit)
    if (!attacked && !moved && !p.isLeader() && p.type != null && p.type.code.endsWith("A"))   // artillery in an unnamed Combined Arms attack
      for (Fight f : t.fights) if (f.cas.isEmpty() && f.attackRoll != null && f.attack.strength > 0 && f.attackRoll.ev.faces.size() > f.attack.strength + 1 && f.target != null && f.target.hex != null) {
        Hex h = u.hexAt(f.from); if (h != null && Board.distance(h, f.target.hex) <= 5 && !h.equals(f.attack.hex)) return 1;
      }
    return attacked && moved ? 4 : attacked ? 3 : moved ? 2 : 0;
  }
  /** Did the log take this unit off the battlefield in the move phase, before any fight? Then it left over a map edge
   *  for a banner (Halle's exit hexes): nothing else removes a unit before the dice. */
  boolean exits(Turn t, Piece p) {
    String v = v4.get(p.id); if (v == null || p.isLeader()) return false;
    V4Turns.Unit u = log.units.get(v);
    return u.hexAt(t.from - 1) != null && u.hexAt(t.moveEnd) == null && u.strengthAt(t.moveEnd) > 0;
  }
  boolean adjacentTo(Hex h, V4Turns.Ev target) { return target != null && target.hex != null && Board.distance(h, target.hex) <= 5; }
  static boolean nameMatches(Piece p, String v4name) { return v4name != null && p.type != null && v4name.endsWith(typeName(p)); }
  boolean enemyNear(Turn t, Hex h, int step, Hex from) {
    if (Board.distance(h, from) > 5) return false;
    for (V4Turns.Unit u : log.units.values()) if (!u.leader && !t.v4side.equals(u.side) && h.equals(u.hexAt(step)) && u.strengthAt(step) > 0) return true;
    return false;
  }
  /** The defender's unit a fight's hits name (army, kind and strength), nearest the attacker and within reach. */
  Hex hitTarget(Turn t, Fight x, Hex counter) {
    for (V4Turns.Ev e : x.evs) {
      if (e.kind != V4Turns.Kind.HITS || t.v4side.equals(e.side) || e.what == null) continue;
      String nm = e.what.replaceAll("\\s*\\(.*?\\)", "").trim();
      // the unit under the Target counter, if the hits name its kind: the same target again
      for (V4Turns.Unit u : log.units.values()) if (!u.leader && !t.v4side.equals(u.side) && counter != null && counter.equals(u.hexAt(x.from)) && nm.equals(u.army + " " + typeLabel(u.code))) return counter;
      Hex best = null; int bd = 99;
      for (V4Turns.Unit u : log.units.values()) {
        if (u.leader || t.v4side.equals(u.side) || !nm.equals(u.army + " " + typeLabel(u.code))) continue;
        Hex h = u.hexAt(x.from); if (h == null || u.strengthAt(x.from) != e.strength) continue;
        int d = Board.distance(h, x.attack.hex); if (d <= 5 && d < bd) { bd = d; best = h; }
      }
      return best;
    }
    return null;
  }
  static String typeLabel(String code) { for (Map.Entry<String, String> e : CcnLegacy.TYPES.entrySet()) if (e.getValue().equals(code)) return e.getKey(); return "?"; }
  static String typeName(Piece p) { for (Map.Entry<String, String> e : CcnLegacy.TYPES.entrySet()) if (e.getValue().equals(p.type.code)) return e.getKey(); return "?"; }

  /** A Tactician card the side played in the log that may be played now, outside the windows (Leader Bonus Orders while
   *  ordering, Light Infantry Skirmish while moving...): on the piece the log most wants. */
  Action tacNow(Turn t, Set<String> refused) {
    List<String> now = g.tacDuringMove(t.side); if (now.isEmpty()) return null;
    for (Object[] x : t.tacs) {
      if (x[0] != t.side) continue;
      String pre = "TAC:" + ((Tactician) x[1]).name() + ":";
      String best = null; int bw = 0;
      for (String o : now) {
        if (!o.startsWith(pre) || refused.contains("RESPOND|" + o)) continue;
        String id = o.substring(pre.length()).split("@")[0];
        int w; try {
          Piece q = g.piece(Integer.parseInt(id)); w = wanted(t, q);
          if (q.isLeader() && q.hex != null && x[1] == Tactician.LEADER_BONUS_ORDERS) { Piece u = g.unitAt(q.hex); if (u != null && u.side == q.side && !u.ordered) w = Math.max(w, wanted(t, u)); }   // his unit, ordered with him
          if (w > 0 && movedAfterPlay(t, pre, q)) w += 30;   // the unit the log moves straight after playing the card (the one it is for)
        } catch (RuntimeException e) { continue; }
        if (w > bw) { bw = w; best = o; }
      }
      if (best != null) { t.tacs.remove(x); return new Action(Action.Type.RESPOND, best); }
    }
    return null;
  }
  /** Of a card's options on pieces ("TAC:NAME:id..."), the one on the piece the log most wants: one it puts somewhere
   *  else first (a reserve brought on, a unit moved), then by wanted(). */
  String bestTacOption(Turn t, List<String> options, String pre) {
    String best = null; int bw = -1;
    for (String o : options) {
      if (!o.startsWith(pre)) continue;
      int w = 0;
      try {
        Piece p = g.piece(Integer.parseInt(o.substring(pre.length()).split("[@:]")[0]));
        Hex lh = logHex(p, after(t));
        w = wanted(t, p) + (lh != null && !lh.equals(p.hex) ? 10 : 0);
        { String v = v4.get(p.id); V4Turns.Unit lu = v == null ? null : log.units.get(v); if (lu != null && lu.strengthAt(after(t)) > p.blocks) w += 20; }   // blocks back (a reform, a rally): the unit the log gives them to
        if (p.hex != null && cardMarks(t, pre).contains(p.hex)) w += 50;   // the unit the log marked for the card (Leader Unit Reform's own unit)
        if (movedAfterPlay(t, pre, p)) w += 30;   // the unit the log moves straight after playing the card (the one it is for)
        if (System.getProperty("v4.trace") != null) System.out.println("      tacopt " + o + " " + p.hex + "->" + lh + " w" + w + " after" + after(t) + " end" + t.endAct + " to" + t.to);
      } catch (RuntimeException e) { }
      if (w > bw) { bw = w; best = o; }
    }
    return best;
  }
  Action order(Turn t, Decision d, Set<String> refused) {
    Action a = order0(t, d, refused);
    while (a.type == Action.Type.ORDER && lboHold.contains(a.intArg(0))) { tentative.remove(a.encode()); refused.add(a.encode()); a = order0(t, d, refused); }
    return a;
  }
  /** Whether card move c is in turn t. Epic v4: a draw into the hand of the side whose turn just ended, made after the
   *  next turn's line but before its card, is that turn's late draw (the bridge's export, a player drawing late). */
  boolean drawOfTurn(Turn t, V4Turns.CardMove c) {
    if (!log.epic) return c.step >= t.from && c.step <= t.to;
    int i = turns.indexOf(t);
    Turn prev = i > 0 ? turns.get(i - 1) : null, next = i + 1 < turns.size() ? turns.get(i + 1) : null;
    String to = V4Turns.handSide(c.toMap);
    if (c.step >= t.from && c.step <= t.to) return !(prev != null && t.cardStep > 0 && c.step < t.cardStep && prev.v4side.equals(to) && !t.v4side.equals(to));
    return next != null && next.cardStep > 0 && c.step > t.to && c.step < next.cardStep && t.v4side.equals(to) && !next.v4side.equals(to);
  }
  /** Epic, two cards in two sections: 1 for a unit on the line between them (either card may order it), else 0. */
  int epicShared(Piece p) {
    Card[] ec = g.epicCards(); if (ec == null || ec.length < 2 || p.hex == null) return 0;
    String a = g.epicPlace(0), b = g.epicPlace(1);
    if (a == null || b == null || a.equals(b) || (a.equals("CIC") && b.equals("CIC"))) return 0;
    EnumSet<Board.Flank> f = g.board.flanks(p.hex, p.side);
    if (a.equals("CIC") || b.equals("CIC")) return f.contains(Board.Flank.valueOf(a.equals("CIC") ? b : a)) ? 1 : 0;   // a multi-section card and a section card: the section's units are the section card's too
    return f.contains(Board.Flank.valueOf(a)) && f.contains(Board.Flank.valueOf(b)) ? 1 : 0;
  }
  /** Epic, the first of two cards giving orders: a unit only the second card's section holds waits for that card. */
  /** Is the card giving the orders now a Take Command card (Epic: the card of the two whose orders are being given)? */
  boolean takeCommandNow(Turn t) {
    Card[] ec = log.epic ? g.epicCards() : null; int i = g.epicCardNow();
    Card c = ec != null && i >= 0 && i < ec.length && ec[i] != null ? ec[i] : t.card;
    return c != null && c.isTakeCommand();
  }
  Action takeCommandStart(Turn t, Decision d, List<Integer> ids, Set<String> refused) {
    int wantN = 0; for (int id : ids) { Piece p = g.piece(id); if (!p.ordered && wanted(t, p) > 0 && !marchMarked(t, p) && !laterCard(p)) wantN++; }
    if (wantN < 2) return null;
    Set<Integer> offered = new HashSet<>(d.pieces);
    for (Piece p : g.pieces()) if (p.side == t.side && p.ordered && offered.contains(p.id)) return null;   // the chain has begun
    List<String> h = g.encodedHistory(); int best = -1, bestN = 0;
    for (int id : ids) {
      Piece p = g.piece(id); if (p.ordered || p.isLeader() || wanted(t, p) == 0 || marchMarked(t, p) || laterCard(p)) continue;
      String enc = new Action(Action.Type.ORDER, String.valueOf(id)).encode(); if (refused.contains(enc)) continue;
      int n;
      try {
        Game s = Game.replay(g.scenario, h); s.apply(Action.decode(enc));
        Set<Integer> tried = new HashSet<>(); tried.add(id);
        for (boolean grew = true; grew; ) {
          grew = false; Decision sd = s.decision(); if (sd == null || sd.kind != Decision.Kind.ORDER) break;
          Integer pick = null;
          for (int q : sd.pieces) { Piece r = g.piece(q); if (!tried.contains(q) && !r.isLeader() && wanted(t, r) > 0 && !marchMarked(t, r) && !laterCard(r)) { pick = q; break; } }
          if (pick == null) for (int q : sd.pieces) { Piece r = g.piece(q); if (!tried.contains(q) && r.isLeader() && !r.ordered) { pick = q; break; } }
          if (pick == null) break;
          tried.add(pick);
          try { s.apply(new Action(Action.Type.ORDER, String.valueOf(pick))); grew = true; } catch (RuntimeException e) { grew = true; }
        }
        n = 0; for (Piece r : s.pieces()) if (r.side == t.side && r.ordered && !r.isLeader() && wanted(t, g.piece(r.id)) > 0) n++;
      } catch (RuntimeException e) { continue; }
      if (n > bestN) { bestN = n; best = id; }
    }
    return best < 0 ? null : new Action(Action.Type.ORDER, String.valueOf(best));
  }
  boolean laterCard(Piece p) {
    Card[] ec = g.epicCards(); if (ec == null || ec.length < 2 || ec[1] == null || p.hex == null || g.epicCardNow() != 0) return false;
    // the first card holds its units in place (Fire and Hold, Give Them Cold Steel): a unit the log moves is the later card's
    if ((ec[0] == Card.FIRE_AND_HOLD || ec[0] == Card.GIVE_THEM_COLD_STEEL) && cur != null) { Hex end = logHex(p, cur.moveEnd); if (end != null && !end.equals(p.hex)) return true; }
    String a = g.epicPlace(0), b = g.epicPlace(1);
    // La Grande Manoeuvre's units move but don't battle: a unit the log has battle is the later card's when that card may
    // order it (Austerlitz, bridge: La Grande Manoeuvre on the right, Recon in Force, its unit attacking unmoved)
    if (ec[0] == Card.LA_GRANDE_MANOEUVRE && ec[1] != Card.LA_GRANDE_MANOEUVRE && !p.isLeader() && cur != null && wanted(cur, p) >= 3 && laterMayOrder(p, ec[1], b)) return true;
    if (b == null || b.equals("CIC") || b.equals(a)) return false;
    EnumSet<Board.Flank> f = g.board.flanks(p.hex, p.side);
    if (!f.contains(Board.Flank.valueOf(b))) return false;
    if (a != null && !a.equals("CIC") && !f.contains(Board.Flank.valueOf(a))) return true;
    // a unit either card may order (on the two sections' border, or the first card a multi-section one, whose share is
    // otherwise the log's): the later card's when only that card's tactic lets it go as far as the log moves it
    // (Dresden: Coordinated Advance and a Bombard on the left, whose battery moves 3 hexes)
    Hex end = cur == null ? null : logHex(p, cur.moveEnd);
    if (end != null && p.type != null && Game.tacticFor(ec[1], p) && Board.distance(p.hex, end) > p.type.move) return true;
    // a multi-section first card orders any unit, the later tactic card only its own troop type: a unit of that type in
    // its section is the tactic card's (Dresden: Recon in Force and a Cavalry Charge on the left, its one cavalry unit)
    return (a == null || a.equals("CIC")) && p.type != null && Game.tacticFor(ec[1], p);
  }
  /** May the later of two Epic cards, placed at b, order this unit? */
  boolean laterMayOrder(Piece p, Card c, String b) {
    if (b == null || b.equals("CIC")) return true;
    return g.board.flanks(p.hex, p.side).contains(Board.Flank.valueOf(b)) || Game.tacticFor(c, p);
  }
  /** Take Command: a Leader the log moves only with the unit he stands with, to the same hex, and no other unit the log
   *  moves waits for an order: the unit was ordered, not the Leader (the card test, 29 Dec 2026: the reading ordered the
   *  Leader, whose chain then could not take his cavalry). */
  boolean ridesAlone(Turn t, Piece l) {
    Piece u = l.hex == null ? null : g.unitAt(l.hex);
    if (u == null || u.side != l.side || u.ordered || wanted(t, u) == 0 || cur == null) return false;
    Hex le = logHex(l, cur.moveEnd), ue = logHex(u, cur.moveEnd);
    if (le == null || !le.equals(ue)) return false;
    for (Piece q : g.pieces()) if (q != u && q.side == l.side && q.hex != null && !q.isLeader() && !q.ordered && wanted(t, q) > 0) return false;
    return true;
  }
  Action order0(Turn t, Decision d, Set<String> refused) {
    // Take Command: the Leader the log moves is ordered first (his order brings the units near him)
    if (takeCommandNow(t)) {
      boolean leaderOrdered = false, rode = false; for (Piece p : g.pieces()) if (p.side == t.side && p.isLeader() && p.ordered) leaderOrdered = true;
      for (int id : d.pieces) {
        Piece p = g.piece(id); if (!p.isLeader() || p.ordered || wanted(t, p) == 0 || marchMarked(t, p)) continue;
        if (ridesAlone(t, p)) { rode = true; continue; }   // he only went with the unit under him: that unit's own order took him
        Action x = new Action(Action.Type.ORDER, String.valueOf(id));
        if (!refused.contains(x.encode())) { tentative.add(x.encode()); return x; }
      }
      // no Leader the log moves on his own (he rode with a unit): the one nearest the units the log moves is ordered first
      boolean direct = rode;
      {   // (one unit moved and no Leader: the unit's own order, the card's single order: the card test, 29 Dec 2026)
        int n = 0; boolean offered = false;
        for (Piece p : g.pieces()) if (p.side == t.side && p.hex != null && !p.isLeader() && !p.ordered && wanted(t, p) > 0 && !marchMarked(t, p)) { n++; if (d.pieces.contains(p.id)) offered = true; }
        if (n == 1 && offered && !leaderOrdered) direct = true;
      }
      if (log.epic) for (int id : d.pieces) { Piece p = g.piece(id); if (!p.isLeader() && !p.ordered && wanted(t, p) > 0 && !marchMarked(t, p)) direct = true; }   // (Epic: a unit the card may order itself)
      if (!leaderOrdered && !direct) {
        List<Piece> want = new ArrayList<>(); for (Piece p : g.pieces()) if (p.side == t.side && p.hex != null && !p.isLeader() && wanted(t, p) > 0) want.add(p);
        Piece best = null; int bd = Integer.MAX_VALUE;
        for (int id : d.pieces) { Piece l = g.piece(id); if (!l.isLeader() || l.ordered || l.hex == null || marchMarked(t, l) || marchCovered(t, l)) continue; int sum = 0; for (Piece w : want) sum += Board.distance(l.hex, w.hex); if (!want.isEmpty() && sum < bd) { bd = sum; best = l; } }
        if (best != null) { Action x = new Action(Action.Type.ORDER, String.valueOf(best.id)); if (!refused.contains(x.encode())) { tentative.add(x.encode()); return x; } }
      }
    }
    // the orders the card gave for the player (Attack: "all eligible units are ordered for you") that the log does not
    // use, while a piece the log moves waits unordered: take one back, so the spare order can go where the log used it
    {
      List<Piece> waiting = new ArrayList<>();
      for (Piece p : g.pieces()) if (p.side == t.side && p.hex != null && !p.gone && !p.ordered && wanted(t, p) > 0 && !marchMarked(t, p) && !laterCard(p)) waiting.add(p);
      if (log.epic) waiting.sort(Comparator.comparingInt(this::epicShared));
      if (!waiting.isEmpty()) {
        for (Piece q : g.pieces()) {
          if (q.side != t.side || !q.ordered || q.gone || q.isLeader() || wanted(t, q) > 0) continue;
          if (takeCommandNow(t)) { boolean links = false; for (Piece w : waiting) if (!w.isLeader() && (Board.distance(q.hex, w.hex) == 1 || d.pieces.contains(w.id))) links = true; if (links) continue; }   // it links the chain, or the chain reaches a waiting unit now
          Action u = new Action(Action.Type.UNORDER, String.valueOf(q.id));
          if (!refused.contains(u.encode())) { tentative.add(u.encode()); return u; }
        }
        for (int sh = 0; sh <= 1; sh++) for (int want = 4; want >= 1; want--) for (Piece p : waiting) {
          if (d.pieces.contains(p.id) || wanted(t, p) != want || epicShared(p) != sh) continue;   // a Leader with a unit: his own order detaches him
          Action x = new Action(Action.Type.ORDER, String.valueOf(p.id));
          if (!refused.contains(x.encode())) { tentative.add(x.encode()); return x; }
        }
      }
    }
    // (Epic, two cards: a unit only this card can order before one on a section line, which the other card may order)
    List<Integer> ids = new ArrayList<>(d.pieces);
    Card[] ec = log.epic ? g.epicCards() : null;
    if (ec != null && ec.length > 1 && ec[1] != null) ids.sort(Comparator.comparingInt(id -> epicShared(g.piece(id))));
    // Take Command, nothing of its chain ordered yet: start where the chain reaches the most units the log moves
    // (the first order decides which neighbours the card may order next)
    if (log.epic && takeCommandNow(t)) { Action x = takeCommandStart(t, d, ids, refused); if (x != null) { tentative.add(x.encode()); return x; } }
    for (int sh = 0; sh <= 1; sh++) for (int want = 4; want >= 1; want--) for (int id : ids) {
      Piece p = g.piece(id); if (p.ordered || marchMarked(t, p) || laterCard(p)) continue;
      if (wanted(t, p) != want || epicShared(p) != sh) continue;
      Action x = new Action(Action.Type.ORDER, String.valueOf(id));
      if (!refused.contains(x.encode())) { tentative.add(x.encode()); return x; }
    }
    // the orders the card gives are used up (or wanted no more): a Leader Bonus Orders the log played gives one more
    boolean more = false; List<Piece> want = new ArrayList<>();
    for (Piece p : g.pieces()) if (p.side == t.side && p.hex != null && !p.ordered && wanted(t, p) > 0 && !marchMarked(t, p) && !laterCard(p)) { more = true; want.add(p); }
    // Take Command: a unit the log leaves still links the chain to a unit it moves or battles with (the order it uses)
    if (more && takeCommandNow(t)) {
      for (int id : d.pieces) {
        Piece q = g.piece(id); if (q.ordered || q.isLeader() || q.hex == null) continue;
        boolean links = false; for (Piece w : want) if (!w.isLeader() && Board.distance(q.hex, w.hex) == 1) links = true;
        Action x = new Action(Action.Type.ORDER, String.valueOf(id));
        if (links && !refused.contains(x.encode())) { tentative.add(x.encode()); return x; }
      }
    }
    // a Leader offered whose order lets the units the log moves be ordered (Take Command: the Leader first)
    if (more) {
      Piece best = null; int bd = Integer.MAX_VALUE;
      for (int id : d.pieces) { Piece l = g.piece(id); if (!l.isLeader() || l.ordered || marchCovered(t, l)) continue; for (Piece w : want) { int dd = Board.distance(l.hex, w.hex); if (dd < bd) { bd = dd; best = l; } } }
      Action x = best == null ? null : new Action(Action.Type.ORDER, String.valueOf(best.id));
      if (x != null && bd <= 3 && !refused.contains(x.encode())) return x;
    }
    if (more) { Action a = tacNow(t, refused); if (a != null) return a; }
    // Take Command's hexes used up while a unit the log moves waits: the log's Leader Bonus Orders went on the Leader
    // with a unit the chain holds (he and his unit ordered by the card, its hex free for the waiting unit)
    if (more && takeCommandNow(t) && lboHold.isEmpty()) {
      boolean lbo = false; for (Object[] x : t.tacs) if (x[0] == t.side && x[1] == Tactician.LEADER_BONUS_ORDERS) lbo = true;
      List<String> now = lbo ? g.tacDuringMove(t.side) : Collections.<String>emptyList();
      for (String o : now) {
        if (!o.startsWith("TAC:LEADER_BONUS_ORDERS:")) continue;
        Piece l = g.piece(Integer.parseInt(o.substring("TAC:LEADER_BONUS_ORDERS:".length()).split("@")[0]));
        Piece u = l.isLeader() && l.hex != null ? g.unitAt(l.hex) : null;
        if (u == null || u.side != t.side || !u.ordered || u.extraOrder || u.orderCard != null || wanted(t, u) == 0) continue;
        Action x = new Action(Action.Type.UNORDER, String.valueOf(u.id));
        if (refused.contains(x.encode())) continue;
        lboHold.add(u.id); tentative.add(x.encode()); return x;
      }
    }
    for (Piece p : want) if (wanted(t, p) >= 2) unordered.add(p.id);   // moves the log makes beyond the card's orders
    if (System.getProperty("v4.trace") != null) { StringBuilder sb = new StringBuilder("      ordered:"); for (Piece p : g.pieces()) if (p.side == t.side && p.ordered) sb.append(" #" + p.id + " " + p.label() + "@" + p.hex); sb.append(" want:"); for (Piece p : want) sb.append(" #" + p.id + "@" + p.hex + " w" + wanted(t, p)); sb.append(" now:" + g.tacDuringMove(t.side) + " tacs:"); for (Object[] x : t.tacs) sb.append(" " + x[1]); System.out.println(sb); }
    return new Action(Action.Type.ORDERS_DONE);
  }

  Action move(Turn t, Decision d, Set<String> refused) {
    { Action a = tacNow(t, refused); if (a != null) return a; }
    // the moves the rules allow as logged, in the order the log made them
    List<Piece> ps = new ArrayList<>();
    for (Piece p : g.pieces()) if (p.side == t.side && p.ordered && p.hex != null && !moved.contains(p.id)) ps.add(p);
    ps.sort(Comparator.comparingInt(p -> firstMove(t, p)));
    for (Piece p : ps) {
      Hex want = logHex(p, t.moveEnd);
      if (want == null && exits(t, p)) {   // off the battlefield for a banner: the nearest exit the rules allow
        Map<Hex, Integer> r = g.reachable(p);
        Hex off = null; for (Hex h : r.keySet()) if (!g.board.onBoard(h) && (off == null || r.get(h) < r.get(off))) off = h;
        if (off != null) want = off;
      }
      // a Leader moved for a Tactician card's default action (the card discarded right after): that move comes then
      if (p.isLeader()) { int dm = defaultMoveStep(t, p, null); if (dm > 0) want = logHex(p, dm - 1); }
      // a Leader the log moved only after the turn's end (the UE-made logs move him then): his move
      if (p.isLeader() && want != null && want.equals(p.hex)) { Hex a = logHex(p, t.endAct), z = logHex(p, t.to); if (want.equals(a) && z != null && !z.equals(a)) want = z; }
      if (want != null && want.equals(p.hex) && p.inSquare() && !p.isLeader()) {   // ordered out of square where it stands (its card back to the hand)
        V4Turns.Unit lu = log.units.get(v4.get(p.id));
        if (lu != null && lu.squareAt(t.from - 1) > 0 && lu.squareAt(t.moveEnd) == 0) {
          Action u = new Action(Action.Type.MOVE, String.valueOf(p.id), "unsquare");
          if (!refused.contains(u.encode())) { tentative.add(u.encode()); return u; }
        }
      }
      if (want == null || want.equals(p.hex)) { moved.add(p.id); continue; }
      if (p.inSquare()) {   // a unit in square the log moves: it leaves its square first
        Action u = new Action(Action.Type.MOVE, String.valueOf(p.id), "unsquare");
        if (!refused.contains(u.encode())) { tentative.add(u.encode()); return u; }
      }
      Map<Hex, Integer> r = g.reachable(p);
      if (TRACE != null && TRACE.equals(t.v4side + t.number)) System.out.println("      move? " + p + " -> " + want + " reach " + r.keySet());
      if (!r.containsKey(want)) continue;
      moved.add(p.id);
      Action x = new Action(Action.Type.MOVE, String.valueOf(p.id), want.toString());
      if (!refused.contains(x.encode())) return x;
    }
    // the rest: moves the rules do not allow as logged
    for (Piece p : ps) {
      if (moved.contains(p.id)) continue;
      moved.add(p.id);
      Hex want = logHex(p, t.moveEnd);
      if (want == null) continue;
      String why = whyNot(p, want);
      if (String.valueOf(p.id).equals(System.getProperty("v4.watch"))) { StringBuilder sb = new StringBuilder("    WATCHMOVE " + p + " @" + p.hex + " -> " + want + " ordered " + p.ordered + " card " + g.epicCardNow() + ":"); for (Piece q : g.pieces()) if (q.hex != null && Board.distance(q.hex, p.hex) <= 2) sb.append(" ").append(q.id).append("@").append(q.hex); System.out.println(sb); }
      if (g.unitAt(want) == null || p.isLeader()) {
        if (tryApply(override("PLACE", String.valueOf(p.id), want.toString()))) correction(why, p + " to " + want);
      }
    }
    return new Action(Action.Type.MOVES_DONE);
  }
  /** Why a move the log made is not legal (a Rules note's reason). */
  String whyNot(Piece p, Hex to) {
    if (!p.ordered) return "a unit must be ordered to move";
    int dist = p.hex == null ? 99 : Board.distance(p.hex, to);
    Piece there = g.unitAt(to);
    if (there != null && there != p) return "a unit may not move onto a hex another unit holds";
    if (g.impassableFor(to, p)) return "this unit may not enter that terrain";
    return "the move is longer than the unit may go, or its path is blocked (" + dist + " hexes)";
  }
  int firstMove(Turn t, Piece p) {
    String v = v4.get(p.id); V4Turns.Unit u = v == null ? null : log.units.get(v); if (u == null) return Integer.MAX_VALUE;
    Hex from = u.hexAt(t.from - 1);
    // a unit dragged out and back to where it started (the players' own correction) moves when it leaves for good
    int first = Integer.MAX_VALUE;
    for (int[] r : u.track) {
      if (r[0] < t.from || r[0] > t.moveEnd) continue;
      boolean home = from != null && r[1] == from.c && r[2] == from.r;
      if (home) first = Integer.MAX_VALUE; else if (first == Integer.MAX_VALUE) first = r[0];
    }
    return first;
  }

  /** Hits on the side that attacked last turn, after a roll at the turn's change and before the next card: that roll was
   *  the last fight's battle back (a timeline's or reinforcement roll hits nobody). */
  static boolean hitsBack(Turn pt, Turn t, int step) {
    int end = t.cardStep >= 0 ? t.cardStep : step + 8;
    for (List<V4Turns.Ev> l : List.of(pt.evs, t.evs)) for (V4Turns.Ev e : l)
      if (e.kind == V4Turns.Kind.HITS && e.step > step && e.step < end && pt.v4side.equals(e.side)) return true;
    return false;
  }
  /** A fight whose target the log names as a square ("... (Square #1)"): a defender's roll before the attacker's is the
   *  square battling first against cavalry, not the last fight's battle back. */
  static boolean sqTarget(Fight f) { return f.target != null && f.target.text != null && f.target.text.contains("(Square"); }
  Fight caTry; String caEnc;
  /** Answers that are the reader's guesses (a Combined Arms the log does not name...): refused, they are not errors. */
  final Set<String> tentative = new HashSet<>();
  Action combat(Turn t, Decision d, Set<String> refused) {
    if (caTry != null && refused.contains(caEnc)) for (Roll r : caTry.rolls) r.used = false;   // the guessed Combined Arms refused: the plain attack
    caTry = null;
    while (fightIx < t.fights.size()) {
      Fight f = t.fights.get(fightIx);
      if (f.attackRoll != null && f.attackRoll.used) { fightIx++; continue; }
      Hex ah = f.attack.hex, th = f.target == null ? null : f.target.hex;
      Piece a = ah == null ? unnamedAttacker(t, f, th) : at(ah, t.side), tg = th == null ? null : at(th, t.side.other());
      if (a != null && a.isLeader()) { Piece u = g.unitAt(a.hex); if (u != null && u.side == t.side) a = u; }
      // an attacker the log does not name, guessed from a counter left standing: one that may make this attack, if any
      if (ah != null && th != null && (f.attack.what == null || f.attack.what.isEmpty()) && (a == null || !a.ordered || !g.attackTargets(a).contains(th))) { Piece u = unnamedAttacker(t, f, th); if (u != null) a = u; else if (a != null && a.battled) { u = looseAttacker(t, th); if (u != null) a = u; } }
      // a Target counter dropped on a hex the attacker cannot reach (on a card, on another unit): the unit its hits name
      if (a != null && th != null && f.attack.hex != null && !g.attackTargets(a).contains(th)) {
        Hex alt = hitTarget(t, f, null);
        if (alt != null && g.attackTargets(a).contains(alt)) { th = alt; tg = at(th, t.side.other()); if (f.target != null) f.target.hex = alt; }
      }
      if (a == null || tg == null || th == null || !g.attackTargets(a).contains(th)) {
        // a fight the rules do not allow here: the players' own correction if no dice were rolled for it
        if (f.attackRoll == null) { fightIx++; continue; }
        if (System.getProperty("v4.trace") != null && a != null) System.out.println("      no fight: " + a + " moved " + a.moved + " ordered " + a.ordered + " targets " + g.attackTargets(a));
        boolean lateIn = false; if (tg == null && th != null) for (Piece q : g.pieces()) if (q.side != t.side && th.equals(logHex(q, f.from)) && movedOffTurn(q, f.from)) lateIn = true;
        String why = a == null && retreatedFrom(t, ah, f.from) ? "a unit that takes a flag it cannot ignore must retreat, so it could not advance and make a bonus combat" : a == null && underNear(ah, f.from) ? "the dice the players did not roll count as misses, so there was no advance and no bonus combat after it" : a == null ? (lateTo(t, ah, f.from) ? "every move is made before the first battle, so a unit moved onto that hex after the dice could not attack from it" : "no unit of the side to attack from that hex") : tg == null ? (lateIn ? "a unit moves only in its own side's turn, so the target was not on that hex" : "no enemy unit on the target hex") : !a.ordered ? "only an ordered unit may battle" : a.battled ? "a unit battles once a turn" : a.type != null && a.moved > a.type.moveBattle && g.attackTargets(a).isEmpty() ? moveBattleWhy(a) : rangeWhy(a, th);
        if (takenBack(t, f)) note("players' own fix or no effect: a fight the rules do not allow left nothing on the board (" + why + ")");   // (Mark, 9 Dec 2026: Fire and Hold out of range, hits undone)
        else correction(why, (a == null ? "?" : a.toString()) + " at " + th);
        f.attackRoll.used = true; f.attackRoll.aside = true; fightIx++; continue;
      }
      List<String> args = new ArrayList<>(); args.add(String.valueOf(a.id)); args.add(th.toString());
      for (V4Turns.Ev ca : f.cas) {   // the named unit: of that kind, then one that may join (ordered, not battled, sees the target), then its strength
        Piece pick = null; int ps = -1;
        for (Piece q : g.pieces()) {
          if (q.side != t.side || q.isLeader() || q.hex == null || q == a || !nameMatches(q, ca.what) || args.contains(String.valueOf(q.id)) || Board.distance(q.hex, th) > 5) continue;
          int sc = (q.ordered && !q.battled ? 4 : 0) + (g.attackTargets(q).contains(th) ? 2 : 0) + (ca.strength > 0 && q.blocks == ca.strength ? 1 : 0);
          if (sc > ps) { ps = sc; pick = q; }
        }
        if (pick != null) args.add(String.valueOf(pick.id));
      }
      if (f.cas.isEmpty() && f.attackRoll != null && g.attackDiceAgainst(a, th) < f.attackRoll.ev.faces.size()) {
        // more dice than the attacker rolls alone and no "adds ... to Combined Arms" line: a Combined Arms attack the log
        // did not name (an ordered unit that has not battled and may battle the target, artillery first)
        List<Piece> qs = new ArrayList<>();
        for (Piece q : g.pieces()) if (q.side == t.side && !q.isLeader() && q.hex != null && q != a && q.ordered && !q.battled && g.attackTargets(q).contains(th)) qs.add(q);
        qs.sort(Comparator.comparingInt(q -> q.type.code.endsWith("A") || q.type.code.contains("ART") ? 0 : 1));
        for (Piece q : qs) {
          List<String> a2 = new ArrayList<>(args); a2.add(String.valueOf(q.id));
          Action x2 = new Action(Action.Type.ATTACK, a2.toArray(new String[0]));
          if (!refused.contains(x2.encode())) { startFight(f, fightIx); caTry = f; caEnc = x2.encode(); tentative.add(caEnc); return x2; }
        }
      }
      Action x = new Action(Action.Type.ATTACK, args.toArray(new String[0]));
      if (args.size() > 2 && refused.contains(x.encode())) {   // the unit the log adds may not join: the attack alone, its dice counted, the rest set aside
        Action x1 = new Action(Action.Type.ATTACK, args.get(0), args.get(1));
        if (!refused.contains(x1.encode())) {
          boolean gb = false; for (V4Turns.Ev ca : f.cas) if (ca.text != null && ca.text.contains("Grand Battery")) gb = true;
          correction(gb ? "a battery joins a Grand Battery only if it is ordered, has not moved, is next to a battery already in it and has the target in range and sight"
            : "a unit joins a Combined Arms attack only if it is ordered, may battle this turn and has the target in range and sight", g.piece(Integer.parseInt(args.get(2))) + " at " + th);
          startFight(f, fightIx); return x1;
        }
      }
      if (refused.contains(x.encode())) { if (f.attackRoll != null) { f.attackRoll.aside = true; f.attackRoll.used = true; } fightIx++; continue; }
      startFight(f, fightIx);
      if (args.size() > 2) { tentative.add(x.encode()); caTry = f; caEnc = x.encode(); }
      return x;
    }
    return new Action(Action.Type.COMBAT_DONE);
  }
  /** The hex of the log's unit a "targets" line names ("French Foot Artillery [3]"): the one of that army, kind and strength
   *  then, the one under the Target counter if it is one of them, else the one whose strength changes soonest after. */
  Hex named(V4Turns.Ev e, Turn t) {
    String what = e.what.replaceAll("\\s*\\(.*?\\)", "").trim(), army = "", rest = what;
    int sp = what.indexOf(' '); if (sp > 0) { army = what.substring(0, sp); rest = what.substring(sp + 1); }
    String code = CcnLegacy.TYPES.get(rest); if (code == null) return null;
    List<V4Turns.Unit> c = new ArrayList<>();
    for (V4Turns.Unit u : log.units.values()) if (!u.leader && code.equals(u.code) && army.equals(u.army) && u.hexAt(e.step) != null && (e.strength == 0 || u.strengthAt(e.step) == e.strength)) c.add(u);
    if (c.isEmpty()) return null;
    for (V4Turns.Unit u : c) if (u.hexAt(e.step).equals(e.hex)) return e.hex;
    V4Turns.Unit best = c.get(0); int bs = Integer.MAX_VALUE;
    for (V4Turns.Unit u : c) for (int s = e.step + 1; s <= Math.min(t.to, e.step + 30) && s < bs; s++) {
      Hex h = u.hexAt(s); if (h == null || !h.equals(u.hexAt(e.step)) || u.strengthAt(s) != u.strengthAt(e.step)) { bs = s; best = u; break; }
    }
    return best.hexAt(e.step);
  }
  /** The attacker of a fight the log does not name: an ordered unit that has not battled, may battle the target and rolls
   *  the log's number of dice there (the units the log wants most first). */
  Piece unnamedAttacker(Turn t, Fight f, Hex th) {
    if (th == null) return null;
    int n = f.attackRoll == null ? -1 : f.attackRoll.ev.faces.size();
    Piece best = null; int bw = -1;
    for (Piece p : g.pieces()) {
      if (p.side != t.side || p.isLeader() || p.hex == null || !p.ordered || p.battled || !g.attackTargets(p).contains(th)) continue;
      int w = wanted(t, p) + (n >= 0 && g.attackDiceAgainst(p, th) == n ? 10 : 0);
      if (w > bw) { bw = w; best = p; }
    }
    return best;
  }
  /** The attacker of a fight the log does not name when no unit may legally make it: an ordered unit that has not battled
   *  and stands within its reach of the target (the nearest), so the Rules note gives the rule that unit broke. */
  /** How far the log moved a piece this turn before a step (after the turn, when the engine's move counts are cleared). */
  static String moveBattleWhy(Piece a) {
    return a.type.moveBattle == 0 ? "a " + a.type.name + " unit that moves may not battle that turn"
      : "a unit that moves more than " + a.type.moveBattle + (a.type.moveBattle == 1 ? " hex" : " hexes") + " may not battle that turn";
  }
  int logMoved(Turn t, Piece p, int s) { Hex a = logHex(p, t.from - 1), b = logHex(p, s); return a == null || b == null ? 0 : Board.distance(a, b); }
  Piece looseAttacker(Turn t, Hex th) {
    Piece best = null; int bd = 99;
    for (Piece p : g.pieces()) {
      if (p.side != t.side || p.isLeader() || p.hex == null || p.battled || !(p.ordered || wasOrdered.contains(p.id))) continue;
      int d = Board.distance(p.hex, th); if (d > Math.max(1, p.type == null ? 1 : p.type.range)) continue;
      if (d < bd) { bd = d; best = p; }
    }
    return best;
  }
  void startFight(Fight f, int i) {
    heldOver();
    fight = f; fightIx = i; clearDice(); fightDice = 0;
    // every roll of the fight, in the log's order (First Strike's and a square's before the attacker's, a battle back
    // after), each read left to right; Leader casualty checks are put first when the engine asks for one
    // (Charge if Charged: the two rolls are simultaneous, the engine throws the attacker's first, whoever the log has first)
    if ("TAC:CHARGE_IF_CHARGED".equals(f.defenderTac)) for (Roll r : f.rolls) if (!r.check && r.side == g.active()) { load(r); fightDice += r.ev.faces.size(); break; }
    if (ueSide != null) for (Roll r : f.rolls) if (r.side == ueSide) r.used = true;   // the bridge: UE's dice come with its own answers
    for (Roll r : f.rolls) if (!r.check && !r.used) { load(r); fightDice += r.ev.faces.size(); }
    // a short throw topped up with the opponent's agreement in chat (Mark, 6 Dec 2026: the missing dice are rolled only
    // if both players agree): the added dice belong to the attacker's throw
    if (f.attackRoll != null) {
      Roll up = null;
      for (Roll r : f.rolls) if (r != f.attackRoll && !r.check && r.side == f.attackRoll.side && r.ev.step > f.attackRoll.ev.step) { up = r; break; }
      if (TRACE != null && up != null) System.out.println("      topup " + up + " agreed " + agreedTopUp(f.attackRoll, up) + " segs " + segs.stream().map(h -> h[0] + "/" + h[1]).collect(java.util.stream.Collectors.toList()) + " dice " + dice);
      if (up != null && agreedTopUp(f.attackRoll, up)) {
        List<int[]> sg = new ArrayList<>(segs); List<Face> q = new ArrayList<>(dice);
        int at = 0, si = 0;
        for (int[] h : sg) { if (h[0] == f.attackRoll.ev.faces.size() && at + h[0] <= q.size() && q.subList(at, at + h[0]).equals(f.attackRoll.ev.faces)) break; at += h[0]; si++; }
        if (si + 1 < sg.size() && sg.get(si + 1)[0] == up.ev.faces.size() && q.subList(at + sg.get(si)[0], at + sg.get(si)[0] + up.ev.faces.size()).equals(up.ev.faces)) {
          sg.get(si)[0] += sg.get(si + 1)[0]; sg.remove(si + 1);
          segs.clear(); segs.addAll(sg);
        }
      }
    }
    // Lancers re-roll their flags in melee (not against Cuirassiers): a log with no re-roll after the attacker's flags has
    // those dice missing; each counts as a miss, added to the attacker's own throw so no later roll is taken for it
    Piece a = f.attack == null ? null : at(f.attack.hex, g.active()), tg = f.target == null ? null : at(f.target.hex, g.active().other());
    if (a != null && tg != null && a.type != null && a.type.is(ccnue.engine.Types.Trait.LANCER) && tg.type != null && !tg.type.is(ccnue.engine.Types.Trait.CUIRASSIER) && f.attackRoll != null && Board.distance(a.hex, tg.hex) == 1) {
      int fl = 0; for (Face x : f.attackRoll.ev.faces) if (x == Face.FLAG) fl++;
      boolean again = false; for (Roll r : f.rolls) if (!r.check && r != f.attackRoll && r.side == g.active() && r.ev.step > f.attackRoll.ev.step && r.ev.faces.size() == fl) again = true;
      if (fl > 0 && !again) {
        List<Face> q = new ArrayList<>(dice); dice.clear(); List<int[]> sg = new ArrayList<>(segs); segs.clear();
        int at = 0, si = 0;   // the attacker's throw: the first segment of its size that starts with its faces
        for (int[] h : sg) { if (h[0] == f.attackRoll.ev.faces.size() && q.subList(at, at + h[0]).equals(f.attackRoll.ev.faces)) break; at += h[0]; si++; }
        if (si < sg.size()) {
          Face m = Face.ARTILLERY; for (Face x : new Face[] { Face.ARTILLERY, Face.CAVALRY, Face.INFANTRY }) if (!x.name().equals(a.type.arm.name()) && !x.name().equals(tg.type.arm.name())) { m = x; break; }
          for (int k = 0; k < fl; k++) q.add(at + f.attackRoll.ev.faces.size(), m);
          sg.get(si)[0] += fl; unlogged += fl; fightDice += fl;
          underFights.add(f);
          correction("Lancers re-roll their flags in melee, except against Cuirassiers; a re-roll the players did not make counts as a miss", a + " at " + tg.hex);
        }
        dice.addAll(q); segs.addAll(sg);
      }
    }
  }
  /** The roll's dice next for the engine. */
  void load(Roll r) { if (r == null || r.used) return; r.used = true; dice.addAll(r.ev.faces); if (!r.ev.faces.isEmpty()) segs.addLast(new int[] { r.ev.faces.size(), 0 }); }
  Roll nextCheck(Turn t, Side roller) {
    // the current fight's own check rolls first, the earliest (whoever rolled it; a check rolled twice: the first stands)
    if (fight != null) {
      int i = t.fights.indexOf(fight), end = i >= 0 && i + 1 < t.fights.size() ? t.fights.get(i + 1).from : Integer.MAX_VALUE;
      for (Roll r : t.rolls) if (r.check && !r.used && r.ev.step >= fight.from && r.ev.step < end) return r;
    }
    for (Roll r : t.rolls) if (r.check && !r.used && (roller == null || r.side == roller)) return r;
    for (Roll r : t.rolls) if (r.check && !r.used) return r;
    return null;
  }

  /** The step at which the log moves Leader p for a Tactician card's default action (the move made just before the card
   *  is discarded from the hand unplayed; card c, or any), else -1. */
  /** Epic v4: one of the turn's March Move stars lies on this unit (V4Turns.marchMarks): the star orders it, not the card. */
  /** A Leader standing with a unit a March Move star orders: he goes on that unit's order, never on one of his own. */
  boolean marchCovered(Turn t, Piece l) {
    Hex from = logHex(l, t.from - 1); if (from == null) return false;
    for (Piece q : g.pieces()) if (q.side == l.side && !q.isLeader() && q.hex != null && from.equals(logHex(q, t.from - 1)) && marchMarked(t, q)) return true;
    return false;
  }
  boolean marchMarked(Turn t, Piece p) {
    String v = v4.get(p.id); V4Turns.Unit u = v == null ? null : log.units.get(v); if (u == null) return false;
    for (int[] mk : log.marchMarks) {
      if (mk[0] < t.from || mk[0] > t.to) continue; Hex h = u.hexAt(mk[0]); if (h == null || h.c != mk[1] || h.r != mk[2]) continue;
      if (!p.isLeader()) return true;
      // a Leader: the star is his only when no unit of his side stands with him (Napoleon's Scout marches Lannes alone)
      boolean shared = false; for (V4Turns.Unit o : log.units.values()) if (o != u && !o.leader && u.side.equals(o.side) && h.equals(o.hexAt(mk[0]))) shared = true;
      if (!shared) return true;
    }
    return false;
  }
  int defaultMoveStep(Turn t, Piece p, V4Turns.CardMove only) {
    String v = v4.get(p.id); V4Turns.Unit u = v == null ? null : log.units.get(v); if (u == null) return -1;
    for (V4Turns.CardMove c : log.cards) {
      if (only != null && c != only) continue;
      if (c.step < t.from || c.step > t.to || !c.cardType.equals("Tactician") || !v4side(p.side).equals(V4Turns.handSide(c.fromMap)) || c.toDeck == null || !c.toDeck.contains("Discard")) continue;
      boolean played = false; for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY && e.step >= c.step - 2 && e.step <= c.step && c.name.equals(e.what)) played = true;
      if (played || tactician(c.name) == null) continue;
      int found = -1, end = c.step + 3;   // (up to the next card the hand discards: Laon, five Leaders moved by five cards in a row)
      for (V4Turns.CardMove n : log.cards) if (n.step > c.step && n.step <= end && n.cardType.equals("Tactician") && c.fromMap != null && c.fromMap.equals(n.fromMap) && n.toDeck != null && n.toDeck.contains("Discard")) end = n.step - 1;
      for (int[] r : u.track) if (r[0] >= c.step && r[0] <= end && r[0] >= t.from && r[0] <= Math.max(t.to, end)) {   // (the turn's last act: the move can come just after the log's turn end)
        Hex was = u.hexAt(r[0] - 1); if (was != null && r[1] != 0 && (was.c != r[1] || was.r != r[2])) found = r[0]; }
      if (found > 0) return found;
    }
    return -1;
  }
  /** The step of the first Tactician card the log discards from this side's hand for its default action that is still to
   *  come and offered now (MAX_VALUE if none). */
  int pendingDefault(Turn t, Decision d) {
    int first = Integer.MAX_VALUE;
    for (V4Turns.CardMove c : log.cards) {
      if (c.step < t.from || c.step > t.to || !c.cardType.equals("Tactician") || !v4side(d.side).equals(V4Turns.handSide(c.fromMap)) || c.toDeck == null || !c.toDeck.contains("Discard") || usedDefaults.contains(c)) continue;
      boolean played = false; for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY && e.step >= c.step - 2 && e.step <= c.step && c.name.equals(e.what)) played = true;
      Tactician tc = tactician(c.name); if (played || tc == null) continue;
      boolean offered = false; for (String o : d.options) offered |= o.startsWith("DEFAULT:" + tc.name() + ":");
      if (offered) first = Math.min(first, c.step);
    }
    return first;
  }
  /** The bridge, the v4 player's open turn: a unit left a building and the log has no Garrison there yet, nor anything
   *  later (another unit moved on, a fight, the End Turn): the v4 player may still put the Garrison marker down, so the
   *  answer waits (Epic, the bridge test, 27 Dec 2026: "no Garrison" was read before the marker came). */
  boolean garrisonDue(Turn t, Decision d) {
    if (!live || !open || ueSide == null || t.side == ueSide || d.side == ueSide || d.msg == null || !"prompt.garrison".equals(d.msg.key) || d.hexes.isEmpty()) return false;
    Hex h = d.hexes.get(0);
    for (V4Turns.Unit lu : log.units.values()) if ("GAR".equals(lu.code) && !ue.containsKey(lu.id) && h.equals(lu.hexAt(after(t))) && firstStep(lu) >= t.from) return false;
    if (ended(t) || !t.fights.isEmpty()) return false;
    Set<Integer> mover = new HashSet<>(d.pieces);
    for (Piece p : g.pieces()) {
      if (p.gone || p.hex == null || p.side != t.side || mover.contains(p.id)) continue;
      Hex w = logHex(p, log.steps); if (w != null && !w.equals(p.hex)) return false;   // the log has gone on: no Garrison
    }
    return true;
  }
  Action respond(Turn t, Decision d) {
    if (d.options.contains("END_TURN")) return new Action(Action.Type.RESPOND, "END_TURN");   // (HOLD_END: the log's End Turn)
    if (d.msg != null && "prompt.garrison".equals(d.msg.key) && !d.hexes.isEmpty()) {   // GMT deck: a Garrison the log puts down in the building the unit left
      Hex h = d.hexes.get(0); boolean put = false;
      for (V4Turns.Unit lu : log.units.values()) if ("GAR".equals(lu.code) && !ue.containsKey(lu.id) && h.equals(lu.hexAt(after(t))) && firstStep(lu) >= t.from) put = true;
      return new Action(Action.Type.RESPOND, put ? "GARRISON" : "NONE");
    }
    if (d.options.contains("NO_QUARTER") && d.options.contains("NO_QUARTER_NO") && !d.pieces.isEmpty()) {   // Blücher's No Quarter: the log takes a block more off the unit after its retreat
      Piece u = g.piece(d.pieces.get(0)); int str = u == null ? -1 : logStrength(u, after(t));
      return new Action(Action.Type.RESPOND, u != null && (str == 0 && logHex(u, after(t)) == null || str >= 0 && str < u.blocks) ? "NO_QUARTER" : "NO_QUARTER_NO");
    }
    Fight f = fight;
    // Capable Tactician: the card the log takes back from the Tactician discards
    boolean takes = false; for (String o : d.options) takes |= o.startsWith("TAKE:");
    if (takes) for (V4Turns.CardMove c : log.cards) {
      if (c.step < t.from || c.step > t.to || c.fromDeck == null || !c.fromDeck.contains("Discard") || !c.toHand() || !c.fromDeck.contains("Tactic")) continue;
      for (String o : d.options) if (o.startsWith("TAKE:")) {
        try { if (CcnLegacy.norm(Tactician.valueOf(o.substring(5)).title).equals(CcnLegacy.norm(c.name))) return new Action(Action.Type.RESPOND, o); } catch (IllegalArgumentException e) { }
      }
    }
    // Tactician cards and First Strike as the log played them
    // Leader Orders a Fall Back is answered before the dice; the unit falls back after them (FALLBACK_AFTER)
    if (f != null && d.side != t.side && f.defenderTac != null && (strikesFirst(f.defenderTac) || f.defenderTac.equals("TAC:LEADER_ORDERS_FALL_BACK") || rolledBefore(f, f.defTacStep))) {
      String want = f.defenderTac;
      for (String o : d.options) if (o.equals(want) || o.startsWith(want + ":")) {
        f.defenderTac = null;
        return new Action(Action.Type.RESPOND, o.equals(want) ? o : bestTacOption(t, d.options, want + ":"));
      }
    }
    if (f != null && d.side == t.side && f.attackerTac != null && rolledBefore(f, f.attTacStep) && f.attTacStep < pendingDefault(t, d)) {
      for (String o : d.options) if (o.equals(f.attackerTac) || o.startsWith(f.attackerTac + ":")) { String a = f.attackerTac; f.attackerTac = null; return new Action(Action.Type.RESPOND, o.equals(a) ? o : bestTacOption(t, d.options, a + ":")); }
    }
    if (f != null && d.side != t.side && d.options.contains("RETIRE") && f.target != null && f.target.hex != null && f.attackRoll != null) {
      // Retire and Reform: the cavalry the log moves off after a fight whose dice show no flag, or that a sabre would have
      // hit and the log takes no block from (only cavalry symbols hit it)
      Piece c = at(f.target.hex, d.side); Hex end = c == null ? null : logHex(c, f.to);
      boolean noFlag = !f.attackRoll.ev.faces.contains(Face.FLAG);
      boolean spared = c != null && f.attackRoll.ev.faces.contains(Face.SABRE) && !f.attackRoll.ev.faces.contains(Face.CAVALRY) && log.units.get(v4.get(c.id)) != null && log.units.get(v4.get(c.id)).strengthAt(f.to) >= c.blocks;
      if (!spared && c != null && log.units.get(v4.get(c.id)) != null) {   // the log takes only the cavalry symbols, not the sabres
        int cav = 0, sab = 0; for (Face x : f.attackRoll.ev.faces) { if (x == Face.CAVALRY) cav++; if (x == Face.SABRE) sab++; }
        V4Turns.Unit lu = log.units.get(v4.get(c.id)); int drop = lu.strengthAt(f.attackRoll.ev.step - 1) - lu.strengthAt(f.to);
        if (sab > 0 && drop == cav && drop < c.blocks) spared = true;
      }
      Hex pre = c == null ? null : logHex(c, f.attackRoll.ev.step - 1);   // moved off before the dice: it retired first
      boolean first = pre != null && !pre.equals(f.target.hex);
      if (f.retire || first || (end != null && !end.equals(f.target.hex) && (noFlag || spared))) { f.retire = false; return new Action(Action.Type.RESPOND, "RETIRE"); }
    }
    if (f != null && d.side != t.side && f.square && d.options.contains("SQUARE")) { f.square = false; return new Action(Action.Type.RESPOND, "SQUARE"); }
    // a Tactician card the side played in the turn, offered now (after any card the log discarded for its default action first)
    int firstDefault = pendingDefault(t, d);
    for (Object[] x : new ArrayList<>(t.tacs)) if (x[0] == d.side && (x.length < 3 || (Integer) x[2] < firstDefault)) for (String o : d.options) {
      String n = ((Tactician) x[1]).name();
      if (f != null && (("TAC:" + n).equals(f.defenderTac) || ("TAC:" + n).equals(f.attackerTac))) continue;   // the fight's own, at its moment
      if (o.equals("TAC:" + n)) { t.tacs.remove(x); return new Action(Action.Type.RESPOND, o); }
      if (o.startsWith("TAC:" + n + ":")) { t.tacs.remove(x); return new Action(Action.Type.RESPOND, bestTacOption(t, d.options, "TAC:" + n + ":")); }
    }
    // a Tactician card's default action: the log discards that card from the hand without playing it (the leader who acts
    // is the one the log moves, or whose section's units it moves)
    boolean defaults = false; for (String o : d.options) defaults |= o.startsWith("DEFAULT:");
    if (defaults) {
      for (V4Turns.CardMove c : log.cards) {
        if (c.step < t.from || c.step > t.to || !c.cardType.equals("Tactician") || !v4side(d.side).equals(V4Turns.handSide(c.fromMap)) || c.toDeck == null || !c.toDeck.contains("Discard")) continue;
        boolean played = false; for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY && e.step >= c.step - 2 && e.step <= c.step && c.name.equals(e.what)) played = true;
        Tactician tc = tactician(c.name); if (played || tc == null || usedDefaults.contains(c)) continue;
        String best = null; int score = -1;
        for (String o : d.options) {
          if (!o.startsWith("DEFAULT:" + tc.name() + ":")) continue;
          int id = Integer.parseInt(o.substring(o.lastIndexOf(':') + 1)); Piece l = g.piece(id);
          Hex a = l.hex, b = logHex(l, t.to); boolean goes = b != null && a != null && !a.equals(b); int sc = defaultMoveStep(t, l, c) > 0 ? (goes ? 4 : 3) : goes ? 2 : 0;   // (a Leader the log leaves where he stands is no default's)
          if (sc > score) { score = sc; best = o; }
        }
        if (best != null) { usedDefaults.add(c); return new Action(Action.Type.RESPOND, best); }
      }
    }
    if (d.options.contains("GUERRILLA") && d.options.contains("DRAW")) {   // a Scout card: the log took a Guerrilla counter for it, or drew its cards
      for (V4Turns.Ev e : log.events) if (e.step >= t.from && e.step <= t.to && e.text != null && (e.text.contains("draws a Guerrilla Action counter") || e.text.contains("draws a Guerrilla counter"))) return new Action(Action.Type.RESPOND, "GUERRILLA");
      return new Action(Action.Type.RESPOND, "DRAW");
    }
    if (d.options.contains("GUERRILLA")) {
      for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY_COUNTER && e.what.startsWith("Guerrilla") && sideOf(e.side) == d.side) return new Action(Action.Type.RESPOND, "GUERRILLA");
    }
    if (d.options.contains("GUERRILLA_ROLL")) { for (Roll r : t.rolls) if (!r.used && r.side == d.side && r.ev.faces.size() == 1) { load(r); break; } return new Action(Action.Type.RESPOND, "GUERRILLA_ROLL"); }
    return null;
  }

  /** The flags a unit ignores; with Iron Will counters, the counters its side plays in the fight are read as they are
   *  (each one a flag beyond the free ones: Mark's ask, 29 Dec 2026, that the bridge reads the v4 player's Iron Will). */
  Action ignore(Turn t, Decision d) {
    Action a = ignore0(t, d);
    int free = -1; for (String o : d.options) if (o.startsWith("FREE:")) free = Integer.parseInt(o.substring(5));
    if (a == null || free < 0 || fight == null || a.type != Action.Type.IGNORE_FLAGS || a.args.size() > 1) return a;
    int played = 0, end = fight.to > fight.from ? fight.to : Integer.MAX_VALUE;
    for (Fight x : t.fights) if (x.from > fight.from) { end = Math.min(end, x.from - 1); break; }
    for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY_COUNTER && e.what.startsWith("Iron Will") && sideOf(e.side) == d.side && e.step >= fight.from && e.step <= end) played++;
    if (played == 0) return a;
    int n = Math.min(d.max, free + played);
    return n == Integer.parseInt(a.arg(0)) ? a : new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n));
  }
  Action ignore0(Turn t, Decision d) {
    Piece u = d.pieces.isEmpty() ? null : g.piece(d.pieces.get(0));
    // Hold the Line Leader, played by the unit's side in this fight
    if (d.options.contains("HOLD_THE_LINE_LEADER") && fight != null && "TAC:HOLD_THE_LINE_LEADER".equals(fight.defenderTac)) {
      fight.defenderTac = null; return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.max), "HTL");
    }
    // the log's own count: "ignore n flags" by the unit's side in this fight
    if (fight != null) for (V4Turns.Ev e : fight.evs) if (e.kind == V4Turns.Kind.IGNORE && sideOf(e.side) == d.side) {
      // (Epic v4 4.0.8: one "ignore 1 flag" line for each flag ignored)
      int sum = 0; for (Iterator<V4Turns.Ev> it = fight.evs.iterator(); it.hasNext(); ) { V4Turns.Ev x = it.next(); if (x.kind == V4Turns.Kind.IGNORE && sideOf(x.side) == d.side) { sum += x.n; it.remove(); } }
      int n = Math.min(d.max, sum);
      // ... unless the unit then retreats all the same (the end result stands: it took the flag)
      Hex to = u == null || u.hex == null ? null : logHex(u, afterRoll(t));
      if (to != null && !to.equals(u.hex) && n > 0) {   // it said it ignored every flag, yet it retreats: one flag taken
        int flags = d.msg != null && d.msg.args.length > 1 && d.msg.args[1] instanceof Integer ? (Integer) d.msg.args[1] : d.max;
        if (n >= flags) n = flags - 1;
        // it retreats further than the flags it kept allow: it ignored fewer (a legal end, the defender's own choice)
        int per = perFlag(u), dist = Board.distance(u.hex, to);
        if (!u.inSquare() && dist > per * (flags - n)) n = Math.max(0, Math.min(n, flags - (dist + per - 1) / per));
      }
      // a square that said it ignored the flags yet lost blocks for them (taken off, or weaker than the hits left it):
      // the flags it took (the end result stands)
      if (u != null && u.inSquare() && u.hex != null && n > 0 && v4.get(u.id) != null && log.units.get(v4.get(u.id)) != null) {
        V4Turns.Unit lu = log.units.get(v4.get(u.id)); int s = afterRoll(t);
        int str = lu.hexAt(s) == null ? 0 : lu.strengthAt(s);
        if (str < u.blocks) n = Math.max(0, n - (u.blocks - str));
      }
      return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(n));
    }
    // else from where it ends: flags not needed to get there are ignored
    int flags = d.msg != null && d.msg.args.length > 1 && d.msg.args[1] instanceof Integer ? (Integer) d.msg.args[1] : d.max;
    if (u != null && u.hex != null) {
      Hex to = logHex(u, afterRoll(t));
      int dist = to == null ? flags : Board.distance(u.hex, to);
      int per = perFlag(u);
      int ign = Math.max(0, Math.min(d.max, flags - (dist + per - 1) / per));
      if (u.inSquare() || (to != null && to.equals(u.hex))) ign = Math.min(d.max, flags);
      // it stays, a block weaker than the hits left it: a flag it could have ignored was taken (no room to retreat)
      if (to != null && to.equals(u.hex) && v4.get(u.id) != null && log.units.get(v4.get(u.id)) != null) {
        int str = log.units.get(v4.get(u.id)).strengthAt(afterRoll(t));
        if (str > 0 && str < u.blocks) ign = Math.max(0, ign - (u.blocks - str));
      }
      for (String o : d.options) if (o.startsWith("NORMAL:")) ign = Math.min(ign, Integer.parseInt(o.substring(7)));   // a square: what it ignores for free
      return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(ign));
    }
    return new Action(Action.Type.IGNORE_FLAGS, "0");
  }

  // ------------------------------------------------------------------ the turn's end: the log's position

  /** Every unit where the log has it and as strong, by overrides (each a Rules note), at step s. */
  /** Units the game brings on after the start (reinforcements, a timeline's arrivals): each paired with the log's unit
   *  of its army and kind that came on nearest its hex (by step s). */
  void newcomers(int s) {
    for (Piece p : g.pieces()) {
      if (p.hex == null || p.gone || v4.containsKey(p.id) || p.type == null) continue;
      V4Turns.Unit best = null; int bd = Integer.MAX_VALUE;
      for (V4Turns.Unit u : log.units.values()) {
        if (ue.containsKey(u.id) || u.leader != p.isLeader() || !u.army.equals(p.nation.label)) continue;
        if (!p.isLeader() && !p.type.code.equals(u.code)) continue;
        Hex h = u.firstHex(s); if (h == null) continue;
        int dd = Board.distance(h, p.hex); if (dd < bd) { bd = dd; best = u; }
      }
      if (best != null) { ue.put(best.id, p.id); v4.put(p.id, best.id); if (TRACE != null) { StringBuilder b = new StringBuilder(); for (int[] q : best.track) b.append(java.util.Arrays.toString(q)); System.out.println("    newcomer " + p + " = " + best + " first " + best.firstHex(s) + " step " + s + " " + b); } }
    }
  }
  static int firstStep(V4Turns.Unit u) { for (int[] x : u.track) if (x[1] != 0) return x[0]; return Integer.MAX_VALUE; }
  Side syncSide;   // the side whose turn is being compared
  void syncUnits(int s, String opening) {
    if (preBattleWait) return;   // (a live room before the deal: Mother Russia's counters, which replace units, still to be read)
    newcomers(s);
    // dice the side on turn rolled after it ended the turn and drew (a combat played on with the new cards seen)
    String late = null; lateAgreed = false;
    if (opening == null && cur != null && s >= cur.to && cur.endAct < cur.to)
      for (V4Turns.Ev e : log.events) if (e.kind == V4Turns.Kind.ROLL && e.step > cur.endAct && e.step <= cur.to && sideOf(e.side) == cur.side) { late = "a turn ends when its player draws; a battle fought after the draw comes too late, and its hits do not count"; lateAgreed = agreedLate(cur, e.step); if (lateAgreed) late = "a battle fought after the draw, agreed by both players in chat: its hits count"; break; }
    // dice rolled beyond what the rules give (read left to right, the excess discounted): what they did does not stand
    int[] h0 = segs.peekFirst(); int pend = h0 != null && h0[1] > 0 && h0[0] > h0[1] ? h0[0] - h0[1] : 0;   // the last roll's, not yet discounted
    if (late == null && opening == null && cur != null && excess + pend > excessTurn) late = "a unit rolls only the dice the rules give it; read left to right, the dice beyond them are discounted";
    // (a unit whose hex another unit still holds waits for that one to move off first)
    // (Leaders last: a unit placed takes its attached Leader with it, and the Leader's own place is then set)
    List<Map.Entry<String, Integer>> todo = new ArrayList<>(ue.entrySet());
    todo.sort(Comparator.comparing(e -> g.piece(e.getValue()).isLeader()));
    for (int pass = 0; pass < 3 && !todo.isEmpty(); pass++) {
    List<Map.Entry<String, Integer>> waiting = new ArrayList<>();
    for (Map.Entry<String, Integer> e : todo) {
      V4Turns.Unit lu = log.units.get(e.getKey()); if (lu == null) continue;
      Piece p = g.piece(e.getValue());
      // the live bridge: the UE player's own units are UE's to show in v4 (UE takes their hits and moves them there once
      // the reading has the v4 player's step: Mark, 21 Dec 2026), so the log is behind on them, never ahead
      if (live && ueSide != null && opening == null && p.side == ueSide) continue;
      int[] a = lu.at(s); if (a == null) continue;
      Hex want = a[0] == 0 ? null : Board.hex(a[0], a[1]);
      boolean gone = want == null || (!p.isLeader() && a[2] <= 0);
      if (gone && !p.gone && p.hex != null) {
        // eliminated, its banner to the enemy as the log's track has it (REMOVE where that is refused)
        String was = p.toString(); boolean under = opening == null && underFight(p, p.hex, true);
        if (quiet(override("ELIM", String.valueOf(p.id))) || tryApply(override("REMOVE", String.valueOf(p.id)))) fixed(opening, late != null ? late : under ? "the dice the players did not roll count as misses, so the hits the log scored with them do not count" : "a unit the log took off was still on the battlefield", was);
        continue;
      }
      if (gone) continue;
      if (p.gone) {
        String[] ra = { String.valueOf(p.id), want.toString(), String.valueOf(Math.max(1, a[2])) };
        String why = opening == null && perFlag(p) > 1 && g.option(Game.SQ_HEXES) && engineSaid(p, "log.squareNoRetreatLoses")
          ? "a unit in square loses a block for each hex it would retreat, and a " + typeName(p) + " unit retreats " + perFlag(p) + " hexes for each flag"
          : "a unit the rules removed is still on the battlefield in the log";
        if (g.unitAt(want) == null || p.isLeader()) if (quiet(override("RECALL", ra)) || tryApply(override("RESTORE", ra))) fixed(opening, why, p + " at " + want);
        continue;
      }
      if (!want.equals(p.hex)) {
        Piece blocker = g.unitAt(want);
        if (!p.isLeader() && blocker != null && blocker != p) { if (pass < 2) waiting.add(e); else note("cannot place " + p + " at " + want + ": " + blocker + " there"); continue; }
        String was = p.toString();
        String why = unordered.contains(p.id) ? "only ordered units move, and the card's orders were all given"
          : late == null && opening == null && (p.conscript || p.retreat2) && syncSide != null && p.side != syncSide && Board.distance(p.hex, want) % 2 != 0 ? (p.conscript ? "a French Conscript retreats 2 hexes for each flag" : "under the scenario's rules this unit retreats 2 hexes for each flag")
          : late == null && opening == null && perFlag(p) > 1 && syncSide != null && p.side != syncSide && Board.distance(p.hex, want) % perFlag(p) != 0 ? "a " + typeName(p) + " unit retreats " + perFlag(p) + " hexes for each flag"
          : late == null && opening == null && (p.isLeader() ? g.unitAt(p.hex) != null && engineSaid(g.unitAt(p.hex), "log.retreatsOntoLeader") : engineSaid(p, "log.retreatsOntoLeader")) ? "a retreating unit that reaches a lone friendly Leader stops there, and the Leader joins it"
          : late == null && opening == null && p.isLeader() && engineSaid(p, "log.leaderRetreats", "log.leaderRetreatsJoins") ? "a Leader who must leave the hex retreats 1 to 3 hexes toward their own side of the battlefield"
          : late != null ? late
          : opening == null && underFight(p, p.hex, true) ? "the dice the players did not roll count as misses, so the flags the log gave the target with them do not count and it held its hex"
          : opening == null && asideTarget(p) ? "a battle the rules do not allow has no effect, so the target held its hex"
          : opening == null && asideAttacker(p) ? "a battle the rules do not allow has no effect, so its battle back and the retreat it gave do not count"
          : opening == null && underFight(p, p.hex, false) ? "the dice the players did not roll count as misses, so the target held its hex and there was no advance"
          : late == null && opening == null && !p.isLeader() && engineSaid(p, "log.retreatsTo", "log.retreatOnlyWay") && heldOrAdvanced(want) ? "a unit that takes a flag it cannot ignore must retreat; it may not hold its hex or advance"
          : opening == null && movedAfterDice(p, s) ? "every move is made before the first battle; a unit moved after the dice stays where the move left it"
          : opening == null && movedOffTurn(p, s) ? "a unit moves only in its own side's turn; an advance after a fight is made at once, before the turn ends"
          : "a unit ended elsewhere than the rules allow";
        if (want.equals(takenBack.remove(p.id))) { if (tryApply(override("PLACE", String.valueOf(p.id), want.toString()))) note("players' own fix: a Leader's move taken back, nothing revealed (" + was + " to " + want + ")"); continue; }
        if (tryApply(override("PLACE", String.valueOf(p.id), want.toString()))) fixed(opening, why, was + " to " + want);
      }
      if (!p.isLeader() && a[2] > 0 && a[2] != p.blocks) {
        String was = p + " " + p.blocks;
        String why = p.inSquare() && perFlag(p) > 1 && a[2] > p.blocks && g.option(Game.SQ_HEXES)
          ? "a unit in square loses a block for each hex it would retreat" + (p.conscript ? ", and a French Conscript retreats 2 hexes for each flag" : p.retreat2 ? "" : ", and a " + typeName(p) + " unit retreats " + perFlag(p) + " hexes for each flag")
          : late == null && opening == null && a[2] < p.blocks && p.inSquare() && engineSaid(p, "log.ignoresFlags") ? "a unit in square ignores every flag it may (one for a Leader with it); only the other flags cost it a block"
          : opening == null && a[2] > p.blocks && shortRetreat(p) ? "a retreating unit moves each hex toward its own side of the battlefield, and each hex it cannot retreat costs a block"
          : late == null && opening == null && a[2] < p.blocks && underFight(p, p.hex, true) ? "the dice the players did not roll count as misses, so the hits the log scored with them do not count"
          : late == null && opening == null && a[2] < p.blocks && asideTarget(p) ? "a hit from a battle the rules do not allow does not count"
          : late != null ? late : "a unit's strength differs from the hits the rules gave";
        if (tryApply(override("BLOCKS", String.valueOf(p.id), String.valueOf(a[2])))) fixed(opening, why, was + " -> " + a[2]);
      }
    }
    todo = waiting;
    }
  }
  boolean onTrack(V4Turns.Unit u, int s) { return false; }
  /** The banners as the log's tracks show them (a difference follows from the units': noted, not counted again). */
  void syncBanners(int s) {
    for (Side sd : Side.values()) {
      int want = log.bannersAt(v4side(sd), s); if (want < 0) continue;
      int d = want - g.banners(sd);
      // (temporary objectives: players move the track when they see it, the rules at the turn's start: synced, not noted)
      boolean temp = false; for (Scenario.Objective o : g.scenario.objectives) temp |= !o.permanent;
      // (the bridge: the rules' count stands; a temporary objective's banner the players have not moved yet is no slip)
      if (temp && ueSide != null) continue;
      if (d != 0 && quiet(override("BANNER", sd.name(), String.valueOf(d))) && !temp) note("banners " + sd + " " + (d > 0 ? "+" : "") + d + " to the log's " + want);
    }
  }
  void fixed(String opening, String reason, String detail) {
    if (opening != null) { note(opening + ": " + reason + " (" + detail + ")"); return; }
    if (overrideAgreed() || lateAgreed) { note("players' own fix, agreed in chat: " + reason + " (" + detail + ")"); return; }
    correction(reason, detail);
  }
  /** The hands as the log has them, by overrides: first every card a hand holds that the log's does not is discarded,
   *  then every card it lacks is drawn (steered) or taken back from the discards. */
  void syncHands(int s) {
    handReason.clear();
    try { syncHands0(s); } finally { handReason.clear(); }
  }
  void syncHands0(int s) {
    EnumMap<Side, List<Card>> needC = new EnumMap<>(Side.class); EnumMap<Side, List<Tactician>> needT = new EnumMap<>(Side.class);
    EnumMap<Side, String> cmdReason = new EnumMap<>(Side.class);
    // First Strike played this turn by the side not on turn, its hand left a card short: its replacement was not drawn
    // (and the next card went to the other player at the turn's end)
    String fs = null;
    if (cur != null) for (V4Turns.Ev e : cur.evs) if (e.kind == V4Turns.Kind.PLAY && cmdPlay(e) == Card.FIRST_STRIKE && sideOf(e.side) != cur.side) {
      Side d = sideOf(e.side); int n = 0; for (String w : log.handAt(v4side(d), s)) if (w.startsWith("C:")) n++;
      if (legalHand(d) > 0 && n < legalHand(d)) fs = "a player who plays First Strike draws a replacement Command card at the end of that turn, before the opponent draws";
    }
    if (fs != null) for (Side sd : Side.values()) { handReason.put(sd, fs); cmdReason.put(sd, fs); }
    for (Side sd : Side.values()) {
      List<String> want = log.handAt(v4side(sd), s);
      List<Card> have = new ArrayList<>(g.hand(sd)), nc = new ArrayList<>();
      List<Tactician> haveT = new ArrayList<>(g.tacticianHand(sd)), nt = new ArrayList<>();
      for (String w : want) {
        if (w.startsWith("C:")) { Card c = card(w.substring(2)); if (c != null && !have.remove(c)) nc.add(c); }
        else { Tactician t = tactician(w.substring(2)); if (t != null && !haveT.remove(t)) nt.add(t); }
      }
      // a hand the log keeps a card short, back at the scenario's size (the players' own fix of an earlier extra draw): the
      // card goes back on the deck, not noted; a hand the log has longer than that size: a draw too many
      int legal = legalHand(sd), logN = 0; for (String w : want) if (w.startsWith("C:")) logN++;
      boolean back = legal > 0 && logN == legal && g.hand(sd).size() > logN;
      if (legal > 0 && logN == legal && g.hand(sd).size() < logN && fs == null) quietHand.add(sd);   // drawn back up to its size: the players' own fix
      for (Card c : have) {
        if (back && tryApply(override("RETURNC", sd.name(), c.name()))) continue;
        boolean fromTrack = fs == null && cur != null && trackTurn.get(sd) != null && trackTurn.get(sd).contains(c) && !Arrays.asList(g.squareTrack(sd)).contains(c);
        if (fromTrack) handReason.put(sd, "when a unit in square leaves the battlefield, its Command card on the square track goes back to its player's hand");
        if (tryApply(override("DISCARDC", sd.name(), c.name()))) handNote(sd, "discarded " + c);
        if (fromTrack) handReason.remove(sd);
      }
      if (legal > 0 && logN > legal && !nc.isEmpty() && fs == null) cmdReason.put(sd, cur != null && cur.card != null && cur.card.isScout() && cur.side == sd
        ? "after a Scout card the player keeps one of the two cards drawn, in place of the usual draw" : "a player draws one Command card at the end of their turn");
      handReason.remove(sd);
      if (!haveT.isEmpty() && fs == null && skippedTacDraw(sd)) handReason.put(sd, cur.card == Card.ELAN
        ? "after Élan each player draws a Tactician card at the end of the turn"
        : "a player who plays " + cur.card + " draws a Tactician card at the end of their turn");
      // (the bridge: a Tactician card the UE player's own game drew stays, its v4 draw may come after the v4 player's next
      // card: the Epic bridge test, 27 Dec 2026, a Card Draw option's card drawn in v4 just after, discarded in UE)
      if (live && ueSide != null && sd == ueSide) haveT.clear();
      for (Tactician t : haveT) if (tryApply(override("DISCARDT", sd.name(), t.name()))) handNote(sd, "discarded " + t);
      handReason.remove(sd);
      if (fs != null) handReason.put(sd, fs);
      needC.put(sd, nc); needT.put(sd, nt);
    }
    for (Side sd : Side.values()) {
      if (cmdReason.get(sd) != null) handReason.put(sd, cmdReason.get(sd));
      for (Card c : needC.get(sd)) handFix(sd, c);
      handReason.remove(sd); quietHand.remove(sd);
      for (Tactician t : needT.get(sd)) {
        if (g.tacticianHand(sd).contains(t)) continue;
        if (g.tacticianDiscard().contains(t)) { note("hand " + sd + ": cannot take back " + t + " from the discards"); continue; }
        wantTacs.clear(); wantTacs.add(t);
        if (tryApply(override("DRAW", sd.name(), "TAC")) && g.tacticianHand(sd).contains(t)) handNote(sd, "took " + t);
        wantTacs.clear();
      }
    }
  }
  /** The turn's Command card gives side sd a Tactician card at its end, and the log draws none into sd's hand in the turn. */
  boolean skippedTacDraw(Side sd) {
    if (cur == null || cur.card == null || !cur.card.drawsTactician() || (cur.card != Card.ELAN && sd != cur.side)) return false;
    for (V4Turns.CardMove c : log.cards) if (c.step >= cur.from && c.step <= cur.to && !c.cardType.equals("Command") && (c.fromDrawDeck() || reshuffleDraw(c)) && v4side(sd).equals(V4Turns.handSide(c.toMap))) return false;
    return true;
  }
  /** The Rules note's reason for the next hand fixes, when the log's hand breaks a rule the reader can name. */
  final EnumMap<Side, String> handReason = new EnumMap<>(Side.class);
  /** Sides whose hand fixes are the players' own (a short hand drawn back up to the scenario's size): made, not noted. */
  final EnumSet<Side> quietHand = EnumSet.noneOf(Side.class);
  /** Did side sd play First Strike in turn t? */
  boolean fsBy(Turn t, Side sd) { for (V4Turns.Ev e : t.evs) if (e.kind == V4Turns.Kind.PLAY && cmdPlay(e) == Card.FIRST_STRIKE && sideOf(e.side) == sd) return true; return false; }
  void handNote(Side sd, String what) {
    if (quietHand.contains(sd)) { note("players' own fix: hand " + sd + ": " + what); return; }
    if (cur == null) { note("opening hand: " + what); return; }
    if (handReason.get(sd) != null) { correction(handReason.get(sd), "hand " + sd + ": " + what); return; }
    res.reasons.merge("hand differs from the log", 1, Integer::sum); corrections++; note("hand " + sd + ": " + what);
  }
  /** The side's Command cards in hand by the scenario (its cards on the square track not counted); 0 if not known. */
  int legalHand(Side sd) {
    Integer n = g.scenario.cards.get(sd); if (n == null || g.scenario.cols > 13) return 0;
    int out = 0; for (Card c : g.squareTrack(sd)) if (c != null) out++;
    return n - out;
  }
  /** One more copy of c in the side's hand (syncHands counts copies: a hand may hold two of a card). */
  void handFix(Side sd, Card c) {
    int had = Collections.frequency(g.hand(sd), c);
    if (g.discardPile().contains(c)) { if (tryApply(override("CARD", sd.name(), c.name()))) handNote(sd, "took " + c); return; }
    Deque<Card> keep = new ArrayDeque<>(wantCards); wantCards.clear(); wantCards.add(c);
    if (tryApply(override("DRAW", sd.name())) && Collections.frequency(g.hand(sd), c) > had) handNote(sd, "took " + c);
    wantCards.clear(); wantCards.addAll(keep);
  }

  // ------------------------------------------------------------------ a run over files

  public static Result run(File f) { return run(f, false); }
  /** As above; live: a log that stops inside a turn is read only as far as it goes (the bridge's live reading). */
  public static Result run(File f, boolean live) { return run(f, live, null, 0); }
  /** Live, going on from a game already known up to the log's step knownStep (the bridge: the UE player's own turns as
   *  UE played them); the turns begun after it read on top of it. */
  public static Result run(File f, boolean live, List<String> known, int knownStep) { return run(f, live, known, knownStep, null, null); }
  /** The bridge: as above, the UE player holding ueSide, whose answers are queued (see ueQueue). */
  public static Result run(File f, boolean live, List<String> known, int knownStep, Side ueSide, List<String> queue) {
    V4Turns t;
    try { t = V4Turns.read(f); } catch (Exception e) { Result r = new Result(); r.file = f.getName(); r.problem = "cannot read: " + e; return r; }
    V4Replay x = new V4Replay(t); x.res.file = f.getName(); x.fileFor = f.getPath(); x.live = live; x.known = known; x.knownStep = knownStep; x.ueSide = ueSide; if (queue != null) x.ueQueue.addAll(queue);
    try { x.play(Scenario.builtIn()); }
    catch (RuntimeException e) { x.res.problem = "failed: " + e; StackTraceElement[] st = e.getStackTrace(); for (int i = 0; i < Math.min(6, st.length); i++) x.res.problem += "\n    at " + st[i]; }
    return x.res;
  }

  /** java ccnue.legacy.V4Replay [-v] file|dir ... : each log read, and the share of turns read clean. */
  public static void main(String[] a) {
    boolean verbose = false; List<File> files = new ArrayList<>();
    for (String s : a) { if (s.equals("-v")) { verbose = true; continue; } File f = new File(s); if (f.isDirectory()) { File[] l = f.listFiles(); Arrays.sort(l); for (File x : l) if (x.getName().endsWith(".vlog")) files.add(x); } else files.add(f); }
    int turns = 0, clean = 0; Map<String, Integer> reasons = new TreeMap<>();
    for (File f : files) {
      Result r = run(f);
      System.out.println(r.summary());
      if (verbose) { for (String l : r.turnLines) System.out.println("  " + l); for (String n : r.notes) System.out.println("    " + n); }
      turns += r.turns; clean += r.clean; for (Map.Entry<String, Integer> e : r.reasons.entrySet()) reasons.merge(e.getKey(), e.getValue(), Integer::sum);
    }
    System.out.println(String.format("ALL: %d logs, %d turns, %d clean (%.1f%%)", files.size(), turns, clean, turns == 0 ? 0.0 : 100.0 * clean / turns));
    for (Map.Entry<String, Integer> e : reasons.entrySet()) System.out.println("  " + e.getValue() + "  " + e.getKey());
  }
}

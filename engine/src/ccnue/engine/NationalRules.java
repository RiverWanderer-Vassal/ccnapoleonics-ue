// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * National rules switched on by a scenario's Battle Notes: Spanish Guerrilla Action, the Russian pre-battle
 * Mother Russia roll and Austrian Battalion Mass (Iron Will lives in the flag procedure, see Combat.RetreatProc).
 */
final class NationalRules {
  private NationalRules() {}

  // ------------------------------------------------------------------ Spanish Guerrilla Action

  /** New games (Mark, 9 Nov 2026): the French player rolls the die against a Guerrilla counter himself, a step of its own. */
  static final String GU_ROLL = "GU_ROLL";
  /** After the opponent plays a Command card (not First Strike): may the guerrilla side spend a counter? */
  static boolean guerrillaPossible(Game g, Card c) {
    Side sp = g.active.other();
    return c != Card.FIRST_STRIKE && g.guerrilla(sp) > 0;
  }

  /** "Spend a Guerrilla counter to stop all orders from this card?" — the French roll 1 die; a sabre foils it. */
  static final class GuerrillaProc implements Game.Proc {
    int stage;
    @Override public Decision run(Game g) {
      if (stage == 0) {
        Side sp = g.active.other();
        Decision d = g.dec(Kind.RESPOND, sp, "prompt.guerrilla", sp, g.played, g.guerrilla(sp));
        d.options.add("GUERRILLA"); d.options.add("PASS");
        return d;
      }
      if (stage == 4) {   // the French player rolls against it himself (a breakpoint both players can follow)
        Decision d = g.dec(Kind.RESPOND, g.active, "prompt.guerrillaRoll", g.active.other(), g.played);
        d.options.add("GUERRILLA_ROLL"); return d;
      }
      if (stage == 1) { stage = 3; Orders.begin(g); }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.RESPOND) return false;
      Side sp = g.active.other();
      if (stage == 4) { if (!"GUERRILLA_ROLL".equals(a.arg(0))) return false; return resolve(g, sp); }
      if (stage != 0) return false;
      if ("PASS".equals(a.arg(0))) { stage = 1; return true; }
      if (!"GUERRILLA".equals(a.arg(0))) return false;
      g.guerrilla.put(sp, g.guerrilla(sp) - 1);
      if (g.option(GU_ROLL)) { g.log("log.guerrillaPlayed", sp, g.played); stage = 4; return true; }
      return resolve(g, sp);
    }
    boolean resolve(Game g, Side sp) {
      Face f = g.rollDie();
      Combat.Roll r = new Combat.Roll(g.active, Msg.of("roll.guerrilla"), Collections.singletonList(f), -1); g.rolls.add(r);
      if (f == Face.SABRE) {
        g.guerrillaPool.merge(sp, 1, Integer::sum);
        r.result = Msg.of("res.guerrillaFails");
        g.log("log.guerrillaFails", sp, g.played, Msg.dice(Collections.singletonList(f)));
        stage = 1; return true;
      }
      r.result = Msg.of("res.guerrillaStops", g.played);
      g.log("log.guerrillaStops", sp, g.played, Msg.dice(Collections.singletonList(f)));
      g.markStopped(g.played);
      stage = 3; g.procs.pop();
      g.endTurn();   // the card is discarded and a new one drawn; the turn is over
      return true;
    }
  }

  /** A Scout card played by the guerrilla side: draw one card instead of two and take a Guerrilla counter? */
  static final class ScoutGuerrillaProc implements Game.Proc {
    boolean done;
    @Override public Decision run(Game g) {
      if (done) return null;
      Decision d = g.dec(Kind.RESPOND, g.active, "prompt.scoutGuerrilla", g.active);
      d.options.add("GUERRILLA"); d.options.add("DRAW");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND) return false;
      done = true; g.procs.pop();
      if ("GUERRILLA".equals(a.arg(0))) {
        g.guerrillaPool.merge(g.active, -1, Integer::sum); g.guerrilla.merge(g.active, 1, Integer::sum);
        if (Solo.cdg(g)) g.solo.refill(g, false);   // CDG: the slot refilled face down
        else g.hands.get(g.active).add(g.drawCard(g.active));
        g.log("log.guerrillaGained", g.active, g.guerrilla(g.active));
        g.nextTurn();
      } else if ("DRAW".equals(a.arg(0))) g.scoutChoice();
      else { done = false; return false; }
      return true;
    }
  }

  // ------------------------------------------------------------------ EPIC and Grand Battles: Guerrilla Action
  // (The Grand Battles rule book 2025, "Spanish Guerrilla Action Clarifications", for all EPIC and Grand Battle games with
  // the GMT deck.) A counter held in a section may only try to stop a Command card played in that same section; a
  // multi-section card cannot be stopped, nor an initiative roll; only one counter a turn. A Scout card played in a
  // section with at least four Spanish units may gain a counter there instead of the CIC's second card, if its Corps
  // Command Stars were not used (to March Move or to draw a Tactician card).

  static boolean epic(Game g) { return Epic.on(g); }
  /** The seat of side s commanding the part of the battlefield where the active side's card i is played: with sections
   *  held by commanders, the one facing it; otherwise the CIC. */
  static String facingSeat(Game g, Side s, int i) {
    if (TwoBoards.four(g) && g.epicBoard != null && i < g.epicBoard.length) return TwoBoards.seatOf(1 - g.epicBoard[i]);   // the opposite board
    Flank f = cardSection(g, i);
    if (f == null) return g.guSec() ? "NONE" : "CIC";
    Flank mirror = f == Flank.CENTER ? Flank.CENTER : f == Flank.LEFT ? Flank.RIGHT : Flank.LEFT;   // the same ground, from the other side
    if (g.guSec()) return mirror.name();   // the counters placed in that section
    if (GrandBattle.on(g)) return GrandBattle.seat(mirror);
    if (g.privateNat()) return Epic.sectionSeat(g, mirror);
    return "CIC";
  }
  /** The section card i is played in (as the active side sees it), or null. */
  static Flank cardSection(Game g, int i) {
    Card c = g.epicCards[i];
    if (GrandBattle.on(g)) return GrandBattle.flank(g.epicSeat[i]);
    if (Epic.sectionOf(c) != null) return Epic.sectionOf(c);
    if (c.takeCommandFlank() != null) return c.takeCommandFlank();
    if (g.players() >= 6 && g.epicSeat != null && i < g.epicSeat.length) { Flank f = Epic.sectionOfSeat(g, g.epicSeat[i]); if (f != null) return f; }
    return g.epicSec != null && i < g.epicSec.length ? g.epicSec[i] : null;
  }
  /** Counters side s can spend from a seat ("CIC": the side's own, when they are not divided). */
  static int counters(Game g, Side s, String seat) { return g.guSec() ? g.natCount("GS", s, seat) : g.privateNat() ? g.natCount("GU", s, seat) : g.guerrilla(s); }
  /** Before the active side's card i is ordered: may the Spanish side try to stop it? Pushes the question and returns true. */
  static boolean epicStop(Game g, int i) { return epicStop(g, i, i); }
  /** As epicStop(g, i), the card to order once it is answered being {@code then} (GU_FIRST: the turn's first card, both
   *  cards asked about before it). */
  static boolean epicStop(Game g, int i, int then) {
    Side sp = g.active.other();
    if (!g.scenario.guerrilla.containsKey(sp) || g.guUsed || g.guAskedFor >= i) return false;
    Card c = g.epicCards[i];
    if (c == Card.FIRST_STRIKE || Epic.multi(c)) return false;   // a multi-section card cannot be stopped
    g.guAskedFor = i;
    String seat = facingSeat(g, sp, i);
    if (counters(g, sp, seat) <= 0) return false;
    g.epicIdx = i;
    g.push(new EpicGuerrillaProc(i, seat, then));
    return true;
  }
  static final class EpicGuerrillaProc implements Game.Proc {
    final int idx; final String seat; int stage;
    /** The card ordered next (idx, unless asked ahead under GU_FIRST: then the first card, or the second still to ask). */
    final int then;
    EpicGuerrillaProc(int idx, String seat) { this(idx, seat, idx); }
    EpicGuerrillaProc(int idx, String seat, int then) { this.idx = idx; this.seat = seat; this.then = then; }
    /** Answered: go on to the next card to ask about (GU_FIRST, card 0 passed), else order the card {@code then}. */
    void next(Game g) {
      if (idx == 0 && then == 0 && g.option(Epic.GU_FIRST) && g.epicCards.length > 1 && epicStop(g, 1, 0)) return;
      Epic.startCardGo(g, then);
    }
    @Override public Decision run(Game g) {
      Side sp = g.active.other();
      if (stage == 0) {
        Decision d = g.dec(Kind.RESPOND, sp, "prompt.guerrilla", sp, g.epicCards[idx], counters(g, sp, seat));
        d.options.add("GUERRILLA"); d.options.add("PASS");
        return d;
      }
      if (stage == 4) {   // the French player rolls against it himself
        Decision d = g.dec(Kind.RESPOND, g.active, "prompt.guerrillaRoll", sp, g.epicCards[idx]);
        d.options.add("GUERRILLA_ROLL"); return d;
      }
      if (stage == 1) { stage = 3; next(g); }
      if (stage == 2 && then != idx) { stage = 3; Epic.startCardGo(g, then); }   // asked ahead: stopped now, it orders nothing when its turn comes
      if (stage == 2) { stage = 3; g.epicIdx = idx; g.effective = g.epicCards[idx]; g.noOrdersPossible(); }
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (a.type != Action.Type.RESPOND) return false;
      Side sp = g.active.other();
      if (stage == 4) { if (!"GUERRILLA_ROLL".equals(a.arg(0))) return false; return resolve(g, sp); }
      if (stage != 0) return false;
      if ("PASS".equals(a.arg(0))) { stage = 1; return true; }
      if (!"GUERRILLA".equals(a.arg(0))) return false;
      g.guUsed = true;
      if (g.privateNat()) g.natSeat.merge("GU:" + sp + ":" + seat, -1, Integer::sum);
      if (g.guSec()) g.natSeat.merge("GS:" + sp + ":" + seat, -1, Integer::sum);
      g.guerrilla.put(sp, g.guerrilla(sp) - 1);
      if (g.option(GU_ROLL)) { g.log("log.guerrillaPlayed", sp, g.epicCards[idx]); stage = 4; return true; }
      return resolve(g, sp);
    }
    boolean resolve(Game g, Side sp) {
      Face f = g.rollDie();
      Combat.Roll r = new Combat.Roll(g.active, Msg.of("roll.guerrilla"), Collections.singletonList(f), -1); g.rolls.add(r);
      if (f == Face.SABRE) {
        g.guerrillaPool.merge(sp, 1, Integer::sum);
        r.result = Msg.of("res.guerrillaFails");
        g.log("log.guerrillaFails", sp, g.epicCards[idx], Msg.dice(Collections.singletonList(f)));
        stage = 1; return true;
      }
      r.result = Msg.of("res.guerrillaStops", g.epicCards[idx]);
      g.log("log.guerrillaStopsEpic", sp, g.epicCards[idx], Msg.dice(Collections.singletonList(f)));
      g.markStopped(g.epicCards[idx]);
      stage = 2; return true;
    }
  }
  static int spanishIn(Game g, Side s, java.util.function.Predicate<Hex> where) {
    int n = 0; for (Piece p : g.pieces) if (!p.gone && p.side == s && !p.isLeader() && p.nation == Nation.SPANISH && p.hex != null && where.test(p.hex)) n++;
    return n;
  }
  /** A Guerrilla counter may be gained: the supply is not limited (Mark, 18 Nov 2026, REVIEW_1118); earlier games kept
   *  a pool that a successful counter never went back to. */
  static boolean guerrillaSupply(Game g, Side s) { return g.option(Game.REVIEW_1118) || g.guerrillaPool.getOrDefault(s, 0) > 0; }
  /** End of turn: the Scout card that may gain a Guerrilla counter (index), or -1. */
  static int scoutGain(Game g) {
    Side s = g.active;
    if (!epic(g) || !g.scenario.guerrilla.containsKey(s) || !guerrillaSupply(g, s) || g.epicCards == null) return -1;
    for (int i = 0; i < g.epicCards.length; i++) {
      Card c = g.epicCards[i]; if (c == null || !c.isScout() || g.stopped(c)) continue;
      final int k = i; boolean marched = false;
      for (Piece p : g.pieces) if (p.side == s && p.march && p.orderIdx == k) marched = true;
      if (marched) continue;   // its stars were used
      Flank f = cardSection(g, i);
      java.util.function.Predicate<Hex> in;
      if (TwoBoards.on(g) && g.epicBoard != null && i < g.epicBoard.length) { final int b = g.epicBoard[i]; final Flank ff = f; in = h -> TwoBoards.flanks(g.board, h, s, b).contains(ff); }
      else { final Flank ff = f; in = h -> ff == null || g.board.flanks(h, s).contains(ff); }
      if (spanishIn(g, s, in) >= 4) return i;
    }
    return -1;
  }
  static String gainSeat(Game g, int i) {
    if (!g.privateNat()) return "CIC";
    if (TwoBoards.four(g)) return TwoBoards.seatOf(g.epicBoard[i]);
    return g.epicSeat != null && i < g.epicSeat.length && g.epicSeat[i] != null ? g.epicSeat[i] : "CIC";
  }
  /** Take a Guerrilla counter for this Scout card (the CIC then draws only one card and the stars draw nothing), or not. */
  static final class EpicScoutGuerrillaProc implements Game.Proc {
    final int idx; boolean done;
    EpicScoutGuerrillaProc(int idx) { this.idx = idx; }
    @Override public Decision run(Game g) {
      if (done) return null;
      Decision d = g.dec(Kind.RESPOND, g.active, "prompt.scoutGuerrilla", g.active);
      d.options.add("GUERRILLA"); d.options.add("DRAW");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND || !("GUERRILLA".equals(a.arg(0)) || "DRAW".equals(a.arg(0)))) return false;
      done = true;
      if ("GUERRILLA".equals(a.arg(0))) {
        String seat = gainSeat(g, idx);
        g.guerrillaPool.merge(g.active, -1, Integer::sum); g.guerrilla.merge(g.active, 1, Integer::sum);
        if (g.privateNat()) g.natSeat.merge("GU:" + g.active + ":" + seat, 1, Integer::sum);
        if (g.guSec() && cardSection(g, idx) != null) g.natSeat.merge("GS:" + g.active + ":" + cardSection(g, idx).name(), 1, Integer::sum);   // placed where the Scout was played
        String holder = g.epicSeat != null && idx < g.epicSeat.length && g.epicSeat[idx] != null ? g.epicSeat[idx] : "CIC";
        g.starsUnused.remove(holder);   // the stars draw no Tactician card
        g.scoutOne = true;
        g.log("log.guerrillaGained", g.active, g.guerrilla(g.active));
      }
      g.endTurn();
      return true;
    }
  }

  // ------------------------------------------------------------------ Russian pre-battle Mother Russia roll

  /** Russian Suvorov variant: a full-strength Line (Infantry result) or Light (Flag result, Light choice) Infantry unit takes a
   *  Paper Strength marker instead of a 5th block, once. */
  static boolean suvorovMarker(Game g, Piece p, String what) {
    if (!g.option("SUVOROV") || p.paperMarker || p.nation != Nation.RUSSIAN || p.type == null || p.blocks < p.full()) return false;
    return (what.equals("INFANTRY") && p.type.code.equals("LN")) || (what.equals("LIGHT") && p.type.code.equals("LT"));
  }
  /** Rolls dice equal to the Russian Command cards and applies each allowed result; then the battle begins. */
  static final class MotherRussiaProc implements Game.Proc {
    final Side side; final List<Face> faces; int i = -1; String choice; boolean waiting, ended;
    /** MR_ANY_ORDER: the dice used so far, and the one chosen next (-1: none yet). */
    final Set<Integer> used = new HashSet<>(); int pick = -1;
    /** EPIC 6 and 8 players: the commander rolling, for his own section only; only the last roll begins the battle. */
    final String seat; boolean last = true;
    MotherRussiaProc(Side side, List<Face> faces) { this(side, faces, null); }
    MotherRussiaProc(Side side, List<Face> faces, String seat) { this.side = side; this.faces = faces; this.seat = seat; }
    /** In the rolling commander's section (always, without one). */
    /** GG04 (mrtwice:): this roll's bank, true for the scenario's area, false for the rest; null: everywhere. */
    Boolean zone;
    boolean mine(Game g, Hex h) { if (zone != null && h != null && g.scenario.areas.get(g.scenario.mrZone).contains(h) != zone) return false; if (seat == null || h == null) return true; if (TwoBoards.four(g)) return TwoBoards.onBoard(g.board, h, side, TwoBoards.boardOf(seat)); Board.Flank f = Epic.sectionOfSeat(g, seat); return f == null || g.board.flanks(h, side).contains(f); }
    Set<String> allowed(Game g) { return g.scenario.motherRussia.get(side); }

    List<Piece> grow(Game g, String what) {
      List<Piece> l = new ArrayList<>();
      for (Piece p : g.pieces) {
        if (p.gone || p.side != side || p.isLeader() || !mine(g, p.hex)) continue;
        if (p.blocks >= p.full()) { if (suvorovMarker(g, p, what)) l.add(p); continue; }   // Suvorov: full strength, a marker instead
        if (what.equals("INFANTRY") && p.type.code.equals("LN") && p.type.paper) l.add(p);
        if (what.equals("LIGHT") && p.type.code.equals("LT") && p.type.paper) l.add(p);
        if (suvorovMarker(g, p, what)) l.add(p);
        if (what.equals("ARTILLERY") && p.arm() == Arm.ARTILLERY) l.add(p);
      }
      return l;
    }
    List<Hex> cossackHexes(Game g) {
      Set<Hex> l = new LinkedHashSet<>();
      for (Piece p : g.pieces) if (!p.gone && p.side == side && !p.isLeader() && (p.nation == Nation.RUSSIAN || !g.option(Game.REVIEW_1118)))   // next to a Russian unit (Russian rules p. 7; REVIEW_1118)
        for (Hex n : g.board.neighbours(p.hex)) if (!g.occupied(n) && !g.impassable(n, p) && mine(g, n)) l.add(n);
      return new ArrayList<>(l);
    }
    List<Hex> worksHexes(Game g) {
      List<Hex> l = new ArrayList<>();
      for (Piece p : g.pieces) if (!p.gone && p.side == side && !p.isLeader() && p.arm() != Arm.CAVALRY && !g.board.hasFieldWorks(p.hex) && mine(g, p.hex)) {
        Terrain t = g.board.terrain(p.hex);
        if (t == Terrain.CLEAR || t == Terrain.HILL || t == Terrain.FOREST || t == Terrain.TOWN) l.add(p.hex);
      }
      return l;
    }
    /** A die that could do something now: a flag with any choice possible, another face its own. */
    boolean usable(Game g, Face f) {
      if (f != Face.FLAG) return possible(g, f.name());
      for (String o : new String[] { "LIGHT", "INFANTRY", "CAVALRY", "ARTILLERY", "SABRE" }) if ((o.equals("LIGHT") || allowed(g).contains(o)) && possible(g, o)) return true;
      return false;
    }
    boolean possible(Game g, String what) {
      switch (what) {
        case "INFANTRY": case "LIGHT": case "ARTILLERY": return !grow(g, what).isEmpty();
        case "CAVALRY": return !cossackHexes(g).isEmpty();
        case "SABRE": return !worksHexes(g).isEmpty();
        default: return false;
      }
    }

    @Override public Decision run(Game g) {
      while (true) {
        if (choice == null) {
          if (ended) return null;
          Face f;
          if (g.option(Game.MR_ANY_ORDER)) {   // every die still to use stays a choice until the last usable one is used
            if (pick < 0) {
              List<Integer> usable = new ArrayList<>();
              for (int k = 0; k < faces.size(); k++) {
                if (used.contains(k)) continue;
                Face x = faces.get(k);
                if (!allowed(g).contains(x.name())) { used.add(k); g.log("log.motherRussiaIgnored", side, Msg.k("face." + x.name())); continue; }
                if (usable(g, x)) usable.add(k);
              }
              if (usable.isEmpty()) {
                for (int k = 0; k < faces.size(); k++) if (used.add(k)) g.log("log.motherRussiaNone", side, Msg.k("face." + faces.get(k).name()));
                ended = true; g.log("log.motherRussiaDone", side); if (last) g.beginBattle(); return null;
              }
              Set<Face> kinds = new LinkedHashSet<>(); for (int k : usable) kinds.add(faces.get(k));
              if (kinds.size() > 1) {
                Decision d = g.dec(Kind.RESPOND, side, "prompt.motherRussiaNext", side);
                for (Face x : kinds) d.options.add("MRD_" + x.name());
                choice = "NEXT"; return d;
              }
              pick = usable.get(0);
            }
            used.add(pick); f = faces.get(pick); pick = -1;
          } else {
            if (++i >= faces.size()) { ended = true; g.log("log.motherRussiaDone", side); if (last) g.beginBattle(); return null; }
            f = faces.get(i);
            if (!allowed(g).contains(f.name())) { g.log("log.motherRussiaIgnored", side, Msg.k("face." + f.name())); continue; }
          }
          String r = f.name();
          if (f == Face.SABRE && zone != null && g.scenario.mrSabreCossack) {   // GG04: a sabre is a Cossack too (SCEN_1123B)
            List<String> opts = new ArrayList<>(); for (String o : new String[] { "SABRE", "CAVALRY" }) if (possible(g, o)) opts.add(o);
            if (opts.size() == 2) { Decision d = g.dec(Kind.RESPOND, side, "prompt.motherRussiaSabre", side); for (String o : opts) d.options.add("MR_" + o); choice = "FLAG"; return d; }
            if (opts.size() == 1) r = opts.get(0);
          }
          if (f == Face.FLAG) {
            List<String> opts = new ArrayList<>();
            for (String o : new String[] { "LIGHT", "INFANTRY", "CAVALRY", "ARTILLERY", "SABRE" })
              if ((o.equals("LIGHT") || allowed(g).contains(o)) && possible(g, o)) opts.add(o);
            if (opts.isEmpty()) { g.log("log.motherRussiaNone", side, Msg.k("face.FLAG")); continue; }
            Decision d = g.dec(Kind.RESPOND, side, "prompt.motherRussiaFlag", side);
            d.options.add("MR_" + "LIGHT"); d.options.clear(); for (String o : opts) d.options.add("MR_" + o);
            choice = "FLAG"; return d;
          }
          choice = r.equals("INFANTRY") ? "INFANTRY" : r;
        }
        if (choice.equals("FLAG") || choice.equals("NEXT")) return null;   // waiting for the flag choice, or the next die
        if (!possible(g, choice)) { g.log("log.motherRussiaNone", side, Msg.k("mr." + choice)); choice = null; continue; }
        switch (choice) {
          case "INFANTRY": case "LIGHT": case "ARTILLERY": {
            Decision d = g.dec(Kind.SELECT_PIECE, side, "prompt.motherRussia." + choice, side);
            for (Piece p : grow(g, choice)) d.pieces.add(p.id);
            return d;
          }
          case "CAVALRY": { Decision d = g.dec(Kind.SELECT_HEX, side, "prompt.motherRussia.CAVALRY", side); d.hexes.addAll(cossackHexes(g)); return d; }
          case "SABRE": { Decision d = g.dec(Kind.SELECT_HEX, side, "prompt.motherRussia.SABRE", side); d.hexes.addAll(worksHexes(g)); return d; }
          default: choice = null;
        }
      }
    }
    @Override public boolean accept(Game g, Action a) {
      if (choice == null) return false;
      if (choice.equals("NEXT")) {
        if (a.type != Action.Type.RESPOND || a.arg(0) == null || !a.arg(0).startsWith("MRD_")) return false;
        Face f; try { f = Face.valueOf(a.arg(0).substring(4)); } catch (IllegalArgumentException ex) { return false; }
        for (int k = 0; k < faces.size(); k++) if (!used.contains(k) && faces.get(k) == f && usable(g, f)) { pick = k; choice = null; return true; }
        return false;
      }
      if (choice.equals("FLAG")) {
        if (a.type != Action.Type.RESPOND || a.arg(0) == null || !a.arg(0).startsWith("MR_")) return false;
        choice = a.arg(0).substring(3); return true;
      }
      switch (choice) {
        case "INFANTRY": case "LIGHT": case "ARTILLERY": {
          if (a.type != Action.Type.SELECT_PIECE) return false;
          Piece p = g.piece(a.intArg(0));
          if (!grow(g, choice).contains(p)) return false;
          if (suvorovMarker(g, p, choice)) { p.paperMarker = true; g.log("log.motherRussiaMarker", Msg.p(p)); }
          else { p.blocks++; g.log("log.motherRussiaBlock", Msg.p(p), p.blocks); if (p.paperStrength()) g.log("log.paperStrength", Msg.p(p), p.blocks); }
          break;
        }
        case "CAVALRY": {
          if (a.type != Action.Type.SELECT_HEX) return false;
          Hex h = Board.parse(a.arg(0)); if (!cossackHexes(g).contains(h)) return false;
          int id = 0; for (Piece p : g.pieces) id = Math.max(id, p.id);
          Piece c = new Piece(id + 1, side, g.scenario.sideNation.get(side), Types.type(Nation.RUSSIAN, "COS"), null, h);
          g.pieces.add(c); g.log("log.motherRussiaCossack", Msg.p(c), h);
          break;
        }
        case "SABRE": {
          if (a.type != Action.Type.SELECT_HEX) return false;
          Hex h = Board.parse(a.arg(0)); if (!worksHexes(g).contains(h)) return false;
          // a two-sided field works facing the enemy's side of the battlefield
          for (String dir : side == Side.TOP ? new String[] { "SE", "SW" } : new String[] { "NE", "NW" }) { Hex n = Board.step(h, dir); if (n != null) g.board.addFieldWorks(h, n); }
          g.log("log.motherRussiaWorks", side, h);
          break;
        }
        default: return false;
      }
      choice = null; return true;
    }
  }

  // ------------------------------------------------------------------ Austrian Battalion Mass

  /** Austrian Line Infantry of a side with Battalion Mass squares with a counter instead of a Command card. */
  static boolean battalionMass(Game g, Piece inf) {
    return massSide(g, inf.side) && inf.type.code.equals("LN") && inf.nation == Nation.AUSTRIAN;
  }
  /** The side forms Battalion Mass: from the scenario's line; FIX_1111 (Mark, 11 Nov 2026; Austrian expansion rules,
   *  section 4: Austrian line infantry form Battalion Mass, with no Command card taken, the counters limited to the
   *  Command cards at the start of the battle): every side with Austrian Line Infantry. */
  static boolean massSide(Game g, Side s) { return g.scenario.battalionMass.contains(s) || (g.option(Game.FIX_1111) && g.scenario.austrianLine(s)); }
  static int massCounters(Game g, Side s) { int n = 0; for (Piece p : g.pieces) if (!p.gone && p.side == s && p.squareSlot >= 100 && p.squareSlot < 200) n++; return n; }   // 200+: a spare Square marker (Inspired Tacticians' Hasty Square)
}

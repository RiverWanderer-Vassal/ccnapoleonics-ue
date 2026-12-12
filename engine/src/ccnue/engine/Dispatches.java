// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Msg;
import ccue.engine.Side;
import ccnue.engine.Board.Flank;
import ccnue.engine.Decision.Kind;
import java.util.*;

/**
 * Dispatches (Mark Benson's unofficial pilot expansion for Epic and Grand Battles, a Community option for games with a
 * Commander in Chief and Corps Commanders: 6 or 8 players). Dispatches structure the Commander in Chief's communication
 * with his Corps Commanders; other than the Battlefield Council they have no game effect, and how a Dispatch is carried
 * out is the Corps Commander's decision alone. Source: the "Grand Battle Dispatches" design (rules cards 1/2 and 2/2).
 * <ul>
 * <li><b>Setup:</b> each Commander in Chief places his marker in a section (the centre unless he chooses another before
 *     the first Command card; with six players, the section he commands).</li>
 * <li><b>Preparing:</b> during the opposing side's turn the Commander in Chief may prepare one Dispatch, face down, for
 *     each Corps Commander, from his army's deck of 26 (a Dispatch whose every copy is in play cannot be prepared), with a
 *     note naming 1-3 locations and the type of units to prioritise; a Special Orders Dispatch carries a written order of
 *     up to 15 words.</li>
 * <li><b>Aide-de-Camp phase</b>, at the start of his side's turn before the Command cards: (1) each Dispatch upright on a
 *     boundary is received by the Corps Commander beyond it; each sideways one moves to the next boundary, upright.
 *     (2) The prepared Dispatches are placed: for his own section received at once; for the next section upright on the
 *     boundary towards it; for the section beyond, sideways. Dispatches are received only in this phase; a newer one
 *     replaces an older one on arrival. Once placed a Dispatch may not be taken back.</li>
 * <li><b>Return:</b> a Dispatch returns to the Commander in Chief after the turn in which it is used (received).</li>
 * <li><b>Battlefield Council:</b> placed like a Dispatch, with the Commander in Chief's marker travelling with it; no further
 *     Dispatches may be issued while it is in play. When it arrives (at once for his own section), the Commander in Chief
 *     stops in that section and may activate it, or return it to the deck (he must, with fewer than 2 Command cards).
 *     Activated: a random Command card from his hand is set aside (on the Square Track, under the Square marker, at the
 *     table), and the Corps Commander confers with him until the Movement phase. At the end of his next turn he takes back
 *     both cards and may issue Dispatches again.</li>
 * </ul>
 * Actions: SETTING|side|DSP_PREP|seat|KIND|note, SETTING|side|DSP_CANCEL|seat, SETTING|side|DSP_CIC|FLANK, and the
 * Council's RESPOND COUNCIL_ACTIVATE / COUNCIL_RETURN. The contents (kind and note) are never written to the log.
 */
public final class Dispatches {
  private Dispatches() {}
  public static final String OPT = "DISPATCHES";

  /** The deck: 26 cards per army. */
  public enum Card {
    ENGAGE(2), GENERAL_ADVANCE(2), BREAKTHROUGH(1), SKIRMISH(1), PIN(2), PREPARE_TO_FIRE(1), HOLD(2), REFUSE(1), RETIRE(1),
    SUPPORT_LEFT(2), SUPPORT_RIGHT(2), PIVOT_LEFT(1), PIVOT_RIGHT(1), CONSOLIDATE(1), RESERVE(1), INITIATIVE(1), SPECIAL_ORDERS(3),
    BATTLEFIELD_COUNCIL(1);
    public final int copies;
    Card(int c) { copies = c; }
  }

  /** A Dispatch prepared, on its way, or received. */
  public static final class D {
    public final int id; public final Side side; public final Card card; public final String to; public final String note;
    /** -1 prepared (not yet placed); else boundaries still to cross: 2 sideways, 1 upright, 0 received. */
    public int hops = -1;
    public int receivedTurn = -1;
    D(int id, Side side, Card card, String to, String note) { this.id = id; this.side = side; this.card = card; this.to = to; this.note = note; }
    D copy() { D d = new D(id, side, card, to, note); d.hops = hops; d.receivedTurn = receivedTurn; return d; }
    public boolean prepared() { return hops < 0; }
    public boolean received() { return hops == 0; }
  }

  /** The game's Dispatches state. */
  static final class State {
    final List<D> live = new ArrayList<>();
    final EnumMap<Side, Flank> cic = new EnumMap<>(Side.class);
    /** The Battlefield Council: the set-aside Command card per side (activated), and the turn it is taken back after. */
    final EnumMap<Side, ccnue.engine.Card> councilCard = new EnumMap<>(Side.class);
    final EnumMap<Side, Integer> councilUntil = new EnumMap<>(Side.class);
    /** The seat the Council confers with this turn (until Movement), per side. */
    final EnumMap<Side, String> councilWith = new EnumMap<>(Side.class);
    int next = 1;
    State copy() {
      State s = new State(); for (D d : live) s.live.add(d.copy());
      s.cic.putAll(cic); s.councilCard.putAll(councilCard); s.councilUntil.putAll(councilUntil); s.councilWith.putAll(councilWith); s.next = next;
      return s;
    }
  }

  public static boolean on(Game g) { return g.option(OPT) && g.players() >= 6 && Epic.on(g); }
  static State st(Game g) { if (g.dsp == null) g.dsp = new State(); return g.dsp; }

  // ---------------------------------------------------------------- geometry

  static final Flank[] ORDER = { Flank.LEFT, Flank.CENTER, Flank.RIGHT };
  static int index(Flank f) { for (int i = 0; i < 3; i++) if (ORDER[i] == f) return i; return 1; }
  /** The Commander in Chief's section. */
  public static Flank cicAt(Game g, Side s) {
    Flank f = st(g).cic.get(s);
    if (f != null) return f;
    return g.players() == 6 ? g.cicSection() : Flank.CENTER;
  }
  /** The Corps Commander seats a side's Commander in Chief writes to. */
  public static List<String> recipients(Game g) { return g.visitSeats(); }
  /** Sections between the Commander in Chief and this seat (0: his own). */
  public static int distance(Game g, Side s, String seat) {
    Flank c = cicAt(g, s); int best = 9;
    for (Flank f : ORDER) if (seat.equals(Epic.sectionSeat(g, f))) best = Math.min(best, Math.abs(index(f) - index(c)));
    return best == 9 ? 1 : best;
  }
  static Flank sectionOf(Game g, String seat) { for (Flank f : ORDER) if (seat.equals(Epic.sectionSeat(g, f))) return f; return null; }

  // ---------------------------------------------------------------- queries for the UI

  /** The side's Dispatches in play (prepared, on their way, received), oldest first. */
  public static List<D> live(Game g, Side s) { List<D> l = new ArrayList<>(); if (g.dsp != null) for (D d : g.dsp.live) if (d.side == s) l.add(d); return l; }
  /** Copies of a Dispatch still in the deck. */
  public static int available(Game g, Side s, Card c) { int n = c.copies; for (D d : live(g, s)) if (d.card == c) n--; return n; }
  /** The Battlefield Council is in play (placed or activated): no further Dispatches. */
  public static boolean councilInPlay(Game g, Side s) {
    if (g.dsp != null && g.dsp.councilCard.containsKey(s)) return true;
    for (D d : live(g, s)) if (d.card == Card.BATTLEFIELD_COUNCIL && !d.prepared()) return true;
    return false;
  }
  /** The seat the Commander in Chief is in council with this turn, or null. */
  public static String councilWith(Game g, Side s) { return g.dsp == null ? null : g.dsp.councilWith.get(s); }
  /** The Dispatch a seat holds now (received), or null. */
  public static D received(Game g, Side s, String seat) { for (D d : live(g, s)) if (d.received() && d.to.equals(seat)) return d; return null; }
  /** May the Commander in Chief prepare Dispatches now (the opposing side's turn, or before the battle)? */
  public static boolean mayPrepare(Game g, Side s) {
    if (!on(g) || g.phase() == Game.Phase.OVER || councilInPlay(g, s)) return false;
    return g.turn() == 0 || !g.battleBegun || g.active() != s;
  }

  /** A note as the wire may carry it: one line, no separators, at most 200 characters. */
  public static String clean(String note) {
    if (note == null) return "";
    String s = note.replace('|', '/').replace('\n', ' ').replace('\r', ' ').trim();
    while (s.startsWith("~")) s = s.substring(1);
    return s.length() > 200 ? s.substring(0, 200) : s;
  }
  static int words(String s) { s = s.trim(); return s.isEmpty() ? 0 : s.split("\\s+").length; }

  // ---------------------------------------------------------------- actions

  /** SETTING|side|DSP_*|...: true when handled. */
  static boolean setting(Game g, Action a) {
    String k = a.arg(1);
    if (k == null || !k.startsWith("DSP_")) return false;
    Side s = Side.valueOf(a.arg(0));
    g.need(on(g), "err.notLegalNow");
    State t = st(g);
    switch (k) {
      case "DSP_CIC": {
        g.need(!g.battleBegun && g.players() != 6, "err.notLegalNow");
        Flank f = Flank.valueOf(a.arg(2)); t.cic.put(s, f);
        g.log("log.dsp.cic", s, Msg.k("flank." + f));
        return true;
      }
      case "DSP_PREP": {
        String seat = a.arg(2); Card c = Card.valueOf(a.arg(3)); String note = clean(a.args.size() > 4 ? a.arg(4) : "");
        g.need(mayPrepare(g, s) && recipients(g).contains(seat), "err.notLegalNow");
        D old = null; for (D d : t.live) if (d.side == s && d.prepared() && d.to.equals(seat)) old = d;
        if (old != null) t.live.remove(old);   // one prepared Dispatch a Corps Commander: a new one replaces it
        g.need(available(g, s, c) > 0, "err.notLegalNow");
        g.need(c != Card.SPECIAL_ORDERS || words(note) <= 15, "err.notLegalNow");
        t.live.add(new D(t.next++, s, c, seat, note));
        if (old == null) g.log("log.dsp.prep", s, Msg.k("seat." + seat));
        return true;
      }
      case "DSP_CANCEL": {
        String seat = a.arg(2);
        g.need(t.live.removeIf(d -> d.side == s && d.prepared() && d.to.equals(seat)), "err.notLegalNow");
        g.log("log.dsp.cancel", s, Msg.k("seat." + seat));
        return true;
      }
      default: g.need(false, "err.notLegalNow"); return true;
    }
  }

  // ---------------------------------------------------------------- the Aide-de-Camp phase and the end of the turn

  /** At the start of a side's turn, before its Command cards. True when the Council asks the Commander in Chief first. */
  static boolean aideDeCamp(Game g) {
    if (!on(g) || g.dsp == null) return false;
    Side s = g.active(); State t = g.dsp;
    t.councilWith.remove(s);
    List<D> arrived = new ArrayList<>();
    // 1. moving: upright ones are received, sideways ones move on and turn upright
    for (D d : t.live) if (d.side == s && d.hops > 0) { d.hops--; if (d.hops == 0) arrived.add(d); }
    // 2. placing the prepared ones
    for (D d : new ArrayList<>(t.live)) {
      if (d.side != s || !d.prepared()) continue;
      d.hops = distance(g, s, d.to);
      if (d.hops == 0) arrived.add(d);
      else g.log(d.hops == 1 ? "log.dsp.upright" : "log.dsp.sideways", s, Msg.k("seat." + d.to));
    }
    D council = null;
    for (D d : arrived) {
      for (D o : new ArrayList<>(t.live)) if (o != d && o.side == s && o.received() && o.to.equals(d.to) && o.receivedTurn < g.turn()) t.live.remove(o);   // the newer replaces the older
      d.receivedTurn = g.turn();
      if (d.card == Card.BATTLEFIELD_COUNCIL) council = d;
      else g.log("log.dsp.received", s, Msg.k("seat." + d.to));
    }
    if (council != null) {
      Flank f = sectionOf(g, council.to); if (f != null) t.cic.put(s, f);   // the Commander in Chief stops in that section
      g.log("log.dsp.councilArrives", s, Msg.k("seat." + council.to));
      g.push(new CouncilProc(s, council.id));
      return true;
    }
    return false;
  }
  /** At the end of a side's turn: the Dispatches used this turn go back to the deck; a Council's cards come back. */
  static void endTurn(Game g) {
    if (!on(g) || g.dsp == null) return;
    Side s = g.active(); State t = g.dsp;
    t.live.removeIf(d -> d.side == s && d.received() && d.receivedTurn == g.turn());
    Integer until = t.councilUntil.get(s);
    if (until != null && g.turn() >= until) {
      ccnue.engine.Card c = t.councilCard.remove(s); t.councilUntil.remove(s);
      if (c != null) g.hands.get(s).add(c);
      g.log("log.dsp.councilReset", s);
    }
  }

  /** The Battlefield Council has arrived: activate it, or return it to the deck (a must with fewer than 2 Command cards). */
  static final class CouncilProc implements Game.Proc {
    final Side side; final int id; boolean done;
    CouncilProc(Side side, int id) { this.side = side; this.id = id; }
    D card(Game g) { for (D d : g.dsp.live) if (d.id == id) return d; return null; }
    @Override public Decision run(Game g) {
      if (done) return null;
      D d = card(g); if (d == null) return null;
      Decision x = g.dec(Kind.RESPOND, side, "prompt.dsp.council", Msg.k("seat." + d.to));
      if (g.hands.get(side).size() >= 2) x.options.add("COUNCIL_ACTIVATE");
      x.options.add("COUNCIL_RETURN");
      return x;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND) return false;
      D d = card(g); if (d == null) return false;
      String o = a.arg(0);
      if ("COUNCIL_ACTIVATE".equals(o) && g.hands.get(side).size() >= 2) {
        List<ccnue.engine.Card> h = g.hands.get(side);
        ccnue.engine.Card c = h.remove(g.rand(h.size()));
        g.dsp.councilCard.put(side, c); g.dsp.councilUntil.put(side, g.turn() + 2); g.dsp.councilWith.put(side, d.to);
        g.dsp.live.remove(d);
        g.log("log.dsp.councilActive", side, Msg.k("seat." + d.to));
      } else if ("COUNCIL_RETURN".equals(o)) {
        g.dsp.live.remove(d);
        g.log("log.dsp.councilReturned", side);
      } else return false;
      done = true;
      return true;
    }
  }
}

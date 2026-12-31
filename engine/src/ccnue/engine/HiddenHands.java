// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Fair;
import ccue.engine.Hands;
import ccue.engine.Side;
import java.util.*;
import java.util.function.IntFunction;

/**
 * Hidden hands (cc-ue-core docs/fair-play.md rule 13; design agreed by Mark 22 Nov 2026; wired into CCN 27 Dec 2026).
 * The fair play service is the dealer: it keeps the Command deck and sends each card it deals locked to the seat that
 * owns it. Every computer's game is the same public view: a card nobody has shown is held as a stand-in
 * ({@link Card#isHidden()}, H01..H64), bound here to the service's card number k and its fingerprint. Only the owner's
 * computer knows what it is ({@link #opener}); the rules decide everything on public information.
 *
 * <p>Each action carries what the service did for it (Action: {@code |~HD} deals, {@code |~HR} reveals, {@code |~HB}
 * cards given back), so every computer and every replay reaches the same state. A fresh action that needs one of
 * these is refused with a {@link Need} naming it: the module asks the service, adds it to the action and applies it
 * again (the game restores itself after a refused action, as always).
 * <ul>
 * <li>A draw needs a deal for that side ({@link NeedDeal}); the action records the deal and every computer checks the
 *     service's signature. What is signed names the place in the game ({@link #place}), the deals used so far and the
 *     cards given back, so a deal asked for early or anywhere else is refused, and one asked for and not used leaves a gap
 *     in the numbers that both players are told of (review of 27 Dec 2026).</li>
 * <li>A card that leaves its owner's private places (hand, square track, a Scout's draw) must be shown
 *     ({@link NeedReveal}): played or discarded by its owner (who reveals it), or taken at random by a rule (the service
 *     reveals it, logged on its audit page). Every computer checks the card against its fingerprint before the rules run.</li>
 * <li>A reshuffle needs the played cards given back to the service's deck ({@link NeedBack}).</li>
 * </ul>
 * <p>Two piles: the Command cards (tag H, the game's own service game) and, with the GMT deck, the Tactician cards
 * (tag T, a second service game named by the start option {@link #TAC_OPTION}: the service deals from one deck per
 * game). Tactician cards a side may hold are offered on public information ({@link Game#tacOptionsHand}): every kind
 * a hidden card could be; each player's own view shows only the cards they hold ({@link Game#decision()}).
 * Off in bot, solo, hot-seat, lesson and offline games, and (for now) in formats with more hands than the two sides'
 * ({@link #supported}). Older games never carry the option and replay as they were.
 */
public final class HiddenHands {
  /** The start option. */
  public static final String OPTION = "HIDDEN_HANDS";
  /** The start option naming the Tactician pile's service game ("HIDDEN_TAC:gameId"), with the GMT deck. */
  public static final String TAC_OPTION = "HIDDEN_TAC";
  /** The start option of a game whose cards are tied to the dice as well (Mark, 31 Dec 2026; core v0.213.0): each deal
   *  depends on the number of the last service roll the game has used, so a card asked for before a turn's dice is not the
   *  card the game draws. Games without it go on as they were. */
  public static final String ROLLS = "HANDS_ROLLS";
  /** The number of the last service roll used (0: none yet), or -1 in a game not tied to the dice. */
  int rolls = -1;
  /** Tests: deals made by a stand-in dealer carry no service signature. */
  static boolean verify = true;

  /** Opens card k of a pile for this computer (its own cards; every card once published): {card, salt}, or null. */
  public interface Opener { String[] open(char pile, int k); }

  final String module;
  final CmdPile cmd; final TacPile tac;   // (tac null without the GMT deck)
  final String gameId;

  /** Where the game is: the sum of the actions so far ({@link Hands#nextPlace}), but settings, which a player may record
   *  at any moment. Zeros until the opening deal is made. */
  String place = Hands.OPENING;
  /** An action recorded: the game is at its next place. */
  void moved(Action a) {
    if (a.type == Action.Type.SETTING) return;
    place = Hands.nextPlace(place, a.core() + "|" + (a.seed == null ? "" : a.seed));
    if (rolls >= 0) rolls = Math.max(rolls, a.serviceN());
  }
  /** Deals asked of the service and used by no action, found by the action being applied (both players are told). */
  int unusedNow;
  /** The deals the service has numbered so far that this game never used (both piles). */
  int unused() { int n = 0; for (Pile<?> p : new Pile<?>[] { cmd, tac }) if (p != null) n += p.lastDeal - p.used.size(); return n; }

  /** Not state: this computer's opener, its side (null: a spectator), and whether every card is published. */
  transient Opener opener; transient Side viewer; transient boolean omniscient;

  HiddenHands(String module, String gameId, String tacGame) {
    this.module = module; this.gameId = gameId;
    cmd = new CmdPile(gameId); tac = tacGame == null ? null : new TacPile(tacGame);
  }

  HiddenHands copy() {
    HiddenHands h = new HiddenHands(module, gameId, tac == null ? null : tac.gameId);
    cmd.copyTo(h.cmd); if (tac != null) tac.copyTo(h.tac); h.published = published; h.place = place; h.rolls = rolls;
    h.opener = opener; h.viewer = viewer; h.omniscient = omniscient;
    return h;
  }
  /** Takes the transient parts (this computer's key, side) from the game's previous state (a restore). */
  void keep(HiddenHands old) { if (old != null) { opener = old.opener; viewer = old.viewer; omniscient = old.omniscient; } }
  Pile<?> pile(char p) { return p == 'T' ? tac : cmd; }

  /** Whether hidden hands can be used in this game (start options set): two sides' hands (no Epic, Grand Battle or
   *  team seats), no scenario rule that reads, swaps or places a card of a hand or deck, no Leaders of Honor. */
  public static boolean supported(Game g) {
    return g.solo == null && !TwoBoards.small(g) && !TwoBoards.four(g) && !TwoBoards.gg(g) && !Inspired.on(g) && !Solo.cdg(g)
        && g.scenario.openingCard == null && g.scenario.openingCards.isEmpty() && g.scenario.redraw.isEmpty()
        && g.scenario.tacExchange.isEmpty() && g.scenario.tacMove == null;
  }
  /** Whether such a game also hides the Tactician cards (the GMT deck). */
  public static boolean tactician(Game g) { return g.gmtDeck(); }

  /** The Command deck a game started with these options deals from (card names, as the service registers it). */
  public static List<String> deckOf(Scenario sc, Set<String> startOptions) {
    Game p = probe(sc, startOptions);
    List<String> l = new ArrayList<>();
    for (Card c : Card.values()) for (int i = 0; i < c.countIn(p.deckName()); i++) if (!SpecialRules.dismountedOut(p, c)) l.add(c.name());
    return l;
  }
  /** The Tactician deck (empty without the GMT deck). */
  public static List<String> tacDeckOf(Scenario sc, Set<String> startOptions) {
    Game p = probe(sc, startOptions);
    List<String> l = new ArrayList<>();
    if (p.gmtDeck()) for (Tactician t : Tactician.cards()) for (int i = 0; i < t.count; i++) if (!SpecialRules.dismountedOut(p, t)) l.add(t.name());
    return l;
  }
  private static Game probe(Scenario sc, Set<String> startOptions) {
    Game p = new Game(sc);
    for (String o : Game.startAction(startOptions).args) if (!o.equals("START")) p.options.add(o);
    if (Epic.on(p) && !p.option("DECK:GMT75")) p.options.add("DECK:GMT90");
    return p;
  }
  /** The seat name a side's cards are dealt to (its Commander in Chief's). */
  static String seat(Side s) { return s.name(); }
  /** Whether a game's commanders hold cards of their own (EPIC with six or eight players, Grand Battles): each is a
   *  seat of its own at the service ("TOP_L"), so neither the opponent nor a teammate sees them. */
  public static boolean perSeat(Game g) { return g.privateTac() || g.privateNat() || GrandBattle.on(g) || (Epic.on(g) && g.players() >= 6); }
  /** The service seat of a side's seat (sub: "CIC", or a commander's seat as the rules name it: "L", "C", "R"). */
  public static String seatOf(Game g, Side s, String sub) { return sub == null || "CIC".equals(sub) || !perSeat(g) ? s.name() : s.name() + "_" + sub; }
  /** Every seat a game registers with the service. */
  public static List<String> seats(Game g) {
    List<String> l = new ArrayList<>();
    for (Side s : Side.values()) {
      l.add(s.name());
      if (!perSeat(g)) continue;
      Set<String> subs = new LinkedHashSet<>();
      if (GrandBattle.on(g)) for (Board.Flank f : Board.Flank.values()) subs.add(GrandBattle.seat(f));
      if (Epic.on(g)) for (Board.Flank f : Board.Flank.values()) subs.add(Epic.sectionSeat(g, f));
      subs.addAll(g.tacPlaySeats());
      for (String x : subs) if (!"CIC".equals(x)) l.add(s.name() + "_" + x);
    }
    return l;
  }
  /** The message the service signs when it passes card k from one seat to another (fairplay-service src/hands.js, /pass):
   *  "cchand1p|module|gameId|actionHash|from|to|k:fp", fp the card's fingerprint for its new seat. */
  public static String passMessage(String module, String gameId, String actionHash, String from, String to, int k, String fp) {
    return Hands.passMessage(module, gameId, actionHash, from, to, k, fp);
  }
  /** The wire text of a pass: "k!to!fp!sig". */
  public static String passText(int k, String to, String fp, String sig) { return k + "!" + to + "!" + fp + "!" + sig; }
  /** The side of a service seat. */
  public static Side sideOf(String seat) { int i = seat.indexOf('_'); return Side.valueOf(i < 0 ? seat : seat.substring(0, i)); }
  /** The seat of a service seat as the rules name it ("CIC" for the side's own). */
  static String subOf(String seat) { int i = seat.indexOf('_'); return i < 0 ? "CIC" : seat.substring(i + 1); }
  /** Seats without cards of their own: with four players the commanders whose Commander in Chief holds the hand. Their
   *  computers may need the service too (a draw in the Commander in Chief's name), and it answers only seats of the game. */
  public static List<String> askSeats(Game g) {
    List<String> l = new ArrayList<>();
    if (perSeat(g) || g.players() < 4) return l;
    for (Side s : Side.values()) for (String x : g.seats(s)) if (!"CIC".equals(x)) l.add(s.name() + "_" + x);
    return l;
  }
  /** A probe game for these options (seats, decks). */
  public static Game probeOf(Scenario sc, Set<String> startOptions) { return probe(sc, startOptions); }

  // ---------------------------------------------------------------- what the module asks the service for

  /** A refused fresh action: what it needs from the service before it can be applied (pile: H or T). */
  public abstract static class Need extends IllegalArgumentException { public final char pile; Need(char p, String m) { super(m); pile = p; } }
  /** count cards dealt to a seat (seat: the service's, "TOP" or "TOP_L"; side: its side). */
  public static final class NeedDeal extends Need { public final Side side; public final String seat; public final int count;
    /** Where the deal is made, the deals used before it and the cards given back: the service signs them. */
    public final String place, used, back; /** The last roll used, or -1 ({@link #ROLLS}). */ public final int rolls;
    NeedDeal(char p, String seat, int n, String place, String used, String back, int rolls) { super(p, "hidden hands: a deal of " + n + " " + p + " to " + seat + " is needed"); this.seat = seat; side = sideOf(seat); count = n; this.place = place; this.used = used; this.back = back; this.rolls = rolls; } }
  /** Card k handed from its seat to another (a Grand Battle Scout's card given to a Corps Commander): its holder's
   *  computer locks it to the new seat's key ({@link HandOver}). */
  public static final class NeedHandOver extends Need { public final int k; public final String from, to;
    NeedHandOver(char p, int k, String from, String to) { super(p, "hidden hands: card " + p + k + " must be handed from " + from + " to " + to); this.k = k; this.from = from; this.to = to; } }
  /** These cards shown (k: owner's computer reveals its own; another's through the service, for a rule). */
  public static final class NeedReveal extends Need { public final List<Integer> ks; public final List<String> owners; public final String reason;
    NeedReveal(char p, List<Integer> ks, List<String> owners, String reason) { super(p, "hidden hands: " + p + " cards " + ks + " must be shown"); this.ks = ks; this.owners = owners; this.reason = reason; } }
  /** These shown cards given back to the service's deck: {k, card, salt}. */
  /** The cards going back to the deck at the action's n-th reshuffle of the pile (from 0). */
  public static final class NeedBack extends Need { public final List<String[]> cards; public final int n;
    NeedBack(char p, List<String[]> c, int n) { super(p, "hidden hands: " + c.size() + " " + p + " cards must go back to the deck"); cards = c; this.n = n; } }

  /** A deal as an action records it: "d!seat!slots!sig". */
  public static String dealText(int d, String seat, List<Hands.Slot> slots, String sig) { return d + "!" + seat + "!" + Hands.wire(slots) + "!" + sig; }
  /** A shown card as an action records it: "k!card!salt". */
  public static String revealText(int k, String card, String salt) { return k + "!" + card + "!" + salt; }

  // ---------------------------------------------------------------- one pile

  /** The cards of one service game: the stand-ins held now, every slot dealt, what has been shown and given back. */
  abstract class Pile<E extends Enum<E>> {
    final char tag; final String gameId;
    final Map<E, Integer> live;
    final TreeMap<Integer, Hands.Slot> slots = new TreeMap<>();
    /** The seat holding each card (its lock and fingerprint name it; a card handed on gets the new seat's). */
    final TreeMap<Integer, String> owner = new TreeMap<>();
    final TreeMap<Integer, String[]> shown = new TreeMap<>();
    final TreeSet<Integer> back = new TreeSet<>();
    int lastDeal;
    /** The deals used, by number. */
    final TreeSet<Integer> used = new TreeSet<>();
    private transient Deque<Object[]> pending;   // {d, seat, List<Slot>, int[] next, action hash, signature}
    private transient List<String> backs; private transient int backAt;
    /** Cards this action deals and shows at once (a face-up draw): k to {card, salt}. */
    private transient Map<Integer, String[]> early = new HashMap<>();
    @SuppressWarnings("unchecked") boolean dealtNow(int k) { for (Object[] d : pending) for (Hands.Slot x : (List<Hands.Slot>) d[2]) if (x.k == k) return true; return false; }

    Pile(char tag, String gameId, Map<E, Integer> live) { this.tag = tag; this.gameId = gameId; this.live = live; }
    abstract E[] all();
    abstract boolean hidden(E e);
    abstract E named(String n);
    abstract void swap(Game g, E ph, E real);
    abstract boolean privatelyHeld(Game g, String seat, E ph);
    abstract List<E> discards(Game g);

    String holderOf(int k) { return owner.get(k); }
    void copyTo(Pile<E> h) { h.live.putAll(live); h.slots.putAll(slots); h.owner.putAll(owner); h.shown.putAll(shown); h.back.addAll(back); h.lastDeal = lastDeal; h.used.addAll(used); }
    String context(int k, String seat) { return Hands.context(module, gameId, k, seat); }

    /** Cards of the other side this action shows, by seat, and how many of each that seat held as it began: a rule must
     *  take them (end). Otherwise a player's changed module could ask the service for the opponent's cards. */
    transient Map<String, List<E>> others = new TreeMap<>(); private transient Map<String, Integer> heldBefore = new HashMap<>();
    abstract int heldCount(Game g, String seat, E c);
    void begin(Game g, Action a, Side actor) {
      others = new TreeMap<>(); heldBefore = new HashMap<>();
      pending = new ArrayDeque<>(); backs = a.hiddenBacks(tag); backAt = 0; early = new HashMap<>();
      String hash = Fair.actionHash(a.core());
      int d0 = lastDeal;
      for (String t : a.hiddenDeals(tag)) {
        String[] f = t.split("!", 4);
        if (f.length != 4) throw new IllegalArgumentException("hidden hands: bad deal");
        int d = Integer.parseInt(f[0]); String s = f[1]; sideOf(s); List<Hands.Slot> sl = Hands.unwire(f[2]);
        if (d <= d0 || sl.isEmpty()) throw new IllegalArgumentException("hidden hands: deal " + d + " out of order");
        for (Hands.Slot x : sl) if (slots.containsKey(x.k)) throw new IllegalArgumentException("hidden hands: card " + x.k + " dealt twice");
        d0 = d; pending.add(new Object[] { d, s, sl, new int[1], hash, f[3] });   // (its signature is checked as it is drawn: draw)
      }
      for (String t : a.hiddenReveals(tag)) {
        String[] f = t.split("!", 3);
        if (f.length != 3) throw new IllegalArgumentException("hidden hands: bad reveal");
        int k = Integer.parseInt(f[0]); E c;
        try { c = named(f[1]); } catch (IllegalArgumentException e) { throw new IllegalArgumentException("hidden hands: card " + k + " is not a card of this pile"); }
        E ph = standIn(k);
        if (ph == null && !hidden(c) && !slots.containsKey(k) && dealtNow(k)) { early.put(k, new String[] { f[1], f[2] }); continue; }   // dealt face up by this action (the Courier Rack)
        if (ph == null || hidden(c)) throw new IllegalArgumentException("hidden hands: card " + k + " is not held");
        if (!slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), f[1], f[2]))) throw new IllegalArgumentException("hidden hands: card " + k + " does not match what was dealt");
        live.remove(ph); shown.put(k, new String[] { f[1], f[2] });
        swap(g, ph, c);
        if (sideOf(owner.get(k)) != actor) others.computeIfAbsent(owner.get(k), x -> new ArrayList<>()).add(c);
      }
      for (Map.Entry<String, List<E>> e : others.entrySet()) for (E c : new LinkedHashSet<>(e.getValue())) heldBefore.put(e.getKey() + ":" + c.name(), heldCount(g, e.getKey(), c));
      handNow = new HashMap<>();
      for (String t : a.hiddenHandOvers(tag)) {   // "k!to!fp!sig": the service passed card k to seat to (its new fingerprint)
        String[] f = t.split("!", 4);
        if (f.length != 4) throw new IllegalArgumentException("hidden hands: bad hand-over");
        int k = Integer.parseInt(f[0]); sideOf(f[1]);
        if (standIn(k) == null) throw new IllegalArgumentException("hidden hands: card " + k + " is not held");
        if (verify && !Fair.serviceSigned(passMessage(module, gameId, hash, owner.get(k), f[1], k, f[2]), f[3]))
          throw new IllegalArgumentException("hidden hands: hand-over of card " + k + " not signed by the service");
        handNow.put(k, new String[] { f[1], f[2] });
      }
    }
    /** This action's hand-overs: k to {seat, new fingerprint}. */
    private transient Map<Integer, String[]> handNow = new HashMap<>();
    /** A hidden card goes to another seat of its side: the action must carry the service's pass of it to that seat. */
    void handOver(E ph, String to) {
      Integer k = live.get(ph); if (k == null) return;
      String from = owner.get(k);
      if (from.equals(to)) return;
      if (sideOf(from) != sideOf(to)) throw new IllegalStateException("hidden hands: a card handed to the other side");
      String[] h = handNow.remove(k);
      if (h == null || !h[0].equals(to)) throw new NeedHandOver(tag, k, from, to);
      owner.put(k, to); slots.put(k, new Hands.Slot(k, h[1], null));
    }
    void publishFrom(Game g, Map<String, String[]> m) {
      for (int k : new ArrayList<>(live.values())) {
        String[] c = m.get(tag + ":" + k);
        if (c == null) throw new IllegalArgumentException("hidden hands: card " + tag + k + " is not among the published cards");
        E ph = standIn(k), real;
        try { real = named(c[0]); } catch (IllegalArgumentException e) { throw new IllegalArgumentException("hidden hands: card " + k + " is not a card of this pile"); }
        if (hidden(real) || !slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), c[0], c[1]))) throw new IllegalArgumentException("hidden hands: card " + k + " does not match what was dealt");
        live.remove(ph); shown.put(k, c); swap(g, ph, real);
      }
    }
    E standIn(int k) { for (Map.Entry<E, Integer> e : live.entrySet()) if (e.getValue() == k) return e.getKey(); return null; }

    E draw(String s, int want) {
      if (s == null) throw new IllegalStateException("hidden hands: a draw without its seat");
      Object[] d = pending.peek();
      if (d == null || !s.equals(d[1])) throw new NeedDeal(tag, s, Math.max(1, want), place, Hands.numberText(used), Hands.numberText(back), rolls);
      @SuppressWarnings("unchecked") List<Hands.Slot> sl = (List<Hands.Slot>) d[2]; int[] next = (int[]) d[3];
      if (next[0] == 0) {   // the deal was made here in the game, from this deck, for this action
        if (verify && !Hands.dealSigned(module, gameId, (Integer) d[0], place, (String) d[4], s, sl, Hands.numberText(used), Hands.numberText(back), rolls, (String) d[5]))
          throw new IllegalArgumentException("hidden hands: deal " + d[0] + " does not check out");
        unusedNow += (Integer) d[0] - lastDeal - 1;
      }
      Hands.Slot x = sl.get(next[0]++);
      if (next[0] >= sl.size()) { pending.remove(); lastDeal = (Integer) d[0]; used.add(lastDeal); }
      slots.put(x.k, x); owner.put(x.k, s);
      String[] up = early.remove(x.k);
      if (up != null) {   // dealt face up: the card itself, checked against the deal
        if (!x.fp.equals(Hands.fingerprint(context(x.k, s), up[0], up[1]))) throw new IllegalArgumentException("hidden hands: card " + x.k + " does not match what was dealt");
        shown.put(x.k, up); return named(up[0]);
      }
      for (E c : all()) if (hidden(c) && !live.containsKey(c)) { live.put(c, x.k); return c; }
      throw new IllegalStateException("hidden hands: more hidden cards than stand-ins");
    }

    void reshuffle(Game g) {
      // a card discarded by this same step is still face down here: shown first, or the cards given back would change once it is (31 Dec 2026)
      List<Integer> down = new ArrayList<>(); List<String> whose = new ArrayList<>();
      for (E c : discards(g)) if (hidden(c) && live.containsKey(c)) { down.add(live.get(c)); whose.add(holderOf(live.get(c))); }
      if (!down.isEmpty()) throw new NeedReveal(tag, down, whose, "a card leaves the hand");
      List<String[]> give = new ArrayList<>(); Set<Integer> used = new HashSet<>();
      for (E c : discards(g)) for (Map.Entry<Integer, String[]> e : shown.entrySet())
        if (!back.contains(e.getKey()) && !used.contains(e.getKey()) && e.getValue()[0].equals(c.name())) { used.add(e.getKey()); give.add(new String[] { String.valueOf(e.getKey()), e.getValue()[0], e.getValue()[1] }); break; }
      if (give.isEmpty()) return;
      StringBuilder ks = new StringBuilder(); for (String[] x : give) { if (ks.length() > 0) ks.append(','); ks.append(x[0]); }
      if (backAt >= backs.size() || !ks.toString().equals(backs.get(backAt))) throw new NeedBack(tag, give, backAt);
      for (String[] x : give) back.add(Integer.parseInt(x[0]));
      backAt++;
    }

    void end(Game g) {
      if (!pending.isEmpty()) throw new IllegalArgumentException("hidden hands: a deal was not used");
      if (handNow != null && !handNow.isEmpty()) throw new IllegalArgumentException("hidden hands: a hand-over that was not made");
      if (backs != null && backAt < backs.size()) throw new IllegalArgumentException("hidden hands: cards given back without a reshuffle");
      if (early != null && !early.isEmpty()) throw new IllegalArgumentException("hidden hands: a card shown that was not drawn");
      for (Map.Entry<String, List<E>> e : others.entrySet()) for (E c : new LinkedHashSet<>(e.getValue()))
        if (heldBefore.get(e.getKey() + ":" + c.name()) - heldCount(g, e.getKey(), c) < Collections.frequency(e.getValue(), c)) throw new IllegalArgumentException("hidden hands: a card of the other side shown that no rule takes");
      List<Integer> ks = new ArrayList<>(); List<String> who = new ArrayList<>();
      for (Map.Entry<E, Integer> e : live.entrySet()) {
        String s = holderOf(e.getValue());
        if (!privatelyHeld(g, s, e.getKey())) { ks.add(e.getValue()); who.add(s); }
      }
      if (!ks.isEmpty()) throw new NeedReveal(tag, ks, who, "a card leaves the hand");
    }
    void done() { pending = null; }

    /** The card a stand-in is, as this computer knows it, else the stand-in. */
    E seen(E c) {
      if (c == null || !hidden(c) || opener == null) return c;
      Integer k = live.get(c); if (k == null) return c;
      String[] o = opener.open(tag, k);
      return o != null && slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), o[0], o[1])) ? named(o[0]) : c;
    }
    List<E> seen(List<E> l) {
      boolean any = false; for (E c : l) if (hidden(c)) { any = true; break; }
      if (!any) return l;
      List<E> out = new ArrayList<>(l.size()); for (E c : l) out.add(seen(c)); return out;
    }
    /** Own reveals of the cards needed; true when no other is needed. */
    boolean revealOwn(Action a, NeedReveal n) {
      boolean all = true;
      for (int k : n.ks) {
        String[] o = opener == null ? null : opener.open(tag, k);
        if (o != null && slots.containsKey(k) && slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), o[0], o[1]))) a.withReveal(tag, revealText(k, o[0], o[1]));
        else all = false;
      }
      return all;
    }
    /** The number of one of this computer's hidden cards that is the card named, among these places, or null. */
    Integer ownK(E named, Collection<E> places) { for (E c : places) if (hidden(c) && seen(c) == named) return live.get(c); return null; }
    /** The reveal of one of this computer's hidden cards that is the card named, among these places, or null. */
    String revealOf(E named, Collection<E> places) {
      for (E c : places) if (hidden(c) && seen(c) == named) { int k = live.get(c); String[] o = opener.open(tag, k); return revealText(k, o[0], o[1]); }
      return null;
    }
    List<Hands.Slot> held(String s) { List<Hands.Slot> l = new ArrayList<>(); for (int k : live.values()) if (s.equals(owner.get(k))) l.add(slots.get(k)); l.sort(Comparator.comparingInt(x -> x.k)); return l; }
    @Override public String toString() { return tag + ":" + live + "|" + shown.keySet() + "|" + back + "|" + Hands.numberText(used); }
  }

  final class CmdPile extends Pile<Card> {
    CmdPile(String gid) { super('H', gid, new EnumMap<>(Card.class)); }
    @Override Card[] all() { return Card.values(); }
    @Override boolean hidden(Card c) { return c.isHidden(); }
    @Override Card named(String n) { return Card.valueOf(n); }
    @Override void swap(Game g, Card ph, Card real) { g.swapCard(ph, real); }
    @Override boolean privatelyHeld(Game g, String seat, Card c) {
      Side s = sideOf(seat); String sub = subOf(seat); boolean per = perSeat(g);
      for (Card x : g.squareTrack.get(s)) if (x == c) return true;   // (face down; back to the seat that gave it)
      if ("CIC".equals(sub) && (g.hands.get(s).contains(c) || (s == g.active() && (g.scoutDraw.contains(c) || GrandBattle.giftWaiting(g) == c)))) return true;
      java.util.EnumMap<Board.Flank, List<Card>> m = g.corpsHands.get(s);   // Grand Battles: the Corps Commanders' hands
      if (m != null) for (Map.Entry<Board.Flank, List<Card>> e : m.entrySet()) if (e.getValue().contains(c) && (!per || GrandBattle.seat(e.getKey()).equals(sub))) return true;
      return false;
    }
    @Override int heldCount(Game g, String seat, Card c) {
      Side s = sideOf(seat); int n = Collections.frequency(g.hands.get(s), c);
      for (Card x : g.squareTrack.get(s)) if (x == c) n++;
      if (s == g.active()) { n += Collections.frequency(g.scoutDraw, c); if (GrandBattle.giftWaiting(g) == c) n++; }
      java.util.EnumMap<Board.Flank, List<Card>> m = g.corpsHands.get(s); if (m != null) for (List<Card> l : m.values()) n += Collections.frequency(l, c);
      return n;
    }
    @Override List<Card> discards(Game g) { return g.discard; }
  }
  final class TacPile extends Pile<Tactician> {
    TacPile(String gid) { super('T', gid, new EnumMap<>(Tactician.class)); }
    @Override Tactician[] all() { return Tactician.values(); }
    @Override boolean hidden(Tactician t) { return t.isHidden(); }
    @Override Tactician named(String n) { return Tactician.valueOf(n); }
    @Override void swap(Game g, Tactician ph, Tactician real) { g.swapTac(ph, real); }
    @Override boolean privatelyHeld(Game g, String seat, Tactician t) {
      Side s = sideOf(seat); List<Tactician> h = g.tacHands.get(s);
      if (!perSeat(g)) return h.contains(t);
      List<String> o = g.tacOwner.get(s); String sub = subOf(seat);
      for (int i = 0; i < h.size(); i++) if (h.get(i) == t && sub.equals(o.get(i))) return true;
      return false;
    }
    @Override int heldCount(Game g, String seat, Tactician t) { return Collections.frequency(g.tacHands.get(sideOf(seat)), t); }
    @Override List<Tactician> discards(Game g) { return g.tacDiscard; }
  }

  // ---------------------------------------------------------------- applying an action

  /** Before the rules: check the action's deals, and turn every card it reveals into the card it is, wherever it lies. */
  void begin(Game g, Action a) {
    unusedNow = 0; Side actor = a.type == Action.Type.OVERRIDE || a.type == Action.Type.SETTING ? null : g.actorOf(a);   // (those two name any side: no card is shown on their word)
    if (tac == null && (!a.hiddenDeals('T').isEmpty() || !a.hiddenReveals('T').isEmpty() || a.hiddenBack('T') != null)) throw new IllegalArgumentException("hidden hands: no Tactician pile");
    cmd.begin(g, a, actor); if (tac != null) tac.begin(g, a, actor);
  }
  Card draw(Game g, Side s, String sub, int want) { return cmd.draw(seatOf(g, s, sub), want); }
  Tactician drawTac(Game g, Side s, String sub, int want) { return tac.draw(seatOf(g, s, sub), want); }
  void reshuffle(Game g) { cmd.reshuffle(g); }
  void reshuffleTac(Game g) { tac.reshuffle(g); }
  /** A rule shows the other side these Command cards of a hand: those still hidden are asked for, face up. */
  void showHand(List<Card> hand, String why) {
    List<Integer> ks = new ArrayList<>(); List<String> who = new ArrayList<>();
    for (Card c : hand) if (c.isHidden()) { int k = cmd.live.get(c); ks.add(k); who.add(cmd.holderOf(k)); }
    if (!ks.isEmpty()) throw new NeedReveal('H', ks, who, why);
    if (cmd.others != null) for (List<Card> l : cmd.others.values()) l.removeAll(hand);   // (this rule is what shows them: end)
  }
  /** After the rules: every deal used, and every hidden card still in one of its owner's private places. */
  void end(Game g) { cmd.end(g); if (tac != null) tac.end(g); cmd.done(); if (tac != null) tac.done(); }

  // ---------------------------------------------------------------- the game over: every card published

  /** The start of the action that records every card once the service has published them (the game is over):
   *  "SETTING|ALL|HANDS|pile:k!card!salt;..". Saves and logs then carry every card, so replays, films, reports and
   *  exports show them without the service. */
  public static final String PUBLISH = "HANDS";
  /** The publish action's argument: every card of both piles. cards: pile to (k to {card, salt}). */
  public static String publishText(Map<Character, Map<Integer, String[]>> cards) {
    StringBuilder b = new StringBuilder();
    for (Map.Entry<Character, Map<Integer, String[]>> e : cards.entrySet()) for (Map.Entry<Integer, String[]> c : new TreeMap<>(e.getValue()).entrySet()) {
      if (b.length() > 0) b.append(';');
      b.append(e.getKey()).append(':').append(revealText(c.getKey(), c.getValue()[0], c.getValue()[1]));
    }
    return b.toString();
  }
  static Map<String, String[]> parsePublish(String text) {
    Map<String, String[]> m = new HashMap<>();
    if (text == null || text.isEmpty()) return m;
    for (String e : text.split(";")) {
      String[] f = e.split("!", 3);
      if (f.length != 3 || f[0].length() < 3 || f[0].charAt(1) != ':') throw new IllegalArgumentException("hidden hands: bad published card");
      m.put(f[0].charAt(0) + ":" + Integer.parseInt(f[0].substring(2)), new String[] { f[1], f[2] });
    }
    return m;
  }
  /** Every card in a recorded history's publish action, as an opener (null if it has none): replays then show them all. */
  static Opener publishedIn(List<String> encoded) {
    Map<String, String[]> all = null;
    for (String e : encoded) if (e.startsWith("SETTING|ALL|" + PUBLISH + "|")) { String t = Action.decode(e).arg(2); all = parsePublish(t); }
    if (all == null) return null;
    final Map<String, String[]> m = all;
    return (p, k) -> m.get(p + ":" + k);
  }
  /** Applies a publish action: each card still hidden is checked against what was dealt and shown; a card shown already
   *  is passed over (both computers may record it). */
  void publish(Game g, String text) {
    Map<String, String[]> m = parsePublish(text);
    for (Pile<?> p : new Pile<?>[] { cmd, tac }) if (p != null) p.publishFrom(g, m);
    published = true;
  }
  /** The cards have been published into the game (state). */
  boolean published;

  // ---------------------------------------------------------------- this computer's fresh actions

  /** The game went on (the other player acted) after this action asked the service for something: its deals are for
   *  another place now, so they are dropped and asked for again. */
  static void askAgain(Game g, Action a) {
    String now = g.hh == null ? Hands.OPENING : g.hh.place;
    if (a.askedAt != null && !a.askedAt.equals(now)) { a.hdeals.clear(); a.hback.clear(); a.hgives.clear(); }
    a.askedAt = now;
  }
  /** Readies a fresh action of this computer's player: the hidden cards it names (a Command card played, discarded,
   *  chosen or used to react; a Tactician card played: "TAC:NAME..." or Hold the Line Leader) are revealed from this
   *  computer's own cards; a Scout's kept card is named by its stand-in, so it stays hidden (the other one leaves the
   *  draw and is shown, {@link #revealOwn}). */
  public static Action prepare(Game g, Action a) {
    HiddenHands h = g.hh;
    if (h != null) askAgain(g, a);
    if (h == null || h.opener == null || h.viewer == null) return a;
    Side me = h.viewer;
    if (h.tac != null) {   // a Tactician card named in the action
      for (String x : a.args) {
        Tactician t = tacNamed(x);
        if (t == null || g.tacHands.get(me).contains(t)) continue;
        String r = h.tac.revealOf(t, g.tacHands.get(me));
        if (r != null) a.withReveal('T', r);
      }
    }
    Decision d = g.decision();
    Card named = null;
    try {
      if (a.type == Action.Type.PLAY_CARD || a.type == Action.Type.CHOOSE_CARD || a.type == Action.Type.RESPOND) named = a.arg(0) == null ? null : Card.valueOf(a.arg(0));
    } catch (IllegalArgumentException e) { named = null; }
    if (named == null || named.isHidden()) return a;
    if (a.type == Action.Type.RESPOND && (d == null || !d.options.contains(named.name()))) return a;
    if (a.type == Action.Type.CHOOSE_CARD && d != null && d.msg != null && "prompt.scout".equals(d.msg.key)) {   // the kept card stays hidden
      for (Card c : g.scoutDraw) if (c.isHidden() && h.cmd.seen(c) == named) { a.args.set(0, c.name()); return a; }
      return a;
    }
    List<Card> places = new ArrayList<>(g.hands.get(me)); if (me == g.active()) places.addAll(g.scoutDraw);
    java.util.EnumMap<Board.Flank, List<Card>> corps = g.corpsHands.get(me); if (corps != null) for (List<Card> x : corps.values()) places.addAll(x);   // (Grand Battles: a Corps Commander's own)
    if (a.type != Action.Type.RESPOND && g.decision != null && g.decision.side == me && g.decision.cards.stream().anyMatch(Card::isHidden)) places = new ArrayList<>(g.decision.cards);   // the cards the question offers (another seat may hold a copy too)
    if (places.contains(named)) return a;   // shown already
    String r = h.cmd.revealOf(named, places);
    if (r != null) a.withReveal('H', r);
    return a;
  }
  /** The Tactician card an option or argument plays ("TAC:NAME", "TAC:NAME:id", "TAC:NAME@seat", "BB:TAC:NAME", "DEFAULT:NAME:id",
   *  Hold the Line Leader), or null. */
  static Tactician tacNamed(String o) {
    if (o == null) return null;
    int i = o.startsWith("TAC:") ? 0 : o.indexOf(":TAC:") + 1;   // also inside another choice ("BB:TAC:NAME", a battle back with the card)
    String n = o.equals("HOLD_THE_LINE_LEADER") ? o : i >= 0 && o.startsWith("TAC:", i) ? o.substring(i + 4).split("[:@]")[0] : o.startsWith("DEFAULT:") ? o.substring(8).split("[:@]")[0] : null;
    if (n == null) return null;
    try { Tactician t = Tactician.valueOf(n); return t.isHidden() ? null : t; } catch (IllegalArgumentException e) { return null; }
  }
  /** Adds to the action the reveals of this computer's own cards among those needed; true when no other is needed
   *  (the rest are another player's cards: the service reveals them, for the rule that takes them). */
  public static boolean revealOwn(Game g, Action a, NeedReveal n) {
    HiddenHands h = g.hh; if (h == null) return false;
    Pile<?> p = h.pile(n.pile); return p != null && p.revealOwn(a, n);
  }

  // ---------------------------------------------------------------- views

  Card seen(Card c) { return cmd.seen(c); }
  List<Card> seen(List<Card> l) { return cmd.seen(l); }
  Tactician seenTac(Tactician t) { return tac == null ? t : tac.seen(t); }
  List<Tactician> seenTac(List<Tactician> l) { return tac == null ? l : tac.seen(l); }
  int kOf(Card ph) { Integer k = cmd.live.get(ph); return k == null ? -1 : k; }
  List<Hands.Slot> held(Side s) { return cmd.held(seat(s)); }
  Map<Integer, String[]> shownCards() { return Collections.unmodifiableMap(cmd.shown); }

  /** A public digest of the hidden state (stand-ins and their numbers; the cards shown). */
  @Override public String toString() { return cmd + (tac == null ? "" : "/" + tac) + "@" + place + (published ? "/published" : ""); }
}

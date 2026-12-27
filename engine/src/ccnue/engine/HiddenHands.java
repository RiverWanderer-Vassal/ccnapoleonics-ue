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
 *     service's signature.</li>
 * <li>A card that leaves its owner's private places (hand, square track, a Scout's draw) must be shown
 *     ({@link NeedReveal}): played or discarded by its owner (who reveals it), or taken at random by a rule (the service
 *     reveals it, logged on its audit page). Every computer checks the card against its fingerprint before the rules run.</li>
 * <li>A reshuffle needs the played cards given back to the service's deck ({@link NeedBack}).</li>
 * </ul>
 * Off in bot, solo, hot-seat, lesson and offline games, and (for now) in formats with more hands than the two Command
 * hands ({@link #supported}). Older games never carry the option and replay as they were.
 */
public final class HiddenHands {
  /** The start option. */
  public static final String OPTION = "HIDDEN_HANDS";
  /** Tests: deals made by a stand-in dealer carry no service signature. */
  static boolean verify = true;

  final String module, gameId;
  /** Each stand-in held now and the card number k it stands for. */
  final EnumMap<Card, Integer> live = new EnumMap<>(Card.class);
  /** Every card dealt: its slot (fingerprint and the locked copy), its seat, and once shown its card and salt. */
  final TreeMap<Integer, Hands.Slot> slots = new TreeMap<>();
  final TreeMap<Integer, Side> owner = new TreeMap<>();
  final TreeMap<Integer, String[]> shown = new TreeMap<>();
  /** Shown cards given back to the service's deck (a reshuffle). */
  final TreeSet<Integer> back = new TreeSet<>();
  /** The highest deal number applied. */
  int lastDeal;

  /** This computer's own cards (and every card once the game is published): k to {card, salt}, or null. Not state. */
  transient IntFunction<String[]> opener;
  /** The side this computer plays (its hand is shown as the cards they are), or null. Not state. */
  transient Side viewer;
  /** The game is over and published: the opener opens every card, so every view shows the cards as they are (the game
   *  itself still holds stand-ins, as it did in play, so it replays the same). Not state. */
  transient boolean omniscient;

  // the action being applied
  private transient Deque<Object[]> pending;   // {d, Side, List<Slot>, int[] next}
  private transient String backNow;

  HiddenHands(String module, String gameId) { this.module = module; this.gameId = gameId; }

  HiddenHands copy() {
    HiddenHands h = new HiddenHands(module, gameId);
    h.live.putAll(live); h.slots.putAll(slots); h.owner.putAll(owner); h.shown.putAll(shown); h.back.addAll(back); h.lastDeal = lastDeal;
    h.opener = opener; h.viewer = viewer; h.omniscient = omniscient;
    return h;
  }
  /** Takes the transient parts (this computer's key, side) from the game's previous state (a restore). */
  void keep(HiddenHands old) { if (old != null) { opener = old.opener; viewer = old.viewer; omniscient = old.omniscient; } }

  /** Whether hidden hands can be used in this game (start options set): two Command hands, the base deck, no
   *  scenario rule that reads or places a card from the deck. */
  public static boolean supported(Game g) {
    return g.solo == null && !Epic.on(g) && !GrandBattle.on(g) && !TwoBoards.small(g) && !TwoBoards.four(g) && !TwoBoards.gg(g)
        && !g.gmtDeck() && !g.privateNat() && g.scenario.openingCard == null && g.scenario.openingCards.isEmpty() && g.scenario.redraw.isEmpty()
;
  }

  /** The Command deck a game started with these options deals from (card names, as the service registers it). */
  public static List<String> deckOf(Scenario sc, Set<String> startOptions) {
    Game p = new Game(sc);
    for (String o : Game.startAction(startOptions).args) if (!o.equals("START")) p.options.add(o);
    List<String> l = new ArrayList<>();
    for (Card c : Card.values()) for (int i = 0; i < c.countIn(p.deckName()); i++) if (!SpecialRules.dismountedOut(p, c)) l.add(c.name());
    return l;
  }
  /** The seat name a side's cards are dealt to. */
  static String seat(Side s) { return s.name(); }
  String context(int k, Side s) { return Hands.context(module, gameId, k, seat(s)); }

  // ---------------------------------------------------------------- what the module asks the service for

  /** A refused fresh action: what it needs from the service before it can be applied. */
  public abstract static class Need extends IllegalArgumentException { Need(String m) { super(m); } }
  /** count cards dealt to side. */
  public static final class NeedDeal extends Need { public final Side side; public final int count;
    NeedDeal(Side s, int n) { super("hidden hands: a deal of " + n + " to " + s + " is needed"); side = s; count = n; } }
  /** These cards shown (k: owner's computer reveals its own; another's through the service, for a rule). */
  public static final class NeedReveal extends Need { public final List<Integer> ks; public final List<Side> owners; public final String reason;
    NeedReveal(List<Integer> ks, List<Side> owners, String reason) { super("hidden hands: cards " + ks + " must be shown"); this.ks = ks; this.owners = owners; this.reason = reason; } }
  /** These shown cards given back to the service's deck: {k, card, salt}. */
  public static final class NeedBack extends Need { public final List<String[]> cards;
    NeedBack(List<String[]> c) { super("hidden hands: " + c.size() + " cards must go back to the deck"); cards = c; } }

  /** A deal as an action records it: "d!seat!slots!sig". */
  public static String dealText(int d, String seat, List<Hands.Slot> slots, String sig) { return d + "!" + seat + "!" + Hands.wire(slots) + "!" + sig; }
  /** A shown card as an action records it: "k!card!salt". */
  public static String revealText(int k, String card, String salt) { return k + "!" + card + "!" + salt; }

  // ---------------------------------------------------------------- applying an action

  /** Before the rules: check the action's deals, and turn every card it reveals into the card it is, wherever it lies. */
  void begin(Game g, Action a) {
    pending = new ArrayDeque<>(); backNow = a.hback;
    String hash = Fair.actionHash(a.core());
    int d0 = lastDeal;
    for (String t : a.hdeals) {
      String[] f = t.split("!", 4);
      if (f.length != 4) throw new IllegalArgumentException("hidden hands: bad deal");
      int d = Integer.parseInt(f[0]); Side s = Side.valueOf(f[1]); List<Hands.Slot> sl = Hands.unwire(f[2]);
      if (d <= d0 || sl.isEmpty()) throw new IllegalArgumentException("hidden hands: deal " + d + " out of order");
      for (Hands.Slot x : sl) if (slots.containsKey(x.k)) throw new IllegalArgumentException("hidden hands: card " + x.k + " dealt twice");
      if (verify && !Hands.dealSigned(module, gameId, d, hash, seat(s), sl, f[3])) throw new IllegalArgumentException("hidden hands: deal " + d + " does not check out");
      d0 = d; pending.add(new Object[] { d, s, sl, new int[1] });
    }
    for (String t : a.hreveals) {
      String[] f = t.split("!", 3);
      if (f.length != 3) throw new IllegalArgumentException("hidden hands: bad reveal");
      int k = Integer.parseInt(f[0]); Card c = Card.valueOf(f[1]);
      Card ph = standIn(k);
      if (ph == null || c.isHidden()) throw new IllegalArgumentException("hidden hands: card " + k + " is not held");
      if (!slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), f[1], f[2]))) throw new IllegalArgumentException("hidden hands: card " + k + " does not match what was dealt");
      live.remove(ph); shown.put(k, new String[] { f[1], f[2] });
      g.swapCard(ph, c);
    }
  }
  /** The stand-in held for card k, or null. */
  Card standIn(int k) { for (Map.Entry<Card, Integer> e : live.entrySet()) if (e.getValue() == k) return e.getKey(); return null; }

  /** A card drawn for side s: the next card of this action's deal to s (its stand-in, or the card itself once published). */
  Card draw(Game g, Side s, int want) {
    if (s == null) throw new IllegalStateException("hidden hands: a draw without its seat");
    Object[] d = pending.peek();
    if (d == null || d[1] != s) throw new NeedDeal(s, Math.max(1, want));
    @SuppressWarnings("unchecked") List<Hands.Slot> sl = (List<Hands.Slot>) d[2]; int[] next = (int[]) d[3];
    Hands.Slot x = sl.get(next[0]++);
    if (next[0] >= sl.size()) { pending.remove(); lastDeal = (Integer) d[0]; }
    slots.put(x.k, x); owner.put(x.k, s);
    for (Card c : Card.values()) if (c.isHidden() && !live.containsKey(c)) { live.put(c, x.k); return c; }
    throw new IllegalStateException("hidden hands: more hidden cards than stand-ins");
  }

  /** The discards go back into the deck: the service must have them back first. */
  void reshuffle(Game g) {
    List<String[]> give = new ArrayList<>(); Set<Integer> used = new HashSet<>();
    for (Card c : g.discard) for (Map.Entry<Integer, String[]> e : shown.entrySet())
      if (!back.contains(e.getKey()) && !used.contains(e.getKey()) && e.getValue()[0].equals(c.name())) { used.add(e.getKey()); give.add(new String[] { String.valueOf(e.getKey()), e.getValue()[0], e.getValue()[1] }); break; }
    if (give.isEmpty()) return;
    StringBuilder ks = new StringBuilder(); for (String[] x : give) { if (ks.length() > 0) ks.append(','); ks.append(x[0]); }
    if (!ks.toString().equals(backNow)) throw new NeedBack(give);
    for (String[] x : give) back.add(Integer.parseInt(x[0]));
    backNow = null;
  }

  /** After the rules: every deal used, and every hidden card still in one of its owner's private places. */
  void end(Game g) {
    if (!pending.isEmpty()) throw new IllegalArgumentException("hidden hands: a deal was not used");
    if (backNow != null) throw new IllegalArgumentException("hidden hands: cards given back without a reshuffle");
    List<Integer> ks = new ArrayList<>(); List<Side> who = new ArrayList<>();
    for (Map.Entry<Card, Integer> e : live.entrySet()) {
      Side s = owner.get(e.getValue());
      if (!privatelyHeld(g, s, e.getKey())) { ks.add(e.getValue()); who.add(s); }
    }
    if (!ks.isEmpty()) throw new NeedReveal(ks, who, "a card leaves the hand");
    pending = null;
  }
  /** The private places of a side's cards: its hand, its square track, and the active side's Scout draw. */
  static boolean privatelyHeld(Game g, Side s, Card c) {
    if (g.hands.get(s).contains(c) || (s == g.active() && g.scoutDraw.contains(c))) return true;
    for (Card x : g.squareTrack.get(s)) if (x == c) return true;
    return false;
  }

  // ---------------------------------------------------------------- this computer's fresh actions

  /** Readies a fresh action of this computer's player: the hidden cards it names (a card played, discarded, chosen or
   *  used to react) are revealed from this computer's own cards; a Scout's kept card is named by its stand-in, so it
   *  stays hidden (the other one leaves the draw and is shown, {@link #revealOwn}). */
  public static Action prepare(Game g, Action a) {
    HiddenHands h = g.hh;
    if (h == null || h.opener == null || h.viewer == null) return a;
    Decision d = g.decision();
    Card named = null;
    try {
      if (a.type == Action.Type.PLAY_CARD || a.type == Action.Type.CHOOSE_CARD || a.type == Action.Type.RESPOND) named = a.arg(0) == null ? null : Card.valueOf(a.arg(0));
    } catch (IllegalArgumentException e) { named = null; }
    if (named == null || named.isHidden()) return a;
    if (a.type == Action.Type.RESPOND && (d == null || !d.options.contains(named.name()))) return a;
    if (a.type == Action.Type.CHOOSE_CARD && d != null && d.msg != null && "prompt.scout".equals(d.msg.key)) {   // the kept card stays hidden
      for (Card c : g.scoutDraw) if (c.isHidden() && h.seen(c) == named) { a.args.set(0, c.name()); return a; }
      return a;
    }
    Side me = h.viewer;
    if (g.hands.get(me).contains(named) || (me == g.active() && g.scoutDraw.contains(named))) return a;   // shown already
    List<Card> places = new ArrayList<>(g.hands.get(me)); if (me == g.active()) places.addAll(g.scoutDraw);
    for (Card c : places) if (c.isHidden() && h.seen(c) == named) {
      int k = h.live.get(c); String[] o = h.opener.apply(k);
      a.withReveal(revealText(k, o[0], o[1])); return a;
    }
    return a;
  }
  /** Adds to the action the reveals of this computer's own cards among those needed; true when no other is needed
   *  (the rest are another player's cards: the service reveals them, for the rule that takes them). */
  public static boolean revealOwn(Game g, Action a, NeedReveal n) {
    HiddenHands h = g.hh; boolean all = true;
    for (int k : n.ks) {
      String[] o = h == null || h.opener == null ? null : h.opener.apply(k);
      if (o != null && h.slots.containsKey(k) && h.slots.get(k).fp.equals(Hands.fingerprint(h.context(k, h.owner.get(k)), o[0], o[1]))) a.withReveal(revealText(k, o[0], o[1]));
      else all = false;
    }
    return all;
  }

  // ---------------------------------------------------------------- views

  /** The card a stand-in is, as this computer knows it (its own cards; every card once published), else the stand-in. */
  Card seen(Card c) {
    if (c == null || !c.isHidden() || opener == null) return c;
    Integer k = live.get(c); if (k == null) return c;
    String[] o = opener.apply(k);
    return o != null && slots.get(k).fp.equals(Hands.fingerprint(context(k, owner.get(k)), o[0], o[1])) ? Card.valueOf(o[0]) : c;
  }
  List<Card> seen(List<Card> l) {
    boolean any = false; for (Card c : l) if (c.isHidden()) { any = true; break; }
    if (!any) return l;
    List<Card> out = new ArrayList<>(l.size()); for (Card c : l) out.add(seen(c)); return out;
  }
  /** The card number of a stand-in held now, or -1. */
  int kOf(Card ph) { Integer k = live.get(ph); return k == null ? -1 : k; }
  /** A side's hidden cards held now (in its private places): their card numbers and slots. */
  List<Hands.Slot> held(Side s) { List<Hands.Slot> l = new ArrayList<>(); for (int k : live.values()) if (owner.get(k) == s) l.add(slots.get(k)); l.sort(Comparator.comparingInt(x -> x.k)); return l; }
  /** Shown cards and their salts: k to {card, salt}. */
  Map<Integer, String[]> shownCards() { return Collections.unmodifiableMap(shown); }

  /** A public digest of the hidden state (stand-ins and their numbers; the cards shown). */
  @Override public String toString() { return live + "|" + shown.keySet() + "|" + back + "|" + lastDeal; }
}

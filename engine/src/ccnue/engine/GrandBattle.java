// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Msg;

import ccue.engine.Side;

import ccnue.engine.Board.Flank;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Grand Battles with eight players (The Grand Battles rule book, 2025, section 5; with option GB1 the first edition,
 * La Grande Battles, EPIC Napoleonics expansion #6, as summarised in Mark Benson's Quick Reference v1.5).
 * The board has three sections, one per Corps Commander, each in two halves ({@link Board#halves}). The CIC plays a
 * card from his hand and one from the Courier Rack and gives them to two different Corps Commanders; a Corps Commander
 * without one plays a card from his own hand (first edition: may, and may also play his own instead of the CIC's).
 * Cards from the CIC order across both halves of the commander's section; from his own hand a Left / Right Section card
 * orders in that half, a Centre one in the half he chooses; multi-section cards split their orders between his halves
 * (the centre orders to either); Force March orders the infantry of one half.
 */
final class GrandBattle {
  private GrandBattle() {}
  /** First edition rules (La Grande Battles). */
  static final String GB1 = "GB1";
  /** First edition set-up options (Mark Benson's Quick Reference): the EPIC 2nd edition initiative dice (a Sabre orders a
   *  unit to melee, any double draws a Command card) instead of the printed ones (a Sabre costs one of his units a block;
   *  two Sabres draw a Command card instead); and Tactic cards naming a troop type only to a commander who has some. */
  static final String GB1_DICE = "GB1_DICE", GB1_TYPED = "GB1_TYPED";
  /** 1st edition set-up options (Mark, 4 Nov 2026), for EPIC and Grand Battles alike: ED1_DICE plays the 2nd edition's
   *  initiative dice (a Sabre orders a melee, a double draws a Tactician card); ED1_TACTIC the Epic Battles FAQ ruling
   *  (Borg, 12 Sep 2016) that a Tactic card is played only in a section with units of the type it names. GB1_DICE and
   *  GB1_TYPED are the 0.1.55 forms, still read for games saved with them (GB1_DICE: a double draws a Command card). */
  static final String ED1_DICE = "ED1_DICE", ED1_TACTIC = "ED1_TACTIC";
  static boolean newDice(Game g) { return first(g) && (g.option(GB1_DICE) || g.option(ED1_DICE)); }
  /** Epic Battles FAQ (Richard Borg, 12 Sep 2016), for every EPIC and Grand Battle game (Mark, 4 Nov 2026: a rule applies
   *  everywhere or nowhere): a Tactic card naming a troop type is played only in a section with units of that type, unless
   *  there are none on the whole battlefield. New games carry TACTIC_SEC; GB1_TYPED / ED1_TACTIC are the earlier forms. */
  static final String TACTIC_SEC = "TACTIC_SEC";
  static boolean typedTactics(Game g) { return g.option(TACTIC_SEC) || (g.option(GB1) && (g.option(GB1_TYPED) || g.option(ED1_TACTIC))); }

  static boolean on(Game g) { return g.board.isGrand() && g.players() == 8; }
  /**
   * Community rule for 1st-edition Grand Battles (Mark, 10 Nov 2026): "Corps Commander hand limits &lt;= their CiC's
   * starting hand limit (excluding Nap's extra card draw)". A Corps Commander's Command hand never holds more cards than
   * his Commander in Chief's starting hand (the scenario's cards=, without Napoleon's extra card): a card that would
   * take it over (the deal, his draw after playing his own card, unused Corps Command Stars, an initiative roll) is not
   * drawn, and the CIC's Scout card goes to a commander with room.
   * ANSWERS_1110B (Mark, 10 Nov 2026, Q41: "draw, then discard down"): the card is drawn (the deal, his draws, the Scout
   * card from his CIC, an initiative roll), and a commander over the limit then discards cards of his choice from his
   * hand until he is back at it ({@link CorpsLimitProc}); the cards he has on the Square Track count towards it.
   */
  static final String CORPS_HAND = "GB1_CORPS_HAND";
  static int corpsLimit(Game g, Side s) {
    Integer c = g.scenario.cards.get(s);
    return g.option(CORPS_HAND) && first(g) && on(g) && c != null && !Solo.cdg(g) ? Math.min(c, 6) : Integer.MAX_VALUE;   // (CDG: the Corps display's slots; at most 6, Mark 27 Dec 2026)
  }
  /** Mark, 27 Dec 2026: the first-edition rule "a Corps Commander with 8 cards must play a card if he does not receive
   *  one", with the Community hand limit (the CIC's starting hand, at most 6) in place of 8. So cards keep flowing back
   *  to the discard pile and the deck, and a CIC is never left with no card to play. */
  static final String FULL_PLAYS = "GB1_FULL_PLAYS";
  /** This Corps Commander, given no card this turn, holds a full hand and must play one of his own. */
  static boolean mustPlay(Game g, Side s, String seat) {
    int lim = corpsLimit(g, s);
    return g.option(FULL_PLAYS) && lim != Integer.MAX_VALUE && !Arrays.asList(g.epicSeat).contains(seat) && hand(g, s, seat).size() >= lim;
  }
  /** A Corps Commander's hand at the Community limit (never the CIC's own hand). With ANSWERS_1110B he still draws
   *  (and discards down after): never full. */
  static boolean corpsFull(Game g, Side s, String seat) { return !drawThenDiscard(g) && flank(seat) != null && hand(g, s, seat).size() >= corpsLimit(g, s); }
  /** The Community limit is kept by drawing, then discarding down (ANSWERS_1110B, Q41). */
  static boolean drawThenDiscard(Game g) { return g.option(Game.ANSWERS_1110B); }
  /** The cards a Corps Commander holds towards the limit: his hand and his cards on the Square Track (Q41). */
  static int corpsHeld(Game g, Side s, String seat) {
    int n = hand(g, s, seat).size();
    for (Map.Entry<String, String> e : g.squareOwner.entrySet()) if (e.getKey().startsWith(s.name() + ":") && seat.equals(e.getValue())) n++;
    return n;
  }
  /** How many cards a Corps Commander must discard to be back at the limit (no more than his hand holds). */
  static int corpsOver(Game g, Side s, String seat) {
    if (!drawThenDiscard(g) || flank(seat) == null) return 0;
    int lim = corpsLimit(g, s); if (lim == Integer.MAX_VALUE) return 0;
    return Math.max(0, Math.min(corpsHeld(g, s, seat) - lim, hand(g, s, seat).size()));
  }
  /** Some Corps Commander is over the limit and must discard down. */
  static boolean limitDue(Game g) {
    if (!drawThenDiscard(g)) return false;
    for (Side s : Side.values()) for (Flank f : Flank.values()) if (corpsOver(g, s, seat(f)) > 0) return true;
    return false;
  }
  /**
   * Q41: each Corps Commander over the Community limit discards Command cards of his choice from his hand until he is
   * back at it, one CHOOSE_CARD at a time; then (then = 1) the battle's preparations or (2) the next turn go on, or
   * (0) the procedure below it (an initiative roll).
   */
  static final class CorpsLimitProc implements Game.Proc {
    final int then; boolean done; Side side; String seat;
    CorpsLimitProc(int then) { this.then = then; }
    /** The seat to answer: the Corps Commander discarding. */
    String answering() { return seat == null ? "CIC" : seat; }
    @Override public Decision run(Game g) {
      if (done) return null;
      for (Side s : Side.values()) for (Flank f : Flank.values()) {
        int over = corpsOver(g, s, seat(f)); if (over <= 0) continue;
        side = s; seat = seat(f);
        Decision d = g.dec(Kind.CHOOSE_CARD, s, "prompt.gbCorpsDiscard", s, Msg.k("seat." + seat), corpsLimit(g, s), over);
        d.cards.addAll(hand(g, s, seat));
        return d;
      }
      done = true; side = null; seat = null;
      if (then == 1) g.preBattle(); else if (then == 2) g.nextTurn(); else if (then == 3) g.beginBattle();   // 3: DEAL_LAST
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || seat == null || a.type != Action.Type.CHOOSE_CARD) return false;
      Card c; try { c = Card.valueOf(a.arg(0)); } catch (RuntimeException e) { return false; }
      if (corpsOver(g, side, seat) <= 0 || !hand(g, side, seat).remove(c)) return false;
      g.discard.add(c); g.log("log.gbCorpsDiscard", side, Msg.k("seat." + seat), corpsLimit(g, side), c);   // the card named (Mark, 11 Nov 2026)
      return true;
    }
  }
  /** A Corps Commander draws a Command card (logged with logKey), unless his hand is at the Community limit. */
  static void corpsDraw(Game g, Side s, String seat, String logKey) {
    if (Solo.cdg(g)) {   // CDG: the card waits beside the Corps display and fills its next empty slot instead of a draw
      if (!g.cardsLeft()) { g.log("log.noCardsLeft"); return; }
      g.solo.corps.back.get(s).add(g.drawCard()); g.log(logKey, s, Msg.k("seat." + seat)); return;
    }
    if (corpsFull(g, s, seat)) { g.log("log.gbHandLimit", s, Msg.k("seat." + seat), corpsLimit(g, s)); return; }
    g.drawTo(hand(g, s, seat)); g.log(logKey, s, Msg.k("seat." + seat));
  }
  static boolean first(Game g) { return g.option(GB1); }
  /** New games (27 Dec 2026): a Corps Commander's own card played instead of the CIC's card the turn counts as played
   *  left that card to the end of the turn's discard; before, it was discarded at once and again at the end of the turn,
   *  so the deck gained a copy of it (first edition). */
  static final String PLAYED_ONCE = "GB1_PLAYED_ONCE";
  static String seat(Flank f) { return Epic.seatCode(f); }
  static Flank flank(String seat) { return "L".equals(seat) ? Flank.LEFT : "C".equals(seat) ? Flank.CENTER : "R".equals(seat) ? Flank.RIGHT : null; }
  static Map<String, Integer> notes(Game g, Side s, Flank f) {
    Map<Flank, Map<String, Integer>> m = g.scenario.corps.get(s);
    Map<String, Integer> r = m == null ? null : m.get(f);
    return r == null ? Collections.<String, Integer>emptyMap() : r;
  }
  static List<Card> hand(Game g, Side s, String seat) {
    if ("CIC".equals(seat)) return g.hands.get(s);
    if ("SUB".equals(seat)) seat = "R";   // McGilchrist's four players: the sub-commander's hand (no Corps Commanders then)
    else if (flank(seat) != null && Solo.cdg(g)) seat = "C";   // CDG: one Corps Commanders' display, its cards one hand for the three seats
    return g.corpsHands.computeIfAbsent(s, k -> new EnumMap<>(Flank.class)).computeIfAbsent(flank(seat), k -> new ArrayList<>());
  }

  // ------------------------------------------------------------------ the deal

  /** Each Corps Commander's Command cards (Battle Notes). Tactician cards and national counters: see {@link Game}. */
  static void deal(Game g) {
    if (Solo.cdg(g)) { g.solo.dealCorps(g); return; }   // CDG: the Corps Commanders' displays
    for (Side s : Side.values()) for (Flank f : Flank.values()) {
      int n = notes(g, s, f).getOrDefault("cards", 0);
      if (!drawThenDiscard(g)) n = Math.min(n, corpsLimit(g, s));   // (the Community limit; with ANSWERS_1110B dealt, then discarded down)
      List<Card> h = hand(g, s, seat(f));
      for (int i = 0; i < n; i++) h.add(g.hiddenHands() ? g.drawCard(s, seat(f), n - i) : g.drawCard());
      g.log("log.gbCorpsDeal", s, Msg.k("seat." + seat(f)), n);
    }
  }

  // ------------------------------------------------------------------ cards for the commanders

  /** Who may receive a card from the CIC: Section cards that section's commander; others any (first edition: a Tactic
   *  card for a troop type only a commander who has units of that type, while any do). */
  static List<String> holders(Game g, Card c) {
    List<String> l = new ArrayList<>();
    Flank f = Epic.sectionOf(c) != null ? Epic.sectionOf(c) : c.takeCommandFlank();
    if (f != null) { l.add(seat(f)); return l; }
    for (Flank x : Flank.values()) if (Epic.typeRule(g, c) ? Epic.withType(g, c).contains(x) : !typedTactics(g) || c.section || hasType(g, x, c)) l.add(seat(x));
    if (l.isEmpty()) for (Flank x : Flank.values()) l.add(seat(x));
    return l;
  }
  /** LEADERSHIP_SEC (Mark, EPIC15 Friedland, 30 Nov 2026 [t8.2.188], on Borg's Epic / GB FAQ of 12 Sep 2016: a Tactic card
   *  "must [be] played in a section that contain[s] the appropriate units"; the one-unit fallback only when there are none
   *  on the whole battlefield): Leadership's units are Leaders, so it goes to a section with a Leader of the side, unless
   *  the side has none on the battlefield. New games and upgradable. Before: Leadership could go to any section. */
  static final String LEADERSHIP_SEC = "LEADERSHIP_SEC";
  static boolean hasType(Game g, Flank f, Card c) {
    if (c == Card.LEADERSHIP && g.option(LEADERSHIP_SEC)) {
      boolean any = false;
      for (Piece p : g.own(g.active)) if (p.isLeader() && g.onField(p)) { any = true; if (g.board.flanks(p.hex, g.active).contains(f)) return true; }
      return !any;
    }
    if (g.option(Game.TYPE_SECTIONS) && !Orders.namesType(c)) return true;   // La Grande Manoeuvre prints "-Or- 1 unit of your choice": a unit in square will do
    boolean typed = false; for (Piece p : g.own(g.active)) if (!p.isLeader() && !Orders.tacticType(c, p)) typed = true;
    if (!typed) return true;   // the card names no troop type
    for (Piece p : g.own(g.active)) if (!p.isLeader() && Orders.tacticType(c, p) && g.board.flanks(p.hex, g.active).contains(f)) return true;
    return false;
  }

  /** After the CIC's hand-out: commanders without a card play from their own hands, then halves are chosen. */
  static void afterAssign(Game g) {
    g.gbQueue.clear();
    if (Solo.cdg(g)) {   // CDG: the Corps Commander given no card plays from the Corps display (the third battlefield)
      for (Flank f : Flank.values()) if (!Arrays.asList(g.epicSeat).contains(seat(f))) { g.gbQueue.add(seat(f)); break; }
      next(g); return;
    }
    for (Flank f : Flank.values()) {
      String x = seat(f);
      boolean got = Arrays.asList(g.epicSeat).contains(x);
      if (hand(g, g.active, x).isEmpty()) continue;
      if (!got || first(g)) g.gbQueue.add(x);
    }
    next(g);
  }
  static void next(Game g) {
    while (!g.gbQueue.isEmpty()) {
      String x = g.gbQueue.get(0);
      if (Solo.cdg(g)) {   // CDG: the Fate Die rolled again for the Corps display; a card it allows
        Solo co = g.solo.corps;
        if (co.fateTurn != g.turn) {
          co.fateTurn = g.turn; co.playedSlot = -1; co.forced = null;
          g.epicStage = 5; g.gbSeat = x; g.decision = null;
          g.push(new Solo.FateProc(g.active, false, true)); g.pump(); return;
        }
        List<Card> ok = co.playableCards(g, g.active);
        if (ok.isEmpty()) { g.log("log.gbOwnNone", g.active, Msg.k("seat." + x)); g.gbQueue.remove(0); continue; }
        Decision d = g.dec(Kind.CHOOSE_CARD, g.active, co.forced != null ? "prompt.cdgCorpsForced" : "prompt.cdgCorpsPlay", g.active, Msg.k("seat." + x), co.forced != null ? co.forced : Msg.k("fate." + Solo.FATE[Math.max(0, co.fate)]));
        d.cards.addAll(ok);
        g.epicStage = 5; g.gbSeat = x;
        g.decision = d;
        return;
      }
      boolean got = Arrays.asList(g.epicSeat).contains(x), must = mustPlay(g, g.active, x);   // GB1_FULL_PLAYS: a full hand must play
      Decision d = g.dec(Kind.CHOOSE_CARD, g.active, got ? "prompt.gbOwnInstead" : first(g) && !must ? "prompt.gbOwnMay" : "prompt.gbOwn", g.active, Msg.k("seat." + x));
      d.cards.addAll(hand(g, g.active, x));
      if (got || first(g) && !must) d.canDecline = true;
      List<Card> may = ownMay(g, x, d.cards, d.canDecline); d.cards.clear(); d.cards.addAll(may);
      g.epicStage = 5; g.gbSeat = x;
      g.decision = d;
      return;
    }
    g.gbSeat = null;
    halves(g);
  }
  /** Of a Corps Commander's own cards, those he may play: not one naming pieces his section has none of (TYPE_SECTIONS);
   *  nothing else, and he must play one: any. */
  static List<Card> ownMay(Game g, String seat, List<Card> cards, boolean canDecline) {
    List<Card> l = new ArrayList<>(cards); l.removeIf(c -> typeBarred(g, seat, c));
    return l.isEmpty() && !canDecline ? new ArrayList<>(cards) : l;
  }
  /** A commander's section has none of the pieces card c names while his side has some elsewhere: not his to play (TYPE_SECTIONS). */
  static boolean typeBarred(Game g, String seat, Card c) { return flank(seat) != null && Epic.typeRule(g, c) && !Epic.withType(g, c).contains(flank(seat)); }
  static void ownCard(Game g, Action a) {
    String x = g.gbSeat;
    if (a.type == Action.Type.DECLINE && g.decision.canDecline) { g.gbQueue.remove(0); g.log("log.gbOwnNone", g.active, Msg.k("seat." + x)); next(g); return; }
    if (a.type != Action.Type.CHOOSE_CARD) throw g.err("err.chooseCard");
    Card c = Card.valueOf(a.arg(0));
    List<Card> h = hand(g, g.active, x);
    if (!h.contains(c)) throw g.err("err.cardNotInHand");
    if (!Solo.cdg(g) && typeBarred(g, x, c)) {   // (a hidden card in his hand is not known here: his own computer has checked)
      boolean other = g.decision.canDecline; for (Card o : h) if (!o.isHidden() && !typeBarred(g, x, o)) other = true;
      if (other) throw g.err("err.typeSection", c);
    }
    int before = h.size();
    if (Solo.cdg(g)) { if (!g.decision.cards.contains(c)) throw g.err("err.cdgNotAllowed"); g.solo.corps.played(g, c); int lv = g.solo.corps.level(g, g.active); before = first(g) ? lv : lv - 1; }   // CDG: off its slot; "Equal to Command" is the Corps display's Max Hand Size
    else h.remove(c);
    int i = Arrays.asList(g.epicSeat).indexOf(x);
    if (i >= 0) {   // first edition: played instead of the CIC's card, which is discarded
      boolean held = g.option(PLAYED_ONCE) && g.epicCards[i] == g.played;   // the turn's played card: discarded once, at the end of the turn
      if (!held) g.discard.add(g.epicCards[i]);
      g.log("log.gbReplaces", g.active, Msg.k("seat." + x), g.epicCards[i], c);
      g.epicCards[i] = c; g.epicOwn[i] = true; g.epicCmd[i] = first(g) ? before : before + 1; g.epicSec[i] = flank(x); g.epicHalf[i] = null;
    } else {
      int n = g.epicCards.length;
      g.epicCards = Arrays.copyOf(g.epicCards, n + 1); g.epicCards[n] = c;
      g.epicSec = Arrays.copyOf(g.epicSec, n + 1); g.epicSec[n] = flank(x);
      g.epicSeat = Arrays.copyOf(g.epicSeat, n + 1); g.epicSeat[n] = x;
      g.epicOwn = Arrays.copyOf(g.epicOwn, n + 1); g.epicOwn[n] = true;
      g.epicCmd = Arrays.copyOf(g.epicCmd, n + 1); g.epicCmd[n] = first(g) ? before : before + 1;
      g.epicHalf = Arrays.copyOf(g.epicHalf, n + 1);
      g.log("log.gbOwnPlays", g.active, Msg.k("seat." + x), c);
    }
    if (Epic.onePass(g) && ownNeedsHalf(c)) {   // EPIC_ONEPASS_ALL: the half given with the card (SEC:LEFT his left, SEC:RIGHT his right)
      Flank hf = Epic.secArg(a, 1); int k = i >= 0 ? i : g.epicCards.length - 1;
      int hn = hf == Flank.LEFT ? 0 : hf == Flank.RIGHT ? 1 : -1;
      if (hn >= 0 && halvesFor(g, c, flank(x)).contains(hn)) g.epicHalf[k] = hn;
    }
    g.gbPlayed.add(x);
    g.gbQueue.remove(0);
    next(g);
  }
  /** A Corps Commander's own card whose half he chooses: a Centre Section card or Force March (see {@link #halves}). */
  static boolean ownNeedsHalf(Card c) { return Epic.sectionOf(c) == Flank.CENTER || c == Card.FORCE_MARCH; }

  /** The halves of section f card c may be given: both, but for Force March only one with infantry in it, if either has (TYPE_SECTIONS). */
  static List<Integer> halvesFor(Game g, Card c, Flank f) {
    List<Integer> both = Arrays.asList(0, 1);
    if (c != Card.FORCE_MARCH || f == null || !g.option(Game.TYPE_SECTIONS)) return both;
    TreeSet<Integer> with = new TreeSet<>();
    for (Piece p : g.own(g.active)) if (p.arm() == Types.Arm.INFANTRY && !FlankMarch.marchPiece(p)) with.addAll(g.board.halves(p.hex, g.active, f));
    return with.isEmpty() ? both : new ArrayList<>(with);
  }
  /** Halves: a commander's own Left / Right Section card orders in that half; his own Centre card and any Force March
   *  in a half he chooses ("HALF:0" his left, "HALF:1" his right). */
  static void halves(Game g) {
    for (int i = 0; i < g.epicCards.length; i++) {
      Card c = g.epicCards[i];
      if (g.epicHalf[i] != null) continue;
      Flank s = Epic.sectionOf(c);
      boolean own = g.epicOwn[i];
      if (own && s == Flank.LEFT) { g.epicHalf[i] = 0; continue; }
      if (own && s == Flank.RIGHT) { g.epicHalf[i] = 1; continue; }
      if ((own && s == Flank.CENTER) || c == Card.FORCE_MARCH) {
        List<Integer> hs = halvesFor(g, c, flank(g.epicSeat[i]));
        if (hs.size() == 1) { g.epicHalf[i] = hs.get(0); g.log("log.gbHalf", g.active, Msg.k("seat." + g.epicSeat[i]), c, Msg.k("gb.half." + g.epicHalf[i])); continue; }   // one half has infantry: nothing to ask
        Decision d = g.dec(Kind.ORDER_SECTION, g.active, "prompt.gbHalf", g.active, Msg.k("seat." + g.epicSeat[i]), c);
        d.options.add("HALF:0"); d.options.add("HALF:1");
        g.epicStage = 6; g.epicSecIdx = i; g.gbSeat = g.epicSeat[i];
        g.decision = d;
        return;
      }
      g.epicHalf[i] = -1;   // both halves
    }
    g.gbSeat = null;
    g.epicStage = 0;
    Epic.startCard(g, 0);
  }
  static void halfPick(Game g, Action a) {
    if (a.type != Action.Type.ORDER_SECTION || !g.decision.options.contains(a.arg(0))) throw g.err("err.chooseSection");
    int i = g.epicSecIdx; g.epicHalf[i] = Integer.parseInt(a.arg(0).substring(5));
    g.log("log.gbHalf", g.active, Msg.k("seat." + g.epicSeat[i]), g.epicCards[i], Msg.k("gb.half." + g.epicHalf[i]));
    halves(g);
  }

  // ------------------------------------------------------------------ ordering

  /** The half a card is restricted to, or -1 for both. */
  static int half(Game g) { return g.epicHalf == null || g.epicIdx < 0 || g.epicIdx >= g.epicHalf.length || g.epicHalf[g.epicIdx] == null ? -1 : g.epicHalf[g.epicIdx]; }
  static Flank corps(Game g) { return g.epicSeat == null || g.epicIdx < 0 || g.epicIdx >= g.epicSeat.length ? null : flank(g.epicSeat[g.epicIdx]); }
  static boolean inHalf(Game g, Piece p) {
    Flank f = corps(g); if (f == null) return true;
    if (!g.board.flanks(p.hex, g.active).contains(f)) return false;
    int h = half(g);
    return h < 0 || g.board.halves(p.hex, g.active, f).contains(h);
  }
  /**
   * Can these pieces all be ordered by the current Section card? One-section cards: as many as the card gives that
   * section, anywhere in the commander's section (or his half); multi-section cards: their left orders in his left half,
   * right orders in his right half, centre orders in either.
   */
  static boolean fits(Game g, List<Piece> set) {
    Card c = g.effective; Flank f = corps(g);
    Flank s = Epic.sectionOf(c);
    if (s != null) { int n = c.orders(s); if (n < 0) n = g.command; return set.size() <= n; }
    int[] cap = { c.orders(Flank.LEFT), c.orders(Flank.CENTER), c.orders(Flank.RIGHT) };
    for (int k = 0; k < 3; k++) if (cap[k] < 0) cap[k] = g.command;
    return assign(g, set, 0, cap, f);
  }
  private static boolean assign(Game g, List<Piece> set, int i, int[] cap, Flank f) {
    if (i == set.size()) return true;
    Set<Integer> h = f == null ? new TreeSet<>(Arrays.asList(0, 1)) : g.board.halves(set.get(i).hex, g.active, f);
    List<Integer> slots = new ArrayList<>();
    if (h.contains(0)) slots.add(0);
    if (h.contains(1)) slots.add(2);
    slots.add(1);   // centre orders: either half
    for (int k : slots) {
      if (k == 1 && h.isEmpty()) continue;
      if (cap[k] > 0) { cap[k]--; boolean ok = assign(g, set, i + 1, cap, f); cap[k]++; if (ok) return true; }
    }
    return false;
  }
  /** Orders still free for the current Section card. */
  static int remaining(Game g, List<Piece> used, List<Piece> cand) {
    int n = 0; List<Piece> all = new ArrayList<>(used);
    for (Piece p : cand) { all.add(p); if (fits(g, all)) n++; else all.remove(all.size() - 1); }
    return n;
  }

  // ------------------------------------------------------------------ end of turn

  /** A commander who played a card of his own draws one (before the Courier Rack is refilled); first edition: unused
   *  Corps Command Stars also draw him a Command card. */
  static void endTurnDraws(Game g) {
    if (!Solo.cdg(g)) for (String x : g.gbPlayed) corpsDraw(g, g.active, x, "log.gbDraw");   // (CDG: the Corps display's slot is refilled)
    if (first(g)) for (String x : g.starsUnused) if (flank(x) != null) corpsDraw(g, g.active, x, "log.gbStarsDraw");
  }

  // ------------------------------------------------------------------ Scout (first edition): the second card to a Corps Commander

  static boolean scoutGift(Game g) { return on(g) && first(g); }
  /** The Scout card waiting to be given to a Corps Commander (still the CIC's), or null. */
  static Card giftWaiting(Game g) { for (Game.Proc p : g.procs) if (p instanceof ScoutGiftProc && !((ScoutGiftProc) p).done) return ((ScoutGiftProc) p).card; return null; }
  /** The CIC kept one of the two Scout cards; he gives the other to one of his Corps Commanders, then the turn passes. */
  static final class ScoutGiftProc implements Game.Proc {
    final Card card; boolean done;
    ScoutGiftProc(Card c) { card = c; }
    @Override public Decision run(Game g) {
      if (done) return null;
      List<String> to = new ArrayList<>(); for (Flank f : Flank.values()) if (!corpsFull(g, g.active, seat(f))) to.add("SEAT:" + seat(f));
      if (to.isEmpty()) {   // every Corps Commander at the Community hand limit: the card is discarded
        g.discard.add(card); g.log("log.gbScoutNoRoom", g.active, card); done = true; g.nextTurn(); return null;
      }
      Decision d = g.dec(Kind.RESPOND, g.active, "prompt.gbScoutGive", g.active, card);
      d.options.addAll(to);
      d.cards.add(card);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND || a.arg(0) == null || !a.arg(0).startsWith("SEAT:") || flank(a.arg(0).substring(5)) == null) return false;
      if (corpsFull(g, g.active, a.arg(0).substring(5))) return false;   // (the Community hand limit)
      String x = a.arg(0).substring(5);
      if (g.hh != null && card.isHidden()) g.hh.cmd.handOver(card, HiddenHands.seatOf(g, g.active, x));   // hidden hands: locked to the Corps Commander's seat by the CIC's computer
      hand(g, g.active, x).add(card); g.log("log.gbScoutGive", g.active, Msg.k("seat." + x));
      done = true; g.nextTurn();
      return true;
    }
  }

  // ------------------------------------------------------------------ squares

  /** The card a unit going into square puts on the Square Track: at random from its commander's hand; if he has none,
   *  from the CIC's (who must keep one). Null if neither can. The owner is remembered so the card goes back to him. */
  static Card squareCard(Game g, Piece inf, int slot) {
    if (TwoBoards.four(g)) {   // McGilchrist's four players: from the hand of the player whose board the unit is on
      for (int b : TwoBoards.boards(g.board, inf.hex, inf.side)) { String x = TwoBoards.seatOf(b); List<Card> h = hand(g, inf.side, x); if (!h.isEmpty()) { g.squareOwner.put(inf.side + ":" + slot, x); return h.remove(g.rand(h.size())); } }
      return null;
    }
    List<String> st = new ArrayList<>(); for (Flank f : g.board.flanks(inf.hex, inf.side)) st.add(seat(f));
    for (String x : st) {
      List<Card> h = hand(g, inf.side, x);
      if (!h.isEmpty()) { g.squareOwner.put(inf.side + ":" + slot, x); return h.remove(g.rand(h.size())); }
    }
    List<Card> cic = g.hands.get(inf.side);
    if (cic.size() > 1) { g.squareOwner.put(inf.side + ":" + slot, "CIC"); return cic.remove(g.rand(cic.size())); }
    return null;
  }
  static boolean canSquare(Game g, Piece inf) {
    if (TwoBoards.four(g)) { for (int b : TwoBoards.boards(g.board, inf.hex, inf.side)) if (!hand(g, inf.side, TwoBoards.seatOf(b)).isEmpty()) return true; return false; }
    for (Flank f : g.board.flanks(inf.hex, inf.side)) if (!hand(g, inf.side, seat(f)).isEmpty()) return true;
    return g.hands.get(inf.side).size() > 1;
  }
  /** Back to whoever gave it. */
  static void returnSquare(Game g, Side s, int slot, Card c) {
    String x = g.squareOwner.remove(s + ":" + slot);
    if (x == null || "CIC".equals(x)) g.hands.get(s).add(c); else hand(g, s, x).add(c);
  }
}

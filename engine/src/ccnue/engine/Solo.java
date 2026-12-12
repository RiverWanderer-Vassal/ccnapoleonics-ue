// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Flank;
import ccnue.engine.Board.Hex;
import ccnue.engine.Combat.Roll;
import ccnue.engine.Decision.Kind;
import ccue.engine.Msg;
import ccue.engine.Side;
import java.util.*;

/**
 * Solitaire card systems, chosen in the scenario chooser when one player plays both sides (game options SOLO:PO3 and
 * SOLO:CDG). Game-only: the rules are CCN's (CCA has its own Solo with the same shape; the Card Display design is CCA's,
 * 0.0.8 on).
 *
 * <p><b>Power of Three</b> (Richard Borg, "Commands &amp; Colors Power of Three, Napoleonic Solo Game Play Rules",
 * 2-1-21), with the base game's Command deck:
 * <ul>
 * <li>Each side is dealt three Command cards, unseen until its turn.</li>
 * <li>On its turn a side plays one; at the end of the turn it keeps one of the others and discards the rest, then draws
 *     two (unseen until its next turn). After a Scout it draws three, so it chooses from four next turn.</li>
 * <li>A First Strike or Short Supply in hand is played first, before the turn's Command card. First Strike: one of the
 *     side's units next to an enemy unit strikes it with its First Strike dice, a free strike (no Battle Back); with no
 *     such unit it is discarded with no effect. Short Supply: on an enemy unit or one of the side's own, as the card says.
 *     With both played, the side draws three at the end of the turn.</li>
 * <li>"Equal to command" (Élan, Rally) is the number of Command cards in the scenario's Battle Notes.</li>
 * <li>Squares: at most four; forming one takes no Command card. With two or more of its units in square, a side draws
 *     one card fewer at the end of its turn.</li>
 * </ul>
 * Not yet: the Generals, Marshals &amp; Tacticians decks (their Tactician card rules), EPIC and Grand Battles.
 *
 * <p><b>CDG Solo System</b> (GMT 2022: rules summary by Stuka Joe and Ken Kuhn; the Commands &amp; Colors: Napoleonics
 * playsheet by Chris Crane and the EPIC playsheet by Luc Boyer and Ken Kuhn, Print 'n Play Pack 2, 2023):
 * <ul>
 * <li>Each side's hand is a Card Display of five slots A-E, dealt one card each, face down, alternately from the one deck;
 *     A and B are then turned face up. The side with the larger Command (Max Hand Size: the Battle Notes' cards) has a
 *     second, face-down card in some slots: a difference of 1 in A; 2 in A and D; 3 in A, B and D; 4 or more in A, B, D
 *     and E.</li>
 * <li>Each turn the Fate Die is rolled (A or B; A, B or C; C or the lowest order-count face-up card; C, D or E; D or E;
 *     a face-up Tactic card or the lowest order-count face-up card), the slots it names are turned up, and one of the
 *     cards it allows is played. The played card's slot is refilled face down at the end of the turn. A slot holding two
 *     cards turns both up and either may be played.</li>
 * <li>"Lowest order-count": the Section, Leadership and Take Command cards face up, counting the units each would order
 *     with the battlefield as it is; Leadership counts the side's Leaders on the battlefield.</li>
 * <li>A result that allows no playable card is rolled again; with all five slots face up and nothing playable (only
 *     First Strike), slot A's card is discarded and cards are drawn until a playable one appears; it is played and slot
 *     A is refilled face down.</li>
 * <li>First Strike answers a melee only when face up on the defender's display; its slot is refilled face down.</li>
 * <li>A Scout refills its slot with one card, face up (Raab's banner instead: face down; a Guerrilla counter instead:
 *     face down).</li>
 * <li>Forming a square: the side's Max Hand Size falls by one and a card chosen at random among its face-up cards
 *     (Random Card Selection Chart; among all its cards when none is face up) goes to the Square Track; its slot is
 *     refilled face down. The Command difference is then met by second cards as above. When the square dissolves the Max
 *     Hand Size rises again and the card from the track refills the side's next empty slot instead of a draw. A second
 *     card no longer needed is used for the side's next refill instead of a draw.</li>
 * <li>"Equal to Command" is the side's Max Hand Size.</li>
 * <li>Élan's reshuffle: the face-down cards on both displays go to the discards first, and the empty slots are refilled
 *     face down from the new deck.</li>
 * <li>Scenario notes: Medellín (Exp. 1: the French add a second card to A, B and D as the Spanish lose each of their first
 *     three banners, and no Spanish card is discarded), Vitoria (the first cards by the Fate Die), Krasnoi (the Russian
 *     card lost at random by the chart); Zehdenick as its Battle Notes.</li>
 * </ul>
 */
public final class Solo {
  public enum Mode { PO3, CDG }

  public final Mode mode;
  /** The card each side kept at the end of its last turn (known to it); the rest of its hand is unseen until its turn. */
  public final EnumMap<Side, Card> kept = new EnumMap<>(Side.class);
  /** The turn whose opening cards (First Strike, Short Supply) have been seen to; the keep at the end of the turn. */
  int preTurn = -1, keepTurn = -1;
  /** First Strike and Short Supply cards played before this turn's Command card. */
  int prePlayed;

  Solo(Mode m) { this(m, false); }
  Solo(Mode m, boolean corps) { mode = m; isCorps = corps; }

  /**
   * Grand Battles (the CDG EPIC playsheet's La Grande Battles): each side has two Card Displays, the Commander in Chief's
   * (this one) and the Corps Commanders' (this). The Corps display is one for the three Corps Commanders, sized by the
   * largest Corps Commander hand of the Battle Notes and compared with the other side's Corps display for the variable
   * hand size; its cards are the Corps Commanders' hand ({@link GrandBattle#hand}, one list for the three seats). Each turn
   * the Fate Die is rolled again for it, and the Corps Commander given no card plays one it allows ({@link GrandBattle#next}).
   * Squares change only the Commander in Chief's display.
   */
  public Solo corps;
  /** This is a Corps Commanders' display. */
  public final boolean isCorps;
  /** The card last played from this display (a Scout's slot is refilled face up). */
  Card lastCard;
  /** The cards this display holds: the side's hand, or the Corps Commanders' hand. */
  List<Card> hand(Game g, Side s) { return isCorps ? GrandBattle.hand(g, s, "C") : g.hands.get(s); }
  /** The log line's key: the Corps display has its own for the deal, the Fate Die, the card played and the refills. */
  String lk(String k) { return isCorps && CORPS_KEYS.contains(k) ? k.replace("log.cdg", "log.cdgCorps") : k; }
  static final Set<String> CORPS_KEYS = new HashSet<>(Arrays.asList("log.cdgDeal", "log.cdgFate", "log.cdgPlayedFrom", "log.cdgRefill", "log.cdgRefillUp"));

  /** The solo system the game's options ask for, where it applies (the standard game, the base deck). */
  static Solo of(Game g) {
    if (g.option("SOLO:CDG")) {
      if (TwoBoards.on(g) || (g.players() > 2 && !GrandBattle.on(g))) { g.log("log.cdgNotHere"); return null; }   // Grand Battles with eight seats: two displays a side (the Corps display, dealt with the Corps Commanders' cards)
      return new Solo(Mode.CDG);
    }
    if (!g.option("SOLO:PO3")) return null;
    if (g.board.isEpic() || g.board.isGrand() || g.gmtDeck()) { g.log("log.po3NotHere"); return null; }
    g.log("log.po3Deal");
    return new Solo(Mode.PO3);
  }
  /** Is Power of Three on? */
  static boolean po3(Game g) { return g.solo != null && g.solo.mode == Mode.PO3; }
  /** Is the CDG Solo System on? */
  public static boolean cdg(Game g) { return g != null && g.solo != null && g.solo.mode == Mode.CDG; }

  Solo copy() {
    Solo o = new Solo(mode, isCorps); o.corps = corps == null ? null : corps.copy(); o.lastCard = lastCard; o.kept.putAll(kept); o.preTurn = preTurn; o.keepTurn = keepTurn; o.prePlayed = prePlayed;
    for (Map.Entry<Side, List<List<Slotted>>> e : display.entrySet()) { List<List<Slotted>> d = new ArrayList<>(); for (List<Slotted> sl : e.getValue()) { List<Slotted> c = new ArrayList<>(); for (Slotted x : sl) c.add(x.copy()); d.add(c); } o.display.put(e.getKey(), d); }
    for (Map.Entry<Side, Set<Integer>> e : doubled.entrySet()) o.doubled.put(e.getKey(), new TreeSet<>(e.getValue()));
    for (Map.Entry<Side, List<Card>> e : back.entrySet()) o.back.put(e.getKey(), new ArrayList<>(e.getValue()));
    o.level.putAll(level); o.fate = fate; o.fateSide = fateSide; o.allowed.addAll(allowed); o.fateTurn = fateTurn; o.forced = forced; o.playedSlot = playedSlot;
    o.savedFate.putAll(savedFate); o.medellin = medellin; o.reshuffled = reshuffled; o.extraDrawn = extraDrawn;
    return o;
  }

  // ================================================================== set-up

  /** The opening hand: three cards. */
  int dealSize() { return 3; }
  /** "Equal to command": the scenario's Command cards (Battle Notes), not the cards held. */
  public int level(Game g, Side s) { return mode == Mode.CDG ? level.get(s) : g.scenario.cards.get(s); }

  // ================================================================== a turn

  /** The Command card decision has just been built: First Strike and Short Supply go first; then the rest. */
  void cardDecision(Game g) {
    if (mode == Mode.CDG) { cdgCardDecision(g); return; }
    Side s = g.active;
    if (preTurn != g.turn) {
      preTurn = g.turn; prePlayed = 0;
      kept.remove(s);   // the hand is seen now
      if (g.hands.get(s).contains(Card.FIRST_STRIKE) || g.hands.get(s).contains(Card.SHORT_SUPPLY)) {
        g.push(new PreProc()); g.cardDecisionPending = true; g.decision = null;
        g.pump(); return;
      }
    }
    g.decision.cards.remove(Card.FIRST_STRIKE); g.decision.cards.remove(Card.SHORT_SUPPLY);   // (none left by now)
    if (g.hands.get(s).isEmpty()) { g.log("log.po3NoCard", s); g.decision = null; g.endTurn(); }
  }

  /**
   * The opening cards in turn: each First Strike, then Short Supply. Each is taken from the hand and discarded as it is
   * played; a card that can do nothing is discarded with no effect.
   */
  static final class PreProc implements Game.Proc {
    /** 0 the next card; 1 First Strike: the unit chosen (11 asks the target); 2 the target chosen (the strike made; its
     *  retreat or losses run first); 4 Short Supply: the unit chosen (41 asks the hex); 5 the hex chosen. */
    int stage, unit = -1;
    /** The choice waited for (given again if the game asks while waiting). */
    Decision waiting;
    @Override public Decision run(Game g) {
      Side s = g.active;
      while (true) {
        if (g.phase == Game.Phase.OVER) return null;
        switch (stage) {
          case 0: {
            List<Card> h = g.hands.get(s);
            if (h.contains(Card.FIRST_STRIKE)) {
              h.remove(Card.FIRST_STRIKE); g.discard.add(Card.FIRST_STRIKE); g.solo.prePlayed++;
              Decision d = g.dec(Kind.SELECT_PIECE, s, "prompt.po3FirstStrike", s);
              for (Piece p : g.own(s)) if (!p.isLeader() && strikeTargets(g, p).size() > 0) d.pieces.add(p.id);
              if (d.pieces.isEmpty()) { g.log("log.po3FirstStrikeNone", s); continue; }
              g.log("log.po3FirstStrike", s);
              stage = 1; return waiting = d;
            }
            if (h.contains(Card.SHORT_SUPPLY)) {
              h.remove(Card.SHORT_SUPPLY); g.discard.add(Card.SHORT_SUPPLY); g.solo.prePlayed++;
              Decision d = g.dec(Kind.SELECT_PIECE, s, "prompt.po3ShortSupply", s);
              boolean upd = g.updatedFace("SHORT_SUPPLY");
              for (Piece p : g.pieces) if (g.onField(p) && !p.isLeader() && !Game.isGarrison(p) && !p.inSquare() && !Orders.shortSupplyHexes(g, p).isEmpty()
                  && !(upd && p.side != s && g.leaderAt(p.hex) != null && g.leaderAt(p.hex).side == p.side) && !g.shortSupplyBarred(s, p)) d.pieces.add(p.id);
              if (d.pieces.isEmpty()) { g.log("log.po3ShortSupplyNone", s); continue; }
              g.log("log.po3ShortSupply", s);
              stage = 4; return waiting = d;
            }
            waiting = null;
            return null;   // on to the turn's Command card
          }
          case 11: {
            Piece u = g.piece(unit);
            Decision t = g.dec(Kind.SELECT_HEX, s, "prompt.po3FirstStrikeTarget", Msg.p(u));
            t.hexes.addAll(strikeTargets(g, u)); t.pieces.add(u.id);
            stage = 2; return waiting = t;
          }
          case 3: stage = 0; continue;   // the strike's retreat, losses and checks are done
          case 41: {
            Piece p = g.piece(unit);
            Decision t = g.dec(Kind.SELECT_HEX, s, "prompt.shortSupplyHex", p.side, Msg.p(p), p.hex);
            t.hexes.addAll(Orders.shortSupplyHexes(g, p)); t.pieces.add(p.id);
            stage = 5; return waiting = t;
          }
          default: return waiting;   // waiting for a choice
        }
      }
    }
    @Override public boolean accept(Game g, Action a) {
      Decision d = waiting;
      if (d == null) return false;
      switch (stage) {
        case 1: case 4:
          if (a.type != Action.Type.SELECT_PIECE || !d.pieces.contains(a.intArg(0))) return false;
          unit = a.intArg(0); stage = stage == 1 ? 11 : 41; waiting = null; return true;
        case 2: {
          if (a.type != Action.Type.SELECT_HEX) return false;
          Hex h = Board.parse(a.arg(0));
          if (!d.hexes.contains(h)) return false;
          stage = 3; waiting = null; strike(g, g.piece(unit), g.unitAt(h));
          return true;
        }
        case 5: {
          if (a.type != Action.Type.SELECT_HEX) return false;
          Hex h = Board.parse(a.arg(0));
          if (!d.hexes.contains(h)) return false;
          Piece p = g.piece(unit), l = g.leaderAt(p.hex);
          p.hex = h; if (l != null && l.side == p.side) l.hex = h;
          p.shortSupplied = true;
          g.log("log.shortSupplied", Msg.p(p), h);
          g.refreshObjectives();
          stage = 0; waiting = null; return true;
        }
        default: return false;
      }
    }
    @Override public Game.Proc rebind(Game g) { PreProc p = new PreProc(); p.stage = stage; p.unit = unit; p.waiting = waiting; return p; }
  }

  /** The enemy units a unit may strike: next to it, with First Strike dice against them. */
  static List<Hex> strikeTargets(Game g, Piece u) {
    List<Hex> l = new ArrayList<>();
    for (Hex n : g.board.neighbours(u.hex)) {
      Piece e = g.unitAt(n);
      if (e != null && e.side != u.side && Combat.dice(g, u, u.hex, n, true, false, null) > 0) l.add(n);
    }
    return l;
  }

  /** The free strike: the unit's First Strike dice (as when it strikes first in a melee), no Battle Back. */
  static void strike(Game g, Piece u, Piece e) {
    int n = Combat.dice(g, u, u.hex, e.hex, true, false, null);
    g.battleRollStart = g.rolls.size();
    List<Types.Face> f = g.rollDice(n);
    int hits = Combat.countHits(f, SpecialRules.hitArm(g, e), true, u.type.sabreHits());
    int flags = Combat.count(f, Types.Face.FLAG);
    g.attackFrom = u.hex;
    Roll r = new Roll(u.side, Msg.of("roll.po3Strike", Msg.p(u)), f, e.id); r.hitFaces = Combat.hitFaces(SpecialRules.hitArm(g, e), true, u.type.sabreHits()); Combat.addRoll(g, r);
    r.result = Msg.of("res.hitsFlags", hits, flags);
    g.log("log.po3Strikes", Msg.p(u), Msg.p(e), n, Msg.dice(f), hits, flags);
    Combat.resolveOnUnit(g, e, hits, flags, u.side, false);
  }

  // ================================================================== the end of the turn

  /** The keep is due: more than one card left in hand. */
  boolean needsKeep(Game g) { return mode == Mode.PO3 && keepTurn != g.turn && g.hands.get(g.active).size() > 1; }
  void askKeep(Game g) {
    Decision d = g.dec(Kind.CHOOSE_CARD, g.active, "prompt.po3Keep", g.active);
    for (Card c : g.hands.get(g.active)) if (!d.cards.contains(c)) d.cards.add(c);
    g.decision = d;
  }
  /** CHOOSE_CARD at the keep: that card stays, the rest are discarded; the turn ends as before. */
  void acceptKeep(Game g, Action a) {
    g.need(a.type == Action.Type.CHOOSE_CARD, "err.notLegalNow");
    Card k = Card.valueOf(a.arg(0));
    List<Card> h = g.hands.get(g.active);
    g.need(h.contains(k), "err.cardNotInHand");
    List<Card> rest = new ArrayList<>(h); rest.remove(k);
    g.discard.addAll(rest); h.clear(); h.add(k);
    keepTurn = g.turn; kept.put(g.active, k);
    g.log("log.po3Kept", g.active, rest.size());
    g.endTurn();
  }
  /** Before the draws: a single card left is the one kept. */
  void keepLast(Game g) {
    keepTurn = g.turn;
    if (mode != Mode.PO3) return;
    List<Card> h = g.hands.get(g.active);
    if (h.size() == 1) kept.put(g.active, h.get(0)); else kept.remove(g.active);
  }
  /** The draws: two (three after a Scout, or after both First Strike and Short Supply); one fewer with two or more
   *  squares. The new cards are unseen until the side's next turn. */
  void draw(Game g, boolean scout) {
    Side s = g.active;
    int n = 2;
    if (scout || prePlayed >= 2) n = 3;
    if (scout && prePlayed >= 2) n = 4;
    if (squares(g, s) >= 2) n--;
    int got = 0;
    for (int i = 0; i < n && g.cardsLeft(); i++) { g.hands.get(s).add(g.drawCard()); got++; }
    g.log("log.po3Draw", s, got);
  }
  /** Units of the side in square (Square markers, not Battalion Mass counters). */
  static int squares(Game g, Side s) { int n = 0; for (Piece p : g.pieces) if (p.side == s && !p.gone && p.squareSlot > 0 && p.squareSlot < 100) n++; return n; }

  // ================================================================== CDG Solo System

  public static final String[] FATE = { "AB", "ABC", "C", "CDE", "DE", "T" };
  public static final String SLOTS = "ABCDE";

  /** A card on a CDG display, face up or down. */
  public static final class Slotted {
    public final Card card; public boolean up;
    Slotted(Card c, boolean up) { card = c; this.up = up; }
    Slotted copy() { return new Slotted(card, up); }
  }
  /** Each side's five slots (A-E); a slot may hold a second card for a larger Command. */
  public final EnumMap<Side, List<List<Slotted>>> display = new EnumMap<>(Side.class);
  /** The slots that hold a second card for the present Command difference. */
  public final EnumMap<Side, Set<Integer>> doubled = new EnumMap<>(Side.class);
  /** Each side's Max Hand Size (its Command): "equal to Command", and the difference the second cards stand for. */
  public final EnumMap<Side, Integer> level = new EnumMap<>(Side.class);
  /** Cards back from the Square Track: they refill the side's next empty slots instead of draws. */
  final EnumMap<Side, List<Card>> back = new EnumMap<>(Side.class);
  /** This turn's Fate Die face (index into FATE), or -1; the side it was rolled for; the turn it was rolled in. */
  public int fate = -1; public Side fateSide; int fateTurn = -1;
  /** The slots the Fate result allows. */
  public final Set<Integer> allowed = new TreeSet<>();
  /** The forced play when the whole display is face up and nothing can be played. */
  public Card forced;
  /** The slot the turn's card came from (-1 none). */
  int playedSlot = -1;
  /** Vitoria: a side's first turn uses the Fate result rolled before the battle (no first card was chosen). */
  final EnumMap<Side, Integer> savedFate = new EnumMap<>(Side.class);
  /** Medellín (playsheet note): the Spanish banners lost so far that gave the French a second card. */
  int medellin;

  /** The cards on a side's display, A to E (a slot's cards in order): the engine's hand. */
  List<Slotted> flat(Side s) { List<Slotted> l = new ArrayList<>(); List<List<Slotted>> d = display.get(s); if (d != null) for (List<Slotted> sl : d) l.addAll(sl); return l; }
  Slotted at(Side s, int index) { List<Slotted> l = flat(s); return index >= 0 && index < l.size() ? l.get(index) : null; }
  /** The slot (0-4) of the card at this place in the hand, or -1. */
  public int slotOf(Side s, int index) {
    List<List<Slotted>> d = display.get(s); if (d == null) return -1;
    int k = 0; for (int i = 0; i < 5; i++) { k += d.get(i).size(); if (index < k) return i; }
    return -1;
  }
  public int faceUpCount(Side s) { int n = 0; for (Slotted c : flat(s)) if (c.up) n++; return n; }
  public int faceDownCount(Side s) { int n = 0; for (Slotted c : flat(s)) if (!c.up) n++; return n; }
  int want(Side s, int slot) { return doubled.get(s).contains(slot) ? 2 : 1; }
  /** The hand lists mirror the displays. */
  void sync(Game g) {
    for (Side s : Side.values()) { List<Card> h = hand(g, s); h.clear(); for (Slotted c : flat(s)) h.add(c.card); }
  }

  /** The variable hand size table: the slots that take a second card for a Command difference. */
  static int[] extraSlots(int diff) {
    switch (Math.min(diff, 4)) {
      case 1: return new int[] { 0 };
      case 2: return new int[] { 0, 3 };
      case 3: return new int[] { 0, 1, 3 };
      case 4: return new int[] { 0, 1, 3, 4 };
      default: return new int[0];
    }
  }

  /** The deal: five slots each, one card at a time alternately, the second cards for the Command difference, then A and B
   *  turned face up. */
  void deal(Game g) {
    EnumMap<Side, Integer> lv = new EnumMap<>(Side.class); for (Side s : Side.values()) lv.put(s, g.scenario.cards.get(s));
    deal(g, lv);
  }
  /** Grand Battles: the Corps Commanders' displays, each side's Max Hand Size its largest Corps Commander hand. */
  void dealCorps(Game g) {
    EnumMap<Side, Integer> lv = new EnumMap<>(Side.class);
    for (Side s : Side.values()) { int m = 0; for (Flank f : Flank.values()) m = Math.max(m, GrandBattle.notes(g, s, f).getOrDefault("cards", 0)); lv.put(s, m); }
    corps = new Solo(Mode.CDG, true);
    corps.deal(g, lv);
  }
  private void deal(Game g, EnumMap<Side, Integer> lv) {
    for (Side s : Side.values()) {
      level.put(s, lv.get(s)); back.put(s, new ArrayList<>()); doubled.put(s, new TreeSet<>());
      List<List<Slotted>> d = new ArrayList<>(); for (int i = 0; i < 5; i++) d.add(new ArrayList<>()); display.put(s, d);
      hand(g, s).clear();
    }
    Side first = g.scenario.first != null ? g.scenario.first : Side.TOP;
    for (int i = 0; i < 5; i++) for (Side s : new Side[] { first, first.other() }) display.get(s).get(i).add(new Slotted(g.drawCard(), false));
    int diff = level.get(Side.TOP) - level.get(Side.BOTTOM);
    Side big = diff > 0 ? Side.TOP : Side.BOTTOM;
    for (int slot : extraSlots(Math.abs(diff))) { doubled.get(big).add(slot); display.get(big).get(slot).add(new Slotted(g.drawCard(), false)); }
    for (Side s : Side.values()) for (int slot = 0; slot < 2; slot++) display.get(s).get(slot).get(0).up = true;
    sync(g);
    g.log(lk("log.cdgDeal"), Side.TOP, level.get(Side.TOP), Side.BOTTOM, level.get(Side.BOTTOM));
  }

  /**
   * After every action (and after the deal's special rules): a card some other rule took from a hand or put in it is
   * taken off or put on the display. Cards taken lower the Max Hand Size; cards added raise it, filling the second card
   * slots the new difference opens first, then the empty slots, face down.
   */
  void reconcile(Game g) {
    if (mode != Mode.CDG || display.isEmpty()) return;
    afterReshuffle(g);
    for (Side s : Side.values()) {
      List<Card> h = new ArrayList<>(g.hands.get(s));
      List<Card> on = new ArrayList<>(); for (Slotted c : flat(s)) on.add(c.card);
      List<Card> extra = new ArrayList<>(h); for (Card c : on) extra.remove(c);
      List<Card> gone = new ArrayList<>(on); for (Card c : h) gone.remove(c);
      if (extra.isEmpty() && gone.isEmpty()) continue;
      for (Card c : gone) takeOff(s, c);
      int delta = extra.size() - gone.size();
      if (delta != 0) levelChanged(g, s, Math.max(0, level.get(s) + delta), extra);
      List<List<Slotted>> d = display.get(s);
      for (Card c : extra) {   // into an empty place, else a second card in A
        int at = -1; for (int i = 0; i < 5 && at < 0; i++) if (d.get(i).size() < want(s, i)) at = i;
        d.get(at < 0 ? 0 : at).add(new Slotted(c, false));
      }
      g.log("log.cdgAdjusted", s, level.get(s));
    }
    sync(g);
  }
  /** A card taken off the display by another rule: a face-down copy first. */
  private void takeOff(Side s, Card c) {
    for (boolean up : new boolean[] { false, true })
      for (List<Slotted> sl : display.get(s)) for (Iterator<Slotted> it = sl.iterator(); it.hasNext(); ) { Slotted x = it.next(); if (x.card == c && x.up == up) { it.remove(); return; } }
  }

  /** The side's Max Hand Size changes: the second cards follow the new difference. A slot that newly takes a second card
   *  gets one at once (from supply first, then the deck), face down; a second card no longer needed stays until the
   *  side's next refill uses it. */
  void levelChanged(Game g, Side s, int newLevel, List<Card> supply) {
    level.put(s, newLevel);
    int diff = level.get(Side.TOP) - level.get(Side.BOTTOM);
    for (Side x : Side.values()) {
      int dx = x == Side.TOP ? diff : -diff;
      Set<Integer> want = new TreeSet<>(); for (int i : extraSlots(Math.max(0, dx))) want.add(i); want.addAll(noteSlots(g, x));
      for (int i : want) if (!doubled.get(x).contains(i)) {
        List<Slotted> sl = display.get(x).get(i);
        if (sl.size() < 2) {
          Card c = !back.get(x).isEmpty() ? back.get(x).remove(0) : x == s && supply != null && !supply.isEmpty() ? supply.remove(0) : g.cardsLeft() ? g.drawCard() : null;
          if (c != null) { sl.add(new Slotted(c, false)); g.log("log.cdgSecondCard", x, String.valueOf(SLOTS.charAt(i))); }
        }
      }
      doubled.put(x, want);
    }
    sync(g);
  }

  /** End of the turn (and after a square's or a lost card's slot): every empty place is filled, the active side's played
   *  slot face up after a Scout. Each comes from a card back from the Square Track, else a second card no longer needed,
   *  else the deck. */
  void refill(Game g, boolean scoutUp) {
    for (Side s : new Side[] { g.active, g.active.other() }) {
      List<List<Slotted>> d = display.get(s);
      int got = 0;
      for (int i = 0; i < 5; i++) {
        while (d.get(i).size() < want(s, i)) {
          Slotted c = null;
          if (!back.get(s).isEmpty()) c = new Slotted(back.get(s).remove(0), false);
          else for (int j = 0; j < 5 && c == null; j++) if (j != i && d.get(j).size() > want(s, j)) c = d.get(j).remove(d.get(j).size() - 1);   // a second card no longer needed (as it lay)
          if (c == null) { if (!g.cardsLeft()) { g.log("log.noCardsLeft"); break; } c = new Slotted(g.drawCard(), false); }
          if (scoutUp && s == g.active && i == playedSlot) { c.up = true; g.shown(); }
          d.get(i).add(c); got++;
        }
      }
      if (got > 0) g.log(lk(scoutUp && s == g.active ? "log.cdgRefillUp" : "log.cdgRefill"), s, got);
    }
    playedSlot = -1;
    sync(g);
    if (corps != null) corps.refill(g, scoutUp && corps.lastCard != null && corps.lastCard.isScout());   // Grand Battles: the Corps display too
    lastCard = null;
    afterReshuffle(g);
  }

  // ------------------------------------------------------------------ the turn

  /** The Command card decision has just been built: roll the Fate Die (once a turn), then offer what it allows. */
  void cdgCardDecision(Game g) {
    Side s = g.active;
    reconcile(g);
    Card fc = g.firstCard.get(s);
    if (fc != null && g.hands.get(s).contains(fc)) { fate = -1; fateSide = s; allowed.clear(); fateTurn = g.turn; return; }   // Vitoria: the card chosen by the Fate Die before the battle
    if (fateTurn != g.turn) {
      fateTurn = g.turn; playedSlot = -1; forced = null;
      Integer sv = savedFate.remove(s);
      if (sv != null) { fate = sv; fateSide = s; face(g, s, fate, false); g.log("log.cdgFateKept", s, Msg.k("fate." + FATE[fate])); }
      else { g.push(new FateProc(s, false)); g.cardDecisionPending = true; g.decision = null; g.pump(); return; }
    }
    List<Card> ok = playableCards(g, s);
    if (forced != null) { ok.clear(); ok.add(forced); }
    List<Card> keep = new ArrayList<>(Epic.playableHand(g, ok));   // EPIC: of the cards allowed, one with a rack partner in another section when one has
    g.decision = g.dec(Kind.PLAY_CARD, s, forced != null ? "prompt.cdgForced" : "prompt.cdgPlay", s, forced != null ? forced : Msg.k("fate." + FATE[Math.max(0, fate)]));
    g.decision.cards.addAll(keep);
  }

  /** Turn up the named slots and set what the face allows (T: the player turns cards up until two are). Returns the
   *  face-down cards still to turn for T. */
  int face(Game g, Side s, int f, boolean flip) {
    allowed.clear();
    int[] sl;
    switch (FATE[f]) {
      case "AB": sl = new int[] { 0, 1 }; break;
      case "ABC": sl = new int[] { 0, 1, 2 }; break;
      case "C": sl = new int[] { 2 }; break;
      case "CDE": sl = new int[] { 2, 3, 4 }; break;
      case "DE": sl = new int[] { 3, 4 }; break;
      default: sl = new int[0];
    }
    for (int i : sl) { allowed.add(i); for (Slotted c : display.get(s).get(i)) { if (!c.up) g.shown(); c.up = true; } }
    if (!FATE[f].equals("T")) return 0;
    return Math.min(Math.max(0, 2 - faceUpCount(s)), faceDownCount(s));
  }

  /** The Fate Die roll for side s (its turn, or before the battle at Vitoria), with the T result's turning up and the
   *  rerolls; ends with the cards it allows (or the forced play). */
  static final class FateProc implements Game.Proc {
    final Side side; final boolean vitoria;
    /** Grand Battles: the roll for the Corps Commanders' display; when it is settled the Corps Commander plays
     *  ({@link GrandBattle#next}). */
    final boolean corps; boolean cont;
    int flips; boolean done; Decision waiting;
    FateProc(Side s, boolean v) { this(s, v, false); }
    FateProc(Side s, boolean v, boolean corps) { side = s; vitoria = v; this.corps = corps; }
    Solo so(Game g) { return corps ? g.solo.corps : g.solo; }
    @Override public Decision run(Game g) {
      if (done) { if (corps && !cont) { cont = true; GrandBattle.next(g); } return null; }
      if (waiting != null) return waiting;
      Solo so = so(g);
      for (int guard = 0; guard < 60; guard++) {
        so.fate = g.rand(6); so.fateSide = side;
        g.log(so.lk("log.cdgFate"), side, Msg.k("fate." + FATE[so.fate]));
        flips = so.face(g, side, so.fate, true);
        so.sync(g);
        if (flips > 0 && vitoria && g.option(CDG_VIT_AUTO)) autoFlip(g);   // Vitoria (Mark, 29 Nov 2026): the module decides for both sides
        if (flips > 0) return waiting = ask(g);
        if (settle(g)) return run(g);
      }
      done = true; return run(g);
    }
    /** Vitoria's first cards: the Tactic result's cards turned up by the module, A to E. */
    void autoFlip(Game g) {
      Solo so = so(g);
      for (int i = 0; i < 5 && flips > 0; i++) for (Slotted c : so.display.get(side).get(i)) if (!c.up && flips > 0) {
        c.up = true; g.shown(); flips--; g.log("log.cdgTurnedUp", side, String.valueOf(SLOTS.charAt(i)), c.card);
      }
      so.sync(g);
    }
    Decision ask(Game g) {
      Decision d = g.dec(Kind.RESPOND, side, "prompt.cdgFlip", side, flips);
      List<List<Slotted>> dd = so(g).display.get(side);
      for (int i = 0; i < 5; i++) for (Slotted c : dd.get(i)) if (!c.up) { d.options.add("CDG_FLIP:" + SLOTS.charAt(i)); break; }
      return d;
    }
    /** After the roll (and any turning up): playable, forced, or roll again. True when done. */
    boolean settle(Game g) {
      Solo so = so(g);
      if (!so.playableCards(g, side).isEmpty()) { done = true; return true; }
      if (so.faceDownCount(side) == 0 && !so.anyUsable(side)) { so.forcedDraw(g, side); done = true; return true; }
      g.log("log.cdgReroll", side);
      return false;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || waiting == null || a.type != Action.Type.RESPOND || !waiting.options.contains(a.arg(0))) return false;
      Solo so = so(g); int slot = SLOTS.indexOf(a.arg(0).substring(9));
      Slotted turned = null;
      for (Slotted c : so.display.get(side).get(slot)) if (!c.up) { c.up = true; g.shown(); turned = c; break; }
      flips--; so.sync(g);
      g.log("log.cdgTurnedUp", side, String.valueOf(SLOTS.charAt(slot)), turned.card);
      waiting = null;
      if (flips > 0 && so.faceDownCount(side) > 0) { waiting = ask(g); return true; }
      settle(g);   // not done: run rolls again
      return true;
    }
    @Override public Game.Proc rebind(Game g) { FateProc p = new FateProc(side, vitoria, corps); p.cont = cont; p.flips = flips; p.done = done; p.waiting = waiting; return p; }
  }

  /** Five face-up cards and none playable: slot A's card is discarded and cards drawn until a playable one shows; it is
   *  the turn's card, and slot A is refilled at the end of the turn. */
  void forcedDraw(Game g, Side s) {
    List<Slotted> a = display.get(s).get(0);
    if (!a.isEmpty()) { Slotted gone = a.remove(0); g.discard.add(gone.card); g.log("log.cdgForcedOut", s, gone.card); }
    Card c = null;
    for (int guard = 0; guard < 200 && g.cardsLeft(); guard++) { c = g.drawCard(); if (usable(c)) break; g.discard.add(c); g.log("log.cdgDrawnOut", c); c = null; }
    if (c == null) { sync(g); return; }
    a.add(0, new Slotted(c, true));
    forced = c; allowed.clear(); allowed.add(0);
    sync(g);
    g.log("log.cdgForced", s, c);
  }

  /** First Strike orders nothing on one's own turn: it answers a melee. */
  static boolean usable(Card c) { return c != Card.FIRST_STRIKE; }
  boolean anyUsable(Side s) { for (Slotted c : flat(s)) if (usable(c.card)) return true; return false; }
  /** The playsheet's order-count cards: Section, Leadership and Take Command. */
  static boolean orderCard(Card c) { return c.section || c == Card.LEADERSHIP || c.isTakeCommand(); }
  static boolean tactic(Card c) { return !orderCard(c); }

  /** The cards side s may play now, as the Fate result allows. */
  public List<Card> playableCards(Game g, Side s) {
    List<Card> out = new ArrayList<>();
    if (forced != null && s == fateSide) { out.add(forced); return out; }
    if (fate < 0 || s != fateSide) return out;
    List<List<Slotted>> d = display.get(s);
    String f = FATE[fate];
    for (int i : allowed) for (Slotted c : d.get(i)) if (c.up && usable(c.card) && !out.contains(c.card)) out.add(c.card);
    if (f.equals("C") || f.equals("T")) {   // ... or the lowest order-count face-up card (A, B, D, E for C; the whole display for T)
      List<Card> cand = new ArrayList<>();
      for (int i = 0; i < 5; i++) { if (f.equals("C") && i == 2) continue; for (Slotted c : d.get(i)) if (c.up && orderCard(c.card)) cand.add(c.card); }
      int low = Integer.MAX_VALUE; for (Card c : cand) low = Math.min(low, orderCount(g, s, c));
      for (Card c : cand) if (orderCount(g, s, c) == low && !out.contains(c)) out.add(c);
      if (f.equals("T")) for (Slotted c : flat(s)) if (c.up && tactic(c.card) && usable(c.card) && !out.contains(c.card)) out.add(c.card);
    }
    return out;
  }

  /** The playsheet's order count: the units the card would order with the battlefield as it is now. */
  public int orderCount(Game g, Side s, Card c) {
    List<Piece> units = new ArrayList<>(); for (Piece p : g.own(s)) if (!p.isLeader()) units.add(p);
    if (c == Card.LEADERSHIP) { int n = 0; for (Piece p : g.own(s)) if (p.isLeader()) n++; return n; }   // the side's Leaders on the battlefield
    if (c.isTakeCommand()) {   // a Leader (in the card's section) with the units of up to 3 linked hexes, or 1 unit
      int best = units.isEmpty() ? 0 : 1;
      for (Piece l : g.own(s)) {
        if (!l.isLeader() || (c.takeCommandFlank() != null && !g.board.flanks(l.hex, s).contains(c.takeCommandFlank()))) continue;
        Set<Hex> seen = new HashSet<>(); Deque<Hex> q = new ArrayDeque<>(); q.add(l.hex); seen.add(l.hex); int n = 0;
        Piece u0 = g.unitAt(l.hex); if (u0 != null && u0.side == s) n++;
        int linked = 0;
        while (!q.isEmpty() && linked < 3) { Hex h = q.poll(); for (Hex nb : g.board.neighbours(h)) { if (linked >= 3 || !seen.add(nb)) continue; Piece u = g.unitAt(nb); if (u != null && u.side == s) { linked++; q.add(nb); } } }
        best = Math.max(best, n + linked);
      }
      return best;
    }
    int[] cap = new int[3];
    for (Flank f : Flank.values()) { int k = c.orders(f); cap[f.ordinal()] = k < 0 ? level.get(s) : k; }
    List<EnumSet<Flank>> need = new ArrayList<>();
    for (Piece p : units) need.add(g.board.flanks(p.hex, s));
    need.sort(Comparator.comparingInt(EnumSet::size));   // units in one section first, then those on a dotted line
    int n = 0;
    for (EnumSet<Flank> fs : need) for (Flank f : fs) if (cap[f.ordinal()] > 0) { cap[f.ordinal()]--; n++; break; }
    return n;
  }

  /** PLAY_CARD: the card comes off the display, from a slot the Fate result allows if it is there. */
  void played(Game g, Card c) {
    Side s = g.active; List<List<Slotted>> d = display.get(s);
    int slot = -1;
    if (forced == c) slot = 0;
    for (int i : allowed) if (slot < 0) for (Slotted x : d.get(i)) if (x.up && x.card == c) { slot = i; break; }
    for (int i = 0; i < 5 && slot < 0; i++) for (Slotted x : d.get(i)) if (x.up && x.card == c) { slot = i; break; }
    for (int i = 0; i < 5 && slot < 0; i++) for (Slotted x : d.get(i)) if (x.card == c) { slot = i; break; }
    g.need(slot >= 0, "err.cardNotInHand");
    boolean taken = false;
    for (boolean up : new boolean[] { true, false }) for (Iterator<Slotted> it = d.get(slot).iterator(); !taken && it.hasNext(); ) { Slotted x = it.next(); if (x.card == c && x.up == up) { it.remove(); taken = true; } }
    playedSlot = slot; forced = null; lastCard = c;
    g.log(lk("log.cdgPlayedFrom"), s, String.valueOf(SLOTS.charAt(slot)));
    sync(g);
  }

  // ------------------------------------------------------------------ First Strike, squares, cards lost

  /** The defender's face-up First Strike, {slot, index}, or null. */
  public int[] faceUpFs(Side s) {
    List<List<Slotted>> d = display.get(s); if (d == null) return null;
    for (int i = 0; i < 5; i++) for (int j = 0; j < d.get(i).size(); j++) if (d.get(i).get(j).up && d.get(i).get(j).card == Card.FIRST_STRIKE) return new int[] { i, j };
    return null;
  }
  /** The defender plays its face-up First Strike: off the display, its slot refilled face down at the end of the turn. */
  void removeFs(Game g, Side s) {
    int[] at = faceUpFs(s); if (at == null) return;
    display.get(s).get(at[0]).remove(at[1]);
    sync(g);
  }

  /** The Random Card Selection Chart: one of the side's face-up cards at random (a slot by a die, then a card in it by
   *  another), or of all its cards when none is face up. Taken off the display; null if it has none. */
  Card takeRandom(Game g, Side s) {
    List<List<Slotted>> d = display.get(s);
    List<Integer> slots = new ArrayList<>();
    for (int i = 0; i < 5; i++) for (Slotted c : d.get(i)) if (c.up) { slots.add(i); break; }
    boolean upOnly = !slots.isEmpty();
    if (!upOnly) for (int i = 0; i < 5; i++) if (!d.get(i).isEmpty()) slots.add(i);
    if (slots.isEmpty()) return null;
    int slot = slots.get(slots.size() == 1 ? 0 : g.rand(slots.size()));
    List<Slotted> sl = d.get(slot), pick = new ArrayList<>();
    for (Slotted c : sl) if (c.up || !upOnly) pick.add(c);
    if (pick.size() > 1 || sl.size() > 1) { pick.clear(); pick.addAll(sl); }   // "more than one card in the slot: another roll"
    Slotted c = pick.get(pick.size() == 1 ? 0 : g.rand(pick.size()));
    sl.remove(c);
    g.log("log.cdgRandomCard", s, String.valueOf(SLOTS.charAt(slot)), c.card);
    return c.card;
  }
  /** Its slot refilled at once, face down. */
  private void refillNow(Game g, Side s) {
    List<List<Slotted>> d = display.get(s);
    for (int i = 0; i < 5; i++) while (d.get(i).size() < want(s, i) && (!back.get(s).isEmpty() || g.cardsLeft())) d.get(i).add(new Slotted(!back.get(s).isEmpty() ? back.get(s).remove(0) : g.drawCard(), false));
  }

  /** A unit of side s forms a square: the Max Hand Size falls by one; a random card goes to the Square Track. */
  Card squareCard(Game g, Side s) {
    Card c = takeRandom(g, s);
    refillNow(g, s);
    levelChanged(g, s, Math.max(0, level.get(s) - 1), null);
    g.log("log.cdgSquare", s, level.get(s));
    return c;
  }
  /** The square dissolves: the Max Hand Size rises again; its card refills the next empty slot instead of a draw. */
  void squareBack(Game g, Side s, Card c) {
    if (c != null) back.get(s).add(c);
    levelChanged(g, s, level.get(s) + 1, null);
    g.log("log.cdgSquareBack", s, level.get(s));
  }
  /** A card lost at random (Krasnoi, a hand loss): the chart picks it; the Max Hand Size falls by one. */
  Card loseRandom(Game g, Side s) {
    Card c = takeRandom(g, s);
    if (c == null) return null;
    g.discard.add(c);
    refillNow(g, s);
    levelChanged(g, s, Math.max(0, level.get(s) - 1), null);
    return c;
  }
  /** Medellín (S106, the playsheet's note): for each of the Spanish side's first three banners lost no card is discarded;
   *  the French side adds a second card to A, B and D in turn. The Spanish Max Hand Size still falls. */
  boolean medellinLoss(Game g, Side lo) {
    if (!"S106".equals(g.scenario.code)) return false;
    if (medellin >= 3) return true;
    int slot = MEDELLIN[medellin++];
    Side fr = lo.other();
    if (!doubled.get(fr).contains(slot)) {
      doubled.get(fr).add(slot);
      if (display.get(fr).get(slot).size() < 2 && g.cardsLeft()) display.get(fr).get(slot).add(new Slotted(g.drawCard(), false));
    }
    sync(g);
    g.log("log.cdgMedellin", fr, String.valueOf(SLOTS.charAt(slot)));
    return true;
  }
  static final int[] MEDELLIN = { 0, 1, 3 };
  /** Second cards a scenario note adds beside the Command difference's (Medellín's French: A, B, D in turn). */
  Set<Integer> noteSlots(Game g, Side s) {
    Set<Integer> r = new TreeSet<>();
    if (medellin > 0 && "S106".equals(g.scenario.code) && s == g.scenario.first.other()) for (int i = 0; i < medellin; i++) r.add(MEDELLIN[i]);
    return r;
  }

  /** A card discarded and redrawn in place (BH04 Blücher's slow start): the new card takes its slot, face up or down as it lay. */
  void replace(Game g, Side s, Card c) {
    for (List<Slotted> sl : display.get(s)) for (int i = 0; i < sl.size(); i++) if (sl.get(i).card == c) {
      if (!g.cardsLeft()) { g.log("log.noCardsLeft"); return; }
      g.discard.add(c); sl.set(i, new Slotted(g.drawCard(), sl.get(i).up)); sync(g); return;
    }
  }
  /** Élan's reshuffle: the face-down cards on both displays go to the discards first; after the shuffle the empty places
   *  are filled face down. */
  void reshuffleFaceDown(Game g) {
    int n = dropFaceDown(g);
    if (corps != null) n += corps.dropFaceDown(g);   // Grand Battles: both displays ("the associated Card Display(s)")
    g.log("log.cdgReshuffle", n);
  }
  private int dropFaceDown(Game g) {
    int n = 0;
    for (Side s : Side.values()) for (List<Slotted> sl : display.get(s)) for (Iterator<Slotted> it = sl.iterator(); it.hasNext(); ) { Slotted c = it.next(); if (!c.up) { g.discard.add(c.card); it.remove(); n++; } }
    sync(g);
    return n;
  }
  /** The deck ran out (CDG_RESHUFFLE): the displays' face-down cards were shuffled in; this refills the slots they left. */
  boolean reshuffled;
  void afterReshuffle(Game g) {
    for (int guard = 0; reshuffled && guard < 3; guard++) { reshuffled = false; fillAfterReshuffle(g); }
  }
  int faceDownTotal() { int n = 0; for (Side s : Side.values()) if (display.containsKey(s)) n += faceDownCount(s); return n + (corps == null ? 0 : corps.faceDownTotal()); }
  /** After the reshuffle: every empty place filled face down (the turn's played slot too). */
  void fillAfterReshuffle(Game g) {
    for (Side s : Side.values()) refillNow(g, s);
    sync(g);
    if (corps != null) corps.fillAfterReshuffle(g);
  }

  // ------------------------------------------------------------------ Vitoria: the first cards by the Fate Die

  /** S116 Vitoria (playsheet note): each side rolls the Fate Die; the allowed Section, Leadership or Take Command card
   *  that orders the lowest printed number of units is chosen and must be played first; the lower card moves first (a
   *  tie, or a side with no such card: the British). A side with none plays any card its roll allows on its first turn. */
  /** Vitoria's first cards chosen by the module for both sides, the T result's cards turned up A to E and the lowest
   *  printed order count taken (Mark, 29 Nov 2026: "do the fate die roll and decide for both sides, preferring the lower
   *  choice in both cases"); games begun before ask the player. */
  public static final String CDG_VIT_AUTO = "CDG_VIT_AUTO";
  /** A deck that runs out takes the displays' face-down cards too, as Élan's reshuffle (Mark, 29 Nov 2026). */
  public static final String CDG_RESHUFFLE = "CDG_RESHUFFLE";
  /** Extra cards at the deal (Napoleon, Iconic; a scenario's deal=): each is drawn and replaces the face-up card with the
   *  lowest order count, itself included; the player chooses on a tie, or when every card is a Tactic card (Mark, 29 Nov
   *  2026). */
  public static final String CDG_EXTRA = "CDG_EXTRA";
  /** The extra card drawn at the deal, while its place is decided. */
  public Card extraDrawn;
  static final class ExtraProc implements Game.Proc {
    final Side side; int left; int then; Decision waiting;
    ExtraProc(Side side, int left) { this.side = side; this.left = left; }
    @Override public Decision run(Game g) {
      while (true) {
        if (waiting != null) return waiting;
        if (left <= 0 || !g.cardsLeft()) { left = 0; int t = then; then = 0; g.dealThen(t); return null; }
        Solo so = g.solo;
        if (g.solo.extraDrawn == null) { g.solo.extraDrawn = g.drawCard(); g.log("log.cdgExtraDrawn", side, g.solo.extraDrawn); }
        List<Card> cand = new ArrayList<>(); for (Slotted x : so.flat(side)) if (x.up) cand.add(x.card); cand.add(g.solo.extraDrawn);
        List<Card> low = new ArrayList<>(); int best = Integer.MAX_VALUE;
        for (Card c : cand) if (orderCard(c)) { int n = so.orderCount(g, side, c); if (n < best) { best = n; low.clear(); } if (n == best && !low.contains(c)) low.add(c); }
        if (low.isEmpty()) for (Card c : cand) if (!low.contains(c)) low.add(c);   // every card a Tactic card: the player chooses
        if (low.size() == 1) { out(g, low.get(0)); continue; }
        Decision d = g.dec(Kind.CHOOSE_CARD, side, "prompt.cdgExtra", side, g.solo.extraDrawn);
        d.cards.addAll(low);
        return waiting = d;
      }
    }
    void out(Game g, Card c) {
      Solo so = g.solo;
      if (c == g.solo.extraDrawn) { g.discard.add(c); g.log("log.cdgExtraOut", side, c); }
      else {
        boolean done = false;
        for (List<Slotted> sl : so.display.get(side)) for (int i = 0; i < sl.size() && !done; i++) if (sl.get(i).up && sl.get(i).card == c) { sl.set(i, new Slotted(g.solo.extraDrawn, true)); done = true; }
        g.discard.add(c); so.sync(g); g.log("log.cdgExtraIn", side, g.solo.extraDrawn, c);
      }
      g.solo.extraDrawn = null; left--;
    }
    @Override public boolean accept(Game g, Action a) {
      if (waiting == null || a.type != Action.Type.CHOOSE_CARD) return false;
      Card c; try { c = Card.valueOf(a.arg(0)); } catch (RuntimeException e) { return false; }
      if (!waiting.cards.contains(c)) return false;
      waiting = null; out(g, c);
      return true;
    }
    @Override public Game.Proc rebind(Game g) { ExtraProc p = new ExtraProc(side, left); p.then = then; p.waiting = waiting; return p; }
  }
  static final class FirstCardsProc implements Game.Proc {
    int stage;   // 0 first side's roll, 1 its choice, 2 second side's roll, 3 its choice, 4 done
    Decision waiting;
    @Override public Decision run(Game g) {
      Side a = g.scenario.first != null ? g.scenario.first : Side.TOP;
      while (true) {
        if (waiting != null) return waiting;
        if (stage == 4) return null;
        Side s = stage < 2 ? a : a.other();
        if (stage == 0 || stage == 2) {
          if (g.solo.fateSide != s || g.solo.fateTurn != -2 - stage) { g.solo.fateTurn = -2 - stage; g.push(new FateProc(s, true)); return null; }   // its roll first (a child procedure)
          stage++; continue;
        }
        Solo so = g.solo;
        List<Card> low = new ArrayList<>(); int best = Integer.MAX_VALUE;
        for (Card c : so.playableCards(g, s)) if (orderCard(c)) { int n = SpecialRules.printedOrders(g, s, c); if (n < best) { best = n; low.clear(); } if (n == best && !low.contains(c)) low.add(c); }
        if (low.isEmpty()) { so.savedFate.put(s, so.fate); g.log("log.cdgFirstNone", s); stage++; continue; }
        if (low.size() == 1 || g.option(CDG_VIT_AUTO)) { choose(g, s, low.get(0)); continue; }   // (Mark, 29 Nov 2026: the module decides, the lower card; a tie, the first by slot)
        Decision d = g.dec(Kind.CHOOSE_CARD, s, "prompt.cdgFirstCard", s);
        d.cards.addAll(low);
        return waiting = d;
      }
    }
    void choose(Game g, Side s, Card c) {
      g.firstCard.put(s, c); g.log("log.cdgFirstCard", s, c, SpecialRules.printedOrders(g, s, c));
      stage++;
      if (stage == 4) finish(g);
    }
    void finish(Game g) {
      Side a = g.scenario.first != null ? g.scenario.first : Side.TOP, mover = a;
      Card ca = g.firstCard.get(a), cb = g.firstCard.get(a.other());
      if (ca != null && cb != null && SpecialRules.printedOrders(g, a.other(), cb) < SpecialRules.printedOrders(g, a, ca)) mover = a.other();
      g.solo.fate = -1; g.solo.allowed.clear(); g.solo.fateTurn = -1; g.solo.forced = null;
      g.active = mover;
      g.log("log.firstCardMover", mover);
      g.beginBattle();
    }
    @Override public boolean accept(Game g, Action a) {
      if (waiting == null || a.type != Action.Type.CHOOSE_CARD) return false;
      Card c; try { c = Card.valueOf(a.arg(0)); } catch (RuntimeException e) { return false; }
      if (!waiting.cards.contains(c)) return false;
      Side s = waiting.side; waiting = null;
      choose(g, s, c);
      return true;
    }
    @Override public Game.Proc rebind(Game g) { FirstCardsProc p = new FirstCardsProc(); p.stage = stage; p.waiting = waiting; return p; }
  }

  // ================================================================== what the screen shows

  /** Is the card at this place in a side's hand known to the solo player when it is not the side's turn? Only the card it
   *  kept (first in the hand). */
  public boolean known(Side s, int index) {
    if (mode == Mode.CDG) { Slotted c = at(s, index); return c != null && c.up; }
    return index == 0 && kept.containsKey(s);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Msg;

import ccue.engine.Side;

import ccnue.engine.Board.Flank;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.Face;
import java.util.*;

/**
 * EPIC card play for two players (Grand Battles rule book 2025, section 4, "EPIC with 2 Players").
 * Each turn the Commander in Chief plays one Command card from his hand and one from the Courier Rack (five face-up
 * cards, refilled to five when only two remain). Section cards order in their own section, two of them in different
 * sections; Tactic cards order only in one section the player chooses; multi-section cards order as printed.
 * The two cards are ordered one after the other; each ordered unit remembers the card that ordered it
 * ({@link Piece#orderCard}), so a Tactic card's special action applies only to its own units. Movement and battles
 * then follow once for all ordered units.
 */
final class Epic {
  private Epic() {}
  static final int RACK = 5, RACK_MIN = 2;

  static boolean on(Game g) { return g.board.isEpic(); }

  /** The one section a Section card orders in, or null for Tactic and multi-section cards. */
  static Flank sectionOf(Card c) {
    if (c == null || !c.section) return null;   // an empty card slot (a turn set by a Manual override: Friedland, 16 Nov 2026, the turn's end failed)
    Flank f = null; int n = 0;
    for (Flank x : Flank.values()) if (c.orders(x) != 0) { n++; f = x; }
    return n == 1 ? f : null;
  }
  static boolean multi(Card c) { return c.section && sectionOf(c) == null; }

  /** Special Note: every card in hand and on the rack is a Section card for the same section. */
  static boolean allOneSection(Game g) {
    List<Card> all = new ArrayList<>(g.hands.get(g.active)); all.addAll(g.rack); all.add(g.epicCards[0]);
    Flank f = null;
    for (Card c : all) { Flank s = sectionOf(c); if (s == null) return false; if (f == null) f = s; else if (f != s) return false; }
    return true;
  }

  static void deal(Game g) {
    if (TwoBoards.four(g)) return;   // McGilchrist, four players: no Courier Rack (each plays from his own hand)
    for (int i = 0; i < RACK; i++) g.rack.add(g.drawPublic());
    g.log("log.rackDealt", RACK);
  }
  static void refill(Game g) {
    if (TwoBoards.four(g)) return;
    if (g.rack.size() > RACK_MIN) return;
    while (g.rack.size() < RACK && g.cardsLeft()) g.rack.add(g.drawPublic());
    g.log("log.rackRefill", RACK);
  }

  // ------------------------------------------------------------------ choosing the second card and the sections

  static void afterHandCard(Game g, Card c) {
    if (onePass(g) && g.epicRackFirst != null) {   // EPIC_ONEPASS: the rack card was taken first
      g.epicCards = new Card[] { c, g.epicRackFirst }; g.epicSec = new Flank[2];
      preset(g, 0, g.epicHandSec); preset(g, 1, g.epicRackSec);
      g.epicRackFirst = null; g.epicRackWasFirst = true;
      if (g.players() >= 4) { assignDecision(g); return; }
      nextSection(g); return;
    }
    g.epicCards = new Card[] { c, null }; g.epicSec = new Flank[2];
    if (onePass(g)) preset(g, 0, g.epicHandSec);
    if (TwoBoards.four(g)) { g.epicCards = new Card[] { c }; g.epicSec = new Flank[1]; TwoBoards.subCard(g); return; }   // the sub-commander's own card
    List<Card> l = proved(g, () -> rackChoices(g));   // (hidden hands: the hand shown first where the rule needs it)
    if (l.isEmpty() && TwoBoards.on(g)) { g.epicCards = new Card[] { c }; g.epicSec = new Flank[1]; TwoBoards.boardsDecision(g); return; }
    if (l.isEmpty()) { g.epicCards = new Card[] { c }; if (g.players() >= 6) { assignSections(g); return; } nextSection(g); return; }
    if (pairRule(g) && sectionOf(c) != null) {   // two cards have to go to the same section: the hand is shown first
      List<Card> hand = new ArrayList<>(g.hands.get(g.active)); hand.add(c);
      if (!splitPossible(g, hand, g.rack)) g.log("log.handShown", g.active, Msg.join(g.hands.get(g.active)));
    }
    g.epicStage = 1;
    Decision d = g.dec(Kind.CHOOSE_CARD, g.active, "prompt.rackCard", g.active, c);
    d.cards.addAll(l);
    g.decision = d;
  }
  /**
   * REVIEW_1118 (Mark, 18 Nov 2026): a hand card and a rack card are an illegal pair only when both are Section cards
   * for the same section (neither a multi-section card) AND another play is possible that would put a card in one of
   * the other sections. If two cards have to be played to the same section, the CIC's hand is shown to the opponent
   * before the second card is played.
   */
  // ------------------------------------------------------------------ hidden hands: the pair rule on cards unseen

  /**
   * Hidden hands: a pair-rule answer worked out on the active hand as every computer sees it (an unseen card could go
   * with anything, which is the strictest answer). On the active player's own computer, where that hand is known, an
   * answer the real cards would change asks for the hand to be shown first (the rule shows it then: "the CIC's hand is
   * shown to the opponent"); with it shown, every computer works the answer out on the real cards.
   */
  @SuppressWarnings("unchecked")
  static <T> T proved(Game g, java.util.function.Supplier<T> eval) {
    T pub = eval.get();
    HiddenHands hh = g.hh;
    if (hh == null || hh.opener == null || hh.viewer == null || hh.viewer != g.active || hh.omniscient) return pub;
    List<Card> h = g.hands.get(g.active);
    T priv = privately(g, eval);
    Object seenPub = pub instanceof List ? hh.cmd.seen((List<Card>) pub) : pub;
    if (Objects.equals(seenPub, priv)) return pub;
    List<Integer> ks = new ArrayList<>(); List<String> who = new ArrayList<>();
    for (Card c : h) if (c.isHidden()) { int k = hh.cmd.live.get(c); ks.add(k); who.add(hh.cmd.holderOf(k)); }
    throw new HiddenHands.NeedReveal('H', ks, who, "the hand is shown (Epic pair rule)");
  }
  /** The same worked out on the active hand as this computer knows it (its own cards as they are). */
  static <T> T privately(Game g, java.util.function.Supplier<T> eval) {
    HiddenHands hh = g.hh;
    if (hh == null || hh.opener == null) return eval.get();
    List<Card> h = g.hands.get(g.active), seen = hh.cmd.seen(h);
    if (seen == h) return eval.get();
    List<Card> keep = new ArrayList<>(h); h.clear(); h.addAll(seen);
    try { return eval.get(); } finally { h.clear(); h.addAll(keep); }
  }

  static boolean pairRule(Game g) { return g.option(Game.REVIEW_1118) && !TwoBoards.on(g); }
  static boolean sameSection(Card h, Card r) { Flank a = sectionOf(h), b = sectionOf(r); return a != null && a == b; }
  /** The card names a kind of piece (Force March, Bayonet Charge: infantry; Bombard: artillery; Cavalry Charge: cavalry and
   *  horse artillery; Fire and Hold: infantry and artillery; Leadership: Leaders) and the side on turn has some, so it must
   *  go to a section with some (TYPE_SECTIONS: Richard Borg, Epic Battles FAQ, 12 Sep 2016: a Tactic card "must [be] played
   *  in a section that contain[s] the appropriate units"; Mark, 30 Dec 2026, of Force March, "and any other 'if you have
   *  none (of the specified unit(s)) then order 1 unit'"). */
  static boolean typeRule(Game g, Card c) {
    if (!g.option(Game.TYPE_SECTIONS) || c == null || !Orders.namesType(c)) return false;
    for (Piece p : g.own(g.active)) if (ofType(p, c)) return true;
    return false;
  }
  /** Is p a piece the card names (a Flank March's own pieces are ordered by no Command card)? */
  static boolean ofType(Piece p, Card c) { return !FlankMarch.marchPiece(p) && (c == Card.LEADERSHIP ? p.isLeader() : !p.isLeader() && Orders.tacticType(c, p)); }
  /** The sections with pieces of the side on turn that the card names. */
  static EnumSet<Flank> withType(Game g, Card c) {
    EnumSet<Flank> r = EnumSet.noneOf(Flank.class);
    for (Piece p : g.own(g.active)) if (ofType(p, c)) r.addAll(g.board.flanks(p.hex, g.active));
    return r;
  }
  /** The one section a card goes to: its own, a Take Command's, or the one given with it; null when open (or several). */
  static Flank fixedSection(Card c, Flank given) { Flank f = sectionOf(c); return f != null ? f : c == null || c.section ? null : c.takeCommandFlank() != null ? c.takeCommandFlank() : given; }
  /** Played together (with the sections given, if any), these two cards would leave one that names a kind of piece no section with any. */
  static boolean typeClash(Game g, Card a, Flank fa, Card b, Flank fb) {
    if (TwoBoards.on(g) || a == null || b == null || (!typeRule(g, a) && !typeRule(g, b))) return false;
    for (Flank x : Flank.values()) if (mayGo(g, a, fa, x)) for (Flank y : Flank.values()) if ((x != y || multi(a) || multi(b)) && mayGo(g, b, fb, y)) return false;
    return true;
  }
  private static boolean mayGo(Game g, Card c, Flank given, Flank f) {
    if (multi(c)) return true;
    Flank own = fixedSection(c, given);
    if (own != null && own != f) return false;
    if (typeRule(g, c)) return withType(g, c).contains(f);
    return own != null || !GrandBattle.on(g) || GrandBattle.holders(g, c).contains(GrandBattle.seat(f));
  }
  /** Two cards that do not go together while another pair does: one section for both, or a card left without the pieces it names. */
  static boolean clash(Game g, Card h, Flank fh, Card r, Flank fr) { return sameSection(h, r) || typeClash(g, h, fh, r, fr); }
  /** Some hand card and rack card would go to two different sections (each with the pieces it names). */
  static boolean splitPossible(Game g, Collection<Card> hand, Collection<Card> rack) {
    for (Card h : hand) for (Card r : rack) if (!clash(g, h, null, r, null)) return true;
    return false;
  }
  /** The hand cards the CIC may play: each has a legal partner on the rack (all of them when the rack is empty). */
  static List<Card> playableHand(Game g, List<Card> hand) {
    if (on(g) && TwoBoards.four(g)) return TwoBoards.boardHand(g, hand, 0);   // the CIC's card goes on the left board
    if (!on(g) || !pairRule(g) || g.rack.isEmpty()) return hand;
    if (splitPossible(g, hand, g.rack)) { List<Card> l = new ArrayList<>(); for (Card h : hand) for (Card r : g.rack) if (!clash(g, h, null, r, null)) { l.add(h); break; } return l; }
    return hand;
  }
  static List<Card> rackChoices(Game g) {
    if (onePass(g) && g.epicSec != null && g.epicSec[0] != null) {   // EPIC_ONEPASS: not a Section card for the section the first card took
      List<Card> l = rackChoices0(g), k = new ArrayList<>();
      for (Card r : l) if (sectionOf(r) != g.epicSec[0] && !typeClash(g, g.epicCards[0], g.epicSec[0], r, null)) k.add(r);
      return k.isEmpty() ? l : k;
    }
    return rackChoices0(g);
  }
  static List<Card> rackChoices0(Game g) {
    if (TwoBoards.on(g)) return new ArrayList<>(new LinkedHashSet<>(g.rack));   // two boards: any rack card (a card per board)
    if (pairRule(g)) {
      List<Card> hand = new ArrayList<>(Solo.cdg(g) ? g.solo.playableCards(g, g.active) : g.hands.get(g.active)); hand.add(g.epicCards[0]);   // CDG: the cards the Fate Die allowed
      boolean split = splitPossible(g, hand, g.rack);
      LinkedHashSet<Card> l = new LinkedHashSet<>();
      for (Card c : g.rack) if (!split || !clash(g, g.epicCards[0], null, c, null)) l.add(c);
      return new ArrayList<>(l);
    }
    Flank f1 = sectionOf(g.epicCards[0]); boolean same = allOneSection(g);
    LinkedHashSet<Card> l = new LinkedHashSet<>();
    for (Card c : g.rack) if (f1 == null || sectionOf(c) != f1 || same) l.add(c);
    return new ArrayList<>(l);
  }
  static void rackPick(Game g, Action a) {
    if (a.type != Action.Type.CHOOSE_CARD) throw g.err("err.chooseCard");
    Card c = Card.valueOf(a.arg(0));
    if (!g.decision.cards.contains(c)) throw typeRule(g, c) && g.rack.contains(c) ? g.err("err.typeSection", c) : g.err("err.notOnRack");
    g.rack.remove(c); g.epicCards[1] = c;
    if (onePass(g)) preset(g, 1, secArg(a, 1)); else g.log("log.rackTakes", g.active, c);
    if (TwoBoards.on(g)) { TwoBoards.boardsDecision(g); return; }   // which card on which board
    if (g.players() >= 4) { assignDecision(g); return; }
    nextSection(g);
  }

  // ------------------------------------------------------------------ EPIC with 4 players: who plays which card
  /**
   * The Commander in Chief plays one of the two cards and gives the other to his sub-commander. Multi-section cards
   * (Recon in Force, Coordinated Advance, Flank Attack, Forward) are not given away: the CIC plays them face up.
   */
  static void assignDecision(Game g) {
    if (g.players() >= 6) { assignSections(g); return; }
    g.epicSeat = new String[] { "CIC", "CIC" };
    boolean m0 = multi(g.epicCards[0]), m1 = multi(g.epicCards[1]);
    if (m0 && m1) { g.log("log.assignBoth", g.active); nextSection(g); return; }
    Decision d = g.dec(Kind.ASSIGN, g.active, "prompt.assign", g.active, g.epicCards[0], g.epicCards[1]);
    if (!m1) d.options.add("0");   // the CIC keeps card 0, card 1 goes to the sub-commander
    if (!m0) d.options.add("1");
    d.cards.add(g.epicCards[0]); d.cards.add(g.epicCards[1]);
    g.epicStage = 3;
    g.decision = d;
  }
  // ------------------------------------------------------------------ EPIC with 6 and 8 players: section commanders
  /** The seat commanding a section: L / C / R; with 6 players the CIC commands his own (chosen) section. */
  static String sectionSeat(Game g, Flank f) { return g.players() == 6 && f == g.cicSection() ? "CIC" : seatCode(f); }
  static String seatCode(Flank f) { return f == Flank.LEFT ? "L" : f == Flank.CENTER ? "C" : "R"; }
  /** The section a seat commands, or null (the CIC in an 8-player game). */
  static Flank sectionOfSeat(Game g, String seat) {
    if ("CIC".equals(seat)) return g.players() == 6 ? g.cicSection() : null;
    return "L".equals(seat) ? Flank.LEFT : "C".equals(seat) ? Flank.CENTER : "R".equals(seat) ? Flank.RIGHT : null;
  }
  /** Seats that may receive a card: Section cards go to that section's commander; Tactic cards to any commander of a
   *  section; multi-section cards stay with the CIC, played face up. */
  static List<String> holders(Game g, Card c) {
    if (GrandBattle.on(g)) return GrandBattle.holders(g, c);
    List<String> l = new ArrayList<>();
    if (multi(c)) { l.add("CIC"); return l; }
    Flank f = sectionOf(c) != null ? sectionOf(c) : c.takeCommandFlank();
    if (f != null) { l.add(sectionSeat(g, f)); return l; }
    for (Flank x : Flank.values()) if (!typeRule(g, c) || withType(g, c).contains(x)) l.add(sectionSeat(g, x));
    return l;
  }
  /**
   * 6 players: the CIC keeps one card and gives one to a sub-commander, or gives both away, one to each; 8 players: the two
   * cards go to two different Corps Commanders. Multi-section cards are played face up by the CIC in both.
   * Options: "seat0,seat1".
   */
  static void assignSections(Game g) {
    g.epicSeat = new String[g.epicCards.length];
    LinkedHashSet<String> opts = new LinkedHashSet<>();
    for (String a0 : holders(g, g.epicCards[0])) for (String a1 : g.epicCards.length > 1 ? holders(g, g.epicCards[1]) : Collections.singletonList("")) {
      if (g.epicCards.length > 1) {
        boolean m0 = multi(g.epicCards[0]), m1 = multi(g.epicCards[1]);
        if (a0.equals(a1) && (GrandBattle.on(g) || !(m0 && m1))) continue;   // two different commanders
        if (g.players() == 6 && a0.equals("CIC") && a1.equals("CIC") && !(m0 && m1)) continue;
      }
      opts.add(g.epicCards.length > 1 ? a0 + "," + a1 : a0);
    }
    if (onePass(g)) {   // EPIC_ONEPASS_ALL: the sections given with the cards name their commanders
      LinkedHashSet<String> k = new LinkedHashSet<>();
      for (String o : opts) {
        String[] p = o.split(","); boolean fits = true;
        for (int i = 0; i < g.epicCards.length && fits; i++) {
          Flank want = i < g.epicSec.length ? g.epicSec[i] : null;
          if (want == null) continue;
          String x = p[Math.min(i, p.length - 1)];
          Flank at = GrandBattle.on(g) ? GrandBattle.flank(x) : sectionOfSeat(g, x);
          if (at != want && !(at == null && "CIC".equals(x) && multi(g.epicCards[i]))) fits = false;
        }
        if (fits) k.add(o);
      }
      if (!k.isEmpty()) opts = k;
    }
    if (opts.isEmpty()) {   // no legal split (e.g. two cards for one section): the first card's commander takes both, as for two players
      String a0 = holders(g, g.epicCards[0]).get(0); opts.add(g.epicCards.length > 1 ? a0 + "," + a0 : a0);
    }
    if (opts.size() == 1) { applySeats(g, opts.iterator().next()); return; }
    Decision d = g.dec(Kind.ASSIGN, g.active, "prompt.assignSections", g.active);
    d.options.addAll(opts); for (Card c : g.epicCards) d.cards.add(c);
    g.epicStage = 3;
    g.decision = d;
  }
  static void applySeats(Game g, String opt) {
    String[] p = opt.split(",");
    for (int i = 0; i < g.epicCards.length; i++) {
      g.epicSeat[i] = p[Math.min(i, p.length - 1)];
      Flank f = sectionOfSeat(g, g.epicSeat[i]);
      if ((GrandBattle.on(g) || (!g.epicCards[i].section && g.epicCards[i].takeCommandFlank() == null)) && f != null) g.epicSec[i] = f;   // a Tactic card orders in its holder's section (Grand Battles: every card)
      g.log("log.assignTo", g.active, g.epicCards[i], Msg.k("seat." + g.epicSeat[i]));
    }
    g.epicStage = 0;
    if (GrandBattle.on(g)) {
      int n = g.epicCards.length; g.epicOwn = new boolean[n]; g.epicCmd = new int[n]; g.epicHalf = new Integer[n];
      Arrays.fill(g.epicCmd, g.command);   // the CIC's hand at the start of the turn
      if (onePass(g)) { logPlays(g); autoFirst(g); }
      GrandBattle.afterAssign(g); return;
    }
    nextSection(g);
  }
  static void assign(Game g, Action a) {
    if (a.type != Action.Type.ASSIGN || !g.decision.options.contains(a.arg(0))) throw g.err("err.notLegalNow");
    if (g.players() >= 6) { applySeats(g, a.arg(0)); return; }
    int keep = Integer.parseInt(a.arg(0));
    g.epicSeat[keep] = "CIC"; g.epicSeat[1 - keep] = "SUB";
    g.log("log.assign", g.active, g.epicCards[keep], g.epicCards[1 - keep]);
    g.epicStage = 0;
    nextSection(g);
  }
  /** Sections a Tactic card may be played in: not one the other card already plays in (multi-section cards excepted). */
  static List<Flank> allowed(Game g, int i) {
    EnumSet<Flank> used = EnumSet.noneOf(Flank.class);
    if (g.epicCards.length > 1) {
      Card other = g.epicCards[1 - i];
      Flank s = sectionOf(other);
      if (s != null) used.add(s);
      else if (!other.section && g.epicSec[1 - i] != null) used.add(g.epicSec[1 - i]);
      else if (!TwoBoards.on(g)) {
        if (typeRule(g, g.epicCards[i]) && !other.section && other.takeCommandFlank() != null) used.add(other.takeCommandFlank());
        else if (typeRule(g, other) && withType(g, other).size() == 1) used.addAll(withType(g, other));   // the one section with pieces the other card names is kept for it
      }
    }
    List<Flank> l = new ArrayList<>();
    for (Flank f : Flank.values()) if (!used.contains(f)) l.add(f);
    if (GrandBattle.typedTactics(g) && !g.epicCards[i].section) {   // 1st edition (Epic Battles FAQ 2016): only where its units are
      List<Flank> t = new ArrayList<>(); for (Flank f : l) if (GrandBattle.hasType(g, f, g.epicCards[i])) t.add(f);
      if (!t.isEmpty()) return t;
    }
    if (!TwoBoards.on(g) && typeRule(g, g.epicCards[i])) { List<Flank> t = new ArrayList<>(l); t.retainAll(withType(g, g.epicCards[i])); if (!t.isEmpty()) return t; }
    return l;
  }
  static void nextSection(Game g) {
    if (onePass(g)) for (int i = 0; i < g.epicCards.length; i++)   // a section given with a card, no longer open now both cards are known: asked
      if (g.epicSec[i] != null && needsSection(g.epicCards[i]) && !sectionOptions(g, i).contains(g.epicSec[i])
          && !(g.epicSeat != null && i < g.epicSeat.length && sectionOfSeat(g, g.epicSeat[i]) != null)) g.epicSec[i] = null;   // (a commander's own section stays)
    for (int i = 0; i < g.epicCards.length; i++) {
      if (g.epicCards[i].section || g.epicSec[i] != null) continue;
      if (g.epicCards[i].takeCommandFlank() != null) { g.epicSec[i] = g.epicCards[i].takeCommandFlank(); continue; }
      if (TwoBoards.on(g) && g.epicCards[i] != Card.FORCE_MARCH && !TwoBoards.counterMarch(g, i)) continue;   // two boards: a Tactic card orders across its board
      List<Flank> opts = TwoBoards.on(g) ? TwoBoards.marchSections(g, i) : allowed(g, i);
      if (g.epicCards[i] == Card.COUNTER_ATTACK && g.option(Game.FIX_1111B) && !TwoBoards.on(g)) {   // only where it faces a card it can copy
        List<Flank> f = counterSections(g, i); if (!f.isEmpty()) opts = f;
      }
      opts = counterTyped(g, i, opts);
      if (onePass(g) && opts.size() == 1) { g.epicSec[i] = opts.get(0); continue; }   // EPIC_ONEPASS: one section open, nothing to ask
      g.epicStage = 2; g.epicSecIdx = i;
      Decision d = g.dec(Kind.ORDER_SECTION, g.active, "prompt.epicSection", g.active, g.epicCards[i]);
      for (Flank f : opts) d.options.add(f.name());
      g.decision = d;
      return;
    }
    g.epicStage = 0;
    if (onePass(g)) { logPlays(g); autoFirst(g); }
    startCard(g, 0);
  }
  static void sectionPick(Game g, Action a) {
    if (a.type != Action.Type.ORDER_SECTION) throw g.err("err.chooseSection");
    if (!g.decision.options.contains(a.arg(0))) throw g.err("err.chooseSection");
    Flank f = Flank.valueOf(a.arg(0));
    g.epicSec[g.epicSecIdx] = f;
    if (!onePass(g)) g.log("log.epicSection", g.active, g.epicCards[g.epicSecIdx], f);
    nextSection(g);
  }

  // ------------------------------------------------------------------ EPIC_ONEPASS (Mark, Epic Medellín, 17 Dec 2026)
  /**
   * New games, EPIC with 2 players (Mark, Epic Medellín, 17 Dec 2026): a card's section is given with the card as it is
   * played, Take Command any section included, with no second question ([t6.1.320]: "This should be an upfront
   * selection"); the Courier Rack card may be taken before the hand card as well as after ([t2.5.74]); each card's play
   * is one log line, "French plays Bombard from the Courier Rack in the Center section" ([t4.2.190]); a Counter-attack's
   * line says what it copies, and a card whose orders are automatic (Force March) is ordered first ([t10.2.590]).
   */
  static final String ONE_PASS = "EPIC_ONEPASS";
  static boolean onePass(Game g) {
    return g.option(ONE_PASS) && on(g) && !TwoBoards.on(g) && g.solo == null && ((g.players() < 4 && !GrandBattle.on(g)) || g.option(ONE_PASS_ALL));
  }
  /** EPIC_ONEPASS_ALL (Mark, 17 Dec 2026: "command card play is identical in the official game (at least) for all player
   *  counts"): the one-pass card play in EPIC with 4 to 8 players and in Grand Battles too. With 6 and 8 players the
   *  section given with a card is its commander's; in Grand Battles every card the CIC hands out (a multi-section card
   *  too) goes to the commander of the section given with it. New games and upgradable. Not two boards, not CDG solo. */
  static final String ONE_PASS_ALL = "EPIC_ONEPASS_ALL";
  /** A card that names no section of its own and is not a multi-section card: its section is chosen. */
  static boolean needsSection(Card c) { return c != null && !c.section && c.takeCommandFlank() == null; }
  /** As {@link #needsSection(Card)}; in Grand Battles a card with more than one commander who may receive it (a Tactic or
   *  multi-section card): the section given is its commander's. */
  static boolean needsSection(Game g, Card c) {
    if (c == null) return false;
    if (GrandBattle.on(g)) return GrandBattle.holders(g, c).size() > 1;
    return needsSection(c);
  }
  /** "SEC:LEFT" (or "LEFT") at argument k of the action, or null. */
  static Flank secArg(Action a, int k) {
    String x = a.arg(k); if (x == null) return null;
    if (x.startsWith("SEC:")) x = x.substring(4);
    try { return Flank.valueOf(x); } catch (IllegalArgumentException e) { return null; }
  }
  static void preset(Game g, int i, Flank f) { if (f != null && needsSection(g, g.epicCards[i])) g.epicSec[i] = f; }
  /** A Counter-attack that would copy a card naming a kind of piece: only a section with some, when one is open to it (TYPE_SECTIONS). */
  static List<Flank> counterTyped(Game g, int i, List<Flank> opts) {
    if (g.epicCards[i] != Card.COUNTER_ATTACK || TwoBoards.on(g) || !g.option(Game.TYPE_SECTIONS)) return opts;
    List<Flank> l = new ArrayList<>(); Flank was = g.epicSec[i];
    try { for (Flank f : opts) { g.epicSec[i] = f; Card cp = counterCopy(g, i); if (!typeRule(g, cp) || withType(g, cp).contains(f)) l.add(f); } } finally { g.epicSec[i] = was; }
    return l.isEmpty() ? opts : l;
  }
  /** The sections card i may go to now that both cards are known (as nextSection offers them). */
  static List<Flank> sectionOptions(Game g, int i) {
    List<Flank> opts = allowed(g, i);
    if (g.epicCards[i] == Card.COUNTER_ATTACK && g.option(Game.FIX_1111B)) { List<Flank> f = counterSections(g, i); if (!f.isEmpty()) opts = f; }
    return counterTyped(g, i, opts);
  }
  /** The sections card c may be given as it is played: the other card of the turn (if chosen) and its section count.
   *  Empty when c needs no section or the game does not play that way. */
  static List<Flank> sectionChoices(Game g, Card c) {
    if (onePass(g) && GrandBattle.on(g) && g.epicStage == 5 && g.gbSeat != null)   // a Corps Commander's own card: its half, LEFT / RIGHT
      {
      if (c == null || !GrandBattle.ownNeedsHalf(c)) return Collections.<Flank>emptyList();
      List<Flank> l = new ArrayList<>(); for (int h : GrandBattle.halvesFor(g, c, GrandBattle.flank(g.gbSeat))) l.add(h == 0 ? Flank.LEFT : Flank.RIGHT);
      return l;
    }
    if (!onePass(g) || !needsSection(g, c)) return Collections.emptyList();
    Card other = null; Flank otherSec = null;
    if (g.epicCards != null && g.epicCards.length > 0 && g.epicCards[0] != null && g.phase() == Game.Phase.ORDER && g.epicStage == 1) { other = g.epicCards[0]; otherSec = g.epicSec[0]; }
    else if (g.epicRackFirst != null) { other = g.epicRackFirst; otherSec = g.epicRackSec; }
    if (GrandBattle.on(g)) {   // a section whose commander may receive it, not the one the other card goes to
      Flank taken = other == null ? null : sectionOf(other) != null ? sectionOf(other) : other.takeCommandFlank() != null ? other.takeCommandFlank() : otherSec;
      List<Flank> l = new ArrayList<>();
      for (String x : GrandBattle.holders(g, c)) { Flank f = GrandBattle.flank(x); if (f != null && f != taken && !l.contains(f)) l.add(f); }
      return l;
    }
    Card[] cs = other == null ? new Card[] { c } : new Card[] { c, other };
    Flank[] ss = other == null ? new Flank[1] : new Flank[] { null, otherSec };
    Card[] oc = g.epicCards; Flank[] os = g.epicSec; List<Flank> l;
    try {
      g.epicCards = cs; g.epicSec = ss;
      l = sectionOptions(g, 0);
    } finally { g.epicCards = oc; g.epicSec = os; }
    if (g.players() == 6 && other != null && multi(other) && l.size() > 1) {   // six players: the CIC plays the multi-section card, so this one goes to another commander
      List<Flank> k = new ArrayList<>(l); k.remove(g.cicSection()); if (!k.isEmpty()) l = k;
    }
    return l;
  }
  /** The hand cards that may go with rack card r (the pair rule, as for the second card; not a Section card for the
   *  section r was given). */
  static List<Card> handPartners(Game g, Card r) {
    List<Card> hand = g.hands.get(g.active), rack = new ArrayList<>(g.rack);
    if (g.epicRackFirst == null) rack.remove(r);   // (r is still on the rack when the choices are worked out)
    List<Card> both = new ArrayList<>(rack); both.add(r);
    List<Card> l = new ArrayList<>();
    if (pairRule(g)) { boolean split = splitPossible(g, hand, both); for (Card h : hand) if (!split || !clash(g, h, null, r, null)) l.add(h); }
    else {
      List<Card> all = new ArrayList<>(hand); all.addAll(both); boolean same = true; Flank f = null;
      for (Card x : all) { Flank y = sectionOf(x); if (y == null) { same = false; break; } if (f == null) f = y; else if (f != y) same = false; }
      for (Card h : hand) { Flank f1 = sectionOf(h); if (f1 == null || sectionOf(r) != f1 || same) l.add(h); }
    }
    Flank given = g.epicRackFirst == r ? g.epicRackSec : null;
    if (given != null) { List<Card> k = new ArrayList<>(); for (Card h : l) if (sectionOf(h) != given && !typeClash(g, h, null, r, given)) k.add(h); if (!k.isEmpty()) l = k; }
    return l;
  }
  /** The Courier Rack cards that may be taken before the hand card: each has a hand card to go with it. */
  static List<Card> rackFirstChoices(Game g) {
    if (!onePass(g) || g.phase() != Game.Phase.CARD || g.epicRackFirst != null || g.rack.isEmpty() || g.firstCard.get(g.active) != null) return Collections.emptyList();
    Decision d = g.decision();
    if (d == null || d.kind != Kind.PLAY_CARD || d.side != g.active) return Collections.emptyList();
    LinkedHashSet<Card> l = new LinkedHashSet<>();
    for (Card r : g.rack) if (!handPartners(g, r).isEmpty()) l.add(r);
    return new ArrayList<>(l);
  }
  /** PLAY_CARD|card|RACK[|SEC:section]: the Courier Rack card first; the hand card is asked next. */
  static void rackFirst(Game g, Action a) {
    Card c = Card.valueOf(a.arg(0));
    if (!proved(g, () -> rackFirstChoices(g).contains(c))) throw typeRule(g, c) && g.rack.contains(c) ? g.err("err.typeSection", c) : g.err("err.notOnRack");
    g.rack.remove(c); g.epicRackFirst = c;
    g.epicRackSec = needsSection(g, c) ? secArg(a, 2) : null;
    Decision d = g.dec(Kind.PLAY_CARD, g.active, "prompt.handAfterRack", g.active, c);
    d.cards.addAll(proved(g, () -> handPartners(g, c)));
    g.decision = d;
  }
  /** One line for each card, in the order they were played: where it came from and where it goes. */
  static void logPlays(Game g) {
    int n = g.epicCards.length;
    int[] order = n > 1 && g.epicRackWasFirst ? new int[] { 1, 0 } : n > 1 ? new int[] { 0, 1 } : new int[] { 0 };
    for (int i : order) {
      Card c = g.epicCards[i];
      Msg.K src = Msg.k(i == 0 ? "log.src.hand" : "log.src.rack");
      Flank f = sectionOf(c) != null ? sectionOf(c) : c.takeCommandFlank() != null ? c.takeCommandFlank() : multi(c) ? null : g.epicSec[i];
      Card copy = c == Card.COUNTER_ATTACK ? counterCopy(g, i) : null;
      if (copy != null) g.log(f == null ? "log.epicPlaysAsCic" : "log.epicPlaysAsIn", g.active, c, src, f == null ? "" : f, copy);
      else g.log(f == null ? "log.epicPlaysCic" : "log.epicPlaysIn", g.active, c, src, f == null ? "" : f);
    }
  }
  /** A card that orders on its own (Force March: every infantry unit of its section). */
  static boolean automatic(Game g, int i) {
    Card c = g.epicCards[i];
    if (c == Card.COUNTER_ATTACK) c = counterCopy(g, i);
    return c == Card.FORCE_MARCH;
  }
  /** The card whose orders are automatic is ordered first, so the player orders the other card's units knowing which
   *  are taken (Mark, Epic Medellín [t10.2.590]). */
  static void autoFirst(Game g) {
    if (g.epicCards.length < 2 || !automatic(g, 1) || automatic(g, 0)) return;
    Card c = g.epicCards[0]; g.epicCards[0] = g.epicCards[1]; g.epicCards[1] = c;
    Flank f = g.epicSec[0]; g.epicSec[0] = g.epicSec[1]; g.epicSec[1] = f;
    if (g.epicSeat != null && g.epicSeat.length > 1) { String x = g.epicSeat[0]; g.epicSeat[0] = g.epicSeat[1]; g.epicSeat[1] = x; }
    if (g.epicOwn != null && g.epicOwn.length > 1) { boolean x = g.epicOwn[0]; g.epicOwn[0] = g.epicOwn[1]; g.epicOwn[1] = x; }
    if (g.epicCmd != null && g.epicCmd.length > 1) { int x = g.epicCmd[0]; g.epicCmd[0] = g.epicCmd[1]; g.epicCmd[1] = x; }
    if (g.epicHalf != null && g.epicHalf.length > 1) { Integer x = g.epicHalf[0]; g.epicHalf[0] = g.epicHalf[1]; g.epicHalf[1] = x; }
    g.epicRackWasFirst = !g.epicRackWasFirst;   // (the card lines are already written)
    g.log("log.autoFirst", g.epicCards[0]);
  }

  // ------------------------------------------------------------------ ordering the two cards in turn

  static boolean copyable(Card c) { return c != null && c != Card.FIRST_STRIKE && c != Card.COUNTER_ATTACK; }
  static Flank facing(Flank f) { return f == null ? null : f == Flank.CENTER ? Flank.CENTER : f == Flank.LEFT ? Flank.RIGHT : Flank.LEFT; }
  /** What the Counter-attack at index i of this turn's cards copies (mirrored), or null when nothing can be copied.
   *  FIX_1111 (Mark's playtest, 11 Nov 2026): the opponent played two cards last turn; the Counter-attack copies the one
   *  played in the section facing the Counter-attack's own section (an Élan from the Courier Rack too), else the
   *  opponent's hand card as before (or his other card when that one cannot be copied). */
  static Card counterCopy(Game g, int i) {
    Card opp = g.lastPlayed.get(g.active.other());
    Card base = copyable(opp) ? opp.mirrored() : null;
    if (!g.option(Game.FIX_1111)) return base;
    Card[] oc = g.lastEpicCards.get(g.active.other()); Flank[] os = g.lastEpicSecs.get(g.active.other());
    if (oc == null || os == null) return base;
    Flank mine = i >= 0 && g.epicSec != null && i < g.epicSec.length ? g.epicSec[i] : null;
    if (mine != null) for (int j = 0; j < oc.length; j++) {
      if (!copyable(oc[j])) continue;
      Card m = oc[j].mirrored();
      if (m.section ? m.orders(mine) != 0 : facing(os[j]) == mine) return m;
    }
    if (base == null) for (Card o : oc) if (copyable(o)) return o.mirrored();
    return base;
  }

  /** FIX_1111B (Mark, 11 Nov 2026: "facing section, absolutely"; in his Austerlitz game the bot played a Counter-attack
   *  in its Left section, at the other end of the battlefield from the French cards it countered): the sections a
   *  Counter-attack may be played in are those facing a card the opponent played last turn that it can copy (the
   *  opponent's Left faces our Right; a Section card's own sections, mirrored), less any the turn's other card already
   *  takes. Empty when none is open (then any section, as before). */
  static List<Flank> counterSections(Game g, int i) {
    List<Flank> l = new ArrayList<>();
    Card[] oc = g.lastEpicCards.get(g.active.other()); Flank[] os = g.lastEpicSecs.get(g.active.other());
    if (oc == null || os == null) return l;
    for (Flank f : allowed(g, i))
      for (int j = 0; j < oc.length; j++) {
        if (!copyable(oc[j])) continue;
        Card m = oc[j].mirrored();
        if (m.section ? m.orders(f) != 0 : facing(os[j]) == f) { l.add(f); break; }
      }
    return l;
  }

  /** New games (Mark, 9 Nov 2026): when the turn's second card is Élan, its dice are rolled before any card is ordered. */
  static final String ELAN_FIRST = "ELAN_FIRST";
  /** ELAN_FIRST_CA (Mark, EPIC15 Friedland, 30 Nov 2026 [t10.2.261]: "Forced me to place orders from another card before
   *  Elan (Counter-Attack) was rolled"): a second card that is a Counter-attack copying an Élan rolls first too. New games
   *  and upgradable. Before: only an Élan card itself. */
  static final String ELAN_FIRST_CA = "ELAN_FIRST_CA";
  static boolean secondIsElan(Game g) {
    Card c = g.epicCards[1];
    if (c == Card.ELAN) return true;
    return c == Card.COUNTER_ATTACK && g.option(ELAN_FIRST_CA) && counterCopy(g, 1) == Card.ELAN;
  }
  static void startCard(Game g, int i) {
    if (i == 0 && g.option(ELAN_FIRST) && g.elanPre == null && g.epicCards != null && g.epicCards.length > 1 && secondIsElan(g)) {
      int dice = GrandBattle.on(g) && g.epicCmd != null && g.epicCmd.length > 1 ? g.epicCmd[1] : TwoBoards.four(g) ? g.subCommand : g.command;
      java.util.List<Types.Face> roll = g.rollDice(dice);
      Combat.Roll er = new Combat.Roll(g.active, ccue.engine.Msg.of("roll.elan"), roll, -1); er.section = g.epicSec != null && g.epicSec.length > 1 ? g.epicSec[1] : null;
      g.rolls.add(er);
      g.elanPre = new int[4];
      for (Types.Face f : roll) { if (f == Types.Face.INFANTRY) g.elanPre[0]++; else if (f == Types.Face.CAVALRY) g.elanPre[1]++; else if (f == Types.Face.ARTILLERY) g.elanPre[2]++; else if (f == Types.Face.FLAG) g.elanPre[3]++; }
      g.log("log.elanRolls", ccue.engine.Msg.dice(roll));
    }
    if (g.option(GU_FIRST)) {
      // GU_FIRST: both cards face the Guerrilla Action before either orders a unit (Mark, Epic Medellín [t2.2.85])
      if (i == 0) {
        if (NationalRules.epicStop(g, 0, 0)) return;
        if (g.epicCards.length > 1 && NationalRules.epicStop(g, 1, 0)) return;
      } else if (g.stopped(g.epicCards[i])) { g.epicIdx = i; g.effective = g.epicCards[i]; g.noOrdersPossible(); return; }   // stopped before the first card ordered
      startCardGo(g, i);
      return;
    }
    if (NationalRules.epicStop(g, i, i)) return;   // the Spanish may try to stop it first (Guerrilla Action)
    startCardGo(g, i);
  }
  /** New games (Mark, Epic Medellín, 17 Dec 2026 [t2.2.85]: "By the rules, Guerrilla Action play should precede ordering
   *  in any section"): the Spanish may try to stop either of the turn's two cards before any unit is ordered. Before: each
   *  card was asked about just before it ordered, the first card's units already ordered. */
  static final String GU_FIRST = "GU_FIRST";
  static void startCardGo(Game g, int i) {
    g.epicIdx = i; g.tcLeader = null; g.tcAutoDetach = false;
    Card c = g.epicCards[i];
    if (GrandBattle.on(g) && g.epicCmd != null && i < g.epicCmd.length) g.command = g.epicCmd[i];   // Equal to Command: the holder's count
    if (TwoBoards.four(g) && i == 1) g.command = g.subCommand;   // the sub-commander's own hand
    g.effective = c;
    if (c == Card.COUNTER_ATTACK) {
      Card cp = counterCopy(g, i);
      if (cp == null) { g.log("log.counterNoCopy"); g.noOrdersPossible(); return; }
      g.effective = cp;
      g.log("log.counterBecomes", g.effective);
      if (!g.effective.section && g.epicSec[i] == null && !TwoBoards.on(g)) {
        // the countered card's section, seen from this side (Epic Battles FAQ, Borg 2016: "in the same section")
        Flank o = g.option(GrandBattle.TACTIC_SEC) ? g.lastSection.get(g.active.other()) : null;
        Flank m = o == null ? null : o == Flank.CENTER ? Flank.CENTER : o == Flank.LEFT ? Flank.RIGHT : Flank.LEFT;
        g.epicSec[i] = m != null && allowed(g, i).contains(m) ? m : allowed(g, i).get(0);
      }
    }
    if (g.effective == Card.FORCE_MARCH && !(g.option(Game.TYPE_SECTIONS) && g.noMarchers(g.active))) {   // (no infantry at all: 1 unit, as outside Epic) its section is the one chosen for it
      Flank f = g.epicSec[i]; g.forceMarchFlank = f;
      int n = 0;
      for (Piece p : g.own(g.active)) if (p.arm() == Types.Arm.INFANTRY && !FlankMarch.marchPiece(p) && g.oflanks(p.hex).contains(f) && (!GrandBattle.on(g) || GrandBattle.inHalf(g, p))) { p.ordered = true; n++; }
      g.log("log.forceMarch", n, f);
      if (n == 0) { g.noOrdersPossible(); return; }
      g.beginMovement(); return;
    }
    Orders.begin(g);
  }

  /** The current card's orders are complete: go on to the second card, or return false to start movement. */
  static boolean ordersDone(Game g) {
    if (g.epicIdx < 0) return false;
    if (g.option(MARCH) && g.marchDoneFor < g.epicIdx && g.effective != null && g.effective.threeStars() && !starsLost(g)) { g.marchDoneFor = g.epicIdx; g.marchIdx = g.epicIdx; g.marchLeft = 3; marchNext(g); return true; }
    for (Piece p : g.own(g.active)) if (p.ordered && p.orderCard == null && !p.extraOrder) p.orderCard = g.effective;
    for (Piece p : g.own(g.active)) if (p.ordered && p.orderIdx < 0) p.orderIdx = g.epicIdx;   // whose units they are
    if (g.epicIdx + 1 < g.epicCards.length) { startCard(g, g.epicIdx + 1); return true; }
    if (initiative(g)) return true;
    g.epicIdx = -1;
    return false;
  }

  /** May this piece be ordered by the card now being ordered? (Tactic cards: only in their chosen section.) */
  static boolean inPlay(Game g, Piece p) {
    if (GrandBattle.on(g) && g.epicIdx >= 0 && g.effective != null && p.hex != null && !(g.effective.isTakeCommand() && g.tcLeader != null)) return GrandBattle.inHalf(g, p);   // his section, or the card's half
    if (TwoBoards.on(g) && g.epicIdx >= 0 && g.effective != null && p.hex != null && !(g.effective.isTakeCommand() && g.tcLeader != null)) {   // the card's board (its section there, if any)
      if (!TwoBoards.onBoard(g.board, p.hex, g.active, TwoBoards.current(g))) return false;
      Flank f = g.epicSec[g.epicIdx];
      return g.effective.section || f == null || g.oflanks(p.hex).contains(f);
    }
    if (g.epicIdx < 0 || g.effective == null || g.effective.section || p.hex == null) return true;
    if (g.effective.isTakeCommand() && g.tcLeader != null) return true;   // the chain may cross sections
    if (g.players() >= 6 && g.epicSeat != null && g.epicIdx < g.epicSeat.length) {   // a section commander orders in his own section
      Flank hf = sectionOfSeat(g, g.epicSeat[g.epicIdx]);
      if (hf != null) return g.board.flanks(p.hex, g.active).contains(hf);
    }
    Flank f = g.epicSec[g.epicIdx];
    return f == null || g.board.flanks(p.hex, g.active).contains(f);
  }

  // ------------------------------------------------------------------ Corps Command Stars: March Move

  /**
   * New games, upgradable (Mark, 17 Dec 2026): Borg's ruling on a stopped card (C&C.net FAQ, Guerrilla Tokens, 2 Nov 2025:
   * "the only affect is that no orders are issued"; end-of-turn actions are completed as normal). A Command card a
   * Guerrilla Action stopped (1) keeps its end-of-turn actions: a Scout's two cards, its printed Tactician card (Game.drawsLost;
   * this replaces Mark's 18 Nov 2026 ruling), and (2) in Epic and Grand Battles has no Corps Command Stars, so no March
   * Move and no Tactician card drawn in their place (Mark: "the draw is in lieu of March Moves, and there aren't any since
   * orders are cancelled"). Before, a stopped card lost its draws but a three-star card still offered its March Moves.
   */
  static final String GU_ORDERS_ONLY = "GU_ORDERS_ONLY";
  /** The card now being ordered was stopped by a Guerrilla Action and so has no stars to use (GU_ORDERS_ONLY). */
  static boolean starsLost(Game g) { return g.option(GU_ORDERS_ONLY) && g.stopped(g.effective); }

  /** Games started from 0.1.52 play the EPIC Corps Command Stars (March Move). */
  static final String MARCH = "MARCH";
  /** The section the card is being played in (for its March Move), or null for any. */
  static Flank playedIn(Game g) {
    int i = g.marchIdx; Card c = g.epicCards[i];
    if (g.players() >= 6 && g.epicSeat != null && i < g.epicSeat.length) { Flank f = sectionOfSeat(g, g.epicSeat[i]); if (f != null) return f; }
    if (sectionOf(c) != null) return sectionOf(c);
    if (c.takeCommandFlank() != null) return c.takeCommandFlank();
    if (c.isTakeCommand() && g.tcLeader != null) { Piece l = g.piece(g.tcLeader); EnumSet<Flank> fl = g.oflanks(l.hex); if (fl.size() == 1) return fl.iterator().next(); }
    return g.epicSec[i];
  }
  /** Optional rule: a March Move may order a unit out of square (the rules forbid it). */
  static final String MARCH_SQUARE = "MARCH_SQUARE";
  /** May this piece be ordered to March Move now? Not one already ordered, next to the enemy, in square (unless the
   *  optional rule allows it), or with a Tactician card on it. An attached Leader may be ordered on his own: he detaches
   *  (not from a unit in square). */
  static boolean marchable(Game g, Piece p) {
    if (p.ordered || p.gone || p.hex == null || !g.onField(p) || Game.isGarrison(p) || FlankMarch.marchPiece(p)) return false;   // GX02: not the Flank March
    if (p.inSquare() && !g.option(MARCH_SQUARE) && !Inspired.marchSquare(g)) return false;
    if (p.isLeader() && g.unitAt(p.hex) != null && g.unitAt(p.hex).inSquare()) return false;
    if (g.tacUsedOn.contains(p.id) || g.adjacentToEnemy(p.hex, p.side)) return false;
    if (TwoBoards.on(g) && !TwoBoards.onBoard(g.board, p.hex, g.active, TwoBoards.current(g))) return false;   // on the card's board
    Flank f = playedIn(g);
    return f == null || g.oflanks(p.hex).contains(f);
  }
  static void marchNext(Game g) {
    Decision d = g.dec(Kind.SELECT_PIECE, g.active, "prompt.marchMove", g.active, g.epicCards[g.marchIdx], g.marchLeft);
    if (g.marchLeft > 0) for (Piece p : g.own(g.active)) if (marchable(g, p)) d.pieces.add(p.id);
    d.canDecline = true;
    if (d.pieces.isEmpty()) { marchDone(g); return; }
    g.decision = d;
  }
  static void marchAccept(Game g, Action a) {
    if (a.type == Action.Type.DECLINE) { marchDone(g); return; }
    if (a.type != Action.Type.SELECT_PIECE) throw g.err("err.notLegalNow");
    Piece p = g.piece(a.intArg(0));
    if (p.side != g.active || !marchable(g, p) || g.marchLeft <= 0) throw g.err("err.cannotOrder", Msg.p(p));
    if (p.inSquare()) { g.returnSquareCard(p); g.log("log.outOfSquare", Msg.p(p)); }   // optional rule
    p.ordered = true; p.march = true; p.orderCard = g.effective; p.orderIdx = g.marchIdx;
    if (p.isLeader() && g.unitAt(p.hex) != null) p.detachOrdered = true;   // an attached Leader detaches
    Piece rider = g.leaderAt(p.hex); if (!p.isLeader() && rider != null && rider.side == p.side && !rider.ordered) { rider.ordered = true; rider.march = true; rider.orderIdx = g.marchIdx; }
    g.marchLeft--;
    g.log("log.marchOrdered", g.active, Msg.p(p));
    marchNext(g);
  }
  static void marchDone(Game g) {
    int n = 0; for (Piece p : g.own(g.active)) if (p.march && p.orderIdx == g.marchIdx) n++;
    if (n == 0) {
      String seat = g.epicSeat != null && g.marchIdx < g.epicSeat.length && g.epicSeat[g.marchIdx] != null ? g.epicSeat[g.marchIdx] : "CIC";
      if (g.gmtDeck()) { g.starsUnused.add(seat); g.log("log.starsUnused", g.active, g.epicCards[g.marchIdx]); }
    }
    g.marchIdx = -1;
    g.beginMovement();
  }

  // ------------------------------------------------------------------ the initiative roll (6 and 8 players)

  /**
   * Commanders who got no card, or whose multi-section or Take Command card ordered nothing in their section, may each
   * roll 2 dice: Infantry / Cavalry / Artillery order one unit of that type, a Flag one unit to March Move, a Sabre one
   * unit next to the enemy to melee; a double also draws a Tactician card.
   */
  static boolean initiative(Game g) {
    if (g.initDone || !g.option(MARCH) || g.players() < 6 || g.epicCards == null) return false;
    if (GrandBattle.on(g) && !GrandBattle.first(g)) return false;   // Grand Battles (2025): no initiative roll
    g.initDone = true;
    List<String> q = new ArrayList<>();
    for (String seat : g.tacSeats()) {
      Flank f = sectionOfSeat(g, seat); if (f == null) continue;
      boolean got = false;
      for (int i = 0; i < g.epicCards.length; i++) if (seat.equals(g.epicSeat[i]) && !multi(g.epicCards[i]) && !g.epicCards[i].isTakeCommand()) got = true;
      if (got) continue;
      if (GrandBattle.on(g)) { if (Arrays.asList(g.epicSeat).contains(seat) || !GrandBattle.hand(g, g.active, seat).isEmpty()) continue; q.add(seat); continue; }   // first edition: no cards and none given
      boolean orderedHere = false;
      for (Piece p : g.own(g.active)) if (p.ordered && p.hex != null && g.board.flanks(p.hex, g.active).contains(f)) orderedHere = true;
      if (!orderedHere) q.add(seat);
    }
    if (q.isEmpty()) return false;
    g.push(new InitiativeProc(q));
    return true;
  }
  /** Grand Battles 1st edition, printed dice: a Sabre costs one of the roller's units a block (none ordered). */
  static boolean sabreLoss(Game g) { return GrandBattle.on(g) && !GrandBattle.newDice(g); }
  static final class InitiativeProc implements Game.Proc {
    final List<String> queue; String seat; List<Face> faces = new ArrayList<>(); boolean done;
    InitiativeProc(List<String> q) { queue = new ArrayList<>(q); }
    Flank section(Game g) { return sectionOf(g, seat); }
    static Flank sectionOf(Game g, String seat) { return sectionOfSeat(g, seat); }
    List<Integer> candidates(Game g, Face f) {
      List<Integer> l = new ArrayList<>(); Flank sec = section(g);
      for (Piece p : g.own(g.active)) {
        if (p.ordered || p.isLeader() || !g.onField(p) || Game.isGarrison(p) || FlankMarch.marchPiece(p) || !g.board.flanks(p.hex, g.active).contains(sec)) continue;
        switch (f) {
          case INFANTRY: if (p.arm() == Types.Arm.INFANTRY) l.add(p.id); break;
          case CAVALRY: if (p.arm() == Types.Arm.CAVALRY) l.add(p.id); break;
          case ARTILLERY: if (p.arm() == Types.Arm.ARTILLERY) l.add(p.id); break;
          case FLAG: if ((!p.inSquare() || g.option(MARCH_SQUARE) || Inspired.marchSquare(g)) && !g.tacUsedOn.contains(p.id) && !g.adjacentToEnemy(p.hex, p.side)) l.add(p.id); break;
          case SABRE: if (sabreLoss(g) || g.adjacentToEnemy(p.hex, p.side)) l.add(p.id); break;
          default:
        }
      }
      return l;
    }
    @Override public Decision run(Game g) {
      if (done) return null;
      while (true) {
        if (seat != null && !faces.isEmpty()) {
          Face f = faces.get(0); List<Integer> c = candidates(g, f);
          if (c.isEmpty()) { g.log("log.initNone", g.active, Msg.k("seat." + seat), Msg.k("face." + f.name())); faces.remove(0); continue; }
          boolean loss = f == Face.SABRE && sabreLoss(g);
          Decision d = g.dec(Kind.SELECT_PIECE, g.active, loss ? "prompt.initSabreLoss" : "prompt.initPick." + f.name(), g.active, Msg.k("seat." + seat));
          d.pieces.addAll(c); d.canDecline = !loss;
          return d;
        }
        if (queue.isEmpty()) { done = true; seat = null; g.beginMovement(); return null; }
        seat = queue.remove(0); faces.clear();
        Decision d = g.dec(Kind.RESPOND, g.active, "prompt.initiative", g.active, Msg.k("seat." + seat));
        d.options.add("INIT_ROLL"); d.options.add("INIT_NO");
        return d;
      }
    }
    @Override public boolean accept(Game g, Action a) {
      if (done) return false;
      if (faces.isEmpty()) {
        if (a.type != Action.Type.RESPOND) return false;
        if ("INIT_NO".equals(a.arg(0))) { g.log("log.initDeclined", g.active, Msg.k("seat." + seat)); seat = null; return true; }
        if (!"INIT_ROLL".equals(a.arg(0))) return false;
        List<Face> f = g.rollDice(2);
        g.rolls.add(new Combat.Roll(g.active, Msg.of("roll.initiative"), f, -1));
        g.log("log.initRoll", g.active, Msg.k("seat." + seat), Msg.dice(f));
        if (GrandBattle.on(g) && sabreLoss(g)) {   // first edition, printed dice: two Sabres lose no block and draw a Command card
          if (f.get(0) == Face.SABRE && f.get(1) == Face.SABRE) { f = new ArrayList<>(); GrandBattle.corpsDraw(g, g.active, seat, "log.gbInitTwoSabres"); }
        }
        else if (f.get(0) == f.get(1) && GrandBattle.on(g) && g.option(GrandBattle.GB1_DICE)) GrandBattle.corpsDraw(g, g.active, seat, "log.gbInitDouble");   // first edition, EPIC dice: a Command card
        if (GrandBattle.limitDue(g)) g.push(new GrandBattle.CorpsLimitProc(0));   // over the Community limit: discard down now (Q41)
        else if (f.get(0) == f.get(1) && g.gmtDeck()) { g.drawTactician(g.active, g.privateTac() ? seat : "CIC"); g.log("log.initDouble", g.active, Msg.k("seat." + seat)); }
        faces.addAll(f);
        return true;
      }
      Face f = faces.get(0);
      if (a.type == Action.Type.DECLINE) { if (f == Face.SABRE && sabreLoss(g)) return false; faces.remove(0); if (faces.isEmpty()) seat = null; return true; }
      if (a.type != Action.Type.SELECT_PIECE || !candidates(g, f).contains(a.intArg(0))) return false;
      Piece p = g.piece(a.intArg(0));
      if (f == Face.SABRE && sabreLoss(g)) {
        p.blocks--; g.log("log.initSabreLoss", g.active, Msg.p(p), p.blocks);
        if (p.blocks <= 0) g.eliminate(p, p.side.other(), "initiative");
        faces.remove(0); if (faces.isEmpty()) seat = null;
        return true;
      }
      p.ordered = true; p.extraOrder = true; p.orderIdx = g.epicIdx;
      if (f == Face.FLAG) { p.march = true; if (p.inSquare()) { g.returnSquareCard(p); g.log("log.outOfSquare", Msg.p(p)); } }
      if (f == Face.SABRE) { p.meleeOnly = true; p.moveDone = true; }
      Piece rider = g.leaderAt(p.hex); if (rider != null && rider.side == p.side) { rider.ordered = true; rider.extraOrder = true; rider.orderIdx = g.epicIdx; rider.march = p.march; if (p.meleeOnly) rider.moveDone = true; }
      g.log("log.initOrdered." + f.name(), g.active, Msg.p(p));
      faces.remove(0); if (faces.isEmpty()) seat = null;
      return true;
    }
  }

  // ------------------------------------------------------------------ end of turn

  /**
   * AF_DISCARD: the turn's cards other than the hand card go to the discards at the end of the turn. The hand card
   * (already discarded as the card played) is skipped wherever it lies: Force March ordered first ({@link #autoFirst})
   * puts it second, and before this the hand card was discarded twice and the Force March never (a card too many in
   * the deck and one lost; found with hidden hands, 27 Dec 2026). New games and upgradable.
   */
  static final String AF_DISCARD = "EPIC_AF_DISCARD";
  static void endTurnCards(Game g) {
    boolean skip = g.option(AF_DISCARD);
    for (int i = skip ? 0 : 1; i < g.epicCards.length; i++) {
      Card c = g.epicCards[i];
      if (c == null) continue;
      if (skip && c == g.played) { skip = false; continue; }   // (the hand card: discarded already)
      g.discard.add(c);
      if (endAs(g, i) == Card.ELAN) { g.reshuffleDiscards("log.elanReshuffle"); if (g.gmtDeck()) g.reshuffleTac(); }   // (hidden hands: the cards go back to the service's deck too)
    }
  }
  static boolean anyScout(Game g) {
    if (g.epicCards == null) return false;
    for (int i = 0; i < g.epicCards.length; i++) { Card c = g.epicCards[i]; if (c != null && endAs(g, i).isScout() && !g.drawsLost(c)) return true; }   // not one a Guerrilla Action stopped (before GU_ORDERS_ONLY)
    return false;
  }
  /**
   * CA_END (Mark's Counter-attack ruling of standard games, CA_COPY, now in Epic too; 22 Dec 2026, Epic v4 does the
   * same): a Counter-attack's end-of-turn actions are those of the card it copies (a Scout's two cards, Élan's reshuffle
   * and both sides' Tactician cards, the copied card's own Tactician draw). New games. Before: the Counter-attack's own.
   */
  static final String CA_END = "EPIC_CA_END";
  /** The card whose end-of-turn actions this turn's card i has: the card a Counter-attack copies (CA_END), else itself. */
  static Card endAs(Game g, int i) {
    Card c = g.epicCards == null || i < 0 || i >= g.epicCards.length ? null : g.epicCards[i];
    if (c != Card.COUNTER_ATTACK || !g.option(CA_END)) return c;
    Card copy = counterCopy(g, i);
    return copy != null ? copy : c;
  }
}

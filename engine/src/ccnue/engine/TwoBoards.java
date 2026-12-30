// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Msg;

import ccue.engine.Side;

import ccnue.engine.Board.Flank;
import ccnue.engine.Board.Hex;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * A Grand Battle with 2 or 4 players, Mark McGilchrist's way ("2 player LGB", commandsandcolors.net 2018; "4 Player LGB
 * variant", BGG 2020): the six sections form two boards of three - the side's left three and its right three - played
 * like two games side by side. Each card is played on one board and orders only there: a Section card in that section
 * of its board, a Tactic card any units on its board, Corps Command Stars on its board (a Section card's in its section).
 * A unit on the line between the boards may be ordered from either (not both).
 * Two players: the CIC plays his hand card and the Courier Rack card, one on each board; he holds the Corps Commanders'
 * Tactician cards (their total, halved, rounded up), Mother Russia dice, Iron Will and Guerrilla counters.
 * Four players: the CIC commands the left board and the sub-commander the right; each plays one card from his own hand
 * each turn, holds his own Tactician cards and draws his own Command card.
 * Option GBP:MCG (with PLAYERS:2 or 4). GBP:GG instead plays the board as three wide sections under the EPIC rules
 * (the alternative described by GG in the same thread).
 */
final class TwoBoards {
  private TwoBoards() {}

  static String mode(Game g) { for (String o : g.options) if (o.startsWith("GBP:")) return o.substring(4); return null; }
  static boolean on(Game g) { return g.board.isGrand() && "MCG".equals(mode(g)) && g.players() <= 4; }
  static boolean four(Game g) { return on(g) && g.players() == 4; }
  static boolean gg(Game g) { return g.board.isGrand() && "GG".equals(mode(g)) && g.players() <= 4; }
  /** A Grand Battle board played by 2 or 4 players (either way): side-level counts come from the Corps Commanders'. */
  static boolean small(Game g) { return on(g) || gg(g); }

  /** The board of a seat (four players): the CIC the side's left board, the sub-commander its right. */
  static int boardOf(String seat) { return "SUB".equals(seat) ? 1 : 0; }
  static String seatOf(int b) { return b == 1 ? "SUB" : "CIC"; }

  /**
   * The sections of a hex within board b (0 = side s's left board, 1 = its right), as side s sees them; empty when the
   * hex is not on that board. The boards meet on the centre line (doubled x 26): hexes there are on both.
   */
  static EnumSet<Flank> flanks(Board bd, Hex h, Side s, int b) {
    EnumSet<Flank> r = EnumSet.noneOf(Flank.class);
    int x = h.x(); boolean screenLeft = (b == 0) == (s == Side.BOTTOM);
    int[] cl = bd.sectionLines(), hl = bd.subLines();
    int centre = hl[1];
    if (screenLeft ? x > centre : x < centre) return r;
    int a = screenLeft ? hl[0] : cl[1], c = screenLeft ? cl[0] : hl[2];
    boolean sl = x <= a, mid = x >= a && x <= c, sr = x >= c;
    if (mid) r.add(Flank.CENTER);
    if (sl) r.add(s == Side.BOTTOM ? Flank.LEFT : Flank.RIGHT);
    if (sr) r.add(s == Side.BOTTOM ? Flank.RIGHT : Flank.LEFT);
    return r;
  }
  static boolean onBoard(Board bd, Hex h, Side s, int b) { return !flanks(bd, h, s, b).isEmpty(); }
  /** The boards a hex is on, for side s. */
  static List<Integer> boards(Board bd, Hex h, Side s) { List<Integer> l = new ArrayList<>(); for (int b = 0; b < 2; b++) if (onBoard(bd, h, s, b)) l.add(b); return l; }

  /** Two boards: card c on board b would find none of the pieces it names there while the side has some elsewhere (TYPE_SECTIONS). */
  static boolean typeBarred(Game g, Card c, int b) {
    if (!Epic.typeRule(g, c)) return false;
    for (Piece p : g.own(g.active)) if (Epic.ofType(p, c) && onBoard(g.board, p.hex, g.active, b)) return false;
    return true;
  }
  /** A Counter-attack that copies Force March: it needs a section of its board too (before, none was asked and it ordered nobody; TYPE_SECTIONS). */
  static boolean counterMarch(Game g, int i) { return g.option(Game.TYPE_SECTIONS) && g.epicCards[i] == Card.COUNTER_ATTACK && Epic.counterCopy(g, i) == Card.FORCE_MARCH; }
  /** Four players: the cards of a hand that may be played on board b (all of them when none may). */
  static List<Card> boardHand(Game g, List<Card> hand, int b) {
    List<Card> l = new ArrayList<>(); for (Card c : hand) if (!typeBarred(g, c, b)) l.add(c);
    return l.isEmpty() || l.size() == hand.size() ? hand : l;
  }
  /** Two players: the ways to lay the turn's cards on the two boards, no card on one without the pieces it names if it can be helped. */
  static List<String> boardOptions(Game g) {
    List<String> l = new ArrayList<>();
    for (int first = 0; first < 2; first++) {
      boolean ok = true; for (int i = 0; i < g.epicCards.length; i++) if (typeBarred(g, g.epicCards[i] == Card.COUNTER_ATTACK ? Epic.counterCopy(g, i) : g.epicCards[i], i == 0 ? first : 1 - first)) ok = false;
      if (ok) l.add(String.valueOf(first));
    }
    return l.isEmpty() ? Arrays.asList("0", "1") : l;
  }
  /** Two boards: the sections of its board Force March may be given: with TYPE_SECTIONS only those with infantry, if any has. */
  static List<Flank> marchSections(Game g, int i) {
    List<Flank> all = Arrays.asList(Flank.values());
    if (!g.option(Game.TYPE_SECTIONS) || g.epicBoard == null || i >= g.epicBoard.length) return all;
    EnumSet<Flank> with = EnumSet.noneOf(Flank.class);
    for (Piece p : g.own(g.active)) if (p.arm() == Types.Arm.INFANTRY && !FlankMarch.marchPiece(p)) with.addAll(flanks(g.board, p.hex, g.active, g.epicBoard[i]));
    if (g.epicCards[i] == Card.COUNTER_ATTACK && g.epicSec[i] == null) {   // the sections where it still copies Force March
      EnumSet<Flank> keep = EnumSet.noneOf(Flank.class);
      try { for (Flank f : with) { g.epicSec[i] = f; if (Epic.counterCopy(g, i) == Card.FORCE_MARCH) keep.add(f); } } finally { g.epicSec[i] = null; }
      if (!keep.isEmpty()) with = keep;
    }
    return with.isEmpty() ? all : new ArrayList<>(with);
  }
  /** The board the current card is played on, or -1. */
  static int current(Game g) { return g.epicBoard == null || g.epicIdx < 0 || g.epicIdx >= g.epicBoard.length ? -1 : g.epicBoard[g.epicIdx]; }

  // ------------------------------------------------------------------ set-up: the Battle Notes' Corps Commander numbers

  /** A Corps Commander number for a board: its own section's commander, and half of the centre's (the left board takes
   *  the odd one). Board -1: the whole side. */
  static int share(Game g, Side s, String key, int b) {
    Map<Flank, Map<String, Integer>> m = g.scenario.corps.get(s);
    if (m == null) return 0;
    int l = get(m, Flank.LEFT, key), c = get(m, Flank.CENTER, key), r = get(m, Flank.RIGHT, key);
    if (b < 0) return l + c + r;
    return b == 0 ? l + (c + 1) / 2 : r + c / 2;
  }
  static int get(Map<Flank, Map<String, Integer>> m, Flank f, String k) { Map<String, Integer> x = m.get(f); return x == null ? 0 : x.getOrDefault(k, 0); }
  /** Tactician cards: the Corps Commanders' total halved, rounded up (McGilchrist, two players); four players each half
   *  their board's share, rounded up; GG's way as two players. */
  static int tactician(Game g, Side s, int b) { int n = share(g, s, "tactician", b); return (n + 1) / 2; }

  // ------------------------------------------------------------------ the turn

  /** Two players: after the hand card and the rack card, which goes on which board ("0" the hand card on the left board,
   *  "1" on the right). */
  static void boardsDecision(Game g) {
    g.epicBoard = new int[g.epicCards.length];
    if (g.epicCards.length < 2) {   // one card only: the player picks its board
      Decision d = g.dec(Kind.ASSIGN, g.active, "prompt.mcgBoardOne", g.active, g.epicCards[0]);
      d.options.addAll(boardOptions(g)); d.cards.add(g.epicCards[0]);
      g.epicStage = 7; g.decision = d; return;
    }
    Decision d = g.dec(Kind.ASSIGN, g.active, "prompt.mcgBoards", g.active, g.epicCards[0], g.epicCards[1]);
    d.options.addAll(boardOptions(g)); d.cards.add(g.epicCards[0]); d.cards.add(g.epicCards[1]);
    g.epicStage = 7; g.decision = d;
  }
  static void boardsPick(Game g, Action a) {
    if (a.type != Action.Type.ASSIGN || !g.decision.options.contains(a.arg(0))) throw g.err("err.notLegalNow");
    int first = Integer.parseInt(a.arg(0));
    g.epicBoard[0] = first; if (g.epicBoard.length > 1) g.epicBoard[1] = 1 - first;
    for (int i = 0; i < g.epicCards.length; i++) g.log("log.mcgBoard", g.active, g.epicCards[i], Msg.k("mcg.board." + g.epicBoard[i]));
    g.epicStage = 0;
    afterBoards(g);
  }
  /** Section cards order in their section of the board; Force March asks which section; Tactic cards order across the board. */
  static void afterBoards(Game g) {
    for (int i = 0; i < g.epicCards.length; i++) {
      Card c = g.epicCards[i];
      if (c.section || c.takeCommandFlank() != null) continue;
      if (c == Card.FORCE_MARCH || c == Card.COUNTER_ATTACK) continue;   // asked when the card is ordered (Epic.nextSection)
      g.epicSec[i] = null;   // a Tactic card: any section of its board
    }
    Epic.nextSection(g);
  }

  /** Four players: the sub-commander plays one card from his own hand on the right board (the CIC's on the left). */
  static void subCard(Game g) {
    List<Card> h = GrandBattle.hand(g, g.active, "SUB");
    if (h.isEmpty()) { g.log("log.mcgSubNone", g.active); g.epicBoard = new int[] { 0 }; Epic.nextSection(g); return; }
    Decision d = g.dec(Kind.CHOOSE_CARD, g.active, "prompt.mcgSubCard", g.active);
    d.cards.addAll(boardHand(g, h, 1));
    g.epicStage = 8; g.gbSeat = "SUB";
    g.decision = d;
  }
  static void subPick(Game g, Action a) {
    if (a.type != Action.Type.CHOOSE_CARD) throw g.err("err.chooseCard");
    Card c = Card.valueOf(a.arg(0));
    List<Card> h = GrandBattle.hand(g, g.active, "SUB");
    if (!h.contains(c)) throw g.err("err.cardNotInHand");
    if (typeBarred(g, c, 1)) for (Card o : h) if (!o.isHidden() && !typeBarred(g, o, 1)) throw g.err("err.typeSection", c);
    g.subCommand = h.size(); h.remove(c);
    g.epicCards = new Card[] { g.epicCards[0], c }; g.epicSec = new Flank[2];
    g.epicSeat = new String[] { "CIC", "SUB" }; g.epicBoard = new int[] { 0, 1 };
    g.log("log.mcgSubPlays", g.active, c);
    g.gbSeat = null; g.epicStage = 0;
    afterBoards(g);
  }

  // ------------------------------------------------------------------ end of turn (four players)

  /** The sub-commander draws his own Command card (his Scout: see {@link SubScoutProc}). */
  static void endTurnDraws(Game g) {
    if (!four(g) || g.epicCards == null || g.epicCards.length < 2 || subScout(g)) return;
    g.drawTo(GrandBattle.hand(g, g.active, "SUB"));
    g.log("log.mcgSubDraw", g.active);
  }
  /** Four players: the sub-commander played a Scout card this turn (he draws two and keeps one, as a player does). */
  static boolean subScout(Game g) { return four(g) && g.epicCards != null && g.epicCards.length > 1 && g.epicCards[1] != null && g.epicCards[1].isScout(); }
  static final class SubScoutProc implements Game.Proc {
    List<Card> drawn; boolean done;
    @Override public Decision run(Game g) {
      if (done) return null;
      if (drawn == null) { drawn = new ArrayList<>(); g.drawTo(drawn); g.drawTo(drawn); }
      if (drawn.isEmpty()) { done = true; g.endTurn(); return null; }
      Decision d = g.dec(Kind.CHOOSE_CARD, g.active, "prompt.mcgSubScout", g.active);
      d.cards.addAll(drawn);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.CHOOSE_CARD) return false;
      Card keep = Card.valueOf(a.arg(0));
      if (!drawn.remove(keep)) return false;
      GrandBattle.hand(g, g.active, "SUB").add(keep); g.discard.addAll(drawn); drawn.clear();
      g.log("log.mcgSubKeeps", g.active);
      done = true; g.endTurn();
      return true;
    }
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Flank;
import ccue.engine.Side;
import java.util.*;

/**
 * A private copy of a game for an AI player's look-ahead (LookaheadBot). The copy shares nothing mutable with the
 * original: pieces are copied, every collection is copied, the board gets its own field works. It carries no history
 * and no log (an action the engine refuses leaves the copy useless: the caller abandons it), and its randomness comes
 * from the Random given, so a simulation never sees the real game's future dice or draws.
 *
 * <p>Only a game with no procedure in progress can be copied (the procedures of a melee, a retreat and the like hold
 * their own state and are not all copyable): {@link #copyable} says so. At a Command card, order, move or combat
 * decision that is the case.
 *
 * <p>Hidden information is not the copy's business: {@link #redeal} replaces what the copying side cannot see (the
 * other side's hands, the decks, the cards on the Square Tracks) with a fresh deal from the unseen cards.
 */
public final class GameCopy {
  private GameCopy() { }

  /** True when the game is in a state this class can copy. */
  static boolean copyable(Game g) { return g.procs.isEmpty() && g.decision != null && g.phase != Game.Phase.OVER; }

  static Game copy(Game s, Random rng) {
    if (!s.procs.isEmpty()) throw new IllegalStateException("A game with a procedure in progress cannot be copied");
    Game g = new Game(s.scenario, rng);
    g.pieces.clear(); for (Piece p : s.pieces) g.pieces.add(p.copy());
    g.lastFwStop = s.lastFwStop;
    g.elanPre = s.elanPre == null ? null : s.elanPre.clone();   // the hexes reached across field works by the last reach (move() reads it)
    for (Side sd : Side.values()) {
      g.hands.put(sd, new ArrayList<>(s.hands.get(sd))); g.squareTrack.put(sd, s.squareTrack.get(sd).clone());
      g.banners.put(sd, s.banners.get(sd)); g.bannerLog.put(sd, new ArrayList<>(s.bannerLog.get(sd))); g.bannerTrack.put(sd, new ArrayList<>(s.bannerTrack(sd)));
      g.tacHands.put(sd, new ArrayList<>(s.tacHands.get(sd))); g.tacOwner.put(sd, new ArrayList<>(s.tacOwner.get(sd)));
    }
    g.tacSeat = s.tacSeat;
    g.hh = s.hh == null ? null : s.hh.copy();   // hidden hands: the stand-ins and what has been shown
    g.deck.clear(); g.deck.addAll(s.deck); g.discard.clear(); g.discard.addAll(s.discard);
    g.tacDeck.clear(); g.tacDeck.addAll(s.tacDeck); g.tacDiscard.clear(); g.tacDiscard.addAll(s.tacDiscard); g.tacUsedOn.clear(); g.tacUsedOn.addAll(s.tacUsedOn);
    g.tacOn.clear(); for (Map.Entry<Integer, List<Tactician>> e : s.tacOn.entrySet()) g.tacOn.put(e.getKey(), new ArrayList<>(e.getValue()));
    g.squareAtStart.clear(); g.squareAtStart.addAll(s.squareAtStart); g.retreat2If.clear(); g.retreat2If.putAll(s.retreat2If); g.ignore1If.clear(); g.ignore1If.putAll(s.ignore1If);
    g.endReason = s.endReason;
    g.objHeld.clear(); g.objHeld.putAll(s.objHeld); g.objTaken.clear(); g.objTaken.addAll(s.objTaken); g.objStart.clear(); g.objStart.addAll(s.objStart); g.objEver.clear(); g.objEver.addAll(s.objEver);
    g.flankPos = s.flankPos; g.flankStage = s.flankStage; g.flankOrdersDone = s.flankOrdersDone; g.cardDecisionPending = s.cardDecisionPending;
    g.attackFrom = s.attackFrom; g.iflMover = s.iflMover;
    g.ironWill.clear(); g.ironWill.putAll(s.ironWill); g.guerrilla.clear(); g.guerrilla.putAll(s.guerrilla); g.guerrillaPool.clear(); g.guerrillaPool.putAll(s.guerrillaPool);
    g.exited.clear(); g.exited.putAll(s.exited);
    g.marks.clear(); g.marks.putAll(s.marks); g.dsp = s.dsp == null ? null : s.dsp.copy();
    g.lastPlayed.clear(); g.lastPlayed.putAll(s.lastPlayed); g.lastSection.clear(); g.lastSection.putAll(s.lastSection);
    g.lastEpicCards.clear(); g.lastEpicCards.putAll(s.lastEpicCards); g.lastEpicSecs.clear(); g.lastEpicSecs.putAll(s.lastEpicSecs);
    g.firstStrikeDraws.clear(); g.firstStrikeDraws.addAll(s.firstStrikeDraws); g.solo = s.solo == null ? null : s.solo.copy();
    g.fsSkip.clear(); g.fsSkip.putAll(s.fsSkip); g.fsSkipLeft.clear(); g.fsSkipLeft.putAll(s.fsSkipLeft); g.fsSkipTurn.clear(); g.fsSkipTurn.putAll(s.fsSkipTurn); g.bbTurn.clear(); g.bbTurn.putAll(s.bbTurn); g.fsSkippedTurn.clear(); g.fsSkippedTurn.putAll(s.fsSkippedTurn);
    g.standing.clear(); for (Map.Entry<Side, TreeMap<String, String>> e : s.standing.entrySet()) g.standing.put(e.getKey(), new TreeMap<>(e.getValue()));
    // procs: none (checked above); history, log, logMsgs, logMark, rolls, chainHeads: left empty (a record, not state the rules read)
    g.board.copyFieldWorks(s.board);
    if (s.marks.containsKey("RAFT_DOWN")) g.board.copyMap(s.board);   // WO02: the raft bridge destroyed (SCEN_1117)
    g.active = s.active; g.turn = s.turn; g.phase = s.phase; g.winner = s.winner;
    g.lastTurn = s.lastTurn; g.turnStartRec = s.turnStartRec; g.catchUp = s.catchUp; g.overAtStart = s.overAtStart; g.overStartGain = s.overStartGain; g.catchUpLocked.clear(); g.catchUpLocked.addAll(s.catchUpLocked);
    g.played = s.played; g.playedDiscarded = s.playedDiscarded; g.tcAutoDetach = s.tcAutoDetach; g.effective = s.effective; g.command = s.command; g.forceMarchFlank = s.forceMarchFlank;
    g.decision = copy(s.decision); g.overrides = s.overrides; g.manual.clear(); g.manual.addAll(s.manual); g.supervised.clear(); g.supervised.addAll(s.supervised); g.manualCards = s.manualCards; g.overrideHold = s.overrideHold;
    g.elanInf = s.elanInf; g.elanCav = s.elanCav; g.elanArt = s.elanArt; g.elanLdr = s.elanLdr; g.rallyLeft = s.rallyLeft == null ? null : s.rallyLeft.clone();
    g.scoutDraw = new ArrayList<>(s.scoutDraw); g.shortSupplyPiece = s.shortSupplyPiece; g.tcLeader = s.tcLeader;
    g.tacBeforeDone = s.tacBeforeDone; g.tacAfterDone = s.tacAfterDone; g.tacEndDone = s.tacEndDone; g.pendingAfterWindow = s.pendingAfterWindow; g.endHeld = s.endHeld;
    g.it = s.it == null ? null : s.it.copy();
    g.rack.clear(); g.rack.addAll(s.rack); g.epicCards = s.epicCards == null ? null : s.epicCards.clone(); g.epicCopy = s.epicCopy == null ? null : s.epicCopy.clone(); g.epicSec = s.epicSec == null ? null : s.epicSec.clone(); g.epicRackFirst = s.epicRackFirst; g.epicHandSec = s.epicHandSec; g.epicRackSec = s.epicRackSec; g.epicRackWasFirst = s.epicRackWasFirst;
    g.epicIdx = s.epicIdx; g.epicStage = s.epicStage; g.epicSecIdx = s.epicSecIdx;
    g.corpsHands.clear();
    for (Map.Entry<Side, EnumMap<Flank, List<Card>>> e : s.corpsHands.entrySet()) {
      EnumMap<Flank, List<Card>> m = new EnumMap<>(Flank.class);
      for (Map.Entry<Flank, List<Card>> f : e.getValue().entrySet()) m.put(f.getKey(), new ArrayList<>(f.getValue()));
      g.corpsHands.put(e.getKey(), m);
    }
    g.epicBoard = s.epicBoard == null ? null : s.epicBoard.clone(); g.subCommand = s.subCommand;
    g.guUsed = s.guUsed; g.guAsked = s.guAsked; g.scoutOne = s.scoutOne; g.subScoutDone = s.subScoutDone; g.guAskedFor = s.guAskedFor; g.handGrowDone = s.handGrowDone;
    g.epicOwn = s.epicOwn == null ? null : s.epicOwn.clone(); g.epicCmd = s.epicCmd == null ? null : s.epicCmd.clone(); g.epicHalf = s.epicHalf == null ? null : s.epicHalf.clone();
    g.gbQueue.clear(); g.gbQueue.addAll(s.gbQueue); g.gbPlayed.clear(); g.gbPlayed.addAll(s.gbPlayed); g.gbSeat = s.gbSeat;
    g.squareOwner.clear(); g.squareOwner.putAll(s.squareOwner); g.hotSeats.clear(); g.hotSeats.putAll(s.hotSeats); g.visits.clear(); g.visits.putAll(s.visits);
    g.marchIdx = s.marchIdx; g.marchDoneFor = s.marchDoneFor; g.marchLeft = s.marchLeft; g.initDone = s.initDone; g.otmOn = s.otmOn; g.otmDone = s.otmDone; g.otmLeft = s.otmLeft; g.starsUnused.clear(); g.starsUnused.addAll(s.starsUnused);
    g.options.clear(); g.options.addAll(s.options);
    g.epicSeat = s.epicSeat == null ? null : s.epicSeat.clone(); g.seatIdx = s.seatIdx;
    g.extras.clear(); g.extras.addAll(s.extras); g.natSeat.clear(); g.natSeat.putAll(s.natSeat);
    g.dealDiscardDone = s.dealDiscardDone; g.dealDeferred = s.dealDeferred; g.dealLast = s.dealLast; g.battleBegun = s.battleBegun; g.redeployAsked = s.redeployAsked;
    // found missing by GameCopyFieldTest (6 Nov 2026): the barricade and Hungarian asks, the paid groups, the lost hands
    g.barricadeDown = s.barricadeDown; g.barricadeAsked = s.barricadeAsked; g.hungarianAsked = s.hungarianAsked;
    g.groupPaid.clear(); g.groupPaid.addAll(s.groupPaid); g.handLost.clear(); g.handLost.putAll(s.handLost);
    g.firstCard.clear(); g.firstCard.putAll(s.firstCard); g.firstCardAsked = s.firstCardAsked; g.conscriptAsked = s.conscriptAsked; g.turnEndDone = s.turnEndDone; g.timeline = s.timeline; g.forcePos = s.forcePos; g.forceTurn = s.forceTurn;   // SCEN_1113
    return g;
  }

  static Decision copy(Decision d) {
    if (d == null) return null;
    Decision c = new Decision(d.kind, d.side, d.msg, d.prompt);
    c.hexes.addAll(d.hexes); c.pieces.addAll(d.pieces); c.cards.addAll(d.cards); c.options.addAll(d.options); c.max = d.max; c.canDecline = d.canDecline;
    return c;
  }

  /**
   * Hidden information from the viewpoint of one side: the other side's Command and Tactician hands, both decks and
   * the cards on both Square Tracks are dealt afresh from the cards the side cannot see (the sizes of everything stay
   * as they are). The side's own hands, the discards and the battlefield are untouched.
   */
  /**
   * The all-seeing development bot's sample (Mark, 12 Nov 2026: a test tool, rated against the other bots; never a
   * stand-in, a coach, or in a game with a human opponent): the other side's hands and the Square Track cards stay as
   * they are, seen; only the decks are shuffled, so it still cannot know the next draw. Dice are never read either way.
   */
  static void shuffleDecks(Game g, Random r) {
    List<Card> pool = new ArrayList<>(g.deck); Collections.sort(pool); Collections.shuffle(pool, r); g.deck.clear(); g.deck.addAll(pool);
    if (g.gmtDeck()) { List<Tactician> tp = new ArrayList<>(g.tacDeck); Collections.sort(tp); Collections.shuffle(tp, r); g.tacDeck.clear(); g.tacDeck.addAll(tp); }
  }
  static void redeal(Game g, Side me, Random r) {
    Side o = me.other();
    List<Card> pool = new ArrayList<>(g.deck); pool.addAll(g.hands.get(o));
    List<int[]> trackSlots = new ArrayList<>();
    // only the other side's Square Track is hidden: the cards on our own we placed ourselves (Mark, 12 Nov 2026: perfect
    // awareness of our own cards)
    { Card[] t = g.squareTrack.get(o); for (int i = 0; i < t.length; i++) if (t[i] != null) { pool.add(t[i]); trackSlots.add(new int[] { o.ordinal(), i }); } }
    Collections.sort(pool);   // the real order (deck order, the other hand) is hidden too: shuffle from a fixed order (NoPeekTest)
    Collections.shuffle(pool, r);
    int k = 0;
    for (int[] ts : trackSlots) g.squareTrack.get(Side.values()[ts[0]])[ts[1]] = pool.get(k++);
    List<Card> oh = g.hands.get(o); int n = oh.size(); oh.clear(); for (int i = 0; i < n; i++) oh.add(pool.get(k++));
    g.deck.clear(); g.deck.addAll(pool.subList(k, pool.size()));
    if (g.gmtDeck()) {
      List<Tactician> tp = new ArrayList<>(g.tacDeck); tp.addAll(g.tacHands.get(o));
      Collections.sort(tp);
      Collections.shuffle(tp, r);
      List<Tactician> th = g.tacHands.get(o); int m = th.size(); th.clear(); for (int i = 0; i < m; i++) th.add(tp.get(i));
      g.tacDeck.clear(); g.tacDeck.addAll(tp.subList(m, tp.size()));
    }
  }

  /**
   * The solo role's firewall (Mark, 18 Dec 2026): a person's fellow commanders, played by bots, never see the Tactician
   * cards the person's own seats hold. On a copy, those cards are dealt again at random from the cards no one on this
   * side can see (the Tactician deck), each to the same seat.
   */
  public static void hideSeats(Game g, Side side, Set<String> seats, Random r) {
    if (!g.gmtDeck() || seats.isEmpty()) return;
    List<Tactician> h = g.tacHands.get(side); List<String> o = g.tacOwner.get(side);
    List<Integer> at = new ArrayList<>(); List<Tactician> pool = new ArrayList<>(g.tacDeck);
    for (int i = 0; i < h.size(); i++) if (seats.contains(o.get(i))) { at.add(i); pool.add(h.get(i)); }
    if (at.isEmpty()) return;
    Collections.sort(pool); Collections.shuffle(pool, r);
    for (int k = 0; k < at.size(); k++) h.set(at.get(k), pool.get(k));
    g.tacDeck.clear(); g.tacDeck.addAll(pool.subList(at.size(), pool.size()));
  }
}

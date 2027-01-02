// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.GameError;
import ccue.engine.Fair;

import ccue.engine.Side;
import ccue.engine.Msg;

import ccnue.engine.Board.*;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.function.Consumer;

/**
 * The rules engine. A game is fully determined by its scenario text plus the list of encoded actions
 * (each carrying its own recorded randomness), so saves, network play, logs and undo all reduce to replay.
 */
public final class Game {
  static {   // core's shared pieces, set for this module (cc-ue-core engine split, v0.2.0)
    ccue.engine.Fair.SERVICE_MODULE = "CCNue";
    ccue.engine.Fair.addKey(System.getProperty("ccnue.diceKey"));   // the module's own test-key setting
    ccue.engine.Msg.english = m -> Text.EN.render(null, m);
  }
  public enum Phase { CARD, ORDER, MOVE, COMBAT, END, OVER }

  /** The scenario (games started before SCEN_1110 play its {@link Scenario#legacy} form from the start). */
  public Scenario scenario;
  public final Board board;
  final List<Piece> pieces = new ArrayList<>();
  final EnumMap<Side, List<Card>> hands = new EnumMap<>(Side.class);
  final List<Card> deck = new ArrayList<>(), discard = new ArrayList<>();
  /** GMT deck: the Tactician deck, its discards, each side's Tactician hand (hidden from the opponent), and the pieces
   *  (lone Leaders, units with or without a Leader) a Tactician card has been played on this turn: one card per piece. */
  final EnumMap<Side, List<Tactician>> tacHands = new EnumMap<>(Side.class);
  /** The seat holding each card of tacHands (same order): "CIC" unless Tactician hands are private (EPIC 6 and 8 players). */
  final EnumMap<Side, List<String>> tacOwner = new EnumMap<>(Side.class);
  /** The seat whose Tactician card is being played (private hands), for effects that follow it (Capable Tactician). */
  String tacSeat;
  final List<Tactician> tacDeck = new ArrayList<>(), tacDiscard = new ArrayList<>();
  final Set<Integer> tacUsedOn = new TreeSet<>();
  /** The Tactician cards played this turn on each piece (by either side), for the screen: the unit's hover shows the card
   *  it benefits from (#177). Kept with the turn's record, so a catch-up shows them as the turn ended. */
  final Map<Integer, List<Tactician>> tacOn = new TreeMap<>();
  /** Units the scenario starts in square (their cards go to the track at the deal). */
  final List<Integer> squareAtStart = new ArrayList<>();
  /** Units that retreat 2 hexes a flag only with a scenario option ("retreat2=OPTION", EPIC21 Quatre Bras). */
  final Map<Integer, String> retreat2If = new TreeMap<>();
  /** Units that ignore one more flag with an option (unit flag ignore1=OPTION; GX01: the Duchy of Warsaw). */
  final Map<Integer, String> ignore1If = new TreeMap<>();
  final EnumMap<Side, Card[]> squareTrack = new EnumMap<>(Side.class);
  final EnumMap<Side, Integer> banners = new EnumMap<>(Side.class);
  final EnumMap<Side, List<Msg>> bannerLog = new EnumMap<>(Side.class);
  /** Why the game ended (results recording, cc-ue-core docs/results-hooks.md): "banners", "objective" (temporary
   *  objective banners decided it) or "concession"; null while it goes on. A record only: no rule reads it. */
  String endReason;
  public String endReason() { return endReason; }
  /** Why each of a side's permanent banners was gained, in order. */
  public List<Msg> bannerLog(Side s) { return Collections.unmodifiableList(bannerLog.get(s)); }
  /**
   * The Victory Banner track (Mark, 9 Nov 2026): each banner a side has won, in order, parallel to {@link #bannerLog}:
   * the unit or leader it came from (its nation and unit code, "LDR" for a leader; null for an objective or other
   * banner), that unit's strength when it was eliminated, and the turn (0 when not known: converted games). Display
   * only; no rule reads it.
   */
  public static final class BannerMark {
    public final Nation nation; public final String unit; public final int strength, turn; public final Msg why;
    /** A permanent objective's banner: the objective's hex; else null. */
    public Hex hex;
    /** The eliminated piece this banner was paid for (0: none): its block can be taken off the track again (Rules OFF). */
    public int pieceId;
    public BannerMark(Nation nation, String unit, int strength, int turn, Msg why) { this.nation = nation; this.unit = unit; this.strength = strength; this.turn = turn; this.why = why; }
  }
  /** The temporary objective banners side s holds now, each {objective, hex, banners}, in scenario order. */
  public List<Object[]> temporaryBanners(Side s) {
    List<Object[]> out = new ArrayList<>();
    for (Map.Entry<String, Integer> e : new TreeMap<>(heldView()).entrySet()) {
      String[] k = e.getKey().split(":");
      if (!k[1].equals(s.name()) || e.getValue() <= 0) continue;
      Scenario.Objective o = scenario.objectives.get(Integer.parseInt(k[0]));
      out.add(new Object[] { o, k.length > 2 ? Board.parse(k[2]) : o.hexes.get(0), e.getValue() });
    }
    return out;
  }
  transient Hex bannerHex;
  final EnumMap<Side, List<BannerMark>> bannerTrack = new EnumMap<>(Side.class);
  public List<BannerMark> bannerTrack(Side s) { List<BannerMark> l = bannerTrack.get(s); return l == null ? Collections.<BannerMark>emptyList() : Collections.unmodifiableList(l); }
  /** The piece whose elimination is paying the banner(s) now, for the track. */
  private transient Piece bannerPiece;
  /** Temporary objective banners held: key "objective#:SIDE[:hex]" -> banners. */
  final Map<String, Integer> objHeld = new TreeMap<>();
  /** Permanent objectives already scored. */
  final Set<String> objTaken = new TreeSet<>();
  /** Objective banners held from the start of the battle (kept until the enemy gains the objective). */
  final Set<String> objStart = new TreeSet<>();
  /** Objective banners a side has ever held ("index:SIDE"): a retake= objective is worth more once the enemy held it. */
  final Set<String> objEver = new TreeSet<>();
  /** GX02 Prussian Flank March (FlankMarch): the marker's place on its path (-1 none); stage 0 marching, 1 deployed this
   *  turn, 2 part of the battle; the order roll made this turn; the Command card decision waits for the march roll. */
  int flankPos = -1, flankStage; boolean flankOrdersDone, cardDecisionPending;
  /** Attacker's hex for the attack being resolved (field works protect only against attacks through them). */
  Hex attackFrom;
  /** IFL_ENGINE: the piece moved last this turn while no other piece has moved and no battle has been declared since
   *  (the unit "currently moving"), or -1. */
  int iflMover = -1;
  final EnumMap<Side, Integer> ironWill = new EnumMap<>(Side.class);
  final EnumMap<Side, Integer> guerrilla = new EnumMap<>(Side.class), guerrillaPool = new EnumMap<>(Side.class);
  final EnumMap<Side, Integer> exited = new EnumMap<>(Side.class);
  final EnumMap<Side, Card> lastPlayed = new EnumMap<>(Side.class);
  /** EPIC / Grand Battles: the section each side's last card was played in (a Counter-Attack copying it plays there). */
  final EnumMap<Side, Flank> lastSection = new EnumMap<>(Side.class);
  /** EPIC: both cards each side played on its last turn, and the section each was played in (FIX_1111: a Counter-attack
   *  copies the one played in the section facing its own). */
  final EnumMap<Side, Card[]> lastEpicCards = new EnumMap<>(Side.class);
  final EnumMap<Side, Flank[]> lastEpicSecs = new EnumMap<>(Side.class);
  final List<Side> firstStrikeDraws = new ArrayList<>();
  /** A solitaire card system (Power of Three), or null. */
  public Solo solo;
  /**
   * Standing reaction choices (Mark, 3 Nov 2026), per side. fsSkip: 0 ask, 1 skip the next N pauses (fsSkipLeft),
   * 2 skip for the rest of turn fsSkipTurn, 3 skip until the player asks again. bbTurn: battle back without asking
   * during that turn. They come from the player's own answers (actions), so every client agrees.
   */
  final EnumMap<Side, Integer> fsSkip = new EnumMap<>(Side.class), fsSkipLeft = new EnumMap<>(Side.class), fsSkipTurn = new EnumMap<>(Side.class), bbTurn = new EnumMap<>(Side.class);
  /** The turn in which a hidden reaction of that side was last left unasked by its standing choice (Combat.fsSkipped). */
  final EnumMap<Side, Integer> fsSkippedTurn = new EnumMap<>(Side.class);
  /**
   * Standing instructions (CCN 5.2, the v4 profile, audit fix 6, Mark 23 Nov 2026: "standing instructions set at the
   * start ... that the engine applies"), per side: SQUARE and RETIRE (ASK, ALWAYS or NEVER) and CARDS (ASK or NEVER: no
   * reaction cards, so no pause for them). Set by the side's own SETTING|side|STANDING|key|value, so every client agrees
   * and the log shows them; an absent player's choice is then made as he said.
   */
  final EnumMap<Side, TreeMap<String, String>> standing = new EnumMap<>(Side.class);
  public static final List<String> STANDING_KEYS = Arrays.asList("SQUARE", "RETIRE", "CARDS");
  /** This side's standing instruction for key (ASK when none). */
  public String standing(Side s, String key) { TreeMap<String, String> m = standing.get(s); return m == null ? "ASK" : m.getOrDefault(key, "ASK"); }
  final Deque<Proc> procs = new ArrayDeque<>();
  final List<Action> history = new ArrayList<>();
  final List<String> log = new ArrayList<>();       // English (tests, logs on disk)
  final List<Msg> logMsgs = new ArrayList<>();      // rendered by each client in its own language
  /** For each log line: ' ' no randomness, 'S' from a secured roll or draw, 'U' from an unsecured one. */
  final List<Character> logMark = new ArrayList<>();
  /** For each log line: the history step (action index) it was written in, -1 outside any action (#183). */
  final List<Integer> logStep = new ArrayList<>();
  /** For each history step: the side whose action it was (the side deciding, or the side named by an override), or null. */
  final List<Side> stepActor = new ArrayList<>();
  /** Steps that showed hidden information without dice or a draw (a face-down card turned up, S116's first cards):
   *  Undo, Back and Reset stop there as at a roll (Mark, 3 Dec 2026: "No undo of hidden information"). */
  final java.util.Set<Integer> stepShown = new java.util.HashSet<>();
  boolean shownNow;
  /** Hidden information is being shown in the step now applied: it cannot be undone. */
  void shown() { shownNow = true; }
  /** For each history step: {the side's turn number as the log shows it, the phase (1 Card .. 5 End, 6 over)} when it
   *  began. A record for the logs' game-position index (t3.2.57, Mark 11 Nov 2026); no rule reads it. */
  final List<int[]> stepPos = new ArrayList<>();
  /** Games started from 0.1.20: each action's randomness comes from one seed (see Action). */
  static final String SEEDED = "SEEDED";
  /** Secure dice: for each responder commitment, the last link used in this game (links must move on down the chain). */
  final Map<String, String> chainHeads = new TreeMap<>();
  public final List<Combat.Roll> rolls = new ArrayList<>(); // dice shown to the UI, newest last
  /** Index into rolls where the current turn and the current battle began (for the combat window; rebuilt on replay). */
  public int turnRollStart, battleRollStart;

  Side active; int turn; Phase phase = Phase.CARD; Side winner;
  /**
   * Catch-up (Mark, 3 Nov 2026): a side completes what it was still entitled to in its last turn, under that turn's
   * Command card, until the other side plays its Command card. lastTurn is the turn as it ended; turnStartRec the
   * objectives as they stood before the current turn's start-of-turn checks (undone for the catch-up, redone on Resume).
   */
  TurnRecord lastTurn; StartRecord turnStartRec; boolean catchUp, overAtStart; int overStartGain; final Set<Integer> catchUpLocked = new TreeSet<>();
  Card played, effective; int command; Flank forceMarchFlank;
  Decision decision;
  int overrides;
  /** A count agreed for the roll a step is waiting on (CCN 5.2 dice ribbon, Mark 22 Nov 2026: a count other than the
   *  rules', approved by the opponent before the dice are thrown): {piece that rolls, dice}, or null. Set by the DICE
   *  override, used by that piece's next roll, and gone when the combat is over. */
  int[] agreedDice;
  /** The sides playing in Manual (#282, Mark 12-13 Nov 2026): their actions are not checked against the rules; each is a
   *  logged override. Set and ended by the MANUAL override. */
  final java.util.EnumSet<Side> manual = java.util.EnumSet.noneOf(Side.class);
  /** Is side s playing in Manual? */
  public boolean manual(Side s) { return s != null && manual.contains(s); }
  /** Is any side in Manual (the computer does not play then)? */
  public boolean anyManual() { return !manual.isEmpty(); }
  /** Supervised Manual (#282 stage 3): the sides in Manual whose moves the rules monitor checks and reports in the log. */
  final java.util.EnumSet<Side> supervised = java.util.EnumSet.noneOf(Side.class);
  public boolean supervised(Side s) { return s != null && supervised.contains(s); }
  /** The Command cards counted when Manual began (the return-to-rules check: every card accounted for), or -1. */
  int manualCards = -1;
  /** Every Command card the game knows of now: the deck, the discards, the hands, the square tracks and the card in play. */
  public int commandCardsCounted() {
    int n = deck.size() + discard.size() + scoutDraw.size() + rack.size();
    for (Side sd : Side.values()) { n += hands.get(sd).size(); for (Card c : squareTrack.get(sd)) if (c != null) n++; }
    for (EnumMap<Flank, List<Card>> m : corpsHands.values()) for (List<Card> l : m.values()) n += l.size();
    // the cards in play: until the end of the turn puts them in the discards (by identity, not by a twin already there:
    // function tests, 18 Nov 2026), with an Epic or Grand Battle turn's other cards
    if (played != null && !playedDiscarded) {
      n++;
      if (epicCards != null) for (int i = 1; i < epicCards.length; i++) if (epicCards[i] != null) n++;
    }
    if (epicRackFirst != null && played == null) n++;   // taken from the Courier Rack first, before the hand card (EPIC_ONEPASS)
    return n;
  }
  /** The card in play has gone to the discards (the end of the turn); false from the next card play. */
  boolean playedDiscarded;
  /**
   * The return-to-rules check (#282): before Manual ends, the battlefield and the cards must be a position the rules can
   * go on from: one unit and one Leader at most in a hex, every unit's blocks within its strength, every Command card
   * accounted for (as many as when Manual began). Empty when all is well.
   */
  public List<Msg> returnCheck() {
    List<Msg> l = new ArrayList<>();
    Map<Hex, Integer> units = new HashMap<>(), leaders = new HashMap<>();
    for (Piece p : pieces) if (!p.gone && p.hex != null) (p.isLeader() ? leaders : units).merge(p.hex, 1, Integer::sum);
    for (Map.Entry<Hex, Integer> e : units.entrySet()) if (e.getValue() > 1) l.add(Msg.of("check.twoUnits", e.getKey()));
    for (Map.Entry<Hex, Integer> e : leaders.entrySet()) if (e.getValue() > 1) l.add(Msg.of("check.twoLeaders", e.getKey()));
    for (Piece p : pieces) { if (p.gone || p.isLeader()) continue; int max = p.maxBlocks(); if (p.blocks < 1 || p.blocks > max) l.add(Msg.of("check.blocks", Msg.p(p), p.blocks, max)); }
    if (manualCards >= 0 && commandCardsCounted() != manualCards) l.add(Msg.of("check.cards", commandCardsCounted(), manualCards));
    return l;
  }
  /** The actions (1-based, inclusive) played with a side in Manual, as "n–m" (an open span runs to the last action). */
  public List<String> manualSpans() {
    List<String> out = new ArrayList<>(); int on = -1; java.util.EnumSet<Side> m = java.util.EnumSet.noneOf(Side.class);
    for (int i = 0; i < history.size(); i++) {
      Action a = history.get(i);
      if (a.type != Action.Type.OVERRIDE || a.args.size() < 4 || !"MANUAL".equals(a.arg(1))) continue;
      Side sd; try { sd = Side.valueOf(a.arg(2)); } catch (RuntimeException e) { continue; }
      boolean was = !m.isEmpty();
      if ("0".equals(a.arg(3))) m.remove(sd); else m.add(sd);
      if (!was && !m.isEmpty()) on = i + 1;
      if (was && m.isEmpty()) { out.add(on + "\u2013" + (i + 1)); on = -1; }
    }
    if (on > 0) out.add(on + "\u2013" + history.size());
    return out;
  }
  // tactic-card bookkeeping
  int elanInf, elanCav, elanArt, elanLdr; int[] rallyLeft; List<Card> scoutDraw = new ArrayList<>();
  Integer shortSupplyPiece;
  /** Take Command: the Leader the card was issued to (null: none chosen yet, or the one-unit alternative). */
  Integer tcLeader;
  /** TC_REVERT: the command's Leader was ordered to detach by the switch of TC_1115 (an order taken back from a unit), not
   *  by the player: ordering another unit takes that order back from him. */
  boolean tcAutoDetach;
  /** GMT deck: the turn's Tactician windows already offered, and which one is open (1 after orders, 2 before orders, 3 end of turn). */
  boolean tacBeforeDone, tacAfterDone, tacEndDone; int pendingAfterWindow;
  /** Inspired Tacticians v6 (option IT6): the Personality cards in play, or null. */
  Inspired.State it;
  /** Community options' counters and markers (Community: The Grumblers' tokens and card). */
  final Map<String, Integer> marks = new TreeMap<>();
  /** Dispatches (Community option): the Dispatches in play and the Commanders in Chief's markers; null until used. */
  Dispatches.State dsp;
  /** Leaders of Honor in play, for the display (Inspired Tacticians): one row each, {side, card name, leader, fatigued,
   *  coup used, out of play, Inspired Action card, Front cap, Signature Action, Coup de Main, tucked card held}. */
  public List<Object[]> honorCards() {
    List<Object[]> l = new ArrayList<>();
    if (it == null) return l;
    for (Inspired.Honor h : it.honors.values()) {
      Inspired.Profile pr = h.profile(); if (pr == null) continue;
      l.add(new Object[] { h.side, h.name, piece(h.leader), h.fatigued, h.coupUsed, h.discarded || piece(h.leader).gone, pr.inspired, pr.cap, pr.sig, pr.coup, h.tucked != null });
    }
    return l;
  }
  // EPIC: Courier Rack, the turn's two cards, the sections chosen for Tactic cards, the card being ordered
  final List<Card> rack = new ArrayList<>();
  Card[] epicCards; Flank[] epicSec; int epicIdx = -1, epicStage, epicSecIdx;
  /** EPIC_ONEPASS: the Courier Rack card taken before the hand card (null: none), the sections given with the two cards
   *  as they were played (null: none given), and whether the rack card came first this turn. */
  Card epicRackFirst; Flank epicHandSec, epicRackSec; boolean epicRackWasFirst;
  /** Grand Battles: each Corps Commander's Command cards; this turn's cards played from a commander's own hand, the
   *  "Equal to Command" count of each card, the half each card is limited to (-1 both), the commanders still to
   *  choose their own card, the one choosing now, and those who played their own (each draws one at the end). */
  final EnumMap<Side, EnumMap<Flank, List<Card>>> corpsHands = new EnumMap<>(Side.class);
  /** McGilchrist's two boards: the board each card is played on (0 the side's left, 1 its right); four players: the
   *  sub-commander's hand size when he played (Equal to Command). */
  int[] epicBoard; int subCommand;
  /** EPIC Guerrilla Action this turn: a counter spent, the last card asked about, the Scout-gain question asked, and a
   *  counter taken instead of the Scout's second card; four players on two boards: the sub-commander's Scout choice made. */
  boolean guUsed, guAsked, scoutOne, subScoutDone; int guAskedFor = -1;
  /** EPIC22: the bridge barricade has been removed; the question about removing it has been asked this turn. */
  boolean barricadeDown, barricadeAsked;
  /** EPIC22: named commands whose exit banners have been given. */
  final Set<Integer> groupPaid = new TreeSet<>();
  /** S116 (firstcard:, SCEN_1113): the card each side chose face down for its first turn (kept in its hand until played). */
  final EnumMap<Side, Card> firstCard = new EnumMap<>(Side.class);
  boolean firstCardAsked, conscriptAsked;
  /** This turn's end-of-turn scenario events have been done (SCEN_1115). */
  boolean turnEndDone;
  /** GG02, MD15 (timeline:, SCEN_1114): the reinforcement timeline's count. */
  int timeline;
  public int timeline() { return timeline; }
  /** An arrival being set up by the player (MD15's Prussians): the kinds still to set up, { item, count, label }
   *  (SpecialRules.arrivalChoices), and the hexes an item could be set up on now. */
  public List<Object[]> arrivalChoices() { return SpecialRules.arrivalChoices(this); }
  public List<Board.Hex> arrivalHexes(int item) { return SpecialRules.arrivalHexes(this, item); }
  /** R204 (flankforce:, SCEN_1113): the Flanking Force marker's place on its path (path.size(): it has arrived). */
  int forcePos;
  /** A317: the turn in which the Baggage Train last moved (it moves once a turn). */
  int forceTurn;
  /** A Grand Battle board for 2 or 4 players: "MCG" two boards of three sections, "GG" three wide sections (EPIC rules). */
  public String gbFormat() { return TwoBoards.small(this) ? TwoBoards.mode(this) : null; }
  public boolean twoBoardsFour() { return TwoBoards.four(this); }
  /** The sections of a hex for the card being ordered: on McGilchrist's boards, within the card's board. */
  EnumSet<Flank> oflanks(Hex h) {
    int b = TwoBoards.on(this) ? TwoBoards.current(this) : -1;
    return b >= 0 ? TwoBoards.flanks(board, h, active, b) : board.flanks(h, active);
  }
  /** EPIC: an Élan card's roll made before any card is ordered (option ELAN_FIRST): Infantry, Cavalry, Artillery, Leader counts. */
  int[] elanPre;
  boolean[] epicOwn; int[] epicCmd; Integer[] epicHalf; final List<String> gbQueue = new ArrayList<>(), gbPlayed = new ArrayList<>(); String gbSeat;
  /** Grand Battles: whose card each Square Track slot holds ("side:slot" -> seat). */
  final Map<String, String> squareOwner = new TreeMap<>();
  /** Hot-seating ("side:seat taken" -> the seat its player set aside): a player plays an empty seat for a while. */
  final Map<String, String> hotSeats = new TreeMap<>();
  /** Team play (Commander's Guide, from CCA's Epic Ancients II rule): the optional historical command; no visits under it. */
  public static final String HISTORICAL_COMMAND = "HISTORICAL_COMMAND";
  /** The turn in which each side's Commander in Chief last rode out to one of his commanders (SETTING|side|VISIT|seat). */
  final EnumMap<Side, Integer> visits = new EnumMap<>(Side.class);
  public boolean visitedThisTurn(Side s) { return visits.getOrDefault(s, -1) == turn; }
  /** The commanders the CIC may ride out to: every seat but his own (and, in a six-player Grand Battle, the Corps he leads). */
  public List<String> visitSeats() { List<String> l = new ArrayList<>(seats()); l.remove("CIC"); if (gbCicSeat() != null) l.remove(gbCicSeat()); return l; }
  /** Players at the table: 2, 4, 6 or 8 (a six-player Grand Battle runs as eight seats, the CIC leading one Corps). */
  public int tablePlayers() { return gbCicSeat() != null ? 6 : players(); }
  /** The player of this seat is hot-seating in another (or null). */
  public String hotSeatOf(Side s, String seat) { for (Map.Entry<String, String> e : hotSeats.entrySet()) if (e.getValue().equals(seat) && e.getKey().startsWith(s + ":")) return e.getKey().substring(s.name().length() + 1); return null; }
  /** Someone is hot-seating in this seat. */
  public boolean hotSeatTaken(Side s, String seat) { return hotSeats.containsKey(s + ":" + seat); }
  /** A Corps Commander's Command cards (Grand Battles; the UI shows them only to him). */
  /** Grand Battles with the CDG Solo System: a Corps Commander is playing from the Corps display now (its Fate Die, its card). */
  public boolean cdgCorpsNow() { return Solo.cdg(this) && solo.corps != null && epicStage == 5 && gbSeat != null; }
  public List<Card> corpsHand(Side s, String seat) { return Collections.unmodifiableList(GrandBattle.hand(this, s, seat)); }
  public boolean grandBattle() { return GrandBattle.on(this); }
  /** Grand Battles with six players: the Corps Commander seat the Commander in Chief also plays (option GBCIC:seat), or null. */
  public String gbCicSeat() { for (String o : options) if (o.startsWith("GBCIC:")) return o.substring(6); return null; }
  /**
   * Is it the Commander in Chief's own part of the turn for this side? Handing out the left-over counters before the
   * battle; on his turn choosing his hand card and the rack card and handing them out; and the Scout choice among the
   * end-of-turn draws. Grand Battles with six players: the rest of the time he sits in his Corps Commander seat
   * (Mark, 4 Nov 2026).
   */
  /** The turn's Command cards are still being played: the card phase, or (EPIC, Grand Battles, two boards) the Courier
   *  Rack card, the cards' seats, sections or boards still to choose. The UI's Auto discard waits for it (CardPlays). */
  public boolean cardsBeingPlayed() { return phase == Phase.CARD || phase == Phase.ORDER && epicStage != 0; }
  public boolean cicRoleNow(Side s) {
    if (decision == null || phase == Phase.OVER) return false;
    if (decision.msg != null && decision.msg.key.startsWith("prompt.extra.")) return decision.side == s;
    if (!procs.isEmpty() && procs.peek() instanceof NationalRules.MotherRussiaProc) return false;   // each commander rolls for his own section
    if (active != s) return false;
    if (phase == Phase.CARD) return true;
    if (phase == Phase.ORDER && (epicStage == 1 || epicStage == 3)) return true;
    return decision.msg != null && ("prompt.scout".equals(decision.msg.key) || "prompt.gbScoutGive".equals(decision.msg.key));
  }
  /** EPIC Corps Command Stars: the card whose March Move is being ordered (-1 none), the last card that has had its turn
   *  at it, units still to order, and the seats whose stars went unused (each draws a Tactician card at the end of the turn). */
  int marchIdx = -1, marchDoneFor = -1, marchLeft; boolean initDone;
  /** Breakthrough "on the move": the orders being given, how many are left, and whether this turn's were offered. */
  boolean otmOn, otmDone; int otmLeft; final List<String> starsUnused = new ArrayList<>();

  private final Random rng;
  private Action current;
  private Consumer<String> logListener;

  // ------------------------------------------------------------------ construction / replay

  public Game(Scenario s) { this(s, new SecureRandom()); }
  public Game(Scenario s, Random rng) {
    this.scenario = s; this.board = s.buildBoard(); this.rng = rng;
    for (Card c : Card.values()) for (int i = 0; i < c.count; i++) deck.add(c);
    for (Side sd : Side.values()) {
      hands.put(sd, new ArrayList<>()); tacHands.put(sd, new ArrayList<>()); tacOwner.put(sd, new ArrayList<>()); squareTrack.put(sd, new Card[s.cols >= 26 ? s.cards.get(sd) : s.cols >= 20 ? Math.max(1, s.cards.get(sd) - 1) : 4]); banners.put(sd, 0); bannerLog.put(sd, new ArrayList<>()); bannerTrack.put(sd, new ArrayList<>());
      ironWill.put(sd, s.ironWill.getOrDefault(sd, 0)); exited.put(sd, 0);
      int[] gu = s.guerrilla.get(sd); guerrilla.put(sd, gu == null ? 0 : gu[0]); guerrillaPool.put(sd, gu == null ? 0 : Math.max(0, gu[1] - gu[0]));
    }
    buildPieces(s);
  }
  /** The scenario's units and Leaders (with their flags, the EPIC22 command and the R216 tags). */
  private void buildPieces(Scenario s) {
    pieces.clear(); squareAtStart.clear(); retreat2If.clear(); ignore1If.clear();
    int id = 1;
    for (String[] u : s.units) {
      Nation n = Nation.valueOf(u[1]);
      String rv = reserveToken(u[3]);
      Piece p = new Piece(id++, Side.valueOf(u[0]), n, Types.type(n, u[2]), null, rv != null ? null : Board.parse(u[3])); p.reserve = rv;
      unitFlags(p, u[4]);
      if (s.loopHole == p.side && p.type.arm == Arm.INFANTRY) p.sr.add("loophole");   // NC03: the Spanish infantry in Saragossa
      if (p.sr.contains("latewar")) { boolean full = p.blocks == p.type.deployBlocks(); p.type = Types.type(p, Collections.<String>emptyList()); if (full) p.blocks = p.type.deployBlocks(); }   // NC01, NC02: trained troops
      if (p.hex != null) p.tag = s.unitTags.get(p.hex);   // tag: (R216 Davout's command)
      pieces.add(p);
    }
    for (String[] l : s.leaders) {
      String rv = reserveToken(l[3]);
      Piece p = new Piece(id++, Side.valueOf(l[0]), Nation.valueOf(l[1]), null, l[2], rv != null ? null : Board.parse(l[3])); p.reserve = rv;
      pieces.add(p);
    }
    for (int i = 0; i < s.exits.size(); i++) {   // EPIC22: the named command that may exit (by its set-up hexes and Leader)
      Scenario.Exit e = s.exits.get(i); if (!e.group()) continue;
      for (Piece p : pieces) if (p.side == e.side && p.hex != null && (p.isLeader() ? p.name != null && p.name.equals(e.leader) : e.units.contains(p.hex))) p.exitGroup = i + 1;
    }
  }

  static boolean sameLines(List<String[]> a, List<String[]> b) {
    if (a.size() != b.size()) return false;
    for (int i = 0; i < a.size(); i++) if (!Arrays.equals(a.get(i), b.get(i))) return false;
    return true;
  }
  /** A scenario hex field that is a waiting place instead of a hex (GX02 Flank March), or null. */
  static String reserveToken(String hex) { return hex.equals("flank") || hex.equals("marker") || hex.equals("counter") || hex.startsWith("entry:") ? hex : null; }   // entry:NAME: TC01, MB04 reinforcements (SCEN_1118)
  /** A scenario unit's flags: conscript, nomeleebonus, conscriptmarker, retreat2[=OPTION], ignore1=OPTION, square,
   *  blocks=N (e.g. a reduced or paper-strength unit at full strength), nobanner. */
  private void unitFlags(Piece p, String flags) {
    for (String f : flags.split("\\s+")) {
      if (f.equals("conscript")) p.conscript = true;
      else if (f.equals("nomeleebonus")) p.noInfBonus = true;   // no extra melee die against infantry, its own retreat (SCEN_1111)
      else if (f.equals("conscriptmarker")) p.conscriptMarker = true;   // the Conscript counter as a marker only (SCEN_1111)
      else if (f.equals("retreat2")) p.retreat2 = true;
      else if (f.startsWith("retreat2=")) retreat2If.put(p.id, f.substring(9));
      else if (f.startsWith("ignore1=")) ignore1If.put(p.id, f.substring(8));
      else if (f.equals("square")) squareAtStart.add(p.id);   // starts in square: a random card from the opening hand goes to the track (B012)
      else if (f.startsWith("blocks=")) p.blocks = Integer.parseInt(f.substring(7));
      else if (f.equals("nobanner")) p.noBanner = true;   // gives no banner when eliminated (EA01: the 2-block detachments)
      else if (f.equals("ignore1")) p.ignore1 = true;   // ignores one more flag (SS01: the Saxon Light Cavalry)
      else if (f.matches("rounddown|nosquare|nomove|outfree|hatable|rangedplus|guardart|ignorecav|noexitbanner|latewar|stand") || f.startsWith("range=") || f.startsWith("stay=")) p.sr.add(f);   // SCEN_1117 unit rules (since-lines)
    }
  }
  /**
   * A game begun before option o: each "old O: unit: SIDE NATION TYPE x,y FLAGS" line gives back the Conscript flags the
   * unit set up at x,y had then (the flags conscript, nomeleebonus, conscriptmarker and retreat2 are reset and the old
   * line's flags applied), so a saved game keeps its set-up (SCEN_1111).
   */
  private void oldUnitFlags() {
    for (Map.Entry<String, List<String>> e : scenario.oldSince.entrySet()) {
      if (option(e.getKey())) continue;
      for (String line : e.getValue()) {
        String[] w = line.substring(line.indexOf(':') + 1).trim().split("\\s+");
        Hex h = Board.parse(w[3]); Piece found = null;
        for (Piece p : pieces) if (!p.isLeader() && p.side.name().equals(w[0]) && p.nation.name().equals(w[1]) && p.type.code.equals(w[2]) && h.equals(p.hex)) found = p;
        if (found == null) throw new IllegalStateException("old " + e.getKey() + ": no unit for " + line);
        found.conscript = false; found.noInfBonus = false; found.conscriptMarker = false; found.retreat2 = false;
        unitFlags(found, w.length > 4 ? String.join(" ", Arrays.copyOfRange(w, 4, w.length)) : "");
      }
    }
  }

  /** Deals the opening hands. Recorded as the first history entry. */
  public void start() { start(Collections.emptySet()); }
  /** Start with optional rules, e.g. "GRAND_BATTERY". Options travel with the START action, so replays agree. */
  public void start(Set<String> options) { apply(startAction(options)); }
  /** The action that starts a game with these options (the host may give it a seed before applying it). */
  public static Action startAction(Set<String> options) {
    Set<String> o = new TreeSet<>(options); o.add(Combat.PATHS); o.add(SEEDED); o.add(Combat.LEADER_PAUSE); o.add(Combat.AUTO_IGNORE); o.add(Tactics.CFR_RB); o.add(Combat.REACT_PAUSE); o.add(Epic.MARCH); o.add(GUSEC); o.add(GrandBattle.TACTIC_SEC); if (!legacyStart) { o.add(Tactics.TAC_TIMING); o.add(Tactics.TAC_TIMING2); o.add(Tactics.CFR_HEXES); o.add(Combat.FALLBACK_STAY); o.add(Combat.FW_HALT); o.add(Tactics.CT_LAST); o.add(Combat.SQUARE_KEEPS_CARD); o.add(ICONIC); o.add(OBJ_HELD_START); o.add(Epic.ELAN_FIRST); o.add(NationalRules.GU_ROLL); o.add(Combat.ROCKETS); o.add(Orders.ELAN_WILD); o.add(Combat.RU_MI_DOWN); o.add(Combat.CARDS_2611); o.add(CA_COPY); o.add(Combat.LEADER_ONE); o.add(Combat.FW_TERRAIN); o.add(Overrides.PLACE_MOVES); o.add(Tactics.LIS_MOVE); o.add(SHAKEDOWN_1110); o.add(RULES_1110B); o.add(SHAKEDOWN_1110C); o.add(TC_1110); o.add(ANSWERS_1110); o.add(ANSWERS_1110B); o.add(SCEN_1110); o.add(IW_PRUSSIAN); o.add(SCEN_1111); o.add(SCEN_1113); o.add(SCEN_1114); o.add(SCEN_1115); o.add(SCEN_1116); o.add(SCEN_1117); o.add(SCEN_1118); o.add(SCEN_1123); o.add(SCEN_1123B); o.add(SCEN_1123C); o.add(FIX_1111); o.add(FIX_1111B); o.add(IFL_ENGINE); o.add(IFL_HOLD); o.add(FIX_1111C); o.add(ANSWERS_1112); o.add(VB_REOCCUPY); o.add(TC_1115); o.add(SQ_1115); o.add(HTL_NEEDED); o.add(FALLBACK_ONCE); o.add(BLOCKED_IGNORE); o.add(CT_OTHER_COPY); o.add(STOP_HALT); o.add(LBO_ORDERING); o.add(FALLBACK_AFTER); o.add(ONE_BATTLE); o.add(SHORT_IGNORE); o.add(MANUAL_ALL); o.add(REACT_FIT); o.add(SQ_FH); o.add(TC_REVERT); o.add(TAC_ENABLES); o.add(MR_ANY_ORDER); o.add(MANUAL_TOOLS); o.add(MR_FIRST); o.add(DEAL_LAST); o.add(MAJ_MORE); o.add(CFR_ONE_LEADER); o.add(TC_CHOICE); o.add(OWN_STRENGTH); o.add(REVIEW_1118); o.add(FW_OUT); o.add(FW_FRONT); o.add(LATE_ORDERS); o.add(IW_SQUARE); o.add(Combat.TAC_BONUS); o.add(ROLL_FIRST); o.add(GAR_FLAGS); o.add(GAR_RETREAT); o.add(LBO_CONVERT); o.add(BB_NOCONFIRM); o.add(Solo.CDG_VIT_AUTO); o.add(Solo.CDG_RESHUFFLE); o.add(Solo.CDG_EXTRA); o.add(ARR_FIRSTHEX); o.add(IMP_KEEP); o.add(ARR_MOVED); o.add(Epic.ELAN_FIRST_CA); o.add(GrandBattle.LEADERSHIP_SEC); o.add(IIL_GROUND); o.add(IIL_LIGHT); o.add(SCEN_1201); o.add(SCEN_1214); o.add(SCEN_1228); o.add(SCEN_1229); o.add(SQ_HEXES); o.add(FS_NO_STAND); o.add(Combat.ROUTE_BEST); o.add(Combat.RETREAT_THROUGH); o.add(Combat.ONE_LEADER_CHECK); o.add(Combat.BOUNCE_ALWAYS); o.add(Epic.GU_ORDERS_ONLY); o.add(Epic.GU_FIRST); o.add(Epic.ONE_PASS); o.add(Epic.ONE_PASS_ALL); o.add(SQ_SPARE); o.add(Epic.CA_END); o.add(SQ_AUTO); o.add(FACES_WITHDRAWN); o.add(Epic.AF_DISCARD); o.add(GrandBattle.PLAYED_ONCE); o.add(GrandBattle.FULL_PLAYS); o.add(FEWEST_IGNORE); o.add(TYPE_SECTIONS); if (!alphaRules) { o.add(REACT_SEEN); o.add(BB_ASK); o.add(SCEN_1231); o.add(FIRST_REDRAW); o.add(CONVERT_TOTAL); o.add(EVAC_LIST); o.add(SCEN_0102); o.add(SCEN_0102B); } }   // rule handling that changed: new games use the new way, saved games replay as they were
    List<String> a = new ArrayList<>(); a.add("START"); a.addAll(o);
    return new Action(Action.Type.CONCEDE, a.toArray(new String[0]));
  }
  /** The UE dice service's id for this game (option DICE:id), or null. */
  public String diceGame() { for (String o : options) if (o.startsWith("DICE:")) return o.substring(5); return null; }
  /** The service's number for the next action that rolls or draws (1 for the opening deal). */
  /** The action being applied came from the dice service with a number after a gap (numbers used by undone actions). */
  transient boolean serviceReroll;
  public int nextServiceSeq() { return lastServiceN() + 1; }
  /** The highest dice-service number used so far in this game's history (numbers taken by undone actions are not
   *  seen here; the service then says which number comes next). */
  public int lastServiceN() { int n = serviceBase; for (Action a : history) n = Math.max(n, a.serviceN()); return n; }
  /** Optional rules in force. */
  final Set<String> options = new TreeSet<>();
  /** Hidden hands (option HiddenHands.OPTION with service dice), or null. */
  HiddenHands hh;
  /** Hidden hands are in use: cards nobody has shown are held as stand-ins (HiddenHands). */
  public boolean hiddenHands() { return hh != null; }
  /** Hidden hands: this computer's own cards (k to {card, salt}, or null) and its side, so its own hand shows the cards
   *  they are; omniscient once the game's cards are published (replays and films then show every card). */
  public void hiddenView(HiddenHands.Opener opener, Side viewer, boolean omniscient) {
    HiddenHands v = new HiddenHands("", "", null); v.opener = opener; v.viewer = viewer; v.omniscient = omniscient; hhBefore = v;
    if (hh != null) hh.keep(v);
  }
  /** Hidden hands: a side's hidden Command cards held now (their slots, as the service dealt them). */
  public List<ccue.engine.Hands.Slot> hiddenHeld(Side s) { return hiddenHeld('H', s); }
  public List<ccue.engine.Hands.Slot> hiddenHeld(char pile, Side s) { return hiddenHeld(pile, HiddenHands.seat(s)); }
  /** Hidden hands: the hidden cards a service seat holds. */
  public List<ccue.engine.Hands.Slot> hiddenHeld(char pile, String seat) { return hh == null || hh.pile(pile) == null ? Collections.emptyList() : hh.pile(pile).held(seat); }
  /** Hidden hands: card k's slot as dealt (fingerprint, locked copy), its seat's side, and the last deal applied, in a
   *  pile (H the Command cards, T the Tactician cards). */
  public ccue.engine.Hands.Slot hiddenSlot(char pile, int k) { return hh == null || hh.pile(pile) == null ? null : hh.pile(pile).slots.get(k); }
  /** Hidden hands: the service seat holding card k (its lock and fingerprint name it), or null. */
  public String hiddenOwner(char pile, int k) { return hh == null || hh.pile(pile) == null ? null : hh.pile(pile).owner.get(k); }
  /** Every service seat of this game (hidden hands), e.g. "TOP" and, where commanders hold their own cards, "TOP.L". */
  public List<String> hiddenSeats() { return HiddenHands.seats(this); }
  /** The service seat of a side's seat ("CIC" or a commander's). */
  public String hiddenSeatOf(Side s, String sub) { return HiddenHands.seatOf(this, s, sub); }
  /** Hidden hands: where the game is, as the service signs its deals (Hands.nextPlace). */
  public String hiddenPlace() { return hh == null ? ccue.engine.Hands.OPENING : hh.place; }
  /** Whether the game has shown card k of a pile (played, discarded, taken by a rule), or published every card. */
  public boolean hiddenWasShown(char pile, int k) { return hh != null && hh.pile(pile) != null && (hh.published || hh.pile(pile).shown.containsKey(k)); }
  public int hiddenLastDeal(char pile) { return hh == null || hh.pile(pile) == null ? 0 : hh.pile(pile).lastDeal; }
  public ccue.engine.Hands.Slot hiddenSlot(int k) { return hiddenSlot('H', k); }
  public String hiddenOwner(int k) { return hiddenOwner('H', k); }
  public int hiddenLastDeal() { return hiddenLastDeal('H'); }
  /** Hidden hands: the deals asked for so far that this game never used (a turn taken back, or a card asked for early). */
  public int hiddenUnused() { return hh == null ? 0 : hh.unused(); }
  /** Hidden hands: the card number of a stand-in held now, or -1. */
  public int hiddenK(Card standIn) { return hh == null ? -1 : hh.kOf(standIn); }
  /** Hidden hands: the Command cards shown so far (k to {card, salt}). */
  public Map<Integer, String[]> hiddenShown() { return hh == null ? Collections.emptyMap() : hh.shownCards(); }
  /** Hidden hands: the module label and service game id the cards are locked to (pile T: the Tactician cards' game, or null). */
  public String hiddenGame() { return hh == null ? null : hh.gameId; }
  public String hiddenGame(char pile) { return hh == null || hh.pile(pile) == null ? null : hh.pile(pile).gameId; }
  public String hiddenModule() { return hh == null ? null : hh.module; }
  /** Whether side s may hold card c as every computer sees it: in hand, or (hidden hands) among its hidden cards while
   *  not every copy has been seen. The rules ask on this, never on a hidden card itself. */
  /** The copies of c that both players can see out of every hand (core v0.203.0 "Known and unknown cards"): the discard
   *  pile, the scout's draw, Epic's Courier Rack and the card in play face up. Never a hand, a Square Track or the deck. */
  int publicCopies(Card c) { return Collections.frequency(discard, c) + Collections.frequency(scoutDraw, c) + Collections.frequency(rack, c) + (played == c && !playedDiscarded ? 1 : 0); }
  boolean mayHold(Side s, Card c) {
    List<Card> h = hands.get(s);
    if (h.contains(c)) return true;
    if (hh == null) return false;
    boolean hidden = false; for (Card x : h) if (x.isHidden()) { hidden = true; break; }
    if (!hidden) return false;
    int seen = Collections.frequency(discard, c) + Collections.frequency(scoutDraw, c) + (played == c && !playedDiscarded ? 1 : 0);
    for (Side sd : Side.values()) { seen += Collections.frequency(hands.get(sd), c); for (Card x : squareTrack.get(sd)) if (x == c) seen++; }
    return seen < c.countIn(deckName());
  }
  /** Hidden hands: the seat a side's cards are dealt to. */
  public static String hiddenSeat(Side s) { return HiddenHands.seat(s); }
  /** Hidden hands: the card a stand-in is, as this computer knows it (its own cards), else the card as given. */
  public Card seen(Card c) { return hh == null ? c : hh.seen(c); }
  /** Hidden hands: a stand-in is turned into the card it is wherever it lies (every computer, as the action reveals it). */
  void swapCard(Card ph, Card c) {
    for (Side sd : Side.values()) {
      Collections.replaceAll(hands.get(sd), ph, c);
      Card[] tr = squareTrack.get(sd); for (int i = 0; i < tr.length; i++) if (tr[i] == ph) tr[i] = c;
      EnumMap<Flank, List<Card>> m = corpsHands.get(sd); if (m != null) for (List<Card> x : m.values()) Collections.replaceAll(x, ph, c);
    }
    Collections.replaceAll(scoutDraw, ph, c); Collections.replaceAll(rack, ph, c);
    if (decision != null) Collections.replaceAll(decision.cards, ph, c);
  }
  /** Hidden hands: a Tactician stand-in turned into the card it is (every computer, as the action reveals it). */
  void swapTac(Tactician ph, Tactician t) { for (Side sd : Side.values()) Collections.replaceAll(tacHands.get(sd), ph, t); }
  /** The Tactician cards a side may play from as every computer sees it (options are offered on these): its hand, and
   *  with hidden hands, while it holds hidden cards, every kind of card not all of whose copies have been seen. Each
   *  player's own view then shows only the options of the cards it holds (decision()). */
  Collection<Tactician> tacOptionsHand(Side s, String seat) {
    List<Tactician> h = privateTac() ? tacticianHand(s, seat) : tacHands.get(s);
    if (hh == null || hh.tac == null) return h;
    boolean hidden = false; for (Tactician t : h) if (t.isHidden()) { hidden = true; break; }
    if (!hidden) return h;
    Set<Tactician> l = new LinkedHashSet<>(); for (Tactician t : h) if (!t.isHidden()) l.add(t);
    for (Tactician t : Tactician.cards()) {
      int seen = Collections.frequency(tacDiscard, t);
      for (Side sd : Side.values()) seen += Collections.frequency(tacHands.get(sd), t);
      if (seen < t.count) l.add(t);
    }
    return l;
  }
  public boolean option(String o) { return options.contains(o); }
  /** The Command deck in play: "BASE" (the base game's), "GMT90" or "GMT75" (the green Generals, Marshals & Tacticians deck). */
  public String deckName() { return option("DECK:GMT75") ? "GMT75" : option("DECK:GMT90") ? "GMT90" : "BASE"; }
  /** Playing with the GMT Command deck and the Tactician deck. */
  public boolean gmtDeck() { return !"BASE".equals(deckName()); }
  /** Tests: start as games before 0.1.69 did (without the Tactician cards' own timing), as their saves replay. */
  static boolean legacyStart;
  /** The combats begun so far (Combat.applyHits: a unit's strength for its Victory Banner is taken at the start of the
   *  combat that eliminates it). Display only: no rule reads it. */
  int combatNo;
  /** The 12 Days alpha build: new games keep the reaction rules it shipped with (REACT_SEEN not added; set by the module). */
  public static boolean alphaRules;
  public Set<String> options() { return Collections.unmodifiableSet(options); }
  /**
   * Card faces. The redrawn Leader Orders a Fall Back, Superb Infantry Training, Leader Unit Reform and Break the Square
   * supersede their old faces outright. Short Supply (the base Command card and the Tactician card) and Call Forward
   * Reserves are designer-approved alternatives: the Updated Design face unless the CLASSIC_CARDS option is on, and any
   * one of them can be swapped to the other face with "SWAP_FACE:" + its name (e.g. SWAP_FACE:SHORT_SUPPLY).
   */
  public static final Set<String> ALTERNATE_FACES = Collections.unmodifiableSet(new TreeSet<>(Arrays.asList("SHORT_SUPPLY", "TACTICIAN_SHORT_SUPPLY", "CALL_FORWARD_RESERVES")));
  public boolean updatedFace(String card) {
    if (option(FACES_WITHDRAWN) && WITHDRAWN_FACES.contains(card)) return false;
    return !ALTERNATE_FACES.contains(card) || option("CLASSIC_CARDS") == option("SWAP_FACE:" + card);
  }
  /**
   * Updated faces withdrawn for now (Mark, 23 Dec 2026: "withdraw the designer Short Supply options and hide them from
   * use for now - they are not in the public domain"): both Short Supply cards, Command and Tactician, play their
   * Classic face in every game begun from 0.1.497 (option FACES_WITHDRAWN, given to every new game), whatever the
   * options say; nothing offers them and the build leaves their faces and wording out (tools/package.sh). A game saved
   * before plays on as it was. To bring them back, empty this set and set DESIGNER_SHORT_SUPPLY=1 for the build.
   */
  public static final Set<String> WITHDRAWN_FACES = Collections.unmodifiableSet(new TreeSet<>(Arrays.asList("SHORT_SUPPLY", "TACTICIAN_SHORT_SUPPLY")));
  public static final String FACES_WITHDRAWN = "FACES_WITHDRAWN";
  /** A card whose updated face a player may choose (in the scenario browser or as an option in the game). */
  public static boolean faceOffered(String card) { return ALTERNATE_FACES.contains(card) && !WITHDRAWN_FACES.contains(card); }

  public static Game replay(Scenario s, List<String> encoded) { return replay(s, encoded, new Random(0)); }
  /** Replays the history into a game that goes on with this Random (seeds it makes for new actions come from it). */
  public static Game replay(Scenario s, List<String> encoded, Random rng) {
    HiddenHands.Opener pub = HiddenHands.publishedIn(encoded);   // hidden hands, published: every card shown
    if (pub == null) return replay(s, encoded, rng, null);
    HiddenHands v = new HiddenHands("", "", null); v.opener = pub; v.omniscient = true;
    return replay(s, encoded, rng, v);
  }
  /** Hidden hands: the game's cards have been published into it (the game is over). */
  public boolean hiddenPublished() { return hh != null && hh.published; }
  /** As replay, with hidden hands seen as view sees them (this computer's own cards; every card once published). */
  static Game replay(Scenario s, List<String> encoded, Random rng, HiddenHands view) {
    Game g = new Game(s, rng); g.hhBefore = view;
    for (String e : encoded) g.applyRecorded(Action.decode(e));
    return g;
  }
  /** Replays a history with hidden hands seen by this computer (opener: its own cards, or every card once published). */
  public static Game replayHidden(Scenario s, List<String> encoded, HiddenHands.Opener opener, Side viewer, boolean omniscient) {
    HiddenHands v = new HiddenHands("", "", null); v.opener = opener; v.viewer = viewer; v.omniscient = omniscient;
    return replay(s, encoded, new Random(0), v);
  }
  /** The hidden-hands view a replay into this game starts with (restore, replayHidden). */
  transient HiddenHands hhBefore;
  /** The first action recorded, encoded (it carries the game's start seed), or "". */
  public String firstAction() { return history.isEmpty() ? "" : history.get(0).encode(); }
  /**
   * This game with the action applied, on a quick copy where the game can be copied (GameCopy: about 0.05 ms, against a
   * replay of the whole history, a second or more late in a Grand Battle); throws as apply would if it is not legal. A
   * copy that refuses is checked again on a full replay, so a legal action is never refused here. For the screen's
   * questions before an action is sent (is it legal? does it roll or draw?): the real game is not touched.
   */
  public Game trial(Action a) {
    Game c = stepCopy();
    if (c != null) {
      try { c.applyRecorded(a); return c; }
      catch (RuntimeException ex) { /* confirmed on a full replay below */ }
    }
    Game r = again(); r.applyRecorded(a); return r;
  }
  /**
   * This game with the actions applied, for a question the screen asks before anything is sent (would it be legal?
   * where would it lead?): on a quick copy, and only where the copy refuses (or the game cannot be copied now) on a full
   * replay, so the answer is the replay's and a legal action is never refused. Throws as apply would. The real game is
   * not touched. Core standard "Use every core; nothing slow on the event thread": a screen question is answered from
   * the current state, never by replaying the game (the Issus slowness, 22 Nov 2026).
   */
  public Game tryOn(List<Action> as) {
    Game c = stepCopy();
    if (c != null) {
      try { for (Action a : as) c.tryStep(a.fresh()); return c; }
      catch (RuntimeException ex) { /* confirmed on a full replay below */ }
    }
    Game r = again(); for (Action a : as) r.tryStep(a.fresh()); return r;
  }
  /** One action tried on a copy: with hidden hands this player's own cards it names or lets go are turned up first, as
   *  when it is made for real. */
  private void tryStep(Action a) {
    if (hh == null) { apply(a); return; }
    HiddenHands.prepare(this, a);
    for (int i = 0; ; i++) try { applyRecorded(a); return; } catch (HiddenHands.NeedReveal n) { if (i > 3 || !HiddenHands.revealOwn(this, a, n)) throw n; }
  }
  /** This game replayed in full; with hidden hands as this computer sees it (its own cards known). */
  public Game again() { return hh == null ? replay(scenario, encodedHistory()) : replay(scenario, encodedHistory(), new java.security.SecureRandom(), hh);
  }
  /** A quick copy to try actions on (GameCopy), or null where the game cannot be copied now (a procedure in progress).
   *  It keeps no history: a caller whose copy refuses an action confirms on a full replay before telling the player no. */
  public Game quickCopy() {
    if (!GameCopy.copyable(this)) return null;
    Game c = GameCopy.copy(this, new java.security.SecureRandom()); c.noRestore = true; return c;
  }
  /**
   * As quickCopy, also with a procedure in progress in a hidden-hands game: the copy kept at the last step where one could
   * be made, with the few steps since made on it again (else null). At the end of a Grand Battle turn each seat's new card
   * is asked for in turn, and every ask found by undoing the real game cost a replay of the whole history, tens of seconds
   * in all (the bot test of 31 Dec 2026).
   */
  public Game stepCopy() {
    Game c = quickCopy(); int n = history.size();
    if (c != null || hh == null || snap == null || snapAt > n || n - snapAt > 80 || history.get(snapAt - 1) != snapLast) return c;
    try {
      c = GameCopy.copy(snap, new java.security.SecureRandom()); c.noRestore = true; c.serviceBase = snap.serviceBase; c.chainHeads.putAll(snap.chainHeads); c.hh.keep(hh);
      for (Action x : history.subList(snapAt, n)) c.applyRecorded(Action.decode(x.encode()));
      return c;
    } catch (RuntimeException ex) { return null; }
  }
  /** Hidden hands: the copy kept at the last step where the game could be copied, the steps made by then and the last of them. */
  private Game snap; private int snapAt; private Action snapLast;
  /** A copy's: the last dice service number used before it was made (it has no history of its own). */
  private int serviceBase;
  private void keepSnap() {
    if (hh == null || noRestore || hh.published || !GameCopy.copyable(this)) return;
    snap = GameCopy.copy(this, new Random(0)); snapAt = history.size(); snapLast = history.get(snapAt - 1); snap.serviceBase = lastServiceN(); snap.chainHeads.putAll(chainHeads);
  }
  public List<String> encodedHistory() { List<String> l = new ArrayList<>(); for (Action a : history) l.add(a.encode()); return l; }

  public void setLogListener(Consumer<String> l) { logListener = l; }

  // ------------------------------------------------------------------ public queries

  /** Hidden hands: whether this computer's player holds the Tactician card an option names (or it names none). The rules
   *  offer every card a hidden one could be; the player is shown only what they can play. */
  private boolean holdsFor(String o) {
    Tactician t = HiddenHands.tacNamed(o); if (t == null) return true;
    int at = o.indexOf('@');
    return hh.seenTac(at >= 0 && privateTac() ? tacticianHand(hh.viewer, o.substring(at + 1)) : tacHands.get(hh.viewer)).contains(t);
  }
  /** The options side s's own computer shows its player: with hidden hands those of the cards held. */
  List<String> mineOnly(Side s, List<String> options) {
    if (hh == null || hh.tac == null || hh.viewer != s || hh.omniscient) return options;
    List<String> l = new ArrayList<>(options); l.removeIf(o -> !holdsFor(o)); return l;
  }
  public Decision decision() {
    if (hh == null || decision == null) return decision;
    boolean filter = hh.tac != null && hh.viewer != null && decision.side == hh.viewer && !hh.omniscient;
    if (!filter && hh.seen(decision.cards) == decision.cards) return decision;
    Decision d = new Decision(decision.kind, decision.side, decision.msg, decision.prompt);   // hidden hands: this computer's own cards as they are
    d.hexes.addAll(decision.hexes); d.pieces.addAll(decision.pieces); d.cards.addAll(hh.seen(decision.cards)); d.max = decision.max; d.canDecline = decision.canDecline;
    if (scenario.firstCardExclude != null && decision.msg != null && "prompt.firstCard".equals(decision.msg.key) && hh.viewer != null && decision.side == hh.viewer) {   // S116: the first turn's card, without the ones the scenario leaves out
      List<Card> l = new ArrayList<>(d.cards); l.removeAll(scenario.firstCardExclude);
      if (!l.isEmpty()) { d.cards.clear(); d.cards.addAll(l); }
      else if (option(FIRST_REDRAW)) {   // none of them allowed: shown, and a new hand drawn
        d = new Decision(decision.kind, decision.side, Msg.of("prompt.firstCardRedraw", decision.side), decision.prompt); d.canDecline = true; return d;
      }
    }
    if (Epic.on(this) && decision.kind == Kind.PLAY_CARD && hh.viewer != null && decision.side == hh.viewer && active == hh.viewer && phase == Phase.CARD && firstCard.get(active) == null && solo == null) {   // EPIC: the hand cards with a legal partner, on the real cards
      d.cards.clear(); d.cards.addAll(hh.seen(Epic.privately(this, () -> epicRackFirst != null ? Epic.handPartners(this, epicRackFirst) : Epic.playableHand(this, hands.get(active)))));
    }
    if (Epic.on(this) && decision.kind == Kind.CHOOSE_CARD && hh.viewer != null && decision.side == hh.viewer && active == hh.viewer && gbSeat != null && (epicStage == 5 && solo == null || epicStage == 8)) {   // a commander's own cards: those he may play, on the real cards (TYPE_SECTIONS)
      List<Card> l = new ArrayList<>(d.cards); d.cards.clear();
      d.cards.addAll(epicStage == 5 ? GrandBattle.ownMay(this, gbSeat, l, d.canDecline) : TwoBoards.boardHand(this, l, 1));
    }
    if (!filter) d.options.addAll(decision.options);
    else {   // the Tactician options of the cards this player holds (the rules offer every card a hidden one could be)
      List<Tactician> mine = hh.seenTac(tacHands.get(hh.viewer));
      for (String o : decision.options) {
        if (holdsFor(o)) d.options.add(o);
      }
      if (decision.kind == Kind.IGNORE_FLAGS && !mine.contains(Tactician.HOLD_THE_LINE_LEADER)) {   // beyond the usual flags only with Hold the Line Leader
        int normal = -1, iw = 0;
        for (String o : decision.options) { if (o.startsWith("NORMAL:")) normal = Integer.parseInt(o.substring(7)); else if (o.startsWith("IW:")) iw = Integer.parseInt(o.substring(3)); }
        if (normal >= 0) d.max = Math.min(d.max, normal + iw);
      }
    }
    return d;
  }
  /** Hidden hands: this player's answer when its own decision offered only Tactician cards it does not hold besides one
   *  other choice (pass, or go on): that choice, so the player is not asked a question with one answer; else null. */
  public Action hiddenOnlyChoice() { return hiddenOnlyChoice(x -> true); }
  /** The same where each commander holds his own Tactician cards: only when every seat the question offers cards of is
   *  one this computer holds (holds: by service seat), so no teammate's card is passed over for him. */
  public Action hiddenOnlyChoice(java.util.function.Predicate<String> holds) {
    if (hh == null || hh.tac == null || decision == null || hh.viewer == null || decision.side != hh.viewer || decision.kind != Kind.RESPOND) return null;
    for (String o : decision.options) { int at = o.indexOf('@'); if (at >= 0 && HiddenHands.tacNamed(o) != null && !holds.test(HiddenHands.seatOf(this, hh.viewer, o.substring(at + 1)))) return null; }
    if (HiddenHands.perSeat(this) && !holds.test(HiddenHands.seatOf(this, hh.viewer, seatNow()))) { boolean any = false; for (String o : decision.options) if (o.indexOf('@') >= 0) any = true; if (!any) return null; }
    Decision v = decision();
    if (v.options.size() != 1 || decision.options.size() <= 1 || !v.hexes.isEmpty()) return null;
    return new Action(Action.Type.RESPOND, v.options.get(0));
  }
  /** The unit Short Supply was played on, while its baseline hex is chosen (else null). */
  public Integer shortSupplyPiece() { return shortSupplyPiece; }
  /** For a retreat's question (the flags to ignore, or the hex to retreat to): each end hex it may reach now and the route
   *  there, as the rules work it out (the board's point-and-click retreats, core standard "Flags on the battlefield"). */
  public Map<Hex, List<Hex>> retreatRoutes() {
    if (decision == null || (decision.kind != Kind.RETREAT && decision.kind != Kind.IGNORE_FLAGS) || procs.isEmpty() || !(procs.peek() instanceof Combat.RetreatProc)) return Collections.emptyMap();
    Combat.RetreatProc rp = (Combat.RetreatProc) procs.peek();
    if (!decision.pieces.isEmpty() && decision.pieces.get(0) != rp.unitId) return Collections.emptyMap();
    return rp.routesNow(this);
  }
  /** A short digest of the game as it stands (#362 game fingerprints): the phase, turn and side, the decision asked,
   *  the deck, every hand, the banners and every piece. Two copies built from the same actions give the same digest. */
  public String stateDigest() {
    String t = stateText();
    try {
      byte[] h = java.security.MessageDigest.getInstance("SHA-256").digest(t.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      StringBuilder x = new StringBuilder(); for (int i = 0; i < 6; i++) x.append(String.format("%02x", h[i]));
      return x.toString();
    } catch (java.security.NoSuchAlgorithmException e) { return Integer.toHexString(t.hashCode()); }
  }
  /** What stateDigest digests. */
  String stateText() {
    StringBuilder b = new StringBuilder();
    b.append(phase).append('|').append(turn).append('|').append(active()).append('|').append(decision).append('|').append(deckSize()).append('\n');
    for (Side s : Side.values()) {
      b.append(s).append(':').append(hands.get(s)).append('|').append(tacHands.get(s)).append('|').append(banners.get(s)).append('\n');
    }
    b.append(objHeld).append('\n');
    if (hh != null) b.append(hh).append('\n');   // hidden hands: the stand-ins and the cards shown (public)
    for (Piece p : pieces) b.append(p.id).append('@').append(p.hex).append('#').append(p.blocks).append(p.gone ? "g" : "").append(p.exited ? "x" : "").append(p.sr).append(';');
    return b.toString();
  }
  public Side active() { return active != null ? active : scenario.first != null ? scenario.first : Side.TOP; }   // before the start (tour): the side that moves first
  public int turn() { return turn; }
  /** No Command card has been played yet in this game (Save scenario: the set-up as it stands, before play). */
  public boolean beforeFirstCard() { return played == null && lastPlayed.isEmpty() && phase != Phase.OVER; }
  public Phase phase() { return phase; }
  public Side winner() { return winner; }
  public Card played() { return played; }
  /** The Command cards on the table this turn, not yet discarded (the card played and, EPIC, the Courier Rack cards with it):
   *  the Card Manifest's "Played" (Mark, 28 Nov 2026). */
  public List<Card> inPlay() {
    List<Card> l = new ArrayList<>();
    if (played == null || playedDiscarded) return l;
    l.add(played);
    if (epicCards != null) for (int i = 1; i < epicCards.length; i++) if (epicCards[i] != null) l.add(epicCards[i]);
    return l;
  }
  /**
   * The Command hand's size as shown to the players (Mark, 20 Nov 2026, "Command size preservation"): the cards in hand
   * plus the Command card played from it this turn, until the turn's draw; a card discarded by a correction or a special
   * rule is not added back.
   */
  public int handShown(Side s) {
    List<Card> h = hand(s); int n = h.size();
    if (played != null && active == s && phase != Phase.OVER) n++;   // (by turn, not by card: a hand may hold another copy of it)
    return n;
  }
  /** Grand Battles: the Corps Commander seats with Command hands of their own (L, C, R), empty otherwise (CDG: the
   *  Corps Commanders' display stands for them). */
  public List<String> corpsSeats() {
    if (!GrandBattle.on(this) || Solo.cdg(this)) return Collections.emptyList();
    List<String> l = new ArrayList<>(); for (Flank f : Flank.values()) l.add(GrandBattle.seat(f)); return l;
  }
  /**
   * Grand Battles: a Corps Commander's Command size as shown to the players (Mark, 18 Dec 2026: "no indication at all of
   * the Command size for the Corps Commanders"): his hand plus the card of his own he played this turn, until his draw at
   * the turn's end, as {@link #handShown}. CDG: the Corps Commanders' display holds one hand for the three seats.
   */
  public int corpsHandShown(Side s, String seat) {
    int n = GrandBattle.hand(this, s, seat).size();
    if (active == s && phase != Phase.OVER && !playedDiscarded && gbPlayed.contains(seat)) n++;   // (until the turn's end: then he draws)
    return n;
  }
  public Card effectiveCard() { return effective; }
  /** What a Counter-attack played now by side s would become (the other side's last card, its flanks mirrored), or null
   *  when it has nothing to copy. For the screen: its card's hover (#158). */
  public Card counterAttackCopy(Side s) {
    Card opp = lastPlayed.get(s.other());
    return opp == null || opp == Card.FIRST_STRIKE || opp == Card.COUNTER_ATTACK ? null : opp.mirrored();
  }
  /**
   * Whether a Counter-Attack held by side s has a card to show now (Mark, 3 Dec 2026: "don't display out of date
   * counterattack options ... The c/attack option is void between my card play and my opponent's"): from the other side's
   * card play until s plays its own card. Void from s's own card play until the other side has played its next card, as
   * the card it would copy then is not yet known. Epic: only on s's own turn, before its card.
   */
  public boolean counterAttackLive(Side s) {
    if (s == null || phase == Phase.OVER) return false;
    if (active == s) return played == null && (epicCards == null || java.util.Arrays.stream(epicCards).allMatch(java.util.Objects::isNull));
    return epicCards == null && played != null;
  }
  /** What a Counter-Attack held by s would copy, as far as is known now (only when {@link #counterAttackLive}): on s's own
   *  turn the other side's last card; on the other side's turn, once it has played, the card it played (as it became). */
  public Card counterAttackPreview(Side s) {
    if (!counterAttackLive(s)) return null;
    if (active == s) return counterAttackCopy(s);
    Card opp = effective != null ? effective : played;
    return opp == null || opp == Card.FIRST_STRIKE || opp == Card.COUNTER_ATTACK ? null : opp.mirrored();
  }
  /** EPIC: the section a Counter-attack played now by side s would play in, when the card it copies names none (the
   *  countered card's section, seen from this side), or null. */
  public Flank counterAttackSection(Side s) {
    Card c = counterAttackCopy(s); if (c == null || c.section || epicCards == null && !Epic.on(this) || !option(GrandBattle.TACTIC_SEC)) return null;
    Flank o = lastSection.get(s.other());
    return o == null ? null : o == Flank.CENTER ? Flank.CENTER : o == Flank.LEFT ? Flank.RIGHT : Flank.LEFT;
  }
  public int command(Side s) { return hands.get(s).size(); }
  public List<Card> hand(Side s) { return Collections.unmodifiableList(hh == null ? hands.get(s) : hh.seen(hands.get(s))); }   // (hidden hands: this computer's own cards as they are)
  public int deckSize() {   // before the start: the chosen deck in full
    if (history.isEmpty()) { int n = 0; for (Card c : Card.values()) n += c.countIn(deckName()); return n; }
    return deck.size();
  }
  /** Before the start: the options chosen (deck, card faces, army variants), so the battlefield and the card table show them as set out. */
  public void preview(Set<String> opts) {
    if (!history.isEmpty()) return;
    options.clear(); for (String o : opts) if (!o.equals("SECURE_DICE")) options.add(o);
    if (Epic.on(this) && !option("DECK:GMT75")) options.add("DECK:GMT90");
    applyVariants(options);
  }
  public int discardSize() { return discard.size(); }
  /** Inspired Tacticians playtest counts (empty without the option): per side, and each Personality card at the end. */
  public Map<String, Object> inspiredStats() { return Inspired.stats(this); }
  /** EPIC: the Courier Rack (face up) and this turn's cards (hand card first), or null. */
  public int turnNumber() { return turn; }
  /** The side's commander in chief now (one may take over part-way: {@link Scenario#relieved}), or null. */
  public String commander(Side s) {
    String[] r = scenario.relieved.get(s);
    int done = active == s ? (turn - 1) / 2 : turn / 2;   // the turns this side has ended
    return r != null && !history.isEmpty() && done >= Integer.parseInt(r[0]) ? r[1] : scenario.commander.get(s);
  }
  public List<Card> rack() { return Collections.unmodifiableList(rack); }
  /** The Courier Rack's slots (EPIC: five), 0 when the format has no rack: the panel shows empty slots too (Mark, 9 Nov 2026). */
  public int rackSlots() { return Epic.on(this) ? Epic.RACK : 0; }
  /** A side's Tactician cards (the UI shows them only to their owner). */
  public List<Tactician> tacticianHand(Side s) { return Collections.unmodifiableList(hh == null ? tacHands.get(s) : hh.seenTac(tacHands.get(s))); }   // (hidden hands: this computer's own cards as they are; the rules read tacHands)
  /** A seat's own Tactician cards (private hands: EPIC 6 and 8 players); the whole side's hand otherwise. */
  public List<Tactician> tacticianHand(Side s, String seat) {
    if (!privateTac() || seat == null) return tacticianHand(s);
    List<Tactician> l = new ArrayList<>(); List<Tactician> h = tacHands.get(s); List<String> o = tacOwner.get(s);
    for (int i = 0; i < h.size(); i++) if (seat.equals(o.get(i))) l.add(h.get(i));
    return l;
  }
  /** EPIC 6 and 8 players: each commander holds his own Tactician cards, played only in his section. */
  public boolean privateTac() { return (players() >= 6 || TwoBoards.four(this)) && gmtDeck(); }
  void addTac(Side s, Tactician t, String seat) { tacHands.get(s).add(t); tacOwner.get(s).add(seat == null ? "CIC" : seat); }
  /** Remove a card from a side's hand (from that seat's cards when seat is given); false if not held. */
  boolean removeTac(Side s, Tactician t, String seat) {
    List<Tactician> h = tacHands.get(s); List<String> o = tacOwner.get(s);
    for (int i = 0; i < h.size(); i++) if (h.get(i) == t && (seat == null || seat.equals(o.get(i)))) { h.remove(i); o.remove(i); return true; }
    if (hh != null && hh.tac != null && !t.isHidden()) {   // hidden hands: a card played must have been shown; this computer's own is shown now
      Integer k = hh.tac.ownK(t, h);
      if (k != null) throw new HiddenHands.NeedReveal('T', Collections.singletonList(k), Collections.singletonList(hh.tac.holderOf(k)), "played");
      throw err("err.notLegalNow");
    }
    return false;
  }
  boolean seatHoldsTac(Side s, Tactician t, String seat) {
    List<Tactician> h = tacHands.get(s); List<String> o = tacOwner.get(s);
    for (int i = 0; i < h.size(); i++) if (h.get(i) == t && seat.equals(o.get(i))) return true;
    return false;
  }
  /** The seats that hold Tactician cards: with private hands the section commanders (6: CIC and two; 8: L, C, R). */
  public List<String> tacSeats() {
    List<String> l = new ArrayList<>();
    if (!privateTac()) { l.add("CIC"); return l; }
    if (TwoBoards.four(this)) { l.add("CIC"); l.add("SUB"); return l; }
    for (Board.Flank f : Board.Flank.values()) { String x = Epic.sectionSeat(this, f); if (!l.contains(x)) l.add(x); }
    return l;
  }
  /** The seats that may play Tactician cards: those of {@link #tacSeats()} (dealt at the start), plus GX02's Prussian commander. */
  public List<String> tacPlaySeats() {
    List<String> l = new ArrayList<>(tacSeats());
    if (privateTac() && FlankMarch.prussianSeat(this)) l.add(FlankMarch.SEAT);
    return l;
  }
  /** Seats of side s whose cards may be played on a piece: the commanders of the sections it stands in (as side s sees them). */
  List<String> tacSeatsFor(Side s, Piece p) {
    if (!privateTac()) return Collections.singletonList("CIC");
    if (p != null && s == scenario.flankSide && FlankMarch.prussianSeat(this) && FlankMarch.marchPiece(p)) return Collections.singletonList(FlankMarch.SEAT);
    List<String> l = new ArrayList<>();
    if (TwoBoards.four(this)) { if (p != null && p.hex != null) for (int b : TwoBoards.boards(board, p.hex, s)) l.add(TwoBoards.seatOf(b)); return l; }
    if (p != null && p.hex != null) for (Board.Flank f : board.flanks(p.hex, s)) { String x = Epic.sectionSeat(this, f); if (!l.contains(x)) l.add(x); }
    return l;
  }
  /** Of those, the seats holding the card (in seat order). */
  List<String> tacHoldersFor(Side s, Tactician t, Piece p) {
    List<String> l = new ArrayList<>();
    for (String x : tacSeatsFor(s, p)) if (seatHoldsTac(s, t, x)) l.add(x);
    return l;
  }
  public int tacticianDeckSize() {
    if (history.isEmpty()) { if (!gmtDeck()) return 0; int n = 0; for (Tactician t : Tactician.values()) n += t.count; return n; }
    return tacDeck.size();
  }
  public List<Tactician> tacticianDiscard() { return Collections.unmodifiableList(tacDiscard); }
  public Card[] epicCards() { return epicCards == null ? null : epicCards.clone(); }
  /** Where this turn's Epic card i goes: "LEFT", "CENTER" or "RIGHT" for a section, "CIC" in front of the Commander in
   *  Chief, null while its section is still to be chosen (for the Epic v4 log, ccnue.vassal.EpicPlay). */
  public String epicPlace(int i) {
    if (epicCards == null || i >= epicCards.length || epicCards[i] == null) return null;
    Card c = epicCards[i];
    Flank f = Epic.sectionOf(c) != null ? Epic.sectionOf(c) : c.takeCommandFlank() != null ? c.takeCommandFlank() : Epic.multi(c) ? null : epicSec == null || i >= epicSec.length ? null : epicSec[i];
    if (f != null) return f.name();
    return Epic.multi(c) ? "CIC" : null;
  }
  /** The card whose end-of-turn actions this turn's Epic card i has (a Counter-attack's copy under CA_END, for the Epic
   *  v4 log), else the card itself. */
  public Card epicEndAs(int i) { return Epic.endAs(this, i); }
  /** The Epic card now giving its orders (0 or 1), -1 outside the order phase (for the Epic v4 log reader). */
  public int epicCardNow() { return epicIdx; }
  /** Is this card a tactic card for one troop type (Bayonet Charge, Bombard, Cavalry Charge, Fire and Hold, Force March)
   *  and this unit of that type? Section cards: false. */
  public static boolean tacticFor(Card c, Piece p) {
    switch (c) { case BAYONET_CHARGE: case BOMBARD: case CAVALRY_CHARGE: case FIRE_AND_HOLD: case FORCE_MARCH: return Orders.tacticType(c, p); default: return false; }
  }
  /** EPIC_ONEPASS (Mark, Epic Medellín, 17 Dec 2026): a card's section is given with it, and the Courier Rack card may come first. */
  public boolean epicOnePass() { return Epic.onePass(this); }
  /** The Courier Rack cards the side on turn may take before playing from its hand (EPIC_ONEPASS), else empty. */
  public List<Card> rackFirstChoices() { return Epic.rackFirstChoices(this); }
  /** The Courier Rack card taken first this turn, still waiting for the hand card, or null. */
  public Card rackTakenFirst() { return epicRackFirst; }
  /** The sections card c may be played in, given with it (EPIC_ONEPASS): empty when it needs none (Section cards, a
   *  Take Command card naming its section, multi-section cards) or when it is not played that way. */
  public List<Flank> epicSectionChoices(Card c) { return Epic.sectionChoices(this, c); }
  public List<Card> discardPile() { return Collections.unmodifiableList(discard); }
  public Card[] squareTrack(Side s) {
    Card[] tr = squareTrack.get(s).clone(); if (hh != null) for (int i = 0; i < tr.length; i++) tr[i] = hh.seen(tr[i]);   // (hidden hands: own cards as they are)
    if (!option(SQ_SPARE)) return tr;
    int n = squarePlaces(s);   // SQ_SPARE: the places the track has now, and any past them still holding a square
    for (int i = n; i < tr.length; i++) { if (tr[i] != null) n = i + 1; for (Piece p : pieces) if (p.side == s && !p.gone && p.squareSlot == i + 1) n = i + 1; }
    return Arrays.copyOf(tr, n);
  }
  /** Grand Battles and the four-player two-board game: the seat whose hand gave the card on square slot {@code slot}
   *  (0-based; "CIC" for the Commander in Chief's), or null (the side's one hand). */
  public String squareOwner(Side s, int slot) { return squareOwner.get(s + ":" + slot); }
  public int banners(Side s) { int n = banners.get(s); for (Map.Entry<String, Integer> e : heldView().entrySet()) if (e.getKey().split(":")[1].equals(s.name())) n += e.getValue(); return n; }
  public int ironWill(Side s) { return ironWill.getOrDefault(s, 0); }
  /** Austrian Battalion Mass counters free now (one per Command card in the hand size, less those under units in square); -1 when the side has none. */
  public int battalionMassFree(Side s) { return NationalRules.massSide(this, s) ? Math.max(0, scenario.cards.get(s) - NationalRules.massCounters(this, s)) : -1; }
  /** GX02: the Flank March marker's hex while it marches, else null. */
  public Hex flankMarker() { return FlankMarch.marker(this); }
  /** S115 Stewart's Folly (nosquare:, SCEN_1113): side s may not form square nor play First Strike on this enemy turn. */
  public boolean noSquareTurn(Side s) { Card c = scenario.noSquare.get(s); return c != null && option(SCEN_1113) && active != s && effective == c && turn > 0; }
  /** R204 (flankforce:, SCEN_1113): where the Flanking Force marker stands, or null. */
  public Hex flankForceMarker() { return SpecialRules.flankForceHex(this); }
  /** S116 (firstcard:): the card side s chose for its first turn, once both are revealed (null before, and after it is played). */
  public Card firstCardShown(Side s) { return firstCard.size() == 2 || battleBegun ? firstCard.get(s) : null; }
  /** GX02: the Flank March hexes (empty for other scenarios), and whether they are still closed. */
  public Set<Hex> flankArea() { return scenario.flankArea; }
  public boolean flankClosed() { return FlankMarch.on(this) && flankStage == 0; }
  public int guerrilla(Side s) { return guerrilla.getOrDefault(s, 0); }
  public int exited(Side s) { return exited.getOrDefault(s, 0); }
  /** The side holding a temporary objective that includes this hex, or null. */
  public Side objectiveHolder(Hex h) {
    if (!battleBegun) return openingHolder(h);   // set out or still in the pre-battle steps: who will hold it
    for (String k : objHeld.keySet()) {
      String[] p = k.split(":"); Scenario.Objective o = scenario.objectives.get(Integer.parseInt(p[0]));
      if (p.length > 2 ? Board.parse(p[2]).equals(h) : o.hexes.contains(h)) return Side.valueOf(p[1]);
    }
    return null;
  }
  /**
   * Before "Start game" (Mark, 4 Nov 2026: the occupying side was shown as not holding it): who will hold the objective
   * when the battle begins: the side the scenario gives it to, or, where objectives count at the start, the side whose
   * units meet it now.
   */
  Side openingHolder(Hex h) {
    for (Scenario.Objective o : scenario.objectives) {
      if (!o.hexes.contains(h) || o.permanent) continue;
      if (o.startHolder != null && !perHex(o)) return o.startHolder;
      if (scenario.objectivesAtStart) for (Side s : Side.values()) if (o.forSide(s) && objectiveValue(o, s, perHex(o) ? h : o.hexes.get(0)) > 0) return s;
    }
    return null;
  }
  public int bannersNeeded() { return scenario.banners; }
  /** The banners side s needs to win: TC01's sides differ (sidebanners:, SCEN_1118). */
  public int bannersNeeded(Side s) { return scenario.sideBanners.getOrDefault(s, scenario.banners); }
  /** The battle in progress (for the display): {attacker id, target hex} of the innermost melee or fire, or null. */
  public Object[] battleInProgress() {
    for (Proc p : procs) {
      // [attacker id, target hex, the partners (Combined Arms or the Grand Battery's other batteries), ranged?]
      if (p instanceof Combat.MeleeProc) { Combat.MeleeProc m = (Combat.MeleeProc) p; return new Object[] { m.attId, m.target, Collections.unmodifiableList(m.cac), Boolean.FALSE }; }
      if (p instanceof Combat.RangedProc) { Combat.RangedProc r = (Combat.RangedProc) p; return new Object[] { r.attId, r.target, Collections.unmodifiableList(r.battery), Boolean.TRUE }; }
    }
    return null;
  }
  // ---------------------------------------------------------------- multiplayer seats (Grand Battles rule book 2025, section 4)
  /** Players in the game: 2 (default), or 4 for EPIC with a Commander in Chief and a sub-commander on each side. */
  /** The key of GMT's rule book for this game's format (ccnue.ui.RuleBook), or null for a standard game. */
  public String rulesKey() {
    int p = players();
    if (board.isGrand()) {
      if (p <= 4) return "gb-" + ("GG".equals(TwoBoards.mode(this)) ? "gg" : "mcg") + p;
      return "gb" + p + (option("GB1") ? "-1st" : "");
    }
    return board.cols >= 20 ? "epic" + p : null;
  }
  /** The page on the solitaire card system in use (Power of Three), or null. */
  public String soloRulesKey() { return Solo.po3(this) ? "solo-po3" : Solo.cdg(this) ? "solo-cdg" : null; }
  public int players() { for (String o : options) if (o.startsWith("PLAYERS:")) try { return Integer.parseInt(o.substring(8)); } catch (NumberFormatException e) { } return 2; }
  /** The seat holding each of this turn's EPIC cards ("CIC" or "SUB"), or null in a two-player game. */
  String[] epicSeat;
  /** In seat order: which seat is moving or battling now (each seat moves its own units, then the next; then battles alike). */
  int seatIdx;
  /** The seats with cards this turn, in the order they play (the first card's holder first). */
  List<String> seatOrder() {
    List<String> l = new ArrayList<>();
    if (epicSeat != null) for (String x : epicSeat) if (x != null && !l.contains(x)) l.add(x);
    if (l.isEmpty()) l.add("CIC");
    return l;
  }
  /** EPIC 6 players: the section the Commander in Chief commands himself (option CICSEC:<flank>, Centre by default). */
  public Board.Flank cicSection() { for (String o : options) if (o.startsWith("CICSEC:")) try { return Board.Flank.valueOf(o.substring(7)); } catch (RuntimeException e) { } return Board.Flank.CENTER; }
  /**
   * The seat that acts on a piece: with 4 players the holder of the card that ordered it; with 6 and 8 the commander of
   * the section it stands in (on a boundary hex, the ordering card's holder when he commands one of its sections).
   */
  public String seatOfPiece(Piece p) {
    if (FlankMarch.prussianSeat(this) && FlankMarch.marchPiece(p)) return FlankMarch.SEAT;   // GX02: the fifth Allied player's Prussians
    if (players() >= 6 && p.hex != null) {
      // an attacker stays its ordering general's for the whole of its combat, momentum advance and bonus combat included
      // (Mark, 22 Nov 2026: "Control is retained throughout for an attacking unit"; core standards "Who controls a unit in
      // team play")
      String by = orderedBy(p);
      if (by != null && (p.battled || attacking(p))) return by;
      List<Board.Flank> fl = new ArrayList<>(board.flanks(p.hex, p.side));
      if (epicSeat != null && p.orderIdx >= 0 && p.orderIdx < epicSeat.length) { Board.Flank hf = Epic.sectionOfSeat(this, epicSeat[p.orderIdx]); if (hf != null && fl.contains(hf)) return epicSeat[p.orderIdx]; }
      return fl.isEmpty() ? "CIC" : Epic.sectionSeat(this, fl.get(0));
    }
    return epicSeat == null || p.orderIdx < 0 || p.orderIdx >= epicSeat.length ? "CIC" : epicSeat[p.orderIdx];
  }
  /** The seat whose card ordered this piece (4 or more players), or null: the hover names it (Mark, 22 Nov 2026: "The
   *  mouseover ... should clearly indicate which section ordered the unit or leader"). */
  public String orderedBy(Piece p) {
    if (players() < 4 || p == null || !p.ordered || epicSeat == null || p.orderIdx < 0 || p.orderIdx >= epicSeat.length) return null;
    return epicSeat[p.orderIdx];
  }
  /** Is this piece the attacker of a combat now under way (getting ready, ranged or melee, a bonus melee)? */
  boolean attacking(Piece p) {
    for (Proc x : procs) {
      if (x instanceof Combat.ReadyProc && ((Combat.ReadyProc) x).attId == p.id) return true;
      if (x instanceof Combat.RangedProc && ((Combat.RangedProc) x).attId == p.id) return true;
      if (x instanceof Combat.MeleeProc && ((Combat.MeleeProc) x).attId == p.id) return true;
    }
    return false;
  }
  /** With 6 or 8 players: does this seat's section take in the hex or a hex next to it? Such a general may also order,
   *  unorder and act for a piece there (Mark, 22 Nov 2026: "Shared hex orders need more flexibility ... either player may
   *  order or unorder the unit in ambiguous situations ... where the adjacent general might consider they should have
   *  control ... allow it"). */
  public boolean sectionNear(String seat, Hex h, Side s) {
    if (players() < 6 || h == null || s == null) return false;
    Board.Flank f = Epic.sectionOfSeat(this, seat);
    if (f == null) return false;
    try {
      if (board.flanks(h, s).contains(f)) return true;
      for (int dc = -1; dc <= 1; dc++) for (int dr = -1; dr <= 1; dr++) {
        Hex n = Board.hex(h.c + dc, h.r + dr);
        if (board.adjacent(h, n) && board.flanks(n, s).contains(f)) return true;
      }
    } catch (RuntimeException e) { /* off the board */ }
    return false;
  }
  /** The seats in play for a side: CIC, plus SUB (4 players) or the section seats L / C / R not held by the CIC. */
  public List<String> seats() {
    List<String> l = new ArrayList<>(); l.add("CIC");
    if (players() == 4) l.add("SUB");
    else if (players() >= 6) for (Board.Flank f : Board.Flank.values()) { String s0 = Epic.sectionSeat(this, f); if (!l.contains(s0)) l.add(s0); }
    return l;
  }
  /** The seats of one side: as {@link #seats()}, plus GX02's Prussian commander on the march's side when there is one. */
  public List<String> seats(Side s) {
    List<String> l = seats();
    if (FlankMarch.prussianSeat(this) && s == scenario.flankSide) l.add(FlankMarch.SEAT);
    return l;
  }
  /**
   * The seat that must answer the current decision: the active side's card holder while it orders, moves and battles;
   * the Commander in Chief otherwise (choosing and handing out cards, and every answer of the side not on turn).
   */
  private static String g0(String s) { return s == null ? "CIC" : s; }
  public String seatNow() {
    if (players() <= 2 || decision == null) return "CIC";
    if (!procs.isEmpty() && procs.peek() instanceof GrandBattle.CorpsLimitProc) return ((GrandBattle.CorpsLimitProc) procs.peek()).answering();   // a Corps Commander discarding down (Q41)
    if (gbSeat != null && decision.side == active) return gbSeat;   // Grand Battles: a Corps Commander's own card or half
    if (!procs.isEmpty() && procs.peek() instanceof NationalRules.MotherRussiaProc && ((NationalRules.MotherRussiaProc) procs.peek()).seat != null) return ((NationalRules.MotherRussiaProc) procs.peek()).seat;
    if (!procs.isEmpty() && procs.peek() instanceof NationalRules.EpicGuerrillaProc) return g0(((NationalRules.EpicGuerrillaProc) procs.peek()).seat);
    if (!procs.isEmpty() && procs.peek() instanceof TwoBoards.SubScoutProc) return "SUB";
    if (!procs.isEmpty() && procs.peek() instanceof FlankMarch.Step) return ((FlankMarch.Step) procs.peek()).seat(this);
    if (!procs.isEmpty() && procs.peek() instanceof Epic.InitiativeProc) { String x = ((Epic.InitiativeProc) procs.peek()).seat; return x == null ? "CIC" : x; }
    if (decision.kind == Kind.RESPOND && privateTac()) for (String o : decision.options) if (o.contains("@")) return "ANY";   // each seat plays its own Tactician cards
    if (decision.side != active || epicSeat == null) return "CIC";
    switch (decision.kind) {
      case ORDER: return epicIdx >= 0 && epicIdx < epicSeat.length ? epicSeat[epicIdx] : "CIC";
      case ORDER_SECTION: return epicStage == 2 && epicSecIdx < epicSeat.length ? epicSeat[epicSecIdx] : epicIdx >= 0 && epicIdx < epicSeat.length ? epicSeat[epicIdx] : "CIC";
      case MOVE: case COMBAT: return "ANY";   // every seat at once, each with its own units
      case SELECT_HEX: if (!procs.isEmpty()) return privateTac() ? "ANY" : "CIC";   // a Tactician card's hex: whoever played it
      // fall through: Short Supply's hex
      case SELECT_PIECE: return phase == Phase.ORDER && epicIdx >= 0 && epicIdx < epicSeat.length ? epicSeat[epicIdx] : "CIC";   // Elan, Rally, March Move
      default: return "CIC";
    }
  }
  /** Take Command played and no Leader chosen for it yet (a click on a hex with a Leader then means the Leader). */
  /**
   * Take Command, the Leader just ordered (Mark, 15 Nov 2026: "the illustrated group could have been auto-ordered once
   * Delaborde was ordered"): the units the command would order with him when there is no choice to make, that is when
   * every unit that could join the chain fits in the orders left; empty otherwise, or once any unit of the chain is
   * ordered. A question only (worked out on a copy): the screen orders them, one logged ORDER each.
   */
  public List<Integer> takeCommandGroup() {
    if (decision == null || decision.kind != Decision.Kind.ORDER || effective == null || !effective.isTakeCommand() || tcLeader == null || history.isEmpty()) return Collections.emptyList();
    Action last = history.get(history.size() - 1);   // only just after the Leader was ordered (a unit may be in the chain already: Orders.tcCanAdd, TC_1115)
    if (last.type != Action.Type.ORDER || last.intArg(0) != tcLeader) return Collections.emptyList();
    Game c;
    try { c = GameCopy.copyable(this) ? GameCopy.copy(this, new Random(0)) : replay(scenario, encodedHistory()); } catch (RuntimeException e) { return Collections.emptyList(); }
    List<Integer> l = new ArrayList<>();
    for (int guard = 0; guard < 12; guard++) {
      List<Integer> cand = new ArrayList<>();
      for (int id : Orders.orderable(c)) if (!c.piece(id).isLeader()) cand.add(id);
      if (cand.isEmpty()) return l;
      if (cand.size() > Orders.remaining(c)) return Collections.emptyList();   // more than fit: the player chooses
      for (int id : cand) {
        try { c.apply(new Action(Action.Type.ORDER, String.valueOf(id))); } catch (RuntimeException e) { return Collections.emptyList(); }
        l.add(id);
        if (c.decision == null || c.decision.kind != Decision.Kind.ORDER) return Collections.emptyList();
      }
    }
    return Collections.emptyList();
  }
  /** The Leader Take Command was issued to this turn, or null. */
  public Integer takeCommandLeader() { return tcLeader; }
  public boolean takeCommandLeaderPending() { return effective != null && effective.isTakeCommand() && tcLeader == null && decision != null && decision.kind == Decision.Kind.ORDER; }
  public List<String> log() { return Collections.unmodifiableList(log); }
  public List<Msg> logMsgs() { return Collections.unmodifiableList(logMsgs); }
  public int overrideCount() { return overrides; }
  public String sideName(Side s) { return scenario.sideName.get(s); }
  public List<Piece> pieces() { return Collections.unmodifiableList(pieces); }
  /**
   * What waits off the battlefield to come on later (the Special Window, v4.2.11's F2; Mark, 23 Nov 2026): kind "reserve"
   * (pieces kept off the battlefield: entry:GROUP reinforcements that enter when ordered, a forced march, Leaders of
   * Honor; detail is the piece's reserve), "timeline" (detail: the step it arrives at), "turn" (at the start of the
   * side's Nth turn), "endturn" (at its end), "trigger" (when the scenario's trigger is met) and "roll" (a reinforcement
   * roll each turn: the unit types it may give). Read only: nothing here changes the game.
   */
  public static final class Waiting {
    public final Side side; public final String kind, detail; public Nation nation;
    public final List<Piece> pieces = new ArrayList<>(); public final List<String> codes = new ArrayList<>(); public String leader;
    /** The hexes the group sets up on (an arrival's zone; empty for the others). */
    public final List<Hex> hexes = new ArrayList<>();
    Waiting(Side side, String kind, String detail) { this.side = side; this.kind = kind; this.detail = detail; }
  }
  /** The side's own turn number now (its Nth turn has begun), counted as the engine counts it ((turn+1)/2 on turn). */
  int sideTurn(Side s) { return s == active() ? (turn + 1) / 2 : turn / 2; }
  public List<Waiting> waiting() {
    List<Waiting> l = new ArrayList<>(); Map<String, Waiting> res = new LinkedHashMap<>();
    for (Piece p : pieces) {
      if (p.gone || p.hex != null || p.reserve == null) continue;
      res.computeIfAbsent(p.side + "|" + p.reserve, k -> new Waiting(p.side, "reserve", p.reserve)).pieces.add(p);
    }
    l.addAll(res.values());
    if (phase == Phase.OVER) return l;
    for (int ai = 0; ai < scenario.arrivals.size(); ai++) {
      Scenario.Arrival r = scenario.arrivals.get(ai);
      if (r.defer && option(SCEN_1123B)) {   // AC03: units that found no room, entering on the side's next turn
        Waiting d = new Waiting(r.side, "turn", String.valueOf(sideTurn(r.side) + 1)); d.nation = r.nation;
        List<String> dl = new ArrayList<>();
        for (int k = 0; k < r.units.size() + r.leaders().size(); k++) if (marks.containsKey("DEFER:" + ai + ":" + k)) { if (k < r.units.size()) d.codes.add(r.units.get(k)); else dl.add(r.leaders().get(k - r.units.size())); }
        if (!dl.isEmpty()) d.leader = String.join(", ", dl);
        if (!d.codes.isEmpty() || d.leader != null) l.add(d);
      }
      Waiting w;
      if (r.trigger) { if (!option(SCEN_1116) || marks.containsKey("REACH")) continue; w = new Waiting(r.side, "trigger", ""); }
      else if (r.cards > 0) { int k = marks.getOrDefault("CARDS:" + r.side, 0); if (!option(SCEN_1123B) || k >= r.cards) continue; w = new Waiting(r.side, "cards", r.cards + "|" + k); }
      else if (r.endTurn > 0) { int k = sideTurn(r.side); if (!option(SCEN_1115) || k > r.endTurn || (k == r.endTurn && active() != r.side)) continue; w = new Waiting(r.side, "endturn", String.valueOf(r.endTurn)); }
      else if (r.turn > 0) { if (!option(SCEN_1115) || sideTurn(r.side) >= r.turn) continue; w = new Waiting(r.side, "turn", String.valueOf(r.turn)); }
      else { if (!option(SCEN_1114) || scenario.timeline == null || r.at <= timeline || option(SpecialRules.NO_PRUSSIANS)) continue; w = new Waiting(r.side, "timeline", String.valueOf(r.at)); }
      w.nation = r.nation; w.codes.addAll(r.units); w.leader = r.moreLeaders.isEmpty() ? r.leader : String.join(", ", r.leaders()); w.hexes.addAll(r.hexes); l.add(w);
    }
    for (Scenario.Reinforce r : scenario.reinforce.values()) {
      if (r.hex == null || !option(SCEN_1110)) continue;
      Waiting w = new Waiting(r.side, "roll", String.valueOf(r.dice)); w.nation = r.nation;
      for (String c : r.table.values()) if (!w.codes.contains(c)) w.codes.add(c);
      l.add(w);
    }
    return l;
  }
  public Piece piece(int id) { for (Piece p : pieces) if (p.id == id) return p; throw new IllegalArgumentException("No piece " + id); }
  public Set<Hex> heldObjectives() { Set<Hex> r = new LinkedHashSet<>(); for (Hex h : board.allHexes()) if (objectiveHolder(h) != null) r.add(h); return r; }
  public int historySize() { return history.size(); }
  /**
   * Rule handling that changed and that a game in progress may take from the start of a turn (Mark, 9 Nov 2026: a game
   * in progress must not stay on the old handling): a logged SETTING|ALL|UPGRADE|... adds them; the moves before it
   * replay as they were played. Options that only act at the start of a game do nothing once it has begun.
   */
  public static final List<String> UPGRADABLE = Collections.unmodifiableList(Arrays.asList(Tactics.TAC_TIMING, Tactics.TAC_TIMING2, Tactics.CFR_HEXES,
      Combat.FALLBACK_STAY, Combat.FW_HALT, Tactics.CT_LAST, Combat.SQUARE_KEEPS_CARD, "ICONIC", "OBJ_HELD_START", Epic.ELAN_FIRST, "GU_ROLL", Combat.ROCKETS, Orders.ELAN_WILD, Combat.RU_MI_DOWN, Combat.CARDS_2611, Game.CA_COPY, Combat.LEADER_ONE, Combat.FW_TERRAIN, Overrides.PLACE_MOVES, Tactics.LIS_MOVE, Game.SHAKEDOWN_1110, Game.RULES_1110B, Game.SHAKEDOWN_1110C, Game.TC_1110, Game.ANSWERS_1110, Game.ANSWERS_1110B, Game.SCEN_1110, Game.IW_PRUSSIAN, Game.SCEN_1113, Game.SCEN_1114, Game.SCEN_1115, Game.SCEN_1116, Game.SCEN_1117, Game.SCEN_1118, Game.SCEN_1123, Game.SCEN_1123B, Game.SCEN_1123C, Game.FIX_1111, Game.FIX_1111B, Game.IFL_ENGINE, Game.IFL_HOLD, Game.FIX_1111C, Game.ANSWERS_1112, Game.VB_REOCCUPY, Game.TC_1115, Game.SQ_1115, Game.HTL_NEEDED, Game.FALLBACK_ONCE, Game.BLOCKED_IGNORE, Game.CT_OTHER_COPY, Game.STOP_HALT, Game.LBO_ORDERING, Game.FALLBACK_AFTER, Game.ONE_BATTLE, Game.SHORT_IGNORE, Game.MANUAL_ALL, Game.REACT_FIT, Game.SQ_FH, Game.TC_REVERT, Game.TAC_ENABLES, Game.MR_ANY_ORDER, Game.MANUAL_TOOLS, Game.MAJ_MORE, Game.CFR_ONE_LEADER, Game.TC_CHOICE, Game.OWN_STRENGTH, Game.REVIEW_1118, Game.FW_OUT, Game.FW_FRONT, Game.ROLL_FIRST, Game.GAR_FLAGS, Game.GAR_RETREAT, Game.LBO_CONVERT, Game.BB_NOCONFIRM, Game.ARR_FIRSTHEX, Game.IMP_KEEP, Game.ARR_MOVED, Epic.ELAN_FIRST_CA, GrandBattle.LEADERSHIP_SEC, Game.IIL_GROUND, Game.IIL_LIGHT, Epic.GU_ORDERS_ONLY, Epic.GU_FIRST, Epic.ONE_PASS, Epic.ONE_PASS_ALL, Game.SQ_SPARE, Epic.CA_END, Game.SQ_AUTO, Epic.AF_DISCARD, GrandBattle.PLAYED_ONCE, GrandBattle.FULL_PLAYS, Game.FEWEST_IGNORE, Game.REACT_SEEN, Game.BB_ASK));
  /** The newer rule handling this game does not have yet (empty for games started on the current version). */
  public List<String> missingUpgrades() { List<String> l = new ArrayList<>(); if (turn > 0) for (String o : UPGRADABLE) if (!options.contains(o)) l.add(o); return l; }
  /** Tactician cards played in place (the UI's hand): see Tactics.inPlace / inPlaceWindow. */
  public List<String> tacInPlace(Side s, Piece p) { return mineOnly(s, Tactics.inPlace(this, s, p)); }
  public static boolean tacInPlaceWindow(Decision d) { return Tactics.inPlaceWindow(d); }
  /** Tactician cards side s may play at once, outside the windows (Light Infantry Skirmish while moving: Tactics.duringMove). */
  public List<String> tacDuringMove(Side s) { return mineOnly(s, Tactics.duringMove(this, s)); }
  /** Why Tactician card t cannot go on piece p now (a "ui.tacWhy.*" key), or null (Tactics.whyNot). */
  public String[] tacWhyNot(Tactician t, Piece p) { return Tactics.whyNot(this, t, p); }
  public String tacPhase(Tactician t) { return Tactics.phase(this, t); }
  /** The hexes piece p may battle now (for tools and tests). */
  public List<Hex> attackTargets(Piece p) { return Combat.targets(this, p); }
  /** The orders the Command card itself has given (#165): what counts against its limit. Not the pieces ordered besides
   *  it (Leader Bonus Orders, an Epic initiative roll, a Flank March), nor a unit ordered through its Leader. */
  public int cardOrders() { return Orders.orderedPieces(this).size(); }
  /** The pieces of the side on turn ordered besides the Command card (#165); a Leader who goes with his unit, ordered
   *  with it, is not counted again. */
  public int extraOrders() {
    int n = 0;
    for (Piece p : own(active)) {
      if (!p.ordered || !p.extraOrder || p.orderCard != null) continue;
      if (p.isLeader()) { Piece u = unitAt(p.hex); if (u != null && u.side == p.side && u.ordered && u.extraOrder) continue; }
      n++;
    }
    return n;
  }
  /** True if the last step revealed hidden information (dice rolled or cards drawn): it may not be undone. */
  /** Is this side skipping First Strike pauses now (its standing choice)? */
  public boolean skippingFirstStrike(Side s) {
    int m = fsSkip.getOrDefault(s, 0);
    return m == 3 || (m == 1 && fsSkipLeft.getOrDefault(s, 0) > 0) || (m == 2 && fsSkipTurn.getOrDefault(s, -1) == turn);
  }
  /** The side's standing First Strike choice: 0 ask, 1 next combat, 2 this turn, 3 until it asks again. */
  /** WO02 (SCEN_1117): the raft bridge's hex while it stands (its explosive marker is drawn there), or null. */
  public Board.Hex raftBridge() { return scenario.raft == null || !option(SCEN_1117) || marks.containsKey("RAFT_DOWN") ? null : (Board.Hex) scenario.raft[0]; }
  /** WO02: the sabres rolled on the raft bridge so far, and the number that destroys it. */
  public int raftSabres() { return marks.getOrDefault("RAFT", 0); }
  public int raftSabresNeeded() { return scenario.raft == null ? 0 : (Integer) scenario.raft[2]; }
  /** True when, this turn, that side was not asked about a reaction card because it chose not to be (Marc, #188). */
  public boolean reactionSkippedThisTurn(Side s) { return skippingFirstStrike(s) && fsSkippedTurn.getOrDefault(s, -1) == turn; }
  public int firstStrikeSkipMode(Side s) { return skippingFirstStrike(s) ? fsSkip.getOrDefault(s, 0) : 0; }
  /** Did step i roll dice, draw cards or show hidden information (a face-down card turned up)? */
  public boolean stepRevealed(int i) { if (i < 0 || i >= history.size()) return false; Action a = history.get(i); return !a.rolls.isEmpty() || a.seed != null || (a.hiddenParts() && !(a.onlyPlayedCardShown() && !alphaRules)) || stepShown.contains(i); }   // (a card play that only shows the played card: taken back, the card is hidden again; not in 12 Days)
  /** Undo and Redo (core's Undo, docs/standards.md, Mark 13 Nov 2026, #332): the shortest history the player on side me
   *  may undo back to: only his own steps, never past a roll, a draw or the opponent's decision. me null: solo and
   *  hot-seat, no limit (back to just after the start). */
  public int undoLimit(Side me) { return ccue.engine.Undo.limit(history.size(), this::stepRevealed, this::stepActor, me); }
  /** Whether any step from this one on rolled dice or drew cards (its randomness shown): what Undo cannot take back. */
  public boolean revealedSince(int step) { for (int i = Math.max(0, step); i < history.size(); i++) if (stepRevealed(i)) return true; return false; }
  public boolean lastStepRevealed() { return !history.isEmpty() && stepRevealed(history.size() - 1); }

  public Piece unitAt(Hex h) { for (Piece p : pieces) if (!p.gone && !p.isLeader() && h.equals(p.hex)) return p; return null; }
  public Piece leaderAt(Hex h) { for (Piece p : pieces) if (!p.gone && p.isLeader() && h.equals(p.hex)) return p; return null; }
  public boolean occupied(Hex h) { return unitAt(h) != null || leaderAt(h) != null; }
  public Piece attachedLeader(Piece unit) { return unit.hex == null ? null : leaderAt(unit.hex); }
  public boolean isLoneLeader(Piece p) { return p.isLeader() && unitAt(p.hex) == null; }

  // ------------------------------------------------------------------ action entry

  /** Apply a fresh local action (randomness is generated and recorded). Throws IllegalArgumentException if illegal. */
  public void apply(Action a) {
    if (!a.rolls.isEmpty()) throw new IllegalArgumentException("Fresh actions carry no randomness");
    applyRecorded(a);
  }

  /** Apply an action that may carry recorded randomness (from the network, a log or a save). */
  public void applyRecorded(Action a) {
    List<Action> before = new ArrayList<>(history);   // encoded only if the action fails (encoding the whole history on every action made long games slow: function tests, 18 Nov 2026)
    try {
      current = a; a.resetDraws();
      if (a.prov == 'P') {   // secured by both clients: the seed must be the one the values make, the link a fresh one of the responder's chain
        String[] f = a.proof == null ? new String[0] : a.proof.split(":");
        if (f.length != 3 || !Fair.seed(f[0], f[1], a.core()).equals(a.seed)) throw new IllegalArgumentException("Secure roll does not check out");
        String head = chainHeads.getOrDefault(f[2], f[2]);
        if (Fair.stepsTo(f[1], head, Fair.CHAIN) < 0) throw new IllegalArgumentException("Secure roll does not check out");
        chainHeads.put(f[2], f[1]);   // (put back by restore() if the action fails)
      }
      serviceReroll = false;
      if (a.prov == 'S') {   // from the dice service: proof "n:signature" over this game's id, n, the action's own fingerprint and the seed
        String gid = diceGame();
        if (gid == null && a.type == Action.Type.CONCEDE && "START".equals(a.arg(0))) for (String o : a.args) if (o.startsWith("DICE:")) gid = o.substring(5);
        int n = a.serviceN(), last = lastServiceN();
        String sig = a.proof == null || a.proof.indexOf(':') < 0 ? "" : a.proof.substring(a.proof.indexOf(':') + 1);
        // numbers only go up; a jump means numbers were used by actions later undone (shown as a re-roll)
        boolean ok = gid != null && n > last && (last > 0 || n == 1) && Fair.serviceSigned(Fair.serviceMessage(gid, n, Fair.actionHash(a.core()), a.seed), sig);
        if (!ok) throw new IllegalArgumentException("Dice service roll does not check out");
        serviceReroll = n > last + 1;
      }
      if (hh != null) hh.begin(this, a);   // hidden hands: the service's deals checked, revealed cards turned up
      Side actor = actorOf(a);
      int[] pos = { (turn + 1) / 2, phase.ordinal() + 1, turn };   // the round and phase (stepIndex), and the turn (Back and Reset)
      shownNow = false;
      dispatch(a);
      pump();
      if (SpecialRules.reachTrigger(this)) pump();   // KB01: both sides' reinforcements at once (SCEN_1116)
      SpecialRules.iceAfter(this);   // PS04: retreats across thin ice (SCEN_1117)
      SpecialRules.afterAction7(this);   // GG05 the hand cap, and the other checks after every action (SCEN_1123B)
      if (solo != null) solo.reconcile(this);   // CDG: a card another rule took from a hand or gave it
      refreshObjectives();
      checkVictory();
      if (hh != null) { hh.end(this); if (hh.unusedNow > 0) log("log.handsUnused", hh.unusedNow); hh.moved(a); }   // hidden hands: every deal used, every card that left its owner's hand shown
      history.add(a); stepActor.add(actor); stepPos.add(pos); if (shownNow) stepShown.add(history.size() - 1);
      keepSnap();
    } catch (RuntimeException ex) {
      if (!noRestore) { List<String> enc = new ArrayList<>(); for (Action x : before) enc.add(x.encode()); restore(enc); }
      throw ex instanceof IllegalArgumentException ? ex : new IllegalArgumentException(ex.toString(), ex);
    } finally { current = null; }
  }

  /** A tutorial lesson's game: its hands are set by the lesson, so a refused action is not undone by replaying the
   *  history (the replay would deal other hands); the lesson rebuilds the game itself (LessonGame.apply). */
  boolean noRestore;
  private void restore(List<String> enc) {
    Game g = replay(scenario, enc, new Random(0), hh);
    pieces.clear(); for (Piece p : g.pieces) pieces.add(p);
    for (Side s : Side.values()) { hands.put(s, g.hands.get(s)); squareTrack.put(s, g.squareTrack.get(s)); banners.put(s, g.banners.get(s)); bannerLog.put(s, g.bannerLog.get(s)); bannerTrack.put(s, g.bannerTrack.get(s)); }
    deck.clear(); deck.addAll(g.deck); discard.clear(); discard.addAll(g.discard);
    for (Side s : Side.values()) { tacHands.put(s, g.tacHands.get(s)); tacOwner.put(s, g.tacOwner.get(s)); }
    extras.clear(); extras.addAll(g.extras); natSeat.clear(); natSeat.putAll(g.natSeat);
    manual.clear(); manual.addAll(g.manual); supervised.clear(); supervised.addAll(g.supervised); manualCards = g.manualCards;
    tacDeck.clear(); tacDeck.addAll(g.tacDeck); tacDiscard.clear(); tacDiscard.addAll(g.tacDiscard); tacUsedOn.clear(); tacUsedOn.addAll(g.tacUsedOn); tacOn.clear(); for (Map.Entry<Integer, List<Tactician>> e : g.tacOn.entrySet()) tacOn.put(e.getKey(), new ArrayList<>(e.getValue()));
    objHeld.clear(); objHeld.putAll(g.objHeld); objTaken.clear(); objTaken.addAll(g.objTaken); objStart.clear(); objStart.addAll(g.objStart); objEver.clear(); objEver.addAll(g.objEver);
    flankPos = g.flankPos; flankStage = g.flankStage; flankOrdersDone = g.flankOrdersDone; cardDecisionPending = g.cardDecisionPending;
    ironWill.clear(); ironWill.putAll(g.ironWill); guerrilla.clear(); guerrilla.putAll(g.guerrilla); guerrillaPool.clear(); guerrillaPool.putAll(g.guerrillaPool);
    exited.clear(); exited.putAll(g.exited); attackFrom = g.attackFrom; iflMover = g.iflMover;
    board.copyFieldWorks(g.board);
    if (g.scenario.raft != null) board.copyMap(g.board);   // WO02: the raft bridge as it stands (SCEN_1117)
    lastPlayed.clear(); lastPlayed.putAll(g.lastPlayed); lastSection.clear(); lastSection.putAll(g.lastSection);
    lastEpicCards.clear(); lastEpicCards.putAll(g.lastEpicCards); lastEpicSecs.clear(); lastEpicSecs.putAll(g.lastEpicSecs);
    firstStrikeDraws.clear(); firstStrikeDraws.addAll(g.firstStrikeDraws); solo = g.solo == null ? null : g.solo.copy();
    fsSkip.clear(); fsSkip.putAll(g.fsSkip); fsSkipLeft.clear(); fsSkipLeft.putAll(g.fsSkipLeft); fsSkipTurn.clear(); fsSkipTurn.putAll(g.fsSkipTurn); bbTurn.clear(); bbTurn.putAll(g.bbTurn); fsSkippedTurn.clear(); fsSkippedTurn.putAll(g.fsSkippedTurn);
    standing.clear(); for (Map.Entry<Side, TreeMap<String, String>> e : g.standing.entrySet()) standing.put(e.getKey(), new TreeMap<>(e.getValue()));
    procs.clear(); for (Proc p : g.procs) procs.addLast(p.rebind(this));
    history.clear(); history.addAll(g.history); snap = g.snap; snapAt = g.snapAt; snapLast = g.snapLast;
    log.clear(); log.addAll(g.log); logMsgs.clear(); logMsgs.addAll(g.logMsgs); rolls.clear(); rolls.addAll(g.rolls);
    turnRollStart = g.turnRollStart; battleRollStart = g.battleRollStart;
    options.clear(); options.addAll(g.options);
    { HiddenHands old = hh; hh = g.hh; if (hh != null) hh.keep(old); }
    combatNo = g.combatNo; active = g.active; turn = g.turn; phase = g.phase; winner = g.winner; played = g.played; effective = g.effective; playedDiscarded = g.playedDiscarded; tcAutoDetach = g.tcAutoDetach;
    command = g.command; forceMarchFlank = g.forceMarchFlank; decision = g.decision; overrides = g.overrides; agreedDice = g.agreedDice;
    elanInf = g.elanInf; elanCav = g.elanCav; elanArt = g.elanArt; elanLdr = g.elanLdr; rallyLeft = g.rallyLeft;
    scoutDraw = g.scoutDraw; shortSupplyPiece = g.shortSupplyPiece; tcLeader = g.tcLeader;
    tacBeforeDone = g.tacBeforeDone; tacAfterDone = g.tacAfterDone; tacEndDone = g.tacEndDone; endHeld = g.endHeld; pendingAfterWindow = g.pendingAfterWindow; it = g.it == null ? null : g.it.copy();
    rack.clear(); rack.addAll(g.rack); epicCards = g.epicCards == null ? null : g.epicCards.clone(); epicSec = g.epicSec == null ? null : g.epicSec.clone();
    epicIdx = g.epicIdx; epicStage = g.epicStage; epicSecIdx = g.epicSecIdx;
    epicRackFirst = g.epicRackFirst; epicHandSec = g.epicHandSec; epicRackSec = g.epicRackSec; epicRackWasFirst = g.epicRackWasFirst;
    epicBoard = g.epicBoard == null ? null : g.epicBoard.clone(); subCommand = g.subCommand;
    guUsed = g.guUsed; guAsked = g.guAsked; scoutOne = g.scoutOne; subScoutDone = g.subScoutDone; guAskedFor = g.guAskedFor; handGrowDone = g.handGrowDone;
    firstCard.clear(); firstCard.putAll(g.firstCard); firstCardAsked = g.firstCardAsked; conscriptAsked = g.conscriptAsked; turnEndDone = g.turnEndDone; timeline = g.timeline; forcePos = g.forcePos; forceTurn = g.forceTurn;
    barricadeDown = g.barricadeDown; barricadeAsked = g.barricadeAsked; groupPaid.clear(); groupPaid.addAll(g.groupPaid); handLost.clear(); handLost.putAll(g.handLost); marks.clear(); marks.putAll(g.marks); dsp = g.dsp == null ? null : g.dsp.copy();
    corpsHands.clear(); corpsHands.putAll(g.corpsHands); squareOwner.clear(); squareOwner.putAll(g.squareOwner); hotSeats.clear(); hotSeats.putAll(g.hotSeats); visits.clear(); visits.putAll(g.visits); dealDiscardDone = g.dealDiscardDone; dealDeferred = g.dealDeferred; dealLast = g.dealLast; battleBegun = g.battleBegun; endReason = g.endReason; redeployAsked = g.redeployAsked; hungarianAsked = g.hungarianAsked;
    elanPre = g.elanPre == null ? null : g.elanPre.clone(); epicOwn = g.epicOwn == null ? null : g.epicOwn.clone(); epicCmd = g.epicCmd == null ? null : g.epicCmd.clone(); epicHalf = g.epicHalf == null ? null : g.epicHalf.clone();
    gbQueue.clear(); gbQueue.addAll(g.gbQueue); gbPlayed.clear(); gbPlayed.addAll(g.gbPlayed); gbSeat = g.gbSeat;
    marchIdx = g.marchIdx; marchDoneFor = g.marchDoneFor; marchLeft = g.marchLeft; initDone = g.initDone; otmOn = g.otmOn; otmDone = g.otmDone; otmLeft = g.otmLeft; starsUnused.clear(); starsUnused.addAll(g.starsUnused);
    epicSeat = g.epicSeat == null ? null : g.epicSeat.clone(); seatIdx = g.seatIdx;
    logMark.clear(); logMark.addAll(g.logMark); logStep.clear(); logStep.addAll(g.logStep); stepActor.clear(); stepActor.addAll(g.stepActor); stepShown.clear(); stepShown.addAll(g.stepShown); stepPos.clear(); stepPos.addAll(g.stepPos); chainHeads.clear(); chainHeads.putAll(g.chainHeads);
    lastTurn = g.lastTurn; turnStartRec = g.turnStartRec; catchUp = g.catchUp; overAtStart = g.overAtStart; overStartGain = g.overStartGain; catchUpLocked.clear(); catchUpLocked.addAll(g.catchUpLocked);
    overrideHold = g.overrideHold;
  }

  int rand(int n) {
    int v;
    if (current != null && current.rollCursor < current.rolls.size()) {
      v = current.rolls.get(current.rollCursor++);
      if (v < 0 || v >= n) throw new IllegalArgumentException("Recorded random value out of range");
    } else if (current != null && !steering() && (current.seed != null || option(SEEDED))) {   // one seed per action (made here if none was given)
      if (current.seed == null) { byte[] b = new byte[32]; for (int i = 0; i < 32; i++) b[i] = (byte) rng.nextInt(256); current.withSeed('L', Fair.hex(b), null); }
      current.drew = true;
      v = current.next(n);
    } else {
      v = rng.nextInt(n);
      if (current != null) { current.rolls.add(v); current.rollCursor++; }
    }
    return v;
  }
  Face rollDie() {
    if (steerDie != null && !recordedLeft()) { Face f = steerDie.get(); if (f != null) return Face.DIE[steered(6, Arrays.asList(Face.DIE).indexOf(f))]; }
    return Face.DIE[rand(6)];
  }

  /**
   * Steering for a game read from a classic log (ccnue.legacy.V4Replay, Mark 6 Dec 2026: the live v4 bridge's turn
   * reader): the die, the Command card and the Tactician card the log has, in place of random ones. Each is recorded in
   * the action's rolls, so the history replays without the log. Null, or a hook answering null: random as usual.
   */
  public transient java.util.function.Supplier<Face> steerDie;
  public transient java.util.function.Supplier<Card> steerCard;
  public transient java.util.function.Supplier<Tactician> steerTac;
  /** As steerTac, told the side that draws (the Epic v4 reader: each side's draws in the log's order for that side); null: steerTac. */
  public transient java.util.function.Function<Side, Tactician> steerTacFor;
  /** The card a random pick from a hand takes (a square's card, a card lost at random), where the log shows it. */
  public transient java.util.function.Function<List<Card>, Card> steerHandCard;
  /** A random card's place in a hand (steered where the log names the card). */
  int randCard(List<Card> hand) {
    if (steerHandCard != null && !recordedLeft()) { Card w = steerHandCard.apply(Collections.unmodifiableList(hand)); int i = w == null ? -1 : hand.indexOf(w); if (i >= 0) return steered(hand.size(), i); }
    return rand(hand.size());
  }
  /** The battle dice unit a would roll against the hex th now, as an ordered attack (a classic log's reader matches a
   *  roll to its attacker when the log does not name it). */
  public int attackDiceAgainst(Piece a, Hex th) { return Combat.diceVs(this, a, a.hex, th, Board.distance(a.hex, th) == 1, true); }
  /** A steered game records every random number in its actions' rolls (none from a seed), in the order they were drawn,
   *  so steered and random values replay in step. */
  boolean steering() { return steerDie != null || steerCard != null || steerTac != null || steerTacFor != null || steerHandCard != null; }
  /** The action being applied still has recorded randomness to give (a replay): steering waits. */
  private boolean recordedLeft() { return current != null && current.rollCursor < current.rolls.size(); }
  /** A random number below n that steering chose (v), recorded in the action. */
  private int steered(int n, int v) {
    if (v < 0 || v >= n) return rand(n);
    if (current != null) { current.rolls.add(v); current.rollCursor++; }
    return v;
  }
  List<Face> rollDice(int n) {
    if (steerRoll != null && !recordedLeft()) steerRoll.accept(n);
    try { List<Face> l = new ArrayList<>(); for (int i = 0; i < n; i++) l.add(rollDie()); return l; }
    finally { if (steerRoll != null) steerRoll.accept(-1); }
  }
  /** Steering (a classic log read): told each roll of n dice as it starts, and -1 as it ends, so a log's roll is read as
   *  one throw (its excess dice discounted, missing dice misses). */
  public transient java.util.function.IntConsumer steerRoll;

  void log(String key, Object... args) { log(new Msg(key, args)); }
  void log(Msg m) {
    m = stamp(m);   // each piece with the hex it stands on now (hex labels in the log; BGA style, Mark 6 Nov 2026)
    String s; Text.PLAIN.set(Boolean.TRUE); try { s = Text.EN.render(this, m); } finally { Text.PLAIN.set(Boolean.FALSE); }
    logMsgs.add(m); log.add(s); logStep.add(current != null ? history.size() : -1);
    logMark.add(current != null && current.drew ? (current.secured() ? (current.prov == 'S' && serviceReroll ? 'R' : 'S') : 'U') : ' ');
    if (logListener != null) logListener.accept(s);
  }
  /** The message with every piece reference stamped with the piece's present hex ({@link At}). */
  Msg stamp(Msg m) {
    // a piece standing on a hex the line also names (it moved, retreated or took ground there): the label goes with
    // the hex, not twice, nor as if it were where the piece came from
    Set<Hex> named = new HashSet<>(); for (Object o : m.args) if (o instanceof Hex) named.add((Hex) o);
    Object[] a = new Object[m.args.length]; for (int i = 0; i < a.length; i++) a[i] = stampArg(m.args[i], named); return new Msg(m.key, a);
  }
  private Object stampArg(Object o, Set<Hex> named) {
    if (o instanceof Msg.P) { int id = ((Msg.P) o).id; Piece p = null; for (Piece x : pieces) if (x.id == id) p = x; Hex h = p == null ? null : p.hex; return new At(id, h != null && named.contains(h) ? null : h); }
    if (o instanceof Piece) { Piece p = (Piece) o; return new At(p.id, p.hex != null && named.contains(p.hex) ? null : p.hex); }
    if (o instanceof Msg) return stamp((Msg) o);
    if (o instanceof Msg.Join) { List<Object> l = new ArrayList<>(); for (Object x : ((Msg.Join) o).parts) l.add(stampArg(x, named)); return new Msg.Join(l); }
    return o;
  }
  /** The log line's mark: ' ' (no dice or draw), 'S' (secured), 'U' (unsecured). */
  public char logMark(int i) { return i < logMark.size() ? logMark.get(i) : ' '; }
  /** The history step a log line was written in (-1: outside any action, e.g. the set-up). For the screen (#183). */
  /** The Fair Play service's number for an action's roll (its audit page lists it), or 0 when the action was not rolled by the service. */
  /** How an action's randomness was made: 'S' the dice service, 'P' both players' clients, 'L' this client alone, ' ' none. */
  public char randomAt(int step) {
    if (step < 0 || step >= history.size()) return ' ';
    Action a = history.get(step);
    return a.seed != null ? (a.prov == 'S' || a.prov == 'P' ? a.prov : 'L') : a.rolls.isEmpty() ? ' ' : 'L';
  }
  public int serviceNAt(int step) { return step >= 0 && step < history.size() ? history.get(step).serviceN() : 0; }
  public int logStep(int i) { return i < logStep.size() ? logStep.get(i) : -1; }
  /** The side whose action a history step was, or null (#183). */
  /** The turn and phase step i was taken in (Back and Reset, Mark 1 Dec 2026), or -1 / null when not known. */
  public int stepTurn(int step) { return step >= 0 && step < stepPos.size() && stepPos.get(step).length > 2 ? stepPos.get(step)[2] : -1; }
  public Phase stepPhase(int step) { return step >= 0 && step < stepPos.size() ? Phase.values()[stepPos.get(step)[1] - 1] : null; }
  public Side stepActor(int step) { return step >= 0 && step < stepActor.size() ? stepActor.get(step) : null; }
  /** The game position of a history step, "t&lt;turn&gt;.&lt;phase&gt;.&lt;step&gt;" (t3.2.57: the side's turn 3, Order phase,
   *  action 57; phases 1 Card, 2 Order, 3 Move, 4 Battle, 5 End of turn), or null for no step. Chat lines, the battle
   *  log and the saved logs carry it so a note can be matched to the action (Mark, 11 Nov 2026). */
  public String stepIndex(int step) {
    if (step < 0 || step >= stepPos.size()) return null;
    int[] p = stepPos.get(step); return "t" + p[0] + "." + p[1] + "." + step;
  }
  /** The position of the last action taken (what a chat line now refers to), or null before the start. */
  public String positionIndex() { return stepIndex(stepPos.size() - 1); }
  /** Whose action this is: an override or setting names its side; anything else answers the decision in hand. */
  Side actorOf(Action a) {
    if ((a.type == Action.Type.OVERRIDE || a.type == Action.Type.SETTING) && !a.args.isEmpty()) { try { return Side.valueOf(a.arg(0)); } catch (RuntimeException e) { return null; } }
    return decision != null ? decision.side : null;
  }
  /** The Tactician cards played on this piece this turn, by either side (public: each was logged as it was played). */
  public List<Tactician> tacticiansOn(Piece p) { List<Tactician> l = p == null ? null : tacOn.get(p.id); return l == null ? Collections.<Tactician>emptyList() : Collections.unmodifiableList(l); }
  void noteTacOn(Piece p, Tactician t) { if (p != null && t != null) tacOn.computeIfAbsent(p.id, k -> new ArrayList<>()).add(t); }
  /** Any roll or draw in this game was secured: from then on the log shows which ones were and which were not. */
  public boolean secureGame() { for (Action a : history) if (a.secured()) return true; return false; }
  /** Rolls and draws so far: {secured, unsecured} (actions that rolled or drew). */
  public int[] randomCounts() { int s = 0, u = 0; for (Action a : history) if (a.seed != null || !a.rolls.isEmpty()) { if (a.secured()) s++; else u++; } return new int[] { s, u }; }
  /** English rendering with this game's names. */
  public String en(Msg m) { return Text.EN.render(this, m); }
  Decision dec(Decision.Kind k, Side s, String key, Object... args) { Msg m = new Msg(key, args); return new Decision(k, s, m, en(m)); }
  GameError err(String key, Object... args) { Msg m = new Msg(key, args); return new GameError(m, en(m)); }

  // ------------------------------------------------------------------ dispatch

  void need(boolean ok, String key, Object... args) { if (!ok) throw err(key, args); }

  private void dispatch(Action a) {
    if (a.type == Action.Type.CONCEDE && "START".equals(a.arg(0))) {
      for (int i = 1; i < a.args.size(); i++) options.add(a.args.get(i));
      if (Epic.on(this) && !option("DECK:GMT75")) options.add("DECK:GMT90");   // EPIC and Grand Battles: the GMT deck and Tacticians
      if (gmtDeck()) { options.add("GRAND_BATTERY"); options.add("GARRISON"); }   // always in play with the GMT deck
      doStart(); return;
    }
    if (a.type == Action.Type.OVERRIDE) { Overrides.apply(this, a); return; }
    if (a.type == Action.Type.SETTING && Dispatches.setting(this, a)) return;   // Dispatches (Community option)
    if (a.type == Action.Type.SETTING && "HOTSEAT".equals(a.arg(1))) {   // a player sets his hand aside and takes an empty seat (or goes back)
      Side sd = Side.valueOf(a.arg(0)); String from = a.arg(2), to = a.args.size() > 3 ? a.arg(3) : "";
      need(from != null && seats().contains(from) && (to.isEmpty() || seats().contains(to)), "err.notLegalNow");
      if (to.isEmpty()) { hotSeats.values().remove(from); log("log.hotSeatBack", sd, Msg.k("seat." + from)); return; }
      need(!hotSeats.containsKey(sd + ":" + to), "err.seatTaken");
      hotSeats.values().remove(from); hotSeats.put(sd + ":" + to, from);
      log("log.hotSeat", sd, Msg.k("seat." + from), Msg.k("seat." + to)); return;
    }
    if (a.type == Action.Type.SETTING && "VISIT".equals(a.arg(1))) {   // the CIC's one talk a turn with a commander (Commander's Guide)
      Side sd = Side.valueOf(a.arg(0)); String to = a.arg(2);
      need(turn > 0 && phase != Phase.OVER && sd == active && to != null && visitSeats().contains(to) && !option(HISTORICAL_COMMAND) && !visitedThisTurn(sd), "err.notLegalNow");
      visits.put(sd, turn); log("log.visit", sd, Msg.k("seat." + to)); return;
    }
    if (a.type == Action.Type.SETTING && "READY".equals(a.arg(1))) {   // a seat has finished this phase (the CIC moves it on)
      log("log.seatReady", Side.valueOf(a.arg(0)), Msg.k("seat." + a.arg(2))); return;
    }
    if (a.type == Action.Type.SETTING && "ALL".equals(a.arg(0)) && "UPGRADE".equals(a.arg(1))) {   // a game in progress takes the newer rule handling from here
      need(decision != null && decision.kind == Kind.PLAY_CARD && phase != Phase.OVER, "err.notLegalNow");
      List<String> add = new ArrayList<>();
      for (int i = 2; i < a.args.size(); i++) { String o = a.arg(i); need(UPGRADABLE.contains(o), "err.notLegalNow"); if (options.add(o)) add.add(o); }
      log("log.rulesUpgraded", add.size()); return;
    }
    if (a.type == Action.Type.SETTING && "ALL".equals(a.arg(0)) && HiddenHands.PUBLISH.equals(a.arg(1))) {   // hidden hands: the game over, every card published
      need(hh != null && phase == Phase.OVER, "err.notLegalNow");
      if (hh.published) return;   // (both computers may record it)
      hh.publish(this, a.arg(2)); log("log.handsPublished"); return;
    }
    if (a.type == Action.Type.SETTING && "ALL".equals(a.arg(0)) && "DICE".equals(a.arg(1))) {   // the game registered with the dice service mid-game
      need(diceGame() == null && a.arg(2) != null && a.arg(2).matches("[0-9a-f]{8,64}"), "err.notLegalNow");
      options.add("DICE:" + a.arg(2)); log("log.diceFromHere"); return;
    }
    if (a.type == Action.Type.SETTING && ccue.ai.Coaching.KIND.equals(a.arg(1))) {   // a player's comment on a computer move (training mode): recorded, changes nothing
      ccue.ai.Coaching.Note n = ccue.ai.Coaching.parse(a.args.subList(1, a.args.size()));
      need(n != null && n.index < history.size(), "err.notLegalNow");
      return;
    }
    if (a.type == Action.Type.SETTING && "STANDING".equals(a.arg(1))) {   // a standing instruction (fix 6): SETTING|side|STANDING|key|value
      Side s = Side.valueOf(a.arg(0)); String k = a.arg(2), v = a.arg(3);
      need(STANDING_KEYS.contains(k) && ("ASK".equals(v) || "NEVER".equals(v) || ("ALWAYS".equals(v) && !"CARDS".equals(k))), "err.notLegalNow");
      if ("ASK".equals(v)) { TreeMap<String, String> m = standing.get(s); if (m != null) { m.remove(k); if (m.isEmpty()) standing.remove(s); } }
      else standing.computeIfAbsent(s, x -> new TreeMap<>()).put(k, v);
      log("log.standing." + k + "." + v, s); return;
    }
    if (a.type == Action.Type.SETTING) {   // a standing choice taken back: ask about First Strike again
      Side s = Side.valueOf(a.arg(0));
      need("FS_ASK".equals(a.arg(1)), "err.notLegalNow");
      fsSkip.remove(s); fsSkipLeft.remove(s); fsSkipTurn.remove(s);
      log("log.fsAskAgain", s); return;
    }
    if (a.type == Action.Type.CONCEDE) {
      Side s = Side.valueOf(a.arg(0)); winner = s.other(); phase = Phase.OVER; endReason = "concession";
      log("log.concedes", s, winner); decision = dec(Kind.GAME_OVER, null, "prompt.gameOver"); procs.clear();
      return;
    }
    need(decision != null && phase != Phase.OVER, "err.gameOver");
    if (!procs.isEmpty()) { need(procs.peek().accept(this, a), "err.notLegalNow"); return; }
    if (decision.kind == Kind.CHOOSE_CARD && solo != null && decision.msg != null && "prompt.po3Keep".equals(decision.msg.key)) { solo.acceptKeep(this, a); return; }
    switch (decision.kind) {
      case PLAY_CARD: need(a.type == Action.Type.PLAY_CARD, "err.playCard");
        if (Epic.onePass(this) && "RACK".equals(a.arg(1))) { Epic.rackFirst(this, a); break; }   // EPIC_ONEPASS: the Courier Rack card first
        if (Epic.onePass(this)) epicHandSec = Epic.secArg(a, 1);   // its section, given as it is played
        playCard(Card.valueOf(a.arg(0))); break;
      case ORDER: case ORDER_SECTION: case SELECT_PIECE: case SELECT_HEX: case CHOOSE_CARD: Orders.accept(this, a); break;
      case ASSIGN: if (epicStage == 7) TwoBoards.boardsPick(this, a); else Epic.assign(this, a); break;
      case MOVE:
        if (a.type == Action.Type.MOVES_DONE) { beginCombat(); break; }
        if (a.type == Action.Type.RESPOND) { Tactics.playDuringMove(this, a.arg(0)); if (procs.isEmpty()) moveDecision(); break; }   // Light Infantry Skirmish while moving (LIS_MOVE); Short Supply's hex first (LATE_ORDERS)
        if ((a.type == Action.Type.ORDER || a.type == Action.Type.UNORDER) && lateOrderWindow()) { Orders.late(this, a); break; }   // a spare order, or one taken back (LATE_ORDERS)
        need(a.type == Action.Type.MOVE, "err.moveOrFinish");
        if ("unsquare".equals(a.arg(1))) { leaveSquare(piece(a.intArg(0))); moveDecision(); break; }   // MOVE|id|unsquare (0.1.153)
        move(piece(a.intArg(0)), Board.parse(a.arg(1)));
        break;
      case COMBAT:
        if (a.type == Action.Type.COMBAT_DONE) { endTurn(); break; }
        if (a.type == Action.Type.RESPOND) { Tactics.playDuringMove(this, a.arg(0)); if (procs.isEmpty()) combatDecision(); break; }   // ... and before the first combat
        if ((a.type == Action.Type.ORDER || a.type == Action.Type.UNORDER) && lateOrderWindow()) { Orders.late(this, a); break; }   // LATE_ORDERS: movement opens again for a spare order
        if (a.type == Action.Type.MOVE && lateOrderWindow() && !"unsquare".equals(a.arg(1)) && canStillMove(piece(a.intArg(0)))) {   // LATE_ORDERS: an ordered unit that has not moved, before the first combat
          phase = Phase.MOVE; log("log.lateMoveOpen", active, Msg.p(piece(a.intArg(0))));
          if ("reopen".equals(a.arg(1))) moveDecision(); else move(piece(a.intArg(0)), Board.parse(a.arg(1)));   // MOVE|id|reopen: movement opens, the unit picked up
          break;
        }
        need(a.type == Action.Type.ATTACK, "err.battleOrFinish");
        List<Integer> cac = new ArrayList<>();
        for (int i = 2; i < a.args.size(); i++) cac.add(Integer.parseInt(a.args.get(i)));
        Combat.declare(this, piece(a.intArg(0)), Board.parse(a.arg(1)), cac);
        break;
      default: throw new IllegalArgumentException("Unexpected action " + a);
    }
  }

  /** Run pending procedures until one needs input; then fall back to the phase decision. */
  void pump() {
    while (!procs.isEmpty() && phase != Phase.OVER) {
      Proc p = procs.peek();
      Decision d = p.run(this);
      if (phase == Phase.OVER) break;
      if (procs.peek() != p) continue;          // a child procedure was pushed: run it first
      if (d != null) { decision = d; return; }
      procs.pop();
    }
    if (procs.isEmpty() && phase != Phase.OVER && SpecialRules.lineCounterNow(this)) { pump(); return; }   // PF08: Line Counterattack, once the combat is over (SCEN_1123B)
    if (procs.isEmpty() && phase != Phase.OVER && SpecialRules.shoreFireNow(this)) { pump(); return; }   // JM03: the flotilla (SCEN_1123B)
    if (procs.isEmpty()) agreedDice = null;   // an agreed count lasts only for the combat it was agreed in
    if (phase == Phase.OVER) { decision = dec(Kind.GAME_OVER, null, "prompt.wins", winner); procs.clear(); return; }
    if (procs.isEmpty() && pendingAfterWindow != 0) { int w = pendingAfterWindow; pendingAfterWindow = 0; afterWindow(w); if (!procs.isEmpty()) { pump(); return; } }
    if (procs.isEmpty()) phaseDecision();
  }

  // ------------------------------------------------------------------ turn sequence

  /** Before the start (scenario browser preview): units as the chosen army variants deploy them (as {@link #doStart} does). */
  public void applyVariants(Collection<String> opts) {
    for (Piece p : pieces) if (p.type != null) {
      UnitType v = Types.type(p, opts);
      if (v != p.type) { boolean full = p.blocks == p.type.deployBlocks(); p.type = v; if (full) p.blocks = v.deployBlocks(); }
    }
    Inspired.rename(this, opts);   // Leaders of Honor in place of the scenario's leaders
  }

  private void doStart() {
    need(turn == 0, "err.alreadyStarted");
    Scenario fit = scenario.forOptions(options);   // a game begun before a battle-notes correction: the set-up it had (old:, until:)
    if (fit != scenario) {
      boolean setUp = !sameLines(fit.units, scenario.units) || !sameLines(fit.leaders, scenario.leaders);
      scenario = fit;
      board.copyMap(scenario.buildBoard());   // terrain, labels and field works (no old:, since or until line changed field works before SCEN_1115)
      for (Hex h : board.allHexes()) board.setTerrain(h, scenario.terrain.getOrDefault(h, Terrain.CLEAR));
      if (setUp) buildPieces(scenario);   // MD07: the set-up the game's options give (SCEN_1115)
      for (Side sd : Side.values()) ironWill.put(sd, scenario.ironWill.getOrDefault(sd, 0));
    }
    oldUnitFlags();   // a game begun before SCEN_1111: the Conscript flags its units had
    // army variants switch unit types before the battle (deploying at the variant's strength)
    for (Piece p : pieces) if (p.type != null) {
      UnitType v = Types.type(p, options);
      if (v != p.type) { boolean full = p.blocks == p.type.deployBlocks(); p.type = v; if (full) p.blocks = v.deployBlocks(); }
    }
    Inspired.rename(this, options);
    for (String v : Types.ARMY_VARIANTS) if (option(v)) log("log.variant", Msg.k("variant." + v));
    for (Map.Entry<Integer, String> e : retreat2If.entrySet()) if (option(e.getValue())) piece(e.getKey()).retreat2 = true;
    for (Map.Entry<Integer, String> e : ignore1If.entrySet()) if (option(e.getValue())) piece(e.getKey()).ignore1 = true;
    for (String o : scenario.scenOptions) if (option(o)) log("log.scenOption", Msg.k(Overrides.optKey(o)));
    for (String o : Community.OPTIONS) if (option(o)) log("log.scenOption", Msg.k(Overrides.optKey(o)));
    deck.clear(); for (Card c : Card.values()) for (int i = 0; i < c.countIn(deckName()); i++) if (!SpecialRules.dismountedOut(this, c)) deck.add(c);   // AC02: no Cavalry Charge (SCEN_1123B)
    if (gmtDeck()) log("log.deckGmt", deckName().equals("GMT75") ? 75 : 90);
    solo = Solo.of(this);
    if (option(HiddenHands.OPTION) && hh == null) {   // hidden hands: the service deals from here on
      String tg = null; for (String o : options) if (o.startsWith(HiddenHands.TAC_OPTION + ":")) tg = o.substring(HiddenHands.TAC_OPTION.length() + 1);
      need(diceGame() != null && HiddenHands.supported(this) && (tg != null) == HiddenHands.tactician(this), "err.notLegalNow");
      hh = new HiddenHands(Fair.SERVICE_MODULE, diceGame(), tg); if (option(HiddenHands.ROLLS)) hh.rolls = 0; hh.keep(hhBefore); hh.begin(this, current);
    }
    // MR_FIRST (Mark, 17 Nov 2026, Czarnowo [t1.1.1]: "should not deal Russian cards until Mother Russia is completed.
    // Nor allow any cards to be played"): in a plain two-player game with a Mother Russia roll, the hands are dealt once it is done
    dealDeferred = option(MR_FIRST) && !scenario.motherRussia.isEmpty() && solo == null && !Epic.on(this) && !GrandBattle.on(this) && !TwoBoards.small(this) && !TwoBoards.four(this) && squareAtStart.isEmpty() && !privateNat() && !TwoBoards.gg(this);
    // DEAL_LAST (Mark, 19 Nov 2026: "Don't deal cards until after the Mother Russia roll has been applied - or various start
    // game tokens allocated in the case of Epic / GB"): in every format but Power of Three, the Command cards (hands, the
    // Courier Rack, the Corps Commanders' hands) and the Tactician cards that are not divided among the seats are dealt in
    // beginBattle, after the counters are handed out and any Mother Russia roll is done
    dealLast = option(DEAL_LAST) && solo == null;
    if (dealLast) dealDeferred = true;
    if (!dealDeferred)
    { if (Solo.cdg(this)) solo.deal(this);   // the CDG Solo System: the Card Displays
      else for (Side s : Side.values()) { int n = solo != null ? solo.dealSize() : dealSize(s) + (TwoBoards.gg(this) ? 1 : 0); for (int i = 0; i < n; i++) hands.get(s).add(drawCard(s, n - i)); } }   // GG's way: one more card; Power of Three: three
    if (!dealDeferred) SpecialRules.openingCard(this);   // PS05: La Grande Manoeuvre in the French opening hand (option, SCEN_1117)
    if (solo != null) solo.reconcile(this);   // (CDG: a card the opening rules changed)
    if (!dealLast) dealFormats();
    if (!dealLast) squaresAtStart();
    if (gmtDeck()) {
      for (Tactician t : Tactician.values()) for (int i = 0; i < t.count; i++) if (!SpecialRules.dismountedOut(this, t)) tacDeck.add(t);   // AC02: no Cavalry Leader (SCEN_1123B)
      for (Side s : Side.values()) {
        int n = scenario.tactician.getOrDefault(s, 0);
        if (TwoBoards.four(this)) {   // McGilchrist, four players: each player half his board's share of the Corps Commanders', rounded up
          for (int b = 0; b < 2; b++) { int k = TwoBoards.tactician(this, s, b); String x = TwoBoards.seatOf(b); for (int i = 0; i < k; i++) drawTactician(s, x); log("log.gbTacDeal", s, Msg.k("seat." + x), k); }
          continue;
        }
        if (TwoBoards.small(this)) n = TwoBoards.tactician(this, s, -1);   // the Corps Commanders' total, halved, rounded up
        if (GrandBattle.on(this)) {   // Grand Battles: each Corps Commander's number from the Battle Notes
          for (Flank f : Flank.values()) { int k = GrandBattle.notes(this, s, f).getOrDefault("tactician", 0); for (int i = 0; i < k; i++) drawTactician(s, GrandBattle.seat(f)); log("log.gbTacDeal", s, Msg.k("seat." + GrandBattle.seat(f)), k); }
          continue;
        }
        if (privateTac()) {   // one each, the scenario's cards divided equally; the CIC hands out any left over
          List<String> st = tacSeats(); int each = 1 + n / st.size();
          for (String x : st) for (int i = 0; i < each; i++) drawTactician(s, x);
          for (int i = 0; i < n % st.size(); i++) extras.add("TAC:" + s);
          log("log.tacticianDealSeats", s, each);
          continue;
        }
        if (dealDeferred) continue;   // with the Command cards, once Mother Russia is done (MR_FIRST, DEAL_LAST)
        for (int i = 0; i < n; i++) drawTactician(s, "CIC", n - i);
        log("log.tacticianDeal", s, n);
      }
    }
    if (scenario.date.isEmpty()) log("log.scenarioName", Msg.k("@scen.name")); else log("log.scenario", Msg.k("@scen.name"), Msg.k("@scen.date"));
    if (option("GRAND_BATTERY")) log("log.optGrandBattery");
    if (option("GARRISON") && !gmtDeck()) log("log.optGarrison");
    if (option("SOLO")) log("log.optSolo");
    if (option("COMPETITIVE")) log("log.optCompetitive");
    if (option("TOUCH_MOVE")) log("log.optTouchMove");
    if (option(Epic.MARCH_SQUARE)) log("log.optMarchSquare");
    if (option(Breakthrough.AS_MARCH) && scenario.onTheMove) log("log.optOtmMarch");
    Inspired.setup(this);   // Inspired Tacticians: the Personality cards (and tucked cards)
    if (option(GrandBattle.GB1) && GrandBattle.on(this)) { log("log.optGB1"); if (option(GrandBattle.GB1_DICE)) log("log.optGB1Dice"); if (option(GrandBattle.GB1_TYPED)) log("log.optGB1Typed"); }
    else if (option(GrandBattle.GB1) && Epic.on(this)) log("log.optED1");
    if (option(GrandBattle.ED1_DICE)) log("log.optED1Dice");
    if (option(GrandBattle.ED1_TACTIC)) log("log.optED1Tactic");
    if (option(ICONIC)) for (Side s : Side.values()) { String ic = scenario.iconic.get(s); if (ic != null && !option(ICONIC_OFF + ic)) log("log.iconic." + ic, s); if (!"BLUCHER".equals(ic) && iconic(s, "BLUCHER")) log("log.iconic.BLUCHER", s); }
    for (int i = 0; i < scenario.specialRules.size(); i++) log("log.specialRule", Msg.k("@scen.rule." + (i + 1)));
    if (players() > 2) { log("log.teamGuide", tablePlayers()); if (option(HISTORICAL_COMMAND)) log("log.teamHistorical"); }
    active = scenario.first; turn = 1;
    if (TwoBoards.small(this) && !TwoBoards.four(this)) for (Side s : Side.values()) {   // two players on a Grand Battle board: the CIC holds the Corps Commanders' counters
      int iw = TwoBoards.share(this, s, "ironwill", -1); if (iw > 0) ironWill.put(s, iw);
    }
    if (privateNat()) for (Side s : Side.values()) {   // national counters: one each and the scenario's divided equally
      dealNational(s, "MR", scenario.motherRussia.containsKey(s) ? scenario.cards.get(s) : -1, Nation.RUSSIAN, 1);
      dealNational(s, "IW", scenario.ironWill.getOrDefault(s, 0) > 0 ? scenario.ironWill.get(s) : -1, Nation.PRUSSIAN, 1);
      dealNational(s, "GU", scenario.guerrilla.containsKey(s) ? scenario.guerrilla.get(s)[0] : -1, Nation.SPANISH, 4);
      int cic = scenario.motherRussia.containsKey(s) ? scenario.motherRussiaCic.getOrDefault(s, 0) : 0;   // MD09-MD11: the CIC's own dice, each to a commander he picks
      if (cic > 0 && !TacExtraProc.seatsFor(this, "MR:" + s).isEmpty()) for (int i = 0; i < cic; i++) extras.add("MR:" + s);
    }
    if (guSec()) for (Side s : Side.values()) {   // the CIC places his Guerrilla counters in sections with 4+ Spanish units
      int n = guerrilla(s); if (n <= 0) continue;
      if (sectionsWith(s, Nation.SPANISH, 4).isEmpty()) { guerrillaPool.merge(s, n, Integer::sum); guerrilla.put(s, 0); log("log.guNoSection", s, n); continue; }
      for (int i = 0; i < n; i++) extras.add("GS:" + s);
    }
    if (!extras.isEmpty()) { push(new TacExtraProc()); return; }
    preBattle();
  }
  /** The formats' own Command cards: McGilchrist's four hands, the Courier Rack, the Corps Commanders' hands. */
  void dealFormats() {
    if (TwoBoards.four(this)) for (Side s : Side.values()) { List<Card> h = GrandBattle.hand(this, s, "SUB"); for (int i = 0; i < scenario.cards.get(s); i++) h.add(drawCard()); }   // McGilchrist, four players: each his own hand
    if (Epic.on(this)) Epic.deal(this);
    if (GrandBattle.on(this)) GrandBattle.deal(this);
  }
  /** DEAL_LAST: the Command cards and the side's Tactician cards, after the counters and any Mother Russia roll. */
  void dealLate() {
    for (Side s : Side.values()) { int n = dealSize(s) + (TwoBoards.gg(this) ? 1 : 0); for (int i = 0; i < n; i++) hands.get(s).add(drawCard(s, n - i)); log("log.handsDealt", s, hands.get(s).size()); }
    SpecialRules.openingCard(this);
    dealFormats();
    squaresAtStart();
    if (gmtDeck()) for (Side s : Side.values()) {
      if (TwoBoards.four(this) || GrandBattle.on(this) || privateTac()) continue;   // divided among the seats at the start, with the counters
      int n = TwoBoards.small(this) ? TwoBoards.tactician(this, s, -1) : scenario.tactician.getOrDefault(s, 0);
      for (int i = 0; i < n; i++) drawTactician(s, "CIC", n - i);
      log("log.tacticianDeal", s, n);
    }
  }
  /** Units that start in square: a random card from the hand goes to the track. */
  void squaresAtStart() {
    for (int id : squareAtStart) {
      Piece p = piece(id); List<Card> hand = hands.get(p.side); int slot = freeSquareSlot(p.side);
      if (slot < 0 || (hand.isEmpty() && solo == null)) continue;
      if (solo == null) squareTrack.get(p.side)[slot] = hand.remove(randCard(hand));   // Power of Three: a square takes no card
      else if (Solo.cdg(this)) squareTrack.get(p.side)[slot] = solo.squareCard(this, p.side);   // CDG: a random card by the chart
      p.squareSlot = slot + 1;
      log("log.formsSquare", Msg.p(p), slot + 1);
    }
  }
  /** EPIC 6 and 8 players: items left over after dividing the scenario's equally, still to be handed out by the CIC
   *  ("TAC:side" a Tactician card, "MR:side" a Pre-Battle Russian Roll die, "IW:side" an Iron Will counter). */
  final List<String> extras = new ArrayList<>();
  /** EPIC 6 and 8 players: national counters per commander ("MR:side:seat" Russian roll dice, "IW:side:seat" Iron Will). */
  final Map<String, Integer> natSeat = new TreeMap<>();
  /** EPIC 6 and 8 players (new games): national counters are divided between the commanders. */
  /** EPIC with 2 or 4 players (and GG's three sections), new games: the CIC places each Guerrilla counter in a section with
   *  four or more Spanish units, and a counter only stops a card played in its section ("GS:side:FLANK" in natSeat). */
  static final String GUSEC = "GUSEC";
  /** Iconic Commanders (Grand Battles rule book 2025, section 6), from the scenario's iconic: lines: games from 0.1.74. */
  static final String ICONIC = "ICONIC";
  /** ICONIC_OFF:NAPOLEON, ICONIC_OFF:KUTUZOV: that Iconic Commander left out (a classic log whose Scenario Options leave
   *  him off: Epic v4's isNapoleon, isKutusov). */
  public static final String ICONIC_OFF = "ICONIC_OFF:";
  /** Side s's Commander in Chief is this Iconic Commander (NAPOLEON, WELLINGTON, BLUCHER, ARCHDUKE, KUTUZOV). */
  boolean iconic(Side s, String who) {
    if (s == null || !option(ICONIC) || option(ICONIC_OFF + who)) return false;
    if (who.equals(scenario.iconic.get(s))) return true;
    return who.equals("BLUCHER") && option(Community.BLUCHER_WL) && scenario.hasNation(s, "PRUSSIAN");   // GX02: Blücher beside Wellington (Community)
  }
  /** Cards dealt at the start: the scenario's deal=, else its hand (Napoleon, Iconic: one more, then one discarded). */
  int dealSize(Side s) { return scenario.deal.getOrDefault(s, scenario.cards.get(s) + (iconic(s, "NAPOLEON") ? 1 : 0)); }
  /** After a Scout the side keeps both cards drawn and discards one from its hand (GX01's scoutkeep:, or Napoleon, Iconic). */
  boolean scoutKeeps(Side s) { return (scenario.scoutKeep.contains(s) || iconic(s, "NAPOLEON")) && !Community.unwell(this, s); }   // Napoleon unwell (GX01 Community option)
  /** Dice added to each Mother Russia roll (GX01's motherrussiabonus:, or Kutuzov, Iconic: one). */
  int motherRussiaBonus(Side s) { return scenario.motherRussiaBonus.getOrDefault(s, iconic(s, "KUTUZOV") ? 1 : 0); }
  /** Hexes of pre-battle relocation (the scenario's redeploy:, or Wellington, Iconic: four). */
  int redeployHexes(Side s) { Integer n = scenario.redeploy.get(s); return n != null ? n : iconic(s, "WELLINGTON") ? 4 : 0; }
  /** Blücher (Iconic), "No Quarter": one Iron Will counter of side s spent (with divided counters, a commander's who has one). */
  void spendIronWillSide(Side s) {
    ironWill.put(s, ironWill(s) - 1);
    if (privateNat()) for (String x : tacSeats()) { int have = natCount("IW", s, x); if (have > 0) { natSeat.put("IW:" + s + ":" + x, have - 1); break; } }
  }
  boolean guSec() { return option(GUSEC) && board.isEpic() && !privateNat() && !TwoBoards.on(this) && players() <= 4; }
  /** Sections of side s (as s sees them) with at least min units of nation n. */
  List<String> sectionsWith(Side s, Nation n, int min) {
    List<String> l = new ArrayList<>();
    for (Flank f : Flank.values()) { int c = 0; for (Piece p : pieces) if (!p.gone && p.side == s && !p.isLeader() && p.nation == n && p.hex != null && board.flanks(p.hex, s).contains(f)) c++; if (c >= min) l.add(f.name()); }
    return l;
  }
  boolean privateNat() { return (players() >= 6 && option(Epic.MARCH)) || TwoBoards.four(this); }
  /** Seats of a side whose section holds units of a nation (at least min of them). */
  List<String> seatsWith(Side s, Nation n, int min) {
    List<String> l = new ArrayList<>();
    for (String x : tacSeats()) {
      Flank f = Epic.sectionOfSeat(this, x); if (f == null) continue;
      int c = 0; for (Piece p : pieces) if (!p.gone && p.side == s && !p.isLeader() && p.nation == n && p.hex != null && board.flanks(p.hex, s).contains(f)) c++;
      if (c >= min) l.add(x);
    }
    return l;
  }
  /** One for each commander and the listed number divided equally; a commander without that nation's units gets none. */
  void dealNational(Side s, String kind, int listed, Nation n, int min) {
    if (listed < 0) return;
    String key = kind.equals("MR") ? "russia" : kind.equals("IW") ? "ironwill" : "guerrilla";
    if (TwoBoards.four(this)) {   // McGilchrist, four players: each player his board's share of the Corps Commanders'
      int total = 0;
      for (int b = 0; b < 2; b++) {
        int k = TwoBoards.share(this, s, key, b);
        if (k <= 0 && kind.equals("GU")) k = (listed + 1 - b) / 2;   // no per-corps counters: the scenario's own, halved (the left board takes the odd one)
        final int bb = b;
        if (k <= 0 || (kind.equals("GU") && NationalRules.spanishIn(this, s, h -> TwoBoards.onBoard(board, h, s, bb)) < min)) continue;   // Guerrilla: a Spanish general with 4+ units
        String x = TwoBoards.seatOf(b); natSeat.put(kind + ":" + s + ":" + x, k); total += k; log("log.natDeal." + kind, s, Msg.k("seat." + x), k);
      }
      if (kind.equals("IW")) ironWill.put(s, total);
      if (kind.equals("GU")) guerrilla.put(s, total);
      return;
    }
    if (GrandBattle.on(this)) {   // Grand Battles: the Battle Notes give each Corps Commander his own
      int total = 0;
      for (Flank f : Flank.values()) {
        int k = GrandBattle.notes(this, s, f).getOrDefault(key, 0); if (k <= 0) continue;
        String x = GrandBattle.seat(f); natSeat.put(kind + ":" + s + ":" + x, k); total += k; log("log.natDeal." + kind, s, Msg.k("seat." + x), k);
      }
      if (kind.equals("IW")) ironWill.put(s, total);
      if (kind.equals("GU")) guerrilla.put(s, total);
      return;
    }
    // EPIC 6 and 8: Russian dice and Iron Will one each plus an equal share; Guerrilla counters an equal share only
    List<String> st = tacSeats(), ok = seatsWith(s, n, min); int each = (kind.equals("GU") ? 0 : 1) + listed / st.size();
    int total = 0;
    for (String x : ok) { natSeat.put(kind + ":" + s + ":" + x, each); total += each; log("log.natDeal." + kind, s, Msg.k("seat." + x), each); }
    if (!ok.isEmpty()) for (int i = 0; i < listed % st.size(); i++) extras.add(kind + ":" + s);
    if (kind.equals("IW")) ironWill.put(s, total);
    if (kind.equals("GU")) guerrilla.put(s, total);
  }
  /** The Guerrilla counters side s holds in section f (GUSEC: each placed in a section), 0 when they are not placed in sections. */
  public int guerrillaIn(Side s, Flank f) { return guSec() ? natCount("GS", s, f.name()) : 0; }
  int natCount(String kind, Side s, String seat) { return natSeat.getOrDefault(kind + ":" + s + ":" + seat, 0); }
  /** Iron Will counters usable for a unit: with divided counters, those of the commanders of its section. */
  int ironWillFor(Piece u) {
    if (u.nation != Nation.PRUSSIAN && ironWillPrussianOnly(u.side)) return 0;   // Prussian units only (IW_PRUSSIAN; M507)
    if (!privateNat()) return ironWill(u.side);
    int n = 0; for (String x : tacSeatsFor(u.side, u)) n += natCount("IW", u.side, x);
    return n;
  }
  void spendIronWill(Piece u, int used) {
    ironWill.put(u.side, ironWill(u.side) - used);
    if (privateNat()) for (String x : tacSeatsFor(u.side, u)) { int have = natCount("IW", u.side, x), take = Math.min(have, used); natSeat.put("IW:" + u.side + ":" + x, have - take); used -= take; }
  }
  /** The CIC of each side hands out the left-overs, one at a time (options "SEAT:x"). */
  /** Pre-battle hand trimmed (GX01 deal 7, discard 1) and Napoleon's Scout (keep both, discard one): a side discards n cards from its hand. */
  boolean dealDiscardDone;
  /** The first turn has begun (objectives held from the start are credited then). */
  boolean battleBegun;
  /** The battle has begun (the pre-battle set-up and rolls are over). */
  public boolean battleBegunPublic() { return battleBegun; }
  /** After a deal-time procedure: on to the battle (1), the next turn (2) or the battle's start (3). */
  void dealThen(int then) { if (then == 1) preBattle(); else if (then == 2) nextTurn(); else if (then == 3) beginBattle(); }
  static final class DiscardProc implements Proc {
    final Side side; int left; final String prompt; final boolean scout; int then;   // then: 1 = on to the battle, 2 = on to the next turn
    DiscardProc(Side side, int left, String prompt, boolean scout) { this.side = side; this.left = left; this.prompt = prompt; this.scout = scout; }
    @Override public Decision run(Game g) {
      if (left > 0 && !g.hands.get(side).isEmpty()) { Decision d = g.dec(Kind.CHOOSE_CARD, side, prompt, side, left); d.cards.addAll(g.hands.get(side)); return d; }
      if (then == 1) g.preBattle(); else if (then == 2) g.nextTurn(); else if (then == 3) g.beginBattle();   // 3: DEAL_LAST, the discards after the deal
      then = 0; return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (left <= 0 || a.type != Action.Type.CHOOSE_CARD) return false;
      Card c; try { c = Card.valueOf(a.arg(0)); } catch (RuntimeException e) { return false; }
      if (!g.hands.get(side).remove(c)) return false;
      g.discard.add(c); left--; g.log("log.discardsFromHand", side);
      return true;
    }
  }
  static final class TacExtraProc implements Proc {
    boolean done;
    static List<String> seatsFor(Game g, String e) {
      String[] f = e.split(":"); Side s = Side.valueOf(f[1]);
      if (f[0].equals("MR") && TwoBoards.four(g)) {   // McGilchrist, four players: a commander whose board holds Russian units
        List<String> l = new ArrayList<>();
        for (String x : g.tacSeats()) for (Piece p : g.pieces) if (!p.gone && p.side == s && !p.isLeader() && p.nation == Nation.RUSSIAN && p.hex != null && TwoBoards.onBoard(g.board, p.hex, s, TwoBoards.boardOf(x))) { l.add(x); break; }
        return l;
      }
      switch (f[0]) { case "MR": return g.seatsWith(s, Nation.RUSSIAN, 1); case "IW": return g.seatsWith(s, Nation.PRUSSIAN, 1); case "GU": return g.seatsWith(s, Nation.SPANISH, 4); case "GS": return g.sectionsWith(s, Nation.SPANISH, 4); default: return g.tacSeats(); }
    }
    @Override public Decision run(Game g) {
      if (done) return null;
      if (!g.extras.isEmpty()) {
        String e = g.extras.get(0); String[] f = e.split(":"); Side s = Side.valueOf(f[1]);
        int left = 0; for (String x : g.extras) if (x.equals(e)) left++;
        Decision d = g.dec(Kind.RESPOND, s, "prompt.extra." + f[0], s, left);
        for (String x : seatsFor(g, e)) d.options.add((f[0].equals("GS") ? "SEC:" : "SEAT:") + x);
        return d;
      }
      done = true; g.preBattle(); return null;
    }
    @Override public boolean accept(Game g, Action a) {
      Decision d = g.decision;
      if (done || g.extras.isEmpty() || a.type != Action.Type.RESPOND || d == null || !d.options.contains(a.arg(0))) return false;
      String seat = a.arg(0).substring(a.arg(0).indexOf(':') + 1), e = g.extras.remove(0); String[] f = e.split(":"); Side s = Side.valueOf(f[1]);
      if (f[0].equals("GS")) { g.natSeat.merge("GS:" + s + ":" + seat, 1, Integer::sum); g.log("log.extra.GS", s, Flank.valueOf(seat)); return true; }
      if (f[0].equals("TAC")) g.drawTactician(s, seat);
      else { g.natSeat.merge(f[0] + ":" + s + ":" + seat, 1, Integer::sum); if (f[0].equals("IW")) g.ironWill.put(s, g.ironWill(s) + 1); if (f[0].equals("GU")) g.guerrilla.put(s, g.guerrilla(s) + 1); }
      g.log("log.extra." + f[0], s, Msg.k("seat." + seat));
      return true;
    }
  }
  /** A Mother Russia roll of n dice, with the results the scenario rerolls (motherrussiareroll:, BH07's swords) rolled again once. */
  List<Face> motherRussiaDice(Side s, int n) {
    List<Face> f = rollDice(n); Set<String> again = scenario.motherRussiaReroll.get(s);
    if (again == null) return f;
    List<Integer> at = new ArrayList<>(); for (int i = 0; i < f.size(); i++) if (again.contains(f.get(i).name())) at.add(i);
    if (at.isEmpty()) return f;
    List<Face> first = new ArrayList<>(f), re = rollDice(at.size());
    for (int i = 0; i < at.size(); i++) f.set(at.get(i), re.get(i));
    log("log.motherRussiaReroll", s, Msg.dice(first), Msg.dice(re));
    return f;
  }
  /** After the deal: any pre-battle roll, then the first turn. */
  void preBattle() {
    if (!dealLast && dealChecks(1)) return;   // DEAL_LAST: after the deal, in beginBattle
    for (Side s : Side.values()) if (Community.paperOn(this, s)) { log("log.paper.start", s); push(new Community.PaperProc(s)); return; }   // GX01 Community option: no Mother Russia roll
    if (privateNat()) {   // each commander with Russian units rolls his own dice, for his own section
      List<NationalRules.MotherRussiaProc> l = new ArrayList<>();
      for (Side s : Side.values()) if (scenario.motherRussia.containsKey(s)) for (String x : tacSeats()) {
        int n = natCount("MR", s, x); if (n <= 0) continue;
        int bonus = motherRussiaBonus(s); if (bonus > 0) log("log.motherRussiaBonus", s, bonus);
        List<Face> f = motherRussiaDice(s, n + bonus);
        rolls.add(new Combat.Roll(s, Msg.of("roll.motherRussia"), f, -1));
        log("log.motherRussiaSeat", s, Msg.k("seat." + x), Msg.dice(f));
        l.add(new NationalRules.MotherRussiaProc(s, f, x));
      }
      if (!l.isEmpty()) {
        for (int i = l.size() - 1; i >= 0; i--) { l.get(i).last = i == l.size() - 1; push(l.get(i)); }
        return;
      }
      beginBattle(); return;
    }
    for (Side s : Side.values()) if (scenario.motherRussia.containsKey(s) && scenario.mrZone != null && SpecialRules.on7(this)) {   // GG04: a roll for each bank (SCEN_1123B)
      List<NationalRules.MotherRussiaProc> l = new ArrayList<>();
      for (boolean in : new boolean[] { true, false }) {
        int bonus = motherRussiaBonus(s); if (bonus > 0) log("log.motherRussiaBonus", s, bonus);
        List<Face> f = motherRussiaDice(s, scenario.cards.get(s) + bonus);
        rolls.add(new Combat.Roll(s, Msg.of("roll.motherRussia"), f, -1));
        log("log.motherRussiaZone", s, Msg.k(in ? "mr.zoneIn." + scenario.mrZone : "mr.zoneOut." + scenario.mrZone), Msg.dice(f));
        NationalRules.MotherRussiaProc p = new NationalRules.MotherRussiaProc(s, f); p.zone = in; l.add(p);
      }
      for (int i = l.size() - 1; i >= 0; i--) { l.get(i).last = i == l.size() - 1; push(l.get(i)); }
      return;
    }
    for (Side s : Side.values()) if (scenario.motherRussia.containsKey(s)) {
      int bonus = motherRussiaBonus(s); if (bonus > 0) log("log.motherRussiaBonus", s, bonus);
      int cic = scenario.motherRussiaCic.getOrDefault(s, 0); if (cic > 0) log("log.motherRussiaCic", s, cic);   // MD09-MD11: the CIC's own dice, in the side's one roll
      List<Face> f = motherRussiaDice(s, (TwoBoards.small(this) ? Math.max(1, TwoBoards.share(this, s, "russia", -1)) : scenario.cards.get(s)) + bonus + cic);   // a Grand Battle board for two: the Corps Commanders' dice
      Combat.Roll r = new Combat.Roll(s, Msg.of("roll.motherRussia"), f, -1); rolls.add(r);
      log("log.motherRussia", s, Msg.dice(f));
      push(new NationalRules.MotherRussiaProc(s, f));
      return;
    }
    beginBattle();
  }
  /** After the deal: a CIC dealt more than his hand discards down to it (GX01), a Corps Commander dealt over the limit
   *  too (GB1_CORPS_HAND); then (1) preBattle again or (3) beginBattle again. True when one waits. */
  boolean dealChecks(int then) {
    if (!dealDiscardDone) {   // GX01: a CIC dealt more than his hand discards down to it first
      dealDiscardDone = true; List<Proc> l = new ArrayList<>();
      for (Side s : Side.values()) { int over = hands.get(s).size() - scenario.cards.get(s) - (TwoBoards.gg(this) ? 1 : 0); if ((scenario.deal.containsKey(s) || iconic(s, "NAPOLEON")) && over > 0 && !Solo.cdg(this)) l.add(new DiscardProc(s, over, "prompt.dealDiscard", false)); }
      if (Solo.cdg(this) && option(Solo.CDG_EXTRA)) for (Side s : Side.values()) { int extra = dealSize(s) - scenario.cards.get(s); if ((scenario.deal.containsKey(s) || iconic(s, "NAPOLEON")) && extra > 0) l.add(new Solo.ExtraProc(s, extra)); }   // CDG: the extra card replaces the lowest order count (Mark, 29 Nov 2026)   // (CDG: the displays are dealt to the Max Hand Size; second cards are not a surplus)
      if (!l.isEmpty()) { Proc last = l.get(l.size() - 1); if (last instanceof DiscardProc) ((DiscardProc) last).then = then; else ((Solo.ExtraProc) last).then = then; for (int i = l.size() - 1; i >= 0; i--) push(l.get(i)); return true; }
    }
    if (GrandBattle.limitDue(this)) { Proc p = new GrandBattle.CorpsLimitProc(then); push(p); decision = p.run(this); return true; }   // GB1_CORPS_HAND: dealt over the limit, discard down (ANSWERS_1110B)
    return false;
  }
  /** DEAL_LAST: this game deals its cards in beginBattle. */
  boolean dealLast;
  /** After any pre-battle procedures: the first turn (after an Iconic Commander's relocation, where the scenario has one). */
  boolean redeployAsked, hungarianAsked;
  /** MR_FIRST: the hands are still to be dealt, after the Mother Russia roll. */
  boolean dealDeferred;
  void beginBattle() {
    if (dealDeferred) {
      dealDeferred = false;
      if (dealLast) dealLate();
      else {
        for (Side s : Side.values()) { int n = dealSize(s); for (int i = 0; i < n; i++) hands.get(s).add(drawCard(s, n - i)); log("log.handsDealt", s, hands.get(s).size()); }
        SpecialRules.openingCard(this);
        if (gmtDeck()) for (Side s : Side.values()) { int n = scenario.tactician.getOrDefault(s, 0); for (int i = 0; i < n; i++) drawTactician(s, "CIC", n - i); log("log.tacticianDeal", s, n); }
      }
    }
    if (dealLast && dealChecks(3)) return;   // DEAL_LAST: the discards after the deal
    if (!hungarianAsked) { hungarianAsked = true; if (SpecialRules.hungarian(this)) return; }
    if (!redeployAsked) { redeployAsked = true; if (SpecialRules.redeploy(this)) return; }
    if (!conscriptAsked) { conscriptAsked = true; if (SpecialRules.conscripts(this)) return; }   // BH04: the French Conscripts (option)
    if (!firstCardAsked) { firstCardAsked = true; if (SpecialRules.firstCard(this)) return; }
    if (SpecialRules.paperChoice(this)) return;   // BH02: the Allies' Paper Strength, chosen (SCEN_1116)
    if (SpecialRules.slowStart(this)) return;   // BH04: Blücher's slow start (SCEN_1116)
    if (SpecialRules.desert(this)) return;   // ML01: losses in the desert (option, SCEN_1117)
    SpecialRules.firstRoll(this);   // E606: who moves first (SCEN_1117)   // S116: the face-down first cards (SCEN_1113)
    battleBegun = true;
    for (Piece p : pieces) if (p.startBlocks < 0 && p.type != null) p.startBlocks = p.blocks;   // its starting blocks (ANSWERS_1110B)
    for (int i = 0; i < scenario.objectives.size(); i++) {
      Scenario.Objective o = scenario.objectives.get(i);
      if (o.startHolder == null || perHex(o) || (o.opt != null && !option(o.opt))) continue;
      String key = i + ":" + o.startHolder.name();
      objHeld.put(key, o.worth(o.startHolder)); objStart.add(key);
      log("log.holdsObjective", o.startHolder, o.hexes.get(0), banners(o.startHolder), bannersNeeded(o.startHolder));
    }
    if (scenario.objectivesAtStart) for (Side s : Side.values()) if (s != active) scoreObjectives(s);
    if (option(OBJ_HELD_START)) for (Side s : Side.values()) objectivesAlreadyHeld(s, true);
    turnStart();
  }

  /** Draw one Tactician card into a side's hand (the discards are reshuffled when the deck runs out). */
  void drawTactician(Side s) { drawTactician(s, "CIC"); }
  /** The Tactician discards go back into the deck (hidden hands: back to the service's deck first). */
  void reshuffleTac() { if (hh != null && hh.tac != null) hh.reshuffleTac(this); tacDeck.addAll(tacDiscard); tacDiscard.clear(); }
  void drawTactician(Side s, String seat) { drawTactician(s, seat, 1); }
  /** want: the draws this side makes together here (hidden hands: one deal for them all). */
  void drawTactician(Side s, String seat, int want) {
    if (tacDeck.isEmpty()) reshuffleTac();
    if (tacDeck.isEmpty()) return;
    if (hh != null && hh.tac != null) {   // hidden hands: the service picks the card (the deck here only counts)
      Tactician t = hh.drawTac(this, s, seat, Math.min(want, tacDeck.size()));
      tacDeck.remove(tacDeck.size() - 1); addTac(s, t, seat); return;
    }
    int ti = -1; if ((steerTac != null || steerTacFor != null) && !recordedLeft()) { Tactician w = steerTacFor != null ? steerTacFor.apply(s) : steerTac.get(); if (w != null) ti = tacDeck.indexOf(w); }
    addTac(s, tacDeck.remove(ti >= 0 ? steered(tacDeck.size(), ti) : rand(tacDeck.size())), seat);
  }

  /** Any Command card left to draw (the deck, or the discards to reshuffle)? Grand Battles' many hands can hold them all. */
  boolean cardsLeft() { return !deck.isEmpty() || !discard.isEmpty(); }
  /** Draw a card into a hand if any is left (logged when none). */
  void drawTo(List<Card> hand) { if (cardsLeft()) hand.add(drawCard(listSide(hand), listSeat(hand), 1)); else log("log.noCardsLeft"); }
  /** The seat whose hand a list is ("CIC", or a Corps Commander's). */
  private String listSeat(List<Card> l) {
    for (Side s : Side.values()) { EnumMap<Flank, List<Card>> m = corpsHands.get(s); if (m != null) for (Map.Entry<Flank, List<Card>> e : m.entrySet()) if (e.getValue() == l) return GrandBattle.seat(e.getKey()); }
    return "CIC";
  }
  /** The side whose hand (or Scout draw) a list is, or null. */
  private Side listSide(List<Card> l) {
    for (Side s : Side.values()) { if (hands.get(s) == l) return s; EnumMap<Flank, List<Card>> m = corpsHands.get(s); if (m != null) for (List<Card> x : m.values()) if (x == l) return s; }
    return l == scoutDraw ? active() : null;
  }
  /** A card drawn into side s's hand; want: how many this draw is the first of (hidden hands: one deal for them all). */
  Card drawCard(Side s, int want) { return drawCard(s, "CIC", want); }
  /** A card drawn into the hand of side s's seat (a Grand Battle Corps Commander's own: "L", "C", "R"). */
  Card drawCard(Side s, String seat, int want) {
    if (hh == null) return drawCard();
    if (deck.isEmpty()) reshuffleDiscards("log.deckExhausted");
    if (deck.isEmpty()) throw new IllegalStateException("No cards left");
    Card c = hh.draw(this, s, seat, Math.min(want, deck.size()));
    deck.remove(deck.size() - 1);   // (the service picks the card: the deck here only counts)
    return c;
  }
  Card drawCard(Side s) { return drawCard(s, 1); }
  /** The discards go back into the Command deck (hidden hands: back to the service's deck first). */
  void reshuffleDiscards(String logKey) { if (hh != null) hh.reshuffle(this); deck.addAll(discard); discard.clear(); log(logKey); }
  /** A card drawn face up (the Courier Rack): hidden hands deal it to the side drawing and show it in the same action. */
  Card drawPublic() { return hh == null ? drawCard() : drawCard(active != null ? active : Side.TOP, 1); }
  Card drawCard() {
    if (hh != null) throw new IllegalStateException("hidden hands: a draw without its seat");
    if (deck.isEmpty() && Solo.cdg(this) && solo.faceDownTotal() > 0 && option(Solo.CDG_RESHUFFLE)) { solo.reshuffleFaceDown(this); solo.reshuffled = true; }   // CDG (Mark, 29 Nov 2026): the displays' face-down cards are shuffled in too; their slots are refilled after
    if (deck.isEmpty()) { deck.addAll(discard); discard.clear(); log("log.deckExhausted"); }
    if (deck.isEmpty()) throw new IllegalStateException("No cards left");
    int ci = -1; if (steerCard != null && !recordedLeft()) { Card w = steerCard.get(); if (w != null) ci = deck.indexOf(w); }
    Card c = deck.remove(ci >= 0 ? steered(deck.size(), ci) : rand(deck.size()));
    if (SpecialRules.redrawn(this, c) && cardsLeft() && !(deck.isEmpty() && discard.stream().allMatch(scenario.redraw::contains))) { discard.add(c); return drawCard(); }   // BH10: La Grande Manoeuvre replaced (SCEN_1117)
    return c;
  }

  private void turnStart() { turnStart(false); }
  /** A converted position (Overrides CONVERT): this side's turn starts, the turn counter as given. */
  /** Rules back on (#282, PHASE TURN): this side's turn starts again, with the card it played this turn back in hand. */
  void resumeTurn(Side s) {
    if (played != null && active == s && !hands.get(s).contains(played)) { hands.get(s).add(played); discard.remove(played); }
    procs.clear(); active = s; turnStart(true);
  }
  void convertTurn(Side s, int t) { procs.clear(); active = s; turn = t; turnStart(true); log("log.turn", active, turnLabel()); }
  private void turnStart(boolean resumed) {
    turnRollStart = battleRollStart = rolls.size();
    for (Piece p : pieces) p.resetTurn();
    phase = Phase.CARD; played = effective = null; playedDiscarded = false; forceMarchFlank = null; shortSupplyPiece = null; tcLeader = null; tcAutoDetach = false; tacUsedOn.clear(); tacOn.clear(); tacBeforeDone = tacAfterDone = tacEndDone = false; endHeld = false; barricadeAsked = false; otmOn = otmDone = false; otmLeft = 0; pendingAfterWindow = 0; Inspired.turnStart(this);
    epicCards = null; epicSec = null; epicIdx = -1; epicStage = 0; epicSeat = null; seatIdx = 0; marchIdx = marchDoneFor = -1; marchLeft = 0; initDone = false; starsUnused.clear(); elanPre = null; epicOwn = null; epicCmd = null; epicHalf = null; epicBoard = null; guUsed = guAsked = scoutOne = subScoutDone = handGrowDone = turnEndDone = false; guAskedFor = -1; gbQueue.clear(); gbPlayed.clear(); gbSeat = null; epicRackFirst = null; epicHandSec = epicRackSec = null; epicRackWasFirst = false;
    // turn-start objectives
    turnStartRec = new StartRecord(this); overAtStart = false;
    if (option(LATE_ORDERS)) for (Piece p : pieces) if (p.isLeader() && !p.gone && p.hex != null) marks.put("LHEX:" + p.id, p.hex.c * 1000 + p.hex.r); else if (p.isLeader()) marks.remove("LHEX:" + p.id);   // LATE_ORDERS: where each Leader began the turn
    int bannersBefore = banners(active);
    scoreObjectives(active);
    if (phase != Phase.OVER && !scenario.elimWins.isEmpty()) elimWin(active, true);
    checkVictory();
    if (phase == Phase.OVER) { overAtStart = true; overStartGain = Math.max(0, banners(active) - bannersBefore); decision = dec(Kind.GAME_OVER, null, "prompt.wins", winner); return; }
    if (!resumed) log("log.turn", active, turnLabel());
    if (!resumed) { SpecialRules.escapeStep(this); if (phase == Phase.OVER) { decision = dec(Kind.GAME_OVER, null, "prompt.wins", winner); return; } }   // PF01: Joseph's escape (SCEN_1123B)
    flankOrdersDone = false;
    // GX02: the march roll before the cards. Run now: a turn may start from inside pump's last step (no unit can battle)
    boolean council = !resumed && Dispatches.aideDeCamp(this);   // Dispatches (Community option): the Aide-de-Camp phase; the Council may ask
    if ((!resumed && FlankMarch.turnStart(this)) || (!resumed && SpecialRules.reinforceStart(this)) || (!resumed && SpecialRules.timelineStart(this)) || council || (!resumed && SpecialRules.mergeStart(this))) { cardDecisionPending = true; pump(); return; }
    cardDecision();
  }
  /** The side on turn plays (or, with commanders, hands out) its Command card. */
  void cardDecision() {
    decision = dec(Kind.PLAY_CARD, active, "prompt.playCard", active);
    Card fc = firstCard.get(active);
    if (fc != null && hands.get(active).contains(fc)) { decision = dec(Kind.PLAY_CARD, active, "prompt.playFirstCard", active, fc); decision.cards.add(fc); }   // S116: the card chosen for the first turn
    else decision.cards.addAll(Epic.playableHand(this, hands.get(active)));   // EPIC (REVIEW_1118): a hand card with a legal rack partner
    if (solo != null) solo.cardDecision(this);   // Power of Three: First Strike and Short Supply first
  }
  public String turnLabel() { return String.valueOf((turn + 1) / 2); }

  private void playCard(Card c) {
    List<Card> hand = hands.get(active);
    need(hand.contains(c), "err.cardNotInHand");
    need(Solo.cdg(this) || Epic.proved(this, () -> epicRackFirst != null ? Epic.handPartners(this, epicRackFirst).contains(c) : Epic.playableHand(this, hand).contains(c)), Epic.typeRule(this, c) ? "err.typeSection" : "err.noRackPartner", c);   // (CDG: the decision's cards are already paired among those the Fate Die allows)   // EPIC (REVIEW_1118): the pair would go to one section when another play splits them
    Card fc = firstCard.get(active);
    if (fc != null) { need(c == fc || !hand.contains(fc), "err.firstCard", fc); firstCard.remove(active); }   // S116: the first turn's card
    routes.clear();   // a new turn: the last turn's moves are no one's route now (BoardCanvas.hexPath)
    command = solo != null ? solo.level(this, active) : hand.size();   // Power of Three: the Battle Notes' Command cards; CDG: the Max Hand Size
    if (Solo.cdg(this)) { need(decision != null && decision.cards.contains(c), "err.cdgNotAllowed"); solo.played(this, c); }   // CDG: a card the Fate Die allows, off its slot
    else hand.remove(c);
    played = c; effective = c; phase = Phase.ORDER; playedDiscarded = false;
    if (!Epic.onePass(this)) log("log.plays", active, c);   // EPIC_ONEPASS: one line for each card once its section is known (Epic.logPlays)
    if (SpecialRules.cardArrivals(this)) return;   // AS01: a corps arrives with the side's Nth Command card from hand (SCEN_1123B)
    afterPlay(c);
  }
  /** The rest of a Command card's play (after any reinforcements it brings: AS01). */
  void afterPlay(Card c) {
    if (Epic.on(this)) { Epic.afterHandCard(this, c); return; }
    if (c == Card.COUNTER_ATTACK) {
      Card opp = lastPlayed.get(active.other());
      if (opp == null || opp == Card.FIRST_STRIKE || opp == Card.COUNTER_ATTACK) {
        log("log.counterNoCopy"); noOrdersPossible(); return;
      }
      effective = opp.mirrored();
      log("log.counterBecomes", effective);
    }
    SpecialRules.flankForce(this, effective);   // R204: the Flanking Force moves on a Scout (or the Russian's Leadership)
    if (phase == Phase.OVER) return;
    if (SpecialRules.balloon(this, effective)) return;   // GG06: the French balloon sees the Allied hand
    if (SpecialRules.scoutSection(this, c)) return;   // BH03: a Scout for a banner, once per section (SCEN_1116)
    if (SpecialRules.scoutSupply(this, c)) return;   // FG01: the Spanish Scout's Short Supply (SCEN_1116)
    if (scenario.guerrilla.containsKey(active.other()) && NationalRules.guerrillaPossible(this, c)) { push(new NationalRules.GuerrillaProc()); return; }
    Orders.begin(this);
  }

  /** A Tactician window has closed: carry on where the turn was. */
  void afterWindow(int w) {
    if (w == 1) beginMovement();
    else if (w == 2) Orders.begin(this);
    else if (w == 3) endTurn();
    else if (w == 4) Orders.afterRollDone(this);   // after an Élan or Rally roll's Tactician window (ANSWERS_1110)
  }

  void noOrdersPossible() {
    if (epicIdx >= 0) { log("log.epicNoOrders", active, effective); beginMovement(); return; }
    log("log.noOrders", active);
    if (bonusOrdered()) { beginMovement(); return; }   // a Leader Bonus Order still acts (SHAKEDOWN_1110)
    if (SpecialRules.gunboats(this)) { phase = Phase.COMBAT; pump(); return; }   // PM01: the gunboats are ordered all the same (SCEN_1118)
    endTurn();
  }
  /** SHAKEDOWN_1110: a piece of the side on turn ordered besides its Command card (Leader Bonus Orders), so the turn goes
   *  on to movement and combat even when the card itself orders nothing. */
  boolean bonusOrdered() {
    if (!option(SHAKEDOWN_1110) || (option(SHAKEDOWN_1110C) && !gmtDeck())) return false;   // Leader Bonus Orders: GMT deck only
    for (Piece p : own(active)) if (p.ordered && p.extraOrder && p.orderCard == null && onField(p)) return true;
    return false;
  }

  void phaseDecision() {
    if (phase == Phase.CARD && cardDecisionPending) { cardDecisionPending = false; cardDecision(); return; }
    if (phase == Phase.MOVE) moveDecision();
    else if (phase == Phase.COMBAT) combatDecision();
  }
  /**
   * After an umpire override (RULES_1110B, #166): the movement or combat phase is held open even when nothing can move or
   * battle now, rather than going straight on to combat or ending the turn; the player ends the phase (Moves done /
   * Combat done), and the hold ends with it. A unit whose order is cancelled keeps the card that ordered it (EPIC:
   * orderCard), so ordered again it is under that card once more.
   */
  boolean overrideHold;

  void beginMovement() {
    if (Epic.ordersDone(this)) return;
    if (Breakthrough.offer(this)) return;   // the Breakthrough maps' "on the move" orders
    seatIdx = 0;
    if (FlankMarch.orderRoll(this)) return;   // GX02: the Prussians' own order roll, after the Command cards' orders
    if (it != null && !it.afterDone && Inspired.afterOrders(this)) { pendingAfterWindow = 1; pump(); return; }   // paid Inspired Actions take effect
    if (!tacAfterDone) { tacAfterDone = true; if (Tactics.open(this, Tactics.Window.AFTER_ORDERS, active)) { pendingAfterWindow = 1; return; } }
    SpecialRules.flankForceTurn(this);   // A317: the Baggage Train moves on (once a turn)
    if (phase == Phase.OVER) return;
    if (!barricadeAsked) { barricadeAsked = true; Proc b = SpecialRules.barricade(this); if (b != null) { push(b); pendingAfterWindow = 1; pump(); return; } }
    SpecialRules.formationOrders(this);   // A319: Macdonald's formation, all ordered when any is (SCEN_1116)
    phase = Phase.MOVE;
    if (epicCards != null) {
      boolean move = false;
      for (Piece p : own(active)) if (p.ordered && cardFor(p) != Card.FIRE_AND_HOLD && cardFor(p) != Card.GIVE_THEM_COLD_STEEL) move = true;
      if (!move && !squareToLeave()) { beginCombat(); return; }
    } else if ((effective == Card.FIRE_AND_HOLD || effective == Card.GIVE_THEM_COLD_STEEL) && !fallback(effective) && !bonusOrdered() && !squareToLeave()) { beginCombat(); return; }   // a Leader Bonus Order moves as normal (SHAKEDOWN_1110)
    moveDecision();
  }

  // Multiplayer (Mark, 4 Nov 2026): the seats move and battle at the same time, each with its own units; a seat reports when
  // it has finished (SETTING|side|READY|seat, logged) and the Commander in Chief ends the phase (MOVES_DONE / COMBAT_DONE).
  void moveDecision() {
    decision = dec(Kind.MOVE, active, "prompt.move", active);
    for (Piece p : pieces) if (!p.gone && p.side == active && canStillMove(p)) decision.pieces.add(p.id);
    if (option(SQ_1115)) for (Piece p : pieces) if (!p.gone && p.side == active && squareMayLeave(p) && !decision.pieces.contains(p.id)) decision.pieces.add(p.id);   // out of square first (SQ_1115)
    if (decision.pieces.isEmpty() && !overrideHold && !Tactics.iflHold(this) && lateOrderable().isEmpty()) { beginCombat(); return; }   // nothing can move: straight on to combat (LATE_ORDERS: unless a spare order could be given)
  }

  void beginCombat() {
    phase = Phase.COMBAT; overrideHold = false;
    arrivedMoved();
    if (SpecialRules.gunboats(this)) { pump(); return; }   // PM01: the gunboats fire (SCEN_1118)
    if (SpecialRules.offBattery(this)) { pump(); return; }   // YK02: the Lobau battery (SCEN_1123B)
    if (Community.offerVive(this)) { pump(); return; }   // The Grumblers: Vive l'Empereur! after Movement
    combatDecision();
  }

  /** ARR_MOVED: an ordered piece still on the marked hex it arrived on this turn has moved one hex. */
  void arrivedMoved() {
    if (!option(ARR_MOVED)) return;
    for (Piece p : pieces) if (!p.gone && !p.isLeader() && p.hex != null && p.ordered && p.moved == 0 && SpecialRules.arrivedOnMarked(this, p)) p.moved = 1;
  }

  void combatDecision() {
    decision = dec(Kind.COMBAT, active, "prompt.combat", active);
    for (Piece p : pieces) if (!p.gone && p.side == active && !p.isLeader() && !Combat.targets(this, p).isEmpty()) decision.pieces.add(p.id);
    if (decision.pieces.isEmpty() && procs.isEmpty() && !overrideHold && lateOrderable().isEmpty()) { endTurn(); }   // no unit can battle: the turn ends (no line of its own: the next turn's line follows; Mark, 2 Dec 2026) (LATE_ORDERS: unless a spare order could be given)
  }

  /** A game against a v4 player (the live bridge): the turn ends only when its player says so, as v4's End Turn
   *  button does, so the other player can still take back an answer (a retreat) before the card is drawn (Mark,
   *  21 Dec 2026: "we need to retain V4's pause"). */
  public static final String HOLD_END = "HOLD_END";
  /** Every game started from the module from 0.1.476 (Mark, 21 Dec 2026: "the step prior to end turn (card draws) should
   *  not automatically proceed to the card draw, but needs button confirmation ... so that undo is possible"): the turn's
   *  player ends it (RESPOND END_TURN) before anything is drawn, as HOLD_END does for v4 games. Not asked when the
   *  Tactician end-of-turn window ("Draw and end turn") has just asked, nor in a catch-up. Saved games replay as they were. */
  public static final String END_CONFIRM = "END_CONFIRM";
  /** HOLD_END / END_CONFIRM: this turn's player has ended it. */
  boolean endHeld;
  void endTurn() {
    overrideHold = false;
    if (option(HOLD_END) && !endHeld && phase != Phase.OVER) { Proc p = new HoldEndProc(); procs.clear(); push(p); decision = p.run(this); return; }
    if (!tacEndDone && phase != Phase.OVER) {
      tacEndDone = true; procs.clear(); phase = Phase.END;
      // REVIEW_1118 (Exp 5 pp. 8-9, Capable Tactician): after Élan the Tactician decks are reshuffled before the player
      // draws, so the end-of-turn cards (Capable Tactician) see empty discards; the Command decks reshuffle below as before
      if (option(REVIEW_1118) && played != null && endCard() == Card.ELAN && gmtDeck()) { reshuffleTac(); marks.put("ELANTAC:" + turn, 1); }
      if (Tactics.open(this, Tactics.Window.END_TURN, active)) { pendingAfterWindow = 3; endHeld = true; return; }   // (its "Draw and end turn" is the END_CONFIRM press)
    }
    if (option(END_CONFIRM) && !endHeld && !catchUp && phase != Phase.OVER) { Proc p = new HoldEndProc(); procs.clear(); push(p); decision = p.run(this); return; }
    phase = Phase.END; procs.clear();
    if (catchUp) { endCatchUp(); return; }
    // choices before anything is drawn: a Scout card's Guerrilla counter (EPIC), the sub-commander's Scout (two boards, four players)
    if (!guAsked) { SpecialRules.scoutVb(this); if (phase == Phase.OVER) { decision = dec(Kind.GAME_OVER, null, "prompt.wins", winner); return; } }   // A318, P407, P420 as written (SCEN_1214)
    if (!guAsked) { guAsked = true; int k = NationalRules.scoutGain(this); if (k >= 0) { Proc p = new NationalRules.EpicScoutGuerrillaProc(k); push(p); decision = p.run(this); return; }  k = SpecialRules.scoutBanner(this); if (k >= 0) { Proc p = new SpecialRules.ScoutBannerProc(k); push(p); decision = p.run(this); return; } }
    if (it != null && !it.endAsked && Inspired.endTurn(this)) { pendingAfterWindow = 3; pump(); return; }   // Inspired Tacticians: Recover instead of a draw
    if (!subScoutDone && TwoBoards.subScout(this)) { subScoutDone = true; Proc p = new TwoBoards.SubScoutProc(); push(p); decision = p.run(this); return; }
    if (SpecialRules.tacExchange(this)) { Proc p = procs.peek(); decision = p.run(this); return; }   // MB02: a Tactician card exchanged (SCEN_1117)
    if (SpecialRules.tacMove(this)) { Proc p = procs.peek(); decision = p.run(this); return; }   // MM11: a Tactician card for a move (option, SCEN_1117)
    if (solo != null && solo.needsKeep(this)) { solo.askKeep(this); return; }   // Power of Three: one card kept
    if (solo != null && solo.keepTurn != turn) solo.keepLast(this);
    lastTurn = new TurnRecord(this);
    if (played != null) {
      discard.add(played); playedDiscarded = true;
      lastPlayed.put(active, epicCards != null ? played : effective != null ? effective : played);
      if (epicCards != null) {   // where it was played (Epic Battles FAQ, 2016: a Counter-Attack plays in the same section)
        Flank sec = null;
        for (int i = 0; i < epicCards.length; i++) if (epicCards[i] == played) sec = Epic.sectionOf(played) != null ? Epic.sectionOf(played) : epicSec != null && i < epicSec.length ? epicSec[i] : null;
        if (sec != null) lastSection.put(active, sec); else lastSection.remove(active);
        Flank[] secs = new Flank[epicCards.length];
        for (int i = 0; i < epicCards.length; i++) secs[i] = Epic.sectionOf(epicCards[i]) != null ? Epic.sectionOf(epicCards[i]) : epicSec != null && i < epicSec.length ? epicSec[i] : null;
        lastEpicCards.put(active, epicCards.clone()); lastEpicSecs.put(active, secs);
      }
      if (epicCards != null) Epic.endTurnCards(this);
      if (endCard() == Card.ELAN) {   // (a Counter-attack copying Élan too: CA_COPY; a stopped Élan too: Mark, 18 Nov 2026)
        if (Solo.cdg(this)) solo.reshuffleFaceDown(this);   // CDG: the face-down cards on the displays go back too
        reshuffleDiscards("log.elanReshuffle");
        if (Solo.cdg(this)) solo.fillAfterReshuffle(this);
        if (gmtDeck() && !marks.containsKey("ELANTAC:" + turn)) reshuffleTac();   // (REVIEW_1118: done before the end-of-turn cards)
      }
      SpecialRules.tacExchangeDraw(this);   // MB02: after any reshuffle, before the draws
      if (gmtDeck()) { tacticianDraws(); Inspired.afterDraws(this); }
      if (GrandBattle.on(this)) GrandBattle.endTurnDraws(this);
      TwoBoards.endTurnDraws(this);
    }
    if (!Solo.cdg(this)) for (Side s : new ArrayList<>(firstStrikeDraws)) { hands.get(s).add(drawCard(s)); log("log.firstStrikeDraw", s); }   // (CDG: its slot is refilled with the turn's)
    firstStrikeDraws.clear();
    if (played != null && scenario.noDraw.getOrDefault(active, 0) == (turn + 1) / 2) { log("log.noDraw", active); nextTurn(); return; }   // AK01: Archduke John's irresolution
    if (Solo.po3(this)) { solo.draw(this, played != null && endCard().isScout()); nextTurn(); return; }   // Power of Three: two (or three) unseen cards
    if (played != null && !scoutOne && ((endCard().isScout() && !drawsLost(endCard())) || (!TwoBoards.four(this) && Epic.anyScout(this)))) {   // a stopped Scout: one card, drawn below   // four players on two boards: the sub-commander draws his own
      if (!Epic.on(this) && scenario.guerrilla.containsKey(active) && NationalRules.guerrillaSupply(this, active)) { Proc sg = new NationalRules.ScoutGuerrillaProc(); push(sg); decision = sg.run(this); return; }
      if (Solo.cdg(this)) { solo.refill(this, true); nextTurn(); return; }   // CDG: one card, face up
      if (scoutKeeps(active)) {   // GX01 Napoleon (and Napoleon, Iconic): draw two, keep both, then discard one from the hand
        drawTo(hands.get(active)); drawTo(hands.get(active)); log("log.scoutKeepBoth", active);
        DiscardProc dp = new DiscardProc(active, 1, "prompt.scoutDiscard", true); dp.then = 2; push(dp); decision = dp.run(this); return;
      }
      scoutChoice();
      return;
    }
    if (Solo.cdg(this)) solo.refill(this, false);   // CDG: the empty slots, face down
    else drawTo(hands.get(active));
    nextTurn();
  }

  // ------------------------------------------------------------------ catch-up

  /** A side's turn as it ended: its card(s) and every piece's per-turn state. */
  static final class TurnRecord {
    final Side side; final int turn; final Card played, effective; final int command; final Flank forceMarchFlank;
    final int elanInf, elanCav, elanArt, elanLdr; final int[] rallyLeft; final Integer shortSupplyPiece, tcLeader;
    final Set<Integer> tacUsedOn; final Map<Integer, List<Tactician>> tacOn = new TreeMap<>(); final Card[] epicCards; final Flank[] epicSec; final Map<Integer, Piece> flags = new TreeMap<>();
    final Inspired.State it; final boolean flankOrdersDone;
    TurnRecord(Game g) {
      flankOrdersDone = g.flankOrdersDone;
      it = g.it == null ? null : g.it.copy();
      side = g.active; turn = g.turn; played = g.played; effective = g.effective; command = g.command; forceMarchFlank = g.forceMarchFlank;
      elanInf = g.elanInf; elanCav = g.elanCav; elanArt = g.elanArt; elanLdr = g.elanLdr; rallyLeft = g.rallyLeft == null ? null : g.rallyLeft.clone();
      shortSupplyPiece = g.shortSupplyPiece; tcLeader = g.tcLeader; tacUsedOn = new TreeSet<>(g.tacUsedOn);
      for (Map.Entry<Integer, List<Tactician>> e : g.tacOn.entrySet()) tacOn.put(e.getKey(), new ArrayList<>(e.getValue()));
      epicCards = g.epicCards == null ? null : g.epicCards.clone(); epicSec = g.epicSec == null ? null : g.epicSec.clone();
      for (Piece p : g.pieces) flags.put(p.id, p.copy());
    }
  }
  /** The objective state before a turn's start-of-turn checks. */
  static final class StartRecord {
    final EnumMap<Side, Integer> banners; final EnumMap<Side, List<Msg>> bannerLog = new EnumMap<>(Side.class);
    final EnumMap<Side, List<BannerMark>> bannerTrack = new EnumMap<>(Side.class);
    final Map<String, Integer> objHeld; final Set<String> objTaken, objStart, objEver;
    StartRecord(Game g) {
      banners = new EnumMap<>(g.banners); for (Side s : Side.values()) { bannerLog.put(s, new ArrayList<>(g.bannerLog.get(s))); bannerTrack.put(s, new ArrayList<>(g.bannerTrack(s))); }
      objHeld = new TreeMap<>(g.objHeld); objTaken = new TreeSet<>(g.objTaken); objStart = new TreeSet<>(g.objStart); objEver = new TreeSet<>(g.objEver);
    }
    void restore(Game g) {
      g.banners.clear(); g.banners.putAll(banners); for (Side s : Side.values()) { g.bannerLog.put(s, new ArrayList<>(bannerLog.get(s))); g.bannerTrack.put(s, new ArrayList<>(bannerTrack.get(s))); }
      g.objHeld.clear(); g.objHeld.putAll(objHeld); g.objTaken.clear(); g.objTaken.addAll(objTaken); g.objStart.clear(); g.objStart.addAll(objStart); g.objEver.clear(); g.objEver.addAll(objEver);
    }
  }
  /**
   * Catch-up is possible from the end of a side's turn until the other side plays its Command card (also when the
   * other side's start-of-turn checks have just won it the game).
   */
  public boolean catchUpAvailable() {
    if (catchUp || lastTurn == null || turnStartRec == null || active == null || lastTurn.side != active.other() || lastTurn.turn != turn - 1 || !procs.isEmpty()) return false;
    if (phase == Phase.OVER) return overAtStart;
    return phase == Phase.CARD && decision != null && decision.kind == Kind.PLAY_CARD;
  }
  /** A catch-up is in progress (the side catching up is the active side). */
  public boolean catchingUp() { return catchUp; }
  /** The side that may catch up now, or null. */
  public Side catchUpSide() { return catchUpAvailable() ? lastTurn.side : null; }
  /** Cards whose orders are not a free choice of units (dice, automatic orders, special picks): no further orders in a catch-up. */
  static boolean freeOrders(Card c) {
    if (c == null) return false;
    switch (c) { case ELAN: case RALLY: case SHORT_SUPPLY: case GIVE_THEM_COLD_STEEL: case LEADERSHIP: case FORCE_MARCH: case FIRST_STRIKE: return false; default: return true; }
  }

  void startCatchUp() {
    TurnRecord r = lastTurn;
    turnStartRec.restore(this);   // the current turn's start-of-turn banners are undone (redone on Resume)
    winner = null;
    catchUp = true; procs.clear();
    active = r.side; turn = r.turn;
    played = r.played; effective = r.effective; command = r.command; forceMarchFlank = r.forceMarchFlank; playedDiscarded = true;   // (still in the discards)
    elanInf = r.elanInf; elanCav = r.elanCav; elanArt = r.elanArt; elanLdr = r.elanLdr; rallyLeft = r.rallyLeft == null ? null : r.rallyLeft.clone();
    shortSupplyPiece = r.shortSupplyPiece; tcLeader = r.tcLeader;
    tacOn.clear(); for (Map.Entry<Integer, List<Tactician>> e : r.tacOn.entrySet()) tacOn.put(e.getKey(), new ArrayList<>(e.getValue()));
    tacUsedOn.clear(); tacUsedOn.addAll(r.tacUsedOn);   // a piece that had a Tactician card played on it gets no other
    if (r.it != null) { it = r.it.copy(); it.endAsked = false; }
    flankOrdersDone = r.flankOrdersDone;   // GX02: the Prussians rolled their orders once   // Inspired Tacticians: the cards as the turn ended
    epicCards = r.epicCards == null ? null : r.epicCards.clone(); epicSec = r.epicSec == null ? null : r.epicSec.clone(); epicIdx = -1; epicStage = 0;
    catchUpLocked.clear();
    for (Piece p : pieces) {
      Piece q = r.flags.get(p.id);
      if (q != null) p.copyTurn(q); else p.resetTurn();
      if (p.moved > 0) p.moveDone = true;   // a piece that moved does not move again
      if (p.ordered) catchUpLocked.add(p.id);   // nor is an ordered piece ordered again (or un-ordered)
    }
    tacBeforeDone = tacAfterDone = true; tacEndDone = false; pendingAfterWindow = 0;   // Tactician cards: in its battles and at the end, if eligible
    log("log.catchUpStart", active, played);
    if (epicCards == null && freeOrders(effective) && Orders.remaining(this) > 0) { phase = Phase.ORDER; Orders.orderDecision(this, null); }
    else { phase = Phase.MOVE; if ((effective == Card.FIRE_AND_HOLD || effective == Card.GIVE_THEM_COLD_STEEL) && !fallback(effective) && !squareToLeave()) beginCombat(); else moveDecision(); }
  }

  /** Resume: the catch-up ends, the other side's start-of-turn checks are made again on the battlefield as it is now. */
  void endCatchUp() {
    catchUp = false; catchUpLocked.clear(); procs.clear(); pendingAfterWindow = 0; overrideHold = false;
    if (!Solo.cdg(this)) for (Side s : new ArrayList<>(firstStrikeDraws)) { hands.get(s).add(drawCard(s)); log("log.firstStrikeDraw", s); }   // (CDG: its slot is refilled with the turn's)
    firstStrikeDraws.clear();
    lastTurn = new TurnRecord(this);   // a further catch-up starts from here
    log("log.catchUpEnd", active);
    active = active.other(); turn++;
    turnStart(true);
  }

  /** A Counter-attack copies the card in full, its end of turn too: Scout's draw, Élan's reshuffle, the Tactician draw
   *  (Mark, 10 Nov 2026: "it exactly copies the card, except the flank section cards are mirrored"). New games and
   *  upgradable; before, the end of turn went by the Counter-attack card itself. */
  static final String CA_COPY = "CA_COPY";
  /**
   * The rules batch of 10 Nov 2026 (new games, upgradable):
   * <ul>
   * <li>#166: an umpire override never moves the game on by itself. Cancelling the order of the last unit that could still
   *     move or battle leaves the phase open (the player ends it), so the unit can be ordered again under the card in
   *     effect; before, the phase (and even the turn) ended at once and the card was lost.</li>
   * <li>#171: a lone Leader retreats through enemy units (Leader Escape) only when every retreat is blocked by them; a lone
   *     enemy Leader no longer blocks his path (no dice are rolled for him: the Leader FAQ).</li>
   * </ul>
   */
  static final String RULES_1110B = "RULES_1110B";
  /**
   * The open defects of the shakedown of 10 Nov 2026 (#181), new games and upgradable:
   * <ul>
   * <li>Battlefield Smoke may be played against ranged fire too (the defender is asked before the dice, as in melee).</li>
   * <li>La Grande Manoeuvre's "-Or- Issue an order to 1 unit of your choice": a unit ordered alone (an infantry unit in
   *     square included) may move and battle as normal, or make the card's strategic move and not battle.</li>
   * <li>Leadership and Take Command: a unit ordered through its Leader is no longer ordered when he moves off before it
   *     has moved ("as long as the Leader remains with the unit").</li>
   * <li>Leader Bonus Orders: the unit or Leader moves under Fire and Hold or Give Them the Cold Steel, and acts when the
   *     Command card orders nothing.</li>
   * <li>Force March: "with an attached Leader" is judged where the unit starts its move, not where it ends.</li>
   * <li>Sappers: all terrain combat reductions in melee, battling out of a marsh or stream included.</li>
   * </ul>
   */
  static final String SHAKEDOWN_1110 = "SHAKEDOWN_1110";
  /**
   * Mark's answers on the shakedown fixes (10 Nov 2026, #181), new games and upgradable:
   * <ul>
   * <li>Battlefield Smoke may also be played when a lone Leader is the target, in melee and ranged combat.</li>
   * <li>La Grande Manoeuvre's "1 unit of your choice" may be a lone Leader (the card's bicorne: Leaders may be
   *     ordered).</li>
   * <li>Leader Bonus Orders is a GMT-deck card: with the base deck nothing ordered besides the Command card keeps the
   *     turn going.</li>
   * <li>Force March: "with an attached Leader" needs the Leader to go with the unit. A Leader ordered on his own
   *     (Leader Bonus Orders on him alone, or a Take Command from the adjacent section in EPIC and Grand Battles while
   *     another card orders his unit) is ordered to detach, as a section card's order to an attached Leader: he need
   *     not go with it, and the unit then moves without him.</li>
   * <li>Leadership and Take Command do not take over a unit another card has already ordered (it keeps its own order
   *     when the Leader leaves).</li>
   * <li>Sappers: field works on a clear target hex count as non-clear terrain when the attack crosses their hexside.</li>
   * </ul>
   */
  static final String SHAKEDOWN_1110C = "SHAKEDOWN_1110C";
  /**
   * Take Command, Mark's answers of 10 Nov 2026 (#181), new games and upgradable:
   * <ul>
   * <li>A Leader of Honor ("portrait of leader on block": a scenario's honor line, with or without Inspired Tacticians)
   *     has a command of up to 4 hexes (GMT's printed card); other Leaders 3.</li>
   * <li>Ordering a Leader to detach costs one order, whether he then moves away or stays in place: under Take Command a
   *     Leader ordered in a hex whose unit is also ordered counts as one more of the card's orders (2 if the unit is to
   *     move away), and he is ordered to detach, as under a section card.</li>
   * <li>A lone Leader may be one of the linked hexes (the card's bicorne), as before.</li>
   * </ul>
   */
  static final String TC_1110 = "TC_1110";
  /** Take Command (Mark, 15 Nov 2026): an order taken back from a unit of the command goes to the Leader, ordered then to
   *  detach (his unit keeps an order of its own), when he is with a unit he commands. Games from 0.1.153. */
  public static final String TC_1115 = "TC_1115";
  /** Leaving square is a move (Mark, 15 Nov 2026): an ordered unit in square that may leave it is offered in the movement
   *  phase (a click takes it out, MOVE|id|unsquare), so that phase is not skipped for it. Games from 0.1.153. */
  public static final String SQ_1115 = "SQ_1115";
  /** An ordered unit in square may leave it under Fire and Hold too (squareToLeave). */
  public static final String SQ_FH = "SQ_FH";
  /** Hasty Square on a spare square marker (Mark, 19 Dec 2026, Richard Borg's ruling): a Hasty Square never takes a place
   *  on the Square Track and is never limited by it; any marker that can show a unit in square will do (shown with a
   *  numbered marker the track does not use, else a blank one). Medellín (squaremax + handloss): the Spanish track has as many places as the cap, one fewer than
   *  the hand, so it shrinks with the hand towards 2. Games from 0.1.430. */
  public static final String SQ_SPARE = "SQ_SPARE";
  /** A unit in square no longer stops the module ordering units for the player when they all fit the card (#157, Marc,
   *  Roliça [t9.1.156]): ordering a square asks nothing, and it leaves its square in the movement phase. The orders stay
   *  open when its Leader could then detach with a spare order. Games from 0.1.491. */
  public static final String SQ_AUTO = "SQ_AUTO";
  /** squareSlot of a unit in square under a spare marker for a Hasty Square: HASTY_MARKER + the marker's number. */
  public static final int HASTY_MARKER = 250;
  public static boolean hastyMarker(Piece p) { return p.squareSlot >= HASTY_MARKER && p.squareSlot < FlankMarch.DIE_SQUARE; }
  /** Take Command (Mark, 17 Nov 2026, Rolica [t2.2.55]): an order the module moved to the Leader (TC_1115) goes back to a
   *  unit when the player orders another unit of the command. */
  public static final String TC_REVERT = "TC_REVERT";
  /** A unit that could battle only with a combat card its side holds is offered to battle, the card in its window
   *  (Combat.cardDice). */
  public static final String TAC_ENABLES = "TAC_ENABLES";
  /** Mother Russia (Mark, 17 Nov 2026, Czarnowo [t1.1.4]: "All available choices should continue to be available until
   *  the last usable die has been used"): the player takes the dice in any order (NationalRules.MotherRussiaProc). */
  public static final String MR_ANY_ORDER = "MR_ANY_ORDER";
  /** Rules OFF tools (Mark, 17 Nov 2026): an Austrian Line Infantry unit of a Battalion Mass side squares with a counter,
   *  as the rules do, not with a Command card, when put in square by hand (Overrides SQUARE). */
  public static final String MANUAL_TOOLS = "MANUAL_TOOLS";
  /** The hands are dealt after the Mother Russia roll (new games only: the deal comes at the start). */
  public static final String MR_FIRST = "MR_FIRST";
  /** Every format (but Power of Three) deals its cards after the counters are handed out and any Mother Russia roll is done
   *  (Mark, 19 Nov 2026; new games only). */
  public static final String DEAL_LAST = "DEAL_LAST";
  /** A Majority objective goes to the side holding more of its hexes than the other side (Mark, 17 Nov 2026). */
  public static final String MAJ_MORE = "MAJ_MORE";
  /** Rules review of 18 Nov 2026 (Mark's rulings): Lancer re-roll on First Strike and against a lone Leader, Rocket
   *  Battery (no battle if moved; melee stays 2 dice, Exp 5 and the ARC table), Artillery Reposition, artillery cards on
   *  Combined Arms / Grand Battery batteries, Highland Force March, downhill cumulative, Guerrilla counters, EPIC Courier
   *  Rack pairs, and Mark's answers to the review page. */
  public static final String REVIEW_1118 = "REVIEW_1118";
  /** Cavalry battling out across a Field Works hexside, as the 2026 Terrain Tile Effects Chart has it (Mark, 18 Nov 2026):
   *  -2 in place of their own hex's reductions; on a Town or Forest with Field Works the terrain's own (Combat.terrainReduction). */
  public static final String FW_OUT = "FW_OUT";
  /** In front of Field Works = the area of the Field Works Facing diagrams (2026 Terrain chart; Mark, 18 Nov 2026):
   *  Board.fieldWorksFront, in place of the hexside on the target's nearest neighbour. */
  public static final String FW_FRONT = "FW_FRONT";
  /**
   * Spare orders (Mark, 18 Nov 2026; docs/spare-orders.md). New games; not with Touch move, nor the EPIC, Grand Battle and
   * multiplayer formats yet:
   * <ul><li>an order the card left unused may be given in the movement phase, and in the combat phase until the side's
   * first combat (the unit ordered may then still move: movement opens again);</li>
   * <li>an order may be taken back in those phases when nothing in its chain has moved (the unit, a Leader with it at the
   * start of the turn; under Take Command, any piece of the command);</li>
   * <li>Leader Bonus Orders, Short Supply and Leader Unit Reform stay playable while their pieces have not moved; Leader
   * Unit Reform needs a Leader who was with the unit or next to it at the start of the turn; the cards played after the
   * orders may be played on a unit ordered late, before it moves.</li></ul>
   * The phases do not end by themselves while a spare order could still be given.
   */
  public static final String LATE_ORDERS = "LATE_ORDERS";
  /** A square may spend Iron Will counters to ignore flags (Mark, 19 Nov 2026), never against a bounce flag. */
  public static final String IW_SQUARE = "IW_SQUARE";
  /** A unit in square loses a block for each hex it would have retreated, not for each flag: a unit that retreats 2 hexes
   *  a flag (Prussian Reserve Infantry, the Hanoverian Line in MD15, Conscripts) loses 2 (Mark, 3 Dec 2026, MD15 v Riclev
   *  d9c25e [t20.4.509]: "Reserve inf in square - only 1 hit from a flag!!!!! should have been 2"). New games. */
  public static final String SQ_HEXES = "SQ_HEXES";
  /** The Prussian Line Infantry's +1 melee die is for its own attack only: none when it battles first on a First Strike
   *  or an Infantry Fight First card (Mark, 5 Dec 2026, P406 v toganalper 1741a5 [t4.4.153]: "the Prussian Line Inf DO
   *  NOT get +1 dice when battling using a First Strike / Infantry Fight First card"). New games; a game in progress may
   *  take it up (changeableOptions). */
  public static final String FS_NO_STAND = "FS_NO_STAND";
  /** Rally and Elan roll first (Mark, 23 Nov 2026, Wertingen [t4.1.104]: "The roll determines available orders. Allocating
   *  them is a separate step", "And elan"): Leader Unit Reform is played after the roll, before the orders are given. */
  public static final String ROLL_FIRST = "ROLL_FIRST";
  /** A Garrison may not ignore a flag, by any means: each flag counts as a hit, and its 1 block is lost (Mark, 23 Nov 2026,
   *  Hougoumont [t10.4.365]: "Garrisons cannot ignore flags. It counts as a hit."). No Victory Banner, as before. */
  public static final String GAR_FLAGS = "GAR_FLAGS";
  /** A retreating unit may retreat into or through a hex held by a Garrison of its own side (Mark, 23 Nov 2026, Hougoumont
   *  [t9.4.320]: "Can retreat into Garrison (rules update; exp 7)"; then "No, eliminate the garrison and carry on the
   *  retreat"): the Garrison is eliminated (no Victory Banner) and the retreat goes on its full length. */
  public static final String GAR_RETREAT = "GAR_RETREAT";
  /** Optional, chosen at set-up (off by default): the original Garrison rule, in which a Garrison blocks friendly retreats
   *  as well as enemy ones, so GAR_RETREAT does not apply (Mark, 23 Nov 2026: "a set up option to use the original
   *  garrison rule ... but default to current rule"). */
  public static final String GAR_ORIGINAL = "GAR_ORIGINAL";
  /** Leader Bonus Orders may be played on a unit (or Leader) that already has an order from the Command card, while
   *  ordering or before anything has moved: the card's order goes back to the card, to be given to another unit (Mark,
   *  23 Nov 2026, Hougoumont [t6.2.132]: "should still be able to do it whilst order phase is in progress, and even into
   *  movement phase as long as no units have yet moved"). */
  public static final String LBO_CONVERT = "LBO_CONVERT";
  /** The attacker is not stopped to see a battle back (or first strike) coming when nothing could change it: no dice to
   *  roll, or a Battle Back Bonus battle back that Battlefield Smoke could not reduce (Mark, 23 Nov 2026, Hougoumont
   *  [t8.4.249] "Battle Back Bonus should exec the action", [t15.4.597] "When battleback of zero is confirmed, don't ask
   *  for confirmation... just continue and report it"). */
  public static final String BB_NOCONFIRM = "BB_NOCONFIRM";
  /** The spare-orders handling is on in this game, for the side on turn now. */
  public boolean lateFlex() {
    return option(LATE_ORDERS) && !option("TOUCH_MOVE") && players() <= 2 && epicCards == null && !GrandBattle.on(this) && !Epic.on(this) && !catchUp;
  }
  /** The turn's orders were given in the ordinary way (Orders.orderDecision), so a spare order may follow. */
  boolean lateOrdersTurn() { return lateFlex() && effective != null && marks.containsKey("ORDDEC:" + turn + ":" + active); }
  /** Has the side on turn begun its combats (a combat confirmed; PM01 gunboats fired; Vive l'Empereur! offered)? */
  public boolean combatBegun() {
    for (Piece p : own(active)) if (p.battled) return true;
    if (scenario.gunboats != null && scenario.gunboats.side == active && marks.containsKey("GB:" + turn)) return true;
    return marks.getOrDefault("VIVEASK:" + active, -1) == turn;
  }
  /** May a spare order be given, or an order taken back, now? */
  public boolean lateOrderWindow() {
    if (!lateOrdersTurn() || !procs.isEmpty() || decision == null || decision.side != active) return false;
    if (decision.kind == Kind.MOVE && phase == Phase.MOVE) return !combatBegun();
    if (decision.kind == Kind.COMBAT && phase == Phase.COMBAT) return !combatBegun();
    return false;
  }
  /** The pieces a spare order could go to now (empty outside the window). */
  public List<Integer> lateOrderable() { return lateOrderWindow() ? Orders.lateOrderable(this) : Collections.emptyList(); }
  /** The ordered pieces whose order could be taken back now. */
  public List<Integer> lateUnorderable() {
    List<Integer> l = new ArrayList<>();
    if (!lateOrderWindow()) return l;
    for (Piece p : own(active)) if (Orders.lateUnorderOk(this, p)) l.add(p.id);
    return l;
  }
  /** Leader Unit Reform's Leader for unit p (one with it, or next to it, at the start of the turn under LATE_ORDERS). */
  /** May p, ordered and not yet moved, move now in the combat phase (movement opening again; LATE_ORDERS)? */
  public boolean lateMovable(Piece p) { return lateOrderWindow() && canStillMove(p); }
  public Piece reformLeaderFor(Piece p) { return Tactics.reformLeader(this, p); }
  /** LATE_ORDERS: the piece the last step moved, when a click on it may take that move back (the movement phase, the
   *  step revealed nothing and was a plain move, not a Garrison choice or a step out of square); else -1. */
  public int reopenable() {
    if (!lateFlex() || phase != Phase.MOVE || decision == null || decision.kind != Kind.MOVE || !procs.isEmpty() || history.isEmpty() || lastStepRevealed()) return -1;
    Action a = history.get(history.size() - 1);
    if (a.type != Action.Type.MOVE || a.args.size() < 2 || "unsquare".equals(a.arg(1)) || "reopen".equals(a.arg(1))) return -1;
    try { return a.intArg(0); } catch (RuntimeException e) { return -1; }
  }
  /** A Leader's hex at the start of the turn (LATE_ORDERS records it; otherwise where he stands). */
  public Hex startHex(Piece l) {
    Integer v = marks.get("LHEX:" + l.id);
    if (v == null || !option(LATE_ORDERS)) return l.hex;
    return Board.hex(v / 1000, v % 1000);
  }
  /** Call Forward Reserves never separates a unit from its attached Leader, so a unit with a Leader cannot come forward
   *  onto a hex where another friendly Leader stands (Mark, 18 Nov 2026, after the function tests found two Leaders in a
   *  hex in EPIC17 and EPIC20). New games, and offered as an upgrade. */
  public static final String CFR_ONE_LEADER = "CFR_ONE_LEADER";
  /** Take Command: an order taken back from the command goes to its Leader (TC_1115) only when no other unit could take
   *  it; otherwise the player decides (Mark, 18 Nov 2026). New games, and offered as an upgrade. */
  public static final String TC_CHOICE = "TC_CHOICE";
  /** A unit's own strength (a scenario's blocks=, Hungarian) is its limit in Manual: the return-to-rules check, the BLOCKS
   *  correction and placing or returning a unit (function tests, 18 Nov 2026: Göhrde, SS01). New games, and offered as
   *  an upgrade. */
  public static final String OWN_STRENGTH = "OWN_STRENGTH";
  /**
   * Mark's answers to the rules questions of 10 Nov 2026 (#164 #171 #181 #166 #167), new games and upgradable:
   * <ul>
   * <li>#164 Light Infantry Skirmish: after its ranged combat the unit goes back to its starting hex, if it may legally
   *     go there, or stays where it fired from: both hexes are offered (the current one is "stay"); with no legal way back
   *     there is no choice and the game moves on.</li>
   * <li>#171 a lone Leader's retreat: the player designates the path. Paths through enemy units (each with its Leader
   *     Escape roll) are offered alongside the clear ones, not only when every retreat is blocked; a lone enemy Leader
   *     still does not block (RULES_1110B).</li>
   * <li>Leader Bonus Orders (GMT deck) may also be played after an Élan or Rally roll, before the units are chosen.</li>
   * <li>Artillery Reposition: an artillery unit that moved and battled may still take the card's 2 hexes after battling
   *     (a Horse Artillery unit that moved 1 hex and fired).</li>
   * <li>Leader Orders a Fall Back: the attack's dice are worked out against the hex originally attacked (its terrain, the
   *     range of 1), not the hex the unit fell back to; for every unit in the attack (Mark, Q38: a town's or church's
   *     restrictions apply to all of them): the Combined Arms artillery's dice and Cavalry Charge's town and church
   *     check too.</li>
   * <li>#167 hand corrections: every hand (Corps Commanders' Command hands, the sub-commander's, each seat's Tactician
   *     cards), never a Tactician card for a Grand Battle Commander in Chief; in a competitive game by agreement (the
   *     module asks the opponent, as for a catch-up).</li>
   * <li>#166 a unit ordered by override after the orders, in EPIC and Grand Battles with more than one card in play: the
   *     player chooses the card it is under (before: the turn's last card, as still in a standard game).</li>
   * </ul>
   */
  static final String ANSWERS_1110 = "ANSWERS_1110";
  /**
   * Mark's further rules answers of 10 Nov 2026 (games from 0.1.134; earlier games replay as they were):
   * <ul>
   * <li>Q23 Rally restores a unit to its starting blocks at most, as Leader Unit Reform does (a Russian paper-strength
   *     unit deployed one block short is not rallied to four).</li>
   * <li>Q34 Light Infantry Skirmish going back after firing: only its starting hex must be legal to enter (no unit there;
   *     a friendly lone Leader joins it unless it has one; an enemy Leader bars it); no route within 3 hexes is traced.</li>
   * <li>Q22 Austrian Line and Militia Infantry move at most 1 hex under Bayonet Charge and Force March.</li>
   * <li>Q41 Community rule GB1_CORPS_HAND: a Corps Commander over the limit draws, then discards cards of his choice down
   *     to it (the deal, his draws, the Scout card, initiative rolls); his cards on the Square Track count towards it.</li>
   * </ul>
   */
  static final String ANSWERS_1110B = "ANSWERS_1110B";
  /**
   * Scenario rules from the battle notes (Mark's answers to #188, 10 Nov 2026: "Setups are sometimes inaccurate - always
   * check the battle notes and go off that"). New games; upgradable for the rules played during the battle, while the
   * set-up corrections (a scenario's "old:" lines: banners, first player, Tactician cards, Iron Will counters, terrain)
   * stay as the game began:
   * <ul>
   * <li>CK01 Sahagun: the French draw two cards a turn until they hold three (handgrow:).</li>
   * <li>M507 Liebertwolkwitz (Morning): Sudden Death Victory for 7 enemy Cavalry and Artillery units eliminated, Russian
   *     Cossacks not counted for the French (elimwin over several arms); the 2 Iron Will counters for Prussian units only.</li>
   * <li>M509 Lindenau: the French reinforcement roll onto the bridge (reinforce:).</li>
   * <li>A temporary "clear" objective held from the start (M516 St. Boes and others) is lost as soon as the enemy is on
   *     it, as any temporary banner is; before, it was kept until the holder's next turn start found the enemy gone.</li>
   * </ul>
   */
  static final String SCEN_1110 = "SCEN_1110";
  /**
   * Conscripts from the battle notes (Mark, 11 Nov 2026: "The conscript units should be shown and that is how the
   * scenario should set up"). New games only (a set-up change): games begun before it keep the flags their units had,
   * from the scenario's "old SCEN_1111: unit:" lines.
   * <ul>
   * <li>KB02 Évora, SS01 Raszyn, YK01 Wörgl, MM05 Assaye: the notes take only the extra melee die against infantry from
   *     these Line Infantry units (Hanoverians, Poles, Bavarians, Maratha), not the Conscripts' 2-hex retreat: flag
   *     nomeleebonus in place of conscript (KB02's Hanoverians keep the Conscript counter as their marker, as its notes
   *     say).</li>
   * </ul>
   */
  static final String SCEN_1111 = "SCEN_1111";
  /** Scenario special rules of 11 Nov 2026 (docs/scenario-rules-status.md): R216 Davout's Line units (tag:, exit tag=,
   *  exitcard:, tagbanners:), S116 the face-down first card (firstcard:), R204 the Flanking Force (flankforce:), P412 the
   *  Prussian banner until a French unit exits (objective noexit), and objectives with opt=SCEN_1113. Games begun before
   *  it replay as they were. */
  static final String SCEN_1113 = "SCEN_1113";
  /** Battle-notes corrections of 12 Nov 2026 (Mark, 10 Nov 2026: "always check the battle notes ... and go off that"):
   *  the scenarios' since/until SCEN_1114 lines (docs/scenario-rules-status.md). Games begun before it keep the set-up and
   *  rules they had. */
  static final String SCEN_1114 = "SCEN_1114";
  /** Scenario rules of 12 Nov 2026, third pass (docs/scenario-rules-status.md): MD07's battle-notes set-up and the
   *  scenarios' since/until SCEN_1115 lines. Games begun before it keep what they had. */
  static final String SCEN_1115 = "SCEN_1115";
  /** Scenario rules, fourth pass (docs/scenario-rules-status.md): A319 Macdonald's formation, BH09, MD08, KB01, EA02,
   *  BH01, BH03, BH04, BH02, FG01 and the scenarios' since/until SCEN_1116 lines. Games begun before it keep what they had. */
  static final String SCEN_1116 = "SCEN_1116";
  /** Games from 0.1.137 (Mark's playtest of 11 Nov 2026): an EPIC Counter-attack copies the opponent's card played in the
   *  facing section (so it can copy a Courier Rack card such as Élan); Battlefield Smoke before a battle back; Grand Battery
   *  partners adjacent to the battery; Austrian Battalion Mass counters. Games begun before it keep what they had. */
  public static final String FIX_1111 = "FIX_1111";
  /** Games from 0.1.138 (Mark's answers of 11 Nov 2026 to the FIX_1111 questions): Battlefield Smoke before a First
   *  Strike too; Infantry Forward Leader only on a unit that has not yet moved (the one picked up to move), not in the
   *  combat phase; Loop-Hole Buildings in the combat phase on a unit that moved onto a building; Napoleon and Kutuzov
   *  Iconic at Austerlitz (EPIC01, GB01). Games begun before it keep what they had. */
  public static final String FIX_1111B = "FIX_1111B";
  /** Scenario rules, fifth pass (docs/scenario-rules-status.md): PS04's thin ice, the small Community items, E606, MM11,
   *  BH05, BH10, MM16, EA01 and the scenarios' since/until SCEN_1117 lines. Games begun before it keep what they had. */
  static final String SCEN_1117 = "SCEN_1117";
  /** Scenario rules, sixth pass (docs/scenario-rules-status.md): TC01's reinforcements, commanders, withdrawal, opening
   *  cards and Hungarian option; MB04's Kolbenbach, Souffel banner and reinforcements; PM01's gunboats; and the
   *  scenarios' since/until SCEN_1118 lines. Games begun before it keep what they had. */
  static final String SCEN_1118 = "SCEN_1118";
  /** Scenario source audit (23 Nov 2026, docs/scenario-source-audit.md): every scenario checked against GMT's books,
   *  the Epic and Grand Battle scans and its commandsandcolors.net battle notes; the corrections come on the
   *  scenarios' since/until SCEN_1123 lines. Games begun before it keep what they had. */
  static final String SCEN_1123 = "SCEN_1123";
  /** Scenario rules, seventh pass (docs/scenario-rules-status.md, 23 Nov 2026: "all special rules must be supported"):
   *  the rules still marked "Not enforced" and the module's approximations, and the scenarios' since/until SCEN_1123B
   *  lines. Games begun before it keep what they had. */
  static final String SCEN_1123B = "SCEN_1123B";
  /** Epic and Grand Battle set-ups checked hex by hex against GMT's scans (23 Nov 2026, docs/scenario-source-audit.md,
   *  "Second pass"): the corrections come on the scenarios' since/until SCEN_1123C lines. Games begun before it keep what they had. */
  static final String SCEN_1123C = "SCEN_1123C";
  /** MD15 Waterloo (Alternate): a Prussian set up on a marked hex counts that hex as the first of its move when it is
   *  ordered the same turn (arrival: ... firsthex; Mark, 30 Nov 2026). New games and upgradable. */
  static final String ARR_FIRSTHEX = "ARR_FIRSTHEX";
  /** MD15: Impetuous British Cavalry stays in force (REVIEW_1118 took the rule out of B015 only; Combat.scenarioImpetuous).
   *  New games and upgradable (Mark's MD15 game, 30 Nov 2026). */
  static final String IMP_KEEP = "IMP_KEEP";
  /** MD15: an ordered Prussian on its marked arrival hex has moved (the hex is its first): if it battles without moving
   *  on, it is a unit that moved (infantry fire with half their blocks; the board shows it as moved). New games and
   *  upgradable (Mark's MD15 game, 30 Nov 2026: "Prussian reinforcements count as moved when placed"). */
  static final String ARR_MOVED = "ARR_MOVED";
  /** Inspired Infantry Leader is not offered after a melee won when the ground to take is a forest, town or church,
   *  where the unit could make no second melee (Mark's Epic Friedland game against Bernabot, 1 Dec 2026: "there is no
   *  point for an Infantry unit to use Inspired Infantry Leader when about to take ground onto terrain where it may not
   *  battle"). New games and upgradable. */
  static final String IIL_GROUND = "IIL_GROUND";
  /** IIL_GROUND follows the move rule for the unit: Light Infantry taking ground into a forest may still melee again,
   *  so Inspired Infantry Leader stays on offer there (Mark, 1 Dec 2026; games from 0.1.287). */
  static final String IIL_LIGHT = "IIL_LIGHT";
  /** Every Leader of Honor a scenario's special rules name has its honor line (Mark, 1 Dec 2026, Lemming100 MD15
   *  [t11.4.436]: "The official rule is simply give +1 hex for Take Command cards", Orders.tcLimit): MD07 Wittgenstein
   *  and Saint-Cyr, MD16 Wrede and Macdonald, MD19 Nansouty, MD21 Thielmann, MD22 Schwarzenberg, MM16 Gudin, on the
   *  scenarios' since SCEN_1201 lines. New games; games begun before it keep what they had. */
  static final String SCEN_1201 = "SCEN_1201";
  /**
   * Victory Banner objectives on each scenario's own terms (Mark, 14 Dec 2026: "Scenarios produced prior to expansion 5
   * often have similar rules for Victory Banner objectives to those that debuted in that expansion. However, those formal
   * rules don't apply by default"): the scenarios' since/until SCEN_1214 lines. A scenario written before the formal
   * definitions, and a Community scenario that does not name one, play as their words say (A318, P407, P420: a banner for
   * every Scout card played; exits with no "start on the baseline" condition); one that names a formal objective plays it
   * as GMT's Victory Banner Explanations define it (a Temporary or Permanent objective with no turn-start wording is
   * gained the moment it is occupied: the objectives' "anytime"; a named Breakthrough needs the unit to start its turn on
   * the baseline). New games; games begun before it keep what they had. {@link #VB_FORMAL} plays the formal definitions.
   */
  public static final String SCEN_1214 = "SCEN_1214";
  /** Battle-notes corrections of 28 Dec 2026 (Mark: "go with the battle notes"; GB08 confirmed with Richard Borg): the
   *  scenarios' since/until SCEN_1228 lines. Iron Will as the battle notes give it (BH07, BH12 2; PS02, PS03 6; MD14 only the
   *  2 arriving with Blücher; GB08's Allied left Corps Commander 2 Mother Russia, not Iron Will), Mother Russia as they give it (BH12 4 dice; BH07
   *  rerolls sabres, motherrussiareroll:; MD09-MD11 the CIC's 2 more, motherrussiacic:), and the BH14 and BH15
   *  set-ups as their map pictures show them. New games; games begun before it keep what they had. (BH04's French Line
   *  melee rule is not behind it: it went into the 12 Days battle file on 28 Dec, for 0.1.522.) */
  public static final String SCEN_1228 = "SCEN_1228";
  /** Community objectives without an option (Mark, 29 Dec 2026, after Crossing the Douro: "Do it. Clarify the scenario
   *  note wording. Do not provide options"): the scenarios' since/until SCEN_1229 lines. WO02's Town of Oporto is its two
   *  town hexes, two Victory Banners while the British hold both at the start of their turn (the base game's Vimeiro, the
   *  standard when the scenario was written in January 2012), its note saying so; and the Community battles no longer
   *  offer {@link #VB_FORMAL} (a Community scenario plays a formal definition only where its own words name one). New
   *  games; games begun before it keep what they had, the option included. */
  public static final String SCEN_1229 = "SCEN_1229";
  /** Terrain special rules played exactly as written (core row "Terrain a special rule changes", Mark, 31 Dec 2026): the
   *  scenarios' since/until SCEN_1231 lines. A stream the rule only says does not stop movement keeps its battle
   *  reductions ({@code streams: nostop}: B011, B014, EPIC08, JH01, KB01); KP01's Goldbach is a plain fordable stream;
   *  BH06's and R209's shallow fords stop nothing and reduce no dice; BH07's stream costs artillery a die battling into it
   *  too. New games of the full build (not the 12 Days build); games begun before it keep what they had. */
  public static final String SCEN_1231 = "SCEN_1231";
  /** S116 Vitoria: a hand with no card allowed as the first turn's card is shown and drawn again until it has one, and the
   *  cards shown go back into the deck once the card is chosen (Mark, 31 Dec 2026). Games begun before go on as they were. */
  public static final String FIRST_REDRAW = "FIRST_REDRAW";
  /** CONVERT_TOTAL (overnight review, 1 Jan 2027): a converted v4 position's banner count (B=) is the whole of what the old
   *  game's track showed, objective banners included (CcnLegacy counts its "Victory Banner" markers), so the temporary
   *  objectives the side holds in the converted position are taken out of it rather than counted a second time (EPIC15
   *  read TOP 2 for B=TOP:1 with 1 temporary banner held). New games; games already converted replay as they were. */
  public static final String CONVERT_TOTAL = "CONVERT_TOTAL";
  /** EVAC_LIST (2 Jan 2027): a unit evacuated off the board after the step that put it on the row (PF04) is no longer
   *  offered by that step's decision, and a battle decision is made again (no unit left to battle: the turn ends).
   *  New games; games begun before it keep the old list. {@link SpecialRules#evacuatedOff} */
  public static final String EVAC_LIST = "EVAC_LIST";
  /** SCEN_0102 (Mark's Marengo games, 2 Jan 2027): scenario corrections read through since/until lines. GG07 Marengo: the
   *  three cards at the end of French turn 3 include the turn's own draw ("for a total of 6"), and the brook's two western
   *  hexes are the Fontanone, not the impassable Bormida. New games; games begun before replay as they were. */
  public static final String SCEN_0102 = "SCEN_0102";
  /** SCEN_0102B (Mark, 2 Jan 2027): GG07 Marengo's Fontanone as its rule is written: it does not stop movement and a unit
   *  in it battles with 1 die less, but battling into it costs no die ({@code streams: free}). New games; games begun
   *  before keep the die lost battling into it. */
  public static final String SCEN_0102B = "SCEN_0102B";
  /** Scenario option (scenoption: VB_FORMAL): GMT's formal Victory Banner definitions for the objectives a scenario
   *  describes in its own words (Time Pressure, Breakthrough, Temporary and Permanent objectives). SCEN_1214. */
  public static final String VB_FORMAL = "VB_FORMAL";
  /** Scenario option (scenoption: SQ_ORIGINAL): the Sand Quarry as the 2012-2016 rule books defined it (Combat.terrainDice). */
  public static final String SQ_ORIGINAL = "SQ_ORIGINAL";
  /**
   * Iron Will counters are for Prussian units only wherever the side's army mixes nations (Mark, 11 Nov 2026: "Iron Will
   * should be Prussian-only wherever an army mixes nations"): EPIC10 Möckern, GX02 Waterloo and the rest. A side that is
   * all Prussian is unaffected. New games and upgradable; before, any unit of the side could spend them (M507's own
   * "ironwill: ... prussian" aside, with SCEN_1110).
   */
  static final String IW_PRUSSIAN = "IW_PRUSSIAN";
  /** The side's army has units of more than one nation (its Iron Will is then for its Prussian units only). */
  public boolean mixedArmy(Side s) { return scenario.armies(s).size() > 1; }
  /** Iron Will counters may be spent only by the side's Prussian units (IW_PRUSSIAN on a mixed army, or the scenario's own line). */
  public boolean ironWillPrussianOnly(Side s) { return (option(IW_PRUSSIAN) && mixedArmy(s)) || (option(SCEN_1110) && scenario.ironWillPrussian.contains(s)); }
  /** A Leader of Honor: a Leader named by one of the scenario's honor lines for his side (the GMT scenarios' "Leaders
   *  of Honor"; with Inspired Tacticians the Leaders it puts in play). */
  public boolean leaderOfHonor(Piece l) {
    if (l == null || !l.isLeader() || l.name == null) return false;
    for (String[] h : scenario.honors) if (h[0].equals(l.side.name()) && h[1].equals(l.name)) return true;
    return false;
  }
  /** A Leader of Honor shown as one (his portrait on the block and label, his oval in films, v4's portrait counter): only
   *  where being one does something, that is with Inspired Tacticians or with a Command deck that has Take Command cards
   *  (his +1 hex, Orders.tcLimit). With the base deck he is shown as any other Leader (Mark, 3 Dec 2026: "if using base
   *  deck, don't bother with Leaders of Honor (show standard leader block) unless some special rule allows them to have
   *  a benefit with games using the base deck"). */
  public boolean honorShown(Piece l) { return leaderOfHonor(l) && honorsMatter(); }
  /** Being a Leader of Honor does something in this game: Inspired Tacticians, or Take Command cards in the deck. */
  public boolean honorsMatter() {
    if (Inspired.on(this) || option(Inspired.OPT)) return true;
    for (Card c : Card.values()) if (c.isTakeCommand() && c.countIn(deckName()) > 0) return true;
    return false;
  }
  Card endCard() {
    if (epicCards != null && epicCards.length > 0 && played == Card.COUNTER_ATTACK && epicCards[0] == played && option(Epic.CA_END)) return Epic.endAs(this, 0);   // Epic: the hand card's copy (CA_END)
    return option(CA_COPY) && played == Card.COUNTER_ATTACK && effective != null ? effective : played;
  }
  /** A Command card a Guerrilla Action stopped this turn (REVIEW_1118): discarded with no orders and none of its printed
   *  effects, so a stopped Scout draws no second card, no Tactician card and gains no counter; the player takes one new
   *  Command card (Spanish Army rules, Spanish Guerrilla Action; Mark, 18 Nov 2026). A stopped Élan still reshuffles and
   *  both sides still draw their Tactician card (Mark, 18 Nov 2026). */
  void markStopped(Card c) { if (c != null && option(REVIEW_1118)) marks.put("GUSTOP:" + turn, c.ordinal()); }
  boolean stopped(Card c) { Integer o = marks.get("GUSTOP:" + turn); return o != null && c != null && o == c.ordinal(); }
  /** A stopped card's end-of-turn actions (a Scout's two cards, a Tactician card) are lost: only before GU_ORDERS_ONLY.
   *  Since (Mark, 17 Dec 2026, replacing his 18 Nov ruling) Borg's ruling holds: a stopped card issues no orders, and its
   *  end-of-turn actions are completed as normal (C&C.net FAQ, Guerrilla Tokens, 2 Nov 2025). */
  boolean drawsLost(Card c) { return stopped(c) && !option(Epic.GU_ORDERS_ONLY); }
  /** GMT deck, end of turn: a Command card that says so draws a Tactician card (Élan: each side draws one). */
  void tacticianDraws() {
    List<Card> cards = new ArrayList<>();
    if (epicCards != null) { for (int i = 0; i < epicCards.length; i++) if (epicCards[i] != null) cards.add(Epic.endAs(this, i)); } else cards.add(endCard());   // (Epic, CA_END: a Counter-attack draws as the card it copies)
    if (marks.containsKey("NOPRINTED:" + turn)) return;   // BH03: a Scout played for a banner, not its printed effects
    for (Card c : cards) {
      if (!c.drawsTactician() || (drawsLost(c) && c != Card.ELAN)) continue;   // a card a Guerrilla Action stopped draws nothing, but Élan still does (Mark, 18 Nov 2026); since GU_ORDERS_ONLY every card draws (Borg)
      if (c == Card.ELAN && TwoBoards.four(this)) {   // McGilchrist: the player who played it and his opposite number draw a Tactician card
        int i = Arrays.asList(epicCards).indexOf(c); int b = epicBoard != null && i >= 0 && i < epicBoard.length ? epicBoard[i] : 0;
        drawTactician(active, TwoBoards.seatOf(b)); log("log.tacticianDrawSeat", active, Msg.k("seat." + TwoBoards.seatOf(b)));
        drawTactician(active.other(), TwoBoards.seatOf(1 - b)); log("log.tacticianDrawSeat", active.other(), Msg.k("seat." + TwoBoards.seatOf(1 - b)));
      }
      else if (c == Card.ELAN) for (Side s : Side.values()) {
        if (privateTac()) for (String x : tacSeats()) { drawTactician(s, x); log("log.tacticianDrawSeat", s, Msg.k("seat." + x)); }
        else if (!Inspired.skipDraw(this, s)) { drawTactician(s); log("log.tacticianDraw", s); }
      }
      else if (privateTac() && epicCards != null) {   // the commander who played the card draws
        int i = Arrays.asList(epicCards).indexOf(c);
        String x = epicSeat != null && i >= 0 && i < epicSeat.length && epicSeat[i] != null ? epicSeat[i] : "CIC";
        if (!tacSeats().contains(x)) x = tacSeats().get(0);
        drawTactician(active, x); log("log.tacticianDrawSeat", active, Msg.k("seat." + x));
      }
      else if (!Inspired.skipDraw(this, active)) { drawTactician(active); log("log.tacticianDraw", active); }
    }
    for (String x : starsUnused) {   // EPIC: Corps Command Stars not used to March Move
      if (privateTac()) { if (!tacSeats().contains(x)) x = tacSeats().get(0); drawTactician(active, x); log("log.starsDraw", active, Msg.k("seat." + x)); }
      else if (!Inspired.skipDraw(this, active)) { drawTactician(active); log("log.starsDrawSide", active); }
    }
  }

  /** The end of turn's further draws (CK01, handgrow:) have been made. */
  boolean handGrowDone;
  /** CK01 Sahagun (SCEN_1110): the side draws its further cards after the usual one, while its hand is below the mark. */
  void handGrow() {
    int[] hg = scenario.handGrow.get(active);
    if (hg == null || played == null || !option(SCEN_1110) || Solo.po3(this)) return;   // (Power of Three: the hand is always three)
    List<Card> h = hands.get(active); int n = 0;
    for (int i = 1; i < hg[0] && h.size() < hg[1] && cardsLeft(); i++) { h.add(drawCard(active)); n++; }
    if (n > 0) log("log.handGrow", active, n, h.size());
  }
  void scoutChoice() {
    if (Solo.cdg(this)) { solo.refill(this, true); nextTurn(); return; }   // CDG: one card, face up
    scoutDraw = new ArrayList<>(); drawTo(scoutDraw); drawTo(scoutDraw);
    if (scoutDraw.isEmpty()) { nextTurn(); return; }
    decision = dec(Kind.CHOOSE_CARD, active, "prompt.scout", active);
    decision.cards.addAll(scoutDraw);
  }

  void nextTurn() {
    if (!handGrowDone) { handGrowDone = true; handGrow(); }
    if (!turnEndDone) { turnEndDone = true; SpecialRules.fogRoll(this); SpecialRules.thinIceEnd(this); SpecialRules.cityWin(this); if (phase == Phase.OVER) return; if (SpecialRules.turnEnd(this)) { Proc p = procs.peek(); Decision d = p.run(this); if (d != null) decision = d; else procs.remove(p); return; } }   // as GrandBattle's CorpsLimitProc: the decision now, whoever called   // GG07: late draws and Desaix (SCEN_1115)
    if (GrandBattle.limitDue(this)) { Proc p = new GrandBattle.CorpsLimitProc(2); push(p); decision = p.run(this); return; }   // GB1_CORPS_HAND: over the limit after the turn's draws, discard down first (ANSWERS_1110B)
    if (Epic.on(this)) Epic.refill(this);
    FlankMarch.turnEnd(this);
    if (Community.nightEnds(this)) return;   // GX01 Community option: after the Night turn, the final banner assessment
    Dispatches.endTurn(this);   // Dispatches (Community option): used Dispatches go back to the deck
    active = active.other(); turn++;
    turnStart();
  }

  // ------------------------------------------------------------------ ordering helpers (used by Orders)

  boolean onField(Piece p) { return !p.gone && p.hex != null; }
  /** Force March: the infantry it orders in section f for side s (the standard reckoning: Epic's own play adds its two
   *  boards and Corps halves). Also the count shown on the card's section buttons (Mark, 28 Dec 2026). */
  public List<Piece> forceMarchUnits(Side s, Flank f) {
    List<Piece> l = new ArrayList<>();
    for (Piece p : own(s)) if (p.arm() == Types.Arm.INFANTRY && !FlankMarch.marchPiece(p) && board.flanks(p.hex, s).contains(f)) l.add(p);
    return l;
  }
  /** Force March, and every Tactic card that names a kind of piece (see {@link Epic#typeRule}), may only be given a section
   *  with some of it; with none on the battlefield at all the card orders 1 unit of the player's choice, Force March in Epic
   *  and Grand Battles too (Mark, 30 Dec 2026: "no infantry in a section; that section can't
   *  be selected. If no infantry at all, convert to order 1 unit"). Before, an empty section could be chosen and ordered
   *  nothing. New games only; games already begun replay as they were. */
  static final String TYPE_SECTIONS = "TYPE_SECTIONS";
  /** No infantry of side s for Force March anywhere on the battlefield (TYPE_SECTIONS). */
  /** The card names a kind of piece the side on turn has: it needs a section with some (TYPE_SECTIONS). */
  public boolean needsItsType(Card c) { return active != null && Epic.typeRule(this, c); }
  boolean noMarchers(Side s) { for (Piece p : own(s)) if (p.arm() == Types.Arm.INFANTRY && !FlankMarch.marchPiece(p)) return false; return true; }
  List<Piece> own(Side s) { List<Piece> l = new ArrayList<>(); for (Piece p : pieces) if (p.side == s && onField(p)) l.add(p); return l; }
  /** Next to an enemy unit or Leader. */
  boolean adjacentToEnemy(Hex h, Side s) { for (Hex n : board.neighbours(h)) { Piece u = unitAt(n), l = leaderAt(n); if ((u != null && u.side != s) || (l != null && l.side != s)) return true; } return false; }
  boolean adjacentToEnemyUnit(Hex h, Side s) { for (Hex n : board.neighbours(h)) { Piece u = unitAt(n); if (u != null && u.side != s) return true; } return false; }
  /** Leaving square in the movement phase (Mark, 15 Nov 2026: "coming out of square is a special move, so it only gets
   *  done ... if the square is clicked during movement phase, and not prompted during the order phase"): an ordered unit
   *  in square that has not moved, with no enemy cavalry next to it; its square card goes back, and it may then move. */
  public boolean mayLeaveSquare(Piece p) { return decision != null && decision.kind == Kind.MOVE && squareMayLeave(p); }
  /** SQ_FH (Mark, 17 Nov 2026, Czarnowo [t11.2.287]): with Fire and Hold (or Give Them Cold Steel) no unit moves, but an
   *  ordered unit in square may still leave it: the movement phase is not skipped while one could. New games. */
  boolean squareToLeave() {
    if (!option(SQ_FH)) return false;
    for (Piece p : pieces) if (!p.gone && squareMayLeave(p)) return true;
    return false;
  }
  boolean squareMayLeave(Piece p) {
    return p != null && !p.isLeader() && p.hex != null && p.side == active && p.ordered && p.inSquare() && p.moved == 0 && !p.moveDone && !p.stopped && !adjacentEnemyCavalry(p.hex, p.side);
  }
  void leaveSquare(Piece p) {
    need(p.side == active && p.ordered && p.inSquare() && p.moved == 0 && !p.moveDone, "err.notInSquare");
    need(!adjacentEnemyCavalry(p.hex, p.side), "err.cavalryAdjacentSquare");
    returnSquareCard(p);
    if (option(LATE_ORDERS)) marks.put("UNSQ:" + turn + ":" + p.id, 1);   // its order may no longer be taken back
    log("log.outOfSquare", Msg.p(p));
  }
  public boolean adjacentEnemyCavalry(Hex h, Side s) { for (Hex n : board.neighbours(h)) { Piece u = unitAt(n); if (u != null && u.side != s && u.arm() == Arm.CAVALRY) return true; } return false; }

  // ------------------------------------------------------------------ movement

  /** An ordered piece that has finished for this turn: it cannot move any further and has nothing it can still battle. */
  public boolean isSpent(Piece p) {
    if (!p.ordered || p.gone || p.side != active || (phase != Phase.MOVE && phase != Phase.COMBAT)) return false;
    if (phase == Phase.MOVE && canStillMove(p)) return false;
    if (p.isLeader()) return phase == Phase.COMBAT || !canStillMove(p);
    return Combat.targets(this, p).isEmpty();
  }

  /** May this Leader, attached to a unit, be picked up and moved on his own (detaching) in the move step? Ordered on his
   *  own (to detach); or, FIX_1111C (Eylau playtest, 11 Nov 2026: "can't detach leader independently with Take Command"),
   *  a Leader ordered by Take Command or Leadership whose unit is ordered only while he stays with it: the card orders
   *  the Leader, so he may leave it (the unit's order then goes, see move). The screen picks the Leader by a click on his
   *  own figure when this is true, the unit (with him riding) otherwise. */
  public boolean leaderMovesAlone(Piece l) {
    if (!l.isLeader() || decision == null || decision.kind != Kind.MOVE || !decision.pieces.contains(l.id)) return false;
    if (l.detachOrdered) return true;
    if (!option(FIX_1111C) || !l.ordered || l.moveDone) return false;
    Piece u = unitAt(l.hex);
    return u != null && u.side == l.side && u.ordered && u.viaLeadership && u.moved == 0;
  }

  boolean canStillMove(Piece p) {
    if (!p.ordered || p.moveDone || p.stopped || (p.inSquare() && !SpecialRules.squareMoves(this, p)) || p.gone) return false;
    if (p.isLeader()) {
      Piece u = unitAt(p.hex);
      if (u != null && !p.detachOrdered && !p.ordered) return false;
      return true;
    }
    return moveAllowance(p) > 0;
  }

  /** The Command card that ordered this piece (EPIC: one of the turn's two cards). */
  Card cardFor(Piece p) { Card c = p.extraOrder ? null : p.orderCard != null ? p.orderCard : effective; return c != null && fallback(c) ? null : c; }   // Leader Bonus Orders: no card bonus
  /** A tactic card whose troop type is absent orders one unit of the player's choice; that unit gets none of the card's
   *  benefits and none of its limits: it moves and battles as normal (Mark, 18 Nov 2026: "command cards used for 'one
   *  unit of choice' do not get the benefit that applies to normal use of the card"; REVIEW_1118). */
  void markFallback(Card c) { if (c != null && option(REVIEW_1118)) marks.put("FALLBACK:" + turn, c.ordinal()); }
  boolean fallback(Card c) { Integer o = marks.get("FALLBACK:" + turn); return o != null && o == c.ordinal(); }
  /** La Grande Manoeuvre's "-Or- Issue an order to 1 unit of your choice" (SHAKEDOWN_1110): the card ordered this unit
   *  and nothing else, so it may move and battle as normal; moving further than its own allowance (the card's strategic
   *  move) it may not battle. */
  boolean lgmSingle(Piece p) {
    if (!option(SHAKEDOWN_1110) || (p.isLeader() && !(option(SHAKEDOWN_1110C) && lone(p))) || !p.ordered || p.extraOrder || cardFor(p) != Card.LA_GRANDE_MANOEUVRE) return false;
    for (Piece q : own(p.side)) if (q != p && q.ordered && !q.extraOrder && !q.viaLeadership && cardFor(q) == Card.LA_GRANDE_MANOEUVRE) return false;
    return true;
  }

  /** A Leader on a hex without a friendly unit. */
  boolean lone(Piece l) { Piece u = l.hex == null ? null : unitAt(l.hex); return u == null || u.side != l.side; }
  /** A Garrison block (GMT): may not move, take ground or be moved by a card. */
  static boolean isGarrison(Piece p) { return p != null && p.type != null && p.type.is(Trait.GARRISON); }
  int moveAllowance(Piece p) {
    if (isGarrison(p) || SpecialRules.sr(p, "nomove")) return 0;   // MM12: the Portuguese guns in the castle (SCEN_1117)
    int m0 = baseAllowance(p) - SpecialRules.entryUsed(this, p);   // TC01, MB04: the entry hex was its first (SCEN_1118)
    if (p.isLeader()) return m0;
    int extra = Tactics.extraMove(this, p, m0), m = m0 + extra;
    if (option(SCEN_1115)) for (Object[] c : scenario.moveCaps) {   // BH11, BH12 mud; MM06 snow
      if (c[0] != null && c[0] != p.arm()) continue;
      int max = (Integer) c[1];
      if ((Boolean) c[2] && cardFor(p) == Card.LA_GRANDE_MANOEUVRE) continue;
      m = (Boolean) c[3] ? Math.min(m, Math.min(m0, max) + extra) : Math.min(m, max);
    }
    if (p.form > 0 && option(SCEN_1116)) m = Math.min(m, 1);   // A319: Macdonald's formation moves one hex
    if (SpecialRules.fog(this)) m = Math.min(m, 1);   // BH01: fog
    if (SpecialRules.squareMoves(this, p)) m = Math.min(m, 1);   // ML01: the French square moves one hex (SCEN_1117)
    return m;
  }
  int baseAllowance(Piece p) {
    Card c = cardFor(p);
    if (p.isLeader()) return c == Card.LA_GRANDE_MANOEUVRE ? 4 : 3;
    UnitType t = p.type; int m = t.move;
    if (c == null) return m;
    switch (c) {
      case LA_GRANDE_MANOEUVRE: return lgmSingle(p) ? Math.max(4, m) : 4;
      case BOMBARD: return t.arm == Arm.ARTILLERY ? 3 : m;
      case BAYONET_CHARGE: return t.arm == Arm.INFANTRY ? (austrianOneHex(p) ? 1 : 2) : m;
      case CAVALRY_CHARGE: return t.is(Trait.HEAVY_CAV) && !(scenario.noChargeThree && option(SCEN_1115)) ? 3 : m;   // BH11
      case FORCE_MARCH: return t.arm == Arm.INFANTRY ? (austrianOneHex(p) ? 1 : 2) : m;
      case FIRE_AND_HOLD: case GIVE_THEM_COLD_STEEL: return 0;
      default: return m;
    }
  }

  /** Austrian Line and Militia Infantry "move a maximum of 1 hex" under Bayonet Charge and Force March (the old site
   *  FAQ, confirmed for the 2026 cards; Mark, 10 Nov 2026, Q22; ANSWERS_1110B). Before, 2 hexes as other infantry. */
  boolean austrianOneHex(Piece p) {
    return option(ANSWERS_1110B) && p.nation == Nation.AUSTRIAN && p.type != null && (p.type.code.equals("LN") || p.type.code.equals("MI"));
  }
  /** GX01: no Short Supply against the side's units on these hexes (the Great Redoubt). */
  boolean shortSupplyBarred(Side by, Piece p) { return p.side != by && p.hex != null && scenario.noShortSupply.get(p.hex) == p.side; }
  /** Does this hex stop this piece's movement (a watercourse's own rules first, GX01)? */
  boolean stopsAt(Hex h, Piece p) {
    if (!barricadeDown && h.equals(scenario.barricadeHex) && p.side != scenario.barricadeSide && !p.isLeader()) return true;   // EPIC22: the enemy stops on the barricade
    Scenario.WaterRule w = scenario.waterRules.get(h);
    if (w != null && !p.isLeader()) return w.stop.contains(p.arm());
    if (SpecialRules.noStop(this, h, p)) return false;   // EA02: the dunes do not stop infantry (SCEN_1116)
    return stopTerrain(board.terrain(h));
  }
  boolean stopTerrain(Terrain t) {
    return t == Terrain.FOREST || t == Terrain.TOWN || t == Terrain.CHURCH || (t == Terrain.FORDABLE_RIVER && !scenario.streamsFree && !scenario.streamsNoStop) || t == Terrain.SAND_QUARRY
        || t == Terrain.MARSH || (t == Terrain.FORD && !scenario.fords.equals("free"));
  }
  boolean impassable(Hex h, Piece p) {
    Terrain t = board.terrain(h);
    if (t == Terrain.RIVER || t == Terrain.RUGGED_HILL) return true;
    Scenario.WaterRule w = scenario.waterRules.get(h);
    if (w != null && !p.isLeader() && w.impassable.contains(p.arm())) return true;   // EPIC05: the Pancza for artillery
    if (scenario.closed.contains(h) || FlankMarch.closed(this, h)) return true;   // GX02: the Flank March hexes while it marches
    if ((t == Terrain.SAND_QUARRY || t == Terrain.MARSH) && p.arm() == Arm.ARTILLERY && board.tile(h) != Terrain.FROZEN_LAKE) return true;   // a Frozen Lake bears artillery
    return false;
  }

  /** Terrain this piece may never enter, whatever is overridden (CCN 5.2, Mark, 20 Nov 2026). */
  public boolean impassableFor(Hex h, Piece p) { return h != null && p != null && !offBoard(h) && impassable(h, p); }
  /** Reachable destinations for an ordered piece, with path length. */
  /** The hexes the last {@link #reachable} call could reach only across a field works hexside. */
  transient Set<Hex> lastFwStop = Collections.emptySet();
  public Map<Hex, Integer> reachable(Piece p) {
    if (!canStillMove(p)) return new LinkedHashMap<>();
    if (iflGoesOn(p)) return iflOnward(p);
    return reachableFrom(p, p.hex, moveAllowance(p), p.isLeader() ? null : riderOf(p));
  }
  /** IFL_ENGINE (Mark, 11 Nov 2026: Infantry Forward Leader on the unit moving, "even if it has started moving"; the
   *  engine knows how far it has moved: the shortest non-stop legal route from where it started): a unit that moved and
   *  then had the card played goes on moving. */
  static final String IFL_ENGINE = "IFL_ENGINE";
  /** Games from 0.1.138: movement stays open after the last move while Infantry Forward Leader could still change
   *  something for the unit that has just moved (Tactics.iflHold). Games of 0.1.137 (IFL_ENGINE alone) went straight on
   *  to combat, and replay so. */
  static final String IFL_HOLD = "IFL_HOLD";
  /** Games from Mark's Eylau playtest (R207, 11 Nov 2026, 0.1.137): a unit or Leader ordered by Leader Bonus Orders keeps
   *  its order (it cannot be taken back in the order step, so it still moves under Fire and Hold); a Hill hex blocks the
   *  line of sight between two units on hills unless all three are on the same connected hill (the plateau); under Take
   *  Command a Leader attached to a unit may be ordered on his own and detach; ... Games begun before it keep what they had. */
  public static final String FIX_1111C = "FIX_1111C";
  /** Mark's answers of 12 Nov 2026 (open questions page): A311's Schloss is a Castle tile (Q105, 2 flags ignored, the 2026
   *  Terrain Tile Effects Chart); TC01, a Polish or Saxon unit leaving by its own baseline takes its Leader with it unless
   *  he was ordered on his own this turn (Q143). Games begun before it keep what they had. */
  public static final String ANSWERS_1112 = "ANSWERS_1112";
  /** Grand Battles rule book (2025), Victory Banner Explanations, Temporary Victory Banner Objective Hex (and Turn Start):
   *  "when a unit occupies the hex and is ordered and the unit moves off the hex, the banner is not lost if another unit
   *  is ordered and it moves onto the hex during the same turn". Rolica playtest, Mark, 13 Nov 2026 ([t13.4.323]): the
   *  rule book's Victory Banner rules are the touchstone. New games, and offered as an upgrade. */
  public static final String VB_REOCCUPY = "VB_REOCCUPY";
  /** Hold the Line Leader is offered only when it would save something (Mark, 16 Nov 2026: "no need to offer it if the
   *  unit can already ignore all the flags that have been rolled"): a unit that may ignore every flag rolled (its own
   *  ignores, the terrain, Iron Will) is not paused for the card, nor offered it or Foy's Coup de Main. A pause that
   *  could not matter tells the other side nothing. New games, and offered as an upgrade. */
  public static final String HTL_NEEDED = "HTL_NEEDED";
  /** Leader Orders a Fall Back: the attack rolls once against the unit falling back (cc-ue-issues #16, #19). Before, it
   *  rolled again after each Leader check its hits called for. New games, and offered as an upgrade. */
  public static final String FALLBACK_ONCE = "FALLBACK_ONCE";
  /** A unit with no room to retreat at all ignores every flag it may, without being asked (Mark, 16 Nov 2026, cc-ue-issues
   *  #18 [t7.4.153]): each flag it does not ignore costs a block, so ignoring all it can is always best. Hold the Line
   *  Leader is still offered where it could save more. New games, and offered as an upgrade. */
  public static final String BLOCKED_IGNORE = "BLOCKED_IGNORE";
  /** Games from 0.1.157: Capable Tactician may take the deck's other Capable Tactician card from the discards; only the
   *  copy just played is left out (cc-ue-issues #19 [t4.2.111]). */
  public static final String CT_OTHER_COPY = "CT_OTHER_COPY";
  /** A unit that moved this turn into terrain that stops movement (a stream, forest, town...; not where a special rule
   *  lets it go on) makes no combat move from there either: no Take Ground (Mark, 16 Nov 2026, Corunna [t10.4.314]:
   *  "movement is stopped, including combat movements"). New games, and offered as an upgrade. */
  public static final String STOP_HALT = "STOP_HALT";
  /** Leader Bonus Orders is played from the hand while ordering, and until the side's first move or combat, rather than
   *  in the window before the orders (Mark, 16 Nov 2026, Corunna [t1.2.5]). New games, and offered as an upgrade. */
  public static final String LBO_ORDERING = "LBO_ORDERING";
  /** Leader Orders a Fall Back: the attack rolls on the unit where it stands, the hits and the Leader check come first, then
   *  the unit falls back if it survives (Mark, 16 Nov 2026, Corunna [t5.4.193]). Before, it fell back first. New games,
   *  and offered as an upgrade. */
  public static final String FALLBACK_AFTER = "FALLBACK_AFTER";
  /** Break The Square, Artillery Combat Bonus, Sappers and Superb Infantry Training count for one battle: not for a Bonus
   *  Attack after it (Mark, 16 Nov 2026, Friedland [t6.4.35]). New games, and offered as an upgrade. */
  public static final String ONE_BATTLE = "ONE_BATTLE";
  /** A unit without room to retreat in full ignores every flag it may (for free) before any block is lost: without asking
   *  unless Hold the Line Leader could be played (Mark, 16 Nov 2026, Friedland [t6.4.56]). New games, and offered as an
   *  upgrade. */
  public static final String SHORT_IGNORE = "SHORT_IGNORE";
  /** The flags a short retreat must ignore are the fewest that lose no more blocks than ignoring all it may; then it
   *  retreats as far as is free, never holding where falling back costs nothing (Mark, 29 Dec 2026: "it must ignore as
   *  many as needed to avoid losing blocks. Once that requirement is met, the unit must take a retreat path that avoids
   *  blocking terrain for as long a path as possible. beyond that, any ignoring is voluntary"; core FlagIgnore.fewest,
   *  standard "Flags ignored by themselves"). Replaces SHORT_IGNORE's "every flag it may" and AUTO_IGNORE's hold. New
   *  games, and offered as an upgrade. */
  public static final String FEWEST_IGNORE = "FEWEST_IGNORE";
  /** Manual is for the whole table: both sides go into it together and back to the rules together (Mark, 16 Nov 2026,
   *  Friedland [t6.4.58]). New games, and offered as an upgrade. */
  public static final String MANUAL_ALL = "MANUAL_ALL";
  /** The hidden-reaction pause only when a reaction that fits could be held (Combat.MeleeProc.hiddenReactionFits). */
  public static final String REACT_FIT = "REACT_FIT";
  /** The reaction pause judged only on what both players can see (core v0.202.3, "Reactions: asked only when there is a
   *  real choice"): the discard piles, never the copies in the attacking side's own hand, whose absence from the pause
   *  would tell the defender where they are. New games (not the 12 Days alpha), and offered as an upgrade. */
  public static final String REACT_SEEN = "REACT_SEEN";
  /** Battle back or decline (core row, Mark 31 Dec 2026: "Ability to decline battle back is an important tactical
   *  decision"; "Every battle back"): the defender is asked at every battle back it could make, with Decline. New games,
   *  not the 12 Days build. */
  public static final String BB_ASK = "BB_ASK";
  /** Confirmed rolls (docs/confirmed-rolls.md, Mark, 17 Nov 2026): a game option chosen at the start. The attacker sets up
   *  and presses Ready, the defender always confirms, each change is acknowledged, the last button rolls; Hold the Line
   *  Leader may be played before a Leader check. */
  public static final String CONFIRM_ROLLS = "CONFIRM_ROLLS";
  /** Light confirmations (CCN 5.2, the v4 profile, audit fix 5: "combat in three actions"): with Confirmed rolls, the
   *  attacker still presses Ready, but the defender is asked only when he has something to decide (as without the option). */
  public static final String CONFIRM_LIGHT = "CONFIRM_LIGHT";
  /** Must the defender confirm every attack (Confirmed rolls without light confirmations)? */
  public boolean defenderConfirms() { return option(CONFIRM_ROLLS) && !option(CONFIRM_LIGHT); }
  boolean iflGoesOn(Piece p) { return option(IFL_ENGINE) && p.tac == Tactician.INFANTRY_FORWARD_LEADER && p.moved > 0 && p.turnFrom != null && !p.isLeader(); }
  /** Where an IFL unit that has moved may go on to: a hex it reaches from where it stands, no further from where it
   *  started (by the shortest non-stop legal route) than its allowance with the card; that distance is its move. */
  Map<Hex, Integer> iflOnward(Piece p) {
    Map<Hex, Integer> res = new LinkedHashMap<>();
    if (stopsAt(p.hex, p) || p.fwCrossed) return res;   // stopped by its terrain or by field works: no further (its own Leader rides with it)
    int allow = moveAllowance(p);
    Piece rider = riderOf(p);
    Map<Hex, Integer> here = reachableFrom(p, p.hex, allow, rider), start = routesFrom(p, p.turnFrom, allow, rider);
    for (Map.Entry<Hex, Integer> e : here.entrySet()) { Integer d = start.get(e.getKey()); if (d != null && d <= allow && !e.getKey().equals(p.turnFrom)) res.put(e.getKey(), d); }
    return res;
  }
  /** The shortest non-stop legal route of piece p from hex from to every hex it could end on, within allow (p stands
   *  at from for the count; its own hex is free). */
  Map<Hex, Integer> routesFrom(Piece p, Hex from, int allow, Piece rider) {
    Hex was = p.hex, rwas = rider == null ? null : rider.hex; p.hex = from; if (rider != null) rider.hex = from;   // its Leader goes with it
    try { return reachableFrom(p, from, allow, rider); } finally { p.hex = was; if (rider != null) rider.hex = rwas; }
  }
  /** The distance IFL_ENGINE counts for a unit that has moved: from its starting hex to where it stands, by the shortest
   *  non-stop legal route (not the hexes it stepped through); a large number when there is none. */
  /** For the screen: the unit that has just moved and may still have Infantry Forward Leader played on it by side s
   *  (IFL_ENGINE: the current mover), or null. */
  public Piece iflJustMoved(Side s) {
    if (!option(IFL_ENGINE) || iflMover < 0) return null;
    Piece p = piece(iflMover);
    if (p == null || p.side != s || p.moved <= 0) return null;
    return tacDuringMove(s).stream().anyMatch(o -> Tactics.seatOf(o)[0].equals("TAC:INFANTRY_FORWARD_LEADER:" + p.id)) ? p : null;
  }
  public int iflDistance(Piece p) {
    if (p.moved <= 0 || p.turnFrom == null) return 0;
    Integer d = routesFrom(p, p.turnFrom, 12, riderOf(p)).get(p.hex);
    return d == null ? 99 : d;
  }
  Map<Hex, Integer> reachableFrom(Piece p, Hex start, int allow, Piece rider) {
    Map<Hex, Integer> res = new LinkedHashMap<>();
    Map<Hex, Integer> dist = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>();
    Set<Hex> fwStop = new HashSet<>();   // entered or left through a field works hexside: must stop there
    lastFwStop = fwStop;
    dist.put(start, 0); q.add(start);
    while (!q.isEmpty()) {
      Hex h = q.poll(); int d = dist.get(h);
      if (d >= allow) continue;
      boolean skirmish = p.tac == Tactician.LIGHT_INFANTRY_SKIRMISH;   // through friendly units and (non-impassable) terrain
      if (d > 0 && !skirmish && (!continuesFrom(h, p) || fwStop.contains(h))) continue;
      if (d > 0 && skirmish && unitAt(h) != null && unitAt(h) != p) { /* passing through a friendly unit */ }
      Hex off = exitFrom(h, p);
      if (off != null && !res.containsKey(off)) res.put(off, d + 1);
      for (Hex n : board.neighbours(h)) {
        boolean fw = board.fieldWorksBetween(n, h) || board.fieldWorksBetween(h, n);
        if (dist.containsKey(n)) { if (!fw && dist.get(n) == d + 1) fwStop.remove(n); continue; }
        if (impassable(n, p)) continue;
        if (fw && SpecialRules.fwWall(this)) continue;   // MM15: no crossing a Fieldworks hexside (SCEN_1123B)
        if (SpecialRules.noClimb(this, p, n)) continue;   // GG01: Alexander's orders (SCEN_1123B)
        if (p.march && adjacentToEnemy(n, p.side)) continue;   // a March Move keeps away from the enemy
        Piece u = unitAt(n), l = leaderAt(n);
        if (p.isLeader()) {
          if (u != null && u.side != p.side) continue;
          if (l != null && l.side != p.side) continue;
        } else {
          if (u != null) {
            if (u.side == p.side && u.type.is(Trait.GARRISON) && !p.type.is(Trait.GARRISON) && (l == null || rider == null)) { dist.put(n, d + 1); res.put(n, d + 1); continue; }   // relieve a Garrison: stop there
            if ((p.tac == Tactician.LIGHT_INFANTRY_SKIRMISH || SpecialRules.passFriendly(this, p)) && u.side == p.side) { dist.put(n, d + 1); q.add(n); }   // GG05: through friendly units (SCEN_1123B)
            continue;
          }
          if (l != null && (l.side != p.side || rider != null)) continue;
        }
        dist.put(n, d + 1); q.add(n); if (fw) fwStop.add(n);
        if (canEndAt(n, p)) res.put(n, d + 1);
      }
    }
    SpecialRules.keepFormation(this, p, res);   // A319: none may be ordered to break away (SCEN_1116)
    SpecialRules.limitMoves(this, p, res);   // PM02, KB02: units that must stay where they are (SCEN_1117)
    return res;
  }
  /**
   * A legal route from one hex to another for piece p, as movement allows it (impassable terrain, terrain that stops
   * movement, other units and Leaders, field works). It crosses no field works hexside (where movement must stop) if
   * the piece's movement allowance reaches the destination another way (Mark, 10 Nov 2026), even if that way is longer;
   * otherwise it is the route with the fewest hexes, crossing field works only where it must. Among equal routes, the
   * one that keeps closest to the straight line. For animating a move already made: p may already stand at {@code to}.
   * Null if none.
   */
  /** Each piece's last move, hex by hex, found as it moved (before the board changed), for the board's and films'
   *  animation: a move is drawn along a legal route, never through hexes the rules bar (Mark, 3 Dec 2026: "don't show move
   *  via illegal routes, show a legal route!!!!"; core standard). */
  public final Map<Integer, List<Hex>> routes = new HashMap<>();
  public List<Hex> route(Piece p, Hex from, Hex to) {
    List<Hex> clear = route(p, from, to, true);
    if (clear != null && clear.size() - 1 <= Math.max(1, moveAllowance(p))) return clear;
    return route(p, from, to, false);
  }
  private List<Hex> route(Piece p, Hex from, Hex to, boolean noFw) {
    Map<Hex, Hex> prev = new HashMap<>(); Map<Hex, Integer> dist = new HashMap<>(); Deque<Hex> q = new ArrayDeque<>();
    Set<Hex> fwStop = new HashSet<>();
    boolean skirmish = p.tac == Tactician.LIGHT_INFANTRY_SKIRMISH;
    Piece rider = p.isLeader() ? null : leaderAt(p.hex) != null && leaderAt(p.hex).side == p.side ? leaderAt(p.hex) : null;
    dist.put(from, 0); q.add(from);
    double tx = to.x(), ty = to.r * 1.732, fx = from.x(), fy = from.r * 1.732;
    while (!q.isEmpty()) {
      Hex h = q.poll(); int d = dist.get(h);
      if (h.equals(to)) break;
      if (d > 0 && !skirmish && (stopsAt(h, p) || (!p.isLeader() && leaderAt(h) != null && leaderAt(h) != rider) || fwStop.contains(h))) continue;
      List<Hex> ns = new ArrayList<>(board.neighbours(h));
      // nearest the straight line first, so equal-length routes look natural
      final double ax = fx, ay = fy, bx = tx, by = ty;
      ns.sort(Comparator.comparingDouble(n -> lineDist(n, ax, ay, bx, by)));
      for (Hex n : ns) {
        boolean fw = board.fieldWorksBetween(n, h) || board.fieldWorksBetween(h, n);
        // a hex first reached across a field works hexside (where movement must stop) but as near without crossing:
        // go the way that does not cross, so the route need not detour round it (Mark, 10 Nov 2026)
        if (dist.containsKey(n)) { if (!fw && dist.get(n) == d + 1 && fwStop.remove(n)) prev.put(n, h); continue; }
        if ((noFw || SpecialRules.fwWall(this)) && fw) continue;   // MM15 (SCEN_1123B)
        if (impassable(n, p) && !n.equals(to)) continue;
        if (p.march && !n.equals(to) && adjacentToEnemy(n, p.side)) continue;
        Piece u = unitAt(n), l = leaderAt(n);
        if (u == p) u = null; if (l == p || (l != null && l == rider)) l = null;
        if (p.isLeader()) {
          if (u != null && u.side != p.side) continue;
          if (l != null && l.side != p.side) continue;
        } else if (!n.equals(to)) {
          if (u != null && !((skirmish || SpecialRules.passFriendly(this, p)) && u.side == p.side)) continue;   // GG05 (SCEN_1123B)
          if (l != null && (l.side != p.side || rider != null)) continue;
        }
        dist.put(n, d + 1); prev.put(n, h); q.add(n); if (fw) fwStop.add(n);
      }
    }
    if (!prev.containsKey(to)) return null;
    LinkedList<Hex> path = new LinkedList<>();
    for (Hex h = to; h != null; h = prev.get(h)) path.addFirst(h);
    return path;
  }
  public static double lineDist(Hex n, double ax, double ay, double bx, double by) {
    double x = n.x(), y = n.r * 1.732, dx = bx - ax, dy = by - ay, len = Math.hypot(dx, dy);
    return len == 0 ? Math.hypot(x - ax, y - ay) : Math.abs(dy * (x - ax) - dx * (y - ay)) / len + 0.01 * Math.hypot(x - bx, y - by);
  }
  /** A unit (with any Leader riding with it) leaves the battlefield over its own baseline: banners per the scenario. */
  void exit(Piece p, Piece rider) {
    for (Piece x : rider == null ? new Piece[] { p } : new Piece[] { p, rider }) {
      x.gone = true; x.exited = true; x.hex = null; x.moveDone = true;
      if (x.inSquare()) returnSquareCard(x);
      log(x.exitEnemy ? "log.exitsEnemy" : "log.exits", Msg.p(x));   // P406 f1dd2c: an exit over the enemy baseline said "its own baseline"
      Scenario.Exit ee = edgeExit(x);
      if (ee != null) {   // M501: off the side edge, a banner for each block (SCEN_1115)
        int n = ee.blocks ? (x.isLeader() ? 1 : x.blocks) : ee.worth;   // worth=0: no banner (JM01)
        for (int k = 0; k < n && phase != Phase.OVER; k++) gainBanner(x.side, Msg.of("why.blocksExited", n));
        continue;
      }
      if (x.isLeader()) { SpecialRules.leaderOff(this, x); continue; }   // GG04, GG05: Napoleon leaves the board (SCEN_1123B)
      if (SpecialRules.sr(x, "noexitbanner")) continue;   // PM02: the gun beyond the Ceira earns no banner (SCEN_1117)
      int n = exited.merge(x.side, 1, Integer::sum);
      boolean hexPaid = false;   // SCEN_1113: one banner for an exit, not one for each exit hex line (P406, P412, A309, AK01 paid once per line)
      for (int i = 0; i < scenario.exits.size(); i++) {
        Scenario.Exit e = scenario.exits.get(i);
        if (e.side != x.side || (e.arm != null && x.arm() != e.arm)) continue;
        if (e.group()) continue;   // its banners when the whole command has left (below)
        if (e.noCossack && x.type != null && x.type.is(Trait.COSSACK)) continue;   // EPIC10: Cossacks bring no exit banner
        if (e.enemy) {   // GX01: banners for each exit over the enemy's baseline; M510/M511: one for every per= units (counted from the pieces: no new state)
          if (!x.exitEnemy) continue;
          if (e.hex != null && option(SCEN_1113)) { if (hexPaid) continue; hexPaid = true; }
          int m = 0; for (Piece q : pieces) if (q.exited && q.exitEnemy && q.side == x.side && !q.isLeader() && (e.arm == null || q.arm() == e.arm) && !(e.noCossack && q.type != null && q.type.is(Trait.COSSACK))) m++;
          if (m % Math.max(1, e.per) == 0) for (int k = 0; k < e.worth; k++) gainBanner(x.side, Msg.of("why.exited", n));
          continue;
        }
        if (e.tag != null && option(SCEN_1113)) {   // R216: the named command's units only, counted among themselves
          if (x.exitEnemy || !e.tag.equals(x.tag)) continue;
          int m = 0; for (Piece q : pieces) if (q.exited && !q.exitEnemy && q.side == x.side && e.tag.equals(q.tag)) m++;
          if (m > e.after && (m - e.after) % e.per == 0) gainBanner(x.side, Msg.of("why.exited", m));
          continue;
        }
        if (e.full && x.blocks < x.full()) { log("log.exitNoBanner", Msg.p(x)); continue; }   // AC01: a banner only at full strength (SCEN_1123B)
        if (!x.exitEnemy && n > e.after && (n - e.after) % e.per == 0) gainBanner(x.side, Msg.of("why.exited", n));
      }
      exitCardLoss(x);
    }
    for (Piece x : rider == null ? new Piece[] { p } : new Piece[] { p, rider }) if (x.exitGroup > 0) {   // EPIC22: all of the command gone?
      int gi = x.exitGroup; boolean all = true; for (Piece q : pieces) if (q.exitGroup == gi && !q.exited) all = false;
      Scenario.Exit e = scenario.exits.get(gi - 1);
      if (all && !groupPaid.contains(gi)) { groupPaid.add(gi); for (int k = 0; k < e.worth; k++) gainBanner(x.side, Msg.of("why.commandExited")); }
    }
    refreshObjectives();
  }
  /** R216 (exitcard:, SCEN_1113): the enemy loses a Command card from its hand at random when a unit of the named
   *  command leaves the battlefield. The card goes to the discards, face up. */
  void exitCardLoss(Piece x) {
    String tag = scenario.exitCard.get(x.side.other());
    if (tag == null || !option(SCEN_1113) || !tag.equals(x.tag)) return;
    List<Card> hand = hands.get(x.side.other());
    if (hand.isEmpty()) { log("log.exitCardNone", x.side.other()); return; }
    if (Solo.cdg(this)) { Card c = solo.loseRandom(this, x.side.other()); log("log.exitCardLoss", x.side.other(), c, solo.level(this, x.side.other())); return; }   // CDG (Krasnoi note): by the chart
    Card c = hand.remove(randCard(hand)); discard.add(c);
    log("log.exitCardLoss", x.side.other(), c, hand.size());
  }
  /** The hex a piece is leaving the battlefield to (set by move; column 0 is the side edge). */
  transient Hex exitTo;
  /** The side-edge exit line a piece just left by (M501, SCEN_1115), or null. */
  Scenario.Exit edgeExit(Piece x) {
    if (exitTo == null || (exitTo.c >= 1 && exitTo.c <= board.cols) || !option(SCEN_1115)) return null;
    for (Scenario.Exit e : scenario.exits) if (e.edge && e.side == x.side && e.hex != null && e.hex.r == exitTo.r && (e.hex.c == 1) == (exitTo.c == 0) && (x.isLeader() ? e.leaders : e.arm == null || x.arm() == e.arm)) return e;
    return null;
  }
  /** Off-board destination beyond a baseline hex, when the scenario lets this piece's side exit there. */
  Hex exitFrom(Hex h, Piece p) {
    for (int i = 0; i < scenario.exits.size(); i++) {
      Scenario.Exit e = scenario.exits.get(i);
      if (e.side != p.side) continue;
      if (e.edge) {   // M501: off the side edge from the exit hex (SCEN_1115)
        if (!option(SCEN_1115) || e.hex == null || !e.hex.equals(h) || (p.isLeader() ? !e.leaders : e.arm != null && p.arm() != e.arm)) continue;
        return Board.hex(h.c == 1 ? 0 : board.cols + 1, h.r);   // PF07: the east edge (SCEN_1123B)
      }
      if (e.group()) {   // EPIC22: the named command, from its exit hex only (a side edge hex leaves to the side)
        if (p.exitGroup != i + 1 || e.hex == null || !e.hex.equals(h)) continue;
        return h.c == 1 && h.r > 1 && h.r < board.rows ? Board.hex(0, h.r) : Board.hex(h.c, h.r == 1 ? 0 : board.rows + 1);
      }
      int row = (p.side == Side.TOP) != e.enemy ? 1 : board.rows;
      if (h.r != row) continue;
      if (e.arm != null && p.arm() != e.arm) continue;
      if (exitFromStart(e) && (p.moved > 0 || !h.equals(p.hex))) continue;   // GX01: only from the baseline hex it started on
      if (e.hex != null && !e.hex.equals(h)) continue;
      if (!e.hexes.isEmpty() && !e.hexes.contains(h)) continue;   // AC01: the withdrawal hexes only (SCEN_1123B)
      if (e.opens != null && !SpecialRules.exitOpen(this, e)) continue;   // AC01: not before the withdrawal begins
      if (SpecialRules.evacBlocksExit(this, p)) continue;   // PF04: not before the retreat is activated
      if (e.tag != null && option(SCEN_1113) && !e.tag.equals(p.tag)) continue;   // R216: the named command's units only
      if (e.afterLoss && !(unitsLost(Side.TOP) > 0 && unitsLost(Side.BOTTOM) > 0)) continue;   // PD02: not before each side has lost a unit
      if (e.reduced && option(SCEN_1123B) && (p.isLeader() || p.blocks >= p.full())) continue;   // GG04: only units below full strength
      if (e.flank != null && !board.flanks(h, p.side).contains(e.flank)) continue;   // also over the enemy's baseline (M517, EPIC11: one section only)
      return Board.hex(h.c, row == 1 ? 0 : board.rows + 1);
    }
    return null;
  }
  /** An exit only from the baseline hex the unit started its turn on (GX01; the formal Breakthrough Objective, SCEN_1214). */
  public boolean exitFromStart(Scenario.Exit e) { return e.fromStart || (e.startOpt != null && option(e.startOpt)); }
  public boolean offBoard(Hex h) { return h.r < 1 || h.r > board.rows || h.c < 1 || h.c > board.cols; }   // a side edge exit leaves to column 0 (EPIC22) or past the last column (PF07)   // a side edge exit (EPIC22) leaves to column 0
  /** The leader that moves with this unit (attached and not ordered to stay behind/detach). */
  Piece riderOf(Piece u) {
    Piece l = leaderAt(u.hex);
    if (l == null || l.side != u.side) return null;
    if (l.detachOrdered && !l.moveDone) return null;
    return l;
  }
  /** Can movement continue out of hex h (after having entered it)? */
  private boolean continuesFrom(Hex h, Piece p) {
    if (stopsAt(h, p)) return false;
    if (!p.isLeader() && leaderAt(h) != null) return false; // unit joining a lone leader stops
    return true;
  }
  private boolean canEndAt(Hex h, Piece p) {
    if (p.isLeader()) { if (leaderAt(h) != null) return false; Piece u = unitAt(h); return u == null || u.side == p.side; }
    return unitAt(h) == null;
  }

  void move(Piece p, Hex to) {
    need(p.side == active && p.ordered, "err.notOrdered");
    Map<Hex, Integer> r = reachable(p);
    need(r.containsKey(to), "err.cannotMoveThere", Msg.p(p));
    int d = r.get(to);
    if (lastFwStop.contains(to) && option(Combat.FW_HALT)) p.fwCrossed = true;   // across field works: no further movement this turn, Take Ground included
    Hex from = p.hex;
    Piece relieved = unitAt(to);
    if (relieved != null && relieved.side == p.side && relieved.type.is(Trait.GARRISON)) { relieved.gone = true; relieved.hex = null; log("log.garrisonRelieved", Msg.p(p), to); }
    boolean garrisonable = option("GARRISON") && !p.isLeader() && p.arm() == Arm.INFANTRY && p.blocks >= 2 && p.moved == 0 && garrisonTerrain(from) && !p.type.is(Trait.GARRISON);
    if (p.tac == Tactician.LIGHT_INFANTRY_SKIRMISH && p.skirmishFrom == null) p.skirmishFrom = from;
    if (p.turnFrom == null) p.turnFrom = from;
    Piece rider = null;
    if (!p.isLeader()) rider = riderOf(p);
    Piece startLeader = leaderAt(from); boolean ledAtStart = startLeader != null && startLeader.side == p.side;   // Force March: attached where it starts (SHAKEDOWN_1110)
    if (option(SHAKEDOWN_1110C)) ledAtStart = rider != null && SpecialRules.commands(this, rider, p);   // ... and goes with it (Mark, 10 Nov 2026); TC01: his own contingent (SCEN_1118)
    if (offBoard(to)) { exitTo = to; p.exitEnemy = to.c >= 1 && to.c <= board.cols && (to.r < 1) != (p.side == Side.TOP); if (rider != null) rider.exitEnemy = p.exitEnemy; exit(p, rider); exitTo = null; if (phase == Phase.OVER) return; moveDecision(); return; }   // P406 f1dd2c: a winning exit ended the game, then went on to combat and the win was told twice
    List<Hex> way = from == null ? null : route(p, from, to);   // the legal way, found before the move, for the board's animation
    routes.remove(p.id); if (way != null) routes.put(p.id, way);
    if (rider != null) { routes.remove(rider.id); if (way != null) routes.put(rider.id, way); }
    if (way != null && !p.isLeader()) for (Hex w : way) { Scenario.WaterRule wr = scenario.waterRules.get(w); if (wr != null && wr.breakBayonet && !w.equals(from)) p.chargeBroken = true; }   // NC03 the Huerva
    p.hex = to; p.moved = d + SpecialRules.entryUsed(this, p); p.moveDone = true;   // TC01, MB04: the entry hex counts (SCEN_1118)
    iflMover = p.id;   // the unit now moving (IFL_ENGINE)
    if (rider != null) { rider.hex = to; if (rider.ordered) rider.moveDone = true; if (option(LATE_ORDERS) && rider.turnFrom == null) rider.turnFrom = from; }
    if (p.isLeader()) {
      Piece u = unitAt(to);
      if (u != null) { if (u.ordered && !u.moveDone) { u.moveDone = true; } }
      // Leadership, Take Command: the unit he leaves was ordered only "as long as the Leader remains with the unit"
      Piece left = unitAt(from);
      if (option(SHAKEDOWN_1110) && left != null && left.side == p.side && left.ordered && left.viaLeadership && left.moved == 0 && !left.battled) {
        left.ordered = false; left.viaLeadership = false;
        log("log.leaderLeftUnit", Msg.p(left), Msg.p(p));
      }
    } else {
      Piece l = leaderAt(to);
      if (l != null && l != rider) { if (!l.ordered) p.joinedUnorderedLeader = true; else if (!l.moveDone) l.moveDone = true; }
      Terrain t = board.terrain(to);
      if (entryStopsBattle(p, t)) p.noBattle = true;
      if (!battleAllowedAfterMove(p, ledAtStart)) p.noBattle = true;
    }
    if (rider != null) log("log.movesWith", Msg.p(p), Msg.p(rider), d, to, from); else log("log.moves", Msg.p(p), d, to, from);   // from: for the short log lines (d4 → E5)
    if (garrisonable && unitAt(from) == null) { push(new GarrisonProc(p.id, from)); return; }   // the move decision follows the choice
    moveDecision();
  }

  /** A card played on a unit after its move (FIX_1111: Infantry Forward Leader, Loop-Hole Buildings): its battle is
   *  worked out again from where it is and how far it moved. */
  void recheckBattle(Piece p) {
    if (p.moved <= 0 || p.hex == null) return;
    Terrain t = board.terrain(p.hex);
    p.noBattle = entryStopsBattle(p, t) || !battleAllowedAfterMove(p);
  }
  /** Moving onto this terrain ends the unit's battle for the turn: a forest (not Light Infantry, which may move into a
   *  forest and battle), a town or a church (not with Loop-Hole Buildings). */
  static boolean entryStopsBattle(Piece p, Terrain t) {
    return (t == Terrain.FOREST && !p.type.is(Trait.LIGHT_INF)) || ((t == Terrain.TOWN || t == Terrain.CHURCH) && !p.loopHoles());
  }
  /**
   * The movement signs (core MoveSigns; Mark, 20 Nov 2026, from CCN 5.2 and v5): what moving p to h, d hexes along its
   * route, would mean there: {stops its movement, leaves it unable to battle this turn}, worked out as {@link #move}
   * does, nothing changed.
   */
  public boolean[] moveSigns(Piece p, Hex h, int d) {
    if (p == null || h == null || offBoard(h)) return new boolean[] { false, false };
    boolean stop = stopsAt(h, p);
    if (p.isLeader()) return new boolean[] { stop, false };
    Hex was = p.hex; int moved = p.moved;
    Piece rider = riderOf(p), atStart = leaderAt(was);
    boolean led = atStart != null && atStart.side == p.side;
    if (option(SHAKEDOWN_1110C)) led = rider != null && SpecialRules.commands(this, rider, p);
    try {
      p.hex = h; p.moved = d + SpecialRules.entryUsed(this, p);
      Terrain t = board.terrain(h);
      boolean nb = (t == Terrain.FOREST && !p.type.is(Trait.LIGHT_INF)) || ((t == Terrain.TOWN || t == Terrain.CHURCH) && !p.loopHoles())
          || !battleAllowedAfterMove(p, led);
      return new boolean[] { stop, nb };
    } finally { p.hex = was; p.moved = moved; }
  }
  boolean battleAllowedAfterMove(Piece p) { Piece l = leaderAt(p.hex); return battleAllowedAfterMove(p, l != null && l.side == p.side); }
  /** ledAtStart: a friendly Leader was attached on the hex the unit moved from (Force March, SHAKEDOWN_1110). */
  boolean battleAllowedAfterMove(Piece p, boolean ledAtStart) {
    UnitType t = p.type; int m = p.moved; Card c = cardFor(p);
    if (p.tac == Tactician.ARTILLERY_REPOSITION && m > t.move) return false;            // moved 3: no battle
    if (p.tac == Tactician.INFANTRY_FORWARD_LEADER && Tactics.attachedLeader(this, p) != null) m = Math.max(0, m - 1);   // 1 hex more, may still battle
    if (option(Combat.CARDS_2611) && Tactics.skirmishFires(this, p)) return true;   // Light Infantry Skirmish: up to 3 hexes, then ranged fire
    if (c == Card.LA_GRANDE_MANOEUVRE) { if (!lgmSingle(p) || m > t.move) return false; c = null; }   // the one unit of your choice: as normal
    if (c == Card.BOMBARD && t.arm == Arm.ARTILLERY && m > 0) return false;
    if (t.arm == Arm.CAVALRY) return true;
    if (t.arm == Arm.ARTILLERY) {
      if (t.is(Trait.FOOT_ART)) return m == 0;
      if (t.is(Trait.ROCKET) && option(REVIEW_1118)) return m == 0;   // Rocket Battery: "No battle if moved" (rules review, 18 Nov 2026)
      if (p.blocks == 1 && m > 0) return false;
      return m <= 1;
    }
    // infantry
    if (c == Card.BAYONET_CHARGE) return m <= (p.chargeBroken ? t.moveBattle : 2);   // NC03: the Huerva breaks the charge
    if (c == Card.FORCE_MARCH) {
      boolean led = option(SHAKEDOWN_1110) ? ledAtStart : leaderAt(p.hex) != null;   // "with an attached Leader": where it starts, not where it ends
      boolean fast = t.is(Trait.LIGHT_INF) || t.is(Trait.GUARD) || t.is(Trait.GRENADIER) || t.code.equals("HI") || led;
      return fast || m <= 1;
    }
    return m <= t.moveBattle;
  }

  // ------------------------------------------------------------------ banners, objectives, victory

  void gainBanner(Side s, Msg why) {
    banners.put(s, banners.get(s) + 1); bannerLog.get(s).add(why);
    Piece bp = bannerPiece;
    BannerMark bm = bp == null ? new BannerMark(null, null, 0, turn, why)
        : new BannerMark(bp.nation, bp.isLeader() ? "LDR" : bp.type.code, bp.isLeader() ? 1 : Math.max(1, bp.lostFrom), turn, why);
    bm.hex = bp == null ? bannerHex : null; if (bp != null) bm.pieceId = bp.id;
    bannerTrack.computeIfAbsent(s, k -> new ArrayList<>()).add(bm);
    log("log.gainsBanner", s, banners(s), bannersNeeded(s), why);
    handLoss(s.other());
    checkVictory();
  }
  /** Rules OFF: a piece taken back off the Banner track (Mark, 17 Nov 2026: "taking a piece off the Banner track reduces
   *  the banner count"): its mark goes from the side's track, and that banner with it. False when it has none there. */
  boolean takeOffTrack(Piece p) {
    for (Side s : Side.values()) {
      List<BannerMark> t = bannerTrack.get(s); if (t == null) continue;
      for (int i = t.size() - 1; i >= 0; i--) if (t.get(i).pieceId == p.id) {
        t.remove(i);
        List<Msg> bl = bannerLog.get(s); if (bl != null && i < bl.size()) bl.remove(i);
        banners.put(s, Math.max(0, banners.get(s) - 1));
        return true;
      }
    }
    return false;
  }
  /** Rules OFF: a piece eliminated onto the enemy's Banner track (dragged there): gone, and its banner to the enemy. */
  void eliminateToTrack(Piece p) {
    p.gone = true; Hex was = p.hex; p.hex = null;
    if (p.inSquare()) returnSquareCard(p);
    bannerPiece = p;
    try { gainBanner(p.side.other(), new Msg("why.eliminated", Msg.p(p))); } finally { bannerPiece = null; }
    if (was != null) refreshObjectives();
  }
  /** EPIC16 Medellín: a Command card lost at random for every N banners the side has lost (see Scenario.handLoss). */
  final Map<Side, Integer> handLost = new EnumMap<>(Side.class);
  void handLoss(Side lo) {
    int[] hl = scenario.handLoss.get(lo); if (hl == null) return;
    int lost = banners.get(lo.other());
    if (Solo.cdg(this)) {   // CDG: the Max Hand Size falls; the card by the chart (Medellín: the playsheet's note)
      while (handLost.getOrDefault(lo, 0) < lost / hl[0]) {
        if (solo.level(this, lo) <= hl[1]) return;
        handLost.merge(lo, 1, Integer::sum);
        if (solo.medellinLoss(this, lo)) continue;
        Card c = solo.loseRandom(this, lo); if (c != null) log("log.handLoss", lo, solo.level(this, lo));
      }
      return;
    }
    while (handLost.getOrDefault(lo, 0) < lost / hl[0]) {
      Card[] tr = squareTrack.get(lo); List<Card> hand = hands.get(lo);
      int size = hand.size(); for (Card c : tr) if (c != null) size++;
      if (lo == active && phase != Phase.CARD) {   // the side's own turn: the cards it has in play are still its hand
        if (epicCards != null) { for (Card c : epicCards) if (c != null) size++; } else if (played != null) size++;
      }
      if (size <= hl[1]) return;
      handLost.merge(lo, 1, Integer::sum);
      if (hand.size() > 1) { Card c = hand.remove(randCard(hand)); discard.add(c); log("log.handLoss", lo, size - 1); }
      else {
        List<Integer> full = new ArrayList<>(); for (int i = 0; i < tr.length; i++) if (tr[i] != null) full.add(i);
        if (full.isEmpty()) { if (!hand.isEmpty()) { discard.add(hand.remove(0)); log("log.handLoss", lo, size - 1); } return; }
        int i = full.get(rand(full.size())); discard.add(tr[i]); tr[i] = null; log("log.handLossSquare", lo, size - 1);
      }
    }
  }
  /** EPIC16: Command cards on the square track now (Hasty Square, Battalion Mass and order dice hold none). */
  int cardSquares(Side s) { int n = 0; for (Card c : squareTrack.get(s)) if (c != null) n++; return n; }   // Hasty Square holds no Command card
  /** Units of a side on these hexes. */
  int occupiedBy(Side s, Collection<Hex> hx) { int n = 0; for (Hex h : hx) { Piece u = unitAt(h); if (u != null && u.side == s) n++; } return n; }
  /** Banners an objective is worth to a side right now (0 if its condition is not met); for "each" kinds, per hex. */
  int objectiveValue(Scenario.Objective o, Side s, Hex h) {
    if (o.afterFlank && flankStage < 1) return 0;   // GX02: Plancenoit and Frischermont once the Prussians are on the field
    if (o.opt != null && !option(o.opt)) return 0;   // a rule added after games were played (SCEN_1113)
    int v = baseValue(o, s, h);
    if (v > 0 && o.retake > 0 && enemyHeld(o, s)) v = o.retake;
    return v;
  }
  /** The enemy has held an objective on the same hexes (GX02: a farm the French took and the British take back). */
  boolean enemyHeld(Scenario.Objective o, Side s) {
    for (int j = 0; j < scenario.objectives.size(); j++) {
      Scenario.Objective q = scenario.objectives.get(j);
      if (q.hexes.equals(o.hexes) && objEver.contains(j + ":" + s.other().name())) return true;
    }
    return false;
  }
  int baseValue(Scenario.Objective o, Side s, Hex h) {
    switch (o.kind) {
      case "each": { Piece u = unitAt(h); return u != null && u.side == s && !(o.noCossack && u.type != null && u.type.is(Trait.COSSACK)) ? o.worth(s) : 0; }
      case "eachclear": { Piece u = unitAt(h); return u == null || u.side == s ? o.worth(s) : 0; }
      case "group": return occupiedBy(s, o.hexes) >= o.need ? o.worth(s) : 0;
      case "barricade": return barricadeDown ? 0 : o.worth(s);   // EPIC22: while the bridge barricade stands
      case "noexit": { for (Piece x : pieces) if (x.exited && x.side == s.other() && !x.isLeader()) return 0; return o.worth(s); }   // P412: until an enemy unit leaves the battlefield
      case "majority": { int n = occupiedBy(s, o.hexes);
        // MAJ_MORE (Mark, 17 Nov 2026, Czarnowo [t11.5.284]: "given at the start of the turn to the side that occupies more
        // hexes of the town than the other side (e.g. Russian 1 hex, France 0 -> 1 Banner to the Russians)")
        if (o.unopposed > 0 && option(SCEN_1123B) && (option(MAJ_MORE) ? n > occupiedBy(s.other(), o.hexes) : 2 * n > o.hexes.size()) && occupiedBy(s.other(), o.hexes) == 0) return o.unopposed;   // BH03: the city unopposed (SCEN_1123B)
        if (option(MAJ_MORE)) return n > occupiedBy(s.other(), o.hexes) ? (n == o.hexes.size() && o.worthAll > 0 ? o.worthAll : o.worth(s)) : 0;
        return 2 * n > o.hexes.size() ? (n == o.hexes.size() && o.worthAll > 0 ? o.worthAll : o.worth(s)) : 0; }
      case "clear": return occupiedBy(s.other(), o.hexes) == 0 ? o.worth(s) : 0;
      case "fewer": return occupiedBy(s.other(), o.hexes) < o.need ? o.worth(s) : 0;   // BH09 (checked at the enemy's turn start only)
      case "fewerfull": { int n = 0; for (Hex x : o.hexes) { Piece u = unitAt(x); if (u != null && u.side == s.other() && u.blocks >= u.maxBlocks()) n++; }
        return n < o.need ? o.worth(s) : 0; }   // M518: fewer than need full-strength enemy units on these hexes (SCEN_1123)
      case "notall": return occupiedBy(s.other(), o.hexes) < o.hexes.size() ? o.worth(s) : 0;   // GX01: the enemy does not hold every hex
      case "more": return occupiedBy(s, o.hexes) > occupiedBy(s.other(), o.hexes) ? o.worth(s) : 0;   // GX02: one more hex than the enemy
      case "battery": return SpecialRules.battery(this, s, o.hexes) ? o.worth(s) : 0;
      case "flankclear": return SpecialRules.flankClear(this, s.other()) ? o.worth(s) : 0;   // BH02: no enemy unit in the left section, or none in the right (SCEN_1123B)
      case "zonemajority": return SpecialRules.zoneMajority(this, s, o.hexes) ? o.worth(s) : 0;   // PF08: bridges controlled with the hexes next to them (SCEN_1123B)
      case "uncontested": return SpecialRules.uncontested(this, s, o.hexes) >= o.need ? o.worth(s) : 0;   // A307: villages occupied or uncontested (SCEN_1123B)   // BH13: a grand battery (two adjacent artillery units) on the hexes (SCEN_1123B)
      default: return 0;
    }
  }
  static boolean perHex(Scenario.Objective o) { return o.kind.equals("each") || o.kind.equals("eachclear"); }
  // ---- for the side bars' victory block (Mark, 5 Nov 2026; the replay videos' banner widgets)
  /** An objective's banners for side s if its turn started now (all its hexes; a "win" objective: 1 when met), 0 if not for s. */
  public int objectiveNow(Scenario.Objective o, Side s) {
    if (!o.forSide(s)) return 0;
    if (perHex(o)) { int n = 0; for (Hex h : o.hexes) n += objectiveValue(o, s, h); return n; }
    return objectiveValue(o, s, o.hexes.get(0)) > 0 ? (o.win ? 1 : objectiveValue(o, s, o.hexes.get(0))) : 0;
  }
  /** The banners side s gained at the start of its turn when the game ended there (the side bar's red "+n" at the end,
   *  Mark, 19 Nov 2026), else 0. */
  public int bannersAtEnd(Side s) { return phase == Phase.OVER && overAtStart && s == active ? overStartGain : 0; }
  /** Objective banners side s would gain if its turn started now (as {@link #scoreObjectives}: a permanent objective once,
   *  a temporary one up to its value less what it already holds); "win" objectives excluded. */
  public int bannersDue(Side s) {
    if (phase == Phase.OVER) return 0;
    int n = 0;
    for (int i = 0; i < scenario.objectives.size(); i++) {
      Scenario.Objective o = scenario.objectives.get(i);
      if (!o.forSide(s) || o.win || o.kind.equals("fewer")) continue;   // BH09: not scored at its own side's turn start
      for (Hex h : perHex(o) ? o.hexes : Collections.singletonList((Hex) null)) {
        String key = i + ":" + s.name() + (h == null ? "" : ":" + h);
        int v = objectiveValue(o, s, h == null ? o.hexes.get(0) : h);
        if (v <= 0) continue;
        if (o.permanent) { if (!objTaken.contains(key)) n += v; }
        else n += Math.max(0, v - heldView().getOrDefault(key, 0));
      }
    }
    return n;
  }
  /** An objective scored hex by hex ("each", "eachclear"). */
  public static boolean perHexObjective(Scenario.Objective o) { return perHex(o); }
  /**
   * A group objective shown by one marker of its own (Mark, 20 Nov 2026, Talavera EPIC: "Only one British symbol should be
   * present (and lit up when held) for each group"): scored over the whole group (not hex by hex) on hexes that another
   * objective scores hex by hex. Its holding is shown on that marker only, never on the hexes (objectiveHolderShown).
   */
  /** The temporary objective banners held, as shown: before the battle begins this includes the objectives a side holds
   *  from the start ("start=SIDE"), which it gains the moment the battle begins, so the pre-game display already counts
   *  them, lights their markers and shows no "+N" for them (Mark, Talavera, 20 Nov 2026). */
  Map<String, Integer> heldView() {
    if (battleBegun) return objHeld;
    Map<String, Integer> m = new TreeMap<>(objHeld);
    for (int i = 0; i < scenario.objectives.size(); i++) {
      Scenario.Objective o = scenario.objectives.get(i);
      if (o.startHolder == null || perHex(o) || (o.opt != null && !option(o.opt))) continue;
      m.put(i + ":" + o.startHolder.name(), o.worth(o.startHolder));
    }
    // the set-up itself shows what is held when the battle begins (core "Set-up shows the banners held at the start",
    // Mark, 1 Dec 2026: "in set up, evaluate and apply the banner state 'at turn start' - applying it to the setup
    // itself"): a temporary objective a side occupies is counted from the set-up on, as OBJ_HELD_START applies it then
    if (option(OBJ_HELD_START) || (history.isEmpty() && !legacyStart)) for (Side s : Side.values()) alreadyHeld(s, m, null);
    return m;
  }
  public boolean groupMarked(Scenario.Objective o) {
    if (perHex(o) || o.hexes.size() < 2) return false;
    if (mirroredGroup(o) != null) return true;
    for (Scenario.Objective q : scenario.objectives) if (q != o && mirroredGroup(q) == o) return true;
    for (Scenario.Objective q : scenario.objectives) if (q != o && perHex(q)) for (Hex h : q.hexes) if (o.hexes.contains(h)) return true;
    return false;
  }
  /**
   * The group objective a "clear" objective is the other side of (Mark, 30 Nov 2026, EPIC15 Friedland: the Wood of
   * Sortlach "is a group objective that gives max 1 banner to the Russian side. So it should be a single objective
   * marker (Russian) that covers all the hexes"): the enemy's group objective on exactly the same hexes, or null. Both
   * are shown by the group's one marker (the group's side); the clear objective still scores as written.
   */
  /** The clear objective that mirrors group objective o (mirroredGroup), or null. */
  public Scenario.Objective mirrorOf(Scenario.Objective o) { for (Scenario.Objective q : scenario.objectives) if (q != o && mirroredGroup(q) == o) return q; return null; }
  /** Who holds a group-marked objective's banner as its marker shows it: the group's side, or (Mark, 30 Nov 2026, EPIC15:
   *  "only 1 VB ... a single marker is correct but the French can gain it") the side holding its mirror; or null. */
  public Side groupMarkHolder(Scenario.Objective o) {
    Side s = groupHolder(o); if (s != null) return s;
    Scenario.Objective m = mirrorOf(o); return m == null ? null : groupHolder(m);
  }
  public Scenario.Objective mirroredGroup(Scenario.Objective o) {
    if (!"clear".equals(o.kind) || o.side == null) return null;
    Set<Hex> hx = new HashSet<>(o.hexes);
    for (Scenario.Objective q : scenario.objectives) if (q != o && "group".equals(q.kind) && q.side == o.side.other() && new HashSet<>(q.hexes).equals(hx)) return q;
    return null;
  }
  /** Who holds a group-marked objective now (before the battle begins: the side it starts with), or null. */
  public Side groupHolder(Scenario.Objective o) {
    int i = scenario.objectives.indexOf(o);
    for (Side s : Side.values()) if (objHeld.containsKey(i + ":" + s.name())) return s;   // held now (a game converted from v4 counts as begun too)
    if (!battleBegun) { Map<String, Integer> v = heldView(); for (Side s : Side.values()) if (v.getOrDefault(i + ":" + s.name(), 0) > 0) return s; if (o.startHolder != null) return o.startHolder; for (Side s : Side.values()) if (scenario.objectivesAtStart && o.forSide(s) && objectiveValue(o, s, o.hexes.get(0)) > 0) return s; return null; }   // the set-up shows what is held at the start
    for (Side s : Side.values()) if (objHeld.containsKey(i + ":" + s.name())) return s;
    return null;
  }
  /**
   * The side holding the objective at hex h as the hex shows it: as objectiveHolder, leaving out group-marked objectives
   * (Mark, 20 Nov 2026: "stop recording when a location is held by a side if that status is irrelevant to the banner
   * status": the hex shows the occupancy that scores on it; the group's holding is on its own marker).
   */
  public Side objectiveHolderShown(Hex h) {
    if (!battleBegun) {
      for (Scenario.Objective o : scenario.objectives) {
        if (!o.hexes.contains(h) || o.permanent || groupMarked(o)) continue;
        if (o.startHolder != null && !perHex(o)) return o.startHolder;
        if (scenario.objectivesAtStart) for (Side s : Side.values()) if (o.forSide(s) && objectiveValue(o, s, perHex(o) ? h : o.hexes.get(0)) > 0) return s;
      }
      return null;
    }
    for (String k : objHeld.keySet()) {
      String[] p = k.split(":"); Scenario.Objective o = scenario.objectives.get(Integer.parseInt(p[0]));
      if (groupMarked(o)) continue;
      if (p.length > 2 ? Board.parse(p[2]).equals(h) : o.hexes.contains(h)) return Side.valueOf(p[1]);
    }
    return null;
  }
  /** Units of side s on these hexes. */
  public int unitsOn(Side s, Collection<Hex> hx) { return occupiedBy(s, hx); }
  /** GX02: whether an objective counts yet (Plancenoit and Frischermont only once the Prussians are on the field). */
  public boolean objectiveLive(Scenario.Objective o) { return !o.afterFlank || flankStage >= 1; }
  /** At the start of a side's turn: gain the objective banners whose conditions it meets. */
  /** Units of side s eliminated (not those that left the battlefield). */
  int unitsLost(Side s) { int n = 0; for (Piece x : pieces) if (x.side == s && x.type != null && x.gone && !x.exited) n++; return n; }
  /** elimwin: has side s eliminated enough enemy units of the arm (hexes it holds counting too, at its turn start)? */
  void elimWin(Side s, boolean turnStart) {
    for (Object[] e : scenario.elimWins) {
      if (e[0] != s || (e[5] != null && !option((String) e[5]))) continue;
      @SuppressWarnings("unchecked") Set<Types.Arm> arms = (Set<Types.Arm>) e[1]; int need = (Integer) e[2]; @SuppressWarnings("unchecked") List<Hex> hx = (List<Hex>) e[3];
      boolean noCos = (Boolean) e[4];
      int n = 0; for (Piece x : pieces) if (x.side == s.other() && x.type != null && x.gone && !x.exited && arms.contains(x.arm()) && !(noCos && x.type.is(Trait.COSSACK))) n++;
      if (turnStart) for (Hex h : hx) { Piece u = unitAt(h); if (u != null && u.side == s) n++; }
      if (n < need) continue;
      winner = s; phase = Phase.OVER; procs.clear(); endReason = "sudden-death";
      log("log.elimWin", s, n, need);
      decision = dec(Kind.GAME_OVER, null, "prompt.wins", s);
      return;
    }
  }
  /** A converted position: the temporary objectives side s holds now count already, as they did in the old game. */
  void objectivesAlreadyHeld(Side s) { objectivesAlreadyHeld(s, false); }
  void objectivesAlreadyHeld(Side s, boolean logged) {
    alreadyHeld(s, objHeld, (key, at) -> {
      if (!logged) return;
      String[] k = key.split(":"); objEver.add(k[0] + ":" + k[1]);
      log("log.holdsObjective", s, at, banners(s), bannersNeeded(s));
    });
  }
  /** The temporary objectives side s occupies now, put into held (each worth what it pays); then(key, hex) for each new one. */
  void alreadyHeld(Side s, Map<String, Integer> held, java.util.function.BiConsumer<String, Hex> then) {
    for (int i = 0; i < scenario.objectives.size(); i++) {
      Scenario.Objective o = scenario.objectives.get(i);
      if (!o.forSide(s) || o.permanent || o.win || o.kind.equals("fewer")) continue;
      for (Hex h : perHex(o) ? o.hexes : Collections.singletonList((Hex) null)) {
        int v = objectiveValue(o, s, h == null ? o.hexes.get(0) : h);
        String key = i + ":" + s.name() + (h == null ? "" : ":" + h);
        if (v > 0 && held.getOrDefault(key, 0) < v) { held.put(key, v); if (then != null) then.accept(key, h == null ? o.hexes.get(0) : h); }
      }
    }
  }
  /** New games (Mark, 9 Nov 2026): a temporary objective a side occupies when the battle begins is held from the start,
   *  not a banner still to come at its first turn. */
  static final String OBJ_HELD_START = "OBJ_HELD_START";
  void scoreObjectives(Side s) { scoreObjectives(s, false); }
  /** As above; now: only the objectives gained the moment their condition holds ("anytime": a formal Temporary or
   *  Permanent Victory Banner Objective Hex with no turn-start wording, SCEN_1214), after any action of either side. */
  void scoreObjectives(Side s, boolean now) {
    for (int i = 0; i < scenario.objectives.size(); i++) {
      Scenario.Objective o = scenario.objectives.get(i);
      if (now && (!o.anytime || o.kind.equals("fewer"))) continue;
      if (o.kind.equals("fewer")) { if (o.side != null && s == o.side.other() && (o.opt == null || option(o.opt))) SpecialRules.fewerCheck(this, i, o); continue; }   // BH09
      if (!o.forSide(s)) continue;
      for (Hex h : perHex(o) ? o.hexes : Collections.singletonList((Hex) null)) {
        String key = i + ":" + s.name() + (h == null ? "" : ":" + h);
        int v = objectiveValue(o, s, h == null ? o.hexes.get(0) : h);
        if (v <= 0) continue;
        if (o.win) {   // GX02 Breakthrough Victory: the battle is won at once
          winner = s; phase = Phase.OVER; procs.clear(); endReason = "sudden-death";
          log(o.kind.equals("more") ? "log.breakthroughVictory" : "log.suddenDeath", s, o.hexes.size());   // any other: a Sudden Death Victory (MD07, JH01)
          decision = dec(Kind.GAME_OVER, null, "prompt.wins", s);
          return;
        }
        if (h == null) {   // a banner held from the start passes to whoever gains the objective
          // the enemy's start banner may be on this objective (BOTH) or on its own line for the same hexes (GX01, GX02)
          for (int j = 0; j < scenario.objectives.size(); j++) {
            if (j != i && !scenario.objectives.get(j).hexes.equals(o.hexes)) continue;
            String theirs = j + ":" + s.other().name();
            if (objStart.remove(theirs)) { objHeld.remove(theirs); log("log.losesObjective", s.other(), o.hexes.get(0)); }
          }
          objStart.remove(key);
        }
        objEver.add(i + ":" + s.name());
        if (o.permanent) {
          if (objTaken.add(key)) { bannerHex = h == null ? o.hexes.get(0) : h; try { for (int k = 0; k < v; k++) gainBanner(s, Msg.of("why.objective", bannerHex)); } finally { bannerHex = null; } }
        } else if (objHeld.getOrDefault(key, 0) < v) {
          objHeld.put(key, v);
          log(now && o.kind.equals("flankclear") ? "log.flankClearGained" : "log.holdsObjective", s, h == null ? o.hexes.get(0) : h, banners(s), bannersNeeded(s));
        }
      }
    }
  }
  /** Temporary banners are lost as soon as their condition stops holding (a majority may also drop to its lower value). */
  void refreshObjectives() {
    Iterator<Map.Entry<String, Integer>> it = objHeld.entrySet().iterator();
    while (it.hasNext()) {
      Map.Entry<String, Integer> e = it.next(); String[] p = e.getKey().split(":");
      Scenario.Objective o = scenario.objectives.get(Integer.parseInt(p[0])); Side s = Side.valueOf(p[1]);
      if (o.kind.equals("fewer")) continue;   // BH09: checked at the enemy's turn start only
      if (objStart.contains(e.getKey()) && !(option(SCEN_1110) && o.kind.equals("clear")) && !o.kind.equals("noexit")) continue;   // a "clear" objective held from the start is temporary too (SCEN_1110)
      Hex h = p.length > 2 ? Board.parse(p[2]) : o.hexes.get(0);
      int v = objectiveValue(o, s, h);
      // moved off in its own movement phase: kept while another ordered unit may still move on (VB_REOCCUPY); the hex is
      // looked at again when movement ends
      if (v <= 0 && phase == Phase.MOVE && s == active() && option(VB_REOCCUPY) && !o.permanent && o.kind.equals("each") && unitAt(h) == null && reoccupyPossible(s)) continue;
      if (v <= 0) { it.remove(); objStart.remove(e.getKey()); log(o.kind.equals("flankclear") ? "log.flankClearLost" : "log.losesObjective", s, h); }   // BH02 (SCEN_1123B)
      else if (v < e.getValue()) e.setValue(v);
    }
  }
  /** An ordered unit of side s has still to move this phase (VB_REOCCUPY). */
  boolean reoccupyPossible(Side s) { for (Piece x : pieces) if (x.side == s && !x.gone && x.hex != null && x.ordered && !x.isLeader() && x.moved == 0) return true; return false; }
  void checkVictory() {
    if (phase == Phase.OVER) return;
    if (Community.nightHolds(this)) return;   // GX01 Community option: Night Withdrawal
    for (Side s : Side.values()) if (!scenario.noBanners.contains(s) && banners(s) >= bannersNeeded(s)) {   // TC01: the sides' numbers differ (SCEN_1118)
      winner = s; phase = Phase.OVER; procs.clear();
      endReason = banners.get(s) >= bannersNeeded(s) ? "banners" : "objective";   // temporary objective banners decided it
      log("log.winsWith", s, banners(s));
      decision = dec(Kind.GAME_OVER, null, "prompt.wins", s);
      return;
    }
  }

  void eliminate(Piece p, Side by, String how) {
    p.gone = true; Hex was = p.hex; p.hex = null;
    if (p.inSquare()) { returnSquareCard(p); }
    String[] tb = by == null || p.tag == null || !option(SCEN_1113) ? null : scenario.tagBanners.get(by);
    if (tb != null && tb[0].equals(p.tag)) {   // R216: one banner for every two of the named command's units, none for each
      int per = Integer.parseInt(tb[1]), n = 0;
      for (Piece x : pieces) if (x.side == p.side && x.gone && !x.exited && tb[0].equals(x.tag)) n++;
      log("log.tagEliminated", Msg.p(p), n, per);
      if (n % per == 0) { bannerPiece = p; try { gainBanner(by, new Msg("why.tagEliminated", n)); } finally { bannerPiece = null; } }
    }
    else if (p.type != null && p.type.is(Trait.COSSACK)) log("log.cossackNoBanner", Msg.p(p));
    else if (by != null && scenario.noBanners.contains(by)) { }   // PF06: this side gains no banners for eliminations
    else if (!p.noBanner && !(scenario.blockBanners && !p.isLeader())) {   // M501: units were paid block by block
      int worth = 1;
      if (scenario.elimSide == by && p.type != null && p.arm() == scenario.elimArm) {   // e.g. B012: the first 1 banner, each later one 2
        int before = 0; for (Piece x : pieces) if (x != p && x.side == p.side && x.gone && !x.exited && !x.noBanner && x.type != null && x.arm() == scenario.elimArm) before++;
        worth = before == 0 ? scenario.elimFirst : scenario.elimThen;
      }
      if (p.type == null && scenario.leaderBanners.containsKey(by)) worth = scenario.leaderBanners.get(by);   // e.g. P404: 2 for each Prussian leader
      worth = SpecialRules.elimWorth(this, p, by, was, worth);   // JM02 the Imperial Guard, GG04 the left bank (SCEN_1123B)
      bannerPiece = p;
      try { for (int i = 0; i < worth && phase != Phase.OVER; i++) gainBanner(by, new Msg("why." + how, Msg.p(p))); } finally { bannerPiece = null; }
    }
    unitRulesAfterLoss(p);
    SpecialRules.lineCounter(this, p, by, how);   // PF08: Line Counterattack (SCEN_1123B)
    if (p.isLeader() && it != null && phase != Phase.OVER) Inspired.eliminated(this, p, by);   // The Emperor, Old Nosey
    if (p.isLeader()) Community.leaderLost(this, p); else Community.gardeRecule(this, p, true);   // The Grumblers
    if (p.isLeader()) Community.honorRemoved(this, p, was); else Community.lastReserve(this, p, by);   // GX01 Community options: Barclay; the Emperor's Last Reserve
    if (was != null) refreshObjectives();
    if (by != null && phase != Phase.OVER) elimWin(by, false);
    String lw = by == null ? null : scenario.leaderWin.get(by);
    if (lw != null && p.isLeader() && lw.equals(p.name) && phase != Phase.OVER) {   // PF06: Moore falls, the French win at once
      winner = by; phase = Phase.OVER; procs.clear(); endReason = "sudden-death";
      log("log.leaderWin", by, Msg.p(p));
      decision = dec(Kind.GAME_OVER, null, "prompt.wins", by);
    }
  }
  /** Scenario unit rules, e.g. Bailen: when 2 French Swiss units are eliminated the rest leave the field (no banners). */
  void unitRulesAfterLoss(Piece p) {
    for (String[] r : scenario.unitRules) {
      if (!r[0].equals("swiss") || p.type == null || !p.type.code.equals("SW") || p.side != Side.valueOf(r[1])) continue;
      int lost = 0; for (Piece x : pieces) if (x.side == p.side && x.type != null && x.type.code.equals("SW") && x.gone && !x.noBanner) lost++;
      if (lost == Integer.parseInt(r[2])) for (Piece x : pieces) if (x.side == p.side && x.type != null && x.type.code.equals("SW") && !x.gone) {
        x.noBanner = true; x.gone = true; Hex h = x.hex; x.hex = null;
        if (x.inSquare()) returnSquareCard(x);
        log("log.swissDesert", Msg.p(x));
        Piece l = leaderAt(h); if (l != null && l.side == x.side && unitAt(h) == null) { /* the Leader stays, now alone */ }
      }
    }
  }
  /** A square slot with no card and no square counter in use (Hasty Square places a counter without a card); -1 if none. */
  int freeSquareSlot(Side s) {
    Card[] tr = squareTrack.get(s); int places = squarePlaces(s);
    if (option(SQ_SPARE) && trackSquares(s) >= places) return -1;   // a shrunken track (Medellín) may still hold squares past its end
    for (int i = 0; i < places; i++) {
      if (tr[i] != null) continue;
      boolean used = false; for (Piece p : pieces) if (p.side == s && !p.gone && p.squareSlot == i + 1) used = true;
      if (!used) return i;
    }
    return -1;
  }
  /** The track place the side's next square by a Command card takes, or -1 (for the UI). */
  public int nextSquarePlace(Side s) { return freeSquareSlot(s); }
  /** Units in square on the side's Square Track (its card there, or lost to Medellín's hand loss). */
  int trackSquares(Side s) {
    int n = 0; Card[] tr = squareTrack.get(s);
    for (int i = 0; i < tr.length; i++) { boolean used = tr[i] != null; for (Piece p : pieces) if (p.side == s && !p.gone && p.squareSlot == i + 1) used = true; if (used) n++; }
    return n;
  }
  /** Places on the side's Square Track now. SQ_SPARE: a squaremax caps it, and with handloss it is one fewer than the
   *  hand as the hand shrinks (Medellín: 4, then down to 2). Otherwise the whole track. */
  public int squarePlaces(Side s) {
    int n = squareTrack.get(s).length;
    if (!option(SQ_SPARE)) return n;
    Integer max = scenario.squareMax.get(s); if (max != null) n = Math.min(n, max);
    int[] hl = scenario.handLoss.get(s);
    if (hl != null) {
      int hand = Solo.cdg(this) ? solo.level(this, s) : scenario.cards.get(s) - handLost.getOrDefault(s, 0);
      n = Math.min(n, Math.max(hl[1], hand) - 1);
    }
    return Math.max(0, n);
  }
  /** Square markers a side has: 1-4, and 5-6 in Epic and Grand Battles (or as many as its track has places). */
  int squareMarkers(Side s) { return Math.max(squareTrack.get(s).length, scenario.cols >= 20 ? 6 : 4); }
  /** SQ_SPARE: the number shown on a Hasty Square's marker: the first numbered marker past the track's places not on a
   *  unit, else 0 (a blank marker). Never a place on the track, never a limit (Mark, 19 Dec 2026). */
  int spareSquareMarker(Side s) {
    int places = squarePlaces(s), m = squareMarkers(s);
    Set<Integer> used = new HashSet<>();
    for (Piece p : pieces) if (p.side == s && !p.gone) { if (p.squareSlot > 0 && p.squareSlot < 100) used.add(p.squareSlot); else if (hastyMarker(p)) used.add(p.squareSlot - HASTY_MARKER); }
    for (int k = places + 1; k <= m; k++) if (!used.contains(k)) return k;
    return 0;
  }

  /** Building, walled garden or walled farm hexes (Garrison). */
  boolean garrisonTerrain(Hex h) {
    Terrain t = board.tile(h);
    return t == Terrain.TOWN || t == Terrain.WINDMILL || t == Terrain.CHURCH || t == Terrain.WALLED_FARM || t == Terrain.WALLED_GARDEN || t == Terrain.CASTLE;
  }
  /** The unit that just moved out of a building may leave a 1-block Garrison there (from the blocks not deployed). */
  static final class GarrisonProc implements Proc {
    final int pid; final Hex hex; boolean done;
    GarrisonProc(int pid, Hex hex) { this.pid = pid; this.hex = hex; }
    @Override public Decision run(Game g) {
      if (done || g.unitAt(hex) != null) return null;
      Decision d = g.dec(Kind.RESPOND, g.piece(pid).side, "prompt.garrison", Msg.p(g.piece(pid)));
      d.options.add("NONE"); d.options.add("GARRISON"); d.hexes.add(hex); d.pieces.add(pid);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND) return false;
      if ("GARRISON".equals(a.arg(0))) {
        Piece u = g.piece(pid);
        int id = 1; for (Piece q : g.pieces) id = Math.max(id, q.id + 1);
        Piece gar = new Piece(id, u.side, u.nation, Types.garrison(u.nation), null, hex);
        gar.noBanner = true; gar.moveDone = true;
        g.pieces.add(gar);
        g.log("log.garrisonLeft", Msg.p(u), hex);
        g.refreshObjectives();
      } else if (!"NONE".equals(a.arg(0))) return false;
      done = true; return true;
    }
    @Override public Proc rebind(Game g) { GarrisonProc c = new GarrisonProc(pid, hex); c.done = done; return c; }
  }

  void returnSquareCard(Piece p) {
    if (p.squareSlot >= 100) { p.squareSlot = 0; return; }   // Battalion Mass counter: no card
    int slot = p.squareSlot - 1; Card[] tr = squareTrack.get(p.side); Card c = tr[slot]; tr[slot] = null; p.squareSlot = 0;
    if (Solo.cdg(this)) { solo.squareBack(this, p.side, c); return; }   // CDG: the card refills the next empty slot
    if (c != null) { if (GrandBattle.on(this) || TwoBoards.four(this)) GrandBattle.returnSquare(this, p.side, slot, c); else hands.get(p.side).add(c); }
  }

  // ------------------------------------------------------------------ descriptions (no hex coordinates in game text)

  /** English place plus sections (see {@link Text#describe}). */
  public String describe(Hex h) { return Text.EN.describe(this, h); }
  /** English place only (terrain or name), without sections. */
  public String place(Hex h) { return Text.EN.place(this, h); }

  // ------------------------------------------------------------------ procedures

  /** A resumable rules procedure (combat, retreat, leader retreat...). */
  interface Proc {
    /** Advance; return a Decision when input is needed, or null when finished. */
    Decision run(Game g);
    /** Accept input for the current decision; return false if it is not valid. */
    boolean accept(Game g, Action a);
    /** Re-target a procedure at another Game instance (after restore). */
    default Proc rebind(Game g) { return this; }
  }
  void push(Proc p) { procs.push(p); }
  /** HOLD_END: the turn's fights are over; its player ends it (RESPOND END_TURN), and only then is the card drawn. */
  static final class HoldEndProc implements Proc {
    boolean done;
    @Override public Decision run(Game g) {
      if (done) return null;
      Decision d = g.dec(Kind.RESPOND, g.active, g.option(HOLD_END) ? "prompt.endTurnHold" : "prompt.endTurnConfirm", g.active);
      d.options.add("END_TURN");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND || !"END_TURN".equals(a.arg(0))) return false;
      done = true; g.endHeld = true;
      g.endTurn();
      return true;
    }
  }
  Action currentAction() { return current; }
}

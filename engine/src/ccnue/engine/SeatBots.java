// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Flank;
import ccnue.engine.Board.Hex;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.Arm;
import ccue.engine.Side;
import java.util.*;
import java.util.concurrent.*;

/**
 * Bots that play a multiplayer game the way its players do (6 or 8 players, Epic and Grand Battles): one bot for each seat
 * of each side, the Commander in Chief and the section (Corps) Commanders, each with its own {@link HeuristicBot}.
 * Stage 1 of the seat bots (the module's computer side in games of 6 or 8 players, {@link #stepActions}):
 * <ul>
 * <li>A decision goes to the seat the engine names ({@link Game#seatNow()}). The Commander in Chief plays the Command
 *     cards, hands them out (a Tactic card to the commander whose section it would do most in) and answers for his side
 *     when it is not on turn.</li>
 * <li>Movement and battles, where every commander acts at once with his own units: each section bot proposes its next
 *     move or battle for the units in its own section, all of them thinking at the same time (one thread each, on copies
 *     of the game), and the proposals are made in turn, Left, Centre, Right. One made stale by another commander's move
 *     is dropped and that commander thinks again. The phase ends when every commander is done.</li>
 * <li>A Tactician card held by a seat is played by that seat's bot only.</li>
 * <li>Dispatches (when on): during the opposing side's turn the Commander in Chief prepares one Dispatch for each Corps
 *     Commander who has none on its way, chosen from the balance of blocks in his section (attack where stronger, hold
 *     where weaker, the Battlefield Council now and then where much weaker), with a note: the enemy hex nearest his
 *     units and the arm to use. Section bots read what they receive; they do not act on it yet (stage 2).</li>
 * </ul>
 * The thread count changes only the speed: proposals are always worked out on copies and made in a fixed order, so a
 * game plays out the same with one thread or several.
 */
public final class SeatBots implements AutoCloseable {
  /** What the seats did in the games played so far. */
  public static final class Stats {
    public final Map<String, Integer> bySeat = new TreeMap<>();
    public int proposals, stale, rounds, dspPrepared, dspRead, councils, tacBySeat, assigns, refused;
    public final Map<String, Integer> dspCards = new TreeMap<>();
  }
  public final Stats stats = new Stats();
  private final long seed; private final int threads; private final ExecutorService pool;
  private final Map<String, HeuristicBot> bots = new HashMap<>(); private final Map<String, Random> rnd = new HashMap<>();
  private final Deque<Prop> queue = new ArrayDeque<>(); private final Set<String> done = new HashSet<>();
  private final Map<String, Integer> refusals = new HashMap<>(); private String phaseKey = "";
  private final Set<String> planned = new HashSet<>(); private final Map<String, Integer> read = new HashMap<>();
  private boolean warmed;

  private static final class Prop { final String seat; final Action a; Prop(String s, Action a) { seat = s; this.a = a; } }

  /** The side these bots play, or null for both (SeatSoak): only its Dispatches are prepared. */
  public Side only;
  /**
   * The solo role (Mark, 18 Dec 2026: "A solo mode player adopts one role, and the rest of his side may coordinate with
   * each other"): the seats of {@link #only} that a person plays. The bots play the side's other seats and leave these
   * alone: a decision of one of them, and the person's own units in movement and battles, wait for the person.
   */
  public final Set<String> leave = new HashSet<>();
  /** The last step found nothing for the bots to do: the decision waits for the person ({@link #leave}). */
  public boolean waiting;
  boolean person(Side side, String seat) { return side == only && leave.contains(seat); }

  public SeatBots(long seed, int threads) {
    this.seed = seed; this.threads = Math.max(1, threads);
    pool = this.threads > 1 ? Executors.newFixedThreadPool(this.threads, r -> { Thread t = new Thread(r, "seat-bot"); t.setDaemon(true); return t; }) : null;
  }
  @Override public void close() { if (pool != null) pool.shutdownNow(); }

  HeuristicBot bot(Side s, String seat) { return bots.computeIfAbsent(s + ":" + seat, k -> new HeuristicBot()); }
  Random rnd(Side s, String seat) { return rnd.computeIfAbsent(s + ":" + seat, k -> new Random(seed * 1_000_003L + k.hashCode())); }
  void count(Side s, String seat) { stats.bySeat.merge(s + ":" + seat, 1, Integer::sum); }

  /** Plays one step: any Dispatches due, then the decision in hand. */
  public void step(Game g) {
    if (g.phase() == Game.Phase.OVER) return;
    if (!warmed) { LookaheadBot.warm(g); warmed = true; }
    dispatches(g);
    readDispatches(g);
    Decision d = g.decision(); Side side = d.side == null ? g.active() : d.side;
    String seat = g.seatNow(); waiting = false;
    if (person(side, seat)) { waiting = true; return; }
    if ("ANY".equals(seat) && (d.kind == Kind.MOVE || d.kind == Kind.COMBAT)) { together(g, d, side); return; }
    if ("ANY".equals(seat) && d.kind == Kind.RESPOND) { respondBySeat(g, d, side); return; }
    if ("ANY".equals(seat)) seat = "CIC";
    if (d.kind == Kind.ASSIGN && g.players() >= 6 && !d.options.isEmpty()) { apply(g, side, "CIC", new Action(Action.Type.ASSIGN, assign(g, d, side))); stats.assigns++; return; }
    HeuristicBot b = bot(side, seat); Random r = rnd(side, seat);
    Action a = b.choose(g, r);
    apply(g, side, seat, a == null ? RandomPlayer.choose(g, r) : a);
  }
  /**
   * One step, as the actions it made (the module: the computer's side in a game of 6 or 8 players, each commander its
   * own bot, Mark 18 Dec 2026). Played on a copy of the game; the caller applies them to the game in the same order.
   */
  public List<Action> stepActions(Game g) {
    int h = g.historySize(); step(g);
    List<String> all = g.encodedHistory(); List<Action> out = new ArrayList<>();
    for (int i = h; i < all.size(); i++) out.add(Action.decode(all.get(i)));
    return out;
  }
  /**
   * One bot for a whole side in a game where each seat plays its own Tactician cards (6 or 8 players): its answer names the
   * card without the seat ("TAC:SHORT_SUPPLY:43"), and is given to the seat that holds it ("TAC:SHORT_SUPPLY:43@R").
   */
  public static Action withSeat(Decision d, Action a) {
    if (a == null || a.type != Action.Type.RESPOND || d == null || a.args.isEmpty() || d.options.contains(a.arg(0))) return a;
    for (String o : d.options) if (o.startsWith(a.arg(0) + "@")) return new Action(Action.Type.RESPOND, o);
    return a;
  }
  private void apply(Game g, Side side, String seat, Action a) {
    count(side, seat);
    try { g.apply(a); }
    catch (RuntimeException e) { stats.refused++; g.apply(RandomPlayer.choose(g, rnd(side, seat))); }
  }

  // ---------------------------------------------------------------- movement and battles: every commander at once

  private void together(Game g, Decision d, Side side) {
    String key = side + ":" + g.turn() + ":" + g.epicIdx + ":" + d.kind;
    if (!key.equals(phaseKey)) { phaseKey = key; queue.clear(); done.clear(); refusals.clear(); }
    Map<String, List<Integer>> mine = new LinkedHashMap<>();
    for (String s : g.seats(side)) if (!person(side, s)) mine.put(s, new ArrayList<>());
    boolean theirs = false;   // the person has units of his own to move or battle with: he ends the phase
    for (int id : d.pieces) { String x = g.seatOfPiece(g.piece(id)); if (person(side, x)) theirs = true; else mine.computeIfAbsent(x, k -> new ArrayList<>()).add(id); }
    for (Map.Entry<String, List<Integer>> e : mine.entrySet()) if (e.getValue().isEmpty()) done.add(e.getKey());
    if (queue.isEmpty()) {
      List<String> thinking = new ArrayList<>(); for (String s : mine.keySet()) if (!done.contains(s)) thinking.add(s);
      if (thinking.isEmpty()) { if (theirs) waiting = true; else finish(g, d, side); return; }
      stats.rounds++;
      List<Action> props = propose(g, d, side, thinking, mine);
      for (int i = 0; i < thinking.size(); i++) {
        Action a = props.get(i);
        if (a == null || a.type == Action.Type.MOVES_DONE || a.type == Action.Type.COMBAT_DONE) done.add(thinking.get(i));
        else { queue.add(new Prop(thinking.get(i), a)); stats.proposals++; }
      }
      if (queue.isEmpty()) { if (theirs) waiting = true; else finish(g, d, side); return; }
    }
    Prop p = queue.poll();
    count(side, p.seat);
    try { g.apply(p.a); }
    catch (RuntimeException e) {
      stats.stale++;
      if (p.a.type == Action.Type.MOVE) try { bot(side, p.seat).forget(Integer.parseInt(p.a.arg(0))); } catch (RuntimeException x) { }
      if (refusals.merge(p.seat, 1, Integer::sum) > 3) done.add(p.seat);
    }
  }
  private void finish(Game g, Decision d, Side side) {
    count(side, "CIC");
    g.apply(new Action(d.kind == Kind.MOVE ? Action.Type.MOVES_DONE : Action.Type.COMBAT_DONE));
  }
  /** Each thinking commander's next move or battle for his own units, worked out on copies of the game, all at once. */
  private List<Action> propose(Game g, Decision d, Side side, List<String> thinking, Map<String, List<Integer>> mine) {
    boolean copies = GameCopy.copyable(g);
    List<Callable<Action>> jobs = new ArrayList<>();
    for (String s : thinking) {
      Decision f = filtered(d, mine.get(s), null);
      Game view = copies ? GameCopy.copy(g, new Random(0)) : g;
      HeuristicBot b = bot(side, s); Random r = rnd(side, s);
      jobs.add(() -> { try { return b.pick(view, f, r); } catch (RuntimeException e) { return null; } });
    }
    List<Action> out = new ArrayList<>();
    if (pool != null && copies && jobs.size() > 1) {
      try { for (Future<Action> f : pool.invokeAll(jobs)) out.add(f.get()); }
      catch (InterruptedException | ExecutionException e) { throw new IllegalStateException(e); }
    } else for (Callable<Action> j : jobs) try { out.add(j.call()); } catch (Exception e) { out.add(null); }
    return out;
  }
  static Decision filtered(Decision d, List<Integer> pieces, List<String> options) {
    Decision f = new Decision(d.kind, d.side, d.msg, d.prompt);
    if (pieces != null) f.pieces.addAll(pieces); else f.pieces.addAll(d.pieces);
    if (options != null) f.options.addAll(options); else f.options.addAll(d.options);
    f.hexes.addAll(d.hexes); f.cards.addAll(d.cards); f.max = d.max; f.canDecline = d.canDecline;
    return f;
  }

  // ---------------------------------------------------------------- a seat's own Tactician cards

  private void respondBySeat(Game g, Decision d, Side side) {
    List<String> plain = new ArrayList<>(); for (String o : d.options) if (!o.contains("@")) plain.add(o);
    boolean stake = person(side, "CIC") && !plain.isEmpty();   // the person may play a card of his own, or answers for the side
    for (String seat : g.seats(side)) {
      if (person(side, seat)) { for (String o : d.options) if (o.endsWith("@" + seat)) stake = true; continue; }
      List<String> own = new ArrayList<>(plain); boolean any = false;
      for (String o : d.options) if (o.endsWith("@" + seat)) { own.add(o); any = true; }
      if (!any) continue;
      Action a = null; try { a = bot(side, seat).pick(g, filtered(d, null, own), rnd(side, seat)); } catch (RuntimeException e) { }
      if (a != null && a.args.size() > 0 && a.arg(0).endsWith("@" + seat)) { stats.tacBySeat++; apply(g, side, seat, a); return; }
    }
    if (stake) { waiting = true; return; }   // none of the bots plays one: the person answers
    Action a = null;
    if (!plain.isEmpty()) try { a = bot(side, "CIC").pick(g, filtered(d, null, plain), rnd(side, "CIC")); } catch (RuntimeException e) { }
    if (a == null) a = new Action(Action.Type.RESPOND, plain.isEmpty() ? d.options.get(0) : plain.get(0));
    apply(g, side, "CIC", a);
  }

  // ---------------------------------------------------------------- the Commander in Chief: handing out the cards

  /** The split of the two cards that puts each Tactic card where it would do most. */
  String assign(Game g, Decision d, Side side) {
    HeuristicBot cic = bot(side, "CIC"); String best = d.options.get(0); double bv = -1;
    for (String o : d.options) {
      String[] seats = o.split(","); double v = 0;
      for (int i = 0; i < seats.length && i < d.cards.size(); i++) {
        Card c = d.cards.get(i); Flank f = Epic.sectionOfSeat(g, seats[i]);
        if (f != null && !c.section && c.takeCommandFlank() == null) v += cic.sectionValue(g, side, f, 3);
      }
      if (v > bv + 1e-9) { bv = v; best = o; }
    }
    return best;
  }

  // ---------------------------------------------------------------- Dispatches

  private void dispatches(Game g) {
    if (!Dispatches.on(g)) return;
    for (Side s : Side.values()) {
      if (only != null && s != only) continue;
      if (person(s, "CIC")) continue;   // the person is the Commander in Chief: he writes them
      if (!Dispatches.mayPrepare(g, s)) continue;
      if (!planned.add(s + ":" + g.turn())) continue;
      for (String seat : Dispatches.recipients(g)) {
        if (Dispatches.councilInPlay(g, s)) break;
        boolean pending = false;
        for (Dispatches.D x : Dispatches.live(g, s)) if (x.to.equals(seat) && !x.received()) pending = true;
        if (pending) continue;
        Flank f = Dispatches.sectionOf(g, seat); if (f == null) continue;
        Dispatches.Card c = choose(g, s, f, seat);
        if (c == null) continue;
        String note = person(s, seat) ? (c == Dispatches.Card.SPECIAL_ORDERS ? "Hold at all costs" : (mainArm(g, s, f).equals("all arms") ? "Lead with all arms" : "Lead with your " + mainArm(g, s, f)))   // to a person: no hex names in player text
            : c == Dispatches.Card.SPECIAL_ORDERS ? "Hold " + nearestEnemy(g, s, f) + " at all costs" : nearestEnemy(g, s, f) + " — " + mainArm(g, s, f);
        try {
          g.apply(new Action(Action.Type.SETTING, s.name(), "DSP_PREP", seat, c.name(), Dispatches.clean(note)));
          stats.dspPrepared++; stats.dspCards.merge(c.name(), 1, Integer::sum);
          if (c == Dispatches.Card.BATTLEFIELD_COUNCIL) stats.councils++;
        } catch (RuntimeException e) { stats.refused++; }
      }
    }
  }
  private void readDispatches(Game g) {
    if (!Dispatches.on(g)) return;
    for (Side s : Side.values()) for (String seat : Dispatches.recipients(g)) {
      Dispatches.D r = Dispatches.received(g, s, seat);
      if (r != null && !Integer.valueOf(r.id).equals(read.put(s + ":" + seat, r.id))) stats.dspRead++;
    }
  }
  /** The Dispatch for a section: from the balance of blocks there (ours against theirs). */
  Dispatches.Card choose(Game g, Side s, Flank f, String seat) {
    int ours = blocks(g, s, f, s), theirs = blocks(g, s, f, s.other());
    double ratio = (ours + 1.0) / (theirs + 1.0);
    Random r = rnd(s, "CIC");
    List<Dispatches.Card> want = new ArrayList<>();
    if (ratio < 0.7 && g.hand(s).size() >= 3 && r.nextInt(3) == 0) want.add(Dispatches.Card.BATTLEFIELD_COUNCIL);
    if (r.nextInt(6) == 0) want.add(Dispatches.Card.SPECIAL_ORDERS);
    if (ratio >= 1.4) Collections.addAll(want, Dispatches.Card.ENGAGE, Dispatches.Card.GENERAL_ADVANCE, Dispatches.Card.BREAKTHROUGH);
    else if (ratio >= 1.0) Collections.addAll(want, Dispatches.Card.PIN, Dispatches.Card.SKIRMISH, Dispatches.Card.PREPARE_TO_FIRE, Dispatches.Card.INITIATIVE);
    else if (ratio >= 0.7) { want.add(Dispatches.Card.HOLD); want.add(towardWeaker(g, s, f)); Collections.addAll(want, Dispatches.Card.CONSOLIDATE, Dispatches.Card.PIVOT_LEFT, Dispatches.Card.PIVOT_RIGHT); }
    else Collections.addAll(want, Dispatches.Card.REFUSE, Dispatches.Card.RETIRE, Dispatches.Card.RESERVE, Dispatches.Card.HOLD);
    for (Dispatches.Card c : want) if (c != null && Dispatches.available(g, s, c) > 0) return c;
    return null;
  }
  /** Support the neighbouring section that is weaker (Support Left / Right), or null for none. */
  Dispatches.Card towardWeaker(Game g, Side s, Flank f) {
    int i = Dispatches.index(f); double worst = 9; Dispatches.Card c = null;
    for (int j : new int[] { i - 1, i + 1 }) {
      if (j < 0 || j > 2) continue; Flank n = Dispatches.ORDER[j];
      double ratio = (blocks(g, s, n, s) + 1.0) / (blocks(g, s, n, s.other()) + 1.0);
      if (ratio < worst) { worst = ratio; c = j < i ? Dispatches.Card.SUPPORT_LEFT : Dispatches.Card.SUPPORT_RIGHT; }
    }
    return c;
  }
  /** Blocks of a side's units in a section (as the viewing side names its sections). */
  static int blocks(Game g, Side view, Flank f, Side whose) {
    int n = 0; for (Piece p : g.own(whose)) if (!p.isLeader() && p.hex != null && g.board.flanks(p.hex, view).contains(f)) n += p.blocks; return n;
  }
  static String nearestEnemy(Game g, Side s, Flank f) {
    Hex b = null; int bd = 99;
    for (Piece e : g.own(s.other())) {
      if (e.isLeader() || e.hex == null || !g.board.flanks(e.hex, s).contains(f)) continue;
      for (Piece p : g.own(s)) if (!p.isLeader() && p.hex != null && g.board.flanks(p.hex, s).contains(f)) { int dd = Board.distance(p.hex, e.hex); if (dd < bd) { bd = dd; b = e.hex; } }
    }
    return b == null ? "the section" : b.toString();
  }
  static String mainArm(Game g, Side s, Flank f) {
    EnumMap<Arm, Integer> n = new EnumMap<>(Arm.class);
    for (Piece p : g.own(s)) if (!p.isLeader() && p.hex != null && g.board.flanks(p.hex, s).contains(f)) n.merge(p.arm(), p.blocks, Integer::sum);
    Arm b = null; for (Map.Entry<Arm, Integer> e : n.entrySet()) if (b == null || e.getValue() > n.get(b)) b = e.getKey();
    return b == null ? "all arms" : b.name().toLowerCase(Locale.ROOT);
  }
}

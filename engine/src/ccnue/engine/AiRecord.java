package ccnue.engine;

import ccue.ai.Bot;
import ccue.ai.Coaching;
import ccue.engine.Side;
import java.util.*;

/**
 * A CCN game record as core's training tools read it ({@code ccue.ai.Record}; cc-ue-core docs/training-mode.md): the
 * scenario and the encoded history (as a log or save holds them), replayed with the recorded randomness. The computer's
 * side and level come from the game option {@code AI:<side>:<level>} in the first action; its Random for each decision
 * was {@code Coaching.botRandom(gameKey(history), history size)}, so its choices and reasons replay exactly. Players'
 * comments are {@code SETTING|<side>|AI_NOTE|…} actions.
 */
public final class AiRecord implements ccue.ai.Record<Game, Action> {
  final Scenario scenario; final List<String> encoded; final Side cpu; final String level; final int trees;

  public AiRecord(Scenario scenario, List<String> encoded) {
    this.scenario = scenario; this.encoded = new ArrayList<>(encoded);
    String[] ai = aiOption(encoded); Side s = null;
    try { s = ai == null ? null : Side.valueOf(ai[1]); } catch (RuntimeException e) { /* not a side */ }
    cpu = s; level = ai == null ? "" : ai[2]; trees = treesOf(ai);
  }
  /**
   * BernaBot's tree count from {@code AI:<side>:<level>:<version>:<seat player>:<trees>} (the fifth field is core's
   * {@code ccue.seat.SeatPlayers} player, empty here); {@link #TREES} for games set up before it was recorded (11 Dec 2026).
   */
  public static int treesOf(String[] ai) {
    try { return ai != null && ai.length >= 6 ? Math.max(1, Math.min(MAX_TREES, Integer.parseInt(ai[5]))) : TREES; } catch (NumberFormatException e) { return TREES; }
  }
  /** BernaBot's tree count in this record (recorded when the game was set up, so it replays the same on any machine). */
  public int trees() { return trees; }
  /** The record with only its first n actions (the position before action n). */
  public AiRecord upTo(int n) { return new AiRecord(scenario, encoded.subList(0, Math.min(n, encoded.size()))); }

  /** Fixed for a game: its first action as recorded (it carries the game's options and seed). */
  public static String gameKey(List<String> history) { return history.isEmpty() ? "" : history.get(0); }
  /** {@code AI:<side>:<level>} from the first action, split, or null. */
  static String[] aiOption(List<String> history) {
    if (history.isEmpty()) return null;
    for (String o : Action.decode(history.get(0)).args) if (o.startsWith("AI:")) { String[] f = o.split(":"); if (f.length >= 3) return f; }
    return null;
  }
  /** STANDARD, STRONGER (games set up before 11 Dec 2026) or BERNABOT ("" when there is no computer opponent). */
  public String level() { return level; }

  /** The computer opponent of a level, as a core bot. */
  public static Bot<Game, Action> bot(String level) { return bot(level, TREES); }
  /** The computer opponent of a level; BernaBot with {@code trees} trees. */
  public static Bot<Game, Action> bot(String level, int trees) {
    if ("BERNABOT".equals(level)) return bernabot(1, trees);
    if ("STRONGER".equals(level)) { LookaheadBot b = LookaheadBot.stronger(); return   // as the module plays it (15 Nov 2026)
      new Bot<Game, Action>() { public Action choose(Game g, Random r) { return b.choose(g, r); } public String reason() { return b.reason(); } }; }
    TurnPlanner b = new TurnPlanner(); return new Bot<Game, Action>() { public Action choose(Game g, Random r) { return b.choose(g, r); } public String reason() { return b.reason(); } };
  }

  /**
   * Bernabot, the one computer opponent (Mark, 11 Dec 2026): the tree search ({@link Ismcts}) on the Stronger level, as
   * {@code trees} root-parallel trees run on {@code threads} threads (the same answer on any number of threads, so records replay).
   */
  public static Bot<Game, Action> bernabot(int threads, int trees) {
    Ismcts b = new Ismcts(); b.trees = Math.max(1, trees); b.threads = Math.max(1, threads);
    // the iterations are shared out among the trees, so each tree gets the same: more trees, more search in the same time
    b.iters = ITERS_PER_TREE * b.trees; b.epicIters = EPIC_ITERS_PER_TREE * b.trees; return b;
  }
  /** Each tree's iterations: 3 trees make the measured 600 (Epic 300). */
  public static final int ITERS_PER_TREE = 200, EPIC_ITERS_PER_TREE = 100;
  /** Trees for games recorded without a count. */
  public static final int TREES = 3;
  /** At most this many trees. */
  public static final int MAX_TREES = 8;
  /**
   * More cores, deeper search (Mark, 11 Dec 2026): one tree per spare core (one core is left for the display), at least
   * {@link #TREES} and at most {@link #MAX_TREES}. Chosen when the game is set up and recorded in its AI option.
   */
  public static int treesFor(int cores) { return Math.max(TREES, Math.min(MAX_TREES, cores - 1)); }
  /** Threads to run the trees on: one per spare core, at least 2, never more than the trees. */
  public static int threadsFor(int cores, int trees) { return Math.max(1, Math.min(trees, Math.max(2, cores - 1))); }

  @Override public Game fresh() { return new Game(scenario, new Random(0)); }
  /** Decoded afresh on every call: a replay consumes an action's recorded randomness. */
  @Override public List<Action> actions() { List<Action> l = new ArrayList<>(); for (String e : encoded) l.add(Action.decode(e)); return l; }
  @Override public String encode(Action a) { return a.core(); }
  @Override public Coaching.Note note(Action a) {
    return a.type == Action.Type.SETTING && Coaching.KIND.equals(a.arg(1)) ? Coaching.parse(a.args.subList(1, a.args.size())) : null;
  }
  @Override public Side computerSide() { return cpu; }
  @Override public String gameKey() { return gameKey(encoded); }

  @Override public Side toAct(Game g) { Decision d = g.decision(); return g.phase() == Game.Phase.OVER || d == null ? null : d.side; }
  @Override public boolean over(Game g) { return g.phase() == Game.Phase.OVER; }
  @Override public Side winner(Game g) { return g.winner(); }
  @Override public int turn(Game g) { return g.turn(); }
  @Override public int historySize(Game g) { return g.historySize(); }
  @Override public String decisionKey(Game g) { return String.valueOf(g.decision()); }
  /** (#282) A decision taken while its side is in Manual is marked "MANUAL " in the training data: not the rules' play. */
  @Override public String decisionKind(Game g) { Decision d = g.decision(); return d == null ? "" : (g.manual(d.side) ? "MANUAL " : "") + d.kind + (d.msg == null ? "" : " " + d.msg.key); }
  /** Replays a recorded action (its own randomness). */
  @Override public void apply(Game g, Action a) { g.applyRecorded(a); }
  @Override public Action random(Game g, Random r) { return RandomPlayer.choose(g, r); }
  @Override public boolean replaysIdentically(Game g) { return Game.replay(g.scenario, g.encodedHistory()).log().equals(g.log()); }
}

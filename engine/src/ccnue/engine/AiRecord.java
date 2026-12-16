// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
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
  final Scenario scenario; final List<String> encoded; final Side cpu; final String level;

  public AiRecord(Scenario scenario, List<String> encoded) {
    this.scenario = scenario; this.encoded = new ArrayList<>(encoded);
    String[] ai = aiOption(encoded); Side s = null;
    try { s = ai == null ? null : Side.valueOf(ai[1]); } catch (RuntimeException e) { /* not a side */ }
    cpu = s; level = ai == null ? "" : ai[2];
  }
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
  /** BernaBot's standard trees (a 4-core machine). */
  public static final int TREES = 3;
  /** At most this many trees. */
  public static final int MAX_TREES = 8;
  /**
   * More cores, deeper search (Mark, 11 Dec 2026): one tree per spare core (one core is left for the display), at least
   * {@link #TREES} and at most {@link #MAX_TREES}, with Settings' deeper search. Not recorded in the game: replays read
   * the moves, and the training review reads BernaBot's reasons from the game's ".why" file ({@link #recorded}).
   */
  public static int treesFor(int cores) { return Math.max(TREES, Math.min(MAX_TREES, cores - 1)); }
  /** Threads to run the trees on: one per spare core, at least 2, never more than the trees. */
  public static int threadsFor(int cores, int trees) { return Math.max(1, Math.min(trees, Math.max(2, cores - 1))); }
  /**
   * The computer's own choices and reasons as the game saved them ("&lt;log&gt;.why", one line per computer action:
   * {@code <history index>\t<side>\t<action>\t<reason>[\tUNDONE]}), by history index; undone lines left out.
   */
  public static Map<Integer, String[]> whyLines(List<String> lines) {
    Map<Integer, String[]> m = new HashMap<>();
    for (String l : lines) { String[] f = l.split("\t", -1); if (f.length < 4 || (f.length > 4 && "UNDONE".equals(f[4]))) continue;
      try { m.put(Integer.parseInt(f[0]), new String[] { f[2], f[3] }); } catch (NumberFormatException e) { /* not a line */ } }
    return m;
  }
  /**
   * A bot that answers with the saved choice and reason where the game saved one ({@link #whyLines}), and asks
   * {@code ask} elsewhere (Mark, 16 Dec 2026: save BernaBot's reason with each move rather than search again to rebuild it,
   * so a review needs neither the same search nor the same machine).
   */
  public static Bot<Game, Action> recorded(Map<Integer, String[]> why, Bot<Game, Action> ask) {
    return new Bot<Game, Action>() {
      String reason;
      public Action choose(Game g, Random r) {
        String[] w = why.get(g.historySize());
        if (w != null) { reason = w[1]; return Action.decode(w[0]); }
        Action a = ask.choose(g, r); reason = ask.reason(); return a;
      }
      public String reason() { return reason; }
    };
  }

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

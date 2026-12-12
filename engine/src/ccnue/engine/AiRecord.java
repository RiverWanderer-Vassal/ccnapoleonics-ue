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
  public static Bot<Game, Action> bot(String level) {
    if ("BERNABOT".equals(level)) return bernabot(1);
    if ("STRONGER".equals(level)) { LookaheadBot b = LookaheadBot.stronger(); return   // as the module plays it (15 Nov 2026)
      new Bot<Game, Action>() { public Action choose(Game g, Random r) { return b.choose(g, r); } public String reason() { return b.reason(); } }; }
    TurnPlanner b = new TurnPlanner(); return new Bot<Game, Action>() { public Action choose(Game g, Random r) { return b.choose(g, r); } public String reason() { return b.reason(); } };
  }

  /**
   * Bernabot, the one computer opponent (Mark, 11 Dec 2026): the tree search ({@link Ismcts}) on the Stronger level, as
   * {@link #TREES} root-parallel trees run on {@code threads} threads (the same answer on any number of threads, so records replay).
   */
  public static Bot<Game, Action> bernabot(int threads) { Ismcts b = new Ismcts(); b.trees = TREES; b.threads = Math.max(1, threads); return b; }
  static final int TREES = 3;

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

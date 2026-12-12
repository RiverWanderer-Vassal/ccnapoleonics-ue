// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.results;

import ccnue.engine.*;
import ccue.engine.Side;
import java.util.*;

/**
 * The AI opponent measured (cc-ue-core docs/ai-opponent.md). HeuristicBot plays an opponent in a set of scenarios, on
 * each side in turn. Every game must end within the step limit and replay identically; the bot's win rate is reported
 * overall and per scenario, with its random fallbacks and its Short Supply choices.
 *
 *   java -cp <classes> ccnue.results.BotMatch [games per scenario and side, default 4] [--opts DECK:GMT90,...]
 *        [--scen core|all|<collection text>|<code>,<code>...] [--vs random|v1|aggressive|<Play.Policy class>] [--bot heuristic|lookahead|lookahead:<threat>,<chance>|allseeing]
 *
 * --vs random (the default) is the floor; --vs v1 is the yardstick: HeuristicBotV1, a frozen copy of the bot as merged
 * in #37. A change to the bot should win clearly more than half its games against v1 over both sides. --bot picks the
 * bot measured (the heuristic bot by default; lookahead is LookaheadBot, whose time per decision is reported too);
 * --vs ccnue.results.BotMatch$BotPolicy sets the two bots against each other; --vs aggressive is the bold yardstick
 * (AggressiveBot); --vs lookahead0 is the look-ahead without a rollout budget (judging a look-ahead change). --bot allseeing is the
 * all-seeing development bot (sees the other side's hands; Mark, 12 Nov 2026: a test tool, never offered to players). Judge a change on 200+ games against each yardstick (cc-ue-core docs/ai-opponent.md, "Measuring").
 */
public final class BotMatch {
  /** The bot as a run-kit policy (both sides): {@code Play CODE --policy ccnue.results.BotMatch$BotPolicy}. */
  public static final class BotPolicy implements Play.Policy {
    private final HeuristicBot bot = new HeuristicBot();
    public Action choose(Game g, Random r) { return bot.choose(g, r); }
  }
  /** The look-ahead bot as a run-kit policy (both sides). */
  public static final class LookaheadPolicy implements Play.Policy {
    private final LookaheadBot bot = new LookaheadBot();
    public Action choose(Game g, Random r) { return bot.choose(g, r); }
  }
  /** The bot measured: either bot behind one seam. */
  interface Bot { Action choose(Game g, Random r); String reason(); }
  static Bot bot(String name, LookaheadBot[] la) {
    if (name.equals("allseeing")) { LookaheadBot b = LookaheadBot.allSeeing(Integer.getInteger("ai.la.budget", 0), null); la[0] = b; return new Bot() { public Action choose(Game g, Random r) { return b.choose(g, r); } public String reason() { return b.reason(); } }; }
    if (name.startsWith("lookahead:")) {   // lookahead:<threat>,<chance>: the caution dial set for the measured bot only
      String[] w = name.substring(10).split(","); LookaheadBot b = new LookaheadBot().withCaution(Double.parseDouble(w[0]), Double.parseDouble(w[1])); la[0] = b;
      return new Bot() { public Action choose(Game g, Random r) { return b.choose(g, r); } public String reason() { return b.reason(); } };
    }
    if (name.equals("lookahead")) { LookaheadBot b = new LookaheadBot(); la[0] = b; return new Bot() { public Action choose(Game g, Random r) { return b.choose(g, r); } public String reason() { return b.reason(); } }; }
    HeuristicBot b = name.equals("standard") ? HeuristicBot.standard() : new HeuristicBot();
    if (name.startsWith("heuristic:")) {   // heuristic:<ideas>, the combined test's letters (Factorial): A threatMap, B withdraw, C artyRule, D cavRank, E realMoves+staging, F waves, G squareCalc, H pace
      String k = name.substring(10); b.musketGate = false;
      b.threatMap = k.contains("A"); b.withdraw = k.contains("B"); b.artyRule = k.contains("C"); b.cavRank = k.contains("D"); b.realMoves = b.staging = k.contains("E"); b.waves = k.contains("F"); b.squareCalc = k.contains("G"); b.pace = k.contains("H");
    }
    return new Bot() { public Action choose(Game g, Random r) { return b.choose(g, r); } public String reason() { return b.reason(); } };
  }
  /** The frozen yardstick as a policy. */
  /** The aggressive yardstick (ccnue.engine.AggressiveBot) as a policy: --vs aggressive. */
  public static final class AggressivePolicy implements Play.Policy {
    private final AggressiveBot bot = new AggressiveBot();
    public Action choose(Game g, Random r) { return bot.choose(g, r); }
  }
  /** The first-level bot without card counting (judging the counting): --vs ccnue.results.BotMatch$NoCountPolicy. */
  public static final class NoCountPolicy implements Play.Policy {
    private final HeuristicBot bot = new HeuristicBot(); { bot.countCards = false; }
    public Action choose(Game g, Random r) { return bot.choose(g, r); }
  }
  /** The first-level bot judging every move as 1 hex (before 13 Nov 2026): --vs ccnue.results.BotMatch$OneHexPolicy. */
  public static final class OneHexPolicy implements Play.Policy {
    private final HeuristicBot bot = new HeuristicBot(); { bot.realMoves = false; bot.staging = false; bot.musketGate = false; }
    public Action choose(Game g, Random r) { return bot.choose(g, r); }
  }
  /** The first-level bot with real-length moves but no staging: --vs ccnue.results.BotMatch$NoStagePolicy. */
  public static final class NoStagePolicy implements Play.Policy {
    private final HeuristicBot bot = new HeuristicBot(); { bot.staging = false; bot.musketGate = false; }
    public Action choose(Game g, Random r) { return bot.choose(g, r); }
  }
  /** The first-level bot with staging but no musket gate: --vs ccnue.results.BotMatch$NoGatePolicy. */
  public static final class NoGatePolicy implements Play.Policy {
    private final HeuristicBot bot = new HeuristicBot(); { bot.musketGate = false; }
    public Action choose(Game g, Random r) { return bot.choose(g, r); }
  }
  /** The Standard computer opponent (HeuristicBot.standard()) as a policy: --vs ccnue.results.BotMatch$StandardPolicy. */
  public static final class StandardPolicy implements Play.Policy {
    private final HeuristicBot bot = HeuristicBot.standard();
    public Action choose(Game g, Random r) { return bot.choose(g, r); }
  }
  /** The look-ahead as it was before successive halving (budget 0), for judging a new look-ahead: --vs lookahead0. */
  public static final class Lookahead0Policy implements Play.Policy {
    private final LookaheadBot bot = new LookaheadBot(0);
    public Action choose(Game g, Random r) { return bot.choose(g, r); }
  }
  public static final class V1Policy implements Play.Policy {
    private final HeuristicBotV1 bot = new HeuristicBotV1();
    public Action choose(Game g, Random r) { return bot.choose(g, r); }
  }

  static boolean wanted(Scenario sc, String scen) {
    if (scen.equals("all")) return true;
    if (scen.equals("core")) return "Base Game".equals(sc.collection);
    if (scen.matches("[A-Z0-9]+(,[A-Z0-9]+)*")) return Arrays.asList(scen.split(",")).contains(sc.code);
    return sc.collection != null && sc.collection.toLowerCase(Locale.ROOT).contains(scen.toLowerCase(Locale.ROOT));
  }

  public static void main(String[] a) throws Exception {
    int n = 4; Set<String> opts = new LinkedHashSet<>(); String scen = "core", vs = "random", botName = "heuristic";
    for (int i = 0; i < a.length; i++) {
      if (a[i].equals("--opts")) { for (String o : a[++i].split(",")) if (!o.isBlank()) opts.add(o.trim()); }
      else if (a[i].equals("--scen")) scen = a[++i];
      else if (a[i].equals("--vs")) vs = a[++i];
      else if (a[i].equals("--bot")) botName = a[++i];
      else n = Integer.parseInt(a[i]);
    }
    final String vsName = vs;
    int games = 0, botWins = 0, oppWins = 0, draws = 0, stuck = 0, mismatch = 0, failed = 0; long botChoices = 0, fallbacks = 0;
    int[] winsAs = new int[2], gamesAs = new int[2]; List<Integer> turns = new ArrayList<>();
    long laSearched = 0, laRollouts = 0, laSteps = 0, laAbandoned = 0, laNanos = 0;
    long t0 = System.currentTimeMillis(); Map<String, Integer> fallbackKinds = new TreeMap<>(), shortSupply = new TreeMap<>();
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text);
      if (!wanted(sc, scen)) continue;
      int sw = 0, sg = 0;
      for (Side botSide : Side.values()) for (int i = 0; i < n; i++) {
        long seed = 1000L * (i + 1) + 7;   // the same seeds for both sides: each pairing is played from both chairs
        Game g;
        try { g = new Game(Scenario.parse(text), new Random(seed)); g.start(opts); }
        catch (RuntimeException e) { failed++; System.out.println("  CANNOT START " + sc.code + ": " + e); break; }
        Random r = new Random(seed * 7919 + 13), ro = new Random(seed * 104729 + 3);
        LookaheadBot[] la = new LookaheadBot[1]; Bot bot = bot(botName, la);
        Play.Policy opp = vsName.equals("random") ? new Play.RandomPolicy() : vsName.equals("v1") ? new V1Policy() : vsName.equals("aggressive") ? new AggressivePolicy() : vsName.equals("lookahead0") ? new Lookahead0Policy()
          : (Play.Policy) Class.forName(vsName).getDeclaredConstructor().newInstance();
        int steps = 0, rejects = 0;
        try {
          while (g.phase() != Game.Phase.OVER && steps < 30000) {
            Decision dec = g.decision(); boolean mine = dec.side == botSide;
            Action act = mine ? bot.choose(g, r) : opp.choose(g, ro);
            if (mine) { botChoices++; String why = bot.reason();
              if (why.contains("Short Supply")) shortSupply.merge(why.contains("rescues") ? "rescue own unit" : why.contains("artillery") ? "enemy artillery" : "enemy unit", 1, Integer::sum);
              if (why.startsWith("puts ")) shortSupply.merge(why.contains("safe") ? "placed safe" : why.contains("boundary") ? "placed on a split hex" : why.contains("section line") ? "placed by a section line" : "placed back in the action", 1, Integer::sum);
              if (why.isEmpty()) { fallbacks++; fallbackKinds.merge(dec.kind + (dec.msg == null ? "" : " " + dec.msg.key), 1, Integer::sum); } }
            try { g.apply(act); steps++; rejects = 0; } catch (RuntimeException e) { if (++rejects > 200) break; }
          }
        } catch (RuntimeException e) { failed++; System.out.println("  FAILED " + sc.code + " bot " + botSide + " seed " + seed + ": " + e); continue; }
        games++; sg++; gamesAs[botSide.ordinal()]++; turns.add(g.turn() / 2);
        if (la[0] != null) { laSearched += la[0].searched; laRollouts += la[0].rollouts; laSteps += la[0].rolloutSteps; laAbandoned += la[0].abandoned; laNanos += la[0].nanos; }
        if (g.phase() != Game.Phase.OVER) { stuck++; System.out.println("  STUCK " + sc.code + " bot " + botSide + " seed " + seed + " at " + g.decision()); continue; }
        if (g.winner() == null) draws++; else if (g.winner() == botSide) { botWins++; sw++; winsAs[botSide.ordinal()]++; } else oppWins++;
        Game re = Game.replay(g.scenario, g.encodedHistory());
        if (!re.log().equals(g.log())) { mismatch++; System.out.println("  REPLAY DIFFERS " + sc.code + " seed " + seed); }
      }
      if (sg > 0) System.out.printf("%-8s bot won %d/%d%n", sc.code, sw, sg);
    }
    Collections.sort(turns);
    System.out.printf("BotMatch %s vs %s, scenarios %s%s: %d games, bot won %d (%.0f%%; as %s %d/%d, as %s %d/%d), %s won %d, no winner %d; " +
      "stuck %d, failed %d, replay differences %d; fallbacks %.1f%% of %d bot choices (%.0f s)%n", botName, vs, scen, opts.isEmpty() ? "" : " " + opts,
      games, botWins, 100.0 * botWins / Math.max(1, games), Side.values()[0], winsAs[0], gamesAs[0], Side.values()[1], winsAs[1], gamesAs[1],
      vs, oppWins, draws, stuck, failed, mismatch, 100.0 * fallbacks / Math.max(1, botChoices), botChoices, (System.currentTimeMillis() - t0) / 1000.0);
    { double sc = games == 0 ? 0 : (botWins + 0.5 * draws) / games; double[] ci = ccue.ai.Match.Tally.wilson(sc, games);
      System.out.printf(Locale.ROOT, "score %.0f%% (95%% interval %.0f-%.0f%%: %s)%n", 100 * sc, 100 * ci[0], 100 * ci[1], ci[0] > 0.5 ? "BETTER" : ci[1] < 0.5 ? "WORSE" : "UNCLEAR"); }
    System.out.printf("turns per side: median %d, mean %.1f%n", turns.isEmpty() ? 0 : turns.get(turns.size() / 2), turns.stream().mapToInt(x -> x).average().orElse(0));
    if (laSearched > 0) System.out.printf("look-ahead: %d decisions searched, %.0f ms each (%.1f ms per bot choice over all %d), %d rollouts (%.1f per search, %.1f steps each, %d abandoned)%n",
      laSearched, laNanos / 1e6 / laSearched, laNanos / 1e6 / Math.max(1, botChoices), botChoices, laRollouts, (double) laRollouts / laSearched, (double) laSteps / Math.max(1, laRollouts), laAbandoned);
    System.out.println("random fallbacks by decision: " + fallbackKinds);
    System.out.println("bot's Short Supply: " + shortSupply);
    if (stuck > 0 || mismatch > 0 || failed > 0) System.exit(1);
  }
}

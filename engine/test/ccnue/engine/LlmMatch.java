// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/**
 * Would a language model help the Stronger? (bot thread, 15 Nov 2026; Mark: "If an AI were wired in, would it do better
 * than the Stronger bot?") A test harness, never part of the module.
 *
 * <p>The model plans: at each of its side's Command card choices it is shown what a player at the table could see:
 * the board (every unit, its blocks, terrain and section from its own side), the banners, its own hand with the cards'
 * text, the other side's card count, the cards played so far and the recent log, and its own plan from last turn. It
 * names the card to play and a plan in a sentence or two. The Stronger (LookaheadBot) does the rest: orders, moves,
 * battles and every other decision. Its opponent is the same Stronger choosing its own cards, so the difference is the
 * model's card choice and nothing else. The model never sees the other side's hand or the deck.
 *
 * <p>The key comes from the environment (ANTHROPIC_API_KEY) or a file named by -Dllm.keyfile; it is never logged.
 *
 *   java -cp <classes> ccnue.engine.LlmMatch [games per scenario and side, default 2] [--scen B001,B002] [--model claude-sonnet-5-5]
 *        [--factor 1] [--seeds 970000] [--threads 2] [--out /tmp/llm.csv] [--transcripts /tmp/llm-tx]
 */
public final class LlmMatch {
  static String model = "claude-sonnet-5-5", key; static int factor = 1; static long seedBase = 970000; static Path tx;
  static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
  static long calls, inTok, outTok, bad;

  public static void main(String[] a) throws Exception {
    int n = a.length > 0 && !a[0].startsWith("--") ? Integer.parseInt(a[0]) : 2; String scen = "B001,B002,B003,B004"; String out = "/tmp/llm.csv"; int threads = 2;
    for (int i = 0; i < a.length; i++) switch (a[i]) {
      case "--scen": scen = a[++i]; break; case "--model": model = a[++i]; break; case "--factor": factor = Integer.parseInt(a[++i]); break;
      case "--seeds": seedBase = Long.parseLong(a[++i]); break; case "--threads": threads = Integer.parseInt(a[++i]); break;
      case "--out": out = a[++i]; break; case "--transcripts": tx = Paths.get(a[++i]); Files.createDirectories(tx); break;
    }
    key = System.getenv("ANTHROPIC_API_KEY");
    if ((key == null || key.isBlank()) && System.getProperty("llm.keyfile") != null) key = Files.readString(Paths.get(System.getProperty("llm.keyfile"))).trim();
    if (key == null || key.isBlank()) { System.err.println("no API key (ANTHROPIC_API_KEY or -Dllm.keyfile)"); System.exit(2); }
    Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
    List<Callable<String>> jobs = new ArrayList<>();
    for (String code : scen.split(",")) for (int i = 0; i < n; i++) for (Side s : Side.values()) { final int ii = i; final Side ss = s; jobs.add(() -> play(texts.get(code), code, ss, ii)); }
    ExecutorService ex = Executors.newFixedThreadPool(threads); CompletionService<String> cs = new ExecutorCompletionService<>(ex);
    for (Callable<String> j : jobs) cs.submit(j);
    try (java.io.PrintWriter w = new java.io.PrintWriter(Files.newBufferedWriter(Paths.get(out)))) {
      w.println("scenario,side,seed,score,turns,status,llmCalls,llmBad"); double sum = 0; int k2 = 0;
      for (int k = 0; k < jobs.size(); k++) {
        String r = cs.take().get(); w.println(r); w.flush();
        String[] f = r.split(","); if (f.length > 3 && !f[3].isEmpty()) { sum += Double.parseDouble(f[3]); k2++; }
        System.out.printf("%d/%d  %s   running score %.3f   calls %d, tokens in %d out %d, unusable answers %d%n", k + 1, jobs.size(), r, sum / Math.max(1, k2), calls, inTok, outTok, bad);
      }
    }
    ex.shutdown();
  }

  static String play(String text, String code, Side llmSide, int i) {
    long seed = 1000L * (i + 1) + 7 + seedBase;
    String head = code + "," + llmSide + "," + seed + ",";
    int[] used = new int[2];
    try {
      Game g = new Game(Scenario.parse(text), new Random(seed)); g.start(new LinkedHashSet<>());
      Random r = new Random(seed * 7919 + 13), ro = new Random(seed * 104729 + 3);
      LookaheadBot me = factor > 1 ? LookaheadBot.deeper(factor) : new LookaheadBot(), opp = factor > 1 ? LookaheadBot.deeper(factor) : new LookaheadBot();
      StringBuilder transcript = new StringBuilder(); String[] plan = { "(none yet: this is your first turn)" };
      int steps = 0, rejects = 0;
      while (g.phase() != Game.Phase.OVER && steps < 30000) {
        Decision d = g.decision(); boolean mine = d.side == llmSide; Action act = null;
        if (mine && d.kind == Decision.Kind.PLAY_CARD) { used[0]++; act = askCard(g, d, llmSide, plan, transcript, used); }
        if (act == null) act = mine ? me.choose(g, r) : opp.choose(g, ro);
        try { g.apply(act); steps++; rejects = 0; } catch (RuntimeException e) { if (++rejects > 200) break; if (mine) act = null; }
      }
      if (tx != null) Files.writeString(tx.resolve(code + "-" + llmSide + "-" + seed + ".txt"), transcript.toString());
      String tail = "," + used[0] + "," + used[1];
      if (g.phase() != Game.Phase.OVER) return head + ",,stuck" + tail;
      double score = g.winner() == null ? 0.5 : g.winner() == llmSide ? 1 : 0;
      return head + score + "," + g.turn() / 2 + ",ok" + tail;
    } catch (Exception e) { return head + ",,failed " + e.getClass().getSimpleName() + "," + used[0] + "," + used[1]; }
  }

  static final Pattern CARD = Pattern.compile("\"card\"\\s*:\\s*\"([^\"]+)\""), PLAN = Pattern.compile("\"plan\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

  /** The model's card, or null (then the Stronger chooses) when its answer names no card in the hand. */
  static Action askCard(Game g, Decision d, Side me, String[] plan, StringBuilder transcript, int[] used) {
    String board = render(g, me, d, plan[0]);
    String answer;
    try { answer = call(SYSTEM, board); } catch (Exception e) { used[1]++; bad++; transcript.append("ERROR ").append(e.getMessage()).append("\n"); return null; }
    transcript.append("=== turn ").append(g.turn()).append("\n").append(board).append("\n--- answer\n").append(answer).append("\n\n");
    Matcher m = CARD.matcher(answer), p = PLAN.matcher(answer);
    if (p.find()) plan[0] = p.group(1).replace("\\\"", "\"");
    if (m.find()) {
      String name = m.group(1).trim();
      for (Card c : d.cards) if (Text.EN.card(c).equalsIgnoreCase(name) || c.name().equalsIgnoreCase(name)) return new Action(Action.Type.PLAY_CARD, c.name());
    }
    used[1]++; bad++; return null;
  }

  static final String SYSTEM = "You are an expert Commands & Colors: Napoleonics player (GMT Games, Richard Borg), playing a tournament game. "
      + "Each turn you choose which Command card to play; a capable assistant then carries out your orders, moves and battles. "
      + "Play to win: banners decide the game. Think like a strong player: concentrate force where you have the cards to keep "
      + "pressing; mixed infantry and cavalry attacks; soften with artillery and musketry before melee; pull back or rally weakened "
      + "units; attack unsupported or weak units you can finish; keep units supported; be patient when the cards are wrong, but do "
      + "not let the game drift when you are behind on banners; keep a reserve card for the section where you are pressing. "
      + "Sections are named from YOUR side of the table (your left flank, centre, right flank). "
      + "Reply with one JSON object only: {\"plan\": \"<your plan for this and the next turns, one or two sentences>\", \"card\": \"<the exact name of one card in your hand>\"}";

  /** What a player at the table sees, as text. */
  static String render(Game g, Side me, Decision d, String plan) {
    Side o = me.other(); Text T = Text.EN; StringBuilder b = new StringBuilder();
    b.append("Scenario: ").append(g.scenario.code).append(" ").append(g.scenario.name).append("\n");
    for (String rule : g.scenario.specialRules) b.append("Special rule: ").append(rule).append("\n");
    b.append("You are the ").append(T.side(g, me)).append(" side; the enemy is the ").append(T.side(g, o)).append(" side.\n");
    b.append("Banners: you ").append(g.banners(me)).append(" of ").append(g.bannersNeeded(me)).append(" needed; enemy ").append(g.banners(o)).append(" of ").append(g.bannersNeeded(o)).append(".\n");
    b.append("Turn ").append(g.turn()).append(". The enemy holds ").append(g.hand(o).size()).append(" Command cards.\n");
    b.append("Hex coordinates are (column,row); you sit at the ").append(me == Side.BOTTOM ? "bottom (high rows)" : "top (low rows)").append(" edge.\n\n");
    for (Side s : new Side[] { me, o }) {
      b.append(s == me ? "Your units:\n" : "Enemy units:\n");
      for (Piece p : g.pieces()) {
        if (p.gone || p.hex == null || p.side != s) continue;
        b.append("  ").append(T.piece(g, p)).append(p.isLeader() ? "" : " [" + p.blocks + " blocks]").append(p.inSquare() ? " (in square)" : "")
         .append(" at (").append(p.hex.c).append(",").append(p.hex.r).append(") ").append(g.board.terrain(p.hex)).append(", ").append(sections(g, p.hex, me)).append("\n");
      }
    }
    b.append("\nYour hand:\n");
    for (Card c : d.cards) b.append("  ").append(T.card(c)).append(": ").append(T.cardText(c).replace("\\n", " ").replace("\n", " ")).append("\n");
    List<String> log = g.log(); b.append("\nRecent events:\n");
    for (int i = Math.max(0, log.size() - 25); i < log.size(); i++) b.append("  ").append(log.get(i)).append("\n");
    b.append("\nYour plan from last turn: ").append(plan).append("\n\nChoose the card to play now.");
    return b.toString();
  }

  static String sections(Game g, Board.Hex h, Side me) {
    StringBuilder s = new StringBuilder();
    for (Board.Flank f : g.board.flanks(h, me)) { if (s.length() > 0) s.append("/"); s.append(f == Board.Flank.LEFT ? "your left flank" : f == Board.Flank.RIGHT ? "your right flank" : "centre"); }
    return s.toString();
  }

  static String call(String system, String user) throws Exception {
    String body = "{\"model\":\"" + model + "\",\"max_tokens\":3000,\"system\":" + json(system) + ",\"messages\":[{\"role\":\"user\",\"content\":" + json(user) + "}]}";
    for (int attempt = 0; ; attempt++) {
      HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.anthropic.com/v1/messages")).timeout(Duration.ofSeconds(120))
          .header("x-api-key", key).header("anthropic-version", "2023-06-01").header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
      HttpResponse<String> r = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
      if (r.statusCode() == 200) {
        synchronized (LlmMatch.class) {
          calls++;
          Matcher it = Pattern.compile("\"input_tokens\"\\s*:\\s*(\\d+)").matcher(r.body()), ot = Pattern.compile("\"output_tokens\"\\s*:\\s*(\\d+)").matcher(r.body());
          if (it.find()) inTok += Long.parseLong(it.group(1)); if (ot.find()) outTok += Long.parseLong(ot.group(1));
        }
        Matcher t = Pattern.compile("\"text\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(r.body());
        return t.find() ? unjson(t.group(1)) : "";
      }
      if ((r.statusCode() == 429 || r.statusCode() >= 500) && attempt < 5) { Thread.sleep(2000L << attempt); continue; }
      throw new IllegalStateException("HTTP " + r.statusCode());   // the body is not shown: it might echo the request
    }
  }

  static String json(String s) {
    StringBuilder b = new StringBuilder("\"");
    for (char c : s.toCharArray()) { if (c == '"' || c == '\\') b.append('\\').append(c); else if (c == '\n') b.append("\\n"); else if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
    return b.append('"').toString();
  }
  static String unjson(String s) {
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i); if (c != '\\' || i + 1 >= s.length()) { b.append(c); continue; }
      char n = s.charAt(++i);
      switch (n) { case 'n': b.append('\n'); break; case 't': b.append('\t'); break; case 'u': b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16)); i += 4; break; default: b.append(n); }
    }
    return b.toString();
  }
}

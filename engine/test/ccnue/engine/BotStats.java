// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccnue.engine.Types.*;
import ccue.engine.Side;
import java.util.*;

/**
 * The bot's tendencies in bot-against-bot games, counted the way the human tournament logs are read (the chat of v4/v5
 * logs), so the two can be compared: Command and Tactician cards played, when Tactician cards are played, Short Supply
 * targets, attack targets by blocks and arm, squares against cavalry, flags ignored.
 *
 *   java -cp <classes> ccnue.engine.BotStats <games per scenario> <code>[,<code>...]|core [--opts DECK:GMT90] [--bot heuristic|lookahead]
 *
 * Prints the same tables as the log reader (cc-ue-core AI work; the reader is tools/ai/human_stats.py).
 */
public final class BotStats {
  static final Map<String, Integer> cards = new TreeMap<>(), tac = new TreeMap<>(), tacWhen = new TreeMap<>(), ss = new TreeMap<>(),
    tgtBlocks = new TreeMap<>(), pair = new TreeMap<>(), byArm = new TreeMap<>(), square = new TreeMap<>(), ignore = new TreeMap<>();
  static int attacks;
  static void inc(Map<String, Integer> m, String k) { m.merge(k, 1, Integer::sum); }
  static String arm(Piece p) { return p.arm() == Arm.ARTILLERY ? "ART" : p.arm() == Arm.CAVALRY ? "CAV" : "INF"; }

  public static void main(String[] a) {
    int n = Integer.parseInt(a[0]); String codes = a[1]; Set<String> opts = new LinkedHashSet<>();
    String botName = "heuristic";
    for (int i = 2; i < a.length; i++) { if (a[i].equals("--opts")) { for (String o : a[++i].split(",")) if (!o.isBlank()) opts.add(o.trim()); } else if (a[i].equals("--bot")) botName = a[++i]; }
    final boolean lookahead = botName.equals("lookahead");
    int games = 0; List<Integer> turns = new ArrayList<>();
    for (String text : Scenario.builtIn()) {
      Scenario sc = Scenario.parse(text);
      if (codes.equals("core") ? !"Base Game".equals(sc.collection) : !Arrays.asList(codes.split(",")).contains(sc.code)) continue;
      for (int i = 0; i < n; i++) {
        Game g = new Game(Scenario.parse(text), new Random(500 + i)); g.start(opts);
        HeuristicBot[] bot = { new HeuristicBot(), new HeuristicBot() }; LookaheadBot[] la = { new LookaheadBot(), new LookaheadBot() }; Random r = new Random(77 + i);
        Piece pendingDef = null;   // infantry attacked by cavalry, waiting for its square choice
        int steps = 0, rejects = 0;
        while (g.phase() != Game.Phase.OVER && steps < 30000) {
          Decision d = g.decision(); Action act = lookahead ? la[d.side.ordinal()].choose(g, r) : bot[d.side.ordinal()].choose(g, r);
          // what the action means, before it is applied
          try {
            switch (act.type) {
              case PLAY_CARD: inc(cards, Card.valueOf(act.arg(0)).title); break;
              case ATTACK: {
                Piece p = g.piece(act.intArg(0)); Piece t = g.unitAt(Board.parse(act.arg(1)));
                if (t == null) break;
                attacks++; inc(tgtBlocks, String.valueOf(t.blocks)); inc(pair, arm(p) + " -> " + arm(t)); inc(byArm, arm(p));
                if (pendingDef != null) { inc(square, pendingDef.blocks + " blocks: no square"); pendingDef = null; }
                if (p.arm() == Arm.CAVALRY && t.arm() == Arm.INFANTRY && !t.inSquare() && Board.distance(p.hex, t.hex) == 1) pendingDef = t;
                break;
              }
              case RESPOND: {
                String o = act.arg(0); if (o.startsWith("BB:TAC:")) o = o.substring(3);
                if (pendingDef != null && d.kind == Decision.Kind.RESPOND && d.pieces.size() == 1 && d.pieces.get(0) == pendingDef.id && d.msg != null && d.msg.key.equals("prompt.respond")) {
                  inc(square, pendingDef.blocks + " blocks: " + ("SQUARE".equals(o) ? "square" : "no square")); pendingDef = null;
                }
                if (o.startsWith("TAC:")) {
                  String[] f = o.split(":"); Tactician t = Tactician.valueOf(f[1]);
                  inc(tac, t.title); inc(tacWhen, t.title + " | " + (d.side == g.active ? "own turn" : "opponent turn"));
                  if (t == Tactician.SHORT_SUPPLY && f.length > 2) { Piece p = g.piece(Integer.parseInt(f[2].split("@")[0])); inc(ss, (p.side == d.side ? "own " : "enemy ") + arm(p) + " " + p.blocks); }
                }
                break;
              }
              case SELECT_PIECE:
                if (d.msg != null && d.msg.key.equals("prompt.shortSupply")) { Piece p = g.piece(act.intArg(0)); inc(ss, (p.side == d.side ? "own " : "enemy ") + arm(p) + " " + p.blocks); }
                break;
              case IGNORE_FLAGS: inc(ignore, act.arg(0)); break;
              default:
            }
          } catch (RuntimeException e) { /* counting only */ }
          if (pendingDef != null && d.kind == Decision.Kind.COMBAT && act.type != Action.Type.ATTACK) { pendingDef = null; }
          try { g.apply(act); steps++; rejects = 0; } catch (RuntimeException e) { if (++rejects > 200) break; }
        }
        games++; turns.add(g.turn() / 2);
      }
    }
    Collections.sort(turns);
    System.out.printf("%s bot: games %d, turns per side median %d%n", botName, games, turns.isEmpty() ? 0 : turns.get(turns.size() / 2));
    table("Command cards played", cards); table("Tactician cards played", tac);
    System.out.println("\nTactician card timing:"); tacWhen.forEach((k, v) -> System.out.println("  " + k + "  " + v));
    System.out.println("\nShort Supply targets:"); ss.forEach((k, v) -> System.out.println("  " + k + "  " + v));
    StringBuilder b = new StringBuilder(); tgtBlocks.forEach((k, v) -> b.append(k).append(": ").append(Math.round(100.0 * v / attacks)).append("%, "));
    System.out.println("\nAttacks " + attacks + "; target blocks: " + b);
    System.out.println("\nCavalry attacking infantry (not in square): did the infantry form square?"); square.forEach((k, v) -> System.out.println("  " + k + "  " + v));
    System.out.println("\nFlags ignored per declaration: " + ignore);
    System.out.println("\nAttacks by attacker arm -> target arm:");
    pair.forEach((k, v) -> System.out.println("  " + k + ": " + Math.round(100.0 * v / byArm.get(k.substring(0, 3))) + "%"));
  }
  static void table(String title, Map<String, Integer> m) {
    int tot = 0; for (int v : m.values()) tot += v;
    System.out.println("\n" + title + ":");
    List<Map.Entry<String, Integer>> l = new ArrayList<>(m.entrySet()); l.sort((x, y) -> y.getValue() - x.getValue());
    for (Map.Entry<String, Integer> e : l) System.out.printf("  %-32s %5d  %5.1f%%%n", e.getKey(), e.getValue(), 100.0 * e.getValue() / tot);
  }
}

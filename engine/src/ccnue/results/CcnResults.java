// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.results;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnue.engine.*;
import ccnue.engine.Types.*;
import ccue.results.ResultsHooks;
import ccue.results.RollInfo;
import java.util.*;

/**
 * CCN UE's answers to the core results summariser (cc-ue-core docs/results-hooks.md). Every rules question is
 * answered from the engine's own records: the faces that could hit come from Combat.Roll.hitFaces, set where the
 * engine counts the hits, and the end reason from Game.endReason(). Nothing here changes a game.
 *
 * Run over logs (docs/run-kit.md): java -cp <run-kit classes>:<VASSAL lib>/xz-*.jar ccue.results.Summarise ccnue.results.CcnResults "Documents/C&C Ultimate Edition for Vassal/Napoleonics" --csv games.csv
 * Used by the run-kit's Play too (scenarioText accepts a scenario code).
 */
public final class CcnResults implements ResultsHooks<Game> {
  private static final List<String> DIE = new ArrayList<>();
  static { for (Face f : Face.DIE) DIE.add(f.name()); }
  private static Map<String, String> builtIn;

  /** Title key -> shared purpose (docs/results-hooks.md). Lone-leader rolls are leader checks whatever their title. */
  static final Map<String, String> PURPOSE = new HashMap<>();
  static {
    PURPOSE.put("roll.firesAt", "ranged");
    PURPOSE.put("roll.attacks", "melee"); PURPOSE.put("roll.attacksRetire", "melee"); PURPOSE.put("roll.chargeIfCharged", "melee");
    PURPOSE.put("roll.battlesBack", "battle-back");
    PURPOSE.put("roll.strikesFirst", "first-strike"); PURPOSE.put("roll.squareFirst", "first-strike");
    PURPOSE.put("roll.leaderCheck", "leader-check"); PURPOSE.put("roll.escape", "leader-check");
    PURPOSE.put("roll.rally", "rally"); PURPOSE.put("roll.reform", "rally");
    PURPOSE.put("roll.initiative", "initiative");
    // card and national-rule rolls (no hits): Elan, Spanish Guerrilla Action, Russian Mother Russia
    PURPOSE.put("roll.elan", "card"); PURPOSE.put("roll.guerrilla", "card"); PURPOSE.put("roll.motherRussia", "card");
    // GX02 Prussian Flank March: the march roll and the Prussians' order roll order by dice, as the Epic initiative roll does
    PURPOSE.put("roll.flankMarch", "initiative"); PURPOSE.put("roll.flankOrders", "initiative");
  }

  @Override public String module() { return "CCNue"; }
  /** The module version the hooks were built with: the module's own build passes it (-Dccnue.version); headless runs say "run-kit". */
  @Override public String version() { return System.getProperty("ccnue.version", "run-kit"); }
  @Override public String stateTag() { return "CCN6S"; }
  @Override public String actionTag() { return "CCN6A"; }

  /**
   * The scenario keys as the module writes them on the state line (CCNUEModule.scenarios()): "name — date", and for
   * the same battle in another format "name — date (CODE)" (EPIC01 and GB01 Austerlitz), in built-in order.
   */
  public static synchronized Map<String, String> scenarioKeys() {
    if (builtIn == null) {
      Map<String, String> m = new LinkedHashMap<>();
      for (String t : Scenario.builtIn()) {
        try {
          Scenario q = Scenario.parse(t); String k = q.name + (q.date.isEmpty() ? "" : " — " + q.date);
          if (m.containsKey(k)) k += " (" + q.code + ")";
          m.put(k, t);
        } catch (RuntimeException e) { /* a bad scenario: the module skips it too */ }
      }
      builtIn = m;
    }
    return builtIn;
  }
  /** A scenario's text by the module's state-line key or by its code (e.g. "EPIC01"). */
  public static String scenarioText(String ref) {
    String text = scenarioKeys().get(ref);
    if (text == null) for (String t : scenarioKeys().values()) if (Scenario.parse(t).code.equalsIgnoreCase(ref)) { text = t; break; }
    if (text == null) throw new IllegalArgumentException("no built-in scenario " + ref);
    return text;
  }
  @Override public Game newGame(String scenarioRef) {
    String text = scenarioText(scenarioRef);
    return new Game(Scenario.parse(text), new Random(0));   // every random step replays from the recorded seeds
  }
  @Override public void apply(Game g, String encodedAction) { g.applyRecorded(Action.decode(encodedAction)); }
  @Override public List<String> die() { return DIE; }

  @Override public Map<String, Object> scenario(Game g) {
    Scenario s = g.scenario; Map<String, Object> m = new LinkedHashMap<>();
    m.put("code", s.code); m.put("name", s.name); m.put("date", s.date); m.put("collection", s.collection); m.put("official", s.official);
    return m;
  }
  @Override public Map<String, Object> format(Game g) {
    String k = g.rulesKey(); Map<String, Object> m = new LinkedHashMap<>();
    m.put("format", k == null ? "standard" : k.startsWith("gb") ? "grand" : "epic");
    m.put("players", g.tablePlayers());
    return m;
  }
  @Override public Map<String, Object> options(Game g) {
    Map<String, Object> m = new LinkedHashMap<>();
    List<String> o = new ArrayList<>();
    for (String x : g.options()) if (!x.startsWith("DICE:")) o.add(x);   // the dice-service game id is the game id, not an option
    Collections.sort(o);
    m.put("options", o); m.put("deck", g.deckName());
    // a game against the computer: its START option "AI:<side>:<level>:<module version>" (6 Nov 2026)
    Map<String, String> kinds = new LinkedHashMap<>(); for (String s : sides()) kinds.put(s, "human");
    Map<String, Object> ai = new LinkedHashMap<>();
    for (String x : g.options()) if (x.startsWith("AI:")) {
      String[] f = x.split(":"); if (f.length < 3 || !kinds.containsKey(f[1])) continue;
      kinds.put(f[1], "ai");
      Map<String, String> a = new LinkedHashMap<>(); a.put("level", f[2]); a.put("label", "Computer (" + (f[2].equals("STRONGER") ? "Stronger" : "Standard") + ")"); a.put("version", f.length > 3 ? f[3] : "");
      ai.put(f[1], a);
    }
    m.put("opponents", kinds);
    if (!ai.isEmpty()) m.put("ai", ai);   // a computer game: which side, which level, which version
    return m;
  }
  @Override public List<String> sides() { return Arrays.asList("TOP", "BOTTOM"); }
  @Override public String sideName(Game g, String side) { return g.scenario.sideName.get(Side.valueOf(side)); }

  @Override public Forces forces(Game g, String side) {
    Side s = Side.valueOf(side); int units = 0, blocks = 0, leaders = 0;
    for (Piece p : g.pieces()) {
      if (p.side != s || p.gone || p.hex == null) continue;
      if (p.isLeader()) leaders++; else { units++; blocks += p.blocks; }
    }
    return new Forces(units, blocks, leaders);
  }

  @Override public int rollCount(Game g) { return g.rolls.size(); }
  @Override public RollInfo roll(Game g, int i) {
    Combat.Roll r = g.rolls.get(i);
    String key = r.title.key;
    List<Face> thrown = r.thrown != null ? r.thrown : r.faces;   // Lancers: the first throw and the re-rolled dice
    List<String> faces = new ArrayList<>(); for (Face f : thrown) faces.add(f.name());
    int sabres = 0, flags = 0; for (Face f : r.faces) { if (f == Face.SABRE) sabres++; if (f == Face.FLAG) flags++; }
    boolean atLeader = r.targetId >= 0 && isLeader(g, r.targetId) && r.hitFaces != null && r.hitFaces.equals(EnumSet.of(Face.SABRE));
    String purpose = atLeader ? "leader-check" : PURPOSE.getOrDefault(key, "special");
    String side = r.side.name();
    // dice rolled by hand at a unit (a correction, rules off) are the attack they stand for: the attacker's, in melee when
    // the two are adjacent, else ranged; not the side of the player who entered them (Mark, 2 Dec 2026, MD15: the French
    // dice total did not add up, a British attack rolled by hand counted as French)
    if (key.equals("roll.manualAttack") && !atLeader && r.title.args.length > 1) {
      Piece ap = at(g, r.title.args[0]), tp = at(g, r.title.args[1]);
      if (ap != null) {
        side = ap.side.name();
        purpose = tp != null && ap.hex != null && tp.hex != null && Board.distance(ap.hex, tp.hex) > 1 ? "ranged" : "melee";
      }
    }
    if ("leader-check".equals(purpose)) {
      // hits = 1 when the leader fell: leader check and fire need every die (fire on a lone leader: 2), melee and escape one
      int need = key.equals("roll.leaderCheck") ? r.faces.size() : key.equals("roll.firesAt") ? 2 : 1;
      return new RollInfo(side, purpose, key, faces, Collections.singleton("SABRE"), sabres >= need && need > 0 ? 1 : 0, -1);
    }
    if (r.hitFaces == null) return new RollInfo(side, purpose, key, faces, Collections.emptySet(), -1, -1);
    Set<String> hf = new LinkedHashSet<>(); for (Face f : r.hitFaces) hf.add(f.name());
    // the dice's own score (the luck figure): faces that could hit, before rules that cancel a hit (Cuirassiers)
    int hits = 0; for (Face f : thrown) if (r.hitFaces.contains(f)) hits++;
    return new RollInfo(side, purpose, key, faces, hf, hits, flags);
  }
  private static Piece at(Game g, Object o) {
    try { return o instanceof Msg.P ? g.piece(((Msg.P) o).id) : o instanceof At ? g.piece(((At) o).id) : null; } catch (IllegalArgumentException e) { return null; }
  }
  private static boolean isLeader(Game g, int id) { try { return g.piece(id).isLeader(); } catch (IllegalArgumentException e) { return false; } }

  @Override public int sideTurn(Game g) { return Math.max(1, g.turn()); }
  @Override public String sideOnTurn(Game g) { return g.active().name(); }
  @Override public String cardPlayed(Game g, String encodedAction) {
    Action a = Action.decode(encodedAction);
    return a.type == Action.Type.PLAY_CARD && !"RACK".equals(a.arg(1)) ? a.arg(0) : null;   // (EPIC_ONEPASS: a Courier Rack card taken first is not the hand card)
  }

  @Override public Outcome outcome(Game g) {
    if (g.phase() != Game.Phase.OVER) return null;
    String why = g.endReason() != null ? g.endReason() : "banners";
    if (g.winner() == null && why.equals("draw")) return new Outcome(null, true, why, "log.night.draw");   // GX01 Night Withdrawal (Community option)
    return new Outcome(g.winner() == null ? null : g.winner().name(), false, why, why.equals("concession") ? "log.concedes" : "log.winsWith");
  }
  @Override public int banners(Game g, String side) { return g.banners(Side.valueOf(side)); }
  @Override public int target(Game g) { return g.bannersNeeded(); }
  @Override public Map<String, Integer> bannerReasons(Game g, String side) {
    Side s = Side.valueOf(side); Map<String, Integer> m = new TreeMap<>();
    List<Msg> l = g.bannerLog(s);
    for (Msg w : l) m.merge(reason(w.key), 1, Integer::sum);
    int held = g.banners(s) - l.size();   // temporary objective banners held now
    if (held > 0) m.merge("objective-held", held, Integer::sum);
    return m;
  }
  static String reason(String whyKey) {
    switch (whyKey) {
      case "why.eliminated": case "why.noRetreat": return "unit";
      case "why.casualty": case "why.hitByFire": case "why.hitInMelee": case "why.caughtEscaping": return "leader";
      case "why.objective": return "objective";
      case "why.exited": return "exit";
      default: return whyKey.startsWith("why.") ? whyKey.substring(4) : whyKey;
    }
  }

  /** Tactician cards played (by card), and the seats of a team game. */
  @Override public Map<String, Object> extra(Game g) {
    Map<String, Object> m = new LinkedHashMap<>();
    Map<String, Integer> tac = new TreeMap<>();
    for (String e : g.encodedHistory()) {
      Action a = Action.decode(e);
      if (a.type == Action.Type.RESPOND && a.arg(0) != null && a.arg(0).startsWith("TAC:")) tac.merge(a.arg(0).split(":")[1], 1, Integer::sum);
    }
    if (!tac.isEmpty()) m.put("tacticianPlayed", tac);
    // Manual (#282): the actions played with a side in Manual ("Manual at actions n–m"), and whether supervised
    List<String> spans = g.manualSpans();
    if (!spans.isEmpty()) {
      boolean sup = false; for (String e : g.encodedHistory()) { Action a = Action.decode(e); if (a.type == Action.Type.OVERRIDE && a.args.size() > 3 && "MANUAL".equals(a.arg(1)) && "2".equals(a.arg(3))) sup = true; }
      Map<String, Object> man = new LinkedHashMap<>(); man.put("actions", spans); man.put("supervised", sup); m.put("manual", man);
    }
    if (g.players() > 2) m.put("tablePlayers", g.tablePlayers());
    Map<String, Object> it = g.inspiredStats();   // Inspired Tacticians playtest logging (option IT6)
    if (!it.isEmpty()) m.put("inspiredTacticians", it);
    return m;
  }
}

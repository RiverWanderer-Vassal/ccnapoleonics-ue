// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;

import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * A scenario in a small line-based text format, e.g.
 * <pre>
 * name: Rolica (French First Position)
 * board: 13 9
 * side: TOP British BRITISH cards=6 first commander=Wellesley
 * side: BOTTOM French FRENCH cards=5 commander=Delaborde
 * banners: 5
 * terrain: FOREST 2,2 5,3
 * unit: TOP PORTUGUESE LN 1,1
 * leader: TOP BRITISH Wellesley 6,1
 * objective: TOP turnstart 3,9 12,9
 * note: The entire river is fordable.
 * </pre>
 */
public final class Scenario {
  public String name = "", date = "", notes = "", code = "", collection = "Other";
  /** Browser metadata: campaign, designer, official (GMT published) or community (published on commandsandcolors.net). */
  public String campaign = "", designer = "";
  public boolean official = true;
  /** Hexes no piece may enter or retreat into. */
  public final Set<Hex> closed = new LinkedHashSet<>();
  /**
   * GX02 Prussian Flank March. flankmarch: SIDE dice=N path=hexes (the marker's route, from the side's own baseline to the
   * enemy's); flankarea: hexes (closed until the march's units deploy; then part of the board). Units and Leaders whose
   * hex is "flank" wait off the battlefield and deploy there; "marker" ones (the marker unit and its Leader) go to the
   * end of the path; "counter" ones are the enemy's reinforcement, placed on or next to the counterdeploy: hexes.
   */
  public Side flankSide; public int flankDice = 4;
  public final List<Hex> flankPath = new ArrayList<>(), counterHexes = new ArrayList<>();
  public final Set<Hex> flankArea = new LinkedHashSet<>();
  /** The year of the battle (from the date), or 0. */
  public int year() { java.util.regex.Matcher m = java.util.regex.Pattern.compile("(1[78]\\d\\d)").matcher(date); return m.find() ? Integer.parseInt(m.group(1)) : 0; }
  public int cols = 13, rows = 9, banners = 5;
  public final EnumMap<Side, String> sideName = new EnumMap<>(Side.class);
  public final EnumMap<Side, Nation> sideNation = new EnumMap<>(Side.class);
  public final EnumMap<Side, Integer> cards = new EnumMap<>(Side.class);
  public final EnumMap<Side, String> commander = new EnumMap<>(Side.class);
  /** side: … relieved=N:Name: at the end of the side's Nth turn another commander in chief takes over, in name and
   *  portrait only (GG07: Victor holds the line until Napoleon arrives; Mark, 2 Jan 2027). {N, name}; see {@link Game#commander}. */
  public final EnumMap<Side, String[]> relieved = new EnumMap<>(Side.class);
  /** A side's commanders in chief in order, for the notes and the search ("Victor, Napoleon Bonaparte"), or null. */
  public String commanders(Side sd) { String c = commander.get(sd); String[] r = relieved.get(sd); return r == null ? c : c + ", " + r[1]; }
  /** Commander-in-chief portrait image per side (from Source Files/Leaders, e.g. ldr_FRA_Delaborde.png). */
  public final EnumMap<Side, String> portrait = new EnumMap<>(Side.class);
  /** Optional historical (Wikimedia, public domain) portrait per side. */
  public final EnumMap<Side, String> historical = new EnumMap<>(Side.class);
  public Side first = Side.TOP;
  public final Map<Hex, Terrain> terrain = new LinkedHashMap<>();
  public final Map<Hex, String> labels = new LinkedHashMap<>();
  /** Extended Grand Battle maps: where the dotted lines are (doubled x), and the board picture. */
  public int[] grandLines; public String boardArt;
  /** A label naming a feature over several hexes: drawn at the middle of them (keyed by the label's hex). */
  public final Map<Hex, List<Hex>> labelSpans = new LinkedHashMap<>();
  public final List<String[]> units = new ArrayList<>();   // side, nation, code, hex
  /**
   * The armies a side fields, from its units on the map: the main army first (most units), then the others. Minor
   * contingents are already folded into the army whose box or army card they come from (KGL and Brunswickers are
   * British, and so on), so these are only the armies with their own CCN box or card. Mark, 3 Nov 2026: used for
   * sorting and grouping; the published side name is kept as printed.
   */
  public List<Nation> armies(Side s) {
    Map<Nation, Integer> n = new EnumMap<>(Nation.class);
    for (String[] u : units) if (Side.valueOf(u[0]) == s) n.merge(Nation.valueOf(u[1]), 1, Integer::sum);
    List<Nation> l = new ArrayList<>(n.keySet());
    l.sort((a, b) -> n.get(b) - n.get(a) != 0 ? n.get(b) - n.get(a) : a.compareTo(b));
    if (l.isEmpty() && sideNation.get(s) != null) l.add(sideNation.get(s));
    return l;
  }
  /** The side fielding French units (the module's "French" role; the other side is "Allies"), or null if neither. */
  public Side frenchSide() { for (Side s : Side.values()) if (armies(s).contains(Nation.FRENCH)) return s; return null; }
  public final List<String[]> leaders = new ArrayList<>(); // side, nation, name, hex
  /** Victory Banner objectives (each hex / group / majority / clear of the enemy; temporary or permanent). */
  public final List<Objective> objectives = new ArrayList<>();
  /** Hexes of objectives a side can gain (for the board's banner markers; BOTH sides when shared). */
  public final EnumMap<Side, List<Hex>> turnStartObjectives = new EnumMap<>(Side.class);
  /** Evaluate objectives for both sides when the battle starts (e.g. Jena: the Prussians start holding the towns). */
  public boolean objectivesAtStart;
  /** Units that may exit the battlefield from their own baseline for banners. */
  public final List<Exit> exits = new ArrayList<>();
  /** National rules in force: Iron Will counters, Guerrilla counters (start/pool), Mother Russia roll, Battalion Mass. */
  public final EnumMap<Side, Integer> ironWill = new EnumMap<>(Side.class);
  /** Tactician cards each side starts with (GMT deck): the scenario notes, or the Commander Tactician Rating card. */
  public final EnumMap<Side, Integer> tactician = new EnumMap<>(Side.class);
  /** deck: BASE: the scenario is played with the base (blue) deck only, no GMT expansion rules or Community options (GG00, a teaching scenario). */
  public boolean baseDeckOnly;
  /** Grand Battles: each Corps Commander's starting Command cards, Tactician cards, Mother Russia dice, Iron Will and
   *  Guerrilla counters (Battle Notes), by side and section (as that side sees it). */
  public final EnumMap<Side, EnumMap<Board.Flank, Map<String, Integer>>> corps = new EnumMap<>(Side.class);
  public boolean grand() { return cols >= 26; }
  /**
   * The GMT box this scenario needs: 0 the Base Game, 1 to 7 the expansions (Mark, 27 Nov 2026, for the Discord picture:
   * "display a different box depending on what box the official scenario is - or for unofficial - the box for the main
   * army, or epic or grand battles if it is one of those formats, or the standard box as a fallback"). A scenario from a
   * GMT book is that book's box; any other (Community) is its format's box, by the browser's formats (Grand Battles
   * from 26 columns, EPIC from 20), else the expansion of its largest expansion army, else the Base Game.
   */
  public int box() {
    if ("Base Game".equals(collection)) return 0;
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("^Expansion #(\\d)").matcher(collection == null ? "" : collection);
    if (m.find()) return Integer.parseInt(m.group(1));
    if (cols >= 26) return 7;
    if (cols >= 20) return 6;
    Map<Nation, Integer> n = new EnumMap<>(Nation.class);
    for (String[] u : units) n.merge(Nation.valueOf(u[1]), 1, Integer::sum);
    int best = 0, most = 0;
    for (Map.Entry<Nation, Integer> e : n.entrySet()) {
      int b = expansionOf(e.getKey());
      if (b > 0 && e.getValue() > most) { best = b; most = e.getValue(); }
    }
    return best;
  }
  /**
   * The GMT boxes a game of this scenario uses (Mark, 24 Dec 2026: "Gmt requir[e] a player to have the game", "One
   * player"; the boxes a player owns are asked in the Quick setup): always the Base Game (0); a GMT book's scenario, its
   * book's box; the expansion of every army on the map (1 Spanish, 2 Russian, 3 Austrian, 4 Prussian); Generals, Marshals
   * & Tacticians (5) when the game is played with GMT's green deck and Tactician cards ({@code gmtDeck}; a scenario's
   * Tactician counts are only for that deck); EPIC
   * (6) on an EPIC board, The Grand Battles (7) on a Grand Battles board, and Expansion #5 for either (Mark, 24 Dec 2026);
   * a unit whose blocks come in another box adds that box ({@link #INVENTORY}). Community rules (Inspired Tacticians, The
   * Grumblers ...) need no box. Sorted, smallest first.
   */
  public java.util.SortedSet<Integer> boxesNeeded(boolean gmtDeck) {
    java.util.SortedSet<Integer> b = new java.util.TreeSet<>();
    List<java.util.SortedSet<Integer>> needs = boxNeeds(gmtDeck);
    for (java.util.SortedSet<Integer> n : needs) if (n.size() == 1) b.addAll(n);
    for (java.util.SortedSet<Integer> n : needs) if (java.util.Collections.disjoint(n, b)) b.add(n.first());   // a unit in several boxes: one already needed will do
    return b;
  }
  /** What a game of this scenario needs, each as the boxes any one of which will do (a unit type that comes in more than
   *  one box, e.g. French Lancers in Expansions #1, #4 and #7). */
  public List<java.util.SortedSet<Integer>> boxNeeds(boolean gmtDeck) {
    List<java.util.SortedSet<Integer>> l = new ArrayList<>();
    l.add(one(0));
    if (official) l.add(one(box()));
    for (Side s : Side.values()) for (Nation n : armies(s)) { int e = expansionOf(n); if (e > 0) l.add(one(e)); }
    // units that can come on during play too (arrivals, reinforcement rolls; entry: groups are already unit: lines),
    // and the Leaders of armies with no unit set out (coordinator, 24 Dec 2026: GG02's Prussians arrive on turn 10)
    Set<String> types = new java.util.TreeSet<>(); for (String[] u : units) types.add(blocks(code, u[1], u[2]));
    Set<Nation> more = EnumSet.noneOf(Nation.class);
    for (Arrival a : arrivals) { more.add(a.nation); for (String c : a.units) types.add(blocks(code, a.nation.name(), c)); }
    for (Reinforce r : reinforce.values()) { more.add(r.nation); for (String c : r.table.values()) types.add(blocks(code, r.nation.name(), c)); }
    for (String[] ld : leaders) try { more.add(Nation.valueOf(ld[1])); } catch (IllegalArgumentException x) { }
    for (Nation n : more) { int e = expansionOf(n); if (e > 0) l.add(one(e)); }
    for (String t : types) { Map<Integer, Integer> in = INVENTORY.get(t); if (in != null && !in.isEmpty()) l.add(new java.util.TreeSet<>(in.keySet())); }
    // terrain (Mark, 24 Dec 2026: "Do terrain as well, except for farmhouse"): each tile kind from the boxes that hold it
    Set<String> tiles = new java.util.TreeSet<>();
    for (Board.Terrain t : terrain.values()) tiles.add(t.name());
    for (String[] r : riverTiles.values()) if (r[0].startsWith("tile_RiverFork")) tiles.add("RIVER_FORK_Y");
    for (Map.Entry<Hex, List<String>> e : fieldWorks.entrySet()) {
      int n = e.getValue().size(); Board.Terrain under = terrain.get(e.getKey());
      String on = under == Board.Terrain.HILL || under == Board.Terrain.RUGGED_HILL ? "_HILL" : under == Board.Terrain.FOREST ? "_FOREST" : under == Board.Terrain.TOWN ? "_TOWN" : "";
      tiles.add(n <= 2 ? "FW2" + on : n == 3 ? "FW3" + (on.equals("_HILL") ? on : "") : "FW4" + (on.equals("_HILL") ? on : ""));
    }
    for (String t : tiles) { java.util.SortedSet<Integer> in = TILES.get(t); if (in != null) l.add(in); }
    if (gmtDeck && !baseDeckOnly) l.add(one(5));
    if (cols >= 26) l.add(one(7)); else if (cols >= 20) l.add(one(6));
    if (cols >= 20) l.add(one(5));   // Mark, 24 Dec 2026: "no expansion 5 means no epic or gb either"
    return l;
  }
  static java.util.SortedSet<Integer> one(int b) { java.util.SortedSet<Integer> s = new java.util.TreeSet<>(); s.add(b); return s; }
  /** The boxes still missing for a player who owns {@code owned}: for each need not met, its first box. Empty: playable. */
  public java.util.SortedSet<Integer> boxesMissing(Set<Integer> owned, boolean gmtDeck) {
    java.util.SortedSet<Integer> m = new java.util.TreeSet<>();
    for (java.util.SortedSet<Integer> n : boxNeeds(gmtDeck)) if (java.util.Collections.disjoint(n, owned) && java.util.Collections.disjoint(n, m)) m.add(n.first());
    return m;
  }
  /**
   * Units by box, from Mark's sheets inventory (CCN_Units_Terrain_V5.4, "Units by Expansion"; Mark, 24 Dec 2026:
   * "Rocket battery is only in exp 5 though. There are several instances like that which you can look up on the sheets
   * inventory"): nation.code to {box: units}. A type not listed (the Swiss, Garrisons) adds no box beyond its army's.
   */
  /**
   * Terrain tiles by box, from the same sheet ("Terrain by Type"; the Austrian expansion's replacement tiles, sent with
   * Expansion #4, count for both #3 and #4): each tile kind not in the Base Game, to the boxes that hold it. The Walled Farm adds
   * no box (Mark, 24 Dec 2026: "except for farmhouse- as that can be a special rule that allows a unit on a town hex to
   * ignore a flag"). FW2/FW3/FW4: Field Works by the sides they cover, on a hill, in a forest or on a town; three
   * sides on open ground or a hill are in the Base Game. A frozen lake is a Lake tile; tile_RiverFork the River Fork (Y).
   */
  static final Map<String, java.util.SortedSet<Integer>> TILES = new java.util.HashMap<>();
  static {
    String[][] t = { { "MARSH", "2,3,4,5" }, { "CHURCH", "2,3,4,5,6" }, { "ORCHARD", "5" }, { "WALLED_GARDEN", "3,4,5,6" },
      { "LAKE", "2,3" }, { "FROZEN_LAKE", "2,3" }, { "CASTLE", "3,4" }, { "RIVER_FORK_Y", "3,4" },
      { "FW2", "1,2,3,4" }, { "FW2_HILL", "1,2,3,4" }, { "FW2_FOREST", "2,3,4" }, { "FW2_TOWN", "2,3,4" }, { "FW4", "1,3,4,5,7" }, { "FW4_HILL", "1,2,3,4,7" } };
    for (String[] x : t) { java.util.SortedSet<Integer> b = new java.util.TreeSet<>(); for (String n : x[1].split(",")) b.add(Integer.parseInt(n)); TILES.put(x[0], b); }
  }
  /** The blocks a unit is played with, as nation.code in {@link #INVENTORY}: its own, or the stand-in its scenario names
   *  (Mark's sheets, "Units by Scenario"; Mark, 24 Dec 2026, of the Swiss: "right for the scenario but wrong for the
   *  blocks"): Bailén's Swiss on line blocks of the Base Game (French Swiss British, Spanish Swiss Portuguese), Quatre
   *  Bras (EPIC21)'s Allied contingent on Prussian (gray) blocks. */
  public static String blocks(String scenario, String nation, String type) {
    String k = nation + "." + type;
    if ("FRENCH.SW".equals(k)) return "BRITISH.LN";
    if ("SPANISH.SW".equals(k)) return "PORTUGUESE.LN";
    if ("EPIC21".equals(scenario) && "PORTUGUESE".equals(nation)) return "PRUSSIAN." + type;
    return k;
  }
  public static final Map<String, Map<Integer, Integer>> INVENTORY = new java.util.HashMap<>();
  static {
    String inv =
      "AUSTRIAN.CU=3:4 AUSTRIAN.FA=3:3,6:1 AUSTRIAN.GR=3:5 AUSTRIAN.GRZ=3:4 AUSTRIAN.HA=3:2 AUSTRIAN.HC=3:1,6:1 " +
      "AUSTRIAN.LC=3:4,6:1,7:1 AUSTRIAN.LN=3:11,6:5,7:4 AUSTRIAN.LNCR=3:1 AUSTRIAN.LT=3:2,6:1 AUSTRIAN.MC=7:3 " +
      "AUSTRIAN.MI=3:3,6:1,7:1 BRITISH.FA=0:3,7:1 BRITISH.GG=0:2 BRITISH.GHC=0:1 BRITISH.GR=0:1,6:1 BRITISH.HA=0:2 " +
      "BRITISH.HC=0:4 BRITISH.HI=7:2 BRITISH.LC=0:6,5:4 BRITISH.LN=0:9,5:3,6:3,7:5 BRITISH.LT=0:2,6:1,7:1 " +
      "BRITISH.RB=5:1 BRITISH.RL=0:2 FRENCH.CU=0:2,3:4 FRENCH.FA=0:3,3:1,4:1,7:1 FRENCH.GFA=0:1,2:1 FRENCH.GHA=5:1 " +
      "FRENCH.GHC=0:1,5:1 FRENCH.GLC=1:2,4:1 FRENCH.GR=0:1,1:2,3:1 FRENCH.HA=0:2,4:1 FRENCH.HC=0:2,1:4,3:2,4:4 " +
      "FRENCH.LC=0:3,1:2,3:1,4:3 FRENCH.LN=0:10,1:4,2:2,3:2,4:1,6:3,7:3 FRENCH.LNCR=1:1,4:1,7:1 FRENCH.LT=0:5,6:4 " +
      "FRENCH.MI=0:2,7:1 FRENCH.OG=0:1,2:3,4:2 FRENCH.YG=0:1,2:2,4:2 PORTUGUESE.FA=0:2 PORTUGUESE.HC=0:2 " +
      "PORTUGUESE.LC=0:2,7:1 PORTUGUESE.LN=0:6,5:1 PORTUGUESE.LT=0:2,5:1,7:2 PORTUGUESE.MI=0:1,7:4 " +
      "PRUSSIAN.CU=4:2,5:1 PRUSSIAN.FA=4:4,6:1 PRUSSIAN.GG=4:1 PRUSSIAN.GR=4:2,6:1 PRUSSIAN.HA=4:2 PRUSSIAN.HC=4:3 " +
      "PRUSSIAN.LC=4:3,7:1 PRUSSIAN.LN=4:9,6:2,7:1 PRUSSIAN.LNCR=4:1,7:1 PRUSSIAN.LT=4:5 PRUSSIAN.MI=4:4 " +
      "PRUSSIAN.MLNCR=4:3 PRUSSIAN.RI=4:5,6:2 RUSSIAN.COS=2:3,7:2 RUSSIAN.CU=2:2 RUSSIAN.FA=2:4,7:3 RUSSIAN.GCU=7:1 " +
      "RUSSIAN.GFA=2:1 RUSSIAN.GG=2:2,6:2 RUSSIAN.GHA=6:1 RUSSIAN.GHC=2:1 RUSSIAN.GLC=2:1,6:1 RUSSIAN.GLT=2:2 " +
      "RUSSIAN.GR=2:4,6:1 RUSSIAN.HA=2:1,5:1 RUSSIAN.HC=2:2,7:1 RUSSIAN.LC=2:3,5:1,7:1 RUSSIAN.LN=2:9,6:2,7:4 " +
      "RUSSIAN.LNCR=5:1 RUSSIAN.LT=2:6 RUSSIAN.MI=2:2,7:1 RUSSIAN.MLNCR=5:2 SPANISH.CU=1:1 SPANISH.FA=1:3 " +
      "SPANISH.GR=1:2,7:2 SPANISH.HC=1:5,7:1 SPANISH.LC=1:7 SPANISH.LN=1:12 SPANISH.LT=1:3 SPANISH.MI=1:3,7:1 ";
    for (String e : inv.trim().split(" +")) {
      int i = e.indexOf('='); Map<Integer, Integer> m = new java.util.TreeMap<>();
      for (String x : e.substring(i + 1).split(",")) { String[] kv = x.split(":"); m.put(Integer.parseInt(kv[0]), Integer.parseInt(kv[1])); }
      INVENTORY.put(e.substring(0, i), m);
    }
  }
  /** The expansion that brings this nation's army (0: the Base Game's French, British and Portuguese). */
  public static int expansionOf(Nation n) {
    switch (n) { case SPANISH: return 1; case RUSSIAN: return 2; case AUSTRIAN: return 3; case PRUSSIAN: return 4; default: return 0; }
  }
  public final EnumMap<Side, int[]> guerrilla = new EnumMap<>(Side.class);
  public final EnumMap<Side, Set<String>> motherRussia = new EnumMap<>(Side.class);
  public final Set<Side> battalionMass = EnumSet.noneOf(Side.class);
  /** Does the side field units of this nation (the order of battle's units)? */
  public boolean hasNation(Side s, String nation) { for (String[] u : units) if (u[0].equals(s.name()) && u[1].equals(nation)) return true; return false; }
  /** Does the side field Austrian Line Infantry (Battalion Mass in every scenario from FIX_1111)? */
  public boolean austrianLine(Side s) {
    for (String[] u : units) if (u[0].equals(s.name()) && u[1].equals("AUSTRIAN") && u[2].equals("LN")) return true;
    return false;
  }
  /** Battalion Mass for the side in a new game: the scenario's line, or any side with Austrian Line Infantry. */
  public boolean battalionMassNew(Side s) { return battalionMass.contains(s) || austrianLine(s); }
  /** Field works: hex -> fortified hexsides (screen directions E, NE, NW, W, SW, SE). */
  public final Map<Hex, List<String>> fieldWorks = new LinkedHashMap<>();
  /** breach: HEX DIRS (NC03 Saragossa, "the six breaches"): a unit on the hex has no terrain or Field Works benefit
   *  against a battle through these hexsides; the hex is open ground on that side. */
  public final Map<Hex, List<String>> breaches = new LinkedHashMap<>();
  /** The special rule's own name for the terrain on h, when a rule gives it one ("The Fortress of Almeida is treated as a
   *  town"): the hex's place name, when a rule says that place "is treated as" or "is played as" another terrain; else null
   *  (core TerrainByRule, "named by the rule"; B006, BH05, M513, S108). */
  public String ruleNamed(Hex h, String label) {
    if (h == null || label == null || label.trim().isEmpty()) return null;
    java.util.regex.Pattern p = java.util.regex.Pattern.compile("(?i)\\b(the\\s+)?" + java.util.regex.Pattern.quote(label.trim()) + "\\s+is\\s+(treated|played)\\s+as\\b");
    for (String r : specialRules) if (p.matcher(r).find()) return label.trim();
    return null;
  }
  /** Does a special rule change what the terrain on h does in this battle, beyond the tile it is laid as (core
   *  TerrainByRule, "effect changed": the hover marks it "In this battle")? */
  public boolean ruleChanged(Hex h, Board.Terrain tile) {
    if (h == null) return false;
    WaterRule w = waterRules.get(h);
    if (w != null && !(w.stop.size() == 3 && w.battle.size() == 3 && w.impassable.isEmpty() && w.out.isEmpty() && !w.meleeOnly && !w.breakCharge && !w.breakBayonet && !w.chargeOut && !w.intoAll && !w.adjOnly && !w.noLos)) return true;
    if (w == null && tile == Board.Terrain.FORDABLE_RIVER && (streamsFree || streamsNoStop || streamsNoReduction)) return true;
    if (tile == Board.Terrain.FORD && "free".equals(fords)) return true;
    return steepHills.contains(h) || breaches.containsKey(h) || h.equals(barricadeHex);
  }
  /** Is th breached on the side toward ah (the hexside an attack from ah comes through)? */
  public boolean breached(Hex th, Hex ah) {
    List<String> d = th == null || ah == null ? null : breaches.get(th);
    if (d == null) return false;
    Hex best = null; int bd = 99;
    for (String x : d) { Hex n = Board.step(th, x); if (n == null) continue; if (n.equals(ah)) return true; int dd = Board.distance(n, ah); if (dd < bd) bd = dd; }
    if (Board.distance(th, ah) <= 1) return false;
    // ranged: through the breached side when that side is the nearest way toward the attacker
    int min = 99; for (String x : new String[] { "E", "NE", "NW", "W", "SW", "SE" }) { Hex n = Board.step(th, x); if (n != null) min = Math.min(min, Board.distance(n, ah)); }
    return bd == min;
  }
  /** Scenario-specific unit rules, e.g. "swiss BOTTOM 2": when 2 French Swiss units are eliminated the rest leave. */
  public final List<String[]> unitRules = new ArrayList<>();
  /** Explicit river tiles from the published setups: hex -> {image, rotation in 60° steps counter-clockwise}. */
  public final Map<Hex, String[]> riverTiles = new LinkedHashMap<>();
  /** Fords: "stop" (stop, no battle reduction) or "free" (no restriction). */
  /** "streams: free": fordable rivers do not stop movement and battling into them is not reduced (out still -1). */
  public boolean streamsFree;
  /** streams: noreduction — fords stop movement but cause no battle reduction (e.g. MM11 Jemappes). */
  public boolean streamsNoReduction;
  /** streams: nostop (SCEN_1231): streams do not stop movement; their battle reductions stay. */
  public boolean streamsNoStop;
  public String fords = "stop";
  /** side: ... deal=N: the Commander in Chief is dealt N cards and discards down to his hand size (GX01 French: deal 7, discard 1). */
  public final EnumMap<Side, Integer> deal = new EnumMap<>(Side.class);
  /** scoutkeep: SIDE: after a Scout, the side draws two cards, keeps both and discards one from its hand (GX01 Napoleon). */
  public final Set<Side> scoutKeep = EnumSet.noneOf(Side.class);
  /** iconic: SIDE NAME: the side's Commander in Chief is an Iconic Commander (Grand Battles rule book 2025, section 6;
   *  the scenario's Battle Notes say "(Iconic)"): NAPOLEON, WELLINGTON, BLUCHER, ARCHDUKE (Charles or John) or KUTUZOV.
   *  Applied in games started from 0.1.74 (option ICONIC); a scenario's own lines (deal=, scoutkeep:, redeploy:,
   *  motherrussiabonus:) take precedence. */
  public final EnumMap<Side, String> iconic = new EnumMap<>(Side.class);
  /** motherrussiabonus: SIDE N: dice added to each Mother Russia roll (GX01: Kutuzov, iconic, +1). */
  public final EnumMap<Side, Integer> motherRussiaBonus = new EnumMap<>(Side.class);
  /** motherrussiacic: SIDE N: Mother Russia dice the Commander in Chief adds, assigned to any section (MD09, MD10, MD11's
   *  battle notes, "+2 assigned by the CiC to any section"): with the dice divided between commanders he hands each one to a
   *  commander with Russian units; with one roll for the side they are added to it. */
  public final EnumMap<Side, Integer> motherRussiaCic = new EnumMap<>(Side.class);
  /** motherrussiareroll: SIDE FACE...: die results rolled again, once, in each Mother Russia roll (BH07, "roll 4 dice and
   *  reroll sword results": SABRE). */
  public final EnumMap<Side, Set<String>> motherRussiaReroll = new EnumMap<>(Side.class);
  /** redeploy: SIDE N: before the battle, that side's Iconic Commander may relocate his units up to N hexes in total
   *  (EPIC21 Quatre Bras: Wellington, as in the Waterloo Grand Battle; Mark, 4 Nov 2026). */
  public final EnumMap<Side, Integer> redeploy = new EnumMap<>(Side.class);
  /** scoutbanner: SIDE: time pressure (EPIC21): a Scout card may take a Permanent Victory Banner instead of the second
   *  card (the side draws one card; the card's Corps Command Stars unused), never for the winning banner. */
  public final Set<Side> scoutBanner = EnumSet.noneOf(Side.class);
  /** scoutbanner: SIDE final: the scenario's own words let that banner be the winning one (EPIC05 and GB05 "racing
   *  against time", FG01: no exception written; the formal Time Pressure Objective has it). SCEN_1214. */
  public final Set<Side> scoutBannerFinal = EnumSet.noneOf(Side.class);
  /** scoutvb: SIDE: the side gains a Permanent Victory Banner for each Scout card it plays, the card played as printed
   *  and its cards drawn as usual, the winning banner too (A318, P407, P420 as written, before GMT's formal Time
   *  Pressure Objective: Mark, 14 Dec 2026). SCEN_1214. */
  public final Set<Side> scoutVb = EnumSet.noneOf(Side.class);
  /** onthemove: yes: the Community Breakthrough maps' "on the move" orders (Breakthrough): Attack cards +1 unit, Probe and Scout +2. */
  public boolean onTheMove;
  /** M501 Sahagun: a banner for each enemy block eliminated, not for each unit. */
  public boolean blockBanners;
  /** honor: SIDE Name [replaces=Other] [offboard] [flipifl]: a Leader of Honor with the Inspired Tacticians option (IT6), in place of the
   *  scenario's leader when "replaces" is given ({side, name, replaced or null}). */
  public final List<String[]> honors = new ArrayList<>();
  /** itrule: the expansion's scenario rules with the IT6 option (EPIC21: marchsquare squareflag). */
  public final Set<String> itRules = new TreeSet<>();
  /** nightwithdrawal: SIDE major=HEXES plural=HEXES thresholds=BOTH,PLURAL,MAJOR bonus=MAJOR,PLURAL (GX01, with the
   *  NIGHT_WITHDRAWAL Community option): the side that may turn a defeat into a draw (see Community). */
  public String[] night;
  /** noshortsupply: SIDE hexes: a Short Supply card may not be played against that side's units on these hexes (GX01 Great Redoubt). */
  public final Map<Hex, Side> noShortSupply = new HashMap<>();
  /**
   * waterrule: a watercourse's own rules, hex by hex, overriding the tile's (GX01's Kolocha fords and the Semenovka):
   * "waterrule: [name=Semenovka] stop=ARMS battle=ARMS hexes..." where ARMS is a comma list of INFANTRY, CAVALRY,
   * ARTILLERY, or all / none. stop: the arms whose movement it stops; battle: the arms that battle as from (and into) a
   * fordable river there. "meleeonly": battling out of it is reduced in melee only (EPIC21 Quatre Bras: "in melee
   * battling into or out is at -1 die").
   */
  public static final class WaterRule {
    public final Set<Types.Arm> stop, battle;
    public boolean meleeOnly;
    /** into=all: every battle into it is at -1 die, ranged fire too (BH02 the creek: "units battling out or into will have
     *  -1 die"; SCEN_1116). Otherwise only melee and cavalry, as a fordable river. */
    public boolean intoAll;
    /** adjonly: only adjacent units may battle a unit there (no ranged fire from 2 hexes or more); nolos: units there do
     *  not block line of sight (MM15 the Ravine; SCEN_1123B). */
    public boolean adjOnly, noLos;
    /** EPIC scenarios (6 Nov 2026): "impassable=ARMS" arms that may not enter it (EPIC05 Raab: the Pancza for artillery);
     *  "out=ARM:N,..." battling out of it at -N for that arm, in place of the fordable-river reduction (EPIC05: cavalry -2);
     *  "breakcharge": a cavalry unit on it, or battling a unit on it, gains no Cavalry Charge dice (EPIC10, EPIC20). */
    public Set<Types.Arm> impassable = EnumSet.noneOf(Types.Arm.class);
    public final Map<Types.Arm, Integer> out = new EnumMap<>(Types.Arm.class);
    public boolean breakCharge;
    /** chargeout: with breakcharge, a cavalry unit that began its turn on the hex may still charge out of it (MB04 the
     *  Kolbenbach; SCEN_1118). */
    public boolean chargeOut;
    /** breakbayonet: a unit that moves through it breaks its Bayonet Charge: it moves and battles as normal, without the
     *  Guard's extra die (NC03 Saragossa, the Huerva). */
    public boolean breakBayonet;
    WaterRule(Set<Types.Arm> stop, Set<Types.Arm> battle) { this.stop = stop; this.battle = battle; }
  }
  public final Map<Hex, WaterRule> waterRules = new HashMap<>();
  /** steephill: hexes: hills that are entered as hills but battled more dearly (EPIC06 Talavera, the Sierra de Segurilla):
   *  Infantry -1 die battling up and hill to hill, Cavalry -2 dice battling up, down and hill to hill. */
  public final Set<Hex> steepHills = new HashSet<>();
  /** handloss: SIDE every=N min=M (EPIC16 Medellín): the side loses a Command card at random each time it has lost N more
   *  banners, until its hand (with the cards under its squares) is M; with one card left in hand, a square's card is
   *  taken instead (Richard Borg's FAQ: the square stays, no card comes back when it ends). */
  public final Map<Side, int[]> handLoss = new EnumMap<>(Side.class);
  /** squaremax: SIDE N (EPIC16): at most N Command cards placing the side's units in square at a time (Hasty Square is extra). */
  public final Map<Side, Integer> squareMax = new EnumMap<>(Side.class);
  /** leaderbanners: SIDE N (P404 Auerstädt): the side gains N banners (instead of 1) for each enemy leader eliminated. */
  public final Map<Side, Integer> leaderBanners = new EnumMap<>(Side.class);
  /** nobanners: SIDE (PF06 Corunna): the side gains no Victory Banners for eliminating enemy units or Leaders, and does not
   *  win on banners; it wins only another way (leaderwin:, an objective win). */
  public final Set<Side> noBanners = EnumSet.noneOf(Side.class);
  /** leaderwin: SIDE leader=NAME (PF06: Sir John Moore): the side wins at once when it eliminates that enemy Leader. */
  public final Map<Side, String> leaderWin = new EnumMap<>(Side.class);
  // ---- SCEN_1123B (docs/scenario-rules-status.md, the seventh pass)
  /** elimworth: BY worth=N [guard] [area=NAME] [leaders] [units]: an enemy piece of that kind (a Guard unit; on the area's
   *  hexes when eliminated) gives BY worth banners in place of one (JM02 the Imperial Guard, GG04 the left bank). */
  public static final class ElimWorth { public Side by; public int worth = 2; public boolean guard; public String area; public boolean leaders = true, units = true; }
  public final List<ElimWorth> elimWorth = new ArrayList<>();
  /** leaderoff: SIDE leader=NAME [discard=N] [banners=N]: when that Leader of the side leaves the battlefield (an exit, or
   *  a lone Leader off his baseline), the side discards N cards at random (GG04) or gains N banners (GG05). */
  public final Map<Side, Object[]> leaderOff = new EnumMap<>(Side.class);
  /** handcap: SIDE leader=NAME area=NAME max=N: once that Leader of the side has been on the area, the side holds at most N
   *  Command cards, discarding at random down to N (GG05: Napoleon over the Lindenau bridge, at most 4). */
  public final Map<Side, Object[]> handCap = new EnumMap<>(Side.class);
  /** noleaderoff: SIDE area=NAME: the side's lone Leaders on the area may not leave the battlefield (GG04 the left bank). */
  public final Map<Side, String> noLeaderOff = new EnumMap<>(Side.class);
  /** GG05: withdraw: SIDE anyedge (off any edge, after any retreat); anyretreat:; passfriendly:. */
  public boolean withdrawAny, anyRetreat, passFriendly;
  /** noclimb: SIDE from=SECTION area=NAME (GG01, Alexander's orders): the side's units that start their move (or attack)
   *  in that screen section may not enter the area. */
  public Object[] noClimb;
  /** fwwall: Fieldworks hexsides are impassable to movement, retreat and taking ground (MM15; SCEN_1123B). */
  public boolean fwWall;
  /** apammo: SIDE (PF03 Armour-Piercing Ammunition); sappers: (PF03, PF08: every infantry unit melees as with Sappers). SCEN_1123B. */
  public Side apAmmo; public boolean sappers;
  /** coordinated: (PF08 Coordinated Attack, once per game) and linecounter: (PF08 Line Counterattack). SCEN_1123B. */
  public boolean coordinated, lineCounter;
  /** dismounted: (AC02 Coruña) every cavalry unit fights on foot. SCEN_1123B. */
  public boolean dismounted;
  /** takelances: CODE VICTIM (YK02): a unit of type CODE that makes a VICTIM unit retreat in melee takes the Lancer rule. SCEN_1123B. */
  public String[] takeLances;
  /** offbattery: SIDE dice=N at=HEX targets=HEX+HEX (YK02 the Lobau battery): an off-board battery, ordered with one of the
   *  card's orders as though it stood at HEX, that fires N dice at an enemy unit on a target hex and cannot be attacked. SCEN_1123B. */
  public static final class OffBattery {
    public final Side side; public int dice = 2; public Hex at; public final List<Hex> targets = new ArrayList<>();
    OffBattery(Side side) { this.side = side; }
  }
  public OffBattery offBattery;
  /** shorefire: SIDE dice=N hexes=HEX+HEX (JM03 the flotilla): an enemy unit that enters one of the hexes is fired on at
   *  once with N dice, and again at the start of each of SIDE's turns while it stays there. SCEN_1123B. */
  public static final class ShoreFire {
    public final Side side; public int dice = 2; public final List<Hex> hexes = new ArrayList<>();
    ShoreFire(Side side) { this.side = side; }
  }
  public ShoreFire shoreFire;
  /** mrtwice: area=NAME [sabrecossack] (GG04): the Mother Russia roll made twice, once for the units in the area and once
   *  for the rest; with sabrecossack a sabre may place a Cossack unit instead of field works. SCEN_1123B. */
  public String mrZone; public boolean mrSabreCossack;
  /** evacuate: SIDE town=HEXES foebanners=N (PF04 the Spanish retreat): the side may not move onto its baseline row until
   *  the enemy holds a town hex or has N banners; from then on a unit of the side on that row leaves the battle at once
   *  (an exit, with the exit: line's banners). SCEN_1123B. {side, town hexes, banners}. */
  public Object[] evacuate;
  /** escape: SIDE leader=NAME escort=CODE route=HEX+HEX (PF01 Joseph's escape): at the start of each of the side's turns the
   *  Leader moves one hex along the route if the hex is empty (from its last hex he leaves the battlefield); he cannot be
   *  ordered; the escort unit next to him moves with him, keeping its place; an enemy unit on the next hex captures him
   *  when the escort is gone. SCEN_1123B. {side, leader, escort type, route}. */
  public Object[] escape;
  /** meleebonusleader: SIDE TYPE (BH15): the side's Conscripts of that type have the melee bonus when stacked with or
   *  next to a friendly Leader. */
  public String[] meleeBonusLeader;
  /** nodraw: SIDE N (AK01 Raab): the side draws no Command card at the end of its Nth turn. */
  public final Map<Side, Integer> noDraw = new EnumMap<>(Side.class);
  /** elimwin: SIDE ARM[+ARM...] N [hexes=a+b] [nocossack] [opt=OPTION] (S105 Somosierra, R207 Eylau, M507 Liebertwolkwitz):
   *  the side wins a Sudden Death Victory once it has eliminated N enemy units of those arms (together); each listed hex
   *  it occupies at the start of its turn counts as one more. nocossack: Cossack units do not count (M507: "Russian
   *  Cossacks do not count as cavalry"); opt=: only in games with that option (rules added after games were played).
   *  Entries: {Side, Set&lt;Arm&gt;, Integer, List&lt;Hex&gt;, Boolean nocossack, String option or null}. */
  public final List<Object[]> elimWins = new ArrayList<>();
  /** handgrow: SIDE draw=N upto=M (CK01 Sahagun, with SCEN_1110): at the end of its turn the side draws N cards in all
   *  (the usual card and N-1 more) while its hand is below M; {draw, upto}. */
  public final EnumMap<Side, int[]> handGrow = new EnumMap<>(Side.class);
  /** reinforce: (M509 Lindenau, with SCEN_1110) at the start of each turn of the side, before its Command card, a
   *  reinforcement roll of N dice: FACE:K=CODE gives a unit of that type when exactly K dice show that face (the most
   *  matching dice count), placed on the hex if no unit is there. */
  public static final class Reinforce {
    public final Side side; public final Nation nation; public Hex hex; public int dice = 3;
    public final Map<String, String> table = new LinkedHashMap<>();
    Reinforce(Side side, Nation nation) { this.side = side; this.nation = nation; }
  }
  public final EnumMap<Side, Reinforce> reinforce = new EnumMap<>(Side.class);
  /** ironwill: SIDE N prussian: the counters may be used by Prussian units only (M507: a Russian and Prussian army). */
  public final Set<Side> ironWillPrussian = EnumSet.noneOf(Side.class);
  /** barricade: HEX SIDE (EPIC22 Wavre, the bridge on the Dyle): the side's own units cross it freely; an enemy unit moving
   *  onto it stops; an enemy unit that starts its turn on it and is ordered may remove it instead of moving and battling,
   *  for a Permanent Victory Banner. An objective of kind "barricade" is worth its banners to the side while it stands. */
  public Hex barricadeHex; public Side barricadeSide;
  // ---- scenario rules of 11 Nov 2026 (option SCEN_1113; games begun before it replay as they were)
  /** tag: NAME hexes: the units that set up on these hexes form a named command (R216 Krasnoi: Davout's six Line
   *  Infantry units), for exit: tag=, exitcard: and tagbanners:. */
  public final Map<Hex, String> unitTags = new LinkedHashMap<>();
  /** exitcard: SIDE tag=NAME: SIDE loses one Command card from its hand, at random, each time an enemy unit of that
   *  command leaves the battlefield (R216: the Russian player, for each of Davout's Line units that exits). */
  public final EnumMap<Side, String> exitCard = new EnumMap<>(Side.class);
  /** tagbanners: SIDE tag=NAME per=N: SIDE gains one banner for every N enemy units of that command eliminated, and
   *  none for each one (R216: one for every two of Davout's Line units). */
  public final EnumMap<Side, String[]> tagBanners = new EnumMap<>(Side.class);
  /** firstcard: [exclude=CARD,CARD...]: S116 Vitoria. Before the first turn each player chooses a Command card face
   *  down; both are revealed and the side whose card orders the lowest printed number of units moves first (a tie: the
   *  side that moves first by the scenario's side: line). Each side must play its card on its first turn. The excluded
   *  cards may not be chosen. Null when the scenario has no such rule. */
  public Set<Card> firstCardExclude;
  /** flankforce: SIDE path=HEX+HEX+... banners=N scout=BOTH|TOP|BOTTOM leadership=SIDE: R204 Mohrungen. A marker of
   *  SIDE moves one hex along the path each time a Scout card is played (by the sides scout= names) or a Leadership card
   *  by leadership=; on the last hex SIDE gains N banners at once and the marker is removed. It cannot be eliminated and
   *  nothing on the hexes stops it. */
  public static final class FlankForce {
    public final Side side; public final List<Hex> path = new ArrayList<>(); public int banners = 3;
    public final Set<Side> scout = EnumSet.noneOf(Side.class), leadership = EnumSet.noneOf(Side.class);
    /** everyturn: it moves one hex in each of its side's movement phases instead (A317 the Baggage Train; SCEN_1114);
     *  blocked: it may not move into a hex with a unit of either side. */
    public boolean everyTurn, blocked;
    FlankForce(Side side) { this.side = side; }
  }
  public FlankForce flankForce;
  /** timeline: SIDE dice=N count=FACE|NOT:FACE (GG02, MD15; SCEN_1114): at the start of each of its turns the side rolls N
   *  dice for a reinforcement timeline: one step for each die showing FACE, or (NOT:FACE) one step when no die shows it.
   *  arrival: SIDE at=N nation=NATION units=CODE+CODE... [leader=Name] [ironwill=K] hexes=a+b+...: when the timeline
   *  reaches N, the side sets these up on free hexes of the zone (the Leader on one of them or alone; a unit with no free
   *  hex is lost) and gains K Iron Will counters; they may be ordered that turn. */
  public static final class Timeline {
    public final Side side; public int dice = 1; public Types.Face face = Types.Face.FLAG; public boolean not;
    Timeline(Side side) { this.side = side; }
  }
  public Timeline timeline;
  public static final class Arrival {
    public final Side side; public int at; public Nation nation; public final List<String> units = new ArrayList<>(); public String leader; public int ironWill;
    /** turn=N: the group arrives at the start of the side's Nth turn instead (KP01 Davout at French turn 4; SCEN_1115). */
    public int turn;
    /** endturn=N: at the end of the side's Nth turn instead (GG07 Desaix; SCEN_1115); adjacent: each unit next to one
     *  already placed ("4 adjacent hexes"); with=CODE: the Leader with the unit of that type. */
    public int endTurn; public boolean adjacent; public String with;
    /** trigger: the group sets up when the scenario's reachtrigger: is met (KB01; SCEN_1116). */
    public boolean trigger;
    /** overflow: when no marked hex is free, the hexes next to them (MD15: "in adjacent hexes, if there are not enough free hexes"). */
    public boolean overflow;
    /** firsthex: the marked hex a unit sets up on is the first hex of its move when it is ordered that turn (MD15: "Note,
     *  that the marked hexes count as first hex of movement"; Mark, 30 Nov 2026; Game.ARR_FIRSTHEX). */
    public boolean firstHex;
    /** cards=N: the group sets up as soon as the side plays its Nth Command card, before that card's orders (AS01:
     *  "Players count the number of Command Cards they play from their hand"; SCEN_1123B). drawcards=N, drawtac=N: the
     *  side draws that many extra Command / Tactician cards in that turn's End Phase; foediscard=N: the enemy discards that
     *  many Command cards at random at once. */
    public int cards, drawCards, drawTac, foeDiscard;
    /** leader=A+B: more Leaders with the group after the first (GG03: Blücher and Bülow; SCEN_1123B). */
    public final List<String> moreLeaders = new ArrayList<>();
    /** The group's Leaders, in set-up order. */
    public List<String> leaders() { List<String> l = new ArrayList<>(); if (leader != null) l.add(leader); l.addAll(moreLeaders); return l; }
    /** defer: a unit with no free marked hex enters on the side's next turn instead of being lost (AC03: "If the hexagons
     *  with the blue border are occupied, these units will enter on the next turn"; SCEN_1123B). */
    public boolean defer;
    public final List<Hex> hexes = new ArrayList<>();
    Arrival(Side side) { this.side = side; }
  }
  public final List<Arrival> arrivals = new ArrayList<>();
  /** Whether the battle has a unit of this army and one of these types, set out or as a possible reinforcement (an
   *  arrival or a reinforcement roll): an army variant is offered only when it would change something (Mark, 22 Nov 2026:
   *  Suvorov "specifically, Russian Line, Light or Militia Infantry ... also if those units are specified as possible
   *  reinforcements. Otherwise it does nothing"). */
  public boolean fields(Nation n, Collection<String> codes) {
    for (String[] u : units) if (u[1].equals(n.name()) && codes.contains(u[2])) return true;
    for (Arrival a : arrivals) if (a.nation == n) for (String c : a.units) if (codes.contains(c)) return true;
    for (Reinforce r : reinforce.values()) if (r.nation == n) for (String c : r.table.values()) if (codes.contains(c)) return true;
    return false;
  }
  /** balloon: SIDE (GG06 Fleurus, SCEN_1114): when a Scout card is played by either side, that side may at once view the
   *  enemy's whole hand. Null: none. */
  public Side balloon;
  /** movecap: ARM|ALL max=N [except=LGM,TACTICIAN] (SCEN_1115): units of that arm move at most N hexes, whatever the card
   *  (BH11, BH12 mud: artillery 1); except=LGM: not when ordered by La Grande Manoeuvre; except=TACTICIAN: a Tactician
   *  card's extra hexes still count (MM06 snow: 2, "except by La Grande Manoeuvre or a Tactician card"). {arm or null, max, lgm, tac}. */
  public final List<Object[]> moveCaps = new ArrayList<>();
  /** nochargethree: heavy cavalry may not move three hexes on a Cavalry Charge (BH11; SCEN_1115). */
  public boolean noChargeThree;
  // ---- SCEN_1116 (docs/scenario-rules-status.md, fourth pass); each read only in games with the option
  /** formation: SIDE tag=NAME leader=NAME (A319 Macdonald's formation): the tagged infantry units, while in contiguous
   *  hexes adjacent to the Leader, are all ordered when any is; they move one hex; only as many may battle as the card
   *  ordered of them; none may be ordered to break away. {side, tag, leader}, or null. */
  public String[] formation;
  /** afraid: SIDE NATION... (MD08 Gebora, afraid Spanish cavalry): a cavalry unit of those nations rolls a die before it
   *  attacks; on a flag it flees the battlefield (no banner). */
  public final Map<Side, Set<Nation>> afraid = new EnumMap<>(Side.class);
  /** reachtrigger: SIDE=N ... (KB01): the trigger arrivals ("arrival: ... trigger") of both sides set up at once when a
   *  unit of SIDE comes within N hex rows of the enemy's edge. Index: side ordinal, 0 none. */
  public final int[] reachTrigger = new int[2];
  /** artrange: N (EA02 Castricum): no artillery fires beyond N hexes. 0: none. */
  public int artRange;
  /** nostop: TERRAIN ARM... (EA02 the dunes: sand quarries do not stop infantry). */
  public final Map<Terrain, Set<Types.Arm>> noStop = new EnumMap<>(Terrain.class);
  /** fog: from=N (BH01 Caldiero): from the side's turn N (the game's turn count) each player rolls a die at the end of his
   *  turn; a flag lifts the fog. While it lasts units move at most 1 hex and ranged fire is at -1 die. 0: none. */
  public int fogFrom;
  /** scoutsection: SIDE (BH03 Landshut): the side may play a Scout card for 1 banner instead of its printed effects, once
   *  for each section. */
  public Side scoutSection;
  /** slowstart: SIDE (BH04 Blücher's slow start): before the battle the side sees the enemy's opening hand and has any of
   *  it discarded and redrawn (unseen). */
  public Side slowStart;
  /** paperchoice: SIDE CODE... (BH02 Dürenstein): before the battle, having seen its hand, the side chooses a unit of each
   *  code listed for Paper Strength (instead of a Mother Russia roll). */
  public Side paperSide; public final List<String> paperCodes = new ArrayList<>();
  /** scoutsupply: SIDE except=HEX+HEX (FG01 Alentejo): on a Scout the side may first Short Supply an enemy unit (not on
   *  those hexes), and then draws one card instead of the Scout's two. */
  public Side scoutSupply; public final List<Hex> scoutSupplyExcept = new ArrayList<>();
  // ---- SCEN_1117 (fifth pass); each read only in games with the option
  /** thinice: opt=OPTION (PS04 advanced rule): units on a frozen lake lose a block at the end of each player turn, and
   *  one for each frozen lake hex a retreat passes through. The option, or null. */
  public String thinIce;
  /** firereduce: hex=HEX [arm=ARM] [n=N] [melee]: battle into that hex at N dice fewer, ranged fire only unless melee
   *  (LC02 The Point redoubt: infantry fire, one die more); fw: only through its field works. {hex, arm or null, n, melee, fw}. */
  public final List<Object[]> fireReduce = new ArrayList<>();
  /** firstblock: SIDE (KB02 Évora): the side gains a banner when an enemy unit loses its first block (and another, as
   *  usual, when its last block goes). */
  public Side firstBlock;
  /** squaremove: SIDE (ML01): the side's ordered units in square may move one hex. */
  public Side squareMove;
  /** openingcard: SIDE CARD opt=OPTION (PS05 advanced rule): with the option the side's opening hand holds that card and
   *  the rest at random. {side, card, option}. */
  public Object[] openingCard;
  /** tacexchange: CARD,CARD... (MB02 Césanne): at the end of a turn one Tactician card of these may be exchanged for a
   *  fresh draw. */
  public final Set<Tactician> tacExchange = EnumSet.noneOf(Tactician.class);
  /** desert: SIDE opt=OPTION (ML01 optional rule): before the battle the side rolls a die per card in hand; each unit
   *  symbol costs a unit of that arm a block. */
  public final Map<Side, String> desert = new EnumMap<>(Side.class);
  /** raft: hex=HEX side=SIDE sabres=N to=TERRAIN (WO02 the raft bridge): the side's artillery may fire on the empty hex;
   *  N sabres in all destroy it (a banner; the hex becomes that terrain). {hex, side, n, terrain}. */
  public Object[] raft;
  /** firstroll: dice=N face=FACE tie=SIDE (E606): before the first turn each side rolls N dice; the most of FACE moves
   *  first. {n, face, tie side}. */
  public Object[] firstRoll;
  /** noretreat: SIDE (E606): the side's units do not retreat (a block for each flag they cannot ignore); a lone Leader
   *  who must retreat takes a casualty check and stays. */
  public Side noRetreat;
  /** retreatnearest: SIDE: the side's units retreat toward whichever baseline is nearer (E606, SCEN_1123). */
  public Side retreatNearest;
  /** militiasabre: SIDE (NC03): the side's militia score sabres in melee while in a building. loophole: SIDE (NC03): the
   *  side's infantry may move onto a town or church and battle, as with Loop-Hole Buildings. */
  public Side militiaSabre, loopHole;
  /** PF02 London. sideways: played from left to right (Board.sideways). elite: SIDE CODES: a unit next to one of the side's
   *  units of these types battles with 1 die more. londondef: SIDE: the side's unit in a fortification (a Field Works hex)
   *  ignores the first hit of an artillery attack. explosive: SIDE...: the side's artillery firing at a unit not in a
   *  fortification, scoring a hit, takes 1 block from each unit next to the target. reserveorder: SIDE: a card ordering 4 or
   *  more units orders 1 Infantry unit more, in any section. breakline: SIDE: a unit of the side that makes an enemy unit
   *  in a fortification retreat or eliminates it may take its hex and battle again. palaceguard: SIDE HEX: while no enemy
   *  unit holds the hex, the side's units in it and next to it ignore the first hit of each attack. merge: SIDE...: two of
   *  the side's adjacent units of one type with 2 blocks or fewer may join at the start of its turn (no combat that turn). */
  public boolean sideways;
  public final Map<Side, Set<String>> elite = new EnumMap<>(Side.class);
  public Side londonDef, reserveOrder, breakLine;
  public final Set<Side> explosive = EnumSet.noneOf(Side.class), merge = EnumSet.noneOf(Side.class);
  public Object[] palaceGuard;
  /** citywin: SIDE turn=N HEXES (NC03 Saragossa): when the enemy's Nth turn ends with none of its units on these hexes
   *  (the city), the side wins at once. {side, N, hexes}. */
  public Object[] cityWin;
  /** artminus: (BH10) artillery battles at one die less except in melee; infnofire: infantry may not fire at range. */
  public boolean artMinus, infNoFire;
  /** redraw: CARD... (BH10): a drawn card of these is discarded and another drawn. */
  public final Set<Card> redraw = EnumSet.noneOf(Card.class);
  /** meleebonusnear: SIDE CODE (BH05): those units get their melee die against infantry only with or next to a Leader. */
  public String[] meleeBonusNear;
  /** tacmove: SIDE opt=OPTION (MM11 optional rule): at the end of its turn the side may discard a Tactician card to move
   *  one unit one hex. {side, option}. */
  public Object[] tacMove;
  // ---- SCEN_1118 (sixth pass); each read only in games with the option (they come on since SCEN_1118 lines)
  /**
   * entry: SIDE group=NAME (hexes=HEX+HEX | baseline=ALL|LEFT|CENTER|RIGHT) [turn=N] [banners=N [noobj=SIDE]]
   * [across=AREA] [mode=centre|flank]: reinforcements that enter when a Command card orders them (TC01, MB04). The
   * group's units and Leaders are on unit: and leader: lines with the hex "entry:NAME"; they wait off the battlefield.
   * While the line's conditions hold, the side, after playing a card that orders units (a section card, a troop-type
   * card, La Grande Manoeuvre or Take Command), may set them on free entry hexes as orders of that card: the entry hex
   * is the first hex of their move. turn=N: from the side's Nth turn; banners=N: once N banners in all have been gained
   * (noobj=SIDE: not counting that side's objective banners); across=AREA: once the enemy has a unit in that area (both
   * once met, met for the rest of the battle: MB04 "*"); mode=centre: not once the side has tried the flanking
   * manoeuvre (flanking:); mode=flank: only once it has succeeded. A Leader may enter with a unit (no order) or alone.
   */
  public static final class Entry {
    public final Side side; public String group, baseline, across, mode; public int turn, banners; public Side noObj;
    public final List<Hex> hexes = new ArrayList<>();
    /** card=TAKE_COMMAND: only on the play of that card (GB10 Kempt's Brigade, also in an Epic turn); nomove: setting the
     *  unit on its entry hex is its whole move, though it may battle (SCEN_1123B). */
    public String card; public boolean noMove;
    Entry(Side side) { this.side = side; }
  }
  public final List<Entry> entries = new ArrayList<>();
  /** area: NAME hexes: a named set of hexes for entry: across= (MB04: the French side of the Souffel). */
  public final Map<String, List<Hex>> areas = new LinkedHashMap<>();
  /** flanking: SIDE group=NAME dice=N face=FACE (MB04 Prince Adam's flanking manoeuvre): while the whole group waits,
   *  the side may roll N dice before playing its card; a FACE result activates the manoeuvre (entry: mode=flank). The
   *  first attempt ends mode=centre entries. {side, group, dice, face}, or null. */
  public Object[] flanking;
  /** commandby: tag=NAME leaders=A+B (TC01): the leaders named lead only the units of that tag (the Saxons), the side's
   *  other leaders only its untagged units (the Poles): flags ignored, Leadership, Take Command, Tactician cards. */
  public String[] commandBy;
  /** withdraw: SIDE (TC01): the side's units that a melee result forces back over their own baseline may leave the
   *  battlefield instead of losing blocks; they do not come back and give no banner. */
  public Side withdraw;
  /** openingcards: SIDE CARD,CARD (TC01): the side's opening hand holds these cards, the rest at random. */
  public final EnumMap<Side, List<Card>> openingCards = new EnumMap<>(Side.class);
  /** hungarianunits: opt=OPTION hexes=a+b (TC01 optional rule): with the option the units on these hexes are Hungarian
   *  Line Infantry (Expansion 7 rules, section 6). {option, hexes}. */
  public String hungarianOpt; public final List<Hex> hungarianHexes = new ArrayList<>();
  /** sidebanners: SIDE N (TC01): the banners that side needs, where the sides differ (banners: is the other's). */
  public final EnumMap<Side, Integer> sideBanners = new EnumMap<>(Side.class);
  /**
   * gunboats: SIDE boats=N range=R combined=a,b,c single=a,b,c (PM01 Sagunto): N gunboats off the screen-left edge
   * fire in the side's combat phase at enemy units 1 to R hexes inland (the column; line of sight along the row), each
   * target once, by the boats' own table: combined (2 or more boats together) or single, dice by range.
   */
  public static final class Gunboats {
    public final Side side; public int boats = 3, range = 3; public int[] combined = { 3, 2, 1 }, single = { 2, 1, 1 };
    Gunboats(Side side) { this.side = side; }
  }
  public Gunboats gunboats;
  static int[] ints(String v) { String[] p = v.split(","); int[] r = new int[p.length]; for (int i = 0; i < p.length; i++) r[i] = Integer.parseInt(p[i]); return r; }
  /** turndraw: SIDE turn=N [cards=K] [tactician=K]: at the end of the side's Nth turn it draws K more Command and/or
   *  Tactician cards (GG07 the French late reaction; SCEN_1115; Tactician cards only with the GMT deck). {side, n, cards, tac}. */
  public final List<int[]> turnDraws = new ArrayList<>();
  /** fieldworksnoflag: field works give no flag to ignore (BH04 Lützen, the battle notes; SCEN_1114). */
  public boolean fieldWorksNoFlag;
  /** conscriptchoice: SIDE N opt=OPTION: with that scenario option, before the battle the side chooses N of its Line
   *  Infantry units to be Conscripts (BH04: the French, four, "optional for advanced French player"). {side, n, option}. */
  public String[] conscriptChoice;
  /** nosquare: SIDE card=CARD (S115 Albuera, Stewart's Folly): on an enemy turn whose card is CARD (as it takes effect),
   *  the side may not form square, by any means, nor play a First Strike Command card. */
  public final EnumMap<Side, Card> noSquare = new EnumMap<>(Side.class);
  /** feature: Name [tile=STREAM|FORDABLE_RIVER] hexes: a natural feature's name on every hex of it (and the tile it is called there). */
  public final Map<Hex, String> featureNames = new HashMap<>(), tileAs = new HashMap<>();
  static Set<Types.Arm> arms(String v) {
    Set<Types.Arm> r = EnumSet.noneOf(Types.Arm.class);
    if (v.equals("all")) return EnumSet.of(Types.Arm.INFANTRY, Types.Arm.CAVALRY, Types.Arm.ARTILLERY);
    if (v.equals("none")) return r;
    for (String x : v.split(",")) r.add(Types.Arm.valueOf(x));
    return r;
  }

  public static final class Objective {
    /** null = either side (each side scores it at the start of its own turn). */
    public final Side side; public final boolean permanent; public final String kind;
    public final int need, worth, worthAll; public final List<Hex> hexes;
    /** The side that holds this objective's banners when the battle starts (kept until the enemy gains it), or null. */
    public Side startHolder;
    /** Banners when the side takes it back after the enemy has held it (0: the same as worth). GX02 Hougoumont, La Haye Sainte. */
    public int retake;
    /** Meeting it at the start of the side's turn wins the battle (GX02 Breakthrough Victory); it gives no banners. */
    public boolean win;
    /** Counts only once the Flank March has deployed (GX02 Plancenoit and Frischermont). */
    public boolean afterFlank;
    /** worth.SIDE=K: a different value for that side (EPIC21 Quatre Bras: 1 for the British, 2 for the French). */
    public final EnumMap<Side, Integer> sideWorth = new EnumMap<>(Side.class);
    public int worth(Side s) { return sideWorth.getOrDefault(s, worth); }
    /** opt=OPTION: the objective counts only in games with that option (rules added after games were played: SCEN_1113). */
    public String opt;
    /** nocossack: a Cossack unit does not hold it (E601: units across the Goldbach, "excluding Cossack units"). */
    public boolean noCossack;
    /** unopposed=K: a majority worth K while the enemy has no unit on its hexes (BH03, SCEN_1123B). */
    public int unopposed;
    /** anytime: gained the moment its condition holds (BH02, SCEN_1123B). */
    public boolean anytime;
    Objective(Side side, boolean permanent, String kind, int need, int worth, int worthAll, List<Hex> hexes) {
      this.side = side; this.permanent = permanent; this.kind = kind; this.need = need; this.worth = worth; this.worthAll = worthAll; this.hexes = hexes;
    }
    public boolean forSide(Side s) { return side == null || side == s; }
  }
  public static final class Exit {
    /** Only a unit below full strength may leave here (GG04 Berezina, SCEN_1123B). */
    public boolean reduced;
    public final Side side; public final Flank flank; public final int per, after;
    /** Over the enemy's baseline (GX01), only this arm (or null), banners per exit, and only from a baseline hex the unit started its turn on. */
    public boolean enemy, fromStart; public Types.Arm arm; public int worth = 1;
    /** start=OPTION: only from a baseline hex the unit started its turn on, in games with that option (the formal
     *  Breakthrough Objective: VB_FORMAL for a scenario whose own words have no such condition; SCEN_1214 for one that
     *  names a Breakthrough but leaves the condition out). */
    public String startOpt;
    /** No banner for a Cossack unit's exit (EPIC10 Möckern). */
    public boolean noCossack;
    /** Only once each side has had a unit eliminated (PD02 Venta del Pozo: the rearguard's escape). */
    public boolean afterLoss;
    /** A named command (EPIC22 Wavre: Stengel and his two infantry units): the units set up on these hexes and this Leader;
     *  only they may leave here, from the exit hex (a side edge hex too), and its banners come when all have left. */
    public final List<Hex> units = new ArrayList<>(); public String leader;
    public boolean group() { return !units.isEmpty() || leader != null; }
    /** tag=NAME: in games with SCEN_1113 only the units of that command (tag:) may leave here, and only they are counted
     *  (R216 Krasnoi: Davout's Line units); older games count any unit of the arm, as they did. */
    public String tag;
    /** edge: off the side edge from the exit hex (M501: the ford and the bridge on the left edge; SCEN_1115); leaders:
     *  Leaders may leave there too; blocks: a banner for each block that leaves (a Leader counts one). */
    public boolean edge, leaders, blocks;
    /** Only from this hex (e.g. B006 River Coa: the bridge), or null for the whole baseline (or flank). */
    public Hex hex;
    /** AC01 (SCEN_1123B): any of these hexes (hexes=a+b+c); opens=TAG: closed until the tagged units are each down to one
     *  block or gone; full: a banner only for a unit at full strength. */
    public final List<Hex> hexes = new ArrayList<>(); public String opens; public boolean full;
    Exit(Side side, Flank flank, int per, int after) { this.side = side; this.flank = flank; this.per = per; this.after = after; }
  }
  /** ignoreflag: units of a side (null: both) on these hexes may ignore one flag (e.g. B006 the Fortress of Almeida). */
  public final Map<Hex, Side> ignoreFlagHexes = new HashMap<>();
  public final Set<Hex> ignoreFlagBoth = new HashSet<>();
  /** elimbanners: <SIDE> <ARM> first=N then=M: what each enemy unit of that arm eliminated is worth to SIDE (B012). */
  public Side elimSide; public Types.Arm elimArm; public int elimFirst = 1, elimThen = 1;
  /** impetuous: <SIDE> CAVALRY: its victorious cavalry must take ground and the extra hex when it can (B015 British). */
  public final Set<Side> impetuous = EnumSet.noneOf(Side.class);
  /** side: ... allied=PORTUGUESE: the side's units of that nation's blocks are its Allied contingents (the Waterloo
   *  campaign's Nassau, Brunswick, Hanoverian and Dutch units on Portuguese blocks), named "Allied" (Mark's MD15 game,
   *  30 Nov 2026). A name only: the units keep their nation's rules. */
  public final Map<Side, Set<Nation>> alliedBlocks = new EnumMap<>(Side.class);
  public final List<String> specialRules = new ArrayList<>();
  /** Rulings on this scenario (Mark, Epic Medellín, 17 Dec 2026: "include scenario FAQ(s), with attribution, after Special
   *  rules in the scenario notes"; "author and date"): {author, date (may be empty), text}, from its faq: lines. */
  public final List<String[]> faqs = new ArrayList<>();
  /** scenoption: KEY...: optional rules of this scenario, offered as tick boxes when it is chosen (text: "opt.KEY"). */
  public final List<String> scenOptions = new ArrayList<>();
  /** 1-based index of the special rule that explains the objective hexes (0: the first rule mentioning objectives). */
  public int objectiveRule;
  /**
   * The special rule (1-based) that explains an objective, for its hover, or 0. A rule naming its places counts most; then
   * one about banners or objectives that names the objective's own side, and the terrain of its hexes; a rule naming
   * only the other side is never chosen (Mark, 22 Nov 2026: Eylau's French hill objective showed the Russians' Eylau
   * town rule). objectiveRule, when set, is the scenario's own choice.
   */
  public int ruleFor(Objective o, Board b) {
    if (objectiveRule > 0) return objectiveRule;
    Set<String> names = new HashSet<>(), ground = new HashSet<>();
    for (Hex x : o.hexes) {
      String l = b.label(x); if (l != null && !l.isEmpty()) names.add(l.toLowerCase(Locale.ROOT));
      Board.Terrain t = b.terrain(x); if (t != null && t != Board.Terrain.CLEAR) ground.add(t.name().toLowerCase(Locale.ROOT).replace('_', ' '));
    }
    int best = 0, bestScore = 0;
    for (int i = 0; i < specialRules.size(); i++) {
      String r = specialRules.get(i).toLowerCase(Locale.ROOT);
      boolean about = r.contains("objective") || r.contains("banner");
      int score = 0;
      for (String nm : names) if (r.contains(nm)) score += 10;
      if (!about && score == 0) continue;
      if (about) score += 1; else score -= 8;   // a rule naming the place but not its banner (a reinforcement entering there) comes last
      if (o.permanent ? r.contains("permanent") : r.contains("temporary")) score += 3;
      if (r.contains("start with") || r.contains("starts with") || r.contains("start the battle with")) score -= 3;   // the opening banners, not this objective
      if (o.side != null) {
        boolean own = names(r, o.side), other = names(r, o.side.other());
        if (own) score += 5;
        if (other && !own) score -= 100;
      }
      for (String t : ground) if (r.contains(t)) score += 2;
      if (score > bestScore) { bestScore = score; best = i + 1; }
    }
    return best;
  }
  /** Whether a rule's text (lower case) names a side: its name or its army. */
  public boolean names(String r, Side s) {
    String n = sideName.get(s); Nation a = sideNation.get(s);
    return n != null && !n.isEmpty() && r.contains(n.toLowerCase(Locale.ROOT)) || a != null && r.contains(a.name().toLowerCase(Locale.ROOT));
  }
  /** Scenario tour: each step highlights hexes (or RIVER / UNITS:TOP / UNITS:BOTTOM / OBJECTIVES) with a line of text. */
  public final List<String[]> tour = new ArrayList<>();
  public final String source;

  private Scenario(String src) { source = src; }

  public static Scenario parse(String text) {
    Scenario s = new Scenario(text);
    for (String raw : text.split("\n")) read(s, raw);
    return s;
  }
  /** "old: LINE": a set-up line as games started before SCEN_1110 had it (see {@link #legacy}). */
  public final List<String> oldLines = new ArrayList<>();
  /** "old OPTION: unit: SIDE NATION TYPE x,y FLAGS": a unit's flags as games begun before OPTION had them (SCEN_1111;
   *  Game.oldUnitFlags), by option. */
  public final Map<String, List<String>> oldSince = new LinkedHashMap<>();
  /**
   * The scenario as games started before the battle-notes corrections of 10 Nov 2026 (option SCEN_1110) played it: its
   * own lines, then each "old:" line read over them (Mark, 10 Nov 2026: "always check the battle notes and go off that";
   * saved games replay as they were). A new object: the parsed scenario may be shared by other games.
   */
  public Scenario legacy() {
    Scenario l = parse(source, condOptions);   // games before SCEN_1110 have none of the later options either
    for (String x : new ArrayList<>(l.oldLines)) read(l, x);
    l.oldLines.clear(); l.isLegacy = true;
    return l;
  }
  /** Made by {@link #legacy}: its "old:" lines are read already (a replay from it keeps them, M511 with since-lines). */
  private boolean isLegacy;
  /** "since OPTION: LINE" / "until OPTION: LINE": a line read only in games with (since) or without (until) the option,
   *  so a battle-notes correction leaves saved games as they were (SCEN_1114). unit: and leader: lines too (SCEN_1115:
   *  the game makes its pieces again when the set-up differs); not exit: or tag: lines. The options such lines name. */
  public final Set<String> condOptions = new TreeSet<>();
  /** While parsing: the options the game does not have (until-lines of these are read, their since-lines skipped). */
  private Set<String> parseAbsent = Collections.emptySet();
  private static Scenario parse(String text, Set<String> absent) {
    Scenario s = new Scenario(text); s.parseAbsent = new TreeSet<>(absent);
    for (String raw : text.split("\n")) read(s, raw);
    s.parseAbsent = Collections.emptySet();
    return s;
  }
  /** The scenario as a game with these options plays it: this one (new games), or a fresh copy with the since- and
   *  until-lines of the options it lacks, and before SCEN_1110 its "old:" lines too. */
  public Scenario forOptions(Set<String> opts) {
    Set<String> absent = new TreeSet<>(condOptions); absent.removeAll(opts);
    if (!opts.contains("SCEN_1110") && isLegacy) return this;
    if (!opts.contains("SCEN_1110") && !oldLines.isEmpty()) return legacy();
    return absent.isEmpty() ? this : parse(source, absent);
  }
  /** A fresh copy as a new game with these options reads it: the since-lines of the options it has and the until-lines of
   *  those it lacks. For the scenario browser, which shows a battle as the boxes ticked would play it (Mark, 29 Dec 2026,
   *  Crossing the Douro: an option's rule was listed with the battle's own while its box was not ticked). Never this
   *  object: the caller may clear its pieces. */
  public Scenario copyFor(Set<String> opts) {
    Set<String> absent = new TreeSet<>(condOptions); absent.removeAll(opts);
    return parse(source, absent);
  }
  private static void read(Scenario s, String raw) {
    {
      String line = raw.trim();
      // "#faq: author | date | text": a ruling on this scenario (Mark, Epic Medellín, 17 Dec 2026). Written as a comment
      // so modules before 0.1.397, which throw on an unknown key, skip it in a game's carried scenario text (CCN6V).
      if (line.regionMatches(true, 0, "#faq:", 0, 5)) line = line.substring(1);
      else if (line.isEmpty() || line.startsWith("#")) return;
      int k = line.indexOf(':');
      if (k < 0) throw new IllegalArgumentException("Bad scenario line: " + line);
      String key = line.substring(0, k).trim().toLowerCase(Locale.ROOT), val = line.substring(k + 1).trim();
      String[] w = val.split("\\s+");
      if (key.startsWith("since ") || key.startsWith("until ")) {   // since/until OPTION: LINE (SCEN_1114)
        String opt = key.substring(6).trim().toUpperCase(Locale.ROOT), inner = val.toLowerCase(Locale.ROOT);
        if (inner.startsWith("exit:") || inner.startsWith("tag:")) throw new IllegalArgumentException("Not a since/until line: " + line);   // unit: and leader: lines: the pieces are made again (SCEN_1115)
        s.condOptions.add(opt);
        if (key.startsWith("since ") != s.parseAbsent.contains(opt)) read(s, val);
        return;
      }
      if (key.startsWith("old ")) {   // "old OPTION: unit: ...": a unit's flags before OPTION (only unit lines)
        if (!val.toLowerCase(Locale.ROOT).startsWith("unit:")) throw new IllegalArgumentException("Only unit lines may follow an option: " + line);
        s.oldSince.computeIfAbsent(key.substring(4).trim().toUpperCase(Locale.ROOT), x -> new ArrayList<>()).add(val);
        return;
      }
      switch (key) {
        case "name": s.name = val; break;
        case "date": s.date = val; break;
        case "code": s.code = val; break;
        case "collection": s.collection = "Core Game".equals(val) ? "Base Game" : val; break;   // GMT's base box is the Base Game (Mark, 20 Nov 2026; older games' scenario text says Core Game)
        case "campaign": s.campaign = val; break;
        case "designer": s.designer = val; break;
        case "official": s.official = !val.equalsIgnoreCase("no"); break;
        case "board": s.cols = Integer.parseInt(w[0]); s.rows = Integer.parseInt(w[1]); break;
        case "sections": { s.grandLines = new int[w.length]; for (int i = 0; i < w.length; i++) s.grandLines[i] = Integer.parseInt(w[i]); break; }   // Grand Battle maps: the five dotted lines (doubled x)
        case "boardart": s.boardArt = w[0]; break;   // the board picture, for maps that print their own lines (extended Grand Battles)
        case "banners": s.banners = Integer.parseInt(w[0]); break;
        case "deck": s.baseDeckOnly = "BASE".equalsIgnoreCase(w[0]); break;
        case "side": {
          Side sd = Side.valueOf(w[0]);
          s.sideName.put(sd, w[1]); s.sideNation.put(sd, Nation.valueOf(w[2]));
          for (int i = 3; i < w.length; i++) {
            if (w[i].startsWith("cards=")) s.cards.put(sd, Integer.parseInt(w[i].substring(6)));
            else if (w[i].equals("first")) s.first = sd;
            else if (w[i].startsWith("commander=")) s.commander.put(sd, w[i].substring(10).replace('_', ' '));
            else if (w[i].startsWith("relieved=")) { String[] r = w[i].substring(9).split(":", 2); s.relieved.put(sd, new String[] { r[0], r[1].replace('_', ' ') }); }
            else if (w[i].startsWith("portrait=")) s.portrait.put(sd, w[i].substring(9));
            else if (w[i].startsWith("historical=")) s.historical.put(sd, w[i].substring(11));
            else if (w[i].startsWith("deal=")) s.deal.put(sd, Integer.parseInt(w[i].substring(5)));
            else if (w[i].startsWith("allied=")) for (String an : w[i].substring(7).split("\\+")) s.alliedBlocks.computeIfAbsent(sd, x -> EnumSet.noneOf(Nation.class)).add(Nation.valueOf(an));
          }
          break;
        }
        case "terrain": {
          Terrain t = Terrain.valueOf(w[0]);
          for (int i = 1; i < w.length; i++) s.terrain.put(Board.parse(w[i]), t);
          break;
        }
        case "label": {   // "label: x,y Name", or "label: x,y+x,y+... Name" for a feature over several hexes (named at their middle)
          String[] hs = w[0].split("\\+"); Hex h = Board.parse(hs[0]); s.labels.put(h, val.substring(val.indexOf(w[0]) + w[0].length()).trim());
          if (hs.length > 1) { List<Hex> span = new ArrayList<>(); for (String x : hs) span.add(Board.parse(x)); s.labelSpans.put(h, span); }
          break;
        }
        case "unit": s.units.add(new String[] { w[0], w[1], w[2], w[3], w.length > 4 ? String.join(" ", Arrays.copyOfRange(w, 4, w.length)) : "" }); break;
        case "leader": s.leaders.add(new String[] { w[0], w[1], w[2].replace('_', ' '), w[3] }); break;
        case "objective": {
          // objective: <TOP|BOTTOM|BOTH> <temporary|permanent|turnstart> [each|group|majority|clear|eachclear] [need=N] [worth=K] [worth.SIDE=K] [all=K] [start=SIDE] hexes...
          Side sd = w[0].equals("BOTH") ? null : Side.valueOf(w[0]);
          boolean perm = w[1].equals("permanent");
          String kind = "each"; int need = 0, worth = 1, all = 0, retake = 0; boolean hidden = false, win = false, afterFlank = false; List<Hex> hx = new ArrayList<>(); Side start = null; EnumMap<Side, Integer> sw = new EnumMap<>(Side.class); String opt = null; boolean noCos = false, anytime = false; int unopp = 0;
          for (int i = 2; i < w.length; i++) {
            String x = w[i];
            if (x.matches("each|group|majority|clear|eachclear|notall|more|barricade|noexit|fewer|fewerfull|battery|uncontested|flankclear|zonemajority")) kind = x;
            else if (x.equals("anytime")) anytime = true;   // BH02: gained the moment its condition holds, not only at turn start (SCEN_1123B)   // battery (BH13): SCEN_1123B
            else if (x.startsWith("opt=")) opt = x.substring(4);   // only in games with that option (SCEN_1113)
            else if (x.equals("nocossack")) noCos = true;   // E601: Cossack units do not count
            else if (x.equals("win")) win = true;
            else if (x.equals("afterflank")) afterFlank = true;   // GX02: only once the Flank March has deployed
            else if (x.startsWith("retake=")) retake = Integer.parseInt(x.substring(7));   // GX02: worth this when retaken from the enemy
            else if (x.equals("hidden")) hidden = true;
            else if (x.startsWith("need=")) need = Integer.parseInt(x.substring(5));
            else if (x.startsWith("worth=")) worth = Integer.parseInt(x.substring(6));
            else if (x.startsWith("worth.")) { String[] kv = x.substring(6).split("="); sw.put(Side.valueOf(kv[0]), Integer.parseInt(kv[1])); }
            else if (x.startsWith("all=")) all = Integer.parseInt(x.substring(4));
            else if (x.startsWith("unopposed=")) unopp = Integer.parseInt(x.substring(10));   // BH03: worth this when the enemy has no unit there (SCEN_1123B)
            else if (x.startsWith("start=")) start = Side.valueOf(x.substring(6));
            else hx.add(Board.parse(x));
          }
          if (need == 0) need = hx.size();
          Objective ob = new Objective(sd, perm, kind, need, worth, all, hx); ob.startHolder = start; ob.retake = retake; ob.win = win; ob.afterFlank = afterFlank; ob.sideWorth.putAll(sw); ob.opt = opt; ob.noCossack = noCos; ob.unopposed = unopp; ob.anytime = anytime;
          s.objectives.add(ob);
          if (!hidden) for (Side t : Side.values()) if (sd == null || sd == t) s.turnStartObjectives.computeIfAbsent(t, x -> new ArrayList<>()).addAll(hx);
          break;
        }
        case "objectivesatstart": s.objectivesAtStart = true; break;
        case "closed": for (String x : w) s.closed.add(Board.parse(x)); break;   // hexes no piece may enter
        case "flankmarch": {
          s.flankSide = Side.valueOf(w[0]);
          for (int i = 1; i < w.length; i++) {
            if (w[i].startsWith("dice=")) s.flankDice = Integer.parseInt(w[i].substring(5));
            else if (w[i].startsWith("path=")) s.flankPath.add(Board.parse(w[i].substring(5)));
            else s.flankPath.add(Board.parse(w[i]));
          }
          break;
        }
        case "flankarea": for (String x : w) s.flankArea.add(Board.parse(x)); break;
        case "counterdeploy": for (String x : w) s.counterHexes.add(Board.parse(x)); break;
        case "ignoreflag": {
          for (int i = 1; i < w.length; i++) { Hex h = Board.parse(w[i]); if (w[0].equals("BOTH")) s.ignoreFlagBoth.add(h); else s.ignoreFlagHexes.put(h, Side.valueOf(w[0])); }
          break;
        }
        case "elimbanners": {
          s.elimSide = Side.valueOf(w[0]); s.elimArm = Types.Arm.valueOf(w[1]);
          for (int i = 2; i < w.length; i++) { if (w[i].startsWith("first=")) s.elimFirst = Integer.parseInt(w[i].substring(6)); if (w[i].startsWith("then=")) s.elimThen = Integer.parseInt(w[i].substring(5)); }
          break;
        }
        case "impetuous": s.impetuous.add(Side.valueOf(w[0])); break;
        case "exit": {   // exit: <SIDE> [flank=LEFT|CENTER|RIGHT] per=N after=K [hex=x,y] [enemy] [start] [arm=CAVALRY] [worth=N]
          Side sd = Side.valueOf(w[0]); Flank f = null; int per = 1, after = 0;
          for (int i = 1; i < w.length; i++) {
            if (w[i].startsWith("flank=")) f = Flank.valueOf(w[i].substring(6));
            else if (w[i].startsWith("per=")) per = Integer.parseInt(w[i].substring(4));
            else if (w[i].startsWith("after=")) after = Integer.parseInt(w[i].substring(6));
          }
          Exit ex = new Exit(sd, f, per, after);
          for (int i = 1; i < w.length; i++) {
            if (w[i].startsWith("hex=")) ex.hex = Board.parse(w[i].substring(4));
            else if (w[i].equals("enemy")) ex.enemy = true;
            else if (w[i].equals("start")) ex.fromStart = true;
            else if (w[i].startsWith("start=")) ex.startOpt = w[i].substring(6);   // SCEN_1214
            else if (w[i].startsWith("arm=")) ex.arm = Types.Arm.valueOf(w[i].substring(4));
            else if (w[i].startsWith("worth=")) ex.worth = Integer.parseInt(w[i].substring(6));
            else if (w[i].equals("nocossack")) ex.noCossack = true;
            else if (w[i].equals("afterloss")) ex.afterLoss = true;
            else if (w[i].startsWith("units=")) for (String x : w[i].substring(6).split("\\+")) ex.units.add(Board.parse(x));
            else if (w[i].startsWith("leader=")) ex.leader = w[i].substring(7);
            else if (w[i].startsWith("tag=")) ex.tag = w[i].substring(4);
            else if (w[i].equals("edge")) ex.edge = true;
            else if (w[i].equals("leaders")) ex.leaders = true;
            else if (w[i].equals("blocks")) ex.blocks = true;   // R216: only the units of this command (SCEN_1113)
            else if (w[i].startsWith("hexes=")) for (String x : w[i].substring(6).split("\\+")) ex.hexes.add(Board.parse(x));   // AC01 (SCEN_1123B)
            else if (w[i].startsWith("opens=")) ex.opens = w[i].substring(6);
            else if (w[i].equals("full")) ex.full = true;
            else if (w[i].equals("reduced")) ex.reduced = true;   // GG04: only units below full strength may leave here (SCEN_1123B)
          }
          s.exits.add(ex); break;
        }
        case "ironwill": { Side sd = Side.valueOf(w[0]); int n = Integer.parseInt(w[1]); if (n > 0) s.ironWill.put(sd, n); else s.ironWill.remove(sd); if (Arrays.asList(w).contains("prussian")) s.ironWillPrussian.add(sd); else s.ironWillPrussian.remove(sd); break; }
        case "tactician": s.tactician.put(Side.valueOf(w[0]), Integer.parseInt(w[1])); break;
        case "corps": {   // corps: SIDE FLANK cards=N tactician=N russia=N ironwill=N guerrilla=N
          Map<String, Integer> m = new TreeMap<>();
          for (int i = 2; i < w.length; i++) { String[] kv = w[i].split("="); m.put(kv[0], Integer.parseInt(kv[1])); }
          s.corps.computeIfAbsent(Side.valueOf(w[0]), sd0 -> new EnumMap<>(Board.Flank.class)).put(Board.Flank.valueOf(w[1]), m);
          break;
        }
        case "guerrilla": s.guerrilla.put(Side.valueOf(w[0]), new int[] { Integer.parseInt(w[1]), w.length > 2 ? Integer.parseInt(w[2]) : 3 }); break;
        case "motherrussia": { Set<String> r = new TreeSet<>(); for (int i = 1; i < w.length; i++) r.add(w[i]); if (r.isEmpty()) r.addAll(Arrays.asList("INFANTRY", "CAVALRY", "ARTILLERY", "SABRE", "FLAG")); s.motherRussia.put(Side.valueOf(w[0]), r); break; }
        case "battalionmass": s.battalionMass.add(Side.valueOf(w[0])); break;
        case "fieldworks": { List<String> d = new ArrayList<>(); for (int i = 1; i < w.length; i++) d.add(w[i]); s.fieldWorks.put(Board.parse(w[0]), d); break; }
        case "breach": { List<String> d = new ArrayList<>(); for (int i = 1; i < w.length; i++) d.add(w[i]); s.breaches.put(Board.parse(w[0]), d); break; }   // NC03
        case "unitrule": s.unitRules.add(w); break;
        case "fords": s.fords = w[0]; break;
        case "elimwin": {
          List<Hex> hx = new ArrayList<>(); boolean noCos = false; String opt = null;
          for (int i = 3; i < w.length; i++) {
            if (w[i].startsWith("hexes=")) for (String x : w[i].substring(6).split("\\+")) hx.add(Board.parse(x));
            else if (w[i].equals("nocossack")) noCos = true;
            else if (w[i].startsWith("opt=")) opt = w[i].substring(4);
          }
          Set<Types.Arm> am = EnumSet.noneOf(Types.Arm.class); for (String x : w[1].split("\\+")) am.add(Types.Arm.valueOf(x));
          s.elimWins.add(new Object[] { Side.valueOf(w[0]), am, Integer.parseInt(w[2]), hx, noCos, opt }); break;
        }
        case "nodraw": s.noDraw.put(Side.valueOf(w[0]), Integer.parseInt(w[1])); break;
        case "leaderbanners": s.leaderBanners.put(Side.valueOf(w[0]), Integer.parseInt(w[1])); break;
        case "nobanners": s.noBanners.add(Side.valueOf(w[0])); break;
        case "leaderwin": for (String x : w) if (x.startsWith("leader=")) s.leaderWin.put(Side.valueOf(w[0]), x.substring(7).replace('_', ' ')); break;
        case "elimworth": { ElimWorth e = new ElimWorth(); e.by = Side.valueOf(w[0]);
          for (int i = 1; i < w.length; i++) { String x = w[i];
            if (x.startsWith("worth=")) e.worth = Integer.parseInt(x.substring(6)); else if (x.equals("guard")) e.guard = true;
            else if (x.startsWith("area=")) e.area = x.substring(5); else if (x.equals("unitsonly")) e.leaders = false; else if (x.equals("leadersonly")) e.units = false;
            else throw new IllegalArgumentException("Bad elimworth: " + line); }
          s.elimWorth.add(e); break; }
        case "leaderoff": { String nm = null; int dis = 0, ban = 0;
          for (String x : w) { if (x.startsWith("leader=")) nm = x.substring(7).replace('_', ' '); else if (x.startsWith("discard=")) dis = Integer.parseInt(x.substring(8)); else if (x.startsWith("banners=")) ban = Integer.parseInt(x.substring(8)); }
          s.leaderOff.put(Side.valueOf(w[0]), new Object[] { nm, dis, ban }); break; }
        case "handcap": { String nm = null, ar = null; int max = 4;
          for (String x : w) { if (x.startsWith("leader=")) nm = x.substring(7).replace('_', ' '); else if (x.startsWith("area=")) ar = x.substring(5); else if (x.startsWith("max=")) max = Integer.parseInt(x.substring(4)); }
          s.handCap.put(Side.valueOf(w[0]), new Object[] { nm, ar, max }); break; }
        case "noleaderoff": for (String x : w) if (x.startsWith("area=")) s.noLeaderOff.put(Side.valueOf(w[0]), x.substring(5)); break;
        case "feature": {
          String nm = w[0].replace('_', ' '), tile = null;
          for (int i = 1; i < w.length; i++) { if (w[i].startsWith("tile=")) tile = w[i].substring(5); else { Hex h = Board.parse(w[i]); s.featureNames.put(h, nm); if (tile != null) s.tileAs.put(h, tile); } }
          break;
        }
        case "scoutkeep": s.scoutKeep.add(Side.valueOf(w[0])); break;
        case "iconic": s.iconic.put(Side.valueOf(w[0]), w[1].toUpperCase(java.util.Locale.ROOT)); break;
        case "motherrussiabonus": s.motherRussiaBonus.put(Side.valueOf(w[0]), Integer.parseInt(w[1])); break;
        case "motherrussiacic": s.motherRussiaCic.put(Side.valueOf(w[0]), Integer.parseInt(w[1])); break;
        case "motherrussiareroll": { Set<String> r = new TreeSet<>(); for (int i = 1; i < w.length; i++) r.add(w[i]); s.motherRussiaReroll.put(Side.valueOf(w[0]), r); break; }
        case "redeploy": s.redeploy.put(Side.valueOf(w[0]), Integer.parseInt(w[1])); break;
        case "scoutbanner": s.scoutBanner.add(Side.valueOf(w[0])); if (Arrays.asList(w).contains("final")) s.scoutBannerFinal.add(Side.valueOf(w[0])); break;
        case "scoutvb": s.scoutVb.add(Side.valueOf(w[0])); break;   // SCEN_1214
        case "onthemove": s.onTheMove = true; break;
        case "blockbanners": s.blockBanners = true; break;
        case "scenoption": s.scenOptions.addAll(Arrays.asList(w)); break;
        case "honor": { String r = null, off = null, flip = null; for (int i = 2; i < w.length; i++) { if (w[i].startsWith("replaces=")) r = w[i].substring(9).replace('_', ' '); if (w[i].equals("offboard")) off = "offboard"; if (w[i].equals("flipifl")) flip = "flipifl"; } s.honors.add(new String[] { w[0], w[1].replace('_', ' '), r, off, flip }); break; }
        case "itrule": s.itRules.addAll(Arrays.asList(w)); break;
        case "nightwithdrawal": s.night = w; break;
        case "noshortsupply": for (int i = 1; i < w.length; i++) s.noShortSupply.put(Board.parse(w[i]), Side.valueOf(w[0])); break;
        case "waterrule": {
          Set<Types.Arm> stop = arms("all"), battle = arms("all"), imp = EnumSet.noneOf(Types.Arm.class); List<Hex> hx = new ArrayList<>(); boolean mo = false, bc = false, ia = false, co = false, ao = false, nl = false, bb = false;
          Map<Types.Arm, Integer> out = new EnumMap<>(Types.Arm.class);
          for (String x : w) {
            if (x.equals("meleeonly")) mo = true;
            else if (x.equals("chargeout")) co = true;   // MB04 the Kolbenbach (SCEN_1118)
            else if (x.equals("breakcharge")) bc = true;
            else if (x.equals("breakbayonet")) bb = true;   // NC03 the Huerva
            else if (x.startsWith("impassable=")) imp = arms(x.substring(11));
            else if (x.startsWith("out=")) for (String kv : x.substring(4).split(",")) { String[] p = kv.split(":"); out.put(Types.Arm.valueOf(p[0]), Integer.parseInt(p[1])); }
            else if (x.startsWith("stop=")) stop = arms(x.substring(5));
            else if (x.startsWith("battle=")) battle = arms(x.substring(7));
            else if (x.equals("into=all")) ia = true;
            else if (x.equals("adjonly")) ao = true;   // MM15 the Ravine (SCEN_1123B)
            else if (x.equals("nolos")) nl = true;
            else if (!x.startsWith("name=")) hx.add(Board.parse(x));
          }
          for (Hex h : hx) { WaterRule wr = new WaterRule(stop, battle); wr.meleeOnly = mo; wr.breakCharge = bc; wr.breakBayonet = bb; wr.chargeOut = co; wr.intoAll = ia; wr.adjOnly = ao; wr.noLos = nl; wr.impassable = imp; wr.out.putAll(out); s.waterRules.put(h, wr); }
          break;
        }
        case "handloss": {   // handloss: SIDE every=2 min=3 (EPIC16 Medellín)
          int every = 2, min = 3;
          for (int i = 1; i < w.length; i++) { if (w[i].startsWith("every=")) every = Integer.parseInt(w[i].substring(6)); if (w[i].startsWith("min=")) min = Integer.parseInt(w[i].substring(4)); }
          s.handLoss.put(Side.valueOf(w[0]), new int[] { every, min }); break;
        }
        case "barricade": s.barricadeHex = Board.parse(w[0]); s.barricadeSide = Side.valueOf(w[1]); break;   // barricade: HEX SIDE (EPIC22 Wavre)
        case "squaremax": s.squareMax.put(Side.valueOf(w[0]), Integer.parseInt(w[1])); break;
        case "steephill": for (String x : w) s.steepHills.add(Board.parse(x)); break;
        case "streams": s.streamsFree = w[0].equals("free"); s.streamsNoReduction = w[0].equals("noreduction"); s.streamsNoStop = w[0].equals("nostop"); break;
        case "rivertile": {   // rivertile: hex tile-name rotation (a v5 name with a space, "tile_RiverY (right).png", is the Right Y)
          String nm = String.join(" ", Arrays.copyOfRange(w, 1, w.length - 1)).replace("tile_RiverY (right).png", "tile_RiverYRight.png");
          s.riverTiles.put(Board.parse(w[0]), new String[] { nm, w[w.length - 1] }); break;
        }
        case "rule": s.specialRules.add(val); break;
        case "faq": {   // #faq: author | date | text (the date may be empty): a ruling on this scenario, shown after its special rules
          String[] p = val.split("\\|", 3);
          if (p.length == 3) s.faqs.add(new String[] { p[0].trim(), p[1].trim(), p[2].trim() }); else s.faqs.add(new String[] { "", "", val.trim() });
          break;
        }
        case "objectiverule": s.objectiveRule = Integer.parseInt(val.trim()); break;
        case "tour": { int bar = val.indexOf('|'); s.tour.add(new String[] { val.substring(0, bar).trim(), val.substring(bar + 1).trim() }); break; }
        case "note": s.notes = s.notes.isEmpty() ? val : s.notes + "\n" + val; break;
        case "old": s.oldLines.add(val); break;
        case "nowaterrule": for (String x : w) s.waterRules.remove(Board.parse(x)); break;   // (in an old: line) no watercourse rule on these hexes
        case "handgrow": {   // handgrow: SIDE draw=N upto=M (CK01 Sahagun: the French draw two cards a turn until they hold three)
          int draw = 2, upto = 3;
          for (int i = 1; i < w.length; i++) { if (w[i].startsWith("draw=")) draw = Integer.parseInt(w[i].substring(5)); if (w[i].startsWith("upto=")) upto = Integer.parseInt(w[i].substring(5)); }
          s.handGrow.put(Side.valueOf(w[0]), new int[] { draw, upto }); break;
        }
        case "reinforce": {   // reinforce: SIDE NATION hex=x,y dice=N FACE:K=CODE... (M509 Lindenau)
          Reinforce r = new Reinforce(Side.valueOf(w[0]), Nation.valueOf(w[1]));
          for (int i = 2; i < w.length; i++) {
            if (w[i].startsWith("hex=")) r.hex = Board.parse(w[i].substring(4));
            else if (w[i].startsWith("dice=")) r.dice = Integer.parseInt(w[i].substring(5));
            else { String[] kv = w[i].split("="); r.table.put(kv[0], kv[1]); }
          }
          s.reinforce.put(r.side, r); break;
        }
        case "timeline": {
          Timeline t = new Timeline(Side.valueOf(w[0]));
          for (int i = 1; i < w.length; i++) {
            if (w[i].startsWith("dice=")) t.dice = Integer.parseInt(w[i].substring(5));
            else if (w[i].startsWith("count=")) { String f = w[i].substring(6); t.not = f.startsWith("NOT:"); t.face = Types.Face.valueOf(t.not ? f.substring(4) : f); }
          }
          s.timeline = t; break;
        }
        case "arrival": {
          Arrival r = new Arrival(Side.valueOf(w[0])); r.nation = s.sideNation.get(r.side);
          for (int i = 1; i < w.length; i++) {
            if (w[i].startsWith("at=")) r.at = Integer.parseInt(w[i].substring(3));
            else if (w[i].startsWith("nation=")) r.nation = Nation.valueOf(w[i].substring(7));
            else if (w[i].startsWith("units=")) r.units.addAll(Arrays.asList(w[i].substring(6).split("\\+")));
            else if (w[i].startsWith("leader=")) { String[] ls = w[i].substring(7).replace('_', ' ').split("\\+"); r.leader = ls[0]; for (int q = 1; q < ls.length; q++) r.moreLeaders.add(ls[q]); }
            else if (w[i].equals("overflow")) r.overflow = true;
            else if (w[i].equals("firsthex")) r.firstHex = true;
            else if (w[i].startsWith("turn=")) r.turn = Integer.parseInt(w[i].substring(5));
            else if (w[i].startsWith("endturn=")) r.endTurn = Integer.parseInt(w[i].substring(8));
            else if (w[i].equals("adjacent")) r.adjacent = true;
            else if (w[i].startsWith("with=")) r.with = w[i].substring(5);
            else if (w[i].equals("trigger")) r.trigger = true;
            else if (w[i].equals("defer")) r.defer = true;
            else if (w[i].startsWith("cards=")) r.cards = Integer.parseInt(w[i].substring(6));
            else if (w[i].startsWith("drawcards=")) r.drawCards = Integer.parseInt(w[i].substring(10));
            else if (w[i].startsWith("drawtac=")) r.drawTac = Integer.parseInt(w[i].substring(8));
            else if (w[i].startsWith("foediscard=")) r.foeDiscard = Integer.parseInt(w[i].substring(11));
            else if (w[i].startsWith("ironwill=")) r.ironWill = Integer.parseInt(w[i].substring(9));
            else if (w[i].startsWith("hexes=")) for (String x : w[i].substring(6).split("\\+")) r.hexes.add(Board.parse(x));
          }
          s.arrivals.add(r); break;
        }
        case "balloon": s.balloon = Side.valueOf(w[0]); break;
        case "movecap": {
          Types.Arm arm = w[0].equals("ALL") ? null : Types.Arm.valueOf(w[0]); int max = 1; boolean lgm = false, tac = false;
          for (String x : w) { if (x.startsWith("max=")) max = Integer.parseInt(x.substring(4)); if (x.startsWith("except=")) { lgm = x.contains("LGM"); tac = x.contains("TACTICIAN"); } }
          s.moveCaps.add(new Object[] { arm, max, lgm, tac }); break;
        }
        case "nochargethree": s.noChargeThree = true; break;
        case "formation": { String t = tagOf(w), l = null; for (String x : w) if (x.startsWith("leader=")) l = x.substring(7).replace('_', ' '); s.formation = new String[] { w[0], t, l }; break; }
        case "afraid": { Set<Nation> n = EnumSet.noneOf(Nation.class); for (int i = 1; i < w.length; i++) n.add(Nation.valueOf(w[i])); s.afraid.put(Side.valueOf(w[0]), n); break; }
        case "reachtrigger": for (String x : w) { String[] kv = x.split("="); s.reachTrigger[Side.valueOf(kv[0]).ordinal()] = Integer.parseInt(kv[1]); } break;
        case "artrange": s.artRange = Integer.parseInt(w[0]); break;
        case "nostop": { Set<Types.Arm> a = EnumSet.noneOf(Types.Arm.class); for (int i = 1; i < w.length; i++) a.add(Types.Arm.valueOf(w[i])); s.noStop.put(Terrain.valueOf(w[0]), a); break; }
        case "fog": for (String x : w) if (x.startsWith("from=")) s.fogFrom = Integer.parseInt(x.substring(5)); break;
        case "thinice": for (String x : w) if (x.startsWith("opt=")) s.thinIce = x.substring(4); break;
        case "firereduce": { Hex h = null; Types.Arm a = null; int n = 1; boolean m = false, fw = false;
          for (String x : w) { if (x.startsWith("hex=")) h = Board.parse(x.substring(4)); else if (x.startsWith("arm=")) a = Types.Arm.valueOf(x.substring(4)); else if (x.startsWith("n=")) n = Integer.parseInt(x.substring(2)); else if (x.equals("melee")) m = true; else if (x.equals("fw")) fw = true; }
          s.fireReduce.add(new Object[] { h, a, n, m, fw }); break; }
        case "desert": for (String x : w) if (x.startsWith("opt=")) s.desert.put(Side.valueOf(w[0]), x.substring(4)); break;
        case "raft": { Hex h = null; Side sd = null; int n = 3; Terrain t = Terrain.FORDABLE_RIVER;
          for (String x : w) { if (x.startsWith("hex=")) h = Board.parse(x.substring(4)); else if (x.startsWith("side=")) sd = Side.valueOf(x.substring(5)); else if (x.startsWith("sabres=")) n = Integer.parseInt(x.substring(7)); else if (x.startsWith("to=")) t = Terrain.valueOf(x.substring(3)); }
          s.raft = new Object[] { h, sd, n, t }; break; }
        case "firstroll": { int n = 8; Types.Face f = Types.Face.SABRE; Side t = Side.TOP;
          for (String x : w) { if (x.startsWith("dice=")) n = Integer.parseInt(x.substring(5)); else if (x.startsWith("face=")) f = Types.Face.valueOf(x.substring(5)); else if (x.startsWith("tie=")) t = x.substring(4).equals("AGAIN") ? null : Side.valueOf(x.substring(4)); }   // tie=AGAIN: both roll again (P408, SCEN_1123)
          s.firstRoll = new Object[] { n, f, t }; break; }
        case "noretreat": s.noRetreat = Side.valueOf(w[0]); break;
        case "retreatnearest": s.retreatNearest = Side.valueOf(w[0]); break;
        case "militiasabre": s.militiaSabre = Side.valueOf(w[0]); break;   // NC03
        case "loophole": s.loopHole = Side.valueOf(w[0]); break;   // NC03
        case "sideways": s.sideways = true; break;   // PF02
        case "elite": for (int i = 1; i < w.length; i++) s.elite.computeIfAbsent(Side.valueOf(w[0]), z -> new HashSet<>()).add(w[i]); break;   // PF02
        case "londondef": s.londonDef = Side.valueOf(w[0]); break;   // PF02
        case "explosive": for (String x : w) s.explosive.add(Side.valueOf(x)); break;   // PF02
        case "reserveorder": s.reserveOrder = Side.valueOf(w[0]); break;   // PF02
        case "breakline": s.breakLine = Side.valueOf(w[0]); break;   // PF02
        case "palaceguard": s.palaceGuard = new Object[] { Side.valueOf(w[0]), Board.parse(w[1]) }; break;   // PF02
        case "merge": for (String x : w) s.merge.add(Side.valueOf(x)); break;   // PF02
        case "citywin": {   // NC03
          int n = 0; List<Hex> hx = new ArrayList<>();
          for (int i = 1; i < w.length; i++) { if (w[i].startsWith("turn=")) n = Integer.parseInt(w[i].substring(5)); else hx.add(Board.parse(w[i])); }
          s.cityWin = new Object[] { Side.valueOf(w[0]), n, hx }; break;
        }
        case "artminus": s.artMinus = true; break;
        case "infnofire": s.infNoFire = true; break;
        case "redraw": for (String x : w) s.redraw.add(Card.valueOf(x)); break;
        case "meleebonusnear": s.meleeBonusNear = new String[] { w[0], w[1] }; break;
        case "tacmove": { String o = ""; for (String x : w) if (x.startsWith("opt=")) o = x.substring(4); s.tacMove = new Object[] { Side.valueOf(w[0]), o }; break; }
        case "entry": {   // SCEN_1118: TC01, MB04 reinforcements entering when ordered
          Entry e = new Entry(Side.valueOf(w[0]));
          for (int i = 1; i < w.length; i++) {
            String x = w[i];
            if (x.startsWith("group=")) e.group = x.substring(6);
            else if (x.startsWith("hexes=")) for (String h : x.substring(6).split("\\+")) e.hexes.add(Board.parse(h));
            else if (x.startsWith("baseline=")) e.baseline = x.substring(9);
            else if (x.startsWith("turn=")) e.turn = Integer.parseInt(x.substring(5));
            else if (x.startsWith("banners=")) e.banners = Integer.parseInt(x.substring(8));
            else if (x.startsWith("noobj=")) e.noObj = Side.valueOf(x.substring(6));
            else if (x.startsWith("across=")) e.across = x.substring(7);
            else if (x.startsWith("mode=")) e.mode = x.substring(5);
            else if (x.startsWith("card=")) e.card = x.substring(5);
            else if (x.equals("nomove")) e.noMove = true;
            else throw new IllegalArgumentException("Bad entry: " + line);
          }
          if (e.group == null || (e.hexes.isEmpty() && e.baseline == null)) throw new IllegalArgumentException("Bad entry: " + line);
          s.entries.add(e); break;
        }
        case "area": { List<Hex> hx = new ArrayList<>(); for (int i = 1; i < w.length; i++) hx.add(Board.parse(w[i])); s.areas.put(w[0], hx); break; }
        case "flanking": { String gr = null; int dice = 2; Types.Face f = Types.Face.CAVALRY;
          for (String x : w) { if (x.startsWith("group=")) gr = x.substring(6); else if (x.startsWith("dice=")) dice = Integer.parseInt(x.substring(5)); else if (x.startsWith("face=")) f = Types.Face.valueOf(x.substring(5)); }
          s.flanking = new Object[] { Side.valueOf(w[0]), gr, dice, f }; break; }
        case "commandby": { String t = tagOf(w), l = ""; for (String x : w) if (x.startsWith("leaders=")) l = x.substring(8).replace('_', ' '); s.commandBy = new String[] { t, l }; break; }
        case "withdraw": s.withdraw = Side.valueOf(w[0]); if (Arrays.asList(w).contains("anyedge")) s.withdrawAny = true; break;   // anyedge: GG05, off any edge after any retreat (SCEN_1123B)
        case "anyretreat": s.anyRetreat = true; break;
        case "fwwall": s.fwWall = true; break;
        case "apammo": s.apAmmo = Side.valueOf(w[0]); break;
        case "sappers": s.sappers = true; break;
        case "coordinated": s.coordinated = true; break;
        case "linecounter": s.lineCounter = true; break;
        case "dismounted": s.dismounted = true; break;
        case "shorefire": { ShoreFire f = new ShoreFire(Side.valueOf(w[0]));
          for (String x : w) { if (x.startsWith("dice=")) f.dice = Integer.parseInt(x.substring(5)); else if (x.startsWith("hexes=")) for (String h : x.substring(6).split("\\+")) f.hexes.add(Board.parse(h)); }
          s.shoreFire = f; break; }
        case "escape": { String l = null, esc = null; List<Hex> r = new ArrayList<>(); for (String x : w) { if (x.startsWith("leader=")) l = x.substring(7); if (x.startsWith("escort=")) esc = x.substring(7); if (x.startsWith("route=")) for (String h : x.substring(6).split("\\+")) r.add(Board.parse(h)); } s.escape = new Object[] { Side.valueOf(w[0]), l, esc, r }; break; }
        case "evacuate": { List<Hex> t = new ArrayList<>(); int b = 99; for (String x : w) { if (x.startsWith("town=")) for (String h : x.substring(5).split("\\+")) t.add(Board.parse(h)); if (x.startsWith("foebanners=")) b = Integer.parseInt(x.substring(11)); } s.evacuate = new Object[] { Side.valueOf(w[0]), t, b }; break; }
        case "mrtwice": for (String x : w) { if (x.startsWith("area=")) s.mrZone = x.substring(5); if (x.equals("sabrecossack")) s.mrSabreCossack = true; } break;
        case "takelances": s.takeLances = new String[] { w[0], w[1] }; break;
        case "offbattery": { OffBattery b = new OffBattery(Side.valueOf(w[0]));
          for (String x : w) { if (x.startsWith("dice=")) b.dice = Integer.parseInt(x.substring(5)); else if (x.startsWith("at=")) b.at = Board.parse(x.substring(3)); else if (x.startsWith("targets=")) for (String h : x.substring(8).split("\\+")) b.targets.add(Board.parse(h)); }
          s.offBattery = b; break; }
        case "noclimb": { String fr = null, ar = null; for (String x : w) { if (x.startsWith("from=")) fr = x.substring(5); if (x.startsWith("area=")) ar = x.substring(5); } s.noClimb = new Object[] { Side.valueOf(w[0]), Board.Section.valueOf(fr), ar }; break; }
        case "meleebonusleader": s.meleeBonusLeader = new String[] { w[0], w[1] }; break;   // GG05: retreat any way away from the attacker (SCEN_1123B)
        case "passfriendly": s.passFriendly = true; break;   // GG05: a move of more than one hex may pass through friendly units (SCEN_1123B)
        case "openingcards": { List<Card> l = new ArrayList<>(); for (String c : w[1].split(",")) l.add(Card.valueOf(c)); s.openingCards.put(Side.valueOf(w[0]), l); break; }
        case "hungarianunits": for (String x : w) { if (x.startsWith("opt=")) s.hungarianOpt = x.substring(4); if (x.startsWith("hexes=")) for (String h : x.substring(6).split("\\+")) s.hungarianHexes.add(Board.parse(h)); } break;
        case "sidebanners": s.sideBanners.put(Side.valueOf(w[0]), Integer.parseInt(w[1])); break;
        case "gunboats": { Gunboats gb = new Gunboats(Side.valueOf(w[0]));
          for (String x : w) { if (x.startsWith("boats=")) gb.boats = Integer.parseInt(x.substring(6)); else if (x.startsWith("range=")) gb.range = Integer.parseInt(x.substring(6)); else if (x.startsWith("combined=")) gb.combined = ints(x.substring(9)); else if (x.startsWith("single=")) gb.single = ints(x.substring(7)); }
          s.gunboats = gb; break; }
        case "firstblock": s.firstBlock = Side.valueOf(w[0]); break;
        case "squaremove": s.squareMove = Side.valueOf(w[0]); break;
        case "openingcard": { String o = ""; for (String x : w) if (x.startsWith("opt=")) o = x.substring(4); s.openingCard = new Object[] { Side.valueOf(w[0]), Card.valueOf(w[1]), o }; break; }
        case "tacexchange": for (String x : w[0].split(",")) s.tacExchange.add(Tactician.valueOf(x)); break;
        case "scoutsection": s.scoutSection = Side.valueOf(w[0]); break;
        case "slowstart": s.slowStart = Side.valueOf(w[0]); break;
        case "paperchoice": s.paperSide = Side.valueOf(w[0]); for (int i = 1; i < w.length; i++) s.paperCodes.add(w[i]); break;
        case "scoutsupply": s.scoutSupply = Side.valueOf(w[0]); for (String x : w) if (x.startsWith("except=")) for (String h : x.substring(7).split("\\+")) s.scoutSupplyExcept.add(Board.parse(h)); break;
        case "turndraw": {
          int n = 0, c = 0, t = 0;
          for (String x : w) { if (x.startsWith("turn=")) n = Integer.parseInt(x.substring(5)); if (x.startsWith("cards=")) c = Integer.parseInt(x.substring(6)); if (x.startsWith("tactician=")) t = Integer.parseInt(x.substring(10)); }
          s.turnDraws.add(new int[] { Side.valueOf(w[0]).ordinal(), n, c, t }); break;
        }
        case "fieldworksnoflag": s.fieldWorksNoFlag = true; break;
        case "conscriptchoice": { String o = ""; for (String x : w) if (x.startsWith("opt=")) o = x.substring(4); s.conscriptChoice = new String[] { w[0], w[1], o }; break; }
        case "nosquare": { Card c = Card.CAVALRY_CHARGE; for (String x : w) if (x.startsWith("card=")) c = Card.valueOf(x.substring(5)); s.noSquare.put(Side.valueOf(w[0]), c); break; }
        case "tag": for (int i = 1; i < w.length; i++) s.unitTags.put(Board.parse(w[i]), w[0]); break;   // tag: NAME hexes (R216)
        case "exitcard": s.exitCard.put(Side.valueOf(w[0]), tagOf(w)); break;   // exitcard: SIDE tag=NAME (R216)
        case "tagbanners": {   // tagbanners: SIDE tag=NAME per=N (R216)
          String per = "2"; for (String x : w) if (x.startsWith("per=")) per = x.substring(4);
          s.tagBanners.put(Side.valueOf(w[0]), new String[] { tagOf(w), per }); break;
        }
        case "firstcard": {   // firstcard: exclude=CARD,CARD (S116)
          s.firstCardExclude = EnumSet.noneOf(Card.class);
          for (String x : w) if (x.startsWith("exclude=")) for (String c : x.substring(8).split(",")) s.firstCardExclude.add(Card.valueOf(c));
          break;
        }
        case "flankforce": {   // flankforce: SIDE path=a+b+... banners=N scout=BOTH leadership=SIDE (R204)
          FlankForce f = new FlankForce(Side.valueOf(w[0]));
          for (int i = 1; i < w.length; i++) {
            if (w[i].startsWith("path=")) for (String x : w[i].substring(5).split("\\+")) f.path.add(Board.parse(x));
            else if (w[i].startsWith("banners=")) f.banners = Integer.parseInt(w[i].substring(8));
            else if (w[i].startsWith("scout=")) f.scout.addAll(sides(w[i].substring(6)));
            else if (w[i].startsWith("leadership=")) f.leadership.addAll(sides(w[i].substring(11)));
            else if (w[i].equals("everyturn")) f.everyTurn = true;
            else if (w[i].equals("blocked")) f.blocked = true;
          }
          s.flankForce = f; break;
        }
        default: throw new IllegalArgumentException("Unknown scenario key: " + key);
      }
    }
  }

  private static String tagOf(String[] w) { for (String x : w) if (x.startsWith("tag=")) return x.substring(4); throw new IllegalArgumentException("tag= missing: " + String.join(" ", w)); }
  private static Set<Side> sides(String v) { return v.equals("BOTH") ? EnumSet.allOf(Side.class) : EnumSet.of(Side.valueOf(v)); }

  public Board buildBoard() {
    Board b = new Board(cols, rows, grandLines);
    b.sideways = sideways;
    terrain.forEach(b::setTerrain);
    fieldWorks.forEach((h, dirs) -> { for (String d : dirs) { Hex n = Board.step(h, d); if (n != null) b.addFieldWorks(h, n); } });
    labels.forEach(b::setLabel);
    b.featureNames.putAll(featureNames);
    return b;
  }

  /** Rolica (French First Position), 17 August 1808 — core scenario 1. Terrain and set-up checked against the v5 module (B001 - Rolica1.vsav). */
  /** Built-in scenario texts (more are added as they are checked against the v5 setups). */
  public static List<String> builtIn() {
    List<String> l = new ArrayList<>(); l.add(ROLICA);
    // the library: ccnue/scenarios/index.txt lists the scenario codes in order (one per line)
    String idx = resource("ccnue/scenarios/index.txt");
    for (String c : idx == null ? new String[0] : idx.split("\\s+")) {
      if (c.isEmpty() || c.startsWith("#")) continue;
      String t = resource("ccnue/scenarios/" + c + ".txt"); if (t != null) l.add(t);
    }
    return l;
  }
  private String history;
  /** Historical background (English) from ccnue/scenarios/<code>.notes.txt, or "". */
  public String history() {
    if (history == null) { String h = code.isEmpty() ? null : resource("ccnue/scenarios/" + code + ".notes.txt"); history = h == null ? "" : h.trim(); }
    return history;
  }
  /**
   * The scenario's entry in the catalogue built from commandsandcolors.net and the v5 module (see catalogue.tsv), or
   * null. Fields: code, title, url, games, top%, bottom%, avgVpTop, avgVpBottom, author, box, category, armies(;),
   * tags(;), v5 set, v5 period, v5 type, historical winner, last game.
   */
  public String[] catalogue() { return catalogue(code); }
  /** The catalogue entry for a scenario code (also a 12 Days battle not open yet, known only by its code), or null. */
  public static String[] catalogue(String code) {
    if (code == null) return null;
    String k = code.matches("[A-Z]\\d{3}") ? code.substring(1) : code;   // B001 -> 001, S101 -> 101; EPIC01 as is
    return catalogueAll().get(k);
  }
  private static Map<String, String[]> catalogue;
  public static synchronized Map<String, String[]> catalogueAll() {
    if (catalogue == null) {
      catalogue = new HashMap<>();
      String t = resource("ccnue/scenarios/catalogue.tsv");
      if (t != null) for (String l : t.split("\n")) { if (l.startsWith("#") || l.isEmpty()) continue; String[] f = l.split("\t", -1); if (f.length >= 18) catalogue.put(f[0], f); }
    }
    return catalogue;
  }
  private static Map<String, String[]> arcNotes;
  /** The unit's notes from its Army Reference Card (2026 revision), retreat lines left out; empty if none. */
  public static synchronized String[] arcNotes(Types.Nation n, String code) {
    if (arcNotes == null) {
      arcNotes = new HashMap<>();
      String t = resource("ccnue/scenarios/arc_notes.tsv");
      if (t != null) for (String l : t.split("\n")) { if (l.startsWith("#") || l.isEmpty()) continue; String[] f = l.split("\t", -1); if (f.length >= 3 && !f[2].isEmpty()) arcNotes.put(f[0] + ":" + f[1], f[2].split("\\|")); }
    }
    return arcNotes.getOrDefault(n.name() + ":" + code, new String[0]);
  }
  /** Scenario files ship in the module (VASSAL's archive) or on the class path; the loader is set by the host. */
  public static java.util.function.Function<String, java.io.InputStream> loader = n -> Scenario.class.getResourceAsStream("/" + n);
  public static String resource(String name) {
    try (java.io.InputStream in = loader.apply(name)) { return in == null ? null : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
    catch (Exception e) { return null; }
  }

  public static final String ROLICA =
      "code: B001\n" +
      "collection: Base Game\n" +
      "campaign: Peninsular War 1808\n" +
      "designer: Richard Borg\n" +
      "official: yes\n" +
      "name: Roliça (French First Position)\n" +
      "date: 17 August 1808\n" +
      "board: 13 9\n" +
      "side: TOP British BRITISH cards=6 first commander=Wellesley portrait=ldr_ENG_Wellington.png historical=hist_ENG_Wellington.jpg\n" +
      "side: BOTTOM French FRENCH cards=5 commander=Delaborde portrait=ldr_FRA_Delaborde.png historical=hist_FRA_Delaborde.jpg\n" +
      "tactician: TOP 5\n" +
      "tactician: BOTTOM 4\n" +
      "banners: 5\n" +
      "terrain: FOREST 2,2 4,3 5,3 7,3 9,3 10,4 11,1 11,6\n" +
      "terrain: HILL 2,3 12,2 1,4 12,4 13,5 1,6 4,6 5,6 6,6 7,6 8,6 9,6 1,7 4,7 12,8 3,9 12,9\n" +
      "terrain: FORDABLE_RIVER 5,1 6,1 7,1 8,1 9,1 9,2 10,2 11,3 11,4 12,5 12,6 13,7\n" +
      "terrain: TOWN 10,7 5,9\n" +
      "label: 10,7 Rolica\n" +
      "label: 3,9 British Objective\n" +
      "label: 12,9 British Objective\n" +
      "unit: TOP PORTUGUESE LN 1,1\n" +
      "unit: TOP PORTUGUESE LC 1,2\n" +
      "unit: TOP PORTUGUESE LN 2,3\n" +
      "unit: TOP PORTUGUESE LT 4,3\n" +
      "unit: TOP BRITISH LN 6,1\n" +
      "unit: TOP BRITISH LN 5,2\n" +
      "unit: TOP BRITISH LN 6,2\n" +
      "unit: TOP BRITISH FA 7,2\n" +
      "unit: TOP BRITISH FA 8,2\n" +
      "unit: TOP BRITISH LT 9,2\n" +
      "unit: TOP BRITISH HC 12,1\n" +
      "unit: TOP BRITISH HA 12,2\n" +
      "unit: TOP BRITISH LN 12,3\n" +
      "unit: TOP BRITISH LN 13,3\n" +
      "leader: TOP BRITISH Wellesley 6,1\n" +
      "leader: TOP PORTUGUESE Trant 1,2\n" +
      "leader: TOP BRITISH Fergusson 11,2\n" +
      "unit: BOTTOM FRENCH LT 4,6\n" +
      "unit: BOTTOM FRENCH LN 5,6\n" +
      "unit: BOTTOM FRENCH LN 6,6\n" +
      "unit: BOTTOM FRENCH FA 7,6\n" +
      "unit: BOTTOM FRENCH LT 8,6\n" +
      "unit: BOTTOM FRENCH LN 5,7\n" +
      "unit: BOTTOM FRENCH LN 9,7\n" +
      "unit: BOTTOM FRENCH LC 3,8\n" +
      "unit: BOTTOM FRENCH LC 9,8\n" +
      "leader: BOTTOM FRENCH Delaborde 6,7\n" +
      "leader: BOTTOM FRENCH French_Leader 9,7\n" +
      "objective: TOP turnstart 3,9 12,9\n" +
      "rule: The two hill hexes on the French baseline are Victory Banner objective hexes for the British player: a British unit on one at the start of the British turn gains a temporary Victory Banner, kept while the unit stays there.\n" +
      "rule: The entire river is fordable.\n" +
      "objectiverule: 1\n" +
      "tour: OBJECTIVES | Special rule — Victory Banner objectives: the two hill hexes on the French baseline (outlined in gold). If a British unit is on one of them at the start of a British turn, the British gain a Victory Banner. The banner is temporary: it is lost as soon as that unit leaves the hex or is eliminated, and it can be gained again later. These hexes give the French nothing — the French aim is to stop the British reaching them.\n" +
      "tour: RIVER | Special rule — the stream: the whole river is fordable. Any unit may enter a river hex but must stop there. A unit in the river battles with 1 die fewer (melee and ranged). A unit attacking into the river in melee also rolls 1 die fewer (ranged fire into it is not reduced). The river does not block line of sight, and infantry in it may still form square.";
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.legacy;

import ccnue.engine.Board;
import ccnue.engine.Board.Hex;
import ccnue.engine.Board.Terrain;
import ccnue.engine.Card;
import ccnue.engine.Game;
import ccnue.engine.Piece;
import ccnue.engine.Scenario;
import ccnue.engine.Tactician;
import ccnue.engine.Types;
import ccnue.ui.I18n;
import ccue.engine.Side;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * A CCN saved game or log from v4.2.11 (or 4.2.12) or v5.1.0-beta17 read as a 5.2 position (Mark, 23 Nov 2026: "I want
 * the new module to be able to convert a saved game from 4.2.11 or 5.1.0beta17. That's it."). The old game's pieces are
 * read from the file alone ({@link VassalSave}); this class knows how those modules show a CCN game:
 * <ul>
 * <li>the scenario: the name the old module recorded, and the terrain on the battlefield, against this module's library;
 * <li>units and Leaders: each matched to the scenario's piece of the same side and type nearest where it set up (pieces
 * of one type are interchangeable), Leaders by name first; their hexes and blocks;
 * <li>the Victory Banner tracks: the units and banners on each side's track;
 * <li>the cards: each side's hand (Command and Tactician), the discard piles, the deck in use (70, 75 or 90 cards);
 * <li>the side on turn and the turn.
 * </ul>
 * The result is the payload of the engine's CONVERT override (Overrides.convert): the position is a legal 5.2 game from
 * the side's turn start, and everything after it is played under the rules. What cannot be carried (a turn part played,
 * a unit's square) is listed in the report. Game-only: the reading of CCN's old pieces; {@link VassalSave} is the part
 * any UE game could share.
 */
public final class CcnLegacy {
  /** The modules this reads (Mark, 23 Nov 2026: 4.2.11, or 4.2.12 if released; 5.1.0-beta17). */
  public static boolean supported(VassalSave s) {
    String v = s.moduleVersion;
    if (epic(s)) return v.startsWith("4.0.");   // Epic v4 (Mark, 22 Dec 2026: "i will need an epicv4 interface"): its 4.0 releases
    return s.moduleName.startsWith("Commands & Colors: Napoleonics") && (v.equals("4.2.11") || v.equals("4.2.12") || v.equals("5.1.0-beta17"));
  }
  /** The Epic v4 module ("Commands &amp; Colors: Napoleonics Epic &amp; Grand Battles"): Epic battles on its own board. */
  public static boolean epic(VassalSave s) { return s.moduleName.startsWith("Commands & Colors: Napoleonics Epic"); }

  /** What the conversion found. */
  public static final class Result {
    public Scenario scenario; public String scenarioText;
    public final List<Candidate> candidates = new ArrayList<>();
    public String nameHint = "";
    public final Set<String> options = new TreeSet<>();
    public String payload = "";
    public Side active; public int turn = 1;
    /** The game was dealt (cards in the hands), and the Command card the side on turn had played when it was saved (its
     *  turn part played), else null: a live room joined while a turn is under way (Mark's test report, 21 Dec 2026). */
    public boolean dealt, allDealt; public Card midCard;
    public final List<String> report = new ArrayList<>(), problems = new ArrayList<>();
    public int units, matched;
    public String source = "";
    /** Each old piece's id (VassalSave's) to the 5.2 piece it was matched with (the v4 turn reader's pairing). */
    public final Map<String, Integer> ids = new LinkedHashMap<>();
  }
  public static final class Candidate {
    public final String text; public final Scenario scenario; public final double score, terrain; public final boolean named;
    Candidate(String t, Scenario s, double score, double terrain, boolean named) { text = t; scenario = s; this.score = score; this.terrain = terrain; this.named = named; }
  }

  // ---------------------------------------------------------------- the old battlefield
  /**
   * An old module's hex grid in its Main Map's pixels. v4.2 and v5.1: hex centres 86.9 px apart, rows 75.4 px apart from
   * y 133; odd rows (full) start at x 75, even rows at 118. Epic v4's Epic board: 87.5 and 75.78 px, from y 134; odd rows
   * at x 102.25, even rows at 146 (its own HexGrid, as EpicPlay drives it). Hexes as far as the widest board the module has.
   */
  public static final class Grid {
    public final double x0, x0e, dx, y0, dy; public final int maxCols, maxRows;
    Grid(double x0, double x0e, double dx, double y0, double dy, int maxCols, int maxRows) { this.x0 = x0; this.x0e = x0e; this.dx = dx; this.y0 = y0; this.dy = dy; this.maxCols = maxCols; this.maxRows = maxRows; }
    public Hex hexAt(int x, int y) { return hexAt(x, y, maxCols, maxRows); }
    public Hex hexAt(int x, int y, int cols, int rows) {
      int r = (int) Math.round((y - y0) / dy) + 1;
      if (r < 1 || r > rows) return null;
      double base = r % 2 == 1 ? x0 : x0e;
      int c = (int) Math.round((x - base) / dx) + 1;
      if (Math.abs(x - (base + (c - 1) * dx)) > dx / 2 + 2 || Math.abs(y - (y0 + (r - 1) * dy)) > dy / 2 + 2) return null;
      int max = r % 2 == 1 ? cols : cols - 1;
      if (c < 1 || c > max) return null;
      return Board.hex(c, r);
    }
  }
  public static final Grid V4_GRID = new Grid(75, 118, 86.9, 133, 75.4, 13, 9), EPIC_GRID = new Grid(102.25, 146, 87.5, 134, 75.78, 26, 11);
  public static Grid grid(VassalSave s) { return epic(s) ? EPIC_GRID : V4_GRID; }
  static final double X0 = 75, X0E = 118, DX = 86.9, Y0 = 133, DY = 75.4;
  static Hex hexAt(int x, int y, int cols, int rows) { return V4_GRID.hexAt(x, y, cols, rows); }
  static final String MAIN = "Main Map";

  /** Terrain as compared between the old battlefield and a scenario (tiles that look alike counted as one). */
  static String terrainClass(String name) {
    String n = name.toLowerCase(Locale.ROOT);
    if (n.startsWith("hill") || n.startsWith("rugged hill")) return "HILL";
    if (n.startsWith("forest") || n.startsWith("walled garden")) return "FOREST";
    if (n.startsWith("town") || n.startsWith("church") || n.startsWith("windmill") || n.startsWith("walled farm") || n.startsWith("castle") || n.startsWith("tower")) return "TOWN";
    if (n.startsWith("marsh") || n.startsWith("frozen lake")) return "MARSH";
    if (n.startsWith("orchard")) return "ORCHARD";
    if (n.startsWith("river") || n.startsWith("bridge") || n.startsWith("lake") || n.startsWith("ford")) return "WATER";
    if (n.startsWith("sand quarry")) return "QUARRY";
    return null;
  }
  static String terrainClass(Terrain t) {
    switch (t) {
      case HILL: case RUGGED_HILL: return "HILL";
      case FOREST: case WALLED_GARDEN: return "FOREST";
      case TOWN: case CHURCH: case WINDMILL: case WALLED_FARM: case CASTLE: return "TOWN";
      case MARSH: case FROZEN_LAKE: return "MARSH";
      case ORCHARD: return "ORCHARD";
      case RIVER: case FORDABLE_RIVER: case BRIDGE: case LAKE: case FORD: return "WATER";
      case SAND_QUARRY: return "QUARRY";
      default: return null;
    }
  }

  // ---------------------------------------------------------------- the old units
  /** The old modules' unit names (after the army's name) to this module's type codes. */
  static final Map<String, String> TYPES = new LinkedHashMap<>();
  static {
    String[][] t = {
      { "Line Infantry", "LN" }, { "Light Infantry", "LT" }, { "Grenadier Infantry", "GR" }, { "Young Guard", "YG" }, { "Old Guard", "OG" },
      { "Militia Infantry", "MI" }, { "Foot Artillery", "FA" }, { "Horse Artillery", "HA" }, { "Guard Foot Artillery", "GFA" },
      { "Guard Horse Artillery", "GHA" }, { "Light Cavalry", "LC" }, { "Heavy Cavalry", "HC" }, { "Cuirassier Cavalry", "CU" },
      { "Guard Heavy Cavalry", "GHC" }, { "Guard Light Cavalry", "GLC" }, { "Lancer Cavalry", "LNCR" }, { "Light Lancer Cavalry", "LNCR" },
      { "Militia Light Lancer Cavalry", "MLNCR" }, { "Militia Lancer Cavalry", "MLNCR" }, { "Light Cossack Cavalry", "COS" }, { "Cossack Cavalry", "COS" },
      { "Grenzer Light Infantry", "GRZ" }, { "Reserve Infantry", "RI" }, { "Rifle Light Infantry", "RL" }, { "Rifle Infantry", "RL" },
      { "Guard Grenadier Infantry", "GG" }, { "Grenadier Guard Infantry", "GG" }, { "Light Guard Infantry", "GLT" }, { "Guard Light Infantry", "GLT" },
      { "Swiss Infantry", "SW" }, { "Rocket Artillery", "RB" }, { "Rocket Battery", "RB" }, { "Highland Infantry", "HI" }, { "Highland Rifle Infantry", "HI" },
      { "Guard Cuirassier Cavalry", "GCU" }, { "Garrison", "GAR" }, { "Militia Cavalry", "MC" },
    };
    for (String[] x : t) TYPES.put(x[0], x[1]);
  }
  static final Set<String> ARMIES = new HashSet<>(Arrays.asList("French", "British", "Portuguese", "Spanish", "Russian", "Austrian", "Prussian",
    "Hanoverian", "Saxon", "Bavarian", "Brunswick", "Dutch", "Belgian", "Polish", "Italian", "Neapolitan", "Swedish", "Westphalian", "Wurttemberg", "Württemberg", "Danish", "Swiss", "Ottoman", "Allied"));

  /** A unit or Leader as the old game shows it. */
  static final class Old {
    final VassalSave.Piece p; String side, army, code, name; boolean leader, conscript; int strength; Hex hex; String track;
    Old(VassalSave.Piece p) { this.p = p; }
    @Override public String toString() { return army + " " + (leader ? "Leader" + (name == null ? "" : " " + name) : code) + (hex == null ? "" : " @" + hex.c + "," + hex.r); }
  }
  static Old unit(VassalSave.Piece p) {
    String type = p.prop("Type"), bn = p.basicName();
    boolean leader = "Leader".equals(type) || bn.endsWith(" Leader"), unit = "Unit".equals(type);
    String army = p.prop("Army");
    String rest = bn;
    int sp = bn.indexOf(' ');
    if (sp > 0 && ARMIES.contains(bn.substring(0, sp))) { if (army.isEmpty()) army = bn.substring(0, sp); rest = bn.substring(sp + 1); }
    boolean conscript = rest.contains("(Conscript)");
    rest = rest.replaceAll("\\s*\\(.*?\\)", "").trim();
    String code = TYPES.get(rest);
    if (!leader && !(unit && code != null) && code == null) return null;
    if (!leader && !unit && code == null) return null;
    Old o = new Old(p); o.leader = leader; o.code = leader ? "LDR" : code; o.conscript = conscript; o.army = army;
    o.side = p.prop("Side");
    if (!o.side.equals("French") && !o.side.equals("Allies")) o.side = "French".equals(army) ? "French" : "Allies";
    if (leader) {
      String n = p.prop("LeaderName"); if (n.isEmpty()) n = p.prop("dName"); if (n.isEmpty()) n = p.prop("LBL");
      if (n.isEmpty() && !bn.endsWith(" Leader")) n = bn;   // 4.2.10 on: the Leader piece is named for him
      o.name = n.isEmpty() || n.contains("$") || n.contains("{") ? null : n;
    }
    o.strength = strength(p);
    return o;
  }
  static int strength(VassalSave.Piece p) {
    String s = p.prop("Strength");
    if (s.matches("\\d+")) return Integer.parseInt(s);
    String l = p.layer("Strength=");
    if (l != null) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("Strength=(\\d+)").matcher(l); if (m.find()) return Integer.parseInt(m.group(1)); }
    return 0;
  }

  static String norm(String s) {
    String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    return n.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
  }

  // ---------------------------------------------------------------- converting
  /**
   * The old game read against this module's scenario library (scenario texts). The best match is chosen; another of the
   * candidates may be given instead with {@link #convert(VassalSave, String)}.
   */
  public static Result convert(VassalSave s, List<String> library) {
    Result r = identify(s, library);
    if (r.candidates.isEmpty() || !good(r.candidates.get(0))) { r.problems.add(I18n.t("ui.legacy.noScenario")); return r; }
    return convert(s, r.candidates.get(0).text, r);
  }
  public static Result convert(VassalSave s, String scenarioText) { return convert(s, scenarioText, new Result()); }

  /** The scenario: the name the old game recorded, and its terrain, against each scenario of the library. */
  public static Result identify(VassalSave s, List<String> library) {
    Result r = new Result();
    String hint = s.globals.getOrDefault("scenarioName", "");
    for (VassalSave.Piece p : s.on(MAIN)) if ("Scenario".equals(p.basicName()) && !p.prop("scenarioName").isEmpty()) hint = p.prop("scenarioName");
    if (hint.toLowerCase(Locale.ROOT).contains("click here")) hint = "";
    r.nameHint = hint;
    String nh = norm(hint);
    List<VassalSave.Piece> main = s.on(MAIN);
    Grid gr = grid(s); boolean epic = epic(s);
    List<Candidate> c = new ArrayList<>();
    Map<String, Set<String>> oldTerrain = new HashMap<>(), oldUnitsBy = new HashMap<>();
    for (String text : library) {
      Scenario sc;
      try { sc = Scenario.parse(text); } catch (RuntimeException e) { continue; }
      if (epic ? sc.cols != 20 || sc.rows != 11 : sc.cols > 13 || sc.rows != 9) continue;   // the standard battlefield; Epic v4's: Epic battles (its Grand Battles: a later step)
      String key = sc.cols + "x" + sc.rows;
      Set<String> a = oldTerrain.computeIfAbsent(key, k -> oldTerrain(main, sc, gr));
      double terr = Math.max(terrainMatch(a, sc), terrainMatch(a, earlier(sc)));   // the map the old modules had, if since corrected
      // the units: how many of the old game's stand where a unit of the scenario sets up (tells apart scenarios on one
      // battlefield, as Kolin morning and afternoon)
      Set<String> ou = oldUnitsBy.computeIfAbsent(key, k -> oldUnits(main, sc, gr)), su = new HashSet<>();
      for (String[] x : sc.units) su.add(x[3].trim() + ":" + x[2]);
      int hit = 0; for (String x : ou) if (su.contains(x)) hit++;
      double units = ou.isEmpty() ? 0 : (double) hit / Math.max(ou.size(), su.size());
      String nn = norm(sc.name);
      boolean named = !nh.isEmpty() && !nn.isEmpty() && (nh.contains(nn) || nn.contains(nh));
      if (epic && sc.code != null && !nh.isEmpty() && nh.startsWith(norm(sc.code))) named = true;   // Epic v4 names its set-up "EPIC16 Medellin - 28 March 1809"
      c.add(new Candidate(text, sc, terr + (named ? 0.5 : 0) + 0.3 * units, terr, named));
    }
    c.sort((x, y) -> Double.compare(y.score, x.score));
    r.candidates.addAll(c.subList(0, Math.min(8, c.size())));
    return r;
  }

  /** The old game's terrain on the battlefield as "c,r:CLASS". */
  static Set<String> oldTerrain(List<VassalSave.Piece> main, Scenario sc, Grid gr) {
    Set<String> t = new HashSet<>();
    for (VassalSave.Piece p : main) { String cl = terrainClass(p.basicName()); Hex h = cl == null ? null : gr.hexAt(p.x, p.y, sc.cols, sc.rows); if (h != null) t.add(h.c + "," + h.r + ":" + cl); }
    return t;
  }
  /** How much of the old terrain and the scenario's agree (shared over all, 0 to 1). */
  static double terrainMatch(Set<String> a, Scenario sc) {
    Set<String> b = new HashSet<>();
    for (Map.Entry<Hex, Terrain> e : sc.terrain.entrySet()) { String cl = terrainClass(e.getValue()); if (cl != null) b.add(e.getKey().c + "," + e.getKey().r + ":" + cl); }
    Set<String> u = new HashSet<>(a); u.addAll(b); Set<String> i = new HashSet<>(a); i.retainAll(b);
    return u.isEmpty() ? 0 : (double) i.size() / u.size();
  }
  /** The scenario before its since/until corrections (the set-up the old modules had: MD07's earlier map). */
  static Scenario earlier(Scenario sc) { return sc.condOptions.isEmpty() ? sc : sc.forOptions(java.util.Collections.emptySet()); }

  /** The old game's units on the battlefield as "c,r:CODE". */
  static Set<String> oldUnits(List<VassalSave.Piece> main, Scenario sc, Grid gr) {
    Set<String> l = new HashSet<>();
    for (VassalSave.Piece p : main) { Old o = unit(p); if (o == null || o.leader) continue; Hex h = gr.hexAt(p.x, p.y, sc.cols, sc.rows); if (h != null) l.add(h.c + "," + h.r + ":" + o.code); }
    return l;
  }
  static Result convert(VassalSave s, String text, Result r) {
    Scenario sc = Scenario.parse(text);
    r.scenario = sc; r.scenarioText = text;
    r.source = "v" + s.moduleVersion + (s.log ? " log" : " save");
    if (!sc.condOptions.isEmpty()) {   // the old game on the scenario's earlier map: set out on today's (a new game has the corrections)
      Set<String> a = oldTerrain(s.on(MAIN), sc, grid(s));
      if (terrainMatch(a, earlier(sc)) > terrainMatch(a, sc) + 0.1) r.problems.add(I18n.t("ui.legacy.p.olderMap", sc.name));
    }
    Side french = sc.frenchSide() != null ? sc.frenchSide() : Side.BOTTOM;
    java.util.function.Function<String, Side> sideOf = v4 -> "French".equals(v4) ? french : french.other();
    // the deck in use: the Command cards in the game (70 base, 75 or 90 GMT)
    int cmd = 0; boolean tacs = false;
    List<VassalSave.Piece> cards = new ArrayList<>();
    for (VassalSave.Piece p : s.pieces.values()) {
      String ct = p.prop("Cardtype");
      if (!ct.equals("Command") && !ct.equals("Tactician")) continue;
      if (p.map.equals("HiddenDeckStorage") || p.map.isEmpty() || p.map.equals("null")) continue;
      cards.add(p);
      if (ct.equals("Command")) cmd++; else tacs = true;
    }
    String deck = cmd >= 83 ? "GMT90" : cmd >= 73 ? "GMT75" : "BASE";
    if (!"BASE".equals(deck) && !sc.baseDeckOnly) r.options.add("DECK:" + deck);
    // Epic v4's Iconic Commander (Napoleon: a card more in the deal, Scout keeps both; Kutuzov): the UE option
    if (epic(s) && !sc.iconic.isEmpty() && ("true".equals(s.globals.get("isNapoleon")) || "true".equals(s.globals.get("isKutusov")))) r.options.add("ICONIC");
    // (UE's new games always have them; Epic v4 asks for Napoleon and Kutuzov in its Scenario Options)
    if (epic(s)) for (String ic : sc.iconic.values()) if (ic.equals("NAPOLEON") && !"true".equals(s.globals.get("isNapoleon")) || ic.equals("KUTUZOV") && !"true".equals(s.globals.get("isKutusov"))) r.options.add(Game.ICONIC_OFF + ic);
    if ("BASE".equals(deck) && tacs) r.report.add(I18n.t("ui.legacy.r.tacsBase", cmd));
    r.report.add(I18n.t("ui.legacy.r.deck", I18n.t("BASE".equals(deck) ? "ui.legacy.r.deckBase" : "ui.legacy.r.deck" + deck.substring(3)), cmd));

    // the 5.2 game as set out, to match its pieces
    Game g = new Game(sc, new java.util.Random(0)); g.preview(r.options);
    // the old units and Leaders: on the battlefield, on a banner track, or off it
    List<double[]> slots = new ArrayList<>(); List<String> slotSide = new ArrayList<>();
    for (VassalSave.Piece p : s.on(MAIN)) {
      String bn = p.basicName();
      if (bn.endsWith(" VB Slot")) { slots.add(new double[] { p.x, p.y }); slotSide.add(bn.startsWith("French") ? "French" : "Allies"); }
    }
    List<Old> olds = new ArrayList<>();
    EnumMap<Side, Integer> banners = new EnumMap<>(Side.class); for (Side sd : Side.values()) banners.put(sd, 0);
    EnumMap<Side, List<String>> track = new EnumMap<>(Side.class); for (Side sd : Side.values()) track.put(sd, new ArrayList<>());
    for (VassalSave.Piece p : s.on(MAIN)) {
      String trackOf = null;
      for (int i = 0; i < slots.size(); i++) if (Math.abs(slots.get(i)[0] - p.x) < 44 && Math.abs(slots.get(i)[1] - p.y) < 30) trackOf = slotSide.get(i);
      String bn = p.basicName();
      if (trackOf != null && (bn.endsWith(" VP") || bn.endsWith(" Victory Banner"))) { banners.merge(sideOf.apply(trackOf), 1, Integer::sum); continue; }   // an objective's banner (Epic v4: "<nation> Victory Banner")
      Old o = unit(p);
      if (o == null) continue;
      if (trackOf != null) { o.track = trackOf; banners.merge(sideOf.apply(trackOf), 1, Integer::sum); olds.add(o); continue; }
      o.hex = grid(s).hexAt(p.x, p.y, sc.cols, sc.rows);
      if (o.hex != null) olds.add(o);
    }
    // matching: the scenario's pieces of the same side and type, nearest where they set up
    List<Piece> ue = new ArrayList<>(g.pieces());
    Map<Old, Piece> match = new LinkedHashMap<>();
    Set<Piece> used = new HashSet<>();
    // Leaders by name, whatever the side (an old set-up may stand a Leader of another army's colours in for him: EA02 Gouvion)
    for (Old o : olds) if (o.leader && o.name != null && !norm(o.name).contains("leader")) for (Piece p : ue) if (!used.contains(p) && p.isLeader() && p.name != null && norm(p.name).equals(norm(o.name))) { match.put(o, p); used.add(p); break; }
    // then by type, nearest first: the same army and Conscript; the same type; the same arm; last, the same arm of either
    // side (old set-ups stand other armies' pieces in for those they lacked: MB03's Neapolitans as Spanish and Portuguese)
    Set<String> armies = new HashSet<>(); for (Piece p : ue) armies.add(p.side.name() + ":" + p.nation.label);
    for (int pass = 0; pass < 4; pass++) {
      List<Object[]> pairs = new ArrayList<>();
      for (Old o : olds) {
        if (match.containsKey(o) || (pass == 3 && armies.contains(sideOf.apply(o.side).name() + ":" + o.army))) continue;   // either side: only an army its side lacks (a stand-in)
        for (Piece p : ue) {
          if (used.contains(p) || (pass < 3 && p.side != sideOf.apply(o.side)) || p.isLeader() != o.leader) continue;
          if (!o.leader) {
            if (pass < 2 && !p.type.code.equals(o.code)) continue;
            if (pass >= 2) { Types.UnitType t = anyType(o.code); if (t == null || t.arm != p.type.arm) continue; }
          }
          double d = (p.hex == null ? 30 : o.hex != null ? Board.distance(o.hex, p.hex) : 10);
          if (!o.leader && pass == 0 && (p.conscript != o.conscript || !p.nation.label.equals(o.army))) continue;   // the same army and Conscript first
          pairs.add(new Object[] { d, o, p });
        }
      }
      pairs.sort((x, y) -> Double.compare((Double) x[0], (Double) y[0]));
      for (Object[] x : pairs) { Old o = (Old) x[1]; Piece p = (Piece) x[2]; if (match.containsKey(o) || used.contains(p)) continue; match.put(o, p); used.add(p); }
    }
    StringBuilder pay = new StringBuilder();
    r.units = olds.size();
    EnumMap<Side, StringBuilder> cossacks = new EnumMap<>(Side.class);
    for (Old o : olds) {
      Piece p = match.get(o);
      if (p == null && "COS".equals(o.code) && o.hex != null && !sc.motherRussia.getOrDefault(sideOf.apply(o.side), java.util.Collections.emptySet()).isEmpty()) {
        // a Cossack Mother Russia brought on: a new piece, as the rule makes one
        StringBuilder b = cossacks.computeIfAbsent(sideOf.apply(o.side), k -> new StringBuilder());
        b.append(b.length() == 0 ? "" : ",").append(o.hex.c).append(',').append(o.hex.r).append(',').append(o.strength > 0 ? o.strength : 2);
        r.matched++; r.report.add(I18n.t("ui.legacy.r.cossack", o.hex.c + "," + o.hex.r));
        continue;
      }
      if (p == null) { r.problems.add(I18n.t("ui.legacy.p.unit", o.p.basicName() + (o.name != null && !o.p.basicName().equals(o.name) ? " " + o.name : ""), o.hex == null ? "-" : o.hex.c + "," + o.hex.r)); continue; }
      r.matched++;
      r.ids.put(o.p.id, p.id);
      if (o.track != null) {
        pay.append('G').append(p.id).append(';');
        track.get(sideOf.apply(o.track)).add(p.nation.name() + ":" + (p.isLeader() ? "LDR" : p.type.code) + ":" + Math.max(1, o.strength));
        continue;
      }
      int blocks = p.isLeader() ? 1 : o.strength > 0 ? o.strength : p.blocks;
      pay.append('U').append(p.id).append('=').append(o.hex.c).append(',').append(o.hex.r).append(',').append(blocks).append(';');
      if (!p.isLeader() && o.p.prop("SqMarker").matches("[1-9]\\d*")) r.report.add(I18n.t("ui.legacy.r.square", p.label(), o.hex.c + "," + o.hex.r));
    }
    for (Piece p : ue) if (!used.contains(p) && p.hex != null && !p.gone) {   // on the battlefield at the start and gone now
      pay.append('G').append(p.id).append(';');
      r.report.add(I18n.t("ui.legacy.r.gone", p.label()));
    }
    for (Map.Entry<Side, StringBuilder> e : cossacks.entrySet()) pay.append('N').append(e.getKey().name()).append('=').append(e.getValue()).append(';');
    for (Side sd : Side.values()) if (!track.get(sd).isEmpty()) pay.append('V').append(sd.name()).append('=').append(String.join(",", track.get(sd))).append(';');
    pay.append("B=").append(Side.TOP.name()).append(':').append(banners.get(Side.TOP)).append(',').append(Side.BOTTOM.name()).append(':').append(banners.get(Side.BOTTOM)).append(';');
    r.report.add(I18n.t("ui.legacy.r.banners", sc.sideName.get(Side.TOP), banners.get(Side.TOP), sc.sideName.get(Side.BOTTOM), banners.get(Side.BOTTOM)));

    // the side on turn
    String act = s.globals.getOrDefault("gActiveSide", "");
    r.active = act.equals("French") || act.equals("Allies") ? sideOf.apply(act) : sc.first;
    String t = s.globals.getOrDefault("gTurn", "");
    if (epic(s)) t = s.globals.getOrDefault("gTurn" + (act.equals("French") ? "French" : "Allies"), "");   // Epic v4 counts each side's turns
    r.turn = t.matches("\\d+") && Integer.parseInt(t) > 0 ? Integer.parseInt(t) : 1;
    // a turn part played: the card the side on turn played (v4.2: gCmdCardPlayed and gLastCmdCard; v5.1: activeCard
    // once its phase is past the card); the turn is played again from its start, with that card back in hand
    String playedCard = null;
    if ("true".equals(s.globals.get("gCmdCardPlayed"))) playedCard = s.globals.get("gLastCmdCard");
    else if (s.moduleVersion.startsWith("5.") && s.globals.getOrDefault("gPhase", "0").matches("[2-9]|\\d\\d")) playedCard = s.globals.get("activeCard");
    if (playedCard != null && playedCard.trim().isEmpty()) playedCard = null;

    // the cards
    EnumMap<Side, List<String>> hand = new EnumMap<>(Side.class), tac = new EnumMap<>(Side.class);
    for (Side sd : Side.values()) { hand.put(sd, new ArrayList<>()); tac.put(sd, new ArrayList<>()); }
    List<String> disc = new ArrayList<>(), tdisc = new ArrayList<>(), played = new ArrayList<>(), rack = new ArrayList<>();
    boolean epic = epic(s);
    Map<String, Card> cardBy = new HashMap<>(); for (Card c : Card.values()) cardBy.put(norm(c.title), c);
    cardBy.put("elan", Card.ELAN); cardBy.put("counterattack", Card.COUNTER_ATTACK); cardBy.put("givethemthecoldsteel", Card.GIVE_THEM_COLD_STEEL);
    Map<String, Tactician> tacBy = new HashMap<>(); for (Tactician x : Tactician.values()) tacBy.put(norm(x.title), x);
    for (VassalSave.Piece p : cards) {
      boolean isCmd = p.prop("Cardtype").equals("Command");
      String n = norm(p.basicName());
      String code;
      if (isCmd) { Card c = cardBy.get(n); if (c == null) c = cardBy.get(n + "flank"); if (c == null) { r.problems.add(I18n.t("ui.legacy.p.card", p.basicName())); continue; } code = c.name(); }
      else { Tactician x = tacBy.get(n); if (x == null) { r.problems.add(I18n.t("ui.legacy.p.card", p.basicName())); continue; } code = x.name(); }
      String dn = p.deck == null ? "" : p.deck;
      if (p.map.endsWith(" Hand") || p.map.matches("(French|Allies) Hand \\(.*\\)")) {   // Epic v4 4.0.4: "French Hand (C-i-C)"
        Side sd = sideOf.apply(p.map.startsWith("French") ? "French" : "Allies");
        (isCmd ? hand : tac).get(sd).add(code);
      } else if (dn.equals("Discard Pile")) disc.add(code);
      else if (dn.equals("Tactic Discard Pile") || dn.equals("Tactician Discard Pile")) tdisc.add(code);
      else if (dn.contains("Draw Deck") || dn.equals("Command Deck") || dn.equals("Tactician Deck")) { }
      else if (epic && p.map.equals("Courier Rack")) rack.add(code);   // Epic v4's Courier Rack
      else if (epic && dn.contains("Square Track")) {   // Epic v4's square track slots: back to their owner, as squares are not carried
        Side sd = sideOf.apply(dn.startsWith("French") ? "French" : "Allies"); hand.get(sd).add(code); r.report.add(I18n.t("ui.legacy.r.squareCard", sc.sideName.get(sd), p.basicName()));
      }
      else if (epic && p.map.endsWith("Scout Draw Window")) disc.add(code);   // a Scout's draw not yet chosen from
      else if (!epic && p.map.equals(MAIN) && isCmd && p.x > 1190 && (p.y < 300 || p.y > 600)) {   // a square track's card (Side Board slots): back to its owner, as squares are not carried
        Side sd = sideOf.apply(p.y < 300 ? "Allies" : "French"); hand.get(sd).add(code); r.report.add(I18n.t("ui.legacy.r.squareCard", sc.sideName.get(sd), p.basicName()));
      }
      else if (p.map.equals(MAIN)) { if (isCmd) played.add(code); else tdisc.add(code); }
    }
    if (!played.isEmpty()) { disc.addAll(played); r.report.add(I18n.t("ui.legacy.r.played", played.size())); }   // on the table: discarded
    if (playedCard != null) {
      Card pc = cardBy.get(norm(playedCard));
      if (pc != null && disc.remove(pc.name())) { r.midCard = pc; hand.get(r.active).add(pc.name()); r.report.add(I18n.t("ui.legacy.r.midTurn", sc.sideName.get(r.active), pc.title)); }
    }
    boolean dealt = false; for (Side sd : Side.values()) dealt |= !hand.get(sd).isEmpty() || !tac.get(sd).isEmpty();
    r.dealt = dealt; r.allDealt = true; for (Side sd : Side.values()) if (hand.get(sd).isEmpty() && tac.get(sd).isEmpty()) r.allDealt = false;
    if (!dealt) r.report.add(I18n.t("ui.legacy.r.notDealt"));
    for (Side sd : dealt ? Side.values() : new Side[0]) {
      pay.append('H').append(sd.name()).append('=').append(String.join(",", hand.get(sd))).append(';');
      if (!"BASE".equals(deck) || !tac.get(sd).isEmpty()) pay.append('T').append(sd.name()).append('=').append(String.join(",", tac.get(sd))).append(';');
      r.report.add(I18n.t("ui.legacy.r.hand", sc.sideName.get(sd), hand.get(sd).size(), tac.get(sd).size()));
    }
    if (dealt) pay.append("D=").append(String.join(",", disc)).append(';');
    if (dealt && !"BASE".equals(deck)) pay.append("E=").append(String.join(",", tdisc)).append(';');
    if (dealt && epic) pay.append("R=").append(String.join(",", rack)).append(';');
    if (dealt) pay.append("A=").append(r.active.name()).append(',').append(r.turn);
    else { r.active = sc.first; r.turn = 1; }
    r.payload = pay.toString().replaceAll(";$", "");
    return r;
  }
  /** A match to trust: most of the terrain the same, or the name the old game recorded and some of the terrain. */
  public static boolean good(Candidate c) { return c.terrain >= 0.6 || c.named && c.terrain >= 0.3; }
  static Types.UnitType anyType(String code) {
    for (Types.UnitType t : Types.allTypes()) if (t.code.equals(code)) return t;
    return null;
  }
  /** A short summary for the log and the chooser. */
  public static List<String> lines(Result r) { List<String> l = new ArrayList<>(r.report); l.addAll(r.problems); return Collections.unmodifiableList(l); }
}

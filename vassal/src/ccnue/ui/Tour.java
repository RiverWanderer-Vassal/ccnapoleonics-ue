// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.engine.Side;

import ccnue.engine.*;
import ccnue.engine.Board.Flank;
import ccnue.engine.Board.Terrain;
import ccnue.engine.Types.*;
import java.awt.Color;
import java.util.*;

/**
 * The scenario tours (Mark, 4 Nov 2026), made from the scenario itself so every scenario has them:
 * <ul>
 * <li>{@link #NORMAL}: the special rules only. The Victory Banner objectives one group at a time, each lit on its own,
 * then each other rule, lighting only the terrain it changes (a rule about fordable streams lights the streams, not the
 * bridges over them).</li>
 * <li>{@link #TUTORIAL}: the battle as a whole and how the module shows it - the sections, each army, the Leaders - then
 * the objectives and rules as above; at the end it offers a tour of the unit types deployed and of the terrain.</li>
 * <li>{@link #UNITS} and {@link #TERRAIN}: one step per unit type on the battlefield, or per kind of terrain, lit, with
 * its characteristics.</li>
 * </ul>
 * A step is {highlight spec, text}; a rule about a watercourse and its fords is one step of two phases
 * ({@link #twoPhase(String)}, "WATER:K&gt;FORD", its second text at {@link #PHASE2}). Specs (space-separated): "x,y" hexes; "OBJ:i" objective group i; "WATER:K,K" or
 * "TERRAIN:K,K" tiles of those kinds; "UNITS:side"; "TYPE:NATION:CODE"; "LEADERS"; "SECTIONS" (shaded by section);
 * "OFFER" (the last tutorial step: buttons for the unit and terrain tours). Unit and terrain steps also carry a hex and a short
 * text: the chooser shows that hex's hover card beside the battlefield and only the short text under it.
 */
public final class Tour {
  private Tour() {}
  public static final int NORMAL = 0, TUTORIAL = 1, UNITS = 2, TERRAIN = 3, OBJECTIVES = 4, LEADERS = 5;
  /** Where a unit, Leader or terrain step keeps which card goes beside the battlefield: "U" the unit alone, "L" the
   *  Leader alone, "T" the terrain alone (Mark, 12 Nov 2026: "only include the card for the type being toured"). */
  public static final int CARD = 5;

  public static List<String[]> steps(Game g, int mode) {
    switch (mode) {
      case TUTORIAL: return tutorial(g);
      case UNITS: return units(g);
      case TERRAIN: return terrain(g);
      case LEADERS: return leaders(g);
      case OBJECTIVES: {   // the rules shown with a unit type, the Leaders or a kind of terrain are left out, unless they light
        // places of their own (reinforcement hexes, an exit, a Flanking Force's path): those stay here as well
        Set<Integer> skip = new HashSet<>();
        for (int i : owned(g).keySet()) if (ruleHexes(g.scenario, g.scenario.specialRules.get(i).toLowerCase(Locale.ROOT)).isEmpty()) skip.add(i);
        return rules(g, false, skip);
      }
      default: return rules(g, false);
    }
  }
  /** What a step's card shows: "U", "L", "T", or "" (the hex's whole card). */
  public static String card(String[] step) { return step != null && step.length > CARD && step[CARD] != null ? step[CARD] : ""; }

  // ------------------------------------------------------------------ special rules about a unit type, Leaders or terrain

  /**
   * The special rules that are about a kind of piece rather than the objectives (Mark, 12 Nov 2026: "don't forget to
   * include special rules (not objectives) that apply to units or terrain of that type, e.g. Conscripts"): rule index ->
   * the steps it belongs to, "U:NATION:CODE[:C]" (a unit type; :C its Conscripts), "L" (the Leaders) or "T:KIND" (a kind of
   * terrain). A rule about banners stays with the objectives; one about none of these stays there too.
   */
  static Map<Integer, Set<String>> owned(Game g) {
    Scenario sc = g.scenario; Map<Integer, Set<String>> m = new TreeMap<>();
    Set<String> leaderNames = new HashSet<>(); for (Piece p : g.pieces()) if (p.isLeader() && p.name != null && !p.name.isEmpty()) leaderNames.add(p.name.toLowerCase(Locale.ROOT));
    for (int i = 0; i < sc.specialRules.size(); i++) {
      String rule = sc.specialRules.get(i); if (aboutBanners(rule)) continue;
      String en = rule.toLowerCase(Locale.ROOT); Set<String> to = new LinkedHashSet<>();
      for (String k : unitKeys(g)) if (aboutType(en, k, g)) to.add("U:" + k);
      if (en.matches("(?s).*\\bleaders?\\b.*")) to.add("L"); else for (String n : leaderNames) if (en.contains(n)) to.add("L");
      String spec = terrainSpec(g, en);
      for (String tok : spec.isEmpty() ? new String[0] : spec.replace("WATER:", "").replace("TERRAIN:", "").split("[,>\\s]+")) {
        if (tok.isEmpty() || tok.startsWith("ONLY")) continue;
        try { to.add("T:" + Terrain.valueOf(tok).name()); } catch (IllegalArgumentException e) { /* not a kind */ }
      }
      if (!to.isEmpty()) m.put(i, to);
    }
    return m;
  }
  /** A unit type key's piece kind named in a rule: its type (Line Infantry, Cossacks...) and, when the rule names a nation,
   *  this one; Conscripts by the word. */
  static boolean aboutType(String en, String key, Game g) {
    String[] k = key.split(":"); Nation n = Nation.valueOf(k[0]); boolean consc = k.length > 2;
    UnitType t = null; for (Piece p : g.pieces()) if (p.type != null && p.nation == n && p.type.code.equals(k[1])) { t = p.type; break; }
    if (t == null) return false;
    String name = t.name.toLowerCase(Locale.ROOT);
    for (Nation x : Nation.values()) name = name.replace(x.label.toLowerCase(Locale.ROOT) + " ", "");
    name = name.trim();
    boolean named = !name.isEmpty() && en.matches("(?s).*\\b" + java.util.regex.Pattern.quote(name) + "(s|es)?\\b.*");
    if (!named && name.endsWith("s") && en.contains(name.substring(0, name.length() - 1))) named = true;   // "Cossacks" / "Cossack"
    if (consc && en.matches("(?s).*\\bconscripts?\\b.*")) named = true;
    if (!named) return false;
    boolean anyNation = false, mine = false;
    for (Nation x : Nation.values()) if (en.matches("(?s).*\\b" + x.label.toLowerCase(Locale.ROOT) + "\\b.*")) { anyNation = true; if (x == n) mine = true; }
    if (n == Nation.BRITISH && en.matches("(?s).*\\b(allied|allies)\\b.*")) mine = true;
    return !anyNation || mine;
  }
  /** The unit types on the battlefield as tour keys, a nation's Conscripts apart from its other units of that type. */
  static List<String> unitKeys(Game g) {
    List<String> l = new ArrayList<>();
    for (Side s : new Side[] { g.scenario.first, g.scenario.first.other() }) for (Piece p : g.pieces()) if (p.side == s && !p.gone && !p.isLeader() && p.type != null) { String k = key(p); if (!l.contains(k)) l.add(k); }
    return l;
  }
  static String key(Piece p) { return p.nation.name() + ":" + p.type.code + (p.conscriptCounter() ? ":C" : "") + (BoardCanvas.trained(p) ? ":T" : ""); }
  /** The rules a step owns, as text lines after its heading. */
  static String ownRules(Game g, Map<Integer, Set<String>> own, String owner) {
    StringBuilder sb = new StringBuilder();
    for (Map.Entry<Integer, Set<String>> e : own.entrySet()) if (e.getValue().contains(owner)) sb.append("<br>").append(ruleText(g.scenario, e.getKey()));
    return sb.toString();
  }

  /** One step per Leader on the battlefield (first side first), with the rules about Leaders; his card alone. */
  static List<String[]> leaders(Game g) {
    List<String[]> l = new ArrayList<>(); Map<Integer, Set<String>> own = owned(g); String rules = ownRules(g, own, "L"); boolean first = true;
    for (Side s : new Side[] { g.scenario.first, g.scenario.first.other() }) for (Piece p : g.pieces()) {
      if (p.side != s || p.gone || !p.isLeader() || p.hex == null) continue;
      Piece u = g.unitAt(p.hex);
      String head = I18n.t("ui.tour.leaderStep", "<b>" + I18n.piece(g, p) + "</b>", I18n.side(g, s))
          + " " + (u != null && u.side == s ? I18n.t("ui.tour.leaderWith", I18n.text().unitType(u.type)) : I18n.t("ui.tour.leaderAlone"));
      String txt = head + (first ? rules : ""); first = false;   // the rules about Leaders once, with the first
      l.add(new String[] { p.hex.toString(), txt, p.hex.toString(), txt, null, "L" });
    }
    if (l.isEmpty()) l.add(new String[] { "", I18n.t("ui.tour.noLeaders") });
    return l;
  }

  // ------------------------------------------------------------------ special rules and objectives

  /**
   * The objectives, then the other special rules (tutorial: no "no special rules" line). Each objective is lit once, in
   * one step with the rules about it (Mark, 9 Nov 2026, #113, Friedland: "far too many tour steps - and
   * duplication/mixing of objective highlighting"):
   * <ul>
   * <li>objectives on the same hexes, or on some of the same hexes (each side's banner for the Wood of Sortlach; the two
   * ridges and the sixteen ridge hexes at Waterloo), are one group, unless one is a large area (a side of the river);</li>
   * <li>a rule about banners goes with the groups it is about ({@link #groupsNamed}), and a group, its rules and any
   * group a rule shares with them are one step;</li>
   * <li>a rule about banners that is about no objective (the Scout card banners, the banners a side starts with) is a
   * step of its own and lights no objective, nor every hex of a kind of terrain (all the woods, all the towns).</li>
   * </ul>
   */
  static List<String[]> rules(Game g, boolean inTutorial) { return rules(g, inTutorial, Collections.emptySet()); }
  /** As above, leaving out the rules shown with a unit type, the Leaders or a kind of terrain (skip). */
  static List<String[]> rules(Game g, boolean inTutorial, Set<Integer> skip) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    int nObj = sc.objectives.size();
    // objective groups: objectives sharing a hex (neither a large area) are one
    int[] og = new int[nObj]; for (int i = 0; i < nObj; i++) og[i] = i;
    for (int a = 0; a < nObj; a++) for (int b = a + 1; b < nObj; b++) {
      List<Board.Hex> ha = sc.objectives.get(a).hexes, hb = sc.objectives.get(b).hexes;
      boolean same = new HashSet<>(ha).equals(new HashSet<>(hb));
      if (same || (ha.size() <= AREA && hb.size() <= AREA && !Collections.disjoint(ha, hb))) og[find(og, b)] = find(og, a);
    }
    Map<Integer, List<Integer>> byRoot = new LinkedHashMap<>();
    for (int k = 0; k < nObj; k++) byRoot.computeIfAbsent(find(og, k), x -> new ArrayList<>()).add(k);
    List<List<Integer>> groups = new ArrayList<>(byRoot.values());
    List<List<Board.Hex>> ghex = new ArrayList<>();
    for (List<Integer> gr : groups) { List<Board.Hex> hs = new ArrayList<>(); for (int o : gr) for (Board.Hex h : sc.objectives.get(o).hexes) if (!hs.contains(h)) hs.add(h); ghex.add(hs); }
    // the number of hexes of each group, and of each objective in it ("the two center bridges" of the four)
    List<Set<Integer>> sizes = new ArrayList<>();
    for (int gi = 0; gi < groups.size(); gi++) { Set<Integer> z = new HashSet<>(); z.add(ghex.get(gi).size()); for (int o : groups.get(gi)) z.add(sc.objectives.get(o).hexes.size()); sizes.add(z); }
    // the rules about objectives, and the groups each one is about
    List<Integer> objRules = new ArrayList<>();
    for (int i = 0; i < sc.specialRules.size(); i++) if (aboutBanners(sc.specialRules.get(i))) objRules.add(i);
    Map<Integer, Set<Integer>> ruleGroups = new TreeMap<>();
    for (int i : objRules) {
      // a rule about units leaving the battlefield is a step of its own (AK01: "from the four marked hexes"), unless it is about an objective too
      { String lo = sc.specialRules.get(i).toLowerCase(Locale.ROOT); if (exitRule(lo) && !lo.contains("objective")) continue; }
      Set<Integer> m = groupsNamed(g, ghex, sizes, sc.specialRules.get(i));
      // of several, those for the side the rule gives the banner to ("The Coalition player gains ...")
      Side to = gainer(sc, sc.specialRules.get(i));
      if (m.size() > 1 && to != null) {
        Set<Integer> mine = new TreeSet<>();
        for (int gi : m) for (int o : groups.get(gi)) if (sc.objectives.get(o).forSide(to)) mine.add(gi);
        if (!mine.isEmpty()) m = mine;
      }
      if (!m.isEmpty()) ruleGroups.put(i, m);
    }
    // a banner held until an enemy unit exits (P412 Lübeck, objective "noexit"): the temporary-banner rule about exits
    for (int gi = 0; gi < groups.size(); gi++) {
      boolean noexit = false; for (int o : groups.get(gi)) if (sc.objectives.get(o).kind.equals("noexit")) noexit = true;
      if (!noexit) continue;
      for (int i : objRules) {
        String en = sc.specialRules.get(i).toLowerCase(Locale.ROOT);
        if (!ruleGroups.containsKey(i) && en.matches("(?s).*\\bexits?\\b.*") && en.matches("(?s).*\\btemporary\\b.*")) { ruleGroups.put(i, new HashSet<>(Set.of(gi))); break; }
      }
    }
    // a side of a river (P420 Wavre: "across the River Dyle", E601: "across the Goldbach"): the rule that says "across"
    for (int gi = 0; gi < groups.size(); gi++) {
      if (ghex.get(gi).size() <= AREA) continue;
      boolean added = false; for (int o : groups.get(gi)) if (sc.objectives.get(o).opt != null) added = true;
      if (!added) continue;   // only the objectives added with SCEN_1113 (the tours Mark reviewed on 10 Nov 2026 stay as they are)
      boolean taken = false; for (Set<Integer> m : ruleGroups.values()) if (m.contains(gi)) taken = true;
      if (taken) continue;
      for (int i : objRules) if (sc.specialRules.get(i).toLowerCase(Locale.ROOT).matches("(?s).*\\bacross\\b.*")) { ruleGroups.computeIfAbsent(i, x -> new HashSet<>()).add(gi); break; }
    }
    // the rest in order, when there is one rule left for each group left (a place the rule spells otherwise than the
    // battlefield: Semyanovskaya, Semenovka); not a rule about exits, Scout cards or the banners a side starts with
    List<Integer> restRules = new ArrayList<>(), restGroups = new ArrayList<>();
    for (int i : objRules) if (!ruleGroups.containsKey(i) && !aside(sc.specialRules.get(i))) restRules.add(i);
    for (int gi = 0; gi < groups.size(); gi++) { boolean has = false; for (Set<Integer> m : ruleGroups.values()) if (m.contains(gi)) has = true; if (!has && ghex.get(gi).size() <= AREA) restGroups.add(gi); }
    if (!restRules.isEmpty() && restRules.size() == restGroups.size())
      for (int j = 0; j < restRules.size(); j++) ruleGroups.put(restRules.get(j), new HashSet<>(Set.of(restGroups.get(j))));
    // a group, its rules and the groups those rules are also about make one step
    int[] comp = new int[groups.size()]; for (int i = 0; i < comp.length; i++) comp[i] = i;
    for (Set<Integer> m : ruleGroups.values()) { int first = -1; for (int gi : m) { if (first < 0) first = find(comp, gi); else comp[find(comp, gi)] = first; } }
    Map<Integer, List<Integer>> stepGroups = new LinkedHashMap<>();
    for (int gi = 0; gi < groups.size(); gi++) stepGroups.computeIfAbsent(find(comp, gi), x -> new ArrayList<>()).add(gi);
    // objectives that are not hexes held (Mark, 14 Dec 2026: "make sure all scenarios are calling out all objectives"):
    // Time Pressure (Scout cards) and exits over a baseline are Objectives steps of their own, an exit's hexes lit
    List<Integer> extra = new ArrayList<>();
    for (int i : objRules) if (!ruleGroups.containsKey(i) && !skip.contains(i) && ownObjective(sc.specialRules.get(i))) extra.add(i);
    int n = stepGroups.size() + extra.size(), k = 0;
    for (List<Integer> sg : stepGroups.values()) {
      StringBuilder spec = new StringBuilder(); List<Integer> objs = new ArrayList<>();
      for (int gi : sg) for (int o : groups.get(gi)) objs.add(o);
      Collections.sort(objs);
      for (int o : objs) spec.append(spec.length() == 0 ? "" : " ").append("OBJ:").append(o);
      List<String> parts = new ArrayList<>();
      for (Map.Entry<Integer, Set<Integer>> e : ruleGroups.entrySet()) if (!Collections.disjoint(e.getValue(), sg)) parts.add(ruleText(sc, e.getKey()));
      if (parts.isEmpty()) for (int o : objs) parts.add(objectiveText(g, sc.objectives.get(o)));
      String head = n > 1 ? I18n.t("ui.tour.objGroup", ++k, n) + " " : "";
      l.add(new String[] { spec.toString(), head + String.join("<br>", parts) });
    }
    for (int i : extra) {
      String en = sc.specialRules.get(i).toLowerCase(Locale.ROOT);
      String spec = exitRule(en) ? exitSpec(g) : "";
      String head = n > 1 ? I18n.t("ui.tour.objGroup", ++k, n) + " " : "";
      l.add(new String[] { spec, head + ruleText(sc, i) });
    }
    for (int i = 0; i < sc.specialRules.size(); i++) {
      if (ruleGroups.containsKey(i) || skip.contains(i) || extra.contains(i)) continue;
      String en = sc.specialRules.get(i).toLowerCase(Locale.ROOT);
      String spec = terrainSpec(g, en);
      if (objRules.contains(i) && !spec.startsWith("WATER:")) spec = "";   // its terrain is the objectives' (or it is about none)
      String own = ruleHexes(sc, en);   // SCEN_1113 rules: a named command, its exit hex, a Flanking Force's path
      if (!own.isEmpty() && !spec.startsWith("WATER:")) spec = own;
      String txt = ruleText(sc, i);
      // a watercourse: the one the rule names (Mark, 10 Nov 2026: "one step per named watercourse"), else by kind; with
      // its exceptions (fords, bridges) in a second phase
      if (spec.startsWith("WATER:")) { l.add(waterStep(g, sc, i, spec)); continue; }
      l.add(new String[] { spec, txt });
    }
    // the Community rules this game is played with, a step each after the scenario's own (Mark, 23 Dec 2026: "The
    // "special" rules walkthrough should cover the variant(s) as well"); nothing lit, the rule as its hover gives it
    l.addAll(variantSteps(g));
    if (l.isEmpty() && !inTutorial) l.add(new String[] { "", I18n.t("ui.tour.noRules") });
    return l;
  }
  /** A step for each Community rule in play (none for a game without them, such as the browser's preview). */
  static List<String[]> variantSteps(Game g) {
    List<String[]> l = new ArrayList<>();
    for (String k : CommunityRules.variants(g.options()))
      l.add(new String[] { "", I18n.t("ui.crules.tourStep", "<b>" + BattleNotes.esc(CommunityRules.name(k)) + "</b>", BattleNotes.esc(CommunityRules.rule(k))) });
    return l;
  }
  // ------------------------------------------------------------------ two-phase watercourse steps (Mark, 10 Nov 2026)

  /** Where a two-phase step keeps its second text: {spec, phase-1 text, "", "", phase-2 text}. The spec is
   *  "WATER:BASE,BASE&gt;SPECIAL,SPECIAL [ONLY:x,y;x,y...]": the watercourse first, then the kinds that are its exceptions,
   *  and, for a named watercourse, its hexes; [3] is "split" when the rule's text has a separate second part. */
  public static final int PHASE2 = 4;
  /** The second phase's text of a step, or null for a step of one phase. */
  public static String phase2(String[] step) { return step != null && step.length > PHASE2 ? step[PHASE2] : null; }
  public static boolean twoPhase(String spec) { return spec != null && spec.startsWith("WATER:") && waterToken(spec).contains(">"); }
  /** A step lighting one named watercourse (or several the rule names), not every watercourse of a kind. */
  public static boolean named(String spec) { return spec != null && spec.startsWith("WATER:") && spec.contains(" ONLY:"); }
  /** A step lit by kind whose rule speaks of bridges: the hexes of those kinds and their bridges, listed. */
  public static boolean byKind(String spec) { return spec != null && spec.contains(" BYKIND "); }
  static String waterToken(String spec) { int k = spec.indexOf(' '); return k < 0 ? spec : spec.substring(0, k); }
  /** The number of steps a watercourse step stood for when each kind of watercourse had its own (for TourCheck). */
  public static int kinds(String spec) { return spec != null && spec.startsWith("WATER:") ? waterToken(spec).substring(6).split("[,>]").length : 1; }
  /** Whether the step's text was split into a general and a special part (for TourCheck). */
  public static boolean textSplit(String[] step) { return phase2(step) != null && "split".equals(step[3]); }

  /**
   * The step for a rule about watercourses. A rule that names watercourses (by a feature or label of the battlefield)
   * lights those only, with their own fords and bridges; its exceptions are the fords and bridges it speaks of. A rule
   * that names none lights by kind, as before: a rule about several kinds is one step, its exception the fords (else the
   * river that is "the exception" to fordable streams).
   */
  static String[] waterStep(Game g, Scenario sc, int i, String spec) {
    String txt = ruleText(sc, i), en = sc.specialRules.get(i).toLowerCase(Locale.ROOT);
    Set<Terrain> want = EnumSet.noneOf(Terrain.class); for (String x : spec.substring(6).split(",")) want.add(Terrain.valueOf(x));
    Set<Board.Hex> nm = new LinkedHashSet<>(); for (Set<Board.Hex> hs : namesIn(g, sc.specialRules.get(i)).values()) nm.addAll(hs);
    Set<Terrain> have = EnumSet.noneOf(Terrain.class); for (Board.Hex h : nm) have.add(g.board.tile(h));
    List<Terrain> base = new ArrayList<>(); for (Terrain t : new Terrain[] { Terrain.FORDABLE_RIVER, Terrain.RIVER, Terrain.LAKE }) if (have.contains(t)) base.add(t);
    if (!base.isEmpty() && have.containsAll(want)) {   // the named watercourses have every kind the rule is about
      List<Terrain> exc = new ArrayList<>();
      if (have.contains(Terrain.FORD) && en.matches("(?s).*\\b(fords?|forded)\\b.*")) exc.add(Terrain.FORD);
      if (have.contains(Terrain.BRIDGE) && en.matches("(?s).*\\bbridges?\\b.*")) exc.add(Terrain.BRIDGE);
      // its bridges only when the rule speaks of one (Mark, 10 Nov 2026: "if the special rule doesn't mention the bridge,
      // don't highlight it at all")
      StringBuilder only = new StringBuilder(" ONLY:");
      for (Board.Hex h : nm) if (exc.contains(Terrain.BRIDGE) || g.board.tile(h) != Terrain.BRIDGE) only.append(only.length() > 6 ? ";" : "").append(h);
      if (exc.isEmpty()) return new String[] { "WATER:" + join(base) + only, txt + "<br>" + waterLegend(g, "WATER:" + join(base)) };
      return twoPhase(g, sc, i, base, exc, only.toString());
    }
    // by kind: a rule that speaks of a bridge also lights the bridges of those watercourses, as its exceptions
    List<Board.Hex> bridges = new ArrayList<>();
    if (en.matches("(?s).*\\bbridges?\\b.*"))
      for (Board.Hex h : g.board.allHexes()) if (g.board.tile(h) == Terrain.BRIDGE) for (Board.Hex n : g.board.neighbours(h)) if (want.contains(g.board.tile(n))) { bridges.add(h); break; }
    String only = "";
    if (!bridges.isEmpty()) {
      StringBuilder o = new StringBuilder(" BYKIND ONLY:");
      for (Board.Hex h : g.board.allHexes()) if (want.contains(g.board.tile(h)) || bridges.contains(h)) o.append(o.length() > 13 ? ";" : "").append(h);
      only = o.toString();
    }
    List<Terrain> ks = new ArrayList<>(want);
    if (want.size() == 1) {
      if (bridges.isEmpty()) return new String[] { spec, txt + "<br>" + waterLegend(g, spec) };
      return twoPhase(g, sc, i, ks, List.of(Terrain.BRIDGE), only);
    }
    Terrain special = ks.contains(Terrain.FORD) ? Terrain.FORD : ks.contains(Terrain.RIVER) ? Terrain.RIVER : ks.get(ks.size() - 1);
    ks.remove(special);
    return twoPhase(g, sc, i, ks, bridges.isEmpty() ? List.of(special) : List.of(special, Terrain.BRIDGE), only);
  }
  /** One step of two phases: the whole text and the watercourse, then its exceptions flash and their legend comes in.
   *  A rule whose later sentences are about the exceptions (and only then) keeps those for the second phase (Mark:
   *  "this river is fordable", then "the marked fords are special"); otherwise all the text is the first phase's. */
  static String[] twoPhase(Game g, Scenario sc, int i, List<Terrain> base, List<Terrain> exc, String only) {
    String spec = "WATER:" + join(base) + ">" + join(exc) + only;
    String en = sc.specialRules.get(i), loc = I18n.text().scenarioPart(sc, "rule." + (i + 1));
    List<String> se = sentences(en), sl = sentences(loc);
    String re = exc.contains(Terrain.FORD) || exc.contains(Terrain.BRIDGE) ? "(?s).*\\b(fords?|bridges?)\\b.*" : "(?s).*\\b(except(ion)?|not fordable|unfordable|impassable)\\b.*";
    int at = -1; for (int k = 1; k < se.size() && at < 0; k++) if (se.get(k).toLowerCase(Locale.ROOT).matches(re)) at = k;
    String one = loc, two = "";
    if (at > 0 && sl.size() == se.size()) { one = String.join(" ", sl.subList(0, at)); two = String.join(" ", sl.subList(at, sl.size())); }
    String p1 = I18n.t("ui.tour.rule", i + 1, one) + "<br>" + waterLegend(g, "WATER:" + join(base));
    String p2 = (two.isEmpty() ? "" : two + "<br>") + waterLegend(g, "WATER:" + join(exc));
    return new String[] { spec, p1, "", two.isEmpty() ? "" : "split", p2 };
  }

  // ------------------------------------------------------------------ named watercourses (Mark, 10 Nov 2026)

  public static boolean wet(Terrain t) { return t == Terrain.RIVER || t == Terrain.FORDABLE_RIVER || t == Terrain.FORD || t == Terrain.BRIDGE || t == Terrain.LAKE; }
  static boolean crossing(Terrain t) { return t == Terrain.FORD || t == Terrain.BRIDGE; }
  static final Set<String> GENERIC = Set.of("the", "river", "rivers", "stream", "streams", "brook", "creek", "fords", "ford", "la", "le", "rio", "riviere", "of");
  /** A watercourse's name as the words that tell it from others ("River Alle", "Kolocha_fords": alle, kolocha). */
  static List<String> nameKey(String name) { List<String> w = words(name.replace('_', ' ')); w.removeIf(GENERIC::contains); return w; }
  /**
   * The named watercourses of the battlefield: each name's hexes. A "feature:" line names its hexes outright; a label on a
   * watercourse hex (or beside one, when it calls itself a river, stream, brook, creek or canal) names the watercourse
   * reached from there: its hexes of the same kind (fordable or not, lake), through its fords and bridges, but not into
   * a feature of another name. Each gets the fords and bridges in or beside it. Keys are {@link #nameKey}s joined by spaces.
   */
  public static Map<String, Set<Board.Hex>> namedWater(Game g) {
    Board b = g.board; Scenario sc = g.scenario;
    Map<String, Set<Board.Hex>> out = new LinkedHashMap<>();
    Map<Board.Hex, String> owner = new HashMap<>();
    for (Map.Entry<Board.Hex, String> e : sc.featureNames.entrySet()) {
      if (!b.onBoard(e.getKey()) || !wet(b.tile(e.getKey()))) continue;
      String k = String.join(" ", nameKey(e.getValue())); if (k.length() < 3) continue;
      out.computeIfAbsent(k, x -> new LinkedHashSet<>()).add(e.getKey()); owner.put(e.getKey(), k);
    }
    for (Map.Entry<Board.Hex, String> e : sc.labels.entrySet()) {
      String k = String.join(" ", nameKey(e.getValue())); if (k.length() < 3 || out.containsKey(k)) continue;
      List<Board.Hex> at = sc.labelSpans.containsKey(e.getKey()) ? sc.labelSpans.get(e.getKey()) : List.of(e.getKey());
      List<Board.Hex> seeds = new ArrayList<>(); for (Board.Hex h : at) if (b.onBoard(h) && wet(b.tile(h))) seeds.add(h);
      if (seeds.isEmpty() && e.getValue().toLowerCase(Locale.ROOT).matches("(?s).*\\b(river|stream|brook|creek|canal|bach)\\b.*"))
        for (Board.Hex h : at) if (b.onBoard(h)) for (Board.Hex n : b.neighbours(h)) if (wet(b.tile(n)) && !seeds.contains(n)) seeds.add(n);
      if (seeds.isEmpty()) continue;
      Set<Terrain> kind = EnumSet.noneOf(Terrain.class);
      for (Board.Hex h : seeds) { Terrain t = b.tile(h); if (!crossing(t)) kind.add(t); else for (Board.Hex n : b.neighbours(h)) if (wet(b.tile(n)) && !crossing(b.tile(n))) kind.add(b.tile(n)); }
      Set<Board.Hex> hs = new LinkedHashSet<>(); Deque<Board.Hex> q = new ArrayDeque<>();
      for (Board.Hex h : seeds) if (owner.get(h) == null && hs.add(h)) q.add(h);
      while (!q.isEmpty()) {
        Board.Hex h = q.poll();
        for (Board.Hex n : b.neighbours(h)) {
          Terrain t = b.tile(n);
          if (hs.contains(n) || owner.containsKey(n) || !(kind.contains(t) || crossing(t))) continue;
          hs.add(n); q.add(n);
        }
      }
      if (!hs.isEmpty()) out.put(k, hs);
    }
    // the fords and bridges in or beside each (a feature line may list its watercourse without them)
    for (Map.Entry<String, Set<Board.Hex>> e : out.entrySet()) {
      Set<Board.Hex> add = new LinkedHashSet<>();
      for (Board.Hex h : e.getValue()) for (Board.Hex n : b.neighbours(h)) {
        if (!crossing(b.tile(n)) || e.getValue().contains(n) || (owner.containsKey(n) && !owner.get(n).equals(e.getKey()))) continue;
        int on = 0; for (Board.Hex m : b.neighbours(n)) if (e.getValue().contains(m)) on++;
        if (on >= 2 || continues(b, e.getValue(), n)) add.add(n);
      }
      e.getValue().addAll(add);
    }
    return out;
  }
  /** A crossing at the end of a watercourse's listed hexes, or between it and the edge of the battlefield. */
  static boolean continues(Board b, Set<Board.Hex> course, Board.Hex n) {
    int on = 0, wetOther = 0; for (Board.Hex m : b.neighbours(n)) { if (course.contains(m)) on++; else if (wet(b.tile(m))) wetOther++; }
    return on == 1 && (wetOther == 0 || b.neighbours(n).size() < 6);
  }
  /** The named watercourses a rule names: each name's hexes. */
  public static Map<String, Set<Board.Hex>> namesIn(Game g, String rule) {
    List<String> w = words(rule); Map<String, Set<Board.Hex>> out = new LinkedHashMap<>();
    for (Map.Entry<String, Set<Board.Hex>> e : namedWater(g).entrySet()) {
      String[] k = e.getKey().split(" ");
      for (int at = 0; at + k.length <= w.size(); at++) {
        boolean ok = true; for (int x = 0; x < k.length && ok; x++) ok = sameWord(k[x], w.get(at + x));
        // "east of the Picador Bridge": a crossing named after it, a pointer to a place, not the watercourse
        if (ok && at + k.length < w.size() && w.get(at + k.length).matches("bridges?|fords?")) continue;
        if (ok) { out.put(e.getKey(), e.getValue()); break; }
      }
    }
    return out;
  }
  /** A text's sentences (". ", "! ", "? " or a full stop of the CJK languages). */
  static List<String> sentences(String s) {
    List<String> l = new ArrayList<>();
    for (String x : s.trim().split("(?<=[.!?])\\s+(?=\\S)|(?<=[\u3002\uff01\uff1f])")) if (!x.trim().isEmpty()) l.add(x.trim());
    return l;
  }
  /** The watercourse kinds of a two-phase spec: [0] the base kinds, [1] the special kind. */
  static Set<Terrain>[] phaseKinds(String spec) {
    String[] p = waterToken(spec).substring(6).split(">");
    @SuppressWarnings("unchecked") Set<Terrain>[] out = new Set[] { EnumSet.noneOf(Terrain.class), EnumSet.noneOf(Terrain.class) };
    for (int k = 0; k < 2; k++) for (String x : p[k].split(",")) out[k].add(Terrain.valueOf(x));
    return out;
  }
  /** Whether a hex is of a two-phase step's special kind (the hexes that flash in its second phase). */
  public static boolean special(Game g, String spec, Board.Hex h) { return twoPhase(spec) && phaseKinds(spec)[1].contains(g.board.tile(h)); }
  /** The hexes a step lights in a phase: in the first, the watercourse and the fords in it (not a river that is the
   *  exception: that comes in the second); in the second, all. */
  public static List<Board.Hex> hexes(Game g, String spec, int phase) {
    if (!twoPhase(spec) || phase >= 2 || named(spec)) return hexes(g, spec);
    Set<Terrain>[] k = phaseKinds(spec);
    List<Board.Hex> l = new ArrayList<>();
    for (Board.Hex h : g.board.allHexes()) {
      Terrain t = g.board.tile(h);
      if (k[0].contains(t) || (t == Terrain.FORD && k[1].contains(t) && baseNeighbour(g, k[0], h) != null)) l.add(h);
    }
    return l;
  }
  static Board.Hex baseNeighbour(Game g, Set<Terrain> base, Board.Hex h) {
    for (Board.Hex n : g.board.neighbours(h)) if (base.contains(g.board.tile(n))) return n;
    return null;
  }
  /** A hex's colour in a phase: a ford or bridge takes the colour of the watercourse it is in, but for an exception in
   *  the second phase. */
  public static Color colour(Game g, String spec, Board.Hex h, int phase) {
    if (named(spec) && crossing(g.board.tile(h)) && !(phase >= 2 && special(g, spec, h))) {
      List<Board.Hex> in = hexes(g, spec); Set<Board.Hex> seen = new HashSet<>(); Deque<Board.Hex> q = new ArrayDeque<>(List.of(h)); seen.add(h);
      while (!q.isEmpty()) {   // the nearest hex of the watercourse itself, through its other crossings
        Board.Hex x = q.poll();
        for (Board.Hex n : g.board.neighbours(x)) {
          if (!in.contains(n) || !seen.add(n)) continue;
          if (!crossing(g.board.tile(n))) return colour(g, spec, n);
          q.add(n);
        }
      }
      return colour(g, spec, h);
    }
    if (twoPhase(spec) && phase < 2 && special(g, spec, h)) { Board.Hex n = baseNeighbour(g, phaseKinds(spec)[0], h); if (n != null) return colour(g, spec, n); }
    return colour(g, spec, h);
  }

  /** Objectives larger than this (a side of the river, a section) are areas: they are not grouped with others they overlap. */
  static final int AREA = 20;
  static String ruleText(Scenario sc, int i) { return I18n.t("ui.tour.rule", i + 1, I18n.text().scenarioPart(sc, "rule." + (i + 1))); }
  static int find(int[] p, int x) { while (p[x] != x) x = p[x] = p[p[x]]; return x; }
  /** The side a rule gives its banners to: the army named just before the first "gains" ("The French player gains",
   *  "the Allies gain", "the Russian Army gains"), or null. */
  static Side gainer(Scenario sc, String rule) {
    List<String> w = words(rule);
    for (int i = 0; i < w.size(); i++) {
      if (!w.get(i).matches("gains?|earns?|receives?|scores?")) continue;
      for (int j = Math.max(0, i - 3); j < i; j++) for (Side s : Side.values()) {
        String nm = sc.sideName.get(s); if (nm == null) continue;
        List<String> nw = words(nm); if (nw.isEmpty()) continue;
        String a = nw.get(0), b = w.get(j);
        if (a.length() >= 4 && b.length() >= 4 && a.substring(0, 4).equals(b.substring(0, 4))) return s;   // Allied: the Allies
      }
      return null;
    }
    return null;
  }
  static boolean aboutBanners(String rule) { String en = rule.toLowerCase(Locale.ROOT); return en.contains("objective") || en.contains("banner") || en.contains("victory"); }
  /** A rule about banners that is not about hexes held: exits, Scout cards, or only the banners a side starts with. */
  /** The hexes of a rule about a scenario's own pieces (SCEN_1113), as "x,y" tokens, or "": the units of a named command
   *  (tag:, R216 Davout's) and the exit hex it leaves by; a Flanking Force's path (R204). Lower-case rule text. */
  static String ruleHexes(Scenario sc, String en) {
    Set<Board.Hex> l = new LinkedHashSet<>();
    if (sc.flankForce != null && (en.contains("flanking force") || (sc.flankForce.everyTurn && en.contains("baggage")))) l.addAll(sc.flankForce.path);
    if (en.contains("reinforcement")) for (Scenario.Arrival a : sc.arrivals) l.addAll(a.hexes);   // GG02, MD15: where they set up
    l.addAll(sixthPass(sc, en));   // TC01, MB04, PM01 (SCEN_1118)
    if (sc.scoutSupply != null && en.contains("short supply")) l.addAll(sc.scoutSupplyExcept);   // FG01: Elvas and Campo Maior, the exceptions
    // SCEN_1117: WO02 the raft bridge; LC02 The Point; a unit kept where it is (PM02, KB02, MM12): its hexes
    if (sc.raft != null && en.contains("raft")) l.add((Board.Hex) sc.raft[0]);
    if (en.contains("redoubt")) for (Object[] f : sc.fireReduce) l.add((Board.Hex) f[0]);
    for (String[] u : sc.units) {
      String fl = u[4];
      if (fl.contains("stay=") && en.matches("(?s).*\\b(must remain|may not voluntarily leave|must stay)\\b.*")) for (String x : fl.replaceAll(".*stay=(\\S+).*", "$1").split("\\+")) l.add(Board.parse(x));
      if (fl.matches("(?s).*\\bnomove\\b.*") && en.contains("may not move") && u[3].contains(",")) l.add(Board.parse(u[3]));
    }
    for (Map.Entry<Board.Hex, String> e : sc.unitTags.entrySet()) {
      if (!en.contains(e.getValue().toLowerCase(Locale.ROOT))) continue;
      l.add(e.getKey());
      if (en.matches("(?s).*\\bexits?\\b.*")) for (Scenario.Exit x : sc.exits) if (x.hex != null && e.getValue().equals(x.tag)) l.add(x.hex);
    }
    // a rule about leaving the battlefield: its exit hexes, where the scenario names them (P406 Halle, Mark, 5 Dec 2026:
    // "you missed out the exit banner objective in the initial tour": the step lit nothing, so films left it out)
    if (en.matches("(?s).*\\bexits?\\b.*")) for (Scenario.Exit x : sc.exits) if (x.tag == null) { if (x.hex != null) l.add(x.hex); l.addAll(x.hexes); }
    StringBuilder b = new StringBuilder(); for (Board.Hex h : l) b.append(b.length() == 0 ? "" : " ").append(h);
    return b.toString();
  }
  /** SCEN_1118: a group's entry hexes when a rule names the group (TC01 d'Este and Mondet, MB04 Adam, Emil, Grandjean);
   *  an area when a rule speaks of the side of it (MB04 "the French side of the Souffel"); PM01's gunboats' reach. */
  static Set<Board.Hex> sixthPass(Scenario sc, String en) {
    Set<Board.Hex> l = new LinkedHashSet<>();
    if (sc.entries.isEmpty() && sc.areas.isEmpty() && sc.gunboats == null) return l;
    Board b = sc.buildBoard();
    for (Scenario.Entry e : sc.entries) {
      if (!en.contains(e.group.toLowerCase(Locale.ROOT))) continue;
      if (!e.hexes.isEmpty()) { l.addAll(e.hexes); continue; }
      for (Board.Hex h : b.allHexes()) if (h.r == b.baselineRow(e.side) && (e.baseline.equals("ALL") || b.flanks(h, e.side).contains(Board.Flank.valueOf(e.baseline)))) l.add(h);
    }
    for (Map.Entry<String, List<Board.Hex>> a : sc.areas.entrySet()) if (en.contains("side of the " + a.getKey().toLowerCase(Locale.ROOT))) l.addAll(a.getValue());
    if (sc.gunboats != null && en.contains("gunboat")) for (Board.Hex h : b.allHexes()) if (h.c <= sc.gunboats.range) l.add(h);
    return l;
  }
  /** A rule about an objective that is not a hex held: Time Pressure (a Scout card's banner) or an exit for banners. */
  static boolean ownObjective(String rule) {
    String en = rule.toLowerCase(Locale.ROOT);
    if (!aboutBanners(rule)) return false;
    return en.matches("(?s).*\\b(time pressure|against time)\\b.*") || (en.matches("(?s).*\\bscout\\b.*") && en.matches("(?s).*\\b(banners?|victory points?)\\b.*")) || exitRule(en);
  }
  /** A rule about units leaving the battlefield for banners. Lower-case text. */
  static boolean exitRule(String en) {
    return en.matches("(?s).*\\b(exits?|exiting|exited)\\b.*(battlefield|baseline|board|map|edge|hex).*|.*\\b(leaves?|leaving) the (battlefield|board)\\b.*|.*\\bmoves? off\\b.*") && en.matches("(?s).*\\b(banners?|victory points?)\\b.*");
  }
  /** The hexes the scenario's units may leave the battlefield from, as "x,y" tokens: the named exit hexes, else the
   *  baseline row (or its section) they leave over. */
  static String exitSpec(Game g) {
    Scenario sc = g.scenario; Set<Board.Hex> l = new LinkedHashSet<>();
    for (Scenario.Exit e : sc.exits) {
      if (e.hex != null) l.add(e.hex);
      l.addAll(e.hexes);
      if (e.hex != null || !e.hexes.isEmpty() || e.group() || e.edge) continue;
      int row = (e.side == Side.TOP) != e.enemy ? 1 : g.board.rows;
      for (Board.Hex h : g.board.allHexes()) if (h.r == row && (e.flank == null || g.board.flanks(h, e.side).contains(e.flank))) l.add(h);
    }
    StringBuilder b = new StringBuilder(); for (Board.Hex h : l) b.append(b.length() == 0 ? "" : " ").append(h.c).append(',').append(h.r);
    return b.toString();
  }
  static boolean aside(String rule) {
    String en = rule.toLowerCase(Locale.ROOT);
    return en.matches("(?s).*\\b(exits?|exiting|scout|time pressure)\\b.*") || en.matches("(?s).*\\b(leaves?|leaving) the (battlefield|board)\\b.*") || (en.matches("(?s).*\\bstarts? (the battle )?with\\b.*") && !en.matches("(?s).*\\bhex(es)?\\b.*"));
  }
  /** The words of a text, lower case and without accents. */
  static List<String> words(String s) {
    String t = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    List<String> l = new ArrayList<>(); for (String w : t.split("[^a-z0-9]+")) if (!w.isEmpty()) l.add(w);
    return l;
  }
  /** A word of a place name matches a word of a rule: the same, a plural ("the fleche hexes", Fleches) or, in a long
   *  name, one letter out (Oberlaichling for Oberlaiching, Wiederitzsch for Wideritzsch). */
  static boolean sameWord(String name, String w) {
    if (name.equals(w) || (name + "s").equals(w) || name.equals(w + "s")) return true;
    return name.length() >= 7 && w.length() >= 7 && oneEdit(name, w);
  }
  static boolean oneEdit(String a, String b) {
    if (Math.abs(a.length() - b.length()) > 1) return false;
    int i = 0, j = 0, d = 0;
    while (i < a.length() && j < b.length()) {
      if (a.charAt(i) == b.charAt(j)) { i++; j++; continue; }
      if (++d > 1) return false;
      if (a.length() > b.length()) i++; else if (b.length() > a.length()) j++; else { i++; j++; }
    }
    return d + (a.length() - i) + (b.length() - j) <= 1;
  }
  /**
   * The objective groups a rule is about.
   * <ol>
   * <li>The places it names (longest names first, so "Wood of Sortlach" is not also Sortlach). A name on an objective's
   * own hex counts before the name of the feature it is part of (a hill hex named after the Great Redoubt is not the
   * Great Redoubt); with several names, each group a name is alone in and the groups most of them name. A name after
   * "near" or "behind" is not the place meant but a pointer to it.</li>
   * <li>Of those, the group with as many hexes as the rule says ("the five hexes of Maloyaroslavets"); or those on the
   * kind of terrain it names; or, if none is, the place with the groups on that terrain ("each marked town hex ..., and
   * 2 for Santon Hill"); or, by a pointer ("the redoubt hex on the hill near Semyanovskaya"), the groups on that
   * terrain nearest it. The side the rule gives the banners to then narrows them ({@link #rules}).</li>
   * <li>A rule that names no place: the groups wholly on a kind of terrain it names (the church, the hill hexes, the
   * redoubts), as many hexes as it says if it says, when that is not every group; or, for "each marked hex" or "each
   * objective hex", every group.</li>
   * </ol>
   */
  static Set<Integer> groupsNamed(Game g, List<List<Board.Hex>> ghex, List<Set<Integer>> sizes, String rule) {
    Set<Integer> out = new TreeSet<>();
    Map<String, Set<Integer>> strong = new HashMap<>(), weak = new HashMap<>();
    for (int gi = 0; gi < ghex.size(); gi++) for (Board.Hex h : ghex.get(gi)) {
      String[] nms = { g.board.label(h), g.board.feature(h) };
      for (int j = 0; j < 2; j++) {
        if (nms[j] == null) continue;
        String p = String.join(" ", words(nms[j]));
        if (p.length() < 3 || p.contains("objective")) continue;
        final int gg = gi; (j == 0 ? strong : weak).computeIfAbsent(p, x -> new HashSet<>()).add(gg);
        // "Kis-Megyer Farm" is also "the farm hexes of Kis-Megyer"
        String bare = p.replaceAll("^(the )?(.{3,}?) (farm|village|town|church|chateau|castle|wood|woods|forest|hill|hills|heights|bridge|mill|windmill)$", "$2");
        if (!bare.equals(p)) (j == 0 ? strong : weak).computeIfAbsent(bare, x -> new HashSet<>()).add(gg);
      }
    }
    Set<String> all = new HashSet<>(strong.keySet()); all.addAll(weak.keySet());
    List<String> text = words(rule);
    List<String> byLength = new ArrayList<>(all); byLength.sort((a, b) -> b.length() - a.length());
    Map<Integer, Integer> hits = new HashMap<>(); Set<Integer> nearBy = new TreeSet<>(); int names = 0;
    for (String nm : byLength) {
      String[] nw = nm.split(" "); boolean found = false, near = false;
      for (int at = 0; at + nw.length <= text.size(); at++) {
        boolean ok = true; for (int x = 0; x < nw.length && ok; x++) ok = sameWord(nw[x], text.get(at + x));
        if (!ok) continue;
        // "near Gruhna", "the ridge behind Mosin Heights": somewhere by the place, not the place
        boolean by = at > 0 && text.get(at - 1).matches("near|behind|beside");
        if (by) near = true; else found = true;
        for (int x = 0; x < nw.length; x++) text.set(at + x, "#");
      }
      Set<Integer> gs = strong.containsKey(nm) ? strong.get(nm) : weak.get(nm);
      if (found) { names++; for (int gi : gs) hits.merge(gi, 1, Integer::sum); if (gs.size() == 1) out.addAll(gs); }
      else if (near) nearBy.addAll(gs);
    }
    // several names: each group a name is alone in, and the groups most of them name ("the Hougoumont walled farm or
    // walled garden hexes": the group with both; "Holubitz, and 2 each for Krzenowitz and Pratze": both groups)
    int most = 0; for (int v : hits.values()) most = Math.max(most, v);
    for (Map.Entry<Integer, Integer> e : hits.entrySet()) if (e.getValue() == most) out.add(e.getKey());
    if (names > 1) return out;
    boolean onlyNear = out.isEmpty() && !nearBy.isEmpty();
    if (onlyNear) out.addAll(nearBy);
    String rest = " " + String.join(" ", text) + " ";
    Kinds kinds = new Kinds(rest);
    Set<Integer> counts = countsNamed(rest);
    if (!out.isEmpty()) {
      Set<Integer> sized = new TreeSet<>(); for (int gi : out) if (!Collections.disjoint(counts, sizes.get(gi))) sized.add(gi);
      if (!sized.isEmpty()) return sized;
      if (kinds.none()) return onlyNear ? new TreeSet<>() : out;
      Set<Integer> fit = new TreeSet<>(); if (!onlyNear) for (int gi : out) if (kinds.wholly(g, ghex.get(gi))) fit.add(gi);
      if (!fit.isEmpty()) return fit;
      if (!onlyNear) {   // "each marked town hex ..., and 2 for Santon Hill": the place, and the groups on that terrain
        for (int gi = 0; gi < ghex.size(); gi++) if (kinds.wholly(g, ghex.get(gi))) out.add(gi);
        return out;
      }
      // near the named place: the groups on that terrain closest to it
      int best = Integer.MAX_VALUE; Set<Integer> near = new TreeSet<>();
      for (int gi = 0; gi < ghex.size(); gi++) {
        if (out.contains(gi) || !kinds.wholly(g, ghex.get(gi))) continue;
        int d = Integer.MAX_VALUE; for (int o : out) for (Board.Hex a : ghex.get(o)) for (Board.Hex b : ghex.get(gi)) d = Math.min(d, Board.distance(a, b));
        if (d < best) { best = d; near.clear(); }
        if (d == best) near.add(gi);
      }
      Set<Integer> exact = new TreeSet<>(); for (int gi : near) if (kinds.both(g, ghex.get(gi))) exact.add(gi);
      if (!exact.isEmpty()) return exact;
      return near.isEmpty() ? (onlyNear ? new TreeSet<>() : out) : near;
    }
    if (kinds.none()) {
      if (rest.matches(".* (marked|objective) hex(es)? .*")) for (int gi = 0; gi < ghex.size(); gi++) out.add(gi);
      return out;
    }
    for (int gi = 0; gi < ghex.size(); gi++) if (kinds.wholly(g, ghex.get(gi))) out.add(gi);
    Set<Integer> sized = new TreeSet<>(); for (int gi : out) if (!Collections.disjoint(counts, sizes.get(gi))) sized.add(gi);
    if (!sized.isEmpty()) return sized;
    if (!counts.isEmpty())   // "the five hexes ..., including the church": the group of five with the church in it
      for (int gi = 0; gi < ghex.size(); gi++) {
        if (Collections.disjoint(counts, sizes.get(gi))) continue;
        for (Board.Hex h : ghex.get(gi)) if (kinds.has(g, h)) { sized.add(gi); break; }
      }
    if (!sized.isEmpty() || !counts.isEmpty()) return sized;   // "the three town hexes", and no group of three: not these
    return out.size() < ghex.size() || ghex.size() == 1 ? out : new TreeSet<>();
  }
  /** The kinds of terrain a rule's words name (its place names already taken out), and whether it names field works. */
  static final class Kinds {
    final Set<Terrain> tiles = EnumSet.noneOf(Terrain.class); final boolean works;
    Kinds(String text) {
      if (text.matches(".* (church|churches) .*")) tiles.add(Terrain.CHURCH);
      if (text.matches(".* (towns?|villages?|buildings?) .*")) tiles.addAll(EnumSet.of(Terrain.TOWN, Terrain.WINDMILL, Terrain.CHURCH, Terrain.WALLED_FARM, Terrain.WALLED_GARDEN, Terrain.CASTLE));
      if (text.matches(".* (hills?|ridges?|ridgelines?|heights) .*")) tiles.addAll(EnumSet.of(Terrain.HILL, Terrain.RUGGED_HILL));
      if (text.matches(".* (woods?|forests?) .*")) tiles.add(Terrain.FOREST);
      if (text.matches(".* (walled farms?|chateaux?|chateau|castles?) .*")) tiles.addAll(EnumSet.of(Terrain.WALLED_FARM, Terrain.TOWN, Terrain.CASTLE));
      if (text.matches(".* walled gardens? .*")) tiles.add(Terrain.WALLED_GARDEN);
      if (text.matches(".* orchards? .*")) tiles.add(Terrain.ORCHARD);
      if (text.matches(".* bridges? .*")) tiles.add(Terrain.BRIDGE);
      if (text.matches(".* fords? .*")) tiles.add(Terrain.FORD);
      works = text.matches(".* (redoubts?|field ?works|fleches?|entrenchments?) .*");
    }
    boolean none() { return tiles.isEmpty() && !works; }
    /** On terrain and field works both, when the rule names both ("the redoubt hex on the hill"). */
    boolean both(Game g, List<Board.Hex> hexes) {
      if (tiles.isEmpty() || !works) return false;
      for (Board.Hex h : hexes) if (!tiles.contains(g.board.tile(h)) || !g.board.hasFieldWorks(h)) return false;
      return !hexes.isEmpty();
    }
    boolean has(Game g, Board.Hex h) { return tiles.contains(g.board.tile(h)) || (works && g.board.hasFieldWorks(h)); }
    boolean wholly(Game g, List<Board.Hex> hexes) { for (Board.Hex h : hexes) if (!has(g, h)) return false; return !hexes.isEmpty(); }
  }
  static final List<String> NUMBERS = List.of("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve");
  /** The numbers of hexes a rule gives ("the two building hexes", "the 5 Wood of Sortlach hexes", "the four bridges";
   *  not the three of "three of the four bridge hexes"). */
  static Set<Integer> countsNamed(String text) {
    Set<Integer> out = new HashSet<>();
    java.util.regex.Matcher m = java.util.regex.Pattern.compile(" ([a-z]+|\\d+) ((?:(?!(?:of|or|and|more) )\\S+ ){0,3})(hexes|bridges|towns|villages|farms|buildings|hills) ").matcher(text);
    int from = 0;
    while (from < text.length() && m.find(from)) {
      String w = m.group(1); int n = w.matches("\\d+") ? Integer.parseInt(w) : NUMBERS.indexOf(w) + 1;
      if (n > 1) out.add(n);
      from = m.start() + 1;
    }
    return out;
  }
  static String allObjectives(Scenario sc) { StringBuilder sb = new StringBuilder(); for (int k = 0; k < sc.objectives.size(); k++) sb.append(k == 0 ? "" : " ").append("OBJ:").append(k); return sb.toString(); }
  /** An objective group described from its data (when the rules do not say which rule is which). */
  static String objectiveText(Game g, Scenario.Objective o) {
    String s = I18n.t("ui.aid.objective." + o.kind, o.side == null ? I18n.t("ui.aid.eitherSide") : I18n.side(g, o.side), I18n.worth(g, o), o.need, o.hexes.size());
    if (o.permanent) s += " " + I18n.t("ui.aid.permanent");
    if (o.retake > 0) s += " " + I18n.t("ui.aid.retake", o.retake);
    if (o.startHolder != null) s += " " + I18n.t("ui.aid.heldBy", I18n.side(g, o.startHolder));
    return s;
  }

  /** The terrain a rule is about (only kinds on this battlefield): watercourses by kind, then other terrain. */
  static String terrainSpec(Game g, String en) {
    Set<Terrain> have = EnumSet.noneOf(Terrain.class); for (Board.Hex h : g.board.allHexes()) have.add(g.board.tile(h));
    // frozen lakes: drawn as the standard lake tile, so the rule that freezes them lights them (Mark, 10 Nov 2026)
    if (have.contains(Terrain.FROZEN_LAKE) && en.matches("(?s).*\\b(frozen|ice)\\b.*") && en.matches("(?s).*\\b(lakes?|meres?|ponds?|ice)\\b.*")) return "TERRAIN:FROZEN_LAKE";
    List<Terrain> water = new ArrayList<>();
    if (en.matches("(?s).*\\b(fordable|streams?|brooks?|creeks?)\\b.*")) water.add(Terrain.FORDABLE_RIVER);
    if (en.matches("(?s).*\\bfords?\\b.*")) water.add(Terrain.FORD);
    // bridges are not lit (Mark, 4 Nov 2026); a rule that makes rivers fordable "with the exception of" one lights that one too
    if (en.matches("(?s).*\\b(lakes?|meres?|ponds?)\\b.*")) water.add(Terrain.LAKE);
    if (en.matches("(?s).*\\brivers?\\b.*") && water.contains(Terrain.FORDABLE_RIVER) && en.matches("(?s).*\\b(except(ion)?|not fordable|impassable)\\b.*")) water.add(Terrain.RIVER);
    // a river, canal or channel (EA02: "the channel (Zee Kanaal)")
    if (en.matches("(?s).*\\b(rivers?|canals?|channels?)\\b.*") && !water.contains(Terrain.FORDABLE_RIVER)) { water.add(Terrain.RIVER); if (!have.contains(Terrain.RIVER)) water.add(Terrain.FORDABLE_RIVER); }
    // a watercourse called by its name only, impassable but for its crossings (GB09 Orthez: "The Gave de Pau is
    // impassable except at the fords and bridge"): the rule is about the river too, so the river is lit and then its
    // fords and its bridge, not the fords alone
    if (!water.contains(Terrain.RIVER) && !water.contains(Terrain.FORDABLE_RIVER) && have.contains(Terrain.RIVER)
        && en.matches("(?s).*\\b(fords?|bridges?)\\b.*") && en.matches("(?s).*\\b(impassable|unfordable|not fordable)\\b.*")) water.add(Terrain.RIVER);
    water.retainAll(have);
    if (!water.isEmpty()) return "WATER:" + join(water);
    List<Terrain> land = new ArrayList<>();
    if (en.matches("(?s).*\\b(towns?|villages?)\\b.*")) { land.add(Terrain.TOWN); land.add(Terrain.WINDMILL); }
    if (en.matches("(?s).*\\brugged\\b.*")) land.add(Terrain.RUGGED_HILL);
    else if (en.matches("(?s).*\\bhills?\\b.*")) { land.add(Terrain.HILL); land.add(Terrain.RUGGED_HILL); }
    if (en.matches("(?s).*\\b(forests?|woods?)\\b.*")) land.add(Terrain.FOREST);
    if (en.matches("(?s).*\\bmarsh(es)?\\b.*")) land.add(Terrain.MARSH);
    if (en.matches("(?s).*\\bchurch(es)?\\b.*")) land.add(Terrain.CHURCH);
    if (en.matches("(?s).*\\b(walled farms?|castles?|chateaux?|ch[aâ]teau)\\b.*")) { land.add(Terrain.WALLED_FARM); land.add(Terrain.CASTLE); }
    if (en.matches("(?s).*\\bwalled gardens?\\b.*")) land.add(Terrain.WALLED_GARDEN);
    if (en.matches("(?s).*\\borchards?\\b.*")) land.add(Terrain.ORCHARD);
    if (en.matches("(?s).*\\b(sand )?quarr(y|ies)\\b.*")) land.add(Terrain.SAND_QUARRY);
    land.retainAll(have);
    return land.isEmpty() ? "" : "TERRAIN:" + join(land);
  }
  static String join(List<Terrain> l) { StringBuilder sb = new StringBuilder(); for (Terrain t : l) sb.append(sb.length() == 0 ? "" : ",").append(t.name()); return sb.toString(); }

  // ------------------------------------------------------------------ tutorial

  static List<String[]> tutorial(Game g) {
    Scenario sc = g.scenario; List<String[]> l = new ArrayList<>();
    String date = I18n.text().scenarioPart(sc, "date");
    String name = I18n.text().scenarioPart(sc, "name") + (date == null || date.isEmpty() ? "" : " — " + date);
    l.add(new String[] { "", I18n.t("ui.tour.overview", name, I18n.side(g, sc.first), sc.banners) });
    l.add(new String[] { "SECTIONS", I18n.t(g.board.isGrand() ? "ui.tour.t.sectionsGrand" : "ui.tour.t.sections") + "<br>" + sectionLegend() });
    for (Side s : new Side[] { sc.first, sc.first.other() }) {
      int units = 0, leaders = 0; for (Piece p : g.pieces()) if (p.side == s && !p.gone) { if (p.isLeader()) leaders++; else units++; }
      String t = I18n.t("ui.tour.side", I18n.side(g, s), units, leaders, sc.cards.getOrDefault(s, 0));
      if (sc.commander.containsKey(s) && !sc.commander.get(s).isEmpty()) t += " " + I18n.t("ui.tour.commander", sc.commander.get(s));
      if (g.gmtDeck() && sc.tactician.getOrDefault(s, 0) > 0) t += " " + I18n.t("ui.tour.tactician", sc.tactician.get(s));
      if (s == sc.first) t += "<br>" + I18n.t("ui.tour.t.units");
      l.add(new String[] { "UNITS:" + s.name(), t });
    }
    boolean anyLeader = false; for (Piece p : g.pieces()) if (p.isLeader() && !p.gone) anyLeader = true;
    if (anyLeader) l.add(new String[] { "LEADERS", I18n.t("ui.tour.t.leaders") });
    if (!sc.objectives.isEmpty()) l.add(new String[] { allObjectives(sc), I18n.t("ui.tour.t.objectives") });
    l.addAll(rules(g, true));
    l.add(new String[] { "OFFER", I18n.t("ui.tour.t.end", unitTypes(g).size(), terrainKinds(g).size()) });
    return l;
  }
  static String sectionLegend() {
    StringBuilder sb = new StringBuilder();
    for (Flank f : Flank.values()) { Color c = sectionColour(f); sb.append(String.format("<span style='color:#%06x'>&#9632;</span>&nbsp;%s &nbsp; ", c.getRGB() & 0xffffff, I18n.t("ui.panel.section." + f.name()))); }
    return sb.toString();
  }
  static Color sectionColour(Flank f) { return f == Flank.LEFT ? new Color(60, 130, 230) : f == Flank.CENTER ? new Color(240, 190, 40) : new Color(220, 80, 70); }

  // ------------------------------------------------------------------ unit types and terrain

  /** The unit types on the battlefield, in order of first appearance: "NATION:CODE". */
  static List<String> unitTypes(Game g) {
    List<String> l = new ArrayList<>();
    for (Side s : new Side[] { g.scenario.first, g.scenario.first.other() }) for (Piece p : g.pieces()) if (p.side == s && !p.gone && !p.isLeader() && p.type != null) { String k = p.nation.name() + ":" + p.type.code; if (!l.contains(k)) l.add(k); }
    return l;
  }
  static List<String[]> units(Game g) {
    List<String[]> l = new ArrayList<>(); Map<Integer, Set<String>> own = owned(g);
    for (String k : unitKeys(g)) {
      Piece any = null, open = null; int n = 0;   // the card shows one on open ground if there is one: the unit alone, no terrain rules
      for (Piece p : g.pieces()) if (!p.gone && !p.isLeader() && p.type != null && key(p).equals(k)) {
        n++; if (any == null) any = p;
        if (open == null && p.hex != null && g.board.tile(p.hex) == Terrain.CLEAR && !g.board.hasFieldWorks(p.hex) && g.leaderAt(p.hex) == null) open = p;
      }
      Piece shown = open != null ? open : any;
      UnitType t = any.type; String[] c = ReferencePages.cells(t, t.blocks);
      String data = I18n.t("ui.board.aid.colMove") + ": " + c[0] + " · " + I18n.t("ui.board.aid.colIgnore") + ": " + c[1] + " · " + I18n.t("ui.board.aid.colRange") + ": " + c[2]
          + " · " + I18n.t("ui.board.aid.colFireStanding") + ": " + c[3] + " · " + I18n.t("ui.board.aid.colFireMoving") + ": " + c[4] + " · " + I18n.t("ui.board.aid.colMelee") + ": " + c[5];
      String head = I18n.t("ui.tour.unitStep", "<b>" + I18n.text().unitType(t) + (k.endsWith(":C") ? " " + I18n.t("ui.tour.conscripts") : "") + (k.endsWith(":T") ? " " + I18n.t("ui.tour.trained") : "") + "</b>", I18n.side(g, any.side), n, t.blocks);
      String rules = ownRules(g, own, "U:" + k);
      String txt = head + " " + Blocks.html(t.nation, t.blocks, t.blocks)
          + "<br>" + data.replace("<br>", " ") + "<br><i>" + c[6].replace("<br>", "; ") + "</i>" + rules;
      // {spec, text, hex whose card shows the details, the short text beside that card, -, card: the unit alone} (the
      // chooser: Mark, 5 Nov 2026; the unit's own card only, 12 Nov 2026); a Conscripts step lights only the Conscripts
      String spec = "TYPE:" + k.replace(":C", ""); if (k.endsWith(":C") || unitKeys(g).contains(k + ":C")) { StringBuilder hs = new StringBuilder(); for (Piece p : g.pieces()) if (!p.gone && !p.isLeader() && p.type != null && key(p).equals(k) && p.hex != null) hs.append(hs.length() == 0 ? "" : " ").append(p.hex); spec = hs.toString(); }
      l.add(new String[] { spec, txt, shown.hex == null ? "" : shown.hex.toString(), head + rules, null, "U" });
    }
    if (l.isEmpty()) l.add(new String[] { "", I18n.t("ui.tour.noRules") });
    return l;
  }
  /** The kinds of terrain on the battlefield (open ground left out). */
  static List<Terrain> terrainKinds(Game g) {
    List<Terrain> l = new ArrayList<>();
    for (Board.Hex h : g.board.allHexes()) { Terrain t = g.board.tile(h); if (t != Terrain.CLEAR && !l.contains(t)) l.add(t); }
    l.sort(Comparator.comparingInt(Enum::ordinal));
    return l;
  }
  static List<String[]> terrain(Game g) {
    List<String[]> l = new ArrayList<>(); Map<Integer, Set<String>> own = owned(g);
    for (Terrain t : terrainKinds(g)) {
      Board.Hex first = null, empty = null; int n = 0;
      for (Board.Hex h : g.board.allHexes()) if (g.board.tile(h) == t) { n++; if (first == null) first = h; if (empty == null && g.unitAt(h) == null && g.leaderAt(h) == null) empty = h; }
      Board.Hex show = empty != null ? empty : first;   // the card of a hex with nothing on it: the terrain alone
      String kind = t == Terrain.RIVER || t == Terrain.FORDABLE_RIVER || t == Terrain.BRIDGE || t == Terrain.FORD || t == Terrain.LAKE ? "WATER:" : "TERRAIN:";
      String rules = ownRules(g, own, "T:" + t.name());
      String head = "<b>" + I18n.text().raw("terrain." + Text.tileKey(g, show, t)) + "</b>: " + I18n.t("ui.tour.terrainStep", n) + rules;
      l.add(new String[] { t == Terrain.BRIDGE ? "" : kind + t.name(), I18n.t("ui.tour.terrainStep", n) + "<br>" + MiniAid.terrain(g, first) + rules, show.toString(), head, null, "T" });   // bridges: described, not lit
    }
    if (l.isEmpty()) l.add(new String[] { "", I18n.t("ui.tour.noRules") });
    return l;
  }

  // ------------------------------------------------------------------ highlights

  /** The hexes a step lights. */
  /** A step about objectives (OBJ:, OBJECTIVES): its hexes lit, every other step outlined; both in medium blue (core TourHighlight). */
  public static boolean objectiveStep(String spec) {
    if (spec == null) return false;
    for (String tok : spec.split("\\s+")) if (tok.startsWith("OBJ:") || tok.equals("OBJECTIVES")) return true;
    return false;
  }
  /** What a step's lit hexes are about: 1 its units (UNITS:, TYPE:), 2 its Leaders (LEADERS), 3 both, 0 the hexes (terrain). */
  public static int pieceStep(String spec) {
    int k = 0;
    if (spec != null) for (String tok : spec.split("\\s+")) { if (tok.startsWith("UNITS:") || tok.startsWith("TYPE:")) k |= 1; else if (tok.equals("LEADERS")) k |= 2; }
    return k;
  }
  public static List<Board.Hex> hexes(Game g, String spec) {
    List<Board.Hex> l = new ArrayList<>();
    if (spec == null) return l;
    if (named(spec)) { for (String x : spec.substring(spec.indexOf(" ONLY:") + 6).split(";")) l.add(Board.parse(x.trim())); return l; }
    for (String tok : spec.split("\\s+")) {
      if (tok.equals("RIVER")) tok = "WATER:RIVER,FORDABLE_RIVER,FORD,LAKE";
      if (tok.startsWith("WATER:") || tok.startsWith("TERRAIN:")) {
        Set<Terrain> k = EnumSet.noneOf(Terrain.class); for (String x : tok.substring(tok.indexOf(':') + 1).split("[,>]")) k.add(Terrain.valueOf(x));
        for (Board.Hex h : g.board.allHexes()) if (k.contains(g.board.tile(h)) && !l.contains(h)) l.add(h);
      } else if (tok.startsWith("UNITS:")) { Side sd = Side.valueOf(tok.substring(6)); for (Piece p : g.pieces()) if (p.side == sd && !p.gone && p.hex != null && !l.contains(p.hex)) l.add(p.hex); }
      else if (tok.startsWith("TYPE:")) { String k = tok.substring(5); for (Piece p : g.pieces()) if (!p.gone && !p.isLeader() && p.type != null && p.hex != null && (p.nation.name() + ":" + p.type.code).equals(k) && !l.contains(p.hex)) l.add(p.hex); }
      else if (tok.equals("LEADERS")) { for (Piece p : g.pieces()) if (!p.gone && p.isLeader() && p.hex != null && !l.contains(p.hex)) l.add(p.hex); }
      else if (tok.startsWith("OBJ:")) { int k = Integer.parseInt(tok.substring(4)); if (k < g.scenario.objectives.size()) for (Board.Hex h : g.scenario.objectives.get(k).hexes) if (!l.contains(h)) l.add(h); }
      else if (tok.equals("OBJECTIVES")) { for (Scenario.Objective o : g.scenario.objectives) for (Board.Hex h : o.hexes) if (!l.contains(h)) l.add(h); }
      else if (tok.equals("SECTIONS")) l.addAll(g.board.allHexes());
      else if (tok.matches("\\d+,\\d+")) l.add(Board.parse(tok));
    }
    return l;
  }
  /** A step's colour for a hex, or null for gold: watercourses by what they do, sections by section. */
  public static Color colour(Game g, String spec, Board.Hex h) {
    if (spec == null) return null;
    if (spec.equals("SECTIONS")) { EnumSet<Flank> f = g.board.flanks(h, Side.BOTTOM); return f.isEmpty() ? null : f.size() > 1 ? new Color(150, 150, 150) : sectionColour(f.iterator().next()); }
    if (spec.contains("RIVER") || spec.contains("WATER:")) {
      switch (g.board.tile(h)) {
        case RIVER: return new Color(215, 35, 30);   // impassable: red (Mark, 4 Nov 2026)
        case FORDABLE_RIVER: return new Color(70, 205, 235);
        case BRIDGE: return new Color(165, 105, 45);
        case FORD: return new Color(60, 175, 80);
        case LAKE: return new Color(25, 40, 120);
        default: return null;
      }
    }
    return null;
  }
  /** The legend for the watercourses a step lights. */
  static String waterLegend(Game g, String spec) {
    Scenario sc = g.scenario;
    Set<Terrain> lit = EnumSet.noneOf(Terrain.class); for (String x : spec.substring(6).split(",")) lit.add(Terrain.valueOf(x));
    Object[][] kinds = {
      { Terrain.RIVER, "ui.tour.water.river" },
      { Terrain.FORDABLE_RIVER, sc.streamsFree || sc.streamsNoStop ? "ui.tour.water.fordableFree" : sc.streamsNoReduction ? "ui.tour.water.fordableNoRed" : "ui.tour.water.fordable" },
      { Terrain.BRIDGE, "ui.tour.water.bridge" },
      { Terrain.FORD, sc.fords.equals("free") ? "ui.tour.water.fordFree" : "ui.tour.water.ford" },
      { Terrain.LAKE, "ui.tour.water.lake" } };
    List<String> parts = new ArrayList<>();
    for (Object[] k : kinds) {
      Terrain t = (Terrain) k[0]; if (!lit.contains(t)) continue;
      Board.Hex any = null; for (Board.Hex h : g.board.allHexes()) if (g.board.tile(h) == t) { any = h; break; }
      Color c = colour(g, spec, any);
      parts.add(String.format("<span style='color:#%06x'>&#9632;</span>&nbsp;%s", c.getRGB() & 0xffffff, I18n.t((String) k[1])));
    }
    return String.join(" &nbsp; ", parts);
  }
}

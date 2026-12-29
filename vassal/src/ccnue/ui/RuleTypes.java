// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.Scenario;
import java.util.*;

/**
 * The scenario browser's filter by special rule type (Mark, 23 Nov 2026: "a filter for scenarios by special rule type
 * (might be a long list, so nested menu may be needed)"; cc-ue-core docs/standards.md "The scenario browser"). A
 * scenario's types are the rules the engine plays from its text: the kinds of its objectives (temporary, permanent,
 * majority, group, turn start, clear of the enemy), exits, and each special-rule line (Mother Russia, field works,
 * watercourse rules, timelines, reinforcements...), and each scenario option. Each type is in one category (Victory,
 * Command and cards, Leaders, National rules, Combat, Movement and retreat, Terrain and works, Set-up and arrivals,
 * Scenario options); its name is ruletype.KEY (a scenario option's is its opt.KEY).
 *
 * Game-specific (the keys are this game's); the nested menu it fills ({@link NestedFilterMenu}) is the possibly-core part.
 */
final class RuleTypes {
  private RuleTypes() { }
  static final String[] CATS = { "victory", "command", "leaders", "national", "combat", "movement", "terrain", "setup", "options", "other" };
  /** Each scenario line keyword that makes a special rule, and its category; the other keywords are the set-up itself. */
  static final Map<String, String> CAT = new HashMap<>();
  static void cat(String c, String... keys) { for (String k : keys) CAT.put(k, c); }
  static {
    cat("victory", "exit", "objectivesatstart", "elimwin", "elimbanners", "blockbanners", "leaderbanners", "sidebanners", "tagbanners", "firstblock",
        "scoutbanner", "scoutsection", "timeline", "nightwithdrawal", "elimworth", "escape", "evacuate", "leaderwin", "nobanners", "citywin", "palaceguard");
    cat("command", "deck", "firstcard", "openingcard", "openingcards", "redraw", "handloss", "handgrow", "nodraw", "exitcard", "scoutkeep",
        "scoutsupply", "tacexchange", "tacmove", "slowstart", "firstroll", "corps", "movecap", "noshortsupply", "turndraw", "commandby", "balloon", "fog", "handcap", "onthemove", "reserveorder");
    cat("leaders", "iconic", "redeploy", "honor", "itrule", "formation", "meleebonusnear", "meleebonusleader", "leaderoff", "noleaderoff");
    cat("national", "motherrussia", "motherrussiabonus", "motherrussiacic", "motherrussiareroll", "guerrilla", "ironwill", "battalionmass", "afraid", "paperchoice", "conscriptchoice",
        "hungarianunits", "unitrule", "impetuous", "desert", "mrtwice", "dismounted", "latewar");
    cat("combat", "ignoreflag", "noretreat", "nosquare", "squaremax", "squaremove", "infnofire", "artrange", "artminus", "firereduce",
        "nochargethree", "fieldworksnoflag", "apammo", "sappers", "coordinated", "linecounter", "shorefire", "takelances", "offbattery", "militiasabre", "stand",
        "londondef", "explosive", "elite", "breakline");
    cat("movement", "retreatnearest", "nostop", "flankmarch", "flankforce", "flanking", "raft", "withdraw", "barricade", "anyretreat", "passfriendly", "noclimb", "sideways");
    cat("terrain", "fieldworks", "waterrule", "streams", "fords", "steephill", "thinice", "closed", "gunboats", "fwwall", "breach", "loophole");
    cat("setup", "arrival", "reinforce", "entry", "counterdeploy", "reachtrigger", "tag", "merge");
  }
  /** Unit-line flags that make a special rule of their own (in CAT): the Spanish trained troops, the guns that stand. */
  static final String[] UNIT_FLAGS = { "latewar", "stand" };
  /** The objective kinds, by the word on an objective: line. */
  static final String[][] OBJ = { { "temporary", "OBJ_TEMPORARY" }, { "permanent", "OBJ_PERMANENT" }, { "majority", "OBJ_MAJORITY" },
      { "group", "OBJ_GROUP" }, { "turnstart", "OBJ_TURN_START" }, { "clear", "OBJ_CLEAR" }, { "eachclear", "OBJ_CLEAR" } };

  static final Map<Scenario, Set<String>> CACHE = Collections.synchronizedMap(new WeakHashMap<>());
  /** The rule types of a scenario (its keys), in the order of its text. */
  static Set<String> of(Scenario s) {
    Set<String> c = CACHE.get(s); if (c != null) return c;
    Set<String> t = new LinkedHashSet<>();
    if (s.source != null) for (String line : s.source.split("\n")) {
      line = line.trim();
      if (line.startsWith("since ")) { int c0 = line.indexOf(':'); if (c0 < 0) continue; line = line.substring(c0 + 1).trim(); }   // a rule from a rule update on: "since OPTION: key: ..."
      int i = line.indexOf(':'); if (i <= 0) continue;
      String k = line.substring(0, i).trim(); if (!k.matches("[a-z]+")) continue;
      String v = line.substring(i + 1).trim();
      if (k.equals("objective")) { Set<String> w = new HashSet<>(Arrays.asList(v.split("\\s+"))); for (String[] o : OBJ) if (w.contains(o[0])) t.add(o[1]); for (String x : w) if (x.startsWith("start=")) t.add("OBJ_START_HELD"); }
      else if (k.equals("unit")) { for (String f : UNIT_FLAGS) if ((" " + v + " ").contains(" " + f + " ")) t.add(f.toUpperCase(Locale.ROOT)); }   // NC01-NC03: rules a unit line carries
      else if (k.equals("scenoption")) { String[] w = v.split("\\s+"); if (w.length > 0 && !w[0].isEmpty()) t.add("OPT:" + w[0]); }
      else if (CAT.containsKey(k)) t.add(k.toUpperCase(Locale.ROOT));
    }
    t = Collections.unmodifiableSet(t); CACHE.put(s, t); return t;
  }
  /** A type's category ({@link #CATS}). */
  static String category(String key) {
    if (key.startsWith("OBJ_")) return "victory";
    if (key.startsWith("OPT:")) return "options";
    String c = CAT.get(key.toLowerCase(Locale.ROOT));
    return c == null ? "other" : c;
  }
  /** A type's name: ruletype.KEY (a scenario option: opt.KEY), or the key in words. */
  static String label(String key) {
    if (key.startsWith("OPT:")) { String o = ccnue.engine.Overrides.optKey(key.substring(4)); if (I18n.has(o)) return I18n.t(o); key = key.substring(4); }
    else if (I18n.has("ruletype." + key)) return I18n.t("ruletype." + key);
    String w = key.toLowerCase(Locale.ROOT).replace('_', ' ').trim();
    return w.isEmpty() ? key : Character.toUpperCase(w.charAt(0)) + w.substring(1);
  }
  static String categoryLabel(String cat) { return I18n.t("ui.browser.rules.cat." + cat); }

  /** Every type the scenarios play under, by category (in {@link #CATS} order), each with how many scenarios have it. */
  static Map<String, SortedMap<String, Integer>> index(Collection<Scenario> all) {
    Map<String, SortedMap<String, Integer>> m = new LinkedHashMap<>();
    for (String c : CATS) m.put(c, new TreeMap<>());
    for (Scenario s : all) for (String k : of(s)) m.computeIfAbsent(category(k), x -> new TreeMap<>()).merge(k, 1, Integer::sum);
    m.values().removeIf(Map::isEmpty);
    return m;
  }
  /** Does a scenario match the filter: "" any; "cat:victory" any rule of that category; else the type key itself. */
  static boolean matches(Scenario s, String filter) {
    if (filter == null || filter.isEmpty()) return true;
    if (filter.startsWith("cat:")) { String c = filter.substring(4); for (String k : of(s)) if (category(k).equals(c)) return true; return false; }
    return of(s).contains(filter);
  }
  /** What the filter's button says. */
  static String filterText(String filter) {
    if (filter == null || filter.isEmpty()) return I18n.t("ui.browser.rules.any");
    if (filter.startsWith("cat:")) return I18n.t("ui.browser.rules.anyOf", categoryLabel(filter.substring(4)));
    return label(filter);
  }
}

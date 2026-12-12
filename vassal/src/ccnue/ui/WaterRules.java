// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.Scenario;
import java.util.*;

/**
 * The catalogue of watercourse rules the scenario editor offers (Mark, 22 Nov 2026: "each watercourse may have specific
 * rules - you'll need to build a catalogue of these from the scenario special rules"): every distinct "waterrule:" of the
 * built-in scenarios, with the watercourses and scenarios that use it and the special rule that says it, plus "as the
 * terrain chart" (no rule of its own). A rule is its words without the name and the hexes ("stop=CAVALRY,ARTILLERY
 * battle=CAVALRY,ARTILLERY").
 */
final class WaterRules {
  private WaterRules() { }

  static final class Entry {
    final String params;                       // null: as the terrain chart
    final List<String> uses = new ArrayList<>();   // "Semenovka (GX01)"
    String rule;                               // the special rule's sentence, from the first scenario that uses it
    Entry(String params) { this.params = params; }
    /** The plain-words summary, then where it is used. */
    String label() {
      if (params == null) return I18n.t("ui.editor.rule.chart");
      return describe(params) + (uses.isEmpty() ? "" : " " + I18n.t("ui.editor.rule.from", uses.get(0)));
    }
    @Override public String toString() { return label(); }
  }

  private static List<Entry> all;

  /** The catalogue: the terrain chart first, then the rules by how many watercourses use them. */
  static synchronized List<Entry> all() {
    if (all != null) return all;
    Map<String, Entry> by = new LinkedHashMap<>();
    for (String text : Scenario.builtIn()) {
      String code = "";
      List<String> rules = new ArrayList<>();
      for (String l : text.split("\n")) {
        if (l.startsWith("code:")) code = l.substring(5).trim();
        if (l.startsWith("rule:")) rules.add(l.substring(5).trim());
      }
      for (String l : text.split("\n")) {
        if (!l.startsWith("waterrule:")) continue;
        String[] w = l.substring(10).trim().split("\\s+");
        String name = ""; List<String> p = new ArrayList<>();
        for (String x : w) { if (x.startsWith("name=")) name = x.substring(5); else if (!x.matches("\\d+,\\d+")) p.add(x); }
        String key = norm(String.join(" ", p));
        Entry e = by.computeIfAbsent(key, Entry::new);
        String shown = name.isEmpty() ? code : name.replace('_', ' ') + " (" + code + ")";
        if (!e.uses.contains(shown)) e.uses.add(shown);
        if (e.rule == null) e.rule = ruleFor(name, rules);
      }
    }
    List<Entry> l = new ArrayList<>(by.values());
    l.sort((a, b) -> b.uses.size() - a.uses.size());
    l.add(0, new Entry(null));
    return all = l;
  }

  /** The words of a rule in a fixed order, so the same rule written two ways is one entry. */
  static String norm(String params) {
    List<String> p = new ArrayList<>(Arrays.asList(params.trim().split("\\s+"))); p.removeIf(String::isEmpty);
    // the reader's defaults written out (no stop= stops all; no battle= restricts all), so "stop=none" and "stop=none battle=all" are one
    if (p.stream().noneMatch(x -> x.startsWith("stop="))) p.add("stop=all");
    if (p.stream().noneMatch(x -> x.startsWith("battle="))) p.add("battle=all");
    Collections.sort(p);
    return String.join(" ", p);
  }

  /** The special rule that speaks of this watercourse: the first naming its first word ("Semenovka" for Semenovka_ford). */
  static String ruleFor(String name, List<String> rules) {
    String first = name.split("_")[0].toLowerCase(Locale.ROOT);
    if (first.length() < 3) return null;
    String any = null;
    for (String r : rules) {
      String lr = r.toLowerCase(Locale.ROOT); if (!lr.contains(first)) continue;
      if (lr.matches(".*\\b(river|stream|brook|creek|ford|fords|fordable|water)\\b.*")) return r;   // the rule about the water, not a town of the same name
      if (any == null) any = r;
    }
    return any;
  }

  /** A rule in plain words: "stops Cavalry, Artillery; battle restrictions for Cavalry, Artillery". */
  static String describe(String params) {
    if (params == null) return I18n.t("ui.editor.rule.chart");
    String stop = "all", battle = "all"; List<String> more = new ArrayList<>();
    for (String x : params.trim().split("\\s+")) {
      if (x.startsWith("stop=")) stop = x.substring(5);
      else if (x.startsWith("battle=")) battle = x.substring(7);
      else if (x.startsWith("impassable=")) more.add(I18n.t("ui.editor.rule.impassable", arms(x.substring(11))));
      else if (x.equals("breakcharge")) more.add(I18n.t("ui.editor.rule.breakcharge"));
      else if (x.equals("meleeonly")) more.add(I18n.t("ui.editor.rule.meleeonly"));
      else if (x.startsWith("out=") || x.equals("into=all") || x.equals("chargeout")) more.add(x);
    }
    List<String> parts = new ArrayList<>();
    parts.add(I18n.t("ui.editor.rule.stop", arms(stop)));
    parts.add(I18n.t("ui.editor.rule.battle", arms(battle)));
    parts.addAll(more);
    return String.join("; ", parts);
  }
  static String arms(String list) {
    if (list.equalsIgnoreCase("all")) return I18n.t("ui.editor.rule.allArms");
    if (list.equalsIgnoreCase("none")) return I18n.t("ui.editor.rule.noArms");
    List<String> out = new ArrayList<>();
    for (String a : list.split(",")) out.add(I18n.t(a.equals("INFANTRY") ? "ui.aids.stats.arm.inf" : a.equals("CAVALRY") ? "ui.aids.stats.arm.cav" : "ui.aids.stats.arm.art"));
    return String.join(", ", out);
  }

  /** The catalogue entry for a rule's words (an entry of its own when the catalogue has none). */
  static Entry find(String params) {
    if (params == null) return all().get(0);
    String k = norm(params);
    for (Entry e : all()) if (k.equals(e.params)) return e;
    Entry e = new Entry(k); all().add(e); return e;
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.ui.Tip;

import ccnue.engine.Scenario;
import java.util.*;
import java.util.function.Supplier;
import javax.swing.JEditorPane;

/**
 * commandsandcolors.net's special-rule tags on a scenario ("Temporary VB (Turn Start)", "Mother Russia", "Exit VB" ...),
 * shown at the end of the special rule each one covers, or in the lead-in line ("Special rules") when it covers the
 * battle as a whole or no one rule (Mark, 10 Nov 2026, Q27: "better at the end of the specific rule it covers (or in
 * the lead in)? mouse display the full rule?" and "be consistent and do it for all"). Hovering a tag shows the rule it
 * names; a tag that names only this battle's own rule (Granary, Stewart's Folly ...) shows that rule in full.
 * Used by the scenario chooser's details and the Battle notes, the two places that list a scenario's special rules.
 */
public final class RuleTags {
  private RuleTags() {}

  /** A tag kind (core RuleTags.Kind, v0.144.0): what it is called on commandsandcolors.net, the rules it covers (null:
   *  the lead-in) and the key of its hover text (null: the covered rule itself). */
  static final class Kind { private Kind() {} }
  static ccue.ui.RuleTags.Kind k(String tag, String rule, String key) { return new ccue.ui.RuleTags.Kind(tag, rule, key); }
  static final List<ccue.ui.RuleTags.Kind> KINDS = Arrays.asList(
      ccue.ui.RuleTags.EXIT, ccue.ui.RuleTags.SUDDEN_DEATH,
      k("time pressure.*", ".*\\b(time pressure|scout (command )?cards?)\\b.*", "ui.ruleTag.timePressure"),
      k("scouting victory", ".*\\bscout\\b.*", "ui.ruleTag.scouting"),
      k("breakthrough.*", ".*\\bbreakthrough\\b.*", "ui.ruleTag.breakthrough"),
      k("mother russia", ".*\\bmother russia\\b.*", "ui.ruleTag.motherRussia"),
      k("guerrilla", ".*\\bguerr?illa\\b.*", "ui.ruleTag.guerrilla"),
      k("iron will", ".*\\biron will\\b.*", "ui.ruleTag.ironWill"),
      k("iconic commander", ".*\\biconic\\b.*", "ui.ruleTag.iconic"),
      ccue.ui.RuleTags.REINFORCEMENTS,
      k("conscript infantry", ".*\\bconscripts?\\b.*", "ui.aid.conscripts"),
      ccue.ui.RuleTags.RANDOM_START, ccue.ui.RuleTags.LOST_CARDS,
      k("cavalry battles", null, "ui.ruleTag.cavalryBattles"),
      ccue.ui.RuleTags.EPIC,
      k("grand battle", null, "ui.ruleTag.grandBattle"),
      ccue.ui.RuleTags.DESIGNER,
      k("swiss infantry", ".*\\bswiss\\b.*", "ui.ruleTag.minor"),
      ccue.ui.RuleTags.UNITS,   // Bavarian, Saxon, Polish ...: the rule naming them
      k("impetuous cavalry", ".*\\bimpetuous\\b.*", null),
      k("granary", ".*\\bgranary\\b.*", null),
      k("stewarts? folly", ".*\\bstewart.s folly\\b.*", null),
      k("flanking force", ".*\\bflanking force\\b.*", null));

  /** The scenario's tags as commandsandcolors.net lists them, without the "Special Rule:" prefix. */
  public static List<String> tags(Scenario s) {
    String[] c = s.catalogue(); return c == null ? new ArrayList<>() : ccue.ui.RuleTags.tags(c[12]);
  }

  /** Where each tag goes: index 0 the lead-in, index i (1-based) the end of special rule i (core RuleTags.place). */
  public static List<List<String>> place(Scenario s) { return ccue.ui.RuleTags.place(tags(s), s.specialRules, KINDS); }

  /** The special rules (1-based) a tag covers; empty when it covers none (the lead-in). */
  public static List<Integer> covers(Scenario s, String tag) { return ccue.ui.RuleTags.covers(s.specialRules, tag, KINDS); }

  /** The hover text: the rule the tag names, or (a rule only this battle has) the rule it covers, in full. */
  public static String tip(Scenario s, String tag, int rule) {
    String key = ccue.ui.RuleTags.tipKey(KINDS, tag);
    if (key != null && I18n.has(key)) return key.equals("ui.ruleTag.designer") ? I18n.t(key, tag.replaceFirst("(?i)^designer:\\s*", "")) : I18n.t(key);
    if (rule > 0 && rule <= s.specialRules.size()) return I18n.text().scenarioPart(s, "rule." + rule);
    return tag;
  }

  /**
   * A tag's name in the language in use (Mark, 11 Nov 2026: translated, in the game's own terms). English keeps
   * commandsandcolors.net's name as it is, and a tag the strings do not know shows as the site lists it.
   */
  public static String name(String tag) {
    if (I18n.english()) return tag;
    if (tag.matches("(?i)designer:.*")) return I18n.has("ui.ruleTag.name.designer") ? I18n.t("ui.ruleTag.name.designer", tag.replaceFirst("(?i)^designer:\\s*", "")) : tag;
    String key = ccue.ui.RuleTags.nameKey(tag);
    return I18n.has(key) ? I18n.t(key) : tag;
  }
  /** The hover: the rule (above), then, in any language but English, the tag's name on commandsandcolors.net in
   *  brackets, so a player can find it on the site: "... (commandsandcolors.net: Temporary VB (Turn Start))". */
  public static String hoverText(Scenario s, String tag, int rule) {
    String t = tip(s, tag, rule);
    if (I18n.english()) return t;
    String body;
    if (t.length() > 40 && t.chars().filter(c -> c == ' ').count() < t.length() / 15) {   // Chinese, Japanese: no spaces to wrap at
      StringBuilder b = new StringBuilder();
      for (int i = 0; i < t.length(); i += 34) b.append(i > 0 ? "<br>" : "").append(BattleNotes.esc(t.substring(i, Math.min(t.length(), i + 34))));
      body = b.toString();
    } else {
      String w = Tip.wrap(t);
      body = w.regionMatches(true, 0, "<html>", 0, 6) ? w.substring(6).replaceAll("(?i)</html>\\s*$", "") : BattleNotes.esc(w);
    }
    return "<html>" + body + "<br>(commandsandcolors.net: " + BattleNotes.esc(tag) + ")</html>";   // on a line of its own
  }

  /** A tag as shown: a small label at the end of its rule (or in the lead-in), a link only for the hover. */
  public static String html(String tag, int rule) { return ccue.ui.RuleTags.html(tag, BattleNotes.esc(name(tag)), rule); }
  public static String html(List<String> tags, int rule) { StringBuilder b = new StringBuilder(); for (String t : tags) b.append(html(t, rule)); return b.toString(); }

  /** Hovering a tag in the pane shows its rule (Tip-wrapped); its link opens nothing. */
  public static void hover(JEditorPane ep, Supplier<Scenario> sc) {
    ccue.ui.RuleTags.hover(ep, (tag, rule) -> { Scenario s = sc.get(); return s == null ? null : Tip.wrap(hoverText(s, tag, rule)); });
  }
}

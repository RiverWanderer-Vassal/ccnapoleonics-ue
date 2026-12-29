// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.ui.Tip;

import ccnue.engine.Scenario;
import java.util.*;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import javax.swing.JEditorPane;
import javax.swing.event.HyperlinkEvent;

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

  /** A tag kind: what it is called on commandsandcolors.net (a pattern over the tag), the rules it covers (a pattern
   *  over the English rule, or null: the lead-in) and the key of its hover text (null: the covered rule itself). */
  static final class Kind {
    final Pattern tag, rule; final String key;
    Kind(String tag, String rule, String key) { this.tag = Pattern.compile("(?i)" + tag); this.rule = rule == null ? null : Pattern.compile("(?i)" + rule); this.key = key; }
  }
  static final String BANNER = ".*\\b(victory banners?|banners?|victory points?|vb|vp)\\b.*";
  static final List<Kind> KINDS = Arrays.asList(
      new Kind("exit vb", ".*\\b(exits?|exited|exiting|escape|escapes|off the battlefield)\\b.*", "ui.ruleTag.exit"),
      new Kind("sudden death", ".*\\b(sudden death|wins? immediately|immediate victory|automatic victory)\\b.*", "ui.ruleTag.suddenDeath"),
      new Kind("time pressure.*", ".*\\b(time pressure|scout (command )?cards?)\\b.*", "ui.ruleTag.timePressure"),
      new Kind("scouting victory", ".*\\bscout\\b.*", "ui.ruleTag.scouting"),
      new Kind("breakthrough.*", ".*\\bbreakthrough\\b.*", "ui.ruleTag.breakthrough"),
      new Kind("mother russia", ".*\\bmother russia\\b.*", "ui.ruleTag.motherRussia"),
      new Kind("guerrilla", ".*\\bguerr?illa\\b.*", "ui.ruleTag.guerrilla"),
      new Kind("iron will", ".*\\biron will\\b.*", "ui.ruleTag.ironWill"),
      new Kind("iconic commander", ".*\\biconic\\b.*", "ui.ruleTag.iconic"),
      new Kind("reinforcements?", ".*\\breinforcements?\\b.*", "ui.ruleTag.reinforcements"),
      new Kind("conscript infantry", ".*\\bconscripts?\\b.*", "ui.aid.conscripts"),
      new Kind("random start player", ".*\\b(moves? first|first player|first turn|starts? first)\\b.*", "ui.ruleTag.randomStart"),
      new Kind("lost command cards", ".*\\b(hand size|cards? lost|lost command cards?|loses? a command card)\\b.*", "ui.ruleTag.lostCards"),
      new Kind("cavalry battles", null, "ui.ruleTag.cavalryBattles"),
      new Kind("epic", null, "ui.ruleTag.epic"),
      new Kind("grand battle", null, "ui.ruleTag.grandBattle"),
      new Kind("designer:.*", null, "ui.ruleTag.designer"),
      new Kind("swiss infantry", ".*\\bswiss\\b.*", "ui.ruleTag.minor"),
      new Kind("(\\w+) units", null, "ui.ruleTag.minor"),   // Bavarian, Saxon, Polish ...: the rule naming them (below)
      new Kind("impetuous cavalry", ".*\\bimpetuous\\b.*", null),
      new Kind("granary", ".*\\bgranary\\b.*", null),
      new Kind("stewarts? folly", ".*\\bstewart.s folly\\b.*", null),
      new Kind("flanking force", ".*\\bflanking force\\b.*", null));

  /** The scenario's tags as commandsandcolors.net lists them, without the "Special Rule:" prefix. */
  public static List<String> tags(Scenario s) {
    List<String> out = new ArrayList<>();
    String[] c = s.catalogue(); if (c == null) return out;
    for (String tg : c[12].split(";")) { String x = tg.replaceFirst("(?i)^Special Rules?:\\s*", "").trim(); if (!x.isEmpty() && !x.equalsIgnoreCase("none") && !out.contains(x)) out.add(x); }
    return out;
  }

  static Kind kind(String tag) { for (Kind k : KINDS) if (k.tag.matcher(tag).matches()) return k; return null; }

  /** A Victory Banner tag's attributes: [temporary, permanent, majority, group], or null for any other tag. */
  static boolean[] vb(String tag) {
    String t = tag.toLowerCase(Locale.ROOT);
    if (!t.matches(".*\\bvb\\b.*") || t.startsWith("exit")) return null;
    return new boolean[] { t.contains("temporary"), t.contains("permanent"), t.contains("majority"), t.contains("group") };
  }

  /**
   * Where each tag goes: index 0 the lead-in, index i (1-based) the end of special rule i. A tag covers every rule it
   * matches (a Victory Banner tag: the rules about banners of its kind; others by their words); one that matches none
   * goes in the lead-in.
   */
  public static List<List<String>> place(Scenario s) {
    int n = s.specialRules.size();
    List<List<String>> at = new ArrayList<>(); for (int i = 0; i <= n; i++) at.add(new ArrayList<>());
    for (String tag : tags(s)) {
      List<Integer> rules = covers(s, tag);
      if (rules.isEmpty()) at.get(0).add(tag); else for (int i : rules) at.get(i).add(tag);
    }
    return at;
  }

  /** The special rules (1-based) a tag covers; empty when it covers none (the lead-in). */
  public static List<Integer> covers(Scenario s, String tag) {
    List<String> en = new ArrayList<>(); for (String r : s.specialRules) en.add(r.toLowerCase(Locale.ROOT).replace('’', '\''));
    List<Integer> out = new ArrayList<>();
    boolean[] v = vb(tag);
    if (v != null) {   // a Victory Banner objective of a kind: strictly (temporary/permanent, majority, group), then less so
      for (int pass = 0; pass < 3 && out.isEmpty(); pass++)
        for (int i = 0; i < en.size(); i++) {
          String r = en.get(i);
          if (!r.matches(BANNER) || r.matches(".*\\b(exits?|exited|sudden death|scout|time pressure)\\b.*")) continue;
          boolean temp = r.contains("temporary"), perm = r.contains("permanent"), maj = r.contains("majority"), grp = r.matches(".*\\b(group|form|together)\\b.*");
          if (pass < 2 ? (v[0] && !temp || v[1] && !perm || !v[0] && !v[1] && (temp || perm))   // its own word
                       : (v[0] && perm && !temp || v[1] && temp && !perm || !r.matches(".*\\b(objectives?|occup\\w*|holds?|held)\\b.*"))) continue;   // an objective not said to be the other kind
          if (pass == 0 && (v[2] != maj || (!v[2] && v[3] != grp))) continue;
          out.add(i + 1);
        }
      return out;
    }
    Kind k = kind(tag);
    Pattern p = k != null ? k.rule : null;
    if (k != null && p == null && tag.matches("(?i)\\w+ units")) {   // Bavarian units: the rule naming the Bavarians
      String w = tag.replaceFirst("(?i)\\s+units$", "").toLowerCase(Locale.ROOT);
      p = Pattern.compile(".*\\b" + Pattern.quote(w.length() > 5 ? w.substring(0, w.length() - 2) : w) + ".*");
    }
    if (p == null) return out;
    for (int i = 0; i < en.size(); i++) if (p.matcher(en.get(i)).matches()) out.add(i + 1);
    return out;
  }

  /** The hover text: the rule the tag names, or (a rule only this battle has) the rule it covers, in full. */
  public static String tip(Scenario s, String tag, int rule) {
    boolean[] v = vb(tag);
    String key = null;
    if (v != null) key = v[2] ? "ui.ruleTag.vbMajority" : v[3] ? "ui.ruleTag.vbGroup" : v[1] ? (turnStart(tag) ? "ui.ruleTag.vbPermTs" : "ui.ruleTag.vbPerm") : turnStart(tag) ? "ui.ruleTag.vbTempTs" : "ui.ruleTag.vbTemp";
    else { Kind k = kind(tag); if (k != null) key = k.key; }
    if (key != null && I18n.has(key)) return key.equals("ui.ruleTag.designer") ? I18n.t(key, tag.replaceFirst("(?i)^designer:\\s*", "")) : I18n.t(key);
    if (rule > 0 && rule <= s.specialRules.size()) return I18n.text().scenarioPart(s, "rule." + rule);
    return tag;
  }
  static boolean turnStart(String tag) { return tag.toLowerCase(Locale.ROOT).contains("turn start"); }

  /**
   * A tag's name in the language in use (Mark, 11 Nov 2026: translated, in the game's own terms). English keeps
   * commandsandcolors.net's name as it is, and a tag the strings do not know shows as the site lists it.
   */
  public static String name(String tag) {
    if (I18n.english()) return tag;
    if (tag.matches("(?i)designer:.*")) return I18n.has("ui.ruleTag.name.designer") ? I18n.t("ui.ruleTag.name.designer", tag.replaceFirst("(?i)^designer:\\s*", "")) : tag;
    String key = "ui.ruleTag.name." + tag.toLowerCase(Locale.ROOT).replace("'", "").replace("’", "").replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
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
  public static String html(String tag, int rule) {
    return " <a href='tag:" + rule + ":" + tag.replace("'", "&#39;") + "'><span style='white-space:nowrap'><font size=-1 color='#5a4a2a'>[" + BattleNotes.esc(name(tag)).replace(" ", "&nbsp;") + "]</font></span></a>";   // never split over two lines (nowrap: Chinese and Japanese break anywhere)
  }
  public static String html(List<String> tags, int rule) { StringBuilder b = new StringBuilder(); for (String t : tags) b.append(html(t, rule)); return b.toString(); }

  /** Hovering a tag in the pane shows its rule (Tip-wrapped); its link opens nothing. */
  public static void hover(JEditorPane ep, Supplier<Scenario> sc) {
    ep.addHyperlinkListener(e -> {
      String d = e.getDescription(); if (d == null || !d.startsWith("tag:")) return;
      if (e.getEventType() == HyperlinkEvent.EventType.ENTERED) {
        Scenario s = sc.get(); if (s == null) return;
        String[] p = d.split(":", 3); int rule = 0; try { rule = Integer.parseInt(p[1]); } catch (RuntimeException ignored) { }
        ep.setToolTipText(Tip.wrap(hoverText(s, p.length > 2 ? p[2] : "", rule)));
      } else if (e.getEventType() == HyperlinkEvent.EventType.EXITED) ep.setToolTipText(null);
    });
  }
}

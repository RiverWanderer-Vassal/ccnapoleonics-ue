// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.Community;
import ccnue.engine.Game;
import ccnue.engine.Overrides;
import ccnue.engine.Scenario;
import ccnue.engine.Types;
import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * The Community rules a battle may use, named when it is chosen and readable in full (Mark, 22 Dec 2026: "random extra
 * community stuff could be mentioned when the battle they appear in is selected (as a game not from a tutorial) ? e.g.
 * "The Grumblers". The rules for these need to be accessible too, not just in the rules engine and a tooltip. Original
 * rules are available for most, though a player aid suffices for many too").
 *
 * <p>A rule set is a document players know (The Grumblers, the Suvorov Variant, the Borodino Battle Notes...) and the
 * options of the module that come from it. Its window tab holds a player aid in the player's language (each option's
 * rule, as its hover gives it) and then the original's pages, as Mark Benson published them (English;
 * art/crule_*.jpg from tools/make_community_rules.py). A set with no document (the Waterloo notes) has the player aid
 * only. Shown in the scenario browser's details (not while a lesson runs), in More… › Community rules… and as a tab of
 * the Player aids during a game.
 */
public final class CommunityRules {
  private CommunityRules() {}

  /** One rule set: its id (ui.crules.set.ID, ui.crules.by.ID), the options it gives and its pages (title key, picture...). */
  static final class RuleSet {
    final String id; final List<String> opts; final String[] pages;
    RuleSet(String id, List<String> opts, String... pages) { this.id = id; this.opts = opts; this.pages = pages; }
    /** A battle's own notes (Borodino, Waterloo, Inspired Tacticians' scenario options): its Battle notes come with it. */
    boolean battle() { return id.equals("borodino") || id.equals("waterloo") || id.equals("it6"); }
    String name() { return I18n.t("ui.crules.set." + id); }
    String by() { return I18n.t("ui.crules.by." + id); }
  }
  static List<String> l(String... s) { return Arrays.asList(s); }
  /** The sets, battle-specific first; Squares hold (any battle) last. Page titles: "" = Page n, else an i18n key. */
  static final List<RuleSet> SETS = Collections.unmodifiableList(Arrays.asList(
      new RuleSet("grumblers", l("GRUMBLERS"), "", "crule_grumblers-1.jpg", "", "crule_grumblers-2.jpg"),
      new RuleSet("borodino", l("RUSSIAN_PAPER", "NAP_UNWELL", "WARSAW", "LAST_RESERVE", "NIGHT_WITHDRAWAL"),
          "", "crule_borodino-1.jpg", "", "crule_borodino-2.jpg", "", "crule_borodino-3.jpg", "", "crule_borodino-4.jpg"),
      new RuleSet("waterloo", l("WL_IMPETUOUS", "ALLIED_RETREAT2", "WL_GARDE", "WL_BLUCHER")),
      new RuleSet("it6", l("IT6", "IT6_TUCK", "IT6_SECREC"), "", "crule_it6-1.jpg", "", "crule_it6-2.jpg", "ui.crules.cards", "crule_it6-3.jpg", "ui.crules.cards", "crule_it6-4.jpg"),
      new RuleSet("latewar", l("LATE_WAR"), "ui.crules.arc", "aid_SPANISH_LW-1.jpg"),
      new RuleSet("suvorov", l("SUVOROV"), "", "crule_suvorov-1.jpg", "", "crule_suvorov-2.jpg", "", "crule_suvorov-3.jpg",
          "ui.aids.infArt", "aid_RUSSIAN_SV-1.jpg", "ui.aids.cavalry", "aid_RUSSIAN_SV-2.jpg"),
      new RuleSet("dispatches", l("DISPATCHES"), "", "crule_dispatches-1.jpg"),
      new RuleSet("corps", l("GB1_CORPS_HAND"), "", "crule_borodino-2.jpg"),
      new RuleSet("squares", l("SQUARE_ADJ"), "", "crule_borodino-4.jpg")));

  /** The unit types each army variant changes (as the browser offers them). */
  static final List<String> LATE_WAR_TYPES = Arrays.asList("LN", "LT", "GR", "MI", "LC", "CU", "HC"), SUVOROV_TYPES = Arrays.asList("LN", "LT", "GLT", "GG", "MI");   // every type the variant changes (Types.VARIANTS): Austerlitz, Russian Guardsmen has only Guard infantry

  /** The Community options this battle can be played with, as the browser offers them. */
  public static Set<String> options(Scenario s) {
    Set<String> o = new LinkedHashSet<>(); if (s == null || s.baseDeckOnly) return o;
    for (String k : Community.OPTIONS) if (Community.applies(s, k)) o.add(k);
    for (String k : s.scenOptions) if (Community.SCENARIO_OPTIONS.contains(k) || k.startsWith("IT6")) o.add(k);
    if (s.fields(Types.Nation.SPANISH, LATE_WAR_TYPES)) o.add("LATE_WAR");
    if (s.fields(Types.Nation.RUSSIAN, SUVOROV_TYPES)) o.add("SUVOROV");
    return o;
  }
  /** The sets with an option this battle can use. */
  static List<RuleSet> sets(Scenario s) {
    List<RuleSet> l = having(options(s));
    // Squares hold fits any battle: named only beside the battle's other Community rules, so it first shows with the
    // Spanish expansion's Late War (Mark, 22 Dec 2026: "show this with the first community rules (Spanish exp)")
    if (l.size() == 1 && l.get(0).id.equals("squares")) l.clear();
    return l;
  }
  /** The sets behind the browser's Variant (Community) list, Squares hold alone included: the list offers it for every
   *  battle, so its "Read the rules…" always has rules to open (#221: on Roliça it opened nothing). */
  static List<RuleSet> listed(Scenario s) { return having(options(s)); }
  /** The sets with an option on in this game. */
  static List<RuleSet> inPlay(Game g) {
    Set<String> on = new LinkedHashSet<>(); if (g == null) return new ArrayList<>();
    for (RuleSet r : SETS) for (String k : r.opts) if (g.option(k)) on.add(k);
    return having(on);
  }
  public static boolean anyInPlay(Game g) { return !inPlay(g).isEmpty(); }
  /**
   * The Community rules among these options, in the sets' order (Mark, 23 Dec 2026: "when a variant is selected, the
   * opening of the battle should ask for confirmation ... The special rules walkthrough should cover the variant(s) as
   * well"): what the start asks about and what the Special rules tour adds.
   */
  public static List<String> variants(Set<String> opts) {
    List<String> l = new ArrayList<>(); if (opts == null) return l;
    for (RuleSet r : SETS) for (String k : r.opts) if (opts.contains(k) && !l.contains(k)) l.add(k);
    return l;
  }
  /** Whether an option is a Community rule (a variant the player adds when choosing a battle). */
  public static boolean isVariant(String k) { for (RuleSet r : SETS) if (r.opts.contains(k)) return true; return false; }
  /** A Community rule's name, as its tick box gives it. */
  public static String name(String k) { return I18n.t(Overrides.optKey(k)); }
  /** A Community rule in a sentence, as its hover and the player aid give it ("" when it has none). */
  public static String rule(String k) {
    String key = Overrides.optKey(k) + ".tip";
    if (I18n.has(key)) return I18n.t(key);
    return "LATE_WAR".equals(k) || "SUVOROV".equals(k) ? I18n.t("ui.browser.variantTip") : "";
  }
  static List<RuleSet> having(Set<String> opts) {
    List<RuleSet> l = new ArrayList<>();
    for (RuleSet r : SETS) for (String k : r.opts) if (opts.contains(k)) { l.add(r); break; }
    return l;
  }
  static RuleSet set(String id) { for (RuleSet r : SETS) if (r.id.equals(id)) return r; return null; }

  /** The browser's details: the Community rules this battle can add, each with a link to its rules ("crules:ID"). */
  public static String browserHtml(Scenario s) {
    List<RuleSet> l = sets(s); if (l.isEmpty()) return "";
    StringBuilder b = new StringBuilder("<b>").append(I18n.t("ui.crules.browserHead")).append("</b> <font color='#5a4a2a'>").append(I18n.t("ui.crules.browserNote")).append("</font><ul style='margin-left:14px'>");
    for (RuleSet r : l) b.append("<li><b>").append(BattleNotes.esc(r.name())).append("</b>: ").append(BattleNotes.esc(r.by()))
        .append(" <a href='crules:").append(r.id).append("'>").append(I18n.t("ui.crules.read")).append("</a></li>");
    return b.append("</ul>").toString();
  }
  /** Opens the rules from a "crules:ID" link in the browser's details; true when the link was one. */
  public static boolean link(Component near, String d, Scenario s) {
    if (d == null || !d.startsWith("crules:")) return false;
    show(near, sets(s), options(s), d.substring(7), s); return true;
  }

  private static JFrame frame;
  static void close() { if (frame != null) { frame.dispose(); frame = null; } }
  /** More… › Community rules…: the sets in play in this game. */
  public static void show(Component near, Game g) { if (g != null) show(near, inPlay(g), onIn(g), null, g.scenario); }
  static Set<String> onIn(Game g) { Set<String> on = new HashSet<>(); for (RuleSet r : SETS) for (String k : r.opts) if (g.option(k)) on.add(k); return on; }
  /** A window with a tab for each set (the one asked for in front): the player aid, then the original's pages. */
  static void show(Component near, List<RuleSet> l, Set<String> opts, String first, Scenario sc) {
    if (l.isEmpty()) return;
    close();
    frame = new JFrame(I18n.t("ui.crules.title"));
    JTabbedPane tabs = tabs(l, opts, sc);
    for (int i = 0; i < l.size(); i++) if (l.get(i).id.equals(first)) tabs.setSelectedIndex(i);
    frame.add(tabs);
    Dimension scr = Toolkit.getDefaultToolkit().getScreenSize();
    frame.setSize(Math.min(1000, scr.width - 80), Math.min(1250, scr.height - 80));
    frame.setLocationRelativeTo(near);
    frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    frame.setVisible(true);
  }
  /** The Player aids' tab during a game (null when no Community rule is in play). */
  static Component aidsTab(Game g) { List<RuleSet> l = inPlay(g); return l.isEmpty() ? null : tabs(l, onIn(g), g.scenario); }
  static JTabbedPane tabs(List<RuleSet> l, Set<String> opts, Scenario sc) {
    JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP, JTabbedPane.SCROLL_TAB_LAYOUT);
    for (RuleSet r : l) tabs.addTab(r.name(), tab(r, opts, sc));
    return tabs;
  }
  /** One set: the player aid, then each page of the original as a sub-tab. */
  static Component tab(RuleSet r, Set<String> opts, Scenario sc) {
    JTabbedPane t = new JTabbedPane();
    boolean notes = r.battle() && sc != null;
    t.addTab(I18n.t("ui.crules.aid"), linked(aid(r, opts, notes ? sc : null)));
    // the battle's own notes, as the module carries them for every scenario (Mark, 22 Dec 2026: "Scenarios all have
    // battle notes in the module and - last resort - on C&C .net")
    if (notes) try { JScrollPane sp = new JScrollPane(BattleNotes.pane(new Game(sc))); sp.getVerticalScrollBar().setUnitIncrement(20); t.addTab(I18n.t("ui.panel.battleNotes"), sp); } catch (RuntimeException ignored) { }
    int n = 0;
    for (int i = 0; i + 1 < r.pages.length; i += 2) {
      Component c = PlayerAids.page(r.pages[i + 1]); if (c == null) continue;
      n++; t.addTab(r.pages[i].isEmpty() ? I18n.t("ui.aids.page", n) : I18n.t(r.pages[i]), c);
    }
    return t;
  }
  /** A page whose links open in the browser (the battle's page on commandsandcolors.net). */
  static JScrollPane linked(String h) {
    JScrollPane sp = PlayerAids.html(h); JEditorPane ep = (JEditorPane) sp.getViewport().getView();
    ep.addHyperlinkListener(e -> { if (e.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED && e.getURL() != null) VASSAL.tools.BrowserSupport.openURL(e.getURL().toString()); });
    return sp;
  }
  /** The player aid: what the set is, then each option this battle or game has, with its rule. */
  static String aid(RuleSet r, Set<String> opts, Scenario sc) {
    StringBuilder b = new StringBuilder("<html><body style='font-family:sans-serif;margin:12px'><h2>").append(BattleNotes.esc(r.name())).append("</h2>");
    b.append("<p><i>").append(BattleNotes.esc(r.by())).append("</i></p><p>").append(I18n.t("ui.crules.intro")).append("</p>");
    for (String k : r.opts) {
      if (opts != null && !opts.isEmpty() && !opts.contains(k)) continue;   // what this battle can use
      String key = Overrides.optKey(k);
      if (!I18n.t(key).equals(r.name())) b.append("<h3>").append(BattleNotes.esc(I18n.t(key))).append("</h3>");
      if (I18n.has(key + ".tip")) b.append("<p>").append(I18n.t(key + ".tip")).append("</p>");
      else if ("LATE_WAR".equals(k) || "SUVOROV".equals(k)) b.append("<p>").append(I18n.t("ui.browser.variantTip")).append("</p>");
    }
    boolean pages = false; for (int i = 1; i < r.pages.length; i += 2) if (PlayerAids.file(r.pages[i]) != null) pages = true;
    if (sc != null) {   // the battle's notes: the tab beside this one, and its page on commandsandcolors.net
      String url = BattleNotes.scenarioUrl(sc);
      b.append("<p><i>").append(I18n.t("ui.crules.battleNotes")).append("</i>");
      if (url != null) b.append(" <a href='").append(url).append("'>").append(I18n.t("ui.notes.online")).append("</a>");
      b.append("</p>");
    }
    if (pages) b.append("<p><i>").append(I18n.t("ui.crules.pagesFollow")).append("</i></p>");
    else if (sc == null) b.append("<p><i>").append(I18n.t("ui.crules.aidOnly")).append("</i></p>");
    return b.append("</body></html>").toString();
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;
import ccue.engine.Msg;

import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;

/**
 * Renders {@link Msg}s in one language. Bundles are UTF-8 .properties files at /ccnue/i18n/ccnue_xx.properties;
 * a missing key falls back to English, then to the key itself. Reviewers' corrections can be layered on top
 * ({@link #setOverrides}) without rebuilding the module.
 *
 * <p>Template syntax: {@code {0}} inserts argument 0; {@code {0:place}} a hex as its place only (no sections);
 * {@code {1|one:# hit|other:# hits}} picks a plural form for numeric argument 1 (# = the number). Categories:
 * zero, one, two, few, many, other (CLDR names; each language uses the ones it needs).
 */
public final class Text {
  /** Hex coordinates in rendered text (the Display option "Hex coordinates"; set by the UI). */
  public static volatile boolean showCoords;
  /** Set while the engine writes its own English log: plain text, without coordinates (tests and reports compare it). */
  public static final ThreadLocal<Boolean> PLAIN = ThreadLocal.withInitial(() -> Boolean.FALSE);
  /** Coordinates: always in the log pane (Mark, 10 Nov 2026), elsewhere with the Display option. */
  static boolean coords() { return !PLAIN.get() && (showCoords || LOG.get()); }
  /** Set while the UI writes its log pane: the short lines after BGA's Memoir '44 ("logb." templates where there is one),
   *  short unit names, and side names marked for colour (\u0002SIDE\u0003name\u0002). Mark, 7 Nov 2026. */
  public static final ThreadLocal<Boolean> LOG = ThreadLocal.withInitial(() -> Boolean.FALSE);
  /** The short log lines (Mark, 10 Nov 2026: taken out, the log has the full lines; kept off, the templates unused). */
  public static volatile boolean shortLog = false;
  static boolean shortLog() { return shortLog && LOG.get() && !PLAIN.get(); }
  /** Names in the log pane in their side's colour (with or without the short lines). */
  static boolean colours() { return LOG.get() && !PLAIN.get(); }
  public static final List<String> LANGUAGES = Arrays.asList("en", "da", "de", "es", "fr", "it", "ja", "ko", "nl", "pl", "zh");
  /** Where the built-in bundles come from: the class path by default; VASSAL passes its module archive. */
  private static Function<String, InputStream> resourceLoader = name -> Text.class.getResourceAsStream("/" + name);
  public static final Text EN = new Text("en");   // after resourceLoader: static fields initialise in order
  private static final Map<String, Text> CACHE = new HashMap<>();
  private static Function<String, InputStream> overrideLoader;

  public final String lang;
  private final Properties props = new Properties(), base;

  private Text(String lang) {
    this.lang = lang;
    load(props, "ccnue/i18n/ccnue_" + lang + ".properties");
    if (overrideLoader != null) { try (InputStream in = overrideLoader.apply(lang)) { if (in != null) props.load(new InputStreamReader(in, StandardCharsets.UTF_8)); } catch (IOException ignored) { } }
    base = lang.equals("en") ? null : EN.props;
  }
  private static void load(Properties p, String res) {
    try (InputStream in = resourceLoader.apply(res)) { if (in != null) p.load(new InputStreamReader(in, StandardCharsets.UTF_8)); }
    catch (Exception ignored) { }
  }
  /** Use another source for the built-in bundles (e.g. the VASSAL module archive) and reload them. */
  public static synchronized void setResourceLoader(Function<String, InputStream> loader) {
    Function<String, InputStream> old = resourceLoader;
    resourceLoader = name -> { InputStream in = null; try { in = loader.apply(name); } catch (Exception ignored) { } return in != null ? in : old.apply(name); };
    EN.props.clear(); load(EN.props, "ccnue/i18n/ccnue_en.properties");
    CACHE.clear();
  }

  /** The bundle for a language code ("fr", "de", "zh"…); unknown languages get English. */
  public static synchronized Text of(String lang) {
    String l = lang == null ? "en" : lang.toLowerCase(Locale.ROOT);
    if (l.contains("_")) l = l.substring(0, l.indexOf('_'));
    if (l.contains("-")) l = l.substring(0, l.indexOf('-'));
    if (!LANGUAGES.contains(l)) l = "en";
    if (l.equals("en") && overrideLoader == null) return EN;
    return CACHE.computeIfAbsent(l, Text::new);
  }
  /** Reviewer files (e.g. ccnue_fr.properties in the user's folder) layered over the built-in text. */
  public static synchronized void setOverrides(Function<String, InputStream> loader) { overrideLoader = loader; CACHE.clear(); }

  public boolean has(String key) { return props.containsKey(key) || (base != null && base.containsKey(key)); }
  /** Raw template for a key (English fallback, then the key itself). */
  public String raw(String key) {
    String v = props.getProperty(key);
    if (v == null && base != null) v = base.getProperty(key);
    return v != null ? v : key;
  }
  public String rawOr(String key, String fallback) { String v = props.getProperty(key); if (v == null && base != null) v = base.getProperty(key); return v != null ? v : fallback; }
  /** Translate a key with arguments (no game context). */
  public String t(String key, Object... args) { return render(null, new Msg(key, args)); }

  // ------------------------------------------------------------------ rendering

  /** Banner reasons that read as what happened ("French Cuirassiers is eliminated"): the event is told first, then the
   *  banner (Mark, 2 Dec 2026: "unit eliminated >> banner awarded"). Other reasons (an objective, a card) follow the banner. */
  static final java.util.Set<String> LEAD_WHY = java.util.Set.of("why.eliminated", "why.casualty", "why.hitByFire", "why.noRetreat",
      "why.caughtEscaping", "why.hitInMelee", "why.block", "why.initiative", "why.leaderOff", "why.it.emperor", "why.exited",
      "why.commandExited", "why.blocksExited", "why.tagEliminated");
  public String render(Game g, Msg m) {
    if (m == null) return "";
    Integer wi = WIN_ARG.get(m.key);
    if (wi != null && g != null && wi < m.args.length && m.args[wi] instanceof Side && coalitionNamedForNation(g, (Side) m.args[wi])) {
      Object[] a = m.args.clone(); a[wi] = new Winner((Side) m.args[wi]); m = new Msg(m.key, a);
    }
    int[] so = SIDE_OF.get(m.key);
    if (so != null && g != null) {
      Object[] a = null;
      for (int i : so) if (i < m.args.length && m.args[i] instanceof Side && "Allies".equals(g.scenario.sideName.get((Side) m.args[i]))) { if (a == null) a = m.args.clone(); a[i] = new SideOf((Side) m.args[i]); }
      if (a != null) m = new Msg(m.key, a);
    }
    if (m.key.equals("log.gainsBanner") && m.args.length > 3 && m.args[3] instanceof Msg && LEAD_WHY.contains(((Msg) m.args[3]).key)) {
      Object[] a = m.args.clone(); String w = render(g, (Msg) a[3]);
      a[3] = w.isEmpty() ? w : w.substring(0, w.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT) + w.substring(w.offsetByCodePoints(0, 1));
      m = new Msg("log.gainsBannerAfter", a);
    }
    if (shortLog() && has("logb." + m.key.substring(m.key.indexOf('.') + 1)) && m.key.startsWith("log.")) return format(g, raw("logb." + m.key.substring(4)), m.args);
    return format(g, raw(m.key), m.args);
  }
  /** A piece in the short log lines: its unit name without its army's own nation (a Portuguese unit in the British army
   *  keeps "Portuguese"; where the language puts the nation elsewhere in the name it is kept), a Leader by name. */
  String shortPiece(Game g, Piece p) {
    if (p.isLeader()) return leaderName(p.nation, p.name);
    String n = raw("unitname." + p.nation.name() + "." + p.type.code), nat = nation(p.nation), army = side(g, p.side);
    if (!nat.equals(army)) return n;
    if (n.startsWith(nat + " ")) return n.substring(nat.length() + 1);
    if (n.endsWith(" " + nat)) return n.substring(0, n.length() - nat.length() - 1);
    return n;
  }
  /** The short lines' hex forms: "from" ( d4, or nothing without coordinates), "to" (→ E5, or "to <place, section>"),
   *  "at" ( e6 (open ground), or " on <place, section>"). */
  String hexMod(Game g, Hex h, String mod) {
    boolean c = coords();
    switch (mod) {
      case "from": return c ? " " + g.board.coord(h) : "";
      case "to": return c ? "\u2192 " + g.board.coord(h) : format(g, raw("logb.to"), new Object[] { describe(g, h) });
      case "at": return c ? " " + g.board.coord(h) + " (" + place(g, h) + ")" : " " + format(g, raw("logb.on"), new Object[] { describe(g, h) });
      default: return null;
    }
  }

  String format(Game g, String tpl, Object[] args) {
    StringBuilder out = new StringBuilder();
    int i = 0;
    while (i < tpl.length()) {
      char ch = tpl.charAt(i);
      if (ch != '{') { out.append(ch); i++; continue; }
      int end = matching(tpl, i);
      if (end < 0) { out.append(tpl.substring(i)); break; }
      String spec = tpl.substring(i + 1, end);
      out.append(field(g, spec, args));
      i = end + 1;
    }
    return out.toString();
  }
  private static int matching(String s, int open) {
    int depth = 0;
    for (int i = open; i < s.length(); i++) { if (s.charAt(i) == '{') depth++; else if (s.charAt(i) == '}' && --depth == 0) return i; }
    return -1;
  }
  private String field(Game g, String spec, Object[] args) {
    int bar = spec.indexOf('|'), colon = spec.indexOf(':');
    String idx = bar >= 0 ? spec.substring(0, bar) : colon >= 0 ? spec.substring(0, colon) : spec;
    int n;
    try { n = Integer.parseInt(idx.trim()); } catch (NumberFormatException e) { return "{" + spec + "}"; }
    Object a = n < args.length ? args[n] : null;
    if (bar >= 0) {   // plural choice
      long v = a instanceof Number ? ((Number) a).longValue() : 0;
      String cat = plural(v);
      String chosen = null, other = null;
      for (String opt : splitTop(spec.substring(bar + 1))) {
        int c = opt.indexOf(':'); if (c < 0) continue;
        String k = opt.substring(0, c).trim(), val = opt.substring(c + 1);
        if (k.equals(cat)) chosen = val;
        if (k.equals("other")) other = val;
      }
      String s = chosen != null ? chosen : other != null ? other : "";
      return format(g, s.replace("#", String.valueOf(v)), args);
    }
    String mod = colon >= 0 ? spec.substring(colon + 1).trim() : "";
    return arg(g, a, mod);
  }
  private static List<String> splitTop(String s) {
    List<String> l = new ArrayList<>(); int depth = 0, start = 0;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '{') depth++; else if (c == '}') depth--;
      else if (c == '|' && depth == 0) { l.add(s.substring(start, i)); start = i + 1; }
    }
    l.add(s.substring(start)); return l;
  }

  /** CLDR plural category for an integer in this language. */
  public String plural(long n) {
    switch (lang) {
      case "ja": case "ko": case "zh": return "other";
      case "fr": return n == 0 || n == 1 ? "one" : "other";
      case "pl": {
        if (n == 1) return "one";
        long m10 = n % 10, m100 = n % 100;
        if (m10 >= 2 && m10 <= 4 && !(m100 >= 12 && m100 <= 14)) return "few";
        return "many";
      }
      default: return n == 1 ? "one" : "other";
    }
  }

  // ------------------------------------------------------------------ argument rendering

  String arg(Game g, Object a, String mod) {
    if (a == null) return "";
    if (a instanceof Msg) return render(g, (Msg) a);
    if (a instanceof Msg.K) {
      String k = ((Msg.K) a).key;
      if (k.startsWith("@scen.")) return scenarioPart(g == null ? null : g.scenario, k.substring(6));
      return raw(k);
    }
    if (a instanceof At) {
      At t = (At) a; if (g == null) return "#" + t.id;
      Piece pc = g.piece(t.id);
      if ("owner".equals(mod)) return arg(g, pc.side, "");
      if (shortLog()) { String n = shortPiece(g, pc); if (coords() && t.hex != null) n = n + " " + g.board.coord(t.hex); return "\u0002" + pc.side.name() + "\u0004" + n + "\u0002"; }   // in its side's colour
      if (colours()) { String n = piece(g, pc); if (coords() && t.hex != null) n = n + " (" + g.board.coord(t.hex) + ")"; return "\u0002" + pc.side.name() + "\u0004" + n + "\u0002"; }
      String n = piece(g, pc); return coords() && t.hex != null ? n + " (" + g.board.coord(t.hex) + ")" : n;
    }
    if (a instanceof Hex && g != null && ("from".equals(mod) || "to".equals(mod) || "at".equals(mod))) return hexMod(g, (Hex) a, mod);
    if (a == null && ("from".equals(mod) || "to".equals(mod) || "at".equals(mod))) return "";
    if (a instanceof Msg.P) return g == null ? "#" + ((Msg.P) a).id : piece(g, g.piece(((Msg.P) a).id));
    if (a instanceof Piece) return g == null ? ((Piece) a).label() : piece(g, (Piece) a);
    if (a instanceof Hex) { if (g == null) return a.toString(); String d = "place".equals(mod) ? place(g, (Hex) a) : describe(g, (Hex) a); return coords() ? d + " (" + g.board.coord((Hex) a) + ")" : d; }
    if (a instanceof Card) return card((Card) a);
    if (a instanceof Tactician) return tactician((Tactician) a);
    if (a instanceof SideOf) { Side sd = ((SideOf) a).side; String n = sideOf(g, sd); return colours() ? "\u0002" + sd.name() + "\u0003" + n + "\u0002" : n; }
    if (a instanceof Winner) { Side sd = ((Winner) a).side; String n = winnerName(g, sd); return colours() ? "\u0002" + sd.name() + "\u0003" + n + "\u0002" : n; }
    if (a instanceof Side) { if (g == null) return a.toString(); String n = side(g, (Side) a); return colours() ? "\u0002" + ((Side) a).name() + "\u0003" + n + "\u0002" : n; }
    if (a instanceof Flank) return raw("flank." + ((Flank) a).name());
    if (a instanceof Terrain) return raw("terrain." + ((Terrain) a).name());
    if (a instanceof Face) return raw("face." + ((Face) a).name());
    if (a instanceof Msg.Dice) { List<Object> l = new ArrayList<>(((Msg.Dice) a).faces); return list(g, l); }
    if (a instanceof Msg.Join) return list(g, ((Msg.Join) a).parts);
    return String.valueOf(a);
  }
  String list(Game g, List<?> parts) {
    String sep = raw("list.sep"); if (sep.equals("list.sep")) sep = ", ";
    StringBuilder sb = new StringBuilder();
    for (Object o : parts) { if (sb.length() > 0) sb.append(sep); sb.append(arg(g, o, "")); }
    return sb.toString();
  }

  /** "French Line Infantry unit", a named Leader, or "French Leader" for an unnamed one. */
  public String piece(Game g, Piece p) {
    if (p.isLeader()) return leaderName(p.nation, p.name);
    String own = raw("unit." + p.nation.name() + "." + p.type.code);
    Set<Nation> al = g == null ? null : g.scenario.alliedBlocks.get(p.side);
    return al != null && al.contains(p.nation) ? rawOr("unit.ALLIED." + p.type.code, own) : own;
  }
  public String leaderName(Nation n, String name) {
    if (name == null || name.endsWith(" Leader") || name.endsWith("_Leader")) return raw("leader.generic." + n.name());
    return name;
  }
  /** Unit type name without "unit" (reference aids). */
  public String unitType(UnitType t) { return raw("unitname." + t.nation.name() + "." + t.code); }
  public String card(Card c) { return raw("card." + c.name()); }
  public String cardText(Card c) { return rawOr("cardtext." + c.name(), ""); }
  /** The card's text as printed in the deck in play: the GMT deck's cards that draw a Tactician card say so (Scout, Élan,
   *  Leadership, Rally, Give Them the Cold Steel, La Grande Manoeuvre; Élan: each side draws). Where the green card's
   *  wording differs from the base card's (Élan, Cold Steel, Take Command), its own text is cardtext.gmt.NAME. */
  public String cardText(Card c, boolean gmt) { return cardText(c, gmt, false); }
  /** updated: the card's Updated Design face where it has one (Short Supply: the 6th printing's wording,
   *  cardtext.SHORT_SUPPLY_updated; Mark, 18 Nov 2026). */
  public String cardText(Card c, boolean gmt, boolean updated) {
    String base = updated ? rawOr("cardtext." + c.name() + "_updated", cardText(c)) : cardText(c);
    String t = gmt ? rawOr("cardtext.gmt." + c.name(), base) : base;
    if (!gmt || !c.drawsTactician()) return t;
    return t + "\n*" + raw(c == Card.ELAN ? "cardtext.gmtTacDrawEach" : "cardtext.gmtTacDraw") + "*";
  }
  public String tactician(Tactician t) { return rawOr("tac." + t.name(), t.title); }
  public String tacticianText(Tactician t) { return rawOr("tactext." + t.name(), ""); }
  public String side(Game g, Side s) {
    String raw = g.scenario.sideName.get(s);
    // "Allies" (a few converted scenarios) keeps the term in the scenario's title (Mark, 12 Nov 2026, Q132: "The Allies
    // win or The Allies' side wins"); in "the {0} side" messages it is "Allies'" (sideOf)
    return raw == null ? "" : rawOr("army." + raw, raw);
  }
  public String nation(Nation n) { return raw("nation." + n.name()); }

  /**
   * Victory messages name the side, not a nation, when the side is a coalition named after one of its nations (Mark,
   * 11 Nov 2026: "Russian <i>side</i> wins"): "Russian side wins" for a Russian army with Austrians in it. The key and
   * the argument that names the winner; the messages' text is unchanged.
   */
  static final Map<String, Integer> WIN_ARG = new HashMap<>();
  static {
    for (String k : new String[] { "prompt.wins", "log.winsWith", "log.elimWin", "log.suddenDeath", "log.breakthroughVictory" }) WIN_ARG.put(k, 0);
    WIN_ARG.put("log.concedes", 1);
  }
  /** Messages that say "the {n} side", with the arguments that name a side there (Q132: "the Allies' side"). */
  static final Map<String, int[]> SIDE_OF = new HashMap<>();
  static {
    for (String k : new String[] { "prompt.wins", "log.winsWith", "log.elimWin", "log.suddenDeath", "log.breakthroughVictory" }) SIDE_OF.put(k, new int[] { 0 });
    SIDE_OF.put("log.concedes", new int[] { 0, 1 }); SIDE_OF.put("log.night.lost", new int[] { 2 });
  }
  /** A side named in "the {n} side". */
  static final class SideOf { final Side side; SideOf(Side s) { side = s; } }
  /** "Allies'" for a side the scenario calls Allies (army.Allies.sideOf), else the side's name. */
  public String sideOf(Game g, Side s) { return "Allies".equals(g.scenario.sideName.get(s)) ? rawOr("army.Allies.sideOf", side(g, s)) : side(g, s); }
  /** The winning side as a victory message names it. */
  static final class Winner { final Side side; Winner(Side s) { side = s; } }
  /** A winner's name: the side's name, or "&lt;name&gt; side" for a coalition named after one of its nations. */
  public String winnerName(Game g, Side s) { return side(g, s); }   // the win messages themselves now say "the {0} side" (#249), so no "side" is added here
  /** The side has units of more than one nation, and its name is not already a coalition's ("Allied", "Polish-Saxon"). */
  public static boolean coalitionNamedForNation(Game g, Side s) {
    String raw = g.scenario.sideName.get(s);
    if (raw == null || raw.contains("-") || raw.equals("Allied") || raw.equals("Allies") || raw.equals("Coalition")) return false;
    Set<Nation> n = EnumSet.noneOf(Nation.class);
    for (Piece p : g.pieces()) if (p.side == s && !p.isLeader()) n.add(p.nation);
    return n.size() > 1;
  }

  /** The place only: a terrain phrase ("a hill", "open ground") or a named place. */
  /** The name a tile goes by in this scenario, as its special rules call it (Mark, 4 Nov 2026: the general rule): a
   *  fordable river the rules call a stream, brook or creek is a Stream. A key suffix for terrain., terrainlc., place. */
  /** The tile's name at a hex: a named watercourse the scenario calls a stream or a river (GX01) goes by that. */
  public static String tileKey(Game g, Hex h, Terrain t) {
    String k = g == null || g.scenario == null || h == null ? null : g.scenario.tileAs.get(h);
    return k != null && (t == Terrain.FORDABLE_RIVER || t == Terrain.RIVER) ? k : tileKey(g, t);
  }
  public static String tileKey(Game g, Terrain t) {
    if (t == Terrain.FORDABLE_RIVER && g != null && g.scenario != null)
      for (String r : g.scenario.specialRules) if (r.toLowerCase(Locale.ROOT).matches("(?s).*\\b(streams?|brooks?|creeks?)\\b.*")) return "STREAM";
    return t.name();
  }
  public String place(Game g, Hex h) {
    String lbl = g.board.label(h);
    Terrain t = g.board.tile(h);
    if (lbl != null && !lbl.isEmpty()) {
      String l = scenarioText(g, "label." + h, lbl);
      if (lbl.startsWith("British Objective") || lbl.startsWith("French Objective")) return format(g, raw("place.objective"), new Object[] { Msg.k("terrainlc." + tileKey(g, h, t)), l });
      return Board.featureClass(t) != 0 && Board.featureClass(t) != 7 ? format(g, raw("place.feature"), new Object[] { Msg.k("terrainlc." + tileKey(g, h, t)), l }) : l;
    }
    String f = g.board.feature(h);   // part of a named feature: the Goldbach's streams, a named wood
    if (f != null) return format(g, raw("place.feature"), new Object[] { Msg.k("terrainlc." + tileKey(g, h, t)), scenarioText(g, "label." + h, f) });
    return raw("place." + tileKey(g, h, t));
  }
  /** Place plus sections, from the French (bottom) player's view; boundary hexes name both sections. */
  public String describe(Game g, Hex h) {
    List<Object> secs = new ArrayList<>();
    for (Flank f : g.board.flanks(h, Side.BOTTOM)) secs.add(f);
    StringBuilder s = new StringBuilder();
    for (Object f : secs) { if (s.length() > 0) s.append("/"); s.append(arg(g, f, "")); }
    return format(g, raw("where.sections"), new Object[] { place(g, h), side(g, Side.BOTTOM), s.toString() });
  }

  /** name, rule.N, tour.N (1-based) from the scenario, translated when the bundle has scen.<code>.<part>. */
  public String scenarioPart(Scenario sc, String part) {
    if (sc == null) return "";
    String fb = "";
    if (part.equals("name")) fb = sc.name;
    else if (part.startsWith("rule.")) { int n = Integer.parseInt(part.substring(5)); fb = n <= sc.specialRules.size() ? sc.specialRules.get(n - 1) : ""; }
    else if (part.startsWith("tour.")) { int n = Integer.parseInt(part.substring(5)); fb = n <= sc.tour.size() ? sc.tour.get(n - 1)[1] : ""; }
    else if (part.equals("date")) fb = sc.date;
    else if (part.startsWith("faq.")) { int n = Integer.parseInt(part.substring(4)); fb = n <= sc.faqs.size() ? sc.faqs.get(n - 1)[2] : ""; }
    return scenarioText(sc, part, fb);
  }

  /** Scenario text (name, rules, tour, labels) in this language: scen.<code>.<part>, else the scenario's own English. */
  public String scenarioText(Game g, String part, String fallback) { return scenarioText(g == null ? null : g.scenario, part, fallback); }
  public String scenarioText(Scenario sc, String part, String fallback) {
    if (sc == null || sc.code.isEmpty()) return fallback;
    return rawOr("scen." + sc.code + "." + part, fallback);
  }
}

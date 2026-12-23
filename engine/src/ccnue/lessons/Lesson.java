// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.lessons;

import java.util.*;

/**
 * A lesson of the interactive tutorial (Mark, 12 Nov 2026: "lessons ... following the rulebook and the game flow;
 * Courses would be groups of lessons"), read from its own file. Game-neutral (no rules types here): a candidate for
 * cc-ue-core, with the game supplying the battlefield, the actions and the goals.
 *
 * <p>A lesson is a small battlefield of its own (never a full scenario: Guest Module rules, ccancients-ue #20 section 0),
 * the hands to deal, a seed (so its dice are the same each time), actions applied before it begins, then steps, then a
 * "Try it yourself" with a goal. It ends when the goal is met or the try's turn is over: no free play afterwards.
 *
 * <p>File format, one item per line ({@code #} starts a comment):
 * <pre>
 * lesson: base-01                 id (course-number)
 * course: base                    the course it belongs to
 * title: The battlefield
 * rules: 2026 rule book, pages 2–6
 * seed: 7
 * player: BOTTOM                  the side the player plays (the other side's answers are scripted)
 * options: DECK:BASE              start options (optional)
 * hand: BOTTOM PROBE_CENTER ...   the cards a side holds at the start (BOTTOM:L: a Grand Battle Corps Commander's own)
 * rack: PROBE_LEFT SCOUT_RIGHT ... (EPIC) the Courier Rack's cards at the start, in place of the five dealt
 * tactician: BOTTOM FIRST_STRIKE  (GMT deck) the Tactician cards a side holds at the start, in place of those dealt;
 *                                 BOTTOM:C for one seat's own cards (team play with 6 and 8 players)
 * seat: CIC                       (team play, options PLAYERS:4 to 8) the seat the player holds: CIC (the default, every
 *                                 seat of the side, as when nobody else holds them), SUB, L, C or R. Also in a step or
 *                                 the try, for that step or the try only
 * pre: PLAY_CARD|ATTACK_CENTER    actions applied before the first step (in order)
 * scenario:                       the battlefield in the game's scenario format, up to "end"
 * ...
 * end
 * step:                           a step: what to read, what to do
 * say: text (HTML)                (several say: lines join with a space)
 * light: spec                     what to light on the battlefield (the game's tour specs: hexes "x,y", UNITS:BOTTOM...)
 * do: PATTERN [or PATTERN] [xN]   an action the player must make (in order); '*' matches any field; "@x,y" is the piece
 *                                 that starts on that hex; xN: N times
 * auto: ACTION                    an action the lesson makes itself at that point
 * free: KIND [or KIND] [when CONDITION]   a practice step (Mark, 19 Dec 2026: the script read as free-form but the step
 *                                 took one action only): any action of these kinds is taken, as often as the player
 *                                 likes, and taken back with Back; a kind is an action's type ("ORDER", "MOVE") or a
 *                                 pattern as for do:. "when": only once that condition holds. Several free: lines add up
 * until: CONDITION                the practice step is done while this holds (Next is offered; the player may go on)
 * solve: ACTION                   (tests only) a way through a practice step
 * done: text                      shown when the step's actions are made, with Next
 * point: ANCHOR [ANCHOR...]       (module course) what to light in the module's own windows: "key:i18n.key" (a button,
 *                                 menu or label with that text), "text:Words", "name:component", "region:map.zoomIn"
 * wait: SIGNAL [or SIGNAL]        (module course) something the player must do in the module, given by the UI as a
 *                                 signal: "click:key:ui.panel.display", "window:key:...", "key:F5", "map.zoom", "hover"...;
 *                                 a trailing '*' matches the rest. Several wait lines: each must happen
 * open: WHAT                      (module course) the module shows WHAT as the step begins ("start", "browser"...)
 * check: CONDITION                (tests only) true once the step is done: how the seed is chosen
 * where: battlefield | module     (lesson-wide) module: no battlefield of the lesson's own; the coach stands beside the
 *                                 module's own windows and the steps point at them (the "Using the module" course)
 * try:                            the Try it yourself
 * from: start | pre | here        where it begins (default: here, the position the steps left)
 * say: text
 * todo: text                       (what to do in the module, in green while the step waits)
 * goal: CONDITION                 the game decides (none: just look around, then Finish); "seen SIGNAL" holds once the
 *                                 module has given that signal during the try; "did ACTION" once the player has made an
 *                                 action that fits (since the try, or the step, began: did ATTACK|*|*|* is a Grand Battery)
 * hint: text                      (exercises) a hint, shown one at a time when asked for
 * turns: N                        (exercises) the try lasts N of the player's turns (default 1)
 * solve: ACTION                   (tests only) a way to the goal
 * success: text
 * </pre>
 */
public final class Lesson {
  public String id = "", course = "", title = "", rules = "", player = "BOTTOM", scenario = "", where = "battlefield", seat = "CIC";
  public long seed = 1;
  public final List<String> options = new ArrayList<>(), pre = new ArrayList<>();
  public final Map<String, List<String>> hands = new LinkedHashMap<>();
  /** EPIC: the Courier Rack's cards at the start (null: as dealt). */
  public List<String> rack;
  /** The Tactician cards each side holds at the start, by side (a side not named keeps those dealt). */
  public final Map<String, List<String>> tacticians = new LinkedHashMap<>();
  public final List<Step> steps = new ArrayList<>();
  public Try tryIt;

  /** One line of a step: an action to make ("do", with its alternatives and count) or to apply ("auto"). */
  public static final class Line {
    public final boolean auto; public final List<String> alternatives; public final int count;
    Line(boolean auto, List<String> alternatives, int count) { this.auto = auto; this.alternatives = alternatives; this.count = count; }
  }
  /** A kind of action a practice step takes: its patterns, and the condition under which it is taken (empty: always). */
  public static final class Free {
    public final List<String> alternatives; public final String when;
    Free(List<String> alternatives, String when) { this.alternatives = alternatives; this.when = when; }
  }
  public static final class Step {
    public String say = "", light = "", done = "", point = "", open = "";
    /** A display option the step offers as a tick box in the coach, shown on the battlefield at once and kept as the
     *  player's own setting for every game ("keep: RED_LINES"; Mark, 22 Dec 2026: "maybe the lesson gives them a chance
     *  to leave it at red"). Empty: none. */
    public String keep = "";
    /** Team play: the seat the player holds in this step (null: the lesson's). */
    public String seat;
    /** What to do in the module, shown in green while the step waits for it (Mark, 19 Dec 2026: "Do it in the module:
     *  this step goes on by itself once you have" was "kind of unhelpful"). Empty: the general line. */
    public String todo = "";
    public final List<Line> lines = new ArrayList<>();
    public final List<String> checks = new ArrayList<>();
    /** Signals the step waits for, each a list of alternatives (all lines must be seen, in any order). */
    public final List<List<String>> waits = new ArrayList<>();
    /** A practice step: the kinds of action it takes (any number of them, in any order), and the condition that ends it. */
    public final List<Free> free = new ArrayList<>();
    public String until = "none";
    /** (tests only) a way through a practice step. */
    public final List<String> solve = new ArrayList<>();
    public boolean isFree() { return !free.isEmpty(); }
    public boolean isRead() { return lines.isEmpty() && waits.isEmpty() && free.isEmpty(); }
  }
  public static final class Try {
    public String from = "here", say = "", goal = "none", success = "", point = "";
    /** The module window the try shows as it begins ("front", "about"...), as a step's "open:". */
    public String open = "";
    /** Team play: the seat the player holds in the try (null: the lesson's). */
    public String seat;
    /** The player's turns the try lasts (the other side plays its turns between them by the fixed, passive policy). */
    public int turns = 1;
    public final List<String> solve = new ArrayList<>(), hints = new ArrayList<>();
  }
  /** A lesson with no battlefield of its own: its coach stands beside the module's own windows. */
  public boolean inModule() { return "module".equals(where) || scenario.trim().isEmpty(); }

  public static Lesson parse(String text) {
    Lesson l = new Lesson(); Step st = null; Try tr = null; StringBuilder scen = null;
    for (String raw : text.split("\\r?\\n")) {
      if (scen != null) {
        if (raw.trim().equals("end")) { l.scenario = scen.toString(); scen = null; } else scen.append(raw.trim()).append('\n');
        continue;
      }
      String s = raw.trim();
      if (s.isEmpty() || s.startsWith("#")) continue;
      if (s.equals("scenario:")) { scen = new StringBuilder(); continue; }
      if (s.equals("step:")) { st = new Step(); l.steps.add(st); tr = null; continue; }
      if (s.equals("try:")) { tr = new Try(); l.tryIt = tr; st = null; continue; }
      int k = s.indexOf(':'); if (k < 0) continue;
      String key = s.substring(0, k).trim(), v = settings(s.substring(k + 1).trim());
      if (tr != null) {
        switch (key) {
          case "from": tr.from = v; break;
          case "say": tr.say = join(tr.say, v); break;
          case "goal": tr.goal = v; break;
          case "solve": tr.solve.add(v); break;
          case "hint": tr.hints.add(v); break;
          case "turns": tr.turns = Math.max(1, Integer.parseInt(v)); break;
          case "point": tr.point = v; break;
          case "open": tr.open = v; break;
          case "seat": tr.seat = v; break;
          case "success": tr.success = join(tr.success, v); break;
          default:
        }
        continue;
      }
      if (st != null) {
        switch (key) {
          case "say": st.say = join(st.say, v); break;
          case "light": st.light = v; break;
          case "done": st.done = join(st.done, v); break;
          case "todo": st.todo = join(st.todo, v); break;
          case "check": st.checks.add(v); break;
          case "point": st.point = v; break;
          case "open": st.open = v; break;
          case "keep": st.keep = v; break;
          case "seat": st.seat = v; break;
          case "free": { int w = v.indexOf(" when "); st.free.add(new Free(Arrays.asList((w < 0 ? v : v.substring(0, w)).trim().split("\\s+or\\s+")), w < 0 ? "" : v.substring(w + 6).trim())); break; }
          case "until": st.until = v; break;
          case "solve": st.solve.add(v); break;
          case "wait": st.waits.add(Arrays.asList(v.split("\\s+or\\s+"))); break;
          case "do": case "auto": {
            int n = 1; String p = v;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\s+x(\\d+)$").matcher(p);
            if (m.find()) { n = Integer.parseInt(m.group(1)); p = p.substring(0, m.start()); }
            st.lines.add(new Line(key.equals("auto"), Arrays.asList(p.trim().split("\\s+or\\s+")), n));
            break;
          }
          default:
        }
        continue;
      }
      switch (key) {
        case "lesson": l.id = v; break;
        case "course": l.course = v; break;
        case "title": l.title = v; break;
        case "rules": l.rules = v; break;
        case "seed": l.seed = Long.parseLong(v); break;
        case "player": l.player = v; break;
        case "options": l.options.addAll(Arrays.asList(v.split("\\s+"))); break;
        case "hand": { String[] w = v.split("\\s+"); l.hands.put(w[0], new ArrayList<>(Arrays.asList(w).subList(1, w.length))); break; }
        case "pre": l.pre.add(v); break;
        case "rack": l.rack = new ArrayList<>(Arrays.asList(v.split("\\s+"))); break;
        case "tactician": { String[] w = v.split("\\s+"); l.tacticians.put(w[0], new ArrayList<>(Arrays.asList(w).subList(1, w.length))); break; }
        case "where": l.where = v; break;
        case "seat": l.seat = v; break;
        default:
      }
    }
    return l;
  }
  /** {settings}: where this module's own settings are, by system: "Settings (Cmd+,)" in the module's menu on a Mac from
   *  macOS 13, "Preferences (Cmd+,)" before, "File › Preferences" elsewhere (Mark, 19 Dec 2026: "it is the module that
   *  determines the settings", not Vassal). */
  static String settings(String v) { return v.contains("{settings}") ? v.replace("{settings}", ccue.setup.Settings.where()) : v; }
  static String join(String a, String b) { return a.isEmpty() ? b : a + (cjk(a.charAt(a.length() - 1)) || cjk(b.isEmpty() ? ' ' : b.charAt(0)) ? "" : " ") + b; }
  /** Chinese and Japanese text has no spaces between sentences (the lessons' translations, Mark, 22 Dec 2026). */
  static boolean cjk(char c) { return (c >= '\u3000' && c <= '\u30ff') || (c >= '\u4e00' && c <= '\u9fff') || (c >= '\uff00' && c <= '\uffef'); }

  /** Does an action's text (fields joined by '|') match a pattern? '*' matches any one field, a field ending ":*" any
   *  field it begins (a Tactician card on any unit: "RESPOND|TAC:SUPERB_INFANTRY_TRAINING:*"); a trailing "|*" any rest. */
  public static boolean matches(String action, String pattern) {
    if (pattern.indexOf('|') < 0 && !pattern.equals("*")) return action.equals(pattern) || action.startsWith(pattern + "|");   // a bare type: any action of it
    String[] a = action.split("\\|", -1), p = pattern.split("\\|", -1);
    boolean rest = p.length > 0 && p[p.length - 1].equals("**");
    // an attack may add Combined Arms artillery (its ids after the target): an attack the step asks for still fits
    // with them (Mark, 13 Nov 2026: the bonus attack with the artillery ticked was refused)
    boolean arms = !rest && a.length > p.length && p.length >= 2 && (a[0].equals("ATTACK") || a[0].equals("BONUS_ATTACK")) && a[0].equals(p[0]);
    int n = rest ? p.length - 1 : p.length;
    if (rest || arms ? a.length < n : a.length != n) return false;
    for (int i = 0; i < n; i++) if (!p[i].equals("*") && !p[i].equals(a[i]) && !(p[i].endsWith(":*") && a[i].startsWith(p[i].substring(0, p[i].length() - 1)))) return false;   // "TAC:CARD:*": any unit
    return true;
  }

  /** Does a signal from the module fit a wait pattern (both already resolved to words)? Case, HTML, a trailing "…" or
   *  "..." and spacing are ignored; a pattern ending in '*' matches the start of the signal. */
  public static boolean signalMatches(String signal, String pattern) {
    String s = norm(signal), p = norm(pattern);
    if (p.endsWith("*")) return s.startsWith(p.substring(0, p.length() - 1).trim());
    return s.equals(p);
  }
  static String norm(String t) {
    if (t == null) return "";
    String x = t.replaceAll("<[^>]+>", "").replace('\u00a0', ' ').replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    while (x.endsWith("\u2026") || x.endsWith("...")) x = x.substring(0, x.length() - (x.endsWith("...") ? 3 : 1)).trim();
    return x;
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccue.engine.Side;
import ccue.tournament.*;
import java.nio.file.Path;
import java.util.*;

/**
 * The tournaments this module knows (core {@code ccue.tournament}, cc-ue-core docs/tournaments.md; Mark, 30 Dec 2026:
 * "you can add tournies into CCN there are two in progress. Keep them out of the alpha"): the approved schedules,
 * fetched at most once a day, else those the module was built with (ccnue/scenarios/tournaments.txt lists them; they
 * come with the scenarios from the private art repository). Where the player stands is core's ({@link Players});
 * this class keeps what needs Napoleonics' rules: scenario and side names, the settings a schedule may preset, and
 * the forum post at the end of a tournament game. Never started in the alpha or a Guest build. No Vassal here.
 */
public final class Tournaments {
  private Tournaments() {}
  static String version = "0";
  /** The game's side of the seam: scenario codes and names, side names, option keys. */
  public static final TournamentRules RULES = new TournamentRules() {
    public String game() { return "CCN"; }
    public String version() { return version; }
    public boolean hasScenario(String code) { return text(code) != null; }
    public String scenarioName(String code) { Scenario s = scenario(code); return s == null ? code : ScenarioBrowser.name(s); }
    public String sideName(String code, String side) { Scenario s = scenario(code); return s == null ? side : ScenarioBrowser.army(s, Side.valueOf(side)); }
    /** The settings a schedule may preset: the browser's tick boxes and the deck. */
    public boolean knowsOption(String key) { return KEYS.contains(key); }
  };
  /** Option keys a schedule may preset, each a tick box or a deck in the scenario browser. */
  static final List<String> KEYS = Arrays.asList("COMPETITIVE", "TOUCH_MOVE", Game.CONFIRM_ROLLS, "HIDDEN_HANDS", "GRAND_BATTERY", "GARRISON", "DECK:BASE", "DECK:GMT75", "DECK:GMT90");
  static String text(String code) { return code == null || code.isEmpty() ? null : Scenario.resource("ccnue/scenarios/" + code + ".txt"); }
  static Scenario scenario(String code) { String t = text(code); try { return t == null ? null : Scenario.parse(t); } catch (RuntimeException e) { return null; } }

  /** The tournaments and this player's place in them (core Players). */
  public static final Players P = new Players("CCN", RULES, "tournaments.txt", n -> Scenario.resource("ccnue/scenarios/" + n));
  static { P.userAgent = "CCNapoleonicsUltimate"; }
  /** Started (a full build, not the alpha or a Guest build): only then are tournaments shown at all. */
  static volatile boolean on;

  /** Called once at start (full builds only) with the module's version and a folder of its own. */
  public static void init(String moduleVersion, Path folder) { version = moduleVersion; P.init(folder); on = true; }
  /** Fetches the approved schedules if a day has passed (call off the event thread). */
  public static void refresh() { if (on) P.refresh(); }
  /** The schedules, or none when tournaments are not started in this build. */
  public static List<Schedule> schedules() { return on ? P.schedules() : Collections.<Schedule>emptyList(); }
  public static Schedule byId(String id) { for (Schedule s : schedules()) if (s.id.equals(id)) return s; return null; }

  /** The game's tournament schedule and option fields, or null for a game outside a tournament. */
  static Object[] of(Game g) {
    String[] f = g == null ? null : Schedule.fromOptions(g.options());
    Schedule s = f == null ? null : byId(f[0]);
    return s == null ? null : new Object[] { s, f };
  }
  /** "OT2026-R5-G1-Craterus-v-Mark-McG" for a tournament game's log, or null. */
  public static String logName(Game g) {
    Object[] o = of(g); if (o == null) return null;
    Schedule s = (Schedule) o[0]; String[] f = (String[]) o[1];
    Schedule.Pair p = s.pairOf(f); if (p == null) return null;
    Schedule.Round r = s.round(f[1]);
    for (Schedule.Slot sl : s.slots(r, p.a)) if (String.valueOf(sl.game).equals(f[2])) return TournamentText.logName(s, sl);
    return null;
  }
  /** The result as players post it on the forum, once the game is over; null before, or outside a tournament. */
  public static String forumPost(Game g) {
    Object[] o = of(g); if (o == null || g.phase() != Game.Phase.OVER) return null;
    Schedule s = (Schedule) o[0];
    int[] banners = { g.banners(Side.TOP), g.banners(Side.BOTTOM) };
    int[] lost = { blocksLost(g, Side.TOP), blocksLost(g, Side.BOTTOM) };
    Schedule.Result r = s.resultOf((String[]) o[1], banners, lost);
    return r == null ? null : TournamentText.forumPost(s, RULES, r);
  }
  /** Blocks lost (for ties): blocks taken by the enemy, from each unit's starting strength. */
  public static int blocksLost(Game g, Side sd) {
    int lost = 0;
    for (Piece p : g.pieces()) if (p.side == sd && !p.isLeader()) lost += Math.max(0, (p.startBlocks >= 0 ? p.startBlocks : p.maxBlocks()) - p.blocks);
    return lost;
  }
}

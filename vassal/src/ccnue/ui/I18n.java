// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccue.engine.Msg;
import ccue.engine.GameError;

import ccnue.engine.*;
import java.util.Locale;

/**
 * The UI's language. Every visible string goes through here: {@link #t} for UI text keys ("ui.…"),
 * {@link #r} for engine messages (log, prompts, dice), {@link #err} for rejected actions.
 * The host sets the language once at start-up (VASSAL: its own language preference; stand-alone: -Dccnue.lang
 * or the system locale).
 */
public final class I18n {
  private I18n() {}
  private static Text T = Text.of(System.getProperty("ccnue.lang", Locale.getDefault().getLanguage()));
  static { ccnue.engine.LessonGame.language = T.lang; }

  public static void setLanguage(String lang) { T = Text.of(lang); ccnue.engine.LessonGame.language = T.lang; }   // the lessons follow it
  public static String language() { return T.lang; }
  /** English text in use (the printed Army Reference Card notes are English). */
  public static boolean english() { return T.lang == null || T.lang.isEmpty() || T.lang.startsWith("en"); }
  public static Text text() { return T; }

  /** UI text for a key, with {0}… arguments (see Text for the template syntax). */
  public static boolean has(String key) { return T.has(key); }
  /**
   * CCN 5.2, v4 dice (Mark, 22 Nov 2026: "v4 mode for people who want the absolute minimum"): no dice count before the
   * dice are thrown. These texts name the count; each has a ".n" twin without it, used while {@link #noCounts} says so.
   */
  static final java.util.Set<String> COUNTED = new java.util.HashSet<>(java.util.Arrays.asList(
      "prompt.ackChange", "prompt.battleBack", "prompt.confirmAttack", "prompt.fireSummary", "prompt.meleeSummary", "prompt.respondAttack",
      "prompt.smokeBattleBack", "prompt.smokeFirstStrike", "prompt.squareFirst", "prompt.leaderCheck", "prompt.leaderCheckAlone",
      "ui.panel.attackComing", "ui.panel.fireAlone", "ui.panel.grandBatteryFire", "ui.panel.combatHint"));
  public static volatile java.util.function.BooleanSupplier noCounts = () -> false;
  /** The new look at the board game's pace (0.1.248): a counted text with a ".p" twin (it says how the roll is made) uses it. */
  public static volatile java.util.function.BooleanSupplier tablePace = () -> false;
  static String uncounted(String key) {
    if (key == null || !COUNTED.contains(key) || !noCounts.getAsBoolean()) return key;
    return tablePace.getAsBoolean() && T.has(key + ".p") ? key + ".p" : key + ".n";
  }
  public static String t(String key, Object... args) { key = uncounted(key); String s = settingsWord(T.t(key, args)); return brand == null || s == null ? s : brand.apply(s); }
  /** macOS 13 and later name the module's settings window Settings (its menu item reads Settings…), elsewhere Preferences:
   *  English texts follow the menu (Mark, 20 Dec 2026: player text names the module's settings as the player sees them). */
  static final boolean SETTINGS_MAC = settingsMac(System.getProperty("os.name"), System.getProperty("os.version"));
  static boolean settingsMac(String os, String ver) {
    if (os == null || !os.startsWith("Mac")) return false;
    try { return Integer.parseInt(String.valueOf(ver).split("\\.")[0]) >= 13; } catch (NumberFormatException e) { return false; }
  }
  static String settingsWord(String s) { return s != null && SETTINGS_MAC && "en".equals(T.lang) ? s.replace("Preferences", "Settings") : s; }
  /** The edition's own names in place of the UE build's (CCN 5.2, Mark 20 Nov 2026: "Do not use the terms ultimate
   *  edition"); null leaves the text as it is. */
  public static java.util.function.UnaryOperator<String> brand;
  /** An engine message rendered in this language with the game's names. */
  public static String r(Game g, Msg m) { if (m != null && !uncounted(m.key).equals(m.key)) m = new Msg(uncounted(m.key), m.args); return m == null ? "" : T.render(g, m); }
  /** The message of a rejected action in this language. */
  public static String err(Game g, Throwable ex) {
    if (ex instanceof GameError) return T.render(g, ((GameError) ex).msg);
    return ex.getMessage();
  }
  public static String piece(Game g, Piece p) { return T.piece(g, p); }
  public static String place(Game g, Board.Hex h) { return T.place(g, h); }
  public static String describe(Game g, Board.Hex h) { return T.describe(g, h); }
  public static String side(Game g, Side s) { return T.side(g, s); }
  /** An objective's banner value for the aids: "1", or "1 (British) / 2 (French)" where the sides differ (EPIC21). */
  public static Object worth(Game g, ccnue.engine.Scenario.Objective o) {
    if (o.sideWorth.isEmpty()) return o.worth;
    StringBuilder b = new StringBuilder();
    for (Side s : Side.values()) { if (o.side != null && o.side != s) continue; b.append(b.length() == 0 ? "" : " / ").append(o.worth(s)).append(" (").append(side(g, s)).append(')'); }
    return b.toString();
  }
  public static String card(Card c) { return T.card(c); }
  public static String tactician(ccnue.engine.Tactician t) { return T.tactician(t); }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

/**
 * How even a scenario plays, judged by the games played on commandsandcolors.net (the scenario catalogue's games and
 * top side's win %), for the scenario browser's Balance filter (Mark, 13 Dec 2026: "Balance in bands Indeterminate,
 * High (10%), medium (30%), low (the rest)"). High: each side wins 40-60% of the games; Medium: 20-80%; Low: one side
 * wins more than 80%. Indeterminate: fewer than {@link #MIN_GAMES} games (or none recorded). Mark chose 30 on 13 Dec 2026:
 * at 10 games a 50/50 scenario can show anywhere from 20% to 80% (95% margin about 31 points); at 30 the margin is about
 * 18 points.
 */
public final class Balance {
  private Balance() {}

  /** The fewest games played on commandsandcolors.net for a band to be given. */
  public static final int MIN_GAMES = 30;

  /** The bands, in the order the browser's filter lists them after "Any". */
  public enum Band { HIGH, MEDIUM, LOW, INDETERMINATE }

  /** The band of a scenario played {@code games} times whose top side won {@code topPct}% of them. */
  public static Band band(int games, int topPct) {
    if (games < MIN_GAMES || topPct < 0 || topPct > 100) return Band.INDETERMINATE;
    int off = Math.abs(topPct - 50);
    return off <= 10 ? Band.HIGH : off <= 30 ? Band.MEDIUM : Band.LOW;
  }

  /** The scenario's band from its catalogue entry (fields games and top %); Indeterminate when it has none. */
  public static Band of(Scenario s) {
    String[] c = s.catalogue();
    if (c == null) return Band.INDETERMINATE;
    return band(num(c[3]), num(c[4]));
  }

  static int num(String t) {
    try { return Integer.parseInt(t.trim()); } catch (RuntimeException e) { return -1; }
  }
}

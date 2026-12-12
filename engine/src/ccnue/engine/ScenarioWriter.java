// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Save scenario (Mark, 20 Nov 2026: "a save scenario feature ... before a game starts, saves without players"): the
 * battle as it now stands on the board, written back as scenario text that the scenario browser reads like any other.
 * Every line of the scenario played is kept (terrain, sides, rules, objectives) except its unit: and leader: lines,
 * which are written again from the pieces: where each now stands, its strength, and the flags it set up with. The
 * header names the new scenario and its designer; it is never official. No players, seats or game options are saved.
 */
public final class ScenarioWriter {
  private ScenarioWriter() { }

  /** Keys written again from the game: the header the player names, and the pieces. */
  private static boolean replaced(String key) {
    return key.equals("code") || key.equals("name") || key.equals("designer") || key.equals("official") || key.equals("collection")
        || key.equals("unit") || key.equals("leader");
  }
  private static String key(String line) {
    int k = line.indexOf(':'); if (k < 0) return "";
    String key = line.substring(0, k).trim().toLowerCase(Locale.ROOT);
    if (key.startsWith("since ") || key.startsWith("until ") || key.startsWith("old ")) return key(line.substring(k + 1).trim());   // a conditional unit: line goes with the pieces
    return key;
  }

  /**
   * The scenario text: header (code, name, designer, collection "My scenarios", not official), then the scenario's own
   * lines (pieces left out), then a unit: line for each unit still on the battlefield or in reserve and a leader: line
   * for each Leader.
   */
  public static String write(Game g, String code, String name, String designer) {
    Scenario s = g.scenario;
    StringBuilder b = new StringBuilder();
    b.append("code: ").append(clean(code)).append('\n');
    b.append("collection: ").append(COLLECTION).append('\n');
    b.append("name: ").append(clean(name)).append('\n');
    if (designer != null && !designer.trim().isEmpty()) b.append("designer: ").append(clean(designer)).append('\n');
    b.append("official: no\n");
    b.append("# Saved from ").append(clean(s.name)).append(s.code != null ? " (" + s.code + ")" : "").append('\n');
    for (String raw : s.source.split("\n")) {
      String line = raw.trim();
      if (!line.isEmpty() && !line.startsWith("#") && replaced(key(line))) continue;
      b.append(raw.replaceAll("\\s+$", "")).append('\n');
    }
    for (String l : pieceLines(g)) b.append(l).append('\n');
    return b.toString();
  }
  /** The collection the browser lists saved scenarios under. */
  public static final String COLLECTION = "My scenarios";

  /** unit: and leader: lines for the pieces as they stand (an eliminated piece is left out). */
  public static List<String> pieceLines(Game g) {
    Scenario s = g.scenario; List<String> units = new ArrayList<>(), leaders = new ArrayList<>();
    for (Piece p : g.pieces) {
      if (p.gone || p.exited) continue;
      String where = p.hex != null ? p.hex.toString() : p.reserve;
      if (where == null) continue;
      if (p.isLeader()) {
        leaders.add("leader: " + p.side + " " + p.nation + " " + p.name.replace(' ', '_') + " " + where);
        continue;
      }
      List<String> flags = new ArrayList<>();   // the flags it set up with, read back from the piece (Game.unitFlags)
      if (p.conscript) flags.add("conscript");
      if (p.noInfBonus) flags.add("nomeleebonus");
      if (p.conscriptMarker) flags.add("conscriptmarker");
      if (p.retreat2) flags.add("retreat2");
      else if (g.retreat2If.containsKey(p.id)) flags.add("retreat2=" + g.retreat2If.get(p.id));
      if (p.ignore1) flags.add("ignore1");
      else if (g.ignore1If.containsKey(p.id)) flags.add("ignore1=" + g.ignore1If.get(p.id));
      if (g.squareAtStart.contains(p.id)) flags.add("square");
      if (p.noBanner) flags.add("nobanner");
      flags.addAll(p.sr);
      if (p.blocks != p.type.blocks) flags.add("blocks=" + p.blocks);
      String code = p.type.code;
      units.add("unit: " + p.side + " " + p.nation + " " + code + " " + where + (flags.isEmpty() ? "" : " " + String.join(" ", flags)));
    }
    units.addAll(leaders);
    return units;
  }

  /** A scenario code for a saved scenario: "U" and the date and time, unique enough for one player's folder. */
  public static String newCode(java.time.LocalDateTime t) {
    return String.format(Locale.ROOT, "U%04d%02d%02d%02d%02d%02d", t.getYear(), t.getMonthValue(), t.getDayOfMonth(), t.getHour(), t.getMinute(), t.getSecond());
  }
  private static String clean(String x) { return x == null ? "" : x.replace('\n', ' ').replace('\r', ' ').trim(); }
}

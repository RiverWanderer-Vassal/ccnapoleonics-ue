// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.Types;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * Player-aid pages drawn from the module's own data, in the UI language (the 2026 aids' content and layout):
 * Ranged Fire and Melee Tables, the Terrain Tile Effects Chart, and a National Unit Reference Card per nation.
 * Output is plain HTML 3.2 (Swing's renderer; also usable by a web front end).
 */
public final class ReferencePages {
  private ReferencePages() {}
  static String t(String k, Object... a) { return I18n.t(k, a); }

  static final String HEAD = "<html><body style='font-family:serif; background:#fbf7ec; margin:10px'>";
  static String title(String s) { return "<h2 style='margin:2px 0 6px 0'>" + s + "</h2>"; }

  // ------------------------------------------------------------------ combat tables

  /** Die-face columns: Inf, Cav, Art, Sabre, Flag. */
  static final String[] FACES = { "INFANTRY", "CAVALRY", "ARTILLERY", "SABRE", "FLAG" };
  static final String[] FACE_BG = { "#3fa9e0", "#f2d21b", "#d6262b", "#111111", "#111111" };

  public static String combatTables() {
    StringBuilder sb = new StringBuilder(HEAD).append(title(t("aid.combat.title")));
    String hit = t("aid.combat.hit"), ret = t("aid.combat.retreat"), check = "<i>" + t("aid.combat.leaderCheck") + "*</i>", no = "–";
    String[] rows = { "aid.combat.inf", "aid.combat.cav", "aid.combat.art", "aid.combat.loneLeader", "aid.combat.leaderWithUnit" };
    String n = "";
    String[][] ranged = {
        { hit, no, no, no, ret + " <i>" + t("aid.note", 2) + "</i>" },
        { no, hit + " <i>" + t("aid.note", 3) + "</i>", no, no, ret + " <i>" + t("aid.note", 2) + "</i>" },
        { no, no, hit, no, ret + " <i>" + t("aid.note", 2) + "</i>" },
        { no, no, no, t("aid.combat.twoSabres") + " <i>" + t("aid.note", 9) + "</i>", no },
        { check, check, check, no, no } };
    String[][] melee = {
        { hit, no, no, hit + " <i>" + t("aid.note", 5) + "</i>", ret + " <i>" + t("aid.notes", "2, 4") + "</i>" },
        { no, hit, no, hit + " <i>" + t("aid.notes", "5, 8") + "</i>", ret + " <i>" + t("aid.notes", "2, 4, 8") + "</i>" },
        { no, no, hit, hit + " <i>" + t("aid.note", 5) + "</i>", ret + " <i>" + t("aid.notes", "2, 4") + "</i>" },
        { no, no, no, hit + " <i>" + t("aid.note", 5) + "</i>", "<i>" + t("aid.note", 4) + "</i>" },
        { check, check, check, check, ret + " <i>" + t("aid.notes", "4, 7") + "</i>" } };
    sb.append("<h3>").append(t("aid.combat.ranged")).append("</h3>").append(table(rows, ranged));
    sb.append("<h3>").append(t("aid.combat.melee")).append("</h3>").append(table(rows, melee));
    sb.append("<p style='font-size:smaller'>");
    for (int i = 1; i <= 9; i++) sb.append("<b>").append(t("aid.note", i)).append(":</b> ").append(t("aid.combat.note" + i)).append("<br>");
    sb.append("* ").append(t("aid.combat.checkNote")).append("</p></body></html>");
    return sb.toString();
  }
  static String table(String[] rows, String[][] cells) {
    StringBuilder sb = new StringBuilder("<table border=1 cellspacing=0 cellpadding=4 width='100%'><tr><th bgcolor='#efe3c4'>")
        .append(t("aid.combat.dieRoll")).append(" →<br>").append(t("aid.combat.target")).append(" ↓</th>");
    for (int i = 0; i < FACES.length; i++) sb.append("<th bgcolor='").append(FACE_BG[i]).append("'><font color='").append(i == 1 ? "#000000" : "#ffffff").append("'>").append(t("face." + FACES[i])).append("</font></th>");
    sb.append("</tr>");
    String[] rowBg = { "#3fa9e0", "#f2d21b", "#d6262b", "#d9c6a0", "#d9c6a0" };
    for (int r = 0; r < rows.length; r++) {
      sb.append("<tr><td bgcolor='").append(rowBg[r]).append("' align=center>").append(t(rows[r])).append(r == 3 ? " <i>" + t("aid.note", 6) + "</i>" : "").append("</td>");
      for (String c : cells[r]) sb.append("<td align=center bgcolor='#fbf3dc'>").append(c).append("</td>");
      sb.append("</tr>");
    }
    return sb.append("</table>").toString();
  }

  // ------------------------------------------------------------------ terrain chart

  /** Terrain rows of the 2026 Terrain Tile Effects Chart used by the module: key, move, battle into/out per arm, LOS, square, morale. */
  static final String[][] TERRAIN = {
      // key, move(into), battle into inf/cav/art, battle out inf/cav/art, blocks LOS, square, morale
      { "CLEAR", "none", "0", "0", "0", "", "", "", "no", "yes", "–" },
      { "FOREST", "stop1", "–1", "–2", "–1", "0", "–2", "–1", "yes", "yes", "–" },
      { "HILL", "none", "–1 ↑ · 0 ↓ · –1ᴿ ⇄", "–1 ↑ · –1 ↓ · 0 ⇄", "0", "", "", "", "yes2", "yes", "–" },
      { "RUGGED_HILL", "prohibited", "NA", "NA", "NA", "", "", "", "yes", "–", "–" },
      { "SAND_QUARRY", "stop8", "–1ᴿ", "–2⁵", "–1", "0", "–2⁵", "NA", "no", "yes", "–" },
      { "RIVER", "prohibited", "NA", "NA", "NA", "", "", "", "no", "–", "–" },
      { "FORDABLE_RIVER", "stop", "–1ᴹ", "–1", "–1ᴹ", "–1", "–1", "–1", "no", "yes", "–" },
      { "BRIDGE", "cancels", "0", "0", "0", "", "", "", "no", "yes", "–" },
      { "TOWN", "stop4", "–2", "–3⁵", "–1", "0", "–3⁵", "–1", "yes", "no", "–" },
      { "WINDMILL", "stop4", "–2", "–3⁵", "–1", "0", "–3⁵", "–1", "yes", "no", "–" },
      { "CHURCH", "stop4", "–2", "–3⁵", "–1", "0", "–3⁵", "–1", "yes", "no", "1" },
      { "MARSH", "stop6", "–1ᴹ", "–1", "–1ᴹ", "–1", "–1", "NA", "no", "no", "–" },
      { "FORD", "fordStop", "0", "0", "0", "", "", "", "no", "yes", "–" },
      { "ORCHARD", "none", "–1", "–1", "–1", "0", "–1", "–1", "yes", "yes", "–" },
      { "WALLED_FARM", "stop4", "–2", "–3⁵", "–1", "0", "–3⁵", "–1", "yes", "no", "1" },
      { "CASTLE", "stop4", "–2", "–3⁵", "–1", "0", "–3⁵", "–1", "yes", "no", "2" },
      { "WALLED_GARDEN", "stop1", "–1", "–2", "–1", "0", "–2", "–1", "yes", "yes", "1" },
      { "LAKE", "prohibited", "NA", "NA", "NA", "", "", "", "no", "–", "–" },
      { "FROZEN_LAKE", "stop", "–1ᴹ", "–1", "–1ᴹ", "–1", "–1", "–1", "no", "no", "–" },
  };

  public static String terrainChart() {
    StringBuilder sb = new StringBuilder(HEAD).append(title(t("aid.terrain.title")));
    sb.append("<p style='font-size:smaller'>").append(t("aid.terrain.intro")).append("</p>");
    sb.append("<table border=1 cellspacing=0 cellpadding=3 width='100%'><tr bgcolor='#f5cf96'><th>").append(t("aid.terrain.tile"))
        .append("</th><th>").append(t("aid.terrain.move")).append("</th><th></th><th bgcolor='#3fa9e0'>").append(t("face.INFANTRY"))
        .append("</th><th bgcolor='#f2d21b'>").append(t("face.CAVALRY")).append("</th><th bgcolor='#d6262b'><font color='#ffffff'>").append(t("face.ARTILLERY"))
        .append("</font></th><th>").append(t("aid.terrain.los")).append("</th><th>").append(t("aid.terrain.square")).append("</th></tr>");
    for (String[] r : TERRAIN) {
      boolean two = !r[5].isEmpty();
      String mv = t("aid.terrain.mv." + r[1]);
      sb.append("<tr><td rowspan=").append(two ? 2 : 1).append("><b>").append(t("terrain." + r[0])).append("</b></td><td rowspan=").append(two ? 2 : 1).append(">").append(mv)
          .append("</td><td>").append(two ? t("aid.terrain.into") : "").append("</td><td align=center>").append(r[2]).append("</td><td align=center>").append(r[3])
          .append("</td><td align=center>").append(r[4]).append("</td><td rowspan=").append(two ? 2 : 1).append(" align=center").append(r[8].startsWith("yes") ? " bgcolor='#f6d3d3'" : "")
          .append(">").append(t("aid.yesno." + r[8].replaceAll("\\d", ""))).append(r[8].endsWith("2") ? "²" : "").append("</td><td rowspan=").append(two ? 2 : 1)
          .append(" align=center").append(r[9].equals("yes") ? " bgcolor='#cfe6f6'" : "").append(">").append(r[9].equals("–") ? "–" : t("aid.yesno." + r[9])).append("</td></tr>");
      if (two) sb.append("<tr><td>").append(t("aid.terrain.out")).append("</td><td align=center>").append(r[5]).append("</td><td align=center>").append(r[6]).append("</td><td align=center>").append(r[7]).append("</td></tr>");
    }
    sb.append("</table><p style='font-size:smaller'>");
    for (int i : new int[] { 1, 2, 3, 4, 5, 7, 8 }) sb.append(i).append(" = ").append(t("aid.terrain.note" + i)).append("<br>");
    return sb.append("</p></body></html>").toString();
  }

  // ------------------------------------------------------------------ national unit reference cards

  public static String unitCard(Nation n) {
    java.awt.Color cc = BoardCanvas.forText(BoardCanvas.nationColor(n)); String col = String.format("#%06x", cc.getRGB() & 0xffffff);
    StringBuilder sb = new StringBuilder(HEAD).append(title(t("aid.arc.title", I18n.text().nation(n))));
    sb.append("<table border=1 cellspacing=0 cellpadding=3 width='100%'><tr style='color:white' bgcolor='").append(col).append("'><th>")
        .append(t("aid.arc.unit")).append("</th><th>").append(t("aid.arc.blocks")).append("</th><th>").append(t("ui.board.aid.colMove"))
        .append("</th><th>").append(t("ui.board.aid.colIgnore")).append("</th><th>").append(t("ui.board.aid.colRange"))
        .append("</th><th>").append(t("ui.board.aid.colFireStanding")).append("</th><th>").append(t("ui.board.aid.colFireMoving"))
        .append("</th><th>").append(t("ui.board.aid.colMelee")).append("</th><th>").append(t("aid.arc.notes")).append("</th></tr>");
    for (UnitType u : Types.allTypes()) {
      if (u.nation != n) continue;
      String[] c = cells(u, u.blocks);
      sb.append("<tr><td><b>").append(I18n.text().unitType(u)).append("</b></td><td align=center>").append(u.blocks).append("</td>");
      for (String x : c) sb.append("<td align=center>").append(x).append("</td>");
      sb.append("</tr>");
    }
    return sb.append("</table></body></html>").toString();
  }

  /** Move, ignore flags, range, fire standing, fire moving, melee, notes — same wording as the in-game unit aid. */
  static String[] cells(UnitType t, int blocks) {
    String move = t.arm == Arm.CAVALRY ? I18n.t("ui.board.aid.moveCav", t.move) : t.moveBattle < t.move ? (t.moveBattle == 0 ? I18n.t("ui.board.aid.moveNB", t.move == 1 ? "1" : "1–" + t.move) : t.moveBattle + "<br>" + I18n.t("ui.board.aid.moveNB", t.move)) : String.valueOf(t.move);
    String ign = t.mayIgnore == 0 ? "–" : I18n.t("ui.board.aid.ignoreFlags", t.mayIgnore);
    String range = t.range == 0 ? "–" : String.valueOf(t.range);
    String stand, moving, melee;
    if (t.arm == Arm.ARTILLERY) {
      StringBuilder sb = new StringBuilder();
      for (int r = 1; r <= t.range; r++) sb.append(r == 1 ? "" : "·").append(Types.artilleryDice(t, blocks, r, false));
      stand = sb.toString();
      moving = t.is(Trait.FOOT_ART) ? I18n.t("ui.board.aid.fireNone") : I18n.t("ui.board.aid.fireAsStanding");
      melee = String.valueOf(Types.artilleryDice(t, blocks, 1, false) + t.melee);
    } else if (t.arm == Arm.CAVALRY) {
      stand = "–"; moving = "–"; melee = I18n.t("ui.board.aid.perBlock") + (t.melee > 0 ? " <b>+" + t.melee + "</b>" : "");
    } else {
      stand = I18n.t("ui.board.aid.perBlock") + (t.rangedStanding > 0 ? " <b>+" + t.rangedStanding + "</b>" : "");
      moving = I18n.t(t.roundsDownMoving() || (t == Types.type(Types.Nation.RUSSIAN, "MI", java.util.Collections.<String>emptyList())) ? "ui.board.aid.halfPerBlockDown" : "ui.board.aid.halfPerBlockUp") + (t.rangedMoving > 0 ? " <b>+" + t.rangedMoving + "</b>" : "");
      melee = I18n.t("ui.board.aid.perBlock") + (t.melee > 0 ? " <b>+" + t.melee + "</b>" : "") + (t.meleeVsInf > 0 ? " " + I18n.t("ui.board.aid.plusVsInf", t.meleeVsInf) : "");
    }
    List<String> notes = new ArrayList<>();
    {   // the card's retreat: 1, 2 or 3 hexes a flag, or one for the first flag and more for each other (Mark's shakedown, 10 Nov 2026: 2-hex units read 1)
      int per = t.retreatPerFlag(), first = t.retreatHexes(1);
      notes.add(first != per ? I18n.t("ui.board.aid.retreatFirst", first, per) : per == 1 ? I18n.t("ui.board.aid.retreat1") : per == 3 ? I18n.t("ui.board.aid.retreat3") : I18n.t("ui.board.aid.retreatN", per));
    }
    if (!t.sabreHits()) notes.add(I18n.t("ui.board.aid.noSabre"));
    if (t.is(Trait.CUIRASSIER)) notes.add(I18n.t("ui.board.aid.cuirassier"));
    if (t.is(Trait.LANCER)) notes.add(I18n.t("ui.board.aid.lancer"));
    if (t.is(Trait.FOOT_ART)) notes.add(I18n.t("ui.board.aid.footArt"));
    if (t.is(Trait.HORSE_ART)) notes.add(I18n.t("ui.board.aid.horseArt"));
    if (t.is(Trait.ROCKET)) for (String cn : ccnue.engine.Scenario.arcNotes(t.nation, t.code)) {   // the Army Reference Card's own notes (Mark, 10 Nov 2026)
      String k = "arc." + cn.replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
      notes.add(I18n.has(k) ? I18n.t(k) : cn);
    }
    return new String[] { move, ign, range, stand, moving, melee, String.join("<br>", notes) };
  }
}

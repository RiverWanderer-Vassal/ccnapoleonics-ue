// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.engine.Side;

import ccnue.engine.*;
import ccnue.engine.Board.*;
import ccnue.engine.Types.*;
import java.util.*;

/**
 * The compact unit and terrain player aid shown on hover and on the unit's badge: in the spirit of the printed Army
 * Reference Cards and the v4 module's "hints" — a coloured name band with the unit's blocks, then one row giving the
 * actual dice this unit rolls now (ranged standing and moving, melee), its movement, flags it may ignore and how far
 * it retreats per flag, followed by its special features. Terrain gets a matching one-line summary.
 */
public final class MiniAid {
  private MiniAid() {}

  static final String INF = "#3fa9e0", CAV = "#f2d21b", ART = "#d6262b";
  static String armColour(Arm a) { return a == Arm.CAVALRY ? CAV : a == Arm.ARTILLERY ? ART : INF; }
  static String plus(int base, int bonus) {
    return bonus > 0 ? (base + bonus) + "<font color='#2a7a2a' size=2><sup>+" + bonus + "</sup></font>" : String.valueOf(base + bonus);
  }
  /** Marks the die icon at the head of a note (split into its own cell when the notes are laid out). */
  static final String ICON = "\u0001";
  /** Marks where a terrain's notes begin (Magnifier puts them in a full-width row; elsewhere it is simply removed). */
  static final String NOTES = "<!--notes-->";
  /** Around the objective lines, which the hover card places beside the place's name when there is room (Mark, 4 Nov 2026). */
  static final String OBJ = "<!--obj-->", OBJ_END = "<!--/obj-->";
  static final String DICE = "<!--dice-->", DICE_END = "<!--/dice-->", SLOT = "<!--slot-->";
  /** A heading over two columns, or one that spans the heading's two rows (the Ranged Fire Dice heading, as on the cards). */
  static String th(String s, String span) { return "<td bgcolor='#d9d9d9' align=center valign=middle " + span + "><i>" + s + "</i></td>"; }
  static String th(String s) { return "<td bgcolor='#d9d9d9' align=center valign=middle><i>" + s + "</i></td>"; }   // stats tables a size up (Mark, 4 Nov 2026)
  /** A main number, the size of the dice cells' numbers (Mark, 11 Nov 2026); a move with NB or two lines stays a size down. */
  static String td(String s) { return "<td align=center valign=middle><font size=" + (s.contains("NB") || s.contains("<br>") || s.length() > 4 ? 4 : 5) + "><b>" + s + "</b></font></td>"; }

  /** Name band, blocks, and the dice row for the unit as it stands now (before terrain, cards and Leaders). */
  public static String unit(Game gm, Piece u) { return unit(gm, u, true); }
  /** squares: false when the blocks are drawn beside the unit label instead (the hover card). */
  public static String unit(Game gm, Piece u, boolean squares) {
    UnitType t = u.type;
    StringBuilder sb = new StringBuilder();
    String col = armColour(t.arm);
    sb.append("<table cellspacing=0 cellpadding=2 border=0><tr><td bgcolor='").append(col).append("' nowrap><b>")
      .append(t.arm == Arm.ARTILLERY ? "<font color='white'>" : "<font color='black'>").append(BoardCanvas.summaryName(gm, u)).append("</font></b></td>");   // no "unit" in the title (Mark, 4 Nov 2026)
    // the unit's own strength: a Russian unit not at paper strength shows 3 blocks, not 3 and an empty fourth (Czarnowo, 17 Nov 2026)
    if (squares) sb.append("<td nowrap>&nbsp;<font size=4>").append(Blocks.html(u.nation, u.blocks, Math.max(u.blocks, u.startBlocks > 0 ? u.startBlocks : t.deployBlocks()))).append("</font></td>");   // the army's block colour, as on its card
    sb.append("</tr></table>");
    // in square (not a Battalion Mass): the table gives the square's own values and the notes its rules, and the square
    // counter shows under the unit's label (Mark, 1 Dec 2026: "you don't need to say 'in square (max 1 die)'. you can just
    // adjust all the stats below ... and notes too"); a unit with no label (the strength badge) still says it in words
    boolean sq = u.inSquare() && !(u.squareSlot >= 100 && u.squareSlot < 200) && t.arm == Arm.INFANTRY;
    if (u.inSquare() && (!sq || squares)) sb.append("<div>").append(I18n.t("ui.board.aid.inSquare")).append("</div>");

    // dice the unit rolls now
    String move = t.arm == Arm.CAVALRY ? "1–" + t.move : t.moveBattle < t.move ? (t.moveBattle == 0 ? I18n.t("ui.board.aid.moveNB", t.move == 1 ? "1" : "1–" + t.move) : t.moveBattle + "<br>" + I18n.t("ui.board.aid.moveNB", t.move)) : String.valueOf(t.move);
    if (t.is(Trait.FOOT_ART) || (t.is(Trait.HORSE_ART) && u.blocks == 1)) move = I18n.t("ui.board.aid.moveNB", t.move);
    String ign = t.mayIgnore == 0 ? "–" : null;   // a flag ignored: the cards' "1 Flag" over its crossed-out flag (ignoreCell)
    String ret = String.valueOf(u.conscript || u.retreat2 ? 2 : t.retreatPerFlag());   // hexes per flag: the heading says "/flag" (Mark, 11 Nov 2026)   // a scenario's 2-hex retreat too (retreat2)
    if (sq) move = "–";   // a square may not move (it may be ordered to battle); a dash, as moving fire (Mark, 1 Dec 2026)
    sb.append("<table cellspacing=1 cellpadding=3 border=0><tr>").append(th(I18n.t("ui.board.aid.colMove"))).append(th(I18n.t("ui.board.aid.colIgnore")))
      .append(th(I18n.t(sq ? "ui.aid.colHitsFlag" : "ui.aid.colRetreatFlag")));   // a square cannot retreat: a block for each retreat hex
    if (t.is(Trait.GARRISON)) {
      // a Garrison as the rule has it (Grand Battles rule book p.6; Mark, 11 Nov 2026: "can't ignore flags for example"):
      // no move, no flag ignored, eliminated by a flag; 1 die, standing only
      sb.append(th(I18n.t("ui.board.aid.colRange"))).append(th(I18n.t("ui.board.aid.colFireStanding"))).append(th(I18n.t("ui.board.aid.colMeleeDice")))
        .append("</tr><tr>").append(td("0")).append(td("–")).append(td(I18n.t("ui.aid.gar.eliminated"))).append(td(String.valueOf(t.range)))
        .append(td("1")).append(td("1")).append("</tr></table>");
      sb.append("<table cellpadding=1 cellspacing=0 border=0>");
      for (String k : new String[] { "dice", "move", "flag", "nat", "vb", "enter" }) sb.append("<tr><td colspan=2 valign=middle>").append(I18n.t("ui.aid.gar." + k)).append("</td></tr>");
      sb.append("</table>");
      return sb.toString();
    }
    if (t.arm == Arm.ARTILLERY) {
      // range 1 is the melee (and battle back) value: one column, labelled as such
      for (int r = 1; r <= t.range; r++) sb.append(th(String.valueOf(r)));   // the ranges as fixed columns, 1 (melee) included (Mark, 11 Nov 2026)
      sb.append("</tr><tr>").append(td(move)).append(ign == null ? ignoreCell(t.mayIgnore) : td(ign)).append(td(ret));
      // the dice as the unit stands now (Mark, 11 Nov 2026): after moving, Horse Artillery has no range 4, and a unit that may
      // not battle after moving (Foot Artillery, 1-block Horse Artillery) or may not battle this turn shows none
      boolean moved = u.moved > 0, none = u.noBattle || (moved && (t.is(Trait.FOOT_ART) || (t.is(Trait.HORSE_ART) && u.blocks == 1)));
      for (int r = 1; r <= t.range; r++) { int d = none ? 0 : Types.artilleryDice(t, u.blocks, r, moved) + (r == 1 ? t.melee : 0); sb.append(td(d > 0 ? String.valueOf(d) : "–")); }
    } else if (t.arm == Arm.CAVALRY) {
      sb.append(th(I18n.t("ui.board.aid.colMeleeDice"))).append("</tr><tr>").append(td(move)).append(ign == null ? ignoreCell(t.mayIgnore) : td(ign)).append(td(ret)).append(meleeCell(u, t));
    } else {
      int half = ccnue.engine.Combat.roundsDown(gm, t) ? u.blocks / 2 : (u.blocks + 1) / 2;
      // as on the Army Reference Cards (Mark, 11 Nov 2026): "Ranged Fire Dice" over Standing and Moving, the other headings over both rows
      String head = sb.substring(sb.lastIndexOf("<table cellspacing=1"));
      sb.setLength(sb.length() - head.length());
      sb.append(head.replace("bgcolor='#d9d9d9' align=center valign=middle>", "bgcolor='#d9d9d9' align=center valign=middle rowspan=2>"));
      sb.append(th(I18n.t("ui.board.aid.colRange"), "rowspan=2")).append(th(I18n.t("ui.board.aid.colRangedFire"), "colspan=2")).append(th(I18n.t("ui.board.aid.colMeleeDice"), "rowspan=2"))
        .append("</tr><tr>").append(th(I18n.t("ui.board.aid.colStanding"))).append(th(I18n.t("ui.board.aid.colMoving")))
        .append("</tr><tr>").append(td(move)).append(ign == null ? ignoreCell(t.mayIgnore) : td(ign)).append(td(ret)).append(td(String.valueOf(t.range)))
        .append(sq ? td("1") : modCell(u.blocks + t.rangedStanding, t.rangedStanding, null)).append(sq ? td("–") : modCell(Math.max(0, half + t.rangedMoving), t.rangedMoving, null))
        .append(sq ? td("1") : meleeCell(u, t));   // a square: at most 1 die, and it does not move
    }
    sb.append("</tr></table>");

    List<String> notes = new ArrayList<>();
    if (sq) {   // the square's rules in place of the unit's own: its dice, move and forest notes do not apply in square
      for (String k : new String[] { "move", "dice", "flags", "bounce", "ground", "out" }) notes.add(I18n.t("ui.aid.sq." + k));
    }
    else {
    if (t.arm == Arm.INFANTRY) notes.add(I18n.t(ccnue.engine.Combat.roundsDown(gm, t) ? "ui.aid.halfDown" : "ui.aid.halfUp"));
    if (t.arm == Arm.ARTILLERY && !t.is(Trait.ROCKET)) { if (t.is(Trait.FOOT_ART)) notes.add(I18n.t("ui.board.aid.footArt")); }   // Horse Artillery: the card's own "Single block unit may not battle if moved" says it   // no "after moving 1 hex" sentence: the dice row shows the values as the unit stands (Mark, 11 Nov 2026)
    // the Army Reference Card's own notes (translated; English as printed), with the card's icons; our short notes otherwise
    String[] card = Scenario.arcNotes(u.nation, t.code);
    boolean lateWar = t != ccnue.engine.Types.type(u.nation, t.code);   // a Late War unit (option or trained, NC01, NC02): the Spanish card's moving penalties do not apply
    if (lateWar && u.nation == ccnue.engine.Types.Nation.SPANISH) notes.add(I18n.t("ui.aid.trained"));
    for (String cn : card) {
      if (lateWar && cn.contains("if moving")) continue;
      if (cn.toLowerCase(Locale.ROOT).contains("conscripts note")) { if (u.conscript) notes.add(I18n.t("ui.aid.conscripts")); continue; }
      if (u.noMeleeVsInf() && cn.contains("against infantry")) { if (!u.conscript) notes.add(I18n.t("ui.aid.noInfBonus")); continue; }   // Conscripts (and a scenario's nomeleebonus units) lose the extra die against infantry
      if (cn.contains("[") || cn.toLowerCase(Locale.ROOT).contains("note below")) continue;   // the card's pointers to its own icons and footnotes
      String k = "arc." + cn.replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
      String txt = I18n.has(k) ? I18n.t(k) : cn;
      if (t.arm == Arm.ARTILLERY && notes.size() > 0 && txt.replace(".", "").replace("。", "").equalsIgnoreCase(notes.get(0).replace(".", "").replace("。", ""))) continue;
      notes.add(((cn.contains(" die") || cn.contains(" dice")) && !t.is(Trait.ROCKET) ? ICON + AidIcons.die() + ICON : "") + txt.replace("–", "−"));
    }
    if (card.length == 0) {
      if (!t.sabreHits()) notes.add(I18n.t("ui.board.aid.noSabre"));
      if (t.is(Trait.CUIRASSIER)) { notes.add(I18n.t("ui.board.aid.cuirassier")); notes.add(I18n.t("ui.aid.noLancerReroll")); }
      if (t.is(Trait.LANCER)) notes.add(I18n.t("ui.board.aid.lancer"));
    }
    if (t.is(Trait.LIGHT_INF)) notes.add(I18n.t("ui.aid.lightForest"));
    if (u.elanBonus) notes.add(I18n.t("ui.board.aid.elan"));
    }
    if (u.tac != null) notes.add(ICON + AidIcons.die() + ICON + I18n.t("ui.aid.tacOn", I18n.t("tac." + u.tac.name())));   // the card played on it this turn (Mark, 10 Nov 2026: shown in the popup; no other this turn)
    Piece l = gm.leaderAt(u.hex);
    if (l != null && l.side == u.side) notes.add(I18n.t("ui.board.aid.leaderAttached", I18n.piece(gm, l)));
    // a scenario's ignore-a-flag hex (Mark, 10 Nov 2026: B006's Fortress of Almeida belongs in the aid)
    if (u.hex != null && (gm.scenario.ignoreFlagBoth.contains(u.hex) || gm.scenario.ignoreFlagHexes.get(u.hex) == u.side)) {
      String nm = gm.board.label(u.hex); if (nm == null || nm.isEmpty()) nm = gm.board.feature(u.hex);
      if (nm != null && !nm.isEmpty()) nm = I18n.text().scenarioText(gm, "label." + u.hex, nm);
      notes.add(I18n.t("ui.board.aid.placeFlag", nm == null || nm.isEmpty() ? I18n.t("terrain." + gm.board.tile(u.hex).name()) : nm));
    }
    // the notes at the stats' size (Mark, 4 Nov 2026); a note with the die icon puts the icon in a cell of its own, with
    // the text centred on it and room above and below, so the lines do not crowd one another
    sb.append("<table cellpadding=1 cellspacing=0 border=0>");
    for (String nt : notes) {
      if (nt.startsWith(ICON)) { int e = nt.indexOf(ICON, ICON.length()); sb.append("<tr><td valign=middle width=16 nowrap>").append(nt, ICON.length(), e).append("</td><td valign=middle width=\"100%\">").append(nt.substring(e + ICON.length())).append("</td></tr>"); }
      else sb.append("<tr><td colspan=2 valign=middle>").append(nt).append("</td></tr>");
    }
    sb.append("<tr><td colspan=2><font size=2><i>").append(I18n.t("ui.aid.beforeTerrain")).append("</i></font></td></tr></table>");
    return sb.toString();
  }

  /** The flags a unit may ignore, as Expansion #7's cards print them: "2 Flags" above that many crossed-out flags. */
  static String ignoreCell(int n) {
    return "<td align=center valign=middle nowrap><font size=2><b>" + I18n.t("ui.aid.flagsN", n) + "</b></font><br>" + AidIcons.flags(n) + "</td>";
  }
  /**
   * A dice cell as on the Army Reference Cards: the dice rolled, and any modifier already counted in shown beside it
   * with the battle-die icon in an orange cell ("+1", "−1").
   */
  static String modCell(int dice, int mod, String suffix) {
    if (mod == 0) return td(String.valueOf(dice));
    return modTd(dice, incl(AidIcons.bigMod(mod, suffix)));
  }
  /** An orange dice cell: the dice, and beside them the modifier(s) centred on the number (Mark, 4 Nov 2026: the die icon
   *  and its small text sat low, on the big number's baseline). */
  static String modTd(int dice, String mods) {
    // Mark, 11 Nov 2026 (layout D): the number centred on top, the larger die and "+1" under it, then a small "incl."
    return "<td align=center valign=top bgcolor='" + AidIcons.MOD_BG + "' nowrap><font size=5><b>" + dice + "</b></font><br>" + mods + "</td>";
  }
  /** A modifier already counted in the dice shown: "(incl. ⚀+1)", so nobody adds it again. Conditional ones stay as "+1 vs Inf". */
  /** A conditional modifier ("+1 vs Inf"), the size of the counted-in ones such as the Light Infantry's "(incl. +1)". */
  static String cond(String mod) { return mod; }
  static String incl(String mod) { return I18n.t("ui.board.aid.inclBelow", mod); }
  /** Melee: blocks plus the unit's bonus; a penalty for having moved (Spanish and others) and a bonus against infantry. */
  static String meleeCell(Piece u, UnitType t) {
    int base = u.blocks + t.melee;
    List<String> extra = new ArrayList<>();
    // as on the card: the dice (bonus included) and the modifiers beside them, with the battle-die icon (a learning aid)
    if (t.melee != 0) extra.add(incl(AidIcons.bigMod(t.melee, null)));   // already counted in the dice shown (Mark: say so plainly)
    if (t.meleeVsInf != 0 && !u.noMeleeVsInf()) extra.add(cond(AidIcons.bigMod(t.meleeVsInf, I18n.t("ui.aid.vsInf"))));
    if (t.meleeMoved != 0) extra.add(cond(AidIcons.bigMod(t.meleeMoved, I18n.t("ui.aid.ifMoved"))));
    if (extra.isEmpty()) return td(String.valueOf(base));
    return modTd(base, String.join("<br>", extra));
  }

  /** The Terrain Effects Chart's line for this hex as this battle plays it (watercourses with rules of their own, fords,
   *  the Sand Quarry option): what the hover card shows. Null: terrain the chart does not list. */
  static String[] chart(Game gm, Hex h) {
    Terrain tr = gm.board.tile(h);
    String[] r = null;
    for (String[] x : ReferencePages.TERRAIN) if (x[0].equals(tr.name())) r = x;
    if (r == null) return null;
    r = r.clone();
    if (tr == Terrain.SAND_QUARRY && gm.option("SQ_ORIGINAL")) { r[2] = "–1ᴹ"; r[5] = "–1"; }   // the scenario option: the 2012-2016 rule book's Sand Quarry
    if (tr == Terrain.FORD && gm.scenario.fords.equals("free")) r[1] = "free";
    if (tr == Terrain.FORDABLE_RIVER && gm.scenario.streamsFree) { r[1] = "free"; r[2] = r[3] = r[4] = "0"; }
    if (tr == Terrain.FORDABLE_RIVER && gm.scenario.streamsNoStop) r[1] = "free";   // SCEN_1231: movement only
    if (tr == Terrain.FORDABLE_RIVER && gm.scenario.streamsNoReduction) for (int i = 2; i < 8; i++) r[i] = "0";   // MM11: it stops movement, no dice lost
    Scenario.WaterRule wr = gm.scenario.waterRules.get(h);
    if (wr != null) {   // a watercourse with its own rules (GX01): the fordable river's line, for the arms it applies to
      String[] fr = null; for (String[] x : ReferencePages.TERRAIN) if (x[0].equals("FORDABLE_RIVER")) fr = x;
      if (fr != null) {
        r = new String[Math.max(r.length, fr.length)]; System.arraycopy(fr, 0, r, 0, fr.length); r[0] = tr.name();
        for (int i = 0; i < 3; i++) {
          if (!wr.battle.contains(ARMS[i])) { r[2 + i] = "0"; if (!r[5].isEmpty()) r[5 + i] = "0"; }
          else if (wr.intoAll && gm.option("SCEN_1116")) r[2 + i] = "–1";   // BH02, BH07: ranged fire into it too
          Integer out = wr.out.get(ARMS[i]); if (out != null) r[5 + i] = out == 0 ? "0" : "–" + out;   // EPIC05: cavalry out of the Pancza -2
        }
        if (wr.meleeOnly && !r[5].isEmpty()) for (int i = 0; i < 3; i++) if (!r[5 + i].equals("0")) r[5 + i] = "–1ᴹ";   // EPIC21: out of it in melee only
        if (wr.stop.isEmpty()) r[1] = "free";
      }
    }
    return r;
  }
  static final Types.Arm[] ARMS = { Types.Arm.INFANTRY, Types.Arm.CAVALRY, Types.Arm.ARTILLERY };

  /** One-line terrain summary: movement, dice when battling into the hex, line of sight and squares. */
  /** The terrain's line of the Terrain Effects Chart, adapted to this scenario (fords, field works, objectives). */
  public static String terrain(Game gm, Hex h) {
    Terrain tr = gm.board.tile(h);
    String[] r = chart(gm, h);
    if (r == null) return "";
    String waterNote = "";
    Scenario.WaterRule wr = gm.scenario.waterRules.get(h);
    if (wr != null && !wr.stop.isEmpty() && wr.stop.size() < 3) { StringBuilder ar = new StringBuilder(); for (Types.Arm a : ARMS) if (wr.stop.contains(a)) { if (ar.length() > 0) ar.append(", "); ar.append(I18n.t("face." + a.name())); } waterNote = " (" + I18n.t("ui.aid.waterStopOnly", ar) + ")"; }
    boolean fw = gm.board.hasFieldWorks(h);
    // field works (Mark, 18 Dec 2026, after the 2026 Terrain Tile Effects Chart): named as the tile is, with its number of
    // sides; across a field works hexside their own dice replace the terrain's (footnote 5), except in a town or forest,
    // whose own effects still apply (Austrian Expansion; FW_TERRAIN): there the field works change only movement and flags
    String tname = I18n.text().raw("terrain." + Text.tileKey(gm, h, tr));
    boolean fwKeeps = fw && gm.option("FW_TERRAIN") && (tr == Terrain.TOWN || tr == Terrain.CHURCH || tr == Terrain.FOREST);
    boolean fwAcross = fw && !fwKeeps;
    String inText = I18n.language().equals("en") ? tname.toLowerCase(Locale.ROOT) : tname;   // "the hill's own effects"
    String title = fw ? I18n.t("ui.pieces.fwOn", tname, I18n.t("ui.pieces.fwSided", gm.board.fieldWorks(h).size())) : tname;
    // terrain a special rule changes (core TerrainByRule, Mark, 31 Dec 2026): named by the rule, its name with "Plays as
    // <tile>"; an effect the rule changes, "In this battle" (the full build; the 12 Days build as it was)
    String ruleNote = null;
    if (!Game.alphaRules && !fw) {
      String lbl = gm.board.label(h), named = gm.scenario.ruleNamed(h, lbl);
      ccue.ui.TerrainByRule.Shown sh = ccue.ui.TerrainByRule.of(tname, named == null ? null : I18n.text().scenarioText(gm, "label." + h, named), gm.scenario.ruleChanged(h, tr), (k, a) -> I18n.t(k, a));
      title = sh.title; ruleNote = sh.note;
    }
    StringBuilder sb = new StringBuilder("<table cellspacing=1 cellpadding=2 border=0><tr><td bgcolor='#f5cf96' nowrap><b>")
      .append(title).append("</b>").append(ruleNote == null ? "" : "<br><font size=2><i>" + ruleNote + "</i></font>").append("</td><td><font>")
      .append(r[1].equals("none") || r[1].equals("free") ? I18n.t("ui.board.aid.colMove") + ": " : "")
      .append(I18n.t("aid.terrain.mv." + r[1]).replaceAll("[¹²³⁴⁵⁶⁷⁸]", "").trim()).append(waterNote)
      .append(fwAcross ? "; " + I18n.t("ui.aid.fwMoveAcross") : fwKeeps ? "; " + I18n.t("ui.aid.fwMoveOut") : "").append("</font></td></tr></table>");
    boolean two = !r[5].isEmpty();
    boolean any = !(r[2].equals("0") && r[3].equals("0") && r[4].equals("0") && (!two || (r[5].equals("0") && r[6].equals("0") && r[7].equals("0"))));
    StringBuilder dice = new StringBuilder();
    if (fwAcross) {   // the field works' own line of the chart: across them, into and out of this hex
      dice.append("<table cellspacing=1 cellpadding=3 border=0><tr><td></td>").append(th(I18n.t("ui.aid.fwAcrossHead"), "colspan=3")).append("</tr><tr><td></td>")
        .append(th(I18n.t("face.INFANTRY"))).append(th(I18n.t("face.CAVALRY"))).append(th(I18n.t("face.ARTILLERY"))).append("</tr>");
      dice.append(row(I18n.t("aid.terrain.into"), "–1", "–2", "0"));
      dice.append(row(I18n.t("aid.terrain.out"), "0", gm.option("FW_OUT") ? "–2" : "0", "0"));
      dice.append("</table>");
    } else if (tr.rules() == Terrain.HILL) {
      // the chart packs three cases into one cell: battling up onto the hill, down from it, and from hill to hill
      dice.append("<table cellspacing=1 cellpadding=3 border=0><tr><td></td>").append(th(I18n.t("face.INFANTRY"))).append(th(I18n.t("face.CAVALRY"))).append(th(I18n.t("face.ARTILLERY"))).append("</tr>");
      dice.append(row(I18n.t("aid.terrain.up"), "–1", "–1", "0"));
      dice.append(row(I18n.t("aid.terrain.down"), "0", "–1", "0"));
      dice.append(row(I18n.t("aid.terrain.hillToHill"), "–1ᴿ", "0", "0"));
      dice.append("</table>");
    } else if (any && !r[2].equals("NA")) {
      dice.append("<table cellspacing=1 cellpadding=3 border=0><tr><td></td>").append(th(I18n.t("face.INFANTRY"))).append(th(I18n.t("face.CAVALRY"))).append(th(I18n.t("face.ARTILLERY"))).append("</tr>");
      dice.append(row(two ? I18n.t("aid.terrain.into") : I18n.t("ui.aid.battleInto"), r[2], r[3], r[4]));
      if (two) dice.append(row(I18n.t("aid.terrain.out"), r[5], r[6], r[7]));
      dice.append("</table>");
    }
    List<String> n = new ArrayList<>();
    if (r[8].startsWith("yes")) n.add(I18n.t("ui.aid.blocksLos") + (r[8].equals("yes2") ? " " + I18n.t("ui.aid.losExceptions") : ""));
    if (fwKeeps) n.add(I18n.t("ui.aid.fwSameCombat", inText));
    if (fw && !gm.scenario.fieldWorksNoFlag) n.add(I18n.t(fwAcross ? "ui.aid.fwFlagStar" : "ui.aid.fwFlagAcross"));
    // no square against cavalry attacking across the field works; across another side infantry may (the chart's note 7)
    if (r[9].equals("no")) n.add(I18n.t("ui.aid.noSquare"));
    else if (fw) n.add(I18n.t("ui.aid.fwSquare"));
    if (r[10].equals("1")) n.add(I18n.t("ui.aid.ignoreFlag"));
    if (r[10].equals("2")) n.add(I18n.t("ui.aid.ignoreFlags2"));   // a castle
    if (tr.rules() == Terrain.FOREST) n.add(I18n.t("aid.terrain.note1"));
    if (tr.rules() == Terrain.TOWN || tr.rules() == Terrain.CHURCH) n.add(I18n.t("aid.terrain.note4"));
    if (String.join("", r).contains("⁵")) n.add(I18n.t("aid.terrain.note5"));   // no Cavalry Charge bonus into or out of it
    if (tr == Terrain.MARSH || tr == Terrain.SAND_QUARRY) n.add(I18n.t("ui.aid.artImpassable"));
    if (fwAcross) n.add("<i>" + (tr == Terrain.CLEAR ? I18n.t("ui.aid.fwAcrossNoteClear", tname) : I18n.t("ui.aid.fwAcrossNote", inText, tname)) + "</i>");
    // as on the 2026 chart: reductions apply to melee and ranged combat alike unless marked M (melee only) or R (ranged only)
    // the key for just the markers this terrain uses
    List<String> key = new ArrayList<>();
    if (dice.indexOf("<sup>M</sup>") >= 0) key.add(I18n.t("ui.aid.mOnly"));
    if (dice.indexOf("<sup>R</sup>") >= 0) key.add(I18n.t("ui.aid.rOnly"));
    if (!key.isEmpty()) n.add(0, "<i>" + String.join(" · ", key) + "</i>");
    // scenario objective on this hex
    Side holder = gm.objectiveHolderShown(h);   // what scores on this hex (a group-marked objective shows on its own marker)
    for (Scenario.Objective o : gm.scenario.objectives) if (o.hexes.contains(h) && !gm.groupMarked(o) && gm.scenario.turnStartObjectives.values().stream().anyMatch(l -> l.contains(h))) {
      n.add(OBJ + "<b>" + I18n.t("ui.aid.objective." + o.kind, o.side == null ? I18n.t("ui.aid.eitherSide") : I18n.side(gm, o.side), I18n.worth(gm, o), o.need, o.hexes.size())
        + (o.permanent ? " " + I18n.t("ui.aid.permanent") : "") + (o.retake > 0 ? " " + I18n.t("ui.aid.retake", o.retake) : "") + "</b>" + OBJ_END);
      break;
    }
    if (holder != null) n.add(OBJ + I18n.t("ui.aid.heldBy", I18n.side(gm, holder)) + OBJ_END);
    { Side ex = BoardCanvas.exitHexes(gm).get(h);   // an exit hex (P406, Mark, 3 Dec 2026): say so where it is pointed at
      if (ex != null) { long all = BoardCanvas.exitHexes(gm).values().stream().filter(x -> x == ex).count(); n.add(OBJ + "<b>" + I18n.t("ui.aid.exitHex", I18n.side(gm, ex), all) + "</b>" + OBJ_END); } }
    // the notes run on beneath the dice table (Mark, 4 Nov 2026: wrapped under the terrain stats and the place name); the
    // hover card lifts everything after NOTES out to a full-width row under the tile
    String notes = n.isEmpty() ? "" : String.join("<br>", n);
    if (dice.length() > 0 && !notes.isEmpty())   // a slot beside the table that the hover card fills from the notes (Magnifier)
      sb.append("<table cellspacing=0 cellpadding=0 border=0><tr><td valign=top>").append(DICE).append(dice).append(DICE_END)
        .append("</td><td width=10></td><td valign=top>").append(SLOT).append("</td></tr></table>");
    else sb.append(dice);
    if (!notes.isEmpty()) sb.append(NOTES).append(dice.length() > 0 ? "<div style='margin-top:4px'>" : "<div>").append(notes).append("</div>");
    return sb.toString();
  }
  static String row(String label, String i, String c, String a) {
    // the numbers in the unit stats' type (bold), Mark, 4 Nov 2026
    return "<tr><td nowrap>" + label + "</td><td bgcolor='" + INF + "' align=center><font size=4><b>" + clean(i) + "</b></font></td><td bgcolor='" + CAV + "' align=center><font size=4><b>" + clean(c)
      + "</b></font></td><td bgcolor='" + ART + "' align=center><font size=4 color='white'><b>" + clean(a) + "</b></font></td></tr>";
  }
  static String clean(String s) { return s.replaceAll("[¹²³⁴⁵⁶⁷⁸]", "").replace("ᴹ", "<sup>M</sup>").replace("ᴿ", "<sup>R</sup>").replace("–", "−"); }
}

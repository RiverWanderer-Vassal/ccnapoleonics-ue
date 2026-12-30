// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.ui.SheetMap;
import ccue.engine.Side;
import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import ccnue.engine.Board.Terrain;
import ccnue.engine.Types.*;
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;

/**
 * The scenario chooser's setup sheet (Mark, 10 Nov 2026: "just for the scenario catalogue"): a scenario's opening
 * position drawn as GMT's printed EPIC and Grand Battle setup sheets draw it ({@link SheetMap}), with the battlefield's
 * own terrain tiles and the units' block stickers. Game-only: CCN's armies, their colours on the sheets, the type codes
 * and the nationality prefixes of mixed armies ("R-LN" beside Austrian "LN").
 *
 * <p>The picture keeps the battlefield preview's hex layout ({@link BoardCanvas#probe}), only framed differently, so the
 * chooser's hover cards, tour steps and seat sections find the same hexes on it ({@link #probe}).
 */
final class SetupSheet {
  private SetupSheet() {}
  static final double R = BoardCanvas.R;

  // ---------------------------------------------------------------- the armies on the sheets (measured from the scans)
  /** A Leader's star. */
  static Color starFill(Nation n) {
    switch (n) {
      case FRENCH: return new Color(0x1E5FAA);
      case BRITISH: return new Color(0xD21E24);
      case RUSSIAN: return new Color(0x2A8A33);
      case SPANISH: return new Color(0xE0A80C);
      case PRUSSIAN: return new Color(0x606260);
      default: return Color.WHITE;   // Austrians and Portuguese: a white star
    }
  }
  static Color starEdge(Nation n) {
    switch (n) {
      case FRENCH: return new Color(0x0E3C78);
      case BRITISH: return new Color(0x8E1015);
      case RUSSIAN: return new Color(0x175A1C);
      case SPANISH: return new Color(0x7A5A00);
      case PORTUGUESE: return new Color(0xCE2020);
      default: return SheetMap.INK;
    }
  }
  /** A Leader's name, and a unit's code in a mixed army. */
  static Color ink(Nation n) {
    switch (n) {
      case FRENCH: return new Color(0x2A64AA);
      case BRITISH: return new Color(0xD2302C);
      case RUSSIAN: return new Color(0x2C8346);
      case PORTUGUESE: return new Color(0xB85A32);
      case PRUSSIAN: return new Color(0x4E4B49);
      default: return SheetMap.INK;   // Austrians and Spanish: black
    }
  }
  /** A side's ribbon: its army's colour (the Austrians' and a coalition's white), the name's colour on it, its edge. */
  static Color ribbonFill(Nation n) {
    if (n == null) return Color.WHITE;
    switch (n) {
      case FRENCH: return new Color(0x0C6CB4);
      case BRITISH: return new Color(0xE00C24);
      case RUSSIAN: return new Color(0x3C9C0C);
      case SPANISH: return new Color(0xF4B40C);
      case PRUSSIAN: return new Color(0x6A6A68);
      case PORTUGUESE: return new Color(0x8A5230);
      default: return Color.WHITE;
    }
  }
  static Color ribbonInk(Color fill) { return fill.equals(Color.WHITE) || fill.getRed() > 200 && fill.getGreen() > 150 ? SheetMap.INK : Color.WHITE; }
  static Color ribbonEdge(Color fill) { return fill.equals(Color.WHITE) ? SheetMap.INK : fill.darker(); }
  /**
   * Each published sheet's ribbons, as printed (Mark, 10 Nov 2026: "the Army labels used"): {top label, its army's
   * colour}; the French at the foot of every one. GMT's Grand Battle Austerlitz is our GB01. Sheet EPIC #4 prints
   * "AUSTRAIN"; it is spelt right here.
   */
  static final Map<String, Object[]> RIBBONS = new HashMap<>();
  static {
    Object[][] t = {
      { "EPIC01", "ALLIES", null }, { "EPIC02", "BRITISH", Nation.BRITISH }, { "EPIC03", "AUSTRIANS", null }, { "EPIC04", "AUSTRIAN", null },
      { "EPIC05", "AUSTRIAN", null }, { "EPIC06", "BRITISH", Nation.BRITISH }, { "EPIC07", "BRITISH", Nation.BRITISH }, { "EPIC08", "BRITISH", Nation.BRITISH },
      { "EPIC09", "BRITISH", Nation.BRITISH }, { "EPIC10", "PRUSSIAN", Nation.PRUSSIAN }, { "EPIC11", "BRITISH", Nation.BRITISH }, { "EPIC12", "PRUSSIAN", Nation.PRUSSIAN },
      { "EPIC13", "RUSSIAN", Nation.RUSSIAN }, { "EPIC14", "RUSSIAN", Nation.RUSSIAN }, { "EPIC15", "RUSSIAN", Nation.RUSSIAN }, { "EPIC16", "SPANISH", Nation.SPANISH },
      { "EPIC17", "Sixth Coalition", null }, { "EPIC18", "Sixth Coalition", null }, { "EPIC19", "BRITISH", Nation.BRITISH }, { "EPIC20", "PRUSSIAN", Nation.PRUSSIAN },
      { "EPIC21", "BRITISH", Nation.BRITISH }, { "EPIC22", "PRUSSIAN", Nation.PRUSSIAN }, { "GB01", "ALLIED", null },
      // the scenario books' 13 x 9 maps (Nov 2026): every Base Game map BRITISH (red), every Russian expansion map
      // RUSSIAN (green), every Austrian expansion map AUSTRIAN (white); FRENCH at the foot of each
      { "B001", "BRITISH", Nation.BRITISH }, { "B002", "BRITISH", Nation.BRITISH }, { "B003", "BRITISH", Nation.BRITISH }, { "B004", "BRITISH", Nation.BRITISH },
      { "B005", "BRITISH", Nation.BRITISH }, { "B006", "BRITISH", Nation.BRITISH }, { "B007", "BRITISH", Nation.BRITISH }, { "B008", "BRITISH", Nation.BRITISH },
      { "B009", "BRITISH", Nation.BRITISH }, { "B010", "BRITISH", Nation.BRITISH }, { "B011", "BRITISH", Nation.BRITISH }, { "B012", "BRITISH", Nation.BRITISH },
      { "B013", "BRITISH", Nation.BRITISH }, { "B014", "BRITISH", Nation.BRITISH }, { "B015", "BRITISH", Nation.BRITISH },
      { "R201", "RUSSIAN", Nation.RUSSIAN }, { "R202", "RUSSIAN", Nation.RUSSIAN }, { "R203", "RUSSIAN", Nation.RUSSIAN }, { "R204", "RUSSIAN", Nation.RUSSIAN },
      { "R205", "RUSSIAN", Nation.RUSSIAN }, { "R206", "RUSSIAN", Nation.RUSSIAN }, { "R207", "RUSSIAN", Nation.RUSSIAN }, { "R208", "RUSSIAN", Nation.RUSSIAN },
      { "R209", "RUSSIAN", Nation.RUSSIAN }, { "R210", "RUSSIAN", Nation.RUSSIAN }, { "R211", "RUSSIAN", Nation.RUSSIAN }, { "R212", "RUSSIAN", Nation.RUSSIAN },
      { "R213", "RUSSIAN", Nation.RUSSIAN }, { "R214", "RUSSIAN", Nation.RUSSIAN }, { "R215", "RUSSIAN", Nation.RUSSIAN }, { "R216", "RUSSIAN", Nation.RUSSIAN },
      { "R217", "RUSSIAN", Nation.RUSSIAN }, { "R218", "RUSSIAN", Nation.RUSSIAN }, { "R219", "RUSSIAN", Nation.RUSSIAN }, { "R220", "RUSSIAN", Nation.RUSSIAN },
      { "A301", "AUSTRIAN", null }, { "A302", "AUSTRIAN", null }, { "A303", "AUSTRIAN", null }, { "A304", "AUSTRIAN", null }, { "A305", "AUSTRIAN", null },
      { "A306", "AUSTRIAN", null }, { "A307", "AUSTRIAN", null }, { "A308", "AUSTRIAN", null }, { "A309", "AUSTRIAN", null }, { "A310", "AUSTRIAN", null },
      { "A311", "AUSTRIAN", null }, { "A312", "AUSTRIAN", null }, { "A313", "AUSTRIAN", null }, { "A314", "AUSTRIAN", null }, { "A315", "AUSTRIAN", null },
      { "A316", "AUSTRIAN", null }, { "A317", "AUSTRIAN", null }, { "A318", "AUSTRIAN", null }, { "A319", "AUSTRIAN", null }, { "A320", "AUSTRIAN", null },
    };
    for (Object[] r : t) RIBBONS.put((String) r[0], new Object[] { r[1], r[2] });
  }
  /** A side's ribbon: {label, fill}. A published sheet's own; otherwise, as the sheets do, the lead army's name in
   *  capitals in its colour (the Austrians white). */
  static Object[] ribbon(Game gm, Side sd) {
    Nation n = gm.scenario.sideNation.get(sd);
    Object[] pub = RIBBONS.get(gm.scenario.code);
    if (pub != null) {
      if (sd == Side.BOTTOM) return new Object[] { "FRENCH", ribbonFill(Nation.FRENCH) };
      return new Object[] { pub[0], pub[1] == null ? Color.WHITE : ribbonFill((Nation) pub[1]) };
    }
    String name = n != null ? I18n.text().rawOr("nation." + n.name(), n.name()) : ScenarioBrowser.army(gm.scenario, sd);
    return new Object[] { name.toUpperCase(Locale.ROOT), ribbonFill(n) };
  }
  /** The letter the sheets put before a nation's codes in a mixed army ("R-LN", "P-LT", "A-CU"). */
  static String prefix(Nation n) {
    switch (n) { case RUSSIAN: return "R-"; case PORTUGUESE: return "P-"; case SPANISH: return "S-"; case AUSTRIAN: return "A-"; case PRUSSIAN: return "P-"; case BRITISH: return "B-"; default: return ""; }
  }
  /**
   * Which nations' codes each published sheet leaves plain, side by side (Mark, 11 Nov 2026: "follow that same convention
   * as GMT ... P-xx for Prussian units, plain xx for Russian"), read off the EPIC and Grand Battle scans: {code, side,
   * the plain nations...}. The side's other nations are prefixed, and a side with no plain nation prefixes them all
   * (Dresden's "A-", "P-", "R-"; Medellín's Spanish "S-HC", with no other army beside them).
   */
  static final Map<String, Nation[]> SHEET_PLAIN = new HashMap<>();
  static {
    Object[][] t = {
      { "EPIC01", Side.TOP, Nation.AUSTRIAN },   // Austerlitz: "R-LN" beside Austrian "LN", though the Allies are Russian-led
      { "EPIC02", Side.TOP, Nation.BRITISH }, { "EPIC06", Side.TOP, Nation.BRITISH }, { "EPIC07", Side.TOP, Nation.BRITISH },
      { "EPIC08", Side.TOP, Nation.BRITISH }, { "EPIC09", Side.TOP, Nation.BRITISH }, { "EPIC10", Side.TOP, Nation.PRUSSIAN },
      { "EPIC11", Side.TOP, Nation.BRITISH }, { "EPIC14", Side.TOP, Nation.RUSSIAN },   // Heilsberg: "P-LN" beside Russian "LN"
      { "EPIC16", Side.TOP }, { "EPIC17", Side.TOP }, { "EPIC18", Side.TOP },
      { "EPIC19", Side.TOP, Nation.BRITISH }, { "EPIC21", Side.TOP, Nation.BRITISH }, { "GB01", Side.TOP, Nation.AUSTRIAN } };
    for (Object[] r : t) { Nation[] n = new Nation[r.length - 2]; for (int i = 2; i < r.length; i++) n[i - 2] = (Nation) r[i]; SHEET_PLAIN.put(r[0] + "/" + r[1], n); }
  }
  /** A side's prefixes: the nations whose codes are prefixed, and whether its Cossacks are too (only where no nation of
   *  the side is plain: Dresden's "R-COS"; beside a plain army the sheets print a Cossack as "COS"). */
  static final class Prefixes {
    final Set<Nation> nations; final boolean cossacks;
    Prefixes(Set<Nation> n, boolean c) { nations = n; cossacks = c; }
    boolean has(Nation n) { return nations.contains(n); }
  }
  /**
   * Which units a side's sheet prefixes: a published sheet's own choice (above); elsewhere the rule the sheets follow.
   * In a side of several nations the side's own army (the nation of its side line) keeps plain codes and the others
   * are prefixed; an army of one nation is not prefixed.
   */
  static Prefixes prefixed(Game gm, Side sd) {
    Set<Nation> ns = EnumSet.noneOf(Nation.class);
    for (Piece p : gm.pieces()) if (!p.isLeader() && p.nation != null && p.side == sd) ns.add(p.nation);
    Nation[] sheet = SHEET_PLAIN.get(gm.scenario.code + "/" + sd);
    Set<Nation> out = EnumSet.noneOf(Nation.class);
    if (sheet != null) { out.addAll(ns); out.removeAll(Arrays.asList(sheet)); }
    else if (ns.size() > 1) { out.addAll(ns); Nation own = gm.scenario.sideNation.get(sd); if (own != null) out.remove(own); }
    return new Prefixes(out, !out.isEmpty() && out.equals(ns));
  }
  /** A unit's code on the sheet: its type ("RA" for the Rocket Battery, as its sticker), prefixed as the sheets do. */
  static String code(Piece u, boolean prefixed) { return code(u, prefixed, false); }
  static String code(Piece u, Prefixes pre) { return code(u, pre.has(u.nation), pre.cossacks); }
  static String code(Piece u, boolean prefixed, boolean cossacks) {
    String c = u.type.code.equals("RB") ? "RA" : u.type.code;
    return prefixed && (cossacks || !c.equals("COS")) ? prefix(u.nation) + c : c;
  }
  /** The sides whose units are of more than one nation (their codes are coloured by nation). */
  static Set<Side> mixed(Game gm) {
    Map<Side, Set<Nation>> ns = new EnumMap<>(Side.class);
    for (Piece p : gm.pieces()) if (!p.isLeader() && p.nation != null) ns.computeIfAbsent(p.side, k -> EnumSet.noneOf(Nation.class)).add(p.nation);
    Set<Side> out = EnumSet.noneOf(Side.class);
    for (Map.Entry<Side, Set<Nation>> e : ns.entrySet()) if (e.getValue().size() > 1) out.add(e.getKey());
    return out;
  }
  /** A unit's sticker: the nation's label art (a Garrison: its counter). */
  static BufferedImage sticker(Piece u) {
    if (u.type.code.equals("GAR")) return Art.get("garrison_" + BoardCanvas.garrisonCode(u.nation) + ".png");
    return Art.get("label_" + BoardCanvas.artName(u) + ".png");
  }

  // ---------------------------------------------------------------- the picture

  /**
   * The printing a battlefield's sheet follows: a 13 x 9 battlefield as GMT's scenario books print their maps (the
   * Russian and Austrian expansion books' own for their scenarios, else the 2026 Base Game booklet's), any other as the
   * EPIC and Grand Battle sheets.
   */
  static SheetMap.Layout layout(Game g) {
    Board b = g.board;
    if (b.cols != 13 || b.rows != 9) return SheetMap.EPIC;
    return g.scenario.code.matches("R2\\d\\d|A3\\d\\d") ? SheetMap.BOOK_2012 : SheetMap.BOOK;
  }
  /**
   * The chooser's battlefield laid out as the setup sheet (width pixels wide): the preview's hexes, framed in tan.
   * Its ox, oy and scale place the board on the picture, so it finds the hex under a point of it as the preview's does.
   */
  static BoardCanvas probe(Game g, int width, boolean flip) {
    BoardCanvas bc = BoardCanvas.probe(g, width, flip);
    Rectangle2D f = frame(bc);
    double scale = width / f.getWidth();
    bc.setSize(width, (int) Math.round(f.getHeight() * scale));
    bc.scale = scale; bc.ox = -f.getX() * scale; bc.oy = -f.getY() * scale;
    return bc;
  }
  /** The tan frame in board units: the hexes' extent and the margins. */
  static Rectangle2D frame(BoardCanvas bc) {
    double x0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y0 = Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
    for (Hex h : bc.g().board.allHexes()) { Point2D c = bc.centre(h); x0 = Math.min(x0, c.getX()); x1 = Math.max(x1, c.getX()); y0 = Math.min(y0, c.getY()); y1 = Math.max(y1, c.getY()); }
    double hw = BoardCanvas.SQ3 / 2 * R;
    SheetMap.Layout lay = layout(bc.g()); double side = lay.frameSide, end = lay.frameEnd;   // tan round the hexes: at the sides, and above and below the rows (where the ribbons sit)
    return new Rectangle2D.Double(x0 - hw - side * R, y0 - R - end * R, x1 - x0 + 2 * hw + 2 * side * R, y1 - y0 + 2 * R + 2 * end * R);
  }
  /** The opening position as a setup sheet, width pixels wide (the battlefield turned round when flip). */
  static BufferedImage render(Game g, int width, boolean flip) {
    BoardCanvas bc = probe(g, width, flip);
    BufferedImage im = new BufferedImage(bc.getWidth(), bc.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics();
    gr.setColor(layout(g).tan); gr.fillRect(0, 0, im.getWidth(), im.getHeight());
    gr.translate(bc.ox, bc.oy); gr.scale(bc.scale, bc.scale);
    SheetMap.paint(gr, describe(bc));
    gr.dispose();
    return im;
  }

  /** The sheet for a battlefield laid out by bc. */
  static SheetMap.Sheet describe(BoardCanvas bc) {
    Game gm = bc.g(); Board b = gm.board; boolean flip = bc.flipped;
    SheetMap.Sheet s = new SheetMap.Sheet(R); SheetMap.Layout lay = layout(gm); s.layout = lay;
    Rectangle2D f = frame(bc); s.frame = f;
    for (Hex h : b.allHexes()) s.hexes.add(bc.centre(h));
    s.terrain = g -> terrain(bc, g);
    s.shade = shade(bc, f);
    double top = f.getY(), bottom = f.getMaxY();
    if (b.sideways) {   // PF02 London: the sections are the board's thirds from top to bottom ({y, left, right, 0, 1}: a line across)
      int t = Math.max(1, b.rows / 3);
      for (int r : new int[] { t, b.rows - t }) s.sections.add(new double[] { (bc.centre(Board.hex(1, r)).getY() + bc.centre(Board.hex(1, r + 1)).getY()) / 2, f.getX(), f.getMaxX(), 0, 1 });
    } else
    for (int ex : b.sectionLines()) s.sections.add(new double[] { bc.centre(Board.fromX(ex, ex % 2 == 1 ? 1 : 2)).getX(), top, bottom, 0 });
    for (int ex : b.subLines()) s.sections.add(new double[] { bc.centre(Board.fromX(ex, ex % 2 == 1 ? 1 : 2)).getX(), top, bottom, 1 });
    labels(bc, s, f);
    Set<Side> mixed = mixed(gm);
    Map<Side, Prefixes> pre = new EnumMap<>(Side.class); for (Side sd : Side.values()) pre.put(sd, prefixed(gm, sd));
    for (Piece p : gm.pieces()) {
      if (p.gone || p.hex == null || p.isLeader() || !b.onBoard(p.hex)) continue;
      boolean atTop = (p.side == Side.TOP) != flip;
      boolean mx = mixed.contains(p.side);
      // on a bridge or ford: the sticker raised and set right, so the crossing under it can be read (Mark, 18 Dec 2026,
      // GB10's Pont des Demoiselles); the Leaders and pieces beside it keep clear of it as of any sticker
      Point2D at = bc.centre(p.hex);
      Terrain under = b.tile(p.hex);
      if (under == Terrain.BRIDGE || under == Terrain.FORD) at = new Point2D.Double(at.getX() + R * 0.22, at.getY() - R * 0.30);
      SheetMap.Unit u = new SheetMap.Unit(at, sticker(p), code(p, pre.get(p.side)), mx ? ink(p.nation) : SheetMap.INK, atTop);
      u.dashed = mx && p.nation == Nation.PORTUGUESE;   // as the sheets draw them: on the British blocks
      // the French Conscript counter beside the sticker, where it tells units apart (as BoardCanvas.conscriptShown; the
      // EPIC11 Orthez sheet): on the side away from the middle of the battlefield, as the sheet sets all three
      if (BoardCanvas.conscriptShown(gm, p)) { u.badge = BoardCanvas.markerArt(p); u.badgeLeft = u.at.getX() < f.getCenterX(); }
      s.units.add(u);
    }
    for (Piece l : gm.pieces()) {
      if (l.gone || l.hex == null || !l.isLeader() || !b.onBoard(l.hex)) continue;
      boolean atTop = (l.side == Side.TOP) != flip;
      Piece u = gm.unitAt(l.hex);
      String name = BoardCanvas.genericLeader(l) ? null : I18n.piece(gm, l);
      Point2D la = bc.centre(l.hex); Terrain lu = b.tile(l.hex);
      if (u != null && (lu == Terrain.BRIDGE || lu == Terrain.FORD)) la = new Point2D.Double(la.getX() + R * 0.22, la.getY() - R * 0.30);   // with its raised sticker
      s.leaders.add(new SheetMap.Leader(la, u != null, atTop, starFill(l.nation), starEdge(l.nation), ink(l.nation), name));
    }
    for (Side sd : Side.values()) {
      Object[] rb = ribbon(gm, sd); String name = (String) rb[0]; if (name == null || name.isEmpty()) continue;
      Color fill = (Color) rb[1];
      boolean atTop = (sd == Side.TOP) != flip;
      // in the tan band at its own edge, clear of the hexes (Mark, 10 Nov 2026)
      double out = (lay.frameEnd - lay.ribbonOut) * R;
      double y = atTop ? f.getY() + out : f.getMaxY() - out;
      s.ribbons.add(new SheetMap.Ribbon(name, f.getCenterX(), y, fill, ribbonInk(fill), ribbonEdge(fill)));
    }
    s.over = g -> bc.paintFlankMarch(g);
    return s;
  }
  /**
   * How light the sheet is at each point under the names (0 black, 1 white): the white hexes and the terrain painted
   * small, so SheetMap sets each name where it can be read, in an ink that shows (Mark, 18 Dec 2026).
   */
  static java.util.function.ToDoubleFunction<Point2D> shade(BoardCanvas bc, Rectangle2D f) {
    double k = 0.4;   // 30 pixels to a hex's radius: enough to tell the water and the tiles from the white
    BufferedImage im = new BufferedImage((int) Math.ceil(f.getWidth() * k), (int) Math.ceil(f.getHeight() * k), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = im.createGraphics();
    g.setColor(layout(bc.g()).tan); g.fillRect(0, 0, im.getWidth(), im.getHeight());
    g.scale(k, k); g.translate(-f.getX(), -f.getY());
    g.setColor(SheetMap.PAPER); for (Hex h : bc.g().board.allHexes()) g.fill(SheetMap.hex(bc.centre(h), R));
    terrain(bc, g);
    g.dispose();
    return p -> {
      int x = (int) ((p.getX() - f.getX()) * k), y = (int) ((p.getY() - f.getY()) * k);
      if (x < 0 || y < 0 || x >= im.getWidth() || y >= im.getHeight()) return 0.7;
      int c = im.getRGB(x, y);
      return (0.299 * (c >> 16 & 255) + 0.587 * (c >> 8 & 255) + 0.114 * (c & 255)) / 255;
    };
  }
  /** The battlefield's terrain: the same official tiles (and the same picture of each) as the painted battlefield. */
  static void terrain(BoardCanvas bc, Graphics2D g) {
    Board b = bc.g().board;
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    for (Hex h : b.allHexes()) {
      String tile = bc.variant(BoardCanvas.tileFor(b.tile(h)), h);
      BufferedImage im = tile == null ? null : Art.get(tile);
      if (im == null) continue;
      Point2D p = bc.centre(h);
      g.drawImage(im, (int) Math.round(p.getX() - BoardCanvas.SQ3 / 2 * R), (int) Math.round(p.getY() - R), (int) Math.round(BoardCanvas.SQ3 * R), (int) Math.round(2 * R), null);
    }
    bc.paintRivers(g);
    for (Hex h : b.allHexes()) {
      if (!b.hasFieldWorks(h)) continue;
      Point2D p = bc.centre(h);
      // GMT's Field Works tile, as the sheets print it: on Clear its own green tile (not the white of an open hex), on a
      // Hill or Town the earthwork over that tile (Mark, 18 Dec 2026)
      List<Point2D> to = new ArrayList<>(); for (Hex n : b.fieldWorks(h)) to.add(bc.centre(n));
      if (BoardCanvas.fieldWorksTile(g, p, R, BoardCanvas.fwSides(p, to), BoardCanvas.tileFor(b.tile(h)) == null && !BoardCanvas.watery(b.tile(h)))) continue;
      for (Hex n : b.fieldWorks(h)) SheetMap.fieldWorks(g, p, BoardCanvas.sideTo(p, bc.centre(n)), R);
    }
  }

  /**
   * The place names, as the sheets set them (measured from GMT's sheets): a town's in black just outside its hex, above
   * to the right or left, else beside it at its middle, else below, wherever it is clear of the pieces and names; a
   * feature over several hexes (a hill) in their middle, its letters spread; a watercourse's along the water, its letters
   * spread, in white on the blue; a lake's beside it in blue, its words on two lines.
   */
  static void labels(BoardCanvas bc, SheetMap.Sheet s, Rectangle2D f) {
    Game gm = bc.g(); Board b = gm.board; SheetMap.Layout lay = layout(gm); double size = lay.placeCap * R;
    for (Hex h : b.allHexes()) {
      String l = b.label(h);
      if (l == null || l.matches("((British|French) )?Objective\\s*\\d*")) continue;
      String shown = l.contains("British Objective") ? l.replace("British Objective", I18n.t("ui.board.objective")) : I18n.text().scenarioText(gm, "label." + h, l);
      Point2D p = bc.centre(h);
      List<Hex> span = gm.scenario.labelSpans.get(h);
      Terrain t = b.tile(h);
      if (span != null) {
        double sx = 0, sy = 0; for (Hex x : span) { Point2D q = bc.centre(x); sx += q.getX(); sy += q.getY(); }
        double cx = inside(shown, sx / span.size(), size, R * 0.06, f), cy = sy / span.size();
        SheetMap.Label lb = new SheetMap.Label(shown, cx, cy, 0, size, R * 0.06, SheetMap.INK, false, true);
        lb.spots.add(new Point2D.Double(cx, cy + R * 0.55)); lb.spots.add(new Point2D.Double(cx, cy - R * 0.55));
        s.labels.add(lb);
      } else if (BoardCanvas.watery(t) && t != Terrain.BRIDGE && t != Terrain.FORD) {   // a watercourse: along the water
        double ang = waterAngle(bc, h);
        double x = Math.abs(ang) < 1e-6 ? inside(shown, p.getX(), size, R * 0.06, f) : p.getX();
        SheetMap.Label wl = new SheetMap.Label(shown, x, p.getY(), ang, size, R * 0.06, new Color(0xF2F4EE), false, false);
        // other places along the same water, should the name not fit on this hex's (the hexes beside it, and halfway)
        for (Hex n : b.neighbours(h)) if (BoardCanvas.watery(b.tile(n))) {
          Point2D q = bc.centre(n);
          wl.spots.add(new Point2D.Double((p.getX() + q.getX()) / 2, (p.getY() + q.getY()) / 2)); wl.spotText.add(null);
          wl.spots.add(q); wl.spotText.add(null);
        }
        // where the water is too short or crowded for it: GMT's blue italic beside the water, in the white (Mark, 18 Dec 2026)
        SheetMap.Label fb = new SheetMap.Label(shown, p.getX(), p.getY(), 0, size, 0, new Color(0x2F6FB0), true, true);
        String two = twoLines(shown);
        List<Point2D> near = new ArrayList<>(); near.add(p); for (Hex n : b.neighbours(h)) near.add(bc.centre(n));
        for (Point2D c : near) for (double dy : new double[] { 0, 0.42, -0.42, 0.92, -0.92 }) for (String tx : two == null ? new String[] { shown } : new String[] { shown, two }) {
          fb.spots.add(new Point2D.Double(c.getX(), c.getY() + dy * R)); fb.spotText.add(tx == shown ? null : tx);
        }
        fb.preferWhite = true; fb.home = p;   // no longer used beside the water: water names stay white on it (Mark, 18 Dec 2026)
        // a watercourse in stretches (GB10's canal along the bottom edge): the name across the gap between this stretch
        // and the nearest other one, on one line (Mark, 18 Dec 2026: "the name is for the entire water course ... place the
        // name across the gap between the water tiles")
        double[] gp = waterGap(bc, h);
        if (gp != null) {
          Point2D gap = new Point2D.Double(gp[0], gp[1]);
          fb.home = gap; fb.spots.clear(); fb.spotText.clear();
          for (double dx : new double[] { 0, -0.5, 0.5, -1, 1 }) for (double dy : new double[] { 0, -0.3, 0.3, -0.6, 0.6 }) { fb.spots.add(new Point2D.Double(gap.getX() + dx * R, gap.getY() + dy * R)); fb.spotText.add(null); }
          // spread to fill the white between the stretches, as GMT sets it ("filling 3 white tiles across")
          double gs = size * 1.15, sp = Math.max(0, (gp[2] * 0.88 - width(shown, gs)) / Math.max(1, shown.length() - 1));
          SheetMap.Label g2 = new SheetMap.Label(shown, gap.getX(), gap.getY(), 0, gs, sp, fb.ink, true, true);
          for (int i = 1; i < fb.spots.size(); i++) { g2.spots.add(fb.spots.get(i)); g2.spotText.add(null); }
          g2.preferWhite = true; g2.home = gap; g2.across = true; wl.fallback = g2;
        }
        s.labels.add(wl);
      } else {
        boolean lake = t == Terrain.LAKE || t == Terrain.FROZEN_LAKE;
        String text = lake && shown.trim().contains(" ") ? shown.trim().replaceFirst(" ", "\n") : shown;
        double w = 0; for (String line : text.split("\n")) w = Math.max(w, width(line, size)); w /= R;
        // a place of several hexes in the label's row (Ardon): its name beside the whole place, not its first hex
        double cx = p.getX(), lo = p.getX(), hi = p.getX(); List<Hex> place = b.placeHexes(h);
        if (place != null) { double sx = 0; int n = 0; for (Hex q : place) if (q.r == h.r) { double qx = bc.centre(q).getX(); sx += qx; n++; lo = Math.min(lo, qx); hi = Math.max(hi, qx); } if (n > 0) cx = sx / n; }
        Color ink = lake ? new Color(0x2F6FB0) : SheetMap.INK;
        // the sheets' places for a town's name, the commonest first (measured. EPIC sheets: up right, up left, left,
        // right, then below; the 13 x 9 books: above, right, below, left)
        double ac = lay.placeAcross + w / 2, bs = lay.placeBeside + w / 2, ab = lay.placeAbove;
        double[][] at = !lay.placeAboveFirst
            ? new double[][] { { 1, ac, -ab }, { -1, -ac, -ab }, { -1, -bs, 0 }, { 1, bs, 0 }, { 1, ac, ab }, { -1, -ac, ab }, { 0, 0, ab }, { 0, 0, -ab }, { 1, 1.3 + w / 2, 0.5 }, { -1, -1.3 - w / 2, 0.5 }, { 1, 1.3 + w / 2, -0.5 }, { -1, -1.3 - w / 2, -0.5 }, { 0, 0, 1.5 }, { 0, 0, -1.5 } }
            : new double[][] { { 1, ac, -ab }, { -1, -ac, -ab }, { 1, bs, 0 }, { 1, ac, ab }, { -1, -ac, ab }, { -1, -bs, 0 }, { 0, 0, -ab }, { 0, 0, ab }, { 1, 1.3 + w / 2, 0.5 }, { -1, -1.3 - w / 2, 0.5 }, { 1, 1.3 + w / 2, -0.5 }, { -1, -1.3 - w / 2, -0.5 }, { 0, 0, 1.5 }, { 0, 0, -1.5 } };
        // the books name a clear hex in it, in its upper half (A309's "Exit", A317's "Baggage Train", R204's flanking force)
        if (lay.placeAboveFirst && t == Terrain.CLEAR) { double[][] in = new double[at.length + 1][]; in[0] = new double[] { 0, 0, -0.45 }; System.arraycopy(at, 0, in, 1, at.length); at = in; }
        SheetMap.Label lb = null;
        for (double[] q : at) {
          double base = q[0] == 0 ? cx : q[0] > 0 ? hi : lo;   // screen right or left of the place
          Point2D sp = new Point2D.Double(base + q[1] * R, p.getY() + q[2] * R);
          if (lb == null) lb = new SheetMap.Label(text, sp.getX(), sp.getY(), 0, size, 0, ink, false, true); else { lb.spots.add(sp); lb.spotText.add(null); }
        }
        // then in the hex itself and the hexes round it, on one line or two, in the upper or lower half or over a hex's
        // top or bottom corner (Mark, 18 Dec 2026, GB10's bridges: "Matabiau Bridge is on two lines over the apex of
        // the hex", "fits in this hex over two lines in lower half of hex"), the nearest first
        String two = twoLines(text);
        List<Point2D> near = new ArrayList<>(); near.add(p); for (Hex n : b.neighbours(h)) near.add(bc.centre(n));
        List<Object[]> extra = new ArrayList<>();
        for (Point2D c : near) for (double dy : new double[] { 0, 0.42, -0.42, 0.92, -0.92 }) for (String tx : two == null ? new String[] { text } : new String[] { text, two }) {
          Point2D sp = new Point2D.Double(c.getX(), c.getY() + dy * R);
          extra.add(new Object[] { sp, tx, sp.distance(p) + (tx == two ? R * 0.25 : 0) });
        }
        extra.sort(java.util.Comparator.comparingDouble(o -> (double) o[2]));
        for (Object[] o : extra) { lb.spots.add((Point2D) o[0]); lb.spotText.add(o[1] == text ? null : (String) o[1]); }
        lb.preferWhite = true; lb.home = p;
        s.labels.add(lb);
      }
    }
  }
  /** The middle of the gap between a canal or river's stretch through h and the nearest other stretch of the same kind of
   *  water (river, bridge, ford tiles; not the fordable streams), or null when it runs unbroken. */
  static double[] waterGap(BoardCanvas bc, Hex h) {
    Board b = bc.g().board;
    java.util.function.Predicate<Hex> wet = x -> { Terrain t = b.tile(x); return t == Terrain.RIVER || t == Terrain.BRIDGE || t == Terrain.FORD; };
    if (!wet.test(h)) return null;
    Set<Hex> run = new HashSet<>(); Deque<Hex> todo = new ArrayDeque<>(); todo.add(h); run.add(h);
    while (!todo.isEmpty()) for (Hex n : b.neighbours(todo.poll())) if (wet.test(n) && run.add(n)) todo.add(n);
    double[] best = null; double least = Double.MAX_VALUE;
    for (Hex o : b.allHexes()) if (wet.test(o) && !run.contains(o)) for (Hex a : run) {
      Point2D pa = bc.centre(a), po = bc.centre(o); double d = pa.distance(po);
      // the middle of the gap, and the white between the two stretches' facing edges
      if (d < least && d <= R * 2 * 6) { least = d; best = new double[] { (pa.getX() + po.getX()) / 2, (pa.getY() + po.getY()) / 2, d - Math.sqrt(3) * R }; }
    }
    return best;
  }
  /** A name of several words over two lines, broken at the space nearest its middle (null: one word, or already two). */
  static String twoLines(String t) {
    if (t.contains("\n") || !t.trim().contains(" ")) return null;
    t = t.trim(); int best = -1;
    for (int i = t.indexOf(' '); i >= 0; i = t.indexOf(' ', i + 1)) if (best < 0 || Math.abs(i - t.length() / 2.0) < Math.abs(best - t.length() / 2.0)) best = i;
    return t.substring(0, best) + "\n" + t.substring(best + 1);
  }
  static double width(String t, double cap) { return SheetMap.serifCap(Font.PLAIN, cap).getStringBounds(t, new java.awt.font.FontRenderContext(null, true, true)).getWidth(); }
  /** A level name's centre, moved in so it stays inside the frame. */
  static double inside(String t, double x, double cap, double spacing, Rectangle2D f) {
    double half = width(t, cap) / 2 + spacing * t.length() / 2 + R * 0.1;
    return Math.max(f.getX() + half, Math.min(f.getMaxX() - half, x));
  }
  /** The run of the water through a watercourse hex (as the battlefield turns its name), reading left to right. */
  static double waterAngle(BoardCanvas bc, Hex h) {
    Board b = bc.g().board; Point2D p = bc.centre(h);
    List<Point2D> wet = new ArrayList<>();
    for (Hex n : b.neighbours(h)) if (BoardCanvas.watery(b.terrain(n))) wet.add(bc.centre(n));
    double ang = 0;
    if (wet.size() >= 2) {
      Point2D a = wet.get(0), c = wet.get(1); double best = -1;
      for (int i = 0; i < wet.size(); i++) for (int j = i + 1; j < wet.size(); j++) { double d = wet.get(i).distance(wet.get(j)); if (d > best + 0.5) { best = d; a = wet.get(i); c = wet.get(j); } }
      ang = Math.atan2(c.getY() - a.getY(), c.getX() - a.getX());
    } else if (wet.size() == 1) ang = Math.atan2(wet.get(0).getY() - p.getY(), wet.get(0).getX() - p.getX());
    if (ang > Math.PI / 2 + 1e-6) ang -= Math.PI; else if (ang <= -Math.PI / 2 - 1e-6) ang += Math.PI;
    if (Math.abs(ang - Math.PI / 2) < 1e-6) ang = -Math.PI / 2;
    return ang;
  }

  /** An objective hex (the sheet draws no marker: pointing at it shows the objective, as the painted preview's marker does). */
  static boolean objective(Game gm, Hex h) {
    if (gm == null || h == null) return false;
    for (Scenario.Objective o : gm.scenario.objectives) if (o.hexes.contains(h)) return true;
    return false;
  }

  /**
   * Watercourse joins that do not meet (painted battlefield and setup sheet alike): a tile's exit towards a watercourse
   * hex whose tile has no exit back, or a hex with no tile for its water. Empty: every bend and join lines up.
   */
  static List<String> riverJoins(BoardCanvas bc) {
    List<String> out = new ArrayList<>(); Board b = bc.g().board;
    for (Hex h : b.allHexes()) {
      Object[] rt = bc.riverTile(h); if (rt == null) continue;
      int[] ex = bc.riverExits(h);
      if (ex == null) { out.add(h + " " + b.tile(h) + ": no tile for its watercourse (" + rt[0] + ")"); continue; }
      Point2D p = bc.centre(h);
      for (int e : ex) for (Hex n : b.neighbours(h)) {
        if (BoardCanvas.sideTo(p, bc.centre(n)) != e) continue;
        if (!BoardCanvas.watery(b.tile(n))) continue;   // a river may run into a lake or through a town (Ligny), as on the sheets
        int[] back = bc.riverExits(n); boolean ok = false;
        if (back != null) for (int k : back) if (k == (e + 3) % 6) ok = true;
        if (!ok) out.add(h + " " + rt[0] + " turn " + rt[1] + ": its water runs into " + n + " (" + b.tile(n) + (back == null ? "" : ", " + bc.riverTile(n)[0] + " turn " + bc.riverTile(n)[1]) + ") with no water back");
      }
    }
    return out;
  }

  /**
   * What the setup sheet cannot draw for a game (empty: everything): a terrain tile, river tile or sticker whose art is
   * missing, a Leader with no name, a side with no name for its ribbon. The harness's SheetSweep runs it over every
   * scenario.
   */
  static List<String> check(Game gm) {
    List<String> out = new ArrayList<>();
    Board b = gm.board;
    for (Hex h : b.allHexes()) {
      Terrain t = b.tile(h);
      String tile = BoardCanvas.tileFor(t);
      if (tile == null && t != Terrain.CLEAR && !BoardCanvas.watery(t)) out.add(h + " " + t + ": no tile");
      if (tile != null && Art.get(tile) == null) out.add(h + " " + t + ": no art " + tile);
    }
    for (Map.Entry<Hex, String[]> e : gm.scenario.riverTiles.entrySet()) if (Art.get(e.getValue()[0]) == null) out.add(e.getKey() + " river tile " + e.getValue()[0] + ": no art");
    for (Piece p : gm.pieces()) {
      if (p.gone || p.hex == null || !b.onBoard(p.hex)) continue;
      if (!p.isLeader() && sticker(p) == null) out.add(p.hex + " " + p.nation + " " + p.type.code + ": no sticker");
      if (p.isLeader() && !BoardCanvas.genericLeader(p) && I18n.piece(gm, p).trim().isEmpty()) out.add(p.hex + " Leader with no name");
    }
    for (Side sd : Side.values()) if (ScenarioBrowser.army(gm.scenario, sd).isEmpty()) out.add(sd + ": no side name for the ribbon");
    return out;
  }
}

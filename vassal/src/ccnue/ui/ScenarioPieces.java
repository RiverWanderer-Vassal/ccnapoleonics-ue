// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.ui.Tip;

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
import javax.swing.*;

/**
 * The scenario chooser's Game pieces list (Mark, 10 Nov 2026; condensed, 11 Nov 2026: "Icon xNumber ... spaced on same
 * row (new row per army), same for terrain. Mouseover give more details - eg (british leader block) x 2 - mouseover names
 * the leaders"). What the scenario needs on the table, counted from the scenario itself (so it always matches the map):
 * for each side a heading, then one row per army: each unit type's sticker with its count, and the army's Leader block
 * with the number of Leaders; then a row of terrain: each tile with its count, the watercourse pieces by shape and the
 * field works. A row wraps when it is wider than the pane. Hovering a piece names it (the Leaders by name).
 * Every unit and Leader is shown as its block (Mark, 11 Nov 2026: "all blocks or all labels ... leaders as blocks"), all
 * drawn at one scale, so each keeps its true proportion (artillery wider, Leaders taller); a Garrison as its counter.
 * The list can be saved as a text file ({@link #text}).
 */
final class ScenarioPieces extends JComponent implements Scrollable {
  static final Color INK = new Color(0x2b2418), SOFT = new Color(0x6b5a37), RULE = new Color(0xc9b88f), PAPER = new Color(0xfffdf6);
  /** One piece in a row: a picture (or text), how many, and its hover text. */
  static final class Entry {
    final BufferedImage pic; String text; final int count; final String tip;
    /** A block: drawn at the blocks' one scale (its true size against the others), not fitted to the row. */
    boolean block;
    Entry(BufferedImage pic, String text, int count, String tip) { this.pic = pic; this.text = text; this.count = count; this.tip = tip; }
    Entry asBlock() { block = pic != null; return this; }
    /** A terrain tile: drawn half as large again as the list's pictures (Mark, 12 Nov 2026). */
    boolean tile;
    Entry asTile() { tile = pic != null; return this; }
    /** The hex whose card (unit, Leader or terrain alone) pops up over it, and which card ("U", "L", "T"); null: its text. */
    Hex hex; String card;
    Entry card(Hex h, String kind) { hex = h; card = kind; return this; }
    /** Its name in the text list, and (Leaders) their names. */
    String name; List<String> names;
    Entry named(String n) { name = n; if (pic == null && text == null) text = n; return this; }   // a picture missing: its name
  }
  /** A side's heading (big) or a row: its title at the left and its pieces. */
  static final class Group {
    final String title; final Color colour; final boolean big; final List<Entry> entries = new ArrayList<>();
    /** The terrain heading of a battle with field works: carries the "List field works apart" tick. */
    boolean fwChoice;
    Group(String title, Color colour, boolean big) { this.title = title; this.colour = colour; this.big = big; }
  }
  final List<Group> groups = new ArrayList<>();

  /** Draws the piece cards for the hover (the battlefield's own cards, from the scenario's opening position). */
  BoardCanvas probe;
  ScenarioPieces() {
    setOpaque(true); setBackground(PAPER); ToolTipManager.sharedInstance().registerComponent(this);
    // a piece's player aid card pops up over it, as on the battlefield (Mark, 12 Nov 2026: "mouse-overs should give the
    // popup player aid for the piece as defined in the scenario"); the markers keep their hover text
    addMouseMotionListener(new java.awt.event.MouseMotionAdapter() { @Override public void mouseMoved(java.awt.event.MouseEvent ev) { setCursor(Cursor.getPredefinedCursor(onChip(ev.getPoint()) ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR)); hoverCard(ev); } });
    addMouseListener(new java.awt.event.MouseAdapter() {
      @Override public void mouseExited(java.awt.event.MouseEvent ev) { hovered = null; Magnifier.hide(); }
      @Override public void mousePressed(java.awt.event.MouseEvent ev) {   // the "List field works apart" tick
        if (!SwingUtilities.isLeftMouseButton(ev) || !onChip(ev.getPoint())) return;
        fwApart = !fwApart; show(shown); changed();
      }
    });
  }
  Entry hovered;
  static final String CHIP = "fw-apart";
  /** The point (on screen) is on the "List field works apart" tick. */
  boolean onChip(Point screenLocal) {
    List<Object[]> at = new ArrayList<>(); Graphics2D g = measure(); try { layout(g, logicalW(getWidth()), at); } finally { g.dispose(); }
    Point p = new Point((int) (screenLocal.x / zoom), (int) (screenLocal.y / zoom));
    for (Object[] o : at) if (CHIP.equals(o[0]) && ((Rectangle) o[1]).contains(p)) return true;
    return false;
  }
  /** The tick's width at the list's font: its box and its words. */
  int chipW(FontMetrics fm) { return 14 + 5 + fm.stringWidth(chipText) + 4; }
  /** The tick's words and hover text: field works, bridges or both (Mark, 18 Dec 2026: bridges listed apart too). */
  String chipText = "", chipTip = "";
  Entry entryAt(Point screenLocal) {
    List<Object[]> at = new ArrayList<>(); Graphics2D g = measure(); try { layout(g, logicalW(getWidth()), at); } finally { g.dispose(); }
    Point p = new Point((int) (screenLocal.x / zoom), (int) (screenLocal.y / zoom));
    for (Object[] o : at) if (o[0] instanceof Entry && ((Rectangle) o[1]).contains(p)) return (Entry) o[0];
    return null;
  }
  void hoverCard(java.awt.event.MouseEvent ev) {
    Entry e = entryAt(ev.getPoint());
    if (e == hovered) return;
    hovered = e; Magnifier.hide();
    if (e == null || e.hex == null || probe == null) return;
    JComponent c = cardFor(e);
    if (c == null) return;
    Point sp = new Point(ev.getPoint()); SwingUtilities.convertPointToScreen(sp, this);
    Magnifier.show(this, e, c, new Point(sp.x + 18, sp.y + 12));
  }
  /** An entry's hover card. */
  JComponent cardFor(Entry e) {
    // over a terrain tile: only the piece, its official name and how many; no place name or one hex's effects (a
    // river's can differ from hex to hex) (Mark, 18 Dec 2026)
    if ("T".equals(e.card)) return Magnifier.piece(null, null, "<html><b>" + e.name.replace("&", "&amp;").replace("<", "&lt;") + "</b> &nbsp;×" + e.count + "</html>", null, e.pic, null);
    JComponent c = e.names != null ? Magnifier.piece(null, e.pic, "<html>" + e.tip + "</html>")
        : probe.typeCard(e.hex, e.card);
    return c;
  }

  /** The pieces of a scenario's opening position. */
  Game shown;
  void show(Game g) {
    shown = g; groups.clear();
    if (g != null) build(g);
    revalidate(); repaint();
  }

  static String unitName(Piece p) { return I18n.text().rawOr("unitname." + p.nation.name() + "." + p.type.code, p.type.name); }
  static String nationName(Nation n) { return I18n.text().rawOr("nation." + n.name(), n.name()); }

  void build(Game g) {
    for (Side sd : new Side[] { Side.TOP, Side.BOTTOM }) {
      Object[] rb = SetupSheet.ribbon(g, sd);
      Color c = (Color) rb[1]; if (c.equals(Color.WHITE)) c = INK;
      // units by army, the commonest army first, each army's types the commonest first; its Leaders at the row's end
      Map<Nation, Map<String, Integer>> by = new LinkedHashMap<>(); Map<String, Piece> sample = new HashMap<>();
      Map<Nation, List<Piece>> leaders = new LinkedHashMap<>();
      int units = 0, nl = 0;
      for (Piece p : g.pieces()) {
        if (p.side != sd || p.gone || p.hex == null || !g.board.onBoard(p.hex)) continue;
        if (p.isLeader()) { nl++; leaders.computeIfAbsent(p.nation, k -> new ArrayList<>()).add(p); continue; }
        units++;
        by.computeIfAbsent(p.nation, k -> new LinkedHashMap<>()).merge(p.type.code, 1, Integer::sum);
        sample.putIfAbsent(p.nation + "." + p.type.code, p);
      }
      groups.add(new Group(rb[0] + " — " + I18n.t("ui.pieces.units", units) + (nl > 0 ? " · " + I18n.t("ui.pieces.leaders", nl) : ""), c, true));
      List<Nation> armies = new ArrayList<>(by.keySet());
      for (Nation n : leaders.keySet()) if (!armies.contains(n)) armies.add(n);
      armies.sort((a, b) -> by.getOrDefault(b, Collections.emptyMap()).values().stream().mapToInt(i -> i).sum() - by.getOrDefault(a, Collections.emptyMap()).values().stream().mapToInt(i -> i).sum());
      for (Nation n : armies) {
        Group gr = new Group(nationName(n), c, false); groups.add(gr);
        List<Map.Entry<String, Integer>> l = new ArrayList<>(by.getOrDefault(n, Collections.emptyMap()).entrySet());
        l.sort((a, b) -> b.getValue() - a.getValue());
        for (Map.Entry<String, Integer> t : l) {
          Piece p = sample.get(n + "." + t.getKey());
          String code = SetupSheet.code(p, false);
          String tip = I18n.t("ui.pieces.count", t.getValue(), unitName(p) + " (" + code + ")");
          BufferedImage blk = p.type.code.equals("GAR") ? null : Art.get("mini_" + BoardCanvas.artName(p) + ".png");
          gr.entries.add((blk != null ? new Entry(blk, null, t.getValue(), tip).asBlock() : new Entry(SetupSheet.sticker(p), null, t.getValue(), tip)).named(unitName(p) + " (" + code + ")").card(p.hex, "U"));
        }
        List<Piece> ls = leaders.get(n);
        if (ls != null) {
          List<String> names = new ArrayList<>(); int generic = 0;
          for (Piece x : ls) { if (BoardCanvas.genericLeader(x)) generic++; else names.add(I18n.piece(g, x)); }
          if (generic > 0) names.add(I18n.t("ui.pieces.count", generic, I18n.t("ui.pieces.leader")));
          gr.entries.add(new Entry(Art.get("mini_" + BoardCanvas.prefix(n) + "_LDR.png"), null, ls.size(),
              "<b>" + I18n.t("ui.pieces.leadersOf", nationName(n), ls.size()) + "</b><br>" + String.join("<br>", names)).asBlock().named(I18n.t("ui.pieces.leader")).card(ls.get(0).hex, "L"));
          gr.entries.get(gr.entries.size() - 1).names = names;
        }
      }
      // the side's markers and counters: Iron Will, Battalion Mass, Conscripts (a Garrison is a unit: in its army's row)
      Group mk = new Group(I18n.t("ui.pieces.markers"), c, false);
      int iw = g.scenario.ironWill.getOrDefault(sd, 0);
      if (iw > 0) { String t = I18n.t("ui.pieces.ironWill"); mk.entries.add(new Entry(null, t, iw, I18n.t(g.scenario.ironWillPrussian.contains(sd) ? "ui.notes.ironWillPrussian" : "ui.notes.ironWill", iw)).named(t)); }
      int bm = g.battalionMassFree(sd);
      if (bm > 0) { String t = I18n.t("ui.pieces.battalionMass"); mk.entries.add(new Entry(null, t, bm, I18n.t("ui.pieces.count", bm, I18n.t("ui.notes.battalionMass"))).named(t)); }
      int cs = 0; for (Piece p : g.pieces()) if (p.side == sd && !p.gone && p.hex != null && g.board.onBoard(p.hex) && (p.conscript || p.conscriptMarker)) cs++;
      if (cs > 0) { String t = I18n.t("ui.pieces.conscripts"); mk.entries.add(new Entry(Art.get("marker_conscript.png"), t, cs, I18n.t("ui.pieces.count", cs, t)).named(t)); }
      Piece tr = null; int tn = 0; for (Piece p : g.pieces()) if (p.side == sd && !p.gone && p.hex != null && g.board.onBoard(p.hex) && BoardCanvas.trained(p)) { tn++; tr = p; }
      if (tn > 0) { String t = I18n.t("ui.pieces.trained"); mk.entries.add(new Entry(BoardCanvas.markerArt(tr), t, tn, I18n.t("ui.pieces.count", tn, t)).named(t)); }   // NC01: the Army of Extremadura
      if (!mk.entries.isEmpty()) groups.add(mk);
    }
    // the terrain: the tiles by kind, the watercourse pieces by the shape each hex takes, the field works. Field works
    // are GMT's tiles: a Hill with 2-sided Field Works is its own tile, so by default each kind is listed by the terrain
    // under it and how many hexsides it covers (Mark, 18 Dec 2026: "Inventory of Fieldworks Terrain needs to itemise by
    // type of terrain e.g. Hill with 2-sided Fieldworks"); with "List field works apart" the hills go with the hills and
    // the field works are counted by their sides alone ("2-sided FW x 3, 4-sided x 2").
    BoardCanvas bc = BoardCanvas.probe(g, 800, false); probe = bc;
    Map<String, int[]> tiles = new LinkedHashMap<>(); Map<String, String> files = new HashMap<>(); Map<String, Hex> where = new HashMap<>();
    // field works: kind -> count, its picture (the first such hex's own tile), its name and its hex
    Map<String, int[]> fw = new LinkedHashMap<>(); Map<String, BufferedImage> fwPic = new HashMap<>(); Map<String, String> fwName = new HashMap<>();
    // the tick is offered only when some field works stand on a tile other than Clear (Mark, 18 Dec 2026); without it
    // the field works are listed with the terrain
    boolean fwOnTerrain = false;
    for (Hex h : g.board.allHexes()) if (!g.board.fieldWorks(h).isEmpty() && BoardCanvas.tileFor(g.board.tile(h)) != null) fwOnTerrain = true;
    boolean apart = fwApart && fwOnTerrain;
    // bridges too (Mark, 18 Dec 2026): listed apart, the river tile under each counts with the other river tiles
    int bridges = 0; Hex aBridge = null;
    for (Hex h : g.board.allHexes()) { Object[] rt = bc.riverTile(h); if (rt != null && rt[0] != null && ((String) rt[0]).contains("Bridge")) { bridges++; if (aBridge == null) aBridge = h; } }
    boolean brApart = fwApart && bridges > 0;
    chipText = I18n.t(fwOnTerrain && bridges > 0 ? "ui.pieces.fwBridgesApart" : fwOnTerrain ? "ui.pieces.fwApart" : "ui.pieces.bridgesApart");
    chipTip = fwOnTerrain && bridges > 0 ? I18n.t("ui.pieces.fwApartTip") + " " + I18n.t("ui.pieces.bridgesApartTip") : fwOnTerrain ? I18n.t("ui.pieces.fwApartTip") : I18n.t("ui.pieces.bridgesApartTip");
    int hexes = 0;
    for (Hex h : g.board.allHexes()) {
      Terrain t = g.board.tile(h); String f = BoardCanvas.tileFor(t);
      int n = g.board.fieldWorks(h).size();
      boolean any = f != null || n > 0;
      if (n > 0) {
        boolean on = f != null && !apart;   // its own kind: "Hill with 2-sided Field Works"
        String k = (on ? t.name() : "CLEAR") + "/" + n;
        if (!fw.containsKey(k)) {
          List<Point2D> to = new ArrayList<>(); for (Hex x : g.board.fieldWorks(h)) to.add(bc.centre(x));
          fwPic.put(k, fwTile(on ? f : null, BoardCanvas.fwSides(bc.centre(h), to), !apart));
          String sided = I18n.t("ui.pieces.fwSided", n);
          fwName.put(k, on ? I18n.t("ui.pieces.fwOn", I18n.text().rawOr("terrain." + t.name(), t.name()), sided) : sided);
          where.put("FW " + k, h);
        }
        fw.computeIfAbsent(k, x -> new int[1])[0]++;
        if (on) { hexes++; continue; }   // listed with its field works, not with the plain tiles
      }
      if (f != null) { tiles.computeIfAbsent(t.name(), k -> new int[1])[0]++; files.put(t.name(), f); where.putIfAbsent(t.name(), h); }
      if (any) hexes++;
    }
    Map<String, Integer> water = new TreeMap<>(Comparator.comparingInt(ScenarioPieces::waterOrder));
    for (Hex h : g.board.allHexes()) { Object[] rt = bc.riverTile(h); if (rt != null && rt[0] != null) { String k = ((String) rt[0]).replace(".png", ""); if (brApart) k = k.replace("Bridge", ""); water.merge(k, 1, Integer::sum); where.putIfAbsent(k, h); hexes++; } }
    Group th = new Group(I18n.t("ui.pieces.terrain", hexes), INK, true); th.fwChoice = fwOnTerrain || bridges > 0; groups.add(th);
    Group tg = new Group("", INK, false); groups.add(tg);
    List<Map.Entry<String, int[]>> tl = new ArrayList<>(tiles.entrySet()); tl.sort((a, b) -> b.getValue()[0] - a.getValue()[0]);
    for (Map.Entry<String, int[]> e : tl) { String n = I18n.text().rawOr("terrain." + e.getKey(), e.getKey()); tg.entries.add(new Entry(Art.get(files.get(e.getKey())), null, e.getValue()[0], I18n.t("ui.pieces.count", e.getValue()[0], n)).named(n).asTile().card(where.get(e.getKey()), "T")); }
    for (Map.Entry<String, Integer> e : water.entrySet()) { String n = I18n.text().rawOr("ui.pieces.tile." + e.getKey().replace("tile_", ""), e.getKey()); tg.entries.add(new Entry(Art.get(e.getKey() + ".png"), null, e.getValue(), I18n.t("ui.pieces.count", e.getValue(), n)).named(n).asTile().card(where.get(e.getKey()), "T")); }
    // the field works last: on their own row when listed apart, by their sides; else by kind, the commonest first
    List<String> fk = new ArrayList<>(fw.keySet());
    if (apart) fk.sort(Comparator.comparingInt(k -> Integer.parseInt(k.substring(k.indexOf('/') + 1))));
    else fk.sort((a, b) -> fw.get(b)[0] - fw.get(a)[0]);
    Group fg = apart ? new Group(I18n.t("ui.pieces.fwRow"), INK, false) : tg;
    for (String k : fk) { int n = fw.get(k)[0]; fg.entries.add(new Entry(fwPic.get(k), null, n, I18n.t("ui.pieces.count", n, fwName.get(k))).named(fwName.get(k)).asTile().card(where.get("FW " + k), "T")); }
    if (apart && !fg.entries.isEmpty()) groups.add(fg);
    if (brApart) {   // the bridges on their own row, the bridge alone without its river
      Group bg = new Group(I18n.t("ui.pieces.bridgeRow"), INK, false); String n = I18n.t("ui.pieces.tile.RiverBridge");
      bg.entries.add(new Entry(bridgePiece(), null, bridges, I18n.t("ui.pieces.count", bridges, n)).named(n).asTile().card(aBridge, "T"));
      groups.add(bg);
    }
  }
  static BufferedImage bridgePiece;
  /** GMT's bridge cut from its river tile: its grey stonework, what joins it that is neither grass nor water, and a little of the river. */
  static BufferedImage bridgePiece() {
    if (bridgePiece != null) return bridgePiece;
    BufferedImage t = Art.get("tile_RiverBridge.png"); if (t == null) return null;
    int w = t.getWidth(), h = t.getHeight();
    boolean[][] m = new boolean[h][w]; int[][] c = new int[h][w];
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
      int p = t.getRGB(x, y); c[y][x] = p; int a = p >>> 24, r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
      int mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
      m[y][x] = a > 128 && mx < 200 && (mx - mn) < 0.22 * Math.max(mx, 1);
    }
    for (int it = 0; it < 4; it++) {   // grow into the bridge's edges and shadow, never into grass or water
      boolean[][] n = new boolean[h][]; for (int y = 0; y < h; y++) n[y] = m[y].clone();
      for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) {
        if (m[y][x] || !(m[y - 1][x] || m[y + 1][x] || m[y][x - 1] || m[y][x + 1])) continue;
        int p = c[y][x], a = p >>> 24, r = (p >> 16) & 255, g = (p >> 8) & 255, b = p & 255;
        if (a > 128 && Math.max(r, Math.max(g, b)) < 215 && !(g > r + 12 && g >= b - 5) && !(b > r + 15)) n[y][x] = true;
      }
      m = n;
    }
    // a short stretch of its river either side, fading out, so it reads as a bridge (Mark, 18 Dec 2026)
    double sx = 0; int sn = 0; for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (m[y][x]) { sx += x; sn++; }
    double cx = sn > 0 ? sx / sn : w / 2.0, half = w * 0.29, fade = w * 0.077;
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
      int p = c[y][x];
      if (m[y][x]) { im.setRGB(x, y, p); continue; }
      int a = p >>> 24, r = (p >> 16) & 255, b = p & 255; double d = Math.abs(x - cx);
      if (a > 128 && b > r + 15 && d <= half) im.setRGB(x, y, ((int) (255 * Math.min(1, (half - d) / fade)) << 24) | (p & 0xffffff));
    }
    return bridgePiece = im;
  }
  /** List the field works apart from the terrain under them (kept for the Vassal session once set, as the zoom). */
  static boolean fwApart;
  /** A Field Works tile's picture: GMT's earthwork on the given sides over the terrain's tile (null: Clear, the Field
   *  Works tile's own green). */
  static BufferedImage fwTile(String tileFile, boolean[] sides) { return fwTile(tileFile, sides, true); }
  /** ground false: the earthwork alone, no tile under it (the field works listed apart; Mark, 18 Dec 2026). */
  static BufferedImage fwTile(String tileFile, boolean[] sides, boolean ground) {
    int w = 163, h = 188;
    BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = im.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    BufferedImage base = tileFile == null ? null : Art.get(tileFile);
    if (base != null) g.drawImage(base, 0, 0, w, h, null);
    Point2D c = new Point2D.Double(w / 2.0, h / 2.0);
    if (!BoardCanvas.fieldWorksTile(g, c, h / 2.0, sides, ground && base == null)) {   // no art: the stand-in earthwork
      if (base == null && ground) { g.setColor(new Color(0x9fbf5a)); g.fill(SheetMap.hex(c, h / 2.0)); }
      for (int d = 0; d < 6; d++) if (sides[d]) SheetMap.fieldWorks(g, c, d, h / 2.0);
    }
    g.dispose();
    return im;
  }
  /**
   * The list as plain text (Mark, 11 Nov 2026: "best offer an option to export a list (text file) of the components"):
   * the scenario's code and name, then for each side its armies' units by type with their counts, the Leaders by name,
   * and its markers and counters; then the terrain.
   */
  static String text(Game g) {
    ScenarioPieces p = new ScenarioPieces(); p.show(g);
    String nl = System.lineSeparator();
    StringBuilder b = new StringBuilder();
    Scenario sc = g.scenario;
    b.append(I18n.t("ui.pieces.textTitle")).append(nl);
    b.append(sc.code).append("  ").append(sc.name).append(sc.date.isEmpty() ? "" : " (" + sc.date + ")").append(nl);
    if (!sc.collection.isEmpty()) b.append(sc.collection).append(nl);
    for (Group gr : p.groups) {
      if (gr.big) { b.append(nl).append(gr.title).append(nl); continue; }
      if (!gr.title.isEmpty()) b.append("  ").append(gr.title).append(nl);
      String in = gr.title.isEmpty() ? "  " : "    ";
      for (Entry e : gr.entries) {
        if (e.names != null) {   // the Leaders, by name
          b.append(in).append(I18n.t("ui.pieces.leadersOf", gr.title, e.count)).append(':').append(nl);
          for (String n : e.names) b.append(in).append("  ").append(n).append(nl);
        } else b.append(in).append(String.format("%3d", e.count)).append(" × ").append(e.name != null ? e.name : e.text).append(nl);
      }
    }
    return b.toString();
  }
  /** Save the scenario's list as a UTF-8 text file the player chooses. */
  static void save(Component parent, Game g) {
    if (g == null) return;
    java.io.File f = ccue.ui.FilePicker.save(parent, I18n.t("ui.pieces.saveTitle"), null,
      (g.scenario.code + " " + g.scenario.name).replaceAll("[\\\\/:*?\"<>|]", "").trim() + " - " + I18n.t("ui.pieces.fileName") + ".txt");
    if (f == null) return;
    if (!f.getName().contains(".")) f = new java.io.File(f.getParentFile(), f.getName() + ".txt");
    try { java.nio.file.Files.write(f.toPath(), text(g).getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
    catch (Exception ex) { JOptionPane.showMessageDialog(parent, I18n.t("ui.pieces.saveFailed", ex.getMessage()), I18n.t("ui.pieces.saveTitle"), JOptionPane.WARNING_MESSAGE); }
  }
  static int waterOrder(String t) {
    String[] o = { "tile_River", "tile_RiverBend", "tile_RiverEnd", "tile_RiverY", "tile_RiverYRight", "tile_RiverFork", "tile_RiverFord", "tile_RiverBendFord", "tile_RiverBridge", "tile_RiverBendBridge" };
    int i = Arrays.asList(o).indexOf(t); return i < 0 ? 99 + t.hashCode() % 50 : i;
  }

  // ---------------------------------------------------------------- layout and painting
  /** Margins, row height, picture height (stickers the same height, as GMT prints them: artillery wider), heading
   *  height, the gap between pieces and the width of a row's title. */
  static final int PAD = 12, ROW = 46, PIC = 30, HEAD = 28, GAP = 10, TITLE = 84;
  /** The blocks' one scale: a cavalry or artillery block (122 pixels high in the art) 32 high, so a Leader's block (152)
   *  is 40 and an infantry block (102) 27, as they stand on the table. */
  static final double BLOCK = 32 / 122.0;
  /** A piece's picture width: a block at the blocks' scale; else at the list's picture height (a hex tile as wide as it
   *  is high; a counter by its own shape). */
  static int picW(Entry e) {
    if (e.pic == null) return 0;
    if (e.block) return (int) Math.round(e.pic.getWidth() * BLOCK);
    int ph = e.tile ? TILE : PIC;
    double k = ph / (double) e.pic.getHeight();
    return (int) Math.round(Math.min(e.pic.getWidth() * k, ph * 1.6));
  }
  /** A piece's picture height (see picW). */
  static int picH(Entry e) { return e.pic == null ? 0 : e.block ? (int) Math.round(e.pic.getHeight() * BLOCK) : Math.min(e.tile ? TILE : PIC, (int) Math.round(e.pic.getHeight() * picW(e) / (double) e.pic.getWidth())); }
  /** Terrain tiles half as large again as the other pictures (Mark, 12 Nov 2026), and their row as tall as it needs. */
  static final int TILE = 45;
  static int rowH(Group gr) { int h = ROW; for (Entry e : gr.entries) h = Math.max(h, picH(e) + 10); return h; }
  /** Lays the list out for a width: each heading's and piece's box, and the height used. */
  int layout(Graphics2D g, int w, List<Object[]> out) {
    Font base = font(); FontMetrics fm = g.getFontMetrics(base.deriveFont(Font.BOLD));
    int y = PAD;
    for (Group gr : groups) {   // a title too long for its place wraps and the group grows (core "Wrap, never truncate")
      if (gr.big) {
        FontMetrics bm = g.getFontMetrics(base.deriveFont(Font.BOLD, base.getSize2D() + 3));
        int cw = gr.fwChoice ? chipW(g.getFontMetrics(base)) + 12 : 0;   // the tick at the heading's right
        int hh = HEAD + (TextFit.count(bm, gr.title, w - 2 * PAD - cw) - 1) * bm.getHeight();
        if (out != null) out.add(new Object[] { gr, new Rectangle(PAD, y, w - 2 * PAD - cw, hh) });
        if (out != null && cw > 0) {   // about ten letters right of the heading (Mark, 18 Dec 2026), at the right if it can't
          int cx = PAD + bm.stringWidth(gr.title) + 10 * g.getFontMetrics(base).charWidth('n');
          if (cx + cw - 12 > w - PAD) cx = w - PAD - cw + 12;
          out.add(new Object[] { CHIP, new Rectangle(cx, y + 2, cw - 12, HEAD - 6) });
        }
        y += hh + 6; continue;
      }
      int x0 = PAD + (gr.title.isEmpty() ? 0 : TITLE), x = x0, rh = rowH(gr), top = y;
      Object[] title = null;
      if (out != null && !gr.title.isEmpty()) out.add(title = new Object[] { gr, new Rectangle(PAD, y, TITLE - 6, rh) });
      for (Entry e : gr.entries) {
        int ew = (e.pic != null ? picW(e) : fm.stringWidth(e.text) + 6) + 4 + fm.stringWidth("×" + e.count);
        if (x > x0 && x + ew > w - PAD) { x = x0; y += rh; }
        if (out != null) out.add(new Object[] { e, new Rectangle(x, y, ew, rh) });
        x += ew + GAP;
      }
      int th = gr.title.isEmpty() ? 0 : TextFit.count(fm, gr.title, TITLE - 6) * fm.getHeight() + 4;
      y = Math.max(y + rh, top + th);
      if (title != null) ((Rectangle) title[1]).height = y - top;
      y += 2;
    }
    return y + PAD;
  }
  Font font() { return getFont() != null ? getFont() : new Font(Font.SANS_SERIF, Font.PLAIN, 12); }
  Graphics2D measure() { return new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics(); }
  /** The list's zoom (Mark, 11 Nov 2026: "Need zoom / centre button for inventory"): 1 as laid out; the fit button picks
   *  the largest zoom at which the whole list fits the pane's height. */
  /** Kept for the VASSAL session once set: every scenario's list opens at it (Mark, 12 Nov 2026: "inventory zoom levels
   *  should persist once set"). */
  static double zoom = 1;
  static final double MIN = 0.5, MAX = 3;
  /** Told when the zoom or the scroll position changes, so the zoom buttons can grey out what would do nothing. */
  Runnable onChange;
  int logicalW(int w) { return (int) Math.max(300, w / zoom); }
  boolean canZoomIn() { return zoom < MAX - 1e-6; }
  boolean canZoomOut() { return zoom > MIN + 1e-6; }
  void zoomBy(double k) { zoom = Math.max(MIN, Math.min(MAX, zoom * k)); changed(); }
  /** The largest zoom at which the whole list fits the pane (the pane's height and width). */
  double fitValue() {
    int vw = getParent() instanceof JViewport ? getParent().getWidth() : getWidth(), vh = getParent() instanceof JViewport ? getParent().getHeight() : getHeight();
    if (vw <= 0 || vh <= 0) return zoom;
    Graphics2D g = measure();
    try { double best = MIN; for (double z = MIN; z <= MAX + 0.001; z += 0.05) if (layout(g, (int) Math.max(300, vw / z), null) * z <= vh) best = z; return Math.round(best * 100) / 100.0; } finally { g.dispose(); }
  }
  /** Scrolled away from the top. */
  boolean scrolled() { return getParent() instanceof JViewport && ((JViewport) getParent()).getViewPosition().y > 0; }
  /** Re-centre: fit the list to the pane and bring it back into view; nothing to do when it already is (greyed). */
  boolean canFit() { return Math.abs(fitValue() - zoom) > 0.005 || scrolled(); }
  void fitZoom() {
    zoom = fitValue();
    if (getParent() instanceof JViewport) ((JViewport) getParent()).setViewPosition(new Point(0, 0));
    changed();
  }
  void changed() { revalidate(); repaint(); if (onChange != null) SwingUtilities.invokeLater(onChange); }
  @Override public Dimension getPreferredSize() {
    int w = getParent() instanceof JViewport ? getParent().getWidth() : Math.max(getWidth(), 600);
    Graphics2D g = measure(); try { return new Dimension(w, (int) Math.ceil(layout(g, logicalW(w), null) * zoom)); } finally { g.dispose(); }
  }
  /** Hover text for the markers; a piece has its card instead (hoverCard). */
  @Override public String getToolTipText(java.awt.event.MouseEvent ev) {
    List<Object[]> at = new ArrayList<>(); Graphics2D g = measure(); try { layout(g, logicalW(getWidth()), at); } finally { g.dispose(); }
    Point p = new Point((int) (ev.getX() / zoom), (int) (ev.getY() / zoom));
    for (Object[] o : at) if (CHIP.equals(o[0]) && ((Rectangle) o[1]).contains(p)) return Tip.wrap(chipTip);
    for (Object[] o : at) if (o[0] instanceof Entry && ((Rectangle) o[1]).contains(p)) { if (((Entry) o[0]).hex != null && probe != null) return null; String t = ((Entry) o[0]).tip; return Tip.wrap(t != null && t.indexOf('<') >= 0 && !t.regionMatches(true, 0, "<html>", 0, 6) ? "<html>" + t + "</html>" : t); }   // its bold and line breaks shown, not as text
    return null;
  }
  @Override protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    g.setColor(getBackground()); g.fillRect(0, 0, getWidth(), getHeight());
    g.scale(zoom, zoom);
    List<Object[]> at = new ArrayList<>(); layout(g, logicalW(getWidth()), at);
    Font base = font();
    for (Object[] o : at) {
      Rectangle r = (Rectangle) o[1];
      if (o[0] instanceof Group) {
        Group gr = (Group) o[0];
        g.setFont(base.deriveFont(Font.BOLD, gr.big ? base.getSize2D() + 3 : base.getSize2D())); g.setColor(gr.big ? gr.colour : SOFT);
        FontMetrics fm = g.getFontMetrics(); String t = gr.title; int n = TextFit.count(fm, t, r.width);
        TextFit.draw(g, t, r.x, gr.big ? r.y + fm.getAscent() + 4 : n == 1 ? r.y + (Math.min(r.height, rowH(gr)) + fm.getAscent() - fm.getDescent()) / 2 : r.y + fm.getAscent() + 2, r.width, -1);
        if (gr.big) { g.setColor(RULE); g.drawLine(r.x, r.y + r.height, logicalW(getWidth()) - PAD, r.y + r.height); }
        continue;
      }
      if (CHIP.equals(o[0])) {   // a tick box and its words, as a check box
        g.setFont(base); FontMetrics fm = g.getFontMetrics(); int by = r.y + (r.height - 13) / 2;
        g.setColor(PAPER); g.fillRoundRect(r.x, by, 13, 13, 3, 3); g.setColor(SOFT); g.drawRoundRect(r.x, by, 13, 13, 3, 3);
        if (fwApart) { g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(INK); g.drawPolyline(new int[] { r.x + 3, r.x + 6, r.x + 11 }, new int[] { by + 7, by + 10, by + 3 }, 3); g.setStroke(new BasicStroke(1f)); }
        g.setColor(INK); g.drawString(chipText, r.x + 19, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
        continue;
      }
      Entry e = (Entry) o[0];
      int px = r.x, pw;
      g.setFont(base.deriveFont(Font.BOLD)); FontMetrics fm = g.getFontMetrics();
      if (e.pic != null) {   // each picture on the row's middle line
        pw = picW(e); int h = picH(e);
        g.drawImage(e.pic, px, r.y + (r.height - h) / 2, pw, h, null);
      } else { g.setColor(INK); g.drawString(e.text, px, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2); pw = fm.stringWidth(e.text) + 6; }
      g.setColor(INK); g.drawString("×" + e.count, px + pw + 4, r.y + (r.height + fm.getAscent() - fm.getDescent()) / 2);
    }
    g.dispose();
  }
  @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
  @Override public int getScrollableUnitIncrement(Rectangle v, int o, int d) { return 20; }
  @Override public int getScrollableBlockIncrement(Rectangle v, int o, int d) { return Math.max(20, v.height - 40); }
  @Override public boolean getScrollableTracksViewportWidth() { return true; }
  @Override public boolean getScrollableTracksViewportHeight() { return false; }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.ui.SheetMap;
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
final class ScenarioPieces extends ccue.ui.PiecesList {   // the list itself: core PiecesList (from this class, core v0.157.0)
  /** Draws the piece cards for the hover (the battlefield's own cards, from the scenario's opening position). */
  BoardCanvas probe;
  // a piece's player aid card pops up over it, as on the battlefield (Mark, 12 Nov 2026: "mouse-overs should give the
  // popup player aid for the piece as defined in the scenario"); the markers keep their hover text
  @Override protected boolean hasCards() { return probe != null; }
  @Override protected void showCard(Entry e, JComponent c, Point screen) { Magnifier.show(this, e, c, screen); }
  @Override protected void hideCard() { Magnifier.hide(); }
  @Override protected boolean chipOn() { return fwApart; }
  @Override protected void chipPressed() { fwApart = !fwApart; show(shown); }   // the "List field works apart" tick
  /** An entry's hover card. */
  @Override protected JComponent cardFor(Entry e) {
    // over a terrain tile: only the piece, its official name and how many; no place name or one hex's effects (a
    // river's can differ from hex to hex) (Mark, 18 Dec 2026)
    if ("T".equals(e.card)) return Magnifier.piece(null, null, "<html><b>" + e.name.replace("&", "&amp;").replace("<", "&lt;") + "</b> &nbsp;×" + e.count + "</html>", null, e.pic, null);
    JComponent c = e.names != null ? Magnifier.piece(null, e.pic, "<html>" + e.tip + "</html>")
        : probe.typeCard((Hex) e.at, e.card);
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
    Scenario sc = g.scenario;
    List<String> head = new ArrayList<>(Arrays.asList(I18n.t("ui.pieces.textTitle"), sc.code + "  " + sc.name + (sc.date.isEmpty() ? "" : " (" + sc.date + ")")));
    if (!sc.collection.isEmpty()) head.add(sc.collection);
    return p.text(head, (title, n) -> I18n.t("ui.pieces.leadersOf", title, n));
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
}

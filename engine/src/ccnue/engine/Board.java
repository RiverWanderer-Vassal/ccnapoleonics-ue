// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;

import java.util.*;

/**
 * Hex battlefield. Coordinates are (col,row), 1-based, row 1 at the top. Odd rows hold {@code cols} hexes,
 * even rows {@code cols-1}, offset half a hex right (the standard CCN board: 13 x 9).
 * Internally a "doubled" x is used: x = 2c-1 on odd rows, 2c on even rows.
 */
public final class Board {

  public enum Terrain {
    CLEAR("Clear"), FOREST("Forest"), HILL("Hill"), RUGGED_HILL("Rugged Hill"), TOWN("Town"),
    RIVER("River"), FORDABLE_RIVER("Fordable River"), BRIDGE("Bridge"), SAND_QUARRY("Sand Quarry"),
    MARSH("Marsh"), CHURCH("Church"), FORD("Ford"), ORCHARD("Orchard"),
    // tiles that play exactly as another tile (Terrain Tile Effects Chart): walled farm = church, walled garden = forest
    // (+ ignore 1 flag), lake = river (prohibited)
    // windmill = town (a Building type hex, 2026 Terrain Chart; a rule that says "town" means a Town tile only)
    WALLED_FARM("Walled Farm"), WALLED_GARDEN("Walled Garden"), LAKE("Lake"), WINDMILL("Windmill"),
    /** 2026 Terrain Tile Effects Chart: stops movement, -1 battling into (Infantry and Artillery in melee only) and out, does
     *  not block line of sight, no square; plays as a Marsh that Artillery may enter (EPIC13 Eylau). */
    FROZEN_LAKE("Frozen Lake"),
    /** 2026 Terrain Tile Effects Chart: as a Church, but a unit in it may ignore 2 flags (A311 Schloss, Q105, ANSWERS_1112). */
    CASTLE("Castle");
    public final String label; Terrain(String l) { label = l; }
    /** The tile whose rules this one follows. */
    public Terrain rules() { return this == WALLED_FARM ? CHURCH : this == WALLED_GARDEN ? FOREST : this == LAKE ? RIVER : this == WINDMILL ? TOWN : this == FROZEN_LAKE ? MARSH : this == CASTLE ? CHURCH : this; }
  }

  public static final class Hex implements Comparable<Hex> {
    public final int c, r;
    private Hex(int c, int r) { this.c = c; this.r = r; }
    public int x() { return (r % 2 == 1) ? 2 * c - 1 : 2 * c; }
    @Override public boolean equals(Object o) { return o instanceof Hex && ((Hex) o).c == c && ((Hex) o).r == r; }
    @Override public int hashCode() { return c * 131 + r; }
    @Override public String toString() { return c + "," + r; }
    @Override public int compareTo(Hex o) { return r != o.r ? Integer.compare(r, o.r) : Integer.compare(c, o.c); }
  }

  /** Every hex, one instance each, made up front: two array reads per lookup and safe from any thread (core
   *  v0.33.0 HexTable; the computer player, the seat bots and line of sight run on workers, and the HashMap filled by
   *  computeIfAbsent that was here is not safe across threads). The range covers the largest board (two Grand Battle
   *  boards side by side) with a margin for the off-board probes; anything further comes from a concurrent map. */
  private static final ccue.engine.HexTable<Hex> HEXES = new ccue.engine.HexTable<>(-4, 64, -4, 40, Hex::new);
  public static Hex hex(int c, int r) { return HEXES.get(c, r); }
  public static Hex parse(String s) { String[] p = s.trim().split(","); return hex(Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim())); }

  public final int cols, rows;
  /** Section boundaries in doubled-x: left section x <= leftMax, centre leftMin..rightMax ... see sectionsOf. */
  private final int leftEdgeX, rightEdgeX;
  private final Map<Hex, Terrain> terrain = new HashMap<>();
  private final Map<Hex, String> labels = new HashMap<>();
  /** Field works: hex -> set of neighbour hexes whose shared hexside is fortified. */
  private final Map<Hex, Set<Hex>> fieldWorks = new HashMap<>();

  /** Grand Battle boards: the halving lines of the three corps' sections (doubled x), screen left to right. */
  private final int[] sub;
  public Board(int cols, int rows) { this(cols, rows, null); }
  /**
   * grand: on a Grand Battle board (26 or 28 wide), the five dotted lines in doubled x, screen left to right - halving
   * line, corps line, halving line, corps line, halving line (the extended maps draw them where their battle needs:
   * Borodino 9 19 28 37 47, Waterloo 9 17 26 35 43). Null: the board's usual lines.
   */
  public Board(int cols, int rows, int[] grand) {
    this.cols = cols; this.rows = rows;
    if (cols >= 26) {
      int[] l = grand != null && grand.length == 5 ? grand : cols == 26 ? new int[] { 9, 17, 26, 35, 43 } : new int[] { 9, cols - 9, cols, cols + 9, 2 * cols - 9 };
      leftEdgeX = l[1]; rightEdgeX = l[3]; sub = new int[] { l[0], l[2], l[4] }; return;
    }
    sub = new int[0];
    // Standard 13-wide board: dotted lines run between odd-row cols 4|5 and 9|10 (doubled x 8 and 18),
    // cutting through even-row hexes 4 and 9 (x = 8, 18).
    // The EPIC board (20 x 11): the lines run through the long-row hexes 7 and 14 (doubled x 13 and 27).
    if (cols == 20) { leftEdgeX = 13; rightEdgeX = 27; return; }
    // The wide Breakthrough board (17 x 13, MD18 Waterloo, MM07 Hohenlinden): the lines run through the long-row hexes 6
    // and 12 (doubled x 11 and 23), as printed on the Community maps. The deep one (13 x 17) keeps the standard lines.
    if (cols == 17) { leftEdgeX = 11; rightEdgeX = 23; return; }
    // The Grand Battle board (26 x 11): six sections. The corps lines (two sections each) run at doubled x 17 and 35
    // (long-row hexes 9 and 18); the lines splitting each corps' two sections at 9, 26 and 43 (long-row hex 5, short-row
    // hex 13, long-row hex 22). Measured from the Epic v4 module's Grand Battle map.
    int third = (cols - 1) / 3; // 4 for 13
    leftEdgeX = 2 * third;            // 8
    rightEdgeX = 2 * (cols - third);  // 18 for 13
  }
  /** Doubled x of the two dotted section lines. */
  public int[] sectionLines() { return new int[] { leftEdgeX, rightEdgeX }; }
  public boolean isEpic() { return cols >= 20; }
  /** The Grand Battle board: each of the three sections (one per Corps Commander) is in two halves. */
  public boolean isGrand() { return cols >= 26; }
  /** Doubled x of the lines halving each section on the Grand Battle board (empty on other boards). */
  public int[] subLines() { return sub.clone(); }
  /**
   * Grand Battle board: the halves of a section a hex lies in, from a player's point of view: 0 = the half on his left,
   * 1 = the half on his right (a hex on the halving line is in both). Empty when the hex is not in that section.
   */
  public Set<Integer> halves(Hex h, Side side, Flank f) {
    Set<Integer> r = new TreeSet<>();
    if (!isGrand() || !flanks(h, side).contains(f)) return r;
    int x = h.x(), mid = subLines()[f == Flank.CENTER ? 1 : (f == Flank.LEFT) == (side == Side.BOTTOM) ? 0 : 2];
    boolean screenLeft = x <= mid, screenRight = x >= mid;
    // the BOTTOM player's left is the screen's left; the TOP player faces down the board
    if (side == Side.BOTTOM) { if (screenLeft) r.add(0); if (screenRight) r.add(1); }
    else { if (screenRight) r.add(0); if (screenLeft) r.add(1); }
    return r;
  }

  public boolean onBoard(Hex h) {
    if (h.r < 1 || h.r > rows || h.c < 1) return false;
    return h.c <= ((h.r % 2 == 1) ? cols : cols - 1);
  }
  /**
   * The hex's label in Memoir '44's scheme (BGA; Mark, 6 Nov 2026): a letter for the column, capital on the full rows and
   * small on the rows between them, and the row counted from the bottom edge (A1 is the bottom left hex, a2 the hex above
   * and to its right). Beyond 26 columns the letters run on as AA, AB…
   */
  public String coord(Hex h) {
    int i = h.c - 1; String col = "";
    do { col = (char) ('A' + i % 26) + col; i = i / 26 - 1; } while (i >= 0);
    return (h.r % 2 == 1 ? col : col.toLowerCase(java.util.Locale.ROOT)) + (rows - h.r + 1);
  }
  public List<Hex> allHexes() {
    List<Hex> l = new ArrayList<>();
    for (int r = 1; r <= rows; r++) for (int c = 1; c <= ((r % 2 == 1) ? cols : cols - 1); c++) l.add(hex(c, r));
    return l;
  }

  /** The terrain a hex plays as (see {@link Terrain#rules()}). */
  public Terrain terrain(Hex h) { return terrain.getOrDefault(h, Terrain.CLEAR).rules(); }
  /** The tile actually printed on a hex (for names, pictures and the few rules that tell them apart). */
  public Terrain tile(Hex h) { return terrain.getOrDefault(h, Terrain.CLEAR); }
  public void setTerrain(Hex h, Terrain t) { if (t == Terrain.CLEAR) terrain.remove(h); else terrain.put(h, t); }
  public String label(Hex h) { return labels.get(h); }
  public void setLabel(Hex h, String s) { labels.put(h, s); features = null; }
  /** Kinds of terrain that form one named feature when their hexes touch (Mark, 4 Nov 2026: every hex of the Goldbach and
   *  its streams is "(Goldbach)"): watercourses (with their bridges and fords), lakes, woods, hills, marshes, orchards. */
  static int featureClass(Terrain t) {
    switch (t) {
      case RIVER: case FORDABLE_RIVER: case BRIDGE: case FORD: return 1;
      case LAKE: case FROZEN_LAKE: return 2; case FOREST: return 3; case HILL: case RUGGED_HILL: return 4;
      case MARSH: return 5; case ORCHARD: return 6;
      // a place of two or more building hexes (Mark, 10 Nov 2026, Issy: Chatillon's three town hexes, the Séminaire
      // Saint-Sulpice's walled garden and church): the unnamed hexes take the name of the nearest named one
      case TOWN: case WINDMILL: case CHURCH: case WALLED_FARM: case WALLED_GARDEN: case CASTLE: return 7;
      default: return 0;
    }
  }
  private Map<Hex, String> features;
  /** The name of the natural feature a hex is part of: the label on it, or on the nearest labelled hex of the same
   *  feature (contiguous hexes of the same kind); null when it has none. Buildings next to each other form one place. */
  /** Names a scenario gives a feature hex by hex (GX01: the Kolocha and the Semenovka meet, so the nearest label would not do). */
  public final Map<Hex, String> featureNames = new HashMap<>();
  public String feature(Hex h) {
    if (featureNames.containsKey(h)) return featureNames.get(h);
    if (features == null) {
      Map<Hex, String> f = new HashMap<>();
      for (Hex start : allHexes()) {
        int k = featureClass(tile(start)); if (k == 0 || f.containsKey(start)) continue;
        List<Hex> comp = new ArrayList<>(); Deque<Hex> q = new ArrayDeque<>(); Set<Hex> seen = new HashSet<>(); q.add(start); seen.add(start);
        while (!q.isEmpty()) { Hex x = q.poll(); comp.add(x); for (Hex n : neighbours(x)) if (!seen.contains(n) && featureClass(tile(n)) == k) { seen.add(n); q.add(n); } }
        List<Hex> named = new ArrayList<>(); for (Hex x : comp) if (labels.get(x) != null && !labels.get(x).isEmpty()) named.add(x);
        if (named.isEmpty()) { for (Hex x : comp) f.put(x, null); continue; }
        for (Hex x : comp) { Hex best = null; int bd = Integer.MAX_VALUE; for (Hex y : named) { int d = distance(x, y); if (d < bd) { bd = d; best = y; } } f.put(x, labels.get(best)); }
      }
      features = f;
    }
    return features.get(h);
  }
  /** The building hexes of a place that a labelled hex names: its contiguous buildings, when it is their only name and
   *  there are two or more (the name is drawn across them: Mark, 10 Nov 2026, Elviña at Corunna); else null. */
  public List<Hex> placeHexes(Hex h) {
    if (featureClass(tile(h)) != 7 || labels.get(h) == null) return null;
    List<Hex> comp = new ArrayList<>(); Deque<Hex> q = new ArrayDeque<>(); Set<Hex> seen = new HashSet<>(); q.add(h); seen.add(h);
    while (!q.isEmpty()) { Hex x = q.poll(); comp.add(x); for (Hex n : neighbours(x)) if (!seen.contains(n) && featureClass(tile(n)) == 7) { seen.add(n); q.add(n); } }
    for (Hex x : comp) if (x != h && !x.equals(h) && labels.get(x) != null && !labels.get(x).isEmpty()) return null;
    return comp.size() > 1 ? comp : null;
  }
  public void addFieldWorks(Hex h, Hex facing) { fieldWorks.computeIfAbsent(h, k -> new HashSet<>()).add(facing); }
  public boolean fieldWorksBetween(Hex h, Hex from) { Set<Hex> s = fieldWorks.get(h); return s != null && s.contains(from); }
  public boolean hasFieldWorks(Hex h) { return fieldWorks.containsKey(h); }
  /**
   * Is x in front of the Field Works on h (the Field Works Facing diagrams of the 2026 Terrain chart; Mark, 18 Nov 2026)?
   * The area in front is bounded by the lines running out from the two ends of the works to the board edge, each in the
   * direction of the next hexside without works: a hex is in front when its direction from h is less than 60 degrees
   * from that of a Field Works hexside; a hex exactly along a boundary line (60 degrees) is behind. Two sides cover 180
   * degrees, three 240, four 300.
   * It is not a line of sight test: Field Works do not block line of sight. Uses the board's doubled-width coordinates
   * (neighbours at x +-2, or x +-1 with r +-1): screen x = x * sqrt(3) / 2, y = r * 3 / 2.
   */
  public boolean fieldWorksFront(Hex h, Hex x) {
    Set<Hex> s = fieldWorks.get(h);
    if (s == null || x == null || x.equals(h)) return false;
    double vx = (x.x() - h.x()) * Math.sqrt(3) / 2, vy = (x.r - h.r) * 1.5, vl = Math.hypot(vx, vy);
    for (Hex n : s) {
      double nx = (n.x() - h.x()) * Math.sqrt(3) / 2, ny = (n.r - h.r) * 1.5, nl = Math.hypot(nx, ny);
      double cos = (vx * nx + vy * ny) / (vl * nl);
      if (cos > 0.5 + 1e-9) return true;   // less than 60 degrees
    }
    return false;
  }
  /** Rules OFF: the field works on this hex taken away. */
  public void removeFieldWorks(Hex h) { fieldWorks.remove(h); }

  /** The neighbour across a hexside named by screen direction (E, NE, NW, W, SW, SE); rows may run off the board. */
  public static Hex step(Hex h, String dir) {
    int x = h.x(), r = h.r;
    switch (dir) {
      case "E": x += 2; break; case "W": x -= 2; break;
      case "NE": x += 1; r -= 1; break; case "NW": x -= 1; r -= 1; break;
      case "SE": x += 1; r += 1; break; case "SW": x -= 1; r += 1; break;
      default: throw new IllegalArgumentException("Bad direction " + dir);
    }
    if (x < 1 && r % 2 == 1) return null;
    return fromX(x, r);
  }
  /** Terrain, labels, feature names and field works as another board has them (a game begun before a battle-notes
   *  correction plays the scenario's older map: SCEN_1115). */
  void copyMap(Board o) {
    terrain.clear(); terrain.putAll(o.terrain); labels.clear(); labels.putAll(o.labels); featureNames.clear(); featureNames.putAll(o.featureNames);
    features = null; copyFieldWorks(o);
  }
  void copyFieldWorks(Board o) { fieldWorks.clear(); for (Map.Entry<Hex, Set<Hex>> e : o.fieldWorks.entrySet()) fieldWorks.put(e.getKey(), new HashSet<>(e.getValue())); }
  /** Fortified hexsides of a hex (the neighbours across them). */
  public Set<Hex> fieldWorks(Hex h) { return fieldWorks.getOrDefault(h, Collections.emptySet()); }
  public static Hex fromX(int x, int r) { return hex((r % 2 == 1) ? (x + 1) / 2 : x / 2, r); }

  public List<Hex> neighbours(Hex h) {
    int x = h.x(); List<Hex> l = new ArrayList<>(6);
    int[][] d = { {-2, 0}, {2, 0}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1} };
    for (int[] dd : d) {
      int nx = x + dd[0], nr = h.r + dd[1];
      if (nr < 1 || nr > rows || nx < 1) continue;
      if (((nr % 2 == 1) && nx % 2 == 0) || ((nr % 2 == 0) && nx % 2 == 1)) continue;
      Hex n = fromX(nx, nr);
      if (onBoard(n)) l.add(n);
    }
    return l;
  }
  public boolean adjacent(Hex a, Hex b) { return distance(a, b) == 1; }
  public static int distance(Hex a, Hex b) {
    int dy = Math.abs(a.r - b.r), dx = Math.abs(a.x() - b.x());
    return dy + Math.max(0, (dx - dy) / 2);
  }
  /**
   * sideways: (PF02 London) the battle is played from left to right: the TOP side's baseline is the right edge, the BOTTOM
   * side's the left edge; each side retreats toward its own edge, and the sections are the board's thirds from top to
   * bottom (North, Middle, South), Left = North, Center = Middle, Right = South for both players.
   */
  public boolean sideways;
  /** Neighbours one row nearer the given side's baseline (sideways: each neighbour nearer that side's edge). */
  public List<Hex> rearNeighbours(Hex h, Side side) {
    List<Hex> l = new ArrayList<>();
    if (sideways) { for (Hex n : neighbours(h)) if (side == Side.TOP ? n.x() > h.x() : n.x() < h.x()) l.add(n); return l; }
    for (Hex n : neighbours(h)) if (n.r == h.r + side.homeStep()) l.add(n);
    return l;
  }
  /** How many lines of hexes lie between h and the side's baseline (0: on it). Sideways: columns from that side's edge. */
  public int depth(Hex h, Side side) {
    if (!sideways) return Math.abs(h.r - baselineRow(side));
    return side == Side.TOP ? (2 * cols - 1 - h.x()) / 2 : (h.x() - 1) / 2;
  }
  public boolean isBaseline(Hex h, Side side) { if (sideways) return depth(h, side) == 0; return side == Side.TOP ? h.r == 1 : h.r == rows; }
  public int baselineRow(Side side) { return side == Side.TOP ? 1 : rows; }

  /** Screen sections: 0 = screen-left, 1 = centre, 2 = screen-right. A hex cut by a dotted line is in two. */
  public EnumSet<Section> screenSections(Hex h) {
    if (sideways) { int t = Math.max(1, rows / 3); return EnumSet.of(h.r <= t ? Section.SCREEN_LEFT : h.r <= rows - t ? Section.CENTRE : Section.SCREEN_RIGHT); }   // PF02: North, Middle, South
    int x = h.x(); EnumSet<Section> s = EnumSet.noneOf(Section.class);
    if (x <= leftEdgeX) s.add(Section.SCREEN_LEFT);
    if (x >= leftEdgeX && x <= rightEdgeX) s.add(Section.CENTRE);
    if (x >= rightEdgeX) s.add(Section.SCREEN_RIGHT);
    // On the standard board the lines are at even x (through short-row hexes); on the EPIC board at odd x (long rows).
    return s;
  }
  public enum Section { SCREEN_LEFT, CENTRE, SCREEN_RIGHT }
  public enum Flank { LEFT, CENTER, RIGHT }

  /** Sections of a hex from a player's point of view (TOP player faces down, so his left is screen right). */
  public EnumSet<Flank> flanks(Hex h, Side side) {
    EnumSet<Flank> f = EnumSet.noneOf(Flank.class);
    for (Section s : screenSections(h)) {
      if (sideways) { f.add(s == Section.SCREEN_LEFT ? Flank.LEFT : s == Section.CENTRE ? Flank.CENTER : Flank.RIGHT); continue; }   // PF02: the same for both players
      if (s == Section.CENTRE) f.add(Flank.CENTER);
      else if ((s == Section.SCREEN_LEFT) == (side == Side.BOTTOM)) f.add(Flank.LEFT);
      else f.add(Flank.RIGHT);
    }
    return f;
  }

  // ---- geometry for line of sight (pointy-top hexes, unit size) ----
  public static double[] centre(Hex h) { return new double[] { h.x() * Math.sqrt(3) / 2.0, h.r * 1.5 }; }
  /** Hex containing a point, or null if off board. */
  public Hex hexAt(double px, double py) {
    // brute force over nearby candidates (boards are small)
    int r0 = (int) Math.round(py / 1.5);
    Hex best = null; double bd = 1e9;
    for (int r = r0 - 1; r <= r0 + 1; r++) {
      if (r < 1 || r > rows) continue;
      int maxc = (r % 2 == 1) ? cols : cols - 1;
      for (int c = 1; c <= maxc; c++) {
        double[] ce = centre(hex(c, r));
        double d = (ce[0] - px) * (ce[0] - px) + (ce[1] - py) * (ce[1] - py);
        if (d < bd) { bd = d; best = hex(c, r); }
      }
    }
    if (best == null) return null;
    // outside the board's outer hex boundary?  Nearest-centre test: if nearest centre is farther than hex radius, off-board.
    return bd <= 1.0 + 1e-9 ? best : null;
  }
}

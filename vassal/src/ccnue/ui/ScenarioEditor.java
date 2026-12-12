// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.Board;
import ccnue.engine.Board.Hex;
import ccnue.engine.Board.Terrain;
import ccnue.engine.Game;
import ccnue.engine.Scenario;
import ccnue.engine.ScenarioWriter;
import ccnue.engine.Types;
import ccnue.engine.Types.Nation;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.Function;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * New scenario (Mark, 20 Nov 2026: "a new scenario from the scenario browser ... only for full module"; the full editor
 * with terrain): the scenario's own text edited with tools on its battlefield. A click with the chosen tool paints
 * terrain, places a unit or a Leader, names a hex or clears it; the header and each side's settings are fields; the
 * whole text stays open to edit under Scenario text…. Save writes it to the player's own folder, listed under My
 * scenarios (the same as Save scenario). Every change is read back by the scenario reader, so what is saved plays.
 */
public final class ScenarioEditor extends JDialog {
  /** Writes a finished scenario's text; returns where it went (or throws). */
  public interface Saver { String save(String code, String text) throws Exception; }

  /** A blank battlefield: the standard board, two sides, five banners. */
  public static final String BLANK = "code: NEW\nname: New scenario\ndate: \nboard: 13 9\n"
      + "side: TOP Allies BRITISH cards=5\nside: BOTTOM French FRENCH cards=5 first\nbanners: 5\n";

  final List<String> lines = new ArrayList<>();
  final Saver saver; final String designer;
  final JLabel board = new JLabel(); final JLabel status = new JLabel(" ");
  BoardCanvas probe; Game shown; int imgW = 900;
  final JComboBox<String> tool = new JComboBox<>();
  final JComboBox<Terrain> terrainBox = new JComboBox<>(Terrain.values());
  final JComboBox<Side> sideBox = new JComboBox<>(Side.values());
  final JComboBox<Nation> nationBox = new JComboBox<>(Nation.values());
  final JComboBox<Types.UnitType> typeBox = new JComboBox<>();
  final JTextField leaderName = new JTextField(12);
  final JTextField nameF = new JTextField(20), dateF = new JTextField(14), byF = new JTextField(14);
  final JComboBox<String> sizeBox = new JComboBox<>(new String[] { "13 9", "20 11", "28 11" });
  final JSpinner banners = new JSpinner(new SpinnerNumberModel(5, 1, 30, 1));
  final Map<Side, JTextField> sideName = new EnumMap<>(Side.class), commander = new EnumMap<>(Side.class);
  final Map<Side, JComboBox<Nation>> sideNation = new EnumMap<>(Side.class);
  final Map<Side, JSpinner> cards = new EnumMap<>(Side.class);
  final Map<Side, JRadioButton> first = new EnumMap<>(Side.class);
  boolean loading;

  static final String T_TERRAIN = "terrain", T_WATER = "water", T_UNIT = "unit", T_LEADER = "leader", T_LABEL = "label", T_ERASE = "erase";

  // ------------------------------------------------------------------ watercourses (Mark, 22 Nov 2026)
  // "you need more input from the designer about the piece to be place at each step. Also, the Ford is a specific piece
  // (check out the terrain chart! - straight and bend). each watercourse may have specific rules ... they can be set as
  // the river tiles are selected and then replicated for further similar tiles in the same watercourse e.g. a river might
  // be fordable and contain fordable tile pieces which themselves have a different special rule - e.g. see GX01 Borodino."
  /** The watercourse pieces of the terrain chart: straight, bend, ford (straight and bend), bridge (straight and bend),
   *  end, the two Ys and the fork. */
  static final String[] PIECES = { "tile_River.png", "tile_RiverBend.png", "tile_RiverFord.png", "tile_RiverBendFord.png", "tile_RiverBridge.png",
      "tile_RiverBendBridge.png", "tile_RiverEnd.png", "tile_RiverY.png", "tile_RiverYRight.png", "tile_RiverFork.png" };
  static boolean isFord(String piece) { return piece.contains("Ford"); }
  static boolean isBridge(String piece) { return piece.contains("Bridge"); }
  /** A named watercourse: its kind (river or fordable river), its hexes, its own rule and its fords' rule (null: the chart). */
  static final class Course {
    final String name; Terrain kind; final LinkedHashSet<String> hexes = new LinkedHashSet<>(); String rule, fordRule;
    Course(String name, Terrain kind) { this.name = name; this.kind = kind; }
    @Override public String toString() { return name.replace('_', ' '); }
  }
  final Map<String, Course> courses = new LinkedHashMap<>();
  final JComboBox<Course> courseBox = new JComboBox<>();
  final JComboBox<Terrain> kindBox = new JComboBox<>(new Terrain[] { Terrain.FORDABLE_RIVER, Terrain.RIVER });
  final JComboBox<WaterRules.Entry> ruleBox = new JComboBox<>(), fordRuleBox = new JComboBox<>();
  final ButtonGroup pieceGroup = new ButtonGroup(); String piece = PIECES[0];
  boolean courseLoading;

  public ScenarioEditor(Window owner, String text, String designer, Saver saver) {
    super(owner, I18n.t("ui.editor.title"), ModalityType.MODELESS);
    this.saver = saver; this.designer = designer == null ? "" : designer;
    for (String l : text.replace("\r", "").split("\n")) lines.add(l);
    setDefaultCloseOperation(DISPOSE_ON_CLOSE);
    JPanel root = new JPanel(new BorderLayout(8, 8)); root.setBorder(new EmptyBorder(8, 8, 8, 8)); setContentPane(root);
    root.add(header(), BorderLayout.NORTH);
    root.add(tools(), BorderLayout.WEST);
    board.setHorizontalAlignment(SwingConstants.CENTER); board.setVerticalAlignment(SwingConstants.TOP);
    JScrollPane sp = new JScrollPane(board); sp.setBorder(BorderFactory.createLineBorder(new Color(0x8c7a52)));
    root.add(sp, BorderLayout.CENTER);
    JPanel south = new JPanel(new BorderLayout(8, 0));
    south.add(status, BorderLayout.CENTER);
    JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
    JButton textB = new ccue.ui.ReadableButton(I18n.t("ui.editor.text")); textB.setToolTipText(Tip.wrap(I18n.t("ui.editor.textTip"))); textB.addActionListener(e -> editText());
    JButton saveB = new ccue.ui.ReadableButton(I18n.t("ui.editor.save")); saveB.addActionListener(e -> save());
    JButton closeB = new ccue.ui.ReadableButton(I18n.t("ui.editor.close")); closeB.addActionListener(e -> dispose());
    btns.add(textB); btns.add(saveB); btns.add(closeB);
    south.add(btns, BorderLayout.EAST);
    root.add(south, BorderLayout.SOUTH);
    board.addMouseListener(new MouseAdapter() {
      @Override public void mousePressed(MouseEvent e) { click(e); }
    });
    loadFields(); render(); loadCourses();
    setSize(Math.min(1400, Toolkit.getDefaultToolkit().getScreenSize().width - 40), Math.min(860, Toolkit.getDefaultToolkit().getScreenSize().height - 60));
    setLocationRelativeTo(owner);
  }

  // ------------------------------------------------------------------ the panels

  JComponent header() {
    JPanel p = new JPanel(new GridBagLayout()); GridBagConstraints c = new GridBagConstraints(); c.insets = new Insets(2, 4, 2, 4); c.anchor = GridBagConstraints.WEST;
    c.gridy = 0; c.gridx = 0;
    add(p, c, I18n.t("ui.scenario.name"), nameF); add(p, c, I18n.t("ui.editor.date"), dateF); add(p, c, I18n.t("ui.scenario.designer"), byF);
    add(p, c, I18n.t("ui.editor.size"), sizeBox); add(p, c, I18n.t("ui.editor.banners"), banners);
    ButtonGroup fg = new ButtonGroup();
    for (Side s : new Side[] { Side.TOP, Side.BOTTOM }) {
      c.gridy++; c.gridx = 0;
      JLabel l = new JLabel(I18n.t(s == Side.TOP ? "ui.editor.top" : "ui.editor.bottom")); l.setFont(l.getFont().deriveFont(Font.BOLD)); c.gridx = 0; p.add(l, c);
      JTextField sn = new JTextField(10); sideName.put(s, sn); JComboBox<Nation> nb = new JComboBox<>(Nation.values()); nb.setRenderer(nationRenderer()); sideNation.put(s, nb);
      JSpinner cs = new JSpinner(new SpinnerNumberModel(5, 1, 10, 1)); cards.put(s, cs);
      JTextField cm = new JTextField(12); commander.put(s, cm);
      JRadioButton fr = new JRadioButton(I18n.t("ui.editor.first")); fg.add(fr); first.put(s, fr);
      c.gridx = 1; sn.setToolTipText(I18n.t("ui.editor.sideName")); p.add(sn, c); c.gridx++; add(p, c, I18n.t("ui.editor.army"), nb); add(p, c, I18n.t("ui.editor.cards"), cs); add(p, c, I18n.t("ui.editor.commander"), cm);
      p.add(fr, c); c.gridx++;
    }
    for (JTextField f : new JTextField[] { nameF, dateF, byF }) f.getDocument().addDocumentListener(docChange());
    for (Side s : Side.values()) { sideName.get(s).getDocument().addDocumentListener(docChange()); commander.get(s).getDocument().addDocumentListener(docChange());
      sideNation.get(s).addActionListener(e -> fieldsChanged()); cards.get(s).addChangeListener(e -> fieldsChanged()); first.get(s).addActionListener(e -> fieldsChanged()); }
    sizeBox.addActionListener(e -> fieldsChanged()); banners.addChangeListener(e -> fieldsChanged());
    return p;
  }
  static void add(JPanel p, GridBagConstraints c, String label, JComponent f) { p.add(new JLabel(label), c); c.gridx++; p.add(f, c); c.gridx++; }
  javax.swing.event.DocumentListener docChange() {
    return new javax.swing.event.DocumentListener() {
      public void insertUpdate(javax.swing.event.DocumentEvent e) { fieldsChanged(); }
      public void removeUpdate(javax.swing.event.DocumentEvent e) { fieldsChanged(); }
      public void changedUpdate(javax.swing.event.DocumentEvent e) { fieldsChanged(); }
    };
  }

  JComponent tools() {
    JPanel p = new JPanel(); p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
    String[] ids = { T_TERRAIN, T_WATER, T_UNIT, T_LEADER, T_LABEL, T_ERASE };
    for (String id : ids) tool.addItem(id);
    tool.setRenderer(new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) { return super.getListCellRendererComponent(l, I18n.t("ui.editor.tool." + v), i, s, f); }
    });
    terrainBox.setRenderer(new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) { return super.getListCellRendererComponent(l, v == null ? "" : I18n.text().rawOr("terrain." + ((Terrain) v).name(), ((Terrain) v).name()), i, s, f); }
    });
    nationBox.addActionListener(e -> fillTypes()); fillTypes();
    nationBox.setRenderer(nationRenderer());
    sideBox.setRenderer(new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) { return super.getListCellRendererComponent(l, v == null ? "" : I18n.t(v == Side.TOP ? "ui.editor.top" : "ui.editor.bottom"), i, s, f); }
    });
    typeBox.setRenderer(new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
        Types.UnitType t = (Types.UnitType) v; return super.getListCellRendererComponent(l, t == null ? "" : t.code + "  " + I18n.text().rawOr("unit." + t.nation.name() + "." + t.code, t.name), i, s, f);
      }
    });
    leaderName.setText(I18n.t("ui.editor.leaderDefault"));
    for (Component x0 : new Component[] { new JLabel(I18n.t("ui.editor.tool")), tool, Box.createVerticalStrut(8), new JLabel(I18n.t("ui.editor.terrain")), terrainBox, Box.createVerticalStrut(8),
        waterPanel(), Box.createVerticalStrut(8),
        new JLabel(I18n.t("ui.editor.side")), sideBox, new JLabel(I18n.t("ui.editor.nation")), nationBox, new JLabel(I18n.t("ui.editor.unit")), typeBox, new JLabel(I18n.t("ui.editor.leaderName")), leaderName,
        Box.createVerticalStrut(10), new JLabel("<html><div style='width:170px'>" + I18n.t("ui.editor.howTo") + "</div></html>") }) { JComponent x = (JComponent) x0; x.setAlignmentX(0f); if (!(x instanceof JLabel) && !(x instanceof Box.Filler)) x.setMaximumSize(new Dimension(220, x.getPreferredSize().height)); p.add(x); }
    p.setPreferredSize(new Dimension(250, 10));
    JScrollPane sp = new JScrollPane(p, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
    sp.setBorder(null); sp.setPreferredSize(new Dimension(266, 10)); p.setPreferredSize(null);
    return sp;
  }

  /** The watercourse tool's settings: which watercourse, its kind and rules, and the piece to lay. */
  JComponent waterPanel() {
    JPanel w = new JPanel(); w.setLayout(new BoxLayout(w, BoxLayout.Y_AXIS));
    w.setBorder(BorderFactory.createTitledBorder(I18n.t("ui.editor.tool.water")));
    JButton add = new ccue.ui.ReadableButton(I18n.t("ui.editor.courseNew")); add.addActionListener(e -> newCourse());
    kindBox.setRenderer(terrainRenderer());
    for (WaterRules.Entry en : WaterRules.all()) { ruleBox.addItem(en); fordRuleBox.addItem(en); }
    ListCellRenderer<Object> rr = new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
        JLabel c = (JLabel) super.getListCellRendererComponent(l, v, i, s, f);
        if (v instanceof WaterRules.Entry) { WaterRules.Entry en = (WaterRules.Entry) v; c.setToolTipText(en.rule == null ? null : Tip.wrap(en.rule + (en.uses.size() > 1 ? "\n" + String.join(", ", en.uses) : ""))); }
        return c;
      }
    };
    ruleBox.setRenderer(rr); fordRuleBox.setRenderer(rr);
    ruleBox.setPrototypeDisplayValue(WaterRules.all().get(0)); fordRuleBox.setPrototypeDisplayValue(WaterRules.all().get(0));
    courseBox.addActionListener(e -> showCourse());
    kindBox.addActionListener(e -> courseChanged()); ruleBox.addActionListener(e -> courseChanged()); fordRuleBox.addActionListener(e -> courseChanged());
    JPanel pieces = new JPanel(new GridLayout(0, 5, 2, 2));
    for (String pc : PIECES) {
      java.awt.image.BufferedImage im = Art.get(pc);
      JToggleButton b = new ccue.ui.ReadableButton.Toggle(im == null ? new ImageIcon(new java.awt.image.BufferedImage(36, 40, java.awt.image.BufferedImage.TYPE_INT_ARGB)) : new ImageIcon(im.getScaledInstance(36, 40, Image.SCALE_SMOOTH)));
      b.setMargin(new Insets(1, 1, 1, 1)); b.setToolTipText(pieceName(pc));
      b.addActionListener(e -> { piece = pc; tool.setSelectedItem(T_WATER); });
      if (pc.equals(piece)) b.setSelected(true);
      pieceGroup.add(b); pieces.add(b);
    }
    for (Component x0 : new Component[] { new JLabel(I18n.t("ui.editor.course")), courseBox, add, new JLabel(I18n.t("ui.editor.courseKind")), kindBox,
        new JLabel(I18n.t("ui.editor.courseRules")), ruleBox, new JLabel(I18n.t("ui.editor.fordRules")), fordRuleBox,
        new JLabel(I18n.t("ui.editor.piece")), pieces }) {
      JComponent x = (JComponent) x0; x.setAlignmentX(0f); if (!(x instanceof JLabel) && x != pieces) x.setMaximumSize(new Dimension(240, x.getPreferredSize().height)); w.add(x);
    }
    return w;
  }
  static String pieceName(String pc) {
    String base = I18n.text().rawOr(isFord(pc) ? "terrain.FORD" : isBridge(pc) ? "terrain.BRIDGE" : "terrain.RIVER", "");
    String k = pc.replace("tile_River", "").replace(".png", "").replace("Ford", "").replace("Bridge", "");
    return (base + " " + I18n.t("ui.editor.piece." + (k.isEmpty() ? "straight" : k.toLowerCase(Locale.ROOT)))).trim();
  }
  ListCellRenderer<Object> terrainRenderer() {
    return new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) { return super.getListCellRendererComponent(l, v == null ? "" : I18n.text().rawOr("terrain." + ((Terrain) v).name(), ((Terrain) v).name()), i, s, f); }
    };
  }
  /** Asks for a new watercourse's name; it takes the kind and rules now shown. */
  Course newCourse() {
    String nm = JOptionPane.showInputDialog(this, I18n.t("ui.editor.courseAsk"));
    if (nm == null || nm.trim().isEmpty()) return null;
    nm = nm.trim().replaceAll("\\s+", "_");
    Course c = courses.get(nm);
    if (c == null) { c = new Course(nm, (Terrain) kindBox.getSelectedItem()); c.rule = ((WaterRules.Entry) ruleBox.getSelectedItem()).params; c.fordRule = ((WaterRules.Entry) fordRuleBox.getSelectedItem()).params; courses.put(nm, c); courseBox.addItem(c); }
    courseBox.setSelectedItem(c); tool.setSelectedItem(T_WATER);
    return c;
  }
  /** The chosen watercourse's settings in the boxes. */
  void showCourse() {
    Course c = (Course) courseBox.getSelectedItem(); if (c == null) return;
    courseLoading = true;
    try { kindBox.setSelectedItem(c.kind); ruleBox.setSelectedItem(WaterRules.find(c.rule)); fordRuleBox.setSelectedItem(WaterRules.find(c.fordRule)); }
    finally { courseLoading = false; }
  }
  /** The boxes changed: the chosen watercourse takes them, every hex of it (its fords by the fords' rule). */
  void courseChanged() {
    if (courseLoading || loading) return;
    Course c = (Course) courseBox.getSelectedItem(); if (c == null) return;
    Terrain was = c.kind;
    c.kind = (Terrain) kindBox.getSelectedItem();
    c.rule = ((WaterRules.Entry) ruleBox.getSelectedItem()).params; c.fordRule = ((WaterRules.Entry) fordRuleBox.getSelectedItem()).params;
    if (was != c.kind) for (String hx : c.hexes) { String pc = pieceAt(hx); if (pc != null && !isFord(pc) && !isBridge(pc)) { removeHexFrom("terrain", hx); lines.add("terrain: " + c.kind.name() + " " + hx); } }
    writeCourse(c); render();
  }
  String pieceAt(String hx) { for (String l : lines) if (key(l).equals("rivertile")) { String[] w = l.substring(l.indexOf(':') + 1).trim().split("\\s+"); if (w[0].equals(hx)) return String.join(" ", Arrays.copyOfRange(w, 1, w.length - 1)); } return null; }
  int rotAt(String hx) { for (String l : lines) if (key(l).equals("rivertile")) { String[] w = l.substring(l.indexOf(':') + 1).trim().split("\\s+"); if (w[0].equals(hx)) try { return Integer.parseInt(w[w.length - 1]); } catch (NumberFormatException e) { return 0; } } return 0; }
  /** The watercourses in the text: "# course: NAME KIND hexes" lines (the editor's own note of them), then each other
   *  waterrule's name as a watercourse with its hexes (a copy of a published scenario). */
  void loadCourses() {
    courses.clear();
    for (String l : lines) {
      if (!l.trim().startsWith("# course:")) continue;
      String[] w = l.trim().substring(9).trim().split("\\s+"); if (w.length < 2) continue;
      Terrain k; try { k = Terrain.valueOf(w[1]); } catch (IllegalArgumentException e) { k = Terrain.FORDABLE_RIVER; }
      Course c = new Course(w[0], k); for (int i = 2; i < w.length; i++) c.hexes.add(w[i]); courses.put(c.name, c);
    }
    for (String l : lines) {
      if (!key(l).equals("waterrule")) continue;
      String[] w = l.substring(l.indexOf(':') + 1).trim().split("\\s+"); String nm = null; List<String> p = new ArrayList<>(), hx = new ArrayList<>();
      for (String x : w) { if (x.startsWith("name=")) nm = x.substring(5); else if (x.matches("\\d+,\\d+")) hx.add(x); else p.add(x); }
      if (nm == null) continue;
      boolean fords = nm.endsWith("_fords") || nm.endsWith("_ford");
      String base = fords ? nm.substring(0, nm.lastIndexOf('_')) : nm;
      Course c = courses.get(base);
      if (c == null) { c = new Course(base, Terrain.FORDABLE_RIVER); courses.put(base, c); }
      if (fords) c.fordRule = String.join(" ", p); else c.rule = String.join(" ", p);
      c.hexes.addAll(hx);
    }
    if (shown != null) for (Course c : courses.values()) for (String hx : c.hexes) { Terrain t = shown.board.tile(Board.parse(hx)); if (t == Terrain.RIVER || t == Terrain.FORDABLE_RIVER) { c.kind = t; break; } }
    courseLoading = true;
    try { courseBox.removeAllItems(); for (Course c : courses.values()) courseBox.addItem(c); } finally { courseLoading = false; }
    showCourse();
  }
  /** A watercourse's lines written again: its note, its rule on its hexes, its fords' rule on its fords. */
  void writeCourse(Course c) {
    lines.removeIf(l -> l.trim().startsWith("# course: " + c.name + " ") || l.trim().equals("# course: " + c.name));
    lines.removeIf(l -> { if (!key(l).equals("waterrule")) return false; String t = l.substring(l.indexOf(':') + 1).trim(); return t.startsWith("name=" + c.name + " ") || t.startsWith("name=" + c.name + "_fords ") || t.startsWith("name=" + c.name + "_ford "); });
    if (c.hexes.isEmpty()) return;
    lines.add("# course: " + c.name + " " + c.kind.name() + " " + String.join(" ", c.hexes));
    List<String> plain = new ArrayList<>(), fords = new ArrayList<>();
    for (String hx : c.hexes) { String pc = pieceAt(hx); if (pc != null && isBridge(pc)) continue; if (pc != null && isFord(pc)) fords.add(hx); else plain.add(hx); }
    if (c.rule != null && !plain.isEmpty()) lines.add(("waterrule: name=" + c.name + " " + c.rule).trim() + " " + String.join(" ", plain));
    String fr = c.fordRule != null ? c.fordRule : null;
    if (fr != null && !fords.isEmpty()) lines.add(("waterrule: name=" + c.name + "_fords " + fr).trim() + " " + String.join(" ", fords));
  }
  /**
   * Lays the chosen piece on a hex in the chosen watercourse. Clicking the same piece again turns it a sixth; a new piece
   * comes up turned to meet the watercourse hexes beside it as best it can. Its terrain follows the piece: a ford, a
   * bridge, or the watercourse's own kind.
   */
  void layWater(Hex h) {
    String hx = h.toString();
    Course c = (Course) courseBox.getSelectedItem();
    if (c == null) { c = newCourse(); if (c == null) return; }
    String was = pieceAt(hx);
    int rot = piece.equals(was) ? (rotAt(hx) + 1) % 6 : bestTurn(h, piece);
    removeHexFrom("terrain", hx); removeLines("rivertile", hx);
    lines.add("terrain: " + (isFord(piece) ? Terrain.FORD : isBridge(piece) ? Terrain.BRIDGE : c.kind).name() + " " + hx);
    lines.add("rivertile: " + hx + " " + piece + " " + rot);
    for (Course o : courses.values()) if (o != c && o.hexes.remove(hx)) writeCourse(o);
    c.hexes.add(hx); writeCourse(c);
    status.setText(I18n.t("ui.editor.laid", pieceName(piece), c.toString(), rot));
  }
  /** The turn (sixths, as the board draws them) whose exits meet the most watercourse hexes beside h and leave the
   *  fewest exits into dry land. */
  int bestTurn(Hex h, String pc) {
    int[] base = BoardCanvas.tileExits(pc); if (base == null || probe == null || shown == null) return 0;
    java.awt.geom.Point2D p = probe.centre(h); Set<Integer> wet = new HashSet<>();
    for (int[] d : BoardCanvas.NB) {
      int nx = h.x() + d[0], nr = h.r + d[1]; Hex n = Board.fromX(nx, nr);
      if (!shown.board.onBoard(n) || n.x() != nx) continue;
      Terrain t = shown.board.tile(n);
      if (BoardCanvas.watery(t)) wet.add(BoardCanvas.sideTo(p, probe.centre(n)));
    }
    int best = 0, score = Integer.MIN_VALUE;
    for (int r = 0; r < 6; r++) {
      int sc = 0; for (int e : base) sc += wet.contains(Math.floorMod(e + r, 6)) ? 10 : -1;
      if (sc > score) { score = sc; best = r; }
    }
    return best;
  }
  /** Takes a hex out of the watercourses (its water gone). */
  void dryHex(String hx) {
    removeLines("rivertile", hx);
    for (Course o : courses.values()) if (o.hexes.remove(hx)) writeCourse(o);
  }
  static ListCellRenderer<Object> nationRenderer() {
    return new DefaultListCellRenderer() {
      @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) { return super.getListCellRendererComponent(l, v == null ? "" : I18n.text().rawOr("nation." + ((Nation) v).name(), ((Nation) v).label), i, s, f); }
    };
  }
  void fillTypes() {
    Nation n = (Nation) nationBox.getSelectedItem(); typeBox.removeAllItems();
    List<Types.UnitType> l = new ArrayList<>(); for (Types.UnitType t : Types.allTypes()) if (t.nation == n) l.add(t);
    l.sort(Comparator.comparing(t -> t.code));
    for (Types.UnitType t : l) typeBox.addItem(t);
    for (Types.UnitType t : l) if (t.code.equals("LN")) typeBox.setSelectedItem(t);   // Line Infantry first: the commonest
  }

  // ------------------------------------------------------------------ the text

  /** The value of the first line with this key ("board" gives "13 9"), or null. */
  String value(String key) { for (String l : lines) { String k = key(l); if (k.equals(key)) return l.substring(l.indexOf(':') + 1).trim(); } return null; }
  static String key(String l) { int k = l.indexOf(':'); String t = l.trim(); return k < 0 || t.startsWith("#") ? "" : l.substring(0, k).trim().toLowerCase(Locale.ROOT); }
  void setValue(String key, String val) {
    for (int i = 0; i < lines.size(); i++) if (key(lines.get(i)).equals(key)) { lines.set(i, key + ": " + val); return; }
    int at = 0; for (int i = 0; i < lines.size(); i++) if (Arrays.asList("code", "collection", "campaign", "name", "date", "designer", "official", "board").contains(key(lines.get(i)))) at = i + 1;
    lines.add(at, key + ": " + val);
  }
  String sideLine(Side s) { for (String l : lines) if (key(l).equals("side") && l.substring(l.indexOf(':') + 1).trim().startsWith(s.name() + " ")) return l; return null; }

  void loadFields() {
    loading = true;
    try {
      Scenario sc = Scenario.parse(String.join("\n", lines));
      nameF.setText(sc.name); dateF.setText(sc.date); byF.setText(sc.designer.isEmpty() ? designer : sc.designer);
      sizeBox.setSelectedItem(sc.cols + " " + sc.rows); if (!(sc.cols + " " + sc.rows).equals(sizeBox.getSelectedItem())) { sizeBox.addItem(sc.cols + " " + sc.rows); sizeBox.setSelectedItem(sc.cols + " " + sc.rows); }
      banners.setValue(sc.banners);
      for (Side s : Side.values()) {
        sideName.get(s).setText(sc.sideName.getOrDefault(s, "")); sideNation.get(s).setSelectedItem(sc.sideNation.get(s));
        cards.get(s).setValue(sc.cards.getOrDefault(s, 5)); commander.get(s).setText(sc.commander.getOrDefault(s, ""));
        first.get(s).setSelected(sc.first == s);
      }
    } catch (RuntimeException e) { status.setText(I18n.t("ui.editor.bad", e.getMessage())); }
    finally { loading = false; }
  }
  /** The header and side fields written into the text. */
  void fieldsChanged() {
    if (loading) return;
    setValue("name", nameF.getText().trim()); setValue("date", dateF.getText().trim());
    if (!byF.getText().trim().isEmpty()) setValue("designer", byF.getText().trim());
    setValue("board", String.valueOf(sizeBox.getSelectedItem())); setValue("banners", String.valueOf(banners.getValue()));
    for (Side s : Side.values()) {
      String old = sideLine(s); List<String> keep = new ArrayList<>();
      if (old != null) { String[] w = old.substring(old.indexOf(':') + 1).trim().split("\\s+"); for (int i = 3; i < w.length; i++) if (!w[i].startsWith("cards=") && !w[i].equals("first") && !w[i].startsWith("commander=")) keep.add(w[i]); }
      String nm = sideName.get(s).getText().trim().replaceAll("\\s+", "_"); if (nm.isEmpty()) nm = s == Side.TOP ? "Allies" : "French";
      String cm = commander.get(s).getText().trim().replaceAll("\\s+", "_");
      String line = "side: " + s.name() + " " + nm + " " + ((Nation) sideNation.get(s).getSelectedItem()).name() + " cards=" + cards.get(s).getValue()
          + (first.get(s).isSelected() ? " first" : "") + (cm.isEmpty() ? "" : " commander=" + cm) + (keep.isEmpty() ? "" : " " + String.join(" ", keep));
      if (old != null) lines.set(lines.indexOf(old), line); else setValue("side", line.substring(6));
    }
    render();
  }

  // ------------------------------------------------------------------ the battlefield

  void render() {
    try {
      Scenario sc = Scenario.parse(String.join("\n", lines));
      Game g = new Game(sc, new Random(1));
      int w = Math.max(600, Math.min(1100, getWidth() - 300));
      BufferedImage im = BoardCanvas.preview(g, w); probe = BoardCanvas.probe(g, w); shown = g; imgW = w;
      board.setIcon(new ImageIcon(im));
      status.setText(I18n.t("ui.editor.counts", sc.units.size(), sc.leaders.size(), sc.terrain.size()));
    } catch (RuntimeException e) {
      status.setText(I18n.t("ui.editor.bad", String.valueOf(e.getMessage())));
    }
  }
  /** The picture's point under the mouse (the picture is centred in the label). */
  Hex hexAt(MouseEvent e) {
    if (probe == null || board.getIcon() == null) return null;
    int ox = Math.max(0, (board.getWidth() - board.getIcon().getIconWidth()) / 2);
    return probe.hexAtPicture(e.getX() - ox, e.getY());
  }
  void click(MouseEvent e) {
    Hex h = hexAt(e); if (h == null || shown == null || !shown.board.onBoard(h)) return;
    String t = (String) tool.getSelectedItem(); String hx = h.toString();
    if (SwingUtilities.isRightMouseButton(e) && T_WATER.equals(t)) { removeHexFrom("terrain", hx); dryHex(hx); render(); return; }   // the water tool's right-click dries the hex
    if (SwingUtilities.isRightMouseButton(e)) t = T_ERASE;
    switch (t) {
      case T_WATER: {
        if (SwingUtilities.isRightMouseButton(e)) break;
        layWater(h); render(); return;
      }
      case T_TERRAIN: {
        Terrain tr = (Terrain) terrainBox.getSelectedItem();
        removeHexFrom("terrain", hx); dryHex(hx);
        if (tr != Terrain.CLEAR) lines.add("terrain: " + tr.name() + " " + hx);
        break;
      }
      case T_UNIT: {
        Types.UnitType ut = (Types.UnitType) typeBox.getSelectedItem(); if (ut == null) return;
        removePieces("unit", hx);
        lines.add("unit: " + ((Side) sideBox.getSelectedItem()).name() + " " + ut.nation.name() + " " + ut.code + " " + hx);
        break;
      }
      case T_LEADER: {
        String nm = leaderName.getText().trim().replaceAll("\\s+", "_"); if (nm.isEmpty()) nm = "Leader";
        removePieces("leader", hx);
        lines.add("leader: " + ((Side) sideBox.getSelectedItem()).name() + " " + ((Nation) nationBox.getSelectedItem()).name() + " " + nm + " " + hx);
        break;
      }
      case T_LABEL: {
        String cur = shown.scenario.labels.get(h);
        String nm = JOptionPane.showInputDialog(this, I18n.t("ui.editor.labelAsk"), cur == null ? "" : cur);
        if (nm == null) return;
        removeLines("label", hx);
        if (!nm.trim().isEmpty()) lines.add("label: " + hx + " " + nm.trim());
        break;
      }
      default: removePieces("leader", hx); removePieces("unit", hx);
    }
    render();
  }
  /** Takes a hex out of every "key: WORD hex hex…" line (dropping a line left with no hex). */
  void removeHexFrom(String key, String hx) {
    for (int i = lines.size() - 1; i >= 0; i--) {
      String l = lines.get(i); if (!key(l).equals(key)) continue;
      String[] w = l.substring(l.indexOf(':') + 1).trim().split("\\s+"); List<String> keep = new ArrayList<>();
      for (int k = 1; k < w.length; k++) if (!w[k].equals(hx)) keep.add(w[k]);
      if (keep.size() == w.length - 1) continue;
      if (keep.isEmpty()) lines.remove(i); else lines.set(i, key + ": " + w[0] + " " + String.join(" ", keep));
    }
  }
  /** Removes "key: hex …" lines for a hex. */
  void removeLines(String key, String hx) { lines.removeIf(l -> key(l).equals(key) && l.substring(l.indexOf(':') + 1).trim().split("\\s+")[0].split("\\+")[0].equals(hx)); }
  /** Removes the unit: or leader: lines at a hex (their 4th word). */
  void removePieces(String key, String hx) {
    lines.removeIf(l -> { if (!key(l).equals(key)) return false; String[] w = l.substring(l.indexOf(':') + 1).trim().split("\\s+"); return w.length > 3 && w[3].equals(hx); });
  }

  // ------------------------------------------------------------------ text, save

  void editText() {
    JTextArea ta = new JTextArea(String.join("\n", lines), 30, 80); ta.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
    int ok = JOptionPane.showConfirmDialog(this, new JScrollPane(ta), I18n.t("ui.editor.text"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
    if (ok != JOptionPane.OK_OPTION) return;
    try { Scenario.parse(ta.getText()); }
    catch (RuntimeException e) { JOptionPane.showMessageDialog(this, I18n.t("ui.editor.bad", String.valueOf(e.getMessage())), I18n.t("ui.editor.text"), JOptionPane.ERROR_MESSAGE); return; }
    lines.clear(); for (String l : ta.getText().replace("\r", "").split("\n")) lines.add(l);
    loadFields(); render(); loadCourses();
  }
  void save() {
    String name = nameF.getText().trim();
    if (name.isEmpty()) { JOptionPane.showMessageDialog(this, I18n.t("ui.editor.needName")); return; }
    Scenario sc;
    try { sc = Scenario.parse(String.join("\n", lines)); new Game(sc, new Random(1)); }
    catch (RuntimeException e) { JOptionPane.showMessageDialog(this, I18n.t("ui.editor.bad", String.valueOf(e.getMessage())), I18n.t("ui.editor.save"), JOptionPane.ERROR_MESSAGE); return; }
    // the player's own scenario keeps its code (saved again over itself); any other gets a new one
    String code = sc.code != null && sc.code.matches("U\\d{14}") && ScenarioWriter.COLLECTION.equals(sc.collection) ? sc.code : ScenarioWriter.newCode(java.time.LocalDateTime.now());
    setValue("code", code); setValue("collection", ScenarioWriter.COLLECTION); setValue("official", "no");
    try {
      String where = saver.save(code, String.join("\n", lines) + "\n");
      status.setText(I18n.t("ui.scenario.saved", name, where).replace('\n', ' '));
    } catch (Exception e) {
      JOptionPane.showMessageDialog(this, I18n.t("ui.scenario.saveFailed", String.valueOf(e.getMessage())), I18n.t("ui.editor.save"), JOptionPane.ERROR_MESSAGE);
    }
  }

  /** Opens the editor on a blank battlefield or on a copy of a scenario's text. */
  public static void open(Component near, String text, String designer, Saver saver) {
    ScenarioEditor e = new ScenarioEditor(SwingUtilities.getWindowAncestor(near), text == null ? BLANK : text, designer, saver);
    e.setVisible(true);
  }
}

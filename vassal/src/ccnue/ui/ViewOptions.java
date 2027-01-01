// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.ui.Coach;

import java.util.*;
import java.util.function.BiConsumer;

/** Optional display aids. The host may persist them (VASSAL: File > Preferences > CCN Ultimate Edition). */
public final class ViewOptions {
  public enum Opt {
    FIGURES("Show figures instead of blocks", false),
    /** v4's unit mnemonics (LI, LT, GHC …) on a tag above each unit's blocks (#323, Mark, 13 Nov 2026). With FIGURES off. */
    LABELS("Labels above the blocks (as in the v4 module)", false),
    /** v5.1's counters (CCN 5.2, Mark, 18 Nov 2026): each unit one block with its whole sticker on the face, in the
     *  nation's colour, as the v5 module draws it. With FIGURES off; one of the Pieces choices. */
    V5("Counters as in the v5 module", false),
    /** v4 mode (CCN 5.2, Mark, 20 Nov 2026): pieces dragged and dropped, within the rules; the override key (Ctrl, Cmd on
     *  the Mac) held on the drop breaks them, as a logged override. Clicks work as before. */
    /** v5's movement signs (CCN 5.2, Mark, 20 Nov 2026): on the hexes an ordered piece may reach, a Stop sign where the
     *  terrain stops it, No Battle where it could not battle after moving there (both where both). */
    DRAG_MOVE("Drag and drop pieces, within the rules (as in v4); hold Ctrl (Cmd on the Mac) to override", false),
    FIGURE_BASES("Half-ring bases under the figures, in each side's colour", true),
    QUICK_START("Start a new game when the module opens (straight to the scenario chooser, no welcome wizard)", true),
    HISTORICAL_PORTRAITS("Historical portraits of the commanders (Wikimedia)", false),
    STRENGTH("Strength numbers on units", true),
    ORDER_HINTS("Rings on units that can act now", true),
    // off by default (Mark, 11 Nov 2026: "the presentation of buttons on the map (stay etc) is unhelpful. Those buttons
    // can appear, as before, in the cream strip"): the choices stay in the prompt strip, the map is for pointing and clicking
    CHOICE_BUBBLE("Choices beside the unit (reactions, battle back, flags, take ground)", false),
    COMBAT_WINDOW("Combat window (dice faces)", true),
    DICE_ON_BOARD("Dice thrown onto the battlefield (instead of the dice tray)", true),   // to the table by default (Mark, 11 Nov 2026)
    // the dice that took effect ringed (a hit red, a flag yellow): off by default (Eylau playtest, 11 Nov 2026: "don't ring
    // rolled dice or at least have an option that can be turned off"); each player's own, never in the game or its log
    RING_DICE("Ring the dice that take effect", false),
    /** The firing and its hits close up (Mark, 15 Nov 2026): zoomed in, as figures, animated and heard, in any display mode. */
    // off by default and never switched on by the Quick setup or any other preset (Mark, 16 Dec 2026: "these settings should
    // only be enabled manually in a kind of expert mode"; core standard "Zoom and figures are switched on by hand"); a player's
    // saved choice is kept (replaces Mark, 16 Nov 2026: on by default)
    BATTLE_CLOSEUP("Battle close-up: each attack zoomed in on, with figures, animation and sound (fire and hits only)", false),
    /** The close-up in figures, else keeping the pieces shown (Mark, 2 Dec 2026: "Closeup keeping blocks should be a
     *  selectable option", in films and at the table). */
    CLOSEUP_FIGURES("Battle close-up: in figures (off: the close-up keeps the pieces shown, blocks stay blocks)", false),   // off by default, by hand only (Mark, 16 Dec 2026)
    DICE_PREVIEW("Dice counts on combat targets", true),
    /** At the board game's pace (Quick setup play style, core v0.45.0; Mark, 24 Nov 2026: "Not pure manual no. but drag
     *  and drop and commands etc, as long as rules are not broken"): in the new look, no dice counts before the dice, each
     *  roll made by pressing its count, and new games with Confirmed rolls. The v4 and v5 looks have it as the Legacy dice. */
    TABLE_PACE("At the board game's pace: you work out each roll and press its count (no dice counts shown before the dice); new games start with Confirmed rolls", false),
    ANIMATION("Combat animation", true),
    ARROWS("Movement arrows for the current turn", true),
    /** The movement signs (core MoveSigns; Mark, 20 Nov 2026, from CCN 5.2 and v5): on the hexes a picked unit may reach,
     *  a Stop sign where the terrain stops it, No Battle where it could not battle after moving there (both where both). */
    MOVE_SIGNS("Movement: Stop and No Battle signs on the hexes a unit can reach (as in v5)", true),
    MOVE_ANIM("Animate moves hex by hex (no arrows)", true),
    SOLO_SHOW_HANDS("Solo: show both hands face up", false),
    /** Pass and play (core HandOver; Mark, 6 Dec 2026): two people, both sides, one computer; the screen is covered when
     *  play passes to the other side, and only the side whose player pressed has its cards drawn. Off: solo as before. */
    PASS_AND_PLAY("Pass and play: hide each side's cards until its player takes the computer (two people, both sides, one computer)", false),
    SOLO_AUTO_DISCARD("Solo and against the computer: auto discard (each Command card played is held a moment, then goes to the In Play area by itself, in the order played; no click)", true),
    /** Reactions asked only when there is a real choice (core v0.202.2, Mark 31 Dec 2026: "just follow the memoir 44
     *  pattern"): on, a reaction pause is answered "Stand and fight" at once on this screen when this player holds no card
     *  that could answer it. Also a tick on the reaction prompt. Not in the 12 Days alpha (locked there). */
    REACT_ONLY_HELD("Only ask when I hold a reaction card", false),
    SOLO_RANDOM_FIRST_STRIKE("Solo: the side not on turn plays First Strike at random (card-driven solo)", false),
    AI_WHY("Computer opponent: say in the chat why it made each choice (in English)", false),
    /** The pointer's flashes in a game's log (Pointer.java; Mark, 17 Nov 2026: shown by default when stepping through a log). */
    LOG_POINTERS("Show the other player's pointer flashes when stepping through a log", false),   // until chosen: shown for games by email, hidden for live games (Mark, 22 Nov 2026; CCNUEModule.showLogPointer; core standard "The pointer")
    LEADER_NAMES("Leader names", false),   // off by default in game, on a cream plate when on (core LeaderName; Mark, 30 Dec 2026, 19:24)
    AUTO_LOG("Log every game automatically", true),
    PLACE_LABELS("Objective outlines and banner markers", true),   // the place names: PLACE_NAMES below (Q28)
    RED_LINES("Section lines in red (sub-section lines lighter)", false),
    TOOLTIPS("Hover: enlarged piece and details", true),
    HOVER_MINIMAL("Hover: minimal (nationality, unit type and strength only)", false),
    CARD_ZOOM("Hover: enlarged cards", true),
    /** Mark's MD15 game (30 Nov 2026, [t4.5.126]): "Separate the hover options for army pieces and objective markers". */
    HOVER_OBJ("Hover: objective markers", true),
    /** Czarnowo, 17 Nov 2026, [t7.2.241]: "option to turn off on-board hints like the text label on a played card". */
    CARD_HINTS("Cards played on the battlefield: the hint under them (how to put them away)", true),
    /** Czarnowo, 17 Nov 2026, [t1.1.5]: "sort Command cards by strength and section, and the tactic cards in alpha order".
     *  Only a hand its viewer sees face up is sorted, so a card's place says nothing to the other player. */
    SORT_HAND("Your hand sorted: section cards by section (left, centre, right) and strength, then the others and the Tactician cards by name", true),
    SOUND("Sound effects", true),
    /** Key moments (Quick setup, Mark, 22 Nov 2026): only the dice, hits, a Leader lost and victory are heard. */
    SOUND_KEY_ONLY("Sound effects: key moments only (the dice, hits, a Leader lost and victory)", false),
    WHEEL_ZOOM("Mouse-wheel zoom on the battlefield (middle-drag or Alt+drag to pan, middle double-click to fit)", true),
    /** The battlefield tilted, as seen from a chair at the table, the blocks standing up (TiltView; Mark, 25 Nov 2026). */
    TILT("Tilted 3D battlefield (as seen from your chair at the table; the blocks stand up)", false),
    /** Tilted: the strength numbers and labels over the blocks, on the battlefield and the edge (Mark, 26 Nov 2026: off by default). */
    /** A click that only makes sense in the next step takes the player there (Mark, 26 Nov 2026; BoardCanvas.enemyClick, fullOrdersClick). */
    CLICK_THROUGH("Clicks move on to the next step (an ordered unit starts movement, an enemy ends it and battles)", true),
    TILT_LABELS("Tilted 3D battlefield: strength numbers and labels on the blocks, on the battlefield and along the board edge", false),
    HEX_COORDS("Hex coordinates on the board (A1 is the bottom left hex)", false),
    /** Full auto (Quick setup, Mark, 22 Nov 2026): with every order given, the ordering ends by itself (Undo takes it back). */
    AUTO_END_ORDERS("Full auto: ordering ends by itself once every order is given", false),
    TAC_IN_PLACE("Tactician cards: play from the hand, no prompts (cards lift for the selected unit; click a card, then its unit)", true),
    EDGE_BANNERS("Victory Banners along the board edge (a block for each, hover for details)", true),
    EDGE_BANNER_STRENGTH("Victory Banners along the board edge: the strength of each block", true),
    LOG_INDEX("Battle log: the action index ([t3.2.57]: turn, phase, action) at the end of each action's first line", true),
    // a Match's tie-breaks, together under one heading (More… › Game options › Match tie-breaks; Mark, 19 Dec 2026:
    // "consolidate the tie breaks features")
    // Mark, 30 Dec 2026: total banners over both games, then blocks lost, are the accepted defaults; the others offered, off, under review
    // named MATCH_BY_ since 30 Dec 2026 (MATCH_TB_ before): Vassal saves every setting at its first save, so new defaults need a new name
    MATCH_BY_BLOCKS("Match tie-break 1. Blocks lost: fewer wins", true),
    MATCH_BY_LUCK("Match tie-break 2. Dice luck (only when it differs by more than 10%): the unluckier player wins", false),
    MATCH_BY_OBJECTIVES("Match tie-break 3. Objective banners (not Time Pressure): more wins", false),
    MATCH_BY_LEADERS("Match tie-break 4. Leaders lost: fewer wins", false),
    /** Guard lost counted with the Leaders (Mark, 19 Dec 2026: "Using guard as well as leaders should be a distinct option"). */
    MATCH_BY_GUARD("Count Guard infantry and cavalry lost too (the Old Guard twice)", false),
    ACCESSIBLE_TEXT("Accessibility: full location descriptions (sections, boundary hexes)", HighContrast.on()),
    // Manual (#282 stage 3; Mark, 13 Nov 2026): its own Preferences tab and its own sub-menu in the game
    CLICK_O_MATIC("Manual: Click-o-Matic (click a unit to order it, again to mark it as attacker, then click the target; once more to cancel its order)", true),
    MANUAL_HINTS("Manual: hints (the legal-hex outlines, the rings on units that can act, the dice on targets)", true),
    MANUAL_HOVER("Manual: the hover card over units", false),
    /** Correction mode: Manual with no hints, no hover card and no Click-o-Matic; clicks select only. For this game only. */
    MANUAL_CORRECTION("Manual: correction mode", false),
    /** The battlefield in its own window (#385): the window the next step needs comes to the front by itself. */
    BATTLE_FOLLOW("Battlefield in its own window: the window the next step needs comes to the front", false),
    /** Alpha test reports (Mark, 15 Nov 2026): at the end of each game, a report with all its logs to the public tracker. */
    TEST_REPORTS("Alpha testing: offer a test report (logs and comments, to the issue tracker) when a game is closed", true);
    public final String label; public final boolean def;
    Opt(String l, boolean d) { label = l; def = d; }
    /** The label in the UI language ({@link #label} stays the English text for compatibility). */
    public String text() {   // a tie-break says that it is one (core GameOver.tieLabel); the Guard's is its sub-option
      return name().startsWith("MATCH_BY_") && this != MATCH_BY_GUARD ? ccue.ui.GameOver.tieLabel(I18n::t, ccue.results.MatchScore.Tie.valueOf(name().substring("MATCH_BY_".length())), false) : I18n.t("ui.opt." + name());
    }
  }
  /**
   * The display options in groups (Mark, 26 Nov 2026: "there are an awful lot of display options. I need some way to
   * wrangle them"): the Display menu has a sub-menu for each, and Preferences › the display tab a heading for each, in
   * this order. Every display option, and every display preference that is a choice of several, is in exactly one.
   */
  public enum Group { LOOK, VIEW3D, MOVE, COMBAT, CARDS, HOVER, SOUND, WINDOWS, OTHER;
    public String text() { return I18n.t("ui.optGroup." + name()); }
  }
  public static Group group(Opt o) {
    switch (o) {
      case FIGURES: case LABELS: case V5: case FIGURE_BASES: case HISTORICAL_PORTRAITS: case STRENGTH: case LEADER_NAMES:
      case PLACE_LABELS: case RED_LINES: case HEX_COORDS: case EDGE_BANNERS: case EDGE_BANNER_STRENGTH: case WHEEL_ZOOM: return Group.LOOK;
      case TILT: case TILT_LABELS: return Group.VIEW3D;
      case DRAG_MOVE: case ORDER_HINTS: case CHOICE_BUBBLE: case ARROWS: case MOVE_SIGNS: case MOVE_ANIM: case CLICK_THROUGH: case AUTO_END_ORDERS: return Group.MOVE;
      case DICE_PREVIEW: case COMBAT_WINDOW: case BATTLE_CLOSEUP: case CLOSEUP_FIGURES: case ANIMATION: case DICE_ON_BOARD: case RING_DICE: case TABLE_PACE: return Group.COMBAT;
      case CARD_HINTS: case SORT_HAND: case TAC_IN_PLACE: return Group.CARDS;
      case TOOLTIPS: case HOVER_MINIMAL: case CARD_ZOOM: case HOVER_OBJ: case ACCESSIBLE_TEXT: return Group.HOVER;
      case SOUND: case SOUND_KEY_ONLY: return Group.SOUND;
      case LOG_INDEX: case BATTLE_FOLLOW: case AUTO_LOG: return Group.WINDOWS;
      default: return Group.OTHER;
    }
  }
  /** Sub-options and their parents (Mark, 14 Dec 2026: "sub options aren't clearly marked as such"): shown under the
   *  parent, indented, and greyed while it is off (Display menu and Preferences). FIGURE_BASES hangs under Pieces. */
  public static final Map<Opt, Opt> PARENT = new EnumMap<>(Opt.class);
  static {
    PARENT.put(Opt.DICE_ON_BOARD, Opt.COMBAT_WINDOW); PARENT.put(Opt.RING_DICE, Opt.COMBAT_WINDOW);
    PARENT.put(Opt.CLOSEUP_FIGURES, Opt.BATTLE_CLOSEUP); PARENT.put(Opt.SOUND_KEY_ONLY, Opt.SOUND);
    PARENT.put(Opt.TILT_LABELS, Opt.TILT); PARENT.put(Opt.EDGE_BANNER_STRENGTH, Opt.EDGE_BANNERS);
    PARENT.put(Opt.MATCH_BY_GUARD, Opt.MATCH_BY_LEADERS);
  }
  /** A Match's tie-breaks, in the module's order (with the Guard's sub-option under the Leaders'). */
  public static final List<Opt> MATCH_TIES = Collections.unmodifiableList(Arrays.asList(Opt.MATCH_BY_BLOCKS, Opt.MATCH_BY_LUCK, Opt.MATCH_BY_OBJECTIVES, Opt.MATCH_BY_LEADERS, Opt.MATCH_BY_GUARD));
  /** The group of a display preference, by its key (ccnue.&lt;OPT&gt;, or the key of a choice of several). */
  public static Group groupOfKey(String key) {
    String k = key == null ? "" : key.startsWith("ccnue.") ? key.substring(6) : key;
    switch (k) {
      case "PIECES": case "LEADER_NAMES_2": case "EDGE_BANNERS_V4V5": case "STYLE": case "PLACE_NAMES": case "GRAPHICS": return Group.LOOK;
      case "CHOICE_BUBBLE_2": case "DOUBLE_CLICK": case "NO_BATTLE_SIGN_LABEL": return Group.MOVE;
      case "DICE_ANIMATION_2": case "BATTLE_CLOSEUP_2": case "DICE_MODE_52": return Group.COMBAT;
      case "HAND_WINDOWS_LABEL": case "HAND_LAYOUT": case "CA_OVERPRINT": case "CA_OVERPRINT_2": return Group.CARDS;
      case "HOVER_PIECES": case "CARD_ZOOM_MODE": return Group.HOVER;
      case "CARD_HINT_MODE": return Group.CARDS;
      case "SCENARIO_VIEW": case "SCENARIO_TERRAIN_ONLY": case "CHAT_PLACE": return Group.WINDOWS;
      default:
        try { return group(Opt.valueOf(k)); } catch (IllegalArgumentException e) { return Group.OTHER; }
    }
  }
  /** AUTO_LOG is no longer a choice: every game is logged (Mark, 5 Nov 2026); kept for -Dccnue.AUTO_LOG in tests. */
  /** Options about the game rather than the display (Preferences › Game set-up; in the game, More... › Game options). */
  public static final Set<Opt> GAME = EnumSet.of(Opt.QUICK_START, Opt.SOLO_SHOW_HANDS, Opt.PASS_AND_PLAY, Opt.SOLO_AUTO_DISCARD, Opt.REACT_ONLY_HELD, Opt.SOLO_RANDOM_FIRST_STRIKE, Opt.AI_WHY, Opt.LOG_POINTERS, Opt.TEST_REPORTS,
      Opt.MATCH_BY_BLOCKS, Opt.MATCH_BY_LUCK, Opt.MATCH_BY_OBJECTIVES, Opt.MATCH_BY_LEADERS, Opt.MATCH_BY_GUARD);
  /** Manual's own options (#282): Preferences › Manual, and More… › Manual in the game; never in the game record. */
  public static final Set<Opt> MANUAL = EnumSet.of(Opt.CLICK_O_MATIC, Opt.MANUAL_HINTS, Opt.MANUAL_HOVER, Opt.MANUAL_CORRECTION);
  private static final EnumMap<Opt, Boolean> vals = new EnumMap<>(Opt.class);
  private static BiConsumer<Opt, Boolean> saver;
  private static final List<Runnable> listeners = new ArrayList<>();
  private ViewOptions() {}

  public static boolean on(Opt o) { return !locked.contains(o) && !heavyOff(o) && vals.getOrDefault(o, o.def); }
  /** The heavy options (core GraphicsPower, "Light graphics on slow computers"; Mark, 17 Dec 2026: "can we disable some
   *  options, like the more intensive graphics on computers that don't have the horsepower"; "not just allow - actually
   *  turn off and grey out the option to switch it on"): off and greyed while this computer is judged too slow (or
   *  Preferences › Graphics is Light). The lighter way takes their place: blocks, the flat battlefield, dice in the tray,
   *  arrows for moves. The player's saved choice is kept. Never in a film, which is drawn off the screen at its own pace. */
  public static final Set<Opt> HEAVY = EnumSet.of(Opt.TILT, Opt.FIGURES, Opt.BATTLE_CLOSEUP, Opt.DICE_ON_BOARD, Opt.MOVE_ANIM, Opt.ANIMATION);
  /** Is this heavy option off for light graphics just now (greyed, with {@link #lightTip()} as its hover)? */
  public static boolean heavyOff(Opt o) { return HEAVY.contains(o) && ccue.ui.GraphicsPower.light() && !Clock.filming(); }
  /** The hover of an option greyed for light graphics. */
  public static String lightTip() { return I18n.t(ccue.ui.GraphicsPower.mode() == ccue.ui.GraphicsPower.Mode.LIGHT ? "ui.light.tipSet" : "ui.light.tipSlow"); }
  /** Tell the listeners (menus, the battlefield) that light graphics came or went. */
  public static void lightChanged() { for (Runnable r : new ArrayList<>(listeners)) r.run(); }
  /** Options this build does not offer: off, and left out of the menus and preferences (CCN 5.2, Mark 20 Nov 2026: "no
   *  special effects beyond the sounds found in v5"). */
  private static final Set<Opt> locked = EnumSet.noneOf(Opt.class);
  public static void lock(Set<Opt> s) { locked.addAll(s); for (Runnable r : new ArrayList<>(listeners)) r.run(); }   // (a copy: a
  // listener may rebuild a menu, which listens again; ReactionAskCheck stopped here)
  public static boolean locked(Opt o) { return locked.contains(o); }
  /** The Pieces choices this build offers (FIGURES not when locked). */
  public static String[] pieceModes() { return Arrays.stream(fiveChoices ? PIECES_CORE : PIECES).filter(m -> !("FIGURES".equals(m) && locked.contains(Opt.FIGURES))).toArray(String[]::new); }
  /** Core "Pieces choices" (Mark, 31 Dec 2026): Blocks, Figures, One block with a number, One block with strength icons
   *  (both Napoleonics' v5 counters), Labels; the full build's new look only (not the 12 Days build, nor the classic looks,
   *  which keep their own lists). Set by the module at start-up. */
  public static boolean fiveChoices;
  /** Whether the chosen Pieces view has the tilted board (core PieceSizes.tiltFor; Mark, 1 Jan 2027, 11:34: the tilted
   *  board "only applies to multiblock and figures"): One block and Labels are always flat. The 12 Days and 5.2 builds
   *  (no five choices) keep theirs. */
  public static boolean tiltView() { return !fiveChoices || ccue.ui.PieceSizes.tiltFor(pieces()); }
  /** Core Unit summary on hover (v0.224.0; Mark, 1 Jan 2027): one on/off setting for the small label, Shift always gives
   *  the full details. The full build only (the 12 Days build keeps its three-way choice). TOOLTIPS then holds the
   *  setting and HOVER_MINIMAL is always on. Set by the module at start-up, with the saver that keeps the preference. */
  public static boolean unitSummary;
  /** The full build (core v0.225.0 shared controls: the battle log's own window); false in 12 Days. */
  public static boolean logWindow;
  /** The full build: Reset and Battle notes in the commands panel, as in Ancients (coordinator, 1 Jan 2027: all five games
   *  match); false in 12 Days, whose panel stays as it was. */
  public static boolean panelResetNotes;
  public static java.util.function.Consumer<Boolean> summarySaver;
  /** Sets Unit summary on hover from the Display menu, a key or a lesson, and saves it. */
  public static void setUnitSummary(boolean on) { ccue.ui.UnitDetails.setSummary(on); setQuiet(Opt.TOOLTIPS, on); setQuiet(Opt.HOVER_MINIMAL, true); if (summarySaver != null) summarySaver.accept(on); }
  public static final String[] PIECES_CORE = { "BLOCKS", "FIGURES", "ONE_NUMBER", "ONE_ICONS", "LABELS" };
  /** A Pieces choice's detail, for its hover (core "Pieces choices"), or null. */
  public static String pieceTip(String mode) { return fiveChoices ? I18n.t("ui.pieces.tip." + mode) : null; }
  /** Has the player set this option (this session or from Preferences), rather than leaving it at its default? */
  public static boolean chosen(Opt o) { return vals.containsKey(o); }
  /** How units are drawn (#323): BLOCKS, FIGURES or LABELS (blocks with v4's mnemonic above). One at a time. */
  public static final String[] PIECES = { "BLOCKS", "FIGURES", "LABELS", "V5" };
  /** CCN 5.2 names the piece styles by where they come from (Mark, 20 Nov 2026): GMT (the blocks), Legacy v4 (the
   *  labels), Legacy v5 (the v5 counters). */
  public static boolean legacyNames;
  public static String pieceName(String mode) {
    if (fiveChoices && "LABELS".equals(mode)) return I18n.t("ui.pieces.LABELS_UE");   // "Labels" (the 12 Days build: "Counters (as in v4)")
    return I18n.t((legacyNames && !"FIGURES".equals(mode) ? "ui.pieces52." : "ui.pieces.") + mode);
  }
  public static String pieces() { return on(Opt.FIGURES) ? "FIGURES" : on(Opt.LABELS) ? "LABELS" : on(Opt.V5) ? (fiveChoices ? (v5Number ? "ONE_NUMBER" : "ONE_ICONS") : "V5") : "BLOCKS"; }
  public static void setPieces(String mode) {
    boolean one = "V5".equals(mode) || "ONE_NUMBER".equals(mode) || "ONE_ICONS".equals(mode);
    if ("ONE_NUMBER".equals(mode) || "ONE_ICONS".equals(mode)) setV5Counters("ONE_NUMBER".equals(mode), v5Code);
    setQuiet(Opt.LABELS, "LABELS".equals(mode)); setQuiet(Opt.V5, one); setQuiet(Opt.FIGURES, "FIGURES".equals(mode));
  }
  /** The Pieces choice a stored name from the earlier list stands for (each player's choice carried over), or null. */
  public static String carriedPiece(String stored) {
    if (stored == null || !fiveChoices) return null;
    if (stored.equals(I18n.t("ui.pieces.V5")) || stored.equals(I18n.t("ui.pieces52.V5"))) return v5Number ? "ONE_NUMBER" : "ONE_ICONS";
    if (stored.equals(I18n.t("ui.pieces.LABELS")) || stored.equals(I18n.t("ui.pieces52.LABELS"))) return "LABELS";
    return null;
  }
  static { listeners.add(() -> { ccnue.engine.Text.showCoords = on(Opt.HEX_COORDS); }); }
  public static void set(Opt o, boolean v) { setQuiet(o, v); if (saver != null) saver.accept(o, v); Coach.signal("option:" + o.name() + (v ? ":on" : ":off")); }   // the module tutorial
  /** Set without saving (used when the host's own preference changes). */
  public static void setQuiet(Opt o, boolean v) { if (on(o) == v && vals.containsKey(o)) return; vals.put(o, v); for (Runnable r : new ArrayList<>(listeners)) r.run(); }   // (a copy: a listener may add another)
  public static void setSaver(BiConsumer<Opt, Boolean> s) { saver = s; }
  /** Double-click on a piece: NONE (no effect), ALWAYS (skip to the next phase) or UNDOABLE (skip only when the skip can
   *  be undone, i.e. nothing hidden is revealed: no dice, no cards drawn). */
  /** Hover delay before the enlarged piece and details appear (ms); the host may set it (VASSAL: its stack-viewer delay setting). */
  private static int hoverDelay = 450;
  public static int hoverDelay() { return hoverDelay; }
  public static void setHoverDelay(int ms) { hoverDelay = Math.max(0, Math.min(5000, ms)); }
  public static final String[] DOUBLE_CLICK_MODES = { "NONE", "ALWAYS", "UNDOABLE" };
  /** Where the hands go (Mark, 5 Nov 2026): AUTO (rows on the wide EPIC and Grand Battle maps, the column otherwise),
   *  COLUMN (down the left) or ROWS (along the battlefield's edges: the hand and Tactician cards along the side's own
   *  edge, the Courier Rack along the other). */
  public static final String[] HAND_LAYOUTS = { "AUTO", "BAND", "COLUMN", "ROWS" };
  private static String handLayout = "AUTO";
  public static String handLayout() { return handLayout; }
  public static void setHandLayout(String m) { handLayout = m; for (Runnable r : listeners) r.run(); }
  /** Counter-Attack's overprint (Mark, 10 Nov 2026): over the card's picture, across its middle, or none. */
  public static final String[] CA_OVERPRINTS = { "PICTURE", "MIDDLE", "OFF" };
  private static String caOverprint = "PICTURE";   // on by default (Mark, 3 Dec 2026: "not easy to see what card is available for counter attack"; was Off, 10 Nov 2026)
  public static String caOverprint() { return caOverprint; }
  public static void setCaOverprint(String m) { caOverprint = m; for (Runnable r : listeners) r.run(); }
  /** Place names during the game (Mark, 10 Nov 2026, Q28): every name shows before the game starts, as in the v5 saves;
   *  once it has started, SHOW keeps them and HIDE leaves them to the hover and the Battle notes. */
  public static final String[] PLACE_NAMES = { "SHOW", "HIDE" };
  private static String placeNames = "SHOW";
  public static String placeNames() { return placeNames; }
  public static void setPlaceNames(String m) { placeNames = m; for (Runnable r : listeners) r.run(); }
  /** v5.1's Game Options for its counters (CCN 5.2, Reference Manual 4.9): "Show unit blocks as" a number (in place of
   *  the icons, its default) and "Show unit code" (the unit's mnemonic on top of each piece). */
  private static boolean v5Number, v5Code;
  public static boolean v5Number() { return v5Number; }
  public static boolean v5Code() { return v5Code; }
  public static void setV5Counters(boolean number, boolean code) { if (number == v5Number && code == v5Code) return; v5Number = number; v5Code = code; for (Runnable r : listeners) r.run(); }
  /**
   * Mark, 11 Nov 2026 (Q83, "No"): a player who had turned the old "Place names and objective outlines" tick off does
   * not see the names come back. Given the stored values of the Place names preference and of the old tick (null: never
   * stored), the Place names choice to start from: HIDE when Place names has never been set and the old tick was off;
   * otherwise null (the preference as it stands, so a later choice of Show is kept).
   */
  public static String placeNamesCarried(String storedNames, String storedOldTick) {
    return storedNames == null && "false".equalsIgnoreCase(storedOldTick == null ? null : storedOldTick.trim()) ? "HIDE" : null;
  }
  private static String doubleClick = "UNDOABLE";
  private static java.util.function.Consumer<String> dcSaver;
  public static String doubleClick() { return doubleClick; }
  public static void setDoubleClick(String m, boolean save) { doubleClick = m; if (save && dcSaver != null) dcSaver.accept(m); }
  public static void setDoubleClickSaver(java.util.function.Consumer<String> s) { dcSaver = s; }
  public static void addListener(Runnable r) { listeners.add(r); }

  /** Accessibility defaults follow the operating system's high-contrast setting. */
  static final class HighContrast {
    static boolean on() {
      try { return Boolean.TRUE.equals(java.awt.Toolkit.getDefaultToolkit().getDesktopProperty("win.highContrast.on")); } catch (Throwable t) { return false; }
    }
  }
}

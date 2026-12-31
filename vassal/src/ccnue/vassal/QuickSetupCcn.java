// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import VASSAL.build.GameModule;
import VASSAL.configure.Configurer;
import VASSAL.configure.StringEnumConfigurer;
import VASSAL.preferences.Prefs;
import ccnue.ui.ViewOptions;
import ccnue.ui.ViewOptions.Opt;
import ccue.setup.Profile;
import ccue.setup.QuickSetupGame;
import java.util.Arrays;

/**
 * CCN's side of the Quick setup (core v0.40.0, docs/quick-setup.md; Mark, 22 Nov 2026): the player's preferences read
 * back as levels, and the levels set as preferences. Module preferences only: never VASSAL's own (its Name, mute, hover
 * delay), the log pointer flashes, the logs folder or the match tie-breaks. Only the answers that changed are applied,
 * so Next all the way through changes nothing.
 */
final class QuickSetupCcn implements QuickSetupGame {
  final CCNUEModule m;
  QuickSetupCcn(CCNUEModule m) { this.m = m; }

  static Prefs prefs() { return GameModule.getGameModule().getPrefs(); }
  static boolean on(String key, boolean def) { Object v = prefs().getValue(key); return v == null ? def : Boolean.TRUE.equals(v) || "true".equals(String.valueOf(v)); }
  static boolean on(Opt o) { return on(key(o), o.def); }
  static String key(Opt o) { return o == Opt.CHOICE_BUBBLE ? "ccnue.CHOICE_BUBBLE_2" : o == Opt.BATTLE_CLOSEUP ? "ccnue.BATTLE_CLOSEUP_2" : o == Opt.LEADER_NAMES ? "ccnue.LEADER_NAMES_2" : "ccnue." + o.name(); }
  static void set(Opt o, boolean v) { prefs().setValue(key(o), v); }
  /** An enum preference's choice, as its index (its labels are translated), or -1. */
  static int index(String key) {
    Configurer c = prefs().getOption(key); if (!(c instanceof StringEnumConfigurer)) return -1;
    return Arrays.asList(((StringEnumConfigurer) c).getValidValues()).indexOf(c.getValueString());
  }
  static void choose(String key, int i) {
    Configurer c = prefs().getOption(key); if (!(c instanceof StringEnumConfigurer)) return;
    String[] v = ((StringEnumConfigurer) c).getValidValues(); if (i >= 0 && i < v.length) c.setValue(v[i]);
  }

  // the indices of each enum preference (CCNUEModule and Tours register them in these orders)
  static final int HOVER_SHIFT = 0, HOVER_FULL = 1, HOVER_NONE = 2;   // Unit details (core UnitDetails): With Shift key, On hover, Off
  static final int DICE_TRAY = 0, DICE_TABLE = 1;
  static final int DBL_NONE = 0, DBL_ALWAYS = 1, DBL_UNDOABLE = 2;
  static final int SOLO_STANDARD = 0, SOLO_PO3 = 1, SOLO_CDG = 2;
  static final int SIDE_SOLO = 0, SIDE_RANDOM = 3, OPP_HUMAN = 0, OPP_BERNABOT = 1, WHERE_ONLINE = 0, WHERE_EMAIL = 2;

  /** The answers the Quick setup opens on: the preferences read back, and on a computer that has never answered it, "I've
   *  played it on Vassal" when a classic CCN module (v4, Epic v4 or v5) is found there (Mark, 19 Dec 2026). The look is
   *  left as chosen at the first opening: the suggestion moves only the Experience answer. */
  @Override public Profile current() {
    Profile p = read();
    if (p.experience == Profile.Experience.BOARD_GAME && CCNUEModule.storedStyle() == 2 && !CCNUEModule.guest()
        && (m.quickSetup == null || !m.quickSetup.answered()) && EarlierModules.found(1500) != null)
      p.experience = Profile.Experience.VASSAL;   // (earlier stays ANY: no change of look at Apply)
    return p;
  }

  /** The levels the preferences show now, with no suggestion (what Apply compares the answers with). */
  Profile read() {
    Profile p = m.quickSetup == null ? new Profile() : m.quickSetup.stored();
    // the levels the preferences show now (a player may have changed them in Preferences since)
    // tours are not part of it (core v0.44.2; Mark, 24 Nov 2026: tours on for everyone, off from the tour card)
    p.experience = !on(Opt.QUICK_START) ? Profile.Experience.NEW : !on("ccnue.SHOW_INTRO", true) ? Profile.Experience.VASSAL : Profile.Experience.BOARD_GAME;
    int dbl = index("ccnue.DOUBLE_CLICK");
    // three levels (core v0.101.0; Mark, 19 Dec 2026, Assisted dropped): "double-click always" reads as Full auto
    p.automation = !on(Opt.SOLO_AUTO_DISCARD) || !on(Opt.TAC_IN_PLACE) || dbl == DBL_NONE ? Profile.Automation.HANDS_ON
        : dbl == DBL_ALWAYS || on(Opt.AUTO_END_ORDERS) ? Profile.Automation.FULL : Profile.Automation.STANDARD;
    p.help = !on(Opt.ORDER_HINTS) && !on(Opt.DICE_PREVIEW) ? Profile.BoardHelp.CLEAN
        : !on(Opt.MOVE_SIGNS) || !on(Opt.ARROWS) ? Profile.BoardHelp.LIGHT : Profile.BoardHelp.FULL;
    boolean table = index("ccnue.DICE_ANIMATION_2") != DICE_TRAY;
    // the battle close-up and its figures play no part (Mark, 16 Dec 2026: switched on by hand only, never by a level)
    p.show = !on(Opt.MOVE_ANIM) || !on(Opt.ANIMATION) || !table ? Profile.Show.BRISK   // (None dropped, core v0.101.0)
        : on(Opt.RING_DICE) ? Profile.Show.CINEMATIC : Profile.Show.STANDARD;
    p.sound = !on(Opt.SOUND) ? Profile.Sound.OFF : on(Opt.SOUND_KEY_ONLY) ? Profile.Sound.KEY_MOMENTS : Profile.Sound.ON;
    String mode = pieceMode();   // by name: the list differs by build and look (no Figures in the public build; v5's counters)
    p.units = "FIGURES".equals(mode) ? Profile.Units.FIGURES : "LABELS".equals(mode) ? Profile.Units.LABELS : Profile.Units.BLOCKS;
    int side = index("ccnue.DEFAULT_SIDE"), opp = index("ccnue.DEFAULT_OPPONENT"), where = index("ccnue.DEFAULT_WHERE");
    int sm = index("ccnue.DEFAULT_SOLO_MODE");
    p.soloMode = sm == SOLO_PO3 ? Profile.SoloMode.POWER_OF_THREE : sm == SOLO_CDG ? Profile.SoloMode.CDG : Profile.SoloMode.NORMAL;
    p.opponent = side <= SIDE_SOLO ? Profile.Opponent.SOLO : opp > OPP_HUMAN ? Profile.Opponent.COMPUTER : where == WHERE_EMAIL ? Profile.Opponent.EMAIL : Profile.Opponent.ONLINE;
    p.testReports = on(Opt.TEST_REPORTS);
    // the play style (core v0.45.0): the board game's pace is the new look's TABLE_PACE, or the v4 and v5 looks' Legacy dice
    p.style = (m.diceModeCfg != null ? index("ccnue.DICE_MODE_52") == 0 : on(Opt.TABLE_PACE)) ? Profile.Style.TABLE : Profile.Style.ADMIN;
    // the earlier module (core v0.44.0): only with VASSAL experience; one never chosen read from the units (Labels: v4)
    // the v4 and v5 styles are the v4 and v5 answers (Mark, 24 Nov 2026): the style chosen at the first opening is shown
    int st = CCNUEModule.storedStyle();
    if (st == 0 || st == 1) { p.experience = Profile.Experience.VASSAL; p.earlier = st == 0 ? Profile.Earlier.RULES_FREE : Profile.Earlier.ASSISTED; }
    else if (p.experience != Profile.Experience.VASSAL) p.earlier = Profile.Earlier.ANY;
    else if (p.earlier == Profile.Earlier.ANY) p.earlier = p.units == Profile.Units.LABELS ? Profile.Earlier.RULES_FREE : Profile.Earlier.ASSISTED;
    // where the player plays (core v0.49.0): the answer given, else the screens now (one up to 1680 wide: a laptop)
    Object raw = prefs().getValue("ccnue.QUICK_SETUP");
    if (raw == null || !String.valueOf(raw).contains("screen=")) p.screen = ccue.ui.ScreenLayouts.looksLikeLaptop() ? Profile.Screen.LAPTOP : Profile.Screen.DESKTOP;
    return p;
  }

  @Override public void apply(Profile p) {
    Profile was = read();
    // the style first (its bundle sets counters, dice and banners), so the answers below win: I prefer the v4 / v5 module
    // takes that look (from the next opening, with the restart note); another answer leaves the style as it is
    int style = -1;
    if (p.experience == Profile.Experience.VASSAL && p.earlier != Profile.Earlier.ANY && (p.earlier != was.earlier || was.experience != Profile.Experience.VASSAL) && !CCNUEModule.guest()) {
      style = p.earlier == Profile.Earlier.RULES_FREE ? 0 : 1;
      if (style != CCNUEModule.storedStyle()) m.setStyle(style); else style = -1;
    }
    // the look page (core v0.101.0; Mark, 19 Dec 2026): Like the v4 module is the v4 style (its classic layout and
    // counters); Ultimate Edition from the v4 or v5 style is the new look. Customise leaves the style as it is.
    Profile.Look wasLook = was.lookOf(ccue.ui.GraphicsPower.light(), this::offers);
    if (p.look != wasLook && p.look != Profile.Look.CUSTOM && !CCNUEModule.guest()) {
      int want = p.look == Profile.Look.V4 ? 0 : 2, now = style >= 0 ? style : CCNUEModule.storedStyle();
      if (p.look == Profile.Look.V4 ? now != 0 : now < 2) { m.setStyle(want); style = want; }
    }
    if (p.experience != was.experience || p.earlier != was.earlier) switch (p.experience) {   // (a v4 / v5 answer changed: its tours too)
      case NEW: set(Opt.QUICK_START, false); prefs().setValue("ccnue.SHOW_INTRO", true); break;
      case BOARD_GAME: set(Opt.QUICK_START, true); prefs().setValue("ccnue.SHOW_INTRO", true); break;
      case VASSAL: set(Opt.QUICK_START, true); prefs().setValue("ccnue.SHOW_INTRO", false); break;
    }
    if (p.automation != was.automation) switch (p.automation) {   // battle back is never automatic (Mark, 22 Nov 2026)
      case HANDS_ON: set(Opt.SOLO_AUTO_DISCARD, false); choose("ccnue.DOUBLE_CLICK", DBL_NONE); set(Opt.TAC_IN_PLACE, false); set(Opt.AUTO_END_ORDERS, false); break;
      case STANDARD: set(Opt.SOLO_AUTO_DISCARD, Opt.SOLO_AUTO_DISCARD.def); choose("ccnue.DOUBLE_CLICK", DBL_UNDOABLE); set(Opt.TAC_IN_PLACE, Opt.TAC_IN_PLACE.def); set(Opt.AUTO_END_ORDERS, false); break;
      case FULL: set(Opt.SOLO_AUTO_DISCARD, true); choose("ccnue.DOUBLE_CLICK", DBL_ALWAYS); set(Opt.TAC_IN_PLACE, true); set(Opt.AUTO_END_ORDERS, true); break;   // double-click asks before an irrevocable step
    }
    if (p.help != was.help) {
      boolean full = p.help == Profile.BoardHelp.FULL, clean = p.help == Profile.BoardHelp.CLEAN;
      set(Opt.ORDER_HINTS, !clean); set(Opt.DICE_PREVIEW, !clean && p.style != Profile.Style.TABLE);   // (the board game's pace: no counts)
      set(Opt.MOVE_SIGNS, full); set(Opt.ARROWS, full);
      { ccue.ui.CardLanding.Hint hm = clean ? ccue.ui.CardLanding.Hint.OFF : ccue.ui.CardLanding.Hint.HOVER;   // the put-away hint: on hover, none on a clean board
        ccue.ui.CardLanding.hint = hm; if (ccnue.ui.GamePanel.cardHintSaver != null) ccnue.ui.GamePanel.cardHintSaver.accept(hm); }
      choose("ccnue.HOVER_PIECES", clean ? HOVER_NONE : HOVER_SHIFT);   // Unit details: With Shift key, the default (Mark, 31 Dec 2026); none on a clean board
      // a card pointed at is still shown large on a clean board (Allan, #ccnue 23 Dec 2026: after choosing it, the cards in
      // the hand and the Scout's choice could not be read without detaching the hand); the clean board's "no pop-ups" are
      // the battlefield's
      ccue.ui.CardZoom.set(ccue.ui.CardZoom.Mode.AUTO); if (ccnue.ui.GamePanel.cardZoomSaver != null) ccnue.ui.GamePanel.cardZoomSaver.accept(ccue.ui.CardZoom.Mode.AUTO);   // Enlarge cards on hover: Automatic (core CardZoom)
    }
    // the play style (core v0.45.0; Mark, 24 Nov 2026: "Not pure manual no. but drag and drop and commands etc, as long as
    // rules are not broken"): the board game's pace drags the pieces, makes each roll by its count (no counts shown before
    // the dice) and starts games with Confirmed rolls; Hands on comes from the Automation answer the Quick setup presets.
    // Doing the admin puts back what it changed. Never Manual.
    if (p.style != was.style) {
      boolean table = p.style == Profile.Style.TABLE;
      if (!CCNUEModule.v5Look()) set(Opt.TABLE_PACE, table);
      if (m.diceModeCfg != null) choose("ccnue.DICE_MODE_52", table ? 0 : 1);   // the v4 and v5 looks: Legacy ribbon, or Moderated
      if (!CCNUEModule.v5Look()) set(Opt.DRAG_MOVE, table);   // (the v4 and v5 looks drag always)
      set(Opt.DICE_PREVIEW, !table && p.help != Profile.BoardHelp.CLEAN);
      if (table) ccue.ui.ChatPlace.suggest(ccue.ui.ChatPlace.Place.RIGHT);   // played through the chat: a column beside the battlefield, unless the player chose a place (core v0.46.0)
    }
    if (p.show != was.show) {
      // Brisk is light (core v0.101.0; Mark, 19 Dec 2026): nothing light graphics turns off (ViewOptions.HEAVY), the
      // results window kept
      boolean brisk = p.show == Profile.Show.BRISK;
      // never the battle close-up or its figures: those are switched on by hand only (Mark, 16 Dec 2026: "these settings
      // should only be enabled manually in a kind of expert mode"; core standard "Zoom and figures are switched on by hand")
      choose("ccnue.DICE_ANIMATION_2", brisk ? DICE_TRAY : DICE_TABLE);
      set(Opt.ANIMATION, !brisk); set(Opt.COMBAT_WINDOW, true);
      set(Opt.MOVE_ANIM, !brisk);
      set(Opt.RING_DICE, p.show == Profile.Show.CINEMATIC);
    }
    if (p.sound != was.sound) { set(Opt.SOUND, p.sound != Profile.Sound.OFF); set(Opt.SOUND_KEY_ONLY, p.sound == Profile.Sound.KEY_MOMENTS); }   // the module's own sound; VASSAL's mute is never touched
    if (p.units != was.units || style >= 0) choosePieces(p.units, style >= 0 ? style : CCNUEModule.storedStyle());
    if (p.opponent != was.opponent && !CCNUEModule.guest()) switch (p.opponent) {
      case SOLO: choose("ccnue.DEFAULT_SIDE", SIDE_SOLO); break;
      case COMPUTER: choose("ccnue.DEFAULT_SIDE", SIDE_RANDOM); choose("ccnue.DEFAULT_OPPONENT", OPP_BERNABOT); break;   // CCN's computer player is BernaBot (Mark, 24 Nov 2026)
      case ONLINE: case EMAIL: choose("ccnue.DEFAULT_SIDE", SIDE_RANDOM); choose("ccnue.DEFAULT_OPPONENT", OPP_HUMAN);
        choose("ccnue.DEFAULT_WHERE", p.opponent == Profile.Opponent.EMAIL ? WHERE_EMAIL : WHERE_ONLINE); break;
    }
    // solo play (core v0.42.0; Mark, 24 Nov 2026): Normal is CCN's Standard solo play, open hands; Power of Three as offered
    if (p.soloMode != was.soloMode && !CCNUEModule.guest()) choose("ccnue.DEFAULT_SOLO_MODE", p.soloMode == Profile.SoloMode.POWER_OF_THREE ? SOLO_PO3 : p.soloMode == Profile.SoloMode.CDG ? SOLO_CDG : SOLO_STANDARD);
    if (p.testReports != was.testReports) set(Opt.TEST_REPORTS, p.testReports);
    if (p.screen != was.screen) ScreenLayoutsCcn.start(m, p.screen);   // the starting layout; kept per set of screens from then on
    for (Runnable r : m.prefsApply) try { r.run(); } catch (RuntimeException e) { /* one preference's apply failing leaves the rest */ }
  }

  @Override public boolean offers(Profile.Units u) { return u != Profile.Units.FIGURES || Arrays.asList(ccnue.ui.ViewOptions.pieceModes()).contains("FIGURES"); }
  /** Normal and Power of Three (Richard Borg); the CDG Solo System (GMT) when CCN has it. */
  @Override public boolean offers(Profile.SoloMode m) { return true; }   // the CDG Solo System from 0.1.267
  /** The Pieces choice by name, or null. */
  static String pieceMode() {
    Configurer c = prefs().getOption("ccnue.PIECES"); if (!(c instanceof StringEnumConfigurer)) return null;
    int i = Arrays.asList(((StringEnumConfigurer) c).getValidValues()).indexOf(c.getValueString()); String[] modes = ccnue.ui.ViewOptions.pieceModes();
    return i >= 0 && i < modes.length ? modes[i] : null;
  }
  /** Blocks in the v5 style are its counters (v5's own blocks); Labels and Figures as named. */
  static void choosePieces(Profile.Units u, int style) {
    java.util.List<String> modes = Arrays.asList(ccnue.ui.ViewOptions.pieceModes());
    String want = u == Profile.Units.FIGURES ? "FIGURES" : u == Profile.Units.LABELS ? "LABELS" : style == 1 && modes.contains("V5") ? "V5" : "BLOCKS";
    int i = modes.indexOf(want); if (i >= 0) choose("ccnue.PIECES", i);
  }
  /** The earlier modules (core v0.44.0; Mark, 24 Nov 2026): v4 (rules free) and v5 (assisted). */
  @Override public String earlierModule(Profile.Earlier e) {
    return e == Profile.Earlier.RULES_FREE ? ccnue.ui.I18n.t("setup.earlier.RULES_FREE") : e == Profile.Earlier.ASSISTED ? ccnue.ui.I18n.t("setup.earlier.ASSISTED") : null;
  }
  /** Like the v4 module preselected (Mark, 19 Dec 2026: "default to v4 if v4 standard module is found but no standard v5
   *  module, but keep the recommendation on UE"); only on a computer that has never answered the Quick setup. */
  @Override public boolean prefersV4Look() {
    return !CCNUEModule.guest() && (m.quickSetup == null || !m.quickSetup.answered()) && EarlierModules.v4NotV5(EarlierModules.foundAll(1500));
  }
  /** The GMT boxes (core v0.114.0; Mark, 24 Dec 2026: GMT asks that one player in each game owns the game). */
  @Override public java.util.List<String> boxes() { return CCNUEModule.guest() ? java.util.Collections.emptyList() : ccnue.ui.GmtBoxes.names(); }
  @Override public boolean offersKeyMoments() { return true; }
  @Override public boolean offersScreen() { return true; }
  @Override public boolean offersOpponent() { return !CCNUEModule.guest(); }
  @Override public boolean offersComputer() { return !CCNUEModule.guest() && !CCNUEModule.PUBLIC; }   // (the public build has no computer player)
}

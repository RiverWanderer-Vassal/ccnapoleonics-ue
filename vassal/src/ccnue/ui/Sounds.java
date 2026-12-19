// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.engine.Msg;

import ccnue.engine.*;
import ccnue.engine.Types.Arm;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.*;
import javax.sound.sampled.*;

/**
 * Battlefield sound effects, in the spirit of the replay videos: card flips and dice from the v5 module; volleys, cannon,
 * the Grand Battery and the melees from real recordings (tools/sounds_period.py, Mark, 18 Nov 2026); marching feet (v5),
 * hooves (tools/sounds_real.py; the guns' team, tools/make_guns_move.sh) and a bugle (tools/sounds.py).
 * Driven by the new log entries since the last screen refresh, so loading or rebuilding a game is silent.
 */
public final class Sounds {
  private Sounds() {}
  private static final Map<String, byte[]> DATA = new HashMap<>();
  private static int heard = -1;
  private static Game heardGame;

  /** Called on every refresh: plays the sounds for log entries added since last time (at most one of each kind per batch). */
  /** A move already heard (shown as it was chosen): its log line is not played again when the move is sent. */
  static int movesHeard;
  /** The marching sound for a unit moved on the battlefield before the move is sent. */
  public static void move(ccnue.engine.Piece p, int hexes) {
    movesHeard++;
    if (!ViewOptions.on(ViewOptions.Opt.SOUND)) return;
    if (!figures()) return;   // blocks: the put-down click comes from the board as the block lands
    Arm a = p.isLeader() ? Arm.LEADER : p.arm();
    String sn = moveSound(a); play(sn, 0, moveGain(sn, hexes), moveMs(hexes));
  }
  /**
   * A unit's movement sound (Mark, 5 Dec 2026, of the Halle film: "marching feet without 'drums' would be better for
   * infantry and please cut the wibbly-wobbly from artillery movement. we had this so much better at one point"):
   * infantry the marching feet CCN had in a19 and CCA has from v4 (snd_v5_move_foot.wav, no drums); cavalry and Leaders the
   * gallop; the guns their team's hooves (snd_guns_move.wav, tools/make_guns_move.sh: no wheel rumble). Until 0.1.326,
   * infantry beat a snare drum (snd_drums) and the guns' limbers swelled 2.4 times a second (snd_limbers).
   */
  static String moveSound(Arm a) { return a == Arm.CAVALRY || a == Arm.LEADER ? "gallop" : a == Arm.ARTILLERY ? "guns_move" : "v5_move_foot"; }
  /** The marching feet are a quiet recording: a short move a little softer, never the gallop's -8 dB. */
  static float moveGain(String sound, int hexes) { return "v5_move_foot".equals(sound) ? (hexes <= 1 ? -3f : 0f) : distanceGain(hexes); }
  /** How long a move is heard: as long as its march on the board and a moment more, then faded (core film standard "A
   *  film is heard as it is seen": never the whole recording running on over the next move). */
  static long moveMs(int hexes) { return (long) (heardInFilm != null && figures() ? BoardCanvas.FILM_WALK_MS : BoardCanvas.HEX_MS) * Math.max(1, hexes) + 450; }
  /**
   * Mark, 4 Nov 2026: blocks get board-game sounds only (dice, cards, shuffle, the bell, blocks set down); figures get
   * every battlefield effect. Dice sounds follow the number of dice; volleys and clashes the dice too; moves the distance.
   */
  static boolean figures() { return ViewOptions.on(ViewOptions.Opt.FIGURES); }
  /** A block set down on the battlefield (blocks view). */
  public static void putDown(int delayMs) { if (ViewOptions.on(ViewOptions.Opt.SOUND) && !figures()) play("v5_click", delayMs); }
  static float distanceGain(int hexes) { return hexes <= 1 ? -8f : hexes == 2 ? -4f : 0f; }
  static float diceGain(int dice) { return dice <= 1 ? -9f : dice == 2 ? -6f : dice == 3 ? -3f : 0f; }
  static String diceSound(int dice) { return dice <= 2 ? "v5_roll_fewdice" : dice <= 4 ? "v5_roll_dice" : "v5_roll_moredice"; }
  /** The number of dice in a log entry (its first set of dice), or 3. */
  static int diceIn(Msg m) {
    for (Object o : m.args) { if (o instanceof Msg.Dice) return ((Msg.Dice) o).faces.size(); if (o instanceof Msg) { int n = diceIn((Msg) o); if (n != 3) return n; } }
    return 3;
  }
  /** Whether a log entry shows dice rolled (its own or in a part of it). */
  static boolean hasDice(Msg m) {
    for (Object o : m.args) { if (o instanceof Msg.Dice && !((Msg.Dice) o).faces.isEmpty()) return true; if (o instanceof Msg && hasDice((Msg) o)) return true; }
    return false;
  }
  static int hexesIn(Msg m) {
    int i = m.key.equals("log.movesWith") ? 2 : 1;
    return m.args.length > i && m.args[i] instanceof Integer ? (Integer) m.args[i] : 1;
  }
  public static void update(Game g) { update(g, 0, false); }
  /** When the step's first hits fall on the board (Clock ms; 0: not known), for the hits' sound. */
  static long hitsAtMs;
  /**
   * The sounds of the steps taken in since the last update. {@code hitsAt}: when the board drops the step's first hits
   * (its own dice's settling time, review of 14 Dec 2026, finding 10: the hits were heard after a fixed settling time,
   * before big rolls had landed); {@code jump}: the board took in a jump (a load, a catch-up), which is not heard, the
   * same rule as the board's (BoardCanvas.STEP_BURST).
   */
  public static void update(Game g, long hitsAt, boolean jump) {
    hitsAtMs = hitsAt;
    List<Msg> log = g.logMsgs();
    if (jump) { heardGame = g; heard = log.size(); return; }
    if (g != heardGame && heardGame != null && heard >= 0 && log.size() >= heard && log.size() - heard <= 30) heardGame = g; // same game rebuilt by an action
    if (g != heardGame || heard < 0 || log.size() < heard || log.size() - heard > 30) { heardGame = g; heard = log.size(); return; }
    if (!ViewOptions.on(ViewOptions.Opt.SOUND)) { heard = log.size(); return; }
    boolean fig = figures();
    // the battle close-up (Mark, 15 Nov 2026): the fire and its hits heard as with figures, in any display mode
    boolean battle = fig || ViewOptions.on(ViewOptions.Opt.BATTLE_CLOSEUP);
    Set<String> done = new HashSet<>();
    int delay = 0;
    for (int i = heard; i < log.size(); i++) {
      Msg m = log.get(i); String k = plain(m.key);
      if (k.startsWith("log.meleeAttack") || k.startsWith("log.bonusAttack")) { attackerId = m.args.length > 0 ? pieceId(m.args[0]) : null; targetId = m.args.length > 1 ? pieceId(m.args[1]) : null; }
      Arm arm = armOf(g, m, 0);
      boolean roll = k.equals("log.firesAt") || k.equals("log.firesAtLeader") || k.equals("log.meleeRoll") || k.equals("log.battlesBack") || k.equals("log.retire")
          || k.equals("log.rollsAgainstLeader") || k.startsWith("log.squareFirst") || k.equals("log.strikesFirst") || k.equals("log.chargeIfCharged") || k.equals("log.lancers");
      // every roll is heard (Corunna, Mark, 16 Nov 2026 [t3.4.118]: "dice roll sounds not happening"): Leader checks,
      // Élan, Rally, Fall Back, reforms and the scenarios' own rolls were silent, only combat's had the dice
      boolean dicey = roll || hasDice(m);
      int dice = dicey ? diceIn(m) : 0;
      if (dicey) delay = once(done, diceSound(dice), delay, 0);   // the dice, in both views
      if (k.equals("log.plays") || k.startsWith("log.epicPlays")) delay = once(done, "v5_flip", delay, 0);
      else if (k.equals("log.turn")) { if (!keyOnly()) delay = once(done, "v5_1bell", delay, 0); }
      else if (k.equals("log.deckExhausted") || k.equals("log.elanReshuffle")) delay = once(done, "v5_shuffle", delay, 0);
      else if (k.startsWith("log.moves") && movesHeard > 0) movesHeard--;
      else if (k.startsWith("log.moves") || k.startsWith("log.retreats") || k.startsWith("log.retires") || k.equals("log.takesGround") || k.equals("log.breakthrough")) {
        if (fig) { int hx = k.startsWith("log.moves") ? hexesIn(m) : 1; String sn = moveSound(arm); if (done.add(sn)) play(sn, delay, moveGain(sn, hx), moveMs(hx)); }
        else if (!ViewOptions.on(ViewOptions.Opt.MOVE_ANIM)) delay = once(done, "v5_click", delay, 0);   // otherwise the click comes as the block lands
      }
      else if (!battle || !fig && !fireOrHits(k)) {   // blocks: board-game sounds only (with the close-up, all but the fire and its hits)
        if ((k.equals("log.formsSquare") || k.equals("log.hastySpare"))) delay = once(done, "v5_fliplo", delay, 0);
        else if (k.startsWith("log.loses")) { int n = m.args.length > 1 && m.args[1] instanceof Integer ? (Integer) m.args[1] : 1; delay = once(done, "v5_" + Math.min(3, Math.max(1, n)) + "hits", delay, hitsGap(delay)); }
        // banners won or lost: the side bar's call once the cause has been shown (GamePanel.watchBanners)
        else if (k.equals("log.winsWith")) delay = once(done, "v5_1bell", delay, 300);
      }
      // the Grand Battery (Mark, 20 Nov 2026: "one cannonade per participated unit. HA cannonade 60% of the volume"): the
      // firing battery and each battery joining it, one after another; the fire line that follows is not heard again
      else if (k.equals("log.grandBattery")) { delay = battery(g, m, delay); done.add("battery"); }
      else if (k.equals("log.firesAt") || k.equals("log.firesAtLeader")) {
        Piece f = piece(g, m.args.length > 0 ? pieceId(m.args[0]) : null);
        if (arm == Arm.ARTILLERY && done.contains("battery") && whyHas(m, "why.grandBattery")) { }
        else if (arm == Arm.ARTILLERY && rocket(g, f)) delay = once(done, "rocket", delay, 350);
        else if (arm == Arm.ARTILLERY) delay = once(done, "cannon", delay, 350, gunGain(f));
        else delay = once(done, musketStyle(g, f, m), delay, 350, volleyGain(dice));
      }
      else if (k.startsWith("log.meleeAttack") || k.startsWith("log.bonusAttack")) { if (arm == Arm.CAVALRY) delay = once(done, "gallop", delay, 0); }
      else if (k.equals("log.meleeRoll") || k.equals("log.battlesBack") || k.equals("log.retire") || k.equals("log.rollsAgainstLeader") || k.equals("log.chargeIfCharged")) { String sn = meleeSound(g, m); delay = once(done, sn, delay, 300, sn.startsWith("musket") ? 0f : diceGain(dice)); }
      else if (k.startsWith("log.squareFirst") || k.equals("log.strikesFirst")) delay = once(done, k.startsWith("log.squareFirst") ? musket(dice) : meleeSound(g, m), delay, 300, k.startsWith("log.squareFirst") ? volleyGain(dice) : diceGain(dice));
      else if ((k.equals("log.formsSquare") || k.equals("log.hastySpare"))) delay = once(done, "v5_fliplo", delay, 0);
      else if (k.startsWith("log.loses")) { int n = m.args.length > 1 && m.args[1] instanceof Integer ? (Integer) m.args[1] : 1; delay = once(done, "v5_" + Math.min(3, Math.max(1, n)) + "hits", delay, hitsGap(delay)); }
      else if (k.equals("log.gainsBanner")) { Msg why = m.args.length > 3 && m.args[3] instanceof Msg ? (Msg) m.args[3] : null; if (why != null && why.key.startsWith("why.")) delay = once(done, "collapse", delay, 200); }   // the banner's own call comes from the side bar
      else if (k.equals("log.winsWith")) delay = once(done, "bugle", delay, 300);
      // a Leader lost: CCA's mournful call, the UE standard for Leader hits (Mark, 23 Nov 2026, Hougoumont [t7.2.180]); the
      // old collapse where the build has no such sound
      else if (k.startsWith("log.leaderHit") || k.equals("log.escapeCaught")) delay = once(done, hasLeaderLost() ? "leader_lost" : "collapse", delay, 150);
    }
    heard = log.size();
  }
  /** The hits are heard as the blocks come off, once the dice have landed (Mark, 16 Nov 2026, Rolica [t1.4.28]: "sound effect
   *  for a hit appears a little before the dice roll finishes. It should be a little after"): after the dice's settling time. */
  /** A roll's line where every die hit (log.firesAtAll, log.meleeRollAll) sounds as the roll's own line. */
  static String plain(String k) { return "log.firesAtAll".equals(k) ? "log.firesAt" : "log.meleeRollAll".equals(k) ? "log.meleeRoll" : k; }
  static int hitsGap(int delay) {
    if (!(ViewOptions.on(ViewOptions.Opt.ANIMATION) || ViewOptions.on(ViewOptions.Opt.DICE_ON_BOARD))) return 250;
    int fixed = (int) BoardCanvas.settleMs() + 150;
    if (hitsAtMs <= 0) return fixed;
    return (int) Math.max(150, hitsAtMs - Clock.now() + 100 - delay);   // as the first block falls, never before
  }
  /** The firing and hits stage of combat (the battle close-up's sounds): fire, melee, battle back and the blocks lost;
   *  not Leader checks, retreats, banners or the game's end. */
  static boolean fireOrHits(String k) {
    k = plain(k);
    return k.equals("log.firesAt") || k.equals("log.firesAtLeader") || k.equals("log.grandBattery") || k.startsWith("log.meleeAttack") || k.startsWith("log.bonusAttack")
        || k.equals("log.meleeRoll") || k.equals("log.battlesBack") || k.equals("log.retire") || k.equals("log.rollsAgainstLeader") || k.equals("log.chargeIfCharged")
        || k.startsWith("log.squareFirst") || k.equals("log.strikesFirst") || k.startsWith("log.loses");
  }
  /** The pieces of the melee in progress (its attack line): for the battle back and the attacker's target. */
  static Integer attackerId, targetId;
  /** Period sounds (Mark, 17-18 Nov 2026; tools/sounds_period.py): a battalion's volley by the attack's dice, by ranks from
   *  four; the louder the more dice, but even one die is a whole line firing. */
  static String musket(int dice) { return "musket_" + Math.max(1, Math.min(6, dice)); }
  /**
   * A unit's fire (Mark, 20 Nov 2026: "Muskets use B for all, scaled on the number of blocks - topping out at 4. Light
   * inf should sound more ragged"): file firing, its line and number of shots by the firing unit's blocks, 1 to 4 (more
   * blocks sound as 4); light infantry fire ragged, in loose knots of shots with pauses. The volume still follows the
   * dice. Falls back to the volley by dice when the module has none of these.
   */
  static String musketStyle(Game g, Piece f, Msg m) {
    if (f == null) return "musket_4";
    int n = Math.max(1, Math.min(4, f.blocks));
    return (f.type.is(Types.Trait.LIGHT_INF) ? "musket_light_" : "musket_file_") + n;
  }
  static float volleyGain(int dice) { return dice <= 1 ? -4f : dice == 2 ? -2f : 0f; }
  /** Horse Artillery's guns are lighter: heard at 60% of a foot battery's volume (Mark, 20 Nov 2026), -4.4 dB. */
  static final float HA_GAIN = (float) (20 * Math.log10(0.6));
  static float gunGain(Piece p) { return p != null && p.type != null && p.type.is(Types.Trait.HORSE_ART) ? HA_GAIN : 0f; }
  /** The British Rocket Battery firing rockets (the Rockets option): its own sound (Mark, 20 Nov 2026). */
  static boolean rocket(Game g, Piece p) { return p != null && p.type != null && p.type.is(Types.Trait.ROCKET) && g.option("ROCKETS"); }
  /** Gap between the batteries of a Grand Battery, so each is heard. */
  static final int BATTERY_GAP = 260;
  /** One cannonade for each battery of a Grand Battery: the firing one (the line's third argument), then those joining
   *  it (its first, a list); Horse Artillery quieter, rockets their own. Returns when the last one starts. */
  static int battery(Game g, Msg m, int delay) {
    List<Integer> ids = new ArrayList<>();
    Integer firer = m.args.length > 2 ? pieceId(m.args[2]) : null; if (firer != null) ids.add(firer);
    Object j = m.args.length > 0 ? m.args[0] : null;
    if (j instanceof Msg.Join) { for (Object o : ((Msg.Join) j).parts) { Integer id = pieceId(o); if (id != null) ids.add(id); } }
    else { Integer id = pieceId(j); if (id != null) ids.add(id); }
    int at = delay + 350;
    for (int i = 0; i < ids.size(); i++) {
      Piece p = piece(g, ids.get(i));
      if (i > 0) at += BATTERY_GAP;
      boolean r = rocket(g, p); play(r ? "rocket" : "cannon", at, r ? 0f : gunGain(p));
    }
    return at;
  }
  /** Whether a log line's reasons name this one (the Grand Battery, Combined Arms). */
  static boolean whyHas(Msg m, String key) {
    for (Object o : m.args) { if (o instanceof Msg && (((Msg) o).key.equals(key) || whyHas((Msg) o, key))) return true; if (o instanceof Msg.Join) for (Object x : ((Msg.Join) o).parts) if (x instanceof Msg && (((Msg) x).key.equals(key) || whyHas((Msg) x, key))) return true; }
    return false;
  }
  /** Melee, by who fights whom (Mark, 18 Nov 2026): infantry stand and fire as they close (the synthesised clashes of 3 Nov
   *  with the files' fire), larger for a unit of more than 2 blocks; cavalry against cavalry sabre on sabre; cavalry against
   *  infantry, or against a square (the square's fire); a square battling back fires a volley of one die; Combined Arms the
   *  guns' canister first; a battle back the defender's own, shorter. */
  static String meleeSound(Game g, Msg m) {
    Piece a = piece(g, m.args.length > 0 ? pieceId(m.args[0]) : null);
    if (a == null) return "inf_melee_small";
    String k = plain(m.key);
    boolean back = k.equals("log.battlesBack") || k.equals("log.strikesFirst");
    if (a.inSquare()) return "musket_1";
    Piece t = piece(g, back ? attackerId : targetId);
    boolean big = a.blocks > 2;
    if (k.equals("log.meleeRoll") && whyHas(m, "why.combinedArms")) return a.arm() == Arm.CAVALRY ? "combined_cav" : "combined_inf";
    if (a.arm() == Arm.CAVALRY) {
      if (t != null && !t.isLeader() && t.arm() == Arm.INFANTRY) return t.inSquare() ? "cav_vs_square" : "cav_vs_inf";
      if (t != null && !t.isLeader() && t.arm() == Arm.ARTILLERY) return "cav_vs_inf";
      return big ? "cav_melee_large" : "cav_melee_small";
    }
    if (back) return "battle_back_inf";
    return big ? "inf_melee_large" : "inf_melee_small";
  }
  static Piece piece(Game g, Integer id) { try { return id == null ? null : g.piece(id); } catch (RuntimeException e) { return null; } }
  static Arm armOf(Game g, Msg m, int i) {
    Integer id = m.args.length > i ? pieceId(m.args[i]) : null; if (id == null) return null;
    try { return g.piece(id).arm(); } catch (RuntimeException e) { return null; }
  }
  /** A piece named in a log line: the id of a piece reference (as logged, with its hex, or plain), or null. */
  static Integer pieceId(Object o) {
    if (o instanceof ccnue.engine.At) return ((ccnue.engine.At) o).id;
    if (o instanceof Msg.P) return ((Msg.P) o).id;
    return null;
  }
  private static int once(Set<String> done, String name, int delay, int gap) { return once(done, name, delay, gap, 0f); }
  private static int once(Set<String> done, String name, int delay, int gap, float gainDb) {
    if (!done.add(name)) return delay;
    int at = delay + gap; play(name, at, gainDb); return at;
  }

  /** Key moments only (Quick setup; Mark, 22 Nov 2026): the dice, hits, a Leader lost and victory; nothing else is heard. */
  static boolean keyOnly() { return ViewOptions.on(ViewOptions.Opt.SOUND_KEY_ONLY); }
  static boolean keyMoment(String name) {
    return name.startsWith("v5_roll") || name.matches("v5_[1-3]hits") || name.equals("collapse") || name.equals("leader_lost") || name.equals("bugle") || name.equals("v5_1bell");
  }
  private static Boolean leaderLost;
  /** The build carries CCA's Leader-lost call (art/snd_leader_lost.wav). */
  static boolean hasLeaderLost() {
    if (leaderLost == null) { try (InputStream in = Art.stream("snd_leader_lost.wav")) { leaderLost = in != null; } catch (Exception e) { leaderLost = false; } }
    return leaderLost;
  }
  public static void play(String name, int delayMs) { play(name, delayMs, 0f); }
  /** gainDb: 0 = as recorded, negative = quieter (e.g. one die rather than five). */
  public static void play(String name, int delayMs, float gainDb) { play(name, delayMs, gainDb, 0); }
  /** lenMs: in a film, the sound is cut there and faded out (core ccue.film.SoundMix.cut); 0 = whole. */
  public static void play(String name, int delayMs, float gainDb, long lenMs) {
    if (keyOnly() && !keyMoment(name)) return;
    List<Object[]> f = heardInFilm;
    if (f != null) { synchronized (f) { f.add(lenMs > 0 ? new Object[] { Clock.now() + Math.max(0, delayMs), name, gainDb, lenMs } : new Object[] { Clock.now() + Math.max(0, delayMs), name, gainDb }); } return; }   // a video's sound track, never this computer's speakers
    pendingUntil = Math.max(pendingUntil, System.currentTimeMillis() + Math.max(0, delayMs) + 150);
    if (delayMs <= 0) { start(name, gainDb); return; }
    javax.swing.Timer t = new javax.swing.Timer(delayMs, e -> start(name, gainDb)); t.setRepeats(false); t.start();
  }
  /** When the last sound already scheduled starts (ms clock): moves from the room wait for it, so a turn's bell never
   *  rings before the hits of the fight before it (Mark, 8 Dec 2026, Turn-based play back). */
  static volatile long pendingUntil;
  public static boolean pending() { return System.currentTimeMillis() < pendingUntil; }
  /** A video is being made (GameFilm): each sound goes here as {film clock ms, name, gain dB} instead of being played. */
  public static volatile List<Object[]> heardInFilm;
  /** A sound's recording (snd_NAME.wav, or its stand-in in a module built without the period sounds), or null. */
  public static byte[] data(String name) { return bytes(name); }
  private static void start(String name, float gainDb) {
    byte[] b = bytes(name); if (b == null) return;
    new Thread(() -> {
      try (AudioInputStream in = AudioSystem.getAudioInputStream(new ByteArrayInputStream(b))) {
        Clip c = AudioSystem.getClip(); c.open(in);
        if (gainDb != 0f && c.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
          FloatControl fc = (FloatControl) c.getControl(FloatControl.Type.MASTER_GAIN);
          fc.setValue(Math.max(fc.getMinimum(), Math.min(fc.getMaximum(), gainDb)));
        }
        c.addLineListener(ev -> { if (ev.getType() == LineEvent.Type.STOP) c.close(); });
        c.start();
      } catch (Exception | LinkageError ignored) { }   // no audio device: stay silent
    }, "ccnue-sound").start();
  }
  private static synchronized byte[] bytes(String name) {
    byte[] b = DATA.computeIfAbsent(name, n -> {
      try (InputStream in = Art.stream("snd_" + n + ".wav")) { return in == null ? null : in.readAllBytes(); } catch (Exception e) { return null; }
    });
    String f = b == null ? FALLBACK.get(name.replaceFirst("_[1-6]$", "_N")) : null;   // a module built without the period sounds
    return f == null ? b : bytes(f);
  }
  private static final Map<String, String> FALLBACK = Map.ofEntries(Map.entry("guns_move", "gallop"), Map.entry("v5_move_foot", "drums"),Map.entry("musket_N", "musket"), Map.entry("grand_battery", "cannon"), Map.entry("rocket", "cannon"), Map.entry("musket_file_N", "musket_4"), Map.entry("musket_light_N", "musket_4"),
      Map.entry("inf_melee_small", "melee_small"), Map.entry("inf_melee_large", "melee_large"), Map.entry("battle_back_inf", "melee_small"),
      Map.entry("cav_melee_small", "melee_small"), Map.entry("cav_melee_large", "melee_large"), Map.entry("cav_vs_inf", "melee_large"),
      Map.entry("cav_vs_square", "musket"), Map.entry("combined_inf", "melee_large"), Map.entry("combined_cav", "melee_large"));
}

package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccnue.engine.Decision.Kind;
import ccnue.engine.Types.*;
import ccue.engine.Side;
import ccue.engine.Msg;
import java.util.*;

/**
 * Community options that any scenario may use, from Mark Benson's unofficial rules (Mark, 6 Nov 2026: "most of my
 * scenario rules are independently optional; some are generic options or could be"). Each is an option chosen at the
 * start; a game without it plays as before.
 *
 * <p><b>The Grumblers</b> (GRUMBLERS; "The Grumblers - Mini-Expansion for C&amp;C Napoleonics", v1.0), offered where the
 * French field Old Guard:
 * <ul>
 * <li><i>La Garde Recule!</i> Each French Old Guard unit carries a French Victory Banner token. If the unit retreats as a
 *     result of melee combat, or is eliminated, the token is removed and the opposing side gains a Victory Banner (on top
 *     of the normal rules: an Old Guard unit eliminated costs two banners in all).</li>
 * <li><i>Vive l'Empereur!</i> A card held face up by the French. On the French turn, after Movement, if one or more Old
 *     Guard units are adjacent to an enemy unit, each other understrength French infantry unit within 2 hexes (of such an
 *     Old Guard unit) rallies a block; Old Guard units do not rally. Discarded after use, or if Napoleon is eliminated
 *     (where Napoleon has no block on the board, it is discarded only once used).</li>
 * </ul>
 * State: {@link Game#marks} ("GARDE:&lt;unit id&gt;" once a token is removed, "VIVE:&lt;side&gt;" once the card is gone,
 * "VIVEASK:&lt;side&gt;" the turn it was last offered).
 */
public final class Community {
  private Community() {}

  static final String GRUMBLERS = "GRUMBLERS";
  /** Scenario options (scenoption lines) of Mark's adapted Grand Battle notes (GX01 Borodino v3.3, Extended Special Rules). */
  static final String SQUARES = "SQUARE_ADJ", UNWELL = "NAP_UNWELL", WARSAW = "WARSAW", LAST_RESERVE = "LAST_RESERVE", NIGHT = "NIGHT_WITHDRAWAL";
  /** GX02 Waterloo, from Mark's Grand Battle Waterloo Battle Notes: impetuous British cavalry; Allied Line Infantry retreat 2
   *  hexes a flag (unit flag retreat2=ALLIED_RETREAT2); La Garde Recule! as the notes give it for Waterloo. */
  /** GX01: Mother Russia superseded by Paper Strength upgrades (each Corps Commander, then Kutuzov). */
  static final String PAPER = "RUSSIAN_PAPER";
  static final String IMPETUOUS = "WL_IMPETUOUS", ALLIED_RETREAT2 = "ALLIED_RETREAT2", GARDE_WL = "WL_GARDE", GUARD_LANCERS = "WL_GUARD_LANCERS";
  /** GX02 Waterloo (Mark, 11 Nov 2026; a Community option, off by default): Blücher, commanding the Prussians, is an
   *  Iconic Commander ("No Quarter", with the Iron Will counters the Prussians gain) beside Wellington. */
  static final String BLUCHER_WL = "WL_BLUCHER";
  /** The Community options of this class, in the order the scenario chooser shows them. */
  public static final List<String> OPTIONS = Collections.unmodifiableList(Arrays.asList(GRUMBLERS, "SQUARE_ADJ", Dispatches.OPT, GrandBattle.CORPS_HAND));
  /** GB1_CORPS_HAND (Corps Commander hand limit, {@link GrandBattle#CORPS_HAND}): Grand Battles, 1st edition, 8 players. */
  public static final String CORPS_HAND = GrandBattle.CORPS_HAND;

  /** Scenario options that are Community rules (offered with the Community options, not with the scenario's own). */
  public static final Set<String> SCENARIO_OPTIONS = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(UNWELL, WARSAW, LAST_RESERVE, NIGHT, PAPER, IMPETUOUS, ALLIED_RETREAT2, GARDE_WL, GUARD_LANCERS, BLUCHER_WL)));
  /** Whether the option can apply to this scenario (The Grumblers: French Old Guard in the order of battle). */
  public static boolean applies(Scenario s, String o) {
    if ("SQUARE_ADJ".equals(o)) return true;
    if (Dispatches.OPT.equals(o)) return s.cols >= 20;   // Epic and Grand Battles (it takes effect with 6 or 8 players)
    if (GrandBattle.CORPS_HAND.equals(o)) return s.cols >= 26;   // Grand Battles (it takes effect with the 1st edition and 8 players)
    if (GRUMBLERS.equals(o)) { for (String[] u : s.units) if (u.length > 2 && "FRENCH".equals(u[1]) && "OG".equals(u[2])) return true; return false; }
    return false;
  }

  static boolean grumblers(Game g) { return g.option(GRUMBLERS); }
  static boolean oldGuard(Piece p) { return p != null && !p.isLeader() && p.type != null && p.nation == Nation.FRENCH && p.type.code.equals("OG"); }

  // ------------------------------------------------------------------ Paper Strength upgrades (GX01, Mark's notes v3.3)

  /*
   * Instead of the pre-battle Mother Russia roll: each Russian Corps Commander gives a Paper Strength upgrade to one Line
   * Infantry unit and one Line or Light Infantry unit in his section; then Kutuzov gives one to a Line Infantry, a Light
   * Infantry and a Foot Artillery unit, each in a different section. An upgrade is the unit's missing block (paper
   * strength); with the Russian Suvorov variant, a full-strength Line or Light Infantry unit takes the Paper Strength
   * marker instead of a 5th block (Mark, 6 Nov 2026).
   */
  static boolean paperOn(Game g, Side s) { return g.option(PAPER) && g.scenario.motherRussia.containsKey(s); }
  static boolean upgradable(Game g, Piece p, String code) {
    if (p.gone || p.hex == null || p.isLeader() || p.nation != Nation.RUSSIAN || !p.type.code.equals(code)) return false;
    if (p.blocks < p.full()) return true;
    return g.option("SUVOROV") && !p.paperMarker && (code.equals("LN") || code.equals("LT"));
  }
  static void upgrade(Game g, Piece p) {
    if (p.blocks < p.full()) { p.blocks++; g.log("log.motherRussiaBlock", Msg.p(p), p.blocks); }
    else { p.paperMarker = true; g.log("log.motherRussiaMarker", Msg.p(p)); }
  }
  static final class PaperProc implements Game.Proc {
    final Side side; int step; boolean ended; final Set<Board.Flank> cicUsed = EnumSet.noneOf(Board.Flank.class);
    static final Board.Flank[] FLANKS = { Board.Flank.LEFT, Board.Flank.CENTER, Board.Flank.RIGHT };
    PaperProc(Side side) { this.side = side; }
    /** Step 0..5: the three Corps Commanders (Line, then Line or Light); 6..8: Kutuzov (Line, Light, Foot Artillery). */
    List<Piece> candidates(Game g) {
      List<Piece> l = new ArrayList<>();
      for (Piece p : g.pieces) {
        if (p.side != side) continue;
        if (step < 6) {
          Board.Flank f = FLANKS[step / 2];
          if (p.hex == null || !g.board.flanks(p.hex, side).contains(f)) continue;
          if (upgradable(g, p, "LN") || (step % 2 == 1 && upgradable(g, p, "LT"))) l.add(p);
        } else {
          String code = step == 6 ? "LN" : step == 7 ? "LT" : "FA";
          if (!upgradable(g, p, code)) continue;
          boolean free = false; for (Board.Flank f : g.board.flanks(p.hex, side)) if (!cicUsed.contains(f)) free = true;
          if (free) l.add(p);
        }
      }
      return l;
    }
    @Override public Decision run(Game g) {
      while (step < 9) {
        List<Piece> c = candidates(g);
        if (!c.isEmpty()) {
          String k = step < 6 ? "prompt.paper.corps" + (step % 2) : "prompt.paper.cic" + (step - 6);
          Decision d = step < 6 ? g.dec(Kind.SELECT_PIECE, side, k, Msg.k("flank." + FLANKS[step / 2])) : g.dec(Kind.SELECT_PIECE, side, k);
          for (Piece p : c) d.pieces.add(p.id);
          return d;
        }
        g.log("log.paper.none", side); step++;
      }
      if (!ended) { ended = true; g.log("log.paper.done", side); g.beginBattle(); }   // once (beginBattle may push procedures of its own)
      return null;
    }
    @Override public boolean accept(Game g, Action a) {
      if (step >= 9 || a.type != Action.Type.SELECT_PIECE) return false;
      Piece p = g.piece(a.intArg(0));
      if (p == null || !candidates(g).contains(p)) return false;
      if (step >= 6) for (Board.Flank f : g.board.flanks(p.hex, side)) if (!cicUsed.contains(f)) { cicUsed.add(f); break; }
      upgrade(g, p); step++;
      return true;
    }
  }

  // ------------------------------------------------------------------ GX02 Waterloo (Mark's battle notes)

  /** Impetuous British Cavalry: British (not Allied) cavalry must take ground after regular or bonus combat, and the extra
   *  hex after regular combat when one is free, towards the nearest enemy (the Allied player's choice if equidistant). */
  /**
   * Guard Lancers (Mark, 6 Nov 2026, WL_GUARD_LANCERS; the rule corrected by Mark, 10 Dec 2026): the official GX02 has no
   * Guard Lancers unit, so the French Guard Heavy Cavalry carry their support, shown on the unit as "GLNCR". As the Lancers
   * rule has it, it applies when the unit attacks, on First Strike, or on a Charge if Charged, never on a Battle Back, and not
   * against Cuirassiers: it re-rolls up to 2 of its flags, once a battle. The first such contact spends it, flags or not.
   */
  public static boolean guardLancersCarrier(Game g, Piece p) {
    return g.option(GUARD_LANCERS) && p != null && p.nation == Nation.FRENCH && p.type != null && "GHC".equals(p.type.code) && !p.gone;
  }
  /** Whether the support is still unspent. */
  public static boolean guardLancersReady(Game g, Piece p) { return guardLancersCarrier(g, p) && !g.marks.containsKey("GLANCERS:" + p.id); }
  /** Whether this unit's support applies to a roll against {@code vs} (null: not known, e.g. a test). */
  static boolean guardLancers(Game g, Piece p, Piece vs) {
    return guardLancersReady(g, p) && (vs == null || vs.type == null || !vs.type.is(Trait.CUIRASSIER));
  }
  /** The faces after the Guard Lancers' re-roll (the same list when nothing was re-rolled); spends the ability. */
  static List<Face> guardLancersReroll(Game g, Piece who, Piece vs, List<Face> f) {
    if (!guardLancers(g, who, vs)) return f;
    g.marks.put("GLANCERS:" + who.id, 1);
    int n = Math.min(2, Combat.count(f, Face.FLAG));
    if (n == 0) { g.log("log.guardLancers.none", Msg.p(who)); return f; }
    List<Face> nf = new ArrayList<>(); int left = n;
    for (Face x : f) if (x == Face.FLAG && left > 0) { nf.add(g.rollDie()); left--; } else nf.add(x);
    g.log("log.guardLancers", Msg.p(who), n, Msg.dice(f), Msg.dice(nf));
    return nf;
  }
  /** For the dice tray: the dice that stood and the up to 2 re-rolled ones. */
  @SuppressWarnings("unchecked")
  static List<Face>[] guardLancersSplit(List<Face> before, List<Face> after) {
    List<Face> kept = new ArrayList<>(), again = new ArrayList<>(); int left = 2;
    for (int i = 0; i < before.size(); i++) if (before.get(i) == Face.FLAG && left > 0) { again.add(after.get(i)); left--; } else kept.add(after.get(i));
    return new List[] { kept, again };
  }
  /** Every die thrown: the first throw, then the re-rolled dice. */
  static List<Face> guardLancersThrown(List<Face> first, List<Face> again) { List<Face> t = new ArrayList<>(first); t.addAll(again); return t; }
  static boolean impetuousBritish(Game g, Piece a) { return g.option(IMPETUOUS) && a.arm() == Arm.CAVALRY && a.nation == Nation.BRITISH; }
  /** Of these hexes, those nearest an enemy unit (all of them when there is none). */
  static List<Hex> towardsEnemy(Game g, Piece a, List<Hex> hexes) {
    int best = Integer.MAX_VALUE; Map<Hex, Integer> d = new HashMap<>();
    for (Hex h : hexes) {
      int m = Integer.MAX_VALUE;
      for (Piece p : g.pieces) if (!p.gone && p.hex != null && !p.isLeader() && p.side != a.side) m = Math.min(m, Board.distance(h, p.hex));
      d.put(h, m); best = Math.min(best, m);
    }
    List<Hex> l = new ArrayList<>(); for (Hex h : hexes) if (d.get(h) == best) l.add(h);
    return l;
  }

  // ------------------------------------------------------------------ La Garde Recule!

  /** An Old Guard unit retreated after melee, or was eliminated: its token is removed and the enemy gains a banner. */
  static void gardeRecule(Game g, Piece p, boolean eliminated) {
    gardeWaterloo(g, p, eliminated);
    if (!grumblers(g) || g.option(GARDE_WL) || !oldGuard(p) || g.phase == Game.Phase.OVER) return;   // Mark's Waterloo version replaces it
    String k = "GARDE:" + p.id;
    if (g.marks.containsKey(k)) return;
    g.marks.put(k, 1);
    g.log(eliminated ? "log.garde.lost" : "log.garde.recule", Msg.p(p));
    g.gainBanner(p.side.other(), Msg.of("why.garde", Msg.p(p)));
  }
  /**
   * La Garde Recule! as Mark's Waterloo notes give it (WL_GARDE): the first time an Old Guard unit retreats from a melee, or
   * when the last Old Guard unit is destroyed, the Allies gain 1 additional Victory Banner; 1 at most.
   */
  static void gardeWaterloo(Game g, Piece p, boolean eliminated) {
    if (!g.option(GARDE_WL) || !oldGuard(p) || g.marks.containsKey("GARDEWL") || g.phase == Game.Phase.OVER) return;
    if (eliminated) { for (Piece x : g.pieces) if (oldGuard(x) && x.side == p.side && !x.gone) return; }   // not the last one yet
    g.marks.put("GARDEWL", 1);
    g.log(eliminated ? "log.garde.lastLost" : "log.garde.recule", Msg.p(p));
    g.gainBanner(p.side.other(), Msg.of("why.garde", Msg.p(p)));
  }
  /** The Old Guard units still carrying their token (shown on the board). */
  public static boolean gardeToken(Game g, Piece p) { return grumblers(g) && !g.option(GARDE_WL) && oldGuard(p) && !p.gone && !g.marks.containsKey("GARDE:" + p.id); }

  // ------------------------------------------------------------------ GX01 Borodino (Mark's battle notes)

  /** Napoleon unwell: no further Iconic Commander advantage after the initial card draw (no Scout keep). */
  static boolean unwell(Game g, Side s) { return g.option(UNWELL) && (g.iconic(s, "NAPOLEON") || g.scenario.scoutKeep.contains(s)); }

  /**
   * The Emperor's Last Reserve: when a second French Guard infantry or Guard cavalry unit is eliminated, the enemy gains
   * a further Victory Banner (once; on top of La Garde Recule!).
   */
  static void lastReserve(Game g, Piece p, Side by) {
    if (!g.option(LAST_RESERVE) || p.type == null || !p.type.is(Trait.GUARD) || p.nation != Nation.FRENCH || p.arm() == Arm.ARTILLERY || g.marks.containsKey("RESERVE") || g.phase == Game.Phase.OVER) return;
    int lost = 0;
    for (Piece x : g.pieces) if (x.gone && !x.exited && x.side == p.side && x.type != null && x.type.is(Trait.GUARD) && x.nation == Nation.FRENCH && x.arm() != Arm.ARTILLERY) lost++;
    if (lost < 2) return;
    g.marks.put("RESERVE", 1);
    g.log("log.lastReserve", p.side);
    g.gainBanner(p.side.other(), Msg.of("why.lastReserve"));
  }

  /**
   * A Leader of Honor who starts off the board ("honor: SIDE Name offboard", GX01 Barclay): when any other Leader of Honor
   * of his side is removed from the board, his player places him on an empty baseline hex of the sub-section the other
   * leader left (either sub-section from a boundary hex; the whole section on a board without sub-sections). He may be
   * ordered on any later turn. (Mark's rule places him beside the baseline, entering it as his first hex of movement.)
   */
  static void honorRemoved(Game g, Piece l, Hex was) {
    if (g.it == null || was == null || !g.it.honors.containsKey(l.id) || g.phase == Game.Phase.OVER) return;
    for (Inspired.Honor h : g.it.honors.values()) {
      Piece w = g.piece(h.leader);
      if (h.side != l.side || w == l || w.gone || w.hex != null || !"honor".equals(w.reserve)) continue;
      List<Hex> hexes = entryHexes(g, l.side, was, w);
      if (hexes.isEmpty()) { g.log("log.honorEntryNone", Msg.p(w)); return; }
      g.push(new HonorEntryProc(w.id, hexes));
      return;
    }
  }
  static List<Hex> entryHexes(Game g, Side s, Hex was, Piece w) {
    Board b = g.board; int row = b.baselineRow(s);
    List<Hex> l = new ArrayList<>();
    for (Hex h : b.allHexes()) {
      if (h.r != row || g.occupied(h) || g.impassable(h, w)) continue;
      boolean same = false;
      for (Board.Flank f : b.flanks(was, s)) {
        if (!b.flanks(h, s).contains(f)) continue;
        if (!b.isGrand()) { same = true; break; }
        Set<Integer> a = b.halves(was, s, f), c = b.halves(h, s, f);
        for (Integer i : a) if (c.contains(i)) same = true;
      }
      if (same) l.add(h);
    }
    return l;
  }
  static final class HonorEntryProc implements Game.Proc {
    final int leader; final List<Hex> hexes; boolean done;
    HonorEntryProc(int leader, List<Hex> hexes) { this.leader = leader; this.hexes = hexes; }
    @Override public Decision run(Game g) {
      if (done) return null;
      Piece w = g.piece(leader);
      Decision d = g.dec(Kind.SELECT_HEX, w.side, "prompt.honorEntry", Msg.p(w));
      d.hexes.addAll(hexes); d.pieces.add(leader);
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.SELECT_HEX || a.arg(0) == null) return false;
      Hex h = Board.parse(a.arg(0));
      if (!hexes.contains(h) || g.occupied(h)) return false;
      Piece w = g.piece(leader); w.hex = h; w.reserve = null; done = true;
      g.log("log.honorEntry", Msg.p(w), h);
      return true;
    }
  }

  // ------------------------------------------------------------------ Night Withdrawal (GX01 Battle Notes v3.3)

  /*
   * The withdrawing side W (Russia) may turn a defeat into a draw while it holds the major objective (Utitsa majority) or
   * a plurality of the plural hexes (the Gorki Heights: more W units than enemy units on them). Its threshold is the first
   * of the thresholds with both held, the second with the plurality only, the third with the majority only.
   * - When the enemy reaches the banner target and W holds neither, or W has fewer banners than its threshold: the enemy
   *   wins at once.
   * - Otherwise night falls: if the enemy got there on its own turn (its turn start included), the rest of that turn is
   *   the Night turn; on W's turn, the enemy's next full turn is. Nobody wins meanwhile.
   * - After the Night turn: both sides gain the turn-start objective banners they qualify for. W's count, as the Night
   *   turn left it, may not fall below what it had when the enemy first reached the target, nor rise past one short of
   *   it; then W gains the major bonus with the major objective and the plural bonus with the plurality (the thresholds
   *   plus the bonuses make the target). W's count at least the enemy's: a draw, scored target to target; otherwise the
   *   enemy wins, scored target to W's count (one short of the target at most). W never wins this way.
   * marks: NIGHT (the Night turn's number), NIGHTW (W's banners when night fell).
   */
  static boolean nightOn(Game g) { return g.option(NIGHT) && g.scenario.night != null; }
  static Side nightSide(Game g) { return Side.valueOf(g.scenario.night[0]); }
  static String nightArg(Game g, String k) { for (String w : g.scenario.night) if (w.startsWith(k + "=")) return w.substring(k.length() + 1); return null; }
  static List<Hex> nightHexes(Game g, String k) { List<Hex> l = new ArrayList<>(); for (String h : nightArg(g, k).split("\\+")) l.add(Board.parse(h)); return l; }
  static int[] nightInts(Game g, String k) { String[] p = nightArg(g, k).split(","); int[] r = new int[p.length]; for (int i = 0; i < p.length; i++) r[i] = Integer.parseInt(p[i].trim()); return r; }
  /** W holds the absolute majority of the major hexes. */
  static boolean nightMajor(Game g) { List<Hex> h = nightHexes(g, "major"); return 2 * g.occupiedBy(nightSide(g), h) > h.size(); }
  /** W has more units than the enemy on the plural hexes. */
  static boolean nightPlural(Game g) { List<Hex> h = nightHexes(g, "plural"); Side w = nightSide(g); return g.occupiedBy(w, h) > g.occupiedBy(w.other(), h); }
  /** W's threshold now, or -1 when it holds neither. */
  static int nightThreshold(Game g) {
    int[] t = nightInts(g, "thresholds"); boolean m = nightMajor(g), p = nightPlural(g);
    return m && p ? t[0] : p ? t[1] : m ? t[2] : -1;
  }
  /** Called before the banner victory check: true while the night holds it back (night falls here when it should). */
  static boolean nightHolds(Game g) {
    if (!nightOn(g)) return false;
    if (g.marks.containsKey("NIGHT")) return true;
    Side w = nightSide(g), e = w.other();
    if (g.banners(e) < g.scenario.banners) return false;
    int th = nightThreshold(g);
    if (th < 0) { g.log("log.night.neither", w); return false; }
    if (g.banners(w) < th) { g.log("log.night.none", w, g.banners(w), th); return false; }
    int nightTurn = g.active == e ? g.turn : g.turn + 1;
    g.marks.put("NIGHT", nightTurn); g.marks.put("NIGHTW", g.banners(w));
    g.log(g.active == e ? "log.night.falls" : "log.night.fallsNext", e, g.banners(e), w, g.banners(w), th);
    return true;
  }
  /** At the end of a turn: true when the Night turn has just ended (the game is then over). */
  static boolean nightEnds(Game g) {
    if (!nightOn(g) || !g.marks.containsKey("NIGHT") || g.marks.containsKey("NIGHTDONE")) return false;
    Side w = nightSide(g), e = w.other();
    if (g.active != e || g.turn != g.marks.get("NIGHT")) return false;
    g.marks.put("NIGHTDONE", 1);
    g.log("log.night.assess");
    g.scoreObjectives(e); if (g.phase == Game.Phase.OVER) return true;
    g.scoreObjectives(w); if (g.phase == Game.Phase.OVER) return true;
    // the Night turn's results move W's count only between its count when night fell and one short of the target;
    // the Withdrawal banners come on top (so W at its threshold with them reaches the target: a draw)
    int wb = Math.max(g.marks.get("NIGHTW"), Math.min(g.scenario.banners - 1, g.banners(w)));
    int[] bonus = nightInts(g, "bonus");
    if (nightMajor(g)) { wb += bonus[0]; for (int i = 0; i < bonus[0]; i++) g.gainBanner(w, Msg.of("why.withdrawal.major")); }
    if (nightPlural(g)) { wb += bonus[1]; for (int i = 0; i < bonus[1]; i++) g.gainBanner(w, Msg.of("why.withdrawal.plural")); }
    int eb = g.banners(e);
    g.phase = Game.Phase.OVER; g.procs.clear();
    // the result as Mark's notes give it (Mark, 6 Nov 2026): a draw is 23:23, a French win 23 against at most 22
    int target = g.scenario.banners;
    boolean draw = wb >= eb;
    setBanners(g, e, target); setBanners(g, w, draw ? target : Math.min(target - 1, wb));
    if (draw) {
      g.winner = null; g.endReason = "draw";
      g.log("log.night.draw", w, g.banners(w), e, g.banners(e));
      g.decision = g.dec(Kind.GAME_OVER, null, "prompt.drawn");
    } else {
      g.winner = e; g.endReason = "banners";
      g.log("log.night.lost", w, g.banners(w), e, g.banners(e));
      g.decision = g.dec(Kind.GAME_OVER, null, "prompt.wins", e);
    }
    return true;
  }

  /** The final count shown for a side (objective banners included). */
  static void setBanners(Game g, Side s, int n) { g.banners.put(s, g.banners.get(s) + n - g.banners(s)); }

  // ------------------------------------------------------------------ Vive l'Empereur!

  static Piece napoleon(Game g, Side s) {
    for (Piece p : g.pieces) if (p.isLeader() && p.side == s && p.name != null && Inspired.canon(p.name).equals("Napoleon")) return p;
    return null;
  }
  /** The side that holds the card (the French side with Old Guard), or null. */
  static Side viveSide(Game g) {
    if (!grumblers(g)) return null;
    for (Piece p : g.pieces) if (oldGuard(p)) return g.marks.containsKey("VIVE:" + p.side) ? null : p.side;
    return null;
  }
  /** Napoleon eliminated: the card is discarded. */
  static void leaderLost(Game g, Piece l) {
    Side s = viveSide(g);
    if (s == null || l.side != s || napoleon(g, s) != l) return;
    g.marks.put("VIVE:" + s, 1);
    g.log("log.vive.lost", s);
  }
  /** The units the card would rally now: other understrength French infantry within 2 hexes of an Old Guard unit adjacent to an enemy unit. */
  static List<Piece> viveUnits(Game g, Side s) {
    List<Hex> guard = new ArrayList<>();
    for (Piece p : g.pieces) if (oldGuard(p) && !p.gone && p.side == s && p.hex != null && g.adjacentToEnemyUnit(p.hex, s)) guard.add(p.hex);
    List<Piece> l = new ArrayList<>();
    if (guard.isEmpty()) return l;
    for (Piece p : g.pieces) {
      if (p.gone || p.hex == null || p.side != s || p.isLeader() || oldGuard(p) || p.type == null || p.arm() != Arm.INFANTRY || p.type.is(Trait.GARRISON)) continue;
      if (p.nation != Nation.FRENCH || p.blocks >= Tactics.restoreCap(g, p, true)) continue;
      for (Hex h : guard) if (Board.distance(h, p.hex) <= 2) { l.add(p); break; }
    }
    return l;
  }
  /** After Movement on the French turn: offer the card when it would rally a unit (once a turn). True if offered. */
  static boolean offerVive(Game g) {
    Side s = viveSide(g);
    if (s == null || g.active != s) return false;
    String k = "VIVEASK:" + s;
    if (g.marks.getOrDefault(k, -1) == g.turn) return false;
    if (viveUnits(g, s).isEmpty()) return false;
    g.marks.put(k, g.turn);
    g.push(new ViveProc(s));
    return true;
  }
  static final class ViveProc implements Game.Proc {
    final Side side; boolean done;
    ViveProc(Side side) { this.side = side; }
    @Override public Decision run(Game g) {
      if (done) return null;
      Decision d = g.dec(Kind.RESPOND, side, "prompt.vive", viveUnits(g, side).size());
      for (Piece p : viveUnits(g, side)) d.pieces.add(p.id);
      d.options.add("VIVE"); d.options.add("VIVE_NO");
      return d;
    }
    @Override public boolean accept(Game g, Action a) {
      if (done || a.type != Action.Type.RESPOND || !("VIVE".equals(a.arg(0)) || "VIVE_NO".equals(a.arg(0)))) return false;
      done = true;
      if ("VIVE".equals(a.arg(0))) {
        List<Piece> l = viveUnits(g, side);
        g.log("log.vive.played", side, l.size());
        for (Piece p : l) { p.blocks++; g.log("log.vive.rallies", Msg.p(p), p.blocks); }
        g.marks.put("VIVE:" + side, 1);
      }
      return true;
    }
  }
}

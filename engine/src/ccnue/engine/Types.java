// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import java.util.*;

/** Core enums and unit data, taken from the 2026 Army Reference Cards (French, British, Portuguese). */
public final class Types {
  private Types() {}

  /** TOP = side whose baseline is row 1 (e.g. British in Rolica); BOTTOM = baseline is the last row. */

  public enum Nation {
    FRENCH("French", false), BRITISH("British", false), PORTUGUESE("Portuguese", true),
    SPANISH("Spanish", true), RUSSIAN("Russian", false), AUSTRIAN("Austrian", true), PRUSSIAN("Prussian", true);
    public final String label; public final boolean roundDownMoving;
    Nation(String l, boolean rd) { label = l; roundDownMoving = rd; }
  }

  public enum Arm { INFANTRY, CAVALRY, ARTILLERY, LEADER }

  /** Battle die faces: 2 infantry, 1 cavalry, 1 artillery, 1 flag, 1 sabre. */
  public enum Face {
    INFANTRY, CAVALRY, ARTILLERY, FLAG, SABRE;
    public static final Face[] DIE = { INFANTRY, INFANTRY, CAVALRY, ARTILLERY, FLAG, SABRE };
    public String sym() { switch (this) { case INFANTRY: return "Inf"; case CAVALRY: return "Cav"; case ARTILLERY: return "Art"; case FLAG: return "Flag"; default: return "Sabre"; } }
  }

  /** Unit class flags that rules key off. */
  public enum Trait {
    LIGHT_INF,       // light, rifle light, young guard: 2 NB move, forest move+battle
    GUARD, GRENADIER, MILITIA, RIFLE, CUIRASSIER, LANCER, HEAVY_CAV, LIGHT_CAV, FOOT_ART, HORSE_ART,
    COSSACK,         // no Victory Banner when eliminated; ignores the forest melee reduction
    ROCKET,
    GARRISON         // Garrison (GMT deck): 1 block left in a building; no move, 1 die, eliminated if forced to retreat, no banner
  }

  /** A unit type as printed on a nation's reference card. */
  public static final class UnitType {
    public final Nation nation; public final String code; public final String name; public final Arm arm;
    public final int blocks; public final int move; public final int moveBattle; // max hexes that still allow battle
    public final int mayIgnore; public final int range;
    public final int rangedStanding, rangedMoving, melee, meleeVsInf; // additional dice
    public final EnumSet<Trait> traits;
    UnitType(Nation n, String code, String name, Arm arm, int blocks, int move, int moveBattle, int ignore, int range,
             int rs, int rm, int mel, int melInf, Trait... t) {
      nation = n; this.code = code; this.name = name; this.arm = arm; this.blocks = blocks; this.move = move;
      this.moveBattle = moveBattle; mayIgnore = ignore; this.range = range; rangedStanding = rs; rangedMoving = rm;
      melee = mel; meleeVsInf = melInf; traits = t.length == 0 ? EnumSet.noneOf(Trait.class) : EnumSet.copyOf(Arrays.asList(t));
    }
    /** Hexes retreated per flag (and for the first flag, when it differs: Prussian Line Infantry 1, then 2). */
    private int retreat = -1, retreatFirst = 0;
    /** Melee dice modifier when the unit moved this turn and is attacking (Spanish −1; Prussian Line loses its +1). */
    public int meleeMoved;
    /** Russian paper strength: the unit deploys one block short; Mother Russia may add the last block. */
    public boolean paper;
    private boolean noSabre, roundDown;
    private int[] artFull, artOne;
    UnitType retreat(int perFlag, int first) { retreat = perFlag; retreatFirst = first; return this; }
    UnitType meleeMoved(int d) { meleeMoved = d; return this; }
    UnitType paper() { paper = true; return this; }
    UnitType noSabre() { noSabre = true; return this; }
    UnitType roundDown() { roundDown = true; return this; }
    UnitType art(int[] full, int[] one) { artFull = full; artOne = one; return this; }
    public boolean is(Trait t) { return traits.contains(t); }
    public int retreatPerFlag() { return retreat > 0 ? retreat : is(Trait.MILITIA) ? 3 : 1; }
    /** Hexes to retreat for a number of flags. */
    public int retreatHexes(int flags) {
      if (flags <= 0) return 0;
      return retreatFirst > 0 ? retreatFirst + (flags - 1) * retreatPerFlag() : flags * retreatPerFlag();
    }
    public boolean sabreHits() { return !(noSabre || is(Trait.MILITIA) || is(Trait.RIFLE)); }
    /** Moving ranged fire rounds down (the nation's rule, or a unit's own, e.g. Swiss). */
    public boolean roundsDownMoving() { return roundDown || nation.roundDownMoving; }
    /** Blocks the unit deploys with (paper-strength units start one short). */
    public int deployBlocks() { return paper ? blocks - 1 : blocks; }
    /** Name for game-event text, following the house style ("French Line Infantry unit", "Rifles", "Cuirassiers"). */
    public String displayName() { return nation.label + " " + name; }
    @Override public String toString() { return nation.name() + ":" + code; }
  }

  private static final Map<String, UnitType> TYPES = new LinkedHashMap<>();
  private static void t(UnitType u) { TYPES.put(u.nation.name() + ":" + u.code, u); }

  static {
    Nation F = Nation.FRENCH, B = Nation.BRITISH, P = Nation.PORTUGUESE, S = Nation.SPANISH, R = Nation.RUSSIAN, AU = Nation.AUSTRIAN, PR = Nation.PRUSSIAN;
    Arm I = Arm.INFANTRY, C = Arm.CAVALRY, A = Arm.ARTILLERY;
    // French (2026 ARC)
    t(new UnitType(F, "LN", "Line Infantry", I, 4, 1, 1, 0, 2, 0, 0, 0, 1));
    t(new UnitType(F, "LT", "Light Infantry", I, 4, 2, 1, 0, 2, 1, 1, 0, 0, Trait.LIGHT_INF));
    t(new UnitType(F, "GR", "Grenadiers", I, 4, 1, 1, 1, 2, 0, 0, 1, 0, Trait.GRENADIER));
    t(new UnitType(F, "YG", "Young Guard", I, 4, 2, 1, 1, 2, 1, 1, 1, 0, Trait.LIGHT_INF, Trait.GUARD));
    t(new UnitType(F, "OG", "Old Guard", I, 4, 1, 1, 2, 2, 1, 1, 2, 0, Trait.GUARD, Trait.GRENADIER));
    t(new UnitType(F, "MI", "Militia Infantry", I, 4, 1, 1, 0, 2, 0, 0, 0, 0, Trait.MILITIA));
    t(new UnitType(F, "FA", "Foot Artillery", A, 3, 1, 0, 0, 5, 0, 0, 0, 0, Trait.FOOT_ART));
    t(new UnitType(F, "GFA", "Guard Foot Artillery", A, 3, 1, 0, 2, 5, 0, 0, 1, 0, Trait.GUARD, Trait.FOOT_ART));
    t(new UnitType(F, "HA", "Horse Artillery", A, 3, 2, 1, 0, 4, 0, 0, 0, 0, Trait.HORSE_ART));
    t(new UnitType(F, "GHA", "Guard Horse Artillery", A, 3, 2, 1, 2, 4, 0, 0, 1, 0, Trait.GUARD, Trait.HORSE_ART));
    t(new UnitType(F, "LC", "Light Cavalry", C, 4, 3, 3, 0, 0, 0, 0, 0, 0, Trait.LIGHT_CAV));
    t(new UnitType(F, "LNCR", "Lancers", C, 4, 3, 3, 0, 0, 0, 0, 0, 0, Trait.LANCER, Trait.LIGHT_CAV));
    t(new UnitType(F, "GLC", "Guard Light Cavalry", C, 4, 3, 3, 2, 0, 0, 0, 0, 0, Trait.GUARD, Trait.LIGHT_CAV));
    t(new UnitType(F, "HC", "Heavy Cavalry", C, 4, 2, 2, 0, 0, 0, 0, 1, 0, Trait.HEAVY_CAV));
    t(new UnitType(F, "CU", "Cuirassiers", C, 4, 2, 2, 1, 0, 0, 0, 1, 0, Trait.CUIRASSIER, Trait.HEAVY_CAV));
    t(new UnitType(F, "GHC", "Guard Heavy Cavalry", C, 4, 2, 2, 2, 0, 0, 0, 1, 0, Trait.GUARD, Trait.HEAVY_CAV));
    // British (2026 ARC)
    t(new UnitType(B, "LN", "Line Infantry", I, 4, 1, 1, 0, 2, 1, 0, 0, 0));
    t(new UnitType(B, "LT", "Light Infantry", I, 5, 2, 1, 0, 2, 1, 1, 0, 0, Trait.LIGHT_INF));
    t(new UnitType(B, "RL", "Rifles", I, 3, 2, 1, 0, 3, 1, 1, 0, 0, Trait.LIGHT_INF, Trait.RIFLE));
    t(new UnitType(B, "GR", "Grenadiers", I, 4, 1, 1, 1, 2, 1, 1, 1, 0, Trait.GRENADIER));
    t(new UnitType(B, "GG", "Guard Grenadiers", I, 5, 1, 1, 2, 2, 1, 1, 1, 0, Trait.GUARD, Trait.GRENADIER));
    t(new UnitType(B, "HI", "Highland Infantry", I, 4, 1, 1, 1, 2, 1, 0, 0, 0));
    t(new UnitType(B, "FA", "Foot Artillery", A, 3, 1, 0, 0, 5, 0, 0, 0, 0, Trait.FOOT_ART));
    t(new UnitType(B, "HA", "Horse Artillery", A, 3, 2, 1, 0, 4, 0, 0, 0, 0, Trait.HORSE_ART));
    t(new UnitType(B, "RB", "Rocket Battery", A, 3, 2, 0, 0, 5, 0, 0, 0, 0, Trait.ROCKET).art(new int[] {2, 2, 2, 2, 2}, new int[] {2, 2, 2, 2, 2}));
    t(new UnitType(B, "LC", "Light Cavalry", C, 3, 3, 3, 0, 0, 0, 0, 0, 0, Trait.LIGHT_CAV));
    t(new UnitType(B, "HC", "Heavy Cavalry", C, 3, 2, 2, 0, 0, 0, 0, 1, 0, Trait.HEAVY_CAV));
    t(new UnitType(B, "GHC", "Guard Heavy Cavalry", C, 3, 2, 2, 2, 0, 0, 0, 1, 0, Trait.GUARD, Trait.HEAVY_CAV));
    // Portuguese (2026 ARC)
    t(new UnitType(P, "LN", "Line Infantry", I, 4, 1, 1, 0, 2, 0, 0, 0, 0));
    t(new UnitType(P, "LT", "Light Infantry", I, 3, 2, 1, 0, 2, 1, 1, 0, 0, Trait.LIGHT_INF));
    t(new UnitType(P, "MI", "Militia Infantry", I, 4, 1, 1, 0, 2, 0, 0, 0, 0, Trait.MILITIA));
    t(new UnitType(P, "LC", "Light Cavalry", C, 3, 3, 3, 0, 0, 0, 0, 0, 0, Trait.LIGHT_CAV));
    t(new UnitType(P, "HC", "Heavy Cavalry", C, 3, 2, 2, 0, 0, 0, 0, 1, 0, Trait.HEAVY_CAV));
    t(new UnitType(P, "FA", "Foot Artillery", A, 3, 1, 0, 0, 5, 0, 0, 0, 0, Trait.FOOT_ART));
    // Spanish (2026 ARC)
    t(new UnitType(S, "LN", "Line Infantry", I, 4, 1, 1, 0, 2, 0, -1, 0, 0).retreat(2, 0).meleeMoved(-1));
    t(new UnitType(S, "LT", "Light Infantry", I, 5, 2, 1, 0, 2, 0, 0, 0, 0, Trait.LIGHT_INF).retreat(2, 0).meleeMoved(-1));
    t(new UnitType(S, "GR", "Grenadiers", I, 4, 1, 1, 1, 2, 0, 0, 1, 0, Trait.GRENADIER).retreat(2, 0));
    t(new UnitType(S, "MI", "Militia Infantry", I, 4, 1, 1, 0, 2, 0, -1, 0, 0, Trait.MILITIA).meleeMoved(-1));
    t(new UnitType(S, "LC", "Light Cavalry", C, 3, 3, 3, 0, 0, 0, 0, 0, 0, Trait.LIGHT_CAV).retreat(2, 0));
    t(new UnitType(S, "CU", "Cuirassiers", C, 3, 2, 2, 1, 0, 0, 0, 1, 0, Trait.CUIRASSIER, Trait.HEAVY_CAV).retreat(2, 0));
    t(new UnitType(S, "HC", "Heavy Cavalry", C, 3, 2, 2, 0, 0, 0, 0, 1, 0, Trait.HEAVY_CAV).retreat(2, 0));
    t(new UnitType(S, "FA", "Foot Artillery", A, 3, 1, 0, 0, 5, 0, 0, 0, 0, Trait.FOOT_ART));
    // Russian (2026 ARC)
    t(new UnitType(R, "LN", "Line Infantry", I, 4, 1, 1, 1, 2, 0, 0, 0, 0).paper());
    t(new UnitType(R, "LT", "Light Infantry", I, 4, 2, 1, 1, 2, 1, 1, 0, 0, Trait.LIGHT_INF).paper());
    t(new UnitType(R, "GR", "Grenadiers", I, 4, 1, 1, 1, 2, 0, 0, 1, 0, Trait.GRENADIER));
    t(new UnitType(R, "GLT", "Guard Light Infantry", I, 4, 2, 1, 2, 2, 1, 1, 0, 0, Trait.LIGHT_INF, Trait.GUARD));
    t(new UnitType(R, "GG", "Guard Grenadiers", I, 4, 1, 1, 2, 2, 1, 1, 1, 0, Trait.GUARD, Trait.GRENADIER));
    t(new UnitType(R, "MI", "Militia Infantry", I, 4, 1, 1, 0, 2, 0, 0, 0, 0, Trait.MILITIA));
    t(new UnitType(R, "FA", "Foot Artillery", A, 4, 1, 0, 0, 5, 0, 0, 0, 0, Trait.FOOT_ART).paper());
    t(new UnitType(R, "GFA", "Guard Foot Artillery", A, 3, 1, 0, 2, 5, 0, 0, 1, 0, Trait.GUARD, Trait.FOOT_ART));
    t(new UnitType(R, "HA", "Horse Artillery", A, 3, 2, 1, 0, 4, 0, 0, 0, 0, Trait.HORSE_ART));
    t(new UnitType(R, "GHA", "Guard Horse Artillery", A, 3, 2, 1, 2, 4, 0, 0, 1, 0, Trait.GUARD, Trait.HORSE_ART));
    t(new UnitType(R, "COS", "Cossacks", C, 2, 3, 3, 0, 0, 0, 0, 0, 0, Trait.LIGHT_CAV, Trait.COSSACK).retreat(3, 0).noSabre());
    t(new UnitType(R, "LC", "Light Cavalry", C, 4, 3, 3, 0, 0, 0, 0, 0, 0, Trait.LIGHT_CAV));
    t(new UnitType(R, "MLNCR", "Militia Lancers", C, 4, 3, 3, 0, 0, 0, 0, 0, 0, Trait.MILITIA, Trait.LANCER, Trait.LIGHT_CAV));
    t(new UnitType(R, "LNCR", "Lancers", C, 4, 3, 3, 0, 0, 0, 0, 0, 0, Trait.LANCER, Trait.LIGHT_CAV));
    t(new UnitType(R, "GLC", "Guard Light Cavalry", C, 4, 3, 3, 2, 0, 0, 0, 0, 0, Trait.GUARD, Trait.LIGHT_CAV));
    t(new UnitType(R, "HC", "Heavy Cavalry", C, 4, 2, 2, 0, 0, 0, 0, 1, 0, Trait.HEAVY_CAV));
    t(new UnitType(R, "CU", "Cuirassiers", C, 4, 2, 2, 1, 0, 0, 0, 1, 0, Trait.CUIRASSIER, Trait.HEAVY_CAV));
    t(new UnitType(R, "GHC", "Guard Heavy Cavalry", C, 6, 2, 2, 2, 0, 0, 0, 1, 0, Trait.GUARD, Trait.HEAVY_CAV));
    t(new UnitType(R, "GCU", "Guard Cuirassiers", C, 6, 2, 2, 2, 0, 0, 0, 1, 0, Trait.GUARD, Trait.CUIRASSIER, Trait.HEAVY_CAV));
    // Austrian (2026 ARC)
    t(new UnitType(AU, "LN", "Line Infantry", I, 5, 1, 1, 0, 2, 0, 0, 0, 0).retreat(2, 0));
    t(new UnitType(AU, "LT", "Light Infantry", I, 4, 2, 1, 0, 2, 1, 1, 0, 0, Trait.LIGHT_INF));
    t(new UnitType(AU, "GRZ", "Grenzers", I, 4, 2, 1, 0, 2, 1, 1, 0, 0, Trait.LIGHT_INF).retreat(2, 0).noSabre());
    t(new UnitType(AU, "GR", "Grenadiers", I, 4, 1, 1, 1, 2, 1, 1, 1, 0, Trait.GRENADIER));
    t(new UnitType(AU, "MI", "Militia Infantry", I, 4, 1, 1, 0, 2, 0, 0, 0, 0, Trait.MILITIA));
    t(new UnitType(AU, "FA", "Foot Artillery", A, 3, 1, 0, 0, 5, 0, 0, 0, 0, Trait.FOOT_ART));
    t(new UnitType(AU, "HA", "Horse Artillery", A, 3, 2, 1, 0, 4, 0, 0, 0, 0, Trait.HORSE_ART));
    t(new UnitType(AU, "MC", "Militia Cavalry", C, 4, 3, 3, 0, 0, 0, 0, 0, 0, Trait.MILITIA, Trait.LIGHT_CAV));
    t(new UnitType(AU, "LC", "Light Cavalry", C, 4, 3, 3, 0, 0, 0, 0, 0, 0, Trait.LIGHT_CAV));
    t(new UnitType(AU, "LNCR", "Lancers", C, 4, 3, 3, 0, 0, 0, 0, 0, 0, Trait.LANCER, Trait.LIGHT_CAV));
    t(new UnitType(AU, "HC", "Heavy Cavalry", C, 4, 2, 2, 0, 0, 0, 0, 1, 0, Trait.HEAVY_CAV));
    t(new UnitType(AU, "CU", "Cuirassiers", C, 4, 2, 2, 1, 0, 0, 0, 1, 0, Trait.CUIRASSIER, Trait.HEAVY_CAV));
    // Prussian (2026 ARC)
    t(new UnitType(PR, "LN", "Line Infantry", I, 4, 1, 1, 0, 2, 0, 0, 1, 0).retreat(2, 1).meleeMoved(-1));
    t(new UnitType(PR, "LT", "Light Infantry", I, 4, 2, 1, 0, 2, 1, 1, 0, 0, Trait.LIGHT_INF));
    t(new UnitType(PR, "GR", "Grenadiers", I, 4, 1, 1, 1, 2, 0, 0, 1, 0, Trait.GRENADIER));
    t(new UnitType(PR, "GG", "Guard Grenadiers", I, 4, 1, 1, 2, 2, 1, 1, 1, 0, Trait.GUARD, Trait.GRENADIER));
    t(new UnitType(PR, "MI", "Militia Infantry", I, 4, 1, 1, 0, 2, 0, 0, 0, 0, Trait.MILITIA));
    t(new UnitType(PR, "RI", "Reserve Infantry", I, 4, 1, 1, 0, 2, 0, 0, 0, 0).retreat(2, 0));
    t(new UnitType(PR, "FA", "Foot Artillery", A, 3, 1, 0, 0, 5, 0, 0, 0, 0, Trait.FOOT_ART));
    t(new UnitType(PR, "HA", "Horse Artillery", A, 3, 2, 1, 0, 4, 0, 0, 0, 0, Trait.HORSE_ART));
    t(new UnitType(PR, "LC", "Light Cavalry", C, 3, 3, 3, 0, 0, 0, 0, 0, 0, Trait.LIGHT_CAV));
    t(new UnitType(PR, "MLNCR", "Militia Lancers", C, 3, 3, 3, 0, 0, 0, 0, 0, 0, Trait.MILITIA, Trait.LANCER, Trait.LIGHT_CAV));
    t(new UnitType(PR, "LNCR", "Lancers", C, 3, 3, 3, 0, 0, 0, 0, 0, 0, Trait.LANCER, Trait.LIGHT_CAV));
    t(new UnitType(PR, "HC", "Heavy Cavalry", C, 3, 2, 2, 0, 0, 0, 0, 1, 0, Trait.HEAVY_CAV));
    t(new UnitType(PR, "CU", "Cuirassiers", C, 3, 2, 2, 1, 0, 0, 0, 1, 0, Trait.CUIRASSIER, Trait.HEAVY_CAV));
    // Swiss (scenario rule, e.g. Bailen): 5 blocks, moving fire half rounded down, retreat 1 hex per flag
    t(new UnitType(F, "SW", "Swiss Infantry", I, 5, 1, 1, 0, 2, 0, 0, 0, 0).roundDown());
    t(new UnitType(S, "SW", "Swiss Infantry", I, 5, 1, 1, 0, 2, 0, 0, 0, 0).roundDown().retreat(1, 0));
  }

  /** Army variants (unofficial): Spanish Late War, Russian Suvorov. Keyed NATION:CODE@VARIANT. */
  private static final Map<String, UnitType> VARIANTS = new LinkedHashMap<>();
  private static void v(String variant, UnitType u) { VARIANTS.put(u.nation.name() + ":" + u.code + "@" + variant, u); }
  public static final List<String> ARMY_VARIANTS = Arrays.asList("LATE_WAR", "SUVOROV");
  static {
    Nation S = Nation.SPANISH, R = Nation.RUSSIAN;
    Arm I = Arm.INFANTRY, C = Arm.CAVALRY, A = Arm.ARTILLERY;
    // Spanish Late War (experimental: a veteran army with base characteristics)
    v("LATE_WAR", new UnitType(S, "LN", "Line Infantry", I, 4, 1, 1, 0, 2, 0, 0, 0, 0).retreat(1, 0));
    v("LATE_WAR", new UnitType(S, "LT", "Light Infantry", I, 4, 2, 1, 0, 2, 1, 1, 0, 0, Trait.LIGHT_INF).retreat(1, 0));
    v("LATE_WAR", new UnitType(S, "GR", "Grenadiers", I, 4, 1, 1, 1, 2, 0, 0, 1, 0, Trait.GRENADIER).retreat(1, 0));
    v("LATE_WAR", new UnitType(S, "MI", "Militia Infantry", I, 4, 1, 1, 0, 2, 0, 0, 0, 0, Trait.MILITIA));
    v("LATE_WAR", new UnitType(S, "LC", "Light Cavalry", C, 3, 3, 3, 0, 0, 0, 0, 0, 0, Trait.LIGHT_CAV).retreat(1, 0));
    v("LATE_WAR", new UnitType(S, "CU", "Cuirassiers", C, 3, 2, 2, 1, 0, 0, 0, 1, 0, Trait.CUIRASSIER, Trait.HEAVY_CAV).retreat(1, 0));
    v("LATE_WAR", new UnitType(S, "HC", "Heavy Cavalry", C, 3, 2, 2, 0, 0, 0, 0, 1, 0, Trait.HEAVY_CAV).retreat(1, 0));
    // Russian Suvorov variant (strengthened Russians): full-strength Line Infantry that ignore 1 flag but fire with 1 die fewer
    v("SUVOROV", new UnitType(R, "LN", "Line Infantry", I, 4, 1, 1, 1, 2, -1, -1, 0, 0));
    v("SUVOROV", new UnitType(R, "LT", "Light Infantry", I, 4, 2, 1, 1, 2, 0, 0, 0, 0, Trait.LIGHT_INF));
    v("SUVOROV", new UnitType(R, "GLT", "Guard Light Infantry", I, 4, 2, 1, 2, 2, 1, 1, 0, 0, Trait.LIGHT_INF, Trait.GUARD));
    v("SUVOROV", new UnitType(R, "GG", "Guard Grenadiers", I, 4, 1, 1, 2, 2, 1, 1, 1, 0, Trait.GUARD, Trait.GRENADIER));
    v("SUVOROV", new UnitType(R, "MI", "Militia Infantry", I, 4, 1, 1, 0, 2, -1, -1, 0, 0, Trait.MILITIA));
  }
  /** The Garrison left in a building hex (GM&T rule book 2023, section 4): an infantry block of the nation. */
  public static UnitType garrison(Nation n) {
    return TYPES.computeIfAbsent(n.name() + ":GAR", k -> new UnitType(n, "GAR", "Garrison", Arm.INFANTRY, 1, 0, 0, 0, 2, 0, 0, 0, 0, Trait.GARRISON));
  }
  /** A unit's type under the army variants in force and its own scenario variant: a "latewar" unit (NC01, NC02: the
   *  Spanish trained troops, "use the Spanish Late War card") takes the Late War type whatever the options. */
  public static UnitType type(Piece p, Collection<String> variants) {
    if (p.sr.contains("latewar")) { UnitType u = VARIANTS.get(p.nation.name() + ":" + p.type.code + "@LATE_WAR"); if (u != null) return u; }
    return type(p.nation, p.type.code, variants);
  }
  /** The unit type under any army variants in force (e.g. "LATE_WAR"); the official type otherwise. */
  public static UnitType type(Nation n, String code, Collection<String> variants) {
    for (String v : variants) { UnitType u = VARIANTS.get(n.name() + ":" + code + "@" + v); if (u != null) return u; }
    return type(n, code);
  }
  public static UnitType type(Nation n, String code) {
    if (code.equals("GAR")) return garrison(n);
    UnitType u = TYPES.get(n.name() + ":" + code);
    if (u == null) throw new IllegalArgumentException("Unknown unit type " + n + " " + code);
    return u;
  }
  public static Collection<UnitType> allTypes() { return Collections.unmodifiableCollection(TYPES.values()); }

  /** Artillery battle dice by range (index = range 1..5; [0] unused). Melee is range 1. */
  private static int[] prepend(int[] a) { int[] r = new int[a.length + 1]; System.arraycopy(a, 0, r, 1, a.length); return r; }
  public static int artilleryDice(UnitType t, int blocks, int range, boolean moved) {
    int[] full, one;
    if (t.artFull != null) { full = prepend(t.artFull); one = prepend(t.artOne); }
    else if (t.is(Trait.HORSE_ART)) { full = new int[] {0, 3, 2, 1, 1}; one = new int[] {0, 2, 1, 1, 0}; }
    else { full = new int[] {0, 4, 3, 2, 1, 1}; one = new int[] {0, 3, 2, 1, 1, 0}; }
    int[] tab = blocks >= 2 ? full : one;
    if (range < 1 || range >= tab.length) return 0;
    if (t.is(Trait.HORSE_ART) && moved && range == 4) return 0;
    return tab[range];
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Flank;

/**
 * Command cards. Orders per flank are {left, center, right}; -1 = "equal to Command". Counts: the base game deck (70),
 * and the green Generals, Marshals & Tacticians deck in its full (90) and compact (75) forms. The GMT deck has no
 * First Strike or Short Supply Command cards (the Tactician deck has its own) and adds the Take Command cards.
 */
public enum Card {
  //                                       base  L  C  R  section  gmt90 gmt75
  SCOUT_LEFT("Scout Left Flank",             2, 1, 0, 0, true,  2, 2),
  SCOUT_CENTER("Scout Center",               2, 0, 1, 0, true,  2, 2),
  SCOUT_RIGHT("Scout Right Flank",           2, 0, 0, 1, true,  2, 2),
  PROBE_LEFT("Probe Left Flank",             4, 2, 0, 0, true,  5, 4),
  PROBE_CENTER("Probe Center",               6, 0, 2, 0, true,  6, 6),
  PROBE_RIGHT("Probe Right Flank",           4, 0, 0, 2, true,  5, 4),
  ATTACK_LEFT("Attack Left Flank",           4, 3, 0, 0, true,  5, 4),
  ATTACK_CENTER("Attack Center",             6, 0, 3, 0, true,  6, 6),
  ATTACK_RIGHT("Attack Right Flank",         4, 0, 0, 3, true,  5, 4),
  ASSAULT_LEFT("Assault Left Flank",         2, -1, 0, 0, true, 3, 2),
  ASSAULT_CENTER("Assault Center",           2, 0, -1, 0, true, 3, 2),
  ASSAULT_RIGHT("Assault Right Flank",       2, 0, 0, -1, true, 3, 2),
  COORDINATED_ADVANCE("Coordinated Advance", 2, 1, 2, 1, true,  2, 2),
  FLANK_ATTACK("Flank Attack",               2, 2, 0, 2, true,  2, 2),
  FORWARD("Forward",                         2, 2, 2, 2, true,  2, 2),
  RECON_IN_FORCE("Recon in Force",           2, 1, 1, 1, true,  4, 3),
  // Tactic cards
  BAYONET_CHARGE("Bayonet Charge", 2, 3, 2), BOMBARD("Bombard", 2, 2, 2), CAVALRY_CHARGE("Cavalry Charge", 3, 3, 3),
  COUNTER_ATTACK("Counter-attack", 2, 2, 2), ELAN("Élan", 1, 2, 1), FIRE_AND_HOLD("Fire and Hold", 2, 3, 2),
  FIRST_STRIKE("First Strike", 2, 0, 0), FORCE_MARCH("Force March", 2, 4, 2), GIVE_THEM_COLD_STEEL("Give Them the Cold Steel", 1, 1, 1),
  LEADERSHIP("Leadership", 2, 3, 3), LA_GRANDE_MANOEUVRE("La Grande Manoeuvre", 1, 2, 1), RALLY("Rally", 1, 2, 1), SHORT_SUPPLY("Short Supply", 1, 0, 0),
  // GMT deck only: order one Leader and units in up to 3 adjacent, linked hexes (or 1 unit of your choice)
  TAKE_COMMAND_ANY("Take Command Any Section", 0, 3, 3), TAKE_COMMAND_LEFT("Take Command Left Flank", 0, 1, 1),
  TAKE_COMMAND_CENTER("Take Command Center", 0, 1, 1), TAKE_COMMAND_RIGHT("Take Command Right Flank", 0, 1, 1),
  // Hidden hands (cc-ue-core docs/fair-play.md rule 13): a card the fair play service dealt locked to its seat, as every
  // computer's game holds it until it is played or revealed. Never in a deck (counts 0); HiddenHands binds each to a dealt card.
  H01("Hidden card", 0, 0, 0), H02("Hidden card", 0, 0, 0), H03("Hidden card", 0, 0, 0), H04("Hidden card", 0, 0, 0), H05("Hidden card", 0, 0, 0), H06("Hidden card", 0, 0, 0), H07("Hidden card", 0, 0, 0), H08("Hidden card", 0, 0, 0), H09("Hidden card", 0, 0, 0), H10("Hidden card", 0, 0, 0), H11("Hidden card", 0, 0, 0), H12("Hidden card", 0, 0, 0), H13("Hidden card", 0, 0, 0), H14("Hidden card", 0, 0, 0), H15("Hidden card", 0, 0, 0), H16("Hidden card", 0, 0, 0), H17("Hidden card", 0, 0, 0), H18("Hidden card", 0, 0, 0), H19("Hidden card", 0, 0, 0), H20("Hidden card", 0, 0, 0), H21("Hidden card", 0, 0, 0), H22("Hidden card", 0, 0, 0), H23("Hidden card", 0, 0, 0), H24("Hidden card", 0, 0, 0), H25("Hidden card", 0, 0, 0), H26("Hidden card", 0, 0, 0), H27("Hidden card", 0, 0, 0), H28("Hidden card", 0, 0, 0), H29("Hidden card", 0, 0, 0), H30("Hidden card", 0, 0, 0), H31("Hidden card", 0, 0, 0), H32("Hidden card", 0, 0, 0), H33("Hidden card", 0, 0, 0), H34("Hidden card", 0, 0, 0), H35("Hidden card", 0, 0, 0), H36("Hidden card", 0, 0, 0), H37("Hidden card", 0, 0, 0), H38("Hidden card", 0, 0, 0), H39("Hidden card", 0, 0, 0), H40("Hidden card", 0, 0, 0), H41("Hidden card", 0, 0, 0), H42("Hidden card", 0, 0, 0), H43("Hidden card", 0, 0, 0), H44("Hidden card", 0, 0, 0), H45("Hidden card", 0, 0, 0), H46("Hidden card", 0, 0, 0), H47("Hidden card", 0, 0, 0), H48("Hidden card", 0, 0, 0), H49("Hidden card", 0, 0, 0), H50("Hidden card", 0, 0, 0), H51("Hidden card", 0, 0, 0), H52("Hidden card", 0, 0, 0), H53("Hidden card", 0, 0, 0), H54("Hidden card", 0, 0, 0), H55("Hidden card", 0, 0, 0), H56("Hidden card", 0, 0, 0), H57("Hidden card", 0, 0, 0), H58("Hidden card", 0, 0, 0), H59("Hidden card", 0, 0, 0), H60("Hidden card", 0, 0, 0), H61("Hidden card", 0, 0, 0), H62("Hidden card", 0, 0, 0), H63("Hidden card", 0, 0, 0), H64("Hidden card", 0, 0, 0);

  public final String title; public final int count, gmt90, gmt75; public final boolean section;
  private final int left, center, right;

  Card(String t, int n, int l, int c, int r, boolean s, int g90, int g75) { title = t; count = n; left = l; center = c; right = r; section = s; gmt90 = g90; gmt75 = g75; }
  Card(String t, int n, int g90, int g75) { this(t, n, 0, 0, 0, false, g90, g75); }

  /** How many of this card a deck holds: "BASE", "GMT90" or "GMT75". */
  public int countIn(String deck) { return "GMT90".equals(deck) ? gmt90 : "GMT75".equals(deck) ? gmt75 : count; }
  /** A hidden card's stand-in (hidden hands): its identity is known only to its owner's computer. */
  public boolean isHidden() { return ordinal() >= H01.ordinal(); }
  public boolean isTakeCommand() { return this == TAKE_COMMAND_ANY || this == TAKE_COMMAND_LEFT || this == TAKE_COMMAND_CENTER || this == TAKE_COMMAND_RIGHT; }
  /** Take Command Left / Center / Right: the section its Leader must be in (null: any section). */
  public Flank takeCommandFlank() { return this == TAKE_COMMAND_LEFT ? Flank.LEFT : this == TAKE_COMMAND_CENTER ? Flank.CENTER : this == TAKE_COMMAND_RIGHT ? Flank.RIGHT : null; }
  /** GMT deck: the card tells its player to draw a Tactician card at the end of the turn (Élan: both players). */
  public boolean drawsTactician() { return isScout() || this == ELAN || this == GIVE_THEM_COLD_STEEL || this == LA_GRANDE_MANOEUVRE || this == LEADERSHIP || this == RALLY; }

  public int orders(Flank f) { return f == Flank.LEFT ? left : f == Flank.CENTER ? center : right; }
  /** EPIC Corps Command Stars: a 3-star card may also order up to 3 units or Leaders to March Move. */
  public boolean threeStars() { return isScout() || this == ELAN || this == LEADERSHIP || isTakeCommand(); }
  public boolean isScout() { return this == SCOUT_LEFT || this == SCOUT_CENTER || this == SCOUT_RIGHT; }
  /** Bicorn hat: leaders may be ordered to detach. Élan only on its flag rolls (handled in the engine). */
  public boolean allowsDetach() { return section || this == LEADERSHIP || this == LA_GRANDE_MANOEUVRE; }

  /** The mirror card used by Counter-attack: left and right flank swap. */
  public Card mirrored() {
    switch (this) {
      case SCOUT_LEFT: return SCOUT_RIGHT; case SCOUT_RIGHT: return SCOUT_LEFT;
      case PROBE_LEFT: return PROBE_RIGHT; case PROBE_RIGHT: return PROBE_LEFT;
      case ATTACK_LEFT: return ATTACK_RIGHT; case ATTACK_RIGHT: return ATTACK_LEFT;
      case ASSAULT_LEFT: return ASSAULT_RIGHT; case ASSAULT_RIGHT: return ASSAULT_LEFT;
      case TAKE_COMMAND_LEFT: return TAKE_COMMAND_RIGHT; case TAKE_COMMAND_RIGHT: return TAKE_COMMAND_LEFT;
      default: return this;
    }
  }
  @Override public String toString() { return title; }
}

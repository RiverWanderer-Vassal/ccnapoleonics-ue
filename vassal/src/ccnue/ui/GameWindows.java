// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

/**
 * The windows that belong to a game (Mark, 8 Nov 2026: "on close game ... close any other game windows that are open"):
 * Player Aids (with Battle Notes), the Dispatches window and the Leaders of Honor's Personality cards. The rule book and
 * the Commander's Guide are not tied to a game and stay open.
 */
public final class GameWindows {
  private GameWindows() { }
  public static void closeAll(GamePanel panel) {
    PlayerAids.close(); BattleNotes.close(); DispatchWindow.close(); CommunityRules.close(); BannerTrack.closeAll(); ccue.ui.CardManifest.closeAll();
    if (panel != null) { panel.cards.closeAll(); panel.handWin.close(); panel.rackWin.close(); }
  }
}

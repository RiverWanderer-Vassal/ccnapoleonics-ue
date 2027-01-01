// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccue.vassal.ServerPlay;
import ccnue.ui.I18n;
import ccue.vassal.AccountIdentity;
import ccue.vassal.DiceService;
import java.awt.Component;
import java.util.logging.Level;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import VASSAL.build.GameModule;

/**
 * Fair Play refusals for sign-in and bans (fairplay-service 0.6.15+, Mark 13 Dec 2026; core v0.95.0, docs/fair-play.md
 * rule 14). Never a dead end: the game goes on with rolls made here, marked not secured, as when the service is down.
 * <ul>
 *   <li><b>Sign in</b> (401, CCNue in the service's REQUIRE_SIGNIN): the player is offered Sign in with Discord… at that
 *       point, once a session. Signed in, the next roll registers the game again, so rolls are secured from there.</li>
 *   <li><b>Banned</b> (403): said plainly in the chat, once a session.</li>
 * </ul>
 * On the event thread.
 */
final class FairPlayRefusals {
  private FairPlayRefusals() {}
  private static boolean offered, toldBanned;

  static boolean signIn(Throwable e) { return e instanceof DiceService.Refused && ((DiceService.Refused) e).signIn(); }
  static boolean banned(Throwable e) { return e instanceof DiceService.Refused && ((DiceService.Refused) e).banned(); }

  /** The words for a refusal in a "not used ({0})" line: ours for sign-in and bans, else the service's or the network's. */
  static String why(Throwable e) {
    if (signIn(e)) return I18n.t("ui.fairplay.signInWhy");
    if (banned(e)) return I18n.t("ui.fairplay.bannedWhy");
    return e == null ? "" : String.valueOf(e.getMessage());
  }

  /**
   * A refused new game or roll: handles sign-in and bans (offer, or chat line) and returns true; anything else is left
   * to the caller (false). Either way the caller then carries on without the service, as it does today.
   */
  static boolean handle(Throwable e, Component near) {
    CCNUEModule m = CCNUEModule.getInstance();
    if (banned(e)) {
      if (!toldBanned) { toldBanned = true; GameModule.getGameModule().warn(I18n.t("ui.fairplay.banned")); }
      return true;
    }
    if (!signIn(e)) return false;
    if (offered) return true;
    offered = true;
    Object[] options = { I18n.t("ui.fairplay.signInYes"), I18n.t("ui.fairplay.signInNo") };
    int a = JOptionPane.showOptionDialog(near, I18n.t("ui.fairplay.signInAsk"), I18n.t("ui.module.secureTitle"),
        JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE, null, options, options[0]);
    if (a != 0 || m == null) return true;
    m.server.discordNotes(near);
    // signed in just now: the account is taken, and the next roll registers the game with the service again
    new Thread(() -> {
      try {
        AccountIdentity ai = AccountIdentity.get();
        ai.refresh(DiceService.url);
        if (ai.signedIn()) SwingUtilities.invokeLater(() -> { m.registerTriedFor = ""; GameModule.getGameModule().warn(I18n.t("ui.fairplay.signedIn")); });
      } catch (Exception x) { ServerPlay.LOG.log(Level.FINE, "Fair Play sign-in check", x); }
    }, "ccnue-fairplay-signin").start();
    return true;
  }
}

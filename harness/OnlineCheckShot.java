// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

/** A still of the window and its open dialogs (OnlineCheck.shot), for harnesses in this package. */
final class OnlineCheckShot {
  static void shot(String f, java.io.PrintStream log) { try { ccnue.vassal.OnlineCheckBridge.shot(f); } catch (Exception e) { e.printStackTrace(log); } }
}

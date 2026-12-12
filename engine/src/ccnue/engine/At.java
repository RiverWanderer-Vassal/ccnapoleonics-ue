// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;

/**
 * A piece in a log line, with the hex it stood on when the line was written (BGA-style logs, Mark 6 Nov 2026: a hex
 * label must not follow the unit around the board). {@link Game#log} turns every piece reference into one of these;
 * the text names the piece as before and, with hex coordinates shown, adds the hex's label ("Light Cavalry (g4)").
 */
public final class At implements ccue.engine.Msg.Ref {
  public final int id; public final Hex hex;
  At(int id, Hex hex) { this.id = id; this.hex = hex; }
  @Override public int id() { return id; }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
// Bot thread analysis tool (15 Nov 2026); see docs/ai-tactics.md, "Battle plans per scenario".

import java.util.*;
import ccue.engine.Side;
import ccnue.engine.Types.*;
public class MapDump { public static void main(String[] a) {
  String t=null; for (String s : Scenario.builtIn()) if (Scenario.parse(s).code.equals(a[0])) t=s;
  Game g = new Game(Scenario.parse(t), new Random(5)); g.start(new LinkedHashSet<>());
  StringBuilder b = new StringBuilder();
  b.append("Board: 13 columns x 9 rows, hex (column,row). Odd and even rows are offset (hex grid). Row 1 is the TOP side's baseline, row 9 the BOTTOM side's.\n");
  b.append("Sections from the TOP side's view: their left flank is the high columns; from the BOTTOM side's view their left flank is the low columns. Centre is the middle columns.\n");
  b.append("Terrain (hexes that are not clear):\n");
  for (int r = 1; r <= 9; r++) { StringBuilder line = new StringBuilder(); for (int c = 1; c <= 13; c++) { Board.Hex h = Board.hex(c, r); if (h == null) continue; Board.Terrain tr = g.board.terrain(h); if (tr != Board.Terrain.CLEAR) line.append(" (" + c + "," + r + ")=" + tr); } if (line.length() > 0) b.append("  row " + r + ":" + line + "\n"); }
  for (Side s : Side.values()) b.append("Objective hexes counted at turn start for " + s + ": " + g.scenario.turnStartObjectives.get(s) + "\n");
  b.append("Section of each column for TOP: "); for (int c = 1; c <= 13; c++) b.append(c + "=" + g.board.flanks(Board.hex(c, 5), Side.TOP) + " "); b.append("\n");
  b.append("Section of each column for BOTTOM: "); for (int c = 1; c <= 13; c++) b.append(c + "=" + g.board.flanks(Board.hex(c, 5), Side.BOTTOM) + " "); b.append("\n");
  for (Side s : Side.values()) b.append(s + " (" + Text.EN.side(g, s) + "): banners to win " + g.bannersNeeded(s) + ", starting hand " + g.hand(s).size() + " cards\n");
  b.append("First to play: " + g.decision().side + "\n");
  System.out.println(b);
  Decision d = g.decision();
  System.out.println(LlmMatch.render(g, d.side, d, "-"));
} }

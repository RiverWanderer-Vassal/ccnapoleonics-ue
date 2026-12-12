// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
// Bot thread analysis tool (15 Nov 2026); see docs/ai-tactics.md, "Battle plans per scenario".

import java.nio.file.*; import java.util.*; import ccue.engine.Side;
public class PlanCheck { public static void main(String[] a) throws Exception {
  BattlePlan p = BattlePlan.parse(Files.readString(Paths.get(a[0])));
  String t=null; for (String s : Scenario.builtIn()) if (Scenario.parse(s).code.equals(a[1])) t=s;
  Game g = new Game(Scenario.parse(t), new Random(5)); g.start(new LinkedHashSet<>()); Side me = Side.valueOf(a[2]);
  System.out.println("OK: " + p.phases.size() + " phases, " + p.switches.size() + " switches. At the start: phase '" + p.phaseName(g, me) + "', postures " + p.postures(g, me) + ", plan score " + p.score(g, me));
} }

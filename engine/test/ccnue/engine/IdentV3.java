// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
// Bot thread analysis tool (15 Nov 2026); see docs/ai-tactics.md, "Battle plans per scenario".

import java.nio.file.*; import java.util.*;
public class IdentV3 { public static void main(String[] a) throws Exception {
  Map<String, String> texts = new HashMap<>(); for (String t : Scenario.builtIn()) texts.put(Scenario.parse(t).code, t);
  for (String line : Files.readAllLines(Paths.get(a[0]))) { Path v = Paths.get(line); String c = HumanAgreement.identify(v, texts); System.out.println(v.getFileName() + "\t" + c); } } }

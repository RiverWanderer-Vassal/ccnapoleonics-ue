// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
/** Epic v4 import, step 2: a UE history from the scenario, the options and the CONVERT payload (tools/legacy/v4_to_ue.py).
 *  MakeHist SCEN OPTS payload.txt "source" "reason" history.txt */
import java.util.*; import java.nio.file.*;
public class MakeHist { public static void main(String[] a) throws Exception {
  Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(a[0])) sc = s; }
  String payload = new String(Files.readAllBytes(Paths.get(a[2]))).trim();
  Game g = new Game(sc, new java.security.SecureRandom()); g.start(new TreeSet<>(Arrays.asList(a[1].split(","))));
  g.apply(new Action(Action.Type.OVERRIDE, "BOTTOM", "CONVERT", a[3], payload, a[4]));
  List<String> h = g.encodedHistory();
  Files.write(Paths.get(a[5]), String.join("\n", h).getBytes("UTF-8"));
  Game r = Game.replay(sc, h);
  System.out.println("replay same: " + r.log().equals(g.log()));
  System.out.println("decision: " + g.decision());
  System.out.println("turn " + g.turnLabel() + " active " + g.active() + " banners " + g.banners(ccue.engine.Side.TOP) + "/" + g.banners(ccue.engine.Side.BOTTOM) + " hands " + g.hand(ccue.engine.Side.BOTTOM) + " | " + g.hand(ccue.engine.Side.TOP) + " rack " + g.rack + " deck " + g.deckSize() + " discard " + g.discardSize() + " tac " + g.tacticianHand(ccue.engine.Side.BOTTOM) + " | " + g.tacticianHand(ccue.engine.Side.TOP));
  List<String> L = g.log(); for (String l : L.subList(Math.max(0, L.size() - 6), L.size())) System.out.println("  " + l);
}}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import java.util.*;
/** Prints a slice of one random-play game log. Args: seed from count */
public class Peek { public static void main(String[] a){
  long seed=Long.parseLong(a[0]); Random r=new Random(seed); Game g=new Game(Scenario.parse(Scenario.ROLICA), new Random(seed+1)); g.start();
  int n=0; while(g.phase()!=Game.Phase.OVER && n++<3000) EngineTest.step(g,r);
  List<String> l=g.log(); int from=Integer.parseInt(a[1]); for(int i=from;i<Math.min(l.size(),from+Integer.parseInt(a[2]));i++) System.out.println(l.get(i));
  System.out.println("... total lines "+l.size()+" winner "+g.sideName(g.winner()));
}}

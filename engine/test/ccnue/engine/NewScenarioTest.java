// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;
import ccue.engine.Side;
import java.util.*;
/** A new scenario plays: it starts (base and GMT 90 decks, start banners shown), random and bot-against-bot games end, and every game replays identically.
 *  java -cp <classes> ccnue.engine.NewScenarioTest R208,A306,... */
public class NewScenarioTest { public static void main(String[] a){ int bad=0;
 for (String code : a[0].split(",")) { String t=null; for (String x: Scenario.builtIn()) if (Scenario.parse(x).code.equals(code)) t=x;
  if (t==null) { System.out.println(code+": NOT IN LIBRARY"); bad++; continue; }
  Scenario sc=Scenario.parse(t);
  for (String deck : new String[]{"", "DECK:GMT90"}) {
   Set<String> o=new HashSet<>(); if(!deck.isEmpty()) o.add(deck);
   Game g0=new Game(Scenario.parse(t),new Random(1)); g0.start(o);
   // play to the first card decision so set-up rules are done
   for (int i=0;i<50 && g0.decision().kind!=Decision.Kind.PLAY_CARD;i++) RandomPlayer.step(g0,new Random(i));
   String start="start banners TOP "+g0.banners(Side.TOP)+" BOTTOM "+g0.banners(Side.BOTTOM);
   int over=0, turns=0, rep=0; int[] wins=new int[2];
   for (int s=1;s<=10;s++){ Game g=new Game(Scenario.parse(t),new Random(s)); g.start(o); Random r=new Random(s*13);
     try { for(int i=0;i<30000&&g.phase()!=Game.Phase.OVER;i++) RandomPlayer.step(g,r); } catch(RuntimeException e){ System.out.println(code+" random seed "+s+": "+e); bad++; continue; }
     if (g.phase()==Game.Phase.OVER){over++; wins[g.winner().ordinal()]++;} turns+=g.turn();
     if(!Game.replay(g.scenario,g.encodedHistory()).log().equals(g.log())) rep++; }
   int bo=0; int[] bw=new int[2]; int bt=0;
   for (int s=1;s<=4;s++){ Game g=new Game(Scenario.parse(t),new Random(100+s)); g.start(o); HeuristicBot[] b={new HeuristicBot(),new HeuristicBot()}; Random r=new Random(s); int rej=0,steps=0;
     while(g.phase()!=Game.Phase.OVER&&steps<30000){ Action x=b[g.decision().side.ordinal()].choose(g,r); try{g.apply(x);steps++;rej=0;}catch(RuntimeException e){if(++rej>200)break;} }
     if(g.phase()==Game.Phase.OVER){bo++; bw[g.winner().ordinal()]++;} bt+=g.turn();
     if(!Game.replay(g.scenario,g.encodedHistory()).log().equals(g.log())) rep++; }
   System.out.printf("%s %-10s %s | random over %d/10 (TOP %d BOTTOM %d) | bot-v-bot over %d/4 (TOP %d BOTTOM %d), %.0f turns/side | replay diffs %d%n", code, deck.isEmpty()?"base":deck, start, over, wins[0], wins[1], bo, bw[0], bw[1], bt/8.0, rep);
   if (over<10||bo<4||rep>0) bad++;
  }
 }
 System.out.println("problems "+bad); if(bad>0) System.exit(1);
}}

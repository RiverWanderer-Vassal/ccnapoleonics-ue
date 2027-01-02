// SPDX-License-Identifier: LGPL-2.1-only
import java.awt.*; import java.awt.image.*; import java.util.*; import java.lang.management.*;
/** The speed check by the clock and by the thread's own work, each drawing shown; with n: n busy threads beside it. */
public class Cpu { public static void main(String[] a) throws Exception { for (int n = 0; n < Integer.parseInt(a[0]); n++) { new ProcessBuilder(ProcessHandle.current().info().command().get(), "-cp", System.getProperty("java.class.path"), "Cpu$Spin").start(); } Thread.sleep(1500); ThreadMXBean m=ManagementFactory.getThreadMXBean(); BufferedImage im=new BufferedImage(1440,875,BufferedImage.TYPE_INT_ARGB_PRE); var p=ccue.ui.GraphicsPower.typicalFrame(1440,875); double[] w=new double[5],c=new double[5];
 for(int i=-1;i<5;i++){Graphics2D g=im.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);long x=System.nanoTime(),y=m.getCurrentThreadCpuTime();p.accept(g);if(i>=0){w[i]=(System.nanoTime()-x)/1e6;c[i]=(m.getCurrentThreadCpuTime()-y)/1e6;}g.dispose();} String each = Arrays.toString(c); Arrays.sort(w);Arrays.sort(c);
 System.out.printf("CHECK by the clock %.0f ms, by own work only %.0f ms; each %s%n",w[1],c[1],each); }
 public static class Spin { public static void main(String[] a) { long e=System.nanoTime()+15_000_000_000L; while (System.nanoTime()<e) { } } } }

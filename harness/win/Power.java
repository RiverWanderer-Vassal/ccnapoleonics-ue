
package ccnue.ui;
import ccnue.engine.*; import java.nio.file.*; import java.util.*; import javax.swing.*; import java.awt.*; import java.awt.image.BufferedImage;
/** Full against Light graphics, timed (measurement only; not part of any build). */
public class Power {
  static Object bt; static java.util.List<String> h; static Scenario sc;
  static void load(String f) throws Exception {
    java.util.List<String> all = Files.readAllLines(Paths.get(f), java.nio.charset.StandardCharsets.UTF_8); Set<String> seen = new HashSet<>();
    for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); String k = q.name + (q.date.isEmpty() ? "" : " \u2014 " + q.date); if (!seen.add(k)) k += " (" + q.code + ")"; if (all.get(0).equals(k)) sc = q; }
    h = new ArrayList<>(); Game g = new Game(sc, new Random(0));
    for (String s : all.subList(1, all.size())) try { g.applyRecorded(ccnue.engine.Action.decode(s)); h.add(s); } catch (RuntimeException e) { System.out.println("skip " + s + " " + e); }
  }
  static void config(String c) {
    ccue.ui.GraphicsPower.setMode(c.equals("light") ? ccue.ui.GraphicsPower.Mode.LIGHT : ccue.ui.GraphicsPower.Mode.FULL);
    ViewOptions.setQuiet(ViewOptions.Opt.SOUND, false);
    ViewOptions.setQuiet(ViewOptions.Opt.TILT, c.contains("tilt")); ViewOptions.setQuiet(ViewOptions.Opt.FIGURES, c.contains("figures")); ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, c.contains("closeup"));
    ViewOptions.setQuiet(ViewOptions.Opt.DICE_ON_BOARD, !c.contains("nodice")); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, !c.contains("nomove"));
    ViewOptions.lightChanged();
  }
  static double p20(int n, Runnable r) { double[] t = new double[n]; for (int i = 0; i < n; i++) { long a = System.nanoTime(); r.run(); t[i] = (System.nanoTime() - a) / 1e6; } Arrays.sort(t); return t[n / 2]; }
  static Standalone at(int k) { Standalone s = new Standalone(Game.replay(sc, h.subList(0, k))); GamePanel p = s.panel = new GamePanel(s); p.setSize(1440, 875); Standalone.layout(p); p.refresh(); Standalone.layout(p); return s; }
  static void paint(String cfg, int[] steps, int N) throws Exception {
    SwingUtilities.invokeAndWait(() -> { config(cfg);
      StringBuilder o = new StringBuilder(String.format("PAINT %-13s", cfg));
      for (double dpr : new double[] { 1, 1.25, 1.5, 2 }) { BufferedImage im = new BufferedImage((int) (1440 * dpr), (int) (875 * dpr), BufferedImage.TYPE_INT_RGB);
        double f = 0, z = 0, pan = 0;
        for (int k : steps) { GamePanel p = at(k).panel; Runnable paint = () -> { Graphics2D g = im.createGraphics(); g.scale(dpr, dpr); p.board.paint(g); g.dispose(); };
          p20(N, paint); f += p20(N, paint);
          double[] q = { 1.3 }; z += p20(6, () -> { q[0] += 0.07; p.board.userZoom = q[0]; p.board.layoutView(); paint.run(); });
          pan += p20(8, () -> { p.board.panX += 13; p.board.layoutView(); paint.run(); }); }
        o.append(String.format(" | %.2fx: steady frame %6.1f  zoom step %6.1f  scroll step %6.1f ms", dpr, f / steps.length, z / steps.length, pan / steps.length)); }
      System.out.println(o); });
  }
  static long frames, paintNs, worst; static java.util.List<Long> at = new ArrayList<>();
  static void live(String cfg, int from, int to) throws Exception {
    Standalone[] s = new Standalone[1]; JFrame[] f = new JFrame[1];
    RepaintManager.setCurrentManager(new RepaintManager() { @Override public void paintDirtyRegions() { long a = System.nanoTime(); super.paintDirtyRegions(); long d = System.nanoTime() - a; if (d > 300_000) { frames++; paintNs += d; at.add(System.nanoTime()); } } });
    long[] ev = { 0, 0 };
    SwingUtilities.invokeAndWait(() -> { config(cfg); s[0] = at(from); f[0] = new JFrame(); f[0].add(s[0].panel); f[0].setSize(1440, 875); f[0].setVisible(true); });
    Thread.sleep(3000);
    Toolkit.getDefaultToolkit().getSystemEventQueue().push(new EventQueue() { @Override protected void dispatchEvent(AWTEvent e) { long a = System.nanoTime(); super.dispatchEvent(e); long d = System.nanoTime() - a; ev[0] += d; ev[1] = Math.max(ev[1], d); } });
    frames = paintNs = 0; at.clear(); ev[0] = ev[1] = 0; long t0 = System.nanoTime(), step = 0, heldMs = 0, animMs = 0; int animFrames = 0; java.util.List<Long> firstShown = new ArrayList<>();
    for (int i = from; i < to; i++) { final int k = i; long a = System.nanoTime(); int n0 = (int) frames;
      SwingUtilities.invokeAndWait(() -> { s[0].game.applyRecorded(ccnue.engine.Action.decode(h.get(k))); s[0].panel.refresh(); });
      SwingUtilities.invokeAndWait(() -> { }); SwingUtilities.invokeAndWait(() -> { }); firstShown.add((System.nanoTime() - a) / 1_000_000);
      boolean[] b = { true }; while (b[0] && System.nanoTime() - a < 9_500_000_000L) { Thread.sleep(40); SwingUtilities.invokeAndWait(() -> b[0] = s[0].panel.board.busy()); }
      long ms = (System.nanoTime() - a) / 1_000_000; step += ms; if (ms > 400) { animMs += ms; animFrames += frames - n0; } Thread.sleep(60); }
    Collections.sort(firstShown); int n = to - from;
    GraphicsConfiguration gc = f[0].getGraphicsConfiguration(); System.out.printf("LIVE  [%s, scale %.2f, window %dx%d] %-13s %d steps: each shown after %d ms (slowest %d); step finished in %d ms on average; screen thread worked %d ms a step, longest freeze %d ms; %s%n", gc.getClass().getSimpleName(), gc.getDefaultTransform().getScaleX(), f[0].getWidth(), f[0].getHeight(), cfg, n, firstShown.get(n / 2), firstShown.get(n - 1), step / n, ev[0] / 1_000_000 / n, ev[1] / 1_000_000, animMs == 0 ? "nothing moving" : String.format("%.1f pictures a second while moving", animFrames * 1000.0 / animMs));
  }
  static void slow() throws Exception { String q = System.getProperty("slow"); if (q != null) { Files.write(Paths.get(System.getProperty("cg")), q.getBytes()); for (int i = 0; i < 100 && !Files.exists(Paths.get(System.getProperty("cg") + ".ok")); i++) Thread.sleep(100); System.out.println("capped " + Files.exists(Paths.get(System.getProperty("cg") + ".ok"))); } }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("art")); load(a[1]);
    if (a[3].equals("x")) a[3] = "0";
    int[] st = Arrays.stream(a[3].split(",")).mapToInt(Integer::parseInt).toArray();
    if (a[0].equals("list")) { Game g = new Game(sc, new Random(0)); for (int i = 0; i < h.size(); i++) { Decision d = g.decision(); System.out.println(i + " " + (d == null ? "-" : d.kind) + " " + h.get(i).substring(0, Math.min(40, h.get(i).length()))); g.applyRecorded(ccnue.engine.Action.decode(h.get(i))); } }
    if (a[0].equals("paint")) { String[] cs = a[2].split(","); java.io.PrintStream out = System.out; System.setOut(new java.io.PrintStream(java.io.OutputStream.nullOutputStream())); for (String c : cs) { paint(c, st, 25); } System.setOut(out); slow(); for (String c : cs) paint(c, st, Integer.getInteger("n", 12)); paint(cs[0], st, Integer.getInteger("n", 12)); }
    if (a[0].equals("live")) { java.io.PrintStream out = System.out; System.setOut(new java.io.PrintStream(java.io.OutputStream.nullOutputStream())); live(a[2], st[0], st[1]); System.setOut(out); slow(); live(a[2], st[0], st[1]); }
    if (a[0].equals("bot")) { for (int r = 0; r < 2; r++) for (int k : st) { Game g = Game.replay(sc, h.subList(0, k)); long x = System.nanoTime(); int cores = Runtime.getRuntime().availableProcessors(); System.setProperty("ai.la.threads", "" + Math.max(2, Math.min(4, cores - 1))); Object bt = AiRecord.bernabot(AiRecord.threadsFor(cores, AiRecord.TREES), AiRecord.TREES); @SuppressWarnings("unchecked") ccue.ai.Bot<Game, ccnue.engine.Action> bb = (ccue.ai.Bot<Game, ccnue.engine.Action>) bt; bb.choose(g, new Random(7)); System.out.printf("BOT step %d %s round %d: %d ms%n", k, g.decision().kind, r, (System.nanoTime() - x) / 1_000_000); } }
    if (a[0].equals("check")) { Thread.sleep(500); StringBuilder o = new StringBuilder("CHECK"); for (int i = 0; i < 4; i++) { o.append(String.format(" %.0f", ccue.ui.GraphicsPower.measureNow(1440, 875, ccue.ui.GraphicsPower.typicalFrame(1440, 875)))); } System.out.println(o + " ms (limit 50)"); }
    if (a[0].equals("mem")) { SwingUtilities.invokeAndWait(() -> { config(a[2]); long x = System.nanoTime(); GamePanel p = at(st[0]).panel; BufferedImage im = new BufferedImage(1440, 875, 1); Graphics2D g = im.createGraphics(); p.board.paint(g); long y = System.nanoTime(); for (int i = 0; i < 3; i++) p.printAll(im.createGraphics()); System.gc(); System.gc(); Runtime r = Runtime.getRuntime(); System.out.printf("OPEN  %-13s battle set out and first picture %d ms, memory in use %d MB%n", a[2], (y - x) / 1_000_000, (r.totalMemory() - r.freeMemory()) >> 20); }); }
    System.exit(0);
  }
}

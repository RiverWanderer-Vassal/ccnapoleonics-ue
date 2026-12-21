// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

import ccnue.engine.*;
import ccue.engine.Side;

/**
 * Live bridge test, end to end on a private Vassal server: UE's hidden player hosts the v4 game and bridges it
 * (V4Room -Dv4room.bridge=true), a scripted v4 player (V4Opp) joins and plays its side at random, and this driver plays
 * the UE player's side at random through the bridge's input, as UE would. After each of the v4 player's turns the v4
 * player's own copy of the game is compared with the game the bridge read from the room's log.
 *   java -cp "&lt;out&gt;:build/mod:$V/*" ccnue.vassal.BridgeDrive &lt;v4 .vmod&gt; &lt;work dir&gt; &lt;scenario code&gt; &lt;UE's v4 side&gt; &lt;steps&gt; [seed]
 * Needs xvfb-run on the path (each Vassal runs under its own).
 */
public class BridgeDrive {
  static final String V = System.getProperty("vassal.lib", "/home/claude/vassal/VASSAL-3.8.1/lib");
  static final String CP = System.getProperty("java.class.path");

  static final class Proc {
    final Process pr; final BlockingQueue<String> lines = new LinkedBlockingQueue<>(); final PrintWriter in; final String tag;
    Proc(String tag, List<String> cmd, Path log) throws IOException {
      this.tag = tag;
      pr = new ProcessBuilder(cmd).redirectErrorStream(true).start();
      in = new PrintWriter(new OutputStreamWriter(pr.getOutputStream(), StandardCharsets.UTF_8), true);
      PrintWriter lw = new PrintWriter(Files.newBufferedWriter(log), true);
      Thread t = new Thread(() -> {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(pr.getInputStream(), StandardCharsets.UTF_8))) {
          for (String l; (l = r.readLine()) != null; ) { lw.println(l); if (l.startsWith("V4ROOM") || l.startsWith("V4OPP") || l.startsWith("PROBLEM") || l.startsWith("UESIDE")) lines.add(l); }
        } catch (IOException ignored) { }
      });
      t.setDaemon(true); t.start();
    }
    void send(String s) { in.println(s); }
    /** The next line starting with one of the prefixes (others are printed), or null after the time. */
    String await(long ms, String... pre) throws InterruptedException {
      long end = System.currentTimeMillis() + ms;
      while (System.currentTimeMillis() < end) {
        String l = lines.poll(200, TimeUnit.MILLISECONDS); if (l == null) continue;
        for (String p : pre) if (l.startsWith(p)) return l;
        echo(tag, l);
      }
      return null;
    }
  }
  static void echo(String tag, String l) {
    if (l.contains(" log ") || l.endsWith(" log 0")) return;
    System.out.println("  [" + tag + "] " + l);
  }
  static List<String> java(Path home, String main, String... args) {
    List<String> c = new ArrayList<>(Arrays.asList("xvfb-run", "-a", "java", "-Xss64m", "-Xmx1500m", "-Duser.home=" + home));
    for (String k : new String[] { "v4room.host", "v4room.side", "v4room.server", "v4room.bridge", "v4room.deck", "ccnue.v4room.server", "v4room.rejoin", "v4room.code", "v4room.secretFile", "v4room.play" }) if (System.getProperty("x." + k) != null) c.add("-D" + k + "=" + System.getProperty("x." + k));
    if (System.getProperty("v4opp.ssEnemy") != null) c.add("-Dv4opp.ssEnemy=1");
    if (System.getProperty("x.v4opp.host") != null) c.add("-Dv4opp.host=1");
    c.add("-cp"); c.add(CP); c.add(main); c.addAll(Arrays.asList(args));
    return c;
  }

  public static void main(String[] a) throws Exception {
    Path v4 = Paths.get(a[0]), w = Paths.get(a[1]); String code = a[2], ueV4 = a[3]; int steps = Integer.parseInt(a[4]);
    Random rnd = new Random(a.length > 5 ? Long.parseLong(a[5]) : 11);
    String oppV4 = ueV4.equals("French") ? "Allies" : "French";
    Files.createDirectories(w.resolve("srv")); Files.createDirectories(w.resolve("hs")); Files.createDirectories(w.resolve("ho"));
    int port = Integer.getInteger("bridge.port", 5096); String room = "Bridge test";
    Process srv = new ProcessBuilder("java", "-Duser.home=" + w.resolve("srv"), "-cp", V + "/*", "VASSAL.chat.node.Server", "-port", "" + port, "-URL", "null").redirectErrorStream(true).redirectOutput(w.resolve("server.log").toFile()).start();
    Thread.sleep(3000);
    int code0 = 1;
    Proc host = null, opp = null;
    try {
      Files.write(w.resolve("secret"), "bridge-test-secret".getBytes(StandardCharsets.UTF_8)); System.setProperty("x.v4room.secretFile", w.resolve("secret").toString());
      System.setProperty("x.v4room.host", code); System.setProperty("x.v4room.side", ueV4); System.setProperty("x.v4room.server", "localhost:" + port); System.setProperty("x.v4room.bridge", "true");
      String ueMod = System.getProperty("bridge.ue");   // the UE module itself hosts, in a real UE window (harness/UeSide)
      if (ueMod != null) {
        for (String k : new String[] { "v4room.host", "v4room.side", "v4room.server", "v4room.bridge" }) System.clearProperty("x." + k);
        System.setProperty("x.ccnue.v4room.server", "localhost:" + port);
        host = new Proc("host", java(w.resolve("hs"), "ccnue.vassal.UeSide", ueMod, v4.toString(), room, code, ueV4, w.resolve("ueside.log").toString()), w.resolve("host.log"));
        System.clearProperty("x.ccnue.v4room.server");
      } else if (!Boolean.getBoolean("bridge.v4hosts"))
      host = new Proc("host", java(w.resolve("hs"), "ccnue.vassal.V4Room", v4.toString(), "UE tester", room, w.resolve("room.vlog").toString(), w.resolve("stop").toString()), w.resolve("host.log"));
      if (Boolean.getBoolean("bridge.v4hosts")) {   // the v4 player opens the room; UE plays in it (Play in this room)
        for (String k : new String[] { "v4room.host" }) System.clearProperty("x." + k);
        System.setProperty("x.v4opp.host", "1");
        opp = new Proc("opp", java(w.resolve("ho"), "ccnue.vassal.V4Opp", v4.toString(), room, "localhost:" + port, oppV4, code, "" + rnd.nextLong()), w.resolve("opp.log"));
        System.clearProperty("x.v4opp.host");
        if (opp.await(300_000, "V4OPP ready") == null) throw new IllegalStateException("v4 player never got ready");
        System.setProperty("x.v4room.play", "true");
        host = new Proc("host", java(w.resolve("hs"), "ccnue.vassal.V4Room", v4.toString(), "UE tester", room, w.resolve("room.vlog").toString(), w.resolve("stop").toString()), w.resolve("host.log"));
        if (host.await(300_000, "V4ROOM seated") == null) throw new IllegalStateException("UE never took its seat in the v4 player's room");
        for (String k : new String[] { "v4room.side", "v4room.bridge", "v4room.play" }) System.clearProperty("x." + k);
      } else {
      if (host.await(240_000, "V4ROOM unlocked") == null) throw new IllegalStateException("host never opened the room");
      for (String k : new String[] { "v4room.host", "v4room.side", "v4room.bridge" }) System.clearProperty("x." + k);
      opp = new Proc("opp", java(w.resolve("ho"), "ccnue.vassal.V4Opp", v4.toString(), room, "localhost:" + port, oppV4, code, "" + rnd.nextLong()), w.resolve("opp.log"));
      if (opp.await(300_000, "V4OPP ready") == null) throw new IllegalStateException("v4 player never got ready");
      }
      host.send("DRAW");   // the UE player draws with the v4 player in the room
      String st = host.await(120_000, "V4ROOM state");
      if (st == null) throw new IllegalStateException("the bridge never started");
      Game u = V4Opp.load(Paths.get(st.substring("V4ROOM state ".length())));
      Side ue = null; for (Side s : Side.values()) { boolean fr = false; for (Piece q : u.pieces()) if (q.side == s && q.nation == Types.Nation.FRENCH) fr = true; if (fr == ueV4.equals("French")) ue = s; }
      System.out.println("bridge started: " + u.historySize() + " steps, UE is " + ue + " (" + ueV4 + ")");
      opp.send(st.replace("V4ROOM state", "STATE"));
      opp.await(60_000, "V4OPP adopted");
      int done = 0, oppTurns = 0, diffs = 0, notes = 0, stuck = 0, uediffs = 0;
      int rejoinAt = Integer.getInteger("bridge.rejoinAt", 0); boolean rejoined = false;
      while (done < steps && u.phase() != Game.Phase.OVER) {
        Decision d = u.decision(); if (d == null) break;
        if (d.side == ue && rejoinAt > 0 && done >= rejoinAt && !rejoined && ueMod == null) {
          // the UE player leaves the room and rejoins with their game (-Dbridge.rejoinAt=<step>): a resync
          rejoined = true;
          System.out.println("  REJOIN: leaving the room at step " + done + " (" + d.kind + ")");
          Files.write(w.resolve("stop"), new byte[0]);
          host.pr.waitFor(90, TimeUnit.SECONDS); if (host.pr.isAlive()) host.pr.destroy();
          Files.deleteIfExists(w.resolve("stop"));
          Path gf = w.resolve("rejoin.txt");
          StringBuilder gb = new StringBuilder("SCENARIO " + u.scenario.code + "\nTEXT " + Base64.getEncoder().encodeToString(u.scenario.source.getBytes(StandardCharsets.UTF_8)) + "\n");
          for (String x : u.encodedHistory()) gb.append("H ").append(x).append('\n');
          Files.write(gf, gb.toString().getBytes(StandardCharsets.UTF_8));
          System.setProperty("x.v4room.side", ueV4); System.setProperty("x.v4room.server", "localhost:" + port); System.setProperty("x.v4room.bridge", "true");
          System.setProperty("x.v4room.rejoin", gf.toString()); System.setProperty("x.v4room.code", code);
          Files.createDirectories(w.resolve("hs2")); Files.write(w.resolve("secret"), "bridge-test-secret".getBytes(StandardCharsets.UTF_8));
          host = new Proc("host", java(w.resolve("hs2"), "ccnue.vassal.V4Room", v4.toString(), "UE tester", room, w.resolve("room2.vlog").toString(), w.resolve("stop").toString()), w.resolve("host2.log"));
          for (String k : new String[] { "v4room.side", "v4room.bridge", "v4room.rejoin", "v4room.code" }) System.clearProperty("x." + k);
          for (String l; (l = host.await(300_000, "V4ROOM bridge rejoined", "V4ROOM note", "V4ROOM FAILED")) != null; ) {
            System.out.println("  REJOIN: " + l);
            if (l.startsWith("V4ROOM note")) { notes++; continue; }
            break;
          }
          continue;
        }
        if (d.side == ue) {
          Action rec = V4Opp.choose(u, rnd);
          if (rec == null) { System.out.println("UE: no move at " + d.kind); break; }
          host.send("ACT " + rec.encode());
          if (ueMod != null) {   // the module rolls its own dice: its step as recorded
            String r = host.await(60_000, "UESIDE did", "UESIDE held", "UESIDE refused");
            if (r == null || r.startsWith("UESIDE refused")) { System.out.println("UE module refused " + rec.encode() + ": " + r); stuck++; break; }
            if (r.startsWith("UESIDE did ")) rec = Action.decode(r.substring(11));
          }
          u.applyRecorded(rec); done++;
          System.out.println("UE  " + rec.encode());
          if (host.await(180_000, "V4ROOM done", "V4ROOM bridge refused") == null) System.out.println("  (no answer from the bridge)");
          opp.send("ACT " + rec.encode());   // the v4 player sees the step once it is done in v4 (a battle back's hits before its End Turn)
          continue;
        }
        // the v4 player's steps: its own, then the bridge reads them from the room's log
        int h0 = u.historySize(), did = 0; boolean turnover = false;
        // steps the bridge made for the v4 player (no reaction to an attack) are in v4 for the v4 player to see: its copy first
        Path sy = w.resolve("sync.txt");
        StringBuilder sb = new StringBuilder("SCENARIO " + u.scenario.code + "\nTEXT " + Base64.getEncoder().encodeToString(u.scenario.source.getBytes(StandardCharsets.UTF_8)) + "\n");
        for (String x : u.encodedHistory()) sb.append("H ").append(x).append('\n');
        Files.write(sy, sb.toString().getBytes(StandardCharsets.UTF_8));
        opp.send("SYNC " + sy); opp.await(60_000, "V4OPP adopted");
        opp.send("PLAY");
        for (String l; (l = opp.await(300_000, "V4OPP done", "V4OPP did", "V4OPP turnover")) != null && !l.startsWith("V4OPP done"); ) {
          if (l.startsWith("V4OPP turnover")) { turnover = true; continue; }
          System.out.println("v4  " + l.substring(10)); done++; did++;
        }
        long end = System.currentTimeMillis() + 120_000;
        while (System.currentTimeMillis() < end) {
          Decision e = u.decision();
          if (e == null || u.phase() == Game.Phase.OVER) break;
          if (e.side == ue && u.historySize() >= h0 + did) break;   // (all the v4 player did passed on first)
          if (did == 0 && u.historySize() > h0) break;   // the v4 player let the attack come: the bridge's no reaction, then its turn again
          // an answer that ended the UE player's turn: on once the bridge shows the v4 player's own turn begun
          if (turnover && u.historySize() >= h0 + did && e.kind == Decision.Kind.PLAY_CARD && u.active() == e.side) break;
          String l = host.await(2_000, "V4ROOM act", "V4ROOM state", "V4ROOM note", "V4ROOM waiting");
          if (l == null) continue;
          if (l.startsWith("V4ROOM act ")) u.applyRecorded(Action.decode(l.substring(11)));
          else if (l.startsWith("V4ROOM state ")) { u = V4Opp.load(Paths.get(l.substring(13))); System.out.println("  bridge sent the whole game (" + u.historySize() + ")"); }
          else if (l.startsWith("V4ROOM note ")) { notes++; System.out.println("  NOTE " + l.substring(12)); }
          else if (l.startsWith("V4ROOM waiting")) System.out.println("  " + l);
        }
        Decision e = u.decision();
        if (e != null && e.side != ue && u.phase() != Game.Phase.OVER && !(turnover && e.kind == Decision.Kind.PLAY_CARD) && !(did == 0 && u.historySize() > h0)) { System.out.println("STUCK waiting for the bridge at " + e.kind + " " + e.side); stuck++; break; }
        // the v4 player's copy against the bridge's reading
        Path f = w.resolve("u-" + (++oppTurns) + ".txt");
        StringBuilder b = new StringBuilder("SCENARIO " + u.scenario.code + "\nTEXT " + Base64.getEncoder().encodeToString(u.scenario.source.getBytes(StandardCharsets.UTF_8)) + "\n");
        for (String x : u.encodedHistory()) b.append("H ").append(x).append('\n');
        Files.write(f, b.toString().getBytes(StandardCharsets.UTF_8));
        opp.send((did == 0 ? "SYNC " : "STATE ") + f);   // (nothing of its own to compare: the bridge's no reaction it has not seen)
        for (String l; (l = opp.await(60_000, "V4OPP diff", "V4OPP adopted")) != null && !l.startsWith("V4OPP adopted"); ) { diffs++; System.out.println("  DIFF " + l.substring(11)); }
        if (ueMod != null) {   // the UE module's own game against the bridge's reading
          host.send("CHECK " + f);
          String r = host.await(60_000, "UESIDE same", "UESIDE differs");
          if (r == null || !r.startsWith("UESIDE same")) { uediffs++; System.out.println("  UE " + r); }
        }
      }
      System.out.println("RESULT steps " + done + " v4 turns " + oppTurns + " diffs " + diffs + " notes " + notes + " stuck " + stuck + (ueMod != null ? " module differs " + uediffs : "") + " | T" + u.turnNumber() + " " + u.phase());
      code0 = diffs == 0 && notes == 0 && stuck == 0 && uediffs == 0 ? 0 : 2;
    } finally {
      Files.write(w.resolve("stop"), new byte[0]);
      Thread.sleep(4000);
      for (Proc x : new Proc[] { opp, host }) if (x != null) { x.pr.descendants().forEach(ProcessHandle::destroyForcibly); x.pr.destroyForcibly(); }
      srv.destroyForcibly();
    }
    System.exit(code0);
  }
}

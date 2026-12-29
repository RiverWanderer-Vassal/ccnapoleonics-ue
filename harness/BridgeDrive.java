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
    /** UE's hits the v4 player has still to take ("V4ROOM hits n"): the UE player waits for them, as the module does. */
    volatile int hits;
    Proc(String tag, List<String> cmd, Path log) throws IOException {
      this.tag = tag;
      pr = new ProcessBuilder(cmd).redirectErrorStream(true).start();
      in = new PrintWriter(new OutputStreamWriter(pr.getOutputStream(), StandardCharsets.UTF_8), true);
      PrintWriter lw = new PrintWriter(Files.newBufferedWriter(log), true);
      Thread t = new Thread(() -> {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(pr.getInputStream(), StandardCharsets.UTF_8))) {
          for (String l; (l = r.readLine()) != null; ) { lw.println(l); if (l.startsWith("V4ROOM hits ")) try { hits = Integer.parseInt(l.substring(12).trim()); } catch (NumberFormatException e) { } if (l.startsWith("V4ROOM") || l.startsWith("V4OPP") || l.startsWith("PROBLEM") || l.startsWith("UESIDE")) lines.add(l); }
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
    for (String k : new String[] { "v4room.host", "v4room.side", "v4room.server", "v4room.bridge", "v4room.deck", "ccnue.v4room.server", "v4room.rejoin", "v4room.code", "v4room.secretFile", "v4room.play", "v4play.debug", "v4room.debug", "v4room.debugWait", "v4room.debugAll" }) if (System.getProperty("x." + k) != null) c.add("-D" + k + "=" + System.getProperty("x." + k));
    if (System.getProperty("v4opp.ssEnemy") != null) c.add("-Dv4opp.ssEnemy=1");
    if (Boolean.getBoolean("v4opp.waitReact")) c.add("-Dv4opp.waitReact=true");
    if (Boolean.getBoolean("v4opp.aggr")) c.add("-Dv4opp.aggr=true");
    if (Boolean.getBoolean("v4opp.tcSame")) c.add("-Dv4opp.tcSame=true");
    if (System.getProperty("x.v4opp.prefer") != null) c.add("-Dv4opp.prefer=" + System.getProperty("x.v4opp.prefer"));   // (the v4 player's own; -Dv4opp.prefer is the UE side's)
    if (Boolean.getBoolean("x.v4opp.cover")) c.add("-Dv4opp.cover=true");
    if (System.getProperty("x.v4opp.host") != null) c.add("-Dv4opp.host=1");
    if (Boolean.getBoolean("x.ueside.offer")) c.add("-Dueside.offer=true");   // (UeSide hosts through the Offer screen)
    c.add("-cp"); c.add(CP); c.add(main); c.addAll(Arrays.asList(args));
    return c;
  }

  static final double BACK = Double.parseDouble(System.getProperty("bridge.back", "0"));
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
      // the UE player's pre-battle steps (Mother Russia), made on the battle as shown before the deal, then made in v4
      String pv = host.await(60_000, "V4ROOM preview");
      if (pv != null) {
        Game u0 = V4Opp.load(Paths.get(pv.substring("V4ROOM preview ".length())));
        { int ov = 0; for (String h : u0.encodedHistory()) if (h.startsWith("OVERRIDE")) ov++;   // (the battle shown before the deal: no cards dealt, none discarded)
          System.out.println("PREVIEW hands " + u0.hand(Side.TOP).size() + "/" + u0.hand(Side.BOTTOM).size() + " deck " + u0.deckSize() + " discards " + u0.discardPile().size() + " overrides " + ov); }
        Side ue0 = null; for (Side s : Side.values()) { boolean fr = false; for (Piece q : u0.pieces()) if (q.side == s && q.nation == Types.Nation.FRENCH) fr = true; if (fr == ueV4.equals("French")) ue0 = s; }
        int made = 0;
        for (int k = 0; k < 50; k++) {
          Decision d0 = u0.decision();
          if (d0 == null || d0.side != ue0 || d0.msg == null || !d0.msg.key.startsWith("prompt.motherRussia")) break;
          Action x = V4Opp.choose(u0, rnd); if (x == null) break; u0.apply(x); made++; System.out.println("UE  (pre-battle) " + x.encode());
        }
        if (made > 0) {
          Path pf = w.resolve("pre.txt"); StringBuilder pb = new StringBuilder();
          for (String x : u0.encodedHistory()) pb.append("H ").append(x).append('\n');
          Files.write(pf, pb.toString().getBytes(StandardCharsets.UTF_8));
          host.send("PRE " + pf);
          String pd = host.await(120_000, "V4ROOM pre done", "V4ROOM pre refused");
          System.out.println("  pre-battle in v4: " + pd);
        }
      }
      host.send("DRAW");   // the UE player draws with the v4 player in the room
      String st = host.await(120_000, "V4ROOM state");
      if (st == null) throw new IllegalStateException("the bridge never started");
      Game u = V4Opp.load(Paths.get(st.substring("V4ROOM state ".length())));
      { int ov = 0; for (String h : u.encodedHistory()) if (h.startsWith("OVERRIDE")) ov++;
        System.out.println("BEGUN hands " + u.hand(Side.TOP).size() + "/" + u.hand(Side.BOTTOM).size() + " deck " + u.deckSize() + " discards " + u.discardPile().size() + " overrides " + ov); }
      Side ue = null; for (Side s : Side.values()) { boolean fr = false; for (Piece q : u.pieces()) if (q.side == s && q.nation == Types.Nation.FRENCH) fr = true; if (fr == ueV4.equals("French")) ue = s; }
      System.out.println("bridge started: " + u.historySize() + " steps, UE is " + ue + " (" + ueV4 + ")");
      opp.send(st.replace("V4ROOM state", "STATE"));
      opp.await(60_000, "V4OPP adopted");
      int done = 0, oppTurns = 0, diffs = 0, notes = 0, stuck = 0, uediffs = 0, backs = 0, fsAnswers = 0;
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
          for (int i = 0; i < 450 && host.hits > 0; i++) Thread.sleep(200);   // boardgame pace: the v4 player takes UE's hits first
          if (host.hits > 0) System.out.println("  (the v4 player has not taken " + host.hits + " hit(s))");
          Action rec = V4Opp.choose(u, rnd);
          if (rec == null) { System.out.println("UE: no move at " + d.kind); break; }
          // -Dbridge.ueFs: First Strike whenever the hand has it against the v4 player's attack
          if (Boolean.getBoolean("bridge.ueFs") && d.kind == Decision.Kind.RESPOND && u.active() != ue && d.options.contains("FIRST_STRIKE")) rec = new Action(Action.Type.RESPOND, "FIRST_STRIKE");
          if (Boolean.getBoolean("bridge.ueFs") && d.kind == Decision.Kind.RESPOND && u.active() != ue) for (String o : d.options) if (o.startsWith("TAC:FIRST_STRIKE")) rec = new Action(Action.Type.RESPOND, o);   // (Epic, GMT deck: the Tactician card)
          if (ueMod == null && d.kind == Decision.Kind.RESPOND && u.active() != ue && d.msg != null && "prompt.respondAttack".equals(d.msg.key)) {
            // the answer to the v4 player's attack: sent only, as the module does; the step comes back from the room with the
            // v4 player's dice (rolled before the answer or after it)
            Action bare = rec.fresh(); int h1 = u.historySize();
            host.send("ACT " + bare.encode());
            String faces = "-";
            for (String l; (l = host.await(180_000, "V4ROOM done", "V4ROOM bridge refused", "V4ROOM answered")) != null; ) {
              if (l.startsWith("V4ROOM answered ")) { String[] x = l.substring(16).trim().split(" "); faces = x.length > 1 ? x[1] : "-"; continue; }
              if (l.startsWith("V4ROOM bridge refused")) System.out.println("  " + l);
              break;
            }
            System.out.println("UE  " + bare.encode() + " (answer to the v4 attack" + (faces.equals("-") ? "" : ", its dice " + faces) + ")");
            if (bare.arg(0).contains("FIRST_STRIKE")) fsAnswers++;
            opp.send("ANSWER " + bare.encode() + " " + faces);
            String oa = opp.await(120_000, "V4OPP answered", "V4OPP error");
            System.out.println("v4  " + (oa == null ? "(no answer)" : oa.substring(6)));
            long end2 = System.currentTimeMillis() + 120_000;
            while (System.currentTimeMillis() < end2 && u.historySize() <= h1) {
              String l = host.await(2_000, "V4ROOM act", "V4ROOM state", "V4ROOM note", "V4ROOM waiting");
              if (l == null) continue;
              if (l.startsWith("V4ROOM act ")) u.applyRecorded(Action.decode(l.substring(11)));
              else if (l.startsWith("V4ROOM state ")) { u = V4Opp.load(Paths.get(l.substring(13))); System.out.println("  bridge sent the whole game (" + u.historySize() + ")"); }
              else if (l.startsWith("V4ROOM note ")) { notes++; System.out.println("  NOTE " + l.substring(12)); }
              else if (l.startsWith("V4ROOM waiting")) System.out.println("  " + l);
            }
            if (u.historySize() <= h1) { System.out.println("STUCK the answer never came back from the room"); stuck++; break; }
            done++;
            continue;
          }
          host.send("ACT " + rec.encode());
          if (ueMod != null) {   // the module rolls its own dice: its step as recorded
            String r = host.await(60_000, "UESIDE did", "UESIDE held", "UESIDE refused");
            if (r == null || r.startsWith("UESIDE refused")) { System.out.println("UE module refused " + rec.encode() + ": " + r); stuck++; break; }
            if (r.startsWith("UESIDE did ")) rec = Action.decode(r.substring(11));
          }
          u.applyRecorded(rec); done++;
          System.out.println("UE  " + rec.encode());
          if (host.await(180_000, "V4ROOM done", "V4ROOM bridge refused") == null) System.out.println("  (no answer from the bridge)");
          // -Dbridge.back=chance: the UE player's Back now and then, on a step of their own that UE's rule lets them take back
          int n = u.historySize();
          if (BACK > 0 && ueMod == null && rnd.nextDouble() < BACK && u.decision() != null && u.decision().side == ue && n > u.undoLimit(ue)) {
            List<String> back = new ArrayList<>(u.encodedHistory().subList(0, n - 1));
            host.send("ACT UNDO " + back.size());
            String l = host.await(120_000, "V4ROOM undone", "V4ROOM backLate", "V4ROOM note");
            System.out.println("UE  Back (" + rec.encode() + "): " + l);
            if (l != null && l.startsWith("V4ROOM undone")) { u = Game.replay(u.scenario, back); backs++; continue; }
            if (l != null) notes++;
          }
          opp.send("ACT " + rec.encode());   // the v4 player sees the step once it is done in v4 (a battle back's hits before its End Turn)
          continue;
        }
        int joinMidAt = Integer.getInteger("bridge.joinMidAt", 0);
        if (joinMidAt > 0 && done >= joinMidAt && !rejoined && ueMod == null && d.kind == Decision.Kind.PLAY_CARD) {
          // the UE player leaves; the v4 player plays its card; the UE player comes back with Play in this room, with no game
          // of its own: the room's game, under way, read from where it stands (Mark's test report, 21 Dec 2026)
          rejoined = true;
          System.out.println("  JOINMID: leaving the room at step " + done);
          Files.write(w.resolve("stop"), new byte[0]);
          host.pr.waitFor(90, TimeUnit.SECONDS); if (host.pr.isAlive()) host.pr.destroy();
          Files.deleteIfExists(w.resolve("stop"));
          Path sy0 = w.resolve("sync0.txt");
          StringBuilder s0 = new StringBuilder("SCENARIO " + u.scenario.code + "\nTEXT " + Base64.getEncoder().encodeToString(u.scenario.source.getBytes(StandardCharsets.UTF_8)) + "\n");
          for (String x : u.encodedHistory()) s0.append("H ").append(x).append('\n');
          Files.write(sy0, s0.toString().getBytes(StandardCharsets.UTF_8));
          opp.send("SYNC " + sy0); opp.await(60_000, "V4OPP adopted");
          int part = Integer.getInteger("bridge.joinMidSteps", 2);
          opp.send("PLAY " + part);
          for (String l; (l = opp.await(300_000, "V4OPP done", "V4OPP did")) != null && !l.startsWith("V4OPP done"); ) { System.out.println("v4  (UE away) " + l.substring(10)); done++; }
          System.setProperty("x.v4room.side", ueV4); System.setProperty("x.v4room.server", "localhost:" + port); System.setProperty("x.v4room.bridge", "true"); System.setProperty("x.v4room.play", "true");
          Files.createDirectories(w.resolve("hs2")); Files.write(w.resolve("secret"), "bridge-test-secret".getBytes(StandardCharsets.UTF_8));
          host = new Proc("host", java(w.resolve("hs2"), "ccnue.vassal.V4Room", v4.toString(), "UE tester", room, w.resolve("room2.vlog").toString(), w.resolve("stop").toString()), w.resolve("host2.log"));
          for (String k : new String[] { "v4room.side", "v4room.bridge", "v4room.play" }) System.clearProperty("x." + k);
          String se = host.await(300_000, "V4ROOM seated", "V4ROOM FAILED");
          System.out.println("  JOINMID: " + se);
          if (se == null || !se.trim().endsWith(" dealt")) { System.out.println("PROBLEM joining mid-game: not seen as a game under way"); stuck++; break; }
          String st2 = host.await(120_000, "V4ROOM state", "V4ROOM preview");
          if (st2 == null || !st2.startsWith("V4ROOM state")) { System.out.println("PROBLEM joining mid-game: the bridge never started (" + st2 + ")"); stuck++; break; }
          Game was = u;
          u = V4Opp.load(Paths.get(st2.substring("V4ROOM state ".length())));
          Decision jd = u.decision();
          System.out.println("  JOINMID: bridge started at " + u.historySize() + " steps, " + u.active() + " " + u.phase() + " " + (jd == null ? null : jd.kind + " " + jd.side) + "; hands " + u.hand(Side.TOP).size() + "/" + u.hand(Side.BOTTOM).size());
          if (u.active() == ue || jd == null || jd.kind == Decision.Kind.PLAY_CARD) { System.out.println("PROBLEM joining mid-game: the v4 player's turn is not under way in UE"); stuck++; break; }
          opp.send("REMATCH"); opp.await(30_000, "V4OPP rematch");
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
      System.out.println("RESULT steps " + done + " v4 turns " + oppTurns + " diffs " + diffs + " notes " + notes + " stuck " + stuck + (ueMod != null ? " module differs " + uediffs : "") + " backs " + backs + " first strikes " + fsAnswers + " | T" + u.turnNumber() + " " + u.phase());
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

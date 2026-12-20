// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import ccnue.engine.Action;
import ccnue.engine.Game;
import ccnue.legacy.V4Replay;
import ccue.engine.Side;

/**
 * The live bridge, the hidden v4 player's half (Mark, 20 Dec 2026: play v4 opponents transparently): the UE player's
 * game against a v4 player in a v4 room.
 *
 * The room's v4 game is the truth. The UE player's own steps come in on the hidden player's input ("ACT &lt;action&gt;",
 * with UE's own dice and draws; "ACT *&lt;action&gt;" is an answer the UE player gave for the v4 player) and are done in v4
 * with v4's own controls ({@link V4Play#mirror}). The v4 player's steps are read from the room's log by the turn reader,
 * going on from the game as it stood at the start of the turn being played, with the UE player's own answers taken from
 * the queue of what UE sent ({@link V4Replay#run(File, boolean, List, int, Side, List)}), and are sent to UE: "V4ROOM act
 * &lt;action&gt;" when they carry the game UE holds on, "V4ROOM state &lt;file&gt;" (the scenario and the whole game) when the
 * reader read the turn another way.
 */
final class V4Bridge {
  final V4Play p; final V4Live live; final Path out; final Side ue; final Path work;
  /** The game as it stood at the start of the turn being read, the room log's step just before that turn, and the UE
   *  player's answers since (each read goes on from there). */
  List<String> known; int knownStep; List<String> queue = new ArrayList<>();
  /** The game UE holds. */
  List<String> ueHist;
  boolean started;
  final Set<String> saidNotes = new HashSet<>();
  int reads;

  V4Bridge(V4Play p, V4Live live, Path out, Side ue) throws IOException {
    this.p = p; this.live = live; this.out = out; this.ue = ue;
    work = Files.createTempDirectory("ccnue-v4bridge");
  }

  /** The game begins once both hands are drawn: the dealt game is sent to UE. False while the v4 player is still drawing. */
  boolean start() throws Exception {
    V4Replay.Result r = read(null, 0);
    if (r == null || r.game == null || r.drawsDue) return false;
    for (Side s : Side.values()) if (r.game.hand(s).isEmpty()) return false;
    // the reading goes on from the start of the last turn begun (the v4 player may have played a card already)
    List<String> h = r.game.encodedHistory();
    known = r.turnStart != null ? r.turnStart : h; knownStep = r.turnStart != null ? r.turnStartStep : r.steps; queue.clear();
    adopt(r, h);
    state(h, r.game);
    started = true;
    V4Room.say("bridge started " + known.size());
    return true;
  }

  /** One line from UE. */
  void input(String line) throws Exception {
    if (!line.startsWith("ACT ")) return;
    String enc = line.substring(4).trim();
    if (!started) { V4Room.say("bridge refused (not started) " + enc); return; }
    boolean forThem = enc.startsWith("*");
    Action a = Action.decode(forThem ? enc.substring(1) : enc);
    try {
      if (forThem) p.followed(a);
      else { p.step = p.g.historySize(); p.mirror(a); p.waitQuiet(300); }
    } catch (RuntimeException e) {
      V4Room.say("bridge refused " + enc + ": " + e.getMessage());
      return;
    }
    ueHist.add(a.encode());
    queue.add(forThem ? "*" + a.encode() : a.encode());
  }

  /** The room's log moved on: read it, and send UE what the v4 player did. */
  void tick() throws Exception {
    p.discardPlayed();   // the v4 player's played card, as their opponent does in v4
    if (!started) { start(); return; }
    V4Replay.Result r = read(known, knownStep);
    if (r == null || r.game == null) return;
    List<String> h = new ArrayList<>(r.game.encodedHistory());
    if (r.queueUsed < queue.size()) h.addAll(queue.subList(r.queueUsed, queue.size()));   // UE's steps the log has not caught up with
    // the next read goes on from the start of the last turn read
    if (r.turnStart != null && r.turnStartStep > knownStep) {
      known = r.turnStart; knownStep = r.turnStartStep;
      queue = new ArrayList<>(queue.subList(Math.min(r.turnStartQueue, queue.size()), queue.size()));
    }
    if (h.size() >= ueHist.size() && h.subList(0, ueHist.size()).equals(ueHist)) {
      for (String x : h.subList(ueHist.size(), h.size())) { p.followed(Action.decode(x)); V4Room.say("act " + x); }
      ueHist = h;
    } else if (ueHist.size() > h.size() && ueHist.subList(0, h.size()).equals(h)) {
      // the log is behind what UE did: nothing to send
    } else {
      Game g = Game.replay(r.game.scenario, h);
      adopt(r, h);
      state(h, g);
    }
    if (r.waiting != null) V4Room.say("waiting " + r.waiting);
    for (String n : r.notes) if ((n.contains("Rules note") || n.contains("bridge:") || n.contains("refused")) && saidNotes.add(n)) V4Room.say("note " + n);
  }

  void adopt(V4Replay.Result r, List<String> h) {
    Game g = Game.replay(r.game.scenario, h);
    p.adopt(g, r.v4ids);
    ueHist = new ArrayList<>(h);
  }

  /** The whole game for UE: the scenario's text, then the history, one step a line. */
  void state(List<String> h, Game g) throws IOException {
    Path f = work.resolve("state-" + (++reads) + ".txt");
    StringBuilder b = new StringBuilder();
    b.append("SCENARIO ").append(g.scenario.code).append('\n');
    b.append("TEXT ").append(Base64.getEncoder().encodeToString(g.scenario.source.getBytes(StandardCharsets.UTF_8))).append('\n');
    for (String x : h) b.append("H ").append(x).append('\n');
    Files.write(f, b.toString().getBytes(StandardCharsets.UTF_8));
    V4Room.say("state " + f);
  }

  V4Replay.Result read(List<String> k, int step) throws Exception {
    live.snapshot();
    if (!Files.isRegularFile(out)) return null;
    Path copy = work.resolve("read.vlog");
    Files.copy(out, copy, StandardCopyOption.REPLACE_EXISTING);
    return k == null ? V4Replay.run(copy.toFile(), true) : V4Replay.run(copy.toFile(), true, k, step, ue, queue);
  }
}

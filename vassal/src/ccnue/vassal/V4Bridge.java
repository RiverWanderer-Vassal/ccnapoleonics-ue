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
  /** The battle has been shown to UE before the v4 player drew (V4ROOM preview). */
  boolean previewed;
  final Set<String> saidNotes = new HashSet<>();
  int reads;

  V4Bridge(V4Play p, V4Live live, Path out, Side ue) throws IOException {
    this.p = p; this.live = live; this.out = out; this.ue = ue;
    work = Files.createTempDirectory("ccnue-v4bridge");
  }

  /** The game begins once both hands are drawn: the dealt game is sent to UE. False while the v4 player is still drawing. */
  boolean start() throws Exception {
    V4Replay.Result r = read(null, 0);
    if (r == null || r.game == null) return false;
    boolean drawn = !r.drawsDue; for (Side s : Side.values()) if (r.game.hand(s).isEmpty()) drawn = false;
    if (!drawn) {   // the battle set out in v4, the v4 player still to come or to draw: UE shows it at once (Mark, 21 Dec 2026)
      if (!previewed) { previewed = true; state(r.game.encodedHistory(), r.game, "preview"); }
      return false;
    }
    // the reading goes on from the start of the last turn begun (the v4 player may have played a card already)
    List<String> h = r.game.encodedHistory();
    known = r.turnStart != null ? r.turnStart : h; knownStep = r.turnStart != null ? r.turnStartStep : r.steps; queue.clear();
    adopt(r, h);
    state(h, r.game);
    started = true;
    V4Room.say("bridge started " + known.size());
    return true;
  }

  /** Rejoining (Mark, 21 Dec 2026: "A resync is what is needed"): the room's game has come in from the v4 player's
   *  Vassal; the UE player's game (a state file) is set against it, the counters matched by place, any difference a
   *  Rules note, and the reading goes on from the room's log as it starts now. */
  void rejoin(Path f) throws Exception {
    String text = null; List<String> h = new ArrayList<>();
    for (String x : Files.readAllLines(f, StandardCharsets.UTF_8)) {
      if (x.startsWith("TEXT ")) text = new String(Base64.getDecoder().decode(x.substring(5)), StandardCharsets.UTF_8);
      else if (x.startsWith("H ")) h.add(x.substring(2));
    }
    Game g = Game.replay(ccnue.engine.Scenario.parse(text), h);
    p.as(ue);
    p.g = g; p.v4.clear();
    p.onEdt(() -> { p.matchPieces(); return null; });
    p.adopt(g, null);
    @SuppressWarnings("unchecked") List<String> diffs = (List<String>) p.onEdt(() -> p.rejoinDiffs());
    for (String x : diffs) V4Room.say("note Rules note: on rejoining, the room's game differs from yours: " + x);
    p.seen();
    known = new ArrayList<>(h); knownStep = 0; queue.clear(); ueHist = new ArrayList<>(h);
    previewed = true; started = true;
    state(h, g);
    V4Room.say("bridge rejoined " + h.size());
  }

  /** UE's steps held while v4 still waits for the v4 player's End Turn (UE's game moved on with the answer that ended
   *  their turn; v4 has the turn over only once they press it, the bridge test 21 Dec 2026). */
  final Deque<String> held = new ArrayDeque<>();
  boolean v4TurnOpen() throws Exception {
    if (p.g.active() != ue) return false;
    String a = p.v4Active();
    return a != null && !a.isEmpty() && !a.equals(p.v4side.get(ue));
  }
  /** Held steps go on once v4's turn has come round. */
  void flush() throws Exception {
    while (!held.isEmpty() && !v4TurnOpen()) act(held.pollFirst());
  }

  /** One line from UE. */
  void input(String line) throws Exception {
    if (!line.startsWith("ACT ")) return;
    if (line.startsWith("ACT UNDO ") && !held.isEmpty()) {   // Back on a step still held for v4's End Turn: never done in v4
      held.pollLast(); V4Room.say("undone held"); return;
    }
    if (started && !line.startsWith("ACT UNDO ") && (!held.isEmpty() || v4TurnOpen())) {
      if (held.isEmpty()) V4Room.say("waiting v4 EndTurn");
      held.add(line); return;
    }
    act(line);
  }
  void act(String line) throws Exception {
    String enc = line.substring(4).trim();
    if (!started) { V4Room.say("bridge refused (not started) " + enc); return; }
    if (enc.startsWith("UNDO ")) { undo(Integer.parseInt(enc.substring(5).trim())); return; }
    boolean forThem = enc.startsWith("*");
    Action a = Action.decode(forThem ? enc.substring(1) : enc);
    if (!forThem && answersTheirAttack(p.g, a)) {
      // the UE player's answer to the v4 player's attack: the attack's dice are the v4 player's, rolled in v4 (before the
      // answer or after it), so the step comes back from the room's log with them. No reaction: nothing to do in v4. A
      // First Strike, a square, a Tactician card: played in v4 now, with its own dice (Mark, 25 Dec 2026)
      if (answeredAt == p.g.historySize()) return;
      answeredAt = p.g.historySize();
      if (!String.valueOf(a.arg(0)).startsWith("NONE")) {
        try {
          Action made = p.answerOnly(a);
          StringBuilder fx = new StringBuilder(); for (ccnue.engine.Types.Face f : p.answerFaces) fx.append(fx.length() == 0 ? "" : ",").append(f.name());
          V4Room.say("answered " + made.encode() + " " + (fx.length() == 0 ? "-" : fx));
        }
        catch (RuntimeException e) { answeredAt = -1; V4Room.say("bridge refused " + enc + ": " + e.getMessage()); return; }
      }
      queue.add(a.encode());
      V4Room.say("done " + ueHist.size());
      reread = true;   // (no reaction, the attack rolled already: v4's log need not move again; the bridge test, 25 Dec 2026)
      return;
    }
    Object[] before = p.snapshot(); int mark = V4Room.mark();
    try {
      // (an answer the UE player gave for the v4 player is done in v4 too: the v4 player left it to them)
      p.noteTheirHexes(); p.step = p.g.historySize(); p.mirror(a); p.waitQuiet(300);
    } catch (RuntimeException e) {
      V4Room.say("bridge refused " + enc + ": " + e.getMessage());
      return;
    }
    ueHist.add(a.encode());
    queue.add(forThem ? "*" + a.encode() : a.encode());
    if (!forThem) backs.put(ueHist.size(), new Object[] { mark, before });
    V4Room.say("done " + ueHist.size());   // done in v4
    pending();
  }
  /** The UE player's answer to the v4 player's attack, in the v4 player's turn (the attack's dice are theirs). */
  boolean answersTheirAttack(Game g, Action a) {
    ccnue.engine.Decision d = g.decision();
    return a.type == Action.Type.RESPOND && d != null && d.kind == ccnue.engine.Decision.Kind.RESPOND && d.side == ue && g.active() != ue
        && d.msg != null && "prompt.respondAttack".equals(d.msg.key) && d.options.contains(a.arg(0));
  }
  int answeredAt = -1;

  /** Where the hidden player's own v4 commands stood before each of the UE player's steps, and the board as v4 showed it
   *  then (by the step's number in the game UE holds). */
  final Map<Integer, Object[]> backs = new HashMap<>();
  /** The UE player's Back (their own last step, one that rolled no dice, drew no card and revealed nothing: UE's own rule
   *  decides; CCA 0.1.315): what the step did in v4 is taken back with v4's own undo, the step leaves the reader's queue,
   *  and the v4 player is told in the chat. Too late once the v4 game has gone on since: UE is given the room's game
   *  again. n: the game's number of steps after the Back. */
  void undo(int n) throws Exception {
    String last = ueHist.size() == n + 1 ? ueHist.get(n) : null;
    Object[] b = backs.get(n + 1);
    String queued = queue.isEmpty() ? null : queue.get(queue.size() - 1);
    if (last == null || b == null || queued == null || queued.startsWith("*") || !bare(queued).equals(bare(last))) {
      V4Room.say("backLate");   // (the UE player is told; their board is given the room's game again)
      state(ueHist, Game.replay(p.g.scenario, ueHist));
      return;
    }
    queue.remove(queue.size() - 1); ueHist.remove(n); backs.keySet().removeIf(k -> k > n);
    int mark = (Integer) b[0];
    p.as(ue);
    int undone = (Integer) p.onEdt(() -> V4Room.undoTo(mark));
    p.onEdt(() -> { p.say(ue, "Back: I take back my last step"); return null; });
    p.waitQuiet(300);
    p.restore((Object[]) b[1], Game.replay(p.g.scenario, ueHist));
    answeredAt = -1;
    V4Room.say("undone " + ueHist.size() + " (" + undone + " v4 commands)");
    pending();
  }
  /** Hits of UE's dice the v4 player has still to take in v4: UE's next step waits for them ("V4ROOM hits n"). */
  int pendingSaid = 0;
  /** UE's answer queued with nothing done in v4: the log is read again at once. */
  boolean reread;
  void pending() throws Exception {
    int n = p.hitsPending();
    if (n != pendingSaid) { pendingSaid = n; V4Room.say("hits " + n); }
  }

  /** How long the v4 player has to react to an attack (First Strike and the like) before it is made without a reaction,
   *  as a v4 attacker rolls once the defender has had a moment (ms; -Dv4room.reactMs). */
  static final long REACT_MS = Long.getLong("v4room.reactMs", 8000);
  long reactSince; int reactAt = -1;
  /** Battle back: how long v4's board must be quiet, with no roll back, before play goes on (-Dv4room.bbMs). */
  static final long BB_MS = Long.getLong("v4room.bbMs", 15000);
  long logMoved;
  String askedDice;
  /** Nothing new in the room: an attack the v4 player has let pass is made without a reaction. */
  void idle() throws Exception {
    if (reread) { reread = false; tick(); return; }
    if (!started) return;
    flush();
    pending();
    Game g = p.g; ccnue.engine.Decision d = g.decision();
    // no reaction to the UE player's attack: as a v4 attacker rolls once the defender has had a moment for First Strike.
    // (The v4 player's other answers, flags included, come only from what they do in v4: Mark, 21 Dec 2026.)
    boolean react = d != null && d.kind == ccnue.engine.Decision.Kind.RESPOND && d.options.contains("NONE");
    // no battle back: a v4 defender who has taken their hits and not rolled back lets the attacker go on, so once v4's
    // board has been quiet for a while the UE player's turn goes on (said in v4's chat)
    boolean bb = d != null && d.kind == ccnue.engine.Decision.Kind.BATTLE_BACK && d.options.contains("BB:NO");
    if (d == null || d.side == ue || !react && !bb || g.active() != ue) { reactAt = -1; return; }
    if (reactAt != g.historySize()) { reactAt = g.historySize(); reactSince = System.currentTimeMillis(); return; }
    long now = System.currentTimeMillis();
    if (now - reactSince < REACT_MS || bb && (now - reactSince < BB_MS || now - logMoved < BB_MS)) return;
    Game c = Game.replay(g.scenario, g.encodedHistory(), new java.security.SecureRandom());
    if (bb) { Side who = d.side; p.onEdt(() -> { p.say(ue, "no battle back from " + p.v4side.get(who) + ": play goes on"); return null; }); }
    c.apply(new Action(Action.Type.RESPOND, bb ? "BB:NO" : "NONE"));
    List<String> h = c.encodedHistory(); String enc = h.get(h.size() - 1);
    reactAt = -1;
    V4Room.say("act " + enc);   // UE has it too
    input("ACT *" + enc);
  }

  /** The room's log moved on: read it, and send UE what the v4 player did. */
  void tick() throws Exception {
    logMoved = System.currentTimeMillis();
    if (!started) { start(); return; }
    List<String> k0 = known; int s0 = knownStep; List<String> q0 = new ArrayList<>(queue);
    V4Replay.Result r = read(known, knownStep);
    if (r == null || r.game == null) return;
    if (Boolean.getBoolean("v4room.debugAll")) dump(r);   // (the tests: every reading, to read again offline)
    List<String> h = new ArrayList<>(r.game.encodedHistory());
    if (r.queueUsed < queue.size()) {   // UE's steps the log has not caught up with
      List<String> left = new ArrayList<>(); for (String x : queue.subList(r.queueUsed, queue.size())) left.add(x.startsWith("*") ? x.substring(1) : x);
      List<String> with = new ArrayList<>(h); with.addAll(left);
      try { Game.replay(r.game.scenario, with); h = with; }
      catch (RuntimeException e) {   // the reading went past them another way: what the log shows stands
        V4Room.say("note bridge: UE steps left unread (" + left.size() + ", from " + left.get(0) + "): " + e.getMessage() + "; waiting " + r.waiting + "; " + String.join(" / ", r.turnLines.subList(Math.max(0, r.turnLines.size() - 2), r.turnLines.size())));
        dump(r);
      }
    }
    // the next read goes on from the start of the last turn read
    if (r.turnStart != null && r.turnStartStep > knownStep) {
      known = r.turnStart; knownStep = r.turnStartStep;
      queue = new ArrayList<>(queue.subList(Math.min(r.turnStartQueue, queue.size()), queue.size()));
    }
    if (h.size() >= ueHist.size() && alike(r.game.scenario, h.subList(0, ueHist.size()), ueHist)) {
      for (String x : h.subList(ueHist.size(), h.size())) { p.followed(Action.decode(x)); V4Room.say("act " + x); }
      ueHist = h;
    } else if (ueHist.size() > h.size() && alike(r.game.scenario, ueHist.subList(0, h.size()), h)) {
      // the log is behind what UE did: nothing to send
    } else {
      if (Boolean.getBoolean("v4room.debug")) {   // (the tests: where the reading parted from what UE holds)
        int i = 0; while (i < h.size() && i < ueHist.size() && h.get(i).equals(ueHist.get(i))) i++;
        V4Room.say("note bridge: debug: state from step " + i + ": UE " + (i < ueHist.size() ? ueHist.get(i) : "-") + " / room " + (i < h.size() ? h.get(i) : "-"));
      }
      Game g = Game.replay(r.game.scenario, h);
      adopt(r, h);
      p.ownLosses();   // the v4 player's hits on UE's pieces: UE's own to take in v4
      state(h, g);
    }
    if (r.waiting != null) V4Room.say("waiting " + r.waiting);
    if (r.askDice != null && !r.askDice.equals(askedDice)) {   // a short roll: the missing dice asked for in v4's chat
      askedDice = r.askDice;
      String[] x = r.askDice.split("\\|", -1); int due = Integer.parseInt(x[2]), got = Integer.parseInt(x[3]), k = due - got;
      String text = "the " + x[1] + " rolls " + due + " dice here" + (x[4].isEmpty() ? "" : " (" + x[4] + ")") + " and " + got + (got == 1 ? " was" : " were") + " rolled: please roll the " + (k == 1 ? "missing die" : k + " missing dice");
      p.onEdt(() -> { p.say(ue, text); return null; });
      V4Room.say("note bridge: asked for " + k + " missing dice");
    }
    boolean said = false;
    for (String n : r.notes) if ((n.contains("Rules note") || n.contains("bridge:") || n.contains("refused")) && saidNotes.add(n)) { V4Room.say("note " + n); said = true; }
    // (the tests, v4room.debugWait: also the reading behind each new wait, to read a stuck turn again offline)
    if (!said && r.waiting != null && Boolean.getBoolean("v4room.debugWait") && !(r.waiting + "@" + s0 + "/" + h.size()).equals(waitDumped)) { waitDumped = r.waiting + "@" + s0 + "/" + h.size(); said = true; }
    if (said && Boolean.getBoolean("v4room.debug")) {   // (the tests: the reading behind a new note, to read again offline)
      List<String> k1 = known, q1 = queue; int s1 = knownStep; known = k0; knownStep = s0; queue = q0;
      try { dump(r); } catch (Exception ignored) { }
      finally { known = k1; knownStep = s1; queue = q1; }
    }
  }

  /** Two histories alike: a UE step the reading applied carries its recorded dice and draws beside its seed
   *  ("|~0,4,1,5|~SL:…"), UE's own the seed alone, the same step either way. */
  static boolean same(List<String> a, List<String> b) {
    if (a.size() != b.size()) return false;
    for (int i = 0; i < a.size(); i++) if (!a.get(i).equals(b.get(i)) && !bare(a.get(i)).equals(bare(b.get(i)))) return false;
    return true;
  }
  /** The same history, or one alike whose game stands the same (the recorded dice those of the seed). */
  static boolean alike(ccnue.engine.Scenario sc, List<String> a, List<String> b) {
    if (a.equals(b)) return true;
    if (!same(a, b)) return false;
    try { return Game.replay(sc, a).stateDigest().equals(Game.replay(sc, b).stateDigest()); } catch (RuntimeException e) { return false; }
  }
  static String bare(String enc) { return enc.contains("|~SL:") ? enc.replaceAll("\\|~[0-9,]*(?=\\|~SL:)", "") : enc; }

  /** What a reading went wrong on, for the tests: the known game, its step, the queue, the reader's notes. */
  String waitDumped;
  void dump(V4Replay.Result r) {
    try {
      StringBuilder b = new StringBuilder("knownStep " + knownStep + "\n");
      for (String x : known) b.append("K ").append(x).append('\n');
      for (String x : queue) b.append("Q ").append(x).append('\n');
      for (String x : r.notes) b.append("N ").append(x).append('\n');
      Path f = work.resolve("dump-" + (++reads) + ".txt"); Files.write(f, b.toString().getBytes(StandardCharsets.UTF_8));
      Path read = work.resolve("read.vlog");   // (the copy that was read, when there is one: the room's log has gone on since)
      Files.copy(Files.exists(read) ? read : out, work.resolve("dump-" + reads + ".vlog"), StandardCopyOption.REPLACE_EXISTING);
      V4Room.say("note bridge: dump " + f);
    } catch (Exception ignored) { }
  }

  void adopt(V4Replay.Result r, List<String> h) {
    Game g = Game.replay(r.game.scenario, h);
    p.adopt(g, r.v4ids);
    ueHist = new ArrayList<>(h);
  }

  /** The whole game for UE: the scenario's text, then the history, one step a line. */
  void state(List<String> h, Game g) throws IOException { state(h, g, "state"); }
  void state(List<String> h, Game g, String kind) throws IOException {
    Path f = work.resolve("state-" + (++reads) + ".txt");
    StringBuilder b = new StringBuilder();
    b.append("SCENARIO ").append(g.scenario.code).append('\n');
    b.append("TEXT ").append(Base64.getEncoder().encodeToString(g.scenario.source.getBytes(StandardCharsets.UTF_8))).append('\n');
    for (String x : h) b.append("H ").append(x).append('\n');
    Files.write(f, b.toString().getBytes(StandardCharsets.UTF_8));
    V4Room.say(kind + " " + f);
  }

  V4Replay.Result read(List<String> k, int step) throws Exception {
    live.snapshot();
    if (!Files.isRegularFile(out)) return null;
    Path copy = work.resolve("read.vlog");
    Files.copy(out, copy, StandardCopyOption.REPLACE_EXISTING);
    return k == null ? V4Replay.run(copy.toFile(), true) : V4Replay.run(copy.toFile(), true, k, step, ue, queue);
  }
}

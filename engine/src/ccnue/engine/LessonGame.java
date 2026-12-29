// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.lessons.Lesson;
import ccue.engine.Side;
import java.util.*;

/**
 * A lesson being played (the interactive tutorial, Mark, 12 Nov 2026): its own battlefield and hands, the player's
 * actions checked against the step, the other side answered by a fixed policy (scripted, never a computer player: Guest
 * Module rules), and the Try it yourself's goal. The game is rebuilt from the lesson and the actions so far for Restart
 * and Try again; with the lesson's seed the dice of the steps come out the same every time. The Try it yourself rolls
 * fresh dice each time it is begun (Mark, 13 Nov 2026: "yes, fresh dice"), the same ones again only when the game is
 * rebuilt within that try (an action refused).
 */
public final class LessonGame {
  public enum Result { REFUSED, ACCEPTED, STEP_DONE, TRY_SUCCESS, TRY_OVER }

  public final Lesson lesson;
  public final Side player;
  public Game game;
  /** Every action applied after the lesson's set-up (the player's, the lesson's own and the other side's answers). */
  public final List<Action> applied = new ArrayList<>();
  /** The step on show (steps.size(): the try), the line of it reached and how many times that line has been made. */
  public int step, line, made;
  /** The step's actions are all made: its "done" text and Next are showing. */
  public boolean stepDone;
  /** The try: under way, and where it began (applied.size()). */
  public boolean trying; int tryFrom; boolean tryFixed;
  /** The try's goal is met, and the player may still finish the turn it was met in (#171, #175, Marc, 24 Dec 2026: the
   *  goal came with a Leader's move half made, or with units still to move, and every later click was refused, so a unit
   *  moved jumped back when the next was picked up). Nothing more counts: the try is already done. */
  boolean playOn;
  /** After the goal: the player's own turn still going on, so the module takes his actions as in a game. */
  boolean playingOn() { return playOn && game != null && !tryOver(); }
  /** Pieces by the hex they start on ("x,y" -> id; leaders under "L x,y"). */
  final Map<String, Integer> startIds = new HashMap<>();
  /** Where each step began (applied.size()). */
  final List<Integer> stepFrom = new ArrayList<>();
  public String hint = "";
  /** The module course: how a wait pattern's "key:..." parts become words (the UI resolves them through its strings). */
  public java.util.function.UnaryOperator<String> resolveWait = x -> x;
  /** The step's wait lines seen so far (by index), and every signal seen during the try. */
  public final Set<Integer> waitsSeen = new HashSet<>();
  public final List<String> trySeen = new ArrayList<>();
  /** Exercises: how many times the try was begun, and how many hints were shown. */
  public int tries, hintsShown;
  /** The try's turns still to come, this one included. */
  public int turnsLeft = 1;
  /**
   * The player's actions in this step (or try) that can be taken back, oldest first: where the lesson stood before each
   * (applied.size(), the game's history, the line, how often it was made, the try's turns left). Back, the Undo arrow
   * and Ctrl/Cmd+Z take back the last one, as in a game (Mark, 19 Dec 2026: they restarted the whole step, and a try
   * with them, at the cost of a star); never past a roll or a card drawn, and never into the step before.
   */
  final Deque<int[]> taken = new ArrayDeque<>();
  void remember() { fwd = null; taken.addLast(new int[] { applied.size(), game.historySize(), line, made, turnsLeft }); }
  /** The player's last action can be taken back. */
  public boolean canUndo() { return game != null && !taken.isEmpty() && !game.lastStepRevealed() && (!inTry() || trying); }
  /** The shortest history Back and Reset may go to (the game's history as this step, or try, began for the player). */
  public int undoFloor() { return game == null ? 0 : canUndo() ? taken.peekFirst()[1] : game.historySize(); }
  /** Take back the player's last action (and the answers it brought). False when there is none to take back. */
  public boolean undo() {
    if (!canUndo()) return false;
    int[] t = taken.removeLast();
    rebuild(t[0]); line = t[2]; made = t[3]; turnsLeft = t[4];
    if (!inTry()) settle();
    return true;
  }
  /** The step's actions are made, its waits seen and, for a practice step, its condition holds. */
  void settle() {
    Lesson.Step st = current(); if (st == null) return;
    stepDone = line >= st.lines.size() && waitsMet() && (!st.isFree() || holds(st.until));
  }

  /** The lessons in the module (ccnue/lessons/index.txt, in order), by course; none if the files are missing. */
  /** Lesson texts that replace the module's (the 12 Days alpha's lessons from the server, Mark, 21 Dec 2026: "put wording
   *  and step fixes on the server"): the text for a name such as "ccnue/lessons/module-02.txt", or null for the module's. */
  public static volatile java.util.function.Function<String, String> override;
  static String text(String name) {
    java.util.function.Function<String, String> o = override;
    String t = null; try { t = o == null ? null : o.apply(name); } catch (RuntimeException e) { t = null; }
    return t != null ? t : Scenario.resource(name);
  }
  /** The language the lessons are shown in ("de", "ja"…; "en" or empty: English). The host sets it with the UI's. */
  public static volatile String language = "en";
  /** The lines a lesson's translation replaces: what the player reads. Everything else (steps, waits, buttons to light)
   *  stays the English file's, so a translation can never change what a step asks for or which button it lights. */
  static final java.util.regex.Pattern READ = java.util.regex.Pattern.compile("^(\\s*(?:title|rules|say|done|todo|hint|success):\\s*)(.*?)\\s*$");
  /** A lesson in the player's language (Mark, 22 Dec 2026: "given that we are headlining multi-language support, lessons
   *  in the selected language are pretty important"): its translation, ccnue/lessons/&lt;id&gt;_&lt;lang&gt;.txt (in the module
   *  or the server's lessons.zip), holds lines "&lt;key&gt;: &lt;text&gt;", the key being {@link #lineKey} of the English text
   *  it translates. Each English line it has no key for stays English, so an English line changed after the translation
   *  was made shows in English until it is translated again, and a lesson with no translation is the English one. */
  public static String localized(String id, String english) {
    String lang = language;
    if (english == null || lang == null || lang.isEmpty() || lang.startsWith("en")) return english;
    String tr = text("ccnue/lessons/" + id + "_" + lang.toLowerCase(Locale.ROOT) + ".txt");
    if (tr == null) return english;
    Map<String, String> by = new HashMap<>();
    for (String raw : tr.split("\\r?\\n")) {
      String s = raw.trim(); if (s.isEmpty() || s.startsWith("#")) continue;
      int k = s.indexOf(':'); if (k != 8) continue;
      String v = s.substring(k + 1).trim(); if (!v.isEmpty()) by.put(s.substring(0, k).toLowerCase(Locale.ROOT), v);
    }
    if (by.isEmpty()) return english;
    StringBuilder out = new StringBuilder(); boolean scen = false;
    for (String raw : english.split("\\r?\\n", -1)) {
      String s = raw.trim();
      if (scen) { if (s.equals("end")) scen = false; out.append(raw).append('\n'); continue; }
      if (s.equals("scenario:")) { scen = true; out.append(raw).append('\n'); continue; }
      java.util.regex.Matcher m = READ.matcher(raw);
      String t = m.matches() ? by.get(lineKey(m.group(2))) : null;
      out.append(t == null ? raw : m.group(1) + t).append('\n');
    }
    return out.toString();
  }
  /** The key of an English line's text: the first 8 hex digits of its SHA-1 (tools/i18n/lessons.py makes the same). */
  public static String lineKey(String english) {
    try {
      byte[] h = java.security.MessageDigest.getInstance("SHA-1").digest(english.trim().getBytes(java.nio.charset.StandardCharsets.UTF_8));
      StringBuilder b = new StringBuilder(); for (int i = 0; i < 4; i++) b.append(String.format("%02x", h[i] & 0xff));
      return b.toString();
    } catch (java.security.NoSuchAlgorithmException e) { return ""; }
  }
  public static List<Lesson> library() {
    List<Lesson> l = new ArrayList<>();
    String idx = text("ccnue/lessons/index.txt");
    for (String id : idx == null ? new String[0] : idx.split("\\s+")) {
      if (id.isEmpty() || id.startsWith("#")) continue;
      String t = localized(id, text("ccnue/lessons/" + id + ".txt"));
      Lesson x = null;
      if (t != null) try { x = Lesson.parse(t.replace("Preferences", ccue.setup.Settings.name())); } catch (RuntimeException e) { x = null; }
      if (x == null || !id.equals(x.id)) {   // a server text that does not read as this lesson: the module's own
        String m = localized(id, Scenario.resource("ccnue/lessons/" + id + ".txt")); x = m == null ? null : Lesson.parse(m.replace("Preferences", ccue.setup.Settings.name()));
      }
      if (x != null) l.add(x);
    }
    return l;
  }
  public LessonGame(Lesson l) {
    lesson = l; player = Side.valueOf(l.player);
    game = fresh();
    if (game != null) for (Piece p : game.pieces()) if (p.hex != null) startIds.put((p.isLeader() ? "L " : "") + p.hex, p.id);
    if (game != null) for (String a : l.pre) game.apply(Action.decode(resolve(a)));   // part of the set-up: not undone by Restart
    stepFrom.add(0);
    if (inTry()) startTry(); else enterStep();   // an exercise has no steps: straight to its try
  }

  /** The dice: the lesson's seed, then from the try's start a seed of the try's own (core's LessonDice, v0.8.0). */
  ccue.engine.LessonDice dice;
  /** The seed of the try begun last (a new one each time it is begun). */
  long trySeed;
  /** The battlefield as the lesson sets it: the game started with the lesson's options, the hands dealt as written. */
  Game fresh() {
    if (lesson.inModule()) return null;   // the module course: no battlefield of the lesson's own
    dice = new ccue.engine.LessonDice(lesson.seed);
    // a try "from: start" rolls its own dice from the very start, so a roll made as the battle is set up (Mother Russia)
    // is fresh too (vassal-module-issues #163, 0.1.496: army-02's try showed the lesson's own Mother Russia dice again)
    if (tryFromStart()) dice.switchTo(trySeed);
    Game g = new Game(Scenario.parse(lesson.scenario), dice);
    g.noRestore = true;
    g.start(new TreeSet<>(lesson.options));
    for (Map.Entry<String, List<String>> e : lesson.hands.entrySet()) {   // "BOTTOM", or "BOTTOM:L" for a Grand Battle Corps Commander's own hand
      String[] k = e.getKey().split(":");
      List<Card> h = k.length > 1 ? GrandBattle.hand(g, Side.valueOf(k[0]), k[1]) : g.hands.get(Side.valueOf(k[0])); h.clear();
      for (String c : e.getValue()) h.add(Card.valueOf(c));
    }
    if (lesson.rack != null) {   // EPIC: the Courier Rack as the lesson sets it, and the log line that dealt it says so
      g.rack.clear(); for (String c : lesson.rack) g.rack.add(Card.valueOf(c));
      for (int i = 0; i < g.logMsgs.size(); i++) if ("log.rackDealt".equals(g.logMsgs.get(i).key)) {
        ccue.engine.Msg m = new ccue.engine.Msg("log.rackDealt", g.rack.size()); g.logMsgs.set(i, m);
        Text.PLAIN.set(Boolean.TRUE); try { g.log.set(i, Text.EN.render(g, m)); } finally { Text.PLAIN.set(Boolean.FALSE); }
      }
    }
    Set<Side> cleared = EnumSet.noneOf(Side.class);
    for (Map.Entry<String, List<String>> e : lesson.tacticians.entrySet()) {   // "BOTTOM" or, team play with private hands, "BOTTOM:C" (that seat's cards)
      String[] k = e.getKey().split(":");
      Side s = Side.valueOf(k[0]); if (g.tacHands.get(s) == null) continue;
      if (cleared.add(s)) { g.tacHands.get(s).clear(); g.tacOwner.get(s).clear(); }
      for (String c : e.getValue()) g.addTac(s, Tactician.valueOf(c), k.length > 1 ? k[1] : null);
    }
    if (g.decision() != null && g.decision().kind == Decision.Kind.PLAY_CARD) g.cardDecision();   // the hand offered is the lesson's
    return g;
  }
  /** Rebuild the game with the first n applied actions (Restart, Try again, the step's own restart). */
  public void rebuild(int n) {
    List<Action> keep = new ArrayList<>(applied.subList(0, Math.min(n, applied.size())));
    applied.clear(); game = fresh();
    if (game == null) return;
    for (String a : lesson.pre) game.apply(Action.decode(resolve(a)));
    for (Action a : keep) {
      if (inTry() && !tryFromStart() && applied.size() == tryFrom) dice.switchTo(trySeed);
      game.apply(Action.decode(a.core())); applied.add(a);
    }
    if (inTry() && !tryFromStart() && applied.size() <= tryFrom) dice.switchTo(trySeed);
  }
  /** The try under way begins at the very start ("from: start"): its dice are its own from the first roll. */
  boolean tryFromStart() { return inTry() && tryFixed && lesson.tryIt != null && "start".equals(lesson.tryIt.from); }
  /** "@x,y" (the unit that starts on x,y) and "@L x,y"-style "@Lx,y" (the Leader) as piece numbers, also after a prefix
   *  ("TAC:CARD:@x,y"). */
  public String resolve(String pattern) {
    StringBuilder b = new StringBuilder();
    for (String f : pattern.split("\\|", -1)) {
      if (b.length() > 0) b.append('|');
      int k = f.indexOf(":@"); if (k > 0) { b.append(f, 0, k + 1); f = f.substring(k + 1); }   // "TAC:CARD:@x,y": a Tactician card on that piece
      if (f.startsWith("@L")) { Integer id = startIds.get("L " + f.substring(2)); b.append(id == null ? f : String.valueOf(id)); }
      else if (f.startsWith("@")) { Integer id = startIds.get(f.substring(1)); b.append(id == null ? f : String.valueOf(id)); }
      else b.append(f);
    }
    return b.toString();
  }
  public Piece startPiece(String at) { Integer id = startIds.get(at.startsWith("@L") ? "L " + at.substring(2) : at.substring(1)); return id == null ? null : game.piece(id); }

  // ---------------------------------------------------------------- steps

  public boolean inTry() { return step >= lesson.steps.size(); }
  public Lesson.Step current() { return inTry() ? null : lesson.steps.get(step); }
  /** Team play: the seat the player holds now (the step's, the try's, or the lesson's; "CIC" by default). */
  public String seat() {
    String s = inTry() ? (lesson.tryIt == null ? null : lesson.tryIt.seat) : current().seat;
    return s != null ? s : lesson.seat;
  }
  /** Team play: does the decision now fall to the player's seat? (As Commander in Chief he answers for every seat; as
   *  another commander only for his own, the lesson making the Commander in Chief's choices.) */
  public boolean seatAnswers() {
    if (game == null || game.players() < 4 || "CIC".equals(seat()) || game.decision() == null) return true;
    String need = game.seatNow(); return "ANY".equals(need) || need.equals(seat());
  }
  /** Team play: may the player, in the seat he holds now, move or battle with this piece? (The Commander in Chief plays
   *  every seat nobody holds, as in a game.) */
  public boolean seatActs(Piece p) {
    if (game == null || game.players() < 4 || "CIC".equals(seat()) || p == null) return true;
    return p.side == player && (seat().equals(game.seatOfPiece(p)) || game.sectionNear(seat(), p.hex, p.side));
  }
  /** The lesson's own actions at the start of a line ("auto"), and the other side's answers, until the player is asked. */
  void enterStep() {
    stepDone = false; line = 0; made = 0; waitsSeen.clear(); taken.clear();
    List<String> before = new ArrayList<>(early); early.clear();
    advanceAutos();
    // what the player did in the module during the step before, ahead of this one, counts here (coordinator, 23 Dec
    // 2026, #ccnue: "doing things early can't leave a lesson looking stuck"; a window opened before the step asked for it)
    Lesson.Step st = current();
    if (st != null && !st.waits.isEmpty()) for (String sig : before) for (int i = 0; i < st.waits.size(); i++) {
      if (waitsSeen.contains(i)) continue;
      boolean hit = false; for (String p : st.waits.get(i)) if (Lesson.signalMatches(sig, resolveWait.apply(p))) { hit = true; break; }
      if (hit) { waitsSeen.add(i); break; }
    }
    settle();
  }
  /** Signals the module gave during this step that it did not wait for (distinct, the latest 50): the next step counts them. */
  final LinkedHashSet<String> early = new LinkedHashSet<>();
  void early(String sig) { early.remove(sig); early.add(sig); if (early.size() > 50) early.remove(early.iterator().next()); }
  /** Every wait line of the step seen. */
  boolean waitsMet() { Lesson.Step st = current(); return st == null || waitsSeen.size() >= st.waits.size(); }
  /**
   * A signal from the module (a button pressed, a window opened, the battlefield zoomed...): a wait line it fits is seen,
   * and the step is done once its actions are made and every wait line seen. In the try it is kept for "seen" goals.
   * REFUSED when it means nothing here.
   */
  public Result signal(String sig) {
    if (inTry()) {
      if (!trying) return Result.REFUSED;
      trySeen.add(sig);
      if (goalMet()) { trying = false; playOn = true; return Result.TRY_SUCCESS; }
      return Result.ACCEPTED;
    }
    if (readLeadsOn(null, sig)) next();   // a read step that leads into practice: what the practice waits for moves on to it (#151)
    Lesson.Step st = current(); if (st == null) return Result.REFUSED;
    if (stepDone) { early(sig); return Result.REFUSED; }
    boolean hit = false;
    for (int i = 0; i < st.waits.size(); i++) {
      if (waitsSeen.contains(i)) continue;
      for (String p : st.waits.get(i)) if (Lesson.signalMatches(sig, resolveWait.apply(p))) { waitsSeen.add(i); hit = true; break; }
      if (hit) break;
    }
    if (!hit) { early(sig); return Result.REFUSED; }
    settle();
    return stepDone ? Result.STEP_DONE : Result.ACCEPTED;
  }
  /** A hint of the try's, the next one (null when there are no more). */
  public String nextHint() {
    Lesson.Try t = lesson.tryIt; if (t == null || hintsShown >= t.hints.size()) return null;
    return t.hints.get(hintsShown++);
  }
  void advanceAutos() {
    Lesson.Step st = current(); if (st == null) return;
    // the lesson's own actions first (they may play the other side's turn, a British attack say), then the other side's
    // remaining decisions answered by the fixed policy; before an action of the lesson's, the other side's pending
    // answers (a retreat, a battle back) are made, but not its card, orders, moves or attacks, which the lesson plays
    answerOthers(autoNext(st));
    while (line < st.lines.size() && st.lines.get(line).auto) {
      Lesson.Line ln = st.lines.get(line);
      for (int i = 0; i < ln.count; i++) apply(Action.decode(resolve(ln.alternatives.get(0))));
      line++;
      answerOthers(autoNext(st));
    }
    settle();
  }
  /** An action applied; one the engine refuses leaves the lesson as it was (rebuilt), and the refusal is passed on. */
  void apply(Action a) {
    try { game.apply(a); }
    catch (RuntimeException e) { rebuild(applied.size()); throw e instanceof IllegalArgumentException ? (IllegalArgumentException) e : new IllegalArgumentException(e.toString(), e); }
    applied.add(a);
  }

  /** The player's action: checked against the step (refused with the step's text as the hint), or free in the try. */
  public Result act(Action a) {
    if (game == null || game.decision() == null || game.decision().side != player) { hint = ""; return Result.REFUSED; }
    if (!seatAnswers() && a.type != Action.Type.SETTING) { hint = ""; return Result.REFUSED; }   // team play: another commander's decision
    if (inTry()) {
      if (!trying && playingOn()) {   // the goal met: the turn is played out as the player likes
        apply(a); answerOthers();
        if (!playingOn()) playOn = false;
        return Result.ACCEPTED;
      }
      if (!trying) { hint = ""; return Result.REFUSED; }
      remember();
      try { apply(a); } catch (RuntimeException e) { taken.removeLast(); throw e; }
      answerOthers();
      if (goalMet()) { trying = false; playOn = true; return Result.TRY_SUCCESS; }
      if (tryOver()) { trying = false; return Result.TRY_OVER; }
      return Result.ACCEPTED;
    }
    if (readLeadsOn(a, null)) next();   // a read step that leads into practice: the practice's action moves on to it (#151)
    Lesson.Step st = current();
    String core = a.core(); boolean ok = false;
    String ask = st.todo.isEmpty() ? st.say : st.todo;   // what the step asks for, said when something else is tried
    if (st.isFree() && line >= st.lines.size()) {
      // a practice step: any action of its kinds, as often as the player likes, also once its condition holds (an
      // order swapped, a unit moved again), so the module answers as it does in a game
      for (Lesson.Free f : st.free) for (String p : f.alternatives) if (Lesson.matches(core, resolve(p)) && (f.when.isEmpty() || holds(f.when))) ok = true;
      if (!ok) { hint = stepDone ? "next" : ask; return Result.REFUSED; }
      remember();
      try { apply(a); } catch (RuntimeException e) { taken.removeLast(); throw e; }
      answerOthers(true);   // the other side's answers, never its turn
      settle();
      return stepDone ? Result.STEP_DONE : Result.ACCEPTED;
    }
    if (stepDone && !st.isRead() && step + 1 < lesson.steps.size() && !lesson.steps.get(step + 1).lines.isEmpty()) {
      // a scripted step done while the module already asks the next one's question (#178, Marc, 24 Dec 2026: epic-04's
      // March Move units were refused with "press Next"): say what the next step wants; its own action moves on to it
      Lesson.Step nx = lesson.steps.get(step + 1); hint = nx.todo.isEmpty() ? nx.say : nx.todo; return Result.REFUSED;
    }
    if (stepDone || st.isRead()) { hint = "next"; return Result.REFUSED; }
    if (line >= st.lines.size()) { hint = ask; return Result.REFUSED; }   // its actions made: it waits for something in the module
    Lesson.Line ln = st.lines.get(line);
    for (String p : ln.alternatives) if (Lesson.matches(core, resolve(p))) ok = true;
    if (!ok) { hint = ask; return Result.REFUSED; }
    remember();
    try { apply(a); } catch (RuntimeException e) { taken.removeLast(); throw e; }
    if (++made >= ln.count) { line++; made = 0; }
    advanceAutos();
    return stepDone ? Result.STEP_DONE : Result.ACCEPTED;
  }
  /** Whether the step is one to read and the next a practice step with no scripted actions, which this action (or this
   *  signal) fits: the player who acts at once is taken on to the practice rather than refused (vassal-module-issues
   *  #151, 0.1.485: "Moving your units" read "Now move them" on its first step, and the moved unit jumped back). */
  public boolean leadsIntoPractice() {
    Lesson.Step st = current();
    if (inTry() || st == null || !st.isRead() || step + 1 >= lesson.steps.size()) return false;
    Lesson.Step nx = lesson.steps.get(step + 1); return nx.isFree() && nx.lines.isEmpty();
  }
  public boolean readLeadsOn(Action a, String sig) {
    if (inTry() || game == null) return false;
    Lesson.Step st = current();
    // a step to read, or a scripted step already done (#152, 0.1.485: "Battles, dice and retreats" said the British unit
    // may battle back, and the module's Continue for it was refused until Next was pressed)
    // also a practice step whose condition holds (#199, 0.1.519, Marc, gb-01 step 6: the orders given, his first move was
    // refused with "press Next" and the unit jumped back), for an action the practice does not take itself
    if (st == null || !(st.isRead() || stepDone) || step + 1 >= lesson.steps.size()) return false;
    Lesson.Step nx = lesson.steps.get(step + 1);
    if (a != null && st.isFree() && !st.isRead()) {
      String core = a.core();
      for (Lesson.Free f : st.free) for (String p : f.alternatives) if (Lesson.matches(core, resolve(p)) && (f.when.isEmpty() || holds(f.when))) return false;
    }
    if (a != null) {
      String core = a.core();
      if (!nx.lines.isEmpty()) { for (String p : nx.lines.get(0).alternatives) if (Lesson.matches(core, resolve(p))) return true; }
      else for (Lesson.Free f : nx.free) for (String p : f.alternatives) if (Lesson.matches(core, resolve(p)) && (f.when.isEmpty() || holds(f.when))) return true;
    }
    if (sig != null && nx.lines.isEmpty()) for (List<String> w : nx.waits) for (String p : w) if (Lesson.signalMatches(sig, resolveWait.apply(p))) return true;
    return false;
  }
  /** Whether {@link #act} would take this action now, without taking it. */
  public boolean wouldAccept(Action a) { return wouldAccept(a, false); }
  /** As {@link #wouldAccept(Action)}; anyWhen: a practice step's kind counts whatever its "when" condition (an action
   *  the step takes once the player has done more, as Finish movement after the waiting move is made). */
  public boolean wouldAccept(Action a, boolean anyWhen) {
    if (game == null || game.decision() == null || game.decision().side != player) return false;
    if (!seatAnswers() && a.type != Action.Type.SETTING) return false;
    if (inTry()) return trying || playingOn();
    if (readLeadsOn(a, null)) return true;
    Lesson.Step st = current(); if (st == null) return false;
    String core = a.core();
    if (st.isFree() && line >= st.lines.size()) {
      for (Lesson.Free f : st.free) for (String p : f.alternatives) if (Lesson.matches(core, resolve(p)) && (anyWhen || f.when.isEmpty() || holds(f.when))) return true;
      return false;
    }
    if (stepDone || st.isRead() || line >= st.lines.size()) return false;
    for (String p : st.lines.get(line).alternatives) if (Lesson.matches(core, resolve(p))) return true;
    return false;
  }
  /** Next: on to the next step (or the try). */
  public void next() {
    if (inTry()) return;
    if (canForward()) { forward(); return; }
    // a practice step leaves the other side's turn unplayed; before the try it is played, as after a scripted step
    if (game != null && step + 1 >= lesson.steps.size() && current().isFree()) answerOthers(false);
    step++; stepFrom.add(applied.size());
    if (inTry()) startTry(); else enterStep();
  }
  /** A read-only step, or one whose actions are made: Next is offered. */
  public boolean canNext() { Lesson.Step st = current(); return st != null && (st.isRead() || stepDone || canForward()); }
  /**
   * Back, then Next again (vassal-module-issues #192, 0.1.516: Back on "Cards and orders" took the player a step back,
   * Next went grey and "things froze and I couldn't redo a move or move back forward to continue"): the lesson as it
   * stood before Back (its actions and where each step began), and the step it was on. Next goes forward over the steps
   * already done and puts the battlefield back as it was left; anything the player does after Back forgets it.
   */
  List<Action> fwd; List<Integer> fwdFrom; int fwdStep, fwdLine, fwdMade; Set<Integer> fwdWaits = new HashSet<>();
  /** Next would go forward to where the lesson stood before Back. */
  public boolean canForward() { return fwd != null && game != null && !inTry() && step < fwdStep; }
  void forward() {
    int to = step + 1;
    List<Action> all = fwd; List<Integer> from = fwdFrom; int last = fwdStep;
    step = to; while (stepFrom.size() > step) stepFrom.remove(stepFrom.size() - 1); stepFrom.add(from.get(to));
    early.clear();
    if (to < last || inTry()) {   // a step on the way (or the try): as it began, as Next made it
      applied.clear(); applied.addAll(all.subList(0, from.get(to)));
      rebuild(applied.size());
      if (inTry()) { fwd = null; startTry(); return; }
      Set<Integer> waits = fwdWaits; int ln = fwdLine, md = fwdMade;
      enterStep();
      fwd = all; fwdFrom = from; fwdStep = last; fwdWaits = waits; fwdLine = ln; fwdMade = md;
      return;
    }
    // the step the player was on: exactly as it was left (its actions, its lines made, the signals seen)
    applied.clear(); applied.addAll(all);
    rebuild(applied.size());
    stepDone = false; taken.clear(); waitsSeen.clear(); waitsSeen.addAll(fwdWaits); line = fwdLine; made = fwdMade;
    fwd = null;
    settle();
  }
  /** Start (or start again) the try: from the start, the set-up, or where the steps left the battlefield. */
  /** Where each try's seed comes from; tests may set it to repeat a try. */
  public static Random TRY_SEEDS = new Random();
  public void startTry() {
    Lesson.Try t = lesson.tryIt;
    if (t == null) { trying = false; playOn = false; return; }
    if (!tryFixed) { tryFrom = "start".equals(t.from) || "pre".equals(t.from) ? 0 : applied.size(); tryFixed = true; }
    trySeed = TRY_SEEDS.nextLong();   // fresh dice each time the try is begun
    tries++; trySeen.clear(); turnsLeft = t.turns; taken.clear();
    rebuild(tryFrom); answerOthers();
    tryActive = game == null ? null : game.active(); tryOwnTurn = false;
    trying = !"none".equals(t.goal); playOn = false;
  }
  /** Back (Mark, 19 Dec 2026: "lesson steps should have a back button surely? Including the final step."): to the step
   *  before, set out as it began; from the try, to the last step. In the module course nothing on the battlefield is set
   *  back, so the step shows as done and Next is offered. */
  public boolean canBack() { return step > 0 && !lesson.steps.isEmpty(); }
  public void back() {
    if (!canBack()) return;
    if (game != null && (fwd == null || step >= fwdStep)) { fwd = new ArrayList<>(applied); fwdFrom = new ArrayList<>(stepFrom); fwdStep = Math.min(step, lesson.steps.size()); fwdWaits = new HashSet<>(waitsSeen); fwdLine = line; fwdMade = made; }
    step = Math.min(step, lesson.steps.size()) - 1;
    while (stepFrom.size() > step + 1) stepFrom.remove(stepFrom.size() - 1);
    trying = false; playOn = false; tryFixed = false; early.clear();
    rebuild(stepFrom.get(step)); enterStep();
    if (game == null) stepDone = true;
  }
  public void restartStep() { fwd = null; early.clear(); if (inTry()) { startTry(); return; } int from = stepFrom.get(step); rebuild(from); enterStep(); }
  public void restartLesson() { fwd = null; early.clear(); applied.clear(); step = 0; stepFrom.clear(); stepFrom.add(0); tryFrom = 0; tryFixed = false; trying = false; playOn = false; rebuild(0); if (inTry()) startTry(); else enterStep(); }

  // ---------------------------------------------------------------- the other side

  /** The other side's decisions answered by a fixed, simple policy (no computer player): pass, decline, the first choice. */
  void answerOthers() { answerOthers(false); }
  /** The next line to come is the lesson's own action: this step's next line, or the next step's first once this one's
   *  lines are made (the other side's card, orders, moves and attacks are then left for it). */
  boolean autoNext(Lesson.Step st) {
    if (line < st.lines.size()) return st.lines.get(line).auto;
    if (step + 1 < lesson.steps.size()) { Lesson.Step nx = lesson.steps.get(step + 1); return !nx.lines.isEmpty() && nx.lines.get(0).auto; }
    return false;
  }
  /** The lesson's next own action is a reply (RESPOND): the other side's reply is left for it. */
  boolean respondNext() {
    Lesson.Step st = current(); if (st == null) return false;
    Lesson.Line ln = line < st.lines.size() ? st.lines.get(line) : null;
    if (ln == null && step + 1 < lesson.steps.size() && !lesson.steps.get(step + 1).lines.isEmpty()) ln = lesson.steps.get(step + 1).lines.get(0);
    return ln != null && ln.auto && ln.alternatives.get(0).startsWith("RESPOND|");
  }
  /** keepPhase: stop at the other side's card, order, move or combat decision (a lesson action follows). */
  void answerOthers(boolean keepPhase) {
    for (int guard = 0; guard < 200 && game != null; guard++) {
      Decision d = game.decision();
      if (d != null && d.side == player && !seatAnswers() && game.phase() != Game.Phase.OVER) { try { apply(fellow(game)); } catch (RuntimeException e) { apply(new Action(Action.Type.ORDERS_DONE)); } continue; }   // team play: a fellow commander's (or the Commander in Chief's) decision
      if (d == null || d.side == null || d.side == player || game.phase() == Game.Phase.OVER) return;
      if (keepPhase && (d.kind == Decision.Kind.PLAY_CARD || d.kind == Decision.Kind.ORDER || d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT)) return;
      if (keepPhase && (d.kind == Decision.Kind.ORDER_SECTION || (d.kind == Decision.Kind.CHOOSE_CARD && d.msg != null && "prompt.rackCard".equals(d.msg.key)))) return;   // EPIC: the second card and the sections are the lesson's too
      if (keepPhase && d.kind == Decision.Kind.RESPOND && respondNext()) return;   // the lesson plays the other side's reply (First Strike, say)
      if (inTry() && d.kind == Decision.Kind.PLAY_CARD) { if (turnsLeft <= 1) return; turnsLeft--; }   // the other side's turn: the try's turn is over, unless it lasts more turns
      apply(answer(game));
    }
  }
  /** Team play: what the player's fellow commanders do when a decision falls to a seat that is not his: a card's orders
   *  given to its first units, a card or half chosen as the fixed policy would. */
  static Action fellow(Game g) {
    Decision d = g.decision();
    if (d.kind == Decision.Kind.ORDER) {
      int given = 0; for (int id : d.pieces) if (g.piece(id).ordered) given++;
      if (d.max > 0 || given < 2) for (int id : d.pieces) if (!g.piece(id).ordered && !g.piece(id).isLeader()) return new Action(Action.Type.ORDER, String.valueOf(id));
      return new Action(Action.Type.ORDERS_DONE);
    }
    if (d.kind == Decision.Kind.CHOOSE_CARD && !d.cards.isEmpty()) return new Action(Action.Type.CHOOSE_CARD, d.cards.get(0).name());
    return answer(g);
  }
  static Action answer(Game g) {
    Decision d = g.decision();
    switch (d.kind) {
      case PLAY_CARD: return new Action(Action.Type.PLAY_CARD, d.cards.get(0).name());
      case ORDER: return new Action(Action.Type.ORDERS_DONE);
      case ORDER_SECTION: return new Action(Action.Type.ORDER_SECTION, d.options.get(0));
      case MOVE: return new Action(Action.Type.MOVES_DONE);
      case COMBAT: return new Action(Action.Type.COMBAT_DONE);
      case RESPOND: case BATTLE_BACK: {
        for (String o : new String[] { "NONE", "PASS", "NO" }) if (d.options.contains(o)) return new Action(Action.Type.RESPOND, o);
        return new Action(Action.Type.RESPOND, d.options.get(0));
      }
      case LEADER_CHECK: return new Action(Action.Type.RESPOND, "LEADER_CHECK");
      case IGNORE_FLAGS: {
        int free = 0; for (String o : d.options) if (o.startsWith("NORMAL:")) free = Integer.parseInt(o.substring(7));
        return new Action(Action.Type.IGNORE_FLAGS, String.valueOf(d.options.contains("SQUARE") ? free : 0));
      }
      case RETREAT: return new Action(Action.Type.RETREAT, d.hexes.get(0).toString());
      case LEADER_RETREAT: return new Action(Action.Type.LEADER_RETREAT, d.hexes.isEmpty() ? d.options.get(0) : d.hexes.get(0).toString());
      case ADVANCE: return d.canDecline ? new Action(Action.Type.DECLINE) : new Action(Action.Type.ADVANCE, d.hexes.get(0).toString());
      case BONUS_ATTACK: return new Action(Action.Type.DECLINE);
      case CHOOSE_CARD: return new Action(Action.Type.CHOOSE_CARD, d.cards.get(0).name());
      case ASSIGN: return new Action(Action.Type.ASSIGN, d.options.get(0));
      case SELECT_PIECE: return d.canDecline || d.pieces.isEmpty() ? new Action(Action.Type.DECLINE) : new Action(Action.Type.SELECT_PIECE, String.valueOf(d.pieces.get(0)));
      case SELECT_HEX: return new Action(Action.Type.SELECT_HEX, d.hexes.get(0).toString());
      default: throw new IllegalStateException("No answer for " + d);
    }
  }

  // ---------------------------------------------------------------- goals and checks

  /** The side whose turn it was as the try began, and whether the player's own turn has come since. */
  Side tryActive; boolean tryOwnTurn;
  /** The try is over: its turn has passed to the other side, or the game ended without the goal. */
  boolean tryOver() {
    if (game == null) return false;   // the module course: a try ends only when its goal is met
    Decision d = game.decision();
    // a try that begins with the other side's attack (army-04 Iron Will, army-01, army-03) goes on while the player
    // answers it (#ccnue, Allan, 23 Dec 2026: "Not this time" came while Ignore 1 flag / Retreat in full were still
    // asked), and so does a try of several turns while the player answers the other side's card in between (practice-08:
    // Short Supply's baseline hex); a one-turn try is over once the turn has passed on after the player's own
    if (game.active() == player) tryOwnTurn = true;
    boolean otherTurnOver = tryOwnTurn ? lesson.tryIt.turns <= 1 : game.active() != tryActive;
    if (game.phase() == Game.Phase.OVER || d == null || d.side != player || game.active() != player && otherTurnOver) return true;
    // in combat with nothing left to fire at (Mark, 20 Nov 2026, Lesson 5: a flag took the target out of range, and the try
    // could neither be met nor end): over, so Try again is offered
    // (on the try's last turn: with turns still to come the player finishes combat and plays on, #205)
    if (d.kind == Decision.Kind.COMBAT && turnsLeft <= 1) { for (int id : d.pieces) if (!Combat.targets(game, game.piece(id)).isEmpty()) return false; return true; }
    return false;
  }
  public boolean goalMet() { return lesson.tryIt != null && holds(lesson.tryIt.goal); }
  /**
   * A goal or check: "none"; "played CARD [CARD...]" (the card in play is one of them); "ordered @x,y [@x,y...]" (all
   * ordered); "eliminated @x,y"; "lost @x,y N" (the piece has lost N blocks or more, or is gone); "occupy x,y" (a unit of
   * the player's); "inrange N" (N of the player's ordered units have an enemy unit within their reach to battle);
   * "banners N" (the player's); "orders N" (pieces ordered); "at @x,y HEX" (the piece is on HEX); "moved @x,y" (it left
   * its starting hex, or is gone); "square @x,y" (in square); "intact @x,y" (no block lost); "turn" (the player's turn is
   * over); "deciding KIND" (the player is asked for a decision of that kind: MOVE, COMBAT...); "not CONDITION";
   * "enemylost N" (the other side's blocks lost, all told); EPIC: "cards N" (Command cards played this turn),
   * "placed CARD SECTION" (that card played in LEFT, CENTER or RIGHT), "marched N" (units or Leaders ordered to March
   * Move); "rackfirst" (the Courier Rack card taken before the hand card); "tachand N" (the player holds N Tactician cards or fewer); "moves N" (units moved this turn); conditions joined with " and ".
   */
  public boolean holds(String cond) {
    for (String c : cond.split("\\s+and\\s+")) if (!holds1(c.trim())) return false;
    return true;
  }
  boolean holds1(String c) {
    if (c.startsWith("not ")) return !holds1(c.substring(4).trim());
    String[] w = c.split("\\s+");
    switch (w[0]) {
      case "none": return true;
      case "did": {   // an action of the player's since the try (or the step) began fits the pattern: did ATTACK|*|*|* (a Grand Battery)
        int from = trying ? tryFrom : stepFrom.isEmpty() ? 0 : stepFrom.get(Math.min(step, stepFrom.size() - 1));
        String p = resolve(w[1]);
        for (int i = Math.max(0, from); i < applied.size(); i++) if (Lesson.matches(applied.get(i).core(), p)) return true;
        return false;
      }
      case "seen": { String p = resolveWait.apply(w[1]); for (String s : trySeen) if (Lesson.signalMatches(s, p)) return true; return false; }   // the module gave that signal during the try
      default: if (game == null) return false;
    }
    switch (w[0]) {
      case "played": { Card p = game.played; if (p == null) return false; for (int i = 1; i < w.length; i++) if (p.name().equals(w[i])) return true; return false; }
      case "ordered": { for (int i = 1; i < w.length; i++) { Piece p = startPiece(w[i]); if (p == null || !p.ordered) return false; } return true; }
      case "eliminated": { Piece p = startPiece(w[1]); return p != null && (p.gone || p.hex == null); }
      case "lost": { Piece p = startPiece(w[1]); if (p == null) return false; return p.gone || p.hex == null || p.type.blocks - p.blocks >= Integer.parseInt(w[2]); }
      case "occupy": { Piece u = game.unitAt(Board.parse(w[1])); return u != null && u.side == player; }
      case "inrange": {
        int n = 0;
        for (Piece p : game.pieces()) if (p.side == player && !p.gone && p.hex != null && !p.isLeader() && p.ordered && reachesEnemy(p)) n++;
        return n >= Integer.parseInt(w[1]);
      }
      case "banners": return game.banners(player) >= Integer.parseInt(w[1]);
      case "at": { Piece p = startPiece(w[1]); return p != null && !p.gone && p.hex != null && p.hex.equals(Board.parse(w[2])); }   // at @x,y HEX
      case "moved": { Piece p = startPiece(w[1]); return p != null && (p.gone || p.hex == null || !p.hex.equals(Board.parse(w[1].replace("@L", "").replace("@", "")))); }   // left its starting hex
      case "square": { Piece p = startPiece(w[1]); return p != null && !p.gone && p.inSquare(); }
      case "intact": { Piece p = startPiece(w[1]); return p != null && !p.gone && p.hex != null && p.blocks >= p.type.blocks; }   // no block lost
      case "deciding": { Decision d = game.decision(); return d != null && d.side == player && d.kind.name().equals(w[1]); }   // the player is asked for that kind of decision
      case "turn": return game.active() != player;   // the player's turn is over
      case "enemylost": { int n = 0; for (Piece p : game.pieces()) if (p.side != player && !p.isLeader() && p.type != null) n += p.gone || p.hex == null ? p.type.blocks : Math.max(0, p.type.blocks - p.blocks); return n >= Integer.parseInt(w[1]); }   // the other side's blocks lost
      case "cards": { Card[] ep = game.epicCards(); int n = 0; if (ep != null) for (Card x : ep) if (x != null) n++; return n >= Integer.parseInt(w[1]); }   // EPIC: Command cards played this turn
      case "placed": { Card[] ep = game.epicCards(); if (ep == null) return false; for (int i = 0; i < ep.length; i++) if (ep[i] != null && ep[i].name().equals(w[1]) && w[2].equals(game.epicPlace(i))) return true; return false; }   // EPIC: placed CARD SECTION
      case "tacheld": return game.tacticianHand(player).size() >= Integer.parseInt(w[1]);   // the player holds N Tactician cards or more
      case "tachand": return game.tacticianHand(player).size() <= Integer.parseInt(w[1]);   // the player holds N Tactician cards or fewer
      case "handedout": { if (game.epicSeat == null) return false; for (String x : game.epicSeat) if (x != null && !"CIC".equals(x)) return true; return false; }   // team play: a card of this turn went to another commander
      case "visited": return game.visitedThisTurn(player);   // team play: the Commander in Chief logged his one visit this turn
      case "ready": { for (int i = game.historySize() - 1; i >= 0 && i >= game.historySize() - 40; i--) { String h = game.encodedHistory().get(i); if (h.startsWith("SETTING|" + player.name() + "|READY|")) return true; if (h.startsWith("PLAY_CARD")) break; } return false; }   // a commander reported "Finished" this turn
      case "rackfirst": return game.epicRackFirst != null || game.epicRackWasFirst;   // EPIC: this turn's Courier Rack card was taken before the hand card
      case "moves": { int n = 0; for (Piece p : game.pieces()) if (p.side == player && !p.gone && !p.isLeader() && p.moved > 0) n++; return n >= Integer.parseInt(w[1]); }   // units that have moved this turn
      case "marched": { int n = 0; for (Piece p : game.pieces()) if (p.side == player && !p.gone && p.march) n++; return n >= Integer.parseInt(w[1]); }   // EPIC: units ordered to March Move
      case "orders": { int n = 0; for (Piece p : game.pieces()) if (p.side == player && !p.gone && p.ordered) n++; return n >= Integer.parseInt(w[1]); }
      default: throw new IllegalArgumentException("unknown condition: " + c);
    }
  }
  /** It could battle an enemy now: as the game itself decides (range, line of sight, a move that stops it battling;
   *  Mark, 18 Nov 2026: Lesson 4's try asked the Foot Artillery to fire through its own infantry). */
  boolean reachesEnemy(Piece p) { return !Combat.targets(game, p).isEmpty(); }

  // ---------------------------------------------------------------- tests: playing a lesson through

  /** EPIC: the sections a card is played in, given with it as the module plays it (two or more), else none. */
  List<Board.Flank> sections(Card c) { List<Board.Flank> l = game.epicSectionChoices(c); return l.size() >= 2 ? l : Collections.<Board.Flank>emptyList(); }
  /** The player's possible actions now (for the tests, which play each step through with the first that fits). */
  public List<Action> candidates() {
    List<Action> l = new ArrayList<>(); Decision d = game.decision(); if (d == null) return l;
    switch (d.kind) {
      case PLAY_CARD:
        for (Card c : d.cards) { l.add(new Action(Action.Type.PLAY_CARD, c.name())); for (Board.Flank f : sections(c)) l.add(new Action(Action.Type.PLAY_CARD, c.name(), "SEC:" + f.name())); }
        for (Card c : new LinkedHashSet<>(game.rackFirstChoices())) {   // EPIC: the Courier Rack card first, its section with it
          List<Board.Flank> fs = sections(c);
          if (fs.isEmpty()) l.add(new Action(Action.Type.PLAY_CARD, c.name(), "RACK"));
          for (Board.Flank f : fs) l.add(new Action(Action.Type.PLAY_CARD, c.name(), "RACK", "SEC:" + f.name()));
        }
        break;
      case ORDER: for (int id : d.pieces) l.add(new Action(game.piece(id).ordered ? Action.Type.UNORDER : Action.Type.ORDER, String.valueOf(id))); l.add(new Action(Action.Type.ORDERS_DONE)); break;
      case MOVE: for (int id : d.pieces) for (Board.Hex h : game.reachable(game.piece(id)).keySet()) l.add(new Action(Action.Type.MOVE, String.valueOf(id), h.toString()));
        for (Piece p : game.pieces()) if (!p.gone && p.hex != null && p.side == d.side && p.inSquare() && p.ordered && p.moved == 0 && !p.moveDone && game.mayLeaveSquare(p)) l.add(new Action(Action.Type.MOVE, String.valueOf(p.id), "unsquare"));   // a click on an ordered unit in square: out of square
        for (String o : game.tacDuringMove(player)) l.add(new Action(Action.Type.RESPOND, o)); l.add(new Action(Action.Type.MOVES_DONE)); break;   // (a Tactician card on an ordered unit, played while moving)
      case COMBAT:
        for (int id : d.pieces) for (Board.Hex h : Combat.targets(game, game.piece(id))) {
          l.add(new Action(Action.Type.ATTACK, String.valueOf(id), h.toString()));
          List<Integer> cac = Board.distance(game.piece(id).hex, h) == 1 ? Combat.combinedArmsCandidates(game, game.piece(id), h) : Collections.emptyList();
          for (int c : cac) l.add(new Action(Action.Type.ATTACK, String.valueOf(id), h.toString(), String.valueOf(c)));   // Combined Arms
          if (cac.isEmpty() && Board.distance(game.piece(id).hex, h) > 1)   // a Grand Battery: each battery that may join, one at a time
            for (int c : Combat.grandBatteryCandidates(game, game.piece(id), h))
              if (Combat.validGrandBattery(game, game.piece(id), h, Collections.singletonList(c))) l.add(new Action(Action.Type.ATTACK, String.valueOf(id), h.toString(), String.valueOf(c)));
        }
        l.add(new Action(Action.Type.COMBAT_DONE)); break;
      case RESPOND: case BATTLE_BACK: for (String o : d.options) l.add(new Action(Action.Type.RESPOND, o)); break;
      case IGNORE_FLAGS: for (int i = 0; i <= d.max; i++) l.add(new Action(Action.Type.IGNORE_FLAGS, String.valueOf(i))); for (Board.Hex h : d.hexes) l.add(new Action(Action.Type.RETREAT, h.toString())); break;
      case RETREAT: for (Board.Hex h : d.hexes) l.add(new Action(Action.Type.RETREAT, h.toString())); break;
      case ADVANCE: for (Board.Hex h : d.hexes) l.add(new Action(Action.Type.ADVANCE, h.toString())); if (d.canDecline) l.add(new Action(Action.Type.DECLINE)); break;
      case BONUS_ATTACK: for (Board.Hex h : d.hexes) l.add(new Action(Action.Type.BONUS_ATTACK, h.toString())); l.add(new Action(Action.Type.DECLINE)); break;
      case CHOOSE_CARD: for (Card c : d.cards) { List<Board.Flank> fs = d.msg != null && "prompt.rackCard".equals(d.msg.key) ? sections(c) : Collections.<Board.Flank>emptyList(); if (fs.isEmpty()) l.add(new Action(Action.Type.CHOOSE_CARD, c.name())); for (Board.Flank f : fs) l.add(new Action(Action.Type.CHOOSE_CARD, c.name(), "SEC:" + f.name())); } break;
      case SELECT_PIECE: for (int id : d.pieces) l.add(new Action(Action.Type.SELECT_PIECE, String.valueOf(id))); if (d.canDecline) l.add(new Action(Action.Type.DECLINE)); break;
      case SELECT_HEX: for (Board.Hex h : d.hexes) l.add(new Action(Action.Type.SELECT_HEX, h.toString())); break;
      case ORDER_SECTION: for (String o : d.options) l.add(new Action(Action.Type.ORDER_SECTION, o)); break;
      case ASSIGN: for (String o : d.options) l.add(new Action(Action.Type.ASSIGN, o)); break;
      default: l.add(answer(game));
    }
    // team play: the Commander in Chief's one visit a turn (Commander's Guide), while he chooses or hands out the cards
    if ("CIC".equals(seat()) && game.players() > 2 && d.side == game.active() && !game.visitedThisTurn(d.side) && !game.option(Game.HISTORICAL_COMMAND)
        && (d.kind == Decision.Kind.PLAY_CARD || d.kind == Decision.Kind.CHOOSE_CARD || d.kind == Decision.Kind.ASSIGN))
      for (String x : game.visitSeats()) l.add(new Action(Action.Type.SETTING, d.side.name(), "VISIT", x));
    // team play: a commander below the Commander in Chief acts with his own units and reports "Finished"; the CIC ends the phase
    if (!"CIC".equals(seat()) && game.players() >= 4 && (d.kind == Decision.Kind.MOVE || d.kind == Decision.Kind.COMBAT)) {
      l.removeIf(a -> a.type == Action.Type.MOVES_DONE || a.type == Action.Type.COMBAT_DONE
          || ((a.type == Action.Type.MOVE || a.type == Action.Type.ATTACK) && !seatActs(game.piece(Integer.parseInt(a.arg(0))))));
      l.add(new Action(Action.Type.SETTING, player.name(), "READY", seat()));
    }
    return l;
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.lessons.Lesson;
import java.nio.file.*;
import java.util.*;

/**
 * The tutorial lessons (engine/src/ccnue/lessons): each one played through its steps with the first action that fits
 * each "do", its checks held (that is how the seed is chosen), its Try it yourself shown to be achievable, and its
 * battlefield shown not to be one of the library's scenarios (Guest Module rules: lessons are never full scenarios).
 *   java -cp <classes> ccnue.engine.LessonTest [lessons dir] [--seeds N]   (--seeds: find seeds whose checks hold)
 */
public final class LessonTest {
  static final EnumSet<Decision.Kind> MID = EnumSet.of(Decision.Kind.RETREAT, Decision.Kind.LEADER_RETREAT, Decision.Kind.ADVANCE, Decision.Kind.BONUS_ATTACK, Decision.Kind.IGNORE_FLAGS, Decision.Kind.BATTLE_BACK, Decision.Kind.RESPOND, Decision.Kind.LEADER_CHECK, Decision.Kind.SELECT_HEX, Decision.Kind.SELECT_PIECE, Decision.Kind.CHOOSE_CARD);
  static int fails;
  static void check(boolean ok, String what) { if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  public static void main(String[] a) throws Exception {
    // an attack with Combined Arms artillery added still fits the step's attack (Mark, 13 Nov 2026)
    check(Lesson.matches("BONUS_ATTACK|8,3|5", "BONUS_ATTACK|8,3") && Lesson.matches("ATTACK|2|6,5|5|7", "ATTACK|2|*") && !Lesson.matches("ATTACK|2|6,4|5", "ATTACK|2|6,5") && !Lesson.matches("ADVANCE|8,4|x", "ADVANCE|8,4"), "matching: Combined Arms artillery may join a step's attack");
    Path dir = Paths.get(a.length > 0 && !a[0].startsWith("--") ? a[0] : "engine/src/ccnue/lessons");
    int seeds = 0; for (int i = 0; i < a.length; i++) if (a[i].equals("--seeds")) seeds = Integer.parseInt(a[i + 1]);
    Set<String> library = new HashSet<>(); for (String t : Scenario.builtIn()) library.add(units(Scenario.parse(t)));
    List<String> ids = new ArrayList<>(); for (String l : Files.readAllLines(dir.resolve("index.txt"))) if (!l.trim().isEmpty() && !l.startsWith("#")) ids.add(l.trim());
    // the module course's words: every "key:" a lesson points at or waits for is one of the module's strings
    Properties en = new Properties();
    Path props = dir.resolve("../i18n/ccnue_en.properties");
    if (Files.exists(props)) try (java.io.Reader rd = Files.newBufferedReader(props, java.nio.charset.StandardCharsets.UTF_8)) { en.load(rd); }
    check(Lesson.signalMatches("click:Display…", "click:display") && Lesson.signalMatches("click:Done ordering (2 ordered)", "click:Done ordering (*") && !Lesson.signalMatches("click:More…", "click:Display"), "signals: matched by their words");
    for (String id : ids) {
      Lesson l = Lesson.parse(new String(Files.readAllBytes(dir.resolve(id + ".txt")), "UTF-8"));
      check(l.id.equals(id), id + ": its id");
      // its translations (<id>_<lang>.txt, Mark, 22 Dec 2026): the same lesson, only its words changed
      for (String lang : Text.LANGUAGES) {
        Path tp = dir.resolve(id + "_" + lang + ".txt"); if (!Files.exists(tp)) continue;
        String en0 = new String(Files.readAllBytes(dir.resolve(id + ".txt")), "UTF-8"), tr = new String(Files.readAllBytes(tp), "UTF-8");
        java.util.function.Function<String, String> keep = LessonGame.override; String lang0 = LessonGame.language;
        LessonGame.override = n -> n.endsWith("/" + id + "_" + lang + ".txt") ? tr : null; LessonGame.language = lang;
        Lesson x; try { x = Lesson.parse(LessonGame.localized(id, en0)); } finally { LessonGame.override = keep; LessonGame.language = lang0; }
        boolean same = x.id.equals(l.id) && x.steps.size() == l.steps.size() && (x.tryIt == null) == (l.tryIt == null) && !x.title.equals(l.title);
        for (int i = 0; same && i < l.steps.size(); i++) { Lesson.Step p = l.steps.get(i), q = x.steps.get(i); same = p.lines.size() == q.lines.size() && p.waits.equals(q.waits) && Objects.equals(p.point, q.point) && Objects.equals(p.open, q.open) && p.free.size() == q.free.size(); }
        check(same, id + " (" + lang + "): the translation keeps the lesson's steps and translates it");
      }
      if (!l.inModule()) check(!library.contains(units(Scenario.parse(l.scenario))), id + ": not a library scenario");
      if (!en.isEmpty()) {
        StringBuilder refs = new StringBuilder();
        for (Lesson.Step st : l.steps) { refs.append(' ').append(st.point); for (List<String> w : st.waits) for (String p : w) refs.append(' ').append(p); }
        if (l.tryIt != null) refs.append(' ').append(l.tryIt.point).append(' ').append(l.tryIt.goal);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("key:((?:ui|start|setup)\\.[A-Za-z0-9_.]+)").matcher(refs);
        List<String> missing = new ArrayList<>(); while (m.find()) if (!en.containsKey(m.group(1))) missing.add(m.group(1));
        check(missing.isEmpty(), id + ": its anchors and signals name the module's strings" + (missing.isEmpty() ? "" : " — missing " + missing));
      }
      if (seeds > 0) {
        List<Long> good = new ArrayList<>(); long keep = l.seed;
        for (long s = 1; s <= seeds && good.size() < 8; s++) { l.seed = s; try { if (play(l, false) == null) good.add(s); } catch (RuntimeException e) { } }
        l.seed = keep; System.out.println("     " + id + ": seeds whose checks hold: " + good);
      }
      if (l.steps.size() >= 2 && new LessonGame(l).canNext()) {   // Back on every step after the first and from the try (Mark, 19 Dec 2026)
        LessonGame b = new LessonGame(l);
        int at0 = b.game == null ? 0 : b.game.historySize();
        boolean first = !b.canBack(); b.next(); boolean second = b.canBack(); b.back();
        boolean backed = b.step == 0 && (b.game == null ? b.stepDone : b.game.historySize() == at0);
        boolean fromTry = true;
        if (b.game == null) {   // the module course: every step can be passed, so on to the try and back
          while (!b.inTry()) b.next();
          fromTry = b.canBack(); b.back(); fromTry &= b.step == l.steps.size() - 1 && !b.trying && b.canNext();
        }
        check(first && second && backed && fromTry, id + ": Back from a step" + (b.game == null ? " and from the try" : ""));
      }
      String why = play(l, true);
      check(why == null, id + ": steps played through" + (why == null ? "" : " — " + why));
    }
    // vassal-module-issues #151 (0.1.485): a move on "Moving your units"' first step, one to read, was refused and the unit
    // jumped back; it now takes the player on to the practice step, as a tentative move's signal does
    if (ids.contains("module-05b")) {
      Lesson l = Lesson.parse(new String(Files.readAllBytes(dir.resolve("module-05b.txt")), "UTF-8"));
      LessonGame m = new LessonGame(l);
      boolean leads = m.step == 0 && l.steps.get(0).isRead() && m.leadsIntoPractice();
      Piece li = m.game.unitAt(Board.parse("5,8"));
      Action mv = new Action(Action.Type.MOVE, String.valueOf(li.id), "5,7");
      boolean would = m.wouldAccept(mv);
      LessonGame.Result r = m.act(mv);
      check(leads && would && r != LessonGame.Result.REFUSED && m.step == 1 && m.game.unitAt(Board.parse("5,7")) == li, "module-05b: a move on the first step goes on to the practice (#151)");
      LessonGame s2 = new LessonGame(l);
      LessonGame.Result rs = s2.signal("move.shown");
      check(rs == LessonGame.Result.STEP_DONE && s2.step == 1, "module-05b: a unit shown on its new hex on the first step goes on to the practice (#151)");
      LessonGame s3 = new LessonGame(l);
      check(s3.signal("map.fit") == LessonGame.Result.REFUSED && s3.step == 0, "module-05b: what the practice does not wait for leaves the first step as it is");
    }
    // done early counts (#ccnue, 23 Dec 2026): Community rules opened before the battle was chosen still counts once the
    // next step asks for it; going back or restarting the step forgets it
    if (ids.contains("var-suv")) {
      Lesson l = Lesson.parse(new String(Files.readAllBytes(dir.resolve("var-suv.txt")), "UTF-8"));
      LessonGame e = new LessonGame(l);
      LessonGame.Result r1 = e.signal("browser.community"), r2 = e.signal("browser.select");
      boolean d0 = e.stepDone; e.next();
      check(r1 == LessonGame.Result.REFUSED && r2 == LessonGame.Result.STEP_DONE && d0 && e.step == 1 && e.stepDone && e.canNext(), "var-suv: Community rules opened early counts on the step that asks for it");
      e.restartStep();
      check(!e.stepDone, "var-suv: restarting the step forgets what was done early");
      LessonGame f = new LessonGame(l); f.signal("browser.select"); f.next();
      check(!f.stepDone, "var-suv: nothing done early, the step still waits");
    }
    // a try that begins with the other side's attack goes on while the player answers it (#ccnue, Allan, 23 Dec 2026:
    // Iron Will's try said "Not this time" while Ignore 1 flag / Retreat in full were still asked); and Try again works
    for (String id : new String[] { "army-01", "army-03", "army-04" }) {
      if (!ids.contains(id)) continue;
      Lesson l = Lesson.parse(new String(Files.readAllBytes(dir.resolve(id + ".txt")), "UTF-8"));
      LessonGame g = new LessonGame(l);
      for (int guard = 0; !g.inTry() && guard < 200; guard++) {
        if (g.canNext()) { g.next(); continue; }
        Lesson.Step st = g.current();
        if (g.line >= st.lines.size()) { for (String sv : st.solve) g.act(Action.decode(g.resolve(sv))); continue; }
        Action pick = null;
        for (Action c : g.candidates()) { for (String pt : st.lines.get(g.line).alternatives) if (Lesson.matches(c.core(), g.resolve(pt))) { pick = c; break; } if (pick != null) break; }
        if (pick == null) break;
        g.act(pick);
      }
      int early = 0, played = 0;
      for (int s = 0; s < 20 && g.inTry(); s++) {
        LessonGame.TRY_SEEDS = new Random(s); g.startTry();
        if (g.game.active() == g.player) continue;
        played++; Random r = new Random(s);
        for (int k = 0; k < 200 && g.trying; k++) {
          List<Action> cs = g.candidates(); if (cs.isEmpty()) break;
          if (g.act(cs.get(r.nextInt(cs.size()))) != LessonGame.Result.TRY_OVER) continue;
          Decision d = g.game.decision();
          boolean noTarget = d != null && d.kind == Decision.Kind.COMBAT && d.pieces.stream().allMatch(pid -> Combat.targets(g.game, g.game.piece(pid)).isEmpty());
          if (g.game.phase() != Game.Phase.OVER && d != null && d.side == g.player && g.game.active() != g.player && !noTarget) early++;
          break;
        }
      }
      check(played > 0 && early == 0, id + ": the try, begun on the other side's turn, is not judged while the player still answers it (" + played + " tries)");
    }
    // #152 (0.1.485): a scripted step done, the next step's action taken before Next (the battle back's Continue in
    // "Battles, dice and retreats") moves the lesson on to that step and is taken, in every lesson where it can happen
    int early = 0; List<String> refusedEarly = new ArrayList<>();
    for (String id : ids) {
      Lesson l = Lesson.parse(new String(Files.readAllBytes(dir.resolve(id + ".txt")), "UTF-8"));
      LessonGame lg = new LessonGame(l); if (lg.game == null) continue;
      for (int si = 0; si + 1 < l.steps.size(); si++) {
        Lesson.Step st = l.steps.get(si), nx = l.steps.get(si + 1);
        int guard = 0;
        while (!lg.canNext() && guard++ < 50 && lg.line < st.lines.size()) {
          Lesson.Line ln = st.lines.get(lg.line); Action pick = null;
          for (Action c : lg.candidates()) { for (String p : ln.alternatives) if (Lesson.matches(c.core(), lg.resolve(p))) { pick = c; break; } if (pick != null) break; }
          if (pick == null || lg.act(pick) == LessonGame.Result.REFUSED) break;
        }
        if (!lg.canNext() || st.isFree() || nx.lines.isEmpty() || nx.lines.get(0).auto) { if (lg.canNext()) lg.next(); else break; continue; }
        Action pick = null;
        for (Action c : lg.candidates()) { for (String p : nx.lines.get(0).alternatives) if (Lesson.matches(c.core(), lg.resolve(p))) { pick = c; break; } if (pick != null) break; }
        if (pick == null) { lg.next(); continue; }
        LessonGame.Result r = lg.act(pick);
        if (r == LessonGame.Result.REFUSED || lg.step != si + 1) refusedEarly.add(id + " step " + (si + 2));
        else early++;
        break;   // one per lesson: the rest of the lesson goes on from the next step
      }
    }
    check(refusedEarly.isEmpty() && early > 5, "#152: the next step's action before Next moves the lesson on (" + early + " lessons)" + (refusedEarly.isEmpty() ? "" : " — refused " + refusedEarly));
    // #199 (0.1.519, Marc, gb-01 step 6): a practice step done, the next step's action taken before Next (a unit moved
    // once the orders were given) moves the lesson on to that step and is taken; it was refused and the unit jumped back
    int earlyFree = 0; List<String> refusedFree = new ArrayList<>();
    for (String id : ids) {
      Lesson l = Lesson.parse(new String(Files.readAllBytes(dir.resolve(id + ".txt")), "UTF-8"));
      LessonGame lg = new LessonGame(l); if (lg.game == null) continue;
      steps:
      for (int si = 0; si + 1 < l.steps.size(); si++) {
        Lesson.Step st = l.steps.get(si), nx = l.steps.get(si + 1);
        int guard = 0, solved = 0;
        while (!lg.canNext() && guard++ < 50) {
          if (lg.line >= st.lines.size() && st.isFree()) { if (solved++ > 0) break steps; for (String sv : st.solve) if (lg.act(Action.decode(lg.resolve(sv))) == LessonGame.Result.REFUSED) break steps; continue; }
          if (lg.line >= st.lines.size()) break steps;
          Lesson.Line ln = st.lines.get(lg.line); Action pick = null;
          for (Action c : lg.candidates()) { for (String p : ln.alternatives) if (Lesson.matches(c.core(), lg.resolve(p))) { pick = c; break; } if (pick != null) break; }
          if (pick == null || lg.act(pick) == LessonGame.Result.REFUSED) break steps;
        }
        if (!lg.canNext()) break;
        if (!st.isFree()) { lg.next(); continue; }
        // the next step's first action, one this practice step does not take itself
        List<String> want = new ArrayList<>();
        if (!nx.lines.isEmpty()) { if (!nx.lines.get(0).auto) want.addAll(nx.lines.get(0).alternatives); }
        else for (Lesson.Free f : nx.free) if (f.when.isEmpty()) want.addAll(f.alternatives);
        Action pick = null;
        for (Action c : lg.candidates()) {
          if (lg.wouldAccept(c) && lg.step == si && takenHere(lg, st, c)) continue;
          for (String p : want) if (Lesson.matches(c.core(), lg.resolve(p))) { pick = c; break; }
          if (pick != null) break;
        }
        if (pick == null) { lg.next(); continue; }
        LessonGame.Result r = lg.act(pick);
        if (r == LessonGame.Result.REFUSED || lg.step != si + 1) refusedFree.add(id + " step " + (si + 2) + " (" + pick.core() + ")");
        else earlyFree++;
        break;
      }
    }
    check(refusedFree.isEmpty() && earlyFree > 0, "#199: a practice step done, the next step's action before Next moves the lesson on (" + earlyFree + " lessons)" + (refusedFree.isEmpty() ? "" : " — refused " + refusedFree));
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    if (fails > 0) System.exit(1);
  }
  static boolean takenHere(LessonGame lg, Lesson.Step st, Action c) {
    for (Lesson.Free f : st.free) for (String p : f.alternatives) if (Lesson.matches(c.core(), lg.resolve(p))) return true;
    return false;
  }
  static String units(Scenario s) { List<String> u = new ArrayList<>(); for (String[] x : s.units) u.add(String.join(" ", x)); Collections.sort(u); return s.cols + "x" + s.rows + u; }
  /** null when the lesson plays through, else what went wrong. */
  static String play(Lesson l, boolean tryToo) {
    LessonGame lg = new LessonGame(l);
    for (int si = 0; si < l.steps.size(); si++) {
      Lesson.Step st = l.steps.get(si);
      // Back, then Next (#192): Next goes forward to this step again, the battlefield as it was
      if (si > 0 && lg.game != null) {
        int h = lg.game.historySize(); lg.back();
        if (!lg.canNext()) return "step " + (si + 1) + ": no Next after Back";
        lg.next();
        if (lg.step != si || lg.game.historySize() != h) return "step " + (si + 1) + ": Next after Back did not come back (step " + (lg.step + 1) + ", " + lg.game.historySize() + " of " + h + " actions)";
      }
      int guard = 0, solved = 0;   // (a step may make its do: lines first, then practise)
      while (!lg.canNext()) {
        if (++guard > 50) return "step " + (si + 1) + " never done (decision " + (lg.game == null ? "none" : lg.game.decision()) + ")";
        if (lg.line >= st.lines.size() && st.isFree() && !lg.holds(st.until)) {   // a practice step: its way through
          if (++solved > 1) return "step " + (si + 1) + ": its solve lines do not reach \"" + st.until + "\" (decision " + lg.game.decision() + ")";
          for (String sv : st.solve) { Action sa = Action.decode(lg.resolve(sv)); try { if (lg.act(sa) == LessonGame.Result.REFUSED) return "step " + (si + 1) + ": refused " + sv; } catch (RuntimeException e) { return "step " + (si + 1) + ": " + sv + " fails (" + e.getMessage() + ", decision " + lg.game.decision() + ")"; } }
          // and Back takes each of its actions back, one at a time, to where the step began
          int n = st.solve.size(), h0 = lg.game.historySize();
          if (n > 0 && lg.canUndo()) {
            List<Action> again = new ArrayList<>(); int undone = 0;
            while (lg.canUndo()) { lg.undo(); undone++; }
            if (undone != n) return "step " + (si + 1) + ": " + undone + " of " + n + " actions taken back";
            for (String sv : st.solve) if (lg.act(Action.decode(lg.resolve(sv))) == LessonGame.Result.REFUSED) return "step " + (si + 1) + ": refused after Back " + sv;
            if (lg.game.historySize() != h0) return "step " + (si + 1) + ": not the same after Back";
          }
          continue;
        }
        if (lg.line >= st.lines.size()) {   // its actions made: the module's signals it waits for, as the UI would give them
          boolean any = false;
          for (int i = 0; i < st.waits.size(); i++) if (!lg.waitsSeen.contains(i)) { String p = st.waits.get(i).get(0); if (lg.signal(p.endsWith("*") ? p.substring(0, p.length() - 1) + "x" : p) != LessonGame.Result.REFUSED) any = true; }
          if (!any) return "step " + (si + 1) + ": its waits are never seen";
          continue;
        }
        Lesson.Line ln = st.lines.get(lg.line);
        Action pick = null;
        for (Action c : lg.candidates()) { for (String p : ln.alternatives) if (Lesson.matches(c.core(), lg.resolve(p))) { pick = c; break; } if (pick != null) break; }
        if (pick == null) return "step " + (si + 1) + ": no action fits " + ln.alternatives + " (decision " + lg.game.decision() + ")";
        LessonGame.Result r = lg.act(pick);
        if (r == LessonGame.Result.REFUSED) return "step " + (si + 1) + ": refused " + pick.core();
      }
      for (String c : st.checks) if (!lg.holds(c)) return "step " + (si + 1) + ": check failed: " + c;
      if (lg.game != null && si > 0 && st.lines.isEmpty() && st.isFree()) {   // a practice step done: Back, then Next, and it is done as it was left
        int h = lg.game.historySize(); lg.back(); lg.next();
        if (lg.step != si || lg.game.historySize() != h || !lg.canNext()) return "step " + (si + 1) + ": Back then Next did not bring the step back as it was left (step " + (lg.step + 1) + ", " + lg.game.historySize() + " of " + h + ", next " + lg.canNext() + ", decision " + lg.game.decision() + ")";
      }
      if (lg.game == null) { lg.next(); continue; }
      // a step ending mid-action (a retreat or advance to click, say) must be followed by a step that asks for it, or
      // the player is stuck: his click is refused (Mark, 13 Nov 2026: Retire and Reform's retreat in lesson 13)
      Decision d = lg.game.decision();
      if (d != null && d.side == lg.player && MID.contains(d.kind)) {
        Lesson.Step nx = si + 1 < l.steps.size() ? l.steps.get(si + 1) : null;
        boolean asked = false;
        if (nx != null && !nx.lines.isEmpty() && !nx.lines.get(0).auto)
          for (Action c : lg.candidates()) for (String p : nx.lines.get(0).alternatives) if (Lesson.matches(c.core(), lg.resolve(p))) asked = true;
        if (!asked) return "step " + (si + 1) + " ends with the player's " + d.kind + " to make, and no step asks for it";
      }
      lg.next();
    }
    if (!tryToo || l.tryIt == null || l.tryIt.goal.equals("none")) return null;
    if (lg.game == null) {   // the module course: its goal is signals seen
      lg.startTry(); if (lg.goalMet()) return "the try's goal holds before anything is done";
      LessonGame.Result res = LessonGame.Result.REFUSED;
      for (String c : l.tryIt.goal.split("\\s+and\\s+")) { String[] w = c.trim().split("\\s+"); if (!w[0].equals("seen")) return "a module try's goal may only be signals seen: " + c; res = lg.signal(w[1].endsWith("*") ? w[1].substring(0, w[1].length() - 1) + "x" : w[1]); }
      return res == LessonGame.Result.TRY_SUCCESS ? null : "its signals do not meet the goal";
    }
    if (!l.tryIt.solve.isEmpty()) {   // a way to the goal written in the lesson ("solve:" lines): played as written
      LessonGame.TRY_SEEDS = new Random(1); lg.startTry();
      LessonGame.Result res = null;
      for (String sv : l.tryIt.solve) { try { res = lg.act(Action.decode(lg.resolve(sv))); } catch (IllegalArgumentException e) { return "its solve line is refused: " + sv + " (" + e.getMessage() + ")"; } if (res == LessonGame.Result.REFUSED) return "its solve line is refused: " + sv; }
      return res == LessonGame.Result.TRY_SUCCESS ? null : "its solve lines do not meet the goal";
    }
    Random r = new Random(1);
    LessonGame.TRY_SEEDS = new Random(1);   // each try rolls fresh dice: the same fresh dice on every run of the test
    for (int attempt = 0; attempt < 400; attempt++) {
      lg.startTry();
      if (lg.goalMet()) return "the try's goal holds before anything is done";
      for (int k = 0; k < 80; k++) {
        List<Action> cs = lg.candidates(); if (cs.isEmpty()) break;
        // prefer doing something over ending a phase
        List<Action> doing = new ArrayList<>(); for (Action c : cs) if (!c.core().endsWith("_DONE")) doing.add(c);
        List<Action> attacks = new ArrayList<>(); for (Action c : cs) if (c.type == Action.Type.ATTACK || c.type == Action.Type.BONUS_ATTACK) attacks.add(c);
        Action pick = !attacks.isEmpty() && r.nextInt(3) > 0 ? attacks.get(r.nextInt(attacks.size()))   // a battle on offer is usually taken
          : !doing.isEmpty() && r.nextInt(6) > 0 ? doing.get(r.nextInt(doing.size())) : cs.get(r.nextInt(cs.size()));
        LessonGame.Result res;
        try { res = lg.act(pick); } catch (IllegalArgumentException e) { continue; }
        if (res == LessonGame.Result.TRY_SUCCESS) { System.out.println("     " + l.id + ": try achieved on attempt " + (attempt + 1)); return null; }
        if (res == LessonGame.Result.TRY_OVER) break;
      }
    }
    return "the try's goal was never reached in 400 random attempts";
  }
}

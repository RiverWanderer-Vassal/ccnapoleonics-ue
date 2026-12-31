// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccue.engine.Side;
import java.lang.reflect.*;
import java.util.*;

/**
 * Every field of a copied game equals the original's, by reflection (an independent review, 6 Nov 2026: GameCopy lists
 * some 80 fields by hand, and a forgotten one would only show in a rare scenario; GameCopyTest checks that a copy
 * plays on identically, which needs the forgotten field to matter in the games it plays). Fields that are a record of
 * the game rather than its state (history, log, rolls...) and the copy's own randomness are listed as skipped; any
 * other difference fails, and a new field added to Game is checked from the day it appears.
 * Run: java -cp <classes> ccnue.engine.GameCopyFieldTest (ALL OK).
 */
public final class GameCopyFieldTest {
  /** Not game state: the record (history, log, rolls), the procedures (none when copyable), the Random and listeners. */
  static final Set<String> SKIP = new HashSet<>(Arrays.asList("history", "log", "logMsgs", "logMark", "logStep", "stepActor", "stepPos", "chainHeads", "snap", "snapAt", "snapLast", "serviceBase", "rolls", "procs", "rng", "logListener",
      "turnRollStart", "battleRollStart",   // places in the dice record (rolls), which the copy does not carry
      "board.features",                     // a cache the board fills on first use from the scenario
      "routes"));                           // the way each unit went this turn, for the board to draw (trails, arrows): a record of the moves, which a look-ahead copy does not carry
  static final Map<String, Integer> diffs = new TreeMap<>();

  public static void main(String[] a) {
    String[] codes = { "B001", "B003", "R203", "A302", "EPIC01", "GB01", "GX02", "EPIC21" };
    int copies = 0;
    for (String code : codes) {
      Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario q = Scenario.parse(t); if (q.code.equals(code)) sc = q; }
      if (sc == null) { System.out.println("no scenario " + code); continue; }
      for (int game = 0; game < 2; game++) {
        Game g = new Game(sc, new Random(31L * game + code.hashCode()));
        Set<String> opts = new LinkedHashSet<>(Arrays.asList("DECK:GMT90")); if (code.equals("EPIC21")) opts.add("IT6");
        try { g.start(opts); } catch (RuntimeException e) { System.out.println("cannot start " + code + ": " + e); continue; }
        Random r = new Random(7 + game); int steps = 0;
        while (g.phase() != Game.Phase.OVER && steps < 4000) {
          if (steps % 7 == 0 && GameCopy.copyable(g)) { Game c = GameCopy.copy(g, new Random(1)); compare("", g, c, Game.class, new IdentityHashMap<>()); copies++; }
          try { g.apply(RandomPlayer.choose(g, r)); steps++; } catch (RuntimeException e) { steps++; }
        }
      }
    }
    System.out.println("copies compared: " + copies);
    for (Map.Entry<String, Integer> e : diffs.entrySet()) System.out.println("FAIL  " + e.getKey() + " differs in " + e.getValue() + " copies");
    System.out.println(diffs.isEmpty() && copies > 0 ? "ALL OK" : diffs.size() + " FIELDS DIFFER");
    if (!diffs.isEmpty() || copies == 0) System.exit(1);
  }

  static void compare(String path, Object x, Object y, Class<?> type, IdentityHashMap<Object, Object> seen) {
    for (Class<?> k = type; k != null && k != Object.class; k = k.getSuperclass()) {
      for (Field f : k.getDeclaredFields()) {
        if (Modifier.isStatic(f.getModifiers()) || f.isSynthetic() || SKIP.contains(path + f.getName())) continue;
        f.setAccessible(true);
        try {
          Object vx = f.get(x), vy = f.get(y);
          if (!deepEq(vx, vy, seen, 0)) {
            if (vx != null && vy != null && vx.getClass() == vy.getClass() && vx.getClass().getName().startsWith("ccnue.") && !vx.getClass().isEnum() && path.split("\\.").length < 3) compare(path + f.getName() + ".", vx, vy, vx.getClass(), new IdentityHashMap<>());
            else diffs.merge(path + f.getName(), 1, Integer::sum);
          }
        } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
      }
    }
  }

  /** Values equal: by equals for values, element by element for collections, maps and arrays, field by field for the engine's own objects. */
  static boolean deepEq(Object x, Object y, IdentityHashMap<Object, Object> seen, int depth) {
    if (x == y) return true;
    if (x == null || y == null) return false;
    if (x.getClass() != y.getClass()) return false;
    if (depth > 12) return true;
    Class<?> c = x.getClass();
    if (c.isPrimitive() || x instanceof Number || x instanceof String || x instanceof Boolean || x instanceof Character || c.isEnum() || x instanceof Board.Hex) return x.equals(y);
    if (c.isArray()) {
      int n = Array.getLength(x); if (n != Array.getLength(y)) return false;
      for (int i = 0; i < n; i++) if (!deepEq(Array.get(x, i), Array.get(y, i), seen, depth + 1)) return false;
      return true;
    }
    if (x instanceof List) { List<?> a = (List<?>) x, b = (List<?>) y; if (a.size() != b.size()) return false; for (int i = 0; i < a.size(); i++) if (!deepEq(a.get(i), b.get(i), seen, depth + 1)) return false; return true; }
    if (x instanceof Set) { Set<?> a = (Set<?>) x, b = (Set<?>) y; return a.size() == b.size() && a.equals(b); }
    if (x instanceof Map) {
      Map<?, ?> a = (Map<?, ?>) x, b = (Map<?, ?>) y; if (a.size() != b.size() || !a.keySet().equals(b.keySet())) return false;
      for (Object key : a.keySet()) if (!deepEq(a.get(key), b.get(key), seen, depth + 1)) return false;
      return true;
    }
    if (c == Scenario.class) return false;   // shared on purpose; a different instance would be a fault
    if (seen.get(x) == y) return true; seen.put(x, y);
    if (!c.getName().startsWith("ccnue.") && !c.getName().startsWith("ccue.")) return x.equals(y);
    for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass())
      for (Field f : k.getDeclaredFields()) {
        if (Modifier.isStatic(f.getModifiers()) || f.isSynthetic() || Modifier.isTransient(f.getModifiers()) && k == Piece.class) continue;   // Piece.retreatPath: the route drawn on screen (17 Nov 2026), not game state
        f.setAccessible(true);
        try { if (!deepEq(f.get(x), f.get(y), seen, depth + 1)) return false; } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
      }
    return true;
  }
}

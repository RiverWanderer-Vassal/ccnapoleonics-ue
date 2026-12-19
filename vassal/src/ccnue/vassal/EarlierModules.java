// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.legacy.V5Export;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Whether this computer has a classic CCN Vassal module (v4, Epic v4 or v5), so the Quick setup's "Have you played
 * Commands & Colors before?" starts on "I've played it on Vassal" (Mark, 19 Dec 2026: "let this be the default if a
 * vassal module for v4 or v5 is detected on the user's machine").
 *
 * <p>Two looks, cheapest first, both off the event thread:
 * <ol>
 * <li>Vassal's preferences folder: a module opened even once leaves a preferences file named after the module
 *     (Vassal's {@code Prefs.sanitize} of its name). Three file checks.</li>
 * <li>Vassal's module library (the Module Manager's list, global preference {@code Modules}): each listed .vmod's
 *     {@code moduledata} name and version, files whose names look like Napoleonics first, stopping at the first one
 *     found. A module file is opened only for its zip directory and that one small entry.</li>
 * </ol>
 * Never reads, writes or changes anything else of Vassal's.
 */
final class EarlierModules {
  private EarlierModules() { }

  /** The classic modules' names, as their buildFiles give them (v4.2.11, v5.1.0-beta17, Epic v4.0.8). */
  static final String[][] NAMES = {
    { "Commands & Colors: Napoleonics", "V4" },
    { "Commands & Colors: Napoleonics V5", "V5" },
    { "Commands & Colors: Napoleonics Epic & Grand Battles", "EPIC_V4" },
  };

  private static volatile CompletableFuture<V5Export.Target> search;

  /** Starts the search in the background (once); call early, so the answer is there when the Quick setup opens. */
  static void start() {
    if (search != null) return;
    synchronized (EarlierModules.class) {
      if (search != null) return;
      search = CompletableFuture.supplyAsync(EarlierModules::find);
    }
  }

  /** The classic module found, or null (none, or the search not done within {@code waitMs}). */
  static V5Export.Target found(long waitMs) {
    start();
    try { return search.get(waitMs, TimeUnit.MILLISECONDS); } catch (Exception e) { return null; }
  }

  static V5Export.Target find() {
    try {
      V5Export.Target t = fromPrefsFiles(VASSAL.Info.getPrefsDir());
      return t != null ? t : fromLibrary(libraryModules());
    } catch (Exception | LinkageError e) { return null; }
  }

  /** A classic module that has its own preferences file (it has been opened on this computer), or null. */
  static V5Export.Target fromPrefsFiles(File dir) {
    if (dir == null) return null;
    for (String[] n : NAMES) if (new File(dir, VASSAL.preferences.Prefs.sanitize(n[0])).isFile()) return V5Export.Target.valueOf(n[1]);
    return null;
  }

  /** The first classic module among these .vmod files (likely names first), or null. */
  static V5Export.Target fromLibrary(List<File> files) {
    List<File> likely = new ArrayList<>(), rest = new ArrayList<>();
    for (File f : files) {
      String n = f.getName().toLowerCase(Locale.ROOT);
      if (!n.endsWith(".vmod")) continue;
      (n.contains("napo") || n.startsWith("ccn") ? likely : rest).add(f);
    }
    likely.addAll(rest);
    for (File f : likely) {
      if (!f.isFile()) continue;
      try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) {
        if (z.getEntry("ccnue/vassal/CCNUEModule.class") != null) continue;   // this module itself, any build
        V5Export.Target t = V5Export.Target.of(z);
        if (t != null) return t;
      } catch (Exception e) { /* not a readable module: the next */ }
    }
    return null;
  }

  /** The .vmod files in Vassal's module library (the Module Manager's list), read only. */
  static List<File> libraryModules() {
    Set<String> paths = new LinkedHashSet<>();
    try {
      VASSAL.preferences.Prefs g = VASSAL.preferences.Prefs.getGlobalPrefs();
      // "Modules" is the Module Manager's key (VASSAL 3.x ModuleManagerWindow); "modules" kept in case of an older spelling
      for (String key : new String[] { "Modules", "modules" }) {
        String list = g.getStoredValue(key);
        if (list != null && !list.isEmpty()) for (String p : VASSAL.configure.StringArrayConfigurer.stringToArray(list)) if (p != null && !p.isEmpty()) paths.add(p);
      }
    } catch (Exception | LinkageError e) { /* no library known */ }
    List<File> out = new ArrayList<>();
    for (String p : paths) out.add(new File(p));
    return out;
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.LessonGame;
import ccnue.engine.Scenario;
import ccnue.lessons.Lesson;
import java.util.*;

/**
 * The training path (Mark, 20 Dec 2026: "I want players to be competent. Maybe the tutorial needs to be phased... first
 * test could be blue deck. once that is completed, players get option to complete tactician deck training and use that
 * option in games"; "the alpha testers [follow] the same training programme that will eventually be deployed ... in
 * the full release"). The core lessons come first; then each battle asks for the lessons of what it uses: the
 * Generals, Marshals & Tacticians lessons for the GMT deck (and EPIC, which always uses it), each army's lesson for its
 * first battle with that army, the EPIC or Grand Battles lessons for those formats. In the alpha they must be done; in
 * a full build the player may play anyway.
 */
public final class Training {
  /** The core lessons: the first step of the path (in the alpha, what opens Day 1). */
  public static final List<String> CORE = Arrays.asList("module-02", "module-05", "module-05b", "module-06", "module-10");
  static final List<String> GMT = Arrays.asList("gmt-01", "gmt-02", "gmt-03", "gmt-04", "gmt-05");
  static final Map<String, String> ARMY = new LinkedHashMap<>();
  static { ARMY.put("SPANISH", "army-01"); ARMY.put("RUSSIAN", "army-02"); ARMY.put("AUSTRIAN", "army-03"); ARMY.put("PRUSSIAN", "army-04"); }

  /** The lessons this battle asks for, in the order to take them (only lessons the module has). */
  public static List<String> needed(Scenario s, boolean gmtDeck) {
    List<String> out = new ArrayList<>();
    boolean epic = s.cols >= 20, grand = s.cols >= 26;
    if (gmtDeck || epic) out.addAll(GMT);
    Set<String> nations = new HashSet<>(); for (String[] u : s.units) nations.add(u[1]);
    for (Map.Entry<String, String> e : ARMY.entrySet()) if (nations.contains(e.getKey())) out.add(e.getValue());
    if (grand) out.addAll(ids("gb")); else if (epic) out.addAll(ids("epic"));
    Set<String> have = new HashSet<>(); for (Lesson l : LessonGame.library()) have.add(l.id);
    out.removeIf(id -> !have.contains(id));
    return out;
  }
  /** What is still to do for this battle. */
  public static List<String> missing(Scenario s, boolean gmtDeck, Set<String> done) {
    List<String> m = new ArrayList<>(needed(s, gmtDeck)); m.removeAll(done); return m;
  }
  static List<String> ids(String course) { List<String> l = new ArrayList<>(); for (Lesson x : LessonGame.library()) if (x.course.equals(course)) l.add(x.id); return l; }
  /** A lesson's title, for the prompt. */
  public static String title(String id) { for (Lesson x : LessonGame.library()) if (x.id.equals(id)) return x.title; return id; }

  private Training() { }
}

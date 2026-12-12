// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The player's own scenarios (Mark, 20 Nov 2026: Save scenario and New scenario, Full module only): plain scenario
 * text files in a folder beside the logs folder (Documents/CCNUE Scenarios), listed in the scenario browser under
 * "My scenarios". A game started from one carries its text in the game (CCN6V), so other players need not have it.
 * Core candidate (cc-ue-core docs/seeding.md): no game types here; the game supplies the folder's name and the
 * scenario text.
 */
final class UserScenarios {
  private UserScenarios() { }
  /** The folder (made when first saved to). */
  static File folder() { return new File(AutoLog.documents(), "CCNUE Scenarios"); }
  /** The texts of the scenario files in the folder, oldest first; none if the folder is missing. */
  static List<String> texts() {
    List<String> l = new ArrayList<>();
    File[] fs = folder().listFiles((d, n) -> n.toLowerCase(java.util.Locale.ROOT).endsWith(".txt") && !n.toLowerCase(java.util.Locale.ROOT).endsWith(".notes.txt"));
    if (fs == null) return l;
    Arrays.sort(fs, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
    for (File f : fs) try { l.add(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)); } catch (Exception e) { }
    return l;
  }
  /** Writes a scenario as <code>.txt; returns the file. */
  static File save(String code, String text) throws java.io.IOException {
    File d = folder();
    if (!AutoLog.usable(d)) throw new java.io.IOException("Cannot write to " + d);
    File f = new File(d, code.replaceAll("[^A-Za-z0-9_-]", "_") + ".txt");
    Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    return f;
  }
}

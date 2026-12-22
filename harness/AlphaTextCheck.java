// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;

/**
 * The module's words from the server (0.1.494; Mark, 22 Dec 2026: the 12 Days' scenario text without a new module): a
 * lessons.zip in the alpha cache carrying i18n/ccnue_<lang>.properties is layered over the module's own text; one made
 * for an older module is ignored; a lesson in the same zip is still read. Run with a scratch home folder:
 *   java -Duser.home=/tmp/atc -cp "build/mod:<out>:$V/*" ccnue.vassal.AlphaTextCheck
 */
public final class AlphaTextCheck {
  static int fails;
  static void check(boolean ok, String what) { if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static void zip(File f, String forV, String extra) throws IOException {
    f.getParentFile().mkdirs();
    try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(f))) {
      z.putNextEntry(new ZipEntry("for.txt")); z.write((forV + "\n").getBytes(StandardCharsets.UTF_8)); z.closeEntry();
      z.putNextEntry(new ZipEntry("i18n/ccnue_de.properties"));
      z.write(("scen.B001.name=Rolica vom Server\nui.alpha.d.close=" + extra + "\n").getBytes(StandardCharsets.UTF_8)); z.closeEntry();
    }
  }
  public static void main(String[] a) throws Exception {
    File f = new File(ccue.vassal.AlphaDays.cacheDir("CCNue"), CCNUEModule.LESSONS_ZIP);
    Scenario b001 = Scenario.parse(Scenario.builtIn().get(0));
    String mod = Text.of("de").scenarioText(b001, "name", b001.name);
    Text.setOverrides(CCNUEModule::textOverride); CCNUEModule.overridesSet = true;
    // an older zip: nothing from it
    zip(f, "0.1.400", "Zu");
    CCNUEModule.alphaLessonsFromCache(); flush();
    check(Text.of("de").scenarioText(b001, "name", b001.name).equals(mod), "a zip for an older module is ignored: " + Text.of("de").scenarioText(b001, "name", b001.name));
    // one for this module: its words over the module's
    zip(f, CCNUEModule.VERSION, "Schließen (Server)");
    CCNUEModule.alphaLessonsFromCache(); flush();
    check(Text.of("de").scenarioText(b001, "name", b001.name).equals("Rolica vom Server"), "scenario text from the server: " + Text.of("de").scenarioText(b001, "name", b001.name));
    check(Text.of("de").t("ui.alpha.d.close").equals("Schließen (Server)"), "a module text from the server: " + Text.of("de").t("ui.alpha.d.close"));
    check(!Text.of("de").t("ui.panel.continue").isEmpty() && !Text.of("de").t("ui.panel.continue").startsWith("ui."), "every other text still the module's: " + Text.of("de").t("ui.panel.continue"));
    check(Text.of("fr").scenarioText(b001, "name", b001.name).equals(Text.of("fr").scenarioText(b001, "name", b001.name)) && !Text.of("fr").scenarioText(b001, "name", "").equals("Rolica vom Server"), "other languages untouched");
    f.delete();
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
  static void flush() throws Exception { javax.swing.SwingUtilities.invokeAndWait(() -> { }); }
}

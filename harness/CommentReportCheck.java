// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import java.util.*;
import java.util.regex.*;
import javax.swing.*;

/**
 * F8's comment reported at once (Mark, 19 Dec 2026): the issue's words and title, the chat line naming the issue (never
 * read back as a comment), the tick box greyed and unticked when the report service can't be reached, and a comment sent
 * to a local report relay (fairplay-service's wrangler dev with a stand-in for GitHub) as a feedback issue.
 * The comment carries the game's actions as a zip (#157); a second argument writes that zip out for fairplay-service's
 * src/filecheck.js to check.
 *   java -Dccue.reportRelay=http://127.0.0.1:8799 -cp "build/mod:$V/*:out" ccnue.vassal.CommentReportCheck [send|local] [zip out]
 */
public final class CommentReportCheck {
  static int checks, fails;
  static void check(boolean ok, String what) { checks++; if (!ok) fails++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  public static void main(String[] a) throws Exception {
    Map<String, String> f = ActionComments.fields("Roliça (P101)", "a1b2c3", "rules", "French Line Infantry retreats 1 hex", "should it retreat 2?", "t3.2.57", "Module CCN UE");
    check("In a game".equals(f.get("area")) && "Comment: rules".equals(f.get("category")), "fields: area and category " + f);
    check(f.get("where").contains("game #a1b2c3") && f.get("where").contains("[t3.2.57]") && f.get("where").contains("after: French"), "fields: where names the game, index and action");
    check("Comment: Computer Opponent".equals(ActionComments.fields(null, null, "bot", null, "x", null, "").get("category")), "the computer opponent's kind by its name");
    String title = ActionComments.title("rules", "should it retreat 2?", "t3.2.57");
    check(title.startsWith("[CCN UE ") && title.contains("Comment (rules) [t3.2.57]: should it retreat 2?"), "title: " + title);
    String il = ActionComments.issueLine(123, "https://github.com/x/y/issues/123", "t3.2.57");
    check(il.contains("issue #123") && il.contains("[t3.2.57]"), "chat line: " + il);
    check(!ccue.vassal.ActionComments.LINE.matcher("<Mark> - " + il).matches(), "the issue's chat line is not read back as a comment");
    check(ccue.vassal.ActionComments.fromChat(Arrays.asList("<Mark> - " + ActionComments.line("rules", "x", "y", "t1.1.1"), "<Mark> - " + il)).size() == 1, "a report lists the comment once");

    // the game's actions go with the comment (#157): a zip of one module text file, the home folder taken out
    byte[] z = ActionComments.debugZip("Actions (2, for replay):\nPLAY_CARD|BOMBARD\nlog at " + System.getProperty("user.home") + "/x.vlog\n");
    try (java.util.zip.ZipInputStream zi = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(z))) {
      java.util.zip.ZipEntry e = zi.getNextEntry(); String body = new String(zi.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
      check(e != null && ActionComments.DEBUG_ENTRY.equals(e.getName()) && zi.getNextEntry() == null, "game zip: one entry, " + ActionComments.DEBUG_ENTRY);
      check(body.contains("PLAY_CARD|BOMBARD") && body.contains("~/x.vlog") && !body.contains(System.getProperty("user.home") + "/"), "game zip: the actions, home folder as ~");
    }
    if (a.length > 1) java.nio.file.Files.write(java.nio.file.Paths.get(a[1]), z);   // for the relay's own file check

    // the tick box: greyed and unticked when the service can't be reached
    String was = System.getProperty("ccue.reportRelay");
    System.setProperty("ccue.reportRelay", "http://127.0.0.1:1");
    ActionComments.reachable = null; resetChecked();
    JCheckBox box = new JCheckBox("x", true);
    ActionComments.checkRelay(box);
    for (int i = 0; i < 50 && ActionComments.reachable == null; i++) Thread.sleep(100);
    Thread.sleep(300); SwingUtilities.invokeAndWait(() -> { });
    check(Boolean.FALSE.equals(ActionComments.reachable) && !box.isSelected() && !box.isEnabled(), "no connection: unticked and greyed");
    if (was != null) System.setProperty("ccue.reportRelay", was); else System.clearProperty("ccue.reportRelay");

    if (a.length > 0 && "send".equals(a[0])) {
      resetChecked(); ActionComments.reachable = null;
      JCheckBox b2 = new JCheckBox("x", false); b2.setEnabled(false);
      ActionComments.checkRelay(b2);
      for (int i = 0; i < 50 && ActionComments.reachable == null; i++) Thread.sleep(100);
      Thread.sleep(300); SwingUtilities.invokeAndWait(() -> { });
      check(Boolean.TRUE.equals(ActionComments.reachable) && b2.isSelected() && b2.isEnabled(), "connected: ticked and live again");
      java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(200, 120, java.awt.image.BufferedImage.TYPE_INT_RGB);
      java.io.ByteArrayOutputStream jb = new java.io.ByteArrayOutputStream(); javax.imageio.ImageIO.write(img, "jpg", jb);
      ccue.vassal.ReportRelay.Result r = ccue.vassal.ReportRelay.send(TestReports.RELAY_MODULE, "feedback", title, f, null,
          Arrays.asList(new ccue.vassal.ReportRelay.Attachment("battlefield.jpg", jb.toByteArray()), new ccue.vassal.ReportRelay.Attachment(ActionComments.GAME_ZIP, z)));
      check(r != null && r.issue > 0, "sent as issue #" + (r == null ? "-" : r.issue) + " " + (r == null ? "" : r.url));
    }
    System.out.println(fails == 0 ? "ALL OK (" + checks + " checks)" : fails + " FAILED of " + checks);
    System.exit(fails == 0 ? 0 : 1);
  }
  static void resetChecked() throws Exception { java.lang.reflect.Field c = ActionComments.class.getDeclaredField("checkedAt"); c.setAccessible(true); c.setLong(null, 0L); }
}

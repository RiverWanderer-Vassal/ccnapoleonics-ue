// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccue.tournament.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;
import javax.swing.tree.*;

/**
 * Tournaments in the scenario browser (Mark, 30 Dec 2026: OT2026 and MT22, full builds only): Group by › 🏆 Tournament
 * lists both with their rounds; a player proven by their sign-up post gets their game, side and settings locked and the
 * TOURNAMENT option; others play for practice; nothing shows when tournaments are not started (the alpha).
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d /tmp/tc harness/TournamentCheck.java
 *   xvfb-run -a java -cp "build/mod:/tmp/tc:$V/*" ccnue.ui.TournamentCheck [shot.png]
 */
public final class TournamentCheck {
  static int fails;
  static void check(String what, boolean ok) { System.out.println((ok ? "ok    " : "FAIL  ") + what); if (!ok) fails++; }
  static byte[] sha(String s) { try { return java.security.MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8")); } catch (Exception e) { throw new RuntimeException(e); } }
  static Object user(Object n) { return ((DefaultMutableTreeNode) n).getUserObject(); }

  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    List<String> texts = Scenario.builtIn();
    // the alpha (never started): no schedules, no Tournament grouping
    check("not started: no schedules", Tournaments.schedules().isEmpty());
    ScenarioBrowser[] b0 = new ScenarioBrowser[1];
    SwingUtilities.invokeAndWait(() -> b0[0] = new ScenarioBrowser(texts, null, Collections.emptySet(), "t", (x, y) -> { }));
    check("not started: Group by has no Tournament choice", b0[0].groupBy.getItemCount() == 4);

    Path tmp = Files.createTempDirectory("ccntourn");
    Tournaments.init("0.1.600", tmp);
    Tournaments.P.today = () -> "2026-12-30";
    Tournaments.P.registry = null;
    String[][] acct = { { "acct-rw", "riverwanderer" } };
    Tournaments.P.account = () -> acct[0];
    Tournaments.P.secret = pu -> sha(acct[0][0] + "/" + pu);
    Map<String, String> web = new HashMap<>();
    Tournaments.P.fetch = web::get;
    check("both schedules read", Tournaments.byId("OT2026") != null && Tournaments.byId("MT22") != null);
    for (Schedule s : Tournaments.schedules()) check(s.id + ": no problems", s.problems(Tournaments.RULES).isEmpty());
    Schedule ot = Tournaments.byId("OT2026");
    String code = Tournaments.P.code(ot);
    web.put(ot.links.get("forum"), "<a href=\"#9\">#9</a><a href=\"/napoleonics/forum/user/42-riverwanderer.html\">RiverWanderer</a><p>count me in " + code + "</p>");

    BufferedImage[] shot = new BufferedImage[1];
    SwingUtilities.invokeAndWait(() -> {
      ScenarioBrowser b = new ScenarioBrowser(texts, null, Collections.emptySet(), "t", (x, y) -> { });
      JFrame f = new JFrame(); f.add(b); f.setSize(1440, 875); f.setVisible(true);
      check("Group by: the 5th choice is 🏆 Tournament", b.groupBy.getItemCount() == 5 && String.valueOf(b.groupBy.getItemAt(4)).startsWith(ccue.ui.TournamentBar.CUP));
      check("not under the other groupings", !String.valueOf(user(b.tree.getModel().getChild(b.tree.getModel().getRoot(), 0))).contains("OT2026"));
      b.groupBy.setSelectedIndex(ScenarioBrowser.BY_TOURN);
      TreeModel m = b.tree.getModel(); Object root = m.getRoot();
      check("two tournament headings", m.getChildCount(root) == 2 && String.valueOf(user(m.getChild(root, 0))).contains("OT2026") && String.valueOf(user(m.getChild(root, 1))).contains("MT22"));
      check("OT2026: five rounds; MT22: six", m.getChildCount(m.getChild(root, 0)) == 5 && m.getChildCount(m.getChild(root, 1)) == 6);
    });
    // the first look runs off the event thread: wait for it
    for (int i = 0; i < 50 && !Tournaments.P.checked(ot); i++) Thread.sleep(100);
    Thread.sleep(300);
    SwingUtilities.invokeAndWait(() -> { });
    SwingUtilities.invokeAndWait(() -> {
      // the frame from the block above: find it again
      ScenarioBrowser b = null;
      for (java.awt.Frame fr : java.awt.Frame.getFrames()) if (fr.isVisible() && fr instanceof JFrame && ((JFrame) fr).getContentPane().getComponentCount() > 0 && ((JFrame) fr).getContentPane().getComponent(0) instanceof ScenarioBrowser) b = (ScenarioBrowser) ((JFrame) fr).getContentPane().getComponent(0);
      check("RiverWanderer's name found from the post with the code, and proven", "RiverWanderer".equals(Tournaments.P.ccnetName()) && Tournaments.P.proven(ot));
      b.tournamentsChanged();
      TreeModel m = b.tree.getModel(); Object root = m.getRoot();
      // opened at the player's current round: OT2026 Round 5, Halle (Afternoon)
      check("opens at the current round: OT2026 R5 (P406)", b.tournItem != null && "R5".equals(b.tournItem.r.id) && "P406".equals(b.selected.code));
      check("player: two games against toganalper", b.tournBar.game.getItemCount() == 2 && b.tournBar.panelHtml().contains("toganalper"));
      Set<String> o = b.chosenOptions();
      check("TOURNAMENT option for OT2026 R5", o.toString().contains("TOURNAMENT:OT2026:R5:G1"));
      // MT22 R5: RiverWanderer plays the Allies against Gonzo, side locked
      Object mt = m.getChild(root, 1);
      b.tree.setSelectionPath(new TreePath(((DefaultMutableTreeNode) m.getChild(mt, 4)).getPath()));
      check("MT22 R5: EPIC17, not proven there yet: practice only", "EPIC17".equals(b.selected.code) && b.tournBar.slot() == null && !b.chosenOptions().toString().contains("TOURNAMENT"));
      check("MT22 bar asks for the code in the sign-up post", b.tournBar.who.getText().contains(Tournaments.P.code(Tournaments.byId("MT22"))));
    });
    Schedule mt22 = Tournaments.byId("MT22");
    web.put(mt22.links.get("forum"), "<a href=\"#3\">#3</a><a href=\"/napoleonics/forum/user/42-riverwanderer.html\">RiverWanderer</a><p>" + Tournaments.P.code(mt22) + "</p>");
    Tournaments.P.check(mt22);
    SwingUtilities.invokeAndWait(() -> {
      ScenarioBrowser b = null;
      for (java.awt.Frame fr : java.awt.Frame.getFrames()) if (fr.isVisible() && fr instanceof JFrame && ((JFrame) fr).getContentPane().getComponent(0) instanceof ScenarioBrowser) b = (ScenarioBrowser) ((JFrame) fr).getContentPane().getComponent(0);
      b.tournamentsChanged();
      check("MT22 R5 proven: plays the Allies (side locked) against Gonzo", b.tournBar.slot() != null && b.sideButtons.get(ScenarioBrowser.ALLIES).isSelected() && !b.sideButtons.get(ScenarioBrowser.FRENCH).isEnabled() && b.tournBar.panelHtml().contains("Gonzo"));
      check("MT22 R5 option: Gonzo (the pair's first) on the French side, BOTTOM", b.chosenOptions().toString().matches(".*TOURNAMENT:MT22:R5:G1:P\\d+:BOTTOM.*"));
      // back to a battle outside the tournaments: everything free again
      b.groupBy.setSelectedIndex(0);
      check("another grouping: side free again", b.tournItem == null && b.sideButtons.get(ScenarioBrowser.FRENCH).isEnabled() && !b.chosenOptions().toString().contains("TOURNAMENT"));
      b.groupBy.setSelectedIndex(ScenarioBrowser.BY_TOURN);
      BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
      b.paint(im.getGraphics()); shot[0] = im;
    });
    if (a.length > 0) javax.imageio.ImageIO.write(shot[0], "png", new File(a[0]));
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}

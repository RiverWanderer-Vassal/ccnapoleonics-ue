// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.ui.Tip;

import ccnue.engine.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.text.*;
import javax.swing.text.html.HTML;

/**
 * Q27/Q28 renders (Mark, 10 Nov 2026): place names before the start and in the game (Place names during the game:
 * Show / Hide), and the special-rule tags at the end of their rules in the scenario chooser and the Battle notes, with a
 * tag's hover.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/TagsLabelsShot.java
 *   java -Djava.awt.headless=true -Dccnue.w=1440 -Dccnue.h=875 -cp "build/mod:$V/*" ccnue.ui.TagsLabelsShot <outdir> [prefix] [labels codes] [tags code]
 * With -Dold=true it renders only what the code before Q27/Q28 can (no RuleTags, no place-name choice).
 */
public final class TagsLabelsShot {
  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : "shots"; new File(out).mkdirs();
    String pre = a.length > 1 ? a[1] : "";
    List<String> labelCodes = Arrays.asList((a.length > 2 ? a[2] : "MB01,B005").split(","));
    String tagCode = a.length > 3 ? a[3] : "PS01";
    boolean old = Boolean.getBoolean("old");
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Map<String, String> texts = new HashMap<>();
    for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); texts.put(s.code, t); }
    for (String code : labelCodes) {
      String t = texts.get(code);
      Game g = new Game(Scenario.parse(t), new Random(1));   // set out, not started
      snap(g, out + "/labels_" + pre + code + "_prestart.png");
      if (old) continue;
      Game h = new Game(Scenario.parse(t), new Random(1)); h.start();
      Random r = new Random(7); for (int i = 0; i < 6; i++) RandomPlayer.step(h, r);
      ViewOptions.setPlaceNames("SHOW"); snap(h, out + "/labels_" + pre + code + "_ingame_show.png");
      ViewOptions.setPlaceNames("HIDE"); snap(h, out + "/labels_" + pre + code + "_ingame_hide.png");
      ViewOptions.setPlaceNames("SHOW");
    }
    // the scenario chooser's details and the Battle notes for a scenario with several tags
    ScenarioBrowser b = new ScenarioBrowser(Scenario.builtIn(), null, Collections.emptySet(), "tags", (x, y) -> {});
    Scenario sel = null; for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals(tagCode)) sel = s; }
    int bw = Integer.getInteger("ccnue.w", 1440), bh = Integer.getInteger("ccnue.h", 875);
    b.setSize(bw, bh); lay(b); b.select(sel); lay(b);
    paint(b, out + "/tags_" + pre + "browser_" + tagCode + ".png", null);
    Game g = new Game(Scenario.parse(texts.get(tagCode)), new Random(1));
    JEditorPane ep = BattleNotes.pane(g);
    JScrollPane sp = new JScrollPane(ep); sp.setSize(640, 760); lay(sp);
    String tip = null; Rectangle at = null;
    if (!old) {   // the first tag at the end of a rule: its hover
      HTMLDocument0: {
        javax.swing.text.html.HTMLDocument doc = (javax.swing.text.html.HTMLDocument) ep.getDocument();
        for (javax.swing.text.html.HTMLDocument.Iterator it = doc.getIterator(HTML.Tag.A); it.isValid(); it.next()) {
          String href = (String) it.getAttributes().getAttribute(HTML.Attribute.HREF);
          if (href == null || !href.startsWith("tag:") || href.startsWith("tag:0:")) continue;
          String[] p = href.split(":", 3);
          tip = Tip.wrap(RuleTags.hoverText(g.scenario, p[2], Integer.parseInt(p[1])));
          Rectangle r0 = ep.modelToView(it.getStartOffset()), r1 = ep.modelToView(it.getEndOffset() - 1);
          at = r0.union(r1);
          ep.scrollRectToVisible(new Rectangle(0, Math.max(0, at.y - 200), 10, 400)); lay(sp);
          Point vp = sp.getViewport().getViewPosition(); at.translate(-vp.x, -vp.y);
          System.out.println("hover " + href + " -> " + tip);
          break HTMLDocument0;
        }
      }
    }
    paint(sp, out + "/tags_" + pre + "notes_" + tagCode + ".png", tip == null ? null : new Object[] { tip, at });
    System.exit(0);
  }

  static void snap(Game g, String file) throws Exception {
    Standalone s = new Standalone(g); s.panel = new GamePanel(s); s.panel.tourStep = -1; s.panel.tourShown = true;
    s.panel.refresh(); s.panel.board.cwClosedAt = g.rolls.size();
    Standalone.snap(s, file);
  }
  /** Renders a component, with a tooltip drawn under the hovered tag (a headless render has no real hover). */
  static void paint(JComponent c, String file, Object[] tip) throws Exception {
    BufferedImage im = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D gr = im.createGraphics(); c.printAll(gr);
    if (tip != null) {
      Rectangle at = (Rectangle) tip[1];
      gr.setColor(new Color(200, 40, 40)); gr.setStroke(new BasicStroke(2f)); gr.drawRect(at.x - 2, at.y - 1, at.width + 4, at.height + 2);
      JToolTip tt = new JToolTip(); tt.setTipText((String) tip[0]); Dimension d = tt.getPreferredSize(); tt.setSize(d); lay(tt);
      int x = Math.max(2, Math.min(at.x - d.width / 3, c.getWidth() - d.width - 2)), y = at.y + at.height + 6;
      if (y + d.height > c.getHeight()) y = at.y - d.height - 6;
      Graphics2D tg = (Graphics2D) gr.create(x, y, d.width, d.height); tt.printAll(tg); tg.dispose();
    }
    gr.dispose();
    ImageIO.write(im, "png", new File(file));
  }
  static void lay(Container c) { c.doLayout(); for (Component k : c.getComponents()) if (k instanceof Container) lay((Container) k); }
}

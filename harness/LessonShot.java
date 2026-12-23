// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccnue.lessons.Lesson;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * Pictures of a tutorial lesson at the 13" benchmark (1440 × 875): the lesson window after each of the given steps,
 * played through as LessonTest plays them (the first action that fits each "do").
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/LessonShot.java
 *   xvfb-run -a java -Dccnue.art=art -cp "build/mod:$V/*" ccnue.ui.LessonShot <outdir> base-02 0 3 try
 */
public final class LessonShot {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    Lesson l = null; for (Lesson x : LessonGame.library()) if (x.id.equals(a[1])) l = x;
    final Lesson lesson = l;
    SwingUtilities.invokeAndWait(() -> {
      try {
        LessonWindow w = new LessonWindow(null, lesson, null);
        w.win.setSize(1440, 875);
        Set<String> want = new HashSet<>(Arrays.asList(a).subList(2, a.length));
        int si = 0;
        while (true) {
          if (want.contains(String.valueOf(si)) && !w.lg.inTry()) snap(w, a[0] + "/" + lesson.id + "_step" + si + ".png");
          if (w.lg.inTry()) break;
          int guard = 0;
          while (!w.lg.canNext() && guard++ < 50) {
            if (w.lg.line >= w.lg.current().lines.size()) {   // a practice step: its solve lines (pictured before them with "Nfree")
              if (want.contains(si + "free")) snap(w, a[0] + "/" + lesson.id + "_step" + si + "_free.png");
              for (String sv : w.lg.current().solve) w.act(ccnue.engine.Action.decode(w.lg.resolve(sv)));
              break;
            }
            Lesson.Line ln = w.lg.current().lines.get(w.lg.line); ccnue.engine.Action pick = null;
            for (ccnue.engine.Action c : w.lg.candidates()) { for (String p : ln.alternatives) if (Lesson.matches(c.core(), w.lg.resolve(p))) pick = c; if (pick != null) break; }
            w.act(pick);
          }
          if (want.contains(si + "done")) snap(w, a[0] + "/" + lesson.id + "_step" + si + "_done.png");
          w.lg.next(); w.refresh(); si++;
        }
        if (want.contains("try")) snap(w, a[0] + "/" + lesson.id + "_try.png");
        System.exit(0);
      } catch (Exception e) { e.printStackTrace(); System.exit(1); }
    });
  }
  static void snap(LessonWindow w, String f) throws Exception {
    w.refresh(); Container c = ((RootPaneContainer) w.win).getContentPane(); c.setSize(1440, 875); Standalone.layout(c);
    BufferedImage im = new BufferedImage(1440, 875, BufferedImage.TYPE_INT_RGB); Graphics2D g = im.createGraphics(); c.printAll(g); g.dispose();
    ImageIO.write(im, "png", new File(f)); System.out.println(f);
  }
}

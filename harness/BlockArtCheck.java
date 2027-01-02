// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import javax.imageio.ImageIO;

/**
 * Every block picture by core BlockArt (v0.260.0-v0.262.3; register blockArt.check): each army's unit blocks (the art's
 * mini_<army>_<type>.png) keep a lit top and a shaded side apart from their face, their strength icons stand out against
 * the side, the faces are kept as drawn (BlockArt.shaded), and each army's Leader block is shaded as its units (BlockArt.check, the stickers grouped by army). No frame
 * may be patterned (Art.block passes no army colour). Writes a sheet of every army's blocks as the module draws them.
 *   bash tools/dev_build.sh; javac -cp "build/mod:$V/*" -d build/mod harness/BlockArtCheck.java
 *   java -cp "build/mod:$V/*" ccnue.ui.BlockArtCheck [sheet.png]
 */
public final class BlockArtCheck {
  public static void main(String[] a) throws Exception {
    File dir = new File(System.getProperty("ccnue.art", "art")); Standalone.setArt(dir.getPath());
    Map<String, Map<String, BufferedImage>> units = new TreeMap<>(), leaders = new TreeMap<>();
    int fails = 0, n = 0, nl = 0;
    File[] fs = dir.listFiles((d, f) -> f.matches("mini_[a-z]+_[A-Z0-9]+\\.png")); Arrays.sort(fs);
    for (File f : fs) {
      BufferedImage im = ImageIO.read(f); if (im == null || !ccue.ui.BlockArt.hasBlock(im)) continue;   // a flat sticker: no block drawn round it
      String name = f.getName().replace(".png", ""), army = name.split("_")[1];
      if (ccue.ui.BlockArt.patterned(im)) { fails++; System.out.println("FAIL " + name + ": a patterned frame (Art.block passes no army colour)"); }
      if (name.endsWith("_LDR")) { leaders.computeIfAbsent(army, k -> new TreeMap<>()).put(name, im); nl++; }
      else { units.computeIfAbsent(army, k -> new TreeMap<>()).put(name, im); n++; }
      if (Art.get(f.getName()) == im) { fails++; System.out.println("FAIL " + name + ": the module draws the art as it is, not by core BlockArt"); }
    }
    for (String x : ccue.ui.BlockArt.check(units, leaders, ccue.ui.PieceSizes.Kind.FOOT, true)) { fails++; System.out.println("FAIL " + x); }
    if (n == 0) { fails++; System.out.println("FAIL no block art found in " + dir); }
    System.out.println(n + " unit blocks in " + units.size() + " armies, " + nl + " Leaders checked by core BlockArt.check");
    // the sheet: each army's blocks as the module draws them (Art.get), one row an army
    String path = a.length > 0 ? a[0] : "/tmp/ccn-block-art.png";
    int cell = 90, cols = 0; for (Map<String, BufferedImage> m : units.values()) cols = Math.max(cols, m.size() + 1);
    BufferedImage s = new BufferedImage(cols * cell + 60, units.size() * (cell + 14), BufferedImage.TYPE_INT_RGB);
    Graphics2D q = s.createGraphics(); q.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    q.setColor(new Color(0x7d9a4a)); q.fillRect(0, 0, s.getWidth(), s.getHeight()); int row = 0;
    for (String army : units.keySet()) {
      int y = row++ * (cell + 14), x = 60; q.setColor(Color.BLACK); q.drawString(army, 6, y + cell / 2);
      java.util.List<String> names = new ArrayList<>(units.get(army).keySet()); if (leaders.containsKey(army)) names.addAll(leaders.get(army).keySet());
      for (String nm : names) {
        BufferedImage im = Art.get(nm + ".png"); if (im == null) continue;
        double k = Math.min((cell - 8.0) / im.getWidth(), (cell - 8.0) / im.getHeight());
        q.drawImage(im, x, y + 4, (int) (im.getWidth() * k), (int) (im.getHeight() * k), null); x += cell;
      }
    }
    q.dispose(); ImageIO.write(s, "png", new File(path));
    System.out.println("sheet " + path);
    System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
    System.exit(fails == 0 ? 0 : 1);
  }
}

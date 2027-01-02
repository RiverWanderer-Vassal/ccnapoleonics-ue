// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import javax.imageio.ImageIO;

/** Image cache. The loader maps a file name (e.g. "mini_fre_LN.png") to a stream: VASSAL's archive, or a folder. */
public final class Art {
  private static Function<String, InputStream> loader = n -> { InputStream in = Art.class.getResourceAsStream("/art/" + n); return in != null ? in : Art.class.getResourceAsStream("/images/" + n); };
  private static final Map<String, BufferedImage> cache = new HashMap<>();
  private static final BufferedImage MISSING = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);

  private Art() {}
  public static void setLoader(Function<String, InputStream> l) { loader = l; cache.clear(); }

  /** A raw resource stream (caller closes), or null. */
  public static InputStream stream(String name) { try { return loader.apply(name); } catch (Exception e) { return null; } }

  /** A text resource (e.g. card_layout.json), or null. */
  public static String text(String name) {
    try (InputStream in = loader.apply(name)) {
      return in == null ? null : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    } catch (Exception e) { return null; }
  }

  /** An image read now and not kept (large pages: the caller decides how long to hold it), or null. */
  public static BufferedImage load(String name) {
    try (InputStream in = loader.apply(name)) { return in == null ? null : ImageIO.read(in); } catch (Exception e) { return null; }
  }
  /** An image's size from its header, without decoding it, or null when there is no such image. */
  public static java.awt.Dimension size(String name) {
    try (InputStream in = loader.apply(name); javax.imageio.stream.ImageInputStream iis = in == null ? null : ImageIO.createImageInputStream(in)) {
      if (iis == null) return null;
      java.util.Iterator<javax.imageio.ImageReader> rs = ImageIO.getImageReaders(iis);
      if (!rs.hasNext()) return null;
      javax.imageio.ImageReader r = rs.next();
      try { r.setInput(iis); return new java.awt.Dimension(r.getWidth(0), r.getHeight(0)); } finally { r.dispose(); }
    } catch (Exception e) { return null; }
  }

  public static BufferedImage get(String name) {
    BufferedImage b = cache.get(name);
    if (b != null) return b == MISSING ? null : b;
    try (InputStream in = loader.apply(name)) {
      b = in == null ? null : ImageIO.read(in);
      if (b != null && TypeStrip.applies(name)) b = TypeStrip.centre(b);   // the type name centred in its strip (Mark, 30 Dec 2026)
      if (b != null && name.startsWith("mini_") && ccue.ui.BlockArt.hasBlock(b)) b = block(b);   // a block: core BlockArt's face, top and side
    } catch (Exception e) { b = null; }
    cache.put(name, b == null ? MISSING : b);
    return b;
  }
  /**
   * A block's picture by core BlockArt (register blockArt.core; Mark, 2 Jan 2027: a block's picture from its sticker, the
   * same in every game): the top lit and the side shaded by core's rule from the frame colour. Napoleonics' pictures
   * already fit their faces, type strip and all, so the face is kept as drawn (core BlockArt.shaded, v0.262.5). No
   * Napoleonics frame is patterned (harness BlockArtCheck), so no army colour is passed.
   */
  static BufferedImage block(BufferedImage b) { return ccue.ui.BlockArt.shaded(b, null); }
}

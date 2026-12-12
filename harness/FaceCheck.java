// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import ccnue.engine.Card;
import ccnue.ui.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;
/**
 * The green GMT-deck Command cards and the Tactician cards drawn in every language (Mark, 10 Nov 2026): each face is drawn
 * from its blank (tools/i18n/gmt_blanks.py) in the 10 other languages, and the report gives, per face, the size it had to
 * take (1.00 = as printed) and any face that did not fit. Contact sheets: the English scan, then de, fr and ja.
 * Run after tools/dev_build.sh, from the repo root with art/ in place (the blanks built into it):
 *   javac -cp "build/mod:$V/*" -d /tmp/fc harness/FaceCheck.java
 *   java -Djava.awt.headless=true -cp "/tmp/fc:build/mod:$V/*" FaceCheck shots
 * Exit code 1 when a face does not fit or cannot be drawn.
 */
public class FaceCheck {
  static final String[] LANGS = { "da", "de", "es", "fr", "it", "ja", "ko", "nl", "pl", "zh" };
  static final String[] SHEET = { "de", "fr", "ja" };

  public static void main(String[] a) throws Exception {
    String out = a.length > 0 ? a[0] : "shots"; new File(out).mkdirs();
    Art.setLoader(n -> { try { return new FileInputStream(new File("art", n)); } catch (IOException e) { return null; } });
    Field gmt = CardFaces.class.getDeclaredField("gmt"); gmt.setAccessible(true); gmt.setBoolean(null, true);
    Field fitF = CardFaces.class.getDeclaredField("FIT"); fitF.setAccessible(true);
    @SuppressWarnings("unchecked") Map<String, double[]> fit = (Map<String, double[]>) fitF.get(null);

    // the faces: every green Command card with a scan, every Tactician face (Updated and Classic)
    List<String[]> faces = new ArrayList<>();   // {stem, kind, name, classic}
    for (Card c : Card.values()) if (new File("art", "gmt_" + c.name() + ".jpg").exists()) faces.add(new String[] { "gmt_" + c.name(), "C", c.name(), "" });
    for (ccnue.engine.Tactician t : ccnue.engine.Tactician.values()) {
      if (new File("art", "tac_" + t.name() + ".jpg").exists()) faces.add(new String[] { "tac_" + t.name(), "T", t.name(), "" });
      if (new File("art", "tac_" + t.name() + "_classic.jpg").exists()) faces.add(new String[] { "tac_" + t.name() + "_classic", "T", t.name(), "c" });
    }
    int bad = 0;
    Map<String, Map<String, BufferedImage>> drawn = new LinkedHashMap<>();
    for (String lang : LANGS) {
      I18n.setLanguage(lang);
      for (String[] f : faces) {
        BufferedImage im = f[1].equals("C") ? CardFaces.image(Card.valueOf(f[2])) : CardFaces.tactician(f[2], !f[3].isEmpty());
        BufferedImage scan = ImageIO.read(new File("art", f[0] + ".jpg"));
        if (im == null || im == scan || !fit.containsKey(lang + " " + f[0])) { System.out.println("NOT DRAWN " + lang + " " + f[0]); bad++; continue; }
        drawn.computeIfAbsent(f[0], k -> new LinkedHashMap<>()).put(lang, im);
      }
    }
    // the report: smallest size per face across the languages, and every face that did not fit
    double worst = 1; String worstAt = "";
    for (String[] f : faces) {
      StringBuilder sb = new StringBuilder(String.format("%-40s", f[0]));
      for (String lang : LANGS) {
        double[] r = fit.get(lang + " " + f[0]);
        if (r == null) { sb.append("   --  "); continue; }
        sb.append(String.format(" %s%.2f", lang, r[0]));
        if (r[1] < 1) { sb.append('!'); bad++; } else sb.append(' ');
        if (r[0] < worst) { worst = r[0]; worstAt = lang + " " + f[0]; }
      }
      System.out.println(sb);
    }
    System.out.printf("faces %d x %d languages; smallest %.2f (%s); not fitting or not drawn: %d%n", faces.size(), LANGS.length, worst, worstAt, bad);
    // contact sheets: English scan | de | fr | ja, 8 faces per sheet
    int w = 300, h = 420, per = 8, sheet = 0;
    for (int i = 0; i < faces.size(); i += per, sheet++) {
      List<String[]> part = faces.subList(i, Math.min(faces.size(), i + per));
      BufferedImage s = new BufferedImage(w * (1 + SHEET.length), h * part.size(), BufferedImage.TYPE_INT_RGB);
      Graphics2D g = s.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setColor(Color.WHITE); g.fillRect(0, 0, s.getWidth(), s.getHeight());
      for (int r = 0; r < part.size(); r++) {
        String stem = part.get(r)[0];
        g.drawImage(ImageIO.read(new File("art", stem + ".jpg")), 0, r * h, w, h, null);
        for (int c = 0; c < SHEET.length; c++) {
          BufferedImage im = drawn.getOrDefault(stem, Collections.emptyMap()).get(SHEET[c]);
          if (im != null) g.drawImage(im, (c + 1) * w, r * h, w, h, null);
        }
      }
      g.dispose();
      File f = new File(out, String.format("gmt_faces_%02d.png", sheet + 1));
      ImageIO.write(s, "png", f); System.out.println("wrote " + f);
    }
    System.exit(bad > 0 ? 1 : 0);
  }
}

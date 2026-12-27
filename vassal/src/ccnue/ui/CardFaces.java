// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.Card;
import java.awt.*;
import java.awt.font.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.text.AttributedString;
import java.util.*;
import java.util.List;
import java.util.regex.*;

/**
 * Command card images in the UI language. English uses the GMT scans; other languages draw the translated title
 * and text onto the scan with its printed text removed (card_NAME_blank.jpg + card_layout.json, made by
 * tools/i18n/card_blanks.py), in the card's own style: navy italic title, black serif text, *italic* passages.
 * The green GMT-deck Command cards and the Tactician cards are drawn the same way from their own blanks
 * (gmt_NAME_blank.png, tac_NAME[_classic]_blank.png + gmt_layout.json, made by tools/i18n/gmt_blanks.py).
 */
public final class CardFaces {
  private CardFaces() {}
  private static final Map<String, BufferedImage> CACHE = new HashMap<>();
  private static Map<String, int[][]> layout;
  static final Color TITLE = new Color(0x1d, 0x1f, 0x5a), BODY = new Color(0x14, 0x12, 0x10);

  /** The deck in play (the green GMT deck has its own faces) and the redrawn faces in use; set from the game shown. */
  private static boolean gmt; private static boolean updatedShortSupply = true, updatedTacSupply = true, updatedReserves = true;
  public static void use(ccnue.engine.Game g) {
    // a withdrawn face is never shown, even in a game saved before it was withdrawn: the build leaves its art and wording out
    if (g == null) return; gmt = g.gmtDeck(); updatedShortSupply = g.updatedFace("SHORT_SUPPLY") && ccnue.engine.Game.faceOffered("SHORT_SUPPLY");
    updatedTacSupply = g.updatedFace("TACTICIAN_SHORT_SUPPLY") && ccnue.engine.Game.faceOffered("TACTICIAN_SHORT_SUPPLY"); updatedReserves = g.updatedFace("CALL_FORWARD_RESERVES");
  }
  /** A Tactician card's face as in play (the alternating cards follow the chosen face). */
  public static BufferedImage tactician(ccnue.engine.Tactician t) {
    // Call Forward Reserves: Classic = the printed card with its wording clarified (Mark's redraw); Updated Design = as
    // modified by Richard Borg (no terrain restriction)
    boolean classic = (t == ccnue.engine.Tactician.SHORT_SUPPLY && !updatedTacSupply) || (t == ccnue.engine.Tactician.CALL_FORWARD_RESERVES && !updatedReserves);
    return tactician(t.name(), classic);
  }

  /** The face of a card in the current language (falls back to the English scan). GMT deck: the green cards (English:
   *  the scans; other languages: drawn on their blanks with the green card's own wording), which print the Tactician
   *  draw; a face drawn for the GMT deck (no green scan) says it too. */
  public static synchronized BufferedImage image(Card c) {
    if (c.isHidden()) return back();   // hidden hands: a card this computer may not see
    if (gmt) {
      if (!I18n.language().equals("en")) {
        Face f = gmtLayout().get("gmt_" + c.name());
        String title = f != null && f.titleLines() >= 2 ? I18n.text().rawOr("cardface." + c.name(), I18n.card(c)) : I18n.card(c);
        BufferedImage d = face("gmt_" + c.name(), title, I18n.text().cardText(c, true));
        if (d != null) return d;
      }
      BufferedImage g = Art.get("gmt_" + c.name() + ".jpg"); if (g != null) return g;
    }
    String lang = I18n.language();
    boolean upd = c == Card.SHORT_SUPPLY && updatedShortSupply;
    if (upd && lang.equals("en")) { BufferedImage u = Art.get("card_SHORT_SUPPLY_updated.jpg"); if (u != null) return u; }   // other languages: drawn with the Updated wording
    boolean drawn = gmt && c.drawsTactician();   // the base scan does not print the GMT deck's Tactician draw: drawn in every language
    if (lang.equals("en") && !drawn) return scan("card_" + c.name());
    return CACHE.computeIfAbsent(lang + (drawn ? "gmt:" : "") + (upd ? "upd:" : "") + c.name(), k -> { BufferedImage b = draw(c); return b != null ? b : scan("card_" + c.name()); });
  }
  /** A base-game card scan: lossless PNG (from 0.1.66), or the JPEG of earlier art folders. */
  static BufferedImage scan(String stem) { BufferedImage b = Art.get(stem + ".png"); return b != null ? b : Art.get(stem + ".jpg"); }
  /** The card back. */
  /** The GMT deck's back is the one shown (a GMT-deck game, with its art present). */
  public static boolean gmtBack() { return gmt && Art.get("gmt_BACK.jpg") != null; }
  public static BufferedImage back() { BufferedImage g = gmt ? Art.get("gmt_BACK.jpg") : null; return g != null ? g : scan("card_BACK"); }
  /** A Tactician card face (Updated Design or Classic as in play) and the Tactician back. */
  public static synchronized BufferedImage tactician(String name, boolean classic) {
    if (!classic && ccnue.engine.Game.ALTERNATE_FACES.contains("TACTICIAN_" + name) && !ccnue.engine.Game.faceOffered("TACTICIAN_" + name)) classic = true;   // withdrawn (Game.WITHDRAWN_FACES)
    BufferedImage im = classic ? Art.get("tac_" + name + "_classic.jpg") : null;
    boolean alt = im != null;
    if (im == null) im = Art.get("tac_" + name + ".jpg");
    if (im != null && !I18n.language().equals("en")) {   // in this language, with the face's own wording (Classic or Updated)
      ccnue.engine.Text t = I18n.text();
      String body = alt ? t.rawOr("tactext." + name + "_classic", t.rawOr("tactext." + name, ""))
                        : t.rawOr("tactext." + name + "_updated", t.rawOr("tactext." + name, ""));
      BufferedImage d = face("tac_" + name + (alt ? "_classic" : ""), t.rawOr("tac." + name, name), body);
      if (d != null) return d;
    }
    return im;
  }
  /** The highlighter's colour and how it lies on the words (the scenario browser's changed cards). */
  static void highlight(Graphics2D g, List<java.awt.geom.Rectangle2D> boxes, double scale) {
    Graphics2D h = (Graphics2D) g.create(); h.setTransform(new AffineTransform());
    h.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    h.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.45f)); h.setColor(new Color(255, 215, 0));
    double px = 3 * scale, py = 1 * scale, rr = 8 * scale;
    for (java.awt.geom.Rectangle2D r : boxes)
      h.fill(new java.awt.geom.RoundRectangle2D.Double(r.getX() - px, r.getY() - py, r.getWidth() + 2 * px, r.getHeight() + 2 * py, rr, rr));
    h.dispose();
  }
  /** A Tactician card's updated face in the current language with the words whose meaning changed marked (text
   *  cardmark.&lt;card&gt;: the phrase as the face prints it), drawn as the face is, so the marks sit on the words in
   *  every language; null in English (the scan: ScenarioBrowser.CHANGED) or when there is no phrase or face. */
  public static synchronized BufferedImage markedTactician(String name) {
    if (I18n.language().equals("en")) return null;
    ccnue.engine.Text t = I18n.text();
    String mark = t.rawOr("cardmark." + name, null), body = t.rawOr("tactext." + name + "_updated", t.rawOr("tactext." + name, ""));
    if (mark == null || mark.isEmpty() || body.replace("*", "").indexOf(mark) < 0) return null;
    String key = I18n.language() + ":marked:" + name;
    BufferedImage b = CACHE.get(key);
    if (b == null) { b = drawFace("tac_" + name, t.rawOr("tac." + name, name), body, mark); if (b != null) CACHE.put(key, b); }
    return b;
  }
  public static BufferedImage tacticianBack() { return Art.get("tac_BACK.jpg"); }

  static synchronized Map<String, int[][]> layout() {
    if (layout != null) return layout;
    layout = new HashMap<>();
    String js = Art.text("card_layout.json");
    if (js == null) return layout;
    // minimal parse: "NAME": { ... "area": [x0, y0, x1, y1], "title": [..], "body": [..] }
    Matcher m = Pattern.compile("\"([A-Z_]+)\"\\s*:\\s*\\{(.*?)\\}", Pattern.DOTALL).matcher(js);
    while (m.find()) {
      int[][] boxes = new int[3][];
      String[] keys = { "area", "title", "body" };
      for (int i = 0; i < 3; i++) {
        Matcher b = Pattern.compile("\"" + keys[i] + "\"\\s*:\\s*\\[([^\\]]*)\\]").matcher(m.group(2));
        if (b.find()) boxes[i] = Arrays.stream(b.group(1).split(",")).map(String::trim).mapToInt(Integer::parseInt).toArray();
      }
      layout.put(m.group(1), boxes);
    }
    return layout;
  }

  // ---------------------------------------------------------------- green GMT-deck and Tactician faces
  /** A face's layout (gmt_layout.json): the printed title box and line pitches, where text may go, the art it goes round. */
  static final class Face {
    int[] title, room, keep; double ts, bs;
    int titleLines() { return title == null || ts <= 0 ? 1 : (title[3] - title[1]) > 1.3 * ts ? 2 : 1; }
  }
  private static Map<String, Face> gmtLayout;
  /** How each drawn face fitted ("lang stem"): the size it was drawn at (1 = as printed) and 1 if all of it fitted. */
  static final Map<String, double[]> FIT = new TreeMap<>();

  static synchronized Map<String, Face> gmtLayout() {
    if (gmtLayout != null) return gmtLayout;
    gmtLayout = new HashMap<>();
    String js = Art.text("gmt_layout.json");
    if (js == null) return gmtLayout;
    // one card per line: "stem": {"w": .., "title": [..] or null, "room": [..], "keep": [..], "ts": .., "bs": ..}
    Matcher m = Pattern.compile("\"([a-z]+_[A-Za-z_]+)\"\\s*:\\s*\\{(.*)\\}").matcher(js);
    while (m.find()) {
      Face f = new Face(); String v = m.group(2);
      f.title = ints(v, "title"); f.room = ints(v, "room"); f.keep = ints(v, "keep");
      f.ts = num(v, "ts"); f.bs = num(v, "bs");
      gmtLayout.put(m.group(1), f);
    }
    return gmtLayout;
  }
  private static int[] ints(String v, String key) {
    Matcher b = Pattern.compile("\"" + key + "\"\\s*:\\s*\\[([^\\[\\]]*)\\]").matcher(v);
    if (!b.find()) return null;
    String in = b.group(1).trim();
    return in.isEmpty() ? new int[0] : Arrays.stream(in.split(",")).map(String::trim).mapToInt(Integer::parseInt).toArray();
  }
  private static double num(String v, String key) {
    Matcher b = Pattern.compile("\"" + key + "\"\\s*:\\s*([0-9.]+)").matcher(v);
    return b.find() ? Double.parseDouble(b.group(1)) : 0;
  }

  /** A green or Tactician face in the current language (cached), or null without its blank and layout. */
  static BufferedImage face(String stem, String title, String body) {
    String key = I18n.language() + ":face:" + stem;
    BufferedImage b = CACHE.get(key);
    if (b == null) { b = drawFace(stem, title, body); if (b != null) CACHE.put(key, b); }
    return b;
  }

  /** Font size per printed line pitch (the card's serif sets about 1.2 lines to its size). */
  static final double PITCH = 0.84;

  /** Title and text drawn onto the face's blank in the card's style: at the printed size, smaller only to fit. */
  static BufferedImage drawFace(String stem, String title, String body) { return drawFace(stem, title, body, null); }
  /** The same, with the words of mark (a phrase of body) marked as with a highlighter, as the English scans are. */
  static BufferedImage drawFace(String stem, String title, String body, String mark) {
    BufferedImage blank = Art.get(stem + "_blank.png");
    Face f = gmtLayout().get(stem);
    if (blank == null || f == null || f.room == null) return null;
    BufferedImage out = new BufferedImage(blank.getWidth(), blank.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = out.createGraphics();
    g.drawImage(blank, 0, 0, null);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
    g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    int x0 = f.room[0], x1 = f.room[2], y0 = f.room[1] + 2, y1 = f.room[3];
    double scale = blank.getWidth() / 400.0;
    Text t = new Text(title, body);
    t.keep = f.keep != null ? f.keep : new int[0];
    // a title printed on two lines keeps about its printed width, so that it breaks as printed (between words: a title
    // with no spaces, Japanese or Chinese, takes the room's width rather than leave a character on a line of its own)
    if (f.titleLines() >= 2 && f.title != null && title.trim().indexOf(' ') > 0) t.titleWidth = Math.min(x1 - x0, Math.max((f.title[2] - f.title[0]) * 1.2, (x1 - x0) * 0.6));
    double ts0 = f.ts > 0 ? f.ts * PITCH : 32 * scale, bs0 = f.bs > 0 ? f.bs * PITCH : 19 * scale, ts = ts0, bs = bs0;
    if (title.indexOf(' ') < 0 && title.indexOf('\n') < 0 && !title.isEmpty()) {   // Japanese, Chinese: one line if it nearly fits
      double adv = new TextLayout(title, new Font(Font.SERIF, Font.ITALIC, 10).deriveFont((float) ts), g.getFontRenderContext()).getAdvance();
      double room = (x1 - x0) * 0.8;   // beside the badge or the stars
      if (adv > room && adv * 0.75 <= room) ts *= room / adv;
    }
    Text tt = new Text(title, ""); tt.keep = t.keep; tt.titleWidth = t.titleWidth;
    for (int i = 0; i < 30; i++) {   // a title word wider than the room (Cavalerieaanvoerder): the title alone smaller
      tt.brokeWord = false; tt.layout(g, x1 - x0, ts, bs, false, x0, y0);
      if (!tt.brokeWord) break;
      ts *= 0.97;
    }
    boolean fits = false;
    for (int i = 0; i < 60; i++) {   // shrink both until everything fits the room with no word broken
      t.brokeWord = false;
      double h = t.layout(g, x1 - x0, ts, bs, false, x0, y0);
      if (h <= y1 - y0 && !t.brokeWord) { fits = true; break; }
      ts *= 0.97; bs *= 0.97;
    }
    t.mark = mark;
    t.layout(g, x1 - x0, ts, bs, true, x0, y0);
    if (mark != null) highlight(g, t.marks, blank.getWidth() / 375.0);
    g.dispose();
    synchronized (FIT) { FIT.put(I18n.language() + " " + stem, new double[] { bs / bs0, fits ? 1 : 0 }); }
    return out;
  }

  static BufferedImage draw(Card c) {
    BufferedImage blank = scan("card_" + c.name() + "_blank");
    int[][] lb = layout().get(c.name());
    if (blank == null || lb == null || lb[0] == null) return null;
    Text t = new Text(I18n.text().rawOr("cardface." + c.name(), I18n.card(c)), I18n.text().cardText(c, gmt, c == Card.SHORT_SUPPLY && updatedShortSupply));
    BufferedImage out = new BufferedImage(blank.getWidth(), blank.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = out.createGraphics();
    g.drawImage(blank, 0, 0, null);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
    g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    g.scale(blank.getWidth() / 400.0, blank.getWidth() / 400.0);   // card_layout.json is on a 400 px card; the GMT print blanks are 750
    int[] area = lb[0];
    int x0 = Math.max(area[0], 36), x1 = Math.min(area[2], 400 - 36), y0 = area[1] + 2, y1 = area[3];
    double titleSize = lb[1] != null ? Math.min(38, Math.max(24, (lb[1][3] - lb[1][1]) * (lb[1][3] - lb[1][1] > 60 ? 0.5 : 0.95))) : 32;
    double bodySize = 19;
    // shrink both until everything fits the cleared area
    t.badgeInset = c.section ? 0 : 62;
    for (int i = 0; i < 40; i++) {
      double h = t.layout(g, x1 - x0, titleSize, bodySize, false, 0, 0);
      if (h <= y1 - y0) break;
      titleSize *= 0.96; bodySize *= 0.96;
    }
    double h = t.layout(g, x1 - x0, titleSize, bodySize, false, 0, 0);
    double top = y0 + Math.max(0, ((y1 - y0) - h) * (lb[2] != null && lb[1] != null && lb[2][1] - lb[1][1] > 0 ? 0.0 : 0.5));
    t.badgeInset = c.section ? 0 : 62;   // tactic cards carry the bonus-die badge at top left
    t.layout(g, x1 - x0, titleSize, bodySize, true, x0, top);
    g.dispose();
    return out;
  }

  /** Title and body laid out in the card's style; returns the height used. */
  static final class Text {
    final String title, body; int badgeInset;
    /** Green and Tactician faces: the art the lines go round (x0,y0,x1,y1,...), the title's own width, a word broken. */
    int[] keep; double titleWidth; boolean brokeWord;
    /** Words to mark as with a highlighter (the card's changed meaning) and, once painted, the boxes they took. */
    String mark; final List<java.awt.geom.Rectangle2D> marks = new ArrayList<>();
    Text(String title, String body) { this.title = title; this.body = body; }

    double layout(Graphics2D g, double width, double ts, double bs, boolean paint, double x, double y) {
      double cy = y;
      Font tf = new Font(Font.SERIF, Font.ITALIC, 10).deriveFont((float) ts);
      for (String line : title.split("\n")) {
        if (keep != null) {   // a green or Tactician face: centred in the title's width, round the art
          double tw = titleWidth > 0 ? titleWidth : width;
          boolean was = brokeWord; brokeWord = false;
          para(g, line, tf, tf, TITLE, tw, false, x + (width - tw) / 2, cy, 0.95);
          if (brokeWord) tw = width;   // a word longer than the printed title's width: the room's width
          brokeWord = was;
          cy = para(g, line, tf, tf, TITLE, tw, paint, x + (width - tw) / 2, cy, 0.95);
          continue;
        }
        boolean beside = cy - y < 40 && badgeInset > 0;   // first title line sits beside the badge
        cy = para(g, line, tf, tf, TITLE, beside ? width - badgeInset : width, paint, beside ? x + badgeInset : x, cy, 0.95);
      }
      cy += bs * 0.35;
      Font bf = new Font(Font.SERIF, Font.PLAIN, 10).deriveFont((float) bs), bi = bf.deriveFont(Font.ITALIC);
      for (String p : body.split("\n")) {
        if (p.trim().isEmpty()) continue;
        boolean allItalic = p.startsWith("*") && p.endsWith("*") && p.length() > 2;
        cy = para(g, allItalic ? p.substring(1, p.length() - 1) : p, allItalic ? bi : bf, bi, BODY, width, paint, x, cy, 1.0);
      }
      return cy - y;
    }

    /** One centred paragraph; *…* inside switches to the italic font. */
    double para(Graphics2D g, String text, Font f, Font italic, Color col, double width, boolean paint, double x, double y, double lead) {
      String plain = text.replace("*", "");
      if (plain.isEmpty()) return y;
      AttributedString as = new AttributedString(plain);
      as.addAttribute(TextAttribute.FONT, f);
      as.addAttribute(TextAttribute.FOREGROUND, col);
      int pos = 0; boolean it = false; int start = 0;
      for (int i = 0; i < text.length(); i++) {
        if (text.charAt(i) == '*') { if (it && pos > start) as.addAttribute(TextAttribute.FONT, italic, start, pos); it = !it; start = pos; }
        else pos++;
      }
      FontRenderContext frc = g.getFontRenderContext();
      LineBreakMeasurer lbm = new LineBreakMeasurer(as.getIterator(), java.text.BreakIterator.getLineInstance(), frc);
      double cy = y;
      LineMetrics lm = f.getLineMetrics("Ag", frc);
      while (lbm.getPosition() < plain.length()) {
        double lx = x, lw = width;
        if (keep != null) {   // narrower, alike on both sides, where the line would meet the art
          double top = cy, bot = cy + lm.getAscent() + lm.getDescent(), ins = 0;
          for (int k = 0; k + 3 < keep.length; k += 4)
            if (keep[k + 1] < bot && keep[k + 3] > top && keep[k] < x + width && keep[k + 2] > x)
              ins = Math.max(ins, (keep[k] + keep[k + 2]) / 2.0 < x + width / 2 ? keep[k + 2] - x + 4 : x + width - keep[k] + 4);
          ins = Math.min(ins, width * 0.3); lx = x + ins; lw = width - 2 * ins;
        }
        int at = lbm.getPosition();
        TextLayout tl = lbm.nextLayout((float) lw);
        int to = lbm.getPosition();
        if (keep != null && to < plain.length() && to > at && wordChar(plain.charAt(to - 1)) && wordChar(plain.charAt(to))) brokeWord = true;
        cy += tl.getAscent();
        if (paint && mark != null && col == BODY) {   // the marked words on this line, as the line sets them
          int m0 = plain.indexOf(mark), m1 = m0 + mark.length();
          if (m0 >= 0 && m0 < to && m1 > at) {
            double lineX = keep != null ? lx + (lw - tl.getAdvance()) / 2 : (float) (lx + (lw - tl.getAdvance()) / 2);
            java.awt.Shape hs = tl.getLogicalHighlightShape(Math.max(m0, at) - at, Math.min(m1, to) - at);
            java.awt.geom.Rectangle2D r = AffineTransform.getTranslateInstance(lineX, cy).createTransformedShape(hs).getBounds2D();
            marks.add(g.getTransform().createTransformedShape(r).getBounds2D());
          }
        }
        if (paint && keep != null) {   // as outlines: the same letter shapes at every size (no small-size hinting)
          g.setColor(col); g.fill(tl.getOutline(AffineTransform.getTranslateInstance(lx + (lw - tl.getAdvance()) / 2, cy)));
        } else if (paint) tl.draw(g, (float) (lx + (lw - tl.getAdvance()) / 2), (float) cy);
        cy += (tl.getDescent() + tl.getLeading()) * lead;
      }
      return cy;
    }
  }

  /** A letter of a script that breaks only between words (a line broken inside such a word did not fit). */
  static boolean wordChar(char ch) {
    if (!Character.isLetterOrDigit(ch)) return false;
    Character.UnicodeScript sc = Character.UnicodeScript.of(ch);
    return sc == Character.UnicodeScript.LATIN || sc == Character.UnicodeScript.GREEK || sc == Character.UnicodeScript.CYRILLIC;
  }

  // ---------------------------------------------------------------- Counter-attack overprinted (#158)
  /** The light blue of the overprint, as in the v4 and v5 modules. */
  static final Color OVER_FILL = new Color(120, 190, 255), OVER_EDGE = new Color(10, 30, 70, 220);
  /**
   * A card picture overprinted in light blue with another card's name across its middle (Counter-attack and the card it
   * becomes, as in the v4 and v5 modules: Mark, 9 Nov 2026), and under it, smaller, an optional second line (EPIC: the
   * section it plays in). The name takes two lines at most, as large as the card's width allows.
   */
  public static BufferedImage overprint(BufferedImage im, String name, String sub) {
    if (im == null || name == null || "OFF".equals(ViewOptions.caOverprint())) return im;
    boolean middle = "MIDDLE".equals(ViewOptions.caOverprint());
    int W = im.getWidth(), H = im.getHeight();
    BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.drawImage(im, 0, 0, null);
    // over the card's picture, not its text (Mark, 10 Nov 2026: "fit it over the graphic so that normal text can still be
    // read"): one line, the type made smaller for a long name; two lines only if one would be too small to read
    List<String> lines = new ArrayList<>(); lines.add(name);
    Font f0 = new Font("Serif", Font.BOLD | Font.ITALIC, Math.max(10, H / 9));
    g.setFont(f0);
    float floor = Math.max(9f, H / 28f);
    while (g.getFontMetrics().stringWidth(name) > W * 0.86 && g.getFont().getSize2D() > floor) g.setFont(g.getFont().deriveFont(g.getFont().getSize2D() - 1f));
    String[] words = name.split(" ");
    if (g.getFontMetrics().stringWidth(name) > W * 0.86 && words.length > 1) {   // still too long: two lines
      int cut = (words.length + 1) / 2; lines.clear();
      lines.add(String.join(" ", Arrays.copyOfRange(words, 0, cut))); lines.add(String.join(" ", Arrays.copyOfRange(words, cut, words.length)));
      g.setFont(f0.deriveFont(f0.getSize2D() * 0.8f));
      for (String l : lines) while (g.getFontMetrics().stringWidth(l) > W * 0.86 && g.getFont().getSize() > 8) g.setFont(g.getFont().deriveFont(g.getFont().getSize2D() - 1f));
    }
    Font main = g.getFont(), small = main.deriveFont(Math.max(8f, main.getSize2D() * 0.55f));
    FontMetrics fm = g.getFontMetrics(main), sm = g.getFontMetrics(small);
    if (sub != null) while (sm.stringWidth(sub) > W * 0.86 && small.getSize2D() > 7) { small = small.deriveFont(small.getSize2D() - 1f); sm = g.getFontMetrics(small); }
    int lh = fm.getHeight(), bh = lh * lines.size() + (sub != null ? sm.getHeight() : 0);
    int top = (int) Math.round((middle ? 0.5 : 0.82) * H - bh / 2.0);   // centred on the picture in the lower part of the card (or the middle)
    top = Math.max(0, Math.min(top, H - bh - lh / 3 - 2));
    g.setColor(new Color(255, 255, 255, 130)); g.fillRoundRect(W / 24, top - lh / 6, W - W / 12, bh + lh / 3, 12, 12);
    float stroke = Math.max(2f, main.getSize2D() / 9f);
    int y = top + fm.getAscent();
    for (String l : lines) { outline(g, l, main, (W - fm.stringWidth(l)) / 2f, y, stroke); y += lh; }
    if (sub != null) outline(g, sub, small, (W - sm.stringWidth(sub)) / 2f, y - fm.getAscent() + sm.getAscent(), Math.max(1.5f, stroke * 0.6f));
    g.dispose(); return out;
  }
  static void outline(Graphics2D g, String t, Font f, float x, float y, float stroke) {
    Shape sh = new TextLayout(t, f, g.getFontRenderContext()).getOutline(AffineTransform.getTranslateInstance(x, y));
    g.setColor(OVER_EDGE); g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.draw(sh);
    g.setColor(OVER_FILL); g.fill(sh);
  }
  /** Counter-attack as played (the In Play area, the card on the battlefield): overprinted with the card it became, else plain. */
  /** Counter-Attack as played, magnified on mouseover: the card it became laid over it (#158). */
  public static BufferedImage counterPlayedZoom(ccnue.engine.Game g) {
    BufferedImage im = image(Card.COUNTER_ATTACK);
    Card e = g == null ? null : g.effectiveCard();
    if (e == null || e == Card.COUNTER_ATTACK || im == null) return im;
    synchronized (CardFaces.class) { return CACHE.computeIfAbsent("layerg:" + gmt + I18n.language() + e.name(), k -> layered(im, Collections.singletonList(e), null, true)); }
  }
  public static BufferedImage counterPlayed(ccnue.engine.Game g) {
    BufferedImage im = image(Card.COUNTER_ATTACK);
    Card e = g == null ? null : g.effectiveCard();
    if (e == null || e == Card.COUNTER_ATTACK || im == null) return im;
    synchronized (CardFaces.class) { return CACHE.computeIfAbsent("over:" + ViewOptions.caOverprint() + gmt + I18n.language() + e.name(), k -> overprint(im, I18n.card(e), null)); }
  }
  /** A card picture in greyscale, its transparency kept (the card a Counter-Attack copied, as it lies over it). */
  static BufferedImage greyscale(BufferedImage im) {
    BufferedImage out = new BufferedImage(im.getWidth(), im.getHeight(), BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = out.createGraphics(); g.drawImage(im, 0, 0, null); g.dispose();
    int[] px = out.getRGB(0, 0, out.getWidth(), out.getHeight(), null, 0, out.getWidth());
    for (int i = 0; i < px.length; i++) {
      int c = px[i], v = (((c >> 16) & 255) * 30 + ((c >> 8) & 255) * 59 + (c & 255) * 11) / 100;
      px[i] = (c & 0xff000000) | (v << 16) | (v << 8) | v;
    }
    out.setRGB(0, 0, out.getWidth(), out.getHeight(), px, 0, out.getWidth());
    return out;
  }
  /**
   * What a Counter-Attack in side s's hand would copy now, for the tag on the card itself (Mark, 3 Dec 2026: "not easy to
   * see what card is available for counter attack"): the card's name, "No card to copy", or null when the overprint is
   * Off. Only public facts: the other side's last card, as played.
   */
  public static String counterTag(ccnue.engine.Game g, ccue.engine.Side s) {
    if (g == null || s == null || "OFF".equals(ViewOptions.caOverprint()) || !g.counterAttackLive(s)) return null;   // void: nothing shown (Mark, 3 Dec 2026)
    Card copy = g.counterAttackPreview(s);
    return copy == null ? I18n.t("ui.cardplay.counterNone") : I18n.card(copy);
  }
  /**
   * Counter-attack in its holder's hand, hovered (#158): overprinted with the card it would play now and, beside it, that
   * card's own face (its orders and section; EPIC: the section it would be played in when the card names none), or "No
   * card to copy". Only public facts: the other side's last card, as played.
   */
  public static BufferedImage counterHover(ccnue.engine.Game g, ccue.engine.Side s) {
    BufferedImage ca = image(Card.COUNTER_ATTACK); if (ca == null || g == null || s == null) return ca;
    if (!g.counterAttackLive(s)) return ca;   // void between s's card play and the other side's next: no out-of-date card (Mark, 3 Dec 2026)
    Card copy = g.counterAttackPreview(s);
    if (copy == null) return overprint(ca, I18n.t("ui.cardplay.counterNone"), null);
    ccnue.engine.Board.Flank f = g.counterAttackSection(s);
    String sub = f == null ? null : I18n.r(g, ccue.engine.Msg.of("ui.cardplay.counterSection", f));
    return layered(ca, Collections.singletonList(copy), sub);
  }
  /**
   * The card(s) Counter-Attack plays, laid over it and cascading down and to the right, so Counter-Attack shows above
   * and to the left with its title clearly seen (Mark, 10 Nov 2026: the mouseover, not the overprint; it copes with the
   * up to 3 cards a Grand Battle plays). sub: the section it plays in, tagged at the foot of the top card (or null).
   */
  public static BufferedImage layered(BufferedImage ca, List<Card> copies, String sub) { return layered(ca, copies, sub, false); }
  /**
   * grey: the copied card(s) in greyscale (core standard "Last turn's cards and Counter-Attack", Mark, 22 Nov 2026): wherever
   * a Counter-Attack in play shows the card it copied; in colour only while the player is choosing it (its hover in the hand).
   */
  public static BufferedImage layered(BufferedImage ca, List<Card> copies, String sub, boolean grey) {
    if (ca == null || copies == null || copies.isEmpty()) return ca;
    List<BufferedImage> faces = new ArrayList<>(); List<Card> shownCards = new ArrayList<>();
    for (Card c : copies.subList(0, Math.min(3, copies.size()))) { BufferedImage f = image(c); if (f != null) { faces.add(grey ? greyscale(f) : f); shownCards.add(c); } }
    if (faces.isEmpty()) return overprint(ca, I18n.card(copies.get(0)), sub);
    int W = ca.getWidth(), H = ca.getHeight();
    int dx = Math.round(W * 0.16f), dy = Math.round(H * 0.30f), sx = Math.round(W * 0.10f), sy = Math.round(H * 0.24f);   // to the first, then each next (each title shows)
    int n = faces.size(), ox = dx + (n - 1) * sx, oy = dy + (n - 1) * sy;
    BufferedImage out = new BufferedImage(Math.max(W, ox + W) + 6, oy + H + 6, BufferedImage.TYPE_INT_ARGB);
    Graphics2D gr = out.createGraphics();
    gr.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    gr.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    gr.drawImage(ca, 0, 0, null);
    int fw = W, x = dx, y = dy;
    for (int k = 0; k < faces.size(); k++) {
      BufferedImage face = faces.get(k);
      fw = face.getWidth() * H / face.getHeight();
      gr.setColor(new Color(0, 0, 0, 90)); gr.fillRoundRect(x + 5, y + 6, fw, H, 14, 14);   // a soft shadow under each card laid on top
      gr.drawImage(face, x, y, fw, H, null);
      if (k < faces.size() - 1 && shownCards.get(k).section) {   // a section card under another: its title (below its bicorne) is
        String nm = I18n.card(shownCards.get(k));                 // covered, so its name goes in the strip that shows
        Font tf = new Font("Serif", Font.BOLD | Font.ITALIC, Math.max(10, H / 14));
        FontMetrics fm = gr.getFontMetrics(tf);
        while (fm.stringWidth(nm) > fw * 0.8 && tf.getSize() > 8) { tf = tf.deriveFont(tf.getSize2D() - 1f); fm = gr.getFontMetrics(tf); }
        float tx = x + (fw - fm.stringWidth(nm)) / 2f + sx / 2f, ty = y + sy * 0.55f + fm.getAscent() / 2f;
        gr.setColor(new Color(255, 255, 255, 170)); gr.fillRoundRect(Math.round(tx) - 8, Math.round(ty - fm.getAscent()) - 3, fm.stringWidth(nm) + 16, fm.getHeight() + 4, 10, 10);
        outline(gr, nm, tf, tx, ty, Math.max(1.5f, tf.getSize2D() / 9f));
      }
      x += sx; y += sy;
    }
    x -= sx; y -= sy;
    if (sub != null) {   // the section it plays in (a section card is mirrored): a small blue tag at the foot of the top card
      Font tf = new Font("Serif", Font.BOLD | Font.ITALIC, Math.max(10, H / 16));
      FontMetrics fm = gr.getFontMetrics(tf);
      while (fm.stringWidth(sub) > fw * 0.86 && tf.getSize() > 8) { tf = tf.deriveFont(tf.getSize2D() - 1f); fm = gr.getFontMetrics(tf); }
      float tx = x + (fw - fm.stringWidth(sub)) / 2f, ty = y + H * 0.93f;
      gr.setColor(new Color(255, 255, 255, 150)); gr.fillRoundRect(Math.round(tx) - 8, Math.round(ty - fm.getAscent()) - 4, fm.stringWidth(sub) + 16, fm.getHeight() + 6, 10, 10);
      outline(gr, sub, tf, tx, ty, Math.max(1.5f, tf.getSize2D() / 9f));
    }
    gr.dispose(); return out;
  }
}

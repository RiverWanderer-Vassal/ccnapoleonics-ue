// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.ui.PieceHit;

import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.awt.image.BufferedImageOp;
import java.awt.image.ImageObserver;
import java.awt.image.RenderedImage;
import java.awt.image.renderable.RenderableImage;
import java.text.AttributedCharacterIterator;
import java.util.Map;

/**
 * The pieces' paint, recorded as it is drawn for core {@link PieceHit} (core v0.251.1, "A click means the topmost thing
 * drawn at that point"; Mark, 2 Jan 2027). It draws exactly as the Graphics2D it wraps, and while a piece is being painted
 * ({@link Rec#id} set) each picture it draws is added with {@link PieceHit#addImage} (its drawn pixels, through the real
 * transform, in the click coordinates) and each filled shape with {@link PieceHit#add}, in the real paint order. Lines and
 * text are not added (a name on a block lies on the block). What is not the piece itself (shadows, the base cue, the
 * strength disc, the name plate) is painted with {@link Rec#off} raised.
 */
final class HitGraphics extends Graphics2D {
  /** What is being recorded, shared by every copy made with create(). */
  static final class Rec {
    final PieceHit hit;
    /** Painting coordinates at the start of paintComponent to click (component) coordinates. */
    final AffineTransform toClick;
    int id = -1; PieceHit.Role role = PieceHit.Role.UNIT; int off;
    Rec(PieceHit hit, AffineTransform base) {
      this.hit = hit;
      AffineTransform inv;
      try { inv = base.createInverse(); } catch (NoninvertibleTransformException e) { inv = new AffineTransform(); }
      toClick = inv;
    }
    boolean on() { return id >= 0 && off == 0; }
  }

  private final Graphics2D g;
  final Rec rec;
  HitGraphics(Graphics2D g, Rec rec) { this.g = g; this.rec = rec; }

  /** The recorder behind g, or null. */
  static Rec of(Graphics g) { return g instanceof HitGraphics ? ((HitGraphics) g).rec : null; }
  /** Paint r with recording held off (shadows, rings, plates). */
  static void off(Graphics g, Runnable r) {
    Rec x = of(g); if (x != null) x.off++;
    try { r.run(); } finally { if (x != null) x.off--; }
  }

  // the transform from what is drawn now to click coordinates
  private AffineTransform now() { AffineTransform t = new AffineTransform(rec.toClick); t.concatenate(g.getTransform()); return t; }
  private Shape clipNow() { Shape c = g.getClip(); return c == null ? null : clickOf(g.getTransform(), c); }
  private Shape clickOf(AffineTransform user, Shape s) {
    // getClip is in user space: to device (user) and then to click
    AffineTransform t = new AffineTransform(rec.toClick); t.concatenate(user); return t.createTransformedShape(s);
  }

  private void noteImage(Image img, AffineTransform imageToUser) {
    if (!rec.on() || !(img instanceof BufferedImage) || imageToUser == null) return;
    BufferedImage b = (BufferedImage) img;
    AffineTransform t = now(); t.concatenate(imageToUser);
    Shape clip = clipNow();
    if (clip != null) {
      Shape bounds = t.createTransformedShape(new Rectangle2D.Double(0, 0, b.getWidth(), b.getHeight()));
      if (!clip.contains(bounds.getBounds2D())) {   // a picture drawn into a clip (a portrait in a block's face): the clipped part
        Area a = new Area(clip); a.intersect(new Area(bounds));
        rec.hit.add(rec.id, rec.role, a); return;
      }
    }
    rec.hit.addImage(rec.id, rec.role, b, t);
  }
  private void noteShape(Shape s) {
    if (!rec.on() || s == null) return;
    Shape c = now().createTransformedShape(s);
    Shape clip = clipNow();
    if (clip != null && !clip.contains(c.getBounds2D())) { Area a = new Area(clip); a.intersect(new Area(c)); c = a; }
    rec.hit.add(rec.id, rec.role, c);
  }
  private static AffineTransform place(double x, double y, double w, double h, int iw, int ih) {
    AffineTransform t = AffineTransform.getTranslateInstance(x, y); if (iw > 0 && ih > 0) t.scale(w / iw, h / ih); return t;
  }

  // ------------------------------------------------------------------ recorded

  @Override public boolean drawImage(Image img, AffineTransform xform, ImageObserver obs) { boolean r = g.drawImage(img, xform, obs); noteImage(img, xform == null ? new AffineTransform() : xform); return r; }
  @Override public boolean drawImage(Image img, int x, int y, ImageObserver o) {
    boolean r = g.drawImage(img, x, y, o);
    if (img instanceof BufferedImage) noteImage(img, AffineTransform.getTranslateInstance(x, y));
    return r;
  }
  @Override public boolean drawImage(Image img, int x, int y, int w, int h, ImageObserver o) {
    boolean r = g.drawImage(img, x, y, w, h, o);
    if (img instanceof BufferedImage) noteImage(img, place(x, y, w, h, ((BufferedImage) img).getWidth(), ((BufferedImage) img).getHeight()));
    return r;
  }
  @Override public boolean drawImage(Image img, int x, int y, Color bg, ImageObserver o) { boolean r = g.drawImage(img, x, y, bg, o); if (img instanceof BufferedImage) noteImage(img, AffineTransform.getTranslateInstance(x, y)); return r; }
  @Override public boolean drawImage(Image img, int x, int y, int w, int h, Color bg, ImageObserver o) {
    boolean r = g.drawImage(img, x, y, w, h, bg, o);
    if (img instanceof BufferedImage) noteImage(img, place(x, y, w, h, ((BufferedImage) img).getWidth(), ((BufferedImage) img).getHeight()));
    return r;
  }
  @Override public boolean drawImage(Image img, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2, ImageObserver o) {
    boolean r = g.drawImage(img, dx1, dy1, dx2, dy2, sx1, sy1, sx2, sy2, o);
    noteCrop(img, dx1, dy1, dx2, dy2, sx1, sy1, sx2, sy2);
    return r;
  }
  @Override public boolean drawImage(Image img, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2, Color bg, ImageObserver o) {
    boolean r = g.drawImage(img, dx1, dy1, dx2, dy2, sx1, sy1, sx2, sy2, bg, o);
    noteCrop(img, dx1, dy1, dx2, dy2, sx1, sy1, sx2, sy2);
    return r;
  }
  private void noteCrop(Image img, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2) {
    if (!rec.on() || !(img instanceof BufferedImage)) return;
    BufferedImage b = (BufferedImage) img;
    int x0 = Math.max(0, Math.min(sx1, sx2)), y0 = Math.max(0, Math.min(sy1, sy2));
    int x1 = Math.min(b.getWidth(), Math.max(sx1, sx2)), y1 = Math.min(b.getHeight(), Math.max(sy1, sy2));
    if (x1 <= x0 || y1 <= y0 || sx1 == sx2 || sy1 == sy2) return;
    BufferedImage sub = b.getSubimage(x0, y0, x1 - x0, y1 - y0);
    double sx = (dx2 - dx1) / (double) (sx2 - sx1), sy = (dy2 - dy1) / (double) (sy2 - sy1);
    AffineTransform t = AffineTransform.getTranslateInstance(dx1 + (x0 - sx1) * sx, dy1 + (y0 - sy1) * sy); t.scale(sx, sy);
    noteImage(sub, t);
  }
  @Override public void drawImage(BufferedImage img, BufferedImageOp op, int x, int y) { g.drawImage(img, op, x, y); noteImage(op == null ? img : op.filter(img, null), AffineTransform.getTranslateInstance(x, y)); }
  @Override public void drawRenderedImage(RenderedImage img, AffineTransform xform) { g.drawRenderedImage(img, xform); if (img instanceof BufferedImage) noteImage((BufferedImage) img, xform); }
  @Override public void drawRenderableImage(RenderableImage img, AffineTransform xform) { g.drawRenderableImage(img, xform); }
  @Override public void fill(Shape s) { g.fill(s); noteShape(s); }
  @Override public void fillRect(int x, int y, int w, int h) { g.fillRect(x, y, w, h); noteShape(new Rectangle(x, y, w, h)); }
  @Override public void fillRoundRect(int x, int y, int w, int h, int aw, int ah) { g.fillRoundRect(x, y, w, h, aw, ah); noteShape(new RoundRectangle2D.Double(x, y, w, h, aw, ah)); }
  @Override public void fillOval(int x, int y, int w, int h) { g.fillOval(x, y, w, h); noteShape(new Ellipse2D.Double(x, y, w, h)); }
  @Override public void fillArc(int x, int y, int w, int h, int s, int a) { g.fillArc(x, y, w, h, s, a); noteShape(new Arc2D.Double(x, y, w, h, s, a, Arc2D.PIE)); }
  @Override public void fillPolygon(int[] xs, int[] ys, int n) { g.fillPolygon(xs, ys, n); noteShape(new Polygon(xs, ys, n)); }

  // ------------------------------------------------------------------ handed through

  @Override public void draw(Shape s) { g.draw(s); }
  @Override public boolean hit(Rectangle r, Shape s, boolean onStroke) { return g.hit(r, s, onStroke); }
  @Override public void drawString(String s, int x, int y) { g.drawString(s, x, y); }
  @Override public void drawString(String s, float x, float y) { g.drawString(s, x, y); }
  @Override public void drawString(AttributedCharacterIterator it, int x, int y) { g.drawString(it, x, y); }
  @Override public void drawString(AttributedCharacterIterator it, float x, float y) { g.drawString(it, x, y); }
  @Override public void drawGlyphVector(GlyphVector gv, float x, float y) { g.drawGlyphVector(gv, x, y); }
  @Override public void drawLine(int x1, int y1, int x2, int y2) { g.drawLine(x1, y1, x2, y2); }
  @Override public void drawRect(int x, int y, int w, int h) { g.drawRect(x, y, w, h); }
  @Override public void clearRect(int x, int y, int w, int h) { g.clearRect(x, y, w, h); }
  @Override public void drawRoundRect(int x, int y, int w, int h, int aw, int ah) { g.drawRoundRect(x, y, w, h, aw, ah); }
  @Override public void drawOval(int x, int y, int w, int h) { g.drawOval(x, y, w, h); }
  @Override public void drawArc(int x, int y, int w, int h, int s, int a) { g.drawArc(x, y, w, h, s, a); }
  @Override public void drawPolyline(int[] xs, int[] ys, int n) { g.drawPolyline(xs, ys, n); }
  @Override public void drawPolygon(int[] xs, int[] ys, int n) { g.drawPolygon(xs, ys, n); }
  @Override public void copyArea(int x, int y, int w, int h, int dx, int dy) { g.copyArea(x, y, w, h, dx, dy); }
  @Override public void translate(int x, int y) { g.translate(x, y); }
  @Override public void translate(double x, double y) { g.translate(x, y); }
  @Override public void rotate(double t) { g.rotate(t); }
  @Override public void rotate(double t, double x, double y) { g.rotate(t, x, y); }
  @Override public void scale(double sx, double sy) { g.scale(sx, sy); }
  @Override public void shear(double sx, double sy) { g.shear(sx, sy); }
  @Override public void transform(AffineTransform t) { g.transform(t); }
  @Override public void setTransform(AffineTransform t) { g.setTransform(t); }
  @Override public AffineTransform getTransform() { return g.getTransform(); }
  @Override public void setStroke(Stroke s) { g.setStroke(s); }
  @Override public Stroke getStroke() { return g.getStroke(); }
  @Override public void clip(Shape s) { g.clip(s); }
  @Override public void setClip(Shape s) { g.setClip(s); }
  @Override public void setClip(int x, int y, int w, int h) { g.setClip(x, y, w, h); }
  @Override public void clipRect(int x, int y, int w, int h) { g.clipRect(x, y, w, h); }
  @Override public Shape getClip() { return g.getClip(); }
  @Override public Rectangle getClipBounds() { return g.getClipBounds(); }
  @Override public Graphics create() { return new HitGraphics((Graphics2D) g.create(), rec); }
  @Override public void dispose() { g.dispose(); }
  @Override public GraphicsConfiguration getDeviceConfiguration() { return g.getDeviceConfiguration(); }
  @Override public void setComposite(Composite c) { g.setComposite(c); }
  @Override public Composite getComposite() { return g.getComposite(); }
  @Override public void setPaint(Paint p) { g.setPaint(p); }
  @Override public Paint getPaint() { return g.getPaint(); }
  @Override public void setRenderingHint(RenderingHints.Key k, Object v) { g.setRenderingHint(k, v); }
  @Override public Object getRenderingHint(RenderingHints.Key k) { return g.getRenderingHint(k); }
  @Override public void setRenderingHints(Map<?, ?> h) { g.setRenderingHints(h); }
  @Override public void addRenderingHints(Map<?, ?> h) { g.addRenderingHints(h); }
  @Override public RenderingHints getRenderingHints() { return g.getRenderingHints(); }
  @Override public void setBackground(Color c) { g.setBackground(c); }
  @Override public Color getBackground() { return g.getBackground(); }
  @Override public FontRenderContext getFontRenderContext() { return g.getFontRenderContext(); }
  @Override public Color getColor() { return g.getColor(); }
  @Override public void setColor(Color c) { g.setColor(c); }
  @Override public void setPaintMode() { g.setPaintMode(); }
  @Override public void setXORMode(Color c) { g.setXORMode(c); }
  @Override public Font getFont() { return g.getFont(); }
  @Override public void setFont(Font f) { g.setFont(f); }
  @Override public FontMetrics getFontMetrics(Font f) { return g.getFontMetrics(f); }
}

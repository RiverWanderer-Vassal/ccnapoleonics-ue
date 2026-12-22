package ccnue.ui;
import java.awt.*; import java.awt.image.*; import javax.swing.*;
/** The card ahead of the prompt: same size, sharp at 200% (Allan, 22 Dec 2026). Run with xvfb-run on build/mod. */
public class SharpCardCheck {
  static double diff(BufferedImage a, BufferedImage b) { long t = 0; int n = 0; for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) { int p = a.getRGB(x, y), q = b.getRGB(x, y); for (int s = 0; s < 24; s += 8) { t += Math.abs(((p >> s) & 255) - ((q >> s) & 255)); n++; } } return t / (double) n; }
  static BufferedImage paint(ImageIcon ic, double scale) {
    BufferedImage o = new BufferedImage((int) Math.round(ic.getIconWidth() * scale), (int) Math.round(ic.getIconHeight() * scale), BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = o.createGraphics(); g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.scale(scale, scale); ic.paintIcon(null, g, 0, 0); g.dispose(); return o;
  }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    BufferedImage card = CardFaces.image(ccnue.engine.Card.values()[3]);
    System.out.println("card art " + card.getWidth() + "x" + card.getHeight());
    int h = 40; boolean ok = true;
    ImageIcon old = GamePanel.icon(card, h), sharp = GamePanel.sharpIcon(card, h);
    System.out.println("size old " + old.getIconWidth() + "x" + old.getIconHeight() + ", new " + sharp.getIconWidth() + "x" + sharp.getIconHeight());
    ok &= old.getIconWidth() == sharp.getIconWidth() && old.getIconHeight() == sharp.getIconHeight();
    JLabel l1 = new JLabel("Play a card", old, SwingConstants.LEFT), l2 = new JLabel("Play a card", sharp, SwingConstants.LEFT);
    System.out.println("label height old " + l1.getPreferredSize().height + ", new " + l2.getPreferredSize().height);
    ok &= l1.getPreferredSize().equals(l2.getPreferredSize());
    for (double sc : new double[] { 1, 2 }) {
      int W = (int) Math.round(old.getIconWidth() * sc), H = (int) Math.round(h * sc);
      BufferedImage ref = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB); Graphics2D g = ref.createGraphics(); g.drawImage(card.getScaledInstance(W, H, Image.SCALE_SMOOTH), 0, 0, null); g.dispose();
      double dOld = diff(paint(old, sc), ref), dNew = diff(paint(sharp, sc), ref);
      System.out.printf("at %.0f%%: difference from a true %dpx card: old %.1f, new %.1f%n", sc * 100, H, dOld, dNew);
      if (sc == 2) ok &= dNew < dOld / 2;
      if (sc == 1) ok &= dNew < 1;
    }
    System.out.println(ok ? "ALL OK" : "FAIL"); System.exit(0);
  }
}

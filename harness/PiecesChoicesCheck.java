package ccnue.ui;
import java.awt.image.BufferedImage;
import java.util.*;
import ccnue.engine.*;
/** Core "Pieces choices" in the full build: five choices, each round-trips, the two one-block styles draw differently,
 *  the earlier list's choices carry over, and the 12 Days list is unchanged. */
public final class PiecesChoicesCheck {
  static int checks, bad;
  static void check(boolean ok, String what) { checks++; if (!ok) { bad++; System.out.println("FAIL " + what); } }
  /** The look once it has settled: hashed until two renders in a row agree (the panel animates for a moment). */
  static long steady(GamePanel p) { long a = hash(p); for (int i = 0; i < 20; i++) { try { Thread.sleep(150); } catch (InterruptedException e) { } long b = hash(p); if (a == b) return a; a = b; } return a; }
  static long hash(GamePanel p) {
    long[] out = new long[1];
    try { javax.swing.SwingUtilities.invokeAndWait(() -> out[0] = hashNow(p)); } catch (Exception e) { throw new RuntimeException(e); }
    return out[0];
  }
  static long hashNow(GamePanel p) {
    p.setSize(1440, 875); Standalone.layout(p); p.refresh();
    BufferedImage im = new BufferedImage(1440, 875, BufferedImage.TYPE_INT_RGB); java.awt.Graphics2D g = im.createGraphics(); p.paint(g); g.dispose();
    long h = 0; for (int y = 0; y < 875; y += 2) for (int x = 0; x < 1440; x += 2) h = h * 31 + im.getRGB(x, y); return h;
  }
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    ViewOptions.fiveChoices = false;
    check(Arrays.equals(ViewOptions.pieceModes(), new String[] { "BLOCKS", "FIGURES", "LABELS", "V5" }), "12 Days list unchanged: " + Arrays.toString(ViewOptions.pieceModes()));
    check(ViewOptions.pieceName("LABELS").equals(I18n.t("ui.pieces.LABELS")), "12 Days Labels name unchanged");
    ViewOptions.fiveChoices = true;
    check(Arrays.equals(ViewOptions.pieceModes(), ViewOptions.PIECES_CORE), "five choices: " + Arrays.toString(ViewOptions.pieceModes()));
    String[] names = { "Blocks", "Figures", "One block, with a number", "One block, with strength icons", "Labels" };
    for (int i = 0; i < 5; i++) check(ViewOptions.pieceName(ViewOptions.PIECES_CORE[i]).equals(names[i]), "name " + ViewOptions.pieceName(ViewOptions.PIECES_CORE[i]));
    for (String m : ViewOptions.PIECES_CORE) { check(ViewOptions.pieceTip(m) != null && !ViewOptions.pieceTip(m).startsWith("ui."), "hover detail for " + m); ViewOptions.setPieces(m); check(ViewOptions.pieces().equals(m), "round trip " + m + " -> " + ViewOptions.pieces()); }
    ViewOptions.setV5Counters(false, false); check("ONE_ICONS".equals(ViewOptions.carriedPiece(I18n.t("ui.pieces.V5"))), "v5 counters carried over as icons");
    ViewOptions.setV5Counters(true, false); check("ONE_NUMBER".equals(ViewOptions.carriedPiece(I18n.t("ui.pieces.V5"))), "v5 counters with number carried over");
    check("LABELS".equals(ViewOptions.carriedPiece(I18n.t("ui.pieces.LABELS"))), "v4 counters carried over as Labels");
    check(ViewOptions.carriedPiece("Blocks") == null, "Blocks needs no carrying");
    Scenario sc = null; for (String t : Scenario.builtIn()) { Scenario s = Scenario.parse(t); if (s.code.equals("B001")) sc = s; }
    Game g = new Game(sc, new Random(1)); g.start(Collections.emptySet());
    Standalone st = new Standalone(g); st.panel = new GamePanel(st); st.panel.tourStep = -1; st.panel.tourShown = true;
    Map<String, Long> h = new HashMap<>();
    for (String m : ViewOptions.PIECES_CORE) { javax.swing.SwingUtilities.invokeAndWait(() -> ViewOptions.setPieces(m)); h.put(m, steady(st.panel)); }
    check(!h.get("ONE_NUMBER").equals(h.get("ONE_ICONS")), "number and icons draw differently");
    check(new HashSet<>(h.values()).size() == 5, "five different looks (" + new HashSet<>(h.values()).size() + ")");
    javax.swing.SwingUtilities.invokeAndWait(() -> ViewOptions.set(ViewOptions.Opt.STRENGTH, false));
    javax.swing.SwingUtilities.invokeAndWait(() -> ViewOptions.setPieces("LABELS")); long l0 = steady(st.panel); javax.swing.SwingUtilities.invokeAndWait(() -> ViewOptions.set(ViewOptions.Opt.STRENGTH, true)); long l1 = steady(st.panel);
    check(l0 == l1, "Labels show the number whatever the strength-numbers tick");
    System.out.println(bad == 0 ? "ALL OK (" + checks + " checks)" : bad + " FAILED");
    System.exit(bad == 0 ? 0 : 1);
  }
}

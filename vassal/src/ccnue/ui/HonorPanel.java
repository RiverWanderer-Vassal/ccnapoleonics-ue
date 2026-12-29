// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.ui.Tip;

import ccnue.engine.*;
import ccue.engine.Side;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.*;

/**
 * Leaders of Honor (Inspired Tacticians, a Community option): one row per Personality card in play, with the leader's
 * portrait (tools/make_loh_portraits.py), his name, and the card's state: Front up or Fatigued, Coup de Main used, a
 * tucked Tactician card, or out of play. Hover a row for the card's actions. Hidden when no card is in play.
 */
final class HonorPanel extends JComponent {
  static final int ROW = 44, HEAD = 20;
  private final Controller c;
  HonorPanel(Controller c, java.util.function.IntConsumer open) {
    this.c = c; setToolTipText(""); setOpaque(true); setBackground(GamePanel.DARK);
    addMouseListener(new java.awt.event.MouseAdapter() {   // a row opens the leader's Personality card
      @Override public void mouseClicked(MouseEvent e) {
        int i = (e.getY() - HEAD) / ROW; List<Object[]> rs = rows();
        if (e.getY() >= HEAD && i >= 0 && i < rs.size() && rs.get(i)[2] != null) open.accept(((Piece) rs.get(i)[2]).id);
      }
    });
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
  }

  List<Object[]> rows() { Game g = c.game(); return g == null ? java.util.Collections.emptyList() : g.honorCards(); }
  void update() {
    boolean show = !rows().isEmpty();
    if (show != isVisible()) setVisible(show);
    revalidate(); repaint();
  }
  @Override public Dimension getPreferredSize() { int n = rows().size(); return new Dimension(GamePanel.EAST_W - 10, n == 0 ? 0 : HEAD + n * ROW + 6); }

  static String key(String name) {
    String s = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFKD).replaceAll("[^\\p{ASCII}]", "");
    return s.replaceAll("[^A-Za-z0-9]", "");
  }

  @Override protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    g.setColor(getBackground()); g.fillRect(0, 0, getWidth(), getHeight());
    g.setColor(new Color(255, 230, 160)); g.setFont(new Font("SansSerif", Font.BOLD, 11));
    g.drawString(I18n.t("ui.loh.title").toUpperCase(), 8, 14);
    Game game = c.game(); int y = HEAD;
    for (Object[] r : rows()) {
      Side side = (Side) r[0]; String name = (String) r[1]; Piece ld = (Piece) r[2];
      boolean fatigued = (Boolean) r[3], coupUsed = (Boolean) r[4], out = (Boolean) r[5], tucked = (Boolean) r[10];
      boolean french = game != null && "FRENCH".equals(String.valueOf(game.scenario.sideNation.get(side)));
      Color band = french ? new Color(0x2a4d8f) : new Color(0x9b2b2b);
      g.setColor(new Color(0xf3ecd8)); g.fillRoundRect(6, y, getWidth() - 12, ROW - 4, 6, 6);
      g.setColor(band); g.fillRoundRect(6, y, 5, ROW - 4, 4, 4);
      BufferedImage por = Art.get("loh_" + key(name) + ".png");
      int px = 14, ph = ROW - 8, pw = ph * 84 / 106;
      if (por != null) {
        Composite old = g.getComposite();
        if (out || fatigued) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, out ? 0.35f : 0.7f));
        g.drawImage(por, px, y + 2, pw, ph, null);
        g.setComposite(old);
        g.setColor(new Color(0x5a4a2a)); g.drawRect(px, y + 2, pw, ph);
      }
      int tx = px + pw + 8;
      g.setColor(new Color(0x2a1d0a)); g.setFont(new Font("Serif", Font.BOLD, 14));
      g.drawString(ld != null && ld.name != null ? ld.name : name, tx, y + 16);
      String state = out ? I18n.t("ui.loh.out") : fatigued ? I18n.t("ui.loh.fatigued") : I18n.t("ui.loh.front");
      if (!out && coupUsed) state += " · " + I18n.t("ui.loh.coupUsed");
      if (!out && tucked) state += " · " + I18n.t("ui.loh.tucked");
      g.setFont(new Font("SansSerif", Font.PLAIN, 11));
      g.setColor(out ? new Color(0x8a8070) : fatigued ? new Color(0x9b5a1b) : new Color(0x2d6a2d));
      g.drawString(state, tx, y + 32);
      y += ROW;
    }
    g.dispose();
  }

  @Override public String getToolTipText(MouseEvent e) {
    int i = (e.getY() - HEAD) / ROW; List<Object[]> rs = rows();
    if (e.getY() < HEAD || i < 0 || i >= rs.size()) return null;
    Object[] r = rs.get(i); Piece ld = (Piece) r[2];
    return Tip.wrap(I18n.t("ui.loh.tip", ld != null && ld.name != null ? ld.name : r[1], I18n.card((Card) r[6]), r[7],
        I18n.text().tactician((Tactician) r[8]), I18n.text().tactician((Tactician) r[9])) + " " + I18n.t("ui.pc.click"));
  }
}

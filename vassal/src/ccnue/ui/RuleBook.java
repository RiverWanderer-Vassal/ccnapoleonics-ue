package ccnue.ui;

import java.awt.*;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import javax.swing.*;

/**
 * The rule book for the game's format (EPIC 2/4/6/8 players, Grand Battles 6/8 in either edition, Grand Battles 2/4 by
 * McGilchrist's two boards or GG's three sections): the official rules gathered for that format, with the variant's
 * changes and the module's own choices marked. Made by tools/rules/build.py from docs/rules/rules-src.txt (English).
 */
public final class RuleBook {
  private RuleBook() {}
  private static JFrame frame; private static String shown;

  /** The page for this game, or null (a standard game, or the page is missing). */
  public static String html(ccnue.engine.Game g) { return html(g == null ? null : g.rulesKey()); }
  /** A page by its key (epic2, gb8, solo-po3...), or null. */
  public static String html(String key) {
    if (key == null) return null;
    try (InputStream in = RuleBook.class.getResourceAsStream("/ccnue/rules/" + key + ".html")) {
      if (in == null) return null;
      String h = new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceFirst("<meta[^>]*>", "");
      if (!I18n.language().equals("en")) h = h.replaceFirst("<body>", "<body><p><i>" + I18n.t("ui.rules.english") + "</i></p>");
      return h;
    } catch (java.io.IOException e) { return null; }
  }
  /** The window's title for a page. */
  public static String title(String key) { return key.equals("solo-po3") ? I18n.t("ui.rules.soloPo3") : key.equals("solo-cdg") ? I18n.t("ui.rules.soloCdg") : I18n.t("ui.rules.title"); }
  /** A scrolling view of the page (for the Player Aids tab). */
  public static JScrollPane pane(String h) {
    JEditorPane ep = new JEditorPane("text/html", h); ep.setEditable(false); ep.setCaretPosition(0);
    JScrollPane sp = new JScrollPane(ep); sp.getVerticalScrollBar().setUnitIncrement(24); return sp;
  }
  /** Opens the rule book in its own window (More… › Rules for this game). */
  public static void show(Component near, ccnue.engine.Game g) { if (g != null) show(near, g.rulesKey()); }
  /** Opens a page by its key (Help › Rules). */
  public static void show(Component near, String key) {
    Coach.signal("rules.open");   // the module tutorial
    String h = html(key); if (h == null) return;
    if (frame != null && frame.isDisplayable() && key.equals(shown)) { frame.setState(Frame.NORMAL); frame.setVisible(true); frame.toFront(); return; }
    if (frame != null) frame.dispose();
    shown = key;
    frame = new JFrame(title(key));
    frame.add(pane(h));
    Dimension sc = Toolkit.getDefaultToolkit().getScreenSize();
    frame.setSize(Math.min(820, sc.width - 80), Math.min(1100, sc.height - 80));
    frame.setLocationRelativeTo(near);
    frame.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
    frame.setVisible(true);
  }
}

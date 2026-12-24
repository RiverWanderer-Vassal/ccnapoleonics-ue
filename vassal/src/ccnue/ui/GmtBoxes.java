// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.Component;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Find a copy (Help › About; once "Buy the game"): the Base Game and the seven expansions, each as its GMT box cover opening its page at GMT
 * Games (Mark, 20 Nov 2026: "use the same Buy game pop as CCA ... link the box images each to its GMT games page"), in
 * core's {@link ccue.ui.Boxes}. Covers: art/box_*.jpg|png, built by tools/make_box_covers.py (GMT art: never committed).
 * Under each box, BoardGamePrices, GeekMarket and eBay (Mark, 20 Nov 2026: "the game is often out of stock ... provide a
 * way into purchasing via boardgameprices, geekmarket and ebay"): searched for by the box's name, and GeekMarket by its
 * BoardGameGeek id (from BoardGameGeek's own pages, 20 Nov 2026).
 */
public final class GmtBoxes {
  private GmtBoxes() { }
  static final String GAME = "Commands & Colors: Napoleonics";
  /** art name, title (null: the Base Game, named in the player's language), page at GMT, BoardGameGeek id, search text.
   *  The pages are named without the printing (Mark, 20 Nov 2026): GMT finds a page by its number and shows it under its
   *  full name (each seen working that way, 20 Nov 2026); the Spanish Army's number is its 5th printing's, 1266. */
  static final String[][] BOXES = {
    { "box_base", null, "https://www.gmtgames.com/p-1251-commands-colors-napoleonics.aspx", "62222", "Commands & Colors Napoleonics" },
    { "box_exp1", "Expansion #1: The Spanish Army", "https://www.gmtgames.com/p-1266-commands-colors-napoleonics-expansion-1-the-spanish-army.aspx", "85768", "Commands & Colors Napoleonics Spanish Army" },
    { "box_exp2", "Expansion #2: The Russian Army", "https://www.gmtgames.com/p-916-commands-colors-napoleonics-expansion-2-the-russian-army.aspx", "112068", "Commands & Colors Napoleonics Russian Army" },
    { "box_exp3", "Expansion #3: The Austrian Army", "https://www.gmtgames.com/p-915-commands-colors-napoleonics-expansion-3-the-austrian-army.aspx", "112066", "Commands & Colors Napoleonics Austrian Army" },
    { "box_exp4", "Expansion #4: The Prussian Army", "https://www.gmtgames.com/p-1017-commands-colors-napoleonics-expansion-4-the-prussian-army.aspx", "112067", "Commands & Colors Napoleonics Prussian Army" },
    { "box_exp5", "Expansion #5: Generals, Marshals & Tacticians", "https://www.gmtgames.com/p-1019-commands-colors-napoleonics-expansion-5-generals-marshals-tacticians.aspx", "176406", "Commands & Colors Napoleonics Generals Marshals Tacticians" },
    { "box_exp6", "Expansion #6: EPIC Napoleonics", "https://www.gmtgames.com/p-1020-commands-colors-napoleonics-expansion-6-epic-napoleonics.aspx", "194084", "Commands & Colors Napoleonics EPIC Napoleonics" },
    { "box_exp7", "Expansion #7: The Grand Battles", "https://www.gmtgames.com/p-772-commands-colors-napoleonics-expansion-7-the-grand-battles.aspx", "304267", "Commands & Colors Napoleonics Grand Battles" },
  };

  /** A box's cover by its number (0 the Base Game, 1-7 the expansions), or null in a build without them. */
  static BufferedImage cover(int box) { return cover(BOXES[Math.max(0, Math.min(box, BOXES.length - 1))][0]); }
  public static BufferedImage cover(String art) { BufferedImage b = Art.get(art + ".jpg"); return b != null ? b : Art.get(art + ".png"); }

  public static List<ccue.ui.Boxes.Box> all() {
    List<ccue.ui.Boxes.Box> l = new ArrayList<>();
    for (String[] b : BOXES) l.add(new ccue.ui.Boxes.Box(b[1] == null ? GAME + "<br>(" + I18n.t("ui.box.base") + ")" : b[1], cover(b[0]), b[2], b[4], Integer.parseInt(b[3])));
    return l;
  }

  /** The base game's page at GMT (the About picture opens it). */
  public static String baseUrl() { return BOXES[0][2]; }
  /** The box's name in the player's language: "Commands & Colors: Napoleonics (Base Game)", "… Expansion #6: EPIC Napoleonics". */
  /** The boxes' short names, 0 the Base Game, for the Quick setup's boxes question. */
  public static List<String> names() {
    List<String> l = new java.util.ArrayList<>(); for (String[] b : BOXES) l.add(b[1] == null ? I18n.t("ui.box.base") : b[1]); return l;
  }
  public static String title(int box) {
    String[] b = BOXES[Math.max(0, Math.min(box, BOXES.length - 1))];
    return b[1] == null ? GAME + " (" + I18n.t("ui.box.base") + ")" : GAME + " " + b[1];
  }

  /**
   * The About picture's boxes, each opening its own page at GMT (Mark, 20 Nov 2026: "individual box segments should link
   * to the gmt game page for that box"), front-most first: the Base Game in front, then the fan of expansions behind it
   * as tools/build_about.py lays them out (#4 upright, then #3 and #5, #2 and #6, #1 and #7), cut off where the fan
   * fades out above the title.
   */
  public static List<ccue.ui.FrontDoor.Area> aboutAreas() {
    List<ccue.ui.FrontDoor.Area> l = new ArrayList<>();
    l.add(area(0, ccue.ui.FrontDoor.rotatedBox(450, 210, 168, 232, 0)));
    int[] angles = { -54, -36, -18, 0, 18, 36, 54 };
    java.awt.geom.Area fade = new java.awt.geom.Area(new java.awt.Rectangle(0, 0, 900, 318));
    for (int i : new int[] { 3, 2, 4, 1, 5, 0, 6 }) {
      double a = Math.toRadians(angles[i]), cx = 450 + 318 * Math.sin(a), cy = 440 - 318 * Math.cos(a);
      java.awt.geom.Area s = new java.awt.geom.Area(ccue.ui.FrontDoor.rotatedBox(cx, cy, 156, 206, angles[i])); s.intersect(fade);
      l.add(area(i + 1, s));
    }
    return l;
  }
  /** The same boxes as {@link #aboutAreas}, in the same order, drawn whole when the pointer lifts one to the front. */
  public static List<AboutLinks.Lift> aboutLifts() {
    List<AboutLinks.Lift> l = new ArrayList<>();
    l.add(new AboutLinks.Lift(cover(0), 450, 210, 232, 0));
    int[] angles = { -54, -36, -18, 0, 18, 36, 54 };
    for (int i : new int[] { 3, 2, 4, 1, 5, 0, 6 }) {
      double a = Math.toRadians(angles[i]);
      l.add(new AboutLinks.Lift(cover(i + 1), 450 + 318 * Math.sin(a), 440 - 318 * Math.cos(a), 206, angles[i]));
    }
    return l;
  }
  static ccue.ui.FrontDoor.Area area(int box, java.awt.Shape s) {
    String[] b = BOXES[box];
    String title = b[1] == null ? GAME + " (" + I18n.t("ui.box.base") + ")" : GAME + " " + b[1];
    return new ccue.ui.FrontDoor.Area(s, b[2], I18n.t("ui.box.open", title));
  }

  /** The Find a copy window, near {@code near}. */
  public static void show(Component near) {
    ccue.ui.Boxes.show(near, I18n.t("ui.box.find"), I18n.t("ui.box.findHead"), I18n.t("ui.about.close"),
        b -> I18n.t("ui.box.open", b.title.replace("<br>", " ")), site -> I18n.t("ui.box.linkTip", site), all());
  }
}

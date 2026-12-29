// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.ui.Coach;

import java.awt.Component;

/**
 * The rule book for the game's format, as GMT Games publishes it (Mark, 12 Dec 2026: GMT's Fan Creation Policy allows
 * box and component art with attribution, not "lengthy passages from our rules, charts or playbooks", so the module
 * carries no GMT rules text and opens GMT's own published copies, the Living Rules on the game's gmtgames.com pages,
 * read 12 Dec 2026). Until 0.1.368 the module carried a page per format (EPIC 2/4/6/8, Grand Battles and its 2/4 player
 * variants, Power of Three, the CDG Solo System) gathered from the rule books.
 */
public final class RuleBook {
  private RuleBook() {}

  /** GMT's published rule books (gmtgames.com product pages, 12 Dec 2026). */
  public static final String RULES = "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/ccn/CCN-Rules_4thEd_2023.pdf",
      TACTICIANS = "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/ccn/CCN-MarshalsGenTac-Rules-2023.pdf",
      EPIC = "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/ccn/CCN-EPIC+RULES-2023_LR.pdf",
      GRAND = "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CC_LaGrandeNapoleonics/CCN_Grand+Battles_Rules-HiRes-CROPPED.pdf",
      PO3 = "https://gmtwebsiteassets.s3-us-west-2.amazonaws.com/ccn/2-1-21UpdatedSoloNapoleonicsupdate.pdf",
      CDG_RULES = "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_Solo_Pack2/CDG_Solo_Pack2_Final_Rules.pdf",
      CDG_SHEETS = "https://gmtwebsiteassets.s3.us-west-2.amazonaws.com/CDG_Solo_Pack2/CDG_Solo_System_Pack2_Playsheets.pdf";

  /** GMT's pages for this game's format, or null (a standard game). */
  public static String[] urls(ccnue.engine.Game g) { return urls(g == null ? null : g.rulesKey()); }
  /** GMT's pages for a key (epic2, gb8, gb-mcg2, solo-po3, solo-cdg...), or null. */
  public static String[] urls(String key) {
    if (key == null) return null;
    if (key.startsWith("epic")) return new String[] { EPIC };
    if (key.startsWith("gb")) return new String[] { GRAND };
    if (key.equals("solo-po3")) return new String[] { PO3 };
    if (key.equals("solo-cdg")) return new String[] { CDG_RULES, CDG_SHEETS };
    return null;
  }
  /** The menu label for a key. */
  public static String title(String key) { return key.equals("solo-po3") ? I18n.t("ui.rules.soloPo3") : key.equals("solo-cdg") ? I18n.t("ui.rules.soloCdg") : I18n.t("ui.rules.title"); }
  /** Opens GMT's rule book for this game's format in the browser (More… › Rules for this game). */
  public static void show(Component near, ccnue.engine.Game g) { if (g != null) show(near, g.rulesKey()); }
  /** Opens GMT's pages for a key in the browser (Help › Rules). */
  public static void show(Component near, String key) {
    Coach.signal("rules.open");   // the module tutorial
    String[] u = urls(key); if (u == null) return;
    for (String x : u) VASSAL.tools.BrowserSupport.openURL(x);
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import ccnue.engine.Types.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * A side's Victory Banner track (Mark, 9 Nov 2026), opened by clicking the banner count on its bar: in the order they
 * were won, a single block for each enemy unit eliminated (its strength when it was eliminated) or leader lost, the
 * objective tile for each permanent objective banner, then, past a faint line, the temporary banners it holds now.
 * The turn each was won shows under it. A floating, resizeable window; the blocks scale with it.
 */
final class BannerTrack {
  private BannerTrack() {}

  /** Opens the track window for side s, or with a second click on the banner count closes it (Mark, 9 Nov 2026, #114:
   *  "keep on screen until closed or VB is clicked again"); core {@link ccue.ui.BannerTrack} draws it. */
  static void toggle(Component near, GamePanel panel, Side s) {
    if (!ccue.ui.BannerTrack.isOpen(s) && panel.c.game() == null) return;
    ccue.ui.BannerTrack.toggle(near, panel, s, host(panel, s));
  }
  /** Repaints any open tracks (after each step of play). */
  static void refreshAll() { ccue.ui.BannerTrack.refreshAll(); }
  /** Closes them all (a game closed: GameWindows). */
  static void closeAll() { ccue.ui.BannerTrack.closeAll(); }
  /** The track as a component (harness shots). */
  static JComponent component(GamePanel panel, Side s) { return new ccue.ui.BannerTrack(host(panel, s)); }

  /** What CCN's track shows: blocks (at their strength), named Leaders, objective tiles, then the temporary banners held now. */
  static ccue.ui.BannerTrack.Host host(GamePanel panel, Side s) {
    return new ccue.ui.BannerTrack.Host() {
      Game g() { return panel.c.game(); }
      @Override public String title() { Game g = g(); return I18n.t("ui.track.title", g == null ? "" : I18n.side(g, s)); }
      @Override public Color sideColor() { return panel.board.sideColor(s); }
      @Override public boolean numeral() { return panel.board.strengthNumeral(); }
      @Override public int needed() { Game g = g(); return g == null ? 0 : g.bannersNeeded(s); }
      @Override public int count() { Game g = g(); return g == null ? 0 : g.banners(s); }
      @Override public BufferedImage banner() { Game g = g(); return g == null ? null : BoardCanvas.vbImage(g, s); }
      @Override public List<ccue.ui.BannerTrack.Slot> won() {
        Game g = g(); if (g == null) return null;
        List<ccue.ui.BannerTrack.Slot> out = new ArrayList<>();
        for (Game.BannerMark m : panel.board.shownTrack(g, s)) {   // a banner won is placed once its dice and hits are seen
          String turn = m.turn > 0 ? I18n.t("ui.track.turn", (m.turn + 1) / 2) : null;
          if (m.unit != null) {
            BufferedImage im = Art.get("mini_" + BoardCanvas.prefix(m.nation) + "_" + art(m.unit, m.nation) + ".png");
            String named = "LDR".equals(m.unit) ? leaderName(g, m) : null;
            String tip = named != null ? I18n.t("ui.track.leaderNamed", named) : I18n.t(m.unit.equals("LDR") ? "ui.track.leader" : "ui.track.unit", unitName(m), m.strength);
            out.add(ccue.ui.BannerTrack.Slot.unit(im, null, "LDR".equals(m.unit) ? null : String.valueOf(m.strength), turn, tip));
          } else if (m.hex != null) {
            String place = panel.board.hoverPlace(m.hex);
            out.add(ccue.ui.BannerTrack.Slot.objective(panel.board.objectiveTile(m.hex), turn, I18n.t("ui.track.objective", place != null ? place : m.hex.toString())));
          } else out.add(ccue.ui.BannerTrack.Slot.banner(turn, m.why != null ? I18n.r(g, m.why) : I18n.t("ui.track.banner")));
        }
        return out;
      }
      @Override public List<ccue.ui.BannerTrack.Slot> held() {
        Game g = g(); List<ccue.ui.BannerTrack.Slot> out = new ArrayList<>(); if (g == null) return out;
        // the objective's own name under it, fitted to the slot (Mark, 17 Nov 2026, Czarnowo: "enough to distinguish the
        // objective but keep to the available space"; "held now" is self-evident on the track)
        for (Object[] t : g.temporaryBanners(s)) {
          Hex h = (Hex) t[1]; String name = panel.board.objectiveName(h);
          for (int i = 0; i < (Integer) t[2]; i++) out.add(ccue.ui.BannerTrack.Slot.held(panel.board.objectiveTile(h), name, I18n.t("ui.track.held", name)));
        }
        return out;
      }
    };
  }

  /** The block art's name for a unit code (as the battlefield draws it). */
  static String art(String code, Nation n) {
    if (code.equals("GAR")) return "LN";
    if (code.equals("RB")) return "RA";
    return code;
  }
  /** The Leader's own name when the scenario names him (Mark, Epic Medellín [t9.5.529]: "if mouseover says Leader - it
   *  should name the leader if they are named in the scenario"), else null. */
  static String leaderName(Game g, Game.BannerMark m) {
    if (g == null || m.pieceId <= 0) return null;
    try {
      ccnue.engine.Piece p = g.piece(m.pieceId);
      return BoardCanvas.genericLeader(p) ? null : I18n.piece(g, p);
    } catch (IllegalArgumentException e) { return null; }
  }
  static String unitName(Game.BannerMark m) {
    if ("LDR".equals(m.unit)) return I18n.text().nation(m.nation);
    try { return I18n.text().unitType(Types.type(m.nation, m.unit)); } catch (RuntimeException e) { return I18n.text().nation(m.nation) + " " + m.unit; }
  }
  static Rectangle shrink(Rectangle r, double f) { return ccue.ui.BannerTrack.shrink(r, f); }
  static void drawFit(Graphics2D gr, BufferedImage im, Rectangle r) { ccue.ui.BannerTrack.drawFit(gr, im, r); }
  static void slotBack(Graphics2D gr, Rectangle r) { ccue.ui.BannerTrack.slotBack(gr, r, null); }
  static void badge(Graphics2D gr, String t, Rectangle r, Font f, boolean numeral) { ccue.ui.BannerTrack.badge(gr, t, r, f, numeral); }
  static void hourglass(Graphics2D gr, Rectangle r) { ccue.ui.BannerTrack.hourglass(gr, r); }
}

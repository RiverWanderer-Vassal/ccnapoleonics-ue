// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccue.engine.Side;
import ccnue.engine.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/**
 * Rules OFF (Mark, 17 Nov 2026): the units and Leaders off the battlefield, as a palette: each is dragged onto a hex to
 * bring it back (BoardCanvas.recall: one taken from the Victory Banner track gives its banner back). Only pieces that have
 * left the battlefield are offered: building a scenario, with any piece of any army, is a later phase.
 */
final class OffBoardWindow {
  static final String FLAVOR = "ccnue-recall:";
  private static ccue.ui.OffBoardPalette win;
  private static GamePanel panel;

  static boolean isOpen() { return win != null && win.isOpen(); }
  static void toggle(GamePanel p) {
    if (isOpen()) { win.close(); win = null; return; }
    panel = p;
    win = new ccue.ui.OffBoardPalette(new ccue.ui.OffBoardPalette.Host() {
      @Override public String title() { return I18n.t("ui.rulesOff.offBoard"); }
      @Override public String how() { return I18n.t("ui.rulesOff.offBoardHow"); }
      @Override public String none() { return I18n.t("ui.rulesOff.offBoardNone"); }
      @Override public String flavor() { return FLAVOR; }
      @Override public List<ccue.ui.OffBoardPalette.Group> groups() { return OffBoardWindow.groups(); }
    });
    win.toggle(p);
  }
  /** Brought up to date (each refresh of the panel); closed when the rules are back on. */
  static void refresh(GamePanel p) {
    if (!isOpen()) return;
    Game g = p.c.game();
    if (g == null || !p.board.rulesOffTools()) { win.close(); win = null; return; }
    win.refresh();
  }
  /** Only pieces that have left the battlefield, by side; one from the Victory Banner track marked. */
  static List<ccue.ui.OffBoardPalette.Group> groups() {
    List<ccue.ui.OffBoardPalette.Group> out = new ArrayList<>();
    Game g = panel.c.game(); if (g == null) return out;
    Set<Integer> onTrack = new HashSet<>();
    for (Side s : Side.values()) for (Game.BannerMark m : g.bannerTrack(s)) if (m.pieceId > 0) onTrack.add(m.pieceId);
    for (Side s : Side.values()) {
      List<ccue.ui.OffBoardPalette.Entry> gone = new ArrayList<>();
      for (Piece p : g.pieces()) if (p.gone && p.side == s && (panel.c.canAct(s) || panel.board.manualAll(g))) {
        String code = p.isLeader() ? "LDR" : p.type.code; boolean track = onTrack.contains(p.id);
        BufferedImage im = Art.get("mini_" + BoardCanvas.prefix(p.nation) + "_" + BannerTrack.art(code, p.nation) + ".png");
        gone.add(new ccue.ui.OffBoardPalette.Entry(p.id, im, code, I18n.piece(g, p) + (track ? " — " + I18n.t("ui.rulesOff.onTrack") : "") + "<br>" + I18n.t("ui.rulesOff.dragOn"), track));
      }
      if (!gone.isEmpty()) out.add(new ccue.ui.OffBoardPalette.Group(I18n.side(g, s), BoardCanvas.forText(panel.board.sideColor(s)).brighter(), gone));
    }
    return out;
  }
}

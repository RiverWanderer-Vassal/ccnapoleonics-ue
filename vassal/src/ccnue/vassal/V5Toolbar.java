// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccue.engine.Side;
import ccnue.engine.Game;
import ccnue.engine.Piece;
import ccnue.engine.Types;
import ccnue.ui.Art;
import ccnue.ui.GamePanel;
import ccnue.ui.I18n;
import ccnue.ui.PlayerAids;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/**
 * CCN 5.2's main toolbar, patterned on the v5.1 module's (Reference Manual 3.1; Mark, 20 Nov 2026: "I particularly want
 * windows and toolbars to be patterned on v5"): the two hand buttons with their commanders' portraits, the dice ribbon
 * (1 to 8, and 9 to 16 under 9+), the Combat menu (the choices the game offers now), Scenario Notes (⇧F1), Player Aids
 * (F1), Game Options and Display. Every button works through UE's own actions. Game-only (CCN 5.2).
 */
final class V5Toolbar {
  private V5Toolbar() {}
  static final List<JButton> made = new ArrayList<>();
  static JButton handA, handB, special;
  /** Classic Vassal's game clocks beside the commanders, as v4's Chess Clock Control (Mark, Vimeiro c5d88b [t5.5.124]:
   *  "Timer is not showing either in the tool bar, as it would (depending on settings) in v4"): each side's thinking
   *  time, shown only in a game that keeps clocks (online from its start, as v4's were off offline); a click holds both
   *  clocks or starts them again, as F8 and the side bar's time do. */
  static JButton clockA, clockB;
  static final List<JButton> ribbon = new ArrayList<>();
  static JButton roll;
  /** The Classic Vassal toolbar (Mark, 28 Nov 2026): the v4 style without the master option "Ultimate Edition features"
   *  lays the toolbar out as the Epic v4 module does (4.0.7: Scenario Notes, Player Aids, Card Manifest | Game Options |
   *  Courier Rack (Card Piles: under More tools from 0.1.330) | the two commanders' portraits | dice x1 to x6 and x7+ | line of sight, Choose Zoom, more
   *  map tools), with v4's icons (tools/v4_toolbar_art.py); every button works through UE's own actions. */
  static boolean classic;
  static JButton courier;
  /** The dice the player chose (GamePanel.moderated): the ribbon, or the one Roll button. */
  static void diceMode() {
    javax.swing.SwingUtilities.invokeLater(() -> {
      PreGameBar.apply();   // the ribbon or Roll, as chosen; neither off the battlefield
    });
  }

  /** Whether a part of this toolbar would show on the battlefield now (PreGameBar hides them all off it). */
  static boolean wanted(Component c) {
    if (ribbon.contains(c)) return !ccnue.ui.GamePanel.moderated;
    if (c == roll) return ccnue.ui.GamePanel.moderated;
    if (c == special) return ccnue.ui.GamePanel.v4Hands;
    if (c == courier) return courierWanted;
    if (c == clockA || c == clockB) return clockShown((JButton) c);
    return true;
  }
  static boolean courierWanted;

  static void install(CCNUEModule m, JToolBar tb) {
    int from = tb.getComponentCount();
    tb.addSeparator();
    handA = handButton(m, Side.TOP); handB = handButton(m, Side.BOTTOM);
    if (classic) {
      JButton notes = button("v4tb_notes.png", null, I18n.t("ui.v4tb.notesTip"));
      notes.addActionListener(e -> { if (m.panel != null) m.panel.toggleNotes(); });
      JButton aids = button("v4tb_aids.png", null, I18n.t("ui.v4tb.aidsTip"));
      aids.addActionListener(e -> PlayerAids.toggle(VASSAL.build.GameModule.getGameModule().getPlayerWindow()));
      JButton man = button("v4tb_manifest.png", null, I18n.t("ui.v4tb.manifestTip"));
      man.addActionListener(e -> { if (m.panel != null) ccnue.ui.CardWindows.toggle(m.panel, ccnue.ui.CardWindows.Kind.MANIFEST); });
      tb.add(notes); tb.add(aids); tb.add(man);
      tb.addSeparator();
      JButton opts = button("v4tb_options.png", html2(I18n.t("ui.v4tb.options")), I18n.t("ui.v4tb.optionsTip"));
      opts.setHorizontalTextPosition(SwingConstants.RIGHT);
      opts.addActionListener(e -> { if (m.panel != null) m.panel.openMoreMenu(opts); });
      tb.add(opts);
      tb.addSeparator();
      // (no Card Piles button: each side's square track is in the commander column beside the battlefield, Mark, 6 Dec
      // 2026: "The idea is to get rid of the 'Card piles' button"; the piles window is under More tools for the battlefield)
      courier = new ccue.ui.ReadableButton(); style(courier, I18n.t("ui.v4tb.courierTip"));
      { BufferedImage im = Art.get("v4tb_courier.png"); if (im != null) courier.setIcon(new ImageIcon(im)); else courier.setText(I18n.t("ui.v4tb.courierTitle")); }
      courier.addActionListener(e -> { if (m.panel != null) ccnue.ui.CardWindows.toggle(m.panel, ccnue.ui.CardWindows.Kind.COURIER); });
      tb.add(courier);
      tb.addSeparator();
    }
    tb.add(handA); tb.add(handB);
    if (classic) {
      clockA = clockButton(m, Side.TOP); clockB = clockButton(m, Side.BOTTOM);
      tb.add(clockA); tb.add(clockB);
    }
    // v4.2.11's Special Window (F2; Mark, 23 Nov 2026): shown with v4's hand windows
    special = new ccue.ui.ReadableButton(); style(special, null); special.setIcon(icon("v4h_special.png")); special.setToolTipText(I18n.t("ui.special.tip"));
    special.addActionListener(e -> { if (m.panel != null) m.panel.toggleSpecialWindow(); });
    tb.add(special);
    tb.addSeparator();
    ribbon.clear();
    int top = classic ? 6 : 8;   // v4: x1 to x6, then x7+; v5: 1 to 8, then 9+
    for (int n = 1; n <= top; n++) {   // the dice ribbon (v5: ⌥1 … ⌥8)
      final int k = n;
      JButton d = classic ? button(n % 2 == 1 ? "v4tb_dice1.png" : "v4tb_dice2.png", diceText(String.valueOf(n)), I18n.t("ui.v5tb.dice", n))
          : button(n % 2 == 1 ? "v5_tb_dice1.png" : "v5_tb_dice2.png", String.valueOf(n), I18n.t("ui.v5tb.dice", n));
      d.setHorizontalTextPosition(SwingConstants.RIGHT); d.setIconTextGap(1);
      d.addActionListener(e -> { if (m.panel != null) m.panel.ribbonPress(k, (e.getModifiers() & java.awt.Toolkit.getDefaultToolkit().getMenuShortcutKeyMask()) != 0 || ccnue.ui.GamePanel.overrideHeld); });
      ribbon.add(d);
      tb.add(d);
    }
    JButton more = classic ? button("v4tb_dice1.png", diceText("7+"), I18n.t("ui.v4tb.diceMore"))
        : button("v5_tb_dice1.png", "9+", I18n.t("ui.v5tb.diceMore"));
    more.setHorizontalTextPosition(SwingConstants.RIGHT); more.setIconTextGap(1);
    more.addActionListener(e -> {
      JPopupMenu pm = new JPopupMenu();   // Classic Vassal: each line a die and "xN", as v4, no words (Mark, 28 Nov 2026)
      for (int n = top + 1; n <= 16; n++) { final int k = n; JMenuItem it = classic ? new JMenuItem("x" + n, icon(n % 2 == 1 ? "v4tb_dice1.png" : "v4tb_dice2.png")) : new JMenuItem(I18n.t("ui.v5tb.dice", n));
        it.addActionListener(ev -> { if (m.panel != null) m.panel.ribbonPress(k, ccnue.ui.GamePanel.overrideHeld); }); pm.add(it); }
      pm.show(more, 0, more.getHeight());
    });
    tb.add(more); ribbon.add(more);
    // Moderated (a player's choice, Mark 22 Nov 2026): one button, a die and "Roll n", live only when this player rolls
    roll = button("v5_tb_dice1.png", I18n.t("ui.v5tb.rollNone"), I18n.t("ui.v5tb.rollTip"));
    roll.setHorizontalTextPosition(SwingConstants.RIGHT); roll.setIconTextGap(3);
    roll.addActionListener(e -> { if (m.panel != null) { int n = m.panel.ribbonLit(); if (n > 0) m.panel.ribbonPress(n, false); } });
    tb.add(roll);
    diceMode();
    // The Legacy ribbon (v4/v5) is always live and gives no hint of the right count (Mark, 22 Nov 2026), but a Leader
    // casualty check offers 1 and 2 only; every count while the override key (Ctrl, Cmd on a Mac) is held
    javax.swing.Timer lit = new javax.swing.Timer(200, e -> {
      boolean any = ccnue.ui.GamePanel.overrideHeld, lcc = m.panel != null && m.panel.ribbonLeaderCheck();
      for (int i = 0; i < ribbon.size(); i++) { boolean on = any || !lcc || i < 2; if (ribbon.get(i).isEnabled() != on) ribbon.get(i).setEnabled(on); }
      int n = m.panel == null ? 0 : m.panel.ribbonLit();
      String t = n > 0 ? I18n.t("ui.v5tb.roll", n) : I18n.t("ui.v5tb.rollNone");
      if (!t.equals(roll.getText())) roll.setText(t);
      if (roll.isEnabled() != (n > 0)) roll.setEnabled(n > 0);
      if (clockA != null && clocksChanged(m)) PreGameBar.apply();
    });
    lit.start();
    tb.addSeparator();
    if (classic) { classicTools(m, tb); finish(m, tb, from); return; }
    JButton combat = button("v5_tb_combat.png", null, I18n.t("ui.v5tb.combat"));
    combat.addActionListener(e -> {
      JPopupMenu pm = new JPopupMenu();
      List<JButton> cs = m.panel == null ? new ArrayList<>() : m.panel.promptChoices();
      for (JButton b : cs) { JMenuItem it = new JMenuItem(b.getText()); it.setToolTipText(b.getToolTipText()); it.addActionListener(ev -> b.doClick()); pm.add(it); }
      if (cs.isEmpty()) { JMenuItem none = new JMenuItem(I18n.t("ui.v5tb.combatNone")); none.setEnabled(false); pm.add(none); }
      pm.show(combat, 0, combat.getHeight());
    });
    tb.add(combat);
    tb.addSeparator();
    // Notes with the Player Aids (Rolica playtest, 22 Nov 2026, [t3.5.153]: "Notes combined with Player Aids. Tooltip for
    // player aids to say 'Battle Notes, Statistics and Player Aids F1'"): one button; the Player Aids window has the
    // Battle Notes and Statistics as its first tabs (Shift+F1 still opens the notes on their own)
    JButton aids = button("v5_tb_aids.png", null, I18n.t("ui.v5tb.aidsAllTip"));
    aids.addActionListener(e -> PlayerAids.toggle(VASSAL.build.GameModule.getGameModule().getPlayerWindow()));
    tb.add(aids);
    JButton opts = button("v5_tb_options.png", I18n.t("ui.v5tb.options"), I18n.t("ui.v5tb.optionsTip"));
    opts.addActionListener(e -> { if (m.panel != null) m.panel.openMoreMenu(opts); });
    tb.add(opts);
    // (Display: under Game Options, Rolica playtest, 22 Nov 2026)
    tb.addSeparator();
    // v5.1's line of sight (spyglass) and zoom (magnifier) tools, after Game Options as there
    JButton los = button("v5_tb_los.png", null, I18n.t("ui.v5tb.losTip"));
    // it drives the line of sight thread (drag from hex to hex; core's standard, UE 0.1.214); its icon follows the tool
    // however it is turned on or off (the map's own button, Esc)
    los.addActionListener(e -> { if (m.panel == null) return; ccnue.ui.BoardCanvas bc = m.panel.board(); bc.setLosMode(!bc.losMode); });
    ccnue.ui.BoardCanvas.losModeListener = on -> { Icon ic = icon(on ? "v5_tb_los_on.png" : "v5_tb_los.png"); if (ic != null) los.setIcon(ic); };
    tb.add(los);
    JButton zin = button("v5_tb_zoomin.png", null, I18n.t("ui.v5tb.zoomIn"));
    zin.addActionListener(e -> { if (m.panel != null) m.panel.board().zoomStep(0); });
    JButton zfit = button("v5_tb_zoom.png", null, I18n.t("ui.v5tb.zoomFit"));
    zfit.addActionListener(e -> { if (m.panel != null) m.panel.board().zoomStep(2); });
    JButton zout = button("v5_tb_zoomout.png", null, I18n.t("ui.v5tb.zoomOut"));
    zout.addActionListener(e -> { if (m.panel != null) m.panel.board().zoomStep(1); });
    tb.add(zin); tb.add(zfit); tb.add(zout);
    finish(m, tb, from);
  }

  /** The game toolbar is laid out: mark it as the game's, add the pre-game bar after it (Mark, 9 Dec 2026; Display only from 12 Dec), and show
   *  whichever fits the card showing now. */
  static void finish(CCNUEModule m, JToolBar tb, int from) {
    PreGameBar.markGame(tb, from);
    PreGameBar.wanted = V5Toolbar::wanted;
    int pre = tb.getComponentCount();
    tb.addSeparator();
    // (no Player Aids here: it is under Help; Mark, 12 Dec 2026)
    tb.add(m.preGameDisplayButton(classic ? html2(I18n.t("ui.panel.display")) : I18n.t("ui.panel.display"), icon(classic ? "v4tb_options.png" : "v5_tb_options.png")));
    PreGameBar.markPre(tb, pre);
    update(m);
  }

  static String html2(String t) { return "<html><b>" + t.replace("&", "&amp;").replace("<", "&lt;").replace(" ", "<br>") + "</b></html>"; }
  static String diceText(String n) { return "<html><font size=-2>x</font><br><b>" + n + "</b></html>"; }
  /** v4's last group: the line of sight (spyglass), Choose Zoom (one menu) and More tools for the battlefield. */
  static void classicTools(CCNUEModule m, JToolBar tb) {
    JButton los = button("v4tb_los.png", null, I18n.t("ui.v5tb.losTip"));
    los.addActionListener(e -> { if (m.panel == null) return; ccnue.ui.BoardCanvas bc = m.panel.board(); bc.setLosMode(!bc.losMode); });
    ccnue.ui.BoardCanvas.losModeListener = on -> { Icon ic = icon(on ? "v4tb_los_on.png" : "v4tb_los.png"); if (ic != null) los.setIcon(ic); };
    tb.add(los);
    JButton zoom = button("v4tb_zoom.png", null, I18n.t("ui.v4tb.zoomTip"));
    zoom.addActionListener(e -> {
      JPopupMenu pm = new JPopupMenu();
      String[] keys = { "ui.v5tb.zoomIn", "ui.v5tb.zoomFit", "ui.v5tb.zoomOut" }; int[] steps = { 0, 2, 1 };
      for (int i = 0; i < 3; i++) { final int st = steps[i]; JMenuItem it = new JMenuItem(I18n.t(keys[i])); it.addActionListener(ev -> { if (m.panel != null) m.panel.board().zoomStep(st); }); pm.add(it); }
      pm.show(zoom, 0, zoom.getHeight());
    });
    tb.add(zoom);
    JButton more = button("v4tb_map.png", null, I18n.t("ui.v4tb.mapToolsTip"));
    more.addActionListener(e -> {
      JPopupMenu pm = new JPopupMenu();
      JMenuItem sp = new JMenuItem(I18n.t("ui.v4tb.specialItem")); sp.addActionListener(ev -> { if (m.panel != null) m.panel.toggleSpecialWindow(); }); pm.add(sp);
      JMenuItem piles = new JMenuItem(I18n.t("ui.v4tb.cardPilesTitle")); piles.setToolTipText(I18n.t("ui.v4tb.cardPilesTip"));
      piles.addActionListener(ev -> { if (m.panel != null) ccnue.ui.CardWindows.toggle(m.panel, ccnue.ui.CardWindows.Kind.PILES); }); pm.add(piles);
      JMenuItem tray = new JMenuItem(I18n.t("ui.diceTray.title")); tray.addActionListener(ev -> { if (m.panel != null) m.panel.toggleDiceTray(); }); pm.add(tray);   // v4's Dice Tray window (issue 93)
            JMenuItem img = new JMenuItem(I18n.t("ui.v4tb.saveImage")); img.addActionListener(ev -> { if (m.panel != null) saveBattlefield(m.panel.board()); }); pm.add(img);
      pm.show(more, 0, more.getHeight());
    });
    tb.add(more);
  }
  /** v4's camera on the map: the battlefield as it shows now, saved as a PNG picture. */
  static void saveBattlefield(JComponent b) {
    if (b.getWidth() <= 0) return;
    BufferedImage im = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D g2 = im.createGraphics(); b.paint(g2); g2.dispose();
    java.io.File to = ccue.ui.FilePicker.save(SwingUtilities.getWindowAncestor(b), null, null, "Battlefield.png");
    if (to == null) return;
    try { javax.imageio.ImageIO.write(im, "png", to); } catch (java.io.IOException ex) { JOptionPane.showMessageDialog(b, ex.getMessage()); }
  }

  static JButton handButton(CCNUEModule m, Side s) {
    JButton b = new ccue.ui.ReadableButton(); style(b, null);
    b.setHorizontalTextPosition(SwingConstants.RIGHT);
    b.addActionListener(e -> { if (m.panel != null && m.panel.mayShowHand(s)) m.panel.toggleHandWindow(s); });
    b.putClientProperty("side", s);
    return b;
  }

  /** The hand buttons follow the game: each side's name and commander (French: Napoleon; the other side: Wellington, as
   *  in v5), greyed for a hand this player may not see. */
  static void update(CCNUEModule m) {
    Game g = m.game;
    if (special != null) special.setEnabled(g != null);
    courierWanted = g != null && g.rackSlots() > 0;
    for (JButton b : new JButton[] { handA, handB }) {
      if (b == null) continue;
      Side s = (Side) b.getClientProperty("side");
      boolean french = g != null && isFrench(g, s);
      String name = g == null ? I18n.t(s == Side.TOP ? "ui.v5tb.handTop" : "ui.v5tb.handBottom") : I18n.side(g, s);
      if (classic) {
        // the battle's own commander in chief (Mark, Vimeiro c5d88b [t5.5.124]: "the hand window buttons could now use the
        // CiC potraits"), at v4's button size; v4's Napoleon and Wellington where the battle has no picture of him
        Icon cic = g == null ? null : portraitIcon(GamePanel.commanderPortrait(g, s));
        BufferedImage im = Art.get(french || g == null && s == Side.BOTTOM ? "v4tb_french.png" : "v4tb_allies.png");
        if (cic != null) b.setIcon(cic); else if (im != null) b.setIcon(new ImageIcon(im)); else b.setText(name);
      }
      else { b.setIcon(icon(french ? "v5_tb_french.png" : "v5_tb_allies.png")); b.setText(name); }
      b.setToolTipText(I18n.t("ui.v5tb.handTip", name));
      b.setEnabled(g != null && m.panel != null && m.panel.mayShowHand(s));
    }
    PreGameBar.apply();   // the Special Window and Courier Rack as the game says; nothing of the game's off the battlefield
  }
  /** A commander's portrait as a hand button's icon, the size of v4's (29 x 32): his head and shoulders (the top of the
   *  picture, cut to the button's shape), framed thinly. The same picture gives the same icon. */
  static final java.util.Map<BufferedImage, Icon> PORTRAIT_ICONS = new java.util.WeakHashMap<>();
  static Icon portraitIcon(BufferedImage p) {
    if (p == null || p.getWidth() < 4 || p.getHeight() < 4) return null;
    return PORTRAIT_ICONS.computeIfAbsent(p, q -> {
      int w = 29, h = 32;
      double want = w / (double) h; int cw = q.getWidth(), ch = q.getHeight();
      int sw = cw, sh = (int) Math.round(cw / want);
      if (sh > ch) { sh = ch; sw = (int) Math.round(ch * want); }
      int sx = (cw - sw) / 2, sy = 0;   // the top: the face, not the coat
      BufferedImage o = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g2 = o.createGraphics();
      g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
      g2.drawImage(q, 0, 0, w, h, sx, sy, sx + sw, sy + sh, null);
      g2.setColor(new Color(0x3a2a14)); g2.drawRect(0, 0, w - 1, h - 1);
      g2.dispose();
      return new ImageIcon(o);
    });
  }
  static JButton clockButton(CCNUEModule m, Side s) {
    JButton b = new ccue.ui.ReadableButton(" "); style(b, null);
    b.putClientProperty("side", s);
    b.setFont(b.getFont().deriveFont(Font.BOLD, 13f));
    b.addActionListener(e -> { if (m.game != null && m.clockText(s) != null) { m.toggleClocks(); clocksChanged(m); } });
    return b;
  }
  /** Is this clock button showing a time (the game keeps clocks)? */
  static boolean clockShown(JButton b) { return b.getClientProperty("time") != null; }
  /** Each clock's time, colour and hover brought up to date; true when one appeared or went (the toolbar is laid out again). */
  static boolean clocksChanged(CCNUEModule m) {
    boolean changed = false;
    for (JButton b : new JButton[] { clockA, clockB }) {
      if (b == null) continue;
      Side s = (Side) b.getClientProperty("side");
      String t = m.game == null ? null : m.clockText(s);
      if ((t != null) != clockShown(b)) changed = true;
      b.putClientProperty("time", t);
      if (t == null) continue;
      boolean paused = m.clocksPaused();
      String shown = paused ? I18n.t("ui.clock.paused", t) : t;   // the side bar's words
      if (!shown.equals(b.getText())) b.setText(shown);
      boolean french = isFrench(m.game, s);
      b.setForeground(french ? new Color(0, 75, 147) : new Color(210, 0, 1));   // v4's French blue and Allied red
      String by = m.clocksPausedBy();
      String tip = paused ? I18n.t("ui.clock.tipPaused", t, by == null ? "" : by) : I18n.t("ui.clock.tip", t);
      if (!tip.equals(b.getToolTipText())) b.setToolTipText(tip);
    }
    return changed;
  }
  static boolean isFrench(Game g, Side s) {
    for (Piece p : g.pieces()) if (p.side == s && !p.isLeader()) return p.nation == Types.Nation.FRENCH;
    return false;
  }

  static JButton button(String img, String text, String tip) {
    JButton b = new ccue.ui.ReadableButton(text); Icon ic = icon(img); if (ic != null) b.setIcon(ic); else if (text == null) b.setText(tip);
    style(b, tip); return b;
  }
  static void style(JButton b, String tip) {
    b.setMargin(new Insets(1, 2, 1, 2)); b.setFocusable(false);
    if (tip != null) b.setToolTipText(tip);
    made.add(b);
  }
  static Icon icon(String name) {
    BufferedImage im = Art.get(name); if (im == null) return null;
    if (classic && name.startsWith("v4tb_")) return new ImageIcon(im);   // v4's icons at their own size (32 pixels)
    int h = 24, w = im.getWidth() * h / im.getHeight();
    return ccue.ui.SharpIcon.of(im, w, h);   // sharp on a scaled screen
  }
}

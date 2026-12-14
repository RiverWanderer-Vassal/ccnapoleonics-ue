// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import javax.swing.*;

/**
 * The module tutorial's coach (Mark, 30 Nov 2026: "a module tutorial too, to walk a newbie through how to use the module
 * and to give them practice exercises"): what the player does in the module's own windows, as signals, and the part of a
 * window a lesson points at, lit in medium blue (core TourHighlight). Game-neutral: a candidate for cc-ue-core
 * (docs/seeding.md), with the game supplying only its words (the "key:" resolver) and a few signals and regions of its
 * own (the battlefield's painted buttons, a zoom, a hover card).
 *
 * <p>Signals come from three places:
 * <ul>
 * <li>any window opened: {@code window:<its title>};</li>
 * <li>any button, menu or menu item released under the mouse: {@code click:<its text>} (its tooltip when it has no text);</li>
 * <li>a key pressed: {@code key:<key name>} ("key:F5", "key:Ctrl+Z");</li>
 * <li>the game's own: {@link #signal(String)} ("map.zoom", "hover", "map.los"...).</li>
 * </ul>
 * Anchors (what a step points at): "name:x" (a component named x), "region:x" (a rectangle the game supplies,
 * {@link #region}), "text:Words" or "key:i18n.key" (a showing button, menu, tab or label with those words; "key:" through
 * the game's strings). Several anchors, space-separated: each is lit.
 */
public final class Coach {
  private Coach() {}

  // ------------------------------------------------------------------ signals

  private static final List<Consumer<String>> LISTENERS = new CopyOnWriteArrayList<>();
  private static boolean installed;
  /** The last signals (tests, and the lesson window's feedback). */
  static final Deque<String> RECENT = new ArrayDeque<>();

  /** A signal from the game (on any thread: passed on on the event thread). */
  public static void signal(String s) {
    if (s == null || s.isEmpty() || LISTENERS.isEmpty()) return;
    if (!SwingUtilities.isEventDispatchThread()) { SwingUtilities.invokeLater(() -> signal(s)); return; }
    synchronized (RECENT) { RECENT.addLast(s); while (RECENT.size() > 40) RECENT.removeFirst(); }
    for (Consumer<String> l : LISTENERS) { try { l.accept(s); } catch (RuntimeException ignored) { } }
  }
  /** Listen to the signals until the returned Runnable is run. Installs the window, mouse and key watcher once. */
  public static Runnable listen(Consumer<String> l) {
    install(); LISTENERS.add(l);
    return () -> LISTENERS.remove(l);
  }
  static synchronized void install() {
    if (installed || GraphicsEnvironment.isHeadless()) return;
    installed = true;
    Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
      if (LISTENERS.isEmpty()) return;
      try { watch(e); } catch (RuntimeException ignored) { }
    }, AWTEvent.WINDOW_EVENT_MASK | AWTEvent.MOUSE_EVENT_MASK | AWTEvent.KEY_EVENT_MASK);
  }
  static void watch(AWTEvent e) {
    if (e.getID() == WindowEvent.WINDOW_OPENED || e.getID() == WindowEvent.WINDOW_ACTIVATED && ((WindowEvent) e).getOppositeWindow() == null) {
      Window w = ((WindowEvent) e).getWindow();
      if (w == glow) return;
      String t = w instanceof Dialog ? ((Dialog) w).getTitle() : w instanceof Frame ? ((Frame) w).getTitle() : null;
      if (t != null && !t.isEmpty() && e.getID() == WindowEvent.WINDOW_OPENED) signal("window:" + t);
      return;
    }
    if (e.getID() == MouseEvent.MOUSE_RELEASED) {
      MouseEvent m = (MouseEvent) e; Component c = m.getComponent();
      // the button under the pointer (a press on a menu bar menu opens it on the press: the press counts too)
      AbstractButton b = c instanceof AbstractButton ? (AbstractButton) c : (AbstractButton) SwingUtilities.getAncestorOfClass(AbstractButton.class, c);
      if (b != null && b.isEnabled() && b.contains(SwingUtilities.convertPoint(c, m.getPoint(), b))) signal("click:" + words(b));
      return;
    }
    if (e.getID() == MouseEvent.MOUSE_PRESSED) {
      Component c = ((MouseEvent) e).getComponent();
      if (c instanceof JMenu && ((JMenu) c).isTopLevelMenu()) signal("click:" + words((JMenu) c));
      return;
    }
    if (e.getID() == KeyEvent.KEY_PRESSED) {
      KeyEvent k = (KeyEvent) e; int code = k.getKeyCode();
      if (code == KeyEvent.VK_SHIFT || code == KeyEvent.VK_CONTROL || code == KeyEvent.VK_ALT || code == KeyEvent.VK_META || code == KeyEvent.VK_UNDEFINED) return;
      String mods = InputEvent.getModifiersExText(k.getModifiersEx());
      signal("key:" + (mods.isEmpty() ? "" : mods + "+") + KeyEvent.getKeyText(code));
    }
  }
  /** A button's words: its text without HTML, else its tooltip. */
  static String words(AbstractButton b) {
    if (b.getName() != null && b.getName().startsWith("coach.")) return b.getName();   // an icon button named for the tutorial
    String t = plain(b.getText());
    if (t.isEmpty()) t = plain(b.getToolTipText());
    if (t.isEmpty() && b.getName() != null) t = b.getName();
    return t;
  }
  static String plain(String s) { return s == null ? "" : s.replaceAll("<[^>]+>", " ").replace(' ', ' ').replaceAll("\\s+", " ").trim(); }

  // ------------------------------------------------------------------ anchors

  /** Rectangles a game supplies, in screen coordinates (null while not showing): the battlefield's painted buttons... */
  private static final Map<String, Supplier<Rectangle>> REGIONS = new ConcurrentHashMap<>();
  public static void region(String name, Supplier<Rectangle> r) { REGIONS.put(name, r); }
  /** The window the last anchor found by {@link #locate} is in (null for a region). */
  static Window lastWindow;
  /** Where an anchor is on the screen now, or null. */
  public static Rectangle locate(String spec, UnaryOperator<String> words) {
    lastWindow = null;
    if (spec == null || spec.isEmpty()) return null;
    if (spec.startsWith("region:")) { Supplier<Rectangle> r = REGIONS.get(spec.substring(7)); return r == null ? null : r.get(); }
    String name = spec.startsWith("name:") ? spec.substring(5) : null;
    String text = spec.startsWith("text:") ? spec.substring(5).replace('_', ' ') : spec.startsWith("key:") ? words.apply(spec.substring(4)) : null;
    if (name == null && text == null) return null;
    String want = norm(text);
    for (Window w : Window.getWindows()) {
      if (!w.isShowing() || w == glow) continue;
      Component c = find(w, name, want);
      if (c != null) { lastWindow = w; Point p = c.getLocationOnScreen(); return new Rectangle(p.x, p.y, c.getWidth(), c.getHeight()); }
    }
    return null;
  }
  static String norm(String t) {
    String x = plain(t).toLowerCase(Locale.ROOT);
    while (x.endsWith("…") || x.endsWith("...")) x = x.substring(0, x.length() - (x.endsWith("...") ? 3 : 1)).trim();
    return x.replaceFirst("^✓\\s*", "");
  }
  /** Words fit a wanted text: equal, or starting with it when it ends in '*'. */
  static boolean fits(String have, String want) { return want.endsWith("*") ? have.startsWith(want.substring(0, want.length() - 1).trim()) : have.equals(want); }
  static Component find(Container root, String name, String want) {
    for (Component c : root.getComponents()) {
      if (!c.isShowing()) continue;
      if (name != null && name.equals(c.getName())) return c;
      if (want != null && !want.isEmpty()) {
        String t = c instanceof AbstractButton ? words((AbstractButton) c) : c instanceof JLabel ? plain(((JLabel) c).getText()) : null;
        if (t != null && fits(norm(t), want)) return c;
        if (c instanceof JTabbedPane) {
          JTabbedPane tp = (JTabbedPane) c;
          for (int i = 0; i < tp.getTabCount(); i++) if (fits(norm(tp.getTitleAt(i)), want)) {
            Rectangle r = tp.getBoundsAt(i); if (r == null) continue;
            return new Tab(tp, r);
          }
        }
      }
      if (c instanceof Container) { Component f = find((Container) c, name, want); if (f != null) return f; }
    }
    return null;
  }
  /** A tab found by its title: where it is on the screen. */
  static final class Tab extends Component {
    final Component in; final Rectangle r;
    Tab(Component in, Rectangle r) { this.in = in; this.r = r; setSize(r.width, r.height); }
    @Override public Point getLocationOnScreen() { Point p = in.getLocationOnScreen(); return new Point(p.x + r.x, p.y + r.y); }
  }

  // ------------------------------------------------------------------ the light

  static JWindow glow;
  static javax.swing.Timer follow;
  static String[] lit = new String[0];
  static UnaryOperator<String> litWords = x -> x;
  static Rectangle[] litAt = new Rectangle[0];
  static long litSince;

  /** Light these anchors (space-separated; empty or null: nothing), following them as windows move; anchors not showing
   *  are skipped, and lit as soon as they show. */
  public static void light(String specs, UnaryOperator<String> words) {
    if (GraphicsEnvironment.isHeadless()) return;
    lit = specs == null || specs.trim().isEmpty() ? new String[0] : specs.trim().split("\\s+");
    litWords = words == null ? x -> x : words; litSince = System.currentTimeMillis();
    if (lit.length == 0) { if (glow != null) glow.setVisible(false); if (follow != null) follow.stop(); return; }
    if (follow == null) { follow = new javax.swing.Timer(60, e -> place()); }
    follow.start(); place();
  }
  public static void clear() { light(null, null); }
  /** Where each lit anchor is now (tests, and whether a step's anchor can be found). */
  public static Rectangle[] litNow() { return litAt.clone(); }

  static void place() {
    List<Rectangle> rs = new ArrayList<>();
    List<Rectangle> found = new ArrayList<>(); List<Window> in = new ArrayList<>();
    for (String s : lit) { Rectangle r = locate(s, litWords); if (r != null && r.width > 0 && r.height > 0) { found.add(r); in.add(lastWindow); } }
    stepAside(found);
    for (int i = 0; i < found.size(); i++) if (!covered(found.get(i), in.get(i))) rs.add(found.get(i));
    // another program in front: the light goes out (it is a window kept on top, and would show over that program)
    if (KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow() == null) rs.clear();
    litAt = rs.toArray(new Rectangle[0]);
    if (rs.isEmpty()) { if (glow != null && glow.isVisible()) glow.setVisible(false); return; }
    Rectangle all = new Rectangle(rs.get(0)); for (Rectangle r : rs) all.add(r);
    all.grow(PAD, PAD);
    if (glow == null) {
      glow = new JWindow(); glow.setFocusableWindowState(false); glow.setAlwaysOnTop(true);
      try {
        translucent = glow.getGraphicsConfiguration().getDevice().isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT);
        if (translucent) glow.setBackground(new Color(0, 0, 0, 0));
      } catch (RuntimeException ex) { translucent = false; }
      glow.setContentPane(new JComponent() {
        @Override protected void paintComponent(Graphics g0) {
          Graphics2D g = (Graphics2D) g0.create();
          if (!translucent) { g.setColor(ccue.ui.TourHighlight.BLUE); g.fillRect(0, 0, getWidth(), getHeight()); g.dispose(); return; }   // no translucency: the ring (the window's shape) in plain blue
          g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
          double t = (System.currentTimeMillis() - litSince) / 900.0;
          int a = 150 + (int) (105 * (0.5 + 0.5 * Math.sin(t * Math.PI)));
          Point o = getLocationOnScreen();
          for (Rectangle r : litAt) {
            int x = r.x - o.x - PAD + 3, y = r.y - o.y - PAD + 3, w = r.width + 2 * PAD - 6, h = r.height + 2 * PAD - 6;
            g.setStroke(new BasicStroke(6f)); g.setColor(new Color(255, 255, 255, a / 2)); g.drawRoundRect(x, y, w, h, 14, 14);
            g.setStroke(new BasicStroke(3.5f)); g.setColor(withAlpha(ccue.ui.TourHighlight.BLUE, a)); g.drawRoundRect(x, y, w, h, 14, 14);
          }
          g.dispose();
        }
      });
      // clicks go through the outline's empty middle on most systems; the window is kept only as large as the anchors.
      // Where they do not (a window shape not honoured), a click on the light is passed to the button under it, so the
      // lit button still works (Mark, 13 Dec 2026: About did nothing during the module course's try)
      glow.getContentPane().addMouseListener(new java.awt.event.MouseAdapter() {
        @Override public void mouseReleased(MouseEvent m) {
          Point p = m.getLocationOnScreen();
          for (Window w : Window.getWindows()) {
            if (w == glow || !w.isShowing() || !w.getBounds().contains(p)) continue;
            Component c = w instanceof RootPaneContainer ? SwingUtilities.getDeepestComponentAt(((RootPaneContainer) w).getRootPane(), p.x - w.getLocationOnScreen().x - ((RootPaneContainer) w).getRootPane().getX(), p.y - w.getLocationOnScreen().y - ((RootPaneContainer) w).getRootPane().getY()) : null;
            AbstractButton b = c instanceof AbstractButton ? (AbstractButton) c : c == null ? null : (AbstractButton) SwingUtilities.getAncestorOfClass(AbstractButton.class, c);
            if (b != null && b.isEnabled() && b.isShowing()) { signal("click:" + words(b)); b.doClick(); return; }
          }
        }
      });
    }
    if (!glow.getBounds().equals(all)) glow.setBounds(all);
    if (!glow.isVisible()) glow.setVisible(true);
    // only the outline catches the mouse: the middle is left to the window under it
    try { glow.setShape(ring(all, litAt)); } catch (UnsupportedOperationException ex) { /* no shaped windows */ }
    glow.repaint();
  }
  /** An anchor another window covers: the window in front (the active one, when it is not the anchor's own) holds the
   *  anchor's middle. The light is then not drawn, as it would show over that window (Mark, 13 Dec 2026: the outline of
   *  a Start Screen button drawn over the Start here window). */
  static boolean covered(Rectangle r, Window in) {
    Window a = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
    if (in == null || a == null || a == glow || a == in || !a.isShowing()) return false;
    if (!a.getBounds().contains(r.x + r.width / 2, r.y + r.height / 2)) return false;
    for (Window x = in.getOwner(); x != null; x = x.getOwner()) if (x == a) return false;   // the anchor's window floats over the active one
    return true;
  }
  /** The module course's coach window (it stands at a screen edge, in front). */
  public static Window coachWindow;
  /** The coach moves to the other side of the screen when it stands over what a step points at (Mark, 13 Dec 2026: the
   *  scenario browser's Play as and Opponent were under it on a laptop screen). */
  static void stepAside(List<Rectangle> rs) {
    Window c = coachWindow; if (c == null || !c.isShowing()) return;
    Rectangle cb = c.getBounds(); boolean over = false;
    for (Rectangle r : rs) if (cb.intersects(r)) over = true;
    if (!over) return;
    Rectangle scr = c.getGraphicsConfiguration().getBounds();
    int x = cb.x + cb.width / 2 > scr.x + scr.width / 2 ? scr.x + 12 : scr.x + scr.width - cb.width - 12;
    Rectangle to = new Rectangle(x, cb.y, cb.width, cb.height);
    for (Rectangle r : rs) if (to.intersects(r)) return;   // nowhere clear: it stays
    c.setLocation(x, cb.y);
  }
  static final int PAD = 6;
  /** Whether the light can be drawn with soft edges (per-pixel translucency); else the ring is plain blue. */
  static boolean translucent;
  static Shape ring(Rectangle all, Rectangle[] rs) {
    java.awt.geom.Area a = new java.awt.geom.Area();
    for (Rectangle r : rs) {
      int x = r.x - all.x, y = r.y - all.y;
      java.awt.geom.Area o = new java.awt.geom.Area(new java.awt.geom.RoundRectangle2D.Double(x - PAD, y - PAD, r.width + 2 * PAD, r.height + 2 * PAD, 16, 16));
      o.subtract(new java.awt.geom.Area(new Rectangle(x + 1, y + 1, r.width - 2, r.height - 2)));
      a.add(o);
    }
    return a;
  }
  static Color withAlpha(Color c, int a) { return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a))); }
}

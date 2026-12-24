// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;

/**
 * Resizing a window that has no system frame (the Courier Rack's own window) by dragging its edges and corners, as a
 * framed window is (#172, Marc, 24 Dec 2026: the hand window resizes from its corner, the Courier Rack only from the grip
 * in its banner). Install it on the window's content pane, which must leave a border of {@code edge} pixels free around
 * its children: presses there resize the window from the left, right and bottom edges and the two bottom corners (the top
 * edge is the banner, which moves the window). Possibly core: no game types.
 */
final class EdgeResize extends MouseAdapter {
  static final int W = 1, E = 2, S = 4;
  final JComponent pane; final int edge, minW, minH;
  int dir; Point press; Rectangle start;

  private EdgeResize(JComponent pane, int edge, int minW, int minH) { this.pane = pane; this.edge = edge; this.minW = minW; this.minH = minH; }

  /** Lets the window holding {@code pane} be resized from the free border of {@code edge} pixels around its children. */
  static void install(JComponent pane, int edge, int minW, int minH) {
    EdgeResize r = new EdgeResize(pane, edge, minW, minH);
    pane.addMouseListener(r); pane.addMouseMotionListener(r);
  }

  /** The edges a point of the pane lies on (W, E, S, joined), with a corner a little wider than the edge itself. */
  int dirAt(Point p) {
    int w = pane.getWidth(), h = pane.getHeight(), corner = Math.max(edge, 14), d = 0;
    boolean bottom = p.y >= h - edge, nearBottom = p.y >= h - corner;
    if (p.x < edge || p.x < corner && nearBottom) d |= W;
    if (p.x >= w - edge || p.x >= w - corner && nearBottom) d |= E;
    if (bottom || nearBottom && (p.x < corner || p.x >= w - corner)) d |= S;
    return d;
  }
  static Cursor cursorFor(int d) {
    switch (d) {
      case W: return Cursor.getPredefinedCursor(Cursor.W_RESIZE_CURSOR);
      case E: return Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR);
      case S: return Cursor.getPredefinedCursor(Cursor.S_RESIZE_CURSOR);
      case S | W: return Cursor.getPredefinedCursor(Cursor.SW_RESIZE_CURSOR);
      case S | E: return Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR);
      default: return Cursor.getDefaultCursor();
    }
  }
  /** The window's new bounds for a drag of (dx, dy) from the edges d, never smaller than the minimum. */
  static Rectangle resized(Rectangle b, int d, int dx, int dy, int minW, int minH) {
    int x = b.x, w = b.width, h = b.height;
    if ((d & E) != 0) w = Math.max(minW, b.width + dx);
    if ((d & W) != 0) { w = Math.max(minW, b.width - dx); x = b.x + b.width - w; }
    if ((d & S) != 0) h = Math.max(minH, b.height + dy);
    return new Rectangle(x, b.y, w, h);
  }

  @Override public void mouseMoved(MouseEvent e) { pane.setCursor(cursorFor(dirAt(e.getPoint()))); }
  @Override public void mouseExited(MouseEvent e) { if (press == null) pane.setCursor(Cursor.getDefaultCursor()); }
  @Override public void mousePressed(MouseEvent e) {
    Window w = SwingUtilities.getWindowAncestor(pane); dir = dirAt(e.getPoint());
    if (w == null || dir == 0) { press = null; return; }
    press = e.getLocationOnScreen(); start = w.getBounds();
  }
  @Override public void mouseDragged(MouseEvent e) {
    Window w = SwingUtilities.getWindowAncestor(pane); if (w == null || press == null) return;
    w.setBounds(resized(start, dir, e.getXOnScreen() - press.x, e.getYOnScreen() - press.y, minW, minH));
    w.validate();
  }
  @Override public void mouseReleased(MouseEvent e) { press = null; }
}

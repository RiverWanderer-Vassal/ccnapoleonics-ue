package ccnue.vassal;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;

/**
 * The toolbar off the battlefield (Mark, 9 Dec 2026: "seems out of place to present the game toolbar (dice etc) in
 * pre-game mode (Start or Scenario Browser screens)"; he chose "hide it, show a small pre-game bar"). While the Start
 * Screen, the scenario browser or nothing is showing, the game's own toolbar buttons (dice, hands, notes, options,
 * line of sight, zoom...) are hidden, since none of them can act on a battlefield that is not there, and a short
 * pre-game bar takes their place (Player Aids, Display). Back to the game brings the game toolbar back. Vassal's own
 * buttons (Undo, the server) are not touched.
 *
 * Possibly core (cc-ue-core docs/seeding.md): it holds plain Swing components and a visibility rule, no game types.
 */
final class PreGameBar {
  private PreGameBar() { }
  /** The game toolbar's components (separators included), hidden off the battlefield. */
  static final List<Component> game = new ArrayList<>();
  /** The pre-game bar's components, shown only off the battlefield. */
  static final List<Component> pre = new ArrayList<>();
  /** Whether a game component would show on the battlefield now (the dice ribbon or Roll, the Special Window...). */
  static Predicate<Component> wanted = c -> true;
  /** Off the battlefield: the Start Screen, the browser or the empty window. On at start-up, before the first card. */
  static boolean on = true;

  /** Everything added to the toolbar from index from onwards is the game's. */
  static void markGame(JToolBar tb, int from) { for (int i = from; i < tb.getComponentCount(); i++) game.add(tb.getComponent(i)); }
  static void markPre(JToolBar tb, int from) { for (int i = from; i < tb.getComponentCount(); i++) pre.add(tb.getComponent(i)); }

  /** The card now showing in the module's window: "game" is the battlefield, anything else is pre-game. */
  static void card(String name) { set(!"game".equals(name)); }
  static void set(boolean offBoard) {
    on = offBoard;
    if (SwingUtilities.isEventDispatchThread()) apply(); else SwingUtilities.invokeLater(PreGameBar::apply);
  }
  /** Shows each part as the card and its own rule say; call again whenever a game part's own rule changes. */
  static void apply() {
    Container parent = null; boolean changed = false;
    for (Component c : game) { boolean v = !on && wanted.test(c); if (c.isVisible() != v) { c.setVisible(v); changed = true; } if (parent == null) parent = c.getParent(); }
    for (Component c : pre) { if (c.isVisible() != on) { c.setVisible(on); changed = true; } if (parent == null) parent = c.getParent(); }
    if (changed && parent != null) { parent.revalidate(); parent.repaint(); }
  }
}

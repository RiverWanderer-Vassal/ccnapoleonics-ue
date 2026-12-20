package ccue.vassal;

import ccue.ui.ReadableButton;
import ccue.ui.Strings;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * The alpha's access window and start-up check ({@link AlphaContent}; Mark, 19 Dec 2026): Tools › Alpha access…, and
 * the same window by itself at start when this computer holds no key yet. It says what this player can open, offers
 * Sign in with Discord ({@link FairPlaySignIn#window}) and an invite code box (a group's code from the maintainer),
 * and Refresh. Network calls run off the event thread. Words: the module's where it has them, else {@link #EN}.
 */
public final class AlphaAccess {
  private AlphaAccess() {}
  static final Logger LOG = Logger.getLogger(AlphaAccess.class.getName());

  public static final Map<String, String> EN = new HashMap<>();
  static {
    String[][] s = {
      { "ui.alpha.menu", "Alpha access…" },
      { "ui.alpha.menuTip", "The alpha's scenarios open for testers signed in with Discord: see what you can play, sign in, or enter an invite code." },
      { "ui.alpha.title", "Alpha access" },
      { "ui.alpha.intro", "<html><body style='width:440px'>This is an alpha test build. Its scenarios are locked, and open for testers they have been released to. Sign in with Discord, and enter an invite code if you were given one.</body></html>" },
      { "ui.alpha.checking", "Asking the server…" },
      { "ui.alpha.open", "Open for you: {0} of the alpha''s waves ({1}). Signed in as {2}." },
      { "ui.alpha.openOffline", "Open on this computer: {0} wave(s) ({1}). The server could not be asked ({2})." },
      { "ui.alpha.none", "Nothing is open on this computer yet." },
      { "ui.alpha.signIn", "Sign in with Discord to open the alpha's scenarios." },
      { "ui.alpha.notReleased", "Signed in, but the alpha has not been released to this Discord account yet. Enter an invite code if you have one." },
      { "ui.alpha.banned", "This Discord account is banned from the Vassal Integration Services server, so the alpha can't open." },
      { "ui.alpha.badCode", "That invite code isn't known." },
      { "ui.alpha.failed", "The server could not be asked ({0})." },
      { "ui.alpha.code", "Invite code:" },
      { "ui.alpha.join", "Join" },
      { "ui.alpha.signInButton", "Sign in with Discord…" },
      { "ui.alpha.refresh", "Refresh" },
      { "ui.alpha.restart", "New scenarios are open: they show in the scenario browser the next time you open it." },
      { "ui.alpha.daysTitle", "The 12 days of Christmas" },
      { "ui.alpha.day0", "Christmas Eve ({0}): the tutorial" },
      { "ui.alpha.dayN", "Day {0} ({1}): {2} scenario(s)" },
      { "ui.alpha.stateDone", "done" },
      { "ui.alpha.stateLessons", "open: {0} of {1} lessons done (Help › Tutorial, \"Using the module\")" },
      { "ui.alpha.stateGames", "open: finish {0} game(s) to open the next day ({1} so far)" },
      { "ui.alpha.stateDate", "opens {0}" },
      { "ui.alpha.stateAfter", "opens when the day before is done" },
      { "ui.alpha.daysSignedIn", "Signed in as {0}." },
      { "ui.alpha.daysOffline", "The server could not be asked ({0}): this is the calendar as last heard." },
      { "ui.alpha.introDays", "<html><body style='width:440px'>This is an open alpha test build. Sign in with Discord to take part: its scenarios open day by day for every tester signed in.</body></html>" },
      { "ui.alpha.haveCode", "Have a code?" },
      { "ui.alpha.daysRule", "Play with Fair Play dice: a finished game counts for both players once the server has its dice." },
    };
    for (String[] e : s) EN.put(e[0], e[1]);
  }
  public static String t(Strings strings, String key, Object... args) {
    String v = null;
    try { if (strings != null) v = strings.t(key, args); } catch (RuntimeException ignored) { }
    if (v != null && !v.isEmpty() && !v.equals(key) && !v.startsWith("!") && !v.startsWith("??")) return v;
    String en = EN.get(key);
    if (en == null) return v != null ? v : key;
    return args.length == 0 ? en.replace("''", "'") : java.text.MessageFormat.format(en, args);
  }

  /** The 12 days of Christmas, when the module runs that alpha (set by the module before the first call), else null. */
  public static volatile AlphaDays days;

  private static String secret() { return AccountIdentity.serviceSecret(AccountIdentity.get().current()); }

  /**
   * At start (off the event thread): refreshes the keys; when this computer then holds none, opens the window once on
   * the event thread. changed: run on the event thread when the keys held changed (to refresh a browser).
   */
  public static void checkAtStart(String module, Component near, Strings s, Runnable changed) {
    new Thread(() -> {
      AlphaContent ac = AlphaContent.get();
      try { AccountIdentity.get().refresh(DiceService.url); } catch (Throwable e) { LOG.log(Level.FINE, "sign-in check", e); }
      boolean ch = false;
      java.util.List<String> before = ac.waves();
      AlphaDays d = days;
      try { if (d != null) d.sync(DiceService.url, secret()); else ac.refresh(DiceService.url, module, secret()); } catch (Throwable e) { LOG.log(Level.FINE, "alpha keys at start", e); }
      ch = !before.equals(ac.waves());
      // the days alpha opens its window while the tutorial step is not done (it says what to do); the waves alpha
      // while nothing is open
      AlphaDays.Status st = d == null ? null : d.last();
      final boolean any = d == null ? !ac.waves().isEmpty() : st != null && !st.steps.isEmpty() && st.steps.get(0).done, c = ch;
      SwingUtilities.invokeLater(() -> {
        if (c && changed != null) changed.run();
        if (!any) window(module, near, s, changed);
      });
    }, "ccue-alpha-start").start();
  }

  /** Tools › Alpha access…: modal. */
  public static void window(String module, Component near, Strings s, Runnable changed) {
    final String url = DiceService.url;
    final AlphaContent ac = AlphaContent.get();
    JPanel p = new JPanel(new GridBagLayout());
    GridBagConstraints c = new GridBagConstraints();
    c.gridx = 0; c.gridy = 0; c.anchor = GridBagConstraints.WEST; c.insets = new Insets(4, 4, 4, 4); c.fill = GridBagConstraints.HORIZONTAL;
    JLabel status = new JLabel(t(s, "ui.alpha.checking"));
    JTextField code = new JTextField(16);
    ReadableButton join = new ReadableButton(t(s, "ui.alpha.join")), sign = new ReadableButton(t(s, "ui.alpha.signInButton")), refresh = new ReadableButton(t(s, "ui.alpha.refresh"));
    JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); row1.add(sign); row1.add(refresh);
    JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0)); row2.add(new JLabel(t(s, "ui.alpha.code"))); row2.add(code); row2.add(join);
    // The days alpha is open to everyone signed in (Mark, 20 Dec 2026: "Why still the code???"): the invite code box
    // waits behind "Have a code?" (for a maintainer's dry run or an invited group).
    if (days != null) {
      ReadableButton have = new ReadableButton(t(s, "ui.alpha.haveCode"));
      row1.add(have); row2.setVisible(false);
      have.addActionListener(e -> { row2.setVisible(true); have.setVisible(false); java.awt.Window w = SwingUtilities.getWindowAncestor(p); if (w != null) w.pack(); code.requestFocusInWindow(); });
    }
    p.add(new JLabel(t(s, days != null ? "ui.alpha.introDays" : "ui.alpha.intro")), c); c.gridy++; p.add(status, c); c.gridy++; p.add(row1, c); c.gridy++; p.add(row2, c);
    final java.util.List<String> before = ac.waves();
    java.util.function.Consumer<java.util.concurrent.Callable<AlphaContent.Answer>> ask = call -> new Thread(() -> {
      String text;
      try {
        try { AccountIdentity.get().refresh(url); } catch (Throwable e) { LOG.log(Level.FINE, "sign-in check", e); }
        AlphaContent.Answer a = call.call();
        java.util.List<String> w = ac.waves();
        AlphaDays d = days;
        text = d != null && d.last() != null ? calendar(s, d.last(), t(s, "ui.alpha.daysSignedIn", d.last().name == null ? "?" : d.last().name))
            : w.isEmpty() ? t(s, "ui.alpha.none") : t(s, "ui.alpha.open", w.size(), String.join(", ", w), a.name == null ? "?" : a.name);
      } catch (DiceService.Refused r) {
        text = r.status == 401 ? t(s, "ui.alpha.signIn") : r.banned() ? t(s, "ui.alpha.banned") : r.status == 403 ? t(s, "ui.alpha.notReleased")
            : r.status == 404 ? t(s, "ui.alpha.badCode") : t(s, "ui.alpha.failed", r.getMessage());
      } catch (Exception e) {
        java.util.List<String> w = ac.waves();
        AlphaDays d = days;
        if (d != null && d.last() != null) text = calendar(s, d.last(), t(s, "ui.alpha.daysOffline", String.valueOf(e.getMessage())));
        else text = w.isEmpty() ? t(s, "ui.alpha.failed", String.valueOf(e.getMessage())) : t(s, "ui.alpha.openOffline", w.size(), String.join(", ", w), String.valueOf(e.getMessage()));
      }
      final String fin = text.startsWith("<html>") ? text : "<html><body style='width:440px'>" + esc(text) + "</body></html>";
      SwingUtilities.invokeLater(() -> status.setText(fin));
    }, "ccue-alpha").start();
    Runnable load = () -> ask.accept(() -> { AlphaDays d = days; if (d == null) return ac.refresh(url, module, secret());
      AlphaDays.Status st = d.sync(url, secret()); return new AlphaContent.Answer(st.keys, st.name); });
    refresh.addActionListener(e -> { status.setText(t(s, "ui.alpha.checking")); load.run(); });
    join.addActionListener(e -> {
      String v = code.getText();
      if (v == null || v.trim().isEmpty()) return;
      status.setText(t(s, "ui.alpha.checking"));
      ask.accept(() -> { AlphaContent.Answer a = AlphaContent.join(url, module, secret(), v); ac.replace(a.keys);
        AlphaDays d = days; if (d != null) { AlphaDays.Status st = d.sync(url, secret()); return new AlphaContent.Answer(st.keys, st.name); } return a; });
    });
    sign.addActionListener(e -> FairPlaySignIn.window(p, s, load));
    load.run();
    JOptionPane.showMessageDialog(near, p, days != null ? t(s, "ui.alpha.daysTitle") : t(s, "ui.alpha.title"), JOptionPane.PLAIN_MESSAGE);
    if (!before.equals(ac.waves()) && changed != null) changed.run();
  }
  /** The calendar as an HTML list: each day, its date and where this player stands. */
  static String calendar(Strings s, AlphaDays.Status st, String head) {
    StringBuilder b = new StringBuilder("<html><body style='width:480px'>").append(esc(head)).append("<br>").append(esc(t(s, "ui.alpha.daysRule"))).append("<table cellpadding='2'>");
    for (int i = 0; i < st.steps.size(); i++) {
      AlphaDays.Step x = st.steps.get(i);
      String name = i == 0 ? t(s, "ui.alpha.day0", x.opens) : t(s, "ui.alpha.dayN", i, x.opens, x.scenarios.size());
      String state = x.done ? t(s, "ui.alpha.stateDone") : x.open ? ("lessons".equals(x.kind) ? t(s, "ui.alpha.stateLessons", x.have, x.need) : t(s, "ui.alpha.stateGames", x.need, x.have))
          : i > st.today ? t(s, "ui.alpha.stateDate", x.opens) : t(s, "ui.alpha.stateAfter");
      String colour = x.done ? "#2e6b2e" : x.open ? "#1f4f8f" : "#777777";
      b.append("<tr><td>").append(x.done ? "✓" : x.open ? "▶" : "·").append("</td><td><b>").append(esc(name)).append("</b></td><td style='color:")
       .append(colour).append("'>").append(esc(state)).append("</td></tr>");
    }
    return b.append("</table></body></html>").toString();
  }
  private static String esc(String x) { return x.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
}

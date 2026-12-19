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
      try { ac.refresh(DiceService.url, module, secret()); } catch (Throwable e) { LOG.log(Level.FINE, "alpha keys at start", e); }
      ch = !before.equals(ac.waves());
      final boolean any = !ac.waves().isEmpty(), c = ch;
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
    p.add(new JLabel(t(s, "ui.alpha.intro")), c); c.gridy++; p.add(status, c); c.gridy++; p.add(row1, c); c.gridy++; p.add(row2, c);
    final java.util.List<String> before = ac.waves();
    java.util.function.Consumer<java.util.concurrent.Callable<AlphaContent.Answer>> ask = call -> new Thread(() -> {
      String text;
      try {
        try { AccountIdentity.get().refresh(url); } catch (Throwable e) { LOG.log(Level.FINE, "sign-in check", e); }
        AlphaContent.Answer a = call.call();
        java.util.List<String> w = ac.waves();
        text = w.isEmpty() ? t(s, "ui.alpha.none") : t(s, "ui.alpha.open", w.size(), String.join(", ", w), a.name == null ? "?" : a.name);
      } catch (DiceService.Refused r) {
        text = r.status == 401 ? t(s, "ui.alpha.signIn") : r.banned() ? t(s, "ui.alpha.banned") : r.status == 403 ? t(s, "ui.alpha.notReleased")
            : r.status == 404 ? t(s, "ui.alpha.badCode") : t(s, "ui.alpha.failed", r.getMessage());
      } catch (Exception e) {
        java.util.List<String> w = ac.waves();
        text = w.isEmpty() ? t(s, "ui.alpha.failed", String.valueOf(e.getMessage())) : t(s, "ui.alpha.openOffline", w.size(), String.join(", ", w), String.valueOf(e.getMessage()));
      }
      final String fin = "<html><body style='width:440px'>" + esc(text) + "</body></html>";
      SwingUtilities.invokeLater(() -> status.setText(fin));
    }, "ccue-alpha").start();
    Runnable load = () -> ask.accept(() -> ac.refresh(url, module, secret()));
    refresh.addActionListener(e -> { status.setText(t(s, "ui.alpha.checking")); load.run(); });
    join.addActionListener(e -> {
      String v = code.getText();
      if (v == null || v.trim().isEmpty()) return;
      status.setText(t(s, "ui.alpha.checking"));
      ask.accept(() -> { AlphaContent.Answer a = AlphaContent.join(url, module, secret(), v); ac.replace(a.keys); return a; });
    });
    sign.addActionListener(e -> FairPlaySignIn.window(p, s, load));
    load.run();
    JOptionPane.showMessageDialog(near, p, t(s, "ui.alpha.title"), JOptionPane.PLAIN_MESSAGE);
    if (!before.equals(ac.waves()) && changed != null) changed.run();
  }
  private static String esc(String x) { return x.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
}

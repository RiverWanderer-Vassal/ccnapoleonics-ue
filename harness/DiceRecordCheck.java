// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccue.engine.Fair;
import ccnue.engine.Action;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.*;
import java.security.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** The Dice record (Mark, 20 Nov 2026): a game rolled by a stand-in Fair Play service (a local key, as ServiceRollTest's
 *  dev server), with numbers skipped once as an undo leaves them. Checks the roll numbers on the battle log lines, the
 *  record's rows and gap, and that clicking a row shows its line; writes screenshots.
 *  xvfb-run -a java -cp "build/mod:$V/*:out" ccnue.ui.DiceRecordCheck <out dir> */
public final class DiceRecordCheck {
  static int pass, fail;
  static void check(boolean ok, String what) { if (ok) pass++; else fail++; System.out.println((ok ? "ok   " : "FAIL ") + what); }
  static KeyPair kp;
  static String gid = "0123456789abcdef0123456789abcdef";
  static Action signed(int n, Action a) throws Exception {
    String seed = Fair.hex(Fair.sha(("seed" + n + a.core()).getBytes("UTF-8")));
    Signature s = Signature.getInstance("Ed25519"); s.initSign(kp.getPrivate());
    s.update(Fair.serviceMessage(gid, n, Fair.actionHash(a.core()), seed).getBytes("UTF-8"));
    return a.withSeed('S', seed, n + ":" + Base64.getEncoder().encodeToString(s.sign()));
  }
  public static void main(String[] args) throws Exception {
    String out = args.length > 0 ? args[0] : ".";
    Method sa = Standalone.class.getDeclaredMethod("setArt", String.class); sa.setAccessible(true); sa.invoke(null, "art");
    ViewOptions.setQuiet(ViewOptions.Opt.ANIMATION, true); ViewOptions.setQuiet(ViewOptions.Opt.MOVE_ANIM, true); ViewOptions.setQuiet(ViewOptions.Opt.BATTLE_CLOSEUP, true);
    kp = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    byte[] enc = kp.getPublic().getEncoded(); Fair.SERVICE_MODULE = "CCNue";
    Fair.addKey(Base64.getEncoder().encodeToString(Arrays.copyOfRange(enc, enc.length - 32, enc.length)));
    Scenario sc = Scenario.parse(Scenario.ROLICA);
    Game g = new Game(sc, new Random(5));
    g.applyRecorded(signed(1, Game.startAction(new TreeSet<>(Collections.singleton("DICE:" + gid)))));
    Random r = new Random(5); int n = 1, rolled = 1; boolean skipped = false;
    for (int step = 0; step < 260 && rolled < 40 && g.phase() != Game.Phase.OVER; step++) {
      Action a = RandomPlayer.choose(g, r);
      Game copy = Game.replay(sc, g.encodedHistory()); copy.applyRecorded(Action.decode(a.encode()));
      if (!copy.lastStepRevealed()) { g.applyRecorded(Action.decode(a.encode())); continue; }
      n++; if (rolled == 12 && !skipped) { n += 2; skipped = true; }   // two numbers used by undone actions
      g.applyRecorded(signed(n, Action.decode(a.core()))); rolled++; System.out.println("roll " + n + " step " + step);
    }
    System.out.println("rolled " + rolled + ", last number " + n);
    Constructor<Standalone> k = Standalone.class.getDeclaredConstructor(Game.class); k.setAccessible(true);
    Standalone s = k.newInstance(g); GamePanel[] p = new GamePanel[1]; JFrame[] f = new JFrame[1];
    SwingUtilities.invokeAndWait(() -> { p[0] = new GamePanel(s); s.panel = p[0]; f[0] = new JFrame(); f[0].add(p[0]); f[0].setSize(1440, 875); f[0].setVisible(true); p[0].refresh(); });
    System.out.println("panel up"); Thread.sleep(1500);
    String text = p[0].log.getText();
    check(text.contains(" 5 ") || text.contains("5 "), "a roll number is in the battle log text");
    List<ccue.ui.DiceRecord.Row> rows = DiceRecord.rows(g);
    int svc = 0, gaps = 0; for (ccue.ui.DiceRecord.Row x : rows) { if (x.status == ccue.ui.DiceRecord.Status.UNDONE) gaps++; else if (x.n > 0) svc++; }
    check(svc == rolled, "one row per service roll: " + svc + " of " + rolled);
    check(gaps == 1, "the undone numbers show as one row: " + gaps);
    ccue.ui.DiceRecord.Row gap = null; for (ccue.ui.DiceRecord.Row x : rows) if (x.status == ccue.ui.DiceRecord.Status.UNDONE) gap = x;
    check(gap != null && gap.n2 == gap.n + 1, "the gap covers two numbers: " + (gap == null ? "-" : gap.n + "-" + gap.n2));
    for (ccue.ui.DiceRecord.Row x : rows) if (x.status != ccue.ui.DiceRecord.Status.UNDONE && (x.what.isEmpty() || x.line < 0)) { check(false, "row " + x.n + " says what it was for"); break; }
    for (int i = 0; i < Math.min(rows.size(), 14); i++) { ccue.ui.DiceRecord.Row x = rows.get(i); System.out.println("  " + (x.n > 0 ? x.n : "") + (x.n2 > x.n ? "-" + x.n2 : "") + " | " + x.index + " | " + x.side + " | " + x.what + " | " + DiceRecord.status(x)); }
    SwingUtilities.invokeAndWait(() -> DiceRecord.open(p[0]));
    Thread.sleep(800);
    Window w = ccue.ui.OneWindow.get(DiceRecord.KEY);
    check(w != null && w.isShowing(), "the record opens");
    SwingUtilities.invokeAndWait(() -> DiceRecord.open(p[0]));
    check(ccue.ui.OneWindow.get(DiceRecord.KEY) == w, "asking again brings the same window");
    JTable t = find(w, JTable.class);
    int row = -1; for (int i = 0; i < rows.size(); i++) if (rows.get(i).n == 9) row = i;
    final int fr = row; final Rectangle cell = t.getCellRect(fr, 3, true);
    SwingUtilities.invokeAndWait(() -> { t.scrollRectToVisible(cell); t.setRowSelectionInterval(fr, fr);
      for (java.awt.event.MouseListener ml : t.getMouseListeners()) ml.mouseClicked(new java.awt.event.MouseEvent(t, java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, cell.x + 5, cell.y + 5, 1, false)); });
    Thread.sleep(500);
    String sel = p[0].log.getSelectedText();
    check(sel != null && sel.trim().startsWith("9 "), "clicking roll 9 selects its battle log line: " + sel);
    shot(w, out + "/dice-record.png"); shot(f[0], out + "/dice-log.png");
    System.out.println("RESULT checks " + pass + ", failures " + fail);
    System.exit(0);
  }
  static <T> T find(Container c, Class<T> k) { for (Component x : c.getComponents()) { if (k.isInstance(x)) return k.cast(x); if (x instanceof Container) { T y = find((Container) x, k); if (y != null) return y; } } return null; }
  static void shot(Window w, String path) throws Exception {
    BufferedImage im = new BufferedImage(w.getWidth(), w.getHeight(), BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> w.paint(im.getGraphics()));
    javax.imageio.ImageIO.write(im, "png", new java.io.File(path));
  }
}

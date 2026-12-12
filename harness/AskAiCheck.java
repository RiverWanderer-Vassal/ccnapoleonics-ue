// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;

import ccnue.engine.*;
import ccue.engine.Side;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/**
 * #391, Ask an AI (paste mode): the window copies the position, reads a pasted CHOICE and a pasted PLAN, and plays them
 * step by step; screenshots of the window. Runs on the stand-alone panel (no VASSAL, no art needed).
 *   xvfb-run -a -s "-screen 0 1440x900x24" java -cp "build/mod:$V/*:out" ccnue.ui.AskAiCheck <out>
 */
public final class AskAiCheck {
  public static void main(String[] a) throws Exception {
    String out = a[0]; new File(out).mkdirs();
    PrintStream log = new PrintStream(new FileOutputStream(out + "/askai.log"), true, "UTF-8");
    Standalone.setArt("art");
    Game g = new Game(Scenario.parse(Scenario.ROLICA), new Random(3)); g.start();
    Standalone s = new Standalone(g);
    JFrame[] f = new JFrame[1];
    SwingUtilities.invokeAndWait(() -> { f[0] = new JFrame("Ask an AI check"); s.panel = new GamePanel(s); f[0].add(s.panel); s.panel.refresh(); f[0].setBounds(0, 0, 1440, 875); f[0].setVisible(true); });
    Thread.sleep(1500);
    SwingUtilities.invokeAndWait(() -> AskAiWindow.show(s.panel)); Thread.sleep(800);
    AskAiWindow w = field();
    // 1. copy: the clipboard holds the primer, the position and the numbered options
    SwingUtilities.invokeAndWait(w::copyRequest); Thread.sleep(300);
    String clip = (String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
    log.println("CHECK copied " + clip.length() + " chars; primer " + clip.contains("PRIMER FOR AN AI PLAYER") + ", position " + clip.contains("== POSITION") + ", options " + clip.contains("\n1. Play ") + ", status '" + w.status.getText() + "'");
    // 2. a CHOICE: the second card
    List<AiText.Option> opts = AiText.options(s.game);
    w.reply.setText("Looking at the centre...\n\n**CHOICE 2**\nREASON keep the attack cards for later");
    SwingUtilities.invokeAndWait(w::readReply);
    log.println("CHECK choice read: '" + w.result.getText().replace('\n', '|') + "', Play enabled " + !ccue.ui.FrontDoor.suppressed(w.play));
    shot(w.d, out + "/1_choice.png");
    int before = s.game.historySize();
    SwingUtilities.invokeAndWait(w::playIt); Thread.sleep(1500);
    log.println("CHECK choice played: history " + before + " -> " + s.game.historySize() + ", played " + opts.get(1).text);
    // play on to TOP's next card with random moves, then a whole planned turn
    Random r = new Random(5);
    while (!(s.game.decision().side == Side.TOP && s.game.decision().kind == Decision.Kind.PLAY_CARD)) RandomPlayer.step(s.game, r);
    SwingUtilities.invokeAndWait(s.panel::refresh);
    SwingUtilities.invokeAndWait(w::copyRequest);
    log.println("CHECK primer only once: " + !((String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor)).contains("PRIMER FOR AN AI PLAYER"));
    String plan = planFor(s.game);
    w.reply.setText("Here is my plan:\n```\nPLAN\n" + plan + "```\nREASON push in the centre");
    SwingUtilities.invokeAndWait(w::readReply);
    log.println("CHECK plan read: '" + w.result.getText().replace('\n', '|') + "'");
    shot(w.d, out + "/2_plan.png");
    before = s.game.historySize();
    SwingUtilities.invokeAndWait(w::playIt);
    for (int i = 0; i < 80 && w.runner != null; i++) { Thread.sleep(250); SwingUtilities.invokeAndWait(s.panel::refresh); }
    log.println("CHECK plan played: history " + before + " -> " + s.game.historySize() + ", status '" + w.status.getText() + "', decision now " + s.game.decision().kind + " " + s.game.decision().side);
    shot(w.d, out + "/3_after.png"); shot(f[0], out + "/3_board.png");
    // 3. a reply to an old position is refused
    w.reply.setText("CHOICE 1"); SwingUtilities.invokeAndWait(w::readReply);
    log.println("CHECK stale choice refused: '" + w.result.getText() + "', Play enabled " + !ccue.ui.FrontDoor.suppressed(w.play));
    log.println("DONE"); System.exit(0);
  }

  /** A plan for the turn: the first section card, two orders and their first moves, from the listed options. */
  static String planFor(Game g) {
    Game c = Game.replay(g.scenario, g.encodedHistory(), new Random(1));
    StringBuilder b = new StringBuilder();
    int orders = 0;
    while (c.decision().side == Side.TOP && AiText.PLAN_KINDS.contains(c.decision().kind)) {
      Decision d = c.decision(); List<AiText.Option> o = AiText.options(c); AiText.Option pick = null;
      if (d.kind == Decision.Kind.PLAY_CARD) for (AiText.Option x : o) if (Card.valueOf(x.action.arg(0)).section) { pick = x; break; }
      if (d.kind == Decision.Kind.ORDER) pick = orders++ < 2 ? o.get(0) : o.get(o.size() - 1);
      if (d.kind == Decision.Kind.MOVE) pick = o.size() > 1 && orders < 99 ? o.get(0) : o.get(o.size() - 1);
      if (d.kind == Decision.Kind.MOVE && b.toString().contains("MOVE")) pick = o.get(o.size() - 1);
      if (pick == null) break;
      b.append(AiText.line(c, pick.action)).append('\n');
      c.apply(pick.action);
      if (d.kind == Decision.Kind.MOVE && pick.action.type == ccnue.engine.Action.Type.MOVES_DONE) break;
    }
    return b.toString();
  }

  static AskAiWindow field() throws Exception { java.lang.reflect.Field fo = AskAiWindow.class.getDeclaredField("open"); fo.setAccessible(true); return (AskAiWindow) fo.get(null); }

  static void shot(Component c, String file) throws Exception {
    BufferedImage im = new BufferedImage(Math.max(1, c.getWidth()), Math.max(1, c.getHeight()), BufferedImage.TYPE_INT_RGB);
    SwingUtilities.invokeAndWait(() -> c.paint(im.getGraphics()));
    javax.imageio.ImageIO.write(im, "png", new File(file));
  }
}

package ccnue.ui;
import java.util.*;
import ccnue.engine.*;
import ccue.engine.Side;
import ccue.ui.CardManifest;
/** The Card manifest on core: every copy counted, the hidden player's hand and the deck never named, places in their roles. */
public final class ManifestCheck {
  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art")); int checks = 0, bad = 0, hiddenHands = 0;
    for (String t : Scenario.builtIn()) { Scenario sc = Scenario.parse(t); if (!sc.code.matches("B00[1-5]")) continue;
      Game g = new Game(sc, new Random(3)); g.start(Collections.emptySet()); Random r = new Random(3);
      Standalone s = new Standalone(g); s.panel = new GamePanel(s);
      final Standalone s0 = s;
      Controller seat = new Controller() {   // a two-player seat: this player is the BOTTOM side only
        public Game game() { return s0.game(); }
        public boolean canAct(Side x) { return x == Side.BOTTOM; }
        public Side viewSide() { return Side.BOTTOM; }
        public Side playerSide() { return Side.BOTTOM; }
        public void act(Action x) { }
        public void requestUndo() { }
        public void requestOverride(Action x) { }
      };
      GamePanel seated = new GamePanel(seat);
      for (int i = 0; i < 300 && g.phase() != Game.Phase.OVER && g.decision() != null; i++) {
        RandomPlayer.step(g, r);
        if (i % 20 != 0) continue;
        s.game = g; List<CardManifest.Deck> decks = CardWindows.manifest(s.panel);
        CardManifest.Deck cmd = decks.get(0);
        int total = 0; for (Card c : Card.values()) total += c.countIn(g.deckName());
        checks++; if (cmd.count() != total) { bad++; System.out.println("BAD count " + cmd.count() + " vs " + total); }
        List<CardManifest.Deck> seatDecks = CardWindows.manifest(seated);
        cmd = seatDecks.get(0); checks++; if (cmd.count() != total) { bad++; System.out.println("BAD seat count"); }
        for (Side sd : new Side[] { Side.TOP, Side.BOTTOM }) if (!seated.mayShowHand(sd)) { hiddenHands++;
          String hand = I18n.t("ui.v4tb.mfPlaceHand", I18n.side(g, sd));
          for (CardManifest.Row row : cmd.rows) for (CardManifest.Place p : row.places) { checks++; if (hand.equals(p.label)) { bad++; System.out.println("BAD names hidden hand"); } }
        }
        int hidden = 0; for (CardManifest.Row row : cmd.rows) for (Object[] l : CardManifest.lines(null, row)) if (l[0] == CardManifest.Role.HIDDEN) hidden += (Integer) l[2];
        checks++; if (hidden < g.deckSize()) { bad++; System.out.println("BAD hidden " + hidden + " < deck " + g.deckSize()); }
      }
    }
    System.out.println("hidden-hand views: " + hiddenHands); System.out.println(bad == 0 && checks > 0 ? "ALL OK (" + checks + " checks)" : "FAILED " + bad); System.exit(bad == 0 ? 0 : 1);
  }
}

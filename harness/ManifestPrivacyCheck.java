package ccnue.ui;
import java.lang.reflect.Field;
import java.util.*;
import ccnue.engine.*;
import ccue.engine.Side;
import ccue.ui.CardManifest;
import ccue.ui.ManifestPrivacy;
/**
 * Core's card manifest privacy test (Mark, 31 Dec 2026: "it is absolutely essential that manifest feature does not reveal
 * any information to a player or observer that is not known to them") on Napoleonics' manifest: at many points of many
 * games, for each player of a two-player game (also by email: the same seat between moves), an observer, and one person
 * playing both sides with hands hidden, (1) no card is shown in more places than the viewer knows of (own hand and Square
 * Track, cards in play, the Courier Rack, the discard pile since the last reshuffle), and (2) dealing the cards the viewer
 * can't know differently (deck, the other hand, the other Square Track) changes not one character of the list. Pass and
 * play too, on a shown screen: only the side whose player pressed.
 * Run with -cp "build/mod:<out>:$V/*"; prints ALL OK.
 */
public final class ManifestPrivacyCheck {
  static Field F_DECK, F_HANDS, F_SQ;
  @SuppressWarnings("unchecked") static List<Card> deck(Game g) throws Exception { return (List<Card>) F_DECK.get(g); }
  @SuppressWarnings("unchecked") static List<Card> hand(Game g, Side s) throws Exception { return ((EnumMap<Side, List<Card>>) F_HANDS.get(g)).get(s); }
  @SuppressWarnings("unchecked") static Card[] square(Game g, Side s) throws Exception { return ((EnumMap<Side, Card[]>) F_SQ.get(g)).get(s); }

  static Controller seat(Standalone s0, Side me, boolean both) {
    return new Controller() {
      public Game game() { return s0.game(); }
      public boolean canAct(Side x) { return both || x == me; }
      public Side viewSide() { return me == null ? Side.BOTTOM : me; }
      public Side playerSide() { return both ? null : me; }
      public void act(Action x) { }
      public void requestUndo() { }
      public void requestOverride(Action x) { }
    };
  }
  /** What this viewer knows by the rule on known cards, worked out here from the game, not by the manifest's code. */
  static Map<String, Integer> known(Game g, Set<Side> sees) throws Exception {
    Map<String, Integer> k = new HashMap<>();
    for (Side s : sees) { for (Card c : hand(g, s)) k.merge(I18n.card(c), 1, Integer::sum); for (Card c : square(g, s)) if (c != null) k.merge(I18n.card(c), 1, Integer::sum); }
    for (Card c : g.inPlay()) k.merge(I18n.card(c), 1, Integer::sum);
    for (Card c : g.rack()) k.merge(I18n.card(c), 1, Integer::sum);
    for (Card c : g.discardPile()) k.merge(I18n.card(c), 1, Integer::sum);
    return k;
  }
  /** Deal again the cards in the deck and in the hands and Square Tracks of the sides not in {@code sees}; undo puts them back. */
  static Runnable[] redeal(Game g, Set<Side> sees, long seed) throws Exception {
    List<Card> d = deck(g); List<Card> dOld = new ArrayList<>(d);
    Map<Side, List<Card>> hOld = new EnumMap<>(Side.class); Map<Side, Card[]> sqOld = new EnumMap<>(Side.class);
    for (Side s : Side.values()) { hOld.put(s, new ArrayList<>(hand(g, s))); sqOld.put(s, square(g, s).clone()); }
    Runnable deal = () -> { try {
      List<Card> pool = new ArrayList<>(d);
      for (Side s : Side.values()) if (!sees.contains(s)) { pool.addAll(hand(g, s)); for (Card c : square(g, s)) if (c != null) pool.add(c); }
      Collections.shuffle(pool, new Random(seed)); int i = 0;
      for (Side s : Side.values()) if (!sees.contains(s)) {
        List<Card> h = hand(g, s); for (int j = 0; j < h.size(); j++) h.set(j, pool.get(i++));
        Card[] tr = square(g, s); for (int j = 0; j < tr.length; j++) if (tr[j] != null) tr[j] = pool.get(i++);
      }
      for (int j = 0; j < d.size(); j++) d.set(j, pool.get(i++));
    } catch (Exception e) { throw new RuntimeException(e); } };
    Runnable undo = () -> { try {
      d.clear(); d.addAll(dOld);
      for (Side s : Side.values()) { List<Card> h = hand(g, s); h.clear(); h.addAll(hOld.get(s)); System.arraycopy(sqOld.get(s), 0, square(g, s), 0, sqOld.get(s).length); }
    } catch (Exception e) { throw new RuntimeException(e); } };
    return new Runnable[] { deal, undo };
  }

  public static void main(String[] a) throws Exception {
    Standalone.setArt(System.getProperty("ccnue.art", "art"));
    F_DECK = Game.class.getDeclaredField("deck"); F_HANDS = Game.class.getDeclaredField("hands"); F_SQ = Game.class.getDeclaredField("squareTrack");
    for (Field f : new Field[] { F_DECK, F_HANDS, F_SQ }) f.setAccessible(true);
    ViewOptions.set(ViewOptions.Opt.SOLO_SHOW_HANDS, false);
    int views = 0, reshuffles = 0, squares = 0, soloViews = 0, passViews = 0; List<String> problems = new ArrayList<>();
    for (String t : Scenario.builtIn()) { Scenario sc = Scenario.parse(t); if (!sc.code.matches("B0(0[1-9]|1[0-5])")) continue;
      for (int run = 0; run < 3; run++) {
        Game g = new Game(sc, new Random(run * 31 + 5)); g.start(Collections.emptySet()); Random r = new Random(run * 17 + 3);
        Standalone s = new Standalone(g); s.panel = new GamePanel(s);
        GamePanel top = new GamePanel(seat(s, Side.TOP, false)), bottom = new GamePanel(seat(s, Side.BOTTOM, false)),
            observer = new GamePanel(new Controller() {
              public Game game() { return s.game(); } public boolean canAct(Side x) { return false; } public Side viewSide() { return Side.BOTTOM; }
              public void act(Action x) { } public void requestUndo() { } public void requestOverride(Action x) { } }),
            solo = new GamePanel(seat(s, null, true));
        // pass and play: two people, both sides, this screen; only the side whose player pressed is seen
        ViewOptions.setQuiet(ViewOptions.Opt.PASS_AND_PLAY, true);
        GamePanel pass = new GamePanel(seat(s, null, true));
        javax.swing.JFrame frame = new javax.swing.JFrame(); javax.swing.SwingUtilities.invokeAndWait(() -> { frame.setContentPane(pass); frame.setBounds(0, 0, 1440, 875); frame.setVisible(true); });
        Field gate = ccue.ui.HandOver.class.getDeclaredField("gate"); gate.setAccessible(true);
        Object gt = gate.get(pass.handOver()); java.lang.reflect.Method reveal = gt.getClass().getDeclaredMethod("reveal", String.class); reveal.setAccessible(true);
        int lastDiscard = 0;
        for (int i = 0; i < 2000 && g.phase() != Game.Phase.OVER && g.decision() != null; i++) {
          RandomPlayer.step(g, r); s.game = g;
          if (g.discardPile().size() < lastDiscard) reshuffles++;
          lastDiscard = g.discardPile().size();
          if (i % 7 != 0) continue;
          for (Side x : Side.values()) for (Card c : square(g, x)) if (c != null) squares++;
          Object[][] viewers = { { "TOP", top, EnumSet.of(Side.TOP) }, { "BOTTOM", bottom, EnumSet.of(Side.BOTTOM) }, { "observer", observer, EnumSet.noneOf(Side.class) } };
          for (Object[] v : viewers) {
            GamePanel gp = (GamePanel) v[1]; @SuppressWarnings("unchecked") Set<Side> sees = (Set<Side>) v[2];
            Runnable[] rd = redeal(g, sees, i * 101L + run);
            problems.addAll(ManifestPrivacy.check(sc.code + " step " + i + " " + v[0], () -> CardWindows.manifest(gp), known(g, sees), rd[0], rd[1]));
            views++;
          }
          if (pass.passPlay()) {
            Side pressed = (i / 7) % 2 == 0 ? Side.TOP : Side.BOTTOM;
            reveal.invoke(gt, pressed.name());
            Set<Side> sees = EnumSet.of(pressed);
            Runnable[] rd = redeal(g, sees, i * 29L + run);
            problems.addAll(ManifestPrivacy.check(sc.code + " step " + i + " pass and play, " + pressed + " pressed", () -> CardWindows.manifest(pass), known(g, sees), rd[0], rd[1]));
            passViews++;
          }
          // one person, both sides, hands hidden: the side not deciding may not be seen
          Decision d = g.decision(); Side deciding = d == null ? null : d.side != null ? d.side : g.active();
          if (deciding != null) {
            Set<Side> sees = EnumSet.of(deciding);
            Runnable[] rd = redeal(g, sees, i * 13L + run);
            problems.addAll(ManifestPrivacy.check(sc.code + " step " + i + " solo, hands hidden", () -> CardWindows.manifest(solo), known(g, sees), rd[0], rd[1]));
            soloViews++;
          }
        }
        javax.swing.SwingUtilities.invokeAndWait(frame::dispose); ViewOptions.setQuiet(ViewOptions.Opt.PASS_AND_PLAY, false);
      }
    }
    for (String p : problems.subList(0, Math.min(20, problems.size()))) System.out.println("BAD " + p);
    System.out.println("views " + views + ", solo views " + soloViews + ", pass and play views " + passViews + ", reshuffles " + reshuffles + ", square cards seen " + squares);
    System.out.println(problems.isEmpty() && views > 0 && reshuffles > 0 && passViews > 0 ? "ALL OK (" + (views + soloViews + passViews) + " views)" : "FAILED " + problems.size());
    System.exit(problems.isEmpty() ? 0 : 1);
  }
}

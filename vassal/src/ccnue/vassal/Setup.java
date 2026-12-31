// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.vassal;

import ccnue.engine.Game;
import ccnue.engine.Scenario;
import ccnue.ui.I18n;
import ccue.vassal.DiceService;
import java.util.Set;
import java.util.TreeSet;
import javax.swing.SwingUtilities;

/**
 * Setting out and starting a battle (the full module only). The Guest Module is built without this class (Mark, 22 Nov
 * 2026: "can CCN have a guest like Ancients (lite version)?"; CCA's Setup, ccancients-ue #20): it has no code to set out
 * or start a game, so it cannot be turned into a full module by changing a file; the module finds this class by name
 * and, without it, is the Guest Module (CCNUEModule.GUEST).
 */
final class Setup implements CCNUEModule.SetupHook {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(Setup.class);
  private final CCNUEModule m;
  Setup(CCNUEModule m) { this.m = m; }

  @Override public void startNew(String scen, Set<String> options) {
    if (scen == null) return;
    Game g = new Game(Scenario.parse(CCNUEModule.scenarios().get(scen)));
    m.scenarioName = scen; m.game = g; m.refreshRulesMenu(); m.clearRedo(); m.seatClash = null; m.seatNames.clear();
    m.carried.remove(scen); m.madeWith = CCNUEModule.VERSION;   // a new game from this module's library (#360)
    // every scenario (Mark, 3 Nov 2026): set out on the battlefield, with its tour if wanted, and nothing dealt or
    // rolled until "Start game"
    m.pendingOptions = new TreeSet<>(options);
    Set<String> shown = new TreeSet<>(options); shown.removeIf(z -> z.startsWith("AI:"));   // the opponent is recorded at the start
    g.preview(shown);   // the chosen decks and variants, shown as set out
    m.showGame();
  }

  /**
   * Secure dice are automatic (Mark, 3 Nov 2026: no option): a game with sides is registered with the dice service, so
   * the opening deal and any roll made while the opponent isn't connected (email, offline) come from the service; with
   * both players connected the two clients secure each roll between them. Solo games roll here.
   */
  @Override public void beginGame(Game g, Set<String> options, boolean tryService) {
    boolean sides = m.mySide() != null;
    // two players: both sign in with Discord (Mark, 31 Dec 2026: "make it mandatory", solo aside), in the 12 Days as everywhere
    if (sides && !options.contains(ccue.vassal.FairPlaySignIn.OPTION) && options.stream().noneMatch(z -> z.startsWith("AI:"))) {
      final boolean service = tryService; final Set<String> asked = options, o = new TreeSet<>(options); o.add(ccue.vassal.FairPlaySignIn.OPTION);
      ccue.vassal.FairPlaySignIn.gate(m.holder, I18n::t, () -> beginGame(g, o, service), () -> { if (m.game == g && g.historySize() == 0) m.pendingOptions = new TreeSet<>(asked); if (m.panel != null) m.panel.refresh(); });
      return;
    }
    // against the computer (chooser: Opponent): recorded at the start as "AI:<its side>:<level>:<module version>"; its
    // dice are rolled here (Mark, 6 Nov 2026: no Fair Play service for a game against the computer)
    String lvl = null; for (String o : options) if (o.equals("AI:STANDARD") || o.equals("AI:STRONGER") || o.equals("AI:BERNABOT")) lvl = o.substring(3);
    if (lvl != null) {
      options = new TreeSet<>(options); options.removeIf(z -> z.startsWith("AI:"));
      // in the alpha the bot's game rolls on the service too, so a finished one counts toward the next day (Mark, 19 Dec 2026)
      if (sides) { options.add("AI:" + m.mySide().other().name() + ":" + lvl + ":" + CCNUEModule.VERSION); tryService = tryService && CCNUEModule.alpha(); }
    }
    // the turn's player ends each turn with a press before the card draw, so Back can still take back its last step
    // (Mark, 21 Dec 2026; Game.END_CONFIRM): every game started here from 0.1.476
    if (!options.contains(Game.END_CONFIRM)) { options = new TreeSet<>(options); options.add(Game.END_CONFIRM); }
    // a game started solo stays solo (Mark, 4 Nov 2026): recorded at the start, logged, and no side can be taken later
    if (!sides && !m.observer() && !options.contains("SOLO")) { options = new TreeSet<>(options); options.add("SOLO"); }
    if (tryService && (sides || options.contains("SECURE_DICE") || CCNUEModule.alpha())) {   // register the game, then the opening deal comes from the service too
      Set<String> o = new TreeSet<>(options); o.remove("SECURE_DICE");
      m.serviceBusy = true; m.waitKey = "Moment"; m.panelFlash(m.waitWords());
      // the scenario only, never the player's name (privacy notice, cc-ue-core docs/privacy.md, #488)
      String label = CCNUEModule.serviceLabel(g, m.scenarioName);
      CCNUEModule.fairPlayStarted();
      final boolean solo = !sides || lvl != null;
      final boolean hide = HiddenPlay.wanted(g.scenario, o, sides && lvl == null);   // hidden hands (Mark, 22 Nov 2026): on with the service's dice, never against the computer
      final Set<String> cardSeats = new java.util.LinkedHashSet<>(), askSeats = new java.util.LinkedHashSet<>();   // this computer's seats in the new game: claimed before it is dealt
      if (hide) { Game probe = ccnue.engine.HiddenHands.probeOf(g.scenario, o); cardSeats.addAll(m.handSeats(probe)); askSeats.addAll(m.askSeats(probe)); }
      final java.util.Map<String, ccue.engine.Hands.SeatKey> handKeys = new java.util.HashMap<>();
      new Thread(() -> {
        String gid = null, tac = null; Exception err = null; boolean hidden = false;
        try { gid = DiceService.newGame(label, solo); } catch (Exception e) { err = e; }
        if (gid != null && hide) {   // the service deals the cards: registered with the decks and both seats
          Set<String> ho = new TreeSet<>(o); ho.add("DICE:" + gid); ho.add(ccnue.engine.HiddenHands.OPTION);
          try { tac = HiddenPlay.register(gid, g.scenario, ho, label); handKeys.putAll(m.hidden.claimNew(gid, tac == null ? null : tac.substring(ccnue.engine.HiddenHands.TAC_OPTION.length() + 1), askSeats)); hidden = true; } catch (Exception e) { LOG.info("CCNue: hidden hands not used (" + e + ")"); }
        }
        final String id = gid, tacOpt = tac; final Exception fail = err; final boolean hid = hidden;
        SwingUtilities.invokeLater(() -> {
          m.serviceBusy = false;
          LOG.info("CCNue: dice service for the new game: " + (id != null ? "registered" : "not used (" + fail + ")"));
          if (id == null) {   // no service: the game starts anyway; rolls are secured between the clients when both are online
            m.panelFlash(I18n.t("ui.module.serviceNotUsed", FairPlayRefusals.why(fail)));
            beginGame(g, o, false);
            // sign-in needed (offered once a session) or banned (said plainly): core v0.95.0, docs/fair-play.md rule 14
            SwingUtilities.invokeLater(() -> FairPlayRefusals.handle(fail, m.holder));
            return;
          }
          o.add("DICE:" + id); m.serviceHigh = 0;
          o.remove(HiddenPlay.NO_OPTION); if (hid) { o.add(ccnue.engine.HiddenHands.OPTION); if (HiddenPlay.tied(id)) o.add(ccnue.engine.HiddenHands.ROLLS); if (tacOpt != null) o.add(tacOpt); m.hidden.starting(id, tacOpt == null ? null : tacOpt.substring(ccnue.engine.HiddenHands.TAC_OPTION.length() + 1), cardSeats, askSeats, handKeys); } else if (hide) m.panelFlash(I18n.t("ui.hidden.notUsed"));
          m.serviceRoll(Game.startAction(o), o);
        });
      }, "ccnue-dice").start();
      return;
    }
    g.start(options);
    m.afterStart();
  }
}

// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.legacy;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import ccue.engine.Side;
import ccue.vlog.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/**
 * A CCN UE game as a log for the CCN v5 module (5.1), to step through there: the "_v5" log beside a UE autolog. The v5
 * module's own set-up save of the scenario is the starting state, read from the player's v5 .vmod (it is not shipped
 * with UE). Core's ccue.vlog writes the log; this class holds what is CCN v5's:
 *  - the board: its hex grid, its pieces matched to the UE pieces by hex, the Victory Banner slots, terrain names and
 *    colours; moves with movement trails, the ordered/moved highlight (markmoved), Strength, the battled marker
 *    (MarkerLevel = cBattled) and eliminated pieces sent to the scoring side's banner track (as v5's claimVB does);
 *  - combat: the palette's Attacker and Target markers, and v5's reports (may attack, dice images and tallies, hits,
 *    hits applied, may battle back);
 *  - cards: the deck the UE game used initialised from its storage deck into the Draw Deck (as the panel does), dealt,
 *    played to the side's played-card spot, discarded, reshuffled and drawn as in the UE game, with v5's play and
 *    discard reports;
 *  - turns: v5's "ends turn" and turn-header reports; trails, highlights and battled markers clear at each end of turn.
 * Other UE log lines are plain report lines.
 *
 * The same log suits the classic CCN v4 module (4.2.11: the same board, pieces, cards and reports as v5), written as
 * "_v4"; and the CCN Epic &amp; Grand Battles v4 module (4.0.7) for Epic and Grand Battle games ({@link Target#EPIC_V4}): its
 * set-ups have their own names ({@link #EPIC_SETUPS}), its board's grid is fitted to the set-up's pieces, its Command
 * Deck is the set-up's, played cards go to the side's Center play spot and each Corps Commander's cards to his hand.
 *
 * Command line (run-kit): ccnue.results.V5Log <UE .vlog> <CCN v5, v4 or Epic v4 .vmod> [<out .vlog>] (default: <UE log>_v5.vlog,
 * or _v4.vlog for a v4 module). Design: cc-ue-core docs/legacy-logs.md.
 */
public final class V5Export {
  /** v5's standard board (tools/scen/v5_to_v6.py). */
  public static final OffsetGrid GRID = new OffsetGrid(75, 118.5, 87, 133, 75.33);
  static final String MAIN = "Main Map";

  /** The legacy module a log is for: its name in the log's lines and the log's file-name suffix. */
  public enum Target {
    V5("v5", "_v5"), V4("v4", "_v4"), EPIC_V4("Epic v4", "_v4");
    public final String label, suffix;
    Target(String label, String suffix) { this.label = label; this.suffix = suffix; }
    /** A module's target from its moduledata (name and version), or null if it is not a CCN v4, Epic v4 or v5 module. */
    public static Target of(String moduledata) {
      Matcher n = Pattern.compile("<name>([^<]*)</name>").matcher(moduledata), v = Pattern.compile("<version>([^<]*)</version>").matcher(moduledata);
      if (!n.find() || !v.find()) return null;
      String name = n.group(1), ver = v.group(1).trim();
      if (!name.contains("Napoleonics") || name.contains("UE") || name.contains("Ultimate")) return null;
      if (ver.startsWith("5")) return name.contains("Epic") ? null : V5;
      if (ver.startsWith("4")) return name.contains("Epic") ? EPIC_V4 : V4;
      return null;
    }
    public static Target of(ZipFile vmod) throws IOException { byte[] md = read(vmod, "moduledata"); return md == null ? null : of(new String(md, StandardCharsets.UTF_8)); }
  }
  /** Epic v4 set-up names for UE codes that are not their prefix (the module names most set-ups by battle). */
  public static final Map<String, String> EPIC_SETUPS = new HashMap<>();
  static {
    for (int i = 1; i <= 12; i++) EPIC_SETUPS.put(String.format("EPIC%02d", i), String.format("EP6%02d", i));
    String[] epic = { "Eylau", "Heilsberg", "Friedland", "Medellin", "Dresden1", "Dresden2", "Toulouse", "Ligny", "QuatreBras", "Wavre" };
    for (int i = 0; i < epic.length; i++) EPIC_SETUPS.put("EPIC" + (13 + i), "Epic" + epic[i]);
    String[] gb = { "Austerlitz", "Vimeiro", "Eggmuhl", "Talavera", "Raab", "Bussaco", "Salamanca", "Mockern", "Orthez", "Toulouse" };
    for (int i = 0; i < gb.length; i++) EPIC_SETUPS.put(String.format("GB%02d", i + 1), "GB" + gb[i]);
    EPIC_SETUPS.put("GX01", "GBBorodino"); EPIC_SETUPS.put("GX02", "GBWaterloo");
  }

  public static final class Result {
    public String setup; public int actions, matched, pieces; public LogBuilder log; public CardTable cards; public final List<String> problems = new ArrayList<>();
    public String summary() {
      return String.format("%d UE actions -> %d log entries (%d moves, %d piece changes, %d markers placed, %d chat lines); %d of %d pieces matched; set-up %s",
          actions, log.size(), log.moves, log.changes, log.adds, log.chats, matched, pieces, setup);
    }
  }

  /** The default output name: Game_002.vlog → Game_002_v5.vlog. */
  public static Path outputFor(Path ueLog) { return outputFor(ueLog, Target.V5); }
  /** The output name for a target: Game_002.vlog → Game_002_v4.vlog. */
  public static Path outputFor(Path ueLog, Target t) { String n = ueLog.getFileName().toString(); return ueLog.resolveSibling((n.endsWith(".vlog") ? n.substring(0, n.length() - 5) : n) + t.suffix + ".vlog"); }


  /** The v5 module's set-up save for a scenario code (e.g. B001 → "B001 - Rolica1.vsav"), or null. */
  public static String setupName(ZipFile vmod, String code) {
    if (code == null || code.isEmpty()) return null;
    String s = setupNamed(vmod, code);
    return s == null && EPIC_SETUPS.containsKey(code) ? setupNamed(vmod, EPIC_SETUPS.get(code)) : s;
  }
  static String setupNamed(ZipFile vmod, String code) {
    List<String> found = new ArrayList<>();
    for (Enumeration<? extends ZipEntry> en = vmod.entries(); en.hasMoreElements(); ) {
      String n = en.nextElement().getName();
      if (n.contains("/") || !n.endsWith(".vsav")) continue;
      String stem = n.substring(0, n.length() - 5);
      if (stem.equalsIgnoreCase(code) || stem.toUpperCase(Locale.ROOT).matches(Pattern.quote(code.toUpperCase(Locale.ROOT)) + "[ _-].*")) found.add(n);
    }
    Collections.sort(found);
    return found.isEmpty() ? null : found.get(0);
  }

  /** A legacy set-up's game text seated by the export rule for that module (its roster read from its buildFile). */
  public static String seated(String setupText, String buildFile, Target t, List<Seats.Seat> taken) {
    List<String> sides = Seats.sides(buildFile);
    if (sides.isEmpty()) throw new IllegalArgumentException("the " + t.label + " module has no player roster");
    return noClocks(Seats.apply(setupText, legacySeats(taken == null ? Collections.emptyList() : taken, t), sides));
  }

  /** No game clocks in an exported log (Mark, 28 Dec 2026: "There is no point in displaying time in v4/v5 vlog"): the
   *  set-up's Game Clocks are turned off (gClocksOn false) and the Chess Clock window hidden, so the log shows no times,
   *  and nor does a game played on from it unless its players turn the clocks on. */
  public static String noClocks(String setupText) {
    return setupText.replace("GlobalProperty\t;gClocksOn;true;", "GlobalProperty\t;gClocksOn;false;")
        .replace("GlobalProperty\t;gClocksOff;false;", "GlobalProperty\t;gClocksOff;true;")
        .replaceAll("(^|\u001b)CLOCKCONTROL\ttrue\t", "$1CLOCKCONTROL\tfalse\t");
  }

  /** The UE game's seats under the legacy module's side names; seats it has no side for (observers, the Prussian
   *  Commander, a 4-player game's Corps Commander) are left out. */
  public static List<Seats.Seat> legacySeats(List<Seats.Seat> ue, Target t) {
    List<Seats.Seat> out = new ArrayList<>();
    for (Seats.Seat s : ue) { String side = legacySide(s.side, t); if (side != null) out.add(new Seats.Seat(s.id, s.name, side)); }
    return out;
  }
  /** UE's roster side (French, Allies, Solo, "French Left Corps Commander"…) as the legacy module names it, or null:
   *  v4 and v5 have Allies, French and Solitaire; Epic v4 also Left, Center and Right for each. */
  public static String legacySide(String ue, Target t) {
    String s = ue == null ? "" : ue.trim();
    if (s.equalsIgnoreCase("French")) return "French";
    if (s.equalsIgnoreCase("Allies")) return "Allies";
    if (s.equalsIgnoreCase("Solo")) return "Solitaire";
    Matcher m = Pattern.compile("(?i)(French|Allies) (Left|Centre|Center|Right) Corps Commander").matcher(s);
    if (t == Target.EPIC_V4 && m.matches()) {
      String wing = m.group(2).toLowerCase(Locale.ROOT);
      return (m.group(1).equalsIgnoreCase("French") ? "French" : "Allies") + " " + (wing.startsWith("cent") ? "Center" : wing.equals("left") ? "Left" : "Right");
    }
    return null;
  }

  static byte[] read(ZipFile z, String name) throws IOException { ZipEntry e = z.getEntry(name); if (e == null) return null; try (InputStream in = z.getInputStream(e)) { return in.readAllBytes(); } }

  /** history: the UE game's actions (the first starts the game); sc: its scenario; module: the player's CCN v5, v4 or
   *  Epic v4 .vmod (which one: its moduledata). */
  public static Result export(List<String> history, Scenario sc, Path module, OutputStream out) throws IOException { return export(history, sc, module, out, Collections.emptyList()); }

  /** As above, seated by the export rule (cc-ue-core Seats; Mark, 2 Dec 2026): every side of the legacy module locked
   *  with its own random id; taken, the UE game's seats (name, UE side), names the players' sides; observers go. */
  public static Result export(List<String> history, Scenario sc, Path module, OutputStream out, List<Seats.Seat> taken) throws IOException {
    try (ZipFile vmod = new ZipFile(module.toFile())) {
      Target t = Target.of(vmod); if (t == null) t = Target.V5;
      String setup = setupName(vmod, sc.code);
      if (setup == null) throw new IOException("the " + t.label + " module has no set-up for " + sc.code + " " + sc.name);
      byte[] build = read(vmod, "buildFile.xml"); if (build == null) build = read(vmod, "buildFile");
      byte[] md = read(vmod, "moduledata");
      String buildText = new String(build, StandardCharsets.UTF_8);
      String setupText = seated(SavedGame.text(read(vmod, setup)), buildText, t, taken);
      Result r = export(t, history, sc, setupText, buildText, new String(md, StandardCharsets.UTF_8), out);
      r.setup = setup; return r;
    }
  }

  static final class V5 { final LegacyPiece p; String nation, color = "#000000"; boolean leader; V5(LegacyPiece p) { this.p = p; } }

  public static Result export(List<String> history, Scenario sc, String setupText, String buildFile, String moduledata, OutputStream out) throws IOException {
    Target t = Target.of(moduledata); return export(t == null ? Target.V5 : t, history, sc, setupText, buildFile, moduledata, out);
  }

  public static Result export(Target tgtMod, List<String> history, Scenario sc, String setupText, String buildFile, String moduledata, OutputStream out) throws IOException {
    Result r = new Result(); r.actions = history.size(); ALIAS.get().clear();
    List<String> flat = SavedGame.flat(setupText);
    List<LegacyPiece> all = LegacyPiece.all(flat);
    boolean epic = tgtMod == Target.EPIC_V4;

    // the board: army pieces, banner slots, terrain
    List<V5> army = new ArrayList<>(); List<int[]> topSlots = new ArrayList<>(), bottomSlots = new ArrayList<>(); Map<String, String[]> terrain = new HashMap<>();
    List<LegacyPiece> ground = new ArrayList<>();
    for (LegacyPiece p : all) {
      if (!MAIN.equals(p.map) || p.x == Integer.MIN_VALUE) continue;
      if (p.name.equals("Allies VB Slot") || p.name.equals("French VB Slot")) { (p.y < 300 ? topSlots : bottomSlots).add(new int[] { p.x, p.y }); continue; }
      String tn = p.name.startsWith("River") ? "River" : p.name;
      if (Arrays.asList("Hill", "Forest", "Town", "River", "Marsh").contains(tn)) { ground.add(p); continue; }
      for (String n : new String[] { "French", "British", "Portuguese", "Spanish", "Russian", "Austrian", "Prussian", "Swedish", "Bavarian", "Saxon", "Polish", "Wurttemberg", "Neapolitan", "Dutch", "Brunswick", "Hanoverian", "Italian", "Ottoman", "Mamluk", "American", "Danish", "Westphalian", "Baden", "Hessian" })
        if (p.name.startsWith(n + " ") && !p.name.contains(" Icon") && !p.name.endsWith(" Slot") && !p.name.endsWith(" VP") && !p.name.contains("Victory Banner")) {   // markers, not army pieces
          V5 v = new V5(p); v.nation = n; v.leader = p.name.endsWith(" Leader") || p.trait("PROP;LeaderName") != null || p.name.contains("Leader");
          String c = p.trait("mark;htmlColor"); if (c != null && c.startsWith("#")) v.color = c; army.add(v); break;
        }
    }
    topSlots.sort(Comparator.comparingInt(s -> s[0])); bottomSlots.sort(Comparator.comparingInt(s -> s[0]));

    // the UE game at its start, and its pieces matched to the legacy counters by hex (and nation)
    Game g = new Game(sc, new Random(0));
    g.applyRecorded(Action.decode(history.get(0)));
    final OffsetGrid GRID = epic ? fit(army, g) : V5Export.GRID;
    for (LegacyPiece p : ground) {
      int[] h = GRID.hex(p.x, p.y); String tn = p.name.startsWith("River") ? "River" : p.name;
      Matcher m = Pattern.compile("#[0-9a-fA-F]{6}").matcher(p.type); terrain.put(h[0] + "," + h[1], new String[] { tn, m.find() ? m.group() : "#8ca751" });
    }
    Map<Integer, V5> match = new HashMap<>(); Set<V5> used = new HashSet<>();
    for (Piece p : g.pieces()) {
      if (p.gone || p.hex == null) continue;
      V5 best = null;
      for (V5 v : army) {
        if (used.contains(v) || v.leader != p.isLeader()) continue;
        int[] h = GRID.hex(v.p.x, v.p.y); if (h[0] != p.hex.c || h[1] != p.hex.r) continue;
        if (!p.label().toLowerCase(Locale.ROOT).contains(v.nation.toLowerCase(Locale.ROOT))) { if (best == null) best = v; continue; }
        best = v; break;
      }
      if (best == null) { r.problems.add("no " + tgtMod.label + " piece for " + p.label() + " at " + p.hex); continue; }
      used.add(best); match.put(p.id, best);
    }
    r.pieces = g.pieces().size();

    Side cpu = null; String level = "";
    for (String o : Action.decode(history.get(0)).args) if (o.startsWith("AI:")) { String[] f = o.split(":"); cpu = Side.valueOf(f[1]); level = f[2].charAt(0) + f[2].substring(1).toLowerCase(Locale.ROOT); }
    SavedGame.LogWriter writer = new SavedGame.LogWriter(out, setupText, moduledata, "3.8.0");   // written as it goes
    LogBuilder lb = new LogBuilder(System.currentTimeMillis() * 10, writer); r.log = lb;
    Reports fmt = new Reports(g, cpu, match, terrain); fmt.epic = epic;
    lb.chat("CCN UE game, exported for the " + tgtMod.label + " module: " + sc.code + " " + sc.name + "." + (cpu == null ? "" : " " + g.sideName(cpu.other()) + ": the player; " + g.sideName(cpu) + ": the computer (" + level + ")."));

    // cards
    String storage = epic ? "Command Deck" : g.deckName().equals("GMT75") ? "CommandCardsNew" : g.deckName().equals("GMT90") ? "CommandCardsNew90" : "CommandCardsOld";
    List<String> ids = epic ? null : LegacyPiece.deck(flat, storage), preset = LegacyPiece.deck(flat, "Draw Deck");
    if (epic) { preset = new ArrayList<>(); for (LegacyPiece p : all) if ("Epic Command Cards".equals(p.map) && p.x == 100 && p.y == 400) preset.add(p.id); }   // the Command Deck (older set-ups name its deck differently)
    boolean usePreset = (ids == null || ids.isEmpty()) && preset != null && !preset.isEmpty();   // some set-ups come with the deck already drawn up
    CardTable cards = null;
    if ((ids == null || ids.isEmpty()) && !usePreset) r.problems.add("no cards in " + storage + " or the Draw Deck of the set-up: cards are in the report lines only");
    else {
      Map<String, LegacyPiece> byId = new HashMap<>(); for (LegacyPiece p : all) byId.put(p.id, p);
      List<LegacyPiece> deck = new ArrayList<>(); for (String id : usePreset ? preset : ids) if (byId.containsKey(id)) deck.add(byId.get(id));
      Set<String> have = new HashSet<>(); for (LegacyPiece p : deck) have.add(CardTable.norm(p.name));
      for (Card c : Card.values()) {   // v4's base deck: "Attack Left" and "Attack Right", without "Flank"
        String shortName = c.title.endsWith(" Flank") ? c.title.substring(0, c.title.length() - 6) : null;
        if (shortName != null && !have.contains(CardTable.norm(c.title)) && have.contains(CardTable.norm(shortName))) ALIAS.get().put(c.title, shortName);
      }
      String topV5 = fmt.v5Side(Side.TOP), botV5 = fmt.v5Side(Side.BOTTOM);
      Map<String, CardTable.Place> hands = new LinkedHashMap<>(), played = new LinkedHashMap<>();
      hands.put("TOP", new CardTable.Place(topV5 + " Hand", 84, 116)); hands.put("BOTTOM", new CardTable.Place(botV5 + " Hand", 84, 116));
      CardTable.Place topPlay = epic ? epicPlaySpot(buildFile, setupText, topV5) : playSpot(topV5), botPlay = epic ? epicPlaySpot(buildFile, setupText, botV5) : playSpot(botV5);
      played.put("TOP", topPlay); played.put("BOTTOM", botPlay);
      if (epic) for (String f : new String[] { "L", "C", "R" }) {   // the Corps Commanders' hands (each side's own Left, Center, Right)
        String sec = f.equals("L") ? "Left" : f.equals("C") ? "Center" : "Right";
        hands.put("TOP:" + f, new CardTable.Place(topV5 + " " + sec + " Corps Cmdr", 84, 116)); played.put("TOP:" + f, topPlay);
        hands.put("BOTTOM:" + f, new CardTable.Place(botV5 + " " + sec + " Corps Cmdr", 84, 116)); played.put("BOTTOM:" + f, botPlay);
      }
      cards = epic ? new CardTable(new ArrayList<>(), new CardTable.Place("HiddenDeckStorage", 100, 400), new CardTable.Place("Epic Command Cards", 100, 400), new CardTable.Place("Epic Command Cards", 310, 400), hands, played)
          : new CardTable(usePreset ? new ArrayList<>() : deck, new CardTable.Place("HiddenDeckStorage", 90, 140), new CardTable.Place(MAIN, 1800, 433), new CardTable.Place(MAIN, 1285, 433), hands, played);
      if (usePreset) { cards.preset(deck); lb.chat("Command cards: the set-up's " + (epic ? "Command Deck" : "Draw Deck") + " (" + deck.size() + " cards), dealt as in the UE game (" + (g.deckName().equals("BASE") ? "base game" : g.deckName()) + " deck)."); }
      else { lb.chat("Command cards: the " + (g.deckName().equals("BASE") ? "base game" : g.deckName()) + " deck, initialised into the Draw Deck as the panel does, and dealt."); cards.initialise(lb); }
    }
    r.cards = cards;
    int logSeen = 0;
    for (String l : g.log()) { for (String c : fmt.line(l, null)) lb.chatHtml(c); logSeen++; }
    if (cards != null) cards.sync(lb, hands(g, epic), names(g.discardPile()));

    String[] attacker = Palette.slot(buildFile, "Attacker"), target = Palette.slot(buildFile, "Target");
    Map<Integer, Hex> at = new HashMap<>(); Map<Integer, Integer> blocks = new HashMap<>(); Map<Integer, Boolean> gone = new HashMap<>(), marked = new HashMap<>(), battled = new HashMap<>();
    for (Piece p : g.pieces()) { at.put(p.id, p.hex); blocks.put(p.id, p.blocks); gone.put(p.id, p.gone); marked.put(p.id, false); battled.put(p.id, false); }
    int topUsed = 0, bottomUsed = 0; List<String> markers = new ArrayList<>(); Piece lastAttacker = null;
    for (int i = 1; i < history.size(); i++) {
      Action act = Action.decode(history.get(i));
      Combat cb = null;
      if (act.type == Action.Type.ATTACK || act.type == Action.Type.BONUS_ATTACK) {
        Piece atk = act.type == Action.Type.ATTACK ? g.piece(Integer.parseInt(act.args.get(0))) : lastAttacker;
        Hex th = Board.parse(act.args.get(act.type == Action.Type.ATTACK ? 1 : 0));
        Piece tgt = g.unitAt(th) != null ? g.unitAt(th) : g.leaderAt(th);
        if (atk != null && tgt != null && atk.hex != null) {
          lastAttacker = atk; for (String m : markers) lb.remove(m); markers.clear();
          int[] ap = GRID.pixel(atk.hex.c, atk.hex.r), tp = GRID.pixel(th.c, th.r);
          if (attacker != null) markers.add(lb.add(attacker[0], attacker[1], MAIN, ap[0], ap[1]));
          if (target != null) markers.add(lb.add(target[0], target[1], MAIN, tp[0], tp[1]));
          cb = new Combat(atk, tgt, atk.blocks, tgt.blocks, atk.hex, th);
        }
      }
      if (cb == null) cb = fmt.combat;
      int turnBefore = g.turnNumber();
      g.applyRecorded(act);
      if (act.type == Action.Type.ATTACK || act.type == Action.Type.BONUS_ATTACK) fmt.combat = cb;
      List<String> lines = g.log();
      for (; logSeen < lines.size(); logSeen++) for (String c : fmt.line(lines.get(logSeen), cb)) lb.chatHtml(c);
      boolean newTurn = g.turnNumber() != turnBefore;
      if (newTurn) { for (String m : markers) lb.remove(m); markers.clear(); fmt.combat = null; lastAttacker = null; }
      for (Piece p : g.pieces()) {
        V5 v = match.get(p.id);
        if (v == null && !p.gone && p.hex != null && (v = arrival(p, army, used, GRID)) != null) { used.add(v); match.put(p.id, v); }   // a reinforcement: a counter waiting off the board
        if (v == null) continue;
        LegacyPiece lp = v.p; int fx = lp.x, fy = lp.y;
        if (p.gone && !gone.getOrDefault(p.id, false)) {   // eliminated: to the scoring side's Victory Banner track (v5's claimVB)
          Side scorer = p.side.other();
          List<int[]> slots = scorer == Side.TOP ? topSlots : bottomSlots; int k = scorer == Side.TOP ? topUsed++ : bottomUsed++;
          int[] dest = slots.isEmpty() ? new int[] { lp.x, lp.y } : k < slots.size() ? slots.get(k) : new int[] { slots.get(slots.size() - 1)[0] + 87 * (k - slots.size() + 1), slots.get(slots.size() - 1)[1] };
          lb.move(lp, MAIN, dest[0], dest[1]);
          lb.change(lp, Traits.trailReset(lp.type, lp.state, "Map0", lp.x, lp.y, true));
        } else if (!p.gone && p.hex != null && !p.hex.equals(at.get(p.id))) {
          int[] to = GRID.pixel(p.hex.c, p.hex.r);
          lb.move(lp, MAIN, to[0], to[1]);
          lb.change(lp, Traits.trailAdd(lp.type, lp.state, "Map0", fx, fy, to[0], to[1]));
        }
        if (!p.gone && !p.isLeader() && !Integer.valueOf(p.blocks).equals(blocks.get(p.id))) lb.change(lp, Traits.set(lp.type, lp.state, "PROP;Strength;", String.valueOf(p.blocks)));
        boolean mk = !p.gone && (p.ordered || p.moved > 0), bt = !p.gone && !p.isLeader() && p.battled;
        if (mk != marked.getOrDefault(p.id, false)) lb.change(lp, Traits.set(lp.type, lp.state, "markmoved;", String.valueOf(mk)));
        if (bt != battled.getOrDefault(p.id, false)) lb.change(lp, Traits.set(lp.type, lp.state, "PROP;MarkerLevel;", bt ? "1" : "0"));
        at.put(p.id, p.hex); blocks.put(p.id, p.blocks); gone.put(p.id, p.gone); marked.put(p.id, mk); battled.put(p.id, bt);
      }
      if (newTurn) for (V5 v : match.values()) lb.change(v.p, Traits.trailReset(v.p.type, v.p.state, "Map0", v.p.x, v.p.y, false));
      if (cards != null) {
        for (String[] d : cards.sync(lb, hands(g, epic), names(g.discardPile()))) lb.chatHtml("* <b>" + LogBuilder.esc(fmt.player(Side.valueOf(d[0].replaceAll(":.*", "")))) + "</b> discards " + LogBuilder.esc(d[1]));
        for (String m : cards.missing) r.problems.add("action " + i + ": no " + tgtMod.label + " card for " + m);
        cards.missing.clear();
      }
    }
    for (String m : markers) lb.remove(m);
    r.matched = match.size();
    for (V5 v : army) if (!used.contains(v)) r.problems.add(tgtMod.label + " piece not in the UE game: " + v.p.name + " at " + Arrays.toString(GRID.hex(v.p.x, v.p.y)));
    lb.chat("End of the exported game: " + (g.winner() == null ? "no winner" : g.sideName(g.winner()) + " won") + ", banners " + g.sideName(Side.TOP) + " " + g.banners(Side.TOP) + ", " + g.sideName(Side.BOTTOM) + " " + g.banners(Side.BOTTOM) + ".");
    writer.close();
    return r;
  }

  /** The counter for a UE piece that came onto the board during the game: an unused one of its kind (leader or unit) and
   *  nation, the nearest to where it arrived. */
  static V5 arrival(Piece p, List<V5> army, Set<V5> used, OffsetGrid grid) {
    int[] to = grid.pixel(p.hex.c, p.hex.r); V5 best = null; boolean bestNation = false; long bestD = Long.MAX_VALUE;
    String label = p.label().toLowerCase(Locale.ROOT);
    for (V5 v : army) {
      if (used.contains(v) || v.leader != p.isLeader()) continue;
      boolean nation = label.contains(v.nation.toLowerCase(Locale.ROOT)) || v.nation.equalsIgnoreCase(String.valueOf(p.nation));
      long d = (long) (v.p.x - to[0]) * (v.p.x - to[0]) + (long) (v.p.y - to[1]) * (v.p.y - to[1]);
      if (best == null || (nation && !bestNation) || (nation == bestNation && d < bestD)) { best = v; bestNation = nation; bestD = d; }
    }
    return best != null && bestNation ? best : null;
  }
  static CardTable.Place playSpot(String v5Side) { return v5Side.equals("Allies") ? new CardTable.Place(MAIN, 596, 284) : new CardTable.Place(MAIN, 596, 585); }
  /** The legacy deck's names for UE cards it names differently (this export's, on its own thread). */
  static final ThreadLocal<Map<String, String>> ALIAS = ThreadLocal.withInitial(HashMap::new);
  static List<String> names(Collection<Card> cs) { List<String> l = new ArrayList<>(); for (Card c : cs) l.add(ALIAS.get().getOrDefault(c.title, c.title)); return l; }
  static Map<String, List<String>> hands(Game g, boolean epic) {
    Map<String, List<String>> m = new LinkedHashMap<>(); m.put("TOP", names(g.hand(Side.TOP))); m.put("BOTTOM", names(g.hand(Side.BOTTOM)));
    if (epic) for (Side s : Side.values()) for (String f : new String[] { "L", "C", "R" }) m.put(s + ":" + f, names(g.corpsHand(s, f)));
    return m;
  }

  /** The Epic v4 board's grid, fitted to the set-up: its rows and columns are 75.8 and 87.5 pixels apart (the Epic and
   *  Grand Battle boards alike), and the first row's place is the one that puts the most counters on the UE pieces' hexes. */
  static OffsetGrid fit(List<V5> army, Game g) {
    Set<String> occupied = new HashSet<>(); for (Piece p : g.pieces()) if (!p.gone && p.hex != null) occupied.add(p.hex.c + "," + p.hex.r);
    OffsetGrid best = null; int bestScore = -1;
    for (int odd = 0; odd < 2; odd++)
      for (double x0 = 40; x0 <= 200; x0 += 0.5)
        for (double y0 = 90; y0 <= 180; y0 += 0.5) {
          OffsetGrid gr = new OffsetGrid(x0, x0 + (odd == 0 ? 43.75 : -43.75), 87.5, y0, 75.8);
          int score = 0; for (V5 v : army) { int[] h = gr.hex(v.p.x, v.p.y); if (occupied.contains(h[0] + "," + h[1])) score++; }
          if (score > bestScore) { bestScore = score; best = gr; }
        }
    return best;
  }
  /** Where a side's played cards go on the Epic v4 board: its Center play spot (a region of the set-up's board). */
  static CardTable.Place epicPlaySpot(String buildFile, String setupText, String side) {
    int i = buildFile.indexOf("mapName=\"" + MAIN + "\""), e = i < 0 ? -1 : buildFile.indexOf("</VASSAL.build.module.Map>", i);
    if (e > 0) {
      String m = buildFile.substring(i, e);
      Matcher b = Pattern.compile("<VASSAL\\.build\\.module\\.map\\.boardPicker\\.Board [^>]*name=\"([^\"]*)\"").matcher(m);
      List<int[]> at = new ArrayList<>(); List<String> names = new ArrayList<>();
      while (b.find()) { names.add(b.group(1)); at.add(new int[] { b.start() }); }
      for (int k = 0; k < names.size(); k++) {
        if (!setupText.contains(names.get(k))) continue;
        String body = m.substring(at.get(k)[0], k + 1 < names.size() ? at.get(k + 1)[0] : m.length());
        Matcher rg = Pattern.compile("<VASSAL\\.build\\.module\\.map\\.boardPicker\\.board\\.Region [^>]*").matcher(body);
        while (rg.find()) {
          String tag = rg.group();
          if (!tag.contains("name=\"" + side + " Center\"")) continue;
          Matcher x = Pattern.compile("originx=\"(-?\\d+)\"").matcher(tag), y = Pattern.compile("originy=\"(-?\\d+)\"").matcher(tag);
          if (x.find() && y.find()) return new CardTable.Place(MAIN, Integer.parseInt(x.group(1)), Integer.parseInt(y.group(1)));
        }
      }
    }
    return side.equals("Allies") ? new CardTable.Place(MAIN, 811, 33) : new CardTable.Place(MAIN, 718, 994);   // the Epic board's
  }

  static final class Combat {
    final Piece atk, tgt; final int atkBlocks, tgtBlocks; final Hex atkHex, tgtHex;
    Combat(Piece a, Piece t, int ab, int tb, Hex ah, Hex th) { atk = a; tgt = t; atkBlocks = ab; tgtBlocks = tb; atkHex = ah; tgtHex = th; }
  }

  /** UE log lines in the v5 module's report formats where v5 has one; other lines as plain report lines. */
  static final class Reports {
    final Game g; final Side cpu; final Map<Integer, V5> match; final Map<String, String[]> terrain;
    final Map<Side, Integer> turns = new EnumMap<>(Side.class); Side lastTurn; Combat combat; boolean pendingMelee, epic;
    Reports(Game g, Side cpu, Map<Integer, V5> match, Map<String, String[]> terrain) { this.g = g; this.cpu = cpu; this.match = match; this.terrain = terrain; }

    Side sideNamed(String n) { for (Side s : Side.values()) if (g.sideName(s).equalsIgnoreCase(n)) return s; return null; }
    String v5Side(Side s) { return "French".equals(g.sideName(s)) ? "French" : "Allies"; }
    String player(Side s) { return g.sideName(s) + (s == cpu ? " (computer)" : ""); }
    String unit(Piece p, int blocks) {
      V5 v = match.get(p.id); String name = v == null ? p.label() : v.p.name, color = v == null ? "#000000" : v.color;
      return "<span style=color:" + color + ";><b>" + LogBuilder.esc(name) + (p.isLeader() ? "" : "[" + blocks + "]") + "</b></span>";
    }
    String ground(Hex h) { String[] t = terrain.getOrDefault(h.c + "," + h.r, new String[] { "Clear terrain", "#8ca751" }); return "<font color=" + t[1] + ">" + t[0] + "</font>"; }
    String mayAttack(Combat c, Integer dice) {
      return "* <img src=\"marker_attacker_CCN25x25.png\" width=\"22\" height=\"22\">" + unit(c.atk, c.atkBlocks) + " on <b>" + ground(c.atkHex) + "</b> <i>may attack </i><img src=\"marker_target25x25.png\" width=\"22\" height=\"22\">"
          + unit(c.tgt, c.tgtBlocks) + " on <b>" + ground(c.tgtHex) + (dice == null ? "" : " (" + dice + "d)") + "</b> *";
    }
    static String die(String face) {
      switch (face.trim().toLowerCase(Locale.ROOT)) { case "inf": return "INF"; case "cav": return "CAV"; case "art": return "ART"; case "flag": return "FLG"; case "sabre": case "saber": return "XSW"; default: return null; }
    }
    static final Map<String, String> IMG = Map.of("INF", "inf.png", "CAV", "cav.png", "ART", "art.png", "FLG", "flg.png", "XSW", "csb.png");
    /** v5's dice report: the dice images, then "[ name rolls N dice: ARTx1  CAVx1  INFx2  FLGx1  XSWx1 ]". */
    static String roll(String who, String faces) {
      List<String> fs = new ArrayList<>(); for (String f : faces.split(",")) { String d = die(f); if (d != null) fs.add(d); }
      StringBuilder s = new StringBuilder("* "); for (String f : fs) s.append("<img src=").append(IMG.get(f)).append(" width=30 height=30>");
      s.append(" [ <b>").append(LogBuilder.esc(who)).append("</b> rolls ").append(fs.size()).append(fs.size() == 1 ? " die:" : " dice:");
      Map<String, Integer> n = new LinkedHashMap<>(); for (String k : new String[] { "ART", "CAV", "INF", "FLG", "XSW" }) n.put(k, 0); for (String f : fs) n.merge(f, 1, Integer::sum);
      if (n.get("ART") > 0) s.append(" ARTx").append(n.get("ART"));
      for (String k : new String[] { "CAV", "INF", "FLG", "XSW" }) if (n.get(k) > 0) s.append("  ").append(k).append("x").append(n.get(k));
      return s.append(" ] *").toString();
    }
    static String hits(int h) { return h == 0 ? "* <b><font color=green>*** No Hits ***" : "* <b><font color=red>*** " + h + (h == 1 ? " Hit" : " Hits") + " ***"; }

    static final String ARROW = "\\s+\\S+\\s+";   // the UE log's arrow between the dice and the result
    static final Pattern FIRE = Pattern.compile("^(.+?) fires at (.+?) with (\\d+) dic?e(?: \\([^)]*\\))?: (.+?)" + ARROW + "(\\d+) hits?, (\\d+) flags?\\.$");
    static final Pattern MELEE = Pattern.compile("^(.+?) (?:attacks|makes a Bonus Attack on) (.+?) in melee\\.$");
    static final Pattern ROLLS = Pattern.compile("^(.+?) rolls (\\d+) dic?e(?: \\([^)]*\\))?: (.+?)" + ARROW + "(\\d+) hits?, (\\d+) flags?\\.$");
    static final Pattern BACK = Pattern.compile("^(.+?) battles (back|first) with (\\d+) dic?e(?: \\([^)]*\\))?: (.+?)" + ARROW + "(\\d+) hits?, (\\d+) flags?\\.$");
    static final Pattern LOSES = Pattern.compile("^(.+?) loses (\\d+) blocks?(?: \\((\\d+) left\\))?\\.$");
    static final Pattern PLAYS = Pattern.compile("^(\\w+) plays (.+?)\\.$");
    static final Pattern TURN = Pattern.compile("^\\W*\\s*(\\w+) turn (\\d+)\\s*\\W*$");
    static final Pattern LEADER = Pattern.compile("^(.+?) (?:survives|does not survive|is killed|falls)(.*?)\\(([A-Za-z, ]+)\\)\\.$");

    List<String> line(String l, Combat c) {
      List<String> r = new ArrayList<>(); Matcher m;
      if ((m = TURN.matcher(l)).matches() && sideNamed(m.group(1)) != null) {
        Side s = sideNamed(m.group(1));
        if (lastTurn != null) r.add("* <img src=icn_hourglass.png width=22 height=22> <b>" + LogBuilder.esc(player(lastTurn)) + "</b> ends turn *");
        int n = turns.merge(s, 1, Integer::sum); lastTurn = s;
        r.add(v5Side(s).equals("French") ? "* <img src=\"Napoleon by David size60.jpg\" width=19.8 height=22> <span style=font-size:1.5em;color:#004b91><b>*** French Turn " + n + " ***"
            : "* <img src=\"Wellington by Goya size60.jpg\" width=19.8 height=22> <span style=font-size:1.5em;color:#d20001><b><i>*** Allies Turn " + n + " ***");
        return r;
      }
      if ((m = PLAYS.matcher(l)).matches() && sideNamed(m.group(1)) != null) {
        Side s = sideNamed(m.group(1)); String back = g.deckName().equals("BASE") && !epic ? "Card_Back70.jpg" : "marsh_back90.png";   // Epic v4 has no Card_Back70
        r.add("* <img src=" + back + " height=22> <b>" + LogBuilder.esc(player(s)) + "</b> plays <b>" + LogBuilder.esc(m.group(2)) + "</b> from <font color=" + (v5Side(s).equals("French") ? "#004b91" : "#d20001") + "><b>" + v5Side(s) + " Hand</b></font>");
        return r;
      }
      if (c != null && (m = FIRE.matcher(l)).matches()) {
        r.add(mayAttack(c, Integer.parseInt(m.group(3)))); r.add(roll(player(c.atk.side), m.group(4))); r.add(hits(Integer.parseInt(m.group(5)))); r.add(plain(l)); return r;
      }
      if (c != null && MELEE.matcher(l).matches()) { pendingMelee = true; r.add(plain(l)); return r; }
      if (c != null && (m = ROLLS.matcher(l)).matches()) {
        if (pendingMelee) { r.add(mayAttack(c, Integer.parseInt(m.group(2)))); pendingMelee = false; }
        r.add(roll(player(c.atk.side), m.group(3))); r.add(hits(Integer.parseInt(m.group(4)))); r.add(plain(l)); return r;
      }
      if (c != null && (m = BACK.matcher(l)).matches()) {
        if (m.group(2).equals("back")) r.add("* <img src=\"marker_target25x25.png\" width=\"22\" height=\"22\">" + unit(c.tgt, c.tgt.gone ? 0 : c.tgt.blocks) + " may battle back <b>(" + m.group(3) + "d)</b> *");
        r.add(roll(player(c.tgt.side), m.group(4))); r.add(hits(Integer.parseInt(m.group(5)))); r.add(plain(l)); return r;
      }
      if ((m = LOSES.matcher(l)).matches() && c != null) {
        Piece p = l.startsWith(c.tgt.label()) ? c.tgt : l.startsWith(c.atk.label()) ? c.atk : null;
        if (p != null) {
          int h = Integer.parseInt(m.group(2)), left = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
          r.add("* <img src=icn_unit_block_lost.png width=22 height=22> <b>" + LogBuilder.esc(player(p.side.other())) + "</b> applies <b>" + h + (h == 1 ? " hit" : " hits") + "</b> to " + unit(p, left) + " *");
          return r;
        }
      }
      if (c != null && (m = LEADER.matcher(l)).matches()) {
        Side roller = c.tgt.side.other(); r.add(roll(player(roller), m.group(3))); r.add(plain(l)); return r;
      }
      r.add(plain(l)); return r;
    }
    static String plain(String l) { return "* " + LogBuilder.esc(l); }
  }
}

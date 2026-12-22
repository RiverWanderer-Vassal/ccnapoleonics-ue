// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.legacy;

import ccnue.engine.Board;
import ccnue.engine.Board.Hex;
import ccnue.engine.Types.Face;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A classic CCN log (v4.2.9 to v4.2.11, the module v4 players use) read step by step, for the turn reader of the live v4
 * bridge (Mark, 6 Dec 2026: "UE able to bridge to v4"; phase 1, read offline first). What the v4 player did is read from
 * what the module logged: the chat lines it writes for each act (a card played, an attack and its target, a roll, flags
 * ignored, hits applied, the turn ended), where each unit stands and how strong it is after every step, the Attacker and
 * Target counters as they are put down, and every card that leaves a deck or comes to a hand. {@link V4Replay} plays
 * this as a UE game, judging end results only.
 * <p>Nothing here plays the game: it is the log's record, in order. (Possibly core: the step-by-step reading is the same
 * for every C&amp;C v4 module; cc-ue-core docs/seeding.md.)
 */
public final class V4Turns {
  public static final String MAIN = "Main Map";

  /** A unit or Leader of the log: its v4 id, side ("French"/"Allies"), type code, and where it was after each step. */
  public static final class Unit {
    public final String id, side, code, army, name; public final boolean leader;
    /** [step, hex c (0 off the battlefield), hex r, strength, square (0/1)], a row each time any of them changed. */
    public final List<int[]> track = new ArrayList<>();
    Unit(String id, CcnLegacy.Old o) { this.id = id; side = o.side; code = o.code; army = o.army; name = o.name; leader = o.leader; }
    /** Where it was once step s had been played ({c, r, strength, square}; c = 0 off the battlefield). */
    public int[] at(int s) { int[] r = null; for (int[] t : track) { if (t[0] > s) break; r = t; } return r == null ? null : new int[] { r[1], r[2], r[3], r[4] }; }
    public Hex hexAt(int s) { int[] a = at(s); return a == null || a[0] == 0 ? null : Board.hex(a[0], a[1]); }
    /** The first hex it stood on, by step s (null if it was never on the battlefield by then). */
    public Hex firstHex(int s) { for (int[] t : track) { if (t[0] > s) break; if (t[1] != 0) return Board.hex(t[1], t[2]); } return null; }
    public int strengthAt(int s) { int[] a = at(s); return a == null ? 0 : a[2]; }
    /** Its square marker's number once step s had been played (0: not in square). */
    public int squareAt(int s) { int[] a = at(s); return a == null ? 0 : a[3]; }
    @Override public String toString() { return army + " " + (leader ? "Leader" + (name == null ? "" : " " + name) : code) + "#" + id; }
  }

  public enum Kind { TURN, PLAY, PLAY_COUNTER, ATTACK, TARGET, ADD_CA, ROLL, IGNORE, HITS, LEADER_CHECK, END, DISCARD, SQUARE, RETIRE, CARD_ROLL, CHAT }
  /** One logged act, read from the module's chat line. */
  public static final class Ev {
    public final Kind kind; public final int step; public final String text;
    public String side, player, what; public int n, strength; public boolean bonus;
    /** Epic v4: a card played from the Courier Rack, and where it was played (see place()), or a counter's section. */
    public boolean rack; public String place;
    public final List<Face> faces = new ArrayList<>();
    /** ATTACK / TARGET: the hex the counter was put on in the same step (null if none). */
    public Hex hex;
    /** For an attack: where the Target counter stood (a second attack on the same unit has no "targets" line). */
    public Hex targetHex;
    /** ATTACK / TARGET: its counter was put on the battlefield in the same step (else hex is where it was last put). */
    public boolean marked;
    Ev(Kind k, int step, String text) { kind = k; this.step = step; this.text = text; }
    @Override public String toString() { return step + " " + kind + (side == null ? "" : " " + side) + (what == null ? "" : " " + what) + (n != 0 ? " n" + n : "") + (faces.isEmpty() ? "" : " " + faces) + (hex == null ? "" : " @" + hex); }
  }
  /** A card that moved: where it came from and went (a draw leaves a deck, a play leaves a hand). */
  public static final class CardMove {
    public final int step; public final String name, cardType, fromMap, fromDeck, toMap, toDeck;
    CardMove(int step, String name, String type, String fm, String fd, String tm, String td) { this.step = step; this.name = name; cardType = type; fromMap = fm; fromDeck = fd; toMap = tm; toDeck = td; }
    public boolean fromDrawDeck() { return fromDeck != null && !fromDeck.contains("Discard") && (fromDeck.contains("Deck") || fromDeck.contains("Draw")); }
    public boolean toHand() { return handSide(toMap) != null; }
    public boolean fromHand() { return handSide(fromMap) != null; }
    @Override public String toString() { return step + " " + cardType + " " + name + ": " + fromMap + (fromDeck == null ? "" : "[" + fromDeck + "]") + " -> " + toMap + (toDeck == null ? "" : "[" + toDeck + "]"); }
  }

  /** The side whose Commander's hand a map is ("French Hand"; Epic v4 4.0.4 "French Hand (C-i-C)"), else null. */
  public static String handSide(String map) {
    if (map == null) return null;
    java.util.regex.Matcher m = HAND.matcher(map);
    return m.matches() ? m.group(1) : null;
  }
  static final Pattern HAND = Pattern.compile("^(French|Allies) Hand(?: \\(C-i-C\\))?$");

  public final VassalSave save;
  /** Epic v4 (its own board and its own chat lines: "(French C-i-C)", cards played to a section or from the Courier Rack). */
  public final boolean epic;
  final CcnLegacy.Grid grid;
  public final int steps;
  public final Map<String, Unit> units = new LinkedHashMap<>();
  public final List<Ev> events = new ArrayList<>();
  public final List<CardMove> cards = new ArrayList<>();
  /** The hands after each step that changed one: side "French"/"Allies" -> [step -> Command and Tactician card names]. */
  final Map<String, TreeMap<Integer, List<String>>> hands = new HashMap<>();
  /** Player name -> side, as the chat names them. */
  public final Map<String, String> players = new LinkedHashMap<>();

  private V4Turns(VassalSave s) { save = s; steps = s.stepCount(); epic = CcnLegacy.epic(s); grid = CcnLegacy.grid(s); }

  public static V4Turns read(File f) throws IOException {
    VassalSave s = VassalSave.read(f);
    V4Turns t = new V4Turns(s); t.walk(); return t;
  }
  /** The scenario identified from the log's opening position (before any step). */
  public static VassalSave opening(File f) throws IOException { return VassalSave.read(f); }


  /** Where the counters stand (a counter left where it was, for the same hex again, makes no move). */
  private Hex lastTarget, lastAttacker;
  /** Where the Attacker counter was put, by step. */
  public final TreeMap<Integer, Hex> attackerPut = new TreeMap<>();
  /** Where the Target counter was put, by step. */
  public final TreeMap<Integer, Hex> targetPut = new TreeMap<>();
  /** The hex the Attacker counter was last put on in steps from..to (null if it was not moved then). */
  public Hex attackerPutBetween(int from, int to) { Map.Entry<Integer, Hex> e = attackerPut.floorEntry(to); return e == null || e.getKey() < from ? null : e.getValue(); }
  /** Epic v4: March Move stars dropped on a unit (the star goes when it marks the unit): [step, c, r]. */
  public final List<int[]> marchMarks = new ArrayList<>();
  /** Epic v4: Tactician Card Markers put on a unit (the marker goes when it marks the unit): [step, c, r]. */
  public final List<int[]> tacMarks = new ArrayList<>();
  private void walk() {
    Map<String, int[]> tcMarkers = new HashMap<>();  // Tactician Card Marker id -> [c, r] (0, 0 off the grid)
    Map<String, int[]> stars = new HashMap<>();      // March Move marker id -> [c, r] (0, 0 off the grid)
    Map<String, String> tcState = new HashMap<>();   // unit id -> TCstateSetting (2: marked by a star or a Tactician card)
    List<int[]> tcNew = new ArrayList<>();           // units marked in this step: [c, r]
    Map<String, String> cardAt = new HashMap<>();   // id -> map|deck
    Map<String, int[]> marker = new HashMap<>();     // Attacker/Target id -> [c, r]
    Map<String, Hex> placed = new HashMap<>();       // "Attacker"/"Target" -> hex put on in this step
    // older Epic v4 logs (4.0.0 to 4.0.4) write one player's own acts with no name ("plays Fire and Hold to Screen Left
    // Section from Allies Hand", "[ rolls 3 dice: … ]", "ends turn..."): that player's side, from his first card play
    for (int i = 1; i <= steps && anonSide == null; i++) for (String c : save.chats(i - 1)) { Matcher m = ANON_PLAY.matcher(clean(c)); if (m.find()) { anonSide = m.group(1); break; } }
    for (int i = 0; i <= steps; i++) {
      if (i > 0) save.playTo(i);
      placed.clear(); tcNew.clear();
      for (VassalSave.Piece p : save.pieces.values()) {
        String bn = p.basicName();
        if ((bn.equals("Attacker") || bn.equals("Target")) && MAIN.equals(p.map)) {
          Hex h = grid.hexAt(p.x, p.y); int[] now = h == null ? new int[] { 0, 0 } : new int[] { h.c, h.r };
          int[] was = marker.put(p.id, now);
          if (h != null && (was == null || was[0] != now[0] || was[1] != now[1])) { placed.put(bn, h); if (bn.equals("Target")) { lastTarget = h; targetPut.put(i, h); } else { lastAttacker = h; attackerPut.put(i, h); } }
          continue;
        }
        if (bn.equals("Tactician Card Marker")) { Hex h = MAIN.equals(p.map) ? grid.hexAt(p.x, p.y) : null; tcMarkers.put(p.id, h == null ? new int[] { 0, 0 } : new int[] { h.c, h.r }); continue; }
        if (bn.equals("March Move marker")) { Hex h = MAIN.equals(p.map) ? grid.hexAt(p.x, p.y) : null; stars.put(p.id, h == null ? new int[] { 0, 0 } : new int[] { h.c, h.r }); continue; }
        String ct = p.prop("Cardtype");
        if (ct.equals("Command") || ct.equals("Tactician")) {
          String w = p.map + "|" + (p.deck == null ? "" : p.deck), o = cardAt.put(p.id, w);
          if (o == null || !o.equals(w)) cardTrack.computeIfAbsent(p.id, k -> new ArrayList<>()).add(new Object[] { i, w, ct.charAt(0) + ":" + bn });
          if (i > 0 && o != null && !o.equals(w)) {
            String[] a = o.split("\\|", -1), b = w.split("\\|", -1);
            cards.add(new CardMove(i, bn, ct, a[0], a[1].isEmpty() ? null : a[1], b[0], b[1].isEmpty() ? null : b[1]));
          }
          continue;
        }
        Unit u = units.get(p.id);
        if (u == null) { CcnLegacy.Old o = CcnLegacy.unit(p); if (o == null) continue; u = new Unit(p.id, o); units.put(p.id, u); }
        Hex h = MAIN.equals(p.map) ? grid.hexAt(p.x, p.y) : null;
        String tc = p.prop("TCstateSetting"), tcWas = tcState.put(p.id, tc);   // (the TCstate layer follows it)
        if (h != null && i > 0 && tcWas != null && !tc.equals(tcWas) && !tc.isEmpty() && !tc.equals("1")) tcNew.add(new int[] { h.c, h.r });
        int str = u.leader ? 1 : CcnLegacy.strength(p), sq = p.prop("SqMarker").matches("[1-9]\\d*") ? 1 : 0;
        int[] row = { i, h == null ? 0 : h.c, h == null ? 0 : h.r, str, sq };
        int[] last = u.track.isEmpty() ? null : u.track.get(u.track.size() - 1);
        if (last == null || last[1] != row[1] || last[2] != row[2] || last[3] != row[3] || last[4] != row[4]) u.track.add(row);
      }
      for (String id : new ArrayList<>(units.keySet())) if (!save.pieces.containsKey(id)) {   // deleted (a unit taken off)
        Unit u = units.get(id); int[] last = u.track.isEmpty() ? null : u.track.get(u.track.size() - 1);
        if (last != null && (last[1] != 0 || last[3] != 0)) u.track.add(new int[] { i, 0, 0, 0, 0 });
      }
      for (Iterator<Map.Entry<String, int[]>> it = tcMarkers.entrySet().iterator(); it.hasNext(); ) {
        Map.Entry<String, int[]> e = it.next(); if (save.pieces.containsKey(e.getKey())) continue;
        if (e.getValue()[0] != 0) tacMarks.add(new int[] { i, e.getValue()[0], e.getValue()[1] });
        it.remove();
      }
      int gone = 0;
      for (Iterator<Map.Entry<String, int[]>> it = stars.entrySet().iterator(); it.hasNext(); ) if (!save.pieces.containsKey(it.next().getKey())) { gone++; it.remove(); }
      // a star gone as a unit is marked (the star is dropped on the unit and deleted in one step): its March Move
      if (gone > 0) for (int k = 0; k < Math.min(gone, tcNew.size()); k++) marchMarks.add(new int[] { i, tcNew.get(k)[0], tcNew.get(k)[1] });
      banners(i);
      if (i > 0) for (String c : save.chats(i - 1)) chat(i, clean(c), placed);
      if (i == 0 || !cards.isEmpty() && cards.get(cards.size() - 1).step == i) snapshotHands(i);
    }
    // an attack whose Attacker marker stands on no unit of the name its line gives (Epic v4 4.0.4: "attacks from" a unit
    // clicked while the marker stays on the last one): the unit the line names, of that strength, nearest the hex the next Target marks
    for (int k = 0; k < events.size(); k++) {
      Ev e = events.get(k); if (e.kind != Kind.ATTACK || e.what == null || e.side == null) continue;
      if (e.hex != null) { boolean any = false; for (Unit u : units.values()) if (e.hex.equals(u.hexAt(e.step)) && (u.leader || attackerLike(e, u))) any = true; if (any) continue; }   // (or on another unit: the marker left where the last attack was)
      Hex tgt = null; for (int j = k + 1; j < events.size() && j <= k + 6 && tgt == null; j++) if (events.get(j).kind == Kind.TARGET) tgt = events.get(j).hex;
      Unit best = null; int bd = Integer.MAX_VALUE;
      for (Unit u : units.values()) {
        Hex h = u.hexAt(e.step); if (h == null || u.leader || !attackerLike(e, u)) continue;
        int d = tgt == null ? 0 : Board.distance(h, tgt); if (d < bd) { bd = d; best = u; }
      }
      if (best != null && tgt != null && bd <= 5) { e.hex = best.hexAt(e.step); e.marked = true; }
    }
    // a target marker likewise left beside the board or on another unit: the enemy unit of that strength nearest the attacker
    for (int k = 0; k < events.size(); k++) {
      Ev e = events.get(k); if (e.kind != Kind.TARGET || e.side == null || e.strength <= 0) continue;
      if (e.hex != null) { boolean any = false; for (Unit u : units.values()) if (e.hex.equals(u.hexAt(e.step)) && !u.leader && !e.side.equals(u.side) && u.strengthAt(e.step) == e.strength) any = true; if (any) continue; }
      Hex from = null; for (int j = k - 1; j >= 0 && j >= k - 6 && from == null; j--) if (events.get(j).kind == Kind.ATTACK) from = events.get(j).hex;
      if (from == null) continue;
      Unit best = null; int bd = Integer.MAX_VALUE, ties = 0;
      for (Unit u : units.values()) {
        Hex h = u.hexAt(e.step); if (h == null || u.leader || e.side.equals(u.side) || u.strengthAt(e.step) != e.strength) continue;
        int d = Board.distance(h, from); if (d < bd) { bd = d; best = u; ties = 0; } else if (d == bd) ties++;
      }
      if (best != null && ties == 0 && bd <= 5) { e.hex = best.hexAt(e.step); e.marked = true; }
    }
    // a card put down loose on the map from a hand and taken back into that hand (shown, or moved by mistake) never left it
    // (not a card put on the square track: the chat says so)
    Set<Integer> squares = new HashSet<>(); for (Ev e : events) if (e.kind == Kind.SQUARE) { squares.add(e.step - 1); squares.add(e.step); squares.add(e.step + 1); }
    for (List<Object[]> tr : cardTrack.values()) for (int k = 0; k + 2 < tr.size(); k++) {
      if (squares.contains((Integer) tr.get(k + 1)[0])) continue;
      String a = (String) tr.get(k)[1], b = (String) tr.get(k + 1)[1], c = (String) tr.get(k + 2)[1];
      String side = handSide(a.substring(0, a.length() - 1));
      if (side != null && a.equals(c) && b.equals(MAIN + "|")) {
        aside.add(new Object[] { side, tr.get(k + 2)[2], tr.get(k + 1)[0], tr.get(k + 2)[0] });
      }
    }
  }
  /** Cards each put down loose on the map and taken back into the same hand: {side, "C:name", from step, back step}. */
  private final List<Object[]> aside = new ArrayList<>();
  private final Map<String, List<Object[]>> cardTrack = new HashMap<>();
  /** Each side's Victory Banners as the log's tracks show them, from the step they changed: "French"/"Allies" -> count. */
  public final Map<String, TreeMap<Integer, Integer>> banners = new HashMap<>();
  private void banners(int i) {
    List<int[]> slots = new ArrayList<>(); List<String> side = new ArrayList<>();
    for (VassalSave.Piece p : save.pieces.values()) { String bn = p.basicName(); if (MAIN.equals(p.map) && bn.endsWith(" VB Slot")) { slots.add(new int[] { p.x, p.y }); side.add(bn.startsWith("French") ? "French" : "Allies"); } }
    if (slots.isEmpty()) return;
    Map<String, Integer> n = new HashMap<>(); n.put("French", 0); n.put("Allies", 0);
    for (VassalSave.Piece p : save.pieces.values()) {
      if (!MAIN.equals(p.map)) continue;
      String bn = p.basicName(); if (bn.endsWith(" VB Slot")) continue;
      // (a banner counter: v4's " VP", Epic v4's "<nation> Victory Banner", the banners a scenario starts with)
      boolean vb = bn.endsWith(" VP") || bn.endsWith(" Victory Banner");
      CcnLegacy.Old o = vb ? null : CcnLegacy.unit(p);
      if (!vb && o == null) continue;
      for (int k = 0; k < slots.size(); k++) if (Math.abs(slots.get(k)[0] - p.x) < 44 && Math.abs(slots.get(k)[1] - p.y) < 30) {
        if (o != null && o.leader && side.get(k).equals(o.side)) break;   // a Leader off the battlefield on his own side's track: no banner
        n.merge(side.get(k), 1, Integer::sum); break;
      }
    }
    for (Map.Entry<String, Integer> e : n.entrySet()) {
      TreeMap<Integer, Integer> m = banners.computeIfAbsent(e.getKey(), k -> new TreeMap<>());
      Map.Entry<Integer, Integer> last = m.lastEntry();
      if (last == null || !last.getValue().equals(e.getValue())) m.put(i, e.getValue());
    }
  }
  public int bannersAt(String side, int s) { TreeMap<Integer, Integer> m = banners.get(side); if (m == null) return -1; Map.Entry<Integer, Integer> e = m.floorEntry(s); return e == null ? -1 : e.getValue(); }
  private void snapshotHands(int i) {
    Map<String, List<String>> h = new HashMap<>(); h.put("French", new ArrayList<>()); h.put("Allies", new ArrayList<>()); h.put(RACK, new ArrayList<>());
    for (VassalSave.Piece p : save.pieces.values()) {
      String ct = p.prop("Cardtype"); if (!ct.equals("Command") && !ct.equals("Tactician")) continue;
      String hs = handSide(p.map);
      if (hs != null) h.get(hs).add(ct.charAt(0) + ":" + p.basicName());
      else if (RACK.equals(p.map)) h.get(RACK).add(ct.charAt(0) + ":" + p.basicName());
    }
    for (Map.Entry<String, List<String>> e : h.entrySet()) {
      Collections.sort(e.getValue());
      TreeMap<Integer, List<String>> m = hands.computeIfAbsent(e.getKey(), k -> new TreeMap<>());
      Map.Entry<Integer, List<String>> last = m.lastEntry();
      if (last == null || !last.getValue().equals(e.getValue())) m.put(i, e.getValue());
    }
  }
  /** Epic v4's Courier Rack (its map), kept with the hands. */
  public static final String RACK = "Courier Rack";
  /** Epic v4: the Courier Rack's cards once step s had been played ("C:Card name", sorted). */
  public List<String> rackAt(int s) {
    TreeMap<Integer, List<String>> m = hands.get(RACK); if (m == null) return Collections.emptyList();
    Map.Entry<Integer, List<String>> e = m.floorEntry(s); return e == null ? Collections.emptyList() : e.getValue();
  }
  /** A side's hand once step s had been played: "C:Card name" and "T:Tactician name", sorted. */
  public List<String> handAt(String side, int s) {
    TreeMap<Integer, List<String>> m = hands.get(side); if (m == null) return Collections.emptyList();
    Map.Entry<Integer, List<String>> e = m.floorEntry(s); List<String> h = e == null ? Collections.emptyList() : e.getValue();
    List<String> more = null;
    for (Object[] x : aside) if (x[0].equals(side) && (Integer) x[2] <= s && s < (Integer) x[3]) { if (more == null) more = new ArrayList<>(h); more.add((String) x[1]); }
    if (more == null) return h;
    Collections.sort(more); return more;
  }

  // ------------------------------------------------------------------ the chat lines

  static final String SIDE = "\\((French|Allies|Solitaire)(?: C-i-C)?\\)";   // Epic v4: "(French C-i-C)" for the Commander-in-Chief's acts   // Solitaire: v4's seat for one player taking a side (or both) by himself
  static final Pattern TURN = Pattern.compile("^\\*\\*\\* (French|Allies) Turn (\\d+) \\*\\*\\*$");
  /** Epic v4 writes its turn line without the leading stars; a v4.2.11 log's line without them is not a turn line (its
   *  turns end at the next card: the UE-made logs, 185/185). */
  static final Pattern TURN_EPIC = Pattern.compile("^(?:\\*\\*\\* )?(French|Allies) Turn (\\d+) \\*\\*\\*$");
  /** Epic v4: where a card is played ("to Screen Left Section", "in front of Commander-In-Chief", "to Game Board"). */
  static final String PLACE = "(?: to (Screen Left|Screen Right|Center) Section| (in front of Commander-In-Chief)| to (Game Board))?";
  /** Epic v4: a card played from the Courier Rack ("Mark B (Allies C-i-C) plays Elan to Screen Right Section from Courier Rack"). */
  static final Pattern PLAY = Pattern.compile("^(.+?) plays (.+?)" + PLACE + " from (French|Allies) Hand(?: \\(C-i-C\\))?$");
  static final Pattern PLAY_RACK = Pattern.compile("^(.+? \\((French|Allies)(?: C-i-C)?\\)) plays (.+?)" + PLACE + " from Courier Rack$");
  static final Pattern PLAY_COUNTER = Pattern.compile("^(.+?) plays (.+?) counter from (French|Allies) side(?: in screen (left|right|center) section)?$");
  static final Pattern ATTACK = Pattern.compile("^(.+?) " + SIDE + " attacks (in Bonus Combat )?from (.+?) \\[(\\d+)\\]");
  static final Pattern TARGET = Pattern.compile("^(.+?) " + SIDE + " targets (.+?)(?: \\[(\\d+)\\].*)?$");   // (a lone Leader: his name, no strength)
  static final Pattern ADD_CA = Pattern.compile("^(.+?) " + SIDE + " adds (.+?) \\[(\\d+)\\] to (?:Combined Arms|Grand Battery) attack");
  static final Pattern ROLL = Pattern.compile("^\\[ (.+?) " + SIDE + " rolls (\\d+) dic?e?: (.+?) \\]$");
  static final Pattern IGNORE = Pattern.compile("^(.+?) " + SIDE + " ignore (\\d+) flags?");
  static final Pattern HITS = Pattern.compile("^(.+?) " + SIDE + " applies (\\d+) hits?(?:,| to) (eliminating )?(.+?) \\[(\\d+)\\]");
  static final Pattern CHECK = Pattern.compile("^(.+?) performs Leader Casualty Check \\((\\d)d\\)");
  static final Pattern END = Pattern.compile("^(.+?) " + SIDE + " ends turn");
  static final Pattern DISCARD = Pattern.compile("^(.+?) discards (.+?)$");
  static final Pattern CARD_ROLL = Pattern.compile("\\*\\*\\* Rolling (\\d+)d for (.+?) \\*\\*\\*");
  /** Epic v4 4.0.8: a card that rolls and reports its own dice ("*** Leader Unit Reform *** X (French) rolls: ART, INF: 1 block rallied"). */
  static final Pattern CARD_DICE = Pattern.compile("([A-Z][^*]+?) \\*\\*\\* (.+?) " + SIDE + " rolls: ([A-Z]{3}(?:, ?[A-Z]{3})*)");
  static final Pattern RETIRE = Pattern.compile("^(.+?) " + SIDE + ": (.+?) \\[(\\d+)\\] will Retire & Reform");
  static final Pattern SQUARES = Pattern.compile("^(.+?) " + SIDE + " Squares ");
  static final Pattern SQUARE = Pattern.compile("^(.+?) presents a random Command Card from (French|Allies) Hand to form square");

  /** The players' own chat lines ("<name (side)> - words"), in order: not acts, so not in events. */
  public final List<Ev> talk = new ArrayList<>();
  private void chat(int step, String t, Map<String, Hex> placed) {
    if (t.startsWith("<") && t.contains("> - ")) { talk.add(new Ev(Kind.CHAT, step, t)); return; }   // a player's own words (kept apart)
    if (anonSide != null) t = named(t);
    if (t.isEmpty() || t.startsWith("<") || t.startsWith("\"") || t.startsWith("-") || t.startsWith("~") || t.startsWith("Tip:")) return;
    Matcher m; Ev e;
    if (t.startsWith("UNDO:")) {   // Vassal's Undo: the step's chat comes back as "UNDO: <line>", and cancels that line's event
      String was = clean(t.substring(5));
      for (int k = events.size() - 1; k >= 0; k--) if (clean(events.get(k).text).equals(was)) { events.remove(k); break; }
      return;
    }
    if ((m = (epic ? TURN_EPIC : TURN).matcher(t)).matches()) { e = ev(Kind.TURN, step, t); e.side = m.group(1); onTurn = e.side; e.n = Integer.parseInt(m.group(2)); return; }
    if ((m = PLAY_COUNTER.matcher(t)).matches()) { e = ev(Kind.PLAY_COUNTER, step, t); e.player = m.group(1); e.what = m.group(2); e.side = m.group(3); e.place = m.group(4); return; }
    if ((m = PLAY.matcher(t)).matches()) { e = ev(Kind.PLAY, step, t); e.player = m.group(1); e.what = m.group(2); e.place = place(m, 3); e.side = m.group(6); players.putIfAbsent(e.player, e.side); onTurn = e.side; soloSides.computeIfAbsent(e.player, k -> new HashSet<>()).add(e.side); return; }
    if ((m = PLAY_RACK.matcher(t)).matches()) { e = ev(Kind.PLAY, step, t); e.player = m.group(1); e.side = m.group(2); e.what = m.group(3); e.place = place(m, 4); e.rack = true; players.putIfAbsent(e.player, e.side); onTurn = e.side; return; }
    if ((m = ATTACK.matcher(t)).find()) { e = ev(Kind.ATTACK, step, t); who(e, m); e.bonus = m.group(3) != null; e.what = m.group(4); e.strength = Integer.parseInt(m.group(5)); e.marked = placed.containsKey("Attacker"); e.hex = e.marked ? placed.get("Attacker") : lastAttacker; e.targetHex = lastTarget; return; }
    if ((m = TARGET.matcher(t)).find()) { e = ev(Kind.TARGET, step, t); who(e, m); e.what = m.group(3); e.strength = m.group(4) == null ? 0 : Integer.parseInt(m.group(4)); e.marked = placed.containsKey("Target"); e.hex = e.marked ? placed.get("Target") : lastTarget; return; }
    if ((m = ADD_CA.matcher(t)).find()) { e = ev(Kind.ADD_CA, step, t); who(e, m); e.what = m.group(3); e.strength = Integer.parseInt(m.group(4)); return; }
    if ((m = ROLL.matcher(t)).matches()) {
      e = ev(Kind.ROLL, step, t); who(e, m); e.n = Integer.parseInt(m.group(3));
      for (String f : m.group(4).trim().split("\\s+")) { String[] q = f.split("x"); Face fc = face(q[0]); int k = q.length > 1 ? num(q[1]) : 1; for (int j = 0; j < k && fc != null; j++) e.faces.add(fc); }
      return;
    }
    if ((m = IGNORE.matcher(t)).find()) { e = ev(Kind.IGNORE, step, t); who(e, m); e.n = Integer.parseInt(m.group(3)); return; }
    if ((m = HITS.matcher(t)).find()) { e = ev(Kind.HITS, step, t); who(e, m); e.n = Integer.parseInt(m.group(3)); e.bonus = m.group(4) != null; e.what = m.group(5); e.strength = Integer.parseInt(m.group(6)); return; }
    if ((m = CHECK.matcher(t)).find()) { e = ev(Kind.LEADER_CHECK, step, t); e.player = m.group(1); e.n = Integer.parseInt(m.group(2)); return; }
    if ((m = END.matcher(t)).find()) { e = ev(Kind.END, step, t); who(e, m); return; }
    if ((m = SQUARE.matcher(t)).find()) { e = ev(Kind.SQUARE, step, t); e.player = m.group(1); e.side = m.group(2); return; }
    if ((m = CARD_ROLL.matcher(t)).find()) { e = ev(Kind.CARD_ROLL, step, t); e.what = m.group(2); e.n = Integer.parseInt(m.group(1)); return; }   // a card's own roll (Leader Unit Reform's)
    if ((m = CARD_DICE.matcher(t)).find()) {   // (Epic v4: the card's roll and its dice in one line)
      e = ev(Kind.CARD_ROLL, step, t); e.what = m.group(1).trim();
      Ev r = ev(Kind.ROLL, step, t); r.player = m.group(2); r.side = solo(m.group(2), m.group(3)); players.putIfAbsent(r.player, r.side);
      for (String f : m.group(4).split(",")) { Face fc = face(f.trim()); if (fc != null) r.faces.add(fc); }
      r.n = r.faces.size(); e.n = r.n;
      return;
    }
    if ((m = RETIRE.matcher(t)).find()) { e = ev(Kind.RETIRE, step, t); e.player = m.group(1); e.side = solo(m.group(1), m.group(2)); e.what = m.group(3); return; }
    if ((m = SQUARES.matcher(t)).find()) { e = ev(Kind.SQUARE, step, t); e.player = m.group(1); e.side = solo(m.group(1), m.group(2)); return; }   // (Battalion Mass: no card)
    if ((m = DISCARD.matcher(t)).matches()) { e = ev(Kind.DISCARD, step, t); e.player = m.group(1); e.what = m.group(2).replaceAll(" from (French|Allies) Hand.*$", ""); return; }
    e = ev(Kind.CHAT, step, t);
  }
  /** An Epic play's place: "LEFT"/"RIGHT" as the screen shows it ("SCREEN_LEFT", "SCREEN_RIGHT"), "CENTER", "CIC" or "BOARD". */
  private static String place(Matcher m, int g) {
    if (m.group(g) != null) return m.group(g).equals("Center") ? "CENTER" : m.group(g).equals("Screen Left") ? "SCREEN_LEFT" : "SCREEN_RIGHT";
    if (m.group(g + 1) != null) return "CIC";
    if (m.group(g + 2) != null) return "BOARD";
    return null;
  }
  private void who(Ev e, Matcher m) { e.player = m.group(1); e.side = solo(m.group(1), m.group(2)); players.putIfAbsent(e.player, e.side); }
  /** The side on turn (the last turn line or card played). */
  private String onTurn;
  /** The sides each player has played cards from ("Mark (Solitaire)" plays from the Allies hand). */
  private final Map<String, Set<String>> soloSides = new HashMap<>();
  /** A "(Solitaire)" act as its side (Mark's live test, 9 Dec 2026: he played the French, the Solitaire seat the
   *  Austrians, and none of the Austrian fire was read): the side that Solitaire player plays cards for, when it is one
   *  side; else (one player taking both sides) the side on turn. Any other side as written. */
  private String solo(String player, String side) {
    if (!"Solitaire".equals(side)) return side;
    Set<String> ss = soloSides.get(player + " (Solitaire)");
    if (ss != null && ss.size() == 1) return ss.iterator().next();
    return onTurn != null ? onTurn : side;
  }
  private Ev ev(Kind k, int step, String t) { Ev e = new Ev(k, step, t); events.add(e); return e; }
  static int num(String s) { try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return 0; } }
  static Face face(String code) {
    switch (code) {
      case "INF": return Face.INFANTRY; case "CAV": return Face.CAVALRY; case "ART": return Face.ARTILLERY;
      case "FLG": return Face.FLAG; case "XSW": return Face.SABRE; default: return null;
    }
  }
  /** A chat line as text: tags gone, entities read, spaces collapsed, the module's "*" marks gone. */
  /** The side of the player whose own acts an older Epic v4 log writes with no name (null: none). */
  String anonSide;
  static final Pattern ANON_PLAY = Pattern.compile("^plays .+? from (French|Allies) Hand");
  static final String ANON = "Opponent";
  /** An unnamed act of that player, with a name and side put in front, as the newer logs write it. */
  String named(String t) {
    String undo = ""; if (t.startsWith("UNDO: * ")) { undo = "UNDO: * "; t = t.substring(8); }
    if (t.startsWith("plays ") || t.startsWith("discards ") || t.startsWith("ends turn") || t.startsWith("performs ")) t = ANON + " (" + anonSide + " C-i-C) " + t;
    else if (t.startsWith("[ rolls ")) t = "[ " + ANON + " (" + anonSide + ") " + t.substring(2);
    return undo + t;
  }
  /** Could this unit be the one an attack line names ("attacks from Austrian Line Infantry [5]": its side and strength,
   *  and its name where the log's unit has one)? */
  static boolean attackerLike(Ev e, Unit u) {
    return e.side.equals(u.side) && (u.name == null || e.what.equalsIgnoreCase(u.name)) && (e.strength <= 0 || u.strengthAt(e.step) == e.strength);
  }
  public static String clean(String s) {
    s = s.replaceAll("(?i)<br\\s*/?>", " ").replaceAll("<[^>]*>", "");
    s = s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replaceAll("&#x?[0-9a-fA-F]+;", "");
    s = s.replace("\\", "").replaceAll("\\s+", " ").trim();
    while (s.startsWith("*")) s = s.substring(1).trim();
    while (s.endsWith(" *")) s = s.substring(0, s.length() - 2).trim();
    return s.trim();
  }

  /** Dump: the units' moves and the events, for working out a log. */
  public static void main(String[] a) throws Exception {
    V4Turns t = read(new File(a[0]));
    System.out.println(t.save.moduleName + " " + t.save.moduleVersion + ", " + t.steps + " steps, " + t.units.size() + " units, players " + t.players);
    List<String> lines = new ArrayList<>();
    for (Ev e : t.events) if (e.kind != Kind.CHAT) lines.add(String.format("%05d E %s", e.step, e));
    for (Unit u : t.units.values()) for (int[] r : u.track) lines.add(String.format("%05d U %s -> %s str %d%s", r[0], u, r[1] == 0 ? "off" : r[1] + "," + r[2], r[3], r[4] == 1 ? " SQ" : ""));
    for (CardMove c : t.cards) lines.add(String.format("%05d C %s", c.step, c));
    Collections.sort(lines);
    for (String l : lines) System.out.println(l);
  }
}

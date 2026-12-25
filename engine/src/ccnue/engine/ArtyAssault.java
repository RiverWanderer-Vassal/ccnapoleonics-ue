// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.engine;

import ccnue.engine.Board.Hex;
import ccue.engine.Side;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The whole assault on a battery, judged before BernaBot's first close combat against it (Mark, 25 Dec 2026: "how many dice
 * do you hope to roll overall and what is the chance of a cavalry breakthrough, or a wipeout in the first attack or
 * attacks"). From the position as this side sees it (the other side's cards dealt afresh), the assault is played out on
 * copies of the game with the real dice and rules (leaders, terrain, flags and retreats, battle back, First Strike,
 * breakthrough and bonus combat): this unit battles the battery, then each other unit that may still battle it does, the
 * strongest first, while the battery stands; everything else (the other side's answers, retreats, advances, bonus attacks)
 * is played by Standard. It counts the dice this side rolls, how often the battery is wiped out by the first attack and by
 * the assault, how often it is driven off, how often cavalry breaks through, and the blocks and banners each side loses.
 * It also counts the extra enemy fire the attackers will face next turn where the assault leaves them (cavalry that broke
 * through into the enemy line). The charge goes in when the expected net (enemy blocks lost less ours and less that extra
 * fire, a banner worth {@link #BANNER} blocks) is at least {@link #MIN_NET}. The answer depends only on the position, so games replay.
 */
public final class ArtyAssault {
  /** Copies played out for each judgement ({@code ai.mc.artySamples}). */
  static final int SAMPLES = Integer.getInteger("ai.mc.artySamples", 24);
  /** Blocks a Victory Banner is worth in the net. */
  static final double BANNER = Double.parseDouble(System.getProperty("ai.mc.artyBanner", "2"));
  /** Weight of the extra enemy fire our attackers face next turn where the assault leaves them ({@code ai.mc.artyExpose}). */
  static final double EXPOSE = Double.parseDouble(System.getProperty("ai.mc.artyExpose", "1"));
  /** The least expected net (blocks) for the charge ({@code ai.mc.artyMin}). */
  static final double MIN_NET = Double.parseDouble(System.getProperty("ai.mc.artyMin", "0"));

  /** One judgement. */
  public static final class Result {
    public int attacks, samples, gunFlags, ourFlags; public double firstStrike, reply, dice, killFirst, killAll, driven, breakthrough, enemyLost, ownLost, bannersWon, bannersLost, exposure;
    public double net() { return enemyLost - ownLost + BANNER * (bannersWon - bannersLost) - EXPOSE * exposure; }
    public boolean charge() { return net() >= MIN_NET; }
    /** The numbers in plain words. */
    public String words() {
      return String.format(Locale.ROOT, "guns may ignore %d flag%s, our first attacker %d; they answer with a card %.0f%% (strike first %.0f%%); ", gunFlags, gunFlags == 1 ? "" : "s", ourFlags, 100 * reply, 100 * firstStrike) + String.format(Locale.ROOT, "%.1f dice in all from up to %d attacks; wiped out by the first attack %.0f%%, by the assault %.0f%%, driven off %.0f%%; cavalry breaks through %.0f%%; enemy loses %.1f blocks, we lose %.1f; banners %.2f won, %.2f lost; extra fire on our attackers next turn %.1f hits; net %+.1f: %s",
        dice, attacks, 100 * killFirst, 100 * killAll, 100 * driven, 100 * breakthrough, enemyLost, ownLost, bannersWon, bannersLost, exposure, net(), charge() ? "charge" : "hold off");
    }
  }

  private static final Map<String, Result> CACHE = new ConcurrentHashMap<>();
  /** Judgements made and served from the cache (for tests). */
  public static volatile long made, cached;

  /** The assault on the battery at h that starts with p's close combat ({@code ready}: the units that may still battle). */
  public static Result judge(Game g, Piece p, Hex h, List<Integer> ready) {
    Piece t = g.unitAt(h);
    String key = key(g, p, h, ready);
    Result r = CACHE.get(key);
    if (r != null) { cached++; return r; }
    r = play(g, p, h, ready, t, new Random(key.hashCode() * 31L + 17));
    if (CACHE.size() > 20000) CACHE.clear();
    CACHE.put(key, r); made++;
    return r;
  }

  /** The position near the battery that the judgement depends on. */
  static String key(Game g, Piece p, Hex h, List<Integer> ready) {
    StringBuilder b = new StringBuilder().append(p.id).append('>').append(h).append('|').append(g.banners(Side.TOP)).append(',').append(g.banners(Side.BOTTOM)).append('|');
    for (int id : ready) { Piece o = g.piece(id); if (!o.battled && o.hex != null && Board.distance(o.hex, h) <= 5) b.append(id).append(' '); }
    b.append('|');
    for (Piece o : g.pieces()) if (!o.gone && o.hex != null && Board.distance(o.hex, h) <= 3)
      b.append(o.id).append('@').append(o.hex).append(':').append(o.blocks).append(o.battled ? "b" : "").append(o.inSquare() ? "s" : "").append(';');
    return b.toString();
  }

  /** A reply that plays a card from the hand: a Command card, a Tactician card or a Leader of Honor's card. */
  static boolean cardReply(String r) {
    if (r.startsWith("TAC:") || r.startsWith("LOH:")) return true;
    try { Card.valueOf(r); return true; } catch (IllegalArgumentException e) { return false; }
  }

  private static Result play(Game g, Piece p0, Hex h, List<Integer> ready, Piece t0, Random rr) {
    Result r = new Result(); Side me = p0.side;
    Set<Integer> able = new HashSet<>();
    for (int id : ready) { Piece o = g.piece(id); if (!o.gone && !o.battled && o.hex != null && o.type != null && Combat.targets(g, o).contains(h)) able.add(id); }
    able.add(p0.id); r.attacks = able.size();
    r.gunFlags = HeuristicBot.artyFlags(g, t0, p0.hex); r.ourFlags = HeuristicBot.flagsIgnored(g, p0);
    int ok = 0;
    for (int s = 0; s < SAMPLES; s++) {
      Game c;
      try { c = GameCopy.copy(g, rr); GameCopy.redeal(c, me, rr); } catch (RuntimeException e) { break; }
      Map<Integer, Integer> before = new HashMap<>(); for (Piece o : c.pieces()) before.put(o.id, o.gone || o.hex == null ? 0 : o.blocks);
      int bMe = c.banners(me), bThem = c.banners(me.other());
      double threat0 = 0; for (int id : able) { Piece o = c.piece(id); threat0 += Math.min(o.blocks, HeuristicBot.threat(c, o, o.hex)); }
      HeuristicBot[] pol = { HeuristicBot.standard(), HeuristicBot.standard() };
      double dice = 0; boolean first = true, killFirst = false, broke = false, fine = true, struck = false, replied = false; int roll0 = c.rolls.size();
      Piece p = c.piece(p0.id);
      try {
        c.apply(new Action(Action.Type.ATTACK, String.valueOf(p.id), h.toString()));
        for (int steps = 0; steps < 300 && c.phase() != Game.Phase.OVER && c.active() == me; steps++) {
          Decision d = c.decision(); if (d == null) break;
          Piece bat = c.piece(t0.id); boolean stands = !bat.gone && h.equals(bat.hex);
          if (d.side == me && (d.kind == Decision.Kind.COMBAT || d.kind == Decision.Kind.BONUS_ATTACK) && first) { first = false; killFirst = bat.gone; }
          if (d.side == me && d.kind == Decision.Kind.COMBAT) {
            if (!stands) break;
            Piece next = null; int nd = 0;
            for (int id : d.pieces) { if (!able.contains(id)) continue; Piece o = c.piece(id); if (o.battled || o.gone || o.hex == null || !Combat.targets(c, o).contains(h)) continue;
              int dd = HeuristicBot.dice(c, o, o.hex, h, Board.distance(o.hex, h) == 1); if (dd > nd) { nd = dd; next = o; } }
            if (next == null) break;
            c.apply(new Action(Action.Type.ATTACK, String.valueOf(next.id), h.toString())); continue;
          }
          Action a = pol[d.side.ordinal()].choose(c, rr);
          if (d.side == me && d.kind == Decision.Kind.ADVANCE && a.type == Action.Type.ADVANCE && d.msg != null && "prompt.breakthrough".equals(d.msg.key)) broke = true;
          if (d.side == me && d.kind == Decision.Kind.BONUS_ATTACK) { broke = true;
          }
          if (d.side != me && a.type == Action.Type.RESPOND && !a.args.isEmpty()) { if (Combat.strikesFirst(a.arg(0))) struck = true; if (cardReply(a.arg(0))) replied = true; }
          c.apply(a);
        }
      } catch (RuntimeException e) { fine = false; }
      if (!fine) continue;
      for (int i = roll0; i < c.rolls.size(); i++) { Combat.Roll ro = c.rolls.get(i); if (ro.side == me && ro.targetId > 0) dice += ro.faces.size(); }
      if (struck) r.firstStrike++; if (replied) r.reply++;
      Piece bat = c.piece(t0.id);
      if (first) killFirst = bat.gone;
      ok++;
      r.dice += dice; if (killFirst) r.killFirst++; if (bat.gone) r.killAll++; else if (!h.equals(bat.hex)) r.driven++; if (broke) r.breakthrough++;
      for (Piece o : c.pieces()) { int lost = before.getOrDefault(o.id, 0) - (o.gone || o.hex == null ? 0 : o.blocks); if (lost <= 0 || o.isLeader()) continue; if (o.side == me) r.ownLost += lost; else r.enemyLost += lost; }
      double threat1 = 0; for (int id : able) { Piece o = c.piece(id); if (!o.gone && o.hex != null) threat1 += Math.min(o.blocks, HeuristicBot.threat(c, o, o.hex)); }
      r.exposure += Math.max(0, threat1 - threat0);
      r.bannersWon += c.banners(me) - bMe; r.bannersLost += c.banners(me.other()) - bThem;
    }
    r.samples = ok;
    if (ok > 0) { r.dice /= ok; r.killFirst /= ok; r.killAll /= ok; r.driven /= ok; r.breakthrough /= ok; r.enemyLost /= ok; r.ownLost /= ok; r.bannersWon /= ok; r.bannersLost /= ok; r.exposure /= ok; r.firstStrike /= ok; r.reply /= ok; }
    return r;
  }
}

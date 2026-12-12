// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
package ccnue.ui;
import ccue.engine.Msg;

import ccnue.engine.*;
import ccnue.engine.Board.Hex;
import ccnue.engine.Types.Arm;
import java.awt.*;
import java.awt.geom.*;
import java.util.*;
import java.util.List;

/**
 * Combat animation in the spirit of the replay videos: musket tracers and powder smoke for infantry fire, round shot on a
 * low arc with a smoke trail and an earth burst for artillery, a lunge, dust and smoke for melee (no spark streaks), and a red flash on the
 * target for each hit. Started for each new dice roll (never when a game is loaded or rebuilt).
 */
final class CombatAnim {
  enum Kind { MUSKET, ROUNDSHOT, MELEE, ROCKET }
  final Kind kind; final int shooterId; Point2D from, to; final long start; final int hits, shots; final long seed;   // from/to: mirrored if the board flips meanwhile
  static final int DUR = 1600;
  /** Dust as the attackers close (figures view): set for infantry and cavalry attacks. */
  boolean dust;
  /** Infantry in a melee stand and fire (Mark, 18 Nov 2026): the attacker's files (fireA) and the defender's (fireD). */
  boolean fireA, fireD, cavalry;
  /** The same effect begun later (a delayed start), mirrored when the board turned meanwhile. */
  CombatAnim later(boolean turned, java.util.function.UnaryOperator<Point2D> mirror) {
    CombatAnim n = new CombatAnim(kind, shooterId, turned ? mirror.apply(from) : from, turned ? mirror.apply(to) : to, hits, shots, seed);
    n.dust = dust; n.fireA = fireA; n.fireD = fireD; n.cavalry = cavalry; return n;
  }

  CombatAnim(Kind k, int shooterId, Point2D from, Point2D to, int hits, int shots, long seed) {
    kind = k; this.shooterId = shooterId; this.from = from; this.to = to; this.hits = hits; this.shots = shots; this.seed = seed;
    start = Clock.now();
  }
  double t() { return Math.min(1, (Clock.now() - start) / (double) DUR); }
  boolean done() { return t() >= 1; }

  /** A roll of an attack (ranged or melee, battle back included), not a check. */
  static boolean attackRoll(Combat.Roll r) {
    if (r.title == null) return false;
    String k = r.title.key;
    return k.equals("roll.firesAt") || k.equals("roll.attacks") || k.equals("roll.battlesBack") || k.equals("roll.strikesFirst") || k.equals("roll.squareFirst") || k.equals("roll.attacksRetire");
  }
  /** Builds the animation for a roll (or null for checks that are not an attack). */
  static CombatAnim of(Game g, Combat.Roll r, java.util.function.Function<Hex, Point2D> centre) {
    if (r.title == null || r.title.args.length == 0 || !(r.title.args[0] instanceof Msg.P) || r.targetId <= 0) return null;
    String k = r.title.key;
    boolean ranged = k.equals("roll.firesAt");
    boolean melee = k.equals("roll.attacks") || k.equals("roll.battlesBack") || k.equals("roll.strikesFirst") || k.equals("roll.squareFirst") || k.equals("roll.attacksRetire");
    if (!ranged && !melee) return null;
    Piece a, t;
    try { a = g.piece(((Msg.P) r.title.args[0]).id); t = g.piece(r.targetId); } catch (RuntimeException e) { return null; }
    // where the target stood when the dice were thrown: not where a retreat has since taken it (Mark, 20 Nov 2026, Lesson 5:
    // "Artillery fire animation fires into the destination retreat hex"), nor nowhere when the roll eliminated it
    Hex th = r.at != null ? r.at : t.hex;
    if (a.hex == null || th == null) return null;
    int hits = r.result != null && r.result.args.length > 0 && r.result.args[0] instanceof Integer ? (Integer) r.result.args[0] : 0;
    // a square fires, never charges out (Mark, 18 Nov 2026): its battle back is a volley, not a lunge
    Kind kind = melee ? (k.equals("roll.squareFirst") || a.inSquare() ? Kind.MUSKET : Kind.MELEE) : a.arm() == Arm.ARTILLERY ? (rocket(g, a) ? Kind.ROCKET : Kind.ROUNDSHOT) : Kind.MUSKET;
    CombatAnim an = new CombatAnim(kind, a.id, centre.apply(a.hex), centre.apply(th), hits, Math.max(1, r.faces.size()), r.faces.hashCode());
    // dust only where troops close (Mark, 3 Nov 2026): an infantry or cavalry attack, not artillery and not from a square
    an.dust = kind == Kind.MELEE && (k.equals("roll.attacks") || k.equals("roll.attacksRetire")) && a.arm() != Arm.ARTILLERY && !a.inSquare();
    an.cavalry = a.arm() == Arm.CAVALRY;
    an.fireA = kind == Kind.MELEE && a.arm() == Arm.INFANTRY;
    an.fireD = kind == Kind.MELEE && !t.isLeader() && t.arm() == Arm.INFANTRY;
    return an;
  }

  /** The Rocket Battery firing rockets (the Rockets option): their own effect (Mark, 20 Nov 2026: "a visual effect will
   *  also be needed"), as the accounts tell it: a spark-and-smoke trail on a wavering, erratic path, and a burst at the
   *  target. */
  static boolean rocket(Game g, Piece a) { return a.type != null && a.type.is(ccnue.engine.Types.Trait.ROCKET) && g.option("ROCKETS"); }
  /** Where rocket {@code i} is at flight fraction {@code f}: along the line with a low arc, weaving from side to side. */
  Point2D rocketAt(int i, double f, double R, double tx, double ty, double phase) {
    double dx = to.getX() + tx - from.getX(), dy = to.getY() + ty - from.getY(), l = Math.max(1, Math.hypot(dx, dy)), nx = -dy / l, ny = dx / l;
    double weave = R * (0.22 * Math.sin(Math.PI * 3.2 * f + phase) + 0.1 * Math.sin(Math.PI * 7.4 * f + 2 * phase)) * Math.sin(Math.PI * f);
    return new Point2D.Double(from.getX() + dx * f + nx * weave, from.getY() + dy * f + ny * weave - Math.sin(Math.PI * f) * R * 0.35);
  }

  /** Lingering powder smoke and dust (Mark, 18 Nov 2026: "some smoke visual effects and dust (for cav moves and charges)
   *  would help"): clouds left where troops fired, met or rode, drifting downwind and thinning for a few seconds. Painted on
   *  the battlefield only; they never hold up the game or the close-up. */
  static final class Cloud {
    double x, y, r0, grow, vx, vy; final long born; final int life, alpha; final boolean dust;
    Cloud(double x, double y, double r0, double grow, long born, int life, int alpha, boolean dust) {
      this.x = x; this.y = y; this.r0 = r0; this.grow = grow; this.born = born; this.life = life; this.alpha = alpha; this.dust = dust;
    }
    boolean gone(long now) { return now - born > life; }
    void paint(Graphics2D g, long now) {
      double age = (now - born) / (double) life; if (age < 0 || age > 1) return;
      double s = (now - born) / 1000.0, r = r0 + grow * Math.sqrt(age), a = alpha * Math.pow(1 - age, 1.3) * Math.min(1, age * 8);
      if (dust) dust(g, x + vx * s, y + vy * s, r, (int) a); else puff(g, x + vx * s, y + vy * s, r, (int) a);
    }
  }
  /** The clouds this effect leaves, born as it fires (start: when it begins on the board). */
  /** A film's effect choices (Make video; Mark, 2 Dec 2026): the shots and volleys (musket fire, round shot, rockets,
   *  the files firing in a melee, and their smoke), and the dust and smoke of a melee. On at the table. */
  static boolean shotsOn = true, meleeDustOn = true;
  List<Cloud> clouds(double R, long start) {
    List<Cloud> l = new ArrayList<>(); Random rnd = new Random(seed ^ 0x5eed);
    if (!shotsOn && kind != Kind.MELEE) return l;
    double dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), len = Math.max(1, Math.hypot(dx, dy)), ux = dx / len, uy = dy / len;
    double wind = R * 0.05;   // a light breeze across the field
    if (kind == Kind.MUSKET) {   // the bank of smoke along the firing line's front
      int n = Math.min(16, 7 + 2 * shots);
      for (int i = 0; i < n; i++) {
        double side = (rnd.nextDouble() - 0.5) * R * 1.4, fwd = R * (0.2 + rnd.nextDouble() * 0.25);
        Cloud c = new Cloud(from.getX() + ux * fwd - uy * side, from.getY() + uy * fwd + ux * side, R * 0.18, R * (0.4 + 0.03 * shots), start + (long) (DUR * rnd.nextDouble() * 0.35), 3800 + rnd.nextInt(1500), 165, false);
        c.vx = wind + ux * R * 0.04; c.vy = -R * 0.03 + uy * R * 0.04; l.add(c);
      }
    } else if (kind == Kind.ROCKET) {   // the frames' smoke, the trails hanging along the way, and the bursts' smoke
      for (int i = 0; i < 3; i++) { Cloud c = new Cloud(from.getX() + (rnd.nextDouble() - 0.5) * R * 0.5, from.getY() + (rnd.nextDouble() - 0.5) * R * 0.3, R * 0.25, R * 0.6, start + (long) (DUR * i * 0.1), 4200, 170, false); c.vx = wind; c.vy = -R * 0.04; l.add(c); }
      for (int i = 0; i < 6; i++) { double f = 0.15 + i * 0.13; Point2D q = rocketAt(0, f, R, 0, 0, 1.3); Cloud c = new Cloud(q.getX(), q.getY(), R * 0.1, R * 0.3, start + (long) (DUR * (0.1 + 0.45 * f)), 2600, 120, false); c.vx = wind; c.vy = -R * 0.03; l.add(c); }
      for (int i = 0; i < 2; i++) { Cloud c = new Cloud(to.getX() + (rnd.nextDouble() - 0.5) * R * 0.5, to.getY() + (rnd.nextDouble() - 0.5) * R * 0.3, R * 0.2, R * 0.6, start + (long) (DUR * 0.6), 3500, 185, false); c.vx = wind; c.vy = -R * 0.05; l.add(c); }
    } else if (kind == Kind.ROUNDSHOT) {   // the guns' smoke, heavy and slow; earth thrown up where the shot lands
      for (int i = 0, n = Math.min(5, 2 + shots / 2); i < n; i++) {
        double side = (rnd.nextDouble() - 0.5) * R * 0.6, fwd = R * (0.25 + rnd.nextDouble() * 0.2);
        Cloud c = new Cloud(from.getX() + ux * fwd - uy * side, from.getY() + uy * fwd + ux * side, R * 0.3, R * 0.7, start + (long) (DUR * (i * 0.08)), 5000 + rnd.nextInt(1500), 175, false);
        c.vx = wind; c.vy = -R * 0.04; l.add(c);
      }
      for (int i = 0; i < 3; i++) l.add(new Cloud(to.getX() + (rnd.nextDouble() - 0.5) * R * 0.6, to.getY() + R * 0.2, R * 0.15, R * 0.4, start + (long) (DUR * 0.55), 1800, 150, true));
    } else {
      if (shotsOn && (fireA || fireD)) {   // the fire of the lines in the melee, hanging over the fight
        for (int i = 0; i < 6; i++) {
          double f = 0.25 + rnd.nextDouble() * 0.5, side = (rnd.nextDouble() - 0.5) * R * 0.9;
          Cloud c = new Cloud(from.getX() + dx * f - uy * side, from.getY() + dy * f + ux * side, R * 0.2, R * 0.5, start + (long) (DUR * (0.1 + rnd.nextDouble() * 0.35)), 3200 + rnd.nextInt(1000), 125, false);
          c.vx = wind; c.vy = -R * 0.03; l.add(c);
        }
      }
      if (dust && meleeDustOn) {   // the dust of the charge, thicker for cavalry, left behind along the way in
        int n = cavalry ? 10 : 5;
        for (int i = 0; i < n; i++) {
          double f = 0.05 + 0.6 * i / (double) (n - 1), side = (rnd.nextDouble() - 0.5) * R * 0.9;
          l.add(new Cloud(from.getX() + dx * f - uy * side, from.getY() + dy * f + ux * side + R * 0.3, R * (cavalry ? 0.3 : 0.2), R * (cavalry ? 0.7 : 0.4), start + (long) (DUR * 0.35 * f), cavalry ? 2800 : 1900, cavalry ? 230 : 150, true));
        }
      }
    }
    return l;
  }

  /** Offset for the attacking unit's figures (melee lunge), in board units. */
  Point2D lunge() {
    if (kind != Kind.MELEE) return new Point2D.Double();
    double t = t(), amt = t < 0.35 ? t / 0.35 : t < 0.6 ? 1 : Math.max(0, 1 - (t - 0.6) / 0.4);
    double s = 0.32 * amt;
    return new Point2D.Double((to.getX() - from.getX()) * s, (to.getY() - from.getY()) * s);
  }

  void paint(Graphics2D g, double R) {
    double t = t();
    Random rnd = new Random(seed);
    Stroke old = g.getStroke();
    double dx = to.getX() - from.getX(), dy = to.getY() - from.getY();
    if (kind != Kind.MELEE && !shotsOn) { }   // shots and volleys off: only the hits show
    else if (kind == Kind.MUSKET) {
      int n = Math.min(8, 2 + shots);
      for (int i = 0; i < n; i++) {
        double t0 = rnd.nextDouble() * 0.35, ft = (t - t0) / 0.28;   // each ball flies in ~0.3 of the animation
        double ox = (rnd.nextDouble() - 0.5) * R * 0.7, oy = (rnd.nextDouble() - 0.5) * R * 0.5;
        double tx = (rnd.nextDouble() - 0.5) * R * 0.6, ty = (rnd.nextDouble() - 0.5) * R * 0.45;
        if (t > t0 && t < t0 + 0.5) puff(g, from.getX() + ox + dx * 0.08, from.getY() + oy + dy * 0.08, R * (0.22 + 0.45 * (t - t0)), (int) (215 * (1 - (t - t0) / 0.5)));   // powder smoke
        if (ft > 0 && ft < 1) {
          double x = from.getX() + ox + (dx + tx - ox) * ft, y = from.getY() + oy + (dy + ty - oy) * ft;
          double bx = x - dx / Math.hypot(dx, dy) * R * 0.4, by = y - dy / Math.hypot(dx, dy) * R * 0.4;
          g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
          g.setPaint(new GradientPaint((float) bx, (float) by, new Color(255, 230, 150, 0), (float) x, (float) y, new Color(255, 245, 200, 230)));
          g.draw(new Line2D.Double(bx, by, x, y));
        }
        if (ft >= 1 && ft < 2.2) puff(g, to.getX() + tx, to.getY() + ty + R * 0.15, R * 0.14 * (ft), (int) (170 * (2.2 - ft) / 1.2));   // dust at the target
      }
    } else if (kind == Kind.ROCKET) {
      int n = Math.min(3, 1 + shots / 2);
      for (int i = 0; i < n; i++) {
        double t0 = i * 0.09 + rnd.nextDouble() * 0.04, ft = (t - t0) / 0.5, phase = rnd.nextDouble() * 6;
        double tx = (rnd.nextDouble() - 0.5) * R * 0.6, ty = (rnd.nextDouble() - 0.5) * R * 0.4;
        if (t > t0 && t < t0 + 0.4) puff(g, from.getX() + dx * 0.05, from.getY() + dy * 0.05, R * (0.25 + 0.5 * (t - t0)), (int) (200 * (1 - (t - t0) / 0.4)));   // the frame's back-blast
        if (ft > 0 && ft < 1) {
          for (int k = 12; k >= 1; k--) {   // the trail: grey smoke behind, sparks nearer the head
            double fk = ft - k * 0.022; if (fk <= 0) continue;
            Point2D q = rocketAt(i, fk, R, tx, ty, phase);
            puff(g, q.getX(), q.getY(), R * 0.06 * (1 + k * 0.35), 150 - k * 10);
            if (k <= 6) { Random sp = new Random(seed + i * 131 + k + (long) (t * 40)); g.setColor(new Color(255, 150 + sp.nextInt(90), 40, 230 - k * 30));
              double ss = 3 + sp.nextDouble() * 3; g.fill(new Ellipse2D.Double(q.getX() + (sp.nextDouble() - 0.5) * R * 0.12 - ss / 2, q.getY() + (sp.nextDouble() - 0.5) * R * 0.12 - ss / 2, ss, ss)); }
          }
          Point2D h = rocketAt(i, ft, R, tx, ty, phase), b = rocketAt(i, Math.max(0, ft - 0.03), R, tx, ty, phase);
          g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); g.setColor(new Color(60, 45, 35));
          g.draw(new Line2D.Double(b.getX(), b.getY(), h.getX(), h.getY()));   // the rocket's case
          g.setColor(new Color(255, 230, 140, 240)); g.fill(new Ellipse2D.Double(b.getX() - 5, b.getY() - 5, 10, 10));   // its flame
        }
        if (ft >= 1 && ft < 2) {   // the shell bursts: a flash, sparks flung out, smoke
          double e = ft - 1;
          if (e < 0.3) { g.setColor(new Color(255, 225, 130, (int) (235 * (1 - e / 0.3)))); g.fill(new Ellipse2D.Double(to.getX() + tx - 32, to.getY() + ty - 32, 64, 64)); }
          if (e < 0.6) { g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); Random sp = new Random(seed + i);
            for (int k = 0; k < 14; k++) { double a = sp.nextDouble() * Math.PI * 2, r0 = R * 0.6 * e, r1 = r0 + R * 0.12; g.setColor(new Color(255, 190, 70, (int) (230 * (1 - e / 0.6))));
              g.draw(new Line2D.Double(to.getX() + tx + Math.cos(a) * r0, to.getY() + ty + Math.sin(a) * r0, to.getX() + tx + Math.cos(a) * r1, to.getY() + ty + Math.sin(a) * r1)); } }
          puff(g, to.getX() + tx, to.getY() + ty, R * (0.2 + 0.45 * e), (int) (205 * (1 - e)));
        }
      }
    } else if (kind == Kind.ROUNDSHOT) {
      int n = Math.min(3, 1 + shots / 2);
      for (int i = 0; i < n; i++) {
        double t0 = i * 0.12 + rnd.nextDouble() * 0.05, ft = (t - t0) / 0.45;
        double tx = (rnd.nextDouble() - 0.5) * R * 0.5, ty = (rnd.nextDouble() - 0.5) * R * 0.35;
        if (t > t0 && t < t0 + 0.6) puff(g, from.getX() + dx * 0.06, from.getY() + dy * 0.06, R * (0.3 + 0.6 * (t - t0)), (int) (225 * (1 - (t - t0) / 0.6)));
        if (ft > 0 && ft < 1) {
          double x = from.getX() + (dx + tx) * ft, y = from.getY() + (dy + ty) * ft - Math.sin(Math.PI * ft) * R * 0.6;   // low arc
          for (int k = 1; k <= 6; k++) {   // smoke trail
            double fk = Math.max(0, ft - k * 0.035), xk = from.getX() + (dx + tx) * fk, yk = from.getY() + (dy + ty) * fk - Math.sin(Math.PI * fk) * R * 0.6;
            puff(g, xk, yk, R * 0.09 * (1 + k * 0.3), 140 - k * 18);
          }
          g.setColor(new Color(25, 22, 20)); g.fill(new Ellipse2D.Double(x - 8, y - 8, 16, 16));
          g.setColor(new Color(255, 170, 60, 170)); g.fill(new Ellipse2D.Double(x - 4, y - 5, 7, 7));
        }
        if (ft >= 1 && ft < 2) {   // flash and earth burst
          double e = ft - 1;
          if (e < 0.25) { g.setColor(new Color(255, 220, 120, (int) (220 * (1 - e / 0.25)))); g.fill(new Ellipse2D.Double(to.getX() + tx - 26, to.getY() + ty - 26, 52, 52)); }
          puff(g, to.getX() + tx, to.getY() + ty, R * (0.2 + 0.5 * e), (int) (215 * (1 - e)));
        }
      }
    } else {   // melee: the attacker lunges in; dust, the files' fire and smoke where the lines meet
      if (dust && meleeDustOn && ViewOptions.on(ViewOptions.Opt.FIGURES) && t < 0.95) {
        // figures (Mark, 3 Nov 2026): dust kicked up as the attackers close and the lines meet, low and spreading
        double near = Math.min(1, t / 0.35);   // the lunge's progress
        int clouds = Math.min(12, 4 + shots);   // more dice, more dust (Mark, 4 Nov 2026)
        for (int i = 0; i < clouds; i++) {
          double f = 0.15 + 0.5 * (i / (double) Math.max(1, clouds - 1)) * near, ox = (rnd.nextDouble() - 0.5) * R * 0.9, oy = R * (0.28 + rnd.nextDouble() * 0.12);
          double age = Math.max(0, t - 0.05 - i * 0.03);
          if (age <= 0) continue;
          double r = R * (0.3 + 0.7 * Math.min(1, age / 0.6)), alpha = 185 * Math.max(0, 1 - age / 0.85);
          dust(g, from.getX() + dx * f + ox, from.getY() + dy * f + oy, r, (int) alpha);
        }
      }
      for (int side = 0; side < 2; side++) {   // the files firing as the lines close (infantry)
        if (!shotsOn || (side == 0 ? !fireA : !fireD)) continue;
        double bx = side == 0 ? from.getX() : to.getX(), by = side == 0 ? from.getY() : to.getY(), sx = side == 0 ? dx : -dx, sy = side == 0 ? dy : -dy, l = Math.max(1, Math.hypot(dx, dy));
        for (int i = 0, n = Math.min(10, 3 + shots); i < n; i++) {
          double t0 = (side == 0 ? 0.04 : 0.14) + rnd.nextDouble() * 0.36, e = (t - t0) / 0.07;
          double across = (rnd.nextDouble() - 0.5) * R * 0.8, fwd = R * 0.3;
          double fx = bx + sx / l * fwd - sy / l * across, fy = by + sy / l * fwd + sx / l * across;
          if (e > 0 && e < 1) { int al = (int) (240 * (1 - e)); g.setColor(new Color(255, 236, 160, al)); g.fill(new Ellipse2D.Double(fx - R * 0.07, fy - R * 0.05, R * 0.14, R * 0.1)); }
          if (e > 0 && e < 6) puff(g, fx + sx / l * R * 0.05 * e, fy + sy / l * R * 0.05 * e, R * (0.08 + 0.05 * e), (int) (190 * (1 - e / 6)));
        }
      }
      if (meleeDustOn && t > 0.3 && t < 0.7) {   // the lines meet: smoke only. No white spark streaks (Mark, 1 Dec 2026, Paul's MD15
        double mx = from.getX() + dx * 0.62, my = from.getY() + dy * 0.62;   // t10.5.336: banned, as CCA 0.1.213 dropped them)
        puff(g, mx, my + R * 0.1, (R * 0.55 * (t - 0.3) / 0.4 + R * 0.15) * (0.7 + 0.1 * Math.min(6, shots)), 130);
      }
    }
    // hits: a red pulse on the target, once per hit
    double hitT = kind == Kind.MELEE ? 0.5 : kind == Kind.ROUNDSHOT ? 0.55 : kind == Kind.ROCKET ? 0.6 : 0.4;
    for (int i = 0; i < hits; i++) {
      double e = (t - hitT - i * 0.12) / 0.3;
      if (e > 0 && e < 1) {
        g.setColor(new Color(220, 30, 20, (int) (200 * (1 - e))));
        g.setStroke(new BasicStroke(8f));
        double r = R * (0.45 + 0.4 * e);
        g.draw(new Ellipse2D.Double(to.getX() - r, to.getY() - r * 0.8, 2 * r, 1.6 * r));
      }
    }
    g.setStroke(old);
  }

  /** A flat, earth-coloured dust cloud at ground level. */
  static void dust(Graphics2D g, double x, double y, double r, int alpha) {
    if (alpha <= 0 || r <= 0) return;
    java.awt.geom.AffineTransform at = g.getTransform();
    g.translate(x, y); g.scale(1, 0.55);
    g.setPaint(new RadialGradientPaint(new Point2D.Double(0, 0), (float) r, new float[] { 0f, 1f },
        new Color[] { new Color(186, 160, 112, Math.min(255, alpha)), new Color(186, 160, 112, 0) }));
    g.fill(new Ellipse2D.Double(-r, -r, 2 * r, 2 * r));
    g.setTransform(at);
  }
  static void puff(Graphics2D g, double x, double y, double r, int alpha) {
    if (alpha <= 0 || r <= 0) return;
    g.setPaint(new RadialGradientPaint(new Point2D.Double(x, y), (float) r, new float[] { 0f, 1f },
        new Color[] { new Color(235, 235, 228, Math.min(255, alpha)), new Color(235, 235, 228, 0) }));
    g.fill(new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r));
  }
}

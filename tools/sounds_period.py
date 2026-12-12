#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Period sounds from real CC0 recordings, in place of the synthesised musket, cannon and melee (Mark, 17 Nov 2026:
"improve our sounds ... try and find more period appropriate sounds").

Sources (all CC0, from OpenGameArt.org; module/SOUND_CREDITS.txt names them):
  Black Powder.wav                      "Gunshots" by kurt: six black-powder shots
  cannon_fire_0.ogg                     "Cannon fire" by Thimras: a sailing-ship cannon
  medieval_sfx_weapon_on_weapon_*.7z    "Medieval Sound Effects: Weapon impacts" (Still North Media, posted by MedicineStorm):
                                        real blade-on-blade recordings, the sabre ones used
  crowd_shouting_0.ogg                  "Crowd shouting/speaking ambience" by StarNinjas

Usage: sounds_period.py <dir holding the sources (the .7z unpacked beside them)> <out dir>
Also (Mark, 18 Nov 2026, "infantry melee, cav melee, combined arms"):
  snd_gallop.wav                        the module's own horse strides (module/SOUND_CREDITS.txt)
  snd_melee_small.wav, snd_melee_large.wav  the module's own synthesised infantry melee (tools/sounds_melee_2026-11-03.py)
  (no voices or horse calls: Mark, 18 Nov 2026)
Writes (44.1 kHz mono, 16-bit, the same each run): snd_musket, snd_musket_1 ... _6 (by the attack's dice), snd_cannon, snd_canister, snd_grand_battery,
snd_inf_melee_small/large, snd_cav_melee_small/large, snd_cav_vs_inf, snd_cav_vs_square, snd_combined_inf/cav,
snd_battle_back_inf.
"""
import glob, os, subprocess, sys, wave
import numpy as np
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'core', 'tools', 'sounds'))
try:
    from soundkit import massed   # core's kit (cc-ue-core #152), once synced
except ImportError:
    sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'cc-ue-core', 'tools', 'sounds')); from soundkit import massed

SR = 44100

def load(f):
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', f, '-ac', '1', '-ar', str(SR), '-f', 'f32le', '-'], capture_output=True, check=True).stdout
    x = np.frombuffer(raw, dtype=np.float32).astype(np.float64)
    return x / max(1e-9, np.abs(x).max())

def onsets(x, gap=0.25, rel=0.3):
    env = np.convolve(np.abs(x), np.ones(441) / 441, 'same'); th = rel * env.max(); out = []; last = -1e9
    for i in range(1, len(env)):
        if env[i] >= th and env[i - 1] < th and i - last > gap * SR: out.append(i); last = i
    return out

def seg(x, at, before=0.02, length=0.6):
    a = max(0, at - int(before * SR)); s = x[a:a + int(length * SR)].copy()
    n = min(len(s), int(0.08 * SR)); s[-n:] *= np.linspace(1, 0, n)   # no click at the cut
    return s

def pitch(s, f):   # resampled: f > 1 higher and shorter
    idx = np.arange(0, len(s) - 1, f); return np.interp(idx, np.arange(len(s)), s)

def mix(length, parts):
    out = np.zeros(int(length * SR))
    for s, at, g in parts:
        i = int(at * SR); n = min(len(s), len(out) - i)
        if n > 0: out[i:i + n] += g * s[:n]
    return out

def finish(x, peak=0.85, fade=0.35):
    n = int(fade * SR); x[-n:] *= np.linspace(1, 0, n) ** 2
    return x * (peak / max(1e-9, np.abs(x).max()))

def save(out, name, x):
    with wave.open(os.path.join(out, 'snd_' + name + '.wav'), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype('<i2').tobytes())

def trim(x, rel=0.08):   # from where the sound starts (a recording's lead-in of silence taken off)
    env = np.convolve(np.abs(x), np.ones(441) / 441, 'same'); i = int(np.argmax(env > rel * env.max()))
    return x[max(0, i - 200):].copy()

def hp(x, f):   # a gentle high-pass (one pole), for a brighter, sharper shot
    a = np.exp(-2 * np.pi * f / SR); y = np.zeros_like(x); prev_x = prev_y = 0.0
    for i in range(len(x)): y[i] = a * (prev_y + x[i] - prev_x); prev_x = x[i]; prev_y = y[i]
    return y

def main():
    src, out = sys.argv[1], sys.argv[2]; os.makedirs(out, exist_ok=True)
    rng = np.random.default_rng(1812)
    def one(f): return load(os.path.join(src, f))
    def pool(pattern, length, gap=0.3):
        l = []
        for f in sorted(glob.glob(os.path.join(src, '**', pattern), recursive=True)):
            x = load(f); l += [seg(x, o, length=length) for o in onsets(x, gap=gap)]
        return l
    pick = lambda l: l[rng.integers(len(l))]
    # fire
    bp = one('Black Powder.wav')
    shots = [seg(bp, o, length=0.65) for o in onsets(bp, gap=0.4)]
    def volley(n, spread, length=1.6):
        return mix(length, [(pitch(shots[k % len(shots)], rng.uniform(0.93, 1.05)), 0.02 + rng.uniform(0, spread) * (k > 0), rng.uniform(0.55, 1.0)) for k in range(n)])
    # a battalion's volley (Mark, 18 Nov 2026: "is this really representative of 150-200 muskets?"): many shots on one
    # word of command, the far end of the line duller, the mass's low boom and the echo (core tools/sounds/soundkit.py,
    # massed); scaled by the attack's dice, 70 shots for one die to 210 for six or more. One die is still a whole line.
    volley(7, 0.38)   # (the draws the first musket made: the melees stay as Mark heard them on 18 Nov)
    keep = rng.bit_generator.state   # (the other sounds stay as they were: the volleys draw on their own)
    ms = [trim(seg(bp, o, length=0.9)) for o in onsets(bp, gap=0.4)]
    # four dice or more by ranks (Mark, 18 Nov 2026: "volley by ranks is a good call"): the front rank, then the second
    # a moment later, the shots shared between them
    for d, (n, attack, strag, tail) in enumerate(((70, 0.22, 0.35, 0.8), (95, 0.24, 0.4, 0.9), (120, 0.26, 0.45, 1.0), (150, 0.28, 0.5, 1.1), (180, 0.30, 0.55, 1.2), (210, 0.32, 0.6, 1.3)), start=1):
        if d < 4: save(out, 'musket_%d' % d, massed(ms, n, attack, strag, tail, rng)); continue
        a = massed(ms, int(n * 0.55), 0.22, 0.3, 0.6, rng); b = massed(ms, int(n * 0.5), 0.24, 0.3, tail, rng)
        save(out, 'musket_%d' % d, finish(mix(len(a) / SR + 0.9, [(a, 0, 1.0), (b, 0.85, 0.85)]), peak=0.9, fade=0.9))
    save(out, 'musket', massed(ms, 120, 0.26, 0.45, 1.0, rng))
    rng.bit_generator.state = keep
    c = one('cannon_fire_0.ogg')
    cannon = c[:int(2.2 * SR)].copy()
    save(out, 'cannon', finish(cannon.copy(), peak=0.9, fade=0.6))
    # canister: the same gun, shorter and sharper (Combined Arms' artillery)
    can = hp(c[:int(1.3 * SR)].copy(), 120); can = can * np.exp(-np.arange(len(can)) / (0.45 * SR))
    save(out, 'canister', finish(can, peak=0.9, fade=0.3))
    # Grand Battery: one gun for each battery, staggered
    save(out, 'grand_battery', finish(mix(3.0, [(pitch(cannon, f), t, g) for t, f, g in ((0.0, 1.0, 1.0), (0.42, 0.95, 0.85), (0.95, 1.04, 0.8))]), peak=0.9, fade=0.7))
    # the pieces of a melee
    sab = pool('*Sabre*Blade*.wav', 0.38)                                   # sabre on blade
    bay = pool('*Spear*Haft*.wav', 0.34) + pool('*Spear*Blade on Haft*.wav', 0.34)   # bayonet and musket stock: blade on wood, wood on wood
    # no voices and no horse calls (Mark, 18 Nov 2026: "the voices and the neighs are more like weird puking noises ...
    # maybe even remove them"): the fight is heard in its weapons, and cavalry in its hooves (the module's own gallop)
    hooves = one('snd_gallop.wav')
    def melee(length, clashes, hits, shots_n=0, head=0.0, gain=(0.6, 1.0)):
        parts = []; t = 0.03 + head
        for k in range(clashes):
            parts.append((pitch(pick(hits), rng.uniform(0.95, 1.06)), t, rng.uniform(*gain)))
            t += rng.uniform(0.12, 0.30) * (1.5 if clashes <= 3 else 1)
        for k in range(shots_n): parts.append((pitch(pick(shots), rng.uniform(0.95, 1.05)), rng.uniform(head + 0.1, max(head + 0.2, length - 0.6)), rng.uniform(0.25, 0.45)))
        return mix(length, parts)
    # infantry: bayonets and musket stocks, and fire (Mark, 18 Nov 2026: infantry "stay stationary in a melee and fire"):
    # ragged bursts from the files at close range under the clashes (their own generator: the clashes stay as they were)
    frng = np.random.default_rng(1813)
    def fire(n, at, g): return (massed(ms, n, 0.55, 0.35, 0.3, frng, late=0.3, body=1.5), at, g)
    # the clashes are the module's own synthesised melee (snd_melee_small/large, chosen 3 Nov 2026): Mark, 18 Nov 2026, "the
    # synthesised infantry melee sounds are better than the proposed"; the recorded clashes are kept for cavalry
    for name, synth, bursts in (('inf_melee_small', 'snd_melee_small.wav', ((16, 0.0, 0.7),)), ('inf_melee_large', 'snd_melee_large.wav', ((24, 0.0, 0.75), (16, 0.95, 0.6)))):
        sy = trim(one(synth)); length = max(2.0, len(sy) / SR + 0.2) + 0.4 * (len(bursts) - 1)
        save(out, name, finish(mix(length, [(sy, 0.05, 1.0)] + [fire(*b) for b in bursts])))
    # cavalry: the hooves coming in, then sabres on sabres
    for name, length, clashes in (('cav_melee_small', 2.0, 3), ('cav_melee_large', 2.4, 8)):
        save(out, name, finish(mix(length, [(hooves[:int(1.0 * SR)] * np.linspace(1, 0.2, int(1.0 * SR)), 0.0, 0.5), (melee(length - 0.4, clashes, sab), 0.4, 1.0)])))
    # cavalry against infantry: sabres from the riders, bayonets and the infantry firing back
    save(out, 'cav_vs_inf', finish(mix(2.2, [(hooves[:int(1.0 * SR)] * np.linspace(1, 0.2, int(1.0 * SR)), 0, 0.5), (melee(1.8, 5, sab + bay, 3), 0.4, 1.0), fire(14, 0.35, 0.6)])))
    # cavalry against a square: the square's fire, a few strokes that do not get in
    save(out, 'cav_vs_square', finish(mix(2.4, [(hooves[:int(1.2 * SR)] * np.linspace(1, 0.3, int(1.2 * SR)), 0.0, 0.45), (volley(5, 0.5, 1.2), 0.3, 1.0), (melee(1.3, 2, sab, gain=(0.4, 0.6)), 1.0, 1.0)])))
    # Combined Arms: the guns' canister first, then the charge
    save(out, 'combined_inf', finish(mix(3.0, [(can, 0, 1.0), (trim(load(os.path.join(out, 'snd_inf_melee_large.wav'))), 0.6, 0.95)])))
    save(out, 'combined_cav', finish(mix(3.0, [(can, 0, 1.0), (trim(load(os.path.join(out, 'snd_cav_melee_large.wav'))), 0.6, 0.95)])))
    # a battle back: the defender's own sound, shorter and quieter
    bb = load(os.path.join(out, 'snd_inf_melee_small.wav'))[:int(1.4 * SR)].copy()
    save(out, 'battle_back_inf', finish(bb, peak=0.62))

if __name__ == '__main__':
    main()

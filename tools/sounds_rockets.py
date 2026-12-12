#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Congreve rocket candidates for the British Rocket Battery (Mark, 20 Nov 2026: "Rockets will need their own sound
effect. auditions open."). Synthesised (no recordings, so nothing to credit); the burst of D borrows the module's own
cannon (art/snd_cannon.wav, from the CC0 "Cannon fire" by Thimras), shortened and thinned.

  A  launch: a hiss rising to a roaring whoosh that fades away downrange, a dull thump far off
  B  sputter: an uneven, crackling black-powder motor, wavering as it flies, a sharp crack at the end
  C  salvo: three rockets off the frame a beat apart, whooshes overlapping, no burst
  D  screamer: a shrill whistling streak (the rockets' famous screech) and the burst of a shell
  E  Congreve, from the accounts (Mark, 20 Nov 2026): a loud rushing roar and hiss at launch, then an erratic whizzing,
     screaming flight that wavers, ending in a shell burst (A's start, D's end)
  F  E tamed (Mark, 20 Nov 2026: "the middle bit is too crazy"): the same launch and burst, the flight a steady
     rushing whoosh that falls a little in pitch as it goes, no tumbling scream

Usage: sounds_rockets.py <art dir with snd_cannon.wav> <out dir>   (writes rocket_A.wav ... rocket_F.wav; the one Mark
picks is copied to art/snd_rocket.wav). 44.1 kHz mono 16-bit; the same each run (fixed seed).
"""
import os, sys, wave
import numpy as np

SR = 44100
rng = np.random.default_rng(1815)

def noise(n): return rng.standard_normal(n)
def lowpass(x, a):   # one-pole, a in (0,1): smaller is darker; a may be an array (a sweep)
    y = np.empty_like(x); s = 0.0; a = np.broadcast_to(a, x.shape)
    for i in range(len(x)): s += a[i] * (x[i] - s); y[i] = s
    return y
def band(x, lo, hi): return lowpass(x, hi) - lowpass(x, lo)
def env(n, attack, release):
    t = np.arange(n) / SR; e = np.minimum(1, t / max(attack, 1e-4)); return e * np.exp(-t / release)
def at(total, x, t0, g=1.0):
    i = int(t0 * SR); total[i:i + len(x)] += g * x[:max(0, len(total) - i)]
def thump(dur=0.6, f=55):
    n = int(dur * SR); t = np.arange(n) / SR
    return (np.sin(2 * np.pi * f * t * (1 - 0.3 * t)) * np.exp(-t / 0.12) + 0.5 * lowpass(noise(n), 0.05) * np.exp(-t / 0.08))
def crack(dur=0.35):
    n = int(dur * SR); return band(noise(n), 0.05, 0.6) * np.exp(-np.arange(n) / SR / 0.04) * 2.5
def whoosh(dur, rise=0.25, bright=(0.03, 0.35), wobble=0.0, crackle=0.0):
    n = int(dur * SR); t = np.arange(n) / SR
    sweep = np.interp(t, [0, rise, dur], [bright[0], bright[1], bright[0] * 1.5])
    if wobble: sweep = sweep * (1 + wobble * np.sin(2 * np.pi * 7 * t + rng.random() * 6))
    x = lowpass(noise(n), np.clip(sweep, 0.005, 0.95))
    a = np.minimum(1, t / rise) * np.exp(-np.maximum(0, t - rise) / (dur * 0.45))
    x = x * a
    if crackle:
        c = (rng.random(n) < crackle * a) * rng.standard_normal(n) * 2
        x += lowpass(c, 0.5) * a
    return x
def whistle(dur, f0=2600, f1=1500):
    n = int(dur * SR); t = np.arange(n) / SR; f = np.interp(t, [0, dur], [f0, f1])
    ph = 2 * np.pi * np.cumsum(f * (1 + 0.004 * np.sin(2 * np.pi * 9 * t))) / SR
    a = np.minimum(1, t / 0.08) * np.exp(-np.maximum(0, t - 0.3) / (dur * 0.5))
    return (0.6 * np.sin(ph) + 0.25 * np.sin(2 * ph)) * a + 0.4 * whoosh(dur, 0.1, (0.05, 0.4))[:n]
def load(path):
    with wave.open(path) as w:
        x = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16).astype(np.float64)
        if w.getnchannels() > 1: x = x.reshape(-1, w.getnchannels()).mean(axis=1)
    return x / max(1, np.abs(x).max())
def save(path, x):
    x = x / max(1e-9, np.abs(x).max()) * 0.89
    fade = int(0.05 * SR); x[-fade:] *= np.linspace(1, 0, fade)
    with wave.open(path, 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x * 32767).astype(np.int16).tobytes())

def main(art, out):
    os.makedirs(out, exist_ok=True)
    a = np.zeros(int(2.4 * SR)); at(a, whoosh(1.9, 0.3, (0.02, 0.3)), 0.0); at(a, thump(0.6, 50), 1.75, 0.35)
    save(os.path.join(out, 'rocket_A.wav'), a)
    b = np.zeros(int(2.3 * SR)); at(b, whoosh(1.8, 0.15, (0.04, 0.45), wobble=0.35, crackle=0.004), 0.0); at(b, crack(), 1.8, 0.8)
    save(os.path.join(out, 'rocket_B.wav'), b)
    c = np.zeros(int(2.6 * SR))
    for i, t0 in enumerate((0.0, 0.32, 0.6)): at(c, whoosh(1.7, 0.2, (0.02 + 0.01 * i, 0.3 + 0.05 * i), wobble=0.15), t0, 1 - 0.15 * i)
    save(os.path.join(out, 'rocket_C.wav'), c)
    d = np.zeros(int(2.6 * SR)); at(d, whistle(1.7), 0.0, 0.8)
    try:
        cn = load(os.path.join(art, 'snd_cannon.wav'))[: int(0.8 * SR)]
        cn = (cn - lowpass(cn, 0.02)) * np.exp(-np.arange(len(cn)) / SR / 0.25)   # thinner and shorter: a shell, not the gun
    except Exception:
        cn = thump(0.8, 70)
    at(d, cn, 1.65, 0.9)
    save(os.path.join(out, 'rocket_D.wav'), d)
    e = np.zeros(int(3.0 * SR))
    pk = lambda x: x / max(1e-9, np.abs(x).max())
    at(e, pk(whoosh(0.9, 0.08, (0.05, 0.6))), 0.0, 0.8)                    # the launch: a rushing roar and hiss off the frame
    at(e, pk(lowpass(noise(int(0.5 * SR)), 0.03) * env(int(0.5 * SR), 0.01, 0.15)), 0.0, 0.6)   # the motor's first bark
    n = int(1.9 * SR); t = np.arange(n) / SR                            # the flight: a whizzing scream, wavering as it tumbles
    f = 1900 + 500 * np.sin(2 * np.pi * 3.1 * t) + 250 * np.sin(2 * np.pi * 7.7 * t + 1) - 300 * t
    ph = 2 * np.pi * np.cumsum(f) / SR
    am = (0.55 + 0.45 * np.abs(np.sin(2 * np.pi * 2.3 * t + 0.4))) * np.minimum(1, t / 0.15) * np.exp(-t / 1.6)
    scream = (0.5 * np.sin(ph) + 0.2 * np.sin(2 * ph)) * am
    fizz = whoosh(1.9, 0.1, (0.08, 0.5), wobble=0.5, crackle=0.003)[:n] * 0.8
    at(e, pk(scream + fizz), 0.35, 0.55)
    try: burst = load(os.path.join(art, 'snd_cannon.wav'))[: int(0.9 * SR)] * np.exp(-np.arange(int(0.9 * SR)) / SR / 0.35)
    except Exception: burst = thump(0.9, 60)
    at(e, pk(burst), 2.15, 1.0)                                                 # the shell bursts
    save(os.path.join(out, 'rocket_E.wav'), e)
    f = np.zeros(int(3.0 * SR))
    at(f, pk(whoosh(0.9, 0.08, (0.05, 0.6))), 0.0, 0.8)
    at(f, pk(lowpass(noise(int(0.5 * SR)), 0.03) * env(int(0.5 * SR), 0.01, 0.15)), 0.0, 0.6)
    n = int(1.9 * SR); t = np.arange(n) / SR                            # the flight: steady, a gentle fall in pitch
    ph = 2 * np.pi * np.cumsum(1500 - 250 * t) / SR
    am = np.minimum(1, t / 0.2) * np.exp(-t / 1.4)
    tone = 0.18 * np.sin(ph) * am
    rush = whoosh(1.9, 0.15, (0.06, 0.4))[:n]
    at(f, pk(rush + tone), 0.35, 0.5)
    at(f, pk(burst), 2.15, 1.0)
    save(os.path.join(out, 'rocket_F.wav'), f)
    print('rocket candidates written to', out)

if __name__ == '__main__':
    if len(sys.argv) != 3: sys.exit(__doc__)
    main(*sys.argv[1:])

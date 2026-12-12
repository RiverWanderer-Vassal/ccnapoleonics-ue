# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Synthesise the battlefield sound effects (no samples needed): python3 sounds.py <art dir>
Musket volley (crackle of shots + rolling echo), cannon (low boom + whistle-free rumble), cavalry gallop
(irregular hoof thuds, non-musical), marching infantry (soft tramp), artillery limbers (wheel rumble),
melee (metal clashes over a scuffle), drum (turn start / form square), bugle (Victory Banner), elimination
(collapse thud). Deterministic (fixed seeds) so builds are reproducible."""
import sys, os, wave
import numpy as np
from scipy.signal import butter, lfilter

SR = 44100
OUT = sys.argv[1]
rng = np.random.default_rng(1815)

def lp(x, f, o=4): b, a = butter(o, f / (SR / 2), 'low'); return lfilter(b, a, x)
def hp(x, f, o=2): b, a = butter(o, f / (SR / 2), 'high'); return lfilter(b, a, x)
def bp(x, f1, f2, o=2): b, a = butter(o, [f1 / (SR / 2), f2 / (SR / 2)], 'band'); return lfilter(b, a, x)
def env(n, a, d): t = np.arange(n) / SR; return (1 - np.exp(-t / max(a, 1e-4))) * np.exp(-t / d)
def secs(s): return np.zeros(int(s * SR))
def add(buf, x, at):
    i = int(at * SR); j = min(len(buf), i + len(x)); buf[i:j] += x[:j - i]
def reverb(x, decay=0.35, delays=(0.031, 0.047, 0.071, 0.113, 0.167)):
    y = x.copy()
    for k, d in enumerate(delays):
        n = int(d * SR); g = decay ** (k + 1)
        y[n:] += g * lp(x, 2500)[:-n]
    return y
def save(name, x, gain=0.8):
    x = x / (np.max(np.abs(x)) + 1e-9) * gain
    pcm = (x * 32767).astype(np.int16)
    with wave.open(os.path.join(OUT, 'snd_' + name + '.wav'), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(pcm.tobytes())

def shot(dur=0.35, bright=1.0):
    n = int(dur * SR); s = rng.standard_normal(n)
    crack = hp(s, 900) * env(n, 0.0005, 0.018) * bright
    body = lp(s, 700) * env(n, 0.002, 0.09) * 1.4
    return crack + body

def musket():
    b = secs(1.6)
    for k in range(int(rng.integers(9, 14))):            # a ragged volley
        add(b, shot(bright=rng.uniform(0.6, 1.2)) * rng.uniform(0.5, 1.0), 0.02 + abs(rng.normal(0.12, 0.09)))
    roll = lp(rng.standard_normal(len(b)), 300) * env(len(b), 0.05, 0.45) * 0.5
    return reverb(b + roll)

def cannon():
    b = secs(2.2); n = len(b); t = np.arange(n) / SR
    boom = lp(rng.standard_normal(n), 140, 4) * env(n, 0.003, 0.5) * 4
    thump = np.sin(2 * np.pi * (55 * t - 8 * t * t)) * env(n, 0.002, 0.25) * 1.5
    crack = hp(rng.standard_normal(n), 1200) * env(n, 0.0004, 0.03) * 0.8
    return reverb(boom + thump + crack, 0.45, (0.06, 0.11, 0.19, 0.31))

def hoof():
    n = int(0.12 * SR); t = np.arange(n) / SR
    return (lp(rng.standard_normal(n), 380) * 1.3 + np.sin(2 * np.pi * 90 * t) * 0.6) * env(n, 0.001, 0.025)

def gallop(dur=1.6):
    b = secs(dur); at = 0.0
    while at < dur - 0.15:                                # irregular 3-beat gait from several horses
        for h in range(3):
            for k in range(3): add(b, hoof() * rng.uniform(0.5, 1.0), at + k * rng.uniform(0.06, 0.09) + h * rng.uniform(0, 0.05))
        at += rng.uniform(0.22, 0.3)
    dust = lp(rng.standard_normal(len(b)), 500) * 0.08
    fade = np.minimum(1, np.minimum(np.arange(len(b)) / (0.25 * SR), (len(b) - np.arange(len(b))) / (0.3 * SR)))
    return (b + dust) * fade

def tramp(dur=1.3):
    b = secs(dur); at = 0.0
    while at < dur - 0.1:
        n = int(0.09 * SR); step = lp(rng.standard_normal(n), 900) * env(n, 0.002, 0.03)
        for k in range(6): add(b, step * rng.uniform(0.3, 0.7), at + rng.uniform(0, 0.05))
        at += 0.42
    fade = np.minimum(1, (len(b) - np.arange(len(b))) / (0.3 * SR))
    return b * fade

def wheels(dur=1.4):
    n = int(dur * SR); t = np.arange(n) / SR
    rumble = lp(rng.standard_normal(n), 160) * (0.7 + 0.3 * np.sin(2 * np.pi * 3.1 * t))
    clank = secs(dur)
    for k in range(6): m = int(0.05 * SR); add(clank, bp(rng.standard_normal(m), 1500, 4000) * env(m, 0.001, 0.01) * 0.4, rng.uniform(0, dur - 0.1))
    fade = np.minimum(1, np.minimum(t / 0.2, (dur - t) / 0.3))
    return (rumble + clank) * fade

def clang(f0):
    n = int(0.45 * SR); t = np.arange(n) / SR
    tone = sum(np.sin(2 * np.pi * f0 * r * t) * a for r, a in ((1, 1), (2.76, 0.6), (5.4, 0.35), (8.9, 0.2)))
    return (tone * env(n, 0.0005, 0.08) + hp(rng.standard_normal(n), 3000) * env(n, 0.0003, 0.01)) * 0.5

def melee():
    b = secs(1.5)
    for k in range(7): add(b, clang(rng.uniform(900, 1700)) * rng.uniform(0.4, 1.0), rng.uniform(0.05, 1.1))
    scuffle = lp(rng.standard_normal(len(b)), 1200) * env(len(b), 0.05, 0.6) * 0.25
    return reverb(b + scuffle, 0.25)

def drum(rolls=True):
    b = secs(1.4)
    def hit(a):
        n = int(0.18 * SR); t = np.arange(n) / SR
        return (np.sin(2 * np.pi * 190 * t) * 0.5 + bp(rng.standard_normal(n), 1500, 6000) * 0.8) * env(n, 0.0005, 0.05) * a
    if rolls:
        for k in range(18): add(b, hit(0.25 + 0.04 * k), 0.035 * k)
        add(b, hit(1.6), 0.7)
    else:
        for k, (at, a) in enumerate(((0, 1), (0.18, 0.6), (0.3, 0.6), (0.48, 1.2))): add(b, hit(a), at)
    return reverb(b, 0.2)

def bugle():
    notes = [(392, 0.16), (523, 0.16), (659, 0.16), (784, 0.5)]   # G C E G — a short call
    b = secs(1.3); at = 0.0
    for f, d in notes:
        n = int(d * SR); t = np.arange(n) / SR
        vib = 1 + 0.004 * np.sin(2 * np.pi * 5.5 * t)
        tone = sum(np.sin(2 * np.pi * f * h * t * vib) * a for h, a in ((1, 1), (2, 0.55), (3, 0.35), (4, 0.2), (5, 0.12)))
        e = np.minimum(1, t / 0.02) * np.minimum(1, (d - t) / 0.04)
        add(b, tone * e * 0.35, at); at += d + 0.02
    return reverb(b, 0.3)

def collapse():
    b = secs(1.0); n = len(b)
    add(b, lp(rng.standard_normal(n), 250) * env(n, 0.003, 0.18) * 1.5, 0)
    for k in range(5): m = int(0.1 * SR); add(b, lp(rng.standard_normal(m), 800) * env(m, 0.001, 0.03) * 0.5, 0.08 + 0.09 * k)
    return reverb(b, 0.3)

os.makedirs(OUT, exist_ok=True)
save('musket', musket()); save('cannon', cannon(), 0.9); save('melee', melee(), 0.75); save('bugle', bugle(), 0.42); save('collapse', collapse(), 0.7)
print('ok')

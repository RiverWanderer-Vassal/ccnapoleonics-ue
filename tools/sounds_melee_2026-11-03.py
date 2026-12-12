# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
# The two infantry melee sounds Mark chose on 3 Nov 2026 (art/snd_melee_small.wav = sample A, art/snd_melee_large.wav = sample B)
# were rendered by this script (melee2, melee3) and are kept as rendered; re-running it needs the output directory as cwd.
import sys, os
sys.argv = ['x', os.getcwd()]
src = open('/home/claude/ccnue/tools/sounds.py').read().split("os.makedirs(OUT")[0]
exec(src)
def wheels_fast(dur=1.4):
    n = int(dur * SR); t = np.arange(n) / SR
    # a quicker, higher-pitched rumble: lighter guns at the trot
    rumble = lp(rng.standard_normal(n), 260) * (0.7 + 0.3 * np.sin(2 * np.pi * 6.2 * t))
    clank = secs(dur)
    for k in range(11): m = int(0.04 * SR); add(clank, bp(rng.standard_normal(m), 1800, 5000) * env(m, 0.001, 0.008) * 0.35, rng.uniform(0, dur - 0.1))
    fade = np.minimum(1, np.minimum(t / 0.15, (dur - t) / 0.3))
    return (rumble + clank) * fade
def canter(dur=1.4, horses=2, gap=(0.30, 0.36), level=0.7):
    b = secs(dur); at = 0.0
    while at < dur - 0.15:
        for h in range(horses):
            for k in range(3): add(b, hoof() * rng.uniform(0.4, 0.9) * level, at + k * rng.uniform(0.07, 0.1) + h * rng.uniform(0, 0.06))
        at += rng.uniform(*gap)
    fade = np.minimum(1, np.minimum(np.arange(len(b)) / (0.2 * SR), (len(b) - np.arange(len(b))) / (0.3 * SR)))
    return b * fade
def horse_artillery():
    w = wheels_fast(1.4); c = canter(1.4, 2, (0.30, 0.36), 0.55)
    return w / (np.max(np.abs(w)) + 1e-9) + c / (np.max(np.abs(c)) + 1e-9) * 0.75
def rockets():
    # between horse artillery and cavalry: a light cart's rattle under a stronger canter
    w = wheels_fast(1.4) * 0.5; c = canter(1.4, 3, (0.26, 0.32), 0.8)
    return w / (np.max(np.abs(w)) + 1e-9) * 0.45 + c / (np.max(np.abs(c)) + 1e-9)
def knock(f0, dur=0.12):
    n = int(dur * SR)
    return bp(rng.standard_normal(n), f0 * 0.7, f0 * 1.6) * env(n, 0.0008, 0.02)
def melee2():
    # infantry melee: a shouting mass (formant-filtered noise), musket-butt and bayonet knocks, a few close shots, no ringing tones
    b = secs(1.8); n = len(b); t = np.arange(n) / SR
    roar = np.zeros(n)
    for f in (420, 700, 1100):   # vowel-ish formants, swelling and falling like a yell
        roar += bp(rng.standard_normal(n), f * 0.85, f * 1.15) * (0.6 + 0.4 * np.sin(2 * np.pi * rng.uniform(1.5, 3) * t + rng.uniform(0, 6)))
    roar *= env(n, 0.15, 1.0) * 0.5
    hits = secs(1.8)
    for k in range(26): add(hits, knock(rng.uniform(250, 900)) * rng.uniform(0.3, 1.0), rng.uniform(0.05, 1.5))
    for k in range(4): add(hits, shot(bright=0.7) * rng.uniform(0.3, 0.6), rng.uniform(0.1, 1.3))
    tramp_ = lp(rng.standard_normal(n), 300) * env(n, 0.05, 0.8) * 0.4
    return reverb(roar + hits + tramp_, 0.25)
def melee3():
    # as melee2, with less shouting and more scuffle
    b = secs(1.8); n = len(b); t = np.arange(n) / SR
    roar = sum(bp(rng.standard_normal(n), f * 0.85, f * 1.15) for f in (380, 650)) * env(n, 0.2, 0.9) * 0.25
    hits = secs(1.8)
    for k in range(34): add(hits, knock(rng.uniform(200, 700), 0.1) * rng.uniform(0.3, 1.0), rng.uniform(0.05, 1.55))
    for k in range(6): add(hits, shot(bright=0.6) * rng.uniform(0.25, 0.5), rng.uniform(0.1, 1.4))
    scuffle = lp(rng.standard_normal(n), 900) * env(n, 0.05, 0.7) * 0.35
    return reverb(roar + hits + scuffle, 0.22)
save('horse_artillery_sample', horse_artillery(), 0.8)
save('rockets_sample', rockets(), 0.8)
save('melee_sample_A', melee2(), 0.8)
save('melee_sample_B', melee3(), 0.8)
save('foot_artillery_current', wheels(), 0.8)
save('melee_current', melee(), 0.75)

# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Movement sounds from CC0 recordings (OpenGameArt): infantry drums, cavalry gallop, artillery limbers.
python3 sounds_real.py <dir with snare.wav best_snare_0.wav grass.wav ground.wav> <art dir>
Sources (CC0): snare.ogg / best_snare_0.mp3 (Spring Spring, OpenGameArt CC0 audio); grass / ground horse gallop strides
(congusbongus 'Horse gallop on different surfaces', OpenGameArt, from Freesound CC0 recordings by StephenSaldanha and D4XX)."""
import sys, os, wave
import numpy as np
from scipy.signal import butter, lfilter
SR = 44100
SRC, OUT = sys.argv[1], sys.argv[2]
rng = np.random.default_rng(1812)
def load(n):
    with wave.open(os.path.join(SRC, n)) as w: a = np.frombuffer(w.readframes(w.getnframes()), np.int16).astype(float) / 32768
    return a
def lp(x, f): b, a = butter(4, f / (SR / 2), 'low'); return lfilter(b, a, x)
def save(name, x, gain=0.8):
    x = x / (np.max(np.abs(x)) + 1e-9) * gain
    with wave.open(os.path.join(OUT, 'snd_' + name + '.wav'), 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x * 32767).astype(np.int16).tobytes())
def add(buf, x, at):
    i = int(at * SR); j = min(len(buf), i + len(x)); buf[i:j] += x[:j - i]
def fade(x, a=0.03, b=0.25):
    n = len(x); t = np.arange(n) / SR; return x * np.minimum(1, np.minimum(t / a, (n / SR - t) / b))

snare = load('snare.wav'); snare2 = load('best_snare_0.wav')
def hit(v, which=0):
    s = (snare if which == 0 else snare2) * v
    return s * (1 + rng.normal(0, 0.03))
# infantry: a slow march on the drum (about 110 paces a minute): steady beats, a flam on the accents, and the last
# beat left to ring out (no rolls: a fast roll at the end sounded hurried)
def drums():
    beat = 0.545; b = np.zeros(int(2.75 * SR))
    pattern = [(0, 1.0, 'flam'), (1, 0.55, ''), (2, 0.85, 'flam'), (3, 0.5, ''), (4, 0.95, 'flam')]
    for k, v, kind in pattern:
        t = 0.05 + k * beat
        if kind == 'flam': add(b, hit(v * 0.35, 1), t - 0.03)
        add(b, hit(v, 0 if k % 2 else 1), t)
    return fade(b, 0.005, 0.12)
# cavalry: several horses at the gallop (real strides, staggered and varied)
def gallop():
    g1, g2 = load('grass.wav'), load('ground.wav')
    b = np.zeros(int(1.8 * SR))
    for horse in range(3):
        t = rng.uniform(0, 0.15)
        while t < 1.6:
            s = g1 if rng.random() < 0.5 else g2
            add(b, s * rng.uniform(0.5, 1.0), t); t += len(s) / SR * rng.uniform(0.92, 1.05)
    return fade(b, 0.2, 0.4)
# artillery: horse-drawn limbers - slower strides and the rumble and creak of wheels
def limbers():
    g2 = load('ground.wav'); b = np.zeros(int(1.9 * SR))
    for horse in range(2):
        t = rng.uniform(0, 0.1)
        while t < 1.7: add(b, g2 * rng.uniform(0.35, 0.6), t); t += len(g2) / SR * 1.35
    n = len(b); tt = np.arange(n) / SR
    rumble = lp(rng.standard_normal(n), 140) * (0.8 + 0.2 * np.sin(2 * np.pi * 2.4 * tt)) * 6
    creak = np.zeros(n)
    for k in range(5):
        m = int(0.12 * SR); f0 = rng.uniform(380, 520); ts = np.arange(m) / SR
        add(creak, np.sin(2 * np.pi * (f0 + 60 * ts / ts[-1]) * ts) * np.exp(-ts / 0.05) * 0.08, rng.uniform(0.1, 1.6))
    return fade(b + rumble + creak, 0.25, 0.4)
save('drums', drums(), 0.75); save('gallop', gallop(), 0.75); save('limbers', limbers(), 0.7)
print('ok')

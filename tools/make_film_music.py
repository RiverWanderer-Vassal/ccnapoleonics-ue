# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""The battle films' opening music and ending sound for the Napoleonic wars, played on real recorded instruments: the VS
Chamber Orchestra Community Edition (VSCO-2 CE, by Sam Gossner and Simon Dalzell, released CC0 1.0: no rights reserved,
so a film can go on YouTube). Fifes (piccolo), oboes, clarinets, bassoons, natural trumpets, horns, trombones and serpent
(tuba), the side drum's strokes and rolls, the bass drum, clashed cymbals, triangle and kettledrums, and a harp for the
Spanish guitar. Every tune is new, written in the manner of the period's marches and calls.

  python3 -I tools/make_film_music.py <VSCO-2-CE folder> art [piece ...]
      writes art/film_intro_<piece>.wav for every piece (or those named) and art/film_end.wav

Mark, 2 Dec 2026, of the first, synthesised set: "the sounds are all too synthetic ... this is the dawn of the 19th
century we need to emulate. martial sounds." The library is on GitHub (sgossner/VSCO-2-CE); the samples this uses are
listed by --keep. Mono, 16-bit, 44.1 kHz. An intro
lasts as long as the film's opening titles (18 s) and fades over the last INTRO_FADE seconds.
"""
import os, re, sys, wave, subprocess, glob
import numpy as np

SR = 44100
INTRO_S, INTRO_FADE = 18.0, 3.0
rng = np.random.default_rng(1815)
LIB = None
USED = set()


# ---------------------------------------------------------------- reading the library
_cache = {}
def level(x):
    """A sample's loudness: the RMS of its loudest half second."""
    n = int(0.5 * SR); 
    if len(x) <= n: return float(np.sqrt(np.mean(x ** 2))) + 1e-9
    e = np.convolve(x ** 2, np.ones(2048) / 2048, 'valid'); i = int(np.argmax(e))
    a = max(0, min(len(x) - n, i - n // 4)); return float(np.sqrt(np.mean(x[a:a + n] ** 2))) + 1e-9


_levels = {}
def evened(path, loud):
    """A sample brought to one level for all the library (its players were recorded at very different gains), its
    loudness layer kept in a gentler measure: loud 0..1."""
    x = load(path)
    if path not in _levels: _levels[path] = level(x)
    return x * (0.1 * (0.35 + 0.65 * loud)) / _levels[path]


def load(path):
    """A sample as mono float at SR (ffmpeg reads every format the library uses)."""
    if path in _cache: return _cache[path]
    USED.add(path)
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-ac', '1', '-ar', str(SR), '-f', 'f32le', '-'], capture_output=True, check=True).stdout
    x = np.frombuffer(raw, dtype='<f4').astype(np.float64)
    _cache[path] = x
    return x


NOTE = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}
def midi_of(name):
    m = re.match(r'([A-G])([#b]?)(-?\d)$', name)
    k = NOTE[m.group(1)] + (1 if m.group(2) == '#' else -1 if m.group(2) == 'b' else 0)
    return k + 12 * (int(m.group(3)) + 1)


def hz(m): return 440.0 * 2 ** ((m - 69) / 12)


def note(name): return hz(midi_of(name))


def f0(x, fmin=35, fmax=2200):
    """The sample's pitch: autocorrelation over a steady stretch (after the attack)."""
    a = int(0.15 * SR); seg = x[a:a + int(0.5 * SR)]
    if len(seg) < 4096: seg = x[:8192]
    seg = seg - seg.mean(); n = len(seg)
    N = 1 << (2 * n - 1).bit_length(); F = np.fft.rfft(seg, N); ac = np.fft.irfft(F * np.conj(F))[:n]
    lo, hi = int(SR / fmax), int(SR / fmin)
    if hi >= n: hi = n - 1
    lag = lo + int(np.argmax(ac[lo:hi])); return SR / lag


def drum_pitch(x):
    """A kettledrum's note: the strongest partial between 60 and 250 Hz once the stick's noise has gone."""
    seg = x[int(0.08 * SR):int(0.9 * SR)]; F = np.abs(np.fft.rfft(seg * np.hanning(len(seg)))); f = np.fft.rfftfreq(len(seg), 1 / SR)
    k = (f > 60) & (f < 250); return float(f[k][np.argmax(F[k])])


class Instrument:
    """One articulation of an instrument: its samples by pitch, loudness layer and take. The names' octave is checked
    against the samples' own pitch (some libraries name middle C C3)."""
    def __init__(self, folder, pattern=r'_([A-G][#b]?-?\d)_'):
        files = sorted(glob.glob(os.path.join(LIB, folder, '*.wav')))
        if not files: raise SystemExit('no samples in ' + os.path.join(LIB, folder))
        self.s = []
        for p in files:
            m = re.search(pattern, os.path.basename(p))
            if not m: continue
            v = re.search(r'_v(\d+)', os.path.basename(p)); v = int(v.group(1)) if v else 1
            self.s.append((midi_of(m.group(1)), v, p))
        shifts = []
        for mi, v, p in self.s[::max(1, len(self.s) // 6)]:
            d = f0(load(p)); shifts.append(round(np.log2(d / hz(mi))))
        self.oct = int(np.median(shifts)) if shifts else 0
        self.layers = sorted({v for _, v, _ in self.s})
        self.n = 0

    def play(self, freq, d=None, vel=0.7, rel=0.12, att=0.0):
        """The note at freq for d seconds (None: the sample's own length), the loudness layer by vel (0..1)."""
        want = 69 + 12 * np.log2(freq / 440.0)
        layer = self.layers[min(len(self.layers) - 1, int(vel * len(self.layers)))]
        cands = [c for c in self.s if c[1] == layer] or self.s
        best = min(cands, key=lambda c: (abs(c[0] + 12 * self.oct - want), self.n % 2 if True else 0))
        self.n += 1
        x = evened(best[2], (self.layers.index(best[1]) + 1) / len(self.layers))
        ratio = freq / hz(best[0] + 12 * self.oct)
        if abs(ratio - 1) > 1e-4:   # retuned by resampling (a few semitones at most)
            idx = np.arange(0, len(x) - 1, ratio); x = np.interp(idx, np.arange(len(x)), x)
        if d is not None:
            n = int((d + rel) * SR)
            if len(x) > n: x = x[:n].copy(); r = int(rel * SR); x[-r:] *= np.linspace(1, 0, r) ** 2
        if att > 0: a = min(len(x), int(att * SR)); x = x.copy(); x[:a] *= np.linspace(0, 1, a)
        return x


class Hits:
    """Unpitched strokes in loudness layers and takes (the side drum, bass drum, cymbals, triangle)."""
    def __init__(self, pattern):
        files = sorted(glob.glob(os.path.join(LIB, pattern)))
        if not files: raise SystemExit('no samples for ' + pattern)
        self.by = {}
        for p in files:
            v = re.search(r'_(?:v|)(\d+|ff|fff|mf|mp|pp)(?:_|\.)', os.path.basename(p))
            k = v.group(1) if v else '1'
            k = {'pp': 1, 'mp': 3, 'mf': 5, 'ff': 7, 'fff': 9}.get(k, k); k = int(k)
            self.by.setdefault(k, []).append(p)
        self.keys = sorted(self.by); self.n = 0; self.g = 1.0

    def hit(self, vel=0.7):
        k = self.keys[min(len(self.keys) - 1, int(vel * len(self.keys)))]
        ps = self.by[k]; self.n += 1
        return evened(ps[self.n % len(ps)], (self.keys.index(k) + 1) / len(self.keys)) * self.g


def setup():
    global TPT, TPT_ST, HRN, TBN, TUBA, PIC, PIC_ST, FLT, OBO, OBO_ST, CLA, CLA_ST, BSN, BSN_ST, HARP, SN, ROLL, BD, CYM, TRI, TIMP
    TPT = Instrument('Brass/Trumpet/sus'); TPT_ST = Instrument('Brass/Trumpet/stac')
    HRN = Instrument('Brass/F Horn/sus'); TBN = Instrument('Brass/Tenor Trombone/sus'); TUBA = Instrument('Brass/Tuba/sus')
    PIC = Instrument('Woodwinds/Piccolo/Sus', r'_([A-G][#b]?-?\d)_'); PIC_ST = Instrument('Woodwinds/Piccolo/Stac', r'_([A-G][#b]?-?\d)_')
    FLT = Instrument('Woodwinds/Flute/susNV')
    OBO = Instrument('Woodwinds/Oboe/Sus'); OBO_ST = Instrument('Woodwinds/Oboe/Stacc')
    CLA = Instrument('Woodwinds/Clarinet/susLong'); CLA_ST = Instrument('Woodwinds/Clarinet/stac')
    BSN = Instrument('Woodwinds/Bassoon/sus'); BSN_ST = Instrument('Woodwinds/Bassoon/stac')
    HARP = Instrument('Strings/Harp', r'_([A-G][#b]?-?\d)_')
    SN = Hits('Percussion/Snare2-HitSN_*.wav'); ROLL = Hits('Percussion/Snare2-rollSN_*.wav')
    BD = Hits('Percussion/BDrumNewhit_*.wav'); CYM = Hits('VSCO 1 Percussion/varMetal/Cymbals/clash/crash_hit_*loose*.wav')
    TRI = Hits('Percussion/Triangle3-Hit_*.wav')
    SN.g, ROLL.g, BD.g, CYM.g, TRI.g = 1.6, 1.8, 1.7, 1.0, 0.6   # a military band: the drums well forward
    TIMP = []   # each kettledrum with its own pitch
    for p in sorted(glob.glob(os.path.join(LIB, 'Percussion/Timpani/Timpani*_Hit_v3_rr1_Sum.wav'))):
        TIMP.append((drum_pitch(load(p)), p))


# ---------------------------------------------------------------- playing
def put(mix, x, at, g=1.0):
    i = int(at * SR)
    if i >= len(mix): return
    if i < 0: x = x[-i:]; i = 0
    j = min(len(mix), i + len(x)); mix[i:j] += x[:j - i] * g


def section(m, inst, freq, at, d, vel=0.7, players=2, g=1.0, att=0.0):
    """A section: the players a little apart in tuning and time, as a band is."""
    for k in range(players):
        put(m, inst.play(freq * 2 ** (rng.normal(0, 4) / 1200), d, vel, att=att), at + abs(rng.normal(0, 0.012)) * (k > 0), g / players ** 0.5)


def tune(m, inst, seq, at, beat, vel=0.7, players=2, g=1.0, legato=1.0, shift=1.0, accent=None):
    """seq: (note, beats) pairs; '-' a rest; 'a+b' a chord."""
    for nm, b in seq:
        if nm != '-':
            for one in nm.split('+'):
                section(m, inst, note(one) * shift, at, b * beat * legato, vel, players, g)
        at += b * beat
    return at


def snare(m, at, vel=0.6, g=1.0): put(m, SN.hit(vel), at + rng.normal(0, 0.003), g)
def flam(m, at, vel=0.8, g=1.0): put(m, SN.hit(vel * 0.4), at - 0.028, g * 0.6); put(m, SN.hit(vel), at, g)
def drag(m, at, vel=0.8, g=1.0): put(m, SN.hit(0.25), at - 0.07, g * 0.5); put(m, SN.hit(0.25), at - 0.035, g * 0.5); put(m, SN.hit(vel), at, g)
def bass(m, at, vel=0.7, g=1.0): put(m, BD.hit(vel), at, g)
def clash(m, at, vel=0.7, g=1.0): put(m, CYM.hit(vel), at, g)
def tri(m, at, vel=0.5, g=1.0): put(m, TRI.hit(vel), at, g)


def roll(m, at, d, vel=0.6, g=1.0, swell=False):
    x = ROLL.hit(1.0).copy() * (0.35 + 0.65 * vel); a = int(0.05 * SR); x = x[a:]
    n = int(d * SR)
    if len(x) < n: x = np.concatenate([x, x[::-1]])[:n]
    x = x[:n].copy(); r = min(n, int(0.06 * SR)); x[-r:] *= np.linspace(1, 0, r)
    if swell: x *= np.linspace(0.5, 1.0, n) ** 1.3
    put(m, x, at, g)


def timp(m, at, freq, vel=0.8, g=1.0):
    fr, p = min(TIMP, key=lambda t: abs(np.log2(t[0] / freq)))
    x = load(p)
    if p not in _levels: _levels[p] = level(x)
    x = x * 0.25 / _levels[p]; ratio = freq / fr
    x = np.interp(np.arange(0, len(x) - 1, ratio), np.arange(len(x)), x)
    put(m, x, at, g * vel)


def timp_roll(m, at, d, freq, vel=0.6, g=1.0, swell=True):
    t = 0.0
    while t < d:
        k = t / d; put(m, np.zeros(1), 0)
        timp(m, at + t, freq, (0.3 + 0.7 * k if swell else 1) * vel, g * 0.45)
        t += 0.075 + rng.normal(0, 0.004)


# ---------------------------------------------------------------- the hall
def reverb(x, secs=1.8, mix=0.22):
    """A hall's reflections (filtered decaying noise), the dry band in front."""
    n = int(secs * SR); t = np.arange(n) / SR
    ir = rng.standard_normal(n) * np.exp(-6.9 * t / secs)
    F = np.fft.rfft(ir); f = np.fft.rfftfreq(n, 1 / SR); F *= 1 / (1 + (f / 5000) ** 2); ir = np.fft.irfft(F, n)
    ir[:int(0.012 * SR)] = 0; ir /= np.sqrt(np.sum(ir ** 2))
    N = 1 << (len(x) + n - 1).bit_length()
    wet = np.fft.irfft(np.fft.rfft(x, N) * np.fft.rfft(ir, N), N)[:len(x)]
    return x * (1 - mix) + wet * mix * 0.9


def finish(m, fade=INTRO_FADE, rv=(1.8, 0.22)):
    m = reverb(m, *rv)
    n = int(fade * SR); m[-n:] *= np.linspace(1, 0, n) ** 1.5
    return m / (np.max(np.abs(m)) + 1e-9) * 0.89


def blank(d=INTRO_S): return np.zeros(int(d * SR))


SCALES = {'G': ['G', 'A', 'B', 'C', 'D', 'E', 'F#'], 'D': ['D', 'E', 'F#', 'G', 'A', 'B', 'C#'], 'Bb': ['Bb', 'C', 'D', 'Eb', 'F', 'G', 'A'],
          'C': ['C', 'D', 'E', 'F', 'G', 'A', 'B'], 'F': ['F', 'G', 'A', 'Bb', 'C', 'D', 'E'], 'Eb': ['Eb', 'F', 'G', 'Ab', 'Bb', 'C', 'D']}
def third_below(nm, key):
    if nm == '-': return nm
    sc = SCALES[key]; p, o = nm[:-1], int(nm[-1]); j = sc.index(p) - 2; q = sc[j % 7]; oo = o
    if midi_of(q + str(oo)) >= midi_of(nm): oo -= 1
    return q + str(oo)
def harm(seq, key): return [(third_below(n, key), b) for n, b in seq]


# ---------------------------------------------------------------- the pieces
def french_march(D=INTRO_S):
    """France, the line advances: the drums beat the pas de charge, fifes and clarinets take the tune over horns,
    bassoons and serpent, the bass drum and cymbals on the step. B-flat."""
    m = blank(D); beat = 0.5
    roll(m, 0.0, 1.6, 0.6, swell=True); flam(m, 1.6, 0.9); bass(m, 1.6, 0.8); clash(m, 1.6, 0.5, 0.5)
    t0 = 2.0
    for bar in range(int((D - t0) / (4 * beat)) + 1):
        b0 = t0 + bar * 4 * beat
        for h in (0, 2):   # the charge: two light strokes and a flam, twice a bar
            snare(m, b0 + h * beat, 0.35); snare(m, b0 + (h + 0.5) * beat, 0.35); flam(m, b0 + (h + 1) * beat, 0.8)
        bass(m, b0, 0.75); bass(m, b0 + 2 * beat, 0.55); clash(m, b0, 0.35, 0.35)
    mel = [('F4', 1), ('Bb4', .75), ('Bb4', .25), ('Bb4', 1), ('D5', 1),
           ('C5', .75), ('Bb4', .25), ('A4', 1), ('F4', 2),
           ('G4', 1), ('C5', .75), ('C5', .25), ('C5', 1), ('Eb5', 1),
           ('D5', .75), ('C5', .25), ('Bb4', 1), ('D5', 2),
           ('F5', 1.5), ('Eb5', .5), ('D5', 1), ('C5', 1),
           ('Bb4', 1), ('D5', 1), ('C5', 2),
           ('F4', .75), ('F4', .25), ('Bb4', 1), ('D5', .75), ('C5', .25), ('A4', 1),
           ('Bb4', 4)]
    tune(m, PIC, mel, t0, beat, 0.6, 2, 0.45, shift=2)
    tune(m, CLA, mel, t0, beat, 0.7, 3, 0.8)
    tune(m, CLA, harm(mel, 'Bb'), t0, beat, 0.6, 2, 0.45)
    bassline = ['Bb2', 'F2', 'Bb2', 'F2', 'C3', 'F2', 'Bb2', 'F2', 'Bb2', 'Eb2', 'F2', 'F2', 'Bb2', 'F2', 'Bb2', 'Bb2']
    tune(m, BSN, [(b, 2) for b in bassline], t0, beat, 0.6, 2, 0.55, legato=0.9)
    tune(m, TUBA, [(b[:-1] + str(int(b[-1]) - 1) if b[-1] > '1' else b, 2) for b in bassline], t0, beat, 0.5, 1, 0.35, legato=0.6)
    chords = ['D4+F4', 'C4+F4', 'D4+F4', 'C4+F4', 'C4+E4', 'C4+F4', 'D4+F4', 'C4+F4', 'D4+F4', 'Eb4+G4', 'C4+F4', 'C4+Eb4', 'D4+F4', 'C4+Eb4', 'D4+F4', 'D4+F4']
    tune(m, HRN, [(c, 2) for c in chords], t0, beat, 0.45, 1, 0.35)
    return finish(m)


def french_cavalry(D=INTRO_S):
    """France, the cavalry: the trumpets sound the charge in C, the kettledrums answer, the call again fuller with horns."""
    m = blank(D); beat = 0.4
    call = [('G4', .5), ('G4', .25), ('G4', .25), ('C5', 1), ('E5', 1), ('C5', .5), ('E5', .5), ('G5', 2),
            ('E5', .5), ('C5', .5), ('G4', .5), ('E4', .5), ('G4', 1), ('C5', 2), ('-', 1),
            ('C5', .33), ('C5', .33), ('C5', .34), ('E5', .33), ('E5', .33), ('E5', .34), ('G5', 1.5), ('E5', .5),
            ('C5', .5), ('E5', .5), ('G4', .5), ('C5', .5), ('E5', 1), ('C5', 1), ('G5', 3)]
    second = [('E4', .5), ('E4', .25), ('E4', .25), ('G4', 1), ('C5', 1), ('G4', .5), ('C5', .5), ('E5', 2),
              ('C5', .5), ('G4', .5), ('E4', .5), ('C4', .5), ('E4', 1), ('G4', 2), ('-', 1),
              ('G4', .33), ('G4', .33), ('G4', .34), ('C5', .33), ('C5', .33), ('C5', .34), ('E5', 1.5), ('C5', .5),
              ('G4', .5), ('C5', .5), ('E4', .5), ('G4', .5), ('C5', 1), ('G4', 1), ('E5', 3)]
    timp(m, 0.0, note('C3'), 0.9); timp(m, 0.55, note('G2'), 0.8); timp_roll(m, 0.6, 0.6, note('C3'), 0.7)
    at = 1.2
    end = tune(m, TPT, call, at, beat, 0.85, 3, 1.0, legato=0.92)
    tune(m, TPT, second, at, beat, 0.75, 2, 0.6, legato=0.92)
    for b in (4, 8, 13, 14, 15): timp(m, at + b * beat, note('C3') if b % 2 else note('G2'), 0.8)
    timp(m, end - 3 * beat, note('C3'), 1.0); clash(m, end - 3 * beat, 0.6, 0.6)
    at2 = end + 0.3
    rep = call[:13] + [('C5', 1), ('E5', 1), ('G5', 6)]; rep2 = second[:13] + [('G4', 1), ('C5', 1), ('E5', 6)]
    fin = tune(m, TPT, rep, at2, beat, 0.95, 3, 1.0, legato=0.92); tune(m, TPT, rep2, at2, beat, 0.85, 2, 0.6, legato=0.92)
    tune(m, HRN, [('C4+G4', 4), ('C4+E4', 4), ('B3+G4', 4), ('C4+G4', 8)], at2, beat, 0.7, 2, 0.5)
    tune(m, TBN, [('C3', 4), ('C3', 4), ('G2', 4), ('C3', 8)], at2, beat, 0.6, 1, 0.4)
    timp_roll(m, fin - 6 * beat - 1.6, 1.6, note('C3'), 0.8); timp(m, fin - 6 * beat, note('C3'), 1.0); clash(m, fin - 6 * beat, 0.8, 0.7)
    return finish(m, rv=(2.0, 0.24))


def british_fifes(D=INTRO_S):
    """Britain, the redcoats' quickstep: fifes in G over the side drums, the bass drum on the one."""
    m = blank(D); beat = 0.46
    roll(m, 0.0, 2 * beat - 0.04, 0.6, swell=True)
    t0 = 2 * beat
    for bar in range(int((D - t0) / (2 * beat)) + 1):
        b0 = t0 + bar * 2 * beat
        flam(m, b0, 0.8); snare(m, b0 + 0.5 * beat, 0.35); snare(m, b0 + 0.75 * beat, 0.35)
        drag(m, b0 + beat, 0.7); snare(m, b0 + 1.5 * beat, 0.3)
        bass(m, b0, 0.7 if bar % 2 == 0 else 0.45)
    mel = [('D5', 1), ('B4', .5), ('C5', .5), ('D5', 1), ('G5', 1),
           ('F#5', .5), ('E5', .5), ('D5', .5), ('C5', .5), ('B4', 1), ('A4', 1),
           ('B4', .5), ('C5', .5), ('D5', .5), ('E5', .5), ('D5', .5), ('C5', .5), ('B4', .5), ('A4', .5),
           ('G4', 1), ('A4', .5), ('B4', .5), ('A4', 2),
           ('D5', 1), ('E5', .5), ('F#5', .5), ('G5', 1), ('D5', 1),
           ('E5', .5), ('C5', .5), ('D5', .5), ('B4', .5), ('C5', 1), ('A4', 1),
           ('B4', .5), ('G4', .5), ('A4', .5), ('F#4', .5), ('G4', 1), ('B4', .5), ('D5', .5),
           ('G5', 1.5), ('F#5', .25), ('E5', .25), ('D5', 1), ('B4', .5), ('A4', .5), ('G4', 2)]
    tune(m, PIC, mel, t0, beat, 0.7, 4, 1.0, legato=0.95, shift=2)
    tune(m, PIC, harm(mel, 'G'), t0, beat, 0.6, 3, 0.55, legato=0.95, shift=2)
    return finish(m, rv=(1.4, 0.18))


def british_grenadiers(D=INTRO_S):
    """Britain, a regiment's band: trumpets and horns over oboes and bassoons, the drums beating the step. D."""
    m = blank(D); beat = 0.5
    flam(m, 0, 0.9); bass(m, 0, 0.8); clash(m, 0, 0.5, 0.5)
    for k in range(1, int(D / beat) + 1):
        at = k * beat
        if k % 4 == 0: flam(m, at, 0.75); bass(m, at, 0.7)
        elif k % 2 == 0: snare(m, at, 0.5); bass(m, at, 0.45)
        else: snare(m, at, 0.35); snare(m, at + 0.5 * beat, 0.3)
    fan = [('A4', .5), ('A4', .25), ('A4', .25), ('D5', 1), ('F#5', 1), ('A5', 1.5), ('F#5', .5), ('D5', 2),
           ('E5', .75), ('F#5', .25), ('G5', 1), ('E5', 1), ('C#5', 1), ('A4', 2), ('-', 1),
           ('D5', .75), ('E5', .25), ('F#5', 1), ('D5', 1), ('A5', 1), ('G5', .5), ('F#5', .5), ('E5', 1), ('D5', 1),
           ('B4', .75), ('C#5', .25), ('D5', 1), ('E5', .75), ('C#5', .25), ('D5', 3)]
    t0 = 1.0
    tune(m, TPT, fan, t0, beat, 0.8, 2, 0.8, legato=0.9)
    tune(m, OBO, fan, t0, beat, 0.6, 2, 0.45)
    tune(m, OBO, harm(fan, 'D'), t0, beat, 0.55, 2, 0.35)
    ch = [('D4+A4', 4), ('D4+F#4', 4), ('E4+A4', 4), ('C#4+A4', 4), ('D4+A4', 4), ('D4+A4', 4), ('E4+G4', 4), ('D4+F#4', 4)]
    tune(m, HRN, ch, t0, beat, 0.55, 2, 0.45)
    bl = [('D3', 2), ('A2', 2), ('D3', 2), ('D3', 2), ('A2', 2), ('E3', 2), ('A2', 2), ('A2', 2), ('D3', 2), ('F#2', 2), ('D3', 2), ('A2', 2), ('G2', 2), ('A2', 2), ('D3', 4)]
    tune(m, BSN, bl, t0, beat, 0.6, 2, 0.5, legato=0.8)
    tune(m, TBN, bl, t0, beat, 0.5, 1, 0.3, legato=0.7)
    return finish(m)


def prussian(D=INTRO_S):
    """Prussia: a parade march, oboes and clarinets over horns and bassoons in D, its dotted step kept by the drums."""
    m = blank(D); beat = 0.5
    roll(m, 0, 1.9, 0.55, swell=True)
    t0 = 2.0
    for bar in range(int((D - t0) / (4 * beat)) + 1):
        b0 = t0 + bar * 4 * beat
        for q in range(4):
            (flam if q % 2 == 0 else snare)(m, b0 + q * beat, 0.75 if q % 2 == 0 else 0.4)
            snare(m, b0 + (q + 0.75) * beat, 0.3)
        bass(m, b0, 0.8); bass(m, b0 + 2 * beat, 0.6)
    mel = [('D5', .75), ('D5', .25), ('F#5', 1), ('A5', 1), ('F#5', .5), ('D5', .5),
           ('E5', .75), ('E5', .25), ('G5', 1), ('B5', 1), ('G5', .5), ('E5', .5),
           ('A5', .75), ('G5', .25), ('F#5', .75), ('E5', .25), ('D5', 1), ('C#5', .5), ('B4', .5),
           ('A4', 1.5), ('A4', .5), ('A4', 2),
           ('B4', .75), ('C#5', .25), ('D5', 1), ('E5', .75), ('F#5', .25), ('G5', 1),
           ('A5', .75), ('B5', .25), ('A5', .75), ('G5', .25), ('F#5', 1), ('E5', 1),
           ('D5', .75), ('F#5', .25), ('E5', .75), ('C#5', .25), ('D5', 2)]
    tune(m, OBO, mel, t0, beat, 0.7, 3, 0.8)
    tune(m, CLA, mel, t0, beat, 0.6, 2, 0.5, shift=0.5)
    tune(m, OBO, harm(mel, 'D'), t0, beat, 0.6, 2, 0.45)
    bl = ['D3', 'A2', 'A2', 'E3', 'A2', 'D3', 'A2', 'A2', 'G2', 'D3', 'A2', 'D3', 'A2', 'D3']
    tune(m, BSN, [(b, 2) for b in bl], t0, beat, 0.7, 2, 0.6, legato=0.85)
    tune(m, HRN, [(c, 4) for c in ['D4+A4', 'E4+A4', 'D4+A4', 'E4+A4', 'D4+G4', 'D4+A4', 'D4+F#4']], t0, beat, 0.55, 2, 0.45)
    tune(m, TPT, [('D5', 1), ('-', 7), ('E5', 1), ('-', 7), ('A4', 1), ('-', 7), ('A4', 1), ('-', 11), ('D5', 2)], t0, beat, 0.6, 2, 0.35, legato=0.8)
    return finish(m)


def russian(D=INTRO_S):
    """Russia: a slow march in D minor for horns and trombones, a trumpet's tune over them, the bass drum's tread,
    opening into D major at the last."""
    m = blank(D); beat = 0.72
    for k in range(int(D / beat) + 1):
        if k % 2 == 0: bass(m, k * beat, 0.85 if k % 4 == 0 else 0.6)
        else: snare(m, k * beat, 0.3); clash(m, k * beat, 0.15, 0.2)
        if k % 4 == 3: roll(m, (k + 0.5) * beat, 0.5 * beat, 0.35, 0.6)
    chords = [('D3+A3+D4+F4', 2), ('D3+A3+D4+F4', 2), ('G3+Bb3+D4', 2), ('A3+C#4+E4', 2),
              ('D3+A3+D4+F4', 2), ('F3+A3+C4', 2), ('C3+G3+C4+E4', 2), ('A3+C#4+E4', 2),
              ('Bb3+D4+F4', 2), ('A3+C#4+E4', 2), ('D3+A3+D4+F#4', 4)]
    tune(m, HRN, chords, 0.0, beat, 0.6, 2, 0.45, legato=1.02)
    bl = [('D2', 2), ('D2', 2), ('G2', 2), ('A2', 2), ('D2', 2), ('F2', 2), ('C2', 2), ('A1', 2), ('Bb1', 2), ('A1', 2), ('D2', 4)]
    tune(m, TUBA, bl, 0.0, beat, 0.6, 1, 0.5, legato=1.0)
    tune(m, TBN, [(n[:-1] + str(int(n[-1]) + 1), b) for n, b in bl], 0.0, beat, 0.55, 2, 0.4)
    mel = [('A4', 2), ('D5', 1), ('F5', 1), ('E5', 1.5), ('D5', .5), ('C#5', 2),
           ('D5', 1), ('F5', 1), ('A5', 1.5), ('G5', .5), ('F5', 1), ('E5', 1), ('D5', 1), ('E5', 1),
           ('F5', 1.5), ('E5', .5), ('D5', 1), ('C#5', 1), ('D5', 4)]
    t0 = 2 * beat
    tune(m, TPT, mel, t0, beat, 0.8, 3, 0.9)
    timp(m, t0 + 20 * beat, note('D3'), 1.0); clash(m, t0 + 20 * beat, 0.8, 0.7)
    return finish(m, rv=(2.4, 0.28))


def austrian(D=INTRO_S):
    """Austria: "Turkish music", the Janissary band the Habsburg regiments took up: the great drum, cymbals and
    triangle, piccolo and clarinets with the tune in C, bassoons and horns under them."""
    m = blank(D); beat = 0.48
    for k in range(int(D / beat) + 1):
        if k % 2 == 0: bass(m, k * beat, 0.85 if k % 4 == 0 else 0.65)
        else: clash(m, k * beat, 0.45, 0.45)
        tri(m, k * beat, 0.5, 0.35); tri(m, (k + 0.5) * beat, 0.3, 0.25)
        if k % 4 == 3: snare(m, (k + 0.5) * beat, 0.5)
    mel = [('G4', .5), ('C5', .5), ('E5', .5), ('G5', .5), ('F5', .25), ('E5', .25), ('D5', .5), ('C5', 1),
           ('D5', .5), ('G4', .5), ('B4', .5), ('D5', .5), ('F5', .25), ('E5', .25), ('D5', .5), ('B4', 1),
           ('C5', .5), ('E5', .5), ('G5', .5), ('C6', .5), ('B5', .25), ('A5', .25), ('G5', .5), ('F5', .5), ('E5', .5),
           ('D5', .5), ('F5', .5), ('E5', .5), ('D5', .5), ('C5', 2),
           ('A5', .75), ('G5', .25), ('F5', .5), ('E5', .5), ('G5', .75), ('F5', .25), ('E5', .5), ('D5', .5),
           ('C5', .5), ('E5', .5), ('D5', .5), ('B4', .5), ('C5', 2)]
    t0 = 2 * beat
    end = tune(m, PIC_ST, mel, t0, beat, 0.7, 2, 0.4, shift=2)
    tune(m, CLA, mel, t0, beat, 0.7, 3, 0.8, legato=0.85)
    tune(m, CLA, harm(mel, 'C'), t0, beat, 0.6, 2, 0.45, legato=0.85)
    bl = [('C3', 2), ('G2', 2), ('G2', 2), ('G2', 2), ('C3', 2), ('F2', 1), ('C3', 1), ('G2', 2), ('C3', 2),
          ('F2', 2), ('C3', 2), ('G2', 2), ('C3', 2)]
    tune(m, BSN_ST, [(n, .5) for n, b in bl for _ in range(int(b * 2))], t0, beat, 0.6, 2, 0.6)
    tune(m, HRN, [('E4+G4', 4), ('D4+G4', 4), ('E4+G4', 4), ('D4+F4', 2), ('E4+G4', 2), ('F4+A4', 2), ('E4+G4', 2), ('D4+F4', 2), ('E4+G4', 2)], t0, beat, 0.5, 1, 0.35)
    clash(m, end - 2 * beat, 0.9, 0.8); bass(m, end - 2 * beat, 1.0)
    return finish(m)


def spanish(D=INTRO_S):
    """Spain: the Andalusian cadence on the harp's strings, a trumpet's call in A over it, the side drum on the step."""
    m = blank(D); beat = 0.55
    prog = [['A2', 'E3', 'A3', 'C4', 'E4'], ['G2', 'D3', 'G3', 'B3', 'D4'], ['F2', 'C3', 'F3', 'A3', 'C4'], ['E2', 'B2', 'E3', 'G#3', 'B3', 'E4']]
    k = 0
    while k * 4 * beat < D:
        ch = prog[k % 4]; b0 = k * 4 * beat
        for q, a in ((0, 0.8), (1, 0.45), (1.5, 0.5), (2, 0.65), (3, 0.45), (3.5, 0.5)):
            for i, n in enumerate(ch): put(m, HARP.play(note(n), None, a), b0 + q * beat + i * 0.016, 0.35)
        flam(m, b0, 0.6); snare(m, b0 + 1.5 * beat, 0.3); snare(m, b0 + 2 * beat, 0.4); snare(m, b0 + 3 * beat, 0.3)
        bass(m, b0, 0.55)
        k += 1
    mel = [('-', 4),
           ('E5', 1), ('F5', .5), ('E5', .5), ('D5', 1), ('C5', 1), ('B4', 1), ('C5', .5), ('B4', .5), ('A4', 1), ('G#4', 1),
           ('A4', .5), ('B4', .5), ('C5', .5), ('D5', .5), ('E5', 1.5), ('D5', .5), ('C5', .5), ('B4', .5), ('A4', .5), ('G#4', .5), ('E4', 2),
           ('E5', .75), ('E5', .25), ('A5', 1), ('G5', .5), ('F5', .5), ('E5', 1), ('D5', .5), ('C5', .5), ('B4', .5), ('A4', .5),
           ('B4', 1), ('C5', .5), ('B4', .5), ('A4', 1), ('G#4', 1), ('A4', 3)]
    tune(m, TPT, mel, 0, beat, 0.75, 2, 0.75, legato=0.95)
    return finish(m, rv=(1.9, 0.25))


def marseillaise(D=INTRO_S):
    """France: La Marseillaise (Rouget de Lisle, 1792; public domain), its first two lines as the Armee du Rhin's
    band would play them, the second time fuller: trumpets and clarinets with the tune, horns and bassoons under them,
    the side drums and the bass drum. G major (Mark, 2 Dec 2026: "is there a marseillaise somewhere ??")."""
    m = blank(D); beat = 0.52
    roll(m, 0.0, 1.05, 0.75, swell=True)
    phrase = [('D4', .75), ('D4', .25), ('G4', 1), ('G4', 1), ('A4', 1), ('A4', 1),
              ('D5', 1.5), ('B4', .5), ('G4', .75), ('G4', .25), ('B4', .75), ('G4', .25),
              ('E4', 1), ('C5', 2), ('A4', .75), ('F#4', .25), ('G4', 2), ('-', 1)]
    t0 = 1.05 - 1 * beat   # the pickup falls in the roll's last beat
    bars0 = t0 + beat   # the first bar line
    end1 = tune(m, CLA, phrase, t0, beat, 0.7, 3, 0.8, legato=0.95)
    tune(m, TPT, phrase, t0, beat, 0.6, 2, 0.55, legato=0.92)
    end2 = tune(m, TPT, phrase, end1, beat, 0.85, 3, 0.9, legato=0.92)
    tune(m, CLA, phrase, end1, beat, 0.75, 3, 0.7, legato=0.95)
    tune(m, PIC, phrase, end1, beat, 0.6, 2, 0.35, legato=0.95, shift=2)
    chords = [('B3+D4', 4), ('B3+D4', 4), ('C4+E4', 2), ('C4+D4', 2), ('B3+D4', 4)]
    bassl = [('G2', 2), ('D2', 2), ('G2', 2), ('G2', 2), ('C3', 2), ('D3', 2), ('G2', 3), ('D2', 1)]
    for k, t in enumerate((bars0, bars0 + 16 * beat)):
        tune(m, HRN, chords, t, beat, 0.55 + 0.15 * k, 2, 0.45)
        tune(m, BSN, bassl, t, beat, 0.6 + 0.1 * k, 2, 0.55, legato=0.85)
        if k: tune(m, TBN, bassl, t, beat, 0.6, 1, 0.35, legato=0.8)
        for b in range(16):   # the drums: the step, a flam on each bar's first beat
            at = t + b * beat
            if b % 4 == 0: flam(m, at, 0.75 + 0.1 * k); bass(m, at, 0.75 + 0.1 * k)
            else: snare(m, at, 0.35 + 0.1 * k); snare(m, at + 0.5 * beat, 0.25)
            if b % 4 == 2: bass(m, at, 0.5)
        clash(m, t, 0.4 + 0.3 * k, 0.5)
    roll(m, bars0 + 30 * beat, 1.9 * beat, 0.7, swell=True); clash(m, bars0 + 32 * beat, 0.8, 0.6); bass(m, bars0 + 32 * beat, 0.9)
    return finish(m)


def ending(D=5.0):
    """The battle's end: the side drums' roll swelling, the trumpets' falling call over horns, a kettledrum, cymbals."""
    m = blank(D)
    roll(m, 0, 1.2, 0.8, swell=True)
    for nm, nm2, at, d in [('G5', 'E5', 1.2, 0.35), ('E5', 'C5', 1.55, 0.35), ('C5', 'G4', 1.9, 0.35), ('G4', 'C4', 2.25, 2.3)]:
        section(m, TPT, note(nm), at, d, 0.9, 3, 1.0); section(m, TPT, note(nm2), at, d, 0.8, 2, 0.6)
    section(m, HRN, note('C4'), 2.25, 2.3, 0.8, 2, 0.6); section(m, HRN, note('G3'), 2.25, 2.3, 0.8, 2, 0.5)
    section(m, TBN, note('C3'), 2.25, 2.3, 0.8, 2, 0.5)
    timp(m, 2.25, note('C3'), 1.0); clash(m, 2.25, 0.9, 0.8); bass(m, 2.25, 0.9)
    return finish(m, fade=1.0, rv=(2.2, 0.28))


PIECES = [('marseillaise', marseillaise), ('french_march', french_march), ('french_cavalry', french_cavalry), ('british_fifes', british_fifes),
          ('british_grenadiers', british_grenadiers), ('prussian', prussian), ('russian', russian), ('austrian', austrian),
          ('spanish', spanish)]


def write(path, x):
    v = (np.clip(x, -1, 1) * 32767).astype('<i2')
    with wave.open(path, 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(v.tobytes())


if __name__ == '__main__':
    keep = '--keep' in sys.argv; args = [a for a in sys.argv[1:] if a != '--keep']
    if len(args) < 2: raise SystemExit(__doc__)
    LIB, out, only = args[0], args[1], args[2:]
    os.makedirs(out, exist_ok=True)
    setup()
    for name, fn in PIECES + [('end', ending)]:
        if only and name not in only: continue
        p = os.path.join(out, ('film_intro_' if name != 'end' else 'film_') + name + '.wav')
        write(p, fn()); print('wrote', p)
    if keep:   # the samples used, for the archive
        for p in sorted(USED): print('USED', os.path.relpath(p, LIB))

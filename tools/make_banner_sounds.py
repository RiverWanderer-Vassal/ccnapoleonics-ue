#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Make the two Victory Banner calls (Mark, 5 Nov 2026), synthesised here so they carry no rights at all:

  snd_banner_gain.wav  a short natural-bugle flourish (no valves: the harmonic series of a C bugle, as the period's
                       cavalry and light infantry calls), G4 C5 E5 and a held G5
  snd_banner_loss.wav  a muted brass "wah . wah . waaah": three falling notes, each opening and closing
                       the mute, short breaks between, the last long

44.1 kHz mono 16-bit, as the module's other sounds.  Usage: make_banner_sounds.py <art dir>
"""
import math
import os
import sys
import wave

import numpy as np

SR = 44100


def brass(freq, dur, bright=1.0, vib=0.0, scoop=0.03, mute=None, seed=0):
    """A brass-like note: additive harmonics whose upper partials open up with the attack (the brass 'blare'), a small
    pitch scoop into the note, optional vibrato, breath noise, and an optional mute (a moving low-pass 'wah')."""
    n = int(SR * dur)
    t = np.arange(n) / SR
    att = min(0.05, dur * 0.25)
    env = np.minimum(1, t / att) * np.minimum(1, (dur - t) / min(0.08, dur * 0.3))
    env = np.clip(env, 0, 1) ** 1.2
    f = freq * (1 - scoop * np.exp(-t / 0.025)) * (1 + vib * np.sin(2 * math.pi * 5.5 * t) * np.minimum(1, t / 0.25))
    phase = 2 * math.pi * np.cumsum(f) / SR
    open_ = np.minimum(1, t / (att * 1.5)) * bright   # partials open with the attack
    out = np.zeros(n)
    for k in range(1, 16):
        if freq * k > 9000:
            break
        amp = (1.0 / k ** 0.85) * (open_ ** (0.4 * (k - 1)) if k > 1 else 1)
        if mute is not None:   # the mute: harmonics above the moving cut-off are damped
            cut = mute(t)
            amp = amp * 1 / (1 + (freq * k / cut) ** 4)
        out += amp * np.sin(k * phase)
    rng = np.random.default_rng(seed)
    out += 0.02 * rng.standard_normal(n) * np.exp(-t / 0.06)   # breath at the attack
    return out * env


def room(x, wet=0.16, length=0.6):
    """A small hall: the dry call plus a short decaying noise tail (a synthetic impulse response)."""
    rng = np.random.default_rng(42)
    n = int(SR * length)
    ir = rng.standard_normal(n) * np.exp(-np.arange(n) / (SR * 0.12))
    ir[:int(SR * 0.012)] = 0   # pre-delay
    wetsig = np.convolve(x, ir)[:len(x) + n]
    wetsig = np.pad(wetsig, (0, len(x) + n - len(wetsig)))
    wetsig /= max(1e-9, np.max(np.abs(wetsig)))
    dry = np.concatenate([x / max(1e-9, np.max(np.abs(x))), np.zeros(n)])
    return dry + wet * wetsig


def seq(notes, gap=0.0):
    parts = []
    for n in notes:
        parts.append(n)
        if gap:
            parts.append(np.zeros(int(SR * gap)))
    return np.concatenate(parts)


def write(path, x, peak=0.8):
    x = x / max(1e-9, np.max(np.abs(x))) * peak
    tail = int(SR * 0.01)
    x[-tail:] *= np.linspace(1, 0, tail)
    with wave.open(path, 'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((x * 32767).astype('<i2').tobytes())


def main(out):
    G4, C5, E5, G5 = 392.0, 523.25, 659.25, 783.99   # a C bugle's 3rd to 6th harmonics
    gain = seq([brass(G4, 0.09, seed=1), brass(C5, 0.09, seed=2), brass(E5, 0.09, seed=3), brass(G5, 0.36, vib=0.006, seed=4)], gap=0.01)
    write(os.path.join(out, 'snd_banner_gain.wav'), room(gain, length=0.3))

    # "wah . wah . waaah" (Mark, 5 Nov 2026): three falling notes, each its own wah (the mute opens and closes once
    # over the note), short breaks between them, the last long with a slower swell and a little vibrato
    def wah(dur, lo=450, hi=2400):
        return lambda t: lo + (hi - lo) * np.sin(math.pi * np.clip(t / dur, 0, 1)) ** 1.5
    notes = [brass(392.0, 0.22, mute=wah(0.22), scoop=0.03, seed=5), brass(369.99, 0.22, mute=wah(0.22), scoop=0.03, seed=6),
             brass(349.23, 0.62, vib=0.014, mute=wah(0.62, hi=2800), scoop=0.03, seed=8)]
    write(os.path.join(out, 'snd_banner_loss.wav'), room(seq(notes, gap=0.07), length=0.3), peak=0.7)


if __name__ == '__main__':
    main(sys.argv[1] if len(sys.argv) > 1 else 'art')

#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Musketry candidates for Mark to audition (20 Nov 2026: "I want to review the musketry sound - there's youtube 'live
map' of the waterloo campaign that has some good ideas"). Ideas only from such videos, never their audio: everything is
built from the same CC0 black-powder shots as the module's volleys (kurt's "Gunshots", Black Powder.wav;
module/SOUND_CREDITS.txt) with core's soundkit. Each is a four-dice volley, the commonest.

  musket_current     the module's snd_musket_4 as it was (two ranks, 18 Nov 2026; not written into art)
  musket_platoon     (A) platoon fire: the line fires company by company from one end to the other, a rolling volley
  musket_file        (B) file firing: a sustained, irregular crackle, thickening then dying away as the smoke builds
  musket_distant     (C) heard from afar (the live map's height): one crashing volley, dulled by distance, a long echo
  musket_close       (D) close and sharp: a tight volley with a hard crack and little echo

Mark then chose (20 Nov 2026): "Muskets use B for all, scaled on the number of blocks - topping out at 4. Light inf
should sound more ragged". So the module plays musket_file_<blocks> (1 to 4; the auditioned B is musket_file_4) and,
for light infantry, musket_light_<blocks>: fewer shots, loosely spread, in knots and pauses, each shot heard on its
own. Sounds.musketStyle picks the file. Run with the art dir as <out dir> to update them.

Usage: sounds_musket_candidates.py <dir with Black Powder.wav> <art dir> <out dir>
"""
import os, shutil, sys
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from sounds_period import load, onsets, seg, trim, mix, finish, save, hp, SR
from soundkit import massed, lowpass, echo, ECHO

def main(src, art, out):
    os.makedirs(out, exist_ok=True)
    rng = np.random.default_rng(1815)
    bp = load(os.path.join(src, 'Black Powder.wav'))
    ms = [trim(seg(bp, o, length=0.9)) for o in onsets(bp, gap=0.4)]
    if os.path.abspath(out) != os.path.abspath(art): shutil.copyfile(os.path.join(art, 'snd_musket_4.wav'), os.path.join(out, 'snd_musket_current.wav'))
    # A: platoon fire, eight companies a beat apart, nearest first
    parts = []
    for c in range(8):
        v = massed(ms, 18, 0.07, 0.1, 0.2, rng, late=0.05, body=1.5, echoes=())
        d = c / 7.0
        parts.append((lowpass(v, 6000 - 3500 * d) * (1.0 - 0.45 * d), 0.02 + c * 0.2 + rng.uniform(-0.03, 0.03), 1.0))
    a = mix(3.2, parts); a = a + 1.2 * lowpass(a, 180)
    save(out, 'musket_platoon', finish(echo(a, ECHO), peak=0.9, fade=0.9))
    # B: file firing, shots at will along the line for two and a half seconds, thickest in the middle
    parts = []
    for k in range(130):
        t = rng.beta(2.0, 2.6) * 2.6; d = rng.uniform(0, 1)
        s = ms[rng.integers(len(ms))]; s = lowpass(s, 5500 - 3000 * d - 600 * t) * (1.0 - 0.5 * d)
        parts.append((s, 0.03 + t, rng.uniform(0.4, 1.0)))
    b = mix(3.6, parts); b = b + 1.6 * lowpass(b, 160)
    save(out, 'musket_file', finish(echo(b, ECHO), peak=0.9, fade=1.0))
    # C: from afar, one crashing volley, dulled, with a long echo off the slopes
    c = massed(ms, 160, 0.12, 0.25, 1.4, rng, late=0.08, body=3.5)
    c = lowpass(c, 1400); c = echo(echo(c, ECHO), ECHO)
    save(out, 'musket_distant', finish(c, peak=0.9, fade=1.2))
    # D: close and sharp
    d = massed(ms, 110, 0.09, 0.15, 0.5, rng, late=0.05, body=1.2, echoes=())
    d = hp(d, 90) * 0.8 + d * 0.4
    save(out, 'musket_close', finish(d, peak=0.9, fade=0.5))
    # file fire by blocks: 1 to 3 blocks, a shorter line, fewer shots (4 blocks is B above)
    shutil.copyfile(os.path.join(out, 'snd_musket_file.wav'), os.path.join(out, 'snd_musket_file_4.wav'))
    for n in (1, 2, 3):
        save(out, 'musket_file_%d' % n, finish(echo(filefire(ms, rng, 32 * n, 1.2 + 0.47 * n), ECHO), peak=0.9, fade=0.4 + 0.2 * n))
    # light infantry: skirmishers firing at will, ragged
    for n in (1, 2, 3, 4):
        save(out, 'musket_light_%d' % n, finish(echo(ragged(ms, rng, 8 + 7 * n, 1.8 + 0.3 * n), ECHO), peak=0.9, fade=0.6))
    print('musketry candidates written to', out)

def filefire(ms, rng, shots, dur):
    parts = []
    for k in range(shots):
        t = rng.beta(2.0, 2.6) * dur; d = rng.uniform(0, 1)
        s = ms[rng.integers(len(ms))]; s = lowpass(s, 5500 - 3000 * d - 600 * t) * (1.0 - 0.5 * d)
        parts.append((s, 0.03 + t, rng.uniform(0.4, 1.0)))
    b = mix(dur + 1.0, parts); return b + 1.6 * lowpass(b, 160)

def ragged(ms, rng, shots, dur):
    """Skirmish fire: shots in loose knots of one to four with pauses between, distances and loudness all over the place."""
    parts = []; t = 0.0
    while len(parts) < shots and t < dur:
        for _ in range(min(shots - len(parts), int(rng.integers(1, 5)))):
            d = rng.uniform(0, 1); s = ms[rng.integers(len(ms))]
            s = lowpass(s, 6500 - 4200 * d) * (1.0 - 0.6 * d)
            parts.append((s, 0.03 + t + rng.uniform(0, 0.12), rng.uniform(0.3, 1.0)))
        t += rng.uniform(0.12, 0.45)
    b = mix(dur + 1.2, parts); return b + 0.8 * lowpass(b, 160)

if __name__ == '__main__':
    if len(sys.argv) != 4: sys.exit(__doc__)
    main(*sys.argv[1:])

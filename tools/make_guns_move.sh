#!/bin/bash
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
# The guns' movement sound (Mark, 5 Dec 2026: "please cut the wibbly-wobbly from artillery movement"): the team's
# hooves only, no wheel rumble or creak (tools/sounds_real.py's limbers had a rumble swelling 2.4 times a second).
# Made from the gallop (snd_gallop.wav, CC0 strides: tools/sounds_real.py) slowed to a heavier team's pace, a little
# duller and softer, faded out.
#   bash tools/make_guns_move.sh art     (writes art/snd_guns_move.wav from art/snd_gallop.wav; needs ffmpeg)
set -euo pipefail
ART=${1:-art}
ffmpeg -v error -y -i "$ART/snd_gallop.wav" -af "atempo=0.72,lowpass=f=2600,volume=-5dB,afade=t=in:d=0.15,afade=t=out:st=2.0:d=0.5" -ac 1 -ar 44100 -c:a pcm_s16le "$ART/snd_guns_move.wav"
echo "$ART/snd_guns_move.wav"

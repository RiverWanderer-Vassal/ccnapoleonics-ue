#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Build the CCN v6 module art from Mark's HQ source graphics.

Minis: each unit sticker becomes a wooden block (front face with the sticker, top and side), true to the rule book's
sizes and drawn in one projection at one scale (tools/blocks.py). The board draws one block per remaining block, in
formation, so a mini shows its strength at a glance.

Usage: build_art.py [--minis-only] <HQ vassal-V4 dir> <Source Files dir> <out dir> [<portraits dir>]
  --minis-only: write only the mini_*.png block pictures (no labels, figures, tiles, cards or sounds).
"""
import os, sys, glob
from PIL import Image, ImageDraw, ImageFilter, ImageEnhance
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import blocks

MINIS_ONLY = '--minis-only' in sys.argv
if MINIS_ONLY: sys.argv.remove('--minis-only')
HQ, SRC, OUT = sys.argv[1], sys.argv[2], sys.argv[3]
IMG = os.path.join(HQ, 'images', 'HQ')
os.makedirs(OUT, exist_ok=True)

NATION = {k: blocks.NATION[k] for k in ('fre', 'brit', 'port')}   # the base game's armies
# (from the v4 HQ stickers; build_nations.py, run next, replaces them with the 2026 Army Reference Card stickers wherever
# those are better: every unit but the French Leader, docs/handover.md "Sticker sources")
ARM = blocks.ARM

def copy_scaled(src, dst, size=None):
    im = Image.open(src).convert('RGBA')
    if size: im.thumbnail(size, Image.LANCZOS)
    im.save(dst)

made = []
# British Highland Infantry and Rocket Artillery have no HQ sticker: the module's own (same scale) stand in (GX02 Waterloo)
EXTRA = [os.path.join(HQ, 'images', 'orig', 'brit_HI.png'), os.path.join(HQ, 'images', 'brit_RA.png')]
for f in sorted(glob.glob(os.path.join(IMG, '*_*.png'))) + [x for x in EXTRA if os.path.exists(x) and not os.path.exists(os.path.join(IMG, os.path.basename(x)))]:
    base = os.path.basename(f)[:-4]
    nat, code = base.split('_', 1)
    if nat not in NATION or code not in ARM:
        continue
    if os.path.getsize(f) == 0:
        print('skip empty', f); continue
    out = os.path.join(OUT, 'mini_%s_%s.png' % (nat, code))
    blocks.block(f, ARM[code], nat, out)
    if not MINIS_ONLY: copy_scaled(f, os.path.join(OUT, 'label_%s_%s.png' % (nat, code)))
    made.append(out)
print('minis:', len(made))
if MINIS_ONLY: sys.exit(0)

for t in ['Forest', 'Hill', 'HillRugged', 'Town', 'TownWindmill', 'SandQuarry', 'River', 'RiverBend', 'RiverEnd', 'RiverY', 'RiverBridge', 'RiverBendBridge', 'RiverFord', 'RiverBendFord']:
    copy_scaled(os.path.join(IMG, 'Tile_%s.png' % t), os.path.join(OUT, 'tile_%s.png' % t))
for i in range(1, 5):
    copy_scaled(os.path.join(IMG, 'FR_square%d.png' % i), os.path.join(OUT, 'square_BOTTOM_%d.png' % i), (60, 60))
    copy_scaled(os.path.join(IMG, 'BR_square%d.png' % i), os.path.join(OUT, 'square_TOP_%d.png' % i), (60, 60))
copy_scaled(os.path.join(IMG, 'FR_Victory1.png'), os.path.join(OUT, 'vb_FRENCH.png'), (44, 40))
copy_scaled(os.path.join(IMG, 'BR_Victory1.png'), os.path.join(OUT, 'vb_ALLIES.png'), (44, 40))
faces = {'INFANTRY': 0, 'CAVALRY': 2, 'ARTILLERY': 3, 'SABRE': 4, 'FLAG': 5}
for k, v in faces.items():
    copy_scaled(os.path.join(HQ, 'dice', '0_%d.png' % v), os.path.join(OUT, 'die_%s.png' % k), (64, 64))
CARD = {
    'SCOUT_LEFT': 'Scout_LeftFlank(x2)', 'SCOUT_CENTER': 'Scout_Center(x2)', 'SCOUT_RIGHT': 'Scout_RightFlank(x2)',
    'PROBE_LEFT': 'Probe_LeftFlank(x4)', 'PROBE_CENTER': 'Probe_Center(x6)', 'PROBE_RIGHT': 'Probe_RightFlank(x4)',
    'ATTACK_LEFT': 'Attack_LeftFlank(x4)', 'ATTACK_CENTER': 'Attack_Center(x6)', 'ATTACK_RIGHT': 'Attack_RightFlank(x4)',
    'ASSAULT_LEFT': 'Assault_LeftFlank(x2)', 'ASSAULT_CENTER': 'Assault_Center(x2)', 'ASSAULT_RIGHT': 'Assault_RightFlank(x2)',
    'COORDINATED_ADVANCE': 'CoordinatedAdvance(x2)', 'FLANK_ATTACK': 'FlankAttack(x2)', 'FORWARD': 'Forward(x2)',
    'RECON_IN_FORCE': 'ReconInForce(x2)', 'BAYONET_CHARGE': 'BayonetCharge(x2)', 'BOMBARD': 'Bombard(x2)',
    'CAVALRY_CHARGE': 'CavalryCharge(x3)', 'COUNTER_ATTACK': 'Counter-Attack(x2)', 'ELAN': 'Elan(x1)',
    'FIRE_AND_HOLD': 'FireAndHold(x2)', 'FIRST_STRIKE': 'FirstStrike(x2)', 'FORCE_MARCH': 'ForceMarch(x2)',
    'GIVE_THEM_COLD_STEEL': 'GiveThemTheColdSteel(x1)', 'LEADERSHIP': 'Leadership(x2)', 'LA_GRANDE_MANOEUVRE': 'LaGrandeManoeuvre(x1)',
    'RALLY': 'Rally(x1)', 'SHORT_SUPPLY': 'ShortSupply(x1)', 'BACK': 'Back',
}
# No quality loss (Mark, 4 Nov 2026): at most one conversion, at the best quality the format allows.
# The card scans are lossless GIFs: kept lossless as PNG (exact pixels, same palette).
for k, v in CARD.items():
    Image.open(os.path.join(HQ, 'cards-hq', 'Card_%s.gif' % v)).save(os.path.join(OUT, 'card_%s.png' % k), optimize=True)
side = os.path.join(SRC, 'CCN Side Icons')
copy_scaled(os.path.join(side, 'Napoleon by David 60.jpg'), os.path.join(OUT, 'portrait_FRENCH.png'))
copy_scaled(os.path.join(side, 'Wellington by Goya 60.png'), os.path.join(OUT, 'portrait_ALLIES.png'))
# Public-domain commander portraits (Wikimedia Commons; Mark, 5 Nov 2026), from the portraits folder beside the art
# sources (iCloud Drive CCUE/CCN/src/portraits, with SOURCES.txt), given as the 4th argument: head and collar, 84 x 106 (the
# header's 34 x 43 at 2x), one resize, no compression.
PORTRAITS = sys.argv[4] if len(sys.argv) > 4 else None
for src, dst, box in [('Wellington_Lawrence_1815_Apsley_House.jpg', 'ldr_ENG_Wellington_1815.png', (215, 150, 615, 655))]:   # Lawrence, c. 1815-16 (960 px)
    p = os.path.join(PORTRAITS, src) if PORTRAITS else None
    if p and os.path.exists(p):
        Image.open(p).convert('RGB').crop(box).resize((84, 106), Image.LANCZOS).save(os.path.join(OUT, dst))
for snd in ['Roll_fewDice.mp3', 'Roll_moreDice.mp3']:
    p = os.path.join(SRC, 'Dice', snd)
    if os.path.exists(p) and os.path.getsize(p) > 0:
        open(os.path.join(OUT, snd), 'wb').write(open(p, 'rb').read())
board = os.path.join(os.path.dirname(HQ), 'C&C Napoleonics Map-4.jpg')
if os.path.exists(board) and os.path.getsize(board) > 0:
    Image.open(board).convert('RGB').resize((2250, 1500), Image.LANCZOS).save(os.path.join(OUT, 'board_standard.jpg'), quality=95, subsampling=0)   # 2250 x 1500: the hex geometry depends on it
import subprocess
subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'cutouts.py'), OUT, OUT], check=True)
print('done:', len(os.listdir(OUT)), 'files')

# Player aids (2026 revision, as delivered to GMT): optional 4th argument = folder holding
# CCN_2026_1_French_PlayerAid_PAGES.pdf and CCN_2026_2_British_PlayerAid_PAGES.pdf.
# Rendered losslessly (PNG) at AID_DPI (default 200), then saved once as JPEG q95 with full colour (no chroma subsampling).
# Pages: each PDF holds the Ranged Fire and Melee Tables (p1), the army's two reference cards (p2 infantry and artillery,
# p3 cavalry) and a back page (p4); the module's aid_<ARMY>-1/-2 are p2 and p3.
if len(sys.argv) > 4:
    dpi = os.environ.get('AID_DPI', '200')
    for pdf, stem in (('CCN_2026_1_French_PlayerAid_PAGES.pdf', 'aid_FRENCH'), ('CCN_2026_2_British_PlayerAid_PAGES.pdf', 'aid_BRITISH')):
        for page, n in ((2, 1), (3, 2)):
            tmp = os.path.join(OUT, '_aidtmp_%s_%d' % (stem, n))
            subprocess.run(['pdftoppm', '-r', dpi, '-f', str(page), '-l', str(page), '-singlefile', '-png', os.path.join(sys.argv[4], pdf), tmp], check=True)
            Image.open(tmp + '.png').convert('RGB').save(os.path.join(OUT, '%s-%d.jpg' % (stem, n)), quality=95, subsampling=0)
            os.remove(tmp + '.png')   # the intermediate render this script made

# The French Conscript counter (marker_conscript.png), cut from the 2026 French Army Reference Card when it is in the
# player-aid folder (4th argument), or from the PDF named by CONSCRIPT_ARC: tools/make_conscript_marker.py
arc = os.environ.get('CONSCRIPT_ARC') or (os.path.join(sys.argv[4], 'CCN_2026_French_Army_Reference_Card.pdf') if len(sys.argv) > 4 else '')
if arc and os.path.exists(arc):
    subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'make_conscript_marker.py'), arc, OUT], check=True)

# Blank card faces for translated cards (title/text removed) + layout boxes
subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'i18n', 'card_blanks.py'), OUT], check=True)

# Synthesised battlefield sounds (the v5 module's card/dice sounds are converted separately to snd_v5_*.wav with ffmpeg)
subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'sounds.py'), OUT], check=True)

# the Frozen Lake tile, made from the Lake tile (Mark, 6 Nov 2026)
if os.path.exists(os.path.join(OUT, 'tile_Lake.png')):
    subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'make_frozen_lake.py'), OUT], check=True)
    print('tile_LakeFrozen.png made')

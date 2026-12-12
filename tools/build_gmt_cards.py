# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
"""Card images for the GMT deck: the green Generals, Marshals & Tacticians Command cards (gmt_<CARD>.jpg, gmt_BACK.jpg)
and the Tactician cards (tac_<CARD>.jpg, tac_BACK.jpg), from the Classic scans in art_src/cards/classic and the
redrawn faces in art_src/cards/updated (Updated Design: tac_<CARD>.jpg; Classic alternative kept as tac_<CARD>_classic.jpg
for the cards that alternate).  Then tools/i18n/gmt_blanks.py makes their blank faces for the other languages.
python3 build_gmt_cards.py <art_src/cards> <art out>"""
import sys, os, glob, re, shutil
from PIL import Image

src, out = sys.argv[1], sys.argv[2]
W, H = 375, 525

COMMAND = {
    'ScoutLeft': 'SCOUT_LEFT', 'ScoutCenter': 'SCOUT_CENTER', 'ScoutRight': 'SCOUT_RIGHT',
    'ProbeLeft': 'PROBE_LEFT', 'ProbeCenter': 'PROBE_CENTER', 'ProbeRight': 'PROBE_RIGHT',
    'AttackLeft': 'ATTACK_LEFT', 'AttackCenter': 'ATTACK_CENTER', 'AttackRight': 'ATTACK_RIGHT',
    'AssaultLeft': 'ASSAULT_LEFT', 'AssaultCenter': 'ASSAULT_CENTER', 'AssaultRight': 'ASSAULT_RIGHT',
    'CoordinatedAdv': 'COORDINATED_ADVANCE', 'FlankAttack': 'FLANK_ATTACK', 'Forward': 'FORWARD', 'Recon': 'RECON_IN_FORCE',
    'BayonetCharge': 'BAYONET_CHARGE', 'Bombard': 'BOMBARD', 'CavCharge': 'CAVALRY_CHARGE', 'CounterAttack': 'COUNTER_ATTACK',
    'Elan': 'ELAN', 'FireHold': 'FIRE_AND_HOLD', 'ForceMarch': 'FORCE_MARCH', 'GiveColdSteel': 'GIVE_THEM_COLD_STEEL',
    'LaGrandeMan': 'LA_GRANDE_MANOEUVRE', 'Leadership': 'LEADERSHIP', 'Rally': 'RALLY',
    'TakeCommandAny': 'TAKE_COMMAND_ANY', 'TakeCommandLeft': 'TAKE_COMMAND_LEFT', 'TakeCommandCenter': 'TAKE_COMMAND_CENTER',
    'TakeCommandRight': 'TAKE_COMMAND_RIGHT',
}
TACTICIAN = {
    'ArtyCombatBonus': 'ARTILLERY_COMBAT_BONUS', 'ArtyCanister': 'ARTILLERY_CANISTER', 'ArtyReposition': 'ARTILLERY_REPOSITION',
    'BattleBackBonus': 'BATTLE_BACK_BONUS', 'BattlefieldSmoke': 'BATTLEFIELD_SMOKE', 'BreakTheSquare': 'BREAK_THE_SQUARE',
    'CallForwardReserves': 'CALL_FORWARD_RESERVES', 'CavForward': 'CAVALRY_FORWARD', 'CavLeader': 'CAVALRY_LEADER',
    'ChargeIfCharged': 'CHARGE_IF_CHARGED', 'FirstStrike': 'FIRST_STRIKE', 'HastySquare': 'HASTY_SQUARE',
    'HoldLineLeader': 'HOLD_THE_LINE_LEADER', 'InfCombatFirst': 'INFANTRY_COMBAT_FIRST', 'InfForwardLeader': 'INFANTRY_FORWARD_LEADER',
    'InfMeleeLeader': 'INFANTRY_MELEE_LEADER', 'InfRangedLeader': 'INFANTRY_RANGED_LEADER', 'SuperbInfTraining': 'SUPERB_INFANTRY_TRAINING',
    'InspiredInfLeader': 'INSPIRED_INFANTRY_LEADER', 'LeaderBonus': 'LEADER_BONUS_ORDERS', 'LeaderFallBack': 'LEADER_ORDERS_FALL_BACK',
    'LeaderUnitReform': 'LEADER_UNIT_REFORM', 'LightInfSkirmish': 'LIGHT_INFANTRY_SKIRMISH', 'LoopHoleBuildings': 'LOOP_HOLE_BUILDINGS',
    'Sappers': 'SAPPERS', 'ShortSupply': 'SHORT_SUPPLY', 'CapableTactician': 'CAPABLE_TACTICIAN',
}
# redrawn faces (art_src/cards/updated): superseding, or the Updated Design of an alternating card
UPDATED = {
    'BreakTheSquare': 'BREAK_THE_SQUARE', 'LeaderOrdersFallBack': 'LEADER_ORDERS_FALL_BACK',
    'SuperbInfantryTraining': 'SUPERB_INFANTRY_TRAINING', 'LeaderUnitReform': 'LEADER_UNIT_REFORM',
    'CallForwardReserves_modified': 'CALL_FORWARD_RESERVES', 'ShortSupply': 'SHORT_SUPPLY',
}
# Call Forward Reserves (Mark, 4 Nov 2026): the Classic face is not the GMT print but Mark's redraw with the wording
# clarified (art_src/cards/updated/CallForwardReserves.jpg); the Updated Design is Richard Borg's modified card.
CLASSIC_REDRAWN = {'CallForwardReserves': 'CALL_FORWARD_RESERVES'}
ALTERNATE = {'CALL_FORWARD_RESERVES', 'SHORT_SUPPLY'}

def save(src_path, name):
    """No quality loss (Mark, 4 Nov 2026): a JPEG scan already at W x H is copied byte for byte; anything else is
    converted once, at q95 with full colour (no chroma subsampling)."""
    im = Image.open(src_path)
    if im.format == 'JPEG' and im.size == (W, H) and name.endswith('.jpg'):
        shutil.copyfile(src_path, os.path.join(out, name)); return
    im.convert('RGB').resize((W, H), Image.LANCZOS).save(os.path.join(out, name), quality=95, subsampling=0)

n = 0
for f in glob.glob(os.path.join(src, 'classic', '*.jpg')):
    b = os.path.basename(f)
    m = re.match(r'CC([CM])-[\d-]+-([A-Za-z]+)\(', b)
    if not m: continue
    table = COMMAND if m.group(1) == 'C' else TACTICIAN
    card = table.get(m.group(2))
    if not card: print('unmapped', b); continue
    prefix = 'gmt_' if m.group(1) == 'C' else 'tac_'
    save(f, prefix + card + ('_classic.jpg' if prefix == 'tac_' and card in ALTERNATE else '.jpg'))
    if prefix == 'tac_' and card in ALTERNATE: pass
    n += 1
save(os.path.join(src, 'classic', 'command_back.jpg'), 'gmt_BACK.jpg')
save(os.path.join(src, 'classic', 'tactician_back.jpg'), 'tac_BACK.jpg')
for f in glob.glob(os.path.join(src, 'updated', '*')):
    stem = os.path.splitext(os.path.basename(f))[0]
    if stem == 'ShortSupply_command_base':      # the base game Command card, Updated Design
        save(f, 'card_SHORT_SUPPLY_updated.jpg'); n += 1; continue
    card = UPDATED.get(stem)
    if card: save(f, 'tac_' + card + '.jpg'); n += 1
    if stem in CLASSIC_REDRAWN: save(f, 'tac_' + CLASSIC_REDRAWN[stem] + '_classic.jpg'); n += 1
# the Tactician cards that are not redrawn (and the Classic alternatives) need a plain tac_<CARD>.jpg too
for card in set(TACTICIAN.values()):
    if not os.path.exists(os.path.join(out, 'tac_' + card + '.jpg')):
        c = os.path.join(out, 'tac_' + card + '_classic.jpg')
        if os.path.exists(c): shutil.copyfile(c, os.path.join(out, 'tac_' + card + '.jpg'))   # a copy, not a re-save
missing = [c for c in list(COMMAND.values()) if not os.path.exists(os.path.join(out, 'gmt_' + c + '.jpg'))] + \
          [c for c in TACTICIAN.values() if not os.path.exists(os.path.join(out, 'tac_' + c + '.jpg'))]
print('wrote', n, 'faces; missing:', missing)

# Blank faces (printed text removed) + gmt_layout.json, for the faces drawn in the module's other languages
import subprocess
subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'i18n', 'gmt_blanks.py'), out], check=True)

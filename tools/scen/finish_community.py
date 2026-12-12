# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
import re, sys, os
OUT = '/home/claude/ccnue/engine/src/ccnue/scenarios'
D = '/home/claude/v5c/out'
LN = {'HATRY': 'Hatry', 'MONTAIGU': 'Montaigu', 'QUASDANOVICH': 'Quasdanovich', 'MARCEAU': 'Marceau', 'BEAULIEU': 'Beaulieu', 'MORLOT': 'Morlot', 'Ar._CHARLES': 'Archduke_Charles', 'Pr._ORANGE': 'Prince_of_Orange', 'LEFEBVRE': 'Lefebvre'}
S = {
 'GG00': dict(name='The Lost Battle', date='13 February 1809', campaign='Imaginary (teaching scenario)', designer='Guillaume Gleize',
   sides=['side: TOP Allied BRITISH cards=4 commander=', 'side: BOTTOM French FRENCH cards=6 first commander='], banners=7,
   extra=['objective: BOTH temporary each 9,5 3,6'],
   rules=['Use this battle to teach a new player and give the newcomer the French side.', 'Use the basic deck and no Tactician cards.',
          'Each town hex is a Temporary Victory Banner Objective (Turn Start) worth 1 banner to the side that occupies it.', 'The river is fordable.']),
 'GG06': dict(name='Fleurus', date='26 June 1794', campaign='First Coalition (1792-1797)', designer='Guillaume Gleize',
   sides=['side: TOP Allied AUSTRIAN cards=5 first commander=Princes_of_Coburg_and_Orange', 'side: BOTTOM French FRENCH cards=5 commander=Generals_Jourdan_and_Kléber'], banners=9,
   extra=['tactician: TOP 3', 'tactician: BOTTOM 3', 'objective: TOP temporary eachclear 8,5 11,5 5,6 3,7 12,7 6,8', 'objectivesatstart: yes'],
   rules=['Each building hex not occupied by French troops gives the Allies one Victory Banner (Turn Start). The Allies start with 1 Victory Banner.',
          'The French infantry is not yet very experienced: French Line Infantry do not get +1 die in melee against enemy infantry, and retreat 2 hexes for each flag (Conscripts, as in the designer\'s set-up).',
          'French balloon watching: when a Scout card is played (Allied or French), the French player may immediately view the full Allied hand. (Not enforced by the module.)',
          'Dutch units use the Portuguese army (brown blocks).', 'The Sambre river is fordable.']),
 'MM11': dict(name='Jemappes', date='6 November 1792', campaign='First Coalition (1792-1797)', designer='Mark McGilchrist',
   sides=['side: TOP Austrian AUSTRIAN cards=5 commander=Duke_Albert_of_Saxe-Teschen', 'side: BOTTOM French FRENCH cards=5 first commander=General_Dumouriez'], banners=6,
   extra=['tactician: TOP 3', 'tactician: BOTTOM 3', 'objective: BOTH temporary group 4,1 5,1', 'streams: noreduction'],
   rules=['The two town hexes form a Temporary Group Victory Banner Objective worth 1 banner to the side that occupies both at the start of its turn.',
          'The river fords stop movement, but do not have any battle reduction.', 'Republican French have no Leaders.', 'All cavalry has 3 blocks at most.',
          'French Line Infantry retreat 2 hexes for each flag they cannot ignore.',
          'Optional (not in the module): the French player may discard a single Tactician card at the end of his turn to move a single unit 1 hex; that unit may not battle.'],
   river_fordable=True, cav3=True, french_ln='retreat2'),
 'MM16': dict(name='Valutino Gora', date='19 August 1812', campaign='French invasion of Russia (1812)', designer='Mark McGilchrist',
   sides=['side: TOP Russian RUSSIAN cards=5 commander=Barclay_de_Tolly portrait=ldr_RUS_Barclay.png', 'side: BOTTOM French FRENCH cards=5 first commander=Ney portrait=ldr_FRA_Ney.png'], banners=7,
   extra=['tactician: TOP 4', 'tactician: BOTTOM 4', 'motherrussia: TOP INFANTRY ARTILLERY FLAG', 'exit: BOTTOM per=1'],
   rules=['The Stragan River is fordable.', 'Gudin is a Leader of Honor. (Not enforced by the module yet.)',
          'The French gain one Victory Banner for each French unit that exits the battlefield from any Russian baseline hex.',
          'Pre-Battle Mother Russia Roll rule is in effect. Sabre and cavalry rolls have no effect.']),
 'MB01': dict(name='Issy', date='2 July 1815', campaign='Seventh Coalition (1815)', designer='Mark Benson',
   sides=['side: TOP Prussian PRUSSIAN cards=4 first commander=Zeithen portrait=ldr_PRU_Ziethen.png', 'side: BOTTOM French FRENCH cards=5 commander=Vandamme portrait=ldr_FRA_Vandamme.png'], banners=7,
   extra=['ironwill: TOP 4', 'tactician: TOP 3', 'tactician: BOTTOM 4', 'objective: BOTTOM temporary majority worth=2 8,8 6,9 9,9', 'objective: TOP temporary each 8,8 6,9 9,9'],
   rules=['The 3 town hexes of Vanves and Issy form a Temporary Majority Victory Banner Objective worth 2 French Victory Banners when the French occupy the absolute majority of these hexes at the start of the turn.',
          'The Prussian player gains 1 Temporary Victory Banner at the start of the turn for each Vanves and Issy town hex a Prussian unit occupies.']),
 'MB02': dict(name='Césanne (Cesana-Torinese)', date='21 June 1815', campaign='Seventh Coalition (1815)', designer='Mark Benson',
   sides=['side: TOP Austrian AUSTRIAN cards=5 commander=Major_Pirquet', 'side: BOTTOM French FRENCH cards=5 first commander='], banners=4,
   extra=['tactician: TOP 3', 'tactician: BOTTOM 2', 'objective: BOTH temporary majority 4,4 5,4 3,4 5,3', 'objective: BOTH temporary majority 7,4 8,4 9,4 10,4 11,4 7,5', 'objectivesatstart: yes'],
   rules=['All river tiles are fordable with the exception of the Dora Riparia (after the bridge at the town).',
          'The side whose units occupy more of the four hexes comprising Césanne town, the adjacent forest and bridge hexes than the other gains a banner at turn start. The banner is immediately lost when neither side retains a majority. The Austrian side starts the game with 1 banner.',
          'The side whose units occupy more of the main forest hexes than the other gains a banner at turn start. The banner is immediately lost when neither side retains a majority.',
          'Optional (not in the module): one Tactician card mentioning cavalry or artillery may be exchanged for a fresh draw at the end of the turn.',
          'The marsh tiles represent rough, alpine terrain.'],
   impassable=['6,1', '6,2']),
}
for code, m in S.items():
    src = open(os.path.join(D, code + '.txt')).read().splitlines()
    body = [l for l in src if l.startswith(('terrain:', 'label:', 'unit:', 'leader:', 'fieldworks:', 'rivertile:'))]
    out = ['code: ' + code, 'collection: Community', 'campaign: ' + m['campaign'], 'designer: ' + m['designer'], 'official: no',
           'name: ' + m['name'], 'date: ' + m['date'], 'board: 13 9'] + m['sides'] + ['banners: %d' % m['banners']] + m['extra']
    for l in body:
        if l.startswith('terrain: RIVER ') and m.get('river_fordable'): l = l.replace('terrain: RIVER ', 'terrain: FORDABLE_RIVER ')
        if l.startswith('terrain: FORDABLE_RIVER ') and m.get('impassable'):
            hx = l.split()[2:]; keep = [h for h in hx if h not in m['impassable']]; imp = [h for h in hx if h in m['impassable']]
            l = 'terrain: FORDABLE_RIVER ' + ' '.join(keep)
            if imp: out.append('terrain: RIVER ' + ' '.join(imp))
        if l.startswith('leader:'):
            w = l.split(); w[3] = LN.get(w[3], w[3]); l = ' '.join(w)
        if l.startswith('unit:'):
            w = l.split()
            if m.get('cav3') and w[3] in ('LC', 'HC', 'CU', 'LNCR', 'COS'): w = [x for x in w if not x.startswith('blocks=')] + ['blocks=3']
            if m.get('french_ln') and w[2] == 'FRENCH' and w[3] == 'LN': w.append(m['french_ln'])
            l = ' '.join(w)
        out.append(l)
    out += ['rule: ' + r for r in m['rules']]
    open(os.path.join(OUT, code + '.txt'), 'w').write('\n'.join(out) + '\n')
    notes = open('/home/claude/v5c/notes/' + code + '.txt').read()
    hb = notes.split('Historical Background', 1)[-1]
    hb = re.split(r'The stage is set|Battle Notes', hb)[0].strip()
    hb = re.sub(r'\s*\n\s*', '\n', hb)
    open(os.path.join(OUT, code + '.notes.txt'), 'w').write(hb + '\n')
    print(code, len(out), 'lines;', len(hb), 'chars of background')

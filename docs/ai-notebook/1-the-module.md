Commands & Colors: Napoleonics - Ultimate Edition for Vassal (CCN UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Napoleonics - Ultimate Edition for Vassal 0.1.549: module description and reuse guide

Generated from the source at packaging (2 Jan 2027, cc-ue-core v0.262.1 (07d324c)). It travels with the release: `CCNapoleonicsUltimate.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Napoleonics - Ultimate Edition for Vassal (in the Vassal library; outside Vassal, "Commands & Colors: Napoleonics - Ultimate Edition for Vassal for Vassal")
- **Version:** 0.1.549; **library description:** Taking Napoleonics fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccnue` (game) on `ccue` (shared core, cc-ue-core v0.262.1 (07d324c))

A fully rules-enforced Vassal module for Richard Borg's Commands & Colors: Napoleonics (GMT Games), "CCN UE": the first of the Ultimate Edition modules, and the one whose architecture the others share through the core (`ccue`). The module plays the rules for the players: it offers only legal orders, moves and battles, rolls and resolves combat, retreats, squares, national rules and Tactician cards, and keeps the game record.

**For players:** standard, Epic and Grand Battles games on the Vassal server, by email, hot seat or against the computer player (Bernabotte); the scenarios of the base game and the expansions with Community scenarios from commandsandcolors.net, in a scenario browser; three looks (v4, v5 and the new style) with blocks or figures; eleven interface languages; a tutorial; the rule books under Help; dice rolled on a secure server; and logs that the v5 module can also read. Editions: the full module, a public build without the computer player (also preset "for v4 players" and "for v5 players"), and a Guest build that joins and opens games.

**For developers:** the whole game is a scenario plus a log of actions that carry their own dice, so saves, logs, online play, undo and the computer player are all replay. The rules engine is plain Java with no Vassal dependency, tested by forced-dice rule checks and random-game soaks. Unofficial: not a GMT product and not endorsed by GMT Games or Richard Borg.

### Editions built from this source
- `tools/package.sh <ver>`: the full module and the source bundle (commit first: the bundle holds the history)
- `tools/package.sh <ver> --guest`: the Guest Module, build/CCNapoleonicsUltimate-Guest.vmod (Mark, 22 Nov 2026: "can CCN have a guest like Ancients (lite version)?"; cc-ue-core standards, "The Guest Module"): the same code, name and version WITHOUT the set-up code (ccnue/vassal/Setup), the scenario library, the computer players and their battle plans, the box covers and the source; it joins games and opens game files (each game ca…
- `tools/package.sh <ver> --public --style V4|V5`: the same public build "for v4 players" / "for v5 players" (CCNapoleonicsUltimate-v4.vmod, -v5.vmod): its first opening takes that style without asking; same name and room.
- `tools/package.sh <ver> --public`: the public build, build/CCNapoleonicsUltimate-Public.vmod (Mark, 23 Nov 2026, "I take the recommendation"): the same code, name and version WITHOUT the computer players, their battle plans, the figures' art and the source; it sets up and plays every game, and finds itself public by the missing bot class (CCNUEModule.PUBLIC: no computer opponent, no visual extras beyond v5's sounds).

### What is new in 0.1.549

```
0.1.549 - The hand in its own window for everyone; Marengo's brook
* The hand now opens in its own window once the cards are dealt, also if you docked it before that became the default: a "docked" saved by an earlier version is set aside once. If you dock it again after that, it stays docked. The window keeps its place and size (Mark's report on 0.1.548; core v0.261.2).
* Hand layout, in the Cards menu and in Settings, now starts with "In its own window", ticked while the hand is in its window. Choose it to open the window; choose a docked layout to dock the hand there.
* Marengo (Community, Guillaume Gleize), new games: battling into the Fontanone brook no longer costs a die. As the scenario says, only a unit in the brook battles with 1 die less. The hover card and the combat dice both show this. Games begun earlier play as they did.
* The terrain hover card now shows a stream's own battle rules where it still showed the standard ones: no dice lost at a stream without battle restrictions (Jemappes, for example), 2 dice fewer for cavalry battling out of the Pancza (Raab), and ranged fire into a stream where that costs a die too. The dice rolled there were already right.
* Core v0.262.1 (from v0.255.0). Still to come in 0.1.550: window names ending with the game id, Recently played in the scenario browser, the scenario browser's shared frame and its cut-off check, the prompt's question never under its buttons, block pictures from the stickers (Leaders shaded as their units), Settings in core's four tabs, and no reaction question without a card against the bot or in solo.
```

### Materials in the module

Counted from the built module `CCNapoleonicsUltimate.vmod`. Families are the file-name prefix before the first `_`.

**Images:** 1066 files, 118.6 MB

| Family | Files | MB | Examples |
|---|---:|---:|---|
| `ldr` | 191 | 0.70 | `ldr_AUS_Bellegarde.png`, `ldr_AUS_Charles.png`, `ldr_AUS_Colloredo.png` |
| `tile` | 94 | 20.16 | `tile_Castle.png`, `tile_Church.png`, `tile_FieldWorksClear.png` |
| `fig` | 93 | 4.28 | `fig_aut_CU.png`, `fig_aut_FA.png`, `fig_aut_GR.png` |
| `label` | 93 | 1.36 | `label_aut_CU.png`, `label_aut_FA.png`, `label_aut_GR.png` |
| `mini` | 93 | 1.44 | `mini_aut_CU.png`, `mini_aut_FA.png`, `mini_aut_GR.png` |
| `pc` | 92 | 22.78 | `pc_Alten_B.png`, `pc_Alten_F.png`, `pc_Augereau_B.png` |
| `gmt` | 64 | 6.81 | `gmt_ASSAULT_CENTER.jpg`, `gmt_ASSAULT_CENTER_blank.png`, `gmt_ASSAULT_LEFT.jpg` |
| `card` | 60 | 10.41 | `card_ASSAULT_CENTER.jpg`, `card_ASSAULT_CENTER_blank.jpg`, `card_ASSAULT_LEFT.jpg` |
| `tac` | 57 | 7.14 | `tac_ARTILLERY_CANISTER.jpg`, `tac_ARTILLERY_CANISTER_blank.png`, `tac_ARTILLERY_COMBAT_BONUS.jpg` |
| `loh` | 52 | 0.90 | `loh_Alten.png`, `loh_Augereau.png`, `loh_Bagration.png` |
| `v5` | 28 | 0.05 | `v5_hand_default_al.png`, `v5_hand_default_fr.png`, `v5_hand_discard.png` |
| `v4tb` | 26 | 0.30 | `v4tb_aids.png`, `v4tb_allies.png`, `v4tb_bg_courier.jpg` |
| `aid` | 22 | 26.42 | `aid_AUSTRIAN-1.png`, `aid_AUSTRIAN-2.png`, `aid_BRITISH-1.png` |
| `crule` | 14 | 7.44 | `crule_borodino-1.jpg`, `crule_borodino-2.jpg`, `crule_borodino-3.jpg` |
| `v4h` | 13 | 0.19 | `v4h_bg_allies.jpg`, `v4h_bg_french.jpg`, `v4h_bg_special.jpg` |
| `square` | 12 | 0.07 | `square_BOTTOM_1.png`, `square_BOTTOM_2.png`, `square_BOTTOM_3.png` |
| `box` | 8 | 2.26 | `box_base.jpg`, `box_exp1.jpg`, `box_exp2.jpg` |
| `vb` | 8 | 0.03 | `vb_ALLIES.png`, `vb_AUSTRIAN.png`, `vb_BRITISH.png` |
| `sqtrack` | 7 | 0.54 | `sqtrack_board.png`, `sqtrack_slot_1.png`, `sqtrack_slot_2.png` |
| `garrison` | 6 | 0.02 | `garrison_aus.png`, `garrison_brit.png`, `garrison_fre.png` |
| `board` | 5 | 4.24 | `board_epic.jpg`, `board_grand.jpg`, `board_standard.jpg` |
| `die` | 5 | 0.01 | `die_ARTILLERY.png`, `die_CAVALRY.png`, `die_FLAG.png` |
| `fw` | 4 | 0.10 | `fw_cap_ccw.png`, `fw_cap_cw.png`, `fw_join_ccw.png` |
| `counter` | 3 | 0.09 | `counter_BM.png`, `counter_GU.png`, `counter_IW.png` |
| `hist` | 3 | 0.02 | `hist_ENG_Wellington.jpg`, `hist_FRA_Delaborde.jpg`, `hist_PRU_EugenWurttemberg.jpg` |
| `marker` | 3 | 0.12 | `marker_conscript.png`, `marker_hungarian.png`, `marker_paper.png` |
| `portrait` | 2 | 0.01 | `portrait_ALLIES.png`, `portrait_FRENCH.png` |
| `v4` | 2 | 0.00 | `v4_attacker.png`, `v4_target.png` |
| (single files) | 6 | 0.74 | `about.png`, `avatar_BernaBot.png`, `ccnnet_logo.png` |

**Sounds:** 64 files, 23.9 MB

| Family | Files | MB | Examples |
|---|---:|---:|---|
| `snd` | 52 | 9.17 | `snd_banner_gain.wav`, `snd_banner_loss.wav`, `snd_battle_back_inf.wav` |
| `film` | 10 | 14.73 | `film_end.wav`, `film_intro_austrian.wav`, `film_intro_british_fifes.wav` |
| `roll` | 2 | 0.03 | `Roll_fewDice.mp3`, `Roll_moreDice.mp3` |

**Data resources:** `ccnue/ai (.txt)` 1; `ccnue/i18n (.properties)` 12; `ccnue/lessons (.txt)` 716; `ccnue/plans (.plan)` 2; `ccnue/scenarios (.json)` 2; `ccnue/scenarios (.tsv)` 2; `ccnue/scenarios (.txt)` 519

**Translations (keys per language):** da 5534, de 5534, en 5534, es 5534, fr 5534, it 5534, ja 5534, ko 5534, nl 5534, pl 5534, zh 5534

**Scenario catalogue** (`scenarios/catalogue.tsv`): 284 scenarios

<details><summary>CREDITS.txt</summary>

```
Commands & Colors: Napoleonics - UE: credits (licence terms: LICENSE.txt)
- Licence: see LICENSE.txt. Vassal module produced under GMT Games' Fan Creation Policy (gmtgames.com/t-licensing.aspx). All original game content for Commands & Colors: Napoleonics is copyright and TM GMT Games, LLC, and may be used only under that policy. An unofficial community project; not an official GMT Games release. Commands & Colors: Napoleonics is designed by Richard Borg and published by GMT Games, LLC. Module (c) 2026 Mark Benson: the game's own code under the Fan Module Source Licence 1.0, the shared UE core under the GNU LGPL 2.1.
- Ultimate Edition play-testing: Allan Blackwell, Marc Gliddon, Lars-Peder Jensen, Nick Parry.
- Derived from the rules logic and UI design of the CCN Vassal module version 5, whose credits still apply:
  - Module design & development: Mark Benson. commandsandcolors.net integration & v5 game piece graphics: Alessandro Crespi. Scenario Browser: Bart de Groot.
  - Module play-testing & creative input: Marianne Benson, Alessandro Crespi, Paul Evans, Jim Fardette, Jarib Flores, Guillaume Gleize, Marc Gliddon, Vince Hughes, Lars-Peder Jensen, Josh Kelso, Thomas Kenny, Richard Levell, Grant Linneberg, Torbjörn Lundberg, Dorian M, Mark McGilchrist, Minakami Yuki, Nick Parry, Robin Reeves, Bill Simoni, Stephen Thompson, Paul Tomlinson, Renaud Verlaque; and everyone who has used the beta modules and earlier versions.
  - Version 3 module design & development: Michel Dippel. The Vassal development team, for Vassal, the platform this module runs on.
- Unit stickers, board, tiles and cards: GMT Games art (Pascal Da Silva, Mark Simonitch, Rodger B. MacGowan, Donal Hegarty) from Mark Benson's CCN module sources.
- Illustrated leader portraits: Source Files/Leaders (CCN module art).
- Historical portraits (optional), public domain via Wikimedia Commons:
  - Bernabotte's avatar (the computer opponent): François Kinson, Jean-Baptiste Jules Bernadotte, Prince de Ponte-Corvo, roi de Suède, Maréchal de France (1818), with a cog added for the automaton. https://commons.wikimedia.org/wiki/File:Jean-Baptiste-Jules_Bernadotte,_Prince_de_Ponte-Corvo,_roi_de_Su%C3%A8de,_Mar%C3%A9chal_de_France_(1763-1844).jpg
  - Wellington: Francisco Goya, Portrait of the Duke of Wellington (1812-1814). https://commons.wikimedia.org/wiki/File:Francisco_Goya_-_Portrait_of_the_Duke_of_Wellington.jpg
  - Delaborde: Jean-Antoine Pinchon, Le general Henri-Francois Delaborde (1812). https://commons.wikimedia.org/wiki/File:Le_g%C3%A9n%C3%A9ral_Henri-Fran%C3%A7ois_Delaborde.jpg
- The 12 Days of Christmas banner (alpha builds only):
  - Napoleon: Robert Lefèvre, Portrait de Napoléon Ier en uniforme de colonel des chasseurs de la Garde (1809, Musée Carnavalet), public domain. https://commons.wikimedia.org/wiki/File:Robert_Lef%C3%A8vre_-_Portrait_de_Napol%C3%A9on_Ier_(1769-1821),_en_uniforme_de_colonel_des_chasseurs_de_la_Garde_-_P1068_-_Mus%C3%A9e_Carnavalet.jpg
  - Santa hat: Vanessa Kay, "Santa S Helper", CC BY 3.0 (https://creativecommons.org/licenses/by/3.0), cut out and repainted. https://commons.wikimedia.org/wiki/File:Santa_S_Helper_(54135682).jpeg
  - Beard: Santa Claus, Library of Congress (LCCN 95504975), public domain. https://commons.wikimedia.org/wiki/File:Santa_Claus_LCCN95504975.jpg
  - Sack cloth: Hessian 230 (Rico Cilliers and colormass via Poly Haven), CC0. The boxes in the sack are GMT Games' box covers; the "Napoleonics" lettering is GMT's.
  - Lettering: Caladea by Carolina Giovagnoli and Andrés Torresi (Huerta Tipográfica), SIL Open Font License 1.1 (art/alpha12_caladea_OFL.txt).
```
</details>

<details><summary>SOUND_CREDITS.txt</summary>

```
Commands & Colors: Napoleonics - UE: sound credits
- Gallop (cavalry and leaders) and the guns' team (artillery moves, the gallop slowed: tools/make_guns_move.sh): horse strides "grass" and "ground" from "Horse gallop on different surfaces" by congusbongus, OpenGameArt.org, derived from Freesound recordings by StephenSaldanha (SRS_Foley_Horse_Galloping.wav, CC0) and D4XX (Single Horse Galopp, CC0); arranged for several horses.
- Card, dice, bell and footstep sounds (the marching feet of infantry moves): from the CCN v5 Vassal module.
- Musket volleys, cannon, canister, Grand Battery and the cavalry melees: built from real recordings (tools/sounds_period.py), all CC0 from OpenGameArt.org:
  "Gunshots" by kurt (Black Powder.wav: black-powder shots, layered into a battalion's volley by ranks);
  "Cannon fire" by Thimras (cannon_fire_0.ogg);
  "Medieval Sound Effects: Weapon impacts" by Still North Media, posted by MedicineStorm (sabre on blade, blade and haft strikes);
  with the gallop above for the hooves.
- Infantry melee: the synthesised clashes (tools/sounds_melee_2026-11-03.py) with the lines' fire from the black-powder shots above.
- Bugle and collapse: synthesised (tools/sounds.py).
- Victory Banner calls (a bugle flourish for a banner won, "wah . wah . waaah" for a banner lost): synthesised (tools/make_banner_sounds.py).
- Rocket candidates (Rocket Battery): synthesised (tools/sounds_rockets.py); candidate D's burst is the cannon above, thinned.
- Musketry by unit size (file fire by blocks, ragged light infantry fire): built from the black-powder shots above (tools/sounds_musket_candidates.py).
```
</details>

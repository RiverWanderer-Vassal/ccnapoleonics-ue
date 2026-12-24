Commands & Colors: Napoleonics - Ultimate Edition for Vassal (CCN UE), the rules-enforced Vassal module. This file is a source for the "using the module" notebook: questions about the module itself (menus, buttons, options, online play, the computer player, films and reports). Questions about the game's rules belong to the rules notebook.

# Commands & Colors: Napoleonics - Ultimate Edition for Vassal 0.1.498: module description and reuse guide

Generated from the source at packaging (23 Dec 2026, cc-ue-core v0.112.1 (a45ca2d)). It travels with the release: `CCNapoleonicsUltimate.vmod`, its Guest/public builds, the version stub and the private source bundle. Part 1 says what the module is; Part 2 says how to reuse what it is made of.

## Part 1. The module

- **Name:** Commands & Colors: Napoleonics - Ultimate Edition for Vassal (in the Vassal library; outside Vassal, "Commands & Colors: Napoleonics - Ultimate Edition for Vassal for Vassal")
- **Version:** 0.1.498; **library description:** Taking Napoleonics fun to another level!
- **Vassal:** written for 3.8.0 and later; package `ccnue` (game) on `ccue` (shared core, cc-ue-core v0.112.1 (a45ca2d))

A fully rules-enforced Vassal module for Richard Borg's Commands & Colors: Napoleonics (GMT Games), "CCN UE": the first of the Ultimate Edition modules, and the one whose architecture the others share through the core (`ccue`). The module plays the rules for the players: it offers only legal orders, moves and battles, rolls and resolves combat, retreats, squares, national rules and Tactician cards, and keeps the game record.

**For players:** standard, Epic and Grand Battles games on the Vassal server, by email, hot seat or against the computer player (Bernabotte); the scenarios of the base game and the expansions with Community scenarios from commandsandcolors.net, in a scenario browser; three looks (v4, v5 and the new style) with blocks or figures; eleven interface languages; a tutorial; the rule books under Help; dice rolled on a secure server; and logs that the v5 module can also read. Editions: the full module, a public build without the computer player (also preset "for v4 players" and "for v5 players"), and a Guest build that joins and opens games.

**For developers:** the whole game is a scenario plus a log of actions that carry their own dice, so saves, logs, online play, undo and the computer player are all replay. The rules engine is plain Java with no Vassal dependency, tested by forced-dice rule checks and random-game soaks. Unofficial: not a GMT product and not endorsed by GMT Games or Richard Borg.

### Editions built from this source
- `tools/package.sh <ver>`: the full module and the source bundle (commit first: the bundle holds the history)
- `tools/package.sh <ver> --guest`: the Guest Module, build/CCNapoleonicsUltimate-Guest.vmod (Mark, 22 Nov 2026: "can CCN have a guest like Ancients (lite version)?"; cc-ue-core standards, "The Guest Module"): the same code, name and version WITHOUT the set-up code (ccnue/vassal/Setup), the scenario library, the computer players and their battle plans, the box covers and the source; it joins games and opens game files (each game ca…
- `tools/package.sh <ver> --public --style V4|V5`: the same public build "for v4 players" / "for v5 players" (CCNapoleonicsUltimate-v4.vmod, -v5.vmod): its first opening takes that style without asking; same name and room.
- `tools/package.sh <ver> --public`: the public build, build/CCNapoleonicsUltimate-Public.vmod (Mark, 23 Nov 2026, "I take the recommendation"): the same code, name and version WITHOUT the computer players, their battle plans, the figures' art and the source; it sets up and plays every game, and finds itself public by the missing bot class (CCNUEModule.PUBLIC: no computer opponent, no visual extras beyond v5's sounds).

### What is new in 0.1.498

```
0.1.498 (23 Dec 2026) - Changed words marked on the words themselves
- Scenario browser, Card faces: hovering the updated Call Forward Reserves card in another language marks the changed
  words on that language's own wording; the yellow marks had been placed where the English words sit (Mark: "the
  differences highlighting doesn't fully align to the actual new words"). English keeps its marks on the card's scan.
```

### Materials in the module

Counted from `art/` (no built module found). Families are the file-name prefix before the first `_`.

**Images:** 32 files, 0.2 MB

| Family | Files | MB | Examples |
|---|---:|---:|---|
| `v5` | 28 | 0.05 | `v5_hand_default_al.png`, `v5_hand_default_fr.png`, `v5_hand_discard.png` |
| `hist` | 2 | 0.01 | `hist_ENG_Wellington.jpg`, `hist_FRA_Delaborde.jpg` |
| (single files) | 2 | 0.11 | `avatar_BernaBot.png`, `ccnnet_logo.png` |

**Data resources:** `ccnue/i18n (.properties)` 12; `ccnue/lessons (.txt)` 716; `ccnue/plans (.plan)` 2; `ccnue/rules (.html)` 14; `ccnue/scenarios (.txt)` 518

**Translations (keys per language):** da 5180, de 5180, en 5180, es 5180, fr 5180, it 5180, ja 5180, ko 5180, nl 5180, pl 5180, zh 5180

**Scenario catalogue** (`scenarios/catalogue.tsv`): 284 scenarios

<details><summary>CREDITS.txt</summary>

```
Commands & Colors: Napoleonics - UE: credits (licence terms: LICENSE.txt)
- Licence: see LICENSE.txt. Vassal module produced under GMT Games' Fan Creation Policy (gmtgames.com/t-licensing.aspx). All original game content for Commands & Colors: Napoleonics is copyright and TM GMT Games, LLC, and may be used only under that policy. An unofficial community project; not an official GMT Games release. Commands & Colors: Napoleonics is designed by Richard Borg and published by GMT Games, LLC. Module (c) 2026 Mark Benson: the game's own code under the Fan Module Source Licence 1.0, the shared UE core under the GNU LGPL 2.1.
- Ultimate Edition play-testing: Lars-Peder Jensen, Nick Parry.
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

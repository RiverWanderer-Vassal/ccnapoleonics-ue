# CCN v6 — Dutch glossary (nl)

**Address form:** the imperative (gebiedende wijs) for instructions on cards, prompts and errors ("Speel een bevelkaart", "Geef een bevel aan 2 eenheden"), with informal "je/jouw" where the English says "you/your" (the usual register in Dutch board-game rules). Buttons and menu items use the infinitive ("Beweging beëindigen", "Carré vormen"), which is standard in Dutch software.

**Grammar strategy:**
- Unit names (`unit.*`) are all **singular** so the verb agrees: plural types take "-eenheid" ("Franse grenadierseenheid", "Britse Rifles-eenheid"); the others are singular mass nouns ("Franse lichte cavalerie").
- Side names (`army.*`) are country names (Frankrijk, Groot-Brittannië, Portugal): singular, so "{0} wint" and "omdat het … bezet" agree.
- Places (`place.*`) carry "een" ("een heuvel"); `terrainlc.*` carries the definite article ("de heuvel", "het bos") because de/het differs, so `place.objective` is "{0} ({1})".
- Locations in the middle of a log line are put in parentheses to keep sentences readable.

| English | Nederlands | Note |
|---|---|---|
| Command card | bevelkaart | de; pl. bevelkaarten. |
| Tactic card | tactiekkaart | de. |
| Section card | sectiekaart | de. |
| section | sectie | de. |
| Left Flank / Center / Right Flank | linkerflank / centrum / rechterflank | Panel headings capitalised. Short `flank.*` labels: links / centrum / rechts ("Frankrijk: links"). |
| order (verb) / issue an order | een bevel geven (aan); "Bevel aan {0}" | |
| ordered (state) | bevolen | "bevolen eenheden", "krijgt een bevel". |
| command (hand size) | commando | het. |
| unit | eenheid | de; pl. eenheden. |
| block(s) | blok / blokken | het. |
| Leader | aanvoerder | de. Covers generals and colonels alike; "leider" sounds political, "generaal" too narrow. |
| French Leader (unnamed) | Franse aanvoerder | |
| attached (Leader) | ingedeeld (bij) | |
| detach | (zich) losmaken | |
| Victory Banner(s) | overwinningsbanier(en) | de. "banier" kept distinct from "vlag" (die face). |
| battle (verb) | vechten | Noun "gevecht"; button "Vechten!". |
| ranged combat | afstandsgevecht; "vuur op afstand" in table titles | het. |
| melee | handgemeen | het. Concise, common Dutch wargame term. |
| battle back | terugvechten | |
| retreat | terugtocht / terugtrekken | |
| flag (die face) | vlag | de; pl. vlaggen. |
| sabre (die face) | sabel | de. |
| Inf / Cav / Art (die faces) | Inf / Cav / Art | Dutch spells "cavalerie", so the English labels work unchanged. |
| hit | treffer | de; pl. treffers. |
| die / dice | dobbelsteen / dobbelstenen | |
| Retire and Reform | Uitwijken en hergroeperen | |
| form square / in square | carré vormen / in carré | het carré; pl. carrés. |
| square track | carréspoor | het. |
| come out of square | het carré verlaten | |
| First Strike | Eerste slag | |
| Take Ground | terrein winnen | |
| Cavalry Breakthrough | cavaleriedoorbraak | de. |
| Bonus Attack | bonusaanval | de. |
| Combined Arms (Combat) | gecombineerde wapens | |
| Grand Battery | Grote Batterij | de. |
| Courier Rack | koeriersrek | het. EPIC: 5 open bevelkaarten, gedeeld door beide kanten. |
| Leader casualty check | verliescontrole aanvoerder | |
| Leader escape | ontsnappen | |
| baseline | basislijn | de. |
| hex | hex | de; pl. hexen. Usual Dutch wargame loan word. |
| boundary hex | grenshex | |
| Line Infantry | linie-infanterie | |
| Light Infantry | lichte infanterie | |
| Grenadiers | grenadiers / grenadierseenheid | |
| Rifles | Rifles (scherpschutters) / Rifles-eenheid | Kept as the British regimental name; "scherpschutters" in reference names to explain it. |
| Militia | militie / militie-infanterie | |
| Guard | Garde | Jonge Garde / Oude Garde. |
| Foot Artillery | voetartillerie | |
| Horse Artillery | rijdende artillerie | Historic Dutch term. |
| Light Cavalry | lichte cavalerie | |
| Heavy Cavalry | zware cavalerie | |
| Cuirassiers | kurassiers / kurassierseenheid | |
| Lancers | lansiers / lansierseenheid | |
| open ground | open terrein | |
| forest | bos | het. |
| hill | heuvel | de. |
| rugged hill | ruige heuvel | |
| town | dorp | het. CCN towns are mostly villages; "stad" would overstate them. |
| river | rivier | |
| fordable river | doorwaadbare rivier | |
| bridge | brug | |
| sand quarry | zandgroeve | |
| umpire override | scheidsrechtersingreep; short "ingreep" | |
| hot-seat | hot-seat | |
| observer | waarnemer | |
| Allies | Geallieerden | |
| player aid | spelershulp | |
| 2026 revision | druk 2026 | |

## Card titles
There is no Dutch edition of CCN, so the titles are translated: short, heading style.

| English | Nederlands |
|---|---|
| Scout (Left Flank / Center / Right Flank) | Verkenning (…) |
| Probe | Aftasten |
| Attack | Aanval |
| Assault | Bestorming |
| Coordinated Advance | Gecoördineerde opmars |
| Flank Attack | Flankaanval |
| Forward | Voorwaarts |
| Recon in Force | Gewelddadige verkenning (military term) |
| Bayonet Charge | Bajonetcharge |
| Bombard | Bombardement |
| Cavalry Charge | Cavaleriecharge |
| Counter-attack | Tegenaanval |
| Élan | Élan |
| Fire and Hold | Vuren en standhouden |
| First Strike | Eerste slag |
| Force March | Geforceerde mars |
| Give Them the Cold Steel | Geef ze het koude staal |
| Leadership | Leiderschap |
| La Grande Manoeuvre | La Grande Manoeuvre (kept) |
| Rally | Verzamelen |
| Short Supply | Bevoorradingstekort |

## Settled in the December 2026 review
One word per game term, matching the card (Mark, 22 Dec 2026). These rows are in force across the module and the private card and scenario text; where a row above differs, this section wins.

| English | Nederlands | Note |
|---|---|---|
| address | je | Never u. |
| section | sectie |  |
| Command card | bevelkaart | Lower case. |
| Tactician card | Tacticuskaart |  |
| Victory Banner | overwinningsbanier | "vlag" is only the die face. |
| eliminated (unit / Leader) | vernietigd / uitgeschakeld |  |
| battle back | terugvechten |  |
| Leader of Honor | eregeneraal |  |
| Scout / Probe (cards) | Verkenning (Verkenningskaart) / Aftasten |  |
| Leader casualty check | verliescontrole |  |
| Iron Will counter | IJzeren-wil-fiche |  |
| Mother Russia | Moedertje Rusland |  |
| Give Them the Cold Steel | Geef ze het koude staal |  |
| Take Command (card) | Neem het commando |  |
| Grand Battles; Generals, Marshals & Tacticians | (kept in English) | Product names: never translated. |

# Translating CCN v6 (Commands & Colors: Napoleonics, VASSAL module)

Source: tools/i18n/en.json — a flat JSON object, key → English template (~584 entries).
Output for language XX: tools/i18n/XX.json (same keys, translated values) and tools/i18n/glossary_XX.md.

## Who reads this
Players of a Napoleonic board wargame (GMT Games, designer Richard Borg). Tone: the game's own rulebook — clear, concise,
imperative for instructions, past/present tense narration for the battle log. Don't be chatty.

## Template rules (the checker enforces these: `python3 tools/i18n/check.py XX`)
- `{0}`, `{1}`… are inserted values: unit names ("French Line Infantry unit"), places ("a hill, French Left"),
  side/army names ("British"), card titles, numbers, dice lists, nested sentences. Keep every placeholder; reorder freely.
- Plurals: `{2|one:# hit|other:# hits}` — `#` is the number. Use your language's CLDR categories:
  da, de, en, es, it, nl: one / other. fr: one (0 and 1) / other. pl: one / few / many (also give other = many).
  ja, ko, zh: only `other` (e.g. `{2|other:#回}` or just write `{2|other:# 回命中}`).
- Keep HTML tags (`<b>`, `<i>`, `<br>`, `<font …>`) and their count. Keep `\n` line breaks in `cardface.*` (title split
  over two lines on the card) — choose a sensible break for your language (may be one line: then no \n).
- `*text*` in cardtext.* marks italic: keep the asterisks around the translated sentence.
- Keys you must NOT translate the meaning of: unit codes, proper names (Wellesley, Delaborde, Trant, Fergusson, Rolica/Roliça).
- `list.sep` is the separator between list items (", " in English; Japanese/Chinese use "、").
- Values must not be empty. English text is the fallback, so don't leave English unless it is genuinely the right word.

## House terminology (game terms — translate consistently, record each choice in the glossary)
Command card, Tactic card, Section card; Left Flank / Center / Right Flank (the three sections); order (verb: issue an order);
unit, block(s); Leader (a piece; "French Leader" = an unnamed Leader); Victory Banner(s); battle / ranged combat / melee;
battle back; retreat; flag (die face), sabre (die face), Inf / Cav / Art (die faces, short labels);
Retire and Reform; form square / in square / square track; First Strike; Take Ground; Cavalry Breakthrough; Bonus Attack;
Combined Arms (Combat); Grand Battery; Leader casualty check; Leader escape; baseline; hex; boundary hex;
Line Infantry, Light Infantry, Grenadiers, Rifles, Militia, Guard, Foot Artillery, Horse Artillery, Light Cavalry,
Heavy Cavalry, Cuirassiers, Lancers; terrain: open ground, forest, hill, rugged hill, town, river, fordable river,
bridge, sand quarry; umpire override; hot-seat; observer.
Card titles (card.*): use the established translation in your language if the game was published in it; otherwise translate
naturally and keep them short (they are headings). Unit names: nationality adjective + type ("unité d'infanterie de ligne
française" style is fine); keep them noun phrases that work as sentence subjects and objects.

## Glossary file (glossary_XX.md)
A table: English term | your term | note (gender/number, why chosen). ~60 rows covering the list above + card titles.
Reviewers approve this first, so make the choices explicit.

## Process
1. Write the glossary. 2. Translate all keys, using the glossary consistently. Write JSON with Python (json.dump, ensure_ascii=False).
3. Run the checker until 0 problems. 4. Spot-read 20 log lines (log.*) aloud in your head with sample values substituted
   to check grammar with real names (e.g. {0}="French Light Cavalry unit", {1}="a hill, French Center").

# Translating the CCN UE lessons

The lessons (engine/src/ccnue/lessons/<id>.txt) are the module's interactive tutorial: a coach window beside the real
module that tells the player what to do, lights the real button and waits for them to press it. Mark, 22 Dec 2026: "given
that we are headlining multi-language support, lessons in the selected language are pretty important." Testers from
every language start with them on Christmas Eve.

## The files
A translation is engine/src/ccnue/lessons/<id>_<lang>.txt. `python3 tools/i18n/lessons.py skeleton <lang> <id>` writes it:
for each line the player reads (title, rules, say, done, todo, hint, success) a comment with the English, then
`<8-hex key>: ` waiting for your text. Fill in the text after the key on the SAME line. Never change a key or the comments'
English; never add lines without a key. The module matches each line by its key; a line left empty stays English.
Steps, waits and the buttons a step lights come from the English file, so you only change words.

## Rules
- Read the whole English lesson first (<id>.txt) to see what each line is for: `say:` explains, `todo:` is the green
  instruction shown while the step waits, `done:` is shown when the step is done, `hint:` is short.
- Use the language's glossary (tools/i18n/glossary_<lang>.md): its address form (e.g. German infinitive imperative,
  French vous, Spanish tú), its game terms and card titles. Card names and game terms must be the same words the module
  uses everywhere else.
- **Button, menu, tab and field names in <b>…</b> must be the module's own words in that language**, exactly as the
  player sees them on screen (drop a trailing colon or "…" if the sentence reads better). Run
  `python3 tools/i18n/lessons.py terms <lang> <id>` to see the module's translation for each bold name and for every
  button the lesson lights (the "lit:" lines are certain; for the bold names, pick the key that belongs to the window the
  step is about, e.g. ui.browser.* in the scenario browser). If unsure, grep tools/i18n/en.json for the English label
  and take the same key from tools/i18n/<lang>.json. If no module string exists, translate naturally and consistently.
- Keep every HTML tag (<b>, <i>, <br>…) with the same count, and keep `{settings}` as it is (the module puts where
  its settings are). Never write the English word "Preferences".
- Keep proper names (Roliça, Wellesley, Vimeiro…), "Vassal", "Discord", key names (F8, Ctrl+J, Cmd+J, Shift) and
  anything the player must TYPE exactly as in English (e.g. "type <i>Rolica</i>" stays Rolica: the search box needs it).
- "12 Days of Christmas" / "12 Days": translate naturally as the module does (see ui.alpha.* keys in <lang>.json).
- Tone: clear, concise, friendly, like the game's rule book; no extra explanations. Keep lengths close to the English
  (the coach window is narrow on a 1440×875 laptop; hint lines must stay short).
- ja/ko/zh: full-width punctuation as the module's own strings do.
- Check: `python3 tools/i18n/lessons.py check <lang>` must report "problems: 0" and no missing lines for your lessons.

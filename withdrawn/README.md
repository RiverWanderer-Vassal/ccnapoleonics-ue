# Withdrawn for now

The designer's updated Short Supply faces (the base game Command card and the Generals, Marshals & Tacticians
Tactician card) are withdrawn from the module for now (Mark, 23 Dec 2026: "withdraw the designer Short Supply options
and hide them from use for now - they are not in the public domain").

- `lessons/faces-01*`: the Day 1 lesson on the updated Short Supply Command card, with its translations.

To bring them back: empty `ccnue.engine.Game.WITHDRAWN_FACES`, move `lessons/faces-01*` back to
`engine/src/ccnue/lessons/` (and `faces-01` into its `index.txt` and Day 1 of `tools/alpha/days.txt`), and build with
`DESIGNER_SHORT_SUPPLY=1` so that `tools/package.sh` and `tools/i18n/write_props.py` keep the faces' pictures and wording.
Games begun while they were withdrawn stay Classic (option FACES_WITHDRAWN).

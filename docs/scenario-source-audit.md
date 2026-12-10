# Scenario source audit (SCEN_1123, 23 Nov 2026)

Every scenario was compared with its commandsandcolors.net page (cached in `tools/scen/ccnnet/pages`) and every official
scenario with its GMT book (base 2026 v9, Exp 1 and Exp 4 in their Spanish editions, Exp 2, 3, 5) and the Epic and
Grand Battle scans. Sources: iCloud `CCUE/CCN/sources/scenarios` (also the project files `ccn-sources/scenarios`).
The full report, with Mark's open questions, is the Claude Doc "CCN scenario source audit (23 Nov 2026)".

Tools:
- `tools/scen/book_notes.py <book.pdf> <PREFIX> <first>`: a book's battle notes as JSON lines (pdfplumber).
- `BOOKS=<dir of jsonl> python3 tools/scen/audit_sources.py <codes>`: site and book against the module (TSV findings).

Corrections (new games; games begun without SCEN_1123 keep what they had), tested by `ScenarioSource1123Test`:
- M518: Nassau/Hanover LN `retreat2`, LT `blocks=4`, the rule text; the baseline banner enforced (objective kind
  `fewerfull`: fewer than `need` full-strength enemy units on the hexes).
- P408: `firstroll: dice=4 tie=AGAIN` (both roll again on a tie).
- R204 extra Leader removed; R205 12,8 LN and Lasalle 3,9; R214 9,6 LN; S104 5,8 FA; EPIC02 British LN 19,2;
  R215 Tactician 3/3; R216 commander Kutuzov.
- E606: `retreatnearest: TOP` (the French retreat toward the nearer baseline).
- GG02, GG03, KB01, MD15: brown Line Infantry `retreat2`.
- Community headers from the battle notes: BH05, BH08, BH09, BH10, BH11, WO01, WO02, CK01, DM01, SS01, PD03, LC01,
  MD13, MD18, MD23, LC02 (and its Rocket Battery at 8,2), EA01, GG01, PS02, PS03.

Second pass (SCEN_1123C, 23 Nov 2026), tested by `ScenarioSource1123CTest`: every Epic and Grand Battle set-up hex by hex
against the scans (iCloud `CCUE/CCN/sources/scenarios/epic-gb-scans`) and GX01/GX02 against Mark's photographs
(`gb-scenario-pics`, also in the project files). Method: tesseract OCR of the unit labels fits the hex grid to each scan,
then the module's set-up is drawn over the scan and read hex by hex.
- EPIC03 5,8 LT; EPIC14 19,11 GHA; EPIC16 3,8 HC; EPIC19 16,1 Portuguese FA and Field Works 11,6 (NW NE E); GB04 13,1 LT.
- Names: EPIC20 Jürgass, EPIC22 Hobe, GB08 Lagrange, Olsufiev.
- Questions: EPIC10 5,7 (a plain green tile under the French FA: a hill without its markings?); EPIC12 12,11 is Nansouty on
  the scan, Belliard in the module (chosen from the site's note), and the scan spells Fabvier "Febvier".

Still open: 43 rules marked "(Not enforced by the module.)"; a hex-by-hex check of the Epic and Grand Battle scans;
Community unit counts that differ from the site's tables (see the report).

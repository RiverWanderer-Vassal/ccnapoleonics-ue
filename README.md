# Commands & Colors: Napoleonics - Ultimate Edition

A fully rules-enforced CCN module for VASSAL 3.8, built on a shared rules engine.

- `engine/` — `ccnue.engine`: pure-Java rules engine (no VASSAL dependency). A game = scenario + encoded actions carrying their own dice/draws, so saves, logs, online play and undo are replay.
- `vassal/` — `ccnue.ui` (Swing view, also runnable stand-alone) and `ccnue.vassal.CCNUEModule` (VASSAL GameComponent/CommandEncoder).
- `module/` — buildFile, moduledata, CHANGELOG, CREDITS, DESCRIPTION.md (what the module is; Part 1 of the release guide `build/CCNapoleonicsUltimate-Guide.md`, written by `tools/package.sh` via `tools/release_guide.py`).
- `tools/` — `build_art.py` (minis, figure cut-outs, board, tiles, cards from Mark's HQ / Source Files), `cutouts.py`, `package.sh`.
- `harness/` — headless VASSAL test harness (Xvfb) and hover screenshot test.
- `engine/test/` — `EngineTest` (random-game soak, invariants, replay) and `ScriptedRules` (forced-dice rule checks).

Art is GMT Games' and is not stored here; it is built into the module from local sources under GMT's VASSAL permission.
Credits: see `module/CREDITS.txt`. Rule and build notes: project doc `claude/ccn-v6-milestone1-handover.md`.

Milestone 1: Standard game, Rolica (French First Position). Next: remaining core scenarios (from the v5 setups), Epic, Grand Battles, results integration with commandsandcolors.net.

## Copyright and licence
Commands & Colors: Napoleonics is designed by Richard Borg and published by GMT Games, LLC; game material © GMT Games, LLC, used under GMT's terms for electronic versions. Unofficial: not a GMT product and not endorsed by GMT Games or Richard Borg. Code © 2026 Mark Benson, licensed under the GNU Lesser General Public License, version 2.1 ([LICENSE](LICENSE)), as Vassal itself; the licence does not cover GMT Games' art, rules, card text or scenarios, or other people's material, which belong to their owners (see `module/LICENSE.txt`, also shipped in the module and under Help › Licence). The art, the scenarios, the rule books and GMT's card wording are not in this repository: `tools/get-scenarios.sh` fetches them from the owner's private art repository (the build and the tests do it when they are missing), so only the owner's account can build the module. The built module file is published only on its page in the Vassal Game Library at vassalengine.org.

<!-- >>> cc-ue-core workflow (synced by cc-ue-core tools/align-repo.sh) -->
## Workflow
This repo follows the UE git workflow in `RiverWanderer-Vassal/cc-ue-core` `docs/workflow.md` (a branch and pull request per build or fix, squash-merged; tag `vX.Y.Z` and a GitHub Release per build) and the repo standard in `docs/repo-standard.md` there. Shared services: Fair Play (`docs/fair-play.md`), issue reporting (`docs/reporting.md`).
<!-- <<< cc-ue-core workflow -->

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
Vassal module produced under GMT Games' Fan Creation Policy (gmtgames.com/t-licensing.aspx).  
All original game content for Commands & Colors: Napoleonics is copyright and TM GMT Games, LLC, and may be used only under that policy.  
An unofficial community project; not an official GMT Games release.

### Reusing this module
Anyone considering reusing material from this module, its source or its files must know that the GMT Games content in it (the art, card text, scenario set-ups, rules wording, names and anything else that comes from Commands & Colors: Napoleonics or its expansions) may be reused only under GMT Games' Fan Creation Policy (https://www.gmtgames.com/t-licensing.aspx), whatever licence covers the module's code. Neither code licence grants any right in GMT Games' content. Questions about it go to GMT Games (licensing@gmtgames.com).

The code is under two licences ([LICENSE](LICENSE) says which files each covers):
- **The game's own code and data** (rules engine, computer opponents, Vassal interface, tests, build and tools; package `ccnue`): the [Fan Module Source Licence 1.0](LICENSE-FAN-MODULE.md). Source-available, not open source: use, study and modify it only to play Commands & Colors: Napoleonics in Vassal or CyberBoard, within GMT Games' Fan Creation Policy, free of charge; no ports to other platforms (by AI or otherwise), no reuse for other games, no commercial use. These files carry `SPDX-License-Identifier: LicenseRef-Fan-Module-1.0`.
- **The shared UE core** (`core/`, packages `ccue.*`, and the other files in [core-files.txt](core-files.txt)): the GNU Lesser General Public License 2.1 ([LICENSE-LGPL-2.1.txt](LICENSE-LGPL-2.1.txt)), as Vassal itself.

Copies taken before 12 December 2026, when the whole repository was LGPL 2.1, keep that licence. Neither licence covers GMT Games' art, rules, scenarios or card text, or other people's material (see `module/LICENSE.txt`). That material is not in this repository: `tools/get-scenarios.sh` fetches it from the owner's private art repository (the build and the tests do it when it is missing), so only the owner's account can build the module. GMT's rule books are not in the module either: Help › Rules opens GMT's own published copies. The built module file is published only on its page in the Vassal Game Library at vassalengine.org. The licences are a plain-English draft, not legal advice.

<!-- >>> cc-ue-core workflow (synced by cc-ue-core tools/align-repo.sh) -->
## Workflow
This repo follows the UE git workflow in `RiverWanderer-Vassal/cc-ue-core` `docs/workflow.md` (a branch and pull request per build or fix, squash-merged; tag `vX.Y.Z` and a GitHub Release per build) and the repo standard in `docs/repo-standard.md` there. Shared services: Fair Play (`docs/fair-play.md`), issue reporting (`docs/reporting.md`).
<!-- <<< cc-ue-core workflow -->

# Dice service: module side

The service itself lives in its own repository, **RiverWanderer-Vassal/commandsandcolors-dice** (Cloudflare Worker + D1),
deployed at `https://dice.commandsandcolors.workers.dev`. Its handover is in the project: `ccn-v6-dice-service-handover.md`.

What the module uses (core's `ccue.vassal.DiceService`, engine/src/ccnue/engine/Fair.java):
- `POST /games {module:"CCNue", label}` → `gameId`, stored in the game's START action as the option `DICE:<gameId>`.
- `POST /games/<id>/rolls {n, actionHash}` → `{n, seed, sig}`. The action's proof is `n:sig`; the seed drives the dice and
  draws. `actionHash` = SHA-256 of the action without its random results (`Fair.actionHash(core)`).
- Signature: Ed25519 (base64) over `ccdice1|CCNue|<gameId>|<n>|<actionHash>|<seed>`, checked on every client and every
  replay against the live key built into `Fair.LIVE_KEY`.
- Numbers only go up. After an undo the undone action's number is used up; the client asks the audit record
  (`GET /games/<id>/audit?format=json`) for the last number issued and carries on from there. The log marks such a roll
  as a re-roll.

Testing without Cloudflare: clone the service repository next to this one and run
`node tools/dice-service/dev-server.mjs 8787` (Node 22+). It runs the real worker with an in-memory database and prints
a test key; then
`java -Dccue.diceUrl=http://localhost:8787 -Dccnue.diceKey=<key> ... ccnue.engine.ServiceRollTest`.

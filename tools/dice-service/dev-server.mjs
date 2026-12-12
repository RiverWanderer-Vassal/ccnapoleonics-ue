// SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE): Commands & Colors: Napoleonics game code, not LGPL.
// Local copy of the live dice service for module tests (no Cloudflare): runs the real worker from the service's own
// repository (RiverWanderer-Vassal/commandsandcolors-dice) with Node's built-in SQLite in memory and a fresh test key.
//   node dev-server.mjs [port] [path to the service repository]     (default: ../../../commandsandcolors-dice)
// It prints the test public key: run the module or the tests with -Dccue.diceUrl=http://localhost:<port> -Dccnue.diceKey=<key>.
import http from "node:http";
import { DatabaseSync } from "node:sqlite";
import { readFileSync, readdirSync } from "node:fs";
import { resolve, dirname } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const port = Number(process.argv[2] || 8787);
const repo = resolve(process.argv[3] || resolve(here, "../../../commandsandcolors-dice"));
const worker = (await import(pathToFileURL(resolve(repo, "src/index.js")).href)).default;

const db = new DatabaseSync(":memory:");
for (const f of readdirSync(resolve(repo, "migrations")).sort()) db.exec(readFileSync(resolve(repo, "migrations", f), "utf8"));
const stmt = (sql) => ({ args: [], sql, bind(...a) { this.args = a; return this; },
  async first() { return db.prepare(sql).get(...this.args) ?? null; },
  async all() { return { results: db.prepare(sql).all(...this.args) }; },
  async run() { return db.prepare(sql).run(...this.args); } });
const kp = await crypto.subtle.generateKey({ name: "Ed25519" }, true, ["sign", "verify"]);
const env = {
  DB: { prepare: (sql) => stmt(sql), async batch(list) { db.exec("BEGIN"); try { for (const s of list) db.prepare(s.sql).run(...s.args); db.exec("COMMIT"); } catch (e) { db.exec("ROLLBACK"); throw e; } } },
  SIGNING_KEY: Buffer.from(await crypto.subtle.exportKey("pkcs8", kp.privateKey)).toString("base64"),
  PUBLIC_KEY: Buffer.from(await crypto.subtle.exportKey("raw", kp.publicKey)).toString("base64"),
  MODULES: "CCNue",
};
http.createServer(async (req, res) => {
  const chunks = []; for await (const c of req) chunks.push(c);
  const body = chunks.length ? Buffer.concat(chunks) : undefined;
  const r = await worker.fetch(new Request(`http://localhost:${port}${req.url}`, { method: req.method, headers: req.headers, body }), env);
  res.writeHead(r.status, Object.fromEntries(r.headers)); res.end(Buffer.from(await r.arrayBuffer()));
}).listen(port, () => console.log(`PUBLIC_KEY ${env.PUBLIC_KEY}\nlistening on http://localhost:${port} (worker from ${repo})`));

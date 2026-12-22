import { randomBytes } from "node:crypto";
const base = "http://127.0.0.1:8787";
const post = async (path, body) => { const r = await fetch(base + path, { method: "POST", headers: { "content-type": "application/json" }, body: JSON.stringify(body) }); const t = await r.text(); try { return JSON.parse(t); } catch { return t; } };
const secret = () => randomBytes(24).toString("hex") + randomBytes(24).toString("hex");
const link = async (s, c) => { const r = await post("/players/link", { secret: s }); const st = new URL(r.url).searchParams.get("state"); return (await fetch(`${base}/discord/callback?code=${c}&state=${st}`)).status; };
const game = async (s, label, rolls) => { const g = await post("/games", { module: "CCNue", label, ...(s ? { secret: s } : {}) }); for (let n = 1; n <= rolls; n++) await post(`/games/${g.gameId}/rolls`, { n, actionHash: randomBytes(8).toString("hex") }); return g.gameId; };
const E = secret(), F = secret(), G = secret();
await link(E, "e"); await link(F, "f"); await link(G, "g");
for (const s of [E, F, G]) for (const l of ["module-01", "module-02"]) await post("/alpha/progress", { module: "CCNue", secret: s, kind: "lesson", id: l });
const solo = await game(E, "[B001] Roliça (French First Position)", 72);
const unsigned = await game(null, "[B001] Roliça (French First Position)", 20);   // started before signing in
const two = await game(F, "[B003] Vimeiro", 15);
const shut = await game(G, "[B007] Bussaco", 15);
console.log(JSON.stringify({ E, F, G, solo, unsigned, two, shut }));

#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE)
"""The alpha build's scenarios (tools/package.sh <ver> --alpha; Mark, 19 Dec 2026: "Only the limited scenarios are there
and they are encrypted"). In <vmod>/ccnue/scenarios: keeps only the scenarios on each wave list (tools/alpha/<wave>.txt),
locks each one's .txt and .notes.txt as .enc with that wave's key (core ccue.vassal.AlphaContent), filters index.txt and
catalogue.tsv to them, drops every other scenario and battle plan, and writes ccnue/alpha.txt.
  lock.py <vmod dir> <keys json: {"CCNue": {"w0": "<64 hex>"}}> <java classpath with core> <wave>...
The keys file is private (never in a repo, the module or Dropbox); the Worker's secret ALPHA_KEYS holds the same."""
import json, os, subprocess, sys

vmod, keys_file, cp, waves = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4:]
keys = json.load(open(keys_file))["CCNue"]
here = os.path.dirname(os.path.abspath(__file__))
sc = os.path.join(vmod, "ccnue", "scenarios")
want = {}
for w in waves:
    if w not in keys: sys.exit(f"no key for wave {w} in {keys_file}")
    for line in open(os.path.join(here, w + ".txt")):
        c = line.strip()
        if c and not c.startswith("#"): want[c] = w
# B001 Rolica is also built into the engine's code (Scenario.ROLICA, public in the repository); its file, if any, is locked too
for f in sorted(os.listdir(sc)):
    if not (f.endswith(".txt") and f != "index.txt"): continue
    code = f.split(".")[0]
    p = os.path.join(sc, f)
    if code in want:
        name = "ccnue/scenarios/" + f
        subprocess.run(["java", "-cp", cp, "ccue.vassal.AlphaContent", "encrypt", keys[want[code]], want[code], name, p, p + ".enc"], check=True)
    os.remove(p)
idx = os.path.join(sc, "index.txt")
if os.path.exists(idx):
    keep = [l for l in open(idx).read().split() if l in want]
    open(idx, "w").write("\n".join(keep) + "\n")
cat = os.path.join(sc, "catalogue.tsv")
if os.path.exists(cat):
    def key(code): return code[1:] if len(code) == 4 and code[0].isalpha() and code[1:].isdigit() else code
    ks = {key(c) for c in want}
    lines = [l for l in open(cat, encoding="utf-8") if l.startswith("#") or l.split("\t", 1)[0] in ks]
    open(cat, "w", encoding="utf-8").writelines(lines)
plans = os.path.join(vmod, "ccnue", "plans")
if os.path.isdir(plans):
    for f in os.listdir(plans):
        if f.split("-")[0] not in want: os.remove(os.path.join(plans, f))
open(os.path.join(vmod, "ccnue", "alpha.txt"), "w").write("CCNue alpha: waves " + " ".join(waves) + "\n")
locked = sorted(f for f in os.listdir(sc) if f.endswith(".enc"))
print(f"alpha: {len(locked)} locked files for {len(want)} scenarios ({', '.join(sorted(want))}); no other scenario in the module")

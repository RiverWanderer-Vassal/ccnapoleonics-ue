#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-Fan-Module-1.0 (see LICENSE)
"""The 12 days of Christmas alpha (tools/package.sh <ver> --alpha-days; Mark, 19 Dec 2026: "start with module and
module/testing intro/tutorial only (say xmas eve) then 1,2,3 etc games per day for the 12 days. For those who complete
the previous step"). The module holds no scenario: this takes every scenario file out of <vmod>/ccnue/scenarios, and
locks each day's (its .txt and .notes.txt) with that day's key into <out dir> for the Fair Play service's R2 storage
(core ccue.vassal.AlphaDays downloads them). In the module: index.txt and catalogue.tsv cut to the days' scenarios (so
the browser can name them), ccnue/alpha-digest.txt (each one's heading, armies and rule types, for the browser's
filters), ccnue/alpha.txt, and ccnue/alpha-days.txt (the calendar, for the browser's "Day of
Christmas" grouping). In <out dir>: the locked files, upload.sh (wrangler r2 object put, each file) and ALPHA-days.json
(the service's ALPHA.CCNue.days). Keys missing from the keys file (s0, d1..d12) are made and written back to it.
  days.py <vmod dir> <keys json> <java classpath with core> <days.txt> <out dir>
The keys file is private (never in a repo, the module or Dropbox); the Worker's secret ALPHA_KEYS holds the same."""
import json, os, subprocess, sys

vmod, keys_file, cp, days_file, out = sys.argv[1:6]
store = json.load(open(keys_file)) if os.path.exists(keys_file) else {}
keys = store.setdefault("CCNue", {})
sc = os.path.join(vmod, "ccnue", "scenarios")
start, lessons, days, day_lessons, marks, eve = None, [], {}, {}, {}, []
for line in open(days_file, encoding="utf-8"):
    line = line.split("#", 1)[0].strip()
    if not line: continue
    w = line.split()
    if w[0] == "start": start = w[1]; continue
    if w[0] == "0":   # the lessons, and any optional battle (a code: starts with a capital) for Christmas Eve
        lessons = [x for x in w[1:] if not x[0].isupper()]; eve = [x for x in w[1:] if x[0].isupper()]; continue
    days[int(w[0])] = [x.split(":")[0] for x in w[1:] if not x.startswith("@")]   # "@lesson": the day's lessons (the module's Training)
    marks[int(w[0])] = [x for x in w[1:] if not x.startswith("@")]   # with "CODE:bot=SIDE" kept for the module's calendar
    day_lessons[int(w[0])] = [x[1:] for x in w[1:] if x.startswith("@")]
if not start or not lessons or sorted(days) != list(range(1, 13)): sys.exit("days.txt needs start, day 0 lessons and days 1-12")
codes = [x.split(":")[0] for x in eve] + [c for d in sorted(days) for c in days[d]]
if len(set(codes)) != len(codes): sys.exit("a scenario is on two days")
made = []
for step in ["s0"] + [f"d{d}" for d in sorted(days)]:
    if step not in keys:
        keys[step] = subprocess.run(["java", "-cp", cp, "ccue.vassal.AlphaContent", "keygen"], check=True, capture_output=True, text=True).stdout.strip()
        made.append(step)
if made:
    json.dump(store, open(keys_file, "w"), indent=1)
    print(f"alpha days: new keys {', '.join(made)} written to {keys_file}")
os.makedirs(out, exist_ok=True)
step_of = {c: f"d{d}" for d in days for c in days[d]}
for x in eve: step_of[x.split(":")[0]] = "s0"   # locked with Christmas Eve's key
locked, missing = [], []
for c in codes:
    for f in (c + ".txt", c + ".notes.txt"):
        p = os.path.join(sc, f)
        if not os.path.exists(p):
            if f.endswith(".notes.txt") or c == "B001": continue   # Roliça is written into the code (Scenario.ROLICA)
            missing.append(f); continue
        subprocess.run(["java", "-cp", cp, "ccue.vassal.AlphaContent", "encrypt", keys[step_of[c]], step_of[c], "ccnue/scenarios/" + f, p,
                        os.path.join(out, f + ".enc")], check=True)
        locked.append(f + ".enc")
if missing: sys.exit("missing scenario files: " + ", ".join(missing))
# the browser's filters and groupings find a locked battle by its heading, armies and rule types (ccnue.ui.AlphaDigest;
# Mark, 20 Dec 2026: "other scenarios are not listing in filters eg.. Epic"): no battlefield, set-up or rule text
subprocess.run(["java", "-cp", cp, "ccnue.ui.AlphaDigest", sc, os.path.join(vmod, "ccnue", "alpha-digest.txt")] + [c for c in codes if c != "B001"], check=True)   # Roliça: in the code
for f in os.listdir(sc):
    if f.endswith(".txt") and f != "index.txt": os.remove(os.path.join(sc, f))
open(os.path.join(sc, "index.txt"), "w").write("\n".join(codes) + "\n")
cat = os.path.join(sc, "catalogue.tsv")
if os.path.exists(cat):
    def key(code): return code[1:] if len(code) == 4 and code[0].isalpha() and code[0].isupper() and code[1:].isdigit() else code   # as Scenario.catalogue(): B001 -> 001, S101 -> 101
    ks = {key(c) for c in codes + ["B001"]}   # Roliça (in the code): the tutorial's battle, listed from Christmas Eve
    lines = [l for l in open(cat, encoding="utf-8") if l.startswith("#") or l.split("\t", 1)[0] in ks]
    open(cat, "w", encoding="utf-8").writelines(lines)
plans = os.path.join(vmod, "ccnue", "plans")
if os.path.isdir(plans):
    for f in os.listdir(plans):
        if f.split("-")[0] not in step_of: os.remove(os.path.join(plans, f))
open(os.path.join(vmod, "ccnue", "alpha.txt"), "w").write("CCNue alpha: the 12 days of Christmas\n")
with open(os.path.join(vmod, "ccnue", "alpha-days.txt"), "w", encoding="utf-8") as f:
    f.write(f"start {start}\n0 {' '.join(lessons + eve)}\n" + "".join(f"{d} {' '.join(['@' + x for x in day_lessons.get(d, [])] + marks[d])}\n" for d in sorted(days)))
cfg = {"start": start, "who": {"everyone": False, "groups": ["testers"], "discord": []}, "gate": 1, "minRolls": 10,
       "steps": [dict({"id": "s0", "lessons": lessons}, **({"scenarios": [x.split(":")[0] for x in eve], "optional": True} if eve else {}))] + [{"id": f"d{d}", "scenarios": days[d]} for d in sorted(days)]}
json.dump(cfg, open(os.path.join(out, "ALPHA-days.json"), "w"), indent=1)
with open(os.path.join(out, "upload.sh"), "w") as f:
    f.write("#!/bin/bash\n# Puts the alpha's locked files in R2 (run in fairplay-service, wrangler signed in). R2_TARGET='--local --persist-to X' for a dev server.\n"
            "set -e; D=$(cd \"$(dirname \"$0\")\" && pwd)\n")
    for n in locked: f.write(f'npx wrangler r2 object put "commandsandcolors-reports/alpha/CCNue/{n}" --file "$D/{n}" ${{R2_TARGET:---remote}}\n')
# The lessons' texts for the server (Mark, 21 Dec 2026: "put wording and step fixes on the server"): lessons.zip, read by
# the module in place of its own (CCNUEModule.alphaLessonsFetch); lessons.sh puts only it in R2 (a lesson fix after release:
# edit engine/src/ccnue/lessons, rebuild, run lessons.sh)
import zipfile
ldir = os.path.join(vmod, "ccnue", "lessons")
# for.txt: the module version the texts were written for; an older zip never covers a newer module's own lessons
# (CCNUEModule.alphaLessonsFromCache; Mark, 22 Dec 2026, shorter lesson wording in 0.1.483)
import re as _re
_mod = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "vassal", "src", "ccnue", "vassal", "CCNUEModule.java"), encoding="utf-8").read()
_ver = _re.search(r'public static final String VERSION = "([^"]*)"', _mod).group(1)
with zipfile.ZipFile(os.path.join(out, "lessons.zip"), "w", zipfile.ZIP_DEFLATED) as z:
    zi = zipfile.ZipInfo("for.txt", (2026, 12, 21, 0, 0, 0)); z.writestr(zi, _ver + "\n")
    for n in sorted(os.listdir(ldir)):
        if n.endswith(".txt"):
            zi = zipfile.ZipInfo(n, (2026, 12, 21, 0, 0, 0)); zi.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(zi, open(os.path.join(ldir, n), "rb").read())
    # the module's language files too (Mark, 22 Dec 2026: the 12 Days' scenario text and translation fixes reach the
    # testers without a new module): CCNUEModule.alphaLessonsFromCache layers them over the module's own
    idir = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "engine", "src", "ccnue", "i18n")
    for n in sorted(os.listdir(idir)) if os.path.isdir(idir) else []:
        if _re.fullmatch(r"ccnue_[a-z]{2}\.properties", n):
            zi = zipfile.ZipInfo("i18n/" + n, (2026, 12, 21, 0, 0, 0)); zi.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(zi, open(os.path.join(idir, n), "rb").read())
put = 'npx wrangler r2 object put "commandsandcolors-reports/alpha/CCNue/lessons.zip" --file "$D/lessons.zip" ${R2_TARGET:---remote}\n'
with open(os.path.join(out, "upload.sh"), "a") as f: f.write(put)
with open(os.path.join(out, "lessons.sh"), "w") as f:
    f.write("#!/bin/bash\n# Puts only the lessons' texts in R2 (run in fairplay-service, wrangler signed in).\nset -e; D=$(cd \"$(dirname \"$0\")\" && pwd)\n" + put)
print(f"alpha days: {len(codes)} scenarios over 12 days, {len(locked)} locked files in {out}; none in the module")
